# Burin

Vremenska prognoza za Android, složena kao novinski almanah: jedna stranica, bez reklama i bez računa.
Boje prate vrijeme (kiša, sunce, noć, snijeg, oblačno), a temperatura i kiša za idućih 12 sati uvijek su na vidiku.

*A weather app for Android laid out like a newspaper almanac. Croatian UI, no ads, no account.*

## Što radi

- **Danas**: trenutna temperatura, ikona, dan opisan u jednoj-dvije rečenice ("Kiša od 14:15, prestaje oko 17:30"),
  službena upozorenja DHMZ-a (samo Hrvatska), graf temperature i kiše za 12 sati, idućih pet dana.
- **Radar**: radarska snimka zadnja 2 sata (RainViewer) na karti, uz prognozu kiše za 2, 6 ili 12 sati unaprijed.
- **Prognoza**: 10 dana i 24 sata po satima, izlazak i zalazak sunca.
- **Zdravlje**: pelud po vrstama za 4 dana, sezona peludi, kvaliteta zraka (EU indeks, PM2.5, PM10, NO₂, O₃) i UV.
- **Mjesta**: dodirni naziv mjesta za pretragu, zvjezdicom ga spremi u favorite, prelazi prstom između mjesta.
  "Ovdje" je mjesto gdje je telefon (približna lokacija, može se isključiti).
- **Izvor prognoze**: jedan izvor ili prosjek odabranih (Postavke, ikonica gore desno); na glavnom ekranu piše koji.
- **Ažuriranja**: u Postavkama, iz GitHub izdanja ovog repozitorija; ikonica dobije točkicu kad izađe nova verzija.

## Izvori podataka

| Što | Izvor |
| --- | --- |
| Prognoza, 15-minutna kiša | [Open-Meteo](https://open-meteo.com) (CC BY 4.0) |
| Prognoza po izboru (Postavke → Izvor prognoze) | Open-Meteo modeli DWD ICON, ECMWF, Météo-France; [MET Norway](https://api.met.no) (CC BY 4.0); [DHMZ](https://meteo.hr) postaje i 7-dnevna prognoza; ili prosjek odabranih |
| Zrak, pelud, UV | Open-Meteo Air Quality, Copernicus CAMS |
| Pretraga mjesta | Open-Meteo Geocoding (GeoNames) |
| Upozorenja | [DHMZ](https://meteo.hr) CAP feed (MeteoAlarm) |
| Radar | [RainViewer](https://www.rainviewer.com) |
| Karta | [OpenFreeMap](https://openfreemap.org), © OpenStreetMap contributors, prikaz MapLibre |

Nijedan izvor ne traži ključ. Aplikacija ne šalje ništa osim koordinata mjesta tim servisima.

## Izgradnja

Treba JDK 17 i Android SDK (compileSdk 36, minSdk 31).

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Izdanje: `scripts/release.sh` (čist i pushan repozitorij, `gh` prijavljen) pokreće testove, gradi potpisani
release APK i objavljuje ga kao GitHub Release `v1.<broj commitova>`. Ključ za potpis čita se iz
`BURIN_KEYSTORE`, `BURIN_KEYSTORE_PASSWORD`, `BURIN_KEY_ALIAS`, `BURIN_KEY_PASSWORD` u `~/.gradle/gradle.properties`.

## Licenca

MIT
