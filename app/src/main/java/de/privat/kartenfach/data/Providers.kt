package de.privat.kartenfach.data

/**
 * Kartenvorlage (vorgefertigtes Geschäft). Die Farbe ist nur ein Startwert – sobald die
 * Händler-App installiert ist oder ein eigenes Logo gewählt wird, wird die
 * Farbe automatisch aus dem Logo übernommen.
 *
 * [appHint] ist das Stichwort, mit dem unter den installierten Apps nach der
 * passenden Original-App gesucht wird.
 */
data class Provider(
    val name: String,
    val category: String,
    val color: Int,
    val appHint: String = name.substringBefore(' ').lowercase(),
    /** Bekannte Paketnamen der Original-App (für sichere Zuordnung und Play-Store-Link). */
    val packages: List<String> = emptyList(),
    /**
     * Wie die Filialen in OpenStreetMap heißen (Name oder Marke), z. B. „Lidl Plus“ → „Lidl“.
     * Leer = keine Filialzuordnung über den Namen (z. B. PAYBACK, Bibliotheksausweis).
     */
    val storeNames: List<String> = emptyList(),
    /** Filialnamen, die trotz ähnlichem Namen NICHT dazugehören (z. B. Globus ≠ Globus Baumarkt). */
    val exclude: List<String> = emptyList(),
)

object Providers {

    private const val BONUS = "Bonusprogramme"
    private const val SUPERMARKT = "Supermärkte & Großhandel"
    private const val GETRAENKE = "Getränkemärkte"
    private const val DROGERIE = "Drogerie, Kosmetik & Apotheke"
    private const val TIER = "Tierbedarf & Garten"
    private const val BAU = "Baumarkt"
    private const val MOEBEL = "Möbel, Wohnen, Deko & Sonderposten"
    private const val TANKEN = "Tankstellen & Mobilität"
    private const val MODE = "Mode, Schuhe & Sport"
    private const val TECHNIK = "Elektronik"
    private const val BUCH = "Bücher, Spielwaren & Süßes"
    private const val ESSEN = "Restaurants, Bäcker & Cafés"
    private const val FREIZEIT = "Optik, Kino & Freizeit"
    private const val SONSTIGES = "Sonstige Karten (Vorlagen)"

    /** Paketnamen der Original-Apps. */
    private val PACKAGES: Map<String, List<String>> = mapOf(
        "EDEKA" to listOf("de.edeka.genuss"),
        "REWE Bonus" to listOf("de.rewe.app.mobile"),
        "Lidl Plus" to listOf("com.lidl.eci.lidlplus"),
        "Kaufland Card" to listOf("com.kaufland.Kaufland"),
        "Netto Marken-Discount" to listOf("com.valuephone.vpnetto"),
        "PENNY" to listOf("de.penny.app"),
        "Globus" to listOf("de.globus.meinglobus"),
        "ALDI" to listOf("de.aldiNord.android", "de.apptiv.business.android.aldi_de"),
        "PAYBACK" to listOf("de.payback.client.android"),
        "DeutschlandCard" to listOf("de.deutschlandcard.app"),
        "DB BahnBonus" to listOf("de.hafas.android.db"),
        "ROSSMANN" to listOf("de.rossmann.app.android"),
        "dm" to listOf("de.dm.meindm.android"),
        "Müller" to listOf("at.helloagain.muellerde"),
        "Douglas" to listOf("com.douglas.main"),
        "Fressnapf Friends" to listOf("com.fressnapf.mobileapp"),
        "DAS FUTTERHAUS" to listOf("com.futterhaus.app"),
        "Zoo & Co." to listOf("de.sagaflor.zooundcoapp"),
        "OBI" to listOf("de.obi.app"),
        "HORNBACH" to listOf("de.hornbach"),
        "BAUHAUS" to listOf("info.bauhaus.bauhaus"),
        "toom" to listOf("de.toom.app"),
        "IKEA Family" to listOf("com.ingka.ikea.app"),
        "mömax" to listOf("com.moemax.app"),
        "XXXLutz" to listOf("com.xxxlutz.app"),
        "Shell" to listOf("com.shell.sitibv.retail"),
        "Esso" to listOf("com.firstdata.esso_germany"),
        "TotalEnergies" to listOf("com.circlekeurope.android"),
        "H&M" to listOf("com.hm.goe"),
        "C&A" to listOf("com.canda.mobileapp"),
        "Deichmann" to listOf("com.deichmann.deichmannapp"),
        "Tchibo" to listOf("de.tchibo.app"),
        "MediaMarkt" to listOf("com.media.markt"),
        "Saturn" to listOf("com.media.saturn"),
        "Thalia" to listOf("eu.thalia.app"),
        "Decathlon" to listOf("com.decathlon.app"),
        "McDonald's" to listOf("de.mcdonalds.mcdonaldsinfoapp"),
        "Burger King" to listOf("de.burgerking.kingfinder"),
        "Subway" to listOf("com.subway.mobile.emea.germany"),
        "KFC" to listOf("com.kfc.de.mobileapp"),
    )

