package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

/** 테마 미리보기 (owner 12-10): a small piece of the dashboard in one theme, not the current one - the header strip (logo, the
 *  lit tab as a B pill, the clock, BMW's M stripe), a speed gauge (track, accent arc, red zone), two cells as B faces
 *  (a value with its accent bar, a warning in the theme's danger colour and ring). Drawn on a fixed 400 x 225 board scaled

 *  to fit whatever box it gets (the rest the background), so no size or language clips it; its words are the dashboard's own
 *  English labels. The N palette literals go through Theme.own (the drive mode's accent left out). Plain Java: host-tested. */
public final class ThemeSample {
    public static final float W=400,H=225;
    private static final int BG=0xff040506,HEADER=0xff090b0c,PANEL=0xff101315,TRACK=0xff1d2326,BAR_TRACK=0xff2a343b,
        WHITE=0xffe1edf2,MUTED=0xff91a5ae,ACCENT=0xffa4d9ef,ARC=0xff5bc8f5,RED=0xffff4059;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final RectF r=new RectF();private Theme t;

    /** The sample in the box l..r x t..b (px), centred, as large as fits. */
    public void draw(Canvas c,float l,float top,float rr,float b,Theme th){
        t=th;float k=Math.min((rr-l)/W,(b-top)/H);
        p.setStyle(Paint.Style.FILL);p.setColor(t.own(BG));c.drawRect(l,top,rr,b,p);
        c.save();c.translate(l+(rr-l-W*k)/2,top+(b-top-H*k)/2);c.scale(k,k);c.clipRect(0,0,W,H);
        // the header: strip, its line, logo, two tabs (the first lit), the clock
        fill(c,0,0,W,34,t.own(HEADER));   // B: no line under the strip
        if(t.mStripe){fill(c,0,0,W/3,3,0xff5bc2e7);fill(c,W/3,0,W*2/3,3,0xff1c69d4);fill(c,W*2/3,0,W,3,0xffe22718);}   // not remapped, as PitRenderer's
        {String s=PitRenderer.logoText();float z=15;if(!s.equals("i30 PD")){p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(z);float w=p.measureText(s);if(w>74)z*=74/w;}   // the car's name (owner 12-22), inside the space before the tabs
            text(c,s,12,23,z,t.own(WHITE),true,Paint.Align.LEFT);}
        round(c,92,7,164,29,11,Look.mix(t.own(HEADER),t.own(ACCENT),.22f));text(c,"RACE",128,22,12,t.own(ACCENT),true,Paint.Align.CENTER);   // B: pills, the lit one tinted with the accent
        round(c,170,7,242,29,11,t.own(PANEL));text(c,"GAUGE",206,22,12,t.own(MUTED),true,Paint.Align.CENTER);
        text(c,"12:34",388,23,15,t.own(WHITE),true,Paint.Align.RIGHT);
        // the gauge: 270 degrees, the speed's arc in the accent, the red zone outside the track
        float cx=98,cy=134,rad=62;
        arc(c,cx,cy,rad,135,270,10,t.own(TRACK));arc(c,cx,cy,rad,135,270*0.62f,10,t.own(ARC));arc(c,cx,cy,rad+10,135+270*0.84f,270*0.16f,4,t.own(RED));
        text(c,"87",cx,cy+12,38,t.own(WHITE),true,Paint.Align.CENTER);text(c,"km/h",cx,cy+32,11,t.own(MUTED),false,Paint.Align.CENTER);
        // two cells: a value with its bar, a warning (danger, never remapped; amber's and red's ring)
        cell(c,196,48,388,120);text(c,"BOOST",208,66,11,t.own(MUTED),true,Paint.Align.LEFT);
        float x=text(c,"+0.84",208,100,26,t.own(WHITE),true,Paint.Align.LEFT);text(c,"bar",212+x,100,11,t.own(MUTED),false,Paint.Align.LEFT);
        fill(c,208,108,376,112,t.own(BAR_TRACK));fill(c,208,108,208+168*0.56f,112,t.own(ARC));
        cell(c,196,130,388,202);text(c,"OIL",208,148,11,t.own(MUTED),true,Paint.Align.LEFT);
        x=text(c,"128",208,184,26,t.danger,true,Paint.Align.LEFT);text(c,"°C",212+x,184,11,t.own(MUTED),false,Paint.Align.LEFT);
        if(t.dangerRing){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor("red".equals(t.id)?t.accent:0xffffffff);r.set(197,131,387,201);c.drawRoundRect(r,11,11,p);p.setStyle(Paint.Style.FILL);}
        c.restore();
    }
    private void fill(Canvas c,float l,float top,float rr,float b,int col){p.setStyle(Paint.Style.FILL);p.setColor(col);c.drawRect(l,top,rr,b,p);}
    /** Text; returns its width. */
    private float text(Canvas c,String s,float x,float y,float size,int col,boolean bold,Paint.Align a){
        p.setStyle(Paint.Style.FILL);p.setColor(col);p.setTextSize(size);p.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);p.setTextAlign(a);
        c.drawText(s,x,y,p);p.setTextAlign(Paint.Align.LEFT);return p.measureText(s);
    }
    private void arc(Canvas c,float cx,float cy,float rad,float from,float sweep,float sw,int col){
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(sw);p.setColor(col);r.set(cx-rad,cy-rad,cx+rad,cy+rad);c.drawArc(r,from,sweep,false,p);p.setStyle(Paint.Style.FILL);
    }
    /** B: a rounded face, no edge (the pills, the cells: every theme, as the dashboard's B). */
    private void round(Canvas c,float l,float top,float rr,float b,float rad,int fill){r.set(l,top,rr,b);p.setStyle(Paint.Style.FILL);p.setColor(fill);c.drawRoundRect(r,rad,rad,p);}
    private void cell(Canvas c,float l,float top,float rr,float b){round(c,l,top,rr,b,11,t.own(PANEL));}

}
