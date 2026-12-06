"""
CAP0 avatar generator.

Builds a faceless atelier mannequin (A-pose), every garment shell variant, accessory
sockets and the turntable platform as a single binary glTF (.glb), plus a Kotlin
spec file with the rest-pose rig and UV projection bounds the runtime needs.

Conventions
  * meters, +Y up, avatar faces +Z (camera at azimuth 0 looks from +Z).
  * every node sits at the scene root with an identity transform; vertices are stored
    in the local space of the body part they ride on (pelvis, torso, head, armL/R,
    legL/R, footL/R). The app composes part transforms at runtime (body morphs).
  * garment UVs use a front/back planar projection in rest-pose world space:
    u in [0, .5] = front photo, u in [.5, 1] = back photo (mirrored), v down.

usage: python3 tools/gen_avatar.py <out.glb> <out_spec.kt>
"""
import json
import math
import struct
import sys

import numpy as np
from scipy.interpolate import PchipInterpolator

TAU = math.tau

# --------------------------------------------------------------------------------------
# rig (rest pose)
# --------------------------------------------------------------------------------------
ARM_ANGLE = math.radians(15.0)
LEG_ANGLE = math.radians(2.6)
FOOT_YAW = math.radians(7.0)
LEG_LEN = 0.82

PIVOTS = {
    "pelvis": (0.0, 0.90, 0.0),
    "torso": (0.0, 1.05, 0.0),
    "head": (0.0, 1.495, 0.0),
    "armL": (0.152, 1.408, 0.0),
    "armR": (-0.152, 1.408, 0.0),
    "legL": (0.092, 0.90, 0.0),
    "legR": (-0.092, 0.90, 0.0),
}
ank_x = 0.092 + LEG_LEN * math.sin(LEG_ANGLE)
ank_y = 0.90 - LEG_LEN * math.cos(LEG_ANGLE)
PIVOTS["footL"] = (ank_x, ank_y, 0.0)
PIVOTS["footR"] = (-ank_x, ank_y, 0.0)


def rot_z(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]], dtype=np.float64)


def rot_y(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]], dtype=np.float64)


ROT = {
    "pelvis": np.eye(3), "torso": np.eye(3), "head": np.eye(3),
    "armL": rot_z(ARM_ANGLE), "armR": rot_z(-ARM_ANGLE),
    "legL": rot_z(LEG_ANGLE), "legR": rot_z(-LEG_ANGLE),
    "footL": rot_y(FOOT_YAW), "footR": rot_y(-FOOT_YAW),
}


def to_world(part, p):
    return p @ ROT[part].T + np.array(PIVOTS[part])


def to_local(part, p):
    return (p - np.array(PIVOTS[part])) @ ROT[part]


# --------------------------------------------------------------------------------------
# profiles
# --------------------------------------------------------------------------------------
# body column (world y): rx, rz, cz  -- superellipse cross sections
BODY_KEYS = [
    (0.800, 0.070, 0.050, 0.000),
    (0.815, 0.120, 0.080, 0.000),
    (0.840, 0.150, 0.098, -0.002),
    (0.900, 0.166, 0.108, -0.006),
    (0.950, 0.167, 0.110, -0.008),
    (1.000, 0.155, 0.104, -0.004),
    (1.050, 0.141, 0.099, 0.000),
    (1.120, 0.147, 0.103, 0.003),
    (1.200, 0.160, 0.112, 0.009),
    (1.280, 0.170, 0.118, 0.013),
    (1.360, 0.176, 0.114, 0.009),
    (1.400, 0.172, 0.108, 0.004),
    (1.430, 0.156, 0.098, 0.001),
    (1.455, 0.128, 0.084, 0.000),
    (1.475, 0.095, 0.068, 0.000),
    (1.489, 0.068, 0.058, 0.000),
    (1.497, 0.054, 0.050, 0.000),
]


def pchip(keys, ys):
    keys = np.array(keys, dtype=np.float64)
    out = [ys]
    for c in range(1, keys.shape[1]):
        out.append(PchipInterpolator(keys[:, 0], keys[:, c], extrapolate=True)(ys))
    return np.stack(out, 1)


def body_at(y):
    y = np.atleast_1d(np.asarray(y, dtype=np.float64))
    return pchip(BODY_KEYS, np.clip(y, 0.80, 1.497))


def pants_at(y):
    b = body_at(y)
    b[:, 1] += 0.015
    b[:, 2] += 0.015
    return b


def tee_at(y):
    b = body_at(y)
    p = pants_at(y)
    rx = b[:, 1] + 0.013
    rz = b[:, 2] + 0.013
    w = np.clip((b[:, 0] - 1.05) / 0.07, 0, 1)
    w = w * w * (3 - 2 * w)
    rx = np.maximum(rx, p[:, 1] + 0.010) * (1 - w) + rx * w
    rz = np.maximum(rz, p[:, 2] + 0.010) * (1 - w) + rz * w
    return np.stack([b[:, 0], rx, rz, b[:, 3]], 1)


def outer_at(y):
    t = tee_at(y)
    p = pants_at(y)
    rx = np.maximum(t[:, 1], p[:, 1]) + 0.024
    rz = np.maximum(t[:, 2], p[:, 2]) + 0.024
    return np.stack([t[:, 0], rx, rz, t[:, 3]], 1)


ARM_KEYS = [  # local y (along -y), rx, rz, cz
    (0.050, 0.000, 0.000, 0.0),
    (0.046, 0.026, 0.028, 0.0),
    (0.035, 0.046, 0.050, 0.0),
    (0.015, 0.056, 0.060, 0.0),
    (0.000, 0.058, 0.062, 0.0),
    (-0.080, 0.053, 0.058, 0.002),
    (-0.150, 0.049, 0.053, 0.004),
    (-0.255, 0.042, 0.046, 0.000),
    (-0.300, 0.044, 0.048, 0.002),
    (-0.380, 0.041, 0.045, 0.002),
    (-0.490, 0.032, 0.038, 0.000),
    (-0.530, 0.028, 0.033, 0.000),
    (-0.552, 0.019, 0.037, 0.003),
    (-0.600, 0.020, 0.042, 0.005),
    (-0.650, 0.017, 0.039, 0.005),
    (-0.684, 0.012, 0.028, 0.004),
    (-0.699, 0.006, 0.015, 0.002),
    (-0.704, 0.000, 0.000, 0.002),
]

LEG_KEYS = [  # local y, rx, rz, cz
    (0.070, 0.070, 0.074, 0.0),
    (0.000, 0.089, 0.093, 0.0),
    (-0.080, 0.085, 0.090, 0.004),
    (-0.200, 0.075, 0.080, 0.006),
    (-0.340, 0.060, 0.064, 0.004),
    (-0.420, 0.053, 0.058, 0.006),
    (-0.480, 0.054, 0.062, -0.004),
    (-0.560, 0.056, 0.066, -0.011),
    (-0.660, 0.046, 0.052, -0.006),
    (-0.760, 0.036, 0.040, 0.000),
    (-0.815, 0.034, 0.038, 0.000),
    (-0.828, 0.028, 0.031, 0.000),
    (-0.834, 0.000, 0.000, 0.000),
]

HEAD_KEYS = [  # local y (from neck base), rx, rz, cz
    (-0.030, 0.050, 0.052, 0.000),
    (0.060, 0.049, 0.051, 0.004),
    (0.085, 0.058, 0.064, 0.012),
    (0.115, 0.069, 0.084, 0.013),
    (0.155, 0.076, 0.094, 0.009),
    (0.195, 0.079, 0.097, 0.004),
    (0.225, 0.076, 0.093, 0.000),
    (0.250, 0.062, 0.076, -0.005),
    (0.266, 0.040, 0.050, -0.008),
    (0.273, 0.020, 0.025, -0.009),
    (0.2755, 0.000, 0.000, -0.009),
]


# --------------------------------------------------------------------------------------
# mesh building
# --------------------------------------------------------------------------------------
class Mesh:
    def __init__(self, name, part, positions, indices, group=None, material=None, side=None):
        self.name = name
        self.part = part
        self.pos = np.asarray(positions, dtype=np.float64)  # local space
        self.idx = np.asarray(indices, dtype=np.int64).reshape(-1, 3)
        self.group = group
        self.material = material or {}
        self.side = side
        self.nrm = None
        self.uv = None


