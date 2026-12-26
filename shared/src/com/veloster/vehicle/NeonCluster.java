package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import java.util.Locale;

/**
 * 신스웨이브 screen (was 네온 until 2026-11-27; the class keeps the old name): a night drive HUD in neon colours. A slim segmented rpm bar (cyan, magenta past the shift target, the target
 * marked in yellow), the speed in plain white in the middle, the gear in corner brackets, boost / water / oil / throttle
 * on the right, and below a faint perspective grid running to a magenta horizon with dark towers; on the grid a row of
 * five more readouts (G, brake, intake, battery, range). Near the shift target
 * the speed shows a small glitch and SHIFT blinks; at the target the speed turns yellow. Own palette in every theme; an
 * overheat warning is a solid chip in the theme's danger colour.
 *
 * Restraint is the point (2026-11-27, the owner: "the colours are good but it looks cheap"): no permanent colour split on
 * the digits, no rainbow bar, no lit windows, one accent per element.
 *
 * Built for the head unit: no per-frame blur. The glow is layered strokes drawn once into bitmaps (the face, and the
 * lit rpm bar of which each frame shows a part); each frame draws text, plain rects and clip rects.
 */
final class NeonCluster extends ClusterKit {
    /** 모습 (owner 12-13): the look on show, kept as its setting (PitRenderer.lookKey); 0 = the original. 2 was 새벽 (dropped,
     *  owner 12-13): it was the last, so the others keep their numbers and a kept 2 reads as 선셋 (validStyle). */
    static final String[] NAMES={"선셋","미드나잇"};static final int COUNT=NAMES.length;static int style;
    static int validStyle(int s){return s>=0&&s<COUNT?s:0;}
    int shiftTarget=6000;   // set by PitRenderer from 설정 → RPM
    private static final int BG=0xff07020f,MAG=0xffff2bd6,CYAN=0xff19f0ff,YEL=0xfff5ff3b,PURP=0xff7a2cff,FG=0xfff2f6ff,MUT=0xff8f7cb0,DIM=0xff1a1030,LBL=0xffc6b8e8;
    private static final int SEGS=48;private static final float BAR_L=24,BAR_T=18,BAR_B=34,SEG_GAP=3;
    /** Right ends of the page, its bar and the gear box, the speed box's sides, the readouts' left; one bar segment. In the car the
     *  800 px they were drawn for; wider on a phone lying down (ClusterKit.ex), where the figures grow too (big). */
    private float right,barR,gearR,speedL,speedR,readL,segW;
    private void shape(){right=800+ex;barR=776+ex;gearR=190+ex*.22f;speedL=gearR+46;speedR=speedL+328+ex*.36f;readL=speedR+54;segW=(barR-BAR_L-SEG_GAP*(SEGS-1))/SEGS;}
    private static float big(float size,float more){return size+Math.max(0,ex)*more;}
    private static final float HOT=110,HORIZON=318;
    private Bitmap face,bar;private String faceKey="";private long bannerUntil;
    /** The look's colours (pal): 선셋 the constants above, untouched by the theme (own palette in every theme); 미드나잇
     *  its own, the decorative ones through the theme (ClusterKit.th, key a1). Meaning colours stay: YEL (the shift target),
     *  over (past it), danger (overheat), FG (the speed). */
    private int skyTop,skyBot,towA,towB,floor,gridH,gridV,hor,a1,a2,over,mut,dim,lbl,tileBg;private float skyK;
    private void pal(){
        switch(style){
            case 1:set(0xff02040c,0xff0c1a42,1f,0xff0a1430,0xff050a1a,0xff02050e,0x3a3a78ff,0x2e3a78ff,0xff3ad7ff,0xff5ce1ff,0xff9b7bff,0xff9b7bff,0xff7c8bb0,0xff0c1430,0xffb8c6e8,0xd8030612);break;   // 미드나잇
            default:set(0xff120630,BG,1.3f,0xff1a0c30,0xff0e0620,0xff0a0318,0x3a7a2cff,0x2e7a2cff,MAG,CYAN,MAG,MAG,MUT,DIM,LBL,0xd80a0318);return;}
        int k=a1;skyTop=th(skyTop,k);skyBot=th(skyBot,k);towA=th(towA,k);towB=th(towB,k);floor=th(floor,k);gridH=th(gridH,k);gridV=th(gridV,k);
        hor=th(hor,k);a2=th(a2,k);mut=th(mut,k);dim=th(dim,k);lbl=th(lbl,k);tileBg=th(tileBg,k);a1=th(a1,k);   // a1 last: it is the key
    }
    private void set(int skyTop,int skyBot,float skyK,int towA,int towB,int floor,int gridH,int gridV,int hor,int a1,int a2,int over,int mut,int dim,int lbl,int tileBg){
        this.skyTop=skyTop;this.skyBot=skyBot;this.skyK=skyK;this.towA=towA;this.towB=towB;this.floor=floor;this.gridH=gridH;this.gridV=gridV;this.hor=hor;
        this.a1=a1;this.a2=a2;this.over=over;this.mut=mut;this.dim=dim;this.lbl=lbl;this.tileBg=tileBg;
    }
    @Override boolean tap(float x,float y){return lookStep(x<400+ex/2?-1:1);} @Override void taps(Taps t){t.halves(400);}
    @Override boolean lookStep(int dir){if(lookArmed(this,now))style=stepped(validStyle(style),dir,COUNT);bannerUntil=now+1800;return true;}   // driving: a first tap only names the look (M2)

