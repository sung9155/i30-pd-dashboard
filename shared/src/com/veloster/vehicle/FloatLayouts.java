package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

/**
 * 플로팅 창 레이아웃: rectangular windows with their own inside (짧은 캡슐, 주인공 + 목록, 단수 중심, 사선 분할, 반원 계기,
 * 변속등 머리) beside the grid shapes (카드, 아래 띠, 옆 세로). Geometry is in base px (size 보통) and scales with k. Colours
 * and type come from the skin: the plain window's theme colours, or a palette per skin (FloatSkin), so 계기판 따라 dresses
 * them too. The round gauge skin has no palette of its own and draws these plain.
 */
final class FloatLayouts extends ClusterKit {
    static final int PILL=5,HERO=6,GEAR=7,DIAG=8,DIAL=9,SHIFT=10,TICK=11,FILLS=12,BARS=13,TWIN=14,WEDGE=15,TOWER=16,LAST=TOWER;
    /** 세로 띠 + RPM: after 음악 (FloatPanel.MUSIC = LAST + 1), so a saved shape number keeps its meaning. */
    static final int VRPM=LAST+2;
    /** 세로 캡슐: after 세로 띠 + RPM, so saved shape numbers keep their meaning. */
    static final int VCAP=LAST+3;
    /** VRPM geometry, base px: an 80 wide column of 60 high rows, the rpm bar in a 16 wide lane on the right (narrow, so CarPlay shows more). */
    private static final int VR_COL=80,VR_ROW=60,VR_LANE=16;
    /** TOWER: a 62 wide column (gear box, readings), the rpm in a 14 wide lane on the right. */
    private static final int TW_COL=62,TW_LANE=14;
    /** VCAP, base px: 88 wide; the top end (VC_TOP high) holds the first reading as a dial, rows in a 70 wide column with the rpm
     *  lane beside them, the bottom end (VC_END high) the gear. Screen-high like VRPM. */
    private static final int VC_W=88,VC_COL=70,VC_TOP=100,VC_END=48;
    static float vcRow(int n){return (vrH()-VC_TOP-VC_END)/Math.max(1,n-1);}
    /** Where the track goes while one plays (base px): 세로 띠 + RPM's box under its rows, 세로 캡슐's last two rows. */
    static float[] musicBox(int shape,int n){
        if(shape!=VCAP)return rect(shape,n,6);
        float R=vcRow(n);return new float[]{0,VC_TOP+(n-3)*R,VC_COL,VC_TOP+(n-1)*R};}
    /** VRPM fills the screen's height (472 of its 480 px, at any size): six rows up to VR_ROW high, then a box at least VR_BOX high
     *  for the rest: the track while one plays (with 음악 띠 on; FloatMusic.box, drawn by FloatPanel each frame), else the seventh reading. */
    private static final int VR_SCREEN=472,VR_BOX=90;
    /** The box shows the track (FloatPanel sets it before each draw). */
    static volatile boolean vrMusic;
    static float vrH(){return VR_SCREEN/FloatPanel.sizeK();}
    static float vrRow(){return Math.min(VR_ROW,(vrH()-8-VR_BOX)/6);}
    static float vrBox(){return 4+6*vrRow();}
    private static final FloatLayouts K=new FloatLayouts();
    protected void draw(Canvas c){}

    /** Cells shown: the pill has room for two. */
    static int used(int shape,int n){return shape==PILL?Math.min(n,2):n;}
    /** The cell counts a layout fills without a hole (the settings offer these only). */
    static int[] counts(int shape){return shape==VRPM?new int[]{7}:shape==VCAP?new int[]{6}:shape==PILL?new int[]{1,2}:shape==HERO||shape==DIAL?new int[]{1,4}:shape==TICK||shape==FILLS||shape==TWIN||shape==TOWER?new int[]{1,2,4}:new int[]{2,4};}
    private static int rows(int n){return Math.min(3,n-1);}
    static float w(int shape,int n){
        if(shape==VRPM)return VR_COL+VR_LANE;
        if(shape==VCAP)return VC_W;
        switch(shape){case PILL:return 44+used(shape,n)*81;case HERO:return rows(n)>0?248:140;case DIAL:return rows(n)>0?248:132;case SHIFT:return n*70;case TICK:return n*96;case FILLS:return 180;case BARS:return n*56+8;case TWIN:return Math.min(2,n)*116;case TOWER:return TW_COL+TW_LANE;default:return 248;}
    }
    static float h(int shape,int n){
        if(shape==VRPM||shape==VCAP)return vrH();
        switch(shape){case PILL:return 40;case HERO:return 112;case GEAR:return 112;case DIAG:return n>=4?144:72;case DIAL:return 112;case TICK:return 26;case FILLS:return n*30+8;case BARS:return 112;case TWIN:return (n+1)/2*92;case WEDGE:return n<=2?82:126;case TOWER:return 76+n*40;default:return 64;}
    }
    /** Cell i's rectangle in base px, or null when the layout does not show it. */
    static float[] rect(int shape,int n,int i){
        if(i>=used(shape,n))return null;float W=w(shape,n),H=h(shape,n);
        switch(shape){
            case VRPM:{if(!vrMusic){float R=(H-8)/7;return new float[]{0,4+i*R,VR_COL,4+(i+1)*R};}float R=vrRow();return i<6?new float[]{0,4+i*R,VR_COL,4+(i+1)*R}:new float[]{0,vrBox(),VR_COL,H-4};}
            case VCAP:{if(i==0)return new float[]{0,0,W,VC_TOP};float R=vcRow(n),y=VC_TOP+(i-1)*R;return new float[]{0,y,VC_COL,y+R};}
            case PILL:return new float[]{38+i*81,0,38+(i+1)*81,H};
            case HERO:return i==0?new float[]{0,0,140,H}:new float[]{140,6+(i-1)*32,W,6+i*32};
            case DIAL:return i==0?new float[]{0,0,132,H}:new float[]{132,8+(i-1)*30,W,8+i*30};
            case GEAR:return n<=2?new float[]{i%2==0?0:154,28,i%2==0?94:248,84}:new float[]{i%2==0?0:154,i<2?0:56,i%2==0?94:248,i<2?56:112};
            case DIAG:return new float[]{i%2==0?0:128,(i/2)*72,i%2==0?128:248,(i/2+1)*72};
            case TICK:return new float[]{i*96,0,(i+1)*96,H};
            case FILLS:return new float[]{0,4+i*30,W,34+i*30};
            case BARS:return new float[]{4+i*56,0,60+i*56,H};
            case TWIN:return new float[]{(i%2)*116,(i/2)*92,(i%2+1)*116,(i/2+1)*92};
            case WEDGE:return new float[]{(i%2)*124,34+(i/2)*44,(i%2+1)*124,78+(i/2)*44};
            case TOWER:return new float[]{0,72+i*40,TW_COL,112+i*40};
            default:return new float[]{i*70,0,(i+1)*70,H};
        }
    }

