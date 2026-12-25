package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

/**
 * 부스트 screen (ClusterPicker.BOOST, owner 2026-12-15: B1 picked, B2 a tap away; G1-G5 added as gauges to try, the owner
 * drops some: G2 보조 게이지 gone). Five gauges and one graph (PitRenderer.LOOK_SCREENS, "boost_look" = graph + 2 x slot,
 * so the first B1 / B2 values 0 / 1 keep their meaning): the screen's left third is the previous gauge, its right third the
 * next one, its middle swaps the gauge and the graph.
 *   gauges (all -0.2 .. top bar: the PD's signal sits near 0 at idle, so no vacuum side; this drive's peak in yellow):
 *     0 큰 바늘     one large dial, "+1.29 @ 4,610 rpm" under it; rpm, gear, throttle, intake on the right.
 *     1 레이싱 링   a 300° ring of 0.05 bar cells filled up to the boost, no needle, the number in the middle.
 *     2 (보조 게이지, dropped 12-15: a kept 4 / 5 reads as 큰 바늘; the other slots keep their numbers)
 *     3 큰 반원     a half circle across the screen, the number under it, the values in one strip along the bottom.
 *     4 LED 막대    one lamp per 0.1 bar, rising to the right; the peak's lamp stays outlined.
 *     5 디지털      a big seven-segment number under a thin arc.
 *   graph 부스트·RPM: boost against rpm: the last 3 s as a fading trail, this drive's highest boost per 250 rpm (DriveStats.boostByRpm,
 *                kept on the main thread) as a yellow curve; the same values on the right.
 * Values are the ones the engine already gets (hscan): no target boost, no wastegate, no knock (no PD source); no request added.
 * The needle, the arc and the trail glide (Glide.bar); the numbers are the samples. The labels, scales and panels are one
 * cached bitmap (key: theme, accent, language, look, top); a frame adds the values.
 */
final class BoostCluster extends ClusterKit {
    private static final float W=800,H=428;
    private static final int BG=0xff06080a,CELL=0xff0c1216,EDGE=0xff1f2a31,TRACK=0xff17212a,FG=0xffe9eef1,MUT=0xff8b979d,
        YEL=0xffffd23f,CYAN=0xff5fe3e0;
    { tintKey=CYAN;keep=new int[]{YEL}; b=info=true; }   // B (Look, owner 12-19)
    /** 모습: graph (bit 0) + 2 x gauge. */
    static int style;static final int COUNT=12;
    /** The gauges in their tap order, by slot (boost_look's number / 2); slot 2 was 보조 게이지. */
    static final int[] SLOTS={0,1,3,4,5};
    static final String[] NAMES={"큰 바늘","레이싱 링",null,"큰 반원","LED 막대","디지털"};static final String GRAPH="부스트·RPM";
    static int validStyle(int v){return v>=0&&v<COUNT&&NAMES[v>>1]!=null?v:0;}
    private static int order(int slot){for(int i=0;i<SLOTS.length;i++)if(SLOTS[i]==slot)return i;return 0;}
    static int gauge(){return validStyle(style)>>1;}
    static boolean graph(){return (validStyle(style)&1)!=0;}
    /** The boost scale's bottom, bar: the PD petrol signal reads about -0.02 at idle (owner 12-15), lower ones sit on the stop. */
    static final float LO=-0.2f;
    /** Where bar sits on a boost scale from LO to top (unclamped): every boost scale starts at -0.2 (owner 12-16, item 287). */
    static float scale(float bar,float top){return (bar-LO)/(top-LO);}
    /** The graph's rpm axis. */
    static final float RPM_LO=1000,RPM_HI=7000;
    /** Both looks share the split (the phone's pieces, Pages): the main panel left of SPLIT, the values right of it. */
    static final float SPLIT=552;
    private Bitmap still;private long stillKey;private long bannerUntil;
    /** The gauge's panel ends at gr (큰 반원's middle, HX; the lamps' right end, LR); a phone's shape (ClusterKit.ex, ey) has the values
     *  larger, vn side by side in vl, vt, vr, vb, beside the gauge or under it (0: the car's column or strip). */
    private float gr,HX,LR,vl,vt,vr,vb;private int vn;
    private void shape(int look){
        boolean wide=look==3||look==4;gr=792;vn=0;vl=8;vr=792+ex;vb=420+ey;
        if(look>=0&&ey>0){vn=2;gr=vr=wide?592:SPLIT-4;vt=wide?ST:428;}
        else if(look==4&&ex!=0){vn=4;gr=vr;vt=ST;}
        else if(look==3&&ex!=0){vn=1;gr=592;vl=600;vt=8;vb=ST-8;}
        else if(look>=0&&ex!=0){vn=2;vl=SPLIT+4;vt=8;}
        HX=(8+gr)/2;LR=gr-16;
    }

