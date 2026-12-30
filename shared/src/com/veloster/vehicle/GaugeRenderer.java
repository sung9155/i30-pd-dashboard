package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

/**
 * 게이지 (owner 2026-12-23, the draft that keeps the arrangement): six or twelve cards below the shared navigation, each slot's value and
 * look as saved (GaugeLayout). 원형 shows where the value stands on its scale, 막대 how far it fills it, 숫자 its last minute (what
 * Telemetry.history holds already). Whatever the looks, the names are on one line and the numbers on another. A number is the
 * sample as it came, only needles and bars glide (Glide). The part of a scale that warns (Tiles.level; the rpm's redline) is
 * always faintly there. The phone's 게이지 page draws the same card (PhoneCards).
 */
public final class GaugeRenderer extends PlateKit {
    /** One card on the phone's grid. */
    static final float CARD_W=252,CARD_H=190;
    /** The 보기 (grid) button's top and bottom, 40 tall: VehicleDash taps it. */
    public static final float GRID_T=53,GRID_B=93;
    private static final int MAX=24;   // Pages.MAX_GAUGES
    private GaugeLayout layout;private boolean dense;
    static float min(int i,String u){return i==Telemetry.GRADE||i==Telemetry.BAT_CURRENT?-max(i,u):i==Telemetry.BAT_TEMP?-20:"G".equals(u)?-2:i==Telemetry.CAT_TEMP||i==Telemetry.DPF_TEMP||i==Telemetry.EGT_CAT?0:"°C".equals(u)?-40:i==Telemetry.STEERING?-540:i==Telemetry.SPARK?-20:i==Telemetry.STEER_TORQUE?-5:i==Telemetry.YAW?-50:i==Telemetry.SHIFT_HINT?-7:0;}
    static float max(int i,String u){
        if(i>=Telemetry.TCS&&i<=Telemetry.ABS)return 1;
        if(i==Telemetry.ELSD)return 6553.5f;if(i==Telemetry.GRADE)return Telemetry.gradeUnit==1?Tiles.GRADE_SPAN_DEG:Tiles.GRADE_SPAN;
        if(i==Telemetry.BAT_VOLTAGE)return 18;if(i==Telemetry.BAT_CURRENT)return Tiles.BAT_SPAN;if(i==Telemetry.BAT_TEMP)return 60;if(i==Telemetry.STEERING_SPEED)return 1020;
        if(i==Telemetry.DPF_TEMP||i==Telemetry.EGT_CAT)return Tiles.EGT_SPAN;if(i==Telemetry.DPF_SOOT)return Tiles.SOOT_SPAN;if(i==Telemetry.DPF_DP)return Tiles.DPF_DP_SPAN;   // the diesel's, as its tile bars
        if(i==Telemetry.DPF_SINCE_KM||i==Telemetry.DPF_AVG_KM)return 1000;if(i==Telemetry.YAW)return 50;if(i==Telemetry.SHIFT_HINT)return 7;if(i==Telemetry.ODOMETER)return 999999;   // before the units and the lamps (0 / 1, from DOOR_DRIVER on) below
        if("psi".equals(u))return 60;
        if("rpm".equals(u))return 8000;if("km/h".equals(u))return 300;if("%".equals(u))return 100;
        if(i==Telemetry.CLUTCH_ODD||i==Telemetry.CLUTCH_EVEN)return 250;if(i==Telemetry.CAT_TEMP)return 1000;if("°C".equals(u))return 160;if("G".equals(u))return 2;if("PS".equals(u)||"hp".equals(u))return 350;
        if(i==Telemetry.TORQUE)return Telemetry.displayValue(i,500);if(i!=Telemetry.STEER_TORQUE&&("Nm".equals(u)||"N·m".equals(u)))return 500;if("kPa".equals(u))return 250;
        if("bar".equals(u))return i==10?100:2.5f;if(i==Telemetry.STEERING)return 540;
        if(i==Telemetry.RANGE)return 800;if(i==Telemetry.SPARK)return 50;if(i==Telemetry.STEER_TORQUE)return 5;if(i==Telemetry.BRAKE_SWITCH||i>=Telemetry.DOOR_DRIVER)return i==Telemetry.WIPER?2:1;if("L/h".equals(u))return 40;if("km/L".equals(u))return 30;
        return i==8?CarSense.all(VehicleProfile.Trans.AT,8)?8:7:100;   // gear: the 7DCT has 7 forward gears
    }
    private static String axis(float value){return Fmt.f(value==(int)value?"%.0f":"%.1f",value);}
    public void draw(Canvas c,Telemetry data,long now,GaugeLayout l){
        CarEngine.CarState st=CarEngine.fresh(now)?CarEngine.state:null;Telemetry.Sample[] samples=st!=null?st.samples.clone():data.snapshot(now);Glide.rpm(samples,st!=null?st.at:now,now);   // the tick's snapshot (a copy: Glide changes the rpm)
        layout=l;dense=l.dense();frame(c,samples,data,null,st!=null?st.profile:data.profile(),now,null);
    }
    int stillKey(GaugeLayout l,VehicleProfile v){
        int k=((stillKey(v)*31+(l.dense()?1:0))*31+Telemetry.torqueUnit)*31+Telemetry.gradeUnit;
        for(int i=0;i<l.count();i++)k=((k*31+l.signal(i))*31+l.style(i))*31+Telemetry.name(l.signal(i)).hashCode();
        return k;
    }
    @Override protected void ground(Canvas c){
        rect(c,0,52,800,480,bg);
        text(c,t("게이지를 길게 눌러 항목 · 모양 · 위치 편집"),24,79,14,mut,LEFT,REG);
        rr(c,650,GRID_T,788,GRID_B,(GRID_B-GRID_T)/2,dim);text(c,t(dense?"3 × 2 보기":"4 × 3 보기"),719,79,15,acc,MID,BOLD);
        for(int i=0;i<layout.count();i++){float l=layout.left(i),t=layout.top(i),rr=l+layout.width();plate(c,l,t,rr,t+layout.height());still(c,layout.signal(i),layout.style(i),l,t,rr);}
    }
    @Override protected void live(Canvas c){for(int i=0;i<layout.count();i++){float l=layout.left(i),t=layout.top(i);moving(c,i,layout.signal(i),layout.style(i),l,t,l+layout.width());}}
    /** The phone's cards (PhoneCards): a frame's samples, then card() for each place i, w x h (CARD_W x CARD_H at least) at the canvas's origin. */
    @Override protected void ink(){super.ink();if(dusky)dusk();}
    void begin(Telemetry.Sample[] samples,Telemetry data,long time,VehicleProfile v){s=samples;model=data;now=time;if(v!=null)prof=v;dense=false;ink();}
    void card(Canvas c,int i,int signal,int style,float w,float h){float t=(h-CARD_H)/2;plate(c,0,0,w,h);still(c,signal,style,0,t,w);moving(c,i,signal,style,0,t,w);}

