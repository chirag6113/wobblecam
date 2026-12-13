"""Shapes, skeleton and moves shared by the studio (studio.py), and the earlier characters that cast2.py repaints.

This file builds nothing by itself: run studio.py.
"""
import json
from pathlib import Path
import numpy as np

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

def jingle():
    def paint(p):
        p.spot((0, .28, .16), .13, "#F3DDBF", (1.15, .8, .7)); p.spot((0, .645, .2), .105, "#F3DDBF", (.9, 1.15, .7)); p.where(lambda x, y, z: .085 - y, "#4A2E22")
        for s in (1, -1): p.spot((s * .21, .83, .03), .04, "#F3B7A6", (.6, 1.1, .5), .008, lambda x, y, z: z > .008); p.spot((s * .08, .4, -.13), .022, "#F3DDBF"); p.spot((s * .03, .33, -.17), .02, "#F3DDBF")
    horn = []
    for s, x in (("L", 1), ("R", -1)):
        horn += [solid("head", (x * .1, .945, -.02), (.017, .075, .017), "#7A4B2E", rot=(0, 0, -x * 16)), solid("head", (x * .155, .985, -.02), (.014, .05, .014), "#7A4B2E", rot=(0, 0, -x * 62)), solid("head", (x * .105, 1.035, -.02), (.014, .045, .014), "#7A4B2E", rot=(0, 0, x * 12))]
    scarf = [solid("chest", (0, .535, 0), (.145, .038, .135), "#2FA866", .7), solid("chest", (.075, .455, .14), (.036, .08, .016), "#2FA866", .4, rot=(-8, 0, 8)), solid("chest", (.083, .385, .15), (.038, .014, .018), "#FFD34D", .4, rot=(-8, 0, 8))]
    return dict(name="Jingle", color="#E8505B", hot=True, categories=["PALS", "FESTIVE"], base="#A9683F", paint=paint, solids=horn + scarf + [solid("head", (0, .685, .268), (.045, .036, .036), "#3B2622", gloss=True), solid("chest", (0, .478, .135), (.034, .034, .03), "#FFC933", gloss=True), solid("chest", (0, .452, .15), (.012, .012, .012), "#6B4A12", gloss=True)], eyes=eyes(.094, .76, .155, .05, "#6B4428"), bones=skeleton(.14, (.16, .82)),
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

# ---------------------------------------------------------------- viral moves

def sway(t): return {**life(t), "hips": (0, 10 * S(t), 13 * S(t)), "chest": (0, 0, -7 * S(t, 1, -.08)), "head": (4 * abs(S(t)), 0, -13 * S(t, 1, -.12)), "armL": (-25, 0, 96 + 16 * S(t)), "armR": (-25, 0, -96 + 16 * S(t)), "handL": (0, 0, 40), "handR": (0, 0, -40), "legL": (0, 0, -11 * S(t)), "legR": (0, 0, -11 * S(t))}, (.05 * S(t), .018 * abs(S(t)), 0)
def shuffle(t):
    u = S(t, 2)
    return {**life(t, 2), "hips": (9, 12 * S(t), 0), "head": (-9 + 9 * abs(u), 0, 0), "legL": (-46 * max(0, u) + 22 * max(0, -u), 0, 0), "legR": (-46 * max(0, -u) + 22 * max(0, u), 0, 0), "footL": (30 * max(0, u), 0, 0), "footR": (30 * max(0, -u), 0, 0), "armL": (52 * u, 0, 16), "armR": (-52 * u, 0, -16), "handL": (-45, 0, 0), "handR": (-45, 0, 0)}, (0, .045 * abs(u), 0)
def aura(t):
    # Slow and unbothered, one arm out at a time.
    l, r = .5 + .5 * S(t), .5 - .5 * S(t)
    return {**life(t), "hips": (-5, 16 * S(t), 5 * S(t)), "head": (7, -12 * S(t), -6 * S(t)), "armL": (-30 * l, 0, -8 + 92 * l), "armR": (-30 * r, 0, 8 - 92 * r), "handL": (0, 0, 24 * S(t, 2)), "handR": (0, 0, 24 * S(t, 2))}, (.03 * S(t), .006 * S(t, 2), 0)
def headbang(t):
    b = .5 - .5 * np.cos(4 * np.pi * t)
    return {**life(t, 2), "hips": (10 * b, 0, 0), "chest": (14 * b, 0, 0), "head": (34 * b - 10, 0, 7 * S(t)), "armL": (-40, 0, 60 + 18 * b), "armR": (-40, 0, -60 - 18 * b), "legL": (-12 * b, 0, 0), "legR": (-12 * b, 0, 0)}, (0, -.02 * b, 0)
def flex(t):
    # Double biceps, a few pumps, and back down.
    u = ramp(t, 0, .18) * (1 - ramp(t, .84, 1)); u = u * u * (3 - 2 * u); p = u * max(0, S(t, 3))
    return {**life(t), "hips": (0, 16 * u * S(t), 0), "chest": (-9 * u - 5 * p, 0, 0), "head": (6 * u, 18 * u * S(t), 0), "armL": (0, 0, u * (78 + 10 * p)), "armR": (0, 0, -u * (78 + 10 * p)), "handL": (0, 0, u * (62 + 22 * p)), "handR": (0, 0, -u * (62 + 22 * p)), "legL": (0, 0, 9 * u), "legR": (0, 0, -9 * u)}, (0, .012 * p, 0)
def wiggle(t): return {**life(t, 2), "hips": (12, 26 * S(t, 2), 16 * S(t, 2, .1)), "chest": (-8, -24 * S(t, 2), -9 * S(t, 2)), "head": (-4, 0, 8 * S(t)), "armL": (-20, 0, 40 + 30 * S(t, 2)), "armR": (-20, 0, -40 + 30 * S(t, 2)), "legL": (-10, 0, 0), "legR": (-10, 0, 0)}, (.03 * S(t, 2), -.01, 0)

def smooth(x): return x * x * (3 - 2 * x)
def mix(a, b, m):
    """Blends two poses."""
    (p, o), (q, r) = a, b; return {k: tuple(A(p.get(k, (0, 0, 0))) * (1 - m) + A(q.get(k, (0, 0, 0))) * m) for k in p.keys() | q.keys()}, tuple(A(o) * (1 - m) + A(r) * m)
def clap(t):
    u = max(0, S(t, 2)) ** .5; return {**life(t, 2), "hips": (0, 0, 9 * S(t)), "chest": (-4, 0, -5 * S(t)), "head": (-8, 0, -9 * S(t)), "armL": (-12, 0, 92 + 30 * u), "armR": (-12, 0, -92 - 30 * u), "handL": (0, 0, 16 + 30 * u), "handR": (0, 0, -16 - 30 * u), "legL": (-20 * max(0, S(t)), 0, 0), "legR": (-20 * max(0, -S(t)), 0, 0)}, (.03 * S(t), .02 * abs(S(t, 2)), 0)
def pump(t):
    u = S(t, 2); return {**life(t, 2), "hips": (6, 18 * S(t), 5 * u), "chest": (0, 8 * S(t), 0), "head": (4 * abs(u), -14 * S(t), 0), "armL": (-70 - 22 * u, 0, 22), "armR": (-70 + 22 * u, 0, -22), "handL": (-55 + 20 * u, 0, 0), "handR": (-55 - 20 * u, 0, 0), "legL": (-30 * max(0, u), 0, 0), "legR": (-30 * max(0, -u), 0, 0), "footL": (16 * max(0, u), 0, 0), "footR": (16 * max(0, -u), 0, 0)}, (0, .035 * abs(u), 0)
def moonwalk(t):
    l, r = S(t), S(t, 1, .5); return {**life(t), "hips": (-5, 0, 0), "chest": (6, 5 * S(t), 0), "head": (5, 0, 0), "legL": (30 * l, 0, 0), "legR": (30 * r, 0, 0), "footL": (-30 * max(0, l), 0, 0), "footR": (-30 * max(0, r), 0, 0), "armL": (22 * r, 0, 10), "armR": (-95, 0, -25), "handR": (-35, 0, 0), "handL": (-10, 0, 0)}, (0, .006 * abs(S(t)), .07 * S(t, 2))
def groove(t):
    """Sixteen beats: side to side, clapping, pumping, hips, and a turn in the middle."""
    parts = [lambda u: sway(u * 2 % 1), lambda u: clap(u * 2 % 1), lambda u: pump(u * 2 % 1), lambda u: wiggle(u * 2 % 1)]; k = t * 4; i = int(k) % 4; u = k % 1; now = parts[i](u)
    if u > .8: now = mix(now, parts[(i + 1) % 4](u - 1), smooth((u - .8) / .2) * .5)
    if u < .2: now = mix(parts[(i - 1) % 4](1 + u), now, .5 + smooth(u / .2) * .5)
    p, o = now; turn = 360 * smooth(float(ramp(t, .44, .56))); h = p.get("hips", (0, 0, 0)); p = dict(p); p["hips"] = (h[0], h[1] + turn, h[2]); return p, o
def alive(t):
    """Breathing, shifting weight, and looking round, instead of one short sway."""
    b = S(t, 2); look = 16 * smooth(float(ramp(t, .12, .22) - ramp(t, .34, .44))) - 18 * smooth(float(ramp(t, .56, .66) - ramp(t, .82, .92))); w = S(t)
    return {**life(t, 2), "hips": (0, 2 * w, 2.5 * w), "chest": (2.5 * b, 0, -2 * w), "head": (-2 * b + abs(look) * .12, look, -2 * w + look * .16), "armL": (2 * b, 0, -5 + 3 * b), "armR": (2 * b, 0, 5 - 3 * b), "handL": (-8, 0, 0), "handR": (-8, 0, 0), "legL": (0, 0, -2.5 * w), "legR": (0, 0, -2.5 * w), "earL": (0, 0, -6 * max(0, S(t, 5)) * (look > 4)), "earR": (0, 0, 6 * max(0, S(t, 5)) * (look < -4))}, (.012 * w, .004 * b, 0)
def stride(t):
    l = S(t); return {**life(t, 2), "hips": (4, 9 * l, 5 * l), "chest": (0, -14 * l, -3 * l), "head": (-4, 6 * l, -3 * l), "legL": (-34 * l, 0, 0), "legR": (34 * l, 0, 0), "footL": (26 * max(0, S(t, 1, .3)), 0, 0), "footR": (26 * max(0, S(t, 1, .8)), 0, 0), "armL": (34 * l, 0, -6), "armR": (-34 * l, 0, 6), "handL": (-14 + 10 * l, 0, 0), "handR": (-14 - 10 * l, 0, 0)}, (.012 * l, .022 * abs(S(t, 1, .25)), 0)
BETTER = {"Idle": (5.2, 104, alive), "Walk": (.8, 28, stride), "Dance": (7.2, 216, groove)}
VIRAL = {"Clap": (1.1, 36, clap), "Pump": (1.0, 36, pump), "Moonwalk": (1.2, 40, moonwalk), "Sway": (1.5, 40, sway), "Shuffle": (.9, 36, shuffle), "Aura": (3.2, 64, aura), "Headbang": (.95, 32, headbang), "Flex": (2.4, 72, flex), "Wiggle": (1.1, 36, wiggle)}
def viral(clips=None, **k):
    """A character for the Viral shelf: two or three of the moves above, each with a sound from Memes.kt."""
    return dict(hot=True, categories=["VIRAL", "PALS"], clips={m: VIRAL[m] for m, _ in k["moves"] if m in VIRAL} | (clips or {}), **k)

# ---------------------------------------------------------------- viral characters, all our own designs

def rocco():
    def paint(p):
        dark = "#26242C"; face = lambda f: lambda x, y, z: np.where((z > .04) & (y > .6), f(x, y), -1)
        p.where(face(lambda x, y: .05 - np.abs(y - .735 + .22 * np.abs(x))), dark); p.spot((0, .665, .2), .1, "#F3F0EC", (1.1, 1.15, .6)); p.where(face(lambda x, y: .014 - np.abs(y - .815 + .25 * np.abs(x))), "#F3F0EC", .01)
        p.spot((0, .685, .265), .034, dark, (.9, 1.3, .8), .004); p.spot((0, .28, .17), .13, "#D9D6D6", (1, .8, .6)); p.where(lambda x, y, z: .08 - y, dark); p.where(lambda x, y, z: np.where(y < .5, np.abs(x) - .24, -1), dark)
        for lo in (.215, .3, .385, .47): p.where(lambda x, y, z, lo=lo: np.where(z < -.2, .02 - np.abs(y - lo), -1), dark, .008)
        for s in (1, -1): p.spot((s * .15, .9, .04), .03, "#F3F0EC", (1, .7, .5), .008, lambda x, y, z: z > .012)
    chain = [solid("chest", (.135 * np.sin(a), .475 - .085 * max(0, np.cos(a)), .01 + .165 * np.cos(a)), (.019,) * 3, "#FFC933", gloss=True, nu=10, nv=8) for a in np.linspace(-np.pi, np.pi, 19)[:-1]] + [solid("chest", (0, .345, .18), (.04, .04, .014), "#FFC933", gloss=True, e=.5)]
    cap = [solid("head", (0, .885, -.02), (.168, .085, .165), "#FF4F5E", .9), solid("head", (0, .875, -.19), (.11, .014, .085), "#D93A4A", .8, rot=(10, 0, 0))]
    return viral(name="Rocco", color="#FFB84D", base="#8C8A93", paint=paint, solids=chain + cap, eyes=eyes(.092, .742, .168, .046, "#C98A3A"), bones=skeleton(.145, (.16, .88)),
                 shapes=torso((.185, .165, .17), (.145, .145, .135), .047, .052, .075, .145) + [("head", ellipsoid((0, .725, .005), (.22, .165, .19))), ("head", ellipsoid((0, .675, .17), (.085, .06, .09)))] + both("ear", lambda s: capsule((s * .145, .85, 0), (s * .18, .935, 0), .05, .022)) + tail_shapes(.066),
                 moves=[("Shuffle", "airhorn"), ("Wiggle", "boing")])

def slippy():
    ripe = "#6B4A22"
    def paint(p):
        p.where(lambda x, y, z: y - .955, ripe, .03)
        for a, r in (((-.13, .5, .1), .016), ((.1, .42, .13), .012), ((-.05, .87, .13), .012), ((-.16, .66, .02), .014)): p.spot(a, r, "#A8772C", (1, .6, 1), .006)
        for s in (1, -1): p.spot((s * .105 - .02, .625, .125), .028, "#FFA14D", soft=.015); p.where(lambda x, y, z, s=s: np.where((y > .2) & (y < .95), .005 - np.abs(x - s * .11 + .02 - .3 * (y - .55) ** 2), -1), "#E3B41F", .006)
        p.spot((-.02, .585, .165), .034, "#8E2340", (1, 1.1, .5), .005); p.where(lambda x, y, z: np.where(y < .34, np.maximum(np.abs(x - .02) - .15, .09 - y), -1), "#FFFFFF", .008)
    return viral(name="Slippy", color="#FF8FC7", base="#FFD93B", paint=paint, eyes=eyes(.07, .715, .15, .05, "#3A2A1C", (1, 1.2, .5)), bones=skeleton(.16, (.1, .9)),
                 shapes=[("hips", capsule((.055, .17, 0), (-.005, .38, 0), .085, .15)), ("chest", capsule((-.005, .38, 0), (-.025, .55, 0), .15, .165)), ("head", capsule((-.025, .6, 0), (-.015, .8, 0), .165, .125)), ("head", capsule((-.015, .8, 0), (.06, 1.0, 0), .12, .035))]
                 + both("arm", lambda s: capsule((s * .13, .46, 0), (s * .25, .36, .02), .032, .03)) + both("hand", lambda s: ellipsoid((s * .28, .33, .025), (.048,) * 3)) + both("leg", lambda s: capsule((s * .075, .2, 0), (s * .095, .07, 0), .038, .034)) + both("foot", lambda s: ellipsoid((s * .1, .042, .035), (.058, .042, .09))),
                 moves=[("Wiggle", "boing"), ("Slip", "slide"), ("Sway", "tada")], clips={"Slip": (1.4, 48, flip)})

def quackson():
    def paint(p):
        for s in (1, -1):
            p.where(lambda x, y, z, s=s: np.where((z > .05) & (y < .48), .007 - np.abs(np.hypot((x - s * .085) / 1.1, y - .475) - .078), -1), "#D99A12", .006)
            for lo in (.345, .29): p.where(lambda x, y, z, s=s, lo=lo: np.where(z > .05, .005 - np.abs(np.hypot(x - s * .042, (y - lo) * 1.2) - .032), -1), "#D99A12", .006)
        p.where(lambda x, y, z: .155 - y, "#FF8A2A", .01)
    shades = [solid("head", (s * .082, .79, .142), (.068, .042, .035), "#17141F", .55, gloss=True) for s in (1, -1)] + [solid("head", (0, .803, .165), (.03, .012, .012), "#17141F", gloss=True)] + [solid("head", (s * .155, .805, .06), (.01, .01, .1), "#17141F", rot=(0, s * 12, 0)) for s in (1, -1)]
    bill = [solid("head", (0, .705, .185), (.085, .024, .09), "#FF8A2A", .8, gloss=True), solid("head", (0, .675, .165), (.065, .016, .07), "#E06A12", .8)]
    band = [solid("head", (0, .875, 0), (.15, .022, .145), "#FF4F5E", .9)]
    return viral(name="Quackson", color="#4FC3FF", base="#FFD53D", paint=paint, solids=shades + bill + band, eyes=eyes(.082, .80, .118, .03, "#17141F"), bones=skeleton(.2, (.12, .9)),
                 shapes=[("hips", ellipsoid((0, .26, 0), (.135, .12, .12))), ("chest", ellipsoid((0, .43, 0), (.17, .15, .13)))] + [("chest", ellipsoid((s * .085, .475, .055), (.105, .08, .09))) for s in (1, -1)] + [("head", ellipsoid((0, .775, 0), (.165, .15, .16))), ("chest", capsule((0, .5, 0), (0, .62, 0), .1, .085)), ("head", capsule((0, .93, -.01), (0, .985, -.05), .03, .012)), ("tail1", capsule((0, .25, -.1), (0, .33, -.2), .06, .02))]
                 + both("arm", lambda s: ellipsoid((s * .2, .5, 0), (.085, .08, .08))) + both("arm", lambda s: capsule((s * .21, .47, 0), (s * .275, .37, .01), .072, .05)) + both("hand", lambda s: capsule((s * .285, .355, .015), (s * .315, .27, .03), .06, .052)) + both("leg", lambda s: capsule((s * .075, .2, 0), (s * .09, .06, 0), .05, .03)) + both("foot", lambda s: ellipsoid((s * .1, .025, .05), (.07, .025, .095))),
                 moves=[("Flex", "airhorn"), ("Aura", "quack"), ("Shuffle", "quack")])

def breadley():
    def paint(p):
        for at in (-.05, 0, .05): p.where(lambda x, y, z, at=at: np.where((y > .84) & (z > -.1), .012 - np.abs(x - at), -1), "#C8651B", .008)
        p.spot((0, .665, .2), .095, "#FFF1DC", (1, 1.15, .6)); p.spot((0, .695, .232), .02, "#FF8FA3", (.85, 1.35, 1), .004); p.spot((0, .28, .17), .12, "#FFF1DC", (1, .8, .6))
        for at in (.2, .28, .36): p.where(lambda x, y, z, at=at: np.where((z < -.05) & (z > -.22), .013 - np.abs(y - at), -1), "#C8651B", .008)
        p.where(lambda x, y, z: .085 - y, "#FFF1DC"); p.where(lambda x, y, z: np.where(z < -.25, y - .46, -1), "#FFF1DC")
        for s in (1, -1): p.spot((s * .15, .91, .04), .03, "#FF9EA8", (1.1, .62, .4), .006, lambda x, y, z: z > .012); p.spot((s * .16, .68, .14), .03, "#FF9C7A", soft=.02)
    crust, crumb = "#B8702E", "#FFE3AE"
    toast = [solid("head", (0, .70, -.035), (.31, .235, .05), crust, .35), solid("head", (0, .70, -.012), (.275, .2, .045), crumb, .35)] + [solid("head", (s * .13, .9, z), (r, h, d), c, .75) for s in (1, -1) for z, r, h, d, c in ((-.035, .18, .105, .05, crust), (-.012, .15, .085, .045, crumb))]
    return viral(name="Breadley", color="#B58CFF", base="#F2933B", paint=paint, solids=toast, eyes=eyes(.092, .742, .162, .054, "#5FBF4A"), bones=skeleton(.14, (.13, .86)),
                 shapes=torso((.175, .155, .16), (.14, .145, .13), .046, .052, .072, .14) + [("head", ellipsoid((0, .72, .03), (.205, .17, .18))), ("head", ellipsoid((0, .675, .17), (.085, .05, .055)))] + both("ear", lambda s: capsule((s * .125, .83, .02), (s * .165, .945, .02), .062, .016)) + tail_shapes(),
                 moves=[("Sway", "ding"), ("Wiggle", "womp")])

def polpo():
    sprinkle = ["#FFE14D", "#5CE1E6", "#FFFFFF", "#8C6BFF", "#FF5A7A"]; rnd = np.random.default_rng(4); bits = []
    for i in range(34):
        a, b = rnd.uniform(0, 2 * np.pi), rnd.uniform(.35, 1.45); d = A([np.cos(b) * np.sin(a), np.sin(b), np.cos(b) * np.cos(a)])
        bits.append(solid("head", A([0, .76, 0]) + d * A([.232, .212, .222]), (.007, .019, .007), sprinkle[i % 5], rot=tuple(rnd.uniform(-90, 90, 3)), nu=8, nv=6))
    def paint(p):
        p.where(lambda x, y, z: np.where(y > .6, y - (.83 + .022 * np.sin(np.arctan2(x, z) * 7)), -1), "#6B3A2A", .008); p.where(lambda x, y, z: .085 - y, "#FFC2DC", .02)
        for s in (1, -1): p.spot((s * .165, .655, .15), .036, "#FF5E9C", soft=.02)
        p.spot((0, .635, .215), .026, "#7A1F45", (1, 1, .6), .005)
    cone = [solid("chest", (0, .41, 0), (.168, .17, .168), "#E8A85A", .9, rot=(180, 0, 0), taper=.5)] + [solid("chest", (0, y, 0), (.129 + (y - .33) * .36, .007, .129 + (y - .33) * .36), "#B8742F") for y in (.33, .4, .47)]
    cherry = [solid("head", (0, 1.0, 0), (.046,) * 3, "#E8203A", gloss=True), solid("head", (.014, 1.06, 0), (.006, .036, .006), "#4F7A2E", rot=(0, 0, -18))]
    legs = [("hips", capsule((.1 * np.sin(a), .24, .1 * np.cos(a)), (.175 * np.sin(a), .05, .175 * np.cos(a)), .05, .034)) for a in (0, np.pi, np.pi * .75, -np.pi * .75)]
    return viral(name="Polpo Gelatino", color="#7BE0D0", base="#FF8FBF", paint=paint, solids=bits + cone + cherry, eyes=eyes(.088, .72, .19, .054, "#3B7BE0"), bones=skeleton(.15, (.12, .9)),
                 shapes=[("hips", ellipsoid((0, .27, 0), (.125, .075, .125))), ("chest", ellipsoid((0, .5, 0), (.15, .06, .15))), ("head", ellipsoid((0, .76, 0), (.23, .21, .22))), ("head", ellipsoid((0, .6, 0), (.2, .06, .19)))] + legs
                 + both("arm", lambda s: capsule((s * .13, .48, .02), (s * .26, .37, .04), .048, .04)) + both("hand", lambda s: capsule((s * .26, .37, .04), (s * .33, .41, .06), .04, .026)) + both("leg", lambda s: capsule((s * .1, .23, .03), (s * .15, .08, .06), .05, .042)) + both("foot", lambda s: capsule((s * .15, .07, .06), (s * .2, .04, .1), .042, .03)),
                 moves=[("Wiggle", "boing"), ("Sway", "tada"), ("Aura", "dundun")])

def gufo():
    def paint(p):
        line = lambda v: .06 - np.abs(v % 1 - .5)
        p.where(lambda x, y, z: np.where((y < .57) & (np.abs(x) < .21), np.maximum(line(np.arctan2(x, z) * 7 / np.pi + y * 13), line(np.arctan2(x, z) * 7 / np.pi - y * 13)), -1), "#B8671A", .03)
        p.where(lambda x, y, z: np.where(y < .5, np.abs(x) - .2, -1), "#8A5A2E", .015); p.where(lambda x, y, z: .085 - y, "#FF9A2E", .01); p.where(lambda x, y, z: y - .57, "#9C6B3C", .02)
        for s in (1, -1): p.spot((s * .085, .735, .17), .1, "#FFF3D9", (1, 1, .6), .01)
    leaves = [solid("head", (r * np.sin(a), .93 + up, r * np.cos(a) - .01), (.032, h, .013), c, rot=(tilt * np.cos(a), 0, -tilt * np.sin(a)), taper=.9) for n, r, up, h, tilt, c in ((7, .06, 0, .09, 42, "#2E8B45"), (5, .035, .04, .105, 22, "#45B35A"), (1, 0, .075, .11, 0, "#63CF6E")) for a in np.arange(n) * 2 * np.pi / n + .3 * n]
    beak = [solid("head", (0, .675, .205), (.032, .045, .035), "#FF9A2E", rot=(150, 0, 0), taper=.85, gloss=True)]
    return viral(name="Gufo Ananasso", color="#FF8A65", base="#FFC531", paint=paint, solids=leaves + beak, eyes=eyes(.085, .74, .172, .064, "#FFA51F", (1, 1, .5)), bones=skeleton(.17, (.14, .88)),
                 shapes=[("hips", ellipsoid((0, .27, 0), (.2, .19, .185))), ("chest", ellipsoid((0, .43, 0), (.19, .17, .175))), ("head", ellipsoid((0, .73, 0), (.205, .165, .18)))] + both("ear", lambda s: capsule((s * .14, .83, .02), (s * .19, .93, .02), .045, .012))
                 + both("arm", lambda s: capsule((s * .17, .48, 0), (s * .255, .36, 0), .05, .048)) + both("hand", lambda s: capsule((s * .26, .35, 0), (s * .285, .25, 0), .046, .02)) + both("leg", lambda s: capsule((s * .08, .16, 0), (s * .09, .05, .01), .035, .028)) + both("foot", lambda s: ellipsoid((s * .095, .026, .045), (.055, .026, .075))),
                 moves=[("Headbang", "boom"), ("Aura", "crickets")])

def dumpling():
    skin, blush = "#8D8296", "#F2A0A8"
    def paint(p):
        p.where(lambda x, y, z: np.where((z > .1) & (y < .74), .72 - y - .2 * np.abs(x), -1), "#C49AA6", .05); p.spot((0, .28, .18), .16, "#C9A6B0", (1, .8, .6), .04)
        for s in (1, -1): p.spot((s * .055, .725, .285), .014, "#3B2F40", soft=.004); p.spot((s * .17, .68, .15), .045, blush, soft=.03); p.spot((s * .15, .9, .03), .024, blush, soft=.008)
        p.where(lambda x, y, z: np.where((z > .16) & (np.abs(x) < .12), .006 - np.abs(y - .6 - 1.6 * x * x), -1), "#5A3A4A", .004)
    teeth = [solid("head", (s * .05, .618, .258), (.018, .02, .012), "#FFFFFF", .5, gloss=True) for s in (1, -1)]
    return viral(name="Dumpling", color="#FFD166", base=skin, paint=paint, solids=teeth, eyes=eyes(.112, .81, .128, .042, "#3B2F40", (1, 1.1, .75)), bones=skeleton(.17, (.14, .88)),
                 shapes=torso((.225, .195, .21), (.185, .16, .17), .058, .06, .085, .17) + [("head", ellipsoid((0, .76, -.01), (.18, .15, .17))), ("head", ellipsoid((0, .665, .14), (.17, .105, .14)))] + both("ear", lambda s: ellipsoid((s * .145, .895, -.01), (.038, .038, .026))) + [("tail1", capsule((0, .26, -.19), (0, .22, -.25), .025, .018))],
                 moves=[("Sway", "ding"), ("Wiggle", "toot")])

# ---------------------------------------------------------------- mesh and file

def rigid(parts, names):
    off, out = 0, dict(v=[], n=[], f=[], j=[], w=[], colour=[], uv=[])
    for p in parts:
        m = len(p["v"]); j = np.zeros((m, 4)); j[:, 0] = names.index(p["joint"]); w = np.zeros((m, 4)); w[:, 0] = 1
        for k, x in (("v", p["v"]), ("n", p["n"]), ("f", p["f"] + off), ("j", j), ("w", w), ("colour", np.tile(p["colour"], (m, 1))), ("uv", p["uv"])): out[k].append(x)
        off += m
    return {k: np.concatenate(x) for k, x in out.items()}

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
