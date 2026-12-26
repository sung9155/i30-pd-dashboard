package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import java.util.Locale;

/**
 * Cluster tab, below the app header (y 52..480): three full-page instrument layouts after the Veloster N
 * community gauge (4th gen). 0 Classic: stepped rev curve, big italic gear between mirrored engine and tyre cells. 1 Retro: orange LCD. 2 Rally:
 * white boxed numbers. Only received signals; a missing one reads "—". Status and warning lamps light only while on.
 */
public final class ClusterRenderer {
    /** Every colour goes through the selected theme (identity for N). */
    private static int T(int c){return Theme.current().map(c);}
    /** Retro draws its own LCD palette: N keeps it, other themes recolour it around the orange (Theme.tint); the red
     *  redline / peak, the cyan tyre-ok and warnings (danger + ring) stay. */
    private boolean fixedPalette;
    private int col(int c){
        if(!fixedPalette)return T(c);
        if(c==LCD_RED||c==0xff3a0a06||c==CYAN||c==R_LOW||c==D())return c;
        return Theme.current().tint(c,ORANGE);
    }
    private static int D(){return Theme.current().danger;}
    private final Paint p=new Paint(3);
    private final Path path=new Path();
    private final RectF r=new RectF();
    // N palette (remapped per theme).
    private static final int BG=0xff040506,PANEL=0xff101315,LINE=0xff303638,TRACK=0xff1d2326,WHITE=0xffe1edf2,MUTED=0xff91a5ae,
        BLUE=0xffa4d9ef,AMBER=0xffffb84d,GREEN=0xff3ddc84;
    // Retro LCD palette (not themed).
    private static final int ORANGE=0xffff7a1a,R_AMBER=0xffffb02e,R_YELLOW=0xffffd23a,LCD_RED=0xffff3a2a,FRAME=0xff8a2a10,CELL=0xff140500,
        R_BG=0xff080200,R_DIM=0xff2a0a04,CYAN=0xff2cd4e8,PINK=0xffff9ad0,R_LOW=0xffffb030;   // R_LOW: a low tyre, kept amber in every theme
    private static final float TIRE_LOW=30,TIRE_CRIT=26;
    private static final long POP_MS=150;

    private Telemetry.Sample[] s;
    /** A slow value getting old (Telemetry.old, C2): its tile's number one step dimmer (MUTED, the retro LCD's amber darker). */
    private boolean old(int i){return i>=0&&s!=null&&i<s.length&&Telemetry.old(s[i],i);}
    private long now,popAt=Long.MIN_VALUE/2;
    private int lastGear;
    private DriveStats st;
    private VehicleProfile prof=VehicleProfile.PETROL_DCT;

    /** Layouts 3 and up (ClusterPicker order); null until a layout is ported. */
    private final ClusterKit[] extra={Example.on()?new TaxiCluster():TAXI,Example.on()?new VfdCluster():VFD,new HudCluster(),new PixelCluster(false),new PixelCluster(true),new GCircleCluster(),new NightCluster(),new DragCluster(),new EngineCluster(),new CassetteCluster(),new WarpCluster(),new CircuitCluster()};
    /** 데이터 엔진 3단계: the screens that keep a running total (택시 fare, the VFD trip km, the 에코 trip) are one each for
     *  the process and counted on CarEngine's tick (VehicleDash.engineTick), whatever is on screen — only the floating window,
     *  내 차 3D, or no dashboard view at all; the screens only draw them. Until 2026-12 the dashboard's frame fed them. */
    static final TaxiCluster TAXI=new TaxiCluster();static final VfdCluster VFD=new VfdCluster();static final EcoCluster ECO=new EcoCluster();
    public static void meters(Telemetry.Sample[] s,VehicleProfile p,long now){TAXI.background(s,now);trips(s,p,now);}
    /** The trips alone: the phone (RemoteState) counts them from the received values; its 택시 fare is the car's (TAXI.restore).
     *  Until phone 1.11 nothing counted them there: 에코's bottles stayed empty, its fare at 0. */
    public static void trips(Telemetry.Sample[] s,VehicleProfile p,long now){VFD.background(s,now);ECO.prof=p;ECO.background(s,now);}
    /** The screen of layout (ClusterPicker index from 클래식), or null. */
    ClusterKit kit(int layout){return layout>=3&&layout-3<extra.length?extra[layout-3]:null;}
    /** Every extra screen lets go of its kept bitmaps (see ClusterKit.trim). */
    void solidTrim(){solid.trim();}
    public void trim(){solid.trim();for(ClusterKit k:extra)if(k!=null)k.trim();}
    /** Background thread: see ClusterKit.warm. layout = ClusterPicker index from 클래식. */
    public void warm(int layout,VehicleProfile p,long now){if(layout>=3&&layout-3<extra.length&&extra[layout-3]!=null)extra[layout-3].warm(p,now);}
    /** True when layout (ClusterPicker index from 클래식) already shows the now-playing track. */
    public boolean showsMusic(int layout){return layout>=3&&layout-3<extra.length&&extra[layout-3]!=null&&extra[layout-3].showsMusic();}
    public boolean ownsMediaToggle(int layout){return layout>=3&&layout-3<extra.length&&extra[layout-3]!=null&&extra[layout-3].ownsMediaToggle();}
    /** 화면 설명: layout's taps (클래식: its halves). */
    public void taps(int layout,Taps t){if(layout==0)t.halves(400);else if(layout>=3&&layout-3<extra.length&&extra[layout-3]!=null)extra[layout-3].taps(t);}
    /** Body tap on layout (ClusterPicker index); true when the layout used it. */
    public boolean tap(int layout,float x,float y){if(layout==0)return classicStep(x<400?-1:1);return layout>=3&&layout-3<extra.length&&extra[layout-3]!=null&&extra[layout-3].tap(x,y);}
    /** 모습 (owner 12-13): layout's look one on (ClusterKit.lookStep); 클래식 (layout 0) is drawn here (classicStep). */
    public boolean step(int layout,int dir){return layout==0?classicStep(dir):layout>=3&&layout-3<extra.length&&extra[layout-3]!=null&&extra[layout-3].lookStep(dir);}
    /** A tap at x, y on layout is its own control (ClusterKit.control). */
    public boolean control(int layout,float x,float y){return layout>=3&&layout-3<extra.length&&extra[layout-3]!=null&&extra[layout-3].control(x,y);}
    /** 클래식's looks: the look on show (classic_look), each look's kept number and name. 2 was 스포츠 (dropped, owner 12-13), 4 입체 (owner 12-23):
     *  the numbers stay, so a kept 2 (the car's or one sent by an older car) reads as 기본 and 디지털 stays 3. */
    static final int[] CLASSIC_IDS={0,1,4,3};static final String[] CLASSIC_NAMES={"기본","순정","입체","디지털"};static int classic;
    private static int classicAt(int s){for(int i=0;i<CLASSIC_IDS.length;i++)if(CLASSIC_IDS[i]==s)return i;return -1;}
    static int validClassic(int s){return classicAt(s)<0?0:s;}
    private long bannerUntil;
    private boolean classicStep(int dir){if(ClusterKit.lookArmed(this,now))classic=CLASSIC_IDS[ClusterKit.stepped(classicAt(validClassic(classic)),dir,CLASSIC_IDS.length)];bannerUntil=now+1800;return true;}   // driving: two taps (M2)
    // ---- still layer (2026-12-05, as RaceRenderer): the 클래식 layout draws what does not move (background, tile panels, names,
    // units, empty tracks, unlit rpm columns, the gear numbers over them, the bottom captions) once into PitRenderer's bitmap
    // (STILL), and each frame only what moves (LIVE). Only layout 0 knows the layers; the others always draw ALL.
    public static final int ALL=0,STILL=1,LIVE=2;
    public int layer;
    private boolean sp(){return layer!=LIVE;}
    private boolean lp(){return layer!=STILL;}
    /** What the 클래식 still layer depends on besides the theme: the profile's gears and range, the tiles, the torque shading. */
    public int stillKey(VehicleProfile profile){
        int k=profile.trans.ordinal()*7+profile.fuel.ordinal();k=k*31+profile.topGear;k=k*31+Float.floatToIntBits(profile.maxRpm);k=k*31+Float.floatToIntBits(profile.redline);
        k=k*31+(PowerBand.active(profile.redline)!=null?1:0);k=k*31+System.identityHashCode(Typeface.DEFAULT_BOLD);k=k*31+accent();
        for(int i=0;i<Tiles.RECTS[Tiles.CLASSIC].length;i++){int sig=Tiles.signal(Tiles.CLASSIC,i,profile);k=k*31+sig;if(sig>=0)k=k*31+Tiles.caption(sig).hashCode()+Tiles.unit(sig).hashCode();}
        int[] cs={BG,PANEL,LINE,TRACK,MUTED,WHITE};for(int x:cs)k=k*31+col(x);
        return (k*31+validClassic(classic))*31+(split?1:0)+(NewMarks.look(ClusterPicker.CLASSIC,4)?2:0)+(ClusterKit.noted?4:0);
    }
    public void draw(Canvas c,int layout,Telemetry.Sample[] samples,long frameTime,DriveStats stats,VehicleProfile profile,Telemetry model,MediaState.Snapshot music){
        s=samples;now=frameTime;st=stats;if(profile!=null)prof=profile;
        float gv=v(8);int gi=Float.isNaN(gv)?0:(int)gv;
        if(gi>=1&&gi<=8){if(lastGear>0&&gi!=lastGear)popAt=now;lastGear=gi;}
        fixedPalette=layout==1;
        ClusterKit k=kit(layout);boolean plate=k instanceof PlateKit;if(plate)((PlateKit)k).layer=layer;   // 엔진, 워프: a still layer and a ground of their own
        if(layout!=0)layer=ALL;solidPage=layout==0;
        if(sp()&&!plate)fill(c,0,52,800,480,fixedPalette?R_BG:BG);
        if(k!=null)k.frame(c,samples,model,stats,profile,frameTime,music);
        else if(layout==1)retro(c);else if(layout==2)rally(c);else classic(c);
    }

