package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import java.util.Locale;

/**
 * 수동 screen, after the layout of the Reventón's digital mode (not its artwork): thin glowing lines on black, two
 * mirrored Λ gauges. Left Λ = rpm, right Λ = speed; each fills its legs upward together, and its ring (the current gear,
 * the speed) is joined to that level on both legs. Under the left apex hangs the gear column (6MT: 6-1 N R; 7DCT: 7-1
 * N R P); the predicted gears are drawn on it the same way as the current one, joined to their rpm on the legs instead
 * of a number: each gear down that the engine can take in its colour (6MT one to three down, DCT the next one), the gear
 * up ringed cyan at where it would land (RevMatch: the 6MT's ratio table, else ratios learned while driving). On a 6MT
 * the gear the blip is matched to turns green. Under the right apex: the speed ring and lamps
 * (6MT: clutch, brake, throttle, heel-and-toe; DCT: manual gate, brake, throttle, clutch heat). Centre: a curved-grid
 * G meter, four small arcs, and the last shift's numbers (DCT: with the clutch temperatures above them).
 *
 * 모습 (owner 12-13): 1 원형 = one 270° rpm dial in the middle (the targets as gear bubbles round its rim), the gear column
 * and the lamps at the left, the speed and the last shift at the right; 2 막대 = a long rpm bar across the top (the targets
 * hang under it as gear chips), the gears in a row, the lamps in a row, the speed and the last shift at the right. Every look
 * keeps the same meanings (gear inks, the green match, the gear up ringed in the accent, the red redline); only look 0 keeps
 * the Λ. A tap on the look's own figure (the Λ, the dial, the bar: control) is the targets-always switch; elsewhere it
 * steps the look by half.
 */
final class LambdaCluster extends ClusterKit {
    /** 모습 (owner 12-13): the look on show, kept as its setting (PitRenderer.lookKey); 0 = the original. */
    static final String[] NAMES={"기본","원형","막대"};static final int COUNT=NAMES.length;static int style;
    static int validStyle(int s){return s>=0&&s<COUNT?s:0;}
    private static final int CYAN=0xff5fe3e0,WH=0xfff2f6f8,DIM=0xff17302f,OR=0xffff8a3a,LINE_=0xff36575a,GREY=0xff7f9a9c,
        GREEN=0xff3ddc84,BLUE=0xff4aa8ff,RED=0xffff4059,AMBER=0xffffb84d,INK=0xff000000;
    /** One colour per gear (index = gear), from the owner's sketch: 5 teal, 4 yellow, 3 red, 2 purple. */
    private static final int[] GEAR_INK={0,0xffff5fa8,0xff9b5cff,0xffff6a4d,0xffffe04a,0xff2fe0c4,0xff5ab4ff,0xffc0c8ff,0xff9be86a};
    { tintKey=CYAN;keep=new int[]{GREEN,BLUE,RED,AMBER,OR,0xffff5fa8,0xff9b5cff,0xffff6a4d,0xffffe04a,0xff2fe0c4,0xff5ab4ff,0xffc0c8ff,0xff9be86a};follow=true; }   // cyan becomes the accent; gear inks and states stay
    private static final float TOP=112,BOT=446,HALF=118,APEX=30,BAND=11,SPEED_MAX=260;   // a steep Λ
    private static final float LCX=172,RCX=628,COL_Y0=TOP+50,COL_Y1=412;   // the two Λ centres, mirrored about x = 400
    int shiftTarget=6000;   // set by PitRenderer from 설정 → RPM
    /** Chakra Petch (SIL OFL, apps/dashboard/res/raw), loaded by VehicleDash; null falls back to the system face. This screen only. */
    static volatile Typeface FACE,FACE_BOLD;
    private static Typeface face(){return FACE!=null?FACE:Typeface.MONOSPACE;}
    private static Typeface faceBold(){return FACE_BOLD!=null?FACE_BOLD:Typeface.DEFAULT_BOLD;}
    @Override protected void bold(Canvas c,String str,float x,float y,float size,int color,Paint.Align align){text(c,str,x,y,size,color,align,faceBold());}
    @Override protected void mono(Canvas c,String str,float x,float y,float size,int color,Paint.Align align){text(c,str,x,y,size,color,align,face());}
    private final int[] tg=new int[3];private final float[] tr=new float[3];
    /** The accent: cyan, or the drive mode's colour while 설정 → 화면 옵션 → 모드 색 is on (Theme.mode). */
    private int acc=CYAN;

    private float legX(float cx,boolean left,float f){float b=left?cx-HALF:cx+HALF,t=left?cx-APEX:cx+APEX;return b+(t-b)*f;}
    private float legY(float f){return BOT+(TOP-BOT)*f;}
    private GearRatios learned(){return st==null?null:st.ratios;}

