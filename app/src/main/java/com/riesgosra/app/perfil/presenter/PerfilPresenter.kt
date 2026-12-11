package com.riesgosra.app.perfil.presenter

import com.riesgosra.app.login.model.data.SesionManager
import com.riesgosra.app.perfil.model.PerfilRepository

class PerfilPresenter(
    private val view: PerfilView,
    private val repository: PerfilRepository,
    private val sesionManager: SesionManager
) {

    fun cargarPerfil() {
        view.mostrarPerfil(repository.obtenerPerfil())
    }

    fun guardarDescripcion(descripcion: String): Boolean {

        val guardado = repository.guardarDescripcion(
            descripcion.trim()
        )

        if (guardado) {
            cargarPerfil()
        }

        return guardado
    }

    fun cerrarSesion() {
        sesionManager.cerrarSesion()
        view.abrirInicioSesion()
    }
}