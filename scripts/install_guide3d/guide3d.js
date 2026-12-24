// 설치 안내 3D: 케이블 비교(cable) · A–C 케이블과 젠더(chain) · 연결(connect) · 케이블 빼기(finish) · USB 메모리(stick).
// 렌더러 하나를 모든 그림이 같이 쓰고 2D 캔버스로 옮긴다. 움직일 때만 그린다.
// 좌표 단위 cm. 단자는 모두 +Z를 보고, 플러그는 -Z로 꽂힌다(원점 = 다 꽂혔을 때 맞닿는 면).
import {
  ACESFilmicToneMapping, BoxGeometry, CanvasTexture, CatmullRomCurve3, Color, CylinderGeometry, DirectionalLight, ExtrudeGeometry,
  Group, InstancedMesh, LatheGeometry, Matrix4, Mesh, MeshBasicMaterial, MeshStandardMaterial, PCFShadowMap, PerspectiveCamera,
  PlaneGeometry, PMREMGenerator, RepeatWrapping, Scene, Shape, Path, ShadowMaterial, BufferGeometry, Float32BufferAttribute, SRGBColorSpace, TorusGeometry, TubeGeometry, Vector2, Vector3, WebGLRenderer, BackSide
} from 'three';
import { RoundedBoxGeometry } from 'three/examples/jsm/geometries/RoundedBoxGeometry.js';

const V = (x, y, z) => new Vector3(x, y, z);
const std = (color, roughness, metalness = 0) => new MeshStandardMaterial({ color, roughness, metalness });
const M = {
  steel: std('#cfd2d6', .27, 1), gold: std('#e6b95c', .3, 1), white: std('#e9e8e3', .5), dark: std('#07080a', .9),
  rubber: std('#1b1d21', .52), cable: std('#2c2f35', .5), silver: std('#85898f', .5, .5), alu: std('#a4a9b1', .4, .85), key: std('#15171b', .7),
  dash: std('#25272b', .72), grain: std('#1b1c1f', .75), tray: std('#0c0d0f', .75), trim: std('#0e1013', .3), glass: std('#07090c', .12), key2: std('#24272c', .5), post: std('#17181b', .55), pad: std('#101114', .95), mark: std('#aab2be', .6), amber: new MeshBasicMaterial({ color: '#ffb020' }), skin: Object.assign(std('#1e2023', .74), { vertexColors: true, transparent: true, side: 2 }), red: std('#c3202c', .5), leather: std('#1c1d20', .62), adapter: std('#5b616a', .38, .8), stick: std('#2b5f9e', .42),
  forCar: std('#d67400', .5), forDev: std('#1450be', .5)   // A–C 케이블의 젠더: 차 쪽, 폰·노트북 쪽
};
{ // 가죽 무늬: 잔알갱이 요철
  const c = document.createElement('canvas'); c.width = c.height = 256; const x = c.getContext('2d'); x.fillStyle = '#555'; x.fillRect(0, 0, 256, 256);
  let n = 7; const rnd = () => (n = n * 16807 % 2147483647) / 2147483647;
  for (let i = 0; i < 1500; i++) { const X = rnd() * 256, Y = rnd() * 256, q = 3 + rnd() * 4, v = 120 + rnd() * 110 | 0; x.fillStyle = `rgb(${v},${v},${v})`; for (const a of [0, -256]) for (const b of [0, -256]) { x.beginPath(); x.ellipse(X + a + (X < 9 ? 256 : 0), Y + b + (Y < 9 ? 256 : 0), q, q * .8, rnd() * 3, 0, 7); x.fill(); } }
  const t = new CanvasTexture(c); t.wrapS = t.wrapT = RepeatWrapping; t.repeat.set(.3, .3); t.anisotropy = 4; M.grain.bumpMap = t; M.grain.bumpScale = .9;
}
for (const k of ['dash', 'grain', 'tray', 'post', 'trim', 'key2', 'leather', 'forCar', 'forDev']) M[k].envMapIntensity = .5;
const mesh = (geo, mat, x = 0, y = 0, z = 0) => { const m = new Mesh(geo, mat); m.position.set(x, y, z); m.castShadow = m.receiveShadow = true; return m; };
const box = (w, h, d, mat, x, y, z) => mesh(new BoxGeometry(w, h, d), mat, x, y, z);

function rrect(target, cx, cy, w, h, r) {
  const x = cx - w / 2, y = cy - h / 2; r = Math.min(r, w / 2, h / 2);
  target.moveTo(x + r, y); target.lineTo(x + w - r, y); target.absarc(x + w - r, y + r, r, -Math.PI / 2, 0);
  target.lineTo(x + w, y + h - r); target.absarc(x + w - r, y + h - r, r, 0, Math.PI / 2);
  target.lineTo(x + r, y + h); target.absarc(x + r, y + h - r, r, Math.PI / 2, Math.PI);
  target.lineTo(x, y + r); target.absarc(x + r, y + r, r, Math.PI, Math.PI * 1.5);
  return target;
}
/** 앞면이 z=front, 뒤로 depth만큼 들어간 판. holes = [cx,cy,w,h,r] 진짜 구멍. */
function slab(w, h, r, depth, holes, mat, front = 0) {
  const s = rrect(new Shape(), 0, 0, w, h, r);
  for (const o of holes) s.holes.push(rrect(new Path(), ...o));
  const g = new ExtrudeGeometry(s, { depth, bevelEnabled: false, curveSegments: 8 }); g.translate(0, 0, front - depth);
  return mesh(g, mat);
}

// ---- USB 단자: 치수는 규격 도면 그대로(README.md) ----
const A_PITCH = [-.35, -.1, .1, .35], A_IN = .888, A_OUT = .287;   // 꽂히는 깊이 · 다 꽂아도 밖에 남는 금속(합 11.75 mm)
/** 납작한 용수철 혀(암단자 쉘 안쪽 위·아래) */
const spring = (x, y, dir) => { const m = box(.2, .012, .42, M.steel, x, y, -.34); m.rotation.x = dir * .13; return m; };
function plugA() {                    // USB-A 수
  const g = new Group(), L = A_IN + A_OUT, tip = -A_IN;
  g.add(slab(1.2, .45, .064, L - .026, [[0, 0, 1.137, .387, .04]], M.steel, A_OUT));
  g.add(slab(1.174, .424, .055, .026, [[0, 0, 1.13, .38, .036]], M.steel, tip + .026));
  g.add(box(1.137, .193, L - .03, M.white, 0, -.097, (A_OUT + tip) / 2));                    // 아래쪽 절반: 플라스틱
  g.add(box(1.137, .195, L - .865, M.white, 0, .096, A_OUT - (L - .865) / 2));               // 위쪽 빈칸 깊이 8.65
  A_PITCH.forEach((x, i) => { const l = i % 3 ? .641 : .741; g.add(box(.1, .008, l, M.gold, x, .003, tip + .865 - l / 2)); });
  for (const y of [.2252, -.2252]) for (const x of [-.31, .31]) g.add(box(.25, .002, .2, M.dark, x, y, tip + .616));   // 네모 구멍 2.5 × 2.0
  g.add(box(.008, .002, L, M.dark, 0, -.2252, (A_OUT + tip) / 2));
  return g;
}
function plugC() {                    // USB-C 수: 타원 쉘, 안쪽 위아래 접점 12개씩
  const g = new Group(), L = .665;
  g.add(slab(.825, .24, .12, L, [[0, 0, .773, .188, .094]], M.steel));
  g.add(slab(.77, .185, .092, L - .06, [[0, 0, .69, .1, .03]], M.trim, -.0));
  g.add(box(.7, .1, .03, M.dark, 0, 0, -.12));
  for (const y of [.046, -.046]) for (let i = 0; i < 12; i++) g.add(box(.025, .008, .4, M.gold, (i - 5.5) * .05, y, -.38));
  return g;
}
function portA() {                    // USB-A 암: 구멍 12.5 × 5.12, 혀 11.1 × 1.84가 가운데선 위, 접점은 혀 아랫면
  const g = new Group();
  g.add(slab(1.31, .572, .05, 1.35, [[0, 0, 1.25, .512, .032]], M.steel, 0));
  g.add(box(1.29, .55, .02, M.trim, 0, 0, -.9));
  g.add(box(1.11, .184, .82, M.white, 0, .092, -.05 - .41));
  g.add(box(1.0, .1, .03, M.white, 0, .092, -.045));
  for (const x of A_PITCH) { g.add(box(.1, .012, .7, M.gold, x, -.004, -.5)); const c = box(.1, .035, .16, M.gold, x, -.014, -.38); g.add(c); }
  for (const x of [-.32, .32]) g.add(spring(x, .245, 1), spring(x, -.245, -1));
  return g;
}
function portC() {                    // USB-C 암: 구멍 8.34 × 2.56, 가운데 혀 6.69 × 0.7
  const g = new Group();
  g.add(slab(.884, .306, .153, .75, [[0, 0, .834, .256, .128]], M.steel, 0));
  g.add(box(.85, .28, .02, M.dark, 0, 0, -.62)); g.add(box(.669, .07, .445, M.trim, 0, 0, -.4));
  for (const y of [.036, -.036]) for (let i = 0; i < 12; i++) g.add(box(.025, .006, .35, M.gold, (i - 5.5) * .05, y, -.39));
  return g;
}
const HOLE_A = (x, y) => [x, y, 1.3, .562, .05], HOLE_C = (x, y) => [x, y, .88, .3, .15];