    /** Tap the rpm Λ: downshift targets always at full colour instead of dim until the clutch / brake (saved by VehicleDash). */
    public static boolean downAlways;
    @Override boolean tap(float x,float y){
        if(control(x,y)){downAlways=!downAlways;switchUntil=now+1800;return true;}
        return lookStep(x<400?-1:1);
    }
    /** The switch's place (car body px), small since 12-14 (owner, H2: the whole left Λ took the left half's 이전 모습): look 0
     *  the gear column inside the Λ, 1 the hub (the gear), 2 the strip the target chips hang in. Elsewhere the halves step. */
    @Override boolean control(float x,float y){
        switch(validStyle(style)){
            case 1:return (x-DCX)*(x-DCX)+(y-DCY)*(y-DCY)<=92*92;
            case 2:return x>=BL&&x<=BR&&y>=BB+24&&y<=BB+80;
            default:return x>=LCX-32&&x<=LCX+32&&y>=COL_Y0-24&&y<=COL_Y1+24;}
    }
    @Override void taps(Taps t){
        t.probe("lambda.switch",new Taps.Hit(){public int at(float x,float y){return control(x,y)?0:-1;}},new String[]{"downshift targets always"},downAlways?"on":"off",Taps.TAP);
        t.halves(400);}
    private long switchUntil;   // the switch's banner
    private long bannerUntil;
    @Override boolean lookStep(int dir){if(lookArmed(this,now))style=stepped(validStyle(style),dir,COUNT);bannerUntil=now+1800;return true;}   // driving: a first tap only names the look (M2)
    private int lineC=LINE_,dimC=DIM;
    private Bitmap face;private String faceKey="";private final RectF arcR=new RectF();
    @Override void trim(){super.trim();face=recycle(face);faceKey="";}
    @Override protected void draw(Canvas c){
        style=validStyle(style);tintKey=style==0?CYAN:0;   // look 0 tints round its cyan; the others take th() colours
        if(style==0)draw0(c);
        else{themeLook();prep();acc=th(CYAN,CYAN);lineC=th(LINE_,CYAN);dimC=th(DIM,CYAN);
            String key=style+"/"+thAcc+"/"+ownPal+"/"+prof.maxRpm+"/"+prof.redline+"/"+mt+"/"+(FACE_BOLD!=null)+"/"+Look.key();
            if(stale(face,800,428)||!key.equals(faceKey)){face=recycle(face);face=sheet(800,428,true);faceKey=key;
                if(!stored(face,"lambda"+style,key)){Canvas fc=on(face);fc.translate(0,-52);if(style==1)faceRound(fc);else faceBar(fc);store(face,"lambda"+style,key);}}
            put(c,face,0,52,800,428);
            if(style==1)drawRound(c);else drawBar(c);}
        lookDots(c,style,COUNT,474);lookBanner(c,NAMES[style],style,COUNT,bannerUntil);
        if(now<switchUntil&&now>=bannerUntil)banner(c,t("다운시프트 목표 늘 진하게")+" · "+t(downAlways?"켬":"끔"));
    }
    /** 기본's pass: 0 everything (as before), 1 the still layer (ClusterKit.still), 2 the frame over it (speed_draw 12-20). */
    private int pass;
    /** 기본's still: the background, both Λs' legs, unlit bands and scales, the centre's grid, the small arcs' unlit ticks and names. */
    @Override protected void stillPart(Canvas c){
        int was=pass;pass=1;
        try{boolean mt=prof.trans==VehicleProfile.Trans.MT;
            fill(c,0,52,800,480,0xff000000);
            lambda(c,LCX,0,prof.redline/prof.maxRpm,acc,false);
            for(int k=1;k*1000<=prof.maxRpm;k++)scale(c,LCX,k*1000/prof.maxRpm,String.valueOf(k),k*1000>=prof.redline?RED:WH);
            mono(c,"rpm",LCX,BOT+22,11,GREY,Paint.Align.CENTER);
            lambda(c,RCX,0,2,GREEN,false);
            for(int k=20;k<=SPEED_MAX;k+=40)scale(c,RCX,k/SPEED_MAX,String.valueOf(k),WH);
            mono(c,"km/h",RCX,BOT+22,11,GREY,Paint.Align.CENTER);
            centre(c,mt);}
        finally{pass=was;}
    }
    private void draw0(Canvas c){
        lineC=LINE_;dimC=DIM;
        int ma=Theme.modeAccent();acc=ma!=0?0xff000000|ma:CYAN;
        float rpm=v(0),kmh=v(7),gear=v(8);boolean mt=prof.trans==VehicleProfile.Trans.MT;int matched=RevMatch.matched(s,prof,learned());
        still(c,key(key(key(key(2,prof.maxRpm),prof.redline),mt?1:0),acc));pass=2;
        try{draw0Live(c,rpm,kmh,gear,mt,matched);}finally{pass=0;}
    }
    private void draw0Live(Canvas c,float rpm,float kmh,float gear,boolean mt,int matched){
        boolean shift=!Float.isNaN(rpm)&&rpm>=shiftTarget;
        String shown=Telemetry.gearText(gear,v(Telemetry.GEAR_SELECTOR),prof);
        int rc=matched>0?GREEN:shift?(blink(now,120)?BLUE:DIM):acc;
        lambda(c,LCX,Float.isNaN(rpm)?0:rpm/prof.maxRpm,prof.redline/prof.maxRpm,rc,matched>0||shift);
        {float cf=ColdRpm.at(prof.maxRpm);if(!Float.isNaN(cf))level(c,cf,ColdRpm.AMBER,false);}   // 냉간 한계: a bar across both legs, as the gears' predicted rpm
        gears(c,rpm,s[7].valid?s[7].value:Float.NaN,gear,shown,mt,matched);   // the car's speed: ratios are learned against it
        bold(c,fmt("%.0f",RpmText.step(rpm)),LCX,BOT+4,20,matched>0?GREEN:WH,Paint.Align.CENTER);
        lambda(c,RCX,Float.isNaN(kmh)?0:kmh/SPEED_MAX,2,GREEN,false);
        lamps(c,kmh,shown,mt);
        bold(c,"MAX "+fmt("%.0f",st==null?Float.NaN:st.maxSpeed),RCX,BOT+4,18,WH,Paint.Align.CENTER);
        centre(c,mt);
    }
    /** Both legs of a Λ and their inner bands filled to fraction f; red past fraction red (unless over). */
    private void lambda(Canvas c,float cx,float f,float red,int col,boolean over){
        if(pass!=2){line(c,legX(cx,true,0),BOT,legX(cx,true,1),TOP,2,LINE_);line(c,legX(cx,false,0),BOT,legX(cx,false,1),TOP,2,LINE_);}
        if(pass==1){bands(c,cx,0,1,DIM);return;}   // the still: every band unlit, one shape a leg
        f=clamp(f,0,1);int seg=40;
        // Whole segments of one colour are drawn as one band (their ends stay on the 1/40 steps, so the shapes repeat and
        // are kept); only the segment the fill ends in is split. Was 80 paths a Λ every frame, now about 8.
        int runFrom=-1,runTo=0,runCol=0;
        for(int i=0;i<seg;i++){float a=i/(float)seg,b=(i+1)/(float)seg;
            int k=a<f?(!over&&a>=red?RED:col):DIM;
            if(a<f&&f<b){   // the fill ends inside: lit to f, dim after, each on its own
                if(runFrom>=0){bands(c,cx,runFrom/(float)seg,runTo/(float)seg,runCol);runFrom=-1;}
                bands(c,cx,a,f,k);bands(c,cx,f,b,DIM);continue;}
            if(runFrom>=0&&runCol==k&&runTo==i){runTo=i+1;continue;}
            if(runFrom>=0)bands(c,cx,runFrom/(float)seg,runTo/(float)seg,runCol);
            runFrom=i;runTo=i+1;runCol=k;}
        if(runFrom>=0)bands(c,cx,runFrom/(float)seg,runTo/(float)seg,runCol);
    }
    private void bands(Canvas c,float cx,float a,float b,int col){if(pass==2&&col==DIM)return;band(c,cx,true,a,b,col);band(c,cx,false,a,b,col);}   // the frame: unlit runs are in the still
    private void band(Canvas c,float cx,boolean left,float a,float b,int col){
        float sg=left?1:-1,xa=legX(cx,left,a)+3*sg,xb=legX(cx,left,b)+3*sg;
        float ya=legY(a),yb=legY(b);path.reset();path.moveTo(xa,ya);path.lineTo(xb,yb);path.lineTo(xb+BAND*sg,yb);path.lineTo(xa+BAND*sg,ya);path.close();poly(c,col,key(key(key(key(key(7,xa),ya),xb),yb),BAND*sg));
    }
    /** Lines from both legs' inner edge at fraction f to the two sides of a ring at (cx, y), solid or dashed. */
    private void join(Canvas c,float cx,float f,float y,float half,float w,int col){join(c,cx,f,y,half,w,col,false);}
    private void join(Canvas c,float cx,float f,float y,float half,float w,int col,boolean dashed){
        f=clamp(f,0,1);float ly=legY(f);
        seg(c,legX(cx,true,f)+3+BAND,ly,cx-half,y,w,col,dashed);seg(c,legX(cx,false,f)-3-BAND,ly,cx+half,y,w,col,dashed);
    }
    private void seg(Canvas c,float x1,float y1,float x2,float y2,float w,int col,boolean dashed){
        if(!dashed){rline(c,x1,y1,x2,y2,w,col);return;}
        float len=(float)Math.hypot(x2-x1,y2-y1),on=10,off=6;
        for(float d=0;d<len;d+=on+off){float a=d/len,b=Math.min(len,d+on)/len;rline(c,x1+(x2-x1)*a,y1+(y2-y1)*a,x1+(x2-x1)*b,y1+(y2-y1)*b,w,col);}
    }
    /** A tick and numeral outside both legs at fraction f. */
    private void scale(Canvas c,float cx,float f,String label,int col){
        float y=legY(f),xl=legX(cx,true,f),xr=legX(cx,false,f);
        line(c,xl-12,y,xl-2,y,2,col);line(c,xr+2,y,xr+12,y,2,col);
        mono(c,label,xl-16,y+7,19,col,Paint.Align.RIGHT);mono(c,label,xr+16,y+7,19,col,Paint.Align.LEFT);
    }
    /** The gear column under the rpm apex, with the downshift targets drawn onto it. */
    private void gears(Canvas c,float rpm,float kmh,float gear,String shown,boolean mt,int matched){
        // the gears, then one circle for N / R / P that shows whichever the car is in (N, dimmed, while driving)
        String cur=lit(shown);
        boolean still=cur.equals("N")||cur.equals("R")||cur.equals("P");
        String[] gs=labels(prof,still?cur:"N");
        float dy=(COL_Y1-COL_Y0)/(gs.length-1),rad=Math.min(18,dy/2-2);float fs=rad>=17?22:19;
        int n=RevMatch.targets(s,prof,learned(),tg,tr),alpha=downAlways||RevMatch.active(s)?0xff:0x80;
        int g=Float.isNaN(gear)?0:(int)gear;   // the gear up and where it would land
        float up=g>=1&&g<prof.topGear&&!Float.isNaN(kmh)&&kmh>=10?RevMatch.rpmIn(prof,learned(),kmh,g+1):Float.NaN;
        // a bar across each leg at each predicted rpm, in the gear's colour: shows the level against the scale and the redline
        for(int j=0;j<n;j++){boolean ok=tg[j]==matched;int col=((ok?GREEN:GEAR_INK[tg[j]])&0xffffff)|((g-tg[j]>=2?0x99:0xcc)*alpha/0xff<<24);
            level(c,tr[j]/prof.maxRpm,col,!ok&&g-tg[j]>=2);}
        if(!Float.isNaN(up))level(c,up/prof.maxRpm,(acc&0xffffff)|0x80000000,false);
        for(int i=0;i<gs.length;i++){float y=COL_Y0+i*dy;boolean on=gs[i].equals(cur);
            int t=-1;for(int j=0;j<n;j++)if(String.valueOf(tg[j]).equals(gs[i]))t=j;
            boolean isUp=!Float.isNaN(up)&&gs[i].equals(String.valueOf(g+1))&&!gs[i].equals(cur);
            if(t>=0){boolean ok=tg[t]==matched;int col=((ok?GREEN:GEAR_INK[tg[t]])&0xffffff)|(alpha<<24);
                // a gear down: joined to its rpm like the current gear, a little lighter (dashed two or more gears away); green
                // on a match. 3 px nearly opaque: the 1.6 px 40 % line read dark and stepped on the 8-inch screen (6MT owner).
                int a=(g-tg[t]>=2?0xb3:0xe6)*alpha/0xff;
                join(c,LCX,tr[t]/prof.maxRpm,y,rad+1,ok?3.5f:3f,ok?col:(col&0xffffff)|(a<<24),!ok&&g-tg[t]>=2);
                dot(c,LCX,y,rad,col);mono(c,gs[i],LCX,y+fs*0.36f,fs,INK,Paint.Align.CENTER);}
            else if(isUp){join(c,LCX,up/prof.maxRpm,y,rad+1,2.5f,(acc&0xffffff)|0x99000000);   // the gear up, lighter: where it would land
                dot(c,LCX,y,rad,INK);ring(c,LCX,y,rad,2.5f,acc);mono(c,gs[i],LCX,y+fs*0.36f,fs,acc,Paint.Align.CENTER);}
            else{ring(c,LCX,y,rad,on?3:1.2f,on?(gs[i].equals("R")?RED:acc):LINE_);mono(c,gs[i],LCX,y+fs*0.36f,fs,on?WH:GREY,Paint.Align.CENTER);}
            if(on&&!Float.isNaN(rpm))join(c,LCX,rpm/prof.maxRpm,y,rad,2,WH);}   // the current gear points at the rpm level
    }
    /** A short bar across each leg of the rpm Λ at fraction f (the band and a little beyond on both sides), not across the middle:
     *  marks the predicted rpm on the gauge itself, where the gear's join lines land (owner's sketch, 2026-11-10). */
    private void level(Canvas c,float f,int col,boolean dashed){
        f=clamp(f,0,1);float y=legY(f),xl=legX(LCX,true,f),xr=legX(LCX,false,f);
        // the inner end stops exactly at the band's inner edge, where the gear line starts: the round cap (half the width) is
        // taken off so nothing pokes into the middle; a black edge keeps the bar apart from a lit band of the same colour
        float il=xl+3+BAND,ir=xr-3-BAND;
        rline(c,xl-9,y,il-2.5f,y,5,INK);rline(c,ir+2.5f,y,xr+9,y,5,INK);
        rline(c,xl-9,y,il-1.25f,y,2.5f,col);rline(c,ir+1.25f,y,xr+9,y,2.5f,col);
    }
    /** A line with round ends: the gear lines and the rpm bars (owner, 2026-11-10). */
    private void rline(Canvas c,float x1,float y1,float x2,float y2,float w,int col){
        p.setStrokeCap(Paint.Cap.ROUND);line(c,x1,y1,x2,y2,w,col);p.setStrokeCap(Paint.Cap.BUTT);
    }
    /** Mirroring the gear column: the speed ring and the lamps. */
    private void lamps(Canvas c,float kmh,String shown,boolean mt){
        float dy=(COL_Y1-COL_Y0)/7,ry=COL_Y0+1.5f*dy;
        if(!Float.isNaN(kmh))join(c,RCX,kmh/SPEED_MAX,ry,38,2,WH);   // the speed ring points at the speed level
        dot(c,RCX,ry,38,INK);ring(c,RCX,ry,38,3,WH);bold(c,fmt("%.0f",kmh),RCX,ry+11,30,WH,Paint.Align.CENTER);
        float y=COL_Y0+2.3f*dy;
        lamps(c,shown,mt,new float[]{RCX,RCX,RCX,RCX},new float[]{y+1.05f*dy,y+2.0f*dy,y+2.95f*dy,y+3.9f*dy},LAMP_W);
    }
    /** The four lamps at xs, ys (pill centres) in this order: CLU / MAN, BRK, THR, H/T / CLT. */
    private void lamps(Canvas c,String shown,boolean mt,float[] xs,float[] ys,float w){
        float brake=v(10),pedal=v(9);
        if(mt){Telemetry.Sample k0=s[Telemetry.CLUTCH];boolean clutch=k0.valid&&k0.value>0;
            boolean heel=clutch&&brake>ShiftCoach.HEEL_BRAKE_BAR&&pedal>ShiftCoach.HEEL_PEDAL;
            pill(c,xs[0],ys[0],w,"CLU",clutch?1:0,null,BLUE);pill(c,xs[3],ys[3],w,"H/T",heel?1:0,null,OR);}
        else{int lv=Math.max(Telemetry.clutchLevel(v(Telemetry.CLUTCH_ODD)),Telemetry.clutchLevel(v(Telemetry.CLUTCH_EVEN)));
            pill(c,xs[0],ys[0],w,"MAN",shown.startsWith("M")?1:0,null,acc);pill(c,xs[3],ys[3],w,"CLT",lv>0?1:0,null,lv==2?RED:AMBER);}
        boolean braking=Telemetry.braking(v(Telemetry.BRAKE_SWITCH),brake);   // the pills fill with the pressure (of BRAKE_FULL bar) / the pedal %
        pill(c,xs[1],ys[1],w,"BRK",!braking?0:Float.isNaN(brake)?1:Math.max(.1f,brake/BRAKE_FULL),!braking||Float.isNaN(brake)?null:fmt("%.0f",brake)+" bar",RED);
        pill(c,xs[2],ys[2],w,"THR",Float.isNaN(pedal)||pedal<1?0:pedal/100,Float.isNaN(pedal)||pedal<1?null:fmt("%.0f",pedal)+"%",GREEN);
    }
    /** A lamp as a pill with its name in English (the whole screen is English; three letters: CLU BRK THR H/T, DCT MAN BRK THR CLT), every pill the
     *  same width whatever its word: filled in its colour while on. */
    private static final float LAMP_W=72;
    static final float BRAKE_FULL=100;   // the most the brake pressure reads (owner, 2026-11-18); 1-2 bar at rest
    /** A pill at cx, y filled from the left to f (0..1); the text (or the name) dark over the fill, grey beside it. */
    private void pill(Canvas c,float cx,float y,float w,String name,float f,String text,int col){
        String t=text==null?name:text;float h=28,l=cx-w/2,size=16;f=clamp(f,0,1);while(size>10&&width(t,size,faceBold())>w-12)size--;
        if(f>=1){round(c,l,y-h/2,l+w,y+h/2,h/2,col);bold(c,t,cx,y+size*0.36f,size,INK,Paint.Align.CENTER);return;}
        outline(c,l,y-h/2,l+w,y+h/2,h/2,1.2f,lineC);
        bold(c,t,cx,y+size*0.36f,size,GREY,Paint.Align.CENTER);
        if(f>0){c.save();c.clipRect(l,y-h/2,l+w*f,y+h/2);round(c,l,y-h/2,l+w,y+h/2,h/2,col);bold(c,t,cx,y+size*0.36f,size,INK,Paint.Align.CENTER);c.restore();
            // part filled: the fill's edge cut through the digits (dark on one side, grey on the other); white with a dark rim reads over both
            float ty=y+size*0.36f;for(int k=0;k<4;k++)bold(c,t,cx+(k==0?-1:k==1?1:0),ty+(k==2?-1:k==3?1:0),size,INK,Paint.Align.CENTER);
            bold(c,t,cx,ty,size,WH,Paint.Align.CENTER);}
    }
    /** Centre column: G grid, four small arcs, the last shift's numbers (DCT: SYNC for the clutch time, clutch temperatures above). */
    private void centre(Canvas c,boolean mt){
        float cx=400,top=64,bot=124,wt=130,wb=96;
        if(pass!=2){for(int i=0;i<=6;i++){float f=i/6f;line(c,cx-wt/2+wt*f,top,cx-wb/2+wb*f,bot,1,i==3?acc:LINE_);}
            for(int j=0;j<=4;j++){float f=j/4f,y=top+(bot-top)*f,w=wt+(wb-wt)*f,bow=5*(1-Math.abs(f-.5f)*2);
                line(c,cx-w/2,y,cx,y+bow,1,j==2?acc:LINE_);line(c,cx,y+bow,cx+w/2,y,1,j==2?acc:LINE_);}}
        if(pass==1){float y2=mt?290:254;
            mini(c,364,196,"COOLANT",Float.NaN,0,1,"");mini(c,436,196,"BOOST",Float.NaN,0,1,"");mini(c,364,y2,"INTAKE",Float.NaN,0,1,"");mini(c,436,y2,"BATT",Float.NaN,0,1,"");
            if(!mt){mono(c,"CLUTCH",cx,284,10,GREY,Paint.Align.CENTER);mono(c,"ODD °C",364,311+14,10,GREY,Paint.Align.CENTER);mono(c,"EVEN °C",436,311+14,10,GREY,Paint.Align.CENTER);}
            return;}
        float lat=v(11),lon=v(12);
        if(!Float.isNaN(lat)&&!Float.isNaN(lon)){float k=Telemetry.pinG(lat,lon,1.2f)/1.2f,fy=clamp(.5f+lon*k*.5f,0,1),w=wt+(wb-wt)*fy;
            dot(c,cx+lat*k*w/2,top+(bot-top)*fy,6,GREEN);}
        mono(c,Fmt.f("%.2f G",Float.isNaN(lat)||Float.isNaN(lon)?0:Math.hypot(lat,lon)),cx+wt/2,bot+18,12,WH,Paint.Align.RIGHT);
        float m=v(Telemetry.DRIVE_MODE);int mode=Float.isNaN(m)?-1:(int)m;   // the drive mode, in its own colour (SPORT red, ECO green)
        mono(c,mode<0?"MODE —":Telemetry.driveModeLabel(mode),cx-wt/2,bot+18,12,mode==1?RED:mode==3?GREEN:GREY,Paint.Align.LEFT);
        mini(c,364,196,"COOLANT",v(2),40,120,"%.0f");mini(c,436,196,"BOOST",v(Telemetry.BOOST),BoostCluster.LO,boostTop(),"%+.1f");
        float y2=mt?290:254;   // DCT: the second row up, for the clutch temperatures under it
        mini(c,364,y2,"INTAKE",v(Telemetry.INTAKE),0,80,"%.0f");mini(c,436,y2,"BATT",v(Telemetry.BAT_VOLTAGE),10,15,"%.1f");
        if(!mt){if(pass==0)mono(c,"CLUTCH",cx,284,10,GREY,Paint.Align.CENTER);
            clutchTemp(c,364,"ODD",v(Telemetry.CLUTCH_ODD));clutchTemp(c,436,"EVEN",v(Telemetry.CLUTCH_EVEN));}
        lastShift(c,cx,344,54,1,mt);
    }
    /** The last shift's numbers, the title at y, the columns cx ± half, k their scale (look 0: 1). */
    private void lastShift(Canvas c,float cx,float y,float half,float k,boolean mt){
        ShiftCoach co=st==null?null:st.coach;ShiftCoach.Shift sh=co==null?null:co.last;
        mono(c,"LAST SHIFT",cx,y,11*k,GREY,Paint.Align.CENTER);
        if(sh!=null){bold(c,sh.from+" > "+sh.to,cx,y+32*k,26*k,WH,Paint.Align.CENTER);
            if(sh.heelToe)mono(c,"H/T",cx,y+50*k,12*k,OR,Paint.Align.CENTER);
            stat(c,y+70*k,"REV",Float.isNaN(sh.revErr)?"—":Fmt.f("%+,d rpm",RpmText.step(sh.revErr)),cx,half,k);
            stat(c,y+88*k,mt?"CLUTCH":"SYNC",Float.isNaN(sh.timeS)?"—":Fmt.f("%.2f s",sh.timeS),cx,half,k);
            stat(c,y+106*k,"JOLT",Float.isNaN(sh.jolt)?"—":Fmt.f("%.2f G",sh.jolt),cx,half,k);}
    }
    private void stat(Canvas c,float y,String key,String val,float cx,float half,float k){mono(c,key,cx-half,y,11*k,GREY,Paint.Align.LEFT);mono(c,val,cx+half,y,12*k,WH,Paint.Align.RIGHT);}
    private void clutchTemp(Canvas c,float x,String name,float t){clutchTemp(c,x,311,name,t,1);}
    private void clutchTemp(Canvas c,float x,float y,String name,float t,float k){
        int lv=Telemetry.clutchLevel(t);
        bold(c,fmt("%.0f",t),x,y,24*k,lv==2?RED:lv==1?AMBER:WH,Paint.Align.CENTER);if(pass==0)mono(c,name+" °C",x,y+14*k,10*k,GREY,Paint.Align.CENTER);
    }

