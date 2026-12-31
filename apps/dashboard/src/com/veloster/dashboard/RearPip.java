package com.veloster.dashboard;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Camera;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.TextureView;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.veloster.diagnostics.CarCrash;
import com.veloster.diagnostics.ErrorLog;
import com.veloster.i18n.UiText;
import com.veloster.vehicle.Look;

/**
 * 후방 보기 (upstream RearPip 679fa54c .. 2144cb42): the rear camera's picture in a small window inside the dashboard. Its frames
 * are not kept or sent; the parking lines are in the camera's own picture. Everything here exists only while the window is up.
 *
 * The camera is the stock reverse view's: RearGate says when ours may have it, and every way out ends in free(). Three threads, so
 * that none waiting stops the way out: "vn-rear" alone opens and frees the camera; "vn-rear-guard" asks the gate every 40 ms, also
 * while an open is still running, and ends the process when the camera is not back in time (RearWait); the UI thread watches the picture, what
 * covers it, and the guard; it also looks now and then whether the frames hold a picture at all (RearSignal: a small label, or out of
 * sight while driving; the camera stays open; its numbers go to the log and FILE, written on a thread of its own). Closed by R, "vn-rear" stays and waits to open it again (RearBack). The stock events (VehicleDataClient) come in through give().
 */
