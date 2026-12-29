package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

/**
 * A colour change (테마, the floating window's day / night look) that does not snap: the frame before the change is caught
 * once in a bitmap (begin, then the caller draws the old look into the canvas it returns, then start), and drawn over the
 * new look with its alpha going 255 -> 0 in MS. One bitmap per window, made again only when the size changes (no new
 * allocation per change: GC on 4.2). Off while /sdcard/i30pd_nofade exists (looked at on begin).
 * look() is the one place that notices a change (테마, 모드 테마, 모드 색 = the drive mode's accent, and for the floating window the car's
 * day / night): each window calls it before a frame, so no caller tracks what changed (2026-12-07: 모드 색 and the floating
 * window did not fade, only the settings' theme pick did).
 */
public final class Crossfade {
    public static final long MS=500;
    public static final String OFF_FLAG="i30pd_nofade";
    private Bitmap bmp;private Canvas canvas;private long startAt=-1;
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);

    /** The old frame's alpha t ms after the change: 255 at 0, 0 from MS on (and before 0: a clock step must not stick). */
    public static int alpha(long t){return t<0||t>=MS?0:(int)((255*(MS-t)+MS-1)/MS);}

    /** A canvas to draw the old look into (cleared), or null when off / no size. */
    public Canvas begin(int w,int h){
        if(w<=0||h<=0||off())return null;
        if(bmp==null||bmp.getWidth()!=w||bmp.getHeight()!=h){bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);canvas=new Canvas(bmp);}
        bmp.eraseColor(0);startAt=-1;return canvas;
    }
    /** The old frame is in: fade from now. */
    public void start(long now){if(bmp!=null)startAt=now;}
    /** The old frame, whole, below y (a screen whose face is still being made on its thread: VehicleDash.held). */
    public void over(Canvas c,float y){if(bmp==null)return;paint.setAlpha(255);c.save();c.clipRect(0,y,bmp.getWidth(),bmp.getHeight());c.drawBitmap(bmp,0,0,paint);c.restore();}
    /** Lets its bitmap go, unless a colour change is under way. */
    public void drop(){if(startAt<0&&bmp!=null){bmp.recycle();bmp=null;canvas=null;}}
    public boolean running(long now){return startAt>=0&&alpha(now-startAt)>0;}
    /** Over the new look; true while another frame is wanted. */
    public boolean draw(Canvas c,long now){
        if(startAt<0)return false;
        int a=alpha(now-startAt);
        if(a<=0){startAt=-1;return false;}
        paint.setAlpha(a);c.drawBitmap(bmp,0,0,paint);return true;
    }
    /** Draws the old look into the canvas given (the window's own frame, as before the change). */
    public interface Old{void draw(Canvas c);}
    private boolean seen;private Theme seenTheme,seenChosen,seenShown;private int seenMode,seenAccent;private boolean seenNight;
    /** Before a frame: when the theme, the drive-mode accent or the car's day / night (DayNight.HOLD: B's night look, Look.sync,
     *  on every window) differ from the last call's, old draws once with those put back, and that fades out over the new for MS.
     *  The first call only remembers; w or h 0 (no window) remembers without a fade. True when a fade started (the caller redraws). */
    public boolean look(int w,int h,long now,Old old){
        Theme t=Theme.current(),tc=Theme.chosen(),ts=Theme.shown();int m=Theme.modeCode(),a=Theme.modeAccent();boolean n=DayNight.HOLD.night;
        boolean was=seen;Theme pt=seenTheme,pc=seenChosen,ps=seenShown;int pm=seenMode;boolean pn=seenNight;
        boolean same=t==pt&&a==seenAccent&&n==pn;seen=true;seenTheme=t;seenChosen=tc;seenShown=ts;seenMode=m;seenAccent=a;seenNight=n;
        if(!was||same)return false;
        Canvas bc=begin(w,h);if(bc==null)return false;
        Theme.select(pc.id);Theme.show(ps);Theme.mode(pm);DayNight.HOLD.night=pn;   // the chosen theme, the drive mode's (모드 테마), day / night as they were (the draw's Look.sync takes them)
        try{old.draw(bc);}finally{Theme.select(tc.id);Theme.show(ts);Theme.mode(m);DayNight.HOLD.night=n;}
        start(now);return true;
    }
    private static boolean off(){return new java.io.File("/sdcard/"+OFF_FLAG).exists();}
}