    /**
     * So heißen die Filialen in OpenStreetMap (Name/Marke). Ohne Eintrag gilt der Kartenname
     * ohne Zusätze wie „Plus“, „Card“, „Friends“. Hier stehen nur Abweichungen.
     */
    private val STORE_NAMES: Map<String, List<String>> = mapOf(
        "EDEKA" to listOf("EDEKA", "E center", "E-Center", "EDEKA center", "E aktiv markt", "E neukauf", "EDEKA xpress"),
        "Marktkauf" to listOf("Marktkauf"),
        "REWE Bonus" to listOf("REWE", "REWE City", "REWE Center", "REWE to go"),
        "Lidl Plus" to listOf("Lidl"),
        "Kaufland Card" to listOf("Kaufland"),
        "Netto Marken-Discount" to listOf("Netto Marken-Discount", "Netto"),
        "PENNY" to listOf("Penny", "Penny Markt", "PENNY Markt"),
        "ALDI" to listOf("ALDI", "Aldi Nord", "Aldi Süd", "ALDI SÜD", "ALDI Nord"),
        "NP-Markt" to listOf("NP", "NP-Markt", "NP Markt"),
        "nah & gut" to listOf("nah & gut", "nah und gut"),
        "Globus" to listOf("Globus", "Globus SB-Warenhaus"),
        "tegut…" to listOf("tegut", "tegut…", "tegut... teo"),
        "denn's Biomarkt" to listOf("denn's Biomarkt", "denns BioMarkt", "denn's"),
        "METRO" to listOf("METRO", "Metro Großmarkt"),
        "SELGROS" to listOf("Selgros", "SELGROS cash & carry"),
        "DB BahnBonus" to listOf("DB Reisezentrum", "DB Reisebüro", "DB Lounge"),
        "dm" to listOf("dm", "dm-drogerie markt", "dm drogerie markt"),
        "Müller" to listOf("Müller", "Drogerie Müller", "Müller Drogerie"),
        "BUDNI" to listOf("BUDNI", "Budnikowsky"),
        "Apotheken-Kundenkarte" to emptyList(),
        "Fressnapf Friends" to listOf("Fressnapf", "Maxi Zoo", "Fressnapf XXL"),
        "DAS FUTTERHAUS" to listOf("Das Futterhaus", "Futterhaus"),
        "Zoo & Co." to listOf("Zoo & Co.", "Zoo & Co", "Zoo und Co"),
        "Kölle Zoo" to listOf("Kölle Zoo", "Kölle-Zoo"),
        "Pflanzen-Kölle" to listOf("Pflanzen-Kölle", "Pflanzen Kölle"),
        "Raiffeisen-Markt" to listOf("Raiffeisen-Markt", "Raiffeisenmarkt", "Raiffeisen Markt"),
        "hagebaumarkt" to listOf("hagebaumarkt", "hagebau", "hagebau markt"),
        "Globus Baumarkt" to listOf("Globus Baumarkt"),
        "HELLWEG" to listOf("HELLWEG", "Hellweg Baumarkt"),
        "Sonderpreis Baumarkt" to listOf("Sonderpreis Baumarkt", "Sonderpreis-Baumarkt"),
        "IKEA Family" to listOf("IKEA"),
        "JYSK" to listOf("JYSK", "Dänisches Bettenlager"),
        "Thomas Philipps" to listOf("Thomas Philipps"),
        "Mäc-Geiz" to listOf("Mäc-Geiz", "Mäc Geiz"),
        "TotalEnergies" to listOf("TotalEnergies", "Total"),
        "Eni" to listOf("Eni", "Agip"),
        "ORLEN" to listOf("ORLEN", "Star"),
        "ADAC" to listOf("ADAC"),
        "H&M" to listOf("H&M", "H & M"),
        "C&A" to listOf("C&A", "C & A"),
        "Takko Friends" to listOf("Takko", "Takko Fashion"),
        "Ernsting's family" to listOf("Ernsting's family", "Ernstings family"),
        "TK Maxx" to listOf("TK Maxx", "T.K. Maxx"),
        "Peek & Cloppenburg" to listOf("Peek & Cloppenburg", "P&C"),
        "GALERIA" to listOf("GALERIA", "Galeria Kaufhof", "Galeria Karstadt Kaufhof", "Karstadt"),
        "Jack & Jones" to listOf("Jack & Jones", "Jack and Jones"),
        "Siemes Schuhcenter" to listOf("Siemes Schuhcenter", "Siemes"),
        "SportScheck" to listOf("SportScheck", "Sport Scheck"),
        "Sport 2000" to listOf("Sport 2000"),
        "MediaMarkt" to listOf("MediaMarkt", "Media Markt"),
        "Smyths Toys" to listOf("Smyths Toys", "Smyths"),
        "Spielwaren Rofu" to listOf("ROFU", "Rofu Kinderland"),
        "McDonald's" to listOf("McDonald's", "McDonalds"),
        "Dunkin'" to listOf("Dunkin'", "Dunkin Donuts", "Dunkin' Donuts"),
        "Domino's" to listOf("Domino's", "Domino's Pizza"),
        "L'Osteria" to listOf("L'Osteria"),
        "Coffee Fellows" to listOf("Coffee Fellows"),
        "Apollo Optik" to listOf("Apollo", "Apollo-Optik", "Apollo Optik"),
        "UCI Kinowelt" to listOf("UCI", "UCI Kinowelt"),
        "Miles & More" to emptyList(),
        "PAYBACK" to emptyList(),
        "DeutschlandCard" to emptyList(),
    )

