/* 시연 주행 (the phone's 미리듣기, owner 12-23): the pages' own cars, left out of the synthesizers themselves, and their demo drives:
 * A (synth_a.html) EngineCore.physics, swing, shiftTo, setMode and PLAN, over in 25 s and again; B (engine-dsp.js) Vehicle and
 * Driver's lap. Equations and constants unchanged, so the rpm runs as on the page (tests/native/lap.mjs). */
#include "synth.h"
typedef struct{double up,down;int gears;double top,acc,rev,lope;int cyl;}CarA;
static const CarA CA[A_ENGINES]={{.75,1.5,6,250,6.5,2.3,.03,4},{.8,1.5,6,240,6.5,2.5,.04,4},{.7,1.4,6,280,7,2.6,.015,6},{.8,1.5,6,290,8,3.5,.05,8},{.5,1,7,325,10,4.5,.02,8},{.38,.75,7,350,14,4.3,.03,10},{.55,1.1,7,340,9.5,4.7,.012,12},{.7,1.3,5,185,7,2.5,.05,2}};
typedef struct{double tq,J,mass,cda,launch;int gears;double r[7];}CarB;
static const CarB CB[B_ENGINES]={
    {215,.095,1180,.62,5200,6,{3.13,2.05,1.48,1.16,.97,.81}},{400,.13,1420,.7,4300,6,{3.64,2.38,1.76,1.35,1.06,.84}},{560,.16,1540,.72,4600,6,{3.83,2.36,1.69,1.31,1,.79}},
    {470,.115,1420,.7,5600,7,{3.75,2.38,1.72,1.34,1.08,.88,.71}},{660,.25,1640,.76,3400,6,{2.97,2.07,1.43,1,.84,.66}},{540,.115,1430,.7,5200,7,{3.08,2.19,1.63,1.29,1.03,.84,.69}},
    {355,.038,620,1.05,11500,7,{2.9,2.25,1.82,1.53,1.32,1.16,1.03}},{720,.15,1600,.74,5000,7,{3.6,2.4,1.75,1.37,1.1,.9,.74}},{320,.085,1240,.62,5400,5,{3.48,2.02,1.39,1,.76}},
    {470,.09,1260,.80,5200,6,{3.27,2.21,1.75,1.415,1.176,1.006}}};
