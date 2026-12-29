// The way through the car: a few questions, then one act at a time, and the car's screen goes along. Every act is a section of the page
// (scripts/install_page/src/index.html) that says what to show (data-see), who needs it (data-if) and where its answers are (.no).
import {EN, t} from "./lang.js";
import {mine, guess, set, tick, forget, read, write} from "./save.js";
import {$, $$, H, wide, way, stages, look, cover, tour, start, pick, onpart, part} from "./page.js";
const S = stages[1], still = $("#scr2 img.still"), homeSrc = still.src, homeAlt = still.alt, box = {unit: $("#unit"), frame: $("#frame"), three: $("#three")}, coach = $("#coach"), move = $("#move"), prev = $("#prev"), cant = $("#cant"), done = $("#done"), auto = $("#auto"), route = $("#route"), mycase = $("#mycase");
// ---- who needs what
// aa: an A–A cable, ac: an A–C cable with adapters. small: the phone or laptop takes USB-C only, so its end needs an adapter
const env = () => mine.env || guess, pc = () => env() !== "phone", ac = () => mine.cable === "ac", small = () => !pc() || mine.usbc === true, WHO = {pc, ac, aa: () => !ac(), usba: () => !small(), usbc: () => pc() && small(), adapter: () => ac() || small()}, is = list => list.split(" ").some(k => WHO[k] ? WHO[k]() : k === env());
const cards = $$("#case .act, .step .act"), asks = c => c.classList.contains("ask"), fin = $("#fin"), step = c => c.closest(".step");
const fits = c => { for (let e = c; e && e.id !== "install"; e = e.parentElement) if (e.dataset.if && !is(e.dataset.if)) return false; return true; };
const list = () => cards.filter(fits), todo = () => list().find(c => !mine.acts[c.id]) || fin;
const suit = () => { for (const e of $$("[data-if]")) if (!cards.includes(e)) e.hidden = !is(e.dataset.if); };
// the older guide ticked whole steps: its marks become ticks here, once
{ const old = read("done"); if (old && !Object.keys(mine.acts).length) for (const s in old) if (old[s]) for (const c of $$(`#${CSS.escape(s)} .act`)) if (c !== fin) tick(c.id); if (old) write("done", null); }
if (mine.acts["q-bring"] && !mine.cable) tick("q-cable");   // on the way since before there was this question: an A–A cable, and no way back
let cur, unit, solids = {}, showing = 0, show; const calm = matchMedia("(prefers-reduced-motion:reduce)");
// ---- one card
const label = $("#where");
const NAMES = {car: {dct: t("i30 1.6 터보 DCT", "i30 1.6 turbo DCT"), mt: t("i30 1.6 터보 수동", "i30 1.6 turbo manual"), 14: t("i30 1.4 터보", "i30 1.4 turbo"), diesel: t("i30 디젤", "i30 diesel"), ad: t("아반떼 AD", "Avante AD"), adpe: t("아반떼 AD 후기형", "Avante AD facelift"), js: t("벨로스터 JS", "Veloster JS"), lf: t("쏘나타 LF 뉴 라이즈", "Sonata LF New Rise"), ig: t("그랜저 IG", "Grandeur IG"), more: t("코나 · 투싼 · 베뉴 · 싼타페 · 더 뉴 그랜저", "Kona, Tucson, Venue, Santa Fe, Grandeur facelift")}, env: {win: t("윈도우 노트북", "Windows laptop"), phone: t("안드로이드 폰", "Android phone"), mac: t("맥", "Mac"), linux: t("리눅스", "Linux")}};
function paint() {
  const all = list(), here = all.filter(c => step(c) === step(cur) && asks(c) === asks(cur)), s = step(cur), i = all.indexOf(cur);
  for (const c of cards) c.classList.toggle("on", c === cur);
  label.firstChild.textContent = s ? $("b", $(`#route a[href="#${s.id}"]`)).textContent : t("내 차에 맞추기", "Your car"); label.lastChild.textContent = cur === fin ? "" : `${here.indexOf(cur) + 1}/${here.length}`;
  for (const a of $$("a", route)) { const acts = all.filter(c => c !== fin && step(c)?.id === a.hash.slice(1)); a.style.setProperty("--p", acts.filter(c => mine.acts[c.id]).length / acts.length); s?.id === a.hash.slice(1) ? a.setAttribute("aria-current", "step") : a.removeAttribute("aria-current"); }
  const line = cur.dataset.line, codes = $("#codes"); codes.classList.toggle("on", line !== undefined); if (line !== undefined) { $("h4", cur).after(codes); [...$("ol", codes).children].forEach((li, k) => li.className = k < line ? "was" : k === +line ? "is" : ""); }
  prev.disabled = i <= 0; cant.hidden = asks(cur) || cur === fin; done.hidden = cur === fin || asks(cur) && cur.id !== "q-bring"; auto.hidden = !done.hidden || cur === fin; done.textContent = cur.id === "q-bring" ? t("다 챙겼어요", "Got them") : t("했어요", "Done"); move.hidden = i <= 0 || cur === fin;
  for (const b of $$("[data-set]")) { const [k, v] = pair(b); b.setAttribute("aria-pressed", mine[k] !== null && mine[k] === v); }
  mycase.hidden = asks(cur); if (!mycase.hidden) mycase.replaceChildren(H("b", {textContent: [mine.car && NAMES.car[mine.car], NAMES.env[env()]].filter(Boolean).join(", ")}), H("button", {type: "button", textContent: t("바꾸기", "Change"), onclick: () => go($("#q-car"))}));
  suit(); stale(); doing();
}
/** Shows a card. quiet: the page stays where it is (first paint). */
export function go(card, quiet) { cur = fits(card) ? card : list().slice(list().findIndex(c => c.compareDocumentPosition(card) & 4) + 1)[0] || fin; for (const c of $$("[data-when]")) c.hidden = true; paint(); if (part === "install" || !quiet) see(cur); if (quiet) return; $("h3,h4", cur).focus({preventScroll: true}); reveal(label); }
/** Puts something right under the car (a phone) or under the bar (a computer); the parts without a car have their own place. */
const bring = (e, how) => { if (!S.el.parentElement.contains(e)) return e.scrollIntoView({behavior: how, block: e.tagName === "DETAILS" ? "center" : "start"}); const y = e.getBoundingClientRect().top - cover(S) - (wide.matches ? 17 : 12); if (Math.abs(y) > 3) scrollBy({top: y, behavior: how}); }, reveal = e => requestAnimationFrame(() => bring(e, way()));
/** The same for an address opened from outside: letters and pictures that arrive later must not push its place away. Any hand ends it. */
function settle(e) { const hands = ["pointerdown", "touchstart", "wheel", "keydown"], ro = new ResizeObserver(() => bring(e, "instant")), end = () => { ro.disconnect(); clearTimeout(late); for (const n of hands) removeEventListener(n, end, true); }, late = setTimeout(end, 6000); for (const n of hands) addEventListener(n, end, {capture: true, passive: true}); ro.observe(document.body); }
const next = c => { const all = list(); return all[all.indexOf(c) + 1] || fin; };
prev.onclick = () => { const all = list(); go(all[Math.max(0, all.indexOf(cur) - 1)]); };
done.onclick = () => { tick(cur.id); go(next(cur)); };
$("#again").onclick = () => { forget(); go(cards[0]); };
// ---- the questions: an answer goes on by itself
const pair = b => { const [k, v] = b.dataset.set.split(":"); return [k, k === "usbc" ? v === "yes" : v]; };
for (const b of $$("[data-set]")) b.onclick = () => { const [k, v] = pair(b), stop = $(`[data-when="${b.dataset.set}"]`), card = b.closest(".act"); for (const e of $$("[data-when]", card)) e.hidden = e !== stop;
  if (k === "job" && v !== "new") return land("#" + v); if (["no", "other"].includes(v)) { set(k, null); for (const o of $$("[data-set]", card)) o.setAttribute("aria-pressed", o === b); return stop.scrollIntoView({block: "nearest", behavior: way()}); }
  if (k !== "job") set(k, v); tick(card.id); if (stop) { for (const o of $$("[data-set]", card)) o.setAttribute("aria-pressed", o === b); return stop.scrollIntoView({block: "nearest", behavior: way()}); } go(next(card)); };