    private static Typeface num(){Typeface f=LambdaCluster.FACE_BOLD;return f!=null?f:Typeface.DEFAULT_BOLD;}
    private PowerCurve.Shade shade;
    private float segRpm(int i){return (i+.5f)/SEGS*prof.maxRpm;}
    private int shiftSeg(){return Math.round(clamp(shiftTarget/prof.maxRpm,0,1)*SEGS);}

    @Override protected void draw(Canvas c){
        style=validStyle(style);themeLook();pal();shape();
        shade=PowerBand.active(prof.redline);   // RPM 바에 토크 농담
        if(ex!=0)still(c,key(key(key(key(key(style,thAcc),ownPal?1:0),prof.maxRpm),shiftTarget),System.identityHashCode(shade)));
        c.save();c.translate(0,52);
        if(ex==0){String key=style+"/"+thAcc+"/"+ownPal+"/"+Theme.current().id+"/"+prof.maxRpm+"/"+shiftTarget+"/"+com.veloster.i18n.UiText.language()+"/"+System.identityHashCode(shade);
        if(stale(face,800,428)||!key.equals(faceKey)){String kept=face==null?style+"/"+thAcc+"/"+ownPal+"/"+shiftTarget+"/"+(shade==null?0:shade.key()):null;   // one the curve is changing is not kept
            face=recycle(face);bar=recycle(bar);face=sheet(800,428,true);if(kept==null||!stored(face,"neon"+style,kept)){paintFace(on(face));if(kept!=null)store(face,"neon"+style,kept);}bar=buildBar();faceKey=key;}
        put(c,face,0,0,800,428);}
        {String ln=PowerBand.barsNote(prof.redline);if(ln!=null)text(c,ln,barR,BAR_B+44,11,mut,Paint.Align.RIGHT,Typeface.DEFAULT);}
        float rpm=v(0),kmh=v(7),boost=v(Telemetry.BOOST),cool=v(2),oil=v(Telemetry.OIL_ECU),pedal=v(9);
        // rpm bar: the lit part of the kept bar, whole segments only
        int lit=Float.isNaN(rpm)?0:Math.round(clamp(rpm/prof.maxRpm,0,1)*SEGS);
        if(phone)litBar(c,lit);
        else if(lit>0){float w=lit*(segW+SEG_GAP)+6;blit(c,bar,0,0,(int)w,(int)(BAR_B+12),BAR_L-6,BAR_T-6,BAR_L-6+(int)w,BAR_T-6+(int)(BAR_B+12));}
        ColdRpm.hbar(c,BAR_L,BAR_T,barR,BAR_B,prof.maxRpm,4);   // 냉간 한계 (the shift target keeps its yellow line)
        text(c,Float.isNaN(rpm)?"—":Fmt.f("%,d",RpmText.step(rpm)),BAR_L,92,big(26,.04f),a1,Paint.Align.LEFT,num());
        // speed: plain white; yellow at the target; near it a small glitch (two thin slices nudged sideways) and SHIFT
        boolean valid=!Float.isNaN(rpm),near=valid&&rpm>=shiftTarget-300,at=valid&&rpm>=shiftTarget;
        String sp=fmt("%.0f",kmh);float sx=(speedL+speedR)/2,ss=big(150,.12f),sy=258+.36f*(ss-150);
        text(c,sp,sx,sy,ss,at?YEL:FG,Paint.Align.CENTER,num());
        if(near){
            long f=now/90;
            for(int k=0;k<2;k++){int h=hash(f*7+k);float y0=sy-ss*0.7f+(h&127)/127f*ss*0.6f,hh=5+(h>>>7&7),dx=(((h>>>11)&1)==0?-1:1)*(at?5:3);
                c.save();c.clipRect(speedL+4,y0,speedR-4,y0+hh);   // the slice drawn again, shifted and tinted: a fringe, not a black band
                text(c,sp,sx+dx,sy,ss,(k&1)==0?a2:a1,Paint.Align.CENTER,num());c.restore();}
            if(at||blink(now,260))mono(c,"SHIFT",sx,112,20,YEL,Paint.Align.CENTER);
        }
        // gear
        String g=gear();boolean gate=manualGate(g);if(gate)g=g.substring(1);
        float gw=g.length()>1?78:112,gs=big(gw,.08f);text(c,g,(40+gearR)/2,252+.36f*(gs-gw),gs,a2,Paint.Align.CENTER,num());if(gate)mono(c,"M",gearR-22,146,18,a1,Paint.Align.CENTER);
        // readouts
        boolean hot=!Float.isNaN(cool)&&cool>=HOT;
        row(c,146,fmt("%+.2f",boost),Float.isNaN(boost)?Float.NaN:BoostCluster.scale(boost,boostTop()),a1);
        row(c,194,fmt("%.0f",cool),Float.isNaN(cool)?Float.NaN:(cool-40)/90,hot?danger():a1);
        row(c,242,fmt("%.0f",oil),Float.isNaN(oil)?Float.NaN:(oil-40)/110,a1);
        row(c,290,fmt("%.0f",pedal),Float.isNaN(pedal)?Float.NaN:pedal/100,a2);
        if(hot){round(c,612+ex,68,barR,96,5,danger());bold(c,t("과열")+" "+fmt("%.0f",cool)+"°C",694+ex,89,18,0xffffffff,Paint.Align.CENTER);}
        // the row on the grid: combined G, brake pressure, intake, battery, range
        float lat=v(11),lon=v(12),sum=Float.isNaN(lat)||Float.isNaN(lon)?Float.NaN:(float)Math.hypot(lat,lon);
        tile(c,0,fmt("%.2f",sum));tile(c,1,fmt("%.0f",v(10)));tile(c,2,fmt("%.0f",v(Telemetry.INTAKE)));
        tile(c,3,fmt("%.1f",v(Telemetry.BAT_VOLTAGE)));tile(c,4,fmt("%.0f",v(Telemetry.RANGE)));
        c.restore();
        lookDots(c,style,COUNT,475);lookBanner(c,NAMES[style],style,COUNT,bannerUntil);   // dots: every screen with looks (M2)
    }
    private static final float TILE_T=332,TILE_B=414,TILE_GAP=8;
    private static final String[] TILE_LABEL={"G","BRAKE  bar","INTAKE  °C","BATTERY  V","RANGE  km"};
    private static float tileW(){return 144+ex/5;}
    private static float tileL(int i){return BAR_L+i*(tileW()+TILE_GAP);}
    private void tile(Canvas c,int i,String val){text(c,val,tileL(i)+tileW()-12,TILE_B-14,big(30,.04f),FG,Paint.Align.RIGHT,num());}
    private void row(Canvas c,float y,String val,float frac,int color){
        text(c,val,barR,y,big(26,.045f),FG,Paint.Align.RIGHT,num());
        fill(c,readL,y+8,barR,y+9,dim);
        float w=Float.isNaN(frac)?0:(barR-readL)*clamp(frac,0,1);if(w>1)fill(c,readL,y+7,readL+w,y+10,color);
    }
    /** A small integer hash (no Random per frame). */
    private static int hash(long x){x=(x^(x>>>33))*0xff51afd7ed558ccdL;x^=x>>>33;return (int)x&0x7fffffff;}

