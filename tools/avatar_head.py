#!/usr/bin/env python3
"""CAP0 head kit: a sculpted, realistic head + neck, eyeballs, ears, hairstyles, beards and
moustaches, face-shape morph fields, and baked face-texture masks.

Everything lives in head-local space (y up from the neck base, +z = face forward, +x = the
avatar's left). Imported by gen_avatar.py; `python3 avatar_head.py --preview DIR` exports a
browser preview bundle (meshes + painted textures).
"""
import json
import math
import os
import sys

import numpy as np
from scipy.interpolate import PchipInterpolator

TAU = 2 * math.pi
Y_BOT, Y_TOP = -0.030, 0.2770
EYE_X, EYE_Y, EYE_R = 0.0315, 0.1705, 0.0122
EAR_C = np.array([0.0805, 0.148, -0.010])

# y, rx, rz_front, rz_back, cz
HEAD_KEYS = np.array([
    (-0.030, 0.052, 0.050, 0.054, -0.008),
    (0.030, 0.050, 0.050, 0.052, -0.006),
    (0.052, 0.053, 0.056, 0.056, -0.004),
    (0.066, 0.058, 0.073, 0.064, -0.004),
    (0.080, 0.0605, 0.086, 0.074, -0.004),
    (0.100, 0.068, 0.094, 0.086, -0.004),
    (0.125, 0.071, 0.098, 0.093, -0.004),
    (0.150, 0.074, 0.100, 0.097, -0.004),
    (0.175, 0.077, 0.100, 0.100, -0.005),
    (0.200, 0.078, 0.097, 0.102, -0.006),
    (0.225, 0.075, 0.090, 0.100, -0.008),
    (0.245, 0.066, 0.076, 0.090, -0.010),
    (0.260, 0.052, 0.058, 0.072, -0.012),
    (0.270, 0.034, 0.036, 0.048, -0.012),
    (0.2755, 0.014, 0.014, 0.020, -0.012),
    (0.2770, 0.000, 0.000, 0.000, -0.012),
])
_IP = [PchipInterpolator(HEAD_KEYS[:, 0], HEAD_KEYS[:, k]) for k in range(1, 5)]

MORPHS = ["jaw", "chin", "faceLength", "cheeks", "noseWidth", "noseSize", "lips", "eyeSize", "earSize"]

HAIR_STYLES = ["bald", "buzz", "crop", "fringe", "quiff", "side_part", "slick_back", "curly", "afro",
               "straight_medium", "wavy_medium", "curly_medium", "long", "man_bun"]
BEARD_STYLES = ["none", "light_stubble", "stubble", "goatee", "chin_strap", "short_beard", "circle_beard", "full_beard"]
MOUSTACHE_STYLES = ["none", "light", "pencil", "chevron", "horseshoe", "handlebar", "walrus"]


def ss(a, b, x):
    t = np.clip((x - a) / (b - a), 0.0, 1.0)
    return t * t * (3 - 2 * t)


def g2(x, y, cx, cy, sx, sy):
    return np.exp(-((x - cx) / sx) ** 2 - ((y - cy) / sy) ** 2)


# ------------------------------------------------------------------------------------ surface
def ring(theta, y):
    rx, rzf, rzb, cz = [f(y) for f in _IP]
    s, c = np.sin(theta), np.cos(theta)
    p = np.where(c >= 0, 2.5, 2.15)
    ex = np.sign(s) * np.abs(s) ** (2 / p)
    ez = np.sign(c) * np.abs(c) ** (2 / p)
    x = rx * ex
    z = cz + np.where(c >= 0, rzf, rzb) * ez
    return x, z, cz


def face_disp(x, y, c):
    """sculpted features as smooth radial offsets (metres) on the base head"""
    F = ss(0.25, 0.75, c)
    S = ss(-0.05, 0.45, c)
    ax = np.abs(x)
    d = np.zeros_like(x)
    d += -0.0122 * g2(ax, y, EYE_X, EYE_Y, 0.0170, 0.0094) * F
    d += 0.0020 * g2(ax, y, EYE_X, EYE_Y + 0.0095, 0.014, 0.0028) * F
    d += 0.0012 * g2(ax, y, EYE_X, EYE_Y - 0.0085, 0.012, 0.0024) * F
    d += 0.0050 * g2(ax, y, 0.032, 0.1885, 0.022, 0.0065) * F
    d += 0.0028 * g2(x, y, 0.0, 0.1840, 0.010, 0.008) * F
    t = np.clip((0.1735 - y) / 0.0425, 0, 1)
    width = 0.0062 + 0.0045 * t
    prof = (0.0045 + 0.0165 * t ** 1.15) * ss(0.181, 0.171, y) * ss(0.117, 0.127, y)
    d += prof * np.exp(-(x / width) ** 2) * F
    d += 0.0042 * g2(x, y, 0.0, 0.1305, 0.0085, 0.0062) * F
    d += 0.0068 * g2(ax, y, 0.0138, 0.1245, 0.0058, 0.0058) * F
    d += -0.0018 * g2(ax, y, 0.0215, 0.1265, 0.0028, 0.006) * F
    d += 0.0058 * g2(x, y, 0.0, 0.1065, 0.0195, 0.0048) * F
    d += -0.0016 * g2(x, y, 0.0, 0.1135, 0.0030, 0.0042) * F
    d += -0.0042 * g2(x, y, 0.0, 0.1004, 0.0215, 0.0017) * F
    d += 0.0060 * g2(x, y, 0.0, 0.0948, 0.0175, 0.0046) * F
    d += -0.0030 * g2(ax, y, 0.0245, 0.1010, 0.0045, 0.0045) * F
    d += -0.0032 * g2(x, y, 0.0, 0.0868, 0.0150, 0.0038) * F
    d += 0.0130 * g2(x, y, 0.0, 0.0745, 0.0185, 0.0105) * F
    d += 0.0055 * g2(ax, y, 0.049, 0.151, 0.013, 0.012) * S
    d += -0.0035 * g2(ax, y, 0.051, 0.112, 0.012, 0.012) * S
    d += -0.0014 * g2(ax, y, 0.0225, 0.1145, 0.0035, 0.0085) * F
    d += 0.0020 * g2(ax, y, 0.061, 0.084, 0.010, 0.010) * S
    d += -0.0030 * g2(ax, y, 0.072, 0.196, 0.010, 0.016) * ss(-0.4, 0.2, c)
    d += 0.0035 * g2(x, y, 0.0, 0.025, 0.010, 0.012) * F
    return d


