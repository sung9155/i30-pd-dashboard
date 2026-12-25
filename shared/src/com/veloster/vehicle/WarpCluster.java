package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import java.util.Random;

/**
 * 워프 (owner 2026-12-24, the larger one of two drafts): a starship's cockpit. The speed stands largest in the middle of the console,
 * whose rim is the rpm scale; the gear is the warp stage, the boost the energy; coolant (hull temperature), range and distance along
 * the window's top edge. The reticle in the window is the G meter, and the stars stream from it at the car's speed (faster and
 * bluer under boost). Hard braking: RED ALERT, a red border.
 * No star runs over a number: they are lines over the still picture, each cut where its ray meets the window's frame and clear of the
 * reticle, the G number and RED ALERT (no clip path, no second bitmap). ponytail: 160 stars in four drawLines; fewer if the head
 * unit struggles.
 */
final class WarpCluster extends PlateKit {
    { b=info=false;byH=true; }   // its own shape and colours, the accent out of the theme (owner 12-19: as before B)
    private static final int SPACE=0xff04060f,AC=0xffa4d9ef,TX=0xffdfe8ff,MU=0xff93a2bd,POST=0xff090b10,LIT=0xff1b2230,HEAD=0xff0b0e14,DECK=0xff1f2736,DECK_LOW=0xff0b0e15,
        OFF=0xff1b2438,HOT=0xffffb35a,ALERT=0xffff2a3a;
    /** This frame's red-zone figures, and the reticle's outer ring. */
    private int hot,sight;
    @Override protected void ink(){super.ink();
        bg=SPACE;acc=dusk(acc,.25f,SPACE);fg=dusk(TX,.25f);mut=dusk(MU,.3f);trk=mix(acc,bg,.20f);line=mix(acc,bg,.5f);sight=mix(acc,bg,.45f);hot=mix(red,fg,.78f);
    }

    // ---- the window and the console: the car's 800 x 480, 폰 세로's 800 x H ----
    private float CR=1100;                 // the console's rim, one large circle
    private float head,top,foot,low;      // the body's top, the window's; where its posts end; the body's bottom
    private float p0,p1;                  // the posts' width there, at the top and at the foot
    private float vy,vr;                  // the reticle, its middle at mid
    private float cy,br,bw,half;          // the console's circle, the rpm band's radius, width and half angle
    private float z;                      // strokes and gaps: 폰 세로's are larger
    private float W=800,mid=400;          // a phone lying down is wider (ClusterKit.ex): the window and the console with it
    private void lay(){W=800+ex;mid=W/2;CR=1100*(W/800)*(W/800);
        head=port?0:52;low=port?H:480;top=port?122:92;p0=port?34:58;p1=port?10:20;z=port?1.8f:1;
        cy=(port?H*.445f:270)+CR;br=port?CR-22:CR-14;bw=port?30:16;half=(float)Math.toDegrees(Math.asin((port?368:354+ex/2)/br));foot=rim(p1);
        vy=sightY();vr=sightR();
    }
    /** The reticle's middle (x: the page's) and radius; PageCeremony's light goes round it too. */
    static float sightY(){return port?H*.255f+20:181;}
    static float sightR(){return port?Math.min(130,H*.078f):54;}
    private float rim(float x){return cy-(float)Math.sqrt(CR*CR-(x-mid)*(x-mid));}
    private float deg(float f){return 270-half+2*half*f;}

