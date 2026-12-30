package com.veloster.diagnostics;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.File;

/** Installed before either app's Activity, Service or receiver is created. */
public final class DiagnosticApplication extends Application {
    public void onCreate(){
        super.onCreate();
        try{
            try{ErrorLog.version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception e){/* "?" */}
            ErrorLog.pid=String.valueOf(android.os.Process.myPid());
            File dir=new File(getFilesDir(),"diagnostics");
            ErrorLog.install(dir);
            watch(dir);
        }
        catch(RuntimeException ignored){/* Application startup must not depend on logging. */}
    }
    /** 멈춤 (ANR) record: StallWatch on a thread of its own, below the main thread but not in the background group: there it woke
     *  seconds late, and Dalvik waits for such a thread at a collection with the whole app stopped. */
    private static void watch(final File dir){
        final Handler main=new Handler(Looper.getMainLooper());
        final StallWatch w=new StallWatch(new StallWatch.Host(){
            public void post(Runnable r){main.post(r);}
            public long up(){return SystemClock.uptimeMillis();}
            public long boot(){return SystemClock.elapsedRealtime();}
            public long wall(){return System.currentTimeMillis();}
            public void sleep(long ms){SystemClock.sleep(ms);}
            public StackTraceElement[] stack(){return Looper.getMainLooper().getThread().getStackTrace();}
            public java.util.List<String> log(){return ErrorLog.recentLog();}
            public void keep(long wall,String text){CarCrash.keep(dir,wall,text);}
            public void done(long ms){android.util.Log.w("VNDiag","STALL main "+ms+" ms, kept");}
        },new ProcLoad(new File("/proc"),android.os.Process.myPid()));
        Thread t=new Thread("vn-stall-watch"){public void run(){
            android.os.Process.setThreadPriority(5);
            while(true)try{w.round();}catch(Throwable e){SystemClock.sleep(StallWatch.ASK_MS);/* best effort */}}};
        t.setDaemon(true);t.start();
    }
}
