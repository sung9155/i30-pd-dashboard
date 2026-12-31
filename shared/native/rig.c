/* The car's real values into the pages' per-block frames, the pages' output graph, and the app's own output stage. */
#include "synth.h"
#define CAR_IDLE 750.0           /* the car's warm idle, for "엔진에 맞춤" and the overrun rule */
#define LIMIT_AT .985            /* EngineSynth's limiter constants */
#define LIMIT_PEDAL .35
#define LIMIT_CUT .045
#define LIMIT_RUN .035
#define FULL_BOOST 1.2           /* bar that counts as the page's full spool */
#define MAXU 2048
#define CEIL_SRC .9              /* SourceTone.CEIL */
typedef struct{double cut;Biquad hp[2];double env;}Tone;
/* 페달 반응 (owner 12-31, picked by ear on a page): what the pedal does to the sound, over the pages' own output. All of it scales with p[P_PEDAL]; at 0
 * nothing here runs, so not one sample changes. */
#define PEDAL_TONE .5            /* brighter with the pedal, duller without: dB below / over 650 Hz are 3 and 11 x this at none, 1 and 5 x at the floor */
#define PEDAL_LIFT .4            /* the low murmur after a lift */
#define PEDAL_AHEAD .06          /* s the pedal is carried on past its last value (the rpm has its own, 지연 보정) */
#define PEDAL_SPLIT 650
typedef struct{
    double amt,slope,since;                                                   /* the amount on its way to the setting, the pedal's trend */
    double tone,peak,lift,liftTo,gate;int armed,hits;                         /* per block */
    double lo[2],gl,gh,lev,l0,a0,ph,burst,ba,r1[2],r2[2],lp;int32_t rnd;      /* audio */
    double qt[MAXU/BLOCK],ql[MAXU/BLOCK],qr[MAXU/BLOCK],qp[MAXU/BLOCK];       /* the unit's blocks: tone, lift, rpm, throttle */
}Pedal;
struct Rig{
    double sr,p[P_N];int kind,unit,engine;A *a;B *b;
    Conv *cv[2];Comp *cp[2];Biquad f1,f2,f3,f4;double fz[3],gz[6];int fxInit;    /* fz: filter Hz / dB now, gz: gains now */
    double raw,slope,rise,interval,since,at,rpm,erpm,n0,thr,load,boost,bov,fuel,pedal,realBoost,v,redline,lead,shT,shift,hold,blipT,limT,duck,master,held,per[9];
    int on,gear,lastGear,dct,over,limiting,limCut,armed,ev,swapping,hits;double geared,arm;int was;   /* 변속음: how long the last gear number stood, how long an upshift still waits for the rpm to fall, the gear until then */
    Lap *lap;Tone t,old;int fading,toned;double mean;Pedal pd;
};
int a_hits(A*);int b_hits(B*);
static double lerpT(double tau,double dt){return 1-exp(-dt/tau);}
static void pedal_rest(Pedal *w){double s=w->slope,t=w->since;memset(w,0,sizeof*w);w->slope=s;w->since=t;w->gl=w->gh=1;w->lev=.05;w->rnd=0x2a6d39;}
Rig *rig_open(int kind,double sr,int unit,int full){
    tables_init();Rig *r=calloc(1,sizeof*r);if(!r)return 0;
    pedal_rest(&r->pd);r->sr=sr;r->kind=kind;r->unit=unit;r->engine=-1;r->raw=NAN;r->duck=1;r->armed=1;r->interval=.08;r->redline=6500;
    int ok=1;for(int i=0;i<2;i++){
        float *l=0,*q=0;int n=ir_make(kind==0?(i?IR_ECHO_A:IR_TUNNEL_A):(i?IR_TUNNEL_B:IR_CIRCUIT),sr,0x2545f49+i,&l,&q);
        r->cv[i]=n?conv_new(l,q,n,unit,full?0:sr):0;free(l);free(q);ok=ok&&r->cv[i];}
    if(kind==0){r->a=a_new(sr);r->cp[0]=comp_new(sr,-16,30,4,.004,.18);r->cp[1]=comp_new(sr,-7,6,14,.002,.11);ok=ok&&r->a&&r->cp[0]&&r->cp[1];if(ok)comp_rest(r->cp[1]);bq_high(&r->f4,sr,140,1);}
    else{r->b=b_new(sr);r->cp[0]=comp_new(sr,-7,6,14,.002,.11);ok=ok&&r->b&&r->cp[0];bq_high(&r->f4,sr,140,1);}
    if(!ok){rig_free(r);return 0;}
    return r;
}
void rig_free(Rig *r){if(r){free(r->lap);a_free(r->a);b_free(r->b);conv_free(r->cv[0]);conv_free(r->cv[1]);comp_free(r->cp[0]);comp_free(r->cp[1]);free(r);}}
static void paramB(Rig *r){
    const double *p=r->p;ParamB q={(int)p[P_ENGINE],(int)p[P_MODE],(int)p[P_LOOPS],(int)p[P_GRAIN],(int)p[P_VIEW],{p[P_USER],p[P_USER+1],p[P_USER+2],p[P_USER+3]},p[P_PIPE],p[P_MUFF],p[P_ROUGH],p[P_POPS],p[P_CRACK],p[P_WHINE],p[P_CLACK],p[P_SHIFT]};b_param(r->b,&q);}