/** 몰딩 + 주름진 꺾임 방지부. tail = 케이블이 나오는 자리(z). */
function cableEnd(kind) {
  const g = new Group(), a = kind === 'A', [w, h, l, r] = a ? [1.56, .78, 2.5, .2] : [1.235, .64, 2.2, .3], cr = a ? .23 : .2, f = a ? A_OUT : .005;
  g.add(a ? plugA() : plugC());
  g.add(mesh(new RoundedBoxGeometry(w, h, l, 5, r), M.rubber, 0, 0, f + l / 2));
  const pts = [], n = 5, rl = 1.15;
  for (let i = 0; i <= n * 4; i++) { const t = i / (n * 4), rib = i % 4 < 2 ? .035 : 0; pts.push(new Vector2(cr + .03 + (1 - t) * .1 + rib, t * rl)); }
  const relief = mesh(new LatheGeometry(pts, 20), M.rubber, 0, 0, f + l - (a ? .06 : .16)); relief.rotation.x = Math.PI / 2; g.add(relief);
  g.userData = { tail: f + l + rl - .15, r: cr };
  return g;
}
/** 젠더. 꽂는 쪽이 C면 받는 쪽은 A(폰·C 노트북에 꽂음), 꽂는 쪽이 A면 받는 쪽은 C(차에 꽂음) */
function adapter(plug = 'C') {
  const g = new Group(), L = 2.9, c = plug === 'C';
  g.add(c ? plugC() : plugA());
  if (c) g.add(mesh(new RoundedBoxGeometry(1.2, .62, .5, 4, .25), M.rubber, 0, 0, .255));
  const body = [slab(1.75, .92, .3, L - .65, [c ? HOLE_A(0, 0) : HOLE_C(0, 0)], M.adapter, L), slab(1.75, .92, .3, .35, [], M.adapter, .65)]; g.add(...body);
  const p = c ? portA() : portC(); p.position.z = L; g.add(p);
  g.userData = { port: p, paint: m => body.forEach(b => b.material = m) };
  return g;
}
function memoryStick() {
  const g = plugA();
  g.add(mesh(new RoundedBoxGeometry(1.75, .82, 4, 5, .25), M.stick, 0, 0, A_OUT + 2));
  g.add(mesh(new RoundedBoxGeometry(1.2, .84, 1.1, 3, .1), M.white, 0, .004, A_OUT + 2.3));
  return g;
}