    /** The middle third swaps the gauge and the graph (the phone sends it as this control); the sides step the gauge. */
    @Override boolean control(float x,float y){return x>=W/3&&x<=2*W/3;}
    @Override void taps(Taps t){t.add("boost.switch","gauge / graph","",W/3,52,2*W/3,480,Taps.TAP);t.add("look.prev","previous look","",0,52,W/3,480,Taps.TAP);t.add("look.next","next look","",2*W/3,52,800,480,Taps.TAP);}
    @Override boolean tap(float x,float y){
        if(!control(x,y))return lookStep(x<W/3?-1:1);
        if(lookArmed(this,now))style=validStyle(style)^1;bannerUntil=now+1800;return true;}   // driving: a first tap only names the look (M2)
    @Override boolean lookStep(int dir){if(lookArmed(this,now))style=2*SLOTS[stepped(order(gauge()),dir,SLOTS.length)];bannerUntil=now+1800;return true;}   // a step shows the gauge

    private int accent(){int m=Theme.modeAccent();return m!=0?0xff000000|m:Theme.current().accent;}
    private static Typeface num(){Typeface f=LambdaCluster.FACE_BOLD;return f!=null?f:Typeface.DEFAULT_BOLD;}
    /** Scale top: 2.0 bar, wider in 0.5 steps past it (the owner's mapped 1.29 sits well inside). */
    private float top(){return boostTop();}
    private float frac(float bar){return clamp((bar-LO)/(top()-LO),0,1);}
    private float boostNum(){return v(Telemetry.BOOST);}
    private float boostNeedle(){return Glide.bar(Telemetry.BOOST,boostNum());}
    private float peak(){return st==null?Float.NaN:st.maxBoost;}
    private float peakRpm(){return st==null?Float.NaN:st.maxBoostRpm;}
    /** "+1.29 @ 4,610 rpm", made again only when the peak changes (no string a frame). */
    private String peakText="—";private float peakAt=Float.NaN,peakRpmAt=Float.NaN;
    private String peakLine(){
        float pk=peak(),pr=peakRpm();
        if(!same(pk,peakAt)||!same(pr,peakRpmAt)){peakAt=pk;peakRpmAt=pr;
            peakText=Float.isNaN(pk)?"—":Telemetry.format("%+.2f",pk)+(Float.isNaN(pr)?"":" @ "+String.format(java.util.Locale.US,"%,d",Math.round(pr/10)*10)+" rpm");}
        return peakText;
    }
    private String rpmText="";private float rpmTextAt=Float.NaN;
    private String peakRpmText(float pr){if(!same(pr,rpmTextAt)){rpmTextAt=pr;rpmText="@ "+String.format(java.util.Locale.US,"%,d",Math.round(pr/10)*10);}return rpmText;}
    private static boolean same(float a,float b){return a==b||Float.isNaN(a)&&Float.isNaN(b);}

    @Override void trim(){super.trim();still=recycle(still);stillKey=0;tN=0;}

