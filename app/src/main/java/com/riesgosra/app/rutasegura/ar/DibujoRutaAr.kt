package com.riesgosra.app.rutasegura.ar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES
import android.opengl.GLES20.*
import android.opengl.GLUtils
import android.opengl.Matrix
import com.google.ar.core.Coordinates2d
import com.google.ar.core.Frame
import com.riesgosra.app.rutasegura.model.Giro
import com.riesgosra.app.rutasegura.model.Indicacion
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** Dibuja el fondo de la cámara y mallas métricas en el sistema de coordenadas del ancla. */
internal class DibujoRutaAr {
    private val pantalla = buffer(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
    private val uvCamara = buffer(*FloatArray(8))
    private val uvRotulo = buffer(0f, 1f, 1f, 1f, 0f, 0f, 1f, 0f)
    private val baseRotulo = buffer(-.17f, -.12f, .04f, .17f, -.12f, .04f,
        -.17f, -.035f, .04f, .17f, -.035f, .04f)
    private val matrizFlecha = FloatArray(16)
    private val flecha = prisma(
        floatArrayOf(0f, .09f, -.09f, 0f, -.031f, 0f, -.031f, -.085f, .031f, -.085f, .031f, 0f, .09f, 0f),
        intArrayOf(0, 1, 6, 2, 3, 4, 2, 4, 5)
    )
    private val llegada = prisma(
        floatArrayOf(0f, .09f, -.071f, .018f, 0f, -.085f, .071f, .018f),
        intArrayOf(0, 1, 3, 1, 2, 3)
    )
    private val detenido = prisma(
        floatArrayOf(-.075f, .042f, -.075f, -.042f, .075f, -.042f, .075f, .042f),
        intArrayOf(0, 1, 2, 0, 2, 3)
    )
    private val fondo = Programa(
        "attribute vec4 p; attribute vec2 t; varying vec2 uv; void main(){gl_Position=p; uv=t;}",
        "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 uv; uniform samplerExternalOES tex; void main(){gl_FragColor=texture2D(tex,uv);}"
    )
    private val solido = Programa(
        "attribute vec3 p; attribute float luz; uniform mat4 m; varying float brillo; void main(){gl_Position=m*vec4(p,1.); brillo=luz;}",
        "precision mediump float; uniform vec3 color; varying float brillo; void main(){gl_FragColor=vec4(color*brillo,1.);}"
    )
    private val texto = Programa(
        "attribute vec3 p; attribute vec2 t; uniform mat4 m; varying vec2 uv; void main(){gl_Position=m*vec4(p,1.); uv=t;}",
        "precision mediump float; varying vec2 uv; uniform sampler2D tex; void main(){gl_FragColor=texture2D(tex,uv);}"
    )
    val texturaCamara = textura(GL_TEXTURE_EXTERNAL_OES)
    private val texturaRotulo = textura(GL_TEXTURE_2D)
    private var ultimoRotulo: String? = null

    fun fondo(frame: Frame) {
        if (frame.timestamp == 0L) return
        pantalla.position(0)
        uvCamara.position(0)
        frame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES,
            pantalla, Coordinates2d.TEXTURE_NORMALIZED, uvCamara)
        glDisable(GL_DEPTH_TEST)
        glDepthMask(false)
        glUseProgram(fondo.id)
        glActiveTexture(GL_TEXTURE0)
        glBindTexture(GL_TEXTURE_EXTERNAL_OES, texturaCamara)
        glUniform1i(fondo.tex, 0)
        atributo(fondo.p, 2, pantalla)
        atributo(fondo.t, 2, uvCamara)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
        glDisableVertexAttribArray(fondo.p)
        glDisableVertexAttribArray(fondo.t)
        glDepthMask(true)
    }

    fun senal(mvp: FloatArray, indicacion: Indicacion?, rotulo: String) {
        val malla = when (indicacion) {
            null, is Indicacion.Avance -> flecha
            is Indicacion.Llegada -> llegada
            is Indicacion.SinPaso -> detenido
            Indicacion.Desconocido -> return
        }
        glEnable(GL_DEPTH_TEST)
        glUseProgram(solido.id)
        Matrix.translateM(matrizFlecha, 0, mvp, 0, 0f, .085f, .035f)
        if (indicacion is Indicacion.Avance) {
            val giro = when (indicacion.tramo.giro) {
                Giro.FRENTE, Giro.SUBIR -> 0f
                Giro.IZQUIERDA -> 90f
                Giro.DERECHA -> -90f
                Giro.VOLVER, Giro.BAJAR -> 180f
            }
            Matrix.rotateM(matrizFlecha, 0, giro, 0f, 0f, 1f)
        }
        glUniformMatrix4fv(solido.m, 1, false, matrizFlecha, 0)
        if (indicacion == null) glUniform3f(solido.color, .28f, .65f, 1f)
        else if (indicacion is Indicacion.SinPaso) glUniform3f(solido.color, 1f, .28f, .19f)
        else glUniform3f(solido.color, .17f, .91f, .58f)
        atributo(solido.p, 3, malla, 16)
        malla.position(3)
        glEnableVertexAttribArray(solido.luz)
        glVertexAttribPointer(solido.luz, 1, GL_FLOAT, false, 16, malla)
        glDrawArrays(GL_TRIANGLES, 0, malla.capacity() / 4)
        glDisableVertexAttribArray(solido.p)
        glDisableVertexAttribArray(solido.luz)
        rotulo(mvp, rotulo)
    }