for (const b of $$("[data-next]")) b.onclick = () => go(next(b.closest(".act")));
// ---- the car went off in between: USB debugging is off again
const note = H("div", {className: "stale", hidden: true}, H("p", {textContent: t("시동을 껐다 켰다면 USB 디버깅이 꺼져 있습니다. 엔지니어 모드부터 다시 합니다.", "If the engine has been off since, USB debugging is off too. Start again from engineer mode.")}), H("button", {className: "key", type: "button", textContent: t("엔지니어 모드부터", "From engineer mode"), onclick: () => { for (const c of $$("#s1 .act, #s2 .act, #s3 .act")) tick(c.id, false); go($("#a-park")); }})); route.after(note);
const stale = () => { const s = step(cur)?.id, last = Math.max(0, ...$$("#s1 .act, #s2 .act, #s3 .act").map(c => mine.acts[c.id] || 0)); note.hidden = !(["s1", "s2", "s3"].includes(s) && last && Date.now() - last > 18e5); };
// ---- what the stage shows
const only = k => { for (const n in box) box[n].hidden = n !== k; };
const gear = () => (pc() ? "laptop" : "phone") + (!small() ? "" : ac() ? "_ac" : pc() ? "_c" : ""), chain = () => ["chain", "apart", `chain_${!pc() ? "phone" : small() ? "c" : "a"}`], SOLID = {pick: () => ["cable", "pick", "pick"], bring: () => ac() ? chain() : SOLID.cable(), cable: () => ["cable", "all", ac() ? "cable_ac" : "cable"], ad: () => ac() ? chain() : ["cable", "ad", "adapter"], port: () => ["connect", "port", "port"], car: () => ["connect", "car", ac() ? "plug_ac" : "plug"], dev: () => ["connect", "dev", gear()], all: () => ["connect", "all", gear()], finish: () => ["finish", "out", "finish"]};
const ALT = {cable: t("위는 양쪽이 넓적한 A–A 케이블, 아래는 양쪽이 작은 C–C 케이블", "Above, an A–A cable with wide plugs; below, a C–C cable with small ones"), adapter: t("USB-C 젠더", "A USB-C adapter"), pick: t("위는 A–A 케이블, 아래는 A–C 케이블과 젠더", "Above, an A–A cable; below, an A–C cable with its adapters"), cable_ac: t("위는 한쪽이 넓적하고 한쪽이 작은 A–C 케이블, 아래는 양쪽이 작은 C–C 케이블", "Above, an A–C cable with one wide and one small plug; below, a C–C cable with small ones"), plug_ac: t("케이블의 C 쪽에 젠더를 끼워 차의 USB 구멍에 꽂은 모습", "The cable's C end in its adapter, in the car's USB port"),
  chain_phone: t("왼쪽: 차 USB, 차 쪽 젠더, 케이블의 C 쪽. 오른쪽: 폰, 폰 쪽 젠더, 케이블의 A 쪽", "Left: the car's USB, the car adapter, the cable's C end. Right: the phone, the phone adapter, the cable's A end"), chain_c: t("왼쪽: 차 USB, 차 쪽 젠더, 케이블의 C 쪽. 오른쪽: 노트북, 노트북 쪽 젠더, 케이블의 A 쪽", "Left: the car's USB, the car adapter, the cable's C end. Right: the laptop, the laptop adapter, the cable's A end"), chain_a: t("왼쪽: 차 USB, 차 쪽 젠더, 케이블의 C 쪽. 오른쪽: 노트북, 케이블의 A 쪽", "Left: the car's USB, the car adapter, the cable's C end. Right: the laptop, the cable's A end"), port: t("기어 앞 수납칸. 넓적한 USB 구멍 오른쪽에 둥근 AUX 구멍", "The tray ahead of the gear lever: the wide USB port, and the round AUX to its right"), plug: t("차의 USB 구멍에 꽂힌 케이블", "The cable in the car's USB port"), laptop: t("노트북 옆 USB 구멍에 꽂힌 케이블", "The cable in the laptop's USB port"), phone: t("폰, 젠더, 케이블이 이어진 모습", "Phone, adapter and cable joined"), finish: t("차의 USB 구멍에서 뺀 케이블", "The cable out of the car's USB port"), window: t("윈도우 설치기 창", "The Windows installer"), press: t("설치기에서 정식을 고르고 설치를 누르는 곳", "Where to choose 정식 (stable) and press 설치 (install)"), press_test: t("설치기에서 테스트를 고르고 설치를 누르는 곳", "Where to choose 테스트 (test) and press 설치 (install)")};
