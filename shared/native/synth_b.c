/* "레이싱 엔진음 합성기": its EngineCore, Extras, recordBank, LoopPlayer, GrainPlayer, PassBy and EngineRig's mix (engine-dsp.js).
 * Left out: Vehicle and Driver (lap.c), PhoneBoost, the screens' own figures. */
#include "synth.h"
#define TAB 4096
#define CYL 12
#define DN 4.656612873077393e-10
typedef struct{
    int n;double fire[CYL];int bank[CYL];double runner[CYL],tau,sharp,disp,rough,spread,uel,sec,asym,asymG,yc,x,lp,steep,tail,muff,noise,nlp,jet,hp,rad;
    struct{double g,f[3],q[3],noise,snap;}in;
    double mech,whine,blk,block,tickR;
    struct{int n;double hum,decay,rough,grit,cyl[CYL],modes[4][3];}k;
    double cabin[6];struct{double g,f,lag;int flutter;}tb;int rotary;
    double idle,red,tq,wheel,final,shift,curve[8][2],pop;double lv[4][8];
    struct{double gear,fd,clack,lvl;        /* a race car (gear 0: none): the input gears' and the final drive's lines, the dogs' knock, the upshift's crack */
        double bright,body,tail,hits,down;  /* the crack: its edge, low body, tail in s, charges that go off after the first, a downshift's share */
        double air,tilt,lp,pit,wet,level;   /* wind and body noise; the exhaust's tilt in dB and lowest pass in Hz; the whine's pitch; its share of 공간; the whole against the other engines */
        double on[12],off[12];}ra;          /* the half orders 0.5 to 6 as heard inside, pulling and coasting */
}Eng;
#define F2 {0,90,180,270,360,450,540,630}
#define F4 {0,180,360,540}
#define F6 {0,120,240,360,480,600}
#define ALT {0,1,0,1,0,1,0,1,0,1,0,1}
static const Eng E[B_ENGINES]={
    {4,F4,{0},{.74,.92,.76,.94},1.8,.5,.8,.075,.05,0,1.3,0,0,1.9,0,4600,.5,.24,.30,.3,600,.05,62,.6,{1,{277,614,1357},{2.1,2.95,1.97},.72,.1},.8,0,1.75,150,.8,
        {4,0,.86,.73,.4,{1.12,.58,.90,1.40},{{105,.92,.16},{240,1.08,.29},{520,1.33,1.17},{1050,1.5,.92}}},{.62,.66,.89,.75,1,1700},{0},0,
        900,8800,215,.31,4.3,.10,{{0,.45},{.12,.55},{.35,.82},{.6,.92},{.75,1},{.9,.97},{1,.86},{1.1,.6}},.35,
        {{11.8,11.4,10.7,10.2,8.9,6.1,2.9,-.6},{19.2,15.4,13.3,11.6,10,8.8,6.2,2.2},{-.9,-2.5,-3,-3.1,-2.1,.4,3.1,5.3},{-4.4,-2.1,-.8,-.2,.3,1.1,2.4,3.5}},{0}},
    {4,F4,{0},{.40,.44,1.14,1.20},1.2,.46,.95,.08,.18,.18,1.85,0,0,1.55,0,4200,.65,.24,.34,.09,2600,.28,70,.15,{.7,{150,330,780},{1.86,2.17,1.55},.4,.77},.9,0,2,125,.8,
        {4,.06,2.2,.83,.2,{1.17,.87,.56,1.40},{{90,1.35,.29},{205,1.6,.38},{440,1.97,1.1},{900,2.2,.82}}},{.62,.75,.81,.75,1,1700},{1,6200,.55,1},0,
        800,7400,400,.316,3.9,.13,{{0,.55},{.2,.62},{.4,.95},{.5,1},{.75,.98},{.9,.86},{1,.74},{1.1,.5}},.7,
        {{13.3,9.9,8.2,6.3,3.7,1.9,1.3,.2},{21.2,15.3,12.4,9.2,5.4,3.5,3.1,2.6},{-5,-5,-4.3,-2.9,-.8,.9,1.4,2},{-5,-1.9,-.2,.8,1.8,2.2,2,1.9}},{0}},
    {6,F6,ALT,{.48,.52,.46,.53,.50,.47},1.2,.34,.94,.055,.05,0,1.05,.05,.18,1.4,.4,8200,.65,.32,.30,.16,1400,.10,110,.4,{.8,{175,400,910},{3,4,2.6},.6,0},.8,0,.9,130,0,
        {0},{0},{.95,7000,.45,0},0,
        850,8000,560,.327,3.55,.12,{{0,.55},{.2,.65},{.4,.92},{.55,1},{.8,.98},{.92,.9},{1,.78},{1.1,.5}},.5,
        {{13.5,10,9.7,10.1,10.3,11.5,12.5,12.1},{21.9,18.3,17.5,17.1,16.9,17.5,17.3,16.7},{0,.4,-.5,-1.5,-1.9,-2.2,-2.2,-1.5},{-3.3,-1.5,-.6,-.6,-1.1,-1.5,-1.3,-.5}},{0}},
    {6,F6,ALT,{.47,.55,.51,.43,.58,.49},.6,.38,1.1,.075,.18,0,1.22,.2,.12,2.1,.42,5400,.6,.5,.18,.10,800,.06,58,.45,{1.15,{300,640,1480},{3.4,4.5,3},.55,0},1.1,0,.8,140,0,
        {0},{0},{0},0,
        900,9000,470,.345,3.97,.06,{{0,.45},{.12,.55},{.35,.8},{.55,.92},{.7,1},{.9,.95},{1,.86},{1.1,.6}},.6,
        {{15.6,11.6,9.8,9.8,10.2,9.2,7.1,5.5},{23.5,18.4,15.8,15.3,14.2,10.7,8,8},{-.1,-.5,-1.1,-1.7,-1.6,-.2,1.6,2.9},{-2.2,-.8,.4,.3,.4,1.6,2.2,2.1}},{0}},
    {8,F2,{0,1,1,0,1,0,0,1},{.82,.96,.88,1.02,.80,.94,.90,1.00},1.2,.4,.38,.075,.11,0,1.43,.15,.11,2.05,.14,7600,.45,.7,.24,.08,700,.07,125,.7,{.75,{110,240,565},{2.6,3,2.2},.6,0},.7,0,1.1,95,0,
        {0},{0},{0},0,
        720,6800,660,.345,3.55,.15,{{0,.6},{.12,.7},{.35,.9},{.6,1},{.75,.97},{.9,.88},{1,.76},{1.1,.5}},.8,
        {{22.1,18.1,15.6,13.4,12.2,13.4,13.8,12.3},{31.2,27.7,26.8,25.4,22.9,21.5,20.9,20.8},{-1.9,-2.6,-2.7,-2.1,-1.5,-1.2,-.6,.7},{-3.7,-3.8,-3.1,-2.3,-1.4,-.4,.4,1.1}},{0}},
    {8,F2,ALT,{.46,.49,.43,.47,.48,.45,.50,.46},.8,.22,.5,.06,.045,0,1.7,.2,.42,1.45,.06,10000,.6,.3,.14,.3,620,.16,100,.5,{1,{320,700,1650},{3.4,4.5,3},.5,0},.9,0,.7,150,0,
        {0},{0},{0},0,
        950,9000,540,.345,4.44,.05,{{0,.45},{.12,.55},{.35,.82},{.55,.93},{.68,1},{.88,.94},{1,.84},{1.1,.6}},.6,
        {{11.2,8.6,8.3,8.1,7.5,7.7,8.4,8.1},{19.9,17,16,15,15.4,15.6,14.1,13.1},{0,-1,-2.1,-2.6,-2.5,-2.1,-1.7,-.9},{-2.4,-1.7,-.7,-.2,-1.3,-1.3,-.3,.1}},{0}},
    {10,{0,72,144,216,288,360,432,504,576,648},ALT,{.29,.31,.28,.30,.28,.31,.30,.27,.31,.29},.33,.3,.54,.026,.12,0,.5,.3,.35,2.3,.05,8800,1.25,.22,0,.09,1300,.12,240,.7,{1.1,{520,1100,2400},{3.5,4.5,3},.5,0},.9,.55,.5,260,0,
        {0},{0},{0},0,
        4200,18500,355,.33,5.6,.03,{{0,.3},{.2,.42},{.45,.75},{.65,.92},{.82,1},{.95,.96},{1,.9},{1.1,.6}},.45,
        {{8.9,9.6,10.5,10.3,10.2,11.3,10.7,7.5},{16.3,17.9,20.3,20.2,19,18.6,17.6,16.4},{-3,-3.6,-5,-5,-5,-5,-4,-1.6},{-3.3,-3.9,-5,-5,-4.7,-4,-3.5,-2.9}},{0}},
    {12,{0,60,120,180,240,300,360,420,480,540,600,660},ALT,{.58,.61,.77,.81,.59,.60,.79,.83,.56,.62,.78,.80},1.1,.4,.32,.055,.09,0,1.4,.22,.22,2.25,.22,5600,.55,.18,.14,.06,900,.12,150,.35,{1,{334,732,1724},{3.2,4.2,3},.45,0},.8,0,.7,150,0,
        {0},{0},{0},0,
        950,8800,720,.35,3.9,.06,{{0,.45},{.12,.55},{.35,.82},{.55,.93},{.75,1},{.92,.95},{1,.86},{1.1,.6}},.55,
        {{17.1,15.1,13.6,13.2,12.4,9.4,7.1,7.4},{26.8,24.7,25.1,25.6,22.9,17.9,14.8,15},{1.5,-.2,-.9,-.9,.2,1.8,2.5,3.4},{.1,-.9,-1.1,-.9,1,3.2,3.9,4.5}},{0}},
    {4,F4,ALT,{.55,.62,.55,.62},1,.24,.5,.10,.08,0,1.3,.08,.1,1.6,.45,7600,.95,.36,.12,.16,1500,.18,80,.55,{.95,{240,560,1300},{2.6,3.4,2.6},.8,0},.35,0,.7,140,0,
        {0},{0},{0},1,
        1050,9200,320,.31,4.3,.12,{{0,.3},{.15,.42},{.4,.8},{.6,.95},{.75,1},{.92,.95},{1,.85},{1.1,.6}},1,
        {{11.5,9.3,8.4,8.1,8.1,8.4,8.8,9},{21.4,18.1,17.9,17.4,16.1,16.2,17,17.4},{1,.1,-.7,-1.2,-1.4,-1.1,-1,-.5},{-.5,.2,.2,.1,.4,.1,-.7,-1.1}},{0}},
    /* a race car, set by the owner (12-25): the half orders as heard inside, straight-cut gears over them, no crack until asked for */
    {6,F6,ALT,{.47,.55,.51,.43,.58,.49},.6,.38,1.1,.0835124,.05422,0,1.22,.2,.12,2.1,.42,2954,.6,.5,.4363,.103619,1195,.0400807,58,.332802,{1.15,{300,640,1480},{3.4,4.5,3},.55,0},.5,0,.8,140,0,
        {0},{0},{0},0,
        900,8800,470,.345,3.97,.0377318,{{0,.45},{.12,.55},{.35,.8},{.55,.92},{.7,1},{.9,.95},{1,.86},{1.1,.6}},.3,
        {{3.64,-.36,-2.16,-2.16,-1.76,-2.76,-4.86,-6.46},{11.54,6.44,3.84,3.34,2.24,-1.26,-3.96,-3.96},{0},{0}},
        {.300924,.868324,1.2,1.6,.9,.2,.02,.5,.2,.4406,-1.976,6831.76,1.16473359,.25,.9,
            {.0305748,.0611496,.112538,.000822186,.0833039,.1343,.0515346,.0454176,.0335616,.027313,.0195022,.03007},
            {.024675,.114712,.0826539,.0477361,.0245998,.1213,.0252411,.0408955,.0278392,.0282339,.0053771,.02189}}}};
