package com.veloster.vehicle;

/** 2.0 turbo with straight-cut gears. A 사용자 기여 engine sound by 인치범, as received: only the names were changed, not a number of it. UserSynthTest holds its samples, so a change here is a change of the sound. */
public final class UserWhine {
    public static final int RATE=11025;   // 11.025 kHz: engine content is under ~5 kHz, and the head unit cannot afford 22 kHz of synthesis
    /** Audio profile, scoped to the WHINE voice. Never writes to the vehicle profile. */
    public static final int WHINE_ENGINE=11;
    public static final int WHINE_MAX_RPM=6500;
    /** Add once, after input filtering. This is an offset in rpm, not a speed multiplier. */
    public static final int WHINE_SOUND_OFFSET_RPM=500;
    // WHINE V16. These are unshifted vehicle inputs. The lower RPM limit is exclusive.
    public static final int WHINE_LIFT_MIN_RPM=1500;
    public static final double WHINE_LIFT_MAX_PEDAL=.12;
    // +2 dB on the straight-cut mesh throughout the drive, before output compression.
    public static final double WHINE_MESH_GAIN=1.2589254117941673;
    public double soundRedline(double fallback){return p.sequential?redline:fallback;}
    static final double PUNCH=3;   // weight of the 3x band next to the thump (burble about 80 % below 150 Hz)

    /**
     * Fast tanh-like soft clip, |out| < 1. The audio thread runs this twice per sample; on this head unit Math.tanh
     * was a top cost. Padé approximation, clamped to +/-1 at |x| >= 3 (where the approximation already reaches 1).
     */
    static double softclip(double x){
        if(x<=-3)return -1;if(x>=3)return 1;double x2=x*x;return x*(27+x2)/(27+9*x2);
    }

    static final class Engine {
        final double[] cyl,coast,full,pulse;final double jitter,fScale,popMul,popRpm,flow,whistle,blowoff;
        /** What sets one four apart from another (all off by default):
         *  firePos - where each cylinder's pulse reaches the collector in the 720 deg cycle (0..1, null = evenly);
         *            a boxer's unequal-length headers bunch them in pairs: the off-beat rumble.
         *  camRpm, camLift - a high-lift cam above camRpm: orders 3 and up and the intake roar rise by camLift.
         *  brap - an upshift at full throttle (rpm drops faster than a rev can) cuts ignition for a moment and the
         *         unburnt charge cracks in the exhaust: a quick volley of pops (dual-clutch hot hatches).
         *  flutter - lifting off boost with no blow-off valve: the compressor surges, a chopped "chu-tu-tu".
         *  clatter - a diesel's combustion knock: a short bright click on every firing. */
        double[] firePos;double camRpm,camLift,brap,flutter,clatter;
        boolean sequential;   // Opt-in sound layers; all legacy engine voices remain sample-identical.
        Engine(double[] cyl,double jitter,double fScale,double popMul,double popRpm,double[] coast,double[] full,double[] pulse,double flow,double whistle,double blowoff){
            this.cyl=cyl;this.jitter=jitter;this.fScale=fScale;this.popMul=popMul;this.popRpm=popRpm;this.coast=coast;this.full=full;
            this.pulse=pulse;this.flow=flow;this.whistle=whistle;this.blowoff=blowoff;}
        Engine fire(double... pos){firePos=pos;return this;}
        Engine cam(double rpm,double lift){camRpm=rpm;camLift=lift;return this;}
        Engine brap(double v){brap=v;return this;}
        Engine flutter(double v){flutter=v;return this;}
        Engine clatter(double v){clatter=v;return this;}
        Engine sequential(){sequential=true;return this;}
    }
    static final class Exhaust {
        final double[][] formants;final double dry,orderGain,low,high,pulseMul,flowMul,drive,popQ,popWindow,popBodyHz,popT0,popBig,popGain;
        Exhaust(double[][] formants,double dry,double orderGain,double low,double high,double pulseMul,double flowMul,double drive,
                double popQ,double popWindow,double popBodyHz,double popT0,double popBig,double popGain){
            this.formants=formants;this.dry=dry;this.orderGain=orderGain;this.low=low;this.high=high;this.pulseMul=pulseMul;this.flowMul=flowMul;
            this.drive=drive;this.popQ=popQ;this.popWindow=popWindow;this.popBodyHz=popBodyHz;this.popT0=popT0;this.popBig=popBig;this.popGain=popGain;}
    }
    /** An engine through an exhaust: what render() plays. */
    public static final class Voice {
        final double[] cyl,coast=new double[16],full=new double[16],pulse,firePos;final double[][] formants;
        final double jitter,dry,orderGain,flow,drive,whistle,blowoff,popGain,popRpm,popChance,popWindow,popBodyHz,popT0,popBig,camRpm,camLift,brap,flutter,clatter;
        final boolean sequential;
        Voice(Engine e,Exhaust x){
            cyl=e.cyl;jitter=e.jitter;firePos=e.firePos;camRpm=e.camRpm;camLift=e.camLift;brap=e.brap;flutter=e.flutter;clatter=e.clatter;sequential=e.sequential;
            for(int m=0;m<16;m++){double s=m<=2?x.low:m>=8?x.high:1;coast[m]=e.coast[m]*s;full[m]=e.full[m]*s;}
            formants=new double[x.formants.length][];
            for(int f=0;f<formants.length;f++)formants[f]=new double[]{x.formants[f][0]*e.fScale,x.formants[f][1],x.formants[f][2]};
            dry=x.dry;orderGain=x.orderGain;
            pulse=new double[]{e.pulse[0]*x.pulseMul,e.pulse[1]*x.pulseMul,e.pulse[2],e.pulse[3]};flow=e.flow*x.flowMul;drive=x.drive;
            whistle=e.whistle;blowoff=e.blowoff;
            popGain=x.popGain;popRpm=e.popRpm;popChance=1-2*x.popQ*e.popMul;popWindow=x.popWindow;
            popBodyHz=x.popBodyHz*Math.sqrt(e.fScale);popT0=x.popT0/Math.sqrt(e.fScale);popBig=x.popBig;
        }
        /** False for engines without a turbo (no whistle, no blow-off or flutter). */
        public boolean turbo(){return whistle>0;}
    }
    /** engine 0..engines()-1 (0 = this car's 1.6 turbo four), exhaust 0..exhausts()-1 (0 = stock); out of range = 0. */
    public static Voice voice(int engine,int exhaust){
        return new Voice(ENGINES[engine>=0&&engine<ENGINES.length?engine:0],EXHAUSTS[exhaust>=0&&exhaust<EXHAUSTS.length?exhaust:0]);
    }
    public static int engines(){return ENGINES.length;}
    public static int exhausts(){return EXHAUSTS.length;}

