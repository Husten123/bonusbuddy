package de.privat.kartenfach

import de.privat.kartenfach.data.POI_FUEL
import de.privat.kartenfach.data.POI_RAILWAY
import de.privat.kartenfach.data.Providers
import de.privat.kartenfach.filialen.Filialdaten
import de.privat.kartenfach.filialen.Regeln
import de.privat.kartenfach.filialen.Texte
import de.privat.kartenfach.location.Ortung
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Prüft die Filialerkennung mit den echten, in der App enthaltenen Filialdaten. */
class FilialTest {

    private companion object {
        val daten: Filialdaten by lazy { File("src/main/assets/filialen.bin").inputStream().use { Filialdaten.lies(it) } }
    }

    private fun treffer(karte: String, paket: String? = null, ort: String? = null, suche: String? = null) =
        daten.treffer(Regeln.fuer(karte, paket, ort, suche).regeln)

    /** Steht man an dieser Stelle, muss die Karte innerhalb von [meter] erkannt werden. */
    private fun erkannt(karte: String, lat: Double, lon: Double, meter: Double = 300.0) {
        val n = daten.naechste(treffer(karte), lat, lon, 1).firstOrNull()
        assertTrue("$karte: nächste Filiale ${n?.name} ${n?.strasse} ist ${n?.meter} m weg", n != null && n.meter <= meter)
    }

    @Test fun datenSindVollstaendig() {
        assertTrue("nur ${daten.anzahl} Orte", daten.anzahl > 500_000)
        assertTrue(daten.stand > 20260101)
        File("src/main/assets/filialen.bin").inputStream().use { assertEquals(daten.stand, Filialdaten.stand(it)) }
    }

    /** Echte Standorte in Lutherstadt Wittenberg. */
    @Test fun wittenberg() {
        for (k in listOf("Lidl Plus", "Lidl", "LIDL Plus Karte")) erkannt(k, 51.8713, 12.6480, 1_500.0)
        // Lerchenbergstraße: Kaufland, Takko, KiK, Deichmann, Rossmann, Ernsting's family
        val takko = daten.naechste(treffer("Takko"), 51.8713, 12.6480, 1).first()
        assertTrue(takko.strasse, takko.strasse.startsWith("Lerchenberg"))
        for (k in listOf("Takko Friends", "Takko Fashion", "KiK", "Kaufland Card", "Kaufland", "Deichmann", "ROSSMANN"))
            erkannt(k, takko.lat, takko.lon, 250.0)
        // Teucheler Weg: E-Center, dm, Fressnapf
        val dm = daten.naechste(treffer("Mein dm"), 51.8806, 12.6511, 1).first()
        for (k in listOf("EDEKA", "E-Center", "Fressnapf Friends", "Maxizoo / Fressnapf", "PAYBACK")) erkannt(k, dm.lat, dm.lon, 250.0)
        // beide Lidl-Märkte
        val lidl = daten.naechste(treffer("Lidl"), 51.8713, 12.6480, 2)
        assertEquals(setOf("Berliner Chaussee", "Dessauer Straße"), lidl.map { it.strasse }.toSet())
        assertTrue(lidl.all { it.meter < 3_000 })
    }

    /** Takko und Kaufland teilen sich eine Wand: Wer bei Takko steht, bekommt Takko zuerst – und umgekehrt. */
    @Test fun nachbarlaeden() {
        fun vorn(lat: Double, lon: Double) = listOf("Takko Fashion", "Kaufland", "KiK", "Deichmann")
            .minByOrNull { daten.naechste(treffer(it), lat, lon, 1).first().rang }
        for (k in listOf("Takko Fashion", "Kaufland", "KiK", "Deichmann")) {
            val o = daten.naechste(treffer(k), 51.8800, 12.6655, 1).first()
            assertEquals(k, vorn(o.lat, o.lon))
        }
    }

    @Test fun jedeVorlageFindetFilialen() {
        val ohne = setOf("Miles & More", "Yves Rocher", "SHOP APOTHEKE", "Apotheken-Kundenkarte", "Weltbild", "bonprix")
        for (p in Providers.all) {
            if (p.name in ohne || p.category.startsWith("Sonstige")) continue
            val n = treffer(p.name).size
            assertTrue("${p.name}: nur $n Filialen", n >= 3)
            assertEquals("Karte „${p.name}“ findet ihre eigene Vorlage nicht", p.name, Providers.forCard(p.name, null)?.name)
        }
    }

