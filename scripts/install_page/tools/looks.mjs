// Every look of every screen, pressed by its button: the renderer gets the app's own number for it, the button shows it, the dial above stays put,
// a tap on the screen comes round to the first, and a screen with one look says how to go on. node looks.mjs 390x844 ko
import {open, sleep} from "./cdp.mjs"; import {serve, ROOT} from "./serve.mjs";
const [size = "390x844", lang = "ko"] = process.argv.slice(2), [width, height] = size.split("x").map(Number), s = await serve(ROOT + "docs/install", 0);
const p = await open({width, height, mobile: width < 700, calm: true}); await p.goto(`http://127.0.0.1:${s.address().port}/index${lang === "en" ? ".en" : ""}.html`, 1200);
await p.js(`document.querySelector("#screens").scrollIntoView({behavior:"instant"});PAGE.pick(8)`); for (let i = 0; i < 100 && !await p.js("!!PAGE.tour.live"); i++) await sleep(100);
const [bad, n] = await p.js(`(async()=>{const T=PAGE.tour,L=T.live,{SCREENS}=await import("./kit/screens.js"),row=document.querySelector("#looks"),dial=document.querySelector("#dial"),y=dial.offsetTop,bad=[],nap=ms=>new Promise(r=>setTimeout(r,ms)),keys=()=>[...row.querySelectorAll("button")];
  let n=0,got;const draw=L.screen.bind(L);L.screen=(...a)=>{got=a.join();return draw(...a)};
  for(const s of SCREENS){await PAGE.pick(s.n);await nap(40);const k=(s.looks||[]).length;if(dial.offsetTop!==y)bad.push(s.name+": the dial moved");if(keys().length!==k||!k!==!!row.querySelector("p"))bad.push(s.name+": "+keys().length+" buttons for "+k+" looks");
    for(let i=0;i<k;i++,n++){keys()[i].click();await nap(30);const want=[s.n,s.at?s.at[i]:i].join();if(got!==want)bad.push(s.name+": asked for "+got+", not "+want);if(keys().findIndex(b=>b.getAttribute("aria-pressed")==="true")!==i)bad.push(s.name+": button "+i+" does not show")}
    if(k){T.nextLook();await nap(30);if(T.look)bad.push(s.name+": does not come round")}}
  return [bad,n]})()`);
bad.push(...p.errs); console.log(size, lang, bad.length ? bad : `${n} looks, all answer`); await p.close(); s.close(); process.exit(bad.length ? 1 : 0);
