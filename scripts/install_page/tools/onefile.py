"""The guide to look at without publishing it.  python onefile.py <out folder>
site/                 only the files the pages use, for a web server (node serve.mjs <out folder>/site 8000)
index_one_file.html   all of it in one file that opens by a double click, without a network, with a bar to try widths and dark"""
import base64
import gzip
import json
import shutil
import sys
from pathlib import Path

DOCS = Path(__file__).resolve().parents[3] / "docs" / "install"
SHELL = """<!doctype html>
<html lang="ko">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<title>i30 PD 계기판 설치 안내, 미리보기</title>
<style>
*{box-sizing:border-box}
html,body{height:100%}
body{margin:0;display:flex;flex-direction:column;background:#4a5054;font:15px/1.3 "Malgun Gothic","Apple SD Gothic Neo",system-ui,sans-serif}
#bar{flex:none;display:flex;flex-wrap:wrap;gap:6px 18px;align-items:center;padding:7px 14px;background:#121416;color:#fff}
#bar div{display:flex;gap:4px}
#bar button,#bar select{font:inherit;min-height:34px;padding:0 11px;border:0;border-radius:6px;background:#2c3135;color:#fff;cursor:pointer}
#bar [aria-pressed=true]{background:#ffb020;color:#161006;font-weight:700}
#bar :focus-visible{outline:3px solid #fff;outline-offset:1px}
#hold{flex:1;min-height:0;display:grid;place-items:center;overflow:hidden}
iframe{border:0;display:block;width:100%;height:100%;background:#e8eae8}
.sized iframe{flex:none;border-radius:14px;box-shadow:0 12px 40px #0009}
#wait{position:fixed;inset:0;display:grid;place-items:center;background:#e8eae8;color:#15181b;font-size:19px}
@media (max-width:760px){#bar{display:none}}
</style>
</head>
<body>
<div id="bar" role="group" aria-label="미리보기"><b>미리보기</b><div id="size"><button data-v="full">창 크기</button><button data-v="1280x800">PC</button><button data-v="820x1180">태블릿</button><button data-v="390x844">폰</button><button data-v="360x640">작은 폰</button></div><div id="mode"><button data-v="light">밝게</button><button data-v="dark">어둡게</button></div><select id="page" aria-label="쪽"><option value="index.html">설치 안내</option><option value="faq.html">자주 묻는 문의</option><option value="details.html">상세 보기</option><option value="changes.html">업데이트 내역</option><option value="index.en.html">Install guide</option><option value="faq.en.html">FAQ</option><option value="details.en.html">Details</option><option value="changes.en.html">What's new</option></select></div>
<div id="hold"></div><div id="wait">여는 중</div>
<script>window.PACK=@PACK</script>
<script type="module">
const $ = s => document.querySelector(s), T = {js: "text/javascript", json: "application/json", wasm: "application/wasm", bin: "application/octet-stream", woff2: "font/woff2", webp: "image/webp", avif: "image/avif", jpg: "image/jpeg", png: "image/png", mp4: "video/mp4", html: "text/html"};
const raw = s => Uint8Array.from(atob(s), c => c.charCodeAt(0)), un = async s => new Uint8Array(await new Response(new Blob([raw(s)]).stream().pipeThrough(new DecompressionStream("gzip"))).arrayBuffer()), text = b => new TextDecoder().decode(b), url = (b, n) => URL.createObjectURL(new Blob([b], {type: T[n.split(".").pop()]}));
// every part of the kit gets an address of its own; the scripts find each other by an import map
const kit = window.I30_KIT = {}, own = {}, pages = {}, map = {};
await Promise.all(Object.entries(window.PACK).map(async ([n, s]) => { const b = /\\.(js|json|wasm|bin|html)$/.test(n) ? await un(s) : raw(s), k = n.replace(/^kit\\//, ""); if (n.endsWith(".html")) pages[n] = text(b); else if (n.startsWith("kit/") && n.endsWith(".js") && !/dash|synth/.test(n)) own[k] = text(b); else kit[k] = url(b, k); }));
for (const k in own) map["kit/" + k] = kit[k] = url(own[k].replaceAll('new URL(".", import.meta.url).href', '""').replace(/"\\.\\/(\\w+\\.js)"/g, (m, f) => own[f] ? `"kit/${f}"` : m), k);
const inside = `document.addEventListener("click",e=>{const a=e.target.closest&&e.target.closest("a[href]"),m=a&&a.getAttribute("href").match(/^(?:\\\\.\\\\/)?([a-z]+(?:\\\\.en)?\\\\.html)(#.*)?$/);if(m){e.preventDefault();e.stopImmediatePropagation();parent.PREVIEW.go(m[1],m[2]||"")}else if(a&&/^http/.test(a.getAttribute("href")))a.target="_blank"},true)`;
for (const n in pages) pages[n] = pages[n].replace(/<link rel="(?:icon|apple-touch-icon)"[^>]*>\\n/g, "").replace('<meta charset="utf-8">', m => `${m}<base href="about:srcdoc"><script>window.I30_KIT=parent.I30_KIT;${inside}<\\/script><script type="importmap">${JSON.stringify({imports: map})}<\\/script>`).replace(/\\.\\/kit\\/([\\w/.-]+)/g, (m, n) => kit[n] || m);
delete window.PACK;
let size = "full", mode = matchMedia("(prefers-color-scheme:dark)").matches ? "dark" : "light", frame;
const lay = () => { const hold = $("#hold"), full = size === "full"; hold.classList.toggle("sized", !full); if (!frame) return; const s = frame.style; if (full) return s.cssText = ""; const [w, h] = size.split("x").map(Number), k = Math.min(1, (hold.clientWidth - 24) / w, (hold.clientHeight - 24) / h); s.cssText = `width:${w}px;height:${h}px;transform:scale(${k})`; };
const dress = () => { const d = frame?.contentDocument?.documentElement; if (d) d.dataset.mode = mode; for (const [id, v] of [["#size", size], ["#mode", mode]]) for (const b of $(id).children) b.setAttribute("aria-pressed", b.dataset.v === v); };
function go(name, hash = "") { const f = document.createElement("iframe"); f.title = "설치 안내"; f.allow = "autoplay"; f.srcdoc = pages[name]; f.onload = async () => { dress(); $("#wait").hidden = true; $("#wait").style.display = "none"; if (!hash) return; for (let i = 0; i < 100 && name.startsWith("index") && !f.contentWindow?.PAGE?.cards; i++) await new Promise(r => setTimeout(r, 40)); f.contentWindow.location.hash = hash; }; $("#page").value = name; frame = f; $("#hold").replaceChildren(f); lay(); }
$("#size").onclick = e => { if (e.target.dataset.v) { size = e.target.dataset.v; lay(); dress(); } }; $("#mode").onclick = e => { if (e.target.dataset.v) { mode = e.target.dataset.v; dress(); } }; $("#page").onchange = e => go(e.target.value); addEventListener("resize", lay);
window.PREVIEW = {go, get win() { return frame.contentWindow; }, size: v => { size = v; lay(); dress(); }, mode: v => { mode = v; dress(); }};
dress(); go("index.html");
</script>
</body>
</html>
"""


