package com.riesgosra.app.rutasegura

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.riesgosra.app.rutasegura.model.*
import com.riesgosra.app.rutasegura.model.EscenarioRuta.*
import com.riesgosra.app.rutasegura.presenter.RecorridoPresenter
import java.io.File
import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test

class RecorridoTest {
    private val datos = File("src/debug/assets/laboratorio.json").readText()
    private val plan = PlanEvacuacion.leer(datos)
    private val inicio = "RRA:LAB01:A"

    @Test fun prefiereElCaminoMasCortoYRecalculaEnCadaPunto() {
        val guia = RecorridoPresenter(plan, SISMO)
        val paso = guia.leer(inicio) as Indicacion.Avance
        assertEquals("B", paso.siguiente.id)
        assertEquals(11, paso.metrosRestantes)
        assertSame(paso, guia.leer(inicio))
        val cruce = guia.leer("RRA:LAB01:B") as Indicacion.Avance
        assertEquals(Giro.IZQUIERDA, cruce.tramo.giro)
        assertEquals(6, cruce.metrosRestantes)
        assertTrue(guia.leer("RRA:LAB01:D") is Indicacion.Llegada)
    }

    @Test fun incendioExcluyeAtajo() {
        val paso = plan.orientar("RRA:LAB01:B", INCENDIO) as Indicacion.Avance
        assertEquals("C", paso.siguiente.id)
        assertEquals(Giro.DERECHA, paso.tramo.giro)
        assertEquals(11, paso.metrosRestantes)
    }

    @Test fun inundacionCambiaDestino() {
        val paso = plan.orientar(inicio, INUNDACION) as Indicacion.Avance
        assertEquals("E", paso.meta.id)
        assertEquals(18, paso.metrosRestantes)
        assertTrue(plan.orientar("RRA:LAB01:D", INUNDACION) is Indicacion.SinPaso)
        assertTrue(plan.orientar("RRA:LAB01:E", INUNDACION) is Indicacion.Llegada)
    }

    @Test fun bloqueoPersisteAlRotarYSinSalidaNoHayFlecha() {
        val guia = RecorridoPresenter(plan, SISMO)
        val alternativa = guia.bloquear(guia.leer(inicio) as Indicacion.Avance) as Indicacion.Avance
        assertEquals("C", alternativa.siguiente.id)
        assertEquals(19, alternativa.metrosRestantes)
        val recreada = RecorridoPresenter(plan, SISMO, guia.bloqueos)
        assertEquals(alternativa, recreada.leer(inicio))
        assertTrue(recreada.bloquear(alternativa) is Indicacion.SinPaso)
        assertTrue(recreada.leer(inicio) is Indicacion.SinPaso)
    }

    @Test fun unDesvioReposicionaSinReutilizarLaOrdenAnterior() {
        val guia = RecorridoPresenter(plan, INCENDIO)
        val anterior = guia.leer(inicio) as Indicacion.Avance
        val nuevo = guia.leer("RRA:LAB01:C") as Indicacion.Avance
        assertEquals("D", nuevo.siguiente.id)
        assertEquals(nuevo, guia.bloquear(anterior))
        assertTrue(guia.bloqueos.isEmpty())
    }

    @Test fun ignoraCodigosExternosYVersionesDistintas() {
        val guia = RecorridoPresenter(plan, SISMO)
        guia.leer(inicio)
        listOf("https://example.org", "A", "RRA:LAB02:A", "RRA:LAB01:Z", "$inicio:IZQUIERDA").forEach {
            assertEquals(Indicacion.Desconocido, guia.leer(it))
        }
        assertTrue(guia.leer(inicio) is Indicacion.Avance)
    }

    @Test fun rechazaDatosIncoherentes() {
        listOf(
            datos.replace("\"id\":\"B\"", "\"id\":\"A\""),
            datos.replace("\"a\":\"B\"", "\"a\":\"Z\""),
            datos.replace("\"metros\":5", "\"metros\":0"),
            datos.replace("SISMO", "INEXISTENTE"),
            datos.replace("FRENTE", "INEXISTENTE")
        ).forEach { assertTrue(runCatching { PlanEvacuacion.leer(it) }.isFailure) }
    }

    @Test fun decideEntreMetasYNoSeQuedaEnCiclos() {
        val red = PlanEvacuacion.leer("""
            {
              "plan":"RED2","nombre":"Prueba",
              "puntos":[
                {"id":"A","nombre":"A","metas":[]},
                {"id":"B","nombre":"B","metas":[]},
                {"id":"C","nombre":"C","metas":["SISMO"]},
                {"id":"D","nombre":"D","metas":["SISMO"]}
              ],
              "tramos":[
                {"de":"B","a":"A","metros":2,"giro":"FRENTE","escenarios":["SISMO"]},
                {"de":"A","a":"B","metros":2,"giro":"VOLVER","escenarios":["SISMO"]},
                {"de":"A","a":"C","metros":2,"giro":"DERECHA","escenarios":["SISMO"]},
                {"de":"B","a":"D","metros":10,"giro":"FRENTE","escenarios":["SISMO"]}
              ]
            }
        """.trimIndent())
        val guia = RecorridoPresenter(red, SISMO)
        val paso = guia.leer("RRA:RED2:B") as Indicacion.Avance
        assertEquals("C", paso.meta.id)
        assertEquals(4, paso.metrosRestantes)
        assertEquals("D", (guia.bloquear(paso) as Indicacion.Avance).meta.id)
        assertTrue(red.orientar("RRA:RED2:A", SISMO, guia.bloqueos.toSet() + "A:C") is Indicacion.SinPaso)
    }

    @Test fun losTresSimulacrosTerminanEnElPuntoEsperado() {
        for ((escenario, secuencia) in mapOf(SISMO to "ABD", INCENDIO to "ABCD", INUNDACION to "ABCE")) {
            val guia = RecorridoPresenter(plan, escenario)
            for ((actual, siguiente) in secuencia.zipWithNext()) {
                val paso = guia.leer("RRA:LAB01:$actual") as Indicacion.Avance
                assertEquals(siguiente.toString(), paso.siguiente.id)
            }
            assertTrue(guia.leer("RRA:LAB01:${secuencia.last()}") is Indicacion.Llegada)
        }
    }

    @Test fun leeQrRotadoConRellenoEnLasFilas() {
        val lector = LectorMarcador()
        val n = 320
        val paso = n + 16
        val matriz = QRCodeWriter().encode(inicio, BarcodeFormat.QR_CODE, n, n)
        val plano = ByteBuffer.allocate(paso * n)
        for (y in 0 until n) for (x in 0 until n) {
            plano.put(y * paso + x, if (matriz[y, n - 1 - x]) 0 else -1)
        }
        val qr = checkNotNull(lector.detectar(plano, n, n, paso))
        assertEquals(inicio, qr.codigo)
        assertTrue(qr.esquinas[5] > qr.esquinas[3])
        assertTrue(plan.orientar(qr.codigo, SISMO) is Indicacion.Avance)
    }

    @Test fun noInventaPosicionEnBlancoONoValido() {
        val lector = LectorMarcador()
        assertNull(lector.detectar(ByteBuffer.allocate(240 * 240), 240, 240, 240))
        assertNull(lector.detectar(ByteBuffer.allocate(42), 240, 240, 240))
    }
}
