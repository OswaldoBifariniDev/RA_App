package com.riesgosra.app.rutasegura

import com.riesgosra.app.rutasegura.model.Escenas
import java.io.File
import java.nio.ByteBuffer

import org.junit.Assert.*
import org.junit.Test

class EscenasTest {
    @Test fun rechazaAmbiguedadYCompensaRotacion() {
        val filas = ByteBuffer.wrap(ByteArray(1024) { (it / 32 * 7).toByte() })
        val a = Escenas.rasgos(filas, 32, 32, 32, 0)
        val b = Escenas.rasgos(filas, 32, 32, 32, 90)
        val modelo = Escenas(listOf(a, b, b, b, b, b))
        assertEquals("pasillo", modelo.reconocer(a))
        assertNull(modelo.reconocer(b))
        assertNull(modelo.reconocer(FloatArray(64)))
    }

    @Test fun entrenar() {
        val raiz = System.getenv("RA_FOTOS")?.let(::File) ?: return
        // java.desktop está en la JVM de pruebas, fuera del SDK de Android.
        val leer = Class.forName("javax.imageio.ImageIO").getMethod("read", File::class.java)
        val tipo = Class.forName("java.awt.image.BufferedImage")
        val entero = Int::class.javaPrimitiveType!!
        val rgbFila = tipo.getMethod("getRGB", entero, entero, entero, entero,
            IntArray::class.java, entero, entero)
        fun ejemplos(grupo: String, clase: String): List<FloatArray> {
            val archivos = File(raiz, "$grupo/$clase").listFiles().orEmpty()
                .filter { it.extension.lowercase() in listOf("jpg", "jpeg", "png") }
            require(archivos.isNotEmpty()) { "Sin imágenes en $grupo/$clase" }
            return archivos.map { archivo ->
                val img = requireNotNull(leer.invoke(null, archivo))
                val w = tipo.getMethod("getWidth").invoke(img) as Int
                val h = tipo.getMethod("getHeight").invoke(img) as Int
                val colores = rgbFila.invoke(img, 0, 0, w, h, null, 0, w) as IntArray
                val datos = ByteArray(w * h) {
                    val rgb = colores[it]
                    (((rgb shr 16 and 255) * 77 + (rgb shr 8 and 255) * 150 +
                        (rgb and 255) * 29) shr 8).toByte()
                }
                Escenas.rasgos(ByteBuffer.wrap(datos), w, h, w, 0)
            }
        }
        val centros = Escenas.clases.map { clase ->
            val muestras = ejemplos("train", clase)
            Escenas.normalizar(FloatArray(64) { i -> muestras.sumOf { it[i].toDouble() }.toFloat() })
        }
        val modelo = Escenas(centros)
        val informe = Escenas.clases.map { clase ->
            val resultados = ejemplos("val", clase).groupingBy { modelo.reconocer(it) ?: "desconocido" }.eachCount()
            "$clase -> $resultados"
        }
        File(raiz, "validacion.txt").writeText(informe.joinToString("\n"))
        File(raiz, "escenas.txt").writeText(centros.joinToString("\n") { it.joinToString(" ") })
    }
}