    private fun rotulo(mvp: FloatArray, contenido: String) {
        glUseProgram(texto.id)
        glActiveTexture(GL_TEXTURE0)
        glBindTexture(GL_TEXTURE_2D, texturaRotulo)
        glUniform1i(texto.tex, 0)
        if (contenido != ultimoRotulo) {
            val imagen = Bitmap.createBitmap(512, 128, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(imagen)
            val tinta = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(7, 52, 49) }
            canvas.drawRoundRect(1f, 1f, 511f, 127f, 18f, 18f, tinta)
            tinta.apply {
                color = Color.WHITE
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
                textSize = 46f
            }
            if (tinta.measureText(contenido) > 470f) tinta.textSize *= 470f / tinta.measureText(contenido)
            canvas.drawText(contenido, 256f, 64f - (tinta.ascent() + tinta.descent()) / 2f, tinta)
            GLUtils.texImage2D(GL_TEXTURE_2D, 0, imagen, 0)
            imagen.recycle()
            ultimoRotulo = contenido
        }
        glUniformMatrix4fv(texto.m, 1, false, mvp, 0)
        glEnable(GL_BLEND)
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        atributo(texto.p, 3, baseRotulo)
        atributo(texto.t, 2, uvRotulo)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
        glDisableVertexAttribArray(texto.p)
        glDisableVertexAttribArray(texto.t)
        glDisable(GL_BLEND)
    }

    private class Programa(vertice: String, fragmento: String) {
        val id = glCreateProgram()
        init {
            val vs = compilar(GL_VERTEX_SHADER, vertice)
            val fs = compilar(GL_FRAGMENT_SHADER, fragmento)
            glAttachShader(id, vs)
            glAttachShader(id, fs)
            glLinkProgram(id)
            glDeleteShader(vs)
            glDeleteShader(fs)
            val estado = IntArray(1)
            glGetProgramiv(id, GL_LINK_STATUS, estado, 0)
            check(estado[0] == GL_TRUE) { glGetProgramInfoLog(id) }
        }
        val p = glGetAttribLocation(id, "p")
        val t = glGetAttribLocation(id, "t")
        val luz = glGetAttribLocation(id, "luz")
        val m = glGetUniformLocation(id, "m")
        val color = glGetUniformLocation(id, "color")
        val tex = glGetUniformLocation(id, "tex")
    }

    private companion object {
        fun compilar(tipo: Int, codigo: String): Int {
            val shader = glCreateShader(tipo)
            glShaderSource(shader, codigo)
            glCompileShader(shader)
            val estado = IntArray(1)
            glGetShaderiv(shader, GL_COMPILE_STATUS, estado, 0)
            check(estado[0] == GL_TRUE) { glGetShaderInfoLog(shader) }
            return shader
        }

        fun atributo(id: Int, cantidad: Int, datos: FloatBuffer, paso: Int = 0) {
            datos.position(0)
            glEnableVertexAttribArray(id)
            glVertexAttribPointer(id, cantidad, GL_FLOAT, false, paso, datos)
        }

        fun textura(tipo: Int): Int {
            val ids = IntArray(1)
            glGenTextures(1, ids, 0)
            glBindTexture(tipo, ids[0])
            glTexParameteri(tipo, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
            glTexParameteri(tipo, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
            glTexParameteri(tipo, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
            glTexParameteri(tipo, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
            return ids[0]
        }

        fun buffer(vararg valores: Float): FloatBuffer = ByteBuffer.allocateDirect(valores.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(valores); position(0) }

        fun prisma(contorno: FloatArray, triangulos: IntArray): FloatBuffer {
            val vertices = mutableListOf<Float>()
            fun punto(i: Int, z: Float, luz: Float) {
                vertices.add(contorno[i * 2]); vertices.add(contorno[i * 2 + 1]); vertices.add(z); vertices.add(luz)
            }
            for (i in triangulos) punto(i, .022f, 1f)
            for (i in triangulos.reversed()) punto(i, 0f, .48f)
            for (i in 0 until contorno.size / 2) {
                val j = (i + 1) % (contorno.size / 2)
                punto(i, 0f, .6f); punto(j, 0f, .6f); punto(j, .022f, .75f)
                punto(i, 0f, .6f); punto(j, .022f, .75f); punto(i, .022f, .75f)
            }
            return buffer(*vertices.toFloatArray())
        }
    }
}
