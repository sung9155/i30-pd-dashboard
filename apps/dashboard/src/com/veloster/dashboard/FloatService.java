package com.veloster.dashboard;

import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.IBinder;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import com.veloster.vehicle.FloatPanel;
import com.veloster.vehicle.VehicleDash;

/**
 * 플로팅 창: while the dashboard is not on screen (any other app: navi, home, media), keeps reading the car (the
 * VehicleDataClient it shares with the activity) and shows FloatPanel over everything. Started by DashboardActivity.onPause and
 * at boot when 설정 → 플로팅 → 플로팅 창 is on; stopped when the dashboard comes back. Looks 20 times a second, draws when something changed. A tap opens
 * the dashboard, a long press 내 앱, a drag moves it (remembered per shape, cell count and size; a larger 배율 pulls a saved place back on screen). Steps aside while the rear camera shows. With
 * 플로팅 버튼 숨기기 on it asks 내 앱 to hide its edge button, again every 30 s while up (내 앱 brings the button back on
 * its own when that stops); on the way out it asks for the button back.
 */
public final class FloatService extends Service implements Runnable {
    static final String HUB="com.veloster.carplayhub",HIDE_ACTION="com.veloster.carplayhub.QUICK_ENTRY_HIDE";
    private static final long FRAME_MS=50,HIDE_REPEAT_MS=30000;   // 20 frames a second, like the race screen: the car sends every 40-80 ms
    /** A tick runs on the first vsync at least this long after the last one: every third frame at 60 Hz (50 ms), in step with the display
     *  instead of a 50 ms timer that drifts by the work it does. */
    private static final long TICK_MS=FRAME_MS-8;
    /** While a bar glides, a frame at most this often (every second vsync, ~30 a second): every vsync took ~50 draws a second, 4-6 ms each
     *  on the UI thread the navi shares the CPU with, and stretched the tick gaps to 130 ms. */
    private static final long GLIDE_FRAME_MS=30;private long mGlideAt;
    /** GPU drawing for the window, on by default since 2026-11-17 (our car: draw 5-10 ms -> 2.5-4 ms, worst 51 -> 12 ms, the same picture).
     *  Off while /sdcard/i30pd_float_sw exists (adb shell touch / rm), looked at every 2 s, so the two can still be compared without a new build. */
    private static final String SW_FLAG="i30pd_float_sw";
    private boolean hw=true,alive;private long hwCheckedAt;
    // ---- frame-rate measurement: one "FLOAT ..." line a second (tag VehicleDash), see i30pd_port FLOAT_FPS.md -------------------
    private int mTicks,mInval,mDraws;private long mDrawNs,mDrawMax,mTickNs,mTickMax,mGapMax,mLastTick,mLogAt;private boolean mHwCanvas;
    private final Choreographer.FrameCallback frame=new Choreographer.FrameCallback(){public void doFrame(long ns){
        if(!alive)return;
        long now=android.os.SystemClock.elapsedRealtime();com.veloster.vehicle.FloatPanel.frameMs(ns/1e6);
        if(now-mLastTick>=TICK_MS)run();
        else if(panel!=null&&now-mGlideAt>=GLIDE_FRAME_MS&&(FloatPanel.gliding(now)||fade.running(now)||com.veloster.vehicle.AlbumColor.fading(now))){mGlideAt=now;panel.invalidate();}   // a bar on its way (or the 가사 colour of a new track): about 30 frames a second until it lands
        if(panel!=null&&com.veloster.vehicle.FloatPanel.scrollDue(ns/1e6))panel.invalidate();   // the 음악 띠 line's next pixel: on its own vsync (every second), not the 50 ms tick
        Choreographer.getInstance().postFrameCallback(this);}};
    private String mDnSource;
    /** A colour change fades (Crossfade.look: day / night, 테마, 모드 색): the old look is drawn once more, into the one bitmap,
     *  with the old colours put back for that draw; the window is redrawn ~30 times a second until the fade ends (the glide's
     *  pace), then only on change. Judged here and again before each draw: FloatPanel.draw judges day / night too, and a flip
     *  there must not reach the screen unfaded. */
    private final com.veloster.vehicle.Crossfade fade=new com.veloster.vehicle.Crossfade();
    private final com.veloster.vehicle.Crossfade.Old fadeOld=new com.veloster.vehicle.Crossfade.Old(){public void draw(Canvas bc){
        FloatPanel.drawStill(bc,FloatPanel.shape,FloatPanel.count,FloatPanel.size,VehicleDash.floatSamples(FloatPanel.count),VehicleDash.profileNow(),android.os.SystemClock.elapsedRealtime());}};
    private boolean lookChanged(long now){
        com.veloster.vehicle.Telemetry.Sample[] q=VehicleDash.floatSamples(FloatPanel.count);
        FloatPanel.dayNight(q,now);VehicleDash.modeLook(q);
        return fade.look(panel==null?0:panel.getWidth(),panel==null?0:panel.getHeight(),now,fadeOld);
    }
    private final Handler handler=new Handler();
    private WindowManager windows;
    private View panel;
    private WindowManager.LayoutParams layout;
    private int shown=-1;   // the key (shape, cells, size) of the window up, -1 none
    private long hideSentAt;private boolean hideSent;
    /** The media receiver is held for the window (VehicleDash.floatMusic). */
    private boolean musicOn;