    // ---- this frame's palette -------------------------------------------------------------------------------------
    private int bg,edge,div,txt,mut,track,acc,box,boxInk;private Typeface face,bold;private boolean plain,greenRed,pix,vu;
    private static Typeface chakra(){return LambdaCluster.FACE!=null?LambdaCluster.FACE:Typeface.DEFAULT;}
    private static Typeface chakraBold(){return LambdaCluster.FACE_BOLD!=null?LambdaCluster.FACE_BOLD:Typeface.DEFAULT_BOLD;}
    private void palette(int skin,float af){
        plain=false;greenRed=true;pix=skin==FloatSkin.PIXEL;vu=skin==FloatSkin.VU;boolean day=FloatPanel.carDay();face=chakra();bold=chakraBold();box=0xffa8dcf2;boxInk=0xff061015;
        switch(skin){
            case FloatSkin.RACE:set(0xeb0e1316,0xff2a353c,0xfff2f6f8,0xff8fa0a8,0xff26323a,Theme.current().map(0xff5bc8f5));box=Theme.current().map(0xffa4d9ef);break;
            case FloatSkin.F1:set(0xed080a0c,0xff2a343b,0xffffffff,0xff8fa0a8,0xff1d2428,0xff2fe06a);box=0xffffffff;break;
            case FloatSkin.RETRO:set(0xf0060402,0xffb4500f,0xffffb347,0xffe8913a,0xff2a1606,0xffff9a2e);face=Typeface.MONOSPACE;bold=chakraBold();box=0xffb4500f;boxInk=0xff140800;greenRed=false;break;   // the digits in Chakra: the mono font spread "98 · 91"
            case FloatSkin.VFD:set(0xf0020a09,0x385ef2d2,0xff5ef2d2,0xe65ef2d2,0x1a5ef2d2,0xff5ef2d2);box=0xff5ef2d2;boxInk=0xff021210;greenRed=false;break;
            case FloatSkin.HUD:set(day?FloatSkin.HUD_DAY:0x40000000,0xff62ff8a,0xff62ff8a,0xb362ff8a,0x3362ff8a,0xff62ff8a);face=Typeface.MONOSPACE;bold=Typeface.MONOSPACE;box=0xff62ff8a;boxInk=0xff031a0a;greenRed=false;break;
            case FloatSkin.PIXEL:set(0xf0000000,0xffffffff,0xffffffff,0xffffd84a,0xff2a2a2a,0xff3ddc5a);face=Typeface.MONOSPACE;bold=Typeface.MONOSPACE;box=0xffffffff;boxInk=0xff000000;break;
            case FloatSkin.VU:set(0xf2ece0bc,0xff3a3226,0xff14110c,0xff5a4e3a,0xffd8c89c,0xffc8302a);box=0xff3a3226;boxInk=0xffece0bc;greenRed=false;break;
            case FloatSkin.NIGHT:set(day?0xf0000000:0xcc000000,0xff2b3134,day?0xffeef2f4:0xffc5ccd0,day?0xffb4bec2:0xff8a959a,0xff2b3134,Theme.current().map(0xff5bc8f5));face=Typeface.DEFAULT;bold=Typeface.DEFAULT;box=0xffc5ccd0;boxInk=0xff000000;greenRed=false;break;
            case FloatSkin.CARD:set(0xf01c1c1e,0xff3a3a3c,0xffffffff,0xff98989f,0xff3a3a3c,Theme.current().map(0xff5bc8f5));face=Typeface.DEFAULT;bold=Typeface.DEFAULT;box=0xffffffff;boxInk=0xff000000;greenRed=false;break;
            case FloatSkin.WHITE:set(0xf4f5f5f7,0xffc7c7cc,0xff1c1c1e,0xff6e6e73,0xffdcdce0,0xff1677e5);face=Typeface.DEFAULT;bold=Typeface.DEFAULT;box=0xff1c1c1e;boxInk=0xffffffff;greenRed=false;break;
            case FloatSkin.OEM:set(0xf0000000,0xff3c4044,0xffffffff,0xff8b9197,0xff23272b,0xff2f7fe0);face=Typeface.DEFAULT;bold=Typeface.DEFAULT;box=0xff2f7fe0;boxInk=0xffffffff;greenRed=false;break;
            default:plain=true;bg=FloatPanel.BG;edge=FloatPanel.EDGE;div=FloatPanel.DIV;txt=FloatPanel.TXT;mut=FloatPanel.MUT;track=FloatPanel.TRACK;acc=FloatPanel.ACC;
                face=Typeface.DEFAULT;bold=FloatPanel.VF;box=FloatPanel.ACC;boxInk=Look.onAccent();break;   // B: plain type, thin values, the accent box (Look)
        }
        if(!plain){div=(edge&0xffffff)|0x99000000;int al=Math.max(0,Math.min(255,Math.round((bg>>>24)*af)));bg=al<<24|bg&0xffffff;}
    }
    /** A skin's colours for the round gauge (원형 게이지): body, edge, ink, muted, track, accent into o (FloatPanel's, no new array). */
    static void skinColours(int skin,float af,int[] o){K.palette(skin,af);o[0]=K.bg;o[1]=K.edge;o[2]=K.txt;o[3]=K.mut;o[4]=K.track;o[5]=K.acc;}
    private void frame(Canvas c,float l,float t,float r2,float b,float th){fill(c,l,t,r2,t+th,edge);fill(c,l,b-th,r2,b,edge);fill(c,l,t,l+th,b,edge);fill(c,r2-th,t,r2,b,edge);}
    private void set(int b,int e,int t,int m,int tr,int a){bg=b;edge=e;txt=t;mut=m;track=tr;acc=a;}
    private int warn(int lv,int normal){return FloatSkin.warn(lv,normal,FloatSkin.light(FloatPanel.skinNow()));}