// ---- 기기 ----
const USB_X = -.85, AUX_X = 1.35;   // 칸 가운데에서
/** 차의 USB·AUX 칸 속(테두리, 단자, 글자). y = 0이 구멍 높이 */
function sockets() {
  const g = new Group(), put = (m, x, y, z = .015) => { m.position.set(x, y, z); g.add(m); };
  const line = (x, y, w, h, r, t, mat) => { const m = slab(w, h, r, .03, [[0, 0, w - t * 2, h - t * 2, Math.max(.01, r - t)]], mat, .025); m.castShadow = false; put(m, x, y, 0); };
  const port = portA(); put(port, USB_X, 0, -.02); line(0, -.1, 5.7, 3.3, .12, .04, M.dark);
  line(USB_X, 0, 1.86, 1.12, .3, .055, M.mark); put(mark(1.4, 'USB'), USB_X, .92);
  line(AUX_X, 0, 1, 1, .5, .055, M.mark); put(mark(1.4, 'AUX'), AUX_X, .92);
  put(mesh(new TorusGeometry(.2, .04, 10, 30), M.steel), AUX_X, 0, .02); put(mesh(new CylinderGeometry(.17, .17, .02, 20).rotateX(Math.PI / 2), M.dark), AUX_X, 0, -.5);
  g.userData = { port, holes: y => [HOLE_A(USB_X, y), [AUX_X, y, .44, .44, .22]] };
  return g;
}
function screenMesh(w, h) {
  const c = document.createElement('canvas'); c.width = 1000; c.height = Math.round(1000 * h / w);
  const t = new CanvasTexture(c); t.colorSpace = SRGBColorSpace; t.anisotropy = 8;
  const m = new Mesh(new PlaneGeometry(w, h), new MeshBasicMaterial({ map: t, toneMapped: false }));
  m.userData.paint = f => { const x = c.getContext('2d'); x.fillStyle = '#0a0d13'; x.fillRect(0, 0, c.width, c.height); f(x, c.width, c.height); t.needsUpdate = true; };
  return m;
}
// 국내 i30 PD N Line 기준(근거는 README.md). 화면 → 송풍구 → 공조 → 덮개 달린 수납칸 → DCT 기어. 로고 없음.
// 수납칸은 owner 차 사진 기준: 왼쪽 바닥 무선충전판, 오른쪽 비스듬한 기둥에 위에서부터 12V 덮개 · 가운데 칸 · 충전 표시.
// 가운데 칸 = USB(왼쪽) + AUX(오른쪽), 글자는 구멍 위(owner 확인 2026-12-22).
/** 모서리를 둥글린 다각형 판(앞면 z=front) */
function plate(pts, r, depth, mat, front = 0) {
  const s = new Shape(), n = pts.length, at = (p, q, k) => { const l = Math.hypot(q[0] - p[0], q[1] - p[1]), t = Math.min(.5, k / l); return [p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t]; };
  pts.forEach((p, i) => { const R = p[2] ?? r, a = at(p, pts[(i + n - 1) % n], R), b = at(p, pts[(i + 1) % n], R); i ? s.lineTo(...a) : s.moveTo(...a); s.quadraticCurveTo(p[0], p[1], ...b); });
  s.closePath(); const g = new ExtrudeGeometry(s, { depth, bevelEnabled: true, bevelSize: .12, bevelThickness: .12, bevelSegments: 2, curveSegments: 10 }); g.translate(0, 0, front - depth - .12);
  return mesh(g, mat);
}
const sym = pts => [...pts, ...pts.slice().reverse().map(([x, y, r]) => [-x, y, r])];
const up = (m, x, y, z, rx = 0) => { m.position.set(x, y, z); m.rotation.x = rx; return m; };
const CONSOLE = z => Math.max(0, 2.45 - (z - 2) * .07);   // 기어 쪽 바닥 높이
/** 대시보드 겉면. 위 패드 → 송풍구 띠 → 공조 → 아래 턱까지 한 장. 가운데는 앞으로 나와 공조·수납칸을 감싸고, 양끝은 서서히 투명해진다. */
function dashSkin() {
  //        가운데 [y, z]   옆 [y, z]
  const P = [[34, -34, 34, -34], [34.4, -17, 34.4, -17], [33.6, -9, 33.4, -10], [31.8, -4.6, 31.9, -6.2], [30.9, -3.9, 30.9, -5.4], [30.5, -3.75, 30.4, -4.5], [27.6, -3.4, 27, -3.9], [24.4, -2.7, 23.6, -3.8], [22.6, -1.9, 22.4, -4], [21.8, -1.5, 21.9, -5.1], [18.6, -1.15, 18.4, -5.4], [15.9, -1, 14.6, -6.2], [15.1, -1.6, 13.5, -8], [15, -9, 13.2, -14], [15, -30, 13, -30]];
  const X = 72, NX = 96, pos = [], col = [], idx = [], sm = (a, b, t) => { t = Math.min(1, Math.max(0, (t - a) / (b - a))); return t * t * (3 - 2 * t); };
  let NY = 0;
  for (let i = 0; i <= NX; i++) {
    const x = (i / NX * 2 - 1) * X, a = Math.abs(x), e = sm(12.5, 24, a), k = (a / X) ** 2;
    const c = new CatmullRomCurve3(P.map(q => V(x, mix(q[0], q[2], e) - k * 3.6, mix(q[1], q[3], e) - k * 7)), false, 'centripetal').getPoints(70); NY = c.length;
    for (const v of c) { pos.push(v.x, v.y, v.z); col.push(1, 1, 1, 1 - sm(42, 70, a)); }
  }
  for (let i = 0; i < NX; i++) for (let j = 0; j < NY - 1; j++) { const a = i * NY + j, b = a + NY; idx.push(a, a + 1, b, b, a + 1, b + 1); }
  const g = new BufferGeometry(); g.setAttribute('position', new Float32BufferAttribute(pos, 3)); g.setAttribute('color', new Float32BufferAttribute(col, 4)); g.setIndex(idx); g.computeVertexNormals();
  const m = mesh(g, M.skin); m.castShadow = false; return m;
}
function carUnit() {
  const g = new Group(), add = (...m) => g.add(...m);
  // 수납칸 벽·바닥
  add(box(21, 15, .6, M.tray, 0, 7.6, -10.6), box(.4, 13.6, 13, M.tray, -9.7, 7.4, -4.4), box(.4, 13.6, 13, M.tray, 9.7, 7.4, -4.4), mesh(new RoundedBoxGeometry(20.6, .8, 14.6, 4, .35), M.tray, 0, 1, -4));
  const pad = slab(7.6, 11.4, 1.1, .02, [[0, 0, 7.46, 11.26, 1.03]], M.dark, 0); pad.rotation.x = -Math.PI / 2; pad.position.set(-4.9, 1.42, -3.6); pad.castShadow = false; add(pad);
  const pw = waves(2.2, '#5d646f'); pw.rotation.x = -Math.PI / 2; pw.position.set(-4.9, 1.425, -3.6); add(pw);
  { const f = decal(11.4, 12.6, (t, w, h) => { t.fillStyle = '#ffffff12'; for (let i = 0; i < 46; i++) t.fillRect(i * w / 46, 0, w / 100, h); }); f.rotation.x = -Math.PI / 2; f.position.set(4, 1.415, -3.4); add(f); }
  // 단자 기둥: 뒤로 14° 누운 면
  const post = new Group(), W = 6.2, H = 11.4, U = 4.75, usb = sockets(), { port } = usb.userData; post.position.set(3.2, 1.2, -1.7); post.rotation.x = -.25; add(post);
  const face = slab(W, H, .3, 1.5, usb.userData.holes(U - H / 2), M.post, 0); face.position.y = H / 2; const deep = slab(W, H, .3, 7, [], M.post, -1.5); deep.position.y = H / 2; post.add(face, deep);
  const foot = mesh(new RoundedBoxGeometry(W + .25, .22, .3, 3, .1), M.key2, 0, .22, .05); post.add(foot);
  const line = (y, w, h, r, t, mat) => { const m = slab(w, h, r, .03, [[0, 0, w - t * 2, h - t * 2, Math.max(.01, r - t)]], mat, .025); m.position.y = y; m.castShadow = false; return m; };
  const put = (m, x, y, z = .015) => { m.position.set(x, y, z); post.add(m); };
  put(usb, 0, U, 0); put(box(.42, .14, .03, M.amber), .75, 1.9, .03);
  const cap = new Group(); cap.position.set(0, 8.5, 0); post.add(cap);
  cap.add(mesh(new CylinderGeometry(2, 2.06, .35, 52).rotateX(Math.PI / 2), M.trim, 0, 0, .12), mesh(new TorusGeometry(1.72, .1, 10, 48), M.key2, 0, 0, .3), mesh(new RoundedBoxGeometry(3.7, 1.7, .55, 4, .18), M.key2, .55, 0, .42));
  const v12 = mark(2.5, '12V 180W'); v12.position.set(.5, 0, .71); cap.add(v12);
  const qi = waves(.85, '#dfe5ee'); qi.position.set(-.5, 1.9, .03); post.add(line(1.9, 2.9, 1.25, .1, .03, M.dark), qi);
  // 열린 덮개(앞 가장자리 은색 줄)
  const lid = new Group(); lid.position.set(0, 14.6, -6.4); lid.rotation.x = .12; lid.add(mesh(new RoundedBoxGeometry(18.8, .7, 11, 4, .3), M.trim), mesh(new RoundedBoxGeometry(12.5, .16, .16, 2, .07), M.steel, 0, .1, 5.52)); add(lid);
  // 가죽 무늬 옆 테두리: 위에서 내려와 기어 쪽으로 휘어 이어진다
  for (const k of [-1, 1]) { const c = plate([[-10, 0, .2], [9, 0, .2], [9, 3.1, .5], [3.6, 3.9, 4.5], [.6, 16, .8], [-10, 16, .8]], 1, 2.6, M.grain, 0); c.rotation.y = -Math.PI / 2; c.position.x = k * 11.1 - 1.4; add(c); }
  // 기어 콘솔 + DCT 기어봉(빨간 줄)
  const con = new Group(); con.position.set(0, -.3, 2.2); con.rotation.x = .07; add(con);
  con.add(mesh(new RoundedBoxGeometry(25, 2.6, 34, 5, .9), M.dash, 0, 1.1, 16.5));
  const top = pts => { const m = plate(pts, 1.8, .2, M.trim, 0); m.rotation.x = -Math.PI / 2; return m; };
  const sur = top([[-5.4, -20], [5.4, -20], [5.8, -4], [-5.8, -4]]); sur.position.y = 2.5; const rim = plate([[-5.7, -20.3], [5.7, -20.3], [6.1, -3.7], [-6.1, -3.7]], 1.9, .2, M.steel, 0); rim.rotation.x = -Math.PI / 2; rim.position.y = 2.42; con.add(rim, sur);
  for (const k of [-1, 1]) for (let i = 0; i < 3; i++) con.add(mesh(new RoundedBoxGeometry(2.5, .3, 3.1, 3, .1), M.key2, k * 8.2, 2.45, 6.6 + i * 3.3));
  const bg = new CylinderGeometry(1, 1, 4.8, 56, 14), bp = bg.attributes.position;   // 네모꼴로 퍼지며 주름진 가죽 주머니
  for (let i = 0; i < bp.count; i++) { const t = Math.min(1, Math.max(0, bp.getY(i) / 4.8 + .5)), w = Math.atan2(bp.getZ(i), bp.getX(i)), l = Math.hypot(bp.getX(i), bp.getZ(i)), c = Math.abs(Math.cos(w)), n = Math.abs(Math.sin(w)), k = l * mix(3.9, 1.45, t ** .62) / Math.pow(c ** 5 + n ** 5, .2) * (1 + .035 * Math.sin(w * 8 + t * 9) * (1 - t)); bp.setXYZ(i, Math.cos(w) * k, bp.getY(i), Math.sin(w) * k * 1.2); }
  bg.computeVertexNormals(); con.add(mesh(bg, M.leather, 0, 4.7, 12.2));
  const knob0 = new Group(); knob0.position.set(0, 10.6, 11.6); knob0.rotation.x = -.12; knob0.add(mesh(new RoundedBoxGeometry(3.3, 7, 4.2, 6, 1.35), M.leather), mesh(new RoundedBoxGeometry(3.4, 1.1, 4.2, 3, .4), M.steel, 0, -3.5, 0), box(.34, 5.4, .05, M.red, 0, -.1, 2.1), mesh(new RoundedBoxGeometry(2, .1, 2.4, 2, .04), M.trim, 0, 3.48, .1)); con.add(knob0);
  const hi = new Group(); hi.position.set(0, 3.6, -2.2); add(hi);
  add(dashSkin());
  // 공조: 은색 테두리, 다이얼 2개, 은색 단추
  const ac = new Group(); ac.position.set(0, 15.6, 1.75); ac.rotation.x = -.1; hi.add(ac);
  const key = (w, h, x, y, z) => mesh(new RoundedBoxGeometry(w, h, .24, 2, .08), M.silver, x, y, z);
  ac.add(plate(sym([[14.2, 3.5, 1.5], [13.9, .6, 1.4], [9.6, -3.5, 1.8]]), 1.5, .8, M.steel, 0), plate(sym([[13.75, 3.1, 1.3], [13.4, .7, 1.3], [9.35, -3.1, 1.6]]), 1.4, .4, M.trim, .12), box(10.4, 3.1, .05, M.glass, 0, 1.05, .14));
  for (const k of [-1, 1]) { ac.add(knob(k * 10.4, 1.05, 1.35, .1)); for (const y of [1.85, .25]) ac.add(key(2.1, 1.4, k * 6.8, y, .16)); }
  for (let i = 0; i < 6; i++) ac.add(key(2.9, 1.3, (i - 2.5) * 3.03, -1.95, .16));
  // 송풍구와 공조 사이 표시등·단추 줄
  hi.add(up(plate(sym([[7.4, .95, .8], [8.2, -.85, .5]]), .6, .4, M.trim, 0), 0, 21, -.15, -.2), up(key(4.6, 1.35, 0, 0, 0), 0, 21, -.12, -.2));
  // 가운데 송풍구: 넓은 날개꼴 + 은색 테두리, 가운데 은색 비상등 칸
  const vent = new Group(); vent.position.set(0, 25.3, -1.05); vent.rotation.x = -.06; hi.add(vent);
  vent.add(plate(sym([[18.2, 2.75, .3], [15.4, -.4, 3], [8.4, -3.05, 5]]), 1, .7, M.steel, 0), plate(sym([[17.3, 2.5, .3], [14.9, -.35, 3], [8.2, -2.8, 5]]), 1, .5, M.dark, .06));
  for (const k of [-1, 1]) for (let i = 0; i < 5; i++) { const y = 1.75 - i * .95, L = [11.6, 10.8, 9.9, 8.1, 5][i], v = box(L, .14, .7, M.key2, k * (4 + L / 2), y, .1); v.rotation.x = .35; vent.add(v); }
  const hz = new Group(); hz.position.set(0, -.15, .25); vent.add(hz);
  hz.add(plate(sym([[4.4, 2.5, .5], [3.1, -2.5, .9]]), .5, .7, M.silver, 0), up(plate([[0, .9], [1.15, -.95], [-1.15, -.95]], .25, .08, M.red, 0), 0, -.75, .2), up(plate([[0, .42], [.68, -.68], [-.68, -.68]], .1, .06, M.silver, 0), 0, -.75, .28));
  for (const k of [-1, 1]) { const w = mesh(new RoundedBoxGeometry(.8, 3.1, .3, 3, .14), M.key2, k * 2.85, .1, .1); w.rotation.z = -k * .2; hz.add(w); }
  // 8인치 화면: 양옆 단추 3개 + 다이얼, 아래가 넓은 틀
  const d = new Group(); d.position.set(0, 34.6, -1.4); d.rotation.x = -.09; hi.add(d);
  d.add(plate(sym([[12.7, 7, 1.2], [14.3, -3.6, 2.8], [10.6, -7, 3.2]]), 1.5, 1.6, M.trim, 0), mesh(new RoundedBoxGeometry(17, 9, 3.4, 4, 1), M.dash, 0, -4.6, -3));
  const s = screenMesh(17.4, 10.4); s.position.set(0, .3, .02); d.add(s);
  for (const k of [-1, 1]) { for (let i = 0; i < 3; i++) d.add(mesh(new RoundedBoxGeometry(3, 1.6, .24, 3, .1), M.silver, k * (11 + i * .16), 3.9 - i * 1.78, .02)); d.add(knob(k * 11.5, -3, 1.15, 0)); }
  g.userData = { port, screen: s };
  return g;
}
function knob(x, y, r, z) {
  const g = new Group(); g.position.set(x, y, z);
  g.add(mesh(new CylinderGeometry(r, r * 1.04, 1, 40).rotateX(Math.PI / 2), M.steel, 0, 0, .5), mesh(new CylinderGeometry(r * .84, r * .84, .05, 40).rotateX(Math.PI / 2), M.trim, 0, 0, 1.02));
  return g;
}
function decal(w, h, draw) {
  const c = document.createElement('canvas'), k = 256 / Math.max(w, h); c.width = Math.round(w * k); c.height = Math.round(h * k); draw(c.getContext('2d'), c.width, c.height);
  const map = new CanvasTexture(c); map.colorSpace = SRGBColorSpace; map.anisotropy = 8;
  return new Mesh(new PlaneGeometry(w, h), new MeshBasicMaterial({ map, transparent: true }));
}
const mark = (w, text) => decal(w, .55, (t, W, H) => { t.fillStyle = '#d3d8e0'; t.font = `600 ${H * .82}px system-ui,sans-serif`; t.textAlign = 'center'; t.textBaseline = 'middle'; t.fillText(text, W / 2, H * .55); });
/** 무선충전 표시(점 + 물결). 상표 그림은 쓰지 않는다. */
const waves = (w, color) => decal(w, w, (t, W) => { t.strokeStyle = t.fillStyle = color; t.lineWidth = W * .07; t.lineCap = 'round'; t.beginPath(); t.arc(W / 2, W / 2, W * .08, 0, 7); t.fill(); for (const q of [.2, .34]) for (const a of [0, Math.PI]) { t.beginPath(); t.arc(W / 2, W / 2, W * q, a - .8, a + .8); t.stroke(); } });
function laptop(kind, px = 2.5) {     // 단자 면이 +Z, 사용자 쪽이 +X
  const g = new Group(), D = 21, W = 31, H = 1.5, body = new Group();
  body.position.y = H / 2 + .1; g.add(body);
  body.add(slab(D, H, .45, 2.2, [kind === 'C' ? HOLE_C(px, 0) : HOLE_A(px, 0)], M.alu), slab(D, H, .45, W - 2.2, [], M.alu, -2.2));
  const p = kind === 'C' ? portC() : portA(); p.position.set(px, 0, 0); body.add(p);
  const keys = new InstancedMesh(new BoxGeometry(1.55, .1, 1.6), M.key, 70), m4 = new Matrix4();
  for (let i = 0; i < 70; i++) keys.setMatrixAt(i, m4.makeTranslation(-6.5 + (i / 14 | 0) * 1.9, H / 2 + .03, -2.9 - (i % 14) * 1.94));
  body.add(keys, box(5.6, .02, 10, std('#989da5', .5, .7), 6.6, H / 2 + .01, -W / 2));
  const lid = new Group(); lid.position.set(-D / 2 + .2, H / 2, -W / 2); lid.rotation.z = .24; body.add(lid);
  const back = mesh(new RoundedBoxGeometry(.6, 20, W, 3, .28), M.alu, 0, 10.2, 0); lid.add(back);
  lid.add(box(.02, 19, W - .9, M.trim, .3, 10.3, 0));
  const s = screenMesh(29, 17.6); s.rotation.y = Math.PI / 2; s.position.set(.33, 10.5, 0); lid.add(s);
  g.userData = { port: p, screen: s, lid };
  return g;
}
function phone() {
  const g = new Group(), W = 7.4, L = 15.6, H = .85, b = new Group(); b.position.y = H / 2 + .05; g.add(b);
  b.add(slab(W, H, .4, 1, [HOLE_C(0, 0)], M.trim), slab(W, H, .4, L - 1, [], M.trim, -1));
  const p = portC(); b.add(p);
  const s = screenMesh(W - .6, L - .6); s.rotation.set(-Math.PI / 2, 0, 0); s.position.set(0, H / 2 + .012, -L / 2); b.add(s);
  g.userData = { port: p, screen: s };
  return g;
}

