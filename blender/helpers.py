"""Shared Blender helpers for make_machine.py: materials, simple meshes, joining and previews."""
import math
import os
import sys

import bmesh
import bpy
import numpy as np
from mathutils import Matrix, Vector, noise

rng = np.random.default_rng(7)




# ---------------------------------------------------------------- helpers

def srgb(hex_code):
    h = hex_code.lstrip("#")
    c = [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    return [x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4 for x in c] + [1.0]


def material(name, color="#ffffff", rough=0.5, metal=0.0, emit=None, emit_strength=1.0, texture=None, coat=0.0):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    bsdf = m.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Base Color"].default_value = srgb(color)
    bsdf.inputs["Roughness"].default_value = rough
    bsdf.inputs["Metallic"].default_value = metal
    if coat:
        bsdf.inputs["Coat Weight"].default_value = coat
        bsdf.inputs["Coat Roughness"].default_value = 0.08
    if emit:
        bsdf.inputs["Emission Color"].default_value = srgb(emit)
        bsdf.inputs["Emission Strength"].default_value = emit_strength
    if texture is not None:
        node = m.node_tree.nodes.new("ShaderNodeTexImage")
        node.image = texture
        m.node_tree.links.new(node.outputs["Color"], bsdf.inputs["Base Color"])
    return m


def image(name, rgb):
    """rgb: float array (h, w, 3) in sRGB 0..1, row 0 at the bottom."""
    h, w, _ = rgb.shape
    img = bpy.data.images.new(name, w, h, alpha=True)
    rgba = np.ones((h, w, 4), dtype=np.float32)
    rgba[..., :3] = np.clip(rgb, 0, 1)
    img.pixels.foreach_set(rgba.ravel())
    img.pack()
    return img


def hexrgb(h):
    return np.array([int(h[i:i + 2], 16) / 255 for i in (1, 3, 5)], dtype=np.float32)


def link(obj):
    bpy.context.collection.objects.link(obj)
    return obj


def obj_from_bmesh(name, bm, mat, smooth=True, sharp_deg=38):
    bm.normal_update()
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    if smooth:
        for p in me.polygons:
            p.use_smooth = True
        me.set_sharp_from_angle(angle=math.radians(sharp_deg))
    me.materials.append(mat)
    return link(bpy.data.objects.new(name, me))


def lathe(name, profile, mat, segments=48, radius_fn=None, uv=True, smooth=True, sharp_deg=38):
    """Surface of revolution. profile: [(r, z)] from bottom to top. radius_fn(angle, z) scales r."""
    bm = bmesh.new()
    uv_layer = bm.loops.layers.uv.new("UVMap")
    zs = [p[1] for p in profile]
    zmin, zmax = min(zs), max(zs)
    rings = []
    for r, z in profile:
        ring = []
        for s in range(segments):
            a = 2 * math.pi * s / segments
            k = radius_fn(a, z) if radius_fn else 1.0
            ring.append(bm.verts.new((r * k * math.sin(a), -r * k * math.cos(a), z)))
        rings.append(ring)
    for i in range(len(rings) - 1):
        for s in range(segments):
            t = (s + 1) % segments
            try:
                f = bm.faces.new((rings[i][s], rings[i][t], rings[i + 1][t], rings[i + 1][s]))
            except ValueError:
                continue
            if uv:
                us = [s / segments, (s + 1) / segments, (s + 1) / segments, s / segments]
                vs = [(profile[i][1] - zmin) / max(1e-6, zmax - zmin)] * 2 + [(profile[i + 1][1] - zmin) / max(1e-6, zmax - zmin)] * 2
                for loop, u, v in zip(f.loops, us, vs):
                    loop[uv_layer].uv = (u, v)
    # Cap the ends if they are not already closed to a point.
    for ring, (r, _) in ((rings[0], profile[0]), (rings[-1], profile[-1])):
        if r > 1e-4:
            try:
                bm.faces.new(ring if ring is rings[-1] else list(reversed(ring)))
            except ValueError:
                pass
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-6)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    return obj_from_bmesh(name, bm, mat, smooth, sharp_deg)


def box(name, size, mat, loc=(0, 0, 0), bevel=0.006, segments=3, rot=(0, 0, 0)):
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1.0)
    bmesh.ops.scale(bm, vec=size, verts=bm.verts)
    if bevel:
        bmesh.ops.bevel(bm, geom=list(bm.edges), offset=bevel, segments=segments, affect="EDGES", profile=0.5)
    o = obj_from_bmesh(name, bm, mat)
    o.location = loc
    o.rotation_euler = rot
    return o


def torus(name, major, minor, mat, loc=(0, 0, 0), rot=(0, 0, 0), seg=64, side=16):
    bm = bmesh.new()
    rings = []
    for i in range(seg):
        a = 2 * math.pi * i / seg
        ring = []
        for j in range(side):
            b = 2 * math.pi * j / side
            r = major + minor * math.cos(b)
            ring.append(bm.verts.new((r * math.cos(a), r * math.sin(a), minor * math.sin(b))))
        rings.append(ring)
    for i in range(seg):
        for j in range(side):
            bm.faces.new((rings[i][j], rings[(i + 1) % seg][j], rings[(i + 1) % seg][(j + 1) % side], rings[i][(j + 1) % side]))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    o = obj_from_bmesh(name, bm, mat, True, 80)
    o.location = loc
    o.rotation_euler = rot
    return o


