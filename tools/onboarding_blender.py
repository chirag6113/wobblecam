"""Runs inside Blender for people.py: sets up one welcome scene and photographs it. X is right, -Y is towards the camera, Z is up."""
import sys
from math import atan2, cos, pi, radians, sin
from pathlib import Path
import bpy
from mathutils import Matrix, Vector

scene_name, people, cast, png, quick = sys.argv[sys.argv.index("--") + 1:]
people, cast, quick = Path(people), Path(cast), quick == "1"
bpy.ops.object.select_all(action="SELECT"); bpy.ops.object.delete()
S = bpy.context.scene

def colour(h, a=1): c = [int(h[i:i + 2], 16) / 255 for i in (1, 3, 5)]; return [x / 12.92 if x <= .04045 else ((x + .055) / 1.055) ** 2.4 for x in c] + [a]
def material(h, rough=.6, glow=0):
    m = bpy.data.materials.new("m"); m.use_nodes = True; b = m.node_tree.nodes["Principled BSDF"]; b.inputs["Base Color"].default_value = colour(h); b.inputs["Roughness"].default_value = rough
    if glow: b.inputs["Emission Color"].default_value = colour(h); b.inputs["Emission Strength"].default_value = glow
    return m
def finish(o, mat, round_=0):
    o.data.materials.append(mat if not isinstance(mat, str) else material(mat))
    if round_: m = o.modifiers.new("round", "BEVEL"); m.width = round_; m.segments = 5; m.limit_method = "NONE"
    for p in o.data.polygons: p.use_smooth = True
    return o
def cube(at, size, mat, round_=.02, rot=(0, 0, 0)): bpy.ops.mesh.primitive_cube_add(size=1, location=at, rotation=[radians(x) for x in rot]); o = bpy.context.object; o.scale = size; bpy.ops.object.transform_apply(location=False, rotation=False, scale=True); return finish(o, mat, round_)
def ball(at, size, mat): bpy.ops.mesh.primitive_uv_sphere_add(segments=40, ring_count=24, location=at); o = bpy.context.object; o.scale = size if isinstance(size, tuple) else (size,) * 3; return finish(o, mat)
def rod(a, b, r, mat, r2=None): a, b = Vector(a), Vector(b); bpy.ops.mesh.primitive_cone_add(vertices=40, radius1=r, radius2=r if r2 is None else r2, depth=(b - a).length, location=(a + b) / 2); o = bpy.context.object; o.rotation_euler = (b - a).to_track_quat("Z", "Y").to_euler(); return finish(o, mat, .004 if r2 is None else 0)

def add(glb, at, turn, size=1.0, clip="Idle", when=0.0):
    """Brings in a model, holds one moment of one of its moves, and returns its armature."""
    for a in list(bpy.data.actions): bpy.data.actions.remove(a)
    before = set(bpy.data.objects); bpy.ops.import_scene.gltf(filepath=str(glb)); new = [o for o in bpy.data.objects if o not in before]; arm = next(o for o in new if o.type == "ARMATURE")
    act = next((a for a in bpy.data.actions if a.name.split("_")[0] == clip or a.name.startswith(clip)), None)
    for t in list(arm.animation_data.nla_tracks) if arm.animation_data else []: arm.animation_data.nla_tracks.remove(t)
    arm.animation_data.action = act
    if getattr(act, "slots", None): arm.animation_data.action_slot = act.slots[0]
    lo, hi = act.frame_range; S.frame_set(int(lo + (hi - lo) * when)); bpy.context.view_layer.update()
    pose = {b.name: b.matrix_basis.copy() for b in arm.pose.bones}; arm.animation_data_clear()
    for b in arm.pose.bones: b.matrix_basis = pose[b.name]
    for o in new:
        if o.type != "MESH": continue
        for s in o.material_slots:
            if s.material and s.material.use_nodes and not any(n.type == "TEX_IMAGE" for n in s.material.node_tree.nodes) and o.data.color_attributes:
                t = s.material.node_tree; n = t.nodes.new("ShaderNodeVertexColor"); n.layer_name = o.data.color_attributes[0].name; t.links.new(n.outputs[0], t.nodes["Principled BSDF"].inputs["Base Color"])
    top = next(o for o in new if o.parent is None); top.matrix_world = Matrix.Translation(at) @ Matrix.Rotation(radians(turn), 4, "Z") @ Matrix.Scale(size, 4) @ top.matrix_world; bpy.context.view_layer.update(); return arm
