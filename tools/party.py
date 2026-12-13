"""Christmas Party: five of our own characters and their presents in one model, each with its own part in every move.

    python tools/party.py

Every character is built again a little lighter (studio.py), with all clips the same length, then the files are joined.
Each one stands on its own "Place" node, so a move can also send it somewhere, like round the tree in Conga.
"""
import json, struct, tempfile
from pathlib import Path
import numpy as np
from parts import (A, ASSETS, STANDARD, File, S, aura, clap, flip, gait, headbang, jump, quat, ramp, rigid, shuffle, smooth, solid, spin, sway, wave, wiggle, alive, groove, stride)
from cast import CAST, twerk
from cast2 import CAST2, waddle
import studio

CID = "party"; ORDER = 6
#          id        place on the floor, size, turn, triangles, texture
CREW = [("piney", (0, -.40), 1.22, 0, 10500, 768), ("santa", (-.47, .02), .90, 9, 8000, 768), ("jingle", (.47, .02), .84, -9, 7000, 512),
        ("ginger", (-.19, .40), .62, 4, 6000, 512), ("pengu", (.19, .40), .62, -4, 6000, 512)]
GIFTS = [((-.70, .36), .105, "#E8384F", "#FFD34D", 18), ((.71, .34), .115, "#3F7BFF", "#FFFFFF", -14), ((-.50, .56), .07, "#8E5BFF", "#FFD34D", 40), ((.50, .58), .075, "#2FA866", "#FF3B4E", 30)]

def again(fn, times, start=0.0): return lambda t: fn((t * times + start) % 1)
def part(fn, a, b): return lambda t: fn(float(ramp(t, a, b)))
def mirrored(fn):
    """The same move with left and right swapped."""
    swap = lambda n: n[:-1] + {"L": "R", "R": "L"}[n[-1]] if n[-1] in "LR" else n
    return lambda t: (lambda p, o: ({swap(b): (x, -y, -z) for b, (x, y, z) in p.items()}, (-o[0], o[1], o[2])))(*fn(t))
def conga(t):
    """Hands out to the one in front, and a kick on every fourth step."""
    p, o = stride(t * 2 % 1); kick = max(0, S(t)) ** 2; p = dict(p); p |= {"armL": (-78, 0, 6), "armR": (-78, 0, -6), "elbowL": (-8, 0, 0), "elbowR": (-8, 0, 0)}
    side = p["hips"]; p["hips"] = (side[0], side[1], side[2] + 8 * S(t)); p["legL"] = (p["legL"][0], 0, 34 * kick); return p, o

def clips(i):
    """What character number i does in each clip: name -> seconds, frames, pose."""
    late = i / 5; tree = i == 0; swap = mirrored if i % 2 else (lambda f: f)
    party = [again(wiggle, 4), again(twerk, 4), again(clap, 4), again(shuffle, 5), again(waddle, 4)][i]
    show = {2: part(flip, 0, .62), 4: part(flip, .36, .98)}.get(i, again(clap, 2))
    return {"Idle": (5.2, 72, lambda t: alive((t + late) % 1)), "Walk": (.8, 20, again(stride, 1, .5 * (i % 2))), "Run": (.48, 16, again(gait(48, 16, .045, 50), 1, .5 * (i % 2))),
            "Party": (4.4, 132, party), "Conga": (6.4, 160, again(sway, 4) if tree else again(conga, 4)), "Dance": (7.2, 150, groove), "Sway": (3.0, 60, again(sway, 2)),
            "Wave": (1.6, 36, swap(wave)), "Jump": (1.9, 56, part(jump, late * .52, late * .52 + .55)), "Spin": (1.6, 48, part(spin, late * .5, late * .5 + .58)), "Backflip": (2.2, 66, show)}

# ---------------------------------------------------------------- where everyone stands

RING, SECONDS = .64, 6.4
def circle(k, t): a = 2 * np.pi * (k / 8 + t); return (RING * np.sin(a), 0, RING * np.cos(a)), np.degrees(a) + 90
LINE = {"ginger": 7.1, "santa": 6.0, "pengu": 1.1, "jingle": 2.2}  # eighths of the circle, close to where each one starts
GIFT_LINE = (5.1, 3.1, 4.4, 3.75)

