# SPDX-License-Identifier: MPL-2.0
import sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).parent))
from studio import *

def face(y,z,state,robot=False):
    for k in (-1,1):
        x=k*.175
        c='6ffaff!' if robot else coal
        if state in (1,2,3,4):
            wire([(x+i*.015,y,z+(.05-i*i*.003)*(1 if state==2 else -1 if state==3 else 0)+(.015*k*i if state==1 else 0)) for i in range(-4,5)],.025,c)
        else:
            ball(x,y+(0 if robot else .029),z,.048,c,.028,.093 if robot else .069)
            if not robot:ball(x-.012,y+.004,z+.024,.017,white+'!')
        ball(k*.27,y+(.01 if robot else .086),z-.095,.055,pink+'!' if robot else pink,.024,.022)
    if not robot:
        wire([(i*.011,y-.016,z-.065+.002*i*i) for i in range(-4,5)],.012,coal)

def pawn(state):
    # Celadon porcelain, navy enamel plinth, school scarf and a gold sprout pin.
    lathe(0,0,0,[(.28,0),(.36,.03),(.385,.09),(.38,.14),(.35,.2),(.283,.34),(.23,.53),(.235,.65),(.3,.75)],navy)
    ring(0,0,.115,.375,.018,gold+'+')
    ring(0,0,.2,.34,.014,mint)
    star(0,-.307,.327,.084,gold+'+',True)
    ball(0,0,.96,.446,milk,.432,.439)
    face(-.42,.994,state)
    for i in range(2):ring(0,0,.615+i*.069,.287,.073,red if not i else 'fe713c')
    for i in range(2):
        box(.322+i*.11,-.16,.5+i*.064,.14,.09,.36,red,.043).rotation_euler.y=-.36-i*.42
    ball(.29,-.246,.639,.092,gold+'+')
    disc(0,0,1.34,.23,.068,teal)
    wire([(0,0,1.36),(.012,0,1.52)],.018,teal)
    for k in (-1,1):ball(k*.11,0,1.52,.145,mint if k<0 else 'a4df4b',.088,.064).rotation_euler.y=-k*.52

def robot(state):
    for k in (-1,1):
        disc(k*.187,0,.25,.089,.29,navy+'+')
        box(k*.187,-.042,.124,.274,.43,.23,milk,.099)
        box(k*.187,-.042,.05,.28,.427,.08,teal,.039)
        ball(k*.36,0,.51,.117,navy+'+')
        z=.385+(.27 if state==2 else .045 if state==1 else 0)
        ball(k*.444,-.025,z,.134,gold,.144,.197).rotation_euler.y=-k*.45
        ball(k*.48,-.04,z-.113,.102,navy+'+')
    box(0,0,.486,.647,.486,.52,milk,.178)
    box(0,.265,.54,.56,.24,.49,red,.082)
    for k in (-1,1):disc(.162*k,.26,.292,.082,.12,coal+'+')
    for d,r,s in [(-.242,.137,navy),(-.274,.101,mint+'!'),(-.288,.057,white+'!')]:
        disc(0,d,.49,r,.036,s).rotation_euler.x=pi/2
    disc(0,0,.75,.185,.2,ink+'+')
    box(0,0,1.082,1,.743,.716,milk,.236)
    box(0,-.268,1.092,.897,.292,.559,coal,.14)
    face(-.418,1.116,state,True)
    for k in (-1,1):
        for x,r,s in [(.49,.196,navy+'+'),(.54,.165,gold),(.59,.093,milk)]:
            disc(k*x,0,1.07,r,.076,s).rotation_euler.y=pi/2
    disc(0,0,1.452,.106,.091,gold)
    wire([(0,0,1.46),(.085,0,1.612)],.023,ink)
    ball(.085,0,1.61,.073,'59ffdc!')
    text(0,.02,1.446,'KX',.095,navy)

def cat(state):
    for k in (-1,1):
        ball(.17*k,-.1,.119,.134,milk,.19,.12)
        disc(.31*k,0,1.395,.196,.45,'f09332',.045,.024).rotation_euler.y=.24*k
        disc(.32*k,-.087,1.395,.112,.27,pink,.015,.012).rotation_euler.y=.24*k
    wire([(.3+.28*cos(i*.1-1.4),.22,.56+.39*sin(i*.1-1.4)) for i in range(22)],.089,'ef802e')
    ball(0,0,.475,.357,'ed8233',.299,.414)
    ball(0,-.2,.462,.243,milk,.134,.283)
    ball(0,0,1,.502,'f89338',.428,.449)
    for k in (-1,1):
        ball(k*.1,-.35,.91,.17,milk,.078,.143)
        ball(.318*k,-.142,.461,.106,'ffb659',.104,.205)
        for j in range(2):wire([(.27*k,-.35,.96-j*.05),(.57*k,-.32,.99-.12*j)],.01,coal)
    face(-.428,1.022,state)
    for k in range(-1,2):ball(.11*k,-.299,1.296,.038,'a34526',.03,.106).rotation_euler.x=-.83
    ring(0,0,.664,.307,.046,teal)
    ball(0,-.34,.624,.085,gold+'+')

for name,build in [('pawn',pawn),('robot',robot),('cat',cat)]:
    for i in range(20):
        clear();build(max(0,i-15))
        setup(2.1,.807,15,(-.37 if i>=16 else -.37+i*tau/16),320,320,9)
        render('%s%02d'%(name,i))

# Rotate the actual meshes about a point near the centre of mass.
# A separate, smaller sheet avoids inflating the gallery's memory footprint.
from mathutils import Matrix
for name,build in [('pawn',pawn),('robot',robot)]:
    for i in range(16):
        clear();build(2 if i>11 else 0)
        bpy.context.view_layer.update()
        a=tau*i/16
        pivot=Vector((0,0,.802))
        transform=Matrix.Translation(pivot) @ Matrix.Rotation(-a,4,'Y') @ Matrix.Translation(-pivot)
        for piece in list(scene.objects):
            piece.matrix_world=transform @ piece.matrix_world
        setup(2.1,.807,15,-.37+.32*sin(a),208,208,9)
        render('flip%s%02d'%(name,i))
