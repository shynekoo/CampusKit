# SPDX-License-Identifier: MPL-2.0
import sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).parent))
from studio import *

# Each playable top has unit half-width, origin at the surface.
def slab(z,h,c,w=2,r=.07):
    return box(0,0,z-h/2,w,w,h,c,r)
def lid(c,h=.12):
    disc(0,0,-h/2,1,h,c,.035)
def pad(i):
    if i in (0,1):
        for j,col in enumerate(([teal,red,'435fbc'] if not i else ['e8a04a'])):
            z=-j*.32
            slab(z,.06,col+'.')
            slab(z-.06,.20,milk+'.',1.9)
            for k in range(3):slab(z-.113-k*.05,.008,'debd8c',1.91)
            slab(z-.26,.06,col+'.')
            box(-.94,0,z-.16,.13,2,.31,col)
            box(.44,-.93,z-.126,.16,.42,.025,gold if j!=1 else blue)
            text(-.1,-.962,z-.165,['PHYSICS','DESIGN','MATH'][j],.115,navy,True)
        if i:
            box(.06,0,.001,1.72,1.87,.015,milk)
            for j in range(9):
                y=.73-j*.175
                ring(-.91,y,-.132,.197,.028,navy+'+').rotation_euler.x=pi/2
                box(.08,y,.013,1.47,.008,.007,'7eb8ce')
                if j in (1,3,4,7):wire([(-.55+k*.022,y+.05+.045*sin(k*1.4),.021) for k in range(28+j)],.012,teal)
            star(.5,.34,.02,.235,red)
        else:
            text(.1,.371,.002,'PHYSICS',.31,milk)
            text(.1,.09,.002,'KEXIN    /    VOL. 01',.115,gold)
            for a in (-.5,.5):
                ring(.1,-.44,.004,.385,.013,milk).scale.y=.46
                list(scene.objects)[-1].rotation_euler.z=a
            disc(.1,-.44,.012,.09,.018,gold)
            box(-.79,0,0,.036,1.88,.012,gold)
    elif i==2:
        slab(0,.6,mint+'+',r=.19);slab(-.18,.046,navy)
        box(0,-1,-.23,.41,.11,.23,gold+'+',.045)
        for k in (-1,1):disc(.72*k,.72,-.01,.045,.03,milk)
        star(-.36,.28,.02,.316,milk)
        text(.23,-.34,.018,'KX',.48,navy)
    elif i==3:
        slab(0,.72,'ffd0c8.',r=.134)
        box(-.24,0,-.36,1.56,2.02,.731,blue+'.',.06)
        box(.39,0,-.36,.075,2.03,.74,white)
        text(-.25,.08,.013,'SOFT',.36,milk);text(-.25,-.34,.014,'ERASER',.17,milk)
    elif i==4:
        slab(-.016,1.82,coal,1.96,.095)
        for j in range(3):
            for k in range(3):
                a=(j-1)*.655;b=(k-1)*.655
                for side,p in enumerate([(a,b,-.025),(a,-.986,-.323-k*.603),(.986,a,-.323-k*.603)]):
                    box(*p,*[(.62,.62,.083),(.62,.08,.563),(.08,.62,.563)][side],random.choice((gold,white,red,mint,blue)),.04)
    elif i==5:
        slab(0,.18,'e7a469/',r=.083)
        for x in (-.8,.8):
            for y in (-.8,.8):
                disc(x,y,-.71,.078,1.16,navy+'+');disc(x,y,-1.23,.09,.16,coal)
            box(x,0,-1.11,.09,1.6,.09,navy+'+')
        box(0,0,-.41,1.8,1.68,.436,'a75b32/')
        box(0,-.873,-.38,.34,.13,.066,gold+'+')
        for x in (-.76,.76):disc(x,.76,0,.038,.01,coal)
    elif i==6:
        for j in range(4):slab(-j*.109,.107,[blue,white,mint,navy][j])
        box(-.525,0,.002,.56,.49,.021,gold+'+')
        for y in [-.105,.105]:box(-.53,y,.016,.51,.013,.012,wood)
        text(.13,.5,.014,'CAMPUS',.289,white)
        for j in range(6):box(.06+j*.125,0,.006,.1,.6 if j==2 else .4,.018,mint)
        text(.02,-.57,.008,'2026   0816   001',.168,milk)
    elif i==7:
        slab(0,1.21,'d79557.',r=.052)
        box(0,0,-.6,.417,2.006,1.22,'ffbf67')
        box(0,0,0,.011,1.97,.03,wood)
        box(.525,-.29,.005,.653,.857,.016,milk)
        text(.53,-.123,.023,'KX',.244,navy)
        for k in range(14):box(.29+k*.036,-.49,.021,random.uniform(.01,.032),.211,.013,coal)
        for x in (-.73,-.492):text(x,-1.012,-.42,'^',.32,ink,True)
    elif i==8:
        # Key switch
        slab(-.44,.36,coal,r=.12);slab(-.51,.09,mint+'!')
        slab(0,.474,'ffd34b',r=.15)
        text(0,0,.008,'K',.94,navy)
        for x in (-.65,.65):box(x,-.981,-.29,.16,.04,.076,white)
    elif i==9:
        slab(0,.65,'544bae',r=.19)
        slab(-.33,.07,coal)
        for y in (-.25,.25):box(-.48,y,.01,.23,.12,.03,coal)
        for a in (0,pi/2):box(-.47,.15,.034,.49,.146,.065,navy,.022,a)
        for j,c in enumerate([red,blue,mint,gold]):
            disc(.5+.203*cos(j*pi/2),.15+.203*sin(j*pi/2),.034,.092,.078,c)
        for k in (-1,1):
            disc(.324*k,-.46,.006,.183,.05,ink);disc(.324*k,-.46,.076,.14,.116,navy)
            ring(.324*k,-.46,.133,.104,.009,milk)
    elif i==10:
        slab(0,.167,'58b8c8');slab(-.16,1.1,'ffcb89',1.83)
        slab(-1.253,.132,milk)
        for j in range(5):
            for k in range(2):
                z=-.463-k*.495
                box((j-2)*.341,-.921,z,.231,.066,.315,navy)
                box(.926,(j-2)*.341,z,.063,.237,.32,teal)
        for z in (-.204,-.724):slab(z,.06,milk,1.91)
        text(0,.09,.002,'KX',.64,milk)
    elif i==11:
        slab(0,1.12,'eb6843',r=.19)
        slab(-.51,.08,navy)
        for j in range(7):box((j-3)*.216,0,.006,.062,1.53,.024,'ff9855')
        for k in (-1,1):
            for l in (-1,1):ball(.723*k,.83*l,-1.135,.105,navy)
            box(.33*k,-1,-.54,.184,.096,.245,gold+'+')
        box(0,-1,-.33,.741,.13,.092,navy)
    elif i in (12,13,14):
        c=['edbb78~','703829','ee4936'][i-12]
        disc(0,0,-.873,.696,1.493,c,.039,.907)
        lid(milk if i==12 else navy if i==13 else gold,.186)
        ring(0,0,-.012,.838,.025,white)
        if i==12:
            for k in range(32):
                a=k*tau/16
                ball(.72*cos(a),.72*sin(a),-1.48+.148*(k//16),.092,'381f36')
        else:
            disc(0,0,-.916,.78,.767,'cd884e.' if i==13 else gold,.014,.872)
        disc(0,-.815,-.864,.309,.046,teal if i!=14 else red).rotation_euler.x=pi/2
        text(0,-.85,-.857,['TEA','KX','HOT'][i-12],.187,white,True)
        text(0,0,.003,['O O O','COFFEE','NOODLES'][i-12],.27,navy if i!=13 else milk)
    elif i==15:
        disc(0,0,-1.39,.734,.17,navy+'+')
        wire([(0,0,-1.38),(.54,0,-.9),(0,0,-.54)],.079,teal+'+')
        ball(.54,0,-.9,.127,gold+'+')
        disc(0,0,-.297,.697,.595,gold,.044,1)
        disc(0,0,-.608,.621,.08,'ffed88!')
        ring(0,0,0,.76,.016,milk)
    elif i==16:
        disc(0,0,-.551,.95,1.048,navy)
        lid(coal)
        for j in range(10):ring(0,0,.001,.1+j*.078,.016,teal+'+')
        for j in range(36):
            for k in range(7):ball(.948*cos(j*tau/36),.948*sin(j*tau/36),-.245-k*.1,.039,coal)
        ring(0,0,-.149,.96,.025,mint+'!')
    elif i==17:
        disc(0,0,-.356,1,.712,red,.07)
        disc(0,0,-.012,.904,.044,milk)
        for j in range(12):
            a=j*pi/6
            box(.761*sin(a),.761*cos(a),.018,.038,.14,.026,navy,.005,-a)
        for a in (-.73,1.23):wire([(0,0,.036),(.56*sin(a),.56*cos(a),.036)],.033,navy)
        disc(0,0,.044,.083,.065,gold)
        for x in (-.61,.61):ball(x,.785,-.396,.301,gold+'+',.32,.216)
    elif i==18:
        ball(0,0,-.874,.956,'f87421.',w=.933)
        for a in (0,pi/2):
            ring(0,0,-.874,.942,.022,coal).rotation_euler=(pi/2,0,a)
        for k in (-1,1):ring(0,0,-.874+.44*k,.84,.024,coal)
        lid('ffa03d~');ring(0,0,0,.834,.019,coal)
    elif i==19:
        disc(0,0,-.656,.63,1.225,'fc8765',.062,.962)
        lid('b37345')
        ring(0,0,-.063,.921,.08,milk)
        for j in range(13):
            a=tau*j/13
            ball(.861*cos(a),.861*sin(a),-.203,.128,[mint,'a1d33f',teal][j%3],.135,.315).rotation_euler=(.56,0,a+pi/2)
        for j in range(7):disc(.745*cos(j),.745*sin(j),.004,.091,.02,mint)
    elif i==20:
        for x in (-.534,.534):
            for y in (-.534,.534):
                wire([(x+.267*cos(j*.26),y+.267*sin(j*.26),-1.02+j*.0065) for j in range(131)],.047,gold+'+')
        slab(-1.02,.19,navy);slab(0,.193,red)
        for y in (-.34,.12):wire([(-.49,y,.015),(0,y+.296,.015),(.49,y,.015)],.071,milk)
    elif i==21:
        slab(-.077,.866,'5bdcff~',1.94,.138);slab(0,.23,'a3f5ff~',r=.107)
        for j in range(6):
            a=j*pi/3
            wire([(0,0,.013),(.697*cos(a),.697*sin(a),.013)],.024,white+'!')
            for k in (-1,1):wire([(.412*cos(a),.412*sin(a),.013),(.646*cos(a+k*.288),.646*sin(a+k*.288),.013)],.021,white)
        for j in range(11):disc(.166*j-.835,-.906,-.632,.014,.7+random.random()*.55,'96fcff~',0,.103,5)
    elif i==22:
        slab(0,.875,'f9b786.',r=.092);slab(-.278,.076,red)
        for j in range(7):
            a=tau*j/7
            wire([((.242+.144*k)*cos(a+.085*(-1)**k),(.242+.144*k)*sin(a+.085*(-1)**k),.008) for k in range(6)],.018,wood)
        text(0,0,.009,'!',.481,red)
    elif i in (23,25):
        slab(0,.202,mint if i==23 else violet)
        disc(0,0,-.463,.658,.589,navy+'+')
        for z in (-.29,-.54,-.701):ring(0,0,z,.682,.038,ice+'!')
        if i==23:
            for x in (-.619,.619):
                box(x,0,-.516,.398,2,.57,coal,.165)
                for j in range(9):box(x,(j-4)*.227,-.79,.41,.096,.061,gold)
            text(0,0,.011,'<   >',.727,white)
        else:
            ring(0,0,.012,.669,.045,milk)
            for j in range(4):disc(.67*cos(j*pi/2),.67*sin(j*pi/2),.014,.1,.035,gold)
    elif i==24:
        disc(0,0,-.342,.732,.685,navy+'+',.056,1)
        for j in range(8):
            ring(0,0,.005-j*.004,.941-j*.107,.032 if j%2==0 else .016,ice+'!' if j%2==0 else violet+'!')
        for j in range(3):ring(0,0,-.274-j*.165,.919-j*.061,.034,violet+'!')
    elif i==26:
        slab(0,.782,'bf9cff~',r=.152)
        for j in range(7):ball((j-3)*.26,-.823,-.736,.159,'ac78ff~')
        for x in (-.26,.26):ball(x,-.99,-.391,.091,navy,.05,.146)
        star(0,0,.025,.417,milk)
    elif i==27:
        lid('ed4586.');ring(0,0,-.054,.945,.074,gold)
        for j in range(17):
            a=tau*j/17
            disc(.863*sin(a),.863*cos(a),-.356,.037,.628,navy+'+')
        ring(0,0,-.634,.868,.049,navy)
        ring(0,0,0,.52,.017,milk)

for j in range(40):
    clear();pad(j if j<28 else 25)
    # Projection centre is exactly 0.36 of the frame from the top.
    setup(3.4,-.594,37,pi/4+(j-27)*pi/26 if j>=28 else pi/4,448,448,10)
    render('pad%02d'%j)
