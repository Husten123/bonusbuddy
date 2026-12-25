# BonusBuddy

> **Versionierung:** sichtbare Version `versionName` nach Semantic Versioning – `0.9.x` für Fehlerbehebungen, `0.10.0` für neue Funktionen, `1.0.0` wenn stabil. Der interne `versionCode` zählt bei jedem Build nur hoch (Android-Pflicht).


Alle Kundenkarten und Händler-Apps (PAYBACK, EDEKA, dm, Fressnapf …) an einem Ort – ohne Internet und ohne Konto.

## Neu in Version 0.13.0 – Filialerkennung komplett neu

- **Alle Filialen Deutschlands sind eingebaut** (rund 660.000 Orte aus OpenStreetMap, 8,5 MB). Kein Bundesland-Download und keine Online-Suche mehr. Ein GitHub-Job (`filialdaten.yml`, `tools/filialdaten/`) bereitet sie jeden Monat neu auf, die App holt sie sich im WLAN selbst.
- **Zuordnung mit Geschäftsart:** „Adler“ findet Mode und keine Adler-Apotheke, „Müller“ keine Bäckerei. Beide Netto-Ketten sind getrennt. Tankstellenkarten (Aral, Shell …) finden jetzt ihre Tankstellen, DB BahnBonus jeden Bahnhof, PAYBACK seine Partner.
- **Ortung:** zuerst Google-Ortungsdienst, sonst Android (GPS + Netzwerk). Läuft mit, solange die App offen ist. Nach-unten-ziehen misst wirklich neu.
- **Entfernung bis zur Hauswand** statt bis zur Gebäudemitte; die Ungenauigkeit der Ortung wird eingerechnet; Standardradius 300 m.
- **Startseite** zeigt bei jeder Karte die nächste Filiale und unter dem Suchfeld, wie genau der Standort ist. Fehlt etwas (Berechtigung, Standort aus), genügt ein Tipp.
- **Editor:** zeigt sofort, welche Filialen gefunden werden; mit „Name am Laden“ lässt sich das korrigieren.
- **Tests** mit echten Filialdaten (`FilialTest.kt`) laufen bei jedem Bau.

## Automatische Updates über GitHub (ab 0.12.0)

> Solange die beiden Secrets unten fehlen, legt GitHub nur eine unsignierte Rohfassung im Branch `bau` ab. Signiert wird dann von Hand, und die fertigen APKs samt `update.json` liegen im Branch `apk`. Die App schaut an beiden Stellen nach.

Der Code liegt in **github.com/Husten123/bonusbuddy**. GitHub baut die App selbst (`.github/workflows/build.yml`):

- **Jeder Push auf `main`** → neue **Testversion** („BonusBuddy Test“) unter dem Vorab-Release `test`.
- **Neue `versionName`** in `app/build.gradle.kts` (z. B. `0.12.0`), für die es noch kein Release `v0.12.0` gibt → zusätzlich neue **normale Version** als neuestes Release.

Die App fragt beim Start (höchstens alle 6 Stunden) `update.json` bzw. `update-test.json` ab und bietet das Update an. Manuell: Einstellungen → App-Update → „Jetzt nach Updates suchen“. Android fragt vor jeder Installation nach; beim ersten Mal muss „Apps aus dieser Quelle installieren“ erlaubt werden.

**Signatur:** Damit sich Updates über die alte Version installieren lassen, braucht jede Version denselben Schlüssel. Er liegt **nicht** im (öffentlichen) Repo, sondern als zwei Secrets unter *Settings → Secrets and variables → Actions*:

- `BB_KEYSTORE_BASE64` – der Schlüssel `bonusbuddy.jks` als Base64-Text
- `BB_STORE_PASSWORD` – das Passwort dazu

Für lokale Builds in Android Studio: `bonusbuddy.jks` nach `signing/` legen und `bbStorePassword=…` in `~/.gradle/gradle.properties` eintragen. Ältere Versionen mit anderem Schlüssel müssen einmalig deinstalliert werden (vorher Sicherung exportieren).

## Neu in Version 0.12.0

- Selbst-Update über GitHub (siehe oben), Einstellungen → „App-Update“.
- Fester Signaturschlüssel für alle Builds.

## Neu in Version 0.11.1 – Fehlerbehebung

- **Nach-unten-ziehen hing:** Das Lade-Symbol blieb stehen, wenn der Standort sehr schnell da war oder gerade schon ermittelt wurde (z. B. direkt nach dem Öffnen der App). Jetzt verschwindet es garantiert wieder.
- Die Online-Filialsuche läuft getrennt im Hintergrund weiter und blockiert das Neuladen nicht mehr. Ihr Ergebnis steht wie bisher unter dem Suchfeld.

