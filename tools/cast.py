"""The studio characters. All are our own designs: nobody else's character, logo or car is copied.

Y is up, characters face +Z, their left is +X, and they stand about one unit tall.
"""
import numpy as np
from parts import A, STANDARD, VIRAL, S, both, capsule, ellipsoid, flip, life, ramp, robot, rgb, skeleton, solid
from studio import blob, box, chain, eye, eyeballs, layer, minus, ring, spline

def chibi(shoulder=.12, arm_y=.375, ear=(.14, .84), neck=.43, extra=None):
    """A big head on a small body, the proportions people read as cute."""
    b = {"hips": (None, (0, .2, 0)), "chest": ("hips", (0, .31, 0)), "head": ("chest", (0, neck, .0))}
    for s, x in (("L", 1), ("R", -1)):
        b |= {"ear" + s: ("head", (x * ear[0], ear[1], 0)), "arm" + s: ("chest", (x * shoulder, arm_y, 0)), "hand" + s: ("arm" + s, (x * (shoulder + .085), arm_y - .085, .02)),
              "leg" + s: ("hips", (x * .078, .165, 0)), "foot" + s: ("leg" + s, (x * .086, .055, 0))}
    b |= {"tail1": ("hips", (0, .17, -.12)), "tail2": ("tail1", (0, .22, -.23)), "tail3": ("tail2", (0, .34, -.28))}
    return b | (extra or {})
def limbs(arm=.042, hand=.046, leg=.056, shoulder=.12, y=.375, foot=(.06, .042, .085), grow=0.0):
    return both("arm", lambda s: capsule((s * (shoulder - .03), y, 0), (s * (shoulder + .085), y - .085, .02), arm + grow, arm * .92 + grow)) + both("leg", lambda s: capsule((s * .078, .17, 0), (s * .086, .055, 0), leg + grow, leg * .85 + grow))
def hands(r=.046, shoulder=.12, y=.375):
    """A mitten: palm, finger pad and thumb."""
    x, h = shoulder + .105, y - .105
    return both("hand", lambda s: ellipsoid((s * x, h, .025), (r, r * 1.05, r * .9))) + both("hand", lambda s: ellipsoid((s * (x + .012), h - .03, .03), (r * .82, r * .72, r * .75))) + both("hand", lambda s: capsule((s * (x - .012), h + .004, .045), (s * (x - .028), h - .012, .072), r * .42, r * .36))
def feet(r=(.06, .042, .085), x=.09): return both("foot", lambda s: ellipsoid((s * x, r[1] * .96, .03), r))
def paws(x=.09): return feet(x=x) + [(("footL" if s > 0 else "footR"), ellipsoid((s * x + t, .03, .098), (.022, .025, .024))) for s in (1, -1) for t in (-.032, 0, .032)]
def smile(p, y, w, up, colour="#4A2530", x0=0, thick=.0045, zmin=.1):
    p.where(lambda x, yy, z: np.where((z > zmin) & (np.abs(x - x0) < w), thick - np.abs(yy - y - up * (x - x0) ** 2), -1), colour, .003)
def cat_mouth(p, y, zmin=.14, colour="#6B3540"):
    for s in (1, -1): p.where(lambda x, yy, z, s=s: np.where((z > zmin) & (np.abs(x - s * .022) < .023), .0042 - np.abs(yy - y - 16 * (x - s * .022) ** 2), -1), colour, .003)
    p.where(lambda x, yy, z: np.where((z > zmin) & (yy > y + .006) & (yy < y + .03), .0035 - np.abs(x), -1), colour, .003)
def blush(p, x, y, z, r=.04, colour="#FF8C97"):
    m = np.min([np.linalg.norm((p.v - A([s * x, y, z])) * A([1, 1.35, 1]), axis=1) for s in (1, -1)], 0); k = .55 * np.exp(-(m / r) ** 2)[:, None]; p.c = p.c * (1 - k) + rgb(colour) * k
def whiskers(y=.60, z=.19, x=.11, colour="#FFFFFF"): return [solid("head", (s * x, y + d * .02, z), (.062, .0022, .0022), colour, rot=(0, s * 24, s * d * 9), nu=8, nv=6) for s in (1, -1) for d in (-1, 0, 1)]
def cat_head(y=.645, wide=.235, high=.195, deep=.2):
    return [("head", ellipsoid((0, y, 0), (wide, high, deep)))] + [("head", ellipsoid((s * .085, y - .07, .1), (.115, .085, .095))) for s in (1, -1)] + [("head", ellipsoid((s * .03, y - .062, .188), (.042, .032, .03))) for s in (1, -1)] + [("head", ellipsoid((0, y - .1, .165), (.045, .03, .035)))]
def cat_ears(x=.15, y=.8, h=.13): return both("ear", lambda s: minus(capsule((s * x, y, -.005), (s * (x + .03), y + h, -.005), .078, .013), blob((s * (x + .012), y + .045, .075), (.046, .085, .05), (0, 0, -s * 12)), k=.004))
def cat_tail(r=.04): return [("tail1", capsule((0, .17, -.1), (0, .22, -.23), r, r)), ("tail2", capsule((0, .22, -.23), (0, .34, -.28), r, r)), ("tail3", capsule((0, .34, -.28), (0, .45, -.23), r, r * .9))]
def character(moves, clips=None, **k): return dict(clips={m: VIRAL[m] for m, _ in moves if m in VIRAL} | (clips or {}), moves=moves, **k)
V = ["VIRAL", "PALS"]

# ---------------------------------------------------------------- cats