    // 0..4 came from the listening page (engine-sound.html); 5..10, the fours added 2026-11-27, live only here
    // (their samples are rendered from this class). Indexes are saved, so new engines only ever go at the end.
    static final String[] ENGINE_IDS={"i4t","i6","v6","v8","v8flat","i4hot","i4cam","boxer","i4rally","i4light","i4diesel","i4seq16t"};
    static final Engine[] ENGINES={
        new Engine(new double[]{1,0.86,0.95,0.8},0.12,1,1,2200,
            new double[]{0.05,0.1,0.03,1,0.03,0.1,0.02,0.32,0.02,0.06,0.01,0.14,0.01,0.03,0.01,0.05},
            new double[]{0.2,0.24,0.16,1,0.14,0.3,0.11,0.55,0.09,0.22,0.07,0.36,0.06,0.15,0.05,0.2},
            new double[]{0.35,0.45,0.3,0.5},0.04,0.014,0.05),
        new Engine(new double[]{1,0.97,0.99,0.96,0.98,0.95},0.06,1.3,0.7,2400,
            new double[]{0.02,0.04,0.02,0.1,0.02,1,0.02,0.08,0.02,0.06,0.01,0.4,0.01,0.04,0.01,0.1},
            new double[]{0.06,0.08,0.05,0.18,0.05,1,0.05,0.16,0.05,0.14,0.04,0.55,0.04,0.1,0.03,0.18},
            new double[]{0.3,0.4,0.28,0.45},0.04,0.012,0.05),
        new Engine(new double[]{1,0.93,0.97,0.9,0.99,0.92},0.09,1.05,0.8,2300,
            new double[]{0.04,0.08,0.14,0.12,0.03,1,0.03,0.1,0.06,0.08,0.02,0.3,0.02,0.05,0.01,0.08},
            new double[]{0.1,0.14,0.3,0.22,0.08,1,0.08,0.2,0.14,0.16,0.05,0.45,0.05,0.12,0.04,0.16},
            new double[]{0.34,0.42,0.3,0.5},0.045,0.016,0.08),
        new Engine(new double[]{1,0.7,0.95,0.74,0.9,0.66,1,0.8},0.15,0.7,1,2200,
            new double[]{0.3,0.45,0.25,0.55,0.15,0.2,0.1,1,0.08,0.12,0.06,0.25,0.05,0.1,0.04,0.3},
            new double[]{0.45,0.6,0.4,0.7,0.25,0.3,0.18,1,0.15,0.2,0.1,0.4,0.08,0.15,0.06,0.45},
            new double[]{0.4,0.45,0.32,0.52},0.04,0,0),
        new Engine(new double[]{1,0.95,0.98,0.93,1,0.96,0.97,0.94},0.07,1.5,0.6,2600,
            new double[]{0.02,0.03,0.02,0.12,0.02,0.05,0.02,1,0.02,0.05,0.02,0.14,0.02,0.06,0.02,0.45},
            new double[]{0.04,0.06,0.04,0.2,0.04,0.1,0.04,1,0.04,0.12,0.04,0.28,0.04,0.14,0.04,0.6},
            new double[]{0.3,0.4,0.28,0.48},0.04,0,0),
        // 5 2.0 turbo hot hatch: rasp in the low half orders, a hard 4th and 6th under load, crackle on lifts and a brap
        //   on every flat-out upshift (dual-clutch hot hatches).
        new Engine(new double[]{1,0.82,0.97,0.78},0.14,0.95,1.7,2000,
            new double[]{0.08,0.16,0.06,1,0.05,0.14,0.03,0.4,0.03,0.09,0.02,0.18,0.01,0.05,0.01,0.06},
            new double[]{0.26,0.34,0.2,1,0.18,0.38,0.14,0.7,0.12,0.3,0.09,0.48,0.07,0.2,0.05,0.24},
            new double[]{0.4,0.5,0.32,0.55},0.05,0.013,0.07).brap(.9),
        // 6 high-revving NA with a cam changeover: smooth and thin low down, then at 5600 rpm the high-lift cam opens
        //   up a hard, bright scream with a lot of intake.
        new Engine(new double[]{1,0.95,0.98,0.94},0.07,1.15,0.5,3200,
            new double[]{0.03,0.06,0.02,1,0.02,0.12,0.02,0.3,0.02,0.1,0.01,0.16,0.01,0.06,0.01,0.08},
            new double[]{0.08,0.12,0.06,1,0.06,0.24,0.05,0.5,0.05,0.24,0.04,0.36,0.03,0.16,0.03,0.2},
            new double[]{0.3,0.4,0.28,0.45},0.06,0,0).cam(5600,1.3),
        // 7 flat four, unequal-length headers: the pulses reach the collector in pairs (0, 200, 360, 560 deg), so the
        //   half orders carry an off-beat rumble; a turbo that flutters instead of blowing off.
        new Engine(new double[]{1,0.9,0.96,0.88},0.11,0.92,1,2200,
            new double[]{0.3,0.5,0.32,1,0.12,0.18,0.08,0.3,0.05,0.08,0.03,0.12,0.02,0.04,0.01,0.04},
            new double[]{0.45,0.7,0.48,1,0.24,0.32,0.16,0.5,0.1,0.18,0.07,0.28,0.05,0.12,0.04,0.14},
            new double[]{0.4,0.5,0.32,0.55},0.045,0.015,0).fire(0,0.278,0.5,0.778).flutter(.8),
        // 8 rally turbo with anti-lag: rough, pops on nearly every overrun stroke, flutter and a brap on upshifts.
        new Engine(new double[]{1,0.78,0.94,0.74},0.2,0.95,2.6,1700,
            new double[]{0.12,0.2,0.1,1,0.08,0.16,0.05,0.38,0.04,0.1,0.03,0.18,0.02,0.06,0.01,0.07},
            new double[]{0.3,0.4,0.26,1,0.2,0.4,0.15,0.66,0.12,0.28,0.09,0.44,0.07,0.2,0.05,0.24},
            new double[]{0.45,0.55,0.34,0.58},0.055,0.02,0).flutter(.6).brap(.7),
        // 9 light 1.6 NA roadster: smooth and buzzy, little bass, a clean rise to the redline, few pops.
        new Engine(new double[]{1,0.97,0.99,0.96},0.05,1.12,0.45,3000,
            new double[]{0.02,0.04,0.02,1,0.02,0.16,0.02,0.36,0.01,0.12,0.01,0.2,0.01,0.08,0.01,0.1},
            new double[]{0.05,0.08,0.04,1,0.04,0.26,0.04,0.5,0.03,0.2,0.03,0.3,0.02,0.12,0.02,0.14},
            new double[]{0.28,0.38,0.26,0.42},0.035,0,0),
        // 10 diesel four (turbo): deep and lumpy, a combustion click on every firing, no overrun pops.
        new Engine(new double[]{1,0.88,0.95,0.86},0.1,0.88,0,99999,
            new double[]{0.1,0.18,0.08,1,0.06,0.2,0.04,0.28,0.03,0.08,0.02,0.1,0.01,0.03,0.01,0.03},
            new double[]{0.2,0.3,0.14,1,0.1,0.3,0.07,0.4,0.05,0.12,0.04,0.16,0.02,0.05,0.02,0.05},
            new double[]{0.6,0.8,0.4,0.5},0.04,0.012,0.04).clatter(.8),
        // 11 WHINE V11. Four-cylinder 720-degree spectrum. The fourth partial
        // carries the firing note. The second and third firing harmonics open up on load.
        new Engine(new double[]{1,.92,.98,.90},.115,1.04,.035,3200,
            new double[]{.026,.040,.039,1,.042,.043,.042,.068,.023,.020,.018,.047,.018,.019,.014,.036},
            new double[]{.072,.087,.152,1,.157,.158,.181,.245,.065,.078,.075,.237,.043,.054,.042,.097},
            new double[]{.13,.172,.25,.54},.024,.009,.038).sequential()};
    static final String[] EXHAUST_IDS={"stock","sport","resonator","straight","seqrace"};
    static final Exhaust[] EXHAUSTS={
        new Exhaust(new double[][]{{105,1.1,1},{420,2.2,0.55},{1150,3,0.18}},0.35,0.3,1,1,1,1,0.8,0.15,2.5,60,0.01,0.08,1.3),
        new Exhaust(new double[][]{{78,1,1.15},{300,1.8,0.5},{900,2.5,0.1}},0.42,0.34,1.7,0.75,1.1,0.9,0.78,0.19,2.5,52,0.012,0.1,1.5),
        new Exhaust(new double[][]{{95,1.2,0.9},{430,1.6,0.7},{1500,2,0.35},{82,7,0.7}},0.38,0.34,1.15,1.35,1.2,1.75,0.82,0.19,3,58,0.011,0.12,1.56),
        new Exhaust(new double[][]{{88,1,1.1},{380,1.5,0.7},{1300,2.2,0.3}},0.4,0.36,1.5,1.25,1.3,1.75,0.88,0.275,3.5,50,0.012,0.25,1.75),
        // 4 custom exhaust: more mid/high presence, fewer overrun explosions.
        new Exhaust(new double[][]{{88,1.3,0.9},{390,2.2,0.85},{1040,2.7,0.30}},0.40,0.33,1.08,1.30,1.12,1.22,0.82,0.12,1.8,65,0.012,0.04,0.85)};