def bow_box(r, paper, ribbon):
    n = [solid("x", (0, r, 0), (r, r * .92, r), paper, .16, nu=20, nv=14), solid("x", (0, r * 1.72, 0), (r * 1.09, r * .2, r * 1.09), paper, .16, nu=20, nv=10)]
    n += [solid("x", (0, r * .98, 0), (r * .2, r * .97, r * 1.12), ribbon, .16, gloss=True, nu=16, nv=10), solid("x", (0, r * .98, 0), (r * 1.12, r * .97, r * .2), ribbon, .16, gloss=True, nu=16, nv=10)]
    n += [solid("x", (s * r * .42, r * 2.16, 0), (r * .42, r * .25, r * .2), ribbon, gloss=True, rot=(0, 0, s * 24), nu=14, nv=10) for s in (1, -1)] + [solid("x", (0, r * 2.06, 0), (r * .17, r * .17, r * .17), ribbon, gloss=True, nu=12, nv=8)]
    return rigid(n, ["x"])

# ---------------------------------------------------------------- joining the files

def read(path):
    b = path.read_bytes(); n = struct.unpack_from("<I", b, 12)[0]; return json.loads(b[20:20 + n]), b[28 + n:]

def join(crew):
    g = File(); doc = {k: [] for k in ("nodes", "skins", "meshes", "images", "textures", "materials")}; tops = []; tracks = {}
    for (cid, (x, z), size, turn, *_), (d, data) in crew:
        while len(g.bin) % 4: g.bin.append(0)
        start, view, acc = len(g.bin), len(g.views), len(g.acc); g.bin += data
        at = {k: len(doc[k]) for k in doc}
        g.views += [v | {"byteOffset": v["byteOffset"] + start} for v in d["bufferViews"]]; g.acc += [a | {"bufferView": a["bufferView"] + view} for a in d["accessors"]]
        doc["nodes"] += [n | ({"children": [k + at["nodes"] for k in n["children"]]} if "children" in n else {}) | ({"mesh": at["meshes"], "skin": at["skins"]} if "mesh" in n else {}) for n in d["nodes"]]
        doc["skins"] += [{"joints": [j + at["nodes"] for j in s["joints"]], "skeleton": at["nodes"], "inverseBindMatrices": s["inverseBindMatrices"] + acc} for s in d["skins"]]
        doc["images"] += [i | {"bufferView": i["bufferView"] + view} for i in d["images"]]; doc["textures"] += [{"source": t["source"] + at["images"]} for t in d["textures"]]
        for m in d["materials"]:
            p = dict(m["pbrMetallicRoughness"])
            if "baseColorTexture" in p: p["baseColorTexture"] = {"index": p["baseColorTexture"]["index"] + at["textures"]}
            doc["materials"].append({"name": m["name"], "pbrMetallicRoughness": p})
        doc["meshes"] += [{"name": m["name"], "primitives": [{"attributes": {k: v + acc for k, v in p["attributes"].items()}, "indices": p["indices"] + acc, "material": p["material"] + at["materials"]} for p in m["primitives"]]} for m in d["meshes"]]
        for a in d["animations"]: tracks.setdefault(a["name"], []).extend((c["target"]["node"] + at["nodes"], c["target"]["path"], a["samplers"][c["sampler"]]["input"] + acc, a["samplers"][c["sampler"]]["output"] + acc) for c in a["channels"])
        body = [at["nodes"] + k for k in d["scenes"][0]["nodes"]]; place = len(doc["nodes"])
        doc["nodes"].append({"name": "Place " + cid, "translation": [x, 0, z], "rotation": quat(0, turn, 0).tolist(), "scale": [size] * 3, "children": body[:1]}); tops += [place] + body[1:]
    times = {}
    def track(clip, seconds, keys, node, path, values):
        if (clip, keys) not in times: times[clip, keys] = g.add(np.linspace(0, seconds, keys + 1), "SCALAR", bounds=True)
        tracks[clip].append((node, path, times[clip, keys], g.add(A(values), "VEC4" if path == "rotation" else "VEC3")))
    def turns(angles):
        q = A([quat(0, a, 0) for a in angles])
        for k in range(1, len(q)):
            if q[k] @ q[k - 1] < 0: q[k] *= -1
        return q
    ts = np.linspace(0, 1, 97); place = lambda cid: next(i for i, n in enumerate(doc["nodes"]) if n["name"] == "Place " + cid)
    for cid, k in LINE.items():
        way = [circle(k, t) for t in ts]; track("Conga", SECONDS, 96, place(cid), "translation", [p for p, _ in way]); track("Conga", SECONDS, 96, place(cid), "rotation", turns([a for _, a in way]))
    track("Conga", SECONDS, 96, place("piney"), "translation", [(0, 0, 0)] * 97)
    plain = len(doc["materials"]); doc["materials"] += [{"name": "Gift", "pbrMetallicRoughness": {"roughnessFactor": .45, "metallicFactor": 0}}]
    for i, ((x, z), r, paper, ribbon, turn) in enumerate(GIFTS):
        m = bow_box(r, paper, ribbon); at = {"POSITION": g.add(m["v"], "VEC3", target=34962, bounds=True), "NORMAL": g.add(m["n"], "VEC3", target=34962), "COLOR_0": g.add(np.c_[np.round(m["colour"] ** 2.2 * 255), np.full(len(m["v"]), 255)], "VEC4", 5121, 34962, normalized=True)}
        doc["meshes"].append({"name": f"Gift {i + 1}", "primitives": [{"attributes": at, "indices": g.add(m["f"].ravel(), "SCALAR", 5123, 34963), "material": plain}]})
        node = len(doc["nodes"]); tops.append(node); doc["nodes"].append({"name": f"Gift {i + 1}", "mesh": len(doc["meshes"]) - 1, "translation": [x, 0, z], "rotation": quat(0, turn, 0).tolist()})
        # The presents hop along: n hops in the clip, h high, each a little after the one before.
        for clip, seconds, n, h in (("Walk", .8, 2, .05), ("Run", .48, 1, .10), ("Party", 4.4, 8, .07), ("Dance", 7.2, 16, .05), ("Sway", 3.0, 4, .03), ("Conga", SECONDS, 16, .07)):
            t = np.linspace(0, 1, n * 8 + 1); up = h * np.abs(np.sin(np.pi * (n * t + i * .25))); squash = 1 - .16 * np.exp(-(up / h * 3) ** 2)
            where = [circle(GIFT_LINE[i], u)[0] for u in t] if clip == "Conga" else [(x, 0, z)] * len(t)
            track(clip, seconds, n * 8, node, "translation", [(p[0], u, p[2]) for p, u in zip(where, up)]); track(clip, seconds, n * 8, node, "scale", np.c_[1.5 - squash / 2, squash, 1.5 - squash / 2])
            if clip == "Conga": track(clip, seconds, n * 8, node, "rotation", turns([turn + 360 * u for u in t]))
    anims = [{"name": name, "channels": [{"sampler": i, "target": {"node": n, "path": p}} for i, (n, p, _, _) in enumerate(tr)], "samplers": [{"input": a, "output": b, "interpolation": "LINEAR"} for _, _, a, b in tr]} for name, tr in tracks.items()]
    while len(g.bin) % 4: g.bin.append(0)
    full = {"asset": {"version": "2.0", "generator": "WobbleCam tools/party.py"}, "scene": 0, "scenes": [{"nodes": tops}], **doc, "animations": anims, "accessors": g.acc, "bufferViews": g.views, "buffers": [{"byteLength": len(g.bin)}]}
    js = json.dumps(full, separators=(",", ":")).encode(); js += b" " * (-len(js) % 4)
    return struct.pack("<4sIIII", b"glTF", 2, 28 + len(js) + len(g.bin), len(js), 0x4E4F534A) + js + struct.pack("<II", len(g.bin), 0x004E4942) + bytes(g.bin)

def main():
    crew = []
    with tempfile.TemporaryDirectory() as t:
        for i, (cid, *_, target, size) in enumerate(CREW):
            mine = clips(i); c = (CAST | CAST2)[cid](); c |= dict(clips=mine, moves=[("Dance", None)], categories=[], hot=False, order=0, target=target, size=size)
            studio.build(cid, c, folder=t, quality=84); crew.append((CREW[i], read(Path(t) / cid / "model.glb")))
    out = ASSETS / CID; out.mkdir(exist_ok=True); (out / "model.glb").write_bytes(join(crew))
    moves = [{"label": l, "clip": l} for l in ("Party", "Conga", "Backflip", "Sway", "Dance", "Wave", "Jump", "Spin")]
    info = {"id": CID, "name": "Christmas Party", "color": "#1E7F5C", "categories": ["VIRAL", "FESTIVE"], "hot": True, "order": ORDER, "model": "model.glb", "height": 1.3, "yaw": 0, "idle": "Idle", "walk": "Walk", "run": "Run", "moves": moves}
    (out / "character.json").write_text(json.dumps(info, indent=2) + "\n", encoding="utf-8", newline="\n"); print(CID, (out / "model.glb").stat().st_size // 1024, "KB")

if __name__ == "__main__": main()