def bananacat():
    def fur(p):
        p.spot((0, .575, .2), .1, "#FFFDF8", (.95, 1.1, .6), .03); p.spot((0, .71, .19), .05, "#8C8178", (.9, .5, 1), .03)
        for at in (-.045, 0, .045): p.where(lambda x, y, z, at=at: np.where((y > .69) & (z > .08), .009 - np.abs(x - at * (1 + 3 * (y - .69))), -1), "#7A6E66", .008)
        p.spot((0, .605, .222), .017, "#F08C98", (.85, 1.25, 1), .004); cat_mouth(p, .566); blush(p, .13, .575, .14)
        for s in (1, -1): p.spot((s * .165, .865, .03), .05, "#F2A5A8", (1.3, .7, .8), .015, lambda x, y, z: z > .0); p.where(lambda x, y, z, s=s: np.where((z > .06) & (s * x > .12), .007 - np.abs(y - .63 - .2 * (s * x - .12)), -1), "#8C8178", .006)
    def peel(p):
        for s in (1, -1): p.where(lambda x, y, z, s=s: .006 - np.abs(np.arctan2(x, z + .02) - s * 1.0) * .12, "#E0A818", .01); p.where(lambda x, y, z, s=s: .006 - np.abs(np.arctan2(x, z + .02) - s * 2.2) * .12, "#E0A818", .01)
        p.where(lambda x, y, z: y - 1.035, "#8A6A2A", .05); p.where(lambda x, y, z: y - 1.095, "#4A3418", .02); p.where(lambda x, y, z: .105 - y, "#7A5A22", .05)
        for a, r in (((.16, .4, .12), .014), ((-.14, .32, .14), .018), ((.1, .28, .17), .01), ((-.2, .52, .06), .012), ((.12, .9, .08), .012), ((-.07, .86, .13), .016), ((.02, .5, -.2), .02), ((-.1, .75, -.18), .014)): p.spot(a, r, "#8F6420", (1, .7, 1), .008)
        p.where(lambda x, y, z: np.where(z > .07, .186 - np.hypot(x, (y - .64) * .98), -1), "#FFF3B8", .006)
    hole = blob((0, .64, .22), (.166, .17, .2)); pts = [(0, .205, .01), (0, .36, -.01), (0, .64, -.015), (0, .84, -.01), (.012, .97, .015), (.03, 1.10, .055)]
    suit = [(b, f) for b, f in zip(["hips"] * 4 + ["chest"] * 4 + ["head"] * 12, spline(pts, (.1, .185, .245, .165, .055, .032)))]
    tears = [solid("head", (s * .108, .583, .196), (.012, .02, .01), "#8FD8FF", gloss=True) for s in (1, -1)] + [solid("head", (s * .12, .54, .188), (.009, .014, .008), "#8FD8FF", gloss=True) for s in (1, -1)]
    return character([("Sway", "womp"), ("Wiggle", "boing"), ("Slip", "slide")], {"Slip": (1.4, 48, flip)}, name="Banana Cat", color="#5CC8FF", categories=V, reach=.5, bones=chibi(.16, .36),
        layers=[layer(cat_head(.645, .2, .18, .18) + hands(.042, .16, .36) + paws() + both("leg", lambda s: capsule((s * .078, .17, 0), (s * .086, .055, 0), .045, .042)) + both("arm", lambda s: capsule((s * .13, .36, 0), (s * .245, .275, .02), .04, .038)) + both("ear", lambda s: capsule((s * .15, .8, 0), (s * .185, .925, .01), .058, .012)), "#B5AAA0", fur, fur=1),
                layer(suit, "#FFD42E", peel, cuts=[hole], k=60, h=.0085)],
        solids=tears + whiskers(.595, .2), eyes=eyeballs(.079, .655, .172, .054, 12), iris=eye("#5A8F5A", "cute"))

def snowy():
    def fur(p):
        p.spot((0, .61, .225), .016, "#F59AA8", (.85, 1.25, 1), .004); cat_mouth(p, .568); blush(p, .145, .585, .14)
        for s in (1, -1): p.spot((s * .165, .87, .03), .055, "#FFB9C2", (1.3, .7, .8), .018, lambda x, y, z: z > .0); p.spot((s * .078, .02, .1), .03, "#FFB9C2", soft=.01)
    fluff = [("head", blob((s * .2, .56, .02), (.07, .085, .06), (0, 0, s * 30))) for s in (1, -1)] + [("chest", ellipsoid((.06 * np.sin(a), .4, .1 + .03 * np.cos(a)), (.06, .065, .05))) for a in (-1.4, 0, 1.4)]
    bow = [("head", blob((.135 + s * .05, .845, .075), (.052, .036, .024), (0, 0, s * 18))) for s in (1, -1)] + [("head", ellipsoid((.135, .845, .085), (.02, .022, .02)))]
    bell = [solid("chest", (0, .425, .165), (.026,) * 3, "#FFCB3D", gloss=True), solid("chest", (0, .413, .19), (.009, .004, .003), "#7A4E12")]
    return character([("Sway", "ding"), ("Wiggle", "boing"), ("Aura", "tada")], name="Snowy", color="#FFB7D5", categories=V, bones=chibi(),
        layers=[layer(cat_head() + cat_ears() + fluff + [("hips", ellipsoid((0, .215, 0), (.135, .1, .125))), ("chest", ellipsoid((0, .33, 0), (.115, .12, .105)))] + limbs(.045) + hands() + paws() + cat_tail(.058), "#FFFBF5", fur, fur=.75),
                layer(bow, "#FF4F7B", k=70, h=.007), layer([("chest", ring((0, .435, .015), .118, .016, 1.1, (8, 0, 0)))], "#FF4F7B", k=60, h=.008)],
        solids=bell + whiskers(.6, .2, .13, "#D8D0D0"), eyes=eyeballs(.092, .665, .172, .064, 14), iris=eye("#3F9BEB", "cute"))

