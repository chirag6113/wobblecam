"""Builds WobbleCam's original GLB characters from code: skinned, animated, with their character.json.

    python tools/make_characters.py [--preview sheet.png] [id ...]     (needs numpy, scikit-image and Pillow)

A character is a smooth blend of simple shapes, each tied to one bone, so the skin weights come from the same blend.
Hard parts (horns, noses, the whole robot) are separate solids that follow one bone.
To add one, write a function like the ones under "Characters" and put it in CHARACTERS.
"""
import io, json, struct, sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw
from skimage.measure import marching_cubes

ASSETS = Path(__file__).parent.parent / "app/src/main/assets/characters"
A = np.array

# ---------------------------------------------------------------- shapes

def ellipsoid(c, r): return lambda p: (np.linalg.norm((p - A(c)) / A(r), axis=-1) - 1) * min(r)
def capsule(a, b, ra, rb):
    a, b = A(a), A(b); ab = b - a
    def f(p):
        t = np.clip(((p - a) @ ab) / (ab @ ab), 0, 1)
        return np.linalg.norm(p - a - t[..., None] * ab, axis=-1) - (ra + (rb - ra) * t)
    return f
def both(bone, make):
    """The same shape on the left (+X) and right (-X)."""
    return [(bone + "L", make(1)), (bone + "R", make(-1))]
def rgb(h): return A([int(h[i:i + 2], 16) / 255 for i in (1, 3, 5)])

class Paint:
    def __init__(self, v, base): self.v = v; self.c = np.tile(rgb(base), (len(v), 1))
    def blend(self, mask, colour, soft=.012): m = np.clip(mask / soft, 0, 1)[:, None]; self.c = self.c * (1 - m) + rgb(colour) * m
    def spot(self, at, r, colour, squash=(1, 1, 1), soft=.012, where=None):
        m = r - np.linalg.norm((self.v - A(at)) * A(squash), axis=1)
        self.blend(m if where is None else np.where(where(*self.v.T), m, -1), colour, soft)
    def where(self, f, colour, soft=.012): self.blend(f(*self.v.T), colour, soft)

def solid(joint, at, r, colour, e=1.0, rot=(0, 0, 0), gloss=False, taper=0, nu=24, nv=16):
    """A ball (e=1) up to a soft box (e=.3). taper narrows the top, which makes horns and cones."""
    pw = lambda x, k: np.sign(x) * np.abs(x) ** k
    a, b = np.meshgrid(np.linspace(0, 2 * np.pi, nu + 1), np.linspace(np.pi / 2, -np.pi / 2, nv + 1)); a, b = a.ravel(), b.ravel(); cb = np.clip(np.cos(b), 0, 1)
    v = np.c_[pw(cb, e) * pw(np.sin(a), e), pw(np.sin(b), e), pw(cb, e) * pw(np.cos(a), e)]
    n = np.c_[pw(cb, 2 - e) * pw(np.sin(a), 2 - e), pw(np.sin(b), 2 - e), pw(cb, 2 - e) * pw(np.cos(a), 2 - e)] / A(r)
    if taper: k = 1 - taper * (v[:, 1] * .5 + .5); v[:, 0] *= k; v[:, 2] *= k; n[:, 1] += taper * .5 / r[1]
    n /= np.linalg.norm(n, axis=1, keepdims=True) + 1e-9
    R = matrix(quat(*rot)); row = nu + 1
    f = A([q for j in range(nv) for i in range(nu) for q in ((j * row + i, (j + 1) * row + i, j * row + i + 1), (j * row + i + 1, (j + 1) * row + i, (j + 1) * row + i + 1))])
    uv = np.c_[.5 + v[:, 0] * .5, .5 - v[:, 1] * .5]
    return dict(joint=joint, v=(v * A(r)) @ R.T + A(at), n=n @ R.T, f=f, uv=uv, colour=rgb(colour), gloss=gloss)
def pair(joint, at, r, colour, rot=(0, 0, 0), **k):
    return [solid(joint + s, (x * at[0], *at[1:]), r, colour, rot=(rot[0], x * rot[1], x * rot[2]), **k) for s, x in (("L", 1), ("R", -1))]

# ---------------------------------------------------------------- rotation

def quat(x=0, y=0, z=0):
    x, y, z = np.radians([x, y, z]) / 2; cx, sx, cy, sy, cz, sz = np.cos(x), np.sin(x), np.cos(y), np.sin(y), np.cos(z), np.sin(z)
    return A([sx * cy * cz - cx * sy * sz, cx * sy * cz + sx * cy * sz, cx * cy * sz - sx * sy * cz, cx * cy * cz + sx * sy * sz])
def matrix(q):
    x, y, z, w = q
    return A([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)], [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)], [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])

# ---------------------------------------------------------------- skeleton and moves

def skeleton(shoulder=.15, ear=(.13, .86), extra=None):
    """name: (parent, rest position). Y is up, characters face +Z, their left is +X."""
    b = {"hips": (None, (0, .26, 0)), "chest": ("hips", (0, .40, 0)), "head": ("chest", (0, .55, .01))}
    for s, x in (("L", 1), ("R", -1)):
        b |= {"ear" + s: ("head", (x * ear[0], ear[1], 0)), "arm" + s: ("chest", (x * shoulder, .47, 0)), "hand" + s: ("arm" + s, (x * (shoulder + .1), .36, .02)),
              "leg" + s: ("hips", (x * .09, .21, 0)), "foot" + s: ("leg" + s, (x * .095, .07, 0))}
    b |= {"tail1": ("hips", (0, .22, -.16)), "tail2": ("tail1", (0, .28, -.28)), "tail3": ("tail2", (0, .42, -.33))}
    return b | (extra or {})

