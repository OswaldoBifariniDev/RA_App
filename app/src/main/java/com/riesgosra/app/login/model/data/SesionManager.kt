package com.riesgosra.app.login.model.data

import android.content.Context

class SesionManager(context: Context) {

    companion object {
        private const val NOMBRE_PREFERENCIAS = "sesion_usuario"
        private const val CLAVE_TOKEN = "token"
        private const val CLAVE_ID_USUARIO = "id_usuario"
        private const val CLAVE_NOMBRE = "nombre_apellido"
        private const val CLAVE_CORREO = "correo_electronico"
    }

    private val preferencias = context.getSharedPreferences(
        NOMBRE_PREFERENCIAS,
        Context.MODE_PRIVATE
    )

    // Guardar token de autenticación
    fun guardarToken(token: String) {
        preferencias.edit()
            .putString(CLAVE_TOKEN, token)
            .apply()
    }

    fun obtenerToken(): String? {
        return preferencias.getString(CLAVE_TOKEN, null)
    }

    // Guardar información del usuario autenticado
    fun guardarDatosUsuario(usuario: UsuarioAutenticado) {
        preferencias.edit()
            .putInt(CLAVE_ID_USUARIO, usuario.idUsuario)
            .putString(CLAVE_NOMBRE, usuario.nombreApellido)
            .putString(CLAVE_CORREO, usuario.correoElectronico)
            .apply()
    }

    // Obtener ID del usuario
    fun obtenerIdUsuario(): Int {
        return preferencias.getInt(CLAVE_ID_USUARIO, 0)
    }

    // Obtener nombre completo
    fun obtenerNombre(): String {
        return preferencias.getString(CLAVE_NOMBRE, "").orEmpty()
    }

    // Obtener correo electrónico
    fun obtenerCorreo(): String {
        return preferencias.getString(CLAVE_CORREO, "").orEmpty()
    }

    // Eliminar información al cerrar sesión
    fun cerrarSesion() {
        preferencias.edit()
            .remove(CLAVE_TOKEN)
            .remove(CLAVE_ID_USUARIO)
            .remove(CLAVE_NOMBRE)
            .remove(CLAVE_CORREO)
            .apply()
    }
}