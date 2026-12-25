package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;

/**
 * 아날로그 screen: needle gauges in five looks, a tap on the screen steps to the next (saved by VehicleDash as analog_look).
 * The first four share one layout: two big dials (speed 0-260 km/h with the odometer, rpm with its red zone), between them
 * two small ones (boost, coolant with the ECU oil temperature) and the gear.
 *  - 클래식: thin grey rims, black faces, the ticks along the rim and white numerals inside them, orange needles that reach
 *    the ticks and swing a little lazily, on plain black (owner 12-24, flat; a number a needle passes is drawn again over it
 *    with a thin edge, so all read at any value). A missing value draws no needle here.
 *  - 디지털: a ring of LED segments lit up to the reading (red past the redline / 110 °C), a thin glowing needle floating
 *    on the outer ring, the reading in big digits in the middle.
 *  - 미니멀: hairline arcs and ticks, thin amber needles, light digits; nothing else.
 *  - 아크: a glowing band filling up to the reading, cyan through violet to magenta, big digits in the middle.
 *  - 레이스: one big tachometer in the middle on carbon (a race car's cluster): the gear big in yellow, the speed below it,
 *    boost and coolant as bars at the sides; the bezel turns red near the redline and flashes at it.
 * In the other looks a missing value parks its needle at the stop and reads —. Overheating (coolant 110 °C) lights the warning lamp.
 * (2026-11-27, the owner: of the six classic colours only black stays, without the leather; then a digital needle look;
 * then a few more looks.)
 *
 * Built for the head unit: faces, ticks, unlit segments and numerals are drawn once into a bitmap (again when the rpm
 * range, redline, boost scale, look or language changes); each frame draws the needles (Paths built once, turned with the
 * canvas, or plain lines), the lit segments / band as short lines, plain rects and text.
 */
final class AnalogCluster extends ClusterKit {
    private static final float SX=180,TX=620,BY=214,BR=150,SMX=400,BOY=104,TMY=324,SR=52,SPAN=130,SMALL_SPAN=120,KMH_MAX=260,T_MIN=40,T_MAX=130,HOT=110,LAMP_X=SMX-82,LAMP_Y=TMY+34;
    private static final int RED_ZONE=0xffd8302a,DRUM=0xff111111,DRUM_FG=0xfff4f4f4;
    { tintKey=0xff2fd6ff;keep=new int[]{RED_ZONE,RED_NUM,0xff3a1412}; }   // other themes: needles, digital cyan and the arc follow the accent; the red zone stays
    // 클래식: black faces, the ticks along the rim, the numbers inside them. Big and small dial: the rim, the face, the ticks' outer end, the needle's tip
    private static final int FACE=0xff101113,NUM=0xfff4f4f4,SOFT=0xffb4b8be,RED_NUM=0xffff4a4a,NEEDLE=0xffff6a1a,NEEDLE_RED=0xffff3a30,GREY=0xff8c9096,GREY_NIGHT=0xff4a4d52,WINDOW=0xff0a0b0c;
    static final float C_RIM=175,C_FACE=171,C_OUT=168.5f,C_TIP=161,C_SRIM=64,C_SFACE=61,C_SOUT=59.5f,C_STIP=54;private static final float C_LAMP_Y=LAMP_Y+22;
    // 디지털
    private static final int D_RING=0xff262c33,D_OFF=0xff161b20,D_OFF_RED=0xff3a1412,D_ON=0xff2fd6ff,D_GLOW=0x552fd6ff,D_TXT=0xfff4f8fb,D_MUT=0xff7d8a96;
    private static final float SEG_STEP=5,SMALL_SEG_STEP=10;
    // 미니멀
    private static final int M_LINE=0x66ffffff,M_TICK=0xccffffff,M_NUM=0xffb8bec6,M_NEEDLE=0xffffa31a;
    // 아크: cyan → violet → magenta
    private static final int A_C0=0xff19f0ff,A_C1=0xff7a5cff,A_C2=0xffff2bd6,A_TRACK=0xff13171b;
    private static final float ARC_STEP=2,SMALL_ARC_STEP=4;
    // 레이스: one big tacho
    private static final float RY=214,RR=190,RSPAN=135;private float RX=400;   // RX: the middle of a phone's wider shape (ClusterKit.ex)
    private static final int R_FACE=0xff17191c,R_BEZEL=0xff3a3d42,R_NEEDLE=0xffff4a1c,R_GEAR=0xffffd21f;
    private static final float BAR_T=70,BAR_B=350,BAR_W=22,BOOST_L=46,COOL_L=800-46-22;

    static final String[] STYLE_NAMES={"클래식","디지털","미니멀","아크","레이스"};
    static final int CLASSIC=0,DIGITAL=1,MINIMAL=2,ARC=3,RACE=4;
    /** The look in use (saved by VehicleDash as analog_look). */
    static volatile int style;
    private long styleShownAt=Long.MIN_VALUE/2;
    /** A tap anywhere on the screen: the next look. */
    @Override boolean tap(float x,float y){return lookStep(x<400?-1:1);} @Override void taps(Taps t){t.halves(400);}   // halves, as every screen with looks (owner 12-13; was: any tap the next)
    @Override boolean lookStep(int dir){if(lookArmed(this,now))style=stepped(look(),dir,STYLE_NAMES.length);styleShownAt=now;return true;}   // driving: two taps (M2)
    private static int look(){int s=style;return s<0||s>=STYLE_NAMES.length?0:s;}
    private Bitmap face;private String faceKey="";
    /** Needles point to 12 o'clock from the pivot at (0,0), with a short counterweight; built once, turned with the canvas. */
    private Bitmap weave;   // 레이스's carbon, 200 x 200, for a phone's shape
    private final Path bigNeedle=needle(C_TIP,26,6.2f,2.4f),smallNeedle=needle(C_STIP,10,3.6f,1.6f),raceNeedle=needle(RR-18,30,6,1.2f);
    private long lastDraw;private float k;
    private float aSpeed=-SPAN,aRpm=-SPAN,aBoost=-SMALL_SPAN,aTemp=-SMALL_SPAN,aRace=-RSPAN;

