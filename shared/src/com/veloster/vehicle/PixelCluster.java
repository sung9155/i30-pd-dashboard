package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Locale;

/**
 * 8-bit game in two views of a pixel i30 N (PD) in the chosen CarPaint: the side view (traced from Hyundai's official
 * side photo) drives past a city, the Arcade view (the car from ArcadeCarFrames, turned into the bend) follows from
 * behind down a pseudo-3D road that
 * bends with lateral G. LV = gear, EXP = rpm, hearts = range (100 km each), SCORE = odometer, a coin per second of
 * fuel cut, TURBO = boost. The sky follows the clock (DayPhase: day, twilight, night); the car's lamps follow its
 * own signals at any hour: headlamps and tail lamps the HeadLampLow bit, brake lights the brake, and the turn
 * signals their bits (which blink with the real lamps), shown on the car's lamps only. Scene pixels are 4x4 screen pixels.
 * Drive mode (CLU13): a banner when it changes and its own idle line; ECO pays 2 coins a second of fuel cut and sheds
 * leaves, SPORT sits the body a pixel lower and adds speed lines. Any mode: lifting off hard at high rpm pops a backfire,
 * and any lift above 2500 rpm may flash a short overrun flame or two: timed by the engine sound's big pops when it
 * plays (EngineSynth.flames), by the lift itself when it is off.
 * Static art (both cars per lamp state, skyline and hill strips per sky, hearts, the headlamp beam) is painted once into
 * small bitmaps and stamped; the chase road stays one rectangle per row (about 200), the rest is a few dozen calls.
 * Parked in P (a 6MT: the park brake) with the brake held, the Arcade view counts down into 장애물 피하기 (ArcadeGame): the
 * road runs on its own, cones, drums and barricades stand in three lanes and the steering wheel dodges them; any roll ends it.
 */
final class PixelCluster extends ClusterKit {
    private static final int K=0xff17191d,K2=0xff2a2d33,SV=0xffc9ced4,
        Y=0xffffd84a,W=0xffffffff,AMBER=0xffffb020,N_RED=0xffe0312f;
    /** Body, highlight, dark side and shadow line of the CarPaint in use (paint = its index; -1 before the first frame). */
    private int B,BH,BD,BS,paint=-1;
    // Per DayPhase (day, twilight, night).
    private static final int[][] SKY_SIDE={{0xff4f9ee6,0xff63aaea,0xff79b8ee,0xff90c6f1,0xffa8d4f4,0xffc2e2f6},
        {0xff140b33,0xff1f1250,0xff2e1a68,0xff46247c,0xff6b3487,0xffa24a8a},{0xff04061a,0xff070a22,0xff0b0f2c,0xff101536,0xff151b40,0xff1b2249}};
    private static final int[][] SKY_CHASE={{0xff3f8fe0,0xff4f9ae4,0xff60a6e8,0xff72b2ec,0xff86bef0,0xff9acaf2,0xffb0d6f4,0xffc8e2f6},
        {0xff0f0a2e,0xff170e42,0xff22135a,0xff341a6e,0xff4c2280,0xff6e2c86,0xff954080,0xffc45a72},
        {0xff03050f,0xff050817,0xff080c1f,0xff0b1028,0xff0e1430,0xff121938,0xff161e40,0xff1b2448}};
    // City skyline: 40 buildings repeating, each with its own width, height, roof kit and a fixed window pattern.
    private static final int[] CB_X=new int[40],CB_W=new int[40],CB_H=new int[40],CB_KIT=new int[40];
    private static final int CITY_W;
    static{int x=0;for(int i=0;i<40;i++){int h=(i*7919+13)%97;CB_X[i]=x;CB_W[i]=6+h%8;CB_H[i]=10+(h*31)%23;CB_KIT[i]=h%5==0?1:h%7==1?2:0;x+=CB_W[i]+((h>>2)%2);}CITY_W=x;}
    private static final int[][] CITY_BODY={{0xff6d7f99,0xff5f7190},{0xff2a1a46,0xff24163d},{0xff10142a,0xff0c1022}};
    private static final int[] CITY_LIT={0xffa9bfd6,0xffffc870,0xffffd84a},CITY_DARK={0xffa9bfd6,0xff3a2a55,0xff1a2038};
    private static final int[] FAR_HILL={0xff6f93b8,0xff3a1f5c,0xff151a38},VERGE={0xff3f8a3f,0xff1b3a2a,0xff0e2218},
        MOUNT_FAR={0xff7d9fc6,0xff2b1652,0xff141933},GRASS_A={0xff3f9a44,0xff123d2c,0xff0b2a1d},GRASS_B={0xff368a3b,0xff0e3224,0xff082317};
    /** Side silhouette: Hyundai's side view downsampled to 46 columns, cleaned by hand (front to the right). */
    private static final String[] SIDE={
        "........hhhhhhhhhhhhhhhhh.....................",
        "....KKBBBBKKKKKKKKKKKKKKKBB...................",
        "....KBBBGGKGGGGGGGKKGGGGGGKKB.................",
        "...KBBBGGGKGGGGGGGKKGgggGGGKGBB...............",
        "..BBBBBBBKKKKKKKKKKKKKKKKKKKBBBB..............",
        ".RRRBBBBBBBBBBBBBBBBBBBBBBBBBKKKBBBBBBBB......",
        ".RBBBhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhBBB...",
        ".BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBLLLLB.",
        "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBKKKBB",
        "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBKK",
        "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBKK",
        "DDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDKK",
        "KDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDK",
        "..KKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKrrrrr"};
    private final boolean chase;
    private static final double TAU=Math.PI*2;
    // Caches: side car [brake|left<<1|spin<<2], skyline/hills per sky, hearts, beam; the Arcade car in arcadeCar.
    private final Bitmap[] sideCar=new Bitmap[48],cityStrip=new Bitmap[3],hillStrip=new Bitmap[3],heartBmp=new Bitmap[9];
    private Bitmap beam,highBeam;
    private float pxScale=4,pxTop=52;
    private static final int BD_M=8;private Bitmap backdrop;private Canvas backdropCanvas;
    /** The backdrop (sky to speed lines, ~400 one-pixel rects a frame) goes into a scene-scale bitmap, then one 4x nearest
     *  blit: every rect is snapped to the scene grid, so it is the same picture with one GPU draw instead of ~400 (Arcade drew
     *  36-56 ms a frame in the car, 2026-11-27). 8 scene px of margin each side and 4 below: a crash shake (up to 7 px) shows
     *  what lies past the edges, as before; cleared to transparent, so uncovered margin shows the page under it as before.
     *  Cars, traffic and weather stay on the screen canvas. */
    private Canvas backdropBegin(){
        int m=Math.max(BD_M,Math.max(extL,extR)+1),bw=200+2*m,bh=108+4+extB;
        if(backdrop==null||backdrop.getWidth()!=bw||backdrop.getHeight()!=bh){recycle(backdrop);backdrop=bitmap(bw,bh);backdropCanvas=new Canvas(backdrop);backdropCanvas.translate(m,0);bdM=m;}
        backdrop.eraseColor(0);pxScale=1;pxTop=0;return backdropCanvas;
    }
    private int bdM=BD_M;
    private void backdropEnd(Canvas screen){
        pxScale=4;pxTop=52;
        blit(screen,backdrop,0,0,backdrop.getWidth(),backdrop.getHeight(),-bdM*pxScale,pxTop,(backdrop.getWidth()-bdM)*pxScale,pxTop+backdrop.getHeight()*pxScale);
    }   // Arcade backdrop at scene scale (chaseScene)
    /** The phone (i30 보조화면, Board): the scene at a whole number of screen px per scene px, widened past its 200 x 107 by
     *  these scene px left, right and below so it fills the phone's area edge to edge; the sky, ground, road, stars, strips and
     *  rain reach into them; the HUD's corners go out to the area's (hudX, hudY). The car: all 0 and phone false, the picture as before. */
    static int extL,extR,extB,inL,inR;static boolean phone;   // inL, inR: under a notch or hole at the side, no HUD there
    /** The HUD's left, right and bottom parts out to the phone's edges (owner 12-24), screen px; upright the bottom ones stay on the scene, over the status window. */
    private static float hudL(){return (inL-extL)*4;}
    private static float hudR(){return (extR-inR)*4;}
    private static float hudB(){return extB<40?extB*4:0;}
    /** The body and the phone's widening (the car: the body). */
    @Override void body(Canvas c){c.clipRect(-extL*4,52,800+extR*4,480+extB*4);}
    /** A star; the phone's widening repeats the 200 px sky beside it (a wider spread bunched them up). */
    private void star(Canvas c,int x,int y){for(int k=x-200*((x+extL)/200+1);k<200+extR;k+=200)if(k>=-extL)px(c,k,y,1,1,W);}
    /** The moon or the sun, its right edge at x: how far it moves in where a phone upright cuts the scene's sides (the car: 0). */
    private static int in(int x){return Math.min(0,194+extR-x);}
    /** A band across the whole scene (sky, ground, road), into the phone's widening too. */
    private void wpx(Canvas c,float y,float h,int color){px(c,-extL,y,200+extL+extR,h,color);}
    /** The phone: whole-px rects (no soft edges where a HUD rect lands on half a screen px); the car as before. */
    @Override protected void fill(Canvas c,float l,float t,float rr,float b,int color){
        if(!phone){super.fill(c,l,t,rr,b,color);return;}
        p.setAntiAlias(false);super.fill(c,l,t,rr,b,color);p.setAntiAlias(true);}
    @Override protected void outline(Canvas c,float l,float t,float rr,float b,float rad,float width,int color){
        if(!phone){super.outline(c,l,t,rr,b,rad,width,color);return;}
        p.setAntiAlias(false);super.outline(c,l,t,rr,b,rad,width,color);p.setAntiAlias(true);}
    private interface Art{void paint(Canvas c);}
    /** Paints art once into a bitmap at 1 pixel per scene pixel. */
    private Bitmap bake(int w,int h,Art a){Bitmap b=bitmap(w,h);float s=pxScale,t=pxTop;pxScale=1;pxTop=0;a.paint(new Canvas(b));pxScale=s;pxTop=t;return b;}
    /** Stamps a baked bitmap at scene position x,y (4x, no smoothing). */
    // ---- weather (Weather.java): colour swaps, clouds by day, rain and snow ------------------------------------------
    private static final Weather WEATHER=new Weather();   // one tracker for both views, so they agree
    private int wx=Weather.CLEAR,remapWx=-1,remapPh=-1;
    /** Colour pairs (from, to) the weather swaps in px(), or null; baked strips are redone when it changes. */
    private int[] remap,bakedRemap;
    private static final int[] SKY_DAY={0xff3f8fe0,0xff4f9ae4,0xff60a6e8,0xff72b2ec,0xff86bef0,0xff9acaf2,0xffb0d6f4,0xffc8e2f6},
        SIDE_DAY={0xff4f9ee6,0xff63aaea,0xff79b8ee,0xff90c6f1,0xffa8d4f4,0xffc2e2f6},
        SKY_GREY={0xff8994a2,0xff929caa,0xff9ba5b1,0xffa4adb8,0xffadb5bf,0xffb6bdc6,0xffbfc5cd,0xffc8cdd4},
        SKY_RAIN={0xff5b6470,0xff626b77,0xff69727e,0xff707985,0xff77808c,0xff7e8793,0xff858e9a,0xff8c95a1},
        SKY_SNOW={0xffb9c2cc,0xffc1c9d2,0xffc9d0d8,0xffd0d6dd,0xffd7dce2,0xffdee2e7,0xffe5e8ec,0xffeceef1},
        SKY_BLEAK={0xff6f9ccc,0xff7ba5d0,0xff88aed4,0xff95b7d8,0xffa3c1dc,0xffb1cbe0,0xffbfd4e4,0xffcddde8};
    private static final int[] SIDE_FROM={0,1,3,4,6,7};   // which of the eight chase bands each side band takes
    /** The swaps for weather w under sky phase ph. */
    private static int[] remapFor(int w,int ph){
        if(w==Weather.CLEAR)return null;
        java.util.ArrayList<Integer> m=new java.util.ArrayList<>();
        int ground=Weather.ground(w);boolean day=ph==DayPhase.DAY;
        if(day){
            int[] sky=w==Weather.RAIN||w==Weather.STORM?SKY_RAIN:w==Weather.SNOW?SKY_SNOW:Weather.overcast(w)?SKY_GREY:w==Weather.BLEAK?SKY_BLEAK:null;
            if(sky!=null){for(int i=0;i<8;i++){m.add(SKY_DAY[i]);m.add(sky[i]);}for(int i=0;i<6;i++){m.add(SIDE_DAY[i]);m.add(sky[SIDE_FROM[i]]);}}
            int a=0,b=0;   // grass bands A and B (and the side view's verge, as A)
            if(ground==Weather.SNOWY){a=0xffe9edf2;b=0xffd6dde5;}else if(ground==Weather.DRY){a=0xff8a7d4c;b=0xff7d7044;}
            else if(ground==Weather.WET){a=0xff307037;b=0xff2a6631;}else if(Weather.overcast(w)){a=0xff37853f;b=0xff30793a;}
            if(a!=0){m.add(GRASS_A[0]);m.add(a);m.add(GRASS_B[0]);m.add(b);m.add(VERGE[0]);m.add(a);}
            int hf=0,hc=0;   // far hills (side, chase)
            if(w==Weather.SNOW||ground==Weather.SNOWY){hf=0xffc9d0d8;hc=0xffd0d6dd;}else if(ground==Weather.WET){hf=0xff646d7a;hc=0xff6b7481;}
            else if(Weather.overcast(w)){hf=0xff8f9aa8;hc=0xff98a2ae;}else if(ground==Weather.DRY){hf=0xff8aa3bc;hc=0xff96aec4;}
            if(hf!=0){m.add(FAR_HILL[0]);m.add(hf);m.add(MOUNT_FAR[0]);m.add(hc);}
            if(ground==Weather.WET){int[][] city={{0xff6d7f99,0xff58657a},{0xff5f7190,0xff4d5a70},{0xff8ea6c0,0xff6f7e93},{0xffa9bfd6,0xff8494a8}};
                for(int[] k:city){m.add(k[0]);m.add(k[1]);}}
        }else{   // twilight and night keep their skies; only the ground changes
            int i=ph==DayPhase.TWILIGHT?1:2;
            if(ground==Weather.SNOWY){int a=i==1?0xff8a90a8:0xff5a6274,b=i==1?0xff7a8098:0xff4e5666;m.add(GRASS_A[i]);m.add(a);m.add(GRASS_B[i]);m.add(b);m.add(VERGE[i]);m.add(a);}
            else if(ground==Weather.DRY){int a=i==1?0xff3a3424:0xff2a2619,b=i==1?0xff332e20:0xff241f15;m.add(GRASS_A[i]);m.add(a);m.add(GRASS_B[i]);m.add(b);m.add(VERGE[i]);m.add(a);}
        }
        if(ground==Weather.WET){m.add(0xff3b3b48);m.add(0xff30303b);m.add(0xff363642);m.add(0xff2c2c36);m.add(0xff2b2b36);m.add(0xff23232c);}   // wet asphalt
        if(m.isEmpty())return null;
        int[] out=new int[m.size()];for(int i=0;i<out.length;i++)out[i]=m.get(i);return out;
    }
    /** Clouds by day when overcast, behind the hills and skyline; drift is in scene pixels. */
    private static final String[] CLOUD={".....oooo.........","...oooooooo..ooo..",".ooooooooooooooooo.","oooooooooooooooooooo",".dddddddddddddddddd."};
    private void clouds(Canvas c,float drift){
        if(phase!=DayPhase.DAY||!Weather.overcast(wx))return;
        boolean wet=wx==Weather.RAIN||wx==Weather.STORM;
        int lite=wet?0xff8a929d:wx==Weather.SNOW?0xffeef0f3:0xffcfd4db,dark=wet?0xff4f5762:wx==Weather.SNOW?0xffc3cad3:0xffa7afb9;
        int[][] at=wet?new int[][]{{57,0},{77,4},{99,1},{121,5},{143,0},{175,3}}:new int[][]{{67,3},{103,0},{133,6},{8,2}};
        int pw=220+extL+extR;   // the phone's wider scene: clouds over it too
        for(int[] k:at){int x0=(int)(((k[0]+drift)%pw+pw)%pw)-20-extL;
            for(int r=0;r<CLOUD.length;r++){String row=CLOUD[r];int run=-1;
                for(int i=0;i<=row.length();i++){boolean on=i<row.length()&&row.charAt(i)!='.';   // runs, so a row is a few rects
                    if(on&&run<0)run=i;if(!on&&run>=0){px(c,x0+run,k[1]+r,i-run,1,row.charAt(run)=='d'?dark:lite);run=-1;}}}}
    }
    /** Spray off the tyres on a wet road above walking pace: a flickering dither, bigger in a storm (two spots, width w). */
    private void spray(Canvas c,float x1,float y1,float x2,float y2,int w){
        float sp=v(7);if(Weather.ground(wx)!=Weather.WET||Float.isNaN(sp)||sp<20)return;
        int k=(int)(now/70%2),h=wx==Weather.STORM?5:3,ww=wx==Weather.STORM?w+3:w;
        dither(c,x1-k,y1+k,ww,h,0xffa7b1bf);if(x2!=x1)dither(c,x2+k,y2+k,ww,h,0xffa7b1bf);}
    /** Rain and snow: solid scene pixels that fall, rain splashing where it lands (from groundTop down). */
    private final java.util.Random rnd=new java.util.Random(7);
    private final float[] dropX=new float[140],dropY=new float[140],dropG=new float[140],dropT=new float[140];
    private int dropN,dropKind=Weather.CLEAR;
    private void precip(Canvas c,float dt,int groundTop){
        int kind=Weather.fall(wx);float x0=-extL,sw=200+extL+extR;   // the phone: across its wider scene
        if(kind!=dropKind){dropKind=kind;dropN=kind==Weather.STORM?140:kind==Weather.RAIN?60:kind==Weather.SNOW?75:0;
            for(int i=0;i<dropN;i++){dropX[i]=x0+rnd.nextFloat()*sw;dropY[i]=rnd.nextFloat()*107;dropG[i]=groundTop+rnd.nextFloat()*(107+extB-groundTop);dropT[i]=0;}}
        boolean snow=kind==Weather.SNOW,storm=kind==Weather.STORM,side=!chase;float v=storm?80:60,vx=v*0.5f;   // side view: the rain blows back past the car
        float sp=v(7),speedK=Float.isNaN(sp)?0:sp/60f;
        for(int i=0;i<dropN;i++){
            if(snow){dropY[i]+=dt*6;dropT[i]+=dt*3;dropX[i]+=(float)Math.sin(dropT[i])*dt*4;if(dropY[i]>107+extB){dropY[i]=-1;dropX[i]=x0+rnd.nextFloat()*sw;}
                px(c,dropX[i],dropY[i],1,1,W);continue;}
            if(dropT[i]>0){dropT[i]-=dt;px(c,dropX[i]-1,dropG[i],2,1,0xff7d8798);   // splash: a dark ripple on the wet road, not a road mark
                if(dropT[i]<=0){dropY[i]=-4;dropX[i]=x0+rnd.nextFloat()*sw;}continue;}
            // chase view: driving into the rain, the drops fly out from the middle the further out they are
            float sx=side?-vx:(dropX[i]-100)*0.9f*Math.min(1,speedK);
            dropY[i]+=dt*v;dropX[i]+=dt*sx;
            if(dropX[i]<x0||dropX[i]>=x0+sw){if(side)dropX[i]+=dropX[i]<x0?sw:-sw;else{dropX[i]=x0+rnd.nextFloat()*sw;dropY[i]=-4;}}   // chase: a new drop at the top
            if(dropY[i]>=dropG[i]){dropT[i]=0.1f;continue;}
            int col=storm?0xffd2dde7:0xffb4c4d4,n=storm?4:3;   // lighter than the rainy skyline, so the drops show in front of it
            float len=(float)Math.hypot(sx,v),ux=sx/len,uy=v/len;   // a streak along its own motion, one scene pixel per step,
            int runX=Math.round(dropX[i]),runY=Math.round(dropY[i]),runH=0;   // pixels in the same column merged into one rect
            for(int j=0;j<n;j++){int qx=Math.round(dropX[i]-ux*j),qy=Math.round(dropY[i]-uy*j);
                if(qx==runX&&(runH==0||qy==runY-runH)){runH++;continue;}
                px(c,runX,runY-runH+1,1,runH,col);runX=qx;runY=qy;runH=1;}
            px(c,runX,runY-runH+1,1,runH,col);
        }
    }
    private void put(Canvas c,Bitmap b,float x,float y){int xi=Math.round(x),yi=Math.round(y);blit(c,b,0,0,b.getWidth(),b.getHeight(),xi*pxScale,pxTop+yi*pxScale,(xi+b.getWidth())*pxScale,pxTop+(yi+b.getHeight())*pxScale);}
    /** Repeats a horizontal strip across the 200-pixel scene, scrolled by off. */
    private void strip(Canvas c,Bitmap b,float off,float y){int w=b.getWidth();float o=((off%w)+w)%w;for(float x=-o-(extL+w-1)/w*w;x<200+extR;x+=w)put(c,b,x,y);}
    private int phase;
    /** The car's lamps from CGW1, independent of the sky: low beam (HeadLampLow), tail/position (미등), high beam (상향). */
    private boolean lamps,tail,high;
    private float scroll,curve,bgX,coinSec,bumpE,frameDt;
    private final RoadJolt jolt=new RoadJolt();
    private int coins;
    private long last,shiftAt=Long.MIN_VALUE/2,modeAt=Long.MIN_VALUE/2,pedHiAt=Long.MIN_VALUE/2,fireAt=Long.MIN_VALUE/2,popAt=Long.MIN_VALUE/2,seenFlame,liftAt=Long.MIN_VALUE/2,nextPop;
    private int liftPops;private boolean liftArmed;
    /** CLU13 drive mode (0 NORMAL, 1 SPORT, 3 ECO, -1 unknown) and the last known one, for the change banner. */
    private int mode=-1,lastMode=-1;
    private static final int SPORT=1,ECO=3;
    private String lastGear="";

