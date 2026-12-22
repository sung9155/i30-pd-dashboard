package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

/** 세컨드 디스플레이 상단바, the dashboard header's look (PitRenderer.paintHead: its 0xff090b0c strip and line under it, the
 *  cut-corner buttons, the lit tab's underline, the bold white clock, the "i30 PD" or N logo) fitted to a phone: as tall as the
 *  header is on the car (52 of 480) but never under a thumb (48 dp), clear of a notch or hole (the safe insets), and on a
 *  narrow screen it drops pieces by priority (speed and the link's state last, then the rate, then the rest) instead of
 *  clipping. Numbers draw at fixed digit width (ClusterKit.text → NumText). Units are dp. */
public final class PhoneBar extends ClusterKit {
    /** What the bar shows; Board fills it each frame. link: 0 연결됨, 1 재생, 2 재연결 중, 3 연결 끊김, 4 연결 중 (the link open, no line yet: owner 12-12). quality 0..4 (signal bars). */
    public static final class Info {
        public int link=3,quality,hz;public long ms=-1;public float speed=Float.NaN;
        public String method="",unit="km/h",gear="",clock="",page="";public boolean editing,logo,logoN,rec,listOn;
        /** The phone's battery (ACTION_BATTERY_CHANGED): percent, -1 unknown (not shown); charging: on a charger. */
        public int batt=-1;public boolean charging;
        /** The car's track (ArtFill): title "" = none; its cover when the phone has one. */
        public String title="",artist="";public android.graphics.Bitmap art;
    }
    public static final String[] STATE={"연결됨","재생 중","재연결 중","연결 끊김","연결 중"};   // 재생 중: "재생" alone is the DPF regeneration in the catalog (Regens)
    /** Pieces, in drawing order; PRI: lower stays longer. */
    public static final int LOGO=0,LINK=1,SIGNAL=2,METHOD=3,HZ=4,MS=5,REC=6,PAGE=7,GEAR=8,SPEED=9,CLOCK=10,BATT=11,MENU=12,SET=13,MUSIC=14,N=15;
    static final int[] PRI={8,1,3,6,2,3,5,7,4,1,5,9,0,1,6};   // MUSIC: after the logo and the page name, before the method
    /** What the battery icon may push out, by PRI (owner 2026-12-08: never the logo, the link and its bars, the rate, the
     *  speed or the buttons). Its percent is inside it (owner 2026-12-10, as an iPhone's), the icon sized for "100". */
    static final boolean[] SPARE={false,false,false,true,false,true,true,true,true,false,true,false,false,false,true};   // MENU: the page list (☷), SET: the gear (⚙), as the dashboard header; a very narrow bar drops the gear (a long press opens the same menu)
    // the dashboard header's colours (PitRenderer), remapped by the theme
    static final int BAR=0xff090b0c,BTN=0xff111415,BTN_ON=0xff233b46,LINE=0xff303638,BLUE=0xffa4d9ef,WHITE=0xffe1edf2,MUTED=0xff91a5ae,RED=0xffff4059,
        OK=0xff2fe06a,AMBER=0xffffb020,REPLAY=0xff29b6f6;
    static final float PAD=8,GAP=8;
    private static final PhoneBar P=new PhoneBar();
    { themed=true; }
    /** B (owner 12-19, as the car header in PitRenderer.paintHead): the N palette above goes through Look.map. */
    @Override protected int col(int c){return Look.map(c);}
    /** A face in a Look token as it is (Look.map is for the N palette, not for its own steps). */
    private void face(Canvas c,float l,float t,float w,float h,float rad,int argb){p.setStyle(Paint.Style.FILL);p.setColor(argb);r.set(l,t,l+w,t+h);c.drawRoundRect(r,rad,rad,p);}
    private Info in;private float H;
    /** Last layout, dp from the bar's left: each piece's left and width (width 0: not shown). */
    public final float[] x=new float[N],wd=new float[N];

    /** The bar's height in dp for a screen whose short side is shortDp: the header's 52 / 480, at least a thumb's 48. */
    public static float height(float shortDp){return com.i30pd.seconddisplay.Pages.barDp(shortDp);}
    @Override protected void draw(Canvas c){}

