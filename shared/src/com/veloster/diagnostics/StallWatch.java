// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.diagnostics;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 멈춤 (ANR) record: asks the main thread every ASK_MS and measures from the moment it asked to the moment it answered. A watch
 *  that woke late itself (a starved head unit) is no stall: how late it was goes into the record beside the real time.
 *  While the main thread hangs only its stack (twice, 1 s apart) and small /proc files are read; logcat, which took 4 to 55 s
 *  on a busy head unit, waits until it answered. The record is on the disk before that: an app killed while it hangs keeps it.
 *  Plain Java (tests/StallWatchTest.java); DiagnosticApplication gives it the Android side. */
public final class StallWatch {
    public static final long ASK_MS=2000,AGAIN_MS=1000,LOG_MS=1000;
    public interface Host {
        /** Runs r on the main thread, behind what already waits there. */
        void post(Runnable r);
        /** Uptime (a sleeping head unit is not a stall), time since boot, wall clock: ms. */
        long up();long boot();long wall();
        void sleep(long ms);
        StackTraceElement[] stack();
        /** This process's log lines, oldest first. */
        List<String> log();
        void keep(long wall,String text);
        /** The record is complete; ms: how long the main thread took to answer. */
        void done(long ms);
    }
    private final Host host;private final ProcLoad load;
    private volatile boolean answered;private volatile long answeredAt;
    private final Runnable pong=new Runnable(){public void run(){answeredAt=host.up();answered=true;}};
    private long late;
    public StallWatch(Host host,ProcLoad load){this.host=host;this.load=load;}

    private void nap(long ms){long t=host.up();host.sleep(ms);late=Math.max(late,host.up()-t-ms);}
    /** One question, to its answer; a record when that took CarCrash.STALL_MS. */
    public void round(){
        answered=false;late=0;load.ask();host.post(pong);
        long asked=host.up();   // after the post: a watch held up in between makes it shorter, never longer
        nap(ASK_MS);
        for(long w;!answered&&(w=host.up()-asked)<CarCrash.STALL_MS;)nap(Math.min(ASK_MS,CarCrash.STALL_MS-w));
        if(answered&&answeredAt-asked<CarCrash.STALL_MS)return;
        long wall=host.wall(),boot=host.boot();StackTraceElement[] a=null,b=null;
        if(!answered){
            a=host.stack();load.first(host.up());nap(AGAIN_MS);
            if(!answered)b=host.stack();
            load.second(host.up());
            if(!answered)host.keep(wall,text(wall,host.up()-asked,false,boot,a,b,null));
            while(!answered)nap(ASK_MS);
        }
        long took=answeredAt-asked;load.end();String to=stamp(host.wall());
        nap(LOG_MS);   // the main thread catches up first
        host.keep(wall,text(wall,took,true,boot,a,b,before(host.log(),to)));
        host.done(took);
    }
    private String text(long wall,long ms,boolean over,long boot,StackTraceElement[] a,StackTraceElement[] b,List<String> log){
        List<String> why=new ArrayList<String>();
        why.add(String.format(Locale.US,"main no answer %.1f s%s, watch late %.1f s, up %d s%s",ms/1000f,over?"":" so far",late/1000f,boot/1000,a==null?", over before the watch woke":""));
        load.lines(why);
        return CarCrash.stall(wall,ms,ErrorLog.app(),why,a,b,log,ErrorLog.link);
    }
    private static String stamp(long wall){return new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS",Locale.US).format(new java.util.Date(wall));}
    /** The threadtime lines up to the answer. */
    static List<String> before(List<String> log,String to){
        List<String> o=new ArrayList<String>();
        if(log!=null)for(String l:log)if(l.length()<18||l.substring(0,18).compareTo(to)<=0)o.add(l);
        return o;
    }
}
