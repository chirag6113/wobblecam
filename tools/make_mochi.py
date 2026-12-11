"""Builds Mochi, an original cat character: a skinned, animated, textured GLB made from code.

    python tools/make_mochi.py        (needs numpy, scikit-image and Pillow)

The body is a smooth blend of simple shapes, each tied to one bone, so the skin weights come from the same blend.
"""
import io, json, struct, sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw
from skimage.measure import marching_cubes

OUT = Path(__file__).parent.parent / "app/src/main/assets/characters/mochi/model.glb"

# name: (parent, position in the rest pose). Y is up, the cat faces +Z, its left is +X.
BONES = {
    "hips": (None, (0, .26, 0)), "chest": ("hips", (0, .40, 0)), "head": ("chest", (0, .55, .01)),
    "earL": ("head", (.13, .86, 0)), "earR": ("head", (-.13, .86, 0)),
    "armL": ("chest", (.15, .47, 0)), "handL": ("armL", (.25, .36, .02)), "armR": ("chest", (-.15, .47, 0)), "handR": ("armR", (-.25, .36, .02)),
    "legL": ("hips", (.09, .21, 0)), "footL": ("legL", (.095, .07, 0)), "legR": ("hips", (-.09, .21, 0)), "footR": ("legR", (-.095, .07, 0)),
    "tail1": ("hips", (0, .22, -.16)), "tail2": ("tail1", (0, .28, -.28)), "tail3": ("tail2", (0, .42, -.33)),
}
NAMES = list(BONES); IDX = {n: i for i, n in enumerate(NAMES)}
CREAM, ORANGE, BROWN, PINK = (1, .95, .86), (.96, .62, .28), (.36, .24, .22), (1, .62, .66)

def ellipsoid(p, c, r):
    q = (p - np.array(c)) / np.array(r); k = np.linalg.norm(q, axis=-1)
    return (k - 1) * min(r)
def capsule(p, a, b, ra, rb):
    a, b = np.array(a), np.array(b); ab = b - a
    t = np.clip(((p - a) @ ab) / (ab @ ab), 0, 1)
    return np.linalg.norm(p - a - t[..., None] * ab, axis=-1) - (ra + (rb - ra) * t)

SHAPES = [  # bone, distance function
    ("hips", lambda p: ellipsoid(p, (0, .25, 0), (.185, .16, .165))), ("chest", lambda p: ellipsoid(p, (0, .40, 0), (.15, .15, .135))),
    ("head", lambda p: ellipsoid(p, (0, .715, .015), (.245, .2, .205))), ("head", lambda p: ellipsoid(p, (0, .655, .17), (.1, .06, .06))),
    ("earL", lambda p: capsule(p, (.135, .83, 0), (.175, .965, 0), .075, .018)), ("earR", lambda p: capsule(p, (-.135, .83, 0), (-.175, .965, 0), .075, .018)),
    ("armL", lambda p: capsule(p, (.12, .46, 0), (.25, .36, .02), .05, .046)), ("handL", lambda p: ellipsoid(p, (.28, .33, .025), (.056, .056, .056))),
    ("armR", lambda p: capsule(p, (-.12, .46, 0), (-.25, .36, .02), .05, .046)), ("handR", lambda p: ellipsoid(p, (-.28, .33, .025), (.056, .056, .056))),
    ("legL", lambda p: capsule(p, (.09, .2, 0), (.095, .07, 0), .075, .058)), ("footL", lambda p: ellipsoid(p, (.098, .048, .035), (.068, .048, .098))),
    ("legR", lambda p: capsule(p, (-.09, .2, 0), (-.095, .07, 0), .075, .058)), ("footR", lambda p: ellipsoid(p, (-.098, .048, .035), (.068, .048, .098))),
    ("tail1", lambda p: capsule(p, (0, .2, -.13), (0, .28, -.28), .044, .042)), ("tail2", lambda p: capsule(p, (0, .28, -.28), (0, .42, -.33), .042, .04)),
    ("tail3", lambda p: capsule(p, (0, .42, -.33), (0, .53, -.27), .04, .038)),
]
def field(p):
    d = np.stack([f(p) for _, f in SHAPES], -1); k = 42
    return -np.log(np.exp(-k * np.clip(d, -1, 1)).sum(-1)) / k, d

