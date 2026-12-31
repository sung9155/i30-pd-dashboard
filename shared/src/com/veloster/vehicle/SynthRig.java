package com.veloster.vehicle;

/**
 * One of the owner's synthesizers (SynthSet) as it plays: shared/native/rig.c behind JNI, stereo at the output's rate. The audio
 * thread's alone, but for the bake: 루프 and 그래뉼러 play from recordings the engine model makes of itself (seconds of CPU), so a
 * background thread makes them while 물리 합성 (or the set before) goes on. No library (another CPU, one without NEON, a broken install): there()
 * is false and EngineSound plays 기존 소리.
 */
final class SynthRig {
    static native long create(int kind,int rate,int unit,boolean full);
    static native void destroy(long rig);
    static native void param(long rig,double[] p);
    static native int render(long rig,double[] in,short[] beep,float gain,short[] out,int n);
    static native double rpm(long rig);
    static native void lap(long rig,int on);
    static native boolean lapNow(long rig,double[] out);
    static native long bake(int engine,int rate,double muffler,double pipe,int what);
    static native void bakeStop();
    static native void bankFree(long bank);
    static native void bank(long rig,long bank,double[] p);
    static native boolean neon();
    static native double[] bench(int kind,int engine,int rate,double seconds,double pedal);

    private static int lib;   // 0 not tried, 1 there, -1 not
    static synchronized boolean there(){
        if(lib==0)try{System.loadLibrary("i30synth");lib=neon()?1:-1;}
            catch(LinkageError e){lib=-1;android.util.Log.w("VehicleDash","Engine synth: no library, the old sounds play: "+e);}
        return lib>0;
    }
    /** render's in: the car now, then the output stage. */
    static final int RPM=0,PEDAL=1,BOOST=2,SPEED=3,REDLINE=4,LEAD=5,GEAR=6,DCT=7,VOLUME=8,Y0=9,Y1=10,CUT=11,G0=12,G1=13,TONE=14,AT=15,AGE=16;   // AT, AGE: when the rpm came (ms) and how long ago (s), as RpmProjection; AT 0: not known
    final double[] in=new double[17];
    final int kind,rate,unit;private long rig;private int[] had;private double[] p;int pops;
    /** What the bank in use, and the one being made, were made of (engine, muffler, pipe, loops or ramps); null: none. */
    private double[] have,making;private volatile Object[] made;private Thread baker;private long changed;
    static final long BAKE_WAIT_MS=300;   // a slider still moving
    private SynthRig(int kind,int rate,int unit,boolean full){this.kind=kind;this.rate=rate;this.unit=unit;rig=create(kind-1,rate,unit,full);}
    /** null: not playable here. */
    static SynthRig open(int kind,int rate,int unit){return open(kind,rate,unit,false);}
    /** full: the reverb at the whole rate, as the pages play it (the phone); the head unit's is at half. */
    static SynthRig open(int kind,int rate,int unit,boolean full){
        if(kind==SynthSet.OLD||!there())return null;SynthRig s=new SynthRig(kind,rate,unit,full);
        if(s.rig==0){android.util.Log.w("VehicleDash","Engine synth: not enough memory");return null;}return s;}
    /** The settings now (cheap while they are the same array), and the bake they need. */
    void set(int[] v,long now){
        if(v!=had){had=v;double[] q=SynthSet.params(v);if(p!=null&&q[1]!=p[1])have=null;p=q;param(rig,p);changed=now;}
        if(kind!=SynthSet.B)return;
        Object[] m=made;
        if(m!=null){made=null;baker=null;long b=(Long)m[0];if(b!=0){double[] of=(double[])m[1];if(same(of,want())){bank(rig,b,p);have=of;}else bankFree(b);}making=null;}
        double[] w=want();
        if(w==null||same(w,have)||now-changed<BAKE_WAIT_MS&&have!=null)return;
        if(baker!=null){if(!same(w,making))bakeStop();return;}
        final double[] of=w;making=of;final int r=rate;
        baker=new Thread(new Runnable(){public void run(){
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);long t=android.os.SystemClock.uptimeMillis();
            long b=bake((int)of[0],r,of[1],of[2],(int)of[3]);
            android.util.Log.i("VehicleDash","Engine synth: "+(b==0?"bake stopped":of[3]==1?"loops baked":"grains baked")+" in "+(android.os.SystemClock.uptimeMillis()-t)+" ms, "+SynthSet.B_ENGINES[(int)of[0]]);
            synchronized(SynthRig.this){if(rig==0){if(b!=0)bankFree(b);}else made=new Object[]{b,of};}
        }},"synth-bake");baker.start();
    }
    private double[] want(){return p[11]==SynthSet.PHYS?null:new double[]{p[1],p[9],p[8],p[11]==SynthSet.LOOP?1:2};}
    private static boolean same(double[] a,double[] b){return a!=null&&b!=null&&java.util.Arrays.equals(a,b);}
    /** n frames (whole units) into out, interleaved. beep: mono at rate, or null. */
    boolean render(short[] beep,float gain,short[] out,int n){int k=render(rig,in,beep,gain,out,n);if(k<0)return false;pops=k;return true;}
    double rpmNow(){return rpm(rig);}
    /** 시연 주행 (the phone's 미리듣기): the synthesizer's page's own car and demo drive (lap.c) in place of in's values. 1 from the starter motor on, 2 idling already, 0 off. */
    void lap(int on){lap(rig,on);}
    /** Its rpm, throttle, brake (0..1), gear, km/h; false: not on. */
    boolean lapNow(double[] o){return lapNow(rig,o);}
    /** The bake's thread ends by itself; what it made goes with it. */
    synchronized void close(){if(baker!=null)bakeStop();Object[] m=made;made=null;if(m!=null&&(Long)m[0]!=0)bankFree((Long)m[0]);if(rig!=0)destroy(rig);rig=0;}
}
