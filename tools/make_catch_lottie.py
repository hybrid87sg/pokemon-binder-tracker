"""Generate the PokeBinder catch animation as Lottie JSON (transparent, 720x1280, 60 fps).

Usage:  python3 make_catch_lottie.py - app/src/main/res/raw/catch_ball.json     (app copy, no card picture)
        python3 make_catch_lottie.py card.webp catch.json                       (mockup copy with a sample card)
Frames: throw 0-62, swallow 82-126, drop 132-208, wobbles 214-292, click 300, exit 372-400.
"""
import json, math, base64, sys

W, H, FR, OP = 720, 1280, 60, 400
CX = 360
R = 64                       # ball radius
CARD_W, CARD_H = 330, 461
CARD_C = (360, 470)          # card centre at rest
HIT = (360, 440)             # where the ball strikes the card
HANG = (360, 290)            # ball hangs here while it swallows the card
FLOOR = 860                  # ball centre when resting on the floor
CLICK = 300

# ---------------- easing ----------------
def bez(x1, y1, x2, y2):
    def f(x):
        if x <= 0: return 0.0
        if x >= 1: return 1.0
        lo, hi = 0.0, 1.0
        for _ in range(40):
            t = (lo + hi) / 2
            bx = 3*(1-t)**2*t*x1 + 3*(1-t)*t*t*x2 + t**3
            if bx < x: lo = t
            else: hi = t
        t = (lo + hi) / 2
        return 3*(1-t)**2*t*y1 + 3*(1-t)*t*t*y2 + t**3
    return f

E = {  # anchors from text-to-lottie motion-taste
    'entrance': (.20, .75, .34, .94),
    'settle': (.00, .65, .51, .99),
    'pop': (.94, .75, .34, .94),
    'travel': (1.00, .49, .00, .55),
    'exit': (1.00, .02, .54, .42),
    'kinetic': (.85, .46, .14, .53),
}
EF = {k: bez(*v) for k, v in E.items()}

def cl(x, a=0.0, b=1.0): return max(a, min(b, x))
def seg(t, a, b): return cl((t - a) / (b - a))
def lerp(a, b, u): return a + (b - a) * u

# ---------------- lottie helpers ----------------
def K(v): return {"a": 0, "k": v}

def rnd(v):
    if isinstance(v, (list, tuple)): return [round(x, 2) for x in v]
    return [round(v, 2)]

def anim(keys):
    """keys: list of (frame, value, easeName or None for last/hold). Value list or scalar."""
    out = []
    for i, (t, v, e) in enumerate(keys):
        s = rnd(v)
        k = {"t": t, "s": s}
        if i < len(keys) - 1:
            if e == 'hold':
                k["h"] = 1
            else:
                x1, y1, x2, y2 = E[e] if e else (0, 0, 1, 1)
                n = len(s)
                k["o"] = {"x": [x1]*n, "y": [y1]*n}
                k["i"] = {"x": [x2]*n, "y": [y2]*n}
        out.append(k)
    return {"a": 1, "k": out}

def baked(fn, a, b, step=1):
    """Sample fn(frame) from a..b inclusive; linear between samples."""
    keys, t = [], a
    while t < b:
        keys.append((t, fn(t), None)); t += step
    keys.append((b, fn(b), None))
    # drop consecutive duplicates to keep the file small
    slim = [keys[0]]
    for i in range(1, len(keys) - 1):
        if rnd(keys[i][1]) != rnd(slim[-1][1]) or rnd(keys[i+1][1]) != rnd(keys[i][1]):
            slim.append(keys[i])
    slim.append(keys[-1])
    return anim(slim)

def ks(p=(0, 0), a=(0, 0), s=(100, 100), r=0, o=100):
    def wrap(v, d3=False):
        if isinstance(v, dict): return v
        if isinstance(v, (list, tuple)): return K(list(v) + ([0] if d3 and len(v) == 2 else []))
        return K(v)
    return {"o": wrap(o), "r": wrap(r), "p": wrap(p, True), "a": wrap(a, True), "s": wrap(s, True)}

def tr(p=(0, 0), a=(0, 0), s=(100, 100), r=0, o=100):
    d = {"ty": "tr", "sk": K(0), "sa": K(0)}
    for key, v in (("p", p), ("a", a), ("s", s), ("r", r), ("o", o)):
        d[key] = v if isinstance(v, dict) else K(list(v) if isinstance(v, tuple) else v)
    return d

def col(h, a=1):
    h = h.lstrip('#'); return [int(h[i:i+2], 16)/255 for i in (0, 2, 4)] + [a]

def fill(c, o=100): return {"ty": "fl", "c": c if isinstance(c, dict) else K(col(c)), "o": o if isinstance(o, dict) else K(o), "r": 1}
def stroke(c, w, o=100, lc=2):
    return {"ty": "st", "c": K(col(c)), "o": o if isinstance(o, dict) else K(o), "w": w if isinstance(w, dict) else K(w), "lc": lc, "lj": 2, "ml": 4}
def ellipse(w, h, p=(0, 0)): return {"ty": "el", "p": K(list(p)), "s": K([w, h]), "d": 1}
def rect(w, h, r=0, p=(0, 0)): return {"ty": "rc", "p": K(list(p)), "s": K([w, h]), "r": K(r), "d": 1}
def path(v, i=None, o=None, c=False):
    n = len(v)
    return {"ty": "sh", "ks": K({"c": c, "v": v, "i": i or [[0, 0]]*n, "o": o or [[0, 0]]*n})}
