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
