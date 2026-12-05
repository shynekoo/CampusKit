# SPDX-License-Identifier: MPL-2.0
"""Render original CampusKit models with Blender.

blender -b -t 4 -P scripts/render_jump_models.py -- /tmp/campus-jump
Pack platform frames 00–10 and 37–40 in a six-column atlas with 224-pixel cells.
Pack frames 11–36 in a separate six-column atlas with 224-pixel cells.
"""
import math
import sys
from pathlib import Path

import bpy
from mathutils import Vector

OUT = Path(sys.argv[sys.argv.index("--") + 1])
OUT.mkdir(parents=True, exist_ok=True)
bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
scene.render.engine = "CYCLES"
scene.cycles.use_denoising = False
scene.render.resolution_percentage = 100
scene.render.film_transparent = True
scene.view_settings.view_transform = "AgX"
world = bpy.data.worlds.new("Sky")
world.use_nodes = True
world.node_tree.nodes["Background"].inputs[0].default_value = (.68, .79, 1., 1.)
world.node_tree.nodes["Background"].inputs[1].default_value = .36
scene.world = world


def aim(obj, target):
    obj.rotation_euler = (Vector(target) - obj.location).to_track_quat("-Z", "Y").to_euler()


for position, energy, color, size in [
    ((-4, 1, 6), 730, (1., .85, .68), 4),
    ((-1, -5, 3), 300, (.65, .83, 1.), 4),
    ((4, 3, 5), 510, (1., .97, .91), 3),
]:
    bpy.ops.object.light_add(type="AREA", location=position)
    light = bpy.context.object
    light.data.energy, light.data.color, light.data.shape, light.data.size = energy, color, "DISK", size
    aim(light, (0, 0, 0))

bpy.ops.object.camera_add()
camera = bpy.context.object
camera.data.type = "ORTHO"
scene.camera = camera


def material(name, rgb, metallic=0., roughness=.47):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    bsdf = mat.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Base Color"].default_value = (*rgb, 1.)
    bsdf.inputs["Metallic"].default_value = metallic
    bsdf.inputs["Roughness"].default_value = roughness
    return mat


orange = material("Amber enamel", (.77, .25, .039), .12, .32)
gold = material("Brass", (.81, .42, .067), .36, .31)
teal = material("Petrol enamel", (.042, .34, .32), .19, .34)
dark = material("Graphite", (.022, .040, .055), .24)
visor = material("Visor glass", (.013, .10, .13), .46, .20)
mint = material("Display mint", (.21, .92, .76))
mint.node_tree.nodes["Principled BSDF"].inputs["Emission Color"].default_value = (.21, .92, .76, 1.)
mint.node_tree.nodes["Principled BSDF"].inputs["Emission Strength"].default_value = .6
paper = material("Ivory paper", (.80, .69, .48))
blue = material("Teal linen", (.035, .23, .26))
red = material("Oxblood linen", (.39, .055, .035))
cream = material("Ochre linen", (.65, .33, .066))
steel = material("Satin steel", (.30, .41, .47), .67, .25)
rubber = material("Blue-grey base", (.065, .11, .16), .23)
green = material("Sage enamel", (.17, .38, .27), .28)


def finish(obj, mat, bevel=0., smooth=False):
    obj.data.materials.append(mat)
    for poly in obj.data.polygons:
        poly.use_smooth = smooth
    if bevel:
        rim = obj.modifiers.new("Machined edges", "BEVEL")
        rim.width, rim.segments = bevel, 3
        obj.modifiers.new("Face normals", "WEIGHTED_NORMAL")
    return obj


def box(at, dims, mat, bevel=.025):
    bpy.ops.mesh.primitive_cube_add(size=1, location=at)
    obj = bpy.context.object
    obj.dimensions = dims
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    return finish(obj, mat, bevel)


def deck(top, bottom, bevel, mat):
    half = 1.
    inset = half - bevel
    ring = [(-half, -inset), (-inset, -half), (inset, -half), (half, -inset),
            (half, inset), (inset, half), (-inset, half), (-half, inset)]
    verts = [(x, y, height) for height in (bottom, top) for x, y in ring]
    faces = [tuple(reversed(range(8))), tuple(range(8, 16))]
    faces += [(i, (i+1) % 8, (i+1) % 8+8, i+8) for i in range(8)]
    mesh = bpy.data.meshes.new("Cut corners")
    mesh.from_pydata(verts, [], faces)
    mesh.update()
    obj = bpy.data.objects.new("Landing surface", mesh)
    scene.collection.objects.link(obj)
    return finish(obj, mat, .012)


