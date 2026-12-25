// What the visitor chose and did, on their own device only (nothing is sent). env and usbc are the older guide's keys, so nobody who
// is halfway through loses their place; its ticked steps (i30-install-done) become ticks on this guide's acts once, in way.js.
const at = k => "i30-install-" + k;
export const read = k => { try { return JSON.parse(localStorage.getItem(at(k))); } catch { return null; } };
export const write = (k, v) => { try { v === null ? localStorage.removeItem(at(k)) : localStorage.setItem(at(k), JSON.stringify(v)); } catch {} };
const ua = navigator.userAgent, one = (k, ok) => { const v = read(k); return ok.includes(v) ? v : null; };
/** What they are probably holding: only the order to begin with, the question is still asked. */
export const guess = /Android/i.test(ua) ? "phone" : /iPhone|iPad/i.test(ua) ? "win" : /Mac/i.test(ua) ? "mac" : /Linux|X11/i.test(ua) ? "linux" : "win";
export const mine = {env: one("env", ["win", "phone", "mac", "linux"]), usbc: one("usbc", [true, false]), cable: one("cable", ["aa", "ac"]), car: one("car", ["dct", "mt", "14", "diesel", "ad", "lf"]), nav: one("nav", ["ok", "later"]), acts: read("acts") || {}};
export function set(k, v) { mine[k] = v; write(k, v); }
// the address sent to the laptop says it is for the LF Sonata: its installer is another one. Once: a reload keeps what is chosen after that
if (new URLSearchParams(location.search).get("car") === "lf") { set("car", "lf"); history.replaceState(null, "", location.pathname + location.hash); }
/** acts: {id: when it was done}. */
export function tick(id, on = true) { if (on) mine.acts[id] = Date.now(); else delete mine.acts[id]; write("acts", mine.acts); }
export function forget() { for (const k of ["acts", "env", "usbc", "cable", "car", "nav"]) { mine[k] = k === "acts" ? {} : null; write(k, null); } write("done", null); }
