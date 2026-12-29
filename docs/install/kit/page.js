// The guide's behaviour. The page reads without it; this brings the car's screen to life. The way through the car is in way.js.
import {t} from "./lang.js";
import {SCREENS, THEMES, still} from "./screens.js";
import {Tour} from "./tour.js";
export const $ = (s, e = document) => e.querySelector(s), $$ = (s, e = document) => [...e.querySelectorAll(s)];
export const H = (tag, props = {}, ...kids) => { const e = Object.assign(document.createElement(tag), props); for (const k in props) if (/^(aria-|data-|role$)/.test(k)) e.setAttribute(k, props[k]); e.append(...kids); return e; };
export const wide = matchMedia("(min-width:900px),(min-width:640px) and (max-height:500px)"), calm = matchMedia("(prefers-reduced-motion:reduce)"), way = () => calm.matches ? "instant" : "smooth";
const idle = f => (window.requestIdleCallback || (f => setTimeout(f, 200)))(f);
// ---- where the car's camera looks: x, y, width, height on the console (100 x 50) and how much of the stage they fill
const VIEW = {screen: [40.6, 4.4, 17.62, 10.572], haz: [39.5, 15.2, 20, 9.6], clim: [36.5, 24.4, 26, 9.5], all: [36.4, 1.5, 26, 34]};
export const stages = $$(".stage").map(el => ({el, view: $(".view", el), car: $(".car", el), scr: $(".scr", el), at: "screen"}));
export function look(s, v = s.at) { s.at = v; const [x, y, w, h] = VIEW[v], W = s.view.clientWidth, Ht = s.view.clientHeight, u = s.scr.offsetWidth / 17.62; if (!W || !u) return; const k = Math.min(W * (wide.matches && v === "screen" ? .92 : 1) / (w * u), Ht * (v === "screen" && !wide.matches ? 1 : .96) / (h * u)); s.car.style.transform = `translate(${W / 2 - (x + w / 2) * u * k}px,${Ht / 2 - (y + h / 2) * u * k}px) scale(${k})`; }
for (const s of stages) { s.car.style.transition = "none"; look(s); new ResizeObserver(() => { look(s); tour.fit(); }).observe(s.view); requestAnimationFrame(() => requestAnimationFrame(() => s.car.style.transition = "")); }
/** How much of the window's top the car covers. */
export const cover = s => wide.matches ? stages[0].el.offsetTop && parseFloat(getComputedStyle(s.el).top) || 66 : s.el.offsetHeight;
// ---- the dashboard: first on the opening's screen, then on the one that stays
const dial = $("#dial"), looks = $("#looks"), SWIPE = t("옆으로 밀면 다음 화면", "Swipe for the next screen");
export const tour = new Tour((s, look) => {
  $("#nm").textContent = s.name; $("#ab").textContent = s.about;
  looks.replaceChildren(...s.looks?.map((name, i) => H("button", {className: "key", type: "button", textContent: name, "aria-pressed": String(i === look), onclick: () => { start(); tour.show(s.n, i); }})) || [H("p", {className: "fine", textContent: SWIPE})]);
  for (const b of dial.children) { const on = +b.dataset.n === s.n; b.setAttribute("aria-selected", on); if (on) { center(b); dial.setAttribute("aria-activedescendant", b.id); } }
  for (const a of $$("#wall a")) +a.dataset.n === s.n ? a.setAttribute("aria-current", "true") : a.removeAttribute("aria-current");
});
export const start = () => tour.start().catch(() => {});   // without a network the pictures stay
const s0 = $("#scr0"), s1 = $("#scr1"), edge = $(".edge", s0), tip = $(".tip", s0), home = $(".tohome", s0), homeImg = $("img.still", s0), homeSrc = homeImg.src, homeAlt = homeImg.alt; let open = false;
edge.onclick = () => { open = true; edge.hidden = true; home.hidden = false; tip.textContent = SWIPE; tip.classList.add("low"); tour.into(s0); start(); home.focus({preventScroll: true}); };
home.onclick = () => { open = false; tour.into(null); homeImg.src = homeSrc; homeImg.alt = homeAlt; edge.hidden = tip.hidden = false; tip.textContent = t("눌러 보세요", "Press it"); tip.classList.remove("low"); home.hidden = true; edge.focus({preventScroll: true}); };
tour.gestures(s0, () => open); tour.gestures(s1);
s0.addEventListener("pointerup", () => { if (open) setTimeout(() => tip.hidden = tour.n !== 8 || tour.look > 0, 50); });
for (const s of [s0, s1]) new IntersectionObserver(es => { const on = es.at(-1).isIntersecting; if (on && (s === s1 || open)) tour.into(s); if (tour.slot === s) tour.see(on); }, {threshold: .35}).observe(s);
// ---- the tuner
const center = (b, how = way()) => dial.scrollTo({left: b.offsetLeft + b.offsetWidth / 2 - dial.clientWidth / 2, behavior: how});
for (const s of SCREENS) dial.append(H("button", {type: "button", role: "option", id: "o" + s.n, "data-n": s.n, tabIndex: -1, textContent: s.name, onclick: () => pick(s.n)}));
export const pick = (n, look) => { tour.into(s1); start(); return tour.show(n, look); };
let rest, touching = false; for (const n of ["pointerdown", "wheel", "touchstart"]) dial.addEventListener(n, () => touching = true, {passive: true});
dial.addEventListener("scroll", () => { clearTimeout(rest); if (touching) rest = setTimeout(() => { const m = dial.scrollLeft + dial.clientWidth / 2, far = b => Math.abs(b.offsetLeft + b.offsetWidth / 2 - m), b = [...dial.children].reduce((a, c) => far(c) < far(a) ? c : a); touching = false; +b.dataset.n === tour.n ? center(b) : pick(+b.dataset.n); }, 170); }, {passive: true});
dial.addEventListener("keydown", e => { const d = {ArrowRight: 1, ArrowDown: 1, ArrowLeft: -1, ArrowUp: -1}[e.key]; if (d) { e.preventDefault(); tour.into(s1); start(); tour.step(d); } });
const themes = $("#themes"), paint = (b, id, name) => { for (const x of themes.children) { x.setAttribute("aria-checked", x === b); x.tabIndex = x === b ? 0 : -1; } start().then(() => tour.paint(id)); $("#tn").textContent = t(`테마 ${name}. 대부분의 화면이 이 색을 따릅니다. 레트로나 카세트처럼 제 색이 있는 화면은 그대로입니다.`, `Theme ${name}. Most screens follow it. Those with colours of their own, such as Retro and Cassette, stay as they are.`); };
themes.append(...THEMES.map(({id, name, c}, i) => { const b = H("button", {type: "button", role: "radio", title: name, "aria-label": name, "aria-checked": String(!i), tabIndex: i ? -1 : 0, onclick: () => paint(b, id, name)}, H("i")); b.firstChild.style.setProperty("--c", c); return b; }));
/** Arrow keys inside a group of choices. */
export const arrows = g => g.addEventListener("keydown", e => { const d = {ArrowRight: 1, ArrowDown: 1, ArrowLeft: -1, ArrowUp: -1}[e.key], b = $$("[role=radio]", g), i = b.indexOf(document.activeElement); if (d && i >= 0) { e.preventDefault(); const to = b[(i + d + b.length) % b.length]; to.focus(); to.click(); } });
arrows(themes);
tour.onshow(tour.screen, 0); center(dial.children[0], "instant");
$("#wall").addEventListener("click", e => { const a = e.target.closest("a"); if (!a) return; e.preventDefault(); pick(+a.dataset.n); $("#screens").scrollIntoView({behavior: way()}); });
// ---- the pedals under the screen
let off; const feet = {gas: 0, brake: 0}, press = () => { clearTimeout(off); if (feet.gas || feet.brake) start().then(() => tour.foot(feet.gas, feet.brake)); else { tour.foot(0, 0); off = setTimeout(() => sounding() || tour.foot(null), 5000); } };
for (const b of $$("[data-foot]")) { const k = b.dataset.foot, on = v => { feet[k] = v ? k === "gas" ? 1 : .6 : 0; b.classList.toggle("on", v); press(); };
  b.addEventListener("pointerdown", e => { e.preventDefault(); b.setPointerCapture(e.pointerId); tour.into(s1); on(true); }); for (const n of ["pointerup", "pointercancel", "blur"]) b.addEventListener(n, () => feet[k] && on(false));
  b.addEventListener("keydown", e => { if (e.key === " " || e.key === "Enter") { e.preventDefault(); if (!e.repeat) { tour.into(s1); on(true); } } }); b.addEventListener("keyup", () => feet[k] && on(false)); b.oncontextmenu = e => e.preventDefault(); }
