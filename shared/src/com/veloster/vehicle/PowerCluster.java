package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;

/**
 * 출력·토크 screen (ClusterPicker.POWER): what the engine makes at the rpm, speed and gear it is in now.
 * Four views under a tab strip (tap a tab, or the right / left half of the screen for the next / previous one), one data source (PowerCurve: the curve this car makes, learned while driving,
 * and the full-throttle runs):
 *   0 다이노    x = rpm: torque and power curves learned from hard pulls (dotted: ), now = a dot on each.
 *   1 견인력    x = speed: wheel force per gear = torque x (rpm per km/h of the gear) x 0.377; where the next gear's curve
 *               crosses is the best shift speed; now = a dot. No tyre or ratio table needed: the gear's rpm per km/h carries both.
 *   2 파워밴드  the rpm bar coloured by torque, the torque and power bands (95 % of the peak) marked, now as % of the peaks.
 *   3 풀가속    a run recorded on its own (the pedal over 80 %): its curves against the best run, 0-100, 60-120.
 * miniBand() is the one-line band for the floating window and the race screen.
 *
 * Built for the head unit: every curve, axis and bar is drawn once into a bitmap (again when the curve, the unit, the theme
 * or the language changes, and at most every 500 ms while it grows); a frame adds the cursor, the dots and the numbers.
 * The learning and the run recorder run in learn(), called by VehicleDash.powerTick on CarEngine's tick (whatever is on screen: the dashboard or the floating
 * window), so whichever screen shows, the curve grows. No glow, no dash effects.
 */
final class PowerCluster extends ClusterKit {
    private float W=800,H=428;   // the body; on a phone's shape wider or taller, its plots with it (ClusterKit.ex, ey)
    private static final int BG=0xff06080a,CELL=0xff0c1216,EDGE=0xff1f2a31,TRACK=0xff17212a,FG=0xffe9eef1,MUT=0xff8b979d,
        RED=0xffff3b30,GRN=0xff3ddc84,YEL=0xffffd23f,CYAN=0xff5fe3e0,GRID=0xff1a242b,PSC=0xffffa83a;
    private static final int[] INK={0,0xffff5fa8,0xff9b5cff,0xffff6a4d,0xffffe04a,0xff2fe0c4,0xff5ab4ff,0xffc0c8ff,0xff9be86a};   // per gear, the 람다 / 타코 screens'
    { tintKey=CYAN;keep=new int[]{RED,GRN,YEL,PSC,0xffff5fa8,0xff9b5cff,0xffff6a4d,0xffffe04a,0xff2fe0c4,0xff5ab4ff,0xffc0c8ff,0xff9be86a}; }
    static final String[] TABS={"다이노","견인력","파워밴드","풀가속","휠 다이노"};

    static final float PS_DIV=7025f;   // PS = N·m x rpm / 7025 (the app's own: tq x rpm / 716.2 / 9.81)

    final PowerCurve pc=PowerCurve.shared();   // one curve for the screen, the race page's line and the floating strip
    static int view;                            // 0..4, the tab on show: one for every renderer (the car, the phone, the lists' pictures), kept as power_view (owner 12-13)
    private final Bitmap[] plots=new Bitmap[5];private final String[] plotKeys={"","","","",""};private final long[] plotAts=new long[5];   // one cached picture per view
    private final PowerBand band=new PowerBand();

    private int accent(){int m=Theme.modeAccent();return m!=0?0xff000000|m:Theme.current().accent;}
    private static Typeface num(){Typeface f=LambdaCluster.FACE_BOLD;return f!=null?f:Typeface.DEFAULT_BOLD;}
    private float load(){return s.length>Telemetry.ENGINE_LOAD&&s[Telemetry.ENGINE_LOAD].valid?s[Telemetry.ENGINE_LOAD].value:Float.NaN;}
    private float raw(int i){return i<s.length&&s[i].valid&&!Float.isNaN(s[i].value)?s[i].value:Float.NaN;}
    private float rpmMax(){return (float)(Math.ceil((prof.redlineFrom()+300)/1000f)*1000);}

    /** Every frame from VehicleDash.powerTick (>= 25 ms apart): raw N·m, PS, pedal %, TQI %, km/h; NaN = no value. */
    static void learn(float rpm,float nm,float ps,float pedal,float ld,float kmh,long now){
        PowerCurve c=PowerCurve.shared();c.learn(now,rpm,nm,ps,pedal,ld);c.frame(now,rpm,nm,ps,pedal,kmh);
    }
    private static final float TAB_W=PowerCurve.TAB_W;
    @Override boolean tap(float x,float y){
        if(view==4){int b=dynoButton(x,y-52);if(b>=0){dynoPress(b);return true;}}   // the 휠 다이노 buttons before the halves' tab stepping
        int i=PowerCurve.tabAt(view,x,y);if(i<0||i==view)return false;view=i;return true;}
    static boolean onBody(float y){return PowerCurve.onBody(y);}
    /** The tab strip and 휠 다이노's buttons; elsewhere the halves step the tabs (a phone: its own halves). */
    @Override boolean control(float x,float y){return y>=52+PowerCurve.STRIP_Y&&y<=52+PowerCurve.STRIP_B||view==4&&dynoButton(x,y-52)>=0;}
    @Override void taps(Taps t){
        if(view==4)t.probe("power.dyno",new Taps.Hit(){public int at(float x,float y){return dynoButton(x,y-52);}},new String[]{"previous run","next run","pin run"},"",Taps.TAP);
        String[] n=new String[TABS.length];for(int i=0;i<n.length;i++)n[i]=tr(TABS[i]);
        t.probe("power.tab",new Taps.Hit(){public int at(float x,float y){float ty=y-PowerCurve.HEADER;return ty>=PowerCurve.STRIP_Y&&ty<=PowerCurve.STRIP_B?PowerCurve.tabAt(view,x,y):-1;}},n,"",Taps.TAP);
        t.halves(400);}

