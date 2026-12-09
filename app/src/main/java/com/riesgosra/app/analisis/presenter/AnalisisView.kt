package com.riesgosra.app.analisis.presenter

import android.graphics.Bitmap
import com.riesgosra.app.analisis.model.ResultadoAnalisis

interface AnalisisView {
    fun mostrarEstado(foto: Bitmap?, ocupado: Boolean, resultado: ResultadoAnalisis?, error: String?)
}
