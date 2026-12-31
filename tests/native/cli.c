/* What tests/native/compare.mjs and scripts/build_native.py --check run on the computer: the cores into files, no sound.
 *   fx <a|b> <sr> <in> <out> <view> <space> <vol>        a core's floats through the pages' graph (rig.c's mix)
 *   page <a|b> <engine> <idle|pull> <out> [low cut Hz]   the app's final sound (what goes to the track) for a made-up car, with the
 *       page's graph before the app's own stage, and in <out>.frames what the core was given: tests/native/page.mjs, page_levels.txt
 *   pages <page_levels.txt> <folder>   the final sound's third-octave levels against the pages' own, 지연 보정 off (written with the C that was within 0.7 dB of them)
 *   lap <a|b> <engine> <seconds> <out>   시연 주행 from the starter motor on, the page's defaults and volume .4; <out>.frames as above
 *   laps <lap_flow.txt> <folder>   the same against the pages' own drives (page.mjs LAP=1 wrote them): rpm, throttle, gear, levels
 *   shift <shift_levels.txt> <folder>   변속음: the owner's pick on the listening page (levels every 10 ms), and which shifts have none
 *   core <a|b> <engine> <sr> <frames> <out> <params...>   one 20-double record per block, floats out *   rig [report]   the car's values through the whole rig, every engine: levels, clicks, silence, NaN, each slider's effect; exit 1 on a failure */
#include "../../shared/native/synth.h"
#include <stdio.h>
static FILE *tapF;   /* page: every block's frame, as core reads them (fuel as it is, not its change) */
static Frame *tap(Frame *f){
    if(tapF){double q[20]={f->rpm,f->thr,f->load,f->boost,f->v,f->torque,f->n0,f->nUp,f->cold,f->bov,f->bovB,f->fired,f->cutFuel,f->cut,f->over,f->gear,f->on,f->ev,f->fuel,0};fwrite(q,8,20,tapF);}return f;}
