package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import java.util.Locale;

/** Flat race-dash page in the F1 palette, laid out like an aftermarket racing display: body status strip and shift
 * bar on top; RPM, boost (with session peak) and a 2x2 temperature/pedal grid on the left; gear and G in the middle;
 * speed, a TPMS corner grid and a steering cell on the right (a 6MT adds a clutch cell left of the brake bar, a
 * diesel shows DPF in the SPARK slot); a trip line at the bottom (an acceleration-run banner while one runs).
 * Brake pressure has its own bar cell under RPM and the
 * accelerator pedal its own bar cell under speed; fuel flow is text only (it follows pedal, load and rpm, so a second bar adds little). Only received samples; missing ones show a dash. */
public final class RaceRenderer {
    /** Every colour as before B (Look.info, owner 12-19 item 356): B's shapes, the old colours. */
    private static int T(int c){return Look.info(c);}
    private static int D(){return Theme.current().danger;}
    private final Paint p=new Paint(3);
    private final RectF r=new RectF();
    private final KeyPath path=new KeyPath();private final Path cellPath=new Path();
    private final RectF cellRect=new RectF();
    public static final int PANEL=0xff101315,LINE=0xff303638,TRACK=0xff1d2326,BLUE=0xffa4d9ef,WHITE=0xffe1edf2,MUTED=0xff91a5ae,
        RED=0xffff4059,AMBER=0xffffb84d,GREEN=0xff3ddc84,BG=0xff040506;
    private static final float TIRE_LOW=30,TIRE_CRIT=26;
    private static final long BLINK_MS=100,POP_MS=150,TURN_MS=350;
    private static final float STEER_TOP=320,L=12,R=788,LC=300,CL=308,CR=492,RC=500,TOP=104,BOT=448;
    private Telemetry.Sample[] s;
    private DriveStats st;
    private ShiftGuide.Cue cue;
    private VehicleProfile prof=VehicleProfile.PETROL_DCT;
    private long now,popAt=Long.MIN_VALUE/2,turnLeftAt=Long.MIN_VALUE/2,turnRightAt=Long.MIN_VALUE/2;
    private int lastGear;
    private boolean mediaOn;
    private MediaState.Snapshot music;
    private Bitmap artwork;

    // ---- still layer (2026-12-05): PitRenderer draws what does not move (panels, captions, units, empty bar blocks, the G grid)
    // once into a bitmap (STILL), then each frame only what moves over it (LIVE); ALL draws both as before. An element whose
    // background moves (a lit status block, a hot clutch cell, the gear box, DPF) is drawn whole in LIVE (forceLive).
    public static final int ALL=0,STILL=1,LIVE=2;
    public int layer;private boolean forceLive;
    /** The still part of an element is drawn now. */
    private boolean sp(){return layer==ALL||(layer==STILL)!=forceLive;}
    /** The moving part of an element is drawn now. */
    private boolean lp(){return layer!=STILL;}
    /** What the still layer depends on besides the theme (PitRenderer adds it): the layout the profile and the tiles pick. */
    public int stillKey(VehicleProfile profile,boolean dctTemps){
        int k=profile.trans.ordinal()*7+profile.fuel.ordinal();k=k*31+(dctTemps?1:0);k=k*31+System.identityHashCode(Typeface.DEFAULT);
        for(int i=0;i<Tiles.RECTS[Tiles.RACE].length;i++){int sig=Tiles.signal(Tiles.RACE,i,profile);k=k*31+sig;if(sig>=0)k=k*31+Tiles.caption(sig).hashCode()+Tiles.unit(sig).hashCode();}
        int[] col={PANEL,LINE,TRACK,MUTED,WHITE,BLUE,BG};for(int x:col)k=k*31+T(x);
        return k;
    }
    private float v(int i){return i>=0&&i<s.length&&s[i].valid&&!Float.isNaN(s[i].value)&&!Float.isInfinite(s[i].value)?Telemetry.displayValue(i,s[i].value):Float.NaN;}
    private static String fmt(String f,float x){return Float.isNaN(x)?"—":Telemetry.format(f,x);}