def star(r, pts=5):
    return {"ty": "sr", "sy": 1, "d": 1, "pt": K(pts), "p": K([0, 0]), "r": K(0),
            "ir": K(r*0.45), "is": K(0), "or": K(r), "os": K(0)}
def trim(s, e, o=0): return {"ty": "tm", "s": s if isinstance(s, dict) else K(s), "e": e if isinstance(e, dict) else K(e), "o": K(o), "m": 1}
def rgrad(stops, alphas, center, radius, o=100):
    """stops: [(pos, '#hex')], alphas: [(pos, a)]"""
    k = []
    for p, h in stops: k += [p] + col(h)[:3]
    for p, a in alphas: k += [p, a]
    return {"ty": "gf", "t": 2, "o": o if isinstance(o, dict) else K(o), "r": 1,
            "s": K(list(center)), "e": K([center[0] + radius, center[1]]), "h": K(0), "a": K(0),
            "g": {"p": len(stops), "k": K(k)}}
def lgrad(stops, alphas, s, e, o=100):
    k = []
    for p, h in stops: k += [p] + col(h)[:3]
    for p, a in alphas: k += [p, a]
    return {"ty": "gf", "t": 1, "o": o if isinstance(o, dict) else K(o), "r": 1,
            "s": K(list(s)), "e": K(list(e)), "g": {"p": len(stops), "k": K(k)}}
def group(nm, items, t=None): return {"ty": "gr", "nm": nm, "it": items + [t or tr()]}

layers = []
IND = [0]
def layer(nm, ty, ksd, shapes=None, parent=None, **extra):
    IND[0] += 1
    L = {"ddd": 0, "ind": IND[0], "ty": ty, "nm": nm, "sr": 1, "ks": ksd, "ao": 0,
         "ip": 0, "op": OP, "st": 0, "bm": 0}
    if shapes is not None: L["shapes"] = shapes
    if parent: L["parent"] = parent
    L.update(extra)
    layers.append(L)
    return IND[0]

# ---------------- motion functions ----------------
P0 = (CX - 250, H + 90); P1 = (CX - 140, 140); P2 = HIT     # throw arc (quadratic)
def qb(a, b, c, u): return (1-u)**2*a + 2*(1-u)*u*b + u*u*c
def arc(u): return (qb(P0[0], P1[0], P2[0], u), qb(P0[1], P1[1], P2[1], u))
# arc-length table for the streak trim
_N = 400
_pts = [arc(i/_N) for i in range(_N+1)]
_len = [0.0]
for i in range(1, _N+1): _len.append(_len[-1] + math.dist(_pts[i], _pts[i-1]))
def arcfrac(u): return _len[int(round(cl(u)*_N))] / _len[-1]

T_THROW = (24, 62)
def throw_u(t): u = seg(t, *T_THROW); return 1 - (1-u)**1.7

T_DROP = (132, 168); B1 = (168, 188, 74); B2 = (188, 201, 24); B3 = (201, 208, 6)
WOB = (214, 292)

def ball_pos(t):
    if t < T_THROW[1]:
        x, y = arc(throw_u(t)); return [x, y]
    if t < T_DROP[0]:
        u = EF['settle'](seg(t, T_THROW[1], 86))
        x, y = lerp(HIT[0], HANG[0], u), lerp(HIT[1], HANG[1], u)
        y += 5*math.sin((t-86)/9) * seg(t, 86, 96) * (1 - seg(t, 122, 132))   # hover while swallowing
        return [x, y]
    if t < B1[0]:
        q = seg(t, *T_DROP); return [CX, lerp(HANG[1], FLOOR, q*q)]
    for a, b, h in (B1, B2, B3):
        if t < b:
            q = seg(t, a, b); return [CX, FLOOR - h*(1-(2*q-1)**2)]
    return [CX, FLOOR]

def ball_scale_A(t):
    if t < T_THROW[1]: s = lerp(165, 100, throw_u(t))
    else: s = 100
    if t >= 372: s = lerp(100, 0, EF['exit'](seg(t, 372, 398)))
    return [s, s]

def ball_rot_A(t):
    if t < T_THROW[1]: return [1080*throw_u(t)]
    # spring back from the impact, then a little struggle while the card is pulled in
    u = seg(t, T_THROW[1], 90)
    r = 26*math.exp(-5*u)*math.sin(u*math.pi*3)
    r += 5*math.sin((t-96)*0.9) * seg(t, 96, 100) * (1 - seg(t, 114, 120))
    return [r]

def squash(t):
    sx = sy = 0.0
    for c, amp in ((B1[0], 20), (B2[0], 11), (B3[0], 5)):
        d = abs(t - c)
        if d < 6: k = 1 - d/6; sx += amp*k; sy -= amp*k
    # close-up pop when the lid snaps shut
    k = seg(t, 124, 132)
    if 0 < k < 1: p = math.sin(k*math.pi)*(1-k)*10; sx += p; sy += p
    # the click pop
    k = seg(t, CLICK, CLICK+20)
    if 0 < k < 1: p = math.sin(k*math.pi)*(1-k*0.6)*16; sx += p; sy += p
    return [100+sx, 100+sy]