def kaju():
    def fur(p):
        dark = "#4B4F5C"
        for at in (-.05, 0, .05): p.where(lambda x, y, z, at=at: np.where((y > .73) & (z > -.05), .011 - np.abs(x - at * (1 + 2 * (y - .73))), -1), dark, .008)
        for at in (.6, .65): p.where(lambda x, y, z, at=at: np.where((z < .12) & (np.abs(x) > .15), .009 - np.abs(y - at - .25 * (np.abs(x) - .15)), -1), dark, .008)
        for at in (.2, .26, .32, .38, .44): p.where(lambda x, y, z, at=at: np.where(z < -.15, .014 - np.abs(y - at), -1), dark, .008)
        p.spot((0, .575, .2), .1, "#FFFFFF", (.95, 1.1, .6), .03); p.where(lambda x, y, z: .07 - y, "#FFFFFF", .02); p.spot((0, .61, .225), .016, "#F08C98", (.85, 1.25, 1), .004); cat_mouth(p, .568); blush(p, .145, .585, .14)
        for s in (1, -1): p.spot((s * .165, .87, .03), .055, "#F2A5A8", (1.3, .7, .8), .018, lambda x, y, z: z > .0)
    def hoodie(p):
        p.where(lambda x, y, z: np.where(z > .03, .0035 - np.abs(x), -1) * (y < .42), "#B83A1E", .003); p.where(lambda x, y, z: .155 - y, "#D9481F", .006); p.where(lambda x, y, z: .004 - np.abs(np.abs(x) - .185), "#D9481F", .004)
        p.where(lambda x, y, z: np.where((z > .06) & (y < .27), .0035 - np.abs(np.abs(x) + (y - .22) * .5 - .075), -1), "#D9481F", .003)
        p.spot((.055, .345, .12), .022, "#FFFFFF", soft=.003)
    hood = [("chest", ring((0, .435, -.02), .125, .04, 1.1, (-14, 0, 0))), ("chest", ellipsoid((0, .42, -.13), (.11, .06, .05)))]
    return character([("Shuffle", "airhorn"), ("Flex", "drumroll"), ("Sway", "ding")], name="Kaju", color="#FFD166", categories=V, bones=chibi(),
        layers=[layer(cat_head() + cat_ears() + hands() + paws() + both("leg", lambda s: capsule((s * .078, .17, 0), (s * .086, .055, 0), .05, .046)) + cat_tail(.036), "#9AA0AE", fur, fur=1),
                layer([("hips", ellipsoid((0, .215, 0), (.145, .085, .13))), ("chest", ellipsoid((0, .33, 0), (.13, .12, .115)))] + hood + both("arm", lambda s: capsule((s * .09, .375, 0), (s * .195, .3, .015), .056, .054)), "#FF6A3D", hoodie)],
        solids=[solid("chest", (s * .035, .375, .135), (.005, .035, .005), "#FFF1E0", rot=(-10, 0, 0)) for s in (1, -1)] + whiskers(.6, .2, .13), eyes=eyeballs(.092, .665, .172, .064, 14), iris=eye("#E0A51E", "cute"))

# ---------------------------------------------------------------- the boss

def babbar():
    def fur(p):
        p.spot((0, .575, .2), .1, "#FFF0D2", (.85, 1.15, .6), .025); p.spot((0, .622, .235), .03, "#4A2A22", (.8, 1.3, 1), .005); cat_mouth(p, .572, colour="#4A2A22")
        for s in (1, -1):
            for dx, dy in ((.045, 0), (.06, .012), (.055, -.012)): p.spot((s * dx, .592 + dy, .2), .0045, "#6B4426", soft=.002)
            p.spot((s * .2, .8, .04), .03, "#FFD9A6", soft=.02)
    def mane(p): p.where(lambda x, y, z: .05 - np.abs(np.hypot(x, y - .66) - .2) + .02, "#B5561C", .07)
    def coat(p):
        gold = "#F2C14E"
        p.where(lambda x, y, z: np.where(z > 0, .0065 - np.abs(x), -1), gold, .003); p.where(lambda x, y, z: np.where(y < .42, .178 - y, -1), gold, .003); p.where(lambda x, y, z: np.where(np.abs(x) > .16, np.abs(x) - .192, -1), gold, .003)
        p.where(lambda x, y, z: y - .425, gold, .003)
        u = p.v * A([1, 1, 1]); q = (np.sin(u[:, 0] * 130) * np.sin(u[:, 1] * 130) > .93) & (np.abs(u[:, 0]) > .03) & (np.abs(u[:, 0]) < .15); p.c[q] = rgb(gold)
    a = np.arange(16) * 2 * np.pi / 16; tufts = [("head", capsule((.17 * np.sin(t), .67 + .15 * np.cos(t), -.03), ((.295 + .02 * (i % 2)) * np.sin(t), .665 + (.26 + .025 * (i % 2)) * np.cos(t), -.06), .075, .03)) for i, t in enumerate(a)] + [("head", ellipsoid((0, .68, -.1), (.24, .23, .12)))] + [("head", capsule((.03 * s, .83, .06), (.07 * s, .93, .1), .05, .018)) for s in (1, -1, 0)]
    specs = [solid("head", (s * .085, .69, .205), (.068, .046, .018), "#15131C", .6, rot=(0, s * 14, -s * 4), gloss=True) for s in (1, -1)] + [solid("head", (0, .70, .222), (.03, .006, .008), "#F2C14E", gloss=True)] + [solid("head", (s * .17, .70, .12), (.006, .006, .09), "#F2C14E", rot=(0, s * 12, 0), gloss=True) for s in (1, -1)]
    chain_ = [solid("chest", (.1 * np.sin(t), .385 - .075 * max(0, np.cos(t)), .01 + .135 * np.cos(t)), (.014,) * 3, "#FFC933", gloss=True, nu=10, nv=8) for t in np.linspace(-1.6, 1.6, 17)] + [solid("chest", (0, .295, .145), (.034, .034, .012), "#FFC933", gloss=True, e=.55)]
    return character([("Aura", "boom"), ("Flex", "drumroll"), ("Headbang", "airhorn")], name="Don Babbar", color="#7A3FF2", categories=V, bones=chibi(.13),
        layers=[layer([("head", ellipsoid((0, .655, .02), (.185, .175, .175))), ("head", ellipsoid((0, .6, .15), (.1, .07, .085))), ("head", ellipsoid((0, .545, .13), (.06, .04, .06)))] + both("ear", lambda s: ellipsoid((s * .19, .815, .02), (.05, .05, .028))) + hands(.05, .13) + both("leg", lambda s: capsule((s * .08, .12, 0), (s * .086, .09, 0), .038, .038)) + [("tail1", capsule((0, .17, -.1), (0, .22, -.23), .022, .02)), ("tail2", capsule((0, .22, -.23), (0, .34, -.28), .02, .02)), ("tail3", capsule((0, .34, -.28), (0, .43, -.24), .02, .02))], "#E9A750", fur, fur=.9),
                layer(tufts + [("tail3", ellipsoid((0, .46, -.22), (.045, .06, .045)))], "#8A3D14", mane, fur=1.6, k=34),
                layer([("hips", ellipsoid((0, .235, 0), (.146, .075, .12))), ("chest", ellipsoid((0, .32, 0), (.15, .115, .115))), ("chest", ring((0, .43, .01), .085, .022))] + both("arm", lambda s: capsule((s * .1, .375, 0), (s * .205, .295, .015), .06, .054)), "#1E1B2E", coat),
                layer([("hips", ellipsoid((0, .18, 0), (.132, .055, .11)))] + both("leg", lambda s: capsule((s * .08, .17, 0), (s * .086, .08, 0), .056, .05)), "#F4EFE6"),
                layer(feet((.058, .045, .095)), "#6B2E1A", gloss=True)],
        solids=specs + chain_, eyes=None)

