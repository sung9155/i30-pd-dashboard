package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

/**
 * 파워트레인 screen (ClusterPicker.TRAIN, owner 2026-12-11, from an N car's mini-cluster photos: the information, not the look).
 * Three panels side by side, each one piece for the phone (Pages.portRows):
 *   부스트     a ring 0..DriveStats.boostTop (the last 15 % red), this drive's best, spark / intake / load / throttle.
 *   DCT       the gear, the gear waiting on the other shaft (GearRpm.ready) and its rpm, the ratio and the shift point; per
 *             clutch (1 odd, 2 even) its gears, slip, temperature and shaft rpm (TCU 22 01A4, every second).
 *   수동       (a 6MT, owner 12-11) the gear from rpm / speed, the shift hint (the ECU's, else the 변속 알림 target), the rpm one
 *             gear up and the rev-match target one gear down with their gap to now, and the clutch pedal when the car sends it
 *             (no row, not an empty one, when it does not; no neutral switch either: N is the estimate's).
 *   단별 RPM   each gear's bar along the speed (0..240 km/h): too low / fine / power band / past the cold limit / redline, the
 *             speed now as a line and a mark on every bar, the rpm each gear would turn now.
 * No knock retard (22 E00A has candidate bytes, scale not known), no clutch or line pressure, oil temperature or pump
 * (the 7DCT is dry, electric actuators): their cells are left out, not shown empty.
 * The panels, labels, scales and the bars' bands are one cached bitmap (key: theme, accent, language, profile, redline,
 * shift target, cold limit, boost scale, the power band; the ratios once they move past STILL_DRIFT); a frame adds the values and marks.
 */
final class TrainCluster extends ClusterKit {
    private static final float W=800,H=428;
    private static final int BG=0xff06080a,CELL=0xff0c1216,EDGE=0xff1f2a31,TRACK=0xff17212a,FG=0xffe9eef1,MUT=0xff8b979d,
        RED=0xffff3b30,GRN=0xff3ddc84,YEL=0xffffd23f,AMB=0xffffa83a,CYAN=0xff5fe3e0;
    { tintKey=CYAN;keep=new int[]{RED,GRN,YEL,AMB}; b=info=true; }   // B (Look, owner 12-19)
    /** Panels: boost, DCT, the gear table (x from, x to); top and bottom shared. */
    static final float AX0=8,AX1=250,BX0=258,BX1=538,CX0=546,CX1=792,PT=8,PB=420;
    /** The gear table's speed scale and bar span. */
    static final float KMAX=240,TX0=582,TX1=706,ROW_T=78,ROW_B=392;
    /** The boost ring. */
    private static final float GX=129,GY=150,GR=88,A0=135,SWEEP=270;
    /** Slip shown as a warning chip from this much on the clutch that drives. */
    static final float SLIP_WARN=100;
    /** The clutch boxes: odd, even (top y), each BOX tall. */
    static final float OY=142,EY=280,BOX=132;
    int shiftTarget;
    /** 6MT boxes: with the clutch pedal row, without. */
    static final float MY1=142,MY2=258,MBOX=108,PEDAL_Y=374,PEDAL_B=412;

    private final float[] pk=new float[9];
    /** The ratios the still's bands were drawn with. Learning moves pk a little every sample while a gear holds (GearRatios,
     *  0.05 a sample): in the still's key it rebaked the whole picture nearly every frame (speed audit 12-20: 63 % of the
     *  draw). Now only a move past STILL_DRIFT does: 0.3 % of a band edge's distance from 0 km/h, under half a pixel. */
    private final float[] pkStill=new float[9];
    static final float STILL_DRIFT=0.003f;
    private boolean drifted(){
        for(int g=0;g<pk.length;g++){float a=pk[g],b=pkStill[g];
            if(Float.isNaN(a)!=Float.isNaN(b)||!Float.isNaN(a)&&Math.abs(a-b)>b*STILL_DRIFT)return true;}
        return false;
    }
    private Bitmap still;private long stillKey;
    private int pcVersion=-1;private float pcLo=Float.NaN;
    private static final String[] UP={"","▲ 1","▲ 2","▲ 3","▲ 4","▲ 5","▲ 6","▲ 7","▲ 8"},DOWN={"","▼ 1","▼ 2","▼ 3","▼ 4","▼ 5","▼ 6","▼ 7","▼ 8"};
    private static final String[] ODD={"1","3","5","7"},EVEN={"2","4","6","R"};