    // ---- stars: a direction, a distance; the end of each one's ray at the window's frame ----
    private static final int N=160;
    private final float[] ux=new float[N],uy=new float[N],len=new float[N],sz=new float[N],end=new float[N];private float endFor;
    private final float[][] seg=new float[4][4*N];private final int[] cnt=new int[4];
    private final Random rnd=new Random(7);
    private long last;
    {lay();for(int i=0;i<N;i++)spawn(i,.05f+rnd.nextFloat()*.95f);}
    private void spawn(int i,float d){float x=(rnd.nextFloat()*2-1)*1.6f,y=rnd.nextFloat()*2-1,l=(float)Math.sqrt(x*x+y*y)+1e-6f;ux[i]=x/l;uy[i]=y/l;len[i]=l;sz[i]=d;end[i]=reach(ux[i],uy[i]);}
    /** How far from the reticle's middle a ray stays in the window. */
    private float reach(float x,float y){
        float d=y<0?(top-vy)/y:1e6f,lean=(p0-p1)/(foot-top),q=Math.abs(x)-lean*y;
        if(q>0)d=Math.min(d,(mid-p0+lean*(vy-top))/q);   // a post
        float b=(vy-cy)*y,e=b*b-(vy-cy)*(vy-cy)+CR*CR;if(y>0&&e>0)d=Math.min(d,-b-(float)Math.sqrt(e));   // the console's rim
        return d-2*z;
    }
    private void stars(Canvas c,boolean alert){
        float v=v(7),q=v(Telemetry.BOOST),dt=last==0||now<last||now-last>2000?0:(now-last)/1000f,sp=.04f+(Float.isNaN(v)?0:v)/240*1.3f+(q>0?q*.3f:0),size=port?560:300,near=vr+(port?44:26);last=now;
        if(endFor!=low+7*ex){endFor=low+7*ex;for(int i=0;i<N;i++)end[i]=reach(ux[i],uy[i]);}   // car, 폰 세로 or another height
        for(int i=0;i<4;i++)cnt[i]=0;
        for(int i=0;i<N;i++){
            if((sz[i]-=sp*dt)<=.03f)spawn(i,1);
            float x=ux[i],y=uy[i],l=len[i]*size,from=l/Math.min(1,sz[i]+sp*.22f),to=l/sz[i],clear=near,far=end[i];
            if(!port){if(Math.abs(y)<.2f)clear=x>0?175:alert?245:near;}   // the G number right of the reticle, RED ALERT left of it
            else if(y>0){if(Math.abs(x)<.45f)clear=vr+110;}else if(alert&&Math.abs(x)<.65f)far=Math.min(far,(top+62-vy)/y);   // below it, above it
            if(from<clear)from=clear;if(to>far)to=far;if(to<=from)continue;
            int g=Math.min(3,(int)(clamp(1.1f-sz[i],0,1)*4)),n=cnt[g];float[] a=seg[g];a[n]=mid+x*from;a[n+1]=vy+y*from;a[n+2]=mid+x*to;a[n+3]=vy+y*to;cnt[g]=n+4;
        }
        int ink=dusk(q>.5f?0xffaacdff:0xffffffff,.25f);p.setStyle(Paint.Style.STROKE);
        for(int g=0;g<4;g++)if(cnt[g]>0){p.setStrokeWidth((.8f+.55f*g)*z);p.setColor(alpha(ink,.3f+.22f*g));c.drawLines(seg[g],0,cnt[g],p);}   // nearer: brighter, wider
        p.setStyle(Paint.Style.FILL);
    }