static float *tapL,*tapR;static int tapN;   /* page: the graph's output before the app's stage */
#define a_render(a,f,...) a_render(a,tap(f),__VA_ARGS__)
#define b_render(b,f,...) b_render(b,tap(f),__VA_ARGS__)
#define PAGE_OUT(L,R,n) do{if(tapL){memcpy(tapL+tapN,L,(n)*sizeof*(L));memcpy(tapR+tapN,R,(n)*sizeof*(R));tapN+=n;}}while(0)
#include "../../shared/native/rig.c"
#undef a_render
#undef rig_new
#define rig_new(k,sr,u) rig_open(k,sr,u,getenv("I30_FULL")!=0)   /* I30_FULL=1: the phone's, the reverb at the whole rate */
#undef b_render
#include <stdio.h>
#include <time.h>
static double now(void){struct timespec t;clock_gettime(CLOCK_MONOTONIC,&t);return t.tv_sec+t.tv_nsec*1e-9;}
/* bench <sr> [seconds] [a|b]: rig_bench for every engine */
static void bench(double sr,double sec,const char *only){
    for(int k=0;k<2;k++)for(int e=0;(!only||*only==(k?'b':'a'))&&e<(k?B_ENGINES:A_ENGINES);e++){double o[5];if(!rig_bench(k,e,sr,sec,-1,o))continue;
        printf("%c%d phys %.4f",k?'B':'A',e,o[0]);if(k)printf(" loop %.4f grain %.4f bake %.2f %.2f",o[1],o[2],o[3],o[4]);printf("\n");fflush(stdout);}
}
static int graph(char **v){
    int isA=v[2][0]=='a',ch=isA?4:2,n=2048;double sr=atof(v[3]);FILE *in=fopen(v[4],"rb"),*out=fopen(v[5],"wb");Rig *r=rig_open(!isA,sr,n,1);if(!in||!out||!r)return 3;
    r->p[P_VIEW]=atof(v[6]);if(!isA)r->p[P_SPACE]=atof(v[7]);static float x[4*2048],c[4][2048];
    while(fread(x,4,ch*n,in)==(size_t)(ch*n)){
        memset(c,0,sizeof c);for(int i=0;i<n;i++)for(int k=0;k<ch;k++)c[k][i]=x[i*ch+k];
        if(isA)for(int i=0;i<n;i+=BLOCK)filtersA(r,c[0]+i,c[1]+i,c[2]+i,c[3]+i);
        mix(r,atof(v[8]),c[0],c[1],c[2],c[3]);for(int i=0;i<n;i++){fwrite(&c[0][i],4,1,out);fwrite(&c[1][i],4,1,out);}
    }
    fclose(in);fclose(out);rig_free(r);return 0;
}
/* ---- rig: a made-up drive at the head unit's 80 ms, blocks of 2048 */
#define SEC 13
#define NF (SEC*44100/2048*2048)
static float SL[NF],SR_[NF];static int fails,report;
#define CHECK(c,...) do{if(!(c)){fails++;printf("FAIL ");printf(__VA_ARGS__);printf("\n");}}while(0)
static void defaults(int kind,int e,double *p){
    memset(p,0,P_N*sizeof*p);p[P_ENGINE]=e;p[P_FIT]=1;if(!kind){a_default(e,p+P_A);return;}
    for(int i=0;i<4;i++)p[P_USER+i]=1;p[P_PIPE]=1;p[P_MUFF]=.35;p[P_ROUGH]=1;p[P_MODE]=M_PHYS;p[P_LOOPS]=6;p[P_GRAIN]=4;p[P_SPACE]=1;p[P_POPS]=b_pops(e);p[P_WHINE]=.65;
}
/* 0 idle, 2 pull in 2nd, 5 upshift, 5..6.5 pull to the limiter, 7.5 overrun, 9 downshift with a blip, 10 cruise, 11 off */
static Car drive(double t){
    Car c={750,0,NAN,0,6500,.08,1,1};
    if(t>=2&&t<5){c.rpm=2000+(t-2)*1300;c.pedal=1;c.speed=(t-2)*20;c.gear=2;}
    else if(t<7.5&&t>=5){c.rpm=fmin(6480,t<5.2?5900-(t-5)*7000:4500+(t-5.2)*1500);c.pedal=1;c.speed=70;c.gear=3;}
    else if(t<9&&t>=7.5){c.rpm=6400-(t-7.5)*1900;c.speed=80;c.gear=3;}
    else if(t<9.4&&t>=9){c.rpm=3550+(t-9)*4000;c.speed=70;c.gear=2;}
    else if(t<11&&t>=9.4){c.rpm=2600;c.pedal=.18;c.speed=60;c.gear=4;}
    else if(t>=11)c.rpm=NAN;
    c.boost=isnan(c.rpm)?NAN:c.pedal*1.1;return c;
}
/* p2 from second `at` on */
static double run(int kind,const double *p,const double *p2,double at,double vol,Out o,double hold){
    Rig *r=rig_new(kind,44100,2048);if(!r){fails++;return 0;}o.volume=vol;rig_param(r,p);
    if(rig_wants(r)){Bank *b=bank_make((int)p[P_ENGINE],44100,p[P_MUFF],p[P_PIPE],rig_wants(r),1,0,0);rig_bank(r,b,p);}
    for(int i=0;i<NF;i+=2048){double t=i/44100.;if(p2&&t>=at){rig_param(r,p2);}Car c=drive(hold>=0?hold:t);rig_car(r,&c);CHECK(rig_render(r,2048,&o,0,SL+i,SR_+i),"render");}
    int h=rig_flames(r);rig_free(r);return h;
}
static double rms(double a,double b){double s=0;int i=a*44100,j=b*44100,n=j-i;for(;i<j;i++)s+=SL[i]*SL[i]+SR_[i]*SR_[i];return sqrt(s/(2*n));}
/* the sharpest corner: the third difference's largest value */
static double corner(double a,double b){double m=0;for(int i=a*44100+3;i<b*44100;i++)m=fmax(m,fabs(SL[i]-3*SL[i-1]+3*SL[i-2]-SL[i-3]));return m;}
static double quiet(double a,double b){double m=9;for(double t=a;t+.05<=b;t+=.05)m=fmin(m,rms(t,t+.05));return m;}
/* 페달 반응: half, all and 1.5 x of it for every engine on the made-up drive; its cost: pedal <sr> [seconds] [a|b] (a PC's CPU clock steps 16 ms: 100 s or more there) */
static int pedal_check(void){
    Out o={1,1,1,0,1,1,1};double p[P_N],q[P_N];static float ZL[NF],ZR[NF];static const double BY[3]={.5,1,1.5};
    for(int kind=0;kind<2;kind++)for(int e=0;e<(kind?B_ENGINES:A_ENGINES);e++){
        char n[8];sprintf(n,"%c%d",kind?'B':'A',e);defaults(kind,e,p);if(kind&&b_shifts(e))p[P_SHIFT]=1;memcpy(q,p,sizeof q);
        run(kind,p,0,0,.7,o,-1);memcpy(ZL,SL,sizeof SL);memcpy(ZR,SR_,sizeof SR_);double pull=rms(3,4.9),base=corner(2,10.9);
        q[P_PEDAL]=1;run(kind,p,q,12.95,.7,o,-1);CHECK(!memcmp(ZL,SL,12*44100*sizeof(float))&&!memcmp(ZR,SR_,12*44100*sizeof(float)),"%s: off is the sound without it",n);
        double was=0;for(int k=0;k<3;k++){
            q[P_PEDAL]=BY[k];run(kind,q,0,0,.7,o,-1);double pk=0;for(int i=0;i<NF;i++)pk=fmax(pk,fmax(fabs(SL[i]),fabs(SR_[i])));
            double up=20*log10(rms(3,4.9)/pull),c=corner(2,10.9)/base,off=rms(12.5,12.9),full=0;run(kind,q,0,0,1,o,-1);for(int i=0;i<NF;i++)full=fmax(full,fmax(fabs(SL[i]),fabs(SR_[i])));   /* 70 % is the volume at first; at 100 % 로드 is at the ceiling by itself */
            printf("%s x%.1f pull %+.1f dB peak %.3f, at 100 %% %.3f, corner %.2f\n",n,BY[k],up,pk,full,c);
            CHECK(fmax(pk,full)<=.9001&&off==0&&up>was-.05&&up<6&&c<2.2,"%s x%.1f",n,BY[k]);was=up;}
        q[P_PEDAL]=1.5;double w=0;
        for(int m=0;m<4;m++){double hold=m&1?8.5:4;run(kind,m<2?p:q,m<2?q:p,5.99,1,o,hold);w=fmax(w,corner(5.95,6.4)/fmax(corner(3,5.9),corner(7,10)));}
        printf("%s switched on and off: click %.2f\n",n,w);CHECK(w<1.3,"%s click",n);
    }
    printf(fails?"FAILED %d\n":"PEDAL OK\n",fails);return fails?1:0;
}
static void pedal_bench(double sr,double sec,const char *only){
    static const double BY[3]={0,1,1.5};
    for(int k=0;k<2;k++)for(int e=0;(!only||*only==(k?'b':'a'))&&e<(k?B_ENGINES:A_ENGINES);e++){printf("%c%d",k?'B':'A',e);double z=0,b[3]={9,9,9};
        for(int j=0;j<3;j++)for(int i=0;i<3;i++){double o[5];rig_bench(k,e,sr,sec,BY[i],o);b[i]=fmin(b[i],o[0]);}
        z=b[0];for(int i=0;i<3;i++){printf(" %.5f",b[i]);if(i)printf(" (%+.1f %%)",(b[i]/z-1)*100);}printf("\n");fflush(stdout);}
}
static int rig_check(void){
    static const char *AN[]={"pipe","muffler","uneven","rough","pops","turbo","exhaust","intake","mech"},*BN[]={"exhaust","intake","mech","turbo+gear","pipe","muffler","rough","mode","loops","grain","space","pops","crack","whine","clack","shift"};
    static const double ALO[]={.4,0,0,0,0,0,0,0,0},AHI[]={5,1,1.5,2,2,1.5,1.5,2,2},BLO[]={0,0,0,0,.6,0,0,0,2,1,0,0,0,0,0,0},BHI[]={1.6,1.6,1.6,1.6,1.7,.9,3,2,12,12,2,2,1,1,1,1};
    static float KL[NF],KR[NF];Out o={1,1,1,0,1,1,1};double p[P_N],q[P_N];
    for(int kind=0;kind<2;kind++)for(int e=0;e<(kind?B_ENGINES:A_ENGINES);e++){
        char n[8];sprintf(n,"%c%d",kind?'B':'A',e);defaults(kind,e,p);
        int pops=run(kind,p,0,0,1,o,-1);double pk=0,dc=0;for(int i=0;i<NF;i++){pk=fmax(pk,fmax(fabs(SL[i]),fabs(SR_[i])));dc+=SL[i];}
        double idle=rms(1,2),pull=rms(3,4.9),lim=rms(6.7,7.4),over=rms(8,8.9),cruise=rms(10,11),off=rms(12.5,12.9),low=quiet(.5,10.9);
        printf("%s idle %.3f pull %.3f limiter %.3f overrun %.3f cruise %.3f off %.5f quietest %.4f peak %.3f pops %d\n",n,idle,pull,lim,over,cruise,off,low,pk,pops);
        CHECK(pk<=.9001,"%s over the ceiling",n);CHECK(off==0,"%s off is not silence",n);CHECK(pull>.02&&idle>.002&&pull>idle,"%s levels",n);CHECK(low>.0005,"%s a hole in the sound",n);CHECK(fabs(dc/NF)<.03,"%s dc %g",n,dc/NF);
        /* another engine and each slider thrown over in a steady cruise and pull: no corner sharper than the two sounds have themselves */
        double worst=0;int which=-1;
        for(int k=-1;k<(kind?7:A_N);k++){
            memcpy(q,p,sizeof q);if(k<0)defaults(kind,(e+1)%(kind?B_ENGINES:A_ENGINES),q);else if(k==(kind?4:0))q[P_A+k]+=kind?.05:.1;else q[P_A+k]=kind?BHI[k]:AHI[k];   /* a length: one step (its page changes it at once too), the rest: all the way */
            if(!report&&k>=0&&(k+e)%3)continue;
            run(kind,p,q,5.99,1,o,3);double c=corner(5.95,6.4)/fmax(corner(3,5.9),corner(7,10));if(c>worst){worst=c;which=k;}}
        printf("%s click %.2f (%s)\n",n,worst,which<0?"engine":kind?BN[which]:AN[which]);CHECK(worst<1.8,"%s click",n);
        if(!report&&e!=(kind?1:4)&&!(kind&&b_spec(e).race))continue;   /* all sliders one by one: one engine of each kind and the race car, all of them in the report */
        for(int k=0;k<(kind?b_spec(e).race?16:12:A_N);k++){
            memcpy(q,p,sizeof q);double *s=q+P_A+k;if(kind&&k==8)q[P_MODE]=M_LOOP;if(kind&&k==9)q[P_MODE]=M_GRAIN;
            *s=kind?BLO[k]:ALO[k];run(kind,q,0,0,1,o,-1);memcpy(KL,SL,sizeof SL);memcpy(KR,SR_,sizeof SL);double l=rms(2,11);*s=kind?BHI[k]:AHI[k];run(kind,q,0,0,1,o,-1);double h=rms(2,11),d=0,w=0;
            for(int i=0;i<NF;i++){double a=SL[i]-KL[i],b=SR_[i]-KR[i];d+=a*a+b*b;w+=SL[i]*SL[i]+KL[i]*KL[i];}d=10*log10(d/w);
            printf("%s slider %s level %.1f dB difference %.1f dB\n",n,kind?BN[k]:AN[k],20*log10(h/l),d);
            int no=kind?k==3&&!b_spec(e).turbo:k==A_TURBO&&!a_spec(e).idle;CHECK(no||d>-40,"%s slider %s does nothing",n,kind?BN[k]:AN[k]);}
    }
    /* 팝 빈도: none at 0, more with more, none of it in the engine that plays without them (its idle) */
    for(int kind=0;kind<2;kind++)for(int e=0;e<(kind?B_ENGINES:A_ENGINES);e++){
        int h[4],at=kind?P_POPS:P_A+A_POPS;defaults(kind,e,p);double d=p[at];for(int i=0;i<4;i++){p[at]=i==0?0:i==1?d/2:i==2?d:2;h[i]=run(kind,p,0,0,1,o,-1);}
        printf("%c%d pops %d %d %d %d at 0, half, the page's, 200 %%\n",kind?'B':'A',e,h[0],h[1],h[2],h[3]);CHECK(!h[0]&&h[2]>0&&h[3]>h[2]&&h[1]<=h[2],"%c%d pops",kind?'B':'A',e);}
    /* the app's own stage */
    defaults(0,4,p);
    o.volume=0;run(0,p,0,0,0,o,-1);CHECK(rms(3,4.9)<1e-6,"volume 0");
    double sum=0;for(int m=0;m<2;m++){o.cut=m?300:0;run(0,p,0,0,.5,o,0);sum=m?20*log10(rms(3,10)/sum):rms(3,10);}printf("low cut 300 Hz at idle %+.1f dB\n",sum);CHECK(sum<-3,"low cut");
    printf(fails?"FAILED %d\n":"RIG OK\n",fails);return fails?1:0;
}
/* B's rpm falling a long way inside one block: 회전수 맞춤 off, or another engine, on the V10 (fitted: 4200 at the car's idle). Built
 * with the sanitizers (test_native.py) it stops at the first read outside a table. */
