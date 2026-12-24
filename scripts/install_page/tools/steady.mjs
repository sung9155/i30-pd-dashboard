// Does anything in sight move while the rest is still arriving? Slow internet, reading straight down.
// node steady.mjs <w>x<h>[,<w>x<h>…] [ko|en]
import {open, sleep} from "./cdp.mjs"; import {serve, ROOT} from "./serve.mjs";
const [sizes = "390x844,820x1180,1280x800", lang = "ko"] = process.argv.slice(2), x = lang === "ko" ? "" : ".en", s = await serve(ROOT + "docs/install", 0); let bad = 0;
const WATCH = `window.__s=[];new PerformanceObserver(l=>{for(const e of l.getEntries())__s.push([e.value,Math.round(e.startTime)+" ms at "+(scrollY|0)+": "+e.sources.slice(0,3).map(o=>(o.node&&(o.node.id||o.node.className||o.node.nodeName)||"?")+" "+Math.round(o.previousRect.y)+">"+Math.round(o.currentRect.y)+" h"+Math.round(o.previousRect.height)+">"+Math.round(o.currentRect.height)).join("; ")])}).observe({type:"layout-shift",buffered:true})`;
await Promise.all(sizes.split(",").map(async z => { const [w, h] = z.split("x").map(Number);
  for (const page of ["index", "details"]) { const p = await open({width: w, height: h, mobile: w < 700, calm: true, args: ["--use-angle=swiftshader", "--enable-unsafe-swiftshader"]});
    await p.cdp("Network.setBypassServiceWorker", {bypass: true}); await p.cdp("Network.emulateNetworkConditions", {offline: false, latency: 150, downloadThroughput: 200000, uploadThroughput: 90000});
    await p.cdp("Page.addScriptToEvaluateOnNewDocument", {source: WATCH}); await p.goto(`http://127.0.0.1:${s.address().port}/${page}${x}.html`, 200);
    for (let i = 0; i < 24; i++) { await p.js("scrollBy(0,innerHeight*.8)"); await sleep(220); } await sleep(1500);
    const r = await p.js("__s"), sum = r.reduce((a, b) => a + b[0], 0); console.log(z, lang, page, "moved", sum.toFixed(3)); if (sum > .05) { bad++; for (const [v, l] of r.sort((a, b) => b[0] - a[0]).slice(0, 3)) console.log("   ", v.toFixed(3), l); } await p.close(); } }));
s.close(); console.log(bad ? bad + " to look at" : "steady"); process.exit(bad ? 1 : 0);
