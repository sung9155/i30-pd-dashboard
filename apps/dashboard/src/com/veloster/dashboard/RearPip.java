package com.veloster.dashboard;

import android.app.Activity;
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
import com.veloster.diagnostics.ErrorLog;
import com.veloster.i18n.UiText;
import com.veloster.vehicle.Look;

/**
 * 후방 보기 (upstream RearPip 679fa54c .. 2144cb42): the rear camera's picture in a small window inside the dashboard. Its frames
 * are not kept or sent; the parking lines are in the camera's own picture. Everything here exists only while the window is up.
 *
 * The camera is the stock reverse view's: RearGate says when ours may have it, and every way out ends in free(). Three threads, so
 * that none waiting stops the way out: "vn-rear" alone opens and frees the camera; "vn-rear-guard" asks the gate every 40 ms, also
 * while an open is still running, and ends the process when the camera is not back in time; the UI thread watches the picture, what
 * covers it, and the guard; it also looks now and then whether the frames hold a picture at all (RearSignal: a small label, nothing
 * else; its numbers go to the log and FILE, written on a thread of its own). The stock events (VehicleDataClient) come in through give().
 */
public final class RearPip implements TextureView.SurfaceTextureListener {
    public interface Host{
        /** What our own signals say (RearGate, no stock service asked). Any thread. */
        String blocked(RearGate.Stock stock);
        /** Another page, the settings or the list is over the window's place. UI thread. */
        boolean covered();
        /** Speed and lever for the log. */
        String driving();
        void say(String text);
        void released();
    }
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
    /** The dashboard lost the focus, or the back key: true when there was a window to close. */
    static boolean shut(String why){RearPip p=up;if(p==null||p.stopping)return false;p.close(why);return true;}
    static boolean isOpen(){RearPip p=up;return p!=null&&!p.stopping;}
    /** RearGate with the events above; stock null: only what is here already. */
    public static String blocked(RearGate.Stock stock,int view,float kmh,char lever){
        long at=stockAt,ago=at==0?-1:SystemClock.elapsedRealtime()-at;
        return stock==null?RearGate.blocked(RearGate.MOVING,view,gear,ago,kmh,lever):RearGate.blocked(RearGate.MOVING,stock,view,gear,ago,kmh,lever);
    }
    /** CarPlayDest with the same events. */
    public static String carplay(int dipo,RearGate.Stock stock,int view,float kmh,char lever){
        long at=stockAt;return CarPlayDest.blocked(dipo,stock,view,gear,at==0?-1:SystemClock.elapsedRealtime()-at,kmh,lever);}
    private static final String FAILED="후방 영상 없음";
    /** In the navi storage's i30dashboard folder: what REAR lines said, with the time. FILE, then OLD, MAX_B each. */
    static final String FILE="rear_view.log",OLD="rear_view.1.log";private static final int MAX_B=256*1024;
    /** TEST rear (a bench unit): the picture taken for one colour, -1 the camera's own. */
    public static volatile int fake=-1;

    private final Activity activity;private final Host host;private final FrameLayout parent,panel;private final TextureView video;
    private final TextView status,size,none;private final Handler ui=new Handler(),worker;private final HandlerThread thread=new HandlerThread("vn-rear",android.os.Process.THREAD_PRIORITY_DISPLAY);
    private final int slop;private final RearBox box;private final long started=now(),key;
    private long frame;private SurfaceTexture texture;                       // UI thread
    private final RearSignal signal=new RearSignal();private Bitmap small;private int[] px;private long lookAt,saidAt;private double slowest;private View cover;   // UI thread
    private RearStock stock;private volatile Camera camera;                 // vn-rear
    /** From just before Camera.open until the release came back. */
    private volatile boolean held;
    private volatile long opening,stopAt,beat;private volatile boolean stopping;private volatile String why;

