package com.riesgosra.app

import android.Manifest
import android.content.Intent
import android.content.DialogInterface
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputLayout
import com.riesgosra.app.login.view.auth.RegistroActivity
import com.riesgosra.app.login.view.login.LoginActivity
import com.riesgosra.app.login.view.main.MainActivity
import com.riesgosra.app.rutasegura.model.EscenarioRuta
import com.riesgosra.app.rutasegura.view.CamaraRutaSeguraActivity
import com.riesgosra.app.rutasegura.view.EntradaRutaSeguraActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FlujoAndroidTest {
    @Test fun inicioValidaCamposVaciosYAbreRegistro() {
        Robolectric.buildActivity(LoginActivity::class.java).setup().use { ciclo ->
            val pantalla = ciclo.get()
            pantalla.findViewById<View>(R.id.btn_iniciar_sesion).performClick()
            assertNotNull(pantalla.findViewById<TextInputLayout>(R.id.input_identificador).error)
            assertNotNull(pantalla.findViewById<TextInputLayout>(R.id.input_contrasena).error)
            pantalla.findViewById<View>(R.id.btn_registrarse).performClick()
            val intent = shadowOf(pantalla).nextStartedActivity
            assertEquals(RegistroActivity::class.java.name, intent.component?.className)
            Robolectric.buildActivity(RegistroActivity::class.java, intent).setup().use {
                assertFalse(it.get().isFinishing)
            }
        }
    }

    @Test fun desdeInicioLosDosAccesosAbrenCamaraConElEscenarioElegido() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.CAMERA)
        Robolectric.buildActivity(MainActivity::class.java).setup().use { ciclo ->
            val pantalla = ciclo.get()
            pantalla.supportFragmentManager.executePendingTransactions()
            assertNotNull(pantalla.findViewById<View>(R.id.txt_saludo_inicio))
            pantalla.findViewById<BottomNavigationView>(R.id.navegacion_inferior)
                .selectedItemId = R.id.navigation_ruta_segura
            pantalla.supportFragmentManager.executePendingTransactions()
            val casos = listOf(
                Triple(R.id.card_escenario_incendio, R.id.btn_iniciar_recorrido, EscenarioRuta.INCENDIO),
                Triple(R.id.card_escenario_inundacion, R.id.card_ilustracion_ruta, EscenarioRuta.INUNDACION),
                Triple(R.id.card_escenario_sismo, R.id.btn_iniciar_recorrido, EscenarioRuta.SISMO)
            )
            for ((tarjeta, acceso, escenario) in casos) {
                pantalla.findViewById<View>(tarjeta).performClick()
                val accion = pantalla.findViewById<View>(acceso)
                assertTrue(accion.isEnabled)
                assertTrue(accion.performClick())
                val salida = shadowOf(pantalla).nextStartedActivity
                assertEquals(CamaraRutaSeguraActivity::class.java.name, salida.component?.className)
                assertEquals(escenario.name, salida.getStringExtra(CamaraRutaSeguraActivity.EXTRA_ESCENARIO))
            }
        }
    }

    @Test fun siSeRevocaElPermisoSePuedeCerrarSinArrancarLaCamara() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).denyPermissions(Manifest.permission.CAMERA)
        val intent = Intent(app, CamaraRutaSeguraActivity::class.java)
            .putExtra(CamaraRutaSeguraActivity.EXTRA_ESCENARIO, EscenarioRuta.SISMO.name)
        Robolectric.buildActivity(CamaraRutaSeguraActivity::class.java, intent).setup().use { ciclo ->
            val pantalla = ciclo.get()
            assertEquals(pantalla.getString(R.string.ruta_segura_camara_permiso_faltante),
                pantalla.findViewById<TextView>(R.id.txt_estado_camara).text.toString())
            pantalla.findViewById<View>(R.id.btn_cerrar_recorrido).performClick()
            assertTrue(pantalla.isFinishing)
        }
    }

    @Test fun explicaElPrimerPermisoDeRutaSeguraYPermiteCancelar() {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.CAMERA)
        Robolectric.buildActivity(MainActivity::class.java).setup().use { ciclo ->
            val pantalla = ciclo.get()
            pantalla.findViewById<BottomNavigationView>(R.id.navegacion_inferior)
                .selectedItemId = R.id.navigation_ruta_segura
            pantalla.supportFragmentManager.executePendingTransactions()
            pantalla.findViewById<View>(R.id.btn_iniciar_recorrido).performClick()

            val dialogo = ShadowDialog.getLatestDialog() as AlertDialog
            assertEquals(pantalla.getString(R.string.ruta_segura_permiso_mensaje),
                dialogo.findViewById<TextView>(android.R.id.message)?.text?.toString())
            dialogo.getButton(DialogInterface.BUTTON_NEGATIVE).performClick()
            assertNull(shadowOf(pantalla).nextStartedActivity)
        }
    }

    @Test fun abreRutaLocalSinInicioDeSesionYConservaLaOpcion3d() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.CAMERA)
        Robolectric.buildActivity(LoginActivity::class.java).setup().use { acceso ->
            val login = acceso.get()
            val boton = login.findViewById<View>(R.id.btn_ruta_sin_conexion)
            assertEquals(View.VISIBLE, boton.visibility)
            boton.performClick()
            val intent = shadowOf(login).nextStartedActivity
            assertEquals(EntradaRutaSeguraActivity::class.java.name, intent.component?.className)
            Robolectric.buildActivity(EntradaRutaSeguraActivity::class.java, intent).setup().use { recorrido ->
                val pantalla = recorrido.get()
                pantalla.supportFragmentManager.executePendingTransactions()
                pantalla.findViewById<SwitchMaterial>(R.id.activar_ruta_3d).isChecked = true
                pantalla.findViewById<View>(R.id.btn_iniciar_recorrido).performClick()
                val camara = shadowOf(pantalla).nextStartedActivity
                assertTrue(camara.getBooleanExtra(CamaraRutaSeguraActivity.EXTRA_REALIDAD_AUMENTADA, false))
            }
        }
    }
}