ALT.phone_ac = ALT.phone; ALT.laptop_c = ALT.laptop_ac = t("노트북 옆 USB-C 구멍에 젠더, 젠더에 케이블이 꽂힌 모습", "The adapter in the laptop's USB-C port, the cable in the adapter");
const kitPic = n => (window.I30_KIT || {})[`pic/${n}.webp`] || new URL(`./pic/${n}.webp`, import.meta.url).href;
function picture(n, desk) { const i = $("img", box.three), whole = n.startsWith("chain"); i.src = kitPic(n + (EN && whole ? ".en" : "")); i.alt = ALT[n]; box.three.classList.toggle("desk", !!desk); box.three.classList.toggle("whole", whole); only("three"); }
async function see(card) {
  const mark = ++showing, [kind, what] = (card.dataset.see || "home").split(":"), solo = kind === "window" && ["win", "mac"].includes(env()) ? "window" : kind === "run" && ["win", "mac"].includes(env()) ? "press" : null, solid = SOLID[kind === "window" ? "dev" : kind === "run" ? "all" : kind]?.();
  const joined = kind === "ad" && ac(); coach.hidden = kind !== "unit"; if (joined) assemble(null, -1); box.three.classList.toggle("ac", ac()); if (kind !== "live") { if (tour.slot === S.scr) tour.into(null); still.src = homeSrc; still.alt = homeAlt; } look(S, "screen");
  for (const k in solids) solids[k].then(g => g && (g.el.hidden = true, g.stage.labels.forEach(l => l.el.style.display = "none"))); box.three.classList.remove("live");
  if (solo) return picture(solo, true);
  if (kind === "live") { only(); tour.n = 8; tour.into(S.scr); tour.show(8); return tour.live && tour.wake(); }
  if (kind === "home") { only(card.id === "q-nav" ? "frame" : ""); if (card.id === "q-nav") box.frame.replaceChildren(H("i", {className: "hot", style: "left:66.5%;top:70%;width:32.5%;height:28.5%"})); return; }
  if (kind === "unit") { if (!unit) { const {Unit} = await import("./unit.js"); if (mark !== showing) return; only("unit"); unit = new Unit(box.unit, say); } only("unit"); return unit.play(what, card.hasAttribute("data-still")); }
  const [scene3, at, pic] = solid; picture(pic); const {scene} = await import("./car.js"); if (mark !== showing) return;   // or a scene nobody waits for any more would stay on top
  const g = await (solids[scene3] ||= scene(scene3, box.three, state(at))); if (mark !== showing || !g) return;
  g.el.hidden = false; g.stage.labels.forEach(l => l.el.style.display = ""); g.el.setAttribute("aria-label", $("img", box.three).alt); box.three.classList.add("live"); g.go(at, state(at)); g.el.onpointerdown = joined ? () => assemble(g, -1) : null; if (joined) assemble(g, calm.matches ? -1 : 0);
}
const state = at => ({step: at, env: env(), usbc: mine.usbc === true, adapter: small(), ac: ac()});
/** An A–C cable and its adapters: put together and plugged in, once by itself and again on a press; a hand on it stops it.
 *  k: which moment, -1: at rest. g: the 3D, or null while there is only its picture. */