SpecB b_spec(int e){int r=E[e].ra.gear>0;SpecB s={E[e].idle,E[e].red,E[e].shift,E[e].wheel,E[e].final,E[e].tb.g>0,E[e].tb.lag,r,r?E[e].ra.wet:1,r?E[e].ra.level:1};return s;}
/* 팝 빈도 at the page's own rate (Eng.pop), as 로드 writes it: the engines both have at 로드's own default, whose rates are the same
 * (A: pops x k, here pop), the others at pop itself. The rate goes with it; pop still sets how strong one is. */
static const double POPS[B_ENGINES]={.35,.5,.5,.6,.6,.7,.8,.5,1,.3};
double b_pops(int e){return POPS[e];}
double b_curve(int e,double x){
    const double (*c)[2]=E[e].curve;if(x<=c[0][0])return c[0][1];
    for(int i=1;i<8;i++)if(x<=c[i][0])return c[i-1][1]+(c[i][1]-c[i-1][1])*(x-c[i-1][0])/(c[i][0]-c[i-1][0]);
    return c[7][1];
}
static float SIN_HALF[TAB+1];
static void tables(void){static int done;if(done)return;tables_init();for(int i=0;i<=TAB;i++)SIN_HALF[i]=(float)sin(PI*i/TAB);done=1;}
#define EVO .19
#define W_EX .345
#define P_BDC .06
#define P_TDC .31
#define P_IVO .295
#define W_FIRE .10
#define W_IN .33

/* 변속음 (owner 12-26, picked by ear): as an upshift pulls the rpm down, one charge a crank turn burns late and
 * whole and the others not at all, then the engine is back a little quieter. hit: a pulse's strength in the pipes; low, high: its own low
 * end and the noise of the burning gas, added after the muffler and the body, whose filters would keep them from the ear; tail in s; dip:
 * how much quieter after it; count: pulses at full strength; skip: the share left out in the first half. count 0: this engine has none. */
typedef struct{double hit,low,high,tail,dip,skip;int count;}Shift;
static const Shift SHIFT[B_ENGINES]={[0]={.6,2.7,.04,.02,.4,.12,12},[9]={.4,1.5,.02,.02,.75,.12,12}};
int b_shifts(int e){return SHIFT[e].count>0;}

