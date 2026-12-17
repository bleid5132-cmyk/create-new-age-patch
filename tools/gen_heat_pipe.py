#!/usr/bin/env python3
"""FissionCore v0.3.4 heat pipe assets, rebuilt 1:1 from Create 6.0.11's fluid pipe.

Reads Create's real models/textures from the Gradle-cached Create jar and writes:
  * textures: heat_pipe_{cold,warm,hot}.png (Create pipes.png atlas, recoloured steel tube + brass rims),
    heat_pipe_connected_{cold,warm,hot}.png (pipes_connected.png atlas), heat_pipe_glass.png (glass_fluid_pipe.png)
  * models/block/heat_pipe/<level>/*: every Create fluid_pipe model (cores, connection, rim_connector, rim, drain,
    casing, item) with identical elements/UVs, only the texture references changed; heat_pipe/glass/window
  * blockstates/heat_pipe.json: multipart reproducing PipeAttachmentModel + FluidPipeBlockEntity rim logic
Usage: python3 tools/gen_heat_pipe.py
"""
import glob, io, itertools, json, os, shutil, zipfile
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
A = os.path.join(ROOT, 'src/main/resources/assets/fissioncore')
JAR = glob.glob(os.path.expanduser('~/.gradle/caches/modules-2/files-2.1/com.simibubi.create/create-1.21.1/*/*/create-1.21.1-*.jar'))[0]
Z = zipfile.ZipFile(JAR)
def cj(p): return json.loads(Z.read('assets/create/' + p))
def ci(p): return Image.open(io.BytesIO(Z.read('assets/create/' + p))).convert('RGBA')

LEVELS = ['cold', 'warm', 'hot']
DIRS = ['down', 'up', 'north', 'south', 'west', 'east']          # Direction.values() order
OPP = {'down': 'up', 'up': 'down', 'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west'}
AXIS = {'down': 'y', 'up': 'y', 'north': 'z', 'south': 'z', 'west': 'x', 'east': 'x'}

# ------------------------------------------------------------------ textures
def grad(stops, t):
    t = max(0.0, min(1.0, t))
    for (t0, c0), (t1, c1) in zip(stops, stops[1:]):
        if t <= t1:
            k = (t - t0) / (t1 - t0) if t1 > t0 else 0
            return tuple(int(round(c0[i] + (c1[i] - c0[i]) * k)) for i in range(3))
    return stops[-1][1]
def hx(h): return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))
PAL = {
    'steel': [(0, hx('#262a30')), (0.35, hx('#525a64')), (0.7, hx('#8d97a2')), (1, hx('#c6ced6'))],
    'brass': [(0, hx('#3c2408')), (0.35, hx('#8a5a1c')), (0.7, hx('#d09a3c')), (1, hx('#f6dc8a'))],
    'warm':  [(0, hx('#2c2020')), (0.35, hx('#64463c')), (0.7, hx('#a87a64')), (1, hx('#e0b49a'))],
    'warmb': [(0, hx('#3a1e08')), (0.35, hx('#86501a')), (0.7, hx('#c8863a')), (1, hx('#f0c47a'))],
    'hot':   [(0, hx('#3a0e04')), (0.35, hx('#a0300c')), (0.7, hx('#f07a22')), (1, hx('#ffd07a'))],
    'hot2':  [(0, hx('#4a1406')), (0.35, hx('#c04210')), (0.7, hx('#ff9a34')), (1, hx('#ffe6a8'))],
    'hotb':  [(0, hx('#3a1a06')), (0.35, hx('#8a4a16')), (0.7, hx('#d8903a')), (1, hx('#ffe08a'))],
}
def lum(p): return 0.299 * p[0] + 0.587 * p[1] + 0.114 * p[2]
def recolor(img, pal_of):
    """Luminance-preserving recolour; pal_of(x, y) -> palette name or None (keep pixel)."""
    out = img.copy(); px = out.load(); src = img.load()
    ls = [lum(src[x, y]) for x in range(img.width) for y in range(img.height)
          if src[x, y][3] > 0 and pal_of(x, y, src[x, y]) is not None]
    lo, hi = min(ls), max(ls)
    for x in range(img.width):
        for y in range(img.height):
            p = src[x, y]
            if p[3] == 0: continue
            pal = pal_of(x, y, p)
            if pal is None: continue
            c = grad(PAL[pal], (lum(p) - lo) / max(1.0, hi - lo))
            px[x, y] = c + (p[3],)
    return out
def is_brass_region(x, y):
    # Create pipes.png (32 px): rim strip + rim face (x 18..31, y 22..31) and drain nozzle (x 24..31, y 16..21)
    return (x >= 18 and y >= 22) or (x >= 24 and 16 <= y <= 21)
def save_anim(frames, path, frametime=8):
    w, h = frames[0].size
    sheet = Image.new('RGBA', (w, h * len(frames)))
    for i, f in enumerate(frames): sheet.paste(f, (0, i * h))
    sheet.save(path)
    with open(path + '.mcmeta', 'w') as f: json.dump({'animation': {'frametime': frametime, 'interpolate': True}}, f, indent=2)