static int fall(void){
    static float L[2048],R[2048];Out o={1,1,1,0,1,1,1};double p[P_N],q[P_N];
    for(int to=5;to<=6;to++)for(double rpm=750;rpm<6500;rpm+=125)for(int pre=0;pre<4;pre++){
        Rig *r=rig_new(1,44100,2048);if(!r)return 3;
        defaults(1,6,p);defaults(1,to,q);q[P_FIT]=0;p[P_SPACE]=q[P_SPACE]=0;rig_param(r,p);
        for(int i=0;i<10+pre;i++){if(i==4+pre)rig_param(r,q);Car c={rpm+i%2,.5,1,60,6500,.08,3,1};rig_car(r,&c);rig_render(r,2048,&o,0,L,R);}
        rig_free(r);}
    for(int k=0;k<3;k++){   /* the same switches on the loops, the grains and A */
        Rig *r=rig_new(k<2,44100,2048);if(!r)return 3;
        defaults(k<2,k<2?6:5,p);p[P_SPACE]=0;
        if(k<2){p[P_MODE]=k;rig_param(r,p);Bank *b=bank_make(6,44100,.35,1,k+1,1,0,0);if(!b)return 3;rig_bank(r,b,p);}else rig_param(r,p);
        for(int i=0;i<400;i++){if(i%4==3){p[P_FIT]=!p[P_FIT];if(k==2)p[P_ENGINE]=i/4%A_ENGINES;rig_param(r,p);}
            Car c={750+i*37%5700,i%3*.5,1,60,6500,.08,3,1};rig_car(r,&c);rig_render(r,2048,&o,0,L,R);}
        rig_free(r);}
    printf("FALL OK\n");return 0;
}
/* page: 8 s of a warm idle at 630 rpm (its first 2 s are the start), or an idle and one pull; made up */
static int page(int argc,char **v){
    int kind=v[2][0]=='b',e=atoi(v[3]),pull=v[4][0]=='p',n=8*44100/2048*2048;char fn[600];snprintf(fn,sizeof fn,"%s.frames",v[5]);FILE *out=fopen(v[5],"wb");tapF=fopen(fn,"wb");
    tapL=malloc(n*4);tapR=malloc(n*4);tapN=0;Rig *r=rig_new(kind,44100,2048);if(!out||!tapF||!tapL||!tapR||!r)return 3;
    double p[P_N];defaults(kind,e,p);p[P_FIT]=0;if(kind)p[P_ROUGH]=1;rig_param(r,p);Out o={.4,1,1,argc>6?atof(v[6]):0,1,1,1};float L[2048],R[2048];long over=0;double top=0;
    if(argc>7)o.volume=atof(v[7]);
    for(int i=0;i<n;i+=2048){
        double t=i/44100.;Car c={630+(i/2048%5)*2,0,0,0,6500,0,1,1};
        if(pull&&t>=2){double x=fmin(1,(t-2)/5);c.rpm=1500+x*4700;c.pedal=.95;c.boost=fmin(1.1,.3+x*2);c.speed=20+x*40;c.gear=2;}
        rig_car(r,&c);if(!rig_render(r,2048,&o,0,L,R))return 4;
        for(int q=0;q<2048;q++){float s[2]={L[q],R[q]};fwrite(s,4,2,out);double g=fmax(fabs(tapL[i+q]),fabs(tapR[i+q]));top=fmax(top,g);if(g>1)over++;}
    }
    /* what the app's stage did: the final sound against the page's own x CEIL_SRC */
    fclose(out);fclose(tapF);tapF=0;out=fopen(v[5],"rb");double d=0,w=0;float s[2];
    for(int i=0;i<n&&fread(s,4,2,out)==2;i++){double z=fmin(1,(i/2048*2048)/44100./2),a=tapL[i]*CEIL_SRC,b=tapR[i]*CEIL_SRC;if(z<1)continue;d+=(s[0]-a)*(s[0]-a)+(s[1]-b)*(s[1]-b);w+=a*a+b*b;}
    fclose(out);printf("stage %.1f dB page peak %.3f over 1: %.4f %%\n",10*log10(d/w+1e-15),top,100.*over/n);rig_free(r);free(tapL);free(tapR);tapL=tapR=0;return 0;
}
/* 시연 주행 as the phone plays it (its blocks of 1024); to: another engine from second `at` on */
static int lap(int kind,int e,double sec,const char *file,int to,double at){
    char fn[600];snprintf(fn,sizeof fn,"%s.frames",file);FILE *out=fopen(file,"wb");tapF=fopen(fn,"wb");Rig *r=rig_open(kind,44100,1024,1);if(!out||!tapF||!r)return 3;
    double p[P_N];defaults(kind,e,p);rig_param(r,p);rig_lap(r,1);Out o={.4,1,1,0,1,1,0};float L[1024],R[1024];
    for(int i=0;i<sec*44100;i+=1024){if(to>=0&&i>=at*44100){defaults(kind,to,p);rig_param(r,p);to=-1;}
        Car c={2000,1,NAN,0,6500,0,1,1};rig_car(r,&c);if(!rig_render(r,1024,&o,0,L,R))return 4;for(int q=0;q<1024;q++){float s[2]={L[q],R[q]};fwrite(s,4,2,out);}}
    fclose(out);fclose(tapF);tapF=0;rig_free(r);return 0;
}
/* page.mjs's levels(): dB of 30 third octaves from 25 Hz, both channels, from the 2nd second on */
static void fft(double *re,double *im,int n){
    for(int i=1,j=0;i<n;i++){int b=n>>1;for(;j&b;b>>=1)j^=b;j^=b;if(i<j){double t=re[i];re[i]=re[j];re[j]=t;t=im[i];im[i]=im[j];im[j]=t;}}
    for(int l=2;l<=n;l<<=1)for(int k=0;k<l/2;k++){double c=cos(-2*PI*k/l),s=sin(-2*PI*k/l);
        for(int i=k;i<n;i+=l){int j=i+l/2;double r=re[j]*c-im[j]*s,m=re[j]*s+im[j]*c;re[j]=re[i]-r;im[j]=im[i]-m;re[i]+=r;im[i]+=m;}}
}
static void levels(const char *file,double *o){
    enum{W=8192};static float x[52*44100*2];static double re[W],im[W];FILE *f=fopen(file,"rb");int n=f?fread(x,8,52*44100,f):0;if(f)fclose(f);
    for(int i=0;i<30;i++)o[i]=1e-9;
    for(int c=0;c<2;c++)for(int p=2*44100;p+W<=n;p+=W/2){for(int i=0;i<W;i++){re[i]=x[(p+i)*2+c]*(.5-.5*cos(2*PI*i/W));im[i]=0;}fft(re,im,W);
        for(int i=1;i<W/2;i++){int b=(int)floor(3*log(i*44100./W/25)/log(2)+.5);if(b>=0&&b<30)o[b]+=re[i]*re[i]+im[i]*im[i];}}
    for(int i=0;i<30;i++)o[i]=10*log10(o[i]);
}
static int pages(const char *ref,const char *dir){
    FILE *f=fopen(ref,"r");char k[2],d[8],e[8],fn[500];if(!f)return 3;int n=0;
    while(fscanf(f,"%1s %7s %7s",k,e,d)==3){double was[30],now[30],top=-99;for(int i=0;i<30;i++){if(fscanf(f,"%lf",was+i)!=1)return 3;top=fmax(top,was[i]);}
        for(int m=0;m<2;m++){snprintf(fn,sizeof fn,"%s/page.f32",dir);char *a[]={"","page",k,e,d,fn,m?"150":"0"};if(page(7,a))return 3;levels(fn,now);
            double off=0;for(int i=0;i<30;i++)if(was[i]>top-50)off=fmax(off,fabs(now[i]-was[i]));
            printf("%s%s %s %s: %.2f dB off the page\n",k,e,d,m?"with a 150 Hz cut":"as it is",off);CHECK(m?off>20:off<1,"%s%s %s",k,e,d);}
        n++;}
    fclose(f);CHECK(n>=8,"%d lines",n);printf(fails?"FAILED %d\n":"PAGES OK\n",fails);return fails?1:0;
}
static int laps(const char *ref,const char *dir){
    FILE *f=fopen(ref,"r");char k[2],fn[500],fr[520];int e,sec,n=0,m;if(!f)return 3;snprintf(fn,sizeof fn,"%s/lap.f32",dir);snprintf(fr,sizeof fr,"%s.frames",fn);
    while(fscanf(f,"%1s %d %d %d",k,&e,&sec,&m)==4){
        double limit=*k=='a'?a_spec(e).limit:b_spec(e).red,was[30],now[30],top=-99,off=0,dr=0,dt=0;int dg=0;if(lap(*k=='b',e,sec,fn,-1,0))return 3;
        FILE *q=fopen(fr,"rb");for(int i=0;i<m;i++){double w[3],z[20];if(fscanf(f,"%lf %lf %lf",w,w+1,w+2)!=3||fseek(q,(long)(i*.5*44100/BLOCK)*160,SEEK_SET)||fread(z,8,20,q)!=20)return 3;
            dr=fmax(dr,fabs(z[0]-w[0])/limit);dt=fmax(dt,fabs(z[1]-w[1]));dg+=z[15]!=w[2];}
        fclose(q);for(int i=0;i<30;i++){if(fscanf(f,"%lf",was+i)!=1)return 3;top=fmax(top,was[i]);}
        levels(fn,now);for(int i=0;i<30;i++)if(was[i]>top-50)off=fmax(off,fabs(now[i]-was[i]));
        printf("%s%d lap: rpm off by %.2f %% of the limit, throttle %.3f, gears %d, %.2f dB\n",k,e,dr*100,dt,dg,off);CHECK(dr<.01&&dt<.02&&!dg&&off<1,"%s%d lap",k,e);n++;}
    fclose(f);CHECK(n==17,"%d lines",n);
    /* another engine in the drive: no hole over 0.2 s, nothing sharper than the engines' own */
    for(int kind=0;kind<2;kind++){static float a[2*441000];for(int e=0;e<(kind?B_ENGINES:A_ENGINES);e++){int to=(e+1)%(kind?B_ENGINES:A_ENGINES);if(lap(kind,e,10,fn,to,5.5))return 3;FILE *q=fopen(fn,"rb");size_t z=fread(a,8,441000,q);fclose(q);
        double step=0,own=0;int still=0,most=0;for(size_t i=1;i<z;i++){double d=fabs(a[2*i]-a[2*i-2]);if(i>242000&&i<260000)step=fmax(step,d);else own=fmax(own,d);still=i>220500&&fabs(a[2*i])<1e-4?still+1:0;if(still>most)most=still;}
        CHECK(z>440000&&step<own*1.3&&most<8820,"%c%d to %d in the drive: step %.3f, else %.3f, still %d",kind?'B':'A',e,to,step,own,most);}}
    printf(fails?"FAILED %d\n":"LAPS OK\n",fails);return fails?1:0;
}
/* ---- 변속음 */
static const double PED[4]={.96,.52,.20,1},TOP[4]={6500,4600,2600,2300},LOW[4]={4300,2800,1500,1500},RATIO[3]={.735,.79,.82},KMH[6]={0,0,95,70,55.3,45.3};
/* the listening page's made-up pull, 2nd to 5th: how 0 hard, 1 half, 2 gentle, 3 all the way down but slow; late: the rpm falls so many s after the gear number */
static Car pull(double t,int how,double late){
    double k[4]={1.9,1.95,1.95,2.4},t0=.35,fall=how<2?clampd(12/92.,.1,.35)*(how?.74:1):.15;int g=2;double from=LOW[how];Car c={0,PED[how],PED[how]*1.1,0,6500,.08,2,1};
    if(t<t0){c.rpm=from;c.pedal*=.8;c.speed=from/KMH[2];return c;}
    for(int i=0;;i++){
        double e=t0+k[i];
        if(t<e||i==3){double hold=i?late+fall:0,rise=(TOP[how]-from)/(k[i]-hold),u=t-t0;c.gear=g;
            c.rpm=i&&u<late?TOP[how]+u*200:i&&u<hold?TOP[how]+(from-TOP[how])*(u-late)/fall:from+(u-hold)*rise;c.speed=(i&&u<hold?from:c.rpm)/KMH[g];return c;}
        t0=e;from=TOP[how]*RATIO[i];g++;
    }
}
enum{PULL,LATE,NO_FALL,DOWN,MISREAD_UP,MISREAD_DOWN,LIFTED,ENDS,MANUAL,DRIVES};
static Car shifting(int d,int how,double t){
    Car c={4500,.95,1,90,6500,.08,3,1};
    if(d==PULL||d==LATE)return pull(t,how,d==LATE?.32:0);
    if(d==MANUAL){c=pull(t,how,0);c.dct=0;c.gear=0;return c;}
    int n=(int)(t/.08+.5);c.rpm+=t*150+(n%3)*4;      /* a steady pull, the sensor's own few rpm in it */
    if(d==NO_FALL&&t>=3)c.gear=4;
    if(d==DOWN){c.gear=t<2?5:t<4?3:2;c.rpm=t<2?2600:t<4?fmin(4300,2600+(t-2)*9000):fmin(5900,4300+(t-4)*8000)-(t>5?60*(n%2):0);}
    if(d==MISREAD_UP&&(n==40||n==60))c.gear=4;
    if(d==MISREAD_DOWN){if(n==40||n==60)c.gear=2;if(n==41||n==61)c.rpm-=40;}
    if(d==LIFTED){if(t>=2.6)c.pedal=0;if(t>=3){c.gear=4;c.rpm=t<3.3?5000-(t-3)*4000:3800;}}
    if(d==ENDS&&t>=3){c.gear=4;if(t>=3.1)c.rpm=NAN;}
    return c;
}
#define SHN ((int)(8.2*44100/2048)*2048)
/* how many shift sounds; the sound in SL, SR_ */
static double shLead=.08;
static int shifted(int e,int mode,double amount,int d,int how,double *at){
    double p[P_N];Out o={.6,1,1,0,1,1,1};defaults(1,e,p);p[P_POPS]=0;p[P_FIT]=0;p[P_MODE]=mode;p[P_SHIFT]=amount;int n=0,was=0;double last=-1;Car c;
    Rig *r=rig_new(1,44100,2048);rig_param(r,p);if(rig_wants(r)){Bank *b=bank_make(e,44100,p[P_MUFF],p[P_PIPE],rig_wants(r),1,0,0);rig_bank(r,b,p);}
    for(int i=0;i<SHN;i+=2048){double q=floor(i/44100./.08)*.08;if(q!=last){c=shifting(d,how,q);c.lead=shLead;last=q;rig_car(r,&c);}rig_render(r,2048,&o,0,SL+i,SR_+i);
        int now=b_shifting(r->b)!=0;if(now&&!was&&n<8&&at)at[n]=i/44100.;n+=now&&!was;was=now;}
    rig_free(r);return n;
}
static int shifts_check(const char *ref,const char *dir){
    static const char *DN_[]={"pull","late","no fall","down","misread up","misread down","lifted","engine off","manual"};static const int EN[]={0,9};static float KL[NF];int e,i,g;double v,w;
    FILE *f=dir?fopen(ref,"r"):0;
    for(int k=0;k<2;k++){
        e=EN[k];
        for(int m=0;m<3;m++)for(int d=0;d<DRIVES;d++)for(int how=0;how<(d<=LATE||d==MANUAL?4:1);how++){
            if(m!=M_PHYS&&(d>LATE||how))continue;
            int want=(d<=LATE||d==MANUAL)&&how<2?3:0,n=shifted(e,m,1,d,how,0);double pk=0;for(i=0;i<SHN;i++)pk=fmax(pk,fmax(fabs(SL[i]),fabs(SR_[i])));
            printf("B%d mode %d %s %d: %d sounds, peak %.3f\n",e,m,DN_[d],how,n,pk);CHECK(n==want,"B%d mode %d %s %d: %d shift sounds, not %d",e,m,DN_[d],how,n,want);CHECK(pk<=.9001,"B%d over the ceiling",e);}
        double at[8]={0},on[3];shifted(e,M_PHYS,1,LATE,0,at);printf("B%d heard %.2f s after the gear number at %.2f\n",e,at[0]-2.25,2.25);CHECK(at[0]>2.5&&at[0]<2.8,"B%d not at the fall",e);
        for(int a=0;a<3;a++){shifted(e,M_PHYS,a*.5,PULL,0,0);on[a]=rms(2.3,2.5);}printf("B%d at 0, 50, 100 %%: %.4f %.4f %.4f\n",e,on[0],on[1],on[2]);CHECK(on[1]!=on[0]&&on[2]!=on[1],"B%d amount",e);
        shLead=0;shifted(e,M_PHYS,1,PULL,0,0);shLead=.08;double worst=0;   /* 지연 보정 off: the levels go by where in its turn the engine is, and those are the sound's, not the projection's */
int rows=0;
        if(f){rewind(f);while(fscanf(f,"%d %d %lf %lf",&g,&i,&v,&w)==4)if(g==e){double s=0,h=0;for(int j=i*441;j<i*441+441;j++){double x=SL[j]-SL[j-1];s+=SL[j]*SL[j];h+=x*x;}
                worst=fmax(worst,fmax(fabs(10*log10(s/441)-v),fabs(10*log10(h/441)-w)));rows++;}}
        printf("B%d against the page: %.2f dB at most in %d stretches\n",e,worst,rows);CHECK(rows>50&&worst<1,"B%d is not the page's",e);
    }
    /* the others have none: the setting changes nothing */
    for(e=1;e<9;e++){shifted(e,M_PHYS,0,PULL,0,0);memcpy(KL,SL,sizeof KL);int n=shifted(e,M_PHYS,1,PULL,0,0);CHECK(!n&&!memcmp(KL,SL,SHN*sizeof*SL),"B%d has a shift sound",e);}
    if(f)fclose(f);printf(fails?"FAILED %d\n":"SHIFT OK\n",fails);return fails?1:0;
}
/* ---- 지연 보정: the car's rpm every 81 ms, each read again until the next, as tests/RpmProjectionTest.java. how 0 levels off at 2 s, 1 the gear
 * number moves at 2.03 s, 2 nothing comes after 2 s; way: up or down. Returns the rpm heard at `at`. */
