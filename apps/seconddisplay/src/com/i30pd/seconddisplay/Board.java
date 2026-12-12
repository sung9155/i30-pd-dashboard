package com.i30pd.seconddisplay;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import com.veloster.vehicle.CarEngine;
import com.veloster.vehicle.ClusterPicker;
import com.veloster.vehicle.NumText;
import com.veloster.vehicle.PageGrid;
import com.veloster.vehicle.PitRenderer;
import com.veloster.vehicle.SpareCell;
import com.veloster.vehicle.Telemetry;
import com.veloster.vehicle.Tiles;
import com.veloster.vehicle.VehicleProfile;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The pages on screen. Landscape and portrait each show their own set (Pages.of, one list placed for each shape): turning
 *  the phone switches set and keeps the page on show (the same index in both). 계기판 pages: the dashboard's own PitRenderer, 800 x 480 kept in proportion;
 *  칸 배치: the grid, every tile drawn by tile() whichever set it is in (number, bar, last-minute graph, gear). Then the
 *  shift flash, the status line, page dots and the menu button. Swipe for the next page; 칸 편집 drags tiles (the corner
 *  dot resizes). ~30 frames a second while shown. */
final class Board extends View {
    final MainActivity a;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final RectF r=new RectF(),q=new RectF();final Path path=new Path();
    final Map<Integer,PitRenderer> renderers=new HashMap<Integer,PitRenderer>();
    // the dashboard's palette (PitRenderer, RaceRenderer), through the theme: every piece the phone draws itself uses these
    private static final int BG=PitRenderer.BG,PANEL=PitRenderer.PANEL,LINE=PitRenderer.LINE,TRACK=com.veloster.vehicle.RaceRenderer.TRACK,
        BLUE=PitRenderer.BLUE,WHITE=PitRenderer.WHITE,MUTED=PitRenderer.MUTED,AMBER=PitRenderer.AMBER;
    private static int T(int c){return com.veloster.vehicle.Theme.current().map(c);}
    private static int D(){return com.veloster.vehicle.Theme.current().danger;}
    /** The dashboard's cell in px rect b: SpareCell.panel at dp scale (its 12 cut = 12 dp). */
    private void cell(Canvas c,RectF b,int edge,int width){
        c.save();c.scale(dp,dp);SpareCell.panel(c,p,path,q,b.left/dp,b.top/dp,b.right/dp,b.bottom/dp,T(PANEL),edge,width);c.restore();}
    boolean editing,night,nightSet,listOpen;
    /** HUD 모드 (owner 2026-12-11): the phone flat under the windscreen, read in its reflection. The board alone is flipped
     *  by its view transform (setScaleX / setScaleY -1 about the centre: drawn as always, no per-frame cost; touches are
     *  mapped back by the framework); no status bar (bar() 0), no ☷ or 편집; a hold anywhere turns it off
     *  (MainActivity.hudOff). 내 차's 3D surface cannot be flipped by a view transform: not shown then. */
    boolean hud;
    void hud(boolean on,boolean upDown){
        hud=on;setScaleX(on&&!upDown?-1:1);setScaleY(on&&upDown?-1:1);
        if(on){listOpen=false;listEdit=false;editing=false;}
        removeCallbacks(syncCar);post(syncCar);invalidate();}
    /** ☷ 편집 (hold in the list, owner 2026-12-10): pages dragged into order, 켬 · 끔; 완료 or back leaves it. */
    boolean listEdit;
    /** ☷'s scroll, px down; 다른 화면 as drawn last (Pages.others), what a tap on them picks. */
    float listScroll;private final android.widget.OverScroller listFling;
    @Override public void computeScroll(){if(listOpen&&listFling.computeScrollOffset()){listScroll=listFling.getCurrY();postInvalidateOnAnimation();}}private java.util.List<Pages.Page> others=new java.util.ArrayList<Pages.Page>();
    private final GestureDetector gestures;private float dp;
    /** 재생 바: over the page's foot while a recording plays (ReplayBar). */
    final ReplayBar replayBar;
    private int rate,lastLines;private long rateAt;
    private final long[] gt=new long[Trace.N];private final float[] gv=new float[Trace.N];

