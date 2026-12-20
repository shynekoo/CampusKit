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

def chess_piece(enamel):
    # Turned Staunton pawn, weighted base and rolled collar.
    lathe(0,0,0,[(.363,0),(.415,.033),(.445,.079),(.445,.123),
        (.426,.157),(.374,.183),(.363,.206),(.373,.238),(.356,.27),
        (.294,.313),(.246,.372),(.193,.49),(.158,.634),(.15,.777),
        (.166,.842),(.235,.898),(.285,.926),(.293,.957),(.273,.99),
        (.191,1.019),(.154,1.074)],enamel,80)
    ring(0,0,.187,.372,.014,'cc984e+')
    ring(0,0,.904,.243,.012,'cc984e+')
    ball(0,0,1.297,.321,enamel,n=64)

def pawn(state): chess_piece('172035')
def ivory(state): chess_piece('fff5db')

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

for name,build in [('pawn',pawn),('ivory',ivory),('robot',robot)]:
    for i in range(20):
        clear();build(max(0,i-15))
        setup(2.1,.807,15,(-.37 if i>=16 else -.37+i*tau/16),320,320,9)
        render('%s%02d'%(name,i))

# Rotate the actual meshes about a point near the centre of mass.
# A separate, smaller sheet avoids inflating the gallery's memory footprint.
from mathutils import Matrix
for name,build in [('pawn',pawn),('ivory',ivory),('robot',robot)]:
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
