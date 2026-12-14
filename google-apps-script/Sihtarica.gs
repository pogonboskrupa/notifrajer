/**
 * Šihtarica ⇄ aplikacija ŠPD Nedim.
 * Zalijepi u tabelu: Extensions → Apps Script. Postavi TOKEN, pa Deploy → New deployment → Web app
 * (Execute as: Me, Who has access: Anyone). URL i TOKEN upiši u aplikaciju.
 * Tabela mora imati tabove JANUAR … DECEMBAR; red po danu: A datum (dd.MM.yyyy …), B vrsta, C napomena, D zadatak, E urađeno.
 */
const TOKEN = "PROMIJENI-OVO-U-DUG-TAJNI-NIZ";
const MJESECI = ["JANUAR", "FEBRUAR", "MART", "APRIL", "MAJ", "JUNI", "JULI", "AUGUST", "SEPTEMBAR", "OKTOBAR", "NOVEMBAR", "DECEMBAR"];
// Kod u aplikaciji → tekst u tabeli (isti nazivi kao u padajućoj listi, da formule rekapitulacije rade).
const KOD_U_NAZIV = {
  KANCELARIJA: "Kancelarija", TEREN: "Terenski rad", GODISNJI: "GODIŠNJI ODMOR", BOLOVANJE: "BOLOVANJE",
  SLUZBENI: "SLUŽBENI PUT", PRAZNIK: "PRAZNIK", NEOPRAVDAN: "NEOPRAVDAN DAN", PLACENO: "Plaćeno odsustvo", CLAN76: "Čl. 76",
};
const NAZIV_U_KOD = Object.keys(KOD_U_NAZIV).reduce((m, k) => (m[KOD_U_NAZIV[k].toUpperCase()] = k, m), {});
const RED_OD = 2, BROJ_REDOVA = 31, DATUM_RE = /^(\d{2})\.(\d{2})\.(\d{4})/;

function doGet() { return odgovor({ ok: true, poruka: "Šihtarica API radi" }); }

function doPost(e) {
  const lock = LockService.getScriptLock();
  lock.waitLock(20000);
  try {
    const b = JSON.parse(e.postData.contents);
    if (TOKEN.indexOf("PROMIJENI") === 0 || b.token !== TOKEN) return odgovor({ ok: false, greska: "neispravan token" });
    const ss = SpreadsheetApp.getActiveSpreadsheet();
    if (b.action === "get") return odgovor(citaj(ss));
    if (b.action === "set") return odgovor(pisi(ss, b.dani || {}));
    if (b.action === "getapp") return odgovor(appCitaj(ss));
    if (b.action === "setapp") return odgovor(appPisi(ss, b.items || {}));
    return odgovor({ ok: false, greska: "nepoznata radnja" });
  } catch (err) {
    return odgovor({ ok: false, greska: String(err) });
  } finally {
    lock.releaseLock();
  }
}

function odgovor(o) { return ContentService.createTextOutput(JSON.stringify(o)).setMimeType(ContentService.MimeType.JSON); }

function citaj(ss) {
  const dani = {};
  let godina = 0;
  for (const naziv of MJESECI) {
    const sh = ss.getSheetByName(naziv);
    if (!sh) continue;
    const prikaz = sh.getRange(RED_OD, 1, BROJ_REDOVA, 1).getDisplayValues();
    const vr = sh.getRange(RED_OD, 2, BROJ_REDOVA, 4).getValues();
    for (let i = 0; i < BROJ_REDOVA; i++) {
      const m = DATUM_RE.exec(String(prikaz[i][0]));
      if (!m) continue;
      godina = godina || Number(m[3]);
      const [b, c, d, ur] = vr[i];
      const vrsta = NAZIV_U_KOD[String(b).trim().toUpperCase()] || "";
      const napomena = String(c).trim(), zadatak = typeof d === "string" ? d.trim() : "", uradjeno = ur === true;
      if (vrsta || napomena || zadatak || uradjeno) dani[`${m[3]}-${m[2]}-${m[1]}`] = { vrsta, napomena, zadatak, uradjeno };
    }
  }
  return { ok: true, godina, dani };
}

function pisi(ss, dani) {
  let upisano = 0;
  const preskoceno = [];
  for (const datum of Object.keys(dani)) {
    const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(datum);
    const sh = m && ss.getSheetByName(MJESECI[Number(m[2]) - 1]);
    const prikaz = sh ? sh.getRange(RED_OD, 1, BROJ_REDOVA, 1).getDisplayValues() : [];
    const i = prikaz.findIndex(r => String(r[0]).indexOf(`${m[3]}.${m[2]}.${m[1]}`) === 0);
    if (!sh || i < 0) { preskoceno.push(datum); continue; }
    const e = dani[datum];
    const red = e
      ? [KOD_U_NAZIV[e.vrsta] || "", e.napomena || "", e.zadatak || "", e.uradjeno === true]
      : ["", "", "", false];
    sh.getRange(RED_OD + i, 2, 1, 4).setValues([red]);
    upisano++;
  }
  return { ok: true, upisano, preskoceno };
}

