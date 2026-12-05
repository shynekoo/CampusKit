# SPDX-License-Identifier: MPL-2.0
"""Render pawn and cat frames with the game's orthographic camera.

blender -b -t 8 -P scripts/render_jump_skins.py -- /tmp/campus-skins
"""
import math
import sys
from pathlib import Path

import bpy
from mathutils import Matrix, Vector

sys.path.insert(0, str(Path(__file__).resolve().parent))
from render_jump_models import bake, cylinder, finish, material, scene

amber = material("Ginger coat", (.83, .31, .055), roughness=.65)
stripe = material("Russet tabby markings", (.45, .115, .021), roughness=.72)
cream = material("Milk fur", (.91, .77, .51), roughness=.74)
pink = material("Warm pink", (.56, .18, .145), roughness=.58)
iris = material("Amber eye", (.59, .34, .071), roughness=.27)
black = material("Pupil", (.021, .012, .01), roughness=.35)
porcelain = material("Ivory glaze", (.91, .84, .63), roughness=.29)
jade = material("Petrol glaze", (.035, .25, .22), .14, .28)
bronze = material("Brass inlay", (.65, .34, .09), .5, .29)
base = material("Dark brass", (.075, .11, .105), .30, .33)


def ellipsoid(center, radii, mat):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=32, ring_count=16, location=center)
    obj = bpy.context.object
    obj.scale = radii
    return finish(obj, mat, smooth=True)


def tube(points, radius, mat, resolution=12):
    curve = bpy.data.curves.new("Contour", "CURVE")
    curve.dimensions = "3D"
    curve.resolution_u = resolution
    curve.bevel_depth = radius
    curve.bevel_resolution = 3
    spline = curve.splines.new("BEZIER")
    spline.bezier_points.add(len(points)-1)
    for point, coordinate in zip(spline.bezier_points, points):
        point.co = coordinate
        point.handle_left_type = point.handle_right_type = "AUTO"
    obj = bpy.data.objects.new("Contour", curve)
    scene.collection.objects.link(obj)
    curve.materials.append(mat)
    return spline


def loft(profile, mat):
    sides = 48
    vertices = [(r*math.cos(i*math.tau/sides), r*math.sin(i*math.tau/sides), z)
                for z, r in profile for i in range(sides)]
    faces = [tuple(reversed(range(sides)))]
    for ring in range(len(profile)-1):
        for i in range(sides):
            a = ring*sides+i
            b = ring*sides+(i+1)%sides
            faces.append((a, b, b+sides, a+sides))
    faces.append(tuple(range(len(vertices)-sides, len(vertices))))
    mesh = bpy.data.meshes.new("Turned profile")
    mesh.from_pydata(vertices, [], faces)
    obj = bpy.data.objects.new("Turned ceramic", mesh)
    scene.collection.objects.link(obj)
    finish(obj, mat, smooth=True)


def pawn(crouch, angle):
    height = 1-.32*crouch
    width = 1+.12*crouch
    profile = [(0,.159),(.016,.178),(.062,.181),(.086,.162),(.105,.144),
               (.135,.138),(.18,.123),(.235,.101),(.296,.082),(.36,.076),
               (.384,.087),(.406,.086),(.425,.068),(.451,.061)]
    loft([(z*height,r*width) for z,r in profile], jade)
    cylinder((0,0,.079*height),.165*width,.018,bronze,.006)
    cylinder((0,0,.395*height),.087*width,.028,bronze,.008)
    cylinder((0,0,.004),.139*width,.008,base,.003)
    cylinder((0,0,.001),.052,.002,bronze,.001)
    ellipsoid((0,0,.445*height+.095),(.123,.123,.121),porcelain)
    if angle:
        bpy.context.view_layer.update()
        pivot = Vector((0,0,.32))
        pose = Matrix.Translation(pivot) @ Matrix.Rotation(angle,4,Vector((-1,-1,0))) @ Matrix.Translation(-pivot)
        for obj in list(scene.objects):
            if obj.type in {"MESH","CURVE"}:
                obj.matrix_world = pose @ obj.matrix_world


