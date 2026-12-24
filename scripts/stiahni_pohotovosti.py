#!/usr/bin/env python3
"""Rozpis lekárenskej pohotovostnej služby zo stránok e-VÚC (všetkých 8 krajov, každý okres)
a priradenie k lekárňam v app/src/main/assets/miesta.json. Lekáreň, ktorú na mape nenájdeme,
sa vyhľadá podľa adresy (Nominatim, OpenStreetMap) a výsledok sa odloží do data/geokod.json.
Výstup: app/src/main/assets/pohotovosti.json. Zdroj: e-VÚC, rozpisy samosprávnych krajov."""
import datetime, html, json, math, pathlib, re, subprocess, sys, time, unicodedata, urllib.parse

ROOT = pathlib.Path(__file__).resolve().parent.parent
PLACES = ROOT / "app/src/main/assets/miesta.json"
OUT = ROOT / "app/src/main/assets/pohotovosti.json"
GEO = ROOT / "data/geokod.json"
UA = "LekarPlus-app/1.0 (VESPAL s. r. o.; connect8eu@gmail.com)"
KRAJE = {
    "BA": "https://www.e-vuc.sk/bsk/zdravotnictvo/lekarenska-pohotovostna-sluzba-v-bsk.html?page_id=51147",
    "TT": "https://www.e-vuc.sk/ttsk/zdravotnictvo/lekarenska-pohotovostna-sluzba-v-ttsk.html?page_id=77893",
    "TN": "https://www.e-vuc.sk/tsk/zdravotnictvo/lekarenska-pohotovostna-sluzba-v-tsk.html?page_id=197",
    "NR": "https://www.e-vuc.sk/nsk/zdravotnictvo/lekarenska-pohotovostna-sluzba-v-nsk.html?page_id=89927",
    "ZA": "https://www.e-vuc.sk/zsk/zdravotnictvo/lekarenska-pohotovostna-sluzba-v-zsk.html?page_id=40490",
    "BB": "https://www.e-vuc.sk/bbsk/zdravotnictvo/lekarenska-pohotovostna-sluzba-v-bbsk.html?page_id=92808",
    "PO": "https://www.e-vuc.sk/psk/zdravotnictvo/lekarenska-pohotovostna-sluzba-v-psk.html?page_id=92640",
    "KE": "https://www.e-vuc.sk/ksk/lekarenska-pohotovostna-sluzba-v-ksk.html?page_id=87105",
}
DAYS_BACK, DAYS_AHEAD = 1, 21


def get(url, tries=3):
    for i in range(tries):
        r = subprocess.run(["curl", "-fsSL", "--compressed", "--max-time", "90", "-A", UA, url], capture_output=True)
        if r.returncode == 0 and r.stdout:
            return r.stdout.decode("utf-8", "replace")
        time.sleep(5 * (i + 1))
    print("NEDOSTUPNÉ:", url, flush=True)
    return None


def fold(t):
    return "".join(c for c in unicodedata.normalize("NFD", (t or "").lower()) if not unicodedata.combining(c))


def text(h):
    return re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", h))).strip()


def minutes(s):
    h, m = s.split(":")
    return int(h) * 60 + int(m)


