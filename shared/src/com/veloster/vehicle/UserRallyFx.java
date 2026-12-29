package com.veloster.vehicle;

/** RALLY-only audible effects; input telemetry is read-only. Time advances in audio samples. */
public final class UserRallyFx {
    private final double dt;
    /**
     * Shared rally launch exhaust impact (113/242/455 Hz pressure, 39/73 s^-1
     * decay, aggressive broadband edge and 57 ms natural tail). The calling
     * scheduler owns timing, random strength and the 300 ms gate.
     * Each context uses independent filter state; no shared phase or RNG.
     */
    static final class PopVoice {
        static final double DURATION=.057;
        private final double lpK;
        private double lp;
        PopVoice(double rate){lpK=1-Math.pow(.89,11025./rate);}
        void reset(){lp=0;}
        // Identical per-impact loudness distribution for launch and road ALS.
        static double randomGain(double u){return .50+1.30*u*u;}
        static double smooth(double x){x=Math.max(0,Math.min(1,x));return x*x*(3-2*x);}
        static double knee(double x,double a,double b){
            double v=Math.abs(x);if(b<=0)return 0;
            return v<=a?x:Math.copySign(a+(b-a)*Math.tanh((v-a)/(b-a)),x);
        }
        double sample(double age,double nz,double gain){return sample(age,nz,gain,1);}
        // Body boost affects 113/242 Hz pressure only, not broadband crack.
        double sample(double age,double nz,double gain,double bodyGain){
            if(age<0||age>=DURATION||gain<=0)return 0;
            lp+=(nz-lp)*lpK;
            double impact=Math.exp(-age*39)*Math.min(1,age/.0007);
            double crack=Math.exp(-age*73)*Math.min(1,age/.0005);
            double tone=1.50*bodyGain*(.29*Math.sin(2*Math.PI*113*age)+.28*Math.sin(2*Math.PI*242*age))
                       +.19*Math.sin(2*Math.PI*455*age);
            double edge=(nz-lp)*.45*1.80;
            double cap=.72*gain;
            return knee(gain*(impact*tone+crack*edge)*2.50,.38*cap,cap)
                    *smooth((DURATION-age)/.012);
        }
        static double duck(double age){return age<0?1:1-.25*smooth(Math.min(age/.0008,(.03-age)/.007));}
        static double mix(double base,double pop){
            if(pop==0)return base;
            double y=base+pop;if(Math.abs(y)<=.80)return y;
            double knee=Math.max(.80,Math.copySign(1.,y)*base),room=1-knee;
            if(room<=1e-9)return Math.copySign(1.,y);
            double over=Math.abs(y)-knee;
            return over<=0?y:Math.copySign(knee+room*over/(room+over),y);
        }
    }
    /** V8: 12/15/9 V8 firings per pop, with an RPM-dependent
     * sparse tail below 2500 actual RPM. For an I4, 2 firings/rev vs 4 for
     * V8, so the identical count has twice the time period at equal pitch RPM.
     * Shuffle each three-count group to retain RALLY's random cadence; gain,
     * BOV and surge keep independent stochastic processes. */
    static final class PopCadence {
        private final int seed;
        private int rng, pos=3;
        private final int[] counts={12,15,9};
        PopCadence(int seed){this.seed=seed;reset();}
        void reset(){rng=seed;pos=3;counts[0]=12;counts[1]=15;counts[2]=9;}
        private double random(){int x=rng;x^=x<<13;x^=x>>>17;x^=x<<5;rng=x;return (x>>>8)/16777216.;}
        static double taper(double actualRpm){return Math.max(0,Math.min(1,(TAPER_RPM-actualRpm)/(TAPER_RPM-TRIGGER_RPM)));}
        static double meanCount(double rpm){double t=taper(rpm);return 12+t*(10+46*t);}
        int next(double actualRpm){
            if(pos>=3){
                for(int i=2;i>0;i--){int j=(int)(random()*(i+1));int t=counts[i];counts[i]=counts[j];counts[j]=t;}
                pos=0;
            }
            int base=counts[pos++];double t=taper(actualRpm);
            return base+(int)Math.round(t*(10+46*t)*(.35+1.30*random()));
        }
        static double firingRate(double soundRpm){return Math.max(300,soundRpm)/30.;}
        static double seconds(double count,double soundRpm){return count/firingRate(soundRpm);}
    }
    private final PopVoice alsVoice;
    private final PopCadence alsCadence=new PopCadence(0x49323034);
    private boolean alsStarted;
    public int lastAlsFireCount;
    private double popReturn, popDuck=1;
    public double popReturn(){return popReturn;}
    public double popDuck(){return popDuck;}
    // v9.6: halve the BOV onset-to-onset period without raising whistle pitch.
    private static final double BOV_TIME_SCALE=.5;
    // Replacement for the legacy fixed 1-3 BOV sequence and endless surge.
    public static final double AIR_FADE_SECONDS=3.0;
    public static final int AIR_MIN_COUNT=2, AIR_MAX_COUNT=5;
    // A positive pedal reading stops air effects, even <=12% where ALS can still run.
    public static final double AIR_PEDAL_MAX=0.0;
    // rally only. Leave the original engine, shift and ALS bus untouched.
    // Feed just the original lift whistle and flutter into a parallel return.
    // Compensation is measured after the drive saturation of the RALLY preset.
    public static final double BOV_BOOST_DB = 6.0;
    public static final double BOV_LEVEL_SCALE=.20; // prior requested -80% amplitude, including parallel return
    public static final double SURGE_BOOST_DB = 10.0;
    private static final double BOV_RETURN = .76*(Math.pow(10.,BOV_BOOST_DB/20.)-1);
    private static final double SURGE_RETURN = .68*(Math.pow(10.,SURGE_BOOST_DB/20.)-1);
    private double airReturn;
    double airReturn() { return airReturn; }
    // Mix at the engine's post-drive gain. Do not modify the base track when
    // there is no return, and do not push an existing saturated peak higher.
    double mixAir(double base,double gain){
        if(airReturn==0 || gain<=0)return base;
        double y=base+airReturn*gain;
        if(Math.abs(y)<=.80)return y;
        double knee=Math.max(.80,Math.copySign(1.,y)*base);
        double room=1.-knee;
        if(room<=1e-9)return Math.copySign(1.,y);
        double over=Math.abs(y)-knee;
        if(over<=0)return y;
        return Math.copySign(knee+room*over/(room+over),y);
    }
    private int rng=0x59c3397b;
    private boolean armed, active;
    // All trigger/stop decisions use vehicle RPM, never the +500 sound RPM.
    public static final double TRIGGER_RPM=1500.0, TAPER_RPM=2500.0, PEDAL_MAX=.12, FADE_SECONDS=.30;
    public static final double BODY_BOOST_DB=4.5, BODY_BOOST_SECONDS=.35;
    private static final double BODY_BOOST_GAIN=Math.pow(10,BODY_BOOST_DB/20);
    private double bodyRemaining, strengthSmoothed=1;
    private final double strengthK;
    public double downshiftBodyGain(){
        return 1+(BODY_BOOST_GAIN-1)*PopVoice.smooth(bodyRemaining/BODY_BOOST_SECONDS);
    }
    public int coastDownshifts;
    // No speed/boost/previous pedal qualification for ALS. Air effects use a separate one-shot coast clock.
    private static double rpmWeight(double rpm){
        return 1-PopCadence.taper(rpm);
    }
    /** V8 pressure taper: full at 2500+, zero at 1500.
     * Keep the independently randomized per-hit gain. Only the RPM-dependent
     * reference strength changes; accelerator-release time fade is separate. */
    public double rpmStrength(){
        double t=PopCadence.taper(measuredRpm);
        return (1-t)*(1+.60*t);
    }
    public double smoothedRpmStrength(){return strengthSmoothed;}
    public double intervalScale(){return 2-rpmWeight(measuredRpm);}
    private double measuredRpm, fadeLevel, fadeFrom, fadeTo, fadeAge=FADE_SECONDS;
    // Separate pressure gate from the BOV/surge fade: after a stop, individual
    // pop gains stay at the last active level, while the firing clock slows.
    private double popGate,popFadeFrom,exitClockRate,previousClockRate;
    // Once the lower RPM boundary was crossed, don't schedule another
    // residual impact until the genuine active condition returns.
    private boolean rpmExit;
    public double popGate(){return popGate;}
    public boolean spacingFadeActive(){return active&&fadeTo==0&&alsStarted;}
    public double spacingScale(){
        if(!spacingFadeActive())return 1;
        double u=Math.max(0,Math.min(1,fadeAge/FADE_SECONDS));
        // Progressive density reduction, not an extra ending burst.
        return 1+4*u*u;
    }
    public double fadeLevel(){return fadeLevel;}
    public boolean targetActive(){return fadeTo>0;}
    private void setFade(boolean on){
        double target=on?1:0;
        if(target==fadeTo)return; // repeated telemetry must not restart the ramp
        // Keep the already-running firing-count scheduler, not a separate
        // final volley. Cap the exit clock to prevent a rising RPM on throttle
        // reapplication from tightening the fading pulse spacing.
        if(on){
            alsWait=Math.max(alsWait,.025*PopCadence.firingRate(measuredRpm));
            popFadeFrom=popGate;
        }else{
            exitClockRate=previousClockRate>0?previousClockRate:PopCadence.firingRate(measuredRpm);
        }
        fadeFrom=fadeLevel;fadeTo=target;fadeAge=0;
    }
    private void advanceFade(){
        if(fadeAge<FADE_SECONDS){
            fadeAge=Math.min(FADE_SECONDS,fadeAge+dt);
            if(fadeAge+1e-9>=FADE_SECONDS)fadeAge=FADE_SECONDS;
            double u=fadeAge/FADE_SECONDS;
            // Sine ease-in gives the short initial BOV pulse audible headroom.
            // On reversal, begin at the current gain, never jump to 0 or 1.
            double k=Math.sin(Math.PI*.5*u);
            fadeLevel=fadeFrom+(fadeTo-fadeFrom)*k;
            if(fadeTo>0)popGate=popFadeFrom+(1-popFadeFrom)*k;
        }else{fadeLevel=fadeTo;if(fadeTo>0)popGate=1;}
    }
    private boolean airArmed,airUsedThisCoast,airBovEnabled;
    private double airAge=AIR_FADE_SECONDS;
    private final double[] bovOnsets=new double[AIR_MAX_COUNT],surgeOnsets=new double[AIR_MAX_COUNT];
    private int bovPlan,surgePlan,bovIndex,surgeIndex;
    private int bovRng=0x43c20b01,surgeRng=0x20d3c902;
    private double bovAge=-1,bovLen,bovGain,bovHz,bovPhase,bovLp;
    private double bovPressureFast,bovPressureSlow;
    private final double bovPressureFastK,bovPressureSlowK;
    public static final double BOV_EARLY_SECOND_MIN=.065,BOV_EARLY_SECOND_MAX=.130;
    public static final double BOV_ATTACK_SECONDS=.0012;
    public boolean airActive(){return airAge<AIR_FADE_SECONDS;}
    public double airElapsed(){return airAge;}
    public int plannedBovCount(){return bovPlan;}
    public int plannedSurgeCount(){return surgePlan;}
    public int emittedBovCount(){return bovIndex;}
    public int emittedSurgeCount(){return surgeIndex;}
    public double nextBovOnset(){return airActive()&&bovIndex<bovPlan?bovOnsets[bovIndex]:-1;}
    public double nextSurgeOnset(){return airActive()&&surgeIndex<surgePlan?surgeOnsets[surgeIndex]:-1;}
    private double bovRandom(){
        int x=bovRng;x^=x<<13;x^=x>>>17;x^=x<<5;bovRng=x;return (x>>>8)/16777216.;
    }
    private double surgeRandom(){
        int x=surgeRng;x^=x<<13;x^=x>>>17;x^=x<<5;surgeRng=x;return (x>>>8)/16777216.;
    }
    private void stopAir(){
        airAge=AIR_FADE_SECONDS;bovAge=surgeAge=-1;airBovEnabled=false;airReturn=0;
    }
    private int makeAirPlan(double[] onsets,boolean bov){
        int count=AIR_MIN_COUNT+(int)((bov?bovRandom():surgeRandom())*(AIR_MAX_COUNT-AIR_MIN_COUNT+1));
        if(bov){
            // One or two initial pressure releases, beginning on the very
            // first zero-pedal audio sample. Included in the 2-5 total.
            onsets[0]=0;
            int early=bovRandom()<.50?2:1;
            if(early==2)onsets[1]=BOV_EARLY_SECOND_MIN+
                    (BOV_EARLY_SECOND_MAX-BOV_EARLY_SECOND_MIN)*bovRandom();
            if(early==count)return count;
            double last=1.30+1.52*bovRandom(),first=onsets[early-1],sum=0;
            for(int i=early;i<count;i++){
                sum+=(.65+.70*bovRandom())*(1+.35*(i-early));
                onsets[i]=sum;
            }
            for(int i=early;i<count;i++)onsets[i]=first+(last-first)*onsets[i]/sum;
            return count;
        }
        double first=.055+.125*surgeRandom();
        double last=1.30+1.52*surgeRandom();
        onsets[0]=first;
        double sum=0;
        for(int i=1;i<count;i++){
            sum+=(.65+.70*surgeRandom())*(1+.35*(i-1));
            onsets[i]=sum;
        }
        for(int i=1;i<count;i++)onsets[i]=first+(last-first)*onsets[i]/sum;
        return count;
    }
    private void startAir(boolean withBov){
        airUsedThisCoast=true;airBovEnabled=withBov;airAge=0;
        bovIndex=surgeIndex=0;
        bovPlan=withBov?makeAirPlan(bovOnsets,true):0;
        surgePlan=makeAirPlan(surgeOnsets,false);
        bovAge=surgeAge=-1;bovLp=bovPressureFast=bovPressureSlow=surgeLp1=surgeLp2=0;
        lastBovCount=0;
    }
    private double alsAge=-1,alsWait,alsGain,alsLp;
    private double surgeAge=-1,surgeGain,surgeLen,surgeLp1,surgeLp2;
    private double tail,last;
    public int releases,bovPulses,alsPulses,surgePulses;
    public int lastBovCount;
    public double lastAlsInterval,lastAlsGain,lastSurgeInterval,lastSurgeGain,lastBovGain,lastBovInterval;
    public UserRallyFx(double rate){
        dt=1/rate;strengthK=1-Math.exp(-dt/.030);alsVoice=new PopVoice(rate);
        bovPressureFastK=1-Math.exp(-2*Math.PI*Math.min(7200,.40*rate)*dt);
        bovPressureSlowK=1-Math.exp(-2*Math.PI*1250*dt);
    }
    private double random(){int x=rng;x^=x<<13;x^=x>>>17;x^=x<<5;rng=x;return (x>>>8)/16777216.0;}
    private double range(double a,double b){return a+(b-a)*random();}
    public boolean active(){return active;}
    public String stage(){return !active?"OFF":(airActive()?"ALS_AIR":"ALS_SURGE");}
    public void cancel(){
        airReturn=popReturn=0;popDuck=1;alsVoice.reset();alsStarted=false;
        if(active)tail=last;
        active=false;armed=false;rpmExit=false;bodyRemaining=0;alsAge=-1;last=0;strengthSmoothed=1;stopAir();airArmed=airUsedThisCoast=false;
        fadeLevel=fadeFrom=fadeTo=popGate=popFadeFrom=exitClockRate=previousClockRate=0;fadeAge=FADE_SECONDS;
    }
    public void reset(){cancel();tail=0;releases=bovPulses=alsPulses=surgePulses=lastAlsFireCount=coastDownshifts=0;rng=0x59c3397b;bovRng=0x43c20b01;surgeRng=0x20d3c902;bovPlan=surgePlan=bovIndex=surgeIndex=0;lastBovCount=0;alsCadence.reset();}
    /** Limiter is a hard sound isolation, not a coast stop: no end volley. */
    public void suppressForLimiter(boolean driveEligible){cancel();tail=last=0;armed=airArmed=driveEligible;}
    private void startSequence(){
        // ALS pressure envelope and random firing-count clock remain independent
        // of the BOV/surge schedule; neither air layer delays the first pop.
        if(active)tail=last;else tail=0;
        active=true;releases++;alsStarted=false;
        alsAge=-1;alsWait=0;alsLp=0;
    }
    public void update(double rpm,double pedal,boolean eligible){update(rpm,pedal,eligible,false);}
    public void update(double rpm,double pedal,boolean eligible,boolean downshift){
        if(!eligible||!UserShift.finite(rpm)||!UserShift.finite(pedal)){
            // Launch/N/invalid telemetry remains hard-isolated.
            cancel();tail=0;return;
        }
        final double oldRpm=measuredRpm;
        measuredRpm=rpm;
        // Rescale time remaining, including a rev-matched RPM increase
        // arriving in a later CAN frame. Don't retrigger an existing pulse.
        // On a fading exit, do not let renewed rising RPM compress a
        // pending gap. A deceleration is still allowed to lengthen it.
        if(alsWait>0){
            double ratio=PopCadence.meanCount(rpm)/PopCadence.meanCount(oldRpm);
            boolean resume=pedal<=PEDAL_MAX&&rpm>TRIGGER_RPM;
            alsWait*=resume?ratio:Math.max(1,ratio);
            if(resume&&oldRpm<TAPER_RPM&&rpm>=TAPER_RPM)alsWait=Math.min(alsWait,12);
        }
        boolean pedalOff=pedal<=PEDAL_MAX;
        boolean freshLift=pedalOff&&armed;
        armed=!pedalOff;
        // Air has its own zero-pedal gate; even a 1% reapplication clears the
        // active samples AND future events at the next telemetry update.
        if(pedal>AIR_PEDAL_MAX){
            stopAir();airArmed=true;airUsedThisCoast=false;
        }else if(rpm<=TRIGGER_RPM){
            stopAir();airArmed=false;
        }else if(!airUsedThisCoast){
            // A direct coast input can begin surge, but BOV requires a lift.
            startAir(airArmed);airArmed=false;
        }
        boolean wanted=pedalOff&&rpm>TRIGGER_RPM;
        if(wanted)rpmExit=false;
        else if(rpm<=TRIGGER_RPM)rpmExit=true;
        if(wanted){
            if(!active||freshLift){startSequence();strengthSmoothed=rpmStrength();}
            else if(fadeTo==0&&alsStarted){
                // Resume the firing-count scheduler after a smooth reversal.
                alsWait=Math.min(alsWait,.025*PopCadence.firingRate(rpm));
            }
        }
        if(pedalOff&&downshift){bodyRemaining=BODY_BOOST_SECONDS;coastDownshifts++;}
        setFade(wanted);
    }
    /** Reuses the existing engine noise stream and pressure/whistle timbres. No allocations in the audio loop. */
    public double step(double nz,double bovVol,double alsVol,double turboVol){
        return step(nz,bovVol,alsVol,turboVol,measuredRpm);
    }
    // The clock follows synthesized firing frequency, while thresholds and
    // V8-derived sparse-tail taper always use actual telemetry RPM.
    public double step(double nz,double bovVol,double alsVol,double turboVol,double soundRpm){
        final double firingRate=PopCadence.firingRate(soundRpm);
        previousClockRate=firingRate;
        airReturn=popReturn=0;popDuck=1;
        final double bodyGain=downshiftBodyGain();
        bodyRemaining=Math.max(0,bodyRemaining-dt);
        // Keep the last randomized reference level on pedal reapplication.
        // At the V8 RPM cutoff, existing impact tails may finish but the
        // reference strength tends to zero (30 ms dezipper, no new hits).
        if(fadeTo>0||rpmExit)strengthSmoothed+=((rpmExit?0:rpmStrength())-strengthSmoothed)*strengthK;
        if(!active){
            if(tail==0)return 0;double v=tail;tail*=Math.exp(-dt/.001);if(Math.abs(tail)<1e-5)tail=0;
            return v;
        }
        advanceFade();
        if(fadeTo==0&&fadeAge>=FADE_SECONDS){
            // Zero is reached exactly at the end of the 0.3 s ramp.
            active=false;alsAge=-1;stopAir();last=tail=0;alsStarted=false;bodyRemaining=0;popGate=popFadeFrom=0;
            return 0;
        }
        double s=0;
        if(airActive()){
            double remaining=AIR_FADE_SECONDS-airAge;
            double b=0,f=0;
            if(airBovEnabled&&bovIndex<bovPlan&&airAge+1e-9>=bovOnsets[bovIndex]){
                bovPulses++;lastBovCount++;bovAge=0;bovPhase=0;bovPressureFast=bovPressureSlow=0;
                int i=bovIndex++;
                lastBovInterval=i+1<bovPlan?bovOnsets[i+1]-bovOnsets[i]:remaining;
                bovLen=Math.min(Math.min(BOV_TIME_SCALE*(.095+.095*bovRandom()),.90*lastBovInterval),remaining);
                lastBovGain=bovGain=.85+.90*bovRandom();bovHz=2600+1600*bovRandom();
            }
            if(surgeIndex<surgePlan&&airAge+1e-9>=surgeOnsets[surgeIndex]){
                surgePulses++;surgeAge=0;
                int i=surgeIndex++;
                lastSurgeInterval=i+1<surgePlan?surgeOnsets[i+1]-surgeOnsets[i]:remaining;
                lastSurgeGain=surgeGain=.45+1.05*surgeRandom();
                surgeLen=Math.min(Math.min(.035+.025*surgeRandom(),.90*lastSurgeInterval),remaining);
            }
            if(bovAge>=0){
                double a=bovAge/bovLen;
                double env=Math.min(1,bovAge/(.006*BOV_TIME_SCALE))*Math.pow(Math.max(0,1-a),1.4);
                bovPhase+=2*Math.PI*Math.min(bovHz*(1-.32*a),.42/dt)*dt;
                if(bovPhase>2*Math.PI)bovPhase-=2*Math.PI;
                bovLp+=(nz-bovLp)*.23;
                // Sharp high-pressure "PSHH": 1.2 ms attack and a band-
                // emphasized broadband discharge with a fast pressure decay.
                // Preserve the original descending whistle and its control.
                bovPressureFast+=(nz-bovPressureFast)*bovPressureFastK;
                bovPressureSlow+=(nz-bovPressureSlow)*bovPressureSlowK;
                double pressureEnv=Math.min(1,bovAge/BOV_ATTACK_SECONDS)
                        *Math.exp(-2.0*a)*PopVoice.smooth((bovLen-bovAge)/.010);
                double pressure=2.35*(bovPressureFast-bovPressureSlow)
                        +.48*(nz-bovPressureFast);
                b=bovGain*(env*(.58*Math.sin(bovPhase)+.24*(nz-bovLp))
                        +pressureEnv*pressure)*bovVol*BOV_LEVEL_SCALE;
                bovAge+=dt;if(bovAge>=bovLen)bovAge=-1;
            }
            if(surgeAge>=0){
                double a=surgeAge/surgeLen,env=Math.sin(Math.PI*Math.min(1,a));
                surgeLp1+=(nz-surgeLp1)*.085;surgeLp2+=(surgeLp1-surgeLp2)*.085;
                f=surgeGain*env*(surgeLp2*2.4+.18*Math.sin(2*Math.PI*(720*surgeAge-1500*surgeAge*surgeAge)))*turboVol;
                surgeAge+=dt;if(surgeAge>=surgeLen)surgeAge=-1;
            }
            // Randomized sparse intervals; existing individual randomized loudness
            // and 20% BOV amplitude are not ramped down across the window.
            // BOV attack follows pedal release, not the 300 ms ALS fade.
            s=b+f*fadeLevel;
            airReturn=b*BOV_RETURN+f*SURGE_RETURN*fadeLevel;
            airAge=Math.min(AIR_FADE_SECONDS,airAge+dt);
            if(airAge+1e-9>=AIR_FADE_SECONDS)stopAir();
        }
        boolean spacingFade=spacingFadeActive();
        boolean allowHit=fadeTo>0||(!rpmExit&&spacingFade&&fadeAge+PopVoice.DURATION+dt<=FADE_SECONDS);
        double pulseRate=spacingFade?Math.min(firingRate,exitClockRate)/spacingScale():firingRate;
        if(allowHit&&(alsWait-=dt*pulseRate)<=0){
            alsAge=0;alsStarted=true;alsPulses++;alsGain=PopVoice.randomGain(random());
            lastAlsGain=alsGain*strengthSmoothed;
            lastAlsFireCount=alsCadence.next(measuredRpm);
            alsWait=Math.max(0,alsWait+lastAlsFireCount);
            lastAlsInterval=lastAlsFireCount/Math.max(1e-9,pulseRate);
        }
        if(alsAge>=0){
            popReturn=alsVoice.sample(alsAge,nz,alsGain*alsVol*strengthSmoothed,bodyGain);
            if(alsGain*alsVol>0)popDuck=1-(1-PopVoice.duck(alsAge))*popGate;
            alsAge+=dt;if(alsAge>=PopVoice.DURATION)alsAge=-1;
        }
        popReturn*=popGate;
        s+=popReturn;
        // Declick a rapidly renewed lift without restarting the fade level.
        if(tail!=0){s+=tail;tail*=Math.exp(-dt/.001);if(Math.abs(tail)<1e-5)tail=0;}
        // Never carry an air sample in the ALS declick tail on pedal-on.
        last=popReturn;return s;
    }
}