def surface(theta, y):
    """displaced head surface point(s); theta, y broadcastable"""
    theta, y = np.broadcast_arrays(np.asarray(theta, float), np.asarray(y, float))
    x, z, cz = ring(theta, y)
    d = face_disp(x, y, np.cos(theta))
    rx, rz = x, z - cz
    r = np.sqrt(rx * rx + rz * rz) + 1e-9
    return np.stack([x + d * rx / r, y, z + d * rz / r], -1), cz


def head_rows():
    return np.concatenate([np.linspace(Y_BOT, 0.050, 14), np.arange(0.052, 0.215, 0.0018), np.linspace(0.217, Y_TOP, 24)])


def grid_indices(rows, cols):
    idx = []
    for j in range(rows - 1):
        for i in range(cols - 1):
            a = j * cols + i
            b = a + cols
            idx.append((a, b, a + 1))
            idx.append((a + 1, b, b + 1))
    return np.array(idx, dtype=np.int64)


def normals(pos, idx, weld=None):
    """area-weighted vertex normals; `weld` maps vertex -> representative (seam duplicates)"""
    rep = np.arange(len(pos)) if weld is None else weld
    tri = pos[idx]
    fn = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    acc = np.zeros_like(pos)
    for k in range(3):
        np.add.at(acc, rep[idx[:, k]], fn)
    acc = acc[rep]
    ln = np.linalg.norm(acc, axis=1, keepdims=True)
    bad = ln[:, 0] < 1e-12
    if bad.any():  # poles / isolated corners: fall back to the radial direction
        rad = pos[bad] - np.array([0.0, 0.13, -0.006])
        acc[bad] = rad
        ln[bad] = np.linalg.norm(rad, axis=1, keepdims=True) + 1e-12
    return acc / ln


def orient_outward(pos, idx, center):
    tri = pos[idx]
    fn = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    out = (tri.mean(1) - center)
    flip = np.einsum("ij,ij->i", fn, out) < 0
    idx = idx.copy()
    idx[flip] = idx[flip][:, [0, 2, 1]]
    return idx


def clip_iso(pos, uv, idx, m, thr=0.5):
    """keep the part of a triangle mesh where m > thr, cutting triangles along the iso-line"""
    inside = m > thr
    cnt = inside[idx].sum(1)
    keep = [idx[cnt == 3]]
    pos = list(pos)
    uv = list(uv)
    cache = {}

    def cut(a, b):
        key = (a, b) if a < b else (b, a)
        if key not in cache:
            t = (thr - m[a]) / (m[b] - m[a])
            pos.append(pos[a] + (pos[b] - pos[a]) * t)
            uv.append(uv[a] + (uv[b] - uv[a]) * t)
            cache[key] = len(pos) - 1
        return cache[key]

    extra = []
    for tri in idx[(cnt == 1) | (cnt == 2)]:
        ins = inside[tri]
        k = int(np.argmax(ins)) if ins.sum() == 1 else int(np.argmin(ins))
        a, b, c = tri[k], tri[(k + 1) % 3], tri[(k + 2) % 3]
        ab, ac = cut(a, b), cut(a, c)
        if ins.sum() == 1:
            extra.append((a, ab, ac))
        else:
            extra.append((ab, b, c))
            extra.append((ab, c, ac))
    if extra:
        keep.append(np.array(extra, np.int64))
    idx = np.concatenate(keep) if keep else np.zeros((0, 3), np.int64)
    pos = np.array(pos)
    uv = np.array(uv)
    used = np.unique(idx)
    remap = -np.ones(len(pos), np.int64)
    remap[used] = np.arange(len(used))
    return pos[used], uv[used], remap[idx]


class Part:
    """a head-attached mesh: positions, indices, uv, normals and morph deltas"""

    def __init__(self, name, pos, idx, uv, nrm=None, material="face", morph=True):
        self.name = name
        self.pos = np.asarray(pos, float)
        self.idx = np.asarray(idx, np.int64).reshape(-1, 3)
        self.uv = np.asarray(uv, float)
        self.nrm = normals(self.pos, self.idx) if nrm is None else nrm
        self.material = material
        self.morphs = morph_deltas(self.pos) if morph else None