    // ---- what stands still ----
    private static final String[] NAMES={"HULL TEMP","RANGE","DISTANCE"},UNITS={"°C","km","km"};
    @Override protected void ground(Canvas c){lay();
        rect(c,0,head,W,low,bg);
        for(int i=0;i<2;i++){float x=W*i,k=1-2*i;path.reset();path.moveTo(x,top);path.lineTo(x+k*p0,top);path.lineTo(x+k*p1,foot);path.lineTo(x+k*p1,foot+14*z);path.lineTo(x,foot+24*z);path.close();fade(c,x,0,x+k*p0,0,POST,LIT);}
        path.reset();path.moveTo(0,head);path.lineTo(W,head);path.lineTo(W,top);path.lineTo(0,top);path.close();fade(c,0,head,0,top,HEAD,LIT);
        path.reset();path.moveTo(0,low);for(int i=0;i<=40;i++)path.lineTo(i*W/40,rim(i*W/40));path.lineTo(W,low);path.close();fade(c,0,cy-CR,0,cy-CR+150*z,DECK,DECK_LOW);
        for(int i=0;i<2;i++){float x=W*i,k=1-2*i;line(c,x+k*p0,top,x+k*p1,foot,1.6f*z,line);}line(c,p0,top,W-p0,top,1.6f*z,line);   // starlight on the window's edge
        float lim=prof.redline/prof.maxRpm;DialArt.sweep(c,mid,cy,br,deg(0),2*half,bw,trk);DialArt.sweep(c,mid,cy,br,deg(lim),2*half*(1-lim),bw,mix(red,bg,.45f));   // lines: an arc of so large a circle is a texture as large on 4.2
        float in=br-bw/2;for(int i=0,k=Math.round(prof.maxRpm/1000);i<=k;i++){boolean h=i*1000>=prof.redline;ray(c,mid,cy,in-z,in-8*z,deg(i/(float)k),1.6f*z,h?dusk(red,.25f):mut);at(c,NumText.str((char)('0'+i)),mid,cy,br-(port?48:28),deg(i/(float)k),port?30:16,h?hot:mut);}
        ring(c,mid,vy,vr,1.6f*z,sight);ring(c,mid,vy,vr/2,1.4f*z,mix(acc,bg,.30f));for(int i=0;i<4;i++)ray(c,mid,vy,vr+4*z,vr+16*z,i*90,1.4f*z,sight);
        if(port){portGround(c);return;}
        for(int i=0;i<3;i++)mono(c,NAMES[i],NX[i]+i*ex/2,81,14,mut,LEFT);
        mono(c,"WARP",36,402,14,mut,LEFT);mono(c,"RPM",134,402,14,mut,LEFT);mono(c,"ENERGY",554+ex,402,14,mut,LEFT);cells(c,554+ex,454,21.4f,18,12,10,OFF);
    }
    private static final float[] NX={92,330,548},VX={180,382,626};
    /** The boost's n lamps, the last fifth of the scale amber. */
    private void cells(Canvas c,float l,float t,float step,float w,float h,int on,int color){int o=dusk(color,.3f);for(int i=0;i<on;i++)rect(c,l+i*step,t,l+i*step+w,t+h,color==OFF?o:i>=8?dusk(HOT,.25f):acc);}
    private int lit(){float q=Glide.bar(Telemetry.BOOST,v(Telemetry.BOOST));return Float.isNaN(q)?0:Math.round(10*clamp(BoostCluster.scale(q,boostTop()),0,1));}