/* ---- EngineCore ---- */
#define RL 512
#define SL 2048
#define ML 512
typedef struct{
    double sr;const Eng *e;int id,nc,nb;float fl[CYL*RL],bl[CYL*RL],lpb[CYL],P[CYL],dg[CYL],ia[CYL],cg[CYL],kg[CYL];int len[CYL];double pp[CYL],off[CYL];
    float sf[2][SL],sb[2][SL],mu[2][4][ML],id_[ML],area[TAB+1];int32_t seed;float exL[BLOCK],exR[BLOCK],inl[BLOCK],mch[BLOCK];
    double pipe,muff,rough,z[48],kz[8],ph,secD,pop,popN,tick,kick,snap,gPrev,tPrev;int cyc,w,popB,prev,jump;   /* jump: ph was set by hand */
    int shM,shK,shN,shLeft;double shA,shAmp,shJ,shS,shP,shL[3],shH[3],shT,shPh;int32_t shR;float sx[BLOCK];   /* 변속음: 0 none, 1 the pulses, 2 after them; shA: the setting */
}Core;
static void core_load(Core *c,int id){
    const Eng *e=c->e=&E[id];double sr=c->sr;int n=c->nc=e->n;int64_t seed=7;c->id=id;c->nb=1;
    for(int i=0;i<n;i++){
        if(e->bank[i])c->nb=2;
        c->off[i]=fmod(e->fire[i]/720+EVO,1);c->len[i]=clampi((int)floor(e->runner[i]/555*sr+.5),4,RL-2);
        seed=seed*16807%2147483647;c->cg[i]=(float)(1+((double)seed/2147483647-.5)*2*e->spread);
        if(e->uel>0&&e->runner[i]>.8)c->cg[i]=(float)(c->cg[i]*(1-e->uel));
        if(e->bank[i])c->cg[i]=(float)(c->cg[i]*(1-e->asymG));
        c->kg[i]=(float)(e->k.n?e->k.cyl[i]:0);
    }
    for(int i=0;i<=TAB;i++)c->area[i]=(float)(pow(sin(PI*i/TAB),e->sharp)*fmin(1,i/(TAB*.012)));
#define Z(a) memset(c->a,0,sizeof c->a)
    Z(fl);Z(bl);Z(lpb);Z(P);Z(dg);Z(ia);Z(sf);Z(sb);Z(mu);Z(id_);Z(z);Z(kz);
    for(int i=0;i<CYL;i++)c->pp[i]=1-c->off[i];
    c->ph=0;c->cyc=0;c->w=0;c->secD=c->pop=c->popN=c->tick=c->kick=c->snap=0;c->popB=0;c->prev=0;
}
static Core *core_new(double sr,int id){tables();Core *c=calloc(1,sizeof*c);if(!c)return 0;c->sr=sr;c->seed=0x2f6e2b1;c->pipe=1;c->muff=.35;c->rough=1;core_load(c,id);return c;}
#define LPK(f) (1-exp(-6.2832*(f)/sr))
#define SVF(in,r,g,h,a,b) {hp=((in)-((r)+(g))*z[a]-z[b])*(h);bp=(g)*hp+z[a];z[a]=(g)*hp+bp;lp=(g)*bp+z[b];z[b]=(g)*bp+lp;}
/* one turn's charge: its strength, 0 = left out */
static double boom(Core *c,const Shift *h){
    c->shLeft--;double a=rnd1(&c->shR),b=rnd1(&c->shR),am=0;
    if(rnd01(&c->shR)>=h->skip*(c->shLeft>c->shN/2)){am=c->shAmp*pow(10,(a+b)*2.2/20);c->shJ+=am;c->shP+=am;c->shS+=(am-c->shS)*(c->shS>0?.3:1);}
    if(c->shLeft<=0){c->shM=2;c->shT=0;}
    return am;
}
static void core_render(Core *c,int n,double rpmA,double rpmB,double load,double thr,int fired,int cyl){
    const Eng *e=c->e;double sr=c->sr,*z=c->z;const float *area=c->area;float *P=c->P,*dg=c->dg,*ia=c->ia,*lpb=c->lpb;double *pp=c->pp;
    double ru=c->rough,r1c=fmin(1,ru);float cg[CYL];for(int i=0;i<c->nc;i++)cg[i]=(float)(1+(c->cg[i]-1.0)*(ru<1?ru:1+(ru-1)*.35));
    int nc=cyl?c->nc:0,two=c->nb>1,w=c->w;
    double inc=rpmA/120/sr,dInc=(rpmB-rpmA)/120/sr/n,ph=c->ph;int32_t sd=c->seed;
    double rn=rpmA/e->red,kb=1000/(e->tau*sr),jit=e->rough*ru*(1.9-1.3*fmin(1,load+rn*.4)),gd=e->disp*(.30+.62*rn)*(.32+.68*fmin(1.1,load)),mv=fmin(1,rpmA/(e->idle*.6)),
        muff=clampd(e->muff+(c->muff-.35)*1.1,0,1),Yc=e->yc,nbk=two?c->nc/2.0:c->nc,k1=2/(nbk+Yc),k2=2*Yc/(nbk+Yc),lpK=LPK(e->lp),lpR=LPK(5200),
        fcM=11000*pow(1-muff,2.2)+520,lpM=LPK(fmin(fcM,sr*.45)),hpR=LPK(e->hp),nzK=LPK(e->nlp),nzH=LPK(260),nzJ=LPK(6500),cSec=500+60*fmin(1,load),
        secT=clampd(e->sec*c->pipe/cSec*sr,24,1200);
    if(c->secD==0)c->secD=secT;
    double secInc=(secT-c->secD)*.02/n,secD=c->secD,steep=e->steep*9*sr/48000;
#define DL(m,lo) clampi((int)((m)/430*sr),lo,500)
    int D0=DL(.205,2),D1=DL(.325,2),D2=DL(.470,2),D3=DL(2*e->tail*c->pipe,4),D4=DL(.185,2),D5=DL(.355,2),D6=DL(.430,2),D7=DL(2.13*e->tail*c->pipe,4);
    double mr=.30+.12*muff,x=e->x,asym=1+e->asym,nzG=e->noise*.5*r1c,jetG=r1c*e->jet*(.10+.35*fmin(1.1,load))*(1-.6*muff),rad=e->rad,
        inG=mv*e->in.g*(.06+.94*pow(clampd(thr,0,1),.8))*(.35+.65*rn),inN=e->in.noise*r1c;
    int iLen=clampi((int)(.62/345*sr),4,500);
#define G(f) tan(PI*(f))
#define H(r,g) (1/(1+(r)*(g)+(g)*(g)))
    double g0=G(fmin(.45,e->in.f[0]/sr)),g1=G(fmin(.45,e->in.f[1]/sr)),g2=G(fmin(.45,e->in.f[2]/sr)),r0=1/e->in.q[0],r1=1/e->in.q[1],r2=1/e->in.q[2],h0=H(r0,g0),h1=H(r1,g1),h2=H(r2,g2);
    double tR1=e->tickR>0?e->tickR:.22,tR2=e->tickR>0?e->tickR*1.2:.3,m1=G(2900/sr),m2=G(5600/sr),n1=H(tR1,m1),n2=H(tR2,m2),mb=G(e->block/sr),nb=H(.5,mb);
    double blkG=mv*(fired?.05+.20*load:.02)*e->blk;
    int kN=e->k.n;double kD=kN?exp(-1/(e->k.decay*.001*sr)):0,kA=1-exp(-1/(.00022*sr)),*kz=c->kz,kc[4][4];
    for(int q=0;q<kN;q++){double g=G(e->k.modes[q][0]/sr),r=1/e->k.modes[q][1];kc[q][0]=g;kc[q][1]=r;kc[q][2]=H(r,g);kc[q][3]=e->k.modes[q][2]*r;}
    double kF=1-EVO,kL=fired?.22+.78*load:.10,snapG=e->in.snap,snapK=exp(-1/(.0009*sr)),popS=1-exp(-1/(.0009*sr)),tickK=exp(-1/(.0011*sr)),popK=exp(-1/(.0024*sr)),popNK=exp(-1/(.010*sr)),
        mechG=mv*e->mech*(.02+.16*rn*rn+.05*rn),out=1-.62*muff,cf=fmin(.65,1.5*e->asymG);
    float *sf0=c->sf[0],*sf1=c->sf[1],*sb0=c->sb[0],*sb1=c->sb[1],(*m0)[ML]=c->mu[0],(*mm)[ML]=c->mu[1],*id=c->id_;
    const Shift *sh=SHIFT+c->id;double *sl=c->shL,*sH=c->shH,sa=0,sp=0,sb=0,s1k=0,s2k=0,sj=0,se=0,st=0;
    if(c->shM){sa=1-exp(-1/(.0016*sr));sp=exp(-1/(.0034*sr));sb=LPK(45);s1k=LPK(3200);s2k=LPK(300);sj=exp(-1/(.0045*sr));se=1-exp(-1/(.0004*sr));st=exp(-1/(sh->tail*sr));}
    else memset(c->sx,0,sizeof c->sx);
    double pop=c->pop,popN=c->popN,tick=c->tick,kick=c->kick,snap=c->snap,hp,bp,lp;
    /* The page went sample by sample through the cylinders. A pipe's echo takes at least its own length to come back, so a stretch
     * no longer than the shortest pipe is done cylinder by cylinder; the random numbers are drawn in the page's order. */
#define CH 32
    int top=CH;for(int i=0;i<nc;i++)if(c->len[i]<top)top=c->len[i];
    double PH[CH],IN[CH],Z0[CH],Z1[CH],NB[CH],S[2][CH],Q[2][CH],QI[CH],QB[CH],TK[CH],KK[CH],SN[CH],J[2][CH];
    for(int s=0;s<n;){
        int m=n-s<top?n-s:top,evn=0;struct{int s,i,knock;}ev[CYL*2],et;float nP[CYL],nD[CYL],nI_[CYL];int at[CYL];double ph0=ph;
        for(int t=0;t<m;t++){inc+=dInc;ph+=inc;if(ph>=1){ph-=1;c->cyc++;}PH[t]=ph;IN[t]=inc;}
        for(int i=0;i<nc;i++){   /* where a valve opens (phase past off) or a charge fires (past off + kF) in this stretch */
            at[i]=m;
            for(int q=0;q<(kN?2:1);q++){
                double x0=c->off[i]+(q?kF:0),d;if(x0>=1)x0-=1;
                d=x0-ph0;if(d<=0)d+=1;                       /* phase still to go */
                if(!c->jump&&d>(inc+fabs(dInc)*CH)*(m+1))continue;
                for(int t=0;t<m;t++){
                    double p=PH[t]-c->off[i];if(p<0)p+=1;double po=t?PH[t-1]-c->off[i]:pp[i];if(t&&po<0)po+=1;
                    if(q?p>=kF&&po<kF:p<po-.5){int k=evn++;et.s=t;et.i=i;et.knock=q;while(k>0&&(ev[k-1].s>t||(ev[k-1].s==t&&ev[k-1].i>i))){ev[k]=ev[k-1];k--;}ev[k]=et;if(!q)at[i]=t;break;}
                }
            }
        }
        c->jump=0;
        for(int t=0,k=0;t<m;t++){
            sd=xs(sd);double nA=sd*DN;sd=xs(sd);double nB=sd*DN;NB[t]=nB;TK[t]=KK[t]=SN[t]=0;
            z[0]+=nzK*(nA-z[0]);z[1]+=nzH*(z[0]-z[1]);z[31]+=nzJ*(z[0]-z[1]-z[31]);Z0[t]=z[31]*2.6;
            z[2]+=nzK*(nB-z[2]);z[3]+=nzH*(z[2]-z[3]);z[32]+=nzJ*(z[2]-z[3]-z[32]);Z1[t]=z[32]*2.6;
            for(;k<evn&&ev[k].s==t;k++){
                int i=ev[k].i;
                if(ev[k].knock){sd=xs(sd);KK[t]+=kL*c->kg[i]*(1+e->k.rough*ru*sd*DN);continue;}
                sd=xs(sd);double a=sd*DN;sd=xs(sd);double b=sd*DN,q;
                if(fired){q=(.17+.95*load)*(1+jit*(a+b));if(e->rotary&&load<.25&&a>.35)q*=.25+.3*(b+1);}
                else q=.075*(1+.5*a)+.03*rn;
                if(c->shM==1){
                    double to=.05,am=c->shK++%(nc/2)==0?boom(c,sh):0;if(am>0){to=(.4+2.6*sh->hit)*am;b*=1-.7*c->shA;}
                    q=q*(1-c->shA)+to*c->shA;}
                nP[i]=(float)(q*cg[i]);nD[i]=(float)(gd*cg[i]*(1+jit*b));nI_[i]=(float)(cg[i]*(1+.5*jit*a));TK[t]+=.5+.5*fabs(b);
            }
        }
        memset(S,0,sizeof S);memset(Q,0,sizeof Q);memset(QI,0,sizeof QI);memset(QB,0,sizeof QB);
        for(int i=0;i<nc;i++){
            float *F=c->fl+i*RL;const float *Bl=c->bl+i*RL;int ln=c->len[i];double of=c->off[i],*Sb=S[e->bank[i]],*Qb=Q[e->bank[i]];
            for(int t=0;t<m;){
                if(t==at[i]){P[i]=nP[i];dg[i]=nD[i];ia[i]=nI_[i];}
                /* the state holds from here to its next edge */
                double p=PH[t]-of;if(p<0)p+=1;
                double add=PH[t]-of<0?1:0;int u=t+1,stop=at[i]>t?at[i]:m;
                static const double EDGE[8]={P_BDC,P_IVO,P_TDC,W_EX,P_IVO+W_IN,1-EVO,1-EVO+W_FIRE,2};int g=0;while(p>=EDGE[g])g++;
                if(p+fmax(IN[0],inc)*1.01*(m-t)<EDGE[g])u=stop;   /* the stretch's fastest sample: its last while the rpm rises, its first while it falls */
                else while(u<stop&&PH[u]-of+(PH[u]-of<0?1:0)<EDGE[g])u++;
                if(PH[u-1]<PH[t]){u=t+1;while(u<stop&&PH[u]>PH[u-1])u++;}      /* the crank's own turn: another 'add' */
                if(g<4){                                     /* open */
                    double dgm=dg[i]*mv;float Pi=P[i];int push=g==1||g==2;
                    for(int q=t;q<u;q++){
                        double y=PH[q]-of+add,A=area[(int)(y*(TAB/W_EX))],f=A*Pi;Pi=(float)(Pi-f*kb);double src=f;
                        if(push)src+=A*dgm*SIN_HALF[(int)((y-P_BDC)*4*TAB)];
                        int wq=w+q,rd=(wq-ln)&(RL-1);Sb[q]+=F[rd];F[wq&(RL-1)]=(float)(Bl[rd]*(.93-.62*A)+src);Qb[q]+=src;
                    }
                    P[i]=Pi;
                }else for(int q=t;q<u;q++){int wq=w+q,rd=(wq-ln)&(RL-1);Sb[q]+=F[rd];F[wq&(RL-1)]=(float)(Bl[rd]*.93);}
                if(g>=2&&g<=4){
                    double k=ia[i];for(int q=t;q<u;q++)QI[q]+=SIN_HALF[(int)((PH[q]-of+add-P_IVO)*(TAB/W_IN))]*k;
                    if(snapG>0&&g==4)for(int q=t;q<u;q++){double pi=PH[q]-of+add-P_IVO;if(pi>W_IN*.97&&pi-IN[q]<=W_IN*.97)SN[q]+=ia[i];}
                }else if(g==6){double k=cg[i];for(int q=t;q<u;q++)QB[q]+=SIN_HALF[(int)((PH[q]-of+add-(1-EVO))*(TAB/W_FIRE))]*k;}
                t=u;
            }
            pp[i]=PH[m-1]-of;if(pp[i]<0)pp[i]+=1;
        }
        int w0=w,s_=s;
        for(int t=0;t<m;t++){
        s=s_+t;secD+=secInc;double nz0=Z0[t],nz1=Z1[t],nB=NB[t],s0=S[0][t],s1=S[1][t],q0=Q[0][t],q1=Q[1][t],qi=QI[t],qb=QB[t];tick+=TK[t];kick+=KK[t];snap+=SN[t];
        double e0=0,e1=0;
        if(pop>1e-4||popN>1e-4||z[37]>1e-4){
            z[37]+=popS*(pop-z[37]);double v=z[37]*3+popN*nz0*.75;popN=popN*popNK+pop*.0075;pop*=popK;
            if(c->popB){e1=v;e0=v*.25;}else{e0=v;e1=v*.25;}
        }
#define SM (SL-1)
        int wS=w&SM;double rp=secD-steep*clampd(z[4],-1.2,2.2);int ri=(int)rp;double fr=rp-ri;
        int j=(w-ri)&SM;double y0=sf0[j]+((double)sf0[(j-1)&SM]-sf0[j])*fr;z[4]+=.25*(y0-z[4]);
        j=(w-(int)secD)&SM;double b0=sb0[j],J0=k1*s0+k2*b0;z[5]+=.02*(fabs(q0)-z[5]);
        double fwd0=J0-b0+nz0*nzG*z[5]+e0;z[6]+=lpK*(fwd0-z[6]);sf0[wS]=(float)z[6];z[7]+=lpR*(y0-z[7]);sb0[wS]=(float)(-.46*z[7]);
        double u0=y0+.46*z[7],u1=u0,J1=J0;J[0][t]=J0;
        if(two){
            rp=secD*asym-steep*clampd(z[8],-1.2,2.2);ri=(int)rp;fr=rp-ri;
            j=(w-ri)&SM;double y1=sf1[j]+((double)sf1[(j-1)&SM]-sf1[j])*fr;z[8]+=.25*(y1-z[8]);
            j=(w-(int)(secD*asym))&SM;double b1=sb1[j];J1=k1*s1+k2*b1;z[9]+=.02*(fabs(q1)-z[9]);
            double fwd1=J1-b1+nz1*nzG*z[9]+e1;z[10]+=lpK*(fwd1-z[10]);sf1[wS]=(float)z[10];z[11]+=lpR*(y1-z[11]);sb1[wS]=(float)(-.46*z[11]);
            double a0=u0,a1=y1+.46*z[11];u0=a0*(1-x)+a1*x;u1=a1*(1-x)+a0*x;
        }
        J[1][t]=J1;
#define MM (ML-1)
        int wM=w&MM;
        double a=u0+mr*m0[0][(w-D0)&MM];m0[0][wM]=(float)(a*.92);double b=u0-mr*m0[1][(w-D1)&MM];m0[1][wM]=(float)(b*.92);double k=u0+mr*m0[2][(w-D2)&MM];m0[2][wM]=(float)(k*.92);
        z[12]+=lpM*((a+b+k)*.3333-z[12]);z[13]+=lpM*(z[12]-z[13]);
        a=u1+mr*mm[0][(w-D4)&MM];mm[0][wM]=(float)(a*.92);b=u1-mr*mm[1][(w-D5)&MM];mm[1][wM]=(float)(b*.92);k=u1+mr*mm[2][(w-D6)&MM];mm[2][wM]=(float)(k*.92);
        z[14]+=lpM*((a+b+k)*.3333-z[14]);z[15]+=lpM*(z[14]-z[15]);
        double t0=z[13]+.34*m0[3][(w-D3)&MM];m0[3][wM]=(float)(t0*.9);double t1=z[15]+.34*mm[3][(w-D7)&MM];mm[3][wM]=(float)(t1*.9);
        z[33]+=.03*(fabs(t0)-z[33]);z[34]+=.03*(fabs(t1)-z[34]);
        z[16]+=hpR*(t0-z[16]);z[17]+=hpR*(t1-z[17]);
        double o0=t0-z[16]+rad*(t0-z[18])+jetG*nz1*z[33],o1=t1-z[17]+rad*(t1-z[19])+jetG*nz0*z[34];z[18]=t0;z[19]=t1;
        if(c->shM){
            if(c->shM==1&&!nc){double p=PH[t]*2;p-=floor(p);if(p<c->shPh)boom(c,sh);c->shPh=p;}   /* 루프 · 그래뉼러: no cylinders, the crank alone */
            c->shR=xs(c->shR);c->shT+=1/sr;c->shP*=sp;sl[0]+=sa*(c->shP-sl[0]);sl[1]+=sa*(sl[0]-sl[1]);sl[2]+=sb*(sl[1]-sl[2]);
            sH[0]+=s1k*(c->shR*DN-sH[0]);sH[1]+=s2k*(sH[0]-sH[1]);c->shJ*=sj;sH[2]+=se*(c->shJ+.45*c->shS-sH[2]);if(c->shM==2)c->shS*=st;
            c->sx[s]=(float)(((sl[1]-sl[2])*sh->low+(sH[0]-sH[1])*sH[2]*sh->high)*c->shA);
            if(c->shM==2&&c->shT>1){c->shM=0;c->shS=c->shP=c->shJ=0;memset(sl,0,sizeof c->shL);}
        }
        c->exL[s]=(float)(o0*out*.95);c->exR[s]=(float)((o1+o0*cf)*out);
        z[20]+=.0025*(qi-z[20]);double ia0=qi-z[20],nI=nz1*inN*(.25+.75*qi);
        snap*=snapK;double iv=ia0+nI+snapG*snap-.55*id[(w-iLen)&MM];id[wM]=(float)(iv*.86);
        SVF(iv,r0,g0,h0,21,22)double f1=bp*r0;SVF(iv,r1,g1,h1,23,24)double f2=bp*r1;SVF(iv,r2,g2,h2,25,26)double f3=bp*r2;
        double iy=(1.1*f1+f2+.75*f3+.16*nz0*qi)*inG*1.9;c->inl[s]=(float)(iy/(1+fabs(iy)*.6));
        double tk=tick*nB;tick*=tickK;
        SVF(tk,tR1,m1,n1,27,28)double k0=bp;SVF(tk,tR2,m2,n2,29,30)double k1b=bp;SVF(qb,.5,mb,nb,35,36)double bs=bp;
        if(kN){
            kick*=kD;z[38]+=kA*(kick-z[38]);double kx=z[38]*(1+e->k.grit*nz1);bs*=e->k.hum;
            for(int q=0;q<kN;q++){double g=kc[q][0],*y=kz+q*2,hk=(kx-(kc[q][1]+g)*y[0]-y[1])*kc[q][2],bk=g*hk+y[0];y[0]=g*hk+bk;double lk=g*bk+y[1];y[1]=g*bk+lk;bs+=bk*kc[q][3];}
        }
        c->mch[s]=(float)((k0+.6*k1b)*mechG+bs*blkG);
        w=(w+1)&0x3fffffff;
        }
        for(int i=0;i<nc;i++){
            const double *Jb=J[e->bank[i]];float *F=c->fl+i*RL,*Bl=c->bl+i*RL,l=lpb[i];int ln=c->len[i];
            for(int t=0;t<m;t++){int wq=w0+t;double bk=Jb[t]-F[(wq-ln)&(RL-1)];l=(float)(l+.62*(bk-l));Bl[wq&(RL-1)]=(float)(l*.955);}
            lpb[i]=l;
        }
        s=s_+m;
    }
    c->ph=ph;c->w=w;c->seed=sd;c->secD=secD;c->pop=pop;c->popN=popN;c->tick=tick;c->kick=kick;c->snap=snap;
}
static const double LV_X[8]={.08,.2,.35,.5,.65,.8,.9,1};
static void voice(Core *c,int n,double rpmA,double rpmB,double load,double thr,int fired,int cyl){
    core_render(c,n,rpmA,rpmB,load,thr,fired,cyl);
    const double (*t)[8]=c->e->lv;double rn=rpmB/c->e->red,x=clampd(rn,LV_X[0],1);int i=0;while(i<6&&x>LV_X[i+1])i++;
    double f=(x-LV_X[i])/(LV_X[i+1]-LV_X[i]),g=1-f,w=sqrt(clampd(load,0,1)),v=1-w;
    double g1=pow(10,((t[0][i]*g+t[0][i+1]*f)*w+(t[1][i]*g+t[1][i+1]*f)*v)/20),t1=pow(10,((t[2][i]*g+t[2][i+1]*f)*w+(t[3][i]*g+t[3][i+1]*f)*v)/20);
    double g0=c->prev?c->gPrev:g1,t0=c->prev?c->tPrev:t1,d=1.1+2.6*fmin(1,load)*(.45+.55*rn),mk=1+.32*(d-1),sr=c->sr,kT=LPK(700),dgn=(g1-g0)/n,dt=(t1-t0)/n,*z=c->z;
    for(int s=0;s<n;s++){
        g0+=dgn;t0+=dt;
        for(int k=0;k<2;k++){
            float *o=(k?c->exR:c->exL)+s;double a=*o*g0;z[40+k]+=kT*(a-z[40+k]);a=z[40+k]+(a-z[40+k])*t0;
            double y=a*d+.05;*o=(float)((y/(1+fabs(y))-.047619)/d*mk);
        }
    }
    c->gPrev=g1;c->tPrev=t1;c->prev=1;
}