    PixelCluster(boolean chase){this.chase=chase;}
    /** 앞차 피하기 (Arcade view only); parkedNow: speed 0 in P / park brake this frame (the HUD's hint). */
    final ArcadeGame game=new ArcadeGame(7);
    private boolean parkedNow;
    /** The game's obstacles (ArcadeGame kinds): a cone, a drum, a barricade, in pixel art at half the car art's resolution
     *  (one art pixel = two of the car's), baked once. */
    private static final String[] CONE_ART={"....oo....","....oo....","...oOOO...","...wWWW...","...wWWW...","..oOOOOO..","..oOOOOO..","..wWWWWW..","..wWWWWW..",
        ".oOOOOOOO.",".oOOOOOOO.","KKKKKKKKKK","KKKKKKKKKK"};
    private static final String[] DRUM_ART={".KKKKKKKKKKK.","oOOOOOOOOOOOO","oOOOhOOOOOOOO","oOOOhOOOOOOOO","wWWWWWWWWWWWW","wWWWWWWWWWWWW","oOOOhOOOOOOOO","oOOOhOOOOOOOO",
        "oOOOhOOOOOOOO","wWWWWWWWWWWWW","wWWWWWWWWWWWW","oOOOhOOOOOOOO","oOOOhOOOOOOOO","oOOOOOOOOOOOO",".KKKKKKKKKKK.",".KKKKKKKKKKK."};
    private static final int BAR_W=34,BAR_H=20;
    private final Bitmap[] trafficCar=new Bitmap[ArcadeGame.KINDS];
    /** Chase car's sideways offset in lo-res pixels (+ right), eased toward the steering. */
    private float sway;

