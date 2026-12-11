package com.riesgosra.app.login.model.network

import com.riesgosra.app.login.model.data.UsuarioAutenticado
import com.riesgosra.app.network.apiconfig
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class ApiService {

    companion object {
        private const val BASE_URL = apiconfig.BASE_URL
        private const val URL_LOGIN = "${BASE_URL}login.php"
        private const val URL_RUTA_PROTEGIDA = "${BASE_URL}ruta_protegida.php"
    }

    fun iniciarSesion(
        request: InicioSesionRequest
    ): InicioSesionResponse {
        val url = URL(URL_LOGIN)

        val connection = url.openConnection() as HttpURLConnection

        return try {
            connection.requestMethod = "POST"
            connection.connectTimeout = apiconfig.CONNECT_TIMEOUT_MS
            connection.readTimeout = apiconfig.READ_TIMEOUT_MS
            connection.doOutput = true

            connection.setRequestProperty(
                "Content-Type",
                "application/json; charset=UTF-8"
            )

            connection.setRequestProperty(
                "Accept",
                "application/json"
            )

            val jsonRequest = JSONObject().apply {
                put(
                    "identificadorUsuario",
                    request.identificadorUsuario
                )

                put(
                    "contrasena",
                    request.contrasena
                )
            }

            connection.outputStream.use { outputStream ->
                outputStream.write(
                    jsonRequest.toString().toByteArray(Charsets.UTF_8)
                )
            }

            val responseCode = connection.responseCode

            val responseStream =
                if (responseCode in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

            val responseBody = BufferedReader(
                InputStreamReader(
                    responseStream,
                    Charsets.UTF_8
                )
            ).use { reader ->
                reader.readText()
            }

            if (responseCode !in 200..299) {
                val mensaje = runCatching {
                    JSONObject(responseBody).optString("mensaje")
                }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: "No fue posible iniciar sesion (HTTP $responseCode)."
                return InicioSesionResponse(
                    autenticado = false,
                    mensaje = mensaje,
                    token = null,
                    usuario = null
                )
            }

            convertirRespuesta(
                responseBody
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun convertirRespuesta(
        responseBody: String
    ): InicioSesionResponse {
        val jsonResponse = JSONObject(responseBody)

        val usuarioJson =
            jsonResponse.optJSONObject("usuario")

        val usuario = usuarioJson?.let {
            UsuarioAutenticado(
                idUsuario = it.getInt("idUsuario"),
                identificadorUsuario =
                    it.getString("identificadorUsuario"),
                rolUsuario =
                    it.getString("rolUsuario"),
                nombreApellido =
                    it.optString("nombreApellido", ""),
                correoElectronico =
                    it.optString("correoElectronico", "")
            )
        }

        return InicioSesionResponse(
            autenticado =
                jsonResponse.getBoolean("autenticado"),
            mensaje =
                jsonResponse.getString("mensaje"),
            token =
                (jsonResponse.opt("token") as? String)
                    ?.takeIf { it.isNotBlank() },
            usuario = usuario
        )
    }

    fun accederRutaProtegida(
        token: String
    ): Pair<Boolean, String> {

        val url = URL(URL_RUTA_PROTEGIDA)

        val connection = url.openConnection() as HttpURLConnection

        return try {
            connection.requestMethod = "GET"
            connection.connectTimeout = apiconfig.CONNECT_TIMEOUT_MS
            connection.readTimeout = apiconfig.READ_TIMEOUT_MS

            connection.setRequestProperty(
                "Accept",
                "application/json"
            )

            connection.setRequestProperty(
                "Authorization",
                "Bearer $token"
            )

            val responseCode = connection.responseCode

            val responseStream =
                if (responseCode in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

            val responseBody = BufferedReader(
                InputStreamReader(
                    responseStream,
                    Charsets.UTF_8
                )
            ).use { reader ->
                reader.readText()
            }

            val jsonResponse = JSONObject(responseBody)

            val autorizado =
                jsonResponse.optBoolean(
                    "autorizado",
                    false
                )

            val mensaje =
                jsonResponse.optString(
                    "mensaje",
                    "Respuesta desconocida."
                )

            Pair(
                autorizado,
                mensaje
            )
        } finally {
            connection.disconnect()
        }
    }
}