/* What the app sends is clamped here: a value out of range must never reach an index. */
void rig_param(Rig *r,const double *q){
    double p[P_N];for(int i=0;i<P_N;i++)p[i]=isfinite(q[i])?q[i]:0;
    p[P_PEDAL]=clampd(p[P_PEDAL],0,2);p[P_ENGINE]=clampi((int)p[P_ENGINE],0,(r->kind?B_ENGINES:A_ENGINES)-1);p[P_VIEW]=clampi((int)p[P_VIEW],0,r->kind?3:2);
    if(r->kind==0){static const double LO[A_N]={.4},HI[A_N]={5,1,1.5,2,2,1.5,1.5,2,2};for(int i=0;i<A_N;i++)p[P_A+i]=clampd(p[P_A+i],LO[i],HI[i]);}
    else{for(int i=0;i<4;i++)p[P_USER+i]=clampd(p[P_USER+i],0,1.6);p[P_PIPE]=clampd(p[P_PIPE],.6,1.7);p[P_MUFF]=clampd(p[P_MUFF],0,.9);p[P_ROUGH]=clampd(p[P_ROUGH],0,3);p[P_POPS]=clampd(p[P_POPS],0,2);for(int i=P_CRACK;i<=P_SHIFT;i++)p[i]=clampd(p[i],0,1);
        p[P_MODE]=clampi((int)p[P_MODE],0,2);p[P_LOOPS]=clampi((int)p[P_LOOPS],2,12);p[P_GRAIN]=clampi((int)p[P_GRAIN],1,12);p[P_SPACE]=clampi((int)p[P_SPACE],0,2);}
    if(!memcmp(p,r->p,sizeof p)&&r->engine>=0)return;
    int same=!memcmp(p,r->p,P_PEDAL*sizeof*p)&&r->engine>=0;memcpy(r->p,p,sizeof p);if(same)return;   /* 페달 반응 alone: nothing for the cores */
    if(r->kind){paramB(r);r->engine=(int)p[P_ENGINE];}
    else if(r->engine<0||r->engine==(int)p[P_ENGINE]){a_load(r->a,(int)p[P_ENGINE],p+P_A);r->engine=(int)p[P_ENGINE];r->swapping=0;}
    else r->swapping=1;                    /* another engine: down first (the page cut it off, a click), as the racing one does */
}
static Spec spec(const Rig *r){int e=(int)r->p[P_ENGINE];if(!r->kind)return a_spec(r->engine<0?e:r->engine);SpecB b=b_spec(e);Spec s={b.idle,b.red,b.shift};return s;}
/* 지연 보정, RpmProjection.java's rules (from upstream 812410bd): a sample is new by its time, not its value (the same rpm again: levelled
 * out); a gear change or GAP s without one ends the trend. rise: the climb as it was last seen, for the rev-match only. */
#define GAP .2
/* 변속음 (owner 12-26). The car's records: a DCT's gear number comes 0 to 0.45 s before the rpm falls (it is the gear being taken, 1-2
 * the slowest), so the sound waits for the first lower rpm after it, which is as early as the shift itself can be known. That also
 * leaves out a gear number misread for a moment: the one before must have stood SHIFT_STOOD, a step back takes it off. The whole shift (the
 * dogs, the gears' whine) goes with it; without a fall it is over after SHIFT_WAIT, unheard. */