    /** A rectangle of scene pixels, snapped to the grid: edges round to whole pixels, and anything with size keeps at least one. */
    private void px(Canvas c,float x,float y,float w,float h,int color){
        if(remap!=null)for(int i=0;i<remap.length;i+=2)if(remap[i]==color){color=remap[i+1];break;}
        int x0=Math.round(x),y0=Math.round(y),x1=Math.round(x+w),y1=Math.round(y+h);if(w>0&&x1==x0)x1++;if(h>0&&y1==y0)y1++;
        fill(c,x0*pxScale,pxTop+y0*pxScale,x1*pxScale,pxTop+y1*pxScale,color);}
    /** Half the scene pixels of a rectangle, in a checkerboard fixed to the grid: the 8-bit way to show light or haze. */
    private void dither(Canvas c,float x,float y,float w,float h,int color){
        int x0=Math.round(x),y0=Math.round(y),x1=Math.round(x+w),y1=Math.round(y+h);if(x1<=x0||y1<=y0)return;
        if(pxScale==1){for(int yy=y0;yy<y1;yy++)for(int xx=x0+((x0+yy)&1);xx<x1;xx+=2)px(c,xx,yy,1,1,color);return;}   // baking: pixel by pixel
        final int ww=x1-x0,hh=y1-y0,odd=(x0+y0)&1,col=color;   // on screen: one stamp of a baked pattern instead of a rect per pixel
        String key=ww+"x"+hh+"/"+odd+"/"+col;Bitmap b=ditherCache.get(key);
        if(b==null){b=bake(ww,hh,new Art(){public void paint(Canvas d){for(int yy=0;yy<hh;yy++)for(int xx=(odd+yy)&1;xx<ww;xx+=2)px(d,xx,yy,1,1,col);}});ditherCache.put(key,b);}
        put(c,b,x0,y0);}
    /** Dither stamps by size, grid parity and colour: a few lamp glows and spray sizes, so it stays small. */
    private final java.util.HashMap<String,Bitmap> ditherCache=new java.util.HashMap<>();
    /** 4 x 4 ordered-dither thresholds (0..15), for light that thins out with distance in baked art. */
    private static final int[] BAYER={0,8,2,10,12,4,14,6,3,11,1,9,15,7,13,5};
    private void run(Canvas c,int color,float ox,float oy,int y,int x1,int x2){px(c,ox+x1,oy+y,x2-x1+1,1,color);}

    /** Crash effect timings (ms): the scene jolts, the screen flashes, the car blinks (the game's 1.2 s of no further hits), the
     *  obstacle flies off. */
    private static final long SHAKE_MS=350,FLASH_MS=70,BLINK_MS=900,FLY_MS=600;
    @Override protected void draw(Canvas c){
        if(paint!=CarPaint.index()){paint=CarPaint.index();int[] b=CarPaint.body();B=b[0];BH=b[1];BD=b[2];BS=b[3];recycle(sideCar);recycle(arcadeCar);}
        float v=v(7),rpm=v(0),boost=v(Telemetry.BOOST),fuel=v(Telemetry.FUEL_RATE),lat=v(11),lon=v(12);
        float dt=last==0||now-last>2000?0:(now-last)/1000f;last=now;frameDt=dt;
        Calendar cal=wallClock();
        phase=DayPhase.of(cal.get(Calendar.MONTH)+1,cal.get(Calendar.HOUR_OF_DAY)*60+cal.get(Calendar.MINUTE));lamps=v(Telemetry.HEAD_LAMP)>0;tail=v(Telemetry.TAIL_LAMP)>0;high=v(Telemetry.HIGH_BEAM)>0;
        wx=WEATHER.update(now,v(Telemetry.WIPER),v(Telemetry.AMBIENT),lamps,phase==DayPhase.DAY);
        if(wx!=remapWx||phase!=remapPh){remapWx=wx;remapPh=phase;remap=remapFor(wx,phase);}
        if(!Arrays.equals(remap,bakedRemap)){bakedRemap=remap;recycle(cityStrip);recycle(cityChase);recycle(hillStrip);}
        float vk=Float.isNaN(v)?0:v,la=Float.isNaN(lat)?0:lat;
        float dm=v(Telemetry.DRIVE_MODE);mode=Float.isNaN(dm)?-1:(int)dm;
        if(mode>=0&&mode!=lastMode){if(lastMode>=0)modeAt=now;lastMode=mode;}
        if(!Float.isNaN(fuel)&&fuel==0&&vk>0){coinSec+=dt;while(coinSec>=1){coinSec-=1;coins+=mode==ECO?2:1;}}
        float ped=v(9);   // backfire: the pedal let go from 40 %+ within 0.7 s while the engine is above 3000 rpm
        if(!Float.isNaN(ped)){if(ped>=40)pedHiAt=now;else if(ped<10&&now-pedHiAt<700&&!Float.isNaN(rpm)&&rpm>3000){fireAt=now;pedHiAt=Long.MIN_VALUE/2;}}
        long fa=EngineSynth.flameAt;if(fa!=seenFlame&&now>=fa){seenFlame=fa;if(now-fa<300)popAt=now;}   // a big overrun pop of the engine sound: a short flame
        // Without the engine sound: a lift from 20 %+ to under 5 % above 2500 rpm gives one short flame 0.15-0.5 s later and,
        // a third of the time, a second one 0.5-0.9 s after that, all inside 1.3 s (about what the stock exhaust's sound does).
        if(!EngineSynth.voiced&&!Float.isNaN(ped)){
            if(ped>=20)liftArmed=true;
            else if(ped<5&&liftArmed){liftArmed=false;if(!Float.isNaN(rpm)&&rpm>2500){liftAt=now;liftPops=0;nextPop=now+150+(long)(Math.random()*350);}}
            if(now-liftAt<1300&&liftPops<2&&now>=nextPop){popAt=now;liftPops++;nextPop=Math.random()<.35?now+500+(long)(Math.random()*400):Long.MAX_VALUE;}
        }
        String g=gear();if(!g.equals(lastGear)){if(!lastGear.isEmpty()&&!"—".equals(lastGear)&&!"—".equals(g))shiftAt=now;lastGear=g;}   // "—" (no data) is no gear: the first reading, or losing the signal, is not a shift
        boolean brake=v(10)>5,left=v(Telemetry.TURN_LEFT)>0,right=v(Telemetry.TURN_RIGHT)>0;   // the bits blink with the real lamps
        if(chase){
            float steer=v(Telemetry.STEERING);
            parkedNow=!Float.isNaN(v)&&v<1&&("P".equals(g)||prof.trans==VehicleProfile.Trans.MT&&v(Telemetry.PARK_BRAKE)>0);
            game.update(now,dt,parkedNow,Telemetry.braking(v(Telemetry.BRAKE_SWITCH),v(10)),v(10),steer);   // v(): the shown angle, right positive
            if(game.on()){scroll=game.pos;curve+=(game.curve*1.3f-curve)*Math.min(1,dt*2.2f);bgX+=curve*game.kmh()*dt*0.05f;}   // the game's road: it bends by itself, the skyline turns only with it
            else{scroll+=vk*dt*0.06f;
            float turn=Float.isNaN(steer)?0:Math.max(-1.3f,Math.min(1.3f,-steer/110f));   // the road bends with the steering wheel (steer left -> road curves left), not lateral G
            curve+=(-turn*1.7f-curve)*Math.min(1,dt*2.2f);bgX+=curve*vk*dt*0.05f;}
            // The car leans a few pixels toward the steering: enough to see it respond, never enough to distract. The
            // first 2 deg are the SAS wobble straight ahead; past ~30 deg it stays at 6 px.
            float sv=Float.isNaN(steer)?0:steer,dz=sv>0?Math.max(0,sv-2):Math.min(0,sv+2);
            sway+=(6*(float)Math.tanh(dz/12f)-sway)*Math.min(1,dt*4);
            float lo=Float.isNaN(lon)?0:lon;
            // A road jolt (a G spike no shift, pedal, brake or steering explains) bounces the car and camera, then settles;
            // braking and shifts still show only as the horizon and lean.
            bumpE=bumpE*Math.max(0f,1-dt*3.5f)+jolt.update(now,lat,lon,v(9),v(10),steer,v(8))*15f;
            float bump=Math.min(4f,bumpE)*(float)Math.sin(now/38.0);
            long hit=now-game.hitAt;boolean shake=game.on()&&hit>=0&&hit<SHAKE_MS;
            if(shake){float a=7*(1-hit/(float)SHAKE_MS);c.save();c.translate(Math.round(a*(float)Math.sin(hit/16.0))*4,Math.round(a*0.5f*(float)Math.cos(hit/21.0))*4);}   // the crash: the scene jolts, in whole scene pixels
            chaseScene(c,curve/1.7f,lo,bump,brake,left,right,boost,rpm);   // the eased bend: road and car turn together
            if(shake)c.restore();
            if(game.on()&&hit>=0&&hit<FLASH_MS)fill(c,-extL*4,52,800+extR*4,480+extB*4,0xd8ffffff);   // and the screen flashes white for a moment
        }
        else{scroll+=vk*dt*1.4f;sideScene(c,vk,brake,left,boost,rpm);}
        hud(c,g,rpm,boost,v);
        if(upright())stats(c,g,rpm,boost,v);
        musicNotes(c,vk);
        if(musicPanel()&&!upright()){c.save();c.translate(hudR(),0);drawMusic(c);c.restore();}
    }
    // ---- Music box (both views): cover, state, title, artist, progress, previous / play-pause / next. Narrow and tall on the
    // right (Arcade: under the banner row; 8-bit: below the speed); the 8-bit view with a cover widens it to a 312 x 122 box.
    // Without a cover the box closes up around the text. ----
    private boolean musicPanel(){return music!=null&&music.title!=null&&music.title.length()>0;}
    /** Both views show the track themselves, so the generic track-change bar and the corner cover button stay off. */
    @Override boolean showsMusic(){return musicPanel();}
    @Override boolean ownsMediaToggle(){return musicPanel();}
    private boolean mpWide(){return !chase&&artwork!=null;}
    private float mpL(){return mpWide()?468:580;}
    private float mpT(){return mpWide()?222:chase?204:228;}
    private float mpW(){return mpWide()?312:200;}
    private float mpOff(){return artwork!=null?-10:-42;}                     // narrow box: rows rise when there is no cover
    private float mpH(){return mpWide()?122:176+mpOff();}
    /** The three keys: left edge of key i, key width, top and bottom. Upright on the phone: at the right of the track's own window (track). */
    private float keyX(int i){return upright()?800+extR*4-190+i*52:mpWide()?mpL()+12+i*99:mpL()+10+i*62;}
    private float keyW(){return upright()?48:mpWide()?90:56;}
    private float keyT(){return upright()?480+extB*4-94:mpT()+(mpWide()?82:132+mpOff());}
    private float keyB(){return upright()?480+extB*4-50:mpT()+(mpWide()?112:166+mpOff());}
    private long mpPressAt;private int mpPress=9;private String mpTrack="";private long mpSince;
    private void drawMusic(Canvas c){
        boolean pl=music.playState==1,art=artwork!=null,wide=mpWide();int ac=pl?0xff4ad66d:0xff9a9aaa;
        float l=mpL(),t=mpT(),r=l+mpW(),o=mpOff();
        String trk=music.title+"|"+music.artist;if(!trk.equals(mpTrack)){mpTrack=trk;mpSince=now;}   // a new track starts at its first letter
        fill(c,l,t,r,t+mpH(),0xff000000);outline(c,l+2,t+2,r-2,t+mpH()-2,0,2,W);
        String tm=null;
        if(music.hasProgress()){long ps=Math.min(music.durationMs,music.positionMs+(pl?music.timeAgeMs:0))/1000,ds=music.durationMs/1000;
            tm=Fmt.f("%d:%02d",ps/60,ps%60)+" / "+Fmt.f("%d:%02d",ds/60,ds%60);}
        float tx,tw,ty,ay,mx,my,by0;   // text column: left, width, title / artist / time baselines, progress bar top
        if(wide){   // cover left, text beside it, keys across the bottom
            fill(c,l+10,t+10,l+74,t+74,0xff1c303b);blit(c,artwork,0,0,artwork.getWidth(),artwork.getHeight(),l+10,t+10,l+74,t+74);
            tx=l+84;tw=r-12-tx;ty=t+28;ay=t+46;mx=tx;my=t+63;by0=t+70;
        }else if(art){   // Arcade, tall: cover with the time beside it, then title, artist, bar
            fill(c,l+10,t+10,l+66,t+66,0xff1c303b);blit(c,artwork,0,0,artwork.getWidth(),artwork.getHeight(),l+10,t+10,l+66,t+66);
            tx=l+10;tw=mpW()-20;ty=t+84;ay=t+100;mx=l+76;my=t+42;by0=t+108;
        }else{
            tx=l+10;tw=mpW()-20;ty=t+72+o;ay=t+90+o;mx=tx;my=t+108+o;by0=t+118+o;
        }
        if(tm!=null)text(c,tm,mx,my,11,0xff9a9aaa,Paint.Align.LEFT,Typeface.DEFAULT);   // small elapsed / total over the bar
        float sy=Math.max(0,now-mpSince-1500)/1000f;   // scrolling waits 1.5 s at the start of a track
        flow(c,music.title,tx,ty,tw,16,W,Typeface.DEFAULT_BOLD,sy*40);
        if(music.artist!=null&&music.artist.length()>0)flow(c,music.artist,tx,ay,tw,12,0xff9a9aaa,Typeface.DEFAULT,sy*34);
        fill(c,tx,by0,tx+tw,by0+6,0xff2a2a3a);
        if(music.hasProgress())fill(c,tx,by0,tx+tw*clamp(music.progress(),0,1),by0+6,ac);
        keys(c,pl,ac);
    }
    private void keys(Canvas c,boolean pl,int ac){
        String[] lab={"◀◀",pl?"❚❚":"▶","▶▶"};
        int n=MediaState.keys(music);
        for(int i=0;i<n;i++){float[] e=key(n,i);float x=e[0],w=e[1]-e[0],kt=keyT(),kb=keyB();int cmd=MediaState.keyCmd(n,i);boolean hot=mpPress==cmd&&now-mpPressAt<220;
            int edge=hot?Y:cmd==0?ac:0xff7a7a8a;
            fill(c,x,kt,x+w,kb,hot?Y:0xff000000);outline(c,x+1,kt+1,x+w-1,kb-1,0,2,edge);
            bold(c,lab[cmd+1],x+w/2,(kt+kb)/2+6,15,hot?0xff000000:cmd==0?ac:W,Paint.Align.CENTER);}
    }
    /** One line inside width w; wider than that it scrolls by off pixels, looping with a gap. */
    private void flow(Canvas c,String str,float x,float y,float w,float size,int color,Typeface face,float off){
        float tw=width(str,size,face);
        if(tw<=w){text(c,str,x,y,size,color,Paint.Align.LEFT,face);return;}
        float gap=48,period=tw+gap,o=off%period;
        c.save();c.clipRect(x,y-size-2,x+w,y+size*0.35f);
        text(c,str,x-o,y,size,color,Paint.Align.LEFT,face);text(c,str,x-o+period,y,size,color,Paint.Align.LEFT,face);
        c.restore();
    }
    /** Previous / play-pause / next drive the media (VehicleDash reads CassetteCluster's key command). */
    @Override void taps(Taps t){if(!musicPanel())return;String[] k={"previous (sound: no test)","play / pause (sound: no test)","next (sound: no test)"};
        int n=MediaState.keys(music);float at=upright()?0:hudR();   // the phone's wider scene: the box at its edge
        for(int i=0;i<n;i++){int c=MediaState.keyCmd(n,i)+1;float[] e=key(n,i);t.add("8bit.key"+c,k[c],"",e[0]-3+at,keyT()-6,e[1]+3+at,keyB()+6,Taps.TAP);}}
    /** A key pressed on the phone (sent to the car): lit as on the car. */
    void press(int cmd){mpPress=cmd;mpPressAt=now;}
    /** Key i of the n the track's source takes (MediaState.keys): the two centred where ▶/❚❚ is not drawn. */
    private float[] key(int n,int i){float w=keyW();float[] l={keyX(0),keyX(1),keyX(2)},r={l[0]+w,l[1]+w,l[2]+w};return MediaState.keyX(l,r,n,i);}
    @Override boolean tap(float x,float y){
        if(!musicPanel()||y<keyT()-6||y>keyB()+6)return false;
        int n=MediaState.keys(music);
        for(int i=0;i<n;i++){float[] e=key(n,i);if(x>=e[0]-3&&x<=e[1]+3){
            int cmd=MediaState.keyCmd(n,i);CassetteCluster.keyCmd=cmd==0?MusicCluster.TOGGLE:cmd;mpPress=cmd;mpPressAt=now;return true;}}   // ▶/❚❚: the toggle as the 음악 screen's (the media keycodes 126 / 127 reach no source, item 253)
        return false;
    }
    /** Pixel music notes drifting up while a track plays, like sound out of the car. */
    /** Notes stream out of the car: born as a dot, growing as they drift, and swept backwards faster the quicker it goes. */
    private void musicNotes(Canvas c,float vk){
        if(music==null||music.playState!=1)return;
        float back=5+Math.min(11,Math.abs(vk)*0.16f);   // backward drift (px/s), rises with speed but capped so notes stay readable
        final int N=3;   // few notes, well spaced in time
        for(int i=0;i<N;i++){
            float life=2.4f,ph=now/1000f/life+i*(1f/N);int cyc=(int)ph;float t=ph-cyc;   // one note per loop per voice, staggered
            if(t>0.95f)continue;
            int h=(cyc*131+i*977)&0xffff;float age=t*life,jx=(h&7)-3,jy=((h>>3)&3)-1;
            float s=1+t*7;   // a dot that grows into a full note
            float nx,ny;
            if(chase){boolean rw=((cyc+i)&1)==1;float wx=rw?112:88;   // out of the left and right side windows
                nx=wx+jx+(rw?1:-1)*age*(4+back*0.12f);ny=70+jy-age*(11+back*0.1f);}   // up and out, a diagonal to the side where they show
            else{nx=42+jx-back*age;ny=58+jy-age*18;}                                   // side: rises out of the cabin window, drifting back
            int col=t<0.82f?W:((int)(255*(1-(t-0.82f)/0.14f))<<24)|0xffffff;   // fade as it goes
            note(c,nx,ny,s,col,((h>>8)&1)==0);
        }
    }
    private void note(Canvas c,float x,float y,float s,int col,boolean beamed){
        if(s<2){px(c,x,y,1,1,col);return;}   // a small dot at first
        float th=Math.max(1,s*0.14f);
        px(c,x,y+s*0.6f,s*0.5f,s*0.35f,col);px(c,x+s*0.5f-th,y,th,s*0.8f,col);   // head + stem
        if(beamed){px(c,x+s*0.6f,y+s*0.6f,s*0.5f,s*0.35f,col);px(c,x+s*1.1f-th,y,th,s*0.8f,col);px(c,x+s*0.5f-th,y,s*0.6f+th,th,col);}
        else px(c,x+s*0.5f-th,y,s*0.35f,th,col);   // flag
    }