/* ---- Extras: turbo, blow-off, gears, road ---- */
typedef struct{double sr,z[8],p1,p2,p3,st,bov,bovT,clk;int32_t seed;float turbo[BLOCK],road[BLOCK];}Extras;
static void extras(Extras *x,const Eng *e,const Frame *c){
    double *z=x->z,dt=1/x->sr;int32_t sd=x->seed;int tb=e->tb.g>0,flut=e->tb.flutter;double b=tb?c->boost:0;
    double f1=(1300+e->tb.f*pow(b,.8))*dt,a1=tb?e->tb.g*pow(b,1.4)*(.35+.65*c->thr)*.055:0;
    double shaft=c->v/e->wheel/6.2832*e->final,f2=shaft*17*dt,a2=(e->whine>0?e->whine:.02)*fmin(1,shaft/30)*(.35+.65*fmin(1,fabs(c->torque)))*.10*(c->gear>0?1:.2);
    double wr=fmin(1,c->v/75),a3=.055*wr*wr,kR=1-exp(-6.2832*(260+700*wr)*dt),fs=c->rpm/60*132*dt;x->st+=((c->crank?1:0)-x->st)*.25;
    for(int i=0;i<BLOCK;i++){
        sd=xs(sd);double nz=sd*DN,y=0;
        if(a1>1e-5){
            x->p1+=f1*(1+.004*z[0]);if(x->p1>1)x->p1-=1;
            z[0]+=.002*(nz*30-z[0]);z[1]+=.35*(nz-z[1]);z[2]+=.12*(z[1]-z[2]);
            y+=a1*(sin_(6.28318*x->p1)+.3*sin_(12.56637*x->p1+1)+.9*(z[1]-z[2]));
        }
        if(x->bovT<.9){
            double t=x->bovT,env,fc;
            if(flut){double r=27-15*t,ph=fmod(t*r,1);env=exp(-t*4.2)*pow(fmax(0,sin(PI*fmin(1,ph*1.7))),1.5)*1.25;fc=2300-900*t;}
            else{env=exp(-t*7.5)*fmin(1,t*90);fc=5200*exp(-t*2.6)+900;}
            double g=tan(PI*fc*dt),k=flut?.55:.8,h=1/(1+k*g+g*g),hp=(nz-(k+g)*z[3]-z[4])*h,bp=g*hp+z[3];z[3]=g*hp+bp;double lp=g*bp+z[4];z[4]=g*bp+lp;
            y+=bp*env*x->bov*.34;x->bovT=t+dt;
        }
        x->p2+=f2;if(x->p2>1)x->p2-=1;
        double s2=6.28318*x->p2;y+=a2*(sin_(s2)+.45*sin_(2*s2+.6)+.25*sin_(3*s2));
        if(x->st>.002){x->p3+=fs;if(x->p3>1)x->p3-=1;double s3=6.28318*x->p3;y+=x->st*.045*(sin_(s3)+.6*sin_(2*s3)+.45*sin_(3.01*s3)+.8*nz*(.5+.5*sin_(s3)));}
        x->turbo[i]=(float)y;
        z[6]+=kR*(nz-z[6]);z[7]+=.004*(z[6]-z[7]);double r=(z[6]-z[7])*a3*3;
        if(x->clk>.001){r+=x->clk*z[6]*.16;x->clk*=.9965;}
        x->road[i]=(float)r;
    }
    x->seed=sd;
}

