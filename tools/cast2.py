"""More studio characters: animals, monsters and spooky ones. All our own designs, like cast.py."""
import numpy as np
import parts as old
from parts import A, S, both, capsule, ellipsoid, flip, fly, life, ramp, rgb, robot, scare, skeleton, solid
from studio import blob, box, eye, eyeballs, layer, minus, ring
from cast import (V, SKIN, blush, cat_ears, cat_head, cat_mouth, cat_tail, character, chibi, feet, hands, limbs, lock, paws, smile, spline, whiskers, face_paint)

def trunk(belly=.135, chest=.115, deep=.92): return [("hips", ellipsoid((0, .215, 0), (belly, min(.105, belly * .78), belly * deep))), ("chest", ellipsoid((0, .33, 0), (chest, .12, chest * .92))), ("chest", capsule((0, .38, 0), (0, .56, 0), .075, .075))]
def patch(p, colour, r=.12, y=.24, z=.14): p.spot((0, y, z), r, colour, (1, .75, .6), .02)

# ---------------------------------------------------------------- animals

def shibu():
    cream = "#FFF3DD"
    def fur(p):
        p.spot((0, .575, .2), .115, cream, (.85, 1.1, .6), .025); patch(p, cream, .14, .28); p.where(lambda x, y, z: .09 - y, cream, .02); p.spot((0, .63, .255), .026, "#2A1C18", (.8, 1.25, 1), .004); cat_mouth(p, .575, colour="#3A2418"); blush(p, .16, .58, .12)
        for s in (1, -1): p.spot((s * .075, .745, .17), .026, cream, (.8, 1.4, .5), .008); p.spot((s * .165, .87, .03), .05, cream, (1.3, .7, .8), .015, lambda x, y, z: z > 0)
        p.where(lambda x, y, z: np.where(z < -.2, .02 - x, -1) * (y > .3), cream, .02)
    curl = [("tail1", capsule((0, .17, -.1), (0, .27, -.19), .05, .058)), ("tail2", capsule((0, .27, -.19), (0, .38, -.17), .058, .052)), ("tail3", capsule((0, .38, -.17), (.03, .35, -.1), .05, .035))]
    shield = [solid("handL", (.27, .3, .085), (.135, .15, .022), "#AEB8C9", .9, rot=(0, 18, 0), gloss=True), solid("handL", (.276, .3, .105), (.112, .126, .018), "#E8384F", .9, rot=(0, 18, 0), gloss=True), solid("handL", (.282, .3, .122), (.038, .038, .02), "#FFC933", rot=(0, 18, 0), gloss=True)]
    sword = [solid("handR", (-.245, .5, .07), (.022, .17, .008), "#DCE6F5", .6, rot=(8, 0, 4), taper=.45, gloss=True), solid("handR", (-.24, .325, .05), (.055, .012, .018), "#FFC933", .6, rot=(8, 0, 4), gloss=True), solid("handR", (-.237, .27, .045), (.014, .05, .014), "#7A4A2A", rot=(8, 0, 4))]
    cape = [("chest", ring((0, .425, 0), .105, .022, 1.05, (6, 0, 0))), ("chest", box((0, .31, -.125), (.1, .12, .014), .012, (8, 0, 0)))]
    return character([("Charge", "airhorn"), ("Flex", "drumroll"), ("Sway", "boing")], {"Charge": (1.5, 48, charge)}, name="Sir Woof", color="#4FA8FF", categories=V, bones=chibi(), solids=shield + sword,
        layers=[layer(cat_head(.655, .225, .185, .19) + [("head", ellipsoid((0, .585, .18), (.07, .05, .075)))] + both("ear", lambda s: minus(capsule((s * .14, .79, 0), (s * .175, .905, 0), .068, .018), blob((s * .16, .84, .065), (.036, .07, .045)), k=.004)) + trunk(.145, .125) + limbs(.046) + hands() + paws() + curl, "#EA9440", fur, fur=.9), layer(cape, "#C92A4B", k=50)],
        eyes=eyeballs(.09, .675, .165, .048, 14), iris=eye("#5A3418", "cute"))

def charge(t):
    k = np.sin(np.pi * ramp(t, 0, .3)); u = ramp(t, .25, .42) * (1 - ramp(t, .75, 1)); return {**life(t), "hips": (-8 * k + 12 * u, 22 * k - 18 * u, 0), "head": (-10 * u, -12 * k + 14 * u, 0), "armR": (-70 * k + 20 * u, 0, -55 * k - 78 * u), "handR": (0, 0, 30 * k - 62 * u + 9 * u * S(t, 6)), "armL": (-40 * u, 0, 20 * u), "legL": (-34 * u, 0, 0), "legR": (26 * u, 0, 0)}, (0, .03 * u, .06 * u)

def capo():
    def fur(p):
        p.where(lambda x, y, z: np.where(z > .19, z - .2, -1), "#6E4527", .06); p.where(lambda x, y, z: .05 - y, "#4F321D", .02); patch(p, "#C4905C", .13)
        for s in (1, -1): p.spot((s * .045, .655, .29), .017, "#2A1A12", (1, 1.3, 1), .004); p.spot((s * .15, .82, .03), .028, "#5F3B22", soft=.012)
        p.where(lambda x, y, z: np.where(z > .2, .004 - np.abs(x), -1) * ((y < .63) & (y > .56)), "#2A1A12", .003); smile(p, .557, .06, 4, "#2A1A12", zmin=.2); blush(p, .165, .6, .12, colour="#E58A78")
    orange = [solid("head", (0, .905, -.01), (.083, .076, .083), "#FF8F1F", gloss=True), solid("head", (0, .98, -.01), (.01, .018, .01), "#6B4A22")] + [solid("head", (x, .985, z), (.042, .008, .02), "#4FB04A", rot=(0, r, 16)) for x, z, r in ((.038, -.01, 0), (-.02, .025, 120))]
    tie = [solid("chest", (0, .405, .125), (.022, .018, .014), "#D92636", .6), solid("chest", (0, .315, .14), (.034, .075, .01), "#D92636", .6, rot=(176, 0, 0), taper=.5)]
    lids = [solid("head", (s * .128, .712, .13), (.052, .026, .044), "#93633A", rot=(-6, s * 24, 0)) for s in (1, -1)]
    return character([("Aura", "boom"), ("Sway", "ding"), ("Clap", "rimshot")], name="Capo", color="#7FD6B4", categories=V, bones=chibi(ear=(.14, .8)), solids=orange + tie + lids,
        layers=[layer([("head", ellipsoid((0, .675, -.01), (.19, .165, .18))), ("head", box((0, .615, .15), (.125, .095, .14), .075))] + both("ear", lambda s: ellipsoid((s * .145, .815, -.01), (.042, .044, .028))) + trunk(.155, .135) + limbs(.05) + hands(.048) + paws(), "#A8713F", fur, fur=1.1, k=36)],
        eyes=eyeballs(.127, .69, .128, .04, 30, squash=(1, 1, .6)), iris=eye("#4A2C18", "cute", .3))

def nacho():
    pink = "#FFB3B8"
    def fur(p):
        patch(p, "#EDEAF0", .13); p.spot((0, .6, .265), .032, "#FF7F8C", soft=.006); p.where(lambda x, y, z: .05 - y, pink, .015); p.where(lambda x, y, z: np.where((z < -.13) & (y < .515), .06 - np.abs(x), -1), pink, .01); cat_mouth(p, .555, .1); blush(p, .13, .585, .14)
        for s in (1, -1): p.spot((s * .185, .83, .03), .076, pink, (1, 1, .5), .012, lambda x, y, z: z > .008)
    tail = [(b, f) for b, f in zip(("tail1", "tail2", "tail3"), old.tail_shapes(.02))]; tail = [("tail1", capsule((0, .17, -.1), (0, .22, -.23), .022, .019)), ("tail2", capsule((0, .22, -.23), (0, .34, -.28), .019, .015)), ("tail3", capsule((0, .34, -.28), (0, .5, -.22), .015, .007))]
    cheese = [solid("handL", (.265, .31, .09), (.07, .05, .036), "#FFC933", .35, rot=(0, 20, 12), gloss=True)] + [solid("handL", (.265 + x, .31 + y, .128 - x * .3), (r, r, .005), "#E09A12", rot=(0, 20, 0)) for x, y, r in ((-.03, .015, .012), (.02, -.012, .014), (.03, .022, .009))]
    return character([("Shuffle", "boing"), ("Sway", "womp"), ("Headbang", "airhorn")], name="Nacho", color="#FF8A6B", categories=V, bones=chibi(ear=(.15, .78)), solids=cheese + whiskers(.6, .2, .1, "#5A5560") + [solid("head", (s * .011, .542, .165), (.01, .016, .006), "#FFFFFF", .5) for s in (1, -1)],
        layers=[layer([("head", ellipsoid((0, .665, 0), (.185, .165, .175))), ("head", capsule((0, .62, .1), (0, .6, .23), .095, .036))] + both("ear", lambda s: minus(ellipsoid((s * .185, .83, -.01), (.098, .098, .03)), blob((s * .185, .83, .03), (.075, .075, .022)), k=.004)) + trunk(.13, .108) + limbs(.04) + hands(.042) + paws() + tail, "#A29DAA", fur, fur=1)],
        eyes=eyeballs(.085, .68, .15, .046, 18), iris=eye("#3A2A2E", "cute"))

