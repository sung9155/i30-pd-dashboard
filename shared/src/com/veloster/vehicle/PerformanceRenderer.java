package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Paint;

/**
 * 퍼포먼스 (owner 2026-12-23, the plain one of three drafts): one upper card with an RPM bar as wide as the screen, the speed, the gear and
 * its step dots, the pedals and the G circle; under it the temperatures (7DCT: intake, coolant and both clutches; 6MT: intake,
 * coolant and the clutch pedal) and the lap timer (LapTimer). Only received samples are drawn; missing ones show a dash.
 * 폰 세로 (port): the upper card becomes two, the lower ones as wide as the phone under them (Pages.ownPort places the four).
 */
public final class PerformanceRenderer extends PlateKit {
    /** The lap card (VehicleDash hit-tests it): bottom row, right. */
    public static final float LAP_L=380,LAP_T=339,LAP_R=788,LAP_B=468;
    private final LapTimer idle=new LapTimer();private LapTimer lap=idle;
    /** timer null (previews, the phone): an idle one, without the words that say to tap it. */
    public void draw(Canvas c,Telemetry.Sample[] samples,LapTimer timer,long time,VehicleProfile profile){lap=timer==null?idle:timer;frame(c,samples,null,null,profile,time,null);}
    private boolean mt(){return prof.trans==VehicleProfile.Trans.MT;}

    @Override protected void ground(Canvas c){
        rect(c,0,52,800+w(),port?2000:480,bg);
        if(port)portGround(c);else{topGround(c);plate(c,12,339,372+.45f*w(),468);plate(c,LAP_L+.45f*w(),LAP_T,LAP_R+w(),LAP_B);}
        lower(c,true);lapGround(c);c.restore();
    }
    @Override protected void live(Canvas c){
        if(port)portLive(c);else topLive(c);
        lower(c,false);lapLive(c);c.restore();
    }
    /** The temperatures, then the canvas left at the lap card's place (the caller restores it): 폰 세로 has both at 776 wide, one under the other. */
    private void lower(Canvas c,boolean still){
        float m=more(),y=.75f*m;c.save();if(port){c.translate(12-12*ZT,PT+y+.05f*m-349*ZT);c.scale(ZT,ZT);}if(still)tempsGround(c);else tempsLive(c);c.restore();
        c.save();if(port){c.translate(12-LAP_L*ZL,PL+y+.175f*m-LAP_T*ZL);c.scale(ZL,ZL);}else c.translate(.45f*w(),0);
    }
    /** 폰 가로: the car px the cards are wider together (0 in the car). */
    private static float w(){return port?0:ex;}
    private void tempsGround(Canvas c){
        float y=port?375:365;   // 폰 세로: a lower card, the names 10 nearer their numbers
        float u=w();if(mt()){name(c,"클러치 페달",252+.3f*u,y,14+.01f*u,acc,LEFT);rr(c,252+.3f*u,442,350+.45f*u,448,3,trk);}
        for(int i=0;i<temps();i++){float x=28+step()*i;if(port)fitText(c,t(TN[i]),x,y,14+.01f*u,step()-8,acc,LEFT,BOLD);else name(c,TN[i],x,y,14+.01f*u,acc,LEFT);tempGround(c,i,x,x+step()-14);}
    }
    private void lapGround(Canvas c){
        float u=w();name(c,"랩 타이머",394,365,14+.01f*u,acc,LEFT);rect(c,611+.3f*u,353,612+.3f*u,455,line);for(int i=0;i<3;i++)name(c,LN[i],627+.3f*u,378+35*i,14+.01f*u,mut,LEFT);
    }
    private void tempsLive(Canvas c){
        float u=w(),z=40+.03f*u;if(mt()){float k=v(Telemetry.CLUTCH);val(c,Float.isNaN(k)?"—":t(k>0?"밟음":"뗌"),252+.3f*u,424,37+.03f*u,Float.isNaN(k)?mut:k>0?acc:fg,LEFT);if(k>0)rr(c,252+.3f*u,442,350+.45f*u,448,3,acc);}
        for(int i=0;i<temps();i++){float x=28+step()*i,q=v(TS[i]);String n=fmt("%.0f",q);val(c,n,x,424,z,warn(TS[i],q,fg),LEFT);if(!Float.isNaN(q))deg(c,n,x,424,z);tempLive(c,i,q,x,x+step()-14);}
    }