def parse(page, kraj, okres, lo, hi):
    """Riadky tabuľky: [dátum,] lekáreň (odkaz), adresa, telefón, čas."""
    out, day = [], None
    for row in re.findall(r"<tr[^>]*>(.*?)</tr>", page, re.S):
        first = re.search(r"<td[^>]*>(.*?)</td>", row, re.S)
        m = re.match(r"(\d{1,2})\.(\d{1,2})\.(\d{4})", text(first[1])) if first else None
        if m:
            day = datetime.date(int(m[3]), int(m[2]), int(m[1]))
        link = re.search(r'<a href="([^"]+)"[^>]*>(.*?)</a>', row, re.S)
        if not day or not link or not (lo <= day <= hi):
            continue
        cells = [text(c) for c in re.findall(r"<td[^>]*>(.*?)</td>", row, re.S)]
        cells = [c for c in cells if c and not re.fullmatch(r"\d{1,2}\.\d{1,2}\.\d{4}.*", c)]
        name = text(link[2])
        ranges = re.findall(r"(\d{1,2}:\d{2})\s*-\s*(\d{1,2}:\d{2})", text(row))
        if not ranges:
            continue
        addr = next((c for c in cells if c != name and re.search(r"\d{3} ?\d{2}", c)), "")
        tel = next((c for c in cells if re.fullmatch(r"[+\d][\d /]{7,}", c)), "")
        pid = re.search(r"page_id=(\d+)", link[1])
        for a, b in ranges:
            f, t = minutes(a), minutes(b)
            if t <= f:
                t += 1440  # cez polnoc
            out.append({"evuc": pid[1] if pid else link[1], "url": html.unescape(link[1]), "n": name, "addr": addr, "tel": tel,
                        "kraj": kraj, "okres": okres, "d": day.isoformat(), "f": f, "t": t})
    return out


def split_addr(a):
    """„OD Kaufland, Nábrežná 1817/6, 97101 Prievidza“ → (ulice bez čísel, PSČ, obec)."""
    parts = [p.strip() for p in a.split(",") if p.strip()]
    psc, town = "", ""
    if parts:
        m = re.match(r"(\d{3}) ?(\d{2})\s+(.*)", parts[-1])
        if m:
            psc, town = m[1] + m[2], m[3]
            parts = parts[:-1]
    town = re.sub(r"\s*-\s*.*$", "", town) if "Bratislava" not in town and "Košice" not in town else town.split(" - ")[0]
    streets = [re.sub(r"\s*\d+[\w/]*\s*$", "", p).strip() for p in parts]
    return [fold(s) for s in streets if s], psc, town


WORDS_SKIP = set("lekaren lekarne s r o sro a v na pri ulica ul nam namestie cesta trieda od oc nc tesco kaufland lidl billa".split())


def words(t):
    return {w for w in re.findall(r"[a-z0-9]+", fold(t)) if len(w) > 2} - WORDS_SKIP


def km(a, b, c, d):
    p = math.pi / 180
    h = math.sin((c - a) * p / 2) ** 2 + math.cos(a * p) * math.cos(c * p) * math.sin((d - b) * p / 2) ** 2
    return 12742 * math.asin(math.sqrt(h))


def match(e, pharm, towns):
    """Najlepšia lekáreň z mapy pre záznam e-VÚC, alebo None."""
    streets, psc, town = split_addr(e["addr"])
    ft = fold(town)
    tp = towns.get(ft)
    best, score = None, 0
    nw = words(e["n"])
    for v in pharm:
        same_town = fold(v.get("c")) == ft or (ft and ft in fold(v.get("a", "")))
        near = tp and km(tp[0], tp[1], v["la"], v["lo"]) < 12
        if not (same_town or near):
            continue
        s = 0
        va = fold(v.get("a", "") + " " + v.get("n", ""))
        if any(st and len(st) > 3 and (st in va or st.split()[-1] in va) for st in streets):
            s += 4
        if nw and nw & words(v.get("n", "")):
            s += 2
        if same_town:
            s += 1
        if e["tel"] and v.get("p") and re.sub(r"\D", "", e["tel"])[-8:] == re.sub(r"\D", "", v["p"])[-8:]:
            s += 4
        if s > score:
            best, score = v, s
    return best if score >= 5 or (score >= 3 and best is not None and nw & words(best.get("n", ""))) else None


