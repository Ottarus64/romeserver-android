"""
Romeserver-Intro für Blender 5.3: das Zeichen als massives Glas im Schwarz, durch das Terrakotta-Licht fließt.
Schlussbild = Startbild der App (gleiche Formen, gleiche Verhältnisse); Formen kommen direkt aus Splash.kt.

  python intro.py bild 20 60 110        Einzelbilder (PROZENT, SAMPLES als Umgebungsvariablen)
  python intro.py film [Breite] [Samples] [von] [bis]
  python intro.py blend                 nur romeserver-intro.blend speichern
Ausgabe nach $INTRO_OUT (sonst ./out)
"""
import bpy, math, os, re, sys
from mathutils import Vector

HIER = os.path.dirname(os.path.abspath(__file__))
DESIGN = os.path.join(HIER, "../../shared/src/at/romeserver/nativ/design/Splash.kt")
OUT = os.environ.get("INTRO_OUT", os.path.join(HIER, "out"))
FPS, ENDE = 24, 168
S = .01                       # SVG-Einheit -> Blender
MX, MY = 256, 256             # Mitte der Ansicht wie im Startbild
BILDER = range(0, ENDE + 1)

def lin(h):
    c = [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    return tuple(x / 12.92 if x <= .04045 else ((x + .055) / 1.055) ** 2.4 for x in c) + (1,)
def klemm(x): return max(0., min(1., x))
def teil(f, a, b): return klemm((f - a) / (b - a))
def weich(x): x = klemm(x); return x * x * x * (x * (6 * x - 15) + 10)
def aus(x): return 1 - (1 - klemm(x)) ** 4
def gleiten(x, p=2.2, q=3.6):
    """rasch anlaufen, sehr lange ausgleiten"""
    x = klemm(x); a = x ** p; return a / (a + (1 - x) ** q) if 0 < x < 1 else x

def pfad(d):
    """SVG-Pfad -> Konturen aus kubischen Bézierstücken [(p0,c1,c2,p1), …]"""
    tk = re.findall(r"[A-Za-z]|-?\d*\.\d+|-?\d+", d)
    i, konturen, k, p, start, ctrl, cmd = 0, [], [], (0, 0), (0, 0), None, ""
    def z():
        nonlocal i
        i += 1
        return float(tk[i - 1])
    def linie(q):
        nonlocal p
        if math.dist(p, q) > 1e-3:
            k.append((p, tuple(p[n] + (q[n] - p[n]) / 3 for n in (0, 1)), tuple(p[n] + (q[n] - p[n]) * 2 / 3 for n in (0, 1)), q))
        p = q
    while i < len(tk):
        if tk[i].isalpha(): cmd = tk[i]; i += 1
        rel = cmd.islower(); b = p if rel else (0, 0); C = cmd.upper()
        pt = lambda: (b[0] + z(), b[1] + z())
        if C == "M": p = start = pt(); k = []; konturen.append(k); ctrl = None; cmd = "l" if rel else "L"
        elif C == "L": linie(pt()); ctrl = None
        elif C == "H": linie((b[0] + z(), p[1])); ctrl = None
        elif C == "V": linie((p[0], b[1] + z())); ctrl = None
        elif C in "CS":
            c1 = pt() if C == "C" else ((2 * p[0] - ctrl[0], 2 * p[1] - ctrl[1]) if ctrl else p)
            c2 = pt(); q = pt(); k.append((p, c1, c2, q)); p, ctrl = q, c2
        elif C == "Q":
            c = pt(); q = pt()
            k.append((p, tuple(p[n] + (c[n] - p[n]) * 2 / 3 for n in (0, 1)), tuple(q[n] + (c[n] - q[n]) * 2 / 3 for n in (0, 1)), q)); p = q; ctrl = None
        elif C == "Z": linie(start); ctrl = None
    return konturen


def punkte(kontur, n=40):
    r = []
    for p0, c1, c2, p1 in kontur:
        for i in range(n):
            t = i / n; u = 1 - t
            r.append(tuple(u ** 3 * p0[k] + 3 * u * u * t * c1[k] + 3 * u * t * t * c2[k] + t ** 3 * p1[k] for k in (0, 1)))
    return r

def strahlen(kontur, mitte, n):
    """Abstand des Umrisses von der Mitte für n Winkel (alle Formen sind von dort aus ganz einsehbar)"""
    pol = sorted((math.atan2(y - mitte[1], x - mitte[0]), math.hypot(x - mitte[0], y - mitte[1])) for x, y in punkte(kontur, 160))
    pol = [(pol[-1][0] - 2 * math.pi, pol[-1][1])] + pol + [(pol[0][0] + 2 * math.pi, pol[0][1])]
    r, j = [], 0
    for i in range(n):
        w = -math.pi + 2 * math.pi * (i + .5) / n
        while pol[j + 1][0] < w: j += 1
        (a, ra), (b, rb) = pol[j], pol[j + 1]; r.append((w, ra + (rb - ra) * (w - a) / max(b - a, 1e-9)))
    return r

def netz(name, v, f, mat):
    me = bpy.data.meshes.new(name); me.from_pydata(v, [], f); me.materials.append(mat); me.shade_smooth(); me.update()
    o = bpy.data.objects.new(name, me); bpy.context.collection.objects.link(o); return o

def ort3(m, w, r, z):   # SVG-Ebene -> aufrecht, Blick aus -Y
    return ((m[0] + r * math.cos(w) - MX) * S, -z, -(m[1] + r * math.sin(w) - MY) * S)

def ring_netz(konturen, dicke, mat, n=900, q=56):
    """Ring mit rundem Querschnitt wie gegossenes Glas: überall stetig gekrümmt, keine Fasen, keine flachen Flächen"""
    m = (256, 300); a, i = (strahlen(k, m, n) for k in konturen); v, f = [], []
    def ruhig(l, b):   # über den Winkel geglättet: nur der Umriss behält die engen Ecken, der Glaskörper bekommt keine Kerben
        g = [math.exp(-(j / b) ** 2 * 2) for j in range(-b, b + 1)]; sg = sum(g)
        return [sum(l[(x + j - b) % n][1] * g[j] for j in range(2 * b + 1)) / sg for x in range(n)]
    glatt = lambda l, b: [(w, r) for (w, _), r in zip(l, ruhig(l, b))]
    a, i = glatt(a, 5), glatt(i, 5)               # Krümmungssprünge des Vektorpfads (unsichtbar im Umriss, im Glas als Zacken zu sehen)
    ag, ig = ruhig(glatt(a, 45), 45), ruhig(glatt(i, 45), 45)
    for (w, ra), (_, ri), sa, si in zip(a, i, ag, ig):
        for k in range(q):
            t = 2 * math.pi * k / q; c, s = math.cos(t), math.sin(t)
            rest = (ra - sa if c > 0 else ri - si) * abs(c) ** 4
            v.append(ort3(m, w, (sa + si) / 2 + (sa - si) / 2 * c + rest, dicke * s))
    for x in range(n):
        for k in range(q):
            f.append((x * q + k, x * q + (k + 1) % q, (x + 1) % n * q + (k + 1) % q, (x + 1) % n * q + k))
    return netz("Ring", v, f, mat)

def stein_netz(kontur, dicke, mat, n=600, q=70):
    m = (256, 290); r = strahlen(kontur, m, n); r = [(w, sum(r[(x + j) % n][1] * (7 - abs(j)) for j in range(-6, 7)) / 49) for x, (w, _) in enumerate(r)]; rm = sum(x[1] for x in r) / n; v, f = [], []
    for seite in (1, -1):
        for k in range(1, q + 1):
            t = math.pi / 2 * k / q
            rho = math.sin(t) ** .92   # innen runder als außen, sonst laufen Grate in die Ecken
            for w, ra in r: v.append(ort3(m, w, rho * (rm * (1 - rho) + ra * rho), seite * dicke * math.cos(t) ** .9 if k < q else 0))
    for h in (0, 1):
        o = h * q * n; v.append(ort3(m, 0, 0, (1, -1)[h] * dicke)); p = len(v) - 1
        for x in range(n):
            y = (x + 1) % n; f.append((p, o + x, o + y) if h else (p, o + y, o + x))
            for k in range(q - 1):
                g = (o + k * n + x, o + k * n + y, o + (k + 1) * n + y, o + (k + 1) * n + x); f.append(g[::-1] if h else g)
    o = netz("Dreieck", v, f, mat)
    import bmesh
    b = bmesh.new(); b.from_mesh(o.data); bmesh.ops.remove_doubles(b, verts=b.verts, dist=1e-5); bmesh.ops.recalc_face_normals(b, faces=b.faces); b.to_mesh(o.data); b.free()
    return o

def keys(ziel, prop, werte):
    """Bild für Bild gebacken: die Kurve ist exakt die gerechnete, nichts schwingt über"""
    for f, w in werte: setattr(ziel, prop, w); ziel.keyframe_insert(prop, frame=f)

class Bau:
    """kleine Hilfe, um Knoten kurz zu schreiben"""
    def __init__(s, baum): s.N, s.L = baum.nodes, baum.links
    def __call__(s, typ, *ein, aus=0, **attr):
        n = s.N.new(typ)
        for k, w in attr.items(): setattr(n, k, w)
        for i, w in enumerate(ein):
            if w is None: continue
            s.L.new(w, n.inputs[i]) if isinstance(w, bpy.types.NodeSocket) else setattr(n.inputs[i], "default_value", w)
        return n.outputs[aus] if len(n.outputs) else None
    def m(s, op, a, b=None, c=None): return s("ShaderNodeMath", a, b, c, operation=op)
    def rampe(s, x, stufen, art="EASE"):
        o = s("ShaderNodeValToRGB", x); r = o.node.color_ramp; r.interpolation = art; e = r.elements
        while len(e) < len(stufen): e.new(.5)
        for z, (p, c) in zip(e, stufen): z.position, z.color = p, c
        return o

def mal(h, k): return tuple(x * k for x in lin(h)[:3]) + (1,)

def glas(name, farbe, ior, licht, end_art):
    """Klares Glas (die Farbsäume kommen aus dem Lichtraum, das rauscht nicht); „licht“ 0…1 füllt es von unten her mit Eigenlicht"""
    m = bpy.data.materials.new(name); m.use_nodes = True; m.node_tree.nodes.clear(); k = Bau(m.node_tree)
    g = k("ShaderNodeBsdfGlass", farbe + (1,), 0., ior)
    co = k("ShaderNodeSeparateXYZ", k("ShaderNodeTexCoord", aus=0))   # Generated: X quer, Z hoch
    x, z = co.node.outputs[0], co.node.outputs[2]
    w = k("ShaderNodeValue"); w.node.label = "Licht"
    # Füllhöhe läuft weich von unten nach oben
    fuell = k("ShaderNodeMapRange", k.m("SUBTRACT", k.m("MULTIPLY", w, 1.4), z), 0., .4, 0., 1., interpolation_type="SMOOTHERSTEP")
    if end_art == "ring": f = k.rampe(z, [(0, mal("BFC1C8", 1)), (.4, mal("E4E5E9", 1)), (1, mal("FFFFFF", 1))], "LINEAR")
    else: f = k.rampe(k.m("ADD", k.m("MULTIPLY", x, .5), k.m("MULTIPLY", k.m("SUBTRACT", 1., z), .5)), [(.12, lin("FFB38E")), (.5, lin("EE7A4F")), (.92, lin("C4482A"))], "LINEAR")
    # Körper: Ränder etwas dunkler, damit die Form auch leuchtend noch rund wirkt
    lw = k("ShaderNodeLayerWeight", .35, aus=1)
    st = k("ShaderNodeMapRange", lw, .35, 1., 1., .62)
    # die Front selbst strahlt kurz heller, so gibt es zwischen Glas und Licht keinen grauen Moment
    st = k.m("ADD", st, k.m("MULTIPLY", k.m("MULTIPLY", fuell, k.m("SUBTRACT", 1., fuell)), 9.))
    e = k("ShaderNodeEmission", f, st)
    voll = k("ShaderNodeAddShader", e, k("ShaderNodeBsdfGlossy", (.05, .05, .05, 1), .18))
    rand = k("ShaderNodeMapRange", lw, .45, .95, 1., .25, interpolation_type="SMOOTHSTEP")   # am Rand bleibt es Glas
    aus_ = k("ShaderNodeMixShader", k.m("MULTIPLY", fuell, rand), g, voll); k("ShaderNodeOutputMaterial", aus_)
    keys(w, "default_value", [(q, licht(q)) for q in BILDER])
    return m

def baue():
    bpy.ops.wm.read_factory_settings(use_empty=True); sc = bpy.context.scene
    aussen, innen, wort = re.findall(r'"(M[\d][^"]{80,})"', open(DESIGN, encoding="utf-8").read())[:3]

    # ---------- Ablauf ----------
    AN = 118                                       # Zeichen steht
    fahrt = lambda f: gleiten(teil(f, -18, AN), 3.3, 3.0)
    ring_m = glas("Ringglas", (1, 1, 1), 1.46, lambda f: weich(teil(f, 74, 116)), "ring")
    stein_m = glas("Dreieckglas", (1, .62, .46), 1.5, lambda f: weich(teil(f, 62, 104)), "stein")
    ring = ring_netz(pfad(aussen), .44, ring_m); stein = stein_netz(pfad(innen)[0], .36, stein_m)
    keys(ring, "rotation_euler", [(f, (0, 0, math.radians(-28) * (1 - fahrt(f)))) for f in BILDER])
    # Dreieck dreht sich gegenläufig und kommt etwas später zur Ruhe
    keys(stein, "rotation_euler", [(f, (0, 0, math.radians(200) * (1 - gleiten(teil(f, -14, AN + 8), 2.2, 3.2)))) for f in BILDER])

    # ---------- Lichtraum: nur im Glas zu sehen, die Kamera selbst sieht Schwarz ----------
    w = bpy.data.worlds.new("Lichtraum"); sc.world = w; w.use_nodes = True; w.node_tree.nodes.clear(); k = Bau(w.node_tree)
    ma = k("ShaderNodeMapping", k("ShaderNodeTexCoord", aus=0)); dreh = ma.node.inputs["Rotation"]
    keys(dreh, "default_value", [(f, (math.radians(18 + 10 * math.sin(f / 40)), math.radians(12), math.radians(-40 + 1.05 * f))) for f in BILDER])
    no = k("ShaderNodeTexNoise", ma, None, 1.1, 0., .4, aus=1)   # ohne Feinheiten, sonst zacken die Bänder
    ver = k("ShaderNodeVectorMath", ma, k("ShaderNodeVectorMath", k("ShaderNodeVectorMath", no, (.5, .5, .5), operation="SUBTRACT"), (.9, .9, .9), operation="MULTIPLY"), operation="ADD")
    xy = k("ShaderNodeSeparateXYZ", ver); x, y, z = xy.node.outputs[:3]
    u = k.m("ADD", k.m("MULTIPLY", x, .5), .5); S0 = (0, 0, 0, 1)
    stufen = [(0, S0), (.10, S0), (.19, mal("7A2A12", .35)), (.235, mal("E8703C", .8)), (.255, mal("FFE2C8", 1.6)), (.27, mal("E2602C", .6)), (.31, S0),
                          (.37, S0), (.41, mal("D9562A", .7)), (.425, S0), (.47, S0), (.53, mal("F08A58", .55)), (.60, mal("8A2A14", .3)), (.635, S0),
                          (.70, S0), (.735, mal("4A60A8", .35)), (.75, mal("F2F5FF", 1.7)), (.758, S0), (.83, S0), (.89, mal("E2602C", .7)), (.905, mal("FFD2B0", 1.2)), (.92, S0), (1, S0)]
    # Farbsäume wie bei optischem Glas: Rot, Grün und Blau sehen die Lichtbänder minimal versetzt
    rgb = [k("ShaderNodeSeparateColor", k.rampe(k.m("ADD", u, d), stufen, "EASE"), aus=n) for n, d in ((0, -.003), (1, 0.), (2, .0035))]
    baender = k("ShaderNodeCombineColor", *rgb)
    maske = k("ShaderNodeMapRange", k("ShaderNodeMath", z, operation="ABSOLUTE"), .2, .95, 1., .08, interpolation_type="SMOOTHSTEP")
    kraft = k("ShaderNodeValue"); keys(kraft, "default_value", [(f, 6.5 * weich(teil(f, 0, 30)) * (1 - .3 * weich(teil(f, 80, 120)))) for f in BILDER])
    raum = k("ShaderNodeBackground", baender, k.m("MULTIPLY", maske, kraft))
    schwarz = k("ShaderNodeBackground", lin("08090B"), 1.)
    k("ShaderNodeOutputWorld", k("ShaderNodeMixShader", k("ShaderNodeLightPath", aus=0), raum, schwarz))
    w.cycles.sampling_method = "NONE"             # alles kommt über Brechung und Spiegelung

    # ---------- Schriftzug: flach und ruhig, Maße wie im Startbild ----------
    ks = pfad(wort); box = lambda q: (min(p[0][0] for p in q), max(p[0][0] for p in q)); gruppen = []
    for q in sorted(ks, key=lambda q: box(q)[0] - box(q)[1]):
        g = next((g for g in gruppen if box(g[0])[0] <= box(q)[0] and box(g[0])[1] >= box(q)[1]), None)
        g.append(q) if g else gruppen.append([q])
    gruppen.sort(key=lambda g: box(g[0])[0])
    sm = bpy.data.materials.new("Schrift"); sm.use_nodes = True; sm.node_tree.nodes.clear(); k = Bau(sm.node_tree)
    k("ShaderNodeOutputMaterial", k("ShaderNodeMixShader", k("ShaderNodeObjectInfo", aus=1), k("ShaderNodeBsdfTransparent"), k("ShaderNodeEmission", lin("F1F2F5"), 1.)))
    breite = 4.92 * 168 / 120; mass = breite / 5728; oben = -(4.92 / 2 + 4.92 * 26 / 120)
    for n, g in enumerate(gruppen):
        cu = bpy.data.curves.new(f"Buchstabe {n:02d}", "CURVE"); cu.dimensions, cu.fill_mode, cu.resolution_u = "2D", "BOTH", 24; cu.materials.append(sm)
        for q in g:
            sp = cu.splines.new("BEZIER"); sp.bezier_points.add(len(q) - 1); sp.use_cyclic_u = True
            v = lambda p: Vector(((p[0] - 81 - 2864) * mass, -(p[1] + 700) * mass, 0))
            for i, bp in enumerate(sp.bezier_points):
                bp.handle_left_type = bp.handle_right_type = "FREE"; bp.co, bp.handle_right, bp.handle_left = v(q[i][0]), v(q[i][1]), v(q[i - 1][2])
        o = bpy.data.objects.new(cu.name, cu); bpy.context.collection.objects.link(o); o.rotation_euler = (math.pi / 2, 0, 0)
        o.visible_glossy = o.visible_transmission = False
        a = 98 + 1.5 * n
        keys(o, "location", [(f, (0, 0, oben - .16 * (1 - aus(teil(f, a, a + 30))))) for f in BILDER])
        keys(o, "color", [(f, (weich(teil(f, a, a + 20)),) * 3 + (1,)) for f in BILDER])

    # ---------- Kamera ----------
    cd = bpy.data.cameras.new("Kamera"); cam = bpy.data.objects.new("Kamera", cd); bpy.context.collection.objects.link(cam); sc.camera = cam
    cd.lens = 70; cd.clip_start = .01; cd.dof.use_dof = True
    alt = None
    for f in BILDER:
        t = fahrt(f); r = teil(f, 90, ENDE)
        ab = math.exp(math.log(3.1) * (1 - t) + math.log(38) * t) + 1.2 * r
        yaw, h = math.radians(-46) * (1 - t), math.radians(16) * (1 - t)
        ziel = Vector((-.3, 0, 1.6)).lerp(Vector((0, 0, -.85)), t)
        ort = ziel + Vector((math.sin(yaw) * math.cos(h), -math.cos(yaw) * math.cos(h), math.sin(h))) * ab
        e = ((ziel - ort).to_track_quat("-Z", "Y")).to_euler("XYZ", alt) if alt else (ziel - ort).to_track_quat("-Z", "Y").to_euler(); alt = e
        cam.location, cam.rotation_euler = ort, e
        cd.dof.focus_distance = ab - .3 * (1 - t); cd.dof.aperture_fstop = 2.2 + 6 * t
        cam.keyframe_insert("location", frame=f); cam.keyframe_insert("rotation_euler", frame=f)
        cd.dof.keyframe_insert("focus_distance", frame=f); cd.dof.keyframe_insert("aperture_fstop", frame=f)

    # ---------- Ausgabe ----------
    sc.frame_start, sc.frame_end, sc.render.fps = 0, ENDE - 1, FPS
    r = sc.render; r.engine = "CYCLES"; r.resolution_x, r.resolution_y, r.resolution_percentage = 1920, 1080, 100
    r.use_motion_blur, r.motion_blur_shutter = True, .5
    r.image_settings.color_depth = "16"           # weiche Verläufe im Dunkeln ohne Stufen
    c = sc.cycles; c.samples, c.use_adaptive_sampling, c.adaptive_threshold, c.use_denoising = 128, True, .025, True
    c.max_bounces, c.transmission_bounces, c.glossy_bounces, c.diffuse_bounces, c.sample_clamp_indirect = 12, 12, 5, 0, 12
    sc.view_settings.view_transform = "Khronos PBR Neutral"   # Logofarben bleiben genau, nur Spitzlichter laufen weich aus
    keys(sc.view_settings, "exposure", [(f, -10 * weich(teil(f, 148, 166)) ** 1.5) for f in BILDER])
    return sc

if __name__ == "__main__":
    a = sys.argv[1:] or ["blend"]; os.makedirs(OUT, exist_ok=True)
    sc = baue(); r = sc.render
    if a[0] == "blend":
        r.filepath = "//bilder/intro_"; bpy.ops.wm.save_as_mainfile(filepath=os.path.join(OUT, "romeserver-intro.blend"), compress=True)
    elif a[0] == "bild":
        r.resolution_percentage = int(os.environ.get("PROZENT", 50)); sc.cycles.samples = int(os.environ.get("SAMPLES", 32))
        for f in map(int, a[1:]):
            sc.frame_set(f); r.filepath = os.path.join(OUT, f"bild_{f:04d}.png"); bpy.ops.render.render(write_still=True)
    else:
        n = list(map(int, a[1:])) + [None] * 4
        if n[0]: r.resolution_x, r.resolution_y = n[0], n[0] * 9 // 16
        if n[1]: sc.cycles.samples = n[1]
        if n[2] is not None: sc.frame_start = n[2]
        if n[3] is not None: sc.frame_end = n[3]
        r.filepath = os.path.join(OUT, "folge", "intro_"); bpy.ops.render.render(animation=True)
