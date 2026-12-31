// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

/**
 * 페달 반응 for 차분한 순정+ (owner 12-31): the synthesizers' own (shared/native/rig.c PEDAL_*, the same numbers) over ExhaustEngine's
 * finished sound, and the turbo's air, which only this engine lacks: a whistle with the boost and a short hiss when the pedal closes
 * under it. to 0 (끔): nothing runs, not one sample changes. A new amount comes in over 50 ms. The audio thread's alone; no
 * trig and no allocation per sample. No Android: host-tested (PedalToneTest).
 */
final class PedalTone {
    /** TEST synthbench pedal: n blocks of the engine with that much 페달 반응, the pedal pressed and let go, into memory. */
    static void churn(ExhaustEngine e,double by,int n){
        PedalTone t=new PedalTone();t.to=by;float[] f=new float[512];
        for(int i=0;i<n;i++){long at=1000+46L*i;e.set(6000+(i&7)*20,t.ahead((i&31)<20?1:0,at,0),3,at,0);e.render(f,0,512);t.run(f,512,e.rpmNow(),e.loadNow(),1);}
    }
    static final int RATE=EngineSynth.RATE,STEP=32;
    static final double TONE=.5,LIFT=.4,TURBO=.3,AHEAD=.06,FULL_BOOST=1.2;
    /** The setting (SynthSet.PEDAL_BY). */
    double to;
    private double amt,slope,had;private long at;
    private double tone,peak,lift,liftTo,wh,held,bov;private boolean armed,blown;
    private double lo,gl=1,gh=1,lev=.05,l0,a0,ph,ba,r11,r12,r21,r22,lp,w0,b0,t0,wp,n1,n2,v1,v2,env;private int bump=-1,seed=0x2a6d39;
    private static double k(double tau){return 1-Math.exp(-STEP/(tau*RATE));}
    private static double cl(double x,double a,double b){return x<a?a:x>b?b:x;}
    private static final double KS=1-Math.exp(-2*Math.PI*650/RATE),KL=1-Math.exp(-2*Math.PI*900/RATE),HZ=44100.0/RATE,NOISE=Math.sqrt(1/HZ),REL=Math.exp(-1/(RATE*.05)),
        C1=2*Math.exp(-Math.PI*70/RATE)*Math.cos(2*Math.PI*165/RATE),G1=-Math.exp(-2*Math.PI*70/RATE),C2=2*Math.exp(-Math.PI*160/RATE)*Math.cos(2*Math.PI*390/RATE),G2=-Math.exp(-2*Math.PI*160/RATE),
        KT_UP=k(.012),KT_DOWN=k(.045),K50=k(.05),K_LEV=k(.35),K_WH=k(.08),D_PEAK=1-k(.45),D_LIFT=1-k(.75),D_HELD=1-k(.5),D_BOV=1-k(.13);
    /** One round bump of 5 ms, and a turn of a sine. */
    private static final double[] BUMP=new double[(int)(.005*RATE)],SIN=new double[1024];
    static{for(int i=0;i<BUMP.length;i++){double s=Math.sin(Math.PI*(i+1)/(.005*RATE));BUMP[i]=s*s;}for(int i=0;i<SIN.length;i++)SIN[i]=Math.sin(2*Math.PI*i/1024);}
    /** -1..1; the loops below have it written out. */
    private double noise(){int s=seed;s^=s<<13;s^=s>>>17;s^=s<<5;seed=s;return s/2147483648.0;}