S = lambda t, n=1, p=0: np.sin(2 * np.pi * (n * t + p))
ramp = lambda t, a, b: np.clip((t - a) / (b - a), 0, 1)
def life(t, n=1):
    return {"tail1": (0, 22 * S(t, n), 0), "tail2": (0, 20 * S(t, n, -.12), 0), "tail3": (0, 20 * S(t, n, -.24), 0), "wingL": (0, -18 - 14 * S(t, 2 * n), 0), "wingR": (0, 18 + 14 * S(t, 2 * n), 0),
            "tipL": (5 * S(t, n, -.1), 0, 6 * S(t, n)), "tipR": (5 * S(t, n, -.15), 0, -6 * S(t, n))}
def idle(t): return {**life(t), "chest": (2 * S(t), 0, 0), "head": (-2 * S(t), 5 * S(t, 1, .2), 3 * S(t)), "armL": (0, 0, -6 + 3 * S(t)), "armR": (0, 0, 6 - 3 * S(t)), "earL": (0, 0, -4 * max(0, S(t, 3))), "earR": (0, 0, 4 * max(0, S(t, 3, .3)))}, (0, .004 * S(t), 0)
def gait(a, lean, up, arms): return lambda t: ({**life(t), "hips": (lean, 6 * S(t), 3 * S(t)), "head": (-lean, -6 * S(t), 0), "legL": (-a * S(t), 0, 0), "legR": (a * S(t), 0, 0), "footL": (a * .6 * max(0, S(t, 1, .25)), 0, 0), "footR": (a * .6 * max(0, S(t, 1, .75)), 0, 0), "armL": (arms * S(t), 0, -12), "armR": (-arms * S(t), 0, 12), "earL": (-lean, 0, 0), "earR": (-lean, 0, 0)}, (0, up * abs(S(t)), 0))
def dance(t): return {**life(t, 2), "hips": (0, 14 * S(t), 11 * S(t, 2)), "chest": (0, 0, -9 * S(t, 2)), "head": (0, 10 * S(t), -10 * S(t, 2, .05)), "armL": (0, 0, 65 + 40 * S(t, 2)), "armR": (0, 0, -65 + 40 * S(t, 2)), "handL": (0, 0, 25 * S(t, 2)), "handR": (0, 0, 25 * S(t, 2)), "legL": (-22 * max(0, S(t, 2)), 0, 0), "legR": (-22 * max(0, -S(t, 2)), 0, 0)}, (.035 * S(t, 2), .03 * abs(S(t, 2)), 0)
def wave(t): return {**idle(t)[0], "head": (0, 0, -8), "armR": (0, 0, -100 + 12 * S(t, 2)), "handR": (0, 0, 28 * S(t, 4))}, (0, 0, 0)
def jump(t, high=.42, kick=18):
    k = ramp(t, .25, .8); air = 4 * k * (1 - k); c = np.sin(np.pi * ramp(t, 0, .25)) + .7 * np.sin(np.pi * ramp(t, .8, 1))
    return {**life(t), "legL": (-30 * c + kick * air, 0, 0), "legR": (-30 * c + kick * air, 0, 0), "footL": (34 * c + 16 * air, 0, 0), "footR": (34 * c + 16 * air, 0, 0), "chest": (14 * c, 0, 0), "armL": (0, 0, 105 * air - 10 * c), "armR": (0, 0, -105 * air + 10 * c), "earL": (30 * (S(k) if 0 < k < 1 else 0), 0, 0), "earR": (30 * (S(k) if 0 < k < 1 else 0), 0, 0)}, (0, high * air - .045 * c, 0)
def spin(t): return {**life(t, 2), "hips": (0, 360 * t, 0), "armL": (0, 0, 46), "armR": (0, 0, -46), "legR": (-24, 0, 0), "head": (0, 0, 6 * S(t, 2))}, (0, .03 * abs(S(t)), 0)
def flip(t, way=-1):
    k = ramp(t, .25, .75); air = 4 * k * (1 - k); e = k * k * (3 - 2 * k)
    return {**life(t), "hips": (way * 360 * e, 0, 0), "legL": (-60 * air, 0, 0), "legR": (-60 * air, 0, 0), "armL": (0, 0, 70 * air), "armR": (0, 0, -70 * air), "head": (14 * air, 0, 0)}, (0, .6 * air - .035 * np.sin(np.pi * ramp(t, 0, .25)), 0)
def fly(t):
    u = np.sin(np.pi * t) ** .5 if 0 < t < 1 else 0
    return {**life(t), "wingL": (0, -18 - 14 * S(t, 2) - u * 34 * S(t, 12), 0), "wingR": (0, 18 + 14 * S(t, 2) + u * 34 * S(t, 12), 0), "hips": (24 * u, 0, 8 * u * S(t, 2)), "head": (-22 * u, 0, 0), "armL": (0, 0, 62 * u), "armR": (0, 0, -62 * u), "legL": (26 * u, 0, 0), "legR": (26 * u, 0, 0)}, (.08 * u * S(t, 1), .5 * u + .02 * u * S(t, 4), 0)
def robot(t):
    # Holds eight poses and snaps between them.
    k = t * 8; i = int(k) % 8; j = (i + 1) % 8; m = ramp(k % 1, .55, .95); m = m * m * (3 - 2 * m)
    key = [(0, 90, -90, 0, 0), (25, 90, -20, -30, 0), (25, 20, -20, 30, 8), (0, 130, -20, 0, 8), (-25, 130, -90, 30, 0), (-25, 20, -90, -30, 0), (0, 20, -130, 0, -8), (0, 60, -130, 20, -8)]
    b, l, r, h, w = A(key[i]) * (1 - m) + A(key[j]) * m
    return {"hips": (0, 0, w), "chest": (0, b, 0), "head": (0, h, 0), "armL": (0, 0, l), "armR": (0, 0, r), "handL": (0, 0, 60 * np.cos(np.pi * i) * (1 - 2 * m)), "handR": (0, 0, 60 * np.cos(np.pi * i) * (1 - 2 * m))}, (0, -.012 * np.sin(np.pi * m), 0)