    /** Lays the pieces out on a bar w dp wide with l / r dp kept free at the sides (a notch); returns the layout. */
    public static PhoneBar layout(Info in,float w,float h,float l,float r){
        synchronized(P){P.in=in;P.H=h;P.place(w,l,r);return P;}
    }
    /** The bar into canvas pixels: dp px per dp, top: the inset above it (a hole in the screen), l / r: the side insets, px. */
    public static void draw(Canvas c,float w,float h,float dp,float top,float l,float r,Info in,long now){
        synchronized(P){P.in=in;P.now=now;P.H=height(Math.min(w,h)/dp);
            c.save();c.scale(dp,dp);
            P.fill(c,0,0,w/dp,top/dp+P.H,BAR);
            c.translate(0,top/dp);P.place(w/dp,l/dp,r/dp);P.paint(c,w/dp);c.restore();}
    }
    /** The bar's whole height in px. */
    public static float px(float w,float h,float dp,float top){return top+height(Math.min(w,h)/dp)*dp;}
    /** The page list button (or 완료 while editing) in px, for the tap. */
    public static boolean menuAt(float px,float py,float w,float dp,float top){float[] b=menuBox(w,dp,top);return b!=null&&px>=b[0]&&px<b[2]&&py<=b[3];}
    /** Their boxes in px {l, t, r, b} (null: not on the bar): what menuAt and gearAt take, and 화면 설명's (Taps) places. */
    public static float[] menuBox(float w,float dp,float top){
        synchronized(P){return P.wd[MENU]>0?new float[]{P.x[MENU]*dp-4*dp,0,P.wd[SET]>0?(P.x[SET]-GAP/2)*dp:w,top+P.H*dp}:null;}
    }
    public static float[] gearBox(float w,float dp,float top){
        synchronized(P){return P.wd[SET]>0?new float[]{(P.x[SET]-GAP/2)*dp,0,w,top+P.H*dp}:null;}
    }
    /** The gear (settings) in px, for the tap. */
    public static boolean gearAt(float px,float py,float w,float dp,float top){float[] b=gearBox(w,dp,top);return b!=null&&px>=b[0]&&py<=b[3];}