# ------------------------------------------------------------------------------------ head
class HeadGrid:
    def __init__(self, cols=129):
        self.th = np.linspace(-np.pi, np.pi, cols)
        self.ys = head_rows()
        T, Y = np.meshgrid(self.th, self.ys)
        self.T, self.Y = T, Y
        P, _ = surface(T, Y)
        self.P = P
        self.rows, self.cols = Y.shape
        flat = P.reshape(-1, 3)
        self.idx = grid_indices(self.rows, self.cols)
        weld = np.arange(self.rows * self.cols).reshape(self.rows, self.cols)
        weld[:, -1] = weld[:, 0]
        cen = np.array([0.0, 0.13, -0.006])
        self.idx = orient_outward(flat, self.idx, cen)
        self.N = normals(flat, self.idx, weld.reshape(-1)).reshape(P.shape)
        self.X = P[..., 0]
        self.C = np.cos(T)

    def part(self, name):
        uv = np.stack([(self.T + np.pi) / TAU, (Y_TOP - self.Y) / (Y_TOP - Y_BOT)], -1).reshape(-1, 2)
        return Part(name, self.P.reshape(-1, 3), self.idx, uv, self.N.reshape(-1, 3))

    def shell(self, name, T, mask, D=None, uv_scale=(6.0, 12.0), material="hair", morph=False, lift=0.0006):
        """offset surface where mask > 0.5, cut smoothly along the mask contour"""
        T = np.asarray(T) * ss(0.5, 0.95, mask)
        P = self.P + self.N * (T[..., None] + lift)
        if D is not None:
            P = P + D * ss(0.5, 0.95, mask)[..., None]
        uv = np.stack([(self.T + np.pi) / TAU * uv_scale[0], self.Y * uv_scale[1]], -1).reshape(-1, 2)
        idx = grid_indices(self.rows, self.cols)
        pos, uv, idx = clip_iso(P.reshape(-1, 3), uv, idx, mask.reshape(-1))
        idx = orient_outward(pos, idx, np.array([0.0, 0.13, -0.006]))
        return Part(name, pos, idx, uv, material=material, morph=morph)


def eye_parts(grid):
    out = []
    front = grid.C > 0.3
    for sx, tag in ((1, "L"), (-1, "R")):
        d = (grid.X - sx * EYE_X) ** 2 + (grid.Y - EYE_Y) ** 2 + (~front) * 9
        j, i = np.unravel_index(np.argmin(d), d.shape)
        zc = grid.P[j, i, 2] - EYE_R + 0.0046
        c = np.array([sx * EYE_X, EYE_Y, zc])
        for kind, a0, a1, rows, r_mul in (("sclera", 31, 180, 26, 1.0), ("iris", 11, 31, 8, 1.0015), ("pupil", 0, 11, 4, 1.002)):
            al = np.radians(np.linspace(a0, a1, rows + 1))
            be = np.linspace(0, TAU, 41)
            A, B = np.meshgrid(al, be, indexing="ij")
            R = EYE_R * r_mul
            pos = c + np.stack([R * np.sin(A) * np.cos(B), R * np.sin(A) * np.sin(B), R * np.cos(A)], -1).reshape(-1, 3)
            idx = grid_indices(rows + 1, 41)
            idx = orient_outward(pos, idx, c)
            uv = np.stack([B / TAU, (A - al[0]) / max(1e-6, al[-1] - al[0])], -1).reshape(-1, 2)
            nrm = (pos - c) / R
            out.append(Part("face_eye_%s%s" % (kind, tag), pos, idx, uv, nrm, material="eye_" + kind))
    return out


def rot(axis, a):
    c, s = math.cos(a), math.sin(a)
    if axis == "x":
        return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
    if axis == "y":
        return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def ear_parts():
    out = []
    for sx, tag in ((1, "L"), (-1, "R")):
        u = np.linspace(0, np.pi, 30)
        v = np.linspace(0, TAU, 49)
        U, V = np.meshgrid(u, v, indexing="ij")
        # local frame: X out of the head, Y up, Z forward
        ex, ey, ez = np.sin(U) * np.cos(V), np.cos(U), np.sin(U) * np.sin(V)
        ay = 0.031 * (1 - 0.10 * ss(0.3, 1.0, -ey))
        az = 0.0185 * (1 - 0.25 * ss(0.4, 1.0, -ey))
        X = 0.0095 * ex
        bowl = np.exp(-((ey * ay - 0.002) / 0.011) ** 2 - ((ez * az) / 0.0085) ** 2)
        X = np.where(ex > 0, X - 0.0075 * bowl * ex, X)
        rim = np.exp(-((np.sqrt((ey * 1.0) ** 2 + ez ** 2) - 0.92) / 0.08) ** 2)
        X = X + np.where(ex > 0, 0.0015 * rim, 0)
        pl = np.stack([X, ey * ay, ez * az], -1).reshape(-1, 3)
        Rm = rot("y", math.radians(22) * sx) @ rot("x", math.radians(-14))
        pl = pl @ Rm.T
        pl[:, 0] *= sx
        pos = pl + EAR_C * np.array([sx, 1, 1])
        idx = grid_indices(30, 49)
        cen = EAR_C * np.array([sx, 1, 1])
        idx = orient_outward(pos, idx, cen)
        th = np.arctan2(pos[:, 0], pos[:, 2] + 0.006)
        uv = np.stack([(th + np.pi) / TAU, (Y_TOP - pos[:, 1]) / (Y_TOP - Y_BOT)], -1)
        out.append(Part("face_ear" + tag, pos, idx, uv, material="face"))
    return out