    private final double rate;
    private int seed=0x2545F491;
    private double rpm,pedal,boost,targetRpm,targetPedal,targetBoost,master;
    private double phase,whistlePhase,wobblePhase;   // phase = half-order phase: 2*pi per 720 degrees of crank
    private int firing=-1;
    /** 시험 effects (2026-12-03), all 0 = off so the sound is exactly as before: the rev limiter's ignition cut (rpm at
     *  LIMIT_AT of the redline under load), an upshift crack (a DCT's gear going up; a 6MT keeps the rpm-drop test the
     *  brap uses), a downshift bubble (a gear down off the pedal), each at 0..2 of its designed loudness; and the overrun
     *  pop window as a multiple of the exhaust's own (1 = as before). Our own rules and synthesis (the pops below). */
    public volatile double limiterVol,crackVol,bubbleVol,popLen=1;
    /** The redline the limiter sits at (VehicleProfile.redline), rpm. */
    public volatile double redline=6500;
    static final double LIMIT_AT=.985,LIMIT_PEDAL=.35,LIMIT_CUT=.045,LIMIT_RUN=.035,SHIFT_HOLD=.4;
    private boolean limiting;private double limitT,shiftHold,bubbleT,bubbleLen;private int lastGear,crackN,crackWait;
    private double pulse,blowoff,liftTimer,lastPedal,peakBoost,brapT,flutterPhase,flutLp1,flutLp2,clatterEnv,clatLp;
    private double hp,hpIn,blowLp,blowBp;
    private int popT=-1;
    private double popA,popT0,popB,popTau,crLp;
    private final double[] popSt=new double[4],punchSt=new double[4],amp=new double[16];
    private double[][] bq,st=new double[0][];
    private double[] popBq,punchBq;
    private boolean running;
    private Voice p;
    /** Listener trims on the voice's own values (1 = as designed). */
    public volatile double popRate=1,turboVol=1,bovVol=1;
    /** The engine itself (orders, pulses, flow, overrun pops) against the turbo whistle and blow-off: 0 leaves only those two. */
    public volatile double engineVol=1;
    /** Big pops that earn a flame on screen (PixelCluster): only early in a lift and at most one per FLAME_GAP s. */
    public volatile int flames;
    /** elapsedRealtime when the latest of those pops leaves the speaker (set by EngineSound); PixelCluster shows it.
     *  Here, not in EngineSound, so the screens build without android.media (preview.sh). */
    static volatile long flameAt=Long.MIN_VALUE/2;
    /** True while EngineSound plays this synth audibly: its pops drive the flames, so PixelCluster skips its own. */
    static volatile boolean voiced;
    static final double FLAME_GAP=.5;
    private double flameHold;
    /** Latency compensation in seconds (0 = off). */
    public volatile double lead;
    private double lastRaw=Double.NaN,slope,interval;
    private double sinceNew;

    // i4seq16t-specific real-time layers (not used by the original 11 voices).
    // Speed gates the WHINE mesh. All sustained tones follow the same instantaneous RPM as the engine.
    // Fitted whine/firing-frequency ratios and approximate on-load stem levels.
    // These are acoustic orders from an onboard recording, not transmission specs.
    // Gear 1 retains the V9 pitch. Gear 7 extends the highest observed family.
    private static final double[] MESH_ORDER={0,2.50,3.15,3.90,4.68,5.55,6.51,6.51};
    private static final double[] MESH_LEVEL={0,.49,.48,.74,.49,.58,.95,.95};
    // V17. Reference RMS from a settled WHINE engine sweep at 94% throttle,
    // smoothed across RPM. Index 0 = 600 vehicle rpm, spacing = 250 rpm.
    // The mesh never follows the instantaneous exhaust level or the pedal.
    private static final double[] MESH_REFERENCE={
        .2023,.2120,.1931,.1872,.2139,.2368,.2658,.3390,.4091,
        .4969,.4101,.2926,.2881,.3156,.3001,.2966,.2861,.2989,
        .3247,.2785,.2569,.3054,.3607,.4412,.4551,.4103};
    private static double meshReference(double vehicleRpm){
        double x=Math.max(0,Math.min(MESH_REFERENCE.length-1,(vehicleRpm-600)/250));
        int i=Math.min((int)x,MESH_REFERENCE.length-2);
        return MESH_REFERENCE[i]+(x-i)*(MESH_REFERENCE[i+1]-MESH_REFERENCE[i]);
    }
    private double seqMeshPhase,seqWhineEnvelope,seqMeshRattlePhase;
    private boolean seqRolling;
    /** Base frequency of the moving mesh, including the shared crank variation. */
    public double seqMeshHz(){
        return p.sequential&&seqRolling&&seqGear>0?seqAudibleRpm*seqOrder/30:0;
    }
    private double seqOrder,seqRatio,seqMeshLevel,seqCasePower,seqDrift,seqGrain;
    // A short diffuse cabin return. Fixed storage, no allocations while rendering.
    private final double[] seqCabin=new double[512],seqCase=new double[512];
    private int seqIndex;
    // Each lift has its own changing pattern. A separate random stream keeps
    // the timing independent of the exhaust, firing and ignition RNG.
    private int seqSeed=0x12c47bd9;
    private double seqOffAge=-1,seqNextHit,seqEnergy;
    private double seqHitAge,seqHitLength,seqHitWeight,seqHitSign,seqBody,seqBend,seqTick;
    /** One sustained coast can include several shifts and many irregular swells. */
    public boolean seqLiftActive(){return seqOffAge>=0;}
    public int seqLifts,seqRebounds;
    private double seqAudibleRpm;
    /** Lift-off rebound mix. Zero bypasses both pitch and timbre modulation. */
    public volatile double seqLiftVol=1;
    private double seqCutTime=-1,seqShiftLock,seqClunkWait=-1,seqClunkTime=-1,seqClunkPhase,seqClunkMetalPhase,seqClunkRaspPhase,seqClunkNoiseLp,seqAfterLp;
    private double seqCrackWait=-1,seqCrackTime=-1,seqCrackPhase,seqCrackNoiseLp;
    // Firing-synchronous ignition interruption: missing power strokes, short cut chatter,
    // then the first re-lit combustion stroke. Independent of gearbox clunk and exhaust crack.
    private double seqCutChatterEnv,seqCutChatterLp,seqRelightEnv,seqRelightPhase;
    private boolean seqRelitThisShift;
    private int seqGear;private boolean seqSpeedValid;
    /** Engineering trims, 0..2; independent of legacy effect sliders. */
    public volatile double seqWhineVol=1,seqIgnitionVol=1,seqCombustionVol=1,seqClunkVol=1,seqExhaustCrackVol=1;
    /** Third-gear calibration before +2 dB. The same gain applies throughout a drive. */
    public volatile double seqWhineTargetRatio=.74;
    /** Instrumentation: one cut, engagement clunk and exhaust crack per qualifying DCT upshift. */
    public int seqIgnitionCuts,seqMechanicalClunks,seqExhaustCracks;
    /** Number of actual skipped combustion strokes and one re-light per qualifying upshift. */
    public int seqSkippedFirings,seqRelightEvents;