    /** How much the bar squeezed to fit the battery (owner 2026-12-08: the charging state always shows, even on a 360 dp
     *  portrait phone): 0 none, 1 gaps 4 dp, 2 + the Hz unit gone (and the rate may go), 3 + km/h small, 4 + km/h gone (and the signal bars may go). Only when the battery
     *  icon does not fit otherwise, or the gear (⚙) with it; the link, the speed's digits and the buttons stay as they are. */
    int tight;
    private float gap(){return tight>0?4:GAP;}
    private String hzUnit(){return tight>=2?"":"Hz";}
    private float speedUnit(){return tight>=4?0:tight==3?9:12;}
    /** What the battery may push out: SPARE, squeezed also the rate (its unit gone first), at the last step the signal bars. */
    private boolean spare(int i){return SPARE[i]||tight>=2&&i==HZ||tight>=4&&i==SIGNAL;}
    private float place(float w,float l,float r){
        // The first step that keeps the gear and the battery; none: the gear (the battery never pushes out a button); the gear
        // at no step: the battery. Before, the first step with the battery won: at 300 dp, 1 dp short, step 0 dropped ⚙ and the
        // battery fit in its place, though step 4 shows both (the phone's fonts decided it).
        for(int keep:new int[]{3,1,2})for(tight=0;tight<=4;tight++){float a=place1(w,l,r);
            if(((keep&1)==0||in.editing||wd[SET]>0)&&((keep&2)==0||in.batt<0||wd[BATT]>0))return a;}
        tight=0;return place1(w,l,r);   // no room even squeezed (under ~250 dp): the bar as without the battery
    }
    private float place1(float w,float l,float r){
        for(int i=0;i<N;i++)wd[i]=need(i);
        float avail=w-l-r-2*PAD,bw=wd[BATT];wd[BATT]=0;
        while(total()>avail){int drop=-1;for(int i=0;i<N;i++)if(wd[i]>0&&PRI[i]>0&&(drop<0||PRI[i]>=PRI[drop]))drop=i;if(drop<0)break;wd[drop]=0;}
        if(bw>0){float[] was=wd.clone();wd[BATT]=bw;
            while(total()>avail){int drop=-1;for(int i=0;i<N;i++)if(wd[i]>0&&spare(i)&&(drop<0||PRI[i]>=PRI[drop]))drop=i;if(drop<0)break;wd[drop]=0;}
            if(total()>avail)System.arraycopy(was,0,wd,0,N);}
        if(wd[MUSIC]==0&&!in.title.isEmpty()){wd[MUSIC]=H-6;if(total()>avail)wd[MUSIC]=0;}   // narrow (a phone upright): the art alone
        float a=l+PAD;for(int i=0;i<=REC;i++)if(wd[i]>0){x[i]=a;a+=wd[i]+gap();}
        float b=w-r-PAD;for(int i=SET;i>=GEAR;i--)if(wd[i]>0){b-=wd[i];x[i]=b;b-=gap();}
        if(wd[MUSIC]>0){x[MUSIC]=a;a+=wd[MUSIC]+gap();}   // the track after the left group, the page name centred in what is left
        if(wd[PAGE]>0){float m=(w-wd[PAGE])/2;x[PAGE]=Math.max(a,Math.min(m,b-wd[PAGE]));}
        return a;
    }
    private float total(){float t=0;int n=0;for(float v:wd)if(v>0){t+=v;n++;}return t+Math.max(0,n-1)*gap();}
    /** The state chip's side padding: 12, squeezed 8 (the 0.70 battery, 7 dp wider, cost English 393 / 411 dp the rate). */
    private float chipPad(){return tight>0?8:12;}
    private float linkW(){return chipPad()+8+6+width(t(STATE[in.link]),14,Typeface.DEFAULT)+chipPad();}
    private float need(int i){
        switch(i){
            case LOGO:{if(!in.logo)return 0;if(in.logoN)return (H-12)*PitRenderer.N_ASPECT;String s=PitRenderer.logoText();   // the car's name (CarModel, owner 12-22)
                return s.isEmpty()?0:s.equals("i30 PD")?100:23*(H-12)/38f+width(s,logoSize(s),Typeface.DEFAULT_BOLD)+4;}
            case LINK:return linkW();
            case SIGNAL:return in.link==1?0:22;
            case METHOD:return in.method.isEmpty()?0:width(t(in.method),13,Typeface.DEFAULT);
            case HZ:return width("88",18,Typeface.DEFAULT_BOLD)+(hzUnit().isEmpty()?0:4+width("Hz",12,Typeface.DEFAULT));
            case MS:return width("888",18,Typeface.DEFAULT_BOLD)+4+width("ms",12,Typeface.DEFAULT);
            case REC:return in.rec?width("● REC",13,Typeface.DEFAULT_BOLD):0;
            case PAGE:return in.page.isEmpty()?0:width(t(in.page),15,Typeface.DEFAULT_BOLD)+28;
            case GEAR:return in.gear.isEmpty()?0:Math.max(H-12,width("M8",18,Typeface.DEFAULT_BOLD)+16);
            case SPEED:return width("888",24,Typeface.DEFAULT_BOLD)+(speedUnit()==0?0:4+width(in.unit,speedUnit(),Typeface.DEFAULT));
            case CLOCK:return in.clock.isEmpty()?0:width("88:88",18,Typeface.DEFAULT_BOLD);
            case BATT:return in.batt<0?0:BW+5;   // the nub, or the charging bolt over it
            case SET:return in.editing?0:44;
            case MUSIC:return in.title.isEmpty()?0:(H-12)+8+Math.min(180,Math.max(width(in.title,13,Typeface.DEFAULT_BOLD),width(in.artist,11,Typeface.DEFAULT)))+10;
            default:return in.editing?72:44;
        }
    }
    /** Another car's name: as "i30 PD" (23 at H 50), smaller when it would pass 120 dp. */
    private float logoSize(String s){float z=23*(H-12)/38f,w=width(s,z,Typeface.DEFAULT_BOLD);return w>120?z*120/w:z;}
    private int linkCol(){return in.link==0?OK:in.link==1?REPLAY:in.link==2||in.link==4?AMBER:danger();}

