package com.riesgosra.app.rutasegura.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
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
    private val matrizQr = Matrix()
    private val base = floatArrayOf(-50f, 50f, -50f, -50f, 50f, -50f)
    private val cara = Path()
    private val prisma = PrismaQr()
    private var proyectado = false

    private fun dibujarFlecha(canvas: Canvas) {
        canvas.save()
        canvas.concat(matrizQr)
        tinta.style = Paint.Style.FILL
        for (i in 0 until 7) {
            if (!prisma.visible(i)) continue
            val j = (i + 1) % 7
            cara.rewind()
            cara.moveTo(prisma.x[i], prisma.y[i])
            cara.lineTo(prisma.x[j], prisma.y[j])
            cara.lineTo(prisma.x[j] + PrismaQr.DX, prisma.y[j] + PrismaQr.DY)
            cara.lineTo(prisma.x[i] + PrismaQr.DX, prisma.y[i] + PrismaQr.DY)
            cara.close()
            tinta.color = if (prisma.x[i] == prisma.x[j]) Color.rgb(12, 111, 102) else Color.rgb(4, 67, 68)
            canvas.drawPath(cara, tinta)
        }
        cara.rewind()
        cara.moveTo(prisma.x[0], prisma.y[0])
        for (i in 1 until 7) cara.lineTo(prisma.x[i], prisma.y[i])
        cara.close()
        tinta.color = Color.rgb(14, 220, 161)
        canvas.drawPath(cara, tinta)
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = 4f
        tinta.color = Color.rgb(3, 68, 67)
        canvas.drawPath(cara, tinta)
        tinta.strokeWidth = 2f
        tinta.color = Color.WHITE
        canvas.drawPath(cara, tinta)
        canvas.restore()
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
        proyectado = estado is Indicacion.Avance && prisma.preparar(p, estado.tramo.giro) &&
            matrizQr.setPolyToPoly(base, 0, p, 0, 3)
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
        if (estado is Indicacion.Avance && proyectado) {
            dibujarFlecha(canvas)
            return
        }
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
                tinta.strokeWidth = 6f
                canvas.drawLine(0f, 20f, 0f, -19f, tinta)
                canvas.drawLine(-15f, -4f, 0f, -19f, tinta)
                canvas.drawLine(15f, -4f, 0f, -19f, tinta)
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