// ---- which part is being read: the one right under the car (under the bar on a computer)
const parts = $$(".col>section"), hears = new Set(); export let part = ""; export const onpart = f => hears.add(f);
const read = () => { let id = ""; for (const s of stages) { const y = cover(s) + 110, col = $(".col", s.el.parentElement).getBoundingClientRect(); if (col.top > y || col.bottom < y) continue; id = parts.filter(p => s.el.parentElement.contains(p) && p.getBoundingClientRect().top <= y).pop()?.id || ""; } if (id !== part) { part = id; for (const f of hears) f(id); } };
addEventListener("scroll", read, {passive: true}); addEventListener("resize", read);
onpart(id => { for (const a of $$(".dock .key[href]")) a.getAttribute("href") === "#" + (id === "first" ? "install" : id) ? a.setAttribute("aria-current", "true") : a.removeAttribute("aria-current"); if (id === "screens" || id === "sound") look(stages[0], "screen"); });
// ---- the sound: fetched when the panel is first touched, heard only after 시동
const kv = $("#kv"), ke = $("#ke"), ign = $("#ign"), stop = $(".stop"), gas = $("#gas"), en = $("#en"), er = $("#er"), pipes = $("#pipes"); let E, eng, set = 0;
const sounding = () => !!eng?.playing;
const NOTE = [$("#sn").textContent, t("v1.40.0에 새로 들어간 소리입니다. 대부분 실차에서는 확인 전입니다. 앱에는 레이스카 6기통이 하나 더 있습니다.", "New in v1.40.0, mostly not checked in a car yet. The app has one more, the Race I6.")];
const PEDAL = v => { gas.value = v; gas.style.setProperty("--p", v / 100); $("#gp").textContent = Math.round(v) + " %"; if (sounding()) tour.foot(v / 100); };
let ready; const names = () => ready ||= (async () => { E = await import("./engine.js"); eng = new E.Engine(); eng.onrpm = r => { if (sounding()) er.textContent = `${Math.round(r / 50) * 50} rpm`; };
  eng.onchange = () => { const on = sounding(); stop.hidden = !on; ign.textContent = on ? t("끄기", "Stop") : t("시동", "Start"); if (!on) { er.textContent = t("멈춤", "Stopped"); tour.neutral(false); tour.foot(null); } }; })().catch(e => { ready = null; throw e; });
