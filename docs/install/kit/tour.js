// The page's one live dashboard: a picture first, the app's own renderer once someone touches it. It moves between the car's screens.
import {EN, t} from "./lang.js";
const kit = window.I30_KIT || {}, base = new URL(".", import.meta.url).href, calm = matchMedia("(prefers-reduced-motion:reduce)");
import {SCREENS, byN, still} from "./screens.js";
export class Tour {
  /** onshow(screen, look): the page's words follow. */
  constructor(onshow) { this.onshow = onshow || (() => {}); this.n = 8; this.look = 0; this.theme = "n"; const c = this.canvas = document.createElement("canvas"); c.className = "live"; c.setAttribute("role", "img"); document.addEventListener("visibilitychange", () => document.hidden ? this.live?.play(false) : this.wake()); }
  get screen() { return byN(this.n); }
  /** The app's number for the look on show. */
  get no() { const s = this.screen; return s.at ? s.at[this.look] : s.looks && this.look; }
  /** Moves the dashboard into another slot (an element with an <img class="still">); null puts it away. */
  into(slot) { if (this.slot === slot) return; this.slot = slot; if (!slot) { this.pause(); this.film(); return this.canvas.remove(); } slot.prepend(this.canvas); slot.prepend(slot.querySelector("img.still")); this.canvas.hidden = !this.live || !!this.screen.still; this.picture(); this.fit(); this.wake(); }
  picture() { const i = this.slot?.querySelector("img.still"); if (i) { const s = this.screen, f = still(this.n, true); if (i.src !== f) i.src = f; i.alt = t(`${s.name} 화면`, `${s.name} screen`); } }
  /** Neon Drive is drawn by another part of the app: it moves as a short film (no sound in it), once someone has touched the screen. */
  film() { const on = this.live && this.slot && this.screen.still && !calm.matches; if (!on) { this.reel?.remove(); this.reel = null; return; } const v = this.reel ||= Object.assign(document.createElement("video"), {src: kit["neon.mp4"] || base + "neon.mp4", muted: true, loop: true, playsInline: true}); v.setAttribute("aria-hidden", "true"); if (v.parentElement !== this.slot) this.slot.querySelector("img.still").after(v); this.seen === false || document.hidden ? v.pause() : v.play().catch(() => {}); }
  fit() { if (this.live && this.canvas.isConnected) { this.live.fit(); if (!this.live.on) this.live.frame(); } }
  /** Gets the renderer (about 0.5 MB, once). Without a network the pictures stay. */
  start() { return this.busy ||= (async () => { this.slot?.classList.add("wait"); try { const {load, Live} = await import("./live.js"); this.D = await load(EN ? "en" : "ko"); this.live = new Live(this.canvas); this.live.ontick = d => this.ontick?.(d); this.D.theme(this.theme); this.canvas.hidden = !!this.screen.still; this.fit(); if (!this.screen.still) await this.live.screen(this.n, this.no); this.wake(); new ResizeObserver(() => this.fit()).observe(this.canvas); return this.live; } catch (e) { this.busy = null; throw e; } finally { for (const w of document.querySelectorAll(".wait")) w.classList.remove("wait"); } })(); }
  wake() { this.film(); if (this.live && this.slot && this.seen !== false && !document.hidden && !this.screen.still) this.live.play(true); }
  pause() { this.reel?.pause(); this.live?.play(false); }
  /** It rests while it cannot be seen. */
  see(on) { this.seen = on; on ? this.wake() : this.pause(); }
  async show(n, look = 0) { this.n = n; this.look = look; const s = this.screen; this.picture(); this.canvas.setAttribute("aria-label", `${s.name}: ${s.about}`); this.onshow(s, look); if (!this.live) return; this.canvas.hidden = !!s.still; if (s.still) { this.live.play(false); return this.film(); } await this.live.screen(n, this.no); this.wake(); }
  step(d) { const i = SCREENS.findIndex(s => s.n === this.n); return this.show(SCREENS[(i + d + SCREENS.length) % SCREENS.length].n); }
  nextLook(d = 1) { const s = this.screen; if (s.looks) return this.show(this.n, (this.look + d + s.looks.length) % s.looks.length); }
  paint(id) { this.theme = id; if (this.live) this.live.theme(id); else this.D?.theme(id); }
  /** foot and stop 0..1 are the visitor's pedals; null gives the car back to itself. */
  foot(v, stop = 0) { const l = this.live; if (!l) return; l.hand = v !== null; if (v !== null) { l.drive.foot = v; l.drive.stop = stop; } }
  neutral(on) { const d = this.live?.drive; if (d) { d.neutral = on; if (!on) { d.gear = 1; d.kmh = 0; } } }
  /** As in the car: sideways to the next screen, a tap for the next look. on(): whether the slot listens now. */
  gestures(el, on = () => true) { let p; el.addEventListener("pointerdown", e => p = on() && !e.target.closest("button") ? [e.clientX, e.clientY] : null); el.addEventListener("pointerup", e => { if (!p) return; const dx = e.clientX - p[0], dy = e.clientY - p[1]; p = null; if (Math.abs(dx) > 42 && Math.abs(dx) > Math.abs(dy) * 1.6) { this.start().catch(() => {}); this.step(dx < 0 ? 1 : -1); } else if (Math.abs(dx) < 9 && Math.abs(dy) < 9) { this.start().catch(() => {}); this.nextLook(); } }); el.addEventListener("pointercancel", () => p = null); el.style.touchAction = "pan-y"; }
}
