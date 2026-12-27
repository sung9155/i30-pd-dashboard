package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

/** 세컨드 디스플레이 1·2·3페이지 (주행 · 성능 · 상태), made for the phone: the dashboard's look (the N palette remapped by the
 *  theme, its bold numbers, seven-segment digits, segmented bars, the RPM screen's 270° dial and shift dots, the race screen's
 *  G circle, MAX lines from Telemetry.Peak and DriveStats) laid out for the phone's own shape, any ratio, edge to edge: drawn
 *  in units where the short side is 480. Draws the published state only (CarEngine.state, CarEngine.stats). */
public final class PhonePage extends ClusterKit {
    public static final int DRIVE=0,PERF=1,STATUS=2,REPORT=3,TELEMETRY=4,HUD=5,HUD_CRUISE=6;   // HUD: HUD 주행 (0.76's HUD page, kept its number)   // REPORT: ReportPage (Board draws it)
    public static final String[] NAMES={"주행","성능","상태","리포트","텔레메트리","HUD 주행","HUD 크루징"};
    /** 텔레메트리's last seconds: Board copies MainActivity's Trail into it before each frame (null or empty: no graph). */
    public static Trail.Copy trail;
    /** The car's 변속 목표 rpm (RemoteConfig), 0: the redline. */
    public static int shiftTarget;
    /** The car's 속도 차임 km/h (RemoteConfig.overKmh), 0: off. HUD's speed turns red over it. */
    public static int overKmh;
    private static final PhonePage P=new PhonePage();
    private int kind;private float W,H;
    { themed=true; }

    /** One page into w x h pixels. */
    public static void draw(Canvas c,int kind,int w,int h,Telemetry.Sample[] s,Telemetry m,VehicleProfile prof,long now){
        if(s==null||s.length<Telemetry.LABELS.length)return;
        float k=Math.min(w,h)/480f;
        CarEngine.CarState st=CarEngine.state;long at=st!=null&&st.samples==s?st.at:now;   // the samples' ages count from the state's time
        ColdRpm.shown=st!=null&&st.samples==s?st.cold:prof!=null?ColdRpm.limit(ColdRpm.temp(s),prof):0;   // 냉간 한계: the state's, or (a replay, the demo) from these samples
        synchronized(P){Glide.bars(s,at,now);float g=Glide.rpm(s[0],at,now);P.rpmBar=Float.isNaN(g)?Float.NaN:Telemetry.displayValue(0,g);   // needles and bars glide (~12 lines a second, 30 fps), numbers do not
            P.kind=kind;P.W=w/k;P.H=h/k;P.s=s;P.model=m;P.st=CarEngine.stats;if(prof!=null)P.prof=prof;P.now=now;
            c.save();c.scale(k,k);P.draw(c);c.restore();}
    }

    // the dashboard's N palette (PitRenderer, RaceRenderer; Theme remaps it); green and amber are the semantic ok / caution
    // colours, never remapped. PANEL2 / ACC_DIM: Theme's PANEL and ACCENT_DIM roles (the car body, its glass).
    static final int BG=PitRenderer.BG,PANEL=PitRenderer.PANEL,PANEL2=0xff142129,LINE=PitRenderer.LINE,TRACK=RaceRenderer.TRACK,TEXT=PitRenderer.WHITE,
        MUTED=PitRenderer.MUTED,ACC=PitRenderer.BLUE,ACC_DIM=0xff233b46,RED=PitRenderer.RED,OK=RaceRenderer.GREEN,AMBER=PitRenderer.AMBER;
    static final float G=8;    // the gutter between panels
    private boolean land(){return W>=H;}
    private float rpmBar;
    /** B (owner 12-19): names (text 2) at normal weight; big numbers bold (owner 12-19 item 366 took the thin ones back).
     *  HUD keeps its bold names too: read in the windscreen, where thin strokes fade (owner: HUD 그대로). */
    @Override protected void text(Canvas c,String str,float x,float y,float size,int color,Paint.Align align,Typeface face){
        if(face==Typeface.DEFAULT_BOLD&&kind!=HUD&&kind!=HUD_CRUISE&&color==MUTED)face=Typeface.DEFAULT;
        super.text(c,str,x,y,size,color,align,face);}

    @Override protected void draw(Canvas c){
        fill(c,0,0,W,H,BG);
        switch(kind){case DRIVE:driveDial(c);break;case PERF:perfGauges(c);break;case TELEMETRY:telemetry(c);break;case HUD:case HUD_CRUISE:hud(c);break;default:statusCar(c);break;}
    }

