package com.riesgosra.app.fragment

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.fragment.app.Fragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.riesgosra.app.R
import com.riesgosra.app.login.model.data.SesionManager
import com.riesgosra.app.login.view.login.LoginActivity
import com.riesgosra.app.perfil.model.PerfilRepository
import com.riesgosra.app.perfil.model.PerfilUsuario
import com.riesgosra.app.perfil.presenter.PerfilPresenter
import com.riesgosra.app.perfil.presenter.PerfilView

class PerfilFragment : Fragment(R.layout.fragment_perfil), PerfilView {

    private var presenter: PerfilPresenter? = null

    private lateinit var repositorio: PerfilRepository

    // Seleccionar fotografía y conservar el permiso de lectura
    private val selectorImagenPerfil =
        registerForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { imagenSeleccionada: Uri? ->

            imagenSeleccionada?.let { uri ->

                val contexto = context
                    ?: return@registerForActivityResult

                try {
                    contexto.contentResolver
                        .takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )

                    if (repositorio.guardarFoto(uri.toString())) {
                        cargarFoto()
                    } else {
                        Toast.makeText(
                            contexto,
                            R.string.perfil_error_guardar,
                            Toast.LENGTH_SHORT
                        ).show()
                    }

                } catch (e: Exception) {

                    Toast.makeText(
                        contexto,
                        R.string.perfil_error_foto,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)

        ViewCompat.setAccessibilityHeading(
            view.findViewById(R.id.txt_titulo_perfil), true
        )

        ViewCompat.setAccessibilityHeading(
            view.findViewById(R.id.txt_nombre_perfil), true
        )

        ViewCompat.setAccessibilityHeading(
            view.findViewById(R.id.txt_titulo_info_perfil), true
        )

        repositorio = PerfilRepository(requireContext())

        presenter = PerfilPresenter(
            view = this,
            repository = repositorio,
            sesionManager = SesionManager(requireContext())
        )

        configurarEventos(view)

        presenter?.cargarPerfil()

        cargarFoto()
    }

    private fun configurarEventos(vista: View) {

        vista.findViewById<View>(
            R.id.btn_volver_inicio
        ).setOnClickListener {

            requireActivity()
                .findViewById<BottomNavigationView>(
                    R.id.navegacion_inferior
                )
                .selectedItemId = R.id.navigation_inicio
        }

        vista.findViewById<View>(
            R.id.btn_cambiar_foto_perfil
        ).setOnClickListener {

            selectorImagenPerfil.launch(arrayOf("image/*"))
        }

        vista.findViewById<View>(
            R.id.btn_editar_descripcion
        ).setOnClickListener {

            editarDescripcion()
        }

        vista.findViewById<MaterialButton>(
            R.id.btn_cerrar_sesion
        ).setOnClickListener {

            presenter?.cerrarSesion()
        }
    }

    // Mostrar fotografía guardada
    private fun cargarFoto() {

        val imagen = view?.findViewById<ImageView>(
            R.id.img_foto_perfil
        ) ?: return

        val fotoGuardada = repositorio.obtenerFoto()

        imagen.setImageResource(R.drawable.ic_perfil)

        if (!fotoGuardada.isNullOrBlank()) {

            try {

                imagen.setImageURI(Uri.parse(fotoGuardada))

                if (imagen.drawable == null) {
                    imagen.setImageResource(R.drawable.ic_perfil)
                }

            } catch (e: Exception) {

                imagen.setImageResource(R.drawable.ic_perfil)
            }
        }
    }

    // Ventana para editar la descripción
    private fun editarDescripcion() {

        val campoDescripcion = EditText(requireContext()).apply {

            setText(repositorio.obtenerDescripcion())

            hint = getString(R.string.perfil_hint_descripcion)

            inputType = InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                    InputType.TYPE_TEXT_FLAG_CAP_SENTENCES

            minLines = 3
            maxLines = 5

            filters = arrayOf(InputFilter.LengthFilter(250))
        }

        val contenedor = android.widget.LinearLayout(
            requireContext()
        ).apply {

            orientation = android.widget.LinearLayout.VERTICAL

            val espacio = resources.getDimensionPixelSize(
                R.dimen.espaciado_extra_grande
            )

            setPadding(espacio, 0, espacio, 0)

            addView(campoDescripcion)
        }

        AlertDialog.Builder(requireContext())
            .setTitle(R.string.perfil_editar_descripcion)
            .setView(contenedor)
            .setNegativeButton(
                R.string.perfil_cancelar,
                null
            )
            .setPositiveButton(
                R.string.perfil_guardar
            ) { _, _ ->

                val descripcion =
                    campoDescripcion.text.toString().trim()

                val guardado =
                    presenter?.guardarDescripcion(descripcion) == true

                Toast.makeText(
                    requireContext(),
                    if (guardado) {
                        R.string.perfil_descripcion_guardada
                    } else {
                        R.string.perfil_error_guardar
                    },
                    Toast.LENGTH_SHORT
                ).show()
            }
            .show()
    }

    override fun mostrarPerfil(perfil: PerfilUsuario) {

        val vistaPerfil = view ?: return

        val descripcion = perfil.descripcion.ifBlank {
            getString(R.string.perfil_sin_descripcion)
        }

        vistaPerfil.findViewById<TextView>(
            R.id.txt_nombre_perfil
        ).text = perfil.nombreMostrar

        vistaPerfil.findViewById<TextView>(
            R.id.txt_frase_perfil
        ).text = descripcion

        configurarDato(
            vista = vistaPerfil,
            contenedorId = R.id.dato_nombre_completo,
            iconoId = R.drawable.ic_persona,
            etiqueta = getString(R.string.perfil_nombres_completos),
            valor = perfil.nombresCompletos
        )

        configurarDato(
            vista = vistaPerfil,
            contenedorId = R.id.dato_correo,
            iconoId = R.drawable.ic_correo_perfil,
            etiqueta = getString(R.string.perfil_correo),
            valor = perfil.correoElectronico
        )

        configurarDato(
            vista = vistaPerfil,
            contenedorId = R.id.dato_descripcion,
            iconoId = R.drawable.ic_descripcion_perfil,
            etiqueta = getString(R.string.perfil_descripcion),
            valor = descripcion
        )
    }

    private fun configurarDato(
        vista: View,
        contenedorId: Int,
        iconoId: Int,
        etiqueta: String,
        valor: String
    ) {

        val contenedor =
            vista.findViewById<View>(contenedorId)

        contenedor.findViewById<ImageView>(
            R.id.img_icono_dato
        ).setImageResource(iconoId)

        contenedor.findViewById<TextView>(
            R.id.txt_etiqueta_dato
        ).text = etiqueta

        contenedor.findViewById<TextView>(
            R.id.txt_valor_dato
        ).text = valor
    }

    override fun abrirInicioSesion() {

        val intent = Intent(
            requireContext(),
            LoginActivity::class.java
        ).apply {

            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK
        }

        startActivity(intent)
    }

    override fun onDestroyView() {

        presenter = null

        super.onDestroyView()
    }
}