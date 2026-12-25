package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;

/**
 * 쇼 (owner 2026-12-24, the larger one of two drafts): the page to look at parked. One large dial, the rpm round its rim and the boost on a ring inside it, both
 * numbers in its middle; the G circle with its trail and the speed on the left, the powerband curve with a moving dot, the power and
 * the drive mode on the right. The ground's edge glows under the faces: the accent with the boost, red with the brake, amber where a
 * turn signal is on. The accent is the one on show (the theme's, 모드 색's while that is on: owner 12-24). Peaks (yellow) are this drive's.
 * Only received samples are drawn; a missing one draws no needle.
 */
public final class ShowRenderer extends PlateKit {
    { byH=true; }
    private static final int BRAKE=0xffff4059;   // a brake light is red in every theme
    public void draw(Canvas c,Telemetry.Sample[] samples,DriveStats stats,long time,VehicleProfile profile){frame(c,samples,null,stats,profile,time,null);}
    /** The redline's scale and a peak as drawn (밤: dimmer). */
    private int rz,yel;
    @Override protected void ink(){super.ink();dusk();rz=dusk(red,.25f);yel=dusk(YEL,.25f);}
    /** The curve's torque shade (RPM 바에 토크 농담) is in the still picture: a new Shade is a new picture. */
    @Override protected int own(){return (acc*31+Float.floatToIntBits(boostTop()))*31+(PowerBand.onBars?System.identityHashCode(PowerCurve.shared().shade(prof.redline)):0);}

    // ---- the edge light, on the ground under the faces ----
    private final Shader[] side=new Shader[6];private int sideC;private float sideL,sideR,sideB;
    private long leftAt=Long.MIN_VALUE/2,rightAt=Long.MIN_VALUE/2;
    @Override protected void under(Canvas c){
        float l=-PixelCluster.extL*4,rr=800+(port?0:ex)+PixelCluster.extR*4,t=port?0:52,b=port?H:480+PixelCluster.extB*4,w=port?90:52,brake=v(10),boost=v(Telemetry.BOOST),a=0;int k=acc;rect(c,l,t,rr,b,bg);   // the page's edges: the phone's lying down (body())
        if(brake>8){k=BRAKE;a=.75f*(1-(float)Math.exp((8-brake)/12));}else if(boost>.25f)a=.55f*(1-(float)Math.exp((.25f-boost)/.6f));   // both from nothing at their threshold: no flicker there
        if(side[0]==null||k!=sideC||l!=sideL||rr!=sideR||b!=sideB){sideC=k;sideL=l;sideR=rr;sideB=b;
            side[0]=fall(0,t,0,t+w,k);side[1]=fall(0,b,0,b-w,k);side[2]=fall(l,0,l+w,0,k);side[3]=fall(rr,0,rr-w,0,k);side[4]=fall(l,0,l+90,0,AMB);side[5]=fall(rr,0,rr-90,0,AMB);}
        if(a>0){light(c,0,l,t,rr,t+w,a);light(c,1,l,b-w,rr,b,a);light(c,2,l,t,l+w,b,a);light(c,3,rr-w,t,rr,b,a);}
        if(v(Telemetry.TURN_LEFT)>0)leftAt=now;if(v(Telemetry.TURN_RIGHT)>0)rightAt=now;
        if(now/350%2==0){if(now-leftAt<900)light(c,4,l,t,l+90,b,1);if(now-rightAt<900)light(c,5,rr-90,t,rr,b,1);}
    }
    private static Shader fall(float x0,float y0,float x1,float y1,int k){return new LinearGradient(x0,y0,x1,y1,k|0xff000000,k&0xffffff,Shader.TileMode.CLAMP);}
    /** One side at strength a (the paint's alpha over a kept shader); 밤: a quarter less. */
    private void light(Canvas c,int i,float l,float t,float rr,float b,float a){p.setStyle(Paint.Style.FILL);p.setColor(Math.round((Look.night?191:255)*a)<<24|0xffffff);p.setShader(side[i]);c.drawRect(l,t,rr,b,p);p.setShader(null);}