    // ---- side view ------------------------------------------------------------------------------------------
    private void sideScene(Canvas c,float v,boolean brake,boolean left,float boost,float rpm){
        final Canvas screen=c;c=backdropBegin();   // sky to speed lines: one bitmap, one blit (backdropBegin)
        int[] sky=SKY_SIDE[phase];
        for(int i=0;i<sky.length;i++)wpx(c,i*9,i==sky.length-1?58-i*9:9,sky[i]);   // the last band reaches the verge: no gap between buildings
        boolean clear=!Weather.overcast(wx);
        if(phase==DayPhase.NIGHT&&clear)for(int i=0;i<24;i++){int x=200-(int)((i*37+scroll*0.02f)%200),y=(i*13)%28;if((i+now/500)%5!=0)star(c,x,y);}
        if(!clear)clouds(c,scroll*0.03f);
        else if(phase==DayPhase.NIGHT){int x=120+in(129);px(c,x,8,8,8,0xffffe7a8);px(c,x-1,10,10,4,0xffffe7a8);px(c,x+3,9,4,4,sky[1]);}     // moon
        else if(phase==DayPhase.DAY){int x=115+in(127);px(c,x,16,10,10,0xfffff2a8);px(c,x-2,18,14,6,0xfffff2a8);}                            // sun
        else for(int dy=-9;dy<=0;dy++){float w=(float)Math.sqrt(81-dy*dy);px(c,110+in(119)-w,33+dy,w*2,1,dy<-5?0xffffd27a:0xffff8a5c);}   // setting sun
        final int ph=phase;
        if(hillStrip[ph]==null)hillStrip[ph]=bake(400,26,new Art(){public void paint(Canvas b){   // periodic over 400 so it tiles
            for(int x=0;x<400;x++){int h=12+(int)Math.round(8*Math.sin(x*TAU*3/400)+5*Math.sin(x*TAU*8/400));px(b,x,26-h,1,h,FAR_HILL[ph]);}}});
        strip(c,hillStrip[ph],scroll*0.05f,24);
        strip(c,skyline(1),scroll*0.25f,58-skyline(1).getHeight());
        wpx(c,58,4,VERGE[phase]);wpx(c,62,45+extB,0xff2b2b36);wpx(c,62,1,0xffc8c8d8);wpx(c,88,1,0xffc8c8d8);
        int off=(int)(scroll*0.9f)%24;for(int x=-off-(extL+23)/24*24;x<200+extR;x+=24)px(c,x,75,12,2,0xfff5f5ff);
        boolean sport=mode==SPORT;
        if(v>(sport?30:60))for(int i=0;i<(sport?6:5);i++){float x=200-((scroll*2+i*53)%220);px(c,x,sport?63+i*4:64+i*5,(8+v/20)*(sport?1.25f:1),1,0xff6a6a7a);}
        c=screen;backdropEnd(c);
        float cx=20,cy=56+(!Float.isNaN(rpm)&&rpm>prof.redline-1000?(int)Math.round(Math.sin(now/25.0)):0);
        // headlight beam ahead, tail glow behind
        if(lamps){if(beam==null)beam=bake(56,18,new Art(){public void paint(Canvas b){
            for(int dx=0;dx<56;dx++){float d=0.5f*(1-dx/56f);int top=Math.round(7-dx*0.04f),bot=Math.round(8+dx*0.16f);   // dithered: denser near the lamp
                for(int y=top;y<=bot;y++)if(BAYER[(y&3)*4+(dx&3)]<d*16)px(b,dx,y,1,1,0xff8a8670);}}});
            put(c,beam,cx+46,cy);
            if(high){if(highBeam==null)highBeam=bake(96,12,new Art(){public void paint(Canvas b){   // rows 0..11 below the car's top (the cone spans 1..11)
                for(int dx=0;dx<96;dx++){float d=0.4f*(1-dx/96f);int tp=Math.round(6-dx*0.05f),bt=Math.round(8+dx*0.03f);
                    for(int y=tp;y<=bt;y++)if(BAYER[(y&3)*4+(dx&3)]<d*16)px(b,dx,y,1,1,0xff9a9ca8);}}});
                put(c,highBeam,cx+46,cy);}}   // high beam: aimed level and far, a faint whiter cone over the low beam
        if(phase!=DayPhase.DAY){   // lamp glow only after dark, as a dither
            if(tail||lamps||brake)dither(c,cx-7,cy+4,7,4,brake?0xffa02018:0xff5a1410);
            if(left){dither(c,cx+43,cy+5,5,3,0xff8a5a10);dither(c,cx-3,cy+3,4,3,0xff8a5a10);}}
        double per=TAU/5;int spin=(int)(((scroll/5)%per+per)%per/per*6)%6;   // 5 spokes: 6 steps cover a turn
        int key=((brake?1:0)|(left?2:0)|(spin<<2))+(sport?24:0);
        if(sideCar[key]==null){final boolean b0=brake,l0=left;final double a0=spin*per/6;final int d0=sport?1:0;sideCar[key]=bake(47,19,new Art(){public void paint(Canvas b){sideCarArt(b,0,1,b0,l0,a0,d0);}});}
        put(c,sideCar[key],cx,cy-1);
        if(!Float.isNaN(boost)&&boost>0.3f)for(int i=0;i<4;i++){float age=((now/60+i*3)%12)/12f;px(c,cx+2-age*14,cy+12-age*3,2,2,boost>0.9f&&age<0.3f?0xffffcc33:age<0.6f?0xffbbbbbb:0xff666677);}
        float ped=v(9);   // exhaust smoke from the tailpipe under throttle (more gas, more smoke)
        if(!Float.isNaN(ped)&&ped>20)for(int i=0;i<2+(int)(ped/40);i++){float ag=((now/70+i*5)%14)/14f;if(ag<0.66f)px(c,cx-4-ag*18,cy+11-ag*2,2+ag*3,2+ag*2,smoke(ag));}
        if(flame()){boolean big=(now/60)%2==0;px(c,cx-(big?9:7),cy+(big?10:11),big?6:4,big?3:2,0xffff7a1a);px(c,cx-(big?6:5),cy+11,big?3:2,1,0xffffe14a);}   // backfire pop
        if(mode==ECO&&v>5)for(int i=0;i<3;i++){float ag=((now/90+i*8)%24)/24f;leaf(c,cx-2-ag*26,cy+8-ag*12+(float)Math.sin(ag*9+i)*2,i);}   // ECO: leaves blow off behind
        spray(c,cx-8,cy+14,cx-8,cy+14,9);   // rear tyre only, thrown back
        precip(c,frameDt,62);
    }
    /** The car's side view, sprite origin cx,cy (wheels spun to spin radians). */
    private void sideCarArt(Canvas c,float cx,float wy,boolean brake,boolean left,double spin,int drop){
        float cy=wy+drop;   // body (SPORT: one pixel lower); the wheels stay on wy
        for(int y=0;y<SIDE.length;y++)for(int x=0;x<SIDE[y].length();x++){int col=sideColour(SIDE[y].charAt(x),brake);if(col!=0)px(c,cx+x,cy+y,1,1,col);}
        px(c,cx+16,cy-1,2,1,K);
        for(int[] d:new int[][]{{33,5,12},{20,4,12},{9,4,12}})px(c,cx+d[0],cy+d[1],1,d[2]-d[1]+1,BS);
        px(c,cx+22,cy+6,2,1,BS);px(c,cx+11,cy+6,2,1,BS);px(c,cx+6,cy+6,1,1,BS);
        if(left){px(c,cx+29,cy+5,3,1,AMBER);px(c,cx+44,cy+7,2,1,AMBER);px(c,cx+1,cy+5,2,1,AMBER);}
        cy=wy;
        for(int wx:new int[]{7,38}){
            for(int dy=-5;dy<=1;dy++)for(int dx=-5;dx<=5;dx++)if(dx*dx+dy*dy<=21)px(c,cx+wx+dx,cy+12+dy,1,1,0xff0b0c0f);
            for(int dy=-4;dy<=4;dy++)for(int dx=-4;dx<=4;dx++){int d=dx*dx+dy*dy;if(d>15)continue;px(c,cx+wx+dx,cy+12+dy,1,1,d>=10?0xff1c1d20:d<=1?0xff2a2c30:0xff4a4e55);}
            px(c,cx+wx+1,cy+11,2,2,0xffd8282a);
            for(int k=0;k<5;k++){double a=spin+k*TAU/5;for(double rr:new double[]{1.5,2.6})px(c,cx+wx+Math.round(Math.cos(a)*rr),cy+12+Math.round(Math.sin(a)*rr),1,1,0xff8a9098);}
        }
    }
    /** Skyline strip for the current sky: full height for the side view, 0.6 for the chase horizon. */
    private Bitmap skyline(final float scaleH){
        final int ph=phase,slot=ph;Bitmap[] cache=scaleH<1?cityChase:cityStrip;
        if(cache[slot]==null){final int h=Math.round(32*scaleH)+4;cache[slot]=bake(CITY_W,h,new Art(){public void paint(Canvas b){buildings(b,h,scaleH,ph);}});}
        return cache[slot];
    }
    private final Bitmap[] cityChase=new Bitmap[3];
    @Override void trim(){super.trim();
        backdrop=recycle(backdrop);backdropCanvas=null;
        recycle(sideCar);recycle(cityStrip);recycle(hillStrip);recycle(heartBmp);recycle(cityChase);beam=recycle(beam);highBeam=recycle(highBeam);
        recycle(ditherCache);recycle(textCache);recycle(arcadeCar);plateText=recycle(plateText);recycle(trafficCar);
    }
    /** All 40 buildings standing on base, windows lit by sky ph. */
    private void buildings(Canvas c,float base,float scaleH,int phase){
        for(int i=0;i<40;i++){
            int x=CB_X[i],w=CB_W[i];
            int ht=Math.max(4,Math.round(CB_H[i]*scaleH));float top=base-ht;int col=CITY_BODY[phase][i%2];
            px(c,x,top,w,ht,col);if(CB_KIT[i]==1)px(c,x+w/2,top-3,1,3,col);else if(CB_KIT[i]==2)px(c,x+1,top-2,3,2,col);
            // each building: its own share of lit windows (offices bright, some nearly dark) and window style
            int hb=hash3(i,7,11),style=hb%3,stepX=style==1?3:2,wW=style==1?2:1,stepY=style==2?1:3;float density=0.08f+(hb%70)/100f;
            for(int rr=0;top+2+rr*stepY<base-1;rr++){
                boolean floorLit=hash3(i,rr,3)%9==0;   // now and then a whole floor is on
                if(style==2&&rr%4==3)continue;         // vertical strips break every few rows
                for(int cc=0;x+1+cc*stepX+wW<=x+w-1;cc++){
                    float k=hash3(i,rr,cc)%1000/1000f;
                    boolean on=phase==DayPhase.DAY||(phase==DayPhase.TWILIGHT?k<density*0.35f||floorLit&&k<0.5f:k<density||floorLit&&k<0.8f);
                    px(c,x+1+cc*stepX,top+2+rr*stepY,wW,1,phase==DayPhase.DAY?(k<0.5f?0xffa9bfd6:0xff8ea6c0):on?CITY_LIT[phase]:CITY_DARK[phase]);
                }
            }
        }
    }
    /** Integer hash with good mixing, so lit windows scatter instead of drawing diagonals. */
    private static int hash3(int a,int b,int c){int h=a*374761393+b*668265263+c*(int)2246822519L;h=(h^(h>>>13))*1274126177;return (h^(h>>>16))&0x7fffffff;}
    private int sideColour(char ch,boolean brake){
        switch(ch){
            case 'B':return B;case 'h':return BH;case 'D':return BD;case 'K':return K;case 'G':return 0xff2b3644;case 'g':return 0xff56677d;
            case 'L':return 0xffe8eef5;case 'r':return N_RED;case 'R':return brake?0xffff3030:0xff7a1820;default:return 0;
        }
    }