    private int accent(){int m=Theme.modeAccent();return m!=0?0xff000000|m:Theme.current().accent;}
    private static Typeface num(){Typeface f=LambdaCluster.FACE_BOLD;return f!=null?f:Typeface.DEFAULT_BOLD;}
    private float raw(int i){return i<s.length&&s[i].valid&&!Float.isNaN(s[i].value)?s[i].value:Float.NaN;}
    private boolean gearsFresh(){int i=Telemetry.DCT_GEAR_ODD;return i<s.length&&s[i].valid&&s[i].ageMs<=GearRpm.GEARS_FRESH_MS;}
    private boolean dct(){return prof.trans==VehicleProfile.Trans.DCT;}
    private float bandLo(){
        PowerCurve c=PowerCurve.shared();
        if(c.version!=pcVersion){pcVersion=c.version;pcLo=PowerCurve.band(c.ps,.95f)[0];}   // once per curve change, not per frame
        return Float.isNaN(pcLo)&&prof.unknown(prof.redline)?prof.redline:GearRpm.bandFrom(pcLo,prof.redline);   // redline not known: no band until learned
    }
    private float top(){return boostTop();}
    private float ang(float bar){return A0+SWEEP*clamp((bar-BoostCluster.LO)/(top()-BoostCluster.LO),0,1);}   // -0.2 to the top like 부스트 (owner): the PD's idle about -0.02 sits just right of the start
    private float kx(float kmh){return TX0+(TX1-TX0)*clamp(kmh/KMAX,0,1);}
    private float rowH(){return (ROW_B-ROW_T)/prof.topGear;}
    private float rowY(int g){return ROW_T+(prof.topGear-g)*rowH();}   // the top gear first

    @Override void trim(){super.trim();still=recycle(still);stillKey=0;}

    @Override protected void draw(Canvas c){
        c.save();c.translate(0,52);
        int acc=accent();GearRpm.fill(prof,st==null?null:st.ratios,pk);float lo=bandLo();int cold=ColdRpm.shown;
        long k=Theme.current().hashCode();k=key(k,acc);k=key(k,com.veloster.i18n.UiText.language().hashCode());k=key(k,prof.hashCode());
        k=key(k,prof.redline);k=key(k,shiftTarget);k=key(k,cold);k=key(k,top());k=key(k,lo);k=key(k,(hasPedal()?1:0)+(hintOn()?2:0));
        if(still==null||still.isRecycled()||k!=stillKey||drifted()){if(still==null||still.isRecycled())still=opaqueBitmap((int)W,(int)H);
            System.arraycopy(pk,0,pkStill,0,pk.length);buildStill(new Canvas(still),acc,lo,cold);stillKey=k;bakes++;}
        c.drawBitmap(still,0,0,null);
        boost(c,acc);
        if(dct())dctLive(c,acc);else mtLive(c,acc);
        table(c,acc,lo,cold);
        c.restore();
    }

