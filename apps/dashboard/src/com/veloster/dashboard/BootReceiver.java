package com.veloster.dashboard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** After boot: the floating window (if switched on) comes back without opening the dashboard first. */
public final class BootReceiver extends BroadcastReceiver {
    /** Brings the floating window back (if it is switched on) without opening the dashboard: after an update over adb while driving,
     *  `adb shell am broadcast -a com.veloster.dashboard.FLOAT_START`. Starts nothing that the setting has not already switched on. */
    static final String FLOAT_START="com.veloster.dashboard.FLOAT_START";
    /** 설정 → 진단 → 시동 때 USB 디버깅 켜기 (default off: debugging takes the port from the CarPlay dongle). */
    public static final String USB_AT_BOOT="usb_debug_at_boot";
    private static final String QUICKBOOT="android.intent.action.QUICKBOOT_POWERON",REPLACED="android.intent.action.MY_PACKAGE_REPLACED",
        WAY_BACK_ASK="com.veloster.dashboard.WAY_BACK_ASK",   // = 내 앱 QuickEntryPolicy.WAY_BACK_ASK
        ICON_QUERY="com.veloster.dashboard.ICON_QUERY",   // = 내 앱 QuickEntryPolicy.ICON_QUERY
        OPEN="com.veloster.dashboard.OPEN_AT_START";   // our own alarm (openLater)
    public void onReceive(Context context,Intent intent){com.veloster.vehicle.BtInstall.benchCar(context);
        if(intent!=null&&com.veloster.vehicle.UsbDebugControl.AT_BOOT_QUERY.equals(intent.getAction())){
            if(isOrderedBroadcast())setResultCode(context.getSharedPreferences("pit_vehicle_ui",0).getBoolean(USB_AT_BOOT,false)?1:0);
            return;}
        if(intent!=null&&RearKey.ACTION.equals(intent.getAction())){if(isOrderedBroadcast())setResultCode(rearKey(context,intent)?1:0);return;}
        if(intent!=null&&ICON_QUERY.equals(intent.getAction())){   // 앱 아이콘: 내 앱 takes the picture out of this app by the id answered
            if(isOrderedBroadcast()){String pick="",car=com.veloster.vehicle.CarModel.bench;try{pick=context.getSharedPreferences("pit_vehicle_ui",0).getString(com.veloster.vehicle.CarModel.ICON_KEY,"");}catch(ClassCastException e){/* 자동 */}
                setResultCode(context.getResources().getIdentifier(com.veloster.vehicle.CarModel.iconFile(com.veloster.vehicle.CarModel.icon(pick,car!=null?car:android.os.Build.PRODUCT)),"drawable",context.getPackageName()));}
            return;}
        if(intent!=null&&FLOAT_START.equals(intent.getAction())&&intent.getBooleanExtra("reset_cells",false)){   // --ez reset_cells true: every cell back to 자동
            android.content.SharedPreferences.Editor e=context.getSharedPreferences("pit_vehicle_ui",0).edit();
            for(int k=0;k<com.veloster.vehicle.FloatPanel.MAX_CELLS;k++)e.putInt("float_cell_"+k,-1);e.commit();}
        final String a=intent==null?null:intent.getAction();
        if(WAY_BACK_ASK.equals(a)){reportWayBack(context);return;}   // 돌아갈 길: 내 앱 or the installer asks
        if(OPEN.equals(a)){openNow(context.getApplicationContext());return;}
        final boolean boot=Intent.ACTION_BOOT_COMPLETED.equals(a)||QUICKBOOT.equals(a),floatOn=Intent.ACTION_BOOT_COMPLETED.equals(a)||FLOAT_START.equals(a)||REPLACED.equals(a);   // an update kills the window and nothing else brought it back (QUICKBOOT keeps the process)
        final boolean cold=Intent.ACTION_BOOT_COMPLETED.equals(a);
        if(boot||floatOn){   // returns at once: the boot broadcast goes to one receiver at a time, and the stock SYSTEM_READY, navi start,
            final Context app=context.getApplicationContext();   // Bluetooth (BTCM_INIT_COMPLETED, CarPlay's too) wait behind it (BOOT_TIME.md)
            new android.os.Handler().post(new Runnable(){public void run(){   // after this slot is handed back; VehicleDash's class set-up was 3.1 s of it
                // SYSTEM_READY, Bluetooth and navi start right behind this queue: our set-up yields the CPU to them (the emulator: in step with stock receivers it doubled their time)
                if(BootQuiet.holdMs(android.os.SystemClock.elapsedRealtime())>0)android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                watchStarts(app);com.veloster.vehicle.ObdLive.watch(app);   // from now on ACC on is heard, well before OBD starts (its first 12 s: no request)
                if(floatOn)FloatService.startIfOn(app);   // FloatService puts the priority back when the rush is over
                if(REPLACED.equals(a))reportWayBack(app);   // 돌아갈 길 after an update
                if(boot)wakeHub(app);
                if(boot)openLater(app,true);   // 시동 때 계기판 열기
                // 내비 패치: a cold boot's package scan drops it (same versionCode as the factory copy); one delayed reinstall.
                // Not on QUICKBOOT: that start does not scan, the patch is still there.
                if(cold)com.veloster.navipatch.NaviPatchService.scheduleRestore(app);}});}
        if((Intent.ACTION_BOOT_COMPLETED.equals(a)||QUICKBOOT.equals(a))&&context.getSharedPreferences("pit_vehicle_ui",0).getBoolean(USB_AT_BOOT,false)){
            final Context app=context.getApplicationContext();final PendingResult done=goAsync();   // the Factory Test lines take ~2.4 s
            new Thread(new Runnable(){public void run(){
                try{com.veloster.vehicle.UsbDebugControl.request(app,true);}   // already on: the same lines again change nothing
                catch(Exception e){android.util.Log.w("VehicleDash","USB debugging at start-up failed: "+e);}
                catch(LinkageError e){android.util.Log.w("VehicleDash","USB debugging at start-up failed: "+e);}
                finally{done.finish();}}},"usb-at-boot").start();}
    }
    /** ☆ · MODE → 후방 카메라: 내 앱's press ("at", elapsedRealtime), or "enable": the owner picked it for a button there, so 후방 보기 goes on.
     *  Only from 내 앱 signed as we are. This receiver is open to every app, so 내 앱 sends a PendingIntent of its own along ("from"): the
     *  system, not the sender, says who made it. No signature permission: one is given only to an app installed after the app that names it. */
    private static boolean rearKey(Context c,Intent i){
        if(!com.veloster.vehicle.SettingsLayout.REAR_VIEW)return false;
        try{android.os.Parcelable from=i.getParcelableExtra("from");
            if(!(from instanceof android.app.PendingIntent)||!FloatService.HUB.equals(((android.app.PendingIntent)from).getTargetPackage())
                ||c.getPackageManager().checkSignatures(FloatService.HUB,c.getPackageName())!=android.content.pm.PackageManager.SIGNATURE_MATCH){
                android.util.Log.w("VehicleDash","REAR key: not from 내 앱");return false;}
            if(i.getBooleanExtra("enable",false)){
                if(!c.getSharedPreferences("pit_vehicle_ui",0).edit().putBoolean("rear_view",true).commit())return false;
                return com.veloster.vehicle.HeaderTabs.rearOn=true;}
            return DashboardActivity.rearKey(c.getApplicationContext(),i.getLongExtra("at",0));}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","REAR key",e);return false;}
    }
    /** 돌아갈 길 (owner 12-08): tells 내 앱 whether the floating window is on; 내 앱 decides (QuickEntryPolicy.wayBackNeeded) and switches
     *  its edge button on when nothing else leads back. Sent on this app's update, when asked (WAY_BACK_ASK: 내 앱 after its own update,
     *  the PC installer after an install), and before the restart that follows a settings restore / import (VehicleDash.restartApp).
     *  Reads the preference itself: VehicleDash's class set-up is seconds, too much for a receiver. */
    public static void reportWayBack(Context c){
        try{c.sendBroadcast(new Intent("com.veloster.carplayhub.WAY_BACK").setPackage(FloatService.HUB)
            .putExtra("float_on",floatOn(c.getSharedPreferences("pit_vehicle_ui",0))).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES));}   // 내 앱 never opened yet is "stopped"
        catch(RuntimeException e){android.util.Log.w("VehicleDash","way back not sent: "+e);}
    }
    /** The floating window switch as VehicleDash.loadFloat reads it (the first test build's float_style 1-4 = on, a damaged value = off). */
    static boolean floatOn(android.content.SharedPreferences p){
        try{int s=p.getInt("float_shape",-1);if(s<0){int old=p.getInt("float_style",0);return old>=1&&old<=4;}return s>com.veloster.vehicle.FloatPanel.OFF&&s<=com.veloster.vehicle.FloatPanel.LAST_SHAPE;}
        catch(ClassCastException e){return false;}
    }
    // ---- 시동 때 계기판 열기 (OpenAtStart): one alarm a start, nothing stays running for it ----
    static boolean openAtStart(Context c){
        try{return c.getSharedPreferences("pit_vehicle_ui",0).getBoolean(OpenAtStart.KEY,false);}catch(ClassCastException e){return false;}}
    /** The ignition on again while the head unit stayed up is a start too, heard by ObdLive's own receiver as long as this process lives. */
    static void watchStarts(final Context app){
        if(com.veloster.vehicle.ObdLive.started==null)com.veloster.vehicle.ObdLive.started=new Runnable(){public void run(){openLater(app,false);}};}
    /** FOREGROUND: the other queue; in the usual one it stood behind the boot broadcast's remaining receivers (the 4.2 emulator: over 77 s). */
    private static android.app.PendingIntent openIntent(Context c,int flags){return android.app.PendingIntent.getBroadcast(c,0,new Intent(OPEN).setClass(c,BootReceiver.class).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),flags);}
    /** Sets the alarm (a second start before it is due moves it), unless the dashboard was opened in this boot already, or is on screen at an ignition on. */
    private static void openLater(Context c,boolean boot){
        if(!openAtStart(c)||(boot?DashboardActivity.opened:DashboardActivity.resumed))return;
        try{long now=android.os.SystemClock.elapsedRealtime(),in=OpenAtStart.delayMs(now);
            ((android.app.AlarmManager)c.getSystemService(Context.ALARM_SERVICE)).set(android.app.AlarmManager.ELAPSED_REALTIME,now+in,openIntent(c,0));
            android.util.Log.i("VehicleDash","OPEN at start: in "+in/1000+" s ("+(boot?"boot":"acc on")+")");}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","OPEN at start: not set",e);}
    }
    /** The dashboard is on screen: this start is done, closing it does not bring it back. */
    static void openDone(Context c){
        if(!openAtStart(c))return;
        android.app.PendingIntent p=openIntent(c,android.app.PendingIntent.FLAG_NO_CREATE);if(p==null)return;
        ((android.app.AlarmManager)c.getSystemService(Context.ALARM_SERVICE)).cancel(p);p.cancel();}
    private static void openNow(Context c){
        if(!openAtStart(c))return;
        watchStarts(c);com.veloster.vehicle.ObdLive.watch(c);   // the ignition's status now, also in a process made for this alarm
        String front=null,home=null;
        try{java.util.List<android.app.ActivityManager.RunningTaskInfo> t=((android.app.ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE)).getRunningTasks(1);
            if(t!=null&&!t.isEmpty())front=t.get(0).topActivity.getPackageName();
            android.content.pm.ResolveInfo h=c.getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            if(h!=null)home=h.activityInfo.packageName;}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","OPEN at start: front not read",e);}
        String no=OpenAtStart.stop(true,DashboardActivity.resumed,com.veloster.vehicle.ObdLive.accNow(),stock(c,"isRearViewOn"),stock(c,"isCallingStatus"),front,home);
        android.util.Log.i("VehicleDash",String.format(java.util.Locale.US,"OPEN at start: %s, %.1f s after boot",no==null?"opened":"left alone, "+no,android.os.SystemClock.elapsedRealtime()/1000f));
        if(no!=null)return;
        try{c.startActivity(new Intent(Intent.ACTION_MAIN).setClass(c,DashboardActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP));}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","OPEN at start: not opened",e);}
    }
    /** A yes / no of the stock ModeManager (read only, no permission asked): the rear camera is a window and a call can go on behind
     *  the home, so neither shows in the task list. Not to be read (another unit): no. */
    private static boolean stock(Context c,String question){
        try{Class<?> t=Class.forName("com.hkmc.mode.ModeManager");return Boolean.TRUE.equals(t.getMethod(question).invoke(t.getConstructor(Context.class).newInstance(c)));}
        catch(Exception e){android.util.Log.i("VehicleDash","OPEN at start: "+question+" not read");return false;}
        catch(LinkageError e){return false;}
    }
    /** 내 앱's boot work (edge button, ☆ / MODE keys, battery stats alarm), whether the floating window is on or off: 내 앱 has no
     *  boot receiver of its own, so its process is no longer made inside the boot queue, and it is started when the boot rush is
     *  over (BootQuiet; it came at 73-94 s before), by an alarm so that it comes even if this process is gone by then. */
    static void wakeHub(Context c){
        try{android.app.PendingIntent pi=android.app.PendingIntent.getService(c,0,new Intent().setClassName(FloatService.HUB,FloatService.HUB+".BootRestore"),0);
            long now=android.os.SystemClock.elapsedRealtime();
            ((android.app.AlarmManager)c.getSystemService(Context.ALARM_SERVICE)).set(android.app.AlarmManager.ELAPSED_REALTIME,now+BootQuiet.holdMs(now),pi);}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","내 앱 not woken after boot",e);}   // 내 앱 not installed, or older: nothing happens when it fires
    }
}
