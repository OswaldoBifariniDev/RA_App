package com.riesgosra.app.analisis.model

data class ResultadoAnalisis(
    val resumen: String,
    val acciones: List<String>
) {
    init {
        require(resumen.isNotBlank() && resumen.length <= 600)
        require(acciones.size in 3..5)
        require(acciones.all { it.isNotBlank() && it.length <= 360 })
    }
}
