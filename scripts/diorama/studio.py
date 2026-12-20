# SPDX-License-Identifier: MPL-2.0
"""Original CampusKit miniature studio. Run from repo root with Blender 4.3."""
import bpy, sys, math, random
from pathlib import Path
from mathutils import Vector
from math import cos,sin,pi,tau
D=bpy.data
scene=bpy.context.scene
out=Path(sys.argv[sys.argv.index('--')+1]).resolve()
out.mkdir(exist_ok=True, parents=True)
navy='172c50'; coal='0f2039'; milk='fff5df'; gold='ffae32'; red='f05240'
mint='38cfaa'; blue='368eed'; pink='ff8999'; ink='222642'; teal='137b87'
ice='65ecff'; wood='c77849'; white='ffffff'; violet='8761ec'
mats={}
def color(s):
    return tuple((int(s[i:i+2],16)/255)**2.2 for i in (0,2,4))
def material(s):
    if s in mats:return mats[s]
    m=D.materials.new(s);mats[s]=m;m.use_nodes=True
    n=m.node_tree.nodes;b=n.get('Principled BSDF')
    c=color(s);b.inputs['Base Color'].default_value=(*c,1)
    b.inputs['Roughness'].default_value=.31
    if '!' in s:
        b.inputs['Emission Color'].default_value=(*c,1)
        b.inputs['Emission Strength'].default_value=2.0
    if '+' in s:
        b.inputs['Metallic'].default_value=.65
        b.inputs['Roughness'].default_value=.22
    if '~' in s:
        b.inputs['Transmission Weight'].default_value=.36
        b.inputs['Coat Weight'].default_value=.45
        b.inputs['Roughness'].default_value=.14
    if '.' in s or '/' in s:
        b.inputs['Roughness'].default_value=.68
        noise=n.new('ShaderNodeTexNoise');noise.inputs['Scale'].default_value=68
        links=m.node_tree.links
        if '/' in s:
            uv=n.new('ShaderNodeTexCoord');v=n.new('ShaderNodeVectorMath');v.operation='MULTIPLY'
            v.inputs[1].default_value=(1,28,9)
            links.new(uv.outputs['Generated'],v.inputs[0]);links.new(v.outputs[0],noise.inputs[0])
            noise.inputs['Scale'].default_value=2.5
            ramp=n.new('ShaderNodeValToRGB')
            for e,t in zip(ramp.color_ramp.elements,[.43,1.4]):e.color=(*(x*t for x in c),1)
            links.new(noise.outputs[0],ramp.inputs[0]);links.new(ramp.outputs[0],b.inputs['Base Color'])
        bump=n.new('ShaderNodeBump');bump.inputs['Strength'].default_value=.23;bump.inputs['Distance'].default_value=.016
        links.new(noise.outputs[0],bump.inputs['Height']);links.new(bump.outputs[0],b.inputs['Normal'])
    return m

def obj(data,p,s):
    o=D.objects.new(s,data);scene.collection.objects.link(o);o.location=p
    if s:data.materials.append(material(s))
    return o
def mesh(p,s,verts,faces,r=0,smooth=False):
    d=D.meshes.new(s);d.from_pydata(verts,[],faces);d.update()
    o=obj(d,p,s)
    if smooth or r:
        for f in d.polygons:f.use_smooth=True
    if r:
        b=o.modifiers.new('rolled edges','BEVEL');b.width=r;b.segments=5;b.harden_normals=True
        o.modifiers.new('face normals','WEIGHTED_NORMAL')
    return o
def box(x,y,z,w,d,h,s,r=.025,a=0):
    o=mesh((x,y,z),s,[(i*w/2,j*d/2,k*h/2) for k in (-1,1) for i,j in [(-1,-1),(1,-1),(1,1),(-1,1)]],
        [(3,2,1,0),(4,5,6,7)]+[(i,(i+1)%4,(i+1)%4+4,i+4) for i in range(4)],min(w*.48,d*.48,h*.48,r))
    o.rotation_euler.z=a;return o
