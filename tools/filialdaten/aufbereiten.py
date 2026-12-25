#!/usr/bin/env python3
"""Bereitet die Filialdaten für BonusBuddy auf.   Daten (c) OpenStreetMap-Mitwirkende, ODbL.

Eingabe (stdin): GeoJSON-Zeilen von `osmium export -f geojsonseq`.
Ausgabe: <ziel>/filialen.bin (gzip, Format siehe schreibe()) und <ziel>/filialen.json (Stand, Anzahl, Prüfsumme).
"""
import collections, datetime, gzip, hashlib, json, math, os, re, struct, sys, unicodedata
from array import array

# Orte, die keine Geschäfte sind, für die es aber Karten gibt
ANDERE = {"restaurant", "fast_food", "cafe", "ice_cream", "fuel", "pharmacy", "cinema", "library", "car_wash", "car_rental",
          "fitness_centre", "water_park", "bowling_alley", "trampoline_park", "zoo", "theme_park", "aquarium", "railway"}
# Geschäftsarten ohne Kundenkarten – weglassen, damit die Datei klein bleibt
OHNE = {"vacant", "no", "car", "funeral_directors", "massage", "tattoo", "trade", "medical_supply", "estate_agent", "rental",
        "tool_hire", "storage_rental", "truck", "caravan", "boat", "gas", "energy", "car_parts", "outpost", "ticket", "bookmaker",
        "lottery", "pawnbroker", "money_lender", "locksmith", "security", "window_blind", "doors", "fireplace", "swimming_pool",
        "groundskeeping", "motorcycle", "pottery"}

sauber = lambda s: " ".join((s or "").replace("\n", " ").replace("\t", " ").split())

def norm(s):
    s = unicodedata.normalize("NFKD", s)
    s = "".join(c for c in s if not unicodedata.combining(c)).lower().replace("ß", "ss")
    s = re.sub(r"[’'`´]", "", s)
    return " ".join(re.sub(r"[^\w&]+|_", " ", s).split())

def art(t):
    if t.get("railway") in ("station", "halt"):
        if t.get("station") in ("subway", "light_rail", "tram", "monorail", "funicular", "miniature") or t.get("train") == "no" \
                or t.get("usage") == "tourism" or t.get("disused") == "yes": return ""
        return "railway"
    a = t.get("amenity")
    if a == "fuel": return "fuel"
    if t.get("shop"):
        s = t["shop"].split(";")[0].strip()
        return "" if s in OHNE else s
    for k in (a, t.get("leisure"), t.get("tourism")):
        if k in ANDERE: return k
    return ""

def mitte(geom):
    lo = [1e9, 1e9]; hi = [-1e9, -1e9]
    def lauf(c):
        if isinstance(c[0], (int, float)):
            for i in (0, 1): lo[i] = min(lo[i], c[i]); hi[i] = max(hi[i], c[i])
        else:
            for x in c: lauf(x)
    lauf(geom["coordinates"])
    lat, lon = (lo[1] + hi[1]) / 2, (lo[0] + hi[0]) / 2
    h = (hi[1] - lo[1]) * 111200 / 2; b = (hi[0] - lo[0]) * 111200 * math.cos(math.radians(lat)) / 2
    return lat, lon, int(min(250, min(h, b)))   # Abstand Mitte → Rand des Gebäudes in Metern

def lies(strom):
    for z in strom:
        z = z.strip("\x1e\r\n ")
        if not z: continue
        o = json.loads(z); t = o["properties"]; k = art(t)
        if not k: continue
        name = sauber(t.get("name")); marke = sauber(t.get("brand"))
        if not name and not marke:
            if k == "fuel": name = sauber(t.get("operator")) or "Tankstelle"
            elif k == "railway": name = "Bahnhof"
            else: continue
        yield (k, name or marke, marke, sauber(t.get("addr:street")), *mitte(o["geometry"]))

def ohne_dubletten(orte):
    """Punkt + Gebäude desselben Geschäfts (gleiche Art und Marke/Name im Umkreis von 70 m) zusammenfassen."""
    raster = {}; aus = []
    for o in sorted(orte, key=lambda o: (-o[6], not o[3])):   # Gebäude mit Adresse zuerst behalten
        s = (o[0], norm(o[2] or o[1])); z = (round(o[4] / 0.001), round(o[5] / 0.0015))
        doppelt = False
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                for p in raster.get((s, z[0] + dy, z[1] + dx), ()):
                    d = math.hypot((p[4] - o[4]) * 111200, (p[5] - o[5]) * 111200 * math.cos(math.radians(o[4])))
                    if d < 70 + p[6]: doppelt = True
        if doppelt: continue
        raster.setdefault((s, *z), []).append(o); aus.append(o)
    return aus

def ebenen(werte):
    """32-Bit-Zahlen byteweise getrennt ablegen – komprimiert deutlich besser."""
    b = struct.pack(">%di" % len(werte), *werte)
    return b"".join(b[i::4] for i in range(4))

def schreibe(orte, ziel, stand):
    orte.sort(key=lambda o: (round(o[4] * 1e5), round(o[5] * 1e5)))
    texte = {"": 0}; arten = {}; sorten = {}
    T = lambda s: texte.setdefault(s, len(texte))
    lat = []; lon = []; sorte = []; strasse = []; rand = bytearray(); vor = 0
    for k, name, marke, str_, la, lo, r in orte:
        a = arten.setdefault(k, len(arten))
        if a > 65535: raise SystemExit("zu viele Arten")
        sorte.append(sorten.setdefault((a, T(name), T(marke)), len(sorten)))
        strasse.append(T(str_)); i = round(la * 1e5); lat.append(i - vor); vor = i
        lon.append(round(lo * 1e5)); rand.append(r)
    st = "\n".join(texte).encode(); ar = "\n".join(arten).encode()
    roh = b"".join([
        b"BBF1", struct.pack(">iii", int(stand), len(texte), len(st)), st,
        struct.pack(">ii", len(arten), len(ar)), ar,
        struct.pack(">i", len(sorten)), ebenen([s[0] for s in sorten]), ebenen([s[1] for s in sorten]), ebenen([s[2] for s in sorten]),
        struct.pack(">i", len(orte)), ebenen(lat), ebenen(lon), ebenen(sorte), ebenen(strasse), bytes(rand)])
    os.makedirs(ziel, exist_ok=True)
    gz = gzip.compress(roh, 9, mtime=0)
    open(os.path.join(ziel, "filialen.bin"), "wb").write(gz)
    info = {"stand": int(stand), "orte": len(orte), "bytes": len(gz), "sha256": hashlib.sha256(gz).hexdigest()}
    json.dump(info, open(os.path.join(ziel, "filialen.json"), "w"))
    return info

if __name__ == "__main__":
    ziel = sys.argv[1]; stand = sys.argv[2] if len(sys.argv) > 2 else datetime.date.today().strftime("%Y%m%d")
    alle = list(lies(sys.stdin)); orte = ohne_dubletten(alle)
    print(len(alle), "gelesen,", len(orte), "ohne Dubletten,", schreibe(orte, ziel, stand))
    m = collections.Counter(norm(o[2] or o[1]) for o in orte)
    for k in ("lidl", "edeka", "takko fashion", "dm", "kaufland", "aldi nord", "rossmann", "fressnapf", "aral"):
        print(f"  {k}: {m[k]}")
        if m[k] < 200: raise SystemExit(f"Verdächtig wenige Filialen für {k} – breche ab, alte Daten bleiben.")