def hop(t):
    h = t * 3 % 1; air = 4 * h * (1 - h)
    return {**life(t), "legL": (26 * air - 12, 0, 0), "legR": (26 * air - 12, 0, 0), "footL": (12 - 8 * air, 0, 0), "footR": (12 - 8 * air, 0, 0), "armL": (-50, 0, 26), "armR": (-50, 0, -26), "handL": (-30, 0, 0), "handR": (-30, 0, 0), "earL": (26 * S(h), 0, 0), "earR": (26 * S(h), 0, 0), "head": (6 * S(h), 14 * S(t), 0)}, (0, .2 * air, 0)
def scare(t):
    u = ramp(t, .25, .4) * (1 - ramp(t, .75, 1)); c = ramp(t, 0, .2) * (1 - ramp(t, .22, .34))
    return {**life(t), "hips": (22 * c - 12 * u, 0, 5 * u * S(t, 9)), "head": (18 * c - 12 * u, 0, 0), "armL": (-30 * c, 0, -20 * c + 112 * u + 8 * u * S(t, 9)), "armR": (-30 * c, 0, 20 * c - 112 * u - 8 * u * S(t, 9))}, (0, .24 * u - .05 * c, .12 * u)
def hover(t): p, _ = idle(t); return p, (0, .035 * (1 - np.cos(2 * np.pi * t)), 0)
def glide(lean, sway): return lambda t: ({**life(t), "hips": (lean, 0, sway * S(t)), "head": (-lean * .7, 0, -sway * S(t)), "armL": (lean * 1.6, 0, 20 + 8 * S(t)), "armR": (lean * 1.6, 0, -20 - 8 * S(t))}, (.02 * S(t), .05 + .02 * S(t, 2), 0))

STANDARD = {"Idle": (2.4, 32, idle), "Walk": (.8, 20, gait(30, 3, .015, 26)), "Run": (.48, 20, gait(48, 16, .045, 50)), "Dance": (1.4, 36, dance), "Wave": (1.6, 36, wave), "Jump": (1.05, 32, jump), "Spin": (.9, 28, spin)}

# ---------------------------------------------------------------- characters

def torso(hips=(.185, .16, .165), chest=(.15, .15, .135), arm=.05, hand=.056, leg=.075, shoulder=.15):
    sx = shoulder - .03; hx = shoulder + .1
    return [("hips", ellipsoid((0, .25, 0), hips)), ("chest", ellipsoid((0, .40, 0), chest))] + \
        both("arm", lambda s: capsule((s * sx, .46, 0), (s * hx, .36, .02), arm, arm * .92)) + both("hand", lambda s: ellipsoid((s * (hx + .03), .33, .025), (hand,) * 3)) + \
        both("leg", lambda s: capsule((s * .09, .2, 0), (s * .095, .07, 0), leg, leg * .78)) + both("foot", lambda s: ellipsoid((s * .098, .048, .035), (.068, .048, .098)))
def tail_shapes(r=.042): return [("tail1", capsule((0, .2, -.13), (0, .28, -.28), r * 1.05, r)), ("tail2", capsule((0, .28, -.28), (0, .42, -.33), r, r * .95)), ("tail3", capsule((0, .42, -.33), (0, .53, -.27), r * .95, r * .9))]
def eyes(x=.098, y=.735, z=.168, r=.056, iris="#4AA878", squash=(1, 1.15, .62)): return dict(x=x, y=y, z=z, r=r, iris=iris, squash=squash)

def mochi():
    def paint(p):
        p.spot((.17, .84, -.02), .17, "#F59E47", (1, 1, .7)); p.spot((-.18, .86, -.04), .16, "#5C3D38", (1, 1, .7)); p.spot((-.1, .33, -.14), .13, "#F59E47"); p.spot((.15, .25, -.07), .1, "#5C3D38")
        p.where(lambda x, y, z: np.where(z < -.24, y - .36, -1), "#F59E47"); p.spot((0, .672, .236), .026, "#FF9EA8", (.9, 1.35, 1), .004)
        for s in (1, -1): p.spot((s * .152, .885, .05), .034, "#FF9EA8", (1.1, .62, .4), .006, lambda x, y, z: z > .012)
        p.spot((.28, .31, .025), .06, "#F59E47")
    return dict(name="Mochi", color="#7FD8C4", hot=True, base="#FFF2DB", paint=paint, eyes=eyes(), bones=skeleton(),
                shapes=torso() + [("head", ellipsoid((0, .715, .015), (.245, .2, .205))), ("head", ellipsoid((0, .655, .17), (.1, .06, .06)))] + both("ear", lambda s: capsule((s * .135, .83, 0), (s * .175, .965, 0), .075, .018)) + tail_shapes(),
                clips={"Backflip": (1.3, 40, flip)}, moves=[("Backflip", "flip")])