    Board(MainActivity a){
        super(a);this.a=a;replayBar=new ReplayBar(a);dp=getResources().getDisplayMetrics().density;listFling=new android.widget.OverScroller(a);setBackgroundColor(0xff000000);
        gestures=new GestureDetector(a,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){listFling.forceFinished(true);return true;}
            @Override public boolean onFling(MotionEvent e1,MotionEvent e2,float vx,float vy){
                if(listOpen){listFling.fling(0,Math.round(listScroll),0,Math.round(-vy),0,0,0,Math.round(PageGrid.maxScroll));postInvalidateOnAnimation();return true;}   // the list goes on after a flick
                if(scrolling)return false;
                if(e1==null||Math.abs(vx)<Math.abs(vy)*1.5f||Math.abs(e2.getX()-e1.getX())<getWidth()/8f)return false;
                Board.this.a.turn(vx<0?1:-1);return true;}   // off pages skipped; from a layout picked in 다른 화면: back to the page it covered
            @Override public boolean onScroll(MotionEvent e1,MotionEvent e2,float dx,float dy){   // the list: up and down when it is longer than the screen
                if(!listOpen)return false;listScroll=Math.max(0,Math.min(PageGrid.maxScroll,listScroll+dy));invalidate();return true;}
            @Override public boolean onSingleTapUp(MotionEvent e){float x=e.getX(),y=e.getY();
                if(gearHit(x,y)){listOpen=false;Board.this.a.menu();}
                else if(menuHit(x,y)){listOpen=!listOpen;listScroll=0;listEdit=false;}   // ☷: the page list, as the dashboard header's
                else if(listOpen&&listEdit){float gy=y-bar();int i=PageGrid.hit(x,gy),n=Board.this.a.list().size();
                    if(PageGrid.doneAt(x,gy))listEdit=false;
                    else if(i>=0&&i<n){if(PageGrid.markAt(i,x,gy))Board.this.a.togglePage(i);else Board.this.a.pageActions(i);}   // the mark: 켬 · 끔; the rest: the page's menu (이름 · 화면 · 삭제)
                    else if(i==n)Board.this.a.pagesMenu();else if(i>n&&i-n-1<others.size())Board.this.a.raise(others.get(i-n-1));}   // 미사용: where to put it
                else if(listOpen){int i=PageGrid.hit(x,y-bar()),n=Board.this.a.list().size();listOpen=false;
                    if(i==n)Board.this.a.pagesMenu();else if(i>=0&&i<n)Board.this.a.go(i);else if(i>n&&i-n-1<others.size())Board.this.a.peek(others.get(i-n-1));}   // 다른 화면: shown at once
                else if(musicHeld)musicHeld=false;   // 가사 싱크 held: its steps are done
                else if(!reportTap(x,y)&&!musicTap(x,y)&&!powerTap(x,y)&&!ecoTap(x,y))taxiTap(x,y);
                invalidate();return true;}
            @Override public void onLongPress(MotionEvent e){
                if(musicDir!=0)return;   // 가사 싱크 held: not the menu
                if(hud){Board.this.a.hudOff();return;}   // HUD 모드: a hold anywhere is the way out (no bar to reach 설정)
                if(listOpen){int i=PageGrid.hit(e.getX(),e.getY()-bar()),n=Board.this.a.list().size();
                    if(i>n&&i-n-1<others.size())Board.this.a.raise(others.get(i-n-1));   // 미사용: hold = 올리기, a window asks where (owner 2026-12-11; was: added at the end at once)
                    else if(!listEdit){listEdit=true;if(i>=0&&i<n){listDrag=i;listDragging=false;ldX=e.getX();ldY=e.getY();}invalidate();}   // anywhere else: 편집, the page held goes on into a drag
                    return;}
                DriveLog.Trip t=reportRow(e.getX(),e.getY());if(t!=null){Board.this.a.deleteTrip(t);return;}
                int card=cardAt(e.getX(),e.getY());if(card>=0){Board.this.a.cardDialog(Board.this.a.current(),card,cardSig[card],cardLook[card]);return;}   // 게이지 · 그래프: hold a card to change it, as on the dashboard
                Board.this.a.menu();}
        });
    }
    boolean portrait(){return a.portrait;}
    /** ☷ 편집's drag: a page held and moved follows the finger, the others make room as it passes (MainActivity.movePage);
     *  saved when it lets go. A touch elsewhere is the detector's (taps, the list's scroll). */
    private int listDrag=-1;private boolean listDragging,railing;private float ldX,ldY,dragX,dragY,rail0;
    /** owner 2026-12-11: a page under the finger drags at once, so 편집 scrolls on the rail at the right (PageGrid.RAIL; the
     *  thumb follows the finger) and, while a page is dragged, by itself near the list's top or the drop bar (autoScroll).
     *  Dropped on 미사용으로 (PageGrid.trash), the page leaves the set (MainActivity.unuse). */
    private boolean dragTouch(MotionEvent e){
        float x=e.getX(),y=e.getY(),gy=y-bar();int n=a.list().size();
        if(railing&&e.getActionMasked()!=MotionEvent.ACTION_DOWN){float track=Math.max(1,getHeight()-bar()-PageGrid.HEAD*dp-2*PageGrid.PAD*dp),all=getHeight()-bar()+PageGrid.maxScroll;
            listScroll=Math.max(0,Math.min(PageGrid.maxScroll,rail0+(y-ldY)*all/track));invalidate();   // the thumb under the finger: the list moves the screen's worth of the track
            if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL)railing=false;return true;}
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:{listDragging=false;railing=PageGrid.railAt(x);listDrag=-1;
                if(railing){listFling.forceFinished(true);ldY=y;rail0=listScroll;return true;}
                int i=PageGrid.hit(x,gy);listDrag=i>=0&&i<n&&!PageGrid.markAt(i,x,gy)&&!PageGrid.doneAt(x,gy)?i:-1;ldX=x;ldY=y;return false;}
            case MotionEvent.ACTION_MOVE:
                if(listDrag<0||listDrag>=n)return false;
                if(!listDragging){if(Math.hypot(x-ldX,y-ldY)<10*dp)return false;listDragging=true;listFling.forceFinished(true);
                    MotionEvent c=MotionEvent.obtain(e);c.setAction(MotionEvent.ACTION_CANCEL);gestures.onTouchEvent(c);c.recycle();}   // no tap, hold or scroll from this touch
                dragX=x;dragY=gy;dragTo();removeCallbacks(autoScroll);if(edgeSpeed()!=0)postOnAnimation(autoScroll);
                invalidate();return true;
            case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:{
                boolean was=listDragging;int from=listDrag;listDragging=false;listDrag=-1;removeCallbacks(autoScroll);
                if(was){if(e.getActionMasked()==MotionEvent.ACTION_UP&&PageGrid.trashAt(gy)&&from>=0&&from<n)a.unuse(from);else a.savePages();invalidate();}
                return was;}
            default:return listDragging;}
    }
    /** The dragged page to the tile under the finger (not over the drop bar: no reorder there). */
    private void dragTo(){int n=a.list().size();if(PageGrid.trashAt(dragY))return;int t=PageGrid.hit(dragX,dragY);if(t>=0&&t<n&&t!=listDrag){a.movePage(listDrag,t);listDrag=t;}}
    /** px a frame the list scrolls by itself while a page is held near its top (up) or just over the drop bar (down): up to
     *  14 dp, deeper is faster. */
    private float edgeSpeed(){
        float zone=56*dp,h=getHeight()-bar(),low=h-PageGrid.TRASH*dp;
        if(dragY<zone)return -14*dp*(1-Math.max(0,dragY)/zone);
        if(dragY>low-zone&&dragY<low)return 14*dp*(dragY-(low-zone))/zone;
        return 0;}
    private final Runnable autoScroll=new Runnable(){public void run(){
        if(!listDragging||!listOpen)return;dragTo();   // the tiles' places as the last frame drew them
        float v=edgeSpeed(),s=Math.max(0,Math.min(PageGrid.maxScroll,listScroll+v));
        if(v==0||s==listScroll)return;listScroll=s;invalidate();postOnAnimation(this);}};
    /** Turned: the other set comes up on its own page (configChanges keeps the activity and everything in it). */
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){
        boolean port=h>w;if(port!=a.portrait){a.portrait=port;editing=false;if(a.peek!=null&&a.peek.type==Pages.DASH)a.peek.rows=Pages.rowsFor(a.peek.screen,port);}   // a picked layout stays, placed for the new shape
        pageChanged();
    }
    /** A new page or screen: the others let their bitmaps go. */
    /** When the page last changed: the page dots show for 2 s after, then fade (they never sit on the tiles' edges). */
    private long dotsAt=SystemClock.uptimeMillis();
    void pageChanged(){Pages.Page pg=a.current();dotsAt=SystemClock.uptimeMillis();peekShown=null;recDirty=true;
        for(Map.Entry<Integer,PitRenderer> e:renderers.entrySet())if(pg.type!=Pages.DASH||e.getKey()!=pg.screen)e.getValue().trim();
        for(PitRenderer r:spareR)r.trim();spareKey=0;
        if(pg.type!=Pages.DASH){if(cutBmp!=null)cutBmp.recycle();cutBmp=null;}
        if(pg.type!=Pages.DASH||pg.screen!=ClusterPicker.NEON_DRIVE)neon=null;   // its baked scenery goes with it
        // posted, not run: a turn calls this from onSizeChanged inside the root FrameLayout's layoutChildren, and adding or
        // removing 내 차's view there left a null child in that loop (0.72, 12-11: NPE View.getVisibility on a turn)
        removeCallbacks(syncCar);post(syncCar);invalidate();}
    PitRenderer renderer(int s){
        PitRenderer x=renderers.get(s);if(x==null){x=new PitRenderer();renderers.put(s,x);}
        boolean sym=s>ClusterPicker.F1;x.setSymmetric(sym);x.setPage(sym?ClusterPicker.page(s):0);
        x.clock12=a.cfg.clock12;x.setSpeedCal(a.cfg.speedCal,a.cfg.speedCalRatio,a.cfg.speedCalSamples);x.setOverviewLayout(a.cfg.overview);return x;   // the car's settings (RemoteConfig)
    }

    /** A colour change (the car's 테마 or 모드 색 coming in) fades over 0.5 s like the dashboard's (Crossfade.look). */
    private final com.veloster.vehicle.Crossfade fade=new com.veloster.vehicle.Crossfade();
    @Override protected void onDraw(Canvas c){
        final int w=getWidth(),h=getHeight();long now=SystemClock.uptimeMillis();
        CarEngine.CarState st=state(now);
        a.cfg.mode(st!=null?st.samples[Telemetry.DRIVE_MODE]:null);
        fade.look(w,h,false,now,new com.veloster.vehicle.Crossfade.Old(){public void draw(Canvas o){paint(o,w,h);}});
        long t0=frameLog?System.nanoTime():0;paint(c,w,h);if(frameLog){long d=System.nanoTime()-t0;drawNs+=d;drawMax=Math.max(drawMax,d);}fade.draw(c,now);removeCallbacks(nextFrame);removeCallbacks(draw);
        if(carWanted()!=carOn||carOn&&carTop!=Math.round(bar())){removeCallbacks(syncCar);post(syncCar);}   // the page list opened or closed, the bar moved   // one chain: an extra invalidate() (page change) started a second chain (40-60 fps)
        if(busy(now)){asleep=false;postOnAnimation(nextFrame);}   // every 2nd vsync: a 33 ms delay past a vsync became 50 ms (20 fps)
        else{asleep=true;postDelayed(draw,1000);}   // nothing moves: a frame a second (clock, Hz, stale), a car line wakes it (wake)
    }
    private final Runnable draw=new Runnable(){public void run(){invalidate();}},nextFrame=new Runnable(){public void run(){postOnAnimation(draw);}};   // vsync +1 skips, +2 draws
    /** Draws only while something changes (owner 12-09: it drew 30 fps always, ~75 % of a core on a Mi A1): a car line
     *  since the last frame, a needle or bar still gliding, a colour fade (and 음악 화면 색's on a new track, 파워트레인's clutch boxes on a shift), the shift flash, the
     *  page dots fading. */
    private int drawnLines=-1;private volatile boolean asleep;
    private boolean busy(long now){
        a.gearsSync();   // the car's 01A5 pace follows this page
        int l=a.lines;boolean line=l!=drawnLines;drawnLines=l;
        int why=(line?1:0)|(com.veloster.vehicle.Glide.anyMoving(now)?2:0)|(fade.running(now)?8:0)|(com.veloster.vehicle.AlbumColor.fading(now)||com.veloster.vehicle.GearRpm.fading(now)?4:0)|(a.shiftNow()?16:0)|(now-dotsAt<2600?32:0)|(alwaysDraw?128:0)|(listOpen&&thumbWant!=null&&!touching?512:0)|(!listOpen&&replayBar.busy(now)?1024:0)
            |(a.current().type==Pages.DASH&&a.current().screen==ClusterPicker.NEON_DRIVE&&a.fresh()?256:0)
            |(a.current().type==Pages.DASH&&a.current().screen==ClusterPicker.MUSIC&&musicMoving()?2048:0);   // 네온 드라이브: the road and the scenery move on their own; 음악: only its crossfade and sliding title (owner 12-12: it drew every vsync while a track played)
        if(listOpen&&!editing)why&=~(1|2|16|256);   // ☷ covers the page: a car line no longer redraws page and list (12 a second), the list's own changes do
        frames++;whyAll|=why;if(frameLog&&now-frameAt>=10000){android.util.Log.i("sdframes","frames "+frames+" why "+whyAll+" draw avg "+(frames>0?drawNs/frames/1000/1000f:0)+" max "+drawMax/1000/1000f+" ms");frames=0;whyAll=0;frameAt=now;drawNs=0;drawMax=0;}
        return why!=0;
    }
    private boolean musicMoving(){PitRenderer r=renderers.get(ClusterPicker.MUSIC);return r!=null&&r.musicMoving();}
    /** --ez frame_log true (debug): frames drawn and why, each 10 s (logcat sdframes), for the before/after numbers. */
    boolean frameLog;private int frames,whyAll;private long frameAt,drawNs,drawMax;   // draw: paint()'s time on the UI thread (recording included), the frames' mean and max
    /** A car line came (MainActivity.handle, the reader thread): a sleeping board draws at the next vsync. */
    void wake(){if(asleep&&!listOpen){asleep=false;post(wakeNow);}}   // ☷ open: its own changes and the second's frame draw
    private final Runnable wakeNow=new Runnable(){public void run(){removeCallbacks(draw);invalidate();}};
    /** --ez draw_always true (debug): the old always-30 fps chain, for the before/after numbers. */
    boolean alwaysDraw;
    /** The test path's look at another phone shape (MainActivity "shot"): every page of the set that shape shows, drawn
     *  off screen by the same code, as PNGs. */
    void shot(int w,int h,float density,java.io.File dir){
        float d0=dp;if(density>0)dp=density;
        shooting=true;boolean was=a.portrait,ed=editing;int at=a.pageAt[h>w?1:0];a.portrait=h>w;editing=false;dir.mkdirs();
        try{for(int i=0;i<a.list().size();i++){a.pageAt[h>w?1:0]=i;
            android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.drawColor(0xff000000);paint(c,w,h);
            java.io.FileOutputStream o=null;try{o=new java.io.FileOutputStream(new java.io.File(dir,(h>w?"port":"land")+"_"+i+"_"+w+"x"+h+".png"));b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,o);}
            catch(java.io.IOException e){android.util.Log.w(MainActivity.TAG,"shot",e);}finally{if(o!=null)try{o.close();}catch(java.io.IOException e){}}
            b.recycle();}}
        finally{shooting=false;a.pageAt[h>w?1:0]=at;a.portrait=was;editing=ed;dp=d0;pageChanged();}
    }
    private void paint(Canvas c,int w,int h){
        long now=SystemClock.uptimeMillis();
        if(now-rateAt>=1000){rate=a.lines-lastLines;lastLines=a.lines;rateAt=now;gaps[2]=gaps[1];gaps[1]=gaps[0];gaps[0]=Math.max(a.maxGap,a.lastAt>0?now-a.lastAt:0);a.maxGap=0;a.night(a.night());if(car!=null)car.night=night;}
        insets();barPx=com.veloster.vehicle.PhoneBar.px(w,h,dp,safe[1]);Pages.Page pg=a.current();float b=bar();
        boolean gone=away(pg);   // owner 12-09: every page of the car's values, away: grey + 연결 끊김 (was the taxi meter only)
        if(gone)c.saveLayer(null,greyPaint);
        c.save();
        try{
            if(pg.type==Pages.FREE)free(c,pg,w,h);
            else{c.translate(0,b);   // the status line keeps its own band over 계기판 and the phone pages
                if(pg.type==Pages.DASH)dash(c,pg,w,Math.round(h-b),now);else if(pg.type==Pages.PHONE)phone(c,pg,w,Math.round(h-b),now);}
        }catch(RuntimeException e){p.setColor(D());p.setTextSize(14*dp);p.setTextAlign(Paint.Align.LEFT);c.drawText(com.veloster.vehicle.PhoneText.tr("그리기 오류")+": "+e,8*dp,h/2f,p);android.util.Log.w(MainActivity.TAG,"draw",e);}
        finally{c.restore();if(gone)c.restore();}
        if(gone)awayLabel(c,w,b);   // under the status band on every page
        if(night&&pg.type==Pages.FREE&&a.prefs.getBoolean("dim",false))c.drawColor(0x40000000);
        if(a.shiftNow()&&!editing&&(now/90)%2==0){c.drawColor(0x88000000|D()&0xffffff);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(18*dp);p.setColor(D());c.drawRect(0,0,w,h,p);p.setStyle(Paint.Style.FILL);}
        if(listOpen&&!editing&&!shooting){c.save();c.translate(0,b);List<Pages.Page> l=a.list();String[] n=new String[l.size()],k=new String[l.size()];boolean[] off=new boolean[n.length];
            for(int i=0;i<n.length;i++){n[i]=pageName(l.get(i));k[i]=kind(l.get(i));off[i]=l.get(i).off;}
            others=Pages.others(l);String[] on=new String[others.size()],ok=new String[on.length];int pk=-1;
            for(int i=0;i<on.length;i++){Pages.Page o=others.get(i);on[i]=pageName(o);ok[i]=o.type==Pages.DASH?ClusterPicker.DESC[o.screen]:kind(o);if(o.type==Pages.DASH)o.rows=Pages.rowsFor(o.screen,a.portrait);   // placed as it would show (peek), its preview too
                if(a.peek!=null&&a.peek.type==o.type&&a.peek.screen==o.screen)pk=i;}
            thumbWant=null;if(thumbCache.look(com.veloster.vehicle.Theme.current(),com.veloster.vehicle.CarPaint.index(),com.veloster.i18n.UiText.language()))thumbDisk();
            PageGrid.draw(c,w,h-b,dp,n,k,a.peek!=null?-1:a.page(),on,ok,pk,listScroll,listEdit,off,listEdit&&listDragging?listDrag:-1,dragX,dragY,thumbs);c.restore();
            if(listScroll>PageGrid.maxScroll){listScroll=PageGrid.maxScroll;invalidate();}   // turned, or a page added: no further than the end
            if(thumbWant!=null&&!touching&&listFling.isFinished()){if(listAt==0)listAt=now;long t1=System.nanoTime();makeThumb(thumbWant,w,h,now);   // one preview a frame (as the dashboard's screen list), none while scrolled: the next frame shows it and asks for the next
                if(frameLog)android.util.Log.i("sdthumb","thumb "+thumbWant.type+"/"+thumbWant.screen+" "+(System.nanoTime()-t1)/100000/10f+" ms, kept "+thumbCache.size()+" "+thumbCache.bytes()/1024+" KB");}
            else if(thumbWant==null&&listAt>0){if(frameLog)android.util.Log.i("sdthumb","all shown "+(now-listAt)+" ms");listAt=0;}}   // --ez frame_log true: each preview's time, and the list's from the first made to the last
        chrome(c,w,h,now);
        if(!listOpen&&!editing&&!shooting)replayBar.draw(c,w,h,dp,now);
    }

    // ---- ☷'s previews (owner 2026-12-10): each page drawn once, small, by the same code as on screen (the car's last values,
    // or a made-up drive's when it is away: DemoDrive), kept until the theme, the car's paint, the language, the page (its
    // key: screen, placement, cards, tiles) or the shape changes. Only the tiles on screen ask; one made a frame. ----
    /** The previews kept, by page key and shape; 3 MB at most (RGB 565, at 2 px a dp at most: ~45-70 KB each, a list's
     *  worth), the rest come back from the disk. */
    private final ThumbCache<android.graphics.Bitmap> thumbCache=new ThumbCache<android.graphics.Bitmap>(3<<20,new ThumbCache.Size<android.graphics.Bitmap>(){public int of(android.graphics.Bitmap b){return b.getByteCount();}});
    /** The first tile on screen this frame without its preview: made after the list is drawn. */
    private Pages.Page thumbWant;private String thumbWantKey;private long listAt;
    /** A finger on the board: ☷ makes no preview while it scrolls or drags. */
    private boolean touching;
    private final PageGrid.Thumbs thumbs=new PageGrid.Thumbs(){public android.graphics.Bitmap get(int i){
        List<Pages.Page> l=a.list();int n=l.size();Pages.Page pg=i<n?l.get(i):i>n&&i-n-1<others.size()?others.get(i-n-1):null;
        if(pg==null)return null;
        String k=ThumbCache.key(pg,getWidth(),getHeight());android.graphics.Bitmap b=thumbCache.get(k);
        if(b==null&&thumbDir!=null&&!notOnDisk.contains(k)){b=readThumb(k);if(b!=null)thumbCache.put(k,b);else notOnDisk.add(k);}
        if(b==null&&thumbWant==null&&!k.equals(neonWait)){thumbWant=pg;thumbWantKey=k;}
        return b;}};
    /** The preview's size, px: the tile's well (PageGrid) at 2 px a dp at most. */
    private int[] thumbPx(int w,int h){
        float b=bar(),asp=w/Math.max(1f,h-b),k=Math.min(dp,2f),th,tw;
        if(asp<1){th=PageGrid.THUMB_TALL;tw=th*asp;}else{int cols=PageGrid.cols(w/dp);float cw=(w/dp-2*PageGrid.PAD-(cols-1)*PageGrid.GAP)/cols;th=Math.min(PageGrid.THUMB_WIDE,(cw-12)/asp);tw=th*asp;}
        return new int[]{Math.max(1,Math.round(tw*k)),Math.max(1,Math.round(th*k))};
    }
    /** ☷ without the car: the made-up drive's first 34 s (a launch through the gears), its last line the values shown. */
    private static List<Map<String,Double>> demo;private Telemetry fake;private long fakeAt;private Map<String,Double> fakeVals;
    private static List<Map<String,Double>> demo(){
        if(demo==null){List<Map<String,Double>> l=new java.util.ArrayList<Map<String,Double>>();Frame f=new Frame();f.feed(DemoDrive.labels());DemoDrive d=new DemoDrive();
            for(int i=0;i<=68;i++)if(f.feed(d.line(i*0.5))&&f.values!=null)l.add(new HashMap<String,Double>(f.values));
            demo=l;}
        return demo;
    }
    /** The model a page draws: the made-up one while a preview without the car is made, else the car's. */
    private Telemetry model(){return fake!=null&&fakeVals!=null?fake:a.remote.model;}
    /** The car's state while fresh; none while a preview without the car is made. */
    private CarEngine.CarState state(long now){return fakeVals!=null?null:CarEngine.fresh(now)?CarEngine.state:null;}
    /** Page pg drawn small at the shape on screen (w x h, the status band left out) into the cache. Drawn as the page draws
     *  (shooting: no grey, no 3D view), then what it used of the page's caches is let go as a page change would. */
    private void makeThumb(Pages.Page pg,int w,int h,long now){
        int[] s=thumbPx(w,h);float b=bar();
        android.graphics.Bitmap bm=android.graphics.Bitmap.createBitmap(s[0],s[1],android.graphics.Bitmap.Config.RGB_565);Canvas c=new Canvas(bm);c.drawColor(T(BG));
        boolean sh=shooting;java.util.List<float[]> cn=cutNow;float ct=cutTop;
        android.graphics.Picture pp=pic;int rk=recKey,rl=recLines;long ra=recAt;boolean rd=recDirty;pic=thumbPic;recDirty=true;   // the page under the list keeps its recording
        thumbK=Math.max(s[0]/(float)w,s[1]/(h-b));   // drawn at the preview's own px (the car's 2400 px recording and its bitmaps were 6-14 MB a preview)
        if(!a.fresh()){List<Map<String,Double>> d=demo();
            if(fake==null||now-fakeAt>40000){if(fake==null)fake=new Telemetry();com.veloster.vehicle.RemoteState.fill(fake,d,500,now);fakeAt=now;}   // fresh again before its values go stale (60 s)
            fakeVals=d.isEmpty()?null:d.get(d.size()-1);}
        shooting=true;
        try{c.scale(s[0]/(float)w,s[1]/(h-b));c.translate(0,-b);c.clipRect(0,b,w,h);
            if(pg.type==Pages.FREE)free(c,pg,w,h);
            else{c.translate(0,b);if(pg.type==Pages.DASH)dash(c,pg,w,Math.round(h-b),now);else if(pg.type==Pages.PHONE)phone(c,pg,w,Math.round(h-b),now);}
            thumbCache.put(thumbWantKey,bm);writeThumb(thumbWantKey,bm);}
        catch(NotYet e){neonWait=thumbWantKey;bm.recycle();}   // 네온 드라이브 drawn on its own thread: the next tiles go on
        catch(RuntimeException e){android.util.Log.w(MainActivity.TAG,"preview",e);thumbCache.put(thumbWantKey,bm);}   // kept as far as it drew: not tried again every frame
        finally{shooting=sh;fakeVals=null;cutNow=cn;cutTop=ct;pic=pp;recKey=rk;recLines=rl;recAt=ra;recDirty=rd;thumbK=1;spareKey=0;
            Pages.Page cur=a.current();for(Map.Entry<Integer,PitRenderer> e:renderers.entrySet())if(cur.type!=Pages.DASH||e.getKey()!=cur.screen)e.getValue().trim();
            for(PitRenderer r:spareR)r.trim();}
    }

    /** ☷'s 네온 드라이브 preview: its own PhoneNeon bakes the scenery (~3 s on an Android 7 emulator, all on the UI
     *  thread before), so it draws on a thread of its own (no state shared with the board's: its own renderer and model) and
     *  the preview waits for it (NotYet) while the other tiles go on. Used once: the preview then keeps it. */
    private static final class NotYet extends RuntimeException{}
    private android.graphics.Bitmap neonPic;private int neonPicKey,thumbGen;private boolean neonBusy;private String neonWait;
    private android.graphics.Bitmap neonThumb(final int bw,final int bh,final long now,final String title,final String artist,final float progress,final android.graphics.Bitmap art){
        final int key=(thumbGen*31+bw)*31+bh;android.graphics.Bitmap b=neonPic;
        if(b!=null&&neonPicKey==key){neonPic=null;return b;}
        if(!neonBusy){neonBusy=true;final Telemetry t=model();
            new Thread("neon preview"){public void run(){
                final android.graphics.Bitmap o=android.graphics.Bitmap.createBitmap(bw,bh,android.graphics.Bitmap.Config.ARGB_8888);
                try{new com.veloster.neondrive.PhoneNeon().draw(new Canvas(o),bw,bh,t,now,title,artist,progress,art);}
                catch(RuntimeException e){android.util.Log.w(MainActivity.TAG,"neon preview",e);}   // kept as far as it drew
                post(new Runnable(){public void run(){neonPic=o;neonPicKey=key;neonBusy=false;neonWait=null;invalidate();}});}}.start();}
        throw new NotYet();
    }
    // ---- ☷'s previews on the disk (app cache folder, a folder a look: theme, paint, language, app version), so a later
    // start shows them at once. Raw RGB 565 (w, h, pixels): no PNG coding on the UI thread.
    // ponytail: a settings change other than the look (units, 12 h clock) keeps the old previews until the next look or version.
    private java.io.File thumbDir;private final java.util.HashSet<String> notOnDisk=new java.util.HashSet<String>();
    /** The look changed (ThumbCache.look): its folder, the others' deleted. */
    private void thumbDisk(){
        thumbGen++;notOnDisk.clear();
        String id=Integer.toHexString((com.veloster.vehicle.Theme.current().id+"|"+com.veloster.vehicle.CarPaint.index()+"|"+com.veloster.i18n.UiText.language()+"|"+a.myName()+"|"+a.myCode()).hashCode());
        java.io.File root=new java.io.File(getContext().getCacheDir(),"thumbs");thumbDir=new java.io.File(root,id);
        java.io.File[] old=root.listFiles();if(old!=null)for(java.io.File d:old)if(!d.getName().equals(id)){java.io.File[] f=d.listFiles();if(f!=null)for(java.io.File x:f)x.delete();d.delete();}
        if(!thumbDir.isDirectory()&&!thumbDir.mkdirs())thumbDir=null;
    }
    private java.io.File thumbFile(String k){return new java.io.File(thumbDir,Integer.toHexString(k.hashCode())+".565");}   // ponytail: a hash name; a clash shows another page's preview until the next look
    private android.graphics.Bitmap readThumb(String k){
        java.io.File f=thumbFile(k);if(!f.isFile())return null;java.io.DataInputStream in=null;
        try{in=new java.io.DataInputStream(new java.io.BufferedInputStream(new java.io.FileInputStream(f)));int w=in.readInt(),h=in.readInt();
            if(w<1||h<1||w>2048||h>2048)throw new java.io.IOException("size");
            android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.RGB_565);byte[] px=new byte[b.getByteCount()];in.readFully(px);
            b.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(px));return b;}
        catch(Exception e){f.delete();return null;}
        finally{if(in!=null)try{in.close();}catch(java.io.IOException e){/* read */}}
    }
    private void writeThumb(String k,android.graphics.Bitmap b){
        if(thumbDir==null)return;notOnDisk.remove(k);java.io.File f=thumbFile(k),t=new java.io.File(f.getPath()+".tmp");java.io.DataOutputStream o=null;
        try{java.nio.ByteBuffer px=java.nio.ByteBuffer.allocate(b.getByteCount());b.copyPixelsToBuffer(px);
            o=new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(t)));o.writeInt(b.getWidth());o.writeInt(b.getHeight());o.write(px.array());o.close();o=null;
            if(!t.renameTo(f))t.delete();}
        catch(Exception e){t.delete();}
        finally{if(o!=null)try{o.close();}catch(java.io.IOException e){/* written */}}
    }

    // ---- 계기판: the car's screen drawn by its own code (PitRenderer) once into a bitmap, its pieces placed to fill the phone ----
    private android.graphics.Bitmap cutBmp;private android.graphics.Picture pic=new android.graphics.Picture();private final android.graphics.Picture thumbPic=new android.graphics.Picture();
    /** A preview being made: its px per screen px (makeThumb), else 1. The car's screen is recorded at that size. */
    private float thumbK=1;
    private final android.graphics.Rect clipTmp=new android.graphics.Rect();private boolean recDirty=true;private int recKey,recLines;private long recAt;private final Paint cutPaint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final android.graphics.Rect src=new android.graphics.Rect();private final android.graphics.RectF dst=new android.graphics.RectF();
    /** Any phone shape, edge to edge: Pages.cut places the page's pieces (or the whole screen) and fills between them. */
    private void dash(Canvas c,Pages.Page pg,int w,int h,long now){
        if(Pages.cards(pg)){cards(c,pg,w,h,now);return;}
        if(pg.screen==ClusterPicker.CAR3D){cutNow=null;   // 내 차: its own view over this (syncCar); here what shows without it
            p.setColor(com.veloster.vehicle.Theme.current().map(0xff070b0e));c.drawRect(0,0,w,h,p);
            if((!carOk||hud)&&!shooting){p.setColor(T(MUTED));p.setTextSize(16*dp);p.setTextAlign(Paint.Align.CENTER);c.drawText(com.veloster.vehicle.PhoneText.tr("3D 화면 표시 불가"),w/2f,h/2f,p);}
            return;}
        int sub=pg.screen==ClusterPicker.POWER?renderer(pg.screen).powerView():pg.screen==ClusterPicker.RETRO8?com.veloster.vehicle.PitRenderer.retroStyle():0;boolean own=Pages.designed(pg,w,h,sub);   // 세로 전용 배치: centred, the layout's own pieces only (no spare tiles)
        java.util.List<float[]> ps=own?Pages.cutOwn(Pages.fit(pg,w,h,sub),w,h):Pages.cut(Pages.fit(pg,w,h,sub),w,h,Pages.SPARE_MIN_DP*dp,Pages.tileSize(Pages.tileLayout(pg.screen)));cutNow=ps;cutTop=bar();float k=0;
        if(!pixelOld&&com.veloster.vehicle.PitRenderer.pixelScreen(pg.screen)&&android.os.Build.VERSION.SDK_INT>=23){pixelDash(c,pg,ps,now);if(!own)spareTiles(c,ps,pg,w,now);return;}
        for(float[] o:ps)if(o[8]>0&&o[0]>=0)k=Math.max(k,o[6]/o[2]);   // card pieces are drawn at their own size
        neonK=k;   // 네온 드라이브's car is baked at the largest piece's px, not the picture's (capped at 1600 wide)
        boolean nd=pg.screen==ClusterPicker.NEON_DRIVE;   // its scenery is baked at the picture's size: 1600 wide at most (10 MB a time of day)
        int bw=Math.max(1,Math.min(nd?1600:2400,Math.round(800*k*thumbK))),bh=Math.round(bw*0.6f);k=bw/800f;
        if(android.os.Build.VERSION.SDK_INT>=23){
            // Recorded, not rasterised: a 1858 x 1115 software bitmap redrawn each frame was 65 ms a frame and +55 MB on a Mi A1
            // (soak 2026-12-07, 전체 조망 세로). Each piece replays the recording clipped and scaled, on the GPU.
            // Recorded again only on a new line, or every 100 ms for what moves on its own (blinks, the clock): the car's screen
            // costs 28-37 ms a frame on a Mi A1 (its shared renderer); the frames between replay the last recording.
            int key=pg.screen*31+bw*7+bh;
            if(nd||pg.screen==ClusterPicker.MUSIC&&musicMoving()||recDirty||key!=recKey||a.lines!=recLines||now-recAt>=100||now<recAt){   // 네온 드라이브: the road moves every frame
                Canvas pc=pic.beginRecording(bw,bh);
                com.veloster.vehicle.PitRenderer.tachoBare(own&&pg.screen==ClusterPicker.TACHO);   // RPM 세로: the dial without its four arc cells (they are cards below)
                try{screen(pc,pg.screen,bw,bh,now);}
                finally{com.veloster.vehicle.PitRenderer.tachoBare(false);pic.endRecording();}   // a throw mid-draw left the Picture recording: Android 9+ then refused every later beginRecording, every 계기판 page stuck on 그리기 오류
                recDirty=false;recKey=key;recLines=a.lines;recAt=now;}
            if(cutBmp!=null){cutBmp.recycle();cutBmp=null;}
            float[][] rd=own?Pages.rounds(pg.screen,sub):null;
            for(int i=0;i<ps.size();i++){float[] o=ps.get(i);if(o[8]>0&&o[0]<0){card(c,o,now);continue;}c.save();dst.set(o[4],o[5],o[4]+o[6],o[5]+o[7]);c.clipRect(dst);round(c,rd,o);
                if(o[8]==0&&rd==null)for(int j=i+1;j<ps.size();j++){float[] q=ps.get(j);   // a fill under later pieces: only where they leave it (the GPU filled the screen ~3x over); round dials: under all, their corners show it
                    if(android.os.Build.VERSION.SDK_INT>=26)c.clipOutRect(q[4],q[5],q[4]+q[6],q[5]+q[7]);else c.clipRect(q[4],q[5],q[4]+q[6],q[5]+q[7],android.graphics.Region.Op.DIFFERENCE);}
                if(c.getClipBounds(clipTmp)){c.translate(o[4],o[5]);
                c.scale(o[6]/(o[2]*k),o[7]/(o[3]*k));c.translate(-o[0]*k,-o[1]*k);c.drawPicture(pic);}c.restore();}
        }else{
        if(cutBmp==null||cutBmp.getWidth()!=bw||cutBmp.getHeight()!=bh){if(cutBmp!=null)cutBmp.recycle();cutBmp=android.graphics.Bitmap.createBitmap(bw,bh,android.graphics.Bitmap.Config.ARGB_8888);}
        com.veloster.vehicle.PitRenderer.tachoBare(own&&pg.screen==ClusterPicker.TACHO);
        try{screen(new Canvas(cutBmp),pg.screen,bw,bh,now);}finally{com.veloster.vehicle.PitRenderer.tachoBare(false);}
        float[][] rd=own?Pages.rounds(pg.screen,sub):null;
        for(float[] o:ps){if(o[8]>0&&o[0]<0){card(c,o,now);continue;}int x0=Math.min(bw-1,Math.round(o[0]*k)),y0=Math.min(bh-1,Math.round(o[1]*k));
            src.set(x0,y0,Math.max(x0+1,Math.round((o[0]+o[2])*k)),Math.max(y0+1,Math.round((o[1]+o[3])*k)));dst.set(o[4],o[5],o[4]+o[6],o[5]+o[7]);
            c.save();round(c,rd,o);c.drawBitmap(cutBmp,src,dst,o[8]>0?cutPaint:null);c.restore();}
        }
        if(!own)spareTiles(c,ps,pg,w,now);
    }
    /** Round dials (Pages.rounds): a piece holding a dial's centre is clipped to that dial, another clips the dials out. */
    private final Path roundPath=new Path();
    private void round(Canvas c,float[][] rd,float[] o){
        if(rd==null||o[8]<=0)return;float s=o[6]/o[2];boolean in=false;roundPath.reset();
        for(float[] r:rd)if(r[0]>=o[0]&&r[0]<=o[0]+o[2]&&r[1]>=o[1]&&r[1]<=o[1]+o[3]){roundPath.addCircle(o[4]+(r[0]-o[0])*s,o[5]+(r[1]-o[1])*s,r[2]*s,Path.Direction.CW);in=true;}
        if(in){c.clipPath(roundPath);return;}
        for(float[] r:rd)roundPath.addCircle(o[4]+(r[0]-o[0])*s,o[5]+(r[1]-o[1])*s,r[2]*s,Path.Direction.CW);
        if(android.os.Build.VERSION.SDK_INT>=26)c.clipOutPath(roundPath);else c.clipPath(roundPath,android.graphics.Region.Op.DIFFERENCE);
    }
    /** A card piece (Pages.cards): SpareCell's whole card with the value, its gap round it. */
    private void card(Canvas c,float[] o,long now){
        CarEngine.CarState st=state(now);Telemetry.Sample[] q=st!=null?st.samples:model().snapshot(now);
        int s=Pages.cardSig(o),s2=Pages.cardSig2(o);float k=o[6]/Pages.CARD_PW,g=(Pages.CARD_PW-Pages.CARD_W)/2;
        c.save();c.translate(o[4]+g*k,o[5]+g*k);c.scale(k,k);spareCell.draw(c,s,Tiles.value(s,q,null));
        if(s2>=0){c.translate(0,Pages.CARD_PH);spareCell.draw(c,s2,Tiles.value(s2,q,null));}c.restore();   // a stack (Pages.stack): the second card under it
    }
    // ---- 8비트 · 아케이드 (owner 2026-12-10: sharper on the phone): the pixel scene at a whole number n of screen px per scene
    // px (4 car px), square, so no dot is a px wider than its neighbour (scaled 1.35 x, dots were 5 and 6 px; landscape
    // stretched them 8 % wide). It fills the page's area (the piece and its row band) edge to edge: the scene widens by the
    // scene px left over (PixelCluster.extL ...) instead of a stretched edge column. Recorded in screen px like dash(): again on
    // a new line or every 100 ms, replayed unscaled. The car draws them at its own 4 px as before.
    private final android.graphics.Rect area=new android.graphics.Rect();
    /** --ez pixel_old true (debug): 8비트 · 아케이드 the old way (scaled like the other screens), for the before/after numbers. */
    boolean pixelOld;
    private void pixelDash(Canvas c,Pages.Page pg,java.util.List<float[]> ps,long now){
        float[] pc=null,band=null;for(float[] o:ps){if(o[8]>0)pc=o;else if(o[0]==0&&o[2]==1)band=o;}   // the one piece (WHOLE) and its row band
        if(pc==null)return;
        float t=pc[5],b=pc[5]+pc[7];if(band!=null){t=Math.min(t,band[5]);b=Math.max(b,band[5]+band[7]);}
        area.set(Math.round(pc[4]),Math.round(t),Math.round(pc[4]+pc[6]),Math.round(b));
        int n=Math.max(1,(int)Math.min(area.width()/200f,area.height()/107f)),ox=area.left+(area.width()-200*n)/2,oy=area.top;
        int key=((pg.screen*31+n)*31+area.width())*31+area.height()+area.left*7+area.top*13;
        if(recDirty||key!=recKey||a.lines!=recLines||now-recAt>=100||now<recAt){
            Canvas pc2=pic.beginRecording(area.right,area.bottom);
            try{pc2.clipRect(area);pc2.translate(ox,oy);pc2.scale(n/4f,n/4f);pc2.translate(0,-Pages.HEADER);
                com.veloster.vehicle.PitRenderer.pixelPhone(true,(ox-area.left+n-1)/n,(area.right-ox-200*n+n-1)/n,(area.bottom-oy-107*n+n-1)/n);
                screen(pc2,pg.screen,800,480,now);}
            finally{com.veloster.vehicle.PitRenderer.pixelPhone(false,0,0,0);pic.endRecording();}
            recDirty=false;recKey=key;recLines=a.lines;recAt=now;}
        if(cutBmp!=null){cutBmp.recycle();cutBmp=null;}
        c.drawPicture(pic);scanlines(c,area,oy,n);
    }
    /** Light CRT lines over the pixel scene: the bottom screen px of each line a little darker, one shader rect. A line is a
     *  scene row, or half of one when that is a whole 4 px or more (the cars and the HUD font are drawn in half rows: a line
     *  every scene row striped them); under 4 px, none (every third px would read as noise, not as lines). */
    private final Paint scan=new Paint();private final android.graphics.Matrix scanM=new android.graphics.Matrix();private int scanN;
    private void scanlines(Canvas c,android.graphics.Rect r,int oy,int n){
        if(n%2==0&&n>=8)n/=2;if(n<4)return;
        if(scanN!=n){android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(1,n,android.graphics.Bitmap.Config.ARGB_8888);for(int i=n-Math.max(1,n/5);i<n;i++)b.setPixel(0,i,0x2c000000);
            scan.setShader(new android.graphics.BitmapShader(b,android.graphics.Shader.TileMode.REPEAT,android.graphics.Shader.TileMode.REPEAT));scanN=n;}
        scanM.setTranslate(0,oy);scan.getShader().setLocalMatrix(scanM);c.drawRect(r,scan);
    }
    // ---- 내 차: the dashboard's 3D view (car3d.CarView, an OpenGL surface) over the page's area, under the status line ----
    private com.veloster.car3d.PhoneCar car;private boolean carOn,carFront=true;private int carTop=-1;
    private final boolean carOk=com.veloster.car3d.PhoneCar.supported(getContext());
    /** Its page shows and nothing of the board's goes over it (the page list, the off-screen shots). */
    private boolean carWanted(){Pages.Page pg=a.current();return carOk&&!hud&&carFront&&!shooting&&!listOpen&&pg.type==Pages.DASH&&pg.screen==ClusterPicker.CAR3D;}
    /** The activity came to the front or left it: the GL surface runs only in front. */
    void carShown(boolean front){carFront=front;syncCar.run();}
    /** 안티 엘리어싱 or 3D 품질 changed: the view goes (its EGL config is fixed) and comes again with the new one when its page shows. */
    void carReset(){com.veloster.car3d.PhoneCar.forgetSamples();if(car!=null&&getParent() instanceof android.widget.FrameLayout){car.stop();((android.widget.FrameLayout)getParent()).removeView(car.view());car=null;}syncCar.run();}
    private final Runnable syncCar=new Runnable(){public void run(){
        Pages.Page pg=a.current();boolean page=pg.type==Pages.DASH&&pg.screen==ClusterPicker.CAR3D,want=carWanted();
        if(!(getParent() instanceof android.widget.FrameLayout))return;android.widget.FrameLayout root=(android.widget.FrameLayout)getParent();
        if(want){
            if(car==null){car=new com.veloster.car3d.PhoneCar(getContext(),a.remote.model,a.aa(),a.carHigh(),a.carSlow());car.night=night;root.addView(car.view(),new android.widget.FrameLayout.LayoutParams(-1,-1));}
            android.widget.FrameLayout.LayoutParams lp=(android.widget.FrameLayout.LayoutParams)car.view().getLayoutParams();
            carTop=Math.round(bar());if(lp.topMargin!=carTop){lp.topMargin=carTop;car.view().setLayoutParams(lp);}
            car.view().setVisibility(VISIBLE);car.start();
        }else if(car!=null){car.stop();
            if(page)car.view().setVisibility(GONE);else{root.removeView(car.view());car=null;}}   // still its page (the list is open): kept, its mesh stays loaded
        carOn=want;
    }};
    /** The car screen s, bw x bh (5 : 3): PitRenderer's page with the car's track (ArtFill: the 음악 screen, the music panels),
     *  or 네온 드라이브's own renderer (PhoneNeon). */
    private com.veloster.neondrive.PhoneNeon neon;
    private float neonK;
    /** 에코's car (the coin view): the dashboard's two images, assets/eco (build.py). Read again after a trim let them go. */
    private boolean ecoNone;
    private void ecoLoad(){
        try{android.graphics.Bitmap car=asset("eco/eco_car_rear.png"),paint=asset("eco/eco_car_paint.png");if(car!=null&&paint!=null)PitRenderer.ecoCar(car,paint);else ecoNone=true;}
        catch(java.io.IOException|OutOfMemoryError e){ecoNone=true;android.util.Log.w(MainActivity.TAG,"eco car",e);}   // none: the coin view without the car, as before
    }
    private android.graphics.Bitmap asset(String name)throws java.io.IOException{
        android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();o.inScaled=false;o.inPreferredConfig=android.graphics.Bitmap.Config.ARGB_8888;
        java.io.InputStream in=getContext().getAssets().open(name);try{return android.graphics.BitmapFactory.decodeStream(in,null,o);}finally{in.close();}
    }
    private void screen(Canvas c,int s,int bw,int bh,long now){
        ArtFill m=a.art;com.veloster.vehicle.MediaState.Snapshot t=m!=null&&a.fresh()?m.track(now):null;
        if(s==ClusterPicker.NEON_DRIVE){boolean on=t!=null&&t.title.length()>0;
            if(thumbK<1){c.drawBitmap(neonThumb(bw,bh,now,on?t.title:"",on?t.artist:"",on&&t.hasProgress()?t.progress():-1f,on?m.art:null),0,0,null);return;}
            if(neon==null)neon=new com.veloster.neondrive.PhoneNeon();
            neon.carPx(neonK);
            neon.draw(c,bw,bh,model(),now,on?t.title:"",on?t.artist:"",on&&t.hasProgress()?t.progress():-1f,on?m.art:null);return;}
        if(s==ClusterPicker.ECO&&!PitRenderer.ecoCar()&&!ecoNone)ecoLoad();
        PitRenderer r=renderer(s);r.setArtwork(t!=null&&t.title.length()>0?m.art:null);
        r.draw(c,bw,bh,s==ClusterPicker.F1,model(),now,a.cfg.shiftTarget,false,t);
    }
    // ---- 게이지 · 그래프: the dashboard's cards on the phone's own grid (Pages.gaugeGrid / graphRows, PhoneCards) ----
    private final com.veloster.vehicle.PhoneCards cardsView=new com.veloster.vehicle.PhoneCards();
    private final int[] cardSig=new int[Pages.MAX_GAUGES],cardLook=new int[Pages.MAX_GAUGES];
    private void cards(Canvas c,Pages.Page pg,int w,int h,long now){
        cutNow=null;
        if(pg.screen==ClusterPicker.GRAPHS){int n=Pages.graphRows(h,Math.min(w,h+bar()));
            for(int i=0;i<n;i++)cardSig[i]=Pages.cardValue(pg,i);
            cardsView.graphs(c,w,h,n,cardSig,pg.window,model(),now);return;}
        int[] g=Pages.gaugeGrid(w,h,dp,pg.dense);
        for(int i=0;i<g[0]*g[1];i++){cardSig[i]=Pages.cardValue(pg,i);cardLook[i]=Pages.cardLook(pg,i,g[0]);}
        cardsView.gauges(c,w,h,g[0],g[1],cardSig,cardLook,model(),now);
    }
    /** The 게이지 / 그래프 card under a touch (the page shown, not editing), or -1. */
    private int cardAt(float x,float y){Pages.Page pg=a.current();return Pages.cards(pg)&&!listOpen?cardsView.hit(x,y-bar()):-1;}
    /** The band a placement leaves at a row's right (Pages.spare) holds more values (Pages.SPARE), each the layout's own tile:
     *  its renderer draws the tile with another value (Tiles.picked swapped while it records, a renderer per batch so their
     *  caches keep), and the tile is replayed there at one scale; pages without tiles get 전체 조망's card (SpareCell). */
    private final java.util.ArrayList<PitRenderer> spareR=new java.util.ArrayList<PitRenderer>();
    private final java.util.ArrayList<android.graphics.Picture> sparePic=new java.util.ArrayList<android.graphics.Picture>();
    private final java.util.ArrayList<android.graphics.Bitmap> spareBmp=new java.util.ArrayList<android.graphics.Bitmap>();
    private final com.veloster.vehicle.SpareCell spareCell=new com.veloster.vehicle.SpareCell();
    private int spareKey;private long spareAt;private int spareLines;
    private void spareTiles(Canvas c,java.util.List<float[]> ps,Pages.Page pg,int w,long now){
        java.util.List<float[]> cells=new java.util.ArrayList<float[]>();int lay=Pages.tileLayout(pg.screen);float[] ts=Pages.tileSize(lay);
        for(float[] b:Pages.spare(ps,w,Pages.SPARE_MIN_DP*dp))cells.addAll(Pages.spareGrid(b,ts[0],ts[1],Pages.TILE_MIN_DP*dp));
        if(cells.isEmpty())return;
        CarEngine.CarState st=state(now);
        Telemetry.Sample[] q=st!=null?st.samples:model().snapshot(now);VehicleProfile prof=st!=null?st.profile:model().profile();
        int[] sig=new int[cells.size()];int n=0;
        for(int s:Pages.SPARE){if(n==sig.length)break;boolean own=Pages.shown(pg.screen,s);   // what the layout already shows stays out
            if(lay>=0){if(!Tiles.available(s,prof))continue;for(int i=0;i<Tiles.RECTS[lay].length;i++)own|=Tiles.signal(lay,i,prof)==s;}
            if(!own)sig[n++]=s;}
        boolean taxi=pg.screen==ClusterPicker.TAXI;
        p.setColor(taxi?0xff14110e:com.veloster.vehicle.Theme.current().map(0xff040506));for(float[] b:Pages.spare(ps,w,Pages.SPARE_MIN_DP*dp))c.drawRect(b[0],b[1],b[0]+b[2],b[1]+b[3],p);   // the band under the tiles: the dashboard's background, not the stretched edge column
        if(lay<0){for(int i=0;i<n;i++){float[] o=cells.get(i);c.save();c.translate(o[0],o[1]);c.scale(o[2],o[2]);
                if(taxi)spareCell.taxi(c,sig[i],Tiles.value(sig[i],q,null));else spareCell.draw(c,sig[i],Tiles.value(sig[i],q,null));c.restore();}return;}
        float[][] rects=Tiles.RECTS[lay];int per=rects.length,batches=(n+per-1)/per;float k=0;for(int i=0;i<n;i++)k=Math.max(k,cells.get(i)[2]);
        int bw=Math.max(1,Math.min(2400,Math.round(800*k*thumbK))),bh=Math.round(bw*0.6f);k=bw/800f;
        int key=java.util.Arrays.hashCode(java.util.Arrays.copyOf(sig,n))*31+pg.screen*7+bw;boolean pic=android.os.Build.VERSION.SDK_INT>=23;
        if(key!=spareKey||a.lines!=spareLines||now-spareAt>=100||now<spareAt){
            int[] keep=Tiles.picked[lay].clone();
            try{for(int b=0;b<batches;b++){
                    for(int i=0;i<per;i++)Tiles.picked[lay][i]=b*per+i<n?sig[b*per+i]:keep[i];
                    while(spareR.size()<=b){spareR.add(new PitRenderer());sparePic.add(new android.graphics.Picture());spareBmp.add(null);}
                    PitRenderer r=spareR.get(b);boolean sym=pg.screen>ClusterPicker.F1;r.setSymmetric(sym);r.setPage(sym?ClusterPicker.page(pg.screen):0);r.clock12=a.cfg.clock12;
                    if(pic){Canvas pc=sparePic.get(b).beginRecording(bw,bh);
                        try{r.draw(pc,bw,bh,pg.screen==ClusterPicker.F1,model(),now,a.cfg.shiftTarget);}finally{sparePic.get(b).endRecording();}}
                    else{android.graphics.Bitmap bm=spareBmp.get(b);if(bm==null||bm.getWidth()!=bw||bm.getHeight()!=bh){if(bm!=null)bm.recycle();spareBmp.set(b,bm=android.graphics.Bitmap.createBitmap(bw,bh,android.graphics.Bitmap.Config.ARGB_8888));}
                        r.draw(new Canvas(bm),bw,bh,pg.screen==ClusterPicker.F1,model(),now,a.cfg.shiftTarget);}}}
            finally{System.arraycopy(keep,0,Tiles.picked[lay],0,per);}   // the page's own tiles keep the car's choices
            spareKey=key;spareLines=a.lines;spareAt=now;}
        for(int i=0;i<n;i++){float[] o=cells.get(i),t=rects[i%per];float s=o[2];
            dst.set(o[0],o[1],o[0]+(t[2]-t[0])*s,o[1]+(t[3]-t[1])*s);
            if(pic){c.save();c.clipRect(dst);c.translate(o[0],o[1]);c.scale(s/k,s/k);c.translate(-t[0]*k,-t[1]*k);c.drawPicture(sparePic.get(i/per));c.restore();}
            else{src.set(Math.round(t[0]*k),Math.round(t[1]*k),Math.round(t[2]*k),Math.round(t[3]*k));c.drawBitmap(spareBmp.get(i/per),src,dst,cutPaint);}}
    }
    /** The car's values with the car away (no line for 2 s, a replay included): 계기판, the phone's own 주행 · 성능 · 상태
     *  and the free pages. 리포트 (kept drives) draws as it is. */
    private boolean away(Pages.Page pg){
        if(a.fresh()||editing||shooting)return false;
        return pg.type==Pages.DASH||pg.type==Pages.FREE||pg.type==Pages.PHONE&&pg.screen!=com.veloster.vehicle.PhonePage.REPORT;
    }
    private void awayLabel(Canvas c,int w,float top){String t=com.veloster.vehicle.PhoneText.tr("연결 끊김");
        p.setTextSize(22*dp);p.setTextAlign(Paint.Align.CENTER);float tw=p.measureText(t)/2+18*dp,cy=top+34*dp;
        q.set(w/2f-tw,cy-24*dp,w/2f+tw,cy+16*dp);r.set(q);cell(c,r,T(LINE),1);p.setTextSize(22*dp);p.setTextAlign(Paint.Align.CENTER);p.setColor(T(WHITE));c.drawText(t,w/2f,cy+4*dp,p);}
    private final Paint greyPaint=grey();
    private static Paint grey(){Paint g=new Paint(Paint.FILTER_BITMAP_FLAG);android.graphics.ColorMatrix m=new android.graphics.ColorMatrix();m.setSaturation(0);
        android.graphics.ColorMatrix d=new android.graphics.ColorMatrix();d.setScale(.6f,.6f,.6f,1);m.postConcat(d);g.setColorFilter(new android.graphics.ColorMatrixColorFilter(m));return g;}
    /** The last 계기판 placement (pieces and the status band above them), to map a tap back onto the car's screen. */
    private java.util.List<float[]> cutNow;private float cutTop;
    /** A tap on the 택시 page: the meter's 운행 button or its receipt, sent to the head unit, which presses it (the phone
     *  never counts). Away: nothing is sent. */
    /** 음악: a tap goes to the screen as on the car (MusicCluster.tap): plain lyrics (no times) step a line back (upper half)
     *  or on (lower half), the gear opens the screen's own settings (가사 싱크 · 가사 글씨, owner 12-12), sent to the car as
     *  settings; its media keys go to the car, which presses them (Frame.media, issue #11). */
    private boolean musicTap(float x,float y){
        float[] s=musicAt(x,y);PitRenderer r=renderers.get(ClusterPicker.MUSIC);if(s==null||r==null)return false;
        int k=r.phoneMusicTap(s[0],s[1]);if(k==PitRenderer.MISS)return false;
        if(k==PitRenderer.TOOK)musicSend();else if(a.link==null)a.toast("연결 끊김 · 전송 안 됨");else a.send(Frame.media(k));
        invalidate();return true;
    }
    /** Where (x, y) on the 음악 page is on the car's 800 x 480 screen (through the pieces placed), or null. */
    private float[] musicAt(float x,float y){
        Pages.Page pg=a.current();java.util.List<float[]> ps=cutNow;
        if(pg.type!=Pages.DASH||pg.screen!=ClusterPicker.MUSIC||ps==null)return null;
        y-=cutTop;
        for(float[] o:ps)if(o[8]>0&&x>=o[4]&&x<=o[4]+o[6]&&y>=o[5]&&y<=o[5]+o[7])return new float[]{o[0]+(x-o[4])*o[2]/o[6],o[1]+(y-o[5])*o[3]/o[7]};
        return null;
    }
    /** A 음악 setting changed here: to the car through the settings path (it echoes it back in its config). */
    private void musicSend(){
        if(!PitRenderer.musicEdited())return;long at=System.currentTimeMillis();
        a.edits.setting(com.veloster.vehicle.LyricSync.KEY,com.veloster.vehicle.LyricSync.save(),at,"가사 싱크");
        a.edits.setting("lyric_size",PitRenderer.lyricSize(),at,"가사 글씨");
        a.saveEdits();if(a.link!=null)a.sendEdits();
    }
    /** 가사 싱크 held down: a step every 150 ms after 0.45 s, as on the car; the tap that ends it is not one more. */
    private int musicDir;private boolean musicHeld;
    private final Runnable musicHold=new Runnable(){public void run(){PitRenderer r=renderers.get(ClusterPicker.MUSIC);if(musicDir==0||r==null)return;
        musicHeld=true;r.musicStep(musicDir);musicSend();invalidate();postDelayed(this,150);}};
    /** 출력·토크: the car's tab strip and left / right halves step the tabs (PowerCluster.tap), here as on the car. */
    private boolean powerTap(float x,float y){
        Pages.Page pg=a.current();java.util.List<float[]> ps=cutNow;
        if(pg.type!=Pages.DASH||pg.screen!=ClusterPicker.POWER||ps==null)return false;
        y-=cutTop;if(y<0)return false;com.veloster.vehicle.PitRenderer r=renderer(pg.screen);
        for(float[] o:ps)if(o[8]>0&&o[0]>=0&&x>=o[4]&&x<=o[4]+o[6]&&y>=o[5]&&y<=o[5]+o[7])   // a value card (다이노 세로): as beside the pieces
            return r.clusterTap(o[0]+(x-o[4])*o[2]/o[6],o[1]+(y-o[5])*o[3]/o[7]);   // the view changes, so does the placement (Pages.fit sub)
        return r.clusterTap(x<getWidth()/2f?200:600,300);   // beside the pieces: the phone's halves, as the car's body halves
    }
    /** 에코: its left panel and number switch as on the car (EcoCluster.phoneTap), sent to it as settings (it echoes them back). */
    private boolean ecoTap(float x,float y){
        Pages.Page pg=a.current();java.util.List<float[]> ps=cutNow;
        if(pg.type!=Pages.DASH||pg.screen!=ClusterPicker.ECO||ps==null)return false;
        y-=cutTop;
        for(float[] o:ps)if(o[8]>0&&o[0]>=0&&x>=o[4]&&x<=o[4]+o[6]&&y>=o[5]&&y<=o[5]+o[7]){
            String k=renderer(pg.screen).phoneEcoTap(o[0]+(x-o[4])*o[2]/o[6],o[1]+(y-o[5])*o[3]/o[7]);if(k==null)return false;
            a.edits.setting(k,PitRenderer.ecoSetting(k),System.currentTimeMillis(),k.equals("eco_coins")?"에코 보기":"에코 연비 단위");
            a.saveEdits();if(a.link!=null)a.sendEdits();recDirty=true;invalidate();return true;}
        return false;
    }
    private void taxiTap(float x,float y){
        Pages.Page pg=a.current();java.util.List<float[]> ps=cutNow;
        if(pg.type!=Pages.DASH||pg.screen!=ClusterPicker.TAXI||ps==null)return;
        y-=cutTop;
        for(float[] o:ps)if(o[8]>0&&x>=o[4]&&x<=o[4]+o[6]&&y>=o[5]&&y<=o[5]+o[7]){
            float sx=o[0]+(x-o[4])*o[2]/o[6],sy=o[1]+(y-o[5])*o[3]/o[7];
            String b=sx>=34&&sx<=268&&sy>=388&&sy<=450?"button":sx>=538&&sx<=784&&sy>=64&&sy<=452?"receipt":null;   // TaxiCluster.tap's places
            if(b==null)return;
            if(a.link==null){a.toast("연결 끊김 · 전송 안 됨");return;}
            a.send(Frame.taxi(b));return;}
    }
    // ---- 주행 · 성능 · 상태: the phone's own pages, drawn for this shape ----
    private void phone(Canvas c,Pages.Page pg,int w,int h,long now){
        CarEngine.CarState st=state(now);
        Telemetry.Sample[] q=st!=null?st.samples:model().snapshot(now);VehicleProfile prof=st!=null?st.profile:model().profile();
        if(pg.screen==com.veloster.vehicle.PhonePage.REPORT){a.reportIn(report);com.veloster.vehicle.ReportPage.draw(c,w,h,report);return;}
        com.veloster.vehicle.PhonePage.shiftTarget=a.cfg.shiftTarget;
        {Object k=a.cfg.car.get("speed_chime_kmh");com.veloster.vehicle.PhonePage.overKmh=k instanceof Number?((Number)k).intValue():0;}   // HUD: red over the car's 속도 차임
        if(pg.screen==com.veloster.vehicle.PhonePage.TELEMETRY){if(fakeVals!=null)tele.n=0;else a.trail.copy(tele);}   // a preview without the car: no graph
        com.veloster.vehicle.PhonePage.trail=tele;
        com.veloster.vehicle.PhonePage.draw(c,pg.screen,w,h,q,model(),prof,now);
    }
    /** 텔레메트리's last seconds, copied from MainActivity's Trail each frame (its own arrays: nothing allocated). */
    private final com.veloster.vehicle.Trail.Copy tele=new com.veloster.vehicle.Trail.Copy();
    /** 리포트: what it shows (MainActivity.reportIn fills it), its rows for a tap, the list's scroll. */
    final com.veloster.vehicle.ReportPage.In report=new com.veloster.vehicle.ReportPage.In();
    private boolean onReport(){Pages.Page pg=a.current();return pg.type==Pages.PHONE&&pg.screen==com.veloster.vehicle.PhonePage.REPORT&&!editing;}
    /** A tap on a drive in the list: its report. */
    private boolean reportTap(float x,float y){
        if(onReport()){float[] b=report.clutchBox;float gy=y-bar();   // 차 상태 → DCT 클러치 잔량: its trend in the report's place; any tap closes it
            if(report.clutchOpen){report.clutchOpen=false;return true;}
            if(b[2]>b[0]&&x>=b[0]&&x<=b[2]&&gy>=b[1]&&gy<=b[3]){report.clutchOpen=true;return true;}}
        DriveLog.Trip t=reportRow(x,y);if(t==null)return false;a.selectTrip(t);return true;}
    /** The drive under (x,y) in the report list, or null. */
    private DriveLog.Trip reportRow(float x,float y){
        if(!onReport())return null;y-=bar();
        for(int i=0;i<report.rows.size();i++){float[] r=report.rows.get(i);if(x>=r[0]&&x<=r[2]&&y>=r[1]&&y<=r[3])return report.rowTrip.get(i);}
        return null;}
    private boolean scrolling;private float scrollY0,scroll0;
    private boolean shooting;
    // ---- 칸 배치 ----
    float cellW,cellH,top;
    private void free(Canvas c,Pages.Page pg,int w,int h){
        boolean port=portrait();int cols=Pages.cols(port),rows=Pages.rows(port);
        top=bar();cellW=w/(float)cols;cellH=(h-top-(editing?22*dp:0))/rows;
        c.drawColor(T(BG));   // the dashboard's background under the tiles
        if(editing){p.setColor(T(LINE));p.setStrokeWidth(1);
            for(int i=0;i<=cols;i++)c.drawLine(i*cellW,top,i*cellW,top+rows*cellH,p);for(int j=0;j<=rows;j++)c.drawLine(0,top+j*cellH,w,top+j*cellH,p);}
        Map<String,Double> v=fakeVals!=null?fakeVals:a.values;boolean fresh=fakeVals!=null||a.fresh();long now=SystemClock.uptimeMillis();
        List<Pages.Tile> ts=pg.tiles;
        for(int i=0;i<ts.size();i++){Pages.Tile t=ts.get(i);float m=3*dp;
            r.set(t.x*cellW+m,top+t.y*cellH+m,(t.x+t.w)*cellW-m,top+(t.y+t.h)*cellH-m);
            tile(c,t,r,v,fresh,now);
            if(t==drag)cell(c,r,T(BLUE),3);   // dragged: the chosen row's 3 px accent edge, in the tile's shape
            if(editing){p.setColor(T(BLUE));c.drawCircle(r.right-6*dp,r.bottom-6*dp,7*dp,p);}
        }
        if(editing){p.setTextAlign(Paint.Align.CENTER);p.setTextSize(13*dp);p.setColor(T(MUTED));
            c.drawText(com.veloster.vehicle.PhoneText.tr("빈 곳: 추가 · 끌기: 이동 · 파란 점: 크기 · 누르기: 편집"),w/2f,h-7*dp,p);}
    }
    /** One tile in rect b (both sets draw with this): the dashboard's cell (the theme's shape, PANEL, LINE edge; a warning
     *  edges it in the danger colour, under its low mark in amber), the name and unit MUTED, the number bold at fixed digit
     *  width (NumText), bars and the graph in the accent, amber near the top, the danger colour over the mark. */
    private void tile(Canvas c,Pages.Tile t,RectF b,Map<String,Double> v,boolean fresh,long now){
        Double d=t.kind==Pages.GEAR?null:v.get(t.key);int warn=t.warn(d),wc=warn>0?D():T(AMBER);
        cell(c,b,warn!=0?wc:T(LINE),warn!=0?2:1);
        int idx=index(t.key);String unit=t.kind==Pages.GEAR||idx<0?"":Telemetry.UNITS[idx];
        float lab=Math.min(Math.min(b.height()*0.3f,18*dp),b.height()/2.4f),pad=8*dp;
        p.setTypeface(Typeface.DEFAULT);p.setTextSize(lab);p.setColor(warn!=0?wc:T(MUTED));
        String name=com.veloster.i18n.UiText.t(t.title());float nm=p.measureText(name),full=b.width()-2*pad;
        boolean down=t.kind==Pages.NUM&&!unit.isEmpty()&&nm+p.measureText(unit)+4*dp>full;   // a narrow number tile: its unit goes after the value, the name keeps the line
        if(!down){p.setTextAlign(Paint.Align.RIGHT);c.drawText(unit,b.right-pad,b.top+lab*1.2f,p);}
        float nroom=down?full:full-p.measureText(unit)-4*dp;
        if(nm>nroom&&nroom>0)p.setTextSize(Math.max(lab*0.75f,lab*nroom/nm));   // a narrow tile shrinks its name a little before cutting it
        p.setTextAlign(Paint.Align.LEFT);c.drawText(ellipsize(name,nroom),b.left+pad,b.top+lab*1.2f,p);p.setTextSize(lab);
        int fg=!fresh?T(MUTED):warn!=0?wc:T(WHITE);
        if(t.kind>=Pages.RING){   // 원형 · 반원 게이지, 세로 막대 (owner 12-11)
            String txt=d==null?"—":text(idx,d);double[] sc=t.scale();float f=d==null?0:(float)Math.max(0,Math.min(1,(d-sc[0])/(sc[1]-sc[0])));
            boolean shift=t.key.equals(Telemetry.LABELS[0])&&a.shiftNow();int fc=!fresh?T(MUTED):shift||warn>0?D():warn<0||f>0.85f?T(AMBER):T(BLUE);
            float top=b.top+lab*1.6f,bot=b.bottom-pad*0.6f,w=b.width()-2*pad,h=bot-top;p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextAlign(Paint.Align.CENTER);
            if(t.kind==Pages.VBAR){float tw=Math.max(6*dp,Math.min(16*dp,b.width()*0.14f)),x1=b.right-pad-tw;
                p.setColor(T(TRACK));c.drawRect(x1,top,b.right-pad,bot,p);p.setColor(fc);if(f>0)c.drawRect(x1,bot-(bot-top)*f,b.right-pad,bot,p);
                p.setColor(fg);fitText(c,txt,(b.left+pad+x1-6*dp)/2,top+h/2,x1-6*dp-b.left-pad,h);}
            else{boolean ring=t.kind==Pages.RING;float tall=ring?1.5f:1f,sw=Math.max(3*dp,Math.min(12*dp,Math.min(w,h)*0.09f)),rad=Math.max(4*dp,Math.min(w/2-sw/2,(h-sw)/tall));
                float cx=b.centerX(),cy=top+sw/2+rad+Math.max(0,(h-sw-rad*tall)/2),from=ring?150:180,sweep=ring?240:180;
                ov.set(cx-rad,cy-rad,cx+rad,cy+rad);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(sw);
                p.setColor(T(TRACK));c.drawArc(ov,from,sweep,false,p);if(f>0){p.setColor(fc);c.drawArc(ov,from,sweep*f,false,p);}p.setStyle(Paint.Style.FILL);
                p.setColor(fg);fitText(c,txt,cx,ring?cy:cy-rad*0.32f,rad*(ring?1.45f:1.5f),rad*(ring?0.8f:0.62f));}
            p.setTypeface(Typeface.DEFAULT);return;
        }
        if(t.kind==Pages.BAR){
            String txt=d==null?"—":text(idx,d);
            float ty=b.top+lab*1.2f;p.setTypeface(Typeface.DEFAULT_BOLD);p.setColor(fg);p.setTextSize(lab*1.15f);p.setTextAlign(Paint.Align.RIGHT);
            float uw=unit.isEmpty()?0:p.measureText(unit)+6*dp;NumText.draw(c,txt,b.right-pad-uw,ty,p);p.setTypeface(Typeface.DEFAULT);
            double[] sc=t.scale();float f=d==null?0:(float)Math.max(0,Math.min(1,(d-sc[0])/(sc[1]-sc[0])));
            float bt=Math.max(ty+lab*0.4f,b.top+lab*1.6f),bb=b.bottom-pad*0.8f;if(bb-bt<4*dp)bt=bb-4*dp;
            p.setColor(T(TRACK));c.drawRect(b.left+pad,bt,b.right-pad,bb,p);   // the dashboard's bars: square, on the track colour
            boolean shift=t.key.equals(Telemetry.LABELS[0])&&a.shiftNow();
            p.setColor(!fresh?T(MUTED):shift||warn>0?D():warn<0||f>0.85f?T(AMBER):T(BLUE));
            if(f>0)c.drawRect(b.left+pad,bt,b.left+pad+(b.width()-2*pad)*f,bb,p);
            return;
        }
        if(t.kind==Pages.GRAPH){
            Trace tr=a.traces.get(t.key);int n=tr==null?0:tr.copy(now,gt,gv);
            String txt=d==null?"—":text(idx,d);
            p.setTypeface(Typeface.DEFAULT_BOLD);p.setColor(fg);p.setTextSize(lab*1.6f);p.setTextAlign(Paint.Align.RIGHT);
            NumText.draw(c,txt,b.right-pad,b.top+lab*1.2f+lab*1.8f,p);p.setTypeface(Typeface.DEFAULT);
            float gl=b.left+pad,gr=b.right-pad,gtop=b.top+lab*3.4f,gb=b.bottom-pad;if(gb-gtop<8*dp)gtop=gb-8*dp;
            double lo=t.min,hi=t.max;
            if(Double.isNaN(lo)||Double.isNaN(hi)){double mn=Double.MAX_VALUE,mx=-Double.MAX_VALUE;for(int i=0;i<n;i++)if(!Float.isNaN(gv[i])){mn=Math.min(mn,gv[i]);mx=Math.max(mx,gv[i]);}
                double[] us=Pages.range(t.key);if(mn>mx){mn=us[0];mx=us[1];}double pd=Math.max((mx-mn)*0.1,(us[1]-us[0])*0.02);/* a flat line still gets a readable scale */if(Double.isNaN(lo))lo=mn-pd;if(Double.isNaN(hi))hi=mx+pd;}
            p.setColor(T(LINE));p.setStrokeWidth(1);c.drawLine(gl,gb,gr,gb,p);c.drawLine(gl,gtop,gr,gtop,p);
            p.setTextSize(lab*0.7f);p.setColor(T(MUTED));p.setTextAlign(Paint.Align.LEFT);NumText.draw(c,fmt(hi),gl+2*dp,gtop+lab*0.75f,p);NumText.draw(c,fmt(lo),gl+2*dp,gb-3*dp,p);
            p.setTextAlign(Paint.Align.RIGHT);c.drawText(com.veloster.vehicle.PhoneText.tr("60초"),gr,gb-3*dp,p);
            if(!Double.isNaN(t.hi)&&t.hi>lo&&t.hi<hi){p.setColor(0x80000000|D()&0xffffff);float y=(float)(gb-(t.hi-lo)/(hi-lo)*(gb-gtop));c.drawLine(gl,y,gr,y,p);}
            path.reset();boolean pen=false;
            for(int i=0;i<n;i++){if(Float.isNaN(gv[i])){pen=false;continue;}
                float x=gr-(now-gt[i])*(gr-gl)/Trace.SPAN_MS,y=(float)(gb-(gv[i]-lo)/(hi-lo)*(gb-gtop));y=Math.max(gtop,Math.min(gb,y));
                if(pen)path.lineTo(x,y);else path.moveTo(x,y);pen=true;}
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.5f*dp);p.setColor(!fresh?T(MUTED):warn>0?D():T(BLUE));c.drawPath(path,p);p.setStyle(Paint.Style.FILL);
            return;
        }
        String txt=t.kind==Pages.GEAR?gear(v):d==null?"—":text(idx,d)+(down?unit:"");
        p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextAlign(Paint.Align.CENTER);p.setColor(t.kind==Pages.GEAR&&fresh?T(BLUE):fg);
        float room=b.height()-lab*1.6f-pad,size=Math.min(Math.min(room*0.9f,(b.width()-2*pad)/Math.max(0.6f,NumText.width(txt,p)/Math.max(1,p.getTextSize()))),180*dp);
        p.setTextSize(Math.max(8,size));NumText.draw(c,txt,b.centerX(),b.bottom-pad*0.6f-(room-size)/2-size*0.1f,p);p.setTypeface(Typeface.DEFAULT);
    }
    private final RectF ov=new RectF();
    /** txt centred on x, its middle at y, as large as w x h takes (bold, fixed digit widths). */
    private void fitText(Canvas c,String txt,float x,float y,float w,float h){
        float size=Math.min(h*1.3f,180*dp);p.setTextSize(Math.max(8,size));float tw=NumText.width(txt,p);if(tw>w&&w>0)p.setTextSize(Math.max(8,size*w/tw));
        NumText.draw(c,txt,x,y+p.getTextSize()*0.36f,p);
    }
    private String ellipsize(String s,float room){if(room<=0)return "";if(p.measureText(s)<=room)return s;while(s.length()>1&&p.measureText(s+"…")>room)s=s.substring(0,s.length()-1);return s+"…";}
    private static final Map<String,Integer> IDX=new HashMap<String,Integer>();
    static{for(int i=0;i<Telemetry.LABELS.length;i++)IDX.put(Telemetry.LABELS[i],i);}
    static int index(String key){Integer i=IDX.get(key);return i==null?-1:i;}
    /** The dashboard's own text for state values (gear, TCS ON/OFF, ...), else the number. */
    static String text(int idx,double v){
        if(idx>=0){String s=Telemetry.label(idx,(float)v);if(s!=null)return s;
            String u=Telemetry.UNITS[idx];if(u.equals("rpm")||u.equals("km/h")||u.equals("%")||u.equals("km")||u.equals("°C"))return fmt0(v);}
        return fmt(v);
    }
    /** EMS gear 1..7 when driving, else the lever (P R N D M), as the dashboard shows it. */
    static String gear(Map<String,Double> v){
        Double g=v.get(Telemetry.LABELS[8]),l=v.get(Telemetry.LABELS[Telemetry.GEAR_SELECTOR]);
        if(g!=null&&g>=1&&g<=7)return String.valueOf(Math.round(g));
        if(l!=null){String s=Telemetry.selectorLabel((int)Math.round(l));if(s!=null&&!s.equals("—"))return s;}
        return g!=null?Telemetry.gearLabel((int)Math.round(g)):"—";
    }
    static String fmt0(double v){String s=String.format(Locale.US,"%.0f",v);return s.equals("-0")?"0":s;}
    static String fmt(double v){double x=Math.abs(v);String s=String.format(Locale.US,x>=100?"%.0f":x>=10?"%.1f":"%.2f",v);return s.matches("-0[.0]*")?s.substring(1):s;}

    // ---- 상단바 (PhoneBar: the dashboard header's look), fixed above the page ----
    /** The room the pages leave for the bar: always there (owner 2026-12-07: fixed, never hides). */
    private float bar(){return hud?0:barPx;}private float barPx;   // HUD 모드: none
    /** 0 연결됨, 1 재생, 2 재연결 중 (dropped a moment ago, or a link gone quiet), 3 끊김, 4 연결 중 (open, no line from the car
     *  yet: was 재연결 중 right after connecting, owner 12-12). */
    int linkNow(){return link(SystemClock.uptimeMillis());}
    private int link(long now){
        if(a.replayFile!=null)return 1;
        if(a.link!=null)return !a.heard()?4:a.fresh()?0:now-a.lastAt<15000?2:3;
        return a.everLinked&&a.lastAt>0&&now-a.lastAt<15000?2:3;
    }
    /** A notch or hole: left, top, right px kept clear (Android 9+). */
    private final float[] safe=new float[3];
    private void insets(){
        safe[0]=safe[1]=safe[2]=0;
        if(android.os.Build.VERSION.SDK_INT>=28){android.view.WindowInsets wi=getRootWindowInsets();android.view.DisplayCutout dc=wi==null?null:wi.getDisplayCutout();
            if(dc!=null){safe[0]=dc.getSafeInsetLeft();safe[1]=dc.getSafeInsetTop();safe[2]=dc.getSafeInsetRight();}}
    }
    /** A page's kind for its tile in the page list. */
    private static String kind(Pages.Page pg){return pg.type==Pages.DASH?"계기판":pg.type==Pages.PHONE?"폰 화면":"칸 배치";}
    private String pageName(){return pageName(a.current());}
    private static String pageName(Pages.Page pg){
        if(pg.type==Pages.DASH)return pg.screen>=0&&pg.screen<ClusterPicker.NAMES.length?ClusterPicker.NAMES[pg.screen]:"계기판";
        if(pg.type==Pages.PHONE)return com.veloster.vehicle.PhonePage.NAMES[Math.max(0,Math.min(com.veloster.vehicle.PhonePage.NAMES.length-1,pg.screen))];
        return pg.name!=null&&!pg.name.isEmpty()?pg.name:"칸";}
    private final com.veloster.vehicle.PhoneBar.Info info=new com.veloster.vehicle.PhoneBar.Info();
    private final long[] gaps=new long[3];
    private void fillInfo(long now){
        com.veloster.vehicle.PhoneBar.Info in=info;int lk=link(now);in.link=lk;
        in.method=lk==1?(a.demoOn()?"데모":"재생 파일"):a.method;in.listOn=listOpen;in.hz=lk==0||lk==1?rate:0;in.ms=lk==0&&a.rtt>=0?a.rtt/2:-1;
        long g=Math.max(gaps[0],Math.max(gaps[1],gaps[2]));in.quality=lk!=0?0:g<150?4:g<300?3:g<700?2:1;
        CarEngine.CarState st=state(now);
        Telemetry.Sample[] q=st!=null?st.samples:model().snapshot(now);VehicleProfile prof=st!=null?st.profile:model().profile();
        boolean live=lk<=1&&a.fresh();
        in.speed=live?val(q,7):Float.NaN;in.unit=Telemetry.UNITS[7];
        String gr=live?Telemetry.gearText(val(q,8),val(q,Telemetry.GEAR_SELECTOR),prof):null;in.gear=gr==null||gr.startsWith("—")||gr.equals("-")?"":gr;
        java.util.Calendar cal=java.util.Calendar.getInstance();int hh=cal.get(java.util.Calendar.HOUR_OF_DAY),mm=cal.get(java.util.Calendar.MINUTE);
        in.clock=(a.cfg.clock12?String.valueOf((hh+11)%12+1):(hh<10?"0":"")+hh)+":"+(mm<10?"0":"")+mm;
        in.page=pageName();in.editing=editing;in.logo=com.veloster.vehicle.PitRenderer.headerLogo;in.logoN=com.veloster.vehicle.PitRenderer.headerLogoN;in.rec=a.recorder.on();
        in.batt=a.batt;in.charging=a.charging;
        ArtFill m=a.art;boolean song=lk==0&&m!=null&&m.media!=null;in.title=song?m.title:"";in.artist=song?m.artist:"";in.art=song?m.art:null;   // 지금 재생: the car's track, live only
    }
    private static float val(Telemetry.Sample[] q,int i){return q!=null&&i<q.length&&q[i].valid&&!Float.isNaN(q[i].value)?Telemetry.displayValue(i,q[i].value):Float.NaN;}
    private void chrome(Canvas c,int w,int h,long now){
        if(!hud){fillInfo(now);com.veloster.vehicle.PhoneBar.draw(c,w,h,dp,safe[1],safe[0],safe[2],info,now);}
        List<Pages.Page> L=a.list();int n=Pages.onCount(L);float fade=1-Math.max(0,Math.min(1,(now-dotsAt-2000)/500f));   // a dot for each page on (the turns' pages)
        Pages.Page pk=a.peek;
        if(pk!=null&&!editing&&fade>0&&replayBar.alpha(now)<=0){   // a layout from ☷'s 다른 화면 (no dot of its own): its name where the dots go, as briefly (owner 12-12)
            if(pk!=peekShown){peekShown=pk;peekName=com.veloster.vehicle.PhoneText.tr(pageName(pk));}
            p.setTextSize(13*dp);p.setTextAlign(Paint.Align.CENTER);float tw=p.measureText(peekName),cy=h-12*dp;
            p.setColor(0x000000|Math.round(0xb0*fade)<<24);peekBox.set(w/2f-tw/2-10*dp,cy-11*dp,w/2f+tw/2+10*dp,cy+7*dp);c.drawRoundRect(peekBox,9*dp,9*dp,p);
            p.setColor(0xffffff|Math.round(255*fade)<<24);c.drawText(peekName,w/2f,cy+1*dp,p);return;}
        if(n>1&&!editing&&fade>0&&replayBar.alpha(now)<=0){float gap=14*dp,x0=w/2f-(n-1)*gap/2;int pg=a.page();
            for(int i=0,j=0;i<L.size();i++){if(L.get(i).off)continue;p.setColor(i==pg?0xffffff|Math.round(255*fade)<<24:0xffffff|Math.round(0x60*fade)<<24);c.drawCircle(x0+j*gap,h-8*dp,(i==pg?4:3)*dp,p);j++;}}
    }
    private Pages.Page peekShown;private String peekName="";private final android.graphics.RectF peekBox=new android.graphics.RectF();
    private boolean menuHit(float x,float y){return !hud&&com.veloster.vehicle.PhoneBar.menuAt(x,y,getWidth(),dp,safe[1]);}
    private boolean gearHit(float x,float y){return !hud&&!editing&&com.veloster.vehicle.PhoneBar.gearAt(x,y,getWidth(),dp,safe[1]);}

    // ---- touch ----
    private Pages.Tile drag;private boolean resize,moved;private float downX,downY;private int ox,oy,ow,oh;
    @Override public boolean onTouchEvent(MotionEvent e){
        Pages.Page pg=a.current();int act=e.getActionMasked();touching=act!=MotionEvent.ACTION_UP&&act!=MotionEvent.ACTION_CANCEL;if(!touching&&listOpen)invalidate();   // ☷: previews wait for the finger
        if(act==MotionEvent.ACTION_DOWN){removeCallbacks(musicHold);musicHeld=false;float[] s=listOpen?null:musicAt(e.getX(),e.getY());PitRenderer r=renderers.get(ClusterPicker.MUSIC);
            musicDir=s==null||r==null?0:r.musicHoldDir(s[0],s[1]);if(musicDir!=0)postDelayed(musicHold,450);}
        else if(!touching){removeCallbacks(musicHold);musicDir=0;}
        if(listOpen&&listEdit&&dragTouch(e))return true;
        if(!listOpen&&!editing){boolean took=replayBar.touch(e,SystemClock.uptimeMillis());if(took||act==MotionEvent.ACTION_DOWN&&a.replayFile!=null)invalidate();if(took)return true;}   // 재생 바: its own touches; any other brings it up
        if(onReport()&&!listOpen){float y=e.getY()-bar();float[] L=report.list;   // the drive list scrolls up and down; sideways still turns the page
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:scrolling=false;scrollY0=e.getY();scroll0=report.scroll;break;
                case MotionEvent.ACTION_MOVE:if(!scrolling&&Math.abs(e.getY()-scrollY0)>12*dp&&e.getX()>=L[0]&&e.getX()<=L[2]&&y>=L[1]-200*dp&&y<=L[3]){scrolling=true;
                        MotionEvent c=MotionEvent.obtain(e);c.setAction(MotionEvent.ACTION_CANCEL);gestures.onTouchEvent(c);c.recycle();}   // the detector sees no more moves: its hold (이 주행 삭제) would come 0.4 s into a scroll
                    if(scrolling){report.scroll=scroll0-(e.getY()-scrollY0)*report.unit;invalidate();return true;}break;
                default:if(scrolling){scrolling=false;return true;}break;}}
        if(!editing||pg.type!=Pages.FREE){if(editing&&pg.type!=Pages.FREE)editing=false;return gestures.onTouchEvent(e);}
        List<Pages.Tile> ts=pg.tiles;boolean port=portrait();int cols=Pages.cols(port),rows=Pages.rows(port);
        float x=e.getX(),y=e.getY();
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                downX=x;downY=y;moved=false;drag=null;
                if(menuHit(x,y)){editing=false;a.savePages();return true;}
                for(Pages.Tile t:ts){float l=t.x*cellW,tp=top+t.y*cellH,rr=l+t.w*cellW,b=tp+t.h*cellH;
                    if(x>=l&&x<=rr&&y>=tp&&y<=b){drag=t;resize=Math.hypot(x-rr,y-b)<28*dp;ox=t.x;oy=t.y;ow=t.w;oh=t.h;break;}}
                return true;
            case MotionEvent.ACTION_MOVE:
                if(Math.hypot(x-downX,y-downY)>10*dp)moved=true;
                if(drag!=null&&moved){int dx=Math.round((x-downX)/cellW),dy=Math.round((y-downY)/cellH);
                    if(resize)Pages.set(ts,drag,ox,oy,ow+dx,oh+dy,cols,rows);else Pages.set(ts,drag,ox+dx,oy+dy,ow,oh,cols,rows);}
                return true;
            case MotionEvent.ACTION_UP:
                Pages.Tile t=drag;drag=null;
                if(moved){a.savePages();return true;}
                if(t!=null){a.tileDialog(pg,t,false);return true;}
                if(y>top&&y<top+rows*cellH){int cx=(int)(x/cellW),cy=(int)((y-top)/cellH);
                    Pages.Tile nt=new Pages.Tile();boolean ok=false;
                    for(int[] s:new int[][]{{3,2},{2,2},{2,1},{1,1}})if(Pages.set(ts,nt,cx,cy,s[0],s[1],cols,rows)){ok=true;break;}
                    if(ok){ts.add(nt);a.tileDialog(pg,nt,true);}}
                return true;
            default:return true;
        }
    }
}
