"""Render 네온 드라이브's phone car from the 내 차 3D model (apps/dashboard/assets/car3d/i30n.bin) in Blender (Cycles).

    blender -b -P scripts/neon_car_render.py -- <out dir> [--samples N] [--frames 0,1,..] [--passes turn,..]
    python scripts/neon_car_pack.py <out dir>          # crops, packs and writes apps/seconddisplay/assets/neoncar

The car from behind and a little above, as 네온 드라이브's chase view (FineCar's camera: 6.4 m behind the rear axle,
1.95 m up, looking level), at view angles 0, 4 .. 24 deg (the right turns are these mirrored by the app). Each angle is
rendered in layers so the phone can paint the car its CarPaint colour and light its lamps:
  diffuse  the body paint as white matte (the light it gets, colours of the neon lights included), the rest held out
  gloss    the body paint as a clear coat over black (reflections, the pink and cyan rims), the rest held out
  rest     everything but the paint (glass, lamps unlit, tyres, trim, plate blank), the paint held out
  tail / brake / turn  the lamps' own light only (everything else black): tail lamps, brake (+ high-mount), turn signals
The model is "hyundai i30 n" by amogusstrikesback2 (Sketchfab), CC BY 4.0; i30n.bin is this repository's adaptation of it
(apps/dashboard/assets/car3d/LICENSE.txt). This script has the licence of the rest of the repository.
"""
import json
import math
import os
import struct
import sys

import bpy
import numpy as np
from mathutils import Vector
from bpy_extras.object_utils import world_to_camera_view

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAR3D = os.path.join(ROOT, 'apps', 'dashboard', 'assets', 'car3d')
# Camera (as FineCar): metres behind the rear axle and up; F logical px a metre at 1 m; RES device px a logical px.
DIST, CAMH, F, RES = 6.4, 1.95, 620.0, 3.0
# The render: logical px wide / high; the anchor (the ground under the rear axle) at (W/2, ANCHOR_Y).
LW, LH, ANCHOR_Y = 400, 230, 186
STEP, FRAMES = 4, 7   # angles 0, 4 .. 24 (the left flank shows) and -4 .. -24 (the right): frames -6 .. 6


def tag(a):
    """File name of an angle: 04 left, r04 right (rendered, not mirrored: the badges read right)."""
    return '%02d' % a if a >= 0 else 'r%02d' % -a
TAIL, STOP, TURN_L, TURN_R, PAINT = 3, 4, 5, 6, 8


def read_bin(path):
    b = open(path, 'rb').read()
    magic, ver, n = struct.unpack_from('<4sII', b, 0)
    assert magic == b'VN3D' and ver == 3
    o, parts = 12, []
    dt = np.dtype([('p', '<f4', 3), ('n', '<i2', 3), ('g', '<u2'), ('c', 'u1', 4), ('uv', '<u2', 2)])
    for _ in range(n):
        prog, mot, corner, _z = struct.unpack_from('<4B', b, o); o += 4
        piv = np.array(struct.unpack_from('<3f', b, o)); o += 12
        nv, ni = struct.unpack_from('<II', b, o); o += 8
        v = np.frombuffer(b, dt, nv, o); o += nv * 28
        idx = np.frombuffer(b, '<u2', ni, o).reshape(-1, 3); o += ni * 2; o += (-o) % 4
        parts.append(dict(prog=prog, mot=mot, corner=corner, pivot=piv, v=v, i=idx))
    ns, = struct.unpack_from('<I', b, o); o += 4
    spots = []
    for _ in range(ns):
        g, h, _a, _b = struct.unpack_from('<4B', b, o); o += 4
        p = struct.unpack_from('<3f', b, o); o += 24
        o += 4
        spots.append((g, p))
    return parts, spots


def to_blender(p):
    """Model metres (x the car's left, y up, z forward) to Blender (x right, y forward, z up)."""
    return np.stack([-p[:, 0], p[:, 2], p[:, 1]], 1)


