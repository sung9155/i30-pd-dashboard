package com.veloster.vehicle;

/**
 * 사용자 기여 엔진 다섯 (2026-12-27, SettingsLayout.USER_FIRST on): what a race car adds to EngineSynth's orders, for its voices
 * USER.. only (every other voice has none of this and stays sample for sample what it was). From a user's sound patch (MIT, as
 * this repo), written again here: everything is calculated, no recording and no table measured from one, and no attack is
 * shorter than ATTACK, so nothing ticks.
 *
 * - gear whine: a straight-cut pair, teeth x crank turns, its gear sliding over with the rpm's fall
 * - the upshift: the ignition eased out and in again over 130 ms from the first fall of the rpm after the gear number (the
 *   number comes 0..0.45 s earlier in our drives), one low thump as it lights again
 * - off the pedal: thumps locked to the firings, further apart and softer under 2500 rpm, none under 1500
 * - a gear down off the pedal: a short opening of the throttle, heard only
 * - the limiter (리미터 above 0 %): eased cuts, no cracks in them
 * - 런치 소리 (LaunchWatch says when): the engine held near 3000 rpm with thumps, eased in and out; the car itself does nothing
 * Two of them (Body) have an engine of their own in place of EngineSynth's orders: a cycle worked out from a few decay laws,
 * played through EngineSynth's formants. An early-cam four: smooth without load, a dense rasp with it, and at 3100 rpm the
 * other cam, harder, brighter and louder in 14 ms (back under 2850). A V6: its third order and the sixth, the half orders
 * coming in from 2400 rpm, the pedal its loudness and not its colour.
 * Sound only: nothing here reaches the car. No Android; allocates only when made.
 */
