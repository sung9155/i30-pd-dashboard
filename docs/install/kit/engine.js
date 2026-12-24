// The engine sounds in an AudioWorklet: what the stable app makes (synth.js, built from its Java) and what only the test version has
// (engine.wasm, built from the owner's C). Nothing sounds until start() is called from a press, the first loudness is low, and hiding
// or leaving the page stops it.
import {t} from "./lang.js";
const kit = window.I30_KIT || {}, base = new URL(".", import.meta.url).href, at = n => kit[n] || base + n, bytes = async n => (await fetch(at(n))).arrayBuffer();
const list = (kind, names) => names.map(([ko, en], i) => ({kind, i, name: t(ko, en)}));
/** [stable's 12, the test version's 17], by the app's own names. kind 0 road, 1 track (both wasm), 2 synth.js. */
export const SETS = [
  list(2, [["1.6 터보 4기통", "1.6 turbo I4"], ["직렬 6기통 터보", "Inline-6 turbo"], ["V6 트윈터보", "V6 twin-turbo"], ["V8 크로스플레인", "V8 cross-plane"], ["V8 플랫플레인", "V8 flat-plane"], ["2.0 터보 핫해치", "2.0 turbo hot hatch"], ["고회전 캠 전환", "High-rev cam switch"], ["수평대향 터보", "Flat-four turbo"], ["랠리 안티랙", "Rally anti-lag"], ["경량 자연흡기", "Light NA four"], ["디젤 터보", "Turbo diesel"], ["차분한 순정+", "Calm stock+"]]),
  [...list(0, [["핫해치 4기통", "Hot hatch I4"], ["부등장 박서", "Unequal boxer"], ["고회전 6기통", "High-rev I6"], ["머슬카 V8", "Muscle V8"], ["미드십 V8", "Mid-engine V8"], ["레이스카 V10", "Race V10"], ["GT V12", "GT V12"], ["크루저 V트윈", "Cruiser V-twin"]]),
   ...list(1, [["2.0 직렬 4기통", "2.0 Inline-4"], ["2.0 박서 터보", "2.0 Boxer turbo"], ["2.6 직렬 6 터보", "2.6 I6 turbo"], ["4.0 박서 6기통", "4.0 Flat-6"], ["7.0 V8 크로스", "7.0 V8 cross"], ["4.5 V8 플랫", "4.5 V8 flat"], ["3.0 V10 포뮬러", "3.0 V10 formula"], ["6.5 V12", "6.5 V12"], ["1.3 로터리", "1.3 Rotary"]])]];