## Neu in Version 0.11.0

- **Filial-Check** (Einstellungen → Standort → „Filial-Check“): zeigt für jede Karte, wonach gesucht wird (z. B. „Lidl Plus“ → Filialen „Lidl“), wie viele Filialen offline bekannt sind, wie weit die nächste entfernt ist und ob die Original-App verknüpft/installiert ist. Mit Knöpfen „App verknüpfen“, „App installieren“ und „Karte bearbeiten“.
- **Bessere Filialzuordnung:** Jede Vorlage kennt jetzt die echten Filialnamen aus OpenStreetMap (EDEKA ↔ „E center“, Fressnapf ↔ „Maxi Zoo“, Takko ↔ „Takko Fashion“, ALDI ↔ „Aldi Nord/Süd“ …). Klappt auch, wenn die Karte anders heißt („LIDL Plus Karte“, App-Verknüpfung „Mein dm“, „Maxizoo / Fressnapf“) – über Namen oder Paketnamen der App. Kurze Marken wie „dm“ werden nur exakt zugeordnet, Ausschlüsse verhindern Fehltreffer (Globus ≠ Globus Baumarkt).
- **Kartenvorlagen:** 175 Vorlagen statt 130, neu u. a. Getränkemärkte, NP-Markt, nah & gut, Action, ORLEN, Sport 2000 sowie allgemeine Vorlagen (Bibliotheksausweis, Fitnessstudio, Mitgliedsausweis, Stempelkarte …). Die Suche findet auch Filialnamen („Maxi Zoo“ → Fressnapf).
- **Import aus anderen Apps** (Einstellungen → „Karten übertragen & importieren“): Catima-Export (.zip/.csv ohne Passwort) oder eigene Liste als CSV/Text „Geschäft;Nummer;Format“. Doppelte Karten werden übersprungen.
- **Übertragung per QR-Code:** Karten auswählen → BonusBuddy zeigt nacheinander QR-Codes → das andere Handy scannt sie unter „Per QR-Code empfangen“. Ohne Konto, ohne Internet. Logos werden nicht übertragen (kommen automatisch aus der installierten App).
- **Testversion „BonusBuddy Test“:** eigene App-ID `de.privat.kartenfach.test`, eigener Name, oranges Symbol mit „TEST“, eigene Daten – lässt sich neben der normalen App installieren, ohne sie zu überschreiben. In Android Studio: *Build Variants* → `probeDebug` (Test) oder `normalDebug` (normal).
- **Fehler behoben:** In 0.10.0 hätte der Bundesland-Download nicht kompiliert (Namenskonflikt `region`). Behoben.

## Neu in Version 0.10.0

- **Offline-Download pro Bundesland:** „Umkreis 2,5 km (Test)“ und „Umkreis 25 km“ entfernt. Stattdessen alle 16 Bundesländer einzeln ladbar – über ein **Dropdown mit Suche**.
- **Standort-Empfehlung:** BonusBuddy erkennt dein Bundesland und markiert es mit ★ als „Empfohlen“.
- **5-Stunden-Hinweis:** klarer Hinweis, dass ein ganzes Bundesland lange dauern kann (am besten im WLAN + am Ladegerät).
- **Bahnhöfe & Tankstellen:** werden mit heruntergeladen. Pro Karte einstellbar (Editor → „Standortvorschlag“): „Markenname“, „Bahnhöfe“ oder „Tankstellen“. So steht z. B. DB BahnBonus oben, wenn du am Bahnhof bist.
- **Pull-to-refresh:** auf der Startseite nach unten ziehen aktualisiert den Standort (und damit „In der Nähe“/„Empfohlen“).

## Neu in Version 4.3 – Filialsuche repariert

- **Fehler behoben:** Bei abgebrochenen/zeitüberschrittenen Overpass-Abfragen (HTTP 200 + leere Liste + „remark“) wurde fälschlich „0 Geschäfte“ angenommen. Wird jetzt als Server-Abbruch erkannt und gemeldet.
- **Download lädt jetzt ALLE Geschäfte** im Gebiet (nicht nur die Kartenmarken) → mehr offline, und auch neue Karten sind abgedeckt.
- **Kleinere Kacheln (~22 km)** und längere Lesezeit (70 s), damit der Server jede Abfrage schafft.
- **Test-Knopf „Umkreis 2,5 km“** neben 25 km und Sachsen-Anhalt.
- **Diagnose-Meldung:** zeigt gefundene Geschäfte gesamt, passende zu deinen Karten und abgelehnte Kacheln.