// ---- 늘어지는 케이블 (길이가 변하지 않는 줄) ----
const N = 56;
class Rope {
  constructor(r, scene, via, solid) {
    this.r = r; this.p = null; this.low = []; this.via = via; this.solid = solid;
    this.mesh = mesh(new BoxGeometry(.01, .01, .01), M.cable); scene.add(this.mesh);
  }
  ends(a, da, b, db) {
    this.a = a; this.b = b; this.da = da; this.db = db;
    if (this.p) return;
    const c = new CatmullRomCurve3([a, a.clone().addScaledVector(da, 1.6), ...this.via(a), b.clone().addScaledVector(db, 2.5), b], false, 'centripetal');
    this.seg = c.getLength() * 1.005 / (N - 1); this.p = c.getSpacedPoints(N - 1); this.q = this.p.map(v => v.clone());
  }
  collide() { const { p, r } = this; for (let i = 0; i < N; i++) { this.low[i] = this.solid ? this.solid(p[i], r) : p[i].y < r; if (!this.solid && p[i].y < r) p[i].y = r; } }
  step(count) {
    const { p, q, seg, r } = this, d = V(), fix = () => {
      p[0].copy(this.a); p[1].copy(this.a).addScaledVector(this.da, seg); p[N - 1].copy(this.b); p[N - 2].copy(this.b).addScaledVector(this.db, seg);
    };
    const link = (i, j, len, stiff, minOnly) => {
      d.subVectors(p[j], p[i]); const l = d.length() || 1e-6; if (minOnly && l >= len) return;
      d.multiplyScalar(stiff * .5 * (l - len) / l); p[i].add(d); p[j].sub(d);
    };
    let move = 0;
    while (count--) {
      move = 0;
      for (let i = 0; i < N; i++) {
        d.subVectors(p[i], q[i]).multiplyScalar(this.low[i] ? .72 : .93); q[i].copy(p[i]); p[i].add(d); p[i].y -= .035;
      }
      for (let k = 0; k < 24; k++) {
        fix();
        for (let i = 0; i < N - 1; i++) link(i, i + 1, seg, 1);
        for (let i = 0; i < N - 3; i++) link(i, i + 3, seg * 2.95, .35, true); for (let i = 0; i < N - 6; i++) link(i, i + 6, seg * 5.6, .2, true);     // 뻣뻣함: 꺾이지 않고 둥글게
        this.collide();
      }
      fix();
      for (let i = 0; i < N; i++) move = Math.max(move, p[i].distanceTo(q[i]));
    }
    return move;
  }
  draw() { this.mesh.geometry.dispose(); this.mesh.geometry = new TubeGeometry(new CatmullRomCurve3(this.p), 150, this.r, 12); }
}