# ---------------------------------------------------------------- the little helper

def bibbo():
    def skin(p):
        p.spot((0, .3, .2), .15, "#BDF7EC", (1, .8, .6), .04); blush(p, .15, .47, .16, .045, "#FF7FA0")
        p.where(lambda x, y, z: np.where((z > .1) & (y < .452), .085 - np.hypot(x, (y - .452) * 1.5), -1), "#5A1F3A", .004); p.where(lambda x, y, z: np.where((z > .1) & (y < .43), .042 - np.hypot(x, (y - .392) * 1.5), -1), "#FF7F96", .004)
        for a, r in (((.15, .68, .1), .02), ((.19, .62, .05), .013), ((-.17, .28, .12), .022), ((-.2, .35, .04), .014), ((0, .6, -.2), .035), ((.1, .5, -.2), .025), ((-.12, .4, -.18), .03)): p.spot(a, r, "#14A899", soft=.008)
    def belt(p): p.where(lambda x, y, z: .004 - np.abs(np.abs(y - .205) - .02), "#FFD9A0", .003)
    teeth = [solid("head", (x, .44, .212), (.015, .015, .008), "#FFFFFF", .5, gloss=True) for x in (-.02, .016)]
    hat = [("head", minus(ellipsoid((0, .74, -.005), (.2, .155, .195)), box((0, .6, 0), (.4, .13, .4)), k=.004)), ("head", ring((0, .735, .01), .19, .016, 1.05)), ("head", capsule((0, .88, -.1), (0, .9, .08), .022, .022))]
    stalks = [("ear" + n, capsule((s * .2, .56, 0), (s * .27, .66, 0), .022, .018)) for n, s in (("L", 1), ("R", -1))] + [("ear" + n, ellipsoid((s * .285, .685, 0), (.036, .036, .036))) for n, s in (("L", 1), ("R", -1))]
    lamp = [solid("head", (0, .79, .19), (.045, .045, .022), "#8892A6", gloss=True), solid("head", (0, .79, .206), (.034, .034, .014), "#FFF6B8", gloss=True)]
    tools = [solid("hips", (.155, .17, .09), (.014, .05, .012), "#C9D2E0", gloss=True, rot=(0, 0, 10)), solid("hips", (0, .205, .2), (.035, .03, .01), "#FFC933", .4, gloss=True)]
    return character([("Wiggle", "boing"), ("Shuffle", "quack"), ("Headbang", "tada")], name="Bibbo", color="#FF9F6B", categories=V, bones=chibi(.18, .37, (.2, .56), .38), face=.27,
        layers=[layer([("hips", ellipsoid((0, .24, 0), (.195, .16, .18))), ("chest", ellipsoid((0, .38, 0), (.2, .18, .185))), ("head", ellipsoid((0, .56, 0), (.205, .2, .19)))] + stalks + both("arm", lambda s: capsule((s * .16, .37, 0), (s * .265, .285, .02), .036, .034)) + both("leg", lambda s: capsule((s * .08, .15, 0), (s * .088, .06, 0), .046, .042)), "#2CCDBB", skin),
                layer(hat, "#FFB300", k=60, gloss=True), layer([("hips", ring((0, .205, 0), .176, .03, .95))], "#7A4A2A", belt, k=60), layer(hands(.048, .18, .37), "#FFFFFF", lambda p: p.where(lambda x, y, z: np.abs(x) * 0 + .006 - np.abs(y - .292), "#FF6A3D", .004)), layer(feet((.062, .05, .095)), "#E8483A", lambda p: p.where(lambda x, y, z: .018 - y, "#FFFFFF", .003))],
        solids=teeth + lamp + tools, eyes=[solid("head", (0, .585, .165), (.088, .088, .055), "#FFFFFF", nu=32, nv=22)], iris=eye("#8A4FE8", "human", .12))

# ---------------------------------------------------------------- anime

def face_paint(p, y=.0, mouth="#B2434F"):
    blush(p, .11, .575, .15, .034, "#FF8A86"); p.spot((0, .592, .2), .006, "#E8A48E", soft=.005)
    p.where(lambda x, yy, z: np.where((z > .1) & (yy < .562), .022 - np.hypot(x, (yy - .562) * 1.3), -1), mouth, .003)
def brow(x, y, z, colour, tilt): return [solid("head", (s * x, y, z), (.036, .006, .006), colour, rot=(0, s * 16, -s * tilt)) for s in (1, -1)]
def lock(pts, radii, bone="head"): return [(bone, f) for f in chain(pts, radii)]
SKIN = [("head", ellipsoid((0, .67, 0), (.19, .19, .18))), ("head", ellipsoid((0, .585, .045), (.14, .095, .125))), ("head", ellipsoid((0, .53, .07), (.06, .04, .07))), ("chest", capsule((0, .4, 0), (0, .5, 0), .045, .045))]