def bao():
    def paint(p):
        dark = "#2A2833"
        p.where(lambda x, y, z: np.minimum(.04 - np.abs(y - .45 + np.abs(x) * .1), .5) + .02, dark); p.where(lambda x, y, z: np.where(y < .6, np.abs(x) - .165, -1), dark); p.where(lambda x, y, z: .15 - y, dark)
        for s in (1, -1): p.spot((s * .175, .925, 0), .1, dark); p.spot((s * .108, .715, .18), .078, dark, (1.15, .85, .5), .008)
        p.spot((0, .665, .25), .032, dark, (.8, 1.3, 1), .004); p.spot((0, .25, .16), .09, "#FFFFFF")
    return dict(name="Bao", color="#FFB3C7", hot=False, base="#FBF8F2", paint=paint, eyes=eyes(.104, .728, .186, .04, "#5A3B2A", (1, 1.1, .6)), bones=skeleton(.17, (.17, .88)),
                shapes=torso((.215, .185, .19), (.175, .15, .155), .062, .066, .085, .17) + [("head", ellipsoid((0, .715, .01), (.255, .205, .21))), ("head", ellipsoid((0, .65, .17), (.1, .07, .075))), ("tail1", ellipsoid((0, .24, -.2), (.045, .045, .045)))] + both("ear", lambda s: ellipsoid((s * .175, .9, 0), (.072, .072, .045))),
                clips={"Roll": (1.3, 40, lambda t: flip(t, 1))}, moves=[("Roll", "flip")])

def pippa():
    extra = {"tipL": ("earL", (.085, 1.02, -.01)), "tipR": ("earR", (-.085, 1.02, -.01))}
    def paint(p):
        for s in (1, -1): p.spot((s * .078, 1.01, .05), .036, "#FF8FB0", (1, .24, .5), .008, lambda x, y, z: (z > .008) & (y > .88)); p.spot((s * .17, .66, .16), .035, "#FF9CB8", soft=.02)
        p.spot((0, .27, .16), .115, "#FFF6FA", (1, .8, .7)); p.spot((0, .665, .235), .022, "#F0597F", (.85, 1.25, 1), .004); p.spot((0, .26, -.2), .075, "#FFFFFF")
    return dict(name="Pippa", color="#C9B6FF", hot=False, base="#FFC9DA", paint=paint, eyes=eyes(.1, .73, .165, .055, "#7A4FD0"), bones=skeleton(.14, (.075, .87), extra),
                shapes=torso((.17, .16, .155), (.135, .14, .125), .045, .052, .075, .14) + [("head", ellipsoid((0, .71, .01), (.225, .19, .195))), ("head", ellipsoid((0, .655, .16), (.085, .055, .06))), ("tail1", ellipsoid((0, .26, -.2), (.065, .065, .065)))]
                + both("ear", lambda s: capsule((s * .075, .86, 0), (s * .085, 1.02, -.01), .04, .05)) + both("tip", lambda s: capsule((s * .085, 1.02, -.01), (s * .098, 1.2, -.02), .05, .03)),
                clips={"Hop": (1.5, 48, hop)}, moves=[("Hop", "jump")])

def ember():
    extra = {"wingL": ("chest", (.07, .46, -.12)), "wingR": ("chest", (-.07, .46, -.12))}
    def paint(p):
        p.spot((0, .3, .17), .17, "#FFE3A3", (1.35, .8, .7)); p.where(lambda x, y, z: np.where((z < -.27) & (y > .46), y - .46, -1), "#FF9A3C")
        for s in (1, -1): p.spot((s * .035, .69, .262), .009, "#8E2340", soft=.003); p.spot((s * .18, .66, .14), .035, "#FF8A78", soft=.02)
    wing = [solid("wing" + s, (x * .235, .56, -.175), (.2, .15, .016), "#FFB347", rot=(0, x * 22, x * 24), taper=.35) for s, x in (("L", 1), ("R", -1))]
    spikes = [solid(j, at, (.026, .05, .034), "#FFB347", rot=(r, 0, 0), taper=.9) for j, at, r in (("head", (0, .925, -.04), -14), ("head", (0, .86, -.15), -48), ("chest", (0, .45, -.155), -80), ("hips", (0, .31, -.19), -70))]
    return dict(name="Ember", color="#FFD98A", hot=True, base="#F0566A", paint=paint, eyes=eyes(.1, .745, .165, .057, "#F2A23A"), bones=skeleton(.14, (.11, .88), extra), solids=wing + spikes + pair("ear", (.115, .935, -.01), (.03, .075, .03), "#FFF0CF", rot=(-10, 0, -14), taper=.85),
                shapes=torso((.18, .165, .165), (.14, .145, .13), .046, .052, .078, .14) + [("head", ellipsoid((0, .72, 0), (.22, .185, .195))), ("head", ellipsoid((0, .665, .165), (.125, .075, .1)))] + tail_shapes(.052),
                clips={"Fly": (2.6, 110, fly)}, moves=[("Fly", "fly")])

def gizmo():
    body, dark, glow, steel = "#4FA3E0", "#24304F", "#FFD34D", "#DCE6F2"
    s = [solid("hips", (0, .235, 0), (.125, .06, .1), dark, .4), solid("chest", (0, .395, 0), (.175, .125, .135), body, .3, gloss=True), solid("chest", (0, .4, .128), (.085, .06, .018), dark, .3), solid("chest", (-.035, .4, .145), (.016,) * 3, "#FF6B5E", gloss=True), solid("chest", (.005, .4, .145), (.016,) * 3, glow, gloss=True), solid("chest", (.045, .4, .145), (.016,) * 3, "#7BE08A", gloss=True),
         solid("head", (0, .545, 0), (.06, .04, .06), dark), solid("head", (0, .71, 0), (.22, .145, .165), steel, .3, gloss=True), solid("head", (0, .715, .15), (.18, .1, .025), dark, .3, gloss=True), solid("head", (0, .652, .172), (.05, .009, .01), glow, .5),
         solid("head", (0, .885, 0), (.012, .05, .012), dark), solid("head", (0, .955, 0), (.034,) * 3, "#FF6B5E", gloss=True)]
    s += pair("ear", (.235, .71, 0), (.03, .05, .05), body, e=.5, gloss=True)
    s += pair("arm", (.185, .46, 0), (.045,) * 3, dark) + pair("arm", (.225, .405, .01), (.032, .062, .032), steel, rot=(0, 0, 38), e=.6, gloss=True) + pair("hand", (.262, .345, .02), (.05, .05, .05), body, e=.5, gloss=True) + pair("hand", (.285, .298, .02), (.022, .026, .034), dark, e=.6)
    s += pair("leg", (.09, .145, 0), (.04, .065, .04), steel, e=.6, gloss=True) + pair("foot", (.095, .042, .025), (.07, .042, .1), body, e=.4, gloss=True)
    return dict(name="Gizmo", color="#FFE27A", hot=True, base=steel, paint=None, shapes=[], solids=s, eyes=eyes(.08, .725, .168, .05, "#35D6E8", (1, 1, .32)), bones=skeleton(.185, (.235, .71)),
                clips={"Robot": (4.0, 160, robot)}, moves=[("Robot", "wave")])