    private static long now(){return SystemClock.elapsedRealtime();}
    /** pressed: the ☆ or MODE press it opens for, 0 none (the log only). */
    public RearPip(Activity a,Host h,long pressed){
        activity=a;host=h;key=pressed;parent=(FrameLayout)a.findViewById(android.R.id.content);
        if(!parent.isHardwareAccelerated()||parent.getWidth()==0||parent.getHeight()==0)throw new IllegalStateException("no texture");
        slop=ViewConfiguration.get(a).getScaledTouchSlop();box=new RearBox(parent.getWidth(),parent.getHeight());box.restore(prefs().getString(BOX,null));
        panel=new FrameLayout(a);GradientDrawable bg=new GradientDrawable();bg.setColor(Look.S1);bg.setCornerRadius(box.bar*.3f);bg.setStroke(box.border,Look.LINE);panel.setBackgroundDrawable(bg);
        video=new TextureView(a);video.setSurfaceTextureListener(this);panel.addView(video,contents());
        status=label(UiText.t("여는 중…"),.36f,Look.TEXT2);status.setBackgroundColor(Look.S1);panel.addView(status,contents());
        none=label(UiText.t("영상 신호 없음"),.36f,Look.TEXT);none.setBackgroundColor(Look.S1);none.setPadding(box.bar/4,box.bar/12,box.bar/4,box.bar/12);none.setVisibility(View.GONE);
        FrameLayout.LayoutParams at=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);at.bottomMargin=box.bar/6;panel.addView(none,at);
        TextView title=label(UiText.t("후방 보기"),.42f,Look.TEXT);title.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);title.setPadding(box.bar/3,0,0,0);
        panel.addView(title,new FrameLayout.LayoutParams(-1,box.bar));
        size=label(box.sizeLabel(),.36f,Look.TEXT2);panel.addView(size,new FrameLayout.LayoutParams(-1,box.bar));
        TextView x=label("×",.72f,Look.TEXT);x.setContentDescription(UiText.t("닫기"));
        View.OnClickListener close=new View.OnClickListener(){public void onClick(View v){close("tap");}};
        x.setOnClickListener(close);panel.setOnClickListener(close);panel.addView(x,new FrameLayout.LayoutParams(box.bar+8,box.bar,Gravity.RIGHT));
        panel.setOnTouchListener(gesture);panel.setAlpha(.01f);   // seen once the gate let it through (a TextureView not drawn gets no texture)
        thread.start();worker=new Handler(thread.getLooper());up=this;
        parent.addView(panel,position());ui.post(watch);
    }
    /** The window's last size and place (RearBox.save), for the next one. */
    private static final String BOX="rear_box";
    private android.content.SharedPreferences prefs(){return activity.getSharedPreferences("pit_vehicle_ui",0);}
    private void keep(){prefs().edit().putString(BOX,box.save()).apply();}
    private TextView label(String text,float k,int color){TextView v=new TextView(activity);v.setTextSize(TypedValue.COMPLEX_UNIT_PX,box.bar*k);v.setGravity(Gravity.CENTER);v.setTextColor(color);v.setText(text);return v;}
    private FrameLayout.LayoutParams contents(){FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-1,-1);p.setMargins(box.border,box.bar,box.border,box.border);return p;}
    private FrameLayout.LayoutParams position(){FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(box.width,box.height,Gravity.TOP|Gravity.LEFT);p.leftMargin=box.x;p.topMargin=box.y;return p;}
    /** The header button again: small, middle, large, small. The camera stays open. */
    public void nextSize(){if(stopping)return;box.nextSize();size.setText(box.sizeLabel());panel.setLayoutParams(position());keep();}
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
        else{look(t);ui.postDelayed(this,80);}
    }};
    /** UI thread, RearSignal.EVERY_MS or more apart: a W x H copy of what the window shows. The camera and the way out are not touched. */
    private void look(long t){
        if(frame==0||t<lookAt)return;
        double ms;boolean changed;
        try{
            if(small==null){small=Bitmap.createBitmap(RearSignal.W,RearSignal.H,Bitmap.Config.ARGB_8888);px=new int[RearSignal.W*RearSignal.H];}
            small.eraseColor(0x80402010);raw();int blank=px[0];long n=System.nanoTime();video.getBitmap(small);raw();
            int f=fake;cover(f);if(f!=-1)java.util.Arrays.fill(px,f<<16|f&0xff00|f>>16);
            changed=signal.look(px,blank,t);ms=(System.nanoTime()-n)/1e6;
        }catch(RuntimeException e){lookAt=Long.MAX_VALUE;Log.w("VehicleDash","REAR picture not read",e);return;}
        lookAt=RearSignal.next(now(),ms);slowest=Math.max(slowest,ms);
        if(changed)none.setVisibility(signal.lost?View.VISIBLE:View.GONE);
        if(!changed&&saidAt!=0&&t-saidAt<RearSignal.LOG_MS)return;
        saidAt=t;note("REAR picture "+signal+", "+host.driving()+String.format(java.util.Locale.US,", look %.1f ms",slowest));slowest=0;
    }
    private void raw(){small.copyPixelsToBuffer(java.nio.IntBuffer.wrap(px));}
    private void cover(int f){
        if(f==-1){if(cover!=null){panel.removeView(cover);cover=null;}return;}
        if(cover==null){cover=new View(activity);panel.addView(cover,1,contents());}cover.setBackgroundColor(0xff000000|f);}
    /** Any thread: the log, and FILE without waiting for it. */
    private static void note(final String s){
        Log.i("VehicleDash",s);final long at=System.currentTimeMillis();
        try{android.os.AsyncTask.SERIAL_EXECUTOR.execute(new Runnable(){public void run(){
            try{
                java.io.File dir=new java.io.File(android.os.Environment.getExternalStorageDirectory(),"i30dashboard"),f=new java.io.File(dir,FILE),old=new java.io.File(dir,OLD);dir.mkdirs();
                if(f.length()>MAX_B){old.delete();f.renameTo(old);}
                java.io.FileWriter w=new java.io.FileWriter(f,true);
                try{w.write(new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS",java.util.Locale.US).format(new java.util.Date(at))+" "+s+"\n");}finally{w.close();}
            }catch(java.io.IOException e){Log.w("VehicleDash","REAR file: "+e);}
        }});}catch(java.util.concurrent.RejectedExecutionException e){/* the log has it */}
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
            if(no!=null){stop(no,true);return;}
            Camera.CameraInfo i=new Camera.CameraInfo();
            if(Camera.getNumberOfCameras()<1){stop(FAILED,true);return;}
            Camera.getCameraInfo(0,i);if(i.facing!=Camera.CameraInfo.CAMERA_FACING_BACK){stop(FAILED,true);return;}
            ui.post(new Runnable(){public void run(){if(!stopping)panel.setAlpha(1);}});
            synchronized(this){if(stopping)return;opening=beat=now();held=true;}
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
        while(held){
            long t=now(),s=stopAt,o=opening;
            if(s!=0&&t-s>RearGate.RELEASE_MS||s==0&&o!=0&&t-o>RearGate.OPEN_MS){
                end();return;}
            if(s==0){String no;try{no=host.blocked(stock.read());}catch(RuntimeException e){no=RearGate.UNREAD;}beat=now();if(no!=null)stop(no,true);}
            SystemClock.sleep(s==0?40:10);
        }
    }};
    private void end(){
        Log.e("VehicleDash","REAR camera not back, ending the app: "+(why==null?"open "+(now()-opening)+" ms":why+" "+(now()-stopAt)+" ms"));
        android.os.Process.killProcess(android.os.Process.myPid());}
    public void close(String reason){
        if(!stopping){
            if("focus".equals(reason)||"pause".equals(reason)||"covered".equals(reason)&&!activity.hasWindowFocus()){if(key!=0&&frame==0)KEY.again(key);}
            else if("tap".equals(reason)||"back".equals(reason)||"covered".equals(reason))KEY.stay();}
        stop(reason,false);}
    /** Leaving the dashboard: waits for the camera to be back (Android 4.2 slows the threads of an app that is behind). */
    public void closeNow(String reason){close(reason);await(RearGate.RELEASE_MS);}
    private void await(long ms){for(long end=now()+ms;held&&now()<end;)SystemClock.sleep(5);}
    /** Any thread, once. tell: the reason is shown (the driver did not ask for this close). */
    private void stop(final String reason,final boolean tell){
        synchronized(this){if(stopping)return;stopping=true;why=reason;stopAt=now();}
        worker.postAtFrontOfQueue(new Runnable(){public void run(){free();}});   // first: the camera
        ui.postAtFrontOfQueue(new Runnable(){public void run(){ui.removeCallbacks(watch);panel.setVisibility(View.INVISIBLE);if(tell&&!activity.isFinishing()&&activity.hasWindowFocus())host.say(UiText.t(reason));}});
        ui.postDelayed(new Runnable(){public void run(){if(held)end();}},RearGate.RELEASE_MS+300);   // should the guard itself hang (a stock service that does not answer)
    }
    /** vn-rear, once, behind whatever open() was doing. Said after the release, not before. */
    private void free(){
        Camera c=camera;camera=null;boolean had=held;
        if(c!=null){try{c.setErrorCallback(null);c.stopPreview();}catch(RuntimeException e){/* the release does it */}try{c.release();}catch(RuntimeException e){Log.w("VehicleDash","REAR release",e);}}
        held=false;if(ErrorLog.onCrash==crash)ErrorLog.onCrash=null;if(up==this)up=null;
        if(had)note("REAR released +"+(now()-stopAt)+" ms: "+why+(why==RearGate.REVERSE?" (stock "+stock.detected()+", now "+now()+")":""));
        else note("REAR not opened: "+why);
        thread.quit();
        ui.post(new Runnable(){public void run(){video.setSurfaceTextureListener(null);if(texture!=null&&!video.isAvailable())texture.release();parent.removeView(panel);texture=null;host.released();}});
    }
    /** An uncaught exception anywhere in the app: 4.2 keeps the process, and so the camera, until the driver answers its window. */
    private final Runnable crash=new Runnable(){public void run(){stop("crash",false);if(Thread.currentThread()==thread)free();else await(500);}};
}
