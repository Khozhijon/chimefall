"""Model Chimefall's cabinet, funnel and bowl in Blender and export them as GLB.

Every shape and texture is generated here: nothing downloaded. Helpers are shared with
make_models.py. Run:  Blender --background --factory-startup --python make_machine.py -- <out> [preview]

Convention: metres; Blender -Y is the front (the user's side). The cabinet's origin is the centre of
the board; the funnel's is the resting marble; the bowl's is its rim centre.
"""
import math
import os
import sys

import bmesh
import bpy
import numpy as np
from mathutils import Vector, noise

HERE = os.path.dirname(os.path.abspath(__file__))
ARGS = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
OUT = ARGS[0] if ARGS else os.path.join(HERE, "out")
PREVIEW = ARGS[1] if len(ARGS) > 1 else None

# Borrow the helpers (materials, lathe, box, torus, tube, preview) without running that script's main.
source = open(os.path.join(HERE, "make_models.py")).read().rsplit("\nmain()", 1)[0]
exec(compile(source, "make_models", "exec"))

BOARD_W, BOARD_H = 1.9, 1.95
FLOOR = -1.62  # floor, relative to the board's centre


def walnut_texture():
    w, h = 768, 768
    u = (np.arange(w) + 0.5) / w
    v = (np.arange(h) + 0.5) / h
    coarse = np.zeros((96, 96), dtype=np.float32)
    for j in range(96):
        for i in range(96):
            coarse[j, i] = noise.fractal(Vector((i / 96 * 7.0, j / 96 * 1.4, 0.37)), 1.0, 2.0, 5)
    yi = np.clip(v * 95, 0, 94.999)
    xi = np.clip(u * 95, 0, 94.999)
    y0, x0 = yi.astype(int), xi.astype(int)
    fy, fx = (yi - y0)[:, None], (xi - x0)[None, :]
    warp = (coarse[y0][:, x0] * (1 - fy) * (1 - fx) + coarse[y0][:, x0 + 1] * (1 - fy) * fx
            + coarse[y0 + 1][:, x0] * fy * (1 - fx) + coarse[y0 + 1][:, x0 + 1] * fy * fx)
    uu, vv = np.meshgrid(u, v)
    rings = np.abs(np.sin((uu * 22 + warp * 3.2) * math.pi))
    fine = rng.random((h // 8, w)).repeat(8, axis=0)
    tone = np.clip(0.55 * rings ** 0.6 + 0.3 * (warp + 0.8) + 0.12 * fine, 0, 1)[..., None]
    dark, mid, light = hexrgb("#1E0F09"), hexrgb("#44261A"), hexrgb("#6E4228")
    img = np.where(tone < 0.55, dark + (mid - dark) * (tone / 0.55), mid + (light - mid) * ((tone - 0.55) / 0.45))
    # Staff lines in faded gilt, like a music desk.
    for group in range(4):
        for line in range(5):
            y = int(h * (0.14 + group * 0.215 + line * 0.017))
            img[y:y + 2, int(w * 0.06):int(w * 0.94)] = img[y:y + 2, int(w * 0.06):int(w * 0.94)] * 0.72 + hexrgb("#D8A94E") * 0.28
    return image("walnut", img.astype(np.float32))


def rounded_rect(w, h, r, n=10):
    pts = []
    for cx, cz, a0 in ((w / 2 - r, h / 2 - r, 0), (-w / 2 + r, h / 2 - r, 90), (-w / 2 + r, -h / 2 + r, 180), (w / 2 - r, -h / 2 + r, 270)):
        for i in range(n + 1):
            a = math.radians(a0 + 90 * i / n)
            pts.append((cx + r * math.cos(a), cz + r * math.sin(a)))
    return pts


def panel(name, w, h, r, depth, mat, y=0.0):
    """A rounded board facing the front, with planar texture coordinates."""
    bm = bmesh.new()
    uv = bm.loops.layers.uv.new("UVMap")
    outline = rounded_rect(w, h, r)
    front = [bm.verts.new((x, y - depth / 2, z)) for x, z in outline]
    back = [bm.verts.new((x, y + depth / 2, z)) for x, z in outline]
    faces = [bm.faces.new(front), bm.faces.new(list(reversed(back)))]
    for i in range(len(outline)):
        j = (i + 1) % len(outline)
        faces.append(bm.faces.new((front[i], back[i], back[j], front[j])))
    for f in faces:
        for loop in f.loops:
            loop[uv].uv = (loop.vert.co.x / w + 0.5, loop.vert.co.z / h + 0.5)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    return obj_from_bmesh(name, bm, mat, False)


def moulding(name, w, h, r, radius, mat, y):
    pts = [Vector((x, y, z)) for x, z in rounded_rect(w, h, r, 14)]
    pts.append(pts[0])
    return tube(name, pts, radius, mat, 12)


def cabinet():
    wood = material("walnut", rough=0.36, texture=walnut_texture(), coat=0.55)
    ebony = material("ebony", "#1A0E09", rough=0.28, coat=0.7)
    brass = gold("brass", 0.27)
    panel("board", BOARD_W, BOARD_H, 0.13, 0.03, wood, 0.0)
    panel("backing", BOARD_W + 0.07, BOARD_H + 0.07, 0.16, 0.024, ebony, 0.026)
    moulding("outer", BOARD_W + 0.028, BOARD_H + 0.028, 0.142, 0.021, brass, -0.012)
    moulding("inner", BOARD_W - 0.085, BOARD_H - 0.085, 0.098, 0.0055, brass, -0.018)
    for sx in (-1, 1):
        for sz in (-1, 1):
            c = Vector((sx * (BOARD_W / 2 - 0.095), -0.02, sz * (BOARD_H / 2 - 0.095)))
            sphere("boss%d%d" % (sx, sz), 0.021, brass, c, scale=(1, 0.55, 1), seg=20, rings=12)
            torus("halo%d%d" % (sx, sz), 0.033, 0.004, brass, c, (math.pi / 2, 0, 0), 32, 8)
            for k in range(8):
                a = k * math.pi / 4
                sphere("pip%d%d%d" % (sx, sz, k), 0.0055, brass, c + Vector((0.048 * math.cos(a), 0, 0.048 * math.sin(a))), seg=8, rings=6)
    # A crest of scrolls over the top edge.
    top = BOARD_H / 2 + 0.03
    for s in (-1, 1):
        pts = []
        for i in range(60):
            t = i / 59
            a = t * math.pi * 3.0
            rr = 0.085 * (1 - t * 0.82)
            pts.append(Vector((s * (0.56 - rr * math.cos(a)), -0.012, top + 0.062 + rr * math.sin(a) * 0.72)))
        tube("scroll%d" % s, [Vector((s * 0.82, -0.012, top))] + pts, 0.008, brass, 8)
    # Two turned columns carrying the cabinet down to the floor.
    for s in (-1, 1):
        x = s * (BOARD_W / 2 + 0.065)
        h = BOARD_H / 2
        prof = [(0.045, FLOOR + 0.1), (0.03, FLOOR + 0.14), (0.021, FLOOR + 0.2), (0.021, -h + 0.02), (0.034, -h + 0.07),
                (0.021, -h + 0.12), (0.021, h - 0.12), (0.034, h - 0.07), (0.021, h - 0.02), (0.03, h + 0.02), (0.012, h + 0.04)]
        lathe("post%d" % s, prof, brass, 24).location = (x, 0.0, 0)
        sphere("finial%d" % s, 0.038, brass, (x, 0.0, h + 0.075), seg=24, rings=16)
        lathe("spike%d" % s, [(0.016, h + 0.105), (0.004, h + 0.145), (0.0, h + 0.155)], brass, 12).location = (x, 0, 0)
        lathe("foot%d" % s, [(0.115, FLOOR), (0.12, FLOOR + 0.025), (0.07, FLOOR + 0.05), (0.05, FLOOR + 0.1)], ebony, 32).location = (x, 0, 0)
        torus("footring%d" % s, 0.115, 0.006, brass, (x, 0, FLOOR + 0.026))
        for z in (0.55, -0.55):
            box("strap%d%d" % (s, int(z > 0)), (0.075, 0.018, 0.034), brass, (s * (BOARD_W / 2 + 0.035), 0.0, z), 0.004, 1)
    # The ledge the loose marbles come to rest on, with a lip.
    ledge_z = -0.908
    box("ledge", (1.82, 0.13, 0.018), ebony, (0, -0.07, ledge_z - 0.002), 0.006, 2)
    tube("lip", [Vector((-0.9, -0.135, ledge_z + 0.014)), Vector((0.9, -0.135, ledge_z + 0.014))], 0.007, brass, 8)
    for k in range(7):
        x = -0.78 + k * 0.26
        tube("bracket%d" % k, [Vector((x, -0.11, ledge_z - 0.01)), Vector((x, -0.06, ledge_z - 0.045)), Vector((x, -0.015, ledge_z - 0.07))], 0.0055, brass, 6)


def funnel():
    brass = gold("brass", 0.2)
    # A flared brass horn the marble leaves from, 7 cm above it.
    outer = [(0.036, 0.022), (0.038, 0.045), (0.047, 0.07), (0.064, 0.094), (0.088, 0.112), (0.096, 0.12)]
    lathe("horn", outer + [(0.089, 0.121), (0.08, 0.11), (0.058, 0.092), (0.042, 0.068), (0.033, 0.044), (0.031, 0.022)], brass, 40, sharp_deg=60)
    torus("rim", 0.093, 0.0065, brass, (0, 0, 0.121))
    torus("collar", 0.038, 0.0055, brass, (0, 0, 0.024))
    for k in range(3):
        a = math.pi / 2 + (k - 1) * 0.95
        tube("arm%d" % k, [Vector((0.07 * math.cos(a), 0.07 * math.sin(a), 0.1)), Vector((0.085 * math.cos(a), 0.095, 0.075))], 0.005, brass, 6)


def bowl():
    brass = gold("brass", 0.18)
    ebony = material("ebony", "#1A0E09", rough=0.28, coat=0.7)
    prof = [(0.0, -0.085), (0.052, -0.08), (0.096, -0.058), (0.122, -0.025), (0.13, 0.004)]
    lathe("bowl", prof + [(0.12, 0.006), (0.11, -0.02), (0.086, -0.048), (0.048, -0.068), (0.0, -0.072)], brass, 48, sharp_deg=60)
    torus("rim", 0.126, 0.0065, brass, (0, 0, 0.007))
    torus("band", 0.108, 0.004, brass, (0, 0, -0.045))
    lathe("stem", [(0.062, -0.135), (0.066, -0.125), (0.03, -0.11), (0.018, -0.095), (0.03, -0.082)], ebony, 32)
    for k in range(12):
        a = k * math.pi / 6
        sphere("stud%d" % k, 0.0055, brass, (0.128 * math.cos(a), 0.128 * math.sin(a), -0.012), seg=8, rings=6)


PARTS = {"cabinet": cabinet, "funnel": funnel, "bowl": bowl}


def build_parts():
    os.makedirs(OUT, exist_ok=True)
    for name, make in PARTS.items():
        clear()
        make()
        obj = join_by_material()
        obj.name = name
        tris = triangles()
        path = os.path.join(OUT, name + ".glb")
        bpy.ops.export_scene.gltf(filepath=path, export_format="GLB", export_yup=True, export_apply=True, export_image_format="AUTO")
        print("MODEL %s triangles=%d bytes=%d" % (name, tris, os.path.getsize(path)), flush=True)
        if PREVIEW:
            os.makedirs(PREVIEW, exist_ok=True)
            top = max((obj.matrix_world @ v.co).z for v in obj.data.vertices)
            preview(name, max(top, 0.2) if name != "cabinet" else 1.6)
    print("MODELS_DONE", flush=True)


build_parts()
