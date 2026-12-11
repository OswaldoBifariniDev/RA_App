package com.riesgosra.app.login.model.data

data class UsuarioRegistro(
    val idUsuario: String = "",
    val nombreApellido: String = "",
    val numeroIdentificacion: String = "",
    val correoElectronico: String = "",
    val contrasena: String = "",
    val tipoIdentificacion: String = ""
)