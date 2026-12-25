package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

/**
 * The one-line power band (race page's bottom line, the floating window's strip, the 출력·토크 screen's 파워밴드 tab):
 * the rpm bar coloured by the torque this car made at each rpm (PowerCurve), the 95 % torque band as a line under it, the
 * redline, and the rpm now as a white tick. The bar is drawn once into a bitmap (again when the curve, the size or the theme
 * changes, at most every 500 ms while the curve grows); a frame adds the tick.
 */
final class PowerBand {
    static final int TRACK=0xff10181d,CELL=0xff17212a,FG=0xffe9eef1,RED=0xffff3b30;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap bmp;private String key="";private long at=Long.MIN_VALUE/2;

    /** Torque-coloured bins of tq (peak = its highest) across l..r2 at rpm 1000..rpmMax; shared with the 파워밴드 tab. A bin is as
     *  strong as its torque and as sure as its full-load samples (PowerCurve.cnt / CONF_N): one pull through it is still faint.
     *  (Before 12-02 the mix ran the wrong way round: the peak was drawn darkest.) */
    static void bars(Canvas c,Paint p,float l,float y,float r2,float h,float[] tq,float peak,int acc,float rpmMax){
        if(peak<=0)return;int[] n=PowerCurve.shared().cnt;
        for(int i=0;i<PowerCurve.N;i++){float rpm=PowerCurve.LO+i*PowerCurve.STEP;if(rpm+PowerCurve.STEP>rpmMax)break;if(tq[i]<=0)continue;
            float f=Math.max(0,Math.min(1,tq[i]/peak)),sure=Math.min(1,n[i]/(float)PowerCurve.CONF_N);
            float x0=l+(rpm-1000)/(rpmMax-1000)*(r2-l),x1=l+(rpm+PowerCurve.STEP-1000)/(rpmMax-1000)*(r2-l);
            p.setStyle(Paint.Style.FILL);p.setColor(Theme.current().map(ClusterKit.mix(acc,TRACK,(float)Math.pow(f,3.2)*sure)));c.drawRect(x0,y,x1+.5f,y+h,p);}
    }
    static float rpmMax(float redline){return (float)(Math.ceil((redline+300)/1000f)*1000);}
    static int accent(){int m=Theme.modeAccent();return m!=0?0xff000000|m:Theme.current().accent;}