    /** Filialnamen, die trotz ähnlichem Namen nicht zur Karte gehören. */
    private val EXCLUDE: Map<String, List<String>> = mapOf(
        "Globus" to listOf("Globus Baumarkt"),
        "Netto Marken-Discount" to emptyList(),
        "Müller" to listOf("Müller Bäckerei", "Bäckerei Müller", "Fleischerei Müller"),
    )

    /** Vorlagen ohne Filialen (allgemeine Karten wie Bibliotheksausweis). */
    private val GENERIC = setOf(
        "Bibliotheksausweis", "Fitnessstudio", "Mitgliedsausweis", "Schwimmbad / Therme",
        "Studierendenausweis", "Werkstatt / Autohaus", "Gutschein- / Geschenkkarte",
        "Stempelkarte (Bäcker, Café)", "Arbeitgeber-Ausweis", "Vereinsausweis",
    )

    private fun p(name: String, category: String, color: Long, hint: String? = null) =
        Provider(
            name = name,
            category = category,
            color = color.toInt(),
            appHint = hint ?: name.substringBefore(' ').lowercase(),
            packages = PACKAGES[name] ?: emptyList(),
            storeNames = when {
                name in GENERIC -> emptyList()
                STORE_NAMES.containsKey(name) -> STORE_NAMES.getValue(name)
                else -> listOf(stripSuffix(name))
            },
            exclude = EXCLUDE[name] ?: emptyList(),
        )

    /** „Takko Friends“ → „Takko“, „Kaufland Card“ → „Kaufland“. */
    fun stripSuffix(name: String): String =
        name.trim()
            .replace(Regex("\\s+(Friends|Plus|Bonus|Card|Karte|Family|Club|App|Marken-Discount|Kundenkarten?)$", RegexOption.IGNORE_CASE), "")
            .trim().trimEnd('…', '.', ' ')

