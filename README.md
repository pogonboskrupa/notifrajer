# ŠPD Nedim (notifrajer)

Lična aplikacija za rokove, šihtaricu, plan rada (s prevozom kombijima) i radnike, Šumarija Krupa.
Jedan HTML fajl (`index.html`), bez servera i bez pretplate. Podaci su u pregledaču (IndexedDB) na uređaju.

## Pokretanje (GitHub Pages)
1. Repo → Settings → Pages → Deploy from branch → `main` / `(root)`.
2. Otvori `https://pogonboskrupa.github.io/notifrajer/`, pa u pregledaču izaberi „Dodaj na početni ekran”.

## Podaci
- Repo je javan, zato u njemu **nema ličnih podataka**. Na novom uređaju: u starom prikazu klikni „Preuzmi rezervnu kopiju”, a ovdje „Vrati iz kopije”.
- Podaci se ne sinhronizuju između uređaja; koristi rezervnu kopiju.

## Obavijesti na telefon (ntfy)
1. Instaliraj aplikaciju **ntfy** i pretplati se na temu s dugim, teško pogodivim imenom.
2. Na dnu aplikacije: „Obavijesti na telefon (ntfy)” → upiši istu temu → Uključeno → „Pošalji probnu obavijest”.
3. Prikvačeni rokovi ostaju u traci obavijesti dok se ne završe; alarmi se zakazuju do 3 dana unaprijed. Sinhronizacija radi dok je aplikacija otvorena.

## Arhiva
Stara PIN aplikacija je u `pin-podsjetnik-arhiva/` i radi samostalno.
