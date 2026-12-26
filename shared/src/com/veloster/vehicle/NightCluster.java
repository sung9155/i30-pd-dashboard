package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import java.util.Calendar;
import java.util.Locale;

/** Night minimal: one dim speed number, a thin rpm line, the gear; warnings light their slot only while on. Four looks
 *  (owner 12-13, a tap on a half steps them): 0 기본, 1 속도만 (the speed alone), 2 RPM 선 (a hairline rpm line, gear and
 *  speed small and dim), 3 아주 어둡게 (기본 with every colour, numbers too, at DARK). Every look keeps the warning slot, the
 *  engine lamp and the turn arrows at full strength. Looks 1-3 keep their still parts in a face bitmap. */
final class NightCluster extends ClusterKit {
    /** 모습 (owner 12-13): the look on show, kept as its setting (PitRenderer.lookKey); 0 = the original. */
    static final String[] NAMES={"기본","속도만","RPM 선","아주 어둡게"};static final int COUNT=NAMES.length;static int style;
    static int validStyle(int s){return s>=0&&s<COUNT?s:0;}
    private final PowerBand.Strip strip=new PowerBand.Strip();   // RPM 바에 토크 농담
    private static final int SP=0xffa9b6be,DIM=0xff3a4248,ACC=0xffa4d9ef;   // accent is the N palette accent so the theme remaps it
    private static final int SP1=0xff8c979e,CAP=0xff4b565e,GEAR2=0xff35505c,SPD2=0xff4b565e,TRACK2=0xff15191c;   // looks 1 and 2
    private static final float DARK=0.42f;   // 아주 어둡게: every colour of 기본 at this share
    { themed=true; }   // the minimal night layout follows the theme's accent
    private Bitmap face;private String faceKey="";private long bannerUntil;private float dimK=1;

    @Override boolean tap(float x,float y){return lookStep(x<400?-1:1);} @Override void taps(Taps t){t.halves(400);}
    @Override boolean lookStep(int dir){if(lookArmed(this,now))style=stepped(validStyle(style),dir,COUNT);bannerUntil=now+1800;return true;}   // driving: a first tap only names the look (M2)
    @Override protected int col(int c){int m=super.col(c);if(dimK>=1)return m;
        return (m&0xff000000)|Math.round(((m>>16)&255)*dimK)<<16|Math.round(((m>>8)&255)*dimK)<<8|Math.round((m&255)*dimK);}
    @Override void trim(){super.trim();face=recycle(face);faceKey="";}

