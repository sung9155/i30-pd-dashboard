package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import java.util.Locale;

/**
 * Base for the extra Cluster layouts (ClusterPicker index 3 and up): the frame's samples and the drawing helpers
 * they share. A layout keeps its own fixed palette unless {@link #themed} is set, and warnings always use the
 * theme's danger colour. No glow or shadow layers: the head unit draws in software.
 */
abstract class ClusterKit {
    protected final Paint p=new Paint(3|Paint.DITHER_FLAG);   // dither: gradients baked into 16-bit faces (opaqueBitmap)
    protected final KeyPath path=new KeyPath();   // draw path.kept(): see KeyPath
    // ---- shape memo. Android 4.2's GPU renderer turns every drawPath into a texture on the UI thread, and reuses it only
    // for the same, unchanged Path object: the one shared `path`, reset and rebuilt for every shape, missed every time
    // (2026-11-26 car traces: 80년대 201 ms, 람다 134 ms, 택시 100 ms of GPU work a frame, mostly 7-segment and band
    // shapes rasterised again each frame). A shape whose numbers repeat now draws the same Path instance.
    // ponytail: keys are 64-bit hashes of the floats (a collision would draw the other shape); cleared past MEMO_MAX.
    // Open addressing on long keys (no Long boxed per lookup: the 7-segment digits look up ~40 a frame, speed_draw 12-20).
    private static final int MEMO_CAP=4096;
    private long[] memoK;private Path[] memoV;private int memoN;   // made with this screen's first shape: 48 KB each, and all ~30 screens are built at the start
    static final int MEMO_MAX=1500;
    static long key(long h,float v){return (h^Float.floatToIntBits(v))*0x9E3779B97F4A7C15L+0x632BE59BD9B4E019L;}
    /** The kept shape for key k, or null (then build `path` and call memo(k)). */
    protected Path memoGet(long k){
        if(memoV!=null)for(int i=(int)(k^(k>>>32))&(MEMO_CAP-1);memoV[i]!=null;i=(i+1)&(MEMO_CAP-1))if(memoK[i]==k)return memoV[i];
        return null;
    }
    /** The cached copy of `path` (just built by the caller) for this key, made on first use. */
    protected Path memo(long k){
        Path m=memoGet(k);if(m!=null)return m;
        if(memoV==null){memoK=new long[MEMO_CAP];memoV=new Path[MEMO_CAP];}else if(memoN>=MEMO_MAX)memoClear();
        int i=(int)(k^(k>>>32))&(MEMO_CAP-1);while(memoV[i]!=null)i=(i+1)&(MEMO_CAP-1);
        memoK[i]=k;memoV[i]=m=new Path(path);memoN++;return m;
    }
    private void memoClear(){if(memoV!=null)java.util.Arrays.fill(memoV,null);memoN=0;}
    /** Fills the current path through the memo (for shapes that repeat frame to frame). */
    protected void poly(Canvas c,int color,long k){p.setStyle(Paint.Style.FILL);p.setColor(col(color));c.drawPath(memo(k),p);}
    protected final RectF r=new RectF();
    /** Cached pixel art is drawn without smoothing. */
    private final Paint bmpPaint=new Paint(0);
    private final android.graphics.Rect srcRect=new android.graphics.Rect();
    protected Telemetry.Sample[] s;
    protected Telemetry model;
    protected DriveStats st;
    protected VehicleProfile prof=VehicleProfile.PETROL_DCT;
    protected long now;
    /** The track the head unit is playing, or null. */
    protected MediaState.Snapshot music;
    /** The current track's album art (PitRenderer.setArtwork), or null. Shared: one cluster draws at a time. */
    protected static android.graphics.Bitmap artwork;
    /** The dashboard app's assets (VehicleDash sets them; null on the phone): 카세트 deck art, 레트로 dash plates. */
    static volatile android.content.res.AssetManager ASSETS;
    /** The phone app draws this: 카세트 and N앰프 leave out what works only on the car (their keys, the music needles). */
    static boolean phone;
    /** 0..1 while the screen's entrance runs (PitRenderer: 드래그 · 카세트 · 레트로 9종, PageCeremony), else 1. */
    float entryPhase=1;
    /** The header's 12-hour setting (PitRenderer.clock12), set every frame: the night screen's clock follows it (owner 12-12),
     *  the other screens' clocks stay 24-hour by design. */
    static boolean clock12;
    /** Remap colours through the selected theme (else the layout's own palette). */
    protected boolean themed;