final class RaceVoice {
    /** The first of these engines (engine_sound_engine): after 차분한 순정+'s 19, as indexes are saved. */
    static final int USER=20;
    /** What one of them adds. teeth: per gear, null none; whine, pop, shiftPop, blip: 0..1; lo, hi: firings between thumps; hz: their pitch. */
    private static final class Kind{
        final double[] teeth;final double whine,pop,shiftPop,blip,hz,gain;final int lo,hi;final double[] top;
        Kind(double[] teeth,double whine,int lo,int hi,double pop,double hz,double shiftPop,double blip,double gain,double[] top){
            this.teeth=teeth;this.whine=whine;this.lo=lo;this.hi=hi;this.pop=pop;this.hz=hz;this.shiftPop=shiftPop;this.blip=blip;this.gain=gain;this.top=top;}
        Body body;Kind body(Body b){body=b;return this;}
    }
    /** Half orders 17..32, on top of EngineSynth's 16: the rasp of an open exhaust, under load. */
    private static double[] top(int cyl,double a){double[] t=new double[16];for(int m=17;m<=32;m++)t[m-17]=m%cyl==0?a*12/m:a*.12;return t;}
    /** An engine of its own: its cycles (720 degrees each), level, the part of the level with no pedal and at no speed, and where it falls off above (Hz, 0 = nowhere). cam: the early-cam four, else the V6. */
    private static final class Body{final boolean cam;final double level,noPedal,noSpeed,dark;final float[][] t;
        Body(boolean cam,double level,double noPedal,double noSpeed,double dark,float[][] t){this.dark=dark;this.cam=cam;this.level=level;this.noPedal=noPedal;this.noSpeed=noSpeed;this.t=t;}}
    static final int CAM_IN=3100,CAM_OUT=2850,PITCH=500,CYCLE=1024;   // PITCH: these two sound that much over the car's rpm
    /** Half orders 1..64 of a cycle: the firing harmonics h fall as h^-fall, those halfway (a bank of cylinders) are mid, the rest rough, each falling its own way. */
    private static float[] cycle(int cyl,double fall,double rough,double roughFall,double mid,double midFall){
        float[] t=new float[CYCLE+1];int half=cyl/2;
        for(int m=1;m<=64;m++){double a=m%cyl==0?(fall<9?Math.pow(m/cyl,-fall):0):m%half==0?mid*Math.pow(m/half,-midFall):rough*Math.pow(m/4.,-roughFall)*Math.min(1,m/4.);
            for(int i=0;a>0&&i<=CYCLE;i++)t[i]+=(float)(a*Math.sin(2*Math.PI*m*i/CYCLE+Math.PI*m*m/64));}   // the phases spread, so the cycle has no spike
        return t;}
    private static double read(float[] t,double x){int i=(int)x;return t[i]+(t[i+1]-t[i])*(x-i);}
    private static final Kind[] KINDS={
        new Kind(new double[]{11,13,15,17,19,21,23},.17,16,34,.85,118,.35,.35,.78,top(4,.30)),
        new Kind(null,0,7,15,1.35,104,.8,.30,.60,top(4,.26)),
        new Kind(null,0,10,26,1.35,84,.6,.55,.50,top(8,.30)),
        new Kind(null,0,14,34,.8,125,.3,.35,1,null).body(new Body(true,.62,1.15,.90,0,new float[][]{cycle(4,1.8,.09,1,.09,1),cycle(4,1.3,.085,.9,.085,.9),cycle(4,1.4,.15,.25,.15,.25)})),
        new Kind(null,0,12,30,1.0,88,.5,.40,1,null).body(new Body(false,.42,.65,.80,1100,new float[][]{cycle(6,2.2,0,1,.08,.9),cycle(6,99,.18,.95,0,1)}))};
    static final EngineSynth.Engine[] ENGINES={
        // a 2.0 turbo four with a sequential box
        new EngineSynth.Engine(new double[]{1,.9,.97,.86},.13,1.05,0,99999,
            new double[]{.05,.10,.05,1,.05,.14,.05,.42,.04,.10,.03,.24,.03,.07,.02,.12},
            new double[]{.14,.20,.12,1,.12,.30,.12,.62,.10,.24,.08,.44,.07,.18,.05,.26},
            new double[]{.3,.35,.3,.5},.03,.010,.045),
        // a 1.6 rally turbo four
        new EngineSynth.Engine(new double[]{1,.83,.96,.87},.13,1.04,0,99999,
            new double[]{.13,.23,.11,1,.10,.24,.07,.51,.07,.14,.05,.27,.04,.10,.03,.12},
            new double[]{.22,.32,.18,1,.16,.37,.14,.74,.11,.25,.10,.52,.08,.23,.07,.32},
            new double[]{.48,.35,.39,.61},.045,.020,.061),
        // a twin-turbo V8
        new EngineSynth.Engine(new double[]{1,.82,.96,.78,.94,.76,1,.84},.12,1,0,99999,
            new double[]{.22,.36,.24,.62,.14,.24,.12,1,.11,.22,.08,.43,.08,.13,.05,.28},
            new double[]{.36,.52,.34,.76,.24,.38,.20,1,.22,.44,.19,.80,.15,.38,.14,.70},
            new double[]{.43,.35,.38,.63},.04,.010,.02),
        // the two with a Body: no orders here, a little combustion noise. A 2.0 four without a turbo, a twin-turbo V6
        new EngineSynth.Engine(new double[]{1,.94,.98,.92},.07,1,0,99999,new double[16],new double[16],new double[]{0,.10,.3,.5},.012,0,0),
        new EngineSynth.Engine(new double[]{1,.94,.98,.92,.97,.95},.07,1,0,99999,new double[16],new double[16],new double[]{0,.05,.3,.5},.006,.008,.04)};
    static final EngineSynth.Exhaust[] EXHAUSTS={
        new EngineSynth.Exhaust(new double[][]{{92,1.2,.9},{400,2,.8},{1050,2.5,.32}},.40,.33,1.1,1.3,1.1,1.2,.82,.12,2.5,65,.012,.04,1),
        new EngineSynth.Exhaust(new double[][]{{110,1.05,.80},{250,1.7,.72},{530,2,1.0},{960,2.3,.7}},.39,.36,1.13,1.4,1.2,1.3,.72,.14,3,71,.012,.15,1),
        new EngineSynth.Exhaust(new double[][]{{95,1.15,1.1},{190,1.65,.75},{430,2.1,.85},{790,2.25,.6}},.37,.34,1.25,1.4,1.2,1.25,.72,.12,3,75,.012,.12,1),
        new EngineSynth.Exhaust(new double[][]{{125,1.8,.15},{440,2,.22},{1090,3.1,.08}},.35,1,1,1,1,1,.8,.12,3,75,.012,.12,1),
        new EngineSynth.Exhaust(new double[][]{{140,2.8,.25},{290,2.5,.28},{430,4,1}},1,1,1,1,1,1,.8,.12,3,75,.012,.12,1)};

