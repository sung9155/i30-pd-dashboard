/* SynthRig.java's side. One thread at a time per rig; bake runs on its own thread, one at a time. */
#include <jni.h>
#include "synth.h"
#define N 2048
typedef struct{Rig *r;float L[N],R[N],beep[N];jshort s[N*2];}H;
#define F(ret,name) JNIEXPORT ret JNICALL Java_com_veloster_vehicle_SynthRig_##name
static H *h(jlong p){return (H*)(intptr_t)p;}
F(jlong,create)(JNIEnv *e,jclass c,jint kind,jint sr,jint unit,jboolean full){(void)e;(void)c;H *x=calloc(1,sizeof*x);if(!x)return 0;x->r=rig_open(kind!=0,sr,unit,full);if(!x->r){free(x);return 0;}return (jlong)(intptr_t)x;}
F(void,destroy)(JNIEnv *e,jclass c,jlong p){(void)e;(void)c;if(p){rig_free(h(p)->r);free(h(p));}}
F(void,param)(JNIEnv *e,jclass c,jlong p,jdoubleArray a){(void)c;double q[P_N]={0};int n=(*e)->GetArrayLength(e,a);(*e)->GetDoubleArrayRegion(e,a,0,n<P_N?n:P_N,q);rig_param(h(p)->r,q);}
/* in: SynthRig.IN_*; beep: mono 44.1 kHz pcm of 32000 at gain, or null; out: stereo pcm. Returns the pops so far, -1: nothing made. */
F(jint,render)(JNIEnv *e,jclass c,jlong p,jdoubleArray in,jshortArray beep,jfloat gain,jshortArray out,jint n){
    (void)c;H *x=h(p);double v[17];if(n<1||n>N)return -1;
    (*e)->GetDoubleArrayRegion(e,in,0,17,v);
    Car k={v[0],v[1],v[2],v[3],v[4],v[5],(int)v[6],v[7]>.5,v[15],v[16]};Out o={v[8],v[9],v[10],v[11],v[12],v[13],v[14]>.5};
    if(beep){(*e)->GetShortArrayRegion(e,beep,0,n,x->s);for(int i=0;i<n;i++)x->beep[i]=x->s[i]/32000.f*gain;}
    rig_car(x->r,&k);if(!rig_render(x->r,n,&o,beep?x->beep:0,x->L,x->R))return -1;
    for(int i=0;i<n;i++){float a=x->L[i]*32000.f,b=x->R[i]*32000.f;x->s[i*2]=(jshort)(a<0?a-.5f:a+.5f);x->s[i*2+1]=(jshort)(b<0?b-.5f:b+.5f);}
    (*e)->SetShortArrayRegion(e,out,0,n*2,x->s);return rig_flames(x->r);
}
F(jdouble,rpm)(JNIEnv *e,jclass c,jlong p){(void)e;(void)c;return rig_rpm(h(p)->r);}
F(void,lap)(JNIEnv *e,jclass c,jlong p,jint on){(void)e;(void)c;rig_lap(h(p)->r,on);}
F(jboolean,lapNow)(JNIEnv *e,jclass c,jlong p,jdoubleArray a){(void)c;double o[5];if(!rig_lap_now(h(p)->r,o))return 0;(*e)->SetDoubleArrayRegion(e,a,0,5,o);return 1;}
static volatile int stop;
F(jlong,bake)(JNIEnv *e,jclass c,jint engine,jint sr,jdouble muff,jdouble pipe,jint what){(void)e;(void)c;stop=0;return (jlong)(intptr_t)bank_make(clampi(engine,0,B_ENGINES-1),sr,muff,pipe,what,0x51f15e,&stop,0);}
F(void,bakeStop)(JNIEnv *e,jclass c){(void)e;(void)c;stop=1;}
F(void,bankFree)(JNIEnv *e,jclass c,jlong b){(void)e;(void)c;bank_free((Bank*)(intptr_t)b);}
F(void,bank)(JNIEnv *e,jclass c,jlong p,jlong b,jdoubleArray a){(void)c;double q[P_N]={0};(*e)->GetDoubleArrayRegion(e,a,0,P_N,q);rig_bank(h(p)->r,(Bank*)(intptr_t)b,q);}
F(jboolean,neon)(JNIEnv *e,jclass c){(void)e;(void)c;return fx_neon()!=0;}
F(jdoubleArray,bench)(JNIEnv *e,jclass c,jint kind,jint engine,jint sr,jdouble sec,jdouble pedal){(void)c;double o[5];if(!rig_bench(kind,engine,sr,sec,pedal,o))return 0;jdoubleArray a=(*e)->NewDoubleArray(e,5);if(a)(*e)->SetDoubleArrayRegion(e,a,0,5,o);return a;}