    private void paint(Canvas c,float w){
        // The middle of the bar above its line (the last dp, H-0.5): buttons, icons and digits on it (owner 12-22, as the car's
        // header): before, the faces and icons sat 0.5 dp low and the clock and gear digits 1.1 dp. base: digits 18 to 24 dp
        // (about 0.71 of the size tall) on the middle; the words (13 to 15 dp, Hangul sits lower) 1 to 2 dp above it.
        float cy=(H-1)/2,t=cy-(H-12)/2,b=cy+(H-12)/2,base=cy+6.5f;
        line(c,PAD,H-0.5f,w-PAD,H-0.5f,1,LINE);
        if(wd[LOGO]>0&&in.logoN){p.setStyle(Paint.Style.FILL);PitRenderer.drawN(c,p,x[LOGO],t,H-12);}   // the dashboard header's N (설정 → 상단 바 로고 → N)
        else if(wd[LOGO]>0){float k=(H-12)/38f,lx=x[LOGO];line(c,lx+6*k,t+8*k,lx,t+27*k,4,RED);line(c,lx+14*k,t+8*k,lx+8*k,t+27*k,4,BLUE);
            String s=PitRenderer.logoText();bold(c,s,lx+23*k,t+25*k,s.equals("i30 PD")?23*k:logoSize(s),WHITE,Paint.Align.LEFT);}
        if(wd[LINK]>0){button(c,x[LINK],t,wd[LINK],b-t,false);linkChip(c,x[LINK],t,b);}
        if(wd[SIGNAL]>0){float sx=x[SIGNAL];int col=in.link==0?OK:in.link==2||in.link==4?AMBER:danger();
            for(int k=0;k<4;k++){float bh=6+k*4;fill(c,sx+k*5.5f,cy+9-bh,sx+k*5.5f+3.5f,cy+9,k<in.quality?col:0xff2a3033);}}
        if(wd[METHOD]>0)text(c,t(in.method),x[METHOD],base-2,13,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);
        if(wd[HZ]>0)unit(c,x[HZ]+wd[HZ],base,String.valueOf(in.hz),hzUnit(),12,18,in.link==0||in.link==1?WHITE:MUTED);
        if(wd[MS]>0)unit(c,x[MS]+wd[MS],base,in.ms<0?"—":String.valueOf(Math.min(999,in.ms)),"ms",12,18,in.ms>300?AMBER:WHITE);
        if(wd[REC]>0)text(c,"● REC",x[REC],base-2,13,danger(),Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
        if(wd[PAGE]>0){button(c,x[PAGE],t,wd[PAGE],b-t,false);text(c,t(in.page),x[PAGE]+wd[PAGE]/2,base-1,15,WHITE,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
            dot(c,x[PAGE]+wd[PAGE]/2,b-4,2,BLUE);}   // B: the car header's current tab (a grey face, an accent dot under it)
        if(wd[MUSIC]>0)music(c,x[MUSIC],t,wd[MUSIC],b-t);
        if(wd[GEAR]>0){button(c,x[GEAR],t,wd[GEAR],b-t,false);bold(c,in.gear,x[GEAR]+wd[GEAR]/2,base,18,WHITE,Paint.Align.CENTER);}
        if(wd[SPEED]>0)unit(c,x[SPEED]+wd[SPEED],base+2,fmt("%.0f",in.speed),speedUnit()==0?"":in.unit,speedUnit(),24,WHITE);
        if(wd[CLOCK]>0)bold(c,in.clock,x[CLOCK]+wd[CLOCK],base,18,WHITE,Paint.Align.RIGHT);
        if(wd[BATT]>0)battery(c,x[BATT],cy);
        if(wd[MENU]>0){float mx=x[MENU],mw=wd[MENU];
            if(in.editing){button(c,mx,t,mw,b-t,true);text(c,t("완료"),mx+mw/2,base,15,INK,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);}
            else{button(c,mx,t,mw,b-t,in.listOn);float ccx=mx+mw/2;   // the header's list button: nine fine dots (B)
                for(int i=0;i<9;i++)dot(c,ccx-7+(i%3)*7,cy-7+(i/3)*7,1.6f,in.listOn?INK:WHITE);}}
        if(wd[SET]>0){float gx=x[SET],gw=wd[SET],ccx=gx+gw/2;button(c,gx,t,gw,b-t,false);   // the dashboard header's gear (PitRenderer.gearButton)
            for(int i=0;i<8;i++){double a=i*Math.PI/4+Math.PI/8;line(c,ccx+(float)Math.cos(a)*7,cy+(float)Math.sin(a)*7,ccx+(float)Math.cos(a)*10,cy+(float)Math.sin(a)*10,2.6f,WHITE);}   // B: a thin ring gear
            ring(c,ccx,cy,7,1.6f,WHITE);ring(c,ccx,cy,2.6f,1.6f,WHITE);}
    }
    /** 지금 재생: the cover (a note when the phone has none) and the title over the artist, cut to the piece. */
    private void music(Canvas c,float l,float t,float w,float h){
        button(c,l,t,w,h,false);float s=h-6,al=l+3,at=t+3;
        if(in.art!=null&&!in.art.isRecycled())blit(c,in.art,0,0,in.art.getWidth(),in.art.getHeight(),al,at,al+s,at+s);
        else{fill(c,al,at,al+s,at+s,BTN_ON);text(c,"♪",al+s/2,at+s*0.68f,s*0.5f,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);}
        float tx=al+s+7,tw=l+w-tx-6;if(tw<20)return;
        text(c,cut(in.title,tw,13,Typeface.DEFAULT_BOLD),tx,t+h*0.42f,13,WHITE,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
        if(!in.artist.isEmpty())text(c,cut(in.artist,tw,11,Typeface.DEFAULT),tx,t+h*0.79f,11,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    private String cut(String s,float w,float size,Typeface f){
        if(width(s,size,f)<=w)return s;
        int n=s.length();while(n>1&&width(s.substring(0,n)+"…",size,f)>w)n--;return s.substring(0,n)+"…";
    }
    /** The battery body (dp): BW wide, BH tall; its digits PCT bold, smaller when they would not fit inside with a dp to
     *  spare each side ("100" only): the body as narrow as two digits want, so a 360 dp phone upright keeps the rate. */
    static final float BW=26,BH=16,PCT=12;
    float pctSize(String v){return Math.min(PCT,PCT*(BW-6)/width(v,PCT,Typeface.DEFAULT_BOLD));}
    /** 20 % or under and not charging: the warning colour (owner 2026-12-10). */
    private boolean low(){return in.batt>=0&&in.batt<=20&&!in.charging;}
    /** The fill by level (owner 2026-12-10): green, amber at 50 % or under, the warning colour at 20 %; green on a charger. */
    int fillCol(){return in.charging||in.batt>50?OK:low()?danger():AMBER;}
    /** The battery: an outline with its nub, filled to the level, the percent inside it (dark over the fill, white over the
     *  empty part: readable on every fill colour); on a charger a bolt over the nub. */
    private void battery(Canvas c,float l,float cy){
        float bl=l+1,bt=cy-BH/2,br=bl+BW,bb=cy+BH/2,fr=bl+2+(br-bl-4)*Math.max(.08f,Math.max(0,Math.min(100,in.batt))/100f);int ink=fillCol();
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);p.setColor(col(low()?danger():MUTED));c.drawRect(bl,bt,br,bb,p);p.setStyle(Paint.Style.FILL);
        fill(c,br+.5f,cy-3,br+3,cy+3,low()?danger():MUTED);
        fill(c,bl+2,bt+2,fr,bb-2,ink);
        String v=String.valueOf(in.batt);float ps=pctSize(v),tx=(bl+br)/2-(in.charging?1:0),ty=cy+ps*0.36f;
        c.save();c.clipRect(bl,bt,fr,bb);bold(c,v,tx,ty,ps,BAR,Paint.Align.CENTER);c.restore();
        c.save();c.clipRect(fr,bt,br,bb);bold(c,v,tx,ty,ps,WHITE,Paint.Align.CENTER);c.restore();
        if(in.charging){path.reset();float m=br+.5f;path.moveTo(m+1.5f,bt-1.5f);path.lineTo(m-3.5f,cy+1);path.lineTo(m,cy+1);path.lineTo(m-1.5f,bb+1.5f);path.lineTo(m+3.5f,cy-1);path.lineTo(m,cy-1);path.close();
            p.setColor(col(BAR));p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);c.drawPath(path.kept(),p);p.setStyle(Paint.Style.FILL);p.setColor(col(WHITE));c.drawPath(path.kept(),p);}
    }
    /** The state chip's inside: the coloured dot (blinking while it reconnects) and the word. */
    private void linkChip(Canvas c,float l,float t,float b){
        float cy=(t+b)/2;int col=linkCol();
        float k=chipPad();if(in.link!=2||blink(now,1000))dot(c,l+k+4,cy,4.5f,col);else ring(c,l+k+4,cy,4,1.5f,col);
        text(c,t(STATE[in.link]),l+k+8+6,cy+5.5f,14,in.link==0?WHITE:col,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    /** A number right-aligned at r with its unit (us sp) after it (the number's slot sized by need()). */
    private void unit(Canvas c,float r,float base,String v,String u,float us,float size,int color){
        if(u.isEmpty()){bold(c,v,r,base,size,color,Paint.Align.RIGHT);return;}   // squeezed (tight): the number alone
        float uw=width(u,us,Typeface.DEFAULT);
        text(c,u,r,base,us,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);
        bold(c,v,r-uw-4,base,size,color,Paint.Align.RIGHT);
    }
    /** The header's button in B (PitRenderer.button): a grey face, round corners, no frame; lit = the accent face. */
    private void button(Canvas c,float l,float t,float w,float h,boolean on){face(c,l,t,w,h,Look.R_BTN,on?Look.accent():Look.S2);}
    /** Ink on a lit (accent) button: PitRenderer.DARK_INK, which Look.map turns into the accent's own contrast. */
    static final int INK=0xff04121a;
}