    val all: List<Provider> = listOf(
        p("PAYBACK", BONUS, 0xFF0046AA),
        p("DeutschlandCard", BONUS, 0xFF0A6EB4),
        p("Miles & More", BONUS, 0xFF05164D, "miles & more"),
        p("DB BahnBonus", BONUS, 0xFFEC0016, "db"),

        p("EDEKA", SUPERMARKT, 0xFFFFD500),
        p("Marktkauf", SUPERMARKT, 0xFF1A4B9C),
        p("NP-Markt", SUPERMARKT, 0xFFE30613, "np"),
        p("nah & gut", SUPERMARKT, 0xFF7AB51D, "nah & gut"),
        p("REWE Bonus", SUPERMARKT, 0xFFCC071E),
        p("Lidl Plus", SUPERMARKT, 0xFF0050AA, "lidl"),
        p("Kaufland Card", SUPERMARKT, 0xFFE10915),
        p("Netto Marken-Discount", SUPERMARKT, 0xFFFFD500),
        p("PENNY", SUPERMARKT, 0xFFCD1414),
        p("Globus", SUPERMARKT, 0xFF00843D),
        p("ALDI", SUPERMARKT, 0xFF00205B),
        p("NORMA", SUPERMARKT, 0xFFE2001A),
        p("tegut…", SUPERMARKT, 0xFFE3051B, "tegut"),
        p("HIT", SUPERMARKT, 0xFFE30613),
        p("famila", SUPERMARKT, 0xFFE30613),
        p("Combi", SUPERMARKT, 0xFFE30613),
        p("Mix Markt", SUPERMARKT, 0xFFE30613, "mix markt"),
        p("denn's Biomarkt", SUPERMARKT, 0xFF6CA22C, "denn's"),
        p("Alnatura", SUPERMARKT, 0xFF8DB63C),
        p("METRO", SUPERMARKT, 0xFF002D72),
        p("SELGROS", SUPERMARKT, 0xFFE30613),

        p("Getränke Hoffmann", GETRAENKE, 0xFF00843D, "hoffmann"),
        p("trinkgut", GETRAENKE, 0xFFE30613),
        p("Fristo", GETRAENKE, 0xFF0066B3),
        p("Orterer", GETRAENKE, 0xFF003C7D),

        p("ROSSMANN", DROGERIE, 0xFFC3002F),
        p("dm", DROGERIE, 0xFF002878),
        p("Müller", DROGERIE, 0xFFF39200),
        p("BUDNI", DROGERIE, 0xFF0069B4),
        p("Douglas", DROGERIE, 0xFF1E1E1E),
        p("Pieper", DROGERIE, 0xFF1E1E1E),
        p("Yves Rocher", DROGERIE, 0xFF2D6A3E),
        p("The Body Shop", DROGERIE, 0xFF004236, "body shop"),
        p("Lush", DROGERIE, 0xFF1E1E1E),
        p("Rituals", DROGERIE, 0xFF4A4A4A),
        p("Apotheken-Kundenkarte", DROGERIE, 0xFFE30613, "apotheke"),
        p("DocMorris", DROGERIE, 0xFF00A13A),
        p("SHOP APOTHEKE", DROGERIE, 0xFF00A13A, "shop apotheke"),

        p("Fressnapf Friends", TIER, 0xFF5A9E2B),
        p("DAS FUTTERHAUS", TIER, 0xFF00843D, "futterhaus"),
        p("Zoo & Co.", TIER, 0xFF0067B1, "zoo & co"),
        p("Kölle Zoo", TIER, 0xFF00843D, "kölle"),
        p("Dehner", TIER, 0xFF00843D),
        p("Pflanzen-Kölle", TIER, 0xFF00843D, "kölle"),
        p("Raiffeisen-Markt", TIER, 0xFF00843D, "raiffeisen"),

        p("OBI", BAU, 0xFFFF7E21),
        p("HORNBACH", BAU, 0xFFF7A600),
        p("BAUHAUS", BAU, 0xFFE30613),
        p("toom", BAU, 0xFFC8102E),
        p("hagebaumarkt", BAU, 0xFFE30613, "hagebau"),
        p("HELLWEG", BAU, 0xFF0066B3),
        p("Globus Baumarkt", BAU, 0xFFE30613, "globus baumarkt"),
        p("Hammer", BAU, 0xFFE30613),
        p("Sonderpreis Baumarkt", BAU, 0xFFE30613, "sonderpreis"),

        p("IKEA Family", MOEBEL, 0xFF0058A3),
        p("JYSK", MOEBEL, 0xFF143C8A),
        p("mömax", MOEBEL, 0xFFE2007A),
        p("XXXLutz", MOEBEL, 0xFFE30613),
        p("Höffner", MOEBEL, 0xFFE30613),
        p("POCO", MOEBEL, 0xFFE30613),
        p("ROLLER", MOEBEL, 0xFFE30613),
        p("porta", MOEBEL, 0xFFE30613),
        p("Sconto", MOEBEL, 0xFFE30613),
        p("Möbel Boss", MOEBEL, 0xFFE30613, "boss"),
        p("Segmüller", MOEBEL, 0xFF00305E),
        p("DEPOT", MOEBEL, 0xFF6B1F2A),
        p("Butlers", MOEBEL, 0xFF1E1E1E),
        p("Tchibo", MOEBEL, 0xFF1A2E5A),
        p("TEDi", MOEBEL, 0xFF00519E),
        p("Woolworth", MOEBEL, 0xFFE30613),
        p("Action", MOEBEL, 0xFF0066B3),
        p("Pepco", MOEBEL, 0xFF1E1E1E),
        p("KODi", MOEBEL, 0xFFE30613),
        p("Mäc-Geiz", MOEBEL, 0xFFFFD500, "mäc"),
        p("Thomas Philipps", MOEBEL, 0xFFE30613, "thomas philipps"),

        p("Shell", TANKEN, 0xFFFFD500),
        p("Aral", TANKEN, 0xFF0063AF),
        p("Esso", TANKEN, 0xFFE2001A),
        p("TotalEnergies", TANKEN, 0xFFED0000),
        p("JET", TANKEN, 0xFFFFD400),
        p("Eni", TANKEN, 0xFFFFD100),
        p("AVIA", TANKEN, 0xFFE30613),
        p("ORLEN", TANKEN, 0xFFE30613),
        p("HEM", TANKEN, 0xFFE30613),
        p("bft", TANKEN, 0xFF0066B3),
        p("ADAC", TANKEN, 0xFFFFCC00),

        p("H&M", MODE, 0xFFE50010, "h&m"),
        p("C&A", MODE, 0xFF0D3D8A, "c&a"),
        p("Takko Friends", MODE, 0xFF6B2D5C),
        p("Ernsting's family", MODE, 0xFFE2007A, "ernsting's"),
        p("KiK", MODE, 0xFFE30613),
        p("NKD", MODE, 0xFFE30613),
        p("Adler", MODE, 0xFF003C7D),
        p("Bonita", MODE, 0xFF1E1E1E),
        p("Gerry Weber", MODE, 0xFF1E1E1E, "gerry weber"),
        p("Tom Tailor", MODE, 0xFF003C7D, "tom tailor"),
        p("Street One", MODE, 0xFF1E1E1E, "street one"),
        p("Jack & Jones", MODE, 0xFF1E1E1E, "jack & jones"),
        p("New Yorker", MODE, 0xFF1E1E1E, "new yorker"),
        p("Hunkemöller", MODE, 0xFF1E1E1E),
        p("TK Maxx", MODE, 0xFFC8102E, "tk maxx"),
        p("bonprix", MODE, 0xFF1E1E1E),
        p("s.Oliver", MODE, 0xFF1E1E1E),
        p("Esprit", MODE, 0xFFE30613),
        p("Peek & Cloppenburg", MODE, 0xFF1E1E1E, "peek"),
        p("Breuninger", MODE, 0xFF1E1E1E),
        p("GALERIA", MODE, 0xFF1E1E1E),
        p("Leffers", MODE, 0xFF1E1E1E),
        p("Wöhrl", MODE, 0xFF1E1E1E),
        p("engelhorn", MODE, 0xFF1E1E1E),
        p("Deichmann", MODE, 0xFF008A40),
        p("RENO", MODE, 0xFFC8102E),
        p("Siemes Schuhcenter", MODE, 0xFFE30613, "siemes"),
        p("Görtz", MODE, 0xFF1E1E1E),
        p("SNIPES", MODE, 0xFF1E1E1E),
        p("Decathlon", MODE, 0xFF0082C3),
        p("INTERSPORT", MODE, 0xFF003E7E),
        p("Sport 2000", MODE, 0xFF1E1E1E, "sport 2000"),
        p("SportScheck", MODE, 0xFF1E1E1E),
        p("Jack Wolfskin", MODE, 0xFFF7A600, "jack wolfskin"),
        p("Pandora", MODE, 0xFF1E1E1E),
        p("CHRIST", MODE, 0xFF1E1E1E),

        p("MediaMarkt", TECHNIK, 0xFFDF0000),
        p("Saturn", TECHNIK, 0xFFF26F21),
        p("expert", TECHNIK, 0xFFE30613),
        p("EURONICS", TECHNIK, 0xFF003D7C),
        p("MEDIMAX", TECHNIK, 0xFFE30613),
        p("Conrad", TECHNIK, 0xFF0F4C81),
        p("Cyberport", TECHNIK, 0xFF0B64B4),

        p("Thalia", BUCH, 0xFF00747A),
        p("Hugendubel", BUCH, 0xFF003C71),
        p("Mayersche", BUCH, 0xFF003C71),
        p("Osiander", BUCH, 0xFF003C71),
        p("Weltbild", BUCH, 0xFFE30613),
        p("Smyths Toys", BUCH, 0xFF00539F, "smyths"),
        p("Spielwaren Rofu", BUCH, 0xFFE30613, "rofu"),
        p("Hussel", BUCH, 0xFF6B1F2A),
        p("Lindt", BUCH, 0xFF003C71),

        p("McDonald's", ESSEN, 0xFFDA291C, "mcdonald"),
        p("Burger King", ESSEN, 0xFFD62300, "burger king"),
        p("Subway", ESSEN, 0xFF008C15),
        p("KFC", ESSEN, 0xFFA3080C),
        p("Starbucks", ESSEN, 0xFF00704A),
        p("Coffee Fellows", ESSEN, 0xFF6B3E26, "coffee fellows"),
        p("NORDSEE", ESSEN, 0xFF00508C),
        p("Vapiano", ESSEN, 0xFFC8102E),
        p("Dunkin'", ESSEN, 0xFFFF671F, "dunkin"),
        p("Pizza Hut", ESSEN, 0xFFC8102E, "pizza hut"),
        p("Domino's", ESSEN, 0xFF006491, "domino"),
        p("L'Osteria", ESSEN, 0xFFC8102E, "osteria"),
        p("Hans im Glück", ESSEN, 0xFF1E1E1E, "hans im glück"),
        p("Block House", ESSEN, 0xFF1E1E1E, "block house"),
        p("BackWerk", ESSEN, 0xFFE30613),
        p("Kamps", ESSEN, 0xFF6B3E26),
        p("Ditsch", ESSEN, 0xFFE30613),

        p("Fielmann", FREIZEIT, 0xFF003C7D),
        p("Apollo Optik", FREIZEIT, 0xFF003C7D, "apollo"),
        p("CineStar", FREIZEIT, 0xFF1E1E1E),
        p("CinemaxX", FREIZEIT, 0xFF1E1E1E),
        p("UCI Kinowelt", FREIZEIT, 0xFF1E1E1E, "uci"),
        p("Cineplex", FREIZEIT, 0xFFE30613),

        p("Bibliotheksausweis", SONSTIGES, 0xFF00747A, "bibliothek"),
        p("Fitnessstudio", SONSTIGES, 0xFF1E1E1E, "fitness"),
        p("Mitgliedsausweis", SONSTIGES, 0xFF2E5D4B, "mitglied"),
        p("Vereinsausweis", SONSTIGES, 0xFF2E5D4B, "verein"),
        p("Schwimmbad / Therme", SONSTIGES, 0xFF0082C3, "therme"),
        p("Studierendenausweis", SONSTIGES, 0xFF003C7D, "uni"),
        p("Arbeitgeber-Ausweis", SONSTIGES, 0xFF4A4A4A, "ausweis"),
        p("Werkstatt / Autohaus", SONSTIGES, 0xFF4A4A4A, "autohaus"),
        p("Gutschein- / Geschenkkarte", SONSTIGES, 0xFFE2007A, "gutschein"),
        p("Stempelkarte (Bäcker, Café)", SONSTIGES, 0xFF6D4C41, "stempel"),
    )

