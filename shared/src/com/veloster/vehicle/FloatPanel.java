package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

/**
 * 플로팅 창: a small see-through window of readings that the dashboard keeps over every other screen (navi, home, media)
 * while it is not on screen itself. Chosen in 설정 → 플로팅: the shape (카드, 아래 띠, 옆 세로), how many cells (1, 2 or 4)
 * and the size; each cell a short name, the value and a thin bar that follows it (from zero for a value that goes
 * negative, like boost). Off by default. The dashboard app's FloatService owns the window; this draws it and holds the
 * choices. Host-testable.
 */
public final class FloatPanel {
    /** ROUND: 원형 게이지, a disc per reading laid out like the card, in the theme's colours (no 색감). */
    public static final int OFF=0,CARD=1,STRIP=2,SIDE=3,ROUND=4;
    /** The rectangular layouts with their own inside (FloatLayouts). */
    public static final int PILL=FloatLayouts.PILL,HERO=FloatLayouts.HERO,GEARBOX=FloatLayouts.GEAR,DIAG=FloatLayouts.DIAG,DIAL=FloatLayouts.DIAL,SHIFT=FloatLayouts.SHIFT,TICK=FloatLayouts.TICK,FILLS=FloatLayouts.FILLS,BARS=FloatLayouts.BARS,TWIN=FloatLayouts.TWIN,WEDGE=FloatLayouts.WEDGE,TOWER=FloatLayouts.TOWER;
    /** 음악: album art, the track and its progress, with one or two readings and the gear (FloatMusic). */
    public static final int MUSIC=FloatLayouts.LAST+1;
    /** 가사: the synced lyrics large, the track in a line above with one reading (FloatMusic.lyrics; owner 12-09). */
    public static final int LYRICS=FloatLayouts.VCAP+1;
    /** 음악 or 가사: drawn whole by FloatMusic, its own size. */
    static boolean musical(int s){return s==MUSIC||s==LYRICS;}
    /** 세로 띠 + RPM: six readings stacked, a full-height rpm bar on the right (FloatLayouts.VRPM; numbered after 음악 so saved choices keep their meaning). */
    public static final int VRPM=FloatLayouts.VRPM;
    /** 세로 캡슐: a screen-high pill, a boost dial in its top end, readings with the rpm lane beside them, the gear at the bottom (FloatLayouts.VCAP). */
    public static final int VCAP=FloatLayouts.VCAP;
    /** Readings a window can hold (세로 띠 + RPM shows six, and a seventh while no track plays). */
    public static final int MAX_CELLS=7;
    public static final String[] SHAPE_NAMES={"끔","카드","가로 띠","세로 띠","원형 게이지","캡슐","큰 값 + 목록","단수 중심","사선","계기 + 목록","변속등","얇은 띠","가로 막대","세로 막대","계기 묶음","RPM 막대","세로 단수","음악","세로 띠 + RPM","세로 캡슐","가사"};
    /** The 모양 sheet's order; SettingsLayout.FORM_SLOTS puts each on its 5 x 4 grid. */
    public static final int[] FORMS={CARD,STRIP,SIDE,TICK,FILLS, ROUND,DIAL,TWIN,BARS, PILL,GEARBOX,WEDGE,SHIFT,VCAP, VRPM,TOWER,HERO,DIAG,MUSIC,LYRICS};
    public static final int LAST_SHAPE=LYRICS;
    /** 음악 띠: the playing track in a strip under the window, any shape but 음악. */
    public static volatile boolean musicStrip;
    /** 가사 막대: the reading on the 가사 shape's bar row (owner 12-09), one of CHOICES; RPM by default. */
    public static volatile int lyricBar=0;
    /** 가사 글씨 on the 가사 shape (owner 12-10, "float_lyric_size"): LyricLayout.SCALE's step, 1 = 보통. */
    public static volatile int lyricSize=1;
    /** v if it is one of CHOICES, else RPM (a saved or sent value from elsewhere never draws a bar with no scale). */
    public static int cleanLyricBar(int v){for(int c:CHOICES)if(c==v)return v;return 0;}
    /** The window shows the track (FloatService then keeps the media receiver up while the dashboard is away). */
    public static boolean musicShown(){int s=shape;return musical(s)||musicStrip&&s!=OFF;}
    /** The track and its album art (null for none) for the next tick and draw. */
    public static void music(MediaState.Snapshot track,android.graphics.Bitmap art){FloatMusic.track=track;FloatMusic.art=art;}
    /** The scrolling 음악 line's clock (FloatService's Choreographer): the vsync time of the frame about to draw, the display's
     *  rate (a step every second vsync), and whether the line would move at this vsync. */
    public static void frameMs(double ms){FloatMusic.frameMs=ms;}
    public static void displayHz(float hz){if(hz>=20&&hz<=200)FloatMusic.stepHz=hz/2;}
    public static boolean scrollDue(double ms){return FloatMusic.due(ms);}
    /** 파워 밴드 띠: the one-line power band under the window (under the 음악 띠 when both are on), the same shapes as the 음악 띠. */
    public static volatile boolean powerStrip;
    static final int PSTRIP_H=26;private static final Paint PSTRIP_P=new Paint(Paint.ANTI_ALIAS_FLAG);   // reused each frame: colour, size and alignment are set each time
    private static final PowerBand BAND=new PowerBand();
    private static boolean pstrip(int s){return powerStrip&&s>OFF&&!musical(s)&&s!=VRPM&&s!=VCAP;}
    private static void powerStripDraw(Canvas c,float w,float y,float k,Telemetry.Sample[] q,VehicleProfile prof,long now){
        float h=PSTRIP_H*k;Paint pt=PSTRIP_P;
        float rpm=q[0]!=null&&q[0].valid?q[0].value:Float.NaN;
        BAND.draw(c,6*k,y+(h-12*k)/2,w*0.56f,12*k,rpm,prof==null?6500:prof.redline,now);
        Telemetry.Sample ps=q.length>Telemetry.POWER?q[Telemetry.POWER]:null;
        pt.setColor(Theme.current().map(0xffe9eef1));pt.setTextSize(13*k);pt.setTextAlign(Paint.Align.RIGHT);
        String pv=ps!=null&&ps.valid&&!Float.isNaN(ps.value)?Fmt.f("%.0f",ps.value)+" PS":"— PS";NumText.draw(c,pv,w-6*k,y+h/2+5*k,pt);
        String ln=PowerBand.learning(prof==null?6500:prof.redline);   // under 100 %: how far the curve is, between the band and the PS
        if(ln!=null){float pw=Math.max(NumText.width(pv,pt),NumText.width("000 PS",pt));pt.setColor(Theme.current().map(0xff8b979d));pt.setTextSize(10*k);NumText.draw(c,ln,w-12*k-pw,y+h/2+4*k,pt);}
    }
    private static boolean strip(int s){return musicStrip&&s>OFF&&!musical(s)&&s!=VRPM&&s!=VCAP;}   // 세로 띠 + RPM keeps the track in its own box; 세로 캡슐 is screen-high, no room under it
    /** 세로 띠 + RPM's box shows the track: 음악 띠 on and a track playing (else its seventh reading); 세로 캡슐 gives its last two rows to it. */
    static boolean vrMusic(int s){return (s==VRPM||s==VCAP)&&musicStrip&&FloatMusic.playing(FloatMusic.track);}
    /** The size's scale (작게 .85 ... 아주 크게 2) × 배율. */
    static float sizeK(){return kOf(size);}
    /** 배율 (%): on top of 크기, the whole window (text, numbers, gaps, bars, cells, edges) × it, by 1 since 2026-12-28 (dragged at its edge,
     *  FloatService); 100 = as before. scale is the width's; scaleY the height's own, 0 = the same (설정, the phone: always the same).
     *  What is stored is SCALE_MIN .. SCALE_MAX; what the window on now takes of it is shownX / shownY. − / + go by SCALE_STEP. */
    public static final int SCALE_MIN=50,SCALE_MAX=150,SCALE_STEP=10;
    public static volatile int scale=100,scaleY;
    public static int cleanScale(int v){return Math.max(SCALE_MIN,Math.min(SCALE_MAX,v));}
    /** 크기 × 배율 for size s: every length in the window is this many times its 보통 / 100 % value. At least K_MIN: 작게 × 80 %
     *  (.68) cut the 8-bit pill's values (one dot a pixel is its smallest), .75 fits (FloatFitTest); a smaller window is that drawing
     *  shrunk (stretch). With a height of its own the larger of the two is laid out and the other way squeezed, so nothing is blown up;
     *  the screen-high shapes are laid out again instead (their rows take any height). */
    static final float K_MIN=.75f;
    static float kOf(int s){float z=SIZES[clampSize(s)];if(scale==100&&scaleY==0)return z;if(scaleY==0)return Math.max(K_MIN,z*scaleNow());
        axes();return Math.max(K_MIN,tall()?Math.min(SIZES[SIZES.length-1],z*aX/aY):z*Math.max(aX,aY)/100f);}
    private static int now(){return shape==OFF?lastShape:shape;}
    private static boolean tall(){int s=now();return s==VRPM||s==VCAP;}
    /** For the shape on now: its size at 100 % (w1, h1), what each way takes (loX .. hiY), the most of both together (most), and the
     *  배율 it is drawn at (aX, aY). Worked out again only when 배율, the shape, count, size or a strip changes, not each frame. */
    private static long axKey=-1;private static int w1,h1,loX,loY,hiX,hiY,aX,aY;private static float most;
    /** An edge down to 83 px, at 50 .. 80 %, so its grips can be taken again (제안 패치, NOTICE.md). */
    static int minimum(int u){return Math.max(SCALE_MIN,Math.min(80,(8300+u-1)/Math.max(1,u)));}
    private static int largest(int u,int space){return Math.max(100,Math.min(SCALE_MAX,(int)((space+.49f)*100/Math.max(1,u))));}
    private static void axes(){
        int ef=now(),sc=scale,sy=scaleY;long key=((((((ef*8L+count)*4+clampSize(size))*2+(musicStrip?1:0))*2+(powerStrip?1:0))*256)+sc)*256+sy;
        if(key==axKey)return;
        scale=100;scaleY=0;try{w1=width(ef,count,size);h1=height(ef,count,size);}finally{scale=sc;scaleY=sy;}   // width / height read kOf: 100 % while this works it out
        loX=minimum(w1);loY=minimum(h1);hiX=largest(w1,800);hiY=largest(h1,480);
        // over 100 %, both together: what keeps the window inside the 800 × 480 screen, never below 1 for that (크기 alone stays as it was). The screen-high
        // shapes are 472 px high at any size, a larger k only squeezes their rows: held to 크기 × 배율 ≤ 2 (아주 크게, the most they were drawn at)
        most=Math.max(1,tall()?SIZES[SIZES.length-1]/SIZES[clampSize(size)]:Math.min(800f/Math.max(1,w1),480f/Math.max(1,h1)));
        axKey=key;aX=sy==0?Math.round(scaleNow()*100):Math.max(loX,Math.min(hiX,sc));aY=sy==0?(tall()?100:aX):Math.max(loY,Math.min(hiY,sy));
    }
    /** 배율 as a factor, both ways the same. ponytail: one cache for the shape on now; the 모양 sheet's other shapes use its cap (they are fitted to their boxes anyway). */
    static float scaleNow(){int sc=scale;if(sc==100)return 1;axes();return sc<100?Math.max(minScale(),sc)/100f:Math.min(sc/100f,most);}
    /** The smallest and largest 배율 of both together for the window on now. */
    public static int minScale(){axes();return tall()?loX:Math.max(loX,loY);}
    public static int maxScale(){axes();return Math.min(SCALE_MAX,(int)(most*100+.001f));}
    /** The window's 배율 as it is drawn (stored 150 on a shape that takes 133 is 133), and as text: one number, or 가로 × 세로. */
    public static int shownX(){axes();return aX;}
    public static int shownY(){axes();return aY;}
    public static String scaleText(){return scaleY==0?shownX()+" %":scaleText(shownX(),shownY());}
    public static String scaleText(int x,int y){return x==y?x+" %":x+" × "+y+" %";}
    /** The window on now at 100 %, {w, h}, and what each way takes, {lowest x, lowest y, highest x, highest y}: for a drag. */
    public static int[] unit(){axes();return new int[]{w1,h1};}
    public static int[] range(){axes();return new int[]{loX,loY,hiX,hiY};}
    /** The two ways set (a drag): the same both ways is the plain 배율, except on a screen-high shape (its plain 배율 is the width alone). */
    public static void axes(int x,int y){x=cleanScale(x);y=cleanScale(y);scale=x;scaleY=x==y&&!tall()?0:y;ratio=y/(float)x;}
    /** 세로 as it is stored (float_axes): with the 가로 it belongs to, so a float_scale changed by anything that does not know it (the phone,
     *  an older version) sets both; 0 none. */
    public static int axesCode(){return scaleY==0?0:scale*1000+scaleY;}
    public static void loadAxes(int code){int y=code%1000;if(code>0&&code/1000==scale&&y>=SCALE_MIN&&y<=SCALE_MAX)axes(scale,y);else scaleY=0;}
    private static float ratio=1;   // 세로 / 가로 as dragged, so − and + come back to it whatever was rounded between
    private static int step(int s,int d){return d>0?(s/SCALE_STEP+1)*SCALE_STEP:(s+SCALE_STEP-1)/SCALE_STEP*SCALE_STEP-SCALE_STEP;}
    /** 설정's − (d < 0) or + from the 배율 shown: the next multiple of SCALE_STEP (87: 80 or 90), kept at the ends, for both ways. */
    public static int stepScale(int d){return Math.max(minScale(),Math.min(maxScale(),step(shownX(),d)));}
    /** The window's own − / +: both ways by the same factor, the larger one to its next multiple of SCALE_STEP. False: at the end. */
    public static boolean stepAxes(int d,boolean set){
        axes();if(scaleY==0){int t=stepScale(d);if(t==aX)return false;if(set)scale=t;return true;}
        float r=Math.abs(aY-aX*ratio)<=.5f+.5f*ratio?ratio:aY/(float)aX,lo=Math.max(loX,loY/r),hi=Math.min(hiX,hiY/r),x=r>1?step(aY,d)/r:step(aX,d);
        x=Math.max(lo,Math.min(hi,x));int nx=Math.round(x),ny=Math.round(x*r);if(nx==aX&&ny==aY||(d>0?nx<aX||ny<aY:nx>aX||ny>aY))return false;
        if(set){axes(nx,ny);ratio=r;}return true;}
    /** The stops of a 배율 slider for the window on now: its smallest and largest, every SCALE_STEP between, and the 배율 it has. */
    public static int[] scaleStops(){java.util.TreeSet<Integer> t=new java.util.TreeSet<Integer>();int lo=minScale(),hi=maxScale();t.add(lo);t.add(hi);t.add(shownX());
        for(int p=(lo+SCALE_STEP-1)/SCALE_STEP*SCALE_STEP;p<hi;p+=SCALE_STEP)t.add(p);int[] o=new int[t.size()];int i=0;for(int p:t)o[i++]=p;return o;}
    /** The floating window's real size: width / height as laid out, unless 배율 asks for less than K_MIN or has two ways: then the
     *  layout is stretched to it (outX / outY, the canvas scale). Within a pixel of the layout it is the layout. */
    private static int out(int laid,int unit,int pct){int o=Math.round(unit*pct/100f);return Math.abs(o-laid)<=1?laid:o;}
    private static boolean plain(){return scaleY==0&&SIZES[clampSize(size)]*scaleNow()>=.7479f;}   // .85 × 88 %: K_MIN to the whole %
    public static int outW(int shape,int n,int size){int w=width(shape,n,size);if(plain())return w;axes();return out(w,w1,aX);}
    public static int outH(int shape,int n,int size){int h=height(shape,n,size);if(plain())return h;axes();return out(h,h1,aY);}
    public static float outX(int shape,int n,int size){return outW(shape,n,size)/(float)Math.max(1,width(shape,n,size));}
    public static float outY(int shape,int n,int size){return outH(shape,n,size)/(float)Math.max(1,height(shape,n,size));}
    public static boolean layout(int s){return s>=PILL&&s<=FloatLayouts.LAST||s==VRPM||s==VCAP;}
    /** The cells' graph choice is used: the plain grid window only (skins and layouts have their own bars). */
    public static boolean graphsUsed(){int s=shape==OFF?lastShape:shape;return skinNow()==0&&!layout(s)&&s!=ROUND&&!musical(s);}
    /** The cell counts shape s fills without a hole; the settings offer these only. */
    public static int[] counts(int s){return layout(s)?FloatLayouts.counts(s):s==MUSIC?MUSIC_COUNTS:s==LYRICS?LYRICS_COUNTS:COUNTS;}
    private static final int[] MUSIC_COUNTS={1,2},LYRICS_COUNTS={1};
    public static boolean fits(int s,int n){for(int v:counts(s))if(v==n)return true;return false;}
    /** n, or the next count up that shape s takes (its largest when there is none). */
    public static int fitCount(int s,int n){int[] cs=counts(s);for(int v:cs)if(v>=n)return v;return cs[cs.length-1];}
    /** Cells the shape shows of n (the short pill has room for two). */
    public static int used(int s,int n){return layout(s)?FloatLayouts.used(s,n):n;}
    public static final int[] COUNTS={1,2,4};
    public static final String[] SIZE_NAMES={"작게","보통","크게","아주 크게"};
    public static final float[] SIZES={.85f,1,1.5f,2};
    /** A cell at size 보통, px. */
    static final int CELL_W=124,CELL_H=64;
    /** A round gauge (원형 게이지) at size 보통: a disc this wide and high, laid out like the card (2 across). */
    static final int GAUGE=108;
    /** What a cell can show, in the order a tap on its settings row steps through, with the short name it shows. */
    public static final int[] CHOICES={Telemetry.BOOST,2,Telemetry.INTAKE,Telemetry.BAT_VOLTAGE,9,7,0,Telemetry.AMBIENT,Telemetry.FUEL_LEVEL,
        Telemetry.ENGINE_LOAD,Telemetry.POWER,Telemetry.TORQUE,10,Telemetry.CLUTCH_ODD,Telemetry.CLUTCH_EVEN,Telemetry.DPF_SOOT,Telemetry.DPF_TEMP};
    public static final String[] CHOICE_NAMES={"부스트","냉각수","흡기","배터리","페달","속도","RPM","외기온","연료","엔진 부하","출력","토크","브레이크","클러치 홀수","클러치 짝수","DPF 포집","DPF 온도"};
    /** -1 = automatic: boost, coolant, the four tyres (pressure, temperature beside it where there is room), both DCT clutches, then intake (diesel: DPF soot); a reading the car lacks gives its place to the next (resolve). */
    public static final int[] AUTO_PETROL={Telemetry.BOOST,2,FloatPanel.QUAD_P,FloatPanel.DCT2,Telemetry.INTAKE,Telemetry.ENGINE_LOAD,Telemetry.AVG_FUEL,Telemetry.RANGE},
        AUTO_DIESEL={Telemetry.BOOST,2,FloatPanel.QUAD_P,FloatPanel.DCT2,Telemetry.DPF_SOOT,Telemetry.ENGINE_LOAD,Telemetry.AVG_FUEL,Telemetry.RANGE};
    public static volatile int shape=OFF,count=4,size=1;
    /** The shape the 켬 switch brings back (the window was switched off from it). */
    public static volatile int lastShape=CARD;
    public static volatile boolean hideButton=true;
    /** One way back to the dashboard stays: the window off keeps 내 앱's edge button (it is hidden only while the window is up). */
    public static void keepWayBack(){if(shape==OFF)hideButton=false;}
    public static final int[] cells={-1,-1,-1,-1,-1,-1,-1};
    /** Each cell's graph: a bar under the value, the last 30 s as a line, a row of lit segments (LED), or the number alone. */
    public static final int BAR=0,LINE=1,LED=2,NUM=3;
    public static final String[] GRAPH_NAMES={"막대","선 그래프","칸 막대","숫자만"};
    /** Colours: the theme's (accent, text, lines), the N blue whatever the theme, or white. Warnings stay amber / red. */
    public static final int COLOR_THEME=0,COLOR_BLUE=1,COLOR_WHITE=2;
    public static final String[] COLOR_NAMES={"테마","파랑","흰색"};
    public static volatile int color=COLOR_THEME;
    /** 투명도: how solid the window's body is over the screen behind (text, bars and lines stay solid). */
    public static final String[] ALPHA_NAMES={"진하게","보통","연하게"};
    static final int[] ALPHAS={0xf4,0xd8,0x80};
    /** The 투명도 setting as a factor on the skins' own body alpha (0xd8 = as drawn). */
    static float alphaF(){return ALPHAS[Math.max(0,Math.min(ALPHAS.length-1,alpha))]/(float)0xd8;}
    public static volatile int alpha=1;
    /** 스킨: the cells drawn like a dashboard layout (FloatSkin.NAMES); 0 = the plain window with its corners and colours;
     *  AUTO (계기판 따라, the default) = the skin of the dashboard screen last shown (screen, a ClusterPicker index); 0 = picked here:
     *  the day look or the night look (skinDay / skinNight) as dn (DayNight.AUTO / DAY / NIGHT) says. */
    public static final int AUTO=-1;
    public static volatile int screen=0;
    public static volatile int dn=DayNight.NIGHT,skinDay=FloatSkin.WHITE,skinNight=0;
    /** The day look is in use now (DayNight.HOLD: the car's day / night, held). */
    public static boolean dayNow(){return DayNight.pick(dn,DayNight.HOLD.night);}
    /** The car's day (light around, a bright map under the window), whatever look the 낮/밤 setting picked: the see-through skins
     *  (HUD, 야간) get a darker body then and the plain window's edge a lighter line at night. */
    static boolean carDay(){return !DayNight.HOLD.night;}
    /** The skin drawn now. */
    public static int skinNow(){if(skin<0)return FloatSkin.forScreen(screen);int s=dayNow()?skinDay:skinNight;return s<0||s>=FloatSkin.NAMES.length?0:s;}
    /** Picks look s for the side in use now (day or night) and stops following the screen. */
    public static void setActiveSkin(int s){if(dayNow())skinDay=s;else skinNight=s;skin=0;}
    public static final String[] SKIN_NAMES=FloatSkin.NAMES;
    public static volatile int skin=AUTO;
    public static int skinCount(){return FloatSkin.NAMES.length;}
    /** The round gauge shape is on: square cells, a disc each, no window body. */
    public static boolean round(){return round(shape==OFF?lastShape:shape);}
    public static boolean round(int s){return s==ROUND;}
    public static final int[] graphs={BAR,BAR,BAR,BAR,BAR,BAR,BAR};
    /** The line graph's memory: per cell the last HIST samples, one every HIST_MS (30 s); cleared when the cell's signal changes. */
    static final int HIST=60;static final long HIST_MS=500,HIST_GAP_MS=5000;
    private static final float[][] hist=new float[MAX_CELLS][HIST];private static final int[] histHead=new int[MAX_CELLS],histN=new int[MAX_CELLS],histSig={-1,-1,-1,-1,-1,-1,-1};
    private static final long[] histAt=new long[MAX_CELLS];
    /** The highest reading (최고값) is the drive's, per signal, kept in Peaks (전체 조망 shows the same one, owner 12-23). */
    public static boolean peaks(int s){return Peaks.has(s);}
    /** Readings that swing both ways around 0 (left / right: lateral G, steering angle, yaw, steering torque; accelerate / brake:
     *  longitudinal G) have 0 in the middle of their scale and fill from it. Everything else starts at the scale's left end
     *  (boost: 0 bar there). Their peak is the largest swing either way. */
    static boolean centred(int sig){int s=fmt(sig);return s==11||s==12||s==Telemetry.STEERING||s==Telemetry.YAW||s==Telemetry.STEER_TORQUE||s==Telemetry.GRADE||s==Telemetry.BAT_CURRENT;}
    /** Half the scale of a centred reading: ±1.5 G, ±540° steering, ±60 °/s yaw, ±8 N·m steering torque. */
    private static float halfSpan(int s){return s==Telemetry.STEERING?540:s==Telemetry.YAW?60:s==Telemetry.STEER_TORQUE?8:s==Telemetry.BAT_CURRENT?Tiles.BAT_SPAN:s==Telemetry.GRADE?(Telemetry.gradeUnit==1?Tiles.GRADE_SPAN_DEG:Tiles.GRADE_SPAN):1.5f;}
    /** The reading's place on its scale (0..1, NaN for none): centred ones around .5, the rest as the tiles show them. */
    /** Boost like a Defi gauge: vacuum (-0.2..0 bar, owner 12-16) squeezed into the first eighteenth of the sweep, so on a 270 degree dial (which
     *  starts at half past seven) 0 bar sits at eight o'clock and the needle rests there at idle; boost (0..2.0 bar) has the rest, so
     *  1.0 bar is near twelve o'clock as on the Defi. */
    static final float VAC=1/18f;
    static float frac(int sig,float v){if(special(sig))return Float.NaN;if(calc(sig))return calcFrac(sig,v);if(train(sig))return sig==MATCH?Tiles.fraction(0,v):Float.NaN;int s=fmt(sig);if(s==Telemetry.BOOST)return Float.isNaN(v)?Float.NaN:v<0?VAC*(Math.max(v,BoostCluster.LO)-BoostCluster.LO)/-BoostCluster.LO:VAC+(1-VAC)*v/2f;
        if(centred(sig))return Float.isNaN(v)?Float.NaN:.5f+v/(2*halfSpan(s));return Tiles.fraction(s,v);}
    /** Where a reading's bar starts: the middle for a centred one, the left end otherwise. */
    static float zero(int sig){return centred(sig)?.5f:fmt(sig)==Telemetry.BOOST?VAC:0;}
    /** The drive's highest reading of a cell's signal, or NaN. */
    static float peak(int sig){return still||special(sig)?Float.NaN:Peaks.value(sig);}
    /** Drawing the settings' example window: no peaks (they belong to the real readings). */
    private static boolean still;
    /** A still picture is being drawn (the settings' previews): the 음악 line does not scroll there. */
    static boolean stillNow(){return still;}
    /** Partial redraw: ALL draws everything, STAT only what does not move (kept as the bitmap below), DYN the rest each frame.
     *  FloatSkin and the round gauge read PASS; FloatLayouts gets it as an argument. */
    static final int ALL=FloatLayouts.ALL,STAT=FloatLayouts.STAT,DYN=FloatLayouts.DYN;static int PASS=ALL;
    private static boolean st(){return PASS!=DYN;}
    private static boolean dy(){return PASS!=STAT;}
    /** The kept bitmap of the window's unmoving part (PASS STAT) and what it was drawn for. */
    private static android.graphics.Bitmap layer;private static int layerKey;
    /** The window is gone (FloatService.onDestroy, after remove(), main thread like draw): its still layer goes with it. */
    public static void release(){if(layer!=null&&!layer.isRecycled())layer.recycle();layer=null;layerKey=0;}
    /** Times the kept bitmap was drawn again (for the FLOAT log); off draws every part each frame, for a side-by-side look. */
    public static int layerBuilds;public static boolean layerOn=true;
    // ---- glide: bars, arcs and the rpm bar move from the last reading to the new one over GLIDE_MS (ease-out), the numbers jump as
    // before. The car sends every 40-80 ms, so a bar stepped about 12 times a second; gliding fills the frames in between. -----------
    public static final long GLIDE_MS=80;
    /** Off: every bar jumps (FloatService turns it off while /sdcard/i30pd_float_noglide exists, for a side-by-side look). */
    public static boolean glideOn=true;
    private static final int GLIDES=10;   // cells 0..7, the 가사 bar (LYRIC_GLIDE) and the rpm bar
    static final int LYRIC_GLIDE=GLIDES-2;
    private static final float[] gFrom=new float[GLIDES],gTo=new float[GLIDES];private static final long[] gAt=new long[GLIDES];private static long drawNow;
    static{java.util.Arrays.fill(gTo,Float.NaN);}
    /** The bar position (0..1) to draw for slot i now: the target itself in a still picture, when off, at the first reading or with
     *  no reading; otherwise on its way from where it was shown when the target moved. */
    static float glide(int i,float f){
        if(still||!glideOn||i<0||i>=GLIDES){return f;}
        if(Float.isNaN(f)){gTo[i]=Float.NaN;return f;}
        if(Float.isNaN(gTo[i])){gTo[i]=f;gFrom[i]=f;gAt[i]=0;return f;}
        if(Math.abs(f-gTo[i])>1e-4f){gFrom[i]=glided(i,drawNow);gTo[i]=f;gAt[i]=drawNow;}
        return glided(i,drawNow);
    }
    private static float glided(int i,long now){
        if(gAt[i]==0)return gTo[i];float t=Math.max(0,Math.min(1,(now-gAt[i])/(float)GLIDE_MS));t=1-(1-t)*(1-t);
        return gFrom[i]+(gTo[i]-gFrom[i])*t;}
    /** A bar is still on its way: the window keeps drawing every frame until it lands. */
    public static boolean gliding(long now){
        if(!glideOn)return false;for(int i=0;i<GLIDES;i++)if(gAt[i]!=0&&!Float.isNaN(gTo[i])&&now-gAt[i]<GLIDE_MS)return true;return false;}
    /** Samples in a cell's line graph (the host tests). */
    static int samples(int k){return histN[k];}
    /** Adds the cell's value to its line graph once every HIST_MS (called on every draw; the peaks: Peaks.feed). */
    static void record(int k,int sig,float v,long now){
        if(special(sig))return;   // the cell's reading is recorded by tick meanwhile
        if(histSig[k]!=sig||histN[k]>0&&Math.abs(now-histAt[k])>HIST_GAP_MS){histSig[k]=sig;histN[k]=0;histHead[k]=0;histAt[k]=0;}   // a new signal, a gap, or the clock far back (a few ms: track's state after tick's own clock): start over
        if(histN[k]>0&&now-histAt[k]<HIST_MS)return;
        histAt[k]=now;hist[k][histHead[k]]=v;histHead[k]=(histHead[k]+1)%HIST;if(histN[k]<HIST)histN[k]++;
    }