    // ---- Classic ---------------------------------------------------------------------------------------------
    private void classic(Canvas c){
        lk=validClassic(classic);thAcc=accent();if(lk>=4&&sp())solidStill(c);
        if(sp()&&(lk==1||lk==3))lookBack(c);
        int[] sig={Telemetry.WIPER,Telemetry.PARK_BRAKE,Telemetry.DOOR_DRIVER,Telemetry.DOOR_PASSENGER,Telemetry.TRUNK,Telemetry.HOOD};
        String[] name={"WIPER","PARK","DOOR L","DOOR R","TRUNK","HOOD"};
        if(lp())lamps(c,sig,name,56,72,true);   // lit or dim, each cell moves
        if(lk>=4)solidTop(c);else if(lk==1)stockTop(c);else if(lk==3)digitalTop(c);else revCurve(c,12,78,788,128);
        int hero=thAcc;
        if(ClusterKit.noted){ClusterKit.ovDots=CLASSIC_IDS.length;for(int i=0;i<CLASSIC_IDS.length;i++)if(CLASSIC_IDS[i]==lk)ClusterKit.ovDot=i;}   // 폰 세로: the dots over the board, not cut with the pieces
        // Four tiles each side, hold one to pick what it shows (Tiles): by default coolant / intake / boost / accel on the
        // left, the four tyres in one tile, ambient, fuel and the DCT clutches (a 6MT: engine load) on the right.
        for(int i=0;i<Tiles.RECTS[Tiles.CLASSIC].length;i++)classicTile(c,Tiles.RECTS[Tiles.CLASSIC][i],Tiles.signal(Tiles.CLASSIC,i,prof),hero);
        // Centre: speed | rpm, gear, drive mode (and the 6MT shift hint).
        if(lk==0){
        if(lp())bigItalic(c,fmt("%.0f",v(7)),335,170,34,hero,Paint.Align.CENTER);if(sp())text(c,"km/h",335,188,11,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);
        if(lp())bigItalic(c,fmt("%.0f",RpmText.step(v(0))),465,170,34,WHITE,Paint.Align.CENTER);if(sp())text(c,"rpm",465,188,11,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);
        }else if(lk==3)digitalCentre(c,hero);else if(lk>=4)solidCentre(c,hero);else dialCentre(c,hero);
        if(sp()&&!ClusterKit.noted)for(int i=0;i<CLASSIC_NAMES.length;i++){p.setStyle(Paint.Style.FILL);p.setColor(col(CLASSIC_IDS[i]==lk?0xff8a949a:0xff23282b));c.drawCircle(400+(i-(CLASSIC_NAMES.length-1)/2f)*12,133,2.4f,p);
            if(CLASSIC_IDS[i]!=lk&&NewMarks.look(ClusterPicker.CLASSIC,CLASSIC_IDS[i])){p.setColor(Look.accent());c.drawCircle(400+(i-(CLASSIC_NAMES.length-1)/2f)*12,133,2.8f,p);NewMarks.draw(c,p,400+(CLASSIC_NAMES.length-1)*6+10+NewMarks.W,133,1);}}   // which look; a tap steps them
        if(!lp()){bottomStill(c);return;}
        if(lk==0){
        gearNumeral(c,400,350,180,hero);
        bigItalic(c,modeLine(),400,382,20,BLUE,Paint.Align.CENTER);
        }
        // Bottom line: six labelled readouts, then the warning lamps.
        if(layer==ALL){if(lk<4)fill(c,12,394,788,395,LINE);
            for(int i=0;i<6;i++){float x=12+776*(i+.5f)/6;
                text(c,BOTTOM[i],x,409,lk>=4?13:10,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);val(c,foot(i),x,lk>=4?425:428,16,WHITE,Paint.Align.CENTER);}}
        else for(int i=0;i<6;i++)val(c,foot(i),12+776*(i+.5f)/6,lk>=4?425:428,16,WHITE,Paint.Align.CENTER);   // live: the values over bottomStill's captions
        warnings(c,436,472);
        if(now<bannerUntil){   // the look's name for 1.8 s after a step (as ClusterKit.lookBanner)
            int at=classicAt(lk);String l="‹  "+com.veloster.i18n.UiText.t(CLASSIC_NAMES[at])+"  "+(at+1)+"/"+CLASSIC_NAMES.length+"  ›";
            if(ClusterKit.noted){ClusterKit.ovBand=l;return;}
            p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(18);float w=p.measureText(l)+40;
            p.setStyle(Paint.Style.FILL);p.setColor(0xee101315);r.set(400-w/2,60,400+w/2,96);c.drawRoundRect(r,8,8,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);p.setColor(0xff4b5a62);c.drawRoundRect(r,8,8,p);p.setStyle(Paint.Style.FILL);
            text(c,l,400,85,18,0xffe1edf2,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);}
    }
    private String modeLine(){
        float mode=v(Telemetry.DRIVE_MODE);String hint=Telemetry.shiftHint(v(Telemetry.SHIFT_HINT));
        String m=Float.isNaN(mode)?"—":Telemetry.driveModeLabel((int)mode);
        return hint.isEmpty()?m:m+"   "+hint;
    }
    private static final String[] BOTTOM={"BATT","FUEL","CAR AVG","RANGE","ODO","LAT G"};   // CAR AVG: the trip computer's, not 에코's 구간 연비 (all_dup 5A)
    /** 클래식's bottom line, still: the rule and the six captions. */
    private void bottomStill(Canvas c){
        if(lk<4)fill(c,12,394,788,395,LINE);
        for(int i=0;i<6;i++)text(c,BOTTOM[i],12+776*(i+.5f)/6,409,lk>=4?13:10,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);
    }
    // ---- 클래식 모습 (owner 12-13): 1 순정 (two-tone dial cluster), 3 디지털 (flat segments, big numerals); 2 스포츠 was
    // dropped (owner 12-13: the stitching's dashes looked bad). Every look keeps 클래식's places: the lamps on top, the eight tiles where Tiles.RECTS has them
    // (a hold still picks what one shows), the centre between them, the bottom line and the warning lamps; so the phone's
    // pieces of this screen cut the same. Their still parts (background, dial face, sockets, captions) go in the still
    // layer, the moving parts live. Colours: every decorative colour takes the accent on show, N's too (owner 12-24: NORMAL in the
    // theme's colour; N kept the looks' own yellow, blue and cyan until then); the redline red, warnings and N's orange needle stay.
    private int lk;
    /** Each look's key colour by its number, what its decorative colours are measured against (th): stock's blue, digital's cyan (2 = the dropped 스포츠, unused). */
    private static final int[] LOOK_KEY={0,0xff5fb7ff,0,0xff27d3ff,0xff5fb7ff};
    private static final int REDLINE=0xffe0262c,CHROME=0xff8f989f;
    private static final float DCX=400,DCY=262,DR=118,A0=135,SWEEP=270;
    private int thAcc;
    /** The accent at own's brightness against key. */
    private int th(int own,int key){
        float k=lum(own)/Math.max(1f,lum(key));int out=0;
        for(int sh=16;sh>=0;sh-=8){int a=(thAcc>>sh)&255;out|=Math.min(255,Math.round(k<=1?a*k:a+(255-a)*Math.min(1,k-1)))<<sh;}
        return (own&0xff000000)|out;
    }
    private static float lum(int c){return (2*((c>>16)&255)+5*((c>>8)&255)+(c&255))/8f;}
    /** A decorative colour of the look on show. */
    private int look(int own){return th(own,LOOK_KEY[lk]);}
    /** A value: italic in 기본, upright in 순정, light in 디지털. */
    private void val(Canvas c,String str,float x,float y,float size,int color,Paint.Align align){
        if(lk==0)bigItalic(c,str,x,y,size,color,align);else text(c,str,x,y,size,color,align,lk==3?Typeface.DEFAULT:Typeface.DEFAULT_BOLD,1,0);
    }
    private void stroke(float w,int color){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setColor(col(color));}
    private void rrect(Canvas c,float l,float t,float rr,float b,float rad,int color){p.setStyle(Paint.Style.FILL);p.setColor(col(color));r.set(l,t,rr,b);c.drawRoundRect(r,rad,rad,p);}
    private void line(Canvas c,float x1,float y1,float x2,float y2,float w,int color){stroke(w,color);c.drawLine(x1,y1,x2,y2,p);p.setStyle(Paint.Style.FILL);}
    /** The background under everything, still. */
    private void lookBack(Canvas c){
        if(lk==1){fill(c,0,52,800,480,0xff090b0e);for(int y=134;y<392;y+=2)fill(c,0,y,800,y+1,0x08ffffff);}   // faint backlit lines
        else{fill(c,0,52,800,480,0xff03060a);int g=look(0x1427d3ff);
            for(int x=0;x<=800;x+=40)fill(c,x,134,x+1,392,g);for(int y=134;y<=392;y+=40)fill(c,0,y,800,y+1,g);}   // a faint grid
    }
    /** A tile's panel in the look (still). */
    private void lookPanel(Canvas c,float l,float t,float rr,float b){
        if(lk==1){rrect(c,l,t,rr,b,8,0xff13171b);stroke(1,0xff3b434a);r.set(l+.5f,t+.5f,rr-.5f,b-.5f);c.drawRoundRect(r,8,8,p);p.setStyle(Paint.Style.FILL);
            fill(c,l+8,t+1,rr-8,t+2,0x22ffffff);}
        else{fill(c,l,t,rr,b,0x5a061018);int k=look(0xff27d3ff);float e=14;
            line(c,l,t,l+e,t,2,k);line(c,l,t,l,t+e,2,k);line(c,rr,b,rr-e,b,2,k);line(c,rr,b,rr,b-e,2,k);}
    }
    // -- 순정: coolant and fuel as segment gauges, the drive mode between them --
    private void stockTop(Canvas c){
        float cool=v(2),fuel=v(Telemetry.FUEL_LEVEL);
        segGauge(c,58,248,"TEMP","C","H",Float.isNaN(cool)?Float.NaN:(cool-50)/80f,!Float.isNaN(cool)&&cool>=110?D():look(0xff5fb7ff));
        segGauge(c,552,742,"FUEL","E","F",Float.isNaN(fuel)?Float.NaN:fuel/100f,!Float.isNaN(fuel)&&fuel<12?AMBER:look(0xff5fb7ff));
        if(lp()){rrect(c,300,84,500,124,8,0xff13171b);text(c,modeLine(),400,112,20,look(0xff5fb7ff),Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);}
    }
    // -- 입체 (4, owner 12-23): 순정's places and values on a baked body (Dial3d), the app's own type over it. Ticks inside, numbers outside them, so the
    // needle never crosses a number; the speed and the rpm in the ring's open bottom, where it never goes --
    /** The phone's upright page cuts the two bottom rows at x 400 (Pages): 입체's are two modules each then. UI thread, before the draw. */
    public static boolean split;
    private final Dial3d solid=new Dial3d();static final float NR=111f;
    private void solidStill(Canvas c){
        boolean[] g=new boolean[8];for(int i=0;i<8;i++){int k=Tiles.signal(Tiles.CLASSIC,i,prof);g[i]=k!=Tiles.TIRES&&k!=Tiles.CLUTCH&&k!=Tiles.EXHAUST;}
        int acc=look(0xff5fb7ff);boolean night=Look.night;
        solid.still(c,prof.fuel==VehicleProfile.Fuel.DIESEL,prof.redline/prof.maxRpm,g,acc,col(WHITE),0xffff3a3c,night);
        for(int k=0;k<=prof.maxRpm;k+=1000){float a=ang(k);boolean red=k>=prof.redline;
            if(night)p.setShadowLayer(5,0,0,red?0xe0ff3a3c:0xe0000000|acc&0xffffff);else p.setShadowLayer(1.2f,.8f,1.1f,0xff000000);
            text(c,String.valueOf(k/1000),ax(a,NR),ay(a,NR)+6.6f,19,red?0xffff4a4a:WHITE,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);p.clearShadowLayer();}
    }
    private void solidTop(Canvas c){
        float cool=v(2),fuel=v(Telemetry.FUEL_LEVEL);
        if(sp())for(int i=0;i<2;i++){float l=i==0?12:538;text(c,i==0?"TEMP":"FUEL",l+12,108.5f,13,MUTED,Paint.Align.LEFT,Typeface.DEFAULT_BOLD,1,0);
            text(c,i==0?"C":"E",l+63,108.5f,13,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);text(c,i==0?"H":"F",l+236,108.5f,13,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);}
        if(!lp())return;
        solid.segs(c,12,(cool-50)/80f,!Float.isNaN(cool)&&cool>=110?D():look(0xff5fb7ff));solid.segs(c,538,fuel/100f,!Float.isNaN(fuel)&&fuel<12?AMBER:look(0xff5fb7ff));
        text(c,modeLine(),400,110.5f,20,look(0xff5fb7ff),Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);
    }
    /** The needle: orange in N, else the accent, lighter where it would sink into the face (와인, M): it is read first. */
    private int needleCol(){return plainN()?0xffff6a2a:Theme.readable(thAcc,0xff1a1c20,6.5);}
    private void solidCentre(Canvas c,int hero){
        float rpm=v(0);boolean night=Look.night;
        if(sp()){text(c,"km/h",DCX,DCY+86,13,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);text(c,"r/min",DCX+8,DCY+102,13,MUTED,Paint.Align.LEFT,Typeface.DEFAULT_BOLD,1,0);}
        if(!lp())return;
        r.set(DCX-87,DCY-87,DCX+87,DCY+87);ColdRpm.arc(c,r,A0,SWEEP,prof.maxRpm,prof.redline,4,3);
        int state=Float.isNaN(rpm)?0:rpm>=prof.redline?2:ColdRpm.over(rpm)?1:0;
        if(!Float.isNaN(rpm))solid.needle(c,ang(rpm),state==2?0xffff3a30:state==1?ColdRpm.AMBER:needleCol());
        solid.cap(c,night);
        String g=Telemetry.gearText(v(8),v(Telemetry.GEAR_SELECTOR),prof);
        text(c,g,DCX,DCY+15,g.length()>1?28:42,hero,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);
        val(c,fmt("%.0f",v(7)),DCX,DCY+72.5f,40,WHITE,Paint.Align.CENTER);
        val(c,fmt("%,.0f",RpmText.step(rpm)),DCX+4,DCY+102,15,state==2?0xffff4a4a:state==1?ColdRpm.AMBER:WHITE,Paint.Align.RIGHT);
        ColdRpm.label(c,DCX,DCY+116,13,Paint.Align.CENTER);
    }
    private void segGauge(Canvas c,float l,float rr,String name,String lo,String hi,float frac,int on){
        int n=10;float w=(rr-l)/n,lit=Float.isNaN(frac)?0:Math.max(0,Math.min(1,frac))*n;
        boolean low=NumText.least(11,l,112,NumText.LEAST_DP)>15;   // upright on the phone: the name between the two ends' letters, no room beside the bar
        if(sp()){text(c,name,low?(l+rr)/2:l-8,low?129:112,11,MUTED,low?Paint.Align.CENTER:Paint.Align.RIGHT,Typeface.DEFAULT_BOLD,1,0);
            text(c,lo,l,low?129:128,10,MUTED,Paint.Align.LEFT,Typeface.DEFAULT_BOLD,1,0);text(c,hi,rr,low?129:128,10,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD,1,0);}
        for(int i=0;i<n;i++){boolean l2=i<lit;if(sp()&&!(l2&&lp()))fill(c,l+i*w+2,98,l+(i+1)*w-2,114,0xff1a2026);if(l2&&lp())fill(c,l+i*w+2,98,l+(i+1)*w-2,114,on);}   // still: every socket; live: the lit ones over them
    }
    // -- 디지털: a thin segment band across, 1000 marks over it --
    private void digitalTop(Canvas c){
        int n=64;float l=12,rr=788,t=92,b=112,w=(rr-l)/n,rpm=v(0),lit=Float.isNaN(rpm)?0:rpm/prof.maxRpm*n,red=prof.redline/prof.maxRpm*n;
        for(int i=0;i<n;i++){boolean on=i<lit&&lp();if(!on&&!sp())continue;
            fill(c,l+i*w+1,t,l+(i+1)*w-1,b,on?(i>=red?REDLINE:look(0xff27d3ff)):i>=red?0xff3a1214:0xff0e1a22);}
        if(sp())for(int k=0;k<=prof.maxRpm;k+=1000){float x=l+(rr-l)*k/prof.maxRpm;
            text(c,String.valueOf(k/1000),Math.max(l+4,Math.min(rr-4,x)),86,11,MUTED,Paint.Align.CENTER,Typeface.MONOSPACE,1,0);}
        if(lp())ColdRpm.hbar(c,l,t,rr,b,prof.maxRpm,3);
    }
    private void digitalCentre(Canvas c,int hero){
        float rpm=v(0);
        if(sp()){text(c,"RPM",400,196,10,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);text(c,"KM/H",400,322,12,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);
            stroke(2,look(0xff27d3ff));c.drawRect(362,334,438,388,p);p.setStyle(Paint.Style.FILL);}
        if(!lp())return;
        text(c,fmt("%,.0f",RpmText.step(rpm)),400,180,28,!Float.isNaN(rpm)&&rpm>=prof.redline?REDLINE:ColdRpm.over(rpm)?ColdRpm.AMBER:WHITE,Paint.Align.CENTER,Typeface.MONOSPACE,1,0);
        String sp=fmt("%.0f",v(7));text(c,sp,400,302,sp.length()>2?96:112,WHITE,Paint.Align.CENTER,Typeface.DEFAULT,1,0);
        String g=Telemetry.gearText(v(8),v(Telemetry.GEAR_SELECTOR),prof);text(c,g,400,378,g.length()>1?28:40,hero,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);
        String m=modeLine();text(c,m,316,368,m.length()>8?10:13,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);
    }
    // -- 순정: one round tachometer in the middle, the gear in its hub, the speed under it --
    private float ang(float rpm){return A0+SWEEP*Math.max(0,Math.min(1,rpm/prof.maxRpm));}
    private float ax(float deg,float rad){return DCX+(float)Math.cos(Math.toRadians(deg))*rad;}
    private float ay(float deg,float rad){return DCY+(float)Math.sin(Math.toRadians(deg))*rad;}
    private void dialCentre(Canvas c,int hero){
        float rpm=v(0);
        if(sp()){
            p.setStyle(Paint.Style.FILL);
            p.setColor(col(CHROME));c.drawCircle(DCX,DCY,DR+6,p);p.setColor(col(0xff2a2f34));c.drawCircle(DCX,DCY,DR+3,p);p.setColor(col(0xff06080a));c.drawCircle(DCX,DCY,DR,p);
            stroke(2,look(0xff2f7fd0));r.set(DCX-DR+3,DCY-DR+3,DCX+DR-3,DCY+DR-3);c.drawArc(r,A0,SWEEP,false,p);   // the backlit rim
            stroke(7,REDLINE);r.set(DCX-DR+9,DCY-DR+9,DCX+DR-9,DCY+DR-9);c.drawArc(r,KeyPath.arc(ang(prof.redline)),KeyPath.arc(SWEEP+A0-ang(prof.redline)),false,p);p.setStyle(Paint.Style.FILL);
            for(int k=0;k<=prof.maxRpm;k+=500){float a=ang(k);boolean major=k%1000==0;
                line(c,ax(a,DR-(major?22:14)),ay(a,DR-(major?22:14)),ax(a,DR-6),ay(a,DR-6),major?3:1.5f,k>=prof.redline?REDLINE:WHITE);
                if(major)text(c,String.valueOf(k/1000),ax(a,DR-36),ay(a,DR-36)+6,16,k>=prof.redline?REDLINE:WHITE,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);}
            text(c,"km/h",DCX,DCY+94,11,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);
        }
        if(!lp())return;
        r.set(DCX-DR+9,DCY-DR+9,DCX+DR-9,DCY+DR-9);ColdRpm.arc(c,r,A0,SWEEP,prof.maxRpm,prof.redline,7,4);
        if(!Float.isNaN(rpm)){float a=ang(rpm);int nc=rpm>=prof.redline?REDLINE:ColdRpm.over(rpm)?ColdRpm.AMBER:plainN()?0xffff5a1f:look(0xffff5a1f);
            p.setStrokeCap(Paint.Cap.ROUND);line(c,ax(a,30),ay(a,30),ax(a,DR-10),ay(a,DR-10),4,nc);p.setStrokeCap(Paint.Cap.BUTT);}
        p.setStyle(Paint.Style.FILL);p.setColor(col(0xff15191d));c.drawCircle(DCX,DCY,34,p);stroke(2,CHROME);c.drawCircle(DCX,DCY,34,p);p.setStyle(Paint.Style.FILL);
        String g=Telemetry.gearText(v(8),v(Telemetry.GEAR_SELECTOR),prof);
        text(c,g,DCX,DCY+15,g.length()>1?28:42,hero,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);
        // the rpm, the speed and the scale's name in the dial's open bottom, where the needle never goes (above the hub it crossed them)
        val(c,fmt("%.0f",v(7)),DCX,DCY+82,40,WHITE,Paint.Align.CENTER);
        if(ColdRpm.shown<=0)text(c,"x1000 r/min",DCX,DCY+107,10,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);   // the cold limit's place while it shows
        val(c,fmt("%,.0f",RpmText.step(rpm)),DCX,DCY+47,14,!Float.isNaN(rpm)&&rpm>=prof.redline?REDLINE:ColdRpm.over(rpm)?ColdRpm.AMBER:MUTED,Paint.Align.CENTER);
        ColdRpm.label(c,DCX,DCY+118,11,Paint.Align.CENTER);   // under km/h, in the dial's open bottom (at +62 it covered the speed)
    }
    /** The accent on show: the theme's, 모드 색's while on (Theme.map: 모드 테마 > 모드 색 > 고른 테마). */
    private static int accent(){return Theme.current().map(0xffa4d9ef);}
    /** N with no drive-mode colour on show: the dials keep their orange needle, apart from the pale accent. */
    private static boolean plainN(){return "n".equals(Theme.current().id)&&accent()==0xffa4d9ef;}
    /** Label + unit on top, big value, thin bar (0..1) at the bottom; ring marks a warning. */
    private void meter(Canvas c,float l,float t,float rr,float b,String name,String unit,String value,int valueCol,float frac,int barCol,boolean ring){
        if(lk>=4){   // the panel, its groove and their depth are in the baked body
            if(sp()){text(c,name,l+12,t+23,13,MUTED,Paint.Align.LEFT,Typeface.DEFAULT_BOLD,1,0);text(c,unit,rr-12,t+23,13,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD,1,0);}
            if(!lp()||value.length()==0)return;
            val(c,value,rr-12,b-32,value.length()>4?32:40,valueCol,Paint.Align.RIGHT);
            if(!Float.isNaN(frac)){float w=(rr-l-23)*Math.max(0,Math.min(1,frac));if(w>=1)rrect(c,l+11.5f,b-16.5f,l+11.5f+w,b-11.5f,2.2f,barCol);}
            if(ring)ThemeShapes.ring(c,p,l,t,rr,b);return;}
        if(layer==LIVE){val(c,value,rr-10,b-30,value.length()>4?30:38,valueCol,Paint.Align.RIGHT);   // over the still panel, name, unit and track
            if(!Float.isNaN(frac))fill(c,l+10,b-16,l+10+(rr-l-20)*Math.max(0,Math.min(1,frac)),b-11,barCol);
            if(ring)ThemeShapes.ring(c,p,l,t,rr,b);return;}
        if(lk>0)lookPanel(c,l,t,rr,b);
        else if(!ThemeShapes.cell(c,p,path,r,l,t,rr,b,col(PANEL),col(LINE))){
            fill(c,l,t,rr,b,PANEL);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(col(LINE));c.drawRect(l+.5f,t+.5f,rr-.5f,b-.5f,p);p.setStyle(Paint.Style.FILL);
        }
        text(c,name,l+10,t+20,12,MUTED,Paint.Align.LEFT,Typeface.DEFAULT_BOLD,1,0);
        text(c,unit,rr-10,t+20,11,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD,1,0);
        if(layer==STILL){fill(c,l+10,b-16,rr-10,b-11,TRACK);return;}
        if(value.length()==0)return;   // a tile of several values (tyres, clutches, exhaust): no bar, its lower row stands there (it ran through the digits and the tyre temperatures)
        val(c,value,rr-10,b-30,value.length()>4?30:38,valueCol,Paint.Align.RIGHT);
        fill(c,l+10,b-16,rr-10,b-11,TRACK);
        if(!Float.isNaN(frac))fill(c,l+10,b-16,l+10+(rr-l-20)*Math.max(0,Math.min(1,frac)),b-11,barCol);
        if(ring)ThemeShapes.ring(c,p,l,t,rr,b);
    }
    /** "20 20 16 16 °C" (FL FR RL RR) in small type across a tile, once the BCM has answered; nothing before. */
    private void tyreTempRow(Canvas c,float l,float rr,float y,int col){
        boolean any=false;StringBuilder b=new StringBuilder();
        for(int k=0;k<4;k++){float t=v(Telemetry.TIRE_TEMP_FL+k);if(!Float.isNaN(t))any=true;b.append(k>0?"  ":"").append(Tiles.tyreTemp(t));}
        if(any)text(c,b.append(" °C").toString(),(l+rr)/2,y,lk>=4?13:10,col,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);
    }
    private void classicTile(Canvas c,float[] r,int sig,int hero){
        float l=r[0],t=r[1],rr=r[2],b=r[3];
        if(layer!=ALL&&(sig==Tiles.TIRES||sig==Tiles.CLUTCH||sig==Tiles.EXHAUST||sig==Tiles.DPF)){   // several values, a filling cell: whole, live
            if(layer==STILL)return;int keep=layer;layer=ALL;try{classicTile(c,r,sig,hero);}finally{layer=keep;}return;}
        if(sig==Tiles.TIRES){   // the four tyres in one tile: FL FR over RL RR, each coloured by its own pressure
            meter(c,l,t,rr,b,"TPMS","psi","",WHITE,Float.NaN,hero,false);boolean crit=false;
            float up=!Float.isNaN(v(Telemetry.TIRE_TEMP_FL))?Math.max(0,NumText.least(10,l+20,b-6,NumText.LEAST_DP)-10):0;   // the phone's larger temperatures: the pressures move up from them
            for(int k=0;k<4;k++){float val=v(Telemetry.TPMS_FL+k);int lv=Tiles.level(Telemetry.TPMS_FL+k,val);crit|=lv==2;
                val(c,fmt("%.0f",val),k%2==0?l+(rr-l)*0.40f:rr-10,t+(k<2?(lk>=4?58:62):lk>=4?94:104)-up*(k<2?.5f:.9f),28,lv==2?D():lv==1?AMBER:WHITE,Paint.Align.RIGHT);}
            tyreTempRow(c,l,rr,lk>=4?b-10:b-4,lk>=4?MUTED:WHITE);
            if(crit)ThemeShapes.ring(c,p,l,t,rr,b);
            return;
        }
        if(sig==Tiles.CLUTCH){   // both DCT clutches; at red the tile fills
            float o=v(Telemetry.CLUTCH_ODD),e=v(Telemetry.CLUTCH_EVEN);boolean hot=Telemetry.clutchLevel(o)==2||Telemetry.clutchLevel(e)==2;
            meter(c,l,t,rr,b,"CLUTCH","°C","",WHITE,Float.NaN,hero,false);if(hot&&lk>=4)rrect(c,l+5,t+5,rr-5,b-5,5,D());else if(hot)fill(c,l+1,t+1,rr-1,b-1,D());
            String[] n={"ODD","EVEN"};float[] x={o,e};
            for(int k=0;k<2;k++){int lv=Telemetry.clutchLevel(x[k]);
                text(c,n[k],lk>=4?l+12:l+10,t+(k==0?60:102),lk>=4?13:11,hot?0xff000000:MUTED,Paint.Align.LEFT,Typeface.DEFAULT_BOLD,1,0);
                val(c,fmt("%.0f",x[k]),lk>=4?rr-12:rr-10,t+(k==0?64:106),30,hot?0xff000000:lv==1?AMBER:WHITE,Paint.Align.RIGHT);}
            if(hot)text(c,"CLUTCH",l+10,t+20,12,0xff000000,Paint.Align.LEFT,Typeface.DEFAULT_BOLD,1,0);
            return;
        }
        if(sig==Tiles.EXHAUST){   // diesel exhaust: before the DPF, before the catalyst
            meter(c,l,t,rr,b,"EXHAUST","°C","",WHITE,Float.NaN,hero,false);
            String[] n={"DPF","CAT"};float[] x={v(Telemetry.DPF_TEMP),v(Telemetry.EGT_CAT)};
            for(int k=0;k<2;k++){text(c,n[k],l+10,t+(k==0?60:102),11,MUTED,Paint.Align.LEFT,Typeface.DEFAULT_BOLD,1,0);
                val(c,fmt("%.0f",x[k]),rr-10,t+(k==0?64:106),30,WHITE,Paint.Align.RIGHT);}
            return;
        }
        if(sig==Tiles.DPF){   // the regeneration trigger, or the delta pressure when the ECU gives only that
            int k=Tiles.dpfLead(v(Telemetry.DPF_SOOT),v(Telemetry.DPF_TRIGGER),v(Telemetry.DPF_DP));boolean regen=v(Telemetry.DPF_REGEN)>0;float x=v(k);
            meter(c,l,t,rr,b,regen?"DPF REGEN":"DPF",Telemetry.UNITS[k],Tiles.text(k,x),regen?AMBER:WHITE,Tiles.fraction(k,x),regen?AMBER:hero,false);
            return;
        }
        float val=Tiles.value(sig,s,st);int lv=Tiles.level(sig,val);
        float gv=Glide.bar(sig,val);   // the bar glides (speed, boost, pedal), the number does not
        float frac=sig==Telemetry.BOOST?(gv-BoostCluster.LO)/((st==null?DriveStats.boostTop(Float.NaN):st.boostTop())-BoostCluster.LO):Tiles.fraction(sig,gv);   // boost -0.2 to the top (owner 12-16)
        boolean tyre=sig>=Telemetry.TPMS_FL&&sig<=Telemetry.TPMS_RR;
        int bar=lv==2?D():lv==1?AMBER:tyre?(Float.isNaN(val)?TRACK:GREEN):hero;
        meter(c,l,t,rr,b,Tiles.caption(sig),Tiles.unit(sig),Tiles.text(sig,val),lv==2?D():lv==1&&!tyre?AMBER:(old(sig)?MUTED:WHITE),frac,bar,lv==2);
        Telemetry.Peak pk=Telemetry.peak(sig);String mx=pk==null||!lp()?null:pk.text(false,true);
        if(mx!=null)text(c,mx,l+12,lk>=4?t+38:t+37,lk>=4?13:10,MUTED,Paint.Align.LEFT,Typeface.DEFAULT,1,0);   // power / torque: this drive's peak under the name
    }
    /** Retro's bottom row: one value in a lit LCD box, red at the critical level. */
    private void retroTile(Canvas c,float[] r,int sig){
        float x=r[0];lcdBox(c,x,r[1],r[2],r[3]);lcdLabel(c,Tiles.caption(sig),x+10,r[1]+18);
        String txt;int col=R_AMBER;
        if(sig==Tiles.TIRES){StringBuilder b=new StringBuilder();int lv=0;
            for(int k=0;k<4;k++){float val=v(Telemetry.TPMS_FL+k);lv=Math.max(lv,Tiles.level(Telemetry.TPMS_FL+k,val));b.append(k>0?" ":"").append(fmt("%.0f",val));}
            mono(c,b.toString(),x+10,r[3]-18,24,lv==2?LCD_RED:lv==1?R_YELLOW:R_AMBER,Paint.Align.LEFT);
            StringBuilder tb=new StringBuilder();boolean any=false;for(int k=0;k<4;k++){float t=v(Telemetry.TIRE_TEMP_FL+k);if(!Float.isNaN(t))any=true;tb.append(k>0?" ":"").append(Tiles.tyreTemp(t));}
            if(any)mono(c,tb.append("C").toString(),x+10,r[3]-5,11,R_AMBER,Paint.Align.LEFT);return;}
        if(sig==Tiles.CLUTCH){float o=v(Telemetry.CLUTCH_ODD),e=v(Telemetry.CLUTCH_EVEN);int lv=Math.max(Telemetry.clutchLevel(o),Telemetry.clutchLevel(e));
            txt=fmt("%.0f",o)+"/"+fmt("%.0f",e);col=lv==2?LCD_RED:lv==1?R_YELLOW:R_AMBER;}
        else if(sig==Tiles.EXHAUST)txt=fmt("%.0f",v(Telemetry.DPF_TEMP))+"/"+fmt("%.0f",v(Telemetry.EGT_CAT));
        else if(sig==Tiles.DPF){int k=Tiles.dpfLead(v(Telemetry.DPF_SOOT),v(Telemetry.DPF_TRIGGER),v(Telemetry.DPF_DP));txt=Tiles.text(k,v(k));if(v(Telemetry.DPF_REGEN)>0)col=R_YELLOW;}
        else{float val=Tiles.value(sig,s,st);int lv=Tiles.level(sig,val);txt=Tiles.text(sig,val);col=lv==2?LCD_RED:lv==1?R_YELLOW:(old(sig)?ClusterKit.mix(R_AMBER,CELL,.5f):R_AMBER);}
        mono(c,txt,x+10,r[3]-16,txt.length()>7?26:36,col,Paint.Align.LEFT);
        Telemetry.Peak pk=Telemetry.peak(sig);String mx=pk==null?null:pk.text(false,true);
        if(mx!=null)mono(c,mx,r[2]-10,r[1]+18,10,R_AMBER,Paint.Align.RIGHT);   // power / torque: this drive's peak opposite the name
    }
    /** Stepped rev curve: columns rise like a torque curve; lit up to the current rpm, red past the redline. */
    private void revCurve(Canvas c,float l,float t,float rr,float b){
        int n=48,hero=thAcc,off=TRACK;
        float w=(rr-l)/n,rpm=v(0),lit=Float.isNaN(rpm)?0:rpm/prof.maxRpm,red=prof.redline/prof.maxRpm;
        PowerCurve.Shade sh=PowerBand.active(prof.redline);   // RPM 바에 토크 농담: lit columns fade, unlit ones lean in, by the learned torque
        for(int i=0;i<n;i++){
            float f=(i+1f)/n,h=(b-t-14)*Math.min(1f,(float)Math.pow(Math.min(1f,f/0.3f),0.7f))*0.85f+(b-t-14)*0.15f,cr=(i+.5f)/n*prof.maxRpm;
            int col=f<=lit?(f>red?D():sh==null?hero:PowerBand.lit(sh,cr,hero,off)):sh==null||f>red?off:PowerBand.unlit(sh,cr,off,hero);
            if(layer==STILL)col=sh==null?off:col;else if(layer==LIVE&&sh==null&&col==off)continue;   // still: the dark columns (shaded: all, live); live: the lit ones
            if(layer==STILL&&sh!=null)continue;
            fill(c,l+i*w+1,b-h,l+(i+1)*w-1,b,col);
        }
        if(lp()){ColdRpm.hbar(c,l,t+14,rr,b,prof.maxRpm,0);ColdRpm.label(c,l+4,t+36,11,Paint.Align.LEFT);}   // 냉간 한계: over the columns, live (it moves as the engine warms)
        if(lp()){String ln=PowerBand.barsNote(prof.redline);if(ln!=null)text(c,ln,l+4,t+20,10,MUTED,Paint.Align.LEFT,Typeface.DEFAULT,1,0);}   // live layer: the % moves
        if(sp())for(int g=1;g<=prof.topGear;g++)bigItalic(c,String.valueOf(g),l+(rr-l)*(g-.5f)/prof.topGear,t+10,13,hero,Paint.Align.CENTER);
    }