    // ---- 주행 ----
    /** The RPM screen's dial (shift dots, red zone, the gear inside), speed big beside it, pedals and boost. */
    private void driveDial(Canvas c){
        if(land()){dial(c,G,G,H-G,H-G);driveSide(c,H,G,W-G,H-G);return;}
        if(H>=W*1.55f){dial(c,G,G,W-G,W-G);driveSide(c,G,W,W-G,H-G);return;}
        float t=Math.min(W,H-W*0.47f),m=W/2,y=t+(H-G-t)*0.56f;   // a short page (a tablet upright): the speed and the boost side by side under the dial
        dial(c,G,G,W-G,t-G);speedPanel(c,G,t,m-G/2,y-G);boostPanel(c,m+G/2,t,W-G,y-G);pedals(c,G,y,W-G,H-G);
    }
    private void driveSide(Canvas c,float l,float t,float r,float b){
        float h=b-t,y1=t+h*0.46f,y2=y1+h*0.27f;
        speedPanel(c,l,t,r,y1-G);
        pedals(c,l,y1,r,y2-G);
        boostPanel(c,l,y2,r,b);
    }
    // ---- 성능 ----
    /** Boost dial with MAX, the G circle with its max, 출력 and 토크 with their MAX lines. */
    private void perfGauges(Canvas c){
        if(land()){float cw=(W-4*G)/3;
            boostDial(c,G,G,G+cw,H-G);gPanel(c,2*G+cw,G,2*G+2*cw,H-G);
            float x=3*G+2*cw,m=(H-G)/2;peakPanel(c,x,G,W-G,m,Telemetry.POWER,"출력");peakPanel(c,x,m+G,W-G,H-G,Telemetry.TORQUE,"토크");}
        else{float a=H-4*G,rh=(a-Math.max(170,Math.min(a*0.25f,200)))/2;   // the two gauges take what the numbers (as wide as their cards) leave
            boostDial(c,G,G,W-G,G+rh);
            gPanel(c,G,2*G+rh,W-G,2*G+2*rh);
            float y=3*G+2*rh,m=(W-G)/2;peakPanel(c,G,y,m,H-G,Telemetry.POWER,"출력");peakPanel(c,m+G,y,W-G,H-G,Telemetry.TORQUE,"토크");}
    }
    // ---- 상태 ----
    /** The car from above with the tyres' pressure and temperature, the temperatures, battery, fuel, the clutches around. */
    private void statusCar(Canvas c){
        if(land()){float cw=(W-4*G)*0.3f,mw=(W-4*G)*0.4f;boolean five=cw<260;   // a tablet: half a cell is too narrow for a number, so one a row as upright
            cells(c,G,G,G+cw,H-G,five?PORT_L:LAND_L);tpms(c,2*G+cw,G,2*G+cw+mw,H-G);cells(c,3*G+cw+mw,G,W-G,H-G,five?PORT_R:LAND_R);}
        else{float ch=(H-4*G)*0.34f;
            tpms(c,G,G,W-G,G+ch);float y=2*G+ch,m=(W-G)/2;
            cells(c,G,y,m,H-G,PORT_L);cells(c,m+G,y,W-G,H-G,PORT_R);}
    }
    /** 상태's cells, one value each (design review 3: 주행 가능 · 평균 in one cell came out half the size of its neighbours).
     *  A row of two ids shares the column's width (wide landscape columns); portrait stacks five a column instead. */
    private static final int COOL=0,OIL=1,AIR=2,OUT=3,BAT=4,FUEL=5,RANGE=6,AVG=7,DCT=8,DCT_ODD=9,DCT_EVEN=10;
    private static final int[][] LAND_L={{COOL},{OIL},{AIR},{OUT}},LAND_R={{BAT},{FUEL},{RANGE,AVG},{DCT}},
        PORT_L={{COOL},{OIL},{AIR},{OUT},{BAT}},PORT_R={{FUEL},{RANGE},{AVG},{DCT_ODD},{DCT_EVEN}};
    private void cells(Canvas c,float l,float t,float r,float b,int[][] rows){
        float rh=(b-t-(rows.length-1)*G)/rows.length;
        for(int i=0;i<rows.length;i++){float y=t+i*(rh+G),cw=(r-l-(rows[i].length-1)*G)/rows[i].length;
            for(int j=0;j<rows[i].length;j++){float x=l+j*(cw+G);cell(c,rows[i][j],x,y,x+cw,y+rh);}}
    }
    private void cell(Canvas c,int id,float l,float t,float r,float b){
        int sig;String lab,tpl;
        switch(id){
            case COOL:sig=2;lab="냉각수";tpl="-88";break;
            case OIL:sig=Telemetry.OIL_ECU;lab="유온";tpl="-88";break;
            case AIR:sig=Telemetry.INTAKE;lab="흡기";tpl="-88";break;
            case OUT:sig=Telemetry.AMBIENT;lab="외기";tpl="-88";break;
            case BAT:sig=Telemetry.BAT_VOLTAGE;lab="배터리";tpl="88.8";break;
            case FUEL:sig=Telemetry.FUEL_LEVEL;lab="연료";tpl="888";break;
            case RANGE:sig=Telemetry.RANGE;lab="주행 가능";tpl="888";break;
            case AVG:sig=Telemetry.AVG_FUEL;lab="평균 연비";tpl="88.8";break;
            case DCT_ODD:sig=Telemetry.CLUTCH_ODD;lab=t("DCT 클러치")+" "+t("홀수단");tpl="888";break;
            case DCT_EVEN:sig=Telemetry.CLUTCH_EVEN;lab=t("DCT 클러치")+" "+t("짝수단");tpl="888";break;
            default:{float co=v(Telemetry.CLUTCH_ODD),ce=v(Telemetry.CLUTCH_EVEN);int cw=Math.max(warn(Telemetry.CLUTCH_ODD,co),warn(Telemetry.CLUTCH_EVEN,ce));
                panel(c,l,t,r,b,"DCT 클러치 홀 · 짝",cw);number(c,fmt("%.0f",co)+" · "+fmt("%.0f",ce),"888 · 888","°C",l+16,t+36,r-16,b-8,warnCol(cw,TEXT));return;}}
        float v=v(sig);int w=warn(sig,v);
        panel(c,l,t,r,b,lab,w);number(c,fmt(tpl.indexOf('.')>0?"%.1f":"%.0f",v),tpl,Telemetry.UNITS[sig],l+16,t+36,r-16,b-8,warnCol(w,TEXT));
    }
    // ---- pieces ----
    private void panel(Canvas c,float l,float t,float r,float b,String label,int warn){
        SpareCell.panel(c,p,path,this.r,l,t,r,b,col(PANEL),warn==2?danger():col(warn==1?AMBER:LINE),warn==2?3:warn==1?2:1);   // the dashboard's cell, the theme's shape
        if(label!=null)text(c,t(label),l+16,t+30,20,warn==2?danger():MUTED,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
    }
    /** The largest size template fits in w x h (the template, not the value: the size never jumps). */
    private float fit(String template,float w,float h){return Math.max(8,Math.min(h,w/Math.max(.01f,width(template,1,Typeface.DEFAULT_BOLD))));}
    private void number(Canvas c,String txt,String template,String unit,float l,float t,float r,float b,int color){
        float us=unit==null?0:Math.max(16,Math.min(26,(b-t)*0.3f)),uw=unit==null?0:width(unit,us,Typeface.DEFAULT)+8;
        float size=fit(template,r-l-uw,b-t);
        if(us>size/2){size=Math.max(8,Math.min(b-t,(r-l-8)/Math.max(.01f,width(template,1,Typeface.DEFAULT_BOLD)+width(unit,.5f,Typeface.DEFAULT))));us=size/2;uw=width(unit,us,Typeface.DEFAULT)+8;}   // a narrow box: the unit gives way with the number
        bold(c,txt,r-uw,b-size*0.1f,size,color,Paint.Align.RIGHT);
        if(unit!=null)text(c,unit,r,b-size*0.1f,us,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);
    }
    /** A named value as large as its panel takes it (b: the number's foot): under the name, or beside it in a low panel. note: a
     *  small line (MAX) at the right of the name, or under it when the number is beside. */
    private void value(Canvas c,String name,String note,String txt,String template,String unit,float l,float t,float r,float b){
        float h=b-t,us=Math.max(16,Math.min(26,h*0.2f)),uw=width(unit,us,Typeface.DEFAULT)+8,w=r-l-32-uw,tw=Math.max(.01f,width(template,1,Typeface.DEFAULT_BOLD));
        float nw=Math.max(width(t(name),20,Typeface.DEFAULT),note==null?0:width(note,18,Typeface.DEFAULT))+16;
        float under=Math.min((h-38)/0.74f,w/tw),beside=Math.min((h-12)/0.74f,(w-nw)/tw),size=Math.max(8,Math.max(under,beside));   // 0.74: a digit's height
        if(note!=null){if(beside>under)text(c,note,l+16,t+52,18,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);else fitText(c,note,r-16,t+30,18,r-l-42-width(t(name),20,Typeface.DEFAULT),MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);}
        bold(c,txt,r-16-uw,b,size,TEXT,Paint.Align.RIGHT);text(c,unit,r-16,b,us,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);
    }
    private void segbar(Canvas c,float l,float t,float r,float b,float frac,int n,int on){
        float w=(r-l)/n;frac=clamp(frac,0,1);
        for(int i=0;i<n;i++){float x=l+i*w;fill(c,x+1,t,x+w-2,b,i<frac*n-.001f?on:TRACK);}
    }
    private int warn(int sig,float v){
        if(Float.isNaN(v))return 0;
        switch(sig){
            case 2:return v>=110?2:v>=105?1:0;
            case Telemetry.OIL_ECU:return v>=130?2:v>=120?1:0;
            case Telemetry.BAT_VOLTAGE:return v<11.8f?2:v<12.3f?1:0;
            case Telemetry.CLUTCH_ODD:case Telemetry.CLUTCH_EVEN:return v>=200?2:v>=170?1:0;
            case Telemetry.TPMS_FL:case Telemetry.TPMS_FR:case Telemetry.TPMS_RL:case Telemetry.TPMS_RR:return v<28?2:v<30?1:0;
            case Telemetry.FUEL_LEVEL:return v<8?2:v<15?1:0;
            default:return 0;}
    }
    private int warnCol(int w,int normal){return w==2?(blink(now,800)?danger():TEXT):w==1?AMBER:normal;}

    /** The RPM screen's dial: 270°, ticks every 1000, the red zone, the fill turning amber then red near the shift point,
     *  12 shift dots that flash at it, the gear in the middle. */
    private void dial(Canvas c,float l,float t,float r,float b){
        panel(c,l,t,r,b,null,0);
        float R=Math.min((r-l-24)/1.94f,(b-t-24)/1.97f),cx=(l+r)/2,cy=(t+b)/2+R*0.135f;   // from the dots over the arc (1.12 R) to MAX between its ends (0.85 R)
        float max=prof.maxRpm,red=prof.redline,rpm=v(0),tgt=shiftTarget>0?shiftTarget:red;
        float ring=R*0.86f,wid=R*0.1f;
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(wid);
        this.r.set(cx-ring,cy-ring,cx+ring,cy+ring);
        p.setColor(col(TRACK));c.drawArc(this.r,135,270,false,p);
        p.setColor(col(0xff5a1a22));c.drawArc(this.r,135+270*red/max,270-270*red/max,false,p);
        float rg=Float.isNaN(rpm)?rpm:rpmBar;   // the arc glides, the number below does not
        if(!Float.isNaN(rg)){float f=clamp(rg/max,0,1);p.setColor(col(rg>=tgt?RED:rg>=tgt-1000?AMBER:ACC));c.drawArc(this.r,135,270*f,false,p);}
        ColdRpm.arc(c,this.r,135,270,max,red,wid,R*0.03f);   // 냉간 한계
        p.setStyle(Paint.Style.FILL);
        for(int k=0;k<=max;k+=500){float d=-135+270*k/max;boolean major=k%1000==0;
            line(c,px(cx,R*(major?0.66f:0.71f),d),py(cy,R*(major?0.66f:0.71f),d),px(cx,R*0.77f,d),py(cy,R*0.77f,d),major?3:1.5f,k>=red?RED:MUTED);
            if(major)bold(c,String.valueOf(k/1000),px(cx,R*0.54f,d),py(cy,R*0.54f,d)+R*0.05f,R*0.13f,k>=red?RED:TEXT,Paint.Align.CENTER);}
        // shift dots: green, amber, red as the rpm nears the shift point; all flash blue over it
        float from=tgt-1500;boolean over=!Float.isNaN(rpm)&&rpm>=tgt,on=blink(now,160);
        for(int i=0;i<12;i++){float d=-60+120*(i+.5f)/12;boolean lit=!Float.isNaN(rpm)&&rpm>=from+1500*(i+1)/12f;
            int col=over?(on?ACC:ACC_DIM):lit?(i<5?OK:i<9?AMBER:RED):TRACK;dot(c,px(cx,R*1.08f,d),py(cy,R*1.08f,d),R*0.04f,col);}
        String g=gear();
        bold(c,g,cx,cy+R*0.2f,R*0.62f,manualGate(g)||g.length()==1&&Character.isDigit(g.charAt(0))?ACC:TEXT,Paint.Align.CENTER);
        text(c,fmt("%.0f",rpm),cx,cy+R*0.5f,R*0.15f,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
        text(c,"rpm",cx,cy+R*0.66f,R*0.09f,MUTED,Paint.Align.CENTER,Typeface.DEFAULT);
        float mx=st!=null?st.maxRpm:Float.NaN;
        if(!Float.isNaN(mx))text(c,"MAX "+Math.round(mx),cx,cy+R*0.84f,Math.max(16,R*0.085f),MUTED,Paint.Align.CENTER,Typeface.DEFAULT);
    }
    private void speedPanel(Canvas c,float l,float t,float r,float b){
        panel(c,l,t,r,b,"속도",0);
        value(c,"속도",null,fmt("%.0f",v(7)),"888","km/h",l,t,r,b-12);
    }
    private void pedals(Canvas c,float l,float t,float r,float b){
        panel(c,l,t,r,b,null,0);
        float m=(t+b)/2,x=l+16,w=r-16-x;
        float th=v(9),br=v(10),most=(w-10)/Math.max(.01f,Math.max(width(t("가속"),1,Typeface.DEFAULT),width(t("브레이크"),1,Typeface.DEFAULT))+width("88.8 bar",1.1f,Typeface.DEFAULT_BOLD));
        pedal(c,t("가속"),fmt("%.0f",th)+" %",x,w,r,t,m-4,Float.isNaN(th)?0:Glide.bar(9,th)/100,ACC,most);
        pedal(c,t("브레이크"),fmt("%.1f",br)+" bar",x,w,r,m,b-8,Float.isNaN(br)?0:br/80,RED,most);
    }
    /** One pedal in t..b: the name and value on a line, the bar under it (a short or narrow panel shrinks the text, never overlaps it; most: the largest both rows take). */
    private void pedal(Canvas c,String name,String value,float x,float w,float r,float t,float b,float f,int color,float most){
        float h=b-t,s=Math.max(Math.min(13,most),Math.min(Math.min(20,most),h*0.42f)),base=t+6+s,bt=Math.min(b-4,base+Math.max(4,h*0.1f));
        text(c,name,x,base,s,MUTED,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
        text(c,value,r-16,base,s*1.1f,TEXT,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);
        segbar(c,x,bt,x+w,b,f,30,color);
    }
    private void boostPanel(Canvas c,float l,float t,float r,float b){
        panel(c,l,t,r,b,"부스트",0);
        float v=v(Telemetry.BOOST),top=boostTop(),mx=st!=null?st.maxBoost:Float.NaN;
        float bh=Math.min(16,(b-t)*0.12f);
        value(c,"부스트",Float.isNaN(mx)?null:"MAX "+fmt("%.2f",mx),fmt("%.2f",v),"-0.00","bar",l,t,r,b-bh-22);
        float x0=l+16,x1=r-16,z=x0+(x1-x0)*BoostCluster.scale(0,top);   // -0.2 .. top (owner 12-16), the zero marked
        fill(c,x0,b-bh-10,x1,b-10,TRACK);
        if(!Float.isNaN(v)){float gv=Glide.bar(Telemetry.BOOST,v),x=x0+(x1-x0)*clamp(BoostCluster.scale(gv,top),0,1);fill(c,Math.min(z,x),b-bh-10,Math.max(z,x),b-10,v>0?ACC:MUTED);}
        line(c,z,b-bh-16,z,b-4,2,TEXT);
        if(!Float.isNaN(mx)){float x=x0+(x1-x0)*clamp(BoostCluster.scale(mx,top),0,1);line(c,x,b-bh-16,x,b-4,3,RED);}
    }
    /** The race screen's G circle: rings at 0.5 and 1 G, the dot, the max so far. */
    private void gPanel(Canvas c,float l,float t,float r,float b){
        panel(c,l,t,r,b,"G",0);
        float lat=v(11),lon=v(12),cx=(l+r)/2,cy=(t+b)/2-4,R=Math.min(r-l-32,b-t-40)/2;
        ring(c,cx,cy,R,2,LINE);ring(c,cx,cy,R*0.5f,1.5f,LINE);line(c,cx-R,cy,cx+R,cy,1,LINE);line(c,cx,cy-R,cx,cy+R,1,LINE);
        float mg=st!=null?st.maxG:Float.NaN;
        if(!Float.isNaN(mg))ring(c,cx,cy,R*clamp(mg,0,1.2f)/1.2f*1.2f,2,AMBER);
        if(!Float.isNaN(lat)&&!Float.isNaN(lon))dot(c,cx+R*clamp(lat,-1.2f,1.2f)/1.2f*1.2f,cy-R*clamp(lon,-1.2f,1.2f)/1.2f*1.2f,R*0.08f,RED);
        float g=Float.isNaN(lat)||Float.isNaN(lon)?Float.NaN:(float)Math.hypot(lat,lon);
        bold(c,fmt("%.2f",g),r-16,t+34,26,TEXT,Paint.Align.RIGHT);
        boolean one=width(t("횡")+" +0.00   "+t("종")+" +0.00",18,Typeface.DEFAULT)+width("MAX 0.00",18,Typeface.DEFAULT)+12<=r-l-32;   // a narrow card: MAX on a line of its own
        if(!Float.isNaN(mg))text(c,"MAX "+fmt("%.2f",mg),r-16,one?b-14:b-38,18,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);
        text(c,t("횡")+" "+fmt("%+.2f",lat)+"   "+t("종")+" "+fmt("%+.2f",lon),l+16,b-14,18,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    /** A 240° boost dial, -0.2 .. the scale's top (owner 12-16), the zero and the MAX marked. */
    private void boostDial(Canvas c,float l,float t,float r,float b){
        panel(c,l,t,r,b,"부스트",0);
        float v=v(Telemetry.BOOST),top=boostTop(),mx=st!=null?st.maxBoost:Float.NaN;
        float cx=(l+r)/2,R=Math.min((r-l-32)/2.16f,(b-t-28)/1.72f),cy=(t+b)/2+R*0.25f;   // the arc's own box: 1.1 R over its middle, 0.6 R under
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(R*0.12f);this.r.set(cx-R,cy-R,cx+R,cy+R);
        p.setColor(col(TRACK));c.drawArc(this.r,150,240,false,p);
        if(!Float.isNaN(v)){float z=150+240*BoostCluster.scale(0,top),a=150+240*clamp(BoostCluster.scale(Glide.bar(Telemetry.BOOST,v),top),0,1);p.setColor(col(v>0?ACC:MUTED));c.drawArc(this.r,Math.min(z,a),Math.abs(a-z),false,p);}
        p.setStyle(Paint.Style.FILL);
        for(float k=BoostCluster.LO;k<=top+.001f;k=k<0?0:k+0.5f){float d=-120+240*BoostCluster.scale(k,top);boolean whole=k>=0&&Math.abs(k-Math.round(k))<.01f;   // a dim tick at the -0.2 end, then every 0.5 from 0
            line(c,px(cx,R*0.72f,d),py(cy,R*0.72f,d),px(cx,R*0.82f,d),py(cy,R*0.82f,d),whole?3:1.5f,k<0?TRACK:MUTED);
            if(whole)text(c,String.valueOf(Math.round(k)),px(cx,R*0.58f,d),py(cy,R*0.58f,d)+R*0.05f,R*0.13f,TEXT,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);}
        if(!Float.isNaN(mx)){float d=-120+240*clamp(BoostCluster.scale(mx,top),0,1);line(c,px(cx,R*0.86f,d),py(cy,R*0.86f,d),px(cx,R*1.14f,d),py(cy,R*1.14f,d),4,RED);
            text(c,"MAX "+fmt("%.2f",mx),r-16,t+30,18,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);}
        bold(c,fmt("%.2f",v),cx,cy+R*0.18f,R*0.30f,TEXT,Paint.Align.CENTER);
        text(c,"bar",cx,cy+R*0.42f,R*0.14f,MUTED,Paint.Align.CENTER,Typeface.DEFAULT);
    }
    /** 출력 / 토크: the value now, big, and its MAX line (Telemetry.Peak: "MAX 207 PS @5820"). */
    private void peakPanel(Canvas c,float l,float t,float r,float b,int sig,String label){
        panel(c,l,t,r,b,label,0);
        String ln=PowerBand.learning(prof.redline),mx=Telemetry.peak(sig).text(true,true);float v=v(sig);   // ln: under 100 %, how far the car's curve is (the dashboard's 출력·토크 screen too)
        float ms=mx==null?0:Math.min(Math.min(18,(b-t)*0.12f),(r-l-32)/Math.max(.01f,width(mx,1,Typeface.DEFAULT)));
        if(Float.isNaN(v))text(c,ln!=null?ln:"—",(l+r)/2,(t+b)/2+14,Math.max(16,Math.min(26,(b-t)*0.12f)),MUTED,Paint.Align.CENTER,Typeface.DEFAULT);   // no value yet: what is missing, not a big dash (design review 3)
        else{if(ln!=null)text(c,ln,r-16,t+30,18,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);number(c,fmt("%.0f",v),"888",Telemetry.UNITS[sig],l+16,t+40,r-16,b-ms-22,TEXT);}
        if(mx!=null)text(c,mx,r-16,b-14,ms,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);   // MAX as on every page: muted, plain
    }
    /** The car from above, a tyre at each corner with its pressure (and temperature when the car sends it). */
    private void tpms(Canvas c,float l,float t,float r,float b){
        int[] ps={Telemetry.TPMS_FL,Telemetry.TPMS_FR,Telemetry.TPMS_RL,Telemetry.TPMS_RR},ts={Telemetry.TIRE_TEMP_FL,Telemetry.TIRE_TEMP_FR,Telemetry.TIRE_TEMP_RL,Telemetry.TIRE_TEMP_RR};
        int worst=0;for(int i:ps)worst=Math.max(worst,warn(i,v(i)));
        panel(c,l,t,r,b,t("타이어")+" · "+Telemetry.UNITS[Telemetry.TPMS_FL],worst);   // the name alone: "타이어 · psi" is no key
        float cx=(l+r)/2,cy=(t+b)/2+12,ch=Math.min(b-t-80,(r-l)*0.9f),cw=ch*0.42f;
        round(c,cx-cw/2,cy-ch/2,cx+cw/2,cy+ch/2,cw*0.3f,PANEL2);outline(c,cx-cw/2,cy-ch/2,cx+cw/2,cy+ch/2,cw*0.3f,2,LINE);
        round(c,cx-cw*0.36f,cy-ch*0.24f,cx+cw*0.36f,cy-ch*0.06f,8,ACC_DIM);   // windscreen
        round(c,cx-cw*0.36f,cy+ch*0.22f,cx+cw*0.36f,cy+ch*0.34f,8,ACC_DIM);   // rear glass
        float vs=Math.min(68,Math.min(ch*0.27f,((r-l)/2-cw/2-44)/Math.max(.01f,width("88",1,Typeface.DEFAULT_BOLD))));   // the room beside the car
        for(int i=0;i<4;i++){boolean right=i%2==1,rear=i>=2;float ty=cy+(rear?ch*0.28f:-ch*0.28f),tx=cx+(right?1:-1)*cw/2;
            float v=v(ps[i]);int w=warn(ps[i],v);
            round(c,tx-10,ty-ch*0.1f,tx+10,ty+ch*0.1f,6,w>0?warnCol(w,TEXT):MUTED);
            float x=right?tx+28:tx-28;Paint.Align al=right?Paint.Align.LEFT:Paint.Align.RIGHT;
            bold(c,fmt("%.0f",v),x,ty+vs*0.3f,vs,warnCol(w,TEXT),al);
            float tt=v(ts[i]);if(!Float.isNaN(tt))text(c,fmt("%.0f",tt)+" °C",x,ty+vs*0.3f+vs*0.55f,vs*0.38f,MUTED,al,Typeface.DEFAULT);}
    }
    // ---- HUD (owner 2026-12-11, v2): read off the windscreen (the phone flat on the dash; MainActivity's HUD 모드 flips the
    // board). Pure black (the glass shows black as nothing), bright ink only, no panels: the speed biggest, one context, the
    // rest only when it happens (turn signals, the shift point, one warning). What other HUDs show and why:
    // i30pd_port/logs/2026-12-11/hud_layout_v2/research.md. Two pages (owner 12-11: both): HUD 주행 and HUD 크루징. ----
    private static final String[] HUD_WARN={"냉각수","유온","배터리","연료","클러치","타이어"},HUD_FMT={"%.0f","%.0f","%.1f","%.0f","%.0f","%.0f"};
    /** The signals warned about (warn()), each with its name in HUD_WARN. */
    private static final int[] HUD_SIG={2,Telemetry.OIL_ECU,Telemetry.BAT_VOLTAGE,Telemetry.FUEL_LEVEL,Telemetry.CLUTCH_ODD,Telemetry.CLUTCH_EVEN,
        Telemetry.TPMS_FL,Telemetry.TPMS_FR,Telemetry.TPMS_RL,Telemetry.TPMS_RR},HUD_NAME={0,1,2,3,4,4,5,5,5,5};
    private static final String[] HUD_FLAG={"문 열림","주차 브레이크","엔진 경고등"};
    /** The car's last {"navi"} line (CarOutlet.naviLine), its texts made once when it comes; null: no guidance, no camera. */
    public static final class Nav{
        final String turn,dist,cam;String toward,towSep;final int angle,mark,lim,avg;final boolean over,dest;final float dk;final String eta;
        /** In the app's language (UiText), made again when it changes: a line that came before the car's language setting
         *  kept "6min" beside a Korean turn (12-17 emulator). */
        String left,avgText;private String lang;
        Nav(String turn,int angle,int mark,int m,float dk,String eta,int lim,int cam,int avg,boolean over,String toward){
            this.turn=turn;this.toward=toward==null?"":toward;this.towSep=this.toward.isEmpty()?"":" · "+this.toward;this.angle=angle;this.mark=mark;this.dist=turn==null?"":Tbt.distance(m);this.lim=lim;this.cam=lim>0?SpeedCam.distance(cam):"";this.avg=avg;this.over=over;
            this.dk=dk;this.eta=eta;this.dest=Tbt.TO_DEST.equals(turn)&&eta!=null;words();}   // on the way to the destination (owner 12-18): the arrival in the 방면's place
        /** left · avgText for the language now (hudNav, each frame: a new string only when the language changed). */
        void words(){String lg=com.veloster.i18n.UiText.language();if(lg!=null&&lg.equals(lang))return;lang=lg;
            avgText=t("평균")+" "+avg;left=(dk>0?Fmt.f("%.1f km",dk):"")+(eta!=null?(dk>0?" · ":"")+t("도착 %s").replace("%s",eta):"");
            if(dest){toward=t("도착 %s").replace("%s",eta);towSep=" · "+toward;left="";}}   // what is left is the turn's distance already   // the car's arrival time (12-17; an older car's "min" was its minute, dropped)
        /** A row to show: a turn or a camera (what is left to the destination rides along only). */
        boolean row(){return turn!=null||lim>0;}
        boolean both(){return turn!=null&&lim>0;}
    }
    public static volatile Nav nav;
    /** MainActivity: a {"navi"} line (null: the link went away). */
    /** The car guides a route now and takes 경유지 (its line's "way"; an older car sends none). */
    private static volatile boolean way;
    public static boolean wayPoints(){return way;}
    public static void nav(java.util.Map<String,Object> j){
        way=j!=null&&Integer.valueOf(1).equals(num(j.get("way")));
        if(j==null||!Integer.valueOf(1).equals(num(j.get("navi")))){nav=null;return;}
        Object t=j.get("t");
        nav=new Nav(t instanceof String?(String)t:null,num(j.get("a")),num(j.get("k")),num(j.get("m")),j.get("dk") instanceof Number?((Number)j.get("dk")).floatValue():-1,
            j.get("eta") instanceof String?(String)j.get("eta"):null,num(j.get("lim")),num(j.get("cam")),j.containsKey("avg")?num(j.get("avg")):-1,Boolean.TRUE.equals(j.get("over")),
            j.get("x") instanceof String?(String)j.get("x"):null);
    }
    private static Integer num(Object o){return o instanceof Number?((Number)o).intValue():0;}
    private void hud(Canvas c){
        c.drawColor(0xff000000);
        if(kind==HUD_CRUISE)hudCruise(c);else hudDrive(c);
    }
    /** HUD 주행: shift lights across the top, the speed and the gear big, boost · coolant · oil small at the foot (a warning
     *  takes their place), the turn signals at the sides. */
    private void hudDrive(Canvas c){
        Nav n=nav;boolean row=n!=null&&n.row();   // guidance: a taller foot row for it, a warning over the shift lights
        float m=Math.min(W,H),bh=m*0.11f,foot=m*(row?land()||n.turn==null?0.3f:0.56f:0.2f),top=G+bh+3*G,bot=H-G-foot-G;
        if(!(row&&hudWarn(c,G*2,G,W-G*2,G+bh)))hudLights(c,G*2,G,W-G*2,G+bh);
        float kmh=v(7);String g=gear();
        if(land()){float a=m*0.15f,gx=W*0.66f;
            hudTurn(c,G+a*0.5f,(top+bot)/2,a,-1);hudTurn(c,W-G-a*0.5f,(top+bot)/2,a,1);
            hudSpeed(c,fmt("%.0f",kmh),Telemetry.UNITS[7],G+a+G,top,gx,bot,speedCol(kmh));
            hudGear(c,g,gx+G,top+(bot-top)*0.12f,W-2*G-a,bot-(bot-top)*0.12f,gearCol(g));}
        else{float sy=top+(bot-top)*0.6f,a=m*0.16f;
            hudSpeed(c,fmt("%.0f",kmh),Telemetry.UNITS[7],G*2,top,W-G*2,sy,speedCol(kmh));
            hudTurn(c,G+a*0.5f,(sy+bot)/2,a,-1);hudTurn(c,W-G-a*0.5f,(sy+bot)/2,a,1);
            hudGear(c,g,G+a+G,sy+G,W-G-a-G,bot,gearCol(g));}
        float l=G*2,r=W-G*2,t=H-G-foot,b=H-G;
        if(row){hudNav(c,n,l,t,r,b);return;}
        if(hudWarn(c,l,t,r,b))return;
        float cw=(r-l)/3;
        hudSmall(c,"부스트",fmt("%.2f",v(Telemetry.BOOST)),Telemetry.UNITS[Telemetry.BOOST],l,t,l+cw,b,TEXT);
        float ct=v(2);hudSmall(c,"냉각수",fmt("%.0f",ct),"°C",l+cw,t,l+2*cw,b,warnCol(warn(2,ct),TEXT));
        float ot=v(Telemetry.OIL_ECU);hudSmall(c,"유온",fmt("%.0f",ot),"°C",l+2*cw,t,r,b,warnCol(warn(Telemetry.OIL_ECU,ot),TEXT));
    }
    /** HUD 크루징: the speed alone and biggest, the turn signals beside it; under it the gear, outside, range and the clock;
     *  over it the 속도 차임 setting and a warning when there is one. No RPM until the shift point: then a red band flashes. */
    private void hudCruise(Canvas c){
        Nav n=nav;boolean row=n!=null&&n.row();   // guidance: its row in place of the foot row, taller; a camera's limit hides the chime (speedCol)
        float m=Math.min(W,H),head=m*0.15f,foot=m*(row?0.3f:0.17f),top=G+head+G,bot=H-G-foot-G;   // bot: landscape's foot row
        float rpm=v(0),tgt=shiftTarget>0?shiftTarget:prof.redline;
        if(!Float.isNaN(rpm)&&rpm>=tgt&&blink(now,160))fill(c,G*2,G,W-G*2,G+m*0.035f,RED);
        boolean warned=hudWarn(c,W*0.22f,G+m*0.045f,W*0.78f,G+head);
        if(overKmh>0&&!warned&&!(n!=null&&n.lim>0)){float s=head*0.42f;text(c,t("차임"),W/2-G,G+head*0.75f,s*0.7f,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);
            bold(c,String.valueOf(overKmh),W/2+G,G+head*0.75f,s,MUTED,Paint.Align.LEFT);}
        float kmh=v(7),l=G*2,r=W-G*2;
        String g=gear();float out=v(14),rg=v(Telemetry.RANGE);
        java.util.Calendar cal=wallClock();String clock=hudClock(cal.get(java.util.Calendar.HOUR_OF_DAY),cal.get(java.util.Calendar.MINUTE));
        int oc=!Float.isNaN(out)&&out<=3?AMBER:TEXT,rc=!Float.isNaN(rg)&&rg<50?AMBER:TEXT;   // 3 °C and under: ice; under 50 km left
        if(land()){float a=m*0.17f,t=H-G-foot,b=H-G,cw=(r-l)/4;
            hudTurn(c,G+a*0.6f,(top+bot)/2,a,-1);hudTurn(c,W-G-a*0.6f,(top+bot)/2,a,1);
            hudSpeed(c,fmt("%.0f",kmh),Telemetry.UNITS[7],G+a*1.2f+G,top,W-G-a*1.2f-G,bot,speedCol(kmh));
            if(row){hudNav(c,n,l,t,r,b);return;}
            hudSmall(c,null,g,null,l,t,l+cw,b,gearCol(g));
            hudSmall(c,null,fmt("%.0f",out),"°C",l+cw,t,l+2*cw,b,oc);
            hudSmall(c,null,fmt("%.0f",rg),"km",l+2*cw,t,l+3*cw,b,rc);
            hudSmall(c,null,clock,null,l+3*cw,t,r,b,TEXT);}
        else{float a=m*0.16f,fp=m*(row?n.turn!=null?0.56f:0.3f:0.24f),t=H-G-fp,b=H-G,sy=top+(t-top)*0.62f,cw=(r-l)/3;   // portrait: the gear between the signals, three below
            hudSpeed(c,fmt("%.0f",kmh),Telemetry.UNITS[7],l,top,r,sy,speedCol(kmh));
            hudTurn(c,G+a*0.6f,(sy+t)/2,a,-1);hudTurn(c,W-G-a*0.6f,(sy+t)/2,a,1);
            hudGear(c,g,G+a*1.2f+G,sy+2*G,W-G-a*1.2f-G,t-2*G,gearCol(g));
            if(row){hudNav(c,n,l,t,r,b);return;}
            hudSmall(c,null,fmt("%.0f",out),"°C",l,t,l+cw,b,oc);
            hudSmall(c,null,fmt("%.0f",rg),"km",l+cw,t,l+2*cw,b,rc);
            hudSmall(c,null,clock,null,l+2*cw,t,r,b,TEXT);}
    }
    /** Red over the camera's limit while the navi announces one, else over the car's 속도 차임 (one line at a time, never both). */
    private int speedCol(float kmh){Nav n=nav;int over=n!=null&&n.lim>0?n.lim:overKmh;return over>0&&!Float.isNaN(kmh)&&kmh>over?danger():TEXT;}
    /** The guidance row: the turn's arrow, its distance big and what it is under it; at the right a camera's limit sign with
     *  its distance (a section: the average, red over the limit); what is left to the destination between, when it fits.
     *  Portrait (12-17 emulator: no 방면, nothing left shown, the page dots on the words): the turn, its 방면 on a line of its
     *  own, then what is left at the left and the camera at the right, all above the page dots (DOTS). */
    private void hudNav(Canvas c,Nav n,float l,float t,float r,float b){
        n.words();
        if(!land()){b-=DOTS;
            if(n.turn!=null){float hh=b-t,h1=hh*0.5f,ts=h1*0.26f,y=t+h1+ts*1.05f;
                navPart(c,n,1|4|8,l,t,r,t+h1);
                if(n.toward.length()>0){float x=l+h1+G;text(c,clip(n.toward,ts,r-x),x,y,ts,TEXT,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);}
                navPart(c,n,2,l,y+ts*0.6f+G,r,b);return;}}
        if(n.both()&&r-l<(b-t)*5){float mid=t+(b-t)*0.55f;navPart(c,n,1,l,t,r,mid);navPart(c,n,2,l,mid+G,r,b);}   // narrow: the camera under the turn
        else navPart(c,n,3,l,t,r,b);
    }
    /** Room kept under the portrait guidance for the page dots (Board.chrome: 8 dp from the bottom, 4 dp round). */
    static final float DOTS=2*G;
    /** parts: 1 the turn, 2 the camera, 3 both side by side; 4: the turn without its 방면, 8: without what is left (portrait
     *  puts both on lines of their own). */
    private final float[] arrowPts=new float[PitRenderer.ARROW_PTS];
    private void navPart(Canvas c,Nav n,int parts,float l,float t,float r,float b){
        float h=b-t,x=l,xr=r;boolean turned=false;
        if(n.lim>0&&(parts&2)!=0){float rad=h*0.42f,cx=r-rad,cy=(t+b)/2;
            dot(c,cx,cy,rad,0xffffffff);ring(c,cx,cy,rad*0.86f,rad*0.2f,RED);
            String lim=String.valueOf(n.lim);bold(c,lim,cx,cy+rad*0.3f,rad*(lim.length()>2?0.72f:0.88f),0xff000000,Paint.Align.CENTER);
            boolean hot=n.over||n.avg>n.lim;float ds=h*0.34f,dx=cx-rad-G*1.5f;
            if(n.avg>=0){bold(c,n.cam,dx,t+h*0.45f,ds,TEXT,Paint.Align.RIGHT);
                text(c,n.avgText,dx,b-h*0.08f,h*0.26f,hot?danger():MUTED,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);}
            else bold(c,n.cam,dx,cy+ds*0.36f,ds,hot?danger():TEXT,Paint.Align.RIGHT);
            xr=dx-Math.max(width(n.cam,ds,Typeface.DEFAULT_BOLD),n.avg>=0?width(n.avgText,h*0.26f,Typeface.DEFAULT_BOLD):0)-G*3;}
        float ls=h*0.24f;
        if(n.turn!=null&&(parts&1)!=0){turned=true;float s=h*0.44f,cx=l+h*0.5f,cy=(t+b)/2;
            int ink=col(TEXT);   // the car's header icon: ↱ for a right turn, the roundabout / exit / fork / pin / bridge / tunnel / ferry marks (Tbt.mark)
            if(!NaviMarks.draw(c,p,path,arrowPts,cx,cy,s,n.mark,n.angle,ink,(ink&0x00ffffff)|0x50000000))PitRenderer.turnArrow(c,p,path,arrowPts,cx,cy,s,n.angle,ink);
            x=l+h+G;float ds=Math.min(h*0.5f,fit("8.8 km",Math.max(1,xr-x),h*0.5f)),bs=h*0.26f;
            bold(c,n.dist,x,t+h*0.52f,ds,TEXT,Paint.Align.LEFT);
            String lb=t(n.turn);float lw=width(lb,bs,Typeface.DEFAULT_BOLD);
            text(c,lb,x,b-h*0.08f,bs,ACC,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
            if((parts&4)==0&&n.toward.length()>0){   // 방면 after it (12-17); short of room: cut with … (12-17 emulator: English dropped it), what is left kept when both fit
                float leftW=n.left.length()>0?width(n.left,ls,Typeface.DEFAULT_BOLD)+G*3:0,room=xr-x-lw,full=width(n.towSep,bs,Typeface.DEFAULT_BOLD);
                float tr=full<=room-leftW?full:room-leftW>=bs*4?room-leftW:room;
                if(tr>=bs*3){String tw=clip(n.towSep,bs,tr);text(c,tw,x+lw,b-h*0.08f,bs,ACC,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);lw+=width(tw,bs,Typeface.DEFAULT_BOLD);}}
            x+=Math.max(width(n.dist,ds,Typeface.DEFAULT_BOLD),lw)+G*3;}
        if((parts&8)==0&&n.left.length()>0&&xr-x>=width(n.left,ls,Typeface.DEFAULT_BOLD))text(c,n.left,turned?xr:x,(t+b)/2+ls*0.36f,ls,MUTED,turned?Paint.Align.RIGHT:Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
    }
    /** s in bold at size, cut to room with … (the last one kept: no new string a frame while the guidance stands). */
    private String clip(String s,float size,float room){
        if(s==clipIn&&size==clipSize&&room==clipRoom)return clipOut;
        String o=s;if(width(s,size,Typeface.DEFAULT_BOLD)>room){int k=s.length();while(k>1&&width(s.substring(0,k)+"…",size,Typeface.DEFAULT_BOLD)>room)k--;o=s.substring(0,k)+"…";}
        clipIn=s;clipSize=size;clipRoom=room;clipOut=o;return o;}
    private String clipIn,clipOut;private float clipSize,clipRoom;
    private int gearCol(String g){return manualGate(g)||g.length()==1&&Character.isDigit(g.charAt(0))?ACC:TEXT;}
    private final String[] clockMemo=new String[24*60];
    private String hudClock(int hh,int mm){int i=hh*60+mm;String s=clockMemo[i];   // one string a minute, kept (no garbage a frame); 24-hour: 12-hour is the night screen's only (owner 12-12)
        if(s==null){s=(hh<10?"0":"")+hh+":"+(mm<10?"0":"")+mm;clockMemo[i]=s;}
        return s;}
    /** Digits' height to their size (Pretendard and Roboto bold: ~0.72): sizes fit the box by the digits, not the em. */
    private static final float CAP=0.73f;
    /** The speed as big as "888" fits, the unit under it, the two centred in the box. */
    private void hudSpeed(Canvas c,String txt,String unit,float l,float t,float r,float b,int color){
        float us=Math.max(18,(b-t)*0.08f),gap=us*0.6f,size=fit("888",r-l,(b-t-us-gap)/CAP),y=t+(b-t-(size*CAP+gap+us))/2+size*CAP;
        bold(c,txt,(l+r)/2,y,size,color,Paint.Align.CENTER);
        text(c,unit,(l+r)/2,y+gap+us,us,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
    }
    /** The gear as big as "M8" fits, centred in the box. */
    private void hudGear(Canvas c,String g,float l,float t,float r,float b,int color){
        float gs=fit("M8",r-l,(b-t)/CAP);bold(c,g,(l+r)/2,(t+b+gs*CAP)/2,gs,color,Paint.Align.CENTER);
    }
    /** Shift lights: segments coloured by where they sit (blue, amber the last 1000 under the shift point, red past it), lit
     *  up to the RPM; at the shift point the whole row flashes. The redline a white tick. */
    private void hudLights(Canvas c,float l,float t,float r,float b){
        float rpm=v(0),max=prof.maxRpm,red=prof.redline,tgt=shiftTarget>0?shiftTarget:red,rg=Float.isNaN(rpm)?rpm:rpmBar;
        boolean over=!Float.isNaN(rpm)&&rpm>=tgt,flash=over&&blink(now,160);
        int n=20;float w=(r-l)/n;
        for(int i=0;i<n;i++){float at=(i+1)*max/n,x=l+i*w;
            boolean on=over?flash:!Float.isNaN(rg)&&rg>=at-max/n*0.5f;
            int col=over?RED:at>=tgt?RED:at>=tgt-1000?AMBER:ACC;
            fill(c,x+2,t,x+w-2,b,on?col:TRACK);}
        {float cf=ColdRpm.at(max);if(!Float.isNaN(cf)){float x=l+(r-l)*cf;ColdRpm.mark(c,x-2,t-G*0.6f,x+2,b+G*0.6f);}}   // 냉간 한계: a line like the redline's (a tint would light the windscreen)
        float rx=l+(r-l)*clamp(red/max,0,1);fill(c,rx-2,t-G*0.6f,rx+2,b+G*0.6f,TEXT);
    }
    /** A turn signal: an arrow in green while the car's lamp is on (blinking as the cluster does), nothing when off. */
    private void hudTurn(Canvas c,float cx,float cy,float size,int dir){
        if(!(v(dir<0?Telemetry.TURN_LEFT:Telemetry.TURN_RIGHT)>0)||!blink(now,800))return;
        float h=size*0.5f,x0=cx-dir*h,x1=cx+dir*h,st=size*0.22f;
        path.reset();path.moveTo(x1,cy);path.lineTo(cx,cy-h);path.lineTo(cx,cy-st);path.lineTo(x0,cy-st);path.lineTo(x0,cy+st);
        path.lineTo(cx,cy+st);path.lineTo(cx,cy+h);path.close();poly(c,OK);
    }
    /** One small value: its name over it (muted, or none), the value bold with its unit, centred in the box. */
    private void hudSmall(Canvas c,String name,String val,String unit,float l,float t,float r,float b,int color){
        float hh=b-t,ns=name==null?0:hh*0.26f,vs=Math.min((hh-ns)*0.86f,fit(name==null?"88:88":"88.8",(r-l)*(name==null?0.8f:0.62f),hh));
        float us=vs*0.42f,uw=unit==null?0:width(unit,us,Typeface.DEFAULT_BOLD)+6,vw=width(val,vs,Typeface.DEFAULT_BOLD),x=(l+r-uw-vw)/2,y=b-hh*0.08f;
        if(name!=null)text(c,t(name),(l+r)/2,t+ns,ns*0.9f,MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
        bold(c,val,x,y,vs,color,Paint.Align.LEFT);
        if(unit!=null)text(c,unit,x+vw+6,y,us,MUTED,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
    }
    /** The worst warning (danger before caution, then this order) in its colour with an outline around; false when none.
     *  Besides the values warn() knows: a door open or the parking brake on while moving (danger), the engine lamp (caution). */
    private boolean hudWarn(Canvas c,float l,float t,float r,float b){
        int at=-1,worst=0;float val=Float.NaN;
        for(int i=0;i<HUD_SIG.length;i++){float x=v(HUD_SIG[i]);int w=warn(HUD_SIG[i],x);if(w>worst){worst=w;at=i;val=x;}}
        int flag=-1;float kmh=v(7);boolean moving=!Float.isNaN(kmh)&&kmh>5;
        if(worst<2&&moving&&(v(Telemetry.DOOR_DRIVER)>0||v(Telemetry.DOOR_PASSENGER)>0)){flag=0;worst=2;}
        else if(worst<2&&moving&&v(Telemetry.PARK_BRAKE)>0){flag=1;worst=2;}
        else if(worst<1&&v(Telemetry.MIL)>0){flag=2;worst=1;}
        if(worst==0)return false;
        int col=warnCol(worst,AMBER);
        outline(c,l,t,r,b,12,4,col);
        float s=Math.min((b-t)*0.55f,fit("주차 브레이크",(r-l)*0.62f,b-t)),y=(t+b)/2+s*0.36f;
        if(flag>=0){bold(c,t(HUD_FLAG[flag]),(l+r)/2,y,s,col,Paint.Align.CENTER);return true;}
        int n=HUD_NAME[at];String u=Telemetry.UNITS[HUD_SIG[at]];
        bold(c,t(HUD_WARN[n]),l+24,y,s,col,Paint.Align.LEFT);
        bold(c,fmt(HUD_FMT[n],val),r-24-width(u,s*0.6f,Typeface.DEFAULT_BOLD)-8,y,s,col,Paint.Align.RIGHT);
        text(c,u,r-24,y,s*0.6f,col,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);
        return true;
    }
    // ---- 텔레메트리 (owner 2026-12-10): what the driver did and how the car answered, made for replaying a drive. Values
    // the car sends only; one it does not send reads "—". Strings come from fmt's memo and constants, nothing joined. ----
    /** Landscape: 조향 · 차 · G · 페달 across the top, the last 10 s under them. Portrait: 조향 | 페달, 차, G, the 10 s. */
    private void telemetry(Canvas c){
        if(land()){float top=G+(H-3*G)*0.6f,u=(W-5*G)/3.6f,x=G;   // column weights 1 · 1.15 · 0.85 · the rest (~0.6)
            wheelPanel(c,x,G,x+u,top);x+=u+G;
            carPanel(c,x,G,x+u*1.15f,top);x+=u*1.15f+G;
            gTrail(c,x,G,x+u*0.85f,top);x+=u*0.85f+G;
            pedalPanel(c,x,G,W-G,top);
            tracePanel(c,G,top+G,W-G,H-G);}
        else if(H<W*1.55f){float a=(H-4*G)*0.35f,y1=G+a,y2=y1+G+a,m=G+(W-3*G)*0.6f;   // a short page (a tablet upright): the car and G share a row
            wheelPanel(c,G,G,m,y1);pedalPanel(c,m+G,G,W-G,y1);
            carPanel(c,G,y1+G,m,y2);gTrail(c,m+G,y1+G,W-G,y2);
            tracePanel(c,G,y2+G,W-G,H-G);}
        else{float a=H-5*G,y1=G+a*0.3f,y2=y1+G+a*0.2f,y3=y2+G+a*0.22f,m=G+(W-3*G)*0.6f;
            wheelPanel(c,G,G,m,y1);pedalPanel(c,m+G,G,W-G,y1);
            carPanel(c,G,y1+G,W-G,y2);
            gTrail(c,G,y2+G,W-G,y3);
            tracePanel(c,G,y3+G,W-G,H-G);}
    }
    /** label left, value and unit right, on baseline y (no value: "—"). */
    private void row(Canvas c,String label,String value,String unit,float l,float r,float y,float size){
        float uw=unit==null?0:width(unit,size*0.75f,Typeface.DEFAULT)+6;
        fitText(c,t(label),l,y,size*0.85f,r-l-uw-8-width("+88.8",size,Typeface.DEFAULT_BOLD),MUTED,Paint.Align.LEFT,Typeface.DEFAULT);
        if(unit!=null)text(c,unit,r,y,size*0.75f,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);
        bold(c,value,r-uw,y,size,TEXT,Paint.Align.RIGHT);
    }
    /** The wheel turned by the angle as shown (right = clockwise, Telemetry.displayValue), the angle, a centre-zero bar to
     *  ±540° (past half a turn the wheel alone cannot say which way), the steering rate and the driver's torque. */
    private void wheelPanel(Canvas c,float l,float t,float r,float b){
        panel(c,l,t,r,b,"조향",0);
        float a=v(Telemetry.STEERING),rs=Math.max(13,Math.min(20,(b-t)*0.075f));
        float as=Math.min(30,Math.min((r-l)*0.45f,r-l-54-width(t("조향"),20,Typeface.DEFAULT))/Math.max(.01f,width("+888",1,Typeface.DEFAULT_BOLD)));
        text(c,"°",r-16,t+34,Math.min(22,as*0.74f),MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);bold(c,fmt("%+.0f",a),r-30,t+34,as,TEXT,Paint.Align.RIGHT);
        float bottom=b-12-2*(rs+8),by=bottom-12,wt=t+44,R=Math.min((r-l)*0.42f,(by-8-wt)/2);
        float cx=(l+r)/2,cy=(wt+by-8)/2;
        if(R>8){c.save();c.translate(cx,cy);c.rotate(Float.isNaN(a)?0:a);int ink=Float.isNaN(a)?TRACK:TEXT;
            ring(c,0,0,R*0.89f,R*0.2f,ink);                                   // rim
            line(c,-R*0.22f,R*0.08f,-R*0.82f,R*0.12f,R*0.17f,ink);line(c,R*0.22f,R*0.08f,R*0.82f,R*0.12f,R*0.17f,ink);   // side spokes, a little low
            line(c,0,R*0.24f,0,R*0.8f,R*0.12f,ink);                           // the bottom spoke
            dot(c,0,0,R*0.27f,ink);dot(c,0,0,R*0.15f,PANEL);
            line(c,0,-R*0.72f,0,-R*1.02f,R*0.2f,Float.isNaN(a)?TRACK:RED);    // the 12 o'clock stripe
            c.restore();}
        float bl=l+16,br=r-16,mid=(bl+br)/2;
        fill(c,bl,by,br,by+6,TRACK);
        if(!Float.isNaN(a)){float x=mid+(br-mid)*clamp(a/540f,-1,1);fill(c,Math.min(mid,x),by,Math.max(mid,x),by+6,ACC);}
        fill(c,mid-1,by-3,mid+1,by+9,TEXT);
        row(c,"조향 속도",fmt("%.0f",v(Telemetry.STEERING_SPEED)),"°/s",bl,br,bottom+rs+8,rs);
        row(c,"조향 토크",fmt("%+.1f",v(Telemetry.STEER_TORQUE)),"Nm",bl,br,b-12,rs);
    }
    /** The car's answer: speed, gear, rpm with its bar (amber then red near the shift point), boost, and the stability
     *  lamps as the car sends them: TCS · ESC switched off (amber), the ABS warning lamp (danger). The car sends no
     *  intervention flag, so none is shown. */
    private void carPanel(Canvas c,float l,float t,float r,float b){
        panel(c,l,t,r,b,"속도",0);
        float h=b-t,lh=clamp(h*0.15f,24,40),bh=clamp(h*0.06f,8,16),yl=b-8-lh,yb=yl-10-bh,rs=Math.max(14,Math.min(22,h*0.08f));
        float bst=v(Telemetry.BOOST);
        text(c,"bar",r-16,t+30,16,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);
        bold(c,fmt("%.2f",bst),r-16-width("bar",16,Typeface.DEFAULT)-6,t+30,20,TEXT,Paint.Align.RIGHT);
        float br=r-22-width("bar",16,Typeface.DEFAULT)-width("-0.00",20,Typeface.DEFAULT_BOLD);float room=br-l-26-width(t("속도"),20,Typeface.DEFAULT);
        if(room>=width(t("부스트"),10,Typeface.DEFAULT))fitText(c,t("부스트"),br,t+30,15,room,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);   // a narrow card: bar says it
        float foot=yb-rs-12,gx=l+(r-l)*0.62f,w=gx-l-24,tw=Math.max(.01f,width("888",1,Typeface.DEFAULT_BOLD)),us=clamp((foot-t)*0.2f,16,26),uw=width("km/h",us,Typeface.DEFAULT)+8;
        float beside=Math.min((foot-t-12)/0.74f,(w-uw-width(t("속도"),20,Typeface.DEFAULT)-12)/tw),under=Math.min((foot-t-46-us)/0.74f,w/tw);   // a low card: the number beside its name, a tall one: under it, over its unit (0.74: a digit's height)
        boolean low=beside>=under;float y=low?foot:foot-us-6;
        bold(c,fmt("%.0f",v(7)),low?gx-8-uw:gx-8,y,Math.max(8,low?beside:under),TEXT,Paint.Align.RIGHT);text(c,"km/h",gx-8,foot,us,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);
        String g=gear();boolean dig=manualGate(g)||g.length()==1&&Character.isDigit(g.charAt(0));
        bold(c,g,(gx+r-16)/2,y,fit("M8",r-16-gx,(y-t-40)/0.74f),dig?ACC:TEXT,Paint.Align.CENTER);
        float rpm=v(0),max=prof.maxRpm,red=prof.redline,tgt=shiftTarget>0?shiftTarget:red;
        text(c,"rpm",l+16,yb-8,rs*0.8f,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);
        bold(c,fmt("%.0f",rpm),l+20+width("rpm",rs*0.8f,Typeface.DEFAULT)+width("8888",rs,Typeface.DEFAULT_BOLD),yb-8,rs,TEXT,Paint.Align.RIGHT);
        float rg=Float.isNaN(rpm)?rpm:rpmBar;
        segbar(c,l+16,yb,r-16,yb+bh,Float.isNaN(rg)?0:rg/max,40,Float.isNaN(rg)?TRACK:rg>=tgt?RED:rg>=tgt-1000?AMBER:ACC);
        ColdRpm.hbar(c,l+16,yb,r-16,yb+bh,max,4);   // 냉간 한계
        float rx=l+16+(r-32-l)*clamp(red/max,0,1);fill(c,rx-1,yb-4,rx+1,yb+bh+2,RED);   // the redline
        float lw=(r-l-32-2*G)/3;
        lamp(c,l+16,yl,l+16+lw,b-8,v(Telemetry.TCS),"TCS","TCS OFF",AMBER);
        lamp(c,l+16+lw+G,yl,l+16+2*lw+G,b-8,v(Telemetry.ESC),"ESC","ESC OFF",AMBER);
        lamp(c,l+16+2*lw+2*G,yl,r-16,b-8,v(Telemetry.ABS),"ABS","ABS",danger());
    }
    /** A lamp: lit (on) when the value is over 0, dark when 0, ghosted when the car sends none. */
    private void lamp(Canvas c,float l,float t,float r,float b,float v,String off,String on,int hot){
        boolean lit=!Float.isNaN(v)&&v>0;
        round(c,l,t,r,b,6,lit?hot:PANEL2);outline(c,l,t,r,b,6,1,LINE);
        String s=lit?on:off;float size=Math.min(Math.max(13,(b-t)*0.5f),(r-l-10)/Math.max(.01f,width(s,1,Typeface.DEFAULT_BOLD)));
        bold(c,s,(l+r)/2,(t+b)/2+size*0.36f,size,lit?BG:Float.isNaN(v)?TRACK:MUTED,Paint.Align.CENTER);
    }
    /** The G circle with the last 1.5 s as a fading trail, the total, 횡 · 종 and the yaw rate. Wide: the numbers beside
     *  the circle; tall: under it. */
    private void gTrail(Canvas c,float l,float t,float r,float b){
        panel(c,l,t,r,b,"G",0);
        float lat=v(11),lon=v(12),g=Float.isNaN(lat)||Float.isNaN(lon)?Float.NaN:(float)Math.hypot(lat,lon);
        bold(c,fmt("%.2f",g),r-16,t+34,26,TEXT,Paint.Align.RIGHT);
        boolean wide=r-l>(b-t)*1.3f;float rs=Math.max(15.5f,Math.min(20,(wide?b-t:r-l)*0.075f)),cx,cy,R,nl,nr,ny;
        if(wide){R=Math.max(8,Math.min((b-t-52)/2,(r-l)*0.22f));cx=l+16+R+8;cy=(t+40+b-8)/2;rs=Math.max(15.5f,Math.min(26,(b-t)*0.11f));
            float room=r-16-(cx+R+24),bw=Math.min(room,rs*11);nl=cx+R+24+(room-bw)/2;nr=nl+bw;ny=cy-(rs+10)+rs*0.35f;}   // the numbers as one block in the middle of the room beside the circle
        else{float area=b-t-48-3*(rs+8);R=Math.max(8,Math.min((r-l-32)/2,area/2));cx=(l+r)/2;cy=t+44+R;nl=l+16;nr=r-16;ny=b-12-2*(rs+10);}
        ring(c,cx,cy,R,2,LINE);ring(c,cx,cy,R*0.5f,1.5f,LINE);line(c,cx-R,cy,cx+R,cy,1,LINE);line(c,cx,cy-R,cx,cy+R,1,LINE);
        Trail.Copy tr=trail;
        if(tr!=null&&tr.n>0){long end=tr.end(now);   // older first, fainter and smaller
            for(int i=0;i<tr.n;i++){long age=end-tr.t[i];if(age>1500||age<0||Float.isNaN(tr.lat[i])||Float.isNaN(tr.lon[i]))continue;
                float f=1-age/1500f;dot(c,cx+R*clamp(tr.lat[i],-1.2f,1.2f)/1.2f,cy-R*clamp(tr.lon[i],-1.2f,1.2f)/1.2f,R*0.03f+R*0.04f*f,f>0.5f?AMBER:MUTED);}}
        if(!Float.isNaN(g))dot(c,cx+R*clamp(lat,-1.2f,1.2f)/1.2f,cy-R*clamp(lon,-1.2f,1.2f)/1.2f,R*0.09f,RED);
        row(c,"횡",fmt("%+.2f",lat),"G",nl,nr,ny,rs);
        row(c,"종",fmt("%+.2f",lon),"G",nl,nr,ny+rs+10,rs);
        row(c,"요레이트",fmt("%+.1f",v(Telemetry.YAW)),"°/s",nl,nr,ny+2*(rs+10),rs);
    }
    /** The pedals as they sit in the car: the brake on the left, the accelerator on the right. The brake is its pressure
     *  (0 .. Trail.BRAKE_FULL bar), or where the car sends no pressure its switch (Telemetry.braking: 켬 fills it); the
     *  accelerator is the pedal, not the throttle. */
    private void pedalPanel(Canvas c,float l,float t,float r,float b){
        panel(c,l,t,r,b,"페달",0);
        float cw=(r-l-32-G)/2,vs=Math.min(28,cw/(width("888",1,Typeface.DEFAULT_BOLD)+width("bar",0.55f,Typeface.DEFAULT)+0.1f));   // both columns in one size: their bars side by side
        float ns=Math.min(17,cw/Math.max(.01f,Math.max(width(t("브레이크"),1,Typeface.DEFAULT_BOLD),width(t("가속"),1,Typeface.DEFAULT_BOLD)))),bar=v(10),sw=v(Telemetry.BRAKE_SWITCH),acc=v(9);
        boolean press=!Float.isNaN(bar);boolean on=Telemetry.braking(sw,bar);
        float bf=press?bar/Trail.BRAKE_FULL:Float.isNaN(sw)?0:on?1:0;
        pedal(c,l+16,t,l+16+cw,b,t("브레이크"),press?fmt("%.0f",bar):Float.isNaN(sw)?"—":t(on?"켬":"끔"),press?"bar":null,bf,RED,on,vs,ns);
        pedal(c,r-16-cw,t,r-16,b,t("가속"),fmt("%.0f",acc),"%",Float.isNaN(acc)?0:Glide.bar(9,acc)/100,OK,false,vs,ns);
    }
    /** One pedal column: the value on top, a segmented bar filling from the bottom, the name under it. */
    private void pedal(Canvas c,float l,float t,float r,float b,String name,String value,String unit,float f,int color,boolean lit,float vs,float ns){
        float w=r-l,vy=t+40+vs,ny=b-12;
        float us=Math.max(Math.min(10.4f,vs*.8f),vs*0.55f),uw=unit==null?0:width(unit,us,Typeface.DEFAULT)+4,tw=width(value,vs,Typeface.DEFAULT_BOLD)+uw;
        bold(c,value,(l+r)/2-tw/2,vy,vs,TEXT,Paint.Align.LEFT);
        if(unit!=null)text(c,unit,(l+r)/2+tw/2,vy,us,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);
        text(c,name,(l+r)/2,ny,ns,lit?color:MUTED,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
        float bt=vy+10,bb=ny-ns-8,bw=Math.min(w,Math.max(24,w*0.7f)),bl=(l+r)/2-bw/2;
        int n=Math.max(6,Math.min(24,(int)((bb-bt)/10)));float sh=(bb-bt)/n;f=clamp(f,0,1);
        for(int i=0;i<n;i++){float y=bb-(i+1)*sh;fill(c,bl,y+1,bl+bw,y+sh-1,i<f*n-.001f?color:TRACK);}
    }
    private static final String[] KEY={"조향","브레이크","가속"};private static final int[] KEY_COL={ACC,RED,OK};
    private static final String[] STEER_SCALE={"±90°","±180°","±360°","±540°","±720°"};
    private static final float[] STEER_MAX={90,180,360,540,720};
    /** Scratch for drawLines (4 floats a segment): sized once. */
    private final float[] seg=new float[4*Trail.N];
    /** The last 10 s on one time axis: the accelerator (green) and the brake (red) 0-100 % above, the steering (blue,
     *  right up) below on a ±scale that fits the window. A second's tick lines scroll with the car's time. */
    private void tracePanel(Canvas c,float l,float t,float r,float b){
        panel(c,l,t,r,b,"최근 10초",0);
        if(!land()){traceStack(c,l,t,r,b);return;}
        float x=r-16;
        for(int i=0;i<3;i++){String k=t(KEY[i]);text(c,k,x,t+30,16,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);x-=width(k,16,Typeface.DEFAULT_BOLD)+8;fill(c,x-14,t+19,x,t+27,KEY_COL[i]);x-=26;}
        float x0=l+16,x1=r-16,y0=t+44,y1=b-12,ym=y0+(y1-y0)*0.5f,s0=ym+10;
        Trail.Copy tr=trail;int n=tr==null?0:tr.n;long end=n>0?tr.end(now):0;
        for(int k=0;k<=2;k++)line(c,x0,ym-(ym-y0)*k/2f,x1,ym-(ym-y0)*k/2f,1,k==0?LINE:TRACK);   // 0 · 50 · 100 %
        line(c,x0,(s0+y1)/2,x1,(s0+y1)/2,1,LINE);
        if(n==0){bold(c,"—",(x0+x1)/2,(y0+y1)/2+10,28,MUTED,Paint.Align.CENTER);return;}
        float span=x1-x0;
        for(long s=end/1000*1000;s>end-Trail.WINDOW_MS;s-=1000){float sx=x1-(end-s)*span/Trail.WINDOW_MS;line(c,sx,y0,sx,y1,1,TRACK);}
        float big=0;for(int i=0;i<n;i++)if(end-tr.t[i]<=Trail.WINDOW_MS&&!Float.isNaN(tr.steer[i]))big=Math.max(big,Math.abs(tr.steer[i]));
        int sc=0;while(sc<STEER_MAX.length-1&&big>STEER_MAX[sc])sc++;
        text(c,STEER_SCALE[sc],x0+4,s0+16,14,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);
        c.save();c.clipRect(x0,y0-2,x1,y1+2);
        series(c,tr,tr.steer,end,x0,x1,(s0+y1)/2,-(y1-s0)/2/STEER_MAX[sc],ACC);
        series(c,tr,tr.acc,end,x0,x1,ym,-(ym-y0)/100,OK);
        series(c,tr,tr.brk,end,x0,x1,ym,-(ym-y0)/100,RED);
        c.restore();
    }
    /** 세로 (owner 12-15 시안 P3): 가속 · 브레이크 · 조향 one strip each on one time axis, the seconds in line, the ticks once at the bottom. */
    private void traceStack(Canvas c,float l,float t,float r,float b){
        float x0=l+16,x1=r-16,y0=t+40,y1=b-30,gap=8,hh=(y1-y0-2*gap)/3,span=x1-x0;
        Trail.Copy tr=trail;int n=tr==null?0:tr.n;long end=n>0?tr.end(now):0;
        float big=0;for(int i=0;i<n;i++)if(end-tr.t[i]<=Trail.WINDOW_MS&&!Float.isNaN(tr.steer[i]))big=Math.max(big,Math.abs(tr.steer[i]));
        int sc=0;while(sc<STEER_MAX.length-1&&big>STEER_MAX[sc])sc++;
        for(int k=0;k<3;k++){int i=2-k;float top=y0+k*(hh+gap),pt=top+22,bot=top+hh;   // 가속, 브레이크, 조향
            fill(c,x0,top+7,x0+14,top+15,KEY_COL[i]);text(c,t(KEY[i]),x0+20,top+17,15,MUTED,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
            if(i==0)text(c,STEER_SCALE[sc],x1,top+17,13,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);else text(c,"%",x1,top+17,13,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);
            if(n>0)for(long s=end/1000*1000;s>end-Trail.WINDOW_MS;s-=1000){float sx=x1-(end-s)*span/Trail.WINDOW_MS;line(c,sx,pt,sx,bot,1,TRACK);}
            float mid=(pt+bot)/2;line(c,x0,i==0?mid:bot,x1,i==0?mid:bot,1,LINE);if(i!=0)line(c,x0,pt,x1,pt,1,TRACK);
            if(n==0)continue;
            c.save();c.clipRect(x0,pt-2,x1,bot+2);
            if(i==0)series(c,tr,tr.steer,end,x0,x1,mid,-(bot-pt)/2/STEER_MAX[sc],ACC);else series(c,tr,i==1?tr.brk:tr.acc,end,x0,x1,bot,-(bot-pt)/100,i==1?RED:OK);
            c.restore();}
        if(n==0)bold(c,"—",(x0+x1)/2,(y0+y1)/2+10,28,MUTED,Paint.Align.CENTER);
        text(c,t("−10초"),x0,b-10,13,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);text(c,t("−5초"),(x0+x1)/2,b-10,13,MUTED,Paint.Align.CENTER,Typeface.DEFAULT);text(c,t("지금"),x1,b-10,13,MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);
    }
    /** One value's line: y = zero + value * perUnit, a gap where it is missing or the points are over GAP_MS apart. */
    private void series(Canvas c,Trail.Copy tr,float[] v,long end,float x0,float x1,float zero,float perUnit,int color){
        int k=0;float span=x1-x0,px=0,py=0;long pt=Long.MIN_VALUE;
        for(int i=0;i<tr.n;i++){long tt=tr.t[i];if(end-tt>Trail.WINDOW_MS+Trail.GAP_MS||tt>end){pt=Long.MIN_VALUE;continue;}
            if(Float.isNaN(v[i])){pt=Long.MIN_VALUE;continue;}
            float sx=x1-(end-tt)*span/Trail.WINDOW_MS,sy=zero+v[i]*perUnit;
            if(pt!=Long.MIN_VALUE&&tt-pt<=Trail.GAP_MS){seg[k++]=px;seg[k++]=py;seg[k++]=sx;seg[k++]=sy;}
            px=sx;py=sy;pt=tt;}
        if(k==0)return;
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);p.setColor(col(color));c.drawLines(seg,0,k,p);p.setStyle(Paint.Style.FILL);
    }
}