def geocode(e, cache, budget):
    key = e["addr"]
    if key in cache:
        return cache[key]
    if budget[0] <= 0:
        return None
    budget[0] -= 1
    streets, psc, town = split_addr(e["addr"])
    q = ", ".join([x for x in [e["addr"].split(",")[-2].strip() if e["addr"].count(",") else "", psc + " " + town] if x.strip()]) + ", Slovensko"
    time.sleep(1.2)  # pravidlá Nominatimu: najviac 1 požiadavka za sekundu
    r = get("https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&countrycodes=sk&q=" + urllib.parse.quote(q), tries=1)
    res = None
    try:
        j = json.loads(r or "[]")
        if not j:  # aspoň obec
            time.sleep(1.2)
            j = json.loads(get("https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&countrycodes=sk&q=" + urllib.parse.quote(psc + " " + town + ", Slovensko"), tries=1) or "[]")
            if j:
                j[0]["_approx"] = 1
        if j:
            res = [round(float(j[0]["lat"]), 6), round(float(j[0]["lon"]), 6), j[0].get("_approx", 0)]
    except ValueError:
        pass
    cache[key] = res
    return res


def main():
    today = datetime.date.today()
    lo, hi = today - datetime.timedelta(days=DAYS_BACK), today + datetime.timedelta(days=DAYS_AHEAD)
    entries, failed = [], []
    for kraj, url in KRAJE.items():
        page = get(url)
        okresy = sorted(set(html.unescape(x) for x in re.findall(r'href="([^"]*okres=[^"]*)"', page or "")))
        if not okresy:
            failed.append(kraj)
            continue
        for o in okresy:
            name = urllib.parse.unquote_plus(o.split("okres=")[1])
            p = get(o)
            if p is None:
                failed.append(name)
                continue
            got = parse(p, kraj, name, lo, hi)
            print(f"{kraj} {name}: {len(got)}", flush=True)
            entries += got
            time.sleep(0.5)
    if len(entries) < 50:
        raise SystemExit(f"Podozrivo málo záznamov ({len(entries)}), starý rozpis nechávam.")

    data = json.loads(PLACES.read_text("utf-8")) if PLACES.exists() else {"items": [], "towns": []}
    pharm = [v for v in data["items"] if v.get("t", "l") == "l"]
    towns = {fold(t[0]): (t[1], t[2]) for t in data.get("towns", [])}
    cache = json.loads(GEO.read_text("utf-8")) if GEO.exists() else {}
    budget = [250]
    extra, items, ids, unmatched = {}, [], {}, 0
    for e in entries:
        key = e["evuc"]
        if key not in ids:
            v = match(e, pharm, towns)
            if v:
                ids[key] = v["id"]
            else:
                g = geocode(e, cache, budget)
                if g:
                    _, _, town = split_addr(e["addr"])
                    street = ", ".join(e["addr"].split(",")[:-1]).strip()
                    pid = "v" + key
                    extra[pid] = {"id": pid, "n": e["n"], "la": g[0], "lo": g[1], "c": town, "a": street, "k": e["kraj"],
                                  "p": re.sub(r"[^\d+]", "", e["tel"]), "w": e["url"], "t": "l", **({"u": 1} if g[2] else {})}
                    ids[key] = pid
                else:
                    ids[key] = None
                    unmatched += 1
        if ids[key]:
            items.append({"id": ids[key], "d": e["d"], "f": e["f"], "t": e["t"]})
    GEO.parent.mkdir(exist_ok=True)
    GEO.write_text(json.dumps(cache, ensure_ascii=False, indent=0, sort_keys=True), "utf-8")
    items = sorted({json.dumps(i, sort_keys=True) for i in items})
    rows = ",\n".join(items)
    places = ",\n".join(json.dumps({k: x for k, x in v.items() if x != ""}, ensure_ascii=False, separators=(",", ":")) for v in sorted(extra.values(), key=lambda v: v["id"]))
    OUT.write_text('{"updated":"%s",\n"source":"e-VÚC",\n"places":[\n%s\n],\n"items":[\n%s\n]}\n' % (
        datetime.datetime.now().strftime("%Y-%m-%dT%H:%M"), places, rows), "utf-8")
    lekarne = len(set(ids.values()) - {None})
    print(f"Záznamov {len(entries)}, služieb {len(items)}, lekární {lekarne} (z mapy {lekarne - len(extra)}, podľa adresy {len(extra)}), "
          f"bez polohy {unmatched}, nedostupné: {', '.join(failed) or 'nič'}")


if __name__ == "__main__":
    main()