    // ---- a slot's reading: the number's text, and where the needle stands on the scale (f; f0 its zero: the middle for ± values) ----
    private int sig;private String unit,value;private float mn,mx,f,f0,shown;private boolean ok,named;
    private void read(int i){
        Telemetry.Sample x=i<s.length?s[i]:null;sig=i;unit=Telemetry.UNITS[i];mn=min(i,unit);mx=max(i,unit);f0=mn==-mx?.5f:0;named=Telemetry.label(i,0)!=null;
        ok=x!=null&&x.valid&&!Float.isNaN(x.value)&&!Float.isInfinite(x.value);
        if(!ok){value="—";f=0;shown=Float.NaN;return;}
        shown=Telemetry.displayValue(i,x.value);String n=named?Telemetry.label(i,x.value):null;
        value=n!=null?n:i==Telemetry.GRADE||i==Telemetry.BAT_SOC||i==Telemetry.BAT_CURRENT||i==Telemetry.BAT_TEMP?Tiles.text(i,shown):Telemetry.format(form(),i==0?RpmText.step(shown):shown);
        f=clamp((Glide.bar(i,shown)-mn)/(mx-mn),0,1);   // PitRenderer.draw ran Glide.bars
    }
    private String form(){return "rpm".equals(unit)||"km/h".equals(unit)||"km".equals(unit)?"%.0f":"G".equals(unit)?"%+.2f":sig==Telemetry.STEERING?"%+.1f":"%.1f";}
    /** The number's size and the width of the value's longest one, so the digits, the unit and the size stay put as it changes. */
    private final float[] nw=new float[MAX],ns=new float[MAX];private final int[] nk=new int[MAX];
    private void size(int i,float size,float room){
        int k=(((((sig+1)*2+(dense?1:0))*31+Telemetry.torqueUnit)*31+Telemetry.gradeUnit)*31+Math.round(room))*31+System.identityHashCode(Typeface.DEFAULT);if(k==nk[i])return;
        float w=Math.max(wide(Telemetry.format(form(),mx),size),wide(Telemetry.format(form(),mn),size));
        ns[i]=w>room?size*room/w:size;nw[i]=Math.min(w,room);nk[i]=k;
    }
    /** A scale's end or middle; the rpm's in thousands, one that would need rounding (1.25) and the odometer's six digits left out. */
    private String mark(float v){return "rpm".equals(unit)?axis(v/1000):v>99999||Math.abs(v*10-Math.round(v*10))>.01f?"":axis(v);}
    /** The value's name; the few too long for the card in this language by a shorter one. */
    private String title(float w){
        String n=t(Telemetry.name(sig));if(width(n,13,BOLD)<=w)return n;
        return t(sig==Telemetry.CLUTCH_ODD?"클러치 홀수":sig==Telemetry.CLUTCH_EVEN?"클러치 짝수":sig==Telemetry.DPF_AVG_KM?"DPF 재생 간격":sig==Telemetry.EGT_CAT?"촉매 전 배기 온도":Telemetry.name(sig));
    }

