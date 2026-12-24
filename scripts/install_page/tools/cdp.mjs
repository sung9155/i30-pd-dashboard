// Headless Chrome (muted, own throwaway profile) over the devtools protocol. open({width,height,dpr,mobile,dark,calm}) -> page helpers.
import {spawn} from "node:child_process"; import fs from "node:fs"; import os from "node:os"; import path from "node:path"; import net from "node:net";
process.setMaxListeners(0);   // one per browser opened
export const sleep = ms => new Promise(r => setTimeout(r, ms));
const free = () => new Promise(r => { const s = net.createServer().listen(0, "127.0.0.1", () => { const p = s.address().port; s.close(() => r(p)); }); });
export async function open(o = {}) {
  const port = await free(), prof = fs.mkdtempSync(path.join(os.tmpdir(), "i30shot-"));
  const ch = spawn("C:/Program Files/Google/Chrome/Application/chrome.exe", ["--headless=new", "--mute-audio", "--no-first-run", "--disable-component-update", "--disable-background-networking", "--remote-debugging-port=" + port, "--user-data-dir=" + prof, ...(o.bars ? [] : ["--hide-scrollbars"]), ...(o.args || []), "about:blank"], {stdio: "ignore", env: {...process.env, TEMP: prof, TMP: prof}});
  // Chrome's children hold the profile for a moment after the kill: keep trying, or every run leaves 40 MB behind
  let gone; const clear = () => { if (gone) return; gone = true; ch.kill(); try { fs.rmSync(prof, {recursive: true, force: true, maxRetries: 30, retryDelay: 100}); } catch (e) { console.error("profile left behind: " + prof + " " + e.code); } };
  process.on("exit", clear);   // also when a check fails halfway
  let t; for (let i = 0; i < 60 && !t; i++) { await sleep(150); try { t = (await (await fetch(`http://127.0.0.1:${port}/json`)).json()).find(x => x.type === "page"); } catch {} }
  const ws = new WebSocket(t.webSocketDebuggerUrl); await new Promise(r => ws.onopen = r);
  let n = 0; const w = {}, p = {errs: [], logs: [], net: new Map(), on: {}};
  ws.onmessage = e => { const m = JSON.parse(e.data); if (m.id) { w[m.id]?.(m); delete w[m.id]; return; }
    if (m.method === "Runtime.exceptionThrown") p.errs.push(m.params.exceptionDetails.exception?.description ?? m.params.exceptionDetails.text);
    else if (m.method === "Runtime.consoleAPICalled") p.logs.push(m.params.type + " " + m.params.args.map(a => a.value ?? a.description).join(" "));
    else if (m.method === "Log.entryAdded") p.logs.push(m.params.entry.level + " " + m.params.entry.text + " " + (m.params.entry.url || ""));
    else if (m.method === "Network.responseReceived") p.net.set(m.params.requestId, {url: m.params.response.url, status: m.params.response.status, type: m.params.type, size: 0});
    else if (m.method === "Network.loadingFinished" && p.net.has(m.params.requestId)) p.net.get(m.params.requestId).size = m.params.encodedDataLength;
    p.on[m.method]?.(m.params); };
  p.cdp = (method, params = {}) => new Promise(r => { w[++n] = m => { if (m.error) p.logs.push("cdp " + method + " " + m.error.message); r(m.result); }; ws.send(JSON.stringify({id: n, method, params})); });
  p.js = async x => { const r = await p.cdp("Runtime.evaluate", {expression: x, returnByValue: true, awaitPromise: true, userGesture: true}); if (r.exceptionDetails) throw new Error(r.exceptionDetails.exception?.description ?? r.exceptionDetails.text); return r.result.value; };
  p.size = (width, height, dpr = 1, mobile = width < 700) => p.cdp("Emulation.setDeviceMetricsOverride", {width, height, deviceScaleFactor: dpr, mobile}).then(() => p.cdp("Emulation.setTouchEmulationEnabled", {enabled: mobile}));
  p.media = (dark, calm) => p.cdp("Emulation.setEmulatedMedia", {features: [{name: "prefers-color-scheme", value: dark ? "dark" : "light"}, {name: "prefers-reduced-motion", value: calm ? "reduce" : "no-preference"}]});
  p.goto = async (url, wait = 600) => { const done = new Promise(r => p.on["Page.loadEventFired"] = r); await p.cdp("Page.navigate", {url}); await Promise.race([done, sleep(20000)]); await sleep(wait); };
  p.shot = async (file, clip, type = "png") => { const r = await p.cdp("Page.captureScreenshot", {format: type, ...(type !== "png" ? {quality: 88} : {}), ...(clip ? {captureBeyondViewport: true, clip: {scale: 1, ...clip}} : {})}); fs.writeFileSync(file, Buffer.from(r.data, "base64")); };
  p.tap = async (x, y) => { for (const type of ["mousePressed", "mouseReleased"]) await p.cdp("Input.dispatchMouseEvent", {type, x, y, button: "left", buttons: type === "mousePressed" ? 1 : 0, clickCount: 1}); };
  p.key = async (key, code = key, modifiers = 0) => { for (const type of ["keyDown", "keyUp"]) await p.cdp("Input.dispatchKeyEvent", {type, key, code, modifiers, windowsVirtualKeyCode: {Tab: 9, Enter: 13, " ": 32, ArrowRight: 39, ArrowLeft: 37, ArrowUp: 38, ArrowDown: 40, Escape: 27}[key] || 0, text: key === "Enter" ? "\r" : key === " " ? " " : undefined}); };
  p.close = async () => { try { ws.close(); } catch {} clear(); };
  await p.cdp("Runtime.enable"); await p.cdp("Page.enable"); await p.cdp("Log.enable"); await p.cdp("Network.enable");
  await p.size(o.width || 1280, o.height || 800, o.dpr || 1, o.mobile ?? (o.width || 1280) < 700); if (o.dark !== undefined || o.calm) await p.media(o.dark, o.calm);
  return p;
}
