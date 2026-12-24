// Stills of the screens from the app's own renderer (12:00, 12345 km), Korean and, where it looks different, English.
// node stills.mjs [part of parts] [screen[:look] ...]   e.g. "1/3" draws the first third of kit/screens.js
import fs from "node:fs"; import {open} from "./cdp.mjs"; import {serve, ROOT} from "./serve.mjs";
const K = ROOT + "docs/install/kit/", s = await serve(ROOT, 0), u = `http://127.0.0.1:${s.address().port}/`;
const p = await open({width: 820, height: 520}); await p.cdp("Page.addScriptToEvaluateOnNewDocument", {source: "{const D=Date,t=new D(2026,11,24,12,0,0).getTime();window.Date=class extends D{constructor(...a){a.length?super(...a):super(t)}static now(){return t}}}"});
const args = process.argv.slice(2), [, a, b] = args[0]?.match(/^(\d+)\/(\d+)$/) || [, 1, 1]; if (args[0]?.includes("/")) args.shift();
fs.mkdirSync(K + "still", {recursive: true}); fs.mkdirSync(K + "big", {recursive: true});
const draw = async lang => { await p.goto(u + "scripts/install_page/tools/blank.html?" + lang, 100);
  let all = args.map(x => x.split(":").map(Number)); if (!all.length) all = JSON.parse(await p.js(`import("/docs/install/kit/screens.js").then(m=>JSON.stringify(m.SCREENS.map(s=>[s.n])))`)); all = all.filter((_, i) => i % b === a - 1);
  await p.js(`(async()=>{const {load,Live}=await import("/docs/install/kit/live.js");window.D=await load("${lang}");const l=window.L=new Live(document.getElementById("c"));l.fit()})()`); const out = {};
  for (const [n, look] of all) out[n + (look >= 0 ? "_" + look : "")] = await p.js(`(async()=>{await L.screen(${n}${look >= 0 ? "," + look : ""});L.t0=performance.now();L.drive=new (L.drive.constructor)();for(let i=0;i<${n === 19 || n === 38 ? 300 : 330};i++){L.drive.auto();L.drive.step(.02);if(i%4===0){L.t0-=80;L.feed(L.now())}}L.frame();await new Promise(r=>setTimeout(r,120));L.t0-=2500;L.feed(L.now());L.frame();
    const cut=(w,h,q,t="image/webp")=>{const c=document.createElement("canvas");c.width=w;c.height=h;const g=c.getContext("2d");g.imageSmoothingQuality="high";g.drawImage(L.canvas,0,0,w,h);return t?c.toDataURL(t,q).split(",")[1]:g.getImageData(0,0,w,h).data};const px=cut(200,120,1,null);let h="";for(let i=0;i<px.length;i+=4)h+=String.fromCharCode(33+((px[i]*2+px[i+1]*5+px[i+2])>>6));
    return {small:cut(400,240,.74),big:cut(800,480,.8),px:h,name:D.name(${n}),desc:D.desc(${n}),state:[L.drive.rpm|0,L.drive.kmh|0]}})()`); return out; };
const ko = await draw("ko"), en = await draw("en");
for (const id in ko) { const save = (o, x) => { fs.writeFileSync(K + `still/${id}${x}.webp`, Buffer.from(o.small, "base64")); fs.writeFileSync(K + `big/${id}${x}.webp`, Buffer.from(o.big, "base64")); }; save(ko[id], "");
  let d = 0; for (let i = 0; i < ko[id].px.length; i++) if (Math.abs(ko[id].px.charCodeAt(i) - en[id].px.charCodeAt(i)) > 1) d++; const differs = d > 24; if (differs) save(en[id], ".en"); else for (const f of ["still", "big"]) fs.rmSync(K + `${f}/${id}.en.webp`, {force: true});
  console.log(id, ko[id].name, "|", en[id].name, "|", ko[id].desc, "|", en[id].desc, "|", ko[id].state.join(" "), "| diff", d, differs ? "EN" : ""); }
if (p.errs.length) console.log(p.errs); await p.close(); s.close();