    /** Starts the window if it is switched on (the dashboard just left the screen, the head unit booted, or the phone changed
     *  the 플로팅 settings: VehicleDash's RemoteEdits.Car.apply). A window already up takes the new values on its next tick (run). */
    public static void startIfOn(Context c){
        VehicleDash.loadFloat(c.getSharedPreferences("pit_vehicle_ui",0));
        if(DashboardActivity.resumed)return;   // boot's broadcast can come after the dashboard is already up
        if(FloatPanel.shape!=FloatPanel.OFF)try{wanted=c.startService(new Intent(c,FloatService.class))!=null;}catch(RuntimeException e){android.util.Log.w("VehicleDash","Floating window not started",e);}
        if(wanted&&VehicleDataClient.held())VehicleDataClient.hold(c,FloatService.class,true);   // the dashboard hands over: no gap, values kept (at boot nobody holds yet: the rush first)
    }
    /** The service is starting or up (the dashboard's onStop trims its screens then). */
    static volatile boolean wanted;
    /** 내 앱 in front (T10, owner 12-19, HUB_FRONT from its onResume / onPause, heard only while this service runs: no process
     *  woken for it): the window folds to a small pill until then (elapsedRealtime); 10 min at most, should 내 앱's 'gone'
     *  never come. Still a way back: a tap opens the dashboard. */
    static final String HUB_FRONT="com.veloster.dashboard.HUB_FRONT";private long hubFrontUntil;static final long HUB_FRONT_MS=600000;
    private final android.content.BroadcastReceiver hubFront=new android.content.BroadcastReceiver(){public void onReceive(Context c,Intent i){
        hubFrontUntil=i.getBooleanExtra("on",false)?android.os.SystemClock.elapsedRealtime()+HUB_FRONT_MS:0;FloatService.this.run();}};
    static void stop(Context c){wanted=false;try{c.stopService(new Intent(c,FloatService.class));}catch(RuntimeException ignored){/* not running */}}

