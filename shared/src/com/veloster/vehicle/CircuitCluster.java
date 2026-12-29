package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import java.util.Locale;

/**
 * Circuit: at a known circuit (Circuits, from OpenStreetMap) the track is a minimap, north up, with the car on it and
 * the start / finish line; laps count by themselves from the first crossing (CircuitLap). On the right: the lap clock,
 * the live gap to the best lap at the same point of the track (with a bar), best / last / predicted lap, speed, gear
 * and an rpm bar, top speed this lap and last, and coolant / DCT clutch temperatures. Every fix is taken as it comes (CircuitTrack, from
 * Gps.fix), so timing and 기록실 go on while another page, the settings or only the floating window is up. 초기화 (two taps) starts over; the
 * laps driven are kept (LapLog), so the best lap, the live gap to it and 최고 구간 합 (the best sectors added up) are there
 * the next time, and 랩 기록 lists the last ones.
 * Which circuit: 자동 takes the one the car is at (Circuits.pick), else the nearest, so a driver on the way sees where
 * they are headed; a tap on the name opens the list (자동, then the circuits nearest first) to fix one. The choice is
 * not saved: the app starts on 자동.
 * 와인딩 (the other half of the header's switch, kept as circuit_look): a mountain road (WindingTrack) with the car on it,
 * the way left to its end and to the sector's, and the next 200 m close up, turned the way the car goes.
 */
final class CircuitCluster extends ClusterKit {
    private final PowerBand.Strip strip=new PowerBand.Strip();   // RPM 바에 토크 농담
    private static final int TX=0xffe6f1f6,MU=0xff91a5ae,LN=0xff1d2326,TRACK=0xff3a4246,ACC=0xffa4d9ef,PANEL=0xff101315,EDGE=0xff303638,
        GOOD=0xff2fe06a,BAD=0xffff4059,AMBER=0xffffb84d;
    private static final float ML=14,MT=60,MR=470,MB=470,L=486,R=786;
    /** The laps, the circuit and its track live in CircuitTrack (fed by every GPS fix); this screen only shows them. */
    private final CircuitTrack run=CircuitTrack.NOW;
    private final CircuitLap lap=run.lap;
    /** 초기화 asks for a second tap within 3 s. */
    private long resetAsk;
    private boolean listing,lapsOpen;
    /** 0 서킷, 1 와인딩 (PitRenderer.look, kept as circuit_look). */
    static volatile int style;
    /** The phone (RemoteConfig): it gets no GPS and no laps, so the switch, 랩 기록 and 최고 구간 합 are left out, the rest as it was. */
    static boolean phone;
    static int validStyle(int v){return v==1?1:0;}
    private final WindingTrack way=WindingTrack.NOW;
    private long askUntil;
    private static final float ROW=44,LIST_T=MT+58;
    { themed=true; b=info=true; }   // B (Look, owner 12-19)

    /**
     * Where to draw the car now: moved on from the last fix at the speed between the last two, for up to LEAD_MS, along
     * the track (it keeps to the corners); off a circuit in a straight line. A slower car shows a small step back when
     * the next fix comes.
     */
    private double[] dot(){
        double x=lap.x(),y=lap.y(),qx=lap.prevX(),qy=lap.prevY();long gap=lap.gapMs();
        long e=Math.min(LEAD_MS,System.nanoTime()/1000000-run.fixNano);
        if(Double.isNaN(qx)||gap<=0||gap>3000||e<=0)return new double[]{x,y};
        if(run.trackPath!=null){
            double s1=run.trackPath.along(x,y),v=run.trackPath.delta(run.trackPath.along(qx,qy),s1)/gap;
            if(Math.abs(v)*1000>100)return new double[]{x,y};   // a jump, not driving
            double[] on=run.trackPath.at(s1),a=run.trackPath.at(s1+v*e);   // keep the fix's offset from the track line
            return new double[]{a[0]+x-on[0],a[1]+y-on[1]};
        }
        return new double[]{x+(x-qx)*e/gap,y+(y-qy)*e/gap};
    }
    private static final long LEAD_MS=1200;
    /** The circuits, or the winding roads, nearest first (list order before a fix). */
    private int[] order(){
        final double[] dist=style==1?way.dist:run.dist;
        Integer[] o=new Integer[dist.length];for(int i=0;i<o.length;i++)o[i]=i;
        if(GpsFix.any())java.util.Arrays.sort(o,new java.util.Comparator<Integer>(){public int compare(Integer a,Integer b){return Double.compare(dist[a],dist[b]);}});
        int[] r=new int[o.length];for(int i=0;i<r.length;i++)r[i]=o[i];return r;
    }
    private String km(double m){return m<1000?Fmt.f("%.0f m",m):Fmt.f("%.0f km",m/1000);}