function assemble(g, k, mark = showing) {
  if (mark !== showing) return; clearTimeout(show); const rest = k < 0 || k > 3, dev = pc() ? t("노트북", "the laptop") : t("폰", "the phone"), at = ["apart", "fit", "car", "dev", "apart"][k]; if (at) g.go(at, state(at));
  const words = [t(`왼쪽 끝은 차로, 오른쪽 끝은 ${dev}으로 갑니다.`, `The left end goes to the car, the right end to ${dev}.`), small() ? t("1. 케이블 양 끝에 젠더를 끼웁니다.", "1. Put an adapter on each end of the cable.") : t("1. 케이블 C 쪽에 젠더를 끼웁니다.", "1. Put the adapter on the cable's C end."), t("2. C 쪽을 차 USB에 꽂습니다.", "2. Plug the C end into the car's USB."), t(`3. A 쪽을 ${dev}에 꽂습니다.`, `3. Plug the A end into ${dev}.`)];
  coach.hidden = false; coach.className = "coach"; coach.replaceChildren(H("span", {textContent: words[rest ? 0 : k]}), ...(g ? [H("button", {type: "button", className: "key", textContent: rest ? t("순서 보기", "Show how") : t("멈춤", "Stop"), onclick: () => assemble(g, rest ? 0 : -1)})] : []));
  if (!rest) show = setTimeout(assemble, k ? 2600 : 1800, g, k + 1, mark);
}
/** The practice speaks under the screen. Getting there only opens the way to the next practice: the tick is for the car. */
function say({text, kind, reached, way: on}) { const at = on && $(`.act[data-see="unit:${on}"]`); if (at && at !== cur) { cur = at; paint(); }   // gone on by the screen's own keys: the step follows
  coach.className = "coach" + (kind === "bad" ? " bad" : reached ? " ok" : ""); const n = next(cur), more = reached && n.dataset.see?.startsWith("unit:") ? H("button", {className: "key", type: "button", textContent: t("다음 연습", "Next"), onclick: () => go(n)}) : null; coach.replaceChildren(H("span", {textContent: text}), ...(more ? [more] : [])); }