    /** cue/target come from the F1 tab's shift target (ShiftGuide); now drives the blink and the upshift pop. */
    public void draw(Canvas c,Telemetry.Sample[] samples,ShiftGuide.Cue shiftCue,long frameTime,DriveStats stats,VehicleProfile profile,boolean media,MediaState.Snapshot track,Bitmap cover){
        s=samples;cue=shiftCue;now=frameTime;st=stats;prof=profile;mediaOn=media;music=track;artwork=cover;
        float gv=v(8);int gi=Float.isNaN(gv)?0:(int)gv;
        if(gi>=1&&gi<=8){if(lastGear>0&&gi!=lastGear)popAt=now;lastGear=gi;}
        status(c);shiftBar(c);
        float rpm=v(0),boost=v(Telemetry.BOOST);
        float brake=v(10),pedal=v(9);
        int matched=RevMatch.matched(s,prof);   // 6MT, clutch in: the blip sits on a lower gear's rpm
        cell(c,"RPM",fmt("%.0f",RpmText.step(rpm)),"rpm",L,TOP,LC,184,48,matched>0?GREEN:!Float.isNaN(rpm)&&rpm>=prof.redline?RED:ColdRpm.over(rpm)?AMBER:WHITE);
        if(lp())ColdRpm.label(c,LC-8,TOP+16,12,Paint.Align.RIGHT);   // 냉간 한계: no rpm scale here, the number turns amber past it
        // 6MT: the clutch sits left of the brake, in pedal order (clutch | brake | gear | accel).
        boolean mt=prof.trans==VehicleProfile.Trans.MT;
        // 7DCT: both clutch temperatures (odd / even gears) in the same place, once the TCU answers (nothing moves before that).
        float odd=v(Telemetry.CLUTCH_ODD),even=v(Telemetry.CLUTCH_EVEN);boolean dct=!mt&&!(Float.isNaN(odd)&&Float.isNaN(even));
        if(lp()){if(mt)clutch(c);else if(dct)clutchTemps(c,odd,even);}   // their cell fills when pressed / hot
        bar(c,"BRAKE",fmt("%.1f",brake)+" bar",mt||dct?L+76:L,LC,brake/100,RED,true);
        boost(c,boost);
        // Four tiles, hold one to pick what it shows (Tiles): coolant, intake, throttle and spark by default (a diesel: the DPF).
        for(int i=0;i<Tiles.RECTS[Tiles.RACE].length;i++)raceTile(c,Tiles.RECTS[Tiles.RACE][i],Tiles.signal(Tiles.RACE,i,prof));
        gear(c);gforce(c);
        // SPEED and ACCEL stay full in both modes so they mirror RPM and BRAKE on the left (symmetric pairs).
        cell(c,"SPEED",fmt("%.0f",v(7)),"km/h",RC,TOP,R,184,48,WHITE);
        if(sp())text(c,mediaOn?"✕":"♪",R-10,TOP+16,12,mediaOn?WHITE:MUTED,Paint.Align.RIGHT);   // tap the SPEED cell to toggle the music panel
        bar(c,"ACCEL "+fmt("%.0f",pedal)+" %","FUEL "+fmt("%.1f",v(Telemetry.FUEL_RATE))+" L/h",RC,R,Glide.bar(9,pedal)/100,BLUE,false);   // the bar glides, the number does not
        if(mediaOn){if(lp())mediaPanel(c);}         // music fills the TPMS/steering area; those two go compact inside it (PitRenderer keeps no still layer with it)
        else{tires(c);steering(c);}
        trip(c);
        // Shift point reached: the whole page edge blinks with the bar and the gear box. Last (2026-12-05: it was under the trip
        // line's box, which a still page draws under it; on top in both, the edge's bottom row is red again)
        if(lp()&&cue.shift&&blink()&&!ClusterKit.phone){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);p.setColor(T(RED));c.drawRect(3,55,797,478,p);p.setStyle(Paint.Style.FILL);}
    }
    /** box() for a panel that is PANEL at rest and `fill` when lit: the panel still, the lit fill over it live. */
    private void panelBox(Canvas c,float l,float t,float rr,float b,int fill){
        if(layer==ALL||forceLive){if(sp()||lp())box(c,l,t,rr,b,fill);}
        else if(layer==STILL)box(c,l,t,rr,b,PANEL);
        else if(fill!=PANEL)box(c,l,t,rr,b,fill);
    }
    /** Dedicated race + music layout for the right column: speed/accel/TPMS/steering kept compact on top, a
     * now-playing panel (cover, track, progress, prev/play/next) below. Left and centre stay as the normal race
     * page, so nothing is lost. Tap the SPEED row (✕) to close; buttons send prev/play/next. */
    private void mediaPanel(Canvas c){
        box(c,RC,232,R,BOT,0xff0c1a20);
        // TPMS and steering give up their cells to the music panel, so keep them as a compact header line.
        text(c,"TPMS "+fmt("%.0f",v(Telemetry.TPMS_FL))+" "+fmt("%.0f",v(Telemetry.TPMS_FR))+" "+fmt("%.0f",v(Telemetry.TPMS_RL))+" "+fmt("%.0f",v(Telemetry.TPMS_RR))+tyreTempsLine(),RC+12,252,11,MUTED,Paint.Align.LEFT);
        text(c,"STEER "+fmt("%+.1f",v(13))+"°",R-12,252,11,MUTED,Paint.Align.RIGHT);
        box(c,RC+12,262,R-12,263,LINE);
        text(c,"♪ "+(music==null||music.source.length()==0?"MEDIA":music.source),RC+12,284,11,BLUE,Paint.Align.LEFT);
        cover(c,RC+12,294,80);
        ellipsis(c,music==null||music.title.length()==0?"—":music.title,RC+102,314,16,R-(RC+102)-12,WHITE);
        ellipsis(c,music==null||music.artist.length()==0?"—":music.artist,RC+102,334,12,R-(RC+102)-12,MUTED);
        if(music!=null&&music.hasProgress()){
            text(c,MediaState.time(music.positionMs)+" / "+MediaState.time(music.durationMs),RC+102,358,11,WHITE,Paint.Align.LEFT);
            box(c,RC+102,366,R-12,369,LINE);box(c,RC+102,366,RC+102+(R-(RC+102)-12)*music.progress(),369,BLUE);
        }
        String[] lab={"◁◁",music!=null&&music.playState==1?"❚❚":"▶","▷▷"};int n=MediaState.keys(music);
        for(int i=0;i<n;i++){float[] e=MediaState.keyX(KEY_L,KEY_R,n,i);mbtn(c,e[0],410,e[1]-e[0],lab[MediaState.keyCmd(n,i)+1]);}
    }
    /** The music panel's ◁◁ ▶/❚❚ ▷▷ (x edges; VehicleDash.RACE_PREV.. taps them), drawn as MediaState.keys says. */
    static final float[] KEY_L={508,598,694},KEY_R={594,690,782};
    private void mbtn(Canvas c,float x,float y,float w,String label){
        box(c,x,y,x+w,y+30,PANEL);
        text(c,label,x+w/2,y+20,15,BLUE,Paint.Align.CENTER);
    }
    private void cover(Canvas c,float x,float y,float size){
        p.setStyle(Paint.Style.FILL);p.setColor(T(0xff0b0f12));c.drawRect(x,y,x+size,y+size,p);
        if(artwork!=null){
            float scale=Math.min(size/artwork.getWidth(),size/artwork.getHeight());
            float cw=artwork.getWidth()*scale,ch=artwork.getHeight()*scale;
            r.set(x+(size-cw)/2,y+(size-ch)/2,x+(size+cw)/2,y+(size+ch)/2);c.drawBitmap(artwork,null,r,p);
        }else text(c,"♪",x+size/2,y+size/2+size*0.16f,size*0.42f,MUTED,Paint.Align.CENTER);
    }
    private void ellipsis(Canvas c,String str,float x,float y,float size,float width,int color){
        p.setTypeface(Typeface.DEFAULT);p.setTextSize(size);
        String t=str;
        if(p.measureText(t)>width){   // binary search: a 256-char title costs ~8 measurements, not ~250, every frame
            int lo=0,hi=t.length();while(lo<hi){int m=(lo+hi+1)/2;if(p.measureText(t.substring(0,m)+"…")<=width)lo=m;else hi=m-1;}
            if(lo>0&&Character.isHighSurrogate(t.charAt(lo-1)))lo--;   // never split an emoji
            t=t.substring(0,lo)+"…";}
        text(c,t,x,y,size,color,Paint.Align.LEFT);
    }
    private void box(Canvas c,float l,float t,float rr,float b,int fill){
        // square cells with their frame as before B: the screen is full of numbers (owner 12-19 item 356)
        if(ThemeShapes.cell(c,p,cellPath,cellRect,l,t,rr,b,T(fill),T(LINE)))return;
        p.setStyle(Paint.Style.FILL);p.setColor(T(fill));c.drawRect(l,t,rr,b,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(T(LINE));c.drawRect(l+.5f,t+.5f,rr-.5f,b-.5f,p);p.setStyle(Paint.Style.FILL);
    }
    /** Caption top-left, value right-aligned at the bottom with a small unit. */
    /** DPF cell: the regeneration trigger (how close the next regeneration is) big, delta pressure and temperature
     *  small on the left; amber with DPF REGEN while one runs. Each reads "—" until the ECU answers (unconfirmed on a PD diesel). */
    private void dpf(Canvas c,float l,float t,float rr,float b){
        float tr=v(Telemetry.DPF_TRIGGER),dp=v(Telemetry.DPF_DP),tp=v(Telemetry.DPF_TEMP);boolean regen=v(Telemetry.DPF_REGEN)>0;int ink=regen?AMBER:WHITE;
        // the big number: soot g, else the trigger %, else the delta pressure (Tiles.dpfLead); ΔP small unless it is the big one
        int k=Tiles.dpfLead(v(Telemetry.DPF_SOOT),tr,dp);
        cell(c,regen?"DPF REGEN":k==Telemetry.DPF_DP?"DPF ΔP":k==Telemetry.DPF_SOOT&&Float.isNaN(v(Telemetry.DPF_SINCE_KM))&&Float.isNaN(v(Telemetry.DPF_AVG_KM))?"DPF SOOT":"DPF",Tiles.text(k,v(k)),Telemetry.UNITS[k],l,t,rr,b,24,ink);
        if(k!=Telemetry.DPF_DP)text(c,"ΔP "+fmt("%.1f",dp),l+8,t+35,13,Float.isNaN(dp)?MUTED:ink,Paint.Align.LEFT);   // delta pressure, kPa
        // Top right (not while regenerating, the caption then just "DPF" so they never meet): km since the last regeneration, else the ECU's average between them;
        // with both, they take turns every 3 s. Whole km cut down, as a DAG3 shows it (298.86 -> 298).
        float since=v(Telemetry.DPF_SINCE_KM),avg=v(Telemetry.DPF_AVG_KM);
        boolean avgTurn=Float.isNaN(since)||(!Float.isNaN(avg)&&now/3000%2==1);
        boolean split=false;for(int i=0;i<Tiles.RECTS[Tiles.RACE].length;i++)split|=Tiles.signal(Tiles.RACE,i,prof)==Tiles.EXHAUST;
        if(!regen&&!(Float.isNaN(since)&&Float.isNaN(avg))){String km=(avgTurn?"AVG ":"LAST ")+fmt("%.0f",avgTurn?avg:(float)Math.floor(since))+"km";
            text(c,km,rr-8,t+16,11,MUTED,Paint.Align.RIGHT);}   // top right; the caption shortens to "DPF" (the g says soot)
        if(!split)text(c,fmt("%.0f",tp)+" °C",l+8,t+52,13,Float.isNaN(tp)?MUTED:ink,Paint.Align.LEFT);   // the EXHAUST tile has it
    }
    private final String[] stripName=new String[10];private final float[] stripW=new float[10],stripSize=new float[10];   // status(): each lamp word's fitted size
    private void cell(Canvas c,String caption,String value,String unit,float l,float t,float rr,float b,float size,int color){
        if(sp()){box(c,l,t,rr,b,PANEL);
            text(c,caption,l+8,t+16,12,MUTED,Paint.Align.LEFT);
            text(c,unit,rr-8,b-10,12,MUTED,Paint.Align.RIGHT);}
        if(!lp())return;
        p.setTypeface(Typeface.DEFAULT);p.setTextSize(12);float uw=p.measureText(unit);   // the face text() drew the unit in: in LIVE the unit was not drawn and the paint still held the last value's face
        float room=rr-14-uw-(l+8),w=rwidth(value,size);   // six record cells are ~123 px: 6242 or +1.52 at 38 px ran into the next cell
        rnumber(c,value,rr-14-uw,b-10,w>room?size*room/w:size,color);
        if(color==D())ThemeShapes.ring(c,p,l,t,rr,b);
    }
    /** Bar cell (188..228) under RPM/speed: caption left, reading right, a 30-block bar (F1 pedal style).
     * fromRight fills right to left (brake), mirroring the accelerator across the gear column. */
    private void bar(Canvas c,String caption,String reading,float l,float rr,float fraction,int color,boolean fromRight){
        if(sp())box(c,l,188,rr,228,PANEL);
        if(lp()){text(c,caption,l+8,204,12,MUTED,Paint.Align.LEFT);   // the accelerator's caption carries its reading
            text(c,reading,rr-8,204,12,WHITE,Paint.Align.RIGHT);}
        int n=30,lit=Float.isNaN(fraction)?0:Math.round(Math.max(0,Math.min(1,fraction))*n);float w=(rr-l-16-2*(n-1))/n;
        for(int k=0;k<n;k++){boolean on=(fromRight?n-1-k:k)<lit;if(layer==STILL?false:layer==LIVE?!on:false)continue;   // still: every block unlit; live: the lit ones
            p.setColor(T(on&&layer!=STILL?color:TRACK));c.drawRect(l+8+k*(w+2),210,l+8+k*(w+2)+w,222,p);}
    }
    /** Body/lamp strip between the turn arrows: grey caption when idle, a coloured block when the state is active. What changes
     *  while driving first (drive mode, the stability switches, brake, park brake, wiper), then what only changes parked (doors,
     *  trunk, hood). TCS / ESC light when switched OFF (amber / danger); an ABS warning lamp takes the ESC block. */
    private void status(Canvas c){
        float wiper=v(Telemetry.WIPER),mode=v(Telemetry.DRIVE_MODE),dl=v(Telemetry.DOOR_DRIVER),dr=v(Telemetry.DOOR_PASSENGER),abs=v(Telemetry.ABS);
        if(v(Telemetry.TURN_LEFT)>0)turnLeftAt=now;
        if(v(Telemetry.TURN_RIGHT)>0)turnRightAt=now;
        boolean openL=dl>0,openR=dr>0,absWarn=abs>0;
        float brake=v(Telemetry.BRAKE_SWITCH),bar=v(10),door=openL||openR?1:Float.isNaN(dl)&&Float.isNaN(dr)?Float.NaN:0;
        if(!Float.isNaN(brake)||!Float.isNaN(bar))brake=Telemetry.braking(brake,bar)?1:0;
        float tcs=v(Telemetry.TCS),esc=absWarn?1:v(Telemetry.ESC);
        String[] name={Float.isNaN(mode)?"MODE":Telemetry.driveModeLabel((int)mode),tcs>0?"TCS OFF":"TCS",absWarn?"ABS":esc>0?"ESC OFF":"ESC","BRAKE","PARK",
            "WIPER"+(Float.isNaN(wiper)?"":" "+Telemetry.label(Telemetry.WIPER,wiper)),openL&&openR?"DOORS":openR?"DOOR R":openL?"DOOR L":"DOOR","TRUNK","HOOD","ENGINE"};
        float[] val={mode,tcs,esc,brake,v(Telemetry.PARK_BRAKE),wiper,door,v(Telemetry.TRUNK),v(Telemetry.HOOD),v(Telemetry.MIL)};
        int[] on={0,AMBER,D(),AMBER,D(),BLUE,D(),D(),D(),AMBER};   // the park brake and anything open are warnings; the last cell is the engine lamp
        int mil=name.length-1;   // the engine lamp cell: the glyph, not a word
        int n=name.length;float aw=32,sl=L+aw+4,sr=R-aw-4,w=(sr-sl-4*(n-1))/n;
        for(int i=0;i<n;i++){
            float l=sl+i*(w+4),x=val[i];
            int fill=i==0?(x==1?RED:x==3?GREEN:0):!Float.isNaN(x)&&x>0?on[i]:0;
            panelBox(c,l,56,l+w,80,fill!=0?fill:PANEL);if(lp()&&fill==D())ThemeShapes.ring(c,p,l,56,l+w,80);
            if(!lp())continue;
            if(i==mil){MilLamp.draw(c,l+w/2,68,18,fill!=0?BG:Float.isNaN(x)?0xff4a5860:MUTED);continue;}
            float size;if(name[i].equals(stripName[i])&&w==stripW[i])size=stripSize[i];   // the words change only with the state: not measured each frame
            else{size=12;p.setTypeface(Typeface.DEFAULT);p.setTextSize(size);while(size>9&&p.measureText(name[i])>w-6){size-=.5f;p.setTextSize(size);}   // WIPER HIGH in a tenth of the strip
                stripName[i]=name[i];stripW[i]=w;stripSize[i]=size;}
            text(c,name[i],l+w/2,73,size,fill!=0?BG:Float.isNaN(x)?0xff4a5860:MUTED,Paint.Align.CENTER);
        }
        if(!lp())return;
        turnArrow(c,L,L+aw,true,now-turnLeftAt<900);
        turnArrow(c,R-aw,R,false,now-turnRightAt<900);
    }
    /** Turn-signal arrow at a strip end: amber and blinking while the signal is engaged, otherwise a dim idle arrow. */
    private void turnArrow(Canvas c,float l,float rr,boolean left,boolean active){
        box(c,l,56,rr,80,active?mix(AMBER,PANEL,0.25f):PANEL);
        boolean lit=active&&(now/TURN_MS)%2==0;
        p.setStyle(Paint.Style.FILL);p.setColor(T(lit?AMBER:active?0xff6a5326:0xff3a4650));
        float cy=68,tip=left?l+7:rr-7,base=left?rr-8:l+8;
        path.reset();path.moveTo(tip,cy);path.lineTo(base,cy-8);path.lineTo(base,cy+8);path.close();
        c.drawPath(path.kept(),p);
    }
    private boolean blink(){return (now/BLINK_MS)%2==0;}
    private static int mix(int a,int b,float t){
        int o=0xff000000;for(int sh=0;sh<24;sh+=8){int x=(a>>sh)&255,y=(b>>sh)&255;o|=Math.round(y+(x-y)*t)<<sh;}return o;
    }
    /** Steering-wheel style shift lights: both ends fill toward the middle over the last quarter below the shift
     * target (ShiftGuide's 15 LEDs: 1500 rpm at 6000), green -> amber -> red; at the target the whole bar blinks blue. */
    private void shiftBar(Canvas c){
        int n=40,half=n/2,lit=Math.round(cue.leds/15f*half);float w=(R-L-2*(n-1))/n;
        for(int i=0;i<n;i++){int d=i<half?i:n-1-i;
            int col=layer==STILL?TRACK:cue.shift?(blink()?BLUE:TRACK):d<lit?(d<8?GREEN:d<15?AMBER:RED):TRACK;if(layer==LIVE&&col==TRACK)continue;   // still: all dark; live: the lit ones
            p.setColor(T(col));
            c.drawRect(L+i*(w+2),86,L+i*(w+2)+w,98,p);}
    }
    private void boost(Canvas c,float boost){
        cell(c,"BOOST",fmt("%+.2f",boost),"bar",L,232,LC,316,36,WHITE);
        if(lp())text(c,"MAX "+fmt("%+.2f",st.maxBoost),LC-8,248,12,MUTED,Paint.Align.RIGHT);
        // -0.2 bar up to the boost top (2.0, wider on a tuned car), lit from 0 toward the value (owner 12-16: -0.2 like every boost scale).
        float top=st==null?DriveStats.boostTop(Float.NaN):st.boostTop(),span=top-BoostCluster.LO;
        float x0=L+8,x1=LC-8,y=256,zero=x0+(x1-x0)*-BoostCluster.LO/span;
        if(sp()){p.setColor(T(TRACK));c.drawRect(x0,y,x1,y+8,p);}
        if(lp()&&!Float.isNaN(boost)){float x=x0+(x1-x0)*Math.max(0,Math.min(1,(Glide.bar(Telemetry.BOOST,boost)-BoostCluster.LO)/span));   // the bar glides, the number does not
            p.setColor(T(boost>=top*0.8f?RED:boost>=0?BLUE:MUTED));c.drawRect(Math.min(zero,x),y,Math.max(zero,x),y+8,p);}
        if(lp()){p.setColor(T(WHITE));c.drawRect(zero-1,y-3,zero+1,y+11,p);}   // live, over the bar (drawn twice its soft edges would darken)
    }
    private void gear(Canvas c){
        if(!lp())return;   // its box blinks and pops: all of it moves
        // Upshift pop: the box flashes white and the numeral shrinks back to size over POP_MS.
        float pop=Math.max(0,1-(now-popAt)/(float)POP_MS);
        int fill=cue.shift?(blink()?RED:BLUE):BLUE;
        box(c,CL,TOP,CR,332,pop>0?mix(WHITE,fill,pop):fill);
        // Last 300 rpm before the target: a red rim that thickens toward the shift point.
        if(!cue.shift&&cue.leds>=13){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2+(cue.leds-12)*2);p.setColor(T(RED));
            c.drawRect(CL+3,TOP+3,CR-3,329,p);p.setStyle(Paint.Style.FILL);}
        float gear=v(8),sel=v(Telemetry.GEAR_SELECTOR);
        String shown=Telemetry.gearText(gear,sel,prof);int code=Telemetry.selector(sel,gear,prof);
        text(c,"GEAR",(CL+CR)/2,TOP+20,13,BG,Paint.Align.CENTER);
        int save=c.save();c.clipRect(CL,TOP,CR,332);  // the pop never spills out of the gear box
        text(c,shown,(CL+CR)/2,300,shown.length()>1?120*(1+.1f*pop):170*(1+.25f*pop),BG,Paint.Align.CENTER);
        c.restoreToCount(save);
        long cool=st.coolDownLeft();
        String hint=Telemetry.shiftHint(v(Telemetry.SHIFT_HINT));  // 6MT: the cluster's shift recommendation
        String note=cue.shift?"SHIFT ▲":cool>0?"COOL-DOWN "+clock(cool):st.warmUp?"WARM-UP":!hint.isEmpty()?"SHIFT "+hint:code<0?"":Telemetry.selectorLabel(code);
        // The ECU's shift hint on a red band, so it stands out from the cyan box without the app's own blinking SHIFT cue.
        boolean ecuHint=!cue.shift&&cool<=0&&!st.warmUp&&!hint.isEmpty();
        if(ecuHint){p.setStyle(Paint.Style.FILL);p.setColor(T(RED));c.drawRect(CL+6,307,CR-6,330,p);}
        text(c,note,(CL+CR)/2,324,cue.shift?16:14,ecuHint?WHITE:cue.shift?BG:cool>0||st.warmUp?Theme.current().readableOn(T(BLUE),D()):BG,Paint.Align.CENTER);
    }
    private void gforce(Canvas c){
        float gx=v(11),gy=v(12);boolean ok=!Float.isNaN(gx)&&!Float.isNaN(gy);
        float cx=CL+52,cy=(336+BOT)/2f,rad=42;
        if(sp()){box(c,CL,336,CR,BOT,PANEL);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(T(LINE));c.drawCircle(cx,cy,rad,p);c.drawCircle(cx,cy,rad/2,p);
            c.drawLine(cx-rad,cy,cx+rad,cy,p);c.drawLine(cx,cy-rad,cx,cy+rad,p);p.setStyle(Paint.Style.FILL);}
        if(!lp())return;
        // Session peak G as a ring, then the last ~2 s of points fading in toward the live dot.
        if(!Float.isNaN(st.maxG)&&st.maxG>0.05f){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);p.setColor(T(0x99ff4059));
            c.drawCircle(cx,cy,Math.min(1,st.maxG/1.2f)*rad,p);p.setStyle(Paint.Style.FILL);}
        for(int i=0,n=st.trailCount();i<n;i++){p.setColor(T(((40+180*i/Math.max(1,n))<<24)|(BLUE&0xffffff)));
            c.drawCircle(cx+clampG(st.trailX(i))*rad,cy+clampG(st.trailY(i))*rad,2.5f,p);}
        if(ok){p.setColor(T(RED));c.drawCircle(cx+clampG(gx)*rad,cy+clampG(gy)*rad,5,p);}   // braking (-) up
        text(c,"G  MAX "+fmt("%.2f",st.maxG),CR-8,352,12,MUTED,Paint.Align.RIGHT);
        text(c,ok?Fmt.f("%.2f",(float)Math.sqrt(gx*gx+gy*gy)):"—",CR-8,392,30,WHITE,Paint.Align.RIGHT);
        text(c,"LAT "+fmt("%+.2f",gx),CR-8,416,12,MUTED,Paint.Align.RIGHT);
        text(c,"LON "+fmt("%+.2f",gy),CR-8,434,12,MUTED,Paint.Align.RIGHT);
    }
    /** TPMS grid: four tyres around a body outline, pressure at each corner, amber/red when low. The cell ends at 316
     * like BOOST on the left, so the right column's seams line up with the left one's. */
    private void tires(Canvas c){
        float cx=(RC+R)/2,cy=(232+STEER_TOP-4)/2f+6,bw=34,bh=54,tw=16,th=22;
        if(sp()){box(c,RC,232,R,STEER_TOP-4,PANEL);
            text(c,"TPMS",RC+8,248,12,MUTED,Paint.Align.LEFT);text(c,"psi",R-8,248,12,MUTED,Paint.Align.RIGHT);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(T(MUTED));r.set(cx-bw/2,cy-bh/2,cx+bw/2,cy+bh/2);c.drawRoundRect(r,8,8,p);p.setStyle(Paint.Style.FILL);}
        if(!lp())return;
        int[] sig={Telemetry.TPMS_FL,Telemetry.TPMS_FR,Telemetry.TPMS_RL,Telemetry.TPMS_RR};
        for(int i=0;i<4;i++){
            boolean right=i%2==1,rear=i>=2;float val=v(sig[i]);
            float tx=right?cx+bw/2+4:cx-bw/2-4-tw,ty=rear?cy+bh/2-th-2:cy-bh/2+2;
            p.setColor(T(Float.isNaN(val)?TRACK:val<TIRE_CRIT?D():val<TIRE_LOW?AMBER:Theme.current().dangerRing?WHITE:BLUE));r.set(tx,ty,tx+tw,ty+th);c.drawRoundRect(r,3,3,p);   // amber: a normal tyre must not look like a warning
            if(!Float.isNaN(val)&&val<TIRE_CRIT)ThemeShapes.ring(c,p,tx-3,ty-3,tx+tw+3,ty+th+3);
            text(c,fmt("%.0f",val),right?R-12:RC+12,ty+th-1,24,WHITE,right?Paint.Align.RIGHT:Paint.Align.LEFT);
            float tt=v(Telemetry.TIRE_TEMP_FL+i);
            if(!Float.isNaN(tt))text(c,fmt("%.0f",tt)+"°",right?R-12-38:RC+12+38,ty+th-1,12,MUTED,right?Paint.Align.RIGHT:Paint.Align.LEFT);   // °C of the same tyre, inside its pressure
        }
    }
    /** " | 20 20 16 16C" once the BCM has answered with tyre temperatures, else nothing. */
    private String tyreTempsLine(){
        boolean any=false;StringBuilder b=new StringBuilder(" | ");
        for(int k=0;k<4;k++){float t=v(Telemetry.TIRE_TEMP_FL+k);if(!Float.isNaN(t))any=true;b.append(k>0?" ":"").append(Tiles.tyreTemp(t));}
        return any?b.append("C").toString():"";
    }
    private void raceTile(Canvas c,float[] r,int sig){
        float l=r[0],t=r[1],rr=r[2],b=r[3];
        if(sig==Tiles.DPF){if(lp()){forceLive=true;dpf(c,l,t,rr,b);forceLive=false;}return;}   // its caption and colour follow the regeneration
        if((sig==Tiles.TIRES||sig==Tiles.CLUTCH||sig==Tiles.EXHAUST)&&!lp())return;   // drawn whole, live: the cell fills when hot
        if(sig==Tiles.TIRES||sig==Tiles.CLUTCH||sig==Tiles.EXHAUST){   // several values: two lines under the caption
            boolean tyres=sig==Tiles.TIRES,egt=sig==Tiles.EXHAUST;float o=v(Telemetry.CLUTCH_ODD),e=v(Telemetry.CLUTCH_EVEN);
            boolean hot=!tyres&&!egt&&(Telemetry.clutchLevel(o)==2||Telemetry.clutchLevel(e)==2);
            boolean regen=egt&&v(Telemetry.DPF_REGEN)>0;
            box(c,l,t,rr,b,hot?D():PANEL);text(c,tyres?"TPMS psi":egt?"EXHAUST":"CLUTCH",l+8,t+16,12,hot?BG:MUTED,Paint.Align.LEFT);
            for(int k=0;k<(tyres?4:2);k++){
                int sigk=tyres?Telemetry.TPMS_FL+k:egt?(k==0?Telemetry.DPF_TEMP:Telemetry.EGT_CAT):k==0?Telemetry.CLUTCH_ODD:Telemetry.CLUTCH_EVEN;float val=v(sigk);int lv=regen?1:Tiles.level(sigk,val);
                float x=tyres?(k%2==0?l+(rr-l)*0.45f:rr-10):rr-28,y=t+(tyres?(k<2?36:56):(k==0?36:56));   // temperatures: °C after the number
                if(!tyres)text(c,egt?(k==0?"DPF":"CAT"):k==0?"ODD":"EVEN",l+8,y,11,hot?BG:MUTED,Paint.Align.LEFT);
                text(c,fmt("%.0f",val),x,y,17,hot?BG:lv==2?D():lv==1?AMBER:WHITE,Paint.Align.RIGHT);
                if(tyres){float tt=v(Telemetry.TIRE_TEMP_FL+k);if(!Float.isNaN(tt))text(c,fmt("%.0f",tt)+"°",x+4,y,10,MUTED,Paint.Align.LEFT);}   // °C right after the pressure
                if(!tyres)text(c,"°C",rr-8,y,11,hot?BG:MUTED,Paint.Align.RIGHT);
            }
            return;
        }
        float val=Tiles.value(sig,s,st);int lv=Tiles.level(sig,val);
        cell(c,Tiles.caption(sig),Tiles.text(sig,val),Tiles.unit(sig),l,t,rr,b,26,lv==2?D():lv==1?AMBER:(sig>=0&&sig<s.length&&Telemetry.old(s[sig],sig)?MUTED:WHITE));
        Telemetry.Peak pk=Telemetry.peak(sig);String mx=pk==null||!lp()?null:pk.text(false,true);
        if(mx!=null){p.setTypeface(Typeface.DEFAULT);p.setTextSize(12);float room=rr-l-22-p.measureText(Tiles.caption(sig));p.setTextSize(10);
            if(p.measureText(mx)>room)mx=pk.text(false,false);   // TORQUE leaves no room for the rpm
            text(c,mx,rr-8,t+16,10,MUTED,Paint.Align.RIGHT);}   // power / torque: this drive's peak opposite the caption
    }
    /** 6MT clutch pedal (EMS12 CLU_ACK as received), left of the brake bar: pressed fills the cell in the accent. */
    private void clutch(Canvas c){
        float v=v(Telemetry.CLUTCH);boolean in=v>0;
        box(c,L,188,L+72,228,in?BLUE:PANEL);
        text(c,"CLUTCH",L+36,204,11,in?BG:MUTED,Paint.Align.CENTER);
        text(c,Float.isNaN(v)?"—":in?"IN":"OUT",L+36,222,15,in?BG:MUTED,Paint.Align.CENTER);
    }
    /** 7DCT clutch temperatures, odd-gear clutch over even-gear clutch, left of the brake bar like the 6MT clutch pedal.
     *  Levels: Telemetry.clutchLevel; at red the whole cell fills, like the 6MT clutch cell does when pressed. */
    private void clutchTemps(Canvas c,float odd,float even){
        boolean hot=Telemetry.clutchLevel(odd)==2||Telemetry.clutchLevel(even)==2;
        box(c,L,188,L+72,228,hot?D():PANEL);
        clutchRow(c,"ODD",odd,205,hot);clutchRow(c,"EVEN",even,223,hot);
    }
    private void clutchRow(Canvas c,String name,float t,float y,boolean filled){
        int lv=Telemetry.clutchLevel(t),ink=filled?BG:Float.isNaN(t)?MUTED:lv==1?AMBER:WHITE;
        text(c,name,L+5,y,10,filled||lv>0?ink:MUTED,Paint.Align.LEFT);
        text(c,fmt("%.0f",t)+"°",L+68,y,15,ink,Paint.Align.RIGHT);
    }
    /** Steering cell (320..448, as tall as the 2x2 grid on the left): a simple wheel icon turned by the displayed angle
     * (right = clockwise, as Telemetry.displayValue shows it), a centre-zero bar, the angle, and the SAS steering speed
     * and MDPS driver torque in their own boxes. */
    private void steering(Canvas c){
        float angle=v(Telemetry.STEERING);
        float bl=RC+118,br=R-8,mid=(bl+br)/2,by=STEER_TOP+10;
        if(layer==STILL){box(c,RC,STEER_TOP,R,BOT,PANEL);   // still: the cell, its captions and empty tracks
            text(c,"STEER",RC+8,STEER_TOP+16,12,MUTED,Paint.Align.LEFT);
            p.setColor(T(TRACK));c.drawRect(bl,by,br,by+6,p);
            text(c,"°",R-8,STEER_TOP+62,14,MUTED,Paint.Align.RIGHT);
            box(c,bl,STEER_TOP+74,mid-2,BOT-8,TRACK);box(c,mid+2,STEER_TOP+74,br,BOT-8,TRACK);
            text(c,"RATE",bl+6,STEER_TOP+88,11,MUTED,Paint.Align.LEFT);text(c,"°/s",mid-8,BOT-14,11,MUTED,Paint.Align.RIGHT);
            text(c,"TORQUE",mid+8,STEER_TOP+88,11,MUTED,Paint.Align.LEFT);text(c,"Nm",br-6,BOT-14,11,MUTED,Paint.Align.RIGHT);
            return;}   // the zero mark is drawn live, over the bar (drawn twice its soft edges would darken)
        if(layer!=ALL){steeringLive(c,angle,bl,br,mid,by);return;}
        box(c,RC,STEER_TOP,R,BOT,PANEL);
        wheel(c,RC+58,(STEER_TOP+BOT)/2f+4,44,Float.isNaN(angle)?0:angle);
        text(c,"STEER",RC+8,STEER_TOP+16,12,MUTED,Paint.Align.LEFT);
        // Centre-zero bar to +-540 deg: past half a turn the wheel icon alone cannot show which way.
        p.setColor(T(TRACK));c.drawRect(bl,by,br,by+6,p);
        if(!Float.isNaN(angle)){float x=mid+(br-mid)*Math.max(-1,Math.min(1,angle/540f));p.setColor(T(BLUE));c.drawRect(Math.min(mid,x),by,Math.max(mid,x),by+6,p);}
        p.setColor(T(WHITE));c.drawRect(mid-1,by-3,mid+1,by+9,p);
        text(c,"°",R-8,STEER_TOP+62,14,MUTED,Paint.Align.RIGHT);
        text(c,fmt("%+.1f",angle),R-20,STEER_TOP+62,40,WHITE,Paint.Align.RIGHT);
        box(c,bl,STEER_TOP+74,mid-2,BOT-8,TRACK);box(c,mid+2,STEER_TOP+74,br,BOT-8,TRACK);
        text(c,"RATE",bl+6,STEER_TOP+88,11,MUTED,Paint.Align.LEFT);text(c,"°/s",mid-8,BOT-14,11,MUTED,Paint.Align.RIGHT);
        String rate=fmt("%.0f",v(Telemetry.STEERING_SPEED)),torque=fmt("%+.1f",v(Telemetry.STEER_TORQUE));
        text(c,rate,mid-28,BOT-14,fit(rate,22,mid-28-(bl+5)),WHITE,Paint.Align.RIGHT);
        text(c,"TORQUE",mid+8,STEER_TOP+88,11,MUTED,Paint.Align.LEFT);text(c,"Nm",br-6,BOT-14,11,MUTED,Paint.Align.RIGHT);
        text(c,torque,br-28,BOT-14,fit(torque,22,br-28-(mid+7)),WHITE,Paint.Align.RIGHT);
    }
    /** The steering cell's moving part over its still one: the wheel, the bar, the angle, rate and torque. */
    private void steeringLive(Canvas c,float angle,float bl,float br,float mid,float by){
        wheel(c,RC+58,(STEER_TOP+BOT)/2f+4,44,Float.isNaN(angle)?0:angle);
        if(!Float.isNaN(angle)){float x=mid+(br-mid)*Math.max(-1,Math.min(1,angle/540f));p.setColor(T(BLUE));c.drawRect(Math.min(mid,x),by,Math.max(mid,x),by+6,p);}
        p.setColor(T(WHITE));c.drawRect(mid-1,by-3,mid+1,by+9,p);
        text(c,fmt("%+.1f",angle),R-20,STEER_TOP+62,40,WHITE,Paint.Align.RIGHT);
        String rate=fmt("%.0f",v(Telemetry.STEERING_SPEED)),torque=fmt("%+.1f",v(Telemetry.STEER_TORQUE));
        text(c,rate,mid-28,BOT-14,fit(rate,22,mid-28-(bl+5)),WHITE,Paint.Align.RIGHT);
        text(c,torque,br-28,BOT-14,fit(torque,22,br-28-(mid+7)),WHITE,Paint.Align.RIGHT);
    }
    /** Text size at most size that keeps s within width (a 4-digit -1016 °/s or +12.7 Nm in the steer cells). */
    private float fit(String s,float size,float width){
        p.setTypeface(Typeface.DEFAULT);p.setTextSize(size);float w=p.measureText(s);return w>width?size*width/w:size;
    }
    /** Filled shape from wheel units (x right, y down, rim radius 1) scaled to radius r about the origin. */
    private static Path shape(float[] xy,float r){
        Path s=new Path();s.moveTo(xy[0]*r,xy[1]*r);
        for(int i=2;i<xy.length;i+=2)s.lineTo(xy[i]*r,xy[i+1]*r);
        s.close();return s;
    }
    /** Ring segment from deg0 to deg1 (0 = 12 o'clock, clockwise) between radii r0 and r1. */
    private static Path band(float deg0,float deg1,float r0,float r1,float r){
        int n=Math.max(2,(int)Math.abs(deg1-deg0)/4);float[] xy=new float[(n+1)*4];
        for(int i=0;i<=n;i++){double t=Math.toRadians(deg0+(deg1-deg0)*i/n);
            xy[i*2]=(float)(Math.sin(t)*r1);xy[i*2+1]=(float)(-Math.cos(t)*r1);
            xy[(2*n+1-i)*2]=(float)(Math.sin(t)*r0);xy[(2*n+1-i)*2+1]=(float)(-Math.cos(t)*r0);}
        return shape(xy,r);
    }
    // Wheel parts built once and rotated by the canvas: Android 4.2's GPU renderer rasterises a rebuilt Path on the UI
    // thread every frame and reuses only an unchanged Path object (2026-11-26 car trace: the wheel was 22 % of the
    // race page, six paths of ~400 rotated points a frame). Last part is the red stripe.
    private Path[] wheelParts;private float wheelR;
    /** Simple one-colour wheel in the N layout (side spokes sitting a little low, one bottom spoke) with a large red
     * 12 o'clock stripe: the stripe and the single bottom spoke make the rotation readable at a glance. */
    private void wheel(Canvas c,float x,float y,float radius,float deg){
        if(wheelParts==null||wheelR!=radius){wheelR=radius;wheelParts=new Path[]{
            band(0,360,.80f,1f,radius),
            shape(new float[]{-.24f,0f,-.84f,.04f,-.84f,.20f,-.24f,.18f},radius),
            shape(new float[]{.24f,0f,.84f,.04f,.84f,.20f,.24f,.18f},radius),
            shape(new float[]{-.08f,.24f,.08f,.24f,.06f,.84f,-.06f,.84f},radius),
            band(0,360,.18f,.28f,radius),
            band(-9,9,.74f,1.06f,radius)};}
        c.save();c.translate(x,y);c.rotate(deg);p.setStyle(Paint.Style.FILL);
        for(int i=0;i<wheelParts.length;i++){p.setColor(T(i==wheelParts.length-1?RED:WHITE));c.drawPath(wheelParts[i],p);}
        c.restore();
    }
    private static float clampG(float g){return Math.max(-1,Math.min(1,g/1.2f));}
    private static String clock(long ms){long sec=(ms+999)/1000;return Fmt.f("%d:%02d",sec/60,sec%60);}
    private static String run(int i){return Fmt.f("%.0f→%.0f",DriveStats.RUNS[i][0],DriveStats.RUNS[i][1]);}
    /** 설정 → RPM → 레이스 파워 밴드 (default off): the bottom line shows the power band instead of BATT / RANGE / AVG / ODO. */
    public static volatile boolean powerLine;
    private final PowerBand pband=new PowerBand();
    private void powerBand(Canvas c){
        float rpm=v(0);pband.draw(c,L+10,458,330,12,rpm,prof.redline,now);
        PowerCurve pc=PowerCurve.shared();float[] pp=PowerCurve.peak(pc.ps),pt=PowerCurve.peak(pc.tq);
        float ps=v(Telemetry.POWER),nm=v(Telemetry.TORQUE);String u=Telemetry.TORQUE_UNITS[Telemetry.torqueUnit];
        text(c,fmt("%.0f",ps)+" PS  "+fmt(Telemetry.torqueFormat(),nm)+" "+u,L+356,469,13,WHITE,Paint.Align.LEFT);
        String mx=Float.isNaN(pp[1])?"MAX —":"MAX "+Fmt.f("%.0f",pp[0])+" PS @"+Fmt.f("%.0f",RpmText.step(pp[1]))+"  "+Fmt.f(Telemetry.torqueFormat(),Telemetry.displayValue(Telemetry.TORQUE,pt[0]))+" "+u+" @"+Fmt.f("%.0f",RpmText.step(pt[1]));
        text(c,mx,R-10,469,12,MUTED,Paint.Align.RIGHT);
        String ln=PowerBand.learning(prof.redline);if(ln!=null){p.setTypeface(Typeface.DEFAULT);p.setTextSize(12);text(c,ln,R-22-p.measureText(mx),469,11,MUTED,Paint.Align.RIGHT);}   // under 100 %: how far the curve is
    }
    /** A run's banner in the middle of the bottom line; an upright phone shows the line in two halves (Shapes): the run in one, its state in the other. */
    private void banner(Canvas c,String run,String state,int color){
        if(ClusterKit.overlay){float w=(R-L)/4;text(c,run,L+w,469,14,color,Paint.Align.CENTER);text(c,state,R-w,469,14,color,Paint.Align.CENTER);}
        else text(c,run+"   "+state,(L+R)/2,469,14,color,Paint.Align.CENTER);
    }
    private void trip(Canvas c){
        if(sp()){if(ClusterKit.overlay){box(c,L,452,398,476,PANEL);box(c,402,452,R,476,PANEL);}else box(c,L,452,R,476,PANEL);}
        if(!lp())return;
        float w=(R-L)/4;
        for(int i=0;i<3;i++)if(st.running[i]){
            banner(c,run(i)+" km/h   "+Fmt.f("%.1f s",(now-st.runStart[i])/1000f),"MEASURING",AMBER);return;}
        if(st.brakeRunning){banner(c,"100→0 km/h   "+Fmt.f("%.1f s",(now-st.brakeStart)/1000f),"MEASURING",AMBER);return;}
        if(st.quarterRunning){banner(c,"400 m   "+Fmt.f("%.1f s   %.0f m",(now-st.quarterStart)/1000f,st.quarterDist),"MEASURING",AMBER);return;}
        if(st.brakeFinishedAt!=0&&now-st.brakeFinishedAt<8000){boolean record=st.brakeLastM==st.brakeBestM;
            banner(c,"100→0 km/h   "+Fmt.f("%.1f m  %.2f s",st.brakeLastM,st.brakeLastS),"BEST "+Fmt.f("%.1f m",st.brakeBestM)+(record?"   ★":""),record?GREEN:WHITE);return;}
        if(st.quarterFinishedAt!=0&&now-st.quarterFinishedAt<8000){boolean record=st.quarterLastS==st.quarterBestS;
            banner(c,"400 m   "+Fmt.f("%.2f s  %.0f km/h",st.quarterLastS,st.quarterTrap),"BEST "+Fmt.f("%.2f",st.quarterBestS)+(record?"   ★":""),record?GREEN:WHITE);return;}
        for(int i=0;i<3;i++)if(st.finishedAt[i]!=0&&now-st.finishedAt[i]<8000){boolean record=st.last[i]==st.best[i];
            banner(c,run(i)+" km/h   "+Fmt.f("%.2f s",st.last[i]),"BEST "+Fmt.f("%.2f",st.best[i])+(record?"   ★":""),record?GREEN:WHITE);return;}
        if(powerLine){powerBand(c);return;}   // the measuring and result banners above still win
        String[] item={"BATT "+fmt("%.1f",v(Telemetry.BAT_VOLTAGE))+"V","RANGE "+fmt("%.0f",v(Telemetry.RANGE))+"km",
            "CAR AVG "+fmt("%.1f",v(Telemetry.AVG_FUEL))+"km/L","ODO "+fmt("%.0f",v(Telemetry.ODOMETER))+"km"};
        for(int i=0;i<item.length;i++)text(c,item[i],L+w*i+w/2,469,13,i==0&&v(Telemetry.BAT_VOLTAGE)<12?AMBER:WHITE,Paint.Align.CENTER);
    }
    private void text(Canvas c,String t,float x,float y,float size,int color,Paint.Align align){
        p.setStyle(Paint.Style.FILL);p.setColor(T(color));p.setTypeface(Typeface.DEFAULT);p.setTextSize(size);
        p.setTextAlign(align);NumText.draw(c,t,x,y,p);p.setTextAlign(Paint.Align.LEFT);
    }
    /** Right-aligned numeric readout with a fixed digit cell, so a narrow 1 does not make the reading jitter as it updates. */
    /** Width rnumber draws s at: every digit as wide as the widest one. */
    private float rwidth(String s,float size){
        float[] d=digits(size);
        float total=0;for(int k=0;k<s.length();k++){char ch=s.charAt(k);total+=ch>='0'&&ch<='9'?d[10]:NumText.advance(p,ch);}
        return total;
    }
    private final Digits digitW=new Digits();
    private float[] digits(float size){return digitW.of(p,size,Theme.current().digitWeight==2);}
    /** Digit widths per text size: each number measured its ten digits up to three times a frame (~270 measureText a
     *  frame on the race page, ~250 on 전체 조망, 2026-11-26 car trace). One per Paint (PitRenderer uses it too).
     *  ponytail: 16 sizes round-robin; the cells use a handful, shrunk ones evict. */
    static final class Digits{
        private final float[] size=new float[16];private final Typeface[] face=new Typeface[16];
        private final float[][] w=new float[16][];private int next;
        /** Sets p to the digit typeface at sz; the ten digit widths, then the widest at [10]. */
        float[] of(Paint p,float sz,boolean b){return of(p,sz,b?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);}
        /** The same in any face (B's thin digits). */
        float[] of(Paint p,float sz,Typeface f){
            p.setTypeface(f);p.setTextSize(sz);
            for(int i=0;i<w.length;i++)if(w[i]!=null&&size[i]==sz&&face[i]==f)return w[i];
            float[] d=new float[11];for(int i=0;i<10;i++){d[i]=p.measureText(String.valueOf((char)('0'+i)));d[10]=Math.max(d[10],d[i]);}
            int i=next;next=(next+1)%w.length;size[i]=sz;face[i]=f;w[i]=d;return d;
        }
    }
    private void rnumber(Canvas c,String s,float rightX,float y,float size,int color){
        float total=rwidth(s,size);float[] d=digits(size);
        p.setStyle(Paint.Style.FILL);p.setColor(T(color));p.setTextAlign(Paint.Align.LEFT);
        float x=rightX-total;
        for(int k=0;k<s.length();k++){char ch=s.charAt(k);String g=NumText.str(ch);
            if(ch>='0'&&ch<='9'){c.drawText(g,x+(d[10]-d[ch-'0'])/2,y,p);x+=d[10];}else{float gw=NumText.advance(p,ch);c.drawText(g,x,y,p);x+=gw;}}
    }
}