    // ---- a card: the dial's, the bar's or the trend's place over the number ----
    private void still(Canvas c,int signal,int style,float l,float t,float rr){
        read(signal);boolean d=dense;float cx=(l+rr)/2,m=d?14:20,w=rr-l-2*m;String n=title(w);
        if(d&&Telemetry.peak(sig)!=null)text(c,n,l+m,t+21,14,acc,LEFT,BOLD);   // 4 × 3: the peak beside it
        else fitText(c,n,cx,t+(d?21:26),d?14:15,w,acc,MID,BOLD);
        if(named||style==2)return;
        int minor=mix(mut,face,.55f);float z=d?13:14;
        if(style==0){float y=t+(d?75:119),R=d?42:75,h=d?8:13;
            track(c,true,cx-R,y,cx+R,h,0);
            for(int k=0;k<=8;k++){boolean mj=k%4==0;tick(c,cx,y,R-h/2-3,R-h/2-3-(mj?d?7:10:d?4:6),270+22.5f*k,mj?2:1.5f,mj?soft:minor);}
            text(c,mark(mn),cx-R-h/2-4,y,z,mut,RIGHT,scale());text(c,mark(mx),cx+R+h/2+4,y,z,mut,LEFT,scale());if(!d&&f0==0)text(c,mark((mn+mx)/2),cx,y-R+h/2+31,z,mut,MID,scale());
        }else{float y=t+(d?38:58),h=d?14:24,q=y+h+(d?23:28);
            track(c,false,l+m,y,rr-m,h,d?4:6);
            for(int k=0;k<=8;k++){float x=l+m+1+(w-2)*k/8;boolean mj=k%4==0;rect(c,x-(mj?1:.75f),y+h+5,x+(mj?1:.75f),y+h+(mj?d?10:13:d?8:10),mj?soft:minor);}
            text(c,mark(mn),l+m,q,z,mut,LEFT,scale());text(c,mark(mx),rr-m,q,z,mut,RIGHT,scale());if(!d)text(c,mark((mn+mx)/2),cx,q,z,mut,MID,scale());
        }
    }
    private void moving(Canvas c,int i,int signal,int style,float l,float t,float rr){
        read(signal);boolean d=dense;float cx=(l+rr)/2,m=d?14:20;int ink=warn(sig,shown,fg);
        if(named){fitText(c,t(value),cx,t+(d?82:120),d?44:64,rr-l-28,ink,MID,REG);return;}
        Telemetry.Peak pk=Telemetry.peak(sig);String pt=pk==null?null:pk.text(false,true);float pf=pt==null?Float.NaN:clamp((Telemetry.displayValue(sig,pk.value)-mn)/(mx-mn),0,1);   // power, torque: this drive's peak
        if(style==0)dial(c,cx,t+(d?75:119),d?42:75,d?8:13,d?18:51,d?3:4,pf);
        else if(style==1)bar(c,l+m,t+(d?38:58),rr-m,d?14:24,d?4:6,pf);
        else spark(c,i,l+m,t+(d?36:pt!=null?58:48),rr-m,t+(d?66:112));
        if(pt!=null){if(d)fitText(c,pt,rr-m,t+21,14,rr-l-2*m-width(title(rr-l-2*m),14,BOLD)-8,YEL,RIGHT,REG);else text(c,pt,cx,style==0?t+102:t+46,14,YEL,MID,REG);}
        size(i,d?38:50,(rr-l)*(d?.64f:.60f));
        float u=d?13:15,y=t+(d?109:169),x=cx+(nw[i]-(unit.length()==0?0:6+width(unit,u,REG)))/2;
        val(c,value,x,y,ns[i],ink,RIGHT);
        if("°".equals(unit))deg(c,value,x-wide(value,ns[i]),y,ns[i]);else text(c,unit,x+6,y,u,mut,LEFT,REG);
    }
    /** The scale's warning colour at u (0..1), faint; 0 where it does not warn. */
    private int hot(float u){float q=mn+(mx-mn)*u;int l=sig==0?q>=prof.redline?2:0:Tiles.level(sig,q);return l==2?mix(sig==0?zone:red,trk,.42f):l==1?mix(AMB,trk,.42f):0;}
    /** The scale's track and its warning part: a half ring h wide standing on y, or a bar h tall from y. */
    private void track(Canvas c,boolean ring,float x0,float y,float x1,float h,float rad){
        float R=(x1-x0)/2;if(ring){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(h);p.setColor(trk);r.set(x0,y-R,x1,y+R);c.drawArc(r,180,180,false,p);}else rr(c,x0,y,x1,y+h,rad,trk);
        for(int k=0,from=0,was=0;k<=80;k++){int q=k<80?hot((k+.5f)/80):0;if(q==was)continue;   // one shape a colour
            if(was!=0){if(ring){p.setColor(was);c.drawArc(r,180+180*from/80f,180*(k-from)/80f,false,p);}else cut(c,x0+(x1-x0)*from/80,x0+(x1-x0)*k/80,x0,y,x1,y+h,rad,was);}
            from=k;was=q;}
        p.setStyle(Paint.Style.FILL);
    }
    private void dial(Canvas c,float x,float y,float R,float w,float in,float nw,float pf){
        if(!ok)return;float z=180+180*f0,a=180+180*f;
        DialArt.sweep(c,x,y,R,Math.min(z,a),Math.abs(a-z),w,warn(sig,shown,acc));   // lines: an arc that changes is a new texture on 4.2
        if(sig==0){r.set(x-R,y-R,x+R,y+R);ColdRpm.arc(c,r,180,180,mx,mx,w,2);}   // 냉간 한계
        if(!Float.isNaN(pf))tick(c,x,y,R-w/2,R+w/2+2,270+180*pf,3,YEL);
        tick(c,x,y,in,R+w/2+1,a+90,nw,fg);
    }
    private void bar(Canvas c,float x0,float y,float x1,float h,float rad,float pf){
        if(!ok)return;float x=x0+(x1-x0)*f,z=x0+(x1-x0)*f0;cut(c,Math.min(x,z),Math.max(x,z),x0,y,x1,y+h,rad,warn(sig,shown,acc));
        if(sig==0)ColdRpm.hbar(c,x0,y,x1,y+h,mx,3);
        if(!Float.isNaN(pf)){float q=x0+(x1-x0)*pf;rect(c,q-1.5f,y-2,q+1.5f,y+h+2,YEL);}
        rect(c,x-1.5f,y-3,x+1.5f,y+h+3,fg);
    }