def cylinder(at, radius, depth, mat, bevel=.025):
    bpy.ops.mesh.primitive_cylinder_add(vertices=64, radius=radius, depth=depth, location=at)
    return finish(bpy.context.object, mat, bevel, True)


def rounded_between(a, b, width, depth, mat):
    direction = Vector(b) - Vector(a)
    obj = box((Vector(a)+Vector(b))/2, (width, depth, direction.length+width*.3), mat, width*.27)
    obj.rotation_euler = direction.to_track_quat("Z", "Y").to_euler()
    return obj


def books():
    for i, (offset, width, height, cloth) in enumerate([
        ((-.04, .02), 1.84, -.71, red), ((.10, -.09), 1.69, -.46, cream), ((0, 0), 1.91, -.18, blue),
    ]):
        x, y = offset
        box((x, y, height), (width-.095, width-.12, .176), paper)
        box((x-.025, y, height-.101), (width, width, .05), cloth)
        box((x-width/2+.045, y, height), (.14, width, .23), cloth, .06)
        if i < 2:
            box((x-.025, y, height+.101), (width, width, .054), cloth)
        for line in (-.05, 0., .05):
            box((x+.04, y-(width-.12)/2-.002, height+line), (width-.21, .006, .008), cream, .002)
    deck(0, -.085, .12, blue)
    for x in (-.77, .77):
        box((x, 0, .001), (.018, 1.49, .004), gold, .002)
    box((.27, -.93, -.28), (.12, .046, .27), red, .01)


def weight():
    cylinder((0, 0, -.69), .95, .17, rubber, .055)
    cylinder((0, 0, -.46), .77, .36, steel, .075)
    cylinder((0, 0, -.16), 1., .32, steel, .058)
    cylinder((0, 0, .003), .64, .012, green, .005)
    for x in (-.15, 0., .15):
        box((x, .01, .012), (.063, .30-abs(x), .008), gold, .003)


def spring(compression):
    top = -compression
    deck(-.90, -1.10, .21, rubber)
    for x, y in ((-.63,-.63), (.63,-.63), (-.63,.63), (.63,.63)):
        cylinder((x, y, -.78), .115, .24, rubber)
        cylinder((x, y, (top-.99)/2), .068, top+.72, steel)
    curve = bpy.data.curves.new("Four-turn coil", "CURVE")
    curve.dimensions = "3D"
    curve.bevel_depth, curve.bevel_resolution = .052, 3
    helix = curve.splines.new("POLY")
    helix.points.add(144)
    for i, point in enumerate(helix.points):
        t = i / 144
        point.co = (-.12+.51*math.cos(t*8*math.pi), -.12+.51*math.sin(t*8*math.pi), -.84+(top+.69)*t, 1)
    obj = bpy.data.objects.new("Coil", curve)
    scene.collection.objects.link(obj)
    obj.data.materials.append(gold)
    deck(top, top-.16, .16, green)
    for x in (-.72, .72):
        box((x, -.68, top+.002), (.24, .085, .006), gold, .002)


def robot(crouch=0., rise=0., fall=0.):
    hip_z = .39 - .153*crouch + .066*rise
    lean = .06*crouch + .12*rise + .045*fall
    for side in (-1, 1):
        lift = (rise*.10 + fall*.045)*(1 if side < 0 else .60)
        x, y = side*.095, -side*.095
        box((x+.011, y, .039+lift), (.211, .166, .078), dark, .016)
        box((x+.016, y, .084+lift), (.188, .151, .092), teal, .019)
        knee = (x+.078+.096*crouch, y, (hip_z+.12+lift)/2)
        rounded_between((x+.02, y, .11+lift), knee, .10, .105, teal)
        rounded_between(knee, (x+lean, y, hip_z), .092, .099, dark)
    box((lean, 0, hip_z+.079), (.29, .29, .229), orange, .071)
    box((lean-.15, .04, hip_z+.074), (.10, .224, .178), dark, .035)
    for side in (-1, 1):
        shoulder = (lean, side*.169, hip_z+.138)
        elbow = (lean-.055-.09*crouch+.085*rise, side*.216, hip_z+.052+fall*.04)
        hand = (elbow[0]+.035-.05*crouch+.13*rise, side*.216, elbow[2]-.082+.12*rise)
        rounded_between(shoulder, elbow, .092, .097, orange)
        rounded_between(elbow, hand, .081, .085, teal)
    head_z = hip_z+.31-.055*crouch
    head_x = lean+.045+.054*crouch
    box((head_x, 0, head_z), (.347, .35, .295), orange, .071)
    # Face both visible sides of the three-quarter helmet toward the player's right.
    box((head_x+.069, -.153, head_z+.004), (.253, .10, .182), visor, .033)
    for x in (-.003, .108):
        box((head_x+x+.03, -.204, head_z+.016), (.048, .017, .061-.028*crouch), mint, .013)
    box((head_x-.104, .151, head_z+.008), (.071, .056, .126), teal, .021)
    cylinder((head_x-.107, .065, head_z+.155), .022, .05, dark)