def se_ring(rx, rz, cx, cz, n_seg, expo=2.0, t0=0.0, t1=TAU, closed=True):
    count = n_seg if closed else n_seg + 1
    ts = t0 + (t1 - t0) * np.arange(count) / n_seg
    s, c = np.sin(ts), np.cos(ts)
    e = 2.0 / expo
    x = cx + rx * np.sign(s) * np.abs(s) ** e
    z = cz + rz * np.sign(c) * np.abs(c) ** e
    return x, z


def loft_y(sections, n_seg, expo=2.0, t0=0.0, t1=TAU, closed=True, cx_col=None):
    """sections: (k, 4) array of y, rx, rz, cz  -> ring loft along y."""
    verts = []
    rows = len(sections)
    for i, (y, rx, rz, cz) in enumerate(sections):
        cx = 0.0 if cx_col is None else cx_col[i]
        x, z = se_ring(max(rx, 1e-5), max(rz, 1e-5), cx, cz, n_seg, expo, t0, t1, closed)
        verts.append(np.stack([x, np.full_like(x, y), z], 1))
    verts = np.concatenate(verts, 0)
    cols = n_seg if closed else n_seg + 1
    idx = []
    for r in range(rows - 1):
        for c in range(n_seg):
            a = r * cols + c
            b = r * cols + ((c + 1) % cols if closed else c + 1)
            a2 = a + cols
            b2 = b + cols
            idx += [a, a2, b, b, a2, b2]
    return verts, np.array(idx)


def sample(keys, y0, y1, step=0.006):
    n = max(2, int(abs(y1 - y0) / step) + 1)
    ys = np.linspace(y0, y1, n)
    return pchip(sorted(keys, key=lambda k: k[0]), ys)


def orient_radial(verts, idx, axis="y"):
    """Flip triangles so normals point away from the loft axis."""
    tri = verts[idx]
    n = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    cen = tri.mean(1)
    if axis == "y":
        out = cen.copy()
        out[:, 1] = 0
    elif axis == "z":
        out = cen.copy()
        out[:, 2] = 0
    else:
        out = cen - axis
    flip = (n * out).sum(1) < 0
    idx = idx.copy()
    idx[flip] = idx[flip][:, [0, 2, 1]]
    return idx


def smooth_normals(verts, idx):
    tri = verts[idx]
    fn = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    vn = np.zeros_like(verts)
    for k in range(3):
        np.add.at(vn, idx[:, k], fn)
    ln = np.linalg.norm(vn, axis=1, keepdims=True)
    ln[ln < 1e-12] = 1.0
    return vn / ln


def weld_poles(verts, idx, eps=1e-6):
    """Collapse rows that have zero radius into one vertex (clean poles)."""
    key = np.round(verts / eps).astype(np.int64)
    _, inv, first = None, None, None
    uniq, inverse = np.unique(key, axis=0, return_inverse=True)
    inverse = inverse.reshape(-1)
    new_verts = np.zeros((len(uniq), 3))
    new_verts[inverse] = verts
    new_idx = inverse[idx]
    keep = (new_idx[:, 0] != new_idx[:, 1]) & (new_idx[:, 1] != new_idx[:, 2]) & (new_idx[:, 0] != new_idx[:, 2])
    return new_verts, new_idx[keep]


def merge(*parts):
    vs, ids, off = [], [], 0
    for v, i in parts:
        vs.append(v)
        ids.append(np.asarray(i).reshape(-1, 3) + off)
        off += len(v)
    return np.concatenate(vs, 0), np.concatenate(ids, 0)


def column(fn, y0, y1, n_seg=56, expo=2.35, step=0.012, t0=0.0, t1=TAU, closed=True, cap_top=False, cap_bot=False):
    ys = np.linspace(y0, y1, max(2, int(abs(y1 - y0) / step) + 1))
    sec = fn(ys)
    v, i = loft_y(sec, n_seg, expo, t0, t1, closed)
    i = orient_radial(v, i.reshape(-1, 3))
    parts = [(v, i)]
    cols = n_seg if closed else n_seg + 1
    if cap_bot:
        c = np.array([[0.0, sec[0, 0], sec[0, 3]]])
        ring = np.arange(cols)
        f = np.array([[0, 1 + r, 1 + (r + 1) % cols] for r in range(cols)])
        cv = np.concatenate([c, v[ring]], 0)
        f = orient_cap(cv, f, -1)
        parts.append((cv, f))
    if cap_top:
        c = np.array([[0.0, sec[-1, 0], sec[-1, 3]]])
        ring = np.arange((len(sec) - 1) * cols, len(sec) * cols)
        f = np.array([[0, 1 + r, 1 + (r + 1) % cols] for r in range(cols)])
        cv = np.concatenate([c, v[ring]], 0)
        f = orient_cap(cv, f, +1)
        parts.append((cv, f))
    return merge(*parts)


def orient_cap(v, f, sign):
    tri = v[f]
    n = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    flip = n[:, 1] * sign < 0
    f = f.copy()
    f[flip] = f[flip][:, [0, 2, 1]]
    return f


def limb(keys, y0, y1, n_seg=48, expo=2.0, step=0.005, offset=0.0, min_r=None, extra=None):
    sec = sample(keys, y1, y0, step)[::-1]  # top -> bottom
    sec = sec.copy()
    if offset:
        mask = (sec[:, 1] > 1e-4)
        sec[mask, 1] += offset
        sec[mask, 2] += offset
    if min_r is not None:
        sec[:, 1] = np.maximum(sec[:, 1], min_r(sec[:, 0]) if callable(min_r) else min_r)
        sec[:, 2] = np.maximum(sec[:, 2], (min_r(sec[:, 0]) if callable(min_r) else min_r) * 1.06)
    if extra is not None:
        sec = extra(sec)
    v, i = loft_y(sec, n_seg, expo)
    i = orient_radial(v, i.reshape(-1, 3))
    v, i = weld_poles(v, i)
    i = orient_radial(v, i)
    return v, i


def dome_end(sec, at_top=True, length=0.04, steps=8):
    """append an elliptical rounded end to a section table (y, rx, rz, cz)."""
    sec = np.asarray(sec)
    edge = sec[-1] if at_top else sec[0]
    out = []
    for k in range(1, steps + 1):
        a = k / steps * (math.pi / 2)
        dy = math.sin(a) * length
        f = math.cos(a)
        y = edge[0] + (dy if at_top else -dy)
        out.append((y, edge[1] * f, edge[2] * f, edge[3]))
    out = np.array(out)
    return np.concatenate([sec, out], 0) if at_top else np.concatenate([out[::-1], sec], 0)


def tube(points, radius, n_seg=10, closed=False, twist_amp=0.0, twist_freq=0.0):
    pts = np.asarray(points, dtype=np.float64)
    n = len(pts)
    tang = np.zeros_like(pts)
    for k in range(n):
        a = pts[(k - 1) % n] if (closed or k > 0) else pts[k]
        b = pts[(k + 1) % n] if (closed or k < n - 1) else pts[k]
        tang[k] = b - a
    tang /= np.linalg.norm(tang, axis=1, keepdims=True)
    ref = np.array([0.0, 1.0, 0.0])
    verts = []
    prev_nrm = None
    for k in range(n):
        t = tang[k]
        if prev_nrm is None:
            r = ref if abs(np.dot(ref, t)) < 0.9 else np.array([1.0, 0, 0])
            nrm = np.cross(t, r)
        else:
            nrm = prev_nrm - np.dot(prev_nrm, t) * t
        nrm /= np.linalg.norm(nrm)
        prev_nrm = nrm
        bin_ = np.cross(t, nrm)
        rr = radius * (1.0 + twist_amp * math.sin(twist_freq * k))
        for s in range(n_seg):
            a = TAU * s / n_seg
            verts.append(pts[k] + rr * (math.cos(a) * nrm + math.sin(a) * bin_))
    verts = np.array(verts)
    idx = []
    rings = n if closed else n - 1
    for k in range(rings):
        k2 = (k + 1) % n
        for s in range(n_seg):
            s2 = (s + 1) % n_seg
            a, b, c, d = k * n_seg + s, k * n_seg + s2, k2 * n_seg + s, k2 * n_seg + s2
            idx += [a, c, b, b, c, d]
    idx = np.array(idx).reshape(-1, 3)
    # orient outward from local centerline
    tri = verts[idx]
    fn = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    ring_center = np.repeat(pts, n_seg, axis=0)
    out = tri.mean(1) - ring_center[idx[:, 0]]
    flip = (fn * out).sum(1) < 0
    idx[flip] = idx[flip][:, [0, 2, 1]]
    return verts, idx