def boo():
    def paint(p):
        for s in (1, -1): p.spot((s * .15, .6, .16), .04, "#FFB0CB", soft=.02)
        p.spot((0, .575, .2), .036, "#3A2F55", (1, .8, .5), .005); p.where(lambda x, y, z: (.2 - y) * .12, "#C9D4FF", .03)
    hem = [("hips", ellipsoid((.135 * np.cos(a), .085, .125 * np.sin(a)), (.062, .085, .06))) for a in np.arange(7) * 2 * np.pi / 7 + .2]
    bones = {k: v for k, v in skeleton(.16).items() if not k.startswith(("leg", "foot", "tail", "ear"))}
    return dict(name="Boo", color="#8E7BFF", hot=False, categories=["PALS", "FESTIVE"], base="#FFFFFF", paint=paint, eyes=eyes(.082, .685, .178, .052, "#3A2F55", (.85, 1.35, .5)), bones=bones,
                shapes=[("hips", ellipsoid((0, .25, 0), (.19, .2, .175))), ("chest", ellipsoid((0, .43, 0), (.185, .17, .17))), ("head", ellipsoid((0, .66, .005), (.205, .2, .19)))] + hem + both("arm", lambda s: capsule((s * .15, .46, .02), (s * .24, .4, .05), .05, .046)) + both("hand", lambda s: ellipsoid((s * .27, .385, .06), (.048,) * 3)),
                clips={"Idle": (2.8, 36, hover), "Walk": (1.4, 28, glide(10, 5)), "Run": (.8, 24, glide(24, 7)), "Boo!": (1.8, 64, scare)}, moves=[("Boo!", "fly")])

def jingle():
    def paint(p):
        p.spot((0, .28, .16), .13, "#F3DDBF", (1.15, .8, .7)); p.spot((0, .645, .2), .105, "#F3DDBF", (.9, 1.15, .7)); p.where(lambda x, y, z: .085 - y, "#4A2E22")
        for s in (1, -1): p.spot((s * .21, .83, .03), .04, "#F3B7A6", (.6, 1.1, .5), .008, lambda x, y, z: z > .008); p.spot((s * .08, .4, -.13), .022, "#F3DDBF"); p.spot((s * .03, .33, -.17), .02, "#F3DDBF")
    horn = []
    for s, x in (("L", 1), ("R", -1)):
        horn += [solid("head", (x * .1, .945, -.02), (.017, .075, .017), "#7A4B2E", rot=(0, 0, -x * 16)), solid("head", (x * .155, .985, -.02), (.014, .05, .014), "#7A4B2E", rot=(0, 0, -x * 62)), solid("head", (x * .105, 1.035, -.02), (.014, .045, .014), "#7A4B2E", rot=(0, 0, x * 12))]
    scarf = [solid("chest", (0, .535, 0), (.145, .038, .135), "#2FA866", .7), solid("chest", (.075, .455, .14), (.036, .08, .016), "#2FA866", .4, rot=(-8, 0, 8)), solid("chest", (.083, .385, .15), (.038, .014, .018), "#FFD34D", .4, rot=(-8, 0, 8))]
    return dict(name="Jingle", color="#E8505B", hot=True, categories=["PALS", "FESTIVE"], base="#A9683F", paint=paint, solids=horn + scarf + [solid("head", (0, .685, .268), (.045, .04, .04), "#FF2F3F", gloss=True)], eyes=eyes(.094, .76, .155, .05, "#6B4428"), bones=skeleton(.14, (.16, .82)),
                shapes=torso((.175, .16, .16), (.14, .145, .13), .045, .05, .07, .14) + [("head", ellipsoid((0, .74, 0), (.195, .175, .18))), ("head", ellipsoid((0, .655, .145), (.12, .085, .11))), ("tail1", ellipsoid((0, .28, -.19), (.035, .05, .035)))] + both("ear", lambda s: capsule((s * .15, .82, 0), (s * .25, .85, .01), .042, .022)),
                clips={"Backflip": (1.3, 40, flip)}, moves=[("Backflip", "flip")])