    public IBinder onBind(Intent intent){return null;}
    public void onCreate(){
        super.onCreate();com.veloster.vehicle.BtInstall.benchCar(this);FloatPanel.dayNightReset();
        windows=(WindowManager)getSystemService(Context.WINDOW_SERVICE);com.veloster.vehicle.FloatPanel.displayHz(windows.getDefaultDisplay().getRefreshRate());
        com.veloster.i18n.LanguageSettings.init(this);VehicleDash.fonts(this);wanted=true;
        alive=true;
        long hold=BootQuiet.holdMs(android.os.SystemClock.elapsedRealtime());
        if(hold==0||VehicleDataClient.held(FloatService.class))settle.run();   // handed over by the dashboard (startIfOn): no gap, values kept
        else{rush=firstDue=true;handler.post(slow);handler.postDelayed(settle,hold);if(bootHscan())VehicleDataClient.early(this);android.util.Log.i("VehicleDash","Float: boot rush, OBD in "+hold/1000+" s");}
        registerReceiver(hubFront,new android.content.IntentFilter(HUB_FRONT));
        VehicleDash.maintAttach(this);VehicleDash.recordsAttach(this);   // 기록실: circuit laps are kept with the window alone (GPS from settle)
    }
    /** The boot rush is over for this process: the main thread's priority back, and that of the graphics driver's threads. The window's
     *  first frame made them in the rush, and a native thread keeps its maker's nice and CPU group for good (libGLES_mali: pthread_create
     *  without attributes): in the car (12-22, 12-23) they stayed at nice 10, in the background group with 5 % of the CPU, so every
     *  screen and the window waited for them, 21 ms at each wake-up (0.3 ms without a boot rush). They carry the process's own name. */
    static void rushOver(){
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DEFAULT);
        int me=android.os.Process.myPid(),n=0;String own=comm(me);String[] all=new java.io.File("/proc/self/task").list();
        if(all!=null)for(String s:all)try{int id=Integer.parseInt(s);
            if(id!=me&&android.os.Process.getThreadPriority(id)>=android.os.Process.THREAD_PRIORITY_BACKGROUND&&own.equals(comm(id))){android.os.Process.setThreadPriority(id,android.os.Process.THREAD_PRIORITY_DEFAULT);n++;}
        }catch(RuntimeException gone){/* ended meanwhile */}
        if(n>0)android.util.Log.i("VehicleDash","graphics threads back from the boot rush: "+n);
    }
    /** A thread's name (/proc), its own text when it is gone. */
    private static String comm(int tid){
        try{java.io.BufferedReader r=new java.io.BufferedReader(new java.io.FileReader("/proc/self/task/"+tid+"/comm"));try{return String.valueOf(r.readLine());}finally{r.close();}}
        catch(java.io.IOException e){return "?"+tid;}
    }
    /** The boot rush (BootQuiet): one tick a second, OBD not started yet; rpm, speed and coolant come already (boot_hscan). */
    private boolean rush;
    /** The hidden boot_hscan (TEST set boot_hscan false): the same boots with and without them, to compare the stock start-up in the car. */
    private boolean bootHscan(){try{return prefs().getBoolean("boot_hscan",true);}catch(ClassCastException e){return true;}}
    private boolean firstDue;private long upAt;   // one log line a boot: when the window came up, and when its rpm did
    private final Runnable slow=new Runnable(){public void run(){if(!alive)return;FloatService.this.run();handler.postDelayed(this,BootQuiet.SLOW_TICK_MS);}};
    private final Runnable settle=new Runnable(){public void run(){
        if(!alive)return;rush=false;handler.removeCallbacks(slow);rushOver();VehicleDataClient.hold(FloatService.this,FloatService.class,true);Choreographer.getInstance().postFrameCallback(frame);}};   // the car data, the engine tick and GPS after the boot rush
    public int onStartCommand(Intent intent,int flags,int startId){
        VehicleDash.loadFloat(prefs());
        if(FloatPanel.shape==FloatPanel.OFF||DashboardActivity.resumed){stopSelf();return START_NOT_STICKY;}   // also when it is restarted with the dashboard up
        return START_STICKY;
    }
    private SharedPreferences prefs(){return getSharedPreferences("pit_vehicle_ui",0);}

    public void run(){
        long t0=System.nanoTime(),now0=android.os.SystemClock.elapsedRealtime();
        if(mLastTick>0)mGapMax=Math.max(mGapMax,now0-mLastTick);mLastTick=now0;
        if(now0-hwCheckedAt>=2000){hwCheckedAt=now0;java.io.File sd=android.os.Environment.getExternalStorageDirectory();boolean want=!new java.io.File(sd,SW_FLAG).exists();if(want!=hw){hw=want;remove();}
            FloatPanel.glideOn=!new java.io.File(sd,"i30pd_float_noglide").exists();FloatPanel.layerOn=!new java.io.File(sd,"i30pd_float_nolayer").exists();}   // a new window with the other renderer
        int want=VehicleDash.rearCamera()||FloatPanel.shape==FloatPanel.OFF?-1:FloatPanel.shape*100+FloatPanel.count*10+FloatPanel.size+(FloatPanel.round()?1000:0)+(FloatPanel.musicStrip?10000:0)+(FloatPanel.powerStrip?20000:0)+FloatPanel.scale*100000;   // the round gauge has square cells, the 음악 띠 a taller window: their own
        if(want<0&&scaler!=null)hideScaler();   // the camera, or 끔 from the phone
        if(want>=0&&now0<hubFrontUntil)want=PILL;   // 내 앱 in front: the pill
        if(want!=shown){remove();if(want==PILL)pill();else if(want>=0)add(FloatPanel.shape,FloatPanel.count,FloatPanel.size);}
        boolean music=panel!=null&&FloatPanel.musicShown();if(music!=musicOn){musicOn=music;VehicleDash.floatMusic(this,music);}
        if(music)FloatPanel.music(VehicleDash.floatTrack(),VehicleDash.floatArtwork());
        boolean flipped=lookChanged(now0);   // dusk, headlamps, the stock screen mode, 모드 색: the old look over the new one for 0.5 s (Crossfade)
        boolean changed=flipped|(FloatPanel.shape!=FloatPanel.OFF&&FloatPanel.tick(FloatPanel.count,FloatPanel.size,VehicleDash.floatSamples(FloatPanel.count),VehicleDash.profileNow(),android.os.SystemClock.elapsedRealtime()));
        String ds=FloatPanel.dnSource;if(ds!=null&&!ds.equals(mDnSource)){mDnSource=ds;android.util.Log.i("NDashboard","Float day/night source: "+ds+" night="+com.veloster.vehicle.DayNight.HOLD.night);}
        if(firstDue&&panel!=null){if(upAt==0)upAt=now0;
            if(!Float.isNaN(VehicleDash.now(0))){firstDue=false;android.util.Log.i("VehicleDash",String.format(java.util.Locale.US,"Float: first value %.1f s after boot (window %.1f s, boot_hscan %s)",now0/1000f,upAt/1000f,bootHscan()?"on":"off"));}}
        VehicleDash.floatUp=panel!=null;   // the sounds, 정비 and 출력·토크 are CarEngine's tick (VehicleDash.engine), started with the client after the boot rush
        {String mt=VehicleDash.maintReminder();if(mt!=null&&!DashboardActivity.resumed)maintPendingText=mt;   // 정비: the reminder over the navi,
         if(maintPendingText!=null&&!DashboardActivity.resumed&&!VehicleDash.rearCamera()){maintBanner(maintPendingText);maintPendingText=null;com.veloster.vehicle.PitRenderer.maintBanner=null;}}   // never over the camera
        if(panel!=null){if(changed||FloatPanel.gliding(now0)||fade.running(now0)){panel.invalidate();if(changed)mInval++;}   // drawn only when it would look different: nothing to composite over the navi at a steady reading
            long now=android.os.SystemClock.elapsedRealtime();
            if(rush){/* 내 앱 is woken at the end of the rush (its edge button too): a hide now would start its process in the boot queue */}
            else if(FloatPanel.hideButton&&(!hideSent||now-hideSentAt>=HIDE_REPEAT_MS)){hide(true);hideSentAt=now;}
            else if(!FloatPanel.hideButton&&hideSent)hide(false);}
        long dt=System.nanoTime()-t0;mTickNs+=dt;mTickMax=Math.max(mTickMax,dt);mTicks++;
        if(now0-mLogAt>=1000){
            if(mLogAt>0&&panel!=null)android.util.Log.i("VehicleDash",String.format(java.util.Locale.US,
                "FLOAT fps=%d ticks=%d redraw=%d%% draw_ms=%.1f/%.1f tick_ms=%.1f/%.1f gap_ms=%d hw=%d/%d shape=%d n=%d size=%d glide=%d layer=%d/%d scale=%d",
                mDraws,mTicks,mTicks==0?0:mInval*100/mTicks,mDraws==0?0f:mDrawNs/1e6f/mDraws,mDrawMax/1e6f,mTicks==0?0f:mTickNs/1e6f/mTicks,mTickMax/1e6f,mGapMax,
                hw?1:0,mHwCanvas?1:0,FloatPanel.shape,FloatPanel.count,FloatPanel.size,FloatPanel.glideOn?1:0,FloatPanel.layerOn?1:0,FloatPanel.layerBuilds,FloatPanel.scale));
            mLogAt=now0;mTicks=0;mInval=0;mDraws=0;mDrawNs=0;mDrawMax=0;mTickNs=0;mTickMax=0;mGapMax=0;}
    }
    /** The pill (내 앱 in front): '계기판' in a small rounded window in 내 앱's title row; a tap opens the dashboard. */
    private static final int PILL=-2;
    private void pill(){
        android.widget.TextView t=new android.widget.TextView(this);t.setText(com.veloster.i18n.UiText.t("계기판"));t.setTextColor(0xffeef6fb);t.setTextSize(15);
        t.setGravity(Gravity.CENTER);t.setBackground(rounded(0xe01c2a35,0));
        t.setOnClickListener(new View.OnClickListener(){public void onClick(View v){open(getPackageName(),"com.veloster.dashboard.DashboardActivity");}});
        layout=new WindowManager.LayoutParams(110,40,WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        layout.gravity=Gravity.TOP|Gravity.LEFT;
        // the empty middle of 내 앱's title row: not over its buttons (the window's own place sat on Language). y under the status
        // bar, as 내 앱 is laid out (no FLAG_LAYOUT_IN_SCREEN): 12-19 car, y 36 on the whole screen put its top half under the 56 px bar
        layout.x=(800-110)/2;layout.y=10;
        try{windows.addView(t,layout);panel=t;shown=PILL;foreground(true);android.util.Log.i("VehicleDash","FLOAT pill: My Apps in front");}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","Floating pill refused",e);panel=null;shown=-1;}
    }
    private void add(final int shape,final int n,final int size){
        final int w=FloatPanel.width(shape,n,size),h=FloatPanel.height(shape,n,size);final boolean rnd=FloatPanel.round();final String at=shape+"_"+n+"_"+size+(rnd?"_r":"");
        layout=new WindowManager.LayoutParams(w,h,WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            |WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|(hw?WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED:0),PixelFormat.TRANSLUCENT);   // x / y on the whole screen, not below the status bar (it sat 56 px low)
        layout.gravity=Gravity.TOP|Gravity.LEFT;
        layout.x=prefs().getInt("float_x_"+at,FloatPanel.defaultX(shape,n,size));layout.y=prefs().getInt("float_y_"+at,FloatPanel.defaultY(shape,n,size));layout.x=Math.max(0,Math.min(800-w,layout.x));layout.y=Math.max(0,Math.min(480-h,layout.y));   // a saved place from a smaller window stays on screen
        final View v=new View(this){protected void onDraw(Canvas c){long t=System.nanoTime();
            long now=android.os.SystemClock.elapsedRealtime();lookChanged(now);FloatPanel.draw(c,shape,n,size,VehicleDash.floatSamples(n),VehicleDash.profileNow(),now);fade.draw(c,now);
            long d=System.nanoTime()-t;mDraws++;mDrawNs+=d;mDrawMax=Math.max(mDrawMax,d);mHwCanvas=c.isHardwareAccelerated();}};
        v.setOnTouchListener(new View.OnTouchListener(){
            float downX,downY;int startX,startY;boolean moved,held;
            final Runnable longPress=new Runnable(){public void run(){if(panel!=v)return;held=true;android.util.Log.i("VehicleDash","FLOAT long press: My Apps");open(HUB,"com.veloster.carplayhub.HubActivity");}};   // the only way the dashboard opens 내 앱 (12-11: taken for "My Apps came up after its install")
            public boolean onTouch(View view,MotionEvent e){
                switch(e.getAction()){
                    case MotionEvent.ACTION_DOWN:downX=e.getRawX();downY=e.getRawY();startX=layout.x;startY=layout.y;moved=false;held=false;handler.postDelayed(longPress,700);return true;
                    case MotionEvent.ACTION_MOVE:{float dx=e.getRawX()-downX,dy=e.getRawY()-downY;
                        if(!moved&&Math.abs(dx)+Math.abs(dy)<12)return true;
                        moved=true;handler.removeCallbacks(longPress);
                        layout.x=Math.max(0,Math.min(800-w,startX+(int)dx));layout.y=Math.max(0,Math.min(480-h,startY+(int)dy));
                        try{windows.updateViewLayout(view,layout);}catch(RuntimeException ignored){/* removed meanwhile */}return true;}
                    case MotionEvent.ACTION_UP:handler.removeCallbacks(longPress);
                        if(moved){prefs().edit().putInt("float_x_"+at,layout.x).putInt("float_y_"+at,layout.y).apply();scaler();}   // 놓은 자리에 배율 − / + 5초 (from upstream e39d2eaa)
                        else if(!held)open(getPackageName(),"com.veloster.dashboard.DashboardActivity");
                        return true;
                    case MotionEvent.ACTION_CANCEL:handler.removeCallbacks(longPress);return true;
                }
                return false;
            }
        });
        try{windows.addView(v,layout);panel=v;shown=shape*100+n*10+size+(rnd?1000:0)+(FloatPanel.musicStrip?10000:0)+(FloatPanel.powerStrip?20000:0)+FloatPanel.scale*100000;/* the same key as run()'s want: without the 음악 띠 term the window went down and up again every tick */foreground(true);}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","Floating window refused",e);panel=null;shown=-1;stopSelf();}
    }
    /** After a drop: − 배율 + beside the window for 5 s (or until a touch elsewhere), saved as float_scale: the same 배율
     *  as 설정 → 플로팅 and the phone (the preferences' change callback sends it, CarOutlet.synced). */
    private android.widget.LinearLayout scaler;private android.widget.TextView scaleText,scaleMinus,scalePlus;
    private final Runnable scalerGone=new Runnable(){public void run(){hideScaler();}};
    private static final int SC_W=190,SC_H=48;
    private void hideScaler(){handler.removeCallbacks(scalerGone);if(scaler!=null){try{windows.removeView(scaler);}catch(RuntimeException ignored){/* gone */}scaler=null;}}
    private android.widget.TextView scaleKey(String t,int size,int width){
        android.widget.TextView k=new android.widget.TextView(this);k.setGravity(Gravity.CENTER);k.setSingleLine();k.setText(t);
        k.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,size);k.setTextColor(0xffeef6fb);
        android.widget.LinearLayout.LayoutParams lp=new android.widget.LinearLayout.LayoutParams(width,-1,width==0?1:0);lp.leftMargin=lp.rightMargin=2;
        scaler.addView(k,lp);return k;
    }
    private void scaler(){
        if(panel==null||layout==null||VehicleDash.rearCamera()||DashboardActivity.resumed){hideScaler();return;}
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(SC_W,SC_H,WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;
        p.x=Math.max(0,Math.min(800-SC_W,layout.x+(layout.width-SC_W)/2));
        p.y=layout.y+layout.height+6+SC_H<=480?layout.y+layout.height+6:Math.max(0,layout.y-6-SC_H);   // below the window, else above
        boolean open=scaler==null;
        if(open){
            scaler=new android.widget.LinearLayout(this);scaler.setPadding(3,3,3,3);scaler.setBackground(rounded(0xf50b1118,0xff557387));
            scaleMinus=scaleKey("−",26,52);scaleText=scaleKey("",18,0);scalePlus=scaleKey("+",26,52);
            View.OnClickListener step=new View.OnClickListener(){public void onClick(View v){
                if(scaler==null)return;int s=FloatPanel.cleanScale(FloatPanel.scale+(v==scalePlus?1:-1)*FloatPanel.SCALE_STEP);
                if(s==FloatPanel.scale){scaler();return;}
                FloatPanel.scale=s;prefs().edit().putInt("float_scale",s).apply();
                run();scaler();}};   // run(): the window at its new size now, so the keys follow its edge
            scaleMinus.setOnClickListener(step);scalePlus.setOnClickListener(step);
            scaler.setOnTouchListener(new View.OnTouchListener(){public boolean onTouch(View v,MotionEvent e){if(e.getAction()==MotionEvent.ACTION_OUTSIDE)hideScaler();return false;}});
        }
        int s=FloatPanel.scale;scaleText.setText(s+" %");
        key(scaleMinus,s>FloatPanel.SCALE_MIN);key(scalePlus,s<FloatPanel.SCALE_MAX);
        try{if(open)windows.addView(scaler,p);else windows.updateViewLayout(scaler,p);}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","Float scale keys refused",e);scaler=null;return;}
        handler.removeCallbacks(scalerGone);handler.postDelayed(scalerGone,5000);
    }
    private static void key(android.widget.TextView k,boolean on){k.setEnabled(on);k.setTextColor(on?0xffeef6fb:0xff6f7f8a);k.setBackground(rounded(on?0xff1c2a35:0xff121a21,0));}
    private static android.graphics.drawable.GradientDrawable rounded(int color,int edge){
        android.graphics.drawable.GradientDrawable g=new android.graphics.drawable.GradientDrawable();g.setColor(color);g.setCornerRadius(8);if(edge!=0)g.setStroke(1,edge);return g;
    }
    private void remove(){
        if(panel!=null){try{windows.removeView(panel);}catch(RuntimeException ignored){/* already gone */}panel=null;foreground(false);}
        shown=-1;
        if(hideSent)hide(false);
        if(musicOn){musicOn=false;VehicleDash.floatMusic(this,false);}
    }
    private void open(String pkg,String cls){
        try{startActivity(new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(pkg,cls)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP));}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","Could not open "+cls,e);}
    }
    /** While the window is up the process runs as a foreground service: Android 4.2 otherwise keeps it in the background cgroup, which
     *  gets a few percent of the CPU when the navi is busy (driving: our draws took 6.5 ms and ticks slipped to 86 ms median, 326 ms worst).
     *  The notification it needs is the app's icon with "플로팅 창". */
    private boolean fg;
    private void foreground(boolean on){
        if(on==fg)return;fg=on;
        try{if(on){android.app.Notification n=new android.app.Notification.Builder(this).setSmallIcon(getApplicationInfo().icon)
                .setContentTitle(getString(getApplicationInfo().labelRes)).setContentText("플로팅 창").setOngoing(true).build();
                startForeground(7101,n);}
            else stopForeground(true);}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","Foreground service refused",e);}
    }
    /** Asks 내 앱 to hide (or bring back) its edge button. Only 내 앱 receives it. */
    private void hide(boolean on){
        hideSent=on;
        try{sendBroadcast(new Intent(HIDE_ACTION).setPackage(HUB).putExtra("hide",on));}catch(RuntimeException ignored){/* 내 앱 not installed */}
    }
    /** 정비 reminder while only the floating window is up: one line at the top for 6 s; a tap opens 정비 on the dashboard. */
    private android.widget.TextView maintView;private String maintPendingText;
    private void maintBanner(String text){
        if(maintView!=null||windows==null)return;
        final android.widget.TextView t=new android.widget.TextView(this);t.setText(text);t.setTextColor(0xffffb84d);t.setTextSize(18);
        t.setBackgroundColor(0xf00b0f12);t.setPadding(24,12,24,12);
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;lp.y=8;   // under the status bar when the app in front has one (the pill's 12-19 fix)
        final Runnable gone=new Runnable(){public void run(){if(maintView==t){try{windows.removeView(t);}catch(RuntimeException e){}maintView=null;}}};
        t.setOnClickListener(new View.OnClickListener(){public void onClick(View v){gone.run();
            try{startActivity(new Intent(FloatService.this,DashboardActivity.class).putExtra("screen",com.veloster.vehicle.ClusterPicker.MAINT).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP));}catch(RuntimeException e){}}});
        try{windows.addView(t,lp);maintView=t;t.postDelayed(gone,6000);}catch(RuntimeException e){maintView=null;}
    }
    public void onDestroy(){
        if(maintView!=null){try{windows.removeView(maintView);}catch(RuntimeException e){}maintView=null;}
        com.veloster.vehicle.MaintLog.flush();
        try{unregisterReceiver(hubFront);}catch(IllegalArgumentException ignored){/* not registered */}
        hideScaler();alive=false;Choreographer.getInstance().removeFrameCallback(frame);handler.removeCallbacks(this);handler.removeCallbacks(slow);handler.removeCallbacks(settle);remove();com.veloster.vehicle.FloatPanel.release();VehicleDash.floatUp=false;   // the engine sound stops with the window (the engine's next tick, or its stop with the client)
        wanted=false;VehicleDataClient.hold(this,FloatService.class,false);   // the dashboard's own hold keeps it running when it is back
        super.onDestroy();
    }
}