// ---- the answers beside the step
const dialog = $("#stuck"), answers = $("#answers");
function stuck(card, id) { const ids = $$(".no a", card).filter(a => !a.dataset.if || is(a.dataset.if)).filter(a => !a.closest("[hidden]")).map(a => a.hash.slice(1)), all = ids.length ? ids : $$("#help details").map(d => d.id);
  answers.replaceChildren(...all.map(k => { const d = document.getElementById(k).cloneNode(true); d.removeAttribute("id"); d.open = k === id || all.length === 1; return d; })); $("#allhelp").parentElement.hidden = !ids.length; dialog.showModal(); dialog.scrollTop = 0; if (id) $("details[open] summary", answers)?.focus(); }
cant.onclick = () => stuck(cur); dialog.addEventListener("click", e => { if (e.target === dialog) dialog.close(); });
// ---- addresses: the older guide's too. An act, a question, a lesson or an answer has to be opened, not only scrolled to
const STEP = {codes: "a-code1", copied: "a-code1", "three-lines": "a-code1"};
export function land(hash, first) { let id; try { id = decodeURIComponent(hash.slice(1)); } catch { return false; } const e = id && document.getElementById(id); if (!e) return false;
  if (dialog.open) dialog.close();
  if (e.matches("#wall li")) { $("#wall").open = false; pick(+id.slice(1)); return land("#screens", first); }   // a screen of the details page's list
  if (/^p-(win|phone|mac|linux)$/.test(id) && !mine.env) set("env", id.slice(2));
  const card = STEP[id] ? $("#" + STEP[id]) : e.classList.contains("step") ? $$(".act", e).filter(fits).find(c => !mine.acts[c.id]) || $$(".act", e).find(fits) : id === "install" && Object.keys(mine.acts).length ? todo() : e.closest(".act"), l = e.closest(".lesson");
  if (card) { go(card, first); if (!first) return true; } if (l) teach(l); if (l || id === "first") screen(false); if (e.tagName === "DETAILS") e.open = true;
  const at = card || id === "route" ? label : ["install", "first"].includes(id) ? $("h2", e) : e; first ? settle(at) : reveal(at); return true; }
