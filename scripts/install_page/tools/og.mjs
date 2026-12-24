// The link preview (docs/install/img/og.png, og.en.png): the opening with the dashboard on, set for 1200x630. node og.mjs [out folder]
import {open, sleep} from "./cdp.mjs"; import {serve, ROOT} from "./serve.mjs"; import {execFileSync} from "node:child_process";
const out = process.argv[2] || ROOT + "docs/install/img", s = await serve(ROOT + "docs/install", 0), port = s.address().port;
const CSS = `.dock,.tongue,.go0,.spot,.tip,.tohome,.say p,.skip{display:none!important}.hero{--u:33.6px!important;--top:24px!important;height:630px!important}.hero .car{left:calc(50vw - 49.4*var(--u))!important;animation:none!important}.say{position:absolute!important;inset:0 0 auto;padding:0!important;text-align:center;width:auto!important;max-width:none!important}.say h1{font-size:60px!important;line-height:120px!important;white-space:nowrap}.say br{display:none}`;
await Promise.all([["index.html", "og"], ["index.en.html", "og.en"]].map(async ([page, name]) => {
  const p = await open({width: 1200, height: 630, dpr: 1, mobile: false, calm: true});
  await p.cdp("Page.addScriptToEvaluateOnNewDocument", {source: "{const D=Date,o=D.now(),t=new D(2026,11,24,12,0,0).getTime()-o;window.Date=class extends D{constructor(...a){a.length?super(...a):super(D.now()+t)}static now(){return D.now()+t}}}"});
  await p.goto(`http://127.0.0.1:${port}/${page}`, 900);
  await p.js(`(async()=>{document.head.append(Object.assign(document.createElement("style"),{textContent:${JSON.stringify(CSS)}}));const h=document.querySelector(".say h1");h.innerHTML=h.innerHTML.replace(/<br>/," ");document.querySelector("#scr0 .edge").click();for(let i=0;i<60&&!PAGE.tour.live;i++)await new Promise(r=>setTimeout(r,100));PAGE.tour.live.fit()})()`);
  await sleep(3500); await p.shot(`${out}/${name}.png`); if (p.errs.length) console.log(page, p.errs); await p.close(); }));
s.close();
execFileSync("python", ["-I", "-c", "import sys\nfrom PIL import Image\nfor f in sys.argv[1:]:\n Image.open(f).convert('RGB').quantize(256,method=Image.Quantize.MAXCOVERAGE,dither=Image.Dither.FLOYDSTEINBERG).save(f,optimize=True)", `${out}/og.png`, `${out}/og.en.png`], {stdio: "inherit"});
