/* The owner's two engine synthesizers in C: "엔진음 합성기" (A, synth_a.c) and "레이싱 엔진음 합성기" (B, synth_b.c), the web pages'
 * equations and constants unchanged (double where JavaScript had numbers, float where it had Float32Array), so the same
 * frames and seeds give the same waveform (tests/native). fx.c: the Web Audio nodes they play through. rig.c: the car's real
 * values into the frames the pages' own vehicle physics used to make, the output stage and the handle jni.c gives Java. */
#ifndef SYNTH_H
#define SYNTH_H
#include <math.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#define BLOCK 128
#define PI 3.141592653589793
static inline double clampd(double x,double a,double b){return x<a?a:x>b?b:x;}
static inline int clampi(int x,int a,int b){return x<a?a:x>b?b:x;}
/* xorshift32 as in the pages: -1..1 */
static inline int32_t xs(int32_t s){uint32_t u=(uint32_t)s;u^=u<<13;u^=(uint32_t)u>>17;u^=u<<5;return (int32_t)u;}
static inline double rnd1(int32_t *s){*s=xs(*s);return *s/2147483648.0;}
static inline double rnd01(int32_t *s){return rnd1(s)*.5+.5;}   /* the pages' Math.random */

/* tanh and sin from small tables (cubic Hermite, off by 1e-8 and 1e-9): the library's cost a third of the whole. */
extern float TANH_T[258];extern double SIN_T[257];void tables_init(void);
static inline double tanh_(double x){
    double a=fabs(x);if(a>=7.99)return x<0?-1:1;
    double u=a*32;int i=(int)u;double f=u-i,p=TANH_T[i],q=TANH_T[i+1],m=(1-p*p)*.03125,n=(1-q*q)*.03125,d=q-p,y=p+f*(m+f*((3*d-2*m-n)+f*(m+n-2*d)));return x<0?-y:y;
}
static inline double sin_(double rad){   /* rad >= 0 */
    double u=rad*(256/6.283185307179586);int i=(int)u;double f=u-i;i&=255;
    double p=SIN_T[i],q=SIN_T[i+1],m=SIN_T[(i+64)&255]*.02454369260617026,n=SIN_T[(i+65)&255]*.02454369260617026,d=q-p;return p+f*(m+f*((3*d-2*m-n)+f*(m+n-2*d)));
}

/* One block (128 samples) of what the pages' vehicle physics handed the sound. */
enum{EV_UP=1,EV_DOWN=2,EV_LIM=4,EV_BOV=8,EV_SHIFT=16};
typedef struct{
    double rpm,thr,load,boost,v,torque;   /* boost: A's spool / B's boost, 0..1; v m/s; torque / peak torque (B) */
    double n0,nUp,cold,bov,bovB,fuel;     /* A: rpm/limit before this block and at the upshift, the cut's loudness, blow-off now; B: blow-off's boost, unburnt fuel (the rig takes from it) */
    int fired,cutFuel,cut,over,gear,on,ev;
    int crank;                            /* the starter motor turns (시연 주행 only) */
}Frame;

/* ---- A ---- */
typedef struct A A;
enum{A_PIPE,A_MUFF,A_UNEVEN,A_ROUGH,A_POPS,A_TURBO,A_EXHAUST,A_INTAKE,A_MECH,A_N};
#define A_ENGINES 8
typedef struct{double idle,limit,shift;}Spec;
Spec a_spec(int e);
void a_default(int e,double *t);
A *a_new(double sr);
void a_free(A*);
void a_seed(A*,int32_t core,int32_t bang);
void a_load(A*,int e,const double *t);     /* the same engine: the tuning only */
void a_render(A*,const Frame*,float *L,float *R,float *PL,float *PR);   /* PL, PR: the pops' own channel */

/* ---- B ---- */
#define B_ENGINES 10
#define LOOPS 12
enum{M_LOOP,M_GRAIN,M_PHYS};
enum{V_CHASE,V_CABIN,V_TAIL,V_TRACK};
typedef struct{double idle,red,shift,wheel,final;int turbo;double lag;int race;double wet,level;}SpecB;   /* race: straight-cut gears; wet: its share of 공간; level: against the other engines */
SpecB b_spec(int e);
double b_curve(int e,double rn);
typedef struct{int cycles,len;double rpm;int16_t *on[4],*off[4];}Loop;
typedef struct{int16_t *d[4];int n,nc;float *cs,*rpm;}Ramp;
typedef struct Bank{int id,what;Loop loops[LOOPS];Ramp on,off;}Bank;   /* what: 1 loops, 2 ramps */
/* NULL when *stop became nonzero. seed: the slow rpm wander. */
Bank *bank_make(int id,double sr,double muff,double pipe,int what,int32_t seed,volatile int *stop,volatile int *done);
void bank_free(Bank*);
typedef struct B B;
B *b_new(double sr);
void b_free(B*);
void b_seed(B*,int32_t rnd);
typedef struct{int engine,mode,loops,grain,view;double user[4],pipe,muff,rough,pops,crack,whine,clack,shift;}ParamB;   /* pops: 팝 빈도, b_pops() = the page's; crack, whine, clack a race car's, 0..1; shift: 변속음, 0..1 */
int b_shifts(int e);int b_shifting(B*);                       /* this engine has a 변속음 (SHIFT) */
double b_pops(int e);
void b_param(B*,const ParamB*);
int b_engine(B*);
void b_bank(B*,Bank*);                     /* owned by B from here on */
int b_ready(B*);
void b_render(B*,Frame*,double vol,float *L,float *R);