    final UserShift edge=new UserShift(UserShift.WHINE);
    private double shiftGain=1;
    final UserStart raceStart;
    void applyRaceLaunch(UserLaunch.Output out){raceStart.apply(out);}
    void resetRaceLaunch(){raceStart.abort();}
    public UserWhine(){this(RATE,voice(0,0));}
    public UserWhine(double rate,Voice v){this.rate=rate;raceStart=new UserStart(rate,false);interval=rate*.05;use(v);}

    /** Switches the voice in place: inputs, phase and smoothing carry on, so there is no gap. */
    public void use(Voice v){
        edge.reset();shiftGain=1;
        raceStart.reset();
        p=v;
        // Voice selection cannot carry a cut, clunk or rebound into the next preset.
        seqCutTime=-1;seqClunkWait=-1;seqClunkTime=-1;seqCrackWait=-1;seqCrackTime=-1;seqShiftLock=0;
        seqWhineEnvelope=0;seqMeshLevel=0;seqCasePower=.60;seqOrder=seqRatio=0;seqCutChatterEnv=0;seqRelightEnv=0;seqRelitThisShift=false;
        seqEnergy=seqHitWeight=seqBody=seqBend=seqTick=0;
        seqOffAge=-1;seqDrift=seqGrain=0;
        if(v.sequential){
            rpm=Math.min(rpm,redline);
            targetRpm=Math.min(targetRpm,redline);
            seqRolling=false;seqGear=0;
            java.util.Arrays.fill(seqCabin,0);
            java.util.Arrays.fill(seqCase,0);
        }
        double[][] old=st;bq=new double[v.formants.length][];st=new double[v.formants.length][];
        for(int f=0;f<bq.length;f++){   // RBJ band-pass, 0 dB peak
            double w=2*Math.PI*v.formants[f][0]/rate,alpha=Math.sin(w)/(2*v.formants[f][1]),a0=1+alpha;
            bq[f]=new double[]{alpha/a0,0,-alpha/a0,-2*Math.cos(w)/a0,(1-alpha)/a0};
            st[f]=f<old.length?old[f]:new double[4];
        }
        double w=2*Math.PI*v.popBodyHz/rate,alpha=Math.sin(w)/(2*1.1),cw=Math.cos(w),a0=1+alpha;   // pop body: resonant low-pass
        popBq=new double[]{(1-cw)/2/a0,(1-cw)/a0,(1-cw)/2/a0,-2*cw/a0,(1-alpha)/a0};
        double w2=2*Math.PI*v.popBodyHz*3/rate,al2=Math.sin(w2)/(2*.8),b0=1+al2;   // punch: broad band-pass at 3x
        punchBq=new double[]{al2/b0,0,-al2/b0,-2*Math.cos(w2)/b0,(1-al2)/b0};
    }

    /** xorshift32, the same in the page: -1..1. */
    private double noise(){int s=seed;s^=s<<13;s^=s>>>17;s^=s<<5;seed=s;return (seed&0xffffff)/8388608.0-1;}

    private double seqRandom(){
        int x=seqSeed;x^=x<<13;x^=x>>>17;x^=x<<5;seqSeed=x;
        return (x&0xffffff)/16777216.0;
    }
    // Use raw samples only. No idle-speed estimate, previous throttle edge,
    // speed interlock, RPM slope or shift timer is involved in lift detection.
    private void trackLift(double rawRpm,double pedal,int gear){
        boolean coast=gear>=1&&gear<=7&&pedal>=0&&pedal<=WHINE_LIFT_MAX_PEDAL
                &&rawRpm>WHINE_LIFT_MIN_RPM;
        if(!coast||seqLiftVol<=0){
            seqOffAge=-1;
            seqHitWeight=0; // The existing 4 ms de-click filter releases the current hit.
            return;
        }
        if(seqOffAge<0){
            seqOffAge=0;
            seqNextHit=.020+.040*seqRandom();
            seqHitWeight=0;
            seqLifts++;
        }
        // Keep the current pulse and its next random deadline across gear changes.
        // New hits follow RPM back up on a downshift and back down on overrun.
        seqEnergy=Math.min(1,rawRpm/4200);
    }

    // One smooth, short pressure swell with a pitch bend that reverses sign.
    // The envelope and the bend are shared by engine and gearbox. No change to
    // telemetry, the rev limiter, shift detection or the RPM predictor.
    private void rebound(double step,double smoothing,double amount){
        double body=0,bend=0,tick=0;
        if(seqOffAge>=0){
            seqOffAge+=step;
            if(seqOffAge>=seqNextHit){
                // Piecewise quantile fit of the gaps in 11 off-throttle passages.
                double q=seqRandom()*4;
                double gap=q<1?.111+.062*q:q<2?.173+.091*(q-1)
                        :q<3?.264+.077*(q-2):.341+.165*(q-3);
                seqHitAge=0;seqHitLength=Math.min(.97*gap,.076+.113*seqRandom());
                // Initial transient settles into sustained overrun without a timeout.
                double sustain=1-.10*Math.min(3.2,seqOffAge);
                seqHitWeight=seqEnergy*(.50+.74*seqRandom())*sustain;
                seqHitSign=seqRandom()<.60?1:-1;
                seqNextHit=seqOffAge+gap;seqRebounds++;
            }
            if(seqHitWeight>0&&seqHitAge<seqHitLength){
                double u=seqHitAge/seqHitLength;
                double a=4*u*(1-u);
                body=seqHitWeight*a*a*Math.min(1,Math.max(.18,(rpm-1750)/1550))*amount;
                bend=seqHitSign*body*(2*u-1)*3.5;
                tick=seqHitWeight*amount*Math.max(0,1-seqHitAge/.020);
                seqHitAge+=step;
            }
        }
        seqBody+=(body-seqBody)*smoothing;
        seqBend+=(bend-seqBend)*smoothing;
        seqTick+=(tick-seqTick)*smoothing;
    }

