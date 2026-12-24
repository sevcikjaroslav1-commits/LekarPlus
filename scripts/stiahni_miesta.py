#!/usr/bin/env python3
"""Vyberie všetky lekárne a nemocnice na Slovensku z OpenStreetMap (denný výpis Geofabrik),
doplní ich o Overture Maps a uloží ich do app/src/main/assets/miesta.json. Ručné opravy sú v data/opravy.json.
Potrebuje osmium (apt install osmium-tool) a overturemaps (pip install overturemaps).
Údaje © prispievatelia OpenStreetMap, licencia ODbL; Overture Maps Foundation, CDLA-Permissive-2.0 / Apache-2.0."""
import datetime, json, math, pathlib, re, shutil, subprocess, tempfile, unicodedata

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "app/src/main/assets/miesta.json"
FIX = ROOT / "data/opravy.json"
PBF = ["https://download.geofabrik.de/europe/slovakia-latest.osm.pbf",
       "https://download.openstreetmap.fr/extracts/europe/slovakia-latest.osm.pbf",
       "https://download.openstreetmap.fr/extracts/europe/slovakia.osm.pbf"]
KRAJE = {"SK-BL": "BA", "SK-TA": "TT", "SK-TC": "TN", "SK-NI": "NR",
         "SK-ZI": "ZA", "SK-BC": "BB", "SK-PV": "PO", "SK-KI": "KE"}


