// The car's own screens drawn by kit/unit.js, as pictures: pic/home and pic/myapps bare, way/* with the place to press marked, for
// pages without scripts. node units.mjs
import fs from "node:fs"; import {open} from "./cdp.mjs"; import {serve, ROOT} from "./serve.mjs";
const K = ROOT + "docs/install/kit/", s = await serve(ROOT, 0), p = await open({width: 800, height: 520, dpr: 1, mobile: false, calm: true}); fs.mkdirSync(K + "way", {recursive: true});
const shot = f => p.shot(K + f + ".webp", {x: 0, y: 0, width: 800, height: 480}, "webp");
for (const [q, x] of [["", ""], ["?en", ".en"]]) { await p.goto(`http://127.0.0.1:${s.address().port}/scripts/install_page/tools/unit.html${q}`, 300);
  await p.js(`U.quiet=true;U.go("home")`); await shot("pic/home" + x); await p.js(`U.shown=true;U.go("hub")`); await shot("pic/myapps" + x); await p.js(`U.quiet=false;U.shown=false`);
  for (const w of ["open", "taps", "pass", "fact", "code1", "button", "edge"]) { await p.js(`U.play("${w}")`); await shot("way/" + w + x); } }
if (p.errs.length) console.log(p.errs); await p.close(); s.close();