def pippa():
    def fur(p):
        patch(p, "#FFFFFF", .13); p.spot((0, .575, .2), .09, "#FFFFFF", (.9, 1.2, .6), .03); p.spot((0, .615, .225), .018, "#F0597F", (.85, 1.25, 1), .004); cat_mouth(p, .572); blush(p, .145, .585, .14)
        for s in (1, -1): p.where(lambda x, y, z, s=s: np.where((z > -.0) & (y > .84), .032 - np.abs(s * x - .075 - (y - .84) * .12), -1), "#FF9DBB", .01)
    ears = both("ear", lambda s: minus(capsule((s * .075, .82, 0), (s * .09, .98, -.005), .046, .054), blob((s * .085, .93, .06), (.032, .12, .035)), k=.004)) + both("tip", lambda s: capsule((s * .09, .98, -.005), (s * .115, 1.14, -.02), .054, .026))
    carrot = [solid("handR", (-.25, .36, .085), (.032, .1, .032), "#FF8A2A", rot=(190, 0, 10), taper=.85)] + [solid("handR", (-.265 + x, .47, .07), (.012, .045, .008), "#4FB04A", rot=(0, 0, r)) for x, r in ((-.018, 22), (0, 0), (.018, -22))]
    return character([("Hop", "jump"), ("Wiggle", "boing"), ("Sway", "tada")], {"Hop": (1.5, 48, old.hop)}, name="Pippa", color="#C9B6FF", categories=V, bones=chibi(ear=(.075, .82), extra={"tipL": ("earL", (.09, .98, 0)), "tipR": ("earR", (-.09, .98, 0))}), solids=carrot + whiskers(.6, .2, .12, "#E8C8D4"),
        layers=[layer(cat_head(.65, .215, .185, .185) + ears + trunk(.14, .115) + limbs(.044) + hands() + paws() + [("tail1", ellipsoid((0, .2, -.16), (.062, .06, .06)))], "#FFD0DF", fur, fur=.7)], eyes=eyeballs(.092, .668, .163, .058, 14), iris=eye("#8A4FD8", "cute"))

def foxy():
    cream = "#FFF4E4"
    def fur(p):
        p.where(lambda x, y, z: np.where((z > .02) & (y > .45), .62 - y + np.abs(x) * .28 - .012, -1), cream, .015); patch(p, cream, .13, .28); p.spot((0, .615, .27), .022, "#2A1C18", soft=.004); cat_mouth(p, .572, colour="#3A2418")
        p.where(lambda x, y, z: .085 - y, "#3A2A2E", .03); p.where(lambda x, y, z: np.where((y < .36) & (z > -.1), np.abs(x) - .185, -1), "#3A2A2E", .03); p.where(lambda x, y, z: np.where(z < -.19, y - .41, -1), cream, .02)
        for s in (1, -1): p.spot((s * .165, .87, .03), .048, cream, (1.3, .7, .8), .015, lambda x, y, z: z > 0); p.where(lambda x, y, z, s=s: np.where(z > -.5, y - .9, -1) * (np.abs(x) > .1), "#3A2A2E", .02)
    scarf = [("chest", ring((0, .435, .005), .1, .036, 1.05)), ("chest", capsule((.05, .42, .12), (.075, .28, .15), .032, .026))]
    return character([("Shuffle", "airhorn"), ("Aura", "boom"), ("Wiggle", "quack")], name="Foxy", color="#7BD3FF", categories=V, bones=chibi(), eyes=eyeballs(.092, .675, .158, .05, 16, 0, (1.05, .98, .5)), iris=eye("#4FA85A", "cute", .06),
        layers=[layer(cat_head(.655, .215, .175, .18) + [("head", capsule((0, .61, .15), (0, .612, .25), .062, .026))] + cat_ears(.135, .79, .16) + trunk(.13, .112) + limbs(.042) + hands() + paws() + [("tail1", capsule((0, .17, -.1), (0, .22, -.23), .045, .08)), ("tail2", capsule((0, .22, -.23), (0, .36, -.29), .08, .085)), ("tail3", capsule((0, .36, -.29), (0, .52, -.24), .08, .016))], "#EE7428", fur, fur=1), layer(scarf, "#2FA88A", lambda p: p.where(lambda x, y, z: .011 - np.abs(np.where(z > .11, y, 9) - .3), "#FFFFFF", .003), fur=.3)])

def bubba():
    skin = "#6F6976"
    def fur(p):
        p.where(lambda x, y, z: np.where((z > .06) & (y > .5), .142 - np.hypot(x, (y - .625) * 1.02), -1), skin, .012); p.fur = np.where((p.v[:, 2] > .06) & (np.hypot(p.v[:, 0], p.v[:, 1] - .625) < .15), .15, 1)
        for s in (1, -1): p.spot((s * .03, .61, .225), .017, "#1B1A20", soft=.005); p.spot((s * .07, .37, .13), .06, skin, (1, 1.25, .6), .015)
        smile(p, .545, .065, 5, "#1B1A20", zmin=.12); p.where(lambda x, y, z: np.where(y < .30, np.abs(x) - .2, -1), skin, .012); p.where(lambda x, y, z: .06 - y, skin, .012); p.where(lambda x, y, z: np.where((z < -.06) & (y < .42), y - .24, -1), "#9A99A8", .06)
    brow = [("head", capsule((-.085, .722, .135), (.085, .722, .135), .032, .032))]
    return character([("Flex", "drumroll"), ("Pound", "boom"), ("Aura", "airhorn")], {"Pound": (1.2, 48, pound)}, name="Bubba", color="#8BE08B", categories=V, bones=chibi(.16, .375, (.18, .65)), eyes=eyeballs(.06, .668, .178, .04, 12), iris=eye("#B8692A", "cute", .08),
        layers=[layer([("head", ellipsoid((0, .66, 0), (.168, .16, .155))), ("head", ellipsoid((0, .775, -.03), (.1, .085, .115))), ("head", ellipsoid((0, .58, .12), (.1, .075, .1)))] + brow + both("ear", lambda s: ellipsoid((s * .178, .655, 0), (.034, .04, .024))) + [("hips", ellipsoid((0, .215, 0), (.14, .095, .125))), ("chest", ellipsoid((0, .35, 0), (.19, .135, .14)))] + both("arm", lambda s: ellipsoid((s * .18, .39, 0), (.075, .07, .07))) + both("arm", lambda s: capsule((s * .19, .37, 0), (s * .255, .26, .02), .066, .056)) + [(b, f) for b, f in hands(.06, .155, .345)] + both("leg", lambda s: capsule((s * .086, .16, 0), (s * .094, .055, 0), .06, .052)) + feet((.062, .042, .09), .098), "#35333F", fur, fur=1.3)])

def pound(t):
    u = S(t, 4); k = np.sin(np.pi * t) ** .35 if 0 < t < 1 else 0; return {**life(t), "chest": (-12 * k, 0, 3 * u * k), "head": (-16 * k, 0, 0), "armL": (-62 * k - 20 * k * max(0, u), 0, 26 * k), "armR": (-62 * k - 20 * k * max(0, -u), 0, -26 * k), "handL": (0, -50 * k, 40 * k), "handR": (0, 50 * k, -40 * k), "legL": (0, 0, 7 * k), "legR": (0, 0, -7 * k)}, (0, .01 * k * abs(u), 0)