def build_textures():
    T = os.path.join(A, 'textures/block')
    for old in glob.glob(os.path.join(T, 'heat_pipe_*.png*')):
        if 'steam' not in os.path.basename(old): os.remove(old)
    pipes, conn, glass = ci('textures/block/pipes.png'), ci('textures/block/pipes_connected.png'), ci('textures/block/glass_fluid_pipe.png')
    tube_pal = {'cold': 'steel', 'warm': 'warm', 'hot': 'hot'}
    rim_pal = {'cold': 'brass', 'warm': 'warmb', 'hot': 'hotb'}
    for lv in LEVELS:
        a = recolor(pipes, lambda x, y, p: rim_pal[lv] if is_brass_region(x, y) else tube_pal[lv])
        b = recolor(conn, lambda x, y, p: None if (x >= 24 and 16 <= y < 24) else tube_pal[lv])  # unused CT marker cell
        if lv == 'hot':
            a2 = recolor(pipes, lambda x, y, p: rim_pal[lv] if is_brass_region(x, y) else 'hot2')
            b2 = recolor(conn, lambda x, y, p: None if (x >= 24 and 16 <= y < 24) else 'hot2')
            save_anim([a, a2], os.path.join(T, 'heat_pipe_hot.png'))
            save_anim([b, b2], os.path.join(T, 'heat_pipe_connected_hot.png'))
        else:
            a.save(os.path.join(T, 'heat_pipe_%s.png' % lv)); b.save(os.path.join(T, 'heat_pipe_connected_%s.png' % lv))
    # glass: copper frame -> steel, glass pixels (blue dominant) kept as a cool pale cyan
    def gpal(x, y, p):
        return None if p[2] > p[0] else 'steel'
    g = recolor(glass, gpal)
    px = g.load()
    for x in range(g.width):
        for y in range(g.height):
            p = px[x, y]
            if p[3] and p[2] > p[0]:
                px[x, y] = (int(p[0] * 0.92), int(p[1] * 0.98), min(255, int(p[2] * 1.02)), p[3])
    g.save(os.path.join(T, 'heat_pipe_glass.png'))

# ------------------------------------------------------------------ models
CORE_LETTERS = {  # axis -> letter -> direction (from Create's fluid_pipe blockstate)
    'x': {'l': 'south', 'r': 'north', 'u': 'up', 'd': 'down'},
    'y': {'l': 'east', 'r': 'west', 'u': 'south', 'd': 'north'},
    'z': {'l': 'east', 'r': 'west', 'u': 'up', 'd': 'down'},
}
CORE_NAMES = ['lu', 'ru', 'ld', 'rd', 'ud', 'u', 'd', 'lr', 'l', 'r']

def retex(model, lv):
    m = json.loads(json.dumps(model))
    if 'parent' in m and m['parent'].startswith('create:block/fluid_pipe/'):
        m['parent'] = 'fissioncore:block/heat_pipe/%s/%s' % (lv, m['parent'].split('/')[-1])
    tex = m.get('textures', {})
    for k, v in list(tex.items()):
        if v == 'create:block/pipes': tex[k] = 'fissioncore:block/heat_pipe_%s' % lv
        elif v == 'create:block/pipes_connected': tex[k] = 'fissioncore:block/heat_pipe_connected_%s' % lv
        elif v in ('block/copper_block', 'minecraft:block/copper_block'): tex[k] = 'fissioncore:block/heat_pipe_%s' % lv
    m.pop('credit', None)
    return m

def build_models():
    M = os.path.join(A, 'models/block/heat_pipe')
    if os.path.isdir(M): shutil.rmtree(M)
    inv = os.path.join(A, 'models/block/heat_pipe_inventory.json')
    for lv in LEVELS:
        d = os.path.join(M, lv); os.makedirs(d)
        names = ['core_x', 'core_y', 'core_z', 'casing', 'item'] + ['%s_%s' % (n, a) for n in CORE_NAMES for a in 'xyz']
        for n in names:
            json.dump(retex(cj('models/block/fluid_pipe/%s.json' % n), lv), open(os.path.join(d, n + '.json'), 'w'), indent=1)
        for part in ['connection', 'rim_connector', 'rim', 'drain']:
            for dd in DIRS:
                json.dump(retex(cj('models/block/fluid_pipe/%s/%s.json' % (part, dd)), lv),
                          open(os.path.join(d, '%s_%s.json' % (part, dd)), 'w'), indent=1)
    gd = os.path.join(M, 'glass'); os.makedirs(gd)
    w = cj('models/block/fluid_pipe/window.json'); w.pop('credit', None)
    w['textures'] = {'0': 'fissioncore:block/heat_pipe_glass', 'particle': 'fissioncore:block/heat_pipe_cold'}
    w['render_type'] = 'minecraft:cutout'
    json.dump(w, open(os.path.join(gd, 'window.json'), 'w'), indent=1)
    if os.path.exists(inv): os.remove(inv)
    json.dump({'parent': 'fissioncore:block/heat_pipe/cold/item'}, open(os.path.join(A, 'models/item/heat_pipe.json'), 'w'), indent=2)

