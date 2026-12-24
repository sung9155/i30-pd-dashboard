/* 설치 안내 페이지의 엔진음: owner 합성기(shared/native, 폰 앱과 같은 원본)를 브라우저에서 부르는 겉껍질. 계산은 모두 rig.c가 한다. */
#include "synth.h"
#define X(n) __attribute__((export_name(#n))) n
static double P[P_N];static float L[2048],R[2048];static double O5[5];
Rig *X(w_open)(int kind,double sr,int unit){return rig_open(kind,sr,unit,0);}
void X(w_free)(Rig *r){rig_free(r);}
double *X(w_param)(void){return P;}
/* 원본 페이지의 기본값: 엔진마다 다른 튜닝을 채운다 */
void X(w_defaults)(int kind,int e){
    memset(P,0,sizeof P);P[P_ENGINE]=e;P[P_FIT]=1;if(!kind){a_default(e,P+P_A);return;}
    for(int i=0;i<4;i++)P[P_USER+i]=1;P[P_PIPE]=1;P[P_MUFF]=.35;P[P_ROUGH]=1;P[P_MODE]=M_PHYS;P[P_LOOPS]=6;P[P_GRAIN]=4;P[P_SPACE]=1;P[P_POPS]=b_pops(e);}
void X(w_apply)(Rig *r){rig_param(r,P);}
void X(w_car)(Rig *r,double rpm,double pedal,double boost,double kmh,double redline,int gear){Car c={rpm,pedal,boost,kmh,redline,0,gear,1};rig_car(r,&c);}
int X(w_render)(Rig *r,int n,double vol,double g0,double g1){Out o={vol,1,1,0,g0,g1,1};return rig_render(r,n,&o,0,L,R);}
float *X(w_l)(void){return L;}
float *X(w_r)(void){return R;}
void X(w_lap)(Rig *r,int on){rig_lap(r,on);}
double *X(w_now)(Rig *r){memset(O5,0,sizeof O5);if(!rig_lap_now(r,O5))O5[0]=rig_rpm(r);return O5;}
/* 엔진의 공회전과 한계 회전수 */
double X(w_spec)(int kind,int e,int what){if(!kind){Spec s=a_spec(e);return what?s.limit:s.idle;}SpecB b=b_spec(e);return what?b.red:b.idle;}