def twinkle():
    hair = ["#FF7EB6", "#FFB05C", "#FFE066", "#7BE0A0", "#6FC3FF", "#B58CFF"]
    def paint(p):
        p.spot((0, .635, .215), .085, "#FFD3E2", (.9, 1.15, .7)); p.where(lambda x, y, z: .08 - y, "#B58CFF")
        for i, c in enumerate(hair): p.where(lambda x, y, z, i=i: np.where((z < -.2) & (y < .56), .03 - np.abs(y - (.22 + i * .065)), -1), c, .01)
        for s in (1, -1): p.spot((s * .17, .68, .14), .032, "#FF9CC2", soft=.02); p.spot((s * .03, .645, .262), .009, "#C77A9B", soft=.003); p.spot((s * .13, .91, .03), .03, "#FF9CC2", (1, .6, .5), .008, lambda x, y, z: z > .008)
    mane = [solid("head", (.02 * (-1) ** i, .925 - .0 * i if i == 0 else .925 - .052 * i, -.03 - .062 * i + .0055 * i * i), (.06, .055, .06), c) for i, c in enumerate(hair)]
    bones = skeleton(.135, (.12, .87))
    return dict(name="Twinkle", color="#A8E6FF", hot=False, base="#FFFFFF", paint=paint, solids=mane + [solid("head", (0, .985, .1), (.03, .1, .03), "#FFD34D", rot=(24, 0, 0), taper=.9, gloss=True), solid("head", (.05, .905, .1), (.05, .035, .045), "#FF7EB6"), solid("head", (-.045, .91, .095), (.05, .035, .045), "#B58CFF")], eyes=eyes(.1, .755, .15, .054, "#C05BD8"), bones=bones,
                shapes=torso((.17, .16, .16), (.135, .145, .13), .044, .05, .072, .135) + [("head", ellipsoid((0, .735, 0), (.195, .175, .18))), ("head", ellipsoid((0, .65, .14), (.115, .085, .105)))] + both("ear", lambda s: capsule((s * .11, .86, 0), (s * .14, .945, 0), .04, .014)) + tail_shapes(.055),
                clips={"Twirl": (1.8, 60, lambda t: ({**life(t, 2), "hips": (0, 720 * (t * t * (3 - 2 * t)), 0), "armL": (0, 0, 120 * np.sin(np.pi * t)), "armR": (0, 0, -120 * np.sin(np.pi * t)), "legL": (-40 * np.sin(np.pi * t), 0, 0), "head": (-8 * np.sin(np.pi * t), 0, 0)}, (0, .16 * np.sin(np.pi * t) ** 2, 0)))}, moves=[("Twirl", "spin")])

def croak():
    def paint(p):
        p.spot((0, .3, .16), .17, "#E9F7B0", (1.2, .8, .7)); p.where(lambda x, y, z: np.where((z > .06) & (y > .5), .615 - .25 * np.abs(x) - y, -1), "#E9F7B0", .01)
        p.where(lambda x, y, z: np.where(z > .1, .0075 - np.abs(y - (.612 + 1.1 * x * x)), -1) * (np.abs(x) < .17), "#2C6B3A", .004)
        for a, r in (((.1, .87, -.09), .035), ((-.07, .88, -.1), .045), ((.0, .4, -.15), .05), ((-.12, .28, -.13), .04), ((.13, .3, -.12), .035)): p.spot(a, r, "#3E9B4F")
        for s in (1, -1): p.spot((s * .19, .64, .13), .032, "#FFA98F", soft=.02)
    big = lambda t: jump(t, .75, 48)
    return dict(name="Croak", color="#FFCF70", hot=False, base="#6CC95B", paint=paint, eyes=eyes(.118, .868, .075, .07, "#F2B23A", (1, 1, .8)), bones=skeleton(.16),
                shapes=torso((.2, .165, .18), (.16, .14, .145), .044, .052, .08, .16) + [("head", ellipsoid((0, .68, .01), (.25, .165, .2)))] + [("head", ellipsoid((s * .118, .85, .02), (.085, .085, .08))) for s in (1, -1)] + both("foot", lambda s: ellipsoid((s * .12, .035, .09), (.085, .032, .09))),
                clips={"Leap": (1.2, 44, big)}, moves=[("Leap", "jump")])

CHARACTERS = dict(mochi=mochi, ember=ember, gizmo=gizmo, jingle=jingle, bao=bao, pippa=pippa, twinkle=twinkle, croak=croak, boo=boo)

# ---------------------------------------------------------------- mesh and file

def body(c, names):
    def field(p): d = np.stack([f(p) for _, f in c["shapes"]], -1); k = 42; return -np.log(np.exp(-k * np.clip(d, -1, 1)).sum(-1)) / k, d
    h = .0145; lo, hi = A([-.42, -.03, -.46]), A([.42, 1.3, .36]); n = np.ceil((hi - lo) / h).astype(int)
    v, f, _, _ = marching_cubes(field(np.stack(np.meshgrid(*[lo[i] + h * np.arange(n[i]) for i in range(3)], indexing="ij"), -1))[0], 0, spacing=(h,) * 3); v = v + lo
    e = 1e-3; nrm = np.stack([field(v + np.eye(3)[i] * e)[0] - field(v - np.eye(3)[i] * e)[0] for i in range(3)], -1); nrm /= np.linalg.norm(nrm, axis=1, keepdims=True)
    a, b, d = (v[f[:, i]] for i in range(3))
    if (np.einsum("ij,ij->i", np.cross(b - a, d - a), nrm[f[:, 0]]) < 0).mean() > .5: f = f[:, ::-1]
    dist = field(v)[1]; w = np.zeros((len(v), max(4, len(names))))
    for i, (bone, _) in enumerate(c["shapes"]): w[:, names.index(bone)] += np.exp(-55 * dist[:, i])
    order = np.argsort(-w, 1)[:, :4]; ww = np.take_along_axis(w, order, 1); ww /= ww.sum(1, keepdims=True)
    p = Paint(v, c["base"]); c["paint"](p)
    return dict(v=v, n=nrm, f=f, j=order, w=ww, colour=np.clip(p.c, 0, 1))