    // ---- units ----
    private String tqText(float nm){return Float.isNaN(nm)?"—":Telemetry.format(Telemetry.torqueFormat(),Telemetry.displayValue(Telemetry.TORQUE,nm));}
    private String tqUnit(){return Telemetry.TORQUE_UNITS[Telemetry.torqueUnit];}
    private float tqDisp(float nm){return Telemetry.displayValue(Telemetry.TORQUE,nm);}
    /** The curves in use: only what this car made (smoothed). Nobody has a dyno sheet to compare with, so there is no reference curve. */
    private float[] tqCurve(boolean unused){return PowerCurve.smooth(pc.tq);}
    private float[] psCurve(boolean unused){return PowerCurve.smooth(pc.ps);}

    @Override protected void draw(Canvas c){
        c.save();c.translate(0,52);
        int acc=accent();
        W=800+ex;H=428+ey;PR=520+ex;WR=phone?PR-6:PR;TR=772+ex;BR=770+ex;RR=496+ex;PB=TB=RB=WB=372+ey;BH=60+ey*.4f;
        fill(c,0,0,W,H,BG);
        if(view==0)dyno(c,acc);else if(view==1)traction(c,acc);else if(view==2)band(c,acc);else if(view==3)runs(c,acc);else wheel(c,acc);
        tabs(c,acc);
        c.restore();
    }
    private Bitmap strip;private String stripKey="";
    private void tabs(Canvas c,int acc){
        String key=view+"/"+acc+"/"+Theme.current().id+"/"+com.veloster.i18n.UiText.language()+"/"+Look.key();
        if(stale(strip,800,40)||!key.equals(stripKey)){
            if(stale(strip,800,40)){strip=recycle(strip);strip=sheet(800,40,false);}
            Canvas m=on(strip);fill(m,0,0,800,40,BG);
            for(int i=0;i<TABS.length;i++){float x=16+i*TAB_W;boolean on=i==view;
                round(m,x,6,x+TAB_W-8,34,6,on?mix(acc,BG,.62f):CELL);outline(m,x,6,x+TAB_W-8,34,6,1,on?acc:EDGE);
                bold(m,t(TABS[i]),x+(TAB_W-8)/2,26,15,on?FG:MUT,Paint.Align.CENTER);}
            stripKey=key;}
        put(c,strip,0,0,800,40);
        if(pc.recording())dot(c,16+3*TAB_W+16,20,5,blink(now,600)?RED:mix(RED,BG,.6f));   // the recording dot blinks over the cached strip
        if(pulling())dot(c,16+4*TAB_W+16,20,5,blink(now,600)?RED:mix(RED,BG,.6f));
    }
    /** The view's picture when it is still good (same key), or when the key changed less than 500 ms ago (a growing curve); null = build it. */
    private Bitmap cached(int i,String key,long now){Bitmap b=plots[i];if(stale(b,W,H))return null;if(key.equals(plotKeys[i])||now-plotAts[i]<500)return b;return null;}
    /** The view's picture is redrawn in place (the fill covers all of it): no new 1.4 MB bitmap every half second of a pull. */
    private Bitmap target(int i){Bitmap b=plots[i];return stale(b,W,H)?sheet(W,H,false):b;}
    /** View i's picture: made again by its key. */
    private void plot(Canvas c,int i,String key,int acc){
        Bitmap b=cached(i,key,now);if(b==null){b=target(i);build(on(b),i,acc);store(i,b,key,now);}
        put(c,b,0,0,W,H);
    }
    private void build(Canvas c,int i,int acc){fill(c,0,0,W,H,BG);if(i==0)buildDyno(c,acc);else if(i==1)buildTraction(c,acc,tqCurve(false));else if(i==2)buildBand(c,acc);else if(i==3)buildRun(c,acc,pc.cur!=null?pc.cur:pc.last);else buildWheel(c,acc);}
    private void store(int i,Bitmap b,String key,long now){if(plots[i]!=b)recycle(plots[i]);plots[i]=b;plotKeys[i]=key;plotAts[i]=now;}
    @Override void trim(){super.trim();strip=recycle(strip);stripKey="";band.trim();recycle(plots);for(int i=0;i<plotKeys.length;i++)plotKeys[i]="";}

