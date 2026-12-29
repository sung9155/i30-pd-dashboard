// The 벨로스터 (JS) mesh of 내 차: upstream's "2022 Hyundai Veloster N" conversion cut down to what the head unit draws well.
//   npm install --prefix build/lod --ignore-scripts meshoptimizer@0.25.0     (MIT, development only)
//   node scripts/car3d_veloster.mjs <reikop/veloster-n-dashboard checkout>/apps/dashboard/assets/car3d
// Reads veloster_n.bin and the two lamp pictures there, writes modelpack/veloster/. This script has the repository's licence; its input
// and output are not: CC BY-NC-SA 4.0, modelpack/veloster/LICENSE.txt. Same input, same output, byte for byte.
// After a change: scripts/modelpack.py, and its size and sha256 into ModelPack.java.
//
// Same file format as i30n.bin (scripts/car3d_model.py). What changes against upstream's file:
//   * fewer triangles, chosen from the same vertices (their normals, colours and lamp groups stay exact)
//   * hinged part numbers as ours (CarModel): its one left door is DOOR_FL, its right doors DOOR_FR and DOOR_RR, no DOOR_RL
import {readFileSync, writeFileSync, copyFileSync, mkdirSync} from 'node:fs';
import {fileURLToPath, pathToFileURL} from 'node:url';
const root = new URL('../', import.meta.url), here = p => fileURLToPath(new URL(p, root));
const {MeshoptSimplifier: simplify, MeshoptEncoder: encoder} = await import(process.env.MESHOPT ? pathToFileURL(process.env.MESHOPT) : new URL('build/lod/node_modules/meshoptimizer/index.module.js', root));
await Promise.all([simplify.ready, encoder.ready]);
const from = process.argv[2], out = process.argv[3] || here('modelpack/veloster');
if (!from) throw Error('give the folder with veloster_n.bin');

const BODY = 0, LAMP = 1, GLASS = 2, PLATE = 3, FIXED = 0, WHEEL = 1, CALLIPER = 2, HINGE = 3, PAINT = 8;
// upstream DOOR_L DOOR_RF DOOR_RR BONNET HATCH MIRROR_L MIRROR_R ENGINE -> ours (CarModel)
const PART = [0, 1, 3, 4, 5, 6, 7, 8], ENGINE = 8;
const STRIDE = 28;
/** The front plate this much further out, metres: the grille's mesh came through it in dots. */
const PLATE_OUT = 0.012;
/** What a connected piece is: the paint, a bright badge or letter, outer trim (the N's red lines, grille, diffuser), or the
 *  cabin and what else is matte. n: its triangles, c: its mean colour, a: its gloss (0..255). */
const PAINTED = 0, BADGE = 1, TRIM = 2, CABIN = 3, KINDS = 4;
function kind(program, paint, n, c, a) {
    if (program !== BODY) return TRIM;
    if (paint) return PAINTED;
    if (Math.min(...c) > 150 && n < 200) return BADGE;
    return a > 50 ? TRIM : CABIN;
}
/** Share of the triangles kept and the largest error, metres. */
function budget(program, motion, corner, k) {
    if (program === PLATE || k === BADGE) return null;
    if (program === GLASS) return [0.5, 0.004];
    if (program === LAMP) return [0.28, 0.01];
    if (motion === WHEEL) return [0.55, 0.01];
    if (motion === CALLIPER) return [0.4, 0.01];
    if (motion === HINGE && corner === ENGINE) return [0.35, 0.03];
    if (motion === HINGE && corner >= 6) return [0.8, 0.004];
    if (k === PAINTED) return [motion === HINGE && corner === 4 ? 0.28 : 0.47, 0.02];
    if (motion === HINGE && corner < 4) return [0.45, 0.01];   // the pillars' black trim on the doors
    return k === TRIM ? [0.42, 0.02] : [0.16, 0.05];
}