def rigid(parts, names):
    off, out = 0, dict(v=[], n=[], f=[], j=[], w=[], colour=[], uv=[])
    for p in parts:
        m = len(p["v"]); j = np.zeros((m, 4)); j[:, 0] = names.index(p["joint"]); w = np.zeros((m, 4)); w[:, 0] = 1
        for k, x in (("v", p["v"]), ("n", p["n"]), ("f", p["f"] + off), ("j", j), ("w", w), ("colour", np.tile(p["colour"], (m, 1))), ("uv", p["uv"])): out[k].append(x)
        off += m
    return {k: np.concatenate(x) for k, x in out.items()}

def eye_picture(iris):
    s = 512; base = rgb(iris); col = lambda k: tuple(int(255 * x) for x in np.clip(base * k if k <= 1 else 1 - (1 - base) * (2 - k), 0, 1))
    im = Image.new("RGB", (s, s), (38, 28, 40)); d = ImageDraw.Draw(im)
    def o(x, y, r, c): d.ellipse([s * (x - r), s * (y - r), s * (x + r), s * (y + r)], fill=c)
    o(.5, .5, .43, col(1)); o(.5, .56, .34, col(1.4)); o(.5, .5, .27, (24, 18, 30)); o(.37, .34, .13, (255, 255, 255)); o(.64, .66, .06, (235, 250, 255))
    b = io.BytesIO(); im.resize((256, 256), Image.LANCZOS).save(b, "PNG"); return b.getvalue()

class File:
    def __init__(self): self.bin = bytearray(); self.views = []; self.acc = []
    def view(self, data, target=None):
        while len(self.bin) % 4: self.bin.append(0)
        v = {"buffer": 0, "byteOffset": len(self.bin), "byteLength": len(data)} | ({"target": target} if target else {})
        self.bin += data; self.views.append(v); return len(self.views) - 1
    def add(self, a, kind, ctype=5126, target=None, bounds=False, normalized=False):
        a = np.asarray(a, {5126: "<f4", 5125: "<u4", 5123: "<u2", 5121: "u1"}[ctype])
        x = {"bufferView": self.view(a.tobytes(), target), "componentType": ctype, "count": len(a), "type": kind}
        if bounds: x["min"], x["max"] = [np.atleast_1d(f(a, axis=0)).astype(float).tolist() for f in (np.min, np.max)]
        if normalized: x["normalized"] = True
        self.acc.append(x); return len(self.acc) - 1

def poses(fn, keys, loops): return [fn(0 if loops and k == keys else k / keys) for k in range(keys + 1)]

def build(cid):
    c = CHARACTERS[cid](); names = list(c["bones"]); pos = {k: A(p) for k, (_, p) in c["bones"].items()}; g = File(); parts = []
    if c["shapes"]: parts.append((body(c, names), 0))
    hard = c.get("solids", [])
    for gloss in (False, True):
        some = [s for s in hard if s["gloss"] == gloss]
        if some: parts.append((rigid(some, names), 2 if gloss else 0))
    e = c["eyes"]; parts.append((rigid([solid("head", (s * e["x"], e["y"], e["z"]), A(e["squash"]) * e["r"], "#FFFFFF", nu=28, nv=18) for s in (1, -1)], names), 1))
    prims = []
    for m, material in parts:
        wb = np.round(m["w"] * 255); wb[:, 0] += 255 - wb.sum(1)
        at = {"POSITION": g.add(m["v"], "VEC3", target=34962, bounds=True), "NORMAL": g.add(m["n"], "VEC3", target=34962), "JOINTS_0": g.add(m["j"], "VEC4", 5121, 34962), "WEIGHTS_0": g.add(wb, "VEC4", 5121, 34962, normalized=True)}
        if material == 1: at["TEXCOORD_0"] = g.add(m["uv"], "VEC2", target=34962)
        else: at["COLOR_0"] = g.add(np.c_[np.round(m["colour"] ** 2.2 * 255), np.full(len(m["v"]), 255)], "VEC4", 5121, 34962, normalized=True)
        prims.append({"attributes": at, "indices": g.add(m["f"].ravel(), "SCALAR", 5123 if len(m["v"]) < 65536 else 5125, 34963), "material": material})
    nodes = []
    for name, (parent, _) in c["bones"].items():
        kids = [names.index(k) for k, (p, _) in c["bones"].items() if p == name]
        nodes.append({"name": name, "translation": [round(float(x), 5) for x in pos[name] - (pos[parent] if parent else 0)]} | ({"children": kids} if kids else {}))
    inv = np.tile(np.eye(4), (len(names), 1, 1))
    for i, n in enumerate(names): inv[i, 3, :3] = -pos[n]  # column-major, so the offset is the last row here
    skin = {"joints": list(range(len(names))), "skeleton": 0, "inverseBindMatrices": g.add(inv.reshape(-1, 16), "MAT4")}
    nodes.append({"name": c["name"], "mesh": 0, "skin": 0}); anims = []; clips = STANDARD | c["clips"]
    once = {"Spin", "Backflip", "Jump", "Roll", "Twirl", "Leap", "Boo!", "Fly"}
    for name, (secs, keys, fn) in clips.items():
        ps = poses(fn, keys, name not in once); time = g.add(np.linspace(0, secs, keys + 1), "SCALAR", bounds=True); ch, sm = [], []
        for bone in sorted({b for p, _ in ps for b in p if b in names}, key=names.index):
            q = A([quat(*p.get(bone, (0, 0, 0))) for p, _ in ps])
            for k in range(1, len(q)):
                if q[k] @ q[k - 1] < 0: q[k] *= -1
            sm.append({"input": time, "output": g.add(q, "VEC4"), "interpolation": "LINEAR"}); ch.append({"sampler": len(sm) - 1, "target": {"node": names.index(bone), "path": "rotation"}})
        sm.append({"input": time, "output": g.add(A([pos["hips"] + A(o) for _, o in ps]), "VEC3"), "interpolation": "LINEAR"}); ch.append({"sampler": len(sm) - 1, "target": {"node": 0, "path": "translation"}})
        anims.append({"name": name, "channels": ch, "samplers": sm})
    image = g.view(eye_picture(e["iris"]))
    while len(g.bin) % 4: g.bin.append(0)
    mat = lambda n, rough, **k: {"name": n, "pbrMetallicRoughness": {"roughnessFactor": rough, "metallicFactor": 0, **k}}
    doc = {"asset": {"version": "2.0", "generator": "WobbleCam tools/make_characters.py"}, "scene": 0, "scenes": [{"nodes": [0, len(nodes) - 1]}], "nodes": nodes, "skins": [skin], "meshes": [{"name": c["name"], "primitives": prims}], "animations": anims,
           "images": [{"bufferView": image, "mimeType": "image/png"}], "textures": [{"source": 0}], "materials": [mat("Soft", .85), mat("Eyes", .2, baseColorTexture={"index": 0}), mat("Shiny", .35)], "accessors": g.acc, "bufferViews": g.views, "buffers": [{"byteLength": len(g.bin)}]}
    js = json.dumps(doc, separators=(",", ":")).encode(); js += b" " * (-len(js) % 4); out = ASSETS / cid; out.mkdir(parents=True, exist_ok=True)
    (out / "model.glb").write_bytes(struct.pack("<4sIIII", b"glTF", 2, 28 + len(js) + len(g.bin), len(js), 0x4E4F534A) + js + struct.pack("<II", len(g.bin), 0x004E4942) + g.bin)
    moves = [{"label": l, "clip": l, "sound": l.lower()} for l in ("Dance", "Wave", "Jump", "Spin")]; moves[1:1] = [{"label": l, "clip": l, "sound": s} for l, s in c["moves"]]
    info = {"id": cid, "name": c["name"], "color": c["color"], "categories": c.get("categories", ["PALS"]), "hot": c["hot"], "model": "model.glb", "height": 1.0, "yaw": 0, "idle": "Idle", "walk": "Walk", "run": "Run", "moves": moves}
    (out / "character.json").write_text(json.dumps(info, indent=2) + "\n", encoding="utf-8", newline="\n")
    print(f"{cid:8} {(out / 'model.glb').stat().st_size // 1024:4} KB  {sum(len(m['v']) for m, _ in parts):6} points  {len(names)} bones  {len(anims)} clips")
    return c, names, pos, parts, clips

