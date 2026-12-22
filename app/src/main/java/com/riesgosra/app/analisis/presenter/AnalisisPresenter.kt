package com.riesgosra.app.analisis.presenter

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.ViewModel
import com.riesgosra.app.analisis.model.GeminiAnalisisRepository
import com.riesgosra.app.analisis.model.ResultadoAnalisis
import java.io.File
import java.io.InputStream
import java.net.SocketTimeoutException
import java.util.concurrent.Executors

class AnalisisPresenter : ViewModel() {
    private val repositorio = GeminiAnalisisRepository()
    private val ejecutor = Executors.newSingleThreadExecutor()
    private val principal = Handler(Looper.getMainLooper())
    private var vista: AnalisisView? = null
    @Volatile private var cerrado = false
    private var foto: Bitmap? = null
    private var ocupado = false
    private var resultado: ResultadoAnalisis? = null
    private var error: String? = null
    val tokensUltimoAnalisis: Int get() = repositorio.tokensUltimoAnalisis

    fun adjuntar(vista: AnalisisView, tokenSesion: String? = null) {
        this.vista = vista
        repositorio.configurarSesion(tokenSesion)
        actualizar()
    }

    fun separar() { vista = null }

    fun cargarFoto(archivo: File) {
        val aceptada = cargarFoto("No se pudo leer la fotografía. Vuelve a tomarla desde un lugar seguro.") {
            try {
                decodificarFoto(archivo)
            } finally {
                archivo.delete()
            }
        }
        if (!aceptada) archivo.delete()
    }

    fun cargarFotoDeGaleria(directorio: File, mensajeError: String, abrirImagen: () -> InputStream?) {
        cargarFoto(mensajeError) {
            val archivo = File.createTempFile("analisis_", ".jpg", directorio)
            try {
                checkNotNull(abrirImagen()).use { entrada ->
                    archivo.outputStream().use { salida ->
                        val bloque = ByteArray(8192)
                        var total = 0
                        var leidos = entrada.read(bloque)
                        while (leidos != -1) {
                            total += leidos
                            check(total <= MAX_BYTES_GALERIA)
                            salida.write(bloque, 0, leidos)
                            leidos = entrada.read(bloque)
                        }
                    }
                }
                decodificarFoto(archivo)
            } finally {
                archivo.delete()
            }
        }
    }

    private fun cargarFoto(mensajeError: String, cargar: () -> Bitmap): Boolean {
        if (ocupado || cerrado) return false
        ocupado = true
        foto = null
        resultado = null
        error = null
        actualizar()
        ejecutor.execute {
            val carga = runCatching(cargar)
            principal.post {
                if (!cerrado) {
                    ocupado = false
                    carga.fold(
                        onSuccess = {
                            foto = it
                            analizar()
                        },
                        onFailure = {
                            error = mensajeError
                            actualizar()
                        }
                    )
                }
            }
        }
        return true
    }

    private fun decodificarFoto(archivo: File): Bitmap {
        val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(archivo.path, limites)
        check(limites.outWidth > 0 && limites.outHeight > 0)
        var muestra = 1
        while (maxOf(limites.outWidth, limites.outHeight) / muestra > 1600) muestra *= 2
        val imagen = BitmapFactory.decodeFile(archivo.path, BitmapFactory.Options().apply {
            inSampleSize = muestra
        }) ?: error("No se pudo abrir la fotografía.")
        val orientacion = ExifInterface(archivo.path).getAttributeInt(
            ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        val matriz = Matrix().apply {
            when (orientacion) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(270f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(270f)
            }
        }
        return Bitmap.createBitmap(imagen, 0, 0, imagen.width, imagen.height, matriz, true)
    }

    fun analizar() {
        if (ocupado) return
        val imagen = foto
        if (imagen == null) {
            error = "Toma o elige una fotografía antes de analizar."
            actualizar()
            return
        }
        ocupado = true
        resultado = null
        error = null
        actualizar()
        ejecutor.execute {
            val analisis = runCatching { repositorio.analizar(imagen) }
            principal.post {
                if (!cerrado) {
                    ocupado = false
                    analisis.fold(
                        onSuccess = { resultado = it },
                        onFailure = {
                            error = when (it) {
                                is IllegalStateException -> it.message
                                is SocketTimeoutException -> "El servicio tardó demasiado. Revisa la conexión y vuelve a intentarlo."
                                else -> "No se pudo conectar con el servicio de análisis. Comprueba el Wi-Fi o los datos móviles y vuelve a intentar."
                            }
                        }
                    )
                    actualizar()
                }
            }
        }
    }

    private fun actualizar() { vista?.mostrarEstado(foto, ocupado, resultado, error) }

    override fun onCleared() {
        cerrado = true
        vista = null
        foto = null
        repositorio.cerrar()
        ejecutor.shutdownNow()
        principal.removeCallbacksAndMessages(null)
        super.onCleared()
    }

    private companion object {
        const val MAX_BYTES_GALERIA = 15 * 1024 * 1024
    }
}