# ------------------------------------------------------------------------------------ morphs
def morph_deltas(p):
    x, y, z = p[:, 0], p[:, 1], p[:, 2]
    ax = np.abs(x)
    front = ss(-0.02, 0.04, z)
    out = {}
    w = ss(0.140, 0.085, y) * ss(-0.015, 0.040, y)
    out["jaw"] = np.stack([x * 0.16 * w, 0 * x, 0 * x], 1)
    w = g2(x, y, 0, 0.070, 0.030, 0.022) * front
    out["chin"] = np.stack([0 * x, -0.009 * w, 0.006 * w], 1)
    w = np.where(y < 0.160, (y - 0.160) * 0.10, 0.0) * ss(-0.02, 0.05, y)
    out["faceLength"] = np.stack([0 * x, w, 0 * x], 1)
    w = g2(ax, y, 0.052, 0.118, 0.022, 0.024) * ss(-0.03, 0.05, z)
    r = np.sqrt(x * x + (z + 0.006) ** 2) + 1e-9
    out["cheeks"] = np.stack([0.007 * w * x / r, 0 * x, 0.007 * w * (z + 0.006) / r], 1)
    w = g2(x, y, 0, 0.126, 0.020, 0.012) * front
    out["noseWidth"] = np.stack([x * 0.35 * w, 0 * x, 0 * x], 1)
    w = g2(x, y, 0, 0.140, 0.012, 0.026) * front
    out["noseSize"] = np.stack([0 * x, -0.002 * w, 0.0075 * w], 1)
    w = g2(x, y, 0, 0.1005, 0.026, 0.012) * front
    out["lips"] = np.stack([0 * x, (y - 0.1005) * 0.25 * w, 0.0035 * w], 1)
    d = np.zeros_like(p)
    for sx in (1, -1):
        c = np.array([sx * EYE_X, EYE_Y, 0.078])
        rr = np.linalg.norm(p - c, axis=1)
        w = np.exp(-(rr / 0.019) ** 2)
        d += (p - c) * 0.18 * w[:, None]
    out["eyeSize"] = d
    d = np.zeros_like(p)
    for sx in (1, -1):
        c = EAR_C * np.array([sx, 1, 1]) - np.array([sx * 0.008, 0, 0])
        rr = np.linalg.norm(p - c, axis=1)
        w = np.exp(-(rr / 0.034) ** 2)
        d += (p - c) * 0.28 * w[:, None]
    out["earSize"] = d
    return [out[k] for k in MORPHS]


# ------------------------------------------------------------------------------------ hair
def hairline(th):
    a = np.degrees(np.abs(th))
    xp = [0, 22, 36, 50, 62, 76, 82, 112, 124, 140, 158, 180]
    yp = [.226, .223, .214, .198, .168, .152, .188, .188, .150, .104, .090, .088]
    return np.interp(a, xp, yp)


def noise3(p, freq, seed, octaves=6):
    rng = np.random.default_rng(seed)
    acc = np.zeros(p.shape[:-1])
    for _ in range(octaves):
        k = rng.normal(size=3)
        k = k / np.linalg.norm(k) * freq * rng.uniform(0.7, 1.3)
        acc += np.sin(p @ k + rng.uniform(0, TAU))
    return acc / octaves


def short_hair(g, style):
    T, Y = g.T, g.Y
    H = hairline(T)
    m = ss(H - 0.003, H + 0.007, Y)
    top = ss(0.19, 0.25, Y)
    front = np.exp(-(T / 0.6) ** 2)
    D = np.zeros_like(g.P)
    mask = m
    if style == "buzz":
        th = 0.0018 * m
    elif style == "crop":
        th = m * (0.0045 + 0.0045 * top) + 0.0012 * noise3(g.P, 260, 3) * m * top
    elif style == "fringe":
        Hf = H - 0.020 * np.exp(-(T / 0.55) ** 2)
        mf = ss(Hf - 0.003, Hf + 0.006, Y)
        mask = mf
        th = mf * (0.006 + 0.006 * top) + 0.0022 * np.clip(noise3(g.P, 220, 5), 0, 1) * mf
        flap = np.exp(-(T / 0.55) ** 2) * ss(0.236, 0.206, Y) * mf
        D[..., 1] -= 0.006 * flap
        D[..., 2] += 0.004 * flap
    elif style == "quiff":
        Q = np.exp(-(T / 0.75) ** 2) * ss(0.198, 0.232, Y)
        th = m * (0.003 + 0.007 * top + 0.024 * Q) + 0.0015 * noise3(g.P, 200, 7) * m * top
        D[..., 1] += 0.010 * Q * m
        D[..., 2] += 0.008 * Q * m
    elif style == "side_part":
        part = 1 - 0.85 * np.exp(-((T - 0.40) / 0.05) ** 2) * ss(0.21, 0.24, Y)
        sweep = ss(0.40, -0.2, T) * front * top
        th = m * (0.005 + 0.008 * top + 0.006 * sweep) * part
        D[..., 1] += 0.004 * sweep * m
    elif style == "slick_back":
        H2 = H + 0.004 * front
        m2 = ss(H2 - 0.003, H2 + 0.007, Y)
        mask = m2
        th = m2 * (0.0055 + 0.004 * top)
    elif style == "curly":
        th = m * (0.010 + 0.006 * top) + 0.0045 * np.clip(noise3(g.P, 330, 11, 9), 0, None) * m
    elif style == "afro":
        th = m * (0.040 + 0.012 * top) + 0.004 * noise3(g.P, 300, 13, 9) * m
    elif style == "man_bun":
        th = m * (0.0045 + 0.001 * top)
    else:
        th = np.zeros_like(Y)
    return th, D, mask


def bun():
    u = np.linspace(0, np.pi, 18)
    v = np.linspace(0, TAU, 33)
    U, V = np.meshgrid(u, v, indexing="ij")
    c = np.array([0.0, 0.236, -0.094])
    n = np.stack([np.sin(U) * np.cos(V), np.cos(U), np.sin(U) * np.sin(V)], -1)
    r = 0.030 + 0.002 * noise3(n * 0.03, 400, 17)
    pos = (c + n * r[..., None] * np.array([1.0, 0.9, 0.85])).reshape(-1, 3)
    idx = orient_outward(pos, grid_indices(18, 33), c)
    uv = np.stack([V / TAU * 4, U / np.pi * 3], -1).reshape(-1, 2)
    return pos, idx, uv


