package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import com.veloster.i18n.UiText;

/** 폰 세로 시간 그래프 (owner 12-15, 시안 P3 "같은 시간축 쌓기"): values over one time window, one strip each in one panel,
 *  their quarter lines in line, the time ticks once at the bottom. A strip: its name, the window's lowest ~ highest, the value
 *  now; its line from the phone's own history (Telemetry.history, as GraphRenderer.card), segments with drawLines. The 그래프
 *  page (PhoneCards) and the 세로 placements' strip pieces (Pages.strips: 부스트 그래프, 출력·토크, 에코, 드래그) draw it. Phone px. */
public final class TimeStack {
    private static final int PANEL=0xff101920,EDGE=0xff1f2a31,GRID=0xff293943,WHITE=0xffe1edf2,MUTED=0xff8299a4,ZERO=0xff49616c;
    /** A page with a palette of its own (Shapes.ink): that colour for the lines and figures, dark shades of it for the panel; 0: the theme's. */
    public int ink;
    private int T(int c){return ink==0?Theme.current().map(c):Look.mix(0xff000000,ink,c==PANEL?.05f:c==EDGE?.22f:c==GRID?.13f:c==ZERO?.3f:c==MUTED?.6f:1);}
    private final Paint p=new Paint(3);private final RectF r=new RectF();private float[] seg=new float[1024];
    /** The last draw's strips, {left, top, right, bottom} px each (the 그래프 page: hold one to change it). */
    public final java.util.ArrayList<float[]> rects=new java.util.ArrayList<float[]>();
    private float[] rect(int i){while(rects.size()<=i)rects.add(new float[4]);return rects.get(i);}
    /** The window's ticks: left, middle, now. */
    static String[] ticks(long window){
        if(window>=300000)return new String[]{"−5분","−2분30초","지금"};
        if(window>=120000)return new String[]{"−2분","−1분","지금"};
        if(window>=60000)return new String[]{"−1분","−30초","지금"};
        if(window>=30000)return new String[]{"−30초","−15초","지금"};
        return new String[]{"−10초","−5초","지금"};
    }
    private void text(Canvas c,String s,float x,float y,float size,int color,Paint.Align al,Typeface f){
        p.setStyle(Paint.Style.FILL);p.setTypeface(f);p.setTextSize(size);p.setTextAlign(Paint.Align.LEFT);p.setColor(color);
        float w=al==Paint.Align.LEFT?0:NumText.width(s,p);NumText.draw(c,s,al==Paint.Align.CENTER?x-w/2:x-w,y,p);}
    private float width(String s,float size,Typeface f){p.setTypeface(f);p.setTextSize(size);return NumText.width(s,p);}
    private void line(Canvas c,float x,float y,float x2,float y2,float w,int color){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setColor(color);c.drawLine(x,y,x2,y2,p);p.setStyle(Paint.Style.FILL);}
    private static Typeface num(){Typeface f=LambdaCluster.FACE_BOLD;return f!=null?f:Typeface.DEFAULT_BOLD;}

