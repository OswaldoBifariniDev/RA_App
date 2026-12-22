package com.riesgosra.app.rutasegura.model

import com.google.zxing.BinaryBitmap
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.nio.ByteBuffer

data class Marcador(val codigo: String, val esquinas: FloatArray)

/** Lee solo luminancia, sin guardar fotos ni interpretar direcciones web. Usar en un único hilo. */
class LectorMarcador {
    private val lector = QRCodeReader()
    private var luminancia = ByteArray(0)

    fun detectar(buffer: ByteBuffer, ancho: Int, alto: Int, pasoFila: Int): Marcador? {
        if (luminancia.size != ancho * alto) luminancia = ByteArray(ancho * alto)
        val datos = buffer.slice()
        if (pasoFila < ancho || datos.remaining() < pasoFila * (alto - 1) + ancho) return null
        for (y in 0 until alto) {
            datos.position(y * pasoFila)
            datos.get(luminancia, y * ancho, ancho)
        }
        val fuente = PlanarYUVLuminanceSource(luminancia, ancho, alto, 0, 0, ancho, alto, false)
        return try {
            val resultado = lector.decode(BinaryBitmap(HybridBinarizer(fuente)))
            val puntos = resultado.resultPoints
            if (puntos.size < 3) return null
            // ZXing devuelve inferior izquierda, superior izquierda y superior derecha.
            Marcador(resultado.text, FloatArray(6) { i ->
                if (i % 2 == 0) puntos[i / 2].x else puntos[i / 2].y
            })
        } catch (_: ReaderException) {
            null
        } finally {
            lector.reset()
        }
    }
}
