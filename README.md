# Lekár+

Lekárne a nemocnice na Slovensku v okolí podľa GPS (20 / 50 / 100 km) alebo na celom Slovensku. Lekárne s pohotovosťou podľa rozpisov e-VÚC, nemocnice s urgentným príjmom, tlačidlá Volať a Trasa, 155 a 112.

- Natívna Android apka (Kotlin, Jetpack Compose, MapLibre + OpenFreeMap).
- Zoznam miest: OpenStreetMap + Overture Maps (`scripts/stiahni_miesta.py`, raz týždenne).
- Pohotovosti lekární: e-VÚC (`scripts/stiahni_pohotovosti.py`, dvakrát denne).
- Apka si oba zoznamy sťahuje sama, nová verzia na to netreba. Ručné opravy: `data/opravy.json`.

## Inštalácia do telefónu

Každý push do `main` zostaví APK a dá ho do **Releases**. V telefóne stiahni `LekarPlus-N-telefon.apk` a nainštaluj.

Balík: `sk.vespal.lekar` · © VESPAL s. r. o.
