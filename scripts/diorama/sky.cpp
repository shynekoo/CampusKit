// SPDX-License-Identifier: MPL-2.0
// Cloud plate baker. Sample a 3D density field along the view ray and
// estimate optical depth towards the key light for each occupied cell.
#include <algorithm>
#include <cmath>
#include <fstream>
#include <string>
#include <vector>
using namespace std;
struct RGB{
    float r,g,b;
    RGB(int n=0):r(n>>16),g(n>>8&255),b(n&255){}
    RGB(float r,float g,float b):r(r),g(g),b(b){}
    RGB operator+(RGB o)const{return {r+o.r,g+o.g,b+o.b};}
    RGB operator*(float s)const{return {r*s,g*s,b*s};}
};
float sat(float a){return clamp(a,0.f,1.f);}
float soft(float a){a=sat(a);return a*a*(3-2*a);}
template<class T>T blend(T a,T b,float t){return a*(1-t)+b*t;}
float fieldHash(int x,int y,int z){
    unsigned v=x*31231213u+y*29183171u+z*7997327u;
    v=(v^(v>>16))*0x45d9f3bu;v=(v^(v>>16))*0x45d9f3bu;
    return (v^(v>>16))*(1.f/4294967296.f);
}
float noise(float x,float y,float z){
    int i=floor(x),j=floor(y),k=floor(z);
    float u=soft(x-i),v=soft(y-j),w=soft(z-k);
    auto line=[&](int a,int b){return blend(fieldHash(i,a,b),fieldHash(i+1,a,b),u);};
    return blend(blend(line(j,k),line(j+1,k),v),blend(line(j,k+1),line(j+1,k+1),v),w);
}
float fb(float x,float y,float z){
    return noise(x,y,z)*.55+noise(x*2.1,y*2.1,z*2.1)*.265+noise(x*4.5,y*4.5,z*4.5)*.12+
        noise(x*10,y*10,z*10)*.05+noise(x*22,y*22,z*22)*.015;
}
struct Sky{RGB zenith,horizon,base,light,shadow,disc;float sun;};
Sky sky[]={
    {0x73bbdd,0xffdeb9,0xefa195,0xfff9df,0xecadac,0xfffcd5,.175},
    {0x258cde,0xbdefff,0x4aa9e4,0xffffff,0x82c5f9,0xfffee3,.133},
    {0x675099,0xffaf73,0x9266a2,0xffc692,0xa35f8a,0xffecac,.206},
    {0x0c133e,0x5d63ad,0x141f55,0x899ee2,0x172553,0xfff7d1,.142},
    {0x75bbec,0xffeff4,0xf5aac4,0xfff9f5,0xe7b4d4,0xfffae0,.144},
    {0x678bb4,0xf2faff,0x83b2db,0xffffff,0x93b6db,0xffecd3,.167}};
constexpr int W=900,H=1800;
RGB sample(float u,float v,int k){
    auto s=sky[k];
    RGB col=blend(s.zenith,s.horizon,soft(v*3.4f));
    if(v>.31)col=blend(col,s.base,soft((v-.31)*1.63));
    float d=hypot(u-.223f,2*(v-s.sun));
    if(k==3){
        float n=fb(u*5,v*8,79);
        col=col+RGB(0xa18edf)*(n*exp(-32*pow(u*.39+v-.416,2)));
    }
    col=blend(col,s.disc,.48f*exp(-d*7));
    col=blend(col,s.disc,soft((.062f-d)*700));
    if(v>.18 && v<.435){
        for(int i=0;i<4;i++){
            float h=.291+i*.023-.129*fb(u*5+i,.4,27+i);
            col=blend(col,blend(s.shadow,s.zenith,.25f),soft((v-h)*634)*(.14+i*.045)*soft((.433-v)*12));
        }
        int b=int(u*77);
        float h=.334-fieldHash(b,1,k)*.049;
        if(v>h && abs(u*77-b-.5)<.44)
            col=blend(col,s.shadow,.35f*soft((.39-v)*22));
    }
    float cloud=.25*soft((v-.25)*20)+.16*soft((v-.68)*9)+.28*pow(abs(2*u-1),2);
    cloud+=.08*sin(v*17+.5*k)+.09*soft((v-.84)*9);
    if(v<.23)cloud*=.7;
    float X=u*4+31*k,Y=v*10.7f;
    auto density=[&](float x,float y,float z){
        return sat(6*(fb(x,y,z)-.839+cloud*.79-.088*(z-1.56)*(z-1.56)));
    };
    float trans=1;
    RGB result;
    for(int j=0;j<39 && trans>.012;j++){
        float z=(j+fieldHash(int(u*W),int(v*H),8))*.084f;
        float a=density(X,Y,z);
        if(a<=0)continue;
        float shade=0;
        for(float t:{.065f,.19f,.41f,.76f})shade+=density(X-t*.61,Y-t,z+t*.4);
        float light=.08+.92*exp(-.55*shade);
        RGB c=blend(s.shadow,s.light,light);
        float opacity=a*.46;
        result=result+c*(opacity*trans);
        trans*=1-opacity;
    }
    return result+col*trans;
}
int main(int argc,char**argv){
    for(int k=0;k<6;k++){
        vector<unsigned char> data(W*H*3);
        #pragma omp parallel for schedule(dynamic,2)
        for(int j=0;j<H;j++)for(int i=0;i<W;i++){
            RGB c=sample(float(i)/W,float(j)/H,k);
            int p=(j*W+i)*3;
            for(float v:{c.r,c.g,c.b})data[p++]=min(255.f,v+fieldHash(i,j,k));
        }
        ofstream f(string(argv[1])+"/sky"+to_string(k)+".ppm",ios::binary);
        f<<"P6\n"<<W<<" "<<H<<"\n255\n";f.write((char*)data.data(),data.size());
    }
}