def pengu():
    def fur(p):
        p.where(lambda x, y, z: np.where((z > .0) & (y < .5), .118 - np.hypot(x, (y - .26) * .72), -1), "#FFFFFF", .015); blush(p, .13, .575, .15, colour="#FF9BAE")
        p.where(lambda x, y, z: np.where(z > .05, np.maximum(.078 - np.hypot(x - .065, (y - .645) * .95), np.maximum(.078 - np.hypot(x + .065, (y - .645) * .95), .1 - np.hypot(x, (y - .585) * 1.15))), -1), "#FFFFFF", .01)
    beak = [solid("head", (0, .605, .2), (.042, .02, .042), "#FFA02E", .9, gloss=True), solid("head", (0, .588, .19), (.03, .012, .032), "#E87F12", .9)]
    muffs = [("head", minus(ring((0, .66, 0), .21, .018, 1, (90, 0, 0)), box((0, .45, 0), (.5, .2, .5)), k=.003))] + both("head", lambda s: ellipsoid((s * .205, .655, 0), (.035, .062, .062)))[0:0] + [("head", ellipsoid((s * .208, .655, 0), (.036, .064, .064))) for s in (1, -1)]
    return character([("Waddle", "quack"), ("Slip", "slide"), ("Sway", "ding")], {"Slip": (1.4, 48, flip), "Waddle": (1.0, 36, waddle)}, name="Pengu", legs=.025, color="#8FE0FF", categories=["VIRAL", "PALS", "FESTIVE"], bones=chibi(.14, .37), solids=beak, eyes=eyeballs(.07, .66, .168, .038, 14), iris=eye("#3A3048", "cute"),
        layers=[layer([("head", ellipsoid((0, .65, 0), (.2, .185, .185))), ("head", capsule((0, .82, 0), (.02, .88, -.02), .022, .008)), ("hips", ellipsoid((0, .22, 0), (.165, .17, .155))), ("chest", ellipsoid((0, .36, 0), (.145, .13, .135)))] + both("arm", lambda s: blob((s * .18, .33, 0), (.032, .085, .06), (0, 0, s * 32))) + both("hand", lambda s: blob((s * .23, .25, .01), (.022, .06, .045), (0, 0, s * 32))) + [("tail1", capsule((0, .14, -.12), (0, .12, -.19), .045, .012))], "#34405E", fur, fur=.45),
                layer(both("foot", lambda s: ellipsoid((s * .075, .025, .05), (.062, .026, .085))) + both("leg", lambda s: capsule((s * .075, .1, 0), (s * .075, .04, 0), .035, .03)), "#FFA02E"), layer(muffs, "#FF5E7E", fur=1.0, k=60, h=.009)])

def waddle(t): return {**life(t, 2), "hips": (0, 12 * S(t), 14 * S(t)), "head": (0, -8 * S(t), -10 * S(t)), "armL": (0, 0, 48 + 22 * S(t, 2)), "armR": (0, 0, -48 + 22 * S(t, 2)), "legL": (0, 0, -14 * S(t)), "legR": (0, 0, -14 * S(t)), "footL": (-18 * max(0, S(t)), 0, 0), "footR": (-18 * max(0, -S(t)), 0, 0)}, (.03 * S(t), .03 * abs(S(t)), 0)

def croak():
    def skin(p):
        pale = "#EAF7B6"; p.where(lambda x, y, z: np.where((z > .04) & (y > .42), .588 - .25 * np.abs(x) - y, -1), pale, .012); patch(p, pale, .145, .26)
        p.where(lambda x, y, z: np.where((z > .08) & (np.abs(x) < .15), .0055 - np.abs(y - .578 - 1.5 * x * x), -1), "#2C6B3A", .003); blush(p, .17, .575, .11, colour="#FF9A8A")
        for a, r in (((.1, .8, -.1), .03), ((-.07, .81, -.12), .04), ((0, .35, -.13), .04), ((-.12, .24, -.1), .03), ((.15, .72, .02), .018), ((-.17, .66, .05), .02), ((.02, .74, .16), .012)): p.spot(a, r, "#3E9B4F", soft=.008)
        for s in (1, -1): p.spot((s * .02, .635, .195), .005, "#2C6B3A", soft=.002)
    crown = [("head", minus(ring((0, .86, -.02), .06, .016), k=.001))] + [("head", capsule((.06 * np.sin(a), .87, -.02 + .06 * np.cos(a)), (.068 * np.sin(a), .925, -.02 + .068 * np.cos(a)), .017, .006)) for a in np.arange(6) * np.pi / 3]
    return character([("Leap", "boing"), ("Aura", "boom"), ("Wiggle", "quack")], {"Leap": (1.2, 44, lambda t: old.jump(t, .7, 48))}, name="Croak", color="#FFCF70", categories=V, bones=chibi(.125), eyes=eyeballs(.105, .79, .058, .062, 14, squash=(1, 1, .7)), iris=eye("#F2A51E", "cute", .14),
        layers=[layer([("head", ellipsoid((0, .63, .01), (.225, .14, .185)))] + [("head", ellipsoid((s * .105, .775, .01), (.075, .075, .07))) for s in (1, -1)] + trunk(.145, .12) + limbs(.04, leg=.06) + hands(.044, .12) + both("foot", lambda s: ellipsoid((s * .095, .028, .05), (.068, .028, .085))) + [(b + n, ellipsoid((s * .095 + t, .02, .125), (.018, .018, .026))) for b in ("foot",) for s, n in ((1, "L"), (-1, "R")) for t in (-.04, 0, .04)], "#62C552", skin), layer(crown, "#FFC933", gloss=True, k=70, h=.006)])

# ---------------------------------------------------------------- dinosaurs, dragons, reptiles and fish

def ember():
    def skin(p):
        patch(p, "#FFE3A3", .15, .27)
        for at in np.arange(.14, .42, .035): p.where(lambda x, y, z, at=at: np.where((z > .06) & (np.abs(x) < .085), .0028 - np.abs(y - at), -1), "#E8B45E", .002)
        smile(p, .575, .075, 4, "#7A1A34", zmin=.14); blush(p, .155, .6, .13, colour="#FF9A70")
        for s in (1, -1): p.spot((s * .035, .632, .248), .009, "#8E2340", soft=.003)
        p.where(lambda x, y, z: np.where(z < -.2, y - .42, -1), "#FF9A3C", .03)
    wings = []
    for s, n in ((1, "L"), (-1, "R")): wings += [("wing" + n, minus(blob((s * .21, .47, -.13), (.175, .125, .016), (0, s * 20, s * 26)), *[blob((s * (.16 + i * .085), .35 + i * .02, -.13), (.048, .055, .06)) for i in range(3)], k=.004)), ("wing" + n, capsule((s * .05, .4, -.1), (s * .3, .6, -.17), .02, .013))]
    spikes = [solid(j, at, (.02, .045, .032), "#FFB347", rot=(r, 0, 0), taper=.9) for j, at, r in (("head", (0, .855, -.06), -20), ("head", (0, .79, -.15), -52), ("chest", (0, .4, -.115), -80), ("hips", (0, .26, -.135), -70), ("tail2", (0, .3, -.315), -70))]
    horns = [solid("head", (s * .095, .865, -.01), (.026, .07, .026), "#FFF0CF", rot=(-14, 0, -s * 16), taper=.85, gloss=True) for s in (1, -1)]
    return character([("Fly", "fly"), ("Roar", "boom"), ("Sway", "ding")], {"Fly": (2.6, 110, fly), "Roar": (1.6, 48, roar)}, name="Ember", color="#FFD98A", categories=V, solids=spikes + horns, bones=chibi(extra={"wingL": ("chest", (.05, .4, -.1)), "wingR": ("chest", (-.05, .4, -.1))}), eyes=eyeballs(.095, .69, .155, .055, 16), iris=eye("#F2A23A", "cute"),
        layers=[layer([("head", ellipsoid((0, .675, -.01), (.205, .175, .185))), ("head", ellipsoid((0, .605, .15), (.115, .07, .105)))] + both("ear", lambda s: capsule((s * .18, .72, -.04), (s * .27, .77, -.08), .035, .01)) + trunk(.145, .118) + limbs(.044) + hands() + paws() + cat_tail(.05)[:2] + [("tail3", capsule((0, .34, -.28), (0, .47, -.22), .045, .014))], "#EE4F66", skin), layer(wings, "#FFB347", k=60, h=.008)])

def roar(t):
    c = np.sin(np.pi * ramp(t, 0, .25)); u = ramp(t, .2, .34) * (1 - ramp(t, .78, 1)); return {**life(t, 2), "hips": (14 * c - 8 * u, 0, 0), "chest": (8 * c - 8 * u, 0, 0), "head": (16 * c - 20 * u, 5 * u * S(t, 5), 3 * u * S(t, 8)), "armL": (-25 * u, 0, 72 * u - 14 * c), "armR": (-25 * u, 0, -72 * u + 14 * c), "handL": (0, 0, 22 * u * S(t, 6)), "handR": (0, 0, 22 * u * S(t, 6)), "legL": (0, 0, 9 * u), "legR": (0, 0, -9 * u)}, (0, -.02 * c + .015 * u, 0)
def stomp(t): u = S(t); return {**life(t), "hips": (6, 8 * u, 12 * u), "chest": (0, 0, -6 * u), "head": (-6, 0, -8 * u), "legL": (-52 * max(0, u), 0, 0), "legR": (-52 * max(0, -u), 0, 0), "footL": (26 * max(0, u), 0, 0), "footR": (26 * max(0, -u), 0, 0), "armL": (-40 - 12 * u, 0, 18), "armR": (-40 + 12 * u, 0, -18)}, (.045 * u, .02 * abs(u), 0)

