package com.veloster.carplayhub;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;

/**
 * 손상된 순정 배터리 통계 한 번만 정리. A batterystats.bin whose sNumSpeedSteps is bad (StatsHeader) is deleted once, at the one
 * moment nothing writes it again before the next boot reads it (framework.odex / services.odex, baksmali 2.5.2):
 * <ul><li>system_server reads the file in the ActivityManagerService constructor (readLocked, then writeAsyncLocked at once), before
 * any app runs, so the static is already bad when we could look; deleting it while it runs only lets the 30-min write
 * (updateCpuStatsNow, 0x1b7740 ms) or the shutdown write put the bad file back.</li>
 * <li>ShutdownThread: ordered ACTION_SHUTDOWN → IActivityManager.shutdown → BatteryStatsService.shutdown → shutdownLocked =
 * writeSyncLocked, then mShuttingDown=true, and writeLocked returns at once while it is set (a late async write finds no
 * pending parcel). So after that write's commit (JournaledFile: .tmp renamed to .bin) nothing writes the file until power-off.</li></ul>
 * So: 90 s after boot (BootRestore) the first bytes are read as root (amossu dd, ≤512 KB); a bad header logs "손상 발견" and enables
 * this receiver for ACTION_SHUTDOWN. At shutdown it returns at once (the stock write waits for the broadcast), watches the file's
 * size and time (stat, no root) for the stock write, up to WAIT_MS, reads the header again and deletes .bin and .tmp only if it is
 * still bad. The next boot then reads no file (static 0, PowerProfile's value goes in); the check logs that size and disables the
 * receiver. A file that came back bad (no shutdown write seen, a power cut) is caught again the next boot. No --reset/--write, no
 * reboot of ours, no status row: logcat tag VNStatsFix only.
 */
public final class StatsRepair extends BroadcastReceiver {
    static final String TAG="VNStatsFix",PREFS="stats_fix";
    static final String FILE="/data/system/batterystats.bin";
    static final long WAIT_MS=30*1000L;   // broadcast ≤10 s + activity pause ≤10 s before the stock write, in ShutdownThread

    /** BootRestore, 90 s after boot: one light read; arms the shutdown delete only for a bad header. */
    static void check(final Context context){
        String car=android.os.Build.PRODUCT;if(!"pd_kr".equals(car)&&!"ad_kr".equals(car))return;   // CarModel.roots (not in this APK): no root commands on the JS
        final Context app=context.getApplicationContext();
        Thread t=new Thread(new Runnable(){public void run(){
            try{
                File f=new File(FILE);long size=f.exists()?f.length():-1;
                SharedPreferences p=app.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
                boolean armed=p.getBoolean("armed",false),deleted=p.getBoolean("deleted",false);
                StatsHeader.Result r=size<0?null:StatsHeader.judge(head());
                if(r!=null&&r.state==StatsHeader.CORRUPT){
                    Log.i(TAG,"손상 발견: batterystats.bin "+size+" B, "+r+(deleted?" (지난번 지운 뒤 다시 생김)":"")+" → 시동 끌 때 순정 저장 뒤 지움");
                    p.edit().putBoolean("armed",true).putBoolean("deleted",false).commit();
                    enable(app,true);
                    return;
                }
                if(deleted)Log.i(TAG,"다음 부팅 크기: batterystats.bin "+size+" B"+(r==null?" (없음)":", "+r));
                else Log.i(TAG,"확인: batterystats.bin "+size+" B"+(r==null?"":", "+r));
                if(armed||deleted){p.edit().putBoolean("armed",false).putBoolean("deleted",false).commit();enable(app,false);}
            }catch(Throwable e){Log.w(TAG,"check failed",e);}
        }},"vn-stats-fix");
        t.setPriority(Thread.MIN_PRIORITY);t.start();
    }

    public void onReceive(Context context,Intent intent){
        if(intent==null||!Intent.ACTION_SHUTDOWN.equals(intent.getAction()))return;
        final Context app=context.getApplicationContext();
        final SharedPreferences p=app.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        if(!p.getBoolean("armed",false))return;
        final File f=new File(FILE);final long size0=f.length(),time0=f.lastModified();
        new Thread(new Runnable(){public void run(){   // not goAsync: the stock write only starts once this broadcast is done
            try{
                long start=SystemClock.elapsedRealtime(),waited;boolean seen=false;
                while((waited=SystemClock.elapsedRealtime()-start)<WAIT_MS){
                    if(!f.exists()||f.length()!=size0||f.lastModified()!=time0){seen=true;break;}
                    Thread.sleep(200);
                }
                if(seen)Thread.sleep(300);   // the rename is the commit; a breath for the directory entry
                long size=f.exists()?f.length():-1;
                StatsHeader.Result r=size<0?null:StatsHeader.judge(head());
                if(r==null||r.state!=StatsHeader.CORRUPT){Log.i(TAG,"지우지 않음: batterystats.bin "+size+" B"+(r==null?"":", "+r));return;}
                String out=root("rm -f "+FILE+" "+FILE+".tmp");
                boolean gone=!f.exists();
                Log.i(TAG,(gone?"삭제":"삭제 실패")+": batterystats.bin "+size+" B, "+r+", 순정 종료 저장 "+(seen?waited/100/10.0+" s 뒤":"못 봄("+WAIT_MS/1000+" s)")+(gone?"":" "+out.trim()));
                if(gone)p.edit().putBoolean("deleted",true).commit();
            }catch(Throwable e){Log.w(TAG,"shutdown delete failed",e);}
        }},"vn-stats-fix-off").start();
    }

    static void enable(Context app,boolean on){
        try{app.getPackageManager().setComponentEnabledSetting(new ComponentName(app,StatsRepair.class),
                on?PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,PackageManager.DONT_KILL_APP);}
        catch(RuntimeException e){Log.w(TAG,"receiver not "+(on?"enabled":"disabled"),e);}
    }

    /** The file's first READ_BYTES as root (it is system's, 0600), or null. */
    static byte[] head(){
        try{
            Process pr=new ProcessBuilder("/system/bin/amossu","-c","dd if="+FILE+" bs=4096 count="+StatsHeader.READ_BYTES/4096+" 2>/dev/null").start();
            try{pr.getOutputStream().close();
                InputStream in=pr.getInputStream();ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];
                for(int n;(n=in.read(buf))>0;)b.write(buf,0,n);
                return pr.waitFor()==0&&b.size()>0?b.toByteArray():null;}
            finally{pr.destroy();}
        }catch(Exception e){Log.w(TAG,"read failed",e);return null;}
    }
    private static String root(String cmd)throws Exception{
        Process pr=new ProcessBuilder("/system/bin/amossu","-c",cmd).redirectErrorStream(true).start();
        try{pr.getOutputStream().close();InputStream in=pr.getInputStream();ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[1024];
            for(int n;(n=in.read(buf))>0;)b.write(buf,0,n);pr.waitFor();return b.toString("UTF-8");}
        finally{pr.destroy();}
    }
}