// ---- 공용 렌더러 ----
let R = null, dead = false; const stages = new Set();
function renderer() {
  if (R) return R;
  const gl = new WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'low-power' });
  gl.toneMapping = ACESFilmicToneMapping; gl.toneMappingExposure = 1.12; gl.shadowMap.enabled = true; gl.shadowMap.type = PCFShadowMap;
  gl.domElement.addEventListener('webglcontextlost', () => { dead = true; for (const s of stages) s.o.onlost(); });
  const room = new Scene(), wall = new Mesh(new BoxGeometry(40, 24, 40), new MeshBasicMaterial({ color: '#6a7280', side: BackSide })); room.add(wall);
  const lamp = (w, h, x, y, z, k) => { const m = new Mesh(new PlaneGeometry(w, h), new MeshBasicMaterial({ color: new Color(k, k, k * 1.03) })); m.position.set(x, y, z); m.lookAt(0, 0, 0); room.add(m); };
  lamp(18, 9, 0, 11, 4, 9); lamp(7, 14, -17, 4, 6, 5); lamp(5, 14, 17, 3, 8, 3.5); lamp(22, 3, 0, 2, 18, 2); lamp(26, 9, 0, 9, -16, 4.5);
  const pm = new PMREMGenerator(gl), env = pm.fromScene(room, .03).texture; pm.dispose();
  for (const m of Object.values(M)) if (m.isMeshStandardMaterial) m.envMap = env;
  return R = { gl, env };
}
const ease = t => t < 0 ? 0 : t > 1 ? 1 : t * t * (3 - 2 * t);
const mix = (a, b, t) => a + (b - a) * t;