    // ---- the dial: rpm outside, boost inside, 260 degrees from 140 ----
    /** Its middle (x 400) and the rpm ring's radius; PageCeremony's light too. */
    private static float mid(){return port?400:400+ex/2;}
    static float dialY(){return port?dialR()+(H<1450?44:92):266;}
    static float dialR(){return port?H<1450?H*.21f:344:190;}
    private float rpmDeg(float q){return 140+260*clamp(q/prof.maxRpm,0,1);}
    private float boostDeg(float q){return 140+260*clamp(BoostCluster.scale(q,boostTop()),0,1);}
    private void dialStill(Canvas c,float y,float rad,float w,float in,float iw,float size){
        float x=mid();dot(c,x,y,rad+w*.5f+2,face);arc(c,x,y,rad,140,260,w,trk);float a=rpmDeg(prof.redline);arc(c,x,y,rad,a,400-a,w,mix(rz,face,.45f));
        for(int i=0,k=Math.round(prof.maxRpm/1000);i<=k;i++){boolean h=i*1000>=prof.redline;ray(c,x,y,rad-w*.5f-9,rad-w*.5f-2,rpmDeg(i*1000),2.5f,h?rz:mut);at(c,NumText.str((char)('0'+i)),x,y,rad-w*.5f-11-size*.62f,rpmDeg(i*1000),size,h?rz:soft);}
        arc(c,x,y,in,140,260,iw,trk);ray(c,x,y,in-iw*.5f-3,in+iw*.5f+3,boostDeg(0),2,mut);
    }
    private void dialLive(Canvas c,float y,float rad,float w,float in,float iw){
        float q=v(0),b=Glide.bar(Telemetry.BOOST,v(Telemetry.BOOST)),top=st==null?Float.NaN:st.maxBoost,cold=ColdRpm.at(prof.maxRpm);
        if(!Float.isNaN(q)){DialArt.sweep(c,mid(),y,rad,140,rpmDeg(q)-140,w,q>=prof.redline?red:acc);hand(c,y,rad,w,rpmDeg(q),5,fg);}
        if(!Float.isNaN(cold))hand(c,y,rad,w,140+260*cold,5,ColdRpm.AMBER);
        if(!Float.isNaN(b)){float z=boostDeg(0),d=boostDeg(b);DialArt.sweep(c,mid(),y,in,Math.min(z,d),Math.abs(d-z),iw,mix(acc,fg,.45f));}
        if(!Float.isNaN(top))hand(c,y,in,iw+2,boostDeg(top),4,yel);
    }
    /** Across a ring, no further in: the figures are inside it. */
    private void hand(Canvas c,float y,float rad,float w,float deg,float width,int color){ray(c,mid(),y,rad-w*.5f-3,rad+w*.5f+3,deg,width,color);}