def hana():
    def hair(p): u = np.arctan2(p.v[:, 0], p.v[:, 2] + .02); p.c = p.c * (1 + .10 * np.sin(u * 34)[:, None]); p.where(lambda x, y, z: .016 - np.abs(y - .79 + .012 * np.sin(np.arctan2(x, z) * 16)), "#FFD3EE", .02); p.where(lambda x, y, z: .46 - y, "#8E7BFF", .12)
    def dress(p):
        p.where(lambda x, y, z: .005 - np.abs(y - .158), "#FFFFFF", .003); p.where(lambda x, y, z: np.where((z > .02) & (y > .34), .052 - np.abs(x) - (.41 - y) * .55, -1), "#FFFFFF", .003); p.where(lambda x, y, z: .012 - np.abs(y - .285), "#FF7BB0", .003)
    fringe = []
    for x0, x1, y1 in ((-.15, -.165, .60), (-.095, -.115, .665), (-.04, -.06, .69), (.015, 0, .695), (.07, .065, .68), (.12, .13, .65), (.155, .172, .59)): fringe += lock([(x0 * .7, .83, .1), (x0, .77, .165 - abs(x0) * .45), (x1, y1, .186 - abs(x1) * .62)], (.04, .036, .01))
    back = [("head", minus(ellipsoid((0, .70, -.03), (.222, .205, .2)), blob((0, .61, .2), (.165, .16, .16)), k=.01)), ("head", ellipsoid((0, .57, -.12), (.17, .13, .09)))]
    tails = []
    for s, n in ((1, "L"), (-1, "R")): tails += lock([(s * .2, .79, -.04), (s * .3, .73, -.05), (s * .33, .57, -.04), (s * .29, .42, -.01)], (.045, .07, .06, .012), "ear" + n) + lock([(s * .3, .7, -.06), (s * .36, .55, -.07), (s * .35, .45, -.05)], (.05, .045, .01), "ear" + n)
    ears = both("head", lambda s: capsule((s * .12, .86, .0), (s * .15, .97, .0), .05, .01)); ears = [("head", f) for _, f in ears]
    ties = [solid("ear" + n, (s * .222, .785, -.04), (.026, .042, .042), "#FFD34D", gloss=True) for s, n in ((1, "L"), (-1, "R"))]
    skirt = [("hips", capsule((0, .27, 0), (0, .15, 0), .085, .165))] + [("hips", ellipsoid((.155 * np.sin(t), .145, .15 * np.cos(t)), (.045, .06, .045))) for t in np.arange(12) * np.pi / 6]
    return character([("Sway", "ding"), ("Wiggle", "tada"), ("Shuffle", "airhorn")], name="Hana", color="#A0E7FF", categories=V, bones=chibi(.105, .385, (.2, .79)),
        layers=[layer(SKIN + hands(.034, .105, .385) + both("leg", lambda s: capsule((s * .06, .17, 0), (s * .065, .06, 0), .042, .036)) + both("arm", lambda s: capsule((s * .08, .385, 0), (s * .19, .3, .02), .03, .028)), "#FFE9DA", face_paint, ao=.45),
                layer(fringe + back, "#FF8CC6", hair, k=70, h=.009), layer(tails, "#FF8CC6", hair, k=55), layer(ears, "#FF8CC6", lambda p: p.where(lambda x, y, z: np.where(z > .01, .03 - np.abs(np.abs(x) - .135), -1) * (y < .95), "#FFF0F6", .01), k=60, h=.008),
                layer([("chest", ellipsoid((0, .35, 0), (.098, .095, .082)))] + both("arm", lambda s: ellipsoid((s * .105, .385, 0), (.05, .045, .045))) + skirt, "#5566E0", dress, k=45, cuts=[box((0, 0, 0), (.5, .138, .5))]),
                layer(both("foot", lambda s: ellipsoid((s * .07, .04, .02), (.05, .04, .072))) + both("foot", lambda s: capsule((s * .065, .05, 0), (s * .063, .085, 0), .044, .042)), "#FFFFFF", lambda p: p.where(lambda x, y, z: .02 - y, "#FF7BB0", .003))],
        solids=ties + brow(.08, .742, .17, "#D4589C", 6) + [solid("chest", (s * .028, .372, .085), (.03, .02, .012), "#FF4F7B", rot=(0, 0, s * 16)) for s in (1, -1)] + [solid("chest", (0, .372, .092), (.012,) * 3, "#FFD34D", gloss=True)],
        eyes=eyeballs(.078, .655, .157, .052, 18, squash=(1, 1.35, .3)), iris=eye("#7A4FE8", "anime"))

def kai():
    def hair(p): u = np.arctan2(p.v[:, 0], p.v[:, 2] + .02); p.c = p.c * (1 + .10 * np.sin(u * 34)[:, None]); p.where(lambda x, y, z: y - .9, "#5CE1FF", .12)
    def jacket(p):
        p.where(lambda x, y, z: np.where(z > 0, .004 - np.abs(x), -1), "#FFD34D", .002); p.where(lambda x, y, z: .155 - y, "#FFD34D", .003); p.where(lambda x, y, z: np.where(np.abs(x) > .11, .006 - np.abs(np.abs(x) + y - .5), -1), "#FFD34D", .003); p.where(lambda x, y, z: np.where((z > .05) & (y > .33), .03 - np.abs(x) - (.4 - y) * .3, -1), "#FFFFFF", .003)
    spikes = []
    for t, up, long in ((-2.4, .1, .2), (-1.9, .25, .19), (-1.3, .45, .17), (-.7, .75, .17), (0, 1.0, .19), (.7, .75, .18), (1.3, .45, .17), (1.9, .25, .19), (2.4, .1, .2), (3.1, .3, .2), (3.1, .8, .2)):
        d = A([np.sin(t) * (1.1 - up * .6), up, np.cos(t) * (1.1 - up * .6) * .6 - .25]); d = d / np.linalg.norm(d); c = A([0, .72, -.02]); spikes += lock([c + d * .13, c + d * .22, c + d * (.22 + long * .62)], (.085, .06, .008))
    fringe = []
    for x0, x1, y1 in ((-.14, -.18, .61), (-.08, -.125, .665), (-.02, -.05, .68), (.05, .035, .70), (.11, .12, .665), (.15, .18, .61)): fringe += lock([(x0 * .6, .84, .1), (x0, .78, .165 - abs(x0) * .45), (x1, y1, .184 - abs(x1) * .62)], (.045, .038, .008))
    cap = [("head", minus(ellipsoid((0, .71, -.03), (.212, .195, .195)), blob((0, .61, .2), (.165, .16, .16)), k=.01))]
    scarf = [("chest", ring((0, .455, .005), .085, .038, 1.05)), ("chest", capsule((.06, .44, -.08), (.1, .34, -.16), .032, .03)), ("chest", capsule((.1, .34, -.16), (.13, .22, -.2), .03, .022))]
    return character([("Aura", "boom"), ("Flex", "airhorn"), ("Shuffle", "rimshot")], name="Kai", color="#FF8A5C", categories=V, bones=chibi(.112, .385, (.2, .79)),
        layers=[layer(SKIN + hands(.038, .112, .385), "#FFE4D0", face_paint, ao=.45), layer(spikes + fringe + cap, "#2E5BFF", hair, k=70, h=.009),
                layer([("chest", ellipsoid((0, .345, 0), (.112, .1, .09))), ("hips", ellipsoid((0, .245, 0), (.116, .062, .096)))] + both("arm", lambda s: capsule((s * .085, .385, 0), (s * .19, .307, .016), .046, .044)), "#2B2D42", jacket),
                layer([("hips", ellipsoid((0, .185, 0), (.112, .055, .09)))] + both("leg", lambda s: capsule((s * .068, .18, 0), (s * .076, .08, 0), .05, .044)), "#59617A"), layer(scarf, "#E8384F", lambda p: p.where(lambda x, y, z: .012 - np.abs(np.where(z < -.15, y, 9) - .24), "#FFFFFF", .003), k=50), layer(feet((.052, .042, .085), .08), "#FFFFFF", lambda p: p.where(lambda x, y, z: .02 - y, "#E8384F", .003))],
        solids=brow(.08, .735, .172, "#2440B8", -10), eyes=eyeballs(.078, .655, .157, .049, 18, squash=(1, 1.25, .3)), iris=eye("#18B7C9", "anime", .06))

