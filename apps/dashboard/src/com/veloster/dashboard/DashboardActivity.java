package com.veloster.dashboard;

import android.app.Activity;
import android.os.Bundle;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import com.veloster.vehicle.VehicleDash;
import com.veloster.i18n.LanguageSettings;

/** Own package, own task and own data subscriptions. Never starts the OEM NMode app. */
public final class DashboardActivity extends Activity {
    /** 설정 → 내비: the navigation's OSDs on the dashboard while it is on screen (patched navigation), the next-turn card. */
    private NaviOsd naviOsd;private NaviHud naviHud;
    protected void onCreate(Bundle saved){
        super.onCreate(saved);com.veloster.vehicle.BtInstall.benchCar(this);
        // Opened from the icon, then by name without SINGLE_TOP (the installers, the stock menu): Android 4.2 takes that
        // for another activity and makes a second one on top. The one under it is the dashboard: this one leaves before it shows.
        if(live!=null&&!live.isFinishing()&&live.getTaskId()==getTaskId()){android.util.Log.i("VehicleDash","dashboard already open: back to it");finish();return;}
        live=this;
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DEFAULT);   // BootReceiver lowered the main thread for the boot rush: the set-up below must not run at that
        VehicleDash.startWarm(this);   // 시작 (speed_start): the settings files load and the word table fills beside the steps below
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);
        setContentView(new FrameLayout(this));
        fresh=saved==null;
        // 마지막 화면 (LastShot): the page as it was left, without values, read beside the car data's start (onResume)
        if(getIntent().getIntExtra("screen",-1)<0){final Activity me=this;shot=new java.util.concurrent.FutureTask<VehicleDash.Shot>(new java.util.concurrent.Callable<VehicleDash.Shot>(){
            public VehicleDash.Shot call(){return VehicleDash.shotLoad(me);}});new Thread(shot,"last-shot").start();}
    }
    private java.util.concurrent.FutureTask<VehicleDash.Shot> shot;
    /** First resume: the kept picture as the window's background and the dashboard built after that frame, or (none) built now. */
    private void firstFrame(){
        android.graphics.Bitmap b=null;
        if(shot!=null)try{b=VehicleDash.shotPick(shot.get(400,java.util.concurrent.TimeUnit.MILLISECONDS));}   // the car's own reads took 223 and 380 ms (12-26); the dashboard's build is about a second
            catch(Exception e){android.util.Log.i("VehicleDash","SHOT late: "+e);shot.cancel(false);}
        shot=null;
        if(b==null){build();return;}
        getWindow().setBackgroundDrawable(new android.graphics.drawable.BitmapDrawable(getResources(),b));
        final android.view.View root=getWindow().getDecorView();
        final android.view.ViewTreeObserver.OnDrawListener drawn=new android.view.ViewTreeObserver.OnDrawListener(){boolean once;public void onDraw(){   // the first drawn frame (a pre-draw can be cancelled: a new surface)
            if(once)return;once=true;final android.view.ViewTreeObserver.OnDrawListener me=this;
            root.post(new Runnable(){public void run(){root.getViewTreeObserver().removeOnDrawListener(me);if(!isFinishing())build();}});}};   // posted in the frame: runs after it is out
        // Issue #14: the first onResume comes before the window is attached, and Android 4.2 (the head unit) drops an OnDrawListener
        // added to a view not attached yet (ViewTreeObserver.merge carries it only from 8.0): the picture stayed, the dashboard was
        // never built. So the listener goes on at the attach, and the dashboard is built anyway if no frame came in 1.5 s.
        if(root.getWindowToken()!=null)root.getViewTreeObserver().addOnDrawListener(drawn);
        else root.addOnAttachStateChangeListener(new android.view.View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(android.view.View v){v.removeOnAttachStateChangeListener(this);v.getViewTreeObserver().addOnDrawListener(drawn);}
            public void onViewDetachedFromWindow(android.view.View v){}});
        new android.os.Handler().postDelayed(new Runnable(){public void run(){
            if(!built&&!isFinishing()){android.util.Log.w("VehicleDash","SHOT no frame in 1.5 s: built anyway");build();}}},1500);
    }
    private boolean built,fresh,asked;
    /** The dashboard's views: at once, or after the kept picture's frame. */
    private void build(){
        if(built)return;built=true;
        LanguageSettings.init(this);
        VehicleDash.attachStandalone(this);
        naviHud=NaviHud.attach(this);naviOsd=NaviOsd.attach(this);naviHud.follow(naviOsd);   // light views: a receiver and a timer only while on screen
        if(fresh)VehicleDash.openScreen(this,getIntent().getIntExtra("screen",-1));   // the floating window's 정비 reminder; not again when the activity is made anew from its saved state
        if(resumed)resumeViews();
    }
    // the car data is held (VehicleDataClient.hold) while on screen; the floating window takes its own hold on the way out
    // (FloatService.startIfOn) before this one goes, so nothing is cleared or asked twice
    static volatile boolean resumed,opened;   // opened: once on screen in this process (BootReceiver.openLater)
    @Override protected void onNewIntent(android.content.Intent i){super.onNewIntent(i);setIntent(i);VehicleDash.openScreen(this,i.getIntExtra("screen",-1));}
    protected void onResume(){super.onResume();resumed=opened=true;RearPip.KEY.resumed(android.os.SystemClock.elapsedRealtime());FloatService.rushOver();/* opened during the boot rush (BootReceiver yields) */VehicleDataClient.hold(this,DashboardActivity.class,true);VehicleDataClient.hold(this,com.veloster.vehicle.CarBtOut.class,false);FloatService.stop(this);if(built)resumeViews();else if(!asked){asked=true;firstFrame();}else build();}   // back before the picture's frame: built now (issue #14)
    private void resumeViews(){LanguageSettings.init(this);BootReceiver.openDone(this);VehicleDash.resumeStandalone(this);naviOsd.start();naviHud.start();VehicleDash.rearKey(this);}
    protected void onPause(){RearPip.leave();RearPip.KEY.paused(android.os.SystemClock.elapsedRealtime());resumed=false;if(built){naviOsd.stop();naviHud.stop();}VehicleDash.pauseStandalone(this);FloatService.startIfOn(this);if(com.veloster.vehicle.CarBtOut.chosen()!=null)VehicleDataClient.hold(this,com.veloster.vehicle.CarBtOut.class,true);VehicleDataClient.hold(this,DashboardActivity.class,false);super.onPause();}
    // B-1 (music_carplay_probe.md): a phone chosen for the Bluetooth outlet keeps the engine (and the outlet) running behind
    // CarPlay or any other app, the floating window on or off; the dashboard back on screen takes over (onResume). No service:
    // the process stays as long as Android keeps it (the window's foreground service, when on, keeps it surely).
    // Out of sight: with only the floating window up (it draws from FloatPanel, not the screens) the screens' bitmaps are
    // let go; also when Android says our UI is hidden or memory is short. Coming back draws them again once.
    protected void onStop(){VehicleDash.shotSave(this);VehicleDash.stopStandalone(this);super.onStop();android.util.Log.i("VehicleDash","dashboard stopped, floating "+(FloatService.wanted?"up":"off"));if(FloatService.wanted)VehicleDash.trimStandalone(this);}
    /** The back key closes the settings first (as 완료 does); otherwise the dashboard goes behind (as 돌아가기 does), not away. */
    @Override public void onWindowFocusChanged(boolean on){super.onWindowFocusChanged(on);if(!on)RearPip.shut("focus");}
    @Override public void onBackPressed(){if(!RearPip.shut("back")&&!VehicleDash.closeSettings(this))moveTaskToBack(true);}
    @Override public void onTrimMemory(int level){super.onTrimMemory(level);if(level>=TRIM_MEMORY_UI_HIDDEN&&!resumed)VehicleDash.trimStandalone(this);}
    private static DashboardActivity live;   // main thread only
    /** ☆ · MODE → 후방 카메라, from 내 앱 (BootReceiver checked the sender): false = not taken, 내 앱 then only opens the dashboard. */
    static boolean rearKey(android.content.Context c,long at){
        int what=RearPip.KEY.press(at,android.os.SystemClock.elapsedRealtime(),resumed&&live!=null,RearPip.isOpen());
        android.util.Log.i("VehicleDash","REAR key: "+new String[]{"ignored","open","dashboard first","close","close and back"}[what]);
        if(what==RearKey.LAUNCH)try{c.startActivity(new android.content.Intent(android.content.Intent.ACTION_MAIN).setClass(c,DashboardActivity.class)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK|android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP|android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP));}
            catch(RuntimeException e){android.util.Log.w("VehicleDash","REAR key: dashboard not opened",e);RearPip.KEY.drop();return false;}
        else if(what==RearKey.OPEN)VehicleDash.rearKey(live);
        else if(what!=RearKey.IGNORE){RearPip.shut("key");if(what==RearKey.BACK&&live.moveTaskToBack(true))RearPip.KEY.left();}
        return true;
    }
    protected void onDestroy(){if(live!=this){super.onDestroy();return;}live=null;if(!resumed)VehicleDataClient.hold(this,DashboardActivity.class,false);super.onDestroy();}
}
