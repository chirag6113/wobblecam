"""Runs inside Blender for studio.py: simplifies each layer and lays its surface out flat for the texture."""
import sys
import bpy
import numpy as np

src, dst = sys.argv[sys.argv.index("--") + 1:]
with np.load(src) as z: V, F, L, target = z["v"], z["f"], z["l"], int(z["target"])
bpy.ops.object.select_all(action="SELECT"); bpy.ops.object.delete()
objects = []
for i in np.unique(L):
    f = F[L == i]; keep, inv = np.unique(f, return_inverse=True)
    mesh = bpy.data.meshes.new(f"layer{i}"); mesh.from_pydata(V[keep].tolist(), [], inv.reshape(-1, 3).tolist()); mesh.update()
    o = bpy.data.objects.new(f"layer{i}", mesh); bpy.context.collection.objects.link(o); objects.append((int(i), o))
    d = o.modifiers.new("simplify", "DECIMATE"); d.ratio = min(1.0, target / len(F)); d.use_collapse_triangulate = True
    bpy.ops.object.select_all(action="DESELECT"); o.select_set(True); bpy.context.view_layer.objects.active = o
    bpy.ops.object.modifier_apply(modifier="simplify")
bpy.ops.object.select_all(action="DESELECT")
for _, o in objects: o.select_set(True)
bpy.context.view_layer.objects.active = objects[0][1]
bpy.ops.object.mode_set(mode="EDIT"); bpy.ops.mesh.select_all(action="SELECT")
bpy.ops.uv.smart_project(angle_limit=1.15, island_margin=.006, area_weight=.3, correct_aspect=True, scale_to_bounds=False)
bpy.ops.object.mode_set(mode="OBJECT")

vs, fs, uvs, ls, off = [], [], [], [], 0
for i, o in objects:
    m = o.data; m.calc_loop_triangles()
    n = len(m.loops); vi = np.empty(n, "i4"); m.loops.foreach_get("vertex_index", vi)
    uv = np.empty(n * 2, "f4"); m.uv_layers.active.data.foreach_get("uv", uv); uv = uv.reshape(-1, 2)
    co = np.empty(len(m.vertices) * 3, "f4"); m.vertices.foreach_get("co", co); co = co.reshape(-1, 3)
    tri = np.empty(len(m.loop_triangles) * 3, "i4"); m.loop_triangles.foreach_get("loops", tri)
    # One vertex per (position, place on the texture) pair, so seams split and everything else stays shared.
    key = np.c_[vi, np.round(uv * 1e5).astype("i8")]; u, first, inv = np.unique(key, axis=0, return_index=True, return_inverse=True)
    vs.append(co[vi[first]]); uvs.append(uv[first]); fs.append(inv.reshape(-1)[tri].reshape(-1, 3) + off); ls.append(np.full(len(first), i)); off += len(first)
np.savez(dst, v=np.concatenate(vs).astype("f8"), f=np.concatenate(fs), uv=np.concatenate(uvs).astype("f8"), l=np.concatenate(ls))