    /** NaN rpm (engine off, stale data, reverse) fades to silence; pedal 0..1; boost in bar (negative = vacuum). */
    public void set(double rpm,double pedal,double boost){set(rpm,pedal,boost,-1,false,Double.NaN);}
    /** As set(rpm, pedal, boost), with the gear (1..7, anything else = unknown) and whether it is a DCT's own gear signal
     *  (an upshift there is the crack's cue; a 6MT's gear is worked out from rpm and speed, too late for it). */
    public void set(double rpm,double pedal,double boost,int gear,boolean dct){
        set(rpm,pedal,boost,gear,dct,Double.NaN);
    }
    /**
     * As above, with vehicle speed in km/h. Stale/unknown speed must be passed as NaN:
     * this fades out the gear mesh. The WHINE rebound and legacy voices ignore speed.
     */
    public void set(double rpm,double pedal,double boost,int gear,boolean dct,double speedKph){
        if(p.sequential){
            if(Double.isInfinite(rpm))rpm=Double.NaN;
            else if(rpm>redline)rpm=redline;
        }
        running=!Double.isNaN(rpm)&&rpm>300;
        seqSpeedValid=running&&!Double.isNaN(speedKph)&&!Double.isInfinite(speedKph)&&speedKph>=0&&speedKph<=260;
        seqRolling=seqSpeedValid&&speedKph>0;
        double pd0=Double.isNaN(pedal)?0:Math.max(0,Math.min(1,pedal));
        int g=gear>=1&&gear<=7?gear:0;boolean up=false,down=false;
        if(running&&g>0&&lastGear>0){up=g>lastGear;down=g<lastGear;}
        edge.input(rpm,pedal,gear,p.sequential&&running&&dct&&!raceStart.active,speedKph);
        // Trigger once on a measured DCT upshift. Clunk and exhaust are independent.
        if(edge.up){
            seqClunkWait=.008;
            if(edge.gain>0){
                shiftGain=edge.gain;
                seqCutTime=0;seqClunkWait=.045;seqCrackWait=.073;seqRelitThisShift=false;seqIgnitionCuts++;
                seqCutChatterEnv=.65*shiftGain*Math.max(0,Math.min(1,seqIgnitionVol));
            }
        }else if(edge.down&&speedKph>=8&&rpm>=1800&&seqShiftLock<=0){
            seqClunkWait=.008;seqShiftLock=.30;
        }
        if(p.sequential){
            trackLift(rpm,pedal,g);
            if(g>0&&seqOrder==0){seqOrder=MESH_ORDER[g];seqRatio=MESH_LEVEL[g];}
        }
        seqGear=running&&seqSpeedValid?g:0;
        if(g>0||!running)lastGear=g;
        if(running){
            targetRpm=rpm;
            if(rpm!=lastRaw){   // a new CAN sample (held values repeat between frames)
                if(!Double.isNaN(lastRaw)&&sinceNew>0){
                    // A step faster than 5000 rpm/s is a gear change or a clutch event, not a trend: hold it.
                    double sl=(rpm-lastRaw)/sinceNew;
                    slope=Math.abs(sl)*rate>5000?0:sl;interval=sinceNew;
                    boolean drop=-sl*rate>5000&&lastPedal>.5&&lastRaw>3000;
                    if(drop&&!p.sequential&&p.brap>0&&shiftHold<=0){brapT=.12;shiftCracks++;}   // a flat-out upshift: ignition cut
                    if(drop&&!p.sequential&&!dct&&crackVol>0&&p.brap<=0&&shiftHold<=0)crack();   // 6MT: the same rpm drop is the upshift
                }
                lastRaw=rpm;sinceNew=0;
            }
        }else{lastRaw=Double.NaN;slope=0;}
        double pd=Double.isNaN(pedal)?0:Math.max(0,Math.min(1,pedal)),b=Double.isNaN(boost)?0:boost;
        boolean realPedal=!p.sequential||pedal>=0&&pedal<=1;
        if(realPedal&&lastPedal-pd>.25&&Math.max(b,peakBoost)>.3)blowoff=Math.min(1,Math.max(b,peakBoost));
        if(realPedal&&lastPedal>.2&&pd<.05)liftTimer=p.popWindow*popLen;
        if(!p.sequential&&crackVol>0&&up){   // (off: nothing here, so the sound stays sample for sample what it was)
            if(dct&&lastPedal>.3&&shiftHold<=0){if(p.brap>0){brapT=.12;shiftCracks++;}else crack();}   // a DCT upshift under load: once, brap or crack
            if(brapT>0||crackN>0)shiftHold=SHIFT_HOLD;}   // the rpm drop that follows is the same shift
        if(!p.sequential&&down&&bubbleVol>0&&pd0<=.2&&rpm/redline>=.35&&bubbleT<=0){double n=Math.min(1,rpm/redline);
            if(noise()*.5+.5<.2+.45*n){bubbleLen=.12+.25*n;bubbleT=bubbleLen;}}   // not every downshift: likelier high up
        if(p.sequential){raceStart.input(rpm,pedal,g,running,redline,limiterVol>0);if(raceStart.active){liftTimer=0;popT=-1;}}
        limiting=!p.sequential&&limiterVol>0&&running&&rpm/soundRedline(redline)>=LIMIT_AT&&pd0>LIMIT_PEDAL;
        peakBoost=Math.max(b,peakBoost*.9);
        lastPedal=pd;targetPedal=pd;targetBoost=b;
    }

