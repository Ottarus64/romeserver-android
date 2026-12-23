"""
Romeserver-Intro (Kinofassung des Startbilds) für Blender 5.3 – baut die ganze Szene aus dem Vektorlogo in Logo.kt/Splash.kt.

  python intro.py bild 100 130          Einzelbilder (Prüfung)
  python intro.py film [Breite] [Samples] [von] [bis]   Bildfolge
  python intro.py blend                 nur intro.blend speichern
Ausgabe nach $INTRO_OUT (sonst ./out)
"""
import bpy, math, os, random, re, sys
from mathutils import Vector

HIER = os.path.dirname(os.path.abspath(__file__))
DESIGN = os.path.join(HIER, "../../shared/src/at/romeserver/nativ/design/Splash.kt")
OUT = os.environ.get("INTRO_OUT", os.path.join(HIER, "out"))
FPS, ENDE = 24, 168
S = 0.01                 # SVG-Einheit -> Blender
MITTE = Vector((0, 0, 4.15))   # Mitte des Zeichens über dem Boden

# ---------- Hilfen ----------
def lin(h):
    c = [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    return tuple(x / 12.92 if x <= .04045 else ((x + .055) / 1.055) ** 2.4 for x in c) + (1,)

def klemm(x): return max(0., min(1., x))
def weich(x): x = klemm(x); return x * x * x * (x * (6 * x - 15) + 10)
def aus(x): return 1 - (1 - klemm(x)) ** 4
def teil(f, a, b): return (f - a) / (b - a)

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

def kurve(name, konturen, um, mass, tiefe, fase, mat):
    cu = bpy.data.curves.new(name, "CURVE")
    cu.dimensions, cu.fill_mode, cu.resolution_u = "2D", "BOTH", 24
    cu.extrude, cu.bevel_depth, cu.bevel_resolution, cu.offset = tiefe, fase, 6, -fase
    v = lambda q: Vector(((q[0] - um[0]) * mass, -(q[1] - um[1]) * mass, 0))
    for k in konturen:
        sp = cu.splines.new("BEZIER"); sp.bezier_points.add(len(k) - 1); sp.use_cyclic_u = True
        for n, bp in enumerate(sp.bezier_points):
            bp.handle_left_type = bp.handle_right_type = "FREE"
            bp.co, bp.handle_right, bp.handle_left = v(k[n][0]), v(k[n][1]), v(k[n - 1][2])
    cu.materials.append(mat)
    o = bpy.data.objects.new(name, cu); bpy.context.collection.objects.link(o)
    o.rotation_euler = (math.pi / 2, 0, 0)
    return o

def keys(ziel, prop, werte, index=-1):
    """Bild für Bild gebacken: so ist die Kurve exakt die gerechnete, nichts schwingt über"""
    for f, w in werte:
        setattr(ziel, prop, w) if index < 0 else getattr(ziel, prop).__setitem__(index, w)
        ziel.keyframe_insert(prop, index=index, frame=f)

BILDER = range(0, ENDE + 1)

# ---------- Material ----------
def material(name, **ein):
    m = bpy.data.materials.new(name); m.use_nodes = True
    b = next(n for n in m.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
    for k, w in ein.items(): b.inputs[k.replace("_", " ")].default_value = w
    return m, b, m.node_tree.nodes, m.node_tree.links

def verlauf(N, stufen):
    r = N.new("ShaderNodeValToRGB"); e = r.color_ramp.elements
    while len(e) < len(stufen): e.new(.5)
    for x, (pos, c) in zip(e, stufen): x.position, x.color = pos, c
    return r

def baue():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    sc = bpy.context.scene
    random.seed(7)
    txt = open(DESIGN, encoding="utf-8").read()
    aussen, innen, wort = re.findall(r'"(M[\d][^"]{80,})"', txt)[:3]

    # Ring: gebürstetes, helles Metall
    ring_m, b, N, L = material("Ring", Base_Color=lin("D9DADF"), Metallic=1., Roughness=.24, Coat_Weight=.3, Coat_Roughness=.08)
    tc = N.new("ShaderNodeTexCoord"); xy = N.new("ShaderNodeSeparateXYZ"); L.new(tc.outputs["Generated"], xy.inputs[0])
    r = verlauf(N, [(0, lin("9A9CA5")), (.45, lin("D9DADF")), (1, lin("FFFFFF"))]); L.new(xy.outputs["Y"], r.inputs[0]); L.new(r.outputs[0], b.inputs["Base Color"])
    schrift_m, b, N, L = material("Schrift", Base_Color=lin("E9EAEE"), Metallic=.85, Roughness=.28,
                            Emission_Color=lin("F1F2F5"), Emission_Strength=.5)   # Schrift bleibt auch ohne Spiegelung gut lesbar
    # unter dem Boden unsichtbar: der läuft weich aus und ist flach gesehen durchsichtig, die Buchstaben schimmerten vorher durch
    ge = N.new("ShaderNodeNewGeometry"); xy = N.new("ShaderNodeSeparateXYZ"); gt = N.new("ShaderNodeMath"); gt.operation = "GREATER_THAN"; gt.inputs[1].default_value = 0
    L.new(ge.outputs["Position"], xy.inputs[0]); L.new(xy.outputs["Z"], gt.inputs[0]); L.new(gt.outputs[0], b.inputs["Alpha"])

    # Dreieck: Terrakotta-Verlauf, glüht von innen
    tri_m, b, N, L = material("Dreieck", Roughness=.42, Coat_Weight=.5, Coat_Roughness=.12)
    tc = N.new("ShaderNodeTexCoord"); mp = N.new("ShaderNodeSeparateXYZ"); L.new(tc.outputs["Generated"], mp.inputs[0])
    ma = N.new("ShaderNodeMath"); ma.operation = "MULTIPLY_ADD"; ma.inputs[1].default_value = -.75
    L.new(mp.outputs["Y"], ma.inputs[0])
    m2 = N.new("ShaderNodeMath"); m2.operation = "MULTIPLY_ADD"; m2.inputs[1].default_value = .3; m2.inputs[2].default_value = .72
    L.new(mp.outputs["X"], m2.inputs[0]); L.new(m2.outputs[0], ma.inputs[2])
    r = verlauf(N, [(0, lin("FFB38E")), (.5, lin("EE7A4F")), (1, lin("C4482A"))])
    L.new(ma.outputs[0], r.inputs[0]); L.new(r.outputs[0], b.inputs["Base Color"]); L.new(r.outputs[0], b.inputs["Emission Color"])
    glut = b.inputs["Emission Strength"]

    ring = kurve("Ring", pfad(aussen), (256, 246), S, .16, .13, ring_m); ring.location = MITTE
    tri = kurve("Dreieck", pfad(innen), (256, 246), S, .15, .11, tri_m)   # breitere Fase überschneidet sich in den Ecken

    # Schriftzug: jeder Buchstabe einzeln (Löcher gehören zum umschließenden Umriss)
    ks = pfad(wort); box = lambda k: (min(p[0][0] for p in k), max(p[0][0] for p in k))
    gruppen = []
    for k in sorted(ks, key=lambda k: box(k)[0] - box(k)[1]):
        a, e = box(k)
        g = next((g for g in gruppen if box(g[0])[0] <= a and box(g[0])[1] >= e), None)
        g.append(k) if g else gruppen.append([k])
    gruppen.sort(key=lambda g: box(g[0])[0])
    wm = 6.9 / 5728
    buchst = [kurve(f"Buchstabe {n:02d}", g, (81 + 5728 / 2, 10), wm, .05, .018, schrift_m) for n, g in enumerate(gruppen)]

    # Boden: dunkel und spiegelnd, läuft nach außen unsichtbar in den Hintergrund aus
    bpy.ops.mesh.primitive_plane_add(size=120, location=(0, 0, 0)); boden = bpy.context.object; boden.name = "Boden"
    bm, b, N, L = material("Boden", Base_Color=(.004, .0045, .0055, 1), Roughness=.16)
    tc = N.new("ShaderNodeTexCoord"); no = N.new("ShaderNodeTexNoise"); no.inputs["Scale"].default_value = 1.3; no.inputs["Detail"].default_value = 5
    L.new(tc.outputs["Object"], no.inputs["Vector"])
    mr = N.new("ShaderNodeMapRange"); mr.inputs["To Min"].default_value = .08; mr.inputs["To Max"].default_value = .3
    L.new(no.outputs[0], mr.inputs[0]); L.new(mr.outputs[0], b.inputs["Roughness"])
    le = N.new("ShaderNodeVectorMath"); le.operation = "LENGTH"; L.new(tc.outputs["Object"], le.inputs[0])
    mr = N.new("ShaderNodeMapRange"); mr.interpolation_type = "SMOOTHSTEP"
    for k, w in {"From Min": 2.5, "From Max": 13, "To Min": 1, "To Max": 0}.items(): mr.inputs[k].default_value = w
    L.new(le.outputs["Value"], mr.inputs[0]); L.new(mr.outputs[0], b.inputs["Alpha"])
    boden.data.materials.append(bm)

    # Hintergrund: Grundton der App, dahinter der warme Schein
    w = bpy.data.worlds.new("Welt"); sc.world = w; w.use_nodes = True
    bg = next((n for n in w.node_tree.nodes if n.type == "BACKGROUND"), None)
    bg.inputs[0].default_value = lin("101216"); bg.inputs[1].default_value = 1
    bpy.ops.mesh.primitive_plane_add(size=44, location=(0, 14, 4.4), rotation=(math.pi / 2, 0, 0)); schein = bpy.context.object; schein.name = "Schein"
    sm = bpy.data.materials.new("Schein"); sm.use_nodes = True; N, L = sm.node_tree.nodes, sm.node_tree.links; N.clear()
    tc = N.new("ShaderNodeTexCoord"); le = N.new("ShaderNodeVectorMath"); le.operation = "LENGTH"; L.new(tc.outputs["Object"], le.inputs[0])
    mr = N.new("ShaderNodeMapRange"); mr.inputs["From Max"].default_value = 15; mr.inputs["To Min"].default_value = 1; mr.inputs["To Max"].default_value = 0
    L.new(le.outputs["Value"], mr.inputs[0])
    po = N.new("ShaderNodeMath"); po.operation = "POWER"; po.inputs[1].default_value = 2.6; L.new(mr.outputs[0], po.inputs[0])
    st = N.new("ShaderNodeMath"); st.operation = "MULTIPLY"; L.new(po.outputs[0], st.inputs[0]); schein_k = st.inputs[1]
    em = N.new("ShaderNodeEmission"); em.inputs[0].default_value = lin("EE7A4F"); L.new(st.outputs[0], em.inputs[1])
    tr = N.new("ShaderNodeBsdfTransparent"); ad = N.new("ShaderNodeAddShader"); o = N.new("ShaderNodeOutputMaterial")
    L.new(em.outputs[0], ad.inputs[0]); L.new(tr.outputs[0], ad.inputs[1]); L.new(ad.outputs[0], o.inputs[0])
    schein.data.materials.append(sm)

    # ---------- Licht ----------
    def flaeche(name, ort, ziel, gx, gy, watt, farbe="FFFFFF"):
        l = bpy.data.lights.new(name, "AREA"); l.shape, l.size, l.size_y, l.energy, l.color = "RECTANGLE", gx, gy, watt, lin(farbe)[:3]
        o = bpy.data.objects.new(name, l); bpy.context.collection.objects.link(o)
        o.location = ort; o.rotation_euler = (Vector(ziel) - Vector(ort)).to_track_quat("-Z", "Y").to_euler()
        o.visible_camera = False
        return o
    oben = flaeche("Softbox oben", (0, -7, 15), MITTE, 14, 5, 900, "F4F6FF")
    kante_l = flaeche("Kante links", (-9, 5, 6), MITTE, 1.2, 9, 700, "DCE6FF")
    kante_r = flaeche("Kante rechts", (9, 5, 6), MITTE, 1.2, 9, 520, "FFC9B0")
    front = flaeche("Front", (0, -30, 7), (0, 0, 3), 26, 9, 0, "FFFFFF")
    streif = flaeche("Lichtstreif", (-8, -5, 6), MITTE, .7, 9, 340, "FFFFFF")
    # Lampen sollen sich im Ring spiegeln, aber weder als Flecken im Boden noch als Schleier auf dem Dreieck
    def nur_fuer(lampe, objekte):
        c = bpy.data.collections.new("Nur " + lampe.name)
        for x in objekte: c.objects.link(x)
        lampe.light_linking.receiver_collection = c
    for l in (kante_l, kante_r, streif): nur_fuer(l, [ring, tri, *buchst])
    nur_fuer(front, [ring, *buchst])
    kern = bpy.data.lights.new("Kern", "POINT"); kern.color = lin("FF7A45")[:3]; kern.shadow_soft_size = .5
    ko = bpy.data.objects.new("Kern", kern); bpy.context.collection.objects.link(ko); ko.visible_camera = False

    # ---------- Ablauf ----------
    # Dreieck kommt aus der Tiefe, rastet bei Bild 78 ein und zündet
    ZUEND = 78
    def tri_ort(f):
        t = weich(teil(f, 30, ZUEND)) ; return MITTE + Vector((0, 1.3 * (1 - t), -3.0 * (1 - t)))
    keys(tri, "location", [(f, tri_ort(f)) for f in BILDER])
    keys(tri, "rotation_euler", [(f, (math.pi / 2, 0, -1.0 * (1 - weich(teil(f, 26, ZUEND))))) for f in BILDER])
    def blitz(f):   # vorher leises Glimmen, beim Einrasten Spitze, danach ruhige Glut
        if f < ZUEND: return .12 * weich(teil(f, 24, ZUEND))
        an = weich((f - ZUEND + 1) / 5)   # über fünf Bilder, sonst wirkt es wie ein Flackern
        return .12 + an * (.3 + 1.5 * math.exp(-(f - ZUEND) / 9) + .05 * math.sin((f - ZUEND) / 13))
    keys(glut, "default_value", [(f, blitz(f) * .8 + .11 + .29 * weich((f - ZUEND + 1) / 5)) for f in BILDER])
    keys(kern, "energy", [(f, 420 * blitz(f)) for f in BILDER])
    keys(ko, "location", [(f, tri_ort(f) + Vector((0, .75, -.45))) for f in BILDER])
    keys(schein_k, "default_value", [(f, .10 * weich(teil(f, ZUEND - 4, ZUEND + 26)) + .1 * max(0, blitz(f) - .47)) for f in BILDER])
    keys(streif, "location", [(f, Vector((-9 + 18 * weich(teil(f, 0, 74)), -5, 6))) for f in BILDER])
    keys(streif.data, "energy", [(f, 340 * (1 - weich(teil(f, 60, 90)))) for f in BILDER])
    keys(front.data, "energy", [(f, 1500 * weich(teil(f, 58, 112))) for f in BILDER])

    # Buchstaben steigen nacheinander aus dem spiegelnden Boden
    for n, o in enumerate(buchst):
        a = 86 + n * 1.7
        keys(o, "location", [(f, Vector((0, -.9, .04 - 1.15 * (1 - aus(teil(f, a, a + 30)))))) for f in BILDER])

    # Funken: treiben, beim Zünden ein Stoß nach außen
    fm = bpy.data.materials.new("Funken"); fm.use_nodes = True; N, L = fm.node_tree.nodes, fm.node_tree.links; N.clear()
    em = N.new("ShaderNodeEmission"); em.inputs[0].default_value = lin("FF8A55"); o = N.new("ShaderNodeOutputMaterial"); L.new(em.outputs[0], o.inputs[0])
    keys(em.inputs[1], "default_value", [(f, 1.2 + 9 * max(0, blitz(f) - .3)) for f in BILDER])
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=2, radius=1); ur = bpy.context.object.data; ur.materials.append(fm); bpy.data.objects.remove(bpy.context.object)
    for n in range(130):
        o = bpy.data.objects.new(f"Funke {n:03d}", ur); bpy.context.collection.objects.link(o)
        o.scale = [random.uniform(.008, .026)] * 3
        p = Vector((random.gauss(0, 4.2), random.uniform(-9, 7), random.uniform(.4, 8.5)))
        d = p - MITTE; r = d.normalized() * random.uniform(.6, 2.2) / (1 + d.length * .12)
        dr = Vector((random.uniform(-.3, .3), random.uniform(-.3, .3), random.uniform(.2, .8))); ph = random.uniform(0, 6)
        for f in range(0, ENDE + 1, 3):
            s = aus(teil(f, ZUEND, ZUEND + 55))
            q = p + dr * f / 60 + r * s + Vector((math.sin(f / 23 + ph), 0, math.cos(f / 31 + ph))) * .08
            o.location = (q.x, q.y, max(q.z, .05)); o.keyframe_insert("location", frame=f)

    # Kamera: nah an der Ringkante vorbei, dann in einem Zug zurück in die Totale
    cd = bpy.data.cameras.new("Kamera"); cam = bpy.data.objects.new("Kamera", cd); bpy.context.collection.objects.link(cam); sc.camera = cam
    cd.lens = 50; cd.dof.use_dof = True; cd.dof.aperture_blades = 0
    def kam(f):
        t = weich(teil(f, -14, 112)); u = klemm(teil(f, 100, ENDE))
        ab = math.exp(math.log(3.4) * (1 - t) + math.log(21.5) * t) + .7 * u
        w = math.radians(-58) * (1 - t); h = math.radians(24) * (1 - t) + math.radians(1.2) * t
        ziel = (MITTE + Vector((-.75, -.2, 1.35))).lerp(Vector((0, 0, 3.05)), t)
        ort = ziel + Vector((math.sin(w) * math.cos(h), -math.cos(w) * math.cos(h), math.sin(h))) * ab
        return ort, (ziel - ort).to_track_quat("-Z", "Y"), ab, t
    alt = None
    for f in BILDER:
        ort, q, ab, t = kam(f); e = q.to_euler("XYZ", alt) if alt else q.to_euler(); alt = e
        cam.location, cam.rotation_euler = ort, e
        cd.dof.focus_distance = ab - .15 * (1 - t); cd.dof.aperture_fstop = 1.1 * (1 - t) + .9 * t
        cam.keyframe_insert("location", frame=f); cam.keyframe_insert("rotation_euler", frame=f)
        cd.dof.keyframe_insert("focus_distance", frame=f); cd.dof.keyframe_insert("aperture_fstop", frame=f)

    # ---------- Ausgabe ----------
    sc.frame_start, sc.frame_end, sc.render.fps = 0, ENDE - 1, FPS
    r = sc.render; r.engine = "CYCLES"; r.resolution_x, r.resolution_y, r.resolution_percentage = 1920, 1080, 100
    r.use_motion_blur, r.motion_blur_shutter = True, .5
    r.use_persistent_data = True
    r.compositor_device = "CPU"   # Rechner ohne Grafikkarte stürzen sonst beim Leuchten ab
    c = sc.cycles; c.samples, c.use_adaptive_sampling, c.adaptive_threshold, c.use_denoising = 128, True, .02, True
    c.max_bounces, c.glossy_bounces, c.diffuse_bounces, c.sample_clamp_indirect = 6, 4, 2, 6
    sc.view_settings.view_transform = "Standard"
    keys(sc.view_settings, "exposure", [(f, -9 * (1 - klemm(f / 16)) ** 2 - 11 * klemm(teil(f, 148, 166)) ** 2) for f in BILDER])
    # Leuchten um helle Stellen
    try:
        g = bpy.data.node_groups.new("Nachbearbeitung", "CompositorNodeTree"); sc.compositing_node_group = g
        g.interface.new_socket("Image", in_out="OUTPUT", socket_type="NodeSocketColor")
        a = g.nodes.new("CompositorNodeRLayers"); gl = g.nodes.new("CompositorNodeGlare"); z = g.nodes.new("NodeGroupOutput")
        for k, w in {"Type": "Bloom", "Threshold": .75, "Strength": .45, "Size": .7}.items():
            if k in gl.inputs: gl.inputs[k].default_value = w
        g.links.new(a.outputs["Image"], gl.inputs["Image"]); g.links.new(gl.outputs["Image"], z.inputs[0])
    except Exception as e: print("OHNE LEUCHTEN:", e)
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
