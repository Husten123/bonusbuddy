package de.privat.kartenfach.filialen

import de.privat.kartenfach.data.POI_FUEL
import de.privat.kartenfach.data.POI_RAILWAY
import de.privat.kartenfach.data.Provider
import de.privat.kartenfach.data.Providers

/**
 * Welche Orte gehören zu einer Karte?
 * Ein Ort passt, wenn sein Name ODER seine Marke einem der [namen] entspricht (oder damit beginnt),
 * die Geschäftsart erlaubt ist und kein Ausschluss greift.
 */
data class Regel(
    /** Vergleichsformen, siehe [Texte.norm] */
    val namen: List<String>,
    /** erlaubte Geschäftsarten; null = alle */
    val arten: Set<String>? = null,
    /** Namen, die trotzdem nicht dazugehören */
    val nicht: List<String> = emptyList(),
    /** Alle Orte dieser Arten, egal wie sie heißen (Bahnhöfe, Tankstellen) */
    val nurNachArt: Boolean = false,
) {
    fun erlaubt(art: String): Boolean = arten?.contains(art) ?: true
}

/** Ergebnis: Regeln + verständliche Beschreibung. */
data class Zuordnung(
    val regeln: List<Regel>,
    /** z. B. „Lidl“ oder „alle Bahnhöfe“ */
    val beschreibung: String,
    val vorlage: Provider?,
) {
    val leer: Boolean get() = regeln.isEmpty()
}

object Regeln {

    /** Bestimmt, nach welchen Filialen für eine Karte gesucht wird. */
    fun fuer(kartenname: String, paket: String?, ortTyp: String?, eigeneSuche: String?): Zuordnung {
        val vorlage = Providers.forCard(kartenname, paket)
        when (ortTyp) {
            POI_RAILWAY -> return Zuordnung(listOf(BAHNHOEFE), "alle Bahnhöfe", vorlage)
            POI_FUEL -> return Zuordnung(listOf(TANKSTELLEN), "alle Tankstellen", vorlage)
        }
        // Im Editor selbst eingetragene Namen haben Vorrang (mehrere mit Komma getrennt)
        val eigene = eigeneSuche.orEmpty().split(',', ';').map { it.trim() }.filter { Texte.norm(it).length >= 2 }
        if (eigene.isNotEmpty()) {
            val regeln = eigene.flatMap { text ->
                val v = Providers.byStoreName(text)
                if (v.isNotEmpty()) v.flatMap { vorlagenRegeln(it) } else listOf(Regel(listOf(Texte.norm(text))))
            }
            return Zuordnung(regeln, eigene.joinToString(", "), vorlage)
        }
        // „Netto“ allein kann beide Ketten meinen
        if (paket == null || Providers.byPackage(paket) == null) {
            val genau = Providers.byStoreName(Providers.ohneFuellwoerter(kartenname))
            if (genau.size > 1) return Zuordnung(genau.flatMap { vorlagenRegeln(it) }, genau.joinToString(", ") { it.name }, vorlage)
        }
        if (vorlage != null) {
            val regeln = vorlagenRegeln(vorlage)
            val text = when {
                vorlage.allePlaetze == "railway" -> "alle Bahnhöfe"
                vorlage.partner.isNotEmpty() -> "Partner: " + vorlage.partner.joinToString(", ")
                else -> vorlage.storeNames.joinToString(", ")
            }
            return Zuordnung(regeln, text, vorlage)
        }
        val name = Texte.norm(Providers.ohneFuellwoerter(kartenname))
        return if (name.length < 2) Zuordnung(emptyList(), "", null)
        else Zuordnung(listOf(Regel(listOf(name))), Providers.ohneFuellwoerter(kartenname), null)
    }

    private fun vorlagenRegeln(v: Provider): List<Regel> = when {
        v.allePlaetze == "railway" -> listOf(BAHNHOEFE)
        v.partner.isNotEmpty() -> v.partner.mapNotNull { Providers.byName(it) }.flatMap { vorlagenRegeln(it) }
        v.storeNames.isEmpty() -> emptyList()
        else -> listOf(
            Regel(
                namen = v.storeNames.map { Texte.norm(it) }.filter { it.length >= 2 }.distinct(),
                arten = v.arten,
                nicht = v.exclude.map { Texte.norm(it) },
            )
        )
    }

    private val BAHNHOEFE = Regel(emptyList(), setOf("railway"), nurNachArt = true)
    private val TANKSTELLEN = Regel(emptyList(), setOf("fuel"), nurNachArt = true)
}