    final void frame(Canvas c,Telemetry.Sample[] samples,Telemetry m,DriveStats stats,VehicleProfile profile,long frameTime,MediaState.Snapshot track){
        synchronized(drawLock){
        music=track;s=samples;model=m;st=stats;if(profile!=null)prof=profile;now=frameTime;
        c.save();body(c);draw(c);c.restore();}   // never paint over the header
    }
    private final Object drawLock=new Object();
    /** Clips to the body, below the header. */
    /** The phone's shape is wider (ex) or taller (ey) than the car's screen, car px: a screen's flexible part, its graph or window,
     *  is drawn that much larger (Shapes, Board); 0 on the car. */
    static float ex,ey;
    /** Px a car px a phone page is recorded at (Board: its largest piece). */
    static float px=1;
    // ---- What a page bakes once: in the car a px a car px, on the phone at px, so that a face drawn large keeps its figures
    // sharp (it was the car's 800 px stretched). w, h: its size in car px.
    private static int z(float w){float q=q();return q!=1?Math.max(1,Math.round(w*q)):(int)w;}
    /** A preview in the car's screen list (76 px wide) bakes at a quarter: 800 px of face for it took most of its time. */
    private static float q(){return phone?px:Example.on()?PREVIEW:1;}
    static float PREVIEW=.25f;   // not final: PreviewBakeTest compares with 1
    /** opaque: at half the memory, for a face whose whole rectangle is painted; on the phone in full colour (565 turned the dark cards greenish). */
    static Bitmap sheet(float w,float h,boolean opaque){return opaque&&!phone?opaqueBitmap(z(w),z(h)):bitmap(z(w),z(h));}
    /** Gone, or made for another size. */
    static boolean stale(Bitmap b,float w,float h){return b==null||b.isRecycled()||b.getWidth()!=z(w)||b.getHeight()!=z(h);}
    /** A canvas on it in car px. */
    static Canvas on(Bitmap b){Canvas c=new Canvas(b);float q=q();if(q!=1)c.scale(q,q);return c;}
    static void put(Canvas c,Bitmap b,float x,float y,float w,float h){
        if(q()==1){c.drawBitmap(b,x,y,null);return;}
        sheetAt.set(x,y,x+w,y+h);c.drawBitmap(b,null,sheetAt,sheetPaint);
    }
    private static final RectF sheetAt=new RectF();private static final Paint sheetPaint=new Paint(Paint.FILTER_BITMAP_FLAG);
    // ---- the baked faces kept on the disk (12-26, car: ThumbDisk): the first frame of a screen baked its face again on every visit, most
    // of its time. key: all the face follows that this run's own key holds; the look (PitRenderer.lookKey) is the folder. A face that
    // follows a count or an object of this run (the peaks, the dyno's curves) is not kept, nor one whose drawing also works out what
    // the live part needs (아날로그's numbers): FaceDiskTest compares the two.
    static boolean stored(Bitmap b,String name,long key){ThumbDisk d=PitRenderer.layers();return d!=null&&d.load(name,key,b);}
    static void store(Bitmap b,String name,long key){ThumbDisk d=PitRenderer.layers();if(d!=null)d.save(name,key,b);}
    static boolean stored(Bitmap b,String name,String key){return stored(b,name,ThumbDisk.mix(1,key));}
    static void store(Bitmap b,String name,String key){store(b,name,ThumbDisk.mix(1,key));}
    void body(Canvas c){c.clipRect(-PixelCluster.extL*4,52,800+Math.max(0,ex)+PixelCluster.extR*4,480+ey+PixelCluster.extB*4);}   // past the car's screen on a phone lying down (Board.pixelDash)
    /** One frame, without data, into a throwaway bitmap on a background thread (VehicleDash): the first frame on screen then
     *  finds this screen's cached art made and its code warm (아케이드 froze 1.3-1.8 s, 신스웨이브 0.5 s on first sight in the
     *  car, 2026-11-27). frame() is serialised with it, so opening the screen meanwhile only waits for it. now: the dashboard's time base (elapsedRealtime). */
    final void warm(VehicleProfile profile,long now){
        Bitmap b=bitmap(800,480);
        try{frame(new Canvas(b),new Telemetry.Sample[0],null,null,profile,now,null);}
        catch(RuntimeException e){/* trimmed meanwhile: the screen makes it on sight */}
        finally{b.recycle();}
    }
    /** Every dashboard frame on every page (ClusterRenderer.tick), so running totals keep counting off-screen. */
    final void background(Telemetry.Sample[] samples,long frameTime){s=samples;now=frameTime;tick();}
    /** Accumulate trip totals here, not in draw (draw only runs while this layout shows). */
    protected void tick(){}
    protected abstract void draw(Canvas c);
    /** A tap on the body while this layout shows; true when it used it. */
    boolean tap(float x,float y){return false;}
    /** 모습 (owner 12-13): the next look (dir +1, the right half) or the previous one (-1, the left half), wrapping; false
     *  when the layout has no looks. The phone calls it for a tap beside its own controls (control). */
    boolean lookStep(int dir){return false;}
    /** Its own tab tapped while it is open (VehicleDash.selectTab, which then keeps the looks): true when the screen used it.
     *  A screen with decks steps to the next; the others do nothing, as before (from upstream 75510b80). */
    boolean tabAgain(){return false;}
    /** True where a tap at x, y (car body px) is the layout's own control (a button, the Λ), not a look step. */
    boolean control(float x,float y){return false;}
    /** 화면 설명 (adb "ui", Taps): what tap() takes, from the same boxes and tests tap() uses; on request only. */
    void taps(Taps t){}
    static String tr(String s){return com.veloster.i18n.UiText.t(s);}
    static boolean in(float[] b,float x,float y){return x>=b[0]&&x<=b[2]&&y>=b[1]&&y<=b[3];}
    static void add(Taps t,String id,String label,String state,float[] b){t.add(id,label,state,b[0],b[1],b[2],b[3],Taps.TAP);}
    /** 주행 중 (speed above 0; PitRenderer sets it every frame, from the car's samples on the phone too): a look step takes
     *  two taps, the first only shows the look's name, a second within 1.8 s steps (owner 12-14, M2). Parked: one tap. */
    static volatile boolean driving;
    /** When the snapshot being drawn was taken (CarEngine.CarState.at; PitRenderer sets it every frame): a sample's age counts from it. */
    static volatile long snapAt;
    private static Object armedBy;private static long armedUntil;
    /** True when the look should step now; false for a first tap while driving (the caller shows its banner only). */
    static boolean lookArmed(Object who,long now){
        if(!driving){armedBy=null;return true;}
        if(armedBy==who&&now<armedUntil){armedBy=null;return true;}
        armedBy=who;armedUntil=now+1800;return false;
    }
    /** The looks' step: (i + dir) mod n. */
    protected static int stepped(int i,int dir,int n){return ((i+dir)%n+n)%n;}
    /** Looks' decorative colours in the colour theme (owner 12-13): the N theme with no drive-mode colour keeps the look's own
     *  palette; any other theme, or the drive mode's colour, moves a decorative colour to that accent, keeping own's brightness
     *  against key. Meaning colours (gear inks, the redline, the green match, warnings, shift lights) never go through th.
     *  themeLook() once a frame before drawing (and before a face bitmap is built: put thAcc and ownPal in its key). */
    protected boolean ownPal=true;protected int thAcc=0xffa4d9ef;
    /** This screen wears the theme's accent in N too (owner 12-24: NORMAL in the chosen theme's colour, as 클래식): th and tint
     *  stop keeping its own palette there. The one switch: 람다 · RPM's looks 1-4. */
    protected boolean follow;
    /** This screen's tint goes to the accent on show, the drive mode's too (Theme.map, as 클래식): N 에이펙스 (owner 12-24). */
    protected boolean modeTint;
    /** N with no drive-mode colour on show (NORMAL, or no mode yet): where the screens kept their own palette. */
    protected static boolean plainN(){return Theme.modeAccent()==0&&"n".equals(Theme.current().id);}
    protected void themeLook(){int m=Theme.modeAccent();Theme t=Theme.current();ownPal=!follow&&plainN();thAcc=m!=0?0xff000000|m:t.accent;}
    protected int th(int own,int key){
        if(ownPal||b&&!info&&lum(own)<=60&&Look.neutral(own))return own;   // B: a dark face stays a grey step in every theme
        float k=lum(own)/Math.max(1f,lum(key));int out=0;
        for(int sh=16;sh>=0;sh-=8){int a=(thAcc>>sh)&255;out|=Math.min(255,Math.round(k<=1?a*k:a+(255-a)*Math.min(1,k-1)))<<sh;}
        return (own&0xff000000)|out;
    }
    protected static float lum(int c){return (2*((c>>16)&255)+5*((c>>8)&255)+(c&255))/8f;}
    /** The look's name for 1.8 s after a step ("‹ name i/n ›", top middle of the body) and the look dots (y: their centre). */
    protected void lookBanner(Canvas c,String name,int i,int n,long until){
        if(now>=until)return;
        banner(c,"‹  "+t(name)+"  "+(i+1)+"/"+n+"  ›");
    }
    /** The same box with any line (람다's 목표 늘 진하게 switch). */
    protected void banner(Canvas c,String l){
        if(noted){ovBand=l;return;}
        float w=width(l,18,Typeface.DEFAULT_BOLD)+40;
        round(c,400-w/2,60,400+w/2,96,8,0xee101315);outline(c,400-w/2,60,400+w/2,96,8,1.5f,0xff4b5a62);
        bold(c,l,400,85,18,0xffe1edf2,Paint.Align.CENTER);
    }
    /** 폰 세로 전용 배치 (Board, owner 12-14): the look dots and the name band are noted here instead of drawn into the car
     *  picture, whose pieces would cut them; the board draws them once over its pieces (PitRenderer.lookOverlay). Off on the car.
     *  noted: only that (a page lying down, its margin left out); overlay: upright, the still art drawn too, not its bitmap. */
    static boolean overlay,noted;static int ovDot=-1,ovDots;static String ovBand;
    protected void lookDots(Canvas c,int i,int n,float y){if(noted){ovDot=i;ovDots=n;return;}for(int k=0;k<n;k++)dot(c,400+(k-(n-1)/2f)*12,y,2.4f,k==i?0xff8a949a:0xff23282b);}
    /** True while the layout shows the now-playing track itself, so the track-change bar stays off. */
    boolean showsMusic(){return false;}
    /** True when the layout has its own track controls, so the corner album-art button is not drawn or tappable. */
    boolean ownsMediaToggle(){return false;}

