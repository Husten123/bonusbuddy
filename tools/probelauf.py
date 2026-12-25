#!/usr/bin/env python3
"""Probelauf auf einem Android-Emulator: stellt das „Handy“ per GPS vor echte Läden in Wittenberg
und macht Bildschirmfotos. Aufruf: probelauf.py <apk> <zielordner>"""
import os, re, subprocess, sys, time, xml.etree.ElementTree as ET
APK, ZIEL = sys.argv[1], sys.argv[2]
PAKET = "de.privat.kartenfach.test"; START = PAKET + "/de.privat.kartenfach.MainActivity"; DATEN = f"/data/data/{PAKET}"
os.makedirs(ZIEL, exist_ok=True); bericht = []
def adb(*a, **k): return subprocess.run(["adb", *a], capture_output=True, text=True, timeout=k.get("t", 90)).stdout
def sh(c): return adb("shell", c)
def ort(lat, lon):
    for _ in range(3): adb("emu", "geo", "fix", str(lon), str(lat)); time.sleep(1)
def bild(n):
    with open(f"{ZIEL}/{n}.png", "wb") as f: f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
def texte():
    for _ in range(3):
        sh("uiautomator dump /sdcard/u.xml"); x = adb("exec-out", "cat", "/sdcard/u.xml")
        try: return [(n.get("text") or n.get("content-desc") or "", [int(v) for v in re.findall(r"\d+", n.get("bounds"))]) for n in ET.fromstring(x[x.index("<?xml"):]).iter("node")]
        except Exception: time.sleep(1)
    return []
def tippe(t):
    for s, b in texte():
        if t in s: sh(f"input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}"); time.sleep(2); return True
    log(f"!! „{t}“ nicht gefunden"); return False
def log(s): print(s, flush=True); bericht.append(s)
def zeige(titel, n):
    if any("responding" in s for s, _ in texte()): tippe("Wait"); time.sleep(4)
    log(f"\n== {titel}"); log(" | ".join(s for s, _ in texte() if s.strip())); bild(n)

adb("root"); time.sleep(4); adb("wait-for-device")
print(subprocess.run(["adb", "install", "-r", APK], capture_output=True, text=True).stdout)
sh("settings put secure location_mode 3"); sh("settings put global hide_error_dialogs 1"); sh("settings put system screen_off_timeout 1800000")
time.sleep(45)  # dem frisch gestarteten Emulator Zeit geben
sh("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
for _ in range(3):
    if not any("responding" in s for s, _b in texte()): break
    tippe("Wait"); time.sleep(8)
sh(f"am start -W -n {START}"); time.sleep(12); bild("0-start"); sh(f"am force-stop {PAKET}")
KARTEN = [("Lidl Plus", "0xFF0050AA"), ("Takko Fashion", "0xFF6B2D5C"), ("Kaufland", "0xFFE10915"), ("PAYBACK", "0xFF0046AA"), ("Mein dm", "0xFF002878"),
          ("DB BahnBonus", "0xFFEC0016"), ("Aral", "0xFF0063AF"), ("Fitnessstudio", "0xFF1E1E1E")]
sql = "".join(f"INSERT INTO cards(storeName,label,number,format,color,favorite,useCount,lastUsed,createdAt,position) VALUES('{n}','','12345678','CODE_128',{int(f,16)-(1<<32)},0,0,0,0,{i});" for i, (n, f) in enumerate(KARTEN))
log(sh(f"sqlite3 {DATEN}/databases/kartenfach.db \"{sql}\" 2>&1; sqlite3 {DATEN}/databases/kartenfach.db 'select count(*) from cards'"))
eigner = sh(f"stat -c %u {DATEN}").strip()
sh(f"mkdir -p {DATEN}/shared_prefs; echo '<map><boolean name=\"welcomeDone\" value=\"true\"/></map>' > {DATEN}/shared_prefs/settings.xml; chown -R {eigner}:{eigner} {DATEN}/shared_prefs {DATEN}/databases; restorecon -R {DATEN}")
adb("logcat", "-c")
ort(51.8713, 12.6480)
sh(f"am start -W -n {START}"); time.sleep(8); zeige("Standort noch aus", "1-aus")
tippe("Tippe hier"); time.sleep(2); bild("2-frage")
if not (tippe("While using the app") or tippe("Only this time")): sh(f"pm grant {PAKET} android.permission.ACCESS_FINE_LOCATION")
time.sleep(10); zeige("Markt Wittenberg", "3-markt")
def stelle(titel, n, la, lo, warte=16): ort(la, lo); time.sleep(warte); zeige(titel, n)
for a in sys.argv[3:]:
    titel, n, la, lo = a.split(";"); stelle(titel, n, float(la), float(lo))
sh("input swipe 500 900 500 1700 250"); time.sleep(0.5); bild("7-ziehen"); time.sleep(8); zeige("nach dem Ziehen", "8-nach-ziehen")
sh("input swipe 500 1500 500 500 300"); time.sleep(1); bild("8b-gescrollt"); sh("input swipe 500 700 500 1500 100"); time.sleep(2)
tippe("Einstellungen"); sh("input swipe 500 1700 500 500 400"); time.sleep(1); zeige("Einstellungen", "9-einstellungen")
if not tippe("Filial-Check"): sh("input swipe 500 1700 500 900 400"); tippe("Filial-Check")
time.sleep(5); zeige("Filial-Check", "10-check"); sh("input swipe 500 1800 500 500 400"); time.sleep(1); bild("11-check-unten")
tippe("Takko Fashion"); time.sleep(3); sh("input swipe 500 1800 500 300 300"); time.sleep(1); sh("input swipe 500 1800 500 300 300"); time.sleep(2); zeige("Karte bearbeiten", "12-bearbeiten")
absturz = adb("logcat", "-d", "-b", "crash"); log("\n== Abstürze\n" + (absturz.strip() or "keine"))
open(f"{ZIEL}/bericht.txt", "w").write("\n".join(bericht))
