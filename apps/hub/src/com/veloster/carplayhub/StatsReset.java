package com.veloster.carplayhub;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;

/**
 * 배터리 통계 자동 정리 (always on; My Apps shows the last run read-only, an old "on" pref from the 1.21–1.25 switch is ignored). The head unit never resets the stock battery statistics (it is always
 * "on battery"), so /data/system/batterystats.bin grows to 1.2 MB and system_server runs out of memory writing it when the
 * ignition goes off: all 14 system_server crashes in the car's dropbox are that (BatteryStatsImpl.commitPendingDataToDisk).
 * Once a boot, 10 minutes in, only when the file is over 256 KB (StatsResetPolicy: the reset itself makes system_server
 * free ~44 MB and take it back in ~40 stop-the-world GCs) and only while the car stands still (GPS speed ~0 for 30 s; moving or
 * unknown: ask again every 5 min, 6 times, then the next boot): the service's own dump call with --reset (needs android.permission.DUMP,
 * granted to the platform-signed build). It must be --reset --write: --reset alone left the 1.05 MB file as it was (12-02
 * stopped, 12-03 1,050,608 B), only --write shrinks it (11-30, 12-01 stopped: 1.7-1.9 KB), but one --write while driving
 * (12-02) wrote 14.7 MB: hence the standstill check. The file size is read right after the write and CHECK_MS later; a file that
 * grew (StatsResetPolicy.grew) is shown in the row, and two such runs in a row make the feature rest for 3 boots.
 */
public final class StatsReset extends BroadcastReceiver {
    private static final String TAG="VNStatsReset",PREFS="stats_reset",ACTION="com.veloster.carplayhub.STATS_RESET",CHECK="com.veloster.carplayhub.STATS_CHECK";
    private static final File FILE=new File("/data/system/batterystats.bin");
    private static volatile boolean shuttingDown;
    private static boolean listening;
    private static int tries;   // ponytail: lives with the process; a restarted process may ask a few more times, still only this boot

    static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    static String status(Context c){
        SharedPreferences p=prefs(c);long at=p.getLong("at",0);
        String when=at==0?null:new java.text.SimpleDateFormat("MM-dd HH:mm",java.util.Locale.US).format(new java.util.Date(at));
        return StatsResetPolicy.status(when,p.getString("why",""),p.getLong("before",-1),p.getLong("after",-1),p.getBoolean("grew",false));
    }

    /** From the boot receiver: one alarm, AT_MS after boot. */
    static void schedule(Context context){
        Context app=context.getApplicationContext();
        if(!StatsResetPolicy.ENABLED){cancel(app);return;}
        synchronized(StatsReset.class){   // ponytail: only while this process lives; a restarted process relies on sys.shutdown.requested
            if(!listening)try{
                app.registerReceiver(new BroadcastReceiver(){public void onReceive(Context c,Intent i){shuttingDown=true;}},new IntentFilter(Intent.ACTION_SHUTDOWN));
                listening=true;
            }catch(RuntimeException e){Log.w(TAG,"shutdown signal unavailable",e);}
        }
        alarm(app,ACTION,StatsResetPolicy.delay(SystemClock.elapsedRealtime()));
    }

    private static void alarm(Context app,String action,long inMs){
        try{
            AlarmManager alarms=(AlarmManager)app.getSystemService(Context.ALARM_SERVICE);
            PendingIntent run=PendingIntent.getBroadcast(app,0,new Intent(app,StatsReset.class).setAction(action),PendingIntent.FLAG_UPDATE_CURRENT);
            alarms.set(AlarmManager.ELAPSED_REALTIME,SystemClock.elapsedRealtime()+inMs,run);
        }catch(RuntimeException e){Log.w(TAG,"not scheduled",e);}
    }

    /** Off: drop an alarm an older build set before this update (alarms outlive an app update). */
    static void cancel(Context context){
        Context app=context.getApplicationContext();
        try{for(String a:new String[]{ACTION,CHECK})((AlarmManager)app.getSystemService(Context.ALARM_SERVICE)).cancel(PendingIntent.getBroadcast(app,0,new Intent(app,StatsReset.class).setAction(a),PendingIntent.FLAG_UPDATE_CURRENT));}
        catch(RuntimeException e){Log.w(TAG,"not cancelled",e);}
    }

    public void onReceive(Context context,Intent intent){
        if(!StatsResetPolicy.ENABLED)return;   // off (StatsResetPolicy.ENABLED): never --reset --write, nor the check
        final String action=intent==null?null:intent.getAction();
        if(!ACTION.equals(action)&&!CHECK.equals(action))return;
        final Context app=context.getApplicationContext();final PendingResult pending=goAsync();
        new Thread(new Runnable(){public void run(){
            try{if(ACTION.equals(action))reset(app);else check(app);}catch(Throwable e){Log.w(TAG,"failed",e);}finally{pending.finish();}
        }},"vn-stats-reset").start();
    }

