package com.riesgosra.app.rutasegura.view

import com.riesgosra.app.rutasegura.model.Giro

/** Proyección oblicua sobre los ejes del QR. No estima profundidad métrica. */
internal class PrismaQr {
    companion object {
        const val DX = 8f
        const val DY = 13f
        private val u = floatArrayOf(0f, 40f, 16f, 16f, -16f, -16f, -40f)
        private val v = floatArrayOf(-42f, -4f, -4f, 34f, 34f, -4f, -4f)
    }

    val x = FloatArray(7)
    val y = FloatArray(7)

    fun preparar(p: FloatArray, giro: Giro): Boolean {
        val ax = p[4] - p[2]
        val ay = p[5] - p[3]
        val bx = p[0] - p[2]
        val by = p[1] - p[3]
        val area = ax * by - ay * bx
        if (area < 900f || area < .25f * maxOf(ax*ax + ay*ay, bx*bx + by*by)) return false
        for (i in u.indices) {
            when (giro) {
                Giro.IZQUIERDA -> { x[i] = v[i]; y[i] = -u[i] }
                Giro.DERECHA -> { x[i] = -v[i]; y[i] = u[i] }
                Giro.FRENTE, Giro.SUBIR -> { x[i] = u[i]; y[i] = v[i] }
                Giro.VOLVER, Giro.BAJAR -> { x[i] = -u[i]; y[i] = -v[i] }
            }
        }
        return true
    }

    fun visible(i: Int): Boolean {
        val j = (i + 1) % x.size
        return (y[j] - y[i]) * DX > (x[j] - x[i]) * DY
    }
}