    /** The pedal the engine gets: carried on along its trend past the last value (when: ms, 0 not known; age: ms). As it is while off. */
    double ahead(double p,long when,long age){
        if(when!=at){double el=at>0&&when>0?(when-at)*.001:0;slope=el>0&&el<.2?(p-had)/el:0;at=when;had=p;}
        return to>0&&p==p?cl(p+cl(slope*Math.min(age*.001+AHEAD,AHEAD+.08),-.35,.35),0,1):p;}
    /** f[0..n) in place, n in whole STEPs: the engine at rpm, load 0..1 (its own, smoothed), bar of boost. */
    void run(float[] f,int n,double rpm,double load,double bar){
        if(to<=0&&amt<=0)return;
        for(int o=0;o<n;o+=STEP)step(f,o,rpm,load,bar);
        if(to<=0&&amt<=0){tone=peak=lift=liftTo=wh=held=bov=lo=l0=a0=ph=r11=r12=r21=r22=lp=w0=b0=t0=n1=n2=v1=v2=env=0;armed=blown=false;gl=gh=1;lev=.05;bump=-1;}
    }
    private void step(float[] f,int o,double rpm,double load,double bar){
        amt+=(to-amt)*K50;if(Math.abs(to-amt)<1e-3)amt=to;
        double x=load<.33?(load/.33-1)*cl((rpm-1000)/800,0,1):Math.pow((load-.33)/.67,.8);
        tone+=(x-tone)*(x>tone?KT_UP:KT_DOWN);
        peak=Math.max(load,peak*D_PEAK);
        if(load<.05&&peak>.22&&rpm>1700&&liftTo<=0&&armed){liftTo=cl((peak-.1)/.6,.25,1)*cl((rpm-1500)/2000,.3,1);armed=false;}
        if(load>.2)armed=true;
        if(load>.08||rpm<1300)liftTo=0;
        lift+=(liftTo-lift)*K50;liftTo*=D_LIFT;if(liftTo<.01)liftTo=0;
        double b=cl(bar/FULL_BOOST,0,1.2);wh+=(b*b*load-wh)*K_WH;held=Math.max(b,held*D_HELD);
        if(load>.4)blown=true;if(blown&&load<.2&&held>.28){blown=false;bov=Math.min(1,held);}
        bov*=D_BOV;
        double e=0;for(int i=0;i<STEP;i++)e+=f[o+i]*f[o+i];
        e=Math.sqrt(e/STEP);if(load>.12&&e>1e-4)lev+=(e-lev)*K_LEV;
        double t=tone*amt*TONE,nl=Math.pow(10,(t<0?3*t:t)/20),nh=Math.pow(10,(t<0?11*t:5*t)/20),dl=(nl-gl)/STEP,dh=(nh-gh)/STEP,g=gl,h=gh,low=lo,ks=KS;final int end=o+STEP;
        for(int i=o;i<end;i++){double v=f[i];g+=dl;h+=dh;low+=ks*(v-low);f[i]=(float)(low*g+(v-low)*h);}
        lo=low;gl=nl;gh=nh;
        double A=amt*LIFT*lev*.063*HZ,inc=rpm/30/RATE;
        if(lift>1e-3||l0>1e-3||Math.abs(r11)+Math.abs(r21)>1e-6){double x1=r11,x2=r12,y1=r21,y2=r22,z=lp,L=l0*HZ*.5,dL=(lift-l0)*HZ*.5/STEP,a=a0,da=(A-a0)/STEP,c1=C1,g1=G1,c2=C2,g2=G2,kl=KL;int s0=seed;
          for(int i=o;i<end;i++){
            L+=dL;a+=da;ph+=inc;if(ph>=1){ph-=1;seed=s0;double q=noise()*.5+.5;s0=seed;ba=q<.3?.12:.35+.65*q*q;bump=0;}
            double p=c1*x1+g1*x2,q=c2*y1+g2*y2;
            if(bump>=0){s0^=s0<<13;s0^=s0>>>17;s0^=s0<<5;double s=BUMP[bump]*ba*L*(1+s0*(.5/2147483648.0));p+=s*.030;q+=s*.040;if(++bump>=BUMP.length)bump=-1;}   // between bumps nothing but the ring
            x2=x1;x1=p;y2=y1;y1=q;z+=kl*(p+q-z);f[i]+=(float)(z*a);}
          r11=x1;r12=x2;r21=y1;r22=y2;lp=z;seed=s0;}
        l0=lift;a0=A;
        double T=amt*TURBO*lev*1.25;
        if(wh>.002||bov>1e-3||w0>.002||b0>1e-3){
            double hz=2300+1500*Math.min(1,wh),top=RATE*.16,gw=2*Math.sin(Math.PI*Math.min(hz,top)/RATE),gv=2*Math.sin(Math.PI*Math.min(900+2200*bov,top)/RATE);hz*=1024.0/RATE;
            double W=t0*w0,dW=(T*wh-W)/STEP,B=t0*b0*1.05,dB=(T*bov*1.05-B)/STEP,x1=n1,x2=n2,y1=v1,y2=v2,at=wp,ns=NOISE/2147483648.0;int s0=seed;final double[] sin=SIN;boolean air=bov>1e-3||b0>1e-3;
            for(int i=o;i<end;i++){s0^=s0<<13;s0^=s0>>>17;s0^=s0<<5;double z=s0*ns;
                W+=dW;at+=hz;if(at>=1024)at-=1024;x1+=gw*x2;x2+=gw*(z-x1-.25*x2);double s=W*(.10*sin[(int)at]+.075*x2);
                if(air){B+=dB;y1+=gv*y2;y2+=gv*(z-y1-.9*y2);s+=B*y2;}
                f[i]+=(float)s;}
            n1=x1;n2=x2;v1=air?y1:0;v2=air?y2:0;wp=at;seed=s0;}
        w0=wh;b0=bov;t0=T;
        float pk=0;for(int i=o;i<end;i++){float m=Math.abs(f[i]);if(m>pk)pk=m;}
        if(pk<=SourceTone.CEIL&&env<=SourceTone.CEIL)env=0;
        else for(int i=o;i<end;i++){env=Math.max(Math.abs(f[i]),env*REL);if(env>SourceTone.CEIL)f[i]*=(float)(SourceTone.CEIL/env);}   // the output stage's own ceiling: what is added never goes past it
    }
}