def node(nt, kind, **kw):
    n = nt.nodes.new(kind)
    for k, v in kw.items():
        if k == 'name':
            n.name = v; n.label = v
        else:
            setattr(n, k, v)
    return n


def value(nt, name, v=0.0):
    n = node(nt, 'ShaderNodeValue', name=name); n.outputs[0].default_value = v; return n


def mix(nt, a, b, fac):
    m = node(nt, 'ShaderNodeMixShader'); nt.links.new(fac, m.inputs[0]); nt.links.new(a, m.inputs[1]); nt.links.new(b, m.inputs[2]); return m.outputs[0]


def math_op(nt, op, a, b=None):
    m = node(nt, 'ShaderNodeMath', operation=op)
    for k, x in enumerate((a, b)):
        if x is None: continue
        if isinstance(x, (int, float)): m.inputs[k].default_value = x
        else: nt.links.new(x, m.inputs[k])
    return m.outputs[0]


def group_is(nt, grp, lo, hi):
    """1 where the lamp group attribute is in lo..hi."""
    return math_op(nt, 'MULTIPLY', math_op(nt, 'GREATER_THAN', grp, lo - 0.5), math_op(nt, 'LESS_THAN', grp, hi + 0.5))


def material(name, build):
    m = bpy.data.materials.new(name); m.use_nodes = True
    nt = m.node_tree; nt.nodes.clear()
    out = node(nt, 'ShaderNodeOutputMaterial')
    nt.links.new(build(nt), out.inputs[0])
    return m


# Per pass switches (Value nodes of the same name in every material).
SWITCHES = ('k_paint_white', 'k_paint_gloss', 'k_hold_paint', 'k_hold_rest', 'k_black', 'k_tail', 'k_stop', 'k_turn', 'k_sheen')


def switches(nt):
    return {s: value(nt, s) for s in SWITCHES}


def finish(nt, sw, surface, emission=None, paint=False, clear=False, sheen=1.0):
    """The pass logic around a material's own surface: held out, black (lamp passes) with only its emission, or itself."""
    hold = node(nt, 'ShaderNodeHoldout').outputs[0]
    black = node(nt, 'ShaderNodeEmission'); black.inputs[0].default_value = (0, 0, 0, 1)
    if emission is not None:
        e = node(nt, 'ShaderNodeEmission'); nt.links.new(emission, e.inputs[0]); e.inputs[1].default_value = 1.0
        lit = node(nt, 'ShaderNodeAddShader'); nt.links.new(surface, lit.inputs[0]); nt.links.new(e.outputs[0], lit.inputs[1])
        dark = e.outputs[0]; surface = lit.outputs[0]
    else:
        dark = node(nt, 'ShaderNodeBsdfTransparent').outputs[0] if clear else black.outputs[0]   # glass: the lamps' light through it
    s = mix(nt, surface, dark, sw['k_black'].outputs[0])
    s = mix(nt, s, hold, sw['k_hold_paint' if paint else 'k_hold_rest'].outputs[0])
    # The sheen pass: where a passing street lamp would glint (FineCar's moving band), glossy and facing up.
    geo = node(nt, 'ShaderNodeNewGeometry'); xyz = node(nt, 'ShaderNodeSeparateXYZ'); nt.links.new(geo.outputs['Normal'], xyz.inputs[0])
    up = math_op(nt, 'ADD', 0.25, math_op(nt, 'MULTIPLY', math_op(nt, 'MAXIMUM', xyz.outputs[2], 0.0), 0.75))
    e = node(nt, 'ShaderNodeEmission'); e.inputs[0].default_value = (1, 1, 1, 1)
    nt.links.new(math_op(nt, 'MULTIPLY', up, sheen), e.inputs[1])
    return mix(nt, s, e.outputs[0], sw['k_sheen'].outputs[0])


def attr(nt, name, kind='GEOMETRY'):
    a = node(nt, 'ShaderNodeAttribute'); a.attribute_name = name; a.attribute_type = kind; return a


