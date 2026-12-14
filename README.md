# ŠPD Nedim (notifrajer)

Lična aplikacija za rokove, šihtaricu, plan rada (s prevozom kombijima) i radnike, Šumarija Krupa.
Jedan HTML fajl (`index.html`), bez servera i bez pretplate. Podaci su u pregledaču (IndexedDB) na uređaju.

## Pokretanje (GitHub Pages)
1. Repo → Settings → Pages → Deploy from branch → `main` / `(root)`.
2. Otvori `https://pogonboskrupa.github.io/notifrajer/`, pa u pregledaču izaberi „Dodaj na početni ekran”.

## Podaci
- Repo je javan, zato u njemu **nema ličnih podataka**. Na novom uređaju: u starom prikazu klikni „Preuzmi rezervnu kopiju”, a ovdje „Vrati iz kopije”.
- Podaci se ne sinhronizuju između uređaja; koristi rezervnu kopiju.

## Postavke
Tab **Postavke** drži sve podešavanje na jednom mjestu: tema (svijetla / tamna / prema uređaju), obavijesti, godišnji odmor (dani po ugovoru i preneseno), sinhronizacija s Google Sheets, rezervna kopija i vraćanje, zauzeće prostora, ažuriranje i verzija.

## Obavijesti na telefon
Rade nativno u Android aplikaciji (APK). Svaki novi rok je po defaultu prikvačen: stalno je vidljiv u traci obavijesti dok se ne završi, a skidanjem kvačice „Prikaži u obavijestima“ ostaje samo u aplikaciji. Alarmi stižu i kad je aplikacija zatvorena i vraćaju se nakon restarta telefona. Dugmad na obavijesti: Završeno, Potvrdi, Odgodi 1h. U običnom pregledniku trajnih obavijesti nema.

## Sinhronizacija šihtarice s Google Sheets (dvosmjerno)
Aplikacija i tabela „Šihtarica 2026“ razmjenjuju dane (vrsta, napomena, zadatak, urađeno) preko Google Apps Script web aplikacije vezane za tabelu.
1. Otvori tabelu → **Extensions → Apps Script**, zalijepi sadržaj `google-apps-script/Sihtarica.gs` i promijeni `TOKEN` u dugačak tajni niz.
2. **Deploy → New deployment → Web app**: *Execute as* **Me**, *Who has access* **Anyone**. Dozvoli pristup tabeli i kopiraj adresu koja završava na `/exec`.
3. U aplikaciji na dnu: „Sinhronizacija šihtarice“ → upiši adresu i TOKEN → Uključeno → „Uskladi sada“.
4. Nakon izmjene skripte radi **Deploy → Manage deployments → Edit → New version**, da adresa ostane ista.

Kako se spaja: poredi se po danu s onim što je bilo pri zadnjem usklađivanju. Mijenjana strana pobjeđuje; ako su oba mjesta mijenjala isti dan, uzima se tabela. Sinhronizacija se pokreće nakon izmjene, pri povratku u aplikaciju i svakih 5 minuta. Obuhvaćena je godina iz tabele. Radi u APK-u i u pregledniku, ne u artifactu.

## Arhiva
Stara PIN aplikacija je u `pin-podsjetnik-arhiva/` i radi samostalno.

## Android aplikacija (APK)
- Preuzmi `spd-nedim.apk` (https://pogonboskrupa.github.io/notifrajer/spd-nedim.apk), otvori ga na telefonu i dozvoli instalaciju iz tog izvora. Treba Android 10 ili noviji.
- Aplikacija ima ugrađen isti program i radi bez interneta. Podaci su u aplikaciji, odvojeni od pregledača, pa ih prebaci preko „Preuzmi rezervnu kopiju” / „Vrati iz kopije”.
- Kopije, CSV i slike se spremaju u mapu Preuzimanja.
- Ažuriranje iz aplikacije (od verzije 1.2): na dnu „Provjeri ažuriranje“ čita `version.json` s GitHub Pages (pravi ga `build.sh`) i, ako je dostupna novija verzija, „Ažuriraj“ preuzme APK i pokrene instalaciju. Prvi put treba dozvoliti „instalaciju nepoznatih aplikacija“ za ovu aplikaciju. Android prihvata samo APK potpisan istim ključem.
- Gradnja: `android/build.sh` (potrebni `aapt`, `dalvik-exchange`, `zipalign`, `apksigner`, JDK i `android.jar`). Ključ za potpis (`*.jks`) nije u repou; nova verzija mora biti potpisana istim ključem da se instalira preko stare.

## Automatska gradnja APK (GitHub Actions)
Workflow `.github/workflows/apk.yml` gradi i potpisuje APK pri svakoj promjeni `index.html` ili `android/` na `main` (ili ručno: Actions → „Gradnja APK“ → Run workflow). APK je u artefaktu `spd-nedim-apk`, a na `main` se i sam upiše u repo.
Jednokratno postavi secrete (Settings → Secrets and variables → Actions):
- `KEYSTORE_BASE64`: postojeći ključ, `base64 -w0 ~/spd-nedim-keystore.jks`. Mora biti isti ključ kao za staru verziju.
- `KEYSTORE_PASSWORD` (opcionalno, default `spdnedim`).

## Google tabela kao baza (v1.12)

Uz šihtaricu, Apps Script (`google-apps-script/Sihtarica.gs`) sada čuva i:

- list **Rokovi**, list **Raspored** (plan rada) i list **Radnici**: jedan red = jedna stavka, mogu se i ručno uređivati; novi red bez ID-a aplikacija preuzme, a `DA` u koloni „Obriši“ briše stavku;
- skriveni list `_APP`: postavke i prevoz (meta) te oznake brisanja.

Slike priloga se ne sinhronizuju. Nakon zamjene koda u Apps Scriptu treba ponovo objaviti web aplikaciju (Deploy → Manage deployments → Edit → New version).
