{ // The settings on the details page, pressed as on the head unit. Without this every tab lies open with its picture.
const q = (s, e = document) => e.querySelector(s), qa = (s, e = document) => [...e.querySelectorAll(s)], sets = qa(".set"), panes = qa(".pane"), shot = q("#head img"), hots = q("#hots");
const first = s => q(".pane", s), key = (name, to, box) => { const b = document.createElement("button"); b.type = "button"; b.className = "key"; b.textContent = name; b.onclick = () => show(to); box.append(b); return b; };
const keys = sets.map(s => key(q("h3", s).textContent, first(s), q("#setkeys")));
const subs = new Map(sets.flatMap(s => { const mine = qa(".pane", s); if (mine.length < 2) return []; const box = document.createElement("div"); box.className = "keys sub"; box.setAttribute("role", "group"); box.setAttribute("aria-label", q("h3", s).textContent); q("h3", s).after(box); return mine.map(p => [p, key(p.dataset.tab, p, box)]); }));
// Where the real screen is pressed, in the picture's 800 x 480: its left column on every picture, and what data-go adds (to:x,y,w,h;…)
const ROWS = [75, 106, 136, 169, 200, 232, 263, 296, 327, 358, 391, 421];
const hot = (to, x, y, w, h) => { const b = document.createElement("button"); b.type = "button"; b.tabIndex = -1; b.style.cssText = `left:${x / 8}%;top:${y / 4.8}%;width:${w / 8}%;height:${h / 4.8}%`; b.onclick = () => show(to); hots.append(b); };
function show(p) {
  const s = p.closest(".set"), i = q("img", p); for (const x of panes) x.hidden = x !== p; sets.forEach((x, n) => { x.hidden = x !== s; keys[n].setAttribute("aria-pressed", x === s); }); for (const [x, b] of subs) b.setAttribute("aria-pressed", x === p);
  shot.src = i.src; shot.alt = i.alt; hots.replaceChildren(); sets.forEach((x, n) => hot(first(x), 12, ROWS[n] - 15, 152, 30)); for (const g of (p.dataset.go || "").split(";").filter(Boolean)) { const [to, at] = g.split(":"); hot(q(`[data-p=${to}]`), ...at.split(",").map(Number)); }
}
show(panes[0]);
const land = () => { const s = sets.find(x => "#" + x.id === location.hash); if (s) { show(first(s)); q("#head").scrollIntoView({block: "center"}); } }; addEventListener("hashchange", land); land();
}