def sphere(name, radius, mat, loc=(0, 0, 0), scale=(1, 1, 1), seg=48, rings=32, deform=None):
    profile = [(radius * math.sin(math.pi * i / rings), -radius * math.cos(math.pi * i / rings)) for i in range(rings + 1)]
    o = lathe(name, profile, mat, segments=seg, sharp_deg=80)
    if deform:
        for v in o.data.vertices:
            v.co = deform(v.co)
    o.location = loc
    o.scale = scale
    return o


def tube(name, points, radius, mat, sides=10):
    """A round tube along a polyline."""
    curve = bpy.data.curves.new(name, "CURVE")
    curve.dimensions = "3D"
    curve.bevel_depth = radius
    curve.bevel_resolution = max(1, sides // 4)
    curve.use_fill_caps = True
    spline = curve.splines.new("POLY")
    spline.points.add(len(points) - 1)
    for p, co in zip(spline.points, points):
        p.co = (*co, 1)
    tmp = link(bpy.data.objects.new(name + "_c", curve))
    dg = bpy.context.evaluated_depsgraph_get()
    me = bpy.data.meshes.new_from_object(tmp.evaluated_get(dg))
    bpy.data.objects.remove(tmp)
    me.materials.clear()
    me.materials.append(mat)
    for p in me.polygons:
        p.use_smooth = True
    return link(bpy.data.objects.new(name, me))


def star(name, outer, inner, depth, mat, loc, points=5):
    bm = bmesh.new()
    front, back = [], []
    for i in range(points * 2):
        a = math.pi / 2 + math.pi * i / points
        r = outer if i % 2 == 0 else inner
        front.append(bm.verts.new((r * math.cos(a), 0, r * math.sin(a))))
        back.append(front[-1])
    cf = bm.verts.new((0, -depth, 0))
    cb = bm.verts.new((0, depth, 0))
    n = len(front)
    for i in range(n):
        bm.faces.new((front[i], front[(i + 1) % n], cf))
        bm.faces.new((front[(i + 1) % n], front[i], cb))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    o = obj_from_bmesh(name, bm, mat, False)
    o.location = loc
    return o


def gold(name="gold", rough=0.24):
    return material(name, "#F2BC4A", rough=rough, metal=1.0)


# ---------------------------------------------------------------- models


def clear():
    bpy.ops.wm.read_factory_settings(use_empty=True)


def triangles():
    dg = bpy.context.evaluated_depsgraph_get()
    total = 0
    for o in bpy.context.collection.objects:
        if o.type == "MESH":
            me = o.evaluated_get(dg).to_mesh()
            me.calc_loop_triangles()
            total += len(me.loop_triangles)
    return total


def join_by_material():
    """One mesh per model keeps draw calls low: the app only ever moves the model as a whole."""
    objs = [o for o in bpy.context.collection.objects if o.type == "MESH"]
    bpy.ops.object.select_all(action="DESELECT")
    for o in objs:
        o.select_set(True)
        if "UVMap" not in o.data.uv_layers:
            o.data.uv_layers.new(name="UVMap")
    bpy.context.view_layer.objects.active = objs[0]
    bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)
    bpy.ops.object.join()
    return bpy.context.view_layer.objects.active


def preview(name, tall):
    scene = bpy.context.scene
    cam = bpy.data.cameras.new("cam")
    cam.lens = 85
    co = link(bpy.data.objects.new("cam", cam))
    target = Vector((0, 0, tall * 0.5))
    co.location = target + Vector((0.45, -1.35, 0.42)) * max(0.75, tall / 0.45)
    co.rotation_euler = (target - co.location).to_track_quat("-Z", "Y").to_euler()
    scene.camera = co
    for energy, rot in ((3.2, (0.8, 0.0, 0.6)), (1.4, (1.1, 0.0, -1.2)), (1.2, (-0.6, 0.0, 2.6))):
        light = bpy.data.lights.new("sun", "SUN")
        light.energy = energy
        link(bpy.data.objects.new("sun", light)).rotation_euler = rot
    world = bpy.data.worlds.new("w")
    world.use_nodes = True
    world.node_tree.nodes["Background"].inputs["Color"].default_value = srgb("#5A6480")
    world.node_tree.nodes["Background"].inputs["Strength"].default_value = 0.9
    scene.world = world
    scene.render.engine = "BLENDER_EEVEE"
    scene.render.resolution_x = 420
    scene.render.resolution_y = 480
    scene.view_settings.view_transform = "Standard"
    scene.render.filepath = os.path.join(PREVIEW, name + ".png")
    bpy.ops.render.render(write_still=True)