/* ---- a race car's drivetrain and gear changes, on top of the engine ----
 * Straight-cut gears: the input shaft's line is its teeth times the crank's turns, so it steps down at an upshift, and the final
 * drive's follows the road speed. The teeth in 1st to 5th are a measured car's (6th on: made up), and so is the final drive's
 * 5.0 Hz for each km/h. A gear change, in its order: the ignition is cut and the engine drops out, the dogs let go; what was not
 * burnt goes off in the hot exhaust (the crack); the next dogs strike; the engine is back. How hard: the rpm and the pedal at the
 * change, so that an easy drive's changes stay quiet. */
static const double INPUT[9]={13,13,17,20,21,24,26,28,29};
#define FINAL_HZ 5.0
#define PIPE 1024
#define MOST 7
static const double DOG[4][3]={{310,.010,.55},{1420,.011,1},{2710,.008,.8},{4630,.005,.5}};   /* the case and the dogs: Hz, decay s, share */
typedef struct{double air[4],i1,i2,rpm,v1,v2,teeth,drive,p[2],ex,z[8],foot,t,hard,duck;int busy,up,struck,n,k;struct{double at,amp;}hit[MOST];
    double fast,slow,noise,tail,nl[3],dc,res[2],pip,cut1;int w,len,seed;float pipe[PIPE],y[BLOCK],cr[BLOCK];}Race;
static double lev(double s,double at){return s>0?pow(10,(s-at)*1.8):0;}   /* a slider: 36 dB over its length, 1 at at, none at 0 */
static void change(Race *x,const Eng *e,const Frame *c,int up){   /* a gear change starts: when and how hard each charge goes off */
    double rn=fmin(1.05,c->rpm/e->red),h=clampd((rn-.34)/.50,0,1),f=clampd((x->foot-.15)/.65,0,1);int32_t s=x->seed;
    x->busy=1;x->up=up;x->t=0;x->struck=0;x->k=0;x->hard=up?.01+.99*pow(h,1.2)*pow(f,1.1):.02+.45*pow(h,1.2);
    double a=x->hard*(up?1:2*e->ra.down)*pow(10,(rnd01(&s)*4-2.6)/20),t=up?.020+.006*rnd01(&s):.050+.030*rnd01(&s),fire=30/fmax(1500,c->rpm);
    int n=1+(int)(e->ra.hits*(.6+.8*rnd01(&s))+(up?0:1.6)+.5);x->n=n<MOST?n:MOST;
    for(int i=0;i<x->n;i++){x->hit[i].at=t;x->hit[i].amp=i?a*(up?.42:.75)*pow(up?.72:.85,i-1)*(.5+.8*rnd01(&s)):a;t+=fire*(1+(int)(rnd01(&s)*(up?2:4)))*(.9+.2*rnd01(&s));}
    x->len=(int)((.0052+.0008*rnd01(&s))*48000);x->seed=s;
}
static void race(Race *x,const Eng *e,const Frame *c,double sr,const ParamB *q){
    double dt=BLOCK/sr,kv=1-exp(-dt/.08);
    if(x->v2==0)x->v1=x->v2=c->v;
    x->v1+=(c->v-x->v1)*kv;x->v2+=(x->v1-x->v2)*kv;      /* the speed comes in steps about 80 ms apart */
    if(!x->busy||x->t>.12)x->foot=fmax(c->thr,x->foot*exp(-dt/.10));      /* the pedal before the cut closed it */
    if(c->ev&(EV_UP|EV_DOWN)){change(x,e,c,(c->ev&EV_UP)!=0);x->ex+=.35*sqrt(x->hard);}
    double T=c->gear>=1&&c->gear<=8?INPUT[c->gear]:x->teeth>0?x->teeth:INPUT[1];if(x->teeth==0)x->teeth=T;x->teeth+=(T-x->teeth)*(1-exp(-dt/.005));
    double shut=e->shift*1.15;int open=x->busy&&x->t<shut&&x->up;
    double to=open||c->cut?0:clampd(c->torque*1.15,-1,1);x->drive+=(to-x->drive)*(1-exp(-dt/(open?.006:.02)));
    /* the lines: pulling, the final drive's first partial leads; coasting, its first three are alike */
    double mv=clampd(x->v2/3,0,1)*pow(fmin(1,x->v2/30),.3),gw=lev(q->whine,.65)*mv*.17,G=e->ra.gear*gw,F=e->ra.fd*gw,o=sqrt(fmax(0,x->drive));
    x->rpm+=(c->rpm-x->rpm)*(1-exp(-dt/.004));double i1=x->rpm/60*x->teeth*e->ra.pit/sr,i2=x->v2*3.6*FINAL_HZ*e->ra.pit/sr,i1a=x->i1>0?x->i1:i1,i2a=x->i2>0?x->i2:i2;x->i1=i1;x->i2=i2;
    double fg[3]={.40+.60*o,.35-.10*o,.22-.14*o},gg[3]={.50+.50*o,.30+.02*o,.12-.03*o};
    for(int i=0;i<3;i++){double h=i1*(i+1)*sr/5500;fg[i]*=clampd((.30-i2*(i+1))/.1,0,1);gg[i]*=clampd((.30-i1*(i+1))/.1,0,1)*1.3/(1+h*h);}
    /* the 2nd and 3rd partials out of the 1st's sine and cosine: sin 3a = 2 sin 2a cos a - sin a */
    double g2=gg[1]*cos(.7),h2=gg[1]*sin(.7),g3=gg[2]*cos(1.9),h3=gg[2]*sin(1.9),f2=fg[1]*cos(1.1),e2=fg[1]*sin(1.1),f3=fg[2]*cos(.4),e3=fg[2]*sin(.4);
    double aK=1-exp(-6.2832*2000/sr),aH=1-exp(-6.2832*140/sr),aG=e->ra.air*(.35+.65*fmin(1,x->v2/60))*mv;
    double kn[4][3];for(int i=0;i<4;i++){double d=exp(-1/(DOG[i][1]*sr)),w=2*PI*DOG[i][0]/sr;kn[i][0]=2*d*cos(w);kn[i][1]=-d*d;kn[i][2]=DOG[i][2]*sin(w);}
    double kx=exp(-1/(.0007*sr)),sg=e->ra.clack*lev(q->clack,1)*.17;int32_t sd=x->seed;double *z=x->z;
    /* the crack: a pressure front (up at once, gone in about 1 ms, then the suck back), wide noise with it, the body, the tail; all through the pipe */
    double B=e->ra.bright,fF=exp(-1/(.00035*sr)),fS=exp(-1/(.0016*sr)),fN=exp(-1/((.0022+.0015*(1-B))*sr)),fT=exp(-1/(e->ra.tail*sr)),
        kT=1-exp(-6.2832*(700+2600*B)/sr),kP=1-exp(-6.2832*(1800+5200*B)/sr),kO=1-exp(-6.2832*(5000+11000*B)/sr),kD=1-exp(-6.2832*115/sr),C=e->ra.lvl*lev(q->crack,1);
    int len=(int)(x->len*sr/48000);double fb=.50+.10*(1-B),want=open&&q->shift<=0?1-.86*fmin(1,.35+x->hard):1,kd=1-exp(-1/((want<x->duck?.0025:.006)*sr));
    double rb=2*exp(-1/(.020*sr))*cos(2*PI*165/sr),rc=-exp(-2/(.020*sr)),tl=.30*clampd(e->ra.tail/.03,.4,2.8),fk=1.15-.65*B,nk=(.55+.75*B)*1.7;
    for(int i=0;i<BLOCK;i++){
        double u=i/(double)BLOCK;sd=xs(sd);double nz=sd*DN;
        x->p[0]+=i1a+(i1-i1a)*u;x->p[1]+=i2a+(i2-i2a)*u;for(int j=0;j<2;j++)if(x->p[j]>=1)x->p[j]-=1;
        double a=6.2831853*x->p[0],b=6.2831853*x->p[1],s1=sin_(a),c1=sin_(a+PI/2),s2=sin_(b),c2=sin_(b+PI/2),fl=1+.06*x->air[3];x->air[3]+=.0015*(nz*18-x->air[3]);
        double y=G*fl*(open?.45:1)*(gg[0]*s1+(g2+2*g3*c1)*2*s1*c1-g3*s1+(h2+2*h3*c1)*(1-2*s1*s1)-h3*c1)+F*fl*(open?.55:1)*(fg[0]*s2+(f2+2*f3*c2)*2*s2*c2-f3*s2+(e2+2*e3*c2)*(1-2*s2*s2)-e3*c2);
        x->air[0]+=aK*(nz-x->air[0]);x->air[1]+=aK*(x->air[0]-x->air[1]);x->air[2]+=aH*(x->air[1]-x->air[2]);y+=aG*(x->air[1]-x->air[2]);
        if(x->busy){
            x->t+=1/sr;
            while(x->k<x->n&&x->t>=x->hit[x->k].at){double h=x->hit[x->k++].amp;x->fast+=h;x->slow+=h*.55;x->noise+=h;x->tail+=h*tl;}
            if(!x->struck&&x->t>=shut){x->struck=1;x->ex+=sqrt(x->hard);}
            if(x->t>.6)x->busy=0;
        }
        if(x->ex>1e-5||fabs(z[0])+fabs(z[2])+fabs(z[4])+fabs(z[6])>1e-6){
            double in=x->ex*(.6+.4*nz);x->ex*=kx;
            for(int j=0;j<4;j++){double h=kn[j][0]*z[2*j]+kn[j][1]*z[2*j+1]+in*kn[j][2];z[2*j+1]=z[2*j];z[2*j]=h;y+=h*sg;}
        }
        x->y[i]=(float)y;x->duck+=(want-x->duck)*kd;
        double out=0;
        if(x->tail>1e-6||fabs(x->pip)>1e-6){
            sd=xs(sd);double n2=sd*DN,ne=nz-x->nl[0];x->nl[0]+=.35*(nz-x->nl[0]);
            double in=(1.55*x->fast-x->slow)*fk+nk*x->noise*ne;
            x->nl[1]+=kT*(n2-x->nl[1]);x->nl[2]+=.02*(x->nl[1]-x->nl[2]);in+=x->tail*(x->nl[1]-x->nl[2])*1.7;
            double ru=rb*x->res[0]+rc*x->res[1]+x->fast*.020;x->res[1]=x->res[0];x->res[0]=ru;in+=ru*e->ra.body;
            x->fast*=fF;x->slow*=fS;x->noise*=fN;x->tail*=fT;
            double back=x->pipe[(x->w-len)&(PIPE-1)];x->pip+=kP*(back-x->pip);double pr=in-fb*x->pip;x->pipe[x->w]=(float)pr;
            x->cut1+=kO*(pr-x->cut1);x->dc+=kD*(x->cut1-x->dc);out=(x->cut1-x->dc)*C;out=out/(1+.25*fabs(out));
        }else{x->pipe[x->w]=0;x->fast=x->slow=x->noise=x->tail=0;}
        x->w=(x->w+1)&(PIPE-1);x->cr[i]=(float)out;
    }
    x->seed=sd;
}

