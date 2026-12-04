"""Vectorizes the CAP0 logo (white stencil letters + orange slash) into Android vector drawables.

usage: python3 tools/vectorize_logo.py <logo.png> <res_dir> <out_kotlin_file>
"""
import sys, math
import numpy as np
from PIL import Image, ImageFilter
import potrace

src, res_dir, kt_out = sys.argv[1], sys.argv[2], sys.argv[3]
im = np.array(Image.open(src).convert("RGB")).astype(int)
r, g, b = im[..., 0], im[..., 1], im[..., 2]
white = (r > 150) & (g > 150) & (b > 150)
orange = (r > 140) & (r - g > 60) & (r - b > 60)

# Only the big wordmark band (rows 400..620) - drop the small mono caption and watermark.
band = np.zeros_like(white)
band[395:625, 240:840] = True
white &= band
orange &= band

# Fill letter pixels hidden under the orange slash: orange px with white above & below.
H, W = white.shape
filled = white.copy()
ys, xs = np.nonzero(orange)
for y, x in zip(ys, xs):
    up = white[max(0, y - 9):y, x].any()
    dn = white[y + 1:y + 10, x].any()
    if up and dn:
        filled[y, x] = True
white = filled

ys, xs = np.nonzero(white | orange)
x0, x1, y0, y1 = xs.min(), xs.max(), ys.min(), ys.max()
pad = 2
x0 -= pad; y0 -= pad; x1 += pad; y1 += pad
crop = white[y0:y1 + 1, x0:x1 + 1]
ch, cw = crop.shape

# Upsample with smoothing for cleaner tracing.
S = 6
img = Image.fromarray((crop * 255).astype(np.uint8)).resize((cw * S, ch * S), Image.BICUBIC)
img = img.filter(ImageFilter.GaussianBlur(radius=S * 0.6))
bm = np.array(img) > 127
import os
if os.environ.get('INVERT','1')=='1':
    bm = ~bm

trace = potrace.Bitmap(bm).trace(turdsize=40, alphamax=0.55, opticurve=True, opttolerance=0.25)

def fmt(v):
    return ("%.2f" % v).rstrip("0").rstrip(".")

def to_path(trace):
    parts = []
    for curve in trace:
        sp = curve.start_point
        parts.append("M%s,%s" % (fmt(sp.x / S), fmt(sp.y / S)))
        for seg in curve.segments:
            if seg.is_corner:
                parts.append("L%s,%s L%s,%s" % (fmt(seg.c.x / S), fmt(seg.c.y / S), fmt(seg.end_point.x / S), fmt(seg.end_point.y / S)))
            else:
                parts.append("C%s,%s %s,%s %s,%s" % (fmt(seg.c1.x / S), fmt(seg.c1.y / S), fmt(seg.c2.x / S), fmt(seg.c2.y / S), fmt(seg.end_point.x / S), fmt(seg.end_point.y / S)))
        parts.append("Z")
    return " ".join(parts)

letters_d = to_path(trace)

# Slash: principal axis of orange pixels.
oy, ox = np.nonzero(orange)
pts = np.stack([ox - x0, oy - y0], 1).astype(float)
c = pts.mean(0)
u, s, vt = np.linalg.svd(pts - c, full_matrices=False)
d = vt[0]
proj = (pts - c) @ d
p_a = c + d * proj.min()
p_b = c + d * proj.max()
if p_a[0] > p_b[0]:
    p_a, p_b = p_b, p_a
normal = np.array([-d[1], d[0]])
thick = max(3.0, (np.abs((pts - c) @ normal)).max() * 2 * 0.92)
print("viewport", cw, ch, "slash", p_a, p_b, "thickness", thick)

def quad(a, b, t):
    n = normal * t / 2
    q = [a + n, b + n, b - n, a - n]
    return "M" + " L".join("%s,%s" % (fmt(p[0]), fmt(p[1])) for p in q) + " Z"

slash_d = quad(p_a, p_b, thick)

def vector_xml(paths, w, h, vw, vh, translate=(0, 0), scale=1.0):
    body = []
    for d, color in paths:
        body.append('        <path android:fillColor="%s" android:pathData="%s" />' % (color, d))
    group_open = '    <group android:translateX="%s" android:translateY="%s" android:scaleX="%s" android:scaleY="%s">' % (fmt(translate[0]), fmt(translate[1]), fmt(scale), fmt(scale))
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="%sdp" android:height="%sdp"\n'
            '    android:viewportWidth="%s" android:viewportHeight="%s">\n%s\n%s\n    </group>\n</vector>\n'
            % (fmt(w), fmt(h), fmt(vw), fmt(vh), group_open, "\n".join(body)))

