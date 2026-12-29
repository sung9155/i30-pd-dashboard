package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

/**
 * 타코 screen: one big 270° tachometer for the manual driver. Speed below, the gear in the hub, the shift lights as twelve
 * dots round the dial (green, yellow, red over the last 1,000 rpm before the shift target, blue at it), and the downshift
 * targets on the dial: the rpm one to three gears down would turn at this speed (DCT: one), a tick and a numbered dot in
 * the gear's colour, green when the blip with the clutch in lands within 100 rpm. In N (mid-shift or coasting) the gear
 * last engaged is the base, and re-engaging it shows too. Round the dial four sector cells (boost, coolant, intake, engine
 * load) with their own arc graph; outside, a grid: trapezoids for ambient, fuel, battery, range, and between them the
 * downshift list (left) and the pedals as they sit in the car (right: clutch, brake, accelerator; DCT brake, accelerator).
 *
 * Five looks (owner 12-13, a tap on the right half: the next, the left half: back, as 레트로 9종): 0 기본 (the above),
 * 1 미니멀 링, 2 레이스 바, 3 N 퍼포먼스, 4 글래스. Every look shows the same downshift reading, worked out once a frame
 * (state()): the targets, the blip's distance to the nearest one (a bar, ±100 rpm green), the gear, the clutch, the rpm one
 * gear up, the shift lights and target, the 3 s peak, the pedals, the redline, and the same eight values; a DCT shows its
 * two clutch temperatures where the 6MT has the blip bar.
 *
 * Built for the head unit: each look's dial, ticks, numbers, cells and labels are drawn once into a bitmap (again when the
 * look, rpm range, redline, shift target, accent or language changes); each frame adds only the needle or the lit arc, the
 * marks and the numbers. No glow or blur: 글래스's frosted cards are drawn into that bitmap.
 */
final class TachoCluster extends ClusterKit {
    int shiftTarget=6000;   // set by PitRenderer from 설정 → RPM
    /** The phone's 세로 배치 (PitRenderer.tachoBare): the dial without its four arc cells, which show as cards under it (look 0). */
    static boolean bare;
    /** Then looks 3 and 4 have no ground in the recording, not the page's either: Board lays one under all the pieces (ground). */
    static boolean clear(){return bare&&style>2;}
    /** The looks (Korean source strings, translations/en.json). */
    static final String[] NAMES={"기본","미니멀 링","레이스 바","N 퍼포먼스","글래스"};
    static final int COUNT=NAMES.length;
    /** The look shown; VehicleDash restores and saves it (pit_vehicle_ui "tacho_style"), the phone follows the car's. */
    static int style;
    static int validStyle(int s){return s>=0&&s<COUNT?s:0;}
    private long bannerUntil;
    /** Right half: the next look; left half: the previous one. */
    @Override boolean tap(float x,float y){return lookStep(x<400?-1:1);}
 @Override void taps(Taps t){t.halves(400);}
    @Override boolean lookStep(int dir){if(lookArmed(this,now))style=stepped(validStyle(style),dir,COUNT);bannerUntil=now+1800;return true;}   // driving: a first tap only names the look (M2)

    private static final float W=800,H=428,CX=400,CY=206,R=166,A0=135,SW=270,AR0=R+40,AR1=R+110;
    private static final int BG=0xff06080a,CELL=0xff0c1216,EDGE=0xff1f2a31,TRACK=0xff17212a,FG=0xffe9eef1,MUT=0xff8b979d,
        RED=0xffff3b30,BLUE=0xff4aa8ff,GRN=0xff3ddc84,YEL=0xffffd23f,CYAN=0xff5fe3e0,TICK=0xffc9d3d8,DIM=0xff141c21;
    /** One colour per gear, the 람다 screen's. */
    private static final int[] INK={0,0xffff5fa8,0xff9b5cff,0xffff6a4d,0xffffe04a,0xff2fe0c4,0xff5ab4ff,0xffc0c8ff,0xff9be86a};
    { keep=new int[]{RED,BLUE,GRN,YEL,0xffff5fa8,0xff9b5cff,0xffff6a4d,0xffffe04a,0xff2fe0c4,0xff5ab4ff,0xffc0c8ff,0xff9be86a}; }   // other themes: cells, edges and cyan follow the accent (look 0; the others keep their own palette)
    private static final float[][] TL={{14,14},{170,14},{112,118},{14,118}},MID={{14,126},{112,126},{112,286},{14,286}},BL={{14,294},{112,294},{182,414},{14,414}};   // (182,414) lies on the same circle round the dial as (112,294), radius 301: with 170 the arc missed both corners (a notch at the top, a slanted bottom edge)
    private Bitmap face;private String faceKey="";private PowerCurve.Shade shade,faceShade;private long faceAt;private final RectF arc=new RectF();
    private int lastGear;private float peak;private long peakAt;
    private final int[] tg=new int[4];private final float[] tr=new float[4];private final boolean[] tok=new boolean[4];

    private static Typeface num(){Typeface f=LambdaCluster.FACE_BOLD;return f!=null?f:Typeface.DEFAULT_BOLD;}
    /** Roboto Light (Android 4.1 and up) for the thin looks; the regular face where there is none. */
    private static Typeface light;
    static Typeface light(){if(light==null)try{light=Typeface.create("sans-serif-light",Typeface.NORMAL);}catch(RuntimeException e){light=Typeface.DEFAULT;}return light;}
    private float ang(float rpm){return A0+SW*clamp(rpm/prof.maxRpm,0,1);}
    private static float px(float deg,float r){return CX+(float)Math.cos(Math.toRadians(deg))*r;}
    private static float py(float deg,float r){return CY+(float)Math.sin(Math.toRadians(deg))*r;}
    /** A sector label turned to run along the dial (tangent: 90° off the radius), flipped to stay upright. */
    private static float tilt(float deg){float r=(deg+90)%360;if(r>180)r-=360;if(r<-180)r+=360;if(r>90)r-=180;else if(r<-90)r+=180;return r;}
    private int accent(){int m=Theme.modeAccent();return m!=0?0xff000000|m:Theme.current().accent;}
    private GearRatios learned(){return st==null?null:st.ratios;}

    // ---- this frame's reading, the same for every look ----
    private float rpm,kmh,up,fillTo,brake,acl;private int g,n,ns,np;private boolean mt,neutral,clutch,match,flash,on,moving;private String gs;
    private final float[] lv=new float[3];
    private void state(){
        rpm=v(0);kmh=v(7);float raw=s[8].valid?s[8].value:Float.NaN;
        mt=prof.trans==VehicleProfile.Trans.MT;moving=!Float.isNaN(kmh)&&kmh>=10;
        g=Float.isNaN(raw)?-1:(int)raw;
        if(g>=1&&g<=prof.topGear&&!Float.isNaN(kmh)&&kmh>3)lastGear=g;
        neutral=mt&&g==0&&moving&&lastGear>=1;
        int base=neutral?lastGear:g;
        // downshift targets: RevMatch's one list (learned ratios first, the car's own speed: what they were learned against,
        // not the GPS-corrected display speed; owner 12-18 all_dup 1A), so 람다 · 파워트레인 · the sounds show the same rpm
        clutch=mt&&s[Telemetry.CLUTCH].valid&&s[Telemetry.CLUTCH].value>0;
        float own=s[7].valid?s[7].value:Float.NaN;
        n=moving?RevMatch.targetsFrom(prof,learned(),own,base,neutral,prof.redline,tg,tr):0;
        for(int i=0;i<n;i++)tok[i]=RevMatch.applies(prof)&&clutch&&!Float.isNaN(rpm)&&Math.abs(rpm-tr[i])<=RevMatch.MATCH_RPM;
        match=false;for(int i=0;i<n;i++)match|=tok[i];
        fillTo=Float.isNaN(rpm)?0:clamp((rpm-(shiftTarget-1000))/1000f,0,1);
        flash=!Float.isNaN(rpm)&&rpm>=shiftTarget&&g>=1&&g<prof.topGear;on=blink(now,180);
        up=Float.NaN;
        if(!neutral&&moving&&g>=1&&g<prof.topGear){float u=RevMatch.rpmIn(prof,learned(),own,g+1);if(!Float.isNaN(u)&&u>=900)up=u;}
        ns=n;if(!mt&&!Float.isNaN(up)&&n<4){tg[n]=g+1;tr[n]=up;tok[n]=false;ns=n+1;}   // a DCT's list: the gear down, then the gear up (looks 1-4)
        if(!Float.isNaN(rpm)&&(rpm>peak||now-peakAt>3000)){peak=rpm;peakAt=now;}
        gs=neutral||g==0&&mt?"N":gear();if(manualGate(gs))gs=gs.substring(1);
        float br=v(10),sw=v(Telemetry.BRAKE_SWITCH);acl=v(9);
        brake=!Float.isNaN(br)?clamp(br/80f,0,1):!Float.isNaN(sw)&&sw>0?1:0;
        float a=Float.isNaN(acl)?0:acl/100;
        if(mt){lv[0]=clutch?1:0;lv[1]=brake;lv[2]=a;np=3;}else{lv[0]=brake;lv[1]=a;np=2;}
    }
    /** The blip's distance to the nearest target (rpm − target), NaN with none. */
    private float blipGap(){return n>0&&!Float.isNaN(rpm)?rpm-tr[0]:Float.NaN;}
    private String rpmText(){return Float.isNaN(rpm)?"—":Fmt.f("%,d",RpmText.step(rpm));}
    private static String target(float t){return Fmt.f("%,d",Math.round(t/50)*50);}
    /** The gear's colour: green on a match, blue flashing at the shift target. */
    /** A slot of the target list (looks 1-4): a target in its gear's colour (green on a match), a DCT's gear up in cyan. */
    private int slotInk(int i){return i>=n?upInk:tok[i]?GRN:INK[tg[i]];}
    private String slotText(int i){return (i>=n?"↑ ":"")+target(tr[i]);}
    private static final int UPC=0xff64d2ff;
    /** The accents too close to a gear down's ink, the match's green or the redline for the gear up to wear (owner 12-24): 레드 and
     *  SPORT by 3's orange, 에메랄드 and ECO by the match, 퍼플 by 2, EV by 5, LB by 4. There it stays light blue (NormalThemeTest measures it). */
    static final int[] UP_HELD={0xffff3b30,0xffff5a36,0xff12c48a,0xff6fe39a,0xffb072ff,0xff00e0c6,0xffffc21a};
    private boolean upHeld;private int upInk;
    /** The gear up's mark, once a frame: the accent, lighter where its number would not read on N 퍼포먼스's card (와인). */
    private void upLook(){
        upHeld=false;for(int k:UP_HELD)upHeld|=k==thAcc;
        upInk=upHeld?UPC:Theme.readable(thAcc,th(N_CARD,th(N_G0,N_G0)),4.5);
    }
    /** Its ring on the lit arc, the accent too: dark inside, as 글래스's. */
    private void upRing(Canvas c,float x,float y,float rad,float w,int held){if(!upHeld)dot(c,x,y,rad,0xff000000);ring(c,x,y,rad,w,upHeld?held:upInk);}
    // looks 1-4 in the colour theme: ClusterKit.th (themeLook once a frame)
    /** Target slots each look keeps: three on a 6MT, the gear down and the gear up on a DCT. */
    private int slots(){return mt?3:2;}
    private int gearInk(int base){return match?GRN:flash&&on?BLUE:base;}
    /** The lit part's colour as a shift light (the looks without a ring of dots): green, yellow, red over the last 1,000 rpm, blue flashing at the target. */
    private int shiftInk(int base){if(flash)return on?BLUE:base;if(fillTo<=0)return base;int lit=(int)Math.ceil(fillTo*12);return lit<=5?GRN:lit<=9?YEL:RED;}