    // ---- the powerband: a stylised torque curve (rises, a broad plateau, tapers past the power's peak), the learned torque on it ----
    private static float curve(float f){float up=(float)(1-Math.exp(-f*6)),down=1-Math.max(0,(f-.75f)/.25f)*.45f;return clamp(up*down,0,1);}
    private void bandStill(Canvas c,float l,float t,float rr,float b,float size){
        float w=rr-l,h=b-t;rect(c,l+w*prof.redline/prof.maxRpm,t,rr,b,mix(rz,face,.24f));PowerCurve.Shade sh=PowerBand.active(prof.redline);
        if(sh==null){path.reset();path.moveTo(l,b);for(int i=0;i<=64;i++)path.lineTo(l+w*i/64,b-h*curve(i/64f));path.lineTo(rr,b);path.close();poly(c,alpha(acc,.16f));}
        else for(int i=0;i<64;i++)rect(c,l+w*i/64,b-h*Math.min(curve(i/64f),curve((i+1)/64f)),l+w*(i+1)/64,b,alpha(acc,(0x22+0x8c*sh.tint((i+.5f)/64*prof.maxRpm))/255));   // RPM 바에 토크 농담
        path.reset();path.moveTo(l,b);for(int i=1;i<=64;i++)path.lineTo(l+w*i/64,b-h*curve(i/64f));p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3.5f);p.setColor(mix(acc,face,.85f));c.drawPath(path.kept(),p);p.setStyle(Paint.Style.FILL);
        rect(c,l,b,rr,b+1.5f,mix(mut,face,.5f));for(int i=0,k=Math.round(prof.maxRpm/1000);i<=k;i+=2){float x=l+w*i/k;rect(c,x-1,b,x+1,b+6,mut);text(c,NumText.str((char)('0'+i)),x,b+Math.max(8,size*.5f)+size,size,mut,MID,scale());}   // clear of the dot at 0 rpm
    }
    private void bandLive(Canvas c,float l,float t,float rr,float b,float d){
        float q=v(0),cold=ColdRpm.at(prof.maxRpm);if(!Float.isNaN(cold))rect(c,l+(rr-l)*cold-1.5f,t,l+(rr-l)*cold+1.5f,b+4,ColdRpm.AMBER);
        if(Float.isNaN(q))return;float f=clamp(q/prof.maxRpm,0,1),x=l+(rr-l)*f,y=b-(b-t)*curve(f);int k=q>=prof.redline?red:acc;
        rect(c,x-1.5f,y,x+1.5f,b,k);dot(c,x,y,d*1.7f,alpha(k,.35f));dot(c,x,y,d,fg);
    }

    // ---- the G circle, its rim 1.2 g: braking up, as the body is thrown ----
    private static final int TRAIL=48;private final float[] tx=new float[TRAIL],ty=new float[TRAIL],seg=new float[4*TRAIL];private int tN;private long tAt;
    /** The point into the trail, 48 of them at 40 ms or more; a gap (another page, no value) starts it over. */
    private void trail(float x,float y){
        if(now-tAt>1000||now<tAt)tN=0;if(tN>0&&now-tAt<40)return;tAt=now;
        if(tN==TRAIL){System.arraycopy(tx,1,tx,0,TRAIL-1);System.arraycopy(ty,1,ty,0,TRAIL-1);tN--;}tx[tN]=x;ty[tN++]=y;
    }
    private void gStill(Canvas c,float x,float y,float rad,float size){
        dot(c,x,y,rad,mix(line,face,.62f));dot(c,x,y,rad/2,mix(line,face,.38f));int q=mix(mut,face,.45f);line(c,x-rad,y,x+rad,y,1.5f,q);line(c,x,y-rad,x,y+rad,1.5f,q);ring(c,x,y,rad,2,q);
        text(c,"1.2",x+rad*.72f+size*.6f,y-rad*.72f-size*.35f,size,mut,LEFT,scale());
    }
    private void gLive(Canvas c,float x,float y,float rad,float d){
        float a=v(11),o=v(12);if(Float.isNaN(a)||Float.isNaN(o)){tN=0;return;}
        float k=Telemetry.pinG(a,o,1.2f)/1.2f;a*=k;o*=k;trail(a,o);
        p.setStyle(Paint.Style.STROKE);   // six runs, older ones thinner and fainter, a drawLines each
        for(int g=0;g<6;g++){int n=0;for(int i=1+g*(tN-1)/6;i<1+(g+1)*(tN-1)/6;i++){seg[n]=x+tx[i-1]*rad;seg[n+1]=y+ty[i-1]*rad;seg[n+2]=x+tx[i]*rad;seg[n+3]=y+ty[i]*rad;n+=4;}
            if(n>0){float u=(g+1)/6f;p.setStrokeWidth(d*(.35f+.65f*u));p.setColor(alpha(acc,.15f+.6f*u));c.drawLines(seg,0,n,p);}}
        p.setStyle(Paint.Style.FILL);dot(c,x+a*rad,y+o*rad,d*1.7f,alpha(acc,.35f));dot(c,x+a*rad,y+o*rad,d,fg);
    }

    // ---- numbers ----
    private String g(){float a=v(11),o=v(12);return fmt("%.2f",(float)Math.sqrt(a*a+o*o));}
    private void peak(Canvas c,int i,String f,float v,float x,float y,float size){text(c,join(i,"PEAK ",fmt(f,v)),x,y,size,yel,MID,REG);}
    private float maxG(){float k=st==null?Float.NaN:st.maxG;return k>0?k:Float.NaN;}
    private String mode(){float m=v(Telemetry.DRIVE_MODE);return Float.isNaN(m)?"—":Telemetry.driveModeLabel((int)m);}
    private void rpm(Canvas c,float y,float size){float q=v(0);val(c,fmt("%.0f",RpmText.step(q)),mid(),y,size,Float.isNaN(q)?mut:q>=prof.redline?red:fg,MID);}

    // ---- the car's screen ----
    @Override protected void ground(Canvas c){
        if(port){portGround(c);return;}
        float h=ex/2,z=14+.015f*ex;   // a phone lying down: the four plates h wider
        plate(c,12,64,180+h,356);plate(c,620+h,64,788+ex,356);plate(c,12,364,180+h,468);plate(c,620+h,364,788+ex,468);
        firm(c,"TRACTION",28,89,z,acc,LEFT);firm(c,"POWERBAND",636+h,89,z,acc,LEFT);firm(c,"SPEED",28,389,z,acc,LEFT);firm(c,"MODE",636+h,389,z,acc,LEFT);
        gStill(c,96+h/2,180+.03f*ex,70+.05f*ex,13);bandStill(c,636+h,110,772+ex,234+.02f*ex,13+.007f*ex);String n=PowerBand.barsNote(prof.redline);if(n!=null)fitText(c,n,704+1.5f*h,271+.03f*ex,13,156+h,mut,MID,REG);
        dialStill(c,266,190,24,139,10,19);firm(c,"GEAR",mid(),166,14,mut,MID);text(c,"rpm",mid(),324,15,mut,MID,REG);   // GEAR: the gear is no figure of the scale
    }
    @Override protected void live(Canvas c){
        if(port){portLive(c);return;}
        float x=mid(),h=ex/2,l=96+h/2,rr=704+1.5f*h,z=.03f*ex,y=304+.05f*ex,q=334+.03f*ex;dialLive(c,266,190,24,139,10);rpm(c,300,102);sub(c,gear(),x,208,40,acc,MID);
        float b=v(Telemetry.BOOST),w=v(Telemetry.POWER);num(c,fmt("%+.2f",b),"bar",x,378,40,15,on(b),MID);peak(c,0,"%+.2f",st==null?Float.NaN:st.maxBoost,x,406,16);
        gLive(c,l,180+z,70+.05f*ex,5);num(c,g(),"g",l,y,38+z,15,on(v(11)),MID);peak(c,1,"%.2f",maxG(),l,q,16+.2f*z);
        bandLive(c,636+h,110,772+ex,234+.02f*ex,5);num(c,fmt("%.0f",w),Telemetry.UNITS[Telemetry.POWER],rr,y,38+z,15,on(w),MID);peak(c,2,"%.0f",Telemetry.peak(Telemetry.POWER).value,rr,q,16+.2f*z);
        num(c,fmt("%.0f",v(7)),"km/h",l,440+z,40+2.6f*z,15+.3f*z,on(v(7)),MID);sub(c,mode(),rr,436+z,28+2*z,acc,MID);
    }

    // ---- 폰 세로 (800 x H): the dial on top, the two plates under it, speed and mode at the bottom ----
    private float pt,pb,ps,hero,small,gr,gy;   // the plates' top and bottom, the lower ones' top; the large number, the others; the G circle
    private void lay(){
        float rad=dialR(),in=rad-91;hero=in*.735f;small=hero/2.52f;pt=dialY()+rad+(H<1450?42:70);
        float h=Math.min(Math.max(610,H-1080),H-190-pt);pb=pt+h;ps=pb+16;gr=Math.min(158,(h-226)/2);gy=(pt+58+pb-88-small*.72f)/2;
    }
    private void portGround(Canvas c){lay();
        plate(c,24,pt,392,pb);plate(c,408,pt,776,pb);plate(c,24,ps,392,H-24);plate(c,408,ps,776,H-24);
        firm(c,"TRACTION",46,pt+44,26,acc,LEFT);firm(c,"POWERBAND",430,pt+44,26,acc,LEFT);firm(c,"SPEED",46,ps+44,26,acc,LEFT);firm(c,"MODE",430,ps+44,26,acc,LEFT);
        gStill(c,208,gy,gr,24);bandStill(c,438,pt+84,746,gy+gr-30,24);String n=PowerBand.barsNote(prof.redline);if(n!=null)fitText(c,n,592,(gy+gr+6+pb-70-small*.72f)/2+7,20,316,mut,MID,REG);   // halfway from the figures to the value
        float y=dialY(),rad=dialR();dialStill(c,y,rad,46,rad-91,18,36);firm(c,"GEAR",400,Math.max(y-rad*.46f-14,y-rad+129),26,mut,MID);text(c,"rpm",400,y+rad*.31f,30,mut,MID,REG);
    }
    private void portLive(Canvas c){lay();
        float y=dialY(),rad=dialR(),b=v(Telemetry.BOOST),w=v(Telemetry.POWER),s=H-24-(H-24-ps>170?44:32);
        dialLive(c,y,rad,46,rad-91,18);rpm(c,y+rad*.18f,hero);sub(c,gear(),400,y-rad*.30f,rad*.22f,acc,MID);
        num(c,fmt("%+.2f",b),"bar",400,y+rad*.60f,small,30,on(b),MID);peak(c,0,"%+.2f",st==null?Float.NaN:st.maxBoost,400,y+rad*.60f+48,34);
        gLive(c,208,gy,gr,10);num(c,g(),"g",208,pb-70,small,28,on(v(11)),MID);peak(c,1,"%.2f",maxG(),208,pb-26,30);
        bandLive(c,438,pt+84,746,gy+gr-30,10);num(c,fmt("%.0f",w),Telemetry.UNITS[Telemetry.POWER],592,pb-70,small,28,on(w),MID);peak(c,2,"%.0f",Telemetry.peak(Telemetry.POWER).value,592,pb-26,30);
        num(c,fmt("%.0f",v(7)),"km/h",46,s,small,28,on(v(7)),LEFT);sub(c,mode(),430,s,Math.min(60,small),acc,LEFT);
        shiftEdge(c);
    }
}