    static final double ATTACK=.006,CUT_S=.13,FALL=12,FALL_WAIT=.6,SHIFT_HOLD=.4,POP_END=1500,POP_FULL=2500,LAUNCH_RPM=3000,BLIP_S=.26;
    private static final float[] SINE=new float[1025];static{for(int i=0;i<=1024;i++)SINE[i]=(float)Math.sin(2*Math.PI*i/1024);}
    private static double sine(double turns){double x=(turns-Math.floor(turns))*1024;int i=(int)x;return SINE[i]+(SINE[i+1]-SINE[i])*(x-i);}
    private static double ease(double u){u=u<0?0:u>1?1:u;return u*u*(3-2*u);}

    private final double rate,dt,fast,slow;private final Kind k;private final float[][] thump;
    private final int[] at={-1,-1,-1};private final int[] which=new int[3];private final double[] loud=new double[3];private int next,wait;
    private int seed=0x1d872b41;
    /** This sample's: the gain of the engine itself, what is added to it, and the load the throttle sound follows. */
    double motor=1,extra,load;
    final double gain;final double[] hi;
    /** Thumps started, and of them the loud ones (a flame); upshift cuts (tests). */
    int thumps,big,cuts;
    private double cutT=-1,cutDepth,fallLeft,hold,blipT=-1,window,windowLen=1,limit,limitLeft,launchMix,launchT,teeth,toTeeth,turns,rpmIn=Double.NaN,pedalIn,strength,popRate=1,limiterVol;
    private double hit;private final double soften;
    /** The combustion pulse without its one-sample start: at idle, with silence between the firings, that start was a tick. */
    double soft(double pulse){return hit+=(pulse-hit)*soften;}
    /** Set for these two only: this sample's level (EngineSynth's own otherwise), and tone() instead of its orders. */
    final boolean own;double level;private boolean camOn;private double cam,breath,breathTo,dull;private final double camIn,camOut,darkK;
    private boolean cutting,limiting,launch,relit;private int gear,pending;

    RaceVoice(int kind,double rate){
        k=KINDS[kind];gain=k.gain;hi=k.top;this.rate=rate;dt=1/rate;fast=1-Math.exp(-1/(.004*rate));slow=1-Math.exp(-1/(.12*rate));soften=1-Math.exp(-1/(.0012*rate));own=k.body!=null;camIn=1-Math.exp(-1/(.005*rate));camOut=1-Math.exp(-1/(.014*rate));darkK=own&&k.body.dark>0?1-Math.exp(-2*Math.PI*k.body.dark/rate):1;
        // four thumps, a little apart in pitch and length: a pressure wave falling in pitch and a dark rush, risen over ATTACK
        thump=new float[4][(int)(.17*rate)];
        for(int v=0;v<4;v++){double lp=0,lp2=0,ph=0,tau=.024+.006*v,f0=k.hz*(1+.07*((v*3)%4-1.5));float[] t=thump[v];
            for(int i=0;i<t.length;i++){double s=i*dt,f=f0*(1+.55*Math.exp(-s/.014));ph+=2*Math.PI*f*dt;
                double n=random()*2-1;lp+=(n-lp)*(1-Math.exp(-2*Math.PI*620*dt));lp2+=(lp-lp2)*(1-Math.exp(-2*Math.PI*620*dt));
                t[i]=(float)(ease(s/ATTACK)*ease((t.length-i)*dt/.03)*(Math.exp(-s/tau)*(.9*Math.sin(ph)+.42*Math.sin(2.1*ph+.3)*Math.exp(-s/.02))+Math.exp(-s/.018)*1.9*lp2));}}
    }
    private double random(){int s=seed;s^=s<<13;s^=s>>>17;s^=s<<5;seed=s;return (s>>>8)/16777216.0;}
    private void strike(double g){int i=next;next=(next+1)%at.length;if(at[i]>=0)return;at[i]=0;which[i]=(int)(random()*4);loud[i]=g;thumps++;if(g>.85*k.pop)big++;}