    /** The eight values every look shows: label, unit, reading. */
    private static final String[] INFO_L={"부스트","냉각수","흡기","부하","외기온","연료","배터리","주행 가능"},INFO_U={"bar","°C","°C","%","°C","%","V","km"};
    private String info(int j){
        switch(j){case 0:return fmt("%+.2f",v(Telemetry.BOOST));case 1:return fmt("%.0f",v(2));case 2:return fmt("%.0f",v(Telemetry.INTAKE));case 3:return fmt("%.0f",v(Telemetry.ENGINE_LOAD));
            case 4:return fmt("%.0f",v(Telemetry.AMBIENT));case 5:return fmt("%.0f",v(Telemetry.FUEL_LEVEL));case 6:return fmt("%.1f",v(Telemetry.BAT_VOLTAGE));default:return fmt("%.0f",v(Telemetry.RANGE));}
    }
    private int clutchInk(float tc,int base){return Float.isNaN(tc)?MUT:tc>=Telemetry.CLUTCH_HOT?RED:tc>=Telemetry.CLUTCH_WARM?YEL:base;}

    @Override protected void draw(Canvas c){
        style=validStyle(style);tintKey=style==0?CYAN:0;follow=style!=0;   // 기본 is in the accent already
        c.save();c.translate(0,52);
        int acc=accent();
        themeLook();if(style!=0)upLook();
        shade=style==0?PowerBand.active(prof.redline):null;   // RPM 바에 토크 농담 (look 0)
        state();
        String key=style+"/"+prof.maxRpm+"/"+prof.redline+"/"+shiftTarget+"/"+acc+"/"+Theme.current().id+"/"+com.veloster.i18n.UiText.language()+"/"+mt+"/"+bare+"/"+noted+"/"+Look.key();
        // The face follows the shade too, but a shade that keeps changing (the curve learning on a pull) redraws it at most
        // every 500 ms; the old 1.4 MB picture is freed before the new one is made.
        spread=style==0&&(ex!=0||ey!=0);
        if(spread){fill(c,0,0,W+ex,H+ey,BG);c.save();c.translate(ex/2,0);face0(c,acc);c.restore();}   // a phone's shape: drawn, sharp at its px
        else{if(stale(face,W,H)||!key.equals(faceKey)||shade!=faceShade&&(now-faceAt>=500||now<faceAt)){boolean first=face==null;face=recycle(face);face=buildFace(acc,first?key+(shade==null?0:shade.key()):null);faceKey=key;faceShade=shade;faceAt=now;}
        put(c,face,0,0,W,H);}
        switch(style){case 1:drawRing(c);break;case 2:drawBar(c);break;case 3:drawN(c);break;case 4:drawGlass(c);break;default:draw0(c,acc);}
        if(noted){ovDot=style;ovDots=COUNT;if(now<bannerUntil)ovBand="‹  "+t(NAMES[style])+"  "+(style+1)+"/"+COUNT+"  ›";}   // 폰 세로: over the board
        else if(now<bannerUntil){
            String name="‹  "+t(NAMES[style])+"  "+(style+1)+"/"+COUNT+"  ›";float w=width(name,18,Typeface.DEFAULT_BOLD)+40;
            round(c,400-w/2,8,400+w/2,44,8,0xee101315);outline(c,400-w/2,8,400+w/2,44,8,1.5f,0xff4b5a62);
            bold(c,name,400,33,18,0xffe1edf2,Paint.Align.CENTER);
        }
        c.restore();
    }
    /** Which look, and that a tap steps them: dots at the bottom middle, drawn into each face. */
    private void pages(Canvas c){for(int i=0;i<COUNT;i++)dot(c,400+(i-2)*12,423,2.4f,i==style?0xff8a949a:0xff23282b);}