def curtain(style):
    """medium / long styles: one hanging surface from the crown down to the length line"""
    cols, rows = 129, 72
    th = np.linspace(-np.pi, np.pi, cols)
    at = np.abs(th)
    if style == "long":
        L = np.interp(at, [0, 1.2, 1.9, 2.6, np.pi], [0.08, 0.02, 0.005, -0.075, -0.080])
    else:
        L = np.interp(at, [0, 1.2, 2.0, np.pi], [0.08, 0.072, 0.066, 0.060])
    fr = 0.214 - 0.010 * np.exp(-((th + 0.30) / 0.30) ** 2)
    ye = np.where(at <= 0.45, fr, np.where(at >= 0.95, L, fr + (L - fr) * ss(0.45, 0.95, at)))
    s = np.linspace(0, 1, rows)
    Y = Y_TOP - s[:, None] * (Y_TOP - ye[None, :])
    yy = np.linspace(Y_BOT, Y_TOP, 320)
    Tg, Yg = np.meshgrid(th, yy)
    Pg, czg = surface(Tg, Yg)
    cen = np.stack([np.zeros_like(Yg), Yg, czg], -1)
    rel = Pg - cen
    R = np.sqrt(rel[..., 0] ** 2 + rel[..., 2] ** 2)
    off = 0.009 + 0.003 * ss(0.19, 0.25, Yg) + 0.020 * np.exp(-((np.abs(Tg) - 1.68) / 0.40) ** 2) * ss(0.20, 0.17, Yg)
    Rh = np.maximum.accumulate((R + off)[::-1], axis=0)[::-1]
    dirs = rel[..., [0, 2]] / (R[..., None] + 1e-9)
    P = np.zeros((rows, cols, 3))
    for i in range(cols):
        yq = np.clip(Y[:, i], Y_BOT, Y_TOP)
        rq = np.interp(yq, yy, Rh[:, i])
        dx = np.interp(yq, yy, dirs[:, i, 0])
        dz = np.interp(yq, yy, dirs[:, i, 1])
        czq = _IP[3](yq)
        below = np.clip(Y_BOT - Y[:, i], 0, None)
        rq = rq + below * (0.55 if at[i] > 2.2 else 0.25)
        nrm = np.sqrt(dx * dx + dz * dz) + 1e-9
        P[:, i, 0] = dx / nrm * rq
        P[:, i, 1] = Y[:, i]
        P[:, i, 2] = czq + dz / nrm * rq
    tops = ss(0.20, 0.25, Y)
    radial = P.copy()
    radial[..., 1] = 0
    radial[..., 2] -= _IP[3](np.clip(Y, Y_BOT, Y_TOP))
    rn = radial / (np.linalg.norm(radial, axis=-1, keepdims=True) + 1e-9)
    bump = np.zeros(Y.shape)
    Tm = np.broadcast_to(th, Y.shape)
    if style == "straight_medium":
        bump -= 0.006 * np.exp(-((Tm - 0.35) / 0.05) ** 2) * ss(0.215, 0.25, Y)
    if style == "wavy_medium":
        bump += 0.0045 * np.sin(Y * 85 + Tm * 2.0) * ss(0.21, 0.12, Y)
    if style == "curly_medium":
        bump += 0.009 * np.clip(noise3(P, 260, 19, 9), -0.3, 1) + 0.008 * (1 - tops)
    if style == "long":
        bump += 0.0015 * np.sin(Tm * 26) * ss(0.15, 0.05, Y)
    P = P + rn * bump[..., None]
    idx = grid_indices(rows, cols)
    pos = P.reshape(-1, 3)
    idx = orient_outward(pos, idx, np.array([0.0, 0.13, -0.006]))
    uv = np.stack([np.broadcast_to((th + np.pi) / TAU * 8, Y.shape), np.broadcast_to(s[:, None], Y.shape) * 10 * (Y_TOP - ye[None, :]) / 0.2], -1).reshape(-1, 2)
    weld = np.arange(rows * cols).reshape(rows, cols)
    weld[:, -1] = weld[:, 0]
    return Part("hair_" + style, pos, idx, uv, normals(pos, idx, weld.reshape(-1)), material="hair", morph=False)


def hair_parts(g):
    parts = []
    for style in HAIR_STYLES:
        if style == "bald":
            continue
        if style in ("straight_medium", "wavy_medium", "curly_medium", "long"):
            parts.append(curtain(style))
            continue
        th, D, mask = short_hair(g, style)
        p = g.shell("hair_" + style, th, mask, D)
        if style == "man_bun":
            bp, bi, bu = bun()
            n = len(p.pos)
            p.pos = np.concatenate([p.pos, bp])
            p.idx = np.concatenate([p.idx, bi + n])
            p.uv = np.concatenate([p.uv, bu])
            p.nrm = normals(p.pos, p.idx)
        parts.append(p)
    return parts


# ------------------------------------------------------------------------------------ facial hair
def face_zones(g):
    x, y, c = g.X, g.Y, g.C
    ax = np.abs(x)
    F = ss(0.0, 0.35, c)
    cheek_top = 0.128 + 0.022 * ss(0.03, 0.065, ax)
    core = ss(cheek_top + 0.004, cheek_top - 0.006, y) * ss(0.034, 0.050, y)
    side = ss(0.05, 0.12, c) * ss(0.55, 0.40, c) * ss(0.160, 0.150, y) * ss(0.034, 0.050, y)
    core = np.maximum(core, side) * F
    mouth = g2(x, y, 0, 0.1005, 0.0245, 0.0085)
    mous = ss(0.1025, 0.1065, y) * ss(0.1215, 0.1175, y) * ss(0.030, 0.024, ax) * F
    chin = ss(0.0935, 0.0895, y) * ss(0.040, 0.052, y) * ss(0.026, 0.020, ax) * F
    return dict(core=core, mouth=mouth, mous=mous, chin=chin, F=F, ax=ax, x=x, y=y)