    /** Draws the band in x,y,w,h (the tick may stand 3 px above and below it). Nothing learned yet = an empty track. */
    void draw(Canvas c,float x,float y,float w,float h,float rpm,float redline,long now){
        PowerCurve pc=PowerCurve.shared();int acc=accent();boolean red=redline%100==0;float mx=red?rpmMax(redline):redline-1;   // not a round 100: not known, just past the scale (VehicleProfile.none)
        String k=pc.version+"/"+pc.confVersion+"/"+acc+"/"+Theme.current().id+"/"+(int)w+"x"+(int)h+"/"+(int)redline;
        boolean size=bmp==null||bmp.isRecycled()||bmp.getWidth()!=(int)w||bmp.getHeight()!=(int)h;
        if(size||!k.equals(key)&&now-at>=500){
            if(size){if(bmp!=null&&!bmp.isRecycled())bmp.recycle();bmp=Bitmap.createBitmap((int)w,(int)h,Bitmap.Config.ARGB_8888);}
            Canvas m=new Canvas(bmp);p.setStyle(Paint.Style.FILL);p.setColor(Theme.current().map(CELL));m.drawRect(0,0,w,h,p);
            float[] tq=PowerCurve.smooth(pc.tq);bars(m,p,0,0,w,h,tq,PowerCurve.peak(tq)[0],acc,mx);
            p.setColor(Theme.current().map(RED));if(red)m.drawRect((redline-1000)/(mx-1000)*w,0,w,2,p);
            key=k;at=now;}
        c.drawBitmap(bmp,x,y,null);
        if(!Float.isNaN(rpm)&&rpm>=1000&&rpm<=mx){float cx=x+(rpm-1000)/(mx-1000)*w;p.setStyle(Paint.Style.FILL);p.setColor(Theme.current().map(FG));c.drawRect(cx-1.5f,y-3,cx+1.5f,y+h+3,p);}
    }
    // ---- 설정 → 주행 모드 → RPM 바에 토크 농담 (default off): the RPM bars of other screens shaded by the learned torque ----
    /** On: F1, 퍼포먼스, 쇼, 클래식, 랠리, 야간, 서킷, 신스웨이브 and RPM (타코) shade their bar (PowerCurve.Shade) once enough is learned. */
    public static volatile boolean onBars;
    /** How far an unlit cell leans toward the bar's colour at full torque: the map shows on the track, the lit part stays the rpm. */
    static final float TINT=.28f;
    /** The shade for the RPM bars, or null: the option is off or under SHOW_AT is learned, and the bar draws as it always did. */
    static PowerCurve.Shade active(float redline){if(!onBars)return null;PowerCurve.Shade s=PowerCurve.shared().shade(redline);return s.shown?s:null;}
    /** "학습 N %" while the curve (PowerCurve.learned, the 파워밴드 tab's %) is under 100 %, else null: the curve screens say how far it is. */
    static String learning(float redline){int n=PowerCurve.shared().shade(redline).pct;return n<100?com.veloster.i18n.UiText.t("학습")+" "+n+" %":null;}
    /** The RPM bars' line: "토크 농담 학습 N %" while 토크 농담 is on and under 100 % (under 30 % the bar is plain: this says why), else null. */
    static String barsNote(float redline){if(!onBars)return null;int n=PowerCurve.shared().shade(redline).pct;return n<100?com.veloster.i18n.UiText.t("토크 농담 학습")+" "+n+" %":null;}
    /** A lit cell at rpm: col, faded toward bg where this engine makes less torque. */
    static int lit(PowerCurve.Shade s,float rpm,int col,int bg){float f=s.lit(rpm);return f>=1?col:ClusterKit.mix(col,bg,f);}
    /** An unlit cell at rpm: track, leaning toward col where the torque is strong. */
    static int unlit(PowerCurve.Shade s,float rpm,int track,int col){float g=s.tint(rpm)*TINT;return g<=0?track:ClusterKit.mix(col,track,g);}
    /** A plain straight bar (0..hi rpm across x0..x1) drawn shaded: the lit and the unlit look are two bitmaps made when the shade,
     *  the size or the colours change; a frame draws the unlit one and the lit one up to rpm (two bitmaps). Past the redline the
     *  screen's own red and red track, unshaded. Colours come already themed. */
    static final class Strip {
        private Bitmap on,off;private PowerCurve.Shade at;private String key="";
        private final Paint p=new Paint(0);private final android.graphics.Rect src=new android.graphics.Rect();private final android.graphics.RectF dst=new android.graphics.RectF();
        void draw(Canvas c,PowerCurve.Shade s,float x0,float y0,float x1,float y1,float hi,float rpm,float redline,int col,int track,int red,int redTrack){
            int w=Math.max(1,Math.round(x1-x0)),h=Math.max(1,Math.round(y1-y0));
            String k=w+"x"+h+"/"+hi+"/"+redline+"/"+col+"/"+track+"/"+red+"/"+redTrack;
            if(s!=at||!k.equals(key)||on==null||on.isRecycled()||off==null||off.isRecycled()){
                trim();on=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);off=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                run(new Canvas(on),s,w,h,hi,redline,true,col,track,red);run(new Canvas(off),s,w,h,hi,redline,false,col,track,redTrack);at=s;key=k;}
            c.drawBitmap(off,x0,y0,null);
            if(Float.isNaN(rpm)||rpm<=0)return;
            int xr=Math.round(w*Math.min(1,rpm/hi));if(xr<=0)return;
            src.set(0,0,xr,h);dst.set(x0,y0,x0+xr,y0+h);c.drawBitmap(on,src,dst,null);
        }
        /** One pass over the columns, one rect per run of the same colour. */
        private void run(Canvas m,PowerCurve.Shade s,int w,int h,float hi,float redline,boolean lit,int col,int track,int red){
            p.setStyle(Paint.Style.FILL);int from=0,cur=0;
            for(int x=0;x<=w;x++){int k=0;
                if(x<w){float r=(x+.5f)/w*hi;k=r>=redline?red:lit?PowerBand.lit(s,r,col,track):unlit(s,r,track,col);}
                if(x==0)cur=k;else if(x==w||k!=cur){p.setColor(cur);m.drawRect(from,0,x,h,p);from=x;cur=k;}}
        }
        void trim(){if(on!=null&&!on.isRecycled())on.recycle();if(off!=null&&!off.isRecycled())off.recycle();on=off=null;at=null;key="";}
    }
    /** Frees the bitmap (the screen is left, the window is gone). */
    void trim(){if(bmp!=null&&!bmp.isRecycled())bmp.recycle();bmp=null;key="";}
}
