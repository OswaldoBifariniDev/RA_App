package com.riesgosra.app.rutasegura

import com.riesgosra.app.rutasegura.model.Giro
import com.riesgosra.app.rutasegura.view.PrismaQr
import org.junit.Assert.*
import org.junit.Test

class PrismaQrTest {
    private val prisma = PrismaQr()
    @Test fun orientaLaPuntaYConservaCarasLaterales() {
        val p = floatArrayOf(10f, 120f, 0f, 0f, 110f, 8f)
        for (g in Giro.entries) {
            assertTrue(prisma.preparar(p, g))
            assertTrue((0..6).count(prisma::visible) in 1..6)
            assertTrue(when (g) {
                Giro.DERECHA -> prisma.x[0] > 0
                Giro.IZQUIERDA -> prisma.x[0] < 0
                Giro.SUBIR, Giro.FRENTE -> prisma.y[0] < 0
                Giro.BAJAR, Giro.VOLVER -> prisma.y[0] > 0
            })
        }
    }
    @Test fun rechazaMarcadoresDegenerados() {
        assertFalse(prisma.preparar(FloatArray(6), Giro.FRENTE))
        assertFalse(prisma.preparar(floatArrayOf(0f, 1f, 0f, 0f, 120f, 0f), Giro.DERECHA))
    }
}
