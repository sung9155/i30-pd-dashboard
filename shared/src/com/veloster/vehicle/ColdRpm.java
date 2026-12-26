package com.veloster.vehicle;

/**
 * 냉간 RPM 한계 (owner 2026-12-09): while the engine is cold the rpm gauges carry an amber line at a lower limit, gone once
 * it is warm. The temperature is the oil (slot 1, the ECU's 22 E001 figure) when it has one, else the coolant (slot 2,
 * hscan). Below COLD_C the limit is the 설정 → RPM value (default 3500), between COLD_C and WARM_C it rises straight to
 * the redline, from WARM_C on there is none. Display only: the shift target, the shift lights and the beeps keep the
 * redline (ShiftGuide / RevMatch never read this).
 *
 * Steadiness: the engine thread's Hold moves the temperature only by DEAD_C or more (a reading flickering between two
 * codes, 0.74 / 0.75 °C apart, leaves the line where it is), and the limit is rounded to STEP rpm.
 */
public final class ColdRpm {
    private ColdRpm(){}
    public static final float COLD_C=60,WARM_C=80,DEAD_C=1;
    public static final int DEFAULT=3500,MIN=2500,MAX=5000,STEP=100;
    /** 설정 → RPM → 냉간 한계 (on) and 냉간 RPM (rpm); written on the main thread, read by the engine thread's tick. */
    public static volatile boolean on=true;
    public static volatile int rpm=DEFAULT;
    public static int clamp(int v){return Math.max(MIN,Math.min(MAX,v));}
    /** The limit the screens draw now (0 = none): CarState.cold of the state being drawn. Main thread (renderers, FloatPanel). */
    public static int shown;

    /** The engine temperature: oil first, else coolant; NaN when neither is known. */
    public static float temp(Telemetry.Sample[] s){
        Telemetry.Sample o=s.length>1?s[1]:null,w=s.length>2?s[2]:null;
        if(o!=null&&o.valid&&!Float.isNaN(o.value))return o.value;
        return w!=null&&w.valid?w.value:Float.NaN;
    }
    /** The limit at temperature t (°C) under this redline with the cold limit `cold`: 0 when warm, unknown or not below the redline. */
    public static int limit(float t,float redline,int cold){
        if(Float.isNaN(t)||t>=WARM_C||cold<=0||cold>=redline)return 0;
        float f=Math.max(0,(t-COLD_C)/(WARM_C-COLD_C));
        int r=Math.round((cold+(redline-cold)*f)/STEP)*STEP;
        return r>=redline?0:r;
    }
    /** Still warming up by the cold limit's own reading (oil, else coolant, under WARM_C), with the limit switched on: the
     *  레이스 tab's WARM-UP goes by this too, so the note and the amber line come and go together (owner 12-18 all_dup 7A). */
    public static boolean warming(Telemetry.Sample[] s){float t=temp(s);return on&&!Float.isNaN(t)&&t<WARM_C;}
    /** The limit for this car state with the user's setting (0 = off or none). */
    public static int limit(float t,VehicleProfile p){return on&&p!=null?limit(t,p.redlineFrom(),Math.min(rpm,p.redlineFrom()-STEP)):0;}