## Neu in Version 4.2 – Filialsuche & schnelleres Hinzufügen

- **Offline-Filialdaten herunterladen** (Einstellungen → Offline-Filialdaten): „Umkreis 25 km“ oder „Sachsen-Anhalt“. Danach funktioniert „In der Nähe“ ohne Internet und unabhängig vom Online-Server. Mit Fortschrittsbalken; lädt kachelweise und serverschonend.
- **Online-Suche robuster:** fünf Overpass-Server statt zwei, je zwei Versuche, und eine gezielte Abfrage nur nach den Marken deiner Karten (viel leichter → seltener HTTP 502). Das behebt u. a. das „Takko wird nicht gefunden“.
- **Schnelleres Hinzufügen:** Installierte Apps werden nicht mehr automatisch beim Öffnen durchsucht (das hat blockiert). Stattdessen ein Knopf „Installierte Apps anzeigen“ mit Ladebalken, und das Ergebnis wird für die Sitzung gemerkt.

## Neu in Version 4.1

- **Dein geliefertes Bild ist jetzt das App-Symbol** (randlos, in allen Bildschirmdichten als adaptives Icon und als Legacy-Symbol für Android < 8). Einfarbige Variante für „Designte Symbole“ bleibt erhalten.
- Willkommensbildschirm zeigt das neue Symbol.

## Neu in Version 4.0 – neues Erscheinungsbild

- **Neues App-Symbol** nach deiner Vorlage: zwinkernde Kundenkarte mit Stern und gelbem Orbit, auf einem neuen lila Verlaufs-Hintergrund (eigener adaptiver Icon-Hintergrund, plus einfarbige Variante für Android 13+)
- **Komplett neue Farben:** tiefes Lila mit Gelb/Amber als Akzent, in Hell und Dunkel, passend zum Symbol
- Anleitung **ANLEITUNG-Zeitcode.md** im Projekt: wie man einen dynamischen Code (Zeitcode/TOTP) in der App einrichtet

## Neu in Version 3.2 – aktuelle („dynamische“) Codes

- **Zeitcode (TOTP):** Neue Kartenart. BonusBuddy berechnet den Code laufend neu (RFC 6238, gegen die offiziellen Testvektoren geprüft), sodass er an der Kasse immer aktuell ist – mit Countdown bis zum nächsten Wechsel. Nur für den Fall, dass dir der Startwert (Seed) selbst gehört; scanne dazu den „Authenticator einrichten“-QR oder füge den otpauth-Link/Base32-Seed ein.
- BonusBuddy liest **keine** Geheimnisse aus fremden Apps aus und baut keinen Händler-Algorithmus nach. Für echte dynamische Zahl-/Einlösecodes bleibt der Button „Original-App öffnen“ der richtige Weg.

## Neu in Version 3.1 – Filialsuche wie in HuCard 1.0.5

- Standort wird aktiv frisch angefordert (Netzwerk-Standort bevorzugt, 15 s, auch Android 10 und älter)
- Online-Suche mit Suchradius + 150 m, findet Geschäfte auch über die Marke (z. B. „Tiermarkt“ → Fressnapf)
- Hauptserver overpass-api.de, bei HTTP 502 automatisch Ersatzserver
- Eingebaute Offline-Filialdaten für Wittenberg (E-Center, dm, Fressnapf, RENO) + Aktualisierung für 4,5 km Umkreis
- Gefundene Filialen bleiben gespeichert; genaue Fehlermeldung (z. B. „HTTP 429“) auf der Startseite
- Radius 50–1000 m, Standard 200 m

## Neu in Version 3 (Funktionen aus HuCard übernommen)