    // ---- 모습 1 원형 · 2 막대 (owner 12-13) ----
    private float rpm,kmh,kmhRaw,up;private int g,n,matched,alpha;private boolean mt,still;private String shown,cur;
    /** This frame's gear state for looks 1 and 2: the same as look 0's gears() reads. */
    private void prep(){
        rpm=v(0);kmh=v(7);kmhRaw=s[7].valid?s[7].value:Float.NaN;float gear=v(8);   // the car's speed: ratios are learned against it
        mt=prof.trans==VehicleProfile.Trans.MT;matched=RevMatch.matched(s,prof,learned());
        shown=Telemetry.gearText(gear,v(Telemetry.GEAR_SELECTOR),prof);cur=lit(shown);
        still=cur.equals("N")||cur.equals("R")||cur.equals("P");
        n=RevMatch.targets(s,prof,learned(),tg,tr);alpha=downAlways||RevMatch.active(s)?0xff:0x80;
        g=Float.isNaN(gear)?0:(int)gear;
        up=g>=1&&g<prof.topGear&&!Float.isNaN(kmhRaw)&&kmhRaw>=10?RevMatch.rpmIn(prof,learned(),kmhRaw,g+1):Float.NaN;
    }
    /** The rpm fill's colour: green on a match, blinking blue at the shift target, else the accent. */
    private int rpmCol(){return matched>0?GREEN:!Float.isNaN(rpm)&&rpm>=shiftTarget?(blink(now,120)?BLUE:dimC):acc;}
    private boolean over(){return matched>0||!Float.isNaN(rpm)&&rpm>=shiftTarget;}
    /** Target j's ink: its gear's colour (green on a match), dimmed until the clutch / brake unless downAlways; lighter two or more down. */
    private int targetCol(int j,boolean line){boolean ok=tg[j]==matched;int a=line&&!ok?(g-tg[j]>=2?0xb3:0xe6)*alpha/0xff:alpha;return ((ok?GREEN:GEAR_INK[tg[j]])&0xffffff)|(a<<24);}
    /** One gear chip: a target filled in its ink, the gear up ringed in the accent, the current gear ringed white (R red). */
    private void chip(Canvas c,float x,float y,float rad,String lbl){
        boolean on=lbl.equals(cur);float fs=rad*1.2f;
        int t=-1;for(int j=0;j<n;j++)if(String.valueOf(tg[j]).equals(lbl))t=j;
        if(t>=0){boolean ok=tg[t]==matched;dot(c,x,y,rad,targetCol(t,false));if(ok)ring(c,x,y,rad+4,2.5f,GREEN);bold(c,lbl,x,y+fs*0.36f,fs,INK,Paint.Align.CENTER);return;}
        if(!Float.isNaN(up)&&lbl.equals(String.valueOf(g+1))&&!lbl.equals(cur)){dot(c,x,y,rad,INK);ring(c,x,y,rad,2.5f,acc);bold(c,lbl,x,y+fs*0.36f,fs,acc,Paint.Align.CENTER);return;}
        if(on)dot(c,x,y,rad,0xff101416);
        ring(c,x,y,rad,on?3:1.2f,on?(lbl.equals("R")?RED:WH):lineC);bold(c,lbl,x,y+fs*0.36f,fs,on?WH:GREY,Paint.Align.CENTER);
    }
    /** The gear labels, top gear first, the one N / R / P place last. */
    private String[] gearLabels(){return labels(prof,still?cur:"N");}
    /** The column's places: the gears and nrp last; an IVT has no gears, only its lever's places. */
    static String[] labels(VehicleProfile p,String nrp){
        if(p.topGear==0)return new String[]{"M","D","N","R","P"};
        int top=p.topGear;String[] gs=new String[top+1];for(int k=0;k<top;k++)gs[k]=String.valueOf(top-k);gs[top]=nrp;return gs;}
    /** The place lit for the gear text: the DCT manual gate's M4 lights 4, a bare M itself. */
    static String lit(String shown){return shown.length()>1&&shown.charAt(0)=='M'?shown.substring(1):shown;}
    private String bigGear(){return cur.isEmpty()?"—":cur;}

