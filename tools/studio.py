"""The character studio: layered bodies (fur, clothes, hair), painted textures with soft shadows, and proper eyes.

A character is a list of layers. Each layer is a smooth blend of shapes tied to bones, like in parts.py, with its
own paint. Blender only simplifies the mesh and lays out the texture (unwrap_blender.py); all the painting happens here,
straight from the shapes, so edges stay sharp.

    python tools/studio.py [--preview sheet.png] [id ...]
"""
import io, json, os, struct, subprocess, sys, tempfile
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from scipy.ndimage import distance_transform_edt
from skimage.measure import marching_cubes
from parts import (A, ASSETS, BETTER, File, Paint, S, STANDARD, both, capsule, ellipsoid, matrix, poses, quat, rgb, rigid, skeleton, solid)

SIZE = 1024

# ---------------------------------------------------------------- shapes

def box(c, half, r=.02, rot=(0, 0, 0)):
    R = matrix(quat(*rot))
    def f(p):
        q = np.abs((p - A(c)) @ R) - (A(half) - r)
        return np.linalg.norm(np.maximum(q, 0), axis=-1) + np.minimum(q.max(-1), 0) - r
    return f
def blob(c, r, rot=(0, 0, 0)):
    """An ellipsoid that can be turned."""
    R = matrix(quat(*rot))
    return lambda p: (np.linalg.norm(((p - A(c)) @ R) / A(r), axis=-1) - 1) * min(r)
def ring(c, big, small, squash=1.0, rot=(0, 0, 0)):
    """A flat ring lying in XZ; squash narrows it front to back."""
    R = matrix(quat(*rot))
    def f(p):
        q = (p - A(c)) @ R; return np.hypot(np.hypot(q[..., 0], q[..., 2] / squash) - big, q[..., 1]) - small
    return f
def minus(f, *holes, k=.012):
    def g(p):
        d = f(p)
        for h in holes: d = np.maximum(d, -h(p)) + k * np.exp(-((d + h(p)) / (2 * k)) ** 2) * .25
        return d
    return g
def spline(points, radii, steps=4):
    """Capsules along a smooth curve through the points, steps-1 of them between each pair."""
    p = np.c_[A(points), A(radii)].astype(float); e = np.vstack([2 * p[0] - p[1], p, 2 * p[-1] - p[-2]]); out = []
    for i in range(1, len(p)):
        a, b, c, d = e[i - 1:i + 3]
        for t in np.arange(steps) / steps: out.append(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t ** 2 + (3 * b - a - 3 * c + d) * t ** 3))
    out = A(out + [p[-1]]); return chain([tuple(q[:3]) for q in out], list(np.maximum(out[:, 3], .003)))
def chain(points, radii): return [capsule(a, b, ra, rb) for a, b, ra, rb in zip(points, points[1:], radii, radii[1:])]

def layer(shapes, base, paint=None, fur=0.0, gloss=False, cuts=(), k=42, h=.011, ao=1.0):
    return dict(shapes=shapes, base=base, paint=paint or (lambda p: None), fur=fur, gloss=gloss, cuts=list(cuts), k=k, h=h, ao=ao)
def field(l, p):
    d = np.stack([f(p) for _, f in l["shapes"]], -1); k = l["k"]; e = np.exp(-k * np.clip(d, -1, 1)); bones = [b for b, _ in l["shapes"]]
    # A leg blends with the body but never with the other leg, and an arm only with the chest, so limbs come away cleanly when they move.
    left, right, arms, low = ([i for i, b in enumerate(bones) if b.startswith(t)] for t in (("legL", "footL"), ("legR", "footR"), ("arm", "hand"), ("hips", "leg", "foot", "tail", "head", "ear", "tip", "wing")))
    skip = [set(x) for x in ((right + arms, left + arms) if left and right else (arms,))] + ([set(low)] if arms else [])
    v = np.min([-np.log(e[..., [i for i in range(len(bones)) if i not in x]].sum(-1) + 1e-30) / k if len(x) < len(bones) else np.full(e.shape[:-1], 9.0) for x in skip], 0)
    for c in l["cuts"]: v = np.maximum(v, -c(p))
    return v, d
def gradient(l, v, e=1.5e-3):
    n = np.stack([field(l, v + np.eye(3)[i] * e)[0] - field(l, v - np.eye(3)[i] * e)[0] for i in range(3)], -1)
    return n / (np.linalg.norm(n, axis=1, keepdims=True) + 1e-9)

# ---------------------------------------------------------------- noise, for fur and cloth

def noise(p, seed=0):
    i = np.floor(p).astype(np.int64); f = p - i; f = f * f * (3 - 2 * f); out = 0
    for c in range(8):
        o = A([c & 1, c >> 1 & 1, c >> 2 & 1]); q = i + o
        h = (q[:, 0] * 73856093 ^ q[:, 1] * 19349663 ^ q[:, 2] * 83492791 ^ seed * 2654435761) & 0xFFFFFFFF
        h = (h ^ h >> 13) * 1274126177 & 0xFFFFFFFF; h = (h ^ h >> 16) & 0xFFFF
        out = out + h / 65535 * np.prod(np.where(o, f, 1 - f), 1)
    return out