    // ---- what moves ----
    @Override protected void live(Canvas c){lay();
        float brake=v(10),rpm=v(0),f=clamp(rpm/prof.maxRpm,0,1),cold=ColdRpm.at(prof.maxRpm);boolean alert=brake>35,over=rpm>=prof.redline;
        stars(c,alert);
        if(!Float.isNaN(rpm)){DialArt.sweep(c,mid,cy,br,deg(0),2*half*f,bw,over?red:acc);needle(c,f,dusk(0xffffffff,.25f));}
        if(!Float.isNaN(cold))needle(c,cold,ColdRpm.AMBER);
        float lat=v(11),lon=v(12),k=Telemetry.pinG(lat,lon,1.2f)/1.2f*vr,d=port?11:5;
        if(!Float.isNaN(lat)&&!Float.isNaN(lon)){dot(c,mid+lat*k,vy+lon*k,d*1.8f,alpha(acc,.35f));dot(c,mid+lat*k,vy+lon*k,d,dusk(0xffffffff,.25f));}
        String n=fmt("%.0f",RpmText.step(rpm)),kmh=fmt("%.0f",v(7)),g=fmt("%.2f",(float)Math.sqrt(lat*lat+lon*lon)),boost=fmt("%+.2f",v(Telemetry.BOOST));
        if(port)portLive(c,n,kmh,g,boost,over?hot:fg,alert);
        else{
            num(c,g,"g",mid+vr+30,vy+8,24,15,fg,LEFT);
            val(c,kmh,mid,441,142,fg,MID);text(c,"km/h",mid,463,16,mut,MID,REG);
            stage(c,36,458,58);val(c,n,134,458,40,over?hot:fg,LEFT);
            num(c,boost,"bar",554+ex,444,40,16,fg,LEFT);cells(c,554+ex,454,21.4f,18,12,lit(),AC);
            for(int i=0;i<3;i++)num(c,status(i),UNITS[i],VX[i]+i*ex/2,82,22,14,i==0&&Tiles.level(2,v(2))>0?HOT:fg,LEFT);
            if(alert)bold(c,"RED ALERT",mid-vr-30,vy+8,22,0xffff4a5a,RIGHT);
        }
        if(alert)edge(c,4,head+4,W-4,low-4,port?12:8,blink(now,500)?ALERT:alpha(ALERT,.3f));
        if(port)shiftEdge(c);
    }
    /** Across the rpm band at f; it stops short of the figures. */
    private void needle(Canvas c,float f,int color){ray(c,mid,cy,br-bw/2-(port?6:4),br+bw/2+(port?6:4),deg(f),port?7:4,color);}
    private String status(int i){return i==0?fmt("%.0f",v(2)):i==1?fmt("%.0f",v(Telemetry.RANGE)):fmt("%.1f",Example.on()?Example.TRIP_KM:(float)TripSummary.driveKm);}
    /** The gear, "M" small beside it in the manual gate. */
    private void stage(Canvas c,float x,float y,float size){String g=gear();boolean m=manualGate(g);if(m)g=NumText.str(g.charAt(1));bold(c,g,x,y,size,acc,LEFT);if(m)bold(c,"M",x+Math.max(size*.62f,width(g,size,BOLD)+size*.02f),y-size*.52f,size*.32f,acc,LEFT);}   // a wide font's digit

    // ---- 폰 세로: the window over the console, the rest under the speed ----
    /** Two rows under the speed: WARP and RPM at a, ENERGY at b (a short phone: its number beside its name). */
    private float speedY(){return cy-CR+Math.min(420,H*.255f);}
    private float a(){return speedY()+Math.min(150,H*.09f);}
    private boolean tight(){return H<1450;}
    private float b(){return tight()?H-84:a()+(H-a())*.50f;}
    private void portGround(Canvas c){
        for(int i=0;i<3;i++)mono(c,NAMES[i],140+260*i,42,24,mut,MID);
        mono(c,"WARP",40,a(),24,mut,LEFT);mono(c,"RPM",300,a(),24,mut,LEFT);mono(c,"ENERGY",40,b(),24,mut,LEFT);cells(c,40,H-58,72.6f,66,30,10,OFF);
    }
    private void portLive(Canvas c,String n,String kmh,String g,String boost,int ink,boolean alert){
        num(c,g,"g",400,vy+vr+88,50,28,fg,MID);
        for(int i=0;i<3;i++)num(c,status(i),UNITS[i],140+260*i,96,48,24,i==0&&Tiles.level(2,v(2))>0?HOT:fg,MID);
        val(c,kmh,400,speedY(),Math.min(360,H*.215f),fg,MID);text(c,"km/h",400,speedY()+48,34,mut,MID,REG);
        float a=a(),b=b(),y=a+(tight()?96:Math.min(126,(b-a)*.70f)),size=tight()?110:Math.min(140,(b-a)*.78f);stage(c,40,y,size);val(c,n,300,y,size*.72f,ink,LEFT);
        if(tight())num(c,boost,"bar",760,H-78,64,30,fg,RIGHT);else num(c,boost,"bar",40,H-84,Math.min(100,(H-b)*.42f),34,fg,LEFT);cells(c,40,H-58,72.6f,66,30,lit(),AC);
        if(alert)bold(c,"RED ALERT",400,top+56,40,0xffff4a5a,MID);
    }
}
