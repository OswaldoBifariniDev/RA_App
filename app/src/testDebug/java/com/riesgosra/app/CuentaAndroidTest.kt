package com.riesgosra.app

import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.TextView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.riesgosra.app.login.model.data.SesionManager
import com.riesgosra.app.login.model.data.UsuarioAutenticado
import com.riesgosra.app.login.view.auth.RegistroActivity
import com.riesgosra.app.login.view.main.MainActivity
import com.riesgosra.app.perfil.model.PerfilRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CuentaAndroidTest {
    @Test
    @Config(qualifiers = "land")
    fun registroHorizontalConservaElPasaporteAlRecrearse() {
        val estado = Bundle()
        Robolectric.buildActivity(RegistroActivity::class.java).setup().use { ciclo ->
            val pantalla = ciclo.get()
            pantalla.findViewById<RadioGroup>(R.id.rg_tipo_identificacion).check(R.id.rb_pasaporte)
            pantalla.findViewById<EditText>(R.id.et_identificacion).setText("PRUEBA-TEST")
            ciclo.saveInstanceState(estado)
        }

        Robolectric.buildActivity(RegistroActivity::class.java).setup(estado).use { ciclo ->
            val pantalla = ciclo.get()
            val tipo = pantalla.findViewById<RadioGroup>(R.id.rg_tipo_identificacion)
            val campo = pantalla.findViewById<EditText>(R.id.et_identificacion)
            assertEquals(R.id.rb_pasaporte, tipo.checkedRadioButtonId)
            assertEquals("PRUEBA-TEST", campo.text.toString())
            assertEquals(InputType.TYPE_CLASS_TEXT, campo.inputType and InputType.TYPE_MASK_CLASS)
        }
    }

    @Test
    fun inicioYPerfilUsanLaSesionYConservanUnaDescripcionPorCuenta() {
        val contexto = RuntimeEnvironment.getApplication()
        val sesion = SesionManager(contexto)
        val perfil = PerfilRepository(contexto)
        val primeraCuenta = UsuarioAutenticado(
            idUsuario = 1001,
            identificadorUsuario = "prueba@example.test",
            rolUsuario = "prueba",
            nombreApellido = "Cuenta de Prueba",
            correoElectronico = "prueba@example.test"
        )
        sesion.guardarSesion("token-de-prueba", primeraCuenta)
        assertTrue(perfil.guardarDescripcion("Descripción de prueba"))

        Robolectric.buildActivity(MainActivity::class.java).setup().use { ciclo ->
            val pantalla = ciclo.get()
            pantalla.supportFragmentManager.executePendingTransactions()
            assertEquals(
                pantalla.getString(R.string.saludo_inicio, "Cuenta"),
                pantalla.findViewById<TextView>(R.id.txt_saludo_inicio).text.toString()
            )

            pantalla.findViewById<BottomNavigationView>(R.id.navegacion_inferior)
                .selectedItemId = R.id.navigation_perfil
            pantalla.supportFragmentManager.executePendingTransactions()
            assertEquals(
                primeraCuenta.nombreApellido,
                pantalla.findViewById<TextView>(R.id.txt_nombre_perfil).text.toString()
            )
            assertEquals(
                "Descripción de prueba",
                pantalla.findViewById<TextView>(R.id.txt_frase_perfil).text.toString()
            )
        }

        sesion.cerrarSesion()
        sesion.guardarSesion("token-de-prueba-2", primeraCuenta.copy(idUsuario = 1002))
        assertEquals("", perfil.obtenerDescripcion())
        sesion.guardarSesion("token-de-prueba", primeraCuenta)
        assertEquals("Descripción de prueba", perfil.obtenerDescripcion())
    }
}