    // ---- drawing (main thread): one amber line at the limit, the part of the scale above it tinted ----
    public static final int AMBER=0xffffb020,TINT=0x59ffb020;
    /** Made at the first draw, not when the engine thread's tick first loads this class. */
    private static final class Ink{static final android.graphics.Paint P=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);}
    /** The rpm is at or past the limit shown (a number turns amber; the redline's red still wins where a screen has it). */
    public static boolean over(float rpm){int k=shown;return k>0&&!Float.isNaN(rpm)&&rpm>=k;}
    /** A left-to-right scale l..r of 0..max rpm (t..b its bar): the line sticks out by `out` above and below. */
    public static void hbar(android.graphics.Canvas c,float l,float t,float r,float b,float max,float out){
        int k=shown;if(k<=0||max<=0)return;float x=l+(r-l)*Math.min(1,k/max);
        Ink.P.setStyle(android.graphics.Paint.Style.FILL);Ink.P.setColor(TINT);c.drawRect(x,t,r,b,Ink.P);
        Ink.P.setColor(AMBER);c.drawRect(x-1.5f,t-out,x+1.5f,b+out,Ink.P);
    }
    /** A bottom-to-top scale b..t of 0..max rpm (l..r its column). */
    public static void vbar(android.graphics.Canvas c,float l,float t,float r,float b,float max,float out){
        int k=shown;if(k<=0||max<=0)return;float y=b-(b-t)*Math.min(1,k/max);
        Ink.P.setStyle(android.graphics.Paint.Style.FILL);Ink.P.setColor(TINT);c.drawRect(l,t,r,y,Ink.P);
        Ink.P.setColor(AMBER);c.drawRect(l-out,y-1.5f,r+out,y+1.5f,Ink.P);
    }
    /** The limit's line as an amber rect l,t-r,b, for a screen whose scale is not a plain bar (it places it itself, see at). */
    public static void mark(android.graphics.Canvas c,float l,float t,float r,float b){
        if(shown<=0)return;Ink.P.setStyle(android.graphics.Paint.Style.FILL);Ink.P.setColor(AMBER);c.drawRect(l,t,r,b,Ink.P);
    }
    /** Where the limit falls on 0..max rpm as 0..1, NaN when there is none. */
    public static float at(float max){int k=shown;return k<=0||max<=0?Float.NaN:Math.min(1,k/max);}
    /** A clockwise ring on the oval o (w its stroke width): angle a0 at 0 rpm, a0+sweep at max. From the limit to `to` rpm
     *  (the redline where the screen paints it red, else max) the ring is tinted; an amber tick crosses it at the limit,
     *  sticking out by `out` on each side. Angles on the half degree, as KeyPath.arc (4.2 keeps one texture per arc). */
    public static void arc(android.graphics.Canvas c,android.graphics.RectF o,float a0,float sweep,float max,float to,float w,float out){
        int k=shown;if(k<=0||max<=0||k>=to)return;float a=half(a0+sweep*Math.min(1,k/max)),e=half(a0+sweep*Math.min(1,to/max));
        android.graphics.Paint p=Ink.P;p.setStyle(android.graphics.Paint.Style.STROKE);p.setStrokeWidth(w);p.setColor(TINT);
        if(e>a)c.drawArc(o,a,e-a,false,p);
        double r=Math.toRadians(a);float cx=(o.left+o.right)/2,cy=(o.top+o.bottom)/2,rad=(o.right-o.left)/2,cs=(float)Math.cos(r),sn=(float)Math.sin(r),r0=rad-w/2-out,r1=rad+w/2+out;
        p.setStrokeWidth(Math.max(2,w*.35f));p.setColor(AMBER);c.drawLine(cx+cs*r0,cy+sn*r0,cx+cs*r1,cy+sn*r1,p);p.setStyle(android.graphics.Paint.Style.FILL);
    }
    private static float half(float deg){return Math.round(deg*2)/2f;}
    /** "냉간 3500" in amber at x, y (baseline). */
    public static void label(android.graphics.Canvas c,float x,float y,float size,android.graphics.Paint.Align a){
        int k=shown;if(k<=0)return;size=NumText.least(size,x,y,NumText.LEAST_DP);
        Ink.P.setStyle(android.graphics.Paint.Style.FILL);Ink.P.setColor(AMBER);Ink.P.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);Ink.P.setTextSize(size);Ink.P.setTextAlign(a);
        String w=com.veloster.i18n.UiText.t("냉간");
        if(k!=labelRpm||w!=labelWord){labelRpm=k;labelWord=w;labelText=w+" "+k;}   // made when it changes, not every frame
        float tw=Ink.P.measureText(labelText),l=a==android.graphics.Paint.Align.LEFT?x:a==android.graphics.Paint.Align.RIGHT?x-tw:x-tw/2;
        Ink.P.setColor(0xcc000000);c.drawRect(l-3,y-size,l+tw+3,y+size*0.3f,Ink.P);   // a dark backing: readable over lit bars
        Ink.P.setColor(AMBER);c.drawText(labelText,x,y,Ink.P);
    }
    private static int labelRpm;private static String labelWord,labelText;

    /** The temperature as the line follows it: moves only by DEAD_C or more. One per thread (the engine's tick keeps one). */
    public static final class Hold{
        private float held=Float.NaN;
        public float temp(float t){
            if(Float.isNaN(t)||Float.isNaN(held)||Math.abs(t-held)>=DEAD_C)held=t;
            return held;
        }
    }
}
