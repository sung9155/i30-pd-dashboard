// The car app's own renderer (dash.js, built from the app's Java) on a canvas of the page. One at a time: the app's looks are global.
import {t} from "./lang.js";
import {Drive} from "./drive.js";
const kit = window.I30_KIT || {}, base = new URL(".", import.meta.url).href, at = n => kit[n] || base + n;
const ART = {8: ["body", "cap", "capshadow", "groove", "needle", "red", "ring", "seg", "shadow", "tick_d", "tick_p", "tickglow_d", "tickglow_p"].map(n => "dial3d/" + n + (n === "body" ? ".jpg" : ".png")), 18: ["base", "r0", "r1", "r2", "r3", "r4", "r5", "r6"].map(n => "drag/" + n + ".png"),
  20: ["display.png", "key.png", "tape.png", "vu.png", "well.jpg"].map(n => "deck/" + n), 24: ["eco/eco_car_rear.png", "eco/eco_car_paint.png"], 32: ["alloy", "blue", "gold", "graphite", "prism", "road", "sport", "teal", "walnut"].map(n => "retro/" + n + ".jpg")};
const art = window.I30_ART = window.I30_ART || {};
const picture = async p => { if (art[p]) return; const b = await (await fetch(at("art/" + p.replace(/\.\w+$/, ".webp")))).blob(), i = await createImageBitmap(b), c = document.createElement("canvas"); c.width = i.width; c.height = i.height; c.getContext("2d").drawImage(i, 0, 0); art[p] = c; };
/** A cover of our own for the music screens: no real record. */
const cover = () => { const c = document.createElement("canvas"); c.width = c.height = 300; const g = c.getContext("2d"), s = g.createLinearGradient(0, 0, 0, 300); s.addColorStop(0, "#1b2a4a"); s.addColorStop(.55, "#7a4a6e"); s.addColorStop(.7, "#f0a36b"); s.addColorStop(.71, "#24303c"); s.addColorStop(1, "#0c1016"); g.fillStyle = s; g.fillRect(0, 0, 300, 300); g.fillStyle = "#ffe1b3"; g.beginPath(); g.arc(206, 176, 27, 0, 7); g.fill(); g.fillStyle = "#24303c"; g.fillRect(0, 213, 300, 90); g.strokeStyle = "#e9d9bf"; g.lineWidth = 5; g.setLineDash([26, 20]); g.beginPath(); g.moveTo(150, 216); g.lineTo(118, 300); g.stroke(); art.cover = c; };
let D, loading;
export const load = lang => loading ||= (async () => {
  const f = [["i30Roboto", "300", "r3"], ["i30Roboto", "400", "r4"], ["i30Roboto", "700", "r7"], ["i30Mono", "400", "m4"], ["i30Chakra", "400", "c5"], ["i30ChakraBold", "400", "c7"]].map(([n, weight, file]) => new FontFace(n, `url(${at(file + ".woff2")})`, {weight}).load().then(x => document.fonts.add(x)));
  if (lang === "en" && !window.I30_EN) window.I30_EN = await (await fetch(at("en.json"))).json();
  const [m] = await Promise.all([import(at("dash.js")), ...f]); D = m; D.init(lang); cover(); D.cover("cover");
  D.order("0,1,2,3,4,5,8,25,38,40,26,20,39", 7); return D;
})();
export class Live {
  constructor(canvas) { this.canvas = canvas; this.g = canvas.getContext("2d"); this.drive = new Drive(); this.hand = false; this.t0 = performance.now(); this.cost = 0; }
  now() { return 1e6 + performance.now() - this.t0; }
  async screen(n, look) { this.want = n; if (ART[n]) { if (n === 18 && !art["text:drag/tree.txt"]) art["text:drag/tree.txt"] = await (await fetch(at("art/drag/tree.txt"))).text(); await Promise.all(ART[n].map(picture)); if (n === 24) D.eco(...ART[24]); } if (this.want !== n) return; this.n = n; if (look !== undefined) D.look(n, look); D.screen(n); if (!this.on) this.frame(); }
  look(i) { D.look(this.n, i); if (!this.on) this.frame(); }
  theme(id) { D.theme(id); if (!this.on) this.frame(); }
  fit() { const r = this.canvas.getBoundingClientRect(), k = Math.min(2, devicePixelRatio || 1), w = Math.max(320, Math.round(r.width * k)), h = Math.round(w * .6); if (this.canvas.width !== w || this.canvas.height !== h) { this.canvas.width = w; this.canvas.height = h; } }
  feed(n) { const v = this.drive.values(); for (const k in v) D.set(+k, v[k], n); D.stats(n); if (this.n === 22) D.gps(this.drive.km * 1000, this.drive.kmh); if (this.n === 34 || this.n === 39 || this.n === 20 || this.n === 5) { const p = (n - 1e6 + 22000) % 214000; if (!(this.tr > n - 900)) { this.tr = n; D.track(t("해안도로의 밤", "Night on the Coast Road"), t("달새", "Moonbird"), "Night Signals", p, 214000, true, n); } D.beat(n); } }
  frame() { const n = this.now(); this.feed(n); this.g.setTransform(1, 0, 0, 1, 0, 0); this.g.globalAlpha = 1; const t = performance.now(); D.draw(this.g, this.canvas.width, this.canvas.height, n); this.cost += (performance.now() - t - this.cost) * .1; }
  play(on = true) { if (on === !!this.on) return; this.on = on; let last = performance.now(), due = 0; const go = t => { if (!this.on) return; requestAnimationFrame(go); if (t < due) return; due = t + (this.cost > 12 ? 60 : 30); let d = Math.min(.12, (t - last) / 1000); last = t; if (!this.hand) this.drive.auto(); for (; d > 0; d -= .02) this.drive.step(Math.min(d, .02)); this.frame(); this.ontick?.(this.drive); }; if (on) requestAnimationFrame(go); }
}