    /** RPM 바에 토크 농담 on 랠리: the cells drawn once per shade into a bitmap, each column faded toward black by the torque there. */
    private android.graphics.Bitmap rally;private Object rallyAt;private String rallyKey="";
    private void rallyBar(Canvas c,PowerCurve.Shade sh,int n,float l,float rr){
        int w=Math.round(rr-l),h=34;String k=n+"/"+prof.maxRpm+"/"+Theme.current().id;
        if(rally==null||rally.isRecycled()||rallyAt!=sh||!k.equals(rallyKey)){
            if(rally!=null&&!rally.isRecycled())rally.recycle();rally=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
            Canvas m=new Canvas(rally);int from=0,cur=0;
            for(int x=0;x<=w;x++){int k2=0;
                if(x<w){int ci=Math.min(n-1,(int)(x*n/(float)w));k2=PowerBand.lit(sh,(x+.5f)/w*prof.maxRpm,col(mix(0xffee2222,0xff55ff22,n==1?0:ci/(n-1f))),0xff000000);}
                if(x==0)cur=k2;else if(x==w||k2!=cur){p.setStyle(Paint.Style.FILL);p.setColor(cur);m.drawRect(from,0,x,h,p);from=x;cur=k2;}}
            rallyAt=sh;rallyKey=k;}
        c.drawBitmap(rally,l,60,null);
    }

