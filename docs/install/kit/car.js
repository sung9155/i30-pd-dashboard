// The 3D car parts (guide3d.js): fetched when first needed; without WebGL the pictures stay.
import {EN, t} from "./lang.js";
const kit = window.I30_KIT || {}, base = new URL(".", import.meta.url).href, at = n => kit[n] || base + n;
let lib; const guide = () => lib ||= new Promise((ok, no) => { const s = document.createElement("script"); s.src = (kit["guide3d.js"] || base + "../guide3d.js"); s.onload = () => window.I30Guide3D ? ok(window.I30Guide3D) : no(new Error("3D")); s.onerror = () => no(new Error("3D")); document.head.append(s); });
export const pic = n => at("pic/" + n + ".webp");
/** Everything the way through the car needs, while there is still a network: the practice, the 3D parts and their pictures. After that
 *  the page's store (sw.js) takes them from the browser's own cache and keeps them for a reload in the car. */
export const warm = () => Promise.allSettled([guide(), import("./unit.js"), ...["cable", "adapter", "port", "plug", "laptop", "phone", "finish", "window", "press"].map(n => { const i = new Image(); i.src = pic(n); return i.decode(); })]).then(() => { if (!window.I30_KIT && /^https?:$/.test(location.protocol)) return navigator.serviceWorker?.register(new URL("../sw.js" + (EN ? "?en" : ""), base)); }).catch(() => {});
const TEXT = {carScreen: "", phoneApp: "i30 PD 설치", install: "설치", done: "완료"};   // the installer's own words: Korean in both languages
const NAMES = {ok: t("A–A 이 케이블", "A–A: this one"), no: t("C–C 안 됨", "C–C: does not work"), ad: t("젠더", "Adapter"), port: "USB", dev: t("노트북", "Laptop"), phone: t("폰", "Phone")};
/** Puts the live 3D over the picture in box (position: relative). kind: cable | connect | finish. Returns null when the device cannot. */
export async function scene(kind, box, state, {names = {}, img = {}, drag = true, label = ""} = {}) {
  let L; try { L = await guide(); } catch { return null; }
  const c = document.createElement("canvas"); c.className = "gl"; c.setAttribute("role", "img"); c.setAttribute("aria-label", label); box.append(c); const labs = [];
  const st = {step: "all", env: "win", usbc: false, adapter: false, done: false, ...state}, uses = () => st.env === "phone" || st.usbc;
  let g; try {
    g = L.mount(kind, c, {state: st, text: TEXT, img: {installer: pic("window"), myapps: pic("myapps" + (EN ? ".en" : "")), dash: pic("myapps" + (EN ? ".en" : "")), ...img}, seq: () => ["start", "car", ...(uses() ? ["ad"] : []), "dev", "all"], onlost: () => { c.remove(); labs.forEach(e => e.remove()); box.classList.remove("live"); },
      label: k => { const e = document.createElement("span"); e.className = `lab ${k}${kind === "cable" ? " by" : ""}`; e.setAttribute("aria-hidden", "true"); e.textContent = names[k] ?? NAMES[k === "dev" && st.env === "phone" ? "phone" : k]; labs.push(e); box.append(e); return e; }});
  } catch { c.remove(); labs.forEach(e => e.remove()); return null; }
  // "port": the car's own close-up, but with the plug still out (it goes in only after USB debugging is on).
  const goal = g.goal; g.goal = () => { if (st.step !== "port") return goal(); st.step = "car"; const q = goal(); st.step = "port"; q.val.car = 1; return q; }; if (st.step === "port") g.update(true);
  // and without the cable, which has no place there yet: the car is followed by its plug (scripts/install_guide3d, connect)
  const kids = g.scene.children, plug = kind === "connect" && kids[kids.findIndex(o => o.userData.screen && o.userData.port) + 1], bare = () => { if (plug) plug.visible = g.ropes[0].mesh.visible = st.step !== "port"; }; bare();
  box.classList.add("live"); g.show(true);
  const calm = matchMedia("(prefers-reduced-motion:reduce)");
  const api = {el: c, stage: g, state: st, go(step, more) { Object.assign(st, more); if (step) st.step = step; for (const l of labs) if (l.classList.contains("dev")) l.textContent = names.dev ?? NAMES[st.env === "phone" ? "phone" : "dev"]; bare(); g.update(calm.matches); }, end() { g.show(false); c.remove(); labs.forEach(e => e.remove()); box.classList.remove("live"); }};
  if (drag) { let p = null; c.style.touchAction = "pan-y"; c.addEventListener("pointerdown", e => { p = [e.clientX, e.clientY]; try { c.setPointerCapture(e.pointerId); } catch {} }); c.addEventListener("pointermove", e => { if (!p) return; g.turn(-(e.clientX - p[0]) * .008, (e.clientY - p[1]) * .006); p = [e.clientX, e.clientY]; }); for (const n of ["pointerup", "pointercancel"]) c.addEventListener(n, () => p = null); }
  new IntersectionObserver(es => g.show(es.at(-1).isIntersecting && c.isConnected), {rootMargin: "120px"}).observe(c); new ResizeObserver(() => g.wake()).observe(c);
  return api;
}
/** The car's own parts in a finish scene: the screen's place on the page and a camera of our own. */
export const carOf = g => g.stage.scene.children.find(o => o.userData.screen && o.userData.port);
export function screenRect(g) { const st = g.stage, car = carOf(g), m = car.userData.screen, V = st.scene.position.constructor; car.updateWorldMatrix(true, true); st.cam.updateMatrixWorld(); const b = [[-8.7, 5.2], [8.7, 5.2], [8.7, -5.2], [-8.7, -5.2]].map(([x, y]) => { const p = new V(x, y, 0).applyMatrix4(m.matrixWorld).project(st.cam); return [(p.x + 1) / 2, (1 - p.y) / 2]; }); return b; }