def strands(v, n):
    """Fine streaks that hang down the body, with softer clumps over them."""
    warp = np.c_[noise(v * 14, 1), noise(v * 14, 2), noise(v * 14, 3)] * .03; q = v + warp
    return .5 * noise(q * A([260, 46, 260]), 4) + .3 * noise(q * A([120, 22, 120]), 5) + .2 * noise(q * A([46, 14, 46]), 6) - .5

# ---------------------------------------------------------------- eyes

def eye(iris, style="cute", lid=0.0, look=(0, 0)):
    """cute: nearly all iris. human: white round the iris. anime: tall, shaded, with lashes. lid 0..1 half-closes it."""
    s = 1024; im = Image.new("RGB", (s, s), (252, 250, 250)); d = ImageDraw.Draw(im); c = rgb(iris)
    col = lambda k: tuple(int(255 * x) for x in np.clip(c * k if k <= 1 else 1 - (1 - c) * (2 - k), 0, 1))
    def o(x, y, rx, ry, f): d.ellipse([s * (x - rx), s * (y - ry), s * (x + rx), s * (y + ry)], fill=f)
    r, sq = {"cute": (.385, 1), "human": (.27, 1), "anime": (.33, 1.28), "dot": (.49, 1)}[style]; x, y = .5 + look[0], .5 + look[1]
    if style == "dot": im.paste((26, 20, 28), (0, 0, s, s))
    else:
        o(x, y, r, r * sq, col(.32))
        for i in range(40): t = i / 39; o(x, y + r * .10 * t, r * (.93 - .30 * t), r * sq * (.93 - .30 * t), col(.62 + .95 * t))
        o(x, y, r * .50, r * sq * .54, (18, 12, 20))
        if style == "anime": o(x, y + r * .72, r * .5, r * .26, col(1.6))
    o(x - r * .36, y - r * .42, r * .27, r * .31, (255, 255, 255)); o(x + r * .38, y + r * .42, r * .13, r * .14, (255, 255, 255))
    im = im.filter(ImageFilter.GaussianBlur(2)); a = np.asarray(im).astype(float); yy, xx = np.mgrid[0:s, 0:s] / s
    rad = np.hypot(xx - .5, yy - .5); shade = 1 - .38 * np.clip((.36 - yy) / .3, 0, 1); a *= shade[..., None]
    edge = np.clip((rad - .452) / .012, 0, 1) * np.where(yy < .62, 1, .55) if style != "dot" else 0
    top = np.clip((.5 - .40 + .46 * lid + .45 * (xx - .5) ** 2 - yy) / .012, 0, 1) if style != "dot" else 0
    m = np.maximum(edge, top)[..., None] if style != "dot" else 0
    a = a * (1 - m) + A([34, 22, 28]) * m
    b = io.BytesIO(); Image.fromarray(np.clip(a, 0, 255).astype("u1")).resize((256, 256), Image.LANCZOS).save(b, "PNG"); return b.getvalue()
def eyeballs(x, y, z, r, turn=14, tilt=0, squash=(1, 1.12, .5)):
    return [solid("head", (s * x, y, z), A(squash) * r, "#FFFFFF", rot=(tilt, s * turn, 0), nu=28, nv=18) for s in (1, -1)]

# ---------------------------------------------------------------- mesh, texture

def blender():
    given = os.environ.get("BLENDER")
    if given: return given
    found = sorted(Path(r"C:\Program Files\WindowsApps").glob("BlenderFoundation.Blender_*/Blender/blender.exe")) if os.name == "nt" else []
    launcher = Path.home() / "AppData/Local/Microsoft/WindowsApps/blender-launcher.exe"
    return str(found[-1]) if found else str(launcher)

def surface(l, others):
    h = l["h"]; lo, hi = l.get("bounds", (A([-.62, -.03, -.62]), A([.62, 1.35, .62]))); n = np.ceil((hi - lo) / h).astype(int)
    axes = [lo[i] + h * np.arange(n[i]) for i in range(3)]; vol = np.empty(n, "f4")
    for i, x in enumerate(axes[0]):
        g = np.stack(np.meshgrid([x], axes[1], axes[2], indexing="ij"), -1)[0]; vol[i] = field(l, g)[0]
    v, f, _, _ = marching_cubes(vol, 0, spacing=(h,) * 3); v = v + lo; nrm = gradient(l, v)
    a, b, c = (v[f[:, i]] for i in range(3))
    if (np.einsum("ij,ij->i", np.cross(b - a, c - a), nrm[f[:, 0]]) < 0).mean() > .5: f = f[:, ::-1]
    hidden = np.zeros(len(v), bool)
    for o in others: hidden |= field(o, v)[0] < -.014
    return v, f[~hidden[f].all(1)]

