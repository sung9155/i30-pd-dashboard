package com.veloster.vehicle;

import java.io.RandomAccessFile;

/**
 * The CPU as the engine sound's thread meets it (12-23: the synthesizers' gaps were this thread waiting its turn, not its work):
 * begin() before a block, made() and put() inside it, mark() after it and since() at a late say whether it ran, waited for a CPU or slept (a GC pause is sleep) in between; load()
 * says whether the whole head unit is out of CPU, so that a synthesizer goes down to half its rate instead of holding up the
 * drawing. The files stay open and nothing is allocated but since()'s text. No such file (a PC): it knows nothing.
 */
final class CpuWatch {
    private final byte[] b=new byte[256];private final long[] v=new long[8];private RandomAccessFile sched,stat;
    private long ran,waited,at,idle,total,ran0,waited0,t0,tMade,tPut;private int busy,calm;boolean shed;
    /** load(), asked every SLOW_S: this little idle twice running = shed, this much for a minute = back (driving with a synthesizer on leaves 12 to 21 %). */
    static final double FULL=.04,ROOM=.15;static final int TWICE=2,MINUTE=12;
    CpuWatch(String schedstat,String procStat){sched=file(schedstat);stat=file(procStat);}
    private static RandomAccessFile file(String p){try{return new RandomAccessFile(p,"r");}catch(java.io.IOException|RuntimeException e){return null;}}
    /** The numbers of the first line into v; how many. */
    private int read(RandomAccessFile f){
        if(f==null)return 0;int n;try{f.seek(0);n=f.read(b,0,b.length);}catch(java.io.IOException e){return 0;}
        return parse(b,n,v);}
    static int parse(byte[] b,int n,long[] v){
        int k=0;long x=-1;for(int i=0;i<n&&k<v.length;i++){int c=b[i];if(c>='0'&&c<='9'){x=(x<0?0:x)*10+c-'0';}else{if(x>=0){v[k++]=x;x=-1;}if(c=='\n')break;}}
        if(x>=0&&k<v.length)v[k++]=x;return k;}
    void mark(long now){if(read(sched)>=2){ran=v[0];waited=v[1];at=now;}}
    /** A block starts here; made: the synthesizer is done; put: it lies in the ring (then the copy into the track, mark). Without
     *  these a late whose time went into the making itself read "since the last block 0 ms". */
    void begin(long now){if(read(sched)>=2){ran0=v[0];waited0=v[1];t0=tMade=tPut=now;}}
    void made(long now){tMade=tPut=now;}
    void put(long now){tPut=now;}
    /** "" while it knows nothing. */
    String since(long now){
        if(at==0||read(sched)<2)return "";long r=(v[0]-ran)/1000000,w=(v[1]-waited)/1000000,all=now-at;
        String s=", since the last block "+all+" ms: ran "+r+", waited for a CPU "+w+", slept "+Math.max(0,all-r-w);
        if(t0==0||at<t0)return s;all=at-t0;r=(ran-ran0)/1000000;w=(waited-waited0)/1000000;   // and that block itself
        return s+"; making it "+all+" ms (synth "+(tMade-t0)+", ring "+(tPut-tMade)+", track "+(at-tPut)+"): ran "+r+", waited "+w+", slept "+Math.max(0,all-r-w);}
    /** Every SLOW_S: true when shed changed. */
    boolean load(){
        if(read(stat)<4)return false;long t=0;int k=0;for(;k<7;k++)t+=v[k];long i=v[3]+v[4],dt=t-total,di=i-idle;boolean first=total==0;total=t;idle=i;   // user nice system idle iowait irq softirq
        return !first&&dt>0&&step(di/(double)dt);}
    boolean step(double part){
        busy=part<FULL?busy+1:0;calm=part>ROOM?calm+1:0;boolean was=shed;
        if(!shed&&busy>=TWICE||shed&&calm>=MINUTE){shed=!shed;busy=calm=0;}return shed!=was;}
    void close(){for(RandomAccessFile f:new RandomAccessFile[]{sched,stat})if(f!=null)try{f.close();}catch(java.io.IOException e){/* gone */}sched=stat=null;}
}
