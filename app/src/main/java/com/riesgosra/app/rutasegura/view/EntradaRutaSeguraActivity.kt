package com.riesgosra.app.rutasegura.view

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.commit
import com.riesgosra.app.R

/** Entrada al módulo local, sin crear sesión ni abrir secciones de la cuenta. */
class EntradaRutaSeguraActivity : AppCompatActivity(R.layout.activity_entrada_ruta_segura) {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            supportFragmentManager.commit { replace(R.id.contenedor_ruta_local, RutaSeguraMvpFragment()) }
        }
    }
}
