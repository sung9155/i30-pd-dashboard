package com.veloster.vehicle;

/**
 * The header's tab strip between the clock (left) and the list, gear and home buttons: every favourite screen
 * (ClusterPicker.tabs) is a button that PitRenderer draws and
 * VehicleDash hit-tests. PitRenderer measures the labels and feeds the shown screens and their widths each frame
 * (setTabs); a finger drag that starts on the strip (or just below it) scrolls it sideways when they overflow and
 * coasts on after a quick flick (step). The strip brings the current tab into view only when the current screen
 * changes, so a drag can look past it. No Android: host-tested.
 */
public final class HeaderTabs {
    public static final float TOP=7,H=38,GAP=4,DRAG=8,GRAB=52;   // GRAB: a drag may start down to the body's edge
    /** The bar's bottom line (row 51; the bar is 0 to it): the buttons stand in its middle, 7 px above and 6 below (owner
     *  12-22: at TOP 8 the row sat 1.5 px low, and the clock 2 px), and the clock's digits too (HeaderClock.baseline). */
    public static final float LINE=51;
    /** The strip's right edge: STRIP_R, or CHIP_W less while the navigation's next turn rides at its end (PitRenderer's
     *  header chip, 2026-11-30); the tabs scroll as they do when they overflow. */
    public static final float STRIP_R=634,CHIP_W=196;
    /** 후방 보기 (설정 → 화면 옵션, off by default): its button left of the list button; the strip ends REAR_ROOM earlier. */
    public static final float REAR_L=594,REAR_ROOM=48;
    public static boolean rearOn;
    private static float stripR(){return rearOn?STRIP_R-REAR_ROOM:STRIP_R;}
    public static float RIGHT=STRIP_R;
    /** Where the chip begins (END without one); the strip ends there too, or CRUISE_* earlier with the 크루즈 · 차로 mark between
     *  them (mark). The chip and the buttons never move for the mark. */
    public static float CHIP_L=STRIP_R;
    /** 크루즈 · 차로 (owner 12-29): the picture's and the words' room, each one width for every state. */
    public static final float CRUISE_PIC=50,CRUISE_TEXT=76;
    /** Where the strip and the chip end: STRIP_R, or left of the clock when the clock stands before the buttons. */
    public static float END=STRIP_R;
    public static void chip(boolean on){chip(on?CHIP_W:0);}
    /** A chip w wide (0: none): the turn and camera chips are CHIP_W, the weather chip as wide as its number (PitRenderer.wxChipW). */
    public static void chip(float w){RIGHT=CHIP_L=w>0?END-w:END;}
    /** While the list of every screen is open, 묶음 | 내 순서 stands at the strip's end, beside the button that opened it, where the
     *  chip does otherwise (the list's tiles fill the page below). */
    public static final float VIEW_W=84,VIEW_ROOM=2*VIEW_W+8;
    public static final String[] VIEWS={"묶음","내 순서"};
    public static float viewL(int k){return END-(2-k)*VIEW_W;}
    /** 0 묶음, 1 내 순서, -1 neither; the whole height of the bar takes the finger. Only while the list is open. */
    public static int view(float x,float y){return y<0||y>LINE||x<viewL(0)||x>END?-1:x<viewL(1)?0:1;}
    /** On the turn chip (only while it shows). */
    public static boolean onChip(float x,float y){return CHIP_L<END&&x>=CHIP_L&&x<=END&&y>=TOP&&y<=TOP+H;}
    /** The strip's left edge, where the clock's cell (HeaderClock) ends. Not a constant: the cell is wider on the 12-hour
     *  clock and the strip gives way to it. As placed for the 24-hour clock until clockCell says otherwise. */
    public static float LEFT=92;
    /** The clock's cell runs from the bar's left end to the strip; PitRenderer sets its width each frame. */
    public static void clockCell(float width){LEFT=width;END=stripR();HeaderClock.place(0,width);}
    /** The logo's cell at the bar's left end (설정 → 상단 바 로고; the strip began at 120 when it was there): at least this
     *  wide, wider when the "i30 PD" text needs it in the font in use (PitRenderer.logoW; owner 12-10: a wide font's "D"
     *  reached the ◀). The N emblem is a fixed shape: LOGO_W. */
    public static final float LOGO_W=116;
    /** With the logo (logo px wide): the strip from its right end, the clock's cell (this wide) at the strip's right end
     *  before the list button, the turn chip left of the clock. A wider logo pushes the ◀ and the tabs right with it. */
    public static void logoLayout(float clockCell,float logo){LEFT=logo;END=stripR()-clockCell;HeaderClock.place(END,stripR()+4);}
    /** Right of the strip, three buttons GEAR_W wide: the list of every screen, the gear (settings), home (the dashboard
     *  goes behind; it was the 돌아가기 text button). The clock is left of the strip, where the logo was. */
    public static final float LIST_L=642,GEAR_L=690,HOME_L=738,GEAR_W=44;
    private static boolean btn(float l,float x,float y){return x>=l&&x<=l+GEAR_W&&y>=TOP&&y<=TOP+H;}
    public static boolean rear(float x,float y){return rearOn&&btn(REAR_L,x,y);}
    public static boolean list(float x,float y){return btn(LIST_L,x,y);}
    public static boolean gear(float x,float y){return btn(GEAR_L,x,y);}
    public static boolean home(float x,float y){return btn(HOME_L,x,y);}

