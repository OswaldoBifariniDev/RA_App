package com.riesgosra.app.rutasegura.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.riesgosra.app.R
import com.riesgosra.app.rutasegura.model.Giro
import com.riesgosra.app.rutasegura.model.Indicacion
import kotlin.math.atan2
import kotlin.math.hypot

/** Señal anclada al centro y al eje horizontal de los patrones de posición del QR. */
class SenalRutaView(context: Context, attrs: AttributeSet) : View(context, attrs) {
    private val tinta = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val flecha = Path().apply {
        moveTo(0f, -24f)
        lineTo(20f, -3f)
        lineTo(8f, -3f)
        lineTo(8f, 21f)
        lineTo(-8f, 21f)
        lineTo(-8f, -3f)
        lineTo(-20f, -3f)
        close()
    }
    private val verde = ContextCompat.getColor(context, R.color.color_primary)
    private val alerta = ContextCompat.getColor(context, R.color.color_warning)
    private var indicacion: Indicacion? = null
    private var centroX = 0f
    private var centroY = 0f
    private var angulo = 0f
    private var escala = 1f

    fun mostrar(p: FloatArray, estado: Indicacion) {
        indicacion = estado
        centroX = (p[0] + p[4]) / 2
        centroY = (p[1] + p[5]) / 2
        angulo = Math.toDegrees(atan2(p[5] - p[3], p[4] - p[2]).toDouble()).toFloat()
        val densidad = resources.displayMetrics.density
        escala = (hypot(p[4] - p[2], p[5] - p[3]) / 100f).coerceIn(.85f * densidad, 1.6f * densidad)
        invalidate()
    }

    fun ocultar() {
        indicacion = null
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val estado = indicacion ?: return
        if (estado == Indicacion.Desconocido) return
        canvas.save()
        canvas.translate(centroX, centroY)
        canvas.scale(escala, escala)
        tinta.style = Paint.Style.FILL
        tinta.color = Color.WHITE
        canvas.drawCircle(0f, 0f, 38f, tinta)
        tinta.color = if (estado is Indicacion.SinPaso) alerta else verde
        canvas.drawCircle(0f, 0f, 35f, tinta)
        tinta.color = Color.WHITE
        tinta.strokeWidth = 7f
        when (estado) {
            is Indicacion.Avance -> {
                val giro = when (estado.tramo.giro) {
                    Giro.IZQUIERDA -> -90f
                    Giro.DERECHA -> 90f
                    Giro.FRENTE, Giro.SUBIR -> 0f
                    Giro.VOLVER, Giro.BAJAR -> 180f
                }
                canvas.rotate(angulo + giro)
                canvas.drawPath(flecha, tinta)
            }
            is Indicacion.Llegada -> {
                canvas.drawLine(-17f, 1f, -5f, 13f, tinta)
                canvas.drawLine(-5f, 13f, 18f, -12f, tinta)
            }
            is Indicacion.SinPaso -> canvas.drawLine(-18f, 0f, 18f, 0f, tinta)
            Indicacion.Desconocido -> Unit
        }
        canvas.restore()
    }
}