    @Override protected void draw(Canvas c){
        style=validStyle(style);themeLook();
        float cool=v(2);
        if(style==0||ex>0){fill(c,0,52,800+ex,480,0xff000000);if(style!=0){dimK=style==3?DARK:1;still(c);dimK=1;}else caps(c);}
        else{
            String key=style+"/"+thAcc+"/"+ownPal+"/"+Theme.current().id+"/"+com.veloster.i18n.UiText.language()+"/"+prof.maxRpm+"/"+prof.redline;
            if(stale(face,800,428)||!key.equals(faceKey)){face=recycle(face);face=sheet(800,428,true);faceKey=key;
                if(!stored(face,"night"+style,key)){Canvas f=on(face);f.translate(0,-52);fill(f,0,52,800,480,0xff000000);dimK=style==3?DARK:1;still(f);dimK=1;store(face,"night"+style,key);}}
            put(c,face,0,52,800,428);
        }
        if(style==1)speed(c);else if(style==2)line(c);else{dimK=style==3?DARK:1;main(c);dimK=1;}
        if(v(Telemetry.MIL)>0)MilLamp.draw(c,686+ex,81,18,MilLamp.AMBER);   // engine warning lamp: a small amber glyph by the temperature, nothing when off
        arrow(c,48,1,v(Telemetry.TURN_LEFT)>0&&blink(now,800));arrow(c,752+ex,-1,v(Telemetry.TURN_RIGHT)>0&&blink(now,800));
        // warning slot: dark unless something needs attention
        String warn=warning(cool);
        float mid=400+ex/2;
        if(warn==null)fill(c,mid-150,448,mid+150,472,0xff07090a);
        else{fill(c,mid-150,448,mid+150,472,danger());bold(c,warn,mid,466,15,0xff000000,Paint.Align.CENTER);}
        lookDots(c,style,COUNT,438);lookBanner(c,NAMES[style],style,COUNT,bannerUntil);
    }
    /** On a phone lying down (ClusterKit.ex: wider) the speed is as much larger as the height takes, the rest moves out with it. */
    private static float grow(){return 1+ex*.0009f;}
    /** A look's still parts (its face, dimK set). */
    private void still(Canvas c){
        if(style==1)bold(c,"km/h",400+ex/2,386+66*(grow()-1),18,th(CAP,ACC),Paint.Align.CENTER);
        else if(style==2)bold(c,"km/h",690+ex,328,12,th(0xff2c3338,ACC),Paint.Align.RIGHT);
        else caps(c);
    }
    /** 기본's captions. */
    private void caps(Canvas c){bold(c,"km/h",400+ex/2,386+66*(grow()-1),18,0xff4b565e,Paint.Align.CENTER);bold(c,"GEAR",400+ex/2+232*grow(),206,13,0xff2f3a44,Paint.Align.CENTER);}
    /** 기본 (and 아주 어둡게, dimmed): what moves. */
    private void main(Canvas c){
        float v=v(7),rpm=v(0),cool=v(2);
        Calendar k=wallClock();
        {int h=k.get(Calendar.HOUR_OF_DAY);String m=HeaderClock.mark(h,clock12);   // the 12-hour setting, the screen whose clock is its point
         bold(c,HeaderClock.digits(h,k.get(Calendar.MINUTE),clock12)+(m.isEmpty()?"":" "+m),24,88,20,DIM,Paint.Align.LEFT);}
        bold(c,fmt("%.0f",cool)+"°C",776+ex,88,20,0xff2c3338,Paint.Align.RIGHT);
        text(c,fmt("%.0f",v),400+ex/2,354+66*(grow()-1),236*grow(),SP,Paint.Align.CENTER,Typeface.DEFAULT);
        bold(c,gear(),400+ex/2+232*grow(),184,64*grow(),ACC,Paint.Align.CENTER);
        float x0=120,x1=680+ex,y=424;
        rpmLine(c,x0,x1,y,3,rpm,ACC,0xff0d1114);
        float rx=x0+(x1-x0)*prof.redline/prof.maxRpm;fill(c,rx,y-6,rx+2,y+9,0xff4a1d1a);
        bold(c,fmt("%,.0f",RpmText.step(rpm)),x1,y-10,15,0xff3b464e,Paint.Align.RIGHT);
        {String ln=PowerBand.barsNote(prof.redline);if(ln!=null)text(c,ln,x0,y-10,12,0xff3b464e,Paint.Align.LEFT,Typeface.DEFAULT);}
    }
    /** The rpm line x0..x1 at y, h thick: the torque shading when learnt, else the lit share (amber near the redline); the cold limit over it. */
    private void rpmLine(Canvas c,float x0,float x1,float y,float h,float rpm,int lit,int track){
        float f=Float.isNaN(rpm)?0:clamp(rpm/prof.maxRpm,0,1);
        PowerCurve.Shade sh=PowerBand.active(prof.redline);boolean warm=!Float.isNaN(rpm)&&rpm>prof.redline-1000;
        if(sh!=null&&!warm)strip.draw(c,sh,x0,y,x1,y+h,prof.maxRpm,rpm,Float.MAX_VALUE,col(lit),col(track),0,0);   // RPM 바에 토크 농담
        else{fill(c,x0,y,x1,y+h,track);fill(c,x0,y,x0+(x1-x0)*f,y+h,warm?0xffa8742a:lit);}
        ColdRpm.hbar(c,x0,y,x1,y+h,prof.maxRpm,5);   // 냉간 한계
    }
    /** 속도만: the speed, large and dim. */
    private void speed(Canvas c){text(c,fmt("%.0f",v(7)),400+ex/2,340+66*(grow()-1),260*grow(),SP1,Paint.Align.CENTER,Typeface.DEFAULT);}
    /** RPM 선: a hairline across the middle (lit part, the redline tick in the face over it), gear and speed small over its ends. */
    private void line(Canvas c){
        float x0=110,x1=690+ex,y=300,rpm=v(0);
        rpmLine(c,x0,x1,y,2,rpm,ACC,TRACK2);
        float rx=x0+(x1-x0)*prof.redline/prof.maxRpm;fill(c,rx,y-6,rx+2,y+8,0xff4a1d1a);
        bold(c,gear(),x0,y-18,34,th(GEAR2,ACC),Paint.Align.LEFT);
        bold(c,fmt("%.0f",v(7)),x1,y-18,34,SPD2,Paint.Align.RIGHT);
    }
    private String warning(float cool){
        if(v(Telemetry.DOOR_DRIVER)>0||v(Telemetry.DOOR_PASSENGER)>0)return t("문 열림");
        if(v(Telemetry.TRUNK)>0)return t("트렁크 열림");
        if(v(Telemetry.HOOD)>0)return t("후드 열림");
        for(int i=Telemetry.TPMS_FL;i<=Telemetry.TPMS_RR;i++){float t=v(i);if(!Float.isNaN(t)&&t<30)return t("타이어 공기압 낮음");}
        if(!Float.isNaN(cool)&&cool>=110)return t("냉각수 과열");
        float co=v(Telemetry.CLUTCH_ODD),ce=v(Telemetry.CLUTCH_EVEN);boolean even=Float.isNaN(co)||!Float.isNaN(ce)&&ce>co;
        float hot=even?ce:co;int lv=Telemetry.clutchLevel(hot);   // 7DCT: the hotter clutch, only once it runs warm
        if(lv>0)return t(lv==2?"클러치 과열":"클러치 온도 높음")+" · "+t(even?"짝수단":"홀수단")+" "+fmt("%.0f",hot)+"°C";
        if(v(Telemetry.PARK_BRAKE)>0&&v(7)>3)return t("주차 브레이크");
        if(v(Telemetry.DPF_REGEN)>0)return t("DPF 재생 중");
        return null;
    }
    private void arrow(Canvas c,float x,int dir,boolean on){
        path.reset();path.moveTo(x,268);path.lineTo(x+dir*24,252);path.lineTo(x+dir*24,284);path.close();poly(c,on?0xff2f8f5a:0xff0b0f0d);
    }
}