# ---------------------------------------------------------------- Christmas

def santa():
    def skin(p): blush(p, .11, .60, .17, .05, "#FF6F61"); p.spot((0, .61, .235), .02, "#FF8A78", soft=.02)
    def coat(p):
        p.where(lambda x, y, z: .024 - np.abs(y - .235), "#2A2226", .003)
    def beard(p): p.where(lambda x, y, z: np.where((z > .1) & (y < .555), .03 - np.hypot(x, (y - .553) * 1.4), -1), "#A8323E", .003)
    curls = [("head", ellipsoid((.155 * np.sin(t), .56 - .085 * np.cos(t) ** 2, .06 + .12 * np.cos(t)), (.062, .075, .05))) for t in np.linspace(-1.7, 1.7, 9)] + [("head", ellipsoid((0, .455, .14), (.075, .07, .05))), ("head", ellipsoid((.05, .48, .15), (.05, .06, .045))), ("head", ellipsoid((-.05, .48, .15), (.05, .06, .045)))]
    tash = [("head", capsule((s * .012, .583, .212), (s * .085, .562, .185), .028, .012)) for s in (1, -1)]
    hat = lock([(0, .77, -.005), (0, .86, -.03), (.06, .96, -.05), (.17, .95, -.04), (.22, .87, -.02)], (.175, .13, .075, .045, .03)); trim = [("head", ring((0, .755, .0), .175, .036, 1.0, (-6, 0, 0))), ("head", ellipsoid((.228, .84, -.015), (.044, .044, .044)))]
    cuffs = both("hand", lambda s: ellipsoid((s * .212, .292, .02), (.05, .035, .05))) + [("hips", ring((0, .135, 0), .135, .03))] + [("chest", capsule((0, .42, .13), (0, .16, .17), .022, .026))]
    return character([("Twerk", "boing"), ("Wiggle", "ding"), ("Aura", "tada")], {"Twerk": (1.0, 40, twerk)}, name="Santa Nick", color="#2FA866", categories=["FESTIVE", "VIRAL", "PALS"], bones=chibi(.13),
        layers=[layer([("head", ellipsoid((0, .65, .01), (.18, .17, .17))), ("head", ellipsoid((0, .605, .19), (.032, .03, .035)))] + both("head", lambda s: ellipsoid((s * .18, .64, 0), (.03, .04, .025)))[0:0] + [("head", ellipsoid((s * .1, .605, .12), (.06, .05, .05))) for s in (1, -1)], "#FFDCC6", skin, ao=.6),
                layer([("hips", ellipsoid((0, .215, .015), (.175, .13, .17))), ("chest", ellipsoid((0, .34, 0), (.145, .115, .125)))] + both("arm", lambda s: capsule((s * .1, .375, 0), (s * .2, .298, .016), .058, .052)) + both("leg", lambda s: capsule((s * .082, .16, 0), (s * .088, .08, 0), .056, .052)), "#D92636", coat, fur=.25),
                layer(curls + tash, "#FFFFFF", beard, fur=1.1, k=46), layer(hat, "#D92636", k=40, fur=.25), layer(trim + cuffs, "#FFFFFF", fur=1.2, k=50), layer(hands(.046, .13), "#2A2226"), layer(feet((.06, .05, .095)) + both("foot", lambda s: capsule((s * .09, .05, 0), (s * .09, .09, 0), .056, .054)), "#2A2226", gloss=True)],
        solids=[solid("hips", (0, .235, .186), (.036, .03, .01), "#FFC933", .4, gloss=True), solid("hips", (0, .235, .192), (.02, .015, .008), "#2A2226", .4)] + [solid("head", (s * .075, .728, .165), (.036, .012, .014), "#FFFFFF", rot=(0, s * 16, -s * 8)) for s in (1, -1)],
        eyes=eyeballs(.07, .672, .162, .034, 14, squash=(1, 1.15, .5)), iris=eye("#4A7BC8", "cute"))

def twerk(t):
    u = S(t, 3); return {**life(t), "hips": (26 + 15 * u, 0, 5 * S(t)), "chest": (6 - 13 * u, 0, 0), "head": (-30 - 2 * u, 0, 5 * S(t)), "legL": (-30 - 12 * u, 0, 8), "legR": (-30 - 12 * u, 0, -8), "footL": (8, 0, 0), "footR": (8, 0, 0), "armL": (-48, 0, 12), "armR": (-48, 0, -12), "handL": (-30, 0, 0), "handR": (-30, 0, 0)}, (.015 * S(t), -.025, -.01)