def rexy():
    def skin(p):
        patch(p, "#E9F2B0", .15, .25); p.where(lambda x, y, z: np.where((z > .05) & (y > .45), .585 - y, -1), "#E9F2B0", .012); p.where(lambda x, y, z: np.where(z > .02, .0055 - np.abs(y - .585), -1) * (y > .4), "#1E5A44", .003)
        for at in (.28, .36, .6, .7, .78): p.where(lambda x, y, z, at=at: np.where(z < -.02 + .1 * (at > .5), .013 - np.abs(y - at - .03 * np.cos(x * 30)), -1), "#1F8A68", .01)
        for s in (1, -1): p.spot((s * .035, .66, .27), .01, "#1E5A44", soft=.003)
    teeth = [solid("head", (x, .573, .02 + .255 * (1 - (x / .135) ** 2) ** .5 + .012), (.011, .017, .008), "#FFFFFF", taper=.7, rot=(180, 0, 0)) for x in np.linspace(-.115, .115, 9)]
    spikes = [solid(j, at, (.018, .04, .034), "#FF8A3C", rot=(r, 0, 0), taper=.85) for j, at, r in (("head", (0, .85, -.04), -12), ("head", (0, .8, -.13), -45), ("chest", (0, .42, -.12), -75), ("hips", (0, .28, -.15), -70), ("tail1", (0, .25, -.25), -40), ("tail2", (0, .29, -.35), -40))]
    tail = [("tail1", capsule((0, .18, -.08), (0, .17, -.22), .1, .075)), ("tail2", capsule((0, .17, -.22), (0, .2, -.34), .075, .048)), ("tail3", capsule((0, .2, -.34), (0, .27, -.44), .048, .012))]
    return character([("Roar", "boom"), ("Stomp", "drumroll"), ("Wiggle", "boing")], {"Roar": (1.6, 48, roar), "Stomp": (1.3, 40, stomp)}, name="Rexy", color="#FFB870", categories=V, solids=teeth + spikes, bones=chibi(.11, .37), eyes=eyeballs(.1, .735, .12, .046, 24), iris=eye("#F2B21E", "cute", .1),
        layers=[layer([("head", ellipsoid((0, .69, -.02), (.175, .155, .165))), ("head", box((0, .605, .12), (.135, .075, .165), .07)), ("head", ellipsoid((0, .655, .22), (.07, .03, .05)))] + [("head", ellipsoid((s * .1, .79, .06), (.05, .03, .06))) for s in (1, -1)] + trunk(.155, .12) + both("arm", lambda s: capsule((s * .085, .36, .04), (s * .155, .31, .09), .032, .028)) + both("hand", lambda s: ellipsoid((s * .17, .295, .11), (.032, .03, .032))) + both("leg", lambda s: capsule((s * .09, .18, 0), (s * .09, .06, 0), .074, .056)) + [(b, f) for b, f in paws(.092)] + tail, "#35B58A", skin, k=38)])

def crocky():
    def skin(p):
        patch(p, "#F2EFB8", .14, .25); p.where(lambda x, y, z: np.where((z > .04) & (y > .45), .59 - y, -1), "#F2EFB8", .01); p.where(lambda x, y, z: np.where(z > .03, .005 - np.abs(y - .59 - .008 * np.sin(z * 60)), -1) * (y > .4), "#274A1E", .003)
        for at in np.arange(.14, .4, .04): p.where(lambda x, y, z, at=at: np.where((z > .05) & (np.abs(x) < .09), .0028 - np.abs(y - at), -1), "#C9C582", .002)
        g = np.sin(p.v[:, 0] * 75) * np.sin(p.v[:, 1] * 75 + p.v[:, 2] * 60); p.where(lambda x, y, z: np.where((z < .02) | (y > .62), g * .05 - .02, -1), "#3C7A2E", .03)
        for s in (1, -1): p.spot((s * .03, .648, .35), .009, "#274A1E", soft=.003)
    teeth = [solid("head", (s * (.098 - .03 * max(0, z - .2) / .12), .583, z), (.008, .017, .01), "#FFFFFF", taper=.75, rot=(180, 0, 0)) for s in (1, -1) for z in (.12, .165, .21, .255, .3)]
    ridge = [solid(j, at, (.018, .024, .026), "#2F6A26", taper=.8, rot=(r, 0, 0)) for s in (1, -1) for j, at, r in (("head", (s * .05, .8, -.08), -30), ("chest", (s * .045, .41, -.1), -70), ("chest", (s * .05, .34, -.12), -90), ("hips", (s * .05, .26, -.13), -90), ("tail1", (s * .03, .22, -.25), -40), ("tail2", (s * .02, .23, -.35), -30))]
    tail = [("tail1", capsule((0, .18, -.08), (0, .15, -.23), .09, .065)), ("tail2", capsule((0, .15, -.23), (0, .17, -.36), .065, .042)), ("tail3", capsule((0, .17, -.36), (0, .24, -.47), .042, .01))]
    return character([("Roar", "dundun"), ("Aura", "boom"), ("Shuffle", "quack")], {"Roar": (1.6, 48, roar)}, name="Crocky", color="#F2E06B", categories=V, solids=teeth + ridge, bones=chibi(.12), eyes=eyeballs(.085, .79, .075, .046, 10, squash=(1, 1, .7)), iris=eye("#E8C21E", "cute", .16),
        layers=[layer([("head", ellipsoid((0, .67, -.03), (.165, .13, .155))), ("head", box((0, .608, .14), (.1, .052, .2), .05)), ("head", ellipsoid((0, .64, .32), (.06, .026, .035)))] + [("head", ellipsoid((s * .085, .785, .04), (.055, .05, .06))) for s in (1, -1)] + trunk(.142, .118) + limbs(.042) + hands() + paws() + tail, "#5FA83F", skin, k=44)])

def sharky():
    def skin(p):
        p.where(lambda x, y, z: np.where(z > -.02, .13 - np.hypot(x * .95, (y - .35) * .46), -1), "#F4FAFF", .015); p.where(lambda x, y, z: np.where((z > .08) & (y < .585), .098 - np.hypot(x, (y - .585) * 1.35), -1), "#7A1F38", .004); p.where(lambda x, y, z: np.where((z > .08) & (y < .56), .05 - np.hypot(x, (y - .515) * 1.6), -1), "#FF8396", .005)
        for s in (1, -1):
            for at in (.4, .43, .46): p.where(lambda x, y, z, s=s, at=at: np.where((s * x > .12) & (np.abs(z) < .045), .004 - np.abs(y - at - z * .3), -1), "#2F4F78", .003)
    teeth = [solid("head", (x, .574 - .002, .19 - abs(x) * .45), (.012, .018, .007), "#FFFFFF", taper=.9, rot=(180, 0, 0)) for x in np.linspace(-.08, .08, 8)]
    fins = [("head", blob((0, .9, -.06), (.018, .1, .06), (-32, 0, 0))), ("chest", blob((0, .42, -.16), (.02, .1, .085), (-40, 0, 0)))] + both("arm", lambda s: blob((s * .205, .34, 0), (.085, .022, .055), (0, s * 14, -s * 42))) + both("hand", lambda s: blob((s * .265, .275, -.01), (.06, .016, .035), (0, s * 14, -s * 48)))
    tail = [("tail1", capsule((0, .17, -.1), (0, .17, -.22), .075, .042)), ("tail2", capsule((0, .17, -.22), (0, .2, -.31), .042, .032)), ("tail3", blob((0, .3, -.36), (.016, .12, .04), (-24, 0, 0))), ("tail3", blob((0, .15, -.36), (.014, .07, .035), (28, 0, 0)))]
    return character([("Swim", "slide"), ("Roar", "dundun"), ("Wiggle", "boing")], {"Swim": (1.8, 56, swim), "Roar": (1.6, 48, roar)}, name="Sharky", color="#8DE8E0", categories=V, solids=teeth, bones=chibi(.14, .37, neck=.46), eyes=eyeballs(.115, .69, .115, .042, 34), iris=eye("#22303F", "cute", .08),
        layers=[layer([("hips", ellipsoid((0, .24, 0), (.15, .16, .14))), ("chest", ellipsoid((0, .4, 0), (.17, .16, .155))), ("head", ellipsoid((0, .62, 0), (.172, .2, .165))), ("head", capsule((0, .72, .05), (0, .80, .13), .1, .035))] + fins + tail + both("leg", lambda s: capsule((s * .07, .15, 0), (s * .075, .05, 0), .05, .044)) + feet((.056, .036, .08)), "#4B80B8", skin, k=58)])