def body():
    h = .0125; lo, hi = np.array([-.4, -.03, -.44]), np.array([.4, 1.04, .32])
    n = np.ceil((hi - lo) / h).astype(int)
    g = np.stack(np.meshgrid(*[lo[i] + h * np.arange(n[i]) for i in range(3)], indexing="ij"), -1)
    v, f, _, _ = marching_cubes(field(g)[0], 0, spacing=(h,) * 3); v = v + lo
    e = 1e-3; nrm = np.stack([field(v + np.eye(3)[i] * e)[0] - field(v - np.eye(3)[i] * e)[0] for i in range(3)], -1)
    nrm /= np.linalg.norm(nrm, axis=1, keepdims=True)
    a, b, c = (v[f[:, i]] for i in range(3))
    if (np.einsum("ij,ij->i", np.cross(b - a, c - a), nrm[f[:, 0]]) < 0).mean() > .5: f = f[:, ::-1]
    d = field(v)[1]; w = np.zeros((len(v), len(NAMES)))
    for i, (bone, _) in enumerate(SHAPES): w[:, IDX[bone]] += np.exp(-55 * d[:, i])
    order = np.argsort(-w, 1)[:, :4]; ww = np.take_along_axis(w, order, 1); ww /= ww.sum(1, keepdims=True)
    # Calico coat.
    col = np.tile(np.array(CREAM), (len(v), 1)); x, y, z = v.T
    def patch(mask, colour, soft=.012): m = np.clip(mask / soft, 0, 1)[:, None]; col[:] = col * (1 - m) + np.array(colour) * m
    patch(.17 - np.linalg.norm((v - [.17, .84, -.02]) * [1, 1, .7], axis=1), ORANGE); patch(.16 - np.linalg.norm((v - [-.18, .86, -.04]) * [1, 1, .7], axis=1), BROWN)
    patch(.13 - np.linalg.norm(v - [-.1, .33, -.14], axis=1), ORANGE); patch(.1 - np.linalg.norm(v - [.15, .25, -.07], axis=1), BROWN)
    patch(np.where(z < -.24, y - .36, -1), ORANGE); patch(.026 - np.linalg.norm((v - [0, .672, .236]) * [.9, 1.35, 1], axis=1), PINK, .004)
    for s in (1, -1): patch(np.where(z > .012, .034 - np.linalg.norm((v - [s * .152, .885, .05]) * [1.1, .62, .4], axis=1), -1), PINK, .006)
    patch(.06 - np.linalg.norm(v - [.28, .31, .025], axis=1), ORANGE)
    return v, nrm, f, order, ww, col

def ball(c, r, squash, joint, uv_front=True, nu=28, nv=18):
    v, n, t = [], [], []
    for j in range(nv + 1):
        for i in range(nu + 1):
            a, b = 2 * np.pi * i / nu, np.pi * j / nv; d = np.array([np.sin(b) * np.sin(a), np.cos(b), np.sin(b) * np.cos(a)])
            v.append(np.array(c) + d * r * np.array(squash)); m = d / np.array(squash); n.append(m / np.linalg.norm(m)); t.append((.5 + d[0] * .5, .5 - d[1] * .5))
    f = [q for j in range(nv) for i in range(nu) for q in ((j * (nu + 1) + i, (j + 1) * (nu + 1) + i, j * (nu + 1) + i + 1), (j * (nu + 1) + i + 1, (j + 1) * (nu + 1) + i, (j + 1) * (nu + 1) + i + 1))]
    return np.array(v), np.array(n), np.array(f), np.array(t), IDX[joint]