def unwrap(layers, target):
    """Simplifies and unwraps every layer in Blender. Returns vertices, faces, uv, layer of each vertex."""
    vs, fs, ls, off = [], [], [], 0
    for i, l in enumerate(layers):
        v, f = surface(l, [o for o in layers if o is not l]); vs.append(v); fs.append(f + off); ls.append(np.full(len(f), i)); off += len(v)
    with tempfile.TemporaryDirectory() as t:
        src, dst = Path(t) / "in.npz", Path(t) / "out.npz"
        np.savez(src, v=np.concatenate(vs), f=np.concatenate(fs), l=np.concatenate(ls), target=target)
        r = subprocess.run([blender(), "-b", "--factory-startup", "-P", str(Path(__file__).with_name("unwrap_blender.py")), "--", str(src), str(dst)], capture_output=True, text=True)
        if not dst.exists(): raise SystemExit("Blender failed:\n" + r.stdout[-2000:] + r.stderr[-2000:])
        with np.load(dst) as z: return z["v"], z["f"], z["uv"], z["l"]

def texels(v, n, f, uv, vl):
    """The point, direction and layer behind every pixel of the texture."""
    P = np.zeros((SIZE, SIZE, 3), "f4"); N = np.zeros_like(P); L = np.full((SIZE, SIZE), -1)
    q = uv * A([SIZE, -SIZE]) + A([0, SIZE]) - .5
    for t in f:
        a, b, c = q[t]; lo = np.maximum(np.floor(np.minimum(np.minimum(a, b), c)).astype(int) - 1, 0); hi = np.minimum(np.ceil(np.maximum(np.maximum(a, b), c)).astype(int) + 2, SIZE)
        det = (b[0] - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (b[1] - a[1])
        if abs(det) < 1e-9 or (hi <= lo).any(): continue
        x, y = np.meshgrid(np.arange(lo[0], hi[0]), np.arange(lo[1], hi[1]))
        wb = ((x - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (y - a[1])) / det; wc = ((b[0] - a[0]) * (y - a[1]) - (x - a[0]) * (b[1] - a[1])) / det; wa = 1 - wb - wc
        m = (wa > -.02) & (wb > -.02) & (wc > -.02); X, Y = x[m], y[m]; w = np.stack([wa[m], wb[m], wc[m]], -1)
        P[Y, X] = w @ v[t]; N[Y, X] = w @ n[t]; L[Y, X] = vl[t[0]]
    return P, N, L

def shadow(layers, p, n):
    """How open each point is to the light around it: 1 in the open, darker in folds and under the chin."""
    dark = np.zeros(len(p))
    for d, w in ((.018, .30), (.045, .34), (.10, .26), (.19, .16)):
        near = np.min([field(l, p + n * d)[0] for l in layers], 0); dark += w * np.clip((d - near) / d, 0, 1.2)
    return 1 - .44 * np.clip(dark, 0, 1)

def paint(layers, v, n, f, uv, vl):
    P, N, L = texels(v, n, f, uv, vl); out = np.full((SIZE, SIZE, 3), .5)
    for i, l in enumerate(layers):
        m = L == i
        if not m.any(): continue
        p, q = P[m].astype(float), N[m].astype(float); q /= np.linalg.norm(q, axis=1, keepdims=True) + 1e-9
        p = p - field(l, p)[0][:, None] * q; brush = Paint(p, l["base"]); brush.n = q; l["paint"](brush); c = np.clip(brush.c, 0, 1)
        fur = l["fur"] * getattr(brush, "fur", 1)
        if l["fur"]: c = c * (1 + (np.asarray(fur) * .15 * strands(p, q))[:, None])
        else: c = c * (1 + .012 * (noise(p * 90, 8) - .5))[:, None]
        ao = 1 - l["ao"] * (1 - shadow(layers, p, q)[:, None])
        c = c * (ao ** A([.82, 1.0, .95])) * (1.0 + .05 * q[:, 1:2])  # shadows stay a little warm
        grey = c.mean(1, keepdims=True); out[m] = np.clip((grey + (c - grey) * 1.1) * 1.03, 0, 1)  # clean, toy-bright colours
    near = distance_transform_edt(L < 0, return_distances=False, return_indices=True); return out[near[0], near[1]]

# ---------------------------------------------------------------- arms out

# Characters are drawn with their arms hanging, but the mesh is made with the arms held out, so arm and body are never joined
# along the side. The poses lower them again.
OUT = 46
def qmul(a, b):
    (ax, ay, az, aw), (bx, by, bz, bw) = a, b; return A([aw * bx + ax * bw + ay * bz - az * by, aw * by - ax * bz + ay * bw + az * bx, aw * bz + ax * by - ay * bx + az * bw, aw * bw - ax * bx - ay * by - az * bz])
def arms_out(c):
    if "armL" not in c["bones"] or any(l.get("stiff") for l in c["layers"]): c["arms"] = False; return
    c["arms"] = True; bones = dict(c["bones"]); c["bones"] = bones; at = {s: A(bones["arm" + s][1]) for s in "LR"}; turn = {s: matrix(quat(0, 0, OUT * x)) for s, x in (("L", 1), ("R", -1))}
    def turned(f, s): return lambda p: f((p - at[s]) @ turn[s] + at[s])
    side = lambda b: b[-1] if b[:-1] in ("arm", "hand") else None
    for l in c["layers"]:
        l["shapes"] = [(b, turned(f, side(b)) if side(b) else f) for b, f in l["shapes"]]; real = l["paint"]; has = [i for i, (b, _) in enumerate(l["shapes"]) if side(b)]
        if not has: continue
        def paint(p, l=l, real=real, has=has):
            d = field(l, p.v)[1]; rest = [i for i in range(d.shape[1]) if i not in has]; arm = d[:, has].min(1) < (d[:, rest].min(1) if rest else 9); old = p.v; v = old.copy(); n = p.n.copy()
            for s, x in (("L", 1), ("R", -1)): m = arm & (x * old[:, 0] > 0); v[m] = (old[m] - at[s]) @ turn[s] + at[s]; n[m] = n[m] @ turn[s]
            p.v, p.n = v, n; real(p); p.v = old
        l["paint"] = paint
    for x in c.get("solids", []):
        s = side(x["joint"])
        if s: x["v"] = (x["v"] - at[s]) @ turn[s].T + at[s]; x["n"] = x["n"] @ turn[s].T
    for s in "LR": bones["hand" + s] = (bones["hand" + s][0], tuple(turn[s] @ (A(bones["hand" + s][1]) - at[s]) + at[s]))
def local(c, bone, angles):
    """The rotation of a bone, allowing for arms that were made held out."""
    q = quat(*angles)
    if not c["arms"] or bone[:-1] not in ("arm", "elbow", "hand"): return q
    u = quat(0, 0, -OUT if bone[-1] == "L" else OUT); return qmul(q, u) if bone.startswith("arm") else qmul(qmul(u * A([-1, -1, -1, 1]), q), u)

# ---------------------------------------------------------------- limbs and clothes

LIMBS = ("arm", "hand", "leg", "foot"); CORE = ("hips", "chest", "head") + tuple(b + s for b in LIMBS for s in "LR")
def loose(l): return all(b.startswith(("head", "ear", "tip", "wing")) for b, _ in l["shapes"])  # hair and hats

def weights(layers, i, v, names, pos):
    """How much each bone moves each point. Skin and clothes in the same place get the same answer, so nothing pokes through."""
    far = np.full((len(v), len(names)), 9.0)
    for j, o in enumerate(layers):
        if j != i and (layers[i].get("stiff") or loose(layers[i]) or o.get("stiff") or loose(o)): continue
        d = field(o, v)[1]
        for n, (bone, _) in enumerate(o["shapes"]):
            if j == i or bone in CORE: c = names.index(bone); far[:, c] = np.minimum(far[:, c], d[:, n])
    for b, name in enumerate(names):  # a left limb never pulls the right side
        if name[:-1] in LIMBS: far[(v[:, 0] < -.004) if name[-1] == "L" else (v[:, 0] > .004), b] = 9
    for s in "LR":  # the side of the body must not be dragged along by the arm hanging next to it
        if "arm" + s not in names or layers[i].get("stiff"): continue
        body = [names.index(b) for b in ("hips", "chest", "head", "legL", "legR", "footL", "footR") if b in names]; a, h = names.index("arm" + s), names.index("hand" + s); away = 1.6 * np.maximum(0, np.linalg.norm(v - pos["arm" + s], axis=1) - .05)
        limb = np.minimum(far[:, a], far[:, h]) < far[:, body].min(1); far[~limb, h] = 9; far[~limb, a] += away[~limb]
        for b in body: far[limb, b] = np.where(b == names.index("chest"), far[limb, b] + away[limb], 9)
    w = np.exp(-layers[i].get("stiff", 60) * np.clip(far - far.min(1, keepdims=True), 0, 2)); w[far > 8] = 0; return w / (w.sum(1, keepdims=True) + 1e-12)

def tall(y, extra):
    """Longer legs: everything above the hips moves up, the legs stretch, the feet stay as they are."""
    t = np.clip((np.asarray(y, float) - .045) / .12, 0, 1); return y + extra * t * t * (3 - 2 * t)
def jointed(c): return "legL" in c["bones"] and not any(l.get("stiff") for l in c["layers"])
def add_joints(bones):
    """Puts a knee halfway down each leg and an elbow halfway down each arm."""
    out = {}
    for name, (parent, at) in bones.items():
        for limb, end, mid in (("leg", "foot", "knee"), ("arm", "hand", "elbow")):
            if name[:-1] == end and limb + name[-1] in bones: a = A(bones[limb + name[-1]][1]); m = (a + A(at)) / 2; parent = mid + name[-1]; out[parent] = (limb + name[-1], tuple(m))
        out[name] = (parent, at)
    return out
def bend_weights(w, v, names, pos):
    for limb, end, mid in (("leg", "foot", "knee"), ("arm", "hand", "elbow")):
        for s in "LR":
            if mid + s not in names: continue
            a, b = pos[limb + s], pos[end + s]; t = ((v - a) @ (b - a)) / ((b - a) @ (b - a)); k = np.clip((t - .28) / .44, 0, 1); k = k * k * (3 - 2 * k); i, j = names.index(limb + s), names.index(mid + s); w[:, j] += w[:, i] * k; w[:, i] *= 1 - k
    return w
def bend(ps, names, bones, pos):
    """Bends knees and elbows to suit each pose, then moves the body so the lower foot stands on the floor."""
    out = []
    for p, o in ps:
        q = dict(p)
        for s, x in (("L", 1), ("R", -1)):
            lx = p.get("leg" + s, (0, 0, 0))[0]; knee = 4 + (.85 * -lx if lx < 0 else .55 * lx); q["knee" + s] = (min(knee, 95), 0, 0); f = p.get("foot" + s, (0, 0, 0)); q["foot" + s] = (f[0] * .5 - (.3 * -lx if lx < 0 else .25 * lx) * .6, f[1], f[2])
            ax, _, az = p.get("arm" + s, (0, 0, 0)); q["elbow" + s] = p["elbow" + s] if "elbow" + s in p else (-14 - .45 * max(0, -ax), 0, .2 * max(0, x * az) * x)
        world = {}; low = []
        for n in names:
            parent = bones[n][0]; m = np.eye(4); m[:3, :3] = matrix(quat(*q.get(n, (0, 0, 0)))); m[:3, 3] = pos[n] - (pos[parent] if parent else 0); world[n] = world[parent] @ m if parent else m
            if n in ("footL", "footR"): low += [(world[n] @ np.r_[A([dx, -pos[n][1], dz]), 1])[1] for dx in (-.03, .03) for dz in (-.04, .1)]
        h = q.get("hips", (0, 0, 0)); on = float(np.clip(1 - (max(abs((h[0] + 180) % 360 - 180), abs((h[2] + 180) % 360 - 180)) - 28) / 30, 0, 1))
        out.append((q, (o[0], (max(o[1], 0) - min(low)) * on + o[1] * (1 - on), o[2])))
    return out

# ---------------------------------------------------------------- follow-through

def follow(ps, seconds, loops, reach=1.0):
    """Ears, tails, hair and hands trail a little behind the body, which is what makes a move look alive."""
    ps = [({b: (r[0], r[1], r[2] * reach) if b.startswith("arm") else r for b, r in p.items()}, o) for p, o in ps]  # wide costumes can't lift their arms as far
    body = A([[sum(p.get(b, (0, 0, 0))[i] for b in ("hips", "chest", "head")) for i in (0, 2)] + [sum(p.get(b, (0, 0, 0))[i] for b in ("hips", "chest")) for i in (0, 2)] for p, _ in ps], float); up = A([o[1] for _, o in ps], float)
    n = len(ps) - 1; lag = max(1, int(round(.07 / seconds * n))); at = lambda a, k: a[(k - lag) % n] if loops else a[max(0, k - lag)]; out = []
    for k, (p, o) in enumerate(ps):
        late = np.clip(body[k % n if loops else k] - at(body, k % n if loops else k), -40, 40); drop = np.clip((up[k % n if loops else k] - at(up, k % n if loops else k)) * 220, -26, 26); fade = 1 if loops else np.sin(np.pi * min(1, k / n)) ** .4; q = dict(p)
        for b, g in (("ear", .45), ("tip", .55), ("tail2", .35), ("tail3", .5), ("hand", .25), ("wing", .2)):
            for name in {x for x in list(p) + [b + "L", b + "R", b] if x.startswith(b)}:
                x, y, z = q.get(name, (0, 0, 0)); side = 1 if name.endswith("L") else -1 if name.endswith("R") else 0; w = 0 if b.startswith("tail") else 1
                q[name] = (x - g * late[0] * fade, y, z - g * late[1] * fade - side * w * g * drop * fade)
        out.append((q, o))
    return out

# ---------------------------------------------------------------- file

ONCE = {"Spin", "Backflip", "Jump", "Roll", "Twirl", "Leap", "Boo!", "Fly", "Slip", "Donut", "Drift", "Charge", "Roar", "Swim", "Strike"}

def build(cid, c, target=12500, quality=86, folder=ASSETS):
    global SIZE
    SIZE = c.get("size", 1024)
    arms_out(c); layers = c["layers"]; joints = jointed(c); up = c.get("legs", .06) if "legL" in c["bones"] else 0
    for l in layers:
        if joints and any(b.startswith("leg") for b, _ in l["shapes"]): l["cuts"].append(box((0, .03, 0), (.011, .1, .5), .01))
    if joints: c["bones"] = add_joints(c["bones"])
    names = list(c["bones"]); pos = {k: A(p) for k, (_, p) in c["bones"].items()}
    v, f, uv, vl = unwrap(layers, c.get("target", target)); n = np.zeros_like(v); w = np.zeros((len(v), max(4, len(names))))
    for i, l in enumerate(layers):
        m = vl == i
        if not m.any(): continue
        n[m] = gradient(l, v[m]); w[m] = bend_weights(weights(layers, i, v[m], names, pos), v[m], names, pos)
    order = np.argsort(-w, 1)[:, :4]; ww = np.take_along_axis(w, order, 1); ww /= ww.sum(1, keepdims=True)
    picture = paint(layers, v, n, f, uv, vl); b = io.BytesIO(); Image.fromarray((picture * 255).astype("u1")).save(b, "JPEG", quality=quality, subsampling=0); skin_jpg = b.getvalue()
    flip = A([0, 1.0]) + uv * A([1, -1]); white = np.ones_like(v); parts = []
    for gloss in (False, True):
        use = A([layers[i]["gloss"] for i in vl[f[:, 0]]]) == gloss
        if not use.any(): continue
        keep, inv = np.unique(f[use], return_inverse=True)
        parts.append((dict(v=v[keep], n=n[keep], f=inv.reshape(-1, 3), j=order[keep], w=ww[keep], colour=white[keep], uv=flip[keep]), 3 if gloss else 0))
    hard = c.get("solids", [])
    for gloss in (False, True):
        some = [s for s in hard if s["gloss"] == gloss]
        if some:
            m = rigid(some, names); m["colour"] = m["colour"] * shadow(layers, m["v"] + m["n"] * .004, m["n"])[:, None] ** .8; parts.append((m, 2 if gloss else 4))
    if c.get("eyes"): parts.append((rigid(c["eyes"], names), 1))
    if up:  # after painting, so the paint stays where it was drawn
        for m, _ in parts: slope = (tall(m["v"][:, 1] + 1e-4, up) - tall(m["v"][:, 1] - 1e-4, up)) / 2e-4; m["v"] = np.c_[m["v"][:, 0], tall(m["v"][:, 1], up), m["v"][:, 2]]; m["n"] = m["n"] / np.c_[np.ones(len(slope)), slope, np.ones(len(slope))]; m["n"] /= np.linalg.norm(m["n"], axis=1, keepdims=True) + 1e-9
        pos = {k: A([p[0], float(tall(p[1], up)), p[2]]) for k, p in pos.items()}
    g = File(); prims = []
    for m, material in parts:
        wb = np.round(m["w"] * 255); wb[:, 0] += 255 - wb.sum(1)
        at = {"POSITION": g.add(m["v"], "VEC3", target=34962, bounds=True), "NORMAL": g.add(m["n"], "VEC3", target=34962), "JOINTS_0": g.add(m["j"], "VEC4", 5121, 34962), "WEIGHTS_0": g.add(wb, "VEC4", 5121, 34962, normalized=True)}
        if material in (0, 1, 3): at["TEXCOORD_0"] = g.add(m["uv"], "VEC2", target=34962)
        else: at["COLOR_0"] = g.add(np.c_[np.round(np.clip(m["colour"], 0, 1) ** 2.2 * 255), np.full(len(m["v"]), 255)], "VEC4", 5121, 34962, normalized=True)
        prims.append({"attributes": at, "indices": g.add(m["f"].ravel(), "SCALAR", 5123 if len(m["v"]) < 65536 else 5125, 34963), "material": material})
    nodes = []
    for name, (parent, _) in c["bones"].items():
        kids = [names.index(k) for k, (p, _) in c["bones"].items() if p == name]
        nodes.append({"name": name, "translation": [round(float(x), 5) for x in pos[name] - (pos[parent] if parent else 0)]} | ({"children": kids} if kids else {}))
    inv = np.tile(np.eye(4), (len(names), 1, 1))
    for i, b_ in enumerate(names): inv[i, 3, :3] = -pos[b_]
    skin = {"joints": list(range(len(names))), "skeleton": 0, "inverseBindMatrices": g.add(inv.reshape(-1, 16), "MAT4")}
    nodes.append({"name": c["name"], "mesh": 0, "skin": 0}); anims = []; c["baked"] = {}; clips = c["all_clips"] if "all_clips" in c else STANDARD | BETTER | c["clips"]
    for name, (secs, keys, fn) in clips.items():
        ps = poses(fn, keys, name not in ONCE); ps = ps if "all_clips" in c else follow(ps, secs, name not in ONCE, c.get("reach", 1.0)); ps = bend(ps, names, c["bones"], pos) if joints else ps; c["baked"][name] = ps; time = g.add(np.linspace(0, secs, keys + 1), "SCALAR", bounds=True); ch, sm = [], []
        for bone in sorted({b_ for p, _ in ps for b_ in p if b_ in names} | ({"armL", "armR"} if c["arms"] else set()), key=names.index):
            q = A([local(c, bone, p.get(bone, (0, 0, 0))) for p, _ in ps])
            for k in range(1, len(q)):
                if q[k] @ q[k - 1] < 0: q[k] *= -1
            sm.append({"input": time, "output": g.add(q, "VEC4"), "interpolation": "LINEAR"}); ch.append({"sampler": len(sm) - 1, "target": {"node": names.index(bone), "path": "rotation"}})
        root = names[0]; sm.append({"input": time, "output": g.add(A([pos[root] + A(o) for _, o in ps]), "VEC3"), "interpolation": "LINEAR"}); ch.append({"sampler": len(sm) - 1, "target": {"node": 0, "path": "translation"}})
        anims.append({"name": name, "channels": ch, "samplers": sm})
    images = [g.view(skin_jpg), g.view(c["iris"] if c.get("iris") else eye("#333333"))]
    while len(g.bin) % 4: g.bin.append(0)
    mat = lambda n, rough, **k: {"name": n, "pbrMetallicRoughness": {"roughnessFactor": rough, "metallicFactor": 0, **k}}
    doc = {"asset": {"version": "2.0", "generator": "WobbleCam tools/studio.py"}, "scene": 0, "scenes": [{"nodes": [0, len(nodes) - 1]}], "nodes": nodes, "skins": [skin], "meshes": [{"name": c["name"], "primitives": prims}], "animations": anims,
           "images": [{"bufferView": images[0], "mimeType": "image/jpeg"}, {"bufferView": images[1], "mimeType": "image/png"}], "textures": [{"source": 0}, {"source": 1}],
           "materials": [mat("Painted", .9, baseColorTexture={"index": 0}), mat("Eyes", .15, baseColorTexture={"index": 1}), mat("Shiny", .3), mat("Lacquer", .2, baseColorTexture={"index": 0}), mat("Plain", .9)],
           "accessors": g.acc, "bufferViews": g.views, "buffers": [{"byteLength": len(g.bin)}]}
    js = json.dumps(doc, separators=(",", ":")).encode(); js += b" " * (-len(js) % 4); out = Path(folder) / cid; out.mkdir(parents=True, exist_ok=True)
    (out / "model.glb").write_bytes(struct.pack("<4sIIII", b"glTF", 2, 28 + len(js) + len(g.bin), len(js), 0x4E4F534A) + js + struct.pack("<II", len(g.bin), 0x004E4942) + g.bin)
    rest = [] if "all_clips" in c else ["Dance", "Wave", "Jump", "Spin"]
    moves = [{"label": l, "clip": l} for l in [m for m, _ in c["moves"]] + [l for l in rest if l not in dict(c["moves"])]]
    info = {"id": cid, "name": c["name"], "color": c["color"], "categories": c["categories"], "hot": c["hot"], "order": c["order"], "model": "model.glb", "height": c.get("height", 1.0), "yaw": 0, "idle": "Idle", "walk": "Walk", "run": "Run", "moves": moves}
    (out / "character.json").write_text(json.dumps(info, indent=2) + "\n", encoding="utf-8", newline="\n")
    print(f"{cid:9} {(out / 'model.glb').stat().st_size // 1024:5} KB {sum(len(m['v']) for m, _ in parts):6} points {len(anims)} clips", flush=True)
    return dict(c=c, names=names, pos=pos, parts=parts, clips=clips, skin=picture, eye=np.asarray(Image.open(io.BytesIO(c["iris"] if c.get("iris") else eye("#333333"))).convert("RGB")) / 255)

# ---------------------------------------------------------------- preview, lit like the app's shader

def picture(b, pose, turn=20, size=340, zoom=1.0, at=0.0):
    c, names, pos = b["c"], b["names"], b["pos"]; angles, move = pose; world = {}
    for n, (parent, _) in c["bones"].items():
        m = np.eye(4); m[:3, :3] = matrix(local(c, n, angles.get(n, (0, 0, 0)))); m[:3, 3] = pos[n] - (pos[parent] if parent else 0) + (A(move) if parent is None else 0); world[n] = world[parent] @ m if parent else m
    M = A([world[n] @ np.block([[np.eye(3), -pos[n][:, None]], [np.zeros((1, 3)), np.ones((1, 1))]]) for n in names]); T = matrix(quat(0, turn, 0)); V = matrix(quat(7, 0, 0))
    s = size * 2; k = s / 1.5 * zoom; img = np.tile(rgb(c["color"]) * 1.0, (s, s, 1)); Z = np.full((s, s), -9.0)
    for m, material in b["parts"]:
        S4 = np.einsum("vk,vkij->vij", m["w"], M[m["j"].astype(int)]); v = np.einsum("vij,vj->vi", S4, np.c_[m["v"], np.ones(len(m["v"]))])[:, :3] @ T.T; n = np.einsum("vij,vj->vi", S4[:, :3, :3], m["n"]) @ T.T; e = v @ V.T
        scr = np.c_[s / 2 + e[:, 0] * k, s * .93 - (e[:, 1] - at) * k, e[:, 2]]; tex = b["eye"] if material == 1 else b["skin"]; gloss = {1: .85, 2: .7, 3: .8}.get(material, .1)
        for t in m["f"]:
            a, q, d = scr[t]; det = (q[0] - a[0]) * (d[1] - a[1]) - (d[0] - a[0]) * (q[1] - a[1])
            if det >= -1e-9: continue
            x0, x1 = int(max(min(a[0], q[0], d[0]), 0)), int(min(max(a[0], q[0], d[0]) + 2, s)); y0, y1 = int(max(min(a[1], q[1], d[1]), 0)), int(min(max(a[1], q[1], d[1]) + 2, s))
            if x1 <= x0 or y1 <= y0: continue
            x, y = np.meshgrid(np.arange(x0, x1), np.arange(y0, y1)); wb = ((x - a[0]) * (d[1] - a[1]) - (d[0] - a[0]) * (y - a[1])) / det; wc = ((q[0] - a[0]) * (y - a[1]) - (x - a[0]) * (q[1] - a[1])) / det; wa = 1 - wb - wc
            z = wa * a[2] + wb * q[2] + wc * d[2]; ok = (wa >= -.001) & (wb >= -.001) & (wc >= -.001) & (z > Z[y0:y1, x0:x1])
            if not ok.any(): continue
            w = np.stack([wa[ok], wb[ok], wc[ok]], -1); X, Y = x[ok], y[ok]; Z[Y, X] = z[ok]; nn = w @ n[t]; nn /= np.linalg.norm(nn, axis=1, keepdims=True) + 1e-9
            if material in (0, 1, 3): u = w @ m["uv"][t]; h = len(tex); col = tex[np.clip(u[:, 1] * h, 0, h - 1).astype(int), np.clip(u[:, 0] * h, 0, h - 1).astype(int)]
            else: col = w @ m["colour"][t]
            l = A([.45, .85, .5]) / 1.085; ey = V.T @ A([0, 0, 1]); wrap = np.clip(nn @ l * .6 + .4, 0, 1)[:, None]; up = (nn[:, 1:2] * .5 + .5); amb = A([.42, .38, .46]) * (1 - up) + A([.62, .66, .72]) * up
            hv = l + ey; hv /= np.linalg.norm(hv); rim = (1 - np.clip(nn @ ey, 0, 1)) ** 3 * .18
            img[Y, X] = col * (amb + wrap * .62 + rim[:, None]) + (np.clip(nn @ hv, 0, 1) ** 42 * gloss)[:, None]
    return Image.fromarray((np.clip(img, 0, 1) * 255).astype("u1")).resize((size, size), Image.LANCZOS)

def main(characters, shelves):
    args = sys.argv[1:]; sheet = None
    if "--preview" in args: i = args.index("--preview"); sheet = args[i + 1]; del args[i:i + 2]
    rows = []
    for cid in args or characters:
        order = list(characters).index(cid); b = build(cid, characters[cid]() | dict(categories=shelves[cid].split(), hot=order < 14, order=order))
        if sheet:
            at = lambda n, t: b["c"]["baked"][n][int(t * (len(b["c"]["baked"][n]) - 1))]; own = b["c"]["moves"][0][0]; last = b["c"]["moves"][-1][0] if "all_clips" in b["c"] else "Dance"
            rows.append([picture(b, at("Idle", 0), 18), picture(b, at("Idle", 0), 0, zoom=1.9, at=b["c"].get("face", .45)), picture(b, at("Idle", 0), 155), picture(b, at("Walk", .25), 60), picture(b, at("Run", .25), 60), picture(b, at(own, .3), 15), picture(b, at(own, .6), -20), picture(b, at(last, .55), 10)])
    if sheet:
        w = rows[0][0].width; out = Image.new("RGB", (w * len(rows[0]), w * len(rows)))
        for y, r in enumerate(rows):
            for x, im in enumerate(r): out.paste(im, (x * w, y * w))
        out.save(sheet)

if __name__ == "__main__":
    from cast import CAST
    from cast2 import CAST2, SHELVES
    main(CAST | CAST2, SHELVES)
