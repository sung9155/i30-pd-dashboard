// kit/pic/*.webp: the 3D car parts (guide3d.js, seen by kit/car.js) as pictures, for devices without WebGL, pages without scripts and
// the moment before the 3D is there. node solid.mjs [out dir] [name ...]
import {open, sleep} from "./cdp.mjs"; import {serve, ROOT} from "./serve.mjs";
const only = process.argv.slice(3), out = process.argv[2] || ROOT + "docs/install/kit/pic", s = await serve(ROOT, 0), p = await open({width: 1000, height: 600, dpr: 1, mobile: false, calm: true, args: ["--use-angle=swiftshader", "--enable-unsafe-swiftshader", "--ignore-gpu-blocklist"]});
const WANT = {cable: ["cable", {step: "all"}], adapter: ["cable", {step: "ad", adapter: true, usbc: true}], port: ["connect", {step: "port"}], plug: ["connect", {step: "car"}], laptop: ["connect", {step: "dev", env: "win"}], phone: ["connect", {step: "dev", env: "phone", adapter: true}], finish: ["finish", {step: "out"}]};
for (const [name, [kind, state]] of Object.entries(WANT).filter(([n]) => !only.length || only.includes(n))) { await p.goto(`http://127.0.0.1:${s.address().port}/scripts/install_page/tools/car.html`, 300);
  await p.js(`(async()=>{B.style.background="radial-gradient(#6f7d8c,#39424c)";const g=await S("${kind}",B,${JSON.stringify(state)});await new Promise(r=>setTimeout(r,500));g.go("${state.step}",${JSON.stringify(state)});await new Promise(r=>setTimeout(r,1500));document.querySelectorAll(".lab").forEach(e=>e.remove());})()`); await sleep(200);
  await p.shot(`${out}/${name}.webp`, null, "webp"); console.log(name, p.errs.join(" ")); }
await p.close(); s.close();