def eye_picture():
    s = 512; im = Image.new("RGB", (s, s), (38, 28, 40)); d = ImageDraw.Draw(im)
    def o(x, y, r, c): d.ellipse([s * (x - r), s * (y - r), s * (x + r), s * (y + r)], fill=c)
    o(.5, .5, .43, (74, 168, 120)); o(.5, .56, .34, (126, 214, 150)); o(.5, .5, .27, (24, 18, 30)); o(.37, .34, .13, (255, 255, 255)); o(.64, .66, .06, (235, 250, 255))
    b = io.BytesIO(); im.resize((256, 256), Image.LANCZOS).save(b, "PNG"); return b.getvalue()

def quat(x=0, y=0, z=0):
    x, y, z = np.radians([x, y, z]) / 2; cx, sx, cy, sy, cz, sz = np.cos(x), np.sin(x), np.cos(y), np.sin(y), np.cos(z), np.sin(z)
    return [sx * cy * cz - cx * sy * sz, cx * sy * cz + sx * cy * sz, cx * cy * sz - sx * sy * cz, cx * cy * cz + sx * sy * sz]

S = lambda t, n=1, p=0: np.sin(2 * np.pi * (n * t + p))
def life(t, n=1): return {"tail1": (0, 22 * S(t, n), 0), "tail2": (0, 20 * S(t, n, -.12), 0), "tail3": (0, 20 * S(t, n, -.24), 0)}
def idle(t): return {**life(t), "chest": (2 * S(t), 0, 0), "head": (-2 * S(t), 5 * S(t, 1, .2), 3 * S(t)), "armL": (0, 0, -6 + 3 * S(t)), "armR": (0, 0, 6 - 3 * S(t)), "earL": (0, 0, -4 * max(0, S(t, 3))), "earR": (0, 0, 4 * max(0, S(t, 3, .3)))}, (0, .004 * S(t), 0)
def gait(t, a, lean, up, arms): return {**life(t), "hips": (lean, 6 * S(t), 3 * S(t)), "head": (-lean, -6 * S(t), 0), "legL": (-a * S(t), 0, 0), "legR": (a * S(t), 0, 0), "footL": (a * .6 * max(0, S(t, 1, .25)), 0, 0), "footR": (a * .6 * max(0, S(t, 1, .75)), 0, 0), "armL": (arms * S(t), 0, -12), "armR": (-arms * S(t), 0, 12), "earL": (-lean, 0, 0), "earR": (-lean, 0, 0)}, (0, up * abs(S(t)), 0)
def dance(t): return {**life(t, 2), "hips": (0, 14 * S(t), 11 * S(t, 2)), "chest": (0, 0, -9 * S(t, 2)), "head": (0, 10 * S(t), -10 * S(t, 2, .05)), "armL": (0, 0, 65 + 40 * S(t, 2)), "armR": (0, 0, -65 + 40 * S(t, 2)), "handL": (0, 0, 25 * S(t, 2)), "handR": (0, 0, 25 * S(t, 2)), "legL": (-22 * max(0, S(t, 2)), 0, 0), "legR": (-22 * max(0, -S(t, 2)), 0, 0)}, (.035 * S(t, 2), .03 * abs(S(t, 2)), 0)
def wave(t): return {**idle(t)[0], "head": (0, 0, -8), "armR": (0, 0, -100 + 12 * S(t, 2)), "handR": (0, 0, 28 * S(t, 4))}, (0, 0, 0)
def jump(t):
    k = np.clip((t - .25) / .55, 0, 1); air = 4 * k * (1 - k); c = np.sin(np.pi * np.clip(t / .25, 0, 1)) + .7 * np.sin(np.pi * np.clip((t - .8) / .2, 0, 1))
    return {**life(t), "legL": (-30 * c + 18 * air, 0, 0), "legR": (-30 * c + 18 * air, 0, 0), "footL": (34 * c + 16 * air, 0, 0), "footR": (34 * c + 16 * air, 0, 0), "chest": (14 * c, 0, 0), "armL": (0, 0, 105 * air - 10 * c), "armR": (0, 0, -105 * air + 10 * c)}, (0, .42 * air - .045 * c, 0)