    /** Records the cells without drawing (the dashboard's own frame, while the window is down), so the line graph
     *  has no hole (the peaks come from engineMain, the window up or not). */
    public static void track(int n,Telemetry.Sample[] q,VehicleProfile prof,long now){gearProf=prof;
        for(int i=0;i<n;i++){int sig=now(signal(i,prof),q);record(i,sig,value(q,sig),now);}
    }
    private static int lastLook;
    /** Every frame tick: records the line graphs and says whether the window would look different from the last tick
     *  (text, colour, bar end to the pixel, a new line-graph sample), so an unchanged window is not drawn again. */
    /** The shown text of a value as an int for the change hash (Tiles.textKey), no string built. */
    private static int key(int sig,float v){if(train(sig))return trainKey(sig,v);if(calc(sig))return Float.isNaN(v)?Integer.MIN_VALUE:Float.isInfinite(v)?Integer.MAX_VALUE:Math.round(v*CALC_POW[sig-FloatSettings.ECO_NOW]);
        long k=Tiles.textKey(fmt(sig),v);return (int)(k^(k>>>32));}
    public static boolean tick(int n,int size,Telemetry.Sample[] q,VehicleProfile prof,long now){gearProf=prof;Peaks.feed(q,now);
        {CarEngine.CarState cs=CarEngine.state;if(cs!=null)ColdRpm.shown=cs.cold;}   // 냉간 한계 for the rpm lanes (FloatLayouts.lane)
        int h=17;h=h*31+ColdRpm.shown;h=h*31+skinNow();h=h*31+(carDay()?1:0);h=h*31+alpha;h=h*31+color;h=h*31+Theme.current().id.hashCode();h=h*31+Theme.modeAccent();
        int s0=shape==OFF?lastShape:shape;cam=shape>OFF?SpeedCam.current(now):SpeedCam.NONE;tun=shape>OFF?TunnelAlert.shared().shown(now):TunnelAlert.NONE;int cc=camCell(s0,n);
        for(int i=0;i<n;i++){int sig=now(signal(i,prof),q);float v=value(q,sig),f=frac(sig,v);record(i,sig,v,now);
            if(i==cc){h=h*31+(cam.on?CAM+SpeedCam.key(cam):tun!=TunnelAlert.NONE?TUN+tun:ICE+Wx.version);continue;}   // 단속 표시 칸: the camera (or 노면 결빙) instead of the reading (still recorded)
            if(sig==WX)h=h*31+Wx.version;if(sig==BAT4)h=h*31+batKey(q);
            h=h*31+sig;h=h*31+key(sig,v);if(sig==DCT2)h=h*31+valText(q,sig,v).hashCode();h=h*31+level(sig,v);h=h*31+graphs[i];
            h=h*31+(Float.isNaN(f)?-1:Math.round(Math.max(0,Math.min(1,f))*cellW(CARD,size)));
            if(graphs[i]==LINE)h=h*31+histHead[i]*64+histN[i];
            float pk=peak(sig);if(!Float.isNaN(pk))h=h*31+key(sig,pk);
            if(quad(sig)){quadTexts(q,sig);for(int w=0;w<4;w++)h=h*31+QV[w].hashCode()+QL[w]+QT[w].hashCode()*7;}}
        int s=shape==OFF?lastShape:shape;
        h=h*31+shiftStep(q,prof,now);   // the shift light on the window's edge
        h=h*31+Math.round(sides(q,prof,now)*8);   // 풀림 표시
        if(s==PILL||s==GEARBOX||s==SHIFT||s==WEDGE||s==TOWER||s==VRPM||s==VCAP){Telemetry.Sample rm=q[0],gm=q[8];float rf=rm!=null&&rm.valid?Tiles.fraction(0,rm.value):Float.NaN;
            h=h*31+(Float.isNaN(rf)?-1:Math.round(Math.max(0,Math.min(1,rf))*120));h=h*31+(gm!=null&&gm.valid?key(8,gm.value):0);
            Telemetry.Sample sm=q.length>Telemetry.GEAR_SELECTOR?q[Telemetry.GEAR_SELECTOR]:null;h=h*31+(sm!=null&&sm.valid?(int)sm.value+1:0);}   // P / R / N come from the selector
        if(pstrip(s)){Telemetry.Sample rm=q[0],pm=q.length>Telemetry.POWER?q[Telemetry.POWER]:null;h=h*31+(rm!=null&&rm.valid?Math.round(rm.value/60):-1)+PowerCurve.shared().version*7+PowerCurve.shared().confVersion*5+(pm!=null&&pm.valid?Math.round(pm.value):-1)*13;}   // the tick on the band and the PS
        if(s==LYRICS){int sig=lyricBar;float v=value(q,sig),f=frac(sig,v);   // the 가사 bar: its text, colour and end to the pixel
            h=h*31+sig;h=h*31+key(sig,v);h=h*31+level(sig,v);h=h*31+lyricSize;h=h*31+(Float.isNaN(f)?-1:Math.round(Math.max(0,Math.min(1,f))*FloatMusic.LW*kOf(size)));}
        if(s==MUSIC)h=h*31+gear(q).hashCode();   // its gear letter: no cell of its own
        if(musical(s)||strip(s))h=h*31+FloatMusic.key(strip(s)?now:-1);   // a scrolling 음악 띠 line is FloatMusic.due's (its own vsyncs)
        if((s==VRPM||s==VCAP)&&musicStrip)h=h*31+(vrMusic(s)?FloatMusic.key(now):7);
        h=h*31+s;boolean changed=h!=lastLook;lastLook=h;return changed;
    }