public final class RearPip implements TextureView.SurfaceTextureListener {
    public interface Host{
        /** What our own signals say (RearGate, no stock service asked). Any thread. */
        String blocked(RearGate.Stock stock);
        /** RearGate.wanted, once the window is closed. Any thread. */
        String wanted(RearGate.Stock stock);
        /** Another page, the settings or the list is over the window's place. UI thread. */
        boolean covered();
        /** The speed as the dashboard shows it, NaN not known. */
        float kmh();
        /** Speed and lever for the log. */
        String driving();
        void say(String text);
        void released();
        /** Telemetry.lever now. Any thread. */
        char lever();
        /** Out of R, the stock camera gone: open again. The wait ended without that. UI thread. */
        void again();
        void over();
    }
    /** pressed for a window opened by Host.again. */
    public static final long AGAIN=-1;
    /** The closed window whose thread waits for R to end; null: none. */
    private static volatile RearPip waiting;
    public static boolean waits(){return waiting!=null;}
    /** The stock rear app sends it right after it let the camera go. */
    private static final String FREED="com.hkmc.intent.action.REVERSE_OFF";
    /** ☆ · MODE → 후방 카메라: the press being served (main thread). */
    public static final RearKey KEY=new RearKey();
    /** The window holding, or about to hold, the camera; null: none. */
    private static volatile RearPip up;
    /** When the stock side last said R or a camera view, 0 never; the micom's last lever event. */
    private static volatile long stockAt;private static volatile int gear=RearGate.UNKNOWN;
    private static volatile boolean stockOn;
    /** The stock events as they come: the camera goes back without waiting for the guard's next look. */
    static void gear(int g){if(g==7||gear==7)stockAt=SystemClock.elapsedRealtime();gear=g;if(g==7)give(RearGate.REVERSE);}
    static void stock(boolean on){if(on||stockOn)stockAt=SystemClock.elapsedRealtime();stockOn=on;if(on)give(RearGate.STOCK);}
    private static void give(String why){RearPip p=up;if(p!=null)p.stop(why,false);}
    /** The dashboard goes (onPause, before anything else): back only when the camera is. */
    static void leave(){RearPip p=up;if(p!=null)p.closeNow("pause");}
    /** The dashboard lost the focus, or the back key: true when there was a window to be seen closing. */
    static boolean shut(String why){RearPip p=up;if(p==null||p.stopping)return false;p.close(why);return !p.signal.hidden;}
    public static boolean isOpen(){RearPip p=up;return p!=null&&!p.stopping;}
    /** RearGate with the events above; stock null: only what is here already. */
    public static String blocked(RearGate.Stock stock,int view,float kmh,char lever){
        long at=stockAt,ago=at==0?-1:SystemClock.elapsedRealtime()-at;
        return stock==null?RearGate.blocked(RearGate.MOVING,view,gear,ago,kmh,lever):RearGate.blocked(RearGate.MOVING,stock,view,gear,ago,kmh,lever);
    }
    public static String wanted(RearGate.Stock stock,int view,float kmh,char lever){
        long at=stockAt;return RearGate.wanted(stock,view,gear,at==0?-1:SystemClock.elapsedRealtime()-at,kmh,lever);}
    /** A window has the camera or has not given it back yet: no other may open. */
    public static boolean busy(){return up!=null;}
    /** The app ends because it was told to (VehicleDash.restartApp): nothing to report at the next start. */
    public static void bye(){RearMark.clear(ErrorLog.dir());}
    private static boolean looked,marked;
    /** The process's first hold of the car data: did the last one go with our window up (RearMark)? Main thread. */
    static void lookBack(Context c){
        if(looked)return;looked=true;final Context a=c.getApplicationContext();final java.io.File dir=ErrorLog.dir();
        if(dir==null||!new java.io.File(dir,RearMark.FILE).exists())return;
        Thread t=new Thread("vn-rear-back"){public void run(){
            android.os.Process.setThreadPriority(5);
            try{
                String[] m=RearMark.gone(dir,RearMark.boot(),installed(a),new java.io.File("/proc"),a.getPackageName());
                java.util.List<String> log=m==null?null:ErrorLog.recentLog(m[0],4000);
                if(m!=null&&!RearMark.stopped(log,m[1])){long w=System.currentTimeMillis();CarCrash.keep(dir,w,RearMark.gone(w,ErrorLog.app(),m[1],log));note("REAR the app was gone with the window up, opened "+m[1]);}
                synchronized(RearPip.class){if(!marked)RearMark.clear(dir);}   // not the one of a window opened meanwhile
            }catch(Exception e){Log.w("VehicleDash","REAR look back",e);}
        }};
        t.setDaemon(true);t.start();}
    private static long installed(Context c)throws android.content.pm.PackageManager.NameNotFoundException{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).lastUpdateTime;}
    /** Just before the camera is asked for; off once it is back. Not on the thread that opens it. */
    private void mark(final boolean on){later(new Runnable(){public void run(){
        synchronized(RearPip.class){try{marked=on;if(on)RearMark.put(ErrorLog.dir(),RearMark.boot(),installed(activity),android.os.Process.myPid(),wall);else RearMark.clear(ErrorLog.dir());}
            catch(Exception e){Log.w("VehicleDash","REAR mark: "+e);}}
    }});}
    /** CarPlayDest with the same events. */
    public static String carplay(int dipo,RearGate.Stock stock,int view,float kmh,char lever){
        long at=stockAt;return CarPlayDest.blocked(dipo,stock,view,gear,at==0?-1:SystemClock.elapsedRealtime()-at,kmh,lever);}
    private static final String FAILED=RearGate.FAILED;
    /** In the navi storage's i30dashboard folder: what REAR lines said, with the time. FILE, then OLD, MAX_B each. */
    static final String FILE="rear_view.log",OLD="rear_view.1.log";private static final int MAX_B=256*1024;
    /** Nothing to be seen, but Android draws it. */
    private static final float FAINT=.01f;
    /** TEST rear (a bench unit): the picture taken for one colour, RearSignal.NIGHT, -1 the camera's own. */
    public static volatile int fake=-1;private static final java.util.Random RANDOM=new java.util.Random();

    private final Activity activity;private final Host host;private final FrameLayout parent,panel;private final TextureView video;
    private final TextView status,title,size,none,x,small,speed;private final Handler ui=new Handler(),worker;private final HandlerThread thread=new HandlerThread("vn-rear",android.os.Process.THREAD_PRIORITY_DISPLAY);
    private final int slop;private final RearBox box;private final long started=now(),key;private final boolean again;
    private long frame;private SurfaceTexture texture;                       // UI thread
    private final RearSignal signal=new RearSignal();private Bitmap copy;private int[] px;private long lookAt,saidAt;private double slowest;private View cover;   // UI thread
    private RearStock stock;private volatile Camera camera;                 // vn-rear
    /** From just before Camera.open until the release came back. */
    private volatile boolean held;
    private volatile long opening,stopAt,beat;private volatile boolean stopping,crashed;private volatile String why;
    private volatile long tick,heardAt;private volatile String asked;private boolean ending;   // the camera not back yet: guard, ask
    private final long wall=System.currentTimeMillis();

    private static long now(){return SystemClock.elapsedRealtime();}
    /** pressed: the ☆ or MODE press it opens for (the log only), AGAIN after R, 0 none. */
    public RearPip(Activity a,Host h,long pressed){
        activity=a;host=h;again=pressed==AGAIN;key=again?0:pressed;parent=(FrameLayout)a.findViewById(android.R.id.content);
        if(!parent.isHardwareAccelerated()||parent.getWidth()==0||parent.getHeight()==0)throw new IllegalStateException("no texture");
        slop=ViewConfiguration.get(a).getScaledTouchSlop();box=new RearBox(parent.getWidth(),parent.getHeight());box.restore(prefs().getString(BOX,null));
        panel=new FrameLayout(a){@Override public boolean dispatchTouchEvent(MotionEvent e){return !signal.hidden&&super.dispatchTouchEvent(e);}};GradientDrawable bg=new GradientDrawable();bg.setColor(Look.S1);bg.setCornerRadius(box.bar*.3f);bg.setStroke(box.border,Look.LINE);panel.setBackgroundDrawable(bg);
        video=new TextureView(a);video.setSurfaceTextureListener(this);panel.addView(video,contents());
        status=label(UiText.t("여는 중…"),.36f,Look.TEXT2);status.setBackgroundColor(Look.S1);panel.addView(status,contents());
        none=label(UiText.t("영상 신호 없음"),.36f,Look.TEXT);chip(none,true);none.setPadding(box.bar/4,box.bar/12,box.bar/4,box.bar/12);none.setVisibility(View.GONE);
        speed=label("",.5f,Look.TEXT);chip(speed,true);speed.setPadding(box.bar/4,box.bar/12,box.bar/4,box.bar/12);speed.setVisibility(View.GONE);
        FrameLayout.LayoutParams corner=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.LEFT);corner.leftMargin=corner.topMargin=box.left;panel.addView(speed,corner);
        FrameLayout.LayoutParams at=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);at.bottomMargin=box.bar/6;panel.addView(none,at);
        title=label(UiText.t("후방 보기"),.42f,Look.TEXT);title.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);title.setPadding(box.bar/3,0,0,0);
        panel.addView(title,new FrameLayout.LayoutParams(-1,box.bar));
        size=label(box.sizeLabel(),.36f,Look.TEXT2);panel.addView(size,new FrameLayout.LayoutParams(-1,box.bar));
        x=label("×",.72f,Look.TEXT);x.setContentDescription(UiText.t("닫기"));
        View.OnClickListener close=new View.OnClickListener(){public void onClick(View v){close("tap");}};
        x.setOnClickListener(close);panel.setOnClickListener(close);panel.addView(x);
        small=label(UiText.t("작게"),.45f,Look.TEXT);small.setOnClickListener(new View.OnClickListener(){public void onClick(View v){nextSize();}});panel.addView(small);place();
        panel.setOnTouchListener(gesture);panel.setAlpha(FAINT);   // seen once the gate let it through (a TextureView not drawn gets no texture)
        thread.start();worker=new Handler(thread.getLooper());
        parent.addView(panel,position());up=this;waiting=null;ui.post(watch);
    }
    /** The window's last size and place (RearBox.save), for the next one. */
    private static final String BOX="rear_box";
    private android.content.SharedPreferences prefs(){return activity.getSharedPreferences("pit_vehicle_ui",0);}
    private void keep(){prefs().edit().putString(BOX,box.save()).apply();}
    private TextView label(String text,float k,int color){TextView v=new TextView(activity);v.setTextSize(TypedValue.COMPLEX_UNIT_PX,box.bar*k);v.setGravity(Gravity.CENTER);v.setTextColor(color);v.setText(text);return v;}
    private FrameLayout.LayoutParams contents(){FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-1,-1);if(!box.full())p.setMargins(box.border,box.bar,box.border,box.border);return p;}
    private FrameLayout.LayoutParams position(){FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(box.width,box.height,Gravity.TOP|Gravity.LEFT);p.leftMargin=box.x;p.topMargin=box.y;return p;}
    /** Open, but without a picture and out of sight (RearSignal): the button then closes it. */
    public boolean hidden(){return signal.hidden;}
    /** The header button again, or 작게: small, middle, large, the whole screen, small. The camera stays open. */
    public void nextSize(){if(stopping)return;box.nextSize();size.setText(box.sizeLabel());panel.setLayoutParams(position());place();keep();}
    /** What stands where: a bar over the picture, or, whole screen, only 작게 and × in its right corner and the speed in the left. */
    private void place(){
        boolean f=box.full();int b=box.bar;
        video.setLayoutParams(contents());status.setLayoutParams(contents());if(cover!=null)cover.setLayoutParams(contents());
        title.setVisibility(f?View.GONE:View.VISIBLE);size.setVisibility(f?View.GONE:View.VISIBLE);small.setVisibility(f?View.VISIBLE:View.GONE);
        chip(x,f);chip(small,true);
        x.setLayoutParams(button(f?b*8/5:b+8,f?b*7/5:b,f?box.left:0));small.setLayoutParams(button(b*2,b*7/5,box.left*2+b*8/5));
        drive();
    }
    private void chip(View v,boolean on){GradientDrawable d=new GradientDrawable();d.setColor(on?Look.S1:0);d.setCornerRadius(box.bar*.3f);v.setBackgroundDrawable(d);}
    private FrameLayout.LayoutParams button(int w,int h,int right){FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(w,h,Gravity.TOP|Gravity.RIGHT);p.rightMargin=right;p.topMargin=box.full()?box.left:0;return p;}
    /** The dashboard is behind the whole picture: the speed at least, while the car moves. */
    private void drive(){
        float v=box.full()?host.kmh():0;String s=v>=.5f?Math.round(v)+" km/h":null;
        if(s!=null&&!s.contentEquals(speed.getText()))speed.setText(s);
        int see=s==null?View.GONE:View.VISIBLE;if(speed.getVisibility()!=see)speed.setVisibility(see);
    }

    private final View.OnTouchListener gesture=new View.OnTouchListener(){public boolean onTouch(View v,MotionEvent e){
        int a=e.getActionMasked();
        if(stopping||a==MotionEvent.ACTION_CANCEL||e.getPointerCount()!=1)box.cancel();
        else if(a==MotionEvent.ACTION_DOWN)box.down(e.getRawX(),e.getRawY());
        else if(a==MotionEvent.ACTION_MOVE||a==MotionEvent.ACTION_UP){
            if(box.move(e.getRawX(),e.getRawY(),slop))panel.setLayoutParams(position());
            if(a==MotionEvent.ACTION_UP&&box.finishTap())v.performClick();}
        if(a!=MotionEvent.ACTION_DOWN&&a!=MotionEvent.ACTION_MOVE)keep();
        return true;}};

    /** UI thread, every 80 ms: what covers it, the picture, and the guard (a stock service that does not answer would hold it up). */
    private final Runnable watch=new Runnable(){public void run(){
        if(stopping)return;
        long t=now();
        if(!activity.hasWindowFocus()||activity.isFinishing()||host.covered())close("covered");
        else if(!RearGate.fresh(t,started,frame))stop(FAILED,true);
        else if(beat!=0&&t-beat>RearGate.STALE_MS)stop(RearGate.UNREAD,true);
        else{look(t);drive();ui.postDelayed(this,80);}
    }};
    /** UI thread, RearSignal.EVERY_MS or more apart: a W x H copy of what the window shows. The camera and the way out are not touched. */
    private void look(long t){
        if(frame==0||t<lookAt)return;
        double ms;boolean changed,hid;
        try{
            if(copy==null){copy=Bitmap.createBitmap(RearSignal.W,RearSignal.H,Bitmap.Config.ARGB_8888);px=new int[RearSignal.W*RearSignal.H];}
            copy.eraseColor(0x80402010);raw();int blank=px[0];long n=System.nanoTime();video.getBitmap(copy);raw();
            int f=fake;cover(f==RearSignal.NIGHT?0:f);if(f==RearSignal.NIGHT)RearSignal.night(px,RANDOM);else if(f!=-1)java.util.Arrays.fill(px,f<<16|f&0xff00|f>>16);
            hid=signal.hidden;changed=signal.look(px,blank,t,host.kmh());ms=(System.nanoTime()-n)/1e6;
        }catch(RuntimeException e){lookAt=Long.MAX_VALUE;Log.w("VehicleDash","REAR picture not read",e);return;}
        lookAt=signal.next(now(),ms);slowest=Math.max(slowest,ms);
        if(changed)none.setVisibility(signal.lost&&!signal.hidden?View.VISIBLE:View.GONE);
        if(signal.hidden!=hid){
            box.cancel();panel.setAlpha(signal.hidden?FAINT:1);   // still drawn: a view that is not gets no more frames, and the picture's return would not be seen
            note("REAR "+(signal.hidden?"hidden":"shown again")+", "+host.driving()+", began "+signal.began);}
        if(!changed&&saidAt!=0&&t-saidAt<RearSignal.LOG_MS)return;
        saidAt=t;note("REAR picture "+signal+", "+host.driving()+(changed?", began "+signal.began:"")+String.format(java.util.Locale.US,", look %.1f ms",slowest));slowest=0;
    }
    private void raw(){copy.copyPixelsToBuffer(java.nio.IntBuffer.wrap(px));}
    private void cover(int f){
        if(f==-1){if(cover!=null){panel.removeView(cover);cover=null;}return;}
        if(cover==null){cover=new View(activity);panel.addView(cover,1,contents());}cover.setBackgroundColor(0xff000000|f);}
    /** Any thread: the log, and FILE without waiting for it. */
    private static void note(final String s){
        Log.i("VehicleDash",s);final long at=System.currentTimeMillis();
        later(new Runnable(){public void run(){file(s,at);}});
    }
    private static void later(Runnable r){try{android.os.AsyncTask.SERIAL_EXECUTOR.execute(r);}catch(java.util.concurrent.RejectedExecutionException e){/* the log has it */}}
    private static void file(String s,long at){
            try{
                java.io.File dir=new java.io.File(android.os.Environment.getExternalStorageDirectory(),"i30dashboard"),f=new java.io.File(dir,FILE),old=new java.io.File(dir,OLD);dir.mkdirs();
                if(f.length()>MAX_B){old.delete();f.renameTo(old);}
                java.io.FileWriter w=new java.io.FileWriter(f,true);
                try{w.write(new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS",java.util.Locale.US).format(new java.util.Date(at))+" "+s+"\n");}finally{w.close();}
            }catch(java.io.IOException e){Log.w("VehicleDash","REAR file: "+e);}
    }
    public void onSurfaceTextureAvailable(SurfaceTexture s,int w,int h){if(stopping||texture!=null)return;texture=s;worker.post(new Runnable(){public void run(){open();}});}
    public void onSurfaceTextureSizeChanged(SurfaceTexture s,int w,int h){}
    public boolean onSurfaceTextureDestroyed(SurfaceTexture s){if(texture!=s)return true;close("texture gone");return false;}   // the camera may still draw into it: let go after the release
    public void onSurfaceTextureUpdated(SurfaceTexture s){
        if(stopping||texture!=s)return;
        if(frame==0){status.setVisibility(View.GONE);note("REAR first frame +"+(now()-started)+" ms"+(key==0?"":", key +"+(now()-key)+" ms"));}
        frame=now();
    }

    /** vn-rear: the gate before the camera, after it, and before the picture. */
    private void open(){
        if(stopping)return;
        try{
            stock=new RearStock(activity);String no=host.blocked(stock.read());
            if(no!=null){stop(no,!again);return;}
            Camera.CameraInfo i=new Camera.CameraInfo();
            if(Camera.getNumberOfCameras()<1){stop(FAILED,true);return;}
            Camera.getCameraInfo(0,i);if(i.facing!=Camera.CameraInfo.CAMERA_FACING_BACK){stop(FAILED,true);return;}
            ui.post(new Runnable(){public void run(){if(!stopping)panel.setAlpha(1);}});
            synchronized(this){if(stopping)return;opening=beat=now();held=true;}
            mark(true);
            ErrorLog.onCrash=crash;Thread g=new Thread(guard,"vn-rear-guard");g.setDaemon(true);g.setPriority(Thread.MAX_PRIORITY);g.start();
            long t=now();Camera c=Camera.open(0);camera=c;opening=0;
            if(c==null){stop(FAILED,true);return;}
            c.setErrorCallback(new Camera.ErrorCallback(){public void onError(int e,Camera s){stop(FAILED,true);}});
            no=host.blocked(stock.read());if(no!=null){stop(no,true);return;}if(stopping)return;
            c.setPreviewTexture(texture);if(stopping)return;
            c.startPreview();
            note("REAR opened, camera +"+(now()-t)+" ms");
            if(!stopping)try{Camera.Size p=c.getParameters().getPreviewSize();note("REAR size: picture "+p.width+"x"+p.height+", shown "+video.getWidth()+"x"+video.getHeight()+" of "+parent.getWidth()+"x"+parent.getHeight());}
            catch(RuntimeException e){Log.w("VehicleDash","REAR size not read",e);}
        }catch(Throwable e){opening=0;Log.w("VehicleDash","REAR not opened",e);stop(FAILED,true);}
    }
    private final Runnable guard=new Runnable(){public void run(){
        RearWait wait=null;boolean asks=false,said=false;
        while(held){
            long t=now(),s=stopAt,o=opening;
            if(s==0){
                if(o!=0&&t-o>RearGate.OPEN_MS){stop(FAILED,true);continue;}   // from here as any other close
                String no;try{no=host.blocked(stock.read());}catch(RuntimeException e){no=RearGate.UNREAD;}beat=now();if(no!=null)stop(no,true);
                SystemClock.sleep(40);continue;}
            // the camera is to come back. This thread asks the stock services nothing any more: it must not hang.
            if(wait==null)wait=new RearWait(s);
            tick=t;
            if(!asks&&t-s>=RearWait.ASK_MS){asks=true;Thread a=new Thread(ask,"vn-rear-ask");a.setDaemon(true);a.start();}
            String c=why,must=crashed?"crash":c==RearGate.REVERSE||c==RearGate.STOCK?c:null,own;
            try{own=host.wanted(null);}catch(RuntimeException e){own=RearGate.UNREAD;}
            String by=wait.next(t,must,own,asked,heardAt);
            if(by!=null){end(by);return;}
            if(!said&&t-s>RearGate.RELEASE_MS){said=true;note("REAR camera not back after "+(t-s)+" ms, waiting: "+c+", "+host.driving());}
            SystemClock.sleep(RearWait.STEP_MS);
        }
    }};
    /** Beside the guard once the camera is late: a stock service that does not answer holds up this thread only. */
    private final Runnable ask=new Runnable(){public void run(){
        while(held){String s;try{s=host.wanted(stock.read());}catch(RuntimeException e){s=RearGate.UNREAD;}asked=s;heardAt=now();SystemClock.sleep(40);}
    }};
    /** UI thread, every 100 ms from RELEASE_MS on: a guard that hangs (it was asking a stock service that does not answer) ends the app too, by RELEASE_MS + 300. */
    private final Runnable backup=new Runnable(){long seen;int same;public void run(){
        if(!held)return;
        long k=tick;same=k==seen?same+1:0;seen=k;
        if(same>=3)end("guard");else ui.postDelayed(this,100);
    }};
    /** The process ends itself, so that the camera service takes the camera back. Why is kept first, but that has 80 ms and no more. */
    private void end(final String by){
        synchronized(this){if(ending)return;ending=true;}
        try{
            final String c=why;final long ms=now()-stopAt,at=System.currentTimeMillis();
            final String s="REAR camera not back, ending the app: "+c+" "+ms+" ms, by "+by;
            Log.e("VehicleDash",s);
            Thread t=new Thread("vn-rear-end"){public void run(){
                try{CarCrash.keep(ErrorLog.dir(),at,RearMark.ended(at,ErrorLog.app(),wall,c,ms,by,thread.getStackTrace()));RearMark.clear(ErrorLog.dir());file(s,at);}
                catch(Throwable e){/* the end does not wait for it */}}};
            t.setPriority(Thread.MAX_PRIORITY);t.start();t.join(80);
        }catch(Throwable e){/* the end all the same */}
        finally{android.os.Process.killProcess(android.os.Process.myPid());}}
    public void close(String reason){
        if(!stopping){
            if("focus".equals(reason)||"pause".equals(reason)||"covered".equals(reason)&&!activity.hasWindowFocus()){if(key!=0&&frame==0)KEY.again(key);}
            else if("tap".equals(reason)||"back".equals(reason)||"covered".equals(reason))KEY.stay();}
        stop(reason,false);}
    /** Leaving the dashboard: waits for the camera to be back (Android 4.2 slows the threads of an app that is behind). */
    public void closeNow(String reason){close(reason);await(stopAt+RearGate.RELEASE_MS-now());}   // closed before: only what is left
    private void await(long ms){for(long end=now()+ms;held&&now()<end;)SystemClock.sleep(5);}
    /** Any thread, once. tell: the reason is shown (the driver did not ask for this close). */
    private void stop(final String reason,final boolean tell){
        synchronized(this){if(stopping)return;stopping=true;why=reason;stopAt=now();}
        worker.postAtFrontOfQueue(new Runnable(){public void run(){free();}});   // first: the camera
        ui.postAtFrontOfQueue(new Runnable(){public void run(){ui.removeCallbacks(watch);panel.setVisibility(View.INVISIBLE);if(tell&&!activity.isFinishing()&&activity.hasWindowFocus())host.say(UiText.t(reason));}});
        ui.postDelayed(backup,RearGate.RELEASE_MS);
    }
    /** vn-rear, once, behind whatever open() was doing. Said after the release, not before. */
    private void free(){
        Camera c=camera;camera=null;boolean had=held;
        if(c!=null){try{c.setErrorCallback(null);c.stopPreview();}catch(RuntimeException e){/* the release does it */}try{c.release();}catch(RuntimeException e){Log.w("VehicleDash","REAR release",e);}}
        held=false;if(had)mark(false);if(ErrorLog.onCrash==crash)ErrorLog.onCrash=null;if(up==this)up=null;
        if(had)note("REAR released +"+(now()-stopAt)+" ms: "+why+(why==RearGate.REVERSE?" (stock "+stock.detected()+", now "+now()+")":why==RearGate.UNREAD?" ("+stock.last()+", asked "+(stopAt-beat)+" ms ago)":""));
        else note("REAR not opened: "+why);
        if(RearBack.arms(why,had,again))waitForP();else thread.quit();
        ui.post(new Runnable(){public void run(){video.setSurfaceTextureListener(null);if(texture!=null&&!video.isAvailable())texture.release();parent.removeView(panel);texture=null;host.released();}});
    }
    private RearBack back;private long backAt;private boolean heard;   // vn-rear, after free()
    private final BroadcastReceiver freed=new BroadcastReceiver(){public void onReceive(Context c,Intent i){
        if(back==null)return;
        back.freed();if(!stockOn&&gear!=7)stockAt=0;}};   // nothing left to wait HANDOVER_MS for
    private void waitForP(){
        back=new RearBack(why,again,backAt=now());waiting=this;
        try{activity.registerReceiver(freed,new IntentFilter(FREED),null,worker);heard=true;}catch(RuntimeException e){Log.w("VehicleDash","REAR again: "+e);}   // then by time
        worker.post(outOfR);
    }
    /** Every RearBack.STEP_MS, only while it waits. */
    private final Runnable outOfR=new Runnable(){public void run(){
        int next=RearBack.DROP;String no=null;char lever=0;boolean mine=waiting==RearPip.this;
        if(mine)try{
            if(stock==null)stock=new RearStock(activity);
            RearGate.Stock s=stock.all();no=host.blocked(s);lever=host.lever();
            next=back.next(now(),no,s.reverse==1,lever,activity.hasWindowFocus()&&!host.covered());
        }catch(RuntimeException e){Log.w("VehicleDash","REAR again",e);}
        if(next==RearBack.WAIT){worker.postDelayed(this,RearBack.STEP_MS);return;}
        back=null;if(heard)try{activity.unregisterReceiver(freed);}catch(RuntimeException e){/* gone with the activity */}
        thread.quit();
        if(!mine)return;   // the driver opened one
        final boolean open=next==RearBack.OPEN;note("REAR again: "+(open?"opens":"no, "+(no==null?"-":no))+", "+host.driving()+", +"+(now()-backAt)+" ms");
        ui.post(new Runnable(){public void run(){if(waiting!=RearPip.this)return;waiting=null;if(open)host.again();else host.over();}});
    }};
    /** An uncaught exception anywhere in the app: 4.2 keeps the process, and so the camera, until the driver answers its window. */
    private final Runnable crash=new Runnable(){public void run(){crashed=true;bye();stop("crash",false);if(Thread.currentThread()==thread)free();else await(500);}};
}