def swim(t): u = np.sin(np.pi * t) ** .6 if 0 < t < 1 else 0; return {"tail1": (0, 30 * S(t, 4), 0), "tail2": (0, 28 * S(t, 4, -.1), 0), "tail3": (0, 24 * S(t, 4, -.2), 0), "hips": (62 * u, 12 * S(t, 4) * u, 0), "chest": (0, -10 * S(t, 4) * u, 0), "head": (-46 * u, -8 * S(t, 4) * u, 0), "armL": (0, 0, 30 * u + 16 * u * S(t, 4)), "armR": (0, 0, -30 * u + 16 * u * S(t, 4)), "legL": (24 * u * S(t, 6), 0, 0), "legR": (-24 * u * S(t, 6), 0, 0)}, (.07 * u * S(t, 2), .36 * u, 0)

def bubbles():
    def skin(p):
        p.spot((0, .36, .2), .17, "#FFE3C4", (.9, .9, .6), .04); p.where(lambda x, y, z: np.where((z > .1) & (np.abs(y - .455) < .06), .055 - np.hypot(x, (y - .455) * 1.5), -1), "#8E2340", .004); blush(p, .15, .46, .15, colour="#FF6F7E")
        for at in (-.16, -.08, 0): p.where(lambda x, y, z, at=at: np.where((y > .3) & (np.abs(x) > .07), .013 - np.abs(z - at - .04 * np.cos((y - .5) * 12)), -1), "#FFFFFF", .006)
    lips = [("head", ring((0, .455, .205), .05, .022, .62, (90, 0, 0)))]
    fins = [("head", blob((0, .81, -.03), (.02, .1, .12), (-18, 0, 0)))] + both("arm", lambda s: blob((s * .25, .41, -.01), (.085, .05, .018), (0, s * 20, -s * 30))) + both("hand", lambda s: blob((s * .31, .37, -.02), (.05, .045, .014), (0, s * 20, -s * 30))) + [("tail1", capsule((0, .45, -.17), (0, .45, -.25), .05, .035)), ("tail2", blob((0, .55, -.31), (.018, .1, .055), (-30, 0, 0))), ("tail2", blob((0, .36, -.31), (.018, .09, .05), (30, 0, 0)))]
    b = chibi(.18, .4, neck=.44); b["tail1"] = ("chest", (0, .45, -.17)); b["tail2"] = ("tail1", (0, .45, -.25)); b["tail3"] = ("tail2", (0, .45, -.33))
    return character([("Swim", "slide"), ("Shuffle", "boing"), ("Sway", "womp")], {"Swim": (1.8, 56, swim)}, name="Bubbles", color="#5CC8FF", categories=V, bones=b, face=.3, eyes=eyeballs(.09, .645, .15, .072, 18, squash=(1, 1.08, .65)), iris=eye("#2F9BD8", "human", 0, (0, .03)),
        layers=[layer([("chest", ellipsoid((0, .42, 0), (.2, .17, .185))), ("head", ellipsoid((0, .58, 0), (.195, .175, .18)))] + fins, "#FF7A3C", skin, k=44), layer(lips, "#FF4F6E", gloss=True, k=60, h=.007), layer(both("leg", lambda s: capsule((s * .075, .28, 0), (s * .08, .06, 0), .036, .03)) + feet((.056, .04, .085), .082), "#FFC9A8")])

def naga():
    b = {"hips": (None, (0, .12, 0)), "chest": ("hips", (0, .3, -.03)), "head": ("chest", (0, .62, -.02)), "tail1": ("hips", (.12, .08, .12)), "tail2": ("tail1", (.2, .12, .2)), "tail3": ("tail2", (.24, .22, .22))}
    def skin(p):
        p.where(lambda x, y, z: np.where((z > .0) & (y > .24) & (y < .815), .055 - np.abs(x) + .03 * (y > .5), -1), "#FFF0B8", .008)
        for at in np.arange(.25, .78, .034): p.where(lambda x, y, z, at=at: np.where((z > .0) & (np.abs(x) < .075), .0026 - np.abs(y - at), -1), "#E0B85A", .002)
        g = np.sin(np.arctan2(p.v[:, 0], p.v[:, 2] + .03) * 9 + p.v[:, 1] * 60); p.where(lambda x, y, z: np.where((np.abs(x) > .07) | (z < 0), g * .03 - .021, -1), "#B83A1E", .006)
        for s in (1, -1): p.spot((s * .115, .7, -.09), .035, "#FFD34D", soft=.005, where=lambda x, y, z: z < -.03); p.spot((s * .115, .7, -.09), .017, "#2A1214", soft=.004, where=lambda x, y, z: z < -.03)
        smile(p, .79, .07, 5, "#5A1418", zmin=.08)
    def coil(y, r, t): return [("hips", ring((0, y, 0), r, t))]
    body = coil(.07, .19, .068) + coil(.16, .14, .062) + [(n, f) for n, f in zip(["hips"] * 8 + ["chest"] * 11 + ["head"] * 5, spline([(0, .16, -.12), (0, .28, -.07), (0, .45, -.03), (0, .62, -.04), (0, .78, .0)], [.065, .068, .066, .062, .06], 6))]
    hood = [("chest", ellipsoid((0, .64, -.05), (.165, .16, .038))), ("head", ellipsoid((0, .84, .035), (.112, .085, .13))), ("head", ellipsoid((0, .81, .11), (.08, .05, .07)))]
    tail = [("tail1", capsule((.14, .07, .13), (.22, .09, .2), .058, .042)), ("tail2", capsule((.22, .09, .2), (.27, .18, .23), .042, .028)), ("tail3", capsule((.27, .18, .23), (.27, .3, .22), .028, .01))]
    tongue = [solid("head", (0, .785, .2), (.009, .004, .04), "#E8203A", rot=(12, 0, 0))] + [solid("head", (s * .009, .776, .245), (.005, .003, .016), "#E8203A", rot=(12, s * 28, 0)) for s in (1, -1)]
    sway_ = lambda n, a: lambda t: ({"hips": (0, 4 * S(t, n), 0), "chest": (6 * S(t, 2 * n), a * .6 * S(t, n), a * S(t, n)), "head": (-6 * S(t, 2 * n), -a * .4 * S(t, n, -.1), -a * 1.1 * S(t, n, -.1)), "tail1": (0, 6 * S(t, n), 0), "tail2": (0, 0, 10 * S(t, 2 * n)), "tail3": (0, 0, 22 * S(t, 4 * n))}, (0, 0, 0))
    def strike(t): c = np.sin(np.pi * ramp(t, 0, .4)) ; u = np.sin(np.pi * ramp(t, .36, .8)); return {"chest": (-26 * c + 46 * u, 0, 0), "head": (20 * c - 40 * u, 0, 0), "tail3": (0, 0, 24 * S(t, 6)), "tail2": (0, 0, 8 * S(t, 6))}, (0, 0, .05 * u)
    clips = {"Idle": (3.2, 48, sway_(1, 7)), "Walk": (1.0, 32, sway_(1, 16)), "Run": (.6, 28, sway_(1, 20)), "Snake dance": (2.4, 64, sway_(2, 22)), "Strike": (1.3, 48, strike), "Spin": (1.2, 40, lambda t: ({"hips": (0, 360 * t * t * (3 - 2 * t), 0), "chest": (0, 0, 14 * np.sin(np.pi * t)), "tail3": (0, 0, 20 * S(t, 4))}, (0, 0, 0)))}
    return dict(name="Naga", color="#FFC24D", categories=V, bones=b, all_clips=clips, clips={}, moves=[("Snake dance", "tada"), ("Strike", "dundun"), ("Spin", "spin")], solids=tongue, face=.45, eyes=eyeballs(.075, .87, .1, .036, 34, squash=(1, 1.1, .6)), iris=eye("#8FD83A", "cute", .12), layers=[layer(body + hood + tail, "#E06A2A", skin, k=60, h=.009)])

# ---------------------------------------------------------------- monsters, spooky ones and a robot