    // 원형: the dial in the middle
    private static final float DCX=400,DCY=290,DR=150;private static final int DSEG=54;
    private float dAng(float f){return 225+270*clamp(f,0,1);}   // ClusterKit.px / py degrees: 0 up, clockwise
    private void faceRound(Canvas c){
        fill(c,0,52,800,480,0xff000000);
        for(int i=0;i<DSEG;i++){float a=dAng((i+.5f)/DSEG);boolean red=(i+.5f)/DSEG*prof.maxRpm>=prof.redline;
            line(c,px(DCX,DR-16,a),py(DCY,DR-16,a),px(DCX,DR-2,a),py(DCY,DR-2,a),7,red?0xff3a1418:dimC);}
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(col(lineC));arcR.set(DCX-DR-4,DCY-DR-4,DCX+DR+4,DCY+DR+4);c.drawArc(arcR,135,270,false,p);
        p.setStrokeWidth(4);p.setColor(col(RED));float rf=prof.redline/prof.maxRpm;c.drawArc(arcR,dAng(rf)-90,270*(1-rf),false,p);p.setStyle(Paint.Style.FILL);
        for(int k=1;k*1000<=prof.maxRpm;k++){float a=dAng(k*1000/prof.maxRpm);mono(c,String.valueOf(k),px(DCX,DR-34,a),py(DCY,DR-34,a)+7,20,k*1000>=prof.redline?RED:WH,Paint.Align.CENTER);}
        mono(c,"rpm",DCX,DCY+98,12,GREY,Paint.Align.CENTER);mono(c,"km/h",690,192,12,GREY,Paint.Align.CENTER);
        line(c,600,222,780,222,1,lineC);
    }
    private void drawRound(Canvas c){
        float f=Float.isNaN(rpm)?0:clamp(rpm/prof.maxRpm,0,1),red=prof.redline/prof.maxRpm;int rc=rpmCol();boolean ov=over();
        for(int i=0;i<DSEG&&i/(float)DSEG<f;i++){float a=dAng((i+.5f)/DSEG);
            line(c,px(DCX,DR-16,a),py(DCY,DR-16,a),px(DCX,DR-2,a),py(DCY,DR-2,a),7,!ov&&i/(float)DSEG>=red?RED:rc);}
        {float cf=ColdRpm.at(prof.maxRpm);if(!Float.isNaN(cf)){float a=dAng(cf);rline(c,px(DCX,DR-20,a),py(DCY,DR-20,a),px(DCX,DR+6,a),py(DCY,DR+6,a),3,ColdRpm.AMBER);}}
        // the targets: a mark across the ring at the rpm the gear would take, its bubble outside
        if(!Float.isNaN(up)){float a=dAng(up/prof.maxRpm);int ua=(acc&0xffffff)|0x99000000;
            rline(c,px(DCX,DR-20,a),py(DCY,DR-20,a),px(DCX,DR+16,a),py(DCY,DR+16,a),3,ua);
            float bx=px(DCX,DR+32,a),by=py(DCY,DR+32,a);dot(c,bx,by,14,INK);ring(c,bx,by,14,2.5f,acc);bold(c,String.valueOf(g+1),bx,by+6,17,acc,Paint.Align.CENTER);}
        for(int j=n-1;j>=0;j--){float a=dAng(tr[j]/prof.maxRpm);boolean ok=tg[j]==matched;int col=targetCol(j,true);
            rline(c,px(DCX,DR-22,a),py(DCY,DR-22,a),px(DCX,DR+18,a),py(DCY,DR+18,a),9,INK);
            rline(c,px(DCX,DR-20,a),py(DCY,DR-20,a),px(DCX,DR+16,a),py(DCY,DR+16,a),ok?6:5,col);
            float bx=px(DCX,DR+32,a),by=py(DCY,DR+32,a);dot(c,bx,by,15,targetCol(j,false));if(ok)ring(c,bx,by,19,2.5f,GREEN);
            bold(c,String.valueOf(tg[j]),bx,by+7,19,INK,Paint.Align.CENTER);}
        if(!Float.isNaN(rpm)){float a=dAng(f);rline(c,px(DCX,DR-50,a),py(DCY,DR-50,a),px(DCX,DR+4,a),py(DCY,DR+4,a),3,WH);}
        String bg=bigGear();firm=true;bold(c,bg,DCX,DCY+38,bg.length()>1?80:110,cur.equals("R")?RED:matched>0?GREEN:WH,Paint.Align.CENTER);firm=false;   // B: the gear and the blip's green stay bold
        if(shown.length()>1&&shown.startsWith("M"))mono(c,"M",DCX+52,DCY-46,18,acc,Paint.Align.CENTER);
        bold(c,fmt("%,.0f",RpmText.step(rpm)),DCX,DCY+82,24,matched>0?GREEN:WH,Paint.Align.CENTER);
        // left: the gear column and the lamps
        String[] gs=gearLabels();float y0=104,y1=446,dy=(y1-y0)/(gs.length-1),rad=Math.min(18,dy/2-3);
        for(int i=0;i<gs.length;i++)chip(c,40,y0+i*dy,rad,gs[i]);
        lamps(c,shown,mt,new float[]{142,142,142,142},new float[]{214,262,310,358},100);
        // right: the speed, the last shift (DCT: the clutches under it)
        bold(c,fmt("%.0f",kmh),690,170,60,WH,Paint.Align.CENTER);
        lastShift(c,690,250,88,1.25f,mt);
        if(!mt){clutchTemp(c,648,436,"ODD",v(Telemetry.CLUTCH_ODD),1);clutchTemp(c,732,436,"EVEN",v(Telemetry.CLUTCH_EVEN),1);}
    }

