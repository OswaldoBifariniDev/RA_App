package com.riesgosra.app.rutasegura.model

import java.text.Normalizer
import java.util.Locale

enum class Letrero(val patron: Regex) {
    PUNTO_ENCUENTRO(Regex("\\b(?:PUNTO|ZONA) (?:DE )?(?:ENCUENTRO|REUNION)\\b")),
    SALIDA(Regex("\\b(?:SALIDAS?|EXIT)\\b")),
    ESCALERAS(Regex("\\b(?:ESCALERAS?|GRADAS?|STAIRS)\\b")),
    EXTINTOR(Regex("\\b(?:EXTINTOR(?:ES)?|EXTINGUISHER)\\b")),
    PATIO(Regex("\\b(?:PATIOS?|COURTYARD)\\b")),
    AULA(Regex("\\b(?:AULAS?|CLASSROOM)\\b")),
    TERRAZA(Regex("\\b(?:TERRAZAS?|AZOTEAS?)\\b"));

    companion object {
        private val acentos = Regex("\\p{M}+")
        private val separadores = Regex("[^A-Z0-9]+")
        private val salidaNegada = Regex(
            "\\b(?:SIN SALIDA|NO (?:ES (?:UNA |LA )?)?SALIDA|NO EXIT|EXIT CLOSED|" +
                "SALIDA (?:DE EMERGENCIA )?(?:BLOQUEADA|CERRADA|NO DISPONIBLE))\\b"
        )

        fun reconocer(texto: String): Letrero? {
            val normalizado = Normalizer.normalize(texto.uppercase(Locale.ROOT), Normalizer.Form.NFD)
                .replace(acentos, "")
                .replace(separadores, " ")
            return entries.firstOrNull {
                it.patron.containsMatchIn(normalizado) && (it != SALIDA || !salidaNegada.containsMatchIn(normalizado))
            }
        }
    }
}