    // ---- shared readouts ----
    private void bigNumbers(Canvas c,float x,int acc){
        float ps=v(Telemetry.POWER),nm=raw(Telemetry.TORQUE);
        label(c,t("출력"),x,60,acc);
        text(c,Float.isNaN(ps)?"—":Telemetry.format("%.0f",ps),x+110,112,56,FG,Paint.Align.RIGHT,num());text(c,"PS",x+116,112,16,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
        label(c,t("토크"),x,142,acc);
        text(c,tqText(nm),x+110,194,56,FG,Paint.Align.RIGHT,num());text(c,tqUnit(),x+116,194,16,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
        String g=gear();if(manualGate(g))g=g.substring(1);
        label(c,t("단 / Gear label"),x,224,acc);label(c,"km/h",x+96,224,acc);   // a label like 출력 · 토크 ("Gear"); t("단") is the unit after a number ("gear")
        text(c,g,x+4,274,50,FG,Paint.Align.LEFT,num());text(c,fmt("%.0f",v(7)),x+164,274,50,FG,Paint.Align.RIGHT,num());
        String pp=Telemetry.peak(Telemetry.POWER).text(true,true),tp=Telemetry.peak(Telemetry.TORQUE).text(true,true);
        label(c,t("이번 주행"),x,306,acc);
        text(c,pp==null?"—":pp,x,332,15,MUT,Paint.Align.LEFT,Typeface.DEFAULT);text(c,tp==null?"—":tp,x,354,15,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    private void label(Canvas c,String s,float x,float y,int acc){bold(c,s,x,y,13,acc,Paint.Align.LEFT);}

    // ---- 1. 다이노 ----
    private static final float PL=62,PT=66;private float PR=520,PB=372;   // PT: the axis units above the top row clear the tab strip (0..40)
    private float xRpm(float rpm){return PL+(rpm-1000)/(rpmMaxS-1000)*(PR-PL);}
    private float rpmMaxS=7000;
    private float yTq(float nm,float top){return PB-clamp(tqDisp(nm)/top,0,1.02f)*(PB-PT);}
    private float yPs(float ps,float top){return PB-clamp(ps/top,0,1.02f)*(PB-PT);}
    private static float nice(float x,float[] steps){for(float st:steps)if(x<=st)return st;return steps[steps.length-1];}
    private float tqTop(){return Telemetry.torqueUnit==1?35:Telemetry.torqueUnit==2?260:350;}
    private static final float PS_TOP=240;
    private void dyno(Canvas c,int acc){
        rpmMaxS=rpmMax();
        String key=pc.version+"/"+Telemetry.torqueUnit+"/"+acc+"/"+Theme.current().id+"/"+com.veloster.i18n.UiText.language()+"/"+prof.redline;
        plot(c,0,key,acc);
        float rpm=v(0),nm=raw(Telemetry.TORQUE),ps=v(Telemetry.POWER);
        if(!Float.isNaN(rpm)&&rpm>=1000&&rpm<=rpmMaxS){float x=xRpm(rpm);line(c,x,PT,x,PB,1.5f,mix(FG,BG,.6f));
            if(!Float.isNaN(nm)){dot(c,x,yTq(nm,tqTop()),8,acc);ring(c,x,yTq(nm,tqTop()),8,2,BG);}
            if(!Float.isNaN(ps)){dot(c,x,yPs(ps,PS_TOP),8,PSC);ring(c,x,yPs(ps,PS_TOP),8,2,BG);}}
        bigNumbers(c,590+ex,acc);
        String ln=PowerBand.learning(prof.redline);if(ln!=null)text(c,ln,PL+10,PT+37,13,MUT,Paint.Align.LEFT,Typeface.DEFAULT);   // under 100 %: how far the curve is, under the legend (top right is where the PS peak label sits)
    }
    private void buildDyno(Canvas c,int acc){
        round(c,PL-46,PT-20,PR+42,PB+40,8,CELL);
        float tt=tqTop();
        for(int k=0;k<=5;k++){float y=PB-(PB-PT)*k/5f;line(c,PL,y,PR,y,1,GRID);
            text(c,Telemetry.format(Telemetry.torqueUnit==1?"%.0f":"%.0f",tt*k/5f),PL-8,y+5,13,acc,Paint.Align.RIGHT,Typeface.DEFAULT);
            text(c,Telemetry.format("%.0f",PS_TOP*k/5f),PR+8,y+5,13,PSC,Paint.Align.LEFT,Typeface.DEFAULT);}
        for(int r=1000;r<=rpmMaxS;r+=1000){float x=xRpm(r);line(c,x,PT,x,PB,1,GRID);text(c,String.valueOf(r/1000),x,PB+20,14,MUT,Paint.Align.CENTER,Typeface.DEFAULT);}
        text(c,"x1000 rpm",(PL+PR)/2,PB+36,12,MUT,Paint.Align.CENTER,Typeface.DEFAULT);
        text(c,tqUnit(),PL-8,PT-12,13,acc,Paint.Align.RIGHT,Typeface.DEFAULT);text(c,"PS",PR+8,PT-12,13,PSC,Paint.Align.LEFT,Typeface.DEFAULT);
        // this car, only where it has been driven hard
        curve(c,tqCurve(true),true,acc,tt);curve(c,psCurve(true),false,PSC,tt);
        float[] pp=PowerCurve.peak(pc.ps),pt=PowerCurve.peak(pc.tq);   // the raw best bins: what the car made, not the smoothed line
        if(!Float.isNaN(pp[1])){marker(c,xRpm(pp[1]),yPs(pp[0],PS_TOP),Telemetry.format("%.0f",pp[0])+" PS",PSC);}
        if(!Float.isNaN(pt[1])){marker(c,xRpm(pt[1]),yTq(pt[0],tt),tqText(pt[0]),acc);}
        // legend
        line(c,PL+10,PT+12,PL+34,PT+12,3,FG);text(c,t("이 차가 낸 값")+" · "+pc.bins()+" "+t("구간")+(pc.bins()<8?"  "+t("— 풀가속하면 채워짐"):""),PL+40,PT+17,13,FG,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    private void marker(Canvas c,float x,float y,String s,int col){dot(c,x,y,5,col);text(c,s,x,y-10,13,col,Paint.Align.CENTER,num());}
    private void curve(Canvas c,float[] a,boolean torque,int col,float tt){
        Path pa=new Path();boolean on=false;
        for(int i=0;i<PowerCurve.N;i++){
            if(a[i]<=0){on=false;continue;}
            float r=PowerCurve.rpmOf(i);if(r>rpmMaxS)break;
            float x=xRpm(r),y=torque?yTq(a[i],tt):yPs(a[i],PS_TOP);
            if(!on){pa.moveTo(x,y);on=true;}else pa.lineTo(x,y);
        }
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3.5f);p.setColor(col(col));c.drawPath(pa,p);p.setStyle(Paint.Style.FILL);
    }

    // ---- 2. 견인력 ----
    /** rpm per km/h of a gear (0 = unknown): learned driving, else the petrol tables (GearRpm). */
    private float k(int g){
        float r=GearRpm.perKmh(prof,st==null?null:st.ratios,g);
        return Float.isNaN(r)?0:r;
    }
    private static final float F_PER=0.37699f;   // 2π x 3.6 / 60: wheel force (N) = N·m x (rpm per km/h) x this
    private float force(float nm,float k){return nm*k*F_PER/1000f;}   // kN
    private void traction(Canvas c,int acc){
        float[] tq=tqCurve(false);int top=prof.topGear;
                String key=pc.version+"/"+acc+"/"+Theme.current().id+"/"+com.veloster.i18n.UiText.language()+"/"+prof.redline+"/"+k(1)+"/"+k(2)+"/"+k(3)+"/"+k(4)+"/"+k(5)+"/"+k(6)+"/"+k(7)+"/"+k(8)+"/"+Telemetry.torqueUnit;
        plot(c,1,key,acc);
        float kmh=v(7),rpm=v(0),nm=raw(Telemetry.TORQUE);
        float vmax=tractionVmax(),fmax=tractionFmax(tq);
        if(!Float.isNaN(kmh)&&kmh>=5&&!Float.isNaN(rpm)&&!Float.isNaN(nm)&&kmh<=vmax){
            float kk=rpm/kmh,f=force(nm,kk);float x=TL+kmh/vmax*(TR-TL),y=TB-clamp(f/fmax,0,1.02f)*(TB-TT);
            int g=(int)(Float.isNaN(raw(8))?0:raw(8));int col=g>=1&&g<=8?INK[g]:FG;
            line(c,x,TT,x,TB,1.5f,mix(FG,BG,.6f));dot(c,x,y,9,col);ring(c,x,y,9,2,BG);
            String s2=Telemetry.format("%.1f",f)+" kN",ln=PowerBand.learning(prof.redline);float tx=Math.min(x+8,TR-60),ty=TT+17;   // at the top of the speed line, over the curves (beside the dot its gear's curve ran through it)
            if(ln!=null&&tx+width(s2,16,num())>TR-14-width(ln,13,Typeface.DEFAULT))ty=TT+38;   // top right is the 학습 % line: under it
            text(c,s2,tx,ty,16,col,Paint.Align.LEFT,num());}
        String ln=PowerBand.learning(prof.redline);if(ln!=null)text(c,ln,TR-8,TT+17,13,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);
    }
    private static final float TL=64,TT=56;private float TR=772,TB=372;
    private float tractionVmax(){float kt=0;for(int g=prof.topGear;g>=1&&kt==0;g--)kt=k(g);if(kt==0)return 240;return nice(prof.redline/kt,new float[]{120,160,200,220,240,260,280,300});}
    private float tractionFmax(float[] tq){float f=0;for(int g=1;g<=prof.topGear;g++){float kk=k(g);if(kk==0)continue;for(int i=0;i<PowerCurve.N;i++)f=Math.max(f,force(tq[i],kk));}return f==0?10:nice(f*1.05f,new float[]{4,6,8,10,12,14,16,18,20,24});}
    /** The kN between two grid lines: whole, dividing the axis evenly, at most 7 steps (fifths of 16 read 3 6 10 13 16). */
    static int kNStep(int top){int s=1;while(top%s!=0||top/s>7)s++;return s;}
    private void buildTraction(Canvas c,int acc,float[] tq){
        round(c,TL-48,TT-18,TR+16,TB+36,8,CELL);
        float vmax=tractionVmax(),fmax=tractionFmax(tq);
        for(int i=0,st=kNStep((int)fmax);i<=fmax;i+=st){float y=TB-(TB-TT)*i/fmax;line(c,TL,y,TR,y,1,GRID);text(c,String.valueOf(i),TL-8,y+5,13,acc,Paint.Align.RIGHT,Typeface.DEFAULT);}
        for(float v2=0;v2<=vmax;v2+=20){float x=TL+v2/vmax*(TR-TL);line(c,x,TT,x,TB,1,GRID);text(c,String.valueOf((int)v2),x,TB+20,13,MUT,Paint.Align.CENTER,Typeface.DEFAULT);}
        text(c,"km/h",TR,TB+36,12,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);text(c,t("구동력 kN"),TL+2,TT-2,13,acc,Paint.Align.LEFT,Typeface.DEFAULT);   // right of the axis, clear of its top number (over it, from the card's left edge, the two ran together)
        int top=prof.topGear;
        for(int g=1;g<=top;g++){float kk=k(g);if(kk==0)continue;
            c.save();c.clipRect(TL,TT-2,TR,TB);   // a top gear reaches past the axis: not over the card's edge
            Path pa=new Path();boolean on=false;
            for(int i=0;i<PowerCurve.N;i++){float r=PowerCurve.rpmOf(i);if(tq[i]<=0||r<1500||r>prof.redline)continue;
                float x=TL+(r/kk)/vmax*(TR-TL),y=TB-clamp(force(tq[i],kk)/fmax,0,1)*(TB-TT);if(!on){pa.moveTo(x,y);on=true;}else pa.lineTo(x,y);}
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);p.setColor(col(INK[g]));c.drawPath(pa,p);p.setStyle(Paint.Style.FILL);c.restore();
            // gear number at the curve's first point
            for(int i=0;i<PowerCurve.N;i++){float r=PowerCurve.rpmOf(i);if(tq[i]<=0||r<1500||r>prof.redline)continue;
                float x0=TL+(r/kk)/vmax*(TR-TL),y0=TB-clamp(force(tq[i],kk)/fmax,0,1)*(TB-TT);dot(c,x0,y0,10,INK[g]);bold(c,String.valueOf(g),x0,y0+5,14,BG,Paint.Align.CENTER);break;}}
        // best shift speeds: where the next gear pulls as hard as this one
        for(int g=1;g<top;g++){float ka=k(g),kb=k(g+1);if(ka==0||kb==0)continue;boolean found=false;
            for(float v2=10;v2<vmax;v2+=1){
                float fa=forceAtV(tq,ka,v2),fb=forceAtV(tq,kb,v2);if(Float.isNaN(fa)||Float.isNaN(fb))continue;
                float fa2=forceAtV(tq,ka,v2+1),fb2=forceAtV(tq,kb,v2+1);if(Float.isNaN(fa2)||Float.isNaN(fb2))continue;
                if(fa>=fb&&fa2<fb2){shiftMark(c,g,v2,fa,vmax,fmax,true);found=true;break;}}
            if(!found){float vr=prof.redline/ka;float fr=forceAtV(tq,ka,vr-1);if(!Float.isNaN(fr)&&vr<vmax)shiftMark(c,g,vr,fr,vmax,fmax,false);}}   // the next gear never pulls harder: shift at the redline
        String note=t("○ 이웃 단 곡선이 만나는 속도 = 최적 변속점 (안 만나면 회색 = 레드라인에서)");
        if(ey>0)text(c,note,TL-40,TB+52,Math.min(13,13*(TR-TL+50)/width(note,13,Typeface.DEFAULT)),FG,Paint.Align.LEFT,Typeface.DEFAULT);   // a phone upright: under the plot
        else text(c,note,TL+16+width(t("구동력 kN"),13,Typeface.DEFAULT),TT-2,13,FG,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    private void shiftMark(Canvas c,int g,float v2,float f,float vmax,float fmax,boolean cross){
        float x=TL+v2/vmax*(TR-TL),y=TB-clamp(f/fmax,0,1)*(TB-TT),base=TB-6-(g%2)*16,end=base-13;   // the dashes end over the speed they lead to
        for(float yy=y;yy<end;yy+=10)line(c,x,yy,x,Math.min(yy+5,end),1.5f,INK[g+1]);
        ring(c,x,y,6,2.5f,cross?FG:MUT);text(c,(int)v2+"",x,base,13,cross?FG:MUT,Paint.Align.CENTER,num());
    }
    /** Wheel force (kN) of a gear at a speed, NaN when that rpm is outside what the curve (learned or sheet) covers or over the redline. */
    private float forceAtV(float[] tq,float kk,float kmh){
        float r=kmh*kk;if(r<1500||r>prof.redline)return Float.NaN;
        float nm=PowerCurve.at(tq,r);return Float.isNaN(nm)?Float.NaN:force(nm,kk);
    }

    // ---- 3. 파워밴드 ----
    private static final float BL=30,BY=100;private float BR=770,BH=60;
    private float bx(float rpm){return BL+(rpm-1000)/(rpmMaxS-1000)*(BR-BL);}
    private void band(Canvas c,int acc){
        rpmMaxS=rpmMax();
        String key=pc.version+"/"+pc.confVersion+"/"+acc+"/"+Theme.current().id+"/"+com.veloster.i18n.UiText.language()+"/"+prof.redline+"/"+Telemetry.torqueUnit+"/"+RpmText.step;
        plot(c,2,key,acc);
        float rpm=v(0),ps=v(Telemetry.POWER),nm=raw(Telemetry.TORQUE);
        if(!Float.isNaN(rpm)&&rpm>=1000&&rpm<=rpmMaxS){float x=bx(rpm);
            path.reset();path.moveTo(x,BY+BH+4);path.lineTo(x-8,BY+BH+18);path.lineTo(x+8,BY+BH+18);path.close();poly(c,FG);
            line(c,x,BY-6,x,BY+BH,3,FG);
            text(c,Telemetry.format("%,d",RpmText.step(rpm)),clamp(x,60,W-60),BY+BH+38,20,FG,Paint.Align.CENTER,num());}
        float[] tq=tqCurve(false),psc=psCurve(false);float tpk=PowerCurve.peak(tq)[0],ppk=PowerCurve.peak(psc)[0];
        card(c,16,194+BH,t("출력"),Float.isNaN(ps)?"—":Telemetry.format("%.0f",ps),"PS",ppk>0&&!Float.isNaN(ps)?ps/ppk:Float.NaN,PSC);
        card(c,408+ex/2,194+BH,t("토크"),tqText(nm),tqUnit(),tpk>0&&!Float.isNaN(nm)?nm/tpk:Float.NaN,acc);
    }
    private void card(Canvas c,float x,float y,String label,String val,String unit,float frac,int col){
        float w=376+ex/2,more=ey*.6f;boolean slim=w<340;round(c,x,y,x+w,y+150+more,8,CELL);outline(c,x,y,x+w,y+150+more,8,1,EDGE);
        bold(c,label,x+16,y+28,14,col,Paint.Align.LEFT);
        float vy=y+96+more*.6f,z=slim?92:72;text(c,val,x+16,vy,z,FG,Paint.Align.LEFT,num());text(c,unit,x+22+width(val,z,num()),vy,18,MUT,Paint.Align.LEFT,Typeface.DEFAULT);y+=more;
        String pct=Float.isNaN(frac)?"—":Math.round(frac*100)+"%";
        if(slim){text(c,pct,x+w-16,y-more+30,24,frac>=.95f?GRN:FG,Paint.Align.RIGHT,num());text(c,t("피크 대비"),x+w-22-width(pct,24,num()),y-more+28,12,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);}
        else{text(c,pct,x+w-16,y+96,44,frac>=.95f?GRN:FG,Paint.Align.RIGHT,num());text(c,t("피크 대비"),x+w-16,y+28,12,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);}
        fill(c,x+16,y+116,x+w-16,y+130,TRACK);if(!Float.isNaN(frac))fill(c,x+16,y+116,x+16+(w-32)*clamp(frac,0,1),y+130,frac>=.95f?GRN:col);
    }
    private void buildBand(Canvas c,int acc){
        float[] tq=tqCurve(false),psc=psCurve(false);float[] tp=PowerCurve.peak(tq),pp=PowerCurve.peak(psc);
        String ln=PowerBand.learning(prof.redline);bold(c,t("파워 밴드")+(ln==null?"":"  ·  "+ln),16,62,15,acc,Paint.Align.LEFT);   // the % only under 100 %
        String note=t("색이 진할수록 토크가 큼 · 파란 띠 = 최대 토크의 95 %↑ · 주황 띠 = 최대 출력의 95 %↑");
        if(ey>0)text(c,note,16,H-6,Math.min(13,13*(W-32)/width(note,13,Typeface.DEFAULT)),MUT,Paint.Align.LEFT,Typeface.DEFAULT);
        else text(c,note,W-16,62,13,MUT,Paint.Align.RIGHT,Typeface.DEFAULT);
        fill(c,BL-4,BY-4,BR+4,BY+BH+4,CELL);
        bandBars(c,BL,BY,BR,BH,tq,tp[0],acc);
        for(int r=1000;r<=rpmMaxS;r+=1000){float x=bx(r);line(c,x,BY+BH,x,BY+BH+(r%2000==0?6:3),1,MUT);if(r%2000==0||r<=2000)text(c,String.valueOf(r/1000),x,BY+BH+(r%2000==0?20:18),13,MUT,Paint.Align.CENTER,Typeface.DEFAULT);}
        float[] bt=PowerCurve.band(tq,.95f),bp=PowerCurve.band(psc,.95f);
        if(!Float.isNaN(bt[0])){fill(c,bx(bt[0]),BY-12,bx(bt[1]),BY-6,acc);bold(c,tqText(tp[0])+" "+tqUnit()+" @"+Math.round(RpmText.step(tp[1])),(bx(bt[0])+bx(bt[1]))/2,BY-18,14,acc,Paint.Align.CENTER);}
        if(!Float.isNaN(bp[0])){fill(c,bx(bp[0]),BY+BH+50,bx(bp[1]),BY+BH+56,PSC);bold(c,Telemetry.format("%.0f",pp[0])+" PS @"+Math.round(RpmText.step(pp[1])),(bx(bp[0])+bx(bp[1]))/2,BY+BH+72,14,PSC,Paint.Align.CENTER);}
        // redline
        fill(c,bx(prof.redline),BY,BR,BY+3,RED);
    }
    private void bandBars(Canvas c,float l,float y,float r2,float h,float[] tq,float peak,int acc){PowerBand.bars(c,p,l,y,r2,h,tq,peak,acc,rpmMaxS);}
    /** The one-line band (the same as the race page's and the floating window's). */
    void miniBand(Canvas c,float x,float y,float w,float h){band.draw(c,x,y,w,h,v(0),prof.redline,now);}

    // ---- 4. 풀가속 ----
    private static final float RL=62,RT=84;private float RR=496,RB=372;   // the card ends at RR+46, clear of the right column at 548 (520 hid the PS numbers, 12-16)
    private void runs(Canvas c,int acc){
        rpmMaxS=rpmMax();
        PowerCurve.Run a=pc.cur!=null?pc.cur:pc.last;
        String key=pc.version+"/"+acc+"/"+Theme.current().id+"/"+com.veloster.i18n.UiText.language()+"/"+prof.redline+"/"+Telemetry.torqueUnit+"/"+System.identityHashCode(a)+"/"+(a==null?0:a.n/12)+"/"+System.identityHashCode(pc.best);
        plot(c,3,key,acc);
        // status pill
        boolean rec=pc.recording();
        round(c,RL,50,RL+210,76,6,rec?mix(RED,BG,.6f):CELL);
        if(rec){dot(c,RL+16,63,6,blink(now,600)?RED:mix(RED,BG,.5f));bold(c,t("기록 중")+"  "+Telemetry.format("%.1f",a==null?0:a.seconds())+" s",RL+30,69,15,FG,Paint.Align.LEFT);}
        else bold(c,t("대기 · 가속 페달 80 %↑로 자동 시작"),RL+10,69,13,MUT,Paint.Align.LEFT);
        // right column
        float x=548+ex;PowerCurve.Run b=pc.best;
        runLine(c,x,60,rec?t("지금 런"):t("마지막 런"),a,acc,true);
        if(b!=null&&b!=a)runLine(c,x,200,t("최고 런"),b,acc,false);
        else if(b==null)text(c,t("풀가속 → 곡선·기록 쌓임"),x,230,14,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
        PowerCurve.Run r=a!=null?a:b;
        if(r!=null){
            if(b!=null&&b!=r&&b.peakPs>0){float rel=r.peakPs/b.peakPs;
                String pct=Math.round(rel*100)+"%",name=t("최고 런 대비 출력");
                if(ey>0){text(c,pct,RR,72,24,rel>=1?GRN:FG,Paint.Align.RIGHT,num());bold(c,name,RR-8-width(pct,24,num()),70,13,acc,Paint.Align.RIGHT);}
                else{bold(c,name,x,350,13,acc,Paint.Align.LEFT);text(c,pct,x+240,372,40,rel>=1?GRN:FG,Paint.Align.RIGHT,num());}}
        }
    }
    private void runLine(Canvas c,float x,float y,String title,PowerCurve.Run r,int acc,boolean big){
        float h=big||ey>0?132:128;round(c,x,y,x+240,y+h,8,CELL);outline(c,x,y,x+240,y+h,8,1,EDGE);   // a phone upright: the two side by side
        bold(c,title,x+12,y+22,13,acc,Paint.Align.LEFT);
        if(r==null){text(c,"—",x+12,y+70,36,MUT,Paint.Align.LEFT,num());return;}
        text(c,Telemetry.format("%.0f",r.peakPs),x+12,y+70,44,FG,Paint.Align.LEFT,num());text(c,"PS @"+Math.round(RpmText.step(r.peakPsRpm)),x+14+width(Telemetry.format("%.0f",r.peakPs),44,num()),y+70,14,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
        text(c,tqText(r.peakNm)+" "+tqUnit()+" @"+Math.round(RpmText.step(r.peakNmRpm)),x+12,y+94,15,FG,Paint.Align.LEFT,num());
        String t1=Float.isNaN(r.t0100)?"—":Telemetry.format("%.2f",r.t0100),t2=Float.isNaN(r.t60120)?"—":Telemetry.format("%.2f",r.t60120);   // 2 places as 기록 (owner 12-18)
        float ts=Math.min(15,15*204/(width("0-100  00.00 s",15,num())+width("60-120  00.00 s",15,num())));   // both fit the card with 10 s runs (they met), one size whatever the times
        text(c,"0-100  "+t1+" s",x+12,y+118,ts,Float.isNaN(r.t0100)?MUT:FG,Paint.Align.LEFT,num());text(c,"60-120  "+t2+" s",x+228,y+118,ts,Float.isNaN(r.t60120)?MUT:FG,Paint.Align.RIGHT,num());
    }
    private void buildRun(Canvas c,int acc,PowerCurve.Run a){
        round(c,RL-46,RT-14,RR+46,RB+34,8,CELL);
        float tt=tqTop();
        for(int k=0;k<=4;k++){float y=RB-(RB-RT)*k/4f;line(c,RL,y,RR,y,1,GRID);text(c,Telemetry.format("%.0f",tt*k/4f),RL-8,y+5,13,acc,Paint.Align.RIGHT,Typeface.DEFAULT);text(c,Telemetry.format("%.0f",PS_TOP*k/4f),RR+8,y+5,13,PSC,Paint.Align.LEFT,Typeface.DEFAULT);}
        for(int r=1000;r<=rpmMaxS;r+=1000){float x=RL+(r-1000)/(rpmMaxS-1000)*(RR-RL);line(c,x,RT,x,RB,1,GRID);text(c,String.valueOf(r/1000),x,RB+20,13,MUT,Paint.Align.CENTER,Typeface.DEFAULT);}
        // best run (dim), this run (bright)
        if(pc.best!=null&&pc.best!=a)runCurves(c,pc.best,true,acc,tt);
        if(a!=null)runCurves(c,a,false,acc,tt);
        text(c,"x1000 rpm",(RL+RR)/2,RB+36,12,MUT,Paint.Align.CENTER,Typeface.DEFAULT);
        text(c,tqUnit(),RL-8,RT-18,13,acc,Paint.Align.RIGHT,Typeface.DEFAULT);text(c,"PS",RR+8,RT-18,13,PSC,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    private void runCurves(Canvas c,PowerCurve.Run r,boolean dim,int acc,float tt){
        for(int pass=0;pass<2;pass++){boolean tq=pass==0;int col=tq?acc:PSC;if(dim)col=mix(col,BG,.55f);
            Path pa=new Path();boolean on=false;int n=Math.min(r.n,PowerCurve.MAXPTS);float lastX=-1;
            for(int i=0;i<n;i++){float rpm=r.rpm[i];if(rpm<1000||rpm>rpmMaxS)continue;
                float x=RL+(rpm-1000)/(rpmMaxS-1000)*(RR-RL);if(x<lastX+1.5f)continue;lastX=x;   // one point a screen pixel and a half
                float y=tq?RB-clamp(tqDisp(r.nm[i])/tt,0,1.02f)*(RB-RT):RB-clamp(r.ps[i]/PS_TOP,0,1.02f)*(RB-RT);
                if(!on){pa.moveTo(x,y);on=true;}else pa.lineTo(x,y);}
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dim?2:3.5f);p.setColor(col(col));c.drawPath(pa,p);p.setStyle(Paint.Style.FILL);}
    }
    // ---- 5. 휠 다이노 (VirtualDyno): wheel power from a full-throttle pull, the 기준 (a kept result or the phone's dyno sheet) under it ----
    /** The result on show: its wall ms, 0 = the latest. ◀ ▶ step through the kept ones. */
    static volatile long dynoSel;
    private static final float WL=62,WT=66,BX=548,BW=236,BY0=330,BH2=40;private float WR=520,WB=372;
    /** The buttons under the right column (body coordinates): 0 ◀, 1 ▶, 2 기준. */
    static int dynoButton(float x,float y){x-=ex;if(y<BY0||y>BY0+BH2||x<BX||x>BX+BW)return -1;return x<BX+56?0:x<BX+112?1:2;}
    private void dynoPress(int b){
        VirtualDyno.Saved sv=VirtualDyno.saved();
        synchronized(sv){int n=sv.list.size();if(n==0)return;int i=index(sv);
            if(b==0)dynoSel=sv.list.get(Math.max(0,i-1)).wall;else if(b==1)dynoSel=i+1>=n-1?0:sv.list.get(i+1).wall;
            else{VirtualDyno.Result r=sv.list.get(i);sv.pinned=sv.pinned==r.wall?0:r.wall;sv.version++;}}
        Runnable h=VirtualDyno.changed;if(b==2&&h!=null)h.run();
    }
    private static boolean pulling(){return VirtualDyno.pulling&&!Example.on();}
    static int shown(VirtualDyno.Saved sv){return index(sv);}
    private static int index(VirtualDyno.Saved sv){int n=sv.list.size();for(int i=0;i<n;i++)if(sv.list.get(i).wall==dynoSel)return i;return n-1;}
    private float xw(float rpm){return WL+(rpm-1000)/(rpmMaxS-1000)*(WR-WL);}
    private void wheel(Canvas c,int acc){
        rpmMaxS=rpmMax();VirtualDyno.Saved sv=VirtualDyno.saved();VirtualDyno.Result r,pin;int i,n;
        synchronized(sv){n=sv.list.size();i=index(sv);r=n==0?null:sv.list.get(i);pin=sv.pinned();}
        int m=VirtualDyno.massKg,k=VirtualDyno.kPct;float[] sheet=VirtualDyno.sheet;
        String key=sv.version+"/"+i+"/"+m+"/"+k+"/"+System.identityHashCode(sheet)+"/"+acc+"/"+Theme.current().id+"/"+com.veloster.i18n.UiText.language()+"/"+prof.redline+"/"+Telemetry.torqueUnit;
        plot(c,4,key,acc);
        String st=pulling()?t("기록 중"):now-VirtualDyno.lastWhyAt<60000&&VirtualDyno.lastWhy.length()>0?t(VirtualDyno.lastWhy):null;
        if(st!=null){round(c,WL,WT-14,WL+250,WT+12,6,pulling()?mix(RED,BG,.6f):CELL);bold(c,st,WL+10,WT+5,14,FG,Paint.Align.LEFT);}
    }
    private void buildWheel(Canvas c,int acc){
        VirtualDyno.Saved sv=VirtualDyno.saved();VirtualDyno.Result r,pin;int i,n,m=VirtualDyno.massKg,k=VirtualDyno.kPct;float[] sheet=VirtualDyno.sheet;
        synchronized(sv){n=sv.list.size();i=index(sv);r=n==0?null:sv.list.get(i);pin=sv.pinned();}
        round(c,WL-46,WT-20,phone?BX-2+ex:WR+42,WB+40,8,CELL);float tt=tqTop();   // a phone: its own card beside the column (upright the two are apart)
        for(int q=0;q<=5;q++){float y=WB-(WB-WT)*q/5f;line(c,WL,y,WR,y,1,GRID);
            text(c,Telemetry.format("%.0f",tt*q/5f),WL-8,y+5,13,acc,Paint.Align.RIGHT,Typeface.DEFAULT);text(c,Telemetry.format("%.0f",PS_TOP*q/5f),WR+3,y+5,13,PSC,Paint.Align.LEFT,Typeface.DEFAULT);}   // +3: "192" ends before the column (x 548), the phone's 세로 cut
        for(int rr=1000;rr<=rpmMaxS;rr+=1000){float x=xw(rr);line(c,x,WT,x,WB,1,GRID);text(c,String.valueOf(rr/1000),x,WB+20,14,MUT,Paint.Align.CENTER,Typeface.DEFAULT);}
        text(c,"x1000 rpm",(WL+WR)/2,WB+36,12,MUT,Paint.Align.CENTER,Typeface.DEFAULT);
        text(c,tqUnit(),WL-8,WT-12,13,acc,Paint.Align.RIGHT,Typeface.DEFAULT);text(c,"PS",WR+3,WT-12,13,PSC,Paint.Align.LEFT,Typeface.DEFAULT);
        // 기준: a kept result, else the dyno sheet (thin, faint); then this result's ECU power (thin) and its wheel curves (thick)
        float[] base=pin!=null&&pin!=r?PowerCurve.smooth(pin.curve(m,k)):sheet.length>0?sheet:null;
        if(base!=null){wcurve(c,base,false,mix(PSC,BG,.55f),tt,2);wcurve(c,VirtualDyno.nm(base),true,mix(acc,BG,.55f),tt,2);}
        if(r!=null){wcurve(c,PowerCurve.smooth(r.ecuCurve()),false,mix(FG,BG,.5f),tt,1.5f);
            float[] ps=PowerCurve.smooth(r.curve(m,k));wcurve(c,VirtualDyno.nm(ps),true,acc,tt,3.5f);wcurve(c,ps,false,PSC,tt,3.5f);}
        // legend
        line(c,WL+10,WB-46,WL+34,WB-46,3.5f,PSC);text(c,t("휠"),WL+40,WB-41,13,FG,Paint.Align.LEFT,Typeface.DEFAULT);
        line(c,WL+80,WB-46,WL+104,WB-46,1.5f,mix(FG,BG,.5f));text(c,t("ECU 계산"),WL+110,WB-41,13,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
        if(base!=null){line(c,WL+200,WB-46,WL+224,WB-46,2,mix(PSC,BG,.55f));text(c,t(pin!=null&&pin!=r?"기준 결과":"기준 다이노"),WL+230,WB-41,13,MUT,Paint.Align.LEFT,Typeface.DEFAULT);}
        // right column: this result, the 기준, the settings, the buttons
        float x=BX+ex;
        round(c,x,WT-20,x+BW,WT+132,8,CELL);outline(c,x,WT-20,x+BW,WT+132,8,1,EDGE);
        if(r==null){bold(c,t("휠 다이노"),x+12,WT+2,13,acc,Paint.Align.LEFT);
            text(c,t("3단 풀가속"),x+12,WT+40,18,FG,Paint.Align.LEFT,Typeface.DEFAULT);text(c,t("페달 90 %↑ · 2초 · 1,500 rpm↑"),x+12,WT+66,14,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
            text(c,t("평지 · 브레이크 없이"),x+12,WT+88,14,MUT,Paint.Align.LEFT,Typeface.DEFAULT);}
        else{float[] pk=r.peakPs(m,k),pt=r.peakNm(m,k);
            bold(c,(i+1)+"/"+n+"  ·  "+date(r.wall)+"  ·  "+("en".equals(com.veloster.i18n.UiText.language())?"G"+r.gear:r.gear+"단"),x+12,WT+2,13,acc,Paint.Align.LEFT);
            String a=m==0?"—":Telemetry.format("%.0f",pk[0]);text(c,a,x+12,WT+52,44,FG,Paint.Align.LEFT,num());
            text(c,m==0?"PS":"PS @"+Math.round(RpmText.step(pk[1])),x+16+width(a,44,num()),WT+52,14,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
            text(c,m==0?t("차량 무게")+" —":tqText(pt[0])+" "+tqUnit()+" @"+Math.round(RpmText.step(pt[1])),x+12,WT+78,15,FG,Paint.Align.LEFT,num());
            text(c,Math.round(r.rpm0)+"–"+Math.round(r.rpm1)+" rpm",x+12,WT+100,14,MUT,Paint.Align.LEFT,num());
            text(c,t("흡기")+" "+(Float.isNaN(r.iat)?"—":Math.round(r.iat)+" °C")+(Float.isNaN(r.amb)?"":"  ·  "+t("외기")+" "+Math.round(r.amb)+" °C"),x+12,WT+122,13,MUT,Paint.Align.LEFT,Typeface.DEFAULT);}
        round(c,x,WT+140,x+BW,WT+252,8,CELL);outline(c,x,WT+140,x+BW,WT+252,8,1,EDGE);
        float bp=base==null?0:PowerCurve.peak(base)[0];
        bold(c,t(pin!=null&&pin!=r?"기준 결과":"기준 다이노"),x+12,WT+162,13,acc,Paint.Align.LEFT);
        if(bp<=0)text(c,t("폰 → 다이노 → 기준 입력"),x+12,WT+196,14,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
        else{float[] bk=PowerCurve.peak(base);text(c,Telemetry.format("%.0f",bp)+" PS @"+Math.round(RpmText.step(bk[1])),x+12,WT+194,20,FG,Paint.Align.LEFT,num());
            if(r!=null&&m>0){float d=r.peakPs(m,k)[0]/bp-1;bold(c,(d>=0?"+":"")+Telemetry.format("%.1f",d*100)+" %",x+BW-12,WT+162,14,d>=0?GRN:FG,Paint.Align.RIGHT);}
            int mk=pin!=null&&pin!=r||r==null?-1:VirtualDyno.matchK(r,sheet,m);
            if(mk>0&&mk!=k)text(c,t("맞추면 보정")+" "+mk+" %",x+12,WT+220,13,MUT,Paint.Align.LEFT,Typeface.DEFAULT);}
        text(c,VirtualDyno.massText()+" kg · "+t("보정")+" "+k+" %",x+12,WT+244,13,MUT,Paint.Align.LEFT,Typeface.DEFAULT);
        String[] lab={"◀","▶",r!=null&&pin==r?t("기준 해제"):t("기준으로")};
        for(int q=0;q<3;q++){float l=q==0?x:q==1?x+56:x+112,rr=q==0?x+50:q==1?x+106:x+BW;boolean dim=r==null;
            round(c,l,BY0,rr,BY0+BH2,6,dim?CELL:mix(acc,BG,.7f));outline(c,l,BY0,rr,BY0+BH2,6,1,dim?EDGE:acc);bold(c,lab[q],(l+rr)/2,BY0+26,15,dim?MUT:FG,Paint.Align.CENTER);}
    }
    private static String date(long wall){java.util.Calendar cal=java.util.Calendar.getInstance();cal.setTimeInMillis(wall);
        return String.format(java.util.Locale.US,"%02d-%02d",cal.get(java.util.Calendar.MONTH)+1,cal.get(java.util.Calendar.DAY_OF_MONTH));}
    private void wcurve(Canvas c,float[] a,boolean torque,int col,float tt,float w){
        Path pa=new Path();boolean on=false;
        for(int q=0;q<PowerCurve.N;q++){if(a[q]<=0){on=false;continue;}float rr=PowerCurve.rpmOf(q);if(rr>rpmMaxS)break;
            float x=xw(rr),y=torque?WB-clamp(tqDisp(a[q])/tt,0,1.02f)*(WB-WT):WB-clamp(a[q]/PS_TOP,0,1.02f)*(WB-WT);
            if(!on){pa.moveTo(x,y);on=true;}else pa.lineTo(x,y);}
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setColor(col(col));c.drawPath(pa,p);p.setStyle(Paint.Style.FILL);
    }
}