- **Kartenarten**: statisch, dynamisch (Antippen öffnet die Original-App) und befristet mit „Gültig bis“, abgelaufene Codes werden markiert
- **Mehrere Codes im Screenshot**: Auswahl, welcher gespeichert wird. Lässt sich ein Code nicht neu erzeugen, wird der Bildausschnitt gespeichert
- **Bild teilen**: Screenshot in der Galerie → Teilen → BonusBuddy
- **Ansichten**: Liste, Kacheln, Kartenstapel (oben rechts umschalten)
- **Startseitenbereiche**: Empfohlene Karte, In der Nähe, Favoriten, Alle – sortierbar, ein-/ausblendbar, zuklappbar
- **Sortierung**: Intelligent, Häufigkeit, Zuletzt verwendet, Name, Manuell (eigener Sortierbildschirm)
- **Archiv** statt Löschen
- **Darstellung**: System, Hell, Dunkel
- **Kassenfokus**: volle Helligkeit beim Vorzeigen (abschaltbar)
- **Standort**: Filialstandorte pro Karte (aktueller Standort oder Koordinaten), Erkennungsradius, optionale OpenStreetMap-Filialsuche
- **Verschlüsselte Sicherung** (AES-256-GCM, Passwort mit mindestens 10 Zeichen) inkl. Logos und Filialen
- **Widget** mit bis zu vier Favoriten
- **Verknüpfung auf dem Startbildschirm** für einzelne Karten
- **Original-App installieren**: Play-Store-Link, wenn die bekannte App fehlt
- **Willkommensbildschirm, Datenschutz, Lizenzen**
- Bekannte Paketnamen der Original-Apps aus dem HuCard-Katalog für eine sichere automatische Zuordnung

Nicht übernommen: der HuCard-Selbst-Updater, weil er an den Update-Server und das Paket von HuCard gebunden ist.

## Version 2

- Neues App-Symbol, kompaktes Design, Logos aus installierten Apps, Farben aus dem Logo, reine App-Verknüpfungen, aufspringende Code-Ansicht

## Was die erste Version kann

| Funktion | So funktioniert's |
|---|---|
| Kamera-Scan | Code in den Rahmen halten, er wird automatisch erkannt (ML Kit, offline) |
| Screenshot-Import | Screenshot der Karte aus der Galerie wählen. Bei mehreren Codes wird der größte genommen |
| Nummer eintippen | Format wird geraten (13 Ziffern → EAN-13, sonst Code 128), lässt sich ändern |
| Barcode-Anzeige | Wird aus Nummer + Format neu erzeugt (ZXing), also immer scharf |
| Helligkeit | Beim Öffnen einer Karte geht das Display auf volle Helligkeit und bleibt an |
| Favoriten | Stern → ganz oben. Danach folgen die am häufigsten benutzten Karten |
| Original-App | Wird bei bekannten Geschäften automatisch verknüpft, sonst selbst auswählen |
| Mehrere Karten pro Geschäft | Feld „Für wen?“, z. B. „Anna“ |
| Offline | Alles bleibt lokal auf dem Handy, die App hat keine Internet-Berechtigung |
| Über 120 Geschäfte | Vorausgefüllt, dazu eigene Geschäfte und reine App-Verknüpfungen |

## Gut zu wissen

- **Schwarzer Screenshot?** Dann sperrt die Händler-App Screenshots. Nimm stattdessen die Kamera
  (Code auf einem zweiten Handy abfotografieren) oder tippe die Nummer ab.
- **Code wird an der Kasse nicht akzeptiert?** Manche Apps zeigen wechselnde Codes oder verknüpfen
  sie mit aktivierten Coupons. Dafür gibt es den Button „Original-App öffnen“.
- Die Markenfarben sind nur ungefähr. Du kannst sie pro Karte ändern.

## Projektaufbau

```
app/src/main/java/de/privat/kartenfach/
├── MainActivity.kt
├── barcode/
│   ├── CodeFormat.kt        Formate (EAN-13, QR, …) + Zuordnung ML Kit ↔ ZXing
│   ├── BarcodeRenderer.kt   Barcode-Bild erzeugen
│   └── ImageScanner.kt      Code aus Screenshot lesen
├── data/
│   ├── Card.kt, CardDao.kt, AppDatabase.kt   lokale Room-Datenbank
│   ├── CardViewModel.kt
│   ├── Logos.kt             Logos laden + Farbe aus Logo berechnen
│   └── Providers.kt         Liste der Geschäfte
└── ui/
    ├── CardListScreen.kt    Übersicht
    ├── ProviderPickerScreen.kt
    ├── EditCardScreen.kt    Hinzufügen / Bearbeiten
    ├── ScannerScreen.kt     Kamera
    ├── HomeScreen.kt        Startseite (Liste, Kacheln, Kartenstapel)
    ├── CodeSheet.kt         Code groß zeigen (Kasse)
    ├── SettingsScreen.kt    Einstellungen, Sicherung, Standort
    ├── ArchiveAndSortScreens.kt  Archiv, Sortieren, Willkommen
    ├── AppPickerDialog.kt   Original-App auswählen
    └── Components.kt
```

## Mögliche nächste Schritte

- Sortieren per Ziehen (statt Pfeilen)
- Eigener Update-Mechanismus (z. B. über GitHub-Releases)
