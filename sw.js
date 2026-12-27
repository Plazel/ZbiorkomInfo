// ZbiorkomInfo service worker: makes the site installable and keeps the last version of the page and the data used,
// so it opens without a connection too. Always the network first (fresh timetables), the stored copy when offline.
const C = 'zbiorkominfo-v5';
self.addEventListener('install', e => { e.waitUntil(caches.open(C).then(c => c.addAll(['./', 'index.html', 'manifest.webmanifest', 'icons/icon-192.png', 'fonts/roboto-latin.woff2', 'fonts/roboto-latin-ext.woff2', 'fonts/robotoc-latin.woff2']).catch(() => {}))); self.skipWaiting(); });
self.addEventListener('activate', e => { e.waitUntil(caches.keys().then(k => Promise.all(k.filter(x => x !== C && x !== TC).map(x => caches.delete(x)))).then(() => self.clients.claim()).then(tidy)); });
// Pliki danych mają w adresie datę przygotowania danych (?g=…): po zapisaniu nowej wersji pliku dawna jest usuwana. Bez tego każda aktualizacja danych
// (kilka–kilkanaście razy dziennie) zostawiała na urządzeniu kolejne kilka MB rozkładów i map, których nic już nie czytało i nic nie usuwało
const store = (r, res) => caches.open(C).then(c => c.put(r, res).then(() => { const u = new URL(r.url);
  if (/\/data\//.test(u.pathname) && u.search) return c.keys(r, { ignoreSearch: true }).then(k => Promise.all(k.filter(q => q.url !== r.url).map(q => c.delete(q)))); })).catch(() => {});
// (przy instalacji tej wersji: usunięcie tego, co już się nazbierało – z każdego pliku zostaje najnowsza kopia)
function tidy() { return caches.open(C).then(c => c.keys().then(K => { const last = new Map(), del = [], g = q => new URL(q.url).searchParams.get('g') || '';
  K.forEach(q => { const u = new URL(q.url); if (/\/version\.json$/.test(u.pathname)) { del.push(q); return; } if (!/\/data\//.test(u.pathname) || !u.search) return;
    const p = last.get(u.pathname); if (!p) { last.set(u.pathname, q); return; } if (g(q) >= g(p)) { del.push(p); last.set(u.pathname, q); } else del.push(q); });
  return Promise.all(del.map(q => c.delete(q))); })).catch(() => {}); }
self.addEventListener('fetch', e => {
  const r = e.request; if (r.method !== 'GET') return;
  const u = new URL(r.url);
  // (12.2026) kafelki podkładu CARTO zapisywane na urządzeniu (osobna pamięć, do 30 dni, najwyżej ~6000 sztuk): przy kolejnym
  // otwarciu mapy i przy przybliżaniu w znanym miejscu obraz od razu, bez pobierania z serwera
  if (/(^|\.)basemaps\.cartocdn\.com$/.test(u.hostname)) { e.respondWith(tile(r)); return; }
  if (u.origin !== location.origin) return;   // live data: straight from the network
  if (/\/version\.json$/.test(u.pathname)) return;   // (numer wersji: zawsze z sieci, bez kopii – adres z godziną, więc każde otwarcie strony dopisywało nową)
  // (czcionki się nie zmieniają: z urządzenia, bez pytania serwera)
  if (/\/fonts\//.test(u.pathname)) { e.respondWith(caches.match(r, { ignoreVary: true }).then(m => m || fetch(r).then(x => { if (x.status === 200) store(r, x.clone()); return x; }))); return; }
  // (the page and its data asked of the server every time, not taken from the browser's cache for up to 10 minutes:
  // an unchanged file costs only a short "not modified" answer)
  const fresh = /\.(json|html)$|\/$/.test(u.pathname) ? new Request(r, { cache: 'no-cache' }) : r;
  const net = () => fetch(fresh).then(res => { if (res.status === 200) store(r, res.clone()); return res; });
  // (the index – data/ix/, index.json – always from the network first: the other files are asked for with its generation date in
  // the address, so a fresh index never meets line packs stored from another update)
  // the timetables' data (the lines, the maps, the duties): the stored copy at once, the server asked meanwhile for the
  // next time – the page opens without waiting for several MB; the notices, the live data, version.json and the page: the network first
  if (/\/data\//.test(u.pathname) && !/alerts_|_live|\/rt\/|version\.json|wymowa\.json|\/ix\/|index\.json/.test(u.pathname)) {
    // (a stored copy older than 6 hours – the data may have changed overnight, and files kept on different days need not
    // match one another –: the network first, the stored copy only if the network fails)
    e.respondWith(caches.open(C).then(c => c.match(r)).then(m => { const p = net().catch(() => m);
      const age = m ? Date.now() - (Date.parse(m.headers.get('date') || '') || 0) : Infinity;
      if (m && age < 6 * 3600e3) { e.waitUntil(p.catch(() => {})); return m; } return p.then(x => x || m); }));
    return;
  }
  // (the page itself: the network first, but on a weak connection not waited for longer than 1.5 s – the stored copy opens, the
  // newest one is stored meanwhile and the page updates itself in the background)
  if (r.mode === 'navigate' || /\/(index\.html)?$/.test(u.pathname)) {
    const page = () => caches.open(C).then(c => c.match(r).then(m => m || c.match(r, { ignoreSearch: true })).then(m => m || (/networkmaker/.test(u.pathname) ? undefined : c.match('index.html'))));
    e.respondWith(new Promise((ok, no) => {
      let done = false; const p = net(); e.waitUntil(p.catch(() => {}));
      const t = r.cache === 'reload' ? 0 : setTimeout(() => page().then(m => { if (m && !done) { done = true; ok(m); } }), 1500);
      p.then(x => { clearTimeout(t); if (!done) { done = true; ok(x); } }, err => { clearTimeout(t); if (!done) page().then(m => { done = true; m ? ok(m) : no(err); }, no); });
    }));
    return;
  }
  e.respondWith(net().catch(() => caches.match(r).then(m => m || caches.match('index.html'))));
});
const TC = 'zi-tiles-v1'; let tN = 0;
// spis zapisanych kafelków w pamięci – kafelek, którego nie ma na urządzeniu, idzie od razu do sieci (bez przeszukiwania pamięci podręcznej,
// które przy kilku tysiącach wpisów opóźniało każdy nowy kafelek)
let tK = null; const tKP = caches.open(TC).then(c => c.keys()).then(k => { tK = new Set(k.map(q => q.url)); }).catch(() => { tK = null; });
function tileNet(c, r) {
  return fetch(r).then(res => {
    if (res.ok) { res.clone().blob().then(b => { const h = new Headers(res.headers); h.set('x-zi-t', Date.now());
      c.put(r, new Response(b, { status: 200, headers: h })).then(() => { if (tK) tK.add(r.url); }); if (++tN % 200 === 0) trimTiles(c); }).catch(() => {}); }
    return res; });
}
function tile(r) {
  if (tK && !tK.has(r.url)) return caches.open(TC).then(c => tileNet(c, r));
  return caches.open(TC).then(c => c.match(r).then(m => {
    const age = m ? Date.now() - (+m.headers.get('x-zi-t') || 0) : Infinity;
    if (m && age < 30 * 864e5) return m;
    return tileNet(c, r).catch(() => m || Response.error());
  }));
}
function trimTiles(c) { c.keys().then(k => { if (k.length > 6000) k.slice(0, k.length - 5000).forEach(q => { c.delete(q); if (tK) tK.delete(q.url); }); }); }
// the guide's notification (announcements on): its tap opens the app at the guide, its button mutes the announcements
self.addEventListener('notificationclick', e => {
  e.notification.close();
  e.waitUntil(self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then(cs => {
    const c = cs[0];
    if (e.action === 'mute') { if (c) c.postMessage('gd-mute'); return; }
    if (c) { c.postMessage('gd-open'); return c.focus(); }
    return self.clients.openWindow((e.notification.data && e.notification.data.url) || './');
  }));
});