    private static Path needle(float len,float tail,float w,float tip){
        Path n=new Path();n.moveTo(-w,tail);n.lineTo(-tip,-len);n.lineTo(tip,-len);n.lineTo(w,tail);n.close();return n;
    }
    private static float boostMin(){return BoostCluster.LO;}   // -0.2 like every boost scale (owner 12-16)
    private float rpmTop(){return prof.maxRpm;}

    @Override protected void draw(Canvas c){
        c.save();c.translate(0,52);
        float bt=boostTop();int lk=look();boolean room=lk==RACE&&(ex!=0||ey!=0);RX=400+ex/2;
        String key=prof.maxRpm+"/"+prof.redline+"/"+bt+"/"+com.veloster.i18n.UiText.language()+"/"+lk+"/"+Theme.current().id+(lk==CLASSIC&&Look.night?"/night":"");
        if(lk==CLASSIC&&(overlay||Dial3d.PHONE!=null))classicStill(c,bt);else if(room)roomStill(c);   // the phone: drawn, not the 800 px bitmap scaled up (as 부스트)
        else{if(stale(face,800,428)||!key.equals(faceKey)){face=recycle(face);
            face=lk==DIGITAL?buildDigital():lk==MINIMAL?buildMinimal(bt):lk==ARC?buildArc():lk==RACE?buildRace():buildFace(bt);faceKey=key;}
        put(c,face,0,0,800,428);}
        {boolean rc=lk==RACE;float cx=rc?RX:TX,cy=rc?RY:BY,rr=rc?RR-9:lk==CLASSIC?C_OUT-4.5f:BR-9,sp=rc?RSPAN:SPAN;r.set(cx-rr,cy-rr,cx+rr,cy+rr);   // 냉간 한계 on the red zone's ring, under the needles
            ColdRpm.arc(c,r,-sp-90,2*sp,rpmTop(),prof.redline,rc?14:lk==CLASSIC?9:10,3);}
        float kmh=v(7),rpm=v(0),boost=v(Telemetry.BOOST),cool=v(2),oil=v(Telemetry.OIL_ECU),odo=v(Telemetry.ODOMETER);
        // needles ease toward the reading (about 0.1 s); a missing reading parks the needle at the stop; on a first frame
        // or after a pause they are simply there
        float dt=lastDraw==0?1:(now-lastDraw)/1000f;lastDraw=now;k=dt>=0.5f||dt<0?1:1-(float)Math.exp(-dt/0.1f);
        aSpeed=ease(aSpeed,Float.isNaN(kmh)?-SPAN:-SPAN+2*SPAN*clamp(kmh/KMH_MAX,0,1.03f));
        aRpm=ease(aRpm,Float.isNaN(rpm)?-SPAN:-SPAN+2*SPAN*clamp(rpm/rpmTop(),0,1.03f));
        aBoost=ease(aBoost,Float.isNaN(boost)?-SMALL_SPAN:-SMALL_SPAN+2*SMALL_SPAN*clamp((boost-boostMin())/(bt-boostMin()),0,1));
        aTemp=ease(aTemp,Float.isNaN(cool)?-SMALL_SPAN:-SMALL_SPAN+2*SMALL_SPAN*clamp((cool-T_MIN)/(T_MAX-T_MIN),0,1));
        aRace=ease(aRace,Float.isNaN(rpm)?-RSPAN:-RSPAN+2*RSPAN*clamp(rpm/rpmTop(),0,1.02f));
        boolean hot=!Float.isNaN(cool)&&cool>=HOT;
        String g=gear();if(manualGate(g))g=g.substring(1);
        String odoText=Float.isNaN(odo)?"——————":Fmt.f("%06d",Math.max(0,Math.min(999999,(long)odo)));
        String rpmText=Float.isNaN(rpm)?"—":Fmt.f("%,d",RpmText.step(rpm));
        float redA=-SPAN+2*SPAN*prof.redline/rpmTop(),hotA=-SMALL_SPAN+2*SMALL_SPAN*(HOT-T_MIN)/(T_MAX-T_MIN);
        switch(lk){
            case DIGITAL:
                segments(c,SX,BY,BR,aSpeed,SPAN,SEG_STEP,Float.NaN,!Float.isNaN(kmh));segments(c,TX,BY,BR,aRpm,SPAN,SEG_STEP,redA,!Float.isNaN(rpm));
                segments(c,SMX,BOY,SR,aBoost,SMALL_SPAN,SMALL_SEG_STEP,Float.NaN,!Float.isNaN(boost));segments(c,SMX,TMY,SR,aTemp,SMALL_SPAN,SMALL_SEG_STEP,hotA,!Float.isNaN(cool));
                floatNeedle(c,SX,BY,BR,aSpeed);floatNeedle(c,TX,BY,BR,aRpm);floatNeedle(c,SMX,BOY,SR,aBoost);floatNeedle(c,SMX,TMY,SR,aTemp);
                middle(c,kmh,rpm,rpmText,g,boost,cool,hot,D_ON);
                text(c,"OIL "+fmt("%.0f",oil),SMX,TMY+SR+20,12,D_MUT,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
                text(c,"ODO "+odoText,SX,BY+BR-12,15,D_MUT,Paint.Align.CENTER,Typeface.MONOSPACE);
                break;
            case ARC:
                band(c,SX,BY,BR,aSpeed,SPAN,ARC_STEP,!Float.isNaN(kmh));band(c,TX,BY,BR,aRpm,SPAN,ARC_STEP,!Float.isNaN(rpm));
                band(c,SMX,BOY,SR,aBoost,SMALL_SPAN,SMALL_ARC_STEP,!Float.isNaN(boost));band(c,SMX,TMY,SR,aTemp,SMALL_SPAN,SMALL_ARC_STEP,!Float.isNaN(cool));
                middle(c,kmh,rpm,rpmText,g,boost,cool,hot,A_C2);
                text(c,"OIL "+fmt("%.0f",oil),SMX,TMY+SR+20,12,D_MUT,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
                text(c,"ODO "+odoText,SX,BY+BR-12,15,D_MUT,Paint.Align.CENTER,Typeface.MONOSPACE);
                break;
            case MINIMAL:
                thinNeedle(c,SX,BY,BR,aSpeed);thinNeedle(c,TX,BY,BR,aRpm);thinNeedle(c,SMX,BOY,SR,aBoost);thinNeedle(c,SMX,TMY,SR,aTemp);
                text(c,Float.isNaN(kmh)?"—":fmt("%.0f",kmh),SX,BY+74,36,0xffffffff,Paint.Align.CENTER,Typeface.DEFAULT);
                text(c,rpmText,TX,BY+74,30,!Float.isNaN(rpm)&&rpm>=prof.redline?RED_ZONE:0xffffffff,Paint.Align.CENTER,Typeface.DEFAULT);
                text(c,g,SMX,BY+18,40,0xffffffff,Paint.Align.CENTER,Typeface.DEFAULT);
                text(c,fmt("%+.2f",boost),SMX,BOY+34,13,M_NUM,Paint.Align.CENTER,Typeface.DEFAULT);
                {String co=fmt("%.0f",cool)+"°  OIL "+fmt("%.0f",oil);float w=width(co,12,Typeface.DEFAULT);   // inside the gauge's open bottom: 3 digits each reached the rim ends (12-16)
                text(c,co,SMX,TMY+34,w>72?12*72/w:12,hot?RED_ZONE:M_NUM,Paint.Align.CENTER,Typeface.DEFAULT);}
                text(c,odoText+" km",SX,BY+122,13,0xff6d747c,Paint.Align.CENTER,Typeface.DEFAULT);
                break;
            case RACE:race(c,kmh,rpm,boost,cool,oil,hot,g,odoText,bt);break;
            default:classic(c,kmh,rpm,boost,cool,oil,hot,g,odoText);
        }
        if(hot&&lk!=RACE){float y=lk==CLASSIC?C_LAMP_Y:LAMP_Y;dot(c,LAMP_X,y,lk==CLASSIC?13:11,danger());bold(c,"H",LAMP_X,y+5,13,0xffffffff,Paint.Align.CENTER);}
        lookDots(c,lk,STYLE_NAMES.length,470);   // every screen with looks (M2)
        if(now-styleShownAt<1500&&noted)ovBand=t("다이얼")+": "+t(STYLE_NAMES[lk]);
        else if(now-styleShownAt<1500){round(c,SMX-90,392,SMX+90,422,6,0xcc000000);bold(c,t("다이얼")+": "+t(STYLE_NAMES[lk]),SMX,413,16,0xffffffff,Paint.Align.CENTER);}   // the look just picked
        c.restore();
    }
    private float ease(float a,float to){return Math.abs(to-a)<0.3f?to:a+(to-a)*k;}
    private static Typeface num(){Typeface f=LambdaCluster.FACE_BOLD;return f!=null?f:Typeface.DEFAULT_BOLD;}
    private void needle(Canvas c,float cx,float cy,float deg,Path n,float hub,int color){
        p.setStyle(Paint.Style.FILL);
        c.save();c.translate(cx+2.5f,cy+3);c.rotate(deg);p.setColor(0x55000000);c.drawPath(n,p);c.restore();
        c.save();c.translate(cx,cy);c.rotate(deg);p.setColor(col(color));c.drawPath(n,p);c.restore();
        dot(c,cx,cy,hub,0xffb9b9b9);dot(c,cx,cy,hub*0.45f,0xff3a3a3a);
    }
    /** 디지털 and 아크: the readings in big digits in the dials' middles, the gear between them. */
    private void middle(Canvas c,float kmh,float rpm,String rpmText,String g,float boost,float cool,boolean hot,int gearColor){
        text(c,Float.isNaN(kmh)?"—":fmt("%.0f",kmh),SX,BY+24,66,D_TXT,Paint.Align.CENTER,num());
        text(c,rpmText,TX,BY+18,46,!Float.isNaN(rpm)&&rpm>=prof.redline?RED_ZONE:D_TXT,Paint.Align.CENTER,num());
        text(c,g,SMX,BY+20,46,gearColor,Paint.Align.CENTER,num());
        text(c,fmt("%+.2f",boost),SMX,BOY+8,17,D_TXT,Paint.Align.CENTER,num());
        text(c,fmt("%.0f",cool)+"°",SMX,TMY+8,17,hot?RED_ZONE:D_TXT,Paint.Align.CENTER,num());
    }

    // ---- 디지털 ----
    /** Segment radii: the outer ring the needle floats on. */
    private static float segOut(float rad){return rad-6;}
    private static float segIn(float rad){return rad>100?rad-22:rad-13;}
    /** The lit segments, from the stop up to the needle (whole segments; red at and past red, when red is a number). */
    private void segments(Canvas c,float cx,float cy,float rad,float deg,float span,float step,float red,boolean has){
        if(!has)return;float o=segOut(rad),i=segIn(rad),w=rad>100?3.6f:3;
        for(float d=-span;d<=deg+0.01f&&d<=span+0.01f;d+=step){int col=!Float.isNaN(red)&&d>=red-0.01f?RED_ZONE:D_ON;
            line(c,px(cx,i,d),py(cy,i,d),px(cx,o,d),py(cy,o,d),w,col);}
    }
    /** A thin needle on the outer ring only (the middle keeps the digits): a soft glow under a bright line. */
    private void floatNeedle(Canvas c,float cx,float cy,float rad,float deg){
        float r0=rad>100?rad*0.62f:rad*0.5f,r1=rad-2;
        line(c,px(cx,r0,deg),py(cy,r0,deg),px(cx,r1,deg),py(cy,r1,deg),rad>100?9:7,D_GLOW);
        line(c,px(cx,r0,deg),py(cy,r0,deg),px(cx,r1,deg),py(cy,r1,deg),rad>100?2.6f:2,0xffffffff);
    }
    private Bitmap buildDigital(){
        Bitmap b=sheet(800,428,true);Canvas c=on(b);
        fill(c,0,0,800,428,0xff000000);
        float redA=-SPAN+2*SPAN*prof.redline/rpmTop(),hotA=-SMALL_SPAN+2*SMALL_SPAN*(HOT-T_MIN)/(T_MAX-T_MIN);
        ring(c,SX,BY,BR,SPAN,SEG_STEP,Float.NaN);ring(c,TX,BY,BR,SPAN,SEG_STEP,redA);ring(c,SMX,BOY,SR,SMALL_SPAN,SMALL_SEG_STEP,Float.NaN);ring(c,SMX,TMY,SR,SMALL_SPAN,SMALL_SEG_STEP,hotA);
        scaleNumbers(c,BR-38,D_MUT);
        bold(c,"km/h",SX,BY+50,14,D_MUT,Paint.Align.CENTER);bold(c,"r/min",TX,BY+46,14,D_MUT,Paint.Align.CENTER);
        gearWindow(c,D_RING);
        smallLabels(c,BOY+26,TMY+26,D_MUT);lamp(c);
        return b;
    }
    /** A thin outer ring and the unlit segments (dark red from red on). */
    private void ring(Canvas c,float cx,float cy,float rad,float span,float step,float red){
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);p.setColor(D_RING);r.set(cx-rad,cy-rad,cx+rad,cy+rad);c.drawArc(r,-90-span-4,2*span+8,false,p);p.setStyle(Paint.Style.FILL);
        float o=segOut(rad),i=segIn(rad),w=rad>100?3.6f:3;
        for(float d=-span;d<=span+0.01f;d+=step)line(c,px(cx,i,d),py(cy,i,d),px(cx,o,d),py(cy,o,d),w,!Float.isNaN(red)&&d>=red-0.01f?D_OFF_RED:D_OFF);
    }
    private void scaleNumbers(Canvas c,float at,int color){
        for(int k=0;k<=KMH_MAX;k+=20){float d=-SPAN+2*SPAN*k/KMH_MAX;text(c,String.valueOf(k),px(SX,at,d),py(BY,at,d)+5,13,color,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);}
        for(int k=0;k<=rpmTop();k+=1000){float d=-SPAN+2*SPAN*k/rpmTop();text(c,String.valueOf(k/1000),px(TX,at,d),py(BY,at,d)+5,15,k>=prof.redline?RED_ZONE:color,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);}
    }
    private void gearWindow(Canvas c,int edge){round(c,SMX-40,BY-26,SMX+40,BY+30,6,edge);round(c,SMX-38,BY-24,SMX+38,BY+28,5,0xff05080b);}
    private void smallLabels(Canvas c,float boostY,float coolY,int color){bold(c,t("부스트"),SMX,boostY,11,color,Paint.Align.CENTER);bold(c,t("냉각수"),SMX,coolY,11,color,Paint.Align.CENTER);}
    private void lamp(Canvas c){dot(c,LAMP_X,LAMP_Y,15,D_RING);dot(c,LAMP_X,LAMP_Y,12,0xff120a08);bold(c,"H",LAMP_X,LAMP_Y+5,13,0xff4a2a22,Paint.Align.CENTER);}   // the overheat lamp, dark until 110 °C

    // ---- 아크 ----
    private static float bandOut(float rad){return rad-8;}
    private static float bandIn(float rad){return rad>100?rad-26:rad-15;}
    private static float bandW(float rad,float step){return (float)(bandOut(rad)*Math.toRadians(step))+0.8f;}
    /** The colour along the band: cyan at the stop, violet halfway, magenta at the top. */
    private static int arcColour(float f){return f<0.5f?mix(A_C1,A_C0,f*2):mix(A_C2,A_C1,(f-0.5f)*2);}
    /** The lit band up to the reading, in short radial strokes wide enough to touch; a soft glow, and a bright tip. */
    private void band(Canvas c,float cx,float cy,float rad,float deg,float span,float step,boolean has){
        if(!has)return;float o=bandOut(rad),i=bandIn(rad),w=bandW(rad,step),top=Math.min(deg,span);
        for(float d=-span;d<=top+0.01f;d+=step){int col=arcColour((d+span)/(2*span));
            line(c,px(cx,i-3,d),py(cy,i-3,d),px(cx,o+3,d),py(cy,o+3,d),w+3,(col&0xffffff)|0x30000000);
            line(c,px(cx,i,d),py(cy,i,d),px(cx,o,d),py(cy,o,d),w,col);}
        float m=(o+i)/2;dot(c,px(cx,m,top),py(cy,m,top),rad>100?5:3.5f,0xffffffff);
    }
    private Bitmap buildArc(){
        Bitmap b=sheet(800,428,true);Canvas c=on(b);
        fill(c,0,0,800,428,0xff000000);
        track(c,SX,BY,BR,SPAN,ARC_STEP);track(c,TX,BY,BR,SPAN,ARC_STEP);track(c,SMX,BOY,SR,SMALL_SPAN,SMALL_ARC_STEP);track(c,SMX,TMY,SR,SMALL_SPAN,SMALL_ARC_STEP);
        scaleNumbers(c,BR-42,D_MUT);
        bold(c,"km/h",SX,BY+50,14,D_MUT,Paint.Align.CENTER);bold(c,"r/min",TX,BY+46,14,D_MUT,Paint.Align.CENTER);
        gearWindow(c,0xff3a1f4a);smallLabels(c,BOY+26,TMY+26,D_MUT);lamp(c);
        return b;
    }
    private void track(Canvas c,float cx,float cy,float rad,float span,float step){
        float o=bandOut(rad),i=bandIn(rad),w=bandW(rad,step);
        for(float d=-span;d<=span+0.01f;d+=step)line(c,px(cx,i,d),py(cy,i,d),px(cx,o,d),py(cy,o,d),w,A_TRACK);
    }

    // ---- 미니멀 ----
    /** A thin amber needle from near the hub, with a small hub. */
    private void thinNeedle(Canvas c,float cx,float cy,float rad,float deg){
        float r0=rad>100?-14:-6,r1=rad-4;
        line(c,px(cx,r0,deg),py(cy,r0,deg),px(cx,r1,deg),py(cy,r1,deg),rad>100?2.2f:1.6f,M_NEEDLE);
        dot(c,cx,cy,rad>100?5:3.5f,M_NEEDLE);dot(c,cx,cy,rad>100?2:1.5f,0xff000000);
    }
    private Bitmap buildMinimal(float bt){
        Bitmap b=sheet(800,428,true);Canvas c=on(b);
        fill(c,0,0,800,428,0xff000000);
        float redA=-SPAN+2*SPAN*prof.redline/rpmTop();
        hair(c,SX,BY,BR,SPAN,Float.NaN);hair(c,TX,BY,BR,SPAN,redA);hair(c,SMX,BOY,SR,SMALL_SPAN,Float.NaN);hair(c,SMX,TMY,SR,SMALL_SPAN,-SMALL_SPAN+2*SMALL_SPAN*(HOT-T_MIN)/(T_MAX-T_MIN));
        for(int k=0;k<=KMH_MAX;k+=10){float d=-SPAN+2*SPAN*k/KMH_MAX;boolean maj=k%20==0;tick(c,SX,BY,BR-2,maj?10:5,d,maj?1.5f:1,maj?M_TICK:M_LINE);
            if(maj&&k%40==0)text(c,String.valueOf(k),px(SX,BR-26,d),py(BY,BR-26,d)+5,14,M_NUM,Paint.Align.CENTER,Typeface.DEFAULT);}
        for(int k=0;k<=rpmTop();k+=500){float d=-SPAN+2*SPAN*k/rpmTop();boolean maj=k%1000==0;tick(c,TX,BY,BR-2,maj?10:5,d,maj?1.5f:1,k>=prof.redline?RED_ZONE:maj?M_TICK:M_LINE);
            if(maj)text(c,String.valueOf(k/1000),px(TX,BR-26,d),py(BY,BR-26,d)+5,15,k>=prof.redline?RED_ZONE:M_NUM,Paint.Align.CENTER,Typeface.DEFAULT);}
        for(float k=boostMin();k<=bt+0.01f;k=k<0?0:k+0.5f){float d=-SMALL_SPAN+2*SMALL_SPAN*(k-boostMin())/(bt-boostMin());tick(c,SMX,BOY,SR-2,k>=0&&Math.abs(k-Math.round(k))<0.01f?7:4,d,1,k<0?M_LINE:M_TICK);}   // the -0.2 end dim, then every 0.5 from 0
        for(int k=(int)T_MIN;k<=T_MAX;k+=10){float d=-SMALL_SPAN+2*SMALL_SPAN*(k-T_MIN)/(T_MAX-T_MIN);tick(c,SMX,TMY,SR-2,k%30==10?7:4,d,1,k>=HOT?RED_ZONE:M_TICK);}
        text(c,"km/h",SX,BY+92,12,0xff6d747c,Paint.Align.CENTER,Typeface.DEFAULT);text(c,"r/min",TX,BY+92,12,0xff6d747c,Paint.Align.CENTER,Typeface.DEFAULT);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(M_LINE);r.set(SMX-34,BY-22,SMX+34,BY+28);c.drawRoundRect(r,6,6,p);p.setStyle(Paint.Style.FILL);
        text(c,t("부스트"),SMX,BOY+48,10,0xff6d747c,Paint.Align.CENTER,Typeface.DEFAULT);text(c,t("냉각수"),SMX,TMY+48,10,0xff6d747c,Paint.Align.CENTER,Typeface.DEFAULT);
        lamp(c);
        return b;
    }
    /** A hairline arc over the span, red from red on (when red is a number). */
    private void hair(Canvas c,float cx,float cy,float rad,float span,float red){
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.2f);p.setColor(M_LINE);r.set(cx-rad,cy-rad,cx+rad,cy+rad);c.drawArc(r,-90-span,2*span,false,p);
        if(!Float.isNaN(red)){p.setStrokeWidth(2.5f);p.setColor(RED_ZONE);c.drawArc(r,red-90,span-red,false,p);}
        p.setStyle(Paint.Style.FILL);
    }

