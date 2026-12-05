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

coat = material("Continuous ginger tabby coat", (.79,.30,.065), roughness=.78)
nodes = coat.node_tree.nodes
links = coat.node_tree.links
bsdf = nodes["Principled BSDF"]
coordinates = nodes.new("ShaderNodeTexCoord")
mapping = nodes.new("ShaderNodeVectorMath")
mapping.operation = "MULTIPLY"
mapping.inputs[1].default_value = (1., .20, .42)
links.new(coordinates.outputs["Generated"],mapping.inputs[0])
wave = nodes.new("ShaderNodeTexWave")
wave.wave_type, wave.bands_direction = "BANDS", "X"
wave.inputs["Scale"].default_value = 3.0
wave.inputs["Distortion"].default_value = 7.0
wave.inputs["Detail Scale"].default_value = 1.1
links.new(mapping.outputs["Vector"], wave.inputs["Vector"])
ramp = nodes.new("ShaderNodeValToRGB")
ramp.color_ramp.elements[0].position = .22
ramp.color_ramp.elements[0].color = (.25,.062,.013,1)
ramp.color_ramp.elements[1].position = .45
ramp.color_ramp.elements[1].color = (.84,.35,.085,1)
links.new(wave.outputs["Color"],ramp.inputs["Fac"])
links.new(ramp.outputs["Color"],bsdf.inputs["Base Color"])
plain = material("Orange ear fur",(.79,.30,.065),roughness=.8)
milk = material("Cream muzzle and socks",(.94,.83,.65),roughness=.8)
pink = material("Nose and ear velvet",(.65,.24,.20),roughness=.7)
eye = material("Amber irises",(.66,.38,.055),roughness=.19)
black = material("Pupil and mouth",(.018,.012,.008),roughness=.34)
highlight = material("Eye glints",(.99,.95,.81),roughness=.12)
rust = material("Forehead stripes",(.29,.069,.012),roughness=.76)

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
    remesh.mode, remesh.voxel_size, remesh.use_smooth_shade = "VOXEL", .012, True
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
    drop = .125*crouch+.085*impact
    chest = Vector((.10,0,.345-drop))
    hip = Vector((-.22,0,.32-drop*.85))
    body=[]
    body.append(ellipsoid((-.07,0,.34-drop),(.30,.136,.146),coat))
    body.append(ellipsoid(chest,(.155,.145,.174),coat))
    body.append(ellipsoid(hip,(.17,.15,.165),coat))
    # Four planted paws during charge, elongated forelegs and folded hindlegs in flight.
    for side in (-1,1):
        y=side*.105
        front=Vector((.22+.20*extension,y,.037+.09*extension))
        hind=Vector((-.28+.13*extension,y,.037+.15*extension))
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
            ellipsoid(paw,(.067,.049,.037),milk)
            for toe in (-1,0,1):
                ellipsoid(paw+Vector((.038,toe*.023,.002)),(.025,.018,.023),milk)
    # Neck and cheek volumes become part of the same orange skin.
    hx,hz=chest.x+.15,chest.z+.135-.025*crouch
    body.append(ellipsoid((hx-.045,0,hz-.06),(.12,.115,.15),coat))
    body.append(ellipsoid((hx,0,hz),(.148,.148,.143),coat))
    smooth_body(body)
    ellipsoid((.19,0,.292-drop),(.065,.103,.12),milk)
    for side in (-1,1):
        # Sculpted pointed ears with a recessed pink inner face.
        verts=[(hx-.095,side*.078,hz+.09),(hx+.025,side*.153,hz+.085),
               (hx-.045,side*.133,hz+.265),(hx-.11,side*.14,hz+.12)]
        mesh=bpy.data.meshes.new("Triangular ear")
        mesh.from_pydata(verts,[],[(0,1,2),(0,2,3),(1,3,2),(0,3,1)])
        obj=bpy.data.objects.new("Pointed ear",mesh);scene.collection.objects.link(obj)
        finish(obj,plain,.012,True)
        inner=ellipsoid((hx-.025,side*.123,hz+.168),(.024,.025,.062),pink)
        inner.rotation_euler.y=-.22
        ellipsoid((hx+.115,side*.093,hz+.018),(.034,.043,.046),milk)
        ellipsoid((hx+.139,side*.093,hz+.023),(.015,.031,.034),eye)
        ellipsoid((hx+.152,side*.093,hz+.024),(.009,.009,.027),black)
        ellipsoid((hx+.158,side*.083,hz+.037),(.006,.008,.009),highlight)
        ellipsoid((hx+.13,side*.040,hz-.055),(.053,.052,.038),milk)
        tube([(hx+.03,side*.075,hz+.115),(hx+.075,side*.05,hz+.119),
              (hx+.092,side*.03,hz+.10)],.007,rust)
        for whisker in (-1,0,1):
            tube([(hx+.15,side*.064,hz-.052),(hx+.18,side*.13,hz-.047+whisker*.012),
                  (hx+.16,side*.20,hz-.047+whisker*.023)],.0018,milk)
    ellipsoid((hx+.177,0,hz-.04),(.018,.028,.015),pink)
    tube([(hx+.175,0,hz-.05),(hx+.168,0,hz-.068),(hx+.155,.023,hz-.079)],.004,black)
    tail=tube([(-.32,0,hip.z+.03),(-.46,.025,hip.z+.10),
               (-.59,.07,hip.z+.19-.13*extension),(-.68,.14+idle,hip.z+.28-.19*extension),
               (-.66,.24+idle,hip.z+.34-.21*extension)],.045,coat)
    for i, point in enumerate(tail.bezier_points):
        point.radius=1-i*.16
    bpy.context.view_layer.update()
    angle=(0.,math.pi/2,-math.pi*3/4)[direction]
    rotation=Matrix.Rotation(angle,4,"Z")
    for obj in list(scene.objects):
        if obj.type in {"MESH","CURVE"}:
            obj.matrix_world=rotation @ obj.matrix_world

direction=int(sys.argv[sys.argv.index("--")+2])
for frame in (map(int, sys.argv[sys.argv.index("--")+3:]) if len(sys.argv) > sys.argv.index("--")+3 else range(36)):
    bake(direction*36+frame,lambda:cat(frame,direction),2.04,.30,samples=20,frame_size=1024)
