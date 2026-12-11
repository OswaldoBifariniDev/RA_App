package com.riesgosra.app.login.model.data

data class UsuarioAutenticado(
    val idUsuario: Int,
    val identificadorUsuario: String,
    val rolUsuario: String,
    val nombreApellido: String = "",
    val correoElectronico: String = ""
)