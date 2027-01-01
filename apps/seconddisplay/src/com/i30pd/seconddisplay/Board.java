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
import com.veloster.vehicle.NewMarks;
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
    private static int T(int c){return com.veloster.vehicle.Look.map(c);}   // B (Look): the phone's own frames, cards and text as the car's settings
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
    /** The bar is drawn now (a recording plays, no list, editor or shot over it): MainActivity.toast says it there. */
    boolean replayBarOn(){return a.replayFile!=null&&!listOpen&&!editing&&!shooting&&!(ovEdit&&ovPage());}
    private int rate,lastLines;private long rateAt;

    Board(MainActivity a){
        super(a);this.a=a;tiles=new TileDraw();replayBar=new ReplayBar(a);dp=getResources().getDisplayMetrics().density;listFling=new android.widget.OverScroller(a);setBackgroundColor(0xff000000);com.veloster.neondrive.FineCar.assets(a.getAssets());PitRenderer.treeArt(a.getAssets());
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
                if(!listOpen&&Board.this.a.alarm.rings(Board.this.a.current(),SystemClock.uptimeMillis())){Board.this.a.quiet();return true;}   // 계속 경고음 of a tile in sight: the first tap anywhere only silences it (swipes and holds are theirs as before; elsewhere MainActivity.alarmBar has it)
                if(gearHit(x,y)){listOpen=false;Board.this.a.menu();}
                else if(menuHit(x,y)){listOpen=!listOpen;listScroll=0;listEdit=false;}   // ☷: the page list, as the dashboard header's
                else if(listOpen&&listEdit){float gy=y-bar();int i=PageGrid.hit(x,gy),n=Board.this.a.list().size();
                    if(PageGrid.doneAt(x,gy))listEdit=false;
                    else if(i>=0&&i<n){if(PageGrid.markAt(i,x,gy))Board.this.a.togglePage(i);else Board.this.a.pageActions(i);}   // the mark: 켬 · 끔; the rest: the page's menu (이름 · 화면 · 삭제)
                    else if(i==n)Board.this.a.pagesMenu();else if(i>n&&i-n-1<others.size())Board.this.a.raise(others.get(i-n-1));}   // 미사용: where to put it
                else if(listOpen){int i=PageGrid.hit(x,y-bar()),n=Board.this.a.list().size();listOpen=false;
                    if(i==n)Board.this.a.pagesMenu();else if(i>=0&&i<n)Board.this.a.go(i);else if(i>n&&i-n-1<others.size())Board.this.a.peek(others.get(i-n-1));}   // 다른 화면: shown at once
                else if(musicHeld)musicHeld=false;   // 가사 싱크 held: its steps are done
                else if(!modelTap()&&!reportTap(x,y)&&!musicTap(x,y)&&!powerTap(x,y)&&!ecoTap(x,y)&&!taxiTap(x,y)&&!keyTap(x,y))lookTap(x,y);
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
                if(ovPage()){float[] m=carAt(e.getX(),e.getY());int s=m==null?-1:Board.this.a.cfg.overview.hit(m[0],m[1]);if(s>=0){ovStart(s,e.getX(),e.getY());return;}}   // 전체 조망: hold a card to edit, as on the dashboard
                Board.this.a.menu();}
        });
        gestures.setOnDoubleTapListener(null);   // every tap is a tap: with it a second tap within 300 ms was a double tap, no onSingleTapUp (모습 두 번 탭 while driving, −/+)
    }
    boolean portrait(){return a.portrait;}
    // ---- 전체 조망 편집 (owner 12-13): as on the car. The car's veil and chips (PitRenderer.ovEdit) come with the pieces in
    // either shape; the bar at the foot (항목 · 기본값 · 완료) is the phone's. A drag, a chip, 기본값 or the list is sent to the car
    // as one setting (OverviewLayout.KEY, lookSet), so the car and the phone show one layout. ----
    boolean ovEdit;private int ovSig=-1,ovOver=-1;private boolean ovMoved,ovFresh;private float ovX,ovY;private final RectF ovR=new RectF();
    private boolean ovPage(){Pages.Page pg=a.current();return pg.type==Pages.DASH&&pg.screen==0;}
    private static final float OV_BAR=60;   // dp
    private int ovBarAt(float x,float y){return y<getHeight()-OV_BAR*dp?0:1+Math.min(2,(int)(x*3/Math.max(1,getWidth())));}
    private void ovStart(int s,float x,float y){ovEdit=true;ovSig=s;ovOver=s;ovMoved=false;ovFresh=true;ovX=x;ovY=y;recDirty=true;invalidate();}
    void ovStop(){if(!ovEdit)return;ovEdit=false;ovSig=-1;PitRenderer r=renderers.get(0);if(r!=null){r.ovEdit=false;r.ovDrag=-1;}recDirty=true;invalidate();}
    private void ovChanged(boolean send){recDirty=true;if(send)lookSet(com.veloster.vehicle.OverviewLayout.KEY,a.cfg.overview.save(),"조망 배치");invalidate();}
    private boolean ovTouch(MotionEvent e){
        if(!ovPage()||listOpen||hud){ovStop();return false;}
        com.veloster.vehicle.OverviewLayout o=a.cfg.overview;float x=e.getX(),y=e.getY();float[] m=carAt(x,y);PitRenderer r=renderer(0);
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:ovX=x;ovY=y;ovMoved=false;ovFresh=false;ovSig=-1;
                if(ovBarAt(x,y)==0&&m!=null){int s=o.hit(m[0],m[1]);if(s>=0&&o.chip(s,m[0],m[1])==0){ovSig=s;ovOver=s;}}
                return true;
            case MotionEvent.ACTION_MOVE:
                if(ovSig>=0&&(ovMoved||Math.hypot(x-ovX,y-ovY)>=10*dp)){ovMoved=true;r.ovDrag=ovSig;int t=m==null?-1:o.hit(m[0],m[1]);
                    if(t>=0&&t!=ovOver){ovOver=t;if(t!=ovSig){o.move(ovSig,o.index(t));ovChanged(false);}}
                    invalidate();}
                return true;
            case MotionEvent.ACTION_CANCEL:r.ovDrag=-1;if(ovMoved)ovChanged(true);ovSig=-1;ovMoved=false;return true;
            case MotionEvent.ACTION_UP:break;
            default:return true;}
        if(ovMoved){r.ovDrag=-1;ovSig=-1;ovMoved=false;ovChanged(true);return true;}
        if(ovFresh){ovFresh=false;return true;}   // the hold that opened 편집
        if(Math.hypot(x-ovX,y-ovY)>=10*dp)return true;
        int b=ovBarAt(x,y);
        if(b==1)ovItems();else if(b==2){o.reset();ovChanged(true);}else if(b==3)ovStop();
        else if(m!=null){int s=o.hit(m[0],m[1]);if(s>=0){int ch=o.chip(s,m[0],m[1]);
            if(ch==com.veloster.vehicle.OverviewLayout.CHIP_HIDE)o.on(s,false);else if(ch==com.veloster.vehicle.OverviewLayout.CHIP_SIZE)o.size(s,o.nextSize(s));
            else{o.cycle(s);lookSet("overview_style_"+s,o.style(s),"조망 모양");}
            ovChanged(true);}}
        return true;
    }
    /** 항목: every card with its state; a tap turns it on or off and the list comes back. */
    private void ovItems(){
        final com.veloster.vehicle.OverviewLayout o=a.cfg.overview;String[] it=new String[o.all()];
        for(int k=0;k<it.length;k++){int s=o.item(k);boolean on=o.on(s);
            it[k]=(on?"▶ ":"")+com.veloster.vehicle.PhoneText.tr(PitRenderer.overviewName(o,s))+": "+(!on?com.veloster.vehicle.PhoneText.tr("끔"):!o.placed(s)?com.veloster.vehicle.PhoneText.tr("자리 없음"):com.veloster.vehicle.OverviewLayout.SIZE_NAMES[o.size(s)]);}
        a.dlg("조망 항목").setItems(it,new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
            int s=o.item(w);o.on(s,!o.on(s));ovChanged(true);ovItems();}}).setNegativeButton("닫기",null).show();
    }
    private void ovBar(Canvas c,int w,int h){
        float t=h-OV_BAR*dp;p.setColor(T(0xf2000000|(PitRenderer.BG&0xffffff)));c.drawRect(0,t,w,h,p);
        String[] n={"항목","기본값","완료"};p.setTextAlign(Paint.Align.CENTER);p.setTextSize(17*dp);p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        for(int k=0;k<3;k++){ovR.set(k*w/3f+6*dp,t+8*dp,(k+1)*w/3f-6*dp,h-8*dp);cell(c,ovR,T(k==2?BLUE:LINE),k==2?2:1);
            p.setColor(T(k==2?BLUE:WHITE));c.drawText(com.veloster.vehicle.PhoneText.tr(n[k]),ovR.centerX(),ovR.centerY()+6*dp,p);}
        p.setTextAlign(Paint.Align.LEFT);p.setTypeface(android.graphics.Typeface.DEFAULT);
    }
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
    /** The car screen on show (Pages.carScreen), for the entrance on the next change. */
    private int shownScreen=Pages.NONE_YET;
    /** The page's car screen is in its entrance: drawn and recorded every frame until it ends. */
    private boolean entering(){Pages.Page pg=a.current();PitRenderer r=renderers.get(pg.screen);return pg.type==Pages.DASH&&r!=null&&r.entering();}
    /** 처음 열 때 쓸기 (the car's drawIntro, 1.5 s) over the board's first frames; 0 until the first frame. */
    private long introAt;private PitRenderer introR;private static final long INTRO_MS=1500;
    /** 폰 화면 전환 효과 turned off: what runs stops (PitRenderer.screenFx: the phone's own setting in this process). */
    /** The car's 800 x 480 sweep over the whole phone, the badge kept round: landscape filled at one scale; portrait (that
     *  scale would cut the badge) the cover and the wipe, plain rects, stretched, the badge's band at the width's scale. */
    private void intro(Canvas c,int w,int h,float t){
        if(introR==null)introR=new PitRenderer();
        if(h<=w){float k=Math.max(w/800f,h/480f);c.save();c.translate((w-800*k)/2,(h-480*k)/2);c.scale(k,k);introR.drawIntro(c,t);c.restore();return;}
        float k=w/800f,top=(h-480*k)/2,bot=top+480*k;
        c.save();c.clipRect(0,top,w,bot);c.translate(0,top);c.scale(k,k);introR.drawIntro(c,t);c.restore();
        c.save();if(android.os.Build.VERSION.SDK_INT>=26)c.clipOutRect(0,top,w,bot);else c.clipRect(0,top,w,bot,android.graphics.Region.Op.DIFFERENCE);
        c.scale(k,h/480f);introR.drawIntro(c,t);c.restore();
    }
    void fxOff(){for(PitRenderer r:renderers.values())r.cancelEntry();introR=null;introAt=1;invalidate();}
    void pageChanged(){Pages.Page pg=a.current();dotsAt=SystemClock.uptimeMillis();peekShown=null;recDirty=true;
        for(Map.Entry<Integer,PitRenderer> e:renderers.entrySet())if(pg.type!=Pages.DASH||e.getKey()!=pg.screen){e.getValue().trim();e.getValue().cancelEntry();}   // a screen left mid-entrance: not resumed in its ☷ preview
        for(PitRenderer r:spareR)r.trim();spareKey=0;
        // 폰 화면 전환 효과 (owner 12-18): the car's entrance (PitRenderer.enter: PageCeremony, 드래그 · 카세트 · 레트로's own) once on
        // arriving at another screen; a turn or a setting calls this again with the same screen: nothing new, a running one goes on
        int in=Pages.arrives(shownScreen,pg);shownScreen=Pages.carScreen(pg);
        if(in>=0){if(!shooting&&!listOpen)renderer(in).enter(in);else renderer(in).cancelEntry();}
        if(pg.type!=Pages.DASH){if(cutBmp!=null)cutBmp.recycle();cutBmp=null;}
        if(pg.type!=Pages.DASH||pg.screen!=ClusterPicker.NEON_DRIVE)neon=null;   // its baked scenery goes with it
        // posted, not run: a turn calls this from onSizeChanged inside the root FrameLayout's layoutChildren, and adding or
        // removing 내 차's view there left a null child in that loop (0.72, 12-11: NPE View.getVisibility on a turn)
        removeCallbacks(syncCar);post(syncCar);invalidate();}
    PitRenderer renderer(int s){
        PitRenderer x=renderers.get(s);if(x==null){x=new PitRenderer();renderers.put(s,x);}
        boolean sym=s>ClusterPicker.F1;x.setSymmetric(sym);x.setPage(sym?ClusterPicker.page(s):0);
        x.clock12=a.cfg.clock12;x.setSpeedCal(a.cfg.speedCal,a.cfg.speedCalRatio,a.cfg.speedCalSamples);x.setOverviewLayout(a.cfg.overview);Pages.ov=a.cfg.overview;   // the car's settings (RemoteConfig)
        x.ovEdit=s==0&&ovEdit&&!shooting;return x;
    }

    /** A colour change (the car's 테마 or 모드 색 coming in) fades over 0.5 s like the dashboard's (Crossfade.look). */
    private final com.veloster.vehicle.Crossfade fade=new com.veloster.vehicle.Crossfade();
    @Override protected void onDraw(Canvas c){
        final int w=getWidth(),h=getHeight();long now=SystemClock.uptimeMillis();
        CarEngine.CarState st=state(now);
        boolean own=modeOwn(a.current())&&!listOpen;a.cfg.mode(st!=null?st.samples[Telemetry.DRIVE_MODE]:null,own);
        if(own!=ownWas){ownWas=own;fade.look(0,0,now,null);}   // turned to or from 칸 배치: its colours at once, a mode change fades
        fade.look(w,h,now,new com.veloster.vehicle.Crossfade.Old(){public void draw(Canvas o){paint(o,w,h);}});
        if(listOpen&&entering())renderer(a.current().screen).cancelEntry();   // ☷ over the page: no entrance under it (the car's picker too)
        boolean oneOff=entering()||introAt==0;   // the entrance's and the first frames are not the page's cost (12-18, as the car's drawCost)
        {Pages.Page pg=a.current();int s=pg.type==Pages.DASH?pg.screen:-1;NewMarks.tick(s,PitRenderer.look(s),listOpen,false,-1,0);if(NewMarks.dirty)post(a.newSave);}
        long t0=frameLog?System.nanoTime():0;paint(c,w,h);if(frameLog&&!oneOff){long d=System.nanoTime()-t0;drawNs+=d;measured++;drawMax=Math.max(drawMax,d);}
        if(introAt==0)introAt=now;
        if(now-introAt<INTRO_MS&&PitRenderer.screenFx)intro(c,w,h,(now-introAt)/(float)INTRO_MS);else introR=null;
        fade.draw(c,now);removeCallbacks(nextFrame);removeCallbacks(draw);
        if(carWanted()!=carOn||carOn&&carTop!=carBar()){removeCallbacks(syncCar);post(syncCar);}   // the page list opened or closed, the bar moved   // one chain: an extra invalidate() (page change) started a second chain (40-60 fps)
        if(busy(now)){asleep=false;postOnAnimation(nextFrame);}   // every 2nd vsync: a 33 ms delay past a vsync became 50 ms (20 fps)
        else{asleep=true;postDelayed(draw,1000);}   // nothing moves: a frame a second (clock, Hz, stale), a car line wakes it (wake)
    }
    /** 칸 배치's 모드별 색상 (owner 12-23): the drive mode's accent on this page, the car's 모드 색 on or off. */
    private boolean modeOwn(Pages.Page pg){return pg.type==Pages.FREE&&a.prefs.getBoolean(MainActivity.TILE_MODE,true);}private boolean ownWas;
    private final Runnable draw=new Runnable(){public void run(){invalidate();}},nextFrame=new Runnable(){public void run(){postOnAnimation(draw);}};   // vsync +1 skips, +2 draws
    /** Draws only while something changes (owner 12-09: it drew 30 fps always, ~75 % of a core on a Mi A1): a car line
     *  since the last frame, a needle or bar still gliding, a colour fade (and 음악 화면 색's on a new track, 파워트레인's clutch boxes on a shift), the shift flash, the
     *  page dots fading. */
    private int drawnLines=-1;private volatile boolean asleep;
    private boolean busy(long now){
        a.gearsSync();   // the car's 01A5 pace follows this page
        int l=a.lines;boolean line=l!=drawnLines;drawnLines=l;
        int why=(line?1:0)|(com.veloster.vehicle.Glide.anyMoving(now)?2:0)|(fade.running(now)?8:0)|(com.veloster.vehicle.AlbumColor.fading(now)||com.veloster.vehicle.GearRpm.fading(now)?4:0)|(a.shiftNow()?16:0)|(now-dotsAt<2600?32:0)|(alwaysDraw?128:0)|(entering()||now-introAt<INTRO_MS&&PitRenderer.screenFx?4096:0)|(listOpen&&thumbWant!=null&&!touching?512:0)|(!listOpen&&replayBar.busy(now)?1024:0)
            |(a.current().type==Pages.DASH&&a.current().screen==ClusterPicker.NEON_DRIVE&&a.fresh()?256:0)
            |(dragArmed()?8192:0)|(a.current().type==Pages.DASH&&a.current().screen==ClusterPicker.MUSIC&&musicMoving()?2048:0);   // 네온 드라이브: the road and the scenery move on their own; 음악: only its crossfade and sliding title (owner 12-12: it drew every vsync while a track played)
        if(listOpen&&!editing)why&=~(1|2|16|256);   // ☷ covers the page: a car line no longer redraws page and list (12 a second), the list's own changes do
        frames++;whyAll|=why;if(frameLog&&now-frameAt>=10000){android.util.Log.i("sdframes","frames "+frames+" why "+whyAll+" draw avg "+(measured>0?drawNs/measured/1000/1000f:0)+" max "+drawMax/1000/1000f+" ms");frames=0;measured=0;whyAll=0;frameAt=now;drawNs=0;drawMax=0;}
        return why!=0;
    }
    private boolean musicMoving(){PitRenderer r=renderers.get(ClusterPicker.MUSIC);return r!=null&&r.musicMoving();}
    /** 드래그 armed here: its lamps go by the clock, not by the car's lines (keyTap). */
    private boolean dragArmed(){PitRenderer r=renderers.get(ClusterPicker.DRAG);return r!=null&&a.current().type==Pages.DASH&&a.current().screen==ClusterPicker.DRAG&&r.dragArmed();}
    /** --ez frame_log true (debug): frames drawn and why, each 10 s (logcat sdframes), for the before/after numbers. */
    boolean frameLog;private int frames,measured,whyAll;private long frameAt,drawNs,drawMax;   // draw: paint()'s time on the UI thread (recording included), the frames' mean and max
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
            android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.drawColor(0xff000000);{CarEngine.CarState st=state(SystemClock.uptimeMillis());a.cfg.mode(st!=null?st.samples[Telemetry.DRIVE_MODE]:null,modeOwn(a.current()));}paint(c,w,h);
            java.io.FileOutputStream o=null;try{o=new java.io.FileOutputStream(new java.io.File(dir,(h>w?"port":"land")+"_"+i+"_"+w+"x"+h+".png"));b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,o);}
            catch(java.io.IOException e){android.util.Log.w(MainActivity.TAG,"shot",e);}finally{if(o!=null)try{o.close();}catch(java.io.IOException e){}}
            b.recycle();}}
        finally{shooting=false;a.pageAt[h>w?1:0]=at;a.portrait=was;editing=ed;dp=d0;pageChanged();}
    }
    private void paint(Canvas c,int w,int h){
        com.veloster.vehicle.Look.sync(com.veloster.vehicle.DayNight.HOLD.night);   // B 밤: the app's 낮 / 밤 (MainActivity.night), the old look's under a fade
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
        if(gone){float by=musicBar(pg);if(by>0)awayLabel(c,w,by+3*dp,17);else awayLabel(c,w,b+34*dp,22);}   // under the status band on every page; 음악 세로: on its position bar, clear of the names
        if(night&&pg.type==Pages.FREE&&a.prefs.getBoolean("dim",false))c.drawColor(0x40000000);
        if(a.shiftNow()&&!editing&&(now/90)%2==0){c.drawColor(0x88000000|D()&0xffffff);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(18*dp);p.setColor(D());c.drawRect(0,0,w,h,p);p.setStyle(Paint.Style.FILL);}
        if(listOpen&&!editing&&!shooting){c.save();c.translate(0,b);List<Pages.Page> l=a.list();String[] n=new String[l.size()],k=new String[l.size()];boolean[] off=new boolean[n.length];
            for(int i=0;i<n.length;i++){n[i]=pageName(l.get(i));k[i]=kind(l.get(i));off[i]=l.get(i).off;}
            others=Pages.others(l);String[] on=new String[others.size()],ok=new String[on.length];int pk=-1;
            for(int i=0;i<on.length;i++){Pages.Page o=others.get(i);on[i]=pageName(o);ok[i]=o.type==Pages.DASH?ClusterPicker.DESC[o.screen]:kind(o);if(o.type==Pages.DASH)o.rows=Pages.rowsFor(o.screen,a.portrait);   // placed as it would show (peek), its preview too
                if(a.peek!=null&&a.peek.type==o.type&&a.peek.screen==o.screen)pk=i;}
            thumbWant=null;{long lk=com.veloster.vehicle.ThumbDisk.mix(PitRenderer.lookKey(a.remote.model.profile(),0),a.cfg.clock12?1:0);if(thumbCache.look(lk))thumbLook(lk);}
            {boolean[] fresh=new boolean[n.length+1+on.length];for(int i=0;i<fresh.length;i++){Pages.Page o=i<n.length?l.get(i):i>n.length?others.get(i-n.length-1):null;fresh[i]=o!=null&&o.type==Pages.DASH&&NewMarks.tile(o.screen);}PageGrid.fresh=fresh;}
            PageGrid.draw(c,w,h-b,dp,n,k,a.peek!=null?-1:a.page(),on,ok,pk,listScroll,listEdit,off,listEdit&&listDragging?listDrag:-1,dragX,dragY,thumbs);c.restore();
            if(listScroll>PageGrid.maxScroll){listScroll=PageGrid.maxScroll;invalidate();}   // turned, or a page added: no further than the end
            if(thumbWant!=null&&!touching&&listFling.isFinished()){if(listAt==0)listAt=now;long t1=System.nanoTime();makeThumb(thumbWant,w,h,now);   // one preview a frame (as the dashboard's screen list), none while scrolled: the next frame shows it and asks for the next
                if(frameLog)android.util.Log.i("sdthumb","thumb "+thumbWant.type+"/"+thumbWant.screen+" "+(System.nanoTime()-t1)/100000/10f+" ms, kept "+thumbCache.size()+" "+thumbCache.bytes()/1024+" KB");}
            else if(thumbWant==null&&listAt>0){if(frameLog)android.util.Log.i("sdthumb","all shown "+(now-listAt)+" ms");listAt=0;}}   // --ez frame_log true: each preview's time, and the list's from the first made to the last
        chrome(c,w,h,now);
        if(ovEdit&&ovPage()&&!listOpen&&!shooting)ovBar(c,w,h);
        else if(!listOpen&&!editing&&!shooting)replayBar.draw(c,w,h,dp,now);
        if(carOn&&carOver!=null&&a.replayFile!=null)carOver.invalidate();   // 내 차: the 재생 바 over its 3D view
        if(car!=null)car.lift(a.replayFile!=null&&replayBar.top()>0?h-replayBar.top():0);   // its test buttons above the bar the whole replay (12-17: covered), not moving as it fades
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
        String k=ThumbCache.key(pg,getWidth(),getHeight(),pg.type==Pages.DASH?(int)PitRenderer.screenKey(pg.screen,a.remote.model.profile(),a.cfg.overview):0)+(pg.type==Pages.DASH&&pg.screen==ClusterPicker.CAR3D?"|s"+(noModel()?-1:carStill()==null?0:stillAt):pg.type==Pages.DASH&&pg.screen==ClusterPicker.NEON_DRIVE&&!com.veloster.vehicle.CarModel.current().i30()?"|road":"");android.graphics.Bitmap b=thumbCache.get(k);   // 내 차: a new still, a new preview
        if(b==null&&thumbDisk!=null){com.veloster.vehicle.ThumbDisk.Ask q=asked.get(k);
            if(q==null)asked.put(k,q=thumbDisk.ask(Long.toHexString(thumbId(k)),thumbId(k),thumbWake));
            if(!q.done)return null;   // read off this thread: its well stays empty until then
            if(q.b!=null){b=q.b;asked.remove(k);thumbCache.put(k,b);}}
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
        boolean sh=shooting;java.util.List<float[]> cn=cutNow;float ct=cutTop;Shapes sp=shape;
        Rec pp=pic;int rk=recKey,rl=recLines;long ra=recAt;boolean rd=recDirty;pic=thumbPic;recDirty=true;   // the page under the list keeps its recording
        thumbK=Math.max(s[0]/(float)w,s[1]/(h-b));   // drawn at the preview's own px (the car's 2400 px recording and its bitmaps were 6-14 MB a preview)
        if(!a.fresh()){List<Map<String,Double>> d=demo();
            if(fake==null||now-fakeAt>40000){if(fake==null)fake=new Telemetry();com.veloster.vehicle.RemoteState.fill(fake,d,500,now);fakeAt=now;}   // fresh again before its values go stale (60 s)
            fakeVals=d.isEmpty()?null:d.get(d.size()-1);}
        shooting=true;NewMarks.quiet=true;
        try{c.scale(s[0]/(float)w,s[1]/(h-b));c.translate(0,-b);c.clipRect(0,b,w,h);
            if(pg.type==Pages.FREE)free(c,pg,w,h);
            else{c.translate(0,b);if(pg.type==Pages.DASH)dash(c,pg,w,Math.round(h-b),now);else if(pg.type==Pages.PHONE)phone(c,pg,w,Math.round(h-b),now);}
            thumbCache.put(thumbWantKey,bm);writeThumb(thumbWantKey,bm);}
        catch(NotYet e){neonWait=thumbWantKey;bm.recycle();}   // 네온 드라이브 drawn on its own thread: the next tiles go on
        catch(RuntimeException e){android.util.Log.w(MainActivity.TAG,"preview",e);thumbCache.put(thumbWantKey,bm);}   // kept as far as it drew: not tried again every frame
        finally{shooting=sh;NewMarks.quiet=false;fakeVals=null;cutNow=cn;cutTop=ct;shape=sp;pic=pp;recKey=rk;recLines=rl;recAt=ra;recDirty=rd;thumbK=1;spareKey=0;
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
        if(!neonBusy){neonBusy=true;final Telemetry t=model();final boolean wide=neonWide;
            new Thread("neon preview"){public void run(){
                final android.graphics.Bitmap o=android.graphics.Bitmap.createBitmap(bw,bh,android.graphics.Bitmap.Config.ARGB_8888);
                try{com.veloster.neondrive.PhoneNeon n=new com.veloster.neondrive.PhoneNeon();n.wide(wide,0,0);n.draw(new Canvas(o),bw,bh,t,now,title,artist,progress,art);}
                catch(RuntimeException e){android.util.Log.w(MainActivity.TAG,"neon preview",e);}   // kept as far as it drew
                post(new Runnable(){public void run(){neonPic=o;neonPicKey=key;neonBusy=false;neonWait=null;invalidate();}});}}.start();}
        throw new NotYet();
    }
    // ---- ☷'s previews on the disk (ThumbDisk, the dashboard's list too since 12-24): a folder a look, so a later start shows them.
    private com.veloster.vehicle.ThumbDisk thumbDisk;private final java.util.HashMap<String,com.veloster.vehicle.ThumbDisk.Ask> asked=new java.util.HashMap<String,com.veloster.vehicle.ThumbDisk.Ask>();
    private final Runnable thumbWake=new Runnable(){public void run(){postInvalidate();}};
    /** The look changed (ThumbCache.look): its folder. */
    private void thumbLook(long look){
        thumbGen++;asked.clear();stillRead=false;carStill=null;
        if(thumbDisk==null)thumbDisk=new com.veloster.vehicle.ThumbDisk(new java.io.File(getContext().getCacheDir(),"thumbs"),a.myName()+"|"+a.myCode(),3);
        thumbDisk.look(look);
    }
    private static long thumbId(String k){return com.veloster.vehicle.ThumbDisk.mix(1,k);}
    private void writeThumb(String k,android.graphics.Bitmap b){asked.remove(k);if(thumbDisk!=null)thumbDisk.write(Long.toHexString(thumbId(k)),thumbId(k),b);}

    // ---- 계기판: the car's screen drawn by its own code (PitRenderer) once into a bitmap, its pieces placed to fill the phone ----
    private android.graphics.Bitmap cutBmp;private Rec pic=new Rec(),hudPic=new Rec();private boolean neonSplit;private final Rec thumbPic=new Rec();
    /** A preview being made: its px per screen px (makeThumb), else 1. The car's screen is recorded at that size. */
    private float thumbK=1;
    private final android.graphics.Rect clipTmp=new android.graphics.Rect();private boolean recDirty=true;private int recKey,recLines;private long recAt;private final Paint cutPaint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final android.graphics.Rect src=new android.graphics.Rect();private final android.graphics.RectF dst=new android.graphics.RectF();
    /** Any phone shape, edge to edge: Pages.cut places the page's pieces (or the whole screen) and fills between them. */
    private void dash(Canvas c,Pages.Page pg,int w,int h,long now){
        if(ovEdit&&!shooting&&pg.screen==0)h-=Math.round(OV_BAR*dp);   // 조망 편집: every card above the bar, its chips in reach
        boolean up=h>w,mf=pg.screen==ClusterPicker.MUSIC&&(up||PitRenderer.musicFull());   // 가사 전체 화면, and 음악 세로: drawn in the phone's own shape, one piece
        if((w>h&&(pg.screen==ClusterPicker.MUSIC||pg.screen==ClusterPicker.TAXI)||mf)&&replayBarOn()&&replayBar.top()>bar())h=Math.min(h,Math.round(replayBar.top()-bar()));   // 재생 중 가로 음악 · 택시: their buttons (◀◀ ▶ ▶▶, 운행 시작) above the 재생 바 the whole replay (12-17: under it)
        if(Pages.cards(pg)){cards(c,pg,w,h,now);return;}
        if(pg.screen==ClusterPicker.CAR3D){cutNow=null;   // 내 차: its own view over this (syncCar); here what shows without it
            p.setColor(com.veloster.vehicle.Theme.current().map(0xff070b0e));c.drawRect(0,0,w,h,p);
            if(noModel()){p.setTextAlign(Paint.Align.CENTER);p.setColor(T(0xffffffff));p.setTextSize(20*dp);c.drawText(com.veloster.vehicle.PhoneText.tr("벨로스터 3D 모델 받기"),w/2f,h/2f-8*dp,p);   // how to get it, a tap does (modelTap)
                p.setColor(T(MUTED));p.setTextSize(15*dp);c.drawText(com.veloster.vehicle.PhoneText.tr(PackOut.MODEL.busy.isEmpty()?"화면 누르기 · 2.0 MB":PackOut.MODEL.busy),w/2f,h/2f+20*dp,p);return;}
            android.graphics.Bitmap st=carStill();   // ☷'s preview and the page under the list: the 3D view's last still, filling
            if(st!=null&&carOk&&!hud&&(shooting||!carOn)){float k=Math.max(w/(float)st.getWidth(),h/(float)st.getHeight()),sw=st.getWidth()*k,sh=st.getHeight()*k;
                dst.set((w-sw)/2,(h-sh)/2,(w+sw)/2,(h+sh)/2);c.save();c.clipRect(0,0,w,h);c.drawBitmap(st,null,dst,cutPaint);c.restore();}
            if((!carOk||hud)&&!shooting){p.setColor(T(MUTED));p.setTextSize(16*dp);p.setTextAlign(Paint.Align.CENTER);c.drawText(com.veloster.vehicle.PhoneText.tr("3D 화면 표시 불가"),w/2f,h/2f,p);}
            return;}
        int sub=com.veloster.vehicle.PitRenderer.look(pg.screen);
        float ct=pg.screen==0?Math.max(0,safe[1]-bar()):0;   // 전체 조망 fills to the edges: its cards clear of a notch or hole (the bar already is)
        float ft=mf?Math.max(0,safe[1]-bar()):0;
        if(pg.screen==ClusterPicker.MUSIC)PitRenderer.musicShape(Pages.fullBody(w-safe[0]-safe[2],h-ft),up);
        if(pg.screen==ClusterPicker.NEON_DRIVE&&w>h){neonDash(c,w,h,now);return;}
        float sl=w>h||pg.screen==0?safe[0]:0,aw=w-sl-(w>h||pg.screen==0?safe[2]:0);   // lying down: clear of a notch or hole at the side
        Shapes sh=mf?null:Shapes.of(pg,aw,h-ct,dp,sub);boolean own=mf||sh!=null||Pages.designed(pg,w,h,sub);shape=sh;   // 세로 전용 배치: centred, the layout's own pieces only (no spare tiles)
        java.util.List<float[]> ps=mf?Pages.full(w,h,safe[0],ft,safe[2]):Pages.moved(Pages.placed(pg,aw,h-ct,dp,sub),sl,ct,w,h);cutNow=ps;cutTop=bar();float k=0;
        boolean page=sh!=null&&sh.page,port=h>w||sh!=null&&!page,note=thumbK>=1&&(port||!own&&Pages.trimmed(ps));   // the look dots and the name band by the board: a placement that cuts them
        boolean lit=sh==null&&Pages.lit(pg.screen,sub,w,h);pic.plain=pg.screen==4||(up||sh!=null)&&pg.screen==ClusterPicker.NIGHT;
        if(lit||pixel(pg)){pixelDash(c,pg,ps,w,h,now,lit);if(pg.screen==7&&lit)spareTiles(c,ps,pg,w,now);return;}
        for(float[] o:ps)if(o[8]>0&&o[0]>=0)k=Math.max(k,o[6]/o[2]);   // card pieces are drawn at their own size
        if(pg.screen==ClusterPicker.CLASSIC){boolean cut=false;for(float[] o:ps)cut|=o[8]==0&&o[1]>380&&Math.abs(o[0]+o[2]-400)<1;com.veloster.vehicle.ClusterRenderer.split=cut;}   // 입체: the bottom rows in two modules where the page cuts them
        neonK=k;   // 네온 드라이브's car is baked at the largest piece's px, not the picture's (capped at 1600 wide)
        boolean nd=pg.screen==ClusterPicker.NEON_DRIVE;   // its scenery is baked at the picture's size: 1600 wide at most (10 MB a time of day)
        int bw=Math.max(1,Math.min(nd?1600:2400,Math.round(800*k*thumbK))),bh=Math.round(bw*0.6f);k=bw/800f;float tall=own&&sh==null?Pages.tall(pg.screen,w,h):480;int th=mf?Math.round(k*(Pages.HEADER+ps.get(ps.size()-1)[3])):tall>480?Math.round(k*tall):sh!=null?Math.round(k*(480+sh.ey)):bh,rw=sh!=null?Math.round(k*(800+Math.max(0,sh.ex))):bw;   // 퍼포먼스 · 기록 · 쇼 · 엔진 · 워프 세로: drawn taller than the car's screen
        if(android.os.Build.VERSION.SDK_INT>=23){
            // Recorded, not rasterised: a 1858 x 1115 software bitmap redrawn each frame was 65 ms a frame and +55 MB on a Mi A1
            // (soak 2026-12-07, 전체 조망 세로). Each piece replays the recording clipped and scaled, on the GPU.
            // Recorded again only on a new line, or every 100 ms for what moves on its own (blinks, the clock): the car's screen
            // costs 28-37 ms a frame on a Mi A1 (its shared renderer); the frames between replay the last recording.
            int key=pg.screen*31+bw*7+bh+th*13+rw*17;
            if(nd||pg.screen==ClusterPicker.MUSIC&&musicMoving()||dragArmed()||entering()&&thumbK>=1||recDirty||pic.stale(c)||key!=recKey||a.lines!=recLines||now-recAt>=100||now<recAt){   // 네온 드라이브: the road moves every frame
                Canvas pc=pic.begin(rw,th,c);com.veloster.vehicle.PitRenderer.tall(tall>480?tall:0);
                com.veloster.vehicle.PitRenderer.tachoBare(own&&!page&&pg.screen==ClusterPicker.TACHO);   // RPM 세로: the dial without its four arc cells (they are cards below)
                lookStart(note,port);PitRenderer.room(sh!=null?sh.ex:0,sh!=null?sh.ey:0,k);
                neonSplit=nd&&own&&thumbK>=1;   // 네온 세로: the HUD bands from their own recording, not the road behind them (owner 12-12)
                if(neonSplit){if(neon==null)neon=new com.veloster.neondrive.PhoneNeon();neon.split(true);}
                renderer(pg.screen).readable(ps,dp);
                try{screen(pc,pg.screen,bw,bh,now);}
                finally{renderer(pg.screen).readable(null,0);com.veloster.vehicle.PitRenderer.tachoBare(false);com.veloster.vehicle.PitRenderer.tall(0);PitRenderer.room(0,0);lookEnd(note);pic.end(pc);}   // a throw mid-draw left the Picture recording: Android 9+ then refused every later beginRecording, every 계기판 page stuck on 그리기 오류
                if(neonSplit){Canvas hc=hudPic.begin(bw,bh,c);try{neon.drawHud(hc,bw,bh);}finally{hudPic.end(hc);neon.split(false);}}
                recDirty=false;recKey=key;recLines=a.lines;recAt=now;}
            if(cutBmp!=null){cutBmp.recycle();cutBmp=null;}
            float[][] rd=own&&!page?Pages.rounds(pg.screen,sub):null;boolean one=own&&!page&&pg.screen==ClusterPicker.TACHO&&renderer(pg.screen).tachoGround(c,w,h,ps);
            for(int i=0;i<ps.size();i++){float[] o=ps.get(i);if(one&&o[8]==0)continue;if(o[8]>0&&o[0]<0){card(c,o,pg.screen,w,now);continue;}c.save();dst.set(o[4],o[5],o[4]+o[6],o[5]+o[7]);c.clipRect(dst);round(c,rd,o);
                if(o[8]==0&&rd==null)for(int j=i+1;j<ps.size();j++){float[] q=ps.get(j);if(q[0]<0)continue;   // a value card has no ground of its own (it stood on black); a fill under later pieces: only where they leave it (the GPU filled the screen ~3x over); round dials: under all, their corners show it
                    if(android.os.Build.VERSION.SDK_INT>=26)c.clipOutRect(q[4],q[5],q[4]+q[6],q[5]+q[7]);else c.clipRect(q[4],q[5],q[4]+q[6],q[5]+q[7],android.graphics.Region.Op.DIFFERENCE);}
                if(c.getClipBounds(clipTmp)){c.translate(o[4],o[5]);
                boolean band=neonSplit&&(o[8]==0||o[3]<200);if(band)c.drawColor(0xff0b0517);   // the HUD bands and the gaps' fill: a plain dark ground, the scene is the tall piece
                if(!(neonSplit&&o[8]==0)){c.scale(o[6]/(o[2]*k),o[7]/(o[3]*k));c.translate(-o[0]*k,-o[1]*k);(band?hudPic:pic).draw(c);}}c.restore();}
        }else{
        if(cutBmp==null||cutBmp.getWidth()!=rw||cutBmp.getHeight()!=th){if(cutBmp!=null)cutBmp.recycle();cutBmp=android.graphics.Bitmap.createBitmap(rw,th,android.graphics.Bitmap.Config.ARGB_8888);}
        com.veloster.vehicle.PitRenderer.tachoBare(own&&!page&&pg.screen==ClusterPicker.TACHO);com.veloster.vehicle.PitRenderer.tall(tall>480?tall:0);lookStart(note,port);PitRenderer.room(sh!=null?sh.ex:0,sh!=null?sh.ey:0,k);
        if(own&&!page&&pg.screen==ClusterPicker.TACHO)cutBmp.eraseColor(0);
        renderer(pg.screen).readable(ps,dp);
        try{screen(new Canvas(cutBmp),pg.screen,bw,bh,now);}finally{renderer(pg.screen).readable(null,0);com.veloster.vehicle.PitRenderer.tachoBare(false);com.veloster.vehicle.PitRenderer.tall(0);PitRenderer.room(0,0);lookEnd(note);}
        float[][] rd=own&&!page?Pages.rounds(pg.screen,sub):null;boolean one=own&&!page&&pg.screen==ClusterPicker.TACHO&&renderer(pg.screen).tachoGround(c,w,h,ps);
        for(float[] o:ps){if(one&&o[8]==0)continue;if(o[8]>0&&o[0]<0){card(c,o,pg.screen,w,now);continue;}int x0=Math.min(rw-1,Math.round(o[0]*k)),y0=Math.min(th-1,Math.round(o[1]*k));
            src.set(x0,y0,Math.max(x0+1,Math.round((o[0]+o[2])*k)),Math.max(y0+1,Math.round((o[1]+o[3])*k)));dst.set(o[4],o[5],o[4]+o[6],o[5]+o[7]);
            c.save();round(c,rd,o);c.drawBitmap(cutBmp,src,dst,o[8]>0?cutPaint:null);c.restore();}
        }
        if(note)lookOverlay(c,w,h);
        if(!own)spareTiles(c,ps,pg,w,now);
        if(edge)edge(c,w,h);
    }
    /** 변속 알림: the page's edge blinks red (PitRenderer.shiftEdge, of the last recording). */
    private boolean edge;
    private void edge(Canvas c,int w,int h){float s=3*dp;p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(s);p.setColor(T(PitRenderer.RED));c.drawRect(s/2,s/2,w-s/2,h-s/2,p);p.setStyle(Paint.Style.FILL);}
    // ---- 폰 세로 (owner 12-14): the look dots and the name band drawn whole over the board, not cut with the car's pieces ----
    private int lkDot=-1,lkDots;private String lkBand;
    private void lookStart(boolean on,boolean port){com.veloster.vehicle.PitRenderer.lookOverlay(on,on&&port);}
    private void lookEnd(boolean on){
        lkDot=on?com.veloster.vehicle.PitRenderer.overlayDot():-1;lkDots=on?com.veloster.vehicle.PitRenderer.overlayDots():0;
        lkBand=on?com.veloster.vehicle.PitRenderer.overlayBand():null;com.veloster.vehicle.PitRenderer.lookOverlay(false);}
    private void lookOverlay(Canvas c,int w,int h){
        p.setStyle(Paint.Style.FILL);
        if(lkDots>1)for(int i=0;i<lkDots;i++){p.setColor(i==lkDot?com.veloster.vehicle.Look.TEXT2:com.veloster.vehicle.Look.S3);c.drawCircle(w/2f+(i-(lkDots-1)/2f)*11*dp,h-7*dp,(i==lkDot?3f:2.4f)*dp,p);}
        if(lkDots>1){int s=a.current().screen;for(int i=0;i<lkDots;i++)if(i!=lkDot&&NewMarks.look(s,PitRenderer.lookAt(s,i))){p.setStyle(Paint.Style.FILL);p.setColor(com.veloster.vehicle.Look.accent());c.drawCircle(w/2f+(i-(lkDots-1)/2f)*11*dp,h-7*dp,3*dp,p);
            NewMarks.draw(c,p,w/2f+(lkDots-1)*5.5f*dp+(9+NewMarks.W)*dp,h-7*dp,dp);}}
        if(lkBand==null)return;
        p.setTypeface(Typeface.DEFAULT);p.setTextSize(15*dp);p.setTextAlign(Paint.Align.CENTER);
        float bw=p.measureText(lkBand)+32*dp,top=10*dp,bh=34*dp;r.set(w/2f-bw/2,top,w/2f+bw/2,top+bh);
        p.setColor(0xee000000|com.veloster.vehicle.Look.S2&0xffffff);c.drawRoundRect(r,bh/2,bh/2,p);   // B: a pill face, no edge
        p.setColor(com.veloster.vehicle.Look.TEXT);c.drawText(lkBand,w/2f,top+bh/2-(p.ascent()+p.descent())/2,p);
        p.setTypeface(Typeface.DEFAULT);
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
    private final com.veloster.vehicle.TimeStack strips=new com.veloster.vehicle.TimeStack();private final int[] stripSig=new int[3];
    private void card(Canvas c,float[] o,int screen,int w,long now){
        if(Pages.strip(o)){float g=(Pages.CARD_PW-Pages.CARD_W)/2*o[6]/(3*Pages.CARD_PW);int n=Pages.stripSigs(o,stripSig);strips.ink=Shapes.ink(screen,PitRenderer.look(screen));   // 세로 그래프 (owner 12-15 P3): values on one time axis
            strips.draw(c,o[4]+g,o[5]+g,o[4]+o[6]-g,o[5]+o[7]-g,stripSig,n,Pages.stripWindow(o),model(),now,dp);return;}
        CarEngine.CarState st=state(now);Telemetry.Sample[] q=st!=null?st.samples:model().snapshot(now);
        int s=Pages.cardSig(o),s2=Pages.cardSig2(o);if(Pages.faced(screen)){face(c,Pages.face(o,w,neonK),s,Tiles.value(s,q,null),0);return;}float k=o[6]/Pages.CARD_PW,g=(Pages.CARD_PW-Pages.CARD_W)/2;
        c.save();c.translate(o[4]+g*k,o[5]+g*k);c.scale(k,k);spareCell.minLabel=screen==0?0:11*dp/k;spareCell.rpmBar=screen==ClusterPicker.BOOST;   // 부스트 세로: RPM with its bar; 전체 조망: the car's cards' own text sizes (owner 12-23)
        spareCell.draw(c,s,Tiles.value(s,q,null));
        if(s2>=0){c.translate(0,Pages.CARD_PH);spareCell.draw(c,s2,Tiles.value(s2,q,null));}spareCell.rpmBar=false;c.restore();   // a stack (Pages.stack): the second card under it
    }
    /** 퍼포먼스 · 기록 (owner 12-23) · 쇼: a value as one more of the page's faces, o {x, y, w, h, the page's px per car px}; night: the page's step at night. */
    private void face(Canvas c,float[] o,int s,float v,float night){
        float k=Math.min(o[2]/Pages.CARD_W,o[3]/Pages.CARD_H);c.save();c.translate(o[0],o[1]);c.scale(k,k);
        spareCell.minLabel=11*dp/k;spareCell.face(c,s,v,o[2]/k,o[3]/k,com.veloster.vehicle.Look.R_CARD*o[4]/k,night);c.restore();}
    // ---- 8비트 · 아케이드 (owner 2026-12-10: sharper on the phone): the pixel scene at a whole number n of screen px per scene
    // px (4 car px), square, so no dot is a px wider than its neighbour (scaled 1.35 x, dots were 5 and 6 px; landscape
    // stretched them 8 % wide). It fills the page's area edge to edge, lying down too (owner 12-24): the scene widens by the
    // scene px left over (PixelCluster.extL ...) instead of a stretched edge column. Recorded in screen px like dash(): again on
    // a new line or every 100 ms, replayed unscaled. The car draws them at its own 4 px as before.
    // 쇼 and N앰프's pictures lying down (Pages.lit, owner 12-24) the same way, at the piece's own scale over the whole area: its ground and edge light go round the phone's screen, not round the car's part of it.
    private final android.graphics.Rect area=new android.graphics.Rect();
    /** --ez pixel_old true (debug): 8비트 · 아케이드 the old way (scaled like the other screens), for the before/after numbers. */
    boolean pixelOld;
    /** Where 8비트 · 아케이드's scene is as last drawn: its left and top (px, under the bar), px a car px, the scene px past its left, right and bottom. */
    private final float[] pixAt=new float[6];
    private boolean pixel(Pages.Page pg){return !pixelOld&&PitRenderer.pixelScreen(pg.screen)&&android.os.Build.VERSION.SDK_INT>=23;}
    private void pixelDash(Canvas c,Pages.Page pg,java.util.List<float[]> ps,int w,int h,long now,boolean lit){
        float[] pc=null;for(float[] o:ps)if(o[8]>0)pc=o;   // the one piece (WHOLE)
        if(pc==null)return;
        area.set(0,0,w,h);
        int n0=Math.max(1,(int)Math.min(area.width()/200f,area.height()/107f));if(h>w)n0=Math.max(n0,h/221);   // upright: larger, its sides cut, over the HUD's windows (PixelCluster.stats)
        float n=lit?pc[6]/200:n0,ox=lit?pc[4]:h>w&&pg.screen!=ClusterPicker.ARCADE?area.left:area.left+(area.width()-200*n0)/2,oy=lit&&pg.screen==7?pc[5]:area.top;
        if(!lit){pixAt[0]=ox;pixAt[1]=oy;pixAt[2]=n/4f;pixAt[3]=(float)Math.ceil((ox-area.left)/n);pixAt[4]=(float)Math.ceil((area.right-ox-200*n)/n);pixAt[5]=(float)Math.ceil((area.bottom-oy-107*n)/n);}
        int key=((pg.screen*31+Math.round(n*64))*31+area.width())*31+area.height()+area.left*7+area.top*13;boolean keep=android.os.Build.VERSION.SDK_INT>=23;   // older: drawn as it is
        if(!keep||entering()||recDirty||pic.stale(c)||key!=recKey||a.lines!=recLines||now-recAt>=100||now<recAt){   // 진입 연출: every frame
            Canvas pc2=keep?pic.begin(area.right,area.bottom,c):c;pc2.save();
            PitRenderer.room(0,0,n/4f);
            try{pc2.clipRect(area);pc2.translate(ox,oy);pc2.scale(n/4f,n/4f);pc2.translate(0,-Pages.HEADER);
                com.veloster.vehicle.PitRenderer.pixelPhone(true,(int)Math.ceil((ox-area.left)/n),(int)Math.ceil((area.right-ox-200*n)/n),(int)Math.ceil((area.bottom-oy-107*n)/n),w>h?(int)Math.ceil(safe[0]/n):0,w>h?(int)Math.ceil(safe[2]/n):0);
                screen(pc2,pg.screen,800,480,now);}
            finally{com.veloster.vehicle.PitRenderer.pixelPhone(false,0,0,0);pc2.restore();if(keep)pic.end(pc2);}
            recDirty=false;recKey=key;recLines=a.lines;recAt=now;}
        if(cutBmp!=null){cutBmp.recycle();cutBmp=null;}
        if(keep)pic.draw(c);if(!lit)scanlines(c,area,area.top,n0);if(edge)edge(c,w,h);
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
    /** Over the 3D view: the 재생 바 and the edge drags that turn the page, as on the other pages (12-17). */
    private CarOver carOver;
    float dpx(){return dp;}
    /** The 3D view while it shows, else null. */
    View carView(){return car!=null&&carOn?car.view():null;}
    // ☷'s 내 차 preview (12-17: a black tile): a still of the 3D view taken 3 s after it shows (PixelCopy, Android 7+), kept
    // beside the previews (raw 565, the look's folder: a new paint or theme, a new still), its time in the previews' key
    private static final String STILL="car3d-still";private android.graphics.Bitmap carStill;private boolean stillRead;private long stillAt;
    private android.graphics.Bitmap carStill(){
        if(!stillRead&&thumbDisk!=null){stillRead=true;carStill=thumbDisk.read(Long.toHexString(thumbId(STILL)),thumbId(STILL));stillAt=carStill==null?0:a.prefs.getLong("car3d_still_at",0);}
        return carStill;}
    private final Runnable stillShot=new Runnable(){public void run(){
        if(!carOn||car==null||android.os.Build.VERSION.SDK_INT<24)return;
        final android.view.SurfaceView sv=surface(car.view());if(sv==null||sv.getWidth()<2||sv.getHeight()<2||!sv.getHolder().getSurface().isValid())return;
        final android.graphics.Bitmap full=android.graphics.Bitmap.createBitmap(sv.getWidth(),sv.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
        try{android.view.PixelCopy.request(sv,full,new android.view.PixelCopy.OnPixelCopyFinishedListener(){public void onPixelCopyFinished(int r){
            if(r==android.view.PixelCopy.SUCCESS){float k=Math.min(1f,540f/full.getWidth());
                android.graphics.Bitmap sm=android.graphics.Bitmap.createScaledBitmap(full,Math.max(1,Math.round(full.getWidth()*k)),Math.max(1,Math.round(full.getHeight()*k)),true).copy(android.graphics.Bitmap.Config.RGB_565,false);
                if(sm!=null){carStill=sm;stillRead=true;stillAt=System.currentTimeMillis();a.prefs.edit().putLong("car3d_still_at",stillAt).apply();writeThumb(STILL,sm);}}
            full.recycle();}},getHandler());}
        catch(RuntimeException e){full.recycle();android.util.Log.i(MainActivity.TAG,"car still: "+e);}}};
    private static android.view.SurfaceView surface(View v){
        if(v instanceof android.view.SurfaceView)return (android.view.SurfaceView)v;
        if(v instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++){android.view.SurfaceView s=surface(g.getChildAt(i));if(s!=null)return s;}}
        return null;}
    private final boolean carOk=com.veloster.car3d.PhoneCar.supported(getContext());
    /** The Veloster's 3D model is not on this phone (ModelPack): its page says so, no 3D view. */
    private static boolean noModel(){return com.veloster.vehicle.ModelPack.missing();}
    private boolean modelTap(){Pages.Page pg=a.current();if(hud||pg.type!=Pages.DASH||pg.screen!=ClusterPicker.CAR3D||!noModel())return false;PackOut.MODEL.tap(a);return true;}
    /** Its page shows and nothing goes over it (the page list, 설정, the off-screen shots). */
    private boolean carWanted(){Pages.Page pg=a.current();return carOk&&!noModel()&&!hud&&carFront&&!shooting&&!listOpen&&!(a.screen!=null&&a.screen.open())&&pg.type==Pages.DASH&&pg.screen==ClusterPicker.CAR3D;}
    /** The activity came to the front or left it: the GL surface runs only in front. */
    void carShown(boolean front){carFront=front;syncCar.run();}
    /** 설정 opened or closed over the page: this view stops drawing then, so it is not seen in onDraw. */
    void carCovered(){syncCar.run();}
    /** 안티 엘리어싱 or 3D 품질 changed: the view goes (its EGL config is fixed) and comes again with the new one when its page shows. */
    void carReset(){com.veloster.car3d.PhoneCar.forgetSamples();if(car!=null&&getParent() instanceof android.widget.FrameLayout){car.stop();((android.widget.FrameLayout)getParent()).removeView(car.view());((android.widget.FrameLayout)getParent()).removeView(carOver);car=null;carOver=null;}syncCar.run();}
    private final Runnable syncCar=new Runnable(){public void run(){
        Pages.Page pg=a.current();boolean page=pg.type==Pages.DASH&&pg.screen==ClusterPicker.CAR3D,want=carWanted();
        if(!(getParent() instanceof android.widget.FrameLayout))return;android.widget.FrameLayout root=(android.widget.FrameLayout)getParent();
        if(want){
            if(car==null){car=new com.veloster.car3d.PhoneCar(getContext(),a.remote.model,a.aa(),a.carHigh(),a.carSlow());car.night=night;root.addView(car.view(),new android.widget.FrameLayout.LayoutParams(-1,-1));
                carOver=new CarOver(a,Board.this);root.addView(carOver,new android.widget.FrameLayout.LayoutParams(-1,-1));}   // over it, the board's size
            android.widget.FrameLayout.LayoutParams lp=(android.widget.FrameLayout.LayoutParams)car.view().getLayoutParams();
            carTop=carBar();if(lp.topMargin!=carTop){lp.topMargin=carTop;car.view().setLayoutParams(lp);}
            boolean was=carOn;car.view().setVisibility(VISIBLE);carOver.setVisibility(VISIBLE);car.start();
            if(!was){removeCallbacks(stillShot);postDelayed(stillShot,3000);}
        }else if(car!=null){car.stop();removeCallbacks(stillShot);
            if(page){car.view().setVisibility(GONE);carOver.setVisibility(GONE);}else{root.removeView(car.view());root.removeView(carOver);car=null;carOver=null;}}   // still its page (the list is open): kept, its mesh stays loaded
        carOn=want;
    }};
    /** The car screen s, bw x bh (5 : 3): PitRenderer's page with the car's track (ArtFill: the 음악 screen, the music panels),
     *  or 네온 드라이브's own renderer (PhoneNeon). */
    private com.veloster.neondrive.PhoneNeon neon;
    private float neonK;private boolean neonWide;
    /** 네온 드라이브 lying down: its scene over the whole area, every frame (owner 12-24: it was 5 : 3 with value tiles beside it). */
    private void neonDash(Canvas c,int w,int h,long now){
        cutNow=null;int nw=Math.max(1,Math.round(w*thumbK)),nh=Math.max(1,Math.round(h*thumbK));neonK=nh/480f;neonWide=true;
        c.save();c.clipRect(0,0,w,h);c.scale(w/(float)nw,h/(float)nh);
        try{screen(c,ClusterPicker.NEON_DRIVE,nw,nh,now);}finally{neonWide=false;c.restore();}
    }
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
        edge=false;
        ArtFill m=a.art;com.veloster.vehicle.MediaState.Snapshot t=m!=null&&a.fresh()?m.track(now):null;
        if(s==ClusterPicker.NEON_DRIVE){boolean on=t!=null&&t.title.length()>0;
            if(thumbK<1){c.drawBitmap(neonThumb(bw,bh,now,on?t.title:"",on?t.artist:"",on&&t.hasProgress()?t.progress():-1f,on?m.art:null),0,0,null);return;}
            if(neon==null)neon=new com.veloster.neondrive.PhoneNeon();
            neon.carPx(neonK);neon.wide(neonWide,safe[0],safe[2]);
            neon.draw(c,bw,bh,model(),now,on?t.title:"",on?t.artist:"",on&&t.hasProgress()?t.progress():-1f,on?m.art:null);return;}
        if(s==ClusterPicker.ECO&&!PitRenderer.ecoCar()&&!ecoNone)ecoLoad();
        PitRenderer r=renderer(s);if(s==ClusterPicker.DRAG&&thumbK<1)r.treeNow();r.setArtwork(t!=null&&t.title.length()>0?m.art:null);
        r.draw(c,bw,bh,s==ClusterPicker.F1,model(),now,a.cfg.shiftTarget,false,t);edge=PitRenderer.shiftEdge;
    }
    // ---- 게이지 · 그래프: the dashboard's cards on the phone's own grid (Pages.gaugeGrid / graphRows, PhoneCards) ----
    private final com.veloster.vehicle.PhoneCards cardsView=new com.veloster.vehicle.PhoneCards();
    private final int[] cardSig=new int[Pages.MAX_GAUGES],cardLook=new int[Pages.MAX_GAUGES];
    private void cards(Canvas c,Pages.Page pg,int w,int h,long now){
        cutNow=null;
        if(pg.screen==ClusterPicker.GRAPHS){int n=Pages.graphRows(h,Math.min(w,h+bar()));
            for(int i=0;i<n;i++)cardSig[i]=Pages.cardValue(pg,i);
            cardsView.dp=dp;cardsView.graphs(c,w,h,n,cardSig,pg.window,model(),now);return;}
        int[] g=Pages.gaugeGrid(w,h,dp,pg.dense);
        for(int i=0;i<g[0]*g[1];i++){cardSig[i]=Pages.cardValue(pg,i);cardLook[i]=Pages.cardLook(pg,i,g[0]);}
        cardsView.dp=dp;cardsView.gauges(c,w,h,g[0],g[1],cardSig,cardLook,model(),now);
    }
    /** The 게이지 / 그래프 card under a touch (the page shown, not editing), or -1. */
    private int cardAt(float x,float y){Pages.Page pg=a.current();return Pages.cards(pg)&&!listOpen?cardsView.hit(x,y-bar()):-1;}
    /** The band a placement leaves at a row's right (Pages.spare) holds more values (Pages.SPARE), each the layout's own tile:
     *  its renderer draws the tile with another value (Tiles.picked swapped while it records, a renderer per batch so their
     *  caches keep), and the tile is replayed there at one scale; pages without tiles get 전체 조망's card (SpareCell). */
    private final java.util.ArrayList<PitRenderer> spareR=new java.util.ArrayList<PitRenderer>();
    private final java.util.ArrayList<Rec> sparePic=new java.util.ArrayList<Rec>();
    private final java.util.ArrayList<android.graphics.Bitmap> spareBmp=new java.util.ArrayList<android.graphics.Bitmap>();
    private final com.veloster.vehicle.SpareCell spareCell=new com.veloster.vehicle.SpareCell();
    private int spareKey;private long spareAt;private int spareLines;
    private void spareTiles(Canvas c,java.util.List<float[]> ps,Pages.Page pg,int w,long now){
        java.util.List<float[]> cells=new java.util.ArrayList<float[]>(),bands=Pages.spare(ps,w,Pages.SPARE_MIN_DP*dp);boolean faced=Pages.faced(pg.screen);int lay=Pages.spareLayout(pg.screen,bands,dp);float[] ts=Pages.tileSize(lay);
        if(faced)cells=Pages.sideFaces(pg.screen,bands,dp);else for(float[] b:bands)cells.addAll(Pages.spareGrid(b,ts[0],ts[1],Pages.TILE_MIN_DP*dp,lay<0&&pg.screen!=ClusterPicker.TAXI));   // 택시: its meter cells as they were
        if(cells.isEmpty())return;boolean dial=faced&&Pages.dial(cells.get(0),dp);
        CarEngine.CarState st=state(now);
        Telemetry.Sample[] q=st!=null?st.samples:model().snapshot(now);VehicleProfile prof=st!=null?st.profile:model().profile();
        int[] sig=new int[cells.size()];int n=0;
        for(int s:dial?Pages.SIDE:Pages.SPARE){if(n==sig.length)break;boolean own=Pages.shown(pg.screen,s);   // what the layout already shows stays out
            if(lay>=0){if(!Tiles.available(s,prof))continue;for(int i=0;i<Tiles.RECTS[lay].length;i++)own|=Tiles.signal(lay,i,prof)==s;}
            if(!own)sig[n++]=s;}
        boolean taxi=pg.screen==ClusterPicker.TAXI;
        p.setColor(taxi?0xff14110e:com.veloster.vehicle.Theme.current().map(faced?0xff070b0e:0xff040506));if(pg.screen!=7)for(float[] b:bands)c.drawRect(b[0],b[1],b[0]+b[2],b[1]+b[3],p);   // the band under the tiles: the dashboard's background, not the stretched edge column
        if(dial){cardsView.dp=dp;cardsView.side(c,cells,sig,n,model(),now,pg.screen==7);return;}
        if(faced){for(int i=0;i<n;i++)face(c,cells.get(i),sig[i],Tiles.value(sig[i],q,null),pg.screen==7?.3f:0);return;}
        if(lay<0){for(int i=0;i<n;i++){float[] o=cells.get(i);c.save();c.translate(o[0],o[1]);c.scale(o[2],o[2]);spareCell.minLabel=11*dp/o[2];
                if(taxi)spareCell.taxi(c,sig[i],Tiles.value(sig[i],q,null));else spareCell.draw(c,sig[i],Tiles.value(sig[i],q,null));c.restore();}return;}
        float[][] rects=Tiles.RECTS[lay];int per=rects.length,batches=(n+per-1)/per;float k=0;for(int i=0;i<n;i++)k=Math.max(k,cells.get(i)[2]);
        int bw=Math.max(1,Math.min(2400,Math.round(800*k*thumbK))),bh=Math.round(bw*0.6f);k=bw/800f;
        int key=java.util.Arrays.hashCode(java.util.Arrays.copyOf(sig,n))*31+pg.screen*7+bw;boolean pic=android.os.Build.VERSION.SDK_INT>=23;
        if(key!=spareKey||pic&&!sparePic.isEmpty()&&sparePic.get(0).stale(c)||a.lines!=spareLines||now-spareAt>=100||now<spareAt){
            int[] keep=Tiles.picked[lay].clone();
            try{for(int b=0;b<batches;b++){
                    for(int i=0;i<per;i++)Tiles.picked[lay][i]=b*per+i<n?sig[b*per+i]:keep[i];
                    while(spareR.size()<=b){spareR.add(new PitRenderer());sparePic.add(new Rec());spareBmp.add(null);}
                    PitRenderer r=spareR.get(b);boolean sym=pg.screen>ClusterPicker.F1;r.setSymmetric(sym);r.setPage(sym?ClusterPicker.page(pg.screen):0);r.clock12=a.cfg.clock12;
                    if(pic){Canvas pc=sparePic.get(b).begin(bw,bh,c);
                        try{r.draw(pc,bw,bh,pg.screen==ClusterPicker.F1,model(),now,a.cfg.shiftTarget);}finally{sparePic.get(b).end(pc);}}
                    else{android.graphics.Bitmap bm=spareBmp.get(b);if(bm==null||bm.getWidth()!=bw||bm.getHeight()!=bh){if(bm!=null)bm.recycle();spareBmp.set(b,bm=android.graphics.Bitmap.createBitmap(bw,bh,android.graphics.Bitmap.Config.ARGB_8888));}
                        r.draw(new Canvas(bm),bw,bh,pg.screen==ClusterPicker.F1,model(),now,a.cfg.shiftTarget);}}}
            finally{System.arraycopy(keep,0,Tiles.picked[lay],0,per);}   // the page's own tiles keep the car's choices
            spareKey=key;spareLines=a.lines;spareAt=now;}
        for(int i=0;i<n;i++){float[] o=cells.get(i),t=rects[i%per];float s=o[2];
            dst.set(o[0],o[1],o[0]+(t[2]-t[0])*s,o[1]+(t[3]-t[1])*s);
            if(pic){c.save();c.clipRect(dst);c.translate(o[0],o[1]);c.scale(s/k,s/k);c.translate(-t[0]*k,-t[1]*k);sparePic.get(i/per).draw(c);c.restore();}
            else{src.set(Math.round(t[0]*k),Math.round(t[1]*k),Math.round(t[2]*k),Math.round(t[3]*k));c.drawBitmap(spareBmp.get(i/per),src,dst,cutPaint);}}
    }
    /** The car's values with the car away (no line for 2 s, a replay included): 계기판, the phone's own 주행 · 성능 · 상태
     *  and the free pages. 리포트 (kept drives) draws as it is. */
    private boolean away(Pages.Page pg){
        if(a.fresh()||editing||shooting)return false;
        return pg.type==Pages.DASH||pg.type==Pages.FREE||pg.type==Pages.PHONE&&pg.screen!=com.veloster.vehicle.PhonePage.REPORT;
    }
    /** 음악 세로's position bar on the screen, px (0: another page). */
    private float musicBar(Pages.Page pg){
        PitRenderer r=pg.type==Pages.DASH&&pg.screen==ClusterPicker.MUSIC?renderers.get(ClusterPicker.MUSIC):null;float y=r==null||cutNow==null?0:r.musicBarY();if(y<=0)return 0;
        float[] o=cutNow.get(cutNow.size()-1);return cutTop+o[5]+(y-o[1])*o[7]/o[3];}
    private void awayLabel(Canvas c,int w,float cy,float sz){String t=com.veloster.vehicle.PhoneText.tr("연결 끊김");float k=sz/22*dp;
        p.setTextSize(22*k);p.setTextAlign(Paint.Align.CENTER);float tw=p.measureText(t)/2+18*k;
        q.set(w/2f-tw,cy-24*k,w/2f+tw,cy+16*k);r.set(q);cell(c,r,T(LINE),1);p.setTextSize(22*k);p.setTextAlign(Paint.Align.CENTER);p.setColor(T(WHITE));c.drawText(t,w/2f,cy+4*k,p);}
    private final Paint greyPaint=grey();
    private static Paint grey(){Paint g=new Paint(Paint.FILTER_BITMAP_FLAG);android.graphics.ColorMatrix m=new android.graphics.ColorMatrix();m.setSaturation(0);
        android.graphics.ColorMatrix d=new android.graphics.ColorMatrix();d.setScale(.6f,.6f,.6f,1);m.postConcat(d);g.setColorFilter(new android.graphics.ColorMatrixColorFilter(m));return g;}
    /** The last 계기판 placement (pieces and the status band above them), to map a tap back onto the car's screen. */
    private java.util.List<float[]> cutNow;private float cutTop;private Shapes shape;
    /** A tap on the 택시 page: the meter's 운행 button or its receipt, sent to the head unit, which presses it (the phone
     *  never counts). Away: nothing is sent. */
    /** 음악: a tap goes to the screen as on the car (MusicCluster.tap): plain lyrics (no times) step a line back (upper half)
     *  or on (lower half), the gear opens the screen's own settings (가사 싱크 · 가사 글씨, owner 12-12), sent to the car as
     *  settings; its media keys go to the car, which presses them (Frame.media, issue #11). */
    private boolean musicTap(float x,float y){
        float[] s=musicAt(x,y);PitRenderer r=renderers.get(ClusterPicker.MUSIC);if(s==null||r==null)return false;
        int k=r.phoneMusicTap(s[0],s[1]);if(k==PitRenderer.MISS)return false;
        if(k==PitRenderer.TOOK){if(PitRenderer.musicFullEdited()){a.prefs.edit().putBoolean(PitRenderer.MUSIC_FULL,PitRenderer.musicFull()).apply();recDirty=true;}   // 가사 전체 화면: this phone's own, never sent
            musicSend();}else if(a.link==null)a.toast("연결 끊김 · 전송 안 됨");else a.mediaKey(k);
        invalidate();return true;
    }
    /** On 가사 전체 화면's ⛶ or gear, which reach into the hidden bar's edge. */
    private boolean musicKey(float x,float y){float[] s=PitRenderer.musicFull()?musicAt(x,y):null;return s!=null&&PitRenderer.musicKey(s[0],s[1]);}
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
        int what=PitRenderer.musicEdited();if(what==0)return;long at=System.currentTimeMillis();   // only what was changed: 모든 곡 never sends the tracks' list
        if((what&PitRenderer.MUSIC_SONG)!=0)a.edits.setting(com.veloster.vehicle.LyricSync.KEY,com.veloster.vehicle.LyricSync.save(),at,"가사 싱크");
        if((what&PitRenderer.MUSIC_ALL)!=0)a.edits.setting(com.veloster.vehicle.LyricSync.ALL_KEY,com.veloster.vehicle.LyricSync.all(),at,"가사 싱크 · 모든 곡");
        if((what&PitRenderer.MUSIC_SIZE)!=0)a.edits.setting("lyric_size",PitRenderer.lyricSize(),at,"가사 글씨");
        if((what&PitRenderer.MUSIC_COLOR)!=0)a.edits.setting("lyric_color",com.veloster.vehicle.AlbumColor.on?0:1,at,"음악 화면 색");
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
        if(y<cutTop)return false;com.veloster.vehicle.PitRenderer r=renderer(pg.screen);float[] m=carAt(x,y);
        if(m==null||!r.lookControl(m[0],m[1]))m=new float[]{x<getWidth()/2f?200:600,300};   // its tabs and buttons where they are drawn; elsewhere the phone's halves, as the car's body halves
        return lookKept(r.clusterTap(m[0],m[1]),pg.screen);   // the view changes, so does the placement (Pages.fit sub)
    }
    /** 에코: its left panel and number switch as on the car (EcoCluster.phoneTap), sent to it as settings (it echoes them back). */
    private boolean ecoTap(float x,float y){
        Pages.Page pg=a.current();java.util.List<float[]> ps=cutNow;
        if(pg.type!=Pages.DASH||pg.screen!=ClusterPicker.ECO||ps==null)return false;
        y-=cutTop;
        for(float[] o:ps)if(o[8]>0&&o[0]>=0&&x>=o[4]&&x<=o[4]+o[6]&&y>=o[5]&&y<=o[5]+o[7]){
            String k=renderer(pg.screen).phoneEcoTap(o[0]+(x-o[4])*o[2]/o[6],o[1]+(y-o[5])*o[3]/o[7]);if(k==null)return false;
            lookSet(k,PitRenderer.ecoSetting(k),k.equals("eco_coins")?"에코 보기":k.equals("eco_vsavg")?"에코 그래프":"에코 연비 단위");invalidate();return true;}
        return false;
    }
    /** Screens with looks (PitRenderer.LOOK_SCREENS): a tap on the layout's own control (람다's Λ) is that control, as on the
     *  car; anywhere else the phone's right half is the next look, the left half the previous one (PitRenderer.lookStep), kept
     *  (lookKept). 출력·토크 (powerTap) and 택시's buttons (taxiTap) go first. */
    private boolean lookTap(float x,float y){
        Pages.Page pg=a.current();int s=pg.screen;
        if(pg.type!=Pages.DASH||s==ClusterPicker.POWER||s==ClusterPicker.MAINT||s==ClusterPicker.CASSETTE||PitRenderer.lookKey(s)==null)return false;
        PitRenderer r=renderer(s);float[] m=s==ClusterPicker.BOOST?new float[]{800*x/getWidth(),300}:carAt(x,y);   // 부스트: the phone's thirds, as the car's
        if(m!=null&&r.lookControl(m[0],m[1])){
            if(!r.clusterTap(m[0],m[1]))return false;
            if(s==ClusterPicker.CARAUDIO){int k=PitRenderer.audioKey();   // 카오디오's track keys: pressed on the car, as 음악's
                if(k!=PitRenderer.MISS){if(a.link==null)a.toast("연결 끊김 · 전송 안 됨");else a.mediaKey(k);invalidate();return true;}}
            if(PitRenderer.audioShowEdited()){if(!a.test)a.prefs.edit().putInt(PitRenderer.AUDIO_SHOW,PitRenderer.audioShow()).apply();recDirty=true;invalidate();return true;}   // its 표시: this phone's own, the car's stays
            if(s==ClusterPicker.MANUAL)lookSet("lambda_down_always",PitRenderer.lambdaDownAlways(),"람다 목표 항상");
            if(s==ClusterPicker.BOOST||s==ClusterPicker.NAMP||s==ClusterPicker.CARAUDIO)lookKept(true,s);   // 부스트: its middle swaps the gauge and the graph
            return true;}
        return lookKept(r.lookStep(x<getWidth()/2f?-1:1),s);
    }
    /** The car body px under a phone tap (the piece it falls in), or null beside the pieces. */
    private float[] carAt(float x,float y){
        java.util.List<float[]> ps=cutNow;if(ps==null)return null;y-=cutTop;
        for(float[] o:ps)if(o[8]>0&&o[0]>=0&&x>=o[4]&&x<=o[4]+o[6]&&y>=o[5]&&y<=o[5]+o[7])return new float[]{o[0]+(x-o[4])*o[2]/o[6],o[1]+(y-o[5])*o[3]/o[7]};
        return null;
    }
    /** 넘긴 하위 페이지 (owner 12-13): after a tap that stepped screen s's look or tab, keep it (lookSet). */
    private boolean lookKept(boolean tapped,int s){
        String k=PitRenderer.lookKey(s);if(tapped&&k!=null)lookSet(k,PitRenderer.look(s),"화면 모습");return tapped;
    }
    /** A look picked here: in this phone's copy of the car's settings at once (so the next cfg apply, a restart or the lists'
     *  pictures keep it, with or without the car), and to the car as an edit (it echoes it back, as every setting). */
    private void lookSet(String k,Object v,String label){
        a.cfg.car.put(k,v);if(!a.test)a.prefs.edit().putString("car_cfg",a.cfg.line()).apply();
        a.edits.setting(k,v,System.currentTimeMillis(),label);a.saveEdits();if(a.link!=null)a.sendEdits();recDirty=true;
    }
    /** 택시: its button and receipt (TaxiCluster.which) are sent to the car, whose meter it is. */
    private boolean taxiTap(float x,float y){
        Pages.Page pg=a.current();if(pg.type!=Pages.DASH||pg.screen!=ClusterPicker.TAXI)return false;
        float[] m=carAt(x,y);String b=m==null?null:PitRenderer.taxiControl(m[0],m[1]);
        if(b==null)return false;
        if(a.link==null){a.toast("연결 끊김 · 전송 안 됨");return true;}
        a.send(Frame.taxi(b));return true;
    }
    /** The car's own keys on its screens (owner 12-25), where they are drawn here (taps), at least 48 dp a finger: 8비트 · 아케이드's
     *  ◀◀ ▶/❚❚ ▶▶ to the car as 음악's, F1's 목표 − / + as a setting (the car's answer says 적용됨 or 정차 시 적용), 드래그's 측정
     *  준비: the tree and the run here, on this page (the car's screen too when it is on 드래그). No car: a word, nothing pressed. */
    private boolean keyTap(float x,float y){
        Pages.Page pg=a.current();if(pg.type!=Pages.DASH||!KEY_SCREENS.contains(pg.screen))return false;
        com.veloster.vehicle.Taps.El on=null;float near=0;
        for(com.veloster.vehicle.Taps.El e:taps().list){if(!KEYS.matcher(e.id).lookingAt())continue;
            float dx=Math.max(0,Math.abs(x-e.cx())-Math.max((e.r-e.l)/2,24*dp)),dy=Math.max(0,Math.abs(y-e.cy())-Math.max((e.b-e.t)/2,24*dp)),d=Math.abs(x-e.cx())+Math.abs(y-e.cy());
            if(dx==0&&dy==0&&(on==null||d<near)){on=e;near=d;}}
        if(on==null)return false;
        if(on.id.equals("drag.sound")){a.toast("드래그 출발음 · 차 화면에서 켜고 끔");return true;}   // the car's speakers play them, not the phone
        PitRenderer r=renderer(pg.screen);
        if(on.id.equals("drag.key")&&r.dragArmed()){arm(false);return true;}   // 취소: also when the car went away meanwhile
        if(a.link==null){a.toast("연결 끊김 · 전송 안 됨");return true;}
        if(on.id.startsWith("8bit.key")){int k=on.id.charAt(8)-'1';r.pixelPress(pg.screen,k);a.mediaKey(k);}
        else if(on.id.startsWith("f1.shift")){
            if(a.edits.car==null)a.toast("차에서 받을 수 없음");   // an older dashboard, which takes no edits
            else{CarEngine.CarState st=state(SystemClock.uptimeMillis());lookSet("shift_target",com.veloster.vehicle.ShiftGuide.step(a.cfg.shiftTarget,st!=null?st.profile:model().profile(),on.id.endsWith("plus")?100:-100),"변속 목표");a.applyCfg();}}
        else a.dlg("측정 전 확인").setMessage(com.veloster.vehicle.PhoneText.tr("안전한 곳에서만 측정")+"\n"+com.veloster.vehicle.PhoneText.tr("주변 사람 · 차량 먼저 확인"))
            .setPositiveButton("확인 · 준비",new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){arm(true);}}).setNegativeButton("취소",null).show();
        recDirty=true;invalidate();return true;
    }
    private static final java.util.List<Integer> KEY_SCREENS=java.util.Arrays.asList(ClusterPicker.F1,14,ClusterPicker.ARCADE,ClusterPicker.DRAG);
    private static final java.util.regex.Pattern KEYS=java.util.regex.Pattern.compile("8bit\\.key|f1\\.shift|drag\\.(key|sound)");
    private void arm(boolean on){if(on&&a.link==null){a.toast("연결 끊김 · 전송 안 됨");return;}renderer(ClusterPicker.DRAG).dragArm(on);a.send(Frame.drag(on));recDirty=true;invalidate();}
    // ---- 주행 · 성능 · 상태: the phone's own pages, drawn for this shape ----
    private void phone(Canvas c,Pages.Page pg,int w,int h,long now){
        CarEngine.CarState st=state(now);
        Telemetry.Sample[] q=st!=null?st.samples:model().snapshot(now);VehicleProfile prof=st!=null?st.profile:model().profile();
        if(pg.screen==com.veloster.vehicle.PhonePage.REPORT){a.reportIn(report);
            // 리포트 doesn't move while the car isn't live: its recording replayed until what it shows changes. Drawn anew each
            // frame it was 11 ms on the UI thread + 12 ms issuing, over the 33 ms of a frame on a Mi A1: 25 fps (night QA 12-16)
            long sig=reportSig(w,h);
            if(android.os.Build.VERSION.SDK_INT<23||!c.isHardwareAccelerated()||report.live||shooting){repSig=0;com.veloster.vehicle.ReportPage.draw(c,w,h,report);return;}
            if(sig!=repSig){repSig=0;Canvas pc=repPic.beginRecording(w,h);try{com.veloster.vehicle.ReportPage.draw(pc,w,h,report);}finally{repPic.endRecording();}repSig=sig;}
            c.drawPicture(repPic);return;}
        com.veloster.vehicle.PhonePage.shiftTarget=a.cfg.shiftTarget;
        {Object k=a.cfg.car.get("speed_chime_kmh");com.veloster.vehicle.PhonePage.overKmh=k instanceof Number?((Number)k).intValue():0;}   // HUD: red over the car's 속도 차임
        if(pg.screen==com.veloster.vehicle.PhonePage.TELEMETRY){if(fakeVals!=null)tele.n=0;else a.trail.copy(tele);}   // a preview without the car: no graph
        com.veloster.vehicle.PhonePage.trail=tele;
        boolean hudPage=pg.screen==com.veloster.vehicle.PhonePage.HUD||pg.screen==com.veloster.vehicle.PhonePage.HUD_CRUISE;
        com.veloster.vehicle.PhonePage.draw(c,pg.screen,w,hudPage?h:h-Math.round(8*dp),q,model(),prof,now);   // the page dots (chrome: 12 to 4 dp from the bottom) clear of the last card's edge (QA 12-19: 부스트's bottom under them)
    }
    /** 텔레메트리's last seconds, copied from MainActivity's Trail each frame (its own arrays: nothing allocated). */
    private final com.veloster.vehicle.Trail.Copy tele=new com.veloster.vehicle.Trail.Copy();
    /** 리포트: what it shows (MainActivity.reportIn fills it), its rows for a tap, the list's scroll. */
    final com.veloster.vehicle.ReportPage.In report=new com.veloster.vehicle.ReportPage.In();
    private final android.graphics.Picture repPic=new android.graphics.Picture();private long repSig;
    /** All 리포트 draws from (ReportPage.In, the shape, the theme and language, the minute for "n분 전"): 0 never. */
    private long reportSig(int w,int h){
        com.veloster.vehicle.ReportPage.In r=report;long s=17;
        s=s*31+w;s=s*31+h;s=s*31+Float.floatToIntBits(r.scroll);s=s*31+(r.wall/60000);s=s*31+(r.driving?1:0)+(r.clutchOpen?2:0)+(r.batOpen?4:0);
        s=s*31+System.identityHashCode(r.trips);if(r.trips!=null){int n=r.trips.size();s=s*31+n;
            for(int i=0;i<n;i++){DriveLog.Trip t=r.trips.get(i);s=s*31+System.identityHashCode(t);s=s*31+Double.doubleToLongBits(t.km)+t.ms+t.end;}}   // one in progress grows in place
        s=s*31+System.identityHashCode(r.sel);if(r.sel!=null)s=s*31+(r.sel.kmh==null?-1:r.sel.kmh.length);
        s=s*31+System.identityHashCode(r.car);if(r.car!=null)s=s*31+r.car.at;
        s=s*31+System.identityHashCode(r.clutch)+(r.clutch==null?0:r.clutch.n);
        s=s*31+System.identityHashCode(com.veloster.vehicle.Theme.current());s=s*31+com.veloster.i18n.UiText.language().hashCode();
        return s==0?1:s;
    }
    private boolean onReport(){Pages.Page pg=a.current();return pg.type==Pages.PHONE&&pg.screen==com.veloster.vehicle.PhonePage.REPORT&&!editing;}
    /** A tap on a drive in the list: its report. */
    private boolean reportTap(float x,float y){
        if(onReport()){float[] b=report.clutchBox;float gy=y-bar();   // 차 상태 → DCT 클러치 잔량: its trend in the report's place; any tap closes it
            if(report.clutchOpen){report.clutchOpen=false;return true;}
            if(report.batOpen){report.batOpen=false;return true;}   // 배터리, or the drive's battery line → its weeks, the same way
            float[] ai=report.aiBox;if(ai[2]>ai[0]&&x>=ai[0]&&x<=ai[2]&&gy>=ai[1]&&gy<=ai[3]){a.askAi(report);return true;}
            for(int i=0;i<8;i+=4){float[] q=report.batBox;if(q[i+2]>q[i]&&x>=q[i]&&x<=q[i+2]&&gy>=q[i+1]&&gy<=q[i+3]){report.batOpen=true;return true;}}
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
        tiles.dp=dp;Double md=v.get(Telemetry.LABELS[Telemetry.DRIVE_MODE]);
        boolean peaks=fakeVals==null&&a.prefs.getBoolean(MainActivity.TILE_PEAKS,true),marks=md!=null&&modeOwn(pg);   // a preview of a made-up drive has no peak; no mode heard: as before
        List<Pages.Tile> ts=pg.tiles;
        for(int i=0;i<ts.size();i++){Pages.Tile t=ts.get(i);float m=3*dp;
            r.set(t.x*cellW+m,top+t.y*cellH+m,(t.x+t.w)*cellW-m,top+(t.y+t.h)*cellH-m);
            tiles.draw(c,t,r,v,fresh,t.key.equals(Telemetry.LABELS[0])&&a.shiftNow(),a.traces.get(t.key),peaks,marks,fakeVals==null&&a.alarm.ringing(t,now),now);
            if(t==drag)cell(c,r,T(BLUE),3);   // dragged: the chosen row's 3 px accent edge, in the tile's shape
            if(editing){p.setColor(T(BLUE));c.drawCircle(r.right-6*dp,r.bottom-6*dp,7*dp,p);}
        }
        if(editing){p.setTextAlign(Paint.Align.CENTER);p.setTextSize(13*dp);p.setColor(T(MUTED));
            c.drawText(com.veloster.vehicle.PhoneText.tr("빈 곳: 추가 · 끌기: 이동 · 파란 점: 크기 · 누르기: 편집"),w/2f,h-7*dp,p);}
    }
    /** The tiles' drawing (TileDraw, host-tested). */
    private final TileDraw tiles;
    /** What a tile's number reads as (TileDraw's; the value list and 게이지's picker use them too). */
    static int index(String key){return TileDraw.index(key);}
    static String text(int idx,double v){return TileDraw.text(idx,v);}
    static String fmt(double v){return TileDraw.fmt(v);}

    // ---- 상단바 (PhoneBar: the dashboard header's look), fixed above the page ----
    /** The room the pages leave for the bar: there unless 상단바 숨기기 (owner 12-15; was fixed, never hiding, 2026-12-07). */
    private float bar(){return hud||barHide&&!listOpen?0:barPx;}private float barPx;   // HUD 모드: none
    /** 상단바 숨기기 (설정 → 화면, off by default): the pages take the whole screen (their shape: Pages.cut, round stays round);
     *  a touch at the top edge (a pull down from it too) shows the bar over the page for 3 s, a touch on it keeps it; hidden,
     *  a link other than 연결됨 · 재생 shows as a dot in the corner. ☷'s list has the bar with it. */
    boolean barHide;private long barUntil;private boolean barPull;
    private boolean barOn(long now){return !hud&&(!barHide||listOpen||now<barUntil);}
    private void barPeek(){barUntil=SystemClock.uptimeMillis()+3000;removeCallbacks(barGone);postDelayed(barGone,3050);invalidate();}
    private final Runnable barGone=new Runnable(){public void run(){invalidate();}};
    /** 내 차's 3D view sits under the bar while it shows. */
    private int carBar(){return Math.round(barOn(SystemClock.uptimeMillis())?barPx:0);}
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
        if(barOn(now)){fillInfo(now);com.veloster.vehicle.PhoneBar.draw(c,w,h,dp,safe[1],safe[0],safe[2],info,now);}
        else if(barHide&&!hud){int lk=link(now);if(lk>=2){p.setColor(lk==3?0xffff4059:0xffffb020);c.drawCircle(w-safe[2]-7*dp,safe[1]+7*dp,3*dp,p);}}   // hidden: 끊김 red, 재연결 · 연결 중 amber (PhoneBar's), no dot when fine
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
    private boolean menuHit(float x,float y){return barOn(SystemClock.uptimeMillis())&&com.veloster.vehicle.PhoneBar.menuAt(x,y,getWidth(),dp,safe[1]);}
    private boolean gearHit(float x,float y){return barOn(SystemClock.uptimeMillis())&&com.veloster.vehicle.PhoneBar.gearAt(x,y,getWidth(),dp,safe[1]);}

    // ---- touch ----
    /** A page drawn wider or taller than the car's (Shapes) reads its taps in that room too. */
    @Override public boolean dispatchTouchEvent(MotionEvent e){room(true);try{return super.dispatchTouchEvent(e);}finally{room(false);}}
    private void room(boolean on){PitRenderer.room(on&&shape!=null?shape.ex:0,on&&shape!=null?shape.ey:0);}
    private Pages.Tile drag;private boolean resize,moved;private float downX,downY;private int ox,oy,ow,oh;
    @Override public boolean onTouchEvent(MotionEvent e){
        Pages.Page pg=a.current();int act=e.getActionMasked();touching=act!=MotionEvent.ACTION_UP&&act!=MotionEvent.ACTION_CANCEL;if(!touching&&listOpen)invalidate();   // ☷: previews wait for the finger
        if(act==MotionEvent.ACTION_DOWN){removeCallbacks(musicHold);musicHeld=false;float[] s=listOpen?null:musicAt(e.getX(),e.getY());PitRenderer r=renderers.get(ClusterPicker.MUSIC);
            musicDir=s==null||r==null?0:r.musicHoldDir(s[0],s[1]);if(musicDir!=0)postDelayed(musicHold,450);}
        else if(!touching){removeCallbacks(musicHold);musicDir=0;}
        if(barHide&&!hud&&!listOpen){long now=SystemClock.uptimeMillis();   // 상단바 숨기기: the top edge brings the bar, not the page under it
            if(act==MotionEvent.ACTION_DOWN)barPull=!barOn(now)&&e.getY()<safe[1]+28*dp&&!musicKey(e.getX(),e.getY());
            if(barPull){if(act==MotionEvent.ACTION_DOWN||act==MotionEvent.ACTION_UP)barPeek();return true;}
            if(act==MotionEvent.ACTION_DOWN&&barOn(now)&&e.getY()<barPx)barPeek();}   // a touch on it: 3 s more
        if(listOpen&&listEdit&&dragTouch(e))return true;
        if(ovEdit&&ovTouch(e))return true;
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
                if(gearHit(x,y)){a.tileMenu();return true;}   // 칸 표시: 최고값 · 모드별 색상
                if(t!=null){a.tileDialog(pg,t,false);return true;}
                if(y>top&&y<top+rows*cellH){int cx=(int)(x/cellW),cy=(int)((y-top)/cellH);
                    Pages.Tile nt=new Pages.Tile();boolean ok=false;
                    for(int[] s:new int[][]{{3,2},{2,2},{2,1},{1,1}})if(Pages.set(ts,nt,cx,cy,s[0],s[1],cols,rows)){ok=true;break;}
                    if(ok){ts.add(nt);a.tileDialog(pg,nt,true);}}
                return true;
            default:return true;
        }
    }
    // ---- 화면 설명 · 이름으로 누르기 (owner 12-18, docs/TEST_SHORTCUTS.md; com.veloster.vehicle.Taps): the bar's ☷ ⚙ (PhoneBar's
    // boxes, what menuAt / gearAt take), ☷'s tiles (PageGrid.hits as drawn, what PageGrid.hit takes), the page. px. Made on request. ----
    com.veloster.vehicle.Taps taps(){
        com.veloster.vehicle.Taps t=new com.veloster.vehicle.Taps();int A=com.veloster.vehicle.Taps.TAP,H=com.veloster.vehicle.Taps.HOLD;
        float w=getWidth(),h=getHeight(),b=bar();long now=SystemClock.uptimeMillis();
        CarEngine.CarState st=state(now);t.values=com.veloster.vehicle.Taps.values(st!=null?st.samples:model().snapshot(now));
        if(barOn(now)){float[] m=com.veloster.vehicle.PhoneBar.menuBox(w,dp,safe[1]),g=com.veloster.vehicle.PhoneBar.gearBox(w,dp,safe[1]);
            if(m!=null)t.add("bar.list",com.veloster.vehicle.PhoneText.tr(editing?"완료":"화면 목록"),listOpen?"open":"",m[0],m[1],m[2],m[3],A);
            if(g!=null)t.add("bar.gear",com.veloster.vehicle.PhoneText.tr("설정"),"",g[0],g[1],g[2],g[3],A);}
        if(listOpen){List<Pages.Page> l=a.list();int n=l.size(),cur=a.peek!=null?-1:a.page();
            for(int i=0;i<PageGrid.count();i++){float[] r=PageGrid.box(i);if(r==null)continue;
                Pages.Page o=i<n?l.get(i):i>n&&i-n-1<others.size()?others.get(i-n-1):null;if(i>n&&o==null)continue;
                t.add(i<n?"page."+i:i==n?"page.add":"other."+(i-n-1),i==n?com.veloster.vehicle.PhoneText.tr("추가"):pageName(o),i==cur?"current":i<n&&o.off?"off":"",r[0],r[1]+b,r[2],r[3]+b,A|H);}
            if(PageGrid.maxScroll>0)t.add("page.scroll",com.veloster.vehicle.PhoneText.tr("화면 목록"),Math.round(listScroll)+" / "+Math.round(PageGrid.maxScroll)+" px (up = further down)",0,b,w,h,com.veloster.vehicle.Taps.SWIPE);   // the tiles past the screen are not drawn: scroll to them
            float[] d=PageGrid.doneBox();if(listEdit&&d!=null)t.add("page.done",com.veloster.vehicle.PhoneText.tr("완료"),"",d[0],d[1]+b,d[2],d[3]+b,A);
            return t;}
        Pages.Page pg=a.current();java.util.List<float[]> ps=cutNow;
        if(pg.type==Pages.DASH&&ps!=null){   // the car screen's own places the phone takes (its taps above), moved onto the pieces as drawn
            com.veloster.vehicle.Taps ct=new com.veloster.vehicle.Taps();
            if(pixel(pg)){PitRenderer.pixelPhone(true,(int)pixAt[3],(int)pixAt[4],(int)pixAt[5],w>h?(int)Math.ceil(safe[0]/(4*pixAt[2])):0,w>h?(int)Math.ceil(safe[2]/(4*pixAt[2])):0);
                try{renderer(pg.screen).taps(ct);}finally{PitRenderer.pixelPhone(false,0,0,0);}
                float k=pixAt[2],x0=pixAt[0],y0=cutTop+pixAt[1]-Pages.HEADER*k;for(com.veloster.vehicle.Taps.El e:ct.list)t.add(e.id,e.label,e.state,x0+e.l*k,y0+e.t*k,x0+e.r*k,y0+e.b*k,A);ct.list.clear();}
            else{room(true);try{renderer(pg.screen).taps(ct);}finally{room(false);}}
            if(pg.screen==ClusterPicker.F1)for(int i=0;i<2;i++){float[] f=PitRenderer.f1Step(false,i>0);ct.add(i>0?"f1.shift.plus":"f1.shift.minus",i>0?"shift rpm +100":"shift rpm −100","",f[0],f[1],f[2],f[3],A);}
            if(pg.screen==ClusterPicker.BOOST){ct.list.clear();t.add("boost.switch","gauge / graph","",w/3,b,2*w/3,h,A);}   // the phone's thirds (lookTap)
            for(com.veloster.vehicle.Taps.El e:ct.list){if(!Pages.TAKES.matcher(e.id).lookingAt())continue;
                for(float[] o:ps)if(o[8]>0&&o[0]>=0&&e.cx()>=o[0]&&e.cx()<=o[0]+o[2]&&e.cy()>=o[1]&&e.cy()<=o[1]+o[3]){
                    float kx=o[6]/o[2],ky=o[7]/o[3];t.add(e.id,e.label,e.state,o[4]+(Math.max(e.l,o[0])-o[0])*kx,cutTop+o[5]+(Math.max(e.t,o[1])-o[1])*ky,
                        o[4]+(Math.min(e.r,o[0]+o[2])-o[0])*kx,cutTop+o[5]+(Math.min(e.b,o[1]+o[3])-o[1])*ky,A);break;}}
            if(PitRenderer.lookKey(pg.screen)!=null&&pg.screen!=ClusterPicker.MAINT&&pg.screen!=ClusterPicker.CIRCUIT&&pg.screen!=ClusterPicker.CASSETTE){t.add("look.prev","previous look","",0,b,w/2,h,A);t.add("look.next","next look","",w/2,b,w,h,A);}}   // lookTap · powerTap: the phone's halves
        {float[] q=report.aiBox;if(onReport()&&q[2]>q[0])t.add("report.ai",com.veloster.vehicle.PhoneText.tr("AI 질문"),"",q[0],q[1]+b,q[2],q[3]+b,A);}
        t.add("body",pageName(),"left = next page, right = previous, hold = menu",0,b,w,h,A|H|com.veloster.vehicle.Taps.SWIPE);
        return t;
    }
    /** A finger on e (px): Taps.gesture through dispatchTouchEvent, the path a real touch takes; then done (the main thread). */
    void touch(com.veloster.vehicle.Taps.El e,String how,final Runnable done){
        final float[][] g=com.veloster.vehicle.Taps.gesture(e,how,1200,getWidth()/3f);
        if(g==null){if(done!=null)done.run();return;}
        final long down=SystemClock.uptimeMillis();
        for(int k=0;k<g.length;k++){final int i=k;postDelayed(new Runnable(){public void run(){
            int act=i==0?MotionEvent.ACTION_DOWN:i==g.length-1?MotionEvent.ACTION_UP:MotionEvent.ACTION_MOVE;
            MotionEvent m=MotionEvent.obtain(down,SystemClock.uptimeMillis(),act,g[i][0],g[i][1],0);dispatchTouchEvent(m);m.recycle();
            if(i==g.length-1&&done!=null)postDelayed(done,300);}},(long)g[k][2]);}
    }
    /** 표준 접근성: the same list as virtual nodes (uiautomator dump, Mobile MCP), a click = press. */
    private com.veloster.vehicle.TapsNodes nodes;
    @Override public android.view.accessibility.AccessibilityNodeProvider getAccessibilityNodeProvider(){
        if(nodes==null)nodes=new com.veloster.vehicle.TapsNodes(this,new com.veloster.vehicle.TapsNodes.Host(){
            private com.veloster.vehicle.Taps last;private long at;
            public com.veloster.vehicle.Taps taps(){long now=SystemClock.uptimeMillis();if(last==null||now-at>500){last=Board.this.taps();at=now;}return last;}
            public void press(com.veloster.vehicle.Taps.El e,String how){touch(e,how,new Runnable(){public void run(){last=null;sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);}});}
            public float sx(){return 1;}
            public float sy(){return 1;}});
        return nodes;
    }
}