    /** Display text in the selected language (Korean source strings, translations/en.json). */
    protected static String t(String ko){return com.veloster.i18n.UiText.t(ko);}
    /** Fixed-palette screens: their own accent. Other themes recolour the palette around it (Theme.tint); N keeps it. */
    protected int tintKey;
    /** Colours tint leaves alone: warnings, ok / caution, per-gear inks. The theme's danger and accent and the drive-mode
     *  accent always stay. */
    protected int[] keep={};
    /** B (Look, owner 12-19): greys to the warm grey steps (a fixed palette keeps its own hues), faces rounded (Look.R_CARD),
     *  grey frames dropped, numbers from 26 px thin. Set by the screens that take it (all but 신스웨이브). */
    protected boolean b;
    /** While set, B leaves the weight alone (RPM: the downshift targets stay bold, owner: they read first). */
    protected boolean firm;
    /** An info screen (레이스 · 부스트 · RPM 등): B's shapes, the colours as before B (Look.info, owner 12-19 item 356). The gauge art keeps B's. */
    protected boolean info;
    protected int col(int c){
        if(b&&!info&&(themed||Look.neutral(c)&&!kept(c)))return Look.map(c);   // keep: a palette's own dark inks (VFD's unlit redline) stay
        if(themed)return Theme.current().map(c);
        if(tintKey==0)return c;
        Theme t=Theme.current();int rgb=c|0xff000000;
        if(rgb==(t.danger|0xff000000)||rgb==(t.accent|0xff000000)||rgb==(Theme.modeAccent()|0xff000000))return c;
        for(int k:keep)if((k|0xff000000)==rgb)return c;
        return modeTint?Theme.wear(c,tintKey,t.map(0xffa4d9ef)):follow&&plainN()?Theme.wear(c,tintKey,t.accent):t.tint(c,tintKey);
    }
    private boolean kept(int c){for(int k:keep)if((k|0xff000000)==(c|0xff000000))return true;return false;}
    protected static int danger(){return Theme.current().danger;}
    /** The shift cue of the state being drawn (CarEngine's: 설정 → RPM 변속 목표), set by PitRenderer before a frame. Every
     *  SHIFT lamp and word goes by it (owner 12-18 all_dup 6A), the same as the race tab, F1 and the page edge. */
    static ShiftGuide.Cue shiftCue;
    protected static boolean shiftNow(){ShiftGuide.Cue q=shiftCue;return q!=null&&q.shift;}
    protected float v(int i){return i>=0&&i<s.length&&s[i].valid&&!Float.isNaN(s[i].value)&&!Float.isInfinite(s[i].value)?Telemetry.displayValue(i,s[i].value):Float.NaN;}
    protected static String fmt(String f,float x){return Float.isNaN(x)?"—":Telemetry.format(f,x);}
    protected static float clamp(float x,float a,float b){return Math.max(a,Math.min(b,x));}
    protected float boostTop(){return st==null?DriveStats.boostTop(Float.NaN):st.boostTop();}
    protected String gear(){return Telemetry.gearText(v(8),v(Telemetry.GEAR_SELECTOR),prof);}
    /** DCT manual gate ("M3"): layouts with a one-digit gear slot draw the digit there and a small M beside it. */
    protected static boolean manualGate(String g){return g.length()>1&&g.charAt(0)=='M';}
    protected static boolean blink(long now,long period){return now%period<period/2;}
    /** The wall clock for this screen's clock text / time of day: one Calendar kept and set again only when the second
     *  changes (a new Calendar every frame was garbage for the collector). UI thread only: call it from draw() (a frame is
     *  serialised per screen, so warm()'s background frame is covered); do not keep or change what it returns. */
    protected java.util.Calendar wallClock(){
        long sec=(Example.on()?Example.wall():System.currentTimeMillis())/1000;
        if(wall==null)wall=java.util.Calendar.getInstance();
        if(sec!=wallSec){wallSec=sec;wall.setTimeZone(java.util.TimeZone.getDefault());wall.setTimeInMillis(sec*1000);}   // the zone too, as getInstance() did
        return wall;
    }
    private java.util.Calendar wall;private long wallSec=-1;