/* ---- recordBank ---- */
static int16_t q16(double x){double v=floor(x*32767+.5);return (int16_t)(v<-32767?-32767:v>32767?32767:v);}
static double wob(double *w,int32_t *s){return *w+=.05*((rnd01(s)-.5)*.010-*w);}
void bank_free(Bank *b){
    if(!b)return;
    for(int k=0;k<LOOPS;k++)for(int c=0;c<4;c++){free(b->loops[k].on[c]);free(b->loops[k].off[c]);}
    for(int c=0;c<4;c++){free(b->on.d[c]);free(b->off.d[c]);}
    free(b->on.cs);free(b->on.rpm);free(b->off.cs);free(b->off.rpm);free(b);
}
static int same_len(double a){return (int)floor(a+.5);}
static Core *setup(double sr,int id,double muff,double pipe){Core *c=core_new(sr,id);if(c){c->muff=muff;c->pipe=pipe;}return c;}
#define PROG(k) {n+=(k);if(done)*done=(int)(100.0*n/total);}
Bank *bank_make(int id,double sr,double muff,double pipe,int what,int32_t seed,volatile int *stop,volatile int *done){
    const Eng *e=&E[id];double lo=e->idle,hi=e->red*1.02;Bank *b=calloc(1,sizeof*b);Core *c=0;float *raw[4]={0,0,0,0};int n=0,total=(what&1?LOOPS*2:0)+(what&2?16:0);
    if(!b)return 0;
    b->id=id;b->what=what;
    if(what&1)for(int k=0;k<LOOPS;k++){
        double r0=lo*pow(hi/lo,k/(double)(LOOPS-1));int cycles=same_len(.85*r0/120);if(cycles<6)cycles=6;
        int len=same_len(cycles*120/r0*sr);double rpm=cycles*120*sr/len;int fc=same_len(cycles*.08);if(fc<2)fc=2;int fade=same_len((double)len/cycles)*fc;
        Loop *it=&b->loops[k];it->rpm=rpm;it->cycles=cycles;it->len=len;
        for(int on=1;on>=0;on--){
            if(!(c=setup(sr,id,muff,pipe)))goto fail;
            int low=!on&&r0<e->idle*1.5,F=on||low,N=len+fade;double Ld=on?1:low?.03:0,w=0;
            for(int q=0;q<4;q++)if(!(raw[q]=calloc(N+BLOCK,sizeof(float))))goto fail;
            double pre=ceil(.4*r0/120)*len/cycles;int preB=(int)floor(pre/BLOCK);c->ph=0;c->jump=1;
            for(int i=0;i<preB;i++)voice(c,BLOCK,rpm,rpm,Ld,on,F,1);
            int rest=same_len(pre-(double)preB*BLOCK);if(rest)voice(c,rest,rpm,rpm,Ld,on,F,1);
            c->ph=0;c->jump=1;int y0=c->cyc;double a=0;
            for(int i=0;i<N;i+=BLOCK){
                int m=N-i<BLOCK?N-i:BLOCK;double err=(double)i*cycles/len-(c->cyc-y0+c->ph),v=wob(&w,&seed)+clampd(err*400/rpm,-.02,.02);
                voice(c,m,rpm*(1+a),rpm*(1+v),Ld,on,F,1);a=v;
                memcpy(raw[0]+i,c->exL,m*4);memcpy(raw[1]+i,c->exR,m*4);memcpy(raw[2]+i,c->inl,m*4);memcpy(raw[3]+i,c->mch,m*4);
                if(stop&&*stop)goto fail;
            }
            for(int q=0;q<4;q++){
                int16_t *o=(on?it->on:it->off)[q]=malloc(len*sizeof*o);if(!o)goto fail;
                for(int i=0;i<len;i++){double v=raw[q][i];if(i<fade){double c2=cos((double)i/fade*1.5708);c2*=c2;v=raw[q][i]*(1-c2)+raw[q][i+len]*c2;}o[i]=q16(v);}
                free(raw[q]);raw[q]=0;
            }
            free(c);c=0;PROG(1)
        }
    }
    if(what&2)for(int on=1;on>=0;on--){
        int N=(int)ceil(7.5*sr/BLOCK)*BLOCK,cap=(int)(hi/120*7.5)+64;Ramp *r=on?&b->on:&b->off;double w=0;
        if(!(c=setup(sr,id,muff,pipe)))goto fail;
        for(int q=0;q<4;q++)if(!(r->d[q]=malloc((N+1)*sizeof(int16_t))))goto fail;else r->d[q][N]=0;
        if(!(r->cs=malloc(cap*sizeof(float)))||!(r->rpm=malloc(cap*sizeof(float))))goto fail;
        r->n=N;int nc=0;
#define AT(t) (lo*pow(hi/lo,on?(t):1-(t)))
#define ST(x) {int low=!on&&(x)<e->idle*1.5;Ld=on?1:low?.03:0;Fd=on||low;}
        double Ld,a=AT(0.0);int Fd;ST(a)
        for(int i=0;i<90;i++)voice(c,BLOCK,a,a,Ld,on,Fd,1);
        c->cyc=0;c->ph=0;c->jump=1;
        for(int i=0;i<N;i+=BLOCK){
            double bb=AT((double)(i+BLOCK)/N)*(1+wob(&w,&seed)),inc=(a+bb)/240/sr,p0=c->ph;int n0=c->cyc;ST(bb)
            voice(c,BLOCK,a,bb,Ld,on,Fd,1);
            for(int s=0;s<BLOCK;s++){r->d[0][i+s]=q16(c->exL[s]);r->d[1][i+s]=q16(c->exR[s]);r->d[2][i+s]=q16(c->inl[s]);r->d[3][i+s]=q16(c->mch[s]);}
            if(!nc){r->cs[0]=(float)i;r->rpm[0]=(float)a;nc=1;}
            for(int k=n0+1;k<=c->cyc&&nc<cap;k++){double f=clampd((k-n0-p0)/(inc*BLOCK),0,1);r->cs[nc]=(float)(i+f*BLOCK);r->rpm[nc++]=(float)(a+(bb-a)*f);}
            a=bb;if(i/BLOCK%352==351)PROG(1)
            if(stop&&*stop)goto fail;
        }
        r->nc=nc;free(c);c=0;
    }
    if(done)*done=100;
    return b;
fail:free(c);for(int q=0;q<4;q++)free(raw[q]);bank_free(b);return 0;
}