    /** With every value of the car (EngineSynth.set): rpm NaN = off. gear 0 = none or not known. */
    void set(double rpm,double pedal,int gear,boolean dct,double redline,double limiter,double pops,double len,double sinceLast){
        popRate=pops;limiterVol=limiter;boolean on=!Double.isNaN(rpm);
        if(own)camOn=on&&rpm>=(camOn?CAM_OUT:CAM_IN);
        if(!on){fallLeft=0;window=0;limiting=false;rpmIn=Double.NaN;this.gear=0;pedalIn=pedal;return;}
        if(gear>0&&this.gear>0&&gear>this.gear&&dct){fallLeft=FALL_WAIT;pending=gear;}
        else if(gear>0&&gear<this.gear){pending=0;fallLeft=0;if(pedal<.2&&rpm>POP_END&&k.blip>0)blipT=0;}
        if(gear>0){this.gear=gear;if(fallLeft<=0)mesh(gear);}else if(k.teeth!=null)toTeeth=0;
        if(!Double.isNaN(rpmIn)&&rpm!=rpmIn){
            boolean fall=fallLeft>0&&rpm<rpmIn-FALL||!dct&&sinceLast>0&&(rpmIn-rpm)/sinceLast>5000&&pedalIn>.5&&rpmIn>3000;   // a manual's number is worked out, too late
            if(fall){fallLeft=0;if(pending>0){mesh(pending);pending=0;}
                double p=Math.max(pedalIn,pedal);if(hold<=0&&p>.15&&rpmIn>1800){cutT=0;relit=false;strength=p;cutDepth=.25+.5*p;hold=SHIFT_HOLD;cuts++;}}}
        if(pedalIn>.2&&pedal<.05){windowLen=3.5*len;window=windowLen;wait=k.lo/2;}
        if(pedal>.1)window=0;
        limiting=limiter>0&&rpm>=redline*EngineSynth.LIMIT_AT&&pedal>EngineSynth.LIMIT_PEDAL;
        rpmIn=rpm;pedalIn=pedal;
    }
    private void mesh(int g){if(k.teeth==null)return;toTeeth=k.teeth[Math.min(g,k.teeth.length)-1];if(teeth==0)teeth=toTeeth;}
    /** 런치 소리 on or off: eased both ways. */
    void launch(boolean on){launch=on;}

    /** One firing: the thumps are counted in them. */
    void fire(double rpm,double pedal){
        if(own)breathTo+=(random()*2-1-breathTo)*.3;
        if(wait>1){wait--;return;}
        boolean go=launch&&launchMix>.9||window>0&&pedal<.05&&rpm>POP_END;
        if(!go||popRate<=0||cutT>=0){wait=1;return;}
        double thin=launch?0:Math.max(0,Math.min(1,(POP_FULL-rpm)/(POP_FULL-POP_END))),r=random();
        wait=(int)((k.lo+(k.hi-k.lo)*random())*(1+3*thin)/Math.min(2,popRate));
        strike(k.pop*(.4+.6*r*r)*(1-.7*thin)*(launch?.8:.45+.55*Math.min(1,window/windowLen*1.6)));
    }

