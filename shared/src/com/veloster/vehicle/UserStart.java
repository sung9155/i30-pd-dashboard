package com.veloster.vehicle;

/** Sound-only launch (WHINE) and high RPM limiter (WHINE/V8). */
final class UserStart {
    static final int OFF=0,WAIT=1,POP=2,OUT=3,HIGH=4,IN=5,DRIVE=6;
    static final double RELEASE_SECONDS=.20;
    private final boolean v8;
    private final double dt;
    private final int seed;
    private int rng;
    int state=OFF,launchHits,limitHits,driveHits;
    boolean limitActive,cut,neutral,active,driveTail,joining,real;
    private double raw,elapsed,base=830,joinAge,joinStart,launchAge;
    private double limitDue,cutMix,cutDepth,releaseStart,releaseAge=RELEASE_SECONDS;
    private final Pop limiter;
    double audibleBase=830,motor=1,extra;
    UserStart(double rate,boolean v8){
        this.v8=v8;dt=1/rate;seed=v8?0x616d7258:0x54435234;rng=seed;
        limiter=new Pop(v8,dt);
    }
    double random(){int x=rng;x^=x<<13;x^=x>>>17;x^=x<<5;rng=x;return (x>>>8)/16777216.;}
    private static double smooth(double q){q=Math.max(0,Math.min(1,q));return q*q*(3-2*q);}
    boolean recovering(){return !limitActive&&releaseAge<RELEASE_SECONDS;}
    double recoveryProgress(){return Math.min(1,releaseAge/RELEASE_SECONDS);}
    void reset(){abort();limitActive=cut=false;limitDue=cutMix=releaseStart=0;releaseAge=RELEASE_SECONDS;limitHits=launchHits=driveHits=0;rng=seed;limiter.clear();motor=1;extra=0;}
    void abort(){state=OFF;active=driveTail=joining=false;launchAge=0;}
    void apply(UserLaunch.Output o){
        if(v8||o==null){abort();return;}
        if(o.driveSelectedNow&&active){
            active=false;joining=true;joinAge=0;joinStart=base;state=DRIVE;
        }else if(o.mode!=UserLaunch.Mode.NORMAL_ENGINE){
            if(!active){abort();active=true;state=WAIT;elapsed=launchAge=0;}
        }else if(!o.driveLive||!joining)abort();
    }
    void input(double measured,double pedal,int gear,boolean running,double redline,boolean limiterEnabled){
        real=running&&!Double.isNaN(measured)&&!Double.isInfinite(measured);raw=real?measured:830;neutral=gear<=0;
        if(!real){abort();limitActive=cut=false;cutMix=0;releaseAge=RELEASE_SECONDS;limiter.clear();return;}
        if(active&&!neutral)abort();
        boolean want=limiterEnabled&&pedal>.35&&raw>=redline-50;
        if(want&&!limitActive){limitDue=0;cut=false;releaseAge=RELEASE_SECONDS;}
        if(!want&&limitActive){cut=false;limitDue=0;releaseStart=cutMix;releaseAge=0;}
        limitActive=want;
    }
    /** Common pitch and motor envelope, applied to WHINE engine and gearbox. No launch pops. */
    double step(double filtered){
        if(!active&&!joining&&!limitActive&&!recovering()&&!limiter.alive()){
            state=OFF;audibleBase=base=filtered;cutMix=0;motor=1;extra=0;return filtered;
        }
        double launchGate=1;
        if(active){
            // Hold launch tone around 3300 virtual RPM (+500 existing calibration).
            // Actual N revs above the launch floor still follow the driver.
            double blend=smooth(elapsed/.30);
            double target=Math.max(raw,3300);
            if(elapsed<.80)target=Math.max(target,3450-150*smooth((elapsed-.30)/.50));
            double chatter=(.5+.5*Math.sin(2*Math.PI*14*launchAge));
            double wobbleGain=smooth((elapsed-.30)/.20)*smooth((3400-raw)/100.);
            base=filtered+(target-filtered)*blend-65*chatter*wobbleGain;
            launchGate=1-.32*chatter*wobbleGain;
            state=elapsed<.5?WAIT:(raw>3400?HIGH:POP);
            elapsed+=dt;launchAge+=dt;
        }else if(joining){
            joinAge+=dt;double length=filtered>=joinStart?1.:2.;
            base=joinStart+(filtered-joinStart)*smooth(joinAge/length);
            if(joinAge>=length){joining=false;state=OFF;base=filtered;}
        }else base=filtered;

        if(limitActive){
            if(limitDue<=0){
                cut=!cut;
                if(cut){
                    limitHits++;cutDepth=(v8?.62:.78)+.09*random();
                    limitDue=v8?.038+.017*random():.024+.013*random();
                    double gain=.62+.32*random();
                    double jitter=random();
                    // Preserve normal driving limiter exhaust timbre, but no exhaust
                    // explosions at all while the WHINE launch mode is armed.
                    if(!active)limiter.strike(gain,jitter,true);
                }else limitDue=v8?.034+.022*random():.020+.014*random();
            }
            limitDue-=dt;
            // Maintain a small run-phase attenuation so release is a continuous
            // fade even when the input crosses the threshold during the run phase.
            cutMix+=((cut?cutDepth:.12)-cutMix)*Math.min(1,dt/(cut?.0025:.005));
        }else if(recovering()){
            releaseAge=Math.min(RELEASE_SECONDS,releaseAge+dt);
            cutMix=releaseStart*(1-smooth(releaseAge/RELEASE_SECONDS));
        }else {cut=false;cutMix=0;}
        motor=(1-cutMix)*launchGate;
        // WHINE engine and gear mesh share this instantaneously modulated pitch.
        audibleBase=base-(v8?0:160*cutMix);
        extra=limiter.step(random())*(recovering()?1-smooth(releaseAge/RELEASE_SECONDS):1);
        if(active){limiter.clear();extra=0;}
        return audibleBase;
    }
    /** Distinct transient resonances, not borrowed from RALLY. */
    private static final class Pop {
        final boolean v8;final double dt;
        double age=1,gain,phase,phase2,phase3,low,mid,f1,f2,f3,duration,decay,edgeDecay;
        Pop(boolean v8,double dt){this.v8=v8;this.dt=dt;}
        boolean alive(){return age<duration;}
        void clear(){age=1;duration=0;low=mid=0;}
        void strike(double g,double jitter,boolean lim){
            age=0;gain=g*(lim?.76:1);phase=phase2=phase3=0;
            f1=(v8?76:170)*(.90+.20*jitter);
            f2=(v8?145:405)*(.93+.14*jitter);
            f3=(v8?460:1380)*(.93+.14*jitter);
            duration=v8?(lim?.092:.125):(lim?.054:.074);
            decay=v8?(lim?36:27):(lim?62:47);edgeDecay=v8?105:160;
        }
        double step(double rnd){
            if(!alive())return 0;
            double nz=2*rnd-1;low+=(nz-low)*(v8?.12:.22);mid+=(nz-mid)*.44;
            phase+=2*Math.PI*f1*dt;phase2+=2*Math.PI*f2*dt;phase3+=2*Math.PI*f3*dt;
            double a=Math.min(1,age/.0011),body=Math.exp(-age*decay);
            double edge=Math.exp(-age*edgeDecay);
            double pressure=v8?(.92*Math.sin(phase)+.63*Math.sin(phase2)+.25*low):(.58*Math.sin(phase)+.40*Math.sin(phase2)+.20*low);
            double crack=(v8?.31:.64)*(mid-low)+(v8?.16:.36)*Math.sin(phase3);
            double out=gain*a*(pressure*body+crack*edge);age+=dt;return out;
        }
    }
}