    // ---- 숫자: the last minute ----
    static final long TREND_MS=60000;
    private static final int KEPT=(int)(TREND_MS/Telemetry.HISTORY_STEP_MS)+2;
    private static final Telemetry.Series HIST=new Telemetry.Series(KEPT);
    private final float[][] tl=new float[MAX][];private final int[] tn=new int[MAX],tk=new int[MAX];private final long[] tAt=new long[MAX];
    private void spark(Canvas c,int i,float l,float t,float rr,float b){
        int k=(sig+1)*2+(dense?1:0);
        if(tl[i]==null)tl[i]=new float[2+4*KEPT];
        if(tk[i]!=k||now-tAt[i]>=Telemetry.HISTORY_STEP_MS||now<tAt[i]){tk[i]=k;tAt[i]=now;tn[i]=trend(model,sig,now,(mx-mn)*.10f,l,t,rr,b,tl[i]);}   // the history itself has one sample a step
        if(tn[i]<0)return;
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(warn(sig,shown,mix(acc,face,.70f)));if(tn[i]>0)c.drawLines(tl[i],2,tn[i],p);p.setStyle(Paint.Style.FILL);
        dot(c,tl[i][0],tl[i][1],3.8f,fg);
    }
    /** The minute before now in the box, as line pieces in out from [2] on (how many floats; -1: nothing came), the newest sample at
     *  out[0], out[1]. Only samples that came, each at its own time: no line over a hole (an invalid one, or none for longer than the
     *  value stays on screen, Telemetry.staleMs). least: the box's height in the value's unit at least, so a steady one stays calm. */
    static int trend(Telemetry m,int sig,long now,float least,float l,float t,float rr,float b,float[] out){
        Telemetry.Series h=HIST;int n=m==null?0:m.history(sig,now,TREND_MS,h);float lo=Float.POSITIVE_INFINITY,hi=Float.NEGATIVE_INFINITY;
        for(int i=0;i<n;i++)if(h.valid[i]){float q=Telemetry.displayValue(sig,h.values[i]);lo=Math.min(lo,q);hi=Math.max(hi,q);}
        if(lo>hi)return -1;
        float pad=Math.max(0,least-(hi-lo))/2,x0=0,y0=0;lo-=pad;hi+=pad;long hole=Telemetry.staleMs(sig),was=0;boolean on=false;int k=2;
        for(int i=0;i<n;i++){
            if(!h.valid[i]){on=false;continue;}
            if(h.breakBefore[i]||h.times[i]-was>hole)on=false;
            was=h.times[i];boolean end=i+1==n||!h.valid[i+1]||h.breakBefore[i+1]||h.times[i+1]-was>hole;
            float x=rr-(now-was)*(rr-l)/TREND_MS,y=b-(b-t)*(Telemetry.displayValue(sig,h.values[i])-lo)/(hi-lo);
            if(on&&x-x0<3&&!end)continue;   // a point each 3 px, and the last before a hole
            if(on){out[k++]=x0;out[k++]=y0;out[k++]=x;out[k++]=y;}
            x0=x;y0=y;on=true;}
        out[0]=x0;out[1]=y0;return k-2;
    }
}