    /** Farbauswahl im Editor. */
    val palette: List<Int> = listOf(
        0xFF2E5D4B, 0xFF0046AA, 0xFF00747A, 0xFF5A9E2B, 0xFFF39200, 0xFFFFD500,
        0xFFE30613, 0xFFE2007A, 0xFF6A3FA0, 0xFF1A2E5A, 0xFF6D4C41, 0xFF1E1E1E,
    ).map { it.toInt() }

    fun byName(name: String): Provider? = all.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }

    fun byPackage(pkg: String?): Provider? =
        if (pkg.isNullOrBlank()) null else all.firstOrNull { pkg in it.packages }

    /**
     * Findet die Vorlage zu einer Karte – auch wenn sie anders heißt:
     * exakter Name → Paketname der verknüpften App → Vorlagenname als ganzes Wort im Kartennamen
     * (z. B. „Mein dm“ → dm, „Maxizoo / Fressnapf“ → Fressnapf Friends, „LIDL Plus Karte“ → Lidl Plus).
     */
    fun forCard(storeName: String, packageName: String?): Provider? {
        byName(storeName)?.let { return it }
        byPackage(packageName)?.let { return it }
        val words = " " + norm(storeName) + " "
        return all
            .flatMap { p -> p.storeNames.map { p to norm(it) } }
            .filter { (_, key) -> key.length >= 2 && words.contains(" $key ") }
            .maxByOrNull { (_, key) -> key.length } // längster Treffer gewinnt („Globus Baumarkt“ vor „Globus“)
            ?.first
    }

    /**
     * Vergleichsform: klein, ohne Akzente/Umlaute, Satzzeichen als Leerzeichen.
     * „E-Center“ → „e center“, „McDonald's“ → „mcdonalds“, „Zoo & Co.“ → „zoo & co“.
     */
    fun norm(input: String): String =
        java.text.Normalizer.normalize(input, java.text.Normalizer.Form.NFKD)
            .replace(Regex("\\p{M}"), "")
            .lowercase(java.util.Locale.ROOT)
            .replace("ß", "ss")
            .replace(Regex("[’'`´]"), "")
            .replace("…", " ")
            .replace(Regex("[^\\p{L}\\d&]+"), " ")
            .trim()

    /** Suchwort für die Original-App eines Geschäfts. */
    fun appKeyFor(storeName: String): String =
        byName(storeName)?.appHint ?: storeName.trim().substringBefore(' ').lowercase()

    /** Findet die installierte Original-App: erst über bekannte Paketnamen, dann über den App-Namen. */
    fun findInstalledPackage(context: android.content.Context, storeName: String, labels: List<Pair<String, String>>): String? {
        val pm = context.packageManager
        byName(storeName)?.packages?.firstOrNull { pm.getLaunchIntentForPackage(it) != null }?.let { return it }
        val matches = labels.filter { appMatches(storeName, it.second) }
        return matches.singleOrNull()?.first
    }

    /** Prüft, ob ein App-Name zum Geschäft passt (als ganzes Wort, Umlaute berücksichtigt). */
    fun appMatches(storeName: String, appLabel: String): Boolean {
        val key = appKeyFor(storeName)
        if (key.isBlank()) return false
        val regex = Regex("(?<![\\p{L}\\d])" + Regex.escape(key) + "(?![\\p{L}\\d])", RegexOption.IGNORE_CASE)
        return regex.containsMatchIn(appLabel)
    }
}