def pinecone():
    def green(p):
        p.c = p.c * (.82 + .36 * np.clip((p.v[:, 1] - .15) / .8, 0, 1))[:, None]; p.where(lambda x, y, z: p.n[:, 1] * .05 - .022, "#FFFFFF", .012)
    tiers = []
    for y, r, h, bone in ((.22, .27, .2, "hips"), (.38, .235, .2, "chest"), (.56, .195, .19, "head"), (.73, .15, .19, "head"), (.88, .095, .17, "head")):
        tiers += [(bone, capsule((0, y + h * .75, 0), (0, y + h * .2, 0), .03, r * .62))] + [(bone, capsule((r * .45 * np.sin(t), y + h * .32, r * .45 * np.cos(t)), (r * np.sin(t), y, r * np.cos(t)), r * .26, .02)) for t in np.arange(11) * 2 * np.pi / 11 + y * 7]
    c = ["#FF3B4E", "#FFC933", "#4FA8FF", "#FF7BD0", "#FFFFFF"]; balls = []
    for i, (t, y, r, b) in enumerate(((.75, .25, .25, "hips"), (-.8, .24, .25, "hips"), (0, .22, .255, "hips"), (2.2, .25, .25, "hips"), (-2.3, .24, .25, "hips"), (1.15, .42, .2, "chest"), (-1.2, .41, .205, "chest"), (2.9, .42, .2, "chest"), (1.3, .6, .17, "head"), (-1.35, .59, .17, "head"), (2.6, .62, .16, "head"), (-2.4, .6, .17, "head"), (.8, .79, .125, "head"), (-.9, .78, .125, "head"), (3.0, .8, .12, "head"))): balls.append(solid(b, (r * np.sin(t), y, r * np.cos(t)), (.031,) * 3, c[i % 5], gloss=True, nu=16, nv=12))
    star = [solid("head", (.05 * np.sin(t), 1.1 + .05 * np.cos(t), 0), (.024, .052, .02), "#FFD21F", rot=(0, 0, -np.degrees(t)), taper=.95, gloss=True) for t in np.arange(5) * 2 * np.pi / 5] + [solid("head", (0, 1.1, 0), (.04, .04, .026), "#FFD21F", gloss=True)]
    mouth = [solid("head", (0, .525, .19), (.05, .034, .02), "#5A1626"), solid("head", (0, .512, .203), (.03, .016, .012), "#FF6F80")]
    return character([("Wiggle", "ding"), ("Shuffle", "boing"), ("Headbang", "tada")], name="Piney", color="#E8505B", categories=["FESTIVE", "VIRAL", "PALS"], bones=chibi(.2, .36, (.15, .8), .5), target=17000,
        layers=[layer(tiers, "#1F9A50", green, fur=1.9, k=60, h=.010), layer(both("arm", lambda s: capsule((s * .12, .36, .02), (s * .285, .275, .05), .026, .024)) + both("leg", lambda s: capsule((s * .07, .22, 0), (s * .075, .06, 0), .04, .036)), "#8A5A34", fur=.8),
                layer(both("hand", lambda s: ellipsoid((s * .31, .255, .06), (.05, .05, .046))) + both("hand", lambda s: capsule((s * .29, .265, .09), (s * .275, .25, .115), .02, .017)), "#E8384F"), layer(feet((.068, .05, .095)), "#E8384F", lambda p: p.where(lambda x, y, z: .02 - y, "#FFFFFF", .003))],
        solids=balls + star + mouth, eyes=eyeballs(.068, .63, .165, .055, 10, -12), iris=eye("#7A4A22", "human", 0, (0, .02)))

def ginger():
    def biscuit(p):
        n = .5 * np.clip(p.n[:, 2], -1, 1); p.c = p.c * (1.0 + .10 * (np.abs(p.n[:, 2:3]) - .6)); blush(p, .13, .61, .08, .04, "#FF8C6B"); ice = "#FFFDF6"
        front = lambda f: lambda x, y, z: np.where(z > .02, f(x, y), -1)
        p.where(front(lambda x, y: np.where(y < .59, .0075 - np.abs(np.hypot(x, (y - .60) * 1.15) - .075), -1)), ice, .003)
        for y0, hi in ((.125, .16), ): p.where(front(lambda x, y: .0075 - np.abs(y - .125 - .012 * np.sin(x * 130))), ice, .003)
        p.where(front(lambda x, y: np.where(np.abs(x) > .12, .0075 - np.abs(np.abs(x) - .222 - .01 * np.sin(y * 130)), -1) * (y < .45)), ice, .003)
        p.where(front(lambda x, y: np.where(y > .70, .0075 - np.abs(np.hypot(x, y - .665) - .165 - .012 * np.sin(np.arctan2(x, y - .665) * 18)), -1)), ice, .003)
    flat = lambda c, r: ellipsoid(c, r); z = .062
    shapes = [("head", flat((0, .665, 0), (.205, .2, .09))), ("chest", flat((0, .36, 0), (.13, .12, z + .015))), ("hips", flat((0, .24, 0), (.13, .1, z + .015)))] + both("arm", lambda s: capsule((s * .09, .375, 0), (s * .2, .3, .01), .06, .058)) + both("hand", lambda s: flat((s * .235, .275, .012), (.066, .064, .055))) + both("leg", lambda s: capsule((s * .08, .18, 0), (s * .092, .08, 0), .06, .056)) + both("foot", lambda s: flat((s * .096, .055, .012), (.07, .055, .066)))
    sweets = [solid("chest", (0, .385, .085), (.024, .024, .014), "#FF3B4E", gloss=True), solid("chest", (0, .31, .09), (.024, .024, .014), "#36C26A", gloss=True), solid("hips", (0, .235, .088), (.024, .024, .014), "#4FA8FF", gloss=True)]
    bow = [("chest", blob((s * .06, .465, .075), (.06, .038, .024), (0, 0, s * 12))) for s in (1, -1)] + [("chest", ellipsoid((0, .465, .085), (.022, .024, .022)))]
    return character([("Shuffle", "boing"), ("Wiggle", "quack"), ("Sway", "ding")], name="Ginger", color="#B83A4B", categories=["FESTIVE", "VIRAL", "PALS"], bones=chibi(.115),
        layers=[layer(shapes, "#C9793B", biscuit, fur=.18, k=38, h=.009), layer(bow, "#2FA866", lambda p: p.where(lambda x, y, z: .006 - np.abs((x * 22 + y * 8) % 1 - .5) * .03, "#FFFFFF", .004), k=60, h=.007)],
        solids=sweets + [solid("head", (0, .63, .092), (.018, .014, .012), "#FF3B4E", gloss=True)], eyes=eyeballs(.075, .688, .078, .042, 4, squash=(1, 1.12, .4)), iris=eye("#5A3418", "cute"))

# ---------------------------------------------------------------- the electric car