    /** One sample: the rpm the ear gets. motor, extra and load are set for it. */
    double step(double rpm,double pedal){
        double t=dt;hold-=t;if(fallLeft>0&&(fallLeft-=t)<=0&&pending>0){mesh(pending);pending=0;}   // no fall came: the number was the shift
        if(window>0)window-=t;
        double cut=0;
        if(cutT>=0){cut=cutDepth*(cutT<.07?ease(cutT/.014):1-ease((cutT-.07)/(CUT_S-.07)));
            if(!relit&&cutT>=.07){relit=true;if(k.shiftPop>0&&popRate>0&&strength>.4)strike(k.shiftPop*(.5+.5*strength)*Math.min(1.3,popRate));}
            if((cutT+=t)>=CUT_S)cutT=-1;}
        if(limiting){if((limitLeft-=t)<=0){cutting=!cutting;limitLeft=(cutting?.028:.026)+.012*random();}}else{cutting=false;limitLeft=0;}
        limit+=((cutting?.7*Math.min(1,limiterVol):0)-limit)*fast;
        double heard=rpm;load=pedal;
        if(blipT>=0){double u=blipT/BLIP_S;load=Math.max(load,k.blip*(u<.3?ease(u/.3):1-ease((u-.3)/.7)));if((blipT+=t)>=BLIP_S)blipT=-1;}
        if(launch||launchMix>1e-4){
            launchMix+=((launch?1:0)-launchMix)*slow;launchT+=t;if(launchT>1)launchT-=1;
            double sway=sine(launchT*11);heard=rpm+(Math.max(rpm,LAUNCH_RPM+45*sway)-rpm)*launchMix;load=Math.max(load,(.34+.06*sway)*launchMix);
        }else launchMix=0;
        double x=0;
        for(int i=0;i<at.length;i++)if(at[i]>=0){float[] w=thump[which[i]];x+=w[at[i]]*loud[i];if(++at[i]>=w.length)at[i]=-1;}
        extra=x*2.1;motor=(1-cut)*(1-limit);
        if(k.teeth!=null){
            teeth+=((toTeeth>0?toTeeth:teeth)-teeth)*slow*4;turns+=heard*teeth/60*t;if(turns>=1)turns-=(int)turns;
            double up=ease((heard-1200)/2200);
            if(up>0&&toTeeth>0)extra+=k.whine*up*(.45+.55*load)*(1-.6*cut)*(sine(turns)+.42*sine(2*turns+.1));}
        if(own){heard+=PITCH;Body b=k.body;
            breath+=(breathTo-breath)*slow*3;level=b.level*(b.noPedal+(1-b.noPedal)*load)*(b.noSpeed+(1-b.noSpeed)*Math.min(1,heard/6500))*(1+.16*breath)*(1+.4*launchMix);
            if(b.cam){cam+=((camOn?1:0)-cam)*(camOn?camIn:camOut);level*=1+cam*(.53+.45*Math.max(0,Math.min(1,1-(heard-PITCH-CAM_IN)/700)));}}   // the changeover is the loudest, over 700 rpm
        return heard;
    }
    /** The engine itself of these two, at a phase of 720 degrees (0..2 pi). */
    double tone(double phase,double heard){
        float[][] t=k.body.t;double x=phase*(CYCLE/(2*Math.PI));if(x>=CYCLE)x=0;
        if(!k.body.cam)return dull+=(read(t[0],x)+read(t[1],x)*(.05+.95*ease((heard-2400)/1800))-dull)*darkK;
        double w=ease((heard-1300)/1200)*(1-(1-load)*(1-load)),lo=read(t[1],x);
        return (1-w)*read(t[0],x)+w*(lo+(read(t[2],x)-lo)*cam);
    }
}
