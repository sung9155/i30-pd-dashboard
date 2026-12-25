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
    private static volatile long answered;private static volatile boolean pending;
    /** 멈춤 (ANR) record: a low thread asks the main thread every 2 s (one reused Runnable, nothing made); unanswered for
     *  CarCrash.STALL_MS it keeps one record with the main thread's stack (where it is stuck), once a stall. Uptime: a sleeping
     *  head unit (ACC off) is not a stall. */
    private static void watch(final File dir){
        final Handler main=new Handler(Looper.getMainLooper());
        final Runnable pong=new Runnable(){public void run(){answered=SystemClock.uptimeMillis();pending=false;}};
        answered=SystemClock.uptimeMillis();
        Thread t=new Thread("vn-stall-watch"){public void run(){
            boolean told=false;
            while(true){
                if(!pending){pending=true;main.post(pong);}
                SystemClock.sleep(2000);
                long late=SystemClock.uptimeMillis()-answered;
                if(late<CarCrash.STALL_MS){told=false;continue;}
                if(told)continue;told=true;
                try{Thread m=Looper.getMainLooper().getThread();long now=System.currentTimeMillis();
                    CarCrash.keep(dir,now,CarCrash.text(now,CarCrash.STALL+" "+late/1000+"s",ErrorLog.app(),m.getName(),null,m.getStackTrace(),ErrorLog.recentLog(),ErrorLog.link));
                    android.util.Log.w("VNDiag","STALL main "+late+" ms, kept");}
                catch(Throwable e){/* best effort */}
            }}};
        t.setDaemon(true);t.setPriority(Thread.MIN_PRIORITY);t.start();
    }
}