    // ---- the car's upper card ----
    private void topGround(Canvas c){
        lay();plate(c,12,64,788+w(),331);rpmGround(c,28,112,772+w(),154,6,20+.02f*w());
        text(c,"km/h",sx+8,312,18,mut,LEFT,REG);
        gearGround(c,gl,177,gr,312);for(int g=1;g<=prof.topGear;g++)dot(c,gr+16,stepY(g),3,mix(mut,face,.45f));
        if(prof.topGear>0){text(c,NumText.str((char)('0'+prof.topGear)),gr+16,188,14,mut,MID,scale());text(c,"1",gr+16,311,14,mut,MID,scale());}   // an IVT: no scale
        for(int i=0;i<2;i++){float y=177+75*i;name(c,PN[i],pl,y+11,14+.01f*w(),acc,LEFT);text(c,PU[i],pr-19,y+44,13,mut,LEFT,REG);rr(c,pl,y+52,pr,y+60,4,trk);}
        gGround(c,gx,gy,gz);text(c,"G",nx+16,312,14,mut,RIGHT,REG);
    }
    /** The upper card's places: the speed's right end, the gear's box, the pedals' bars, the G circle and its number's right end; a wide phone (150 px more
     *  than the car) has the number beside a larger circle. */
    private float sx,gl,gr,pl,pr,gx,gy,gz,nx,gn;
    private void lay(){
        float u=w();sx=344+.1f*u;gl=412+.12f*u;gr=510+.25f*u;pl=gr+36;pr=652+.42f*u;gx=718+.55f*u;gy=227;gz=50;nx=752+.62f*u;gn=34;
        if(u>=150){gz=62;gy=243;nx=752+u;gn=34+.04f*u;gx=(pr+nx-2.1f*gn)/2;}
    }
    private void topLive(Canvas c){
        val(c,fmt("%.0f",v(0)),113,101,38,on(v(0)),RIGHT);text(c,"rpm",119,101,14,mut,LEFT,REG);
        lay();String n=PowerBand.barsNote(prof.redline);if(n!=null)text(c,n,772+w(),101,13,mut,RIGHT,REG);   // RPM 바에 토크 농담: how far it has learned
        rpmLive(c,28,112,772+w(),154,6,20+.02f*w());
        val(c,fmt("%.0f",v(7)),sx,312,190,on(v(7)),RIGHT);
        text(c,Telemetry.shiftHint(v(Telemetry.SHIFT_HINT)),(sx+gl)/2+6,210,26,acc,MID,BOLD);   // the cluster's shift recommendation (EMS_H12)
        gearLive(c,gl,177,gr,312,126);float g=v(8);if(g>=1&&g<=prof.topGear)dot(c,gr+16,stepY((int)g),5,acc);
        for(int i=0;i<2;i++){float y=177+75*i,q=v(PS[i]);val(c,fmt(PF[i],q),pr-24,y+44,36+.03f*w(),on(q),RIGHT);cut(c,pl,pl+(pr-pl)*clamp(q/100,0,1),pl,y+52,pr,y+60,4,acc);}
        gLive(c,gx,gy,gz);val(c,g(),nx,312,gn,fg,RIGHT);
    }
    private float stepY(int g){return 291-91*(g-1)/(prof.topGear-1f);}