    private void body(Canvas c,float w,float h,float k,float rad){
        if(pix){fill(c,0,0,w,h,bg);int o=Math.max(1,Math.round(k));frame(c,2*o,2*o,w-2*o,h-2*o,2*o);frame(c,6*o,6*o,w-6*o,h-6*o,o);return;}   // the 8-bit dialog box
        if(plain&&rad<0){FloatPanel.outline(c,w,h,k,bg,edge);return;}
        float rr=rad<0?6*k:rad;round(c,0,0,w,h,rr,bg);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(vu?2.5f*k:1);p.setColor(edge);float o=vu?1.25f*k:.5f;r.set(o,o,w-o,h-o);c.drawRoundRect(r,rr,rr,p);p.setStyle(Paint.Style.FILL);   // 카세트: a dark rim, the ivory plate on a light map
    }
    private String nm(FloatSkin.Cell d){return pix?d.en:d.name;}
    /** A name: shrinks to fit like fit, and on the 8-bit font takes its short form, then is cut. */
    private void fitName(Canvas c,String s,float x,float y,float size,float max,int col,Paint.Align al,Typeface tf){
        if(pix){pix(c,s,x,y,size,max,col,al,true,0);return;}fit(c,s,x,y,size,max,col,al,tf);}
    /** The smallest a 4-wheel cell's four numbers may come out (px, at 보통 and smaller; scaled up with the larger sizes): under it the cell shows its lowest wheel alone. */
    static final float QMIN=11;
    /** A 4-wheel cell whose four numbers would come out under QMIN in size x max: it shows "RL 34" instead, with its bar and warning. */
    private void narrow(FloatSkin.Cell d,float size,float max,float k){
        if(d.quad==null)return;
        boolean small;if(pix)small=(d.val.length()*6-1)*2>max;   // under the 8-bit font's 2 px dots
        else{float w=width(d.val,size,bold);small=w>max&&size*max/w<Math.max(QMIN,QMIN*k);}   // 11 px at the least, whatever the size
        if(small)compact(d);}
    private static void compact(FloatSkin.Cell d){if(d.quad==null)return;d.val=d.qmin;d.f=d.qf;d.lv=d.qlv;d.quad=null;}
    /** 배터리 종합 in a slot tall enough for its line: the voltage at y (size px) and the line at ly, l..rr; the mark ends the name's line (ny). */
    private void bat(Canvas c,FloatSkin.Cell d,float l,float rr,float ny,float y,float size,float ly,float ls,float k,Paint.Align al){
        if(pix)size=Math.min(size,size>30*k?size:14*k);   // 8-bit: two dots a pixel, clear of the name
        vu(c,d,al==Paint.Align.LEFT?l:rr,y,size,rr-l,k,al);float a=FloatPanel.amps(d.bat),mh=9*k;
        if(a!=0)BatteryMark.draw(c,p,al==Paint.Align.LEFT?rr-mh*.4f:l+mh*.4f,ny+k,mh,a>0,a>0?acc:txt);
        if(pix)batPix(c,d.bat,l,rr,ly,k,txt);else FloatPanel.batLine(c,d.bat,l,rr,ly,ls,txt,face);}
    /** The line in the 8-bit font (it has no ~ or °): the first of these that fits at its longest: all three, charge and current, whole amperes, the charge. */
    static void batPix(Canvas c,Telemetry.Sample[] q,float l,float rr,float y,float k,int ink){
        FloatPanel.batTexts(q);String s=FloatPanel.BT[0].replace("~","").replace("—","--"),a=FloatPanel.BT[1].replace("—","--"),t=FloatPanel.BT[2].replace("°","C").replace("—","--");
        int sc=Math.max(1,Math.round(k)),room=(int)(rr-l);while(sc>1&&(14*6+12)*sc>room)sc--;   // 100% -000.0A -00C
        boolean three=(15*6+6)*sc<=room;if(!three&&(11*6+4)*sc>room){float v=FloatPanel.amps(q);if(!a.startsWith("--"))a=Telemetry.format("%+.0f",v)+"A";if((9*6+4)*sc>room)a="";}
        K.pixel(c,s,l,y-7*sc,sc,ink);if(!a.isEmpty()){float w=(a.length()*6-1)*sc,e=three?(l+s.length()*6*sc+rr-(t.length()*6-1)*sc)/2+w/2:rr;K.pixel(c,a,e-w,y-7*sc,sc,ink);}
        if(three)K.pixel(c,t,rr-(t.length()*6-1)*sc,y-7*sc,sc,ink);}
    /** Text, or for the 8-bit skin PixelCluster's 5 x 7 font at the nearest whole scale (degree signs dropped, ▲ as HI). */
    private void t(Canvas c,String s,float x,float y,float size,int col,Paint.Align al,Typeface tf){if(pix)pix(c,s,x,y,size,Float.MAX_VALUE,col,al);else text(c,s,x,y,size,col,al,tf);}
    private float pix(Canvas c,String s,float x,float y,float size,float max,int col,Paint.Align al){return pix(c,s,x,y,size,max,col,al,false,0);}
    /** name: a name may take its short form (FloatSkin.shortEn) and then be cut; anything else only shrinks, down to one pixel a dot. */
    /** wl: the letters of a number's longest text (0 for none): its dots come from that. Returns the width it takes, where the unit follows. */
    private float pix(Canvas c,String s,float x,float y,float size,float max,int col,Paint.Align al,boolean name,int wl){
        s=s.replace("°","").replace("▲ ","HI").replace("▲","HI");int sc=Math.max(1,Math.round(size/7f));
        if(name&&(s.length()*6-1)*sc>max)s=FloatSkin.shortEn(s);
        if(!name&&s.length()*6-1>max)s=s.replace("•","");   // the driving clutch's dot gives way first (클러치 슬립, 12-11)
        if(!name&&s.length()*6-1>max)s=FloatPanel.kilo(s,max);   // not even at one dot a pixel: 2400·5050 rpm as 2.4·5.1, else 24·51
        while(sc>1&&(Math.max(wl,s.length())*6-1)*sc>max)sc--;int fits=(int)((max+sc)/(6*sc));
        if(max<Float.MAX_VALUE&&fits<s.length()){if(name)s=s.substring(0,Math.max(1,fits));else cuts++;}
        float w=(s.length()*6-1)*sc,fw=Math.max(w,Math.min((wl*6-1)*sc,max)),x0=al==Paint.Align.CENTER?x-w/2:al==Paint.Align.RIGHT?x-w:x;if(wl>0){own=sc;ownX=x0;}pixel(c,s,x0,y-7*sc,sc,col);return fw;}
    private void pixel(Canvas c,String s,float x,float y,int sc,int col){
        float x0=Math.round(x),y0=Math.round(y);p.setStyle(Paint.Style.FILL);p.setColor(col);
        for(int i=0;i<s.length();i++){int g=PixelCluster.glyph(s.charAt(i));if(g==0)continue;
            for(int rw=0;rw<7;rw++){int bits=PixelCluster.FONT_BITS[g*7+rw];for(int bt=0;bt<5;bt++)if((bits&(16>>bt))!=0){float px=x0+(i*6+bt)*sc,py=y0+rw*sc;c.drawRect(px,py,px+sc,py+sc,p);}}}
    }
    /** Values drawn wider than their room (8-bit at its smallest dots); the fit test wants none. */
    static int cuts;
    /** The size and left edge of the last number drawn in own digits (8-bit dots, seven segments), which no text call shows; for the tests. */
    static float own,ownX;
    private void fit(Canvas c,String s,float x,float y,float size,float max,int col,Paint.Align al,Typeface tf){
        if(pix){pix(c,s,x,y,size,max,col,al);return;}
        float w=width(s,size,tf);if(w>max&&w>0)size*=max/w;text(c,s,x,y,size,col,al,tf);}
    /** fit() for a number: sized for its longest text wide (null: s alone), so it keeps its size as the digits come and go. */
    private void fitVal(Canvas c,String s,String wide,float x,float y,float size,float max,int col,Paint.Align al,Typeface tf){
        if(pix){pix(c,s,x,y,size,max,col,al,false,wide==null?0:wide.replace("°","").length());return;}
        float w=width(s,size,tf);if(wide!=null)w=Math.max(w,width(wide,size,tf));if(w>max&&w>0)size*=max/w;text(c,s,x,y,size,col,al,tf);}
    /** A value with its unit, sized for the value's longest text (d.wide), whose room the unit follows: size and unit stay put. LEFT starts at x (the name's left line), RIGHT ends (the unit) at x; the value shrinks to max px. */
    private void vu(Canvas c,FloatSkin.Cell d,float x,float y,float size,float max,float k,Paint.Align al){
        float us=Math.max(7*k,size*.36f),uw=d.unit.isEmpty()?0:width(d.unit,us,face)+3*k;narrow(d,size,max-uw,k);
        String unit=d.unit;if(uw>0&&d.val==d.qmin&&!pix&&width(d.val,Math.min(size,Math.max(QMIN,QMIN*k)),bold)+uw>max){unit="";uw=0;}   // "RL 33" keeps its size, the unit gives way
        float vs=size,vw=width(d.val,vs,bold);if(d.wide!=null)vw=Math.max(vw,width(d.wide,vs,bold));if(vw>max-uw&&vw>0){vs*=(max-uw)/vw;vw=max-uw;}   // the number gives way, the unit keeps its size (owner 12-22, 안 C)
        int col=warn(d.lv,txt);
        if(pix){int wl=d.wide==null?0:d.wide.length();String un=d.unit.replace("°","");float uw2=un.isEmpty()?0:(un.length()*6-1)+3;
            if(uw2>0&&Math.max(wl,d.val.length())*6-1>max-uw2){un="";uw2=0;}   // the value whole at one dot a pixel: the unit gives way
            if(al==Paint.Align.RIGHT){if(uw2>0)pix(c,un,x,y,7,Float.MAX_VALUE,mut,Paint.Align.RIGHT);pix(c,d.val,x-uw2,y,size,max-uw2,col,Paint.Align.RIGHT,false,wl);}
            else{float w=pix(c,d.val,x,y,size,max-uw2,col,Paint.Align.LEFT,false,wl);if(uw2>0)pix(c,un,x+w+3,y,7,Float.MAX_VALUE,mut,Paint.Align.LEFT);}return;}
        if(al==Paint.Align.RIGHT){text(c,unit,x,y,us,mut,Paint.Align.RIGHT,face);text(c,d.val,x-uw,y,vs,col,Paint.Align.RIGHT,bold);}
        else{text(c,d.val,x,y,vs,col,Paint.Align.LEFT,bold);text(c,unit,x+vw+3*k,y,us,mut,Paint.Align.LEFT,face);}
    }
    /** The peak (최고값) on a reading's name line, at the other end from the name, l..r the line (nameLeft: the name starts
     *  at l). Drawn only where name and peak both fit: the name is kept in the bitmap layer, nothing may cover it. */
    private void peakTag(Canvas c,FloatSkin.Cell a,float l,float r,float y,float ns,boolean nameLeft,float k,Typeface nf){
        if(!pix&&!Float.isNaN(a.tilt)){float nw=width(nm(a),ns,nf)+5*k,mw=Math.min(14*k,ns*1.4f);if(nw+mw<=r-l)GradeMark.draw(c,p,nameLeft?l+nw+mw:r-nw,y,mw,a.tilt,mut);return;}   // 경사: its mark beside the name, it has no peak
        if(a.pk==null)return;String s="▲ "+a.pk,name=nm(a);float ps=Math.max(7*k,ns-k);
        float nw=pix?(name.length()*6-1)*Math.max(1,Math.round(ns/7f)):width(name,ns,nf);
        float pw=pix?(s.replace("▲ ","HI").replace("°","").length()*6-1)*Math.max(1,Math.round(ps/7f)):width(s,ps,face);
        if(Math.min(nw,r-l)+pw+6*k>r-l)return;
        t(c,s,nameLeft?r:l,y,ps,mut,nameLeft?Paint.Align.RIGHT:Paint.Align.LEFT,face);}
    /** The peak on a 270 degree dial (135..405): a tick across the ring, and its figure between hub and value. */
    private void ringPeak(Canvas c,FloatSkin.Cell a,float cx,float cy,float rad,float k){
        if(a.pk==null||Float.isNaN(a.pf))return;double an=Math.toRadians(135+270*Math.max(0,Math.min(1,a.pf)));
        line(c,cx+(float)Math.cos(an)*(rad-4*k),cy+(float)Math.sin(an)*(rad-4*k),cx+(float)Math.cos(an)*(rad+4*k),cy+(float)Math.sin(an)*(rad+4*k),2*k,plain?0xffffffff:txt);
        fit(c,"▲ "+a.pk,cx,cy+16*k,8*k,40*k,mut,Paint.Align.CENTER,face);}
    private void bar(Canvas c,FloatSkin.Cell d,float x,float y,float w,float h,float k,boolean peak){
        if(pix){int nb=Math.max(4,Math.round(w/(9*k)));float bw=w/nb,hh=Math.max(h,4*k);boolean has=!Float.isNaN(d.f)&&d.bar;float fc=has?Math.max(0,Math.min(1,d.f)):0;   // HP blocks, lit from the bar's start
            for(int i=0;i<nb;i++){boolean lt=FloatSkin.lit(i,nb,fc,d.zero,has);if(pass==ALL||pass==STAT||lt)fill(c,Math.round(x+i*bw),Math.round(y),Math.round(x+(i+1)*bw-2*k),Math.round(y+hh),lt&&pass!=STAT?(i>=nb*.8f?0xffff3d3d:acc):track);}return;}
        if(pass!=DYN)fill(c,x,y,x+w,y+h,track);if(pass==STAT||Float.isNaN(d.f)||!d.bar)return;float f=Math.max(0,Math.min(1,d.f)),z=d.zero,a=Math.min(z,f),b=Math.max(z,f);
        fill(c,x+w*a,y,Math.max(x+w*b,x+w*a+2),y+h,warn(d.lv,acc));
        if(d.rpm)ColdRpm.hbar(c,x,y,x+w,y+h,8000,Math.max(k,h*.5f));   // 냉간 한계 (rpm as a cell)
        if(peak&&d.pk!=null&&!Float.isNaN(d.pf)){float px=x+w*Math.max(0,Math.min(1,d.pf));fill(c,px-k,y-2*k,px+k,y+h+2*k,plain?0xffffffff:txt);}
    }
    /** The rpm as a lit column (l..rr, from b up to t): the skin's accent, amber near the top, red at the redline end; the track
     *  is kept, the lit part drawn each frame. */
    private void lane(Canvas c,float l,float rr,float t,float b,float k,boolean rOk,float rf,boolean st,boolean dy){
        int segs=Math.max(8,Math.round((b-t)/(9*k)));float sh=(b-t)/segs;
        if(st)fill(c,l-4*k,t,l-4*k+1,b,div);
        for(int i=0;i<segs;i++){boolean on=dy&&rOk&&(i+.5f)/segs<rf;if(!on&&!st)continue;   // the kept part has every segment unlit: one lit then left a hole when the revs fell
            float f=(i+.5f)/segs,y1=b-(i+1)*sh+k,y2=b-i*sh-k;fill(c,l,y1,rr,y2,on?(f<.7f?acc:warn(f<.85f?1:2,0)):track);}
        if(dy)ColdRpm.vbar(c,l,t,rr,b,8000,2*k);   // 냉간 한계 on the Tiles.fraction(0, ..) scale (0..8000), drawn each frame
    }
    private int led(int i,int n){float t=(i+.5f)/n;if(greenRed)return t<.45f?0xff2fe06a:t<.8f?0xffff3b3b:0xff4aa8ff;return t<.6f?acc:warn(t<.85f?1:2,0);}

