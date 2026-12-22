package com.riesgosra.app.login.view.auth

import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.riesgosra.app.R
import com.riesgosra.app.login.presenter.RegistroViewModel

class RegistroActivity : AppCompatActivity() {

    private val viewModel: RegistroViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_registro)

        val etNombreApellido = findViewById<EditText>(R.id.et_nombre_apellido)
        val etIdentificacion = findViewById<EditText>(R.id.et_identificacion)
        val etCorreoElectronico = findViewById<EditText>(R.id.et_correo_electronico)
        val etContrasena = findViewById<EditText>(R.id.et_contrasena)
        val btnRegistrar = findViewById<Button>(R.id.btn_registrar)
        val txtIrLogin = findViewById<TextView>(R.id.txt_ir_login)

        val rgTipoIdentificacion = findViewById<RadioGroup>(
            R.id.rg_tipo_identificacion
        )

        val tipoGuardado = savedInstanceState?.getInt(CLAVE_TIPO, R.id.rb_cedula)
            ?: R.id.rb_cedula
        rgTipoIdentificacion.check(tipoGuardado)
        actualizarCampoIdentificacion(etIdentificacion, tipoGuardado)

        // Botón de registro
        btnRegistrar.setOnClickListener {

            val nombre = etNombreApellido.text.toString()
            val identificacion = etIdentificacion.text.toString()
            val correo = etCorreoElectronico.text.toString()
            val contrasena = etContrasena.text.toString()

            val tipoIdentificacion =
                if (rgTipoIdentificacion.checkedRadioButtonId == R.id.rb_cedula) {
                    "cedula"
                } else {
                    "pasaporte"
                }

            viewModel.validarRegistro(
                nombre,
                identificacion,
                correo,
                contrasena,
                tipoIdentificacion
            )
        }

        // Regresar al inicio de sesión
        txtIrLogin.setOnClickListener {
            finish()
        }

        viewModel.registroEnCurso.observe(this) { enCurso ->
            btnRegistrar.isEnabled = !enCurso
            btnRegistrar.setText(if (enCurso) R.string.registro_en_curso else R.string.btn_registrar)
        }

        // Registro exitoso
        viewModel.registroExitoso.observe(this) { exito ->
            if (exito) {

                Toast.makeText(
                    this,
                    R.string.mensaje_registro_exitoso,
                    Toast.LENGTH_LONG
                ).show()

                finish()
            }
        }

        // Mostrar errores
        viewModel.mensajeError.observe(this) { error ->

            Toast.makeText(
                this,
                error,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        val identificacion = findViewById<EditText>(R.id.et_identificacion)
        findViewById<RadioGroup>(R.id.rg_tipo_identificacion)
            .setOnCheckedChangeListener { _, tipo ->
                identificacion.text.clear()
                actualizarCampoIdentificacion(identificacion, tipo)
            }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(CLAVE_TIPO, findViewById<RadioGroup>(R.id.rg_tipo_identificacion).checkedRadioButtonId)
        super.onSaveInstanceState(outState)
    }

    private fun actualizarCampoIdentificacion(campo: EditText, tipo: Int) {
        if (tipo == R.id.rb_cedula) {
            campo.inputType = InputType.TYPE_CLASS_NUMBER
            campo.setHint(R.string.hint_cedula)
        } else {
            campo.inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            campo.setHint(R.string.hint_pasaporte)
        }
    }

    private companion object {
        const val CLAVE_TIPO = "tipo_identificacion"
    }
}