def lathe(x,y,z,profile,s,n=48,r=0,closed=False):
    verts=[(u*cos(i*tau/n),u*sin(i*tau/n),v) for u,v in profile for i in range(n)]
    m=len(profile)
    faces=[(j*n+i,j*n+(i+1)%n,(j+1)%m*n+(i+1)%n,(j+1)%m*n+i) for j in range(m if closed else m-1) for i in range(n)]
    if not closed:faces+=[tuple(reversed(range(n))),tuple(range((m-1)*n,m*n))]
    o=mesh((x,y,z),s,verts,faces,r,True)
    if not closed:
        for f in list(o.data.polygons)[-2:]:f.use_smooth=False
    return o
def disc(x,y,z,u,h,s,r=.014,v=None,n=48):
    return lathe(x,y,z,[(u,-h/2),(v or u,h/2)],s,n,min(r,h*.48))
def ball(x,y,z,u,s,v=None,w=None,n=32):
    o=lathe(x,y,z,[(u*cos(i*pi/20), (w or u)*sin(i*pi/20)) for i in range(-10,11)],s,n)
    o.scale.y=(v or u)/u;return o
def ring(x,y,z,u,t,s):
    return lathe(x,y,z,[(u+t*cos(i*pi/6),t*sin(i*pi/6)) for i in range(12)],s,56,closed=True)
def wire(pts,t,s,loop=False):
    d=D.curves.new(s,'CURVE');d.dimensions='3D';d.bevel_depth=t;d.bevel_resolution=3;d.use_fill_caps=True
    l=d.splines.new('POLY');l.points.add(len(pts)-1)
    for a,p in zip(l.points,pts):a.co=(*p,1)
    l.use_cyclic_u=loop
    return obj(d,(0,0,0),s)
def text(x,y,z,body,size,s,front=False):
    d=D.curves.new('type','FONT');d.body=body;d.size=size;d.align_x='CENTER';d.align_y='CENTER';d.extrude=.003
    o=obj(d,(x,y,z),s)
    if front:o.rotation_euler.x=pi/2
    return o
def star(x,y,z,r,s,front=False):
    pts=[]
    for i in range(10):
        q=r*(1 if i%2==0 else .51);a=i*pi/5
        pts.append((x+sin(a)*q,y if front else y+cos(a)*q,z+cos(a)*q if front else z))
    wire(pts,r*.12,s,True)
def clear():
    D.batch_remove(list(scene.objects))
    for lib in (D.meshes,D.curves,D.lights,D.cameras):
        for item in list(lib):
            if item.users==0:lib.remove(item)
    random.seed(314)
def setup(span,z,elev,angle,width,height,samples=10,key='fff1d6',fill='e0edff',power=1):
    def aim(o):o.rotation_euler=(Vector((0,0,z))-o.location).to_track_quat('-Z','Y').to_euler()
    c=D.cameras.new('orthographic');c.type='ORTHO';c.ortho_scale=span*max(1,height/width)
    cam=obj(c,(30*sin(angle),-30*cos(angle),z+30*math.tan(elev*pi/180)),'');aim(cam);scene.camera=cam
    for p,w,r,col in [((-4,-5,7),1020*power,4,key),((4,-2,4),390*power,4,fill),((1,5,4),850*power,3,key)]:
        l=D.lights.new('softbox','AREA');l.energy=w;l.shape='DISK';l.size=r;l.color=color(col);aim(obj(l,p,''))
    world=scene.world;world.use_nodes=True
    bg=world.node_tree.nodes.get('Background');bg.inputs[0].default_value=(*color(fill),1);bg.inputs[1].default_value=.55*power
    scene.render.engine='CYCLES';scene.cycles.samples=samples*2;scene.cycles.use_denoising=False
    scene.cycles.max_bounces=5;scene.render.film_transparent=True
    scene.view_settings.view_transform='AgX';scene.view_settings.look='AgX - Medium High Contrast'
    scene.render.resolution_percentage=100;scene.render.resolution_x=width;scene.render.resolution_y=height
    scene.render.image_settings.file_format='PNG';scene.render.image_settings.color_mode='RGBA'
def render(name):
    scene.render.filepath=str(out/(name+'.png'));bpy.ops.render.render(write_still=True)