def joint(arm, name): return arm.matrix_world @ arm.pose.bones[name].head
def phone(at, towards, screen=None, up=(0, 0, 1), size=1.0):
    """A phone whose screen faces `towards`."""
    f = Vector(towards).normalized(); u = Vector(up); r = u.cross(f).normalized(); u = f.cross(r); M = Matrix((r, f, u)).transposed().to_4x4(); M.translation = at
    def part(c, s, mat, rr): o = cube((0, 0, 0), s, mat, rr); o.matrix_world = M @ Matrix.Translation(Vector(c) * size) @ Matrix.Scale(size, 4); return o
    part((0, 0, 0), (.098, .011, .2), material("#1B1A24", .3), .0052)
    part((.028, -.0075, .07), (.032, .006, .045), material("#34323F", .3), .0028)
    for z in (.058, .082): part((.028, -.011, z), (.016, .003, .016), material("#0A0A10", .1), .0014)
    bpy.ops.mesh.primitive_plane_add(size=1); o = bpy.context.object; o.data.transform(Matrix.Rotation(-pi / 2, 4, "X")); o.data.transform(Matrix.Diagonal((-.09, 1, .188, 1))); o.matrix_world = M @ Matrix.Translation((0, .0062 * size, 0)) @ Matrix.Scale(size, 4)
    m = material("#FFFFFF", .4); o.data.materials.append(m); b = m.node_tree.nodes["Principled BSDF"]; b.inputs["Emission Strength"].default_value = 1.0; b.inputs["Base Color"].default_value = (0, 0, 0, 1)
    if screen:
        for l in o.data.uv_layers.active.data: l.uv.y = 1 - l.uv.y
        t = m.node_tree.nodes.new("ShaderNodeTexImage"); t.image = bpy.data.images.load(screen); m.node_tree.links.new(t.outputs[0], b.inputs["Emission Color"])
    else: b.inputs["Emission Color"].default_value = colour("#BBD4FF")
    return o
def lens_marks(at, w, h, cam):
    """The corners of a viewfinder round the character, which is what says it is only on the phone."""
    turn = atan2(cam[0] - at[0], -(cam[1] - at[1])); m = material("#FFFFFF", .5, 1.2); x_ = Vector((cos(turn), sin(turn), 0))
    for sx in (-1, 1):
        for sz in (0, 1):
            c = Vector(at) + x_ * sx * w / 2 + Vector((0, 0, sz * h)); d = -1 if sz else 1; rod(c, c - x_ * sx * .14, .010, m); rod(c, c + Vector((0, 0, d * .14)), .010, m); ball(c, .0102, m)

def light(at, power, size, tint="#FFFFFF", aim=(0, 0, .6)):
    d = bpy.data.lights.new("l", "AREA"); d.energy = power; d.size = size; d.color = colour(tint)[:3]; o = bpy.data.objects.new("l", d); S.collection.objects.link(o); o.location = at; o.rotation_euler = (Vector(aim) - Vector(at)).to_track_quat("-Z", "Y").to_euler()
def camera(at, aim, lens):
    c = bpy.data.cameras.new("c"); c.lens = lens; c.sensor_fit = "HORIZONTAL"; o = bpy.data.objects.new("c", c); S.collection.objects.link(o); o.location = at; o.rotation_euler = (Vector(aim) - Vector(at)).to_track_quat("-Z", "Y").to_euler(); S.camera = o; return o
def room(wall, floor, skirting="#FFFFFF"):
    cube((0, 2.1, 1.5), (9, .1, 4), wall, 0); cube((0, 0, -.05), (9, 6, .1), floor, 0); cube((0, 2.03, .06), (9, .04, .12), skirting, .008)
def rug(at, r, colours):
    for i, c in enumerate(colours): bpy.ops.mesh.primitive_cylinder_add(vertices=96, radius=r * (1 - i * .24), depth=.02 + i * .003, location=(at[0], at[1], .008)); finish(bpy.context.object, material(c, .95), .004)