class Stage {
  constructor(canvas, o) {
    this.c = canvas; this.o = o; this.ctx = canvas.getContext('2d'); const { env } = renderer();
    const s = this.scene = new Scene(); s.environment = env;
    const l = this.sun = new DirectionalLight('#fff4e4', 2.1); l.castShadow = true; l.shadow.mapSize.set(1024, 1024); l.shadow.radius = 5; l.shadow.bias = -.0006; l.shadow.normalBias = .03; s.add(l, l.target);
    const f = new Mesh(new PlaneGeometry(400, 400), new ShadowMaterial({ opacity: .42 })); f.rotation.x = -Math.PI / 2; f.receiveShadow = true; s.add(f);
    this.cam = new PerspectiveCamera(26, 2, 1, 600); this.ropes = []; this.labels = []; this.val = {}; this.view = { yaw: 0, pitch: 0, zoom: 1 }; this.on = false; this.frames = 0;
    stages.add(this);
  }
  /** goal = {cam:{t:[x,y,z],yaw,pitch,d}, val:{이름:수}} */
  go(goal, instant) {
    this.view = { yaw: 0, pitch: 0, zoom: 1 };
    if (instant || !this.pose) { this.pose = { ...goal.cam, t: [...goal.cam.t] }; Object.assign(this.val, goal.val); this.tw = null; this.place?.(); for (const r of this.ropes) { r.p = null; } this.place?.(); for (const r of this.ropes) { r.step(260); r.draw(); } this.rest = true; }
    else { this.tw = { at: performance.now(), p0: { ...this.pose, t: [...this.pose.t] }, v0: { ...this.val }, goal }; this.rest = false; }
    this.wake();
  }
  tick(now) {
    if (this.tw) {
      const { at, p0, v0, goal: g } = this.tw, t = (now - at) / 1500, c = ease(t / .62), v = ease((t - .38) / .62), G = g.cam;
      this.pose = { t: G.t.map((x, i) => mix(p0.t[i], x, c)), yaw: mix(p0.yaw, G.yaw, c), pitch: mix(p0.pitch, G.pitch, c), d: mix(p0.d, G.d, c) };
      for (const k in g.val) this.val[k] = mix(v0[k] ?? g.val[k], g.val[k], v);
      if (t >= 1) { this.tw = null; this.restUntil = now + 2500; }
      this.place();
    }
    if (!this.rest) { let m = 0; for (const r of this.ropes) { m = Math.max(m, r.step(2)); r.draw(); } if (!this.tw && (m < .012 || now > this.restUntil)) this.rest = true; }
    return !!this.tw || !this.rest;
  }
  size() {
    const b = this.c.getBoundingClientRect(), k = Math.min(devicePixelRatio || 1, 2); this.w = Math.max(1, b.width); this.h = Math.max(1, b.height);
    const w = Math.round(this.w * k), h = Math.round(this.h * k); if (this.c.width !== w || this.c.height !== h) { this.c.width = w; this.c.height = h; }
  }
  draw() {
    if (dead) return;
    this.size(); const { gl } = renderer(), { pose: P, view: v, cam, c } = this, wide = this.w / this.h;
    const d = P.d * v.zoom * Math.max(1, (P.fit ?? 1.9) / wide), yaw = P.yaw + v.yaw, pitch = Math.min(1.45, Math.max(.05, P.pitch + v.pitch)), t = V(...P.t);
    cam.aspect = wide; cam.position.set(t.x + d * Math.sin(yaw) * Math.cos(pitch), t.y + d * Math.sin(pitch), t.z + d * Math.cos(yaw) * Math.cos(pitch)); cam.lookAt(t);
    cam.near = d / 30; cam.far = d * 6; cam.updateProjectionMatrix();
    const span = Math.min(48, d * .5), L = this.sun; L.position.set(t.x - 18, t.y + 46, t.z + 26); L.target.position.copy(t);
    Object.assign(L.shadow.camera, { left: -span, right: span, top: span, bottom: -span, near: 1, far: 130 }); L.shadow.camera.updateProjectionMatrix();
    if (gl.domElement.width !== c.width || gl.domElement.height !== c.height) gl.setSize(c.width, c.height, false);
    gl.setClearColor(0, 0); gl.render(this.scene, cam);
    this.ctx.clearRect(0, 0, c.width, c.height); this.ctx.drawImage(gl.domElement, 0, 0); this.frames++;
    for (const { el, obj, at } of this.labels) {
      if (el.hidden) continue;
      const p = obj.localToWorld(at.clone()).project(cam), hw = el.offsetWidth / 2 + 6, off = Math.abs(p.x) > 1 || Math.abs(p.y) > 1; el.style.visibility = off ? 'hidden' : ''; if (off) continue;
      el.style.transform = `translate(${Math.min(this.w - hw, Math.max(hw, (p.x + 1) / 2 * this.w))}px,${Math.min(this.h - 20, Math.max(20, (1 - p.y) / 2 * this.h))}px) translate(-50%,-50%)`;
    }
  }
  wake() {
    if (this.raf || !this.on) return;
    this.raf = requestAnimationFrame(now => { this.raf = 0; const more = this.tick(now); this.draw(); if (more) this.wake(); });
  }
  show(on) { this.on = on; if (on) this.wake(); }
  turn(dyaw, dpitch) { const v = this.view; v.yaw = Math.max(-2.6, Math.min(2.6, v.yaw + dyaw)); v.pitch = Math.max(-1, Math.min(1, v.pitch + dpitch)); this.wake(); }
  zoom(k) { this.view.zoom = Math.max(.45, Math.min(1.7, this.view.zoom * k)); this.wake(); }
  reset() { this.view = { yaw: 0, pitch: 0, zoom: 1 }; this.wake(); }
  label(el, obj, at) { this.labels.push({ el, obj, at }); }
}

// ---- 그림 넷 ----
const tailOf = plug => { plug.updateWorldMatrix(true, false); return [V(0, 0, plug.userData.tail).applyMatrix4(plug.matrixWorld), V(0, 0, 1).transformDirection(plug.matrixWorld)]; };
const OUT = 4.6;
/** 플러그를 단자(anchor)의 +Z 앞 off cm에 맞춰 놓는다 */
const seat = (obj, anchor, off) => { anchor.updateWorldMatrix(true, false); obj.position.set(0, 0, off).applyMatrix4(anchor.matrixWorld); obj.quaternion.setFromRotationMatrix(anchor.matrixWorld); };
const cover = (x, img, X, Y, W, H) => { const k = Math.min(W / img.width, H / img.height), w = img.width * k, h = img.height * k; x.drawImage(img, X + (W - w) / 2, Y + (H - h) / 2, w, h); };
const load = src => new Promise(ok => { const i = new Image(); i.onload = () => ok(i); i.onerror = () => ok(null); i.src = src; });
const word = (x, s, X, Y, px, color = '#dfe8f6', w = 600) => { x.fillStyle = color; x.font = `${w} ${px}px "IBM Plex Sans KR",system-ui,sans-serif`; x.textAlign = 'center'; x.textBaseline = 'middle'; x.fillText(s, X, Y); };

/** 차 안쪽 모양에 줄이 닿는 자리: 수납칸 바닥 → 앞턱 → 콘솔, 옆 테두리, 단자 기둥, 기어봉 */
const solidOf = car => {
  car.updateWorldMatrix(true, false); const m = car.matrixWorld.clone(), inv = m.clone().invert(), q = V();
  return (v, r) => {
    q.copy(v).applyMatrix4(inv); const a = Math.abs(q.x); let floor = 0;
    if (a < 12.6 && q.z > -10 && q.z < 34.5) {
      if (q.z < 3 && q.y < 16) { q.x = Math.max(r - 9.5, Math.min(9.5 - r, q.x)); floor = q.z < 2.4 ? 1.42 : 2.3; if (q.x > -.1 && q.x < 6.5) q.z = Math.max(q.z, -1.62 - (q.y - 1.2) * .255 + r); }
      else floor = a > 9.5 - r && q.z < 9.2 ? 4.1 : CONSOLE(q.z);
      const R = (q.y < 5 ? 4.6 : q.y < 14 ? 2.7 : 0) + r, dx = q.x, dz = (q.z - 14.2) / 1.2, l = Math.hypot(dx, dz) || .01; if (l < R) { q.x = dx / l * R; q.z = 14.2 + dz / l * R * 1.2; }
    }
    const hit = q.y < floor + r; if (hit) q.y = floor + r; v.copy(q).applyMatrix4(m); return hit;
  };
};

/** 선이 처음 놓이는 길: 수납칸 바닥 → 앞턱 → 기어 오른쪽 → rest. 플러그가 빠져 있으면 그 앞에서 시작한다 */
const way = (car, a, rest) => { const z = car.worldToLocal(a.clone()).z; return [[5.4, 1.8, Math.max(2, z + 2)], [7.6, 2.8, Math.max(8, z + 5)], ...rest].map(v => car.localToWorld(V(...v))); };