    // ---- 폰 세로, 800 wide from under the header down: the two cards at PY, the temperatures at PT, the lap timer at PL (ZT, ZL times the car's) ----
    private static final float PY=46,PT=858,PL=1126,ZT=776/360f,ZL=776/(LAP_R-LAP_L);
    /** The body's height past a 16:9 phone's (H): .35 of it to the speed and the gear, .4 to the pedals and G, the rest to the two cards under them. */
    private static float more(){return port?Math.max(0,H-1325):0;}
    private void portGround(Canvas c){
        float m=more(),a=.35f*m,b=.4f*m,n=.22f*b,k=Math.min(1,m/350);
        c.save();c.translate(0,PY);
        plate(c,12,12,788,488+a);rpmGround(c,36,102,764,174+a/4,10,38+8*k);text(c,"km/h",596,474+a,30,mut,RIGHT,REG);
        gearGround(c,622,212+a/4,764,436+a);if(prof.topGear>0){firm(c,"1",624,474+a,28,mut,LEFT);firm(c,NumText.str((char)('0'+prof.topGear)),762,474+a,28,mut,RIGHT);}
        for(int g=1;g<=prof.topGear;g++)dot(c,stepX(g),464+a,4,mix(mut,face,.45f));
        plate(c,12,500+a,788,800+a+b);
        for(int i=0;i<2;i++){float y=527+a+(134+b/2)*i;firm(c,t(PN[i]),36,y+20,28,acc,LEFT);text(c,PU[i],372,y+84+n,28,mut,LEFT,REG);rr(c,36,y+98+1.3f*n,424,y+112+1.3f*n+6*k,7,trk);}
        gGround(c,626-6*k,618+a+.42f*b,98+50*k);text(c,"G",704,780+a+b,28,mut,LEFT,REG);
        c.restore();float y=PT+a+b;plate(c,12,y,788,y+119*ZT+.1f*m);y=PL+a+b+.1f*m;plate(c,12,y,788,y+129*ZL+.15f*m);
    }
    private void portLive(Canvas c){
        float m=more(),a=.35f*m,b=.4f*m,n=.22f*b,k=Math.min(1,m/350);
        c.save();c.translate(0,PY);
        val(c,fmt("%.0f",v(0)),198,82,74,on(v(0)),RIGHT);text(c,"rpm",208,82,28,mut,LEFT,REG);rpmLive(c,36,102,764,174+a/4,10,38+8*k);
        val(c,fmt("%.0f",v(7)),596,436+.75f*a,316+34*k,on(v(7)),RIGHT);text(c,Telemetry.shiftHint(v(Telemetry.SHIFT_HINT)),693,206+a/4,32,acc,MID,BOLD);
        gearLive(c,622,212+a/4,764,436+a,190+30*k);float g=v(8);if(g>=1&&g<=prof.topGear)dot(c,stepX((int)g),464+a,7.5f,acc);
        for(int i=0;i<2;i++){float y=527+a+(134+b/2)*i,q=v(PS[i]);val(c,fmt(PF[i],q),362,y+84+n,78+30*k,on(q),RIGHT);cut(c,36,36+388*clamp(q/100,0,1),36,y+98+1.3f*n,424,y+112+1.3f*n+6*k,7,acc);}
        gLive(c,626-6*k,618+a+.42f*b,98+50*k);val(c,g(),694,780+a+b,64+12*k,fg,RIGHT);
        if(shiftNow()&&(now/100)%2==0)outline(c,8,8,792,492+a,Look.R_CARD+4,4,zone);   // the page edge's shift blink (PitRenderer.drawBody), round this card
        c.restore();
    }
    private float stepX(int g){return 651+84*(g-1)/(prof.topGear-1f);}