def body_mat(nt):
    sw = switches(nt)
    col = attr(nt, 'Col')
    grp = attr(nt, 'grp').outputs['Fac']
    p = node(nt, 'ShaderNodeBsdfPrincipled')
    nt.links.new(col.outputs['Color'], p.inputs['Base Color'])
    rough = math_op(nt, 'SUBTRACT', 0.85, math_op(nt, 'MULTIPLY', col.outputs['Alpha'], 0.6))   # gloss in the vertex alpha
    nt.links.new(rough, p.inputs['Roughness'])
    turn = math_op(nt, 'MULTIPLY', group_is(nt, grp, TURN_L, TURN_R), sw['k_turn'].outputs[0])
    amber = node(nt, 'ShaderNodeMixRGB'); amber.inputs[1].default_value = (0, 0, 0, 1); amber.inputs[2].default_value = (6.0, 2.2, 0.2, 1)
    nt.links.new(turn, amber.inputs[0])
    return finish(nt, sw, p.outputs[0], amber.outputs[0], sheen=col.outputs['Alpha'])


def paint_mat(nt):
    sw = switches(nt)
    white = node(nt, 'ShaderNodeBsdfDiffuse'); white.inputs[0].default_value = (0.8, 0.8, 0.8, 1); white.inputs[1].default_value = 0.6
    coat = node(nt, 'ShaderNodeBsdfPrincipled')
    coat.inputs['Base Color'].default_value = (0, 0, 0, 1); coat.inputs['Roughness'].default_value = 0.22
    coat.inputs['Coat Weight'].default_value = 1.0; coat.inputs['Coat Roughness'].default_value = 0.05
    coat.inputs['Specular IOR Level'].default_value = 0.5
    s = mix(nt, white.outputs[0], coat.outputs[0], sw['k_paint_gloss'].outputs[0])
    return finish(nt, sw, s, None, paint=True)


def lamp_mat(nt):
    sw = switches(nt)
    grp = attr(nt, 'grp').outputs['Fac']
    uv = node(nt, 'ShaderNodeUVMap'); uv.uv_map = 'UVMap'
    base = node(nt, 'ShaderNodeTexImage'); base.image = bpy.data.images.load(os.path.join(CAR3D, 'lamp_base.png')); base.interpolation = 'Linear'
    glow = node(nt, 'ShaderNodeTexImage'); glow.image = bpy.data.images.load(os.path.join(CAR3D, 'lamp_glow.png')); glow.interpolation = 'Linear'
    for t in (base, glow): nt.links.new(uv.outputs[0], t.inputs[0])
    p = node(nt, 'ShaderNodeBsdfPrincipled'); p.inputs['Roughness'].default_value = 0.45
    dim = node(nt, 'ShaderNodeMixRGB', blend_type='MULTIPLY'); dim.inputs[0].default_value = 1; dim.inputs[2].default_value = (0.7, 0.7, 0.7, 1)
    nt.links.new(base.outputs[0], dim.inputs[1]); nt.links.new(dim.outputs[0], p.inputs['Base Color'])
    # Lit: tail / stop as the 내 차 3D's cherry red with an orange core (CarRenderer LAMP_FS), turn signals the amber glow map.
    sep = node(nt, 'ShaderNodeSeparateColor'); nt.links.new(glow.outputs[0], sep.inputs[0])
    r = sep.outputs[0]
    red = node(nt, 'ShaderNodeCombineColor')
    nt.links.new(math_op(nt, 'MULTIPLY', r, 1.0), red.inputs[0])
    nt.links.new(math_op(nt, 'MULTIPLY', math_op(nt, 'ADD', math_op(nt, 'MULTIPLY', r, 0.06), math_op(nt, 'MULTIPLY', sep.outputs[1], 0.35)), 1.0), red.inputs[1])
    nt.links.new(math_op(nt, 'MULTIPLY', r, 0.04), red.inputs[2])
    tail = math_op(nt, 'MULTIPLY', math_op(nt, 'MULTIPLY', group_is(nt, grp, TAIL, TAIL), sw['k_tail'].outputs[0]), 3.0)
    stop = math_op(nt, 'MULTIPLY', math_op(nt, 'MULTIPLY', group_is(nt, grp, STOP, STOP), sw['k_stop'].outputs[0]), 6.0)
    # Braking lights the tail lamps brighter too (as on the car: one lens).
    stop = math_op(nt, 'ADD', stop, math_op(nt, 'MULTIPLY', math_op(nt, 'MULTIPLY', group_is(nt, grp, TAIL, TAIL), sw['k_stop'].outputs[0]), 4.0))
    turn = math_op(nt, 'MULTIPLY', math_op(nt, 'MULTIPLY', group_is(nt, grp, TURN_L, TURN_R), sw['k_turn'].outputs[0]), 14.0)
    amber = node(nt, 'ShaderNodeCombineColor')   # the glow map's brightness in amber (its own colour read dim and brown)
    for i, k in enumerate((1.0, 0.42, 0.04)): nt.links.new(math_op(nt, 'MULTIPLY', math_op(nt, 'MAXIMUM', r, sep.outputs[1]), k), amber.inputs[i])
    em_red = node(nt, 'ShaderNodeVectorMath', operation='SCALE'); nt.links.new(red.outputs[0], em_red.inputs[0]); nt.links.new(math_op(nt, 'ADD', tail, stop), em_red.inputs['Scale'])
    em_turn = node(nt, 'ShaderNodeVectorMath', operation='SCALE'); nt.links.new(amber.outputs[0], em_turn.inputs[0]); nt.links.new(turn, em_turn.inputs['Scale'])
    em = node(nt, 'ShaderNodeVectorMath', operation='ADD'); nt.links.new(em_red.outputs[0], em.inputs[0]); nt.links.new(em_turn.outputs[0], em.inputs[1])
    return finish(nt, sw, p.outputs[0], em.outputs[0], sheen=0.6)


