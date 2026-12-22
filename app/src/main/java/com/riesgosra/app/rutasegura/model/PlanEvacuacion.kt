package com.riesgosra.app.rutasegura.model

import org.json.JSONObject
import java.util.PriorityQueue

enum class Giro { FRENTE, IZQUIERDA, DERECHA, VOLVER, SUBIR, BAJAR }

data class Punto(val id: String, val nombre: String, val metas: Set<EscenarioRuta>)
data class Tramo(
    val de: String, val a: String, val metros: Int,
    val giro: Giro, val escenarios: Set<EscenarioRuta>
) {
    // Si se comunica un bloqueo físico se excluyen ambos sentidos del tramo.
    val clave: String get() = if (de < a) "$de:$a" else "$a:$de"
}

sealed class Indicacion {
    object Desconocido : Indicacion()
    data class SinPaso(val punto: Punto) : Indicacion()
    data class Llegada(val punto: Punto) : Indicacion()
    data class Avance(
        val punto: Punto, val tramo: Tramo, val siguiente: Punto,
        val meta: Punto, val metrosRestantes: Int
    ) : Indicacion()
}

/** Solo el plan empaquetado define destinos y giros. El QR identifica un punto. */
class PlanEvacuacion private constructor(
    val id: String, val nombre: String, private val puntos: Map<String, Punto>,
    private val salidas: Map<String, List<Tramo>>
) {
    private data class Paso(val id: String, val distancia: Int, val primero: Tramo?)

    /** Dijkstra sobre los tramos permitidos para este simulacro. */
    fun orientar(qr: String, escenario: EscenarioRuta, bloqueos: Set<String> = emptySet()): Indicacion {
        val prefijo = "RRA:$id:"
        if (!qr.startsWith(prefijo)) return Indicacion.Desconocido
        val origen = puntos[qr.removePrefix(prefijo)] ?: return Indicacion.Desconocido
        val pendientes = PriorityQueue(compareBy<Paso> { it.distancia }.thenBy { it.id })
        val distancias = mutableMapOf(origen.id to 0)
        pendientes.add(Paso(origen.id, 0, null))
        while (pendientes.isNotEmpty()) {
            val paso = pendientes.remove()
            if (paso.distancia != distancias[paso.id]) continue
            val punto = puntos.getValue(paso.id)
            if (escenario in punto.metas) {
                val tramo = paso.primero ?: return Indicacion.Llegada(origen)
                return Indicacion.Avance(origen, tramo, puntos.getValue(tramo.a), punto, paso.distancia)
            }
            for (tramo in salidas[paso.id].orEmpty()) {
                if (escenario !in tramo.escenarios || tramo.clave in bloqueos) continue
                val distancia = paso.distancia + tramo.metros
                if (distancia < (distancias[tramo.a] ?: Int.MAX_VALUE)) {
                    distancias[tramo.a] = distancia
                    pendientes.add(Paso(tramo.a, distancia, paso.primero ?: tramo))
                }
            }
        }
        return Indicacion.SinPaso(origen)
    }

    companion object {
        private val codigo = Regex("[A-Z0-9_-]{1,32}")
        private fun JSONObject.codigo(clave: String) =
            (get(clave) as String).also { require(codigo.matches(it)) }

        private fun JSONObject.nombre() =
            (get("nombre") as String).trim().also { require(it.length in 1..64) }

        private fun JSONObject.escenarios(clave: String): Set<EscenarioRuta> {
            val lista = getJSONArray(clave)
            return (0 until lista.length()).map { EscenarioRuta.valueOf(lista.getString(it)) }.toSet()
        }

        fun leer(json: String): PlanEvacuacion {
            val raiz = JSONObject(json)
            val nodos = raiz.getJSONArray("puntos")
            require(nodos.length() in 1..2000)
            val puntos = List(nodos.length()) { i ->
                val nodo = nodos.getJSONObject(i)
                Punto(nodo.codigo("id"), nodo.nombre(), nodo.escenarios("metas"))
            }.associateBy { it.id }
            require(puntos.size == nodos.length() && puntos.values.any { it.metas.isNotEmpty() })
            val arcos = raiz.getJSONArray("tramos")
            val pares = mutableSetOf<Pair<String, String>>()
            val tramos = List(arcos.length()) { i ->
                val arco = arcos.getJSONObject(i)
                val de = arco.codigo("de")
                val a = arco.codigo("a")
                require(de != a && de in puntos && a in puntos && pares.add(de to a))
                val metros = arco.get("metros") as Int
                val permitidos = arco.escenarios("escenarios")
                require(metros in 1..10000 && permitidos.isNotEmpty())
                Tramo(de, a, metros, Giro.valueOf(arco.getString("giro")), permitidos)
            }
            return PlanEvacuacion(raiz.codigo("plan"), raiz.nombre(), puntos, tramos.groupBy { it.de })
        }
    }
}
