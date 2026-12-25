#!/usr/bin/env python3
"""Prejde apku v emulátore a uloží snímky obrazoviek (kontrola vzhľadu aj obrázky pre Google Play)."""
import pathlib, re, subprocess, time
PKG = "sk.vespal.lekar.debug"
OUT = pathlib.Path("snimky"); OUT.mkdir(exist_ok=True)


def adb(*a):
    return subprocess.run(["adb", *a], capture_output=True).stdout


def shot(name):
    (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))
    print("snímka", name)


missing = []


def tap(text, last=False, wait=2.5):
    for _ in range(6):
        adb("shell", "uiautomator", "dump", "/sdcard/u.xml")
        x = adb("exec-out", "cat", "/sdcard/u.xml").decode("utf-8", "replace")
        m = re.findall(r'text="' + re.escape(text) + r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
        if m:
            a, b, c, d = map(int, m[-1 if last else 0])
            adb("shell", "input", "tap", str((a + c) // 2), str((b + d) // 2))
            time.sleep(wait)
            return True
        time.sleep(2)
    print("NENAŠLO SA:", text)
    missing.append(text)
    shot("chyba-" + re.sub(r"\W+", "-", text))
    return False


adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")  # okná „neodpovedá“ od systému
adb("shell", "wm", "size", "720x1520"); adb("shell", "wm", "density", "320")
adb("shell", "settings", "put", "global", "window_animation_scale", "0")
adb("shell", "cmd", "locale", "set-app-locales", PKG, "--locales", "sk-SK")
adb("emu", "geo", "fix", "18.630", "48.775")
adb("shell", "am", "start", "-W", "-n", f"{PKG}/sk.vespal.lekar.MainActivity")
time.sleep(8)
shot("0-uvod")
for perm in ("FINE", "COARSE"):
    adb("shell", "pm", "grant", PKG, f"android.permission.ACCESS_{perm}_LOCATION")
tap("SK")
tap("Povoliť polohu")
for i in range(6):
    adb("emu", "geo", "fix", "18.630", "48.775"); time.sleep(3)
time.sleep(20)
shot("1-mapa-lekarne")
tap("Pohotovosť", last=True); shot("2-pohotovost")
tap("Zoznam"); shot("3-zoznam")
tap("Nemocnice"); shot("3b-zoznam-nemocnice")
tap("Obľúbené"); shot("4-oblubene")
tap("Mapa", wait=10); shot("5-mapa-nemocnice")
tap("Lekárne", wait=6)
w, h = 720, 1520
adb("shell", "input", "tap", str(w // 2), str(int(h * 0.70))); time.sleep(3); shot("6-detail")
adb("shell", "input", "keyevent", "BACK"); time.sleep(2)
tap("50 km", wait=8); shot("7-50km")
tap("Zmeniť")
shot("8-kde-hladat")
tap("Celé Slovensko", last=True, wait=12); shot("9-cele-slovensko")
tap("Nemocnice", wait=10); shot("10-cele-slovensko-nemocnice")
log = adb("logcat", "-d", "-t", "6000")
(OUT / "log.txt").write_bytes(log)
if b"FATAL EXCEPTION" in log:
    print(log[log.index(b"FATAL EXCEPTION"):][:3000].decode("utf-8", "replace"))
    raise SystemExit("APKA SPADLA")
if missing:
    raise SystemExit("Nenašlo sa: " + ", ".join(missing))
