// Once someone reaches the install part, all that the way through the car needs is kept on their device, so that a reload without a
// network still works. The network comes first, so a new guide never runs with parts of an old one; what is kept answers when the
// network is gone or slow. Written by scripts/install_page/build.py. "?en": registered by an English page.
const V = "i30-guide-613eab3e7d4e", CORE = ["index*.html", "faq*.html", "guide3d.js", "kit/page.js", "kit/way.js", "kit/lang.js", "kit/save.js", "kit/screens.js", "kit/tour.js", "kit/car.js", "kit/unit.js", "kit/drive.js", "kit/a4.woff2", "kit/a7.woff2", "kit/pic/adapter.webp", "kit/pic/cable.webp", "kit/pic/console.avif", "kit/pic/console_s.avif", "kit/pic/finish.webp", "kit/pic/home*.webp", "kit/pic/laptop.webp", "kit/pic/myapps*.webp", "kit/pic/phone.webp", "kit/pic/plug.webp", "kit/pic/port.webp", "kit/pic/press.webp", "kit/pic/window.webp", "kit/first/classic*.webp", "kit/first/classic_fav*.webp", "kit/first/fav_done*.webp", "kit/first/fav_list*.webp", "kit/first/float_map*.webp", "kit/first/float_moved*.webp", "kit/first/float_off*.webp", "kit/first/float_on*.webp", "kit/first/gear_d*.webp", "kit/first/gear_mt*.webp", "kit/first/gear_p*.webp", "kit/first/race*.webp", "kit/first/tile_done*.webp", "kit/first/window*.webp", "kit/big/8*.webp"].map(f => f.replace("*", location.search === "?en" ? ".en" : ""));
addEventListener("install", e => e.waitUntil(caches.open(V).then(c => c.addAll(CORE)).then(() => skipWaiting())));
addEventListener("activate", e => e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k.startsWith("i30-guide-") && k !== V).map(k => caches.delete(k)))).then(() => clients.claim())));
const kept = q => { const u = new URL(q.url); return caches.match(u.pathname.endsWith("/") ? u.pathname + "index.html" : u.pathname); };
let away = 0;   // when the network last did not answer in time: for a minute after that nothing waits for it again
addEventListener("fetch", e => { const q = e.request; if (q.method !== "GET" || !q.url.startsWith(registration.scope)) return; e.respondWith((async () => {
  const have = await kept(q); if (!have) { const r = await fetch(q); if (r.ok && r.type === "basic") { const c = r.clone(); e.waitUntil(caches.open(V).then(x => x.put(new URL(q.url).pathname, c))); } return r; }
  if (Date.now() - away < 6e4) return have;
  return new Promise(ok => { const mine = () => { away = Date.now(); ok(have); }, late = setTimeout(mine, 3500); fetch(q).then(r => { clearTimeout(late); ok(r); }, () => { clearTimeout(late); mine(); }); });
})()); });
