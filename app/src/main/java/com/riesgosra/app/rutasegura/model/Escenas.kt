package com.riesgosra.app.rutasegura.model

import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.sqrt

/** Clasificador experimental por centroides de gradientes. Sin acceso al plan de ruta. */
class Escenas(private val centros: List<FloatArray>) {
    init {
        require(centros.size == clases.size && centros.all { v ->
            v.size == 64 && v.all { it.isFinite() && it in 0f..1f }
        })
    }

    fun reconocer(vector: FloatArray): String? {
        val scores = centros.map { c -> vector.indices.sumOf { (vector[it] * c[it]).toDouble() } }
        val mejores = scores.indices.sortedByDescending { scores[it] }
        val primero = mejores.first()
        if (primero == clases.lastIndex || scores[primero] < .80 ||
            scores[primero] - scores[mejores[1]] < .045) return null
        return clases[primero].replace('_', ' ')
    }

    companion object {
        val clases = listOf("pasillo", "aula", "extintor", "incendio", "senal_zona_segura", "otro")

        fun normalizar(v: FloatArray): FloatArray {
            val norma = sqrt(v.sumOf { (it * it).toDouble() }).toFloat().coerceAtLeast(.001f)
            return FloatArray(v.size) { v[it] / norma }
        }

        fun rasgos(y: ByteBuffer, w: Int, h: Int, stride: Int, giro: Int): FloatArray {
            val lado = minOf(w, h)
            val muestra = IntArray(32 * 32)
            for (j in 0..31) for (i in 0..31) {
                val x = (w - lado) / 2 + (2 * i + 1) * lado / 64
                val fila = (h - lado) / 2 + (2 * j + 1) * lado / 64
                val destino = when (giro) {
                    90 -> i * 32 + 31 - j
                    180 -> 1023 - j * 32 - i
                    270 -> (31 - i) * 32 + j
                    else -> j * 32 + i
                }
                muestra[destino] = y.get(fila * stride + x).toInt() and 255
            }
            val hist = FloatArray(64)
            for (j in 1..30) for (i in 1..30) {
                val k = j * 32 + i
                val dx = muestra[k+1] - muestra[k-1]
                val dy = muestra[k+32] - muestra[k-32]
                val bin = when {
                    abs(dx) > 2 * abs(dy) -> 0
                    abs(dy) > 2 * abs(dx) -> 1
                    dx * dy > 0 -> 2
                    else -> 3
                }
                hist[(j / 8 * 4 + i / 8) * 4 + bin] += (abs(dx) + abs(dy)).toFloat()
            }
            return normalizar(hist)
        }
    }
}
