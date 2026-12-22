package com.riesgosra.app.rutasegura.presenter

import com.riesgosra.app.rutasegura.model.EscenarioRuta
import com.riesgosra.app.rutasegura.model.Indicacion
import com.riesgosra.app.rutasegura.model.PlanEvacuacion

/** El avance depende exclusivamente de nuevas lecturas, nunca de un temporizador. */
class RecorridoPresenter(
    private val plan: PlanEvacuacion,
    private val escenario: EscenarioRuta,
    bloqueosIniciales: Collection<String> = emptyList()
) {
    private val excluidos = bloqueosIniciales.toMutableSet()
    val bloqueos get() = excluidos.toList()
    private var ultimoQr: String? = null
    var actual: Indicacion = Indicacion.Desconocido
        private set

    fun leer(qr: String): Indicacion {
        if (qr != ultimoQr) {
            actual = plan.orientar(qr, escenario, excluidos)
            ultimoQr = qr.takeIf { actual != Indicacion.Desconocido }
        }
        return actual
    }

    fun bloquear(paso: Indicacion.Avance): Indicacion {
        if (actual != paso) return actual
        excluidos.add(paso.tramo.clave)
        val qr = checkNotNull(ultimoQr)
        ultimoQr = null
        return leer(qr)
    }
}