    @Test fun grosseKettenVollstaendig() {
        val mindestens = mapOf(
            "Lidl Plus" to 3000, "ALDI" to 3800, "EDEKA" to 5000, "REWE Bonus" to 3500, "Kaufland Card" to 700, "PENNY" to 1900,
            "Netto Marken-Discount" to 4000, "Takko Friends" to 900, "KiK" to 1900, "NKD" to 1000, "dm" to 2000, "ROSSMANN" to 2100,
            "Fressnapf Friends" to 850, "Deichmann" to 1000, "Aral" to 2000, "Shell" to 1600, "McDonald's" to 1300, "Thalia" to 300,
        )
        for ((k, n) in mindestens) treffer(k).size.let { assertTrue("$k: $it statt mindestens $n", it >= n) }
    }

    @Test fun keineVerwechslungen() {
        fun arten(k: String) = treffer(k).map { daten.ort(it, 0.0, 0.0).art }.toSet()
        assertEquals(setOf("clothes"), arten("Adler"))
        assertEquals(setOf("fuel"), arten("ORLEN"))
        assertFalse("bakery" in arten("Müller"))
        assertTrue("fuel" in arten("Aral"))
        assertFalse(treffer("Globus").any { daten.ort(it, 0.0, 0.0).name.contains("Baumarkt") })
        assertFalse(treffer("Netto (mit dem Hund)").any { daten.ort(it, 0.0, 0.0).marke == "Netto Marken-Discount" })
        assertEquals(null, Providers.forCard("Adler Apotheke", null))
        assertEquals(null, Providers.forCard("Star Döner", null))
        assertFalse(treffer("dm").any { daten.ort(it, 0.0, 0.0).name.contains("Auto") })
    }

    @Test fun kartennamen() {
        val soll = mapOf(
            "LIDL Plus" to "Lidl Plus", "lidl karte" to "Lidl Plus", "Mein dm" to "dm", "TAKKO Friends" to "Takko Friends",
            "Netto App" to "Netto Marken-Discount", "DB Navigator" to "DB BahnBonus", "K-Card" to "Kaufland Card", "Aldi Nord" to "ALDI",
            "H & M" to "H&M", "Media Markt" to "MediaMarkt", "McDonald’s" to "McDonald's", "Shell ClubSmart" to "Shell",
            "Toom Baumarkt" to "toom", "Payback Karte" to "PAYBACK", "Bäcker Steinecke" to "Steinecke",
        )
        for ((k, v) in soll) assertEquals(k, v, Providers.forCard(k, null)?.name)
        assertEquals("Lidl Plus", Providers.forCard("Meine Einkaufskarte", "com.lidl.eci.lidlplus")?.name)
        // „Netto“ allein meint beide Ketten
        assertTrue(treffer("Netto").size > treffer("Netto Marken-Discount").size)
    }

    @Test fun eigeneSucheUndOrtTyp() {
        assertEquals(treffer("Lidl").size + treffer("KiK").size, treffer("Irgendwas", suche = "Lidl, KiK").size)
        assertTrue(treffer("Egal", ort = POI_RAILWAY).size > 5_000)
        assertTrue(treffer("Egal", ort = POI_FUEL).size > 12_000)
        assertEquals(0, treffer("Fitnessstudio XY 4711").size)
    }

    @Test fun umgebungUndEntfernung() {
        val u = daten.umgebung(51.8713, 12.6480, 1_000.0, 500)
        assertTrue(u.size > 50)
        assertTrue(u.zipWithNext().all { (a, b) -> a.meter <= b.meter })
        assertEquals(111_195.0, Filialdaten.meter(51.0, 12.0, 52.0, 12.0), 50.0)
    }

    @Test fun vergleichsform() {
        assertEquals("e center", Texte.norm("E-Center"))
        assertEquals("mcdonalds", Texte.norm("McDonald’s"))
        assertEquals("muller", Texte.norm("Müller"))
        assertEquals("strasse", Texte.norm("Straße"))
        assertEquals("h & m", Texte.norm(" H & M "))
    }

    @Test fun genauerStandortWirdNichtUeberschrieben() {
        val s = 1_000_000_000L
        assertTrue(Ortung.besser(20f, 5 * s, null, 0))
        assertTrue(Ortung.besser(10f, 5 * s, 500f, 0))
        assertFalse("grobe WLAN-Ortung direkt nach GPS", Ortung.besser(800f, 5 * s, 10f, 0))
        assertTrue("aber nach einer halben Minute", Ortung.besser(800f, 30 * s, 10f, 0))
        assertFalse("ältere Messung", Ortung.besser(5f, 0, 50f, 5 * s))
    }
}