    // ---- chase view -----------------------------------------------------------------------------------------
    private void chaseScene(Canvas c,float lat,float lon,float bump,boolean brake,boolean left,boolean right,float boost,float rpm){
        int hz=Math.round(46-lon*7+bump),bottom=107,last=bottom+extB;   // last: the phone's ground below the scene
        final Canvas screen=c;c=backdropBegin();   // sky to speed lines: one bitmap, one blit (backdropBegin)
        int[] sky=SKY_CHASE[phase];float bh=hz/(float)sky.length;
        for(int i=0;i<sky.length;i++)wpx(c,i*bh,bh+1,sky[i]);
        boolean clear=!Weather.overcast(wx);
        if(!clear)clouds(c,bgX*0.2f);
        else if(phase==DayPhase.NIGHT){for(int i=0;i<22;i++){int x=(int)((i*53+bgX*0.3f)%200+200)%200,y=(i*7)%Math.max(4,hz-24);if((i+now/500)%6!=0)star(c,x,y);}
            int m=150+in(159);px(c,m,8,8,8,0xffffe7a8);px(c,m-1,10,10,4,0xffffe7a8);px(c,m+3,9,4,4,sky[1]);}
        else if(phase==DayPhase.DAY){px(c,122,14,10,10,0xfffff2a8);px(c,120,16,14,6,0xfffff2a8);}
        else for(int dy=-16;dy<=0;dy++){if(dy>-8&&dy%3==0)continue;float w=(float)Math.sqrt(256-dy*dy);px(c,100-w,hz-4+dy,w*2,1,dy<-9?0xffffd27a:0xffff8a5c);}
        final int ph=phase;
        if(hillStrip[ph]==null||hillStrip[ph].getHeight()!=(chase?15:26)){recycle(hillStrip[ph]);hillStrip[ph]=bake(400,15,new Art(){public void paint(Canvas b){
            for(int x=0;x<400;x++){int h=6+(int)Math.round(5*Math.sin(x*TAU*3/400)+3*Math.sin(x*TAU*7/400));px(b,x,15-h,1,h,MOUNT_FAR[ph]);}}});}
        strip(c,hillStrip[ph],bgX*0.4f,hz-15);
        Bitmap sk=skyline(0.6f);strip(c,sk,bgX,hz-sk.getHeight());
        float[] rowX=new float[last+1],rowW=new float[last+1];
        boolean[] bands=new boolean[last+1];
        int runAt=hz;
        for(int y=hz;y<=last;y++){   // grass first, merged into runs of one band
            float p=(y-hz)/(float)(bottom-hz);float z=1/Math.max(p,0.001f);
            bands[y]=((int)Math.floor(z*3+scroll))%2==0;
            // The road is pinned under the car: on the car's ground row it runs through the car's centre, leaving in
            // the car's heading (60 px at the horizon per unit bend), and ahead it bends as a perspective arc. Behind the
            // car it continues that line, so the near road never slides against the car.
            float pc=Math.max(0.3f,(105+bump-hz)/(float)(bottom-hz)),sd=1/Math.max(p,0.016f)-1/pc;
            rowW[y]=6+184*p;rowX[y]=100+sway+lat*60*(1-p/pc)+lat*1.3f*p*sd*sd-(game.on()?game.x:0)*rowW[y]*0.5f;   // the game: the camera follows the car across the road
            if(y>hz&&bands[y]!=bands[y-1]){wpx(c,runAt,y-runAt,bands[y-1]?GRASS_A[phase]:GRASS_B[phase]);runAt=y;}
        }
        wpx(c,runAt,last+1-runAt,bands[last]?GRASS_A[phase]:GRASS_B[phase]);
        for(int y=hz+1;y<=last;y++){
            float cx=rowX[y],w=rowW[y];boolean band=bands[y];
            px(c,cx-w/2-w*0.07f,y,w*1.14f,1,band?0xffe23b3b:0xfff2f2f2);   // both kerbs share the row's colour: one rect under the road
            px(c,cx-w/2,y,w,1,band?0xff3b3b48:0xff363642);
            if(band)px(c,cx-w*0.012f,y,Math.max(1,w*0.024f),1,0xffe8e8f0);
        }
        // roadside lamps and pines, far to near
        for(float m=(float)Math.floor(scroll+15);m>=Math.floor(scroll);m--){
            float z=(m-scroll)/3*2;if(z<0.75f||z>14)continue;
            float p=1/z,y=hz+p*(bottom-hz);if(y>bottom+30)continue;
            int yi=Math.min(bottom,Math.round(y));int mi=(int)m;
            float side=mi%2!=0?1:-1,x=rowX[yi]+side*(rowW[yi]/2+rowW[yi]*0.16f),s=p;
            if(((mi%4)+4)%4<2){px(c,x-s,y-34*s,Math.max(1,2*s),34*s,0xff5a5f6a);px(c,x-side*7*s,y-34*s,8*s,Math.max(1,1.5f*s),0xff5a5f6a);
                px(c,x-side*7*s-s,y-33*s,4*s,Math.max(1,2*s),phase!=DayPhase.DAY?0xffffe9a8:0xff9a9ea6);}
            else{px(c,x-s,y-6*s,Math.max(1,2*s),6*s,0xff3a2416);for(int k=0;k<3;k++)px(c,x-(7-k*2)*s,y-(10+k*6)*s,(14-k*4)*s,7*s,k%2!=0?0xff1f5a3a:0xff18492f);}
        }
        // headlight pool ahead of the car
        int yt=Math.round(hz+(bottom-hz)*0.18f);
        // lit asphalt in two steps (brighter near the car), each in the row's band colour, centre line kept on top
        if(lamps)for(int y=yt;y<=71;y++){boolean near=(y-yt)*2>=72-yt;litRow(c,rowX[y],rowW[y],0.72f,y,bands[y],near?0xff4a4a58:0xff42424f,near?0xff444452:0xff3d3d4a);}
        if(lamps&&high)for(int y=hz+1;y<yt;y++)litRow(c,rowX[y],rowW[y],0.9f,y,bands[y],0xff40404e,0xff3a3a47);   // high beam reaches toward the horizon
        float vk=v(7);
        if(mode==SPORT&&vk>30)for(int i=0;i<4;i++){   // SPORT: speed lines stream out of the vanishing point toward the camera, speeding up
            float t=((now/40+i*11)%36)/36f,dx=i%2==0?-1:1,dy=0.18f+(i/2)*0.22f,n=(float)Math.hypot(dx,dy),r=16+t*t*140,len=2+t*12;
            int col=t<0.2f||t>0.8f?0xff5a5a6a:0xff9a9eaa;   // dim at both ends instead of a fade
            for(int j=0;j<len;j++)px(c,100+dx/n*(r+j),hz+dy/n*(r+j),1,1,col);}
        c=screen;backdropEnd(c);
        if(game.on()){traffic(c,hz,bottom,rowX,rowW);flying(c,hz,bottom,rowX,rowW);}
        rear(c,lat,bump,brake,left,right,boost,rpm);
        precip(c,frameDt,hz);
    }
    /** The Arcade car from behind, turned into the bend: one of ArcadeCarFrames' 13 yaws, painted for its lamps and
     * the CarPaint, kept in a small cache (frame x lamp state; about 13 KB each). */
    private final java.util.LinkedHashMap<Integer,Bitmap> arcadeCar=new java.util.LinkedHashMap<Integer,Bitmap>(32,0.75f,true){
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Integer,Bitmap> e){if(size()<=24)return false;recycle(e.getValue());return true;}};   // ponytail: 24 ~ 320 KB, a turn's worth of frames in two lamp states
    private void rear(Canvas c,float lat,float bump,boolean brake,boolean left,boolean right,float boost,float rpm){
        float ox=76+Math.round(sway),oy=68+Math.round(bump)+(!Float.isNaN(rpm)&&rpm>prof.redline-1000?(int)Math.round(Math.sin(now/25.0)):0);
        px(c,ox-3,oy+37,55,3,0xff1d1d24);   // shadow: one solid dark tone
        long hit=now-game.hitAt;if(game.on()&&hit>=0&&hit<BLINK_MS&&(hit/90)%2==1)return;   // after a crash the car blinks
        if(phase!=DayPhase.DAY){   // lamp glow only after dark, as a dither beside each lamp
            if(tail||lamps||brake){int red=brake?0xffa02018:0xff5a1410;dither(c,ox-5,oy+12,6,5,red);dither(c,ox+48,oy+12,6,5,red);}
            if(left)dither(c,ox-7,oy+10,7,6,0xff8a5a10);if(right)dither(c,ox+49,oy+10,7,6,0xff8a5a10);}
        // lat here is the eased road bend (the same value the road uses, so both turn together); the car yaws 20 times
        // that into the bend (30 deg wheel -> 4 deg, 90 -> 16, max 24)
        float sa=v(Telemetry.STEERING);   // the game: the car leans with the wheel (to 90 deg), the way the mock-up was approved
        final int fi=game.on()?6-Math.round(clamp(Float.isNaN(sa)?0:sa/90f,-1,1)*6):ArcadeCarFrames.frameFor(-lat*20);final boolean b0=brake,l0=left,r0=right,lp=tail||lamps;
        int key=fi|(brake?32:0)|(left?64:0)|(right?128:0)|(lp?256:0);Bitmap car=arcadeCar.get(key);
        if(car==null){car=bake(ArcadeCarFrames.W,ArcadeCarFrames.H,new Art(){public void paint(Canvas b){arcadeArt(b,fi,b0,l0,r0,lp);}});arcadeCar.put(key,car);}
        put(c,car,ox+ArcadeCarFrames.DX,oy+ArcadeCarFrames.DY);
        plate(c,fi,ox+ArcadeCarFrames.DX,oy+ArcadeCarFrames.DY);
        if(!Float.isNaN(boost)&&boost>0.9f&&blink(now,120)){for(int ex:new int[]{8,37}){run(c,0xffffcc33,ox,oy,34,ex,ex+3);run(c,0xffff7a1a,ox,oy,35,ex+1,ex+2);}}
        else if(!Float.isNaN(boost)&&boost>0.3f){int k=(int)(now/125%3);for(int ex:new int[]{8,37})px(c,ox+ex+k,oy+34+k%2,3,1,0xffc8c8d2);}
        float ped=v(9);   // exhaust smoke from both tailpipes under throttle (more gas, more smoke)
        if(!Float.isNaN(ped)&&ped>20){int puffs=1+(int)(ped/35);for(int ex:new int[]{8,37})for(int i=0;i<puffs;i++){float ag=((now/80+i*4)%12)/12f;if(ag<0.66f)px(c,ox+ex-(int)(ag*5),oy+34+(int)(ag*10),2+(int)(ag*3),2+(int)(ag*2),smoke(ag));}}
        if(flame()){boolean big=(now/60)%2==0;for(int ex:new int[]{8,37}){px(c,ox+ex-(big?1:0),oy+34,big?6:4,big?4:3,0xffff7a1a);px(c,ox+ex+1,oy+34,2,big?2:1,0xffffe14a);}}   // backfire pop
        spray(c,ox-4,oy+34,ox+41,oy+34,12);   // a wet road throws spray off both rear tyres
        if(mode==ECO)for(int i=0;i<3;i++){float ag=((now/90+i*11)%32)/32f;int side=i%2==0?-1:1;   // ECO: leaves kicked off the rear wheels: a hop, then out and toward the camera (growing)
            leaf(c,ox+24+side*(20+ag*60),oy+34-(float)Math.sin(ag*Math.PI)*12+ag*6,i,ag<0.5f?1:2);}
    }
    /** The game's obstacles on the road, far to near, at the roadside lamps' depth scale, each in its lane and sized to the road
     *  (two car-art pixels per obstacle-art pixel, so a cone is a quarter of a car wide). */
    private void traffic(Canvas c,int hz,int bottom,float[] rowX,float[] rowW){
        Integer[] order=new Integer[ArcadeGame.CARS];for(int i=0;i<order.length;i++)order[i]=i;
        java.util.Arrays.sort(order,new java.util.Comparator<Integer>(){public int compare(Integer a,Integer b){return Float.compare(game.carM[b],game.carM[a]);}});
        for(int i:order){float z=(game.carM[i]-scroll)/3*2;if(z<0.75f||z>14)continue;
            float y=hz+(bottom-hz)/z;if(y>bottom)continue;int yi=Math.round(y);
            Bitmap b=obstacle(game.carCol[i]);
            float k=rowW[yi]/190f*2,w=b.getWidth()*k,h=b.getHeight()*k,cx=rowX[yi]+(game.carLane[i]-1)*ArcadeGame.LANE*rowW[yi]/2;
            blit(c,b,0,0,b.getWidth(),b.getHeight(),(cx-w/2)*4,52+(y-h)*4,(cx+w/2)*4,52+y*4);}
    }
    /** The obstacle just hit, knocked off the road: a cone spins high and far, a drum rolls low and turns, a barricade breaks in
     *  two halves that fly apart. From where it stood, sized for that depth, over FLY_MS. */
    private void flying(Canvas c,int hz,int bottom,float[] rowX,float[] rowW){
        long t0=now-game.hitAt;if(t0<0||t0>=FLY_MS)return;float t=t0/(float)FLY_MS;
        float z=Math.max(1.05f,game.flyD/3*2);float y=hz+(bottom-hz)/z;int yi=Math.min(bottom,Math.max(hz,Math.round(y)));
        Bitmap b=obstacle(game.flyKind);float k=rowW[yi]/190f*2,w=b.getWidth()*k,h=b.getHeight()*k,cx=rowX[yi]+(game.flyLane-1)*ArcadeGame.LANE*rowW[yi]/2;
        int dir=game.flyDir;boolean cone=game.flyKind==ArcadeGame.CONE,drum=game.flyKind==ArcadeGame.DRUM;
        float far=cone?150:drum?110:80,high=cone?55:drum?14:30,turn=cone?900:drum?540:240;
        if(game.flyKind==ArcadeGame.BARRIER){int hw=b.getWidth()/2;   // two halves, apart
            for(int s=-1;s<=1;s+=2){float x=cx+s*(w/4)+s*t*far,yy=y-(float)Math.sin(Math.PI*t)*high;
                c.save();c.rotate(s*t*turn,x*4,52+(yy-h/2)*4);
                blit(c,b,s<0?0:hw,0,hw,b.getHeight(),(x-w/4)*4,52+(yy-h)*4,(x+w/4)*4,52+yy*4);c.restore();}
            return;}
        float x=cx+dir*t*far,yy=y-(float)Math.sin(Math.PI*t)*high;
        c.save();c.rotate(dir*t*turn,x*4,52+(yy-h/2)*4);blit(c,b,0,0,b.getWidth(),b.getHeight(),(x-w/2)*4,52+(yy-h)*4,(x+w/2)*4,52+yy*4);c.restore();
    }
    private Bitmap obstacle(final int kind){
        if(trafficCar[kind]==null){
            final int O=0xffff7a1a,o=0xffd85a0a,h=0xffffa860,W2=0xfff4f4f4,w=0xffc8c8c8,K=0xff2a2a30,R=0xffe03030,G=0xff8a8a90,Y=0xffffc030;
            if(kind==ArcadeGame.BARRIER)trafficCar[kind]=bake(BAR_W,BAR_H,new Art(){public void paint(Canvas d){
                px(d,BAR_W/2-1,0,2,2,Y);   // the warning lamp on top
                for(int y=2;y<10;y++)for(int x=0;x<BAR_W;x++)px(d,x,y,1,1,x==0||x==BAR_W-1||y==2||y==9?K:((x+y)/4)%2==0?R:W2);
                for(int y=10;y<18;y++){px(d,4,y,2,1,G);px(d,BAR_W-6,y,2,1,G);}
                px(d,2,18,6,2,K);px(d,BAR_W-8,18,6,2,K);}});
            else{final String[] art=kind==ArcadeGame.CONE?CONE_ART:DRUM_ART;
                trafficCar[kind]=bake(art[0].length(),art.length,new Art(){public void paint(Canvas d){
                    for(int y=0;y<art.length;y++)for(int x=0;x<art[y].length();x++){char ch=art[y].charAt(x);
                        int col=ch=='O'?O:ch=='o'?o:ch=='h'?h:ch=='W'?W2:ch=='w'?w:ch=='K'?K:0;if(col!=0)px(d,x,y,1,1,col);}}});}}
        return trafficCar[kind];
    }
    /** Plate box per frame {x0,x1,y0,y1} from the frames' plate codes (20 rim, 21 face). */
    private static int[][] plateBox;
    private static Bitmap plateText;
    /** The text plateText shows. */
    private static String plateShown;
    /** The 좁은 번호판 (PlatePixels, "i30 PD" unless set) at 2 screen px a font pixel (half a scene pixel, like the HUD
     *  font), centred on the frame's plate. Baked again only when the text changes. */
    private void plate(Canvas c,int fi,float x,float y){
        if(plateBox==null){int[][] pb=new int[ArcadeCarFrames.FRAMES.length][];
            for(int i=0;i<pb.length;i++){int[] b={99,-1,99,-1};
                for(int yy=0;yy<ArcadeCarFrames.H;yy++)for(int xx=0;xx<ArcadeCarFrames.W;xx++){int k=ArcadeCarFrames.code(i,xx,yy);
                    if(k==20||k==21){b[0]=Math.min(b[0],xx);b[1]=Math.max(b[1],xx);b[2]=Math.min(b[2],yy);b[3]=Math.max(b[3],yy);}}
                pb[i]=b;}
            plateBox=pb;}
        String s=PlatePixels.shown(PlatePixels.narrow);
        if(plateText==null||!s.equals(plateShown)){plateShown=s;   // the old one (20 x 5) is left to the GC: a display list may still hold it
            int pw=Math.max(1,PlatePixels.width(s));plateText=bitmap(pw,5);plateText.setPixels(PlatePixels.pixels(s,0xff1c2532),0,pw,0,0,pw,5);}
        int[] b=plateBox[fi];if(b[1]<0)return;
        float cx=(Math.round(x)+(b[0]+b[1]+1)/2f)*4+4,cy=52+(Math.round(y)+(b[2]+b[3]+1)/2f)*4;
        int w=plateText.getWidth()*2;float l=Math.round(cx-w/2f),t=Math.round(cy-5);
        float x0=(Math.round(x)+b[0])*4,x1=(Math.round(x)+b[1]+1)*4,y0=52+(Math.round(y)+b[2])*4,y1=52+(Math.round(y)+b[3]+1)*4;
        fill(c,x0,y0,x1,y0+2,0xff2a2d33);fill(c,x0,y1-2,x1,y1,0xff2a2d33);fill(c,x0,y0,x0+2,y1,0xff2a2d33);fill(c,x1-2,y0,x1,y1,0xff2a2d33);   // a half-pixel dark rim
        fill(c,x0+2,y0+2,x0+10,y1-2,0xff2a5bb0);   // the Korean plate's blue band on the left (text shifted 4 px right)
        fill(c,x0+10,y0+2,x1-2,y1-2,0xffe8e8ec);   // the face whole: turned frames tuck the bottom row under the bumper
        blit(c,plateText,0,0,plateText.getWidth(),5,l,t,l+w,t+10);
    }
    /** Exhaust smoke by age (0..1): pale, then darker; gone after two thirds instead of fading out. */
    private static int smoke(float ag){return ag<0.33f?0xffb8bcc2:0xff8e939b;}
    /** One row of lit road: the band's lit tone over the middle share of the lane, the centre line drawn again on top. */
    private void litRow(Canvas c,float cx,float rw,float share,int y,boolean band,int litA,int litB){
        px(c,cx-rw*share/2,y,rw*share,1,band?litA:litB);
        if(band)px(c,cx-rw*0.012f,y,Math.max(1,rw*0.024f),1,0xffe8e8f0);}
    /** A 3 x 2 pixel leaf, its colour and tilt by i. */
    private void leaf(Canvas c,float x,float y,int i){leaf(c,x,y,i,1);}
    /** The leaf at k times its size (nearer the camera). */
    private void leaf(Canvas c,float x,float y,int i,int k){
        int col=i%3==0?0xff4fbf3a:i%3==1?0xff8fd84a:0xffc8e05a;
        if(i%2==0){px(c,x,y,2*k,k,col);px(c,x+k,y+k,2*k,k,col);}else{px(c,x+k,y,2*k,k,col);px(c,x,y+k,2*k,k,col);}
    }
    /** One Arcade frame, row runs of one colour each. */
    private void arcadeArt(Canvas c,int fi,boolean brake,boolean left,boolean right,boolean lp){
        for(int y=0;y<ArcadeCarFrames.H;y++){int run=0,col=0;
            for(int x=0;x<=ArcadeCarFrames.W;x++){int k=x<ArcadeCarFrames.W?ArcadeCarFrames.code(fi,x,y):0,cc=k==0?0:arcadeColour(k,brake,left,right,lp);
                if(cc!=col||k==0){if(col!=0)px(c,x-run,y,run,1,col);col=k==0?0:cc;run=0;}
                if(k!=0)run++;}}
    }
    /** A frame code's colour (ArcadeCarFrames.colour, shared with Neon Drive's i30). */
    private int arcadeColour(int code,boolean brake,boolean left,boolean right,boolean lp){return ArcadeCarFrames.colour(code,B,BH,BD,BS,brake,left,right,lp);}

    // ---- HUD (both views) -----------------------------------------------------------------------------------
    private void hud(Canvas c,String g,float rpm,float boost,float v){
        if(chase&&game.state!=ArcadeGame.IDLE){gameHud(c);return;}
        final float hl=hudL(),hr=hudR(),hb=hudB();final boolean up=upright();
        if(!up){c.save();c.translate(hl,0);
        sh(c,"LV",20,82,15,W);sh(c,g,56,90,34,Y);
        sh(c,"EXP",20,114,13,W);
        int blocks=24,litN=Float.isNaN(rpm)?0:Math.round(rpm/prof.maxRpm*blocks),red=Math.round(prof.redline/prof.maxRpm*blocks);
        for(int i=0;i<blocks;i++){fill(c,58+i*8,102,65+i*8,116,0xff000000);fill(c,59+i*8,103,64+i*8,115,i<litN?(i>=red?(blink(now,200)?0xffff3b3b:W):i>=red-3?Y:0xff4ad66d):0xff2a2a3a);}
        ColdRpm.hbar(c,58,102,250,116,prof.maxRpm,3);   // 냉간 한계
        if(!Float.isNaN(rpm)&&rpm>prof.redline)sh(c,"MAX!",258,114,13,0xffff3b3b);
        sh(c,"HP",20,142,13,W);
        float range=v(Telemetry.RANGE),hearts=Float.isNaN(range)?0:range/100;
        for(int i=0;i<5;i++)heart(c,58+i*22,128,clamp(hearts-i,0,1));
        c.restore();}
        c.save();c.translate(up?hl:hr,0);
        float odo=v(Telemetry.ODOMETER),sx=up?20:780;Paint.Align sa=up?Paint.Align.LEFT:Paint.Align.RIGHT;   // upright: where the bars were, clear of the moon
        sh(c,"SCORE",sx,82,13,W,sa);sh(c,Float.isNaN(odo)?"-------":Fmt.f("%07d",(int)odo),sx,104,18,Y,sa);
        sh(c,Fmt.f("COIN x%03d",coins),sx,128,13,Y,sa);
        Calendar k=wallClock();sh(c,Fmt.f("TIME %02d:%02d",k.get(Calendar.HOUR_OF_DAY),k.get(Calendar.MINUTE)),sx,150,13,W,sa);
        c.restore();if(!up){c.save();c.translate(0,chase?hb:0);
        boolean hot=!Float.isNaN(boost)&&boost>0.4f;
        int tb=Float.isNaN(boost)?0:Math.round(clamp(BoostCluster.scale(boost,boostTop()),0,1)*12);
        float ty=chase?436:168;
        if(chase){   // chase view: black plates under the turbo and speed readouts, so they sit apart from the car and the kerbs
            String bs=Float.isNaN(boost)?"-.-BAR":Fmt.f("%+.1fBAR",Math.abs(boost)<0.05f?0f:boost),sp0=Float.isNaN(v)?"---":Fmt.f("%03d",Math.round(v));
            float lw=Math.max(146+fontWidth(bs,11),20+fontWidth("TURBO",13))+8;
            fill(c,12+hl,414,lw+hl,468,0xff000000);outline(c,13+hl,415,lw-1+hl,467,0,2,W);
            float rl=720+hr-fontWidth(sp0,36)-10;fill(c,rl,420,788+hr,472,0xff000000);outline(c,rl+1,421,787+hr,471,0,2,W);}
        c.translate(hl,0);
        sh(c,"TURBO",20,ty,13,hot?(blink(now,300)?0xffff8a3a:Y):0xff7a7a8a);
        float bx=chase?20:84,by=chase?ty+8:ty-12;
        for(int i=0;i<12;i++){fill(c,bx+i*10,by,bx+9+i*10,by+14,0xff000000);fill(c,bx+1+i*10,by+1,bx+8+i*10,by+13,i<tb?(i>8?0xffff8a3a:0xff3ad8ff):0xff2a2a3a);}
        sh(c,Float.isNaN(boost)?"-.-BAR":Fmt.f("%+.1fBAR",Math.abs(boost)<0.05f?0f:boost),chase?146:210,chase?by+12:ty,11,hot?W:0xff9a9aaa);   // the pressure now (vacuum below 0)
        c.translate(hr-hl,0);
        String sp=Float.isNaN(v)?"---":Fmt.f("%03d",Math.round(v));
        if(chase){sh(c,sp,720,464,36,W,Paint.Align.RIGHT);sh(c,"KM/H",780,464,13,W,Paint.Align.RIGHT);}
        else{sh(c,sp,720,214,40,W,Paint.Align.RIGHT);sh(c,"KM/H",780,214,13,W,Paint.Align.RIGHT);}
        c.restore();}
        String msg=message(rpm,v);
        if(chase){
            if(msg!=null){float w=fontWidth(msg,17)+28;fill(c,400-w/2,164,400+w/2,194,0xff000000);outline(c,400-w/2+2,166,400+w/2-2,192,0,2,Y);
                sh(c,msg,400,186,17,blink(now,500)?Y:W,Paint.Align.CENTER);
                if(HINT.equals(msg))pedals(c,204,false);}
        }else{
            c.save();c.translate(0,hb);
            fill(c,20+hl,410,780+hr,468,0xff000000);outline(c,24+hl,414,776+hr,464,0,4,W);outline(c,31+hl,421,769+hr,457,0,2,W);
            sh(c,msg!=null?msg:mode==SPORT?"BATTLE MODE... PUSH IT!":mode==ECO?"ECO RUN... EASY ON THE GAS":"CRUISING...",46+hl,446,17,W);if(blink(now,600))sh(c,"v",752+hr,448,15,Y);
            c.restore();
        }
    }
    /** The phone held upright (Board.pixelDash): the scene as large as leaves room for the HUD's own parts in status windows under it,
     *  the message box's black and white frames: the gear and the speed, the rpm, turbo and range, the track. */
    private static boolean upright(){return phone&&extB>=40;}
    private void window(Canvas c,float l,float t,float r,float b){fill(c,l,t,r,b,0xff000000);outline(c,l+4,t+4,r-4,b-4,0,4,W);outline(c,l+11,t+11,r-11,b-11,0,2,W);}
    /** A window's value: pixel text at its bottom right, as large as fits (16, 12, 8 or 4 px a font px, its shadow too), its name top left. */
    private void value(Canvas c,float l,float t,float r,float b,String name,String s,int color){
        window(c,l,t,r,b);sh(c,name,l+22,t+38,13,W);
        int k=16;float w=r-l-44,h=b-t-44;while(k>4&&(s.length()*6*k>w||8*k>h-(s.length()*6*k>w-fontWidth(name,13)-8?22:0)))k-=4;
        Bitmap m=textBitmap(s,color);blit(c,m,0,0,m.getWidth(),8,r-22-s.length()*6*k,b-22-8*k,r-22,b-22);}
    /** A bar of 14 px blocks over w px, f of it lit; from: the share its high colour starts at. */
    private void blocks(Canvas c,float x,float y,float w,float h,float f,int color,int high,float from){
        int n=(int)(w/14),lit=Float.isNaN(f)?0:Math.round(clamp(f,0,1)*n),hi=Math.round(from*n);
        for(int i=0;i<n;i++){fill(c,x+i*14,y,x+i*14+13,y+h,0xff000000);fill(c,x+i*14+1,y+1,x+i*14+12,y+h-1,i<lit?i>=hi?high:color:0xff2a2a3a);}}
    private void stats(Canvas c,String g,float rpm,float boost,float v){
        float l=-extL*4+16,r=800+extR*4-16,t=488,b=480+extB*4-16,w=r-l;boolean mus=musicPanel();
        if(mus){track(c,l,b-96,r,b);b-=108;}
        float a=Math.round((b-t-12)*.125f)*4,x=l+Math.round(w*.08f)*4;   // the two rows of windows, whole scene px
        for(int k=16;k>4;k-=4){int need=(8*k+69)/4*4;if(18*k<=r-x-56&&need<=(b-t-12)*.56f){a=Math.max(a,need);break;}}   // a little taller where that is the digits' next whole size
        value(c,l,t,x,t+a,"LV",g,Y);value(c,x+12,t,r,t+a,"KM/H",Float.isNaN(v)?"---":Fmt.f("%03d",Math.round(v)),W);
        t+=a+12;window(c,l,t,r,b);
        float row=(b-t-32)/3,h=Math.min(44,(int)(row*.3f)*2),x0=l+94,x1=r-22,red=prof.redline/prof.maxRpm;
        for(int i=0;i<3;i++)sh(c,i==0?"EXP":i==1?"TURBO":"HP",l+22,t+16+row*(i+.5f)+7,13,W);
        float y=t+16+(row-h)/2;boolean over=!Float.isNaN(rpm)&&rpm>prof.redline;
        blocks(c,x0,y,x1-x0,h,rpm/prof.maxRpm,0xff4ad66d,over&&blink(now,200)?0xffff3b3b:over?W:Y,over?red:red-.12f);
        y+=row;String n=Float.isNaN(boost)?"-.-":Fmt.f("%+.1f",Math.abs(boost)<0.05f?0f:boost);boolean hot=!Float.isNaN(boost)&&boost>0.4f;
        float vw=n.length()*24-4+40;blocks(c,x0,y,x1-x0-vw-8,h,Float.isNaN(boost)?0:BoostCluster.scale(boost,boostTop()),0xff3ad8ff,0xffff8a3a,.75f);
        sh(c,"BAR",x1,y+h/2+14,13,W,Paint.Align.RIGHT);sh(c,n,x1-40,y+h/2+14,34,hot?Y:W,Paint.Align.RIGHT);
        y+=row;float range=v(Telemetry.RANGE),hearts=Float.isNaN(range)?0:range/100;
        for(int i=0;i<5;i++)heart(c,x0+i*36,y+h/2-12,clamp(hearts-i,0,1),4);
        sh(c,"KM",x1,y+h/2+14,13,W,Paint.Align.RIGHT);sh(c,Float.isNaN(range)?"---":Fmt.f("%d",Math.round(range)),x1-28,y+h/2+14,34,Y,Paint.Align.RIGHT);
    }
    /** The track in a window of its own: cover, title, artist, the keys, the bar. */
    private void track(Canvas c,float l,float t,float r,float b){
        boolean pl=music.playState==1;int ac=pl?0xff4ad66d:0xff9a9aaa;window(c,l,t,r,b);
        String trk=music.title+"|"+music.artist;if(!trk.equals(mpTrack)){mpTrack=trk;mpSince=now;}
        float x=l+20,e=r-22,sy=Math.max(0,now-mpSince-1500)/1000f;
        if(artwork!=null){blit(c,artwork,0,0,artwork.getWidth(),artwork.getHeight(),x,t+18,x+60,t+78);x+=74;}
        int n=MediaState.keys(music);float tw=(n>0?key(n,0)[0]-12:e)-x;
        flow(c,music.title,x,t+38,tw,21,W,Typeface.DEFAULT_BOLD,sy*40);
        if(music.artist!=null&&music.artist.length()>0)flow(c,music.artist,x,t+59,tw,15,0xff9a9aaa,Typeface.DEFAULT,sy*34);
        fill(c,x,b-26,e,b-18,0xff2a2a3a);if(music.hasProgress())fill(c,x,b-26,x+(e-x)*clamp(music.progress(),0,1),b-18,ac);
        keys(c,pl,ac);
    }
    /** The game's HUD: hearts and distance, best, the wheel (a lit block, yellow past 90 deg where it stops), speed, and the
     *  banner: the countdown, GO!, CRASH!, GAME OVER. */
    private void gameHud(Canvas c){
        for(int i=0;i<3;i++)heart(c,20+i*22,70,i<game.hp||game.state==ArcadeGame.COUNT?1:0);
        sh(c,Fmt.f("%.2fKM",game.dist),20,112,18,W);
        sh(c,"BEST",780,82,13,W,Paint.Align.RIGHT);sh(c,Fmt.f("%.2fKM",game.best),780,104,18,Y,Paint.Align.RIGHT);
        float deg=v(Telemetry.STEERING);deg=Float.isNaN(deg)?0:deg;boolean past=Math.abs(deg)>90;int at=6+Math.round(clamp(deg/90,-1,1)*6);
        sh(c,"STEER",20,436,13,past?Y:W);
        for(int i=0;i<13;i++){fill(c,20+i*10,444,29+i*10,458,0xff000000);fill(c,21+i*10,445,28+i*10,457,i==at?(past?Y:0xff3ad8ff):i==6?0xff4a4a5a:0xff2a2a3a);}
        sh(c,Fmt.f("%03d",Math.round(game.kmh())),720,464,36,W,Paint.Align.RIGHT);sh(c,"KM/H",780,464,13,W,Paint.Align.RIGHT);
        String big=null,small=null;
        if(game.state==ArcadeGame.COUNT){big=String.valueOf(game.count(now));small="HOLD BRAKE";pedals(c,258,true);}
        else if(game.state==ArcadeGame.PLAY&&v(9)>5)noGas(c);
        else if(game.state==ArcadeGame.OVER){big="GAME OVER";small=Fmt.f("%.2fKM",game.dist);}
        else if(now-game.hitAt<900)big="CRASH!";
        else if(now-game.at<800)big="GO!";
        if(big==null)return;
        float w=Math.max(fontWidth(big,34),small==null?0:fontWidth(small,17))+40,bot=small==null?222:250;
        fill(c,400-w/2,160,400+w/2,bot,0xff000000);outline(c,400-w/2+2,162,400+w/2-2,bot-2,0,2,Y);
        sh(c,big,400,208,34,game.state==ArcadeGame.OVER||now-game.hitAt<900?0xffff3b3b:Y,Paint.Align.CENTER);
        if(small!=null)sh(c,small,400,238,17,W,Paint.Align.CENTER);
    }
    static final String HINT="PRESS BRAKE TO START";
    /** 8-bit pedals, one char per 4 px: o outline, b pad, r ridge, a arm. */
    private static final String[] BRAKE_ART={"....aa....","....aa....",".oooooooo.","obbbbbbbbo","orrrrrrrro","obbbbbbbbo","orrrrrrrro","obbbbbbbbo",".oooooooo."},
        GAS_ART={".oooo.","obbbbo","orrrro","obbbbo","orrrro","obbbbo","orrrro","obbbbo",".oooo.","..aa.."};
    private void sprite(Canvas c,String[] art,float x,float y,int body,int ridge){
        for(int r=0;r<art.length;r++)for(int k=0;k<art[r].length();k++){char ch=art[r].charAt(k);
            int col=ch=='o'?0xff000000:ch=='b'?body:ch=='r'?ridge:ch=='a'?0xff6a6a7a:0;if(col!=0)fill(c,x+k*4,y+r*4,x+k*4+4,y+r*4+4,col);}
    }
    /** The gas pedal crossed out in red: the game needs no gas. */
    private void gasCrossed(Canvas c,float x,float y){
        sprite(c,GAS_ART,x,y,0xffc8c8d4,0xff7a7a8a);
        for(int i=0;i<8;i++){fill(c,x-2+i*4,y+6+i*4,x+2+i*4,y+10+i*4,0xffff3b3b);fill(c,x+22-i*4,y+6+i*4,x+26-i*4,y+10+i*4,0xffff3b3b);}
    }
    /** Parked (top 204, the brake blinks: press it) and the countdown (top 258, the brake lit and down): brake and gas. */
    private void pedals(Canvas c,float t,boolean held){
        fill(c,330,t,470,t+86,0xff000000);outline(c,332,t+2,468,t+84,0,2,0xff4a4a5a);
        boolean lit=held||blink(now,500);
        sprite(c,BRAKE_ART,346,t+12+(held?4:0),lit?(held?0xff3ad8ff:Y):0xff9a9aaa,lit?(held?0xff1f8fb8:0xffb8961f):0xff5a5a6a);
        sh(c,"BRAKE",366,t+76,13,lit?Y:W,Paint.Align.CENTER);
        gasCrossed(c,420,t+8);sh(c,"GAS",432,t+76,13,0xff9a9aaa,Paint.Align.CENTER);
    }
    /** Playing with the gas pressed: the crossed-out gas pedal under BEST, blinking. */
    private void noGas(Canvas c){
        if(!blink(now,400))return;
        fill(c,728,114,780,170,0xff000000);gasCrossed(c,742,122);
    }
    /** Backfire on screen: a hard lift (450 ms, with the banner) or a big pop of the engine sound (160 ms). */
    private boolean flame(){return now-fireAt<450||now-popAt<160;}
    /** The event of the moment, or null for a plain cruise. */
    private String message(float rpm,float v){
        float brake=v(10),lat=v(11),lon=v(12),fuel=v(Telemetry.FUEL_RATE),pedal=v(9);
        if(shiftNow())return "SHIFT UP!";
        if(now-modeAt<1500)return mode==SPORT?"SPORT MODE - BATTLE START!":mode==ECO?"ECO MODE - SAVE FUEL!":"NORMAL MODE";
        float co=v(Telemetry.CLUTCH_ODD),ce=v(Telemetry.CLUTCH_EVEN);boolean ev=Float.isNaN(co)||!Float.isNaN(ce)&&ce>co;   // 7DCT: the hotter clutch, once warm
        int lv=Telemetry.clutchLevel(ev?ce:co);
        if(lv>0)return String.format(Locale.US,lv==2?"CLUTCH HOT! %s %.0fC - COOL DOWN":"CLUTCH WARM... %s %.0fC",ev?"EVEN":"ODD",ev?ce:co);
        if(now-fireAt<450)return "BACKFIRE! POP POP!";
        if(now-shiftAt<800)return "SHIFT! LV "+lastGear+" REACHED";
        if(!Float.isNaN(brake)&&brake>35)return Fmt.f("BRAKE!! %.2fG",Float.isNaN(lon)?0:lon);
        if(!Float.isNaN(lat)&&Math.abs(lat)>0.35f)return Fmt.f("DRIFT! LAT %.2fG",Math.abs(lat));
        if(!Float.isNaN(fuel)&&fuel==0&&v>0)return mode==ECO?"FUEL CUT  +2 COIN/s":"FUEL CUT  +1 COIN/s";
        if(chase&&parkedNow&&ArcadeGame.enabled)return HINT;   // the game's way in
        if(Float.isNaN(v)||v<1)return "READY? PRESS GAS!";
        return !Float.isNaN(pedal)&&pedal>80?"FULL THROTTLE!!":null;
    }
    // ---- 5 x 7 pixel font: every HUD string, glyphs baked once per colour and stamped at a whole-pixel scale --------
    private static final String FONT_CHARS=" !%+-./0123456789:?ABCDEFGHIJKLMNOPQRSTUVWXYZsvx•";
    /** 7 rows per glyph, 5 bits each (bit 4 = left column), as hex pairs in FONT_CHARS order. */
    private static final String FONT_ROWS="0000000000000004040404040004181902040813030004041F0404000000001F00000000000000000C0C000102040810000E11131519110E040C040404040E0E11010204081F1F02040201110E02060A121F02021F101E0101110E0608101E11110E1F0102040808080E11110E11110E0E11110F01020C000C0C000C0C000E1101020400040E1111111F11111E11111E11111E0E11101010110E1C12111111121C1F10101E10101F1F10101E1010100E11101711110F1111111F1111110E04040404040E0702020202120C111214181412111010101010101F111B1515111111111119151311110E11111111110E1E11111E1010100E11111115120D1E11111E1412110F10100E01011E1F0404040404041111111111110E11111111110A041111111515150A11110A040A11111111110A0404041F01020408101F00000E100E011E00001F1F0E04000000110A040A1100000E0E0E0000";
    static final int[] FONT_BITS=new int[FONT_ROWS.length()/2];
    static{for(int i=0;i<FONT_BITS.length;i++)FONT_BITS[i]=Integer.parseInt(FONT_ROWS.substring(i*2,i*2+2),16);}
    /** Strings drawn lately, text and its one-pixel shadow baked at font scale: one blit each. Values change (speed, time),
     * so it is a small LRU; ponytail: 64 entries is about 20 frames of the busiest HUD, raise it if the frame log shows misses. */
    private final java.util.LinkedHashMap<String,Bitmap> textCache=new java.util.LinkedHashMap<String,Bitmap>(80,0.75f,true){
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String,Bitmap> e){return size()>64;}};
    private Bitmap textBitmap(final String s,final int color){
        String key=color+"|"+s;Bitmap b=textCache.get(key);
        if(b==null){b=bake(Math.max(1,s.length()*6),8,new Art(){public void paint(Canvas a){
            for(int pass=0;pass<2;pass++)for(int i=0;i<s.length();i++){int g=glyph(s.charAt(i));if(g==0)continue;
                for(int r=0;r<7;r++){int bits=FONT_BITS[g*7+r];for(int k=0;k<5;k++)if((bits&(16>>k))!=0)px(a,i*6+k+(pass==0?1:0),r+(pass==0?1:0),1,1,pass==0?0xff000000:color);}}}});
            textCache.put(key,b);}
        return b;
    }
    /** Font pixel size for a text size: 2 for HUD labels (14 px caps), 4 for the big numbers; never 1, 3 or 5, so every
     * HUD pixel is half or all of a scene pixel. */
    private static int fontPx(float size){return size>=60?8:size>=26?4:2;}   // 8: the phone's status window values (stats)
    private static float fontWidth(String s,float size){int k=fontPx(size);return s.length()*6*k-k;}
    /** Glyph of a character: lower case shown as capitals except s, v (the ▼ prompt) and x; anything else as '-'. */
    static int glyph(char ch){int g=FONT_CHARS.indexOf(ch);if(g<0)g=FONT_CHARS.indexOf(Character.toUpperCase(ch));return g<0?FONT_CHARS.indexOf('-'):g;}
    private void sh(Canvas c,String s,float x,float y,float size,int color){sh(c,s,x,y,size,color,Paint.Align.LEFT);}
    /** Pixel text with a one-pixel black drop shadow, baseline y: one blit of the baked string. */
    private void sh(Canvas c,String s,float x,float y,float size,int color,Paint.Align a){
        if(s.isEmpty())return;
        int k=fontPx(size);float w=fontWidth(s,size),x0=a==Paint.Align.CENTER?x-w/2:a==Paint.Align.RIGHT?x-w:x,top=y-7*k;
        Bitmap b=textBitmap(s,color);blit(c,b,0,0,b.getWidth(),8,x0,top,x0+b.getWidth()*k,top+8*k);
    }
    private static final String[] HEART={"01100110","11111111","11111111","01111110","00111100","00011000"};
    private void heart(Canvas c,float x,float y,float f){heart(c,x,y,f,2);}
    private void heart(Canvas c,float x,float y,float f,int k){
        final int lv=Math.round(clamp(f,0,1)*8);
        if(heartBmp[lv]==null)heartBmp[lv]=bake(8,6,new Art(){public void paint(Canvas b){
            for(int r=0;r<HEART.length;r++)for(int k=0;k<8;k++)if(HEART[r].charAt(k)=='1')px(b,k,r,1,1,k<lv?0xffff3b5c:0xff3a2030);}});
        blit(c,heartBmp[lv],0,0,8,6,x,y,x+8*k,y+6*k);   // 2 px per heart pixel, like the HUD font
    }
}
