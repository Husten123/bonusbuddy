package de.privat.kartenfach.filialen

import java.text.Normalizer
import java.util.Locale

/** Vergleichsformen für Geschäftsnamen. */
object Texte {

    /**
     * Kleinbuchstaben, ohne Akzente/Umlautpunkte, Satzzeichen als Leerzeichen:
     * „E-Center“ → „e center“, „McDonald's“ → „mcdonalds“, „Müller“ → „muller“, „H & M“ → „h & m“.
     */
    fun norm(input: String): String {
        var ascii = true
        for (c in input) if (c.code >= 128) { ascii = false; break }
        val text = if (ascii) input else Normalizer.normalize(input, Normalizer.Form.NFKD).lowercase(Locale.ROOT)
        val out = StringBuilder(text.length)
        for (raw in text) {
            val c = if (raw in 'A'..'Z') raw + 32 else raw
            when {
                c in 'a'..'z' || c in '0'..'9' || c == '&' -> out.append(c)
                c == '\'' || c == '`' || c == '’' || c == '´' || c == '‘' -> Unit      // Apostroph fällt weg
                c == 'ß' -> out.append("ss")
                c.code >= 128 && (Character.getType(c) == Character.NON_SPACING_MARK.toInt()) -> Unit
                c.code >= 128 && Character.isLetterOrDigit(c) -> out.append(c)
                out.isNotEmpty() && out.last() != ' ' -> out.append(' ')
            }
        }
        while (out.isNotEmpty() && out.last() == ' ') out.setLength(out.length - 1)
        return out.toString()
    }
}
