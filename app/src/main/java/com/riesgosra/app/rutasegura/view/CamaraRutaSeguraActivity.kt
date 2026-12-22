package com.riesgosra.app.rutasegura.view

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.riesgosra.app.R
import com.riesgosra.app.rutasegura.ar.SuperficieRutaAr
import com.riesgosra.app.rutasegura.model.EscenarioRuta
import com.riesgosra.app.rutasegura.model.Escenas
import com.riesgosra.app.rutasegura.model.Giro
import com.riesgosra.app.rutasegura.model.Indicacion
import com.riesgosra.app.rutasegura.model.LectorLetreros
import com.riesgosra.app.rutasegura.model.Letrero
import com.riesgosra.app.rutasegura.model.Marcador
import com.riesgosra.app.rutasegura.model.PlanLocal
import com.riesgosra.app.rutasegura.model.RutaSeguraModelo
import com.riesgosra.app.rutasegura.presenter.RecorridoPresenter
import java.util.concurrent.Executors

class CamaraRutaSeguraActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_ESCENARIO = "com.riesgosra.app.rutasegura.EXTRA_ESCENARIO"
        const val EXTRA_REALIDAD_AUMENTADA = "com.riesgosra.app.rutasegura.EXTRA_REALIDAD_AUMENTADA"
        private const val VIGENCIA_MS = 550L
        private const val BLOQUEOS = "bloqueos"
        private const val INSTALACION_AR = "instalacion_ar"
        private const val MODO_AR = "modo_ar"
    }

    private lateinit var preview: PreviewView
    private lateinit var senal: SenalRutaView
    private lateinit var estado: TextView
    private lateinit var titulo: TextView
    private lateinit var detalle: TextView
    private lateinit var modo: TextView
    private lateinit var letrero: TextView
    private lateinit var guiaCompatible: View
    private lateinit var bloquear: View
    private lateinit var recorrido: RecorridoPresenter
    private var camara: LifecycleCameraController? = null
    private var sesionAr: Session? = null
    private var superficieAr: SuperficieRutaAr? = null
    private var lectorLetreros: LectorLetreros? = null
    private var usarAr = false
    private var instalacionSolicitada = false
    private var comprobandoAr = false
    private var diagnosticoAr = ""
    private var reintentosAr = 0
    private var reanudada = false
    private val executor = Executors.newSingleThreadExecutor()
    private var laboratorio = false
    private var leyoQr = false
    private var visible: Indicacion? = null
    private var confirmando = false
    private var activa = false
    private val caducar = Runnable {
        if (superficieAr == null) quitarSenal() else bloquear.isVisible = false
    }
    private val borrarLetrero = Runnable { letrero.isVisible = false }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_camara_ruta_segura)
        preview = findViewById(R.id.preview_camara)
        senal = findViewById(R.id.senal_ruta)
        estado = findViewById(R.id.txt_estado_camara)
        titulo = findViewById(R.id.txt_titulo_entorno)
        detalle = findViewById(R.id.txt_mensaje_recorrido)
        modo = findViewById(R.id.txt_modo_ruta)
        letrero = findViewById(R.id.txt_letrero_detectado)
        guiaCompatible = findViewById(R.id.btn_modo_compatible)
        bloquear = findViewById(R.id.btn_bloqueo)
        findViewById<View>(R.id.btn_cerrar_recorrido).setOnClickListener { finish() }
        findViewById<View>(R.id.btn_volver_camara).setOnClickListener { finish() }

        val escenario = EscenarioRuta.values().find { it.name == intent.getStringExtra(EXTRA_ESCENARIO) }
            ?: return finish()
        findViewById<TextView>(R.id.txt_escenario_camara).setText(when (escenario) {
            EscenarioRuta.SISMO -> R.string.ruta_segura_camara_sismo
            EscenarioRuta.INUNDACION -> R.string.ruta_segura_camara_inundacion
            EscenarioRuta.INCENDIO -> R.string.ruta_segura_camara_incendio
        })
        val etiqueta = findViewById<TextView>(R.id.txt_plan)
        val local = PlanLocal.cargar(assets)
        if (local == null) {
            etiqueta.setText(R.string.ruta_sin_plan)
            estado.setText(R.string.ruta_segura_etiqueta)
            detalle.setText(R.string.ruta_sin_plan_mensaje)
            return
        }
        val plan = local.plan
        laboratorio = local.laboratorio
        etiqueta.text = if (laboratorio) getString(R.string.ruta_laboratorio)
            else getString(R.string.ruta_plan, plan.nombre)
        recorrido = RecorridoPresenter(plan, escenario,
            savedInstanceState?.getStringArrayList(BLOQUEOS).orEmpty())
        bloquear.setOnClickListener { confirmarBloqueo() }
        if (!RutaSeguraModelo(this).tienePermisoCamara()) {
            estado.setText(R.string.ruta_segura_camara_permiso_faltante)
            return
        }
        val escenas = runCatching {
            assets.open("escenas.txt").bufferedReader().use { lector ->
                Escenas(lector.readLines().map { linea -> linea.split(" ").map(String::toFloat).toFloatArray() })
            }
        }.getOrNull()
        lectorLetreros = runCatching { LectorLetreros(escenas, ::mostrarLetrero) }.getOrNull()
        val solicitaAr = intent.getBooleanExtra(EXTRA_REALIDAD_AUMENTADA, false)
        usarAr = savedInstanceState?.getBoolean(MODO_AR, solicitaAr) ?: solicitaAr
        instalacionSolicitada = savedInstanceState?.getBoolean(INSTALACION_AR) == true
        guiaCompatible.isVisible = usarAr
        guiaCompatible.setOnClickListener { usarCamaraCompatible(elegida = true) }
        if (!usarAr) {
            modo.isVisible = true
            modo.text = savedInstanceState?.getString("estado_qr") ?: getString(R.string.ruta_solo_qr)
            iniciarCamara()
        }
    }

    override fun onResume() {
        super.onResume()
        reanudada = true
        if (!usarAr) return
        val superficie = superficieAr
        if (superficie != null) {
            runCatching { superficie.reanudar() }.onFailure { usarCamaraCompatible(it) }
        } else comprobarSoporteAr()
    }

    private fun comprobarSoporteAr() {
        if (comprobandoAr) return
        val arCore = ArCoreApk.getInstance()
        comprobandoAr = true
        modo.isVisible = true
        modo.setText(R.string.ruta_3d_inicializando)
        try {
            arCore.checkAvailabilityAsync(this) { disponibilidad ->
                comprobandoAr = false
                if (!reanudada || isFinishing || isDestroyed || !usarAr) return@checkAvailabilityAsync
                diagnosticoAr = disponibilidad.name
                Log.i("RutaSeguraAR", "${android.os.Build.MODEL} · $diagnosticoAr")
                if (!disponibilidad.isSupported) {
                    if (disponibilidad != ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE &&
                        reintentosAr < 1) {
                        reintentosAr++
                        modo.postDelayed({
                            if (reanudada && usarAr && superficieAr == null && !isFinishing && !isDestroyed)
                                comprobarSoporteAr()
                        }, 1200L)
                        return@checkAvailabilityAsync
                    }
                    usarCamaraCompatible(incompatible = disponibilidad ==
                        ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE)
                    return@checkAvailabilityAsync
                }
                runCatching {
                    when (arCore.requestInstall(this, !instalacionSolicitada)) {
                        ArCoreApk.InstallStatus.INSTALL_REQUESTED -> instalacionSolicitada = true
                        ArCoreApk.InstallStatus.INSTALLED -> iniciarAr()
                    }
                }.onFailure { usarCamaraCompatible(it) }
            }
        } catch (error: Exception) {
            comprobandoAr = false
            usarCamaraCompatible(error)
        }
    }

    private fun iniciarAr() {
        modo.setText(R.string.ruta_buscar_plano)
        val sesion = Session(this)
        sesionAr = sesion
        sesion.configure(Config(sesion).apply {
            planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
            focusMode = Config.FocusMode.AUTO
        })
        val camaras = getSystemService(CameraManager::class.java)
        val orientacion = camaras.getCameraCharacteristics(sesion.cameraConfig.cameraId)
            .get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        val superficie = SuperficieRutaAr(this, sesion, orientacion, lectorLetreros, laboratorio,
            object : SuperficieRutaAr.Eventos {
                override fun alMarcador(marcador: Marcador, instante: Long) {
                    if (usarAr && reanudada) recibir(marcador, instante)
                }

                override fun alSeguimiento(activo: Boolean) {
                    if (!usarAr || !reanudada) return
                    activa = activo
                    if (activo) {
                        estado.setText(R.string.ruta_listo)
                        val demo = laboratorio && !leyoQr
                        titulo.setText(if (demo) R.string.ruta_probar_3d else R.string.ruta_escanear)
                        detalle.setText(if (demo) R.string.ruta_buscar_plano else ayuda())
                        modo.setText(if (laboratorio && !leyoQr) R.string.ruta_demo else R.string.ruta_3d_escaneando)
                    } else {
                        quitarSenal()
                        ocultarLetrero()
                        modo.setText(R.string.ruta_3d_perdido)
                    }
                }

                override fun alAnclaje(anclado: Boolean) {
                    if (!usarAr || !reanudada || !activa) return
                    modo.setText(when {
                        !anclado -> R.string.ruta_3d_escaneando
                        laboratorio -> R.string.ruta_3d_anclado
                        else -> R.string.ruta_anclaje_plan
                    })
                }

                override fun alToque(fijo: Boolean) {
                    if (usarAr && reanudada && activa) modo.setText(
                        if (fijo) R.string.ruta_fijada else R.string.ruta_reintentar)
                }

                override fun alError(error: Exception) {
                    if (usarAr && !isDestroyed && !isFinishing) usarCamaraCompatible(error)
                }
            })
        superficieAr = superficie
        preview.isVisible = false
        findViewById<FrameLayout>(R.id.marco_camara_ruta).addView(superficie, 1,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        superficie.reanudar()
    }

    private fun usarCamaraCompatible(error: Throwable? = null, elegida: Boolean = false, incompatible: Boolean = false) {
        if (error != null) Log.w("RutaSeguraAR", error.javaClass.simpleName)
        usarAr = false
        activa = false
        quitarSenal()
        cerrarAr()
        preview.isVisible = true
        guiaCompatible.isVisible = false
        modo.isVisible = true
        modo.setText(when {
            elegida -> R.string.ruta_guia_activa
            incompatible || error is com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException ->
                R.string.ruta_incompatible
            error is com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException ->
                R.string.ruta_sin_servicios
            else -> R.string.ruta_3d_alternativa
        })
        if (laboratorio && !elegida && !incompatible) {
            val motivo = error?.javaClass?.simpleName ?: diagnosticoAr
            modo.append(getString(R.string.ruta_diagnostico, android.os.Build.MODEL, motivo))
        }
        iniciarCamara()
    }

    private fun cerrarAr() {
        superficieAr?.let { superficie ->
            runCatching { superficie.pausar() }
            findViewById<FrameLayout>(R.id.marco_camara_ruta).removeView(superficie)
        }
        superficieAr = null
        sesionAr?.let { sesion -> executor.execute { sesion.close() } }
        sesionAr = null
    }

    private fun iniciarCamara() {
        try {
            val controlador = LifecycleCameraController(this)
            camara = controlador
            controlador.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
            controlador.setImageAnalysisAnalyzer(executor, AnalizadorRuta(lectorLetreros) { marcador, instante ->
                runOnUiThread { recibir(marcador, instante) }
            })
            preview.controller = controlador
            controlador.bindToLifecycle(this)
            val inicio = controlador.initializationFuture
            inicio.addListener({
                if (!isDestroyed && !isFinishing && runCatching { inicio.get() }.isFailure) errorCamara()
            }, ContextCompat.getMainExecutor(this))
            preview.previewStreamState.observe(this) { flujo ->
                activa = flujo == PreviewView.StreamState.STREAMING
                if (activa) {
                    bloquear.isVisible = false
                    estado.setText(R.string.ruta_listo)
                    titulo.setText(R.string.ruta_escanear)
                    detalle.setText(ayuda())
                } else {
                    quitarSenal()
                    ocultarLetrero()
                }
            }
        } catch (_: Exception) {
            errorCamara()
        }
    }

    private fun ayuda() = if (laboratorio) R.string.ruta_ayuda_mesa else R.string.ruta_ayuda

    private fun mostrarLetrero(detectado: Letrero?, escena: String?) {
        if (!reanudada || !activa || isFinishing || isDestroyed) return
        if (detectado == null && escena == null) {
            ocultarLetrero()
            return
        }
        letrero.text = if (detectado == null) getString(R.string.ruta_escena, escena) else {
            val nombre = when (detectado) {
                Letrero.PUNTO_ENCUENTRO -> R.string.ruta_letrero_punto_encuentro
                Letrero.SALIDA -> R.string.ruta_letrero_salida
                Letrero.ESCALERAS -> R.string.ruta_letrero_escaleras
                Letrero.EXTINTOR -> R.string.ruta_letrero_extintor
                Letrero.PATIO -> R.string.ruta_letrero_patio
                Letrero.AULA -> R.string.ruta_letrero_aula
                Letrero.TERRAZA -> R.string.ruta_letrero_terraza
            }
            getString(R.string.ruta_letrero_detectado, getString(nombre))
        }
        letrero.isVisible = true
        letrero.removeCallbacks(borrarLetrero)
        letrero.postDelayed(borrarLetrero, 1800L)
    }

    private fun ocultarLetrero() {
        letrero.removeCallbacks(borrarLetrero)
        letrero.isVisible = false
    }

    private fun errorCamara() {
        activa = false
        bloquear.isVisible = false
        quitarSenal()
        ocultarLetrero()
        estado.setText(R.string.ruta_segura_camara_error)
        titulo.text = ""
        detalle.text = ""
    }

    private fun recibir(marcador: Marcador, instante: Long) {
        val edad = SystemClock.elapsedRealtime() - instante
        if (!activa || confirmando || edad >= VIGENCIA_MS ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val puntos = marcador.esquinas
        val vistaCamara = superficieAr ?: preview
        for (i in puntos.indices step 2) {
            if (puntos[i] !in 0f..vistaCamara.width.toFloat() ||
                puntos[i + 1] !in 0f..vistaCamara.height.toFloat()) return
        }
        leyoQr = true
        val indicacion = recorrido.leer(marcador.codigo)
        if (visible != indicacion) mostrar(indicacion)
        bloquear.isVisible = indicacion is Indicacion.Avance
        val superficie = superficieAr
        if (superficie == null) senal.mostrar(puntos, indicacion)
        else {
            val rotulo = when (indicacion) {
                is Indicacion.Avance -> when (indicacion.tramo.giro) {
                    Giro.SUBIR -> getString(R.string.ruta_rotulo_nivel, getString(R.string.ruta_subir), indicacion.siguiente.nombre)
                    Giro.BAJAR -> getString(R.string.ruta_rotulo_nivel, getString(R.string.ruta_bajar), indicacion.siguiente.nombre)
                    else -> indicacion.siguiente.nombre
                }
                is Indicacion.Llegada -> indicacion.punto.nombre
                is Indicacion.SinPaso -> getString(R.string.ruta_sin_paso)
                Indicacion.Desconocido -> ""
            }
            if (indicacion == Indicacion.Desconocido) modo.setText(R.string.ruta_3d_escaneando)
            else if (modo.text == getString(R.string.ruta_3d_escaneando) ||
                modo.text == getString(R.string.ruta_demo)) {
                modo.setText(if (laboratorio) R.string.ruta_3d_buscando_superficie else R.string.ruta_buscar_plan)
            }
            superficie.mostrar(marcador.codigo, indicacion, rotulo)
        }
        senal.removeCallbacks(caducar)
        senal.postDelayed(caducar, VIGENCIA_MS - edad)
    }

    private fun mostrar(indicacion: Indicacion) {
        visible = indicacion
        bloquear.isVisible = indicacion is Indicacion.Avance
        when (indicacion) {
            Indicacion.Desconocido -> {
                estado.setText(R.string.ruta_qr_ajeno)
                titulo.setText(R.string.ruta_escanear)
                detalle.setText(ayuda())
            }
            is Indicacion.SinPaso -> {
                estado.text = getString(R.string.ruta_posicion, indicacion.punto.nombre)
                titulo.setText(R.string.ruta_sin_paso)
                detalle.setText(R.string.ruta_detener)
            }
            is Indicacion.Llegada -> {
                estado.text = getString(R.string.ruta_posicion, indicacion.punto.nombre)
                titulo.setText(R.string.ruta_meta)
                detalle.setText(R.string.ruta_fin)
            }
            is Indicacion.Avance -> {
                val giro = when (indicacion.tramo.giro) {
                    Giro.FRENTE -> R.string.ruta_frente
                    Giro.IZQUIERDA -> R.string.ruta_izquierda
                    Giro.DERECHA -> R.string.ruta_derecha
                    Giro.VOLVER -> R.string.ruta_volver
                    Giro.SUBIR -> R.string.ruta_subir
                    Giro.BAJAR -> R.string.ruta_bajar
                }
                estado.text = getString(R.string.ruta_posicion, indicacion.punto.nombre)
                titulo.text = getString(R.string.ruta_siguiente, getString(giro),
                    indicacion.siguiente.nombre, indicacion.tramo.metros)
                detalle.text = getString(R.string.ruta_detalle, indicacion.meta.nombre,
                    indicacion.metrosRestantes, indicacion.siguiente.nombre)
            }
        }
    }

    private fun quitarSenal() {
        senal.removeCallbacks(caducar)
        senal.ocultar()
        superficieAr?.ocultar()
        bloquear.isVisible = false
        val paso = visible
        visible = null
        if (paso is Indicacion.Avance) {
            estado.text = getString(R.string.ruta_ultimo, paso.punto.nombre)
            titulo.text = getString(R.string.ruta_reenfocar, paso.siguiente.nombre)
            detalle.setText(R.string.ruta_sin_senal)
        }
    }

    private fun confirmarBloqueo() {
        if (!bloquear.isVisible) return
        val paso = visible as? Indicacion.Avance ?: return
        confirmando = true
        quitarSenal()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.ruta_bloqueo)
            .setMessage(getString(R.string.ruta_confirmar_bloqueo, paso.punto.nombre, paso.siguiente.nombre))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.ruta_recalcular) { _, _ ->
                mostrar(recorrido.bloquear(paso))
                quitarSenal()
            }
            .setOnDismissListener { confirmando = false }
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::recorrido.isInitialized) outState.putStringArrayList(BLOQUEOS, ArrayList(recorrido.bloqueos))
        outState.putBoolean(INSTALACION_AR, instalacionSolicitada)
        if (!usarAr && modo.isVisible) outState.putString("estado_qr", modo.text.toString())
        outState.putBoolean(MODO_AR, usarAr)
        super.onSaveInstanceState(outState)
    }

    override fun onPause() {
        reanudada = false
        if (usarAr) activa = false
        ocultarLetrero()
        quitarSenal()
        superficieAr?.pausar()
        super.onPause()
    }

    override fun onDestroy() {
        cerrarAr()
        camara?.clearImageAnalysisAnalyzer()
        camara?.unbind()
        lectorLetreros?.close()
        executor.shutdown()
        super.onDestroy()
    }
}