document.addEventListener("click", e => { const a = e.target.closest("a[href^='#']"); if (!a || e.defaultPrevented || e.ctrlKey || e.metaKey || e.shiftKey || a.closest("#wall")) return; const card = a.closest(".no") && a.closest(".act"); e.preventDefault(); if (card) return stuck(card, a.hash.slice(1)); if (land(a.hash)) try { history.pushState(null, "", a.hash); } catch {} });
addEventListener("popstate", () => location.hash && land(location.hash));
// ---- first steps: the app's own pictures, pressed as in the car
const lessons = $$(".lesson"), lessonBar = $("#lessons"), seen = read("first") || {}; let lesson = lessons[0], at = 0, drop = [68, 12.9];
lessons.forEach((l, k) => { lessonBar.children[k].onclick = () => teach(l); const [back, on] = $$(".turn button", l); back.onclick = () => teach(l, at - 1); on.onclick = () => forth(); });
const frames = l => $$(".frames li", l), forth = () => { const f = frames(lesson); if (at < f.length - 1) return teach(lesson, at + 1); teach(lessons[(lessons.indexOf(lesson) + 1) % lessons.length]); };
export function teach(l, i = 0, focus = true) { lesson = l; const f = frames(l); at = Math.max(0, Math.min(f.length - 1, i)); if (!at) drop = [68, 12.9]; for (const x of lessons) x.classList.toggle("on", x === l); f.forEach((x, k) => x.classList.toggle("on", k === at)); const last = at === f.length - 1; if (last) { seen[l.id] = 1; write("first", seen); }
  [...lessonBar.children].forEach((b, k) => { b.setAttribute("aria-pressed", lessons[k] === l); b.classList.toggle("been", !!seen[lessons[k].id]); });
  const [back, where, on] = $(".turn", l).children, after = lessons[lessons.indexOf(l) + 1]; back.disabled = !at; where.textContent = `${at + 1}/${f.length}`; on.textContent = last ? after ? $("h3", after).textContent : t("처음부터", "From the start") : f[at].dataset.next || t("다음", "Next"); on.classList.toggle("lit", !!f[at].dataset.next || last && !!after);
  if (part === "first") screen(focus); }