def wobble(t):
    if not (WOB[0] <= t < WOB[1]): return [0]
    per = (WOB[1]-WOB[0])/3; i = int((t-WOB[0])//per); q = ((t-WOB[0]) % per)/per
    live = seg(q, 0, .78); A = (24, 17, 10)[i]
    return [A*math.sin(live*math.pi*2)*math.sin(live*math.pi)]

def lid_angle(t):
    if t < 82: return [0]
    if t < 118:
        u = seg(t, 82, 100)   # springy open
        return [-42*(1 - math.exp(-6*u)*math.cos(u*math.pi*1.9))] if u < 1 else [-42]
    return [lerp(-42, 0, EF['exit'](seg(t, 118, 126)))]

# card
T_CAP = (86, 117)
def card_state(t):
    r = seg(t, 0, 36)
    rise = EF['entrance'](r)
    y = lerp(CARD_C[1] + 110, CARD_C[1], rise) + 6*math.sin(t/22)*seg(t, 20, 40)
    s = lerp(70, 100, rise) + 4*math.sin(r*math.pi)*(1-r)   # tiny settle overshoot
    rot = 0.0
    k = seg(t, 62, 84)                                      # jolt from the hit
    if 0 < k < 1: rot += -7*math.exp(-4*k)*math.sin(k*math.pi*2.5); s *= 1 - .05*math.sin(k*math.pi)*(1-k)
    u = bez(.55, 0, .25, 1)(seg(t, *T_CAP))
    x = lerp(CARD_C[0], HANG[0], u); y = lerp(y, HANG[1] + 6, u)
    s = lerp(s, 0, u) * (1 + .07*math.sin(math.pi*cl(u*2)))
    rot += -24*u*u
    return x, y, s, rot

def card_scale(t):
    x, y, s_, _ = card_state(t)
    rise = EF['entrance'](seg(t, 0, 36))
    sy = lerp(.42, 1, rise) * (1 - .04*math.sin(t/22)*seg(t, 20, 40))   # starts lying back, stands up, breathes
    u = bez(.55, 0, .25, 1)(seg(t, *T_CAP))
    sx = math.cos(math.radians(75*u))                                  # turns edge-on as it is pulled in
    k_ = seg(t, 62, 84)
    if 0 < k_ < 1: sx *= 1 - .12*math.exp(-3*k_)*math.sin(k_*math.pi*2)   # rocks back from the hit
    return [s_*sx, s_*sy, 100]
def card_skew(t):
    rise = EF['entrance'](seg(t, 0, 36))
    return [lerp(14, 0, rise) + 3*math.sin(t/30)*seg(t, 20, 40)*(1 - seg(t, 60, 70))]

# ---------------- layers (top first) ----------------
YEL, RED, WHITE, INK = '#FFE14D', '#E3350D', '#F6F6F3', '#1B1B1B'

# 1 click stars (pre-baked particles)
stars = []
N_ST = 11
for i in range(N_ST):
    ang = math.radians(-168 + i*(156/(N_ST-1)) + (7 if i % 2 else -4))
    dist = 190 + (i*53 % 110)
    sz = 22 + (i*7 % 14)
    d0 = CLICK + (i % 3)*3
    dur = 54 + (i*11 % 18)
    ox, oy = CX, FLOOR - 10
    def sp(t, ang=ang, dist=dist, d0=d0, dur=dur):
        u = seg(t, d0, d0+dur); e = EF['settle'](u)
        return [ox + math.cos(ang)*dist*e, oy + math.sin(ang)*dist*e + 120*u*u]
    pos = baked(sp, d0, d0+dur, 2)
    sc = anim([(d0, [0, 0], 'pop'), (d0+10, [115, 115], 'settle'), (d0+dur, [55, 55], None)])
    rot = anim([(d0, 0, 'settle'), (d0+dur, 200 if i % 2 else -160, None)])
    op = anim([(d0, 0, None), (d0+2, 100, 'hold'), (d0+dur-22, 100, 'exit'), (d0+dur, 0, None)])
    stars.append(group(f"star {i}", [star(sz), fill(YEL if i % 3 else WHITE)], tr(p=pos, s=sc, r=rot, o=op)))
layer("click stars", 4, ks(), stars)

# 2 click shockwave rings
rings = []
for j, (d, w, smax, c) in enumerate(((0, 12, 330, YEL), (7, 5, 420, WHITE))):
    a = CLICK + d
    rings.append(group(f"ring {j}", [ellipse(100, 100), stroke(c, anim([(a, w, 'settle'), (a+34, 1, None)]))],
                       tr(p=(CX, FLOOR), s=anim([(a, [20, 20], 'entrance'), (a+34, [smax, smax], None)]),
                          o=anim([(a, 0, None), (a+1, 100, 'exit'), (a+34, 0, None)]))))
layer("click rings", 4, ks(), rings)

# 3 hit flash + sparks
hit_items = [group("hit ring", [ellipse(100, 100), stroke(WHITE, anim([(62, 14, 'settle'), (82, 2, None)]))],
                   tr(p=HIT, s=anim([(62, [40, 40], 'entrance'), (82, [210, 210], None)]),
                      o=anim([(61, 0, None), (62, 100, 'exit'), (82, 0, None)])))]
for i in range(8):
    a = math.radians(i*45 + 22)
    v = [[HIT[0] + math.cos(a)*70, HIT[1] + math.sin(a)*70], [HIT[0] + math.cos(a)*150, HIT[1] + math.sin(a)*150]]
    hit_items.append(group(f"spark {i}", [path(v), trim(anim([(64, 0, 'settle'), (80, 100, None)]), anim([(61, 0, 'entrance'), (70, 100, None)])),
                                         stroke(YEL if i % 2 else WHITE, 7)]))
layer("hit sparks", 4, ks(), hit_items)

# ball rig: A = travel/spin/size, B = rock on its base + squash
A = layer("ball move", 3, ks(p=baked(lambda t: ball_pos(t) + [0], 0, OP-1, 1), s=baked(lambda t: ball_scale_A(t) + [100], 0, OP-1, 2)))
Bn = layer("ball rock", 3, ks(p=(0, R), a=(0, R), r=baked(wobble, WOB[0]-1, WOB[1]+1, 1),
                              s=baked(lambda t: squash(t) + [100], 0, OP-1, 1)), parent=A)
k = 0.5523*R
top_half = path([[-R, 0], [0, -R], [R, 0]], i=[[0, 0], [-k, 0], [0, -k]], o=[[0, -k], [k, 0], [0, 0]], c=True)
bot_half = path([[R, 0], [0, R], [-R, 0]], i=[[0, 0], [k, 0], [0, k]], o=[[0, k], [-k, 0], [0, 0]], c=True)

# 2.5D: the ball is a sphere whose seam is a great circle tipped toward us by theta.
# Seen from slightly above, the seam is a curve that bulges down; as theta changes the curve rolls.
def theta(t):
    if t < T_THROW[1]: th = 10 + 34*math.sin((t - 24)*0.42)
    elif t < 86: th = lerp(10 + 34*math.sin((T_THROW[1]-24)*0.42), 28, EF['settle'](seg(t, T_THROW[1], 86)))
    elif t < T_DROP[0]: th = 28
    elif t < B1[0]: th = lerp(28, 16, seg(t, *T_DROP))
    else:
        th = 16
        for at, amp in ((B1[0], 9), (B2[0], 5), (B3[0], 2)):
            u = seg(t, at, at + 12)
            if 0 < u < 1: th += amp*math.sin(u*math.pi)
        if WOB[0] <= t < WOB[1]: th += 0.25*wobble(t)[0]
        u = seg(t, CLICK, CLICK + 22)
        if 0 < u < 1: th -= 10*math.sin(u*math.pi)*(1 - u*.4)
    return max(-60, min(60, th))
def S(t): return math.sin(math.radians(theta(t)))
def shape_at(t, kind):
    s_ = S(t); ks_ = k*s_
    if kind == 'cap':
        v = [[-R, 0], [0, -R], [R, 0], [0, R*s_]]; ii = [[0, ks_], [-k, 0], [0, -k], [k, 0]]; oo = [[0, -k], [k, 0], [0, ks_], [-k, 0]]; c = True
    elif kind == 'body':
        v = [[R, 0], [0, R], [-R, 0], [0, R*s_]]; ii = [[0, ks_], [k, 0], [0, k], [-k, 0]]; oo = [[0, k], [-k, 0], [0, ks_], [k, 0]]; c = True
    elif kind == 'seam':
        v = [[R, 0], [0, R*s_], [-R, 0]]; ii = [[0, 0], [k, 0], [0, ks_]]; oo = [[0, ks_], [-k, 0], [0, 0]]; c = False
    else:  # mouth: full seam ellipse
        h = max(abs(R*s_), 10); kh = 0.5523*h
        v = [[R, 0], [0, h], [-R, 0], [0, -h]]; ii = [[0, -kh], [k, 0], [0, kh], [-k, 0]]; oo = [[0, kh], [-k, 0], [0, -kh], [k, 0]]; c = True
    rr = lambda L: [[round(x, 2), round(y, 2)] for x, y in L]
    return {"c": c, "v": rr(v), "i": rr(ii), "o": rr(oo)}
def baked_shape(kind, a=0, b=OP-1, step=2):
    keys = []
    for t in list(range(a, b, step)) + [b]:
        sh = shape_at(t, kind)
        if keys and keys[-1]["s"][0] == sh and t != b: continue
        keys.append({"t": t, "s": [sh], "o": {"x": [0], "y": [0]}, "i": {"x": [1], "y": [1]}})
    keys[-1].pop("o", None); keys[-1].pop("i", None)
    return {"ty": "sh", "ks": {"a": 1, "k": keys}}

# button colour: white, red pulse on each wobble, yellow flash on the click
btn_keys = [(0, col(WHITE), 'hold')]
per = (WOB[1]-WOB[0])/3
for i in range(3):
    a = WOB[0] + i*per
    btn_keys += [(round(a), col(WHITE), 'kinetic'), (round(a+per*.35), col('#FF5A4A'), 'settle'), (round(a+per*.8), col(WHITE), 'hold')]
btn_keys += [(CLICK, col(WHITE), 'pop'), (CLICK+3, col(YEL), 'settle'), (CLICK+40, col(WHITE), None)]

LINE = '#1A1C22'
# lighting lives on the rock null, so it stays put while the ball spins underneath
layer("ball spec", 4, ks(o=anim([(80, 100, 'exit'), (88, 15, 'hold'), (118, 15, 'entrance'), (127, 100, None)])), [
    group("spec", [ellipse(38, 20), rgrad([(0, '#FFFFFF'), (1, '#FFFFFF')], [(0, .95), (.5, .45), (1, 0)], (0, 0), 19)], tr(p=(-R*.4, -R*.55), r=-34)),
    group("spec dot", [ellipse(8, 8), fill('#FFFFFF', 90)], tr(p=(-R*.62, -R*.34))),
    group("rim light", [path([[R*.2, R*.9], [R*.86, R*.38]], i=[[0, 0], [-14, 16]], o=[[18, -6], [0, 0]]), stroke('#BFD3FF', 5, 55)]),
], parent=Bn)
layer("ball shading", 4, ks(), [group("shade", [ellipse(2*R, 2*R), rgrad([(0, '#000000'), (1, '#000000')], [(0, 0), (.5, .04), (.8, .22), (1, .55)], (-R*.38, -R*.48), R*1.75)])], parent=Bn)
Cn = layer("ball spin", 3, ks(r=baked(ball_rot_A, 0, 132, 1)), parent=Bn)
btn = [
    group("button ring", [ellipse(40, 40), fill(LINE)]),
    group("button rim", [ellipse(31, 31), rgrad([(0, '#FFFFFF'), (1, '#9AA0AA')], [(0, 1), (1, 1)], (-5, -6), 20)]),
    group("button", [ellipse(20, 20), fill(anim(btn_keys))]),
    group("button glint", [ellipse(7, 5, (-3, -4)), fill('#FFFFFF', 85)]),
]
layer("ball button", 4, ks(p=baked(lambda t: [0, R*S(t), 0], 0, OP-1, 1),
                           s=baked(lambda t: [100, 100*math.cos(math.radians(theta(t))), 100], 0, OP-1, 1)), btn, parent=Cn)
layer("ball seam", 4, ks(), [group("seam", [baked_shape('seam'), stroke(LINE, 10, 100, 1)])], parent=Cn)
glow_op = anim([(82, 0, 'entrance'), (94, 100, 'hold'), (116, 100, 'exit'), (126, 0, None)])
layer("ball mouth", 4, ks(o=glow_op), [group("mouth", [baked_shape('mouth', 80, 128), rgrad([(0, '#FFFFFF'), (.5, '#FF6A4D'), (1, '#8E1A05')], [(0, 1), (1, 1)], (0, 0), R)])], parent=Cn)
layer("ball body", 4, ks(), [group("body", [baked_shape('body'), fill(WHITE), stroke(LINE, 4)])], parent=Cn)

# lid: the top hemisphere swings up and back about a hinge at the BACK of the seam.
# Modelled in 3D (hinge axis along x through the back point), tipped toward us by theta, projected flat.
def phi(t): return -lid_angle(t)[0] / 42 * 82          # opening angle in degrees
OPEN_A, OPEN_B = 80, 128
def lid3d(t):
    ph, th = math.radians(phi(t)), math.radians(theta(t))
    def P(x, y, z):
        y2 = y*math.cos(ph) - (z + R)*math.sin(ph); z2 = y*math.sin(ph) + (z + R)*math.cos(ph) - R
        return (x, y2*math.cos(th) + z2*math.sin(th))
    return P, ph, th
def hull(pts):
    pts = sorted(set(pts)); lo, up = [], []
    cr = lambda o, a, b: (a[0]-o[0])*(b[1]-o[1]) - (a[1]-o[1])*(b[0]-o[0])
    for p_ in pts:
        while len(lo) >= 2 and cr(lo[-2], lo[-1], p_) <= 0: lo.pop()
        lo.append(p_)
    for p_ in reversed(pts):
        while len(up) >= 2 and cr(up[-2], up[-1], p_) <= 0: up.pop()
        up.append(p_)
    return lo[:-1] + up[:-1]
NV = 44
def ray_resample(poly, n=NV):
    cx_ = sum(p_[0] for p_ in poly)/len(poly); cy_ = sum(p_[1] for p_ in poly)/len(poly)
    out = []
    for j in range(n):
        a = -math.pi/2 + 2*math.pi*j/n; dx, dy = math.cos(a), math.sin(a); best = 0
        for q in range(len(poly)):
            (x1, y1), (x2, y2) = poly[q], poly[(q+1) % len(poly)]
            ex, ey = x2-x1, y2-y1; den = dx*ey - dy*ex
            if abs(den) < 1e-9: continue
            tt = ((x1-cx_)*ey - (y1-cy_)*ex)/den; uu = ((x1-cx_)*dy - (y1-cy_)*dx)/den
            if tt > 0 and -1e-6 <= uu <= 1+1e-6: best = max(best, tt)
        out.append([round(cx_ + dx*best, 2), round(cy_ + dy*best, 2)])
    return out
def cap_poly(t):
    P, _, _ = lid3d(t); pts = []
    for iu in range(0, 13):
        u = math.pi/2*iu/12
        for iv in range(48):
            v = 2*math.pi*iv/48
            x, y = P(R*math.sin(u)*math.cos(v), -R*math.cos(u), R*math.sin(u)*math.sin(v))
            pts.append((round(x, 3), round(y, 3)))
    return ray_resample(hull(pts))
def rim_poly(t):
    P, _, _ = lid3d(t)
    return [[round(c, 2) for c in P(R*math.cos(2*math.pi*j/NV), 0, R*math.sin(2*math.pi*j/NV))] for j in range(NV)]
def poly_shape(fn, a, b):
    keys = []
    for t in range(a, b+1):
        v = fn(t); keys.append({"t": t, "s": [{"c": True, "v": v, "i": [[0, 0]]*len(v), "o": [[0, 0]]*len(v)}],
                                 "o": {"x": [0], "y": [0]}, "i": {"x": [1], "y": [1]}})
    keys[-1].pop("o"); keys[-1].pop("i")
    return {"ty": "sh", "ks": {"a": 1, "k": keys}}
is_open = lambda t: phi(t) > 0.5
def swap_keys(show_when_open):
    keys, prev = [], None
    for t in range(0, OP):
        v = 100 if is_open(t) == show_when_open else 0
        if v != prev: keys.append((t, v, 'hold')); prev = v
    keys.append((OP, prev, None))
    return anim(keys) if len(keys) > 2 else K(keys[0][1])
def rim_op(t):
    if not is_open(t): return [0]
    _, ph, th = lid3d(t)
    return [100*cl(math.sin(ph - th)*4)]                 # we see inside the lid once it tips past our eye line
layer("ball lid open", 4, ks(o=swap_keys(True)), [
    group("lid inside", [poly_shape(rim_poly, OPEN_A, OPEN_B), rgrad([(0, '#FF8A6A'), (.5, '#D8361A'), (1, '#6A1204')], [(0, 1), (1, 1)], (0, -R*.2), R*1.3), stroke(LINE, 4)],
          tr(o=baked(rim_op, OPEN_A, OPEN_B, 1))),
    group("lid shell", [poly_shape(cap_poly, OPEN_A, OPEN_B), rgrad([(0, '#FF7A57'), (.55, '#E3350D'), (1, '#7E1503')], [(0, 1), (1, 1)], (-R*.35, -R*1.2), R*1.6), stroke(LINE, 4)]),
], parent=Cn)
layer("ball lid", 4, ks(o=swap_keys(False)), [group("cap", [baked_shape('cap'), fill(RED), stroke(LINE, 4)])], parent=Cn)

# motion-blur ghosts behind the thrown ball
for gi, (lag, op_) in enumerate(((2, 40), (4, 24), (7, 12))):
    def gpos(t, lag=lag): return ball_pos(max(T_THROW[0], t - lag)) + [0]
    def grot(t, lag=lag): return ball_rot_A(max(T_THROW[0], t - lag))
    def gsc(t, lag=lag): return ball_scale_A(max(T_THROW[0], t - lag)) + [100]
    layer(f"ball ghost {gi}", 4, ks(p=baked(gpos, 24, 64, 1), r=baked(grot, 24, 64, 1), s=baked(gsc, 24, 64, 1),
                                   o=anim([(24, 0, None), (27, op_, 'hold'), (58, op_, 'exit'), (63, 0, None)])),
          [group("top", [top_half, fill(RED)]), group("bottom", [bot_half, fill(WHITE)])])

# capture beam (ball mouth to card), path baked
def beam_path(t):
    x, y, s, _ = card_state(t)
    half = CARD_W/2 * s/100 * 1.05
    return {"c": True, "v": [[HANG[0], HANG[1]+4], [x+half, y], [x-half, y]],
            "i": [[0, 0]]*3, "o": [[0, 0]]*3}
beam_keys = []
for t in range(86, 122, 2):
    beam_keys.append({"t": t, "s": [beam_path(t)], "o": {"x": [0], "y": [0]}, "i": {"x": [1], "y": [1]}})
beam_keys.append({"t": 122, "s": [beam_path(122)]})
beam = {"ty": "sh", "ks": {"a": 1, "k": beam_keys}}
layer("capture beam", 4, ks(o=anim([(86, 0, 'entrance'), (96, 70, 'hold'), (110, 70, 'exit'), (121, 0, None)])),
      [group("beam", [beam, lgrad([(0, '#FFFFFF'), (1, '#FF3B2F')], [(0, 1), (1, 0.15)], (HANG[0], HANG[1]), (CX, CARD_C[1]))])])

# energy motes pulled from the card into the ball
motes = []
for i in range(12):
    a = math.radians(i*30 + 11)
    r0 = 150 + (i*37 % 80)
    d0 = 90 + (i*5 % 18)
    sx0, sy0 = CARD_C[0] + math.cos(a)*r0*0.8, CARD_C[1] + math.sin(a)*r0
    def mp(t, sx0=sx0, sy0=sy0, d0=d0):
        u = EF['travel'](seg(t, d0, d0+16)); return [lerp(sx0, HANG[0], u), lerp(sy0, HANG[1], u)]
    motes.append(group(f"mote {i}", [ellipse(12, 12), fill(WHITE if i % 2 else '#FFB3A8')],
        tr(p=baked(mp, d0, d0+16, 2), s=anim([(d0, [40, 40], 'entrance'), (d0+6, [120, 120], 'exit'), (d0+16, [20, 20], None)]),
           o=anim([(d0-1, 0, None), (d0, 100, 'hold'), (d0+12, 100, 'exit'), (d0+16, 0, None)]))))
layer("capture motes", 4, ks(), motes)

# red capture glow behind the ball
layer("capture glow", 4, ks(p=HANG, o=anim([(80, 0, 'entrance'), (96, 85, 'settle'), (128, 0, None)]),
                            s=anim([(80, [40, 40], 'settle'), (128, [140, 140], None)])),
      [group("glow", [ellipse(320, 320), rgrad([(0, '#FF6A4D'), (1, '#FF3B2F')], [(0, .8), (.45, .3), (1, 0)], (0, 0), 160)])])

# throw streak (comet tail along the arc)
def trim_e(t): return [100*arcfrac(throw_u(t))]
def trim_s(t): return [max(0, 100*arcfrac(throw_u(t)) - 26*(1 - seg(t, 50, 62)))]
arc_cubic = path([list(P0), list(P2)], i=[[0, 0], [2/3*(P1[0]-P2[0]), 2/3*(P1[1]-P2[1])]],
                 o=[[2/3*(P1[0]-P0[0]), 2/3*(P1[1]-P0[1])], [0, 0]])
streak_op = anim([(24, 0, None), (28, 100, 'hold'), (58, 100, 'exit'), (64, 0, None)])
layer("throw streak", 4, ks(o=streak_op), [
    group("wide", [arc_cubic, trim(baked(trim_s, 24, 64, 2), baked(trim_e, 24, 64, 2)), stroke('#FF6A4D', 40, 28)]),
    group("core", [arc_cubic, trim(baked(trim_s, 24, 64, 2), baked(trim_e, 24, 64, 2)), stroke('#FFFFFF', 12, 55)]),
])

# card (image asset id "card") + red tint
cardL = layer("card", 2, ks(p=baked(lambda t: list(card_state(t)[:2]) + [0], 0, 122, 2), a=(CARD_W/2, CARD_H/2),
                            s=baked(card_scale, 0, 122, 1), r=baked(lambda t: [card_state(t)[3]], 0, 122, 2),
                            o=anim([(0, 0, 'entrance'), (14, 100, 'hold'), (116, 100, None), (121, 0, None)])),
              refId="card")
tint = [group("tint", [rect(CARD_W, CARD_H, 16, (CARD_W/2, CARD_H/2)),
                       rgrad([(0, '#FFFFFF'), (1, '#FF2E1F')], [(0, 1), (1, 1)], (CARD_W/2, CARD_H*0.55), 260)])]
layer("card tint", 4, ks(o=anim([(66, 0, 'entrance'), (98, 92, None)])), tint, parent=cardL)
# move tint above the card in z-order (lottie draws earlier array items on top)
layers[-1], layers[-2] = layers[-2], layers[-1]

L = next(L for L in layers if L["nm"] == "card"); L["ks"]["sk"] = baked(card_skew, 0, 70, 2); L["ks"]["sa"] = K(0)
# card edge (thickness), drawn just below the card face
edge = layer("card edge", 4, ks(), [group("edge", [rect(CARD_W, CARD_H, 16, (CARD_W/2 + 5, CARD_H/2 + 8)),
                                     lgrad([(0, '#C9A227'), (1, '#6B4E0A')], [(0, 1), (1, 1)], (0, 0), (CARD_W, CARD_H))])], parent=cardL)
el = layers.pop(); layers.insert(next(i for i, L in enumerate(layers) if L["nm"] == "card") + 1, el)

# shine sweep across the card face, clipped to the card with an alpha matte
matte = layer("card shine matte", 4, ks(), [group("m", [rect(CARD_W, CARD_H, 16, (CARD_W/2, CARD_H/2)), fill('#FFFFFF')])], parent=cardL, td=1)
def shine_x(t): return [lerp(-260, CARD_W + 260, EF['travel'](seg(t, 30, 62))), CARD_H/2]
band = path([[-70, -420], [10, -420], [70, 420], [-10, 420]], c=True)
layer("card shine", 4, ks(p=baked(shine_x, 28, 64, 2), o=anim([(28, 0, None), (30, 100, 'hold'), (62, 100, None), (64, 0, None)])),
      [group("shine", [band, lgrad([(0, '#FFFFFF'), (1, '#FFFFFF')], [(0, 0), (.5, .75), (1, 0)], (-50, 0), (50, 0))], tr(r=-18))],
      parent=cardL, tt=1)
# put matte + shine just above the card tint (array order = draw order, first on top)
ml, sl = layers.pop(), layers.pop()
ci = next(i for i, L in enumerate(layers) if L["nm"] == "card tint")
layers[ci:ci] = [ml, sl]

# soft contact shadow under the floating card
def cs_state(t):
    x, y, s_, _ = card_state(t); return x, y, s_
layer("card shadow", 4, ks(p=baked(lambda t: [cs_state(t)[0], cs_state(t)[1] + CARD_H*cs_state(t)[2]/200 + 40 + 4*math.sin(t/22)*seg(t, 20, 40)], 0, 122, 2),
                           s=baked(lambda t: [cs_state(t)[2]*(1-.06*math.sin(t/22)*seg(t, 20, 40))]*2, 0, 122, 2),
                           o=anim([(0, 0, 'entrance'), (20, 70, 'hold'), (86, 70, 'exit'), (110, 0, None)])),
      [group("shadow", [ellipse(300, 46), rgrad([(0, '#000000'), (1, '#000000')], [(0, .55), (1, 0)], (0, 0), 150)])])

# card halo
layer("card halo", 4, ks(p=CARD_C, o=anim([(0, 0, 'settle'), (30, 70, 'hold'), (84, 70, 'exit'), (108, 0, None)]),
                         s=anim([(0, [60, 60], 'settle'), (36, [100, 100], None)])),
      [group("halo", [ellipse(620, 620), rgrad([(0, '#BFD7FF'), (1, '#6E8BFF')], [(0, .55), (.5, .18), (1, 0)], (0, 0), 310)])])

# floor shadow
def sh_scale(t):
    if t < T_DROP[0]: return [0, 0, 100]
    h = cl((FLOOR - ball_pos(t)[1]) / (FLOOR - HANG[1]))
    s = lerp(100, 35, h) * (ball_scale_A(t)[0]/100)
    return [s, s, 100]
layer("floor shadow", 4, ks(p=(CX, FLOOR + R + 4), s=baked(sh_scale, T_DROP[0], OP-1, 2),
                            o=anim([(T_DROP[0], 0, 'settle'), (T_DROP[1], 80, 'hold'), (374, 80, 'exit'), (396, 0, None)])),
      [group("shadow", [ellipse(130, 24), rgrad([(0, '#000000'), (1, '#000000')], [(0, .6), (1, 0)], (0, 0), 65)])])

# click light rays behind the ball
rays = []
for i in range(14):
    a = math.radians(i * 360/14)
    w = math.radians(5)
    rays.append([[0, 0], [math.cos(a-w)*340, math.sin(a-w)*340], [math.cos(a+w)*340, math.sin(a+w)*340]])
ray_items = [path(v, c=True) for v in rays]
layer("click rays", 4, ks(p=(CX, FLOOR), r=anim([(CLICK, 0, 'settle'), (OP, 40, None)]),
                          s=anim([(CLICK, [30, 30], 'pop'), (CLICK+22, [100, 100], None)]),
                          o=anim([(CLICK, 0, 'entrance'), (CLICK+10, 60, 'hold'), (360, 60, 'exit'), (392, 0, None)])),
      [group("rays", ray_items + [rgrad([(0, '#FFF6B8'), (1, '#FFE14D')], [(0, .9), (.6, .25), (1, 0)], (0, 0), 340)])])

def shake(t, at, amp, dur=16, f=1.9):
    u = (t - at)/dur
    if u < 0 or u > 1: return 0.0, 0.0
    d = amp*(1-u)**2
    return d*math.sin(u*math.pi*2*f*2.2), d*math.cos(u*math.pi*2*f*1.6)*.6
def cam_p(t):
    x, y = CX, FLOOR
    for at, amp in ((62, 12), (168, 9), (CLICK, 16)):
        dx, dy = shake(t, at, amp); x += dx; y += dy
    return [x, y, 0]
def cam_s(t):
    s_ = 100 + 3*EF['settle'](seg(t, 0, 60)) - 3*EF['travel'](seg(t, 100, 150))      # gentle push on the card
    s_ += 13*EF['travel'](seg(t, WOB[0]-6, WOB[1]+4))                                 # creep in on the wobbles
    k = seg(t, CLICK, CLICK+8)
    s_ += 7*math.sin(k*math.pi/2) - 7*EF['settle'](seg(t, CLICK+8, CLICK+40))         # punch on the click
    s_ -= 13*EF['settle'](seg(t, CLICK+8, 372))                                       # ease back out
    return [s_, s_, 100]
cam = layer("camera", 3, ks(p=baked(cam_p, 0, OP-1, 1), a=(CX, FLOOR), s=baked(cam_s, 0, OP-1, 1)))
for L in layers:
    if L["ind"] != cam and "parent" not in L:
        L["parent"] = cam

card_img = sys.argv[1] if len(sys.argv) > 1 and sys.argv[1] != '-' else None
# Without a picture, a 1x1 clear PNG stands in: the app swaps the real card in (LottieProperty.IMAGE on layer "card").
CLEAR_PNG = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII="
p = "data:image/webp;base64," + base64.b64encode(open(card_img, 'rb').read()).decode() if card_img else "data:image/png;base64," + CLEAR_PNG
doc = {"v": "5.12.0", "fr": FR, "ip": 0, "op": OP, "w": W, "h": H, "nm": "PokeBinder catch", "ddd": 0,
       "assets": [{"id": "card", "w": CARD_W, "h": CARD_H, "u": "", "p": p, "e": 1}],
       "layers": layers,
       "markers": [{"tm": 0, "cm": "throw", "dr": 0}, {"tm": 132, "cm": "drop", "dr": 0},
                   {"tm": WOB[0], "cm": "wobbles", "dr": WOB[1]-WOB[0]}, {"tm": CLICK, "cm": "click", "dr": 0},
                   {"tm": 372, "cm": "exit", "dr": 0}]}
json.dump(doc, open(sys.argv[2] if len(sys.argv) > 2 else 'catch.json', 'w'), separators=(',', ':'))
print("layers", len(layers), "bytes", len(json.dumps(doc, separators=(',', ':'))))
