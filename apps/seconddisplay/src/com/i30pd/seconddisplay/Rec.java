package com.i30pd.seconddisplay;

import android.graphics.Canvas;
import android.graphics.Picture;
import android.os.Build;
import java.lang.reflect.Method;

/** A recording of the car's screen that Board replays each frame: a Picture. On Android 6.0 - 8.1 replaying a Picture on the
 *  GPU makes every bitmap in it anew each time (SkiaCanvasProxy; kept from 9 on), 3 - 20 frames a second on a page of still
 *  layers; there it is a RenderNode, what every View is drawn from, which a frame only refers to (hidden until 10, so by
 *  reflection, as Jetpack Compose's RenderNodeApi23 does). A software canvas (previews, a fade's picture) or a device that
 *  refuses gets the Picture. */
final class Rec{
    private static Method create,start,end,bounds,draw;private static boolean nodes=Build.VERSION.SDK_INT>=23&&Build.VERSION.SDK_INT<=27;
    private final Picture pic=new Picture();private Object node;private boolean noded;
    /** A Picture there too: a RenderNode's text starts on a whole unit of its canvas (HWUI cuts the rest off), which moves
     *  a page's text 1 - 2 px but 야간 upright's large figures 3, and 퍼포먼스's clipped bars end 1 px off. */
    boolean plain;
    private static boolean nodes(){
        if(nodes&&draw==null)try{
            Class<?> n=Class.forName("android.view.RenderNode"),d=Class.forName("android.view.DisplayListCanvas");
            create=n.getMethod("create",String.class,android.view.View.class);start=n.getMethod("start",int.class,int.class);end=n.getMethod("end",d);
            bounds=n.getMethod("setLeftTopRightBottom",int.class,int.class,int.class,int.class);draw=d.getMethod("drawRenderNode",n);
        }catch(Throwable t){refused(t);}
        return nodes;}
    private static void refused(Throwable t){nodes=false;android.util.Log.w(MainActivity.TAG,"RenderNode: "+t);}
    /** Recorded the other way than canvas c takes (nothing yet counts as a Picture): record it again first. */
    boolean stale(Canvas c){return noded!=node(c);}
    private boolean node(Canvas c){return !plain&&c.isHardwareAccelerated()&&nodes();}
    /** The canvas to record on, w x h, for replaying on c. end() in a finally: a recording left open is refused the next time. */
    Canvas begin(int w,int h,Canvas c){
        noded=node(c);
        if(noded)try{if(node==null)node=create.invoke(null,"rec",null);bounds.invoke(node,0,0,w,h);return (Canvas)start.invoke(node,w,h);}
            catch(Throwable t){refused(t);noded=false;}
        return pic.beginRecording(w,h);}
    void end(Canvas rec){
        if(!noded){pic.endRecording();return;}
        try{end.invoke(node,rec);}catch(Throwable t){refused(t);}}
    void draw(Canvas c){
        if(!noded){c.drawPicture(pic);return;}
        try{draw.invoke(c,node);}catch(Throwable t){refused(t);}}
}