def beard_parts(g):
    z = face_zones(g)
    ax, y, F = z["ax"], z["y"], z["F"]
    out = []
    for style in BEARD_STYLES:
        if style in ("none", "light_stubble", "stubble"):
            continue
        D = np.zeros_like(g.P)
        if style == "goatee":
            corners = ss(0.032, 0.024, ax) * ss(0.086, 0.090, y) * ss(0.112, 0.106, y) * ss(0.014, 0.020, ax)
            mask = np.maximum(z["chin"], corners * F) * (1 - z["mouth"])
            th = 0.0050 * mask
        elif style == "chin_strap":
            yj = 0.070 + 0.075 * ss(0.02, 0.07, ax) ** 1.2
            mask = ss(yj + 0.012, yj + 0.004, y) * ss(yj - 0.010, yj - 0.002, y) * F
            th = 0.0040 * mask
        elif style == "circle_beard":
            corners = ss(0.032, 0.025, ax) * ss(0.088, 0.092, y) * ss(0.118, 0.110, y)
            mask = np.maximum(np.maximum(z["chin"], z["mous"]), corners * F) * (1 - z["mouth"])
            th = 0.0048 * mask
        elif style == "short_beard":
            mask = z["core"] * (1 - z["mouth"]) * (1 - z["mous"])
            th = 0.0042 * mask
        else:  # full_beard
            mask = z["core"] * (1 - z["mouth"]) * (1 - z["mous"])
            th = (0.011 + 0.004 * ss(0.11, 0.07, y)) * mask
            low = ss(0.098, 0.060, y) * ss(0.075, 0.030, ax) * mask
            D[..., 1] -= 0.024 * low
            D[..., 2] += 0.010 * low
        th = th + 0.0016 * np.clip(noise3(g.P, 520, 23), -0.5, 1) * (th > 1e-4)
        out.append(g.shell("beard_" + style, np.clip(th, 0, None), mask, D, uv_scale=(26, 26), material="beard", morph=True))
    return out


def moustache_parts(g):
    z = face_zones(g)
    ax, y, F = z["ax"], z["y"], z["F"]
    out = []
    for style in MOUSTACHE_STYLES:
        if style == "none":
            continue
        D = np.zeros_like(g.P)
        def band(y_lo, y_hi, xmax, soft=0.0012):
            return ss(y_lo - soft, y_lo + soft, y) * ss(y_hi + soft, y_hi - soft, y) * ss(xmax, xmax - 0.004, ax) * F

        # lower edge follows the upper lip (higher at the cupid's bow, drooping to the corners)
        lip_edge = 0.1078 - 0.0048 * ss(0.010, 0.030, ax)
        nose_edge = 0.1190 - 0.0040 * ss(0.010, 0.032, ax)
        if style == "light":
            mask = band(lip_edge + 0.0006, nose_edge - 0.0008, 0.027)
            th = 0.0011 * mask
        elif style == "pencil":
            mask = band(lip_edge + 0.0004, lip_edge + 0.0030, 0.024, 0.0007)
            th = 0.0016 * mask
        elif style == "chevron":
            mask = band(lip_edge, nose_edge, 0.030)
            th = 0.0050 * mask * (1 - 0.35 * ss(0.010, 0.030, ax))
        elif style == "horseshoe":
            bars = ss(0.0225, 0.0255, ax) * ss(0.0335, 0.0305, ax) * ss(0.068, 0.074, y) * ss(0.112, 0.106, y) * F
            mask = np.maximum(band(lip_edge, nose_edge, 0.032), bars)
            th = 0.0048 * mask
        elif style == "walrus":
            mask = band(lip_edge - 0.0075, nose_edge + 0.0020, 0.034, 0.0016)
            th = 0.0090 * mask
            D[..., 1] -= 0.003 * mask * ss(0.112, 0.100, y)
        else:  # handlebar: slim bridge + curled tubes
            mask = band(lip_edge + 0.0004, nose_edge - 0.002, 0.028)
            th = 0.0026 * mask
        th = th + 0.0008 * np.clip(noise3(g.P, 600, 29), -0.5, 1) * (th > 1e-4)
        p = g.shell("moustache_" + style, np.clip(th, 0, None), mask, D, uv_scale=(26, 26), material="beard", morph=True)
        if style == "handlebar":
            extra = [p]
            for sx in (1, -1):
                tpos, tidx, tuv = curl_tube(g, sx)
                extra.append((tpos, tidx, tuv))
            pos, idx, uv = [p.pos], [p.idx], [p.uv]
            n = len(p.pos)
            for tp, ti, tu in extra[1:]:
                pos.append(tp)
                idx.append(ti + n)
                uv.append(tu)
                n += len(tp)
            pos = np.concatenate(pos)
            idx = np.concatenate(idx)
            p = Part(p.name, pos, idx, np.concatenate(uv), material="beard", morph=True)
        out.append(p)
    return out


def curl_tube(g, sx):
    ts = np.linspace(0, 1, 40)
    pts = []
    for t in ts:
        a = t * 1.25 * np.pi
        x = 0.006 + 0.034 * min(1, t * 1.6) + 0.007 * np.sin(a) * ss(0.45, 1.0, t)
        yv = 0.1115 - 0.004 * t + 0.016 * ss(0.55, 1.0, t) * (1 - np.cos(a)) / 2
        th = math.asin(min(0.99, x / 0.075))
        sp, _ = surface(np.array(th), np.array(min(0.14, max(0.06, yv))))
        zv = float(sp[2]) + 0.006
        pts.append((sx * x, yv, zv))
    pts = np.array(pts)
    radius = 0.0034 * (1 - 0.75 * ts)
    tng = np.gradient(pts, axis=0)
    tng /= np.linalg.norm(tng, axis=1, keepdims=True)
    up = np.array([0, 0, 1.0])
    nrm1 = np.cross(tng, up)
    nrm1 /= np.linalg.norm(nrm1, axis=1, keepdims=True) + 1e-9
    nrm2 = np.cross(tng, nrm1)
    be = np.linspace(0, TAU, 13)
    P = pts[:, None, :] + radius[:, None, None] * (np.cos(be)[None, :, None] * nrm1[:, None, :] + np.sin(be)[None, :, None] * nrm2[:, None, :])
    idx = grid_indices(len(ts), 13)
    uv = np.stack(np.meshgrid(ts * 6, be / TAU, indexing="ij"), -1).reshape(-1, 2)
    pos = P.reshape(-1, 3)
    idx = orient_outward(pos, idx, pts.mean(0))
    return pos, idx, uv