#define SHIFT_WAIT .6
#define SHIFT_STOOD .25
#define SHIFT_FELL 12
static int shifts(const Rig *r){return r->kind&&r->p[P_SHIFT]>0&&b_shifts((int)r->p[P_ENGINE]);}
void rig_car(Rig *r,const Car *c){
    if(r->lap)return;
    int run=!isnan(c->rpm)&&c->rpm>300,g=c->gear>=1&&c->gear<=8?c->gear:0;double pd=isnan(c->pedal)?0:clampd(c->pedal,0,1);
    int up=0,down=0;if(run&&g&&r->lastGear){up=g>r->lastGear;down=g<r->lastGear;}
    int turn=up||down;if(!run||down)r->arm=0;else if(up&&shifts(r)&&c->dct&&g<=r->lastGear+2&&(r->arm>0||r->geared>=SHIFT_STOOD)){if(r->arm<=0)r->was=r->lastGear;r->arm=SHIFT_WAIT;up=0;}
    if(g?g!=r->lastGear:!run)r->geared=0;if(g||!run)r->lastGear=g;
    if(isnan(r->raw)||c->rpm!=r->raw||(c->at>0&&c->at!=r->at)){double el=r->at>0&&c->at>0?(c->at-r->at)*.001:0;r->pd.slope=el>0&&el<.2?(pd-r->pedal)/el:0;r->pd.since=c->age;}
    r->redline=c->redline>2000?c->redline:6500;r->lead=clampd(isnan(c->lead)?0:c->lead,0,.5);r->v=isnan(c->speed)?0:fmax(0,c->speed)/3.6;r->realBoost=c->boost;r->dct=c->dct;
    /* rpm for each km/h in each gear, learned while it pulls in one (for a race car's upshifts) */
    if(g!=r->gear)r->held=0;
    if(run&&g&&r->held>1.2&&pd>.1&&c->rpm>1000&&c->speed>20)r->per[g]+=(c->rpm/c->speed-r->per[g])*(r->per[g]>0?.05:1);
    if(run){
        int timed=c->at>0;
        if(isnan(r->raw)){r->slope=r->rise=0;r->since=timed?c->age:0;r->at=timed?c->at:0;if(r->master<1e-4)r->rpm=c->rpm;r->raw=c->rpm;}
        else if(c->rpm!=r->raw||(timed&&c->at!=r->at)){
            double el=timed?(r->at>0?(c->at-r->at)*.001:0):r->at>0?0:r->since,sl=el>0?(c->rpm-r->raw)/el:0,age=timed?c->age:0;
            if(c->rpm!=r->raw)r->rise=fabs(sl)>5000?0:sl;
            r->slope=turn||el>GAP||age>GAP||fabs(sl)>5000?0:sl;r->interval=el;
            if(r->arm>0&&c->rpm<r->raw-SHIFT_FELL){r->arm=0;up=1;if(r->hold<=0)r->ev|=EV_SHIFT;}
            if(!c->dct&&-sl>5000&&r->pedal>.5&&r->raw>3000){up=1;if(r->hold<=0)r->ev|=EV_SHIFT;}   /* a manual's worked-out gear comes too late: its rpm drop is the upshift */
            r->raw=c->rpm;r->since=age;r->at=timed?c->at:0;
        }else{if(timed)r->since=c->age;if(turn)r->slope=0;}
        if(up&&r->hold<=0){r->ev|=EV_UP;r->shT=0;r->hold=.4;}
        if(down&&pd<.3){r->ev|=EV_DOWN;r->blipT=.45;}
    }else{r->raw=NAN;r->slope=r->rise=0;}
    if(run&&!r->on)r->shT=9;
    r->on=run;r->gear=g;r->pedal=pd;
    r->limiting=run&&c->rpm>=LIMIT_AT*r->redline&&pd>LIMIT_PEDAL;
}
static double engineRpm(const Rig *r,Spec s,double rpm){
    if(r->p[P_FIT]<.5)return rpm;
    return rpm<CAR_IDLE?rpm/CAR_IDLE*s.idle:s.idle+(rpm-CAR_IDLE)/(r->redline-CAR_IDLE)*(s.limit-s.idle);
}
void rig_lap(Rig *r,int on){
    free(r->lap);r->lap=0;if(!on)return;
    r->lap=lap_new(r->kind,(int)r->p[P_ENGINE],on==1,0x2f6e2b1);if(!r->lap)return;
    r->on=1;r->master=r->mean=1;   /* it starts at a standstill: nothing to fade in */
}
int rig_lap_now(Rig *r,double *o){if(!r->lap)return 0;lap_now(r->lap,o);return 1;}
static Frame step(Rig *r,Spec s,double dt){
    if(r->lap){Frame f;lap_step(r->lap,r->kind?b_now(r->b):a_now(r->a),dt,r->kind?0:a_phase(r->a),&f);r->erpm=r->rpm=f.rpm;if(f.ev&EV_UP)f.ev|=EV_SHIFT;return f;}
    Frame f;memset(&f,0,sizeof f);int e=(int)r->p[P_ENGINE];
    if(r->on){
        double ahead=fmin(r->since+r->lead,r->lead+1.5*r->interval),to=r->raw+(r->lead>0&&r->since<=GAP?clampd(r->slope*ahead,-400,400):0);
        if(r->kind&&!shifts(r)&&r->per[r->gear]>0&&r->shT<.35&&r->v>3&&b_spec(e).race)to=fmin(to,r->v*3.6*r->per[r->gear]);   /* a race car is on the next gear's rpm at once: the car's own fall takes about 0.25 s, which 변속음 fills */
        r->rpm+=(to-r->rpm)*lerpT(r->lead>0?.03:.08,dt);
    }
    r->since+=dt;r->shT+=dt;r->held+=dt;r->geared+=dt;if(r->arm>0&&(r->arm-=dt)<=0){r->arm=0;r->ev|=EV_UP;}r->hold=fmax(0,r->hold-dt);r->blipT=fmax(0,r->blipT-dt);
    double n0=r->erpm/s.limit;r->erpm=engineRpm(r,s,r->rpm);double n=r->erpm/s.limit;
    /* ignition: the upshift's cut, the limiter's bursts */
    int cut=r->on&&r->shT<s.shift*1.15&&!shifts(r),lim=0;f.ev=r->ev;r->ev=0;
    if(r->limiting){double c=LIMIT_CUT+LIMIT_RUN;lim=fmod(r->limT,c)<LIMIT_CUT;if(lim&&!r->limCut)f.ev|=EV_LIM;r->limT+=dt;}else r->limT=0;
    r->limCut=lim;
    double want=r->on?r->pedal:0;int quick=r->p[P_PEDAL]>0;if(quick&&r->on)want=clampd(want+clampd(r->pd.slope*fmin(r->pd.since+PEDAL_AHEAD,PEDAL_AHEAD+.08),-.35,.35),0,1);r->pd.since+=dt;
    if(cut)want*=.4;else if(r->blipT>0&&r->rise>500&&r->pedal<.3)want=1;   /* the car's own rev-match */
    r->thr+=(want-r->thr)*fmin(1,dt/(quick?.015:want>r->thr?.035:.028));double th=r->thr;if(th<1e-6)th=r->thr=0;
    r->over=r->on&&th<.02&&r->rpm>CAR_IDLE*(r->over?1.45:1.9);
    f.fired=r->on&&!cut&&!lim&&!r->over;
    /* spool: the car's own boost, or the pages' models where it has none */
    SpecB sb;int turbo=1;if(r->kind){sb=b_spec(e);turbo=sb.turbo;}
    double rn=n,tg,tau;
    if(!isnan(r->realBoost)){tg=clampd(r->realBoost/FULL_BOOST,0,1);tau=.05;}
    else if(r->kind){double sp=clampd((rn-.22)/.33,0,1);tg=pow(th,.8)*sp*sp*(3-2*sp)*(cut?.7:1);tau=tg>r->boost?fmax(.05,sb.lag*(1.35-.7*rn)):.32;}
    else{tg=(cut||lim?0:th)*fmin(1,n*1.7);tau=tg>r->boost?.45:.22;}
    if(!turbo||!r->on)tg=0;
    r->boost+=(tg-r->boost)*lerpT(tau,dt);
    if(th>.5)r->armed=1;
    if(r->boost>(r->kind?.34:.45)&&th<.25&&r->armed){r->armed=0;r->bov=r->boost;f.ev|=EV_BOV;f.bovB=r->boost;}
    r->bov*=exp(-dt/.16);
    if(r->kind){
        double cv=b_curve(e,rn),fric=.040+.085*rn+.10*rn*rn+.085*(1-th)*clampd((rn-.10)/.2,0,1),idle=th<.08?clampd(fric/cv+1.1*(CAR_IDLE-r->rpm)/CAR_IDLE,0,.6):0;
        double ld=f.fired?fmax(pow(th,.75)*(turbo?.62+.38*r->boost:1),idle):0;f.torque=cv*ld-fric;
        double tgt=f.fired?fmax(.02+idle*.12,pow(th,.85)*(turbo?.62+.5*r->boost:1)):0;
        r->load+=(tgt-r->load)*fmin(1,dt/(f.fired?.022+.03*(1-fmin(1,rn)):.012));
        r->fuel=clampd(r->fuel+dt*(f.fired?1.6*th*rn:-.55),0,1);
    }
    f.rpm=r->erpm;f.thr=th;f.load=r->load;f.boost=r->boost;f.v=r->v;f.n0=n0;f.nUp=n0;f.cold=lim?.12:.85;f.bov=r->bov;f.fuel=r->fuel;
    f.cutFuel=r->over;f.cut=cut||lim;f.over=r->over;f.gear=r->arm>0?r->was:r->gear;f.on=r->on;
    return f;
}
/* a value on its way to a new one, as AudioParam.setTargetAtTime (tau s); the first time: there at once */
static double go(double *z,double to,double k){*z+=(to-*z)*k;if(fabs(to-*z)<1e-6)*z=to;return *z;}
#define RAMP(i) (g0[i]+(z[i]-g0[i])*(q+1)/n)
static void filtersA(Rig *r,float *L,float *R,float *PL,float *PR){   /* per 128 samples: they move after a change of view */
    int cab=(int)r->p[P_VIEW]==1,still=r->fxInit;double k=r->fxInit?lerpT(.05,BLOCK/r->sr):1,sr=r->sr,was[3];memcpy(was,r->fz,sizeof was);
    go(r->fz,cab?850:18000,k);go(r->fz+1,cab?5:0,k);go(r->fz+2,cab?1100:18000,k);
    if(!still||memcmp(was,r->fz,sizeof was)){bq_low(&r->f1,sr,r->fz[0],.5);bq_shelf(&r->f2,sr,160,r->fz[1]);bq_low(&r->f3,sr,r->fz[2],.5);}
    bq_run(&r->f1,L,R,BLOCK);bq_run(&r->f2,L,R,BLOCK);bq_run(&r->f3,PL,PR,BLOCK);
}
static void tone_set(Tone *t,double sr,double cut){
    memset(t,0,sizeof*t);t->cut=cut;double q[2]={.5412,1.3066};
    if(cut>0)for(int k=0;k<2;k++)bq_high(&t->hp[k],sr,cut,20*log10(q[k]));   /* SourceTone's two Butterworth stages */
}
/* gain: on 자동 the whole sound comes down by the ceiling itself, so the ceiling only acts on what the page would have clipped at 1
 * (owner 12-23: the synthesizers without the old sounds' correction). */
