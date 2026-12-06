"""Generate the launcher wallpaper from scratch (no third-party assets).

The image is procedurally drawn: gradient sky, nebula, stars and a ringed
planet. Everything is generated from a fixed random seed, so the result is
reproducible and free of any external licensing obligations.

Usage:
    pip install pillow numpy
    python3 tools/gen_wall.py
"""
import argparse
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
parser = argparse.ArgumentParser(description="Generate the launcher wallpaper.")
parser.add_argument("--seed", type=int, default=20261206, help="random seed")
parser.add_argument("--out", default=str(ROOT / "assets" / "wall.jpg"), help="output JPEG path")
args = parser.parse_args()
OUT = Path(args.out)

W, H = 3840, 2160
rng = np.random.default_rng(args.seed)
xs = np.linspace(0.0, 1.0, W, dtype=np.float32)
ys = np.linspace(0.0, 1.0, H, dtype=np.float32)
X, Y = np.meshgrid(xs, ys)


def smoothstep(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def glow(cx, cy, r):
    return np.exp(-(((X - cx) ** 2 + (Y - cy) ** 2) / (r * r)) * 3.0)


# ---------------- base gradient ----------------
top = np.array([0.019, 0.027, 0.049], np.float32)
bot = np.array([0.003, 0.004, 0.009], np.float32)
img = top * (1.0 - Y[..., None]) + bot * Y[..., None]

img += glow(0.88, 0.80, 0.55)[..., None] * np.array([0.050, 0.135, 0.165], np.float32)
img += glow(0.99, 0.26, 0.42)[..., None] * np.array([0.080, 0.032, 0.120], np.float32)
img += glow(0.70, 1.05, 0.40)[..., None] * np.array([0.018, 0.070, 0.080], np.float32)


# ---------------- nebula ----------------
def noise_layer(scale):
    sh = max(3, int(270 / scale))
    sw = max(3, int(480 / scale))
    base = rng.random((sh, sw)).astype(np.float32)
    im = Image.fromarray((base * 255).astype(np.uint8)).resize((480, 270), Image.BICUBIC)
    return np.asarray(im, np.float32) / 255.0


fbm = noise_layer(6) * 1.0 + noise_layer(3) * 0.55 + noise_layer(1.5) * 0.30
fbm = (fbm - fbm.min()) / (fbm.max() - fbm.min())
fbm = fbm ** 2.4
xs2 = np.linspace(0.0, 1.0, 480, dtype=np.float32)
ys2 = np.linspace(0.0, 1.0, 270, dtype=np.float32)
X2, Y2 = np.meshgrid(xs2, ys2)


def glow2(cx, cy, r):
    return np.exp(-(((X2 - cx) ** 2 + (Y2 - cy) ** 2) / (r * r)) * 3.0)


neb_mask = glow2(0.76, 0.88, 0.40) + glow2(0.97, 0.45, 0.30) * 0.8
neb = fbm * neb_mask
neb_up = np.asarray(
    Image.fromarray(np.clip(neb * 255, 0, 255).astype(np.uint8)).resize((W, H), Image.BILINEAR),
    np.float32,
) / 255.0
mix = np.clip((X - 0.52) * 1.3 + (Y - 0.50) * 0.9, 0.0, 1.0)[..., None]
teal = np.array([0.09, 0.33, 0.40], np.float32)
violet = np.array([0.36, 0.12, 0.44], np.float32)
img += neb_up[..., None] * (teal * (1.0 - mix) + violet * mix) * 0.55

# ---------------- stars ----------------
star_layer = Image.new("RGB", (W, H), (0, 0, 0))
sd = ImageDraw.Draw(star_layer)
count = 1450
px = rng.random(count)
py = rng.random(count) ** 1.15  # slightly denser towards the top
for i in range(count):
    x, y = px[i] * W, py[i] * H
    b = 0.14 + 0.72 * rng.random() ** 3.4
    col = (
        int(255 * b * rng.uniform(0.85, 1.0)),
        int(255 * b * rng.uniform(0.9, 1.0)),
        int(255 * b * rng.uniform(0.95, 1.0)),
    )
    r = 0.9 + 2.0 * rng.random() ** 4
    sd.ellipse([x - r, y - r, x + r, y + r], fill=col)
stars = np.asarray(star_layer, np.float32) / 255.0

glow_layer = Image.new("RGB", (W, H), (0, 0, 0))
gd = ImageDraw.Draw(glow_layer)
for i in range(45):
    x, y = rng.random() * W, rng.random() ** 1.2 * H
    r = rng.uniform(2.0, 3.5)
    gd.ellipse([x - r, y - r, x + r, y + r], fill=(255, 255, 255))
glow_layer = glow_layer.filter(ImageFilter.GaussianBlur(7))
stars += np.asarray(glow_layer, np.float32) / 255.0 * 0.7
img += stars * 0.9

# ---------------- planet + ring ----------------
HW, HH = W // 2, H // 2
xh = np.linspace(0.0, 1.0, HW, dtype=np.float32)
yh = np.linspace(0.0, 1.0, HH, dtype=np.float32)
Xh, Yh = np.meshgrid(xh, yh)

cx, cy = 0.83, 0.72
Rp = 0.28 * H
dx = (Xh - cx) * W
dy = (Yh - cy) * H
d = np.sqrt(dx * dx + dy * dy) / Rp
inside = 1.0 - smoothstep(0.992, 1.004, d)
light = np.clip(-(dx / Rp * 0.50 + dy / Rp * 0.97), 0.0, 1.0)

# ring geometry
ang = np.deg2rad(-14.0)
ca, sa = np.cos(ang), np.sin(ang)
u = dx * ca + dy * sa
v = -dx * sa + dy * ca
a, b = Rp * 1.80, Rp * 0.34
q = (u / a) ** 2 + (v / b) ** 2
ring_line = np.exp(-((q - 1.0) / 0.05) ** 2)
ring_fade = np.clip(1.0 - np.abs(u) / (a * 1.22), 0.0, 1.0)
ring_alpha = (ring_line * ring_fade * 0.42)[..., None]
ring_col = np.array([0.50, 0.74, 0.80], np.float32)

layer = ring_alpha * ring_col * (v < 0)[..., None]  # far side of the ring

# planet body hides the far side of the ring
base_col = np.array([0.007, 0.009, 0.015], np.float32)
tex = noise_layer(2.5)
tex = np.asarray(
    Image.fromarray(np.clip(tex * 255, 0, 255).astype(np.uint8)).resize((HW, HH), Image.BILINEAR),
    np.float32,
) / 255.0
limb_shade = smoothstep(0.45, 1.0, d) * light
body = (
    base_col
    + limb_shade[..., None] * np.array([0.010, 0.030, 0.038], np.float32)
    + (tex[..., None] - 0.5) * 0.008
)
layer = layer * (1.0 - inside[..., None]) + body * inside[..., None]

rim = np.exp(-((d - 1.0) / 0.014) ** 2) * light
layer += rim[..., None] * np.array([0.18, 0.55, 0.65], np.float32) * 0.62
atmo = np.exp(-((d - 1.0) / 0.09) ** 2) * smoothstep(1.0, 1.01, d) * light
layer += atmo[..., None] * np.array([0.06, 0.22, 0.30], np.float32)

# near side of the ring passes in front of the planet
layer += ring_alpha * ring_col * (v >= 0)[..., None]

planet = np.asarray(
    Image.fromarray(np.clip(layer * 255, 0, 255).astype(np.uint8)).resize((W, H), Image.BILINEAR),
    np.float32,
) / 255.0
img += planet

# ---------------- vignette + readability ----------------
vig = 1.0 - 0.38 * ((X - 0.5) ** 2 + (Y - 0.5) ** 2) * 1.8
read = 1.0 - 0.10 * glow(0.36, 0.44, 0.42)
img *= np.clip(vig, 1.0, 99.0)[..., None] * read[..., None]

# ---------------- grain / dither ----------------
img += rng.normal(0.0, 0.0045, (H, W, 1)).astype(np.float32)
img = np.clip(img, 0.0, 1.0)

OUT.parent.mkdir(parents=True, exist_ok=True)
Image.fromarray((img * 255.0 + 0.5).astype(np.uint8)).save(
    OUT, "JPEG", quality=88, subsampling=2, optimize=True
)
print(f"written {OUT} ({OUT.stat().st_size // 1024} KiB)")