    /** Upshift cracks and braps started (tests: one per shift, never two). */
    public int shiftCracks;
    private void crack(){crackN=2;crackWait=0;shiftHold=SHIFT_HOLD;shiftCracks++;}
    /** Fills out[off..off+n) with -1..1 samples at the given master volume (0 = silent, 1 = as designed, up to 2 louder:
     *  at or below 1 the finished sound is scaled, above 1 it is driven harder into the soft clip so it gets louder and
     *  more saturated without ever leaving -1..1 — no hard clipping). */
    public void render(float[] out,int off,int n,double volume){
        edge.advance(n/rate);
        Voice P=p;int nc=P.cyl.length,nf=bq.length;double popC=1-(1-P.popChance)*popRate,tv=turboVol,bv=bovVol,ev=engineVol;double[] pl=P.pulse;
        double k=1-Math.exp(-1/(.08*rate)),ka=1-Math.exp(-1/(.025*rate)),kr=lead>0?1-Math.exp(-1/(.03*rate)):k,leadN=lead*rate,ke=1-Math.exp(-1/(.15*rate)),
            pulseDecay=Math.exp(-1/(.0025*rate)),blowDecay=Math.exp(-1/(.15*rate)),dt=n/rate;
        if(!running&&master<1e-5){master=0;for(int i=0;i<n;i++)out[off+i]=0;return;}   // fully faded: silence
        double load=pedal;
        double cam=P.camRpm>0?Math.max(0,Math.min(1,(rpm-P.camRpm)/250+.5)):0,lift=1+P.camLift*cam;   // 250 rpm crossfade at the changeover
        for(int m=0;m<16;m++)amp[m]=(P.coast[m]+(P.full[m]-P.coast[m])*load)*(m>=5?lift:1);
        double flowK=1+.6*P.camLift*cam,cut=brapT>0?.35:1;   // the ignition cut drops the engine itself under the brap
        liftTimer=Math.max(0,liftTimer-dt);flameHold=Math.max(0,flameHold-dt);brapT=Math.max(0,brapT-dt);
        shiftHold=Math.max(0,shiftHold-dt);bubbleT=Math.max(0,bubbleT-dt);
        seqShiftLock=Math.max(0,seqShiftLock-dt);
        double step=1/rate,hitK=0,liftAmount=0,meshAmount=0;
        if(P.sequential){
            hitK=1-Math.exp(-step/.004);
            liftAmount=Math.max(0,Math.min(1.5,seqLiftVol));
            meshAmount=WHINE_MESH_GAIN*Math.max(0,Math.min(1.5,seqWhineTargetRatio))/.74*Math.max(0,Math.min(2,seqWhineVol));
        }
        // Keep all event decisions on vehicle RPM. Share one shifted pitch and timbre
        // between the engine and transmission, including the final 500 rpm of sound.
        final int audioOffset=P.sequential?WHINE_SOUND_OFFSET_RPM:0;
        boolean cutNow=false;   // the limiter: cut LIMIT_CUT s, run LIMIT_RUN s, while it holds
        if(limiting){limitT+=dt;double cyc=LIMIT_CUT+LIMIT_RUN;cutNow=limitT%cyc<LIMIT_CUT;}else limitT=0;
        if(cutNow||crackN>0)cut=Math.min(cut,crackN>0?.15:.4);
        double lv=Math.min(2,limiterVol),cv=Math.min(2,crackVol),uv=Math.min(2,bubbleVol);
        for(int i=0;i<n;i++){
            if(leadN>0&&running&&!Double.isNaN(lastRaw)){   // predicted rpm, never more than 400 rpm from the last sample
                double ahead=Math.min(sinceNew+leadN,leadN+1.5*interval);
                targetRpm=lastRaw+Math.max(-400,Math.min(400,slope*ahead));
                if(P.sequential)targetRpm=Math.min(targetRpm,redline);
            }
            sinceNew++;
            rpm+=(targetRpm-rpm)*kr;pedal+=(targetPedal-pedal)*(targetPedal>pedal?ka:k);/* pressing follows in 25 ms, lifting eases off over 80 ms */boost+=(targetBoost-boost)*k;
            master+=((running?1:0)-master)*ke;
            if(P.sequential){
                // Gate only on valid forward motion. Keep oscillator phase,
                // envelope and timbre through lift, reapplication and shifts.
                double enabled=seqRolling&&seqGear>0?1:0;
                seqWhineEnvelope+=(enabled-seqWhineEnvelope)*k;
                seqMeshLevel+=(meshReference(rpm)-seqMeshLevel)*k;
                if(seqGear>0){
                    seqOrder+=(MESH_ORDER[seqGear]-seqOrder)*kr;
                    seqRatio+=(MESH_LEVEL[seqGear]-seqRatio)*kr;
                }
                if(seqOffAge>=0||seqBody>1e-7||seqTick>1e-7||Math.abs(seqBend)>1e-7)
                    rebound(step,hitK,liftAmount);
            }
            final double toneRpm=(P.sequential?raceStart.step(rpm):rpm)+audioOffset;
            double f=toneRpm/120;   // half-order frequency: one cycle per two revolutions
            if(P.sequential){
                // A slight common pitch wander under load and a stronger, bounded
                // torque reversal on overrun. Only the audible crank is modulated.
                double wobble=pedal*(.319*seqDrift+.079*seqGrain);
                f*=1+Math.max(-.078,Math.min(.078,.071*seqBend+wobble));
                seqAudibleRpm=f*120;
            }
            phase+=2*Math.PI*f/rate;
            if(phase>=2*Math.PI)phase-=2*Math.PI;
            int fire;
            if(P.firePos==null)fire=(int)Math.floor(phase*nc/(2*Math.PI));
            else{double fr=phase/(2*Math.PI);fire=0;while(fire+1<nc&&fr>=P.firePos[fire+1])fire++;}
            if(crackWait>0)crackWait--;
            if(fire!=firing){
                firing=fire;
                if(crackN>0&&crackWait<=0&&master>.3){   // upshift crack: two sharp cracks ~30 ms apart
                    popT0=P.popT0*(crackN==2?1.1:.9);popA=(3.2-.8*(2-crackN))*cv;popB=1.9;popTau=.03;popT=0;crackN--;crackWait=(int)(.03*rate);}
                else if(cutNow&&fire%2==0&&master>.3&&noise()>-.2){   // limiter: unburnt charge cracking in the cut, smaller than a crack
                    popT0=P.popT0*(.85+.15*noise());popA=(.9+.2*noise())*lv;popB=2.1;popTau=.015;popT=0;}
                else if(bubbleT>0&&pedal<.25&&master>.3&&noise()>.1){   // downshift bubble: a short burble fading over its length
                    double fade=bubbleT/bubbleLen;popT0=P.popT0*(1+.25*noise());popA=(.5+.35*fade)*uv;popB=1.8+.4*noise();popTau=.012;popT=0;}
                pulse=P.cyl[fire%nc]*(1+P.jitter*noise());
                if(P.sequential&&seqCutTime>=0){
                    // Interrupt individual firing events instead of treating the ignition cut
                    // as nothing more than a global volume duck. A short residual chatter
                    // remains at the absent combustion beats; power strokes resume at re-light.
                    double age=seqCutTime,ig=shiftGain*Math.max(0,Math.min(1,seqIgnitionVol));
                    if(ig>.01&&age>=.012&&age<.075){
                        pulse*=1-.96*ig;
                        seqCutChatterEnv=.88*ig;
                        seqSkippedFirings++;
                    }else if(ig>.01&&age>=.075&&!seqRelitThisShift){
                        pulse*=1+.36*ig;
                        seqRelitThisShift=true;
                        seqRelightEnv=1.30*ig;
                        seqRelightPhase=0;
                        seqRelightEvents++;
                    }
                }
                if(P.clatter>0)clatterEnv=1;
                if(brapT>0&&fire%2==0&&master>.3&&popRate>0){   // brap: every other firing in the cut cracks in the exhaust (a short volley); the 팝 trim scales it
                    popT0=P.popT0*(.6+.2*noise());popA=(1.1+.2*noise())*P.brap*Math.min(1.5,popRate);popB=1.8+.4*noise();popTau=.02;popT=0;}
                // Overrun burble: a firing-locked, random subset of thuds gives the "du-du-du" that slows with the rpm.
                if(liftTimer>0&&pedal<.05&&rpm>P.popRpm&&noise()>popC){
                    boolean big=noise()>1-2*P.popBig;double fade=.45+.55*Math.min(1,liftTimer/(P.popWindow*popLen));
                    popT0=P.popT0*(big?.7:1+.2*noise());
                    popA=(big?1.3:.75+.2*noise())*fade;
                    popB=1.8+.4*noise();popTau=big?.03:.012;popT=0;
                    if(big&&fade>.7&&flameHold<=0&&master>.3){flames++;flameHold=FLAME_GAP;}   // ponytail: a flame for the odd big pop, not every thud
                }
            }
            // Orders: sin(m*phase) for m = 1..16 by the Chebyshev recurrence, one sin and one cos per sample.
            double c2=2*Math.cos(phase),prev=0,cur=Math.sin(phase),v=0;
            for(int m=0;m<16;m++){v+=amp[m]*cur;double next=c2*cur-prev;prev=cur;cur=next;}
            v*=P.orderGain;
            if(P.sequential&&seqBody>1e-6){
                // The low note dips as the nasal upper band swells.
                double pinch=Math.min(1,seqBody);
                v-=.296*pinch*Math.sin(phase*4);
                v+=seqBody*(.016*Math.sin(phase*8)
                        +.074*Math.sin(phase*12)+.062*Math.sin(phase*16));
            }
            double nz=noise();
            v+=pulse*(pl[0]+pl[1]*.15*nz)*(pl[2]+pl[3]*pedal);   // combustion pulse with noise in it
            v+=nz*.25*P.flow*flowK*(.2+pedal)*Math.min(1,toneRpm/4000);    // intake / flow noise with load (and the cam)
            pulse*=pulseDecay;
            if(P.sequential){
                // Pitch texture only. No broadband cabin layer.
                seqGrain+=(nz-seqGrain)*.0075;
                seqDrift+=(seqGrain-seqDrift)*.0015;
                double grain=Math.max(-1,Math.min(1,18*seqGrain));
                double drift=Math.max(-1,Math.min(1,42*seqDrift));
                // Uneven combustion and upper-order rasp react to unloading.
                double edge=(.245+.78*pedal+.84*seqBody)*(.95+.36*grain-.17*drift);
                double upper=Math.sin(phase*20+.22)+.82*Math.sin(phase*24+1.5)
                        +.81*Math.sin(phase*28)+.69*Math.sin(phase*32-1.2)
                        +.43*Math.sin(phase*36)+.31*Math.sin(phase*40);
                v=v*(1+.27*drift+.13*grain)+.038*edge*upper;
                v+=seqTick*.083*Math.sin(phase*12);
            }
            double y=v*(P.sequential?.92:P.dry);
            for(int b=0;b<nf;b++){
                double[] c=bq[b],s=st[b];
                double o=c[0]*v+c[1]*s[0]+c[2]*s[1]-c[3]*s[2]-c[4]*s[3];
                s[1]=s[0];s[0]=v;s[3]=s[2];s[2]=o;
                y+=o*P.formants[b][2]*(P.sequential?.23:3);
            }
            double dc=y-hpIn+.995*hp;hpIn=y;hp=dc;
            double level=master*Math.min(1,rpm/800)*(.45+.55*pedal)*(.60+.40*Math.min(1,rpm/6000))*cut;
            if(P.sequential){
                int j=seqIndex;
                double wall=.345*seqCabin[(j-93)&511]-.286*seqCabin[(j-161)&511]
                    +.184*seqCabin[(j-299)&511]+.142*seqCabin[(j-473)&511];
                seqCabin[j]=dc+.52*wall;seqIndex=(j+1)&511;
                dc=.91*(dc+wall);
            }
            if(P.sequential)level=master*Math.min(1,rpm/850)*(.73+.27*Math.min(1,toneRpm/5300))
                    *(2.06-1.08*pedal)*cut;
            if(clatterEnv>.001){clatLp+=(nz-clatLp)*.55;dc+=(nz-clatLp)*clatterEnv*P.clatter*.5*(.4+.6*pedal);clatterEnv*=.93;}   // diesel knock: a ~1 ms bright click
            double s=dc*level*ev;
            if(P.sequential)s*=raceStart.motor;
            if(P.sequential){
                // Ignition Cut: firing events are suppressed above, while the regular engine
                // fundamental falls in ~8 ms, stays cut, then returns by ~128 ms.
                // Initial timing values (not yet calibrated against the complete reference audio).
                if(seqCutTime>=0){
                    double age=seqCutTime;
                    double gate=age<.008?age/.008:age<.077?1:Math.max(0,(.128-age)/.051);
                    double ig=shiftGain*Math.max(0,Math.min(1,seqIgnitionVol));
                    s*=1-.90*gate*ig;
                    // Irregular residual combustion between individual skipped power strokes.
                    // Short low-mid texture; the dedicated exhaust crack remains independent.
                    if(age>=.022&&age<.105){
                        seqAfterLp+=(nz-seqAfterLp)*.11;
                        double a=Math.exp(-(age-.022)*27)*ig*(.35+.65*pedal)*master*ev;
                        double ct=Math.max(0,Math.min(2,seqCombustionVol));
                        s+=(seqAfterLp*.13+Math.sin(phase*4)*.095)*a*ct;
                    }
                    seqCutTime+=1/rate;if(seqCutTime>=.128)seqCutTime=-1;
                }
                // The missing firing beats retain a very short, irregular low-mid click.
                // Re-light adds a single pressure thump at the first resumed combustion stroke.
                if(seqCutChatterEnv>1e-5){
                    seqCutChatterLp+=(nz-seqCutChatterLp)*.16;
                    double ct=Math.max(0,Math.min(2,seqCombustionVol));
                    // Sharp, phase-locked pressure pulse with a short broadband ignition edge.
                    s+=((nz-seqCutChatterLp)*.20+Math.sin(phase*4)*.26
                            +Math.sin(phase*8)*.10)
                        *seqCutChatterEnv*ct*master*ev*(.4+.6*pedal);
                    seqCutChatterEnv*=Math.exp(-1/(.004*rate));
                }
                if(seqRelightEnv>1e-5){
                    seqRelightPhase+=2*Math.PI*145/rate;
                    if(seqRelightPhase>=2*Math.PI)seqRelightPhase-=2*Math.PI;
                    double ct=Math.max(0,Math.min(2,seqCombustionVol));
                    // First resumed combustion stroke: low pressure thump + high-order rasp.
                    s+=( .36*Math.sin(seqRelightPhase)+.15*Math.sin(phase*8) )
                        *seqRelightEnv*ct*master*ev*(.4+.6*pedal);
                    seqRelightEnv*=Math.exp(-1/(.018*rate));
                }
                // V11. The gear-dependent order slews with the RPM filter at a shift.
                // Both tones follow the very same predicted, bent firing frequency.
                double firingStep=8*Math.PI*f*step;
                seqMeshPhase+=firingStep*seqOrder;
                seqMeshRattlePhase+=firingStep*.103;
                if(seqMeshPhase>=2*Math.PI)seqMeshPhase-=2*Math.PI;
                if(seqMeshRattlePhase>=2*Math.PI)seqMeshRattlePhase-=2*Math.PI;
                double bright=Math.max(0,Math.min(1,(toneRpm-1900)/3600));
                double ripple=Math.sin(seqMeshRattlePhase);
                double m=seqMeshPhase+.122*ripple+4.35*seqGrain;
                double h2=.47*(.74+.26*bright);
                double mesh=(Math.sin(m)+h2*Math.sin(2*m+.62))
                        *(1+.07*ripple-5.2*seqGrain);
                // Short, diffuse reflections vary with mesh frequency. At high
                // RPM the narrow carrier recedes into the cabin noise.
                int tap=seqIndex;
                double reflection=.31*seqCase[(tap-143)&511]-.28*seqCase[(tap-227)&511]
                        +.215*seqCase[(tap-389)&511]-.19*seqCase[(tap-501)&511];
                // Ease low-register case resonances so the octave stays behind the main gear tone.
                reflection*=.86+.14*bright;
                seqCase[tap]=mesh+.52*reflection;
                mesh=(mesh+reflection)*.89;
                // Bound comb-filter level changes as the shared crank wobbles.
                // The detector sees only the unscaled gear tone, never the engine.
                seqCasePower+=(mesh*mesh-seqCasePower)*k;
                double energy=.85*seqCasePower+.075*(1+h2*h2);
                double scale=seqMeshLevel/Math.sqrt(Math.max(.21,Math.min(1.6,energy)));
                double ring=Math.sin(.0113*toneRpm+.37*seqOrder);
                // The balance near the shift point is keyed to the vehicle limit.
                double ceiling=Math.max(0,Math.min(1,(rpm-(redline-420))/330));
                double target=seqRatio*(.984+.18*ring-.18*ceiling);
                s+=mesh*scale*target*seqWhineEnvelope*meshAmount*master*raceStart.motor;
                // A short dog-ring engagement is separate from the ignition cut
                // and the later exhaust crack; it is not a sustained high note.
                if(seqClunkWait>=0){
                    seqClunkWait-=1/rate;
                    if(seqClunkWait<0){seqClunkWait=-1;seqClunkTime=0;seqMechanicalClunks++;}
                }
                if(seqClunkTime>=0){
                    double age=seqClunkTime;
                    seqClunkPhase+=2*Math.PI*170/rate;
                    seqClunkMetalPhase+=2*Math.PI*900/rate;
                    seqClunkRaspPhase+=2*Math.PI*1430/rate;
                    if(seqClunkPhase>=2*Math.PI)seqClunkPhase-=2*Math.PI;
                    if(seqClunkMetalPhase>=2*Math.PI)seqClunkMetalPhase-=2*Math.PI;
                    if(seqClunkRaspPhase>=2*Math.PI)seqClunkRaspPhase-=2*Math.PI;
                    seqClunkNoiseLp+=(nz-seqClunkNoiseLp)*.13;
                    // Three damped metal-to-metal impacts within 30 ms: initial
                    // engagement, seating, and tiny backlash click. Never a long
                    // 900/1430 Hz squeal: these tones decay in <~35 ms.
                    double impact=Math.min(1,age/.0012);
                    double body=1.02*Math.sin(seqClunkPhase)*Math.exp(-age*50);
                    double metal=(.74*Math.sin(seqClunkMetalPhase)
                            +.23*Math.sin(2*seqClunkMetalPhase)
                            +.22*Math.sin(seqClunkRaspPhase))*Math.exp(-age*110);
                    double click=(nz-seqClunkNoiseLp)*.66*Math.exp(-age*160);
                    double seat=age>=.013?(nz-seqClunkNoiseLp)*.43*Math.exp(-(age-.013)*185):0;
                    double backlash=age>=.028?(nz-seqClunkNoiseLp)*.23*Math.exp(-(age-.028)*200):0;
                    double clunk=impact*(body+metal+click+seat+backlash);
                    s+=clunk*Math.max(0,Math.min(2,seqClunkVol))*master*(.84+.16*pedal);
                    seqClunkTime+=1/rate;if(seqClunkTime>=.095)seqClunkTime=-1;
                }
                // Ignition-cut exhaust crack: one separate, short broadband pressure pulse
                // after dog engagement, with a second quieter pulse ~23 ms later.
                // No continuous squeal and no reuse of the legacy random pop/crack events.
                if(seqCrackWait>=0){
                    seqCrackWait-=1/rate;
                    if(seqCrackWait<0){seqCrackWait=-1;seqCrackTime=0;seqExhaustCracks++;}
                }
                if(seqCrackTime>=0){
                    double age=seqCrackTime;
                    seqCrackPhase+=2*Math.PI*155/rate;
                    if(seqCrackPhase>=2*Math.PI)seqCrackPhase-=2*Math.PI;
                    seqCrackNoiseLp+=(nz-seqCrackNoiseLp)*.18;
                    double first=Math.min(1,age/.0008)*Math.exp(-age*73);
                    double second=age>=.023?Math.min(1,(age-.023)/.0008)*Math.exp(-(age-.023)*122):0;
                    double blast=.72*Math.cos(seqCrackPhase)+.64*(nz-seqCrackNoiseLp)+.26*seqCrackNoiseLp;
                    s+=(first+.50*second)*blast*shiftGain*Math.max(0,Math.min(2,seqExhaustCrackVol))
                            *master*(.62+.38*pedal);
                    seqCrackTime+=1/rate;
                    if(seqCrackTime>=.11)seqCrackTime=-1;
                }
            }
            double spool=Math.max(0,Math.min(1,boost/1.2));
            if(spool>0){   // turbo whistle rises with boost, with a slow wobble
                wobblePhase+=2*Math.PI*3.1/rate;
                whistlePhase+=2*Math.PI*(1800+2800*spool+30*Math.sin(wobblePhase))/rate;
                if(whistlePhase>2*Math.PI)whistlePhase-=2*Math.PI;
                s+=Math.sin(whistlePhase)*P.whistle*tv*spool*(.4+.6*pedal)*master;
            }
            // Blow-off: a short band-limited hiss (about 1.5-5 kHz), as loud as the boost it dumps.
            if(blowoff>.001){blowLp+=(nz-blowLp)*.25;blowBp+=((nz-blowLp)-blowBp)*.5;s+=blowBp*P.blowoff*bv*blowoff*master;
                if(P.flutter>0){   // compressor surge: a dark rush (two-pole ~600 Hz) swelling ~9-15 times a second, never fully gated
                    // (2026-11-27: the first take - bright hiss gated on/off at 14-22 Hz - sounded harsh, "츄츄츄")
                    flutLp1+=(nz-flutLp1)*.085;flutLp2+=(flutLp1-flutLp2)*.085;
                    flutterPhase+=2*Math.PI*(9+6*blowoff)/rate;if(flutterPhase>2*Math.PI)flutterPhase-=2*Math.PI;
                    double sw=.5+.5*Math.sin(flutterPhase);s+=flutLp2*(.3+.7*sw*sw)*P.flutter*bv*blowoff*master*15;}
                blowoff*=blowDecay;}
            double x=0,cr=0;
            if(popT>=0){
                double t=popT/rate,T=popT0;
                if(t<4*T)x=popA*(1-t/T)*Math.exp(-popB*t/T)*Math.min(1,t/.0006);
                crLp+=(nz-crLp)*.3;
                cr=crLp*popA*.16*Math.exp(-t/popTau)*Math.min(1,t/.002);
                if(++popT>rate*Math.max(4*T,6*popTau))popT=-1;
            }
            double body=popBq[0]*x+popBq[1]*popSt[0]+popBq[2]*popSt[1]-popBq[3]*popSt[2]-popBq[4]*popSt[3];
            popSt[1]=popSt[0];popSt[0]=x;popSt[3]=popSt[2];popSt[2]=body;
            double punch=punchBq[0]*x+punchBq[1]*punchSt[0]+punchBq[2]*punchSt[1]-punchBq[3]*punchSt[2]-punchBq[4]*punchSt[3];
            punchSt[1]=punchSt[0];punchSt[0]=x;punchSt[3]=punchSt[2];punchSt[2]=punch;
            s+=(softclip((body*1.7+punch*PUNCH)*1.3)*.85+cr)*P.popGain*master*ev;
            if(P.sequential)s+=raceStart.extra*master*ev*1.13;
            out[off+i]=(float)(softclip(s*P.drive*(volume>1?volume:1))*(volume<1?volume:1));
        }
    }
    public boolean running(){return running;}
    /** Base frequency expressed as rpm for the offline preview, before torque ripple. */
    public double soundBaseRpm(){
        return running?rpm+(p.sequential?WHINE_SOUND_OFFSET_RPM:0):0;
    }
    /** Acoustic pitch including rebound. Tests compare this with the unmodified input smoother. */
    public double seqAudibleRpmForTest(){return seqAudibleRpm;}
    /** The smoothed rpm before acoustic modulation (tests and the lag readout). */
    public double rpmForTest(){return rpm;}
}