function screen(focus) { const li = frames(lesson)[at], d = li.dataset, img = $("img", li), pos = v => { const [x, y, w, h] = v.split(","); return `left:${x}%;top:${y}%;width:${w}%;height:${h}%`; }, free = d.do === "drag" || d.do === "drop";
  const base = H("img", {src: free ? homeSrc : img.src, alt: img.alt}); let hot;
  if (d.at) { hot = H("button", {type: "button", className: "hot", style: pos(d.at), "aria-label": d.name}); if (d.do === "hold") { let to; const up = () => { clearTimeout(to); hot.classList.remove("hold"); }; const down = e => { if (e.repeat || e.key && e.key !== " " && e.key !== "Enter") return; e.preventDefault(); hot.classList.add("hold"); to = setTimeout(forth, 600); }; hot.onpointerdown = hot.onkeydown = down; hot.onpointerup = hot.onpointerleave = hot.onkeyup = hot.onblur = up; hot.oncontextmenu = e => e.preventDefault(); hot.style.touchAction = "none"; } else hot.onclick = forth; }
  if (free) { hot = H("button", {type: "button", className: "fl", style: `left:${drop[0]}%;top:${drop[1]}%;position:absolute;padding:0`, "aria-label": d.name}, H("img", {src: img.src.replace(/float_(map|moved)(\.en)?\.webp$/, "window$2.webp"), alt: "", draggable: false}));
    if (window.I30_KIT) hot.firstChild.src = window.I30_KIT[`first/window${EN ? ".en" : ""}.webp`]; if (d.do === "drop") hot.onclick = forth; else { let p; const put = (x, y) => { drop = [Math.max(0, Math.min(69, x)), Math.max(0, Math.min(73, y))]; hot.style.left = drop[0] + "%"; hot.style.top = drop[1] + "%"; }, from = [...drop], far = () => Math.abs(drop[0] - from[0]) + Math.abs(drop[1] - from[1]) > 8;
      hot.onpointerdown = e => { p = [e.clientX, e.clientY, ...drop]; hot.setPointerCapture(e.pointerId); e.preventDefault(); }; hot.onpointermove = e => { if (!p) return; const r = box.frame.getBoundingClientRect(); put(p[2] + (e.clientX - p[0]) / r.width * 100, p[3] + (e.clientY - p[1]) / r.height * 100); }; hot.onpointerup = () => { if (!p) return; p = null; far() ? forth() : put(...from); }; hot.onpointercancel = () => { p = null; put(...from); };
      hot.onkeydown = e => { const v = {ArrowLeft: [-5, 0], ArrowRight: [5, 0], ArrowUp: [0, -5], ArrowDown: [0, 5]}[e.key]; if (v) { e.preventDefault(); put(drop[0] + v[0], drop[1] + v[1]); if (far()) forth(); } }; } }
  const rows = d.list?.split(";"), over = rows ? H("div", {className: "list", role: "group", "aria-label": rows[0]}, H("div", {}, H("b", {textContent: rows[0]}), ...rows.slice(1).map(r => r[0] === "*" ? hot = H("button", {type: "button", className: "hot", textContent: r.slice(1), onclick: forth}) : H("span", {textContent: r})))) : null;
  coach.hidden = false; coach.className = "coach" + (hot ? "" : " ok"); coach.replaceChildren(H("span", {textContent: $("p", li).textContent}));   // said where the practice says it: right under the screen
  const had = box.frame.contains(document.activeElement); box.frame.replaceChildren(base, ...(over ? [over] : hot ? [hot] : [])); if (focus && had) hot?.focus({preventScroll: true}); }
teach(lesson, 0, false);
// ---- the page tells what is being read
const doing = () => document.body.classList.toggle("doing", part === "install" && !move.hidden && label.getBoundingClientRect().top < innerHeight * .72); addEventListener("scroll", doing, {passive: true}); addEventListener("resize", doing);
onpart(id => { if (id === "install") see(cur); else if (id === "first") { showing++; if (tour.slot === S.scr) tour.into(null); only("frame"); look(S, "screen"); screen(false); } else if (tour.slot === S.scr) tour.into(null); doing(); });
new IntersectionObserver((es, o) => { if (es.at(-1).isIntersecting) { o.disconnect(); import("./car.js").then(m => m.warm()); } }, {rootMargin: "400px"}).observe($("#install"));   // the car may have no network: get everything of the way at once
{ const y = $$("#a-pass .codes div")[new Date().getFullYear() - 2026]; if (y) y.className = "is"; }
$("#send").onclick = async () => { const url = location.href.split(/[?#]/)[0] + "#dl", out = $("#sent"); try { if (navigator.share && matchMedia("(pointer:coarse)").matches) await navigator.share({title: document.title, url}); else { await navigator.clipboard.writeText(url); out.textContent = t("주소를 복사했습니다.", "Address copied."); } } catch (e) { if (e.name !== "AbortError") out.textContent = url; } };
suit(); if (Object.keys(mine.acts).some(k => k[1] === "-" && k[0] === "a")) for (const a of $$('.spot.lit, .go0 .lit')) a.textContent = t("이어서 설치", "Continue");
document.documentElement.className = "js";   // also after the page gave up waiting for this file (build.py STEPS)
go(todo(), true); if (location.hash) land(location.hash, true);
export const api = {go: id => go(document.getElementById(id)), land, teach: (id, i) => teach(document.getElementById(id), i), get unit() { return unit; }, get cur() { return cur.id; }, cards: () => list().map(c => c.id), mine};