def box(center, size, bevel_expo=6.0, n_seg=24, axis="y"):
    """rounded box as superellipse loft along y."""
    cx, cy, cz = center
    sx, sy, sz = size
    hy = sy / 2
    secs = []
    steps = 10
    for k in range(steps + 1):
        a = -math.pi / 2 + math.pi * k / steps
        y = math.sin(a) ** 1 * hy
        f = abs(math.cos(a)) ** 0.22
        secs.append((y, sx / 2 * f, sz / 2 * f, 0.0))
    secs = np.array(secs)
    v, i = loft_y(secs, n_seg, bevel_expo)
    i = orient_radial(v, i.reshape(-1, 3))
    v, i = weld_poles(v, i)
    i = orient_radial(v, i)
    v = v + np.array([cx, cy, cz])
    return v, i


def cuboid(size):
    sx, sy, sz = (size[0] / 2, size[1] / 2, size[2] / 2)
    v = np.array([[x, y, z] for x in (-sx, sx) for y in (-sy, sy) for z in (-sz, sz)])
    faces = [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)]
    idx = []
    for a, b, c, d in faces:
        idx += [a, b, c, a, c, d]
    idx = np.array(idx).reshape(-1, 3)
    tri = v[idx]
    fn = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    flip = (fn * tri.mean(1)).sum(1) < 0
    idx[flip] = idx[flip][:, [0, 2, 1]]
    return v, idx


def mirror_x(v, i):
    v = v.copy()
    v[:, 0] *= -1
    return v, i[:, [0, 2, 1]]


# --------------------------------------------------------------------------------------
# build everything
# --------------------------------------------------------------------------------------
MESHES = []

SKIN = {"name": "skin", "color": [0.91, 0.90, 0.88, 1], "rough": 0.40, "metal": 0.0, "tex": False, "double": False}


def fabric(double=True, rough=0.86):
    return {"color": [1, 1, 1, 1], "rough": rough, "metal": 0.0, "tex": True, "double": double}


def metal(rough=0.26):
    return {"color": [0.85, 0.86, 0.88, 1], "rough": rough, "metal": 1.0, "tex": True, "double": False}


def add(name, part, v, i, group=None, mat=None):
    m = Mesh(name, part, v, i, group, mat)
    MESHES.append(m)
    return m


def world_column_to_local(part, v):
    return to_local(part, v)


# ---- body ---------------------------------------------------------------------------
def body_fn(scale_low=1.0, scale_high=1.0, lo=None, hi=None):
    def f(ys):
        b = body_at(ys)
        return b
    return f


# pelvis body: 0.800 .. 1.075, taper inside the torso at the top
def pelvis_fn(ys):
    b = body_at(ys)
    t = np.clip((ys - 1.03) / 0.045, 0, 1)
    b[:, 1] *= 1 - 0.03 * t
    b[:, 2] *= 1 - 0.03 * t
    return b


v, i = column(pelvis_fn, 0.806, 1.075, n_seg=56, cap_bot=True, cap_top=True)
v, i = weld_poles(v, i)
add("body_pelvis", "pelvis", to_local("pelvis", v), i, mat=SKIN)


def torso_fn(ys):
    b = body_at(ys)
    t = np.clip((1.06 - ys) / 0.05, 0, 1)
    b[:, 1] *= 1 - 0.035 * t
    b[:, 2] *= 1 - 0.035 * t
    return b


v, i = column(torso_fn, 1.010, 1.497, n_seg=56, cap_bot=True, cap_top=True)
add("body_torso", "torso", to_local("torso", v), i, mat=SKIN)

# head + neck, eyes, ears, hairstyles, beards, moustaches (tools/avatar_head.py, head local space)
import avatar_head as AH

HEAD_MATS = {
    "face": {"name": "face", "color": [1, 1, 1, 1], "rough": 0.50, "metal": 0.0, "tex": True, "double": False},
    "eye_sclera": {"name": "sclera", "color": [0.93, 0.91, 0.88, 1], "rough": 0.16, "metal": 0.0, "tex": False, "double": False},
    "eye_iris": {"name": "iris", "color": [1, 1, 1, 1], "rough": 0.10, "metal": 0.0, "tex": True, "double": False},
    "eye_pupil": {"name": "pupil", "color": [0.015, 0.015, 0.015, 1], "rough": 0.08, "metal": 0.0, "tex": False, "double": False},
    "hair": {"name": "hair", "color": [0.16, 0.12, 0.09, 1], "rough": 0.62, "metal": 0.0, "tex": True, "double": True},
    "beard": {"name": "beard", "color": [0.16, 0.12, 0.09, 1], "rough": 0.70, "metal": 0.0, "tex": True, "double": True},
}
_head_grid, _head_parts = AH.build_all()
for _p in _head_parts:
    _m = add(_p.name, "head", _p.pos, _p.idx, None, HEAD_MATS[_p.material])
    _m.uv_given = _p.uv
    _m.nrm_given = _p.nrm
    _m.morphs = _p.morphs

# arms (local)
for side, part in (("L", "armL"), ("R", "armR")):
    v, i = limb(ARM_KEYS, 0.050, ARM_KEYS[-1][0], n_seg=32, step=0.008)
    if side == "R":
        v, i = mirror_x(v, i)
    add("body_arm" + side, part, v, i, mat=SKIN)

for side, part in (("L", "legL"), ("R", "legR")):
    v, i = limb(LEG_KEYS, 0.070, -0.834, n_seg=36, step=0.012)
    # close the top of the thigh (hidden inside pelvis)
    if side == "R":
        v, i = mirror_x(v, i)
    add("body_leg" + side, part, v, i, mat=SKIN)

# feet: loft along z.  sections (z, y_bottom, y_top, half_width)
FOOT_KEYS = [
    (-0.066, -0.070, -0.020, 0.000),
    (-0.062, -0.078, -0.004, 0.024),
    (-0.050, -0.080, 0.006, 0.033),
    (-0.020, -0.080, 0.020, 0.040),
    (0.020, -0.080, 0.016, 0.044),
    (0.080, -0.080, -0.012, 0.048),
    (0.130, -0.080, -0.034, 0.047),
    (0.170, -0.080, -0.050, 0.040),
    (0.192, -0.080, -0.060, 0.030),
    (0.203, -0.078, -0.066, 0.016),
    (0.207, -0.075, -0.070, 0.000),
]


def loft_z(keys, z0, z1, n_seg=28, expo=2.4, step=0.008, grow=0.0, grow_top=0.0, y_floor=None):
    zs = np.linspace(z0, z1, max(2, int(abs(z1 - z0) / step) + 1))
    k = np.array(sorted(keys, key=lambda r: r[0]))
    yb = PchipInterpolator(k[:, 0], k[:, 1])(zs)
    yt = PchipInterpolator(k[:, 0], k[:, 2])(zs)
    hw = PchipInterpolator(k[:, 0], k[:, 3])(zs)
    verts = []
    for z, b, t, w in zip(zs, yb, yt, hw):
        w2 = w + grow if w > 1e-4 else 0.0
        t2 = t + grow_top
        cy = (b + t2) / 2
        ry = max((t2 - b) / 2, 1e-5)
        ts = TAU * np.arange(n_seg) / n_seg
        s, c = np.sin(ts), np.cos(ts)
        e = 2.0 / expo
        x = w2 * np.sign(s) * np.abs(s) ** e
        y = cy + ry * np.sign(c) * np.abs(c) ** e
        if y_floor is not None:
            y = np.maximum(y, y_floor)
        verts.append(np.stack([x, y, np.full_like(x, z)], 1))
    verts = np.concatenate(verts, 0)
    idx = []
    for r in range(len(zs) - 1):
        for cc in range(n_seg):
            a = r * n_seg + cc
            bb = r * n_seg + (cc + 1) % n_seg
            idx += [a, a + n_seg, bb, bb, a + n_seg, bb + n_seg]
    idx = np.array(idx).reshape(-1, 3)
    # orient away from the z-axis line through the local section center
    tri = verts[idx]
    fn = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    cen = tri.mean(1)
    zc = cen[:, 2]
    ycen = np.interp(zc, zs, (yb + yt + grow_top) / 2)
    out = np.stack([cen[:, 0], cen[:, 1] - ycen, np.zeros_like(zc)], 1)
    flip = (fn * out).sum(1) < 0
    idx[flip] = idx[flip][:, [0, 2, 1]]
    verts, idx = weld_poles(verts, idx)
    return verts, idx


