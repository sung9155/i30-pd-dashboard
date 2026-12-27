package com.i30pd.seconddisplay;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/** 차 켜지면 자동 실행 (설정, off by default; i30pd_port/logs/2026-12-10/phone_autostart_probe.md): the head unit's
 *  CarBtOut tries this phone every 5 .. 30 s until the display listens, each try an ACL link to the car's address (prefs
 *  car_bt), sent to a manifest receiver on every Android (the implicit broadcast exceptions; 12+ with 근처 기기). AutoStart
 *  decides, once a drive, whether the display is behind or gone; Android 9 and older start the display at once, 10+ refuse an activity from the background (unless the car is a
 *  companion device) so a full-screen notification goes too: screen off or locked, it opens the display; screen on, a
 *  heads-up to tap. The display then waits for the car's next try (MainActivity, BtTransport) as when opened by hand.
 *  Android 7 and older also on the charger (ACTION_POWER_CONNECTED, as before: 8+ never sends it to a manifest receiver).
 *  FAKE: test builds only (debuggable), the car's link without a car (the emulators: scripts/phone_emu_check.sh). */
public final class StartReceiver extends BroadcastReceiver {
    static final String FAKE="com.i30pd.seconddisplay.FAKE_CAR",ACT_AUTO="com.i30pd.seconddisplay.AUTO",CHANNEL="car";
    static final int NOTE=2;
    @Override public void onReceive(Context c,Intent i){
        String a=i.getAction();SharedPreferences p=c.getSharedPreferences("sd",0);
        if(FAKE.equals(a)&&(c.getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)==0){android.util.Log.i(MainActivity.TAG,"AUTOSTART fake ignored (release build)");return;}
        if(a==null||!p.getBoolean("autostart",false))return;
        AutoStart.State s=state(p);long now=System.currentTimeMillis();boolean shown=MainActivity.shown();
        if(Intent.ACTION_POWER_CONNECTED.equals(a)){if(AutoStart.power(s,now,shown))start(c);return;}
        boolean up;
        if(FAKE.equals(a)){up=i.getBooleanExtra("up",true);if(i.getBooleanExtra("drive",false))s=new AutoStart.State(0,0,0,false);}   // --ez drive true: a new drive without the 10 min
        else{up=BluetoothDevice.ACTION_ACL_CONNECTED.equals(a);if(!up&&!BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(a))return;
            BluetoothDevice d=i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);String car=p.getString("car_bt",null);
            if(d==null||car==null||!car.equalsIgnoreCase(d.getAddress()))return;}
        boolean go=AutoStart.car(s,now,up,shown);save(p,s);
        android.util.Log.i(MainActivity.TAG,"AUTOSTART "+(up?"car":"car gone")+(FAKE.equals(a)?" fake":"")+" open="+go+" shown="+shown+" api="+android.os.Build.VERSION.SDK_INT+" fsi="+fsi(c));
        if(!go)return;
        if(android.os.Build.VERSION.SDK_INT>=29)note(c);
        start(c);
    }
    private static Intent display(Context c){return new Intent(c,MainActivity.class).setAction(ACT_AUTO).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);}
    /** Android 9 and older (and 10+ with the car a companion device): the display comes up; else nothing, the note does it. */
    private static void start(Context c){try{c.startActivity(display(c));}catch(RuntimeException e){android.util.Log.w(MainActivity.TAG,"autostart: "+e);}}
    /** "i30 켜짐" with a full-screen intent (channel 차 연결, high): the display over the lock screen, or a heads-up to tap.
     *  The display cancels it when it shows (MainActivity.onResume); gone by itself after 10 min. */
    private static void note(Context c){
        try{android.app.NotificationManager nm=(android.app.NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new android.app.NotificationChannel(CHANNEL,com.veloster.vehicle.PhoneText.tr("차 연결"),android.app.NotificationManager.IMPORTANCE_HIGH));
            android.app.PendingIntent pi=android.app.PendingIntent.getActivity(c,NOTE,display(c),android.app.PendingIntent.FLAG_UPDATE_CURRENT|android.app.PendingIntent.FLAG_IMMUTABLE);
            nm.cancel(NOTE);   // a fresh one, not an update of a left one: its full-screen intent fires again
            nm.notify(NOTE,new android.app.Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle(com.veloster.vehicle.PhoneText.tr("i30 켜짐")).setContentText(com.veloster.vehicle.PhoneText.tr("눌러서 보조화면 열기"))
                .setContentIntent(pi).setFullScreenIntent(pi,true).setAutoCancel(true).setTimeoutAfter(AutoStart.GAP_MS).build());}
        catch(RuntimeException e){android.util.Log.w(MainActivity.TAG,"autostart note: "+e);}
    }
    static void cancel(Context c){try{((android.app.NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(NOTE);}catch(RuntimeException e){/* none */}}
    /** Android 14+: whether a full-screen intent opens (USE_FULL_SCREEN_INTENT may be taken back); older: yes. */
    static boolean fsi(Context c){
        if(android.os.Build.VERSION.SDK_INT<34)return true;
        try{return ((android.app.NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).canUseFullScreenIntent();}catch(RuntimeException e){return false;}
    }
    static AutoStart.State state(SharedPreferences p){return new AutoStart.State(p.getLong("as_seen",0),p.getLong("as_start",0),p.getLong("as_closed",0),p.getBoolean("as_linked",false));}
    static void save(SharedPreferences p,AutoStart.State s){p.edit().putLong("as_seen",s.seen).putLong("as_start",s.start).putLong("as_closed",s.done).putBoolean("as_linked",s.linked).apply();}
}
