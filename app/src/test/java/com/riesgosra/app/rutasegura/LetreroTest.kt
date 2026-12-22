package com.riesgosra.app.rutasegura

import com.riesgosra.app.rutasegura.model.Letrero
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LetreroTest {
    @Test fun leePalabrasCompletasEnLetreros() {
        assertEquals(Letrero.ESCALERAS, Letrero.reconocer("ESCALERAS\nPISO 2"))
        assertEquals(Letrero.AULA, Letrero.reconocer("Aula 3"))
        assertEquals(Letrero.EXTINTOR, Letrero.reconocer("Extintor ABC"))
        assertNull(Letrero.reconocer("Locales de restauración"))
    }

    @Test fun reconoceFrasesConAcentosYSaltosDeLinea() {
        assertEquals(Letrero.PUNTO_ENCUENTRO, Letrero.reconocer("zona de\nreunión"))
        assertEquals(Letrero.SALIDA, Letrero.reconocer("→ Salida de emergencia"))
    }

    @Test fun noPresentaUnaSalidaNegadaComoLetreroDeSalida() {
        assertNull(Letrero.reconocer("SIN SALIDA"))
        assertNull(Letrero.reconocer("No es una salida"))
        assertNull(Letrero.reconocer("Salida de emergencia cerrada"))
    }
}
