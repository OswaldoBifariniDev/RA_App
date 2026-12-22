package com.riesgosra.app.login.presenter

import android.util.Patterns
import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.MutableLiveData
import com.riesgosra.app.login.model.data.UsuarioRegistro
import com.riesgosra.app.login.model.repository.UsuarioRepository
import java.util.Locale

class RegistroViewModel : ViewModel() {

    private val repositorio = UsuarioRepository()
    private val estadoRegistroEnCurso = MutableLiveData(false)
    val registroEnCurso: LiveData<Boolean> = estadoRegistroEnCurso

    val registroExitoso = MutableLiveData<Boolean>()
    val mensajeError = MutableLiveData<String>()

    fun validarRegistro(
        nombre: String,
        identificacion: String,
        correo: String,
        contrasena: String,
        tipoIdentificacion: String
    ) {
        if (estadoRegistroEnCurso.value == true) return

        val nombreLimpio = nombre.trim()
        val identificacionLimpia = identificacion.trim()
        val correoLimpio = correo.trim().lowercase(Locale.ROOT)

        // Validar campos obligatorios
        if (nombreLimpio.isBlank() ||
            identificacionLimpia.isBlank() ||
            correoLimpio.isBlank() ||
            contrasena.isBlank()
        ) {
            mensajeError.value = "Todos los campos son obligatorios"
            return
        }

        // Validar nombre y apellido
        val patronNombre = Regex(
            "^[\\p{L}\\p{M}]+(?:[ '\\u2019-]+[\\p{L}\\p{M}]+)*$"
        )

        if (!patronNombre.matches(nombreLimpio) ||
            nombreLimpio.length > 150
        ) {
            mensajeError.value =
                "Ingrese un nombre válido, sin números ni símbolos extraños"
            return
        }

        // Validación básica de identificación
        // Validar cédula o pasaporte
        when (tipoIdentificacion) {

            "cedula" -> {

                if (!validarCedula(identificacionLimpia)) {
                    mensajeError.value =
                        "Ingrese una cédula ecuatoriana válida"
                    return
                }
            }

            "pasaporte" -> {

                val patronPasaporte =
                    Regex("^[A-Za-z0-9][A-Za-z0-9-]{2,28}[A-Za-z0-9]$")

                if (!patronPasaporte.matches(identificacionLimpia)) {
                    mensajeError.value =
                        "Ingrese un número de pasaporte válido"
                    return
                }
            }

            else -> {
                mensajeError.value =
                    "Seleccione un tipo de identificación válido"
                return
            }
        }

        // Validar correo electrónico
        if (!Patterns.EMAIL_ADDRESS.matcher(correoLimpio).matches() ||
            correoLimpio.length > 254
        ) {
            mensajeError.value =
                "Ingrese un correo electrónico válido"
            return
        }

        // Validar longitud de contraseña
        if (Character.codePointCount(
                contrasena, 0, contrasena.length
            ) !in 8..64 ||
            contrasena.toByteArray(Charsets.UTF_8).size > 72
        ) {
            mensajeError.value =
                "La contraseña debe tener entre 8 y 64 caracteres, sin superar 72 bytes"
            return
        }

        // Validar letra mayúscula
        if (!contrasena.any { it.isUpperCase() }) {
            mensajeError.value =
                "La contraseña debe incluir una letra mayúscula"
            return
        }

        // Validar letra minúscula
        if (!contrasena.any { it.isLowerCase() }) {
            mensajeError.value =
                "La contraseña debe incluir una letra minúscula"
            return
        }

        // Validar número
        if (!contrasena.any { it in '0'..'9' }) {
            mensajeError.value =
                "La contraseña debe incluir un número"
            return
        }

        // Validar carácter especial
        if (!Regex("[\\p{P}\\p{S}]").containsMatchIn(contrasena)) {
            mensajeError.value =
                "La contraseña debe incluir un carácter especial"
            return
        }

        if (contrasena.any { it.isISOControl() }) {
            mensajeError.value =
                "La contraseña contiene caracteres no permitidos"
            return
        }

        // Crear usuario con los datos validados
        val nuevoUsuario = UsuarioRegistro(
            nombreApellido = nombreLimpio,
            numeroIdentificacion = identificacionLimpia,
            correoElectronico = correoLimpio,
            contrasena = contrasena,
            tipoIdentificacion = tipoIdentificacion
        )

        // Enviar los datos a la API
        estadoRegistroEnCurso.value = true

        repositorio.registrarUsuario(
            usuario = nuevoUsuario,
            alExito = {
                estadoRegistroEnCurso.value = false
                registroExitoso.value = true
            },
            alError = { error ->
                estadoRegistroEnCurso.value = false
                mensajeError.value = error
            }
        )
    }

    // Validar cédula ecuatoriana
    private fun validarCedula(cedula: String): Boolean {

        // Comprobar que tenga exactamente 10 números
        if (!cedula.matches(Regex("^[0-9]{10}$"))) {
            return false
        }

        // Rechazar números con todos sus dígitos iguales
        if (cedula.all { it == cedula[0] }) {
            return false
        }

        // Validar código inicial
        val provincia = cedula.substring(0, 2).toInt()

        if (provincia !in 1..24 && provincia != 30) {
            return false
        }

        // Calcular el dígito verificador
        var suma = 0

        for (i in 0 until 9) {

            var digito = cedula[i].digitToInt()

            if (i % 2 == 0) {

                digito *= 2

                if (digito > 9) {
                    digito -= 9
                }
            }

            suma += digito
        }

        val digitoVerificador = (10 - suma % 10) % 10

        return digitoVerificador == cedula[9].digitToInt()
    }

    override fun onCleared() {
        repositorio.cerrar()
        super.onCleared()
    }
}