    // ==== look 0: 기본 ====
    /** On a phone's shape (ClusterKit.ex, ey; Shapes) the dial keeps the middle and the values round it are whole cells, larger: three rows at
     *  each side lying down, under it upright. 0-7 INFO_L's, 8 the clutches (6MT: the downshift list), 9 the pedals. */
    private boolean spread;
    private void cells(Canvas c,int acc){
        if(ey>0){boolean tall=ey>330;int n=tall?2:4,rows=tall?5:3;float l=196,q=(408+ex)/2,w=2*q/n,h=ey/rows,y=H;
            box(c,8,l,y,q,h,acc);box(c,9,l+q,y,q,h,acc);
            int[] o=tall?new int[]{0,1,2,3,4,5,6,7}:new int[]{0,2,1,3,4,5,6,7};
            for(int i=0;i<8;i++)box(c,o[i],l+w*(i%n),y+h*(1+i/n),w,h,acc);return;}
        float w=(W+ex)/2-208,h=(H-8)/3,x=W+ex-w-4;
        box(c,8,4,4,w,h,acc);box(c,0,4,4+h,w/2,h,acc);box(c,2,4+w/2,4+h,w/2,h,acc);box(c,4,4,4+2*h,w/2,h,acc);box(c,6,4+w/2,4+2*h,w/2,h,acc);
        box(c,9,x,4,w,h,acc);box(c,1,x,4+h,w/2,h,acc);box(c,3,x+w/2,4+h,w/2,h,acc);box(c,5,x,4+2*h,w/2,h,acc);box(c,7,x+w/2,4+2*h,w/2,h,acc);
    }
    /** Value j in a cell w x h at x, y. */
    private void box(Canvas c,int j,float x,float y,float w,float h,int acc){
        float l=x+4,r=x+w-4,t=y+4,b=y+h-4,s=Math.min((h-8)*.42f,j<8?(w-30)*.27f:44),n=clamp(s*.42f,13,18);
        round(c,l,t,r,b,8,CELL);outline(c,l,t,r,b,8,1,EDGE);
        bold(c,t(j<8?INFO_L[j]:j==9?"페달":mt?"다운":"클러치"),l+11,t+n+7,n,acc,Paint.Align.LEFT);
        float m=(t+n+10+b)/2+s*.36f;
        if(j<8){String v=info(j);float f=j==0?(v(Telemetry.BOOST)+.6f)/2.1f:j==1?(v(2)-40)/80:j==2?(v(Telemetry.INTAKE)+20)/80:j==3?v(Telemetry.ENGINE_LOAD)/100:j==5?v(Telemetry.FUEL_LEVEL)/100:Float.NaN;
            if(!Float.isNaN(f)&&m-3<=b-14){m-=3;   // a low cell (an upright 16:10 tablet) has no room for the bar: the value alone
                fill(c,l+11,b-12,r-11,b-7,TRACK);fill(c,l+11,b-12,l+11+(r-l-22)*clamp(f,0,1),b-7,acc);}
            text(c,v,l+11,m,s,FG,Paint.Align.LEFT,num());text(c,INFO_U[j],l+15+width(v,s,num()),m,Math.max(11,s*.36f),MUT,Paint.Align.LEFT,Typeface.DEFAULT);return;}
        if(j==9){int[] lc=mt?LC0_MT:LC0_DCT;lc[mt?2:1]=acc;String[] a=mt?new String[]{"C","B","A"}:new String[]{"B","A"};float x0=l+11,y9=t+n+12,g=(b-t-n-16)/np;
            if(g<15){x0+=width(t("페달"),n,Typeface.DEFAULT_BOLD)+14;y9=t+5;g=(b-t-10)/np;}   // a low cell: beside the title, not under it
            for(int i=0;i<np;i++){float y0=y9+g*i,q=Math.min(24,g*.62f),y1=y0+(g-q)/2,z=Math.min(17,g*.95f);text(c,a[i],x0,y1+q/2+z*.35f,z,MUT,Paint.Align.LEFT,num());fill(c,x0+23,y1,r-11,y1+q,TRACK);fill(c,x0+23,y1,x0+23+(r-11-x0-23)*clamp(lv[i],0,1),y1+q,lc[i]);}return;}
        if(mt){if(this.n==0)text(c,"—",l+11,m,s,MUT,Paint.Align.LEFT,num());float u=(r-l-16)/3;
            for(int i=0;i<this.n;i++){int k=tok[i]?GRN:INK[tg[i]];dot(c,l+22+u*i,m-s*.3f,11,k);bold(c,String.valueOf(tg[i]),l+22+u*i,m-s*.3f+6,16,BG,Paint.Align.CENTER);text(c,target(tr[i]),l+38+u*i,m-s*.3f+8,Math.min(22,(u-28)*.42f),tok[i]?GRN:FG,Paint.Align.LEFT,num());}return;}
        for(int i=0;i<2;i++){float tc=v(i==0?Telemetry.CLUTCH_ODD:Telemetry.CLUTCH_EVEN),q=l+11+(r-l)/2*i;String v=fmt("%.0f",tc);
            text(c,v,q,m,s,clutchInk(tc,FG),Paint.Align.LEFT,num());text(c,"°C",q+width(v,s,num())+4,m,Math.max(11,s*.36f),MUT,Paint.Align.LEFT,Typeface.DEFAULT);
            float a=i==0?l+17+width(t("클러치"),n,Typeface.DEFAULT_BOLD):q;   // the odd one after the title, the even one over its own number
            fitText(c,t(i==0?"홀수단":"짝수단"),a,t+n+6,n*.75f,(i==0?l+5+(r-l)/2:r-11)-a,MUT,Paint.Align.LEFT,Typeface.DEFAULT);}
    }
    private void draw0(Canvas c,int acc){
        if(spread){c.save();c.translate(ex/2,0);}
        {int ck=ColdRpm.shown;if(ck>0&&ck<prof.redline){   // 냉간 한계: the ring amber from the limit to the redline, a mark at the limit
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(10);p.setColor(0xb3ffb020);r.set(CX-(R-8),CY-(R-8),CX+R-8,CY+R-8);
            c.drawArc(r,ang(ck),ang(prof.redline)-ang(ck),false,p);p.setStyle(Paint.Style.FILL);
            float d=ang(ck);line(c,px(d,R-34),py(d,R-34),px(d,R-3),py(d,R-3),4,ColdRpm.AMBER);
            ColdRpm.label(c,CX,CY+104,14,Paint.Align.CENTER);}}   // the label under the hub (r 82), over the speed
        {String ln=PowerBand.barsNote(prof.redline);if(ln!=null)text(c,ln,CX,CY+212,11,MUT,Paint.Align.CENTER,Typeface.DEFAULT);}
        // shift lights
        for(int i=0;i<12;i++){float d=A0+SW*(i+.5f)/12;boolean lit=fillTo*12>i;
            int col=flash?(on?BLUE:0xff11202c):lit?(i<5?GRN:i<9?YEL:RED):DIM;dot(c,px(d,R+30),py(d,R+30),6.5f,col);}
        // downshift marks, the gear up as a cyan ring
        for(int i=0;i<n;i++){float d=ang(tr[i]);int col=tok[i]?GRN:INK[tg[i]];
            p.setStrokeCap(Paint.Cap.ROUND);line(c,px(d,R-34),py(d,R-34),px(d,R-3),py(d,R-3),tok[i]?7:5,col);p.setStrokeCap(Paint.Cap.BUTT);
            if(tok[i])dot(c,px(d,R+13),py(d,R+13),16,0x553ddc84);
            dot(c,px(d,R+13),py(d,R+13),11,col);bold(c,String.valueOf(tg[i]),px(d,R+13),py(d,R+13)+6,17,BG,Paint.Align.CENTER);}
        if(!Float.isNaN(up)){float d=ang(up);ring(c,px(d,R-18),py(d,R-18),7,2.5f,CYAN);}
        // 3 s peak, needle
        if(peak>0){float d=ang(peak);line(c,px(d,R-30),py(d,R-30),px(d,R-4),py(d,R-4),3,acc);}
        if(!Float.isNaN(rpm)){float d=ang(rpm);int nc=rpm>=prof.redline?RED:ColdRpm.over(rpm)?ColdRpm.AMBER:acc;
            c.save();c.rotate(d,CX,CY);path.reset();path.moveTo(CX+84,CY-5);path.lineTo(CX+R-6,CY-1.6f);path.lineTo(CX+R-6,CY+1.6f);path.lineTo(CX+84,CY+5);path.close();poly(c,nc);c.restore();}
        // hub
        dot(c,CX,CY,82,0xff070b0e);ring(c,CX,CY,82,match?4:2,match?GRN:mix(acc,BG,.55f));
        text(c,"x1000 rpm",CX,CY-64,11,MUT,Paint.Align.CENTER,Typeface.DEFAULT);   // the scale's unit at the hub's top: outside it the needle swept over it
        if(mt)bold(c,"C",CX,CY-47,16,clutch?YEL:0xff26313a,Paint.Align.CENTER);
        firm=true;text(c,gs,CX,CY+22,84,gearInk(FG),Paint.Align.CENTER,num());firm=false;   // B: the gear (and its blip green) stays bold
        text(c,rpmText(),CX,CY+58,26,!Float.isNaN(rpm)&&rpm>=prof.redline?RED:ColdRpm.over(rpm)?ColdRpm.AMBER:FG,Paint.Align.CENTER,num());
        text(c,fmt("%.0f",kmh),CX,CY+166,54,FG,Paint.Align.CENTER,num());
        if(spread){c.restore();cells(c,acc);return;}
        // sector cells: the arc graph on the inner edge, the number on the outer
        float boost=v(Telemetry.BOOST),cool=v(2),iat=v(Telemetry.INTAKE),load=v(Telemetry.ENGINE_LOAD);
        if(!bare){        sector(c,184,220,fmt("%+.2f",boost),"bar",(boost+.6f)/2.1f,false,acc);     // boost + intake flank 9 o'clock,
        sector(c,320,356,fmt("%.0f",cool),"°C",(cool-40)/80,true,acc);              // coolant + load mirror them at 3 o'clock
        sector(c,140,176,fmt("%.0f",iat),"°C",(iat+20)/80,true,acc);
        sector(c,4,40,fmt("%.0f",load),"%",load/100,false,acc);}
        // grid cells
        value(c,false,true,fmt("%.0f",v(Telemetry.AMBIENT)),"°C");
        value(c,true,true,fmt("%.0f",v(Telemetry.FUEL_LEVEL)),"%");
        value(c,false,false,fmt("%.1f",v(Telemetry.BAT_VOLTAGE)),"V");
        value(c,true,false,fmt("%.0f",v(Telemetry.RANGE)),"km");
        // left middle: the downshift list on a 6MT; a DCT (paddles step one gear) shows its two clutch temperatures instead
        if(mt){
            if(n==0)text(c,"—",63,214,26,MUT,Paint.Align.CENTER,num());
            for(int i=0;i<n;i++){float y=178+i*30;int col=tok[i]?GRN:INK[tg[i]];dot(c,32,y-7,9,col);bold(c,String.valueOf(tg[i]),32,y-1,14,BG,Paint.Align.CENTER);
                text(c,target(tr[i]),106,y,19,tok[i]?GRN:FG,Paint.Align.RIGHT,num());}
        }else for(int i=0;i<2;i++){float tc=v(i==0?Telemetry.CLUTCH_ODD:Telemetry.CLUTCH_EVEN),y=206+i*58;
            text(c,t(i==0?"홀수단":"짝수단"),26,y-30,12,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
            text(c,fmt("%.0f",tc),88,y,28,clutchInk(tc,FG),Paint.Align.RIGHT,num());text(c,"°C",91,y,11,MUT,Paint.Align.LEFT,Typeface.DEFAULT);}
        // pedals (right middle), left to right as in the car
        int[] lc=mt?LC0_MT:LC0_DCT;lc[mt?2:1]=acc;
        float bw=mt?20:30,x0=W-112+8,gap=(82-np*bw)/(np-1);
        for(int i=0;i<np;i++){float x=x0+i*(bw+gap),h=92*clamp(lv[i],0,1);if(h>.5f)fill(c,x,250-h,x+bw,250,lc[i]);}
    }
    private final int[] LC0_MT={YEL,RED,0},LC0_DCT={RED,0};
    private void sector(Canvas c,float d0,float d1,String val,String unit,float frac,boolean fromEnd,int acc){
        float r=AR1-8,p0=d0+3.5f,p1=d1-3.5f,f=Float.isNaN(frac)?0:clamp(frac,0,1);
        if(f>.01f){float s0=fromEnd?p1-(p1-p0)*f:p0,s1=fromEnd?p1:p0+(p1-p0)*f;   // lines, not a new arc texture a frame (from upstream 760eed8f)
            DialArt.sweep(c,CX,CY,r,s0,s1-s0,8,acc);p.setStyle(Paint.Style.FILL);p.setColor(acc);c.drawCircle(px(s0,r),py(s0,r),4,p);c.drawCircle(px(s1,r),py(s1,r),4,p);
            float tip=fromEnd?s0:s1;dot(c,px(tip,r),py(tip,r),4.5f,FG);}
        float am=(d0+d1)/2,tx=px(am,AR0+28),ty=py(am,AR0+28);
        c.save();c.rotate(tilt(am),tx,ty);   // the reading leans with the round dial
        float vw=width(val,20,num());text(c,val,tx-6,ty+13,20,FG,Paint.Align.CENTER,num());text(c,unit,tx-6+vw/2+3,ty+13,11,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
        c.restore();
    }
    private void value(Canvas c,boolean right,boolean top,String val,String unit){
        float x=right?W-28:28,vy=top?88:370;
        if(right){text(c,unit,x,vy,14,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);text(c,val,x-width(unit,14,Typeface.DEFAULT)-5,vy,32,FG,Paint.Align.RIGHT,num());}
        else{text(c,val,x,vy,32,FG,Paint.Align.LEFT,num());text(c,unit,x+width(val,32,num())+5,vy,14,MUT,Paint.Align.LEFT,Typeface.DEFAULT);}
    }

    // ---- the still parts, drawn once ----
    @Override void trim(){super.trim();face=recycle(face);under=recycle(under);faceKey="";faceShade=null;}
    /** kept: its key on the disk, null for one the curve is still changing. */
    private Bitmap buildFace(int acc,String kept){
        // 16 bits where every face fills W x H first (from upstream 5dae7c40); N and glass build their glow from many faint
        // layers that 5-6-5 rounds away (the preview went flat), so those two stay 32-bit
        Bitmap b=sheet(W,H,style!=3&&style!=4);if(kept!=null&&stored(b,"tacho"+style,kept))return b;
        Canvas c=on(b);
        switch(style){case 1:faceRing(c);break;case 2:faceBar(c);break;case 3:faceN(c);break;case 4:faceGlass(c);break;default:face0(c,acc);}
        if(!noted)pages(c);   // 폰 세로: the board's dots
        if(kept!=null)store(b,"tacho"+style,kept);
        return b;
    }
    private void face0(Canvas c,int acc){
        if(!spread){fill(c,0,0,W,H,BG);
        boolean mt=prof.trans==VehicleProfile.Trans.MT;
        cell(c,TL,false,true);cell(c,TL,true,true);cell(c,MID,false,false);cell(c,MID,true,false);cell(c,BL,false,true);cell(c,BL,true,true);
        label(c,false,40,t("외기온"),acc);label(c,true,40,t("연료"),acc);label(c,false,322,t("배터리"),acc);label(c,true,322,t("주행 가능"),acc);
        bold(c,t(mt?"다운":"클러치"),26,148,13,acc,Paint.Align.LEFT);bold(c,t("페달"),W-98,148,13,acc,Paint.Align.LEFT);
        int bars=mt?3:2;float bw=mt?20:30,x0=W-112+8,gap=(82-bars*bw)/(bars-1);String[] names=mt?new String[]{"C","B","A"}:new String[]{"B","A"};
        for(int i=0;i<bars;i++){float x=x0+i*(bw+gap);fill(c,x,158,x+bw,250,TRACK);text(c,names[i],x+bw/2,272,14,MUT,Paint.Align.CENTER,num());}
        if(!bare){sectorCell(c,184,220,t("부스트"),acc);sectorCell(c,320,356,t("냉각수"),acc);sectorCell(c,140,176,t("흡기"),acc);sectorCell(c,4,40,t("부하"),acc);}}
        dot(c,CX,CY,R+18,0xff0b1014);ring(c,CX,CY,R+18,1.5f,0xff1c252b);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(10);p.setColor(0xd9ff3b30);r.set(CX-(R-8),CY-(R-8),CX+R-8,CY+R-8);
        c.drawArc(r,ang(prof.redline),ang(prof.maxRpm)-ang(prof.redline),false,p);
        if(shade!=null)for(int i=0;i<PowerCurve.N;i++){float a0=PowerCurve.LO+i*PowerCurve.STEP;if(a0+PowerCurve.STEP>prof.redline)break;float g=shade.tint[i];if(g<=0)continue;
            p.setColor(mix(acc,DIM,g));c.drawArc(r,ang(a0),ang(a0+PowerCurve.STEP)-ang(a0)+.4f,false,p);}   // the learned torque along the redline's ring
        p.setStyle(Paint.Style.FILL);
        for(int k=0;k<=prof.maxRpm;k+=250){float d=ang(k);boolean maj=k%1000==0,mid=k%500==0;float r0=R-(maj?26:mid?18:13);
            int tc=maj?TICK:0xff6b7880;if(shade!=null&&k<prof.redline)tc=PowerBand.lit(shade,k+1,tc,0xff222b31);
            line(c,px(d,r0),py(d,r0),px(d,R-4),py(d,R-4),maj?3:mid?2:1.2f,k>=prof.redline?RED:tc);
            if(maj)text(c,String.valueOf(k/1000),px(d,R-46),py(d,R-46)+10,28,k>=prof.redline?RED:FG,Paint.Align.CENTER,num());}
        float d=ang(shiftTarget);path.reset();path.moveTo(px(d,R+2),py(d,R+2));path.lineTo(px(d-2,R+14),py(d-2,R+14));path.lineTo(px(d+2,R+14),py(d+2,R+14));path.close();poly(c,acc);
        text(c,"km/h",CX,CY+190,13,MUT,Paint.Align.CENTER,Typeface.DEFAULT);
    }
    private void cell(Canvas c,float[][] pts,boolean mirror,boolean curve){
        path.reset();
        for(int i=0;i<pts.length;i++){float x=mirror?W-pts[i][0]:pts[i][0],y=pts[i][1];
            if(i==0)path.moveTo(x,y);
            else if(i==2&&curve){   // corner cells: the inner edge is a true arc centred on the dial through its two corners (the middle cells stay straight, their content sits at the edge)
                float x1=mirror?W-pts[1][0]:pts[1][0],y1=pts[1][1];
                float r1=(float)Math.hypot(x1-CX,y1-CY),r2=(float)Math.hypot(x-CX,y-CY),R=(r1+r2)/2;
                float a1=(float)Math.toDegrees(Math.atan2(y1-CY,x1-CX)),a2=(float)Math.toDegrees(Math.atan2(y-CY,x-CX)),sweep=a2-a1;
                while(sweep>180)sweep-=360;while(sweep<-180)sweep+=360;
                arc.set(CX-R,CY-R,CX+R,CY+R);path.arcTo(arc,a1,sweep);
            }
            else path.lineTo(x,y);
        }
        path.close();
        poly(c,CELL);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(col(EDGE));c.drawPath(path.kept(),p);p.setStyle(Paint.Style.FILL);
    }
    private void label(Canvas c,boolean right,float y,String s,int acc){bold(c,s,right?W-28:28,y,14,acc,right?Paint.Align.RIGHT:Paint.Align.LEFT);}
    private void sectorCell(Canvas c,float d0,float d1,String label,int acc){
        path.reset();RectF o=new RectF(CX-AR1,CY-AR1,CX+AR1,CY+AR1),in=new RectF(CX-AR0,CY-AR0,CX+AR0,CY+AR0);
        path.arcTo(o,d0,d1-d0);path.arcTo(in,d1,d0-d1);path.close();poly(c,CELL);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(col(EDGE));c.drawPath(path.kept(),p);
        p.setStrokeWidth(8);p.setStrokeCap(Paint.Cap.ROUND);p.setColor(col(TRACK));float r=AR1-8;r(r);c.drawArc(this.r,d0+3.5f,d1-d0-7,false,p);p.setStrokeCap(Paint.Cap.BUTT);p.setStyle(Paint.Style.FILL);
        float am=(d0+d1)/2,lx=px(am,AR0+28),ly=py(am,AR0+28);
        c.save();c.rotate(tilt(am),lx,ly);bold(c,label,lx,ly-8,12,acc,Paint.Align.CENTER);c.restore();
    }
    private void r(float rad){r.set(CX-rad,CY-rad,CX+rad,CY+rad);}

    // ==== looks 1-4: shared drawing ====
    /** The dial of the look being drawn: centre and radius. */
    private float ox,oy;
    private float qx(float deg,float rad){return ox+(float)Math.cos(Math.toRadians(deg))*rad;}
    private float qy(float deg,float rad){return oy+(float)Math.sin(Math.toRadians(deg))*rad;}
    /** An arc round (ox, oy): from, sweep in degrees, drawn as short lines. */
    private void arcAt(Canvas c,float rad,float from,float sweep,float w,int color,boolean roundCap){
        if(sweep<=0)return;
        // Short lines (DialArt.sweep, from upstream 760eed8f): an arc whose end follows the rpm was a new texture on 4.2 every frame.
        DialArt.sweep(c,ox,oy,rad,from,sweep,w,col(color));
        if(roundCap){dot(c,qx(from,rad),qy(from,rad),w/2,color);dot(c,qx(from+sweep,rad),qy(from+sweep,rad),w/2,color);}
    }
    /** The lit arc from 0 rpm to the rpm in two colours blended along the dial, in 15° pieces (each whole piece the same
     *  arc every frame); alpha &lt; 255 for a wider glow under it. */
    private void gradArc(Canvas c,float rad,float w,int c0,int c1,int alpha){
        if(Float.isNaN(rpm))return;float to=KeyPath.arc(ang(rpm));
        for(float s0=A0;s0<to;s0+=15){float s1=Math.min(s0+15.5f,to);int k=mix(c1,c0,(s0+7.5f-A0)/SW);arcAt(c,rad,s0,s1-s0,w,(k&0xffffff)|alpha<<24,false);}
    }
    /** A tick across the ring at rpm v. */
    private void tickAt(Canvas c,float v,float r0,float r1,float w,int color){float d=ang(v);line(c,qx(d,r0),qy(d,r0),qx(d,r1),qy(d,r1),w,color);}
    /** 냉간 한계 on a ring: an amber tick at the limit. */
    private void cold(Canvas c,float r0,float r1){int ck=ColdRpm.shown;if(ck>0&&ck<prof.redline)tickAt(c,ck,r0,r1,3,ColdRpm.AMBER);}
    /** The scale ticks every 250 rpm (1,000s longer), red from the redline. */
    private void scale(Canvas c,float r0,float rMin,float rMaj,int minor,int major,float wMin,float wMaj,int red){
        for(int k=0;k<=prof.maxRpm;k+=250){boolean maj=k%1000==0;tickAt(c,k,r0,maj?rMaj:rMin,maj?wMaj:wMin,k>=prof.redline?red:maj?major:minor);}
    }
    /** The shift target: a small triangle pointing in at radius rad. */
    private void shiftMark(Canvas c,float rad,float len,int color){
        float d=ang(shiftTarget);path.reset();path.moveTo(qx(d,rad),qy(d,rad));path.lineTo(qx(d-2,rad+len),qy(d-2,rad+len));path.lineTo(qx(d+2,rad+len),qy(d+2,rad+len));path.close();poly(c,color);
    }
    /** The blip bar's still part (6MT): track, the ±100 rpm green window (the bar spans ±1,000), labels under it. */
    private void blipFace(Canvas c,float x,float y,float w,int track,int label,Typeface f){
        round(c,x,y,x+w,y+8,4,track);
        round(c,x+w*.45f,y-2,x+w*.55f,y+10,3,0x5530d158);outline(c,x+w*.45f,y-2,x+w*.55f,y+10,3,1,0xff30d158);
        float ts=w<200?10.5f:12;
        text(c,t("블립 부족"),x,y+26,ts,label,Paint.Align.LEFT,Typeface.DEFAULT);text(c,t("과다"),x+w,y+26,ts,label,Paint.Align.RIGHT,Typeface.DEFAULT);
        text(c,t("맞음 ±100"),x+w/2,y+26,ts,0xff30d158,Paint.Align.CENTER,Typeface.DEFAULT);
    }
    /** The blip bar's marker: where the rpm sits against the nearest target, its gear and the gap in rpm over the bar's right end. */
    private void blip(Canvas c,float x,float y,float w,int ink,int label,Typeface f){
        float d=blipGap();
        if(Float.isNaN(d)){text(c,"—",x+w,y-8,14,label,Paint.Align.RIGHT,f);return;}
        boolean ok=Math.abs(d)<=RevMatch.MATCH_RPM;int col=ok?0xff30d158:ink;
        float mx=x+w/2+clamp(d,-1000,1000)/1000f*(w/2);
        fill(c,mx-2,y-9,mx+2,y+13,col);dot(c,mx,y-11,5,col);
        dot(c,x+w-60,y-14,7,INK[tg[0]]);bold(c,String.valueOf(tg[0]),x+w-60,y-10,11,0xff000000,Paint.Align.CENTER);
        text(c,(d>0?"+":"")+Fmt.f("%,d",Math.round(d/10)*10),x+w,y-9,14,col,Paint.Align.RIGHT,f);
    }
    /** A DCT's two clutch temperatures in the blip bar's place. */
    private void dctTemps(Canvas c,float x,float y,float gap,float size,int ink,int label,Typeface f){
        for(int i=0;i<2;i++){float tc=v(i==0?Telemetry.CLUTCH_ODD:Telemetry.CLUTCH_EVEN),xx=x+i*gap;
            text(c,fmt("%.0f",tc),xx,y,size,clutchInk(tc,ink),Paint.Align.LEFT,f);text(c,"°C",xx+width(fmt("%.0f",tc),size,f)+4,y,12,label,Paint.Align.LEFT,Typeface.DEFAULT);}
    }
    private void dctLabels(Canvas c,float x,float y,float gap,int label){
        text(c,t("클러치")+" · "+t("홀수단"),x,y,12,label,Paint.Align.LEFT,Typeface.DEFAULT);text(c,t("짝수단"),x+gap,y,12,label,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    /** Pedal bars, upright: still part (tracks and letters). */
    private void pedalsFace(Canvas c,float x,float top,float bot,float w,int track,int label,Typeface f){
        float bw=mt?w*.24f:w*.36f,gap=(w-np*bw)/(np-1);String[] names=mt?PED_MT:PED_DCT;
        for(int i=0;i<np;i++){float xx=x+i*(bw+gap);fill(c,xx,top,xx+bw,bot,track);text(c,names[i],xx+bw/2,bot+16,12,label,Paint.Align.CENTER,f);}
    }
    private void pedals(Canvas c,float x,float top,float bot,float w,int[] ink){
        float bw=mt?w*.24f:w*.36f,gap=(w-np*bw)/(np-1);
        for(int i=0;i<np;i++){float xx=x+i*(bw+gap),h=(bot-top)*clamp(lv[i],0,1);if(h>.5f)fill(c,xx,bot-h,xx+bw,bot,ink[mt?i:i+1]);}
    }
    private static final String[] PED_MT={"C","B","A"},PED_DCT={"B","A"};
    /** A value and its unit after it. */
    /** In a grid: a value that would run into the next column ("+1.20 bar" met the coolant figure, 12-16) is drawn smaller to fit maxW. */
    private void valUnit(Canvas c,String val,String unit,float x,float y,float size,int ink,int label,Typeface f,float maxW){
        float w=width(val,size,f)+4+width(unit,Math.max(11,size*.42f),Typeface.DEFAULT);valUnit(c,val,unit,x,y,w>maxW?size*maxW/w:size,ink,label,f);
    }
    private void valUnit(Canvas c,String val,String unit,float x,float y,float size,int ink,int label,Typeface f){
        text(c,val,x,y,size,ink,Paint.Align.LEFT,f);text(c,unit,x+width(val,size,f)+4,y,Math.max(11,size*.42f),label,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    /** Soft light without a shader: filled circles of falling alpha, drawn once into a face. */
    private void glow(Canvas c,float x,float y,float rad,int rgb,int steps,int alpha){
        for(int i=0;i<steps;i++){float rr=rad*(1-i/(float)steps);dot(c,x,y,rr,(rgb&0xffffff)|alpha<<24);}
    }
    /** The glowing ground of looks 3 and 4, w x h, the dial's middle at x, y; k: a car px on it. */
    private void glowGround(Canvas c,float w,float h,float x,float y,float k){
        if(style==3){fill(c,0,0,w,h,th(0xff03080f,N_G0));y-=(NY-170)*k;glow(c,x,y,560*k,th(0xff0a2036,N_G0),28,0x12);glow(c,x,y,260*k,th(0xff0e2a44,N_G0),20,0x10);return;}
        fill(c,0,0,w,h,th(G_BG,th(G_C0,G_C0)));glow(c,150*w/W,70*h/H,330*k,th(0xff4b2a8a,G_C0),26,0x0d);glow(c,720*w/W,300*h/H,360*k,th(0xff0b6c8f,G_C0),26,0x0d);glow(c,x,y,190*k,th(0xff1a1440,G_C0),14,0x0a);
    }
    private Bitmap under;private String underKey="";private int underAt;private final Paint soft=new Paint(Paint.FILTER_BITMAP_FLAG);
    /** A phone page of pieces (bare): the ground of looks 3 and 4 lies under all of them once, w x h px, where every piece brought its own
     *  part of it with an edge all round; baked small, it is only a glow. ps: Board's pieces, the dial's among them. False: a look without one. */
    boolean ground(Canvas c,float w,float h,java.util.List<float[]> ps){
        if(style<3)return false;float x=w/2,y=h/2,X=style==3?NX:GX,Y=52+(style==3?NY:GY);
        for(float[] o:ps)if(o[8]>0&&X>o[0]&&X<o[0]+o[2]&&Y>o[1]&&Y<o[1]+o[3]){x=o[4]+(X-o[0])*o[6]/o[2];y=o[5]+(Y-o[1])*o[7]/o[3];}
        float s=200/Math.max(w,h);int bw=Math.max(1,Math.round(w*s)),bh=Math.max(1,Math.round(h*s)),at=(bw*211+bh)*211*211+Math.round(x*s)*211+Math.round(y*s);
        if(under==null||at!=underAt||!underKey.equals(faceKey)){under=recycle(under);under=bitmap(bw,bh);Canvas u=new Canvas(under);u.scale(bw/w,bh/h);glowGround(u,w,h,x,y,(float)Math.sqrt(w*h/(W*H)));underAt=at;underKey=faceKey;}
        r.set(0,0,w,h);c.drawBitmap(under,null,r,soft);return true;
    }
    private void italic(boolean on){p.setTextSkewX(on?-.22f:0);}

    // ==== look 1: 미니멀 링 ====
    private static final float RX=214,RY=206,RR=150;
    private static final int M_W=0xfff2f2f2,M_TRACK=0xff1c1c1c,M_TICK=0xff444444,M_GRY=0xffaaaaaa,M_DIM=0xff666666,M_RED=0xffff453a,M_LINE=0xff222222,M_OR=0xffff9f0a;
    private static final int[] M_PED={M_OR,M_RED,0xff30d158};
    private void faceRing(Canvas c){
        ox=RX;oy=RY;fill(c,0,0,W,H,0xff000000);
        scale(c,RR+10,RR+14,RR+20,M_TICK,0xff5a5a5a,1,1.8f,M_RED);
        for(int k=0;k<=prof.maxRpm;k+=1000){float d=ang(k);text(c,String.valueOf(k/1000),qx(d,RR+36),qy(d,RR+36)+6,16,k>=prof.redline?M_RED:M_DIM,Paint.Align.CENTER,light());}
        arcAt(c,RR,A0,SW,4,M_TRACK,false);arcAt(c,RR,ang(prof.redline),ang(prof.maxRpm)-ang(prof.redline),4,M_RED,false);
        tickAt(c,shiftTarget,RR+6,RR+24,2.5f,0xffd8d8d8);   // the shift target: a white tick
        text(c,t("다운시프트"),448,24,13,M_DIM,Paint.Align.LEFT,Typeface.DEFAULT);
        fill(c,440,114,784,115,M_LINE);fill(c,440,222,784,223,M_LINE);
        if(mt)blipFace(c,448,152,240,0x14ffffff,M_DIM,light());else dctLabels(c,448,140,130,M_DIM);
        pedalsFace(c,712,126,188,72,0xff1a1a1a,M_DIM,Typeface.DEFAULT);
        for(int j=0;j<8;j++)text(c,t(INFO_L[j]),448+(j%4)*86,250+(j/4)*84,12,M_DIM,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    private void drawRing(Canvas c){
        ox=RX;oy=RY;
        if(!Float.isNaN(rpm))arcAt(c,RR,A0,Math.max(.5f,KeyPath.arc(ang(rpm))-A0),4,ColdRpm.over(rpm)?ColdRpm.AMBER:rpm>=prof.redline?M_RED:shiftInk(flash&&plainN()?M_W:thAcc),true);
        cold(c,RR-8,RR+8);
        if(peak>0)tickAt(c,peak,RR-7,RR+7,2,0xff888888);
        for(int i=0;i<n;i++){float d=ang(tr[i]);int col=tok[i]?GRN:INK[tg[i]];p.setStrokeCap(Paint.Cap.ROUND);tickAt(c,tr[i],RR-10,RR+10,4,col);p.setStrokeCap(Paint.Cap.BUTT);
            bold(c,String.valueOf(tg[i]),qx(d,RR-28),qy(d,RR-28)+6,18,col,Paint.Align.CENTER);}
        if(!Float.isNaN(up)){float d=ang(up);upRing(c,qx(d,RR),qy(d,RR),6,2,UPC);}
        if(mt)bold(c,"C",RX,RY-66,15,clutch?M_OR:0xff2a2a2a,Paint.Align.CENTER);
        text(c,gs,RX,RY+34,108,gearInk(0xffffffff),Paint.Align.CENTER,light());
        text(c,rpmText()+" rpm",RX,RY+68,20,!Float.isNaN(rpm)&&rpm>=prof.redline?M_RED:M_GRY,Paint.Align.CENTER,light());
        text(c,fmt("%.0f",kmh)+" km/h",RX,RY+94,16,M_DIM,Paint.Align.CENTER,Typeface.DEFAULT);
        // the targets: the gear's dot, the rpm large
        if(ns==0)text(c,"—",448,92,36,M_DIM,Paint.Align.LEFT,light());
        for(int i=0;i<ns&&i<3;i++){float x=448+i*112;int col=slotInk(i);
            dot(c,x+9,46,9,col);bold(c,String.valueOf(tg[i]),x+9,51,13,0xff000000,Paint.Align.CENTER);
            text(c,slotText(i),x,94,34,i<n&&tok[i]?GRN:i>=n?upInk:M_W,Paint.Align.LEFT,light());}
        if(mt)blip(c,448,152,240,M_W,M_DIM,light());else dctTemps(c,448,180,130,30,M_W,M_DIM,light());
        pedals(c,712,126,188,72,M_PED);
        for(int j=0;j<8;j++)valUnit(c,info(j),INFO_U[j],448+(j%4)*86,282+(j/4)*84,24,M_W,M_DIM,light(),72);
    }

    // ==== look 2: 레이스 바 ====
    private static final float BX=40,BW=720,BB=128;private static final int SEGS=48;
    private static final int B_BG=0xff0b0d0f,B_SEG=0xff22272d,B_SEGR=0xff4a1414,B_CELL=0xff15181c,B_GRY=0xff888888,B_RED=0xffff453a,B_OR=0xffff9f0a;
    private static final int[] B_PED={B_OR,B_RED,0xff30d158};
    private static int lightInk(int i){return i<5?0xff30d158:i<10?0xffffb020:i<13?0xffff453a:0xff4aa8ff;}
    private float bx(float v){return BX+BW*clamp(v/prof.maxRpm,0,1);}
    private float segH(int i){return 30+i*.75f;}
    private void faceBar(Canvas c){
        fill(c,0,0,W,H,B_BG);
        for(int i=0;i<15;i++){float x=BX+14+i*(BW-28)/14f;dot(c,x,18,8,0xff1d2126);ring(c,x,18,8,1.5f,(lightInk(i)&0xffffff)|0x80000000);}
        for(int i=0;i<SEGS;i++){float x=BX+i*BW/SEGS,v=(i+.5f)/SEGS*prof.maxRpm;fill(c,x+2,BB-segH(i),x+BW/SEGS-2,BB,v>=prof.redline?B_SEGR:B_SEG);}
        for(int k=0;k<=prof.maxRpm;k+=1000)text(c,String.valueOf(k/1000),bx(k),152,17,k>=prof.redline?B_RED:0xff777777,Paint.Align.CENTER,num());
        {float x=bx(shiftTarget);path.reset();path.moveTo(x,BB+3);path.lineTo(x-5,BB+12);path.lineTo(x+5,BB+12);path.close();poly(c,0xffcfd6dc);}
        // targets, pedals, blip, values
        for(int i=0;i<slots();i++)fill(c,316,166+i*44,556,206+i*44,B_CELL);
        String[] names=mt?PED_MT:PED_DCT;float ph=mt?30:44;
        for(int i=0;i<np;i++){float y=172+i*(ph+12);text(c,names[i],580,y+ph/2+7,18,B_GRY,Paint.Align.LEFT,num());fill(c,604,y,776,y+ph,0xff1a1e23);}
        if(mt)blipFace(c,330,330,430,0x22ffffff,B_GRY,num());else dctLabels(c,330,318,230,B_GRY);
        for(int j=0;j<8;j++){float x=20+j*95.5f;fill(c,x,376,x+90,420,B_CELL);text(c,t(INFO_L[j]),x+8,391,11,B_GRY,Paint.Align.LEFT,Typeface.DEFAULT);}
        text(c,"RPM",30,370,11,B_GRY,Paint.Align.LEFT,num());text(c,"KM/H",296,370,11,B_GRY,Paint.Align.RIGHT,num());
    }
    private void drawBar(Canvas c){
        // shift lights
        int lit=(int)Math.ceil(fillTo*15);
        for(int i=0;i<15;i++){float x=BX+14+i*(BW-28)/14f;if(flash){if(on)dot(c,x,18,8,0xff4aa8ff);}else if(i<lit)dot(c,x,18,8,lightInk(i));}
        // the bar: lit up to the rpm
        if(!Float.isNaN(rpm)){int ink=ColdRpm.over(rpm)?ColdRpm.AMBER:thAcc;
            for(int i=0;i<SEGS;i++){float v=(i+.5f)/SEGS*prof.maxRpm;if(v>rpm)break;float x=BX+i*BW/SEGS;fill(c,x+2,BB-segH(i),x+BW/SEGS-2,BB,v>=prof.redline?B_RED:ink);}}
        {int ck=ColdRpm.shown;if(ck>0&&ck<prof.redline)fill(c,bx(ck)-1.5f,BB-62,bx(ck)+1.5f,BB,ColdRpm.AMBER);}
        if(peak>0){float x=bx(peak);fill(c,x-1,BB-56,x+1,BB,B_GRY);}
        for(int i=0;i<n;i++){float x=bx(tr[i]);int col=tok[i]?GRN:INK[tg[i]];fill(c,x-1.5f,52,x+1.5f,BB+2,col);round(c,x-12,30,x+12,50,3,col);
            text(c,String.valueOf(tg[i]),x,46,17,0xff000000,Paint.Align.CENTER,num());}
        if(!Float.isNaN(up))dot(c,bx(up),BB+18,5,upInk);
        // the gear block
        if(mt)text(c,"CLU",40,196,19,clutch?B_OR:0xff2a2f35,Paint.Align.LEFT,num());
        firm=true;italic(true);text(c,gs,168,322,170,gearInk(0xffffffff),Paint.Align.CENTER,num());italic(false);firm=false;   // B: the gear (and its blip green) stays bold
        text(c,rpmText(),30,354,30,!Float.isNaN(rpm)&&rpm>=prof.redline?B_RED:0xffffffff,Paint.Align.LEFT,num());
        text(c,fmt("%.0f",kmh),296,354,30,0xffffffff,Paint.Align.RIGHT,num());   // 354, not 356: the comma of "6,500" sat on the RPM word below (12-16)
        // targets
        if(ns==0)text(c,"—",336,198,26,B_GRY,Paint.Align.LEFT,num());
        for(int i=0;i<ns&&i<3;i++){float y=166+i*44;int col=slotInk(i);fill(c,316,y,321,y+40,col);
            text(c,tg[i]+t("단"),332,y+29,22,col,Paint.Align.LEFT,num());firm=true;text(c,slotText(i),546,y+31,28,i<n&&tok[i]?GRN:i>=n?upInk:0xffffffff,Paint.Align.RIGHT,num());firm=false;}   // B: the target stays bold
        // pedals, across
        float ph=mt?30:44;
        for(int i=0;i<np;i++){float y=172+i*(ph+12),w=172*clamp(lv[i],0,1);if(w>.5f)fill(c,604,y,604+w,y+ph,B_PED[mt?i:i+1]);}
        if(mt)blip(c,330,330,430,0xffffffff,B_GRY,num());else dctTemps(c,330,354,230,30,0xffffffff,B_GRY,num());
        for(int j=0;j<8;j++)valUnit(c,info(j),INFO_U[j],28+j*95.5f,416,20,0xffffffff,B_GRY,num(),80);
    }

    // ==== look 3: N 퍼포먼스 ====
    private static final float NX=400,NY=212,NR=138;
    private static final int N_TRK=0xff12283d,N_TICK=0xff2d5a80,N_NUM=0xff5f88aa,N_RED=0xffe4002b,N_G0=0xff00aaff,N_G1=0xff7a5cff,N_TXT=0xffe8f3ff,N_CARD=0xff0d1f31,N_EDGE=0xff1f3a55,N_OR=0xffff9f0a;
    private final int[] nPed={N_OR,N_RED,N_G0};
    /** A card with its top-right corner cut. */
    private void cutCard(float x,float y,float w,float h){path.reset();path.moveTo(x,y);path.lineTo(x+w-12,y);path.lineTo(x+w,y+12);path.lineTo(x+w,y+h);path.lineTo(x,y+h);path.close();}
    /** A slanted flag with the gear's number. */
    private void flag(Canvas c,float x,float y,int gear,int col,float sz){
        path.reset();path.moveTo(x-sz+2,y-sz*.9f);path.lineTo(x+sz+2,y-sz*.9f);path.lineTo(x+sz-2,y+sz*.9f);path.lineTo(x-sz-2,y+sz*.9f);path.close();poly(c,col);
        italic(true);text(c,String.valueOf(gear),x,y+sz*.55f,sz*1.5f,0xff000000,Paint.Align.CENTER,num());italic(false);
    }
    private void faceN(Canvas c){
        ox=NX;oy=NY;if(!clear())glowGround(c,W,H,NX,NY,1);
        for(int i=0;i<12;i++){float d=A0+SW*(i+.5f)/12;dot(c,qx(d,NR+34),qy(d,NR+34),4,th(0xff12283d,N_G0));}
        arcAt(c,NR,A0,SW,14,th(N_TRK,th(N_G0,N_G0)),false);
        scale(c,NR+10,NR+14,NR+20,th(0xff1a3550,N_G0),th(N_TICK,th(N_G0,N_G0)),1,2,N_RED);
        italic(true);for(int k=0;k<=prof.maxRpm;k+=1000){float d=ang(k);text(c,String.valueOf(k/1000),qx(d,NR-24),qy(d,NR-24)+6,17,k>=prof.redline?N_RED:th(N_NUM,th(N_G0,N_G0)),Paint.Align.CENTER,num());}italic(false);
        arcAt(c,NR,ang(prof.redline),ang(prof.maxRpm)-ang(prof.redline),5,N_RED,false);
        shiftMark(c,NR+22,10,th(N_TXT,N_G0));
        path.reset();path.moveTo(NX-58,NY+40);path.lineTo(NX+58,NY+40);path.lineTo(NX+52,NY+72);path.lineTo(NX-52,NY+72);path.close();poly(c,th(0xff0a1a2b,N_G0));
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);p.setColor(thAcc);c.drawPath(path.kept(),p);p.setStyle(Paint.Style.FILL);
        // left: targets, blip, speed; right: pedals, values
        bold(c,t("다운시프트"),18,24,13,th(N_NUM,th(N_G0,N_G0)),Paint.Align.LEFT);
        for(int i=0;i<slots();i++){cutCard(18,34+i*70,178,62);poly(c,th(N_CARD,th(N_G0,N_G0)));p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(plainN()?th(N_EDGE,N_G0):N_EDGE);c.drawPath(path.kept(),p);p.setStyle(Paint.Style.FILL);}
        if(mt)blipFace(c,24,262,166,0x22ffffff,th(N_NUM,th(N_G0,N_G0)),num());else dctLabels(c,24,196,86,th(N_NUM,th(N_G0,N_G0)));
        text(c,"km/h",186,410,13,th(N_NUM,th(N_G0,N_G0)),Paint.Align.RIGHT,num());
        pedalsFace(c,620,22,128,150,th(0xff0f2236,N_G0),th(N_NUM,th(N_G0,N_G0)),num());
        for(int j=0;j<8;j++){float x=606+(j%2)*92,y=156+(j/2)*66;cutCard(x,y,86,60);poly(c,th(N_CARD,th(N_G0,N_G0)));text(c,t(INFO_L[j]),x+8,y+18,11,th(N_NUM,th(N_G0,N_G0)),Paint.Align.LEFT,Typeface.DEFAULT);}
    }
    private void drawN(Canvas c){
        ox=NX;oy=NY;
        int lit=(int)Math.ceil(fillTo*12);
        for(int i=0;i<12;i++){float d=A0+SW*(i+.5f)/12;int col=flash?(on?0xff4aa8ff:0):i<lit?(i<5?0xff30d158:i<9?0xffffd23f:N_RED):0;if(col!=0)dot(c,qx(d,NR+34),qy(d,NR+34),4,col);}
        if(!Float.isNaN(rpm)){
            if(ColdRpm.over(rpm)||rpm>=prof.redline)arcAt(c,NR,A0,KeyPath.arc(ang(rpm))-A0,14,rpm>=prof.redline?N_RED:ColdRpm.AMBER,false);
            else{gradArc(c,NR,26,th(N_G0,N_G0),th(N_G1,N_G0),0x30);gradArc(c,NR,14,th(N_G0,N_G0),th(N_G1,N_G0),0xff);}}
        cold(c,NR-9,NR+9);
        if(peak>0)tickAt(c,peak,NR-9,NR+9,2,th(0xff8fb4d4,N_G0));
        for(int i=0;i<n;i++){float d=ang(tr[i]);int col=tok[i]?GRN:INK[tg[i]];arcAt(c,NR,d-1.5f,3,22,col,false);flag(c,qx(d,NR+50),qy(d,NR+50),tg[i],col,11);}
        if(!Float.isNaN(up)){float d=ang(up);upRing(c,qx(d,NR),qy(d,NR),7,3,0xff00e5ff);}
        italic(true);
        firm=true;text(c,gs,NX,NY+20,118,gearInk(0xffffffff),Paint.Align.CENTER,num());firm=false;   // B: the gear (and its blip green) stays bold
        text(c,rpmText(),NX,NY+66,24,!Float.isNaN(rpm)&&rpm>=prof.redline?N_RED:th(N_TXT,N_G0),Paint.Align.CENTER,num());
        text(c,fmt("%.0f",kmh),110,410,54,th(N_TXT,N_G0),Paint.Align.CENTER,num());
        italic(false);
        if(mt)bold(c,"CLUTCH",NX,NY+96,14,clutch?N_OR:th(0xff16293b,N_G0),Paint.Align.CENTER);
        // targets
        if(ns==0)text(c,"—",30,84,28,th(N_NUM,th(N_G0,N_G0)),Paint.Align.LEFT,num());
        for(int i=0;i<ns&&i<3;i++){float y=34+i*70;int col=slotInk(i);
            cutCard(18,y,178,62);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);p.setColor(col);c.drawPath(path.kept(),p);p.setStyle(Paint.Style.FILL);
            flag(c,40,y+18,tg[i],col,9);text(c,t("목표"),56,y+23,13,col,Paint.Align.LEFT,num());
            italic(true);firm=true;text(c,slotText(i),30,y+54,28,i<n&&tok[i]?GRN:i>=n?upInk:0xffffffff,Paint.Align.LEFT,num());firm=false;italic(false);}   // B: the target stays bold
        if(mt)blip(c,24,262,166,th(N_TXT,N_G0),th(N_NUM,th(N_G0,N_G0)),num());else dctTemps(c,24,232,86,30,th(N_TXT,N_G0),th(N_NUM,th(N_G0,N_G0)),num());
        nPed[2]=th(N_G0,N_G0);pedals(c,620,22,128,150,nPed);
        for(int j=0;j<8;j++){float x=606+(j%2)*92,y=156+(j/2)*66;valUnit(c,info(j),INFO_U[j],x+8,y+46,20,0xffffffff,th(N_NUM,th(N_G0,N_G0)),num(),74);}
    }

    // ==== look 4: 글래스 ====
    private static final float GX=212,GY=210,GR=140;
    private static final int G_BG=0xff0b0b16,G_C0=0xff7cf4ff,G_C1=0xffb38cff,G_PINK=0xffff5a7a,G_TXT=0xaaffffff,G_LBL=0x99ffffff,G_OR=0xffffc861;
    private final int[] gPed={G_OR,G_PINK,G_C0};
    /** A frosted card: a lighter tint of what is behind it, its edge, a highlight along the top. */
    private void glass(Canvas c,float l,float t,float rr,float b){round(c,l,t,rr,b,16,0x14ffffff);outline(c,l,t,rr,b,16,1,0x2bffffff);fill(c,l+16,t+1,rr-16,t+2,0x33ffffff);}
    private void faceGlass(Canvas c){
        ox=GX;oy=GY;if(!clear())glowGround(c,W,H,GX,GY,1);
        dot(c,GX,GY,GR+22,0x0affffff);ring(c,GX,GY,GR+22,1,0x22ffffff);
        for(int i=0;i<12;i++){float d=A0+SW*(i+.5f)/12;dot(c,qx(d,GR+36),qy(d,GR+36),3.5f,0x1effffff);}
        arcAt(c,GR,A0,SW,18,0x14ffffff,true);
        arcAt(c,GR,ang(prof.redline),ang(prof.maxRpm)-ang(prof.redline),18,(G_PINK&0xffffff)|0x59000000,false);
        for(int k=0;k<=prof.maxRpm;k+=1000){float d=ang(k);text(c,String.valueOf(k/1000),qx(d,GR-28),qy(d,GR-28)+5,13,k>=prof.redline?G_PINK:0x66ffffff,Paint.Align.CENTER,light());}
        shiftMark(c,GR+12,10,0xccffffff);
        glass(c,420,14,786,108);glass(c,420,120,786,210);glass(c,420,222,786,414);
        text(c,t("다운시프트"),440,36,12,G_LBL,Paint.Align.LEFT,Typeface.DEFAULT);
        if(mt)blipFace(c,440,156,220,0x22ffffff,G_LBL,light());else dctLabels(c,440,146,110,G_LBL);
        pedalsFace(c,690,132,180,76,0x1affffff,G_LBL,Typeface.DEFAULT);
        for(int j=0;j<8;j++)text(c,t(INFO_L[j]),440+(j%4)*86,254+(j/4)*86,12,G_LBL,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    private void drawGlass(Canvas c){
        ox=GX;oy=GY;
        int lit=(int)Math.ceil(fillTo*12);
        for(int i=0;i<12;i++){float d=A0+SW*(i+.5f)/12;int col=flash?(on?0xff4aa8ff:0):i<lit?(i<5?0xff30d158:i<9?0xffffd23f:G_PINK):0;if(col!=0)dot(c,qx(d,GR+36),qy(d,GR+36),3.5f,col);}
        if(!Float.isNaN(rpm)){float to=KeyPath.arc(ang(rpm));
            // how far to blip: from the rpm to each target, faintly in the gear's colour. Each tint runs from the target before it
            // (the first from 0 rpm) and the lit arc covers what is under the rpm: both ends follow the speed, not the rpm, so
            // 4.2 bakes a new arc only when the speed moves a target
            for(int i=0;i<n;i++){float d0=i==0?A0:KeyPath.arc(ang(tr[i-1])),d=KeyPath.arc(ang(tr[i]));if(d>d0&&d>to)arcAt(c,GR,d0,d-d0,18,(INK[tg[i]]&0xffffff)|0x2e000000,false);}
            if(ColdRpm.over(rpm)||rpm>=prof.redline)arcAt(c,GR,A0,Math.max(.5f,to-A0),18,rpm>=prof.redline?G_PINK:ColdRpm.AMBER,true);
            else gradArc(c,GR,18,th(G_C0,G_C0),th(G_C1,G_C0),0xff);}
        cold(c,GR-11,GR+11);
        if(peak>0)tickAt(c,peak,GR-11,GR+11,2,0xccffffff);
        for(int i=0;i<n;i++){float d=ang(tr[i]);int col=tok[i]?GRN:INK[tg[i]];float x=qx(d,GR),y=qy(d,GR);
            dot(c,x,y,13,col);ring(c,x,y,13,1,0x99ffffff);bold(c,String.valueOf(tg[i]),x,y+5,14,0xff000000,Paint.Align.CENTER);}
        if(!Float.isNaN(up)){float d=ang(up);dot(c,qx(d,GR),qy(d,GR),6,th(G_BG,th(G_C0,G_C0)));ring(c,qx(d,GR),qy(d,GR),6,2,th(G_C0,G_C0));}
        if(mt){round(c,GX-16,GY-82,GX+16,GY-62,10,clutch?0x33ff9f0a:0x0dffffff);outline(c,GX-16,GY-82,GX+16,GY-62,10,1,clutch?0xffff9f0a:0x22ffffff);
            bold(c,"C",GX,GY-67,12,clutch?G_OR:0x44ffffff,Paint.Align.CENTER);}
        text(c,gs,GX,GY+30,100,gearInk(0xffffffff),Paint.Align.CENTER,light());
        text(c,rpmText()+" rpm · "+fmt("%.0f",kmh)+" km/h",GX,GY+64,17,!Float.isNaN(rpm)&&rpm>=prof.redline?G_PINK:G_TXT,Paint.Align.CENTER,light());
        if(ns==0)text(c,"—",440,86,30,G_LBL,Paint.Align.LEFT,light());
        for(int i=0;i<ns&&i<3;i++){float x=440+i*114;int col=slotInk(i);
            dot(c,x+12,72,12,col);bold(c,String.valueOf(tg[i]),x+12,77,13,0xff000000,Paint.Align.CENTER);
            text(c,slotText(i),x+30,82,26,i<n&&tok[i]?GRN:i>=n?upInk:0xffffffff,Paint.Align.LEFT,light());}
        if(mt)blip(c,440,156,220,0xffffffff,G_LBL,light());else dctTemps(c,440,182,110,28,0xffffffff,G_LBL,light());
        gPed[2]=th(G_C0,G_C0);pedals(c,690,132,180,76,gPed);
        for(int j=0;j<8;j++)valUnit(c,info(j),INFO_U[j],440+(j%4)*86,286+(j/4)*86,24,0xffffffff,G_LBL,light(),72);
    }
}