const build = {
  cable(st, o) {
    const s = st.scene;
    const pair = (l, r, w) => {
      const g = new Group(), a = cableEnd(l), b = cableEnd(r), y = k => k === 'A' ? .4 : .32, rr = a.userData.r; s.add(g.add(a, b));
      a.position.set(-w, y(l), 0); a.rotation.y = 2.2; b.position.set(w, y(r), 0); b.rotation.y = -2.2 + Math.PI * 2;
      // rotation: 단자 입이 왼쪽 앞·오른쪽 앞을 본다
      const [pa, da] = tailOf(a), [pb, db] = tailOf(b), R0 = 2.5;
      const pts = [pa, pa.clone().addScaledVector(da, 1.1)];
      for (let i = 0; i <= 14; i++) { const q = -Math.PI * .82 + i / 14 * Math.PI * 3.64; pts.push(V(Math.sin(q) * (R0 + .1 * i / 14), rr + (i > 6 ? rr * 2.1 * Math.min(1, (i - 6) / 2) * (i > 12 ? .5 : 1) : 0), -2.6 - Math.cos(q) * -R0 * .8)); }
      pts.push(pb.clone().addScaledVector(db, 1.1), pb);
      for (const p of pts) p.y = Math.max(p.y, rr);
      g.add(mesh(new TubeGeometry(new CatmullRomCurve3(pts, false, 'centripetal'), 260, rr, 14), M.cable));
      return { g, a, b };
    };
    const A = pair('A', 'A', 7.4), C = pair('C', 'C', 7), X = pair('C', 'A', 7.4), ad = adapter(), ca = adapter('A'); ca.userData.paint(M.forCar); ad.position.set(-2.6, .5, 9.6); ad.rotation.y = -1.05; s.add(ad, ca);
    const lo = o.label('ok'), ln = o.label('no'), lx = o.label('mix'), la = o.label('ad'); st.label(lo, A.a, V(0, 1.9, 4)); st.label(lx, X.a, V(0, 1.9, 4)); st.label(ln, C.a, V(0, 1.7, 4)); st.label(la, ad, V(0, 1.5, 1.4));
    // all: 쓸 케이블(A–A 또는 A–C)과 안 되는 C–C · pick: A–A와 A–C(다른 점은 차 쪽 젠더 하나) · ad: 폰·노트북 쪽 젠더 가까이
    st.place = () => {
      const k = o.state.step, ac = !!o.state.ac, two = !!o.state.adapter, pick = k === 'pick', mix = pick || ac;
      A.g.visible = pick || !ac; X.g.visible = mix; C.g.visible = !pick; A.g.position.z = -1.2; C.g.position.z = 6.6; X.g.position.z = pick ? 6.6 : -1.2;
      ca.visible = pick; la.hidden = !(ad.visible = two && !pick && !ac); if (pick) { X.a.updateWorldMatrix(true, false); ca.position.copy(X.a.localToWorld(V(0, 0, -4.1))).setY(.47); ca.rotation.y = X.a.rotation.y; }   // C 쪽 단자 앞 1.2 cm
      lo.hidden = !A.g.visible || k === 'ad'; lx.hidden = !mix; ln.hidden = pick || k === 'ad';
    };
    st.views = {
      all: { t: [0, 0, 2.4], yaw: 0, pitch: .86, d: 37, fit: 1.35 },
      pick: { t: [-1.6, 0, 2.6], yaw: 0, pitch: .86, d: 36, fit: 1.35 },
      ad: { t: [-2, .4, 9.4], yaw: .75, pitch: .5, d: 13, fit: 1.2 }
    };
    st.goal = () => ({ cam: o.state.step === 'all' && !(o.state.adapter && !o.state.ac) ? { ...st.views.all, t: [0, 0, .9], d: 33 } : st.views[o.state.step], val: {} });
  },
  /** A–C 케이블 하나로 이을 때: 왼쪽 끝은 차, 오른쪽 끝은 폰·노트북. apart → fit(젠더를 끼움) → car → dev. 카메라는 그대로 두고 부품만 움직인다 */
  chain(st, o) {
    const s = st.scene, X = 4.1, Z = -6.2, GAP = 1.9, L = 2.9, usb = sockets(), panel = new Group();
    panel.add(usb, slab(6, 3.7, .3, 1.5, usb.userData.holes(0), M.post), slab(6, 3.7, .3, 1, [], M.post, -1.5)); panel.position.set(-X - USB_X, 1.35, Z);
    const ca = adapter('A'), ad = adapter(), c = cableEnd('C'), a = cableEnd('A'), wire = mesh(new BoxGeometry(.01, .01, .01), M.cable), devs = {};
    ca.userData.paint(M.forCar); ad.userData.paint(M.forDev); s.add(panel, ca, ad, c, a, wire);
    const dev = () => {
      const k = o.state.env === 'phone' ? 'phone' : o.state.usbc ? 'C' : 'A';
      if (!devs[k]) { const g = devs[k] = k === 'phone' ? phone() : laptop(k, -7.4); if (g.userData.lid) g.userData.lid.visible = false; else g.userData.screen.userData.paint((x, w, h) => { x.fillStyle = '#17325c'; x.fillRect(0, 0, w, h); }); g.position.set(k === 'phone' ? X : X + 7.4, 0, Z); s.add(g); }
      for (const n in devs) devs[n].visible = n === k;
      return devs[k];
    };
    const lab = (k, obj, x, y, z) => st.label(o.label(k), obj, V(x, y, z)), dl = { el: o.label('to'), obj: panel, at: V() }; st.labels.push(dl);
    lab('cu', panel, -3.3, 1.35, 0); lab('ca', ca, -1.1, .2, 1.4); lab('c', c, -.9, .2, 1.4); lab('a', a, 1, .2, 1.6); lab('da', ad, 1.1, .2, 1.6); const da = st.labels.at(-1).el;
    st.place = () => {
      const g = dev(), v = st.val, two = o.state.env === 'phone' || !!o.state.usbc, off = GAP * (2 - v.fit); ad.visible = two; da.hidden = !two;
      seat(ca, usb.userData.port, v.car * off); seat(c, ca.userData.port, v.fit * GAP);
      if (two) { seat(ad, g.userData.port, v.dev * off); seat(a, ad.userData.port, v.fit * GAP); } else seat(a, g.userData.port, v.dev * (GAP * 2 + L));
      dl.obj = g.userData.port; dl.at = V(0, .6, -3);
      const [p, d] = tailOf(c), [q, e] = tailOf(a), r = c.userData.r, arc = [1, 2, 3, 4, 5, 6, 7].map(i => { const k = i / 8, w = k * Math.PI; return V(-X * Math.cos(w), r + (p.y - r) * (1 - k) ** 4 + (q.y - r) * k ** 4, mix(p.z, q.z, k) + .9 + 1.7 * Math.sin(w)); });
      wire.geometry.dispose(); wire.geometry = new TubeGeometry(new CatmullRomCurve3([p, p.clone().addScaledVector(d, .7), ...arc, q.clone().addScaledVector(e, .7), q], false, 'centripetal'), 90, r, 12);
    };
    const AT = { apart: [1, 1, 1], fit: [0, 1, 1], car: [0, 0, 1], dev: [0, 0, 0] };
    st.goal = () => { const [fit, car, dev] = AT[o.state.step]; return { cam: { t: [0, .6, -.2], yaw: 0, pitch: .86, d: 28.6, fit: 1.66 }, val: { fit, car, dev } }; };
  },
  connect(st, o) {
    const s = st.scene, car = carUnit(); car.position.set(-19, 0, -8); car.rotation.y = .38; s.add(car);
    const devs = {}, plugs = [cableEnd('A'), cableEnd('A')], ad = adapter(), ca = adapter('A'), c = cableEnd('C'), first = new Group(); ca.userData.paint(M.forCar); first.add(plugs[0], ca, c); s.add(first, plugs[1], ad);   // 차 바로 다음이 차에 꽂을 것 (kit/car.js)
    const rope = new Rope(plugs[0].userData.r, s, a => way(car, a, o.state.env === 'phone' ? [[8.2, 2, 17], [10.5, 1.8, 24], [16, .3, 27]] : [[8.6, 2, 16], [13.4, 1.2, 20], [17, .3, 20]]), solidOf(car)); st.ropes = [rope];
    const lp = o.label('port'), ld = o.label('dev'), la = o.label('ad'), lc = o.label('ca'); st.label(lp, car.userData.port, V(-7, .6, 1)); st.label(la, ad, V(0, 4.2, 1.6)); st.label(lc, ca, V(-5.4, -1.6, 2.4));
    const dl = { el: ld, obj: car, at: V() }; st.labels.push(dl);
    const dev = () => {
      const k = o.state.env === 'phone' ? 'phone' : o.state.usbc ? 'C' : 'A';
      if (!devs[k]) { const g = devs[k] = k === 'phone' ? phone() : laptop(k); g.position.set(k === 'phone' ? 13 : 12, 0, k === 'phone' ? 14 : 6); g.rotation.y = -1.18; s.add(g); }
      for (const n in devs) devs[n].visible = n === k;
      return devs[k];
    };
    const uses = () => o.state.env === 'phone' || o.state.usbc;
    let painted = '', shape = '';
    const paint = async g => {
      const k = [o.state.env, uses(), o.state.done].join(); if (k === painted) return; painted = k;
      const done = o.state.done, [win, apps] = await Promise.all([load(o.img.installer), load(o.img.myapps)]); if (k !== painted) return;
      car.userData.screen.userData.paint((x, w, h) => { if (done && apps) x.drawImage(apps, 0, 0, w, h); else word(x, o.text.carScreen, w / 2, h / 2, 60, '#6d7f9b'); });
      g.userData.screen.userData.paint((x, w, h) => {
        if (o.state.env === 'phone') { word(x, o.text.phoneApp, w / 2, h * .2, 76); x.fillStyle = done ? '#1f9d5c' : '#2f7cf6'; x.beginPath(); x.roundRect(w * .12, h * .62, w * .76, h * .1, 40); x.fill(); word(x, done ? o.text.done : o.text.install, w / 2, h * .67, 84, '#fff', 700); }
        else if (o.state.env === 'linux') { x.fillStyle = '#d7e2f2'; x.font = '600 34px ui-monospace,Consolas,monospace'; x.textAlign = 'left'; x.fillText('$ bash install.sh', 60, 90); }
        else { x.fillStyle = '#27405f'; x.fillRect(0, 0, w, h); if (win) { const W = h * .9 * win.width / (win.height - 30); x.drawImage(win, 0, 30, win.width, win.height - 30, (w - W) / 2, h * .04, W, h * .9); } }
      });
      st.wake();
    };
    st.place = () => {
      const g = dev(), v = st.val, a = uses(), x = !!o.state.ac; ad.visible = a; la.hidden = !a || o.state.step === 'all'; lc.hidden = !x || o.state.step !== 'car'; paint(g);
      plugs[0].visible = !x; ca.visible = c.visible = x; ad.userData.paint(x ? M.forDev : M.adapter);
      seat(x ? ca : plugs[0], car.userData.port, v.car * OUT); seat(c, ca.userData.port, 0); if (shape !== (shape = [o.state.env === 'phone', a, x].join())) rope.p = null;
      if (a) { seat(ad, g.userData.port, v.ad * OUT); seat(plugs[1], ad.userData.port, v.dev * OUT); } else seat(plugs[1], g.userData.port, v.dev * OUT);
      dl.obj = g; dl.at = o.state.env === 'phone' ? V(0, 5.5, -13) : V(-14, 22.5, -15);
      rope.ends(...tailOf(x ? c : plugs[0]), ...tailOf(plugs[1]));
    };
    const near = (obj, z, yaw, pitch, d) => { obj.updateWorldMatrix(true, false); const p = V(0, 0, z).applyMatrix4(obj.matrixWorld); return { t: [p.x, p.y, p.z], yaw, pitch, d, fit: 1.35 }; };
    st.goal = () => {
      const g = dev(), a = uses(), k = o.state.step, V1 = { car: 1, dev: 1, ad: 1 }, seq = o.seq(), n = seq.indexOf(k);
      seq.slice(0, k === 'all' ? seq.length : n + 1).forEach(x => { if (x in V1) V1[x] = 0; });
      const ph = o.state.env === 'phone', all = { t: ph ? [-7, 17, 2] : [-3, 19.5, 0], yaw: .55, pitch: .44, d: ph ? 120 : 140, fit: ph ? 1 : 1.12 };
      const gp = g.userData.port, cam = k === 'car' ? near(car.userData.port, 3.4, .62, .62, 36) : k === 'ad' ? near(gp, 1.6, -.42, .38, 23) : k === 'dev' ? near(gp, a ? 3.4 : 1.6, -.42, .38, 25) : all;
      return { cam, val: V1 };
    };
  },
  finish(st, o) {
    const s = st.scene, car = carUnit(); car.rotation.y = .3; s.add(car);
    const p = cableEnd('A'); s.add(p); const q = cableEnd('A'); q.position.set(27, .4, 20); q.rotation.y = -2.2; s.add(q);
    const rope = new Rope(p.userData.r, s, a => way(car, a, [[8.6, 2, 16], [12.5, 1.9, 21], [19, .3, 22]]), solidOf(car)); st.ropes = [rope]; st.label(o.label('port'), car.userData.port, V(-9.5, .6, 1));
    let last = null;
    st.place = () => {
      const out = o.state.step === 'out';
      if (last !== out) { last = out; load(out ? o.img.dash : o.img.myapps).then(i => { if (last !== out) return; car.userData.screen.userData.paint((x, w, h) => i && x.drawImage(i, 0, 0, w, h)); st.wake(); }); }
      seat(p, car.userData.port, st.val.car * 6);
      rope.ends(...tailOf(p), ...tailOf(q));
    };
    st.goal = () => ({ cam: { t: [1, 22.5, 0], yaw: .5, pitch: .42, d: 116, fit: 1.1 }, val: { car: o.state.step === 'out' ? 1 : 0 } });
  },
  stick(st, o) {
    const s = st.scene, car = carUnit(); s.add(car); const m = memoryStick(); s.add(m);
    car.userData.screen.userData.paint((x, w, h) => word(x, o.text.carScreen, w / 2, h / 2, 60, '#6d7f9b'));
    st.label(o.label('port'), car.userData.port, V(-6, .6, 1));
    st.place = () => seat(m, car.userData.port, st.val.m * 6);
    st.goal = () => ({ cam: { t: [2.2, 6.6, -1], yaw: -.2, pitch: .6, d: 37, fit: 1.4 }, val: { m: o.state.step === 'in' ? 0 : 1 } });
  }
};

export { plugA, plugC, portA, portC, cableEnd, adapter, carUnit, Stage, V };

/** kind, 캔버스, 옵션 → 조작 손잡이. WebGL이 없으면 예외(페이지는 원래 그림을 그대로 둔다). */
window.I30Guide3D = {
  mount(kind, canvas, o) { const st = new Stage(canvas, o); build[kind](st, o); st.update = instant => st.go(st.goal(), instant); st.update(true); return st; }
};
