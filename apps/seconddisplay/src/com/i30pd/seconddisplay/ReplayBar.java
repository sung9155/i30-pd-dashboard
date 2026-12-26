package com.i30pd.seconddisplay;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import com.veloster.vehicle.PitRenderer;
import com.veloster.vehicle.Theme;

/** 재생 바 (owner 12-10): over the page's foot while a recording plays: ▶/❚❚, the speed (a tap: the next of 0.5 1 2 4 8),
 *  엔진음 (ReplaySound, on / off), the track (drag or tap: that moment, shown while dragging, played from where it lets go),
 *  where it is / how long, the time it was then and the file's size (under the track on a narrow phone). Hides 4 s after the last touch while playing (as the
 *  page dots fade); a touch anywhere brings it back; paused, it stays. Nothing allocated while drawing (docs/ENGINE_UI_RULES.md
 *  3-4; the size's text once a file). The demo drive the same (owner 12-10): its 4-minute loop the track, 데모 주행 where
 *  the time then and the size go. UI thread only. */
final class ReplayBar {
    static final long SHOW_MS=4000,FADE_MS=300;
    static final float[] SPEEDS={0.5f,1,2,4,8};private static final String[] SPEED_TXT={"0.5×","1×","2×","4×","8×"};
    private final MainActivity a;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final RectF r=new RectF();private final Path tri=new Path();
    private final char[] left=new char[32],right=new char[48];
    private long shownAt;private java.io.File file;private String size="";private java.util.TimeZone tz=java.util.TimeZone.getDefault();
    /** A finger on: 0 none, 1 ▶/❚❚, 2 speed, 3 the track, 4 엔진음; the moment dragged to. */
    private int down;private long dragMs;
    /** Where it is, px (set when drawn): panel, the buttons' right edges, the track's ends. */
    private float x0,y0,x1,y1,bPlay,bSpeed,bSound,tx0,tx1,dp=1;
    ReplayBar(MainActivity a){this.a=a;}
    /** A message (MainActivity.toast) while the bar shows: drawn just over it, as long as a long toast. The system toast sat
     *  on the bar's times (12-16, "연결 끊김 · 전송 안 됨"); setGravity does nothing to a text toast from Android 11. */
    private String said;private long saidAt;
    void say(String s,long now){said=s;saidAt=now;shownAt=now;}

    /** A file played, or the demo. */
    private boolean on(){return a.replayFile!=null;}
    /** The panel's top, px (0 until first drawn): 내 차 keeps its test buttons above it (Board). */
    float top(){return y0;}
    float alpha(long now){
        if(!on())return 0;
        if(a.replayPaused||down!=0)return 1;
        long gone=now-shownAt-SHOW_MS;return gone<=0?1:Math.max(0,1-gone/(float)FADE_MS);
    }
    /** Showing or fading: the board keeps drawing. */
    boolean busy(long now){return on()&&(down!=0||now-shownAt<SHOW_MS+FADE_MS);}