for side, part in (("L", "footL"), ("R", "footR")):
    v, i = loft_z(FOOT_KEYS, -0.066, 0.207, n_seg=28)
    if side == "R":
        v, i = mirror_x(v, i)
    add("body_foot" + side, part, v, i, mat=SKIN)

# ---- TOP group ----------------------------------------------------------------------
NECK_Y = 1.500


def tee_fn(ys):
    t = tee_at(ys)
    # neckline: open ring around the neck at the top
    top = np.clip((ys - 1.470) / 0.030, 0, 1)
    t[:, 1] = t[:, 1] * (1 - top) + 0.074 * top
    t[:, 2] = t[:, 2] * (1 - top) + 0.068 * top
    return t


v, i = column(tee_fn, 0.868, NECK_Y, n_seg=56)
add("top_torso_untucked", "torso", to_local("torso", v), i, "top", fabric())


def tee_tucked_fn(ys):
    t = tee_fn(ys)
    b = body_at(ys)
    low = ys < 1.09
    t[low, 1] = b[low, 1] + 0.011
    t[low, 2] = b[low, 2] + 0.011
    return t


v, i = column(tee_tucked_fn, 1.005, NECK_Y, n_seg=56)
add("top_torso_tucked", "torso", to_local("torso", v), i, "top", fabric())


def sleeve(keys, y_top, y_bot, off, flare=0.0, cuff=None):
    sec = sample(keys, y_bot, 0.020, 0.011)[::-1].copy()
    sec = sec[sec[:, 0] >= y_bot - 1e-9]
    sec[:, 1] += off
    sec[:, 2] += off
    if flare:
        t = np.clip((0.0 - sec[:, 0]) / max(1e-6, (0.0 - y_bot)), 0, 1) ** 2
        sec[:, 1] += flare * t
        sec[:, 2] += flare * t
    if cuff is not None:
        cy0, cy1, cadd = cuff
        m = (sec[:, 0] <= cy0) & (sec[:, 0] >= cy1)
        sec[m, 1] += cadd
        sec[m, 2] += cadd
    # dome cap at the shoulder
    sec = dome_end(sec[::-1], at_top=True, length=y_top - sec[0, 0], steps=10)
    sec = sec[::-1]
    v, i = loft_y(sec[::-1], 30, 2.0)
    i = orient_radial(v, i.reshape(-1, 3))
    v, i = weld_poles(v, i)
    i = orient_radial(v, i)
    return v, i


for side, part in (("L", "armL"), ("R", "armR")):
    v, i = sleeve(ARM_KEYS, 0.054, -0.195, 0.014, flare=0.010)
    if side == "R":
        v, i = mirror_x(v, i)
    add("top_sleeve_short" + side, part, v, i, "top", fabric())
    v, i = sleeve(ARM_KEYS, 0.052, -0.522, 0.012, flare=0.004, cuff=(-0.48, -0.522, 0.004))
    if side == "R":
        v, i = mirror_x(v, i)
    add("top_sleeve_long" + side, part, v, i, "top", fabric())

# hood (hoodie): torus segment resting behind the neck
hood_pts = []
for k in range(0, 41):
    a = math.radians(60 + 240 * k / 40)  # from front-left around the back to front-right
    x = 0.118 * math.sin(a)
    z = 0.092 * math.cos(a) - 0.012
    y = 1.515 + 0.040 * (-math.cos(a)) ** 1.2 if math.cos(a) < 0 else 1.515
    hood_pts.append((x, y, z))
v, i = tube(hood_pts, 0.034, n_seg=16)
add("top_hood", "torso", to_local("torso", v), i, "top", fabric())

# ---- crewneck pullover: oversized + regular (no hood) --------------------------------
def smoothstep(a, b, x):
    t = np.clip((x - a) / (b - a), 0.0, 1.0)
    return t * t * (3 - 2 * t)


CREW_OVER = [  # world y, rx, rz, cz
    (0.830, 0.226, 0.156, 0.000), (0.852, 0.244, 0.168, 0.000), (0.882, 0.266, 0.183, 0.000),
    (0.960, 0.276, 0.191, 0.000), (1.100, 0.276, 0.192, 0.006), (1.250, 0.272, 0.190, 0.012),
    (1.355, 0.262, 0.176, 0.006), (1.415, 0.236, 0.150, 0.000), (1.455, 0.180, 0.116, -0.004),
    (1.485, 0.112, 0.090, 0.000), (1.500, 0.084, 0.074, 0.000),
]
CREW_REG = [
    (0.830, 0.199, 0.139, 0.000), (0.852, 0.203, 0.142, 0.000), (0.882, 0.207, 0.145, 0.000),
    (0.960, 0.198, 0.138, 0.000), (1.100, 0.192, 0.136, 0.006), (1.250, 0.203, 0.148, 0.014),
    (1.355, 0.206, 0.140, 0.008), (1.415, 0.196, 0.126, 0.000), (1.455, 0.158, 0.104, -0.004),
    (1.485, 0.104, 0.086, 0.000), (1.500, 0.084, 0.074, 0.000),
]
HEM_OVER = [(0.772, 0.229, 0.158, 0.0), (0.812, 0.234, 0.162, 0.0), (0.862, 0.244, 0.169, 0.0)]
HEM_REG = [(0.772, 0.201, 0.140, 0.0), (0.812, 0.204, 0.142, 0.0), (0.862, 0.208, 0.145, 0.0)]


def drape(v, amount):
    """soft vertical folds below the chest, blousing over the hem band, pull at the armpits"""
    th = np.arctan2(v[:, 2], v[:, 0])
    y = v[:, 1]
    w = smoothstep(1.28, 0.95, y) * smoothstep(0.82, 0.90, y)
    folds = np.sin(th * 5 + 1.1) * 0.55 + np.sin(th * 9 + 0.4) * 0.3 + np.sin(th * 13 + y * 7) * 0.15
    blouse = np.exp(-((y - 0.885) / 0.035) ** 2) * np.sin(th * 11 + 0.7) * 0.6
    armpit = np.exp(-((y - 1.33) / 0.05) ** 2) * np.abs(np.cos(th)) ** 6 * -0.5
    d = amount * (folds * w * 0.03 + blouse * 0.025 + armpit * 0.04)
    v = v.copy()
    v[:, 0] *= 1 + d
    v[:, 2] *= 1 + d
    return v


for tag, keys, hem, amount in (("over", CREW_OVER, HEM_OVER, 1.0), ("reg", CREW_REG, HEM_REG, 0.45)):
    v, i = column(lambda ys, k=keys: pchip(k, ys), 0.830, 1.500, n_seg=72, step=0.008)
    add("top_crew_torso_" + tag, "torso", to_local("torso", drape(v, amount)), i, "top", fabric())
    v, i = column(lambda ys, k=hem: pchip(k, ys), 0.772, 0.862, n_seg=72, step=0.010)
    add("top_crew_hem_" + tag, "torso", to_local("torso", v), i, "top", fabric())

collar_pts = [(0.083 * math.sin(a), 1.497 - 0.006 * max(0.0, math.cos(a)), 0.074 * math.cos(a) - 0.002)
              for a in np.linspace(0, TAU, 56, endpoint=False)]
v, i = tube(collar_pts, 0.0125, n_seg=12, closed=True)
add("top_crew_collar", "torso", to_local("torso", v), i, "top", fabric())


