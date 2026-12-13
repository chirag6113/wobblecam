"""The welcome pictures: people using the app at home, with friends, and at Christmas. Everyone in them is made up.

    python tools/people.py [couple friends family]

Builds each person with the studio, then has Blender (onboarding_blender.py) light and photograph the scenes into res/drawable-nodpi.
"""
import subprocess, sys, tempfile
from pathlib import Path
import numpy as np
import studio
from parts import A, both, capsule, ellipsoid, rgb, solid
from studio import blob, box, eye, layer, minus, ring, spline
from cast import blush, lock

ROOT = Path(__file__).parent.parent
TALL = dict(hips=.44, chest=.56, neck=.755, shoulder=(.112, .695), arm=.172, head=.925)

def bones():
    sx, sy = TALL["shoulder"]; a = TALL["arm"]; b = {"hips": (None, (0, TALL["hips"], 0)), "chest": ("hips", (0, TALL["chest"], 0)), "head": ("chest", (0, TALL["neck"], 0))}
    for s, x in (("L", 1), ("R", -1)): b |= {"arm" + s: ("chest", (x * sx, sy, 0)), "hand" + s: ("arm" + s, (x * (sx + a), sy - a, 0)), "leg" + s: ("hips", (x * .058, .43, 0)), "foot" + s: ("leg" + s, (x * .064, .05, 0))}
    return b