def volt():
    """Faces +Z, 1.5 long. Every move is made for wheels."""
    W, R, AX, AZ = .30, .112, .285, .47; knots = [(-.78, .20), (-.74, .315), (-.55, .345), (-.32, .395), (-.08, .425), (.10, .41), (.36, .315), (.60, .265), (.72, .225), (.78, .16)]
    from scipy.interpolate import PchipInterpolator
    zs = np.linspace(-.78, .78, 160); ys = PchipInterpolator(*A(knots).T)(zs)
    def shell(p):
        x, y, z = np.abs(p[..., 0]), p[..., 1], p[..., 2]; top = np.interp(z, zs, ys); side = W * (1 - .16 * np.clip((np.abs(z) - .45) / .33, 0, 1) ** 2) - np.clip(y - .235, 0, 1) * .62 - .02 * np.clip(.16 - y, 0, 1) + .012 * np.exp(-((np.abs(z) - AZ) / .13) ** 2)
        r = .045; q = np.stack([x - side + r, np.maximum((y - top) * .93, .08 - y) + r, np.abs(z) - .765 + r], -1); return np.linalg.norm(np.maximum(q, 0), axis=-1) + np.minimum(q.max(-1), 0) - r
    wells = [lambda p, s=s, z=z: np.maximum(np.hypot(p[..., 1] - R, p[..., 2] - z) - R - .012, AX - .085 - s * p[..., 0]) for s in (1, -1) for z in (AZ, -AZ)]
    def lacquer(p):
        glass = "#11151F"
        p.where(lambda x, y, z: np.where((z > .12) & (z < .40), np.minimum(y - .302, .215 - np.abs(x)), -1), glass, .003)
        p.where(lambda x, y, z: np.where((z > -.50) & (z <= .125), np.minimum(y - .372, .19 - np.abs(x)), -1), glass, .003)
        p.where(lambda x, y, z: np.where((z > -.42) & (z < .29) & (np.abs(x) > .12), np.minimum(y - .288, np.interp(z, zs, ys) - .018 - y), -1), glass, .003)
        p.where(lambda x, y, z: np.where(np.abs(x) > .2, np.where((y > .12) & (y < .37), .0022 - np.abs(z - .20 + .1 * (y - .25)), -1), -1), "#7A1020", .002); p.where(lambda x, y, z: np.where(np.abs(x) > .2, np.where((y > .12) & (y < .37), .0022 - np.abs(z + .17), -1), -1), "#7A1020", .002)
        p.where(lambda x, y, z: np.where(np.abs(x) > .2, .006 - np.abs(y - .255), -1) * (np.abs(z + .05) < .06), "#2A0810", .002)
        p.where(lambda x, y, z: .112 - y, "#1B1D26", .003); p.where(lambda x, y, z: np.where(z > .7, np.minimum(.145 - y, .2 - np.abs(x)), -1), "#1B1D26", .003); p.where(lambda x, y, z: np.where(z < -.7, np.minimum(.165 - y, .22 - np.abs(x)), -1), "#1B1D26", .003)
    lights = [solid("body", (s * .205, .198, .722), (.07, .010, .022), "#F4FBFF", .5, rot=(8, s * 24, -s * 5), gloss=True) for s in (1, -1)] + [solid("body", (0, .268, -.748), (.235, .009, .012), "#FF2438", .4, gloss=True)] + [solid("body", (s * .275, .335, .205), (.036, .019, .024), "#C9162C", .7, gloss=True) for s in (1, -1)] + [solid("body", (0, .333, -.715), (.2, .006, .035), "#11151F", .5, rot=(-6, 0, 0), gloss=True)]
    wheels = []
    for n, s, z in (("wFL", 1, AZ), ("wFR", -1, AZ), ("wBL", 1, -AZ), ("wBR", -1, -AZ)):
        wheels += [solid(n, (s * (AX - .03), R, z), (R, .042, R), "#17181D", .42, rot=(0, 0, 90), nu=40, nv=14), solid(n, (s * (AX - .002), R, z), (R * .74, .022, R * .74), "#3A3F4B", .5, rot=(0, 0, 90), gloss=True, nu=32, nv=10)]
        wheels += [solid(n, (s * (AX + .017), R + .042 * np.cos(t), z + .042 * np.sin(t)), (.006, .042, .012), "#DDE3EE", .6, rot=(np.degrees(t), 0, 0), gloss=True, nu=10, nv=8) for t in np.arange(5) * 2 * np.pi / 5] + [solid(n, (s * (AX + .02), R, z), (.008, .017, .017), "#FFC933", gloss=True, nu=14, nv=10)]
    bones = {"body": (None, (0, .13, 0)), "wFL": ("body", (AX, R, AZ)), "wFR": ("body", (-AX, R, AZ)), "wBL": ("body", (AX, R, -AZ)), "wBR": ("body", (-AX, R, -AZ))}
    roll = lambda t, n: {w: (360 * n * t, 0, 0) for w in ("wFL", "wFR", "wBL", "wBR")}; ease = lambda t: t * t * (3 - 2 * t)
    clips = {"Idle": (1.6, 24, lambda t: ({"body": (.35 * S(t, 2), 0, 0)}, (0, .002 * S(t, 4), 0))), "Walk": (.8, 24, lambda t: ({**roll(t, 1), "body": (-.6, 0, .6 * S(t))}, (0, .003 * S(t, 2), 0))), "Run": (.5, 30, lambda t: ({**roll(t, 2), "body": (-1.6, 0, 1.0 * S(t))}, (0, .004 * S(t, 2), 0))),
             "Donut": (1.8, 90, lambda t: ({**roll(t, 4), "body": (0, 360 * ease(t), -5 * np.sin(np.pi * t))}, (.16 * np.sin(2 * np.pi * ease(t)), 0, .16 * (np.cos(2 * np.pi * ease(t)) - 1)))),
             "Drift": (2.2, 90, lambda t: ({**roll(t, 5), "body": (0, 48 * np.sin(2 * np.pi * t) * np.sin(np.pi * t), 5 * np.sin(2 * np.pi * t))}, (.26 * np.sin(2 * np.pi * t) * np.sin(np.pi * t), 0, 0))),
             "Backflip": (1.4, 60, lambda t: ({**roll(t, 3), "body": (-360 * ease(ramp(t, .2, .8)), 0, 0)}, (0, .62 * 4 * ramp(t, .15, .85) * (1 - ramp(t, .15, .85)), 0))),
             "Bounce": (1.2, 48, lambda t: ({"body": (7 * S(t, 2), 0, 5 * S(t, 4))}, (0, .05 * abs(S(t, 2)), 0)))}
    body = layer([("body", shell)], "#D81F36", lacquer, gloss=True, cuts=wells, k=200, h=.009); body["bounds"] = (A([-.4, .03, -.82]), A([.4, .5, .82]))
    return dict(name="Volt GT", color="#FFC83D", categories=["VIRAL", "RIDES"], bones=bones, layers=[body], solids=lights + wheels, all_clips=clips, clips={}, moves=[("Donut", "airhorn"), ("Drift", "scratch"), ("Backflip", "boom"), ("Bounce", "boing")], target=12000, face=.0)

CAST = dict(bananacat=bananacat, babbar=babbar, bibbo=bibbo, volt=volt, snowy=snowy, hana=hana, santa=santa, kaju=kaju, kai=kai, piney=pinecone, ginger=ginger)