def glass_mat(nt):
    sw = switches(nt)
    col = attr(nt, 'Col')
    g = node(nt, 'ShaderNodeBsdfPrincipled')
    g.inputs['Base Color'].default_value = (0.01, 0.012, 0.02, 1); g.inputs['Roughness'].default_value = 0.03
    g.inputs['Specular IOR Level'].default_value = 0.8
    t = node(nt, 'ShaderNodeBsdfTransparent')
    s = mix(nt, t.outputs[0], g.outputs[0], math_op(nt, 'ADD', math_op(nt, 'MULTIPLY', col.outputs['Alpha'], 0.6), 0.4))
    return finish(nt, sw, s, clear=True)


def plate_mat(nt):
    sw = switches(nt)
    p = node(nt, 'ShaderNodeBsdfPrincipled'); p.inputs['Base Color'].default_value = (0.85, 0.86, 0.88, 1); p.inputs['Roughness'].default_value = 0.5
    return finish(nt, sw, p.outputs[0], sheen=0.0)


def build_car(parts):
    mats = [material('body', body_mat), material('lamp', lamp_mat), material('glass', glass_mat), material('plate', plate_mat), material('paint', paint_mat)]
    objs = []
    for k, part in enumerate(parts):
        v = part['v']
        P = to_blender(v['p'].astype(np.float64) + part['pivot'])
        N = to_blender(v['n'].astype(np.float64) / 32767.0)
        me = bpy.data.meshes.new('p%d' % k)
        me.from_pydata(P.tolist(), [], part['i'].tolist())
        me.validate(clean_customdata=False)
        tri = part['i']
        g = v['g'][tri[:, 0]].astype(np.float32)
        a = me.attributes.new('grp', 'FLOAT', 'FACE'); a.data.foreach_set('value', g)
        loops = tri.reshape(-1)
        col = (v['c'][loops].astype(np.float32) / 255.0)
        ca = me.color_attributes.new('Col', 'BYTE_COLOR', 'CORNER'); ca.data.foreach_set('color', col.reshape(-1))
        uv = me.uv_layers.new(name='UVMap'); uvs = v['uv'][loops].astype(np.float32) / 65535.0; uvs[:, 1] = 1.0 - uvs[:, 1]
        uv.data.foreach_set('uv', uvs.reshape(-1))
        me.normals_split_custom_set_from_vertices(N.tolist())
        me.polygons.foreach_set('use_smooth', [True] * len(me.polygons))
        for m in mats: me.materials.append(m)
        prog = part['prog']
        idx = np.full(len(tri), prog, np.int32)
        if prog == 0: idx[g == PAINT] = 4
        me.polygons.foreach_set('material_index', idx)
        ob = bpy.data.objects.new('p%d' % k, me); bpy.context.scene.collection.objects.link(ob); objs.append(ob)
    return objs, mats