def zorp():
    def skin(p):
        patch(p, "#D6FF9E", .13); p.where(lambda x, y, z: np.where((z > .1) & (y < .572), .04 - np.hypot(x, (y - .572) * 1.1), -1), "#2E5A14", .004); p.where(lambda x, y, z: np.where((z > .1) & (y < .552), .022 - np.hypot(x, (y - .542) * 1.3), -1), "#FF7FA6", .004); blush(p, .155, .59, .12, colour="#58C43A")
        for a, r in (((.12, .78, .08), .018), ((.15, .74, .07), .01), ((-.15, .76, .04), .015), ((0, .72, -.18), .035), ((.08, .62, -.17), .025), ((-.1, .3, -.08), .022)): p.spot(a, r, "#5FBF2E", soft=.006)
    ant = both("ear", lambda s: capsule((s * .07, .81, 0), (s * .115, .92, .01), .014, .011)) + both("ear", lambda s: ellipsoid((s * .122, .945, .012), (.036, .036, .036)))
    return character([("Wiggle", "boing"), ("Moonwalk", "slide"), ("Sway", "ding")], name="Zorp", color="#FFE14D", categories=V, bones=chibi(ear=(.07, .81)), eyes=eyeballs(.088, .675, .155, .066, 18, squash=(1, 1.25, .5)), iris=eye("#1E2A14", "cute"),
        layers=[layer(cat_head(.655, .215, .185, .18)[:3] + ant + [("head", capsule((s * .15, .76, -.01), (s * .215, .86, -.02), .055, .012)) for s in (1, -1)] + trunk(.125, .1) + limbs(.036) + hands(.042) + feet() + [("tail1", capsule((0, .16, -.1), (0, .2, -.2), .036, .03)), ("tail2", capsule((0, .2, -.2), (0, .3, -.25), .03, .022)), ("tail3", ellipsoid((0, .35, -.24), (.036, .036, .036)))], "#8EE04A", skin)])

def fuzzle():
    def fur(p):
        p.where(lambda x, y, z: np.where((z > .06) & (y > .5), .14 - np.hypot(x * .92, (y - .645) * 1.05), -1), "#FFE9DC", .008); m = (p.v[:, 2] > .06) & (np.hypot(p.v[:, 0] * .92, (p.v[:, 1] - .645) * 1.05) < .145); p.fur = np.where(m, .08, 1)
        c = p.c.copy(); u = np.clip((p.v[:, 1] - .1) / .8, 0, 1)[:, None]; tint = rgb("#FF8FD0") * (1 - u) + rgb("#8E7BFF") * u; p.c = np.where(m[:, None], c, tint); patch(p, "#FFD6F0", .11); blush(p, .1, .595, .16, .032)
        p.where(lambda x, y, z: np.where((z > .1) & (np.abs(x) < .085), .0055 - np.abs(y - .575 - 3.2 * x * x), -1), "#5A2540", .003); p.spot((0, .622, .2), .015, "#E86A90", soft=.004)
    horns = [solid("head", (s * .105, .875, 0), (.034, .075, .034), "#FFD34D", rot=(0, 0, -s * 20), taper=.75, gloss=True) for s in (1, -1)]
    tufts = [("head", capsule((.16 * np.sin(a), .67 + .14 * np.cos(a), -.02), (.262 * np.sin(a), .67 + .232 * np.cos(a), -.03), .07, .022)) for a in np.arange(13) * 2 * np.pi / 13 + .24]
    return character([("Wiggle", "boing"), ("Clap", "tada"), ("Headbang", "airhorn")], name="Fuzzle", color="#B7F0D8", categories=V, bones=chibi(), solids=horns + [solid("head", (.035, .567, .192), (.013, .019, .008), "#FFFFFF", taper=.6, rot=(180, 0, 0)), solid("head", (-.035, .567, .192), (.013, .019, .008), "#FFFFFF", taper=.6, rot=(180, 0, 0))], eyes=eyeballs(.074, .67, .163, .05, 14), iris=eye("#2E9BD8", "cute"),
        layers=[layer([("head", ellipsoid((0, .665, 0), (.205, .185, .185)))] + tufts + trunk(.16, .14) + limbs(.056, leg=.062) + hands(.05) + paws() + [("tail1", ellipsoid((0, .19, -.16), (.05, .05, .05)))], "#FFE9DC", fur, fur=1.7, k=36)])

def grumble():
    def skin(p):
        blush(p, .14, .6, .14, colour="#7A5AE0"); p.where(lambda x, y, z: np.where((z > .1) & (np.abs(x) < .095), .0065 - np.abs(y - .548 - 2.4 * x * x), -1), "#1E2A5A", .003); p.spot((0, .625, .23), .05, "#7FA8FF", soft=.03)
        for a, r in (((.15, .74, .07), .013), ((-.13, .52, .12), .012), ((.18, .62, .06), .016), ((-.2, .68, 0), .018)): p.spot(a, r, "#4468D0", soft=.005)
    def vest(p): p.where(lambda x, y, z: np.where(z > .02, .05 - np.abs(x) + (y - .3) * .25, -1), "#F0E2C4", .004); p.where(lambda x, y, z: .006 - np.abs(y - .165), "#4A2F1C", .003); g = np.sin(p.v[:, 0] * 120) * np.sin(p.v[:, 1] * 120); p.c *= (1 + .05 * g)[:, None]
    hair = [("head", capsule((0, .78 + .02 * np.cos(i), .09 - i * .055), (.02 * (-1) ** i, 1.0 - abs(i - 1.5) * .03, .10 - i * .085), .048, .01)) for i in range(5)]
    tusks = [solid("head", (s * .055, .578, .17), (.014, .032, .014), "#FFF6DC", rot=(-8, 0, -s * 6), taper=.8, gloss=True) for s in (1, -1)]
    return character([("Stomp", "boom"), ("Flex", "drumroll"), ("Wiggle", "toot")], {"Stomp": (1.3, 40, stomp)}, name="Grumble", color="#FFB0A0", categories=V, bones=chibi(.15, .375, (.2, .68)), solids=tusks + [solid("hips", (0, .165, .165), (.032, .03, .01), "#FFC933", .4, gloss=True)], eyes=eyeballs(.075, .69, .145, .042, 16), iris=eye("#F2A51E", "human", .16),
        layers=[layer([("head", ellipsoid((0, .66, 0), (.175, .165, .16))), ("head", ellipsoid((0, .565, .06), (.16, .085, .12))), ("chest", capsule((0, .38, 0), (0, .56, 0), .075, .08)), ("head", ellipsoid((0, .625, .185), (.05, .042, .055))), ("head", capsule((-.09, .735, .125), (.09, .735, .125), .03, .03))] + both("ear", lambda s: blob((s * .24, .7, -.01), (.085, .042, .022), (0, 0, s * 24))) + hands(.056, .15) + both("arm", lambda s: capsule((s * .12, .375, 0), (s * .235, .29, .02), .056, .05)) + both("leg", lambda s: capsule((s * .084, .13, 0), (s * .092, .05, 0), .05, .046)) + paws(.096), "#5C86F0", skin),
                layer([("hips", ellipsoid((0, .215, .01), (.172, .12, .155))), ("chest", ellipsoid((0, .335, 0), (.15, .115, .125)))], "#8A5A34", vest), layer(hair, "#FF5E3A", fur=1.4, k=60, h=.009)])

def rattles():
    bone, dark = "#F4EFE2", "#2B2438"
    def skull(p):
        for s in (1, -1): p.where(lambda x, y, z, s=s: np.where(z > .05, .062 - np.hypot(x - s * .078, (y - .675) * .95), -1), dark, .006)
        p.where(lambda x, y, z: np.where(z > .1, .02 - np.hypot(x, (y - .61) * .8) - (y - .61) * .3, -1), dark, .004); p.where(lambda x, y, z: np.where((z > .05) & (np.abs(x) < .085), .0045 - np.abs(y - .548 - x * x), -1), dark, .003)
        for at in (-.06, -.036, -.012, .012, .036, .06): p.where(lambda x, y, z, at=at: np.where((z > .05) & (np.abs(y - .548) < .022), .003 - np.abs(x - at), -1), dark, .002)
        p.where(lambda x, y, z: .0035 - np.abs(x - .05 - .02 * np.sin(y * 90)) - np.maximum(0, np.abs(y - .79) - .04), "#C9BFA6", .002)
    ribs = [("chest", ring((0, .405 - i * .045, .0), .085 - i * .006, .0145, .8, (8, 0, 0))) for i in range(3)] + [("chest", capsule((0, .43, -.06), (0, .29, -.05), .022, .02)), ("hips", capsule((0, .29, -.05), (0, .19, -.02), .02, .022)), ("chest", capsule((0, .42, .07), (0, .31, .066), .015, .012)), ("chest", capsule((0, .42, -.02), (0, .5, 0), .024, .024)), ("chest", capsule((-.1, .43, 0), (.1, .43, 0), .017, .017))]
    pelvis = [("hips", ring((0, .185, 0), .072, .025, .7))]
    arm = both("arm", lambda s: capsule((s * .12, .41, 0), (s * .12, .41, 0.001), .03, .03)) + both("arm", lambda s: capsule((s * .125, .4, 0), (s * .2, .3, .02), .0165, .0165)) + both("hand", lambda s: ellipsoid((s * .205, .29, .02), (.026, .026, .026))) + both("hand", lambda s: ellipsoid((s * .225, .262, .025), (.03, .032, .02))) + [("hand" + n, capsule((s * .225 + t, .25, .03), (s * .235 + t * 1.5, .205, .04), .012, .009)) for s, n in ((1, "L"), (-1, "R")) for t in (-.02, 0, .02)]
    leg = both("leg", lambda s: capsule((s * .065, .175, 0), (s * .065, .175, .001), .03, .03)) + both("leg", lambda s: capsule((s * .068, .17, 0), (s * .073, .06, 0), .018, .018)) + both("foot", lambda s: ellipsoid((s * .075, .05, 0), (.026, .026, .026))) + both("foot", lambda s: ellipsoid((s * .08, .024, .035), (.038, .022, .07)))
    hat = [("head", box((0, .845, -.01), (.175, .012, .165), .011)), ("head", minus(capsule((0, .86, -.01), (0, .96, -.01), .108, .112), box((0, 1.1, 0), (.3, .07, .3)), k=.004))]
    return character([("Robot", "drumroll"), ("Headbang", "rimshot"), ("Moonwalk", "slide")], {"Robot": (4.0, 160, robot)}, name="Rattles", color="#6C63FF", categories=V, bones=chibi(.12, .41), eyes=eyeballs(.078, .675, .145, .034, 10), iris=eye("#3FE0A0", "cute"),
        layers=[layer([("head", ellipsoid((0, .69, -.01), (.18, .165, .175))), ("head", box((0, .565, .05), (.095, .06, .1), .045))], bone, skull), layer(ribs + pelvis + arm + leg, bone, k=110, h=.0075), layer(hat, "#7B3FF2", lambda p: p.where(lambda x, y, z: .014 - np.abs(y - .872), "#FFD34D", .003), k=90)])