    void draw(Canvas c,int w,int h,float dp,long now){
        java.io.File f=a.replayFile;if(f!=file){file=f;shownAt=now;tz=java.util.TimeZone.getDefault();size=f!=null&&f!=MainActivity.DEMO?Recorder.size(f.length()):"";}   // a new file: shown at once
        this.dp=dp;float al=alpha(now);if(al<=0)return;
        Theme th=Theme.current();int A=Math.round(255*al)<<24;boolean ko="ko".equals(com.veloster.i18n.UiText.language());
        float side=8*dp,maxW=720*dp,bw=52*dp;x0=Math.max(side,(w-maxW)/2);x1=w-x0;bPlay=x0+bw;bSpeed=bPlay+bw;bSound=bSpeed+bw;tx0=bSound+10*dp;tx1=x1-18*dp;
        // the texts first: where it is / how long over the track; the time then · the size beside it, or (a narrow phone) on
        // a row under the track, the panel taller
        ReplaySeek ix=a.replayIdx;long at=down==3||a.replaySeek.get()>=0?dragMs:a.replayAt;boolean idx=ix!=null&&ix.n>0;int nl=0,nc=0,nr=0;
        p.setTextSize(13*dp);
        if(idx){at=Math.max(ix.first,Math.min(ix.last,at));nl=ReplaySeek.pos(left,0,at-ix.first,ix.last-ix.first);
            if(f==MainActivity.DEMO){String dn=ko?"데모 주행":"Demo drive";dn.getChars(0,dn.length(),right,0);nc=nr=dn.length();}   // no time then, no file
            else{nc=nr=ReplaySeek.clock(right,0,at,tz.getOffset(at),a.cfg.clock12,ko);}
            if(size.length()>0&&nc+3+size.length()<=right.length){right[nr++]=' ';right[nr++]='·';right[nr++]=' ';size.getChars(0,size.length(),right,nr);nr+=size.length();}}
        float wl=idx?p.measureText(left,0,nl):0,wr=idx?p.measureText(right,0,nr):0;boolean under=idx&&wl+wr+16*dp>tx1-tx0;
        if(under&&wr>tx1-tx0){nr=nc;wr=p.measureText(right,0,nr);}   // too wide even alone: the size gives way
        y1=h-side;y0=y1-(under?84:64)*dp;
        p.setStyle(Paint.Style.FILL);p.setColor(A|th.map(PitRenderer.BG)&0xffffff);r.set(x0,y0,x1,y1);c.drawRoundRect(r,12*dp,12*dp,p);   // solid: a tile's text under it showed through
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f*dp);p.setColor(A|th.map(PitRenderer.LINE)&0xffffff);c.drawRoundRect(r,12*dp,12*dp,p);p.setStyle(Paint.Style.FILL);
        int fg=A|th.map(PitRenderer.WHITE)&0xffffff,mute=A|th.map(PitRenderer.MUTED)&0xffffff,blue=A|th.map(PitRenderer.BLUE)&0xffffff;
        // ▶ (paused) or ❚❚ (playing)
        float cx=(x0+bPlay)/2,cy=(y0+y1)/2,s=11*dp;p.setColor(fg);
        if(a.replayPaused){tri.reset();tri.moveTo(cx-s*0.75f,cy-s);tri.lineTo(cx+s,cy);tri.lineTo(cx-s*0.75f,cy+s);tri.close();c.drawPath(tri,p);}
        else{c.drawRect(cx-s*0.8f,cy-s,cx-s*0.25f,cy+s,p);c.drawRect(cx+s*0.25f,cy-s,cx+s*0.8f,cy+s,p);}
        p.setTextAlign(Paint.Align.CENTER);p.setTextSize(17*dp);p.setFakeBoldText(true);c.drawText(SPEED_TXT[speedAt()],(bPlay+bSpeed)/2,cy+6*dp,p);p.setFakeBoldText(false);
        // 엔진음: a speaker, its waves when on (the accent), crossed out when off, the name under
        boolean snd=a.replaySound.on();float sx=(bSpeed+bSound)/2-4*dp,sy=cy-7*dp;p.setColor(snd?blue:mute);
        c.drawRect(sx-9*dp,sy-4*dp,sx-4*dp,sy+4*dp,p);tri.reset();tri.moveTo(sx-4*dp,sy-4*dp);tri.lineTo(sx+2*dp,sy-9*dp);tri.lineTo(sx+2*dp,sy+9*dp);tri.lineTo(sx-4*dp,sy+4*dp);tri.close();c.drawPath(tri,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*dp);
        if(snd){for(int k=1;k<=2;k++){float rr=4*dp+k*4*dp;r.set(sx+2*dp-rr,sy-rr,sx+2*dp+rr,sy+rr);c.drawArc(r,-45,90,false,p);}}
        else{c.drawLine(sx+6*dp,sy-4*dp,sx+14*dp,sy+4*dp,p);c.drawLine(sx+14*dp,sy-4*dp,sx+6*dp,sy+4*dp,p);}
        p.setStyle(Paint.Style.FILL);String name=ko?"엔진음":"Engine sound";p.setTextSize(11*dp);float nw=p.measureText(name);if(nw>bw-6*dp)p.setTextSize(11*dp*(bw-6*dp)/nw);
        c.drawText(name,(bSpeed+bSound)/2,y1-12*dp,p);
        // the times over the track (or under it), the track
        float ty=y0+44*dp,ly=y0+24*dp;p.setTextSize(13*dp);
        if(idx){
            p.setTextAlign(Paint.Align.LEFT);p.setColor(fg);c.drawText(left,0,nl,tx0,ly,p);
            if(wr<=tx1-tx0){p.setTextAlign(Paint.Align.RIGHT);p.setColor(mute);c.drawText(right,0,nr,tx1,under?y0+72*dp:ly,p);}
            float fx=tx0+(tx1-tx0)*ix.fraction(at);
            p.setColor(A|th.map(PitRenderer.LINE)&0xffffff);r.set(tx0,ty-2*dp,tx1,ty+2*dp);c.drawRoundRect(r,2*dp,2*dp,p);
            p.setColor(blue);r.set(tx0,ty-2*dp,fx,ty+2*dp);c.drawRoundRect(r,2*dp,2*dp,p);
            c.drawCircle(fx,ty,(down==3?11:8)*dp,p);}
        else{p.setTextAlign(Paint.Align.LEFT);p.setColor(mute);c.drawText("—",tx0,ly,p);
            p.setColor(A|th.map(PitRenderer.LINE)&0xffffff);r.set(tx0,ty-2*dp,tx1,ty+2*dp);c.drawRoundRect(r,2*dp,2*dp,p);}
        if(said!=null&&now-saidAt<3500){p.setTextSize(14*dp);p.setTextAlign(Paint.Align.CENTER);float sw=Math.min(p.measureText(said)+32*dp,x1-x0),sb=y0-8*dp;
            r.set((x0+x1-sw)/2,sb-36*dp,(x0+x1+sw)/2,sb);p.setColor(A|0x303030);c.drawRoundRect(r,18*dp,18*dp,p);p.setColor(A|0xffffff);c.drawText(said,(x0+x1)/2,sb-13*dp,p);}   // the toast's own grey pill
    }
    private int speedAt(){float v=a.replaySpeed;int k=1;for(int i=0;i<SPEEDS.length;i++)if(Math.abs(SPEEDS[i]-v)<Math.abs(SPEEDS[k]-v))k=i;return k;}

    /** A touch on the board: true when the bar takes it (it was showing and the finger came down on it). Any touch shows it. */
    boolean touch(MotionEvent e,long now){
        if(!on()){down=0;return false;}
        float x=e.getX(),y=e.getY(),slop=8*dp;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:{boolean seen=alpha(now)>0.5f;shownAt=now;
                if(!seen||y<y0-slop||y>y1+slop||x<x0||x>x1){down=0;return false;}   // a touch elsewhere: the page's as before, the bar comes up
                down=x<bPlay?1:x<bSpeed?2:x<bSound?4:3;if(down==3){a.replayHold=true;seek(x);}return true;}
            case MotionEvent.ACTION_MOVE:if(down==0)return false;if(down==3)seek(x);shownAt=now;return true;
            case MotionEvent.ACTION_UP:{int d=down;down=0;if(d==0)return false;shownAt=now;
                if(d==1&&x<bPlay+slop){a.replayPaused=!a.replayPaused;a.keepOn();}
                else if(d==2&&x>=bPlay-slop&&x<bSpeed+slop)a.replaySpeed=SPEEDS[(speedAt()+1)%SPEEDS.length];
                else if(d==4&&x>=bSpeed-slop&&x<bSound+slop)a.replaySound.toggle();
                else if(d==3){seek(x);a.replayHold=false;}
                return true;}
            case MotionEvent.ACTION_CANCEL:{int d=down;down=0;if(d==3)a.replayHold=false;return d!=0;}
            default:return down!=0;}
    }
    private void seek(float x){ReplaySeek ix=a.replayIdx;if(ix==null||ix.n==0||tx1<=tx0)return;dragMs=ix.at((x-tx0)/(tx1-tx0));a.replaySeek.set(dragMs);}
}
