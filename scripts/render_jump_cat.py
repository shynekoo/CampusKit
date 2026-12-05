# SPDX-License-Identifier: MPL-2.0
"""Render original smooth tabby, 1024px masters and 512px directional sheets.

blender -b -t 4 -P scripts/render_jump_cat.py -- /tmp/cat24 0
blender -b -t 4 -P scripts/render_jump_cat.py -- /tmp/cat24 1
blender -b -t 4 -P scripts/render_jump_cat.py -- /tmp/cat24 2
python scripts/render_jump_cat.py /tmp/cat24
"""
import math
import sys
from pathlib import Path

if "--" not in sys.argv:
    from PIL import Image
    source = Path(sys.argv[1])
    resources = Path(__file__).resolve().parents[1] / "client/android/res/drawable-nodpi"
    for direction, name in enumerate(("right", "left", "portrait")):
        sheet = Image.new("RGBA", (3072, 3072))
        for frame in range(36):
            with Image.open(source / f"{direction*36+frame:02d}.png") as master:
                bounds = master.getbbox()
                if master.size != (1024, 1024) or not bounds or min(bounds[:2]) <= 0 or max(bounds[2:]) >= 1024:
                    raise ValueError(f"Clipped frame {direction}/{frame}")
                sheet.paste(master.resize((512,512), Image.Resampling.LANCZOS),
                            (frame%6*512, frame//6*512))
        sheet.save(resources / f"jump_cat_{name}.webp", quality=94, method=4, exact=True)
    raise SystemExit

sys.path.insert(0, str(Path(__file__).resolve().parent))
from render_jump_skins import ellipsoid, tube
from render_jump_models import bake, finish, material, scene
import bpy
from mathutils import Matrix, Vector

def fur(name, color, painted=False):
    mat = material(name, color, roughness=.79)
    nodes, links = mat.node_tree.nodes, mat.node_tree.links
    shader = nodes["Principled BSDF"]
    shader.inputs["Sheen Weight"].default_value = .23
    coords = nodes.new("ShaderNodeTexCoord")
    noise = nodes.new("ShaderNodeTexNoise")
    noise.inputs["Scale"].default_value = 96
    noise.inputs["Roughness"].default_value = .72
    links.new(coords.outputs["Object"], noise.inputs["Vector"])
    bump = nodes.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = .17
    bump.inputs["Distance"].default_value = .009
    links.new(noise.outputs["Fac"], bump.inputs["Height"])
    links.new(bump.outputs["Normal"], shader.inputs["Normal"])
    if painted:
        pigment = nodes.new("ShaderNodeVertexColor")
        pigment.layer_name = "Fur pigment"
        links.new(pigment.outputs["Color"], shader.inputs["Base Color"])
    return mat

orange = (.73,.305,.103)
coat = fur("Painted ginger and cream", orange, painted=True)
plain = fur("Ginger ear and tail", orange)
milk = fur("Ivory chin and socks", (.88,.82,.70))
pink = material("Muted rose nose and inner ear", (.46,.185,.16), roughness=.71)
eye = material("Olive amber irises", (.31,.26,.13), roughness=.27)
black = material("Pupil and mouth", (.022,.015,.012), roughness=.34)
highlight = material("Eye glints", (.83,.79,.66), roughness=.15)
rust = fur("Warm eyelid rim", (.38,.174,.066))
collar = material("Chestnut leather", (.22,.057,.025), roughness=.6)
brass = material("Burnished buckle", (.53,.29,.095), metallic=.63, roughness=.32)


def pigment(obj, hx, hz, drop):
    # Paint in cat space. Use the same landmarks in every pose.
    colors = obj.data.color_attributes.new(name="Fur pigment", type="FLOAT_COLOR", domain="POINT")
    def smooth(lo, hi, value):
        t = min(1., max(0., (value-lo)/(hi-lo)))
        return t*t*(3.-2.*t)
    for vertex, sample in zip(obj.data.vertices, colors.data):
        x,y,z = obj.matrix_world @ vertex.co
        ripple = math.sin(37*x+7*y+9*z)*math.sin(24*y+19*z)
        bars = (.5+.5*math.cos(45*x+6*abs(y)+9*z+1.6*math.sin(19*x+11*y)))
        sides = smooth(.045,.13,abs(y)) * smooth(-.44,-.28,x) * (1.-smooth(.16,.27,x))
        forehead = math.exp(-((x-hx-.064)/.082)**2) * smooth(hz+.025,hz+.099,z)
        m = math.exp(-((abs(y)-(.027+.20*abs(x-hx)))/.010)**2)
        stripes = .31*sides*smooth(.54,.95,bars)*(.72+.28*ripple) + .27*forehead*m
        base = [c*(1.-stripes+.036*ripple) for c in orange]
        belly = (1.-smooth(.19-drop,.26-drop,z))*(1.-smooth(.11,.19,abs(y)))
        bib = smooth(.083,.204,x)*(1.-smooth(.10,.164,abs(y)))*(1.-smooth(hz-.095,hz-.020,z))
        socks = (1.-smooth(.047,.083,z))*.94
        cream = min(1., max(belly*.73,bib,socks)+.019*ripple)
        sample.color = (*(a+(b-a)*cream for a,b in zip(base,(.89,.83,.71))),1.)


def smooth_body(parts):
    # Fuse the shoulder, belly, haunches and limbs into one continuous surface.
    bpy.ops.object.select_all(action="DESELECT")
    for obj in parts:
        obj.select_set(True)
    bpy.context.view_layer.objects.active = parts[0]
    bpy.ops.object.join()
    obj = bpy.context.object
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    remesh = obj.modifiers.new("Continuous skin", "REMESH")
    remesh.mode, remesh.voxel_size, remesh.use_smooth_shade = "VOXEL", .010, True
    remesh.use_remove_disconnected = False
    bpy.ops.object.modifier_apply(modifier=remesh.name)
    polish = obj.modifiers.new("Soft anatomical transitions","SMOOTH")
    polish.factor, polish.iterations = 1.2, 5
    subdiv = obj.modifiers.new("Smooth silhouette","SUBSURF")
    subdiv.levels = 1
    obj.data.materials.clear()
    obj.data.materials.append(coat)
    return obj

def cat(frame, direction):
    crouch = frame/7 if frame<8 else 0.
    t = (frame-8)/15 if 8<=frame<24 else 0.
    impact = max(0., 1-(frame-24)/5) if 24<=frame<30 else 0.
    idle = math.sin((frame-30)*math.tau/6)*.055 if frame>=30 else 0.
    airborne = 8<=frame<24
    extension = math.sin(math.pi*t) if airborne else 0.
    drop = .115*crouch+.080*impact
    chest = Vector((.10,0,.345-drop))
    hip = Vector((-.185,0,.345-drop*.85))
    body=[]
    body.append(ellipsoid((-.054,0,.345-drop),(.236,.131,.153),coat))
    body.append(ellipsoid(chest,(.169,.162,.181),coat))
    body.append(ellipsoid(hip,(.168,.161,.173),coat))
    # Four planted paws during charge, elongated forelegs and folded hindlegs in flight.
    for side in (-1,1):
        y=side*.105
        front=Vector((.205+.22*extension,y,.034+.09*extension))
        hind=Vector((-.245+.12*extension,y,.034+.15*extension))
        for joint,knee,paw,thick in (
            (chest+Vector((0,y,0)),(.13+.07*extension,y,.17-drop*.25+.04*extension),front,.043),
            (hip+Vector((0,y,0)),(-.11+.06*extension,y,.18-drop*.4+.08*extension),hind,.062),
        ):
            body.append(ellipsoid(joint,(thick*1.4,thick*1.15,thick*1.65),coat))
            for start, end in ((joint, Vector(knee)), (Vector(knee), paw)):
                delta = end - start
                segment = ellipsoid((start+end)/2, (thick, thick, delta.length/2+thick*.6), coat)
                segment.rotation_euler = delta.to_track_quat("Z", "Y").to_euler()
                body.append(segment)
        for paw in (front,hind):
            ellipsoid(paw,(.059,.046,.034),milk)
            for toe in (-1,0,1):
                ellipsoid(paw+Vector((.036,toe*.020,.001)),(.020,.015,.020),milk)
    # Neck and cheek volumes become part of the same orange skin.
    hx,hz=chest.x+.151,chest.z+.129-.025*crouch
    body.append(ellipsoid((hx-.045,0,hz-.06),(.13,.144,.15),coat))
    body.append(ellipsoid((hx,0,hz),(.155,.179,.151),coat))
    surface = smooth_body(body)
    bpy.context.view_layer.update()
    pigment(surface,hx,hz,drop)
    # Leather collar and a small buckle under the throat, as in the reference photo.
    ring = [(hx-.095+.041*math.cos(a*math.tau/16), .132*math.sin(a*math.tau/16),
             hz-.075-.119*math.cos(a*math.tau/16)) for a in range(17)]
    tube(ring,.011,collar)
    ellipsoid((hx-.053,0,hz-.204),(.022,.025,.009),brass)
    for side in (-1,1):
        # Sculpted pointed ears with a recessed pink inner face.
        verts=[(hx-.095,side*.078,hz+.09),(hx+.025,side*.169,hz+.080),
               (hx-.045,side*.154,hz+.218),(hx-.11,side*.14,hz+.12)]
        mesh=bpy.data.meshes.new("Triangular ear")
        mesh.from_pydata(verts,[],[(0,1,2),(0,2,3),(1,3,2),(0,3,1)])
        obj=bpy.data.objects.new("Pointed ear",mesh);scene.collection.objects.link(obj)
        finish(obj,plain,.012,True)
        inner=ellipsoid((hx-.025,side*.138,hz+.152),(.018,.028,.044),pink)
        inner.rotation_euler.y=-.22
        eye_at=(hx+.131,side*.101,hz+.001)
        ellipsoid(eye_at,(.021,.034,.033),rust)
        ellipsoid((hx+.143,side*.102,hz-.001),(.015,.029,.029),eye)
        ellipsoid((hx+.155,side*.103,hz-.001),(.006,.018,.020),black)
        ellipsoid((hx+.160,side*.094,hz+.009),(.004,.007,.006),highlight)
        ellipsoid((hx+.132,side*.042,hz-.064),(.045,.057,.029),milk)
        for whisker in (-1,0,1):
            tube([(hx+.15,side*.064,hz-.052),(hx+.18,side*.13,hz-.047+whisker*.012),
                  (hx+.16,side*.20,hz-.047+whisker*.023)],.0018,milk)
    ellipsoid((hx+.177,0,hz-.04),(.014,.023,.012),pink)
    tube([(hx+.175,0,hz-.05),(hx+.168,0,hz-.068),(hx+.155,.023,hz-.079)],.004,black)
    tail=tube([(-.297,0,hip.z+.065),(-.392,.025,hip.z+.18),
               (-.425,.065,hip.z+.36-.12*extension),(-.44,.11+idle,hip.z+.51-.22*extension),
               (-.421,.20+idle,hip.z+.58-.28*extension),(-.382,.261+idle,hip.z+.544-.27*extension)],
              .058,plain)
    tail.id_data.use_fill_caps = True
    ellipsoid((-.382,.261+idle,hip.z+.544-.27*extension),(.036,.034,.034),plain)
    for i, point in enumerate(tail.bezier_points):
        point.radius=(1.,1.08,1.12,1.06,.96,.56)[i]
    bpy.context.view_layer.update()
    angle=(0.,math.pi/2,-math.pi*.88)[direction]
    rotation=Matrix.Rotation(angle,4,"Z")
    for obj in list(scene.objects):
        if obj.type in {"MESH","CURVE"}:
            obj.matrix_world=rotation @ obj.matrix_world

direction=int(sys.argv[sys.argv.index("--")+2])
for frame in (map(int, sys.argv[sys.argv.index("--")+3:]) if len(sys.argv) > sys.argv.index("--")+3 else range(36)):
    bake(direction*36+frame,lambda:cat(frame,direction),2.04,.30,samples=20,frame_size=1024,
         camera_offset=(-6,-6,3.4) if direction == 2 else (-6,-6,6))
