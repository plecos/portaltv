# Draws Portal's launcher icon (app/src/main/res/drawable/ic_launcher_*.xml) at Play's 512x512,
# showing the adaptive icon's visible 72 of 108 units, as a launcher does.
import math, sys
import numpy as np
from PIL import Image

OUT = int(sys.argv[2]) if len(sys.argv) > 2 else 512
RING_ONLY = len(sys.argv) > 3
SS = 4
N = OUT * SS
LO, HI = (20.0, 88.0) if RING_ONLY else (18.0, 90.0)   # viewport units shown

u = LO + (np.arange(N) + 0.5) / N * (HI - LO)
X, Y = np.meshgrid(u, u)
DX, DY = X - 54, Y - 54
R = np.hypot(DX, DY)

def argb(h):
    h = h.lstrip('#')
    return np.array([int(h[i:i + 2], 16) / 255 for i in (2, 4, 6, 0)])  # r g b a

def gradient(t, stops):
    offs = np.array([o for o, _ in stops]); cols = np.array([argb(c) for _, c in stops])
    t = np.clip(t, offs[0], offs[-1])
    return np.stack([np.interp(t, offs, cols[:, k]) for k in range(4)], -1)

def over(dst, src, mask):
    # Source-over in premultiplied colour, keeping alpha, so the ring can be drawn on transparency.
    a = src[..., 3:4] * mask[..., None]
    dst[..., :3] = src[..., :3] * a + dst[..., :3] * (1 - a)
    dst[..., 3:4] = a + dst[..., 3:4] * (1 - a)

img = np.zeros((N, N, 4))
# Background: radial, radius 80.
if not RING_ONLY: over(img, gradient(R / 80, [(0, '#FF1D1650'), (0.6, '#FF0B0F2B'), (1, '#FF05071A')]), np.ones((N, N)))
# Glow outside the ring.
over(img, gradient(R / 33, [(0.6, '#00000000'), (0.82, '#558A5CFF'), (1, '#00000000')]), (R <= 33).astype(float))
# Light inside.
over(img, gradient(R / 21, [(0, '#CCFFFFFF'), (0.45, '#668A9CFF'), (1, '#1A44D9FF')]), (R <= 21).astype(float))
# Ring: sweep gradient from 3 o'clock, clockwise on screen.
ang = (np.arctan2(DY, DX) % (2 * math.pi)) / (2 * math.pi)
over(img, gradient(ang, [(0, '#FF44D9FF'), (0.34, '#FF8A5CFF'), (0.67, '#FFFF5FA8'), (1, '#FF44D9FF')]),
     (np.abs(R - 24) <= 3.5).astype(float))
# Highlight: arc M34.5,40.5 A21,21 0 0 1 48,31.5, stroke 2.4, round caps.
p1, p2, r = np.array([34.5, 40.5]), np.array([48.0, 31.5]), 21.0
mid, half = (p1 + p2) / 2, (p2 - p1) / 2
d = np.linalg.norm(half); h = math.sqrt(r * r - d * d)
perp = np.array([-half[1], half[0]]) / d
c = mid + perp * h   # sweep 1, small arc: centre on this side for clockwise-on-screen travel
a1 = math.atan2(p1[1] - c[1], p1[0] - c[0]); a2 = math.atan2(p2[1] - c[1], p2[0] - c[0])
span = (a2 - a1) % (2 * math.pi)
if span > math.pi:   # wrong side: use the other centre
    c = mid - perp * h
    a1 = math.atan2(p1[1] - c[1], p1[0] - c[0]); a2 = math.atan2(p2[1] - c[1], p2[0] - c[0])
    span = (a2 - a1) % (2 * math.pi)
pa = (np.arctan2(Y - c[1], X - c[0]) - a1) % (2 * math.pi)
on_arc = pa <= span
dist = np.where(on_arc, np.abs(np.hypot(X - c[0], Y - c[1]) - r),
                np.minimum(np.hypot(X - p1[0], Y - p1[1]), np.hypot(X - p2[0], Y - p2[1])))
over(img, np.broadcast_to(argb('#CCFFFFFF'), (N, N, 4)), (dist <= 1.2).astype(float))

al = img[..., 3:4]
rgb = np.where(al > 0, img[..., :3] / np.maximum(al, 1e-6), 0)
rgba = np.concatenate([rgb, al], -1)
out = Image.fromarray((np.clip(rgba, 0, 1) * 255 + 0.5).astype(np.uint8), 'RGBA').resize((OUT, OUT), Image.LANCZOS)
if not RING_ONLY: out = out.convert('RGB')
out.save(sys.argv[1])
print('centre', c, 'span deg', math.degrees(span))