    private FloatPanel(){}
    /** Columns of a shape with n cells: a card is 2 wide from 2 cells, the strip one row, the side one column. */
    public static int cols(int shape,int n){return shape==STRIP?n:shape==SIDE?1:Math.min(2,n);}
    public static int rows(int shape,int n){return (n+cols(shape,n)-1)/cols(shape,n);}
    public static int cellW(int shape,int size){return Math.round((round(shape)?GAUGE:CELL_W)*kOf(size));}
    public static int cellH(int shape,int size){return Math.round((round(shape)?GAUGE:CELL_H)*kOf(size));}
    public static int width(int shape,int n,int size){return shape<=OFF?0:shape==MUSIC?Math.round(FloatMusic.W*kOf(size)):shape==LYRICS?Math.round(FloatMusic.LW*kOf(size)):layout(shape)?Math.round(FloatLayouts.w(shape,n)*kOf(size)):cols(shape,n)*cellW(shape,size);}
    /** The window's height: the body, and the 음악 띠 under it when that is on. */
    public static int height(int shape,int n,int size){return bodyH(shape,n,size)+(strip(shape)?Math.round((FloatMusic.STRIP_H+FloatMusic.GAP)*kOf(size)):0)+(pstrip(shape)?Math.round((PSTRIP_H+FloatMusic.GAP)*kOf(size)):0);}
    private static int bodyH(int shape,int n,int size){return shape<=OFF?0:shape==MUSIC?Math.round(FloatMusic.H*kOf(size)):shape==LYRICS?Math.round(FloatMusic.LH*kOf(size)):layout(shape)?Math.round(FloatLayouts.h(shape,n)*kOf(size)):rows(shape,n)*cellH(shape,size);}
    /** Each shown cell's rectangle in the window (l, t, r, b of outW x outH): taps and the settings' outline. */
    public static float[][] cellRects(int shape,int n,int size){int u=used(shape,n);float[][] o=new float[u][];float k=kOf(size);
        for(int i=0;i<u;i++){if(layout(shape)||musical(shape)){float[] b=shape==MUSIC?FloatMusic.rect(n,i):shape==LYRICS?FloatMusic.lrect():FloatLayouts.rect(shape,n,i);o[i]=new float[]{b[0]*k,b[1]*k,b[2]*k,b[3]*k};}
            else{int cols=cols(shape,n),cw=cellW(shape,size),ch=cellH(shape,size);o[i]=new float[]{(i%cols)*cw,(i/cols)*ch,(i%cols+1)*cw,(i/cols+1)*ch};}}
        float zx=outX(shape,n,size),zy=outY(shape,n,size);for(float[] b:o){b[0]*=zx;b[1]*=zy;b[2]*=zx;b[3]*=zy;}return o;}
    private static int clampSize(int s){return Math.max(0,Math.min(SIZES.length-1,s));}
    /** Where the window starts (screen 800 × 480, below the 52 px status bar): the card and the side column top right, the strip bottom middle. */
    private static boolean bottom(int s){return s==STRIP||s==PILL||s==SHIFT||s==TICK;}
    public static int defaultX(int shape,int n,int size){return bottom(shape)?(800-outW(shape,n,size))/2:800-outW(shape,n,size)-8;}
    public static int defaultY(int shape,int n,int size){return shape==VRPM||shape==VCAP?(480-outH(shape,n,size))/2:bottom(shape)?480-outH(shape,n,size)-10:62;}
    /** The next cell count after the current one (1, 2, 4, 1 ...). */
    public static int nextCount(int n){return n>=4?1:n>=2?4:2;}
    /** The signal cell k shows: its choice, or the automatic one when it has none or this car lacks it (a DPF value on a
     *  petrol, the DCT clutches on a 6MT). */
    public static int signal(int k,VehicleProfile p){return resolve(cells[k],k,p);}
    // ---- 타이어 4개: one cell with all four wheels (pressure or temperature) -------------------------------------------
    public static final int QUAD_P=2000,QUAD_T=2001;
    public static boolean quad(int s){return s==QUAD_P||s==QUAD_T;}
    /** DCT 클러치: both 7DCT clutches in one cell (odd · even °C); its bar, warning and peak follow the hotter one. */
    public static final int DCT2=Peaks.DCT2;
    /** A cell choice that is not one signal (4 wheels, both clutches), saved like a real one. */
    public static boolean pseudo(int s){return quad(s)||s==DCT2||calc(s)||s==WX||train(s)||s==BAT4;}
    private static String unit0(int s){return unit(s);}
    /** Wheel w (0 FL, 1 FR, 2 RL, 3 RR) of a 4-wheel cell. */
    public static int quadSig(int s,int w){return (s==QUAD_P?Telemetry.TPMS_FL:Telemetry.TIRE_TEMP_FL)+w;}
    /** The signal a cell formats and scales with: a wheel for the 4-wheel cells. */
    static int fmt(int s){return s==BAT4?Telemetry.BAT_VOLTAGE:quad(s)?quadSig(s,0):s==DCT2?Telemetry.CLUTCH_ODD:s==CAM?7:s==ICE||s==WX||s==TUN?Telemetry.AMBIENT:train(s)?8:calc(s)?(s<=FloatSettings.FUEL_COST?Telemetry.AVG_FUEL:7):s;}   // a 계산 값: its group's reading (연료 → 평균 연비, 기록 → 속도) for the lists; its text, unit and scale are its own (calcText ...)
    public static boolean available(int s,VehicleProfile p){return train(s)?trainOn(s,p):Tiles.available(s==BAT4?Telemetry.BAT_SOC:fmt(s),p);}
    public static int groupOf(int s){return Tiles.groupOf(fmt(s));}
    /** A cell's value: the reading, or for 4 wheels the lowest pressure / the highest temperature. */
    static float value(Telemetry.Sample[] q,int sig){
        if(sig==CAM)return cam.on?(cam.section()?cam.avg:cam.metres):Float.NaN;
        if(calc(sig))return calcValue(q,sig);
        if(train(sig))return trainValue(q,sig);
        if(sig==ICE||sig==WX||sig==TUN)return Float.NaN;   // 날씨: texts only (Wx), the change test takes Wx.version
        if(sig==DCT2){float a=value(q,Telemetry.CLUTCH_ODD),b=value(q,Telemetry.CLUTCH_EVEN);return Float.isNaN(a)?b:Float.isNaN(b)?a:Math.max(a,b);}
        if(sig==BAT4)return value(q,Telemetry.BAT_VOLTAGE);
        if(!quad(sig)){if(sig<0||sig>=q.length)return Float.NaN;Telemetry.Sample m=q[sig];return m!=null&&m.valid?Telemetry.displayValue(sig,m.value):Float.NaN;}   // as the dashboard shows it: corrected speed, steering sign
        float r=Float.NaN;for(int w=0;w<4;w++){Telemetry.Sample m=q[quadSig(sig,w)];if(m==null||!m.valid)continue;float v=m.value;r=Float.isNaN(r)?v:sig==QUAD_P?Math.min(r,v):Math.max(r,v);}
        return r;}
    /** A cell's value as shown: both clutches as "odd·even", else the reading's text. */
    static String valText(Telemetry.Sample[] q,int sig,float v){
        if(sig==CAM)return camVal();
        if(calc(sig))return calcText(sig,v);
        if(train(sig))return trainText(sig,v);
        if(sig==TUN)return com.veloster.i18n.UiText.t(tun==TunnelAlert.EXIT?"외기로":"내기");
        if(sig==ICE||sig==WX)return Wx.tempNum;
        if(sig>=Telemetry.DCT_LIFE_ODD&&sig<=Telemetry.DCT_LIFE_LOW&&!Float.isNaN(v))return Telemetry.format("%.0f",v);   // a narrow cell: whole percent
        if(sig!=DCT2||q==null)return Tiles.text(fmt(sig),v);
        return Tiles.text(Telemetry.CLUTCH_ODD,value(q,Telemetry.CLUTCH_ODD))+"·"+Tiles.text(Telemetry.CLUTCH_EVEN,value(q,Telemetry.CLUTCH_EVEN));}
    /** The longest text a cell's number takes (digits as 0): its size and its unit's place come from this, not from the number shown
     *  now, so 740 → 1000 rpm changes neither (owner 12-22). Null for words (gears, ON / OFF). Constants: no string built in a frame. */
    static String wide(int sig){if(!memo(sig))return wideOf(sig);if(!mWideIn[sig]){mWideIn[sig]=true;mWide[sig]=wideOf(sig);}return mWide[sig];}
    private static String wideOf(int sig){
        if(quad(sig)||sig==TUN||sig==READY)return null;
        if(sig==SLIP2)return "0000·0000•";if(sig==UPDN)return "0000·0000";if(sig==DCT2)return "000·000";
        switch(sig){case FloatSettings.TRIP_KM:return "000.0";case FloatSettings.FUEL_COST:return "00,000";case FloatSettings.CORNER_G:return "0.00";
            case FloatSettings.ECO_NOW:case FloatSettings.ECO_TRIP:return "00.0";case FloatSettings.ZERO100:return "00.00";
            case Telemetry.BOOST:case 11:case 12:return "+0.00";case Telemetry.STEERING:return "+000.0";case Telemetry.YAW:case Telemetry.BAT_CURRENT:return "+00.0";case Telemetry.STEER_TORQUE:return "+0.0";
            case Telemetry.TORQUE:return Telemetry.torqueUnit==1?"00.0":"000";case Telemetry.GRADE:return Telemetry.gradeUnit==1?"+00.0":"+00";case 10:return "000.0";case Telemetry.DPF_SOOT:return "00.0";case Telemetry.SPARK:return "-00";
            case Telemetry.DPF_SINCE_KM:return "0000";case Telemetry.RANGE:return "000";}
        String u=unit(sig);
        return "rpm".equals(u)?"0000":"psi".equals(u)?"00":"V".equals(u)||"L/h".equals(u)||"km/L".equals(u)||"kPa".equals(u)?"00.0"
            :"°C".equals(u)||"%".equals(u)||"km/h".equals(u)||"PS".equals(u)||"°/s".equals(u)||"m".equals(u)?"000":null;}
    static final String[] QV=new String[4];static final int[] QL=new int[4];
    /** With the pressures (QUAD_P): each wheel's temperature ("21°"), or "" until the BCM has answered. */
    static final String[] QT=new String[4];
    /** What QV / QL / QT were last built for (bits of the four values, then the four temperatures): built again only when one changes. */
    private static final int[] qFor=new int[8];private static int qForSig=-1;
    private static int bits(Telemetry.Sample m){return Float.floatToIntBits(m!=null&&m.valid?m.value:Float.NaN);}
    private static boolean quadKept(Telemetry.Sample[] q,int sig){boolean kept=qForSig==sig;qForSig=sig;
        for(int w=0;w<4;w++){int v=bits(q[quadSig(sig,w)]),t=sig==QUAD_P?bits(q[Telemetry.TIRE_TEMP_FL+w]):0;if(v!=qFor[w]||t!=qFor[4+w]){qFor[w]=v;qFor[4+w]=t;kept=false;}}
        return kept;}
    /** The four wheels' texts and levels into QV / QL. */
    static void quadTexts(Telemetry.Sample[] q,int sig){if(quadKept(q,sig))return;for(int w=0;w<4;w++){int s=quadSig(sig,w);Telemetry.Sample m=q[s];float v=m!=null&&m.valid?m.value:Float.NaN;QV[w]=Tiles.text(s,v);QL[w]=Tiles.level(s,v);
        Telemetry.Sample t=sig==QUAD_P?q[Telemetry.TIRE_TEMP_FL+w]:null;QT[w]=t!=null&&t.valid&&!Float.isNaN(t.value)?Tiles.tyreTemp(t.value)+"°":"";}}
    /** The four wheels on one line (FL FR RL RR), for small places. */
    public static String inline(Telemetry.Sample[] q,int sig){quadTexts(q,sig);return QV[0]+" "+QV[1]+" · "+QV[2]+" "+QV[3];}
    /** 세로 띠 + RPM's own 자동 (it has the rpm as its bar, so no rpm row): boost, coolant, the four tyres, intake (diesel: soot),
     *  battery, outside air, and in the box under them (shown while no track plays) the range left, short enough for the large box. */
    public static final int[] AUTO_VR_PETROL={Telemetry.BOOST,2,QUAD_P,QUAD_T,DCT2,Telemetry.INTAKE,Telemetry.RANGE,Telemetry.ENGINE_LOAD,Telemetry.AVG_FUEL},
        AUTO_VR_DIESEL={Telemetry.BOOST,2,QUAD_P,QUAD_T,DCT2,Telemetry.DPF_SOOT,Telemetry.RANGE,Telemetry.ENGINE_LOAD,Telemetry.AVG_FUEL};
    public static int resolve(int c,int k,VehicleProfile p){c=Telemetry.pick(c);boolean diesel=p!=null&&p.fuel==VehicleProfile.Fuel.DIESEL;
        if(c>=0&&(p==null||available(c,p)))return c;
        int s=shape==OFF?lastShape:shape;int[] a=s==VRPM?(diesel?AUTO_VR_DIESEL:AUTO_VR_PETROL):s==VCAP?(diesel?AUTO_VC_DIESEL:AUTO_VC_PETROL):diesel?AUTO_DIESEL:AUTO_PETROL;
        int j=0;for(int x:a)if(p==null||available(x,p)){if(j==k)return x;j++;}   // a reading this car lacks (no DCT clutches on a 6MT) gives its place to the next
        return a[Math.min(k,a.length-1)];}
    /** 세로 캡슐's own 자동: boost in the dial, then coolant, tyre pressures, both DCT clutches, tyre temperatures, intake (diesel: soot); a playing track takes the last two rows. */
    public static final int[] AUTO_VC_PETROL={Telemetry.BOOST,2,QUAD_P,DCT2,QUAD_T,Telemetry.INTAKE,Telemetry.ENGINE_LOAD,Telemetry.AVG_FUEL,Telemetry.RANGE},
        AUTO_VC_DIESEL={Telemetry.BOOST,2,QUAD_P,DCT2,QUAD_T,Telemetry.DPF_SOOT,Telemetry.ENGINE_LOAD,Telemetry.AVG_FUEL,Telemetry.RANGE};
    // ---- 변속 알림: like the tacho's shift dots, every shape's edge (a border and a coloured glow inside it) warms from yellow to red
    // over the last SHIFT_SPAN rpm before the shift point (설정 → RPM), then flashes the dots' blue at it -----------------------------
    /** 설정 → RPM's shift point as saved (0 = the powertrain's default); read with the window's other choices. */
    public static volatile int shiftTarget;
    /** SHIFT_FLASH: the flash at the shift point, a warning orange (was the dots' blue, which read as the theme's edge), apart from
     *  the warming red and the coolant warning's red text. */
    static final int SHIFT_SPAN=1000,SHIFT_YEL=0xffffd23f,SHIFT_RED=0xffff3b30,SHIFT_FLASH=0xffff7a00;
    /** How near the shift point: 0..1 over the last SHIFT_SPAN rpm, 1 or more at it; NaN below that, or with no gear above. */
    static float shiftLevel(Telemetry.Sample[] q,VehicleProfile prof){
        if(prof==null||q==null||q.length<9)return Float.NaN;Telemetry.Sample rm=q[0],gm=q[8];
        if(rm==null||!rm.valid||gm==null||!gm.valid||Float.isNaN(rm.value)||Float.isNaN(gm.value))return Float.NaN;
        int g=(int)gm.value;if(g<1||g>=prof.topGear)return Float.NaN;
        float f=(rm.value-(ShiftGuide.target(shiftTarget,prof)-SHIFT_SPAN))/SHIFT_SPAN;return f<0?Float.NaN:f;}
    static boolean flashOn(long now){return now%180<90;}
    /** What the edge shows, for the change test: 0 nothing, 1..13 the warming steps, 20 / 21 the flash off / on. */
    static int shiftStep(Telemetry.Sample[] q,VehicleProfile prof,long now){
        float f=shiftLevel(q,prof);return Float.isNaN(f)?0:f>=1?(flashOn(now)?21:20):1+Math.round(f*12);}
    /** The edge round the window's body (w x h) at shift level f: the pill's round ends, the corner shape otherwise. A 3 px border,
     *  then GLOW rings inside it fading out, so the window looks lit from its rim (rings, not a gradient: the same on the car and host). */
    private static void shiftEdge(Canvas c,int shape,float w,float h,float k,float f,long now){
        int col;float a;
        boolean fl=f>=1;if(fl){if(!flashOn(now))return;col=SHIFT_FLASH;a=1;}
        else{float t=Math.max(0,Math.min(1,f));col=mix(SHIFT_YEL,SHIFT_RED,t);a=.3f+.7f*t;}
        float sw=(fl?4:3)*k,rad=radius(shape,w,h,k);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(sw);p.setColor(withAlpha(col,a));r.set(sw/2,sw/2,w-sw/2,h-sw/2);c.drawRoundRect(r,rad,rad,p);
        final int GLOW=6;float rw=2*k;p.setStrokeWidth(rw);
        for(int i=0;i<GLOW;i++){float in=sw+rw*(i+.5f),rr=Math.max(0,rad-in+sw/2);p.setColor(withAlpha(col,a*.42f*(1-i/(float)GLOW)));
            r.set(in,in,w-in,h-in);c.drawRoundRect(r,rr,rr,p);}
        p.setStyle(Paint.Style.FILL);}
    private static int mix(int x,int y,float t){int o=0xff000000;for(int s=0;s<24;s+=8){int a=(x>>s)&255,b=(y>>s)&255;o|=Math.round(a+(b-a)*t)<<s;}return o;}
    private static int withAlpha(int c,float a){return Math.round(255*Math.max(0,Math.min(1,a)))<<24|c&0xffffff;}
    /** The reading groups a cell can choose from on this car (Tiles.GROUPS indices, single readings only). */
    public static int[] groups(VehicleProfile p){return Tiles.groups(p,false);}
    public static int[] group(int g,VehicleProfile p){int[] base=Tiles.group(g,p,false);
        int[] lead=g==Tiles.groupOf(Telemetry.TPMS_FL)?new int[]{QUAD_P,QUAD_T}:g==Tiles.groupOf(Telemetry.CLUTCH_ODD)?new int[]{DCT2}:g==Tiles.groupOf(Telemetry.AMBIENT)?new int[]{WX}:g==Tiles.groupOf(Telemetry.BAT_VOLTAGE)&&(p==null||available(BAT4,p))?new int[]{BAT4}:null;   // the tyre group starts with the 4-wheel cells, the clutch group with both clutches in one
        int[] tail=g==Tiles.groupOf(Telemetry.AVG_FUEL)?ECO_CALC:g==Tiles.groupOf(7)?DRIVE_CALC:g==Tiles.groupOf(8)?TRAIN:null;   // 계산 값 after their group's readings
        if(lead==null&&tail==null)return base;if(lead==null)lead=new int[0];if(tail==null)tail=new int[0];int n=0;int[] o=new int[base.length+lead.length+tail.length];
        for(int s:lead)if(p==null||available(s,p))o[n++]=s;for(int s:base)if((tail!=TRAIN||s!=Telemetry.DCT_LIFE_LOW)&&(lead.length==0||lead[0]!=BAT4||s!=Telemetry.TAIL_LAMP))o[n++]=s;for(int s:tail)if(p==null||available(s,p))o[n++]=s;
        int[] r=new int[n];System.arraycopy(o,0,r,0,n);return r;}   // 클러치 잔량 최저 left out: a 7DCT's 변속·구동 would be 16, the sheet holds S_MAX_VALUES; 미등 for 배터리 종합 the same way (a cell already showing it keeps it)
    /** The next choice for a cell: automatic, then CHOICES in order, then automatic again. */
    public static int next(int current){if(current<0)return CHOICES[0];for(int i=0;i<CHOICES.length;i++)if(CHOICES[i]==current)return i+1<CHOICES.length?CHOICES[i+1]:-1;return -1;}
    /** A reading's name and longest text, asked for by every cell several times a frame: looked up again only when the language, a unit
     *  or the charge's own name (참고) changes. The pseudo readings (camera, weather, 배터리 종합 ...) are not kept. */
    private static final String[] mLabel=new String[Telemetry.LABELS.length],mWide=new String[Telemetry.LABELS.length];private static final boolean[] mWideIn=new boolean[Telemetry.LABELS.length];
    private static String mLang,mSoc;private static int mUnits=-1;
    private static int units(){return Telemetry.torqueUnit*8+Telemetry.gradeUnit;}
    private static boolean memo(int sig){
        if(sig<0||sig>=mLabel.length)return false;
        String g=com.veloster.i18n.UiText.language(),soc=Telemetry.name(Telemetry.BAT_SOC);int u=units();
        if(!g.equals(mLang)||soc!=mSoc||u!=mUnits){mLang=g;mSoc=soc;mUnits=u;java.util.Arrays.fill(mLabel,null);java.util.Arrays.fill(mWideIn,false);}
        return true;}
    /** The name as the window shows it (translated). */
    static String label(int sig){if(!memo(sig))return labelOf(sig);String s=mLabel[sig];return s!=null?s:(mLabel[sig]=labelOf(sig));}
    private static String labelOf(int sig){return sig==BAT4?com.veloster.i18n.UiText.t("배터리"):sig==CAM?camLabel():sig==WX?com.veloster.i18n.UiText.t(Wx.name):com.veloster.i18n.UiText.t(name(sig));}
    public static String name(int sig){if(sig==DCT2)return "DCT 클러치";if(sig==BAT4)return "배터리 종합";if(sig==WX)return "날씨";if(sig==ICE)return "노면 결빙";if(sig==TUN)return "터널";if(calc(sig))return FloatSettings.calcName(sig);if(train(sig))return TRAIN_NAMES[sig-READY];if(sig==QUAD_P)return "타이어 공기압";if(sig==QUAD_T)return "타이어 온도";if(sig<0||sig>=Telemetry.LABELS.length)return "—";for(int i=0;i<CHOICES.length;i++)if(CHOICES[i]==sig)return CHOICE_NAMES[i];return Telemetry.name(sig);}