def plant(at, h=1.0):
    rod((*at, 0), (*at, .26 * h), .12 * h, "#F5F1EA", .15 * h)
    for i in range(11):
        t = i * 2.4; l = (.34 + .05 * (i % 3)) * h; o = ball((at[0] + sin(t) * .15 * h, at[1] + cos(t) * .15 * h, (.46 + .035 * i) * h), (.055 * h, .013 * h, l * .52), ["#3E9B5C", "#57B56F", "#2F8450"][i % 3]); o.rotation_euler = (-.55 * cos(t), .55 * sin(t), -t)
def sofa(at, c, d):
    x, y = at; cube((x, y, .2), (1.75, .7, .22), c, .07); cube((x, y + .3, .5), (1.75, .2, .5), c, .08)
    for s in (-1, 1): cube((x + s * .84, y, .33), (.18, .72, .42), c, .08); cube((x + s * .38, y - .05, .35), (.72, .6, .15), d, .06)
def frame(x, z, w, h, c, pic): cube((x, 2.04, z), (w, .03, h), c, .008); cube((x, 2.02, z), (w - .07, .02, h - .07), pic, .004)

screen = None
def shoot(path, w, h, samples):
    S.render.engine = "CYCLES"; S.cycles.samples = samples; S.cycles.use_denoising = True; S.render.resolution_x, S.render.resolution_y = w, h; S.render.filepath = path; S.render.image_settings.file_format = "PNG"; S.view_settings.view_transform = "Standard"; S.view_settings.exposure = .0
    try:
        p = bpy.context.preferences.addons["cycles"].preferences; p.compute_device_type = "CUDA"; p.get_devices()
        for d in p.devices: d.use = True
        S.cycles.device = "GPU" if any(d.type == "CUDA" for d in p.devices) else "CPU"
    except Exception: S.cycles.device = "CPU"
    bpy.ops.render.render(write_still=True)

S.world = bpy.data.worlds.new("w"); S.world.use_nodes = True; bg = S.world.node_tree.nodes["Background"]
def sky(c, k): bg.inputs[0].default_value = colour(c); bg.inputs[1].default_value = k

if scene_name == "couple":
    sky("#FFF1E0", .55); room("#FFD9C2", "#E9C39B"); sofa((.55, 1.45), "#6C8DE0", "#8BA6EC"); plant((-1.25, 1.55), 1.25); frame(-.45, 1.75, .5, .62, "#FFFFFF", "#8FD3C8"); frame(.2, 1.85, .42, .42, "#FFFFFF", "#FFC86B"); rug((-.2, .1), 1.15, ["#FFF6EC", "#F6A48F", "#FFF6EC"])
    cam = (-.05, -4.3, 1.02); cat = (-.56, -.1, 0); add(cast / "bananacat/model.glb", cat, 22, .84, "Sway", .25)
    r = add(people / "riya/model.glb", (.33, .10, 0), -58, 1.0); add(people / "arjun/model.glb", (.72, .42, 0), -30, 1.10)
    h = (joint(r, "handL") + joint(r, "handR")) / 2; back = joint(r, "head") - h; back.z = back.length * .12; back.normalize(); phone(h - back * .03 + Vector((0, 0, .05)), back, size=1.15)
    lens_marks((cat[0], cat[1] - .05, .02), .80, 1.02, cam); light((-2.2, -2.6, 3), 130, 2.2, "#FFF0DC"); light((2.6, -2.2, 2.2), 60, 2.4, "#DDE6FF"); camera(cam, (.02, 0, .66), 63)