def crew_sleeve(over):
    if over:
        v, i = sleeve(ARM_KEYS, 0.040, -0.522, 0.030, flare=0.0, cuff=(-0.462, -0.522, -0.019))
    else:
        v, i = sleeve(ARM_KEYS, 0.044, -0.522, 0.014, flare=0.003, cuff=(-0.468, -0.522, -0.003))
    y = v[:, 1]
    th = np.arctan2(v[:, 2], v[:, 0])
    w = smoothstep(-0.22, -0.42, y) * smoothstep(-0.522, -0.462, y)
    amp = 0.10 if over else 0.04
    d = amp * w * (0.5 * np.sin(y * 95) + 0.5 * np.sin(th * 3 + y * 18))
    v = v.copy()
    v[:, 0] *= 1 + d
    v[:, 2] *= 1 + d
    return v, i


for tag, over in (("over", True), ("reg", False)):
    for side, part in (("L", "armL"), ("R", "armR")):
        v, i = crew_sleeve(over)
        if side == "R":
            v, i = mirror_x(v, i)
        add("top_crew_sleeve_%s%s" % (tag, side), part, v, i, "top", fabric())

# ---- OUTER group --------------------------------------------------------------------
def outer_fn(ys):
    o = outer_at(ys)
    # stand collar
    col = np.clip((ys - 1.455) / 0.045, 0, 1)
    o[:, 1] = o[:, 1] * (1 - col) + 0.100 * col
    o[:, 2] = o[:, 2] * (1 - col) + 0.092 * col
    high = ys > 1.500
    o[high, 1] = 0.100 - (ys[high] - 1.500) * 0.25
    o[high, 2] = 0.092 - (ys[high] - 1.500) * 0.15
    return o


v, i = column(outer_fn, 0.835, 1.540, n_seg=56)
add("outer_torso_closed", "torso", to_local("torso", v), i, "outer", fabric(rough=0.74))
gap = math.radians(13)
v, i = column(outer_fn, 0.835, 1.540, n_seg=56, t0=gap, t1=TAU - gap, closed=False)
add("outer_torso_open", "torso", to_local("torso", v), i, "outer", fabric(rough=0.74))

for side, part in (("L", "armL"), ("R", "armR")):
    v, i = sleeve(ARM_KEYS, 0.050, -0.530, 0.022, flare=0.006, cuff=(-0.49, -0.530, 0.003))
    if side == "R":
        v, i = mirror_x(v, i)
    add("outer_sleeve" + side, part, v, i, "outer", fabric(rough=0.74))

# ---- BOTTOM group -------------------------------------------------------------------
def pants_fn(ys):
    p = pants_at(ys)
    return p


v, i = column(pants_fn, 0.796, 1.078, n_seg=56, cap_bot=True)
v, i = weld_poles(v, i)
add("bottom_pelvis", "pelvis", to_local("pelvis", v), i, "bottom", fabric(rough=0.8))


def pant_leg(y_bot, cuff=False, shorts=False):
    keys = LEG_KEYS[:-2]
    sec = sample(keys, y_bot, 0.075, 0.013)[::-1].copy()
    off = 0.020 if shorts else 0.014
    sec[:, 1] += off
    sec[:, 2] += off
    if not shorts:
        straight = sec[:, 0] < -0.40
        sec[straight, 1] = np.maximum(sec[straight, 1], 0.061)
        sec[straight, 2] = np.maximum(sec[straight, 2], 0.066)
        # gentle taper into straight leg between knee and thigh
    else:
        t = np.clip((0.0 - sec[:, 0]) / 0.30, 0, 1)
        sec[:, 1] += 0.010 * t
        sec[:, 2] += 0.010 * t
    if cuff:
        m = sec[:, 0] <= -0.665
        sec[m, 1] += 0.007
        sec[m, 2] += 0.007
    v, i = loft_y(sec, 32, 2.0)
    i = orient_radial(v, i.reshape(-1, 3))
    return v, i


for side, part in (("L", "legL"), ("R", "legR")):
    for nm, kw in (("full", dict(y_bot=-0.805)), ("cuffed", dict(y_bot=-0.735, cuff=True)), ("short", dict(y_bot=-0.300, shorts=True))):
        v, i = pant_leg(**kw)
        if side == "R":
            v, i = mirror_x(v, i)
        add("bottom_leg_%s%s" % (nm, side), part, v, i, "bottom", fabric(rough=0.8))

# ---- FOOTWEAR group (side projection) -----------------------------------------------
SHOE_KEYS = [
    (-0.084, -0.064, 0.000, 0.000),
    (-0.080, -0.070, 0.026, 0.030),
    (-0.066, -0.071, 0.038, 0.043),
    (-0.040, -0.071, 0.040, 0.050),
    (0.000, -0.071, 0.030, 0.055),
    (0.060, -0.071, 0.000, 0.058),
    (0.120, -0.071, -0.024, 0.058),
    (0.170, -0.071, -0.040, 0.052),
    (0.205, -0.071, -0.050, 0.041),
    (0.222, -0.070, -0.056, 0.026),
    (0.229, -0.068, -0.060, 0.000),
]
SOLE_KEYS = [
    (-0.090, -0.081, -0.064, 0.000),
    (-0.086, -0.081, -0.064, 0.034),
    (-0.070, -0.081, -0.064, 0.047),
    (0.000, -0.081, -0.066, 0.059),
    (0.080, -0.081, -0.068, 0.063),
    (0.140, -0.081, -0.068, 0.061),
    (0.200, -0.081, -0.066, 0.050),
    (0.226, -0.080, -0.064, 0.032),
    (0.236, -0.078, -0.062, 0.000),
]
for side, part in (("L", "footL"), ("R", "footR")):
    v, i = loft_z(SHOE_KEYS, -0.084, 0.229, n_seg=30, expo=2.6)
    if side == "R":
        v, i = mirror_x(v, i)
    add("shoe_upper" + side, part, v, i, "shoe", fabric(double=False, rough=0.62))
    vs, is_ = loft_z(SOLE_KEYS, -0.090, 0.236, n_seg=24, expo=5.0, step=0.012)
    if side == "R":
        vs, is_ = mirror_x(vs, is_)
    add("shoe_sole" + side, part, vs, is_, "shoe", fabric(double=False, rough=0.7))
    # boot: lower shoe + ankle shaft
    vb, ib = loft_z(SHOE_KEYS, -0.084, 0.229, n_seg=30, expo=2.6, grow=0.002, grow_top=0.004)
    shaft_keys = [(-0.060, 0.050, 0.056, -0.008), (0.000, 0.051, 0.057, -0.008), (0.080, 0.048, 0.054, -0.006),
                  (0.145, 0.047, 0.053, -0.004), (0.150, 0.047, 0.053, -0.004)]
    sv_, si_ = loft_y(sample(shaft_keys, -0.06, 0.150, 0.012), 30, 2.0)
    si_ = orient_radial(sv_, si_.reshape(-1, 3))
    vb, ib = merge((vb, ib), (sv_, si_))
    if side == "R":
        vb, ib = mirror_x(vb, ib)
    add("boot_upper" + side, part, vb, ib, "shoe", fabric(double=True, rough=0.45))

# ---- HEAD accessories ---------------------------------------------------------------
def head_at(y):
    return pchip(HEAD_KEYS, np.atleast_1d(y))


def crown(y0, y1, add_r, steps=0.008):
    ys = np.linspace(y0, y1, max(2, int((y1 - y0) / steps)))
    sec = head_at(ys)
    sec[:, 1] += add_r
    sec[:, 2] += add_r
    sec = dome_end(sec, at_top=True, length=0.022, steps=8)
    v, i = loft_y(sec, 44, 2.0)
    i = orient_radial(v, i.reshape(-1, 3))
    v, i = weld_poles(v, i)
    i = orient_radial(v, i)
    return v, i


v, i = crown(0.168, 0.248, 0.009)
add("acc_cap_crown", "head", v, i, "headwear", fabric(rough=0.8))
# brim: thin curved plate forward of the forehead
brim_v, brim_i = [], []
nu, nv = 28, 10
for a in range(nu + 1):
    ang = math.radians(-62 + 124 * a / nu)
    for b in range(nv + 1):
        t = b / nv
        r0x = 0.080 * 1.02
        r0z = 0.098 * 1.02
        reach = 0.072 * math.cos(ang) ** 0.8
        x = math.sin(ang) * (r0x + t * reach * 0.55)
        z = 0.004 + math.cos(ang) * (r0z + t * reach)
        y = 0.168 - 0.012 * t * t - 0.006 * (math.sin(ang) ** 2)
        brim_v.append((x, y, z))