    protected void fill(Canvas c,float l,float t,float rr,float b,int color){p.setStyle(Paint.Style.FILL);p.setColor(col(color));c.drawRect(l,t,rr,b,p);}
    protected void round(Canvas c,float l,float t,float rr,float b,float rad,int color){
        if(this.b&&rad<Look.R_CARD&&rr-l>=24&&b-t>=24)rad=Math.min(Look.R_CARD,Math.min(rr-l,b-t)/2);   // B: a face's corner
        p.setStyle(Paint.Style.FILL);p.setColor(col(color));
        if((rr-l)*(b-t)<60000||rad<=0){r.set(l,t,rr,b);c.drawRoundRect(r,rad,rad,p);return;}
        // 4.2 keeps 1 MB of round rectangles, about six of these, and 10 MB of paths (from upstream 760eed8f).
        roundPath.reset();
        for(int i=0;i<4;i++){
            float x=i==0||i==3?l:rr-2*rad,y=i<2?t:b-2*rad;
            r.set(x,y,x+2*rad,y+2*rad);roundPath.arcTo(r,180+90*i,90);
        }
        roundPath.close();c.drawPath(roundPath.kept(),p);
    }
    private final KeyPath roundPath=new KeyPath();
    protected void outline(Canvas c,float l,float t,float rr,float b,float rad,float width,int color){
        if(this.b&&width<=1.5f&&rr-l>=24&&b-t>=24&&Look.neutral(color)&&lum(color)<=90)return;   // B: no dark frames round a face; a light or coloured edge (the chosen one, a warning) and an icon's line stay
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);p.setColor(col(color));r.set(l+width/2,t+width/2,rr-width/2,b-width/2);
        if(rad>0)c.drawRoundRect(r,rad,rad,p);else c.drawRect(r.left,r.top,r.right,r.bottom,p);p.setStyle(Paint.Style.FILL);
    }
    protected void line(Canvas c,float x1,float y1,float x2,float y2,float width,int color){
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);p.setColor(col(color));c.drawLine(x1,y1,x2,y2,p);p.setStyle(Paint.Style.FILL);
    }
    /** Lets go of the bitmaps this screen keeps between frames (the dashboard is out of sight: only the floating window, or
     *  nothing, is drawn); each is made again the next time the screen draws. UI thread. */
    void trim(){memoClear();kStill=recycle(kStill);kStillKey=0;}
    // ---- still layer (speed_draw 12-20, as BoostCluster / TrainCluster): what a screen draws the same every frame, once into an
    // 800 x 428 bitmap of the body, made again when its key (the screen's own + theme, drive-mode accent, B night) changes.
    private Bitmap kStill;private long kStillKey;
    /** Still layers made (SpeedDrawTest). */
    int bakes;
    /** The screen's still part, drawn under the frame (body coordinates, y from 52). */
    protected void stillPart(Canvas c){}
    /** Puts the still part down: from the kept bitmap, or drawn (/sdcard/i30pd_nostill). */
    protected final void still(Canvas c,long k){
        if(!PitRenderer.stillOn){stillPart(c);return;}
        k=key(key(k,com.veloster.i18n.UiText.language().hashCode()),Telemetry.torqueUnit);long own=k;   // labels and units stand in it, in the stored one too
        k=key(key(key(k,System.identityHashCode(Theme.current())),Theme.modeAccent()),Look.key());
        if(phone)k=key(key(key(k,ex),ey),(overlay?1:0)|(noted?2:0));
        float w=800+ex,h=428+ey;boolean made=!stale(kStill,w,h);
        if(!made||k!=kStillKey){if(!made){kStill=recycle(kStill);kStill=sheet(w,h,false);}
            String n=getClass().getSimpleName();kStill.eraseColor(0);
            if(!stored(kStill,n,own)){Canvas b=on(kStill);b.translate(0,-52);stillPart(b);bakes++;store(kStill,n,own);}
            kStillKey=k;}
        put(c,kStill,0,52,w,h);
    }
    /** Frees a let-go bitmap's pixels now rather than at the next collections (a bitmap waits for its finalizer: on the
     *  V141 emulator 2.2 MB of trimmed bitmaps were still held a while after trim). Null-safe; returns null for the field. */
    static Bitmap recycle(Bitmap b){if(b!=null&&!b.isRecycled())b.recycle();return null;}
    static void recycle(Bitmap[] bs){if(bs!=null)for(int i=0;i<bs.length;i++)bs[i]=recycle(bs[i]);}
    static void recycle(java.util.Map<?,Bitmap> m){for(Bitmap b:m.values())recycle(b);m.clear();}
    protected static Bitmap bitmap(int w,int h){return Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);}
    /** Half the memory of bitmap(): only for a layer whose whole rectangle is painted before it is drawn (from upstream 5dae7c40). */
    static Bitmap opaqueBitmap(int w,int h){return Bitmap.createBitmap(w,h,Bitmap.Config.RGB_565);}
    /** An opaque picture decoded straight to 16 bits, dithered. The caller closes the stream. */
    static Bitmap decodeOpaque(java.io.InputStream in,boolean mutable){
        android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();
        o.inMutable=mutable;o.inDither=true;o.inPreferredConfig=Bitmap.Config.RGB_565;
        return android.graphics.BitmapFactory.decodeStream(in,null,o);
    }
    /** Draws part of a cached bitmap into a screen rectangle, nearest neighbour. */
    protected void blit(Canvas c,Bitmap b,int sx,int sy,int sw,int sh,float l,float t,float rr,float bt){
        srcRect.set(sx,sy,sx+sw,sy+sh);r.set(l,t,rr,bt);c.drawBitmap(b,srcRect,r,bmpPaint);
    }
    /** Fills the current path. */
    protected void poly(Canvas c,int color){p.setStyle(Paint.Style.FILL);p.setColor(col(color));c.drawPath(path.kept(),p);}
    protected void dot(Canvas c,float x,float y,float rad,int color){p.setStyle(Paint.Style.FILL);p.setColor(col(color));c.drawCircle(x,y,rad,p);}
    protected void ring(Canvas c,float x,float y,float rad,float width,int color){
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);p.setColor(col(color));c.drawCircle(x,y,rad,p);p.setStyle(Paint.Style.FILL);
    }
    protected void text(Canvas c,String str,float x,float y,float size,int color,Paint.Align align,Typeface face){
        p.setStyle(Paint.Style.FILL);p.setColor(col(color));p.setTypeface(face(size,face));p.setFakeBoldText(face!=null&&face==LyricLayout.cjkBold);p.setTextSize(size);p.setTextAlign(align);NumText.draw(c,str,x,y,p);
    }
    protected void bold(Canvas c,String str,float x,float y,float size,int color,Paint.Align align){text(c,str,x,y,size,color,align,Typeface.DEFAULT_BOLD);}
    /** The edge under a number a needle passes, w wide in all, in the dial's own colour: then text() over it (owner 12-24). */
    protected void edge(Canvas c,String str,float x,float y,float size,float w,int color,Typeface face){
        p.setTypeface(face(size,face));p.setTextSize(size);p.setTextAlign(Paint.Align.CENTER);p.setStyle(Paint.Style.FILL_AND_STROKE);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeWidth(w);p.setColor(color);
        NumText.draw(c,str,x,y,p);p.setStrokeJoin(Paint.Join.MITER);p.setStyle(Paint.Style.FILL);
    }
    /** Does a needle from (0,0) along (dx,dy), pad wide to each side, pass the box hw x hh round (cx,cy)? */
    protected static boolean passes(float dx,float dy,float pad,float cx,float cy,float hw,float hh){return cx*dx+cy*dy>0&&Math.abs(cx*dy-cy*dx)<Math.abs(dy)*hw+Math.abs(dx)*hh+pad;}
    protected void mono(Canvas c,String str,float x,float y,float size,int color,Paint.Align align){text(c,str,x,y,size,color,align,Typeface.MONOSPACE);}
    private final NumText.Memo widths=new NumText.Memo();
    /** The face text() draws in: in B a number from 26 px thin (not a monospace one). */
    protected Typeface face(float size,Typeface face){return b&&!firm&&face!=Typeface.MONOSPACE?ThemeShapes.num(size,face):face;}
    protected float width(String str,float size,Typeface face){p.setTypeface(face(size,face));p.setTextSize(size);return widths.width(str,p);}   // as wide as text() draws it
    /** text(), shrunk to fit width w (an English label longer than the Korean one stays inside its box). */
    protected void fitText(Canvas c,String str,float x,float y,float size,float w,int color,Paint.Align align,Typeface face){
        float tw=width(str,size,face);NumText.room=w;try{text(c,str,x,y,tw>w?Math.max(8,size*w/tw):size,color,align,face);}finally{NumText.room=0;}
    }
    /** One line at x/baseline y inside width w; wider than that it flows (looping, with a gap) instead of ending in …. */
    protected void marquee(Canvas c,String str,float x,float y,float w,float size,int color,Typeface face,float pxPerSec){
        float tw=width(str,size,face);
        if(tw<=w){text(c,str,x,y,size,color,Paint.Align.LEFT,face);return;}
        float gap=48,period=tw+gap,off=(now/1000f*pxPerSec)%period;
        c.save();c.clipRect(x,y-size-2,x+w,y+size*0.35f);
        text(c,str,x-off,y,size,color,Paint.Align.LEFT,face);
        text(c,str,x-off+period,y,size,color,Paint.Align.LEFT,face);
        c.restore();
    }
    /** Key colours: face, top highlight, shadow lip, lamp, label. */
    static final int[] KEY_GREEN={0xff1f4a2c,0xff3a7a4c,0xff0f2416,0xff2fe06a,0xfff2f2f4},KEY_RED={0xff5a2420,0xff8a3a32,0xff2a100e,0xffff3b2f,0xfff2f2f4},
        KEY_AMBER={0xff4a3a12,0xff7a6224,0xff241c08,0xffffb000,0xfff2f2f4},KEY_GREY={0xff26262a,0xff3a3a40,0xff121214,0xff3a3a40,0xff6a6a70},
        KEY_SLATE={0xff2c2e33,0xff484b52,0xff141518,0xff3a3a40,0xfff2f2f4};   // GREY: a dead key; SLATE: a live neutral one
    /** A raised meter key in (l,t)-(r,b): dark recess, shadow lip, face, a highlight along the top, a lamp on the left and
     *  the label at up to size px (shrunk to fit). k: KEY_*; lamp overrides k's lamp colour (0: k's). */
    protected void key(Canvas c,float l,float t,float r,float b,String label,float size,int[] k,int lamp){
        round(c,l,t,r,b,9,0xff0a0a0b);round(c,l+4,t+7,r-4,b-4,7,k[2]);round(c,l+4,t+3,r-4,b-9,7,k[0]);fill(c,l+12,t+5,r-12,t+7,k[1]);
        float cy=(t+3+b-9)/2;ring(c,l+30,cy,9,2,0xff0a0a0b);dot(c,l+30,cy,7,lamp!=0?lamp:k[3]);
        float s=size;while(s>12&&width(label,s,Typeface.DEFAULT_BOLD)>r-l-58)s--;
        bold(c,label,(l+39+r-4)/2,cy+s*0.36f,s,k[4],Paint.Align.CENTER);
    }
    /** Pointer from (cx,cy) at deg clockwise from 12 o'clock. */
    protected static float px(float cx,float r,float deg){return cx+(float)Math.sin(Math.toRadians(deg))*r;}
    protected static float py(float cy,float r,float deg){return cy-(float)Math.cos(Math.toRadians(deg))*r;}

    // Seven-segment digits: lit segments in on, unlit ones as a faint ghost (off may be 0 to skip them).
    private static final String[] SEG={"abcdef","bc","abdeg","abcdg","bcfg","acdfg","acdefg","abc","abcdefg","abcdfg"};
    private static String segs(char ch){return ch>='0'&&ch<='9'?SEG[ch-'0']:ch=='-'?"g":ch=='n'||ch=='N'?"ceg":ch=='P'?"abefg":ch=='R'?"eg":ch=='D'?"bcdeg":"";}   // gears P r n d
    /** seg7's width for str at height h, nothing drawn. */
    protected static float seg7W(String str,float h){
        float w=h*0.5f,gap=h*0.17f,t=Math.max(2,h*0.115f),tw=-gap;
        for(int i=0;i<str.length();i++){char ch=str.charAt(i);tw+=ch=='.'||ch==':'||ch=='•'?t*1.6f:w+gap;}
        return tw;}
    /** Draws str (digits, '-', ' ', '.', ':', '•' a mid dot, the gear letters P R N D) right-aligned at x (or left when left), height h;
     *  returns its width. on 0: the ghosts only, off 0: the lit segments only (a still layer has the ghosts). */
    protected float seg7(Canvas c,String str,float x,float y,float h,int on,int off,boolean left){
        float w=h*0.5f,gap=h*0.17f,t=Math.max(2,h*0.115f),tw=seg7W(str,h);
        float cx=left?x:x-tw;
        for(int i=0;i<str.length();i++){
            char ch=str.charAt(i);
            if(ch=='.'||ch==':'||ch=='•'){
                float dx=cx+t*0.3f-gap*0.35f;
                if(on==0){}   // ghosts only (a still layer): no lit dots
                else if(ch=='.')fill(c,dx,y+h-t,dx+t,y+h,on);else if(ch=='•')fill(c,dx,y+h*0.5f-t/2,dx+t,y+h*0.5f+t/2,on);else{fill(c,dx,y+h*0.3f-t/2,dx+t,y+h*0.3f+t/2,on);fill(c,dx,y+h*0.68f-t/2,dx+t,y+h*0.68f+t/2,on);}
                cx+=t*1.6f;continue;
            }
            String lit=segs(ch);
            if(on!=0)digit(c,lit,cx,y,w,h,t,on,true);
            if(off!=0)digit(c,lit,cx,y,w,h,t,off,false);
            cx+=w+gap;
        }
        return tw;
    }
    /** A digit's lit (or, lit false, unlit) segments as one shape: one drawPath a digit and colour instead of one a
     *  segment (the VFD screen drew 270 paths a frame). */
    private void digit(Canvas c,String lit,float x,float y,float w,float h,float t,int color,boolean lighted){
        float g=t*0.2f,hh=h/2;int mask=0;
        for(int i=0;i<7;i++)if((lit.indexOf(SEGS.charAt(i))>=0)==lighted)mask|=1<<i;
        if(mask==0)return;
        long sk=key(key(key(key(key(key(mask+200,x),y),w),h),t),g);
        Path m=memoGet(sk);
        if(m==null){   // first time at this place and size: build the shape once (speed_draw 12-20: was every frame, 47 % of 80년대's draw)
        base=y+h;path.reset();
        for(int i=0;i<7;i++){
            char k=SEGS.charAt(i);if((mask&1<<i)==0)continue;
            switch(k){
                case 'a':hseg(x+t/2+g,x+w-t/2-g,y+t/2,t);break;
                case 'g':hseg(x+t/2+g,x+w-t/2-g,y+hh,t);break;
                case 'd':hseg(x+t/2+g,x+w-t/2-g,y+h-t/2,t);break;
                case 'f':vseg(x+t/2,y+t/2+g,y+hh-g,t);break;
                case 'e':vseg(x+t/2,y+hh+g,y+h-t/2-g,t);break;
                case 'b':vseg(x+w-t/2,y+t/2+g,y+hh-g,t);break;
                default:vseg(x+w-t/2,y+hh+g,y+h-t/2-g,t);break;
            }
        }
        m=memo(sk);}
        if(segGlow>0&&lighted){   // halo: two soft strokes of the same shape under it (no blur filter on the head unit's renderer)
            int rgb=col(color)&0xffffff;p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.ROUND);
            float spread=Math.min(segGlow,1.5f+t*0.5f);   // px beyond the segment's edge
            p.setStrokeWidth(2*spread);p.setColor(rgb|0x1c000000);c.drawPath(m,p);
            p.setStrokeWidth(spread);p.setColor(rgb|0x30000000);c.drawPath(m,p);p.setStrokeJoin(Paint.Join.MITER);
        }
        p.setStyle(Paint.Style.FILL);p.setColor(col(color));c.drawPath(m,p);
    }
    /** Seven-segment halo: the most it spreads past a segment's edge, px (0: none). 레트로 9종 sets it for its lit layer. */
    protected float segGlow;
    private static final String SEGS="abcdefg";
    private float base;
    /** Segment corner, slanted 0.1 to the right per unit of height above the digit's baseline. */
    private void pt(boolean first,float x,float y){float sx=x+(base-y)*0.1f;if(first)path.moveTo(sx,y);else path.lineTo(sx,y);}
    private void hseg(float x1,float x2,float yc,float t){pt(true,x1,yc);pt(false,x1+t/2,yc-t/2);pt(false,x2-t/2,yc-t/2);pt(false,x2,yc);pt(false,x2-t/2,yc+t/2);pt(false,x1+t/2,yc+t/2);path.close();}
    private void vseg(float xc,float y1,float y2,float t){pt(true,xc,y1);pt(false,xc+t/2,y1+t/2);pt(false,xc+t/2,y2-t/2);pt(false,xc,y2);pt(false,xc-t/2,y2-t/2);pt(false,xc-t/2,y1+t/2);path.close();}
    protected static int mix(int a,int b,float t){
        int o=0xff000000;for(int sh=0;sh<24;sh+=8){int x=(a>>sh)&255,y=(b>>sh)&255;o|=Math.round(y+(x-y)*t)<<sh;}return o;
    }
}
