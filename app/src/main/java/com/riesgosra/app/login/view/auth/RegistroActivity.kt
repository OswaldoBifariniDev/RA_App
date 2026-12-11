package com.riesgosra.app.login.view.auth

import android.content.Intent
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
import com.riesgosra.app.login.view.login.LoginActivity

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

        // Cambiar el campo según el tipo de identificación
        rgTipoIdentificacion.setOnCheckedChangeListener { _, checkedId ->

            etIdentificacion.text.clear()

            if (checkedId == R.id.rb_cedula) {

                etIdentificacion.inputType =
                    InputType.TYPE_CLASS_NUMBER

                etIdentificacion.hint =
                    getString(R.string.hint_cedula)

            } else {

                etIdentificacion.inputType =
                    InputType.TYPE_CLASS_TEXT or
                            InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
                            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS

                etIdentificacion.hint =
                    getString(R.string.hint_pasaporte)
            }
        }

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
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }

        // Registro exitoso
        viewModel.registroExitoso.observe(this) { exito ->
            if (exito) {

                Toast.makeText(
                    this,
                    "Cuenta creada. Inicia sesión con tu correo o identificación.",
                    Toast.LENGTH_LONG
                ).show()

                startActivity(Intent(this, LoginActivity::class.java))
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
}