def spin(t): return {**life(t, 2), "hips": (0, 360 * t, 0), "armL": (0, 0, 46), "armR": (0, 0, -46), "legR": (-24, 0, 0), "head": (0, 0, 6 * S(t, 2))}, (0, .03 * abs(S(t, 1)), 0)
def flip(t):
    k = np.clip((t - .25) / .5, 0, 1); air = 4 * k * (1 - k); e = k * k * (3 - 2 * k)
    return {**life(t), "hips": (-360 * e, 0, 0), "legL": (-60 * air, 0, 0), "legR": (-60 * air, 0, 0), "armL": (0, 0, 70 * air), "armR": (0, 0, -70 * air), "head": (14 * air, 0, 0)}, (0, .6 * air - .035 * np.sin(np.pi * np.clip(t / .25, 0, 1)), 0)
CLIPS = {"Idle": (2.4, 32, idle), "Walk": (.8, 20, lambda t: gait(t, 30, 3, .015, 26)), "Run": (.48, 20, lambda t: gait(t, 48, 16, .045, 50)), "Dance": (1.4, 36, dance), "Wave": (1.6, 36, wave), "Jump": (1.05, 32, jump), "Spin": (.9, 28, spin), "Backflip": (1.3, 40, flip)}

class File:
    def __init__(self): self.bin = bytearray(); self.views = []; self.acc = []
    def view(self, data, target=None):
        while len(self.bin) % 4: self.bin.append(0)
        v = {"buffer": 0, "byteOffset": len(self.bin), "byteLength": len(data)}
        if target: v["target"] = target
        self.bin += data; self.views.append(v); return len(self.views) - 1
    def add(self, a, kind, ctype=5126, target=None, bounds=False, normalized=False):
        a = np.asarray(a, {5126: "<f4", 5125: "<u4", 5123: "<u2", 5121: "u1"}[ctype])
        x = {"bufferView": self.view(a.tobytes(), target), "componentType": ctype, "count": len(a), "type": kind}
        if bounds: x["min"], x["max"] = [np.atleast_1d(f(a, axis=0)).astype(float).tolist() for f in (np.min, np.max)]
        if normalized: x["normalized"] = True
        self.acc.append(x); return len(self.acc) - 1

def main():
    g = File(); v, n, f, j, w, col = body()
    linear = np.round(np.power(col, 2.2) * 255)
    wb = np.round(w * 255); wb[:, 0] += 255 - wb.sum(1)
    prims = [{"attributes": {"POSITION": g.add(v, "VEC3", target=34962, bounds=True), "NORMAL": g.add(n, "VEC3", target=34962),
              "COLOR_0": g.add(np.c_[linear, np.full(len(v), 255)], "VEC4", 5121, 34962, normalized=True), "JOINTS_0": g.add(j, "VEC4", 5121, 34962), "WEIGHTS_0": g.add(wb, "VEC4", 5121, 34962, normalized=True)},
              "indices": g.add(f.ravel(), "SCALAR", 5125 if len(v) > 65535 else 5123, 34963), "material": 0}]
    for s in (1, -1):
        ev, en, ef, et, ej = ball((s * .098, .735, .168), .056, (1, 1.15, .62), "head")
        jj = np.zeros((len(ev), 4)); jj[:, 0] = ej; ww = np.zeros((len(ev), 4)); ww[:, 0] = 1
        prims.append({"attributes": {"POSITION": g.add(ev, "VEC3", target=34962, bounds=True), "NORMAL": g.add(en, "VEC3", target=34962), "TEXCOORD_0": g.add(et, "VEC2", target=34962),
                      "JOINTS_0": g.add(jj, "VEC4", 5121, 34962), "WEIGHTS_0": g.add(ww, "VEC4", target=34962)}, "indices": g.add(ef.ravel(), "SCALAR", 5123, 34963), "material": 1})
    nodes = []
    for name, (parent, pos) in BONES.items():
        off = np.array(pos) - (np.array(BONES[parent][1]) if parent else 0)
        node = {"name": name, "translation": [round(float(x), 5) for x in off]}
        kids = [IDX[k] for k, (p, _) in BONES.items() if p == name]
        if kids: node["children"] = kids
        nodes.append(node)
    inv = np.tile(np.eye(4), (len(NAMES), 1, 1))
    for i, nme in enumerate(NAMES): inv[i, 3, :3] = -np.array(BONES[nme][1])  # column-major, so the offset is the last row here
    skin = {"joints": list(range(len(NAMES))), "skeleton": 0, "inverseBindMatrices": g.add(inv.reshape(-1, 16), "MAT4")}
    nodes.append({"name": "Mochi", "mesh": 0, "skin": 0})
    anims = []
    for name, (secs, keys, fn) in CLIPS.items():
        ts = np.linspace(0, 1, keys + 1); poses = [fn(0 if name not in ("Spin", "Backflip", "Jump") and t == 1 else t) for t in ts]
        time = g.add(ts * secs, "SCALAR", bounds=True); ch, sm = [], []
        for bone in sorted({b for p, _ in poses for b in p}, key=IDX.get):
            q = np.array([quat(*p.get(bone, (0, 0, 0))) for p, _ in poses])
            for k in range(1, len(q)):
                if q[k] @ q[k - 1] < 0: q[k] *= -1
            sm.append({"input": time, "output": g.add(q, "VEC4"), "interpolation": "LINEAR"}); ch.append({"sampler": len(sm) - 1, "target": {"node": IDX[bone], "path": "rotation"}})
        sm.append({"input": time, "output": g.add(np.array([np.array(BONES["hips"][1]) + np.array(o) for _, o in poses]), "VEC3"), "interpolation": "LINEAR"}); ch.append({"sampler": len(sm) - 1, "target": {"node": 0, "path": "translation"}})
        anims.append({"name": name, "channels": ch, "samplers": sm})
    image = g.view(eye_picture())
    while len(g.bin) % 4: g.bin.append(0)
    doc = {"asset": {"version": "2.0", "generator": "WobbleCam tools/make_mochi.py"}, "scene": 0, "scenes": [{"nodes": [0, len(nodes) - 1]}], "nodes": nodes, "skins": [skin],
           "meshes": [{"name": "Mochi", "primitives": prims}], "animations": anims, "images": [{"bufferView": image, "mimeType": "image/png"}], "textures": [{"source": 0}],
           "materials": [{"name": "Fur", "pbrMetallicRoughness": {"roughnessFactor": .85, "metallicFactor": 0}}, {"name": "Eyes", "pbrMetallicRoughness": {"baseColorTexture": {"index": 0}, "roughnessFactor": .2, "metallicFactor": 0}}],
           "accessors": g.acc, "bufferViews": g.views, "buffers": [{"byteLength": len(g.bin)}]}
    js = json.dumps(doc, separators=(",", ":")).encode(); js += b" " * (-len(js) % 4)
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else OUT; out.parent.mkdir(parents=True, exist_ok=True)
    out.write_bytes(struct.pack("<4sIIII", b"glTF", 2, 28 + len(js) + len(g.bin), len(js), 0x4E4F534A) + js + struct.pack("<II", len(g.bin), 0x004E4942) + g.bin)
    print(out, f"{out.stat().st_size / 1024:.0f} KB, {len(v)} points, {len(f)} triangles, {len(NAMES)} bones, {len(anims)} clips")

main()
