#!/usr/bin/env python3
"""Liest die gefilterten OpenStreetMap-Objekte (GeoJSON-Zeilen von `osmium export`) und schreibt
eine Tabelle: Typ, Name, Marke, Straße, Ort, Breite, Länge.   Daten (c) OpenStreetMap-Mitwirkende, ODbL."""
import json, sys, gzip

def bbox_center(geom):
    lo = [1e9, 1e9]; hi = [-1e9, -1e9]
    def walk(c):
        if isinstance(c[0], (int, float)):
            for i in (0, 1):
                lo[i] = min(lo[i], c[i]); hi[i] = max(hi[i], c[i])
        else:
            for x in c: walk(x)
    walk(geom["coordinates"])
    return (lo[1] + hi[1]) / 2, (lo[0] + hi[0]) / 2

def kind(t):
    if t.get("railway") in ("station", "halt"): return "railway"
    a = t.get("amenity")
    if a == "fuel": return "fuel"
    if t.get("shop"): return "shop=" + t["shop"].split(";")[0].strip()
    if a: return a
    if t.get("leisure"): return t["leisure"]
    if t.get("tourism"): return t["tourism"]
    return ""

clean = lambda s: " ".join((s or "").replace("\t", " ").split())
seen = 0; out = 0
with gzip.open(sys.argv[1], "wt", encoding="utf-8", compresslevel=9) as f:
    for line in sys.stdin:
        line = line.strip("\x1e\r\n ")
        if not line: continue
        seen += 1
        o = json.loads(line); t = o["properties"]
        k = kind(t)
        if not k or k in ("shop=vacant", "shop=no"): continue
        if k == "railway" and (t.get("station") in ("subway", "miniature", "funicular") or t.get("usage") == "tourism"): continue
        name = clean(t.get("name")); brand = clean(t.get("brand"))
        if not name and not brand: name = clean(t.get("operator")) if k in ("fuel",) else ""
        if not name and not brand and k not in ("fuel", "railway"): continue
        lat, lon = bbox_center(o["geometry"])
        f.write("\t".join([k, name, brand, clean(t.get("addr:street")), clean(t.get("addr:city")), f"{lat:.5f}", f"{lon:.5f}"]) + "\n"); out += 1
print("gelesen", seen, "geschrieben", out)