    private int[] ids=new int[0];     // ClusterPicker screen index per tab, left to right
    private float[] w=new float[0];   // pixel width per tab
    private int current=-1;           // tab index of the current screen, or -1
    private float scroll,startScroll,downX,lastX,speed,flingV;   // speed: finger px/ms; flingV: scroll px/ms while coasting
    private long lastT,flingT;
    private float snappedR=STRIP_R;   // the strip's right edge then: the turn chip coming or going brings it into view again
    private int snapped=-1,snappedAt=-1;   // screen whose tab was last brought into view, and where its tab was then
    private float snappedL=-1,snappedEnd=-1;   // the strip's left edge and the tab's right end in the strip then: another language,
    // font, 12-hour clock or logo moves them (the English "Service" stood clipped to "S" at the strip's end until another screen)
    private boolean tracking,dragging;

    /** The mark's room: taken when there is something to show, given back MARK_HOLD_MS after (a lane line lost for a moment does not
     *  move the tabs), and never changed under a finger or a flick. want: its width now, 0 nothing to show, -1 no room or 끔 (at once). */
    public static final long MARK_HOLD_MS=3000,MARK_TAP_MS=500;
    private float markW,wasR=STRIP_R;private long markGone=-1,markNow,movedAt=Long.MIN_VALUE/2;private boolean markMoved;
    public float mark(float want,long now){
        float was=markW;markNow=now;
        if(want<0){markW=0;markGone=-1;}
        else if(want>0){markGone=-1;if(!tracking&&!moving())markW=want;}
        else if(markW>0){if(markGone<0||now<markGone)markGone=now;if(!tracking&&!moving()&&now-markGone>=MARK_HOLD_MS)markW=0;}
        if(markW!=was)markMoved=true;
        RIGHT=CHIP_L-markW;return markW;
    }
    /** The tabs moved for the mark a moment ago: a finger already on its way would press the wrong one. */
    public boolean justMoved(long now){return now-movedAt>=0&&now-movedAt<MARK_TAP_MS;}

    /** PitRenderer sets the shown screens, their widths and which one is current, each frame. */
    public void setTabs(int[] screenIds,float[] widths,int currentIndex){
        float oldX=current>=0&&current<w.length?xRel(current):0,oldW=current>=0&&current<w.length?w[current]:0,oldS=scroll;
        boolean inView=oldX>=-0.5f&&oldX+oldW<=wasR-LEFT+0.5f;wasR=RIGHT;   // the mark took room: only a current tab that was in view is kept so
        ids=screenIds;w=widths;current=currentIndex;
        scrollTo(scroll);                      // clamp to the new content
        int cur=current>=0&&current<ids.length?ids[current]:-1;
        float end=cur>=0?xRel(current)+scroll+w[current]:-1;
        if(cur>=0&&(cur!=snapped||current!=snappedAt||CHIP_L!=snappedR||markMoved&&inView||LEFT!=snappedL||end!=snappedEnd)){   // a new current screen, or its tab moved (it left the favourites: now last; wider labels; a wider clock): bring it fully into view, once
            snapped=cur;snappedAt=current;snappedR=CHIP_L;snappedL=LEFT;snappedEnd=end;flingV=0;
            float l=xRel(current),r=l+w[current],a=current>0?ARROW:0,b=current<ids.length-1?ARROW:0;   // clear of the arrow that shows when tabs lie past it
            if(l<a)scrollTo(scroll+l-a);else if(r>RIGHT-LEFT-b)scrollTo(scroll+r-(RIGHT-LEFT-b));
        }
        if(markMoved){markMoved=false;if(scroll!=oldS)movedAt=markNow;}
    }
    public int count(){return ids.length;}
    public int screenAt(int i){return i>=0&&i<ids.length?ids[i]:-1;}
    public float width(int i){return i>=0&&i<w.length?w[i]:0;}
    public int current(){return current;}

