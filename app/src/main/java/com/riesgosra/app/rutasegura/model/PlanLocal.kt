package com.riesgosra.app.rutasegura.model

import android.content.res.AssetManager
import com.riesgosra.app.BuildConfig

class PlanLocal private constructor(val plan: PlanEvacuacion, val laboratorio: Boolean) {
    companion object {
        /** Si el archivo institucional existe pero es inválido, nunca sustituirlo por una práctica. */
        fun cargar(assets: AssetManager): PlanLocal? = runCatching {
            val archivo = "plan_evacuacion.json"
            val laboratorio = BuildConfig.DEBUG && archivo !in checkNotNull(assets.list(""))
            val ruta = if (laboratorio) "laboratorio.json" else archivo
            val plan = assets.open(ruta).bufferedReader().use { PlanEvacuacion.leer(it.readText()) }
            require(laboratorio == (plan.id == "LAB01"))
            PlanLocal(plan, laboratorio)
        }.getOrNull()
    }
}