def load():
    """Vráti (lekárne a nemocnice, sídla, hranice krajov)."""
    with tempfile.TemporaryDirectory() as tmp:
        t = pathlib.Path(tmp)
        # GitHub Actions si výpis odkladá do ~/osm, aby sa 330 MB nesťahovalo pri každom zostavení
        pbf = pathlib.Path.home() / "osm" / "sk.pbf"
        pbf.parent.mkdir(exist_ok=True)
        for url in PBF * 2 if not pbf.exists() else []:
            print("Sťahujem", url, flush=True)
            r = subprocess.run(["curl", "-fsSL4", "--connect-timeout", "20", "--max-time", "420", "--speed-limit", "400000", "--speed-time", "30",
                                "-A", "LekarPlus-app/1.0 (VESPAL s. r. o.)", "-o", str(t / "sk.pbf"), url])
            if r.returncode == 0:
                shutil.move(t / "sk.pbf", pbf)
                break
        if not pbf.exists():
            raise SystemExit("Výpis Slovenska sa nepodarilo stiahnuť.")
        print("Výpis:", pbf.stat().st_size >> 20, "MB", flush=True)

        def export(name, *filters):
            subprocess.run(["osmium", "tags-filter", "-O", "-o", t / f"{name}.pbf", pbf, *filters], check=True)
            subprocess.run(["osmium", "export", "-O", "-u", "type_id", "-f", "geojsonseq", "-x", "print_record_separator=false",
                            "-o", t / f"{name}.seq", t / f"{name}.pbf"], check=True)
            return [json.loads(x) for x in (t / f"{name}.seq").read_text("utf-8").splitlines() if x.strip()]

        feats = export("body", "nwr/amenity=pharmacy,hospital", "nwr/healthcare=pharmacy,hospital", "n/place=city,town,village")
        borders = export("kraje", "r/ISO3166-2=" + ",".join(KRAJE))
    found, places = {}, []
    for f in feats:
        g, p = f["geometry"], f["properties"]
        pts = list(points(g["coordinates"]))
        lon = (min(x for x, _ in pts) + max(x for x, _ in pts)) / 2
        lat = (min(y for _, y in pts) + max(y for _, y in pts)) / 2
        kind = "l" if "pharmacy" in (p.get("amenity"), p.get("healthcare")) else "h" if "hospital" in (p.get("amenity"), p.get("healthcare")) else None
        if kind:
            p["_t"] = kind
            k, n = f["id"][0], int(f["id"][1:])
            typ, n = (("way", n // 2) if n % 2 == 0 else ("relation", n // 2)) if k == "a" else ({"n": "node", "w": "way", "r": "relation"}[k], n)
            found[typ, n] = {"type": typ, "id": n, "lat": lat, "lon": lon, "tags": p}
        elif p.get("place") and p.get("name") and g["type"] == "Point":
            places.append((p["name"], lat, lon, p["place"]))
    regions = {}
    for f in borders:
        k = KRAJE.get(f["properties"].get("ISO3166-2"))
        g = f["geometry"]
        if k and g["type"] in ("Polygon", "MultiPolygon"):
            regions.setdefault(k, []).extend([g["coordinates"]] if g["type"] == "Polygon" else g["coordinates"])
    if len(regions) != 8:
        raise SystemExit(f"Chýbajú hranice krajov, našli sa len: {sorted(regions)}")
    return list(found.values()), places, regions


def fold(t):
    return "".join(c for c in unicodedata.normalize("NFD", t.lower()) if not unicodedata.combining(c))


# slová, ktoré neodlišujú jedno miesto od druhého
COMMON = set("""lekaren lekarne pharmacy apotheke apoteka nemocnica nemocnice hospital fakultna univerzitna vseobecna
poliklinika centrum center pre s r o sro spol a v na pri the dr ph phd mudr pharmdr sukromna statna""".split())
NOT_PLACE = re.compile(r"veterin|zverolek|vydajna zdrav|zdravotnick(e|ych) pomoc|ortopedick|optik|distrib|velkoobchod|sklad|e-?shop|laborat|"
                       r"\bskola|fakulta|kancelar|pobocka zp|poistov|dovera|union|parkovisk|kaviaren|bufet|kvetinar|kozmetik|masaz|\(bus\)|zastavk|autobus|hotel")


def words(v):
    return {w for w in re.findall(r"[a-z0-9]+", fold(v["n"])) if len(w) > 2} - COMMON - set(re.findall(r"[a-z0-9]+", fold(v["c"])))


def host(u):
    u = re.sub(r"^https?://(www\.)?", "", u.lower()).rstrip("/")
    return u if "facebook" in u or "instagram" in u else u.split("/")[0]


def same(a, b):
    if a.get("t") != b.get("t"):
        return False
    d = km(a["la"], a["lo"], b["la"], b["lo"])
    if d < 0.04:
        return True
    if a["p"] and a["p"] == b["p"] and d < 3:
        return True
    if a["w"] and b["w"] and host(a["w"]) == host(b["w"]) and d < 1.5:
        return True
    x, y = words(a), words(b)
    if x & y:
        return d < 0.6
    return d < 0.12 and (not x or not y)


def overture(regions, places):
    """Lekárne a nemocnice z Overture Maps (firmy z Facebooku, Foursquare a pod.)."""
    with tempfile.TemporaryDirectory() as tmp:
        f = pathlib.Path(tmp) / "p.seq"
        subprocess.run(["overturemaps", "download", "--bbox=16.8,47.7,22.6,49.65", "-f", "geojsonseq", "--type=place", "-o", str(f)], check=True)
        feats = []
        for line in open(f, encoding="utf-8"):
            low = line.lower()
            if "pharmac" in low or "hospital" in low or "lekar" in low or "nemocnic" in low:
                feats.append(json.loads(line.strip("\x1e\n ")))
    names = {fold(p[0]): p[0] for p in places}
    out, skipped = [], []
    for e in feats:
        p = e["properties"]
        lon, lat = e["geometry"]["coordinates"][:2]
        name = ((p.get("names") or {}).get("primary") or "").strip()
        if re.search("[ĂÄĹ][^a-z ]", name):  # pokazená diakritika (UTF-8 čítané ako cp1250)
            try:
                name = name.encode("cp1250").decode("utf-8")
            except UnicodeError:
                pass
        name = re.sub(r"\s+", " ", name)
        n = fold(name)
        tax = ((p.get("taxonomy") or {}).get("hierarchy") or []) + [((p.get("categories") or {}).get("primary") or "")]
        if "pharmacy" in tax or re.search(r"^lekaren|\blekaren\b", n):
            kind = "l"
        elif "hospital" in tax or re.search(r"\bnemocnic", n):
            kind = "h"
        else:
            continue
        kraj = region(lon, lat, regions)
        if not kraj or p.get("operating_status") == "permanently_closed":
            continue
        web = ((p.get("websites") or []) + (p.get("socials") or []) + [""])[0]
        tel = phone({"phone": (p.get("phones") or [""])[0]})
        conf = p.get("confidence") or 0
        named = re.search(r"lekar|pharm|apotek|nemocnic|hospital|klinik|dr\.? ?max|benu|schneider|plus lekaren", n)
        if NOT_PLACE.search(n) or conf < 0.35 or not named or (kind == "h" and not re.search(r"nemocnic|hospital", n)):
            skipped.append(f"{name} ({conf:.2f})")
            continue
        a = (p.get("addresses") or [{}])[0]
        city = names.get(fold(a.get("locality") or "")) or min(places, key=lambda q: km(lat, lon, q[1], q[2]))[0]
        street = (a.get("freeform") or "").split(",")[0].strip()
        if street.isupper():
            street = street.title()
        v = {"id": "o" + e["id"].replace("-", "")[:14], "n": name, "la": round(lat, 6), "lo": round(lon, 6), "c": city,
             "a": "" if fold(street) == fold(city) else street, "k": kraj, "p": tel, "w": web, "h": "", "t": kind, "_": conf}
        if conf < 0.55:
            v["u"] = 1  # neisté: apka poradí overiť si ju telefonicky
        out.append(v)
    print(f"Overture: {len(out)} miest, vynechané {len(skipped)}")
    return sorted(out, key=lambda v: -v.pop("_"))


def points(c):
    if isinstance(c[0], (int, float)):
        yield c[0], c[1]
    else:
        for x in c:
            yield from points(x)


def inside(lon, lat, ring):
    r = False
    for (x1, y1, *_), (x2, y2, *_) in zip(ring, ring[1:]):
        if (y1 > lat) != (y2 > lat) and lon < (x2 - x1) * (lat - y1) / (y2 - y1) + x1:
            r = not r
    return r


def region(lon, lat, regions):
    for k, polys in regions.items():
        if any(inside(lon, lat, p[0]) and not any(inside(lon, lat, h) for h in p[1:]) for p in polys):
            return k
    return None


def km(a, b, c, d):
    p = math.pi / 180
    h = math.sin((c - a) * p / 2) ** 2 + math.cos(a * p) * math.cos(c * p) * math.sin((d - b) * p / 2) ** 2
    return 12742 * math.asin(math.sqrt(h))


def phone(t):
    for k in ("phone", "contact:phone", "mobile", "contact:mobile", "phone:mobile", "emergency:phone"):
        if t.get(k):
            n = re.split(r"[;,/]| or ", t[k])[0]
            n = re.sub(r"\(0\)", "", n)
            n = re.sub(r"[^\d+]", "", n)
            if n.startswith("00"):
                n = "+" + n[2:]
            elif n.startswith("0"):
                n = "+421" + n[1:]
            elif n.startswith("421"):
                n = "+" + n
            if len(n) >= 10:
                return n
    return ""


def convert(el, kraj, places):
    t = el.get("tags", {})
    la = el.get("lat") or el.get("center", {}).get("lat")
    lo = el.get("lon") or el.get("center", {}).get("lon")
    if la is None or lo is None or "disused" in t or t.get("access") == "private":
        return None
    city = t.get("addr:city") or t.get("addr:place") or ""
    if not city and places:
        city = min(places, key=lambda p: km(la, lo, p[1], p[2]))[0]
    street = t.get("addr:street", "")
    num = t.get("addr:streetnumber") or t.get("addr:housenumber") or t.get("addr:conscriptionnumber") or ""
    web = (t.get("website") or t.get("contact:website") or t.get("url") or "").split(";")[0].strip()
    if web and not web.startswith("http"):
        web = "https://" + web
    hours = t.get("opening_hours", "").strip()
    kind = t.get("_t")
    name = (t.get("name:sk") or t.get("name") or t.get("operator") or "").strip()
    if not kind or NOT_PLACE.search(fold(name)) or t.get("dispensing") == "no":
        return None
    v = {"id": el["type"][0] + str(el["id"]), "n": name,
         "la": round(la, 6), "lo": round(lo, 6), "c": city, "a": f"{street} {num}".strip(), "k": kraj,
         "p": phone(t), "w": web, "h": hours, "t": kind}
    # nemocnica s urgentným príjmom; lekáreň nonstop
    if (kind == "h" and t.get("emergency") == "yes") or (kind == "l" and hours.startswith("24/7")):
        v["e"] = 1
    return v


def main():
    els, places, regions = load()
    osm, towns = {}, []
    for name, lat, lon, kind in places:
        if kind in ("city", "town") and region(lon, lat, regions):
            towns.append([name, round(lat, 4), round(lon, 4)])
    for e in els:
        kraj = region(e["lon"], e["lat"], regions)  # výpis zasahuje kúsok za hranice
        v = convert(e, kraj, places) if kraj else None
        if v:
            osm[v["id"]] = v
    for k in KRAJE.values():
        print(f"{k}: lekárne {sum(v['k'] == k and v['t'] == 'l' for v in osm.values())}, nemocnice {sum(v['k'] == k and v['t'] == 'h' for v in osm.values())}")
    fix = json.loads(FIX.read_text("utf-8")) if FIX.exists() else {}
    for i in fix.get("skryt", []):
        osm.pop(i, None)
    for i, ch in fix.get("upravit", {}).items():
        if i in osm:
            osm[i].update(ch)
    for v in fix.get("pridat", []):
        osm[v["id"]] = v
    # zlúčenie: rovnaké miesto z dvoch zdrojov (alebo dvakrát v jednom) sa spojí a doplnia sa chýbajúce údaje
    items, added = [], 0
    extra = [v for v in overture(regions, places) if v["id"] not in fix.get("skryt", [])]
    for v in sorted(osm.values(), key=lambda v: -sum(bool(x) for x in v.values())) + extra:
        o = next((o for o in items if same(v, o)), None)
        if o is None:
            items.append(v)
            added += v["id"][0] == "o"
        else:
            for k, x in v.items():
                if x and not o.get(k) and k != "u":
                    o[k] = x
    for i, ch in fix.get("upravit", {}).items():
        for v in items:
            if v["id"] == i:
                v.update(ch)
    print(f"OpenStreetMap {len(osm)}, z Overture pribudlo {added}")
    items = [{k: x for k, x in v.items() if x != ""} for v in sorted(items, key=lambda v: (v["t"], v["k"], v["c"], v["n"]))]
    old = json.loads(OUT.read_text("utf-8")) if OUT.exists() else {"items": []}
    if len(items) < 300 or len(items) < 0.6 * len(old["items"]):
        raise SystemExit(f"Podozrivo málo miest ({len(items)}), starý súbor nechávam.")
    towns.sort()
    if items == old["items"] and towns == old.get("towns") and fix.get("kontakt", "") == old.get("contact", "") and old.get("updated"):
        print("Bez zmeny.")
        return
    OUT.parent.mkdir(parents=True, exist_ok=True)
    rows = ",\n".join(json.dumps(v, ensure_ascii=False, separators=(",", ":")) for v in items)
    OUT.write_text('{"contact":"%s",\n"updated":"%s",\n"towns":%s,\n"items":[\n%s\n]}\n' % (
        fix.get("kontakt", ""), datetime.date.today().isoformat(), json.dumps(towns, ensure_ascii=False, separators=(",", ":")), rows), "utf-8")
    c = lambda f: sum(1 for v in items if f in v)
    print(f"Spolu {len(items)}: lekárne {sum(v['t'] == 'l' for v in items)}, nemocnice {sum(v['t'] == 'h' for v in items)}, "
          f"telefón {c('p')}, hodiny {c('h')}, web {c('w')}, nonstop/urgentný príjem {c('e')}, neisté {c('u')}")


if __name__ == "__main__":
    main()