def person(name, pose, skin, hair, style, top, bottom, sleeve=.5, dress=False, beard=False, glasses=False, shoes="#FFFFFF", laugh=True, stripe=None, kid=False, iris="#4A2C1A"):
    sx, sy = TALL["shoulder"]; a = TALL["arm"]; hy = TALL["head"]; W, H, D = (.128, .142, .130) if not kid else (.142, .150, .142)
    along = lambda s, t, z=0: (s * (sx + a * t), sy - a * t, z)
    def face(p):
        blush(p, .072, hy - .038, .1, .03, "#F0705E")
        m = lambda f: lambda x, y, z: np.where(z > .06, f(x, y), -1); my = hy - .058
        if laugh:
            p.where(m(lambda x, y: np.where(y < my, .043 - np.hypot(x, (y - my) * 1.25), -1)), "#7A1F2E", .002); p.where(m(lambda x, y: np.where((y < my) & (y > my - .011), .039 - np.abs(x), -1)), "#FFFFFF", .002); p.where(m(lambda x, y: np.where(y < my - .016, .02 - np.hypot(x, (y - my + .032) * 1.3), -1)), "#F27A86", .002)
        else: p.where(m(lambda x, y: np.where(np.abs(x) < .036, .0032 - np.abs(y - my + .006 - 7 * x * x), -1)), "#7A2F35", .002)
        if beard: p.where(lambda x, y, z: np.where((z > -.02) & (y > .76) & (np.abs(x) < .17), np.minimum(hy - .03 - y, np.maximum(np.hypot(x * .9, (y - my + .004) * 1.2) - .05, -1)) - .0, -1), hair, .012)
    body = [("head", ellipsoid((0, hy, 0), (W, H, D))), ("head", ellipsoid((0, hy - .062, .022), (W * .78, .078, D * .78))), ("head", ellipsoid((0, hy - .012, D + .001), (.0135, .016, .015))), ("chest", capsule((0, .70, -.004), (0, .80, -.002), .038, .036))] + [("head", ellipsoid((s * W, hy - .012, -.005), (.018, .028, .02))) for s in (1, -1)]
    body += both("arm", lambda s: capsule(along(s, .1), along(s, 1), .034, .025)) + both("hand", lambda s: ellipsoid(along(s, 1.1), (.028, .03, .023))) + [("hand" + n, capsule(along(s, 1.14, z), along(s, 1.3, z * 1.15), .0105, .0085)) for s, n in ((1, "L"), (-1, "R")) for z in (-.016, -.005, .006, .016)] + both("hand", lambda s: capsule(along(s, 1.05, .018), along(s, 1.16, .038), .0105, .009)) + both("leg", lambda s: capsule((s * .06, .30, 0), (s * .064, .06, 0), .04, .028))
    shirt = [("chest", ellipsoid((0, .635, 0), (.122 if not dress else .108, .095, .078))), ("hips", capsule((0, .48, 0), (0, .58, 0), .092 if not dress else .08, .086 if not dress else .072)), ("chest", ring((0, .735, -.002), .046, .012))] + both("arm", lambda s: capsule(along(s, -.12), along(s, sleeve), .05, .042))
    if dress: shirt += [("hips", capsule((0, .50, 0), (0, .30, 0), .085, .135))] + [("hips", ellipsoid((.115 * np.sin(t), .275, .11 * np.cos(t)), (.045, .05, .045))) for t in np.arange(11) * 2 * np.pi / 11]
    def cloth(p):
        if stripe: p.where(lambda x, y, z: np.where(y < .66, .011 - np.abs(y - .60), -1), stripe, .002); p.where(lambda x, y, z: np.where(y < .66, .011 - np.abs(y - .555), -1), stripe, .002)
        if dress: p.where(lambda x, y, z: .01 - np.abs(y - .262), "#FFFFFF", .003); p.where(lambda x, y, z: .009 - np.abs(y - .495), "#FFFFFF", .003)
    layers = [layer(body, skin, face, ao=.5, k=70, h=.0085), layer(shirt, top, cloth, k=52, h=.0095, cuts=[box((0, 0, 0), (.6, .252, .6))] if dress else [])]
    layers.append(layer([("hips", ellipsoid((0, .435, 0), (.104, .07, .084)))] + both("leg", lambda s: capsule((s * .058, .42, 0), (s * .064, .085 if not dress else .2, 0), .057, .041)), bottom, k=60, h=.0095))
    layers.append(layer(both("foot", lambda s: ellipsoid((s * .068, .032, .028), (.04, .032, .076))) + both("foot", lambda s: capsule((s * .065, .05, -.01), (s * .064, .085, -.005), .036, .034)), shoes, lambda p: p.where(lambda x, y, z: .014 - y, "#FFFFFF" if shoes != "#FFFFFF" else "#C9C6D6", .002), h=.0085))
    top_ = [("head", minus(ellipsoid((0, hy + .012, -.012), (W + .016, H + .018, D + .014)), blob((0, hy - .055, .15), (W * .93, .128, .135)), k=.008))]
    sweep = lambda x0, x1, y1, r=.034: lock([(x0 * .5, hy + H * .86, .055), (x0, hy + H * .62, D * .86 - abs(x0) * .3), (x1, hy + y1, D * .98 - abs(x1) * .45)], (r, r * .85, .008))
    if style == "short": h = top_ + [("head", capsule((x, hy + H * .82, .04), (x + .035, hy + H * 1.14, .062), .042, .014)) for x in (-.085, -.045, 0, .04, .075)] + sweep(-.07, -.10, .075) + sweep(.02, -.03, .085) + sweep(.08, .105, .07)
    elif style == "long":
        h = top_ + [("head", ellipsoid((0, hy - .07, -.07), (W * 1.0, .15, .07)))] + sweep(.02, -.1, .055, .038) + sweep(.03, .105, .05, .038)
        for s in (1, -1): h += [("head", f) for f in spline([(s * W * .85, hy + .05, .03), (s * (W + .012), hy - .07, .02), (s * (W + .0), hy - .19, .03), (s * (W - .02), hy - .27, .05)], [.035, .04, .036, .012])]
    elif style == "pony": h = top_ + sweep(-.02, -.11, .07, .036) + sweep(0, .1, .065, .036) + [("head", f) for f in spline([(0, hy + .08, -.11), (0, hy + .10, -.2), (0, hy - .02, -.26), (.01, hy - .14, -.23)], [.04, .052, .05, .012])]
    elif style == "pigtails":
        h = top_ + sweep(-.05, -.09, .06) + sweep(0, 0, .065) + sweep(.05, .09, .06)
        for s in (1, -1): h += [("head", f) for f in spline([(s * (W - .01), hy + .05, -.03), (s * (W + .07), hy + .04, -.04), (s * (W + .085), hy - .06, -.03), (s * (W + .06), hy - .13, -.02)], [.03, .045, .04, .01])]
    elif style == "curly": rnd = np.random.default_rng(3); h = top_ + [("head", ellipsoid((.115 * np.sin(t) * np.cos(u), hy + .05 + .12 * np.sin(u), -.01 + .115 * np.cos(t) * np.cos(u)), (.042,) * 3)) for t, u in zip(np.linspace(0, 40, 34), np.linspace(.25, 1.45, 34)) if not (np.cos(t) > .45 and u < .6)]
    strands = lambda p: setattr(p, "c", p.c * (1 + .16 * np.sin(np.arctan2(p.v[:, 0], p.v[:, 2] + .02) * 42)[:, None]))
    layers.append(layer(h, hair, strands if style != "curly" else None, k=85, h=.0075))
    ez = D * .9; eyes = [solid("head", (s * .048, hy + .012, ez), (.0245, .0285, .011), "#FFFFFF", rot=(0, s * 20, 0), nu=28, nv=18) for s in (1, -1)]
    s_ = [solid("head", (s * .049, hy + .058, ez + .004), (.024, .0048, .006), hair, rot=(0, s * 20, -s * 7)) for s in (1, -1)]
    if glasses: s_ += [solid("head", (s * .05 + .034 * np.cos(t), hy + .01 + .034 * np.sin(t), ez + .022 - abs(s * .05 + .034 * np.cos(t)) * .25), (.0045,) * 3, "#2A2430", nu=8, nv=6) for s in (1, -1) for t in np.arange(26) * 2 * np.pi / 26] + [solid("head", (0, hy + .014, ez + .022), (.014, .003, .003), "#2A2430")]
    clips = {"Idle": (1.0, 2, lambda t: (pose, (0, 0, 0)))}
    return dict(name=name, color="#FFFFFF", categories=["PALS"], hot=False, order=0, bones=bones(), layers=layers, solids=s_, eyes=eyes, iris=eye(iris, "cute", .04), all_clips=clips, clips={}, moves=[("Idle", None)], target=26000, legs=0, size=1536)

