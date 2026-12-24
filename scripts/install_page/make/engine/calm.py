"""docs/install/kit/calm.bin: 차분한 순정+'s loops (apps/dashboard/assets/engineexhaust, computed from pulses, no recording) as IMA ADPCM,
a quarter of their size, for the install page's WebSynth; a loop the copy would be nearer than KEEP dB to stays as it is.  python calm.py"""
import array, math, pathlib, re, struct
R = pathlib.Path(__file__).resolve().parents[4]; A = R / "apps/dashboard/assets/engineexhaust"
java = pathlib.Path(__file__).with_name("WebSynth.java").read_text(encoding="utf-8")
STEP = [int(x) for x in re.search(r"STEP=\{([\d,]+)\}", java)[1].split(",")]; INDEX = [-1, -1, -1, -1, 2, 4, 6, 8]; KEEP = 30


def step(v, k, c):
    s = STEP[k]; d = (s >> 3) + (s if c & 4 else 0) + (s >> 1 if c & 2 else 0) + (s >> 2 if c & 1 else 0)
    return max(-32768, min(32767, v - d if c & 8 else v + d)), max(0, min(88, k + INDEX[c & 7]))


def code(pcm, k0):
    v, k, nib, err = pcm[0], k0, [], 0.0
    for x in pcm:   # the nibble whose result is nearest, by trying all sixteen
        c = min(range(16), key=lambda c: abs(step(v, k, c)[0] - x)); v, k = step(v, k, c); nib.append(c); err += (v - x) ** 2
    if len(nib) & 1: nib.append(0)
    return bytes(a | b << 4 for a, b in zip(nib[::2], nib[1::2])), err


props = dict(l.split("=", 1) for l in (A / "bank.properties").read_text(encoding="utf-8").splitlines() if "=" in l and not l.startswith("#"))
out, worst, total, kept = [], 1e9, 0, 0
for layer, key in enumerate(("calm.off", "calm.on", "calm.thump")):
    for item in props[key].split(","):
        name, rpm, _ = item.split(":"); pcm = array.array("h", (A / name).read_bytes())
        k0 = min((abs(STEP[k] * 1.5 - max(abs(pcm[i + 1] - pcm[i]) for i in range(min(40, len(pcm) - 1)))), k) for k in range(89))[1]
        data, err = code(pcm, k0); rms = math.sqrt(sum(x * x for x in pcm) / len(pcm)); db = 20 * math.log10(rms / max(1e-9, math.sqrt(err / len(pcm)))); total += len(pcm) * 2; raw = db < KEEP; worst = min(worst, 1e9 if raw else db); kept += raw
        out.append(struct.pack("<BII", layer | raw << 7, round(float(rpm) * 1000), len(pcm)) + (pcm.tobytes() if raw else struct.pack("<hB", pcm[0], k0) + data))
b = struct.pack("<H", len(out)) + b"".join(out); (R / "docs/install/kit/calm.bin").write_bytes(b)
print(len(out), "loops", total, "->", len(b), "B,", kept, "loops as they were, worst signal to error of the others", round(worst, 1), "dB")