def instrument_case():
    shell = material("Powder coated aluminium", (.35, .43, .45), .30)
    box((0, 0, -.43), (1.96, 1.96, .57), shell, .095)
    box((0, 0, -.76), (1.89, 1.89, .16), rubber, .064)
    deck(0, -.17, .12, teal)
    for x in (-.62, .62):
        box((x, -1.02, -.27), (.26, .12, .29), dark, .035)
        box((x, -1.09, -.26), (.17, .053, .20), gold, .023)
    for x in (-.31, .31):
        box((x, -1.09, -.46), (.105, .135, .23), dark, .038)
    box((0, -1.15, -.56), (.71, .12, .105), dark, .044)
    for x in (-.82, .82):
        box((x, 0, .002), (.030, 1.38, .005), steel, .002)


def guide_rails():
    box((0, 0, -.80), (3.35, 1.48, .15), rubber, .06)
    for y in (-.57, .57):
        box((0, y, -.52), (3.08, .18, .16), steel, .036)
        for x in (-1.59, 1.59):
            box((x, y, -.55), (.19, .39, .31), gold, .035)


def carriage():
    deck(0, -.19, .18, teal)
    box((0, 0, -.26), (1.66, 1.77, .18), rubber, .041)
    for y in (-.57, .57):
        for offset in (-.23, .23):
            box((0, y + offset, -.39), (1.52, .18, .24), steel, .04)
    for x in (-.72, .72):
        box((x, -.85, .002), (.23, .09, .005), gold, .002)


def turntable_base():
    cylinder((0, 0, -.81), .94, .19, rubber, .046)
    cylinder((0, 0, -.63), .83, .22, steel, .053)
    cylinder((0, 0, -.43), .45, .29, rubber, .033)
    cylinder((0, 0, -.26), .39, .12, steel, .027)
    box((-.76, -.76, -.56), (.19, .41, .14), gold, .028)


def bake(index, model, span, target_z=0., samples=256, frame_size=224, camera_offset=(-6, -6, 6)):
    scene.render.resolution_x = scene.render.resolution_y = frame_size
    scene.cycles.samples = samples
    origin = Vector((0, 0, target_z))
    camera.location = origin + Vector(camera_offset)
    aim(camera, origin)
    camera.data.ortho_scale = span
    model()
    scene.render.filepath = str(OUT / f"{index:02d}.png")
    bpy.ops.render.render(write_still=True)
    for obj in list(scene.objects):
        if obj.type in {"MESH", "CURVE"}:
            bpy.data.objects.remove(obj, do_unlink=True)


if __name__ == "__main__":
    bake(37, instrument_case, 3.80)
    bake(38, guide_rails, 3.80)
    bake(39, carriage, 3.80)
    bake(40, turntable_base, 3.80)
    bake(0, books, 3.80)
    bake(1, weight, 3.80)
    for frame in range(9):
        bake(2+frame, lambda: spring(.42*frame/8), 3.80)
    for frame in range(8):
        bake(11+frame, lambda: robot(crouch=frame/7), 1.62, .33)
    for frame in range(12):
        t = frame / 11
        bake(19+frame, lambda: robot(rise=math.sin(math.pi*t)**.75, fall=max(0., (t-.4)/.6)), 1.62, .33)
    for frame in range(6):
        bake(31+frame, lambda: robot(crouch=.66*(1-frame/5)**2), 1.62, .33)
