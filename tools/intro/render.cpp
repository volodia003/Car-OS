// Offline studio turntable. Coordinates in metres, +Z points towards the nose.
#include <algorithm>
#include <cmath>
#include <vector>
#include <cstdio>
#include <cstdlib>
using namespace std;
constexpr double pi=M_PI;
double sat(double x){return clamp(x,0.,1.);}
double smooth(double x){x=sat(x);return x*x*(3-2*x);}
double sq(double x){return x*x;}
struct V{
 double x=0,y=0,z=0;
 V operator+(V a)const{return {x+a.x,y+a.y,z+a.z};}
 V operator-(V a)const{return {x-a.x,y-a.y,z-a.z};}
 V operator*(double t)const{return {x*t,y*t,z*t};}
 double dot(V a)const{return x*a.x+y*a.y+z*a.z;}
 V cross(V a)const{return {y*a.z-z*a.y,z*a.x-x*a.z,x*a.y-y*a.x};}
 V norm()const{return *this*(1/sqrt(max(1e-20,dot(*this))));}
};
V white{1,1,1},ice{.66,.84,1},red{1,.035,.012};
enum Mat{Shell,Tire,Alloy,Mirror,Black,Spoiler,Roof,Glass};
struct Vertex{V pos,n;};
struct Tri{Vertex a,b,c;Mat mat;};
vector<Tri> mesh;
template<class F> void patch(Mat m,int u,int v,F f,bool flat=false){
 auto vertex=[&](double a,double b){
  double e=.0001;
  V du=f(min(1.,a+e),b)-f(max(0.,a-e),b);
  V dv=f(a,min(1.,b+e))-f(a,max(0.,b-e));
  return Vertex{f(a,b),du.cross(dv).norm()};
 };
 for(int i=0;i<u;i++)for(int j=0;j<v;j++){
  Vertex a=vertex(i/double(u),j/double(v)),b=vertex((i+1.)/u,j/double(v));
  Vertex c=vertex((i+1.)/u,(j+1.)/v),d=vertex(i/double(u),(j+1.)/v);
  if(flat)a.n=b.n=c.n=d.n=(b.pos-a.pos).cross(d.pos-a.pos).norm();
  mesh.push_back({a,b,c,m});mesh.push_back({a,c,d,m});
 }
}
void ell(Mat m,V center,V size){
 patch(m,32,14,[&](double u,double v){
  double a=u*2*pi,b=(v-.5)*pi;
  return center+V{size.x*cos(a)*cos(b),size.y*sin(b),size.z*sin(a)*cos(b)};
 });
}
void rod(Mat m,V a,V b,double r){
 V n=(b-a).norm(),x=n.cross(abs(n.y)<.9?V{0,1,0}:V{1,0,0}).norm(),y=x.cross(n);
 patch(m,10,1,[&](double u,double v){return a+(b-a)*v+x*(r*cos(u*2*pi))+y*(r*sin(u*2*pi));});
}
template<class F> void line(Mat m,int steps,double radius,F f){
 V a=f(0.);for(int i=1;i<=steps;i++){V b=f(double(i)/steps);rod(m,a,b,radius);a=b;}
}
// Cross sections traced on the three orthographic reference elevations.
// Each ring gives the side-view contour, half width, and corresponding front/rear UVs.
struct Ring { double y, nose, tail, width, frontY, frontW, backY, backW; };
const Ring rings[]={
 {510,97,1168,219,1100,245,1077,227},
 {499,47,1188,236,1094,257,1074,241},
 {488,42,1201,241,1082,266,1064,248},
 {474,48,1211,246,1068,270,1051,255},
 {450,46,1222,249,1045,274,1028,260},
 {420,42,1222,251,1012,278,996,264},
 {400,40,1217,253,990,279,974,266},
 {380,46,1216,254,969,280,954,268},
 {359,55,1195,254,946,280,933,268},
 {345,65,1195,252,931,279,915,267},
 {331,86,1195,249,915,276,899,264},
 {318,114,1194,245,901,271,884,261},
 {300,170,1193,238,884,265,866,254},
 {286,247,1191,231,867,258,852,248},
 {268,342,1182,220,845,240,832,239},
 {260,361,1168,214,831,228,822,231},
 {238,399,1146,207,808,220,798,220},
 {210,451,1102,196,777,205,769,207},
 {182,506,1055,185,746,189,739,190},
 {161,552,989,174,723,174,717,175},
 {150,590,963,166,711,163,706,164},
 {142,620,930,154,701,155,697,151},
 {136,657,891,133,696,144,692,132},
 {131,708,843,94,690,110,688,98},
 {129,764,764,0,687,0,685,0}
};
Ring sections[511];
void prepareRings(){
 for(unsigned i=1;i<sizeof(rings)/sizeof(*rings);i++){
  Ring a=rings[i-1],b=rings[i];
  for(int j=b.y;j<=a.y;j++){
   double t=(a.y-j)/(a.y-b.y);
   auto mix=[=](double x,double y){return x+(y-x)*t;};
   sections[j]={double(j),mix(a.nose,b.nose),mix(a.tail,b.tail),mix(a.width,b.width),
     mix(a.frontY,b.frontY),mix(a.frontW,b.frontW),mix(a.backY,b.backY),mix(a.backW,b.backW)};
  }
 }
}
double splitAt(Ring r){return max(630.,(r.nose+r.tail)/2);}
double lengthAt(Ring r,int s){return (s>0?splitAt(r)-r.nose:r.tail-splitAt(r))/275;}
void body(){
 prepareRings();
 for(int side:{-1,1}){
  for(int s:{-1,1}){
   // Continuous transverse sections with rounded corners.
   for(int y=129;y<510;y+=3){
    int end=min(y+3,510);
    auto point=[&](Ring r,double t){
     double width=r.width/275, length=lengthAt(r,s);
     double belt=smooth((r.y-226)/97);
     double rx=width*(.23+.085*belt);
     double rz=min(length*.45,(.204+.152*belt));
     double x,z;
     if(t<=1){
      x=t*(width-rx);z=length-.065*t*t;
     }else if(t<2){
      double a=(t-1)*pi/2;
      x=width-rx+rx*sin(a);z=length-.065-rz*(1-cos(a));
     }else{
      z=(3-t)*(length-.065-rz);x=width;
     }
     z+=s*(630-splitAt(r))/275;
     double px=630-s*z*275;
     double tire=min(abs(px-262),abs(px-1009));
     double flare=exp(-sq((sqrt(sq(tire)+sq(r.y-468))-116)/19));
     double door=smooth((px-295)/95)*smooth((1030-px)/95);
     double shoulder=317-(px-620)*.046;
     double crease=.009*exp(-sq((r.y-shoulder)/9))-.008*exp(-sq((r.y-shoulder-14)/12));
     double recess=.011*smooth((r.y-158)/20)*smooth((280-r.y)/14);
     x+=(.022*flare-.016*exp(-sq((r.y-390)/50))+door*crease-recess)*smooth(t-1);
     return V{side*x,(565-r.y)/288,s*z};
    };
    patch(Shell,48,1,[&](double u,double v){
      return point(sections[y],u*3)*(1-v)+point(sections[end],u*3)*v;});
   }
  }
  for(double center:{262.,1009.}){
   auto disk=[&](double x,double radius,double a){
    return V{side*x,(97+radius*cos(a))/288,(630-center+radius*sin(a))/275};};
   auto ring=[&](Mat m,double x0,double r0,double x1,double r1){
    patch(m,80,1,[&](double u,double v){
      return disk(x0+(x1-x0)*v,r0+(r1-r0)*v,2*pi*u);});};
   ring(Tire,.67,97,.873,97);
   ring(Tire,.873,97,.904,91);
   ring(Alloy,.904,91,.911,0);
   ring(Black,.665,104,.665,0);
   ring(Black,.667,105,.93,105);
  }
  rod(Black,{side*.724,.976,.878},{side*.933,1.018,.769},.035);
  ell(Black,{side*.825,.99,.818},{.065,.047,.067});
  rod(Mirror,{side*.75,1.02,.824},{side*.94,1.038,.78},.021);
  patch(Mirror,40,22,[&](double u,double v){
   auto curve=[](double t){return copysign(pow(abs(t),.67),t);};
   double a=2*pi*u,b=pi*(v-.5);
   return V{side*(.958+.098*curve(cos(a)*cos(b))),
            1.058+.062*curve(sin(b))+.007*cos(a),.774+.073*curve(sin(a)*cos(b))};});
  ell(Glass,{side*.952,1.06,.714},{.088,.052,.025});
  ell(Spoiler,{side*.553,1.375,-1.351},{.055,.046,.118});
  // Rolled metal exhaust tips, one either side of the diffuser.
  patch(Spoiler,32,1,[&](double u,double v){
   return V{side*.456+.055*cos(2*pi*u),.249+.055*sin(2*pi*u),-1.947-.126*v};});
  patch(Spoiler,32,1,[&](double u,double v){
   double r=.055-.008*v;
   return V{side*.456+r*cos(2*pi*u),.249+r*sin(2*pi*u),-2.073};});
  ell(Black,{side*.456,.249,-2.068},{.048,.048,.004});
 }
 // ST hatch spoiler, aerial and underside.
 // Rounded trailing lip with a dark underside and swept tips.
 patch(Spoiler,64,28,[](double u,double v){
  double a=2*pi*v, x=(2*u-1)*.656, across=sq(x/.656);
  double chord=.167*(1-.18*across);
  return V{x,1.403-.037*across+.028*sin(a)+.009*cos(a),
           -1.383-chord*cos(a)+.037*across};});
 rod(Black,{0,1.501,-.188},{0,1.765,-.545},.004);
 ell(Black,{0,.234,0},{.828,.107,1.98});
}
constexpr int W=800,H=480,AA=2,X=W*AA,Y=H*AA;
vector<float> depth(X*Y);
vector<V> pixels(X*Y);
V eye,axisX,up,lookDir;
double zoom,bulb,angle,parking;
V project(V p){
 V d=p-eye;
 double z=d.dot(lookDir);
 return {X*.5+zoom*AA*d.dot(axisX)/z,Y*.476-zoom*AA*d.dot(up)/z,z};
}
unsigned char atlas[1254][1254][3];
V tex(double x,double y){
 x=clamp(x,0.,1252.);y=clamp(y,0.,1252.);
 int a=x,b=y;
 auto get=[](int u,int v){
  auto p=atlas[v][u];return V{double(p[0]),double(p[1]),double(p[2])};};
 double dx=x-a,dy=y-b;
 return ((get(a,b)*(1-dx)+get(a+1,b)*dx)*(1-dy)+(get(a,b+1)*(1-dx)+get(a+1,b+1)*dx)*dy)*(1./255);
}
V metalMirror(V p){
 double h=p.y-.10*(abs(p.x)-.958);
 return V{.8,.825,.875}*(.12+.62*smooth((h-1.034)/.009)+.26*exp(-sq((h-1.095)/.022))
      +.44*exp(-sq((h-1.026)/.005)));
}
V shade(Mat m,V p,V n){
 V view=(eye-p).norm();
 n=n.norm();
 if(n.dot(view)<0)n=n*(-1);
 V r=n*(2*n.dot(view))-view;
 double x=r.dot(axisX),y=r.y;
 double strip=exp(-sq((y-.42-.22*x)/.15));
 double px=630-275*p.z,py=565-p.y*288;
 if(m==Alloy)return tex(px,py)*(.87+.16*abs(view.x));
 if(m==Tire)return ice*(.046+.02*cos(py*1.6)+.038*strip);
 if(m==Black)return V{.034,.037,.041};
 if(m==Mirror)return metalMirror(p);
 if(m==Glass)return ice*(.114+.28*strip);
 if(m==Spoiler && p.y<.5)return V{.9,.94,.98}*(.18+.45*strip+.47*abs(n.z));
 if(m==Spoiler)return V{.69,.728,.78}*(.43+.58*sat(.5+n.y)+.11*strip);
 double yy=clamp(py,129.,509.999);
 const Ring& a=sections[int(yy)];
 const Ring& b=sections[int(yy)+1];
 auto mix=[&](double l,double h){return l+(h-l)*(yy-int(yy));};
 double width=max(.0001,mix(a.width,b.width)/275);
 double side=abs(p.x)/max(.001,width);
 int s=p.z>0?1:-1;
 double depth=(s>0 ? px-mix(a.nose,b.nose) : mix(a.tail,b.tail)-px)/275;
 double mixSide=smooth((depth-.081)/.222);
 if(s<0 && py>160 && py<275) mixSide=smooth((depth-.061)/.118);
 // Keep bumper inserts on the end caps; the side UV starts behind them.
 if(py>394 && py<481)mixSide=smooth((depth-.132)/.20);
 double tx=s>0?325+p.x/width*mix(a.frontW,b.frontW):945-p.x/width*mix(a.backW,b.backW);
 double ty=s>0?mix(a.frontY,b.frontY):mix(a.backY,b.backY);
 V front=tex(tx,ty),profile=tex(px,py);
 if(px>=403 && px<=476 && py>239 && py<287) {
  double mask=smooth((px-403)/12)*smooth((476-px)/12)*smooth((py-239)/8)*smooth((287-py)/10);
  profile=profile*(1-mask)+tex(479,py)*mask;
 }
 if(py>393 && py<478 && px<130) {
  double mask=smooth((py-393)/20)*smooth((478-py)/16);
  profile=profile*(1-mask)+tex(137,py)*mask;
 }
 if(py>407 && py<475 && px>1150)profile=tex(1148,py);
 // Avoid painting another pair of tailpipes behind the mesh.
 if(s<0 && ty>1050 && abs(abs(tx-945)-130)<25)
   front=tex(945+(tx>945?1:-1)*98,ty);
 if(s<0 && py>162 && py<222)
   front=front*(1-.33*exp(-sq((py-173)/20)));
 if(s<0 && py>445){
   double clearance=hypot(abs(p.x)-.456,max(0.,p.y-.249));
   double inset=smooth((.086-clearance)/.018);
   front=front*(1-inset)+V{.037,.04,.045}*inset;
 }
 if(py<166 && py>143 && s<0 && abs(p.x)<.7)
   front=front*.4+V{.44,.465,.49};
 if(s<0 && py>170 && py<270){
   auto glow=[](V c){return c+red*(.39*smooth((c.x-c.y-.1)*5));};
   front=glow(front);profile=glow(profile);
 }
 if(py<148) {
  V roof=V{.678,.704,.76}*(1+.19*(1-side)+.05*cos(p.z*4));
  double f=smooth((148-py)/11);
  front=front*(1-f)+roof*f;
  profile=profile*(1-f)+roof*f;
 }
 if(s>0 && py>305 && py<391){
  double dist=sq((abs(tx-325)-199)/24)+sq((ty-921)/20);
  double beam=exp(-dist*1.34);
  front=front+ice*(beam*(bulb*1.28+parking*.16));
  double edge=abs(tx-325);
  if(edge>149 && edge<259)front=front+ice*(parking*.35*exp(-sq((ty-960+.24*(edge-149))/3)));
 }
 V albedo=front*(1-mixSide)+profile*mixSide;
 double sparkle=sq(sat(1-n.dot(view)));
 // Soft boxes fixed to the studio, with lower ambient light along the sills.
 double paint=smooth((albedo.y-.21)/.39);
 double softbox=exp(-sq((r.y-.53-.12*r.z)/.24));
 double fill=.89+.086*smooth((p.y-.18)/.5)+.047*n.y;
 return albedo*fill + V{.96,.98,1}*(paint*(.072*softbox+.026*sparkle)+.018*strip);
}
void draw(const Tri& t){
 V a=project(t.a.pos),b=project(t.b.pos),c=project(t.c.pos);
 V e=b-a,f=c-a;
 double det=e.x*f.y-e.y*f.x;
 if(abs(det)<.00001)return;
 for(int y=max(0,(int)min({a.y,b.y,c.y}));y<=min(Y-1,(int)max({a.y,b.y,c.y}));y++){
 for(int x=max(0,(int)min({a.x,b.x,c.x}));x<=min(X-1,(int)max({a.x,b.x,c.x}));x++){
  double u=((x+.5-a.x)*f.y-(y+.5-a.y)*f.x)/det;
  double v=((y+.5-a.y)*e.x-(x+.5-a.x)*e.y)/det;
  if(u<0||v<0||u+v>1)continue;
  double w=1-u-v;
  int i=y*X+x;
  // Perspective-correct barycentric weights keep door seams and trim continuous.
  double z=1./(w/a.z+u/b.z+v/c.z);
  w*=z/a.z;u*=z/b.z;v*=z/c.z;
  if(depth[i]<=z)continue;
  V p=t.a.pos*w+t.b.pos*u+t.c.pos*v;
  if(t.mat==Shell && p.y<.75 && abs(p.x)>.68){
   double px=630-275*p.z,py=565-p.y*288;
   if(sq(min(abs(px-262),abs(px-1009)))+sq(max(0.,468-py))<sq(104))continue;
  }
  pixels[i]=shade(t.mat,p,t.a.n*w+t.b.n*u+t.c.n*v);
  depth[i]=z;
 }}
}
void frame(double time){
 double t=sat((time-1.04)/3.03);
 angle=147*pi/180*smooth(t);
 double fade=smooth(time/.47);
 parking=smooth((time-.38)/.25);
 bulb=smooth((time-.66)/.225);
 if(getenv("RAY_DARK"))bulb=parking=0;
 double flash=.43*bulb*(1+.37*exp(-sq((time-.92)/.118)))*smooth(1-angle/.99);
 double pitch=.033+.042*smooth(t);
 lookDir=V{-sin(angle)*cos(pitch),-sin(pitch),-cos(angle)*cos(pitch)};
 axisX=V{cos(angle),0,-sin(angle)};
 up=axisX.cross(lookDir);
 eye=V{0,.765,0}-lookDir*15.8;
 zoom=15.8*(135+50*pow(cos(angle),4)+5*smooth((time-3.59)/.98));
 fill(depth.begin(),depth.end(),100);
 for(auto &t:mesh)draw(t);
 V lamps[2];
 for(int i=0;i<2;i++)lamps[i]=project({(i?1:-1)*.642,.797,1.93});
 // Ground shadows are measured in car space on the y=0 plane.
 static unsigned char rgb[H][W][3];
 for(int y=0;y<H;y++)for(int x=0;x<W;x++){
  double u=(x-400.)/400,v=(y-240.)/240;
  double stage=exp(-u*u*2.1-sq((v-.05)*1.5));
  V ray=lookDir+axisX*((x+.5-W*.5)/zoom)+up*((H*.476-y-.5)/zoom);
  double floor=exp(-sq((v-.52)*3.3)-u*u*1.48);
  V bg=V{.008,.011,.016}+V{.073,.087,.11}*stage+V{.16,.183,.21}*floor;
  if(ray.y<-.01){
   V ground=eye-ray*(eye.y/ray.y);
   double dx=abs(ground.x),dz=abs(ground.z);
   double outside=hypot(max(0.,dx-.645),max(0.,dz-1.752));
   double penumbra=exp(-sq(max(0.,outside-.16)/.43));
   double wheelDistance=min(abs(ground.z-1.338),abs(ground.z+1.378));
   double contact=exp(-sq((dx-.804)/.174)-sq(wheelDistance/.29));
   bg=bg*((1-.88*penumbra)*(1-.97*contact));
  }
  V col;
  for(int j=0;j<AA;j++)for(int k=0;k<AA;k++){
   int i=(y*AA+j)*X+x*AA+k;
   col=col+(depth[i]<99?pixels[i]:bg)*(1./AA/AA);
  }
  if(flash>0)for(V l:lamps){
   double dx=x-l.x/AA,dy=y-l.y/AA;
   double d=dx*dx+dy*dy;
   double glow=.87*exp(-d/182)+.52*exp(-d/1111)+.19*exp(-d/5900);
   glow+=.41*exp(-sq(dy/1.6)-sq(dx/133))+.18*exp(-sq(dy/5.6)-sq(dx/104));
   glow+=.165*exp(-sq(dx/68)-sq((y-391.)/22));
   col=col+ice*(glow*flash);
  }
  auto &dst=rgb[y][x];
  dst[0]=255*sat(col.x*fade);dst[1]=255*sat(col.y*fade);dst[2]=255*sat(col.z*fade);
 }
 fwrite(rgb,1,sizeof(rgb),stdout);
}
int main(int argc,char**argv){
 FILE *file=fopen(argc>2?argv[2]:"atlas.rgb","rb");
 if(!file || fread(atlas,1,sizeof(atlas),file)!=sizeof(atlas))return 2;
 fclose(file);
 body();
 if(argc>1 && argv[1][0]!='-')frame(atof(argv[1]));
 else for(int i=0;i<144;i++)frame(i/30.);
}