# arm: x swings forward (minus), z lifts sideways (plus for the left, minus for the right); elbow: x bends forward
HOLD = dict(armL=(-82, 0, -34), elbowL=(-26, 0, -6), armR=(-82, 0, 34), elbowR=(-26, 0, 6), head=(4, 0, 5), legL=(0, 0, 3), legR=(6, 0, -3))
PEOPLE = dict(
    riya=lambda: person("Riya", HOLD | dict(hips=(0, 0, 2)), "#D59A72", "#231815", "long", "#FFC233", "#FFC233", dress=True, shoes="#F0566A"),
    arjun=lambda: person("Arjun", dict(armR=(-30, 0, -100), elbowR=(0, 0, -16), armL=(-18, 0, -14), elbowL=(-50, 0, 0), chest=(0, 0, -5), head=(-4, 0, -8), legL=(0, 0, 5), legR=(0, 0, -6)), "#C5865C", "#1E1613", "short", "#2FA39A", "#33406B", stripe="#FFFFFF"),
    dev=lambda: person("Dev", dict(armL=(-12, 0, 98), elbowL=(0, 0, 12), armR=(-10, 0, -50), elbowR=(0, 0, -62), hips=(0, 0, 7), chest=(0, 0, -8), head=(0, 0, 10), legL=(-38, 0, 8), legR=(0, 0, -8)), "#B57850", "#1B1412", "curly", "#FF6A4D", "#3A4468", sleeve=.95),
    meera=lambda: person("Meera", dict(armL=(-10, 0, 52), elbowL=(0, 0, 60), armR=(-12, 0, -98), elbowR=(0, 0, -12), hips=(0, 0, -7), chest=(0, 0, 8), head=(0, 0, -10), legR=(-36, 0, -8), legL=(0, 0, 8)), "#DDA57E", "#2A1A16", "pony", "#FF7FB2", "#4C66C9", stripe="#FFFFFF"),
    papa=lambda: person("Papa", HOLD | dict(head=(6, 0, -4)), "#BD8159", "#231A18", "short", "#2E8B62", "#4A4152", sleeve=.95, beard=True, glasses=True, laugh=False, shoes="#6B3A2A"),
    anu=lambda: person("Anu", dict(armL=(-10, 0, 96), elbowL=(0, 0, 8), armR=(-10, 0, -96), elbowR=(0, 0, -8), hips=(0, 0, -5), head=(-4, 0, 6), legL=(-30, 0, 10), legR=(0, 0, -8)), "#D79C76", "#241916", "pigtails", "#E8465A", "#E8465A", dress=True, kid=True),
)
SCENES = dict(couple=["riya", "arjun"], friends=["dev", "meera"], family=["papa", "anu"])

if __name__ == "__main__":
    out = Path(tempfile.gettempdir()) / "wobble-people"; studio.ASSETS = out; res = ROOT / "app/src/main/res/drawable-nodpi"; res.mkdir(exist_ok=True); args = sys.argv[1:]; quick = "--quick" in args; redo = "--redo" in args; args = [a for a in args if a[:2] != "--"]
    for scene in args or SCENES:
        for who in SCENES[scene]:
            if redo or not (out / who / "model.glb").exists(): studio.build(who, PEOPLE[who](), quality=92)
        png = out / f"{scene}.png"
        r = subprocess.run([studio.blender(), "-b", "--factory-startup", "-P", str(Path(__file__).with_name("onboarding_blender.py")), "--", scene, str(out), str(ROOT / "app/src/main/assets/characters"), str(png), "1" if quick else "0"], capture_output=True, text=True)
        if not png.exists() or "Traceback" in r.stdout + r.stderr: raise SystemExit((r.stdout + r.stderr)[-3000:])
        im = studio.Image.open(png).convert("RGB"); im.save(res / f"welcome_{scene}.webp", quality=86, method=6); print(scene, im.size, (res / f"welcome_{scene}.webp").stat().st_size // 1024, "KB", flush=True)
