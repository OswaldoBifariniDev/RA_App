package com.riesgosra.app.perfil.model

import android.content.Context
import com.riesgosra.app.login.model.data.SesionManager

class PerfilRepository(context: Context) {

    private val sesionManager = SesionManager(context)

    private val preferencias = context.getSharedPreferences(
        "personalizacion_perfil",
        Context.MODE_PRIVATE
    )

    private fun obtenerClave(campo: String): String? {

        val idUsuario = sesionManager.obtenerIdUsuario()

        return if (idUsuario > 0) {
            "${campo}_$idUsuario"
        } else {
            null
        }
    }

    fun obtenerPerfil(): PerfilUsuario {

        val nombreCompleto = sesionManager.obtenerNombre()

        return PerfilUsuario(
            nombreMostrar = nombreCompleto.ifBlank { "Usuario" },
            nombresCompletos = nombreCompleto.ifBlank {
                "No registrado"
            },
            correoElectronico = sesionManager.obtenerCorreo().ifBlank {
                "No registrado"
            },
            descripcion = obtenerDescripcion()
        )
    }

    fun obtenerDescripcion(): String {

        val clave = obtenerClave("descripcion") ?: return ""

        return preferencias.getString(clave, "").orEmpty()
    }

    fun guardarDescripcion(descripcion: String): Boolean {

        val clave = obtenerClave("descripcion") ?: return false

        preferencias.edit()
            .putString(clave, descripcion)
            .apply()

        return true
    }

    fun obtenerFoto(): String? {

        val clave = obtenerClave("foto") ?: return null

        return preferencias.getString(clave, null)
    }

    fun guardarFoto(uri: String): Boolean {

        val clave = obtenerClave("foto") ?: return false

        preferencias.edit()
            .putString(clave, uri)
            .apply()

        return true
    }
}