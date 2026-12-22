package com.riesgosra.app.rutasegura.ar

import android.content.Context
import android.opengl.GLES20.*
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import com.google.ar.core.Anchor
import com.google.ar.core.Coordinates2d
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.NotYetAvailableException
import com.riesgosra.app.rutasegura.model.Indicacion
import com.riesgosra.app.rutasegura.model.LectorLetreros
import com.riesgosra.app.rutasegura.model.LectorMarcador
import com.riesgosra.app.rutasegura.model.Marcador
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.atan2
import kotlin.math.abs

/** La cámara, la geometría de los QR y la proyección 3D usan el mismo fotograma de ARCore. */
class SuperficieRutaAr(
    context: Context,
    private val sesion: Session,
    private val orientacionSensor: Int,
    private val letreros: LectorLetreros?,
    private val laboratorio: Boolean,
    private val eventos: Eventos
) : GLSurfaceView(context), GLSurfaceView.Renderer {
    interface Eventos {
        fun alMarcador(marcador: Marcador, instante: Long)
        fun alSeguimiento(activo: Boolean)
        fun alAnclaje(anclado: Boolean)
        fun alToque(fijo: Boolean)
        fun alError(error: Exception)
    }

    private data class Orden(val codigo: String, val indicacion: Indicacion?, val rotulo: String)

    @Volatile private var orden: Orden? = null
    @Volatile private var enMarcha = false
    private var sesionReanudada = false
    private val lector = LectorMarcador()
    private var dibujo: DibujoRutaAr? = null
    private var ancho = 0
    private var alto = 0
    private var rotacion = -1
    private var texturaVinculada = false
    private var ultimaLectura = 0L
    @Volatile private var siguiendo = false
    private var reportadoAnclado = false
    private var ancla: Anchor? = null
    private var qrAnclado: String? = null
    private val vista = FloatArray(16)
    private val proyeccion = FloatArray(16)
    private val vistaProyectada = FloatArray(16)
    private val modelo = FloatArray(16)
    private val mvp = FloatArray(16)

    private var permiteDemo = laboratorio
    private data class Toque(val x: Float, val y: Float, val paso: Orden)
    private val toque = java.util.concurrent.atomic.AtomicReference<Toque>()

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (laboratorio && event.actionMasked == android.view.MotionEvent.ACTION_UP) {
            if (orden == null && permiteDemo && siguiendo) {
                orden = Orden("", null, "DEMO · SIN RUTA")
            }
            orden?.let { toque.set(Toque(event.x, event.y, it)) }
            performClick()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        preserveEGLContextOnPause = true
        setRenderer(this)
    }

    fun reanudar() {
        if (sesionReanudada) return
        sesion.resume()
        sesionReanudada = true
        siguiendo = false
        texturaVinculada = false
        enMarcha = true
        onResume()
    }

    fun pausar() {
        if (!sesionReanudada) return
        enMarcha = false
        onPause()
        sesionReanudada = false
        sesion.pause()
    }

    fun mostrar(codigo: String, indicacion: Indicacion, rotulo: String) {
        permiteDemo = false
        if (indicacion == Indicacion.Desconocido) {
            ocultar()
            return
        }
        val actual = orden
        if (actual?.codigo != codigo || actual.indicacion != indicacion) {
            orden = Orden(codigo, indicacion, rotulo)
        }
    }

    fun ocultar() { orden = null }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        try {
            dibujo = DibujoRutaAr()
            texturaVinculada = false
            rotacion = -1
        } catch (error: Exception) {
            post { eventos.alError(error) }
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        glViewport(0, 0, width, height)
        ancho = width
        alto = height
        rotacion = -1
    }

    override fun onDrawFrame(gl: GL10?) {
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        val lienzo = dibujo ?: return
        if (!enMarcha || ancho == 0 || alto == 0) return
        try {
            if (!texturaVinculada) {
                sesion.setCameraTextureName(lienzo.texturaCamara)
                texturaVinculada = true
            }
            val giroPantalla = display?.rotation ?: 0
            if (giroPantalla != rotacion) {
                sesion.setDisplayGeometry(giroPantalla, ancho, alto)
                rotacion = giroPantalla
            }
            val frame = sesion.update()
            lienzo.fondo(frame)
            val camara = frame.camera
            val rastreando = camara.trackingState == TrackingState.TRACKING
            if (siguiendo != rastreando) {
                siguiendo = rastreando
                post { eventos.alSeguimiento(rastreando) }
            }
            val solicitud = orden
            if (solicitud?.codigo != qrAnclado || !rastreando) soltarAncla()
            val pulsacion = toque.getAndSet(null)
            if (!rastreando) {
                avisarAnclaje(false)
                return
            }

            if (pulsacion != null && pulsacion.paso === solicitud) {
                val fijo = colocar(frame, pulsacion)
                post { if (orden === pulsacion.paso) eventos.alToque(fijo) }
            }
            buscarMarcador(frame, solicitud, giroPantalla)
            val fija = ancla?.takeIf { it.trackingState == TrackingState.TRACKING }
            avisarAnclaje(fija != null)
            if (fija == null || solicitud == null) return
            camara.getViewMatrix(vista, 0)
            camara.getProjectionMatrix(proyeccion, 0, .05f, 25f)
            Matrix.multiplyMM(vistaProyectada, 0, proyeccion, 0, vista, 0)
            fija.pose.toMatrix(modelo, 0)
            Matrix.multiplyMM(mvp, 0, vistaProyectada, 0, modelo, 0)
            lienzo.senal(mvp, solicitud.indicacion, solicitud.rotulo)
        } catch (error: Exception) {
            enMarcha = false
            post { eventos.alError(error) }
        }
    }

    private fun buscarMarcador(frame: Frame, solicitud: Orden?, giroPantalla: Int) {
        val ahora = SystemClock.elapsedRealtime()
        if (ahora - ultimaLectura < 120L) return
        ultimaLectura = ahora
        val image = try { frame.acquireCameraImage() } catch (_: NotYetAvailableException) { return }
        image.use {
            val plano = it.planes.first()
            if (plano.pixelStride != 1) return
            val giroSensor = (orientacionSensor - giroPantalla * 90 + 360) % 360
            letreros?.leer(plano.buffer, it.width, it.height, plano.rowStride, giroSensor)
            val marcador = lector.detectar(plano.buffer, it.width, it.height, plano.rowStride) ?: return
            val puntos = FloatArray(6)
            frame.transformCoordinates2d(Coordinates2d.IMAGE_PIXELS, marcador.esquinas, Coordinates2d.VIEW, puntos)
            if (puntos.indices.any { i -> puntos[i] !in 0f..(if (i % 2 == 0) ancho else alto).toFloat() }) return
            val enPantalla = Marcador(marcador.codigo, puntos)
            if (solicitud?.codigo == marcador.codigo && (ancla == null || ancla?.trackingState == TrackingState.STOPPED)) {
                anclar(frame, enPantalla)
            }
            post { eventos.alMarcador(enPantalla, ahora) }
        }
    }

    // Solo en la sesión actual. El toque nunca cambia el destino del QR.
    private fun colocar(frame: Frame, toque: Toque): Boolean {
        val hit = frame.hitTest(toque.x, toque.y).firstOrNull {
            val plano = it.trackable as? Plane ?: return@firstOrNull false
            plano.type != Plane.Type.HORIZONTAL_DOWNWARD_FACING &&
                plano.trackingState == TrackingState.TRACKING &&
                it.distance in .2f..5f && plano.isPoseInPolygon(it.hitPose)
        } ?: return false
        val camara = frame.camera.displayOrientedPose
        val dx = camara.tx() - hit.hitPose.tx()
        val dz = camara.tz() - hit.hitPose.tz()
        val medio = atan2(dx, dz) / 2f
        var pose = Pose(hit.hitPose.translation,
            floatArrayOf(0f, kotlin.math.sin(medio), 0f, kotlin.math.cos(medio)))
        if ((hit.trackable as Plane).type == Plane.Type.HORIZONTAL_UPWARD_FACING) {
            pose = pose.compose(Pose.makeRotation(-.70710677f, 0f, 0f, .70710677f))
        }
        val nueva = hit.trackable.createAnchor(pose)
        soltarAncla()
        ancla = nueva
        qrAnclado = toque.paso.codigo
        return true
    }

    private fun anclar(frame: Frame, marcador: Marcador) {
        val p = marcador.esquinas
        val x = (p[0] + p[4]) / 2f
        val y = (p[1] + p[5]) / 2f
        val hit = frame.hitTest(x, y).firstOrNull { resultado ->
            val superficie = resultado.trackable
            superficie.trackingState == TrackingState.TRACKING && resultado.distance in .20f..5f &&
                when (superficie) {
                    is Plane -> superficie.type == Plane.Type.VERTICAL && superficie.isPoseInPolygon(resultado.hitPose)
                    is Point -> superficie.orientationMode == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL &&
                        abs(resultado.hitPose.yAxis[1]) < .60f
                    else -> false
                }
        } ?: return
        val angulo = atan2((p[3] - p[5]).toDouble(), (p[4] - p[2]).toDouble()) / 2.0
        val rotar = Pose.makeRotation(0f, 0f, kotlin.math.sin(angulo).toFloat(), kotlin.math.cos(angulo).toFloat())
        val orientacion = frame.camera.displayOrientedPose.compose(rotar).rotationQuaternion
        val pose = Pose(hit.hitPose.translation, orientacion)
        soltarAncla()
        ancla = hit.trackable.createAnchor(pose)
        qrAnclado = marcador.codigo
    }

    private fun soltarAncla() {
        ancla?.detach()
        ancla = null
        qrAnclado = null
    }

    private fun avisarAnclaje(anclado: Boolean) {
        if (reportadoAnclado == anclado) return
        reportadoAnclado = anclado
        post { eventos.alAnclaje(anclado) }
    }
}