    /** n strips of sig over l..rr x t..b (one panel), the last window ms; dp: phone px per dp. */
    public void draw(Canvas c,float l,float t,float rr,float b,int[] sig,int n,long window,Telemetry model,long now,float dp){
        dp*=Math.max(1,(rr-l)/dp/400);   // wider than a phone upright (a tablet): the text as much larger, as the rest of the page
        int acc=Theme.current().accent;
        r.set(l,t,rr,b);p.setStyle(Paint.Style.FILL);p.setColor(T(PANEL));c.drawRoundRect(r,5*dp,5*dp,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(T(EDGE));c.drawRoundRect(r,5*dp,5*dp,p);p.setStyle(Paint.Style.FILL);
        float tk=20*dp,sh=(b-t-tk)/Math.max(1,n),pl=l+10*dp,pr=rr-10*dp;
        for(int i=0;i<n;i++){float y=t+i*sh;if(i>0)line(c,l+8*dp,y,rr-8*dp,y,dp*.8f,T(EDGE));
            strip(c,sig[i],pl,y,pr,y+sh,window,model,now,dp,acc);
            float[] q=rect(i);q[0]=l;q[1]=y;q[2]=rr;q[3]=i==n-1?b:y+sh;}
        while(rects.size()>n)rects.remove(rects.size()-1);
        String[] tx=ticks(window);int mut=T(MUTED);
        text(c,UiText.t(tx[0]),pl,b-6*dp,10*dp,mut,Paint.Align.LEFT,Typeface.DEFAULT);text(c,UiText.t(tx[1]),(pl+pr)/2,b-6*dp,10*dp,mut,Paint.Align.CENTER,Typeface.DEFAULT);
        text(c,UiText.t(tx[2]),pr,b-6*dp,10*dp,mut,Paint.Align.RIGHT,Typeface.DEFAULT);
    }
    private void strip(Canvas c,int sig,float pl,float t,float pr,float b,long window,Telemetry model,long now,float dp,int acc){
        String name=UiText.t(Telemetry.name(sig)),unit=Telemetry.UNITS[sig];int mut=T(MUTED);
        text(c,name,pl,t+18*dp,12*dp,T(acc),Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
        Telemetry.Sample cur=model.sample(sig,now);String v=cur.valid?GraphSpan.number(sig,Telemetry.displayValue(sig,cur.value)):"—";
        float uw=unit.isEmpty()?0:width(unit,11*dp,Typeface.DEFAULT)+4*dp;
        text(c,v,pr-uw,t+20*dp,15*dp,T(WHITE),Paint.Align.RIGHT,num());if(uw>0)text(c,unit,pr,t+20*dp,11*dp,mut,Paint.Align.RIGHT,Typeface.DEFAULT);
        Telemetry.Series s=model.history(sig,now,window);
        float lo=Float.POSITIVE_INFINITY,hi=Float.NEGATIVE_INFINITY;
        for(int i=0;i<s.size();i++)if(s.valid[i]){float x=Telemetry.displayValue(sig,s.values[i]);lo=Math.min(lo,x);hi=Math.max(hi,x);}
        if(lo!=Float.POSITIVE_INFINITY){   // the window's own lowest ~ highest, after the name (owner: a graph shows its min and max)
            float nx=pl+width(name,12*dp,Typeface.DEFAULT_BOLD)+6*dp,room=pr-uw-width(v,15*dp,num())-8*dp-nx;
            String mm=GraphSpan.number(sig,lo)+" ~ "+GraphSpan.number(sig,hi);if(width(mm,10*dp,num())<=room)text(c,mm,nx,t+18*dp,10*dp,mut,Paint.Align.LEFT,num());}
        if(lo==Float.POSITIVE_INFINITY){lo=GaugeRenderer.min(sig,unit);hi=GaugeRenderer.max(sig,unit);}
        else{if(sig==Telemetry.STEERING||sig==11||sig==12){lo=Math.min(lo,0);hi=Math.max(hi,0);}float pad=Math.max(sig==0?50:sig==Telemetry.BOOST?0.05f:1,(hi-lo)*0.12f);lo-=pad;hi+=pad;}
        float top=t+26*dp,bot=b-6*dp;if(bot-top<8*dp)return;
        int grid=T(GRID);
        for(int i=0;i<=2;i++){float y=top+(bot-top)*i/2;line(c,pl,y,pr,y,dp*.5f,grid);}
        for(int i=1;i<4;i++){float x=pl+(pr-pl)*i/4;line(c,x,top,x,bot,dp*.5f,grid);}   // quarter lines, the same in every strip
        if(lo<0&&hi>0){float y=bot-(0-lo)/(hi-lo)*(bot-top);line(c,pl,y,pr,y,dp*.8f,T(ZERO));}
        int segs=0;boolean on=false;long prev=0;float px=0,py=0;
        int saved=c.save();c.clipRect(pl-3*dp,top-3*dp,pr+3*dp,bot+3*dp);
        for(int i=0;i<s.size();i++){
            if(!s.valid[i]){on=false;continue;}
            float x=pr-(now-s.times[i])*(pr-pl)/window,y=bot-(Telemetry.displayValue(sig,s.values[i])-lo)/(hi-lo)*(bot-top);
            if(on&&!s.breakBefore[i]&&s.times[i]-prev<=2000){if(segs*4+4>seg.length)seg=java.util.Arrays.copyOf(seg,seg.length*2);
                seg[segs*4]=px;seg[segs*4+1]=py;seg[segs*4+2]=x;seg[segs*4+3]=y;segs++;}
            px=x;py=y;on=true;prev=s.times[i];}
        p.setStyle(Paint.Style.STROKE);p.setColor(T(acc));p.setStrokeWidth(1.6f*dp);p.setStrokeCap(Paint.Cap.ROUND);
        if(segs>0)c.drawLines(seg,0,segs*4,p);
        p.setStrokeCap(Paint.Cap.BUTT);p.setStyle(Paint.Style.FILL);
        if(on&&now-prev<=2500)c.drawCircle(px,py,3*dp,p);   // the value now, at the right edge
        c.restoreToCount(saved);
    }
    /** The strip under (x, y) of the last draw, or -1. */
    public int hit(float x,float y){for(int i=0;i<rects.size();i++){float[] q=rects.get(i);if(x>=q[0]&&x<q[2]&&y>=q[1]&&y<q[3])return i;}return -1;}
}