def boo():
    def sheet(p):
        p.where(lambda x, y, z: np.where((z > .05) & (y < .6), .05 - np.hypot(x, (y - .565) * .85), -1), "#3A2F55", .004); p.where(lambda x, y, z: np.where((z > .05) & (y < .56), .026 - np.hypot(x, (y - .535) * 1.2), -1), "#FF7F9E", .004); blush(p, .14, .61, .15, .04, "#FF9CC0"); p.where(lambda x, y, z: (.26 - y) * .5, "#B9C6FF", .12)
    hem = [("hips", ellipsoid((.135 * np.sin(a), .1 - .02 * (i % 2), .125 * np.cos(a)), (.05, .09, .05))) for i, a in enumerate(np.arange(10) * np.pi / 5)]
    b = {k: v for k, v in chibi(.14, .4).items() if not k.startswith(("leg", "foot", "tail", "ear"))}; hover = lambda t: (old.idle(t)[0], (0, .07 + .03 * S(t), 0))
    bow = [solid("chest", (s * .035, .455, .155), (.034, .024, .014), "#8E5BFF", rot=(0, 0, s * 14)) for s in (1, -1)] + [solid("chest", (0, .455, .163), (.013, .014, .012), "#FFD34D", gloss=True)]
    return character([("Boo!", "dundun"), ("Sway", "ding"), ("Wiggle", "boing")], {"Idle": (2.8, 48, hover), "Walk": (1.4, 28, old.glide(10, 5)), "Run": (.8, 24, old.glide(24, 7)), "Boo!": (1.8, 64, scare)}, name="Boo", color="#8E7BFF", categories=["VIRAL", "PALS", "FESTIVE"], bones=b, solids=bow, eyes=eyeballs(.08, .675, .165, .048, 14, squash=(.9, 1.35, .5)), iris=eye("#3A2F55", "cute"),
        layers=[layer([("hips", ellipsoid((0, .24, 0), (.165, .17, .155))), ("chest", ellipsoid((0, .4, 0), (.165, .15, .15))), ("head", ellipsoid((0, .65, 0), (.2, .19, .185))), ("head", capsule((0, .8, -.02), (.05, .9, -.05), .07, .02))] + hem + both("arm", lambda s: capsule((s * .12, .4, .02), (s * .215, .34, .05), .05, .046)) + both("hand", lambda s: ellipsoid((s * .24, .325, .06), (.048, .046, .046))), "#FDFDFF", sheet)])

def mia():
    def hair(p): u = np.arctan2(p.v[:, 0], p.v[:, 2]); p.c = p.c * (1 + .35 * np.sin(u * 46 + 4 * np.sin(p.v[:, 1] * 20))[:, None]); p.where(lambda x, y, z: .014 - np.abs(y - .76), "#4A4668", .03)
    def gown(p): p.where(lambda x, y, z: (.2 - y) * .4, "#8F9BC4", .06); p.where(lambda x, y, z: .005 - np.abs(y - .4 - .05 * np.abs(x)), "#B9C4E4", .003)
    def skin(p): blush(p, .1, .59, .14, .034, "#A58AD8"); p.where(lambda x, y, z: np.where(z > .1, .02 - np.hypot(x, (y - .545) * .9), -1), "#3A2238", .003)
    h = [("head", minus(ellipsoid((0, .685, -.02), (.212, .2, .2)), blob((0, .61, .22), (.15, .16, .17)), k=.01)), ("head", ellipsoid((0, .52, -.12), (.17, .22, .08)))]
    for s, n in ((1, "L"), (-1, "R")): h += lock([(s * .12, .78, .1), (s * .175, .62, .1), (s * .165, .46, .1), (s * .15, .33, .105)], (.06, .06, .05, .012), "ear" + n) + lock([(s * .05, .82, .12), (s * .145, .7, .14), (s * .165, .56, .13)], (.045, .036, .01))
    hem = [("hips", capsule((.1 * np.sin(a), .25, .1 * np.cos(a)), (.175 * np.sin(a), .055 + .025 * (i % 2), .165 * np.cos(a)), .06, .03)) for i, a in enumerate(np.arange(11) * 2 * np.pi / 11)]
    b = {k: v for k, v in chibi(.11, .385, (.12, .76)).items() if not k.startswith(("leg", "foot", "tail"))}; hover = lambda t: ({**old.idle(t)[0], "head": (5 + 2 * S(t), 4 * S(t), 9 * S(t))}, (0, .06 + .03 * S(t), 0))
    return character([("Boo!", "dundun"), ("Aura", "crickets"), ("Headbang", "boom")], {"Idle": (3.2, 48, hover), "Walk": (1.4, 28, old.glide(10, 5)), "Run": (.8, 24, old.glide(24, 7)), "Boo!": (1.8, 64, scare)}, name="Midnight Mia", color="#3F3A6B", categories=V, bones=b, eyes=eyeballs(.07, .645, .172, .046, 18, squash=(1, 1.2, .35)), iris=eye("#C43A5A", "anime", .05),
        layers=[layer(SKIN + hands(.036, .11, .385), "#E4E6F6", skin), layer(h, "#1C1930", hair, k=64, h=.009), layer([("chest", ellipsoid((0, .345, 0), (.112, .1, .09))), ("hips", ellipsoid((0, .24, 0), (.14, .12, .125)))] + hem + both("arm", lambda s: capsule((s * .08, .385, 0), (s * .19, .305, .016), .04, .056)), "#F4F6FF", gown, k=46)])