for a in range(nu):
    for b in range(nv):
        p = a * (nv + 1) + b
        q = (a + 1) * (nv + 1) + b
        brim_i += [p, q, p + 1, p + 1, q, q + 1]
add("acc_cap_brim", "head", np.array(brim_v), np.array(brim_i).reshape(-1, 3), "headwear", fabric(rough=0.8))

v, i = crown(0.150, 0.262, 0.010)
v2, i2 = column(lambda ys: np.stack([ys, head_at(ys)[:, 1] + 0.017, head_at(ys)[:, 2] + 0.017, head_at(ys)[:, 3]], 1),
                0.148, 0.192, n_seg=44, expo=2.0, step=0.008)
v, i = merge((v, i), (v2, i2))
add("acc_beanie", "head", v, i, "headwear", fabric(rough=0.95))

# sunglasses: lenses on a cylinder in front of the eyes
EYE_Y = 0.1695
GL_R = 0.104


def lens(cx_ang, w=0.052, h=0.036, nseg=28):
    pts = [(0.0, 0.0)]
    for k in range(nseg):
        a = TAU * k / nseg
        ex = math.cos(a)
        ey = math.sin(a)
        ex = np.sign(ex) * abs(ex) ** 0.75
        ey = np.sign(ey) * abs(ey) ** 0.85
        pts.append((ex * w / 2, ey * h / 2 - (0.004 if ey < 0 else 0)))
    verts = []
    for (u, vv) in pts:
        ang = cx_ang + u / GL_R
        verts.append((GL_R * math.sin(ang), EYE_Y + vv, GL_R * math.cos(ang) * 0.93 + 0.012))
    idx = [[0, 1 + k, 1 + (k + 1) % nseg] for k in range(nseg)]
    return np.array(verts), np.array(idx), [verts[1 + k] for k in range(nseg)]


lv, li, lring = lens(math.radians(19))
rv, ri, rring = lens(math.radians(-19))
lens_v, lens_i = merge((lv, li), (rv, ri))
add("acc_sunglasses_lens", "head", lens_v, lens_i, "eyewear",
    {"color": [0.03, 0.03, 0.035, 1], "rough": 0.06, "metal": 0.0, "tex": True, "double": True})