    @Override protected void draw(Canvas c){
        fill(c,0,52,800,480,0xff040506);
        round(c,ML,MT,MR,MB,10,PANEL);outline(c,ML,MT,MR,MB,10,1.5f,EDGE);
        if(style==1&&!phone)winding(c);else circuit(c);
    }
    /** The header: the name (the button for the list), the switch, a line under them. */
    private void head(Canvas c,String name,String sub,double metres){
        float size=15,nw;while((nw=width(name,size,Typeface.DEFAULT_BOLD))>SW_L-ML-44&&!phone)size--;
        bold(c,name,ML+14,MT+24,size,TX,Paint.Align.LEFT);
        float tx=ML+14+nw+10;   // a drawn ▾: the head unit's font has no such glyph
        path.reset();path.moveTo(tx,MT+14);path.lineTo(tx+10,MT+14);path.lineTo(tx+5,MT+20);path.close();poly(c,TX);
        if(phone){
            if(metres>0)text(c,Fmt.f("%.2f km",(float)metres/1000f),MR-14,MT+24,13,MU,Paint.Align.RIGHT,Typeface.DEFAULT);
            text(c,sub,ML+14,MT+44,12,MU,Paint.Align.LEFT,Typeface.DEFAULT);return;}
        float mid=(SW_L+MR-10)/2;
        round(c,SW_L,MT+7,MR-10,MT+33,13,0xff1a1d20);
        round(c,style==1?mid:SW_L,MT+7,style==1?MR-10:mid,MT+33,13,lit());
        boolean arm=now<askUntil;   // 주행 중: the first tap only asks for the second, on the half it brings
        bold(c,t(arm&&style==1?"한 번 더":"서킷"),(SW_L+mid)/2,MT+25,12,style==0?TX:arm?ACC:MU,Paint.Align.CENTER);
        bold(c,t(arm&&style==0?"한 번 더":"와인딩"),(mid+MR-10)/2,MT+25,12,style==1?TX:arm?ACC:MU,Paint.Align.CENTER);
        if(metres>0)text(c,Fmt.f("%.2f km",metres/1000),MR-14,MT+50,12,MU,Paint.Align.RIGHT,Typeface.DEFAULT);
        text(c,sub,ML+14,MT+46,12,MU,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    private static final float SW_L=338;
    /** A chosen button's face: the theme's accent, dark. */
    private int lit(){return mix(Theme.current().accent,0xff101315,.28f);}
    private void circuit(Canvas c){
        String sub=run.chosen<0?t("자동 · 가장 가까운 서킷"):t("직접 선택");
        if(run.circuit>=0&&Circuits.lineEstimated(run.circuit))sub+=" · "+t("출발선 위치는 추정");
        head(c,run.circuit>=0?t(Circuits.name(run.circuit)):t("서킷 선택"),sub,run.circuit>=0?Circuits.lengthM(run.circuit):0);
        if(listing)list(c);
        else if(lapsOpen&&run.circuit>=0)laps(c);
        else if(run.circuit>=0){
            map(c);sectors(c);
            if(GpsFix.any()&&!GpsFix.fresh())hint(c,t("GPS 끊김"),HINT_Y,BAD);   // the lap in progress was given up (CircuitTrack.expire)
            else if(GpsFix.any()&&run.dist[run.circuit]>1000)hint(c,String.format(Locale.US,t("서킷까지 %s"),km(run.dist[run.circuit])),HINT_Y,MU);
            else if(lap.state()==CircuitLap.WAIT)hint(c,GpsFix.any()?t("출발선 지나면 1랩 시작"):t("GPS 신호를 기다리는 중"),HINT_Y,MU);
        }else hint(c,t("GPS 신호를 기다리는 중"),(MT+MB)/2,MU);
        side(c);
    }
    /** The right column: lap clock, live gap, laps, speed / gear / rpm, top speeds, temperatures, 초기화. */
    private void side(Canvas c){
        boolean timing=lap.state()==CircuitLap.TIMING;
        bold(c,timing?"LAP "+(lap.laps+1):"LAP —",L,84,16,ACC,Paint.Align.LEFT);
        gps(c);
        bold(c,LapTimer.format(run.current()),L,136,44,timing?TX:MU,Paint.Align.LEFT);
        // live gap to the best lap: the number, and a bar from the middle (a full side = 2 s), green ahead / red behind
        long g=timing?lap.gap:Long.MIN_VALUE;boolean has=g!=Long.MIN_VALUE;int gc=!has?MU:g<=0?GOOD:BAD;
        round(c,L,150,R,196,6,0xff0b0d0e);
        bold(c,has?LapTimer.formatDelta(g):"±—",L+12,184,26,gc,Paint.Align.LEFT);
        float bx0=L+132,bx1=R-12,mid=(bx0+bx1)/2,half=(bx1-bx0)/2;
        float nz=NumText.least(10,bx0,166,NumText.LEAST_DP),dn=(nz-10)*.9f;   // the phone's larger name: the bar under it moves down
        fill(c,bx0,171+dn,bx1,175+dn,LN);fill(c,mid-1,162+dn,mid+1,184+dn,MU);
        if(has){float f=clamp(g/2000f,-1,1)*half;fill(c,Math.min(mid,mid+f),165+dn,Math.max(mid,mid+f),181+dn,gc);}
        text(c,t("최고 랩 대비"),bx0,160+dn*.7f,nz,MU,Paint.Align.LEFT,Typeface.DEFAULT);
        String[] k={"BEST","LAST",t("예상"),t("최고 구간 합")};
        long pred=has&&lap.best>0?lap.best+g:-1;
        String[] val={LapTimer.format(lap.best),LapTimer.format(lap.last),LapTimer.format(pred),LapTimer.format(LapLog.sum(run.sectorBest))};
        for(int i=0;i<(phone?3:4);i++){float y=phone?224+i*28:217+i*21;
            text(c,k[i],L,y,12,MU,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
            bold(c,val[i],R,y,phone?NumText.least(20,R,y,NumText.VALUE_DP):18,i==0||i==3?ACC:TX,Paint.Align.RIGHT);}
        driving(c);
        under(c);
    }
    /** Speed and gear, then rpm against the redline: both modes' middle of the column. */
    private void driving(Canvas c){
        line(c,L,290,R,290,1,LN);
        float v=v(7),rpm=v(0);
        bold(c,fmt("%.0f",v),L,340,40,TX,Paint.Align.LEFT);
        text(c,"km/h",L+86,340,12,MU,Paint.Align.LEFT,Typeface.DEFAULT);
        bold(c,gear(),R,340,38,ACC,Paint.Align.RIGHT);
        float top=prof.maxRpm,red=prof.redline,w=R-L;
        PowerCurve.Shade sh=PowerBand.active(red);
        if(sh!=null&&!(rpm>=red))strip.draw(c,sh,L,352,R,362,top,rpm,red,col(ACC),col(LN),col(BAD),col(0xff3a1a1e));   // RPM 바에 토크 농담
        else{fill(c,L,352,R,362,LN);fill(c,L+w*red/top,352,R,362,0xff3a1a1e);
            if(!Float.isNaN(rpm))fill(c,L,352,L+w*clamp(rpm/top,0,1),362,rpm>=red?BAD:ACC);}
        ColdRpm.hbar(c,L,352,R,362,top,4);   // 냉간 한계
        {String ln=PowerBand.barsNote(red);if(ln!=null)text(c,ln,L,378,10,MU,Paint.Align.LEFT,Typeface.DEFAULT);}
    }
    /** The rest of the circuit's column: top speeds, the corner's G, temperatures, 랩 기록 and 초기화. */
    private void under(Canvas c){
        // top speed, this lap and the last
        text(c,t("최고 속도 이번 / 직전"),L,394,12,MU,Paint.Align.LEFT,Typeface.DEFAULT);
        bold(c,fmt("%.0f",run.vmax)+" / "+fmt("%.0f",run.lastVmax)+" km/h",R,394,15,TX,Paint.Align.RIGHT);
        // 코너별 최대 횡G (from upstream 61c961de): the corner just driven, this lap's peak and the change from the last lap's
        CornerPeaks cp=run.corners;int ci=cp==null?-1:cp.latest();
        text(c,ci<0?t("코너 최대 G"):t("코너 최대 G")+Fmt.f(" · C%02d",cp.number(ci)),L,416,12,MU,Paint.Align.LEFT,Typeface.DEFAULT);
        String gv=ci<0||cp.now(ci)<0?"— G":Fmt.f("%.2f G",cp.now(ci)/100f);
        bold(c,gv,R,416,15,TX,Paint.Align.RIGHT);
        if(ci>=0&&cp.now(ci)>=0&&cp.before(ci)>=0)
            text(c,Fmt.f("%+.2f",(cp.now(ci)-cp.before(ci))/100f),R-width(gv,15,Typeface.DEFAULT_BOLD)-8,416,12,MU,Paint.Align.RIGHT,Typeface.DEFAULT);
        temps(c);
        if(!phone){round(c,L,448,L+104,472,6,lapsOpen?lit():0xff1a1d20);
            bold(c,t("랩 기록"),L+52,465,12,lapsOpen?TX:MU,Paint.Align.CENTER);}
        boolean ask=now-resetAsk<3000&&resetAsk>0;
        round(c,R-104,448,R,472,6,ask?0xff3a1a1e:0xff1a1d20);
        bold(c,ask?t("한 번 더 누르면 초기화"):t("초기화"),R-52,465,ask?10:12,ask?BAD:MU,Paint.Align.CENTER);
    }
    /** Coolant, and the DCT clutches where there are any. */
    private void temps(Canvas c){
        float cool=v(2),odd=v(Telemetry.CLUTCH_ODD),even=v(Telemetry.CLUTCH_EVEN);
        int cl=Tiles.level(2,cool);
        text(c,t("냉각수"),L,436,12,MU,Paint.Align.LEFT,Typeface.DEFAULT);
        bold(c,fmt("%.0f",cool)+"°",L+56,436,15,cl==2?BAD:cl==1?AMBER:TX,Paint.Align.LEFT);
        if(!Float.isNaN(odd)||!Float.isNaN(even)){int lv=Math.max(Telemetry.clutchLevel(odd),Telemetry.clutchLevel(even));
            text(c,t("클러치"),L+112,436,12,MU,Paint.Align.LEFT,Typeface.DEFAULT);
            bold(c,fmt("%.0f",odd)+" / "+fmt("%.0f",even)+"°",L+160,436,15,lv==2?BAD:lv==1?AMBER:TX,Paint.Align.LEFT);}
    }
    /** 랩 기록: the last laps kept for this circuit (LapLog), over the map; the best lap and the best sectors lit. */
    private void laps(Canvas c){
        java.util.List<LapLog.Lap> l=run.log;
        float[] cx={ML+158,ML+238,ML+314,ML+390,MR-14};
        String[] h={t("랩 타임"),"S1","S2","S3","km/h"};
        for(int i=0;i<5;i++)text(c,h[i],cx[i],LIST_T+8,11,MU,Paint.Align.RIGHT,Typeface.DEFAULT);
        if(l.isEmpty()){hint(c,t("저장된 랩 없음"),(MT+MB)/2,MU);return;}
        for(int r=0;r<Math.min(LAP_ROWS,l.size());r++){
            LapLog.Lap x=l.get(r);float y=LIST_T+36+r*28;
            line(c,ML+12,y-19,MR-12,y-19,1,LN);
            text(c,date(x.at),ML+16,y,12,MU,Paint.Align.LEFT,Typeface.DEFAULT);
            bold(c,LapTimer.format(x.ms),cx[0],y,15,LapLog.best(l,x.reverse)==x?ACC:TX,Paint.Align.RIGHT);
            for(int k=0;k<3;k++)text(c,LapTimer.format(x.s[k]),cx[k+1],y,13,LapLog.sector(l,x.reverse,k)==x?ACC:MU,Paint.Align.RIGHT,Typeface.DEFAULT);
            text(c,x.top<0?"—":String.valueOf(x.top),cx[4],y,13,MU,Paint.Align.RIGHT,Typeface.DEFAULT);
        }
    }
    private static final int LAP_ROWS=11;
    private final java.text.SimpleDateFormat day=new java.text.SimpleDateFormat("MM-dd HH:mm",Locale.US);
    private String date(long ms){return day.format(new java.util.Date(ms));}

    // ---- 와인딩 ----
    /** The course's place (left) and the next 200 m (right) in the panel; the close view's middle. */
    private static final float OV_R=206,AHEAD_T=MT+62,MID_X=(OV_R+MR)/2,MID_Y=(AHEAD_T+MB)/2,PX_M=1.2f;
    private float carX,carY;
    private final double[] q=new double[2],q2=new double[2];
    private void winding(Canvas c){
        boolean have=way.road>=0;WindingTrack.Road r=have?WindingTrack.road(way.road):null;
        head(c,have?t(r.name):t("와인딩 선택"),way.chosen<0?t("자동 · 가장 가까운 코스"):t("직접 선택"),have?r.path.length:0);
        boolean on=have&&way.on&&GpsFix.fresh();double s=on?way.pos(System.nanoTime()/1000000):Double.NaN;
        if(listing)list(c);
        else if(have){
            overview(c,r,s);
            line(c,OV_R,MT+62,OV_R,MB-14,1,LN);
            if(on)ahead(c,r,s);
            else{String h=!GpsFix.any()?t("GPS 신호를 기다리는 중"):!GpsFix.fresh()?t("GPS 끊김"):String.format(Locale.US,t("코스까지 %s"),km(way.dist[way.road]));
                bold(c,h,MID_X,(MT+MB)/2+20,fit(h,15,MR-OV_R-20),GpsFix.any()&&!GpsFix.fresh()?BAD:MU,Paint.Align.CENTER);}
            text(c,"© OpenStreetMap",ML+12,MB-8,10,MU,Paint.Align.LEFT,Typeface.DEFAULT);
        }else hint(c,t("GPS 신호를 기다리는 중"),(MT+MB)/2,MU);
        windSide(c,r,s);
    }
    private float fit(String s,float size,float w){while(size>9&&width(s,size,Typeface.DEFAULT_BOLD)>w)size--;return size;}
    /** The whole course, its start at the bottom and its end at the top, stamped once; the sector driven lit, the car. */
    private void overview(Canvas c,WindingTrack.Road r,double s){
        int sec=Double.isNaN(s)?-1:way.sector(s);
        long k=key(key(key(key(key(1,way.road),way.dir),sec),System.identityHashCode(Theme.current())),Theme.modeAccent());
        if(stale(wayBmp,OV_R-ML,MB-MT-78)||wayKey!=k){drawWay(r,sec);wayKey=k;}
        put(c,wayBmp,ML,MT+58,OV_R-ML,MB-MT-78);
        if(Double.isNaN(s))return;
        r.path.at(s,q);float x=wx(q[0],q[1]),y=wy(q[0],q[1]);
        dot(c,x,y,9,0xff040506);dot(c,x,y,6,BAD);ring(c,x,y,9,2,TX);
    }
    private Bitmap wayBmp;private long wayKey;
    /** Metres to screen: turned so that the drive goes up the panel. */
    private double wc,ws,wmx,wmy;private float wk;
    private float wx(double x,double y){return (ML+OV_R)/2+(float)((x*wc-y*ws-wmx)*wk);}
    private float wy(double x,double y){return (MT+58+MB-20)/2-(float)((x*ws+y*wc-wmy)*wk);}
    private void drawWay(WindingTrack.Road r,int sec){
        float[] a=r.xy;int n=a.length/2;
        double dx=(a[n*2-2]-a[0])*way.dir,dy=(a[n*2-1]-a[1])*way.dir,d=Math.hypot(dx,dy);wc=dy/d;ws=dx/d;
        double x0=1e9,x1=-1e9,y0=1e9,y1=-1e9;
        for(int i=0;i<n;i++){double x=a[i*2]*wc-a[i*2+1]*ws,y=a[i*2]*ws+a[i*2+1]*wc;x0=Math.min(x0,x);x1=Math.max(x1,x);y0=Math.min(y0,y);y1=Math.max(y1,y);}
        wmx=(x0+x1)/2;wmy=(y0+y1)/2;wk=(float)Math.min((OV_R-ML-44)/Math.max(1,x1-x0),(MB-MT-78-64)/Math.max(1,y1-y0));
        recycle(wayBmp);wayBmp=sheet(OV_R-ML,MB-MT-78,false);Canvas b=on(wayBmp);b.translate(-ML,-MT-58);
        int secs=way.sectors(),lit=sec<0?-1:way.dir>0?sec-1:secs-sec;   // counted from A
        for(int pass=0;pass<2;pass++)for(int i=0;i<n-1;i++){
            double m=(r.path.atPoint(i)+r.path.atPoint(i+1))/2;boolean on=lit>=0&&m>=r.gates[lit]&&m<=r.gates[lit+1];
            if(on!=(pass==1))continue;
            float x=wx(a[i*2],a[i*2+1]),y=wy(a[i*2],a[i*2+1]);
            line(b,x,y,wx(a[i*2+2],a[i*2+3]),wy(a[i*2+2],a[i*2+3]),on?5:4,on?ACC:TRACK);dot(b,x,y,on?2.5f:2,on?ACC:TRACK);
        }
        for(int i=0;i<=secs;i++){r.path.at(r.gates[i],q);dot(b,wx(q[0],q[1]),wy(q[0],q[1]),i==0||i==secs?5:3,i==0||i==secs?TX:MU);}
        String from=t(way.dir>0?r.a:r.b),to=t(way.dir>0?r.b:r.a);float mid=(ML+OV_R)/2;
        bold(b,to,mid,MT+58+14,fit(to,13,OV_R-ML-24),TX,Paint.Align.CENTER);
        bold(b,from,mid,MB-28,fit(from,13,OV_R-ML-24),MU,Paint.Align.CENTER);
    }
    /** The road from just behind the car to past 200 m, turned the way it goes and moved so that the
     *  next 200 m is in the middle (a hairpin turns back past the car). The piece is one
     *  shape built again only when the car nears its end: turning and moving it costs the 4.2 renderer nothing. */
    private void ahead(Canvas c,WindingTrack.Road r,double s){
        int dir=way.dir;
        if(pieceRoad!=r||pieceDir!=dir||(s-pieceAt)*dir<0||(s-pieceAt)*dir>PIECE_M)piece(r,s-dir*PIECE_M/4,dir);
        r.path.at(s,q);r.path.at(s+dir*12,q2);double hx=q2[0],hy=q2[1];r.path.at(s-dir*12,q2);hx-=q2[0];hy-=q2[1];
        double h=Math.max(1e-6,Math.hypot(hx,hy));hx/=h;hy/=h;double cx=q[0],cy=q[1];
        double x0=0,x1=0,y0=0,y1=0;   // the next 200 m in the turned view, the car at 0, 0
        for(int m=20;m<=200;m+=20){r.path.at(s+dir*m,q);double ax=q[0]-cx,ay=q[1]-cy,x=ax*hy-ay*hx,y=ax*hx+ay*hy;x0=Math.min(x0,x);x1=Math.max(x1,x);y0=Math.min(y0,y);y1=Math.max(y1,y);}
        carX=MID_X-(float)(x0+x1)/2*PX_M;carY=MID_Y+(float)(y0+y1)/2*PX_M;
        c.save();c.clipRect(OV_R+4,AHEAD_T,MR-6,MB-6);
        c.save();c.translate(carX,carY);c.rotate((float)-Math.toDegrees(Math.atan2(hx,hy)));
        c.translate((float)((px0-cx)*PX_M),(float)((cy-py0)*PX_M));
        p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(20);p.setColor(col(0xff5a666c));c.drawPath(piece,p);
        p.setStrokeWidth(16);p.setColor(col(0xff22282b));c.drawPath(piece,p);
        p.setStrokeCap(Paint.Cap.BUTT);p.setStrokeJoin(Paint.Join.MITER);p.setStyle(Paint.Style.FILL);
        c.restore();
        double left=way.left(s),e=way.sectorLeft(s);markY=-99;
        for(int m=100;m<=200;m+=100)if(m<left-25&&Math.abs(m-e)>25)mark(c,r,s+dir*m,cx,cy,hx,hy,m+" m",MU,3);
        if(left<=230)mark(c,r,s+dir*left,cx,cy,hx,hy,t(dir>0?r.b:r.a),TX,5);
        else if(e<=230)mark(c,r,s+dir*e,cx,cy,hx,hy,"S"+(way.sector(s)+1),ACC,5);
        c.translate(carX,carY);path.reset();path.moveTo(0,-13);path.lineTo(9,10);path.lineTo(0,5);path.lineTo(-9,10);path.close();poly(c,BAD);   // moved by the canvas: the same shape every frame
        c.restore();
    }
    private float markX,markY,markR;   // the last name drawn
    /** A line across the road at distance at, its name to the side with room. */
    private void mark(Canvas c,WindingTrack.Road r,double at,double cx,double cy,double hx,double hy,String name,int color,float w){
        r.path.at(at-3,q);r.path.at(at+3,q2);
        double ax=q[0]-cx,ay=q[1]-cy,bx=q2[0]-cx,by=q2[1]-cy;
        float x0=(float)(ax*hy-ay*hx)*PX_M,y0=(float)-(ax*hx+ay*hy)*PX_M,x1=(float)(bx*hy-by*hx)*PX_M,y1=(float)-(bx*hx+by*hy)*PX_M;
        float x=carX+(x0+x1)/2,y=carY+(y0+y1)/2,l=Math.max(1e-3f,(float)Math.hypot(x1-x0,y1-y0)),nx=-(y1-y0)/l,ny=(x1-x0)/l;
        line(c,x-nx*13,y-ny*13,x+nx*13,y+ny*13,w,color);
        float tw=width(name,13,Typeface.DEFAULT_BOLD);if(nx<0){nx=-nx;ny=-ny;}
        boolean right=x+18+tw<MR-10;float side=Math.max(16,nx*20);
        float lx=right?x+side:x-side-tw,ly=y+(right?1:-1)*ny*20;
        if(Math.abs(ly-markY)<20&&lx<markR+8&&lx+tw>markX-8){right=!right&&x+side+tw<MR-6;lx=right?x+side:x-side-tw;ly=y+(right?1:-1)*ny*20;}   // over the last one: the other side
        markX=lx;markR=lx+tw;markY=ly;
        round(c,lx-4,ly-9,lx+tw+4,ly+10,6,PANEL);bold(c,name,lx,ly+5,13,color,Paint.Align.LEFT);   // on its own face: the road may pass under it
    }
    private static final double PIECE_M=100;
    private android.graphics.Path piece;private WindingTrack.Road pieceRoad;private double pieceAt,px0,py0;private int pieceDir;
    private void piece(WindingTrack.Road r,double from,int dir){
        pieceRoad=r;pieceAt=from;pieceDir=dir;android.graphics.Path n=new android.graphics.Path();
        r.path.at(from,q);px0=q[0];py0=q[1];double a=Math.max(0,from-(dir>0?70:430)),b=Math.min(r.path.length,from+(dir>0?430:70));
        r.path.at(a,q);n.moveTo((float)(q[0]-px0)*PX_M,(float)(py0-q[1])*PX_M);
        for(int i=0;i<r.xy.length/2;i++){double m=r.path.atPoint(i);if(m>a&&m<b)n.lineTo((float)(r.xy[i*2]-px0)*PX_M,(float)(py0-r.xy[i*2+1])*PX_M);}
        r.path.at(b,q);n.lineTo((float)(q[0]-px0)*PX_M,(float)(py0-q[1])*PX_M);piece=n;
    }
    /** The right column on a winding road: the way left, the sectors, then the driving values. */
    private void windSide(Canvas c,WindingTrack.Road r,double s){
        boolean on=!Double.isNaN(s);
        bold(c,"S"+(on?way.sector(s)+" / "+way.sectors():" —"),L,84,16,ACC,Paint.Align.LEFT);
        gps(c);
        text(c,t("코스 끝까지"),L,110,12,MU,Paint.Align.LEFT,Typeface.DEFAULT);
        String v=on?km2(way.left(s)):"—";
        bold(c,v,L,158,44,on?TX:MU,Paint.Align.LEFT);
        // the sectors as long as they are, the way done filled
        if(r!=null){double len=r.path.length,done=on?len-way.left(s):0;float w=R-L-3*(way.sectors()-1),x=L;
            for(int i=0;i<way.sectors();i++){int g=way.dir>0?i:way.sectors()-1-i;double sl=r.gates[g+1]-r.gates[g];float sw=(float)(w*sl/len);
                fill(c,x,176,x+sw,186,LN);if(done>0)fill(c,x,176,x+sw*(float)Math.min(1,done/sl),186,done<sl?ACC:MU);
                done-=sl;x+=sw+3;}}
        text(c,t("구간 끝까지"),L,217,12,MU,Paint.Align.LEFT,Typeface.DEFAULT);
        bold(c,on?km2(way.sectorLeft(s)):"—",R,217,20,TX,Paint.Align.RIGHT);
        String to=r==null?"—":t(way.dir>0?r.a:r.b)+" → "+t(way.dir>0?r.b:r.a);
        text(c,t("방향"),L,247,12,MU,Paint.Align.LEFT,Typeface.DEFAULT);
        bold(c,to,R,247,fit(to,15,R-L-60),TX,Paint.Align.RIGHT);
        float g=v(11);
        text(c,t("횡가속"),L,275,12,MU,Paint.Align.LEFT,Typeface.DEFAULT);
        bold(c,Float.isNaN(g)?"— G":Fmt.f("%.2f G",Math.abs(g)),R,275,15,TX,Paint.Align.RIGHT);
        driving(c);temps(c);
    }
    private static String km2(double m){return m<995?Fmt.f("%.0f m",Math.round(m/10)*10.0):Fmt.f("%.2f km",m/1000);}
    private void gps(Canvas c){
        String gps=!GpsFix.any()?t("GPS 없음"):!GpsFix.fresh()?t("GPS 끊김"):Float.isNaN(GpsFix.accuracy)?"GPS":Fmt.f("GPS ±%.0f m",GpsFix.accuracy);
        text(c,gps,R,84,12,GpsFix.fresh()?MU:BAD,Paint.Align.RIGHT,Typeface.DEFAULT);
    }
    /** 자동, then every circuit (or winding road) nearest first with its distance; the one in use is marked. */
    private void list(Canvas c){
        int[] o=order();
        for(int r=0;r<=o.length;r++){
            float y=LIST_T+r*ROW;int ch=style==1?way.chosen:run.chosen;boolean on=r==0?ch<0:ch==o[r-1];
            round(c,ML+10,y,MR-10,y+ROW-6,6,on?0xff1d2a30:0xff15181a);
            if(on)fill(c,ML+10,y,ML+14,y+ROW-6,ACC);
            String a=r==0?t(style==1?"자동 · 가장 가까운 코스":"자동 · 가장 가까운 서킷"):t(style==1?WindingTrack.name(o[r-1]):Circuits.name(o[r-1]));
            bold(c,a,ML+24,y+27,15,on?TX:MU,Paint.Align.LEFT);
            if(r>0&&GpsFix.any())text(c,km((style==1?way.dist:run.dist)[o[r-1]]),MR-22,y+27,13,MU,Paint.Align.RIGHT,Typeface.DEFAULT);
        }
    }
    private void hint(Canvas c,String s,float y,int color){
        float size=15;while(size>11&&width(s,size,Typeface.DEFAULT_BOLD)>MR-ML-24)size--;
        bold(c,s,(ML+MR)/2,y,size,color,Paint.Align.CENTER);
    }
    /** The sector table under the map (from upstream 61c961de): S1 · S2 · S3 of this lap, the last lap and the best. */
    private static final float TABLE=66,HINT_Y=MB-TABLE-12;
    private void sectors(Canvas c){
        float top=MB-TABLE,x0=ML+84,cw=(MR-14-x0)/3;
        line(c,ML+12,top,MR-12,top,1,LN);
        String[] rows={t("이번 랩"),t("직전 랩"),t("베스트")};
        for(int k=0;k<3;k++)bold(c,"S"+(k+1),x0+cw*(k+1)-8,top+15,11,MU,Paint.Align.RIGHT);
        for(int r=0;r<3;r++){float y=top+31+r*15;
            text(c,rows[r],ML+16,y,11,MU,Paint.Align.LEFT,Typeface.DEFAULT);
            for(int k=0;k<3;k++){
                long ms=r==0?run.sectorNow(k):r==1?(lap.laps>0?lap.finishedSectors[k]:-1):run.sectorBest[k];
                boolean best=r==0&&ms>0&&run.sectorBest[k]>0&&ms<run.sectorBest[k];   // this lap beats the best so far
                bold(c,LapTimer.format(ms),x0+cw*(k+1)-8,y,13,ms<0?MU:best?GOOD:r==2?ACC:TX,Paint.Align.RIGHT);
            }
        }
    }
    /** The circuit's track and line (a stamped bitmap), the lap so far over it, and the car. */
    private void map(Canvas c){
        if(stale(trackBmp,MR-ML,MB-MT)||bmpFor!=run.gen||bmpTheme!=Theme.current()||bmpMode!=Theme.modeAccent()||bmpRev!=lap.reverse())drawTrack();
        put(c,trackBmp,ML,MT,MR-ML,MB-MT);
        float[] b=lap.curPath();int bn=lap.curPoints();
        for(int i=1;i<bn;i++)line(c,sx(b[i*2-2]),sy(b[i*2-1]),sx(b[i*2]),sy(b[i*2+1]),3,ACC);
        double[] d=Double.isNaN(lap.x())||run.dist[run.circuit]>1000||!GpsFix.fresh()?null:dot();   // far off (on the way there) or GPS lost: no dot
        if(d==null)return;
        if(bn>0)line(c,sx(b[bn*2-2]),sy(b[bn*2-1]),sx(d[0]),sy(d[1]),3,ACC);   // the lap's line runs on to the dot
        float px=clamp(sx(d[0]),ML+10,MR-10),py=clamp(sy(d[1]),MT+34,MB-30);   // off the map (paddock, the road in): pinned to its edge
        dot(c,px,py,10,0xff040506);dot(c,px,py,7,BAD);ring(c,px,py,10,2,TX);
    }
    /** The track and its start / finish line, drawn once per circuit and theme into trackBmp: the outline alone is a few
     *  hundred strokes (KIC about 550), too many to repeat every frame on the head unit. */
    private Bitmap trackBmp;
    private int bmpFor=-1;
    private Theme bmpTheme;private int bmpMode;
    private boolean bmpRev;
    /** The circuit's fixed view: its centre in metres, pixels per metre, and where the centre sits on screen. */
    private double vx,vy;
    private float vk,vox,voy;
    private float sx(double x){return vox+(float)(x-vx)*vk;}
    private float sy(double y){return voy-(float)(y-vy)*vk;}
    @Override void trim(){super.trim();trackBmp=recycle(trackBmp);bmpFor=-1;wayBmp=recycle(wayBmp);}
    private void drawTrack(){
        float[] a=run.track;int an=a.length/2;
        double x0=Double.MAX_VALUE,x1=-Double.MAX_VALUE,y0=Double.MAX_VALUE,y1=-Double.MAX_VALUE;
        for(int i=0;i<an;i++){x0=Math.min(x0,a[i*2]);x1=Math.max(x1,a[i*2]);y0=Math.min(y0,a[i*2+1]);y1=Math.max(y1,a[i*2+1]);}
        vx=(x0+x1)/2;vy=(y0+y1)/2;float w=MR-ML-48,h=MB-MT-96-TABLE;
        vk=(float)Math.min(Math.min(w/Math.max(1,x1-x0),h/Math.max(1,y1-y0)),Math.min(w,h)/300);vox=(ML+MR)/2;voy=(MT+36+MB-TABLE-36)/2;
        recycle(trackBmp);trackBmp=sheet(MR-ML,MB-MT,false);Canvas bc=on(trackBmp);bc.translate(-ML,-MT);   // screen coordinates
        for(int i=0;i<an;i++){   // the track: thick, joints rounded with a dot
            int j=(i+1)%an;line(bc,sx(a[i*2]),sy(a[i*2+1]),sx(a[j*2]),sy(a[j*2+1]),10,TRACK);dot(bc,sx(a[i*2]),sy(a[i*2+1]),5,TRACK);
        }
        // the line across the track, 30 m each side (at least 14 px), chequered; either crossing direction draws the same
        float lx=sx(lap.lineX()),ly=sy(lap.lineY()),half=Math.max(14,(float)CircuitLap.HALF_M*vk),nx=(float)-lap.dirY(),ny=(float)lap.dirX();
        line(bc,lx-nx*half,ly+ny*half,lx+nx*half,ly-ny*half,6,0xfff2f2f4);
        for(int s=-2;s<2;s+=2){float f0=s/2f,f1=(s+1)/2f;line(bc,lx+nx*half*f0,ly-ny*half*f0,lx+nx*half*f1,ly-ny*half*f1,6,0xff111111);}
        // S1 · S2 ends: a short bar across the track and its name (the timing's lines, in the driving direction once known)
        TrackPath tp=run.trackPath;
        if(tp!=null)for(int k=0;k<2;k++){double at=lap.gate(k)*tp.length;if(lap.reverse())at=tp.length-at;
            double[] p0=tp.at(at-4),p1=tp.at(at+4);double dx=p1[0]-p0[0],dy=p1[1]-p0[1],n=Math.max(1e-6,Math.hypot(dx,dy));
            float gx=sx((p0[0]+p1[0])/2),gy=sy((p0[1]+p1[1])/2),ux=(float)(-dy/n),uy=(float)(-dx/n);   // across the track, screen y down
            line(bc,gx-ux*9,gy-uy*9,gx+ux*9,gy+uy*9,3,ACC);
            bold(bc,"S"+(k+1),gx+ux*20,gy+uy*20+4,11,ACC,Paint.Align.CENTER);}
        bmpFor=run.gen;bmpTheme=Theme.current();bmpMode=Theme.modeAccent();bmpRev=lap.reverse();
    }
    /** What a tap at x, y takes: NAME, a row of the open list (ROW0 + r, r 0 = the nearest), OUTSIDE (the list open: closes
     *  it), RESET (the corner: twice in 3 s), MODE (서킷 | 와인딩), LAPS (랩 기록: open / close, the panel closes it too), or -1. */
    private int place(float x,float y){
        if(x>=ML&&x<=MR&&y>=MT&&y<MT+48)return x>=SW_L-6&&!phone?MODE:NAME;
        if(listing){int r=(int)((y-LIST_T)/ROW);return x<ML||x>MR||y<LIST_T||r>order().length?OUTSIDE:ROW0+r;}
        if(style==1)return -1;
        if(lapsOpen&&x>=ML&&x<=MR&&y>=MT)return LAPS;
        return y<444?-1:x>=R-104?RESET:x>=L&&x<=L+104&&!phone?LAPS:-1;
    }
    private static final int NAME=0,OUTSIDE=1,RESET=2,MODE=3,LAPS=4,ROW0=10;
    @Override void taps(Taps t){
        for(java.util.Map.Entry<Integer,float[]> e:Taps.boxes(new Taps.Hit(){public int at(float x,float y){int p=place(x,y);return p==OUTSIDE?-1:p;}},0,52,800,480,4).entrySet()){int k=e.getKey();
            if(k==MODE){add(t,"circuit.mode","circuit | winding",style==1?"winding":"circuit",e.getValue());continue;}if(k==LAPS){add(t,"circuit.laps","saved laps",lapsOpen?"open":"",e.getValue());continue;}
            add(t,k==NAME?"circuit.list":k==RESET?"circuit.reset":"circuit.row."+(k-ROW0),k==NAME?"circuit list":k==RESET?"reset (twice in 3 s)":k==ROW0?"nearest":"circuit "+(k-ROW0),k==NAME&&listing?"open":"",e.getValue());}}
    @Override boolean tap(float x,float y){
        int p=place(x,y);
        if(p==MODE){   // 주행 중: two taps, as every screen's look
            if(!lookArmed(this,now)){askUntil=now+1800;return true;}
            askUntil=0;listing=lapsOpen=false;style=1-style;return true;}
        if(p==NAME){listing=!listing;return true;}   // the name: open / close the list
        if(listing){
            listing=false;
            if(p<ROW0)return true;   // outside the rows: just close
            int r=p-ROW0;int[] o=order();
            if(style==1)way.choose(r==0?-1:o[r-1]);else run.choose(r==0?-1:o[r-1],false);
            return true;
        }
        if(p==LAPS){lapsOpen=!lapsOpen;return true;}
        if(p!=RESET)return false;
        if(now-resetAsk<3000&&resetAsk>0){resetAsk=0;run.choose(run.chosen,true);}   // and the last fix again
        else resetAsk=now;
        return true;
    }
}
