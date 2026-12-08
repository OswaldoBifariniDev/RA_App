package com.riesgosra.app.analisis.model

import android.graphics.Bitmap
import android.util.Base64
import com.riesgosra.app.BuildConfig
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Consulta el análisis compartido; la clave del proveedor nunca llega al dispositivo. */
class GeminiAnalisisRepository(
    private val direccionServicio: String = BuildConfig.ANALISIS_API_URL
) {
    @Volatile private var tokenSesion: String? = null
    @Volatile private var conexion: HttpURLConnection? = null
    @Volatile private var cerrado = false
    var tokensUltimoAnalisis: Int = 0
        private set

    fun configurarSesion(token: String?) {
        tokenSesion = token?.takeIf { valor ->
            valor.isNotBlank() && valor.all { it.code in 33..126 }
        }
    }

    fun analizar(foto: Bitmap): ResultadoAnalisis {
        check(!cerrado)
        check(direccionServicio.isNotBlank()) {
            "El servicio compartido todavía no está configurado. Informa al responsable de la aplicación."
        }
        val direccion = URL("${direccionServicio}api/analisis")
        check(direccion.protocol == "https" || esDireccionLocal(direccion)) {
            "El servicio de análisis debe utilizar una conexión HTTPS."
        }
        val imagen = ByteArrayOutputStream().use { salida ->
            check(foto.compress(Bitmap.CompressFormat.JPEG, 85, salida))
            Base64.encodeToString(salida.toByteArray(), Base64.NO_WRAP)
        }
        val cuerpo = JSONObject()
            .put("imagenBase64", imagen)
            .put("mimeType", "image/jpeg")
            .toString().toByteArray(Charsets.UTF_8)
        val solicitud = direccion.openConnection() as HttpURLConnection
        conexion = solicitud
        try {
            check(!cerrado)
            solicitud.requestMethod = "POST"
            solicitud.instanceFollowRedirects = false
            solicitud.connectTimeout = 15_000
            // El plan gratuito puede necesitar tiempo para iniciar ambos servicios.
            solicitud.readTimeout = 180_000
            solicitud.doOutput = true
            solicitud.setFixedLengthStreamingMode(cuerpo.size)
            solicitud.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            solicitud.setRequestProperty("Accept", "application/json")
            // Las pruebas HTTP locales no transmiten la credencial de inicio de sesión.
            if (direccion.protocol == "https") {
                tokenSesion?.let { solicitud.setRequestProperty("Authorization", "Bearer $it") }
            }
            solicitud.outputStream.use { it.write(cuerpo) }
            val codigo = solicitud.responseCode
            val flujo = if (codigo in 200..299) solicitud.inputStream else solicitud.errorStream
            val contenido = flujo?.bufferedReader(Charsets.UTF_8)?.use { lector ->
                val texto = StringBuilder()
                val bloque = CharArray(2048)
                var leidos = lector.read(bloque)
                while (leidos != -1) {
                    check(texto.length + leidos <= 32_768) {
                        "El servicio devolvió una respuesta demasiado grande."
                    }
                    texto.append(bloque, 0, leidos)
                    leidos = lector.read(bloque)
                }
                texto.toString()
            }.orEmpty()
            val respuesta = runCatching { JSONObject(contenido) }.getOrNull()
            check(codigo in 200..299) { mensajeError(codigo, respuesta) }
            checkNotNull(respuesta) { "El servicio devolvió una respuesta que no se pudo leer." }
            return runCatching {
                val acciones = respuesta.getJSONArray("acciones")
                check(acciones.length() in 3..5)
                ResultadoAnalisis(
                    resumen = (respuesta.opt("resumen") as? String)?.trim()
                        ?: error("El resumen no es texto."),
                    acciones = List(acciones.length()) {
                        (acciones.opt(it) as? String)?.trim() ?: error("La acción no es texto.")
                    }
                ).also {
                    tokensUltimoAnalisis = respuesta.optInt("tokensTotales", 0).coerceAtLeast(0)
                }
            }.getOrElse {
                error("El servicio no devolvió un resumen y acciones válidos. Vuelve a intentarlo.")
            }
        } finally {
            solicitud.disconnect()
            conexion = null
        }
    }

    private fun mensajeError(codigo: Int, respuesta: JSONObject?): String {
        val mensaje = respuesta?.optString("mensaje")?.trim()
            ?.takeIf { it.isNotEmpty() && it.length <= 360 }
        return when (codigo) {
            401, 403 -> "Tu sesión no permite consultar el análisis. Vuelve a iniciar sesión."
            404 -> "El servicio compartido de análisis todavía no está disponible. Informa al responsable."
            413, 422 -> mensaje ?: "No se pudo analizar esta fotografía. Prueba con otra imagen."
            429 -> mensaje ?: "Se alcanzó el límite temporal de consultas. Espera y vuelve a intentar."
            else -> mensaje ?: "El servicio de análisis no está disponible temporalmente (HTTP $codigo)."
        }
    }

    private fun esDireccionLocal(direccion: URL): Boolean {
        if (direccion.protocol != "http") return false
        val host = direccion.host
        if (host == "localhost" || host == "127.0.0.1") return true
        val partes = host.split('.').map { it.toIntOrNull() ?: return false }
        if (partes.size != 4 || partes.any { it !in 0..255 }) return false
        return partes[0] == 10 || (partes[0] == 192 && partes[1] == 168) ||
            (partes[0] == 172 && partes[1] in 16..31)
    }

    fun cerrar() {
        cerrado = true
        tokenSesion = null
        conexion?.disconnect()
    }
}