frame_parts = [tube(lring, 0.0032, 8, closed=True), tube(rring, 0.0032, 8, closed=True)]
bridge = [lring[len(lring) // 2], (0.0, EYE_Y + 0.008, GL_R * 0.93 + 0.016), rring[len(rring) // 2]]
frame_parts.append(tube(bridge, 0.0026, 8))
for sgn in (1, -1):
    start = (sgn * GL_R * math.sin(math.radians(33)), EYE_Y + 0.008, GL_R * math.cos(math.radians(33)) * 0.93 + 0.012)
    temple = [start]
    for k in range(1, 9):
        a = math.radians(33 + 60 * k / 8)
        temple.append((sgn * (0.083 + 0.004) * math.sin(a) * 1.04, EYE_Y + 0.008 - 0.004 * k / 8, 0.098 * math.cos(a) + 0.004))
    frame_parts.append(tube(temple, 0.0028, 8))
fv, fi = merge(*frame_parts)
add("acc_sunglasses_frame", "head", fv, fi, "eyewear", metal(0.35))

# ---- NECK accessories (torso local) -------------------------------------------------
def chain_path(dip=0.060, base_y=1.478, n=120):
    pts = []
    for k in range(n):
        s = TAU * k / n
        front = max(0.0, math.cos(s))
        y = base_y - dip * front ** 1.6
        t = tee_at(np.array([y]))[0]
        rx = t[1] + 0.006
        rz = t[2] + 0.007
        pts.append((rx * math.sin(s), y, t[3] + rz * math.cos(s)))
    return pts


cp = chain_path()
v, i = tube(cp, 0.0042, 8, closed=True, twist_amp=0.28, twist_freq=60 * math.pi / 120 * 2)
add("acc_chain", "torso", to_local("torso", v), i, "neckwear", metal(0.22))
cp2 = chain_path(dip=0.085, base_y=1.478)
v, i = tube(cp2, 0.0022, 6, closed=True)
low = min(cp2, key=lambda p: p[1])
pend_v, pend_i = loft_y(np.array([(-0.004, 0.0, 0.0, 0.0), (-0.0039, 0.016, 0.016, 0.0), (0.0039, 0.016, 0.016, 0.0), (0.004, 0.0, 0.0, 0.0)]), 28, 2.0)
pend_i = orient_radial(pend_v, pend_i.reshape(-1, 3))
pend_v, pend_i = weld_poles(pend_v, pend_i)
# rotate disc to face +z and place under the chain's low point
R = np.array([[1, 0, 0], [0, 0, -1], [0, 1, 0]], dtype=np.float64)
pend_v = pend_v @ R.T + np.array([low[0], low[1] - 0.021, low[2] + 0.006])
v, i = merge((v, i), (pend_v, pend_i))
add("acc_pendant", "torso", to_local("torso", v), i, "neckwear", metal(0.2))

# ---- WRIST accessories (arm local) --------------------------------------------------
def wrist_ring(y0, y1, add_r, n=40):
    sec = sample(ARM_KEYS, y1, y0, 0.003)[::-1].copy()
    sec[:, 1] += add_r
    sec[:, 2] += add_r
    v, i = loft_y(sec, n, 2.0)
    i = orient_radial(v, i.reshape(-1, 3))
    return v, i


bv, bi = wrist_ring(-0.468, -0.498, 0.0055)
# rim edges as thin tubes for thickness
face_v, face_i = loft_y(np.array([(-0.0045, 0.0, 0.0, 0.0), (-0.0044, 0.0195, 0.0195, 0.0), (0.0044, 0.0195, 0.0195, 0.0), (0.0045, 0.0, 0.0, 0.0)]), 32, 2.0)
face_i = orient_radial(face_v, face_i.reshape(-1, 3))
face_v, face_i = weld_poles(face_v, face_i)
Rx = np.array([[0, 1, 0], [-1, 0, 0], [0, 0, 1]], dtype=np.float64)  # disc normal -> +x
wr = sample(ARM_KEYS, -0.484, -0.482, 0.001)[0]
face_v = face_v @ Rx.T + np.array([wr[1] + 0.0095, -0.483, 0.0])
add("acc_watch_band", "armL", bv, bi, "wristwear", metal(0.3))
add("acc_watch_face", "armL", face_v, face_i, "wristwear",
    {"color": [0.06, 0.06, 0.07, 1], "rough": 0.12, "metal": 0.0, "tex": True, "double": False})
br_pts = []
wr2 = sample(ARM_KEYS, -0.492, -0.490, 0.001)[0]
for k in range(48):
    s = TAU * k / 48
    br_pts.append(((wr2[1] + 0.0065) * math.sin(s), -0.492 + 0.004 * math.sin(s * 1.0), (wr2[2] + 0.0065) * math.cos(s)))
v, i = tube(br_pts, 0.0032, 8, closed=True, twist_amp=0.25, twist_freq=1.3)
v, i = mirror_x(v, i)
add("acc_bracelet", "armR", v, i, "wristwear", metal(0.2))

# ---- WAIST accessories --------------------------------------------------------------
def belt_fn(ys):
    p = pants_at(ys)
    p[:, 1] += 0.005
    p[:, 2] += 0.005
    return p


v, i = column(belt_fn, 1.036, 1.066, n_seg=56, step=0.006)
add("acc_belt", "pelvis", to_local("pelvis", v), i, "waistwear", fabric(double=True, rough=0.5))
pz = pants_at(np.array([1.051]))[0]
bk_v, bk_i = box((0.0, 1.051, pz[2] + pz[3] + 0.010), (0.046, 0.034, 0.010), bevel_expo=5.0)
add("acc_belt_buckle", "pelvis", to_local("pelvis", bk_v), bk_i, "waistwear", metal(0.25))

hip = pants_at(np.array([0.985]))[0]
bag_c = (-(hip[1] + 0.040), 0.985, 0.020)
bag_v, bag_i = box(bag_c, (0.060, 0.150, 0.210), bevel_expo=3.2, n_seg=32)
add("acc_bag_body", "pelvis", to_local("pelvis", bag_v), bag_i, "bag", fabric(double=False, rough=0.55))


def strap_path(env):
    pts = []
    # front run: bag top-front -> over left shoulder -> back run -> bag top-back
    front = [(bag_c[0] + 0.01, 1.055, 0.075), (-0.10, 1.16, None), (0.0, 1.27, None), (0.09, 1.38, None), (0.150, 1.455, None)]
    back = [(0.09, 1.38, None), (0.0, 1.27, None), (-0.10, 1.16, None), (bag_c[0] + 0.01, 1.055, -0.035)]

    def surf(x, y, sgn):
        e = env(np.array([y]))[0]
        rx, rz, cz = e[1] + 0.008, e[2] + 0.010, e[3]
        u = np.clip(x / rx, -0.999, 0.999)
        return (x, y, cz + sgn * rz * (1 - abs(u) ** 2.35) ** (1 / 2.35))

    for (x, y, z) in front:
        pts.append((x, y, z) if z is not None else surf(x, y, +1))
    pts.append((0.168, 1.47, 0.0))
    for (x, y, z) in back:
        pts.append((x, y, z) if z is not None else surf(x, y, -1))
    # densify
    pts = np.array(pts)
    dense = []
    for a, b in zip(pts[:-1], pts[1:]):
        for t in np.linspace(0, 1, 8, endpoint=False):
            dense.append(a * (1 - t) + b * t)
    dense.append(pts[-1])
    return dense


v, i = tube(strap_path(tee_at), 0.0055, 8)
add("acc_bag_strap_top", "torso", to_local("torso", v), i, "bag", fabric(double=False, rough=0.6))
v, i = tube(strap_path(outer_at), 0.0055, 8)
add("acc_bag_strap_outer", "torso", to_local("torso", v), i, "bag", fabric(double=False, rough=0.6))

# ---- platform (scene root) ----------------------------------------------------------
PLAT_R = 0.64
pl = []
prof = [(0.0, -0.045), (PLAT_R - 0.01, -0.045), (PLAT_R, -0.035), (PLAT_R, -0.006), (PLAT_R - 0.006, 0.0), (0.0, 0.0)]
n_seg = 128
verts = []
for (r, y) in prof:
    for k in range(n_seg):
        a = TAU * k / n_seg
        verts.append((r * math.sin(a), y, r * math.cos(a)))
verts = np.array(verts)
idx = []
for rr in range(len(prof) - 1):
    for k in range(n_seg):
        a = rr * n_seg + k
        b = rr * n_seg + (k + 1) % n_seg
        idx += [a, a + n_seg, b, b, a + n_seg, b + n_seg]
idx = np.array(idx).reshape(-1, 3)
tri = verts[idx]
fn = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
cen = tri.mean(1)
out = np.where(np.abs(fn[:, 1:2]) > np.linalg.norm(fn[:, [0, 2]], axis=1, keepdims=True),
               np.stack([np.zeros(len(cen)), np.sign(cen[:, 1] + 0.0225), np.zeros(len(cen))], 1),
               np.stack([cen[:, 0], np.zeros(len(cen)), cen[:, 2]], 1))
flip = (fn * out).sum(1) < 0
idx[flip] = idx[flip][:, [0, 2, 1]]
verts, idx = weld_poles(verts, idx)
add("platform_base", "root", verts, idx, None, {"color": [0.11, 0.11, 0.12, 1], "rough": 0.58, "metal": 0.0, "tex": False, "double": False})

ticks = []
zero_tick = None
for k in range(72):
    a = TAU * k / 72
    major = k % 6 == 0
    r0 = PLAT_R - (0.085 if major else 0.050)
    r1 = PLAT_R - 0.018
    w = 0.0042 if major else 0.0024
    c = ((r0 + r1) / 2 * math.sin(a), 0.0009, (r0 + r1) / 2 * math.cos(a))
    bv_, bi_ = cuboid((w, 0.0018, r1 - r0))
    Ry = rot_y(a)
    bv_ = bv_ @ Ry.T + np.array(c)
    if k == 0:
        zero_tick = (bv_, bi_)
    else:
        ticks.append((bv_, bi_))
ring_pts = [((PLAT_R - 0.11) * math.sin(TAU * k / 160), 0.0006, (PLAT_R - 0.11) * math.cos(TAU * k / 160)) for k in range(160)]
ticks.append(tube(ring_pts, 0.0011, 6, closed=True))
tv, ti = merge(*ticks)
add("platform_ticks", "root", tv, ti, None, {"color": [0.55, 0.55, 0.58, 1], "rough": 0.4, "metal": 0.0, "tex": False, "double": False})
zv, zi = zero_tick
zv = zv.copy()
# longer orange zero marker
add("platform_tick_zero", "root", zv * np.array([1.6, 1.0, 1.25]) + np.array([0, 0, -0.012]), zi,
    None, {"color": [1.0, 0.2, 0.08, 1], "rough": 0.35, "metal": 0.0, "tex": False, "double": False})

# --------------------------------------------------------------------------------------
# normals + uvs
# --------------------------------------------------------------------------------------
def part_world(m, p):
    if m.part == "root":
        return p
    return to_world(m.part, p)


def part_world_dir(m, d):
    if m.part == "root":
        return d
    return d @ ROT[m.part].T


for m in MESHES:
    m.nrm = m.nrm_given if getattr(m, "nrm_given", None) is not None else smooth_normals(m.pos, m.idx)

bounds = {}
BOUND_SOURCES = {
    "top": ("top_torso_untucked", "top_sleeve_long", "top_crew_torso_over", "top_crew_sleeve_over"),
    "outer": ("outer_torso_closed", "outer_sleeve"),
    "bottom": ("bottom_pelvis", "bottom_leg_full"),
}
for m in MESHES:
    if m.group is None:
        continue
    src = BOUND_SOURCES.get(m.group)
    if src and not m.name.startswith(src):
        continue
    w = part_world(m, m.pos)
    if m.group == "shoe":
        w = m.pos  # side projection in foot-local space
    b = bounds.setdefault(m.group, [1e9, -1e9, 1e9, -1e9, 1e9, -1e9])
    b[0] = min(b[0], w[:, 0].min()); b[1] = max(b[1], w[:, 0].max())
    b[2] = min(b[2], w[:, 1].min()); b[3] = max(b[3], w[:, 1].max())
    b[4] = min(b[4], w[:, 2].min()); b[5] = max(b[5], w[:, 2].max())


def unweld(m):
    """one vertex per triangle corner so front/back UV islands never share vertices."""
    flat = m.idx.reshape(-1)
    m.pos = m.pos[flat]
    m.nrm = m.nrm[flat]
    m.idx = np.arange(len(flat)).reshape(-1, 3)


for m in MESHES:
    if getattr(m, "uv_given", None) is not None:
        m.uv = m.uv_given
        continue
    if m.group is None:
        # simple planar uv so textured materials still have TEXCOORD_0
        w = m.pos
        span = np.ptp(w, axis=0) + 1e-6
        m.uv = np.stack([(w[:, 0] - w[:, 0].min()) / span[0], (w[:, 1].max() - w[:, 1]) / span[1]], 1)
        continue
    unweld(m)
    b = bounds[m.group]
    if m.group == "shoe":
        w = m.pos
        n = m.nrm
        tri = w[m.idx]
        fn = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
        outer = fn[:, 0] * (1 if m.name.endswith("L") else -1) >= 0
        zs = (w[:, 2] - b[4]) / (b[5] - b[4])
        ys = (b[3] - w[:, 1]) / (b[3] - b[2])
        u = np.zeros(len(w))
        v = ys
        for t, o in enumerate(outer):
            for c in range(3):
                vi = m.idx[t, c]
                u[vi] = 0.5 * (1 - zs[vi]) if o else 0.5 + 0.5 * zs[vi]
        m.uv = np.stack([u, v], 1)
        continue
    w = part_world(m, m.pos)
    nw = part_world_dir(m, m.nrm)
    tri_w = w[m.idx]
    fn = np.cross(tri_w[:, 1] - tri_w[:, 0], tri_w[:, 2] - tri_w[:, 0])
    front = (fn[:, 2] + 0.25 * nw[m.idx].mean(1)[:, 2]) >= 0
    xs = (w[:, 0] - b[0]) / (b[1] - b[0])
    ys = (b[3] - w[:, 1]) / (b[3] - b[2])
    u = np.zeros(len(w))
    for t, f in enumerate(front):
        for c in range(3):
            vi = m.idx[t, c]
            u[vi] = 0.5 * xs[vi] if f else 0.5 + 0.5 * (1 - xs[vi])
    m.uv = np.stack([np.clip(u, 0, 1), np.clip(ys, 0, 1)], 1)

# --------------------------------------------------------------------------------------
# glb writer
# --------------------------------------------------------------------------------------
def png_white4():
    import zlib
    raw = b"".join(b"\x00" + b"\xff\xff\xff\xff" * 4 for _ in range(4))

    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)

    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 4, 4, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b""))


