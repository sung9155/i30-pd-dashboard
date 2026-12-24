// A small static server for tests: node serve.mjs <dir> <port>; gzips text as GitHub Pages does.
import http from "node:http"; import fs from "node:fs"; import path from "node:path"; import zlib from "node:zlib"; import {fileURLToPath} from "node:url";
/** The repository. */
export const ROOT = fileURLToPath(new URL("../../../", import.meta.url));
const T = {".html": "text/html; charset=utf-8", ".js": "text/javascript", ".mjs": "text/javascript", ".css": "text/css", ".json": "application/json", ".svg": "image/svg+xml", ".webp": "image/webp", ".avif": "image/avif", ".png": "image/png", ".jpg": "image/jpeg", ".woff2": "font/woff2", ".wasm": "application/wasm", ".mp4": "video/mp4", ".txt": "text/plain; charset=utf-8", ".webmanifest": "application/manifest+json"};
export const serve = (dir, port) => new Promise(ok => { const s = http.createServer((q, r) => { let f = path.join(dir, decodeURIComponent(q.url.split("?")[0])); if (f.endsWith(path.sep) || (fs.existsSync(f) && fs.statSync(f).isDirectory())) f = path.join(f, "index.html");
  fs.readFile(f, (e, b) => { if (e) { r.writeHead(404); return r.end(); } const t = T[path.extname(f)] || "application/octet-stream", h = {"content-type": t, "cache-control": "max-age=600"}; if (/text|javascript|json|svg|wasm|manifest/.test(t) && /gzip/.test(q.headers["accept-encoding"] || "")) { b = zlib.gzipSync(b); h["content-encoding"] = "gzip"; } h["content-length"] = b.length; r.writeHead(200, h); r.end(b); }); }).listen(port, "127.0.0.1", () => ok(s)); });
if (process.argv[1]?.endsWith("serve.mjs")) serve(process.argv[2], +process.argv[3]);