    private float xRel(int i){float x=-scroll;for(int k=0;k<i&&k<w.length;k++)x+=w[k]+GAP;return x;}
    /** Screen x of a tab's left edge, scroll applied (may lie outside the strip; callers clip). */
    public float x(int i){return LEFT+xRel(i);}
    public float scroll(){return scroll;}
    public float maxScroll(){float t=-GAP;for(float v:w)t+=v+GAP;return Math.max(0,t-(RIGHT-LEFT));}
    public void scrollTo(float v){scroll=Math.max(0,Math.min(maxScroll(),v));}
    public boolean moreLeft(){return scroll>0.5f;}
    public boolean moreRight(){return scroll<maxScroll()-0.5f;}
    /** A strip end with more tabs past it keeps ARROW for its chevron (◀ ▶): the tabs are clipped short of it, and the
     *  current tab is brought into view clear of it (owner 12-10: the ◀ sat on the current tab with the logo on). */
    public static final float ARROW=14;
    /** Where the tabs show: the strip less the arrows' zones. */
    public float visL(){return LEFT+(moreLeft()?ARROW:0);}
    public float visR(){return RIGHT-(moreRight()?ARROW:0);}

    /** Whether tab i is drawn (and taken): wholly between the arrows, the current tab, or any while the strip moves. A tab cut
     *  by the strip's end showed half a word (12-17 emulator: "클래", "게이" beside the guidance chip); at rest it is left out
     *  and the arrow says there is more. */
    public boolean shown(int i){
        if(i<0||i>=w.length)return false;
        if(i==current||moving())return true;
        float l=x(i);return l>=visL()-0.5f&&l+w[i]<=visR()+0.5f;
    }
    /** A drag or a flick under way: the tabs slide in and out whole, cut at the ends, until it stops. */
    public boolean moving(){return dragging||flingV!=0;}
    /** Tab under the point, or -1; only the part of a tab visible inside the strip counts (not under an arrow). */
    public int hit(float x,float y){
        if(!inStrip(x,y)||x<visL()||x>visR())return -1;
        for(int i=0;i<ids.length;i++){float l=x(i);if(x>=l&&x<=l+w[i])return shown(i)?i:-1;}
        return -1;
    }
    public boolean onStrip(float x,float y){return inStrip(x,y);}
    private static boolean inStrip(float x,float y){return x>=LEFT&&x<=RIGHT&&y>=TOP&&y<=TOP+H;}

    public void down(float x,float y){tracking=x>=LEFT&&x<=RIGHT&&y>=0&&y<=GRAB;dragging=false;downX=lastX=x;startScroll=scroll;speed=flingV=0;lastT=0;}
    public boolean move(float x,float y){return move(x,y,0);}
    /** True while this gesture is scrolling the strip; it becomes a drag once it moves DRAG sideways. t: event time, ms. */
    public boolean move(float x,float y,long t){
        if(!tracking)return false;
        if(!dragging&&Math.abs(x-downX)>=DRAG)dragging=true;
        if(dragging)scrollTo(startScroll-(x-downX));
        if(t>lastT&&lastT>0)speed=0.5f*speed+0.5f*(x-lastX)/(t-lastT);
        lastX=x;lastT=t;
        return dragging;
    }
    public boolean up(){return up(0);}
    /** Whether the gesture that just ended was a drag (then it is not a tap). A flick still moving at t coasts on. */
    public boolean up(long t){
        boolean was=dragging;
        if(was&&t>0&&t-lastT<80&&Math.abs(speed)>0.2f){flingV=-Math.max(-3,Math.min(3,speed));flingT=t;}
        tracking=dragging=false;return was;
    }
    /** Advance a flick's coast to time now (ms); true while it still moves. */
    public boolean step(long now){
        if(flingV==0)return false;
        long dt=Math.max(0,now-flingT);flingT=now;
        float before=scroll;scrollTo(scroll+flingV*dt);
        flingV*=(float)Math.pow(0.996,dt);   // ponytail: fixed friction, about 250 px per px/ms of flick
        if(Math.abs(flingV)<0.05f||(dt>0&&scroll==before))flingV=0;
        return flingV!=0;
    }
    public boolean flinging(){return flingV!=0;}
}
