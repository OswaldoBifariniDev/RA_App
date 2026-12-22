package com.riesgosra.app.login.presenter

import android.util.Log
import com.riesgosra.app.login.model.data.SesionManager
import com.riesgosra.app.login.model.data.UsuarioAutenticado
import com.riesgosra.app.login.model.network.ApiService
import com.riesgosra.app.login.model.network.InicioSesionRequest
import java.util.concurrent.Executor
import java.util.concurrent.Executors

class LoginPresenter(
    private val view: LoginView,
    private val apiService: ApiService,
    private val sesionManager: SesionManager,
    private val mainExecutor: Executor
) {
    private val backgroundExecutor = Executors.newSingleThreadExecutor()
    private var destruido = false

    fun iniciarSesion(identificadorUsuario: String, contrasena: String) {
        view.limpiarErrores()
        val identificadorLimpio = identificadorUsuario.trim()
        if (identificadorLimpio.isEmpty()) {
            view.mostrarErrorIdentificador("Ingrese su correo electrónico o identificación.")
        }
        if (contrasena.isEmpty()) {
            view.mostrarErrorContrasena("Ingrese su contraseña.")
        }
        if (identificadorLimpio.isEmpty() || contrasena.isEmpty()) return

        sesionManager.cerrarSesion()
        view.mostrarCargando()
        val request = InicioSesionRequest(identificadorLimpio, contrasena)
        backgroundExecutor.execute {
            val respuesta = try {
                apiService.iniciarSesion(request)
            } catch (exception: Exception) {
                Log.e("LoginPresenter", "Error al iniciar sesión", exception)
                mostrarError("No fue posible conectar con la API.")
                return@execute
            }

            if (!respuesta.autenticado) {
                mostrarError(respuesta.mensaje)
                return@execute
            }

            val token = respuesta.token
            val usuario = respuesta.usuario
            if (token.isNullOrBlank() || usuario == null || usuario.idUsuario <= 0) {
                mostrarError("La API devolvió datos incompletos de la sesión.")
                return@execute
            }

            verificarAccesoProtegido(token, usuario)
        }
    }

    private fun verificarAccesoProtegido(token: String, usuario: UsuarioAutenticado) {
        val (autorizado, mensaje) = try {
            apiService.accederRutaProtegida(token)
        } catch (exception: Exception) {
            Log.e("LoginPresenter", "No fue posible verificar la sesión", exception)
            mostrarError("No fue posible validar la sesión.")
            return
        }

        if (!autorizado) {
            mostrarError(mensaje)
            return
        }

        completarEnVista {
            sesionManager.guardarSesion(token, usuario)
            view.abrirPantallaPrincipal()
        }
    }

    private fun mostrarError(mensaje: String) {
        completarEnVista { view.mostrarError(mensaje) }
    }

    private fun completarEnVista(accion: () -> Unit) {
        mainExecutor.execute {
            if (!destruido) {
                view.ocultarCargando()
                accion()
            }
        }
    }

    fun destruir() {
        destruido = true
        backgroundExecutor.shutdownNow()
    }
}