    private static final Paint p=new Paint(3);private static final RectF r=new RectF();
    private static final int WARM=0xffffaa3c,HOT=0xffff4b3c;
    /** This frame's colours: N palette values, which Theme.map turns into the theme's. */
    static int BG,EDGE,DIV,TXT,MUT,TRACK,ACC;
    /** B (Look, owner 12-19): the cells' faces, the value's thin type and the name's regular one. */
    static int CELLF;static Typeface VF=Typeface.DEFAULT_BOLD,LF=Typeface.DEFAULT;
    private static void colours(){
        Look.sync(!carDay());int al=ALPHAS[Math.max(0,Math.min(ALPHAS.length-1,alpha))]<<24;   // warm grey faces, no frame but a hairline, the theme's accent only
        BG=Look.S1&0xffffff|al;CELLF=Look.S2&0xffffff|al;EDGE=Look.LINE;DIV=Look.LINE;TXT=Look.TEXT;MUT=Look.TEXT2;TRACK=Look.S3;
        ACC=color==COLOR_WHITE?Look.TEXT:color==COLOR_THEME?Look.accent():0xffa4d9ef;VF=TachoCluster.light();
        if(!carDay())EDGE=mix(EDGE,0xffffffff,.15f);   // a dark map at night: the window keeps its outline
    }
    /** The window's body and its 1 px edge, round (Look.R_CARD). */
    static void outline(Canvas c,float w,float h,float k,int fill,int line){
        float a=Math.min(Look.R_CARD*k,Math.min(w,h)/2);
        p.setStyle(Paint.Style.FILL);p.setColor(fill);r.set(0,0,w,h);c.drawRoundRect(r,a,a,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(line);r.set(.5f,.5f,w-.5f,h-.5f);c.drawRoundRect(r,a,a,p);
        p.setStyle(Paint.Style.FILL);
    }
    private static final int[] SIG=new int[MAX_CELLS],G=new int[MAX_CELLS];
    private static final FloatSkin.Cell[] LCELLS={new FloatSkin.Cell(),new FloatSkin.Cell(),new FloatSkin.Cell(),new FloatSkin.Cell(),new FloatSkin.Cell(),new FloatSkin.Cell(),new FloatSkin.Cell()};
    /** A cell's texts and scale positions for a skin or a layout. */
    private static void fillCell(FloatSkin.Cell d,int i,int sig,float v,int g,boolean first){float pk=peak(sig);
        boolean ko="ko".equals(com.veloster.i18n.UiText.language()),en=!ko||skinNow()==FloatSkin.PIXEL;   // skins in Korean too; only the 8-bit font keeps English
        d.name=label(sig);if(en){d.en=com.veloster.i18n.UiText.en(name(sig)).toUpperCase(java.util.Locale.US);d.es=FloatSkin.shortEn(d.en);}
        d.val=valText(LAST_Q,sig,v);d.unit=unit(sig);d.wide=wide(sig);d.f=glide(i,frac(sig,v));d.lv=level(sig,v);
        d.zero=zero(sig);d.tilt=sig==Telemetry.GRADE?v:Float.NaN;d.pk=Float.isNaN(pk)?null:Tiles.text(fmt(sig),pk);d.pf=Float.isNaN(pk)?Float.NaN:frac(sig,pk);
        d.first=first;d.bat=sig==BAT4?LAST_Q:null;d.bar=g!=NUM&&!special(sig)&&d.bat==null;d.quad=null;d.rpm=sig==0;   // rpm: the cell carries the 냉간 한계 on its bar or ring (0..8000, Tiles.fraction)
        if(en&&sig==WX){d.en=com.veloster.i18n.UiText.en(Wx.name).toUpperCase(java.util.Locale.US);d.es=d.en;}
        if(en&&sig==CAM){d.en=d.name.replace(com.veloster.i18n.UiText.t(cam.section()?"구간단속":"단속"),cam.section()?"ZONE":"CAM");d.es=d.en;}
        d.sn=ko?d.name:d.en;if(d.bat!=null)d.en="BATTERY";
        if(quad(sig)){quadTexts(LAST_Q,sig);System.arraycopy(QV,0,d.q4,0,4);System.arraycopy(QL,0,d.l4,0,4);System.arraycopy(QT,0,d.t4,0,4);d.quad=d.q4;d.val=QV[0]+" "+QV[1]+" · "+QV[2]+" "+QV[3];d.f=Float.NaN;d.lv=0;
            int w=quadWorst(LAST_Q,sig);if(w<0){d.qmin="—";d.qmW=-1;d.qf=Float.NaN;d.qlv=0;}
            else{if(d.qmW!=w||!QV[w].equals(d.qmV)){d.qmW=w;d.qmV=QV[w];d.qmin=WHEELS[w]+" "+QV[w];}d.qf=glide(i,frac(sig,v));d.qlv=QL[w];}}}
    static final String[] WHEELS={"FL","FR","RL","RR"};
    /** The wheel a 4-wheel cell's value is (the lowest pressure, the highest temperature), -1 for none yet. */
    static int quadWorst(Telemetry.Sample[] q,int sig){int b=-1;float r=0;
        for(int w=0;w<4;w++){Telemetry.Sample m=q[quadSig(sig,w)];if(m==null||!m.valid||Float.isNaN(m.value))continue;float v=m.value;
            if(b<0||(sig==QUAD_P?v<r:v>r)){b=w;r=v;}}
        return b;}
    /** Draws the window (shape, n cells, size) at 0,0 from the samples (index = signal). */
    private static VehicleProfile gearProf;
    /** The gear as the dashboard pages show it (P / R / N from the selector, M4 in the manual gate), "-" for none. */
    static String gear(Telemetry.Sample[] q){
        Telemetry.Sample g=q[8],s=q.length>Telemetry.GEAR_SELECTOR?q[Telemetry.GEAR_SELECTOR]:null;float gv=g!=null&&g.valid?g.value:Float.NaN;
        if(gearProf==null)return Float.isNaN(gv)?"-":Tiles.text(8,gv);
        String t=Telemetry.gearText(gv,s!=null&&s.valid?s.value:Float.NaN,gearProf);return "—".equals(t)?"-":t;}
    /** Day/night: the last source ("oem", "lamp", "clock", "none"; null before the first look), when it was last judged, whether the first look is done. Main thread only: FloatService.run() (before tick), draw, and the dashboard settings pane (drawFloatPane, 1 Hz redraw) call dayNight; whichever comes first in a second does the work. */
    public static String dnSource;
    /** A new service adopts the current state at once. */
    public static void dayNightReset(){dnPrimed=false;}private static long dnAt;private static boolean dnPrimed;
    /** Judged once a second from the stock screen mode / illumination, the headlamps, then the clock; the first look is adopted at once (no night colours for 3 s after start). */
    public static void dayNight(Telemetry.Sample[] q,long now){
        if(dnPrimed&&now-dnAt<1000&&now>=dnAt)return;dnAt=now;
        boolean raw=rawNight(q,now);
        if(!dnPrimed){dnPrimed=true;DayNight.HOLD.night=raw;}else DayNight.HOLD.update(raw,now);}
    /** The night the next frame will be drawn in, before any frame has judged it (마지막 화면: HOLD starts at night): judged as dayNight's first look, nothing kept. Main thread. */
    static boolean nightAtStart(long now){return dnPrimed?DayNight.HOLD.night:rawNight(null,now);}
    /** As the car says now; dnSource with it. */
    private static boolean rawNight(Telemetry.Sample[] q,long now){
        Telemetry.Sample l=q!=null&&q.length>Telemetry.HEAD_LAMP?q[Telemetry.HEAD_LAMP]:null;int lamp=l!=null&&l.valid?(l.value>0?1:0):DayNight.UNKNOWN;
        java.util.Calendar cal=java.util.Calendar.getInstance();int phase=DayPhase.of(cal.get(java.util.Calendar.MONTH)+1,cal.get(java.util.Calendar.HOUR_OF_DAY)*60+cal.get(java.util.Calendar.MINUTE));
        int dim=DayNight.oemDim,il=DayNight.oemIllum;boolean bench=now<DayNight.benchDayUntil,raw=!bench&&DayNight.rawNight(dim,il,lamp,phase);   // bright bench: day
        dnSource=bench?"bench":DayNight.source(dim,il,lamp,phase);return raw;}
    public static void draw(Canvas c,int shape,int n,int size,Telemetry.Sample[] q,VehicleProfile prof,long now){
        dayNight(q,now);FloatMusic.frameStart();
        cam=shape>OFF?SpeedCam.current(now):SpeedCam.NONE;tun=shape>OFF?TunnelAlert.shared().shown(now):TunnelAlert.NONE;int cc=camCell(shape,n);
        for(int i=0;i<n;i++){SIG[i]=i==cc?(cam.on?CAM:tun!=TunnelAlert.NONE?TUN:ICE):now(signal(i,prof),q);G[i]=graphs[i];}
        gearProf=prof;
        draw(c,shape,n,size,q,SIG,G,0,true,now);
        float sl=shape>OFF?shiftLevel(q,prof):Float.NaN;
        if(!Float.isNaN(sl))shiftEdge(c,shape,width(shape,n,size),bodyH(shape,n,size),kOf(size),sl,now);
        else if(shape>OFF)sideLines(c,shape,width(shape,n,size),bodyH(shape,n,size),kOf(size),sides(q,prof,now));
    }
    // ---- 풀림 표시 (LaneOff, owner 2027-01-02): the page's two lines on the window's sides, with the 크루즈 · 차로 mark on; the shift light goes first
    static float sides(Telemetry.Sample[] q,VehicleProfile prof,long now){return Float.isNaN(shiftLevel(q,prof))?PitRenderer.laneSides(CarEngine.state,now):0;}
    private static void sideLines(Canvas c,int shape,float w,float h,float k,float a){
        if(a<=0)return;boolean day=carDay();float in=Math.max(radius(shape,w,h,k),8*k),t=4*k;if(h-2*in<h*.4f)in=h*.3f;
        p.setStyle(Paint.Style.FILL);p.setColor(withAlpha(day?0xffe07b00:Theme.current().map(PitRenderer.AMBER),day?a:a*.8f));
        r.set(0,in,t,h-in);c.drawRoundRect(r,t/2,t/2,p);r.set(w-t,in,w,h-in);c.drawRoundRect(r,t/2,t/2,p);}
    private static float radius(int shape,float w,float h,float k){return shape==PILL?h/2:shape==VCAP?w/2:Math.min(Look.R_CARD*k,Math.min(w,h)/2);}
    // ---- 계산 값 (owner 12-10, FloatSettings.CALC): the 에코 screen's trip (EcoCluster, ClusterRenderer.meters on the main
    // thread whatever is on screen) and the drive's records (CarEngine.stats, onMain). Read here on the main thread, as the
    // dashboard's own screens read them; the settings' example readings get example values. --------------------------------
    static boolean calc(int s){return FloatSettings.calc(s);}
    private static final int[] ECO_CALC={FloatSettings.ECO_NOW,FloatSettings.ECO_TRIP,FloatSettings.TRIP_KM,FloatSettings.FUEL_COST},
        DRIVE_CALC={FloatSettings.CORNER_SPEED,FloatSettings.CORNER_G,FloatSettings.ZERO100};
    /** Digits shown (as a power of ten) and the example value, in FloatSettings.CALC order. */
    private static final float[] CALC_POW={10,10,10,1,1,100,100},CALC_EX={14.2f,11.8f,23.4f,4120,47,.62f,7.84f};
    private static final String[] CALC_FMT={"%.1f","%.1f","%.1f","%,.0f","%.0f","%.2f","%.2f"};
    static float calcValue(Telemetry.Sample[] q,int sig){
        int i=sig-FloatSettings.ECO_NOW;if(q!=null&&q==demo)return CALC_EX[i];
        switch(sig){
            case FloatSettings.ECO_NOW:{float x=EcoCluster.nowKmL();return EcoCluster.l100&&!Float.isNaN(x)?(Float.isInfinite(x)?0:100/x):x;}   // ∞ = fuel cut
            case FloatSettings.ECO_TRIP:{float x=EcoCluster.tripKmL();return EcoCluster.l100&&!Float.isNaN(x)?100/x:x;}
            case FloatSettings.TRIP_KM:return TripSummary.driveKm;   // this drive's, as 80년대 · 워프 (all_dup 2A)
            case FloatSettings.FUEL_COST:return EcoCluster.cost(ClusterRenderer.ECO.prof);
            case FloatSettings.CORNER_SPEED:return CarEngine.stats.cornerMinSpeed;
            case FloatSettings.CORNER_G:return CarEngine.stats.cornerMaxLat;
            default:return CarEngine.stats.last[0];}
    }
    private static String calcText(int sig,float v){
        if(Float.isNaN(v))return "—";if(Float.isInfinite(v))return "∞";
        int i=sig-FloatSettings.ECO_NOW;if(i<2)v=Math.min(v,99.9f);return Telemetry.format(CALC_FMT[i],v);}
    private static String calcUnit(int sig){
        switch(sig){case FloatSettings.ECO_NOW:case FloatSettings.ECO_TRIP:return EcoCluster.l100?"L/100":"km/L";case FloatSettings.TRIP_KM:return "km";   // L/100km cut to the cells' unit column (레트로·야간: 4 to 5 letters)
            case FloatSettings.FUEL_COST:return com.veloster.i18n.UiText.t("원");case FloatSettings.CORNER_SPEED:return "km/h";case FloatSettings.CORNER_G:return "G";default:return "s";}
    }
    /** The bar: economy over 0..25 km/L (L/100km: 0..20, less is better but the bar still shows the number), the corner as its
     *  tile (0..240 km/h, 0..1.5 G); the trip, the money and the 0-100 have no scale (an empty bar, as 주행가능거리). */
    private static float calcFrac(int sig,float v){
        if(Float.isNaN(v))return Float.NaN;
        switch(sig){case FloatSettings.ECO_NOW:case FloatSettings.ECO_TRIP:return Float.isInfinite(v)?1:v/(EcoCluster.l100?20f:25f);
            case FloatSettings.CORNER_SPEED:return Tiles.fraction(Tiles.CORNER_MIN_SPEED,v);case FloatSettings.CORNER_G:return Tiles.fraction(Tiles.CORNER_MAX_LAT,v);default:return Float.NaN;}
    }
    // ---- 파워트레인 칸 (owner 12-11): the 파워트레인 screen's numbers (TrainCluster) as cells, worked out from the frame's readings
    // as that screen does (GearRpm: learned ratios, else the petrol tables), no new request. Numbers only, short for every skin. ------
    /** 대기 단: the gear the 7DCT has waiting on its other shaft. 클러치 슬립: both clutches' slip (odd·even rpm). 올림·내림: the rpm one
     *  gear up · one gear down at this speed. 레브 매칭: a 6MT's rpm one gear down (the blip's target). */
    public static final int READY=FloatSettings.READY,SLIP2=FloatSettings.SLIP2,UPDN=FloatSettings.UPDN,MATCH=FloatSettings.MATCH;
    static final int[] TRAIN=FloatSettings.TRAIN;
    static final String[] TRAIN_NAMES=FloatSettings.TRAIN_NAMES;
    public static boolean train(int s){return s>=READY&&s<=MATCH;}
    /** On this car: 대기 단 and 클러치 슬립 with the 7DCT's shafts (22 01A4), 레브 매칭 on a 6MT, the gear rpm where the ratios are known
     *  (a diesel once its gears have been driven: CarEngine.stats.ratios). */
    static boolean trainOn(int s,VehicleProfile p){
        if(s==READY||s==SLIP2)return Tiles.available(s==READY?Telemetry.DCT_SHAFT_ODD:Telemetry.DCT_SLIP_ODD,p);
        if(s==MATCH&&p.trans!=VehicleProfile.Trans.MT)return false;
        return !Float.isNaN(GearRpm.perKmh(p,CarEngine.stats.ratios,2));}
    private static final float[] PK=new float[9],TWO={Float.NaN,Float.NaN};
    /** 클러치 슬립: the clutch that drives (GearRpm.drives), set with TWO. */
    private static int slipDrives;
    private static final String[] GEARS={"—","1","2","3","4","5","6","7","8"};
    private static float raw(Telemetry.Sample[] q,int s){Telemetry.Sample m=s<q.length?q[s]:null;return m!=null&&m.valid?m.value:Float.NaN;}
    /** Gear g's rpm at this speed (to 50, as the screen), NaN for none or under 3 km/h. */
    private static float gearRpm(float kmh,int g){return g<1||g>=PK.length||Float.isNaN(PK[g])||!(kmh>=3)?Float.NaN:Math.round(kmh*PK[g]/50f)*50f;}
    /** The cell's value; a pair (클러치 슬립: odd, even; 올림·내림: up, down) also into TWO, read by its text and change key right after.
     *  대기 단: the gear (NaN none); 클러치 슬립: the larger slip; 올림·내림 and 레브 매칭: the rpm one gear down (their warning). */
    static float trainValue(Telemetry.Sample[] q,int sig){
        TWO[0]=TWO[1]=Float.NaN;
        if(q==null)return Float.NaN;
        if(q==demo){switch(sig){case READY:return 4;case SLIP2:TWO[0]=0;TWO[1]=850;slipDrives=1;return 850;default:TWO[0]=2400;TWO[1]=5050;return 5050;}}   // the settings' example: 3rd, 4th waiting
        if(sig==SLIP2){ObdSchedule.wantGears();float so=raw(q,Telemetry.DCT_SLIP_ODD),se=raw(q,Telemetry.DCT_SLIP_EVEN),g=raw(q,8);TWO[0]=Math.abs(so);TWO[1]=Math.abs(se);
            Telemetry.Sample go=Telemetry.DCT_GEAR_ODD<q.length?q[Telemetry.DCT_GEAR_ODD]:null;boolean fr=go!=null&&go.valid;   // valid: under GEARS_FRESH_MS old (Telemetry.staleMs)
            slipDrives=GearRpm.drives(raw(q,Telemetry.GEAR_SELECTOR),Float.isNaN(g)?0:(int)g,so,se,fr?raw(q,Telemetry.DCT_GEAR_ODD):Float.NaN,fr?raw(q,Telemetry.DCT_GEAR_EVEN):Float.NaN);
            return Float.isNaN(TWO[0])?TWO[1]:Float.isNaN(TWO[1])?TWO[0]:Math.max(TWO[0],TWO[1]);}
        VehicleProfile p=gearProf;if(p==null)return Float.NaN;
        GearRpm.fill(p,CarEngine.stats.ratios,PK);float g=raw(q,8),kmh=raw(q,7);int cur=Float.isNaN(g)?0:(int)g;
        if(cur<1||cur>p.topGear)return Float.NaN;
        if(sig==READY){ObdSchedule.wantGears();Telemetry.Sample go=Telemetry.DCT_GEAR_ODD<q.length?q[Telemetry.DCT_GEAR_ODD]:null;
            int r=GearRpm.waiting(cur,raw(q,Telemetry.DCT_GEAR_ODD),raw(q,Telemetry.DCT_GEAR_EVEN),go!=null&&go.valid,
                raw(q,Telemetry.DCT_SHAFT_ODD),raw(q,Telemetry.DCT_SHAFT_EVEN),PK);return r>0?r:Float.NaN;}
        TWO[0]=cur<p.topGear?gearRpm(kmh,cur+1):Float.NaN;TWO[1]=gearRpm(kmh,cur-1);
        return TWO[1];}
    /** For the 8-bit font where a value will not fit even at one dot a pixel (6 px a letter) in max px: every 4-digit rpm in
     *  thousands to one place (올림·내림 2400·5050 → 2.4·5.1), and where that is still too wide in hundreds (24·51).
     *  ponytail: hundreds read oddly, but only the 8-bit skin's narrowest slots at 작게 get them. Anything else as it is. */
    static String kilo(String s,float max){String t=kilo(s,false);return t.length()*6-1<=max?t:kilo(s,true);}
    static String kilo(String s,boolean hundreds){
        StringBuilder b=null;int i=0;
        while(i<s.length()){int j=i;while(j<s.length()&&Character.isDigit(s.charAt(j)))j++;
            if(j-i==4&&(i==0||s.charAt(i-1)!='.')&&(j==s.length()||s.charAt(j)!='.')){if(b==null)b=new StringBuilder(s.substring(0,i));
                int r=Math.round(Integer.parseInt(s.substring(i,j))/100f);if(hundreds)b.append(r);else b.append(r/10).append('.').append(r%10);}
            else if(b!=null)b.append(s,i,Math.max(j,i+1));
            i=Math.max(j,i+1);}
        return b==null?s:b.toString();}
    private static String num(float v){return Float.isNaN(v)?"—":Telemetry.format("%.0f",v);}
    private static String trainText(int sig,float v){
        if(sig==READY)return Float.isNaN(v)?"—":GEARS[Math.max(0,Math.min(8,(int)v))];
        if(sig==MATCH)return num(v);
        if(Float.isNaN(TWO[0])&&Float.isNaN(TWO[1]))return "—";
        int d=sig==SLIP2?slipDrives:0;
        return (d==1?"•":"")+num(TWO[0])+"·"+num(TWO[1])+(d==2?"•":"");}   // • beside the clutch that drives (owner 12-11), left odd, right even
    private static int trainKey(int sig,float v){
        if(sig==READY||sig==MATCH)return Float.isNaN(v)?Integer.MIN_VALUE:Math.round(v);
        return ((Float.isNaN(TWO[0])?-1:Math.round(TWO[0]))*65599+(Float.isNaN(TWO[1])?-1:Math.round(TWO[1])))*3+(sig==SLIP2?slipDrives:0);}
    /** The rpm one gear down: red at the redline (that downshift would over-rev), amber past the cold limit. */
    private static int trainLevel(int sig,float v){
        if(sig!=UPDN&&sig!=MATCH||Float.isNaN(v)||gearProf==null)return 0;
        int st=GearRpm.state(v,gearProf.redline,Float.POSITIVE_INFINITY,ColdRpm.shown);return st==GearRpm.OVER?2:st==GearRpm.COLD?1:0;}
    // ---- 단속 표시 칸: while the navi warns of a camera or a section (SpeedCam), one cell shows it instead of its reading, drawn
    // by that cell's own look (no band over the window: owner 12-09, it hid the readings). Back to the reading once passed. --------
    /** The cell it takes: -1 끔, k the (k+1)-th cell, CAM_LAST the last cell shown whatever the count (the default). */
    public static volatile int camSlot=FloatSettings.CAM_LAST;
    /** The camera as a cell's signal (never saved: a cell choice is a reading). */
    public static final int CAM=2003;
    /** The navi's warning this frame (tick / draw), NONE outside one. */
    private static SpeedCam.State cam=SpeedCam.NONE;
    /** The cell the camera takes in shape s with n cells now, -1 for none (no warning, or 끔). A track in 세로 띠 + RPM's box /
     *  세로 캡슐's last two rows hides cells: the last one still shown. */
    static int camCell(int s,int n){return cam.on||tun!=TunnelAlert.NONE||Wx.iceOn&&Wx.level==Wx.RISK?camSlotIn(s,n):-1;}
    /** 터널 내기 알림 (TunnelAlert, item 291) this frame: in the 단속 표시 칸 for its few seconds, after a camera, before 노면 결빙.
     *  "터널" over 내기 (amber: press the button) or 외기. Texts only, like ICE. */
    public static final int TUN=2040;private static int tun=TunnelAlert.NONE;   // past FloatSettings.READY..MATCH (2022..2025)
    /** 노면 결빙 (Wx, 12-10): in the 단속 표시 칸 while Wx says 노면 결빙 위험 (a camera goes first); 날씨: a cell choice (the
     *  icon's name over the temperature). Neither has a bar, a peak or a graph: special(). */
    public static final int ICE=2020,WX=2021;   // past FloatSettings.CALC (2004..2010)
    static boolean special(int s){return s==CAM||s==ICE||s==WX||s==TUN;}
    /** The 단속 표시 칸 of shape s with n cells, warning or not (-1: 끔). */
    static int camSlotIn(int s,int n){
        if(camSlot<0||s<=OFF||n<1)return -1;if(musical(s))return 0;   // 음악: only its first reading has a name line; 가사: its one
        int u=used(s,n);if(vrMusic(s))u=s==VRPM?Math.min(u,6):u-2;
        return u<1?-1:Math.min(camSlot,u-1);}
    /** Cell k is the 단속 표시 칸 (the settings light its switch). */
    public static boolean camSlotOn(int s,int n,int k){return k>=0&&camSlotIn(s,n)==k;}
    /** A single camera: 단속 70 over the distance; a section: 구간 90 · 4.9 km over your average so far. Red (level 2) when too fast. */
    private static String camLabel(){String t=com.veloster.i18n.UiText.t(cam.section()?"구간단속":"단속")+" "+cam.limit;return cam.section()?t+" · "+SpeedCam.distance(cam.metres):t;}
    private static String camVal(){if(cam.section())return String.valueOf(cam.avg);String d=SpeedCam.distance(cam.metres);int sp=d.lastIndexOf(' ');return sp<0?d:d.substring(0,sp);}
    private static String camUnit(){if(cam.section())return "km/h";String d=SpeedCam.distance(cam.metres);int sp=d.lastIndexOf(' ');return sp<0?"":d.substring(sp+1);}
    /** A cell's unit ("" for none), its warning level: the camera's own, else the reading's. */
    static String unit(int sig){if(sig==CAM)return camUnit();if(sig==TUN)return "";if(calc(sig))return calcUnit(sig);if(train(sig))return sig==READY?"":"rpm";if(sig==ICE||sig==WX)return "—".equals(Wx.tempNum)?"":"°C";String u=Telemetry.UNITS[fmt(sig)];return u==null?"":u;}
    static int level(int sig,float v){if(train(sig))return trainLevel(sig,v);return sig==CAM?(cam.over()?2:0):sig==TUN?(tun==TunnelAlert.ENTER?1:0):sig==ICE?2:sig==WX?(!Wx.iceOn?0:Wx.level==Wx.RISK?2:Wx.level>=Wx.FROST?1:0):Tiles.level(fmt(sig),v);}
    /** The window as draw does, but without recording (the settings' preview and sheets: example values must not reach
     *  the peaks or the line graphs). */
    public static void drawStill(Canvas c,int shape,int n,int size,Telemetry.Sample[] q,VehicleProfile prof,long now){
        for(int i=0;i<n;i++){SIG[i]=now(signal(i,prof),q);G[i]=graphs[i];}gearProf=prof;
        still=true;try{draw(c,shape,n,size,q,SIG,G,0,false,now);}finally{still=false;}
    }
    private static Telemetry.Sample[] demo;
    /** Fixed example readings for the settings (a car at 3,500 rpm in 3rd, boost +0.42 bar, coolant 88 °C ...): a live
     *  preview redrew nine windows every frame and lagged. Signals without one sit at the middle of their bar. */
    public static Telemetry.Sample[] example(){
        if(demo!=null)return demo;Telemetry.Sample[] d=new Telemetry.Sample[Telemetry.LABELS.length];
        for(int i=0;i<d.length;i++){float f0=Tiles.fraction(i,0),f1=Tiles.fraction(i,1),v=Float.isNaN(f0)||Float.isNaN(f1)||f1==f0?0:(.55f-f0)/(f1-f0);
            if(i==0)v=3500;else if(i==1||i==2)v=88;else if(i==7)v=87;else if(i==8)v=3;else if(i==9)v=35;else if(i==Telemetry.BOOST)v=.42f;
            else if(i==Telemetry.INTAKE)v=34;else if(i==Telemetry.BAT_VOLTAGE)v=13.8f;else if(i==Telemetry.AMBIENT)v=14;else if(i==Telemetry.BAT_SOC)v=78;else if(i==Telemetry.BAT_CURRENT)v=4.5f;else if(i==Telemetry.BAT_TEMP)v=24;else if(i==Telemetry.BAT_REF)v=0;
            d[i]=new Telemetry.Sample(v,true,false,true,false,0);}
        return demo=d;
    }
    /** One cell showing sig with graph g at 0,0 (the settings' value chooser); its line graph is cell k's memory. */
    public static void drawCell(Canvas c,int shape,int size,Telemetry.Sample[] q,int sig,int g,int k,long now){
        still=true;try{body(c,CARD,1,size,q,new int[]{now(sig,q)},new int[]{g},k,false,now);}finally{still=false;}
    }
    /** first: the cell index of the first cell drawn (its line-graph memory); rec: the real window, which feeds the line graphs. */
    private static Telemetry.Sample[] LAST_Q;
    /** This drawing's stretch (outX, outY; 1 for the settings' stills, which are fitted to their boxes): on around everything but the kept
     *  layer, a bitmap of the window's real pixels with the stretch already in it. */
    private static float SX=1,SY=1;
    private static int push(Canvas c){if(SX==1&&SY==1)return -1;int s=c.save();c.scale(SX,SY);return s;}
    private static void pop(Canvas c,int s){if(s>=0)c.restoreToCount(s);}
    private static void draw(Canvas c,int shape,int n,int size,Telemetry.Sample[] q,int[] sigs,int[] gs,int first,boolean rec,long now){
        if(still||plain())SX=SY=1;else{SX=outX(shape,n,size);SY=outY(shape,n,size);}
        if(shape==MUSIC||shape==LYRICS){colours();LAST_Q=q;drawNow=now;PASS=ALL;int s=push(c);   // drawn whole: its text changes every second
            if(shape==MUSIC)FloatMusic.shape(c,kOf(size),n,q,sigs,first,rec,now);else FloatMusic.lyrics(c,kOf(size),q,sigs,first,rec,now);pop(c,s);return;}
        body(c,shape,n,size,q,sigs,gs,first,rec,now);
        int s=push(c);
        if(strip(shape))FloatMusic.strip(c,width(shape,n,size),bodyH(shape,n,size)+FloatMusic.GAP*kOf(size),kOf(size),now);
        if(pstrip(shape)){float k=kOf(size);powerStripDraw(c,width(shape,n,size),bodyH(shape,n,size)+(strip(shape)?FloatMusic.STRIP_H+FloatMusic.GAP:0)*k+FloatMusic.GAP*k,k,q,gearProf,now);}
        if(vrMusic(shape)){float[] b=FloatLayouts.musicBox(shape,n);float k=kOf(size);if(b!=null)FloatMusic.box(c,b[0]*k,b[1]*k,b[2]*k,b[3]*k,k,now);}   // drawn each frame over the body
        pop(c,s);
    }
    /** The boot rush's readings, before the engine's first tick: one array, filled again each time (VehicleDash.floatSamples, main thread only). */
    static final Telemetry.Sample[] RUSH_Q=new Telemetry.Sample[Telemetry.LABELS.length];
    /** The layout's last frame, for the ones that only move a bar on (two of three while something glides): what filled LCELLS. */
    private static Telemetry.Sample[] kQ;private static VehicleProfile kProf;private static SpeedCam.State kCam;private static String kLang,kGear;private static int kLook,kBox;private static float kScale,kSX,kSY;
    private static final int[] kSig=new int[MAX_CELLS],kVal=new int[MAX_CELLS],kPeak=new int[MAX_CELLS];
    /** This frame's cells are the last frame's: the same readings (the tick's own array, so every signal the cells take from it is the
     *  same too, 배터리 종합's four and the wheels'), values, peaks, names, units and look. Only where the bars are by now differs.
     *  Not for the boot rush's array, which is filled again in place. */
    private static boolean sameCells(int shape,int n,int size,Telemetry.Sample[] q,int[] sigs,int[] gs){
        int box=((((shape*31+n)*31+size)*31+skinNow())*31+alpha)*31+color;box=((box*2+(carDay()?1:0))*2+(FloatLayouts.vrMusic?1:0))*2+(glideOn?1:0);
        box=((((box*31+Theme.current().id.hashCode())*31+Theme.modeAccent())*31+units())*31+RpmText.step)*31+ColdRpm.shown;box=(box*31+tun)*31+Wx.version;
        for(int j=0;j<n;j++)box=box*5+gs[j];
        String g=com.veloster.i18n.UiText.language();float sc=kOf(size);
        boolean same=layer!=null&&q==kQ&&q!=RUSH_Q&&gearProf==kProf&&cam==kCam&&g.equals(kLang)&&lastLook==kLook&&box==kBox&&sc==kScale&&SX==kSX&&SY==kSY;
        kQ=q;kProf=gearProf;kCam=cam;kLang=g;kLook=lastLook;kBox=box;kScale=sc;kSX=SX;kSY=SY;
        for(int j=0;j<n;j++){int v=Float.floatToIntBits(value(q,sigs[j])),pk=Float.floatToIntBits(peak(sigs[j]));
            if(sigs[j]!=kSig[j]||v!=kVal[j]||pk!=kPeak[j]){kSig[j]=sigs[j];kVal[j]=v;kPeak[j]=pk;same=false;}}
        return same;}
    /** The window without the 음악 띠. */
    private static void body(Canvas c,int shape,int n,int size,Telemetry.Sample[] q,int[] sigs,int[] gs,int first,boolean rec,long now){
        colours();LAST_Q=q;drawNow=now;PASS=ALL;FloatLayouts.vrMusic=vrMusic(shape);
        if(still||!layerOn){kQ=null;int s=push(c);parts(c,shape,n,size,q,sigs,gs,first,rec,now);pop(c,s);return;}
        if(layout(shape)&&sameCells(shape,n,size,q,sigs,gs)){   // only the bars, arcs and the rpm lane have moved on: LCELLS as they are
            int u=FloatLayouts.used(shape,n);
            for(int j=0;j<u;j++){FloatSkin.Cell d=LCELLS[j];if(rec)record(first+j,sigs[j],value(q,sigs[j]),now);
                if(glideOn){if(!Float.isNaN(d.f))d.f=glided(first+j,now);if(!Float.isNaN(d.qf))d.qf=glided(first+j,now);}}
            Telemetry.Sample rm=q[0];float rpm=glide(GLIDES-1,rm!=null&&rm.valid?Tiles.fraction(0,rm.value):Float.NaN);
            c.drawBitmap(layer,0,0,null);int s=push(c);FloatLayouts.draw(c,shape,n,kOf(size),skinNow(),alphaF(),LCELLS,rpm,kGear,DYN);pop(c,s);return;}
        // partial redraw: what does not move is drawn once into a bitmap, again when anything it shows changes: the shape, count, size,
        // look, alpha, theme, language, or a cell's reading, graph, mode (a value or none yet, a peak or none, a line with history) or warning
        FloatLayouts.vrMusic=vrMusic(shape);
        int key=17;key=key*31+shape;key=key*31+(FloatLayouts.vrMusic?1:0);key=key*31+n;key=key*31+size;key=key*31+Float.floatToIntBits(kOf(size));key=key*31+skinNow();key=key*31+(carDay()?1:0);key=key*31+alpha;key=key*31+first;key=key*31+Theme.current().id.hashCode();key=key*31+Theme.modeAccent();
        for(int j=0;j<n;j++){int i=first+j,sig=sigs[j];float v=value(q,sig);key=key*31+sig;key=key*31+gs[j];key=key*31+label(sig).hashCode();
            key=key*31+(Float.isNaN(frac(sig,v))?1:0)+(Float.isNaN(peak(sig))?2:0)+(gs[j]==LINE&&drawn(i,sig)?4:0)+8*level(sig,v);}
        int bw=Math.max(1,Math.round(width(shape,n,size)*SX)),bh=Math.max(1,Math.round(bodyH(shape,n,size)*SY));   // stretched: at the window's own pixels, never a bitmap blown up
        if(layer==null||layerKey!=key||layer.getWidth()!=bw||layer.getHeight()!=bh){
            if(layer==null||layer.getWidth()!=bw||layer.getHeight()!=bh)layer=android.graphics.Bitmap.createBitmap(bw,bh,android.graphics.Bitmap.Config.ARGB_8888);   // the old one to the GC: a hardware window may still hold it in its last frame
            else layer.eraseColor(0);
            PASS=STAT;Canvas lc=new Canvas(layer);push(lc);try{parts(lc,shape,n,size,q,sigs,gs,first,false,now);}finally{PASS=ALL;}layerKey=key;layerBuilds++;}
        c.drawBitmap(layer,0,0,null);
        int s=push(c);PASS=DYN;try{parts(c,shape,n,size,q,sigs,gs,first,rec,now);}finally{PASS=ALL;pop(c,s);}
    }
    private static void parts(Canvas c,int shape,int n,int size,Telemetry.Sample[] q,int[] sigs,int[] gs,int first,boolean rec,long now){
        int cols=cols(shape,n),rows=rows(shape,n),cw=cellW(shape,size),ch=cellH(shape,size),w=cols*cw,h=rows*ch;float k=kOf(size);
        if(round(shape)){   // no window body: each reading is its own disc, in the skin's colours
            int gk=skinNow();GK=gk;if(gk==FloatSkin.PLAIN){GC[0]=BG;GC[1]=EDGE;GC[2]=TXT;GC[3]=MUT;GC[4]=TRACK;GC[5]=ACC;}else FloatLayouts.skinColours(gk,alphaF(),GC);
            GL=gk==FloatSkin.WHITE||gk==FloatSkin.VU;
            for(int j=0;j<n;j++){int i=first+j,sig=sigs[j];float v=value(q,sig);if(rec)record(i,sig,v,now);
                gauge(c,(j%cols)*cw,(j/cols)*ch,cw,k,sig,v,peak(sig),i);}
            return;}
        int sk=skinNow();
        if(layout(shape)){   // a layout: its own inside, the skin's colours
            int u=FloatLayouts.used(shape,n);
            for(int j=0;j<u;j++){int i=first+j,sig=sigs[j];float v=value(q,sig);if(rec)record(i,sig,v,now);fillCell(LCELLS[j],i,sig,v,gs[j],j==0&&n>1);}
            Telemetry.Sample rm=q[0],gm=q[8];float rpm=glide(GLIDES-1,rm!=null&&rm.valid?Tiles.fraction(0,rm.value):Float.NaN);String gear=gear(q);kGear=gear;
            float af=ALPHAS[Math.max(0,Math.min(ALPHAS.length-1,alpha))]/(float)0xd8;
            FloatLayouts.draw(c,shape,n,k,sk,af,LCELLS,rpm,gear,PASS);
            return;}
        if(sk!=FloatSkin.PLAIN){   // a skin: its own body and cells
            if(st())FloatSkin.body(c,sk,w,h,k,ALPHAS[Math.max(0,Math.min(ALPHAS.length-1,alpha))]/(float)0xd8);
            for(int j=0;j<n;j++){int i=first+j,sig=sigs[j];float v=value(q,sig);if(rec)record(i,sig,v,now);
                fillCell(FloatSkin.CELL,i,sig,v,gs[j],j==0&&n>1);
                FloatSkin.cell(c,sk,(j%cols)*cw,(j/cols)*ch,cw,ch,k);}
            return;}
        if(st()){outline(c,w,h,k,BG,EDGE);p.setStyle(Paint.Style.FILL);p.setColor(CELLF);   // B: each cell a face of its own, no rules (the contents stay where they were)
            for(int j=0;j<n;j++){float x=(j%cols)*cw,y=(j/cols)*ch;r.set(x+4*k,y+4*k,x+cw-4*k,y+ch-4*k);c.drawRoundRect(r,10*k,10*k,p);}}
        p.setStyle(Paint.Style.FILL);
        for(int j=0;j<n;j++){int i=first+j,sig=sigs[j];float x=(j%cols)*cw,y=(j/cols)*ch;float v=value(q,sig);
            if(sig==BAT4){if(rec)record(i,sig,v,now);battery(c,q,x,y,cw,k);continue;}
            int lv=level(sig,v),col=lv==2?HOT:lv==1?WARM:TXT,g=special(sig)?NUM:gs[j];if(rec)record(i,sig,v,now);
            if(st())text(c,label(sig),x+8*k,y+17*k,special(sig)?fitSize(label(sig),12*k,cw-16*k,LF):12*k,MUT,Paint.Align.LEFT,LF);   // 구간단속 90 · 4.9 km: smaller rather than past the edge
            boolean barred=!(Float.isNaN(frac(sig,v))||g==NUM||g==LINE||g==LED||quad(sig));   // only the plain bar has a kept part (its track)
            if(!dy()){if(barred){float bl=x+8*k,br=x+cw-8*k,bt=y+ch-9*k,bb=bt+4*k;p.setColor(TRACK);r.set(bl,bt,br,bb);c.drawRoundRect(r,2*k,2*k,p);}continue;}
            String unit=unit(sig),val=valText(q,sig,v),wide=wide(sig);float f=g==LINE||g==NUM?frac(sig,v):glide(i,frac(sig,v));
            float pk=peak(sig),pf=Float.isNaN(pk)?Float.NaN:frac(sig,pk);
            if(quad(sig)){quadTexts(q,sig);text(c,unit0(sig),x+cw-8*k,y+16*k,10*k,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);quad(c,x,y,cw,ch,k,TXT,MUT,VF);continue;}   // the car's lines muted, not the faint divider   // the unit where the peak would be
            if(!Float.isNaN(pk)&&g!=LINE){String ps="▲ "+Tiles.text(fmt(sig),pk);   // the peak, small, top right (left out when the name leaves no room)
                if(width(label(sig),12*k,LF)+width(ps,10*k,Typeface.DEFAULT)+20*k<=cw)text(c,ps,x+cw-8*k,y+16*k,10*k,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);}
            if(sig==Telemetry.GRADE&&g!=LINE)GradeMark.draw(c,p,x+cw-9*k,y+17*k,18*k,v,MUT);
            if(Float.isNaN(f)||g==NUM||g==LINE&&!drawn(i,sig)){   // nothing to graph (no value yet, or the line has no history): the value alone, large, in the middle
                float vs=30*k,vw=width(val,wide,vs,VF),uw=width(unit,12*k,Typeface.DEFAULT),room=cw-15*k-uw;
                if(vw>room){vs*=room/vw;vw=room;}   // a pair (올림·내림 2400·5050) smaller rather than past the edge
                float x0=x+(cw-(vw+3*k+uw))/2;
                text(c,val,x0+vw,y+ch-13*k,vs,Float.isNaN(v)&&sig!=TUN?MUT:col,Paint.Align.RIGHT,VF);text(c,unit,x0+vw+3*k,y+ch-13*k,12*k,MUT,Paint.Align.LEFT,Typeface.DEFAULT);continue;}
            if(g==LINE){   // the value on the name's line (the unit gives way to a long name), the last 30 s below it
                float nw=width(label(sig),12*k,LF),vw=width(val,wide,21*k,VF),uw=width(unit,10*k,Typeface.DEFAULT);
                boolean fits=nw+vw+uw+26*k<=cw;float right=x+cw-8*k;
                if(fits){text(c,unit,right,y+20*k,10*k,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);right-=uw+3*k;}
                text(c,val,right,y+21*k,21*k,col,Paint.Align.RIGHT,VF);
                line(c,i,sig,x+8*k,y+29*k,x+cw-8*k,y+ch-7*k,k,lv);
                if(!Float.isNaN(pf)){float t2=y+29*k,b2=y+ch-7*k,py=b2-Math.max(0,Math.min(1,pf))*(b2-t2);p.setColor(0x99ffffff);   // the peak as a dotted line across the graph
                    for(float xx=x+8*k;xx<x+cw-8*k;xx+=5*k)c.drawRect(xx,py-.5f,Math.min(xx+2.5f*k,x+cw-8*k),py+.5f,p);}
                continue;}
            float uw=width(unit,11*k,Typeface.DEFAULT);
            text(c,unit,x+cw-10*k,y+ch-15*k,11*k,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);
            float vs=26*k,vw=width(val,wide,vs,VF),room=cw-21*k-uw;if(vw>room)vs*=room/vw;   // two values (DCT 클러치 121·168, 올림·내림) smaller rather than past the edge
            text(c,val,x+cw-10*k-uw-3*k,y+ch-15*k,vs,col,Paint.Align.RIGHT,VF);
            float bl=x+8*k,br=x+cw-8*k;
            if(g==LED){   // lit segments, the top fifth amber
                int segs=Math.max(8,Math.round((br-bl)/(8*k)));float sw=(br-bl)/segs,bt=y+ch-11*k,bb=bt+6*k;float z0=zero(sig),fc=Float.isNaN(f)?z0:Math.max(0,Math.min(1,f));int litA=Math.round(Math.min(z0,fc)*segs),lit=Math.round(Math.max(z0,fc)*segs);
                int pseg=Float.isNaN(pf)?-1:Math.min(segs-1,Math.max(0,Math.round(Math.max(0,Math.min(1,pf))*segs)-1));
                for(int s2=0;s2<segs;s2++){p.setColor(s2>=litA&&s2<lit?(s2>=segs*.8f?WARM:lv==2?HOT:ACC):s2==pseg?0x88ffffff:TRACK);c.drawRect(bl+s2*sw+k,bt,bl+(s2+1)*sw-k,bb,p);}
                if(sig==0)ColdRpm.hbar(c,bl,bt,br,bb,8000,2*k);   // 냉간 한계 (rpm as a card)
                continue;}
            float bt=y+ch-9*k,bb=bt+4*k;if(PASS==ALL){p.setColor(TRACK);r.set(bl,bt,br,bb);c.drawRoundRect(r,2*k,2*k,p);}
            f=Math.max(0,Math.min(1,f));
            float zero=zero(sig),a=bl+(br-bl)*Math.min(zero,f),b=bl+(br-bl)*Math.max(zero,f);
            p.setColor(lv==2?HOT:lv==1?WARM:ACC);r.set(a,bt,Math.max(b,a+2),bb);c.drawRoundRect(r,2*k,2*k,p);
            if(sig==0)ColdRpm.hbar(c,bl,bt,br,bb,8000,2*k);   // 냉간 한계 (rpm as a card)
            if(zero>0){p.setColor(0x99ffffff);float z=bl+(br-bl)*zero;c.drawRect(z-.5f,bt-2*k,z+.5f,bb+2*k,p);}
            if(!Float.isNaN(pf)){p.setColor(0xffffffff);float z=bl+(br-bl)*Math.max(0,Math.min(1,pf));c.drawRect(z-k,bt-2*k,z+k,bb+2*k,p);}   // the peak, a white tick
        }
    }
    // ---- 배터리 종합 (owner 12-24, "가"): the voltage large, charge · current · temperature on one line under it --------------------
    /** One cell with the battery sensor's four readings. Its scale, warning and history are the voltage's. Places too low for the
     *  line (캡슐, 단수 중심, 변속등 ...) show the voltage alone, as a 4-wheel cell shows its lowest wheel there. */
    public static final int BAT4=FloatSettings.BAT4;
    /** What cell reading sig is on this car now: 배터리 종합 is the plain voltage until the sensor has been heard. */
    static int now(int sig,Telemetry.Sample[] q){return sig==BAT4&&(q==null||q.length<=Telemetry.BAT_REF||q[Telemetry.BAT_SOC]==null||!q[Telemetry.BAT_SOC].seen)?Telemetry.BAT_VOLTAGE:sig;}
    private static final int[] BAT={Telemetry.BAT_SOC,Telemetry.BAT_CURRENT,Telemetry.BAT_TEMP};
    /** The line's texts (~: the charge is a reference only, 참고 has no room here) and the longest they take. */
    static final String[] BT=new String[3];private static final String[] BT_WIDE={"~100%","-000.0A","-00°"};
    static float amps(Telemetry.Sample[] q){float a=raw(q,Telemetry.BAT_CURRENT);return Float.isNaN(a)?0:a;}
    private static boolean batRef(Telemetry.Sample[] q){return raw(q,Telemetry.BAT_REF)>0;}
    static void batTexts(Telemetry.Sample[] q){
        for(int j=0;j<3;j++)BT[j]=Tiles.text(BAT[j],raw(q,BAT[j]))+(j==0?"%":j==1?"A":"°");
        if(batRef(q))BT[0]="~"+BT[0];}
    /** Change test: all it shows beside the voltage. */
    private static int batKey(Telemetry.Sample[] q){int h=batRef(q)?1:0;for(int s:BAT)h=h*31+key(s,raw(q,s));return h;}
    /** The three on one line, l..r, baseline y: spread out, up to size px; the temperature gives way in a narrow column (한 줄에
     *  둘), whatever the readings are now, and a current past 100 A (the starter) makes the line smaller. */
    static void batLine(Canvas c,Telemetry.Sample[] q,float l,float rr,float y,float size,int ink,Typeface f){
        batTexts(q);float full=0;for(String w:BT_WIDE)full+=width(w,size,f);
        boolean two=full*.8f+size*.6f>rr-l;float a=width(BT[0],size,f),b=width(BT[1],size,f),t=two?0:width(BT[2],size,f),all=a+b+t+size*(two?.4f:.9f),z=size;
        if(all>rr-l){float m=(rr-l)/all;z*=m;a*=m;b*=m;t*=m;}
        text(c,BT[0],l,y,z,ink,Paint.Align.LEFT,f);
        if(two){text(c,BT[1],rr,y,z,ink,Paint.Align.RIGHT,f);return;}
        text(c,BT[2],rr,y,z,ink,Paint.Align.RIGHT,f);text(c,BT[1],(l+a+rr-t)/2,y,z,ink,Paint.Align.CENTER,f);}
    /** The plain window's cell. */
    private static void battery(Canvas c,Telemetry.Sample[] q,float x,float y,float cw,float k){
        float l=x+9*k,rr=x+cw-9*k,v=value(q,BAT4),a=amps(q);
        if(st())text(c,label(BAT4),l,y+17*k,12*k,MUT,Paint.Align.LEFT,LF);
        if(!dy())return;
        int lv=level(BAT4,v);text(c,"V",rr,y+38*k,11*k,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);text(c,valText(q,BAT4,v),rr-10*k,y+38*k,25*k,lv==2?HOT:lv==1?WARM:TXT,Paint.Align.RIGHT,VF);
        if(a!=0)BatteryMark.draw(c,p,l+7*k,y+38*k,14*k,a>0,a>0?ACC:TXT);
        batLine(c,q,l,rr,y+56*k,13*k,TXT,Typeface.DEFAULT);
    }
    /** A round gauge in the d x d square at x,y: a dark disc, a 270 degree ring open at the bottom (filled from zero, so
     *  boost below zero fills the other way), the value in the middle, its unit under it and its name in the gap. */
    /** The round gauge's colours this frame (body, edge, ink, muted, track, accent) and whether its body is light (darker warnings). */
    private static final int[] GC=new int[6];private static boolean GL;private static int GK;
    private static void gauge(Canvas c,float x,float y,float d,float k,int sig,float v,float pk,int slot){
        float cx=x+d/2,cy=y+d/2,rad=d/2-2*k,sw=7*k,ar=rad-sw/2-4*k;
        if(quad(sig)){if(st()){p.setStyle(Paint.Style.FILL);p.setColor(GC[0]);c.drawCircle(cx,cy,rad,p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(GC[1]);c.drawCircle(cx,cy,rad-.5f,p);p.setStyle(Paint.Style.FILL);
                p.setColor(GC[3]&0xffffff|0x99000000);c.drawRect(cx-.5f,cy-d*.2f,cx+.5f,cy+d*.2f,p);text(c,label(sig),cx,cy+ar*.84f,10*k,GC[3],Paint.Align.CENTER,Typeface.DEFAULT_BOLD);}
            if(!dy())return;quadTexts(LAST_Q,sig);float s2=Math.min(15*k,d*.14f);
            for(int w=0;w<4;w++)text(c,QV[w],cx+(w%2==0?-1:1)*d*.2f,cy+(w<2?-d*.06f:d*.16f),s2,FloatSkin.warn(QL[w],GC[2],GL),Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
            return;}
        int lv=level(sig,v),col=FloatSkin.warn(lv,GC[2],GL);float f=glide(slot,frac(sig,v));
        r.set(cx-ar,cy-ar,cx+ar,cy+ar);
        if(st()){p.setStyle(Paint.Style.FILL);p.setColor(GC[0]);c.drawCircle(cx,cy,rad,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(GC[1]);c.drawCircle(cx,cy,rad-.5f,p);
            p.setStrokeWidth(sw);p.setStrokeCap(Paint.Cap.ROUND);p.setColor(GC[4]);c.drawArc(r,135,270,false,p);p.setStrokeCap(Paint.Cap.BUTT);p.setStyle(Paint.Style.FILL);
            String lb=sig==CAM&&cam.section()?com.veloster.i18n.UiText.t("구간단속")+" "+cam.limit:label(sig);   // a section's distance goes above the value: the gap is narrow
            Typeface lf=GK==FloatSkin.PLAIN?LF:Typeface.DEFAULT_BOLD;text(c,lb,cx,cy+ar*.84f,fitSize(lb,11*k,ar*1.3f,lf),GC[3],Paint.Align.CENTER,lf);}   // in the ring's open gap, clear of the disc edge; a long name (코너 최저 속도, 12-10) smaller (widths are memoised)
        if(!dy())return;
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(sw);p.setStrokeCap(Paint.Cap.ROUND);
        if(!Float.isNaN(f)){f=Math.max(0,Math.min(1,f));float zero=zero(sig),a=Math.min(zero,f),b=Math.max(zero,f);
            p.setColor(lv>0?col:GC[5]);KeyPath.dialArc(c,r,135+270*a,135+270*b,ar,p);}
        if(sig==0)ColdRpm.arc(c,r,135,270,8000,8000,sw,1.5f*k);   // 냉간 한계 (rpm as a round gauge)
        p.setStrokeCap(Paint.Cap.BUTT);p.setStyle(Paint.Style.FILL);
        float pf=Float.isNaN(pk)?Float.NaN:frac(sig,pk);
        if(!Float.isNaN(pf)){double a=Math.toRadians(135+270*Math.max(0,Math.min(1,pf)));float o=ar+sw/2+1*k,in=ar-sw/2-1*k;   // the peak: a white tick across the ring
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*k);p.setColor(GC[2]);
            c.drawLine(cx+(float)Math.cos(a)*in,cy+(float)Math.sin(a)*in,cx+(float)Math.cos(a)*o,cy+(float)Math.sin(a)*o,p);p.setStyle(Paint.Style.FILL);
            text(c,"▲ "+Tiles.text(fmt(sig),pk),cx,cy-ar*.42f,9*k,GC[3],Paint.Align.CENTER,Typeface.DEFAULT);}
        if(sig==CAM&&cam.section())text(c,SpeedCam.distance(cam.metres),cx,cy-ar*.42f,10*k,GC[3],Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
        if(sig==BAT4){batTexts(LAST_Q);String b=BT[0]+"  "+BT[1];Typeface tf=Typeface.DEFAULT;text(c,b,cx,cy-ar*.38f,fitSize(b,10*k,ar*1.35f,tf),GC[2],Paint.Align.CENTER,tf);}   // no room for all three
        String val=valText(LAST_Q,sig,v),unit=unit(sig);float size=24*k,room=ar*1.5f;
        Typeface vf=GK==FloatSkin.PLAIN?VF:Typeface.DEFAULT_BOLD;float vw=width(val,wide(sig),size,vf);if(vw>room)size*=room/vw;
        text(c,val,cx,cy+size*.36f,size,Float.isNaN(v)?GC[3]:col,Paint.Align.CENTER,vf);
        if(unit!=null&&!unit.isEmpty())text(c,unit,cx,cy+size*.36f+13*k,10*k,GC[3],Paint.Align.CENTER,Typeface.DEFAULT);
    }
    /** Cell k's line graph has at least two samples with a place on the scale. */
    private static boolean drawn(int k,int sig){int n=histN[k],ok=0;if(histSig[k]!=sig)return false;
        for(int j=0;j<n&&ok<2;j++)if(!Float.isNaN(frac(sig,hist[k][(histHead[k]-n+j+HIST*2)%HIST])))ok++;return ok>=2;}
    private static final android.graphics.Path path=new android.graphics.Path();
    /** Cell k's last 30 s in the box l,t-r,b: a filled area under a line, scaled to the signal's bar range, the latest value a dot at the right. */
    private static void line(Canvas c,int k,int sig,float l,float t,float r2,float b,float s,int lv){
        int n=histN[k];if(n<2)return;
        float px=(r2-l)/(HIST-1);boolean open=false;float lastX=0,lastY=0,firstX=0;path.reset();
        for(int j=0;j<n;j++){float v=hist[k][(histHead[k]-n+j+HIST*2)%HIST],f=frac(sig,v);
            if(Float.isNaN(f))continue;f=Math.max(0,Math.min(1,f));
            float xx=r2-(n-1-j)*px,yy=b-f*(b-t);if(!open){path.moveTo(xx,b);path.lineTo(xx,yy);firstX=xx;open=true;}else path.lineTo(xx,yy);lastX=xx;lastY=yy;}
        if(!open)return;
        path.lineTo(lastX,b);path.close();p.setStyle(Paint.Style.FILL);p.setColor(lv==2?0x55ff4b3c:lv==1?0x55ffaa3c:ACC&0xffffff|0x44000000);c.drawPath(path,p);
        path.reset();open=false;
        for(int j=0;j<n;j++){float v=hist[k][(histHead[k]-n+j+HIST*2)%HIST],f=frac(sig,v);if(Float.isNaN(f))continue;f=Math.max(0,Math.min(1,f));
            float xx=r2-(n-1-j)*px,yy=b-f*(b-t);if(!open){path.moveTo(xx,yy);open=true;}else path.lineTo(xx,yy);}
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.6f*s);p.setColor(lv==2?HOT:lv==1?WARM:ACC);c.drawPath(path,p);p.setStyle(Paint.Style.FILL);
        p.setColor(0xffffffff);c.drawCircle(lastX,lastY,2.2f*s,p);
    }
    /** The four wheels (QV / QL, QT) in the cell under its name, as a car seen from above (FloatPanel.tyres). */
    static void quad(Canvas c,float x,float y,float cw,float ch,float k,int ink,int line,Typeface face){
        tyres(c,x+4*k,y+20*k,cw-8*k,ch-22*k,k,QV,QL,QT,ink,line,face);
    }
    /** A car seen from above, an H on its side: the front axle on top, the rear below, a spine between, a tyre at each end; each
     *  wheel's pressure beside its tyre (amber / red when low) and, when known, its temperature under it, small. Fits the box x,y,w,h. */
    static void tyres(Canvas c,float x,float y,float w,float h,float k,String[] v,int[] lv,String[] t,int ink,int line,Typeface face){
        boolean lt=FloatSkin.light(skinNow());boolean temps=t!=null&&(t[0].length()+t[1].length()+t[2].length()+t[3].length())>0;
        float s=Math.min(18*k,h/2.35f),aw=Math.min(w*.09f,8*k);
        // fit the width: the temperatures go first (a narrow column), then the numbers shrink
        float need=2*aw+2*(Math.max(width(v[0],"00",s,face),width(v[1],s,face))+Math.max(3*k,s*.3f)+4*k);
        float tws=0;if(temps)for(int i=0;i<4;i++)tws=Math.max(tws,width(t[i],"00°",s*.62f,Typeface.DEFAULT));
        if(temps&&need+2*(tws+2*k)>w)temps=false;else if(temps)need+=2*(tws+2*k);
        if(need>w)s*=w/need;
        float ts=s*.62f,cx=x+w/2,tw=Math.max(3*k,s*.3f),th=s*1.05f;
        float ty=y+h*.30f,by=y+h*.78f;   // the axles' heights; each wheel's numbers sit on its axle's line, the temperature on the outside
        float lw=Math.max(1,1.4f*k);fill(c,cx-aw,ty-lw/2,cx+aw,ty+lw/2,line);fill(c,cx-aw,by-lw/2,cx+aw,by+lw/2,line);fill(c,cx-lw/2,ty,cx+lw/2,by,line);   // the H on its side
        for(int i=0;i<4;i++){boolean right=i%2==1;float ay=i<2?ty:by,tx=right?cx+aw:cx-aw;int col=lt?FloatSkin.warn(lv[i],ink,true):lv[i]==2?HOT:lv[i]==1?WARM:ink;
            r.set(tx-tw/2,ay-th/2,tx+tw/2,ay+th/2);p.setStyle(Paint.Style.FILL);p.setColor(lv[i]>0?col:line);c.drawRoundRect(r,tw/2,tw/2,p);
            float lx=right?tx+tw/2+3*k:tx-tw/2-3*k,base=ay+s*.36f,pw=width(v[i],s,face);Paint.Align al=right?Paint.Align.LEFT:Paint.Align.RIGHT;
            text(c,v[i],lx,base,s,col,al,face);
            if(temps&&!t[i].isEmpty())text(c,t[i],right?lx+pw+2*k:lx-pw-2*k,base,ts,lt?0xff6e6e73:MUT,al,Typeface.DEFAULT);}
    }
    private static void fill(Canvas c,float l,float tp,float rr,float bt,int color){p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawRect(l,tp,rr,bt,p);}
    private static void text(Canvas c,String s,float x,float y,float size,int color,Paint.Align a,Typeface face){
        p.setTypeface(face);p.setTextSize(size);p.setTextAlign(a);p.setColor(color);NumText.draw(c,s,x,y,p);}
    /** The room a number takes: its own width, or its longest text's (wide, null for none) when that is wider. */
    private static float width(String s,String wide,float size,Typeface face){float w=width(s,size,face);return wide==null?w:Math.max(w,width(wide,size,face));}
    /** size, or smaller so s fits room. */
    private static float fitSize(String s,float size,float room,Typeface face){float w=width(s,size,face);return w>room&&w>0?size*room/w:size;}
    private static final NumText.Memo widths=new NumText.Memo();   // the UI thread only, like p
    private static float width(String s,float size,Typeface face){p.setTypeface(face);p.setTextSize(size);return widths.width(s,p);}
}
