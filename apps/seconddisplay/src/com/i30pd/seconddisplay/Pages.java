package com.i30pd.seconddisplay;

import com.veloster.vehicle.ClusterPicker;
import com.veloster.vehicle.SettingsBackup;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The phone's pages, one list in two sets: landscape and portrait (owner 2026-12-10: the order, 켬 · 끔, adding and
 *  deleting are shared, align / twin; each set keeps its own placement, and its own page on show when the phone turns).
 *  A page is a dashboard screen (ClusterPicker number, drawn by PitRenderer), (FLOAT: a floating shape, and "game": the
 *  phone's games, no longer offered: dropped when read), or
 *  tiles on a grid: landscape 12 x 6 cells, portrait 6 x 12. A tile is a number, a bar, a graph over the last minute or
 *  the gear; one tile drawer serves both sets, only the placement differs. Saved, exported and imported as JSON.
 *  Plain Java: host-tested. */
public final class Pages {
    public static final int DASH=0,FLOAT=1,FREE=2,PHONE=3;
    /** PhonePage.REPORT (kept here too: this class runs in the host tests without the drawing). */
    public static final int REPORT=3,TELEMETRY=4,HUD=5,HUD_CRUISE=6;   // PHONE: 주행 · 성능 · 상태 · 리포트 · 텔레메트리 · HUD 주행 · HUD 크루징 (PhonePage), screen = which
    public static final int LAND_COLS=12,LAND_ROWS=6,PORT_COLS=6,PORT_ROWS=12;
    public static int cols(boolean portrait){return portrait?PORT_COLS:LAND_COLS;}
    public static int rows(boolean portrait){return portrait?PORT_ROWS:LAND_ROWS;}
    /** Tile kinds. */
    public static final int NUM=0,BAR=1,GRAPH=2,GEAR=3,RING=4,ARC=5,VBAR=6;
    /** RING · ARC · VBAR (owner 12-11): the bar's shapes. An older app reads them as numbers (index -1 → NUM). */
    public static final String[] KINDS={"num","bar","graph","gear","ring","arc","vbar"},KIND_NAMES={"숫자","막대","그래프 (1분)","단수","원형 게이지","반원 게이지","세로 막대"};
    /** Kinds with a scale (최소 · 최대): the bar and its shapes, the graph. */
    public static boolean scaled(int kind){return kind==BAR||kind==GRAPH||kind>=RING;}

    public static final class Tile {
        /** The value's label in the outlet (Telemetry.LABELS, or a newer head unit's); GEAR ignores it. */
        public String key="",name="";public int kind=NUM,x,y,w=3,h=2;
        /** Warn at or over hi, at or under lo (NaN: none); sound: beep when it starts, loop: and on while it is over (TileAlarm). */
        public double hi=Double.NaN,lo=Double.NaN;public boolean sound=true,loop;
        /** A bar's or graph's scale (NaN: the value's usual range, range()). */
        public double min=Double.NaN,max=Double.NaN;
        /** 1 over hi, -1 under lo, 0 fine or no value. */
        public int warn(Double v){if(v==null||v.isNaN())return 0;if(!Double.isNaN(hi)&&v>=hi)return 1;if(!Double.isNaN(lo)&&v<=lo)return -1;return 0;}
        public String title(){return name!=null&&!name.isEmpty()?name:kind==GEAR?"단수":key.equals(SOC)?com.veloster.vehicle.Telemetry.name(com.veloster.vehicle.Telemetry.BAT_SOC):key;}
        public double[] scale(){double[] r=range(key);return new double[]{Double.isNaN(min)?r[0]:min,Double.isNaN(max)?r[1]:max};}
    }
    private static final String SOC=com.veloster.vehicle.Telemetry.LABELS[com.veloster.vehicle.Telemetry.BAT_SOC];
    /** A bar's usual range for a value. */
    public static double[] range(String key){
        if(key.equals("엔진 회전수"))return new double[]{0,7000};
        if(key.equals("차량 속도"))return new double[]{0,240};
        if(key.startsWith("부스트"))return new double[]{-1,2};
        if(key.equals("브레이크 압력"))return new double[]{0,80};
        if(key.equals("횡가속")||key.equals("종가속"))return new double[]{-1.2,1.2};
        if(key.equals("배터리 온도"))return new double[]{-20,60};
        if(key.equals("배터리 전류"))return new double[]{-50,50};
        if(key.contains("온도")||key.startsWith("유온"))return new double[]{0,150};
        if(key.equals("배터리 전압"))return new double[]{10,16};
        if(key.endsWith("축 회전수"))return new double[]{0,7000};
        if(key.equals("경사")){int s=com.veloster.vehicle.Telemetry.gradeUnit==1?8:15;return new double[]{-s,s};}   // Tiles.GRADE_SPAN
        if(key.endsWith("슬립"))return new double[]{-500,500};
        return new double[]{0,100};
    }
    public static final class Page {
        public int type=DASH,screen=8,shape=1;public String name="";
        /** 끔 (☷ 편집, owner 2026-12-10): kept in the list, dimmed, skipped by the page turns (step). Not part of key(). */
        public boolean off;
        public List<Tile> tiles=new ArrayList<Tile>();
        /** A 계기판 page in its own placement (null: the whole car screen, WHOLE). Rows top to bottom, each
         *  {share of the width, x,y,w,h, x,y,w,h, ...}: pieces of the car screen (800 x 480 units, the same PitRenderer
         *  drawing) side by side filling that share. Only the placement is the phone's; the drawing is the dashboard's. */
        public float[][] rows;
        /** 게이지 · 그래프 (cards): each card's value (a Telemetry index; -1: its place's default, gaugeDefault / graphDefault)
         *  and a gauge's look (0 원형, 1 막대, 2 숫자; -1: the first row round, the rest numbers), 촘촘히 (more, smaller gauges),
         *  the graphs' window (ms: 1분 or 5분). Edited on the phone (hold a card); the car's own picks stay the car's. */
        public final int[] vals=new int[MAX_GAUGES],looks=new int[MAX_GAUGES];public boolean dense;public int window=60000;
        {java.util.Arrays.fill(vals,-1);java.util.Arrays.fill(looks,-1);}
    }
    // ---- 게이지 · 그래프 (owner 2026-12-09): the dashboard's own cards on a grid made for the phone's shape, so both sets fill
    // the screen: the card keeps its shape and its text size, a wider or taller phone gets more cards (never wider ones) ----
    public static final int MAX_GAUGES=24,MAX_GRAPHS=8;
    /** A gauge card with its gap, a graph card with its gap (GaugeRenderer.CARD_W x CARD_H + 10 x 8, GraphRenderer.CARD_H + 6), car px. */
    public static final float GAUGE_W=262,GAUGE_H=198,GRAPH_H=130;
    /** Cards share the 계기판 type: the page is the dashboard's 게이지 or 그래프 screen. */
    public static boolean cards(Page p){return p.type==DASH&&(p.screen==ClusterPicker.GAUGES||p.screen==ClusterPicker.GRAPHS);}
    // 폰 화면 전환 효과 (owner 12-18): the car's entrance (PitRenderer.enter) on arriving at another car screen, as on the car
    /** The car screen the renderer draws for page p, or -1 (the phone's own pages, 게이지 · 그래프's cards). */
    public static int carScreen(Page p){return p.type==DASH&&!cards(p)?p.screen:-1;}
    /** Not one shown yet: the app's start (the opening sweep, no entrance, as the car's start). */
    public static final int NONE_YET=-2;
    /** The screen whose entrance starts when p shows after shown, or -1: the same screen again (a turn, a setting, a
     *  second call for one swipe), the start, or no car screen. */
    public static int arrives(int shown,Page p){int s=carScreen(p);return shown==NONE_YET||s<0||s==shown?-1:s;}
    /** 게이지's grid for a w x h px area at density d: {columns, rows}, the one whose cards (shape kept) cover most of the
     *  area among those with a card GAUGE_DP wide (크게 150-340 dp, 촘촘히 113-170 dp: its smallest text stays 4.5 dp) and
     *  MAX_GAUGES at most; of two that cover the same, the one with fewer, larger cards. */
    public static int[] gaugeGrid(float w,float h,float d,boolean dense){
        float lo=GAUGE_DP[dense?2:0]*d,hi=GAUGE_DP[dense?3:1]*d,bf=-1,bany=-1;int bc=1,br=1,ac=1,ar=1;
        for(int c=1;c<=8;c++){float s=w/c/GAUGE_W;int r0=Math.max(1,(int)(h/(GAUGE_H*s)));
            for(int r=r0;r<=r0+1;r++){if(c*r>MAX_GAUGES)continue;
                float k=Math.min(w/c/GAUGE_W,h/r/GAUGE_H),f=c*r*k*k,cw=(GAUGE_W-10)*k;
                if(f>bany*1.001f){bany=f;ac=c;ar=r;}
                if(cw>=lo&&cw<=hi&&f>bf*1.001f){bf=f;bc=c;br=r;}}}
        return bf<0?new int[]{ac,ar}:new int[]{bc,br};   // a shape no size fits (a watch, a wall): the fullest grid
    }
    static final float[] GAUGE_DP={150,340,113.4f,170};
    /** 그래프's cards for an area h px tall on a phone whose short side is shortPx (bar included): a card is as tall as on the
     *  car's screen scaled to that short side (480 units), so a landscape 16:9 phone shows the car's three and a portrait one six. */
    public static int graphRows(float h,float shortPx){return Math.max(1,Math.min(MAX_GRAPHS,Math.round(h/(GRAPH_H*shortPx/480))));}
    private static final int[] GAUGE_CAR={0,7,9,com.veloster.vehicle.Telemetry.INTAKE,2,10,11,12,com.veloster.vehicle.Telemetry.POWER,com.veloster.vehicle.Telemetry.TORQUE,com.veloster.vehicle.Telemetry.BOOST,com.veloster.vehicle.Telemetry.STEERING};   // GaugeLayout's defaults
    private static final int[] GRAPH_CAR={1,2,com.veloster.vehicle.Telemetry.STEERING,0,7,9,10,com.veloster.vehicle.Telemetry.BOOST};   // GraphLayout's three, then the driving values
    private static int[] gaugeAll;
    /** The value a gauge place shows until one is picked: the dashboard's twelve, then SPARE's (what it lacks). */
    public static int gaugeDefault(int i){
        if(gaugeAll==null){int[] g=java.util.Arrays.copyOf(GAUGE_CAR,MAX_GAUGES);int n=GAUGE_CAR.length;
            for(int s:SPARE){if(n==g.length)break;boolean in=com.veloster.vehicle.Telemetry.noSource(s);for(int k=0;k<n;k++)in|=g[k]==s;if(!in)g[n++]=s;}
            gaugeAll=g;}
        return gaugeAll[Math.max(0,Math.min(MAX_GAUGES-1,i))];
    }
    public static int graphDefault(int i){return GRAPH_CAR[Math.max(0,Math.min(GRAPH_CAR.length-1,i))];}
    /** A card's value and a gauge's look as drawn (cols: the grid's columns, for the default look). */
    public static int cardValue(Page p,int i){int v=i<p.vals.length?p.vals[i]:-1;return v>=0?v:p.screen==ClusterPicker.GRAPHS?graphDefault(i):gaugeDefault(i);}
    public static int cardLook(Page p,int i,int cols){int v=i<p.looks.length?p.looks[i]:-1;return v>=0?v:i<cols?0:2;}
    /** A saved value's label as a Telemetry index (-1 none): slot 82's key from before is the oil slot 1. */
    static int valueOf(String s){return com.veloster.vehicle.Telemetry.OIL_ECU_KEY_V1.equals(s)?1:java.util.Arrays.asList(com.veloster.vehicle.Telemetry.LABELS).indexOf(s);}
    /** A picked value: a Telemetry index the cards can show, else -1 (the default). */
    public static int validValue(int s){s=com.veloster.vehicle.Telemetry.pick(s);return s>=0&&s<com.veloster.vehicle.Telemetry.LABELS.length&&!com.veloster.vehicle.Telemetry.noSource(s)?s:-1;}
    /** The car screen under its header (y 52 on: the header's tabs, clock and buttons are the car's, the phone has its own
     *  상단바), one piece: what a page without its own placement shows. Until 0.34 it was the screen from y 0, and every such
     *  page (람다, RPM, ☷'s 다른 화면) showed the car's header under the phone's (owner 2026-12-09). */
    public static final float HEADER=52;
    public static final float[][] WHOLE={{1,0,HEADER,800,480-HEADER}};
    /** 네온 드라이브 (its own renderer, PhoneNeon): no car header, its clock and date at the top, so the screen from y 0. */
    static final float[][] FULL={{1,0,0,800,480}};
    /** How a placement fills a w x h screen of any shape, nothing stretched on one axis: {src x,y,w,h, dst x,y,w,h, piece}.
     *  Rows grow (a row narrower than the width widens first) or shrink together to the height; what is left goes into even
     *  gaps, between rows and between a row's pieces. Fills come first (piece 0): the screen's background corner under all,
     *  then each row's band from the car screen's own left edge at its first piece's height (the header's or the page's
     *  background), pieces top-aligned,
     *  so no strip is left empty; the pieces (1) go over them. */
    /** 상단바 height in dp (PhoneBar, fixed above every page): the car header's 52 of 480 of the short side, at least a thumb's 48, at most 64. */
    public static float barDp(float shortDp){return Math.max(48,Math.min(64,shortDp*52/480));}
    public static List<float[]> cut(float[][] rows,float w,float h){return cut(rows,w,h,Float.MAX_VALUE,null);}
    /** As cut(rows, w, h) with Board's spare tiles: a row's pieces sit at the left, and the width left over goes to one band at
     *  the right when at least spare px (Board fills it with value tiles, spare()); narrower, the pieces widen to the edge
     *  instead (owner 2026-12-08: the cells together at one side, tiles only at the right, never narrow tiles on both sides).
     *  tile {w, h}: the spare tile, car px (tileSize); a row too short for one spare wide widens its cells too. */
    public static List<float[]> cut(float[][] rows,float w,float h,float spare,float[] tile){
        if(rows==null)rows=WHOLE;
        int n=rows.length;float[] sw=new float[n],sh=new float[n],y0=new float[n],y1=new float[n],k=new float[n];
        for(int r=0;r<n;r++){for(int i=1;i+3<rows[r].length;i+=4){sw[r]+=rows[r][i+2];sh[r]=Math.max(sh[r],rows[r][i+3]);y1[r]=Math.max(y1[r],rows[r][i+1]+rows[r][i+3]);}if(rows[r].length>4)y0[r]=rows[r][2];}
        float t=1,tmax=1;for(int r=0;r<n;r++)if(rows[r][0]>0)tmax=Math.max(tmax,1/rows[r][0]);
        float tall=tall(rows,sw,sh,w,1,k);
        if(tall>h){for(int r=0;r<n;r++)k[r]*=h/tall;}
        else if(tall(rows,sw,sh,w,tmax,k)<=h)t=tmax;
        else{float lo=1,hi=tmax;for(int i=0;i<30;i++){t=(lo+hi)/2;if(tall(rows,sw,sh,w,t,k)>h)hi=t;else lo=t;}t=lo;tall(rows,sw,sh,w,t,k);}
        float used0=0;for(int r=0;r<n;r++)if(sw[r]>0)used0+=sh[r]*k[r];
        if(spare<Float.MAX_VALUE)noStretch(sw,sh,k,w,h,spare,tile);
        float used=0;int live=0;for(int r=0;r<n;r++)if(sw[r]>0){used+=sh[r]*k[r];live++;}
        float side=side(spare,w,h);
        boolean top=spare<Float.MAX_VALUE&&live==1&&h-used>=below(spare,w,h);   // one row (a page without its own placement): at the top, the height left below for tiles (spare()); too little for them: centred
        float gap=live>1?Math.max(0,h-used0)/(live-1):0,y=live>1||top?0:Math.max(0,h-used)/2;
        List<float[]> out=new ArrayList<float[]>(),pieces=new ArrayList<float[]>();
        out.add(new float[]{799,479,1,1,0,0,w,h,0});
        float[] ry=new float[n];for(int r=0;r<n;r++){if(sw[r]<=0)continue;ry[r]=y;y+=sh[r]*k[r]+gap;}
        float topY=0;   // each row's band also covers half the gap to its neighbours (a tall phone: no dark strip between rows)
        for(int r=0;r<n;r++){if(sw[r]<=0)continue;float[] row=rows[r];int m=(row.length-1)/4;
            float rh=sh[r]*k[r],left=w-sw[r]*k[r],x=m>1?0:left/2,gx=m>1?left/(m-1):0;y=ry[r];
            if(spare<Float.MAX_VALUE){x=left>0&&left<side?left/2:0;gx=0;}   // left, the band at the right (spare()); too little for it: centred
            int nx=r+1;while(nx<n&&sw[nx]<=0)nx++;float bot=nx<n?(y+rh+ry[nx])/2:top?y+rh:Math.max(h,y+rh);
            float st=Math.max(Math.min(y0[r],HEADER),y0[r]+sh[r]*(topY-y)/rh),sb=Math.min(Math.max(480,y1[r]),y0[r]+sh[r]*(bot-y)/rh);   // inside the car screen (or its own taller drawing, tall()): the column stretched where it would run past
            if(w>h){out.add(new float[]{row[1],st,1,Math.max(1,sb-st),0,topY,w/2,bot-topY,0});out.add(new float[]{row[4*m-3]+row[4*m-1]-1,st,1,Math.max(1,sb-st),w/2,topY,w-w/2,bot-topY,0});}   // its own two edges
            else out.add(new float[]{0,st,1,Math.max(1,sb-st),0,topY,w,bot-topY,0});topY=bot;
            for(int i=1;i+3<row.length;i+=4){pieces.add(new float[]{row[i],row[i+1],row[i+2],row[i+3],x,y,row[i+2]*k[r],row[i+3]*k[r],1});x+=row[i+2]*k[r]+gx;}}
        out.addAll(pieces);
        return out;
    }
    /** The least width left beside a row, and height left under one row, that takes spare tiles (owner 12-24: the page as large
     *  as it goes first, never made smaller for a column of tiles). Lying down a sixth of the area must be over: less stays
     *  round the page, centred. */
    private static final float ROUND=.16f;
    static float side(float spare,float w,float h){return w>h?Math.max(spare,ROUND*w):spare;}
    static float below(float spare,float w,float h){return w>h?Math.max(spare,ROUND*h):spare;}
    /** Rows of a placement with spare tiles, none stretched on one axis (owner 12-15: the dials came out as ovals when a side
     *  too narrow for a tile widened the cells, a 16:9 phone's landscape by 8 %). A strip (a header, a bottom line: too short
     *  for a tile) of another width than its rows widens to the edge at its own shape, the taller rows giving it the height. */
    private static void noStretch(float[] sw,float[] sh,float[] k,float w,float h,float spare,float[] tile){
        int n=sw.length;
        float e=-1;boolean one=true;for(int r=0;r<n;r++){if(sw[r]<=0)continue;float x=sw[r]*k[r];if(e<0)e=x;else one&=Math.abs(x-e)<1;}
        if(one)return;
        boolean[] strip=new boolean[n];float hs=0,ho=0;
        if(tile[0]+SPARE_GAP>11*SPARE_MIN_DP/6f)tile=tileSize(-1);   // a band this narrow takes SpareCell's card, not the layout's wide tile (spareLayout): a header that fits a 258 x 38 tile but not the card left a 23 dp band of 2.5 dp text (16:9 세로, 상단바 숨김)
        for(int r=0;r<n;r++){if(sw[r]<=0)continue;float rh=sh[r]*k[r];
            strip[r]=rh<(tile[1]+SPARE_GAP)*k[r]*0.75f||tile[0]*rh/(tile[1]+SPARE_GAP)<spare;
            if(strip[r]){if(w-sw[r]*k[r]>0.5f)k[r]=w/sw[r];hs+=sh[r]*k[r];}else ho+=sh[r]*k[r];}
        if(hs+ho>h){float f=ho>0?Math.max(0,h-hs)/ho:h/hs;for(int r=0;r<n;r++)if(ho==0||!strip[r])k[r]*=f;}   // only strips: all shrink, centred
    }
    /** The side bands a placement leaves (a row narrower than the screen, or a gap inside a row), each {x, y, w, h, scale} in
     *  screen px (scale: the row's pieces' px per car px), at least minW wide: Board puts extra value tiles there (SPARE). */
    public static List<float[]> spare(List<float[]> cut,float w,float minW){
        float hh=cut.get(0)[7],minH=below(minW,w,hh);minW=side(minW,w,hh);
        java.util.TreeMap<Float,List<float[]>> rows=new java.util.TreeMap<Float,List<float[]>>();
        for(float[] o:cut){if(o[8]==0)continue;List<float[]> r=rows.get(o[5]);if(r==null)rows.put(o[5],r=new ArrayList<float[]>());r.add(o);}
        List<float[]> out=new ArrayList<float[]>();float[] last=null;
        for(Map.Entry<Float,List<float[]>> e:rows.entrySet()){List<float[]> r=e.getValue();float y=e.getKey(),h=0,x=0;
            java.util.Collections.sort(r,new java.util.Comparator<float[]>(){public int compare(float[] p,float[] q){return Float.compare(p[4],q[4]);}});
            float sc=0;for(float[] o:r){h=Math.max(h,o[7]);sc=Math.max(sc,o[7]/o[3]);}
            for(float[] o:r){if(o[4]-x>=minW)out.add(new float[]{x,y,o[4]-x,h,sc});x=o[4]+o[6];}
            if(w-x<minW)last=null;
            else if(last!=null&&Math.abs(last[0]-x)<1){last[3]=y+h-last[1];last[4]=Math.max(last[4],sc);}   // rows ending at one x: one column of tiles down them (a header strip too short for its own)
            else out.add(last=new float[]{x,y,w-x,h,sc});}
        float h=cut.get(0)[7],b=0,sc=1;for(float[] o:cut)if(o[8]!=0){b=Math.max(b,o[5]+o[7]);sc=o[7]/o[3];}
        if(rows.size()==1&&h-b>=minH&&cut.get(cut.size()-1)[5]<1)out.add(new float[]{0,b,w,h-b,sc});   // a one-row page at the top: the height below
        return out;
    }
    /** What the spare bands show, in order, a layout's own values skipped: values the dashboard screens mostly leave out. */
    public static final int[] SPARE={1,com.veloster.vehicle.Telemetry.AMBIENT,com.veloster.vehicle.Telemetry.ENGINE_LOAD,
        com.veloster.vehicle.Telemetry.FUEL_LEVEL,com.veloster.vehicle.Telemetry.BAT_VOLTAGE,com.veloster.vehicle.Telemetry.CAT_TEMP,com.veloster.vehicle.Telemetry.YAW,
        com.veloster.vehicle.Telemetry.FUEL_RATE,com.veloster.vehicle.Telemetry.RANGE,com.veloster.vehicle.Telemetry.AVG_FUEL,com.veloster.vehicle.Telemetry.THROTTLE_POS,
        com.veloster.vehicle.Telemetry.INTAKE,2,com.veloster.vehicle.Telemetry.BOOST,com.veloster.vehicle.Telemetry.SPARK,
        com.veloster.vehicle.Telemetry.ODOMETER,com.veloster.vehicle.Telemetry.STEERING_SPEED,com.veloster.vehicle.Telemetry.STEERING,11,12,
        0,7,9,10,com.veloster.vehicle.Telemetry.POWER,com.veloster.vehicle.Telemetry.TORQUE,18,19,20,21,3,4,5,6,com.veloster.vehicle.Telemetry.STEER_TORQUE,com.veloster.vehicle.Telemetry.ABS_LOAD};   // more than a band takes: what a page shows is skipped
    /** The narrowest band that takes spare tiles, dp: a tile narrower is hard to read; a narrower leftover widens the row's cells. */
    public static final float SPARE_MIN_DP=88;
    /** The narrowest spare tile, dp (the fill audit fails one under 80). */
    public static final float TILE_MIN_DP=84;
    /** Values a screen already shows outside its tiles: the spare tiles leave them out. */
    public static boolean shown(int screen,int sig){
        int[] l;
        if(screen==0){for(int i=0;i<ov.count();i++)if(ov.signalAt(i)==sig)return true;return false;}
        else if(screen==ClusterPicker.F1)l=new int[]{0,7,2,com.veloster.vehicle.Telemetry.INTAKE};
        else if(screen==ClusterPicker.NEON_DRIVE)l=new int[]{7,9,10,com.veloster.vehicle.Telemetry.STEERING};   // its HUD
        else if(screen==ClusterPicker.TRAIN)l=new int[]{0,7,com.veloster.vehicle.Telemetry.BOOST,com.veloster.vehicle.Telemetry.SPARK,com.veloster.vehicle.Telemetry.INTAKE,
            com.veloster.vehicle.Telemetry.ENGINE_LOAD,com.veloster.vehicle.Telemetry.THROTTLE_POS,com.veloster.vehicle.Telemetry.CLUTCH_ODD,com.veloster.vehicle.Telemetry.CLUTCH_EVEN,8};   // boost panel, the gear, the table's head
        else if(screen==ClusterPicker.BOOST)l=new int[]{0,8,com.veloster.vehicle.Telemetry.BOOST,com.veloster.vehicle.Telemetry.THROTTLE_POS,com.veloster.vehicle.Telemetry.INTAKE};   // 부스트: the dial or graph and its column
        else if(screen==7)l=new int[]{0,7,8,11,12,com.veloster.vehicle.Telemetry.BOOST,com.veloster.vehicle.Telemetry.POWER};   // 쇼
        else if(screen==19)l=new int[]{0,1,2,7,8,com.veloster.vehicle.Telemetry.OIL_ECU,com.veloster.vehicle.Telemetry.ENGINE_LOAD,com.veloster.vehicle.Telemetry.FUEL_RATE,com.veloster.vehicle.Telemetry.BOOST,com.veloster.vehicle.Telemetry.SPARK,
            com.veloster.vehicle.Telemetry.TORQUE,com.veloster.vehicle.Telemetry.INTAKE,com.veloster.vehicle.Telemetry.BAT_VOLTAGE,com.veloster.vehicle.Telemetry.RANGE,com.veloster.vehicle.Telemetry.ODOMETER};   // 엔진: its dials, cells and lines
        else if(screen==21)l=new int[]{0,2,7,8,11,12,com.veloster.vehicle.Telemetry.BOOST,com.veloster.vehicle.Telemetry.RANGE};   // 워프
        else if(screen==ClusterPicker.TRIPLE){final int l3=com.veloster.vehicle.Tiles.TRIPLE;com.veloster.vehicle.VehicleProfile p=com.veloster.vehicle.VehicleProfile.PETROL_DCT;
            com.veloster.vehicle.CarEngine.CarState st=com.veloster.vehicle.CarEngine.state;if(st!=null&&st.profile!=null)p=st.profile;
            for(int i=0;i<3;i++){int s=com.veloster.vehicle.Tiles.signal(l3,i,p);if(s==sig||s==com.veloster.vehicle.Tiles.CLUTCH&&(sig==com.veloster.vehicle.Telemetry.CLUTCH_ODD||sig==com.veloster.vehicle.Telemetry.CLUTCH_EVEN))return true;}return false;}   // 트리플 게이지: its three dials as picked
        else if(screen==ClusterPicker.APEX)l=new int[]{0,7,8,9,10,11,12,1,2,18,19,20,21,13,17,15,16,14,26,com.veloster.vehicle.Telemetry.INTAKE,70,71,72,73,
            com.veloster.vehicle.Telemetry.BAT_SOC,com.veloster.vehicle.Telemetry.BAT_CURRENT,com.veloster.vehicle.Telemetry.BAT_TEMP};   // N 에이펙스: the dial and every tab's values
        else if(tileLayout(screen)==com.veloster.vehicle.Tiles.RACE)l=new int[]{com.veloster.vehicle.Telemetry.BAT_VOLTAGE,com.veloster.vehicle.Telemetry.RANGE,com.veloster.vehicle.Telemetry.AVG_FUEL,
            com.veloster.vehicle.Telemetry.ODOMETER,com.veloster.vehicle.Telemetry.BOOST,com.veloster.vehicle.Telemetry.FUEL_RATE,0,7,
            com.veloster.vehicle.Telemetry.STEERING,com.veloster.vehicle.Telemetry.STEERING_SPEED,com.veloster.vehicle.Telemetry.STEER_TORQUE,11,12,9,10,18,19,20,21};   // the bottom line, the boost, accel, brake, steer, G and TPMS cells
        else if(tileLayout(screen)==com.veloster.vehicle.Tiles.CLASSIC)l=new int[]{com.veloster.vehicle.Telemetry.BAT_VOLTAGE,com.veloster.vehicle.Telemetry.FUEL_RATE,com.veloster.vehicle.Telemetry.AVG_FUEL,
            com.veloster.vehicle.Telemetry.RANGE,com.veloster.vehicle.Telemetry.ODOMETER,0,7};   // the bottom line
        else return false;
        for(int x:l)if(x==sig)return true;return false;
    }
    /** The Tiles layout a screen's spare tiles copy (its renderer draws them, Board), or -1: SpareCell (전체 조망's card). */
    public static int tileLayout(int screen){
        if(screen==ClusterPicker.F1)return com.veloster.vehicle.Tiles.F1;
        if(screen<=ClusterPicker.F1)return -1;
        switch(ClusterPicker.page(screen)){case 2:return com.veloster.vehicle.Tiles.RACE;case 5:return com.veloster.vehicle.Tiles.CLASSIC;case 6:return com.veloster.vehicle.Tiles.RETRO;default:return -1;}   // PitRenderer.PAGE_RACE, _CLASSIC, _RETRO
    }
    /** A spare tile's size on the car's screen, px: the layout's own tile, or SpareCell's card. */
    public static float[] tileSize(int layout){
        if(layout<0)return new float[]{CARD_W,CARD_H};
        float[] r=com.veloster.vehicle.Tiles.RECTS[layout][0];return new float[]{r[2]-r[0],r[3]-r[1]};
    }
    /** The tiles a spare band {x, y, w, h, scale} takes, {x, y, scale} each (a tile is tw x th car px at scale): as many columns and
     *  rows as come nearest the row's own scale (the page's cells' size); one uniform scale fills the band's width or height,
     *  the rest spread as even gaps. Never squashed: the tile keeps its shape. */
    public static List<float[]> spareGrid(float[] band,float tw,float th,float minW){return spareGrid(band,tw,th,minW,false);}
    /** more: SpareCell's cards (their text keeps its least size, a layout tile's would shrink), a card near twice the
     *  narrowest takes one column more, more rows down the band (12-17: K88's F1 band, 4 cards 156 dp wide -> 18 at 78). */
    public static List<float[]> spareGrid(float[] band,float tw,float th,float minW,boolean more){
        float g=SPARE_GAP,cw=tw+g,ch=th+g;int cols=Math.max(1,Math.min(Math.round(band[2]/(cw*band[4])),(int)(band[2]*tw/(cw*minW))));float s=band[2]/(cols*cw);   // about the row's own size, none narrower than minW px
        if(more&&tw*s>1.8f*minW&&band[2]/((cols+1)*cw)*tw>=minW*0.85f)s=band[2]/(++cols*cw);
        int rows=Math.max(1,Math.round(band[3]/(ch*s)));if(band[3]/(rows*ch)*tw<minW*0.85f)rows=Math.max(1,(int)(band[3]/(ch*s)));s=Math.min(s,band[3]/(rows*ch));   // a row fewer when one more makes them too narrow (a column just wide enough, noStretch)
        float px=band[2]/cols,py=band[3]/rows;List<float[]> out=new ArrayList<float[]>();
        for(int j=0;j<rows;j++)for(int i=0;i<cols;i++)out.add(new float[]{band[0]+i*px+(px-tw*s)/2,band[1]+j*py+(py-th*s)/2,s});
        return out;
    }
    // ---- 퍼포먼스 · 기록 (owner 12-23) · 쇼 (12-24): the values beside or under them are more of the page's own faces (PlateKit), level with them ----
    public static boolean faced(int screen){return screen==4||screen==6||screen==7;}
    /** What a side band with room for 게이지's cards shows (dial()), DIALS of them at most, a page's own values skipped; a narrower one takes value cards (SPARE). */
    public static final int[] SIDE={com.veloster.vehicle.Telemetry.BOOST,com.veloster.vehicle.Telemetry.CAT_TEMP,com.veloster.vehicle.Telemetry.POWER,com.veloster.vehicle.Telemetry.TORQUE,com.veloster.vehicle.Telemetry.INTAKE,2};
    private static final int DIALS=4;
    /** The faces the bands (spare()) take, {x, y, w, h, px per car px} each: all 게이지's cards when each is about as wide as 게이지's own, else value cards. */
    public static List<float[]> sideFaces(int screen,List<float[]> bands,float d){
        List<float[]> out=new ArrayList<float[]>();boolean dial=true;float top=screen==6?8:12;
        for(float[] b:bands)faces(out,b,top,GAUGE_W-10,GAUGE_H-8,GAUGE_DP[0]*.95f*d,DIALS/bands.size());
        for(float[] o:out)dial&=dial(o,d);if(dial)return out;
        out.clear();for(float[] b:bands)faces(out,b,top,CARD_W,CARD_H,TILE_MIN_DP*.95f*d,12);return out;
    }
    public static boolean dial(float[] o,float d){return Math.min(o[2],o[3]*(GAUGE_W-10)/(GAUGE_H-8))>=GAUGE_DP[0]*.95f*d;}
    /** One band filled: its faces start and end with the page's (top under the header, 12 over the bottom edge), 8 apart, as many
     *  as come nearest the shape tw x th, none under min px wide when it can be, max at most. */
    private static void faces(List<float[]> out,float[] b,float top,float tw,float th,float min,int max){
        float u=b[4],g=8*u,x=b[0]>0?b[0]-4*u:12*u,y=b[0]>0?b[1]+top*u:b[1]-4*u,w=b[0]+b[2]-12*u-x,h=b[1]+b[3]-12*u-y,best=99;int cols=1,rows=1;
        for(int i=1;i<=max;i++)for(int j=1;i*j<=max;j++){float fw=(w+g)/i-g,fh=(h+g)/j-g;if(fw<=0||fh<=0)continue;
            float e=(float)Math.abs(Math.log(fw*th/(fh*tw)))+(Math.min(fw,fh*tw/th)<min?9:0);if(e<best-.01f){best=e;cols=i;rows=j;}}
        for(int j=0;j<rows;j++)for(int i=0;i<cols;i++)out.add(new float[]{x+i*(w+g)/cols,y+j*(h+g)/rows,(w+g)/cols-g,(h+g)/rows-g,u});
    }
    /** 세로: the face of a value card piece o (cards()) on a page w px wide: 12 from the edges and 12 apart, as the page's own. */
    public static float[] face(float[] o,float w,float u){float cx=w/2+(o[4]+o[6]/2-w/2)*.985f,fw=o[6]*.985f-12*u;return new float[]{cx-fw/2,o[5]+6*u,fw,o[7]-12*u,u};}
    /** The tiles spare bands take: the layout's own (Tiles), or SpareCell's card (-1) where its own, one to the band's width,
     *  shows its 11 car px text under TILE_TEXT_DP (owner 12-15: F1's 258 x 38 strip made a column of 20 at 4.5 dp). d: px per dp. */
    public static int spareLayout(int screen,List<float[]> bands,float d){
        int lay=tileLayout(screen);if(lay<0)return lay;float[] t=tileSize(lay);
        for(float[] b:bands)if(11*b[2]/(t[0]+SPARE_GAP)/d<TILE_TEXT_DP)return -1;
        return lay;
    }
    /** The least a layout tile's 11 car px text may be in a spare band, dp; under it the band takes SpareCell's card (12-17:
     *  F1's strip at 6.9 dp, about 9 px, on an 800 x 1280 213 dpi K88 was too small; the card's text is 11 dp or more. 8, not
     *  more: 클래식's own tiles at 8.4 dp on a Mi A1 stay, the same design as the page). */
    public static final float TILE_TEXT_DP=8;
    /** SpareCell's card, car px: 전체 조망's (OverviewLayout.width, height). */
    public static final float CARD_W=147,CARD_H=98;
    /** A value card piece (세로 전용 배치, owner 12-12: no card cut in half, no slanted or arc frame moved under the gauge):
     *  {-1-sig, HEADER, CARD_PW, CARD_PH} in a row like a car piece, Board draws SpareCell's whole card there (its gap round it). */
    public static final float CARD_PW=CARD_W+6,CARD_PH=CARD_H+6;   // 6: SPARE_GAP
    static float[] cards(float share,int... sig){float[] r=new float[1+4*sig.length];r[0]=share;
        for(int i=0;i<sig.length;i++){r[1+4*i]=-1-sig[i];r[2+4*i]=HEADER;r[3+4*i]=CARD_PW;r[4+4*i]=CARD_PH;}return r;}
    /** Two value cards one over the other as one piece, h car px tall (its width keeps the cards' shape): beside a car piece
     *  of that height (RPM 세로: 클러치 · 페달) the row stays one height. {-1-top, -1-bottom, w, h}. */
    static float[] stack(float h,int top,int bottom){return new float[]{-1-top,-1-bottom,CARD_PW*h/(2*CARD_PH),h};}
    /** A placed piece's card value (Telemetry index), or -1: a piece of the car screen. */
    public static int cardSig(float[] o){return o[0]<0&&o[0]>STRIPS?Math.round(-1-o[0]):-1;}
    /** A time strip piece (세로 그래프, owner 12-15 시안 P3): {STRIPS - window s, up to three values packed (7 bits each, +1),
     *  three cards wide, h}: Board draws TimeStack there, the values over the window on one time axis, the ticks once. */
    static final float STRIPS=-1000;
    public static float[] strips(float h,int winSec,int... sig){int code=0;for(int i=sig.length-1;i>=0;i--)code=code*128+sig[i]+1;return new float[]{1,STRIPS-winSec,code,3*CARD_PW,h};}
    public static boolean strip(float[] o){return o[0]<=STRIPS;}
    public static long stripWindow(float[] o){return Math.round(STRIPS-o[0])*1000L;}
    /** The strip piece's values into out, how many. */
    public static int stripSigs(float[] o,int[] out){int code=Math.round(o[1]),n=0;while(code>0&&n<out.length){out[n++]=code%128-1;code/=128;}return n;}
    /** 드래그 세로: the tree, Arm, the run and its table with the run's plot. */
    static final float[][] DRAG_RUN={{.52f,2,52,264,344},{.6f,2,398,264,72},{1,276,52,524,146},{1,276,198,524,280}};
    /** 세로 그래프 화면 (owner 12-15: 부스트 그래프 · 출력·토크 · 에코 · 드래그): base (the graph on top, large), then the time strips
     *  of st (winSec), then minRows..maxRows rows of per cards from more. Strips 270-480 units tall: the variants for pick,
     *  the ones nearest a 120-unit strip each first (ties). */
    static float[][][] graphPort(float[][] base,int winSec,int[] st,int[] more,int per,int minRows,int maxRows){return graphPort(base,winSec,st,more,per,minRows,maxRows,270);}
    static float[][][] graphPort(float[][] base,int winSec,int[] st,int[] more,int per,int minRows,int maxRows,float minH){
        java.util.List<float[][]> v=new ArrayList<float[][]>();
        for(int d=0;d<=375-minH;d+=15)for(int sg=-1;sg<=1;sg+=2){if(d==0&&sg>0)continue;float h=375+sg*d;if(h<minH||h>480)continue;
            for(int n=minRows;n<=maxRows;n++){float[][] r=java.util.Arrays.copyOf(base,base.length+1+n);r[base.length]=strips(h,winSec,st);
                for(int i=0;i<n;i++)r[base.length+1+i]=cards(1,java.util.Arrays.copyOfRange(more,i*per,i*per+per));
                v.add(r);}}
        return v.toArray(new float[0][][]);
    }
    /** A stack's lower card value (stack()), or -1: one card. */
    public static int cardSig2(float[] o){return o[0]<0&&o[1]<0?Math.round(-1-o[1]):-1;}
    /** A row: its share, then the pieces (each {x, y, w, h}). */
    /** A one-piece row whose sides are filled with the piece's own edge columns, not the car screen's left one (RPM 글래스: a
     *  gradient ground, column 0 darker than the dial's sides). Marked by one extra element (rows are 1 + 4n long). */
    static float[] edged(float[] row){return java.util.Arrays.copyOf(row,row.length+1);}
    static float[] row(float share,float[]... ps){float[] r=new float[1+4*ps.length];r[0]=share;for(int i=0;i<ps.length;i++)System.arraycopy(ps[i],0,r,1+4*i,4);return r;}
    /** The gap around a spare tile, car px (the layouts' own tiles sit about 4 px apart). */
    static final float SPARE_GAP=6;
    /** The rows' height when a share s grows to min(1, s*t); each row's scale into k. */
    private static float tall(float[][] rows,float[] sw,float[] sh,float w,float t,float[] k){
        float y=0;for(int r=0;r<rows.length;r++){if(sw[r]<=0){k[r]=0;continue;}k[r]=w*Math.min(1,rows[r][0]*t)/sw[r];y+=sh[r]*k[r];}return y;
    }
    public final List<Page> land=new ArrayList<Page>(),port=new ArrayList<Page>();
    public List<Page> of(boolean portrait){return portrait?port:land;}

    private static final double N=Double.NaN;
    public static Page phone(int k){Page d=new Page();d.type=PHONE;d.screen=k;return d;}
    private static Page dash(int screen,float[]... rows){Page d=new Page();d.type=DASH;d.screen=screen;d.rows=rows;return d;}
    /** 전체 조망 as the car has it (its OverviewLayout, the car's settings: Board sets it with RemoteConfig's; 조망 맞춤, owner
     *  12-13): which cards, in what order, at what size. Each card is a piece of the car's screen (its cell with half the gaps). */
    public static com.veloster.vehicle.OverviewLayout ov=new com.veloster.vehicle.OverviewLayout();
    private static float[] ovPiece(int s){com.veloster.vehicle.OverviewLayout o=ov;return new float[]{o.left(s)-4,o.top(s)-3,o.cols(s)*155,o.rows(s)*104};}
    /** A designed page placed (Pile), 전체 조망 on its own grid (ovCut). */
    public static List<float[]> placeOwn(Page pg,float w,float h,int sub){return pg.screen==0?ovCut(w,h):Pile.rows(fit(pg,w,h,sub)).place(w,h);}
    /** A dashboard page on a w x h area, d px to a dp, as Board draws it and SecondDisplayFillTest holds it: a design of its own
     *  (designed), a picture over all of it (scene), else its rows with value tiles in what they leave (spare). Upright the pieces
     *  end over the look dots (dots(): 10 to 4 dp from the bottom), none on a value or a frame, the ground on to the edge. */
    public static List<float[]> placed(Page pg,float w,float h,float d,int sub){
        Shapes s=Shapes.of(pg,w,h,d,sub);float b=s!=null?h-s.foot:h>w&&dots(pg.screen)?h-Math.round(14*d):h;
        List<float[]> ps=s!=null?s.pile.place(w,b):plain(pg,w,b,d,sub);
        if(b<h)for(float[] o:ps)if(o[8]==0&&o[4]==0&&o[5]+o[7]>b-1)o[7]=h-o[5];   // not a right margin's
        return ground(ps,pg.screen,sub);
    }
    /** What fills the gaps where the car screen's edge column is not the page's ground: 레트로 9종's dials, lamps and their shadows reach it (그린 아크's rims came out as pipes
     *  beside the dials) and its ground is one plain colour, the strip under the header; 클래식 디지털's grid has a line on that column. */
    private static List<float[]> ground(List<float[]> ps,int s,int sub){
        for(float[] o:ps)if(o[8]==0){
            if(s==ClusterPicker.RETRO8){o[0]=20;o[1]=52.3f;o[2]=700;o[3]=1.5f;}
            else if(s==ClusterPicker.CLASSIC&&sub==3&&o[0]==0)o[0]=2;}
        return ps;
    }
    /** The phone's own arrangement of the page (Shapes): {car px it draws the screen wider, taller, 1: the car's page whole in it}; null: none, plain(). */
    public static float[] room(Page pg,float w,float h,float d,int sub){Shapes s=Shapes.of(pg,w,h,d,sub);return s==null?null:new float[]{s.ex,s.ey,s.page?1:0};}
    /** The page's placement without Shapes. */
    static List<float[]> plain(Page pg,float w,float b,float d,int sub){
        return designed(pg,w,b,sub)?placeOwn(pg,w,b,sub):scene(pg.screen,sub)?cut(WHOLE,w,b):cut(fit(pg,w,b,sub),w,b,SPARE_MIN_DP*d,tileSize(tileLayout(pg.screen)));}
    /** placeOwn's pieces moved clear of a notch or hole: l, t px in from the page's w x h, the ground still under all of it. */
    public static List<float[]> moved(List<float[]> ps,float l,float t,float w,float h){for(float[] o:ps)if(o[8]==0){o[6]=w;if(o[5]>0)o[5]+=t;else o[7]+=t;}else{o[4]+=l;o[5]+=t;}return ps;}
    /** The value cards after the car's (ovCut), the most useful first: a value the car's cards have no room for (자리 없음), then
     *  what they never show. Nothing twice: no 토크 beside 출력 · 토크, no single tyre, no card turned off (끔). */
    static List<Integer> ovMore(){
        com.veloster.vehicle.OverviewLayout o=ov;List<Integer> l=new ArrayList<Integer>();
        for(int k=0;k<o.all();k++){int s=o.item(k);if(o.on(s)&&!o.placed(s)&&!o.grouped(s))l.add(s);}
        for(int s:new int[]{com.veloster.vehicle.Telemetry.FUEL_LEVEL,com.veloster.vehicle.Telemetry.RANGE,com.veloster.vehicle.Telemetry.AVG_FUEL,com.veloster.vehicle.Telemetry.FUEL_RATE,
            com.veloster.vehicle.Telemetry.ENGINE_LOAD,com.veloster.vehicle.Telemetry.CAT_TEMP,com.veloster.vehicle.Telemetry.THROTTLE_POS,com.veloster.vehicle.Telemetry.SPARK,
            com.veloster.vehicle.Telemetry.YAW,com.veloster.vehicle.Telemetry.ODOMETER})l.add(s);
        return l;
    }
    /** How much smaller than on five columns a card may get for a wider grid (landscape). */
    static final float OV_SHRINK=.88f;
    /** 전체 조망 (조망 맞춤, owner 12-13) on one grid, every cell one size and one text size: the car's cards where the car has
     *  them (landscape: its five columns) or first fit on three (portrait: a 1 x 2 beside two 1 x 1s, no hole under them), and
     *  value cards (SpareCell) in the holes, in the whole rows the height has room for and, in landscape, in more columns
     *  (owner 12-23; was a strip of small cards of another size at the right): of the column counts that keep the cards
     *  OV_SHRINK of their size, the one that covers most of the area. What is left goes into even gaps no card crosses. */
    static List<float[]> ovCut(float w,float h){
        com.veloster.vehicle.OverviewLayout o=ov;boolean port=h>w;int base=port?3:com.veloster.vehicle.OverviewLayout.COLS,R=0,cells=0;
        List<int[]> at=new ArrayList<int[]>();boolean[][] used=new boolean[64][16];   // {value, column, row, columns, rows, 1 a value card}
        for(int i=0;i<o.count();i++){int s=o.signalAt(i),cw=o.cols(s),ch=o.rows(s),c0=0,r0=0;
            if(!port){c0=Math.round((o.left(s)-com.veloster.vehicle.OverviewLayout.X0)/com.veloster.vehicle.OverviewLayout.CW);r0=Math.round((o.top(s)-com.veloster.vehicle.OverviewLayout.Y0)/com.veloster.vehicle.OverviewLayout.CH);}
            put:for(int r=r0;r+ch<=64;r++)for(int c=c0;c+cw<=base;c++){boolean ok=true;for(int y=r;y<r+ch&&ok;y++)for(int x=c;x<c+cw;x++)ok&=!used[y][x];
                if(!ok)continue;for(int y=r;y<r+ch;y++)for(int x=c;x<c+cw;x++)used[y][x]=true;at.add(new int[]{s,c,r,cw,ch,0});R=Math.max(R,r+ch);cells+=cw*ch;break put;}}
        if(R==0)R=1;
        List<Integer> more=ovMore();int C=base,N=R;float k=0,k0=0,best=0;
        for(int c=base;c<=(port?base:16);c++){
            float s=Math.min(w/(155*c),h/(104*R));if(c==base)k0=s;else if(s<OV_SHRINK*k0||c*R-cells>more.size())break;
            int n=Math.min(16,Math.max(R,(int)(h/(104*s)+.05f)));while(n>R&&c*n-cells>more.size())n--;   // whole rows only
            s=Math.min(s,h/(104*n));if(c*n*s*s>best){best=c*n*s*s;C=c;N=n;k=s;}}
        int e=0;for(int r=0;r<N;r++)for(int c=0;c<C&&e<more.size();c++)if(!used[r][c])at.add(new int[]{more.get(e++),c,r,1,1,1});
        boolean[] cx=new boolean[C+1],cy=new boolean[N+1];   // lines a card crosses
        for(int[] a:at){for(int x=a[1]+1;x<a[1]+a[3];x++)cx[x]=true;for(int y=a[2]+1;y<a[2]+a[4];y++)cy[y]=true;}
        float[] xs=spread(C,155*k,w,cx,true),ys=spread(N,104*k,h,cy,!port);
        List<float[]> out=new ArrayList<float[]>();out.add(new float[]{1,60,12,400,0,0,w,h,0});   // the ground: the car's plain margin, not its corner px (a px blown up 1000 x fell off the recording: black patches)
        for(int[] a:at){float x=xs[a[1]],y=ys[a[2]],g=(155-CARD_PW)/2*k;   // a value card's face lands where the car's own card has it: 4 and 3 units in
            if(a[5]==1)out.add(new float[]{-1-a[0],HEADER,CARD_PW,CARD_PH,x+g,y,CARD_PW*k,CARD_PH*k,1});
            else{float[] p=ovPiece(a[0]);out.add(new float[]{p[0],p[1],p[2],p[3],x,y,p[2]*k,p[3]*k,1});}}
        return out;
    }
    /** Where n cells of size cell start on total px: the px left over in even gaps at the lines no card crosses (and, edges, half of one at
     *  both ends). */
    private static float[] spread(int n,float cell,float total,boolean[] crossed,boolean edges){
        int gaps=edges?1:0;for(int i=1;i<n;i++)if(!crossed[i])gaps++;
        float left=Math.max(0,total-n*cell),g=gaps>0?left/gaps:0,at=edges?g/2:gaps>0?0:left/2;float[] r=new float[n];
        for(int i=0;i<n;i++){if(i>0&&!crossed[i])at+=g;r[i]=at;at+=cell;}
        return r;
    }
    /** First run, both sets: the phone's own 주행 · 성능 · 상태 (PhonePage), then the dashboard's screens placed for the
     *  shape (cut()): landscape 레이스 · F1 · 클래식 · 택시 · 전체 조망, portrait 전체 조망 · F1 · 레이스 ·
     *  클래식 · 택시; then 게이지 · 그래프 (cards()). */
    public static Pages defaults(){
        Pages p=new Pages();
        for(int k=0;k<=TELEMETRY;k++){p.land.add(phone(k));p.port.add(phone(k));}   // 3: 리포트 (2026-12-08), 4: 텔레메트리 (2026-12-10); HUD (2026-12-11) waits in 미사용
        for(int s:new int[]{0,3,5,8,ClusterPicker.TAXI}){p.land.add(dash(s,landRows(s)));p.port.add(dash(s,portRows(s)));}   // one list (align): 세로's order
        return p;
    }
    // ---- 가로 · 세로 한 목록 (owner 2026-12-10): land.get(i) and port.get(i) are one page, twins: the type, screen, name and
    // 끔 are shared, the placement (rows), the tiles and the cards each its set's own, so each shape keeps its own design ----
    /** Twins: the same page in the other set (a tile page by its name). */
    static boolean same(Page a,Page b){return a.type==b.type&&(a.type==FREE?a.name.equals(b.name):a.screen==b.screen);}
    /** p's twin for the other set (portrait: the set it goes into): a 계기판 screen placed for that shape (rowsFor), the cards'
     *  picks copied, a tile page's tiles where they were or the first place they fit (one that fits nowhere is left out). */
    public static Page twin(Page p,boolean portrait){
        Page t=new Page();t.type=p.type;t.screen=p.screen;t.shape=p.shape;t.name=p.name;t.off=p.off;
        if(p.type==DASH)t.rows=rowsFor(p.screen,portrait);
        System.arraycopy(p.vals,0,t.vals,0,MAX_GAUGES);System.arraycopy(p.looks,0,t.looks,0,MAX_GAUGES);t.dense=p.dense;t.window=p.window;
        int cols=cols(portrait),rows=rows(portrait);
        for(Tile s:p.tiles){Tile c=new Tile();c.key=s.key;c.name=s.name;c.kind=s.kind;c.hi=s.hi;c.lo=s.lo;c.sound=s.sound;c.loop=s.loop;c.min=s.min;c.max=s.max;
            if(set(t.tiles,c,s.x,s.y,s.w,s.h,cols,rows)){t.tiles.add(c);continue;}
            Tile at=place(t.tiles,cols,rows,Math.min(cols,s.w),Math.min(rows,s.h));
            if(at!=null){c.x=at.x;c.y=at.y;c.w=at.w;c.h=at.h;t.tiles.set(t.tiles.size()-1,c);}}
        return t;
    }
    /** Makes the two sets one list, the set of the shape in use (portrait) first: its order, each page with its twin from the
     *  other set or a new one (twin); the other set's pages it lacks after, in their order. Name and 끔 follow it. Sets
     *  that are one list already keep everything. */
    public void align(boolean portrait){
        List<Page> base=of(portrait),other=of(!portrait);
        boolean ok=base.size()==other.size();for(int i=0;ok&&i<base.size();i++)ok=same(base.get(i),other.get(i));
        if(!ok){List<Page> left=new ArrayList<Page>(other),o=new ArrayList<Page>();
            for(Page b:base){Page m=null;for(Page x:left)if(same(b,x)){m=x;break;}
                if(m!=null)left.remove(m);else m=twin(b,!portrait);o.add(m);}
            for(Page x:left){o.add(x);base.add(twin(x,portrait));}
            other.clear();other.addAll(o);}
        if(!base.isEmpty()&&onCount(base)==0)base.get(0).off=false;   // a file with every page off: the first one on
        for(int i=0;i<base.size();i++){Page x=other.get(i);x.off=base.get(i).off;x.name=base.get(i).name;}
    }
    // ---- the pages of screens the linked car has not (ClusterPicker.missing: 내 차 without a 3D model of the car): out of both sets,
    // kept aside with their places, saved with the set and back in it with a car that has them ----
    private static final class Aside{int at;Page land,port;}
    private final List<Aside> aside=new ArrayList<Aside>();
    static boolean missing(int screen){return (ClusterPicker.missing()&(1L<<screen))!=0;}
    /** A page of a screen the linked car has not. */
    public static boolean missing(Page p){return p.type==DASH&&p.screen>=0&&p.screen<ClusterPicker.COUNT&&missing(p.screen);}
    /** The sets for the car linked now (CarModel.current): true when a page left or came back. */
    public boolean fit(){
        int was=aside.size();List<Page> before=new ArrayList<Page>(land);whole(land,port);aside.clear();
        for(int i=0;i<land.size();i++)if(missing(land.get(i))){Aside a=new Aside();a.at=i+aside.size();a.land=land.remove(i);a.port=port.remove(i--);aside.add(a);}
        if(land.isEmpty())add(dash(ClusterPicker.OVERVIEW,landRows(ClusterPicker.OVERVIEW)),false);   // it was the only one
        if(onCount(land)==0){land.get(0).off=false;port.get(0).off=false;}
        return was!=aside.size()||!before.equals(land);
    }
    /** The pages aside put back at their places. */
    private void whole(List<Page> l,List<Page> p){for(Aside a:aside){l.add(Math.min(a.at,l.size()),a.land);p.add(Math.min(a.at,p.size()),a.port);}}
    /** 편집 on the one list: page from to place to in both sets. */
    public void move(int from,int to){move(land,from,to);move(port,from,to);}
    /** 켬 · 끔 of page i in both sets; false (unchanged) for the last one on. */
    public boolean toggle(int i){if(!toggle(land,i))return false;port.get(i).off=land.get(i).off;return true;}
    /** Page p, placed for the set of portrait, at the end of both sets: its twin placed for the other. */
    public void add(Page p,boolean portrait){of(portrait).add(p);of(!portrait).add(twin(p,!portrait));}
    public void remove(int i){land.remove(i);port.remove(i);}
    /** Page i's twin in the other set. */
    public Page twinOf(boolean portrait,int i){return of(!portrait).get(i);}

    /** A screen's own placement for the set (null: WHOLE): the dashboard's panels as they are, only placed for the shape.
     *  Without the dashboard's header (clock and tabs): the phone's own bar has the page and the time. Landscape: the panel
     *  columns spread apart on a wider phone. Portrait: re-stacked. */
    public static float[][] rowsFor(int screen,boolean portrait){return portrait?portRows(screen):landRows(screen);}
    /** The placement for a w x h area: the page's own, but a first-run landscape F1 on a screen wider than 2.1 : 1 (19.5:9 and
     *  up, under the fixed 상단바) puts its two bottom strip rows side by side, so the rows are as wide as the screen and the
     *  pieces do not part; a portrait F1 under 1.7 : 1 pairs its strips the same way. 택시 on 19.5:9 and up keeps gaps
     *  of 18 to 26 % between the meter and the receipt (its 5:3 pieces cannot grow wider without stretching). */
    public static float[][] fit(Page pg,float w,float h){return fit(pg,w,h,0);}
    /** sub: the screen's own view where its layout differs by view (PitRenderer.look: 출력·토크's tab, a screen's 모습). */
    public static float[][] fit(Page pg,float w,float h,int sub){
        if(pg.type==DASH&&pg.screen==0)return pg.rows;   // 전체 조망: not from rows (ovCut)
        if(whole(pg.screen)&&designed(pg,w,h,sub))return new float[][]{{1,0,HEADER,800,tall(pg.screen,w,h)-HEADER}};
        if(designed(pg,w,h,sub))return pg.screen==ClusterPicker.DRAG&&h<w*1.85f?DRAG_RUN:pick(ownPort(pg.screen,sub),w,h);   // 드래그 on a 16:9 phone: no room for the strips under its tall tree
        if(w>h&&w*(480-HEADER)<h*800&&java.util.Arrays.deepEquals(pg.rows,landRows(pg.screen)))return new float[][]{part(pg.screen,sub,w/h)};   // a tablet, taller than the car's body: whole, not its rows pulled apart
        if(w>h*2.1f&&pg.screen==ClusterPicker.F1&&java.util.Arrays.deepEquals(pg.rows,landRows(pg.screen)))
            return new float[][]{{1,0,52,800,64},{1,0,116,288,256,288,116,224,256,512,116,288,256},{1,0,372,400,62,400,372,400,62,0,434,400,46,400,434,400,46}};
        if(h>w&&h<w*1.7f&&pg.screen==ClusterPicker.F1&&java.util.Arrays.deepEquals(pg.rows,portRows(pg.screen)))   // a tablet, or a phone's short area under the bar
            return new float[][]{{1,0,56,800,58},{.7f,288,116,224,256},{1,10,116,274,248,516,116,274,248},{1,10,370,394,64,398,370,394,64},{1,0,434,400,46,400,434,400,46}};
        if(pg.rows==null)return pg.screen==ClusterPicker.NEON_DRIVE?FULL:w>h?new float[][]{part(pg.screen,sub,w/h)}:WHOLE;
        return pg.rows;
    }
    /** Lying down, the part of the car's screen a whole page shows (owner 12-24: the layout as large as the phone allows): what the
     *  screen draws (drawn()), without the margin the car leaves round it, grown to the area's shape r = w / h inside the body. */
    static float[] part(int s,int sub,float r){
        float[] b=drawn(s,sub);float bw=b[2]-b[0],bh=b[3]-b[1];
        float w=Math.min(800,Math.max(bw,bh*r)),h=Math.min(480-HEADER,Math.max(bh,w/r));
        return new float[]{1,Math.max(0,Math.min(800-w,(b[0]+b[2]-w)/2)),Math.max(HEADER,Math.min(480-h,(b[1]+b[3]-h)/2)),w,h};
    }
    /** {l, t, r, b} round what a screen's look draws in every state (warnings and lamps on too), 8 px of its ground round it, 14
     *  under one with looks (the board's dots, PitRenderer.lookNote); the body where it fills it. SecondDisplayFillTest holds
     *  it to the drawing. */
    public static float[] drawn(int s,int sub){
        switch(s){
            case 12:return new float[]{15,73,783,469};   // 80년대
            case 13:return new float[]{46,77,752,478};   // HUD
            case 17:return new float[]{15,66,785,478};   // 야간: the warning slot at the bottom
            case ClusterPicker.MANUAL:if(sub>0)return sub==1?new float[]{12,77,787,476}:new float[]{17,90,769,480};break;   // 람다 원형 · 막대
            case ClusterPicker.TACHO:if(sub==1)return new float[]{20,56,791,432};break;   // 미니멀 링
            case ClusterPicker.ANALOG:if(sub!=ANALOG_RACE)return sub==0?new float[]{0,82,800,460}:sub==2?new float[]{20,94,779,438}:new float[]{20,94,778,462};break;
            case ClusterPicker.TRIPLE:return new float[]{0,98,800,480};
            case ClusterPicker.RETRO8:if(sub==0)return new float[]{0,HEADER,800,458};if(sub==2)return new float[]{10,54,788,439};if(sub==6)return new float[]{9,52,789,453};if(sub==8)return new float[]{36,106,760,447};break;
        }
        return new float[]{0,HEADER,800,480};
    }
    /** A placement that leaves some of the car's body out at its top or bottom: the look dots and the name band are the board's. */
    static boolean trimmed(List<float[]> ps){float t=480,b=0;for(float[] o:ps)if(o[8]>0&&o[0]>=0){t=Math.min(t,o[1]);b=Math.max(b,o[1]+o[3]);}return t>HEADER+8||b<478;}
    /** 택시 landscape as first saved (the meter cut at 296, the radio at 288: a dark line between): replaced on load. */
    /** 레이스 세로 as saved until phone 1.07: the bottom line in two halves (its middle cut); replaced on load. */
    static final float[][] RACE_PORT_OLD={{1,0,54,800,46},{1,10,102,294,348,304,102,192,348},{.6f,498,102,292,348},{1,10,450,390,30,776,450,14,30},{1,10,450,14,30,400,450,390,30}};
    /** 택시 세로 as saved until phone 1.77: the radio cut at y 460 (its frame now ends at 470 like the meter); replaced on load. */
    static final float[][] TAXI_PORT_OLD={{1,8,54,522,420},{.35f,532,56,260,404}};
    static final float[][] TAXI_OLD={{1,0,52,530,244,530,52,270,236},{1,0,296,530,184,530,288,270,184}};
    private static float[][] landRows(int s){
        switch(s){
            case 0:{float[][] r=new float[4][];   // as saved with the page (its key); drawn from the car's layout (ovCut)
                for(int q=0;q<4;q++){r[q]=new float[21];r[q][0]=1;for(int c=0;c<5;c++){r[q][1+4*c]=14+155*c;r[q][2+4*c]=56+104*q;r[q][3+4*c]=155;r[q][4+4*c]=104;}}
                return r;}
            case 3:return new float[][]{{1,0,52,800,64},{1,0,116,288,256,288,116,224,256,512,116,288,256},{1,0,372,400,62,400,372,400,62},{1,0,434,400,46,400,434,400,46}};
            case 5:return new float[][]{{1,0,52,800,50},{1,0,102,304,348,304,102,192,348,496,102,304,348},{1,0,450,800,30}};
            case 8:return new float[][]{{1,0,52,800,82},{1,0,134,266,258,266,134,268,258,534,134,266,258},{1,0,392,800,88}};
            case ClusterPicker.TAXI:return new float[][]{{1,0,52,530,232,530,52,270,232},{1,0,284,530,196,530,284,270,196}};   // the meter | radio / receipt in two rows (fare window | cells and button; the receipt cut above 합계), so a tall phone spreads them instead of banding
            default:return null;}
    }
    private static float[][] portRows(int s){
        switch(s){
            case 0:{float[][] r=new float[7][];   // as saved with the page (its key); drawn from the car's layout (ownPort)
                for(int i=0;i<20;i+=3){int n=Math.min(3,20-i);float[] row=new float[1+4*n];row[0]=1;
                    for(int j=0;j<n;j++){int c=(i+j)%5,q=(i+j)/5;row[1+4*j]=14+155*c;row[2+4*j]=56+104*q;row[3+4*j]=155;row[4+4*j]=104;}
                    r[i/3]=row;}
                return r;}
            case 3:return new float[][]{{1,0,56,800,58},{.7f,288,116,224,256},{1,10,116,274,248,516,116,274,248},{1,10,370,394,64},{1,398,370,394,64},{1,0,434,400,46},{1,400,434,400,46}};
            case 5:return new float[][]{{1,0,54,800,46},{1,10,102,294,348,304,102,192,348},{.6f,498,102,292,348},{1,10,450,780,30}};   // the bottom line one box (owner 12-12: no card in halves)
            case 8:return new float[][]{{1,0,54,800,76},{.8f,266,136,268,256},{1,10,136,256,256,534,136,256,256},{1,0,392,400,84},{1,400,392,400,84}};
            case ClusterPicker.TAXI:return new float[][]{{1,8,54,522,420},{.35f,532,58,260,414}};   // the meter over the radio / receipt (its frame 60 to 470 since 12-19)
            case ClusterPicker.APEX:return new float[][]{{1,0,52,412,428},{1,413,56,383,418}};   // N 에이펙스: the dial over the tabbed panel
            case ClusterPicker.BOOST:return new float[][]{{1,0,52,552,428},{.55f,552,52,248,428}};   // 부스트: the dial (or the graph) over its value column
            default:{float[][][] d=ownPort(s,0);return d==null?null:d[0];}}
    }
    /** 아날로그's 레이스 look (AnalogCluster.RACE, package-private there). */
    public static final int ANALOG_RACE=4;
    /** Round dials of a 세로 배치, {cx, cy, r} car px, or null: a piece holding one's centre shows that dial alone (clipped
     *  round, no neighbour's edge in its corners), another piece leaves them out (no dial's sliver at its side). */
    public static float[][] rounds(int s,int sub){
        if(s==ClusterPicker.ANALOG&&sub!=ANALOG_RACE)return sub==0?new float[][]{{180,266,176},{620,266,176}}:new float[][]{{180,266,168},{620,266,168}};   // 레이스: its carbon square around the one dial
        if(s==ClusterPicker.RETRO8&&sub==1)return new float[][]{{252,278,147},{548,278,147},{74,148,73},{74,407,73},{726,148,73},{726,407,73}};
        if(s==ClusterPicker.RETRO8&&sub==7)return new float[][]{{193,282,176},{607,282,176}};
        return null;
    }
    /** 세로 전용 배치 (owner 2026-12-12: not the landscape screen shrunk into a strip with a value list under it): the screen's
     *  own pieces re-stacked for a standing phone, its main gauge on top and large, the rest in rows under it. Centred
     *  (Pages.cut without spare: no value tiles in another look), uniform scale. Variants for the phone's height (pick). */
    public static boolean designed(Page pg,float w,float h,int sub){return pg.type==DASH&&(pg.screen==0||h>w&&ownPort(pg.screen,sub)!=null);}   // 전체 조망: its grid (ovCut) lying down too
    /** Of a screen's variants, the one whose rows come nearest the area's height (h / w), on a log scale: between their
     *  height at their shares and at the full width it fits (the rows grow); too tall shrinks every row (side bands), too
     *  short leaves gaps between rows. */
    static float[][] pick(float[][][] vs,float w,float h){
        float[][] best=vs[0];double d=Double.MAX_VALUE,r=h/w;
        for(float[][] v:vs){float lo=height(v,false),hi=height(v,true);double x=r<lo?Math.log(lo/r):r>hi?Math.log(r/hi):0;if(x<d){d=x;best=v;}}
        return best;
    }
    /** The rows' height, a share of the width: each row at its share, or at the full width. */
    static float height(float[][] rows,boolean full){
        float y=0;for(float[] r:rows){float sw=0,sh=0;for(int i=1;i+3<r.length;i+=4){sw+=r[i+2];sh=Math.max(sh,r[i+3]);}if(sw>0)y+=sh/sw*(full?1:Math.min(1,r[0]));}return y;
    }
    /** RPM's looks 1-4 (sub: TachoCluster.style, owner 12-13): the dial (레이스 바: the bar and the gear) on top, the downshift
     *  targets, the blip bar with the pedals, the eight values (the look's own block), then value cards for a tall phone. */
    private static float[][][] tachoPort(int sub){
        final float[] more=cards(1,1,com.veloster.vehicle.Telemetry.THROTTLE_POS,com.veloster.vehicle.Telemetry.FUEL_RATE,com.veloster.vehicle.Telemetry.SPARK);   // 유온 · 스로틀 · 순간 연료 · 점화
        switch(sub){
            case 1:{float[] ring={14,60,398,346},tg={440,60,344,100},bl={440,170,352,94},in={440,286,344,140};   // 미니멀 링
                return new float[][][]{{row(.8f,ring),row(1,tg),row(1,bl),row(1,in)},{row(1,ring),row(1,tg),row(1,bl),row(1,in),more}};}
            case 2:{float[] bar={24,56,752,152},gear={20,228,284,198},ped={572,216,208,116},tg={312,212,248,96},bl={318,354,326,62},inL={16,424,384,52},inR={398,424,384,52};   // 레이스 바
                return new float[][][]{{row(1,bar),row(.65f,gear),row(1,tg,ped),row(1,bl),row(1,inL),row(1,inR)},{row(1,bar),row(.65f,gear),row(1,tg,ped),row(1,bl),row(1,inL),row(1,inR),more},
                    {row(1,bar),row(.65f,gear),row(1,tg,ped),row(1,bl),row(1,inL),row(1,inR),more,cards(1,com.veloster.vehicle.Telemetry.AVG_FUEL,com.veloster.vehicle.Telemetry.CAT_TEMP,com.veloster.vehicle.Telemetry.ODOMETER,com.veloster.vehicle.Telemetry.TPMS_FL)}};}
            case 3:{float[] dial={198,58,404,406},left={14,64,186,286},spd={58,414,142,58},ped={604,64,178,144},in={604,206,182,266};   // N 퍼포먼스
                return new float[][][]{{row(.75f,dial),row(.85f,left,in),row(.55f,ped,spd)},{row(.95f,dial),row(.85f,left,in),row(.75f,ped,spd),more}};}
            default:{float[] dial={30,76,364,364},tg={417,63,372,100},bl={417,169,372,96},in={417,271,372,198};   // 글래스: a little of the one ground round each card (TachoCluster.ground)
                return new float[][][]{{edged(row(.7f,dial)),row(1,tg),row(1,bl),row(1,in)},{edged(row(.9f,dial)),row(1,tg),row(1,bl),row(1,in),more}};}}   // the purple ground beside the dial: its own edges (owner 12-14: dark bands)
    }
    /** 폰 세로's own drawings (PitRenderer.tall) are taller than the car's 480: how tall, car px, for a w x h area. 쇼, 엔진 and 워프 (owner
     *  12-24) lay themselves out for that area's height (between BODY's two under the header), one piece as wide as the phone. */
    static final int TALL_PERF=1377,TALL_RECORDS=1381;static final int[] BODY={1180,1900};   // 퍼포먼스 · 기록: a 16:9 phone's, a longer one's extra height shared out (owner 12-24)
    public static boolean whole(int screen){return screen==4||screen==6||screen==7||screen==19||screen==21;}
    /** Lying down, drawn over the phone's whole area (Board.pixelDash): 쇼, its edge light round it, and the pictures (scene). */
    public static boolean lit(int screen,int sub,float w,float h){return w>=h&&(screen==7||screen==ClusterPicker.NAMP&&scene(screen,sub));}
    /** The screens with look dots (ClusterKit.lookDots), upright at the bottom of the phone (Board.lookOverlay). */
    /** The car screens' places (ClusterKit.taps ids) the phone's page passes on (Board): taxiTap, ecoTap, lookTap's controls, powerTap, musicTap, keyTap. */
    public static final java.util.regex.Pattern TAKES=java.util.regex.Pattern.compile("taxi\\.|eco\\.(panel|unit)|lambda\\.switch|power\\.(tab|dyno)\\.|apex\\.|namp\\.(switch|film)|music\\.|f1\\.shift|drag\\.(key|sound)");
    static boolean dots(int s){switch(s){case ClusterPicker.CLASSIC:case ClusterPicker.TAXI:case 17:case ClusterPicker.MANUAL:case ClusterPicker.TACHO:case ClusterPicker.ANALOG:case ClusterPicker.NEON:case ClusterPicker.RETRO8:case ClusterPicker.BOOST:return true;default:return false;}}
    /** A picture that goes on past the car's screen instead of ending at it (owner 12-24): 8비트, 아케이드, N앰프's 영상 재생기 and
     *  시네마; lying down it fills the area by itself, its readouts at the area's edges, no tiles (네온 드라이브: Board.neonDash). */
    public static boolean scene(int screen,int sub){return screen==14||screen==15||screen==ClusterPicker.NAMP&&(sub&7)>3;}
    /** 음악의 가사 전체 화면 (owner 12-24): one piece in the page's own shape, clear of a notch or hole (l, t, r px); its edge
     *  colours run on under them. Its height in car px, 800 wide: fullBody. */
    public static int fullBody(float w,float h){return Math.max(200,Math.round(h*800/Math.max(1,w)));}
    public static List<float[]> full(float w,float h,float l,float t,float r){
        float pw=w-l-r,ph=h-t;int b=fullBody(pw,ph);List<float[]> o=new ArrayList<float[]>();
        if(t>0)o.add(new float[]{0,HEADER,800,1,0,0,w,t,0});if(l>0)o.add(new float[]{0,HEADER,1,b,0,t,l,ph,0});if(r>0)o.add(new float[]{799,HEADER,1,b,w-r,t,r,ph,0});
        o.add(new float[]{0,HEADER,800,b,l,t,pw,ph,1});return o;
    }
    public static int tall(int screen,float w,float h){
        int least=screen==4?TALL_PERF:screen==6?TALL_RECORDS:(int)HEADER+BODY[0];return whole(screen)?Math.max(least,Math.min((int)HEADER+BODY[1],(int)HEADER+Math.round(800*h/w))):480;}
    private static float[][][] ownPort(int s,int sub){
        switch(s){
            case ClusterPicker.TRAIN:{   // 파워트레인 세로 (12-16): boost · DCT side by side, the gear table under them with two whole cards beside it
                // (was the Board's spare band: eight tiny cards in a narrow column), a taller phone one or two card rows more
                final int O=com.veloster.vehicle.Telemetry.OIL_ECU,A=com.veloster.vehicle.Telemetry.AMBIENT,V=com.veloster.vehicle.Telemetry.BAT_VOLTAGE,
                    F=com.veloster.vehicle.Telemetry.FUEL_LEVEL,C=com.veloster.vehicle.Telemetry.CAT_TEMP,R=com.veloster.vehicle.Telemetry.FUEL_RATE,G=com.veloster.vehicle.Telemetry.RANGE;
                final float[] top=row(1,new float[]{8,60,242,412},new float[]{258,60,280,412}),tab=row(1,new float[]{546,60,246,412},stack(412,O,2));
                return new float[][][]{{top,tab},{top,tab,cards(1,A,V,F)},{top,tab,cards(1,A,V,F),cards(1,C,R,G)}};}
            case ClusterPicker.BOOST:{   // 부스트 세로 (owner 12-15): the gauge (or the graph) on top as large as the phone allows, the values as cards under it,
                // boost-related first (the car's column: RPM · gear · throttle · intake), a 20:9 phone gets more rows
                final int T=com.veloster.vehicle.Telemetry.THROTTLE_POS,I=com.veloster.vehicle.Telemetry.INTAKE,L=com.veloster.vehicle.Telemetry.ENGINE_LOAD,
                    A=com.veloster.vehicle.Telemetry.AMBIENT,O=com.veloster.vehicle.Telemetry.OIL_ECU,V=com.veloster.vehicle.Telemetry.BAT_VOLTAGE,
                    S=com.veloster.vehicle.Telemetry.SPARK,F=com.veloster.vehicle.Telemetry.FUEL_RATE,B=com.veloster.vehicle.Telemetry.BOOST;
                final int P=com.veloster.vehicle.Telemetry.POWER,Q=com.veloster.vehicle.Telemetry.TORQUE,FL=com.veloster.vehicle.Telemetry.FUEL_LEVEL,C=com.veloster.vehicle.Telemetry.CAT_TEMP;
                boolean wide=sub==6||sub==8;   // 큰 반원 · LED 막대: as wide as the car screen, so a shorter gauge and two larger cards a row
                int[] sig=(sub&1)!=0?new int[]{B,0,8,T,I,L,9,P,Q,7,A,O,2,V,S,F,FL,C}   // the graph: its boost number was in the column
                    :new int[]{0,8,T,I,L,9,P,Q,7,A,O,2,V,S,F,FL,C,com.veloster.vehicle.Telemetry.RANGE};
                if((sub&1)!=0)return graphPort(new float[][]{row(1,new float[]{4,56,548,420})},30,new int[]{B,0,T},new int[]{8,I,L,9,P,Q,7,A,O,2,V,S},3,1,4);   // 부스트 그래프 (owner 12-15 P3): the graph, boost · rpm · throttle over 30 s, cards
                int per=wide?2:3;float[] g=row(1,wide?new float[]{4,56,792,328}:new float[]{4,56,548,420});
                float[][][] v=new float[4][][];   // 3 to 6 card rows: the one nearest the phone's height (pick)
                for(int n=0;n<4;n++){v[n]=new float[4+n][];v[n][0]=g;
                    for(int r=0;r<3+n;r++)v[n][1+r]=cards(1,java.util.Arrays.copyOfRange(sig,r*per,r*per+per));}
                return v;}
            case ClusterPicker.NEON_DRIVE:{float[] top={1,0,0,150,72,470,0,330,72},bot={1,0,386,215,86,712,306,88,86,548,390,252,86};   // 네온: the road, sun and car tall in the middle, as wide as leaves no gap; clock · time · distance above, speed · gear · track below
                float[][][] v=new float[10][][];for(int i=0;i<10;i++)v[i]=new float[][]{top,{1,200+10*i,62,400-20*i,418},bot};return v;}
            case ClusterPicker.RETRO8:switch(sub){   // 레트로 9종 (sub: the car's style): each style's speed readout on top, its other panels under it
                case 0:{float[] strip={1,2,56,796,45},spd={.85f,14,119,382,331},rpm={.85f,405,119,382,331};   // a tall phone: three cards under them, not gaps (owner 12-12)
                    return new float[][][]{{strip,spd,rpm},{strip,spd,rpm,cards(1,com.veloster.vehicle.Telemetry.INTAKE,com.veloster.vehicle.Telemetry.FUEL_LEVEL,com.veloster.vehicle.Telemetry.AMBIENT)}};}
                case 1:return new float[][][]{{{1,144,62,512,46},{.65f,105,131,294,294},{.65f,401,131,294,294},{1,1,75,146,146,1,334,146,146,653,75,146,146,653,334,146,146}}};   // the dials round (rounds), the gear in the tach, the small ones clear of the edge (RetroCluster)
                case 2:return new float[][][]{{{.8f,293,61,216,118},{.6f,197,65,97,108,507,65,97,108},{1,142,184,515,238},{.4f,27,185,117,216,656,185,117,216},{1,26,66,164,106,610,66,164,106}}};
                case 3:return new float[][][]{{{1,200,58,400,286},{.7f,200,347,400,122},{.6f,14,60,186,285,600,60,186,285},{1,18,348,178,120,604,348,178,120}}};
                case 4:return new float[][][]{{{1,148,60,504,360},{1,21,67,118,56,21,125,118,56,21,183,118,56},{1,21,241,118,56,21,299,118,56,21,357,118,56},{.2f,660,63,125,338},{.6f,164,428,472,38}}};
                case 5:{float[] road={1,38,64,526,262},spd={.7f,236,330,156,84},rg={1,52,330,104,84,446,330,104,84},oil={1,36,427,530,36};
                    return new float[][][]{{road,spd,rg,{1,588,64,188,56,588,124,188,56,588,184,188,56},{1,588,244,188,56,588,304,188,56,588,364,188,56},oil},
                        {road,spd,rg,{1,588,64,188,56,588,124,188,56},{1,588,184,188,56,588,244,188,56},{1,588,304,188,56,588,364,188,56},oil}};}
                case 6:return new float[][][]{{{1,28,54,744,32},{.8f,259,86,282,310},{1,17,86,240,310,543,86,240,310},{.6f,288,398,224,44}}};
                case 8:{   // VFD: speed on top, the rpm ramp, gear · boost, oil · coolant, cards (volts first)
                    final int V=com.veloster.vehicle.Telemetry.BAT_VOLTAGE,I=com.veloster.vehicle.Telemetry.INTAKE,T=com.veloster.vehicle.Telemetry.THROTTLE_POS,L=com.veloster.vehicle.Telemetry.ENGINE_LOAD,P=com.veloster.vehicle.Telemetry.POWER,Q=com.veloster.vehicle.Telemetry.TORQUE;
                    final float[] spd=row(.8f,new float[]{44,218,284,122}),ramp=row(1,new float[]{44,112,712,108}),gb=row(1,new float[]{328,218,128,122},new float[]{458,218,298,122}),oc=row(1,new float[]{44,342,236,70},new float[]{282,342,236,70}),c1=cards(1,V,I,T),warn=row(.9f,new float[]{44,412,712,26});
                    return new float[][][]{{spd,ramp,gb,oc,c1,warn},{spd,ramp,gb,oc,c1,cards(1,P,Q,L),warn},{row(1,new float[]{44,218,284,122}),ramp,gb,oc,c1,cards(1,P,Q,L),warn},
                        {row(1,new float[]{44,218,284,122}),ramp,gb,oc,c1,cards(1,P,Q,L),cards(1,com.veloster.vehicle.Telemetry.FUEL_LEVEL,com.veloster.vehicle.Telemetry.AMBIENT,com.veloster.vehicle.Telemetry.RANGE),warn}};}
                default:return new float[][][]{{{1,4,58,792,38},{.85f,17,106,352,352},{1,368,102,66,328,431,106,352,352},{.5f,326,424,148,37}}};}   // the dials round (rounds)
            case ClusterPicker.TRIPLE:{   // 트리플 게이지: the first dial large on top, the other two side by side; as wide as the phone where it is tall
                final float[] a={8,104,256,370},two=row(1,new float[]{272,104,256,370},new float[]{536,104,256,370});
                return new float[][][]{{row(.62f,a),row(.95f,new float[]{272,104,256,370},new float[]{536,104,256,370})},{row(.75f,a),two},{row(.88f,a),two},{row(1,a),two}};}
            case 14:case 15:return new float[][][]{WHOLE};   // 8비트 · 아케이드: one scene, widened down to the bottom with its own status window (PixelCluster.stats), no tiles
            case ClusterPicker.TACHO:if(sub>0)return tachoPort(sub);{final int B=com.veloster.vehicle.Telemetry.BOOST,I=com.veloster.vehicle.Telemetry.INTAKE,L=com.veloster.vehicle.Telemetry.ENGINE_LOAD,
                    A=com.veloster.vehicle.Telemetry.AMBIENT,F=com.veloster.vehicle.Telemetry.FUEL_LEVEL,V=com.veloster.vehicle.Telemetry.BAT_VOLTAGE,R=com.veloster.vehicle.Telemetry.RANGE,
                    O=1,T=com.veloster.vehicle.Telemetry.THROTTLE_POS,FR=com.veloster.vehicle.Telemetry.FUEL_RATE,SP=com.veloster.vehicle.Telemetry.SPARK;
                final float[] dial={196,54,408,408},clutch={0,174,118,168},pedal={682,174,118,168};
                return new float[][][]{   // RPM (owner 12-12 3rd: a standing gauge screen, no empty sides): the dial alone on top (PitRenderer.tachoBare),
                    // 클러치 · 페달 with its arc cells and corner values as whole cards in columns under it, and 유온 · 스로틀 · 연료 · 점화 to fill
                    {row(.9f,dial),row(1,clutch,stack(168,B,I),stack(168,2,L),pedal),cards(1,A,F,V,R),cards(1,O,T,FR,SP)},   // 16:9: four columns
                    {row(.9f,dial),row(1,clutch,stack(168,B,I),pedal),row(1,stack(168,2,L),stack(168,A,F),stack(168,V,R)),cards(1,O,T,FR,SP)}};}   // 20:9: three, larger
            case ClusterPicker.POWER:   // 출력·토크 by its tab: 다이노 · 풀가속 · 휠 다이노 the plot as wide as the phone, the numbers column under it;
                // 파워밴드 its band, the two cards one under the other; 견인력 (one plot the screen's width) stays whole, value tiles under it
                final int P=com.veloster.vehicle.Telemetry.POWER,Q=com.veloster.vehicle.Telemetry.TORQUE,B=com.veloster.vehicle.Telemetry.BOOST,L=com.veloster.vehicle.Telemetry.ENGINE_LOAD;
                final float[] strip={1,0,52,800,42};
                final int I0=com.veloster.vehicle.Telemetry.INTAKE,A0=com.veloster.vehicle.Telemetry.AMBIENT;   // owner 12-15 P3: each plot on top, its values over 30 s under it on one time axis, cards
                if(sub==1)return graphPort(new float[][]{strip,{1,0,94,800,386}},30,new int[]{7,12,9},new int[]{P,Q,8,0,B,L,I0,1,A0},3,0,3);   // 견인력: speed · 종가속 · pedal
                if(sub==4)return graphPort(new float[][]{strip,{1,0,94,548,386},{1,547,92,240,165,547,257,240,165}},30,new int[]{P,12,7},new int[]{P,Q,0,B,9,L},3,1,2);   // 휠 다이노: 출력 · 종가속 · speed
                if(sub==0)return graphPort(new float[][]{strip,{1,0,94,566,386}},30,new int[]{P,Q,0},new int[]{P,Q,8,B,9,L},3,1,2);   // 다이노: 출력 · 토크 · rpm (the cards: 이번 주행 MAX)
                if(sub==2)return new float[][][]{{{1,0,52,800,42},{1,0,94,800,206},{.8f,12,302,384,158},{.8f,404,302,384,158}}};
                return graphPort(new float[][]{strip,{1,0,94,800,386}},30,new int[]{7,0,9},new int[]{P,Q,8,B,L,I0,1,A0,2},3,1,3);   // 풀가속: the runs with their numbers beside, speed · rpm · pedal
            case ClusterPicker.ANALOG:if(sub==ANALOG_RACE){   // 다이얼 레이스 (owner 12-15: was cut as the two-dial looks): the one tacho alone on top, its side bars as cards under it
                    final float[] dial={194,60,412,412};   // the bezel (r 198 at 400,266) with a little carbon round it
                    final float[] side=cards(1,com.veloster.vehicle.Telemetry.BOOST,2,1),more=cards(1,com.veloster.vehicle.Telemetry.INTAKE,com.veloster.vehicle.Telemetry.THROTTLE_POS,com.veloster.vehicle.Telemetry.ENGINE_LOAD),
                        env=cards(1,com.veloster.vehicle.Telemetry.AMBIENT,com.veloster.vehicle.Telemetry.FUEL_LEVEL,com.veloster.vehicle.Telemetry.BAT_VOLTAGE);
                    return new float[][][]{{row(.9f,dial),side,more,env},   // 16:9
                        {row(.9f,dial),side,more,env,cards(1,com.veloster.vehicle.Telemetry.FUEL_RATE,com.veloster.vehicle.Telemetry.SPARK,com.veloster.vehicle.Telemetry.RANGE)}};}   // 20:9
                if(sub==0)return new float[][][]{{{.8f,444,90,352,352},{.8f,4,90,352,352,298,82,170,370}}};   // 클래식 (owner 12-24): its dials are 7 px larger
                return new float[][][]{   // 아날로그: the tacho, then the speedometer with boost · gear · coolant beside it
                {{.8f,450,95,340,340},{.8f,10,95,340,340,300,82,162,372}}};   // the dials round (rounds): the small gauges, gear and lamp between them whole
            case 9:return new float[][][]{   // 레트로: the shift bar, speed · gear, the boost and TPMS panels, its four cells in two rows
                {{1,8,52,788,42},{.55f,262,94,276,282},{1,8,94,254,282,536,94,262,282},{1,8,378,392,98},{1,400,378,396,98}}};
            case 10:return new float[][][]{   // 랠리: the shift bar, the gear, speed · boost, tyres · coolant, the bottom cells, the lamps
                {{1,8,56,788,40},{.6f,266,98,268,262},{1,8,98,258,68,534,98,264,68},{1,8,166,258,194,534,166,264,194},{1,8,361,790,70},{1,8,433,394,42},{1,402,433,396,42}},   // each box with its own frame (owner 12-12)
                {{1,8,56,788,40},{.6f,266,98,268,262},{1,8,98,258,68,534,98,264,68},{1,8,166,258,194,534,166,264,194},{1,8,361,392,70},{1,400,361,398,70},{1,8,433,394,42},{1,402,433,396,42}}};
            case 4:case 6:case 7:case 19:case 21:return new float[][][]{{{1,0,HEADER,800,1480}}};   // 퍼포먼스, 기록, 쇼, 엔진, 워프: one drawing for the area's height (fit, tall)
            case 12:return new float[][][]{   // 80년대: the speed bar, the digits (and the warning words), the rpm bar, the cells in two rows
                {{1,16,88,778,70},{1,30,166,300,163},{1,334,166,462,190},{1,30,329,322,24},{1,16,354,404,112},{1,420,354,376,112}}};   // the tach from 334 (ENGINE ends at 331), to 356 (the boxes' top line at 358)
            case 13:return new float[][][]{   // HUD: the pitch ladder, the speed and rpm tapes, the bottom scale
                {{.6f,262,84,276,344},{1,40,84,222,342,540,84,220,342},{1,30,436,740,44}}};   // the tapes end above the bottom line's ODO and clock; the right one from 540, past the ladder's clip (538: its 45° bank tick and horizon end came along as a stray ' and -, 12-16), CLU kept right of 542 (HudCluster.rightPair)
            case 16:return new float[][][]{   // G 원: the circle, the readouts under it
                {{.8f,36,52,400,428},{.5f,480,66,320,410}}};
            case 17:final float[] slot={.75f,42,250,36,36,250,442,300,36,722,250,36,36},line={1,0,60,800,42};   // 야간: the turn arrows beside the warning slot; the clock line (the engine lamp; the rest of it dark in 속도만 · RPM 선). Beside the gear nothing (200 km/h reaches 600)
                if(sub==1)return new float[][][]{{line,{1,160,145,480,250},slot}};   // 야간 속도만: the speed and km/h alone
                if(sub==2)return new float[][][]{{line,{1,90,236,620,104},slot}};   // 야간 RPM 선: the gear · line · speed strip
                return new float[][][]{   // 야간 (and 아주 어둡게, the same places dimmed): the clock line, the gear, the speed, the rpm line (dark between, as the screen is)
                {line,{1,100,120,92,86,604,128,56,86,100,120,92,86},{1,190,180,420,214},{1,100,398,600,40},slot}};
            case 18:return graphPort(DRAG_RUN,30,new int[]{7,0},new int[]{8,9,com.veloster.vehicle.Telemetry.BOOST},3,0,1,210);   // 드래그: the run, then (owner 12-15 P3) speed · rpm over 30 s (two: the room under the tree)
            case 20:return new float[][][]{   // 카세트: the tape, its keys, the VU meters, the counter, the speed window
                {{1,14,64,390,248},{1,410,64,378,142},{1,410,206,378,259}},   // the deck's button bay is empty on a phone
                {{1,14,64,390,248},{1,410,64,378,142},{1,410,206,378,259},cards(1,2,com.veloster.vehicle.Telemetry.AMBIENT,com.veloster.vehicle.Telemetry.FUEL_LEVEL)}};
            case 22:return new float[][][]{   // 서킷: the map, the lap panel under it
                {{.85f,12,54,460,424},{.6f,476,54,324,426}}};
            case ClusterPicker.MANUAL:if(sub==1)return new float[][][]{{{.9f,205,70,390,402},{1,16,84,184,386,598,96,190,372}}};   // 람다 원형: the dial, then the gear column · lamps beside speed · last shift
                if(sub==2){final float[] bar={1,20,62,760,164},mid={1,20,236,436,216},spd={.6f,480,212,300,260};final int LB=com.veloster.vehicle.Telemetry.BOOST,LT=com.veloster.vehicle.Telemetry.THROTTLE_POS,LL=com.veloster.vehicle.Telemetry.ENGINE_LOAD;
                    return new float[][][]{{bar,mid,spd},{bar,mid,spd,cards(1,LB,LT,LL)},{bar,mid,spd,cards(1,LB,LT,LL),cards(1,com.veloster.vehicle.Telemetry.INTAKE,com.veloster.vehicle.Telemetry.AMBIENT,com.veloster.vehicle.Telemetry.FUEL_LEVEL)}};}   // 람다 막대 (a tall phone: value cards under it, not an empty bottom, owner 12-14): the bar with its chips (to 226: the speed's top starts at 216, right), the gear row · rpm · gear · lamps, speed · last shift
                return new float[][][]{   // 람다: the rpm Λ with the middle column, the speed Λ under it
                {{1,30,80,280,400,318,60,158,420},{.55f,476,84,316,396}}};   // the middle column from the G grid's top
            case ClusterPicker.ECO:return graphPort(new float[][]{{.7f,260,58,270,244},{1,18,56,218,244,548,56,236,244},{1,18,300,766,178}},120,   // 에코: km/L with speed · gear · rpm, the bottles and the trip cost, the last 2 min;
                    new int[]{7,com.veloster.vehicle.Telemetry.FUEL_RATE},new int[]{com.veloster.vehicle.Telemetry.FUEL_LEVEL,com.veloster.vehicle.Telemetry.RANGE,com.veloster.vehicle.Telemetry.AVG_FUEL},3,0,1);   // owner 12-15 P3: speed · 순간 연료 over the same 2 min, cards
            case 27:return new float[][][]{   // 신스웨이브: the shift bar, the speed, gear · the values beside, the bottom cells
                {{1,16,58,780,52},{.7f,226,146,348,220},{1,16,112,200,254,612,112,184,254},{1,16,376,780,104}},
                {{1,16,58,780,52},{.7f,226,146,348,220},{1,16,112,200,254,612,112,184,254},{1,16,376,310,104},{1,326,376,470,104}}};
            case ClusterPicker.MAINT:return new float[][][]{   // 정비: the tabs, the items, the records
                {{1,0,52,800,46},{1,256,96,544,384},{.55f,6,96,250,384}}};
            default:return null;}   // ponytail: 8비트 · 아케이드 draw one pixel scene at a whole scale (Board.pixelDash), no pieces: whole, tiles under it
    }
    /** The dashboard screens a page can show: every PitRenderer page, 게이지 · 그래프 as the phone's own card grids
     *  (cards()), 네온 드라이브 by its own renderer (Board, PhoneNeon), 내 차 as its own 3D view over the page (Board.syncCar). */
    public static List<Integer> dashScreens(){
        List<Integer> l=new ArrayList<Integer>();
        for(int s=0;s<ClusterPicker.COUNT;s++)if(ClusterPicker.has(s)&&!ClusterPicker.NAMES[s].isEmpty()&&!missing(s))l.add(s);
        return l;
    }
    /** ☷'s 다른 화면 (owner 2026-12-09: every layout one tap away): the phone pages (PHONE_PAGES) and dashboard screens the
     *  set has no page of, phone pages first, then the screens in the dashboard's default order. Picked, one shows at once
     *  without becoming a page (MainActivity.peek); its placement is set then (rowsFor). */
    public static List<Page> others(List<Page> set){
        List<Page> o=new ArrayList<Page>();
        for(int k=0;k<PHONE_PAGES;k++)if(!has(set,PHONE,k))o.add(phone(k));
        List<Integer> all=dashScreens();
        for(int s:ClusterPicker.defaultOrder())if(all.contains(s)&&!has(set,DASH,s))o.add(dash(s,(float[][])null));
        return o;
    }
    /** PhonePage.NAMES's count (kept here too: host tests). */
    public static final int PHONE_PAGES=HUD_CRUISE+1;
    private static boolean has(List<Page> set,int type,int screen){for(Page p:set)if(p.type==type&&p.screen==screen)return true;return false;}
    /** A page as saved (its JSON): the same screen with the same edits (placement, cards, tiles, name) is the same text. */
    public static String key(Page p){StringBuilder b=new StringBuilder();set(b,java.util.Collections.singletonList(p),false);return b.toString();}
    /** The page a turn from page at goes to (dir +1 next, -1 before, wrapping), off pages skipped; at itself when no other is on. */
    public static int step(List<Page> l,int at,int dir){
        int n=l.size();for(int k=1;k<=n;k++){int i=(((at+dir*k)%n)+n)%n;if(!l.get(i).off)return i;}
        return at;
    }
    public static int onCount(List<Page> l){int n=0;for(Page p:l)if(!p.off)n++;return n;}
    /** 켬 · 끔 of page i; false (unchanged) for the last one on (owner 2026-12-10: one at least). */
    public static boolean toggle(List<Page> l,int i){Page p=l.get(i);if(!p.off&&onCount(l)<=1)return false;p.off=!p.off;return true;}
    /** Where a page equal to p (key) already is in the set, p itself not counted, or -1 (owner 2026-12-10: the same screen
     *  added twice). The same screen edited differently is another page. */
    public static int find(List<Page> set,Page p){String k=key(p);for(int i=0;i<set.size();i++)if(set.get(i)!=p&&key(set.get(i)).equals(k))return i;return -1;}
    /** Later copies of an equal page dropped, the first kept where it is; how many went. */
    public static int dedup(List<Page> set){
        java.util.Set<String> seen=new java.util.HashSet<String>();int n=0;
        for(java.util.Iterator<Page> i=set.iterator();i.hasNext();)if(!seen.add(key(i.next()))){i.remove();n++;}
        return n;
    }
    /** Copies parse() dropped (dedup): the caller saves the cleaned set. */
    public int dropped;
    /** A tile of w x h where it first fits (row by row), added, or null when the grid is full. */
    public static Tile place(List<Tile> tiles,int cols,int rows,int w,int h){
        for(int y=0;y+h<=rows;y++)for(int x=0;x+w<=cols;x++)if(free(tiles,null,x,y,w,h)){Tile t=new Tile();t.x=x;t.y=y;t.w=w;t.h=h;tiles.add(t);return t;}
        return null;
    }
    static boolean free(List<Tile> tiles,Tile skip,int x,int y,int w,int h){
        for(Tile o:tiles)if(o!=skip&&x<o.x+o.w&&o.x<x+w&&y<o.y+o.h&&o.y<y+h)return false;return true;
    }
    /** Move or resize within the grid; refused (false, unchanged) when it would cover another tile. */
    public static boolean set(List<Tile> tiles,Tile t,int x,int y,int w,int h,int cols,int rows){
        w=Math.max(1,Math.min(cols,w));h=Math.max(1,Math.min(rows,h));x=Math.max(0,Math.min(cols-w,x));y=Math.max(0,Math.min(rows-h,y));
        if(!free(tiles,t,x,y,w,h))return false;
        t.x=x;t.y=y;t.w=w;t.h=h;return true;
    }
    public static void move(List<Page> l,int from,int to){if(from<0||to<0||from>=l.size()||to>=l.size())return;l.add(to,l.remove(from));}
    /** Every key a graph tile draws (the history kept for them). */
    public java.util.Set<String> graphKeys(){
        java.util.Set<String> s=new java.util.HashSet<String>();
        for(List<Page> l:new List[]{land,port})for(Object o:l){Page p=(Page)o;for(Tile t:p.tiles)if(t.kind==GRAPH)s.add(t.key);}
        return s;
    }

    // ---- JSON ----
    public String toJson(){
        StringBuilder b=new StringBuilder("{\"app\":\"i30pd-seconddisplay\",\"v\":2,\"land\":");
        List<Page> l=new ArrayList<Page>(land),p=new ArrayList<Page>(port);whole(l,p);
        set(b,l,true);b.append(",\"port\":");set(b,p,true);
        return b.append("\n}\n").toString();
    }
    private static void set(StringBuilder b,List<Page> l,boolean off){
        b.append('[');
        for(int i=0;i<l.size();i++){Page p=l.get(i);if(i>0)b.append(',');
            b.append("\n {\"type\":\"").append(p.type==DASH?"dash":p.type==FLOAT?"float":p.type==PHONE?"phone":"free").append("\",\"name\":").append(q(p.name));
            if(p.type==DASH||p.type==PHONE)b.append(",\"screen\":").append(p.screen);
            if(p.type==DASH&&p.rows!=null){b.append(",\"rows\":[");
                for(int j=0;j<p.rows.length;j++){if(j>0)b.append(',');b.append('[');for(int k=0;k<p.rows[j].length;k++){if(k>0)b.append(',');b.append(n(p.rows[j][k]));}b.append(']');}
                b.append(']');}
            if(cards(p)){int n=0;for(int j=0;j<MAX_GAUGES;j++)if(p.vals[j]>=0||p.looks[j]>=0)n=j+1;
                b.append(",\"vals\":[");for(int j=0;j<n;j++){if(j>0)b.append(',');b.append(q(p.vals[j]>=0?com.veloster.vehicle.Telemetry.LABELS[p.vals[j]]:""));}
                b.append("],\"looks\":[");for(int j=0;j<n;j++){if(j>0)b.append(',');b.append(p.looks[j]);}
                b.append("],\"dense\":").append(p.dense).append(",\"window\":").append(p.window);}
            if(p.type==FLOAT)b.append(",\"shape\":").append(p.shape);
            if(off&&p.off)b.append(",\"off\":true");
            if(p.type==FREE){b.append(",\"tiles\":[");
                for(int j=0;j<p.tiles.size();j++){Tile t=p.tiles.get(j);if(j>0)b.append(',');
                    b.append("\n  {\"kind\":\"").append(KINDS[t.kind]).append("\",\"key\":").append(q(t.key)).append(",\"name\":").append(q(t.name))
                     .append(",\"x\":").append(t.x).append(",\"y\":").append(t.y).append(",\"w\":").append(t.w).append(",\"h\":").append(t.h)
                     .append(",\"hi\":").append(n(t.hi)).append(",\"lo\":").append(n(t.lo)).append(",\"min\":").append(n(t.min)).append(",\"max\":").append(n(t.max))
                     .append(",\"sound\":").append(t.sound).append(t.loop?",\"loop\":true}":"}");}
                b.append(']');}
            b.append('}');}
        b.append(']');
    }
    /** d with up to four decimals ("0.25", "3.0"). Written by hand but for a fifth decimal on the edge: a page set makes hundreds of
     *  them, and a Formatter and two patterns each were most of the time to compare or send one. */
    private static String n(double d){
        double x=Math.abs(d)*1e4;long k=Math.round(x);
        if(!(x<1e11&&Math.abs(x-k)<.499))return Double.isNaN(d)?"null":String.format(Locale.US,"%.4f",d).replaceAll("0+$","").replaceAll("\\.$",".0");
        StringBuilder b=new StringBuilder(12);if(d<0||1/d<0)b.append('-');b.append(k/10000).append('.');int f=(int)(k%10000);
        if(f==0)return b.append('0').toString();
        for(int q=1000;f>0;q/=10){b.append((char)('0'+f/q));f%=q;}
        return b.toString();
    }
    static String q(String s){
        StringBuilder b=new StringBuilder("\"");
        for(char c:(s==null?"":s).toCharArray()){if(c=='"'||c=='\\')b.append('\\').append(c);else if(c<0x20)b.append(String.format("\\u%04x",(int)c));else b.append(c);}
        return b.append('"').toString();
    }
    /** IllegalArgumentException when it is not our JSON (nothing is replaced then). A set the file lacks is the default's. */
    public static Pages parse(String text){return parse(text,true);}
    /** portrait: the set in use, the one a file with two different sets is merged on (align). */
    public static Pages parse(String text,boolean portrait){
        Map<String,Object> j=SettingsBackup.parseJson(text);
        if(!(j.get("land") instanceof List)&&!(j.get("port") instanceof List))throw new IllegalArgumentException("no pages");
        Pages out=new Pages(),def=defaults();
        if(!pages(j.get("land"),out.land,false))out.land.addAll(def.land);
        if(!pages(j.get("port"),out.port,true))out.port.addAll(def.port);
        redo(out.land);redo(out.port);
        out.dropped=dedup(out.land)+dedup(out.port);   // copies saved before 0.38 (owner 2026-12-10)
        out.align(portrait);   // two sets saved before 0.5x: one list
        return out;
    }
    /** Saved before 주행 · 성능 · 상태 (2026-12-07): the old first-run tile pages (기본 · 주행 · 그래프) go, the new three come
     *  first. A set that has one of the new pages is left as it is. */
    static void redo(List<Page> set){
        for(Page p:set)if(p.type==PHONE)return;
        for(java.util.Iterator<Page> i=set.iterator();i.hasNext();){Page p=i.next();if(p.type==FREE&&(p.name.equals("기본")||p.name.equals("주행")||p.name.equals("그래프")))i.remove();}
        for(int k=2;k>=0;k--)set.add(0,phone(k));
    }
    /** 리포트 (2026-12-08) into a set saved before it: after the phone's own pages. False when it was there. */
    public static boolean addReport(List<Page> set){return addPhone(set,REPORT);}
    /** Phone page k (리포트, 텔레메트리 2026-12-10) into a set saved before it, once: after the phone's own pages. False when it was there. */
    public static boolean addPhone(List<Page> set,int k){
        int at=0;for(int i=0;i<set.size();i++){Page p=set.get(i);if(p.type==PHONE){if(p.screen==k)return false;at=i+1;}}
        set.add(at,phone(k));return true;
    }
    @SuppressWarnings("unchecked")
    private static boolean pages(Object ps,List<Page> out,boolean portrait){
        if(!(ps instanceof List))return false;
        for(Object o:(List<Object>)ps){if(!(o instanceof Map))continue;Map<String,Object> m=(Map<String,Object>)o;Page p=new Page();
            String t=String.valueOf(m.get("type"));if(t.equals("game"))continue;   // the games left the phone app (owner 2026-12-09): a saved or imported one is dropped quietly
            p.type=t.equals("free")?FREE:t.equals("float")?FLOAT:t.equals("phone")?PHONE:DASH;
            p.name=str(m.get("name"));p.screen=num(m.get("screen"),8);p.shape=num(m.get("shape"),1);p.off=Boolean.TRUE.equals(m.get("off"));
            if(p.type==DASH&&p.screen==ClusterPicker.GONE_CUSTOM)continue;   // 커스텀 화면 (35) left the car (owner 12-11): its page dropped quietly
            if(p.type==DASH&&m.get("rows") instanceof List){List<float[]> rs=new ArrayList<float[]>();
                for(Object r:(List<Object>)m.get("rows"))if(r instanceof List&&((List<Object>)r).size()>=5){List<Object> l=(List<Object>)r;float[] f=new float[1+(l.size()-1)/4*4];
                    for(int k=0;k<f.length;k++){float v=(float)dbl(l.get(k));f[k]=Float.isNaN(v)?0:Math.max(0,v);}if(f[0]>0)rs.add(f);}
                if(!rs.isEmpty())p.rows=rs.toArray(new float[0][]);
                if(p.screen==ClusterPicker.TAXI&&java.util.Arrays.deepEquals(p.rows,TAXI_OLD))p.rows=landRows(ClusterPicker.TAXI);
                if(p.screen==ClusterPicker.TAXI&&java.util.Arrays.deepEquals(p.rows,TAXI_PORT_OLD))p.rows=portRows(ClusterPicker.TAXI);
                if(p.screen==5&&java.util.Arrays.deepEquals(p.rows,RACE_PORT_OLD))p.rows=portRows(5);   // saved before the one cut line
                if(portrait&&whole(p.screen))p.rows=portRows(p.screen);}   // 퍼포먼스 · 기록 · 쇼 · 엔진 · 워프 saved before their own drawing (12-23, 12-24): not taken for another page (find)
            if(cards(p)){p.dense=Boolean.TRUE.equals(m.get("dense"));p.window=num(m.get("window"),60000)==300000?300000:60000;
                if(m.get("vals") instanceof List){List<Object> l=(List<Object>)m.get("vals");
                    for(int k=0;k<l.size()&&k<MAX_GAUGES;k++)p.vals[k]=validValue(valueOf(str(l.get(k))));}
                if(m.get("looks") instanceof List){List<Object> l=(List<Object>)m.get("looks");
                    for(int k=0;k<l.size()&&k<MAX_GAUGES;k++){int v=num(l.get(k),-1);p.looks[k]=v>=0&&v<=2?v:-1;}}}
            if(p.type==FREE&&m.get("tiles") instanceof List)for(Object e:(List<Object>)m.get("tiles")){if(!(e instanceof Map))continue;Map<String,Object> tm=(Map<String,Object>)e;Tile x=new Tile();
                x.key=str(tm.get("key"));x.name=str(tm.get("name"));x.hi=dbl(tm.get("hi"));x.lo=dbl(tm.get("lo"));x.min=dbl(tm.get("min"));x.max=dbl(tm.get("max"));x.sound=!Boolean.FALSE.equals(tm.get("sound"));x.loop=x.sound&&Boolean.TRUE.equals(tm.get("loop"));
                x.kind=Math.max(0,java.util.Arrays.asList(KINDS).indexOf(str(tm.get("kind"))));
                if(set(p.tiles,x,num(tm.get("x"),0),num(tm.get("y"),0),num(tm.get("w"),3),num(tm.get("h"),2),cols(portrait),rows(portrait)))p.tiles.add(x);}   // an overlapping one is dropped
            if(p.type!=FLOAT)out.add(p);}   // 플로팅 left the phone app (owner 2026-12-08): a saved or imported one is dropped quietly
        return !out.isEmpty();
    }
    private static String str(Object o){return o==null?"":String.valueOf(o);}
    private static int num(Object o,int d){return o instanceof Number?((Number)o).intValue():d;}
    private static double dbl(Object o){return o instanceof Number?((Number)o).doubleValue():Double.NaN;}
}
