#!/usr/bin/env python3
"""Prüft die Selbst-Aktualisierung: installiert eine ältere signierte Testversion und lässt sie sich selbst erneuern.
Danach wird die normale App frisch installiert und gestartet. Aufruf: updateprobe.py <alt.apk> <normal.apk> <zielordner>"""
import os, re, subprocess, sys, time, xml.etree.ElementTree as ET
ALT, NORMAL, ZIEL = sys.argv[1:4]; os.makedirs(ZIEL, exist_ok=True); bericht = []
def adb(*a): return subprocess.run(["adb", *a], capture_output=True, text=True, timeout=180)
def sh(c): return adb("shell", c).stdout
def log(s): print(s, flush=True); bericht.append(s)
def bild(n): open(f"{ZIEL}/{n}.png", "wb").write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
def texte():
    for _ in range(3):
        sh("uiautomator dump /sdcard/u.xml"); x = adb("exec-out", "cat", "/sdcard/u.xml").stdout
        try: return [(n.get("text") or n.get("content-desc") or "", [int(v) for v in re.findall(r"\d+", n.get("bounds"))]) for n in ET.fromstring(x[x.index("<?xml"):]).iter("node")]
        except Exception: time.sleep(1)
    return []
def tippe(*ts):
    for s, b in texte():
        if any(s.strip().lower() == t.lower() for t in ts): sh(f"input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}"); time.sleep(3); return True
    return False
def version(p): return " ".join(re.findall(r"version(?:Code|Name)=\S+", sh(f"dumpsys package {p}"))[:2])
def schirm(t, n): log(f"\n== {t}\n" + " | ".join(s for s, _ in texte() if s.strip())); bild(n)
T = "de.privat.kartenfach.test"; N = "de.privat.kartenfach"
sh("settings put global hide_error_dialogs 1"); time.sleep(40); tippe("Wait")
log("alt: " + adb("install", ALT).stdout.strip() + " " + version(T))
sh(f"appops set {T} REQUEST_INSTALL_PACKAGES allow")
sh(f"am start -W -n {T}/{N}.MainActivity"); time.sleep(10); schirm("Erster Start", "1-willkommen")
[s for s in ("Los geht’s", "Los geht's", "Loslegen", "Starten", "Weiter", "Start") if tippe(s)]
time.sleep(10); schirm("Update angeboten?", "2-angebot")
log("Tippe Aktualisieren: " + str(tippe("Aktualisieren"))); time.sleep(3); bild("3-laedt")
for i in range(20):
    time.sleep(5)
    if "1010" not in version(T): break
    if tippe("Update", "Aktualisieren", "Install"): log("Android-Rückfrage bestätigt"); bild("4-rueckfrage")
log("danach: " + version(T))
sh(f"am start -W -n {T}/{N}.MainActivity"); time.sleep(8); schirm("Nach dem Update", "5-neu")
log("\nnormal: " + adb("install", NORMAL).stdout.strip() + " " + version(N))
sh(f"am start -W -n {N}/{N}.MainActivity"); time.sleep(10); schirm("Normale App", "6-normal")
log("\nbeide installiert: " + sh("pm list packages | grep kartenfach").replace("\n", " "))
log("\n== Abstürze\n" + (adb("logcat", "-d", "-b", "crash").stdout.strip() or "keine"))
open(f"{ZIEL}/bericht.txt", "w").write("\n".join(bericht))