def jolly():
    def skin(p): face_paint(p, mouth="#8E1F2F"); p.where(lambda x, y, z: np.where((z > .08) & (y < .6), .075 - np.hypot(x * .8, (y - .565) * 1.4), -1), "#FF5A5F", .004); p.where(lambda x, y, z: np.where((z > .08) & (y < .572), .05 - np.hypot(x * .8, (y - .572) * 1.3), -1), "#7A1424", .004); [p.where(lambda x, y, z, s=s: np.where(z > .06, .05 - np.abs(x - s * .078) * 2.2 - np.abs(y - .675) * .55, -1), "#3FA8FF", .004) for s in (1, -1)]
    def suit(p):
        p.where(lambda x, y, z: x, "#3F6BFF", .003); g = [((.07, .3, .1), "#FFE14D"), ((-.07, .25, .12), "#FFE14D"), ((.1, .2, .1), "#FFFFFF"), ((-.09, .35, .08), "#FFFFFF"), ((.08, .3, -.1), "#FFE14D"), ((-.08, .24, -.12), "#FFFFFF"), ((.16, .33, .04), "#FFE14D"), ((-.17, .33, .04), "#FFE14D")]
        for a, c in g: p.spot(a, .024, c, soft=.003)
    puffs = [("head", ellipsoid((s * x, y, z), (r, r, r))) for s in (1, -1) for x, y, z, r in ((.185, .73, -.01, .085), (.215, .64, -.03, .075), (.16, .8, -.03, .07), (.12, .66, -.13, .09), (.1, .78, -.1, .08))]
    ruff = [("chest", ellipsoid((.105 * np.sin(a), .445, .1 * np.cos(a)), (.04, .02, .04))) for a in np.arange(10) * np.pi / 5]
    hat = [solid("head", (.05, .915, .03), (.07, .115, .07), "#8E5BFF", rot=(0, 0, -14), taper=.95), solid("head", (.08, 1.03, .03), (.026,) * 3, "#FFE14D"), solid("head", (.026, .82, .03), (.076, .014, .076), "#FFE14D", rot=(0, 0, -14))]
    return character([("Clap", "rimshot"), ("Wiggle", "boing"), ("Slip", "slide")], {"Slip": (1.4, 48, flip)}, name="Jolly", color="#FFE08A", categories=V, bones=chibi(.12), solids=hat + [solid("head", (0, .62, .2), (.034,) * 3, "#FF2F3F", gloss=True)] + [solid("chest", (0, y, .125), (.018, .018, .012), "#FFFFFF") for y in (.37, .3)], eyes=eyeballs(.076, .675, .155, .042, 16, squash=(1, 1.15, .4)), iris=eye("#3FA05A", "cute"),
        layers=[layer(SKIN, "#FFF2EA", skin), layer(puffs, "#FF8A2A", fur=1.2, k=46), layer(ruff, "#FFFFFF", k=60, h=.008), layer(trunk(.145, .12) + both("arm", lambda s: capsule((s * .09, .375, 0), (s * .195, .3, .015), .054, .052)) + both("leg", lambda s: capsule((s * .08, .16, 0), (s * .086, .075, 0), .054, .05)), "#FF4F5E", suit), layer(hands(.046), "#FFFFFF"), layer(both("foot", lambda s: ellipsoid((s * .085, .042, .055), (.062, .042, .12))), "#FFC933", gloss=True)])

def titan():
    red, steel, dark, glow = "#D8283C", "#DDE4F0", "#2A3044", "#FFD21F"; P = []
    def b(bone, c, half, colour=steel, r=.012, rot=(0, 0, 0)): P.append((bone, c, half, colour, r, rot))
    b("hips", (0, .215, 0), (.085, .035, .06), dark); b("hips", (0, .19, .05), (.04, .045, .02), red); b("chest", (0, .285, 0), (.06, .045, .05), dark); b("chest", (0, .385, 0), (.135, .075, .09), "#2F5BEA", .016); b("chest", (0, .40, .085), (.085, .045, .02), steel, .01); b("chest", (0, .33, .07), (.05, .025, .03), red, .008)
    for s, n in ((1, "L"), (-1, "R")):
        b("hips", (s * .085, .165, 0), (.035, .05, .05), steel, .01, (0, 0, s * 12)); b("chest", (s * .09, .47, -.06), (.02, .075, .022), steel, .008, (-14, 0, -s * 14))
        b("arm" + n, (s * .19, .42, 0), (.06, .055, .068), red, .016, (0, 0, -s * 14)); b("arm" + n, (s * .2, .345, .0), (.03, .05, .03), dark); b("hand" + n, (s * .225, .275, .02), (.045, .055, .046), steel, .012); b("hand" + n, (s * .23, .21, .025), (.032, .026, .034), dark, .01)
        b("leg" + n, (s * .075, .125, 0), (.034, .045, .036), dark); b("foot" + n, (s * .08, .085, .0), (.05, .06, .052), "#2F5BEA", .012); b("foot" + n, (s * .082, .025, .025), (.056, .026, .085), red, .012); b("foot" + n, (s * .08, .13, .045), (.028, .022, .02), glow, .006)
        b("chest", (s * .13, .46, -.11), (.07, .016, .026), red, .006, (0, s * 14, s * 34)); b("ear" + n, (s * .075, .735, .04), (.012, .075, .012), glow, .005, (0, 0, -s * 40)); b("head", (s * .118, .625, 0), (.022, .045, .045), red, .01)
    b("head", (0, .61, 0), (.105, .09, .095), steel, .022); b("head", (0, .69, -.005), (.04, .03, .085), red, .01); b("head", (0, .555, .085), (.05, .03, .025), dark, .008); b("head", (0, .548, .105), (.022, .022, .014), red, .006); b("head", (0, .615, .085), (.088, .026, .016), "#141826", .008); b("head", (0, .655, .085), (.095, .016, .022), steel, .006, (12, 0, 0)); b("chest", (0, .48, 0), (.035, .04, .035), dark)
    groups = {}
    for bone, c, half, colour, r, rot in P: groups.setdefault(colour, []).append((bone, box(c, half, r, rot)))
    def panel(p): g = np.minimum(np.abs((p.v[:, 1] * 14) % 1 - .5), np.abs((p.v[:, 0] * 11 + .5) % 1 - .5)); p.c = p.c * (1 - .28 * np.clip(1 - g / .035, 0, 1))[:, None]
    layers = [dict(layer(g, colour, panel if colour != glow else None, gloss=True, k=220, h=.0065), stiff=400) for colour, g in groups.items()]
    lights = [solid("head", (s * .045, .618, .103), (.032, .011, .006), "#5CF2FF", .6, rot=(0, 0, s * 10), gloss=True) for s in (1, -1)] + [solid("chest", (0, .4, .108), (.026, .026, .012), "#5CF2FF", gloss=True), solid("chest", (0, .4, .104), (.036, .036, .01), dark)]
    return character([("Robot", "drumroll"), ("Flex", "boom"), ("Stomp", "airhorn")], {"Robot": (4.0, 160, robot), "Stomp": (1.3, 40, stomp)}, name="Titan 7", legs=0, color="#9AD0FF", categories=V, bones=chibi(.17, .41, (.06, .7), .49), solids=lights, eyes=None, layers=layers, target=16000)

# ---------------------------------------------------------------- the earlier characters, repainted in the studio

def repaint(make, categories=None, fur=.8, out=0.0):
    def go():
        c = make(); e = c["eyes"]; n = [m[0] for m in c["moves"]]
        return dict(name=c["name"], color=c["color"], categories=categories or c.get("categories", ["PALS"]), hot=False, bones=c["bones"], clips=c["clips"], moves=c["moves"], solids=c.get("solids", []),
                    layers=[layer(c["shapes"], c["base"], c["paint"], fur=fur)], eyes=eyeballs(e["x"], e["y"], e["z"] + out, e["r"], 12, squash=e["squash"]), iris=eye(e["iris"], "cute"), target=11000, size=768)
    return go

SHELVES = dict(bananacat="VIRAL CATS", snowy="VIRAL CATS", kaju="VIRAL CATS", mochi="CATS", breadley="VIRAL CATS", babbar="VIRAL PALS", bibbo="VIRAL MONSTERS", volt="VIRAL RIDES", hana="VIRAL ANIME", kai="VIRAL ANIME", titan="VIRAL ANIME MONSTERS",
               santa="VIRAL FESTIVE", piney="VIRAL FESTIVE", ginger="VIRAL FESTIVE", jingle="FESTIVE PALS", pengu="VIRAL FESTIVE PALS", shibu="VIRAL PALS", capo="VIRAL PALS", sharky="VIRAL PALS", fuzzle="VIRAL MONSTERS", nacho="VIRAL PALS", rexy="VIRAL MONSTERS", bubba="VIRAL PALS",
               zorp="MONSTERS", rattles="VIRAL SPOOKY", foxy="PALS", boo="SPOOKY", mia="VIRAL SPOOKY", jolly="SPOOKY", crocky="PALS", naga="PALS", ember="MONSTERS", croak="PALS", bubbles="PALS", grumble="MONSTERS", pippa="PALS", bao="PALS", twinkle="PALS", rocco="VIRAL PALS", quackson="VIRAL PALS", polpo="VIRAL MONSTERS", gufo="VIRAL MONSTERS", slippy="PALS", dumpling="PALS")

CAST2 = dict(shibu=shibu, capo=capo, sharky=sharky, fuzzle=fuzzle, titan=titan, nacho=nacho, pengu=pengu, rexy=rexy, bubba=bubba, zorp=zorp, rattles=rattles, foxy=foxy, boo=boo, mia=mia, jolly=jolly, crocky=crocky, naga=naga, ember=ember, croak=croak, bubbles=bubbles, grumble=grumble, pippa=pippa,
             mochi=repaint(old.mochi, out=.016), bao=repaint(old.bao), jingle=repaint(old.jingle, ["FESTIVE", "PALS"]), twinkle=repaint(old.twinkle, fur=.4), rocco=repaint(old.rocco, V), breadley=repaint(old.breadley, V), quackson=repaint(old.quackson, V, .35), polpo=repaint(old.polpo, V, 0), gufo=repaint(old.gufo, V), slippy=repaint(old.slippy, V, 0), dumpling=repaint(old.dumpling, V, .15))