    // ---- parts ----
    private static final String[] PN={"스로틀","브레이크"},PU={"%","bar"},PF={"%.0f","%.1f"},LN={"지난 랩","최고 랩","최고 대비"},TN={"흡기","냉각수","클러치 홀수","클러치 짝수"};
    private static final int[] PS={Telemetry.THROTTLE_POS,10},TS={Telemetry.INTAKE,2,Telemetry.CLUTCH_ODD,Telemetry.CLUTCH_EVEN};
    private static final float[] TLO={-20,40,40,40},THI={100,130,200,200};
    private int temps(){return mt()?2:4;}
    private float step(){return mt()?112+.15f*w():84+.1125f*w();}
    private float at(float rpm,float l,float rr){return l+(rr-l)*clamp(rpm/prof.maxRpm,0,1);}
    // The RPM bar. Still: the track over the whole scale, the redline and the figures. Live: 토크 농담 and the cold limit laid on that track, then the lit part.
    private void rpmGround(Canvas c,float l,float t,float rr,float b,float rad,float num){
        sh=null;match=false;cold=0;rr(c,l,t,rr,b,rad,trk);cut(c,at(prof.redline,l,rr),rr,l,t,rr,b,rad,mix(zone,trk,.38f));marks(c,rr,false,l,t,rr,b,num);
    }
    private boolean match;private int cold;   // 6MT, clutch in: the blip is on a lower gear's rpm; the cold limit (0: none)
    /** RPM 바에 토크 농담 (null: off) as this bar takes it: on the track and the accent of the plain bar, each bin the mean of the five round it and
     *  run into the next, the lit part never under .58 of the accent. What is not learned yet leaves no hole, and no edge behind a figure
     *  (the car, 12-24: a darker track, bins as they were). Made again when the shade, the colours or the place change. */
    private PowerCurve.Shade sh,of,made;private LinearGradient on,off;private int key;
    private void shade(PowerCurve.Shade s,float l,float rr){
        if(s==null){sh=null;return;}
        int k=((acc*31+trk)*31+(int)l)*31+(int)(prof.maxRpm+prof.redline);
        if(s!=of||k!=key){of=s;key=k;made=new PowerCurve.Shade();int n=Math.min(PowerCurve.N,(int)((prof.redline-PowerCurve.LO)/PowerCurve.STEP));int[] a=new int[n],z=new int[n];float[] x=new float[n];
            for(int i=0;i<n;i++){int m=0;for(int j=Math.max(0,i-2);j<Math.min(n,i+3);j++,m++){made.lit[i]+=1-.6f*(1-s.lit[j]);made.tint[i]+=s.tint[j];}
                made.lit[i]/=m;made.tint[i]/=m;float q=PowerCurve.rpmOf(i);x[i]=q/prof.maxRpm;a[i]=PowerBand.lit(made,q,acc,trk);z[i]=PowerBand.unlit(made,q,trk,acc);}
            on=new LinearGradient(l,0,rr,0,a,x,Shader.TileMode.CLAMP);off=new LinearGradient(l,0,rr,0,z,x,Shader.TileMode.CLAMP);}
        sh=made;
    }
    /** A figure's ink at q rpm: on the lit part by its colour there (under the cold limit's veil too), else light. */
    private int ink(float q,boolean lit){
        boolean hot=q>=prof.redline&&!(match&&lit),veil=cold>0&&q>=cold;
        if(!lit)return hot||veil?0xffffffff:sh!=null?fg:soft;
        int g=hot?zone:match?GRN:sh==null?acc:PowerBand.lit(sh,Math.max(q,PowerCurve.rpmOf(0)),acc,trk);   // under the first bin (the 1): its colour, as the gradient
        return veil?inkOn(mix(ColdRpm.AMBER,g,.35f)):hot?onZone():inkOn(g);
    }
    /** The scale inside the bar, up to x: a gap at each 500 rpm (the half ones short) and the thousands, each left of its gap. */
    private void marks(Canvas c,float x,boolean lit,float l,float t,float rr,float b,float num){
        for(int i=1;i*500<prof.maxRpm;i++){float q=at(i*500,l,rr),w=i%2==0?1:.5f;if(q-w>x)break;rect(c,q-w,w==1?t:b-(b-t)*.3f,q+w,b,face);}
        for(int k=1;k*1000<=prof.maxRpm;k++){if(digit(k,l,rr,num)-num*.7f>x)break;digit(c,k,ink(k*1000-num*.65f/(rr-l)*prof.maxRpm,lit),l,t,rr,b,num);}
    }
    /** Thousand k's right edge, and its figure there. */
    private float digit(int k,float l,float rr,float num){return at(k*1000,l,rr)-num*.35f;}
    private void digit(Canvas c,int k,int ink,float l,float t,float rr,float b,float num){firm=true;text(c,NumText.str((char)('0'+k)),digit(k,l,rr,num),(t+b)/2+num*.35f,num,ink,RIGHT,scale());firm=false;}
    private void rpmLive(Canvas c,float l,float t,float rr,float b,float rad,float num){
        float rpm=v(0),x=at(rpm,l,rr),xr=at(prof.redline,l,rr);cold=ColdRpm.shown;float xc=cold>0?at(cold,l,rr):rr;
        match=RevMatch.matched(s,prof)>0;shade(match?null:PowerBand.active(prof.redline),l,rr);
        if(sh!=null){p.setShader(off);cut(c,l,xr,l,t,rr,b,rad,0xffffffff);p.setShader(null);}
        cut(c,xc,rr,l,t,rr,b,rad,ColdRpm.TINT);if(sh!=null||cold>0)marks(c,rr,false,l,t,rr,b,num);
        if(rpm>0){
            if(sh!=null)p.setShader(on);cut(c,l,match?x:Math.min(x,xr),l,t,rr,b,rad,sh!=null?0xffffffff:match?GRN:acc);p.setShader(null);
            if(!match)cut(c,xr,x,l,t,rr,b,rad,zone);cut(c,xc,x,l,t,rr,b,rad,ColdRpm.TINT);
            c.save();c.clipRect(l,t,x,b);marks(c,x,true,l,t,rr,b,num);c.restore();
            float q=digit((int)Math.ceil(rpm/1000),l,rr,num),h=x>q-num*.7f-3&&x<q+3?num*.35f+3:0;   // over a figure the needle leaves it free
            rect(c,x-1.5f,t-3,x+1.5f,(t+b)/2-h,fg);rect(c,x-1.5f,(t+b)/2+h,x+1.5f,b+3,fg);}
        if(cold>0)rect(c,xc-1.5f,t-4,xc+1.5f,b+4,ColdRpm.AMBER);
    }
    private void gearGround(Canvas c,float l,float t,float rr,float b){rr(c,l,t,rr,b,Look.R_CARD,mix(dim,face,.45f));}
    private void gearLive(Canvas c,float l,float t,float rr,float b,float size){
        String g=gear();boolean on=!"—".equals(g),rev="R".equals(g),m=manualGate(g);if(on)rr(c,l,t,rr,b,Look.R_CARD,rev?zone:acc);
        int ink=!on?mut:rev?onZone():onAcc();char k=g.charAt(m?1:0);float z=size*(!on?.5f:k>='0'&&k<='9'?1:.8f);   // letters are wider than digits
        firm=true;text(c,m?NumText.str(k):g,(l+rr)/2,(t+b)/2+z*.355f,z,ink,MID,REG);firm=false;   // on the bright face a thin stroke looks thinner still
        if(m)text(c,"M",l+size*.08f,t+size*.155f,size*.15f,ink,LEFT,BOLD);   // the DCT's manual gate: the gear as large as in D, a small M over it
    }
    /** A temperature's bar: a mark where its warnings start (Tiles.level), and from there on in their colours. */
    private float from(int i,int level,float x,float xx){int v=(int)THI[i];while(v>TLO[i]&&Tiles.level(TS[i],v-1)>=level)v--;return Tiles.level(TS[i],v)>=level?x+(xx-x)*(v-TLO[i])/(THI[i]-TLO[i]):xx;}
    private void tempGround(Canvas c,int i,float x,float xx){
        rr(c,x,442,xx,448,3,trk);for(int k=1;k<=2;k++){float q=from(i,k,x,xx);if(q<xx)rect(c,q-1,442,q+1,448,k==1?AMB:red);}
    }
    private void tempLive(Canvas c,int i,float q,float x,float xx){
        float e=x+(xx-x)*clamp((q-TLO[i])/(THI[i]-TLO[i]),0,1);if(Tiles.level(TS[i],q)==0){cut(c,x,e,x,442,xx,448,3,acc);return;}
        float a=from(i,1,x,xx),r=from(i,2,x,xx);cut(c,x,a,x,442,xx,448,3,acc);cut(c,a,Math.min(e,r),x,442,xx,448,3,AMB);cut(c,r,e,x,442,xx,448,3,red);
    }
    private static final float G_EDGE=1.2f;
    /** 0.4 and 0.8 G rings, the rim at 1.2 G. */
    private void gGround(Canvas c,float x,float y,float rad){
        dot(c,x,y,rad,mix(bg,face,.6f));int k=mix(mut,face,.42f);
        ring(c,x,y,rad/3,1,k);ring(c,x,y,rad*2/3,1,k);line(c,x-rad,y,x+rad,y,1,k);line(c,x,y-rad,x,y+rad,1,k);ring(c,x,y,rad,2.5f,mix(acc,face,.62f));
    }
    private void gLive(Canvas c,float x,float y,float rad){
        float gx=v(11),gy=v(12);if(Float.isNaN(gx)||Float.isNaN(gy))return;
        float f=Telemetry.pinG(gx,gy,G_EDGE)/G_EDGE*rad;   // braking (-) up, as the body is thrown; pinned to the rim
        dot(c,x+gx*f,y+gy*f,Math.max(8,rad*.125f),acc);dot(c,x+gx*f,y+gy*f,Math.max(5.5f,rad*.085f),fg);
    }
    private String g(){float x=v(11),y=v(12);return fmt("%.2f",(float)Math.sqrt(x*x+y*y));}
    /** The current lap large, with its number and what a tap / hold does; the last, the best and the difference to it. */
    private void lapLive(Canvas c){
        int q=lap.state();boolean stop=q==LapTimer.STOPPED;long d=lap.delta();boolean none=d==Long.MIN_VALUE;
        float u=w(),x=774+.55f*u,z=23+.015f*u;if(q!=LapTimer.IDLE)text(c,Fmt.f(t("%d랩"),lap.laps+1),597+.3f*u,365,16,acc,RIGHT,BOLD);
        val(c,LapTimer.format(lap.current(now)),394,421+.04f*u,49+.06f*u,q==LapTimer.IDLE?mut:stop?AMB:fg,LEFT);
        if(lap!=idle)text(c,t(q==LapTimer.RUNNING?"탭: 다음 랩 · 길게: 정지":stop?"탭: 계속 · 길게: 초기화":"탭: 시작"),395,450,13,stop?AMB:mut,LEFT,REG);
        val(c,LapTimer.format(lap.last),x,378,z,fg,RIGHT);val(c,LapTimer.format(lap.best),x,413,z,lap.best<0?fg:YEL,RIGHT);
        val(c,none?"—":LapTimer.formatDelta(d),x,448,z,none?fg:d<0?GRN:zone,RIGHT);
    }
}
