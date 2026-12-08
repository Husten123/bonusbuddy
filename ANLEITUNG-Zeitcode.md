# Dynamischen Code (Zeitcode) in BonusBuddy einbauen

Ein „dynamischer“ Code ändert sich laufend. BonusBuddy kann so einen Code **selbst aktuell halten** – aber nur, wenn **dir der Startwert (Seed) gehört**. Das ist der Fall, wenn ein Programm dir einen QR zum „Authenticator einrichten“ oder einen Seed-Schlüssel gibt (wie bei Zwei-Faktor-Apps). Dann rechnet BonusBuddy den Code wie eine 2FA-App live aus.

> Für echte Händler-Zahlcodes (z. B. der wechselnde Code in der PAYBACK-App) gibt es keinen Seed für dich. Dafür bleibt der Knopf **„App öffnen“** der richtige Weg.

## Weg A – Einrichtungs-QR scannen (am einfachsten)

1. In BonusBuddy unten auf **+** tippen → **Geschäft wählen** (oder „Eigenes Geschäft“).
2. Oben **„Kamera“** antippen.
3. Den **„Authenticator einrichten“-QR** deines Programms scannen.
4. BonusBuddy erkennt ihn automatisch als **Zeitcode** und schaltet die Kartenart um.
5. **Speichern**. Fertig.

## Weg B – Seed oder Link von Hand eingeben

1. Karte hinzufügen, Kartenart **„Mit Barcode / QR“** lassen.
2. Unter **Gültigkeit** auf **„Zeitcode“** tippen.
3. In das Feld **„otpauth-Link oder Seed“** entweder einfügen:
   - den kompletten Link, z. B. `otpauth://totp/Mein Konto?secret=JBSWY3DPEHPK3PXP&digits=6&period=30`
   - oder nur den Base32-Seed, z. B. `JBSWY3DPEHPK3PXP`
4. BonusBuddy zeigt sofort „Gültiger Startwert erkannt“ und den aktuellen Code.
5. Codeformat wählen (meist **QR-Code**, manche Kassen wollen **Code 128**).
6. **Speichern**.

## So sieht es an der Kasse aus

- Karte antippen → der Code springt groß heraus.
- Oben steht **„Zeitcode – wird live berechnet. Neuer Code in … s“** mit Countdown.
- Der Code wird automatisch neu berechnet, ist also immer gültig.

## Unterstützte Einstellungen

| Parameter | Standard | Hinweis |
|---|---|---|
| Verfahren | TOTP (RFC 6238) | gegen die offiziellen Testvektoren geprüft |
| Hash | SHA1 | auch SHA256 / SHA512, falls im Link angegeben |
| Stellen | 6 | 4–10 über `digits=` im Link |
| Intervall | 30 s | über `period=` im Link |

## Was BonusBuddy bewusst NICHT macht

- Es liest **keine** Geheimnisse aus fremden Apps aus.
- Es hebelt **keinen** Screenshot-Schutz (`FLAG_SECURE`) aus.
- Es baut **keinen** Händler-Algorithmus nach.

Das wäre eine Umgehung fremder Schutzmaßnahmen, rechtlich heikel und an der Kasse unzuverlässig. Der Zeitcode oben ist der saubere Ersatz, wenn der Seed dir selbst gehört.
