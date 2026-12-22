package com.riesgosra.app.rutasegura.view

import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.riesgosra.app.R
import com.riesgosra.app.rutasegura.model.EscenarioRuta
import com.riesgosra.app.rutasegura.model.Giro
import com.riesgosra.app.rutasegura.model.Indicacion
import com.riesgosra.app.rutasegura.model.Marcador
import com.riesgosra.app.rutasegura.model.PlanLocal
import com.riesgosra.app.rutasegura.model.RutaSeguraModelo
import com.riesgosra.app.rutasegura.presenter.RecorridoPresenter
import java.util.concurrent.Executors

class CamaraRutaSeguraActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_ESCENARIO = "com.riesgosra.app.rutasegura.EXTRA_ESCENARIO"
        private const val VIGENCIA_MS = 550L
        private const val BLOQUEOS = "bloqueos"
    }

    private lateinit var preview: PreviewView
    private lateinit var senal: SenalRutaView
    private lateinit var estado: TextView
    private lateinit var titulo: TextView
    private lateinit var detalle: TextView
    private lateinit var bloquear: View
    private lateinit var recorrido: RecorridoPresenter
    private var camara: LifecycleCameraController? = null
    private val executor = Executors.newSingleThreadExecutor()
    private var laboratorio = false
    private var visible: Indicacion? = null
    private var confirmando = false
    private var activa = false
    private val caducar = Runnable { quitarSenal() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_camara_ruta_segura)
        preview = findViewById(R.id.preview_camara)
        senal = findViewById(R.id.senal_ruta)
        estado = findViewById(R.id.txt_estado_camara)
        titulo = findViewById(R.id.txt_titulo_entorno)
        detalle = findViewById(R.id.txt_mensaje_recorrido)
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
        iniciarCamara()
    }

    private fun iniciarCamara() {
        try {
            val controlador = LifecycleCameraController(this)
            camara = controlador
            controlador.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
            controlador.setImageAnalysisAnalyzer(executor, AnalizadorRuta { marcador, instante ->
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
                } else quitarSenal()
            }
        } catch (_: Exception) {
            errorCamara()
        }
    }

    private fun ayuda() = if (laboratorio) R.string.ruta_ayuda_mesa else R.string.ruta_ayuda

    private fun errorCamara() {
        activa = false
        bloquear.isVisible = false
        quitarSenal()
        estado.setText(R.string.ruta_segura_camara_error)
        titulo.text = ""
        detalle.text = ""
    }

    private fun recibir(marcador: Marcador, instante: Long) {
        val edad = SystemClock.elapsedRealtime() - instante
        if (!activa || confirmando || edad >= VIGENCIA_MS ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val puntos = marcador.esquinas
        for (i in puntos.indices step 2) {
            if (puntos[i] !in 0f..preview.width.toFloat() ||
                puntos[i + 1] !in 0f..preview.height.toFloat()) return
        }
        val indicacion = recorrido.leer(marcador.codigo)
        if (visible != indicacion) mostrar(indicacion)
        senal.mostrar(puntos, indicacion)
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
        super.onSaveInstanceState(outState)
    }

    override fun onPause() {
        quitarSenal()
        super.onPause()
    }

    override fun onDestroy() {
        camara?.clearImageAnalysisAnalyzer()
        camara?.unbind()
        executor.shutdown()
        super.onDestroy()
    }
}