def set_pass(mats, **on):
    for m in mats:
        for s in SWITCHES:
            n = m.node_tree.nodes.get(s)
            if n: n.outputs[0].default_value = float(on.get(s, 0.0))


PASSES = {
    'diffuse': dict(k_hold_rest=1),
    'gloss': dict(k_hold_rest=1, k_paint_gloss=1),
    'rest': dict(k_hold_paint=1),
    'tail': dict(k_black=1, k_tail=1),
    'brake': dict(k_black=1, k_stop=1),
    'turn': dict(k_black=1, k_turn=1),
    'sheen': dict(k_sheen=1),
}


def lights():
    w = bpy.context.scene.world or bpy.data.worlds.new('w'); bpy.context.scene.world = w
    w.use_nodes = True; nt = w.node_tree; nt.nodes.clear()
    # The sky: a dark violet dome, the sunset's orange low ahead, magenta above (reflections on the glass and the paint).
    tc = node(nt, 'ShaderNodeTexCoord'); sep = node(nt, 'ShaderNodeSeparateXYZ'); nt.links.new(tc.outputs['Generated'], sep.inputs[0])
    ramp = node(nt, 'ShaderNodeValToRGB'); nt.links.new(sep.outputs[2], ramp.inputs[0])
    el = ramp.color_ramp.elements
    el[0].position = 0.45; el[0].color = (0.01, 0.005, 0.03, 1)
    e = el.new(0.52); e.color = (0.55, 0.12, 0.35, 1)
    el[-1].position = 0.75; el[-1].color = (0.06, 0.02, 0.14, 1)
    bg = node(nt, 'ShaderNodeBackground'); nt.links.new(ramp.outputs[0], bg.inputs[0]); bg.inputs[1].default_value = 0.35
    out = node(nt, 'ShaderNodeOutputWorld'); nt.links.new(bg.outputs[0], out.inputs[0])

    def area(name, loc, color, power, size, target=(0, -1.4, 0.7)):
        l = bpy.data.lights.new(name, 'AREA'); l.color = color; l.energy = power; l.size = size
        o = bpy.data.objects.new(name, l); o.location = loc; bpy.context.scene.collection.objects.link(o)
        d = Vector(target) - Vector(loc); o.rotation_euler = d.to_track_quat('-Z', 'Y').to_euler()
    # Fill from behind the camera (the rear face readable), the sunset ahead (warm top rim), pink and cyan neon rims.
    area('fill', (0.5, -9.0, 3.2), (0.85, 0.8, 1.0), 350, 6)
    area('sun', (0, 9.0, 3.0), (1.0, 0.45, 0.45), 280, 6)
    area('pink', (-4.5, -4.0, 2.6), (1.0, 0.25, 0.75), 450, 2.5)
    area('cyan', (4.5, -4.0, 0.6), (0.2, 0.85, 1.0), 350, 2.5)
    area('top', (0, -2.0, 6.0), (0.75, 0.7, 1.0), 50, 4)