[...pipes.children].forEach((b, i) => { b.tabIndex = i ? -1 : 0; b.onclick = async () => { await names(); engine(+ke.firstElementChild.value, i); }; });
const fillSet = n => { set = n; const L = E.SETS[n]; for (const b of $$("[data-pack]")) b.setAttribute("aria-checked", +b.dataset.pack === n); ke.firstElementChild.max = L.length - 1; en.replaceChildren(...L.map((e, i) => H("option", {value: i, textContent: e.name}))); $("#sn").textContent = NOTE[n]; };
async function engine(i, pipe = eng.pipe) { const L = E.SETS[set], n = (i + L.length) % L.length, e = L[n]; ke.firstElementChild.value = en.value = n; ke.style.setProperty("--v", n / (L.length - 1)); pipes.hidden = !E.hasPipes(e); for (const [k, b] of [...pipes.children].entries()) { b.setAttribute("aria-checked", k === pipe); b.tabIndex = k === pipe ? 0 : -1; } try { await eng.choose(e, pipe); } catch { er.textContent = FAIL; } }
const FAIL = t("이 브라우저에서는 안 됩니다", "Not in this browser");
ke.firstElementChild.oninput = async e => { const v = +e.target.value; await names(); engine(v); }; en.onchange = async () => { const v = +en.value; await names(); engine(v); };
kv.firstElementChild.oninput = async e => { kv.style.setProperty("--v", e.target.value / 100); await names(); eng.volume(kv.firstElementChild.value / 100); };
for (const b of $$("[data-e]")) b.onclick = async () => { await names(); engine(+ke.firstElementChild.value + +b.dataset.e); };
for (const b of $$("[data-pack]")) b.onclick = async () => { await names(); fillSet(+b.dataset.pack); engine(0); }; arrows($("#packs")); arrows(pipes);
ign.onclick = async () => { await names(); if (sounding()) return eng.stop(); er.textContent = t("받는 중", "Loading"); try { tour.into(s1); if (tour.n !== 25) await tour.show(25); start().then(() => { if (sounding()) { tour.neutral(true); tour.foot(gas.value / 100); } }); await eng.start(); tour.neutral(true); tour.foot(gas.value / 100); } catch { er.textContent = FAIL; } };
stop.onclick = () => eng?.stop(); onpart(id => { if (id !== "sound") eng?.stop(); else { names().then(() => en.children.length || (fillSet(0), engine(0))); if (tour.n !== 25) { tour.into(s1); tour.show(25); } } });
/** Without the renderer (no network) the pedal still moves the sound. */
import("./drive.js").then(({Drive}) => { const own = new Drive(); own.neutral = true; setInterval(() => { if (!sounding()) return; if (tour.live?.on) return; own.foot = gas.value / 100; for (let i = 0; i < 3; i++) own.step(.0167); eng.car(own); }, 50); });
tour.ontick = d => { if (sounding()) eng.car(d); };
gas.oninput = () => PEDAL(+gas.value); for (const n of ["pointerup", "pointercancel"]) gas.addEventListener(n, () => PEDAL(0)); gas.addEventListener("keyup", e => { if (e.key === "Escape") PEDAL(0); });
// the needle itself can be dragged round the dial
s1.addEventListener("pointermove", e => { if (!sounding() || !(e.buttons & 1) || tour.n !== 25) return; const b = s1.getBoundingClientRect(), a = Math.atan2((e.clientY - b.top) / b.height * 480 - 268, (e.clientX - b.left) / b.width * 800 - 400) * 180 / Math.PI, r = Math.max(0, Math.min(1, (((a - 135) % 360 + 360) % 360) / 270)); PEDAL(Math.max(0, (r * 8000 - 760) / 5900) * 100); }); s1.addEventListener("pointerup", () => sounding() && PEDAL(0));
// the knobs also turn by dragging up and down
for (const k of [kv, ke]) { let p; const i = k.firstElementChild; k.addEventListener("pointerdown", e => { p = [e.clientY - e.clientX, +i.value]; k.setPointerCapture(e.pointerId); i.focus({preventScroll: true}); e.preventDefault(); }); k.addEventListener("pointermove", e => { if (!p) return; const v = Math.round(Math.max(0, Math.min(+i.max, p[1] + (p[0] - (e.clientY - e.clientX)) / 170 * i.max))); if (v !== +i.value) { i.value = v; i.dispatchEvent(new Event("input")); } }); for (const n of ["pointerup", "pointercancel"]) k.addEventListener(n, () => p = null); }
window.PAGE = {tour, stages, look, pick, get eng() { return eng; }, get part() { return part; }, engine: async (s, i, pipe) => { await names(); fillSet(s); return engine(i, pipe); }};
import("./way.js").then(w => { Object.defineProperties(window.PAGE, Object.getOwnPropertyDescriptors(w.api)); read(); });
idle(() => { new Image().src = still(8, true); });   // what the first press shows
