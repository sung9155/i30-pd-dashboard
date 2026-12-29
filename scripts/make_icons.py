# Usage: python scripts/make_icons.py <out dir>  -> ic_launcher*.png (apps/dashboard: i30, the launcher's, and one per car: CarModel.ICONS), hub.png (apps/hub ic_launcher)
"""Icon mockups in the OEM all-menu style (glossy blue, soft glow), 4x supersampled."""
import math, pathlib, sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont
OUT = sys.argv[1]
K = 4; N = 128 * K

def lin(size, top, bot):
    g = Image.new('RGBA', size)
    d = ImageDraw.Draw(g)
    for y in range(size[1]):
        t = y / max(1, size[1] - 1)
        d.line((0, y, size[0], y), fill=tuple(int(top[i] + (bot[i] - top[i]) * t) for i in range(4)))
    return g

def masked(fill, mask):
    out = Image.new('RGBA', mask.size, (0, 0, 0, 0)); out.paste(fill, (0, 0), mask); return out

def gloss(base, mask):
    # top highlight band, like the OEM icons
    hl = Image.new('L', mask.size, 0); d = ImageDraw.Draw(hl)
    w, h = mask.size; d.ellipse((-w * 0.2, -h * 0.75, w * 1.2, h * 0.48), fill=90)
    hl = Image.composite(hl, Image.new('L', mask.size, 0), mask)
    white = Image.new('RGBA', mask.size, (255, 255, 255, 255))
    base.paste(white, (0, 0), hl.filter(ImageFilter.GaussianBlur(K * 2)))
    return base

def glow(img):
    a = img.split()[3].filter(ImageFilter.GaussianBlur(K * 6))
    g = Image.new('RGBA', img.size, (40, 140, 255, 0)); g.putalpha(a.point(lambda v: v * 0.30))
    out = Image.new('RGBA', img.size, (0, 0, 0, 0)); out.alpha_composite(g); out.alpha_composite(img); return out

BLUE_T, BLUE_B = (110, 190, 255, 255), (20, 70, 170, 255)

def car(name):
    """The dashboard's icon (owner 12-25: B): a dark face, the car's name large, one rpm arc; no name = a needle there instead."""
    k = 8; n = 128 * k; c = n / 2; r = n * 0.44; rr = r * 0.90; w = k * 8.5
    m = Image.new('L', (n, n), 0); ImageDraw.Draw(m).ellipse((c - r, c - r, c + r, c + r), fill=255)
    img = masked(lin((n, n), (28, 66, 128, 255), (8, 22, 54, 255)), m); d = ImageDraw.Draw(img)
    at = lambda q, a: (c + q * math.cos(math.radians(a)), c + q * math.sin(math.radians(a)))
    def dot(p, q, col): d.ellipse((p[0] - q, p[1] - q, p[0] + q, p[1] + q), fill=col)
    for a0, a1, col in ((150, 390, (52, 92, 156, 255)), (330, 390, (255, 80, 60, 255)), (150, 312, (104, 190, 255, 255))):
        d.arc((c - rr, c - rr, c + rr, c + rr), a0, a1, fill=col, width=int(w))
        for a in (a0, a1): dot(at(rr - w / 2, a), w / 2, col)
    if name:
        path = str(pathlib.Path(__file__).resolve().parent.parent / 'apps/dashboard/res/raw/chakra_petch_bold.ttf')
        f = ImageFont.truetype(path, int(n * 0.30 / 0.70)); b = f.getbbox(name); most = r * 1.34
        if b[2] - b[0] > most: f = ImageFont.truetype(path, int(f.size * most / (b[2] - b[0]))); b = f.getbbox(name)
        s = int(2.2 * k / 2); d.text((c - (b[0] + b[2]) / 2, c + n * 0.015 - (b[1] + b[3]) / 2), name, font=f, fill=(255, 255, 255, 255), stroke_width=s, stroke_fill=(255, 255, 255, 255))
    else:
        o = (c, c + n * 0.06); tip = at(r * 0.62, 312); d.line((o, tip), fill=(255, 255, 255, 255), width=int(k * 7)); dot(tip, k * 3.5, (255, 255, 255, 255)); dot(o, k * 10, (255, 255, 255, 255))
    a = img.split()[3].filter(ImageFilter.GaussianBlur(k * 5)); g = Image.new('RGBA', (n, n), (40, 140, 255, 0)); g.putalpha(a.point(lambda v: int(v * 0.22)))
    g.alpha_composite(img); return g

def grid():
    m = Image.new('L', (N, N), 0); d = ImageDraw.Draw(m)
    s, g0 = N * 0.34, N * 0.07
    x0 = (N - 2 * s - g0) / 2
    for i in range(2):
        for j in range(2):
            x, y = x0 + i * (s + g0), x0 + j * (s + g0)
            d.rounded_rectangle((x, y, x + s, y + s), radius=s * 0.24, fill=255)
    body = gloss(masked(lin((N, N), BLUE_T, BLUE_B), m), m)
    # one tile in accent (the dashboard), like a highlighted app
    acc = Image.new('L', (N, N), 0); ImageDraw.Draw(acc).rounded_rectangle((x0, x0, x0 + s, x0 + s), radius=s * 0.24, fill=255)
    body.paste(gloss(masked(lin((N, N), (120, 230, 255, 255), (0, 130, 170, 255)), acc), acc), (0, 0), acc)
    return glow(body)

icons = {'ic_launcher': car('i30'), 'hub': grid(), **{'ic_launcher_' + n.lower(): car(n) for n in ('AD', 'JS', 'LF', 'IG', 'OS', 'TL', 'QX', 'TM')}}
for k, v in icons.items():
    v.resize((128, 128), Image.LANCZOS).save(f'{OUT}/{k}.png')