/* ---- lap: the pages' own cars and demo drives (시연 주행) ---- */
typedef struct Lap Lap;
double a_phase(A*);int a_now(A*);int b_now(B*);   /* the crank's place, the engine that sounds now (after a swap's fade) */
Lap *lap_new(int kind,int engine,int crank,int32_t seed);   /* crank: from the starter motor on, else idling */
void lap_step(Lap*,int engine,double dt,double phase,Frame*);
void lap_fuel(Lap*,double);
void lap_now(const Lap*,double *o5);       /* rpm, throttle, brake, gear, km/h */

/* ---- fx: the Web Audio nodes ---- */
typedef struct{double b0,b1,b2,a1,a2,x1[2],x2[2],y1[2],y2[2];}Biquad;
void bq_low(Biquad*,double sr,double hz,double qDb);
void bq_high(Biquad*,double sr,double hz,double qDb);
void bq_shelf(Biquad*,double sr,double hz,double db);
void bq_run(Biquad*,float *L,float *R,int n);
typedef struct Comp Comp;
Comp *comp_new(double sr,double thr,double knee,double ratio,double attack,double release);
void comp_run(Comp*,float *L,float *R,int n);
void comp_free(Comp*);
void comp_rest(Comp*);                     /* as after a silence */
typedef struct Conv Conv;
Conv *conv_new(const float *hl,const float *hr,int len,int n,double sr);   /* n: a block, a power of 2 up to 4096 */
void conv_run(Conv*,const float *L,const float *R,float *oL,float *oR);   /* one block: writes */
int conv_quiet(Conv*);                     /* only zeros went in for the whole response */
void conv_free(Conv*);
enum{IR_TUNNEL_A,IR_ECHO_A,IR_CIRCUIT,IR_TUNNEL_B};
int ir_make(int kind,double sr,int32_t seed,float **hl,float **hr);       /* its length; normalized as Chrome plays it */

/* ---- rig: the car's values in, stereo out ---- */
typedef struct Rig Rig;
enum{P_KIND,P_ENGINE,P_FIT,P_VIEW,P_A,          /* A: the 9 sliders from P_A */
     P_USER=P_A,P_PIPE=P_USER+4,P_MUFF,P_ROUGH,P_MODE,P_LOOPS,P_GRAIN,P_SPACE,P_POPS,P_CRACK,P_WHINE,P_CLACK,P_SHIFT,P_PEDAL,P_N};   /* P_PEDAL: 페달 반응 of either kind, 0 off, 1 as picked (rig.c PEDAL_*) */
Rig *rig_open(int kind,double sr,int unit,int full);   /* kind 0: A, 1: B; unit: frames of one reverb block (1024, 2048); full: the reverb at the whole rate as the pages have it (the phone), not at half (the head unit) */
#define rig_new(kind,sr,unit) rig_open(kind,sr,unit,0)
void rig_free(Rig*);
void rig_param(Rig*,const double *p);
/* rpm NaN: off. boost NaN: none measured (the page's own spool model). redline: the car's. lead in seconds.
 * at: when the rpm came (ms, any clock; 0: not known, then only another value is a new one), age: how long ago, s. */
typedef struct{double rpm,pedal,boost,speed,redline,lead;int gear,dct;double at,age;}Car;
void rig_car(Rig*,const Car*);
/* volume 0..2; y0..y1: the voices' yield, before the beep; cut: the synthesizers' own 저음 in Hz, 0 = none, the page's sound;
 * tone: 자동's output, all of it at CEIL_SRC so that the music it joins has room; g0..g1: the output's fades. */
typedef struct{double volume,y0,y1,cut,g0,g1;int tone;}Out;
int rig_render(Rig*,int n,const Out*,const float *beep,float *L,float *R);   /* n: whole units; beep: mono or NULL; 0: no engine set or a wrong n */
int rig_wants(Rig*);                       /* the bank its mode plays from: 0 none, 1 loops, 2 ramps */
int fx_neon(void);
void rig_bank(Rig*,Bank*,const double *p); /* p: the params it was made for; not the current ones: freed */
double rig_rpm(Rig*);                      /* what it sounds at: the engine's, after "엔진에 맞춤" */
int rig_flames(Rig*);
/* on: 시연 주행 instead of rig_car's values (1 with the starter motor, 2 already running, 0 off); now: false when it is not on */
void rig_lap(Rig*,int on);
int rig_lap_now(Rig*,double *o5);
int rig_bench(int kind,int engine,double sr,double sec,double pedal,double *out5);   /* pedal < 0: full throttle, no 페달 반응, every mode; else that much of it, on and off the pedal, physics alone */
#endif