    private static synchronized void reset(Context c){   // one at a time: two resets would mean two GC bursts
        SharedPreferences p=prefs(c);String boot=bootId();
        boolean shutting=shuttingDown||property("sys.shutdown.requested").length()>0;
        if(!StatsResetPolicy.due(boot,p.getString("boot",""),shutting)){Log.i(TAG,"skipped (done this boot or shutting down)");return;}
        long before=size();String why;
        int rest=p.getInt("rest",0);
        if(rest>0){   // two grown files in a row: sit out a few boots
            p.edit().putInt("rest",rest-1).putString("boot",boot).putLong("at",System.currentTimeMillis()).putString("why",StatsResetPolicy.REST).putLong("before",before).putLong("after",-1).putBoolean("grew",false).commit();
            Log.i(TAG,"resting, "+(rest-1)+" boots left, batterystats.bin "+before+" B");return;
        }
        if(!StatsResetPolicy.big(before))why=StatsResetPolicy.SMALL;   // the reset itself costs system_server ~40 GC pauses
        else{
            int m=motion(c);
            if(m!=StatsResetPolicy.STILL){   // moving, or no speed: not now
                if(++tries<StatsResetPolicy.MAX_TRIES){Log.i(TAG,(m==StatsResetPolicy.MOVE?"moving":"speed unknown")+", asking again in 5 min ("+tries+"), batterystats.bin "+before+" B");alarm(c,ACTION,StatsResetPolicy.RETRY_MS);return;}
                why=m==StatsResetPolicy.MOVE?StatsResetPolicy.MOVING:StatsResetPolicy.NO_SPEED;   // gave up: next boot
            }
            else try{why=StatsResetPolicy.outcome(dump(c));}catch(Throwable e){Log.w(TAG,"dump failed",e);why="응답 없음";}
        }
        long now=why.length()==0?size():-1;   // right after the write
        p.edit().putString("boot",boot).putLong("at",System.currentTimeMillis()).putString("why",why).putLong("before",before).putLong("after",now).putBoolean("grew",StatsResetPolicy.grew(before,now)).commit();
        Log.i(TAG,(why.length()==0?"reset":StatsResetPolicy.SMALL.equals(why)?"small, left alone":"not reset: "+why)+", batterystats.bin "+before+" -> "+now+" B");
        if(why.length()==0)alarm(c,CHECK,StatsResetPolicy.CHECK_MS);   // the size again a minute later
    }

    /** CHECK_MS after a reset: log the size; a file that grew (now or then) is noted and counted: 2 in a row = rest 3 boots. Not asked again this boot ("boot" is already set). */
    private static synchronized void check(Context c){
        SharedPreferences p=prefs(c);long before=p.getLong("before",-1),after=size();
        boolean grew=p.getBoolean("grew",false)||StatsResetPolicy.grew(before,after);
        int streak=StatsResetPolicy.streak(p.getInt("streak",0),grew),rest=StatsResetPolicy.rest(streak);
        p.edit().putLong("after",after).putBoolean("grew",grew).putInt("streak",rest>0?0:streak).putInt("rest",rest).commit();
        Log.i(TAG,"batterystats.bin "+before+" -> "+after+" B 1 min after the reset"+(grew?" (GREW, "+(rest>0?"resting "+rest+" boots":"next boot again")+")":""));
    }

    /** GPS speed over STILL_MS: STILL, MOVE or UNKNOWN (no fix, no permission, GPS off). Blocks ~35 s on the receiver's worker thread. */
    private static int motion(Context c){
        final long[] at=new long[64];final float[] mps=new float[64];final int[] n={0};
        LocationListener l=new LocationListener(){
            public void onLocationChanged(Location x){
                if(!x.hasSpeed())return;
                synchronized(n){if(n[0]<at.length){at[n[0]]=SystemClock.elapsedRealtime();mps[n[0]++]=x.getSpeed();}}
            }
            public void onStatusChanged(String p,int s,Bundle e){}
            public void onProviderEnabled(String p){}
            public void onProviderDisabled(String p){}
        };
        LocationManager lm=(LocationManager)c.getSystemService(Context.LOCATION_SERVICE);
        try{
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,0,l,Looper.getMainLooper());
            Thread.sleep(StatsResetPolicy.STILL_MS+5000);
        }catch(Exception e){Log.w(TAG,"no GPS speed",e);}
        finally{try{lm.removeUpdates(l);}catch(RuntimeException ignored){}}
        synchronized(n){return StatsResetPolicy.motion(at,mps,n[0]);}
    }

    /** batteryinfo (Android 4.2's name, the car's) or batterystats (4.4+): dump with --reset --write; its reply, or null. */
    private static String dump(Context c)throws Exception{
        java.lang.reflect.Method get=Class.forName("android.os.ServiceManager").getMethod("getService",String.class);
        IBinder service=(IBinder)get.invoke(null,"batteryinfo");
        if(service==null)service=(IBinder)get.invoke(null,"batterystats");
        if(service==null)return null;
        File out=new File(c.getCacheDir(),"stats_reset.txt");
        FileOutputStream o=new FileOutputStream(out);
        try{service.dump(o.getFD(),new String[]{"--reset","--write"});}finally{o.close();}
        byte[] reply=new byte[(int)Math.min(out.length(),4096)];
        FileInputStream in=new FileInputStream(out);
        try{int n=in.read(reply);return n<=0?"":new String(reply,0,n,"UTF-8");}finally{in.close();out.delete();}
    }

    private static long size(){return FILE.exists()?FILE.length():-1;}   // /data/system is searchable: the size, not the contents
    private static String bootId(){
        try{BufferedReader r=new BufferedReader(new FileReader("/proc/sys/kernel/random/boot_id"));try{String s=r.readLine();return s==null?"":s.trim();}finally{r.close();}}
        catch(Exception e){return "";}
    }
    private static String property(String key){
        try{Object v=Class.forName("android.os.SystemProperties").getMethod("get",String.class).invoke(null,key);return v==null?"":v.toString();}
        catch(Exception e){return "";}
    }
}
