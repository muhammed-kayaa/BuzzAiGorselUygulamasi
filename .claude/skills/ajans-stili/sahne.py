"""Ajans stilinde 3B sahneler üretir (Blender / bpy).

Kullanım: python sahne.py <sahne> <çıktı.png> [--urunsuz] [--taslak]
--urunsuz: aynı sahnenin ürünsüz hali; yapay zekaya arka plan örneği olarak verilir (864×1080)
--taslak: birkaç saniyede küçük deneme
"""
import math
import random
import sys

import bpy
from mathutils import Euler, Vector

R = random.Random(7)


# --- Temel araçlar ---

def rgb(hex_, a=1.0):
    c = [int(hex_[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    return [x / 12.92 if x <= .04045 else ((x + .055) / 1.055) ** 2.4 for x in c] + [a]


def mat(name, color, rough=.45, **kw):
    m = bpy.data.materials.get(name)
    if m:
        return m
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    b = m.node_tree.nodes['Principled BSDF']
    b.inputs['Base Color'].default_value = rgb(color)
    b.inputs['Roughness'].default_value = rough
    names = dict(metal='Metallic', glass='Transmission Weight', sss='Subsurface Weight', coat='Coat Weight',
                 glow='Emission Strength', ior='IOR', sheen='Sheen Weight', alpha='Alpha')
    for k, v in kw.items():
        b.inputs[names[k]].default_value = v
    if 'glow' in kw:
        b.inputs['Emission Color'].default_value = rgb(color)
    if 'sss' in kw:
        b.inputs['Subsurface Radius'].default_value = (.25, .12, .08)
    return m


def noise_bump(m, scale, strength, color2=None):
    """Yüzeye pürüz, istenirse ikinci renkle damar ekler."""
    t = m.node_tree
    if t.nodes.get('gurultu'):
        return m
    n = t.nodes.new('ShaderNodeTexNoise')
    n.name = 'gurultu'
    n.inputs['Scale'].default_value = scale
    n.inputs['Detail'].default_value = 8
    c = t.nodes.new('ShaderNodeTexCoord')
    t.links.new(c.outputs['Object'], n.inputs['Vector'])
    p = t.nodes['Principled BSDF']
    b = t.nodes.new('ShaderNodeBump')
    b.inputs['Strength'].default_value = strength
    t.links.new(n.outputs['Fac'], b.inputs['Height'])
    t.links.new(b.outputs['Normal'], p.inputs['Normal'])
    if color2:
        r = t.nodes.new('ShaderNodeValToRGB')
        r.color_ramp.elements[0].position, r.color_ramp.elements[1].position = .42, .58
        r.color_ramp.elements[0].color = p.inputs['Base Color'].default_value
        r.color_ramp.elements[1].color = rgb(color2)
        t.links.new(n.outputs['Fac'], r.inputs['Fac'])
        t.links.new(r.outputs['Color'], p.inputs['Base Color'])
    return m


def mesh(name, verts, faces, m, smooth=True, sub=0):
    d = bpy.data.meshes.new(name)
    d.from_pydata(verts, [], faces)
    if smooth:
        d.shade_smooth()
    d.materials.append(m)
    o = bpy.data.objects.new(name, d)
    bpy.context.collection.objects.link(o)
    if sub:
        s = o.modifiers.new('sub', 'SUBSURF')
        s.levels = s.render_levels = sub
    return o


def lathe(name, profile, m, seg=72, sub=1, squash=None):
    """(yarıçap, yükseklik) noktalarını z ekseni etrafında döndürür."""
    v, f = [], []
    for r, z in profile:
        for i in range(seg):
            a = math.tau * i / seg
            k = squash(a, z) if squash else 1
            v.append((r * k * math.cos(a), r * k * math.sin(a), z))
    for j in range(len(profile) - 1):
        for i in range(seg):
            n = (i + 1) % seg
            f.append((j * seg + i, j * seg + n, (j + 1) * seg + n, (j + 1) * seg + i))
    return mesh(name, v, f, m, sub=sub)


def copy(o, loc, rot=(0, 0, 0), scale=1.0):
    parts = [o] + list(o.children)
    root = None
    for p in parts:
        c = bpy.data.objects.new(p.name, p.data)
        for md in p.modifiers:
            if md.type == 'SUBSURF':
                s = c.modifiers.new('sub', 'SUBSURF')
                s.levels = s.render_levels = md.levels
        bpy.context.collection.objects.link(c)
        if root is None:
            root = c
        else:
            c.parent = root
            c.matrix_local = p.matrix_local.copy()
    root.location, root.rotation_euler, root.scale = loc, rot, (scale,) * 3
    return root


def hide_source(o):
    for p in [o] + list(o.children):
        p.location.z -= 500 if p is o else 0


def sphere(loc, r, m, seg=32):
    o = lathe('kure', [(max(1e-4, r * math.sin(math.pi * i / 16)), -r * math.cos(math.pi * i / 16)) for i in range(17)], m, seg, 0)
    o.location = loc
    return o


def box(loc, size, m, bevel=.02):
    x, y, z = (s / 2 for s in size)
    v = [(a * x, b * y, c * z) for a in (-1, 1) for b in (-1, 1) for c in (-1, 1)]
    o = mesh('kutu', v, [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)], m, False)
    if bevel:
        b = o.modifiers.new('b', 'BEVEL')
        b.width, b.segments = bevel, 3
    o.location = loc
    return o


def light(kind, loc, target, energy, color='FFFFFF', size=2.0, **kw):
    d = bpy.data.lights.new('isik', kind)
    d.energy, d.color = energy, rgb(color)[:3]
    if kind == 'AREA':
        d.size = size
    if kind == 'SPOT':
        d.spot_size, d.spot_blend, d.shadow_soft_size = math.radians(kw.get('angle', 40)), kw.get('blend', .6), size
    o = bpy.data.objects.new('isik', d)
    o.location = loc
    o.rotation_euler = (Vector(target) - Vector(loc)).to_track_quat('-Z', 'Y').to_euler()
    bpy.context.collection.objects.link(o)
    return o


def backdrop(color, y=6, rough=.9):
    """Zemini duvara kıvrılarak bağlanan fon."""
    p = [(-14, 0)] + [(y - 3 + 3 * math.sin(a), 3 - 3 * math.cos(a)) for a in [math.pi / 2 * i / 12 for i in range(13)]] + [(y, 22)]
    v = [(x, a, b) for a, b in p for x in (-22, 22)]
    return mesh('fon', v, [(2 * i, 2 * i + 1, 2 * i + 3, 2 * i + 2) for i in range(len(p) - 1)], mat('fon' + color, color, rough))


def beam(x_top, x_low, y, color, strength, width=.25, spread=1.1, z=(9, 0)):
    """Tepeden inen, aşağı doğru sönen ışık huzmesi."""
    m = bpy.data.materials.new('huzme')
    m.use_nodes = True
    t = m.node_tree
    t.nodes.remove(t.nodes['Principled BSDF'])
    uv, sep = t.nodes.new('ShaderNodeUVMap'), t.nodes.new('ShaderNodeSeparateXYZ')
    t.links.new(uv.outputs[0], sep.inputs[0])

    def math_(op, a, b):
        n = t.nodes.new('ShaderNodeMath')
        n.operation = op
        for i, v in enumerate((a, b)):
            if isinstance(v, (int, float)):
                n.inputs[i].default_value = v
            else:
                t.links.new(v, n.inputs[i])
        return n.outputs[0]
    side = math_('SINE', math_('MULTIPLY', sep.outputs[0], math.pi), 0)
    glow = math_('MULTIPLY', math_('POWER', side, 1.6), math_('MULTIPLY', math_('POWER', sep.outputs[1], 1.5), strength))
    e, tr, add = t.nodes.new('ShaderNodeEmission'), t.nodes.new('ShaderNodeBsdfTransparent'), t.nodes.new('ShaderNodeAddShader')
    e.inputs[0].default_value = rgb(color)
    t.links.new(glow, e.inputs[1])
    t.links.new(e.outputs[0], add.inputs[0])
    t.links.new(tr.outputs[0], add.inputs[1])
    t.links.new(add.outputs[0], t.nodes['Material Output'].inputs[0])
    o = mesh('huzme', [(x_low - spread, y, z[1]), (x_low + spread, y, z[1]), (x_top + width, y, z[0]), (x_top - width, y, z[0])], [(0, 1, 2, 3)], m, False)
    for loop, c in zip(o.data.uv_layers.new().data, ((0, 0), (1, 0), (1, 1), (0, 1))):
        loop.uv = c
    o.visible_shadow = o.visible_diffuse = o.visible_glossy = False


def scatter(o, n, clear=1.35, x=2.7, z=(.2, 6.2), y=(-2.2, 2.5), s=(.6, 1.1)):
    """Nesneleri ürünün önünü kapatmadan havaya dağıtır."""
    placed = []
    for _ in range(4000):
        if len(placed) == n:
            break
        p = Vector((R.uniform(-x, x), R.uniform(*y), R.uniform(*z)))
        size = R.uniform(*s)
        if abs(p.x) < clear + size * .45 and .1 < p.z < 4.9 and p.y < 1.6:
            continue
        if any((p - q).length < 1.15 * (size + k) * .62 for q, k in placed):
            continue
        placed.append((p, size))
        copy(o, p, [R.uniform(0, 6.3) for _ in range(3)], size)


# --- Ürünler (markasız örnekler) ---

def cup(drink, name='icecek', z0=0.0, straw='FFFFFF'):
    clear = mat('plastik', 'FFFFFF', .03, glass=1, ior=1.25)
    liquid = noise_bump(mat(name, drink, .28, sss=.25), 26, .25)
    parts = [
        lathe('sivi', [(.001, .05), (.62, .05), (.66, .12), (.86, 2.35), (.8, 2.42), (.001, 2.44)], liquid),
        lathe('bardak', [(.001, 0), (.68, 0), (.71, .06), (.92, 2.6), (.99, 2.64), (.99, 2.7), (.9, 2.7), (.885, 2.6), (.68, .1), (.001, .04)], clear),
        lathe('kapak', [(1.0, 2.68), (1.02, 2.74), (.98, 2.8), (.93, 2.83)] + [(.93 * math.cos(a) ** .8, 2.83 + .62 * math.sin(a)) for a in [.15 * i for i in range(1, 9)]] + [(.2, 3.45)], clear),
        lathe('pipet', [(.07, .6), (.07, 4.3), (.05, 4.3), (.05, .6)], mat('pipet' + straw, straw, .35), 24, 0),
    ]
    parts[3].rotation_euler, parts[3].location = (0, .1, 0), (-.12, 0, 0)
    for p in parts:
        p.location.z += z0


def jar(z0=0.0, color='F7C9D6'):
    cream = mat('kavanoz', color, .2, coat=1)
    lid = mat('kapak_altin', 'E9B27C', .18, metal=1)
    for o in (lathe('govde', [(.001, 0), (.95, 0), (1.05, .08), (1.05, 1.05), (.98, 1.14), (.001, 1.14)], cream),
              lathe('kapak', [(.001, 1.14), (.99, 1.14), (1.02, 1.18), (1.02, 1.7), (.96, 1.78), (.001, 1.78)], lid)):
        o.location.z += z0


def speaker(z0=0.0):
    body = noise_bump(mat('kumas', '241C38', .7), 180, .5)
    ring = mat('halka', 'D9B8FF', .3, glow=9)
    for o in (lathe('govde', [(.001, 0), (.98, 0), (1.06, .1), (1.06, 2.5), (.96, 2.66), (.001, 2.68)], body),
              lathe('isik', [(1.03, 2.3), (1.085, 2.32), (1.085, 2.38), (1.03, 2.4)], ring),
              lathe('taban', [(.001, -.02), (1.09, -.02), (1.09, .05), (.001, .05)], mat('krom', 'B9A9CC', .15, metal=1))):
        o.location.z += z0


def perfume(z0=0.0):
    glass = mat('sise', 'FFFFFF', .02, glass=1, ior=1.45)
    juice = mat('parfum', 'F2A93B', .12, sss=.5, coat=1)
    gold = mat('altin', 'E8B45A', .16, metal=1)
    box((0, 0, z0 + 1.0), (1.7, .8, 2.0), glass, .16)
    box((0, 0, z0 + .9), (1.42, .54, 1.5), juice, .1)
    lathe('boyun', [(.24, 2.0), (.24, 2.2)], gold).location.z = z0
    box((0, 0, z0 + 2.52), (.72, .6, .64), gold, .08)


# --- Uçuşan nesneler ---

def strawberry():
    def r(t):
        return .52 * math.sin(math.pi * min(1, t * 1.02)) ** .62 * (1.12 - .5 * t)
    prof = [(max(.001, r(i / 26)), .55 - 1.25 * i / 26) for i in range(27)]
    red = mat('cilek', 'C40E1C', .22, sss=.18, coat=.8)
    body = lathe('cilek', prof, red, 56, 1, lambda a, z: 1 + .035 * math.sin(3 * a + 1))
    seeds_v, seeds_f = [], []
    for k in range(150):
        t = .07 + .87 * (k + .5) / 150
        a = k * 2.39996
        rad, z = r(t), .55 - 1.25 * t
        c = Vector((rad * math.cos(a), rad * math.sin(a), z)) * 1.004
        out = Vector((math.cos(a), math.sin(a), -.25)).normalized()
        up = Vector((0, 0, 1)) - out * out.z
        up.normalize()
        side = out.cross(up)
        b = len(seeds_v)
        seeds_v += [c + up * .034, c + side * .018, c - up * .03, c - side * .018, c + out * .017]
        seeds_f += [(b, b + 1, b + 4), (b + 1, b + 2, b + 4), (b + 2, b + 3, b + 4), (b + 3, b, b + 4)]
    mesh('cekirdek', seeds_v, seeds_f, mat('cekirdek', 'E9B43C', .4)).parent = body
    green = mat('yaprak', '3E8E22', .4, sss=.15)
    for k in range(9):
        a = math.tau * k / 9 + R.uniform(-.2, .2)
        n, v, f = 7, [], []
        for i in range(n):
            t = i / (n - 1)
            w = .13 * math.sin(math.pi * min(.98, t * .85 + .12))
            rr, zz = .05 + .52 * t, .53 + .08 * math.sin(t * 3) + R.uniform(.1, .3) * t * t
            for s in (-1, 0, 1):
                v.append((rr * math.cos(a) - s * w * math.sin(a), rr * math.sin(a) + s * w * math.cos(a), zz + .04 * abs(s)))
        for i in range(n - 1):
            for s in (0, 1):
                q = i * 3 + s
                f.append((q, q + 1, q + 4, q + 3))
        mesh('yaprak', v, f, green, sub=1).parent = body
    hide_source(body)
    return body


def bean():
    def shape(sign):
        v, f, n, seg = [], [], 14, 28
        for i in range(n + 1):
            p = math.pi * i / n
            for j in range(seg):
                a = math.tau * j / seg
                x, y, z = .42 * math.cos(p), .3 * math.sin(p) * math.cos(a), .24 * math.sin(p) * math.sin(a)
                if z > 0:
                    z = z * .35 - .09 * math.exp(-((y - .03 * math.sin(x * 7)) / .035) ** 2) * math.sin(p)
                v.append((x, y, z))
        for i in range(n):
            for j in range(seg):
                k = (j + 1) % seg
                f.append((i * seg + j, i * seg + k, (i + 1) * seg + k, (i + 1) * seg + j))
        return v, f
    o = mesh('cekirdek_kahve', *shape(1), noise_bump(mat('kahve', '5A2811', .32, coat=.35), 14, .15), sub=1)
    hide_source(o)
    return o


def feather(m):
    n, v, f = 54, [], []
    for i in range(n):
        t = i / (n - 1)
        w = .2 * math.sin(math.pi * min(.985, t * .82 + .165)) ** .62 * (1 - .16 * abs(math.sin(i * 2.4)) * (.3 + t))
        for s in (-1, -.5, 0, .5, 1):
            v.append((s * w + .1 * t * t, .05 * math.cos(s * 1.5) - .22 * t * t + .012 * math.sin(i * 5 + s * 9), t * 1.6 - abs(s) * .1))
    for i in range(n - 1):
        for s in range(4):
            q = i * 5 + s
            f.append((q, q + 1, q + 6, q + 5))
    o = mesh('tuy', v, f, m)
    hide_source(o)
    return o


def petal(m):
    n, v, f = 9, [], []
    for i in range(n):
        t = i / (n - 1)
        w = .34 * math.sin(math.pi * min(.9, t * .75 + .1)) ** .7
        for s in (-1, -.4, .4, 1):
            v.append((s * w, .16 * abs(s) - .35 * t * t, t))
    for i in range(n - 1):
        for s in range(3):
            q = i * 4 + s
            f.append((q, q + 1, q + 5, q + 4))
    o = mesh('petal', v, f, m, sub=1)
    hide_source(o)
    return o


def wing(side, tip, root, z0):
    """Ürünün arkasından açılan kanat: üç sıra tüy, uçlara doğru uzar."""
    rows = [(17, .42, 1.28, tip, .32), (15, .32, .82, 'orta', .16), (13, .24, .52, root, .02)]
    for n, base, length, name, y in rows:
        fe = feather(name if not isinstance(name, str) else bpy.data.materials['kanat_orta'])
        for i in range(n):
            t = i / (n - 1)
            ang = math.radians(8 + 118 * t)
            px, pz = .62 + base * 1.9 * (1 - t) ** .7, 1.75 + 1.15 * (1 - t) - .55 * t
            s = length * (1.12 - .55 * t) * R.uniform(.94, 1.06)
            copy(fe, (side * px, .55 + y + .012 * i, z0 + pz), Euler((R.uniform(-.1, .1), side * ang, side * R.uniform(-.1, .1))), s)


def cloth(m, seed, z, amp, width, y=1.4, lift=.0):
    """Rüzgârda savrulan kumaş şeridi."""
    nx, ny, v, f = 150, 40, [], []
    for i in range(nx):
        x = -7 + 14 * i / (nx - 1)
        for j in range(ny):
            q = j / (ny - 1) - .5
            wz = z + lift * x + amp * math.sin(x * .8 + seed) + .28 * math.sin(x * 1.9 + seed * 2 + q * 3)
            v.append((x, y + .55 * math.sin(x * 1.3 + q * 5 + seed) + .16 * math.sin(x * 3.1 + q * 13), wz + q * width * (1 + .35 * math.sin(x * 1.1 + seed * 3))))
    for i in range(nx - 1):
        for j in range(ny - 1):
            q = i * ny + j
            f.append((q, q + 1, q + ny + 1, q + ny))
    return mesh('kumas', v, f, m, sub=1)


def drops(m, n, r=(.02, .07)):
    for _ in range(n):
        sphere((R.uniform(-3, 3), R.uniform(-2, 2.4), R.uniform(0, 6.6)), R.uniform(*r), m, 16)


# --- Sahneler: (ad, ürünü koyan işlev, ışık) ---

def cilek(product):
    backdrop('F6BDB2', 9)
    soft = mat('cicek', 'FFE9E1', .85, sss=.6, glow=.12)
    leaf = petal(soft)
    for _ in range(330):  # arkada bulanık çiçek duvarı
        c = Vector((R.uniform(-5.2, 5.2), R.uniform(6.2, 7.8), R.uniform(-.4, 9)))
        size, turn = R.uniform(.45, .85), R.random() * 6
        for ring, tilt in ((7, .95), (5, .5)):
            for k in range(ring):
                copy(leaf, c, Euler((tilt, math.tau * k / ring + turn + ring, 0), 'XYZ'), size * (.6 + .4 * tilt))
    b = strawberry()
    for p, r, s in [((-2.0, .3, 3.9), (.2, .3, .4), 1.15), ((2.15, .4, 1.1), (-.4, -.5, 1), 1.0), ((1.95, .9, 4.7), (.5, 2.4, 0), .85),
                    ((-1.75, -2.3, .55), (.5, .9, .3), 1.05), ((-2.3, 1.6, 1.9), (1.2, -.6, 0), .8), ((.4, 1.9, 5.7), (.3, 2.0, 0), .75), ((2.35, -1.7, 3.0), (1, .3, 2), .62)]:
        copy(b, p, r, s)
    drops(mat('damla', 'D3131F', .05, glass=.35, sss=.2, coat=1), 70)
    if product:
        cup('D8202E', z0=.55)
    light('AREA', (-4, -5, 8), (0, 0, 2.5), 620, 'FFF1E4', 3)
    light('AREA', (5, -2, 5), (0, 0, 2.5), 240, 'FFC9CF', 4)
    light('AREA', (1, 3.2, 8), (0, 0, 2), 300, 'FFFFFF', 2)
    light('AREA', (0, 2.6, 7.5), (0, 7.5, 3.5), 520, 'FFEDE4', 5)
    return 'F3CFC8', .75, .35


def kanat(product):
    backdrop('E9B273')
    marble = noise_bump(mat('mermer', 'F0D9B8', .16), 1.4, .02, 'D9B283')
    box((0, 0, -.17), (30, 9, .4), marble, .02)
    mat('kanat_uc', 'FFF3DF', .5, sss=.5, glow=.2)
    mat('kanat_orta', 'FFB79A', .5, sss=.5, glow=.18)
    mat('kanat_kok', 'F2664F', .6, sss=.4)
    for s in (-1, 1):
        wing(s, bpy.data.materials['kanat_uc'], bpy.data.materials['kanat_kok'], .75)
    fe = feather(bpy.data.materials['kanat_uc'])
    scatter(fe, 9, 2.0, s=(.2, .38))
    for _ in range(90):
        sphere((R.uniform(-2.6, 2.6), R.uniform(-1.5, 1.8), R.uniform(.3, 6)), R.uniform(.008, .022), mat('kivilcim', 'FFD58A', .5, glow=14), 10)
    if product:
        cup('8DB53C', 'matcha', .5)
    for x in (-.5, 0, .5):
        beam(x * .8, x * 4.4, 2.6, 'FFC766', .95, .12, .75)
    light('SPOT', (0, -.6, 10), (0, 0, 0), 3000, 'FFD08A', .2, angle=30, blend=.5)
    light('AREA', (0, 3, 5), (0, 0, 2.6), 380, 'FFE3B0', 3)
    light('AREA', (-4, -5, 6), (0, 0, 2.5), 620, 'FFE6C4', 3)
    light('AREA', (4, -4, 4), (0, 0, 2.5), 330, 'FFC99A', 3)
    return 'F0C692', .7, .5


def neon(product):
    dark = noise_bump(mat('beton', '2A2140', .7), 5, .25)
    box((0, -.2, -.25), (7.5, 5.2, .5), dark, .05)
    for loc, size in [((0, 2.2, .18), (7.5, .3, .5)), ((-3.6, -.2, .18), (.3, 5.2, .5)), ((3.6, -.2, .18), (.3, 5.2, .5))]:
        box(loc, size, dark, .04)
    stone = mat('cakil', '4B3E66', .75)
    pebble = sphere((0, 0, -400), .1, stone, 10)
    for _ in range(1500):
        o = copy(pebble, (R.uniform(-3.4, 3.4), R.uniform(-2.7, 2), R.uniform(0, .05)), (R.random() * 3, R.random() * 3, 0), R.uniform(.35, .85))
        o.scale.z *= .6
    wall = mat('bina', '3A2570', .8)
    glow = [mat(f'tabela{i}', c, .5, glow=g) for i, (c, g) in enumerate([('B026FF', 5), ('FF2FA0', 5), ('7A4DFF', 4), ('F3D9FF', 3.5), ('5B21B6', 1.6)])]
    for row, y in enumerate((6, 9, 13, 18)):
        for x in range(-7, 8):
            if row < 2 and abs(x) < 2:
                continue
            w, h = R.uniform(1.2, 1.9), R.uniform(2.5, 6.5) + row * .9 + abs(x) * .32
            px = x * 1.55 * (1 + row * .2) + R.uniform(-.2, .2)
            box((px, y, h / 2 - 2), (w, 1.5, h), wall, 0)
            face = y - .77
            for gx in range(5):  # yanan pencereler
                for gz in range(int(h / .34)):
                    if R.random() < .5:
                        box((px + (gx - 2) * w * .19, face, -1.6 + gz * .34), (w * .12, .02, .17), glow[R.choice((0, 2, 3, 4, 4, 4))], 0)
            if R.random() < .85:
                box((px + R.uniform(-.3, .3), face - .15, R.uniform(.8, max(1, h - 3))), (R.uniform(.25, .45), .08, R.uniform(.8, 1.7)), R.choice(glow[:4]), .02)
    if product:
        speaker(.05)
    light('SPOT', (0, .5, 11), (0, 0, 0), 5200, 'D9CBFF', .1, angle=28, blend=.5)
    beam(0, 0, 3, 'A58BFF', .5, .5, 2.6, (10, -.5))
    light('AREA', (0, -6, 5), (0, 0, 1.4), 420, 'B79CFF', 4)
    light('AREA', (-4.5, -3, 3.5), (0, 0, 1.6), 900, 'C04DFF', 2)
    light('AREA', (4.5, -3, 3.5), (0, 0, 1.6), 700, 'FF4FB0', 2)
    light('AREA', (0, 5, 4.5), (0, 0, 1.6), 700, '9A6BFF', 3)
    return '2A1266', 1.0, .6


def bulut(product):
    backdrop('A9C9FF', 9)
    white = mat('bulut', 'FFFFFF', .95, sss=.9)
    puff = sphere((0, 0, -400), 1, white, 40)
    noise = bpy.data.textures.new('b', 'CLOUDS')
    noise.noise_scale = .5
    d = puff.modifiers.new('d', 'DISPLACE')
    d.texture, d.strength = noise, .35
    puff.modifiers.move(0, 0)
    ev = puff.evaluated_get(bpy.context.evaluated_depsgraph_get())
    puff.data = bpy.data.meshes.new_from_object(ev)
    puff.modifiers.clear()

    def cloud(x, y, z, s, n=11):
        for _ in range(n):
            a = R.uniform(-1, 1)
            copy(puff, (x + a * 1.35 * s, y + R.uniform(-.4, .4) * s, z + R.uniform(-.12, .42) * s * (1 - a * a)), (R.random() * 6, R.random() * 6, 0), s * R.uniform(.38, .62) * (1.15 - .5 * abs(a)))
    cloud(0, .1, -.25, 1.75, 26)
    for c in [(-2.5, -1.6, -.3, 1.2), (2.6, -1.4, -.4, 1.3), (-2.6, 1.8, 2.9, .75), (2.6, 2.2, 4.0, .85), (-1.9, 3.5, 5.9, .8), (2.1, 1, 1.5, .5), (-3, 3, .9, 1.3), (3.2, 3.4, 1.1, 1.4)]:
        cloud(*c)
    moon = noise_bump(mat('ay', 'FFE9C9', .8, glow=.55), 2.2, .5)
    sphere((0, 5.2, 4.7), 2.0, moon, 96)
    star = mat('yildiz', 'FFE7B5', .4, glow=9)
    for _ in range(46):
        sphere((R.uniform(-3.4, 3.4), R.uniform(2, 6), R.uniform(1.5, 8)), R.uniform(.012, .035), star, 10)
    pearl = mat('inci', 'FFE3EC', .12, coat=1)
    for _ in range(16):
        sphere((R.choice((-1, 1)) * R.uniform(1.4, 2.6), R.uniform(-1.4, 1), R.uniform(1.2, 4.8)), R.uniform(.06, .17), pearl)
    if product:
        jar(.85)
    light('AREA', (-4, -5, 7), (0, 0, 1.8), 520, 'FFE3D2', 3)
    light('AREA', (5, -2, 4), (0, 0, 1.8), 260, 'FFB4D2', 3)
    light('AREA', (0, 2.4, 4.6), (0, 0, 1.4), 200, 'FFE9C9', 1.2)
    return 'C4D6FF', .8, .35


def kahve(product):
    backdrop('C07A3E')
    b = bean()
    # Bardağı saran kahve çekirdeği girdabı
    for i in range(260):
        t = i / 260
        a = t * math.tau * 3.2
        rad = 1.55 + 1.25 * t + R.uniform(-.16, .16)
        if math.sin(a) < .25 and abs(rad * math.cos(a)) < 1.35:
            continue  # ürünün önü açık kalsın
        copy(b, (rad * math.cos(a), rad * math.sin(a) * .8 + .2, .35 + 5.6 * t + R.uniform(-.2, .2)), [R.uniform(0, 6.3) for _ in range(3)], R.uniform(.5, .85))
    for p, s in [((-1.7, -3.4, .5), 1.7), ((1.75, -3.2, 5.2), 1.5), ((1.9, -3.6, .9), 1.3)]:
        copy(b, p, (R.random() * 6, R.random() * 6, R.random() * 6), s)
    dust = mat('toz', 'E0A15E', .6)
    for _ in range(260):
        sphere((R.uniform(-2.9, 2.9), R.uniform(-2, 2.4), R.uniform(.1, 6.4)), R.uniform(.007, .024), dust, 8)
    if product:
        cup('E3BE98', 'latte', .5, '3A170A')
    light('SPOT', (-3.2, 1.8, 9.5), (0, 0, 1.5), 6500, 'FFC27A', .25, angle=34, blend=.7)
    light('AREA', (-4, -5, 6), (0, 0, 2.5), 900, 'FFE2BF', 3)
    beam(-2.6, 1.2, 2.8, 'FFC27A', .6, .4, 1.8)
    light('AREA', (4.5, -2.5, 4), (0, 0, 2.5), 480, 'FFAA66', 3)
    light('AREA', (0, 3.5, 6), (0, 0, 2), 260, 'FFD49A', 2)
    return 'D69A62', .7, .5


def ipek(product):
    backdrop('0E6B4F')
    silk = mat('ipek', '0C8F63', .28, coat=.3)
    cloth(silk, .6, 4.5, .55, 1.9, 1.9, -.16)
    cloth(silk, 2.9, 1.9, .5, 1.6, 2.3, .22)
    front = cloth(silk, 4.4, .1, .16, 1.0, -1.9, .02)
    front.rotation_euler = (.35, 0, 0)
    gold = mat('altin', 'E8B45A', .16, metal=1)
    stone = noise_bump(mat('kaide', '0F5A44', .25, coat=.5), 1.6, .02, '1B7A5E')
    lathe('kaide', [(.001, 0), (1.75, 0), (1.8, .05), (1.8, .62), (1.75, .67), (.001, .67)], stone)
    lathe('halka', [(1.81, .3), (1.84, .32), (1.84, .37), (1.81, .39)], gold)
    ring = []
    for i in range(96):
        a = math.tau * i / 96
        for k in range(12):
            b = math.tau * k / 12
            ring.append(((1.95 + .045 * math.cos(b)) * math.cos(a), .045 * math.sin(b), (1.95 + .045 * math.cos(b)) * math.sin(a)))
    o = mesh('cember', ring, [(i * 12 + k, i * 12 + (k + 1) % 12, ((i + 1) % 96) * 12 + (k + 1) % 12, ((i + 1) % 96) * 12 + k) for i in range(96) for k in range(12)], gold)
    o.location = (0, .9, 2.5)
    for _ in range(26):
        sphere((R.choice((-1, 1)) * R.uniform(1.2, 2.7), R.uniform(-1.6, 1.4), R.uniform(.8, 5.6)), R.uniform(.03, .1), gold, 24)
    if product:
        perfume(.68)
    light('SPOT', (0, -.5, 10), (0, 0, .5), 2600, 'FFF0CF', .3, angle=34, blend=.7)
    light('AREA', (-4.5, -4.5, 6), (0, 0, 2.2), 560, 'F6FFE9', 3)
    light('AREA', (5, -2, 3.5), (0, 0, 2.2), 260, 'FFD79A', 3)
    light('AREA', (0, 4, 6), (0, 0, 2), 260, 'BFFFE4', 3)
    return '4FA889', .65, .4


SCENES = dict(cilek=cilek, kanat=kanat, neon=neon, bulut=bulut, kahve=kahve, ipek=ipek)


def main():
    name, out = sys.argv[1:3]
    draft = '--taslak' in sys.argv
    bpy.ops.wm.read_factory_settings(use_empty=True)
    s = bpy.context.scene
    world, strength, exposure = SCENES[name]('--urunsuz' not in sys.argv)
    s.world = bpy.data.worlds.new('dunya')
    s.world.use_nodes = True
    bg = s.world.node_tree.nodes['Background']
    bg.inputs[0].default_value, bg.inputs[1].default_value = rgb(world), strength

    c = bpy.data.cameras.new('kamera')
    c.lens, c.sensor_width = 62, 36
    c.dof.use_dof, c.dof.focus_distance, c.dof.aperture_fstop = True, 11.1, .75
    cam = bpy.data.objects.new('kamera', c)
    cam.location = (0, -11.5, 2.75)
    cam.rotation_euler = (math.radians(89.6), 0, 0)
    s.collection.objects.link(cam)
    s.camera = cam

    s.render.engine = 'CYCLES'
    s.cycles.samples = 24 if draft else 32
    s.cycles.use_denoising = True
    s.cycles.max_bounces, s.cycles.transmission_bounces = 8, 8
    s.cycles.volume_bounces = 0
    s.cycles.sample_clamp_indirect = 6
    s.render.resolution_x, s.render.resolution_y = 1080, 1350
    s.render.resolution_percentage = 33 if draft else 80 if '--urunsuz' in sys.argv else 100
    s.view_settings.view_transform = 'AgX'
    s.view_settings.look = 'AgX - Punchy'
    s.view_settings.exposure = exposure
    s.render.filepath = out
    bpy.ops.render.render(write_still=True)


main()
