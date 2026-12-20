# SPDX-License-Identifier: MPL-2.0
"""Six small campus districts, built around a common cliff shelf."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).parent))
from studio import *
from random import uniform as rnd,choice

def tree(x,y,h):
    disc(x,y,h*.27,.062,h*.54,wood,0,.035,9)
    if snow or (i==1 and x<0):
        for j in range(3):
            z=h*(.48+j*.194)
            disc(x,y,z,h*(.303-j*.056),h*.44,teal,.013,.018,12)
            if snow:disc(x,y,z+h*.053,h*(.275-j*.052),h*.374,white,.03,.035,12)
    else:
        for k in range(6):
            a=k*tau/5
            ball(x+(.16 if k<5 else 0)*h*cos(a),y+.152*h*sin(a),(.72 if k<5 else .897)*h,
                 h*rnd(.166,.235),choice(foliage),w=h*.261,n=12)
def college(x,y,w,floors,label):
    h=.53*floors+.15
    box(x,y,h*.5,w,1.47,h,wall,.054)
    for j in range(floors):
        z=.396+j*.53
        for k in range(int(w*2.5)):
            a=x-w/2+.28+k*.392
            box(a,y-.747,z,.241,.064,.328,window(),.013)
            box(a,y-.79,z-.165,.298,.09,.034,milk)
        for k in (-1,0,1):box(x+w/2,y+.432*k,z,.032,.237,.322,window(),.01)
        box(x,y,z+.235,w+.09,1.56,.069,milk)
    box(x,y,h+.048,w+.234,1.71,.144,roof,.039)
    box(x-.43,y+.14,h+.21,.577,.68,.255,milk)
    for k in range(5):box(x-.43,y-.156+k*.146,h+.34,.534,.041,.022,navy)
    box(x,y-.863,.342,.776,.27,.68,navy)
    box(x,y-1,.75,1.14,.649,.104,roof)
    for k in (-1,1):disc(x+.42*k,y-1.163,.364,.046,.712,milk)
    text(x,y-.803,h-.086,label,.221,navy,True)
    if snow:box(x,y,h+.137,w+.244,1.715,.094,white,.044)
def window():return choice(['ffc767!','ffe1a1!',navy,navy,teal]) if i in (2,3,5) else '387595+'
def clock(x,y):
    box(x,y,1.51,.943,.986,3.02,wall)
    for z in (.192,2.01,2.267,3.018):box(x,y,z,1.09,1.112,.102,milk)
    for j in range(4):box(x,y-.51,.46+j*.41,.491,.054,.258,window())
    for d,c in ((.342,navy),(.296,milk)):
        disc(x,y-.57+d*.1,2.635,d,.076,c).rotation_euler.x=pi/2
    wire([(x-.16,y-.61,2.742),(x,y-.61,2.635),(x+.116,y-.61,2.791)],.019,coal)
    disc(x,y,3.414,.941,.738,roof,.025,.041,4).rotation_euler.z=pi/4
    disc(x,y,3.94,.021,.43,gold)
    box(x+.21,y,4.027,.426,.035,.247,red)

def ground():
    disc(0,0,-.412,3.952,.61,'975c48.',.163,4.17,17)
    disc(0,0,-.132,4.2,.248,'f5fcff' if snow else grass,.086,4.16,27)
    for j in range(23):
        a=j*tau/23
        h=rnd(.87,2.16)
        disc(3.17*cos(a),3.17*sin(a),-.5-h/2,.197,h,choice(['686086.','986c6c.','796680.','676388.']),.066,.851,6)
        if j%3==1:
            wire([(4.09*cos(a),4.09*sin(a),-.1),(4.112*cos(a),4.112*sin(a),-1.44)],.026,teal)
            for k in range(6):ball((4.12+.072*(-1)**k)*cos(a),4.15*sin(a),-.289-k*.187,.091,choice(foliage),w=.134,n=9)
    disc(0,0,-1.66,.54,2.148,'716181.',.211,3.64,11)
    for j in range(34):
        a=j*tau/34
        if abs(cos(a))<.12 or sin(a)<-.923:continue
        x,y=3.72*cos(a),3.72*sin(a)
        if j%3!=0:tree(x,y,rnd(.62,1.34))
        ball(x,y,.112,.298,choice(foliage),w=.225,n=12)
        for k in range(4):ball(x+rnd(-.221,.221),y-.19,.25,.063,choice([milk,red,pink,gold]),n=8)
    for j in range(8):
        x=.794+j*.107
        wire([(x,-3.331,.023),(x,-3.992,.021),(x,-4.19,-.14),(x,-4.21,-rnd(1.3,2.72))],.077,choice(['57ddef~','5bd1eb','acfcff']))
    for k in (-1,1):
        for j in range(2):
            x,y=k*(1.92+j*.87),-2.09+j*.66
            disc(x,y,.467,.035,.947,navy)
            ball(x,y,.957,.128,'ffbc50!' if i in (2,3,5) else milk)
            disc(x,y,1.099,.141,.085,navy,.01,.035)
        for x in (k*1.575,k*1.02):box(x,-2.692,.126,.056,.329,.272,teal)
        for j in range(3):box(k*1.309,-2.81+j*.116,.286,.811,.094,.073,wood)
    for k in range(3):
        x=-2.2+.33*k
        for j in (-1,1):ring(x,-1.618+j*.225,.151,.152,.019,navy).rotation_euler.y=pi/2
        wire([(x,-1.84,.15),(x,-1.73,.411),(x,-1.39,.15),(x,-1.573,.46)],.024,red)

def field():
    for j in range(5):
        r=1.33-j*.104
        box(-.64,-.294,.041+j*.009,2*r+1.98,r*2,.049,red)
        for k in (-1,1):disc(-.64+k*.99,-.294,.044+j*.009,r,.055,red)
        wire([(-.64+(1 if cos(a*.0628)>0 else -1)*.99+r*cos(a*.0628),-.294+r*sin(a*.0628),.119) for a in range(100)],.013,milk,True)
    box(-.64,-.294,.106,3.491,1.728,.08,'69bb5b')
    ring(-.64,-.294,.151,.388,.015,white)
    box(-.64,-.294,.146,.023,1.643,.016,white)
    for k in (-1,1):
        x=-.64+1.637*k
        wire([(x,-.68,.15),(x,-.68,.56),(x,.09,.56),(x,.09,.15)],.031,white)
    box(2.43,.01,.036,1.298,2.56,.059,'428cc0')
    ring(2.43,.01,.071,.326,.018,milk)
    for k in (-1,1):
        box(2.43,1.21*k,.424,.045,.045,.858,milk)
        box(2.43,1.21*k,.869,.56,.047,.365,white)
        ring(2.43,1.06*k,.76,.133,.024,red)

for i in range(6):
    clear();snow=i==5
    wall=['ffd994',milk,'f78758','939fd2','ffc792','faa977'][i]
    roof=[red,'358696','824860',navy,'cd5563',white][i]
    grass=['95d965','70d382','e7b452','317d75','9cd97d',white][i]
    foliage=[['81bf44','c4dc55','4ab773'],[teal,'49b972','a2cf36'],[red,gold,'fe762b'],['326891','2c9896','62d8ad'],['ff8db4','ffd2dd','ef749c'],[white]][i]
    ground()
    box(0,-2.02,.002,1.302,4.185,.036,milk)
    box(0,-1.907,.002,6.21,.442,.038,milk)
    if i==1:
        college(0,2.21,4.121,2,'KEXIN');field()
    else:
        college(-.704,1.436,4.312,3 if i!=3 else 5,['KEXIN','','LIBRARY','RESIDENCE','ARTS','KEXIN'][i])
        if i in (0,2,4):clock(-1.198,.421)
        college(2.19,1.058,1.451,2 if i!=3 else 4,'KX')
        if i in (0,4):
            for k in (-1,1):
                for x in (.843,1.14):box(k*x,-1.863,.672,.168,.35,1.314,'a44236')
                tree(2.59*k,-.613,1.72)
            box(0,-1.86,1.411,3.086,.493,.312,wall)
            box(0,-1.86,1.615,3.289,.576,.103,roof)
            text(0,-2.121,1.436,'K E X I N',.222,navy,True)
        else:
            for k,name in enumerate(('MART','CAFE','POST')):
                x=-2.826+k*1.084
                box(x,-.67,.46,1.055,.911,.898,wall)
                box(x,-1.13,.426,.836,.035,.564,navy)
                for l in range(7):box(x-.444+.15*l,-1.14,.842,.15,.402,.09,white if l%2 else roof)
                text(x,-1.183,.533,name,.19,milk,True)
            ball(1.793,-1.041,.021,1.274,'aff7fc~' if snow else '35c5e5~',.771,.054)
            for k in range(11):box(rnd(1.15,2.47),rnd(-1.436,-.683),.078,.201,.024,.01,white)
        if snow:
            for r,z in ((.322,.278),(.253,.727)):ball(-.46,-2.545,z,r,white)
            disc(-.46,-2.545,.991,.225,.21,red)
            for k in (-1,1):ball(-.46+k*.084,-2.781,.776,.032,coal)
            ring(-.46,-2.545,.565,.229,.05,red)
    if i==4:
        for j in range(90):ball(rnd(-.65,.65),rnd(-3.85,-.24),.03,.051,choice(foliage),w=.017,n=8)
    setup(10.6,.433,23,.529 if i%2==0 else .344,896,800,10,
          ['ffcd92','fff5d4','ff995a','83a6ff','ffe1d4','ffedc4'][i],
          ['ffdfd3','d8f4ff','ba96ff','7594f1','ffe3ff','caeafe'][i],
          [1.08,1,.84,.245,1.15,1.04][i])
    render('isle%d'%i)

# Smaller satellites cross the camera path as a district scrolls past.
for i in range(6):
    clear()
    snow=i==5
    wall=['ffd994',milk,'f78758','939fd2','ffc792','faa977'][i]
    roof=[red,'358696','824860',navy,'cd5563',white][i]
    grass=['95d965','70d382','e7b452','317d75','9cd97d',white][i]
    foliage=[['81bf44','c4dc55'],[teal,'49b972'],[red,gold],['326891','62d8ad'],['ff8db4','ffd2dd'],[white]][i]
    ground()
    if i in (0,3,5):
        field()
        for x in (-1.69,.13,1.63):tree(x,1.85,2)
    else:
        college(-1.615,1.109,2.29,2,'LAB')
        clock(1.12,.52)
        ball(.7,-1.22,.008,1.73,'3dc9e6~',.788,.063)
        for k in range(3):tree(-2.72+k*.78,-.671,1.22+.315*k)
    setup(10.6,.433,31,-.577,512,448,9,
          ['ffcd92','fff5d4','ff995a','83a6ff','ffe1d4','ffedc4'][i],
          ['ffdfd3','d8f4ff','ba96ff','7594f1','ffe3ff','caeafe'][i],
          [1.08,1,.84,.275,1.15,1.04][i])
    render('district%d'%i)