dp_h = 24.0
dp_w = dp_h * cw / ch
open(f"{res_dir}/drawable/cap0_wordmark_letters.xml", "w").write(
    vector_xml([(letters_d, "#FFFFFFFF")], dp_w, dp_h, cw, ch))
open(f"{res_dir}/drawable/cap0_wordmark_slash.xml", "w").write(
    vector_xml([(slash_d, "#FFFF3B1D")], dp_w, dp_h, cw, ch))
open(f"{res_dir}/drawable/cap0_wordmark_full.xml", "w").write(
    vector_xml([(letters_d, "#FFF4F4F6"), (slash_d, "#FFFF3B1D")], dp_w, dp_h, cw, ch))

# Adaptive icon foreground: 108x108 viewport, wordmark inside the 66dp safe zone.
target_w = 64.0
sc = target_w / cw
tx = (108 - cw * sc) / 2
ty = (108 - ch * sc) / 2
open(f"{res_dir}/drawable/ic_launcher_foreground.xml", "w").write(
    vector_xml([(letters_d, "#FFF4F4F6"), (slash_d, "#FFFF3B1D")], 108, 108, 108, 108, (tx, ty), sc))
open(f"{res_dir}/drawable/ic_launcher_monochrome.xml", "w").write(
    vector_xml([(letters_d, "#FFFFFFFF"), (slash_d, "#FFFFFFFF")], 108, 108, 108, 108, (tx, ty), sc))
# Splash icon (Android 12 splash uses a 288dp canvas with ~192dp visible circle): wider wordmark.
target_w2 = 72.0
sc2 = target_w2 / cw
open(f"{res_dir}/drawable/splash_wordmark.xml", "w").write(
    vector_xml([(letters_d, "#FFF4F4F6"), (slash_d, "#FFFF3B1D")], 108, 108, 108, 108,
               ((108 - cw * sc2) / 2, (108 - ch * sc2) / 2), sc2))

kt = f'''package com.cap0.studio.ui.brand

/** Generated by tools/vectorize_logo.py from the CAP0 logo artwork. */
object WordmarkGeometry {{
    const val VIEWPORT_W = {cw}f
    const val VIEWPORT_H = {ch}f
    const val SLASH_AX = {p_a[0]:.2f}f
    const val SLASH_AY = {p_a[1]:.2f}f
    const val SLASH_BX = {p_b[0]:.2f}f
    const val SLASH_BY = {p_b[1]:.2f}f
    const val SLASH_THICKNESS = {thick:.2f}f
}}
'''
open(kt_out, "w").write(kt)

# Preview raster for verification.
prev = Image.new("RGB", (cw * 2, ch * 2), (7, 7, 8))
from PIL import ImageDraw
dr = ImageDraw.Draw(prev)
def bez(p0, p1, p2, p3, n=12):
    return [((1-t)**3*p0[0]+3*(1-t)**2*t*p1[0]+3*(1-t)*t**2*p2[0]+t**3*p3[0], (1-t)**3*p0[1]+3*(1-t)**2*t*p1[1]+3*(1-t)*t**2*p2[1]+t**3*p3[1]) for t in [i/n for i in range(1, n+1)]]
mask = Image.new("L", prev.size, 0)
md = ImageDraw.Draw(mask)
for curve in trace:
    poly = [(curve.start_point.x / S * 2, curve.start_point.y / S * 2)]
    cur = poly[0]
    for seg in curve.segments:
        if seg.is_corner:
            poly += [(seg.c.x / S * 2, seg.c.y / S * 2), (seg.end_point.x / S * 2, seg.end_point.y / S * 2)]
        else:
            poly += bez(cur, (seg.c1.x/S*2, seg.c1.y/S*2), (seg.c2.x/S*2, seg.c2.y/S*2), (seg.end_point.x/S*2, seg.end_point.y/S*2))
        cur = poly[-1]
    # even-odd via XOR
    tmp = Image.new("L", prev.size, 0)
    ImageDraw.Draw(tmp).polygon(poly, fill=255)
    mask = Image.fromarray(np.array(mask) ^ np.array(tmp))
prev.paste((244, 244, 246), (0, 0), mask)
n2 = normal * thick
q = [p_a + normal*thick/2, p_b + normal*thick/2, p_b - normal*thick/2, p_a - normal*thick/2]
dr.polygon([(p[0]*2, p[1]*2) for p in q], fill=(255, 59, 29))
prev.save("/home/claude/work/wordmark_preview.png")
print("ok")
