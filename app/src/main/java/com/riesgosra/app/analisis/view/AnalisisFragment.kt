package com.riesgosra.app.analisis.view

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.view.ContextThemeWrapper
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.google.android.material.button.MaterialButton
import com.riesgosra.app.analisis.model.ResultadoAnalisis
import com.riesgosra.app.analisis.presenter.AnalisisPresenter
import com.riesgosra.app.analisis.presenter.AnalisisView
import com.riesgosra.app.R
import com.riesgosra.app.login.model.data.SesionManager
import java.io.File
import java.util.UUID

class AnalisisFragment : Fragment(), AnalisisView {
    private val presentador: AnalisisPresenter by activityViewModels()
    private var fotoPendiente: Uri? = null
    private var imagen: ImageView? = null
    private var tomarFoto: MaterialButton? = null
    private var reintentar: MaterialButton? = null
    private var progreso: ProgressBar? = null
    private var estado: TextView? = null
    private var contenedorResultado: LinearLayout? = null
    private var resultadoMostrado: ResultadoAnalisis? = null
    private var identificadorResultado: Int? = null
    private val accionesAbiertas = mutableSetOf<Int>()
    private var elegirFoto: MaterialButton? = null
    private var desplazamiento: ScrollView? = null

    private val galeria = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            runCatching {
                val archivo = File(requireContext().cacheDir, "analisis_${UUID.randomUUID()}.jpg")
                requireContext().contentResolver.openInputStream(uri).use { entrada ->
                    checkNotNull(entrada)
                    archivo.outputStream().use { salida ->
                        val buffer = ByteArray(8192)
                        var total = 0
                        var leidos = entrada.read(buffer)
                        while (leidos != -1) {
                            total += leidos
                            check(total <= 15 * 1024 * 1024) { getString(R.string.analisis_imagen_grande) }
                            salida.write(buffer, 0, leidos)
                            leidos = entrada.read(buffer)
                        }
                    }
                }
                presentador.cargarFoto(archivo)
            }.onFailure { mostrarMensaje(getString(R.string.analisis_error_imagen)) }
        }
    }

    private val camara = registerForActivityResult(ActivityResultContracts.TakePicture()) { exito ->
        val uri = fotoPendiente
        fotoPendiente = null
        if (uri != null) {
            requireContext().revokeUriPermission(uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            val archivo = File(requireContext().cacheDir, uri.lastPathSegment.orEmpty())
            if (exito && archivo.length() > 0) presentador.cargarFoto(archivo)
            else {
                archivo.delete()
                mostrarMensaje(getString(R.string.analisis_error_foto_guardada))
            }
        }
    }
    private val permisoCamara = registerForActivityResult(ActivityResultContracts.RequestPermission()) { permitido ->
        if (permitido) abrirCamara()
        else mostrarMensaje(getString(R.string.analisis_error_permiso_camara))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fotoPendiente = savedInstanceState?.getString("foto_pendiente")?.let(Uri::parse)
        if (savedInstanceState?.containsKey(IDENTIFICADOR_RESULTADO) == true) {
            identificadorResultado = savedInstanceState.getInt(IDENTIFICADOR_RESULTADO)
            accionesAbiertas.addAll(savedInstanceState.getIntArray(ACCIONES_ABIERTAS)?.toList().orEmpty())
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val contexto = ContextThemeWrapper(requireContext(), R.style.tema_riesgos)
        val columna = LinearLayout(contexto).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
            setBackgroundColor(ContextCompat.getColor(contexto, R.color.color_fondo))
        }
        fun texto(contenido: String, tamano: Float = 16f) = TextView(contexto).apply {
            text = contenido
            textSize = tamano
            setTextColor(ContextCompat.getColor(contexto, R.color.color_texto_principal))
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            setPadding(0, dp(8), 0, dp(12))
            columna.addView(this)
        }
        val cabecera = LinearLayout(contexto).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setBackgroundColor(ContextCompat.getColor(contexto, R.color.color_superficie))
        }
        cabecera.addView(ImageButton(contexto).apply {
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            setImageResource(R.drawable.ic_riesgos_volver)
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(contexto, R.color.color_principal))
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            contentDescription = getString(R.string.riesgos_volver)
            setOnClickListener { volver() }
        })
        cabecera.addView(TextView(contexto).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            text = getString(R.string.analisis_titulo)
            textSize = 22f
            setTextColor(ContextCompat.getColor(contexto, R.color.color_texto_principal))
            setTypeface(Typeface.create("sans-serif", Typeface.NORMAL), Typeface.BOLD)
            androidx.core.view.ViewCompat.setAccessibilityHeading(this, true)
        })
        texto(getString(R.string.analisis_introduccion))
        imagen = ImageView(contexto).apply {
            id = R.id.img_analisis_foto
            contentDescription = getString(R.string.analisis_foto_descripcion)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundResource(R.drawable.bg_icono_secundario)
            clipToOutline = true
            columna.addView(this, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(200)))
        }
        val botonesFoto = LinearLayout(contexto).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
                bottomMargin = dp(16)
            }
        }
        tomarFoto = MaterialButton(contexto).apply {
            id = R.id.btn_analisis_tomar_foto
            minHeight = resources.getDimensionPixelSize(R.dimen.altura_boton)
            minWidth = 0
            cornerRadius = dp(12)
            insetTop = 0
            insetBottom = 0
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(4)
            }
            setText(R.string.analisis_tomar_foto_corto)
            setIconResource(R.drawable.ic_camara_perfil)
            iconSize = dp(24)
            iconPadding = dp(8)
            setOnClickListener {
                ocultarTeclado()
                if (ContextCompat.checkSelfPermission(contexto, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    abrirCamara()
                } else permisoCamara.launch(Manifest.permission.CAMERA)
            }
            botonesFoto.addView(this)
        }
        elegirFoto = MaterialButton(contexto, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = R.id.btn_analisis_elegir_foto
            setText(R.string.analisis_elegir_foto_corto)
            minHeight = resources.getDimensionPixelSize(R.dimen.altura_boton)
            minWidth = 0
            cornerRadius = dp(12)
            insetTop = 0
            insetBottom = 0
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setIconResource(R.drawable.analisis_ic_galeria)
            iconSize = dp(24)
            iconPadding = dp(8)
            backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(contexto, R.color.color_superficie))
            strokeWidth = dp(1)
            strokeColor = ColorStateList.valueOf(ContextCompat.getColor(contexto, R.color.color_borde))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(4)
            }
            setOnClickListener { galeria.launch("image/*") }
            botonesFoto.addView(this)
        }
        columna.addView(botonesFoto)
        reintentar = MaterialButton(contexto).apply {
            id = R.id.btn_analisis_reintentar
            minHeight = resources.getDimensionPixelSize(R.dimen.altura_boton)
            cornerRadius = dp(12)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setText(R.string.analisis_reintentar)
            isVisible = false
            setOnClickListener { presentador.analizar() }
            columna.addView(this)
        }
        progreso = ProgressBar(contexto).apply {
            id = R.id.progress_analisis
            indeterminateTintList = ColorStateList.valueOf(ContextCompat.getColor(contexto, R.color.color_principal))
            columna.addView(this)
        }
        estado = texto(getString(R.string.analisis_inicio)).apply {
            id = R.id.txt_analisis_estado
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        contenedorResultado = LinearLayout(contexto).apply {
            id = R.id.layout_analisis_resultado
            orientation = LinearLayout.VERTICAL
            columna.addView(this)
        }
        texto(getString(R.string.analisis_aviso_breve), 14f).apply {
            setTextColor(ContextCompat.getColor(contexto, R.color.color_texto_secundario))
        }
        val scroll = ScrollView(contexto).apply {
            id = R.id.scroll_analisis
            isFillViewport = true
            addView(columna)
            desplazamiento = this
        }
        return LinearLayout(contexto).apply {
            orientation = LinearLayout.VERTICAL
            addView(cabecera)
            addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = volver()
            })
        presentador.adjuntar(this, SesionManager(requireContext()).obtenerToken())
    }

    private fun abrirCamara() {
        try {
            val contexto = requireContext()
            val archivo = File(contexto.cacheDir, "analisis_${UUID.randomUUID()}.jpg")
            archivo.createNewFile()
            val uri = Uri.Builder().scheme("content").authority("${contexto.packageName}.analisis.fotos")
                .appendPath(archivo.name).build()
            fotoPendiente = uri
            camara.launch(uri)
        } catch (_: ActivityNotFoundException) {
            limpiarFotoPendiente()
            mostrarMensaje(getString(R.string.analisis_error_sin_camara))
        } catch (_: Exception) {
            limpiarFotoPendiente()
            mostrarMensaje(getString(R.string.analisis_error_abrir_camara))
        }
    }

    private fun limpiarFotoPendiente() {
        fotoPendiente?.lastPathSegment?.let { File(requireContext().cacheDir, it).delete() }
        fotoPendiente = null
    }

    private fun mostrarMensaje(mensaje: String) {
        estado?.text = mensaje
        estado?.setTextColor(ContextCompat.getColor(requireContext(), R.color.color_error))
        estado?.isVisible = true
    }

    override fun mostrarEstado(foto: Bitmap?, ocupado: Boolean, resultado: ResultadoAnalisis?, error: String?) {
        val resultadoAnterior = resultadoMostrado
        imagen?.setImageBitmap(foto)
        imagen?.isVisible = foto != null
        tomarFoto?.isEnabled = !ocupado
        elegirFoto?.isEnabled = !ocupado
        reintentar?.isVisible = error != null && foto != null && !ocupado
        progreso?.isVisible = ocupado
        estado?.text = error ?: when {
            ocupado -> getString(R.string.analisis_procesando)
            else -> getString(R.string.analisis_inicio)
        }
        estado?.setTextColor(ContextCompat.getColor(requireContext(),
            if (error == null) R.color.color_texto_secundario else R.color.color_error))
        estado?.isVisible = ocupado || error != null || resultado == null
        mostrarResultado(resultado)
        if (resultado != null && resultado != resultadoAnterior) {
            desplazamiento?.post {
                desplazamiento?.smoothScrollTo(0, contenedorResultado?.top ?: 0)
            }
        }
    }

    private fun mostrarResultado(resultado: ResultadoAnalisis?) {
        val contenedor = contenedorResultado ?: return
        if (resultado == resultadoMostrado && contenedor.childCount > 0) return
        contenedor.removeAllViews()
        contenedor.isVisible = resultado != null
        resultadoMostrado = resultado
        if (resultado == null) {
            identificadorResultado = null
            accionesAbiertas.clear()
            return
        }
        if (identificadorResultado != resultado.hashCode()) accionesAbiertas.clear()
        identificadorResultado = resultado.hashCode()
        val contexto = contenedor.context
        val inflador = LayoutInflater.from(contexto)
        contenedor.addView(inflador.inflate(R.layout.analisis_tarjeta_resumen, contenedor, false).apply {
            findViewById<TextView>(R.id.txt_analisis_resumen).text = resultado.resumen
        })
        contenedor.addView(TextView(contexto).apply {
            setText(R.string.analisis_acciones_titulo)
            textSize = 18f
            setTextColor(ContextCompat.getColor(contexto, R.color.color_texto_principal))
            setTypeface(Typeface.create("sans-serif", Typeface.NORMAL), Typeface.BOLD)
            ViewCompat.setAccessibilityHeading(this, true)
        })
        contenedor.addView(TextView(contexto).apply {
            setText(R.string.analisis_acciones_ayuda)
            textSize = 14f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            setTextColor(ContextCompat.getColor(contexto, R.color.color_texto_secundario))
            setPadding(0, dp(4), 0, dp(12))
        })
        val acciones = LinearLayout(contexto).apply {
            id = R.id.layout_analisis_acciones
            orientation = LinearLayout.VERTICAL
        }
        resultado.acciones.forEachIndexed { posicion, indicacion ->
            val tarjeta = inflador.inflate(R.layout.analisis_item_accion, acciones, false)
            tarjeta.findViewById<TextView>(R.id.txt_analisis_numero_accion).apply {
                text = (posicion + 1).toString()
                contentDescription = getString(R.string.analisis_paso, posicion + 1, resultado.acciones.size)
            }
            configurarDetalleAccion(tarjeta, posicion, indicacion)
            acciones.addView(tarjeta)
        }
        contenedor.addView(acciones)
    }

    private fun configurarDetalleAccion(tarjeta: View, posicion: Int, indicacion: String) {
        val contenido = tarjeta.findViewById<TextView>(R.id.txt_analisis_accion)
        val boton = tarjeta.findViewById<MaterialButton>(R.id.btn_analisis_detalle_accion)
        contenido.text = indicacion
        contenido.ellipsize = TextUtils.TruncateAt.END
        fun actualizarDetalle() {
            val expandida = posicion in accionesAbiertas
            contenido.maxLines = if (expandida || posicion == 0) Int.MAX_VALUE else LINEAS_ACCION
            boton.setText(if (expandida) R.string.analisis_ver_menos else R.string.analisis_ver_completa)
            boton.setIconResource(if (expandida) R.drawable.analisis_ic_contraer else R.drawable.analisis_ic_expandir)
            boton.contentDescription = getString(
                if (expandida) R.string.analisis_contraer_accion else R.string.analisis_ver_accion,
                posicion + 1
            )
            ViewCompat.setStateDescription(boton, getString(
                if (expandida) R.string.analisis_estado_expandido else R.string.analisis_estado_contraido))
        }
        actualizarDetalle()
        contenido.doOnLayout {
            val disposicion = contenido.layout
            boton.isVisible = posicion != 0 && (posicion in accionesAbiertas ||
                (disposicion != null && (disposicion.lineCount > LINEAS_ACCION ||
                    (0 until disposicion.lineCount).any { disposicion.getEllipsisCount(it) > 0 })))
        }
        boton.setOnClickListener {
            if (!accionesAbiertas.add(posicion)) accionesAbiertas.remove(posicion)
            actualizarDetalle()
        }
    }

    private fun volver() {
        ocultarTeclado()
        (activity as? NavegacionAnalisis)?.volverDesdeAnalisis()
    }

    private fun ocultarTeclado() {
        val gestor = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        gestor.hideSoftInputFromWindow(view?.windowToken, 0)
    }

    private fun dp(valor: Int) = (valor * resources.displayMetrics.density).toInt()

    override fun onSaveInstanceState(outState: Bundle) {
        fotoPendiente?.let { outState.putString("foto_pendiente", it.toString()) }
        identificadorResultado?.let { outState.putInt(IDENTIFICADOR_RESULTADO, it) }
        outState.putIntArray(ACCIONES_ABIERTAS, accionesAbiertas.toIntArray())
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        presentador.separar()
        imagen = null
        tomarFoto = null
        reintentar = null
        progreso = null
        estado = null
        contenedorResultado = null
        resultadoMostrado = null
        elegirFoto = null
        desplazamiento = null
        super.onDestroyView()
    }

    private companion object {
        const val IDENTIFICADOR_RESULTADO = "identificador_resultado_analisis"
        const val ACCIONES_ABIERTAS = "acciones_abiertas_analisis"
        const val LINEAS_ACCION = 3
    }
}