    /** Draws layout shape at 0,0 with cells d[0..], the rpm fraction and the gear's text. */
    static void draw(Canvas c,int shape,int n,float k,int skin,float af,FloatSkin.Cell[] d,float rpm,String gear){draw(c,shape,n,k,skin,af,d,rpm,gear,ALL);}
    /** Partial redraw: STAT draws only what does not move (body, scale, ticks, names) for FloatPanel to keep as a bitmap, DYN only what
     *  does (values, filled arcs, needle, peaks); ALL both. Shapes that do not split draw everything on ALL and STAT, nothing on DYN. */
    static final int ALL=0,STAT=1,DYN=2;
    /** Shapes whose drawing is split into STAT and DYN (the others are drawn whole every frame). */
    static boolean splits(int shape){return shape==VRPM||true;}
    static void draw(Canvas c,int shape,int n,float k,int skin,float af,FloatSkin.Cell[] d,float rpm,String gear,int pass){
        K.pass=splits(shape)?pass:pass==DYN?-1:ALL;if(K.pass<0)return;
        try{K.drawImpl(c,shape,n,k,skin,af,d,rpm,gear);}finally{K.pass=ALL;}}
    private int pass=ALL;
    private void drawImpl(Canvas c,int shape,int n,float k,int skin,float af,FloatSkin.Cell[] d,float rpm,String gear){
        palette(skin,af);boolean st=pass!=DYN,dy=pass!=STAT;   // partial redraw: st = what is kept as a bitmap, dy = what is drawn each frame
        float W=w(shape,n)*k,H=h(shape,n)*k;int u=used(shape,n);boolean rOk=!Float.isNaN(rpm);float rf=rOk?Math.max(0,Math.min(1,rpm)):0;
        switch(shape){
        case PILL:{   // a short pill: gear in a ring that fills with rpm, then up to two values
            float cx=20*k,cy=20*k;
            if(st){body(c,W,H,k,H/2);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3*k);p.setColor(track);c.drawCircle(cx,cy,14*k,p);p.setStyle(Paint.Style.FILL);}
            if(dy){if(rOk){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3*k);r.set(cx-14*k,cy-14*k,cx+14*k,cy+14*k);p.setColor(rf>.85f?0xffff4b3c:acc);p.setStrokeCap(Paint.Cap.ROUND);c.drawArc(r,-90,KeyPath.arc(Math.max(1,360*rf)),false,p);p.setStrokeCap(Paint.Cap.BUTT);p.setStyle(Paint.Style.FILL);}
                fit(c,gear,cx,cy+6*k,17*k,22*k,txt,Paint.Align.CENTER,bold);r.set(cx-14*k,cy-14*k,cx+14*k,cy+14*k);ColdRpm.arc(c,r,-90,360,8000,8000,3*k,1.5f*k);}   // 냉간 한계 on the rpm ring
            for(int i=0;i<u;i++){float x=(44+i*81)*k;
                if(st){if(i>0)fill(c,x-7*k,9*k,x-6*k,31*k,div);fitName(c,nm(d[i]),x,14*k,7.5f*k,72*k,mut,Paint.Align.LEFT,Typeface.DEFAULT);}
                if(dy){vu(c,d[i],x,33*k,16*k,72*k,k,Paint.Align.LEFT);peakTag(c,d[i],x,x+72*k,14*k,7.5f*k,true,k,Typeface.DEFAULT);}}
            break;}
        case HERO:case DIAL:{   // one big reading on the left (a bar, or a round 270 degree dial with a needle), the next three as rows
            FloatSkin.Cell a=d[0];boolean dial=shape==DIAL;float lw=(dial?132:140)*k;if(dial)compact(a);   // a dial has no room for four wheels: the lowest one, on its needle
            if(st){body(c,W,H,k,-1);if(dial)fitName(c,nm(a),66*k,(pix?101:104)*k,9*k,56*k,mut,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);   // the dial's name at the bottom, under its opening
                else fitName(c,nm(a),12*k,20*k,10*k,lw*.55f,mut,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);}
            if(dy&&!dial&&!pix&&!Float.isNaN(a.tilt))GradeMark.draw(c,p,lw-12*k,20*k,18*k,a.tilt,mut);
            if(dy&&!dial&&a.pk!=null)t(c,"▲ "+a.pk,lw-12*k,20*k,8.5f*k,mut,Paint.Align.RIGHT,face);
            if(!dial&&a.bat!=null){if(dy)bat(c,a,12*k,128*k,20*k,62*k,34*k,86*k,12*k,k,Paint.Align.LEFT);}
            else if(!dial){if(dy)vu(c,a,12*k,66*k,34*k,116*k,k,Paint.Align.LEFT);bar(c,a,12*k,84*k,116*k,6*k,k,true);}
            else{float cx=66*k,cy=54*k,rad=44*k;r.set(cx-rad,cy-rad,cx+rad,cy+rad);   // 270 degrees open at the bottom, from low left (135) round to low right
                if(st){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(6*k);p.setColor(track);c.drawArc(r,135,270,false,p);p.setStyle(Paint.Style.FILL);
                    for(int i=0;i<=10;i++){double an=Math.toRadians(135+27*i);float r1=rad-9*k,r2=rad-(i%5==0?15:12)*k;line(c,cx+(float)Math.cos(an)*r1,cy+(float)Math.sin(an)*r1,cx+(float)Math.cos(an)*r2,cy+(float)Math.sin(an)*r2,k,mut);}}
                if(dy){boolean has=!Float.isNaN(a.f);float f=has?Math.max(0,Math.min(1,a.f)):0;
                    if(has){float lo=Math.min(a.zero,f),hi=Math.max(a.zero,f);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(6*k);p.setColor(warn(a.lv,acc));KeyPath.dialArc(c,r,135+270*lo,135+270*hi,rad,p);p.setStyle(Paint.Style.FILL);}
                    if(a.rpm)ColdRpm.arc(c,r,135,270,8000,8000,6*k,1.5f*k);   // 냉간 한계 (rpm as the dial)
                    if(a.pk!=null&&!Float.isNaN(a.pf)){double an=Math.toRadians(135+270*Math.max(0,Math.min(1,a.pf)));line(c,cx+(float)Math.cos(an)*(rad-4*k),cy+(float)Math.sin(an)*(rad-4*k),cx+(float)Math.cos(an)*(rad+4*k),cy+(float)Math.sin(an)*(rad+4*k),2*k,plain?0xffffffff:txt);}
                    if(has){double an=Math.toRadians(135+270*f);p.setStrokeCap(Paint.Cap.ROUND);line(c,cx,cy,cx+(float)Math.cos(an)*(rad-6*k),cy+(float)Math.sin(an)*(rad-6*k),2*k,0xffff6b5b);p.setStrokeCap(Paint.Cap.BUTT);}
                    dot(c,cx,cy,4*k,0xffff6b5b);fitVal(c,a.val,a.wide,cx,cy+33*k,13*k,40*k,warn(a.lv,txt),Paint.Align.CENTER,bold);   // in the opening under the hub, where the needle never goes
                    if(a.pk!=null)fit(c,"▲ "+a.pk,lw-8*k,(pix?101:104)*k,8*k,pix?36*k:28*k,mut,Paint.Align.RIGHT,face);}}   // the peak bottom right, clear of the ring
            int rows=rows(n);if(st&&rows>0)fill(c,lw,10*k,lw+1,H-10*k,div);
            for(int i=1;i<=rows;i++){FloatSkin.Cell b=d[i];float y=(dial?10+(i-1)*30:12+(i-1)*32)*k,x=lw+10*k,rr=W-(dial?10:12)*k,ns=(pix?8:dial?10:9.5f)*k,vs=(pix&&!dial?7:15)*k;   // 8-bit: one dot a pixel, so name, value and blocks fit the 32 px row
                String nb=nm(b);float ny=y+(dial?(pix?9:11):(pix?8:9))*k;if(st)fitName(c,nb,x,ny,ns,rr-x,mut,Paint.Align.LEFT,Typeface.DEFAULT);   // the name on top, the value under it at the right
                if(dy){float uw=b.unit.isEmpty()?0:width(b.unit,vs,bold)+4*k;narrow(b,vs,rr-x-uw,k);}
                if(!dial)bar(c,b,x,y+(pix?23:27)*k,rr-x,2*k,k,true);   // before the value: a descender (psi's p) lies over the bar's track the same way kept or drawn whole
                if(dy){String us=b.unit.isEmpty()?"":" "+b.unit;fitVal(c,b.val+us,b.wide==null?null:b.wide+us,rr,y+(pix?dial?25:20:24)*k,vs,rr-x,warn(b.lv,txt),Paint.Align.RIGHT,bold);
                if(dial)peakTag(c,b,x,rr,ny,ns,true,k,Typeface.DEFAULT);}}   // on 큰 값 + 목록 the bar carries the peak
            break;}
        case GEAR:{   // the race screen's gear box in the middle, an rpm line over it, a reading in each corner
            if(st){body(c,W,H,k,-1);fill(c,94*k,18*k,154*k,96*k,box);fill(c,94*k,10*k,154*k,13*k,track);}
            if(dy){fit(c,gear,124*k,78*k,58*k,54*k,boxInk,Paint.Align.CENTER,bold);if(rOk)fill(c,94*k,10*k,94*k+60*k*rf,13*k,rf>.85f?0xffff4b3c:acc);}
            if(dy)ColdRpm.hbar(c,94*k,10*k,154*k,13*k,8000,2*k);   // 냉간 한계 on the rpm line
            for(int i=0;i<Math.min(4,n);i++){boolean left=i%2==0;float x=(left?10:238)*k,y=(n<=2?36:i<2?10:62)*k;Paint.Align al=left?Paint.Align.LEFT:Paint.Align.RIGHT;
                if(st)fitName(c,nm(d[i]),x,y+11*k,8*k,76*k,mut,al,Typeface.DEFAULT);if(dy){vu(c,d[i],x,y+34*k,20*k,78*k,k,al);peakTag(c,d[i],left?x:x-76*k,left?x+76*k:x,y+11*k,8*k,left,k,Typeface.DEFAULT);}}
            break;}
        case DIAG:{   // the N logo's slant splits each band: a big reading left, the next one right
            if(st)body(c,W,H,k,-1);
            for(int b=0;b*2<n&&b<2;b++){float y=b*72*k;FloatSkin.Cell a=d[b*2];
                if(st){if(b>0)fill(c,8*k,y,W-8*k,y+1,div);fitName(c,nm(a),12*k,y+18*k,9*k,60*k,mut,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);}
                if(a.bat!=null){if(dy)bat(c,a,12*k,108*k,y+18*k,y+46*k,26*k,y+63*k,11*k,k,Paint.Align.LEFT);}
                else{if(dy){if(a.pk!=null)t(c,"▲ "+a.pk,112*k,y+18*k,8*k,mut,Paint.Align.RIGHT,face);vu(c,a,12*k,y+52*k,28*k,100*k,k,Paint.Align.LEFT);}bar(c,a,12*k,y+60*k,96*k,3*k,k,true);}
                if(b*2+1<n){FloatSkin.Cell e=d[b*2+1];
                    if(st){line(c,138*k,y+8*k,118*k,y+64*k,2*k,acc);fitName(c,nm(e),236*k,y+18*k,9*k,80*k,mut,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);}
                    if(e.bat!=null){if(dy)bat(c,e,150*k,236*k,y+18*k,y+46*k,24*k,y+63*k,11*k,k,Paint.Align.RIGHT);continue;}
                    if(dy){vu(c,e,236*k,y+52*k,26*k,86*k,k,Paint.Align.RIGHT);peakTag(c,e,150*k,236*k,y+18*k,9*k,false,k,Typeface.DEFAULT_BOLD);}bar(c,e,150*k,y+60*k,86*k,3*k,k,true);}}
            break;}
        case TICK:{   // one thin line: name, value, a hair of a bar
            if(st)body(c,W,H,k,-1);
            for(int i=0;i<n;i++){FloatSkin.Cell a=d[i];float x=i*96*k;if(st&&i>0)fill(c,x,6*k,x+1,H-6*k,div);
                if(pix){float vm=Math.max(31*k,30);if(st)fitName(c,nm(a),x+8*k,16*k,7*k,76*k-vm-4,mut,Paint.Align.LEFT,Typeface.DEFAULT);if(dy){narrow(a,7*k,vm,k);fitVal(c,a.val,a.wide,x+86*k,16*k,7*k,vm,warn(a.lv,txt),Paint.Align.RIGHT,bold);}continue;}   // 8-bit dots do not shrink under one pixel: the value keeps 31 (1000 rpm at two dots)   // 8-bit: one pixel size, no unit, no bar (the frame is there)
                if(st)fitName(c,nm(a),x+8*k,16*k,7.5f*k,34*k,mut,Paint.Align.LEFT,Typeface.DEFAULT);if(dy)vu(c,a,x+90*k,17*k,13*k,48*k,k,Paint.Align.RIGHT);bar(c,a,x+8*k,21*k,82*k,2*k,k,true);}
            break;}
        case FILLS:{   // rows whose ground fills with the reading (the name sits on the fill, so it is drawn each frame)
            if(st)body(c,W,H,k,-1);
            for(int i=0;i<n;i++){FloatSkin.Cell a=d[i];float y=(4+i*30)*k,l=8*k,rr=W-8*k;if(st)fill(c,l,y+3*k,rr,y+27*k,track);if(!dy)continue;
                narrow(a,14*k,60*k,k);   // before the fill: the lowest wheel fills the row
                if(!Float.isNaN(a.f)&&a.bar){float f=Math.max(0,Math.min(1,a.f)),lo=Math.min(a.zero,f),hi=Math.max(a.zero,f);int col=warn(a.lv,acc);
                    fill(c,l+(rr-l)*lo,y+3*k,Math.max(l+(rr-l)*hi,l+(rr-l)*lo+2),y+27*k,col&0xffffff|0x55000000);float e=l+(rr-l)*f;fill(c,e-k,y+3*k,e+k,y+27*k,col);}
                if(a.rpm)ColdRpm.hbar(c,l,y+3*k,rr,y+27*k,8000,0);   // 냉간 한계 (rpm as a row)
                if(a.pk!=null&&!Float.isNaN(a.pf)){float e=l+(rr-l)*Math.max(0,Math.min(1,a.pf));fill(c,e-.5f*k,y+3*k,e+.5f*k,y+27*k,plain?0xffffffff:txt);}   // the peak, a hairline across the row
                fitName(c,nm(a),l+8*k,y+19*k,9*k,66*k,txt,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);vu(c,a,rr-8*k,y+20*k,14*k,76*k,k,Paint.Align.RIGHT);}
            break;}
        case BARS:{   // a standing bar per reading, the value under it
            if(st)body(c,W,H,k,-1);for(int i=0;i<n;i++)compact(d[i]);   // a bar 50 px wide: four wheels become the lowest, on the bar
            for(int i=0;i<n;i++){FloatSkin.Cell a=d[i];float cx=(32+i*56)*k,t0=10*k,b0=66*k;
                if(st){fill(c,cx-8*k,t0,cx+8*k,b0,track);for(int j=0;j<=4;j++){float ty=b0-(b0-t0)*j/4;fill(c,cx+11*k,ty,cx+(j%2==0?17:14)*k,ty+1,mut);}
                    fitName(c,nm(a)+(a.unit.isEmpty()?"":" "+a.unit.replace("°","")),cx,101*k,7.5f*k,52*k,mut,Paint.Align.CENTER,Typeface.DEFAULT);}
                if(dy){if(!Float.isNaN(a.f)&&a.bar){float f=Math.max(0,Math.min(1,a.f)),lo=Math.min(a.zero,f),hi=Math.max(a.zero,f),yb=b0-(b0-t0)*lo;fill(c,cx-8*k,Math.min(b0-(b0-t0)*hi,yb-2),cx+8*k,yb,warn(a.lv,acc));}
                    if(a.pk!=null&&!Float.isNaN(a.pf)){float py=b0-(b0-t0)*Math.max(0,Math.min(1,a.pf));fill(c,cx-10*k,py-k,cx+10*k,py+k,plain?0xffffffff:txt);}   // the peak, a bar across
                    if(a.rpm)ColdRpm.vbar(c,cx-8*k,t0,cx+8*k,b0,8000,2*k);   // 냉간 한계 (rpm as a bar)
                    fitVal(c,a.val,a.wide,cx,86*k,15*k,50*k,warn(a.lv,txt),Paint.Align.CENTER,bold);}}
            break;}
        case TWIN:{   // a 270 degree dial with a needle per reading (open at the bottom like the round gauges): the value in the opening, name and unit under it
            if(st)body(c,W,H,k,-1);for(int i=0;i<n;i++)compact(d[i]);   // as 세로 막대: the lowest wheel, on the needle
            for(int i=0;i<n;i++){FloatSkin.Cell a=d[i];float cx=((i%2)*116+58)*k,cy=((i/2)*92+40)*k,rad=34*k;r.set(cx-rad,cy-rad,cx+rad,cy+rad);
                if(st){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(5*k);p.setColor(track);c.drawArc(r,135,270,false,p);p.setStyle(Paint.Style.FILL);
                    fitName(c,nm(a)+(a.unit.isEmpty()||nm(a).endsWith(" "+a.unit)?"":" "+a.unit),cx,cy+(pix?42:46)*k,8*k,104*k,mut,Paint.Align.CENTER,Typeface.DEFAULT);}   // 8-bit: clear of the dialog's inner line
                if(!dy)continue;
                boolean has=!Float.isNaN(a.f);float f=has?Math.max(0,Math.min(1,a.f)):0;
                if(has){float lo=Math.min(a.zero,f),hi=Math.max(a.zero,f);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(5*k);p.setColor(warn(a.lv,acc));KeyPath.dialArc(c,r,135+270*lo,135+270*hi,rad,p);p.setStyle(Paint.Style.FILL);}
                if(a.rpm)ColdRpm.arc(c,r,135,270,8000,8000,5*k,1.5f*k);   // 냉간 한계 (rpm as a dial)
                if(has){double an=Math.toRadians(135+270*f);line(c,cx,cy,cx+(float)Math.cos(an)*(rad-7*k),cy+(float)Math.sin(an)*(rad-7*k),2*k,0xffff6b5b);}
                ringPeak(c,a,cx,cy,rad,k);dot(c,cx,cy,3*k,0xffff6b5b);
                fitVal(c,a.val,a.wide,cx,cy+31*k,14*k,44*k,warn(a.lv,txt),Paint.Align.CENTER,bold);}   // under the hub, between the ring's ends, where the needle never goes
            break;}
        case WEDGE:{   // rpm as a row of bars that grow to the right, the gear at its end, readings under it
            if(st)body(c,W,H,k,-1);int seg=24;
            for(int i=0;i<seg;i++){float x=(10+i*7.75f)*k,hh=(4+14f*i/(seg-1))*k;boolean on=rOk&&(i+.5f)/seg<rf;if(pass!=STAT)fill(c,x,26*k-hh,x+5.75f*k,26*k,on?led(i,seg):track);}   // drawn each frame: the bars sit between pixels, a lit one over a kept track would blend at its edges
            if(dy){float cf=ColdRpm.at(8000);if(!Float.isNaN(cf)){float x=(10+Math.round(cf*seg)*7.75f-1)*k;ColdRpm.mark(c,x-k,4*k,x+k,28*k);}}   // 냉간 한계: a line between the bars (a tint over the wedge read as a block)
            if(dy)fit(c,gear,238*k,27*k,(pix?14:26)*k,36*k,txt,Paint.Align.RIGHT,bold);
            for(int i=0;i<n;i++){FloatSkin.Cell a=d[i];float x=(i%2)*124*k,y=(34+(i/2)*44)*k;
                if(st){if(i%2==1)fill(c,x,y+6*k,x+1,y+38*k,div);if(i>=2&&i%2==0)fill(c,8*k,y,W-8*k,y+1,div);fitName(c,nm(a),x+12*k,y+13*k,8*k,100*k,mut,Paint.Align.LEFT,Typeface.DEFAULT);}
                if(dy){vu(c,a,x+12*k,y+35*k,19*k,100*k,k,Paint.Align.LEFT);peakTag(c,a,x+12*k,x+112*k,y+13*k,8*k,true,k,Typeface.DEFAULT);}}
            break;}
        case VRPM:{   // 세로 띠 + RPM: six readings stacked, the rpm as a lit column the window's height on the right
            if(st)body(c,W,H,k,-1);
            lane(c,(VR_COL+3)*k,(VR_COL+VR_LANE-5)*k,8*k,H-8*k,k,rOk,rf,st,dy);
            boolean even=n>6&&!vrMusic;   // no track: seven even rows (the box under six left a gap above the seventh)
            float R=even?(vrH()-8)/7:vrRow(),rk=k*R/VR_ROW;   // rows shorter than VR_ROW (the larger sizes) scale their insides
            for(int i=0;i<Math.min(n,even?7:6);i++){FloatSkin.Cell a=d[i];float y=(4+i*R)*k;
                if(st){if(i>0)fill(c,8*k,y,(VR_COL-6)*k,y+1,div);fitName(c,nm(a),8*k,y+12*rk,8*rk,(VR_COL-16)*k,mut,Paint.Align.LEFT,Typeface.DEFAULT);}
                if(dy){if(a.quad!=null&&!pix)FloatPanel.tyres(c,2*k,y+14*rk,(VR_COL-4)*k,(VR_ROW-15)*rk,rk,a.quad,a.l4,a.t4,txt,div,bold);   // the wheels as a car seen from above
                    else if(a.bat!=null)bat(c,a,8*k,(VR_COL-8)*k,y+12*rk,y+36*rk,24*rk,y+53*rk,13*rk,rk,Paint.Align.LEFT);
                    else{vu(c,a,8*k,y+50*rk,28*rk,(VR_COL-14)*k,rk,Paint.Align.LEFT);peakTag(c,a,8*k,(VR_COL-8)*k,y+12*rk,8*rk,true,k,Typeface.DEFAULT);}}}   // the value as large as the row allows (the name sits small above it)
            if(!even&&st){float by=vrBox()*k;fill(c,8*k,by,(VR_COL-6)*k,by+1,div);}   // the track's box (FloatPanel draws it)
            break;}
        case TOWER:{   // a narrow column for the screen's side: the gear box on top, readings stacked under it, the rpm as a lit lane on the right
            float C=TW_COL*k;
            if(st){body(c,W,H,k,-1);fill(c,8*k,8*k,C-4*k,64*k,box);}
            if(dy)fit(c,gear,(C+4*k)/2,54*k,(pix?35:44)*k,C-16*k,boxInk,Paint.Align.CENTER,bold);
            lane(c,C+2*k,W-5*k,8*k,H-8*k,k,rOk,rf,st,dy);
            for(int i=0;i<n;i++){FloatSkin.Cell a=d[i];float y=(72+i*40)*k;
                if(st){if(i>0)fill(c,6*k,y,C-8*k,y+1,div);fitName(c,nm(a),8*k,y+13*k,8*k,C-18*k,mut,Paint.Align.LEFT,Typeface.DEFAULT);}
                if(dy){vu(c,a,8*k,y+33*k,17*k,C-18*k,k,Paint.Align.LEFT);peakTag(c,a,8*k,C-10*k,y+13*k,8*k,true,k,Typeface.DEFAULT);}}   // 8 px clear of the rpm lane
            break;}
        case VCAP:{   // 세로 캡슐: a screen-high pill; the first reading (boost) as a dial in the top end, the rest stacked, the rpm lane beside them, the gear in the bottom end
            float C=VC_COL*k,cx=W/2,cy=46*k,rad=34*k,top=VC_TOP*k,end=H-VC_END*k;FloatSkin.Cell a=d[0];compact(a);   // the dial: one wheel, on its needle
            if(st){body(c,W,H,k,W/2);fill(c,8*k,top,W-8*k,top+1,div);fill(c,8*k,end,W-8*k,end+1,div);}
            r.set(cx-rad,cy-rad,cx+rad,cy+rad);
            if(st){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(5*k);p.setColor(track);c.drawArc(r,135,270,false,p);p.setStyle(Paint.Style.FILL);
                fitName(c,nm(a)+(a.unit.isEmpty()?"":" "+a.unit),cx,cy+rad+12*k,8*k,W-16*k,mut,Paint.Align.CENTER,Typeface.DEFAULT);}
            if(dy){boolean has=!Float.isNaN(a.f);float f=has?Math.max(0,Math.min(1,a.f)):0;
                if(has){float lo=Math.min(a.zero,f),hi=Math.max(a.zero,f);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(5*k);p.setColor(warn(a.lv,acc));KeyPath.dialArc(c,r,135+270*lo,135+270*hi,rad,p);p.setStyle(Paint.Style.FILL);
                    double an=Math.toRadians(135+270*f);line(c,cx,cy,cx+(float)Math.cos(an)*(rad-7*k),cy+(float)Math.sin(an)*(rad-7*k),2*k,0xffff6b5b);}
                ringPeak(c,a,cx,cy,rad,k);   // the peak (최고값)
                if(a.rpm)ColdRpm.arc(c,r,135,270,8000,8000,5*k,1.5f*k);   // 냉간 한계 (rpm as the dial)
                dot(c,cx,cy,3*k,0xffff6b5b);fitVal(c,a.val,a.wide,cx,cy+30*k,14*k,44*k,warn(a.lv,txt),Paint.Align.CENTER,bold);}   // under the hub, where the needle never goes
            lane(c,C+2*k,W-8*k,top+6*k,end-6*k,k,rOk,rf,st,dy);
            float R=vcRow(n),rk=Math.min(1,R/64f)*k;
            for(int i=1;i<n;i++){FloatSkin.Cell b=d[i];float y=top+(i-1)*R*k;
                if(st&&i>1&&!(vrMusic&&i==n-1))fill(c,8*k,y,C-4*k,y+1,div);   // the track box (FloatPanel draws it) takes the last two rows
                if(vrMusic&&i>=n-2)continue;
                if(st){fitName(c,nm(b),10*k,y+14*rk,8*rk,C-16*k,mut,Paint.Align.LEFT,Typeface.DEFAULT);}
                if(dy){if(b.quad!=null&&!pix)FloatPanel.tyres(c,2*k,y+14*rk,C-6*k,R*k-16*rk,rk,b.quad,b.l4,b.t4,txt,div,bold);   // the wheels as a car seen from above
                    else if(b.bat!=null)bat(c,b,10*k,(VC_COL-6)*k,y+14*rk,y+36*rk,22*rk,y+55*rk,13*rk,rk,Paint.Align.LEFT);
                    else{vu(c,b,10*k,y+44*rk,24*rk,C-16*k,rk,Paint.Align.LEFT);peakTag(c,b,10*k,C-6*k,y+14*rk,8*rk,true,k,Typeface.DEFAULT);}}}
            if(dy)fit(c,gear,W/2,H-16*k,(pix?14:26)*k,W-24*k,txt,Paint.Align.CENTER,bold);
            break;}
        default:{   // SHIFT: a shift-light strip the window's width, the readings in a row under it
            if(st)body(c,W,H,k,-1);int leds=n*5;float lw=(W-16*k)/leds;
            for(int i=0;i<leds;i++){boolean on=rOk&&(i+.5f)/leds<rf;if(pass!=STAT)fill(c,8*k+i*lw+k,6*k,8*k+(i+1)*lw-k,10*k,on?led(i,leds):track);}   // each frame, as the rpm bars above
            if(dy)ColdRpm.hbar(c,8*k,6*k,W-8*k,10*k,8000,2*k);   // 냉간 한계 over the shift lights
            for(int i=0;i<n;i++){float x=i*70*k;
                if(st){if(i>0)fill(c,x,18*k,x+1,56*k,div);fitName(c,nm(d[i]),x+10*k,28*k,8*k,54*k,mut,Paint.Align.LEFT,Typeface.DEFAULT);}
                if(dy){vu(c,d[i],x+10*k,52*k,17*k,54*k,k,Paint.Align.LEFT);peakTag(c,d[i],x+10*k,x+64*k,28*k,8*k,true,k,Typeface.DEFAULT);}}
            break;}
        }
    }
}