struct Lap{
    int kind,e,gear;double rpm,v,thr;                 /* both */
    double inThr,inBrk;                               /* the driver's pedals */
    int32_t seed;
    /* A */
    double t,crank,flare,wob,demand,hold,spool,bov;int at,modeA,limiting,over,sh,up,blip;double shT,shut,wind;
    /* B */
    int run;double tState,since,load,boost,fuel,idleI,limT,slip,nz,wd;int lim,cutFuel,spin,bovLock,sOn,sFrom,sTo,sUp,sDn,sDone;double sT,sClose;int leg;double legT;
};
Lap *lap_new(int kind,int e,int crank,int32_t seed){
    Lap *l=calloc(1,sizeof*l);if(!l)return 0;l->kind=kind;l->e=e;l->seed=seed;l->at=-1;l->since=1;
    if(!kind){if(crank)l->crank=.75;else l->rpm=a_spec(e).idle;}
    else if(!crank){l->run=1;l->tState=1.6;l->rpm=b_spec(e).idle;l->idleI=.02;}
    return l;
}
/* ---- A ---- */
static double ratioA(const Lap *l,Spec s,int g){const CarA *c=CA+l->e;return s.limit/(c->top*pow(g/(double)c->gears,.72)*.2778);}
static int shiftA(Lap *l,Spec s,int g){   /* 1: an upshift */
    if(g<1||g>CA[l->e].gears||(l->sh&&l->shT<s.shift))return 0;
    if(l->v*ratioA(l,s,g)>s.limit*1.02)return 0;
    l->up=g>l->gear;l->gear=g;l->sh=1;l->shT=l->shut=l->wind=0;l->blip=0;return l->up;
}
static void swing(Lap *l,Spec s,double dt,double target,double eff,double curve,double drag){
    double T=s.shift,close=.05+T*.7,rev=CA[l->e].rev,power=rev*s.limit*eff*curve-drag*(1-.55*eff);
    if(l->shut==0){
        l->rpm+=power*dt;
        if(l->up?l->shT>T:l->shT>T*.5&&(l->rpm>target*.985||l->shT>.45))l->shut=l->shT;
        l->blip=!l->up&&l->shut==0&&l->shT>T*.5;return;
    }
    double c=fmin(1,(l->shT-l->shut)/close),cap=(4+1.6*rev)*s.limit/9.55*c,dw=(l->rpm-target)/9.55,m=cap*.6/2600;
    l->wind=clampd(l->wind+dw*dt,-m,m);
    l->rpm+=(power-clampd(2600*l->wind+26*dw,-cap,cap)*9.55)*dt;
    if(l->shT-l->shut>close+.45)l->sh=0;
}
/* s, throttle, brake, N 0 / A 1 (-1: as it is) */
static const struct{double t,thr,brk;int mode;}PLAN[]={{0,0,0,0},{2.2,.8,0,-1},{2.5,0,0,-1},{3.3,1,0,-1},{3.65,0,0,-1},{4.6,1,0,-1},{6.2,0,0,-1},{7.8,0,0,1},{8.2,1,0,-1},{20,0,0,-1},{20.6,0,.8,-1},{24,0,0,-1},{25,0,0,0}};
#define PLANS (int)(sizeof PLAN/sizeof*PLAN)
static void stepA(Lap *l,double dt,double phase,Frame *f){
    Spec e=a_spec(l->e);const CarA *c=CA+l->e;
    while(l->at+1<PLANS&&PLAN[l->at+1].t<=l->t+1e-9){l->at++;l->inThr=PLAN[l->at].thr;l->inBrk=PLAN[l->at].brk;int m=PLAN[l->at].mode;
        if(m==0)l->modeA=l->gear=0;else if(m==1){l->modeA=1;if(!l->gear){l->gear=1;if(l->v>1)while(l->gear<c->gears&&l->v*ratioA(l,e,l->gear)>e.limit*.8)l->gear++;}}}
    if(l->at==PLANS-1){l->t=0;l->at=0;}   /* the page stops here; again from its first line, the same as the last */
    l->t+=dt;
    if(l->sh)l->shT+=dt;
    int cutting=l->sh&&l->up&&l->shT<e.shift*1.15;double T=l->inThr,B=l->inBrk,want=cutting?T*.4:l->sh&&l->blip?1:T;
    l->thr+=(want-l->thr)*(1-exp(-dt/(l->sh&&want<l->thr?.028:.035)));if(l->thr<1e-9)l->thr=0;
    double n=l->rpm/e.limit,curve=.55+1.1*n-.75*n*n;
    if(l->rpm>e.limit){if(!l->limiting)f->ev|=EV_LIM;l->limiting=1;}else if(l->rpm<e.limit*.978)l->limiting=0;
    f->cut=l->limiting||cutting;f->cold=l->limiting?.12:.85;f->n0=n;
    l->over=l->crank<=0&&l->thr<.02&&l->rpm>e.idle*(l->over?1.45:1.9);f->over=l->over;
    double acc=c->acc*1.9,eff=f->cut?0:l->thr,drag=e.limit/c->down*(.3+.9*n);
    if(l->crank>0){
        l->crank-=dt;l->rpm+=(230+45*sin(phase*6.283*c->cyl)-l->rpm)*dt*14;
        if(l->crank<=0){l->rpm=e.idle*.8;l->flare=.28;}
    }else{
        l->flare=fmax(0,l->flare-dt);l->wob+=(rnd1(&l->seed)*c->lope-l->wob)*dt*5;
        double idle=e.idle*(1+l->wob),free=e.limit/c->up*(eff+(l->flare>0?.35:0))*curve-drag*(1-.55*eff);
        if(l->rpm<idle*1.25&&l->thr<.1&&!(l->flare>0))free=(idle-l->rpm)*5;
        if(l->gear){
            double r1=ratioA(l,e,1),k=ratioA(l,e,l->gear),lock=l->v*k,g1=k/r1,top=c->top*.2778;
            double aero=1.1*(l->v/top)*(l->v/top)*acc*(ratioA(l,e,c->gears)/r1)*.85,a=-aero-.15-B*10;
            double grip=!l->sh?1:l->shut!=0?fmin(1,(l->shT-l->shut)/(.05+e.shift*.7)):0;
            a+=grip*(eff*acc*g1*curve-(l->thr<.1?1.6*g1*n:0));l->v=fmax(0,l->v+a*dt);
            double launch=idle+eff*e.limit*.38,target=fmax(fmax(lock,lock<launch?launch:0),idle);
            if(l->sh)swing(l,e,dt,target,eff,curve,drag);
            else l->rpm+=(target-l->rpm)*(1-exp(-dt/(lock<launch?.16:.018)));
            if(l->modeA&&grip>=1){
                l->demand=fmax(T,l->demand*exp(-dt/3));
                double upAt=e.limit*(.42+.55*pow(l->demand,.8)),dn=e.limit*(.24+.24*fmax(l->thr,B*.8));l->hold=fmax(0,l->hold-dt);
                if(T>.08&&l->rpm>upAt&&l->gear<c->gears&&l->hold<=0&&lock>launch*.9){if(shiftA(l,e,l->gear+1)){f->ev|=EV_UP;f->nUp=l->rpm/e.limit;}l->hold=.45;}
                else if(lock<dn&&l->gear>1&&l->hold<=0){shiftA(l,e,l->gear-1);l->hold=.35;}
            }
        }else{l->rpm+=free*dt;l->v=fmax(0,l->v-(.6+B*9)*dt);l->sh=0;}
        l->rpm=fmax(l->rpm,e.idle*.55);
    }
    double sp=eff*fmin(1,n*1.7);l->spool+=(sp-l->spool)*(1-exp(-dt/(sp>l->spool?.45:.22)));
    if(l->spool>.45&&l->thr<.25&&l->bov<.01)l->bov=l->spool;
    l->bov*=exp(-dt/.16);
    f->crank=l->crank>0;f->on=!f->crank;f->boost=l->spool;f->bov=l->bov;
}
/* ---- B ---- */
static double gearRpm(const Lap *l,SpecB s,int g){return g?l->v/s.wheel*CB[l->e].r[g-1]*s.final*9.5493:0;}
static void shiftB(Lap *l,SpecB s,int g,Frame *f){
    if(!l->run||(l->sOn&&l->sT<.03))return;
    int from=l->sOn?l->sTo:l->gear;g=clampi(g,0,CB[l->e].gears);if(g==from)return;
    if(g>0&&g<from&&gearRpm(l,s,g)>s.red*1.02)return;
    l->sOn=1;l->sT=l->sClose=0;l->sFrom=from;l->sTo=g;l->sUp=g>from&&from>0;l->sDn=g<from&&g>0;l->sDone=0;l->since=0;f->ev|=g>from?EV_UP:EV_DOWN;
}
static const double LEG[12][2]={{1,0},{0,.95},{.32,0},{1,0},{0,0},{1,0},{0,.7},{.45,0},{.12,0},{1,0},{0,1},{.25,0}};
static int legOver(const Lap *l,double red){
    double t=l->legT;int g=l->gear;
    switch(l->leg){case 0:return (g>=5&&l->rpm>red*.93)||t>13;case 1:return (g<=2&&l->rpm<red*.62)||t>5;case 2:return t>1.3;case 3:return t>3.4;case 4:return t>.7;
        case 5:return (g>=4&&l->rpm>red*.95)||t>6;case 6:return (g<=3&&l->rpm<red*.66)||t>4;case 7:return t>1.1;case 8:return t>.5;case 9:return t>4.5;case 10:return l->v<14||t>6;default:return t>1;}
}
static void stepB(Lap *l,double dt,Frame *f){
    SpecB e=b_spec(l->e);const CarB *c=CB+l->e;
    if(l->run&&l->tState>1.1){
        l->legT+=dt;if(legOver(l,e.red)){l->leg=(l->leg+1)%12;l->legT=0;}
        l->inThr+=clampd(LEG[l->leg][0]-l->inThr,-dt/.08,dt/.22);l->inBrk+=clampd(LEG[l->leg][1]-l->inBrk,-dt/.10,dt/.15);
    }
    double thr=l->run&&l->tState>1.1?l->inThr:0,brk=l->run&&l->tState>1.1?l->inBrk:0;
    l->tState+=dt;l->since+=dt;double rn=l->rpm/e.red;int cut=0,blip=0;
    if(!l->run){
        l->rpm+=(235+45*sin(l->tState*38)-l->rpm)*fmin(1,dt*14);l->load=.05;f->crank=1;
        if(l->tState>.85){l->run=1;l->tState=0;l->idleI=.1;f->crank=0;}
        l->v=fmax(0,l->v-3*dt);return;
    }
    f->on=1;
    double eng=1;
    if(l->sOn){
        l->sT+=dt;eng=0;
        if(!l->sDone&&l->sT>e.shift*.5){l->gear=l->sTo;l->sDone=1;}
        if(l->sUp)cut=l->sT<e.shift*1.15;
        if(l->sDn&&l->sDone){if(l->rpm<gearRpm(l,e,l->sTo)*.985&&l->sT<.45)blip=1;else if(l->sClose==0)l->sClose=l->sT;}
        else if(!l->sDn&&l->sT>e.shift&&l->sClose==0)l->sClose=l->sT;
        if(l->sClose>0){double k=(l->sT-l->sClose)/(.05+e.shift*.7);eng=clampd(k,0,1);if(k>=1){l->sOn=0;eng=1;}}
    }else if(l->gear==0){if(thr>.05)shiftB(l,e,1,f);}
    else if(l->since>.28){
        double up=e.red*(.50+.475*pow(thr,1.3)),dn=e.red*(brk>.1?.50:.26+.24*thr);
        if(l->rpm>up&&l->gear<c->gears&&thr>.02&&l->slip<40)shiftB(l,e,l->gear+1,f);
        else if(l->gear>1&&gearRpm(l,e,l->gear)<dn&&gearRpm(l,e,l->gear-1)<e.red*(brk>.1?.93:.86))shiftB(l,e,l->gear-1,f);
    }
    double pedal=blip?1:cut?thr*.4:thr;l->thr+=(pedal-l->thr)*fmin(1,dt/(pedal>l->thr?.035:.028));if(l->thr<1e-9)l->thr=0;
    double th=l->thr;
    if(e.turbo){
        double sp=clampd((rn-.22)/.33,0,1),tg=pow(th,.8)*sp*sp*(3-2*sp)*(cut?.7:1);
        l->boost+=(tg-l->boost)*dt/(tg>l->boost?e.lag*(1.35-.7*rn):.32);
        if(l->boost>.34&&th<.25&&(l->since>.05||l->sOn)&&!l->bovLock){f->ev|=EV_BOV;f->bovB=l->boost;l->boost*=.45;l->bovLock=1;}
        if(th>.5)l->bovLock=0;
    }
    double fric=.040+.085*rn+.10*rn*rn+.085*(1-th)*clampd((rn-.10)/.2,0,1),curve=b_curve(l->e,rn);
    double warm=l->tState<1.6?1+.75*fmax(0,1-l->tState/.5)+.12*(1-l->tState/1.6):1,err=(e.idle*warm-l->rpm)/e.idle,idleThr=0;
    l->idleI=clampd(l->idleI+err*dt*.7,-.08,.12);
    if(th<.08)idleThr=clampd(fric/curve+l->idleI+1.1*err,0,.6);else l->idleI*=1-2*dt;
    l->cutFuel=th<.02&&l->tState>1&&l->rpm>e.idle*(l->cutFuel?1.45:1.9);
    if(l->lim){l->limT-=dt;if(l->limT<=0&&l->rpm<e.red*.965)l->lim=0;}
    else if(l->rpm>e.red*1.004){l->lim=1;l->limT=.04;f->ev|=EV_LIM;}
    int fired=!(cut||l->cutFuel||l->lim);
    double na=e.turbo?.62+.38*l->boost:1,tcs=l->spin?clampd(1-(l->rpm-c->launch)/(e.red*.10),.30,1):1,ld=fired?fmax(pow(th,.75)*na*tcs,idleThr):0,T=c->tq*(curve*ld-fric);
    l->nz+=(rnd01(&l->seed)-.5-l->nz)*.08;T+=c->tq*l->nz*(.10+.05*th)*(fired?1:.3);
    int light=c->mass<800;double Tc=0,J=c->J,m=(c->mass+75)*(light?1:.72);
    if(l->gear>0&&eng>0){
        double ratio=c->r[l->gear-1]*e.final,wg=l->v/e.wheel*ratio,dw=l->rpm/9.5493-wg,cap=c->tq*2.4*eng,grip=m*9.8*(light?1.25:.82)*e.wheel/ratio;l->slip=fabs(dw);
        l->spin=cap>grip*1.05&&dw>e.red*.004&&l->gear==1;cap=fmin(cap,grip*1.05);
        if(wg*9.5493<c->launch*.9&&dw>0){double k=clampd((l->rpm-e.idle*1.12)/(c->launch-e.idle*1.12),0,1.4);cap=fmin(cap,c->tq*(.10+1.15*k*k)*(th>.02||wg*9.5493>e.idle?1:.25));}
        if(dw<0&&l->rpm<e.idle*1.15&&th<.02)cap*=.2;
        double Ks=J*2600,Kd=J*26;l->wd=clampd(l->wd+dw*dt,-cap/Ks,cap/Ks);Tc=clampd(Ks*l->wd+Kd*dw,-cap,cap);
    }else{l->wd*=.8;l->slip=0;l->spin=0;}
    l->rpm+=(T-Tc)/J*dt*9.5493;
    if(l->rpm<e.idle*.6)l->rpm+=(e.idle*.65-l->rpm)*fmin(1,dt*11);
    double drv=l->gear>0?Tc*c->r[l->gear-1]*e.final*.9/e.wheel:0,drag=.61*c->cda*l->v*l->v+(l->v>.1?m*.13:0),brake=brk*m*(light?26:11.5)*(l->v>.05?1:0);
    l->v=fmax(0,l->v+(drv-drag-brake)/m*dt);
    double tgt=fired?fmax(.02+idleThr*.12,pow(th,.85)*(e.turbo?.62+.5*l->boost:1)*(.35+.65*tcs)):0;
    l->load+=(tgt-l->load)*fmin(1,dt/(fired?.022+.03*(1-rn):.012));
    l->fuel=clampd(l->fuel+dt*(fired?1.6*th*rn:-.55),0,1);
    f->fired=fired;f->cutFuel=l->cutFuel;f->cut=cut||l->lim;f->torque=T/c->tq;
}
void lap_step(Lap *l,int e,double dt,double phase,Frame *f){
    memset(f,0,sizeof*f);
    if(e!=l->e){   /* another engine in the same drive: as the page's load */
        l->e=e;
        if(!l->kind){Spec s=a_spec(e);l->sh=0;l->rpm=fmin(l->rpm,s.limit);l->gear=clampi(l->gear,0,CA[e].gears);l->v=l->gear?l->rpm/ratioA(l,s,l->gear):0;}
        else{SpecB s=b_spec(e);l->rpm=l->run?s.idle*1.3:0;l->gear=clampi(l->gear,0,CB[e].gears);l->v*=.5;
            l->thr=l->load=l->boost=l->wd=l->tState=l->idleI=l->limT=l->fuel=l->slip=l->nz=0;l->since=1;l->sOn=l->lim=l->cutFuel=0;}
    }
    if(l->kind)stepB(l,dt,f);else stepA(l,dt,phase,f);
    f->rpm=l->rpm;f->thr=l->thr;f->load=l->load;if(l->kind)f->boost=l->boost;f->v=l->v;f->fuel=l->fuel;f->gear=l->gear;
}
void lap_fuel(Lap *l,double fuel){l->fuel=fuel;}
void lap_now(const Lap *l,double *o){o[0]=l->rpm;o[1]=l->inThr;o[2]=l->inBrk;o[3]=l->gear;o[4]=l->v*3.6;}
