package com.riesgosra.app.rutasegura.view

import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.riesgosra.app.rutasegura.model.LectorMarcador
import com.riesgosra.app.rutasegura.model.LectorLetreros
import com.riesgosra.app.rutasegura.model.Marcador

/** Usa la transformación real del sensor para respetar recorte y rotación de PreviewView. */
class AnalizadorRuta(
    private val letreros: LectorLetreros?,
    private val detectar: (Marcador, Long) -> Unit
) : ImageAnalysis.Analyzer {
    @Volatile private var sensorAVista: Matrix? = null
    private val lector = LectorMarcador()
    private var ultimaLectura = 0L

    override fun getTargetCoordinateSystem() = ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED

    override fun updateTransform(matrix: Matrix?) {
        sensorAVista = matrix?.let { Matrix(it) }
    }

    override fun analyze(image: ImageProxy) {
        try {
            val ahora = SystemClock.elapsedRealtime()
            if (ahora - ultimaLectura < 90) return
            ultimaLectura = ahora
            val vista = sensorAVista ?: return
            val plano = image.planes.firstOrNull() ?: return
            if (plano.pixelStride != 1) return
            letreros?.leer(plano.buffer, image.width, image.height, plano.rowStride, image.imageInfo.rotationDegrees)
            val marcador = lector.detectar(plano.buffer, image.width, image.height, plano.rowStride)
                ?: return
            val imagenASensor = Matrix()
            if (!image.imageInfo.sensorToBufferTransformMatrix.invert(imagenASensor)) return
            imagenASensor.postConcat(vista)
            imagenASensor.mapPoints(marcador.esquinas)
            detectar(marcador, ahora)
        } finally {
            image.close()
        }
    }
}