    // ---- the still picture ----
    private void buildStill(Canvas c,int acc,float lo,int cold){
        fill(c,0,0,W,H,BG);
        panel(c,AX0,AX1);panel(c,BX0,BX1);panel(c,CX0,CX1);
        // 부스트
        label(c,t("부스트"),AX0+14,PT+24,acc);text(c,"bar",AX1-14,PT+24,13,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(12);p.setColor(col(TRACK));r.set(GX-GR,GY-GR,GX+GR,GY+GR);c.drawArc(r,A0,SWEEP,false,p);
        float red=top()*0.85f;p.setColor(col(mix(danger(),BG,.45f)));c.drawArc(r,ang(red),A0+SWEEP-ang(red),false,p);p.setStyle(Paint.Style.FILL);
        for(int i=Math.round(BoostCluster.LO*10);i<=Math.round(top()*10);i++){float b=i/10f,a=ang(b)+90;boolean maj=i%5==0;
            line(c,px(GX,GR+9,a),py(GY,GR+9,a),px(GX,GR+(maj?19:14),a),py(GY,GR+(maj?19:14),a),maj?2:1,b>=red?danger():maj?FG:MUT);
            if(maj)text(c,Telemetry.format("%.1f",b),px(GX,GR-22,a),py(GY,GR-22,a)+5,13,b>=red?danger():MUT,Paint.Align.CENTER,Typeface.DEFAULT);}
        text(c,t("최고 / Peak"),GX,GY+GR-6,12,MUT,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);
        line(c,AX0+12,268,AX1-12,268,1,EDGE);
        String[] cl={prof.hasSpark?t("점화"):t("유온"),t("흡기"),t("부하"),t("스로틀")};
        for(int i=0;i<4;i++){float x=AX0+14+(i%2)*118,y=290+(i/2)*68;label(c,cl[i],x,y,acc);}
        // DCT
        label(c,t("단수"),BX0+14,PT+24,acc);
        if(dct()){text(c,t("대기 / Ready gear"),BX1-12,PT+24,13,acc,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);
            clutchBox(c,OY,t("클러치 1 · 홀수"),ODD,acc);clutchBox(c,EY,t("클러치 2 · 짝수"),EVEN,acc);}
        else if(prof.topGear==0)text(c,t("무단"),BX1-12,PT+24,13,MUT,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);   // an IVT: the lever only, no gear to go to
        else{text(c,t("추정"),BX0+20+width(t("단수"),13,Typeface.DEFAULT_BOLD),PT+24,12,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
            if(hintOn())text(c,t("변속 권장"),BX1-12,PT+24,13,acc,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);
            boolean pd=hasPedal();float h=pd?MBOX:BOX;
            shiftBox(c,pd?MY1:OY,h,t("한 단 올림"));shiftBox(c,pd?MY2:EY,h,t("한 단 내림 · 레브 매칭"));
            if(pd){round(c,BX0+8,PEDAL_Y,BX1-8,PEDAL_B,8,BG);outline(c,BX0+8,PEDAL_Y,BX1-8,PEDAL_B,8,1,EDGE);
                bold(c,t("클러치 페달"),BX0+20,PEDAL_Y+25,13,FG,Paint.Align.LEFT);}}
        // 단별 RPM
        label(c,t("단별 RPM"),CX0+12,PT+24,acc);
        if(prof.topGear==0)text(c,t("단 없음"),(TX0+TX1)/2,(ROW_T+ROW_B)/2,18,MUT,Paint.Align.CENTER,Typeface.DEFAULT);
        for(int g=1;g<=prof.topGear;g++)gearRow(c,g,acc,lo,cold);
        for(int v=0;v<=KMAX;v+=120)text(c,String.valueOf(v),kx(v),ROW_B+20,11,MUT,v==0?Paint.Align.LEFT:v==KMAX?Paint.Align.RIGHT:Paint.Align.CENTER,Typeface.DEFAULT);
        text(c,"km/h",CX1-12,ROW_B+20,11,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);
    }
    private void panel(Canvas c,float l,float rr){round(c,l,PT,rr,PB,10,CELL);outline(c,l,PT,rr,PB,10,1,EDGE);}
    private void label(Canvas c,String str,float x,float y,int acc){bold(c,str,x,y,13,acc,Paint.Align.LEFT);}
    private void clutchBox(Canvas c,float y,String name,String[] gears,int acc){
        round(c,BX0+8,y,BX1-8,y+BOX,8,BG);outline(c,BX0+8,y,BX1-8,y+BOX,8,1,EDGE);
        bold(c,name,BX0+20,y+22,13,FG,Paint.Align.LEFT);
        for(int i=0;i<4;i++){float x=gx(i);outline(c,x,y+32,x+54,y+70,6,1.5f,EDGE);}
        String[] lab={t("슬립"),t("클러치 온도"),t("축 회전수")};for(int i=0;i<3;i++)text(c,lab[i],col3(i),y+92,12,MUT,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
    }
    private void shiftBox(Canvas c,float y,float h,String name){
        round(c,BX0+8,y,BX1-8,y+h,8,BG);outline(c,BX0+8,y,BX1-8,y+h,8,1,EDGE);bold(c,name,BX0+20,y+22,13,FG,Paint.Align.LEFT);
    }
    private static float gx(int i){return BX0+20+i*62;}
    private static float col3(int i){return BX0+20+i*84;}
    private void gearRow(Canvas c,int g,int acc,float lo,int cold){
        float y=rowY(g),h=rowH(),yc=y+h*0.5f;
        bold(c,String.valueOf(g),CX0+14,y+h*0.5f+8,22,MUT,Paint.Align.LEFT);
        fill(c,TX0,yc-6,TX1,yc+6,TRACK);
        float k=pkStill[g];if(Float.isNaN(k))return;
        float red=prof.redline;
        band(c,800/k,RevMatch.LOW_RPM/k,yc,mix(acc,CELL,.25f));
        band(c,RevMatch.LOW_RPM/k,Math.min(lo,red)/k,yc,mix(acc,CELL,.55f));
        band(c,lo/k,red/k,yc,mix(acc,FG,.7f));
        if(cold>0&&cold<red)line(c,kx(cold/k),yc-9,kx(cold/k),yc+9,2,AMB);
        if(shiftTarget>0&&shiftTarget<red)line(c,kx(shiftTarget/k),yc-9,kx(shiftTarget/k),yc+9,2,YEL);
    }
    private void band(Canvas c,float k0,float k1,float yc,int color){if(k1>k0&&k0<KMAX)fill(c,kx(k0),yc-6,kx(k1),yc+6,color);}

    // ---- per frame ----
    private void boost(Canvas c,int acc){
        float b=v(Telemetry.BOOST),pk0=st==null?Float.NaN:st.maxBoost;
        if(!Float.isNaN(b)){float a=ang(b),z=ang(0);boolean hot=b>=top()*0.85f;   // from 0 (a vacuum the other way, dimmer), as 부스트's dial
            DialArt.sweep(c,GX,GY,GR,Math.min(z,a),Math.abs(a-z),12,col(hot?danger():b>=0?acc:mix(acc,BG,.45f)));}   // lines (from upstream 760eed8f)
        if(!Float.isNaN(pk0)&&pk0>0){float a=ang(pk0)+90;line(c,px(GX,GR-8,a),py(GY,GR-8,a),px(GX,GR+8,a),py(GY,GR+8,a),3,YEL);}
        text(c,fmt("%.2f",b),GX,GY+16,44,FG,Paint.Align.CENTER,num());
        text(c,fmt("%.2f",pk0),GX,GY+GR+18,20,YEL,Paint.Align.CENTER,num());
        float[] vv={prof.hasSpark?v(Telemetry.SPARK):oil(),v(Telemetry.INTAKE),v(Telemetry.ENGINE_LOAD),v(Telemetry.THROTTLE_POS)};
        String[] f={prof.hasSpark?"%.1f":"%.0f","%.0f","%.0f","%.0f"},u={prof.hasSpark?"°":"°C","°C","%","%"};
        for(int i=0;i<4;i++){float x=AX0+14+(i%2)*118,y=326+(i/2)*68;
            text(c,fmt(f[i],vv[i]),x,y,26,FG,Paint.Align.LEFT,num());
            text(c,u[i],x+width(fmt(f[i],vv[i]),26,num())+4,y,13,MUT,Paint.Align.LEFT,Typeface.DEFAULT);}
    }
    private float oil(){float o=v(Telemetry.OIL_ECU);return Float.isNaN(o)?v(1):o;}
    private int curGear(){float g=raw(8);return Float.isNaN(g)?0:(int)g;}
    private void bigGear(Canvas c){
        String g=gear();boolean m=manualGate(g);if(m)g=g.substring(1);
        text(c,g,BX0+12,PT+104,84,FG,Paint.Align.LEFT,num());
        if(m)bold(c,"M",BX0+14+width(g,84,num()),PT+104,20,MUT,Paint.Align.LEFT);
    }
    private void dctLive(Canvas c,int acc){
        bigGear(c);
        int cur=curGear();float kmh=raw(7),odd=raw(Telemetry.DCT_SHAFT_ODD),even=raw(Telemetry.DCT_SHAFT_EVEN);
        ObdSchedule.wantGears();   // 22 01A5 every second while this shows
        int ready=cur>=1&&cur<=prof.topGear?GearRpm.waiting(cur,raw(Telemetry.DCT_GEAR_ODD),raw(Telemetry.DCT_GEAR_EVEN),gearsFresh(),odd,even,pk):0;
        float rr=ready>0&&kmh>=3?Math.round(kmh*pk[ready]/50f)*50f:Float.NaN;
        text(c,ready>0?(ready>cur?UP[ready]:DOWN[ready]):"—",BX1-12,PT+72,40,ready>0?acc:MUT,Paint.Align.RIGHT,num());
        if(!Float.isNaN(rr)){text(c,"rpm",BX1-12,PT+96,12,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);
            text(c,fmt("%.0f",rr),BX1-12-width("rpm",12,Typeface.DEFAULT)-4,PT+96,16,FG,Paint.Align.RIGHT,num());}
        float so=raw(Telemetry.DCT_SLIP_ODD),se=raw(Telemetry.DCT_SLIP_EVEN);
        int locked=Math.abs(so)<50?1:Math.abs(se)<50?2:0;   // the clutch that drives: no slip
        float worst=Math.min(Math.abs(so),Math.abs(se));   // NaN-safe below
        if(!Float.isNaN(worst)&&worst>=SLIP_WARN&&kmh>=3&&v(9)>=10){   // neither clutch closed, moving under power: a launch, a shift, or slip (coasting open is not)
            float x=BX0+14,y=PT+110;String sl=t("슬립"),n=fmt("%.0f",worst);
            float w=width(sl,13,Typeface.DEFAULT_BOLD)+width(n,15,num())+width("rpm",11,Typeface.DEFAULT)+28;
            round(c,x,y,x+w,y+20,5,danger());bold(c,sl,x+8,y+15,13,0xffffffff,Paint.Align.LEFT);
            float nx=x+12+width(sl,13,Typeface.DEFAULT_BOLD);text(c,n,nx,y+16,15,0xffffffff,Paint.Align.LEFT,num());
            text(c,"rpm",nx+width(n,15,num())+3,y+15,11,0xffffffff,Paint.Align.LEFT,Typeface.DEFAULT);}
        else ratioLine(c,cur);
        boolean fr=gearsFresh();pick.step(GearRpm.drives(raw(Telemetry.GEAR_SELECTOR),cur,so,se,fr?raw(Telemetry.DCT_GEAR_ODD):Float.NaN,fr?raw(Telemetry.DCT_GEAR_EVEN):Float.NaN),now);
        clutch(c,OY,acc,true,cur,ready,locked==1,so,raw(Telemetry.CLUTCH_ODD),odd,pick.odd,pick.even);
        clutch(c,EY,acc,false,cur,ready,locked==2,se,raw(Telemetry.CLUTCH_EVEN),even,pick.even,pick.odd);
    }
    /** The driving clutch's box looks selected, the other one dimmed (owner 12-11), eased (GearRpm.Pick). */
    private final GearRpm.Pick pick=new GearRpm.Pick();
    /** Paint colour c at alpha a (0..1) of the theme's colour. */
    private void tint(int c,float a){p.setStyle(Paint.Style.FILL);p.setColor(col(c)&0xffffff|Math.round(255*a)<<24);}
    /** The gear's overall ratio and, with a 변속 알림 target, the speed it shifts at. */
    private void ratioLine(Canvas c,int cur){
        float k=cur>=1&&cur<=prof.topGear?pk[cur]:Float.NaN,o=GearRpm.overall(prof,st==null?null:st.ratios,cur,k);
        text(c,t("기어비"),BX0+14,PT+124,12,MUT,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
        text(c,Float.isNaN(o)?"—":fmt("%.2f",o),BX0+14+width(t("기어비"),12,Typeface.DEFAULT_BOLD)+6,PT+124,15,FG,Paint.Align.LEFT,num());
        if(shiftTarget>0&&!prof.unknown(shiftTarget)&&!Float.isNaN(k)&&cur<prof.topGear){String sp=fmt("%.0f",shiftTarget/k);
            text(c,"km/h",BX1-12,PT+124,11,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);
            float x=BX1-12-width("km/h",11,Typeface.DEFAULT)-3;text(c,sp,x,PT+124,15,FG,Paint.Align.RIGHT,num());
            text(c,t("변속점"),x-width(sp,15,num())-6,PT+124,12,MUT,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);}
    }
    /** sel: how selected this box looks (0..1), dim: how selected the other one does (this one dims as much). */
    private void clutch(Canvas c,float y,int acc,boolean odd,int cur,int ready,boolean drives,float slip,float temp,float shaft,float sel,float dim){
        float l=BX0+8,rr=BX1-8,b=y+BOX;
        if(sel>0){tint(acc,.16f*sel);r.set(l,y,rr,b);c.drawRoundRect(r,8,8,p);   // a light accent fill, the accent edge, the name in the accent
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(col(acc)&0xffffff|Math.round(255*sel)<<24);r.set(l+1,y+1,rr-1,b-1);c.drawRoundRect(r,8,8,p);
            tint(acc,sel);p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(13);p.setTextAlign(Paint.Align.LEFT);c.drawText(t(odd?"클러치 1 · 홀수":"클러치 2 · 짝수"),BX0+20,y+22,p);}
        if(drives)bold(c,t("주행"),BX1-20,y+22,13,GRN,Paint.Align.RIGHT);
        else if(ready>0&&(ready%2==1)==odd)bold(c,t("대기 / Ready gear"),BX1-20,y+22,13,acc,Paint.Align.RIGHT);
        for(int i=0;i<4;i++){int g=odd?2*i+1:2*i+2;float x=gx(i);String lab=odd?ODD[i]:EVEN[i];boolean isR=!odd&&i==3;
            boolean now=isR?v(Telemetry.GEAR_SELECTOR)==1:g==cur,wait=!isR&&g==ready;   // R: the lever (even shaft)
            if(now){round(c,x,y+32,x+54,y+70,6,FG);bold(c,lab,x+27,y+60,24,BG,Paint.Align.CENTER);}
            else if(wait){outline(c,x,y+32,x+54,y+70,6,2.5f,acc);bold(c,lab,x+27,y+60,24,acc,Paint.Align.CENTER);}
            else bold(c,lab,x+27,y+60,24,!isR&&g>prof.topGear?EDGE:MUT,Paint.Align.CENTER);}
        int lv=Telemetry.clutchLevel(temp);
        value(c,col3(0),y+120,fmt("%.0f",slip),"rpm",FG);   // the open clutch's slip is its gap to the waiting gear: no warning colour
        value(c,col3(1),y+120,fmt("%.0f",temp),"°C",lv==2?danger():lv==1?AMB:FG);
        value(c,col3(2),y+120,fmt("%.0f",shaft),"rpm",FG);
        if(dim>0){tint(BG,.5f*dim);r.set(l,y,rr,b);c.drawRoundRect(r,8,8,p);}   // the waiting side: everything in it dimmed
    }
    private void value(Canvas c,float x,float y,String n,String unit,int color){
        text(c,n,x,y,22,color,Paint.Align.LEFT,num());if(!"—".equals(n))text(c,unit,x+width(n,22,num())+3,y,11,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    /** The car sends the clutch pedal (a 6MT's EMS switch): its row shows. */
    private boolean hasPedal(){return Telemetry.CLUTCH<s.length&&s[Telemetry.CLUTCH].seen;}
    /** A shift hint to show: the ECU's (seen this drive), else the 변속 알림 target. */
    private boolean hintOn(){return Telemetry.SHIFT_HINT<s.length&&s[Telemetry.SHIFT_HINT].seen||shiftTarget>0;}
    private void mtLive(Canvas c,int acc){
        bigGear(c);if(prof.topGear==0)return;
        int cur=curGear();float kmh=raw(7),rpm=raw(0);boolean in=cur>=1&&cur<=prof.topGear&&!Float.isNaN(kmh)&&kmh>=3;
        if(hintOn()){String h="—";
            if(Telemetry.SHIFT_HINT<s.length&&s[Telemetry.SHIFT_HINT].seen){float hv=raw(Telemetry.SHIFT_HINT);int g=Float.isNaN(hv)?0:(int)Math.abs(hv);if(g>=1&&g<=8)h=hv>0?UP[g]:DOWN[g];}
            else if(in&&cur<prof.topGear&&rpm>=shiftTarget)h=UP[cur+1];
            text(c,h,BX1-12,PT+72,40,"—".equals(h)?MUT:acc,Paint.Align.RIGHT,num());}
        ratioLine(c,cur);
        boolean pd=hasPedal(),clutchIn=pd&&s[Telemetry.CLUTCH].valid&&s[Telemetry.CLUTCH].value>0;float h=pd?MBOX:BOX;
        shiftTo(c,pd?MY1:OY,h,in?cur+1:0,in&&cur==prof.topGear,kmh,rpm,false);
        shiftTo(c,pd?MY2:EY,h,in?cur-1:0,false,kmh,rpm,clutchIn);
        if(pd){float x=BX1-20,w=Math.max(width(t("밟음"),13,Typeface.DEFAULT_BOLD),width(t("뗌"),13,Typeface.DEFAULT_BOLD))+28;
            if(clutchIn){round(c,x-w,PEDAL_Y+7,x,PEDAL_B-7,6,acc);bold(c,t("밟음"),x-w/2,PEDAL_Y+25,13,BG,Paint.Align.CENTER);}
            else{outline(c,x-w,PEDAL_Y+7,x,PEDAL_B-7,6,1.5f,EDGE);bold(c,t("뗌"),x-w/2,PEDAL_Y+25,13,MUT,Paint.Align.CENTER);}}
    }
    /** One 6MT box: gear g's rpm at this speed (0: no gear to go to), its state, and its gap to the rpm now. Down (match): with
     *  the clutch in and the rpm within RevMatch.MATCH_RPM of it, 맞음. */
    private void shiftTo(Canvas c,float y,float h,int g,boolean top,float kmh,float rpm,boolean match){
        float vy=y+h*0.64f,sy=y+h-12;
        if(top){bold(c,t("최고 단"),BX1-20,y+22,13,MUT,Paint.Align.RIGHT);}
        if(g<1||g>prof.topGear||Float.isNaN(pk[g])){text(c,"—",BX0+20,vy,40,MUT,Paint.Align.LEFT,num());return;}
        float r=Math.round(kmh*pk[g]/50f)*50f;int stt=GearRpm.state(r,prof.redline,bandLo(),ColdRpm.shown);
        boolean ok=match&&!Float.isNaN(rpm)&&Math.abs(rpm-r)<=RevMatch.MATCH_RPM&&stt!=GearRpm.OVER;
        int col=ok?GRN:stt==GearRpm.OVER?danger():stt==GearRpm.COLD?AMB:stt==GearRpm.LOW?MUT:FG;
        boolean up=g>curGear();bold(c,up?UP[g]:DOWN[g],BX0+28+width(t(up?"한 단 올림":"한 단 내림 · 레브 매칭"),13,Typeface.DEFAULT_BOLD),y+22,13,MUT,Paint.Align.LEFT);
        String tag=ok?t("맞음"):stt==GearRpm.OVER?t("레드존"):stt==GearRpm.COLD?t("냉간"):stt==GearRpm.POWER?t("파워"):stt==GearRpm.LOW?t("낮음"):"";
        if(!tag.isEmpty())bold(c,tag,BX1-20,y+22,13,ok?GRN:col==FG?MUT:col,Paint.Align.RIGHT);
        String n=fmt("%.0f",r);text(c,n,BX0+20,vy,40,col,Paint.Align.LEFT,num());text(c,"rpm",BX0+24+width(n,40,num()),vy,13,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
        if(!Float.isNaN(rpm)){String d=(r>=rpm?"+":"−")+fmt("%.0f",Math.abs(r-rpm));
            text(c,"rpm",BX1-20,sy,11,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);float x=BX1-23-width("rpm",11,Typeface.DEFAULT);
            text(c,d,x,sy,16,FG,Paint.Align.RIGHT,num());text(c,t("지금보다"),x-width(d,16,num())-6,sy,12,MUT,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);}
    }
    private void table(Canvas c,int acc,float lo,int cold){
        float kmh=raw(7),rpm=v(0);int cur=curGear();
        text(c,fmt("%.0f",v(7)),CX0+12,PT+64,34,FG,Paint.Align.LEFT,num());
        text(c,"km/h",CX0+16+width(fmt("%.0f",v(7)),34,num()),PT+64,12,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
        text(c,"rpm",CX1-12,PT+64,12,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);
        text(c,fmt("%.0f",rpm),CX1-14-width("rpm",12,Typeface.DEFAULT),PT+64,24,FG,Paint.Align.RIGHT,num());
        boolean moving=!Float.isNaN(kmh)&&kmh>=3;
        if(moving){float x=kx(kmh);line(c,x,ROW_T,x,ROW_B,2,acc);}
        for(int g=1;g<=prof.topGear;g++){
            float y=rowY(g),h=rowH(),yc=y+h*0.5f,k=pk[g];boolean now=g==cur;
            if(now)outline(c,CX0+6,y+1,CX1-6,y+h-1,6,1.5f,acc);
            if(!moving||Float.isNaN(k)){text(c,"—",CX1-12,yc+6,18,MUT,Paint.Align.RIGHT,num());continue;}
            float r=now&&!Float.isNaN(rpm)?rpm:Math.round(kmh*k/50f)*50f;int stt=GearRpm.state(r,prof.redline,lo,cold);
            if(stt!=GearRpm.OVER&&r>=800){float x=kx(kmh);fill(c,x-3,yc-8,x+3,yc+8,FG);}
            int col=stt==GearRpm.OVER?danger():stt==GearRpm.COLD?AMB:now?FG:stt==GearRpm.LOW?MUT:FG;
            text(c,stt==GearRpm.OVER?"—":fmt("%.0f",r),CX1-12,yc+3,18,col,Paint.Align.RIGHT,num());
            String tag=now?t("지금"):stt==GearRpm.OVER?t("레드존"):stt==GearRpm.COLD?t("냉간"):stt==GearRpm.POWER?t("파워"):stt==GearRpm.LOW?t("낮음"):"rpm";
            text(c,tag,CX1-12,yc+17,11,now?acc:col==FG?MUT:col,Paint.Align.RIGHT,Typeface.DEFAULT_BOLD);}
    }
}