    // 막대: the bar across the top
    private static final float BL=40,BR=760,BT=120,BB=156;private static final int BSEG=60;private static final float BGAP=3,BW=(BR-BL-BGAP*(BSEG-1))/BSEG;
    private float bx(float f){return BL+(BR-BL)*clamp(f,0,1);}
    private void faceBar(Canvas c){
        fill(c,0,52,800,480,0xff000000);
        for(int i=0;i<BSEG;i++){float l=BL+i*(BW+BGAP);fill(c,l,BT,l+BW,BB,(i+.5f)/BSEG*prof.maxRpm>=prof.redline?0xff3a1418:dimC);}
        fill(c,bx(prof.redline/prof.maxRpm),BB+3,BR,BB+6,RED);
        for(int k=0;k*1000<=prof.maxRpm;k++){float x=bx(k*1000/prof.maxRpm);mono(c,String.valueOf(k),Math.min(BR-6,Math.max(BL+6,x)),BT-10,17,k*1000>=prof.redline?RED:WH,Paint.Align.CENTER);}
        mono(c,"rpm",140,372,12,GREY,Paint.Align.CENTER);mono(c,"km/h",640,312,12,GREY,Paint.Align.CENTER);
        line(c,470,236,470,466,1,lineC);
    }
    private void drawBar(Canvas c){
        float f=Float.isNaN(rpm)?0:clamp(rpm/prof.maxRpm,0,1),red=prof.redline/prof.maxRpm;int rc=rpmCol();boolean ov=over();
        for(int i=0;i<BSEG&&i/(float)BSEG<f;i++){float l=BL+i*(BW+BGAP);fill(c,l,BT,l+BW,BB,!ov&&i/(float)BSEG>=red?RED:rc);}
        ColdRpm.hbar(c,BL,BT,BR,BB,prof.maxRpm,4);
        if(!Float.isNaN(up)){float x=bx(up/prof.maxRpm);rline(c,x,BT-4,x,188,3,(acc&0xffffff)|0x99000000);dot(c,x,206,16,INK);ring(c,x,206,16,2.5f,acc);bold(c,String.valueOf(g+1),x,213,19,acc,Paint.Align.CENTER);}
        for(int j=n-1;j>=0;j--){float x=bx(tr[j]/prof.maxRpm);boolean ok=tg[j]==matched;
            rline(c,x,BT-6,x,190,9,INK);rline(c,x,BT-4,x,188,ok?6:5,targetCol(j,true));
            dot(c,x,206,17,targetCol(j,false));if(ok)ring(c,x,206,21,2.5f,GREEN);bold(c,String.valueOf(tg[j]),x,213,20,INK,Paint.Align.CENTER);}
        if(!Float.isNaN(rpm)){float x=bx(f);fill(c,x-2.5f,BT-8,x+2.5f,BB+8,WH);}
        // the gears in a row, N / R / P first
        String[] gs=gearLabels();float dx=Math.min(52,380f/(gs.length-1));
        for(int i=0;i<gs.length;i++){int k=i==0?gs.length-1:gs.length-1-i;chip(c,60+i*dx,272,19,gs[k]);}
        firm=true;bold(c,fmt("%,.0f",RpmText.step(rpm)),140,352,40,matched>0?GREEN:WH,Paint.Align.CENTER);
        String bg=bigGear();bold(c,bg,340,370,bg.length()>1?60:84,cur.equals("R")?RED:matched>0?GREEN:WH,Paint.Align.CENTER);firm=false;   // B: the gear and the blip's green stay bold
        if(shown.length()>1&&shown.startsWith("M"))mono(c,"M",392,318,16,acc,Paint.Align.CENTER);
        lamps(c,shown,mt,new float[]{70,170,270,370},new float[]{430,430,430,430},88);
        bold(c,fmt("%.0f",kmh),640,290,84,WH,Paint.Align.CENTER);
        lastShift(c,640,342,120,1.2f,mt);
    }
    private void mini(Canvas c,float cx,float cy,String name,float val,float lo,float hi,String f){
        float r=24,a0=-55,a1=55,on=Float.isNaN(val)?-1:clamp((val-lo)/(hi-lo),0,1);
        for(int i=0;i<=14;i++){float a=a0+(a1-a0)*i/14f;boolean lit=i/14f<=on;if(pass==2&&!lit)break;   // the frame: lit ticks only (the still has them all unlit)
            line(c,px(cx,r,a),py(cy,r,a),px(cx,r+6,a),py(cy,r+6,a),2,lit?acc:DIM);}
        if(pass!=2)mono(c,name,cx,cy-r-10,10,GREY,Paint.Align.CENTER);if(pass!=1)mono(c,fmt(f,val),cx,cy+8,14,WH,Paint.Align.CENTER);
    }
}
