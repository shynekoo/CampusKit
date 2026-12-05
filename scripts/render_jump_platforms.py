# SPDX-License-Identifier: MPL-2.0
"""Bake original 1024px platform masters.

blender -b -t 8 -P scripts/render_jump_platforms.py -- /tmp/jump-platforms
python scripts/render_jump_platforms.py /tmp/jump-platforms
"""
import math
import sys
from pathlib import Path


if "--" not in sys.argv:
    from PIL import Image

    directory = Path(sys.argv[1])
    output = Path(__file__).resolve().parents[1] / "client/android/res/drawable-nodpi"
    for path in sorted(directory.glob("[0-9][0-9].png")):
        index = int(path.stem)
        with Image.open(path) as master:
            # The stationary spring and static platforms retain the full master.
            size = 512 if 3 <= index <= 10 else 1024
            master.resize((size, size), Image.Resampling.LANCZOS).save(
                output / f"jump_pad_{index:02d}.webp", quality=88, method=6
            )
    raise SystemExit

sys.path.insert(0, str(Path(__file__).resolve().parent))
from render_jump_models import (
    bake, blue, box, cream, cylinder, dark, deck, finish, gold, green, material,
    paper, red, rounded_between, rubber, steel, teal,
)
import bpy
from mathutils import Vector

ivory = material("Glazed white ceramic", (.77, .61, .44), .05, .25)
clay = material("Exposed terracotta", (.42, .115, .062), 0, .72)
ice = material("Ice", (.20, .67, .82), .02, .20)
ice_shader = ice.node_tree.nodes["Principled BSDF"]
ice_shader.inputs["Transmission Weight"].default_value = .17
ice_shader.inputs["IOR"].default_value = 1.31
frost = material("Frost", (.48, .82, .89), .05, .43)
violet = material("Phase glass", (.29, .18, .63), .23, .24)
lilac = material("Phase ceramic", (.61, .48, .91), .18, .29)


def sphere(at, radii, mat):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=24, ring_count=12, location=at)
    obj = bpy.context.object
    obj.scale = radii
    return finish(obj, mat, smooth=True)


def ring(radius, tube, z, mat):
    bpy.ops.mesh.primitive_torus_add(major_segments=64, minor_segments=12,
                                    major_radius=radius, minor_radius=tube, location=(0, 0, z))
    finish(bpy.context.object, mat, smooth=True)


def books():
    for x, y, z, width, depth, height, cloth in (
        (-.04, -.02, -.69, 1.79, 1.75, .25, red),
        (.11, -.11, -.43, 1.63, 1.69, .15, cream),
        (0, 0, -.21, 1.93, 1.92, .27, blue),
    ):
        box((x+.047, y, z), (width-.14, depth-.13, height), paper, .035)
        box((x, y, z-height/2-.028), (width, depth, .055), cloth)
        if cloth != blue:
            box((x, y, z+height/2+.027), (width, depth, .054), cloth)
        box((x-width/2+.042, y, z), (.15, depth, height+.11), cloth, .063)
        for page in (-.27, -.10, .08, .26):
            box((x+.061, y-(depth-.13)/2-.004, z+height*page),
                (width-.23, .014, .009), cream, .004)
    deck(0, -.084, .12, blue)
    for x in (-.77, .77):
        box((x, 0, .001), (.031, 1.48, .008), gold, .005)
    ribbon = box((.35, -.912, -.37), (.14, .046, .34), red, .022)
    ribbon.rotation_euler.x = -.23


def case():
    deck(0, -.19, .12, teal)
    box((0, 0, -.28), (1.87, 1.87, .14), dark, .063)
    box((0, -.03, -.55), (1.90, 1.80, .49), teal, .075)
    # The two ribs and their cap enclose the handle recess on the viewing side.
    box((0, -.945, -.54), (.98, .078, .31), dark, .09)
    for x in (-.72, .72):
        for y in (-.88, .88):
            box((x, y, -.74), (.38, .23, .22), rubber, .067)
        box((x, -.98, -.28), (.24, .13, .28), rubber, .035)
        box((x, -1.05, -.24), (.149, .052, .16), gold, .026)
        box((x, -.75, .002), (.21, .13, .008), steel, .004)
    for x in (-.32, .32):
        rounded_between((x, -.98, -.48), (x, -1.11, -.62), .10, .10, steel)
    box((0, -1.11, -.63), (.72, .112, .109), rubber, .05)


def spring_base():
    deck(-1.00, -1.20, .21, rubber)
    cylinder((-.11, -.11, -.961), .58, .079, steel)
    for x, y in ((-.72,.61), (.64,-.70), (.67,.67)):
        cylinder((x, y, -.85), .135, .30, dark)


def spring(compression):
    top = -compression
    cylinder((-.11, -.11, top-.139), .54, .058, steel)
    for x, y in ((-.72,.61), (.64,-.70), (.67,.67)):
        cylinder((x, y, (top-.86)/2), .079, top+.73, steel)
    points = []
    for i in range(161):
        t = i/160
        angle = 8*math.pi*t
        points.append((-.11+.48*math.cos(angle), -.11+.48*math.sin(angle), -.91+(top+.75)*t))
    curve = bpy.data.curves.new("Four-turn compression spring", "CURVE")
    curve.dimensions, curve.bevel_depth, curve.bevel_resolution = "3D", .065, 4
    helix = curve.splines.new("POLY")
    helix.points.add(len(points)-1)
    for point, coords in zip(helix.points, points):
        point.co = (*coords, 1.)
    coil = bpy.data.objects.new("Spring", curve)
    bpy.context.scene.collection.objects.link(coil)
    curve.materials.append(gold)
    deck(top, top-.105, .16, green)
    for x in (-.70, .70):
        box((x, -.81, top+.001), (.22, .11, .010), gold, .004)


