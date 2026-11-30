// Ova aplikacija ne koristi service worker. Ovaj fajl postoji samo da ukloni stari worker
// stare PIN aplikacije (ista adresa) i njegov keš, da se uvijek učita najnovija verzija.
self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', e => {
  e.waitUntil((async () => {
    for (const k of await caches.keys()) await caches.delete(k);
    await self.registration.unregister();
    for (const c of await self.clients.matchAll({ type: 'window' })) c.navigate(c.url);
  })());
});