# ------------------------------------------------------------------ Create's attachment logic per state
def parts_for(conn, windowed):
    """conn: dict dir -> 'none'|'pipe'|'flange'. Returns list of (model, leveled, rotation)."""
    connected = [d for d in DIRS if conn[d] != 'none']
    open_ = set()
    if len(connected) == 1: open_ = {OPP[connected[0]]}
    elif not connected: open_ = {'up', 'down'}
    tube = {d: conn[d] != 'none' or d in open_ for d in DIRS}
    tubes = [d for d in DIRS if tube[d]]
    straight = None
    if len(tubes) == 2 and OPP[tubes[0]] == tubes[1]: straight = AXIS[tubes[0]]
    glass = windowed and straight is not None
    out = []
    if glass:
        rot = {'y': {}, 'x': {'x': 90, 'y': 90}, 'z': {'x': 90}}[straight]
        out.append(('glass/window', False, rot))
    else:
        for ax in 'xyz':
            L = CORE_LETTERS[ax]
            s = ''.join(c for c in 'lrud' if tube[L[c]])
            name = {'lu': 'lu', 'ru': 'ru', 'ld': 'ld', 'rd': 'rd', 'ud': 'ud', 'u': 'u', 'd': 'd', 'lr': 'lr', 'l': 'l', 'r': 'r'}.get(s)
            if name: out.append(('%s_%s' % (name, ax), True, None))
        casing = any(sum(1 for d in DIRS if AXIS[d] != ax and tube[d]) > 2 for ax in 'xyz')
        if casing: out.append(('casing', True, None))
    for d in DIRS:
        if not tube[d]: continue
        c = conn[d]
        if glass:
            if c == 'flange': out.append(('drain_' + d, True, None))
            elif c == 'none': out.append(('rim_' + d, True, None))
            continue
        if c == 'pipe':
            out.append((('connection_' if straight == AXIS[d] else 'rim_connector_') + d, True, None))
        elif c == 'flange':
            out += [('rim_connector_' + d, True, None), ('drain_' + d, True, None)]
        else:  # open end
            out += [('rim_connector_' + d, True, None), ('rim_' + d, True, None)]
    return out

VALS = ('none', 'pipe', 'flange')
KEYS = DIRS + ['windowed']
FULL = [frozenset(VALS)] * 6 + [frozenset(('false', 'true'))]

def minimise(terms):
    terms = set(terms)
    changed = True
    while changed:
        changed = False
        for i in range(len(KEYS)):
            groups = {}
            for t in terms:
                groups.setdefault(t[:i] + t[i + 1:], []).append(t)
            new = set()
            for rest, ts in groups.items():
                u = frozenset().union(*[t[i] for t in ts])
                new.add(rest[:i] + (u,) + rest[i:])
                if len(ts) > 1: changed = True
            terms = new
    return terms

def cond(t, extra):
    c = {}
    for k, s, full in zip(KEYS, t, FULL):
        if s != full: c[k] = '|'.join(v for v in (VALS if k != 'windowed' else ('false', 'true')) if v in s)
    c.update(extra)
    return c

def build_blockstate():
    usage = {}
    for combo in itertools.product(VALS, repeat=6):
        conn = dict(zip(DIRS, combo))
        for w in ('false', 'true'):
            for model, leveled, rot in parts_for(conn, w == 'true'):
                key = (model, leveled, json.dumps(rot, sort_keys=True))
                usage.setdefault(key, set()).add(tuple(frozenset([v]) for v in combo) + (frozenset([w]),))
    mp = []
    for (model, leveled, rot), terms in sorted(usage.items()):
        rot = json.loads(rot)
        terms = sorted(minimise(terms), key=lambda t: [sorted(s) for s in t])
        for lv in (LEVELS if leveled else [None]):
            extra = {'heat_level': lv} if lv else {}
            conds = [cond(t, extra) for t in terms]
            apply = {'model': 'fissioncore:block/heat_pipe/%s' % (model if not lv else lv + '/' + model)}
            if rot: apply.update(rot)
            mp.append({'when': conds[0] if len(conds) == 1 else {'OR': conds}, 'apply': apply})
    json.dump({'multipart': mp}, open(os.path.join(A, 'blockstates/heat_pipe.json'), 'w'), separators=(',', ':'))
    return len(mp)

if __name__ == '__main__':
    build_textures(); build_models(); n = build_blockstate()
    print('heat_pipe multipart entries:', n, 'bytes:', os.path.getsize(os.path.join(A, 'blockstates/heat_pipe.json')))
