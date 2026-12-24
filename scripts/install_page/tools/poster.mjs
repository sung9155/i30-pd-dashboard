// The car's centre console from the front (the 3D parts of guide3d.js), as one big picture with a clear background: node poster.mjs <out.png>
// tools/console.py cuts it into the page's pictures. Prints where its parts are (0..1), for the places in src/page.css.
import fs from "node:fs"; import {open, sleep} from "./cdp.mjs"; import {serve, ROOT} from "./serve.mjs";
const s = await serve(ROOT, 0), p = await open({width: 2600, height: 1300, dpr: 2, mobile: false, args: ["--use-angle=swiftshader", "--enable-unsafe-swiftshader", "--ignore-gpu-blocklist"]}); await p.goto(`http://127.0.0.1:${s.address().port}/scripts/install_page/tools/car.html`, 300);
const r = await p.js(`(async()=>{const g=window.G=await S("finish",B,{step:"out"}),st=g.stage,car=C(g);await new Promise(r=>setTimeout(r,300));st.go({cam:{t:[0,23.4,-2],yaw:.3,pitch:.09,d:107,fit:1},val:{car:1}},true);
for(const o of st.scene.children)if(o!==car&&(o.type==="Group"||(o.type==="Mesh"&&o.geometry.type!=="PlaneGeometry")))o.visible=false;
car.userData.screen.userData.paint((x,w,h)=>{x.fillStyle="#000";x.fillRect(0,0,w,h)});st.draw();
const V=st.scene.position.constructor,at=(x,y,z)=>{const q=car.localToWorld(new V(x,y,z)).project(st.cam);return[+((q.x+1)/2).toFixed(4),+((1-q.y)/2).toFixed(4)]};const w=car.userData.port.getWorldPosition(new V()).project(st.cam);
return {screen:R(g).map(a=>a.map(v=>+v.toFixed(4))),hazard:at(0,28.4,-2),port:[+((w.x+1)/2).toFixed(4),+((1-w.y)/2).toFixed(4)],shift:at(0,13,14),size:[st.c.width,st.c.height]}})()`);
console.log(JSON.stringify(r)); await sleep(100);
fs.writeFileSync(process.argv[2], Buffer.from(await p.js("(G.stage.draw(),G.el.toDataURL('image/png').split(',')[1])"), "base64"));
if (p.errs.length) console.log(p.errs); await p.close(); s.close();