    // ---- 레이스 ----
    private void race(Canvas c,float kmh,float rpm,float boost,float cool,float oil,boolean hot,String g,String odoText,float bt){
        boolean valid=!Float.isNaN(rpm);
        if(valid&&rpm>=prof.redline-400&&(rpm<prof.redline||blink(now,160))){   // the bezel warns near the redline, flashes at it
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(9);p.setColor(col(RED_ZONE));c.drawCircle(RX,RY,RR+4,p);p.setStyle(Paint.Style.FILL);}
        // the gear and the speed sit in the dial's open bottom, where the needle never goes
        text(c,g,RX,RY+108,80,R_GEAR,Paint.Align.CENTER,num());
        text(c,Float.isNaN(kmh)?"—":fmt("%.0f",kmh),RX,RY+152,30,0xffffffff,Paint.Align.CENTER,num());
        needle(c,RX,RY,aRace,raceNeedle,16,R_NEEDLE);dot(c,RX,RY,6,R_NEEDLE);
        if(ex!=0||ey!=0){roomLive(c,boost,cool,oil,hot,bt);return;}
        // side bars: boost left, coolant right
        vbar(c,BOOST_L,Float.isNaN(boost)?Float.NaN:BoostCluster.scale(boost,bt),0xff2fd6ff);
        vbar(c,COOL_L,Float.isNaN(cool)?Float.NaN:(cool-T_MIN)/(T_MAX-T_MIN),hot?danger():0xff3ddc84);
        text(c,fmt("%+.2f",boost),BOOST_L+BAR_W/2,BAR_B+26,16,0xffffffff,Paint.Align.CENTER,num());
        text(c,fmt("%.0f",cool)+"°",COOL_L+BAR_W/2,BAR_B+26,16,hot?danger():0xffffffff,Paint.Align.CENTER,num());
        text(c,"OIL "+fmt("%.0f",oil),COOL_L+BAR_W/2,BAR_B+46,11,0xff9aa3ad,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
        if(hot){String s="H "+t("과열");float br=COOL_L+BAR_W+4,bw=Math.max(66,width(s,13,Typeface.DEFAULT_BOLD)+16);   // over the bar's name, as wide as its words (English ran out of it)
            round(c,br-bw,BAR_T-52,br,BAR_T-26,5,danger());bold(c,s,br-bw/2,BAR_T-33,13,0xffffffff,Paint.Align.CENTER);}
    }
    private void vbar(Canvas c,float l,float frac,int color){
        if(Float.isNaN(frac))return;float h=(BAR_B-BAR_T-4)*clamp(frac,0,1);if(h>1)fill(c,l+2,BAR_B-2-h,l+BAR_W-2,BAR_B-2,color);
    }
    /** A phone's shape (ClusterKit.ex, ey; Shapes): lying down the boost and the coolant are arcs round the dial with large numbers beside
     *  them; upright they are rows under it, with the oil. */
    private static final float SIDE=236,SIDE_SPAN=52;
    private void roomStill(Canvas c){
        if(weave==null||weave.isRecycled()){weave=opaqueBitmap(200,200);carbon(new Canvas(weave),200,200);}
        for(float y=0;y<428+ey;y+=200)for(float x=0;x<800+ex;x+=200)c.drawBitmap(weave,x,y,null);
        raceDial(c);
        if(ey>0)return;
        for(int i=0;i<2;i++){float a=i==0?180:0;DialArt.sweep(c,RX,RY,SIDE,a-SIDE_SPAN,2*SIDE_SPAN,28,0xff2a2d31);DialArt.sweep(c,RX,RY,SIDE,a-SIDE_SPAN+.5f,2*SIDE_SPAN-1,24,0xff060708);
            bold(c,t(i==0?"부스트":"냉각수"),sideX(i),RY-58,19,0xff9aa3ad,Paint.Align.CENTER);}
        bold(c,"bar",sideX(0),RY+52,19,0xff9aa3ad,Paint.Align.CENTER);
    }
    private float sideX(int i){float w=RX-SIDE-14;return i==0?w/2:800+ex-w/2;}
    private void roomLive(Canvas c,float boost,float cool,float oil,boolean hot,float bt){
        float fb=Float.isNaN(boost)?0:clamp(BoostCluster.scale(boost,bt),0,1),fc=Float.isNaN(cool)?0:clamp((cool-T_MIN)/(T_MAX-T_MIN),0,1),fo=Float.isNaN(oil)?0:clamp((oil-T_MIN)/(T_MAX-T_MIN),0,1);
        int cc=hot?danger():0xff3ddc84;String b=fmt("%+.2f",boost),w=fmt("%.0f",cool)+"°",o=fmt("%.0f",oil)+"°",h="H "+t("과열");
        if(ey>0){float r=ey/3;row(c,0,r,t("부스트"),b+" bar",fb,0xff2fd6ff,0xffffffff);row(c,1,r,t("냉각수"),w,fc,cc,hot?danger():0xffffffff);row(c,2,r,t("유온"),o,fo,0xffd9a13a,0xffffffff);
            if(hot){float x=212+width(t("냉각수"),19,Typeface.DEFAULT_BOLD)+12,y=428+r+r*.36f;round(c,x,y-19,x+width(h,15,Typeface.DEFAULT_BOLD)+18,y+6,5,danger());bold(c,h,x+9,y,15,0xffffffff,Paint.Align.LEFT);}
            return;}
        if(fb>0)DialArt.sweep(c,RX,RY,SIDE,180-SIDE_SPAN+1,(2*SIDE_SPAN-2)*fb,20,col(0xff2fd6ff));
        if(fc>0)DialArt.sweep(c,RX,RY,SIDE,SIDE_SPAN-1-(2*SIDE_SPAN-2)*fc,(2*SIDE_SPAN-2)*fc,20,col(cc));
        fitText(c,b,sideX(0),RY+24,66,RX-SIDE-26,0xffffffff,Paint.Align.CENTER,num());text(c,w,sideX(1),RY+24,66,hot?danger():0xffffffff,Paint.Align.CENTER,num());
        text(c,"OIL "+fmt("%.0f",oil),sideX(1),RY+56,22,0xff9aa3ad,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
        if(hot){float x=sideX(1),bw=width(h,17,Typeface.DEFAULT_BOLD)+22;round(c,x-bw/2,RY-122,x+bw/2,RY-92,6,danger());bold(c,h,x,RY-101,17,0xffffffff,Paint.Align.CENTER);}
    }
    /** Row i under the dial, h tall: its name, its number, its bar. */
    private void row(Canvas c,int i,float h,String name,String v,float f,int color,int ink){
        float y=428+i*h,s=Math.min(54,h*.5f),b=Math.min(26,h*.2f),x0=212,x1=588+ex,y1=y+h*.86f;
        bold(c,name,x0,y+h*.36f,19,0xff9aa3ad,Paint.Align.LEFT);text(c,v,x1,y+h*.56f,s,ink,Paint.Align.RIGHT,num());
        round(c,x0,y1-b,x1,y1,4,0xff2a2d31);round(c,x0+2,y1-b+2,x1-2,y1-2,3,0xff060708);if(f>.01f)fill(c,x0+2,y1-b+2,x0+2+(x1-x0-4)*f,y1-2,color);
    }
    /** A fine weave of two dark greys. */
    private void carbon(Canvas c,int w,int h){fill(c,0,0,w,h,0xff0c0d0f);for(int y=0;y<h;y+=4)for(int x=(y/4)%2*4;x<w;x+=8)fill(c,x,y,x+4,y+4,0xff141518);}
    private Bitmap buildRace(){
        Bitmap b=sheet(800,428,true);Canvas c=on(b);
        carbon(c,800,428);raceDial(c);
        // the side bars' frames
        for(float l:new float[]{BOOST_L,COOL_L}){round(c,l,BAR_T,l+BAR_W,BAR_B,4,0xff2a2d31);round(c,l+2,BAR_T+2,l+BAR_W-2,BAR_B-2,3,0xff060708);}
        bold(c,t("부스트"),BOOST_L+BAR_W/2,BAR_T-10,12,0xff9aa3ad,Paint.Align.CENTER);bold(c,t("냉각수"),COOL_L+BAR_W/2,BAR_T-10,12,0xff9aa3ad,Paint.Align.CENTER);
        return b;
    }
    private void raceDial(Canvas c){
        // the tacho: bezel, face, red zone, 500 rpm ticks, numbers every 1,000
        dot(c,RX,RY,RR+8,R_BEZEL);dot(c,RX,RY,RR+2,0xff08090a);dot(c,RX,RY,RR,R_FACE);
        float a0=-RSPAN+2*RSPAN*prof.redline/rpmTop();
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(14);p.setColor(RED_ZONE);float rr=RR-9;r.set(RX-rr,RY-rr,RX+rr,RY+rr);c.drawArc(r,a0-90,RSPAN-a0,false,p);p.setStyle(Paint.Style.FILL);
        for(int k=0;k<=rpmTop();k+=250){float d=-RSPAN+2*RSPAN*k/rpmTop();boolean maj=k%1000==0,half=k%500==0;
            tick(c,RX,RY,RR-3,maj?20:half?12:7,d,maj?4:half?2:1.2f,k>=prof.redline?0xffffffff:0xffe8e8e8);
            if(maj)text(c,String.valueOf(k/1000),px(RX,RR-48,d),py(RY,RR-48,d)+11,30,k>=prof.redline?RED_ZONE:0xffffffff,Paint.Align.CENTER,num());}
        text(c,"x1000 r/min",RX,RY+43,12,0xff9aa3ad,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
        text(c,"km/h",RX,RY+168,11,0xff9aa3ad,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
    }

    // ---- 클래식 ----
    @Override void trim(){super.trim();face=recycle(face);faceKey="";weave=recycle(weave);}
    /** What moves: the values in the dials' open bottoms, then the needles (red past the redline / from 110 °C). */
    private void classic(Canvas c,float kmh,float rpm,float boost,float cool,float oil,boolean hot,String g,String odoText){
        if(Float.isNaN(kmh))bold(c,"—",SX,BY+60,30,NUM,Paint.Align.CENTER);if(Float.isNaN(rpm))bold(c,"—",TX,BY+60,30,NUM,Paint.Align.CENTER);
        bold(c,odoText,SX,BY+139,22,DRUM_FG,Paint.Align.CENTER);
        text(c,g,SMX,BY+20,g.length()>1?40:58,DRUM_FG,Paint.Align.CENTER,num());
        bold(c,fmt("%+.2f",boost),SMX,BOY+46,17,NUM,Paint.Align.CENTER);bold(c,"OIL "+fmt("%.0f",oil),SMX,TMY+45,15,NUM,Paint.Align.CENTER);
        int n=needleColour();
        hand(c,SX,BY,aSpeed,bigNeedle,15,n,kmh);hand(c,TX,BY,aRpm,bigNeedle,15,rpm>=prof.redline?NEEDLE_RED:n,rpm);
        hand(c,SMX,BOY,aBoost,smallNeedle,7,n,boost);hand(c,SMX,TMY,aTemp,smallNeedle,7,hot?NEEDLE_RED:n,cool);
    }
    /** The scales' numbers, laid out with the face; x, y: the box's middle from the dial's centre, hw, hh: half its size. */
    static final class Num{String s;float cx,cy,x,y,hw,hh,size;int color;}
    final java.util.ArrayList<Num> nums=new java.util.ArrayList<Num>();
    /** The numbers the needle passes, again over it. */
    private void over(Canvas c,float cx,float cy,float deg,float pad){
        float dx=px(0,1,deg),dy=py(0,1,deg);
        for(int i=0;i<nums.size();i++){Num n=nums.get(i);if(n.cx!=cx||n.cy!=cy||!passes(dx,dy,pad,n.x,n.y,n.hw,n.hh))continue;
            edge(c,n.s,cx+n.x,cy+n.y+n.hh,n.size,Math.min(8,n.size*.46f),col(FACE),Typeface.DEFAULT_BOLD);bold(c,n.s,cx+n.x,cy+n.y+n.hh,n.size,n.color,Paint.Align.CENTER);}
    }
    /** Orange in N; else the accent at full brightness, lighter still where it would sink into the face (레드). */
    private int needleColour(){
        int q=col(NEEDLE);if(Theme.current().id.equals("n"))return q;
        int hi=Math.max(1,Math.max(q>>16&255,Math.max(q>>8&255,q&255)));
        return Theme.readable(0xff000000|(q>>16&255)*255/hi<<16|(q>>8&255)*255/hi<<8|(q&255)*255/hi,FACE,6);
    }
    private void hand(Canvas c,float cx,float cy,float deg,Path n,float hub,int color,float value){
        if(!Float.isNaN(value)){c.save();c.translate(cx,cy);c.rotate(deg);p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawPath(n,p);c.restore();over(c,cx,cy,deg,hub>10?9:6);}
        dot(c,cx,cy,hub,rim());dot(c,cx,cy,hub*0.75f,0xff17181a);
    }
    private static int rim(){return Look.night?GREY_NIGHT:GREY;}
    private Bitmap buildFace(float bt){Bitmap b=sheet(800,428,true);classicStill(on(b),bt);return b;}
    /** What stands still, drawn once (the phone: with every recording). */
    private void classicStill(Canvas c,float bt){
        nums.clear();fill(c,0,0,800,428,0xff000000);
        dial(c,SX,BY,C_RIM,C_FACE);dial(c,TX,BY,C_RIM,C_FACE);dial(c,SMX,BOY,C_SRIM,C_SFACE);dial(c,SMX,TMY,C_SRIM,C_SFACE);
        redArc(c,TX,BY,C_OUT-4.5f,9,-SPAN+2*SPAN*prof.redline/rpmTop(),SPAN);redArc(c,SMX,TMY,C_SOUT-2.5f,5,-SMALL_SPAN+2*SMALL_SPAN*(HOT-T_MIN)/(T_MAX-T_MIN),SMALL_SPAN);
        // speed: 10 km/h ticks, numbers every 20; rpm: 500 rpm ticks, numbers every 1,000
        for(int k=0;k<=KMH_MAX;k+=10){float d=-SPAN+2*SPAN*k/KMH_MAX;boolean maj=k%20==0;tick(c,SX,BY,C_OUT,maj?16:9,d,maj?3.4f:1.8f,NUM);
            if(maj)number(c,String.valueOf(k),SX,BY,d,C_OUT-20,k>=100?17:20,NUM);}
        for(int k=0;k<=rpmTop();k+=500){float d=-SPAN+2*SPAN*k/rpmTop();boolean maj=k%1000==0;tick(c,TX,BY,C_OUT,maj?16:9,d,maj?3.4f:1.8f,NUM);
            if(maj)number(c,String.valueOf(k/1000),TX,BY,d,C_OUT-20,27,k>=prof.redline?RED_NUM:NUM);}
        // boost: -0.2 .. top, a dim tick at the -0.2 end, then every 0.5 bar from 0 (numbers 0, 1, 2); coolant: C .. H, red from 110 °C
        for(float k=boostMin();k<=bt+0.01f;k=k<0?0:k+0.5f){float d=-SMALL_SPAN+2*SMALL_SPAN*(k-boostMin())/(bt-boostMin());boolean maj=k>=0&&Math.abs(k-Math.round(k))<0.01f;tick(c,SMX,BOY,C_SOUT,maj?9:5,d,maj?2.4f:1.4f,k<0?mix(NUM,FACE,.5f):NUM);
            if(maj)number(c,String.valueOf(Math.round(k)),SMX,BOY,d,C_SOUT-11,14,NUM);}
        for(int k=(int)T_MIN;k<=T_MAX;k+=10){float d=-SMALL_SPAN+2*SMALL_SPAN*(k-T_MIN)/(T_MAX-T_MIN);boolean maj=k%30==10;tick(c,SMX,TMY,C_SOUT,maj?9:5,d,maj?2.4f:1.4f,NUM);}
        number(c,"C",SMX,TMY,-SMALL_SPAN,C_SOUT-11,14,NUM);number(c,"H",SMX,TMY,SMALL_SPAN,C_SOUT-11,14,RED_NUM);
        // the units under the hubs
        bold(c,"km/h",SX,BY+81,15,SOFT,Paint.Align.CENTER);bold(c,"x1000 r/min",TX,BY+81,15,SOFT,Paint.Align.CENTER);
        bold(c,t("부스트"),SMX,BOY+27,12,SOFT,Paint.Align.CENTER);bold(c,t("냉각수"),SMX,TMY+27,12,SOFT,Paint.Align.CENTER);
        window(c,SX-58,BY+116,SX+58,BY+146);window(c,SMX-42,BY-36,SMX+42,BY+36);   // the odometer's, the gear's
        dot(c,LAMP_X,C_LAMP_Y,15,rim());dot(c,LAMP_X,C_LAMP_Y,12.5f,0xff141210);bold(c,"H",LAMP_X,C_LAMP_Y+5,13,0xff6a4a3c,Paint.Align.CENTER);   // the overheat lamp, dark until 110 °C
    }
    private void dial(Canvas c,float cx,float cy,float rad,float face){dot(c,cx,cy,rad,rim());dot(c,cx,cy,face,0xff08090a);dot(c,cx,cy,face-1.5f,FACE);}
    private void window(Canvas c,float l,float t,float rr,float b){round(c,l-2.5f,t-2.5f,rr+2.5f,b+2.5f,7,rim());round(c,l,t,rr,b,5,WINDOW);}
    private void redArc(Canvas c,float cx,float cy,float rad,float w,float from,float span){
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setColor(col(RED_ZONE));r.set(cx-rad,cy-rad,cx+rad,cy+rad);c.drawArc(r,from-90,span-from,false,p);p.setStyle(Paint.Style.FILL);}
    /** A number on its tick's ray, moved in until its farthest corner is r1 from the pivot: clear of the ticks whatever its width. */
    private void number(Canvas c,String str,float cx,float cy,float deg,float r1,float size,int color){
        Num n=new Num();n.s=str;n.cx=cx;n.cy=cy;n.size=size;n.color=color;n.hw=width(str,size,Typeface.DEFAULT_BOLD)/2;n.hh=size*.35f;
        float x=px(0,1,deg),y=py(0,1,deg),at=r1;
        while(Math.hypot(Math.abs(x*at)+n.hw,Math.abs(y*at)+n.hh)>r1)at-=.25f;
        n.x=x*at;n.y=y*at;nums.add(n);bold(c,str,cx+n.x,cy+n.y+n.hh,size,color,Paint.Align.CENTER);
    }
    private void tick(Canvas c,float cx,float cy,float r0,float len,float deg,float w,int color){line(c,px(cx,r0,deg),py(cy,r0,deg),px(cx,r0-len,deg),py(cy,r0-len,deg),w,color);}
}
