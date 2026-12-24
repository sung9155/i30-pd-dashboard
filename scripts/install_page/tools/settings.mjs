// The settings on the details page, pressed the way a reader does: node settings.mjs <w>x<h> [ko|en]
// Every place on the picture, every key and every #set- address has to end on the tab it names, with that tab's picture and words.
import assert from "node:assert"; import {open} from "./cdp.mjs"; import {serve, ROOT} from "./serve.mjs";
const [size = "390x844", lang = "ko"] = process.argv.slice(2), [w, h] = size.split("x").map(Number), page = lang === "ko" ? "details.html" : "details.en.html";
const s = await serve(ROOT + "docs/install", 0), base = `http://127.0.0.1:${s.address().port}/`, p = await open({width: w, height: h}); await p.goto(base + page, 900);
const now = () => p.js(`(()=>{const o=[...document.querySelectorAll(".pane")].filter(x=>!x.hidden&&!x.closest(".set").hidden);return {n:o.length,id:o[0]?.dataset.p,same:o[0]?.querySelector("img").src===document.querySelector("#head img").src,seen:o[0]?.getBoundingClientRect().height>40,on:[...document.querySelectorAll("#setkeys [aria-pressed=true]")].length}})()`);
const ok = async (want, how) => { const r = await now(); assert(r.n === 1 && r.id === want && r.same && r.seen && r.on === 1, `${how}: wanted ${want}, got ${JSON.stringify(r)}`); };
const all = await p.js(`[...document.querySelectorAll(".pane")].map(x=>({id:x.dataset.p,set:x.closest(".set").id,go:(x.dataset.go||"").split(";").filter(Boolean).map(g=>g.split(":")[0]),first:x.closest(".set").querySelector(".pane")===x}))`);
const tops = all.filter(a => a.first); let n = 0;
// a real press on the picture, not el.click(): what lies on top there is what counts
const press = async i => { const at = await p.js(`(()=>{const b=document.querySelectorAll("#hots button")[${i}];b.scrollIntoView({block:"center",behavior:"instant"});const r=b.getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2,r.width,r.height]})()`); await p.tap(at[0], at[1]); n++; return at; };
const goto = async a => { await p.js(`document.querySelectorAll("#setkeys .key")[${tops.findIndex(t => t.set === a.set)}].click()`); if (!a.first) await p.js(`[...document.querySelectorAll("#${a.set} .keys.sub .key")][${all.filter(x => x.set === a.set).indexOf(a)}].click()`); await ok(a.id, "keys to " + a.id); };
for (const a of all) { await goto(a);
  for (let g = 0; g < a.go.length; g++) { await goto(a); await press(tops.length + g); await ok(a.go[g], `${a.id}: place ${g + 1} on the picture`); } }
await goto(all[0]); for (let i = tops.length - 1; i >= 0; i--) { await press(i); await ok(tops[i].id, `row ${i + 1} of the picture's left column`); }
// the keyboard reaches every key and shows where it is
await p.js(`document.querySelector("#setkeys .key").focus()`); for (let i = 1; i < tops.length; i++) { await p.key("Tab"); await p.key("Enter"); await ok(tops[i].id, "Tab and Enter to row " + (i + 1)); }
for (const t of tops) { await p.js(`location.hash="${t.set}"`); await new Promise(r => setTimeout(r, 60)); await ok(t.id, "#" + t.set); }
const back = all.filter(a => !a.first && !all.some(b => b.go.includes(a.id))).map(a => a.id); if (back.length) console.log("only by the keys below the picture:", back.join(" "));
console.log(`${size} ${lang}: ${all.length} tabs, ${n} presses on the pictures, ${tops.length} keys and addresses: all end where they say`); if (p.errs.length) throw new Error(p.errs[0]); await p.close(); s.close();