// ---- Rokovi, plan rada (raspored) i radnici (v1.12): svaki ima svoj list koji se može i ručno uređivati ----
// Redovi: ID | polja… | Obriši (DA) | m (vrijeme izmjene) | JSON (skriveno, čuva polja koja nemaju kolonu).
// Ručna izmjena ćelije u tabeli se prepoznaje preko onEdit, a "DA" u koloni Obriši briše stavku u aplikaciji.
const SPEC = {
  rokovi: { list: "Rokovi", cols: [
    ["Naziv", "title", "s"], ["Kategorija", "kategorija", "s"], ["Rok (dd.MM.gggg HH:mm)", "due", "dt"], ["Završen (DA/NE)", "done", "b"],
    ["Prikvačen (DA/NE)", "prikvaceno", "b"], ["Ponavljanje", "ponavljanje", "s"], ["Broj akta", "brojAkta", "s"], ["Pošiljalac", "posiljalac", "s"],
    ["Opis", "desc", "s"], ["Napomena", "napomena", "s"]] },
  plan: { list: "Raspored", cols: [
    ["Tip (prijedlog/najava)", "tip", "s"], ["Datum (dd.MM.gggg)", "datum", "d"], ["Do datuma", "datumDo", "d"], ["Radnik ID", "radnikId", "s"], ["Osoba", "osoba", "s"],
    ["Vrsta odsustva", "vrsta", "vrsta"], ["Tekst", "tekst", "s"], ["Urađeno (DA/NE)", "done", "b"]] },
  radnici: { list: "Radnici", cols: [
    ["Ime i prezime", "ime", "s"], ["Grupa (projektant/pomocni)", "grupa", "s"], ["Radno mjesto", "mjesto", "s"], ["Telefon", "tel", "s"],
    ["GO po ugovoru (dana)", "goPravo", "n"], ["Preneseno GO", "goPrenos", "n"]] },
};
const APP_LIST = "_APP"; // nadgrobne oznake brisanja i ostali dokumenti (meta/*) kao JSON
const TZ_FMT = "dd.MM.yyyy HH:mm";

