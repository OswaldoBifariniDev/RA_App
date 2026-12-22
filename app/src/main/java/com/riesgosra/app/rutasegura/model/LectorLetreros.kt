package com.riesgosra.app.rutasegura.model

import android.os.SystemClock
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/** Modelo latino incluido en el APK. Solo consume luminancia y devuelve etiquetas conocidas. */
class LectorLetreros(private val escenas: Escenas?, private val resultado: (Letrero?, String?) -> Unit) : AutoCloseable {
    private val lector = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val procesando = AtomicBoolean()
    @Volatile private var cerrado = false
    private var ultimaLectura = 0L

    fun leer(luminancia: ByteBuffer, ancho: Int, alto: Int, pasoFila: Int, rotacion: Int) {
        val ahora = SystemClock.elapsedRealtime()
        if (cerrado || ahora - ultimaLectura < 750L || !procesando.compareAndSet(false, true)) return
        ultimaLectura = ahora
        try {
            val divisor = if (maxOf(ancho, alto) > 1280) 2 else 1
            val columnas = (ancho / divisor) and -2
            val filas = (alto / divisor) and -2
            val datos = luminancia.slice()
            if (columnas < 2 || filas < 2 || pasoFila < ancho ||
                datos.remaining() < pasoFila * (alto - 1) + ancho) {
                procesando.set(false)
                return
            }
            val escena = escenas?.reconocer(Escenas.rasgos(datos, ancho, alto, pasoFila, rotacion))
            val pixeles = columnas * filas
            val nv21 = ByteArray(pixeles * 3 / 2)
            nv21.fill(128.toByte(), pixeles)
            for (y in 0 until filas) {
                val inicio = y * divisor * pasoFila
                if (divisor == 1) {
                    datos.position(inicio)
                    datos.get(nv21, y * columnas, columnas)
                } else {
                    for (x in 0 until columnas) nv21[y * columnas + x] = datos[inicio + x * divisor]
                }
            }
            val imagen = InputImage.fromByteArray(nv21, columnas, filas, rotacion, InputImage.IMAGE_FORMAT_NV21)
            lector.process(imagen).addOnCompleteListener { tarea ->
                procesando.set(false)
                if (!cerrado) resultado(if (tarea.isSuccessful) Letrero.reconocer(tarea.result.text) else null, escena)
            }
        } catch (_: RuntimeException) {
            procesando.set(false)
        }
    }

    override fun close() {
        cerrado = true
        lector.close()
    }
}