    // ---- the still parts, drawn once ----
    @Override void trim(){super.trim();face=recycle(face);bar=recycle(bar);faceKey="";}
    /** The lit bar: cyan up to the shift target, magenta past it, each segment with a soft glow. */
    private Bitmap buildBar(){
        Bitmap b=bitmap(800,(int)(BAR_B+12));Canvas c=new Canvas(b);c.translate(6-BAR_L,6-BAR_T);litBar(c,SEGS);
        return b;
    }
    private void litBar(Canvas c,int n){
        int sh=shiftSeg();
        for(int i=0;i<n;i++){float l=BAR_L+i*(segW+SEG_GAP);int col=i>=sh?over:shade==null?a1:PowerBand.lit(shade,segRpm(i),a1,dim);
            fill(c,l-2,BAR_T-3,l+segW+2,BAR_B+3,(col&0xffffff)|0x26000000);fill(c,l,BAR_T,l+segW,BAR_B,col);}
    }
    /** Neon line: a faint wide stroke under a thin bright one. */
    private void neon(Canvas c,float x1,float y1,float x2,float y2,int color){
        line(c,x1,y1,x2,y2,6,(color&0xffffff)|0x30000000);line(c,x1,y1,x2,y2,1.8f,color);
    }
    /** Four thin corner brackets round a box. */
    private void brackets(Canvas c,float l,float t,float r,float b,float len,int color){
        neon(c,l,t,l+len,t,color);neon(c,l,t,l,t+len,color);neon(c,r-len,t,r,t,color);neon(c,r,t,r,t+len,color);
        neon(c,l,b,l+len,b,color);neon(c,l,b-len,l,b,color);neon(c,r-len,b,r,b,color);neon(c,r,b-len,r,b,color);
    }
    @Override protected void stillPart(Canvas c){c.save();c.translate(0,52);paintFace(c);c.restore();}
    private final java.util.Random rnd=new java.util.Random();
    private void paintFace(Canvas c){
        // night sky fading into the background, dark towers on the horizon (no lit windows)
        for(int y=0;y<(int)HORIZON;y+=4)fill(c,0,y,right,y+4,sky(y));
        if(style==1)night(c);
        rnd.setSeed(2077);float x=0;
        while(x<right){float w=30+rnd.nextInt(50),h=14+rnd.nextInt(46);int tc=mix(towA,towB,rnd.nextFloat());
            fill(c,x,HORIZON-h,x+w,HORIZON,tc);x+=w+rnd.nextInt(14);}
        // floor: a faint perspective grid running to the horizon
        fill(c,0,HORIZON,right,428,floor);
        for(int k=1;k<=7;k++){float y=HORIZON+(428-HORIZON)*(float)Math.pow(k/7f,1.8);line(c,0,y,right,y,1,gridH);}
        float mid=right/2,sp=right/800;for(int k=-9;k<=9;k++)line(c,mid+k*14*sp,HORIZON,mid+k*120*sp,428,1,gridV);
        neon(c,0,HORIZON,right,HORIZON,hor);
        // scanlines over the whole face, very light
        for(int y=0;y<428;y+=3)fill(c,0,y,right,y+1,0x10000000);
        // rpm bar sockets and scale, the shift target marked
        for(int i=0;i<SEGS;i++){float l=BAR_L+i*(segW+SEG_GAP);fill(c,l,BAR_T,l+segW,BAR_B,shade==null||i>=shiftSeg()?dim:PowerBand.unlit(shade,segRpm(i),dim,a1));}
        for(int k=0;k<=prof.maxRpm;k+=1000){float xx=BAR_L+(barR-BAR_L)*k/prof.maxRpm;mono(c,String.valueOf(k/1000),Math.min(barR-6,Math.max(BAR_L+6,xx)),BAR_B+18,big(12,.01f),mut,Paint.Align.CENTER);}
        float st=BAR_L+(barR-BAR_L)*clamp(shiftTarget/prof.maxRpm,0,1);neon(c,st,BAR_T-6,st,BAR_B+4,YEL);
        mono(c,"RPM",BAR_L+big(96,.15f),92,big(12,.01f),mut,Paint.Align.LEFT);
        // gear and speed in corner brackets
        brackets(c,40,128,gearR,290,18,a2);mono(c,"GEAR",(40+gearR)/2,310,big(13,.012f),mut,Paint.Align.CENTER);
        brackets(c,speedL,118,speedR,290,22,a1);mono(c,"KM/H",(speedL+speedR)/2,310,big(14,.012f),a1,Paint.Align.CENTER);
        // the bottom row's boxes: dark glass over the grid, a thin cyan top edge
        for(int i=0;i<TILE_LABEL.length;i++){float l=tileL(i);fill(c,l,TILE_T,l+tileW(),TILE_B,tileBg);neon(c,l,TILE_T,l+tileW(),TILE_T,i==1?a2:a1);
            mono(c,TILE_LABEL[i],l+12,TILE_T+22,big(13,.012f),lbl,Paint.Align.LEFT);}
        // readout labels
        for(int i=0;i<4;i++)mono(c,ROW_LABEL[i],readL,120+i*48,big(14,.015f),lbl,Paint.Align.LEFT);   // brighter than MUT: over the dark sky 12 px MUT barely read
    }
    private static final String[] ROW_LABEL={"BOOST  bar","WATER  °C","OIL  °C","THROTTLE  %"};
    private int sky(float y){return mix(skyTop,skyBot,Math.min(1,y/HORIZON*skyK));}
    /** 미드나잇: stars (dim, a few brighter) above the towers, a crescent moon right of the speed box. */
    private void night(Canvas c){
        java.util.Random r=rnd;r.setSeed(31);int star=th(0xffcfdcff,0xff5ce1ff);
        for(int i=0;i<90;i++){float x=r.nextFloat()*right,y=44+r.nextFloat()*(HORIZON-120),a=.25f+.75f*r.nextFloat()*r.nextFloat();
            dot(c,x,y,a>.7f?1.4f:.9f,mix(sky(y),star,a));}
        float mx=speedR+36,my=84;dot(c,mx,my,16,star);dot(c,mx+7,my-5,14,sky(my-5));dot(c,mx,my,24,(star&0xffffff)|0x14000000);   // glow last: over the cut too
    }
}