def main():
    argv = sys.argv[sys.argv.index('--') + 1:]
    out = argv[0]
    samples = int(argv[argv.index('--samples') + 1]) if '--samples' in argv else 64
    frames = [int(x) for x in argv[argv.index('--frames') + 1].split(',')] if '--frames' in argv else list(range(-(FRAMES - 1), FRAMES))
    only = argv[argv.index('--passes') + 1].split(',') if '--passes' in argv else list(PASSES)
    os.makedirs(out, exist_ok=True)
    bpy.ops.wm.read_factory_settings(use_empty=True)
    sc = bpy.context.scene
    parts, spots = read_bin(os.path.join(CAR3D, 'i30n.bin'))
    objs, mats = build_car(parts)
    axle = [p['pivot'] for p in parts if p['mot'] == 1 and p['corner'] in (2, 3)][0][2]   # the rear wheels' centre (model z)
    root = bpy.data.objects.new('car', None); sc.collection.objects.link(root); root.location = (0, axle, 0)
    for o in objs:
        o.parent = root; o.location = (0, -axle, 0)
    lights()
    W, H = int(LW * RES), int(LH * RES)
    cam_d = bpy.data.cameras.new('cam'); cam = bpy.data.objects.new('cam', cam_d); sc.collection.objects.link(cam); sc.camera = cam
    cam.location = (0, axle - DIST, CAMH); cam.rotation_euler = (math.pi / 2, 0, 0)
    cam_d.sensor_fit = 'HORIZONTAL'; cam_d.sensor_width = 36.0; fpx = F * RES
    cam_d.lens = fpx * 36.0 / W
    anchor_px = H / 2 + fpx * CAMH / DIST
    cam_d.shift_y = -(anchor_px - ANCHOR_Y * RES) / W
    cam_d.clip_start = 0.5
    sc.render.engine = 'CYCLES'; sc.cycles.device = 'CPU'; sc.cycles.samples = samples; sc.cycles.use_denoising = True
    sc.render.film_transparent = True
    sc.render.resolution_x, sc.render.resolution_y, sc.render.resolution_percentage = W, H, 100
    sc.render.image_settings.file_format = 'PNG'; sc.render.image_settings.color_mode = 'RGBA'; sc.render.image_settings.color_depth = '8'
    sc.view_settings.view_transform = 'Standard'; sc.view_settings.look = 'None'
    sc.cycles.max_bounces = 6
    meta = {'res': RES, 'w': W, 'h': H, 'anchor': [W / 2, ANCHOR_Y * RES], 'step': STEP, 'frames': []}
    # Points the app needs (model metres): lamp centres (the tail spots), the high-mount stop lamp, exhaust tips, plate.
    tail = sorted([p for g, p in spots if g == TAIL], key=lambda p: p[0], reverse=True)   # +x (the car's left) first
    stop_c = [p for g, p in spots if g == STOP and abs(p[0]) < 0.05][0]
    pipes = [(0.52, 0.33, -2.13), (-0.52, 0.33, -2.13)]
    plate = [(0.26, 0.577, -2.147), (-0.26, 0.577, -2.147), (0.26, 0.467, -2.147), (-0.26, 0.467, -2.147)]

    def px(p):
        b = Vector((-p[0], p[2], p[1]))
        w = root.matrix_world @ (Vector((0, -axle, 0)) + b)
        c = world_to_camera_view(sc, cam, w)
        return [c.x * W, (1 - c.y) * H]
    for f in frames:
        root.rotation_euler = (0, 0, math.radians(f * STEP))
        bpy.context.view_layer.update()
        pts = {'lampL': px(tail[0]), 'lampR': px(tail[1]), 'stop': px(stop_c), 'pipeL': px(pipes[0]), 'pipeR': px(pipes[1]),
               'plate': [px(p) for p in plate], 'mid': px((0, 0.6, -2.16))}
        meta['frames'].append({'angle': f * STEP, 'points': pts})
        for name, on in PASSES.items():
            if name not in only: continue
            set_pass(mats, **on)
            sc.render.filepath = os.path.join(out, '%s_%s.png' % (tag(f * STEP), name))
            bpy.ops.render.render(write_still=True)
            print('rendered', f * STEP, name, flush=True)
    with open(os.path.join(out, 'points.json' if len(frames) == 2 * FRAMES - 1 else 'points_%s.json' % '_'.join(map(str, frames))), 'w') as fp:
        json.dump(meta, fp, indent=1)


main()