# ------------------------------------------------------------------------------------ texture masks
def bake_masks(size=512):
    """two RGBA masks in the head UV layout (u = azimuth, v = height)"""
    u = (np.arange(size) + 0.5) / size
    v = (np.arange(size) + 0.5) / size
    U, V = np.meshgrid(u, v)
    T = U * TAU - np.pi
    Y = Y_TOP - V * (Y_TOP - Y_BOT)
    X, _, _ = ring(T, Y)
    C = np.cos(T)
    ax = np.abs(X)
    F = ss(0.25, 0.75, C)
    lips = np.clip(g2(X, Y, 0, 0.1062, 0.0190, 0.0040) * 1.6 + g2(X, Y, 0, 0.0953, 0.0170, 0.0044) * 1.6, 0, 1)
    lips *= ss(0.026, 0.020, ax) * F
    lips = ss(0.25, 0.75, lips)
    yb = 0.1860 + 0.0036 * np.sin(np.pi * np.clip((ax - 0.011) / 0.044, 0, 1) ** 0.8) - 0.0016 * ss(0.035, 0.056, ax)
    half = 0.0030 - 0.0017 * ss(0.016, 0.052, ax)
    dist = np.abs(Y - yb) / half
    brow = np.clip(1 - dist / 2.5, 0, 1) * ss(0.010, 0.014, ax) * ss(0.056, 0.049, ax) * F
    cheek_top = 0.128 + 0.022 * ss(0.03, 0.065, ax)
    beard = ss(cheek_top + 0.004, cheek_top - 0.006, Y) * ss(0.030, 0.048, Y) * ss(0.0, 0.35, C)
    beard *= 1 - lips
    H = hairline(T)
    scalp = np.clip(0.5 + (Y - H) / 0.03, 0, 1)
    blush = g2(ax, Y, 0.045, 0.128, 0.016, 0.013) * F
    eyes = np.clip(g2(ax, Y, EYE_X, EYE_Y + 0.0125, 0.016, 0.0030) + 0.6 * g2(ax, Y, EYE_X, EYE_Y - 0.011, 0.013, 0.004), 0, 1) * F
    ao = np.clip(0.55 * g2(ax, Y, 0.0085, 0.1205, 0.0032, 0.0022) + 0.6 * g2(ax, Y, 0.0245, 0.1008, 0.004, 0.004)
                 + 0.4 * g2(ax, Y, 0.0225, 0.1145, 0.0035, 0.0085) + 0.5 * g2(X, Y, 0, 0.087, 0.014, 0.003), 0, 1) * F
    line = g2(X, Y, 0, 0.1004, 0.0205, 0.0013) * F
    a = np.stack([lips, brow, beard, scalp], -1)
    b = np.stack([blush, eyes, ao, line], -1)
    return (np.clip(a, 0, 1) * 255).astype(np.uint8), (np.clip(b, 0, 1) * 255).astype(np.uint8)


def build_all():
    g = HeadGrid()
    head = g.part("body_head")
    return g, [head] + eye_parts(g) + ear_parts() + hair_parts(g) + beard_parts(g) + moustache_parts(g)