    @Override protected void draw(Canvas c){
        themeLook();
        int look=graph()?-1:gauge(),acc=accent();shape(look);
        c.save();c.translate(0,52);
        long k=Theme.current().hashCode();k=key(k,acc);k=key(k,com.veloster.i18n.UiText.language().hashCode());k=key(k,look);k=key(k,top());
        if(phone)k=key(key(key(k,ex),ey),overlay?1:0);
        float w=W+Math.max(0,ex),h=H+ey;boolean gone=stale(still,w,h);
        if(gone||k!=stillKey){if(gone){still=recycle(still);still=sheet(w,h,true);}
            Canvas b=on(still);fill(b,0,0,w,h,BG);still(b,look,acc);stillKey=k;}
        put(c,still,0,0,w,h);
        switch(look){case -1:graphLive(c,acc);break;case 1:ringLive(c,acc);break;case 3:semiLive(c,acc);break;case 4:ledLive(c,acc);break;case 5:digiLive(c,acc);break;default:dialLive(c,acc);}
        c.restore();
        int g=gauge(),o=order(g);lookDots(c,o,SLOTS.length,474);
        if(look<0){if(now<bannerUntil)banner(c,t(GRAPH));}else lookBanner(c,NAMES[g],o,SLOTS.length,bannerUntil);
    }
    private void still(Canvas b,int look,int acc){
        switch(look){case -1:graphStill(b,acc);break;case 1:ringStill(b,acc);break;case 3:semiStill(b,acc);break;case 4:ledStill(b,acc);break;case 5:digiStill(b,acc);break;default:dialStill(b,acc);}
    }
    private void panel(Canvas c,float l,float t,float rr,float b){round(c,l,t,rr,b,10,CELL);outline(c,l,t,rr,b,10,1,EDGE);}
    private void label(Canvas c,String str,float x,float y,int acc){bold(c,str,x,y,13,acc,Paint.Align.LEFT);}
    private void value(Canvas c,String v,String unit,float x,float y,float size){
        text(c,v,x,y,size,FG,Paint.Align.LEFT,num());
        if(unit!=null)text(c,unit,x+width(v,size,num())+5,y,13,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
    }

    // ---- 0 큰 바늘 ----
    static final float DX=278,DY=226,DR=176,A0=135,SWEEP=270;
    private float ang(float bar){return A0+SWEEP*frac(bar);}
    private void dialStill(Canvas c,int acc){
        panel(c,8,8,SPLIT-4,420);
        label(c,t("부스트"),24,34,acc);text(c,"bar",SPLIT-20,34,13,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(18);p.setColor(col(TRACK));r.set(DX-DR,DY-DR,DX+DR,DY+DR);c.drawArc(r,A0,SWEEP,false,p);
        p.setStyle(Paint.Style.FILL);
        for(int i=Math.round(LO*10);i<=Math.round(top()*10);i++){float b=i/10f,a=ang(b)+90;boolean maj=i%5==0;
            line(c,px(DX,DR+12,a),py(DY,DR+12,a),px(DX,DR+(maj?28:20),a),py(DY,DR+(maj?28:20),a),maj?3:1.5f,i==0?acc:maj?FG:MUT);
            if(maj)text(c,i==0?"0":Telemetry.format("%.1f",b),px(DX,DR-30,a),py(DY,DR-30,a)+6,17,i==0?acc:FG,Paint.Align.CENTER,num());}
        text(c,t("이번 주행 최고"),DX,DY+DR-34,13,MUT,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
        side(c,acc);
    }
    private void dialLive(Canvas c,int acc){
        float bg=boostNeedle(),pk=peak();
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(18);r.set(DX-DR,DY-DR,DX+DR,DY+DR);
        if(!Float.isNaN(bg)){float z=ang(0),a=ang(bg);DialArt.sweep(c,DX,DY,DR,Math.min(z,a),Math.abs(a-z),18,col(bg>=0?acc:mix(acc,BG,.45f)));}   // lines, not an arc texture a frame (from upstream 760eed8f)
        p.setStyle(Paint.Style.FILL);
        if(!Float.isNaN(pk)){float a=ang(pk)+90;line(c,px(DX,DR-10,a),py(DY,DR-10,a),px(DX,DR+30,a),py(DY,DR+30,a),4,YEL);}
        if(!Float.isNaN(bg)){float a=ang(bg)+90;line(c,px(DX,-22,a),py(DY,-22,a),px(DX,DR-46,a),py(DY,DR-46,a),5,FG);}   // stops short of the numbers: it rests on 0 most of a drive
        dot(c,DX,DY,13,EDGE);dot(c,DX,DY,7,FG);
        text(c,fmt("%+.2f",boostNum()),DX,DY+92,64,FG,Paint.Align.CENTER,num());
        text(c,peakLine(),DX,DY+DR-10,19,YEL,Paint.Align.CENTER,num());
        sideLive(c,acc);
    }
    /** The right column of both looks: RPM (and its bar), gear, throttle, intake. */
    private static final float SX=SPLIT+20,SR=776;
    private void side(Canvas c,int acc){
        if(vn>0){cells(c,acc,true);return;}
        panel(c,SPLIT+4,8,792,420);
        String[] l={"RPM",t("기어"),t("스로틀"),t("흡기 온도")};
        for(int i=0;i<4;i++){float y=8+103*i;if(i>0)line(c,SX-2,y,SR+2,y,1,EDGE);label(c,l[i],SX,y+28,acc);}
        fill(c,SX,100,SR,105,TRACK);
    }
    private void sideLive(Canvas c,int acc){
        if(vn>0){cells(c,acc,false);return;}
        float rpm=v(0);
        value(c,fmt("%.0f",rpm),null,SX,90,40);
        if(!Float.isNaN(rpm))fill(c,SX,100,SX+(SR-SX)*clamp(rpm/prof.redline,0,1),105,acc);
        text(c,gear(),SX,193,52,FG,Paint.Align.LEFT,num());
        value(c,fmt("%.0f",v(Telemetry.THROTTLE_POS)),"%",SX,294,40);
        value(c,fmt("%.0f",v(Telemetry.INTAKE)),"°C",SX,397,40);
    }

    /** The four values on a phone's shape: vn side by side, the numbers as large as their cells take. */
    private void cells(Canvas c,int acc,boolean still){
        float w=(vr-vl)/vn,h=(vb-vt)*vn/4,s=Math.min(h*.4f,w*.27f),l=clamp(s*.26f,13,18),rpm=v(0);
        if(still)panel(c,vl,vt,vr,vb);
        for(int i=0;i<4;i++){float x=vl+w*(i%vn)+16,y=vt+h*(i/vn),m=y+l+8+(h-l-8)/2+s*.36f;
            if(still){
                if(i%vn>0)line(c,x-16,y+(i<vn?10:0),x-16,y+h-(i>=4-vn?10:0),1,EDGE);
                if(i>=vn)line(c,x-(i%vn>0?16:2),y,x+w-(i%vn<vn-1?16:30),y,1,EDGE);
                bold(c,i==0?"RPM":t(i==1?"기어":i==2?"스로틀":"흡기 온도"),x,y+l+12,l,acc,Paint.Align.LEFT);
                if(i==0)fill(c,x,m+s*.2f,x+w-32,m+s*.2f+s*.1f,TRACK);}
            else if(i==0){value(c,fmt("%.0f",rpm),null,x,m,s);if(!Float.isNaN(rpm))fill(c,x,m+s*.2f,x+(w-32)*clamp(rpm/prof.redline,0,1),m+s*.3f,acc);}
            else if(i==1)text(c,gear(),x,m+s*.1f,s*1.25f,FG,Paint.Align.LEFT,num());
            else value(c,fmt("%.0f",v(i==2?Telemetry.THROTTLE_POS:Telemetry.INTAKE)),i==2?"%":"°C",x,m,s);}
    }

    // ---- graph 부스트·RPM ----
    static final float GL=60,GR=528,GT=56,GB=372;   // on a phone's shape its right and lower edges are ex, ey further
    private float gx(float rpm){return GL+(GR+ex-GL)*clamp((rpm-RPM_LO)/(RPM_HI-RPM_LO),0,1);}
    private float gy(float bar){return GB+ey-(GB+ey-GT)*frac(bar);}
    /** The trail: where the dot was each frame (glided), the last TRAIL_MS. Display only, so it lives here. */
    private static final int TRAIL=160;static final long TRAIL_MS=3000;
    private final float[] tr=new float[TRAIL],tb=new float[TRAIL];private final long[] tt=new long[TRAIL];private int tHead,tN;
    private void graphStill(Canvas c,int acc){
        float gr=GR+ex,gb=GB+ey,sx=SX+ex,sr=SR+ex;
        panel(c,8,8,SPLIT-4+ex,420+ey);panel(c,SPLIT+4+ex,8,792+ex,420);
        label(c,t("부스트 · RPM"),24,34,acc);text(c,"bar",SPLIT-20+ex,34,13,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);
        line(c,GL,gb,gr,gb,1,EDGE);   // the -0.2 floor, unlabelled
        for(int i=0;i<=Math.round(top()*2);i++){float b=i/2f,y=gy(b);
            line(c,GL,y,gr,y,i==0?1.5f:1,i==0?mix(acc,BG,.6f):EDGE);
            text(c,i==0?"0":Telemetry.format("%.1f",b),GL-8,y+5,13,i==0?acc:MUT,Paint.Align.RIGHT,num());}
        for(int r0=(int)RPM_LO;r0<=RPM_HI;r0+=1000){float x=gx(r0);line(c,x,GT,x,gb,1,EDGE);
            text(c,String.valueOf(r0/1000),x,gb+20,13,MUT,Paint.Align.CENTER,num());}
        text(c,"×1000 rpm",gr,gb+38,12,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);
        line(c,GL+4,gb+34,GL+24,gb+34,3,YEL);text(c,t("이번 주행 최고"),GL+30,gb+39,12,MUT,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
        float lx=GL+40+width(t("이번 주행 최고"),12,Typeface.DEFAULT_BOLD);
        line(c,lx,gb+34,lx+20,gb+34,3,acc);text(c,t("최근 3초"),lx+26,gb+39,12,MUT,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
        label(c,t("부스트"),sx,34,acc);text(c,"bar",sr,34,13,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);
        line(c,sx-2,150,sr+2,150,1,EDGE);label(c,t("최고"),sx,174,acc);
        line(c,sx-2,236,sr+2,236,1,EDGE);label(c,"RPM",sx,260,acc);label(c,t("기어"),sx+120,260,acc);
        line(c,sx-2,330,sr+2,330,1,EDGE);label(c,t("스로틀"),sx,354,acc);label(c,t("흡기"),sx+110,354,acc);
    }
    private void graphLive(Canvas c,int acc){
        if(st!=null){float[] m=st.boostByRpm;float lx=Float.NaN,ly=0;   // this drive's highest boost per rpm bin
            for(int i=0;i<m.length;i++){float rpm=(i+.5f)*DriveStats.RPM_BIN;if(Float.isNaN(m[i])||rpm<RPM_LO||rpm>RPM_HI){lx=Float.NaN;continue;}
                float x=gx(rpm),y=gy(m[i]);if(!Float.isNaN(lx))line(c,lx,ly,x,y,3,YEL);lx=x;ly=y;}}
        float rpm=v(0),bg=boostNeedle();
        if(!Float.isNaN(rpm)&&!Float.isNaN(bg)&&(tN==0||tt[(tHead-1+TRAIL)%TRAIL]!=now)){tr[tHead]=rpm;tb[tHead]=bg;tt[tHead]=now;tHead=(tHead+1)%TRAIL;if(tN<TRAIL)tN++;}
        float lx=Float.NaN,ly=0;
        for(int j=tN-1;j>=0;j--){int i=(tHead-1-j+TRAIL*2)%TRAIL;long age=now-tt[i];
            if(age>TRAIL_MS||age<0){lx=Float.NaN;continue;}
            float x=gx(tr[i]),y=gy(tb[i]),f=1-age/(float)TRAIL_MS;
            if(!Float.isNaN(lx))line(c,lx,ly,x,y,2+3*f,mix(acc,CELL,.15f+.85f*f));lx=x;ly=y;}
        if(!Float.isNaN(rpm)&&!Float.isNaN(bg)){float x=gx(rpm),y=gy(bg);dot(c,x,y,10,mix(acc,CELL,.35f));dot(c,x,y,6,FG);}
        float sx=SX+ex,sr=SR+ex;
        text(c,fmt("%+.2f",boostNum()),sr,120,60,FG,Paint.Align.RIGHT,num());
        float pk=peak(),pr=peakRpm();
        text(c,fmt("%+.2f",pk),sr,214,34,YEL,Paint.Align.RIGHT,num());
        if(!Float.isNaN(pr))text(c,peakRpmText(pr),sx,214,15,MUT,Paint.Align.LEFT,num());
        text(c,fmt("%.0f",rpm),sx,306,32,FG,Paint.Align.LEFT,num());text(c,gear(),sr,306,40,FG,Paint.Align.RIGHT,num());
        value(c,fmt("%.0f",v(Telemetry.THROTTLE_POS)),"%",sx,396,30);value(c,fmt("%.0f",v(Telemetry.INTAKE)),"°C",sx+110,396,30);
    }

    // ==== G1, G3-G5 (owner 12-15: gauges to try; G2 dropped) ====
    private void arc(Canvas c,float cx,float cy,float rad,float a,float sw,float width,int color){
        DialArt.sweep(c,cx,cy,rad,a,sw,width,col(color));   // the gauges' value arcs move every frame: lines (from upstream 760eed8f)
    }
    /** The peak under a big number: "최고  +1.29 @ 4,610 rpm" centred at x. */
    private void peakUnder(Canvas c,float x,float y,float size){
        String l=t("최고"),v=peakLine();float lw=width(l,13,Typeface.DEFAULT_BOLD)+8,w=lw+width(v,size,num());
        text(c,l,x-w/2,y,13,MUT,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);text(c,v,x-w/2+lw,y,size,YEL,Paint.Align.LEFT,num());
    }
    /** 큰 반원 · LED 막대: the values as one strip along the bottom (RPM with its bar, gear, throttle, intake). */
    static final float ST=336;
    private void stripStill(Canvas c,int acc){
        if(vn>0){cells(c,acc,true);return;}
        panel(c,8,ST,792,420);String[] l={"RPM",t("기어"),t("스로틀"),t("흡기 온도")};
        for(int i=0;i<4;i++){float x=8+196*i;if(i>0)line(c,x,ST+10,x,410,1,EDGE);label(c,l[i],x+16,ST+24,acc);}
        fill(c,24,ST+68,188,ST+72,TRACK);
    }
    private void stripLive(Canvas c,int acc){
        if(vn>0){cells(c,acc,false);return;}
        float rpm=v(0);
        value(c,fmt("%.0f",rpm),null,24,ST+60,32);if(!Float.isNaN(rpm))fill(c,24,ST+68,24+164*clamp(rpm/prof.redline,0,1),ST+72,acc);
        text(c,gear(),220,ST+66,40,FG,Paint.Align.LEFT,num());
        value(c,fmt("%.0f",v(Telemetry.THROTTLE_POS)),"%",416,ST+64,32);
        value(c,fmt("%.0f",v(Telemetry.INTAKE)),"°C",612,ST+64,32);
    }

    // ---- 1 레이싱 링: a 300° ring of 0.05 bar cells, filled, no needle; the number in the middle ----
    static final float RX=278,RY=200,RR=160,RA=120,RSW=300,RW=34;
    private float rAng(float bar){return RA+RSW*frac(bar);}
    private int cells(){return Math.round((top()-LO)*20);}
    private void ringStill(Canvas c,int acc){
        panel(c,8,8,SPLIT-4,420);
        label(c,t("부스트"),24,34,acc);
        int n=cells();float step=RSW/n;
        for(int i=0;i<n;i++)arc(c,RX,RY,RR,RA+step*i+.7f,step-1.4f,RW,TRACK);
        for(int i=0;i<=Math.round(top()*2);i++){float b=i/2f,a=rAng(b)+90;
            text(c,i==0?"0":Telemetry.format("%.1f",b),px(RX,RR-RW/2-20,a),py(RY,RR-RW/2-20,a)+6,15,i==0?acc:MUT,Paint.Align.CENTER,num());}
        text(c,"bar",RX,RY+44,16,MUT,Paint.Align.CENTER,Typeface.DEFAULT);
        side(c,acc);
    }
    private void ringLive(Canvas c,int acc){
        float bg=boostNeedle(),pk=peak();int n=cells();float step=RSW/n;
        if(!Float.isNaN(bg)){float f=frac(bg)*n;
            for(int i=0;i<n&&i<f;i++){float b=LO+(i+.5f)/20,part=Math.min(1,f-i);
                arc(c,RX,RY,RR,RA+step*i+.7f,(step-1.4f)*part,RW,b<0?mix(acc,BG,.4f):acc);}}
        if(!Float.isNaN(pk)){int i=Math.min(n-1,(int)(frac(pk)*n));arc(c,RX,RY,RR,RA+step*i+.7f,step-1.4f,RW,YEL);}
        text(c,fmt("%+.2f",boostNum()),RX,RY+26,78,FG,Paint.Align.CENTER,num());
        peakUnder(c,RX,RY+RR+RW/2+28,19);
        sideLive(c,acc);
    }

    // ---- 3 큰 반원: a wide half circle across the screen, the number under it; values along the bottom ----
    static final float HY=300,HR=250,HW=30;
    private float hAng(float bar){return 180+180*frac(bar);}
    private void semiStill(Canvas c,int acc){
        panel(c,8,8,gr,ST-8);label(c,t("부스트"),24,34,acc);text(c,"bar",gr-16,34,13,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);
        arc(c,HX,HY,HR,180,180,HW,TRACK);
        for(int i=Math.round(LO*10);i<=Math.round(top()*10);i++){float b=i/10f,a=hAng(b)+90;boolean maj=i%5==0;
            line(c,px(HX,HR+HW/2+4,a),py(HY,HR+HW/2+4,a),px(HX,HR+HW/2+(maj?18:10),a),py(HY,HR+HW/2+(maj?18:10),a),maj?3:1.5f,i==0?acc:maj?FG:MUT);
            if(maj)text(c,i==0?"0":Telemetry.format("%.1f",b),px(HX,HR-HW/2-24,a),py(HY,HR-HW/2-24,a)+6,17,i==0?acc:FG,Paint.Align.CENTER,num());}
        stripStill(c,acc);
    }
    private void semiLive(Canvas c,int acc){
        float bg=boostNeedle(),pk=peak();
        if(!Float.isNaN(bg)){float z=hAng(0),a=hAng(bg);arc(c,HX,HY,HR,Math.min(z,a),Math.abs(a-z),HW,bg>=0?acc:mix(acc,BG,.45f));
            float d=a+90;dot(c,px(HX,HR,d),py(HY,HR,d),HW/2+3,FG);}
        if(!Float.isNaN(pk)){float a=hAng(pk)+90;line(c,px(HX,HR-HW/2-6,a),py(HY,HR-HW/2-6,a),px(HX,HR+HW/2+20,a),py(HY,HR+HW/2+20,a),5,YEL);}
        text(c,fmt("%+.2f",boostNum()),HX,HY-14,120,FG,Paint.Align.CENTER,num());
        peakUnder(c,HX,HY-150,20);
        stripLive(c,acc);
    }

    // ---- 4 LED 막대: one lamp per 0.1 bar, rising left to right; the top one held at this drive's peak ----
    static final float LL=24,LB=270,LH0=34,LH1=150;
    private int lamps(){return Math.round((top()-LO)*10);}
    private float lampX(int i,int n){return LL+(LR-LL)*i/n;}
    private int lampCol(float b,int acc){return b<0?mix(acc,BG,.45f):b<1.5f?acc:danger();}
    private void lamp(Canvas c,int i,int n,int color,float part){
        float l=lampX(i,n)+3,rr=lampX(i+1,n)-3,h=LH0+(LH1-LH0)*i/(n-1);
        if(part>=1)round(c,l,LB-h,rr,LB,3,color);else round(c,l,LB-h,rr,LB,3,mix(color,TRACK,part));
    }
    private void ledStill(Canvas c,int acc){
        panel(c,8,8,gr,ST-8);label(c,t("부스트"),24,34,acc);
        int n=lamps();for(int i=0;i<n;i++)lamp(c,i,n,TRACK,1);
        for(int i=0;i<=Math.round(top()*2);i++){float b=i/2f,x=lampX(Math.round((b-LO)*10),n);
            line(c,x,LB+6,x,LB+14,2,i==0?acc:MUT);text(c,i==0?"0":Telemetry.format("%.1f",b),x,LB+34,16,i==0?acc:MUT,x>=LR?Paint.Align.RIGHT:Paint.Align.CENTER,num());}
        stripStill(c,acc);
    }
    private void ledLive(Canvas c,int acc){
        float bg=boostNeedle(),pk=peak();int n=lamps();
        if(!Float.isNaN(bg)){float f=frac(bg)*n;for(int i=0;i<n&&i<f;i++)lamp(c,i,n,lampCol(LO+(i+.5f)/10,acc),Math.min(1,f-i));}
        if(!Float.isNaN(pk)){int i=Math.min(n-1,(int)(frac(pk)*n));float l=lampX(i,n)+3,rr=lampX(i+1,n)-3,h=LH0+(LH1-LH0)*i/(n-1);
            outline(c,l-2,LB-h-2,rr+2,LB+2,4,3,FG);}
        value(c,fmt("%+.2f",boostNum()),"bar",24,140,96);
        text(c,t("최고"),LR,48,13,MUT,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);
        text(c,fmt("%+.2f",pk),LR,92,40,YEL,Paint.Align.RIGHT,num());
        float pr=peakRpm();if(!Float.isNaN(pr)){text(c,"rpm",LR,114,15,MUT,Paint.Align.RIGHT,num());text(c,peakRpmText(pr),LR-width("rpm",15,num())-5,114,15,MUT,Paint.Align.RIGHT,num());}   // clear of the last lamp (its top: 120)
        stripLive(c,acc);
    }

    // ---- 5 디지털: big seven-segment number, a thin arc over it ----
    static final float GX=278,GY=246,GRAD=180,GA=150,GSW=240,SEGH=96;
    private float gAng(float bar){return GA+GSW*frac(bar);}
    private void digiStill(Canvas c,int acc){
        panel(c,8,8,SPLIT-4,420);
        label(c,t("부스트"),24,34,acc);
        arc(c,GX,GY,GRAD,GA,GSW,6,TRACK);
        for(int i=0;i<=Math.round(top()*2);i++){float b=i/2f,a=gAng(b)+90;
            line(c,px(GX,GRAD-8,a),py(GY,GRAD-8,a),px(GX,GRAD-18,a),py(GY,GRAD-18,a),2,i==0?acc:MUT);
            text(c,i==0?"0":Telemetry.format("%.1f",b),px(GX,GRAD+24,a),py(GY,GRAD+24,a)+5,15,i==0?acc:MUT,Paint.Align.CENTER,num());}
        seg7(c,"8.88",GX+seg7W("-8.88",SEGH)/2,GY-SEGH/2-10,SEGH,mix(acc,BG,.08f),0,false);   // no unlit minus (owner 12-15)
        text(c,"bar",GX+seg7W("-8.88",SEGH)/2,GY+SEGH/2+14,15,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);
        side(c,acc);
    }
    private void digiLive(Canvas c,int acc){
        float bg=boostNeedle(),pk=peak(),b=boostNum();
        if(!Float.isNaN(bg)){float z=gAng(0),a=gAng(bg);arc(c,GX,GY,GRAD,Math.min(z,a),Math.abs(a-z),6,acc);
            float d=a+90;dot(c,px(GX,GRAD,d),py(GY,GRAD,d),9,mix(acc,BG,.4f));dot(c,px(GX,GRAD,d),py(GY,GRAD,d),5,FG);}
        if(!Float.isNaN(pk)){float a=gAng(pk)+90;line(c,px(GX,GRAD-8,a),py(GY,GRAD-8,a),px(GX,GRAD+20,a),py(GY,GRAD+20,a),4,YEL);}
        float w=seg7W("-8.88",SEGH);
        if(!Float.isNaN(b)){segGlow=4;seg7(c,Telemetry.format("%.2f",b),GX+w/2,GY-SEGH/2-10,SEGH,acc,0,false);segGlow=0;}
        peakUnder(c,GX,GY+SEGH/2+56,19);
        sideLive(c,acc);
    }
}