static double heard(int kind,int how,double way,int timed,double at){
    double p[P_N];Out o={.6,1,1,0,1,1,1};defaults(kind,0,p);p[P_FIT]=0;static float L[2048],R[2048];Rig *r=rig_new(kind,44100,1024);rig_param(r,p);
    for(int i=0;i*1024/44100.<at;i++){double t=.02+i*1024/44100.,s=floor((t-.01)/.081)*.081+.01;if(s<0)s=0;if(how&&s>2)s=floor((2-.01)/.081)*.081+.01;
        Car c={3500+way*(fmin(s,2)-1)*1000,.6,.4,50,6500,.08,how==1&&t>=2.03?4:3,1,timed?1000+s*1000:0,t-s};rig_car(r,&c);rig_render(r,1024,&o,0,L,R);}
    double x=rig_rpm(r);rig_free(r);return x;
}
static int ahead_check(void){
    for(int kind=0;kind<2;kind++)for(int way=-1;way<=1;way+=2){double end=3500+way*1000,last=3500+way*(floor(1.99/.081)*.081+.01-1)*1000,x;
        x=heard(kind,0,way,1,1.9);CHECK(fabs(x-(3500+way*(.9+.08)*1000))<60,"%c %+d climbing: %.0f",kind?'B':'A',way,x);
        x=heard(kind,0,way,1,2.25);CHECK(fabs(x-end)<20,"%c %+d levelled off: %.0f, not %.0f",kind?'B':'A',way,x,end);
        x=heard(kind,1,way,1,2.17);CHECK(fabs(x-last)<20,"%c %+d gear change: %.0f, not %.0f",kind?'B':'A',way,x,last);
        x=heard(kind,2,way,1,2.4);CHECK(fabs(x-last)<20,"%c %+d nothing came: %.0f, not %.0f",kind?'B':'A',way,x,last);
        x=heard(kind,0,way,0,2.5);CHECK(fabs(x-end)<20,"%c %+d no times, levelled off: %.0f, not %.0f",kind?'B':'A',way,x,end);}
    printf(fails?"FAILED %d\n":"AHEAD OK\n",fails);return fails?1:0;
}
int main(int argc,char **v){
    if(argc>1&&!strcmp(v[1],"ahead"))return ahead_check();
    if(argc>3&&!strcmp(v[1],"shift"))return shifts_check(v[2],v[3]);
    if(argc>3&&!strcmp(v[1],"laps"))return laps(v[2],v[3]);
    if(argc>5&&!strcmp(v[1],"lap"))return lap(v[2][0]=='b',atoi(v[3]),atof(v[4]),v[5],-1,0);
    if(argc>3&&!strcmp(v[1],"pages"))return pages(v[2],v[3]);
    if(argc>5&&!strcmp(v[1],"page"))return page(argc,v);
    if(argc>1&&!strcmp(v[1],"fall"))return fall();
    if(argc>1&&!strcmp(v[1],"pedal")){if(argc>2){pedal_bench(atof(v[2]),argc>3?atof(v[3]):3,argc>4?v[4]:0);return 0;}return pedal_check();}
    if(argc>1&&!strcmp(v[1],"rig")){report=argc>2;return rig_check();}
    if(argc>8&&!strcmp(v[1],"fx"))return graph(v);
    if(argc>2&&!strcmp(v[1],"bench")){bench(atof(v[2]),argc>3?atof(v[3]):1,argc>4?v[4]:0);return 0;}
    if(argc<7||strcmp(v[1],"core"))return 2;
    int isA=v[2][0]=='a',e=atoi(v[3]);double sr=atof(v[4]),q[20],p[16]={0};FILE *in=fopen(v[5],"rb"),*out=fopen(v[6],"wb");if(!in||!out)return 3;
    for(int i=7;i<argc&&i<23;i++)p[i-7]=atof(v[i]);
    A *a=0;B *b=0;float o[4][BLOCK]={{0}};double fuel=0,t0;long n=0;
    if(isA){a=a_new(sr);a_load(a,e,p);a_seed(a,1,0x3c6ef35);}
    else{
        b=b_new(sr);ParamB k={e,(int)p[0],(int)p[1],(int)p[2],(int)p[3],{p[4],p[5],p[6],p[7]},p[8],p[9],p[10],argc>18?p[11]:b_pops(e)};b_param(b,&k);
        if(k.mode!=M_PHYS){t0=now();Bank *m=bank_make(e,sr,k.muff,k.pipe,3,0x51f15e,0,0);if(!m)return 4;b_bank(b,m);fprintf(stderr,"bake %.3f\n",now()-t0);}
        b_seed(b,0x1234567);
    }
    t0=now();
    while(fread(q,8,20,in)==20){
        fuel=clampd(fuel+q[18],0,1);
        Frame f={q[0],q[1],q[2],q[3],q[4],q[5],q[6],q[7],q[8],q[9],q[10],fuel,(int)q[11],(int)q[12],(int)q[13],(int)q[14],(int)q[15],(int)q[16],(int)q[17]};
        if(isA)a_render(a,&f,o[0],o[1],o[2],o[3]);else b_render(b,&f,1,o[0],o[1]);
        fuel=f.fuel;n++;for(int i=0;i<BLOCK;i++)for(int c=0;c<(isA?4:2);c++)fwrite(&o[c][i],4,1,out);
    }
    fprintf(stderr,"cpu %.5f\n",(now()-t0)/(n*BLOCK/sr));
    fclose(in);fclose(out);a_free(a);b_free(b);return 0;
}