/* ---- LoopPlayer, GrainPlayer ---- */
typedef struct{int count;float g[LOOPS*2];}LoopP;
typedef struct{double base,on,off;}Grain;
typedef struct{double size,s,H,on0,of0;int live;Grain A,B;}GrainP;
static int at_(int i,int m){return same_len(i*(LOOPS-1)/(double)(m-1));}
static void loops_render(LoopP *l,const Bank *b,double c0,double inc,double rpm,double load,float out[4][BLOCK]){
    int m=l->count,i=0;const Loop *L=b->loops;while(i<m-2&&rpm>L[at_(i+1,m)].rpm)i++;
    int ia=at_(i,m),ib=at_(i+1,m);double x=clampd(log(rpm/L[ia].rpm)/log(L[ib].rpm/L[ia].rpm),0,1),wa=cos(x*1.5708),wb=sin(x*1.5708),ld=clampd(load,0,1),won=sin(ld*1.5708),wof=cos(ld*1.5708);
    float g1[LOOPS*2]={0};g1[ia*2]=(float)(wa*won);g1[ia*2+1]=(float)(wa*wof);g1[ib*2]=(float)(wb*won);g1[ib*2+1]=(float)(wb*wof);
    memset(out,0,4*sizeof out[0]);
    for(int v=0;v<LOOPS*2;v++){
        double a1=g1[v],a0=l->g[v];if(a1<1e-4&&a0<1e-4)continue;
        const Loop *S=&L[v>>1];int16_t *const*d=v&1?S->off:S->on;int len=S->len;double spc=(double)len/S->cycles,st=inc*spc,dg=(a1-a0)/BLOCK,p=fmod(c0,S->cycles)*spc,g=a0;
        for(int s=0;s<BLOCK;s++){
            int j=(int)p;double f=p-j;if(j>=len)j=len-1;int j1=j+1>=len?0:j+1;g+=dg;double a=g*(1-f)*3.0518e-5,bb=g*f*3.0518e-5;
            for(int c=0;c<4;c++)out[c][s]=(float)(out[c][s]+(d[c][j]*a+d[c][j1]*bb));
            p+=st;if(p>=len)p-=len;
        }
        l->g[v]=(float)a1;
    }
}
static int find(const Ramp *r,double rpm,int down){int a=0,b=r->nc-1;while(b-a>1){int m=(a+b)>>1;if((r->rpm[m]<rpm)!=down)a=m;else b=m;}return a;}
static double hop(const GrainP *g,double rpm){return fmax(g->size/2,.012*rpm/120);}
static double pick(const GrainP *g,const Ramp *r,double rpm,int down,int32_t *s){
    double jit=g->size<=1?0:1+rpm/1200;int span=(int)ceil(hop(g,rpm)*2)+2;
    return clampd(find(r,rpm,down)+floor((rnd01(s)-.5)*2*jit+.5)-(span>>2),0,r->nc-span-2);
}
static Grain make(const GrainP *g,const Bank *b,double at,double rpm,int32_t *s){Grain r;r.base=floor(at);r.on=pick(g,&b->on,rpm,0,s);r.off=pick(g,&b->off,rpm,1,s);return r;}
static void grain_render(GrainP *g,const Bank *b,double c0,double inc,double rpm,double load,float out[4][BLOCK],int32_t *rs){
    const int n=BLOCK;float win[BLOCK];memset(out,0,4*sizeof out[0]);
    if(!g->live||c0<g->s-.5||c0>g->s+g->H*3+1){g->s=c0;g->H=hop(g,rpm);g->A=make(g,b,c0,rpm,rs);g->B=make(g,b,c0,rpm,rs);g->live=1;}
    double l=clampd(load,0,1),on1=sin(l*1.5708),of1=cos(l*1.5708),on0=g->on0,of0=g->of0;int i=0;
    while(i<n){
        double left=(g->s+g->H-(c0+inc*i))/inc;int m=!(left<n-i)?n:i+(left>1?(int)ceil(left):1);
        for(int s=i;s<m;s++)win[s]=(float)(.5-.5*cos(3.14159*clampd((c0+inc*s-g->s)/g->H,0,1)));
        for(int v=0;v<4;v++){
            const Grain *r=v&2?&g->A:&g->B;int off=v&1;double w0=off?of0:on0,w1=off?of1:on1;if(w0<1e-4&&w1<1e-4)continue;
            const Ramp *R=off?&b->off:&b->on;const float *cs=R->cs;int last=R->nc-2;double q0=(off?r->off:r->on)+c0-r->base,dw=(w1-w0)/n;
            for(int s=i;s<m;s++){
                double x=win[s],amp=(v&2?1-x:x)*(w0+dw*s)*3.0518e-5,q=q0+inc*s;if(q>last)q=last;if(q<0)q=0;
                int qi=(int)q;double a0=cs[qi],p=a0+(cs[qi+1]-a0)*(q-qi);int j=(int)p;double f=p-j,a=amp*(1-f),bb=amp*f;
                for(int c=0;c<4;c++)out[c][s]=(float)(out[c][s]+(R->d[c][j]*a+R->d[c][j+1]*bb));
            }
        }
        i=m;
        if(i<n||c0+inc*n>=g->s+g->H){g->A=g->B;g->s+=g->H;g->H=hop(g,rpm);g->B=make(g,b,g->s,rpm,rs);if(m==n)break;}
    }
    g->on0=on1;g->of0=of1;
}

/* The engine as it is heard through a race car's body: the first 12 half orders, each with its own slow life. */
typedef struct{double a[12],m[12],on;int32_t seed;}Body;
static void body(Body *b,const Eng *e,double c0,double inc,double rn,double load,double sr,float *L,float *R){
    static const double PH[12]={0,1.1,2.9,.4,5.1,1.7,3.6,.9,4.4,2.2,5.8,3.1};
    double w=sqrt(clampd(load,0,1)),g=clampd(rn/.12,0,1)*(.45+.55*fmin(1,rn/.6)),a0[12],kA=1-exp(-(BLOCK/sr)/.02);b->on+=(w-b->on)*kA;
    double r=e->rough/.03;for(int q=0;q<12;q++){b->m[q]+=.06*(rnd1(&b->seed)*1.5*r-b->m[q]);a0[q]=b->a[q];b->a[q]=(e->ra.off[q]+(e->ra.on[q]-e->ra.off[q])*b->on)*g*(1+clampd(b->m[q],-.6,.6));}
    /* the turn is even over a block: each line from its last two values, no sine a sample */
    double t0=6.2831853*(c0-floor(c0)),y1[12],y2[12],k[12],d[12];
    for(int q=0;q<12;q++){double h=6.2831853*inc*(q+1),p=t0*(q+1)+PH[q];y1[q]=sin(p-h);y2[q]=sin(p-2*h);k[q]=2*cos(h);d[q]=(b->a[q]-a0[q])/BLOCK;}
    for(int i=0;i<BLOCK;i++){
        double l=0,o=0;
        for(int q=0;q<12;q+=2){double y=k[q]*y1[q]-y2[q],z=k[q+1]*y1[q+1]-y2[q+1];y2[q]=y1[q];y1[q]=y;y2[q+1]=y1[q+1];y1[q+1]=z;l+=a0[q]*y;o+=a0[q+1]*z;a0[q]+=d[q];a0[q+1]+=d[q+1];}
        L[i]=(float)(L[i]+l+o);R[i]=(float)(R[i]+.8*l+o);
    }
}

/* ---- PassBy ---- */
#define PN 65536
typedef struct{double sr,x,d,mix,lp,fade,g;int w;float b[PN];}Pass;
static void pass(Pass *p,float *L,float *R,double v,int on){
    const int n=BLOCK,M=PN-1;double sr=p->sr;float *b=p->b;p->mix+=((on?1:0)-p->mix)*.06;
    if(!on&&p->mix<.002){p->mix=0;for(int i=0;i<n;i++){b[p->w]=(float)(.5*((double)L[i]+R[i]));p->w=(p->w+1)&M;}return;}
    double dt=n/sr,span=150,near=7;
    if(v<4){p->x+=(-9-p->x)*dt*1.2;p->fade=fmin(1,p->fade+dt*3);}
    else{p->x+=v*dt;double left=(span-p->x)/v;p->fade+=((left<.12?0:1)-p->fade)*fmin(1,dt*24);if(p->x>span){p->x=-span;p->fade=0;p->d=0;}}
    double r=sqrt(p->x*p->x+near*near),tgt=r/343*sr,d=p->d!=0?p->d:tgt,dd=(tgt-d)/n,g=pow(9/(r+2),.85)*p->fade*1.25,g0=p->g,
        pan=clampd(p->x/(r+4),-1,1),gl=cos((pan+1)*.7854),gr=sin((pan+1)*.7854),k=1-exp(-6.2832*(1500+90000/(r+4))/sr),m=p->mix;
    for(int i=0;i<n;i++){
        b[p->w]=(float)(.5*((double)L[i]+R[i])*1.3);d+=dd;
        double q=p->w-d,jf=floor(q),f=q-jf;int j=(int)jf;double y=b[j&M]*(1-f)+b[(j+1)&M]*f;
        p->lp+=k*(y-p->lp);double o=p->lp*(g0+(g-g0)*i/n)*1.35;L[i]=(float)(L[i]*(1-m)+o*gl*m);R[i]=(float)(R[i]*(1-m)+o*gr*m);p->w=(p->w+1)&M;
    }
    p->d=d;p->g=g;
}