/** The stable app's exhausts; 차분한 순정+ has its own. */
export const PIPES = [["순정", "Stock"], ["스포츠", "Sport"], ["중통 제거", "Resonator delete"], ["풀 배기", "Straight"]].map(p => t(...p));
export const CALM = 11, hasPipes = e => e.kind === 2 && e.i !== CALM;
/** The three makers, brought to one loudness (A-weighted level of a full-throttle pull, scripts/install_page/tools/sound.mjs). */
const LEVEL = [1.9, .9, .52];
const WASM = `const U=512;registerProcessor("i30-engine",class extends AudioWorkletProcessor{
constructor({processorOptions:o}){super();const x=this.x=new WebAssembly.Instance(new WebAssembly.Module(o.data),{wasi_snapshot_preview1:new Proxy({},{get:()=>()=>8})}).exports;x._initialize();
this.v=[760,0,-.6,0,1];this.at=U;this.n=0;this.live=true;this.pick(o);this.port.onmessage=({data:d})=>{if(d.v)this.v=d.v;if(d.i!==undefined)this.pick(d);if(d.end)this.live=false;};}
pick({kind:k,i}){const x=this.x;if(k!==this.k){if(this.r)x.w_free(this.r);this.r=x.w_open(k,sampleRate,U);this.k=k;}x.w_defaults(k,i);x.w_apply(this.r);this.at=U;}
process(_,[o]){const x=this.x;if(!this.live){x.w_free(this.r);return false;}
if(this.at>=U){const v=this.v;x.w_car(this.r,v[0],v[1],v[2],v[3],6500,v[4]);x.w_render(this.r,U,.4,1,1);this.L=new Float32Array(x.memory.buffer,x.w_l(),U);this.R=new Float32Array(x.memory.buffer,x.w_r(),U);this.at=0;
if(++this.n%4===0)this.port.postMessage(new Float64Array(x.memory.buffer,x.w_now(this.r),1)[0]);}
o[0].set(this.L.subarray(this.at,this.at+128));(o[1]||o[0]).set(this.R.subarray(this.at,this.at+128));this.at+=128;return true;}});`;
const SYNTH = src => `const exports={};(()=>{${src}})();
const N=256;registerProcessor("i30-engine",class extends AudioWorkletProcessor{
constructor({processorOptions:o}){super();this.v=[760,0,-.6,0,1];this.at=N;this.n=0;this.live=true;this.pick(o);this.port.onmessage=({data:d})=>{if(d.v)this.v=d.v;if(d.i!==undefined)this.pick(d);if(d.end)this.live=false;};}
pick(o){if(o.data)exports.pack(new Int8Array(o.data));exports.open(sampleRate,o.i===${CALM}?-1:o.i,o.pipe||0);}
process(_,[o]){if(!this.live)return false;if(this.at>=N){const v=this.v;exports.set(v[0],v[1],v[2],v[4]);this.b=Float32Array.from(exports.render(N,1));this.at=0;if(++this.n%2===0)this.port.postMessage(v[0]);}
const s=this.b.subarray(this.at,this.at+128);for(const c of o)c.set(s);this.at+=128;return true;}});`;
let wasm, synth, calm; const code = async e => e.kind === 2 ? SYNTH(await (synth ||= fetch(at("synth.js")).then(r => r.text()))) : WASM, data = e => e.kind !== 2 ? wasm ||= bytes("engine.wasm") : e.i === CALM ? calm ||= bytes("calm.bin") : null;
export class Engine {
  constructor() { this.level = .3; this.pick = SETS[0][0]; this.pipe = 0; this.rpm = 0; addEventListener("pagehide", () => this.stop()); document.addEventListener("visibilitychange", () => document.hidden && this.stop()); }
  get playing() { return !!this.node; }
  gain() { return Math.pow(this.level, 1.6) * LEVEL[this.pick.kind]; }
  async node0(ctx) { const e = this.pick, [src, d] = await Promise.all([code(e), data(e)]); await ctx.audioWorklet.addModule("data:text/javascript;charset=utf-8," + encodeURIComponent(src));   // a data: address also works in a double-clicked file, a blob: one does not
    return new AudioWorkletNode(ctx, "i30-engine", {numberOfInputs: 0, outputChannelCount: [2], processorOptions: {data: d, kind: e.kind, i: e.i, pipe: this.pipe}}); }
  /** From a press only. The stable app plays at 11025 Hz; a browser that refuses that rate gets its own. */
  async start() { if (this.ctx) return this.playing; if (!window.AudioWorkletNode) throw new Error("no AudioWorklet");
    let ctx; try { ctx = new AudioContext({latencyHint: "playback", ...(this.pick.kind === 2 ? {sampleRate: 11025} : {})}); } catch { ctx = new AudioContext({latencyHint: "playback"}); } this.ctx = ctx;
    const g = this.out = ctx.createGain(); g.gain.value = 0; g.connect(ctx.destination);
    try { const [n] = await Promise.all([this.node0(ctx), ctx.resume()]); if (this.ctx !== ctx) return false; this.node = n; n.port.onmessage = e => { this.rpm = e.data; this.onrpm?.(e.data); }; n.connect(g); g.gain.linearRampToValueAtTime(this.gain(), ctx.currentTime + .4); this.onchange?.(); return true; }
    catch (e) { this.stop(); throw e; } }
  stop() { const {ctx, node, out} = this; if (!ctx) return; this.ctx = this.node = null; out.gain.cancelScheduledValues(ctx.currentTime); out.gain.setTargetAtTime(0, ctx.currentTime, .04); setTimeout(() => { node?.port.postMessage({end: 1}); ctx.close(); }, 220); this.onchange?.(); }
  volume(v) { this.level = v; if (this.node) this.out.gain.setTargetAtTime(this.gain(), this.ctx.currentTime, .05); }
  /** Another engine or exhaust; while playing it goes on, in a new worklet when the other maker is needed. */
  async choose(e, pipe = this.pipe) { const other = (this.pick.kind === 2) !== (e.kind === 2); this.pick = e; this.pipe = pipe; if (!this.node) return;
    if (other) { this.stop(); return this.start(); }
    const d = e.i === CALM && e.kind === 2 ? await data(e) : undefined; if (this.pick !== e || !this.node) return; this.node.port.postMessage({kind: e.kind, i: e.i, pipe, data: d}); this.volume(this.level); }
  /** The page's car: rpm, pedal 0..1, boost bar, km/h, gear. */
  car(d) { this.node?.port.postMessage({v: [d.rpm, d.pedal, d.boost, d.kmh, d.gear]}); }
}