static void tone_run(Tone *t,double sr,float *L,float *R,int n,double ceil){
    if(t->cut>0){bq_run(&t->hp[0],L,R,n);bq_run(&t->hp[1],L,R,n);}
    double env=t->env,g=ceil,pk=0;for(int i=0;i<n;i++){float a=fabsf(L[i]),b=fabsf(R[i]);if(b>a)a=b;if(a>pk)pk=a;}
    if(pk<=1&&env<=ceil){if(g<1)for(int i=0;i<n;i++){L[i]=(float)(L[i]*g);R[i]=(float)(R[i]*g);}t->env=0;return;}   /* nothing to hold down: only the gain (an envelope under the ceiling never acts) */
    double rel=exp(-1/(sr*.05));
    for(int i=0;i<n;i++){double a=L[i]*g,b=R[i]*g,m=fmax(fabs(a),fabs(b));env=fmax(m,env*rel);double q=env>ceil?ceil/env:1;L[i]=(float)(a*q);R[i]=(float)(b*q);}
    t->env=env<1e-20?0:env;
}
static double soft(double x){double a=fabs(x);if(a<=.6)return x;double y=.6+.4*tanh_((a-.6)/.4);return x<0?-y:y;}   /* ShiftGuide.Beep.soft */
static unsigned ftz(void){   /* denormals off while we run: slow on some cores, inaudible on all */
#if defined(__aarch64__)
    unsigned long f;__asm__ volatile("mrs %0, fpcr":"=r"(f));__asm__ volatile("msr fpcr, %0"::"r"(f|1ul<<24));return (unsigned)f;
#elif defined(__arm__)
    unsigned f;__asm__ volatile("vmrs %0, fpscr":"=r"(f));__asm__ volatile("vmsr fpscr, %0"::"r"(f|1u<<24));return f;
#else
    return 0;
#endif
}
static void unftz(unsigned f){
#if defined(__aarch64__)
    __asm__ volatile("msr fpcr, %0"::"r"((unsigned long)f));
#elif defined(__arm__)
    __asm__ volatile("vmsr fpscr, %0"::"r"(f));
#else
    (void)f;
#endif
}
/* 페달 반응, block b of the unit: after the core made it (hits: its pops so far, which keep their own brightness) */
static void pedal_step(Pedal *w,double to,int b,double rpm,double thr,int hits,double dt){
    w->amt+=(to-w->amt)*lerpT(.05,dt);if(fabs(to-w->amt)<1e-3)w->amt=to;
    double x=thr<.33?(thr/.33-1)*clampd((rpm-1000)/800,0,1):pow((thr-.33)/.67,.8);   /* 0 at a third of the pedal; idling is left alone */
    w->gate=w->gate*exp(-dt/.16);if(x<0)x*=1-w->gate;
    w->tone+=(x-w->tone)*lerpT(x>w->tone?.012:.045,dt);
    w->peak=fmax(thr,w->peak*exp(-dt/.45));
    if(thr<.05&&w->peak>.22&&rpm>1700&&w->liftTo<=0&&w->armed){w->liftTo=clampd((w->peak-.1)/.6,.25,1)*clampd((rpm-1500)/2000,.3,1);w->armed=0;}
    if(thr>.2)w->armed=1;
    if(thr>.08||rpm<1300)w->liftTo=0;
    w->lift+=(w->liftTo-w->lift)*lerpT(.05,dt);w->liftTo*=exp(-dt/.75);if(w->liftTo<.01)w->liftTo=0;
    w->qt[b]=w->tone*w->amt*PEDAL_TONE;w->ql[b]=w->lift;w->qr[b]=rpm;w->qp[b]=thr;
    if(hits!=w->hits){w->hits=hits;w->gate=1;}
}
static void pedal_run(Pedal *w,double sr,float *L,float *R,int n){
    double ks=1-exp(-2*PI*PEDAL_SPLIT/sr),kv=1-exp(-BLOCK/sr/.35),hz=44100/sr,rise=1/(.005*sr),kl=1-exp(-2*PI*900/sr),
        c1=2*exp(-PI*70/sr)*cos(2*PI*165/sr),g1=-exp(-2*PI*70/sr),c2=2*exp(-PI*160/sr)*cos(2*PI*390/sr),g2=-exp(-2*PI*160/sr);
    for(int b=0;b<n/BLOCK;b++){
        float *l=L+b*BLOCK,*r=R+b*BLOCK;double e=0,t=w->qt[b],u=1./BLOCK;
        for(int i=0;i<BLOCK;i++)e+=l[i]*l[i]+r[i]*r[i];
        e=sqrt(e/(2*BLOCK));if(w->qp[b]>.12&&e>1e-4)w->lev+=(e-w->lev)*kv;    /* the engine under load: the murmur goes by it */
        double gl=pow(10,(t<0?3*t:t)/20),gh=pow(10,(t<0?11*t:5*t)/20),x=w->gl,y=w->gh,dx=(gl-x)*u,dy=(gh-y)*u,p=w->lo[0],q=w->lo[1];
        for(int i=0;i<BLOCK;i++){double v=l[i],z=r[i];x+=dx;y+=dy;p+=ks*(v-p);q+=ks*(z-q);l[i]=(float)(p*x+(v-p)*y);r[i]=(float)(q*x+(z-q)*y);}
        w->gl=gl;w->gh=gh;w->lo[0]=p;w->lo[1]=q;
        double A=w->amt*PEDAL_LIFT*w->lev*.063*hz,to=w->ql[b],inc=w->qr[b]/30/sr;
        if(to>1e-3||w->l0>1e-3||fabs(w->r1[0])+fabs(w->r2[0])>1e-6)for(int i=0;i<BLOCK;i++){   /* uneven, in time with the engine; every bump 5 ms round, no edge */
            w->ph+=inc;if(w->ph>=1){w->ph-=1;double k=rnd01(&w->rnd);w->ba=k<.3?.12:.35+.65*k*k;w->burst=1e-9;}
            double s=0,f=(i+1)*u;if(w->burst>0){w->burst+=rise;if(w->burst>=1)w->burst=0;else{s=sin_(PI*w->burst);s*=s*w->ba;}}
            s*=(1+.5*rnd1(&w->rnd))*(w->l0+(to-w->l0)*f)*hz*.5;
            double a=c1*w->r1[0]+g1*w->r1[1]+s*.030,d=c2*w->r2[0]+g2*w->r2[1]+s*.040;w->r1[1]=w->r1[0];w->r1[0]=a;w->r2[1]=w->r2[0];w->r2[0]=d;
            w->lp+=kl*(a+d-w->lp);double o=w->lp*(w->a0+(A-w->a0)*f);l[i]=(float)(l[i]+o);r[i]=(float)(r[i]+o);
        }
        w->l0=to;w->a0=A;
    }
}
/* The pages' graph after the core, one unit, in place: the result in L, R. */
static void mix(Rig *r,double vol,float *L,float *R,float *PL,float *PR){
    int n=r->unit;double sr=r->sr;float wl[MAXU],wr[MAXU];
    double k=r->fxInit?lerpT(.05,n/sr):1,kv=r->fxInit?lerpT(.03,n/sr):1,g0[6],*z=r->gz;memcpy(g0,z,sizeof g0);int v=(int)r->p[P_VIEW];
    if(!r->kind){
        int cab=v==1,tun=v==2,pq=1;double g=vol*vol*1.6;
        go(z,tun?.7:cab?.85:1,k);go(z+1,tun?.75:cab?.05:.07,k);go(z+2,cab?.62:tun?.7:1,k);go(z+3,cab?.08:tun?0:.3,k);go(z+4,g,kv);go(z+5,fmin(g,1),kv);
        if(!r->fxInit)memcpy(g0,z,sizeof g0);
        for(int q=0;q<n;q++){wl[q]=L[q]+PL[q];wr[q]=R[q]+PR[q];pq=pq&&PL[q]==0&&PR[q]==0;}
        float tl[MAXU],tr[MAXU];conv_run(r->cv[0],wl,wr,tl,tr);
        for(int q=0;q<n;q++){double d=RAMP(0),w=RAMP(1);L[q]=(float)(L[q]*d+tl[q]*w);R[q]=(float)(R[q]*d+tr[q]*w);}
        comp_run(r->cp[0],L,R,n);
        memcpy(wl,PL,n*sizeof*wl);memcpy(wr,PR,n*sizeof*wr);bq_run(&r->f4,wl,wr,n);
        if(pq&&conv_quiet(r->cv[1])){memset(wl,0,n*sizeof*wl);memset(wr,0,n*sizeof*wr);}
        conv_run(r->cv[1],wl,wr,tl,tr);
        if(!(pq&&conv_quiet(r->cv[1]))){   /* no pop for the echo's whole length: this path is silent */
            for(int q=0;q<n;q++){double d=RAMP(2),w=RAMP(3);PL[q]=(float)(PL[q]*d+tl[q]*w);PR[q]=(float)(PR[q]*d+tr[q]*w);}
            comp_run(r->cp[1],PL,PR,n);
        }
        for(int q=0;q<n;q++){double a=RAMP(4),b=RAMP(5);L[q]=(float)(L[q]*a+PL[q]*b);R[q]=(float)(R[q]*a+PR[q]*b);}
        r->hits=a_hits(r->a);
    }else{
        static const double WET[3]={0,.30,.62},VW[4]={1,.28,.7,1.25};int sp=(int)r->p[P_SPACE];SpecB s=b_spec(b_now(r->b));double kw=r->fxInit?lerpT(.08,n/sr):1;
        go(z,sp==1?WET[1]*VW[v]*s.wet:0,kw);go(z+1,sp==2?WET[2]*VW[v]*s.wet:0,kw);go(z+2,s.level,kw);if(!r->fxInit)memcpy(g0,z,sizeof g0);
        if(z[0]>0||z[1]>0||g0[0]>0||g0[1]>0){
            float hl[MAXU],hr[MAXU];memcpy(hl,L,n*sizeof*hl);memcpy(hr,R,n*sizeof*hr);bq_run(&r->f4,hl,hr,n);
            for(int c=0;c<2;c++)if(z[c]>0||g0[c]>0){conv_run(r->cv[c],hl,hr,wl,wr);for(int q=0;q<n;q++){double w=RAMP(c);L[q]=(float)(L[q]+wl[q]*w);R[q]=(float)(R[q]+wr[q]*w);}}
        }
        comp_run(r->cp[0],L,R,n);r->hits=b_hits(r->b);
        if(z[2]!=1||g0[2]!=1)for(int q=0;q<n;q++){double w=RAMP(2);L[q]=(float)(L[q]*w);R[q]=(float)(R[q]*w);}
    }
    r->fxInit=1;
}
static void unit(Rig *r,const Out *o,int at,int total,const float *beep,float *L,float *R){
    int n=r->unit;double sr=r->sr,dt=BLOCK/sr;
    float PL[MAXU],PR[MAXU];Spec s=spec(r);double vol=clampd(o->volume,0,2);
    double z0[MAXU/BLOCK+1];z0[0]=r->master;int pedal=r->p[P_PEDAL]>0||r->pd.amt>0;
    for(int i=0,b=0;i<n;i+=BLOCK,b++){
        if(r->swapping){r->duck-=dt/.05;if(r->duck<=0){r->duck=0;a_load(r->a,(int)r->p[P_ENGINE],r->p+P_A);r->engine=(int)r->p[P_ENGINE];r->swapping=0;s=spec(r);}}
        else if(r->duck<1)r->duck=fmin(1,r->duck+dt/.09);
        Frame f=step(r,s,dt);r->master+=((r->on?1:0)-r->master)*lerpT(.15,dt);z0[b+1]=r->master*r->duck;
        if(!b)z0[0]=r->mean;
        if(r->kind)b_render(r->b,&f,vol,L+i,R+i),r->lap?lap_fuel(r->lap,f.fuel):(void)(r->fuel=f.fuel);
        else{a_render(r->a,&f,L+i,R+i,PL+i,PR+i);filtersA(r,L+i,R+i,PL+i,PR+i);}
        if(pedal)pedal_step(&r->pd,r->p[P_PEDAL],b,r->rpm,f.thr,r->kind?b_hits(r->b):a_hits(r->a),dt);
    }
    r->mean=z0[n/BLOCK];
    mix(r,vol,L,R,PL,PR);
    if(pedal){pedal_run(&r->pd,sr,L,R,n);if(r->pd.amt<=0)pedal_rest(&r->pd);}
#ifdef PAGE_OUT
    PAGE_OUT(L,R,n);         /* tests/native/cli.c: the pages' own output */
#endif
    /* the app's own stage: engine off / the voices' yield, the beep, 저음, the ceiling, the output's fades */
    for(int q=0;q<n;q++){
        int b=q/BLOCK;double m=z0[b]+(z0[b+1]-z0[b])*(q%BLOCK+1)/BLOCK,x=(at+q+1)/(double)total;m*=o->y0+(o->y1-o->y0)*x;
        L[q]=(float)(L[q]*m);R[q]=(float)(R[q]*m);
        if(beep){L[q]=(float)soft(L[q]+beep[at+q]);R[q]=(float)soft(R[q]+beep[at+q]);}
        if(!isfinite(L[q]))L[q]=0;if(!isfinite(R[q]))R[q]=0;
    }
    double cut=o->cut,ceil=o->tone?CEIL_SRC:1;
    if(!r->toned){tone_set(&r->t,sr,cut);r->toned=1;}
    else if(!r->fading&&cut!=r->t.cut){r->old=r->t;tone_set(&r->t,sr,cut);r->fading=8192;}   /* the new one warms up, then over in 4096 */
    if(r->fading){
        float a[MAXU],b[MAXU];memcpy(a,L,n*sizeof*a);memcpy(b,R,n*sizeof*b);tone_run(&r->old,sr,a,b,n,ceil);tone_run(&r->t,sr,L,R,n,ceil);
        for(int q=0;q<n;q++){double w=clampd((4096-(r->fading-q))/4096.0,0,1);L[q]=(float)(a[q]+(L[q]-a[q])*w);R[q]=(float)(b[q]+(R[q]-b[q])*w);}
        r->fading=r->fading>n?r->fading-n:0;
    }else tone_run(&r->t,sr,L,R,n,ceil);
    for(int q=0;q<n;q++){double x=(at+q+1)/(double)total,g=o->g0+(o->g1-o->g0)*x;L[q]=(float)(L[q]*g);R[q]=(float)(R[q]*g);}
}
int rig_render(Rig *r,int n,const Out *o,const float *beep,float *L,float *R){
    if(n%r->unit||r->engine<0)return 0;
    if(!r->on&&r->master<1e-4&&!beep){   /* engine off and faded: silence, and nothing to compute */
        r->master=0;r->mean=0;memset(L,0,n*sizeof*L);memset(R,0,n*sizeof*R);return 1;}
    unsigned f=ftz();for(int i=0;i<n;i+=r->unit)unit(r,o,i,n,beep,L+i,R+i);unftz(f);return 1;
}
int rig_wants(Rig *r){return r->kind&&r->engine>=0&&(int)r->p[P_MODE]!=M_PHYS?((int)r->p[P_MODE]==M_LOOP?1:2):0;}
void rig_bank(Rig *r,Bank *b,const double *p){if(!r->kind||p[P_ENGINE]!=r->p[P_ENGINE]||p[P_MUFF]!=r->p[P_MUFF]||p[P_PIPE]!=r->p[P_PIPE])bank_free(b);else b_bank(r->b,b);}
double rig_rpm(Rig *r){return r->erpm;}
int rig_flames(Rig *r){return r->hits;}
/* ---- the silent measurement (TEST synthbench, the K88 check): CPU s of this thread per s of sound, whole path, into a buffer */
#include <time.h>
static double cpu(void){struct timespec t;clock_gettime(CLOCK_THREAD_CPUTIME_ID,&t);return t.tv_sec+t.tv_nsec*1e-9;}
/* out: physics, loops, grains (B only), seconds to bake the loops and the ramps */
int rig_bench(int kind,int engine,double sr,double sec,double pedal,double *out){
    int u=2048,n=(int)(sec*sr/u);if(n<1)n=1;for(int i=0;i<5;i++)out[i]=0;
    Rig *r=rig_new(kind,sr,u);float *L=malloc(u*sizeof(float)),*R=malloc(u*sizeof(float));if(!r||!L||!R){rig_free(r);free(L);free(R);return 0;}
    double p[P_N]={0};p[P_ENGINE]=engine;p[P_FIT]=1;
    if(!kind)a_default(engine,p+P_A);else{for(int i=0;i<4;i++)p[P_USER+i]=1;p[P_PIPE]=1;p[P_MUFF]=.35;p[P_ROUGH]=1;p[P_MODE]=M_PHYS;p[P_LOOPS]=6;p[P_GRAIN]=4;p[P_SPACE]=1;p[P_POPS]=b_pops(engine);p[P_CRACK]=p[P_WHINE]=p[P_CLACK]=.65;}
    int foot=pedal>=0;if(foot)p[P_PEDAL]=pedal;
    Car c={6100,1,1.2,80,6500,.08,3,1};Out o={1,1,1,150,1,1,1};
    for(int m=0;m<(kind&&!foot?3:1);m++){
        if(m){double t=cpu();Bank *b=bank_make(engine,sr,.35,1,m,1,0,0);out[2+m]=cpu()-t;if(!b)break;p[P_MODE]=m-1;rig_param(r,p);rig_bank(r,b,p);}else rig_param(r,p);
        for(int i=0;i<8;i++){rig_car(r,&c);rig_render(r,u,&o,0,L,R);}
        double t=cpu();for(int i=0;i<n;i++){c.rpm=6000+(i&7)*20;if(foot)c.pedal=(i&31)<20;rig_car(r,&c);rig_render(r,u,&o,0,L,R);}out[m]=(cpu()-t)*sr/((double)n*u);
    }
    rig_free(r);free(L);free(R);return 1;
}