# ---------------------------------------------------------------- preview

def picture(c, names, pos, parts, pose, turn=20, size=230):
    """A rough software render, to check a character without a phone."""
    angles, move = pose; world = {}
    for n, (parent, _) in c["bones"].items():
        m = np.eye(4); m[:3, :3] = matrix(quat(*angles.get(n, (0, 0, 0)))); m[:3, 3] = pos[n] - (pos[parent] if parent else 0) + (A(move) if parent is None else 0)
        world[n] = world[parent] @ m if parent else m
    M = A([world[n] @ np.block([[np.eye(3), -pos[n][:, None]], [np.zeros((1, 3)), np.ones((1, 1))]]) for n in names]); tri = []; view = matrix(quat(8, 0, 0)) @ matrix(quat(0, turn, 0))
    eye = np.asarray(Image.open(io.BytesIO(eye_picture(c["eyes"]["iris"]))).convert("RGB")) / 255
    for m, material in parts:
        S4 = np.einsum("vk,vkij->vij", m["w"], M[m["j"].astype(int)]); v = np.einsum("vij,vj->vi", S4, np.c_[m["v"], np.ones(len(m["v"]))])[:, :3] @ view.T; n = np.einsum("vij,vj->vi", S4[:, :3, :3], m["n"]) @ view.T
        col = m["colour"] if material != 1 else eye[np.clip(m["uv"][:, 1] * 255, 0, 255).astype(int), np.clip(m["uv"][:, 0] * 255, 0, 255).astype(int)]
        f = m["f"]; a, b, d = v[f[:, 0]], v[f[:, 1]], v[f[:, 2]]; front = np.cross(b - a, d - a)[:, 2] > 0; f = f[front]; light = np.clip(n[f].mean(1) @ (A([.45, .85, .5]) / 1.085), -.6, 1) * .34 + .74
        for t, z, q in zip(v[f][:, :, :2], v[f][:, :, 2].mean(1), np.clip(col[f].mean(1) * light[:, None], 0, 1)): tri.append((z, t, q))
    im = Image.new("RGB", (size, size), tuple(int(255 * x) for x in rgb(c["color"]))); d = ImageDraw.Draw(im); k = size / 1.75
    for z, t, q in sorted(tri, key=lambda x: x[0]): d.polygon([(size / 2 + x * k, size * .9 - y * k) for x, y in t], fill=tuple(int(255 * x) for x in q))
    return im

def main():
    args = sys.argv[1:]; sheet = None
    if "--preview" in args: i = args.index("--preview"); sheet = args[i + 1]; del args[i:i + 2]
    rows = []
    for cid in args or CHARACTERS:
        c, names, pos, parts, clips = build(cid)
        if sheet:
            own = c["moves"][0][0]; shots = [("Idle", 0, 20), ("Idle", 0, 150), ("Walk", .25, 60), ("Run", .25, 60), ("Dance", .1, 10), ("Wave", .1, 10), ("Jump", .5, 20), (own, .45, 30), (own, .6, 30)]
            rows.append([picture(c, names, pos, parts, clips[n][2](t), turn) for n, t, turn in shots])
    if sheet:
        w = rows[0][0].width; out = Image.new("RGB", (w * len(rows[0]), w * len(rows)))
        for y, r in enumerate(rows):
            for x, im in enumerate(r): out.paste(im, (x * w, y * w))
        out.save(sheet)

main()
