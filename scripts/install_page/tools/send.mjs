// Opening Factory Test and the three lines in one go, touched as on a phone, on the whole page. The visitor may press the page's "next"
// between them or just keep typing: SEND always answers, and the step beside the screen follows. node send.mjs [ko|en] [address of a published page]
import assert from "node:assert"; import {open, sleep} from "./cdp.mjs"; import {serve, ROOT} from "./serve.mjs";
const [lang = "ko", site] = process.argv.slice(2), en = lang === "en", s = site ? null : await serve(ROOT + "docs/install", 0), base = site || `http://127.0.0.1:${s.address().port}/`;
const p = await open({width: 390, height: 844, mobile: true}), R = "PAGE.unit.host.shadowRoot";
const until = async (x, what) => { for (let i = 0; i < 100; i++) { if (await p.js(x)) return; await sleep(100); } throw new Error("never: " + what); };
const touch = async e => { const [x, y, hit] = await p.js(`(()=>{const e=${e},r=e.getBoundingClientRect(),x=r.left+r.width/2,y=r.top+r.height/2;let t=document.elementFromPoint(x,y);while(t?.shadowRoot){const i=t.shadowRoot.elementFromPoint(x,y);if(!i||i===t)break;t=i}return [x,y,!!t&&e.contains(t)]})()`); assert(hit, "covered or outside the window: " + e);
  await p.cdp("Input.dispatchTouchEvent", {type: "touchStart", touchPoints: [{x, y}]}); await p.cdp("Input.dispatchTouchEvent", {type: "touchEnd", touchPoints: []}); await sleep(40); };
const key = a => touch(`${R}.querySelector('[data-a="${a}"]')`), lit = () => p.js(`${R}.querySelector(".t")?.dataset.a`), now = () => p.js(`({cur:PAGE.cur,buf:PAGE.unit.buf,cls:document.querySelector("#coach").className,say:document.querySelector("#coach span").textContent,next:!!document.querySelector("#coach button")})`);
/** The lit keys up to SEND, and SEND. */
const line = async () => { for (let i = 0; i < 40; i++) { const a = await lit(); await key(a); if (a === "send") return now(); } throw new Error("SEND never lit"); };
const sent = (r, n, what) => { assert.equal(r.cur, "a-code" + n, what); assert.equal(r.buf.toUpperCase(), ["0A 01", "65 01", "0A 02"][n - 1], what); assert.match(r.cls, /ok/, what); assert.match(r.say, en ? /^Sent\./ : /^보냈습니다/, what); assert.equal(r.next, n < 3, what); };
for (const next of [false, true]) {
  const what = next ? "with next" : "without next"; await p.goto("about:blank", 0); await p.goto(`${base}index${en ? ".en" : ""}.html#a-fact`, 300); await until(`window.PAGE?.unit?.at==="eng"&&PAGE.cur==="a-fact"`, "the practice"); await sleep(900);
  assert.equal(await lit(), "e5"); await key("e5"); assert.equal((await now()).cur, "a-fact"); await key("enter"); assert.match((await now()).cls, /bad/, "the keyboard's own OK");
  sent(await line(), 1, what);
  if (!next) { const g = await p.js(`(()=>{const b=${R}.querySelector('[data-a="send"]'),r=b.getBoundingClientRect();b.classList.add("t");const c=getComputedStyle(b,"::before"),v=[parseFloat(c.width)+10,r.width/PAGE.unit.k];b.classList.remove("t");return v})()`); assert(Math.abs(g[0] - g[1]) < 14, "the frame is SEND's alone: " + g); }
  await key("send"); let r = await now(); assert.match(r.say, en ? /Delete all/ : /모두 지웁니다/, "SEND again"); assert(r.next); 
  for (const n of [2, 3]) { if (next) { await touch(`document.querySelector("#coach button")`); await sleep(900); assert.equal((await now()).cur, "a-code" + n); } sent(await line(), n, what); }
  await key("send"); assert.match((await now()).say, en ? /^All three/ : /^세 줄을 모두/, "SEND after the last");
  await touch(`document.querySelector("#done")`); assert(!(await now()).cur.startsWith("a-code"), "done goes on to the cable");
}
assert.deepEqual(p.errs, []); console.log("send ok", lang); await p.close(); s?.close(); process.exit(0);