    // ---- Retro -----------------------------------------------------------------------------------------------
    private void retro(Canvas c){
        // Segment rev bar with gear numbers.
        int n=18;float rpm=v(0),lit=Float.isNaN(rpm)?0:rpm/prof.maxRpm*n,red=prof.redline/prof.maxRpm*n,w=(776-2f*(n-1))/n;
        for(int i=0;i<n;i++)fill(c,12+i*(w+2),58,12+i*(w+2)+w,72,i<lit?(i>=red?LCD_RED:R_YELLOW):i>=red?0xff3a0a06:R_DIM);
        ColdRpm.hbar(c,12,58,788,72,prof.maxRpm,4);   // 냉간 한계
        for(int g=1;g<=prof.topGear;g++)mono(c,String.valueOf(g),12+776*(g-.5f)/prof.topGear,88,12,g==prof.topGear?LCD_RED:ORANGE,Paint.Align.CENTER);
        // Left: boost with session and last-pull peaks, then four bar graphs.
        lcdBox(c,12,96,262,372);
        lcdLabel(c,"BOOST",20,112);mono(c,fmt("%+.2f",v(Telemetry.BOOST)),20,140,26,R_AMBER,Paint.Align.LEFT);
        lcdLabel(c,"MAX",170,112);mono(c,fmt("%.2f",st==null?Float.NaN:st.maxBoost),170,140,20,LCD_RED,Paint.Align.LEFT);
        lcdLabel(c,"PULL",170,156);mono(c,fmt("%.2f",st==null?Float.NaN:st.pullMaxBoost),170,182,20,R_AMBER,Paint.Align.LEFT);
        String[] cap={"CLT","INT","THR","BRK"};int[] sig={2,Telemetry.INTAKE,9,10};float[] lo={40,0,0,0},hi={120,80,100,150};
        String[] f={"%.0f","%.0f","%.0f","%.1f"};
        for(int i=0;i<4;i++){
            float x=28+i*58,val=v(sig[i]);
            lcdLabel(c,cap[i],x,200);
            segBar(c,x,206,x+18,340,Float.isNaN(val)?0:(val-lo[i])/(hi[i]-lo[i]));
            mono(c,fmt(f[i],val),x+9,362,14,R_AMBER,Paint.Align.CENTER);
        }
        // Centre: speed, gear, drive mode.
        mono(c,fmt("%.0f",v(7)),400,140,40,R_YELLOW,Paint.Align.CENTER);
        float pop=Math.max(0,1-(now-popAt)/(float)POP_MS);float g=v(8);
        String gt=Telemetry.gearText(g,v(Telemetry.GEAR_SELECTOR),prof);
        mono(c,gt,400,320,big(gt,170)*(1+.2f*pop),pop>0?mix(0xffffffff,R_AMBER,pop):R_AMBER,Paint.Align.CENTER);
        float mode=v(Telemetry.DRIVE_MODE);String m=Float.isNaN(mode)?"—":Telemetry.driveModeLabel((int)mode);
        lcdBox(c,340,334,460,364);mono(c,m,400,356,18,PINK,Paint.Align.CENTER);
        // Right: car outline with the four tyres.
        lcdBox(c,538,96,788,372);lcdLabel(c,"TPMS psi",663,112);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);p.setColor(col(ORANGE));r.set(638,128,688,352);c.drawRoundRect(r,14,14,p);
        c.drawLine(663,148,663,332,p);p.setStyle(Paint.Style.FILL);
        int[] ts={Telemetry.TPMS_FL,Telemetry.TPMS_FR,Telemetry.TPMS_RL,Telemetry.TPMS_RR};
        for(int i=0;i<4;i++){
            boolean right=i%2==1,rear=i>=2;float val=v(ts[i]);boolean crit=!Float.isNaN(val)&&val<TIRE_CRIT;
            float x=right?694:616,y=rear?268:148;
            fill(c,x,y,x+16,y+40,Float.isNaN(val)?R_DIM:crit?D():val<TIRE_LOW?R_LOW:CYAN);
            if(crit)ThemeShapes.ring(c,p,x-3,y-3,x+19,y+43);
            mono(c,fmt("%.0f",val),right?780:548,y+28,22,R_AMBER,right?Paint.Align.RIGHT:Paint.Align.LEFT);
            float tt=v(Telemetry.TIRE_TEMP_FL+i);if(!Float.isNaN(tt))mono(c,fmt("%.0f",tt)+"°",right?780:548,y+42,11,R_AMBER,right?Paint.Align.RIGHT:Paint.Align.LEFT);
        }
        // Bottom: four tiles, hold one to pick what it shows (default: last corner's lowest speed and peak G, live G, battery).
        for(int i=0;i<Tiles.RECTS[Tiles.RETRO].length;i++)retroTile(c,Tiles.RECTS[Tiles.RETRO][i],Tiles.signal(Tiles.RETRO,i,prof));
    }
    private void lcdBox(Canvas c,float l,float t,float rr,float b){
        fill(c,l,t,rr,b,CELL);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(col(FRAME));c.drawRect(l+.5f,t+.5f,rr-.5f,b-.5f,p);p.setStyle(Paint.Style.FILL);
    }
    private void lcdLabel(Canvas c,String str,float x,float y){text(c,str,x,y,13,0xffff8f60,Paint.Align.LEFT,Typeface.MONOSPACE,1,0);}   // 10 px dim red was hard to read (12-06 preview)
    private void mono(Canvas c,String str,float x,float y,float size,int color,Paint.Align align){text(c,str,x,y,size,color,align,Typeface.MONOSPACE,1,-0.2f);}
    /** Segmented vertical bar, filled bottom-up to fraction 0..1. */
    private void segBar(Canvas c,float l,float t,float rr,float b,float fraction){
        int n=15;float h=(b-t)/n,lit=Math.max(0,Math.min(1,fraction))*n;
        for(int i=0;i<n;i++){float y=b-(i+1)*h;fill(c,l,y+1,rr,y+h-1,i<lit?ORANGE:R_DIM);}
    }

    // ---- Rally -----------------------------------------------------------------------------------------------
    private void rally(Canvas c){
        fill(c,0,52,800,480,0xff000000);
        int fr=Theme.current().id.equals("n")?0xffdddddd:Theme.current().accent;   // the white outlines take the theme's accent (N: white)
        // Rev bar: one cell per gear (an IVT: 7 plain ones), green to red, white marker at the current rpm.
        int n=prof.topGear>0?prof.topGear:7;float l=12,rr=788,w=(rr-l)/n,rpm=v(0);
        PowerCurve.Shade sh=PowerBand.active(prof.redline);
        if(sh!=null)rallyBar(c,sh,n,l,rr);
        for(int i=0;i<n;i++){
            if(sh==null)fill(c,l+i*w,60,l+(i+1)*w,94,mix(0xffee2222,0xff55ff22,n==1?0:i/(n-1f)));
            if(prof.topGear>0)wide(c,String.valueOf(i+1),l+(i+.5f)*w,87,24,0xff111111);
        }
        ColdRpm.hbar(c,l,60,rr,94,prof.maxRpm,4);   // 냉간 한계: under the white rpm marker
        if(!Float.isNaN(rpm)){float x=l+(rr-l)*Math.max(0,Math.min(1,rpm/prof.maxRpm));fill(c,x-2,56,x+2,98,0xffffffff);}
        frame(c,l,60,rr,94,fr);
        {String ln=PowerBand.barsNote(prof.redline);if(ln!=null)text(c,ln,rr-6,116,10,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT,1,0);}   // in the boost box's free corner, under the bar's end
        // Speed | gear | boost, tyres | gear | temperatures, then four small boxes.
        frame(c,12,102,262,162,fr);wide(c,fmt("%.0f",v(7)),137,150,40,0xffffffff);
        frame(c,538,102,788,162,fr);wide(c,fmt("%.2f",v(Telemetry.BOOST)),663,150,36,0xffffffff);
        frame(c,270,102,530,356,fr);
        float pop=Math.max(0,1-(now-popAt)/(float)POP_MS),g=v(8);
        int gearCol=Theme.current().id.equals("n")?0xff77ffff:Theme.current().accent;
        String gt=Telemetry.gearText(g,v(Telemetry.GEAR_SELECTOR),prof);
        wide(c,gt,400,320,big(gt,220)*(1+.2f*pop),pop>0?mix(0xffffffff,gearCol,pop):gearCol);
        frame(c,12,170,262,356,fr);caption(c,"TIRE PRESS",137,190);
        int[] ts={Telemetry.TPMS_FL,Telemetry.TPMS_FR,Telemetry.TPMS_RL,Telemetry.TPMS_RR};
        for(int i=0;i<4;i++){float val=v(ts[i]);boolean crit=!Float.isNaN(val)&&val<TIRE_CRIT;
            wide(c,fmt("%.0f",val),i%2==0?80:194,i<2?256:330,40,crit?D():!Float.isNaN(val)&&val<TIRE_LOW?AMBER:0xffffffff);
            float tt=v(Telemetry.TIRE_TEMP_FL+i);if(!Float.isNaN(tt))wide(c,fmt("%.0f",tt)+"°C",i%2==0?80:194,i<2?276:350,12,0xffbbbbbb);}
        frame(c,538,170,788,356,fr);caption(c,"COOLANT · INTAKE",663,190);
        wide(c,fmt("%.0f",v(2)),606,290,44,temp(v(2),100,110),108);wide(c,fmt("%.0f",v(Telemetry.INTAKE)),722,290,44,temp(v(Telemetry.INTAKE),60,80),108);   // two to a frame: 3 digits each met in the middle (12-16)
        float mode=v(Telemetry.DRIVE_MODE);
        frame(c,12,364,262,428,fr);wide(c,Float.isNaN(mode)?"—":Telemetry.driveModeLabel((int)mode),137,408,26,0xffffffff);
        frame(c,270,364,396,428,0xff22dddd);wide(c,fmt("%.0f",RpmText.step(rpm)),333,406,22,0xffffffff);
        frame(c,404,364,530,428,0xffee7722);wide(c,fmt("%.0f",v(Telemetry.RANGE)),467,406,22,0xffffffff);
        frame(c,538,364,788,428,fr);wide(c,fmt("%.0f",v(9))+"%",663,408,28,0xffffffff);
        warnings(c,436,472);
    }
    /** Rounded white outline (radius 7), the Rally look in every theme. */
    private void frame(Canvas c,float l,float t,float rr,float b,int color){
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);p.setColor(col(color));r.set(l,t,rr,b);c.drawRoundRect(r,7,7,p);p.setStyle(Paint.Style.FILL);
    }
    private void wide(Canvas c,String str,float x,float y,float size,int color,float maxW){p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(size);float w=p.measureText(str)*1.25f;wide(c,str,x,y,w>maxW?size*maxW/w:size,color);}
    private void wide(Canvas c,String str,float x,float y,float size,int color){text(c,str,x,y,size,color,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1.25f,0);}
    private void caption(Canvas c,String str,float x,float y){text(c,str,x,y,12,0xffcccccc,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);}

    // ---- shared pieces -----------------------------------------------------------------------------------------
    /** Lamp strip: each cell lights only while its signal is on (wiper in the accent, everything else as a warning). */
    private boolean solidPage;   // 클래식 is on show: lk is its look
    private void lamps(Canvas c,int[] sig,String[] name,float t,float b,boolean wiperFirst){
        float l=12,rr=788,gap=4,w=(rr-l-gap*(sig.length-1))/sig.length;
        for(int i=0;i<sig.length;i++){
            float x=l+i*(w+gap),val=v(sig[i]);boolean on=!Float.isNaN(val)&&val>0;
            int col=on?(wiperFirst&&i==0?BLUE:D()):PANEL;
            if(lk>=4&&solidPage){if(on)rrect(c,x+2.5f,t+.5f,x+w-2.5f,b+1.5f,3.5f,col);text(c,name[i],x+w/2,b-2.3f,13,on?BG:Float.isNaN(val)?0xff3d474d:MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);continue;}
            fill(c,x,t,x+w,b,col);
            if(on&&col==D())ThemeShapes.ring(c,p,x,t,x+w,b);
            text(c,name[i],x+w/2,b-4,10,on?BG:Float.isNaN(val)?TRACK:MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);
        }
    }
    private void warnings(Canvas c,float t,float b){
        boolean low=false,tpms=false;for(int i=Telemetry.TPMS_FL;i<=Telemetry.TPMS_RR;i++){float x=v(i);if(!Float.isNaN(x)){tpms=true;if(x<TIRE_LOW)low=true;}}
        int[] sig={Telemetry.PARK_BRAKE,Telemetry.ESC,Telemetry.ABS,Telemetry.TCS};
        String[] name={"PARK BRAKE","ESC OFF","ABS","TCS OFF","TPMS","DPF"};   // ESC / TCS light when switched off
        int base=prof.fuel==VehicleProfile.Fuel.DIESEL?6:5;   // a diesel adds the DPF lamp, amber while regenerating
        int n=base+1;   // the last cell is the engine warning lamp (MIL), drawn as the icon
        float l=12,rr=788,gap=4,w=(rr-l-gap*(n-1))/n;boolean halves=split&&n==7&&lk>=4&&solidPage;if(halves)w=(384-gap*3)/4;   // a diesel's seven: four in the left half, three in the right
        for(int i=0;i<n;i++){
            float x=l+i*(w+gap);if(halves&&i>=4){w=(384-gap*2)/3;x=404+(i-4)*(w+gap);}
            if(i==n-1){   // engine lamp: the glyph, amber when lit, dim when off
                float mil=v(Telemetry.MIL);boolean on=!Float.isNaN(mil)&&mil>0;
                if(lk<4||!solidPage)fill(c,x,t,x+w,b,on?AMBER:PANEL);else if(on)rrect(c,x+4,t+5,x+w-4,b-4,5,AMBER);
                MilLamp.draw(c,x+w/2,(t+b)/2,Math.min(b-t-10,22),on?BG:Float.isNaN(mil)?TRACK:MUTED);
                continue;
            }
            float val=i<4?v(sig[i]):i==4?(!tpms?Float.NaN:low?1:0):v(Telemetry.DPF_REGEN);boolean on=!Float.isNaN(val)&&val>0,seen=!Float.isNaN(val);
            if(lk<4||!solidPage)fill(c,x,t,x+w,b,on?(i==5?AMBER:D()):PANEL);else if(on)rrect(c,x+4,t+5,x+w-4,b-4,5,i==5?AMBER:D());
            if(on&&i<5&&(lk<4||!solidPage))ThemeShapes.ring(c,p,x,t,x+w,b);
            text(c,name[i],x+w/2,b-11,13,on?BG:seen?MUTED:lk>=4&&solidPage?0xff3d474d:TRACK,Paint.Align.CENTER,Typeface.DEFAULT_BOLD,1,0);
        }
    }
    /** Gear numeral with the 150 ms change pop: flashes white and shrinks from 1.2x back to size. */
    private void gearNumeral(Canvas c,float x,float y,float size,int color){
        float pop=Math.max(0,1-(now-popAt)/(float)POP_MS);
        float g=v(8);String shown=Telemetry.gearText(g,v(Telemetry.GEAR_SELECTOR),prof);
        bigItalic(c,shown,x,y,big(shown,size)*(1+.2f*pop),pop>0?mix(0xffffffff,color,pop):color,Paint.Align.CENTER);
    }
    /** Two-character gears (M4, the manual gate) shrink so they stay inside the gear box. */
    private static float big(String gear,float size){return gear.length()>1?size*0.62f:size;}
    private int temp(float t,float warn,float crit){return Float.isNaN(t)?WHITE:t>=crit?D():t>=warn?AMBER:WHITE;}

    private float v(int i){return i>=0&&i<s.length&&s[i].valid&&!Float.isNaN(s[i].value)&&!Float.isInfinite(s[i].value)?Telemetry.displayValue(i,s[i].value):Float.NaN;}
    private static String fmt(String f,float x){return Float.isNaN(x)?"—":Telemetry.format(f,x);}
    /** The bottom line's readouts, unit and all in one format: Telemetry.format keeps the text while the value stands. */
    private static final int[] FOOT_SIG={Telemetry.BAT_VOLTAGE,Telemetry.FUEL_RATE,Telemetry.AVG_FUEL,Telemetry.RANGE,Telemetry.ODOMETER,11};
    private static final String[] FOOT_FMT={"%.1fV","%.1fL/h","%.1fkm/L","%.0fkm","%.0fkm","%.2f"},FOOT_NONE={"—V","—L/h","—km/L","—km","—km","—"};
    private String foot(int i){float x=v(FOOT_SIG[i]);return Float.isNaN(x)?FOOT_NONE[i]:Telemetry.format(FOOT_FMT[i],i==5?Math.abs(x):x);}
    private void fill(Canvas c,float l,float t,float rr,float b,int color){p.setStyle(Paint.Style.FILL);p.setColor(col(color));c.drawRect(l,t,rr,b,p);}
    private void bigItalic(Canvas c,String str,float x,float y,float size,int color,Paint.Align align){
        text(c,str,x,y,size,color,align,Typeface.DEFAULT_BOLD,1,-0.2f);
    }
    private void text(Canvas c,String str,float x,float y,float size,int color,Paint.Align align,Typeface face,float scaleX,float skewX){
        p.setStyle(Paint.Style.FILL);p.setColor(col(color));p.setTypeface(face);p.setTextSize(size);p.setTextAlign(align);
        p.setTextScaleX(scaleX);p.setTextSkewX(skewX);NumText.draw(c,str,x,y,p);p.setTextScaleX(1);p.setTextSkewX(0);
    }
    private static int mix(int a,int b,float t){
        int o=0xff000000;for(int sh=0;sh<24;sh+=8){int x=(a>>sh)&255,y=(b>>sh)&255;o|=Math.round(y+(x-y)*t)<<sh;}return o;
    }
}