function uSheet(tip, v, tz) {
  if (v === undefined || v === null || v === "") return tip === "b" ? "NE" : "";
  if (tip === "dt") return Utilities.formatDate(new Date(v), tz, TZ_FMT);
  if (tip === "d") { const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(v); return m ? `${m[3]}.${m[2]}.${m[1]}` : String(v); }
  if (tip === "b") return v ? "DA" : "NE";
  if (tip === "vrsta") return KOD_U_NAZIV[v] || String(v);
  return v;
}
// Vraća vrijednost za aplikaciju, ili undefined ako se ćelija ne može protumačiti (tada ostaje staro).
function izSheeta(tip, v, tz) {
  if (tip === "s") return v === "" ? "" : String(v);
  if (tip === "n") return Number(v) || 0;
  if (tip === "b") return v === true || /^(da|true|1)$/i.test(String(v).trim());
  if (v === "" || v === null) return "";
  if (tip === "dt") {
    if (Object.prototype.toString.call(v) === "[object Date]") return v.toISOString();
    try { return Utilities.parseDate(String(v).trim(), tz, TZ_FMT).toISOString(); } catch (e) { return undefined; }
  }
  if (tip === "d") {
    if (Object.prototype.toString.call(v) === "[object Date]") return Utilities.formatDate(v, tz, "yyyy-MM-dd");
    const m = /^(\d{1,2})\.(\d{1,2})\.(\d{4})/.exec(String(v).trim());
    return m ? `${m[3]}-${("0" + m[2]).slice(-2)}-${("0" + m[1]).slice(-2)}` : undefined;
  }
  if (tip === "vrsta") return NAZIV_U_KOD[String(v).trim().toUpperCase()] || (KOD_U_NAZIV[v] ? v : undefined);
  return undefined;
}
function brojKolona(spec) { return spec.cols.length + 4; } // ID + polja + Obriši + m + JSON
function specList(ss, spec) {
  let sh = ss.getSheetByName(spec.list);
  if (sh) return sh;
  sh = ss.insertSheet(spec.list);
  const n = brojKolona(spec);
  sh.getRange(1, 1, 1, n).setValues([["ID"].concat(spec.cols.map(c => c[0]), ["Obriši (DA)", "m", "JSON"])]).setFontWeight("bold").setBackground("#dfe8e2");
  sh.setFrozenRows(1);
  spec.cols.forEach((c, i) => { if (c[2] === "dt" || c[2] === "d") sh.getRange(2, i + 2, 1000, 1).setNumberFormat("@"); });
  sh.hideColumns(n - 1, 2);
  sh.setColumnWidth(1, 70);
  return sh;
}
function appList(ss) {
  let sh = ss.getSheetByName(APP_LIST);
  if (!sh) { sh = ss.insertSheet(APP_LIST); sh.appendRow(["kljuc", "m", "obrisano", "json"]); sh.hideSheet(); }
  return sh;
}
function appCitaj(ss) {
  const tz = ss.getSpreadsheetTimeZone(), items = {};
  const sad = Date.now();
  for (const kol of Object.keys(SPEC)) {
    const spec = SPEC[kol], sh = specList(ss, spec), n = sh.getLastRow() - 1, w = brojKolona(spec);
    if (n < 1) continue;
    const rng = sh.getRange(2, 1, n, w), vals = rng.getValues();
    let izmjene = false;
    vals.forEach((r, i) => {
      if (r.slice(0, w - 3).every(v => v === "" || v === false)) return;
      let id = String(r[0]).trim();
      if (!id) { id = "s" + Utilities.getUuid().replace(/-/g, "").slice(0, 10); r[0] = id; r[w - 2] = sad; izmjene = true; }
      const m = Number(r[w - 2]) || sad;
      if (!r[w - 2]) { r[w - 2] = m; izmjene = true; }
      const key = kol + "/" + id;
      if (/^da$/i.test(String(r[w - 3]).trim())) { items[key] = { m: sad, x: true, d: null }; return; }
      let d = {};
      try { d = r[w - 1] ? JSON.parse(r[w - 1]) : {}; } catch (e) { d = {}; }
      spec.cols.forEach((c, j) => { const v = izSheeta(c[2], r[j + 1], tz); if (v !== undefined) d[c[1]] = v; });
      if (!d.created) d.created = new Date(m).toISOString();
      d._m = m;
      items[key] = { m, x: false, d };
    });
    if (izmjene) rng.setValues(vals);
  }
  const sa = appList(ss), na = sa.getLastRow() - 1;
  if (na > 0) {
    for (const r of sa.getRange(2, 1, na, 4).getValues()) {
      if (!r[0]) continue;
      const x = r[2] === true || r[2] === 1 || r[2] === "1", m = Number(r[1]) || 0;
      if (items[r[0]] && items[r[0]].m >= m) continue;
      items[r[0]] = { m, x, d: x || !r[3] ? null : JSON.parse(r[3]) };
    }
  }
  return { ok: true, items };
}
function appPisi(ss, items) {
  const tz = ss.getSpreadsheetTimeZone();
  const sa = appList(ss), na = sa.getLastRow() - 1;
  const redA = {}, mA = {};
  if (na > 0) sa.getRange(2, 1, na, 2).getValues().forEach((r, i) => { redA[r[0]] = i + 2; mA[r[0]] = Number(r[1]) || 0; });
  const noviA = [];
  const upisiA = (k, m, x, json) => {
    const v = [k, m, x ? 1 : 0, json];
    if (redA[k]) sa.getRange(redA[k], 1, 1, 4).setValues([v]); else noviA.push(v);
  };
  const lista = {};
  for (const kol of Object.keys(SPEC)) {
    const spec = SPEC[kol], sh = specList(ss, spec), n = sh.getLastRow() - 1, w = brojKolona(spec);
    const red = {}, mm = {};
    if (n > 0) sh.getRange(2, 1, n, w).getValues().forEach((r, i) => { if (r[0]) { red[r[0]] = i + 2; mm[r[0]] = Number(r[w - 2]) || 0; } });
    lista[kol] = { spec, sh, red, mm, w, novi: [], brisi: [] };
  }
  let upisano = 0;
  for (const key of Object.keys(items)) {
    const it = items[key], kol = key.split("/")[0], id = key.slice(kol.length + 1);
    const L = lista[kol];
    if (!L) { // meta/*: samo JSON u _APP
      if (redA[key] && mA[key] >= it.m) continue;
      upisiA(key, it.m, it.x, it.x ? "" : JSON.stringify(it.d)); upisano++; continue;
    }
    if (L.red[id] && L.mm[id] >= it.m) continue;
    if (it.x) {
      if (L.red[id]) L.brisi.push(L.red[id]);
      upisiA(key, it.m, true, ""); upisano++; continue;
    }
    const v = [id].concat(L.spec.cols.map(c => uSheet(c[2], it.d[c[1]], tz)), ["", it.m, JSON.stringify(it.d)]);
    if (L.red[id]) L.sh.getRange(L.red[id], 1, 1, L.w).setValues([v]); else L.novi.push(v);
    upisano++;
  }
  for (const kol of Object.keys(lista)) {
    const L = lista[kol];
    if (L.novi.length) L.sh.getRange(L.sh.getLastRow() + 1, 1, L.novi.length, L.w).setValues(L.novi);
    L.brisi.sort((a, b) => b - a).forEach(r => L.sh.deleteRow(r));
  }
  if (noviA.length) sa.getRange(sa.getLastRow() + 1, 1, noviA.length, 4).setValues(noviA);
  return { ok: true, upisano };
}
// Ručna izmjena u listovima Rokovi / Raspored / Radnici: zabilježi vrijeme izmjene da aplikacija preuzme noviju verziju.
function onEdit(e) {
  const sh = e.range.getSheet(), ime = sh.getName();
  const kol = Object.keys(SPEC).find(k => SPEC[k].list === ime);
  if (!kol || e.range.getRow() < 2) return;
  const w = brojKolona(SPEC[kol]);
  if (e.range.getColumn() >= w - 1) return;
  sh.getRange(e.range.getRow(), w - 1, e.range.getNumRows(), 1).setValue(Date.now());
}