const mesh = readFileSync(from + '/veloster_n.bin');
if (mesh.toString('ascii', 0, 4) !== 'VN3D' || mesh.readUInt32LE(4) !== 3) throw Error('Unexpected mesh');
const count = mesh.readUInt32LE(8), head = Buffer.from(mesh.subarray(0, 12)), parts = [head];
let o = 12, before = 0, after = 0;
for (let i = 0; i < count; i++) {
    const h = Buffer.from(mesh.subarray(o, o + 24)), program = h[0], motion = h[1];
    if (motion === HINGE) h[2] = PART[h[2]];
    const vertices = h.readUInt32LE(16), size = h.readUInt32LE(20), v = mesh.subarray(o + 24, o + 24 + vertices * STRIDE);
    o += 24 + vertices * STRIDE;
    const src = Uint32Array.from(new Uint16Array(mesh.buffer.slice(mesh.byteOffset + o, mesh.byteOffset + o + size * 2)));
    o += (size * 2 + 3) & ~3; before += size / 3;
    const xyz = new Float32Array(vertices * 3), attr = new Float32Array(vertices * 6), group = new Uint16Array(vertices);
    for (let k = 0; k < vertices; k++) {
        const at = k * STRIDE; group[k] = v.readUInt16LE(at + 18);
        for (let j = 0; j < 3; j++) { xyz[k * 3 + j] = v.readFloatLE(at + j * 4); attr[k * 6 + j] = v.readInt16LE(at + 12 + j * 2) / 32767; attr[k * 6 + 3 + j] = v[at + 20 + j] / 255; }
        if (program === LAMP) { attr[k * 6 + 3] = v.readUInt16LE(at + 24) / 65535; attr[k * 6 + 4] = v.readUInt16LE(at + 26) / 65535; attr[k * 6 + 5] = group[k]; }
    }
    // normals weigh most on the paint (its reflection shows every one), colours on the trim (the N's red lines)
    const weigh = paint => program === LAMP ? [.005, .005, .005, .07, .07, 1] : paint ? [.05, .05, .05, .02, .02, .02] : [.01, .01, .01, .15, .15, .15];
    // connected pieces (vertices welded by position), sorted by kind and cut down kind by kind
    const at = new Map(), root = Int32Array.from({length: vertices}, (_, k) => { const p = [0, 1, 2].map(j => Math.round(xyz[k * 3 + j] * 1e4)).join(); if (!at.has(p)) at.set(p, k); return at.get(p); });
    const find = k => { while (root[k] !== k) k = root[k] = root[root[k]]; return k; };
    for (let k = 0; k < size; k += 3) { const r = find(src[k]); root[find(src[k + 1])] = r; root[find(src[k + 2])] = r; }
    const piece = new Map();
    for (let k = 0; k < size; k++) {
        const paint = program === BODY && group[src[k - k % 3]] === PAINT, r = find(src[k]) * 2 + +paint, q = piece.get(r) || {paint, n: 0, sum: [0, 0, 0, 0], idx: []};
        piece.set(r, q); q.n++; q.idx.push(src[k]); for (let j = 0; j < 4; j++) q.sum[j] += v[src[k] * STRIDE + 20 + j];
    }
    const sets = Array.from({length: KINDS}, () => []), kept = [];
    for (const q of piece.values()) { const s = sets[kind(program, q.paint, q.n / 3, q.sum.slice(0, 3).map(x => x / q.n), q.sum[3] / q.n)]; for (const x of q.idx) s.push(x); }
    sets.forEach((list, k) => {
        const idx = Uint32Array.from(list), b = budget(program, motion, h[2], k);
        if (!b || idx.length < 300) { kept.push(...idx); return; }
        const [r] = simplify.simplifyWithAttributes(idx, xyz, 3, attr, 6, weigh(k === PAINTED), null, Math.floor(idx.length * b[0] / 3) * 3, b[1], ['Permissive', 'ErrorAbsolute', 'Prune']);
        kept.push(...r);
        if (process.env.V) console.log(i, program, motion, h[2], 'kind', k, idx.length / 3, '->', r.length / 3);
    });
    if (program === PLATE) for (let k = 0; k < vertices; k++) if (xyz[k * 3 + 2] > 0) v.writeFloatLE(xyz[k * 3 + 2] + PLATE_OUT, k * STRIDE + 8);
    const indices = Uint32Array.from(kept);
    const [remap, n] = encoder.reorderMesh(indices, true, false);   // vertex cache order; also rewrites indices
    const packed = Buffer.alloc(n * STRIDE);
    remap.forEach((to, k) => { if (to < n) v.copy(packed, to * STRIDE, k * STRIDE, (k + 1) * STRIDE); });
    h.writeUInt32LE(n, 16); h.writeUInt32LE(indices.length, 20);
    const ib = Buffer.alloc((indices.length * 2 + 3) & ~3); indices.forEach((x, k) => ib.writeUInt16LE(x, k * 2));
    parts.push(h, packed, ib); after += indices.length / 3;
}
const spots = Buffer.from(mesh.subarray(o));
for (let k = 0; k < spots.readUInt32LE(0); k++) { const at = 4 + k * 32 + 1; if (spots[at]) spots[at] = PART[spots[at] - 1] + 1; }
parts.push(spots);
mkdirSync(out, {recursive: true});
writeFileSync(out + '/js.bin', Buffer.concat(parts));
for (const f of ['lamp_base.png', 'lamp_glow.png']) copyFileSync(from + '/' + f, out + '/' + f);
console.log('triangles', before, '->', after, 'bytes', mesh.length, '->', Buffer.concat(parts).length);