# ------------------------------------------------------------------------------------ preview
def paint_face(ma, mb, skin, hair, brow_k=0.42, stubble=0.0, scalp_hair=0.0, seed=1):
    """python twin of the app's FaceTexture painter, for previews and thumbnails"""
    rng = np.random.default_rng(seed)
    h, w = ma.shape[:2]
    A = ma.astype(float) / 255
    B = mb.astype(float) / 255
    skin = np.array(skin, float) / 255
    hair = np.array(hair, float) / 255
    col = np.broadcast_to(skin, (h, w, 3)).copy()
    from scipy.ndimage import zoom
    mott = zoom(rng.normal(0, 1, (h // 16, w // 16)), 16, order=3)[:h, :w] * 0.8 + zoom(rng.normal(0, 1, (h // 4, w // 4)), 4, order=1)[:h, :w] * 0.4
    col *= (1 + 0.018 * mott)[..., None]
    red = np.array([0.80, 0.36, 0.33])
    col = col * (1 - 0.10 * B[..., 0:1]) + red * skin * 1.25 * 0.10 * B[..., 0:1]
    col *= (1 - 0.13 * B[..., 1:2])
    col *= (1 - 0.20 * B[..., 2:3])
    lip = skin * np.array([0.90, 0.70, 0.68])
    col = col * (1 - 0.55 * A[..., 0:1]) + lip * 0.55 * A[..., 0:1]
    col *= (1 - 0.22 * B[..., 3:4])
    browa = ss(1 - brow_k, 1 - brow_k + 0.18, A[..., 1]) * (0.75 + 0.25 * rng.random((h, w)))
    bc = hair * 0.85
    col = col * (1 - browa[..., None]) + bc * browa[..., None]
    if stubble > 0:
        dots = rng.random((h, w)) < 0.55 * stubble
        sa = A[..., 2] * dots * 0.55 * min(1, stubble * 1.4)
        col = col * (1 - sa[..., None]) + hair * sa[..., None]
        col *= (1 - 0.10 * stubble * A[..., 2:3])
    if scalp_hair > 0:
        sc = ss(0.5, 0.62, A[..., 3])
        dots = rng.random((h, w)) < 0.7
        sa = sc * (0.35 + 0.55 * dots) * scalp_hair
        col = col * (1 - sa[..., None]) + hair * sa[..., None]
    return (np.clip(col, 0, 1) * 255).astype(np.uint8)


def paint_iris(color, size=128, seed=2):
    rng = np.random.default_rng(seed)
    v = np.linspace(0, 1, size)[:, None]
    u = np.linspace(0, 1, size)[None, :]
    base = np.array(color, float) / 255
    fib = 0.75 + 0.25 * np.sin(u * TAU * 90 + rng.random() * 6) * np.sin(u * TAU * 37)
    ring = 1 - 0.55 * ss(0.78, 1.0, v)
    inner = 1 + 0.25 * ss(0.35, 0.0, v)
    lum = (fib * ring * inner)[..., None]
    col = np.clip(base * lum * np.array([1, 1, 1]), 0, 1)
    return (np.broadcast_to(col, (size, size, 3)) * 255).astype(np.uint8)


def export_preview(out):
    from PIL import Image
    os.makedirs(out, exist_ok=True)
    g, parts = build_all()
    blob = bytearray()
    index = {}
    for p in parts:
        e = {"material": p.material}
        for key, arr, dt in (("p", p.pos, np.float32), ("n", p.nrm, np.float32), ("uv", p.uv, np.float32), ("i", p.idx.reshape(-1), np.uint32)):
            b = np.ascontiguousarray(arr, dtype=dt).tobytes()
            e[key] = [len(blob), int(np.asarray(arr).size)]
            blob += b
        if p.morphs is not None:
            e["m"] = []
            for d in p.morphs:
                b = np.ascontiguousarray(d, dtype=np.float32).tobytes()
                e["m"].append([len(blob), int(d.size)])
                blob += b
        index[p.name] = e
    open(os.path.join(out, "head.bin"), "wb").write(bytes(blob))
    json.dump({"parts": index, "morphs": MORPHS}, open(os.path.join(out, "head.json"), "w"))
    ma, mb = bake_masks()
    Image.fromarray(ma, "RGBA").save(os.path.join(out, "mask_a.png"))
    Image.fromarray(mb, "RGBA").save(os.path.join(out, "mask_b.png"))
    tones = {"t1": (241, 211, 188), "t2": (198, 152, 116), "t3": (141, 98, 70), "t4": (92, 60, 42)}
    for k, s in tones.items():
        Image.fromarray(paint_face(ma, mb, s, (38, 28, 22), stubble=0.0)).save(os.path.join(out, "face_%s.png" % k))
        Image.fromarray(paint_face(ma, mb, s, (38, 28, 22), stubble=0.8)).save(os.path.join(out, "face_%s_stubble.png" % k))
        Image.fromarray(paint_face(ma, mb, s, (38, 28, 22), stubble=0.45)).save(os.path.join(out, "face_%s_shadow.png" % k))
    Image.fromarray(paint_face(ma, mb, tones["t2"], (38, 28, 22), scalp_hair=1.0)).save(os.path.join(out, "face_t2_buzz.png"))
    for k, c in {"brown": (92, 58, 32), "hazel": (128, 96, 48), "blue": (88, 122, 160), "green": (86, 116, 72)}.items():
        Image.fromarray(paint_iris(c)).save(os.path.join(out, "iris_%s.png" % k))
    print("parts", len(parts), "MB", len(blob) / 1e6)


if __name__ == "__main__" and len(sys.argv) > 2 and sys.argv[1] == "--preview":
    export_preview(sys.argv[2])


def strand_texture(curly, size=256, seed=5):
    from PIL import Image, ImageDraw
    rng = np.random.default_rng(seed)
    img = Image.new("L", (size, size), 150)
    d = ImageDraw.Draw(img)
    for _ in range(3200):
        v = int(rng.uniform(150, 255))
        x, y = rng.uniform(0, size, 2)
        w = int(rng.integers(1, 3))
        if curly:
            r = rng.uniform(2, 6)
            d.arc((x - r, y - r, x + r, y + r), int(rng.uniform(0, 360)), int(rng.uniform(180, 540)), fill=v, width=w)
        else:
            L = rng.uniform(20, 52)
            pts = [(x + math.sin(k * 0.5 + x) * 1.2, y + k * L / 6) for k in range(7)]
            d.line(pts, fill=v, width=w)
    for _ in range(1800):
        v = int(rng.uniform(60, 110))
        x, y = rng.uniform(0, size, 2)
        if curly:
            r = rng.uniform(1.5, 4)
            d.arc((x - r, y - r, x + r, y + r), 0, 300, fill=v, width=1)
        else:
            d.line([(x, y), (x + rng.uniform(-1, 1), y + rng.uniform(14, 34))], fill=v, width=1)
    a = np.asarray(img, float)
    # wrap seams: blend with a rolled copy so the tile repeats cleanly
    a = 0.5 * a + 0.5 * np.roll(np.roll(a, size // 2, 0), size // 2, 1)
    a = (a - a.min()) / (np.ptp(a) + 1e-6) * 0.62 + 0.38
    return Image.fromarray((a * 255).astype(np.uint8), "L").convert("RGB")


def write_assets(out):
    from PIL import Image
    os.makedirs(out, exist_ok=True)
    ma, mb = bake_masks()
    Image.fromarray(ma, "RGBA").save(os.path.join(out, "face_mask_a.png"), optimize=True)
    Image.fromarray(mb, "RGBA").save(os.path.join(out, "face_mask_b.png"), optimize=True)
    strand_texture(False).save(os.path.join(out, "hair_straight.png"), optimize=True)
    strand_texture(True, seed=9).save(os.path.join(out, "hair_curly.png"), optimize=True)


if __name__ == "__main__" and len(sys.argv) > 2 and sys.argv[1] == "--assets":
    write_assets(sys.argv[2])