elif scene_name == "friends":
    sky("#E6E0FF", .6); room("#B9A6FF", "#8E79E6", "#D8CDFF"); frame(-.95, 1.6, .55, .7, "#FFFFFF", "#FF8FB5"); frame(.95, 1.65, .5, .5, "#FFFFFF", "#FFD15C"); plant((1.5, 1.5), 1.15); rug((0, .1), 1.3, ["#FFE08A", "#FF9E7A", "#FFE08A"])
    for i in range(9): rod((-1.6 + i * .4, 1.95, 2.35 - .12 * sin(i * pi / 8) * 2), (-1.2 + i * .4, 1.95, 2.35 - .12 * sin((i + 1) * pi / 8) * 2), .006, "#5A4A9A"); ball((-1.6 + i * .4, 1.93, 2.28 - .12 * sin(i * pi / 8) * 2), .045, material(["#FFE27A", "#FF8FB5", "#8FE3FF"][i % 3], .4, 2.2))
    add(cast / "babbar/model.glb", (0, .12, 0), 0, .92, "Aura", .25); add(people / "dev/model.glb", (-.66, .25, 0), 16, 1.10); add(people / "meera/model.glb", (.66, .25, 0), -16, 1.03)
    light((-2.4, -2.6, 3), 125, 2.2, "#FFF2E0"); light((2.6, -2.4, 2.4), 85, 2.2, "#FFD9EC"); close = camera((0, -3.5, .85), (0, 0, .62), 62); small = str(Path(png).with_name("screen.png")); shoot(small, 540, 1128, 16 if quick else 48)
    at = Vector((.02, -1.75, .36)); phone(at, (0, -1, .10), small, size=1.95)
    for t in (-.5, pi / 2, pi + .5): rod(at + Vector((0, .03, -.20)), (at.x + cos(t) * .22, at.y + .05 + sin(t) * .2, -.02), .012, material("#2A2838", .4))
    camera((0, -4.5, 1.12), (0, 0, .66), 66)
else:
    sky("#FFE9D6", .5); room("#2F6B57", "#B9835A", "#F2E9DA"); rug((-.15, .05), 1.15, ["#FFF4E6", "#D9364A", "#FFF4E6"]); x, y = -1.15, 1.25
    rod((x, y, 0), (x, y, .3), .07, "#7A4B2E")
    for z, r, h in ((.25, .62, .75), (.65, .5, .7), (1.05, .37, .62), (1.4, .24, .5)): rod((x, y, z), (x, y, z + h), r, material("#2C9A58", .9), 0)
    for i in range(34): t = i * 2.4; z = .34 + i * .040; r = .60 * (1 - (z - .25) / 1.75) + .02; ball((x + r * cos(t), y + r * sin(t), z), .042, material(["#FFD24A", "#FF4D5E", "#FFFFFF", "#6FC3FF"][i % 4], .25, .25))
    ball((x, y, 1.93), .075, material("#FFD83A", .3, 2.5)); cube((1.25, 1.75, .42), (.95, .3, .84), "#8E4A3A", .02); cube((1.25, 1.62, .34), (.5, .12, .5), material("#2A1512", .9), .02); cube((1.25, 1.7, .88), (1.15, .42, .09), "#F2E9DA", .02)
    for i, (c, h_) in enumerate((("#FF8A3C", .2), ("#FFC83A", .3), ("#FF7A2E", .17))): rod((1.14 + i * .1, 1.54, .1), (1.14 + i * .1, 1.54, .1 + h_), .055, material(c, .5, 2.2), 0)
    for i, c in enumerate(("#E8465A", "#2FA866", "#FFC83A")): cube((-.72 + i * .22, .95 + .1 * (i % 2), .1), (.19, .19, .2), c, .012); cube((-.72 + i * .22, .95 + .1 * (i % 2), .1), (.2, .035, .205), "#FFFFFF", .004)
    cam = (.1, -4.3, 1.05); s = (-.62, .06, 0); add(cast / "santa/model.glb", s, 14, .98, "Wave", .15); add(people / "anu/model.glb", (-.06, .0, 0), 4, .74); p = add(people / "papa/model.glb", (.70, -.12, 0), -66, 1.14)
    h = (joint(p, "handL") + joint(p, "handR")) / 2; back = joint(p, "head") - h; back.z = back.length * .12; back.normalize(); phone(h - back * .03 + Vector((0, 0, .05)), back, size=1.2)
    lens_marks((s[0], s[1] - .05, .02), .80, 1.14, cam); light((-2.2, -2.8, 3), 135, 2.2, "#FFE9CC"); light((2.6, -2.2, 2.2), 70, 2.2, "#FFE0D0"); light((1.25, 1.2, .5), 14, .5, "#FF9A4A", (0, 0, .5)); camera(cam, (-.02, 0, .68), 63)
if quick: shoot(png, 540, 760, 24)
else: shoot(png, 1080, 1520, 128)
