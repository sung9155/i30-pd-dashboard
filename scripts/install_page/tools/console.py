"""The page's console pictures from poster.mjs's big one: AVIF and WebP, clear background.  python console.py <big.png> <out dir>"""
import sys, pathlib
from PIL import Image

big = Image.open(sys.argv[1]).convert("RGBA"); out = pathlib.Path(sys.argv[2]); U = big.width / 100
for name, (x0, x1, w), qa, qw in (("console", (0, 100, 2800), 46, 72), ("console_s", (35, 65, 1200), 46, 72)):
    im = big.crop((round(x0 * U), 0, round(x1 * U), big.height))
    im = im.resize((w, round(im.height * w / im.width)), Image.LANCZOS)
    im.save(out / f"{name}.avif", quality=qa, speed=3); im.save(out / f"{name}.webp", quality=qw, method=6)
    print(name, im.size, (out / f"{name}.avif").stat().st_size, (out / f"{name}.webp").stat().st_size)
