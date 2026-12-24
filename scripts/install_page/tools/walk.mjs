// Goes the whole way as a visitor does: real presses on what is on the screen, by its words, every practice included. It stops at
// what is missing and tells what was out of the window, covered or too small to press.
// node walk.mjs <w>x<h>[d][c] <win|mac|linux|phone> [ko|en] [folder for the pictures]
import {open, sleep} from "./cdp.mjs"; import {serve, ROOT} from "./serve.mjs"; import fs from "node:fs";
const [size, env, lang = "ko", dir] = process.argv.slice(2), [, w, h, f] = size.match(/(\d+)x(\d+)([dc]*)/), s = await serve(ROOT + "docs/install", 0), en = lang === "en", T = (ko, e) => en ? e : ko;
const p = await open({width: +w, height: +h, dpr: 1, mobile: +w < 700, dark: f.includes("d"), calm: f.includes("c"), args: ["--use-angle=swiftshader", "--enable-unsafe-swiftshader", "--ignore-gpu-blocklist"]});
await p.cdp("Page.addScriptToEvaluateOnNewDocument", {source: "{const D=Date,o=D.now(),t=new D(2026,11,24,12,0,0).getTime()-o;window.Date=class extends D{constructor(...a){a.length?super(...a):super(D.now()+t)}static now(){return D.now()+t}}}"});
await p.goto(`http://127.0.0.1:${s.address().port}/index${en ? ".en" : ""}.html`, 1200); if (dir) fs.mkdirSync(dir, {recursive: true});
await p.js(`window.__f=q=>{const vis=e=>{const r=e.getBoundingClientRect();return r.width>3&&r.height>3&&e.checkVisibility({visibilityProperty:true})},t=e=>(e.innerText||e.getAttribute("aria-label")||"").replace(/\\s+/g," ").trim();if(q==="unit")return PAGE.unit?.host.shadowRoot.querySelector(".t");if(q.startsWith("css:"))return [...document.querySelectorAll(q.slice(4))].find(vis);const all=[...document.querySelectorAll("button,a,summary,label")].filter(vis);return all.find(e=>t(e)===q)||all.find(e=>t(e).startsWith(q))};
window.__at=q=>{const e=__f(q);if(!e)return null;const r=e.getBoundingClientRect(),x=r.left+r.width/2,y=r.top+r.height/2;let t=document.elementFromPoint(x,y);while(t?.shadowRoot){const i=t.shadowRoot.elementFromPoint(x,y);if(!i||i===t)break;t=i}return {x,y,w:r.width,h:r.height,hit:!!t&&(e===t||e.contains(t)||t.contains(e)),by:t?t.tagName+"#"+t.id+"."+t.className:"nothing",in:y>0&&y<innerHeight&&x>0&&x<innerWidth}};0`);
let n = 0, stuck = 0; const notes = [], act = () => p.js("PAGE.cur"), shot = async name => dir && p.shot(`${dir}/${String(++n).padStart(2, "0")}_${name}.png`);
async function tap(q, wait = 350) {
  let r = await p.js(`__at(${JSON.stringify(q)})`); for (let i = 0; i < 20 && !r; i++) { await sleep(100); r = await p.js(`__at(${JSON.stringify(q)})`); } if (!r) { notes.push(`[${await act()}] missing: ${q}`); stuck++; return false; }
  for (let i = 0; i < 15 && !(r.in && r.hit); i++) { await sleep(100); r = await p.js(`__at(${JSON.stringify(q)})`) || r; }   // still scrolling
  if (!r.in || !r.hit) { notes.push(`[${await act()}] ${r.in ? "covered by " + r.by : "outside the window"}: ${q}`); await p.js(`{const e=__f(${JSON.stringify(q)});(e.getRootNode().host||e).scrollIntoView({block:"center",behavior:"instant"})}`); await sleep(200); r = await p.js(`__at(${JSON.stringify(q)})`); }
  if (q !== "unit" && (r.h < 43.5 || r.w < 43.5)) notes.push(`[${await act()}] small ${r.w | 0}x${r.h | 0}: ${q}`);
  await p.tap(r.x, r.y); if (wait) await sleep(wait); return true;
}
const t0 = Date.now(); await shot("top"); if (+w < 900) await tap("css:.spot.lit", 1300); else await tap("css:.go0 .lit", 1300);
await tap(T("처음 설치", "First install")); await shot("q-nav"); await tap(T("네, 비슷합니다", "Yes, like this")); await shot("q-car"); await tap(T("i30 1.6 터보 DCT", "i30 1.6 turbo DCT")); await sleep(500); await shot("q-env");
await tap({win: T("윈도우 노트북", "Windows laptop"), mac: T("맥", "Mac"), linux: T("리눅스", "Linux"), phone: T("안드로이드 폰", "Android phone")}[env]); if (env !== "phone") { await shot("q-usb"); await tap(env === "mac" ? T("작은 타원형만", "Small ovals") : T("넓적한 구멍", "A wide one")); } await sleep(500); await shot("q-bring"); await tap(T("다 챙겼어요", "Got them"), 700);
const seen = []; for (let k = 0; k < 40; k++) {
  const id = await act(); if (id === "fin" || seen.includes(id)) break; seen.push(id); await sleep(250);
  const look = await p.js(`(()=>{const r=e=>{const b=e.getBoundingClientRect();return [Math.round(b.top),Math.round(b.bottom)]},c=document.getElementById(${JSON.stringify(id)}),st=document.querySelectorAll(".stage")[1].getBoundingClientRect(),h=c.querySelector("h3,h4"),d=c.querySelector(".do"),v=[...c.querySelectorAll(".do")].find(e=>e.checkVisibility())||d,b=document.querySelector("#done"),k=innerWidth<900&&innerHeight>500?st.bottom:66;return {head:!!h&&r(h)[0]>=k-1&&r(h)[1]<=innerHeight,todo:!!v&&r(v)[0]<innerHeight-60,done:!b.hidden&&r(b)[1]<=innerHeight&&r(b)[0]>0,stage:Math.round(st.height),see:c.dataset.see}})()`);
  for (const [k, v] of Object.entries(look)) if (v === false) notes.push(`[${id}] not in the window: ${k}`);
  if (look.see.startsWith("unit") && !await p.js(`document.getElementById("${id}").hasAttribute("data-still")`)) {
    const from = await p.js("PAGE.unit?.at"); let i = 0; for (; i < 60; i++) { if (await p.js(`document.querySelector("#coach").classList.contains("ok")`)) break; if (!await tap("unit", 45)) break; } if (i === 60) { notes.push(`[${id}] the practice does not end`); stuck++; } await sleep(150); const say = await p.js(`document.querySelector("#coach").innerText.replace(/\\n/g," | ")`); console.log(`  ${id}: ${from} -> ${await p.js("PAGE.unit.at")}, ${i} presses, "${say}"`); }
  await sleep(id === "a-cable" || look.see.match(/port|car|dev|finish|ad/) ? 900 : 250); await shot(id); if (!await tap(T("했어요", "Done"), 350)) break;
}
await sleep(700); await shot("fin"); console.log(size, env, lang, "acts:", seen.join(" "), "| ends at", await act(), "|", ((Date.now() - t0) / 1000).toFixed(0) + " s");
console.log(notes.length ? notes.join("\n") : "nothing in the way"); if (p.errs.length) console.log("errors", p.errs.slice(0, 4)); const bad = p.logs.filter(l => l.startsWith("error") && !l.includes("favicon")); if (bad.length) console.log(bad.slice(0, 4)); const wide = await p.js("document.documentElement.scrollWidth-innerWidth"); if (wide > 0) console.log("wider than the window by", wide);
const end = await act(); await p.close(); s.close(); process.exit(end === "fin" && !stuck && !p.errs.length ? 0 : 1);