def used():
    """What the pages of today use: the older guide's files beside them are not looked at."""
    top = [*DOCS.glob("*.html"), DOCS / "sw.js", DOCS / "guide3d.js", *(DOCS / "img" / f"{n}.png" for n in ("icon", "icon180", "og", "og.en"))]
    return sorted(top + [p for p in (DOCS / "kit").rglob("*") if p.is_file()])


if __name__ == "__main__":
    out = Path(sys.argv[1]).resolve()
    site = out / "site"
    shutil.rmtree(site, ignore_errors=True)
    pack = {}
    for p in used():
        n = p.relative_to(DOCS).as_posix()
        (site / n).parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(p, site / n)
        if n != "sw.js" and not n.startswith("img/"):
            b = p.read_bytes()
            pack[n] = base64.b64encode(gzip.compress(b, 9, mtime=0) if p.suffix in (".js", ".json", ".wasm", ".bin", ".html") else b).decode()
    one = out / "index_one_file.html"
    one.write_text(SHELL.replace("@PACK", json.dumps(pack)), encoding="utf-8", newline="\n")
    print(f"{len(pack)} files; one file {one.stat().st_size / 1e6:.1f} MB, site {sum(p.stat().st_size for p in site.rglob('*') if p.is_file()) / 1e6:.1f} MB")
