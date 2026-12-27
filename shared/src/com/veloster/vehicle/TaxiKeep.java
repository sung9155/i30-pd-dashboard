package com.veloster.vehicle;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/** 택시 운행 이어 가기 (idea from upstream c3a5de95): the running trip, or its receipt, in one small file of the app (TaxiCluster.line,
 *  the area the trip started in, the wall clock; no position), so the meter goes on when the head unit is on again within
 *  HOUR_MS. Not in the settings backup, which takes the preferences only. A broken file is a new trip without a word.
 *  The wall clock is all that survives the power: a head unit may start in 2015 until its clock is set, so a clock behind the
 *  file's is waited for (WAIT_MS) before it counts as set back, and a file written before the clock was ever set (older than
 *  this app's build) is never used. Reads and writes on this class's own thread. Plain Java: host-tested (TaxiKeepTest). */
final class TaxiKeep {
    static final long HOUR_MS=3600000,EVERY_MS=10000,WAIT_MS=120000;
    static final int WAIT=0,NEW=1,RESUME=2;
    private final ExecutorService io=Executors.newSingleThreadExecutor(new ThreadFactory(){
        public Thread newThread(Runnable r){Thread t=new Thread(r,"taxi-keep");t.setDaemon(true);return t;}});
    private final File file;
    /** The last asked for: on a slow disk only that one is written. */
    private volatile String latest;
    private volatile boolean loaded;private long builtMs,saved;private boolean asked;private long askedAt;
    /** The kept meter (TaxiCluster.line's values) and its start area, after RESUME. */
    Map<String,Object> meter;int startZone=-1;
    /** What was decided, for VehicleDash's log line. */
    volatile String note;

    /** apk: this app's own, for its build time (BuildOrder). */
    TaxiKeep(File file,final File apk){
        this.file=file;
        io.execute(new Runnable(){public void run(){try{load(apk);}catch(RuntimeException e){meter=null;}loaded=true;}});
    }
    private void load(File apk){
        builtMs=BuildOrder.built(apk)*1000L;String s=PeakStore.read(file);if(s==null)return;
        String[] l=s.split("\n");if(l.length!=4||!l[0].equals(PeakStore.crc(l[1]+"\n"+l[2]+"\n"+l[3])))return;
        saved=Long.parseLong(l[1]);startZone=Integer.parseInt(l[2]);
        if(startZone< -1||startZone>=TaxiZoneData.TARIFFS.length)startZone=-1;
        meter=SettingsBackup.parseJson(l[3]);
    }
    /** Asked at each tick until it is not WAIT; now: elapsedRealtime. */
    int decide(long wall,long now){
        if(!loaded)return WAIT;
        if(!asked){asked=true;askedAt=now;}
        if(meter==null)return NEW;
        long off=wall-saved;
        if(saved<builtMs)return fresh("clock not set when kept");
        if(off<0)return now-askedAt<WAIT_MS?WAIT:fresh("clock set back");
        if(off>=HOUR_MS)return fresh("off "+off/60000+" min");
        note="TAXI resumed, off "+off/1000+" s";return RESUME;
    }
    private int fresh(String why){note="TAXI new trip: "+why;return NEW;}
    void save(long wall,int zone,String line){
        final String b=wall+"\n"+zone+"\n"+line;latest=b;
        io.execute(new Runnable(){public void run(){if(latest==b)try{PeakStore.write(file,PeakStore.crc(b)+"\n"+b);}catch(IOException e){/* full: the trip lives on in memory */}}});
    }
    void clear(){latest=null;io.execute(new Runnable(){public void run(){file.delete();}});}
    /** For the test's messages: what the file gave. */
    String why(){return "kept "+saved+", meter "+meter+", file "+file.length()+" B, "+note;}
    /** For the test: everything asked for so far is done. */
    void settle()throws Exception{io.submit(new Runnable(){public void run(){}}).get(5,TimeUnit.SECONDS);}
}