bin_parts = []
offset = 0


def add_bin(data):
    global offset
    pad = (-len(data)) % 4
    start = offset
    bin_parts.append(data + b"\x00" * pad)
    offset += len(data) + pad
    return start, len(data)


gltf = {
    "asset": {"version": "2.0", "generator": "cap0 gen_avatar.py"},
    "scene": 0,
    "scenes": [{"nodes": []}],
    "nodes": [], "meshes": [], "materials": [], "accessors": [], "bufferViews": [],
    "buffers": [], "images": [], "textures": [], "samplers": [],
}
img = png_white4()
s, l = add_bin(img)
gltf["bufferViews"].append({"buffer": 0, "byteOffset": s, "byteLength": l})
gltf["images"].append({"bufferView": 0, "mimeType": "image/png"})
gltf["samplers"].append({"magFilter": 9729, "minFilter": 9987, "wrapS": 33071, "wrapT": 33071})
gltf["textures"].append({"source": 0, "sampler": 0})


def accessor(arr, ctype, typ, target=None, minmax=False):
    data = arr.tobytes()
    s, l = add_bin(data)
    bv = {"buffer": 0, "byteOffset": s, "byteLength": l}
    if target:
        bv["target"] = target
    gltf["bufferViews"].append(bv)
    acc = {"bufferView": len(gltf["bufferViews"]) - 1, "componentType": ctype, "count": int(arr.shape[0]), "type": typ}
    if minmax:
        acc["min"] = [float(x) for x in arr.min(0)]
        acc["max"] = [float(x) for x in arr.max(0)]
    gltf["accessors"].append(acc)
    return len(gltf["accessors"]) - 1


tri_total = 0
for m in MESHES:
    mat = m.material
    md = {
        "name": m.name,
        "pbrMetallicRoughness": {
            "baseColorFactor": [float(c) for c in mat.get("color", [1, 1, 1, 1])],
            "metallicFactor": float(mat.get("metal", 0.0)),
            "roughnessFactor": float(mat.get("rough", 0.8)),
        },
        "doubleSided": bool(mat.get("double", False)),
    }
    if mat.get("tex", False):
        md["pbrMetallicRoughness"]["baseColorTexture"] = {"index": 0, "texCoord": 0}
    gltf["materials"].append(md)
    pos = m.pos.astype(np.float32)
    nrm = m.nrm.astype(np.float32)
    uv = m.uv.astype(np.float32)
    ind = m.idx.reshape(-1)
    ind = ind.astype(np.uint32 if ind.max() > 65535 else np.uint16)
    tri_total += len(m.idx)
    a_pos = accessor(pos, 5126, "VEC3", 34962, True)
    a_nrm = accessor(nrm, 5126, "VEC3", 34962)
    a_uv = accessor(uv, 5126, "VEC2", 34962)
    a_ind = accessor(ind, 5125 if ind.dtype == np.uint32 else 5123, "SCALAR", 34963)
    prim = {"attributes": {"POSITION": a_pos, "NORMAL": a_nrm, "TEXCOORD_0": a_uv},
            "indices": a_ind, "material": len(gltf["materials"]) - 1, "mode": 4}
    mesh = {"name": m.name, "primitives": [prim]}
    if getattr(m, "morphs", None) is not None:
        prim["targets"] = [{"POSITION": accessor(d.astype(np.float32), 5126, "VEC3", 34962, True)} for d in m.morphs]
        mesh["weights"] = [0.0] * len(m.morphs)
        mesh["extras"] = {"targetNames": list(AH.MORPHS)}
    gltf["meshes"].append(mesh)
    gltf["nodes"].append({"name": m.name, "mesh": len(gltf["meshes"]) - 1})
    gltf["scenes"][0]["nodes"].append(len(gltf["nodes"]) - 1)

binary = b"".join(bin_parts)
gltf["buffers"].append({"byteLength": len(binary)})
js = json.dumps(gltf, separators=(",", ":")).encode()
js += b" " * ((-len(js)) % 4)
glb = struct.pack("<III", 0x46546C67, 2, 12 + 8 + len(js) + 8 + len(binary))
glb += struct.pack("<II", len(js), 0x4E4F534A) + js
glb += struct.pack("<II", len(binary), 0x004E4942) + binary
open(sys.argv[1], "wb").write(glb)
print("meshes", len(MESHES), "triangles", tri_total, "bytes", len(glb))

# --------------------------------------------------------------------------------------
# kotlin spec
# --------------------------------------------------------------------------------------
def f3(v):
    return "Float3(%.5ff, %.5ff, %.5ff)" % tuple(v)


lines = []
lines.append("package com.cap0.studio.render\n")
lines.append("/** Generated by tools/gen_avatar.py - rest-pose rig + UV projection bounds. Do not edit. */")
lines.append("object AvatarSpec {")
lines.append("    const val ASSET = \"models/cap0_avatar.glb\"")
lines.append("    const val ARM_ANGLE_DEG = %.4ff" % math.degrees(ARM_ANGLE))
lines.append("    const val LEG_ANGLE_DEG = %.4ff" % math.degrees(LEG_ANGLE))
lines.append("    const val FOOT_YAW_DEG = %.4ff" % math.degrees(FOOT_YAW))
lines.append("    const val LEG_LENGTH = %.4ff" % LEG_LEN)
lines.append("    const val PLATFORM_RADIUS = %.4ff" % PLAT_R)
for k, v in PIVOTS.items():
    lines.append("    val PIVOT_%s = %s" % (k.upper(), f3(v)))
lines.append("    /** world-space (shoe: foot-local) bounds per UV group: minX, maxX, minY, maxY, minZ, maxZ */")
lines.append("    val UV_BOUNDS: Map<String, FloatArray> = mapOf(")
for g, b in sorted(bounds.items()):
    lines.append("        \"%s\" to floatArrayOf(%s)," % (g, ", ".join("%.5ff" % x for x in b)))
lines.append("    )")
lines.append("    /** face-shape morph targets on head-attached meshes, in glTF target order */")
lines.append("    val MORPHS = listOf(%s)" % ", ".join('"%s"' % k for k in AH.MORPHS))
lines.append("    val HAIR_STYLES = listOf(%s)" % ", ".join('"%s"' % k for k in AH.HAIR_STYLES))
lines.append("    val BEARD_STYLES = listOf(%s)" % ", ".join('"%s"' % k for k in AH.BEARD_STYLES))
lines.append("    val MOUSTACHE_STYLES = listOf(%s)" % ", ".join('"%s"' % k for k in AH.MOUSTACHE_STYLES))
lines.append("    /** nodes that carry the morph targets */")
lines.append("    val MORPH_NODES: Set<String> = setOf(%s)" % ", ".join('"%s"' % m.name for m in MESHES if getattr(m, "morphs", None) is not None))
lines.append("    /** node name -> body part it is skinned to */")
lines.append("    val NODE_PART: Map<String, String> = mapOf(")
for m in MESHES:
    lines.append("        \"%s\" to \"%s\"," % (m.name, m.part))
lines.append("    )")
lines.append("}")
open(sys.argv[2], "w").write("\n".join(lines) + "\n")
print("bounds", json.dumps({k: [round(x, 3) for x in v] for k, v in bounds.items()}))

# preview data for tools/preview_avatar.py
_prev = {m.name: np.concatenate([part_world(m, m.pos)[m.idx].reshape(-1, 3)], 0) for m in MESHES}
_prev.update({m.name + "__n": part_world_dir(m, m.nrm)[m.idx].reshape(-1, 3) for m in MESHES})
np.savez_compressed("/tmp/cap0_avatar_preview.npz", **_prev)