/* ---- EngineRig: the mix ---- */
static const double VIEWS[4][6]={{1,.42,.30,.8,.45,18000},{.62,.72,1,.75,1,1500},{1.15,.10,.06,.25,.2,20000},{1.05,.38,.22,.5,.35,18000}};
struct B{double sr;Core *c;Extras fx;Race ra;Body bd;Biquad low;double rv,ti[2],tg;Pass ps;LoopP lp;GrainP gr;Bank *bank;ParamB p;int id,swap,mode,from,hits;double shFoot,shE;double duck,x,rpm0,master,lpHz,zl,zr,popK,popTo;float g[5];int32_t rnd;};   /* popK: 팝 빈도 against the page's, popTo: the chosen engine's */
static int has(const B *b,int mode){return mode!=M_PHYS&&b->bank&&b->bank->what&(mode==M_LOOP?1:2);}
static void fresh(B *b){memset(b->lp.g,0,sizeof b->lp.g);b->gr.live=0;}
static void set_engine(B *b,int id){
    b->id=id;core_load(b->c,id);if(b->bank&&b->bank->id!=id){bank_free(b->bank);b->bank=0;}fresh(b);
}
B *b_new(double sr){
    B *b=calloc(1,sizeof*b);if(!b)return 0;
    if(!(b->c=core_new(sr,4))){free(b);return 0;}
    b->sr=b->fx.sr=b->ps.sr=sr;b->fx.seed=99173;b->ra.seed=0x5eed17;b->bd.seed=0x1b0d1e5;b->ra.duck=1;b->ra.len=260;bq_high(&b->low,sr,112,-3);b->fx.bovT=9;b->ps.x=-30;b->gr.of0=1;b->gr.H=2;b->gr.size=4;b->lp.count=6;b->id=4;b->swap=-1;b->mode=b->from=M_PHYS;b->duck=b->x=1;b->lpHz=18000;b->rnd=0x1234567;b->c->shR=0x51f7;
    ParamB d={4,M_PHYS,6,4,V_CHASE,{1,1,1,1},1,.35,1,POPS[4],0,.65,0,0};b->p=d;b->popK=b->popTo=b->shE=1;return b;
}
void b_free(B *b){if(b){bank_free(b->bank);free(b->c);free(b);}}
int b_shifting(B *b){return b->c->shM;}   /* the 변속음 is heard now (tests) */
void b_seed(B *b,int32_t rnd){b->rnd=rnd;}
void b_param(B *b,const ParamB *p){
    if(b->master==0){if(p->engine!=b->id)set_engine(b,p->engine);b->swap=-1;}   /* nothing sounds yet: at once */
    else if(p->engine!=(b->swap>=0?b->swap:b->id))b->swap=p->engine;
    if(p->mode!=b->mode){b->from=has(b,b->mode)?b->mode:M_PHYS;b->x=0;b->mode=p->mode;}
    b->p=*p;b->lp.count=p->loops;b->gr.size=p->grain;b->c->pipe=p->pipe;b->c->muff=p->muff;b->c->rough=p->rough;
    b->popTo=p->pops==POPS[p->engine]?1:p->pops/POPS[p->engine];
}
int b_now(B *b){return b->id;}
int b_engine(B *b){return b->swap>=0?b->swap:b->id;}
void b_bank(B *b,Bank *k){if(k->id!=b_engine(b)){bank_free(k);return;}bank_free(b->bank);b->bank=k;fresh(b);if(b->mode!=M_PHYS){b->from=M_PHYS;b->x=0;}}
int b_ready(B *b){return has(b,b->mode);}
static void play(B *b,int mode,double c0,double inc,double rpm,double ld,float o[4][BLOCK]){
    if(mode==M_LOOP)loops_render(&b->lp,b->bank,c0,inc,rpm,ld,o);else grain_render(&b->gr,b->bank,c0,inc,rpm,ld,o,&b->rnd);
}
static void bang(B *b,double power){int side=rnd01(&b->rnd)<.5?0:1;b->c->pop+=power;b->c->popB=side;b->hits++;}
void b_render(B *b,Frame *f,double vol,float *outL,float *outR){
    Core *c=b->c;double sr=b->sr,dt=BLOCK/sr;float out[4][BLOCK],t2[4][BLOCK];
    if(b->swap>=0){b->duck-=dt/.05;if(b->duck<=0){b->duck=0;if(b->master<=.02*vol){set_engine(b,b->swap);b->swap=-1;}}}   /* the page swapped at once, its smoothed level still at 0.4: a click */
    else if(b->duck<1)b->duck=fmin(1,b->duck+dt/.09);
    if(b->id==b->p.engine)b->popK=b->popTo;   /* another engine: from its first block on, not in the old one's last 50 ms */
    const Eng *e=c->e;double amt=e->pop*b->popK,rA=b->rpm0,rB=f->rpm,rn=rB/e->red;b->rpm0=rB;
    int son=b->p.shift>0&&b_shifts(c->id);   /* 변속음 on: it takes the upshift pop's place */
    if(f->ev&EV_BOV){b->fx.bov=f->bovB>0?f->bovB:.8;b->fx.bovT=0;}
    if(f->ev&(EV_UP|EV_DOWN))b->fx.clk=1;
    if(!e->ra.gear&&!son&&f->ev&EV_UP&&rn>.55&&rnd01(&b->rnd)<(.35+.6*amt)*fmin(1,amt*4))bang(b,.35+.6*e->pop*rnd01(&b->rnd));
    if(f->ev&EV_LIM&&rnd01(&b->rnd)<.55*amt)bang(b,.3+.5*rnd01(&b->rnd));
    if(f->on&&!f->fired&&f->cutFuel&&rn>.32&&f->fuel>.04&&rnd01(&b->rnd)<dt*26*amt*fmin(1,f->fuel*1.6)*rn){
        double r=rnd01(&b->rnd),p=.25+r*rnd01(&b->rnd);bang(b,p);f->fuel-=.05+.05*p;}
    if(son||c->shM){   /* how hard: the rpm and the pedal just before; a gentle or slow shift has none */
        if(!c->shM||b->shFoot<f->thr)b->shFoot=fmax(f->thr,b->shFoot*exp(-dt/.10));
        double h=clampd((rn-.28)/.38,0,1)*pow(clampd((b->shFoot-.20)/.60,0,1),.8);
        if(son&&f->ev&EV_SHIFT&&h>=.12){
            double r=rnd1(&c->shR);rnd1(&c->shR);c->shA=b->p.shift;c->shAmp=pow(10,(-22*(1-h)+1.2*r)/20);
            c->shLeft=c->shN=(int)fmax(1,SHIFT[c->id].count*(.35+.65*h)*(1+.12*rnd1(&c->shR))+.5);c->shK=0;c->shT=c->shJ=c->shS=c->shP=0;c->shPh=0;c->shM=1;}
    }else b->shFoot=f->thr;
    double inc=(rA+rB)/240/sr,c0=c->cyc+c->ph;
    int smp=has(b,b->mode),old=b->x<1,oldS=old&&has(b,b->from),phys=!smp||(old&&!oldS);
    voice(c,BLOCK,rA,rB,f->load,f->thr,f->fired,phys);
    double x0=b->x;if(old)b->x=fmin(1,b->x+dt/.06);double x1=b->x,k=fmin(1,rB/(e->idle*.8)),ld=f->fired?fmin(1,f->load):0;
    if(smp&&inc>0)play(b,b->mode,c0,inc,rB,ld,out);else memset(out,0,sizeof out);
    if(oldS&&inc>0)play(b,b->from,c0,inc,rB,ld,t2);else memset(t2,0,sizeof t2);
    const float *src[4]={c->exL,c->exR,c->inl,c->mch};
    for(int q=0;q<4;q++){
        const float *p=src[q];float *o=out[q];int pop=q<2&&!phys;
        for(int i=0;i<BLOCK;i++){
            double x=x0+(x1-x0)*i/BLOCK,now=smp?o[i]*k:p[i],was=oldS?t2[q][i]*k:p[i];
            o[i]=(float)((old?now*x+was*(1-x):now)+(pop?p[i]:0));
        }
    }
    if(rB<170){double z0=fmin(1,rA/170),z1=rB/170;for(int q=0;q<4;q++)for(int i=0;i<BLOCK;i++)out[q][i]=(float)(out[q][i]*(z0+(z1-z0)*i/BLOCK));}
    extras(&b->fx,e,f);
    int rc=e->ra.gear>0;double du0=b->ra.duck;
    if(rc){
        bq_run(&b->low,out[0],out[1],BLOCK);body(&b->bd,e,c0,inc,rn,f->on?ld:0,sr,out[0],out[1]);   /* nothing booming under 90 Hz */
        double tg=b->tg+(e->ra.tilt-b->tg)*.1,l=pow(10,-tg/40),h=pow(10,tg/40),kt=1-exp(-6.2832*420/sr);b->tg=tg;
        for(int q=0;q<2;q++)for(int i=0;i<BLOCK;i++){double v=out[q][i];b->ti[q]+=kt*(v-b->ti[q]);out[q][i]=(float)(v*h+b->ti[q]*(l-h));}
        race(&b->ra,e,f,sr,&b->p);
    }
    if(c->shM||b->shE<.999){
        double e0=b->shE,to=c->shM==1?.68:c->shM==2?1-SHIFT[c->id].dip*exp(-c->shT/.25):1;to=1-(1-to)*fmin(1,c->shAmp*1.3)*c->shA;b->shE=e0+(to-e0)*(1-exp(-dt/.006));
        for(int q=0;q<2;q++)for(int i=0;i<BLOCK;i++)out[q][i]=(float)(out[q][i]*(e0+(b->shE-e0)*i/BLOCK)+c->sx[i]);
    }else b->shE=1;
    const double *V=b->p.view==V_CABIN&&e->cabin[0]>0?e->cabin:VIEWS[b->p.view];float g0[5];memcpy(g0,b->g,sizeof g0);
    for(int i=0;i<5;i++)b->g[i]=(float)(b->g[i]+(V[i]*b->p.user[i==4?2:i]-b->g[i])*.08);
    double rv0=b->rv;b->rv+=(V[3]-b->rv)*.08;b->lpHz+=((rc?fmin(V[5],e->ra.lp):V[5])-b->lpHz)*.05;double kl=1-exp(-6.2832*fmin(b->lpHz,sr*.47)/sr),mT=vol*b->duck,m0=b->master;b->master+=(mT-m0)*.12;double m1=b->master,zl=b->zl,zr=b->zr;
    float L[BLOCK],R[BLOCK];
#define MIX(i) (g0[i]+((double)b->g[i]-g0[i])*r)
    for(int i=0;i<BLOCK;i++){
        double r=i/(double)BLOCK,a=MIX(0);zl+=kl*(out[0][i]-zl);zr+=kl*(out[1][i]-zr);if(rc)a*=du0+(b->ra.duck-du0)*r;   /* the cut */
        double n=out[2][i]*MIX(1)*.62,m=out[3][i]*MIX(2)*.75+b->fx.road[i]*MIX(4),t=b->fx.turbo[i]*MIX(3)+(rc?b->ra.y[i]*(rv0+(b->rv-rv0)*r):0);
        L[i]=(float)(zl*a+n+m+t);R[i]=(float)(zr*a+n+m+t);
    }
    b->zl=zl;b->zr=zr;
    pass(&b->ps,L,R,f->v,b->p.view==V_TRACK);
    for(int i=0;i<BLOCK;i++){double m=(m0+(m1-m0)*i/BLOCK)*1.5,y=L[i]*m;outL[i]=(float)(y/(1+.42*fabs(y)));y=R[i]*m;outR[i]=(float)(y/(1+.42*fabs(y)));
        if(rc){double q=b->ra.cr[i]*m*b->p.user[0];outL[i]=(float)(outL[i]+q);outR[i]=(float)(outR[i]+q*.94);}}   /* the crack over the engine, not pressed flat with it */
}
int b_hits(B *b){return b->hits;}