def weight():
    cylinder((0, 0, -.68), .96, .21, dark, .069)
    cylinder((0, 0, -.44), .67, .34, steel, .082)
    cylinder((0, 0, -.215), 1., .37, steel, .048)
    cylinder((0, 0, -.052), .74, .10, green, .022)
    ring(.75, .032, -.028, steel)
    for a in range(6):
        angle = a * math.pi / 3
        cylinder((.61*math.cos(angle), .61*math.sin(angle), .004), .073, .017, gold)


def rails():
    box((0, 0, -.85), (3.38, 1.48, .19), rubber, .08)
    for y in (-.61, .61):
        box((0, y, -.57), (3.16, .22, .25), dark, .047)
        box((0, y, -.402), (3.04, .105, .11), steel, .035)
        for x in (-1.55, 1.55):
            box((x, y, -.47), (.24, .36, .38), gold, .053)
    for x in (-1.07, 0., 1.07):
        box((x, 0, -.66), (.27, 1.40, .13), steel, .028)


def carriage():
    deck(0, -.16, .18, teal)
    box((0, 0, -.22), (1.71, 1.32, .19), rubber, .06)
    for x in (-.57, .57):
        for y in (-.61, .61):
            box((x, y, -.31), (.35, .37, .19), steel, .045)
            box((x, y + math.copysign(.17, y), -.33), (.24, .08, .19), gold, .022)
    for x in (-.70, .70):
        box((x, -.84, .004), (.23, .09, .01), gold)


def turntable():
    cylinder((0, 0, -.81), .94, .19, rubber, .054)
    cylinder((0, 0, -.65), .89, .24, steel, .044)
    ring(.83, .037, -.55, gold)
    cylinder((0, 0, -.45), .51, .24, dark, .043)
    cylinder((0, 0, -.31), .43, .16, steel, .032)
    for a in range(8):
        angle = a*math.pi/4
        cylinder((.71*math.cos(angle), .71*math.sin(angle), -.522), .059, .025, dark)


def ice_deck():
    deck(-.27, -.56, .26, blue)
    deck(-.256, -.294, .20, frost)
    deck(0, -.253, .17, ice)
    for x, y, z, r in ((-.74,-.56,-.105,.060), (-.49,-.78,-.16,.039),
                        (.46,-.86,-.082,.050), (.71,-.61,-.13,.042), (-.84,.28,-.14,.064)):
        sphere((x, y, z), (r, r, r*.65), frost)
    for x in (-.65, .60):
        sphere((x, -.99, -.16), (.11, .013, .055), frost)


def ceramic():
    deck(-.22, -.52, .21, clay)
    deck(0, -.20, .12, ivory)
    for points in (
        ((-.91,-.96,-.06), (-.76,-1.004,-.11), (-.63,-1.004,-.04)),
        ((.31,-1.004,-.19), (.41,-1.004,-.12), (.52,-1.004,-.15)),
        ((-1.004,.25,-.07), (-1.004,.43,-.19), (-1.004,.56,-.092)),
    ):
        for a, b in zip(points, points[1:]):
            rounded_between(a, b, .026, .023, clay)


def phantom_frame():
    for polarity in (-1, 1):
        box((polarity*.89, 0, -.15), (.13, 1.57, .14), violet, .04)
        box((0, polarity*.89, -.15), (1.57, .13, .14), violet, .04)
        for other in (-1, 1):
            joint = box((polarity*.82, other*.82, -.15), (.25, .23, .19), lilac, .035)
            joint.rotation_euler.z = math.pi/4


def phantom_deck():
    deck(0, -.073, .17, violet)
    deck(-.085, -.13, .35, lilac).scale = (.82, .82, 1.)
    for x in (-.64, .64):
        box((x, 0, .002), (.026, 1.23, .007), lilac)


def portal():
    cylinder((0, 0, -.46), .75, .22, dark, .057)
    cylinder((0, 0, -.265), .94, .23, steel, .053)
    cylinder((0, 0, -.105), 1., .21, teal, .029)
    cylinder((0, 0, -.026), .70, .060, dark)
    ring(.76, .035, -.011, steel)
    for a in range(8):
        angle = a*math.pi/4
        cylinder((.86*math.cos(angle), .86*math.sin(angle), -.002), .044, .012, gold)


def bounce():
    ring(.90, .093, -.088, teal)
    ring(.88, .052, -.223, dark)
    for a in range(12):
        angle = a*math.pi/6
        ray = Vector((math.cos(angle), math.sin(angle), 0))
        rounded_between(ray*.73 + Vector((0, 0, -.047)), ray*.87 + Vector((0, 0, -.13)),
                        .051, .048, steel)
        if a % 3 == 0:
            rounded_between(ray*.86 + Vector((0, 0, -.15)), ray*.74 + Vector((0, 0, -.43)),
                            .14, .16, rubber)


models = {0: books, 1: weight, 11: case, 12: rails, 13: carriage, 14: turntable,
          15: ice_deck, 16: ceramic, 17: phantom_frame, 18: phantom_deck, 19: portal, 20: bounce, 21: spring_base}
models.update({2 + i: (lambda step=i: spring(.42*step/8)) for i in range(9)})
selected = sys.argv[sys.argv.index("--") + 2:]
for index in (map(int, selected) if selected else models):
    bake(index, models[index], 3.80, samples=40, frame_size=1024)