def cat(crouch, flight, impact, direction, idle=0.):
    stretch = math.sin(math.pi*flight) if flight else 0.
    reach = min(1, flight*3, .52+(1-flight)*2.5) if flight else .52 * impact
    chest = (.105+.078*stretch, 0, .315-.112*crouch-.08*impact)
    hip = (-.20-.048*stretch, 0, .30-.119*crouch-.046*impact)
    body_x = (chest[0]+hip[0])/2
    body_z = (chest[2]+hip[2])/2
    ellipsoid((body_x,0,body_z),(.299+.05*stretch,.158,.149),amber)
    ellipsoid(chest,(.151,.129,.144),cream)
    ellipsoid(hip,(.170,.154,.144),amber)
    hx, hz = chest[0]+.137+.073*reach, chest[2]+.117-.044*crouch
    ellipsoid((hx,0,hz),(.159,.151,.136),amber)
    for side in (-1,1):
        ear = ellipsoid((hx-.039,side*.105,hz+.117),(.063,.043,.101),amber)
        ear.rotation_euler.x = side*.30
        inner = ellipsoid((hx+.007,side*.106,hz+.126),(.025,.030,.067),pink)
        inner.rotation_euler.x = side*.30
        ellipsoid((hx+.116,side*.093,hz+.023),(.031,.030,.038),iris)
        ellipsoid((hx+.139,side*.103,hz+.024),(.018,.017,.031),black)
        ellipsoid((hx+.153,side*.105,hz+.035),(.008,.009,.008),porcelain)
        ellipsoid((hx+.129,side*.042,hz-.040),(.059,.060,.048),cream)
        tube([(hx+.032,side*.13,hz+.056),(hx+.016,side*.147,hz+.021),
              (hx+.039,side*.142,hz-.017)],.010,stripe)
        tube([(hx-.032,side*.080,hz+.111),(hx+.028,side*.060,hz+.119),
              (hx+.053,side*.041,hz+.111),(hx+.079,side*.065,hz+.097)],.009,stripe)
        for x in (-.21,-.102,.012):
            tube([(body_x+x, side*.036, body_z+.149),(body_x+x-.031,side*.112,body_z+.112),
                  (body_x+x-.056,side*.154,body_z+.037)],.015,stripe)
        y=side*.095
        front=(.142+.26*reach, y,.038+.111*stretch)
        hind=(-.225-.17*stretch,y,.04+.15*stretch)
        for shoulder,knee,paw,thick in (
            (chest,(front[0]*.6, y, .185-.036*crouch+.085*stretch),front,.045),
            (hip,(hip[0]+.082+.07*crouch-.12*stretch,y,.162+.09*stretch),hind,.067),
        ):
            joint=(shoulder[0],y,shoulder[2])
            ellipsoid(joint,(thick*1.37,thick,thick*1.4),amber)
            tube([joint,knee,paw],thick,amber)
            ellipsoid(paw,(.065,.044,.039 if paw == front else .04),cream)
    ellipsoid((hx+.175,0,hz-.024),(.022,.036,.019),pink)
    tail_points=[(-.325,0,hip[2]),(-.455,.018,hip[2]+.06),
                 (-.58,.038,hip[2]+.15-.11*stretch),(-.68,.10+idle,hip[2]+.21-.15*stretch),
                 (-.74,.18+idle,hip[2]+.23-.14*stretch),(-.77,.235+idle,hip[2]+.21-.12*stretch)]
    tail=tube(tail_points,.051,amber)
    for i,point in enumerate(tail.bezier_points):
        point.radius=1-i*.105
        if i:
            ellipsoid(tail_points[i],(.043-i*.004,.044-i*.004,.046-i*.004),stripe)
    bpy.context.view_layer.update()
    rotation = Matrix.Rotation(-math.pi/2 if direction == 0 else math.pi,4,"Z")
    for obj in list(scene.objects):
        if obj.type in {"MESH","CURVE"}:
            obj.matrix_world=rotation @ Matrix.Translation(Vector((-.18 * max(flight, impact), 0, 0))) @ obj.matrix_world


if __name__ == "__main__":
    if "idle" in sys.argv:
        for direction in range(2):
            for frame in range(6):
                swing = .073 * math.sin(frame * math.tau / 6)
                bake(120 + direction*6 + frame, lambda: cat(0, 0, 0, direction, swing), 2.04, .30, samples=72)
    else:
        for skin in ("pawn", "cat"):
            for direction in range(2):
                offset = (0 if skin == "pawn" else 60) + direction*30
                for frame in range(30):
                    charge = frame/7 if frame < 8 else 0
                    flight = (frame-8)/15 if 8 <= frame < 24 else 0
                    impact = ((29-frame)/5)**2 if frame >= 24 else 0
                    if skin == "pawn":
                        angle=math.tau*flight*flight*(3-2*flight)*(-1 if direction == 0 else 1)
                        model=lambda: pawn(charge+.36*impact,angle)
                    else:
                        model=lambda: cat(charge,flight,impact,direction)
                    bake(offset+frame, model, 2.04, .30, samples=72)
