package com.veloster.vehicle;

/** 1.6 rally turbo. A 사용자 기여 engine sound by 인치범, as received: only the names were changed, not a number of it. UserSynthTest holds its samples, so a change here is a change of the sound. */
public final class UserRally {
    public static final int RATE=11025;   // 11.025 kHz: engine content is under ~5 kHz, and the head unit cannot afford 22 kHz of synthesis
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
        boolean vee,rally;
        Engine(double[] cyl,double jitter,double fScale,double popMul,double popRpm,double[] coast,double[] full,double[] pulse,double flow,double whistle,double blowoff){
            this.cyl=cyl;this.jitter=jitter;this.fScale=fScale;this.popMul=popMul;this.popRpm=popRpm;this.coast=coast;this.full=full;
            this.pulse=pulse;this.flow=flow;this.whistle=whistle;this.blowoff=blowoff;}
        Engine fire(double... pos){firePos=pos;return this;}
        Engine cam(double rpm,double lift){camRpm=rpm;camLift=lift;return this;}
        Engine brap(double v){brap=v;return this;}
        Engine flutter(double v){flutter=v;return this;}
        Engine clatter(double v){clatter=v;return this;}
        Engine vee(){vee=true;return this;}
        Engine rally(){vee=true;rally=true;return this;}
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
        final boolean vee,rally;
        Voice(Engine e,Exhaust x){
            cyl=e.cyl;jitter=e.jitter;firePos=e.firePos;camRpm=e.camRpm;camLift=e.camLift;brap=e.brap;flutter=e.flutter;clatter=e.clatter;vee=e.vee;rally=e.rally;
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
        // RALLY must use its matching exhaust; do not leak it to existing presets.
        if(engine==RALLY_ENGINE)exhaust=RALLY_EXHAUST;
        else if(exhaust==RALLY_EXHAUST)exhaust=0;
        return new Voice(ENGINES[engine>=0&&engine<ENGINES.length?engine:0],EXHAUSTS[exhaust>=0&&exhaust<EXHAUSTS.length?exhaust:0]);
    }
    public static int engines(){return ENGINES.length;}
    public static int exhausts(){return EXHAUSTS.length;}

    public static final int V8_ENGINE=11, V8_EXHAUST=4;
    // Added in the isolated RALLY fork; existing preset indices remain unchanged.
    public static final int RALLY_ENGINE=12, RALLY_EXHAUST=5, RALLY_RPM=6500;
    /** Audio ceiling for this edition only. Never write to a vehicle profile. */
    public static final int V8_RPM=6800;
    public double soundRedline(double profileRpm){return p.rally?redline:(p.vee?V8_RPM:profileRpm);}
    public static final double RALLY_PITCH_OFFSET=500, RALLY_LAUNCH_TARGET=3000;
    public double soundRpm(double input){
        if(!p.vee)return input;
        return Double.isInfinite(input)?Double.NaN:Math.min(input,p.rally?redline+RALLY_PITCH_OFFSET:V8_RPM);
    }
    // 0..4 came from the listening page (engine-sound.html); 5..10, the fours added 2026-11-27, live only here
    // (their samples are rendered from this class). Indexes are saved, so new engines only ever go at the end.
    static final String[] ENGINE_IDS={"i4t","i6","v6","v8","v8flat","i4hot","i4cam","boxer","i4rally","i4light","i4diesel","v8b","rally-i4-vee-derived"};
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
        // 11 V8 reference-inspired twin-turbo V8: strong 4th/6th/8th orders
        // (8 cylinders -> four combustion events per crank revolution).
        new Engine(new double[]{1,0.82,0.96,0.78,0.94,0.76,1,0.84},0.12,1.0,0.75,2100,
            new double[]{0.22,0.30,0.14,0.43,0.12,0.20,0.10,1.00,0.11,0.22,0.08,0.43,0.08,0.13,0.05,0.28},
            new double[]{0.32,0.43,0.23,0.57,0.21,0.35,0.18,1.00,0.22,0.44,0.19,0.80,0.15,0.38,0.14,0.70},
            new double[]{0.43,0.55,0.38,0.63},0.075,0.017,0.045).vee(),
        // 12 RALLY straight-four: preserve V8 order-synthesis/ALS/shift signal path,
        //    but halve the combustion-event count (2 firings per crank revolution).
        new Engine(new double[]{1.0,0.83,0.96,0.87},0.13,1.04,1.25,2000,
            new double[]{0.13,0.23,0.11,1.00,0.10,0.24,0.07,0.51,0.07,0.14,0.05,0.27,0.04,0.10,0.03,0.12},
            new double[]{0.22,0.32,0.18,1.00,0.16,0.37,0.14,0.74,0.11,0.25,0.10,0.52,0.08,0.23,0.07,0.32},
            new double[]{0.48,0.60,0.39,0.61},0.082,0.020,0.061).rally()};
    static final String[] EXHAUST_IDS={"stock","sport","resonator","straight","v8b","rally"};
    static final Exhaust[] EXHAUSTS={
        new Exhaust(new double[][]{{105,1.1,1},{420,2.2,0.55},{1150,3,0.18}},0.35,0.3,1,1,1,1,0.8,0.15,2.5,60,0.01,0.08,1.3),
        new Exhaust(new double[][]{{78,1,1.15},{300,1.8,0.5},{900,2.5,0.1}},0.42,0.34,1.7,0.75,1.1,0.9,0.78,0.19,2.5,52,0.012,0.1,1.5),
        new Exhaust(new double[][]{{95,1.2,0.9},{430,1.6,0.7},{1500,2,0.35},{82,7,0.7}},0.38,0.34,1.15,1.35,1.2,1.75,0.82,0.19,3,58,0.011,0.12,1.56),
        new Exhaust(new double[][]{{88,1,1.1},{380,1.5,0.7},{1300,2.2,0.3}},0.4,0.36,1.5,1.25,1.3,1.75,0.88,0.275,3.5,50,0.012,0.25,1.75),
        // V8: dense 400-850 Hz motorsport exhaust bands, coupled with
        // low-frequency uneven firing and a broad 800 Hz acceleration rasp.
        new Exhaust(new double[][]{{95,1.15,1.10},{190,1.65,0.65},{430,2.1,0.98},{790,2.25,0.90},{1250,2.7,0.34}},
            0.37,0.37,1.25,1.46,1.25,1.28,0.67,0.12,2.5,75,0.010,0.12,1.02),
        // An independent 4-cylinder exhaust profile, distinct from the V8 V8.
        new Exhaust(new double[][]{{110,1.05,0.80},{250,1.7,0.72},{530,2.0,1.13},{960,2.3,0.93},{1670,2.8,0.30}},
            0.39,0.39,1.13,1.48,1.28,1.33,0.67,0.14,2.5,71,0.009,0.15,1.15)};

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

    // V8 sound. Shift envelopes run in audio time.
    private double veeCutTime=-1,veeShiftLock,veeClunkWait=-1,veeClunkTime=-1,veeClunkPhase,veeClunkMetalPhase,veeClunkRaspPhase,veeClunkNoiseLp,veeAfterLp;
    private double veeCrackWait=-1,veeCrackTime=-1,veeCrackPhase,veeCrackNoiseLp;
    // Firing-synchronous ignition interruption: missing power strokes, short cut chatter,
    // then the first re-lit combustion stroke. Independent of gearbox clunk and exhaust crack.
    private double veeCutChatterEnv,veeCutChatterLp,veeRelightEnv,veeRelightPhase;
    private boolean veeRelitThisShift;
    // A boosted lift starts a finite, firing-synchronous exhaust pattern.
    static final double V8_ALS_WINDOW=1.55;
    private double veeAlsRemaining,veeAlsStrength,veeAlsPulseEnvelope,veeAlsPulsePhase;
    private double veeBoostedReleaseWindow;
    private double veeAlsNoiseLp,veeAlsGate;
    private int veeAlsFireWait,veeAlsPulseIndex;
    // V8 T02: separate, reproducible sequence for pulse strength only.
    // Keep advancing across lifts without consuming the engine's noise stream.
    private int veeAlsGainState=0x474d5202;
    private double veeAlsNextGain(){
        int r=veeAlsGainState;
        r^=r<<13;
        r^=r>>>17;
        r^=r<<5;
        veeAlsGainState=r;
        double u=(r>>>8)/16777216.0;
        // Keep every pulse audible. Softer hits are more frequent than hard accents.
        return .46+1.30*u*u;
    }

    /** Detectable lift events and actual synthesized exhaust pulse events (testing). */
    public int veeAntiLagActivations,veeAntiLagPulses;
    /** V8 gains. Ignition depth 0..1, other trims 0..2. */
    public volatile double veeIgnitionVol=1,veeCombustionVol=1,veeClunkVol=.90,veeExhaustCrackVol=.90;
    public volatile double veeAntiLagVol=1;
    public volatile double veeBassVol=1;
    /** T03 resonance gain. */
    public volatile double veeBoomVol=1;
    // RALLY sound-only launch layer: idle continues underneath the pops.
    // BRAKE RELEASE: randomized cadence AND independent burst gain.
    // NEW N-THROTTLE PRESS: both cadence and gain remain randomized, using the
    // SAME transient timbre, with a broader interval range. Never touches the V8 preset or its random state.
    // Launch acoustic RPM is independent of vehicle telemetry and normal pitch.
    // Target is the FINAL audible 3000 RPM (including the global +500 trim).
    private boolean rallyPitchLive,rallyPitchJoining,rallyActualRise;
    private double rallyPitchAge,rallyPitchStart,rallyPitchCurrent,rallyJoinAge,rallyJoinStart,rallyJoinDuration,rallyJoinDirection;
    private double rallyActualRpm=Double.NaN;
    public double rallyLaunchBaseToneRpm(){return rallyPitchCurrent;}
    public double rallyLaunchToneAge(){return rallyPitchAge;}
    public boolean rallyLaunchPopAudible;
    private static double rallyEase(double u){u=Math.max(0,Math.min(1,u));return u*u*(3-2*u);}
    private double rallyLaunchTone(double base){
        boolean neutral=rallyLaunchEnabled&&running&&rallyGear==0;
        if(neutral){
            if(!rallyPitchLive){
                rallyPitchLive=true;rallyPitchJoining=false;rallyPitchAge=0;rallyPitchStart=rallyPitchCurrent=base;
            }
            rallyPitchAge+=1/rate;
            double floor;
            if(rallyPitchAge<.3)floor=rallyPitchStart+(RALLY_LAUNCH_TARGET+150-rallyPitchStart)*rallyEase(rallyPitchAge/.3);
            else if(rallyPitchAge<.8)floor=RALLY_LAUNCH_TARGET+150*(1-rallyEase((rallyPitchAge-.3)/.5));
            else floor=RALLY_LAUNCH_TARGET;
            rallyPitchCurrent=Math.max(base,floor);
        }else{
            if(rallyPitchLive){
                rallyPitchLive=false;rallyPitchJoining=running;rallyJoinAge=0;rallyJoinStart=rallyPitchCurrent;
                rallyJoinDirection=Math.signum(rallyJoinStart-base);
                rallyJoinDuration=rallyJoinDirection>0?2.0:1.0;
            }
            if(rallyPitchJoining){
                rallyJoinAge+=1/rate;
                // Immediate rendezvous if normal tracked pitch reaches the
                // previous virtual pitch, otherwise finish in 1/2 seconds.
                if(!running||rallyJoinAge>=rallyJoinDuration||rallyJoinDirection==0||
                    (rallyPitchCurrent-base)*rallyJoinDirection<=0){
                    rallyPitchJoining=false;rallyPitchCurrent=base;
                }else rallyPitchCurrent=rallyJoinStart+(base-rallyJoinStart)*rallyEase(rallyJoinAge/rallyJoinDuration);
            }else rallyPitchCurrent=base;
        }
        return rallyPitchCurrent;
    }
    private volatile boolean rallyLaunchEnabled,rallyLaunchRandomCadence;
    private double rallyLaunchMix,rallyBurstTime=-1,rallyBurstInterval=1.0/14.6,rallyBurstGain,rallyLaunchNoiseLp;
    private int rallyRandomState=0x20324c57;
    private final UserRallyFx.PopCadence rallyLaunchCadence=new UserRallyFx.PopCadence(0x4932304c);
    private double rallyLaunchFiringsLeft,rallyLaunchFiringsTotal;
    public int rallyLastBurstFireCount;
    private double rallyWhinePhase,rallySpeedKph;
    private int rallyGear,rallyPreviousDriveGear;private double rallyClutchTime=-1;
    public final UserRallyFx rallyDriveEffects;
    // Engine-order response triggered by an actual pop onset. No free-running
    // vibrato between sparse impacts; same envelope for launch and drive.
    private static final class RallyPopBeat {
        private final double dt,k;
        private double age=1,duration=.1,depth,value;
        private int rng=0x57424334;
        RallyPopBeat(double rate){dt=1/rate;k=1-Math.exp(-dt/.0025);}
        void clear(){age=1;depth=value=0;}
        void reset(){clear();rng=0x57424334;}
        private double random(){
            int x=rng;x^=x<<13;x^=x>>>17;x^=x<<5;rng=x;return (x>>>8)/16777216.;
        }
        void cue(double amount,double period){
            depth=Math.max(0,Math.min(110,amount));
            // One brief dip and rebound, completed within the estimated next
            // pop gap; a sparse low-RPM tail is not a continuous oscillator.
            // Independent random cycle velocity per impact. Pop cadence and
            // gain RNG are untouched; onsets are still locked to each pop.
            duration=Math.max(.018,Math.min(.095+.065*random(),period*(.56+.39*random())));
            age=0;
        }
        double step(){
            double goal=age<duration?-depth*Math.sin(2*Math.PI*age/duration):0;
            if(age<duration)age+=dt;
            value+=(goal-value)*k;
            if(age>=duration&&Math.abs(value)<.001)value=0;
            return value;
        }
    }
    private final RallyPopBeat rallyPopBeat;
    private boolean rallyBeatLaunch;
    // Source-clock and telemetry remain independent of this acoustic trim.
    public double rallyLastBeatPressure=1;
    public double rallyLastBeatDurationSeconds(){return rallyPopBeat.duration;}
    private final UserRallyFx.PopVoice launchPop,shiftPop;
    public double rallyLastPopOutput;
    public boolean rallyLimiterActive(){return p.rally&&limiting;}
    /** RALLY shift exhaust transient gain, before the peak limiter. */
    public volatile double rallyShiftPopVol=6.0;
    // Match existing softclip at |x|=2, then use a smooth asymptote instead of its flat top.
    static double rallyShiftPeakLimit(double x){
        double a=Math.abs(x);
        if(a<=2)return softclip(x);
        return Math.copySign(1-(1.0/63)/(1+(25.0/7)*(a-2)),x);
    }
    private double nextRallyRandom(){
        int x=rallyRandomState;
        x^=x<<13;x^=x>>>17;x^=x<<5;
        rallyRandomState=x;
        return (x>>>8)/16777216.0;
    }
    /** Set phase from UserLaunch, not directly from pedal position.
     *  randomCadence latches ON after the first N-throttle press until D/abort. */
    public void setRallyLaunchMode(boolean active,boolean randomCadence){
        boolean wasOn=rallyLaunchEnabled;
        rallyLaunchEnabled=p.rally&&active;
        rallyLaunchRandomCadence=rallyLaunchEnabled&&randomCadence;
        if(rallyLaunchEnabled)rallyDriveEffects.update(0,0,false);
        if(!wasOn&&rallyLaunchEnabled){
            rallyBurstTime=-1;rallyBurstInterval=1.0/14.6;rallyLaunchFiringsLeft=0;
        }
        if(!rallyLaunchEnabled){rallyBurstTime=-1;rallyBurstInterval=1.0/14.6;rallyLaunchFiringsLeft=0;}
    }
    /** Convenience call: activation pop cadence and gain are both random. */
    public void setRallyLaunchEnabled(boolean active){setRallyLaunchMode(active,false);}
    public boolean rallyLaunchEnabled(){return rallyLaunchEnabled;}
    public boolean rallyLaunchRandomCadence(){return rallyLaunchRandomCadence;}
    public int rallyLaunchBursts,rallyActivationCadenceBursts,rallyRandomCadenceBursts;
    /** Instrumentation for deterministic tests and off-line visualization only. */
    public double rallyLastBurstGain,rallyLastBurstIntervalSeconds;
    /** Audible 4-cyl firing-order wobble locked to each launch pop's beat.
     *  This is a sound-only virtual RPM deviation, NEVER a CAN/ECU/TCU command. */
    public double rallyLastVirtualRpmDelta;
    public double rallyLastVirtualRpm;
    public double rallyMaxAbsVirtualRpmDelta;

    private VeeResonance veeMainBody,veeUpperBody;
    // Unit-peak digital band-pass in transposed direct form II.
    // Only the engine signal excites these modes. No free-running tone.
    private static final class VeeResonance {
        private final double b,a1,a2;
        private double z1,z2;
        VeeResonance(double rate,double hz,double q){
            double w=2*Math.PI*hz/rate,alpha=Math.sin(w)/(2*q);
            b=alpha/(1+alpha);
            a1=-2*Math.cos(w)/(1+alpha);
            a2=(1-alpha)/(1+alpha);
        }
        double step(double x){
            double y=b*x+z1;
            z1=z2-a1*y;
            z2=-b*x-a2*y;
            return y;
        }
    }
    /** The active ALS window before the short release tail. */
    public boolean veeAntiLagActive(){return p.vee&&veeAlsRemaining>0;}
    /** Instrumentation: one cut, engagement clunk and exhaust crack per qualifying DCT upshift. */
    public int veeIgnitionCuts,veeMechanicalClunks,veeExhaustCracks;
    /** Number of actual skipped combustion strokes and one re-light per qualifying upshift. */
    public int veeSkippedFirings,veeRelightEvents;

    final UserShift edge=new UserShift(UserShift.RALLY);
    private double shiftGain=1;
    public static final int RALLY_LIMIT_RPM=RALLY_RPM-50;
    public void applyRallyLaunch(UserLaunch.Output out){
        if(!p.rally)return;
        setRallyLaunchMode(out!=null&&!out.driveSelectedNow&&out.mode!=UserLaunch.Mode.NORMAL_ENGINE,
            out!=null&&out.mode==UserLaunch.Mode.LAUNCH_POP_AND_BANG);
    }
    public UserRally(){this(RATE,voice(0,0));}
    public UserRally(double rate,Voice v){this.rate=rate;rallyDriveEffects=new UserRallyFx(rate);rallyPopBeat=new RallyPopBeat(rate);
        launchPop=new UserRallyFx.PopVoice(rate);shiftPop=new UserRallyFx.PopVoice(rate);
        interval=rate*.05;use(v);}

    /** Switches the voice in place: inputs, phase and smoothing carry on, so there is no gap. */
    public void use(Voice v){
        edge.reset();shiftGain=1;
        if(v.vee||(p!=null&&p.vee)){
            lastGear=0;crackN=0;crackWait=0;shiftHold=0;bubbleT=0;brapT=0;
        }
        p=v;
        if(v.vee){
            rpm=soundRpm(rpm);targetRpm=soundRpm(targetRpm);
            lastRaw=soundRpm(lastRaw);
        }
        veeMainBody=v.vee?new VeeResonance(rate,v.rally?220:165,4.8):null;
        veeUpperBody=v.vee?new VeeResonance(rate,v.rally?350:218,6.2):null;
        // Voice selection cannot carry a cut/clunk from the previous preset into the next one.
        veeCutTime=-1;veeClunkWait=-1;veeClunkTime=-1;veeCrackWait=-1;veeCrackTime=-1;veeShiftLock=0;
        veeCutChatterEnv=0;veeRelightEnv=0;veeRelitThisShift=false;
        veeAlsRemaining=0;veeAlsPulseEnvelope=0;veeAlsGate=0;veeAlsFireWait=0;veeAlsPulseIndex=0;veeBoostedReleaseWindow=0;
        rallyLaunchEnabled=false;rallyLaunchRandomCadence=false;rallyLaunchMix=0;
        rallyPitchLive=rallyPitchJoining=rallyActualRise=rallyLaunchPopAudible=false;rallyPitchAge=rallyPitchCurrent=0;rallyActualRpm=Double.NaN;
        rallyBurstInterval=1.0/14.6;rallyBurstTime=-1;rallyLaunchNoiseLp=0;
        rallyRandomState=0x20324c57;rallyLaunchCadence.reset();rallyLaunchFiringsLeft=rallyLaunchFiringsTotal=0;rallyLastBurstFireCount=0;rallyLastBurstGain=0;rallyLastBurstIntervalSeconds=0;
        rallyLastVirtualRpmDelta=0;rallyLastVirtualRpm=0;rallyMaxAbsVirtualRpmDelta=0;
        rallyWhinePhase=0;rallyGear=rallyPreviousDriveGear=0;rallySpeedKph=0;rallyClutchTime=-1;
        rallyLaunchBursts=0;rallyActivationCadenceBursts=0;rallyRandomCadenceBursts=0;
        rallyDriveEffects.reset();launchPop.reset();shiftPop.reset();rallyPopBeat.reset();rallyBeatLaunch=false;rallyLastBeatPressure=1;
        if(v.rally){blowoff=0;liftTimer=0;popT=-1;}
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

    /** NaN rpm (engine off, stale data, reverse) fades to silence; pedal 0..1; boost in bar (negative = vacuum). */
    public void set(double rpm,double pedal,double boost){set(rpm,pedal,boost,-1,false,Double.NaN);}
    /** As set(rpm, pedal, boost), with the gear (1..7, anything else = unknown) and whether it is a DCT's own gear signal
     *  (an upshift there is the crack's cue; a 6MT's gear is worked out from rpm and speed, too late for it). */
    public void set(double rpm,double pedal,double boost,int gear,boolean dct){
        set(rpm,pedal,boost,gear,dct,Double.NaN);
    }
    /** Speed qualifies V8 DCT events. Use NaN when speed is unavailable. */
    public void set(double rpm,double pedal,double boost,int gear,boolean dct,double speedKph){
        final double measuredRpm=rpm; // real RPM, before pitch compensation
        if(p.rally){
            if(UserShift.finite(measuredRpm)&&UserShift.finite(rallyActualRpm)){
                if(measuredRpm>rallyActualRpm+2)rallyActualRise=true;
                else if(measuredRpm<rallyActualRpm-2)rallyActualRise=false;
            }
            rallyActualRpm=measuredRpm;
        }
        rpm=soundRpm(p.rally&&UserShift.finite(measuredRpm)&&measuredRpm>300?measuredRpm+RALLY_PITCH_OFFSET:measuredRpm);
        if(p.rally){
            int next=(gear>=1&&gear<=7)?gear:0;
            if(next==1&&running&&pedal>.25&&lastPedal<.12&&speedKph<3)
                rallyClutchTime=0; // clutch engagement only, NOT a sequential upshift
            rallyGear=next;rallySpeedKph=(!Double.isNaN(speedKph)&&!Double.isInfinite(speedKph))?speedKph:0;
        }
        running=p.rally?UserShift.finite(measuredRpm)&&measuredRpm>300:!Double.isNaN(rpm)&&rpm>300;
        if(p.rally&&!running)setRallyLaunchMode(false,false);
        boolean shiftReady=p.vee&&running&&dct&&speedKph>=(p.rally?1:8)&&speedKph<=260&&(!p.rally||!rallyLaunchEnabled);
        double pd0=Double.isNaN(pedal)?0:Math.max(0,Math.min(1,pedal));
        int g=gear>=1&&gear<=7?gear:0;boolean up=false,down=false;
        if(running&&g>0&&lastGear>0){up=g>lastGear;down=g<lastGear;}
        edge.input(measuredRpm,pedal,gear,p.vee&&running&&dct&&!rallyLaunchEnabled,speedKph);
        if(p.rally){
            boolean driveEligible=running&&g>0&&!rallyLaunchEnabled;
            // Determine downshift independently of speed-qualified shift audio.
            boolean coastDownshift=driveEligible&&rallyPreviousDriveGear>g&&g>0;
            // Limiter must take precedence over an ALS stop to avoid even
            // scheduling a final volley on the same telemetry frame.
            boolean limiterNow=limiterVol>0&&running&&pd0>LIMIT_PEDAL&&measuredRpm>=redline-50;
            if(!limiterNow)rallyDriveEffects.update(measuredRpm,pedal,driveEligible,coastDownshift);
            rallyPreviousDriveGear=driveEligible?g:0;
            // One strong single exhaust transient for each actual gear change. No neutral/clutch pseudo-shift.
            if((edge.up||edge.down)&&!limiterNow){
                veeCrackWait=0;veeCrackTime=-1;
            }
        }
        // Trigger once on a measured DCT upshift. Clunk and exhaust are independent.
        if(edge.up){
            veeClunkWait=.008;
            if(edge.gain>0){
                shiftGain=edge.gain;
                veeCutTime=0;veeClunkWait=.045;veeRelitThisShift=false;veeIgnitionCuts++;
                veeCutChatterEnv=.65*shiftGain*Math.max(0,Math.min(1,veeIgnitionVol));
            }
        }else if(edge.down&&speedKph>=8&&measuredRpm>=1800&&veeShiftLock<=0){
            veeClunkWait=.008;veeShiftLock=.30;
        }
        if(p.vee)lastGear=shiftReady?g:0;
        else if(g>0||!running)lastGear=g;
        if(running){
            targetRpm=rpm;
            if(rpm!=lastRaw){   // a new CAN sample (held values repeat between frames)
                if(!Double.isNaN(lastRaw)&&sinceNew>0){
                    // A step faster than 5000 rpm/s is a gear change or a clutch event, not a trend: hold it.
                    double sl=(rpm-lastRaw)/sinceNew;
                    slope=Math.abs(sl)*rate>5000?0:sl;interval=sinceNew;
                    boolean drop=-sl*rate>5000&&lastPedal>.5&&lastRaw>3000;
                    if(drop&&!p.vee&&p.brap>0&&shiftHold<=0){brapT=.12;shiftCracks++;}   // a flat-out upshift: ignition cut
                    if(drop&&!p.vee&&!dct&&crackVol>0&&p.brap<=0&&shiftHold<=0)crack();   // 6MT: the same rpm drop is the upshift
                }
                lastRaw=rpm;sinceNew=0;
            }
        }else{lastRaw=Double.NaN;slope=0;}
        double pd=pd0,b=Double.isNaN(boost)?0:boost;
        if(!p.rally&&lastPedal-pd>.25&&Math.max(b,peakBoost)>.3)blowoff=Math.min(1,Math.max(b,peakBoost));
        if(!p.rally&&lastPedal>.2&&pd<.05)liftTimer=p.popWindow*popLen;
        // V8 V8: a sharp lift immediately following boosted acceleration arms
        // 1.55 s of simulated anti-lag exhaust stutter. Sustained coast and
        // ordinary gear changes never re-trigger it.
        if(p.vee&&(!running||Double.isNaN(pedal))){
            veeBoostedReleaseWindow=0;veeAlsRemaining=0;peakBoost=0;
        }
        if(p.vee&&!p.rally&&running&&pd>=.55&&rpm>=2400
                &&Math.max(peakBoost,b)>=.40)veeBoostedReleaseWindow=.36;
        if(p.vee&&!p.rally&&running&&lastPedal>.12&&pd<=.12
                &&veeBoostedReleaseWindow>0&&rpm>=2400
                &&Math.max(peakBoost,b)>=.40){
            veeAlsRemaining=V8_ALS_WINDOW;
            veeAlsStrength=Math.max(.60,Math.min(1.0,
                    .70+.30*Math.max(0,Math.min(1,Math.max(peakBoost,b)/1.2))));
            veeAlsFireWait=0;veeAlsPulseIndex=0;veeBoostedReleaseWindow=0;
            veeAntiLagActivations++;
        }
        // A pedal re-application extinguishes the event, with a smoothed gate
        // in render() to avoid audible discontinuities.
        if(p.vee&&pd>.24)veeAlsRemaining=0;
        if(!p.vee&&crackVol>0&&up){   // (off: nothing here, so the sound stays sample for sample what it was)
            if(dct&&lastPedal>.3&&shiftHold<=0){if(p.brap>0){brapT=.12;shiftCracks++;}else crack();}   // a DCT upshift under load: once, brap or crack
            if(brapT>0||crackN>0)shiftHold=SHIFT_HOLD;}   // the rpm drop that follows is the same shift
        if(!p.vee&&down&&bubbleVol>0&&pd0<=.2&&rpm/redline>=.35&&bubbleT<=0){double n=Math.min(1,rpm/redline);
            if(noise()*.5+.5<.2+.45*n){bubbleLen=.12+.25*n;bubbleT=bubbleLen;}}   // not every downshift: likelier high up
        // The optional limiter affects audio alone and is off by default.
        limiting=limiterVol>0&&running&&pd0>LIMIT_PEDAL
                &&(p.vee?(p.rally?measuredRpm>=redline-50:rpm>=V8_RPM):rpm/redline>=LIMIT_AT);
        if(p.rally&&limiting){
            // The entire limiter window (CUT and RUN) is engine-only.
            // Cancel any existing ALS/shift/launch exhaust tail without an
            // end cluster, but keep the following accelerator lift armed.
            rallyDriveEffects.suppressForLimiter(g>0&&!rallyLaunchEnabled);
            veeCrackWait=veeCrackTime=-1;rallyBurstTime=-1;popT=-1;
        }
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
        // T03 reference balance at the standard 100% mix settings.
        if(P.vee){popC=1-(1-P.popChance)*(popRate*.30);if(!P.rally){tv*=.55;bv*=.23;}}
        double k=1-Math.exp(-1/(.08*rate)),ka=1-Math.exp(-1/(.025*rate)),kr=lead>0?1-Math.exp(-1/(.03*rate)):k,leadN=lead*rate,ke=1-Math.exp(-1/(.15*rate)),
            pulseDecay=Math.exp(-1/(.0025*rate)),blowDecay=Math.exp(-1/(.15*rate)),dt=n/rate;
        if(!running&&master<1e-5){master=0;for(int i=0;i<n;i++)out[off+i]=0;return;}   // fully faded: silence
        double load=pedal;
        double boom=P.vee?Math.max(0,Math.min(2,veeBoomVol)):0;
        double cam=P.camRpm>0?Math.max(0,Math.min(1,(rpm-P.camRpm)/250+.5)):0,lift=1+P.camLift*cam;   // 250 rpm crossfade at the changeover
        for(int m=0;m<16;m++)amp[m]=(P.coast[m]+(P.full[m]-P.coast[m])*load)*(m>=5?lift:1);
        double flowK=1+.6*P.camLift*cam,cut=brapT>0?.35:1;   // the ignition cut drops the engine itself under the brap
        liftTimer=Math.max(0,liftTimer-dt);flameHold=Math.max(0,flameHold-dt);brapT=Math.max(0,brapT-dt);
        shiftHold=Math.max(0,shiftHold-dt);bubbleT=Math.max(0,bubbleT-dt);
        if(P.vee)veeShiftLock=Math.max(0,veeShiftLock-dt);
        if(P.vee)veeBoostedReleaseWindow=Math.max(0,veeBoostedReleaseWindow-dt);
        boolean cutNow=false;   // the limiter: cut LIMIT_CUT s, run LIMIT_RUN s, while it holds
        if(limiting){limitT+=dt;double cyc=LIMIT_CUT+LIMIT_RUN;cutNow=limitT%cyc<LIMIT_CUT;}else limitT=0;
        if(cutNow||crackN>0)cut=Math.min(cut,crackN>0?.15:.4);
        double lv=Math.min(2,limiterVol),cv=Math.min(2,crackVol),uv=Math.min(2,bubbleVol);
        for(int i=0;i<n;i++){
            if(leadN>0&&running&&!Double.isNaN(lastRaw)){   // predicted rpm, never more than 400 rpm from the last sample
                double ahead=Math.min(sinceNew+leadN,leadN+1.5*interval);
                targetRpm=soundRpm(lastRaw+Math.max(-400,Math.min(400,slope*ahead)));
            }
            sinceNew++;
            rpm+=(targetRpm-rpm)*kr;pedal+=(targetPedal-pedal)*(targetPedal>pedal?ka:k);/* pressing follows in 25 ms, lifting eases off over 80 ms */boost+=(targetBoost-boost)*k;
            master+=((running?1:0)-master)*ke;
            final double trackedRpm=rpm;
            if(P.rally)rpm=rallyLaunchTone(trackedRpm);
            // During a rising neutral rev above the 3000 audible floor,
            // suspend launch pops; allow them again as RPM falls even above
            // the floor. Delay first pops by 500ms after activation.
            boolean launchPopAllowed=P.rally&&rallyPitchLive&&rallyPitchAge>=.5&&!limiting
                    &&!(rallyActualRise&&targetPedal>.02&&targetRpm>RALLY_LAUNCH_TARGET);
            if(P.rally)rallyLaunchPopAudible=launchPopAllowed;

            // Pop pulse scheduler runs BEFORE the combustion phase advance so
            // the same beat drives both the exhaust impact and a subtle cam-like
            // cyclic idle RPM wobble (virtual, synth-only). No pre-rendered PCM.
            // Launch sound has a 3000-rpm virtual floor; keep the same
            // two-firings/rev cadence even if real neutral RPM is idle.
            final double launchClockRpm=Math.max(RALLY_LAUNCH_TARGET,rpm);
            if(launchPopAllowed){
                rallyLaunchFiringsLeft-=UserRallyFx.PopCadence.firingRate(launchClockRpm)/rate;
            }
            if(launchPopAllowed && (rallyBurstTime<0||rallyLaunchFiringsLeft<=0)){
                rallyBurstTime=0;
                double u=nextRallyRandom();
                rallyBurstGain=UserRallyFx.PopVoice.randomGain(u);
                rallyLastBurstGain=rallyBurstGain;
                rallyLastBurstFireCount=rallyLaunchCadence.next(launchClockRpm);
                rallyLaunchFiringsTotal=rallyLastBurstFireCount;
                rallyLaunchFiringsLeft=Math.max(0,rallyLaunchFiringsLeft+rallyLaunchFiringsTotal);
                rallyBurstInterval=UserRallyFx.PopCadence.seconds(rallyLastBurstFireCount,launchClockRpm);
                rallyLastBurstIntervalSeconds=rallyBurstInterval;
                rallyBeatLaunch=true;
                double depth=110*(.38+.62*(1-pedal))*Math.min(1,rallyBurstGain/1.25);
                rallyPopBeat.cue(depth,rallyBurstInterval);
                rallyLaunchBursts++;
                if(rallyLaunchRandomCadence)rallyRandomCadenceBursts++;
                else rallyActivationCadenceBursts++;
            }
            if(P.rally&&!launchPopAllowed)rallyLaunchFiringsLeft=0;
            double virtualRpmDelta=0;
            if(P.rally&&!limiting){
                virtualRpmDelta=rallyPopBeat.step()*(rallyBeatLaunch?rallyLaunchMix:1);
            }else if(P.rally)rallyPopBeat.clear();
            // Same physical firing order / RPM tracking, but the engine and
            // exhaust body breathe around the actual pop pulse.
            rallyLastBeatPressure=1+.0017*virtualRpmDelta;
            rallyLastVirtualRpmDelta=virtualRpmDelta;
            rallyLastVirtualRpm=rpm+virtualRpmDelta;
            rallyMaxAbsVirtualRpmDelta=Math.max(rallyMaxAbsVirtualRpmDelta,Math.abs(virtualRpmDelta));
            double f=(rpm+virtualRpmDelta)/120;   // half-order, real+virtual sound RPM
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
                else if(!P.rally&&cutNow&&fire%2==0&&master>.3&&noise()>-.2){   // legacy non-RALLY limiter exhaust pop
                    popT0=P.popT0*(.85+.15*noise());popA=(.9+.2*noise())*lv;popB=2.1;popTau=.015;popT=0;}
                else if(bubbleT>0&&pedal<.25&&master>.3&&noise()>.1){   // downshift bubble: a short burble fading over its length
                    double fade=bubbleT/bubbleLen;popT0=P.popT0*(1+.25*noise());popA=(.5+.35*fade)*uv;popB=1.8+.4*noise();popTau=.012;popT=0;}
                pulse=P.cyl[fire%nc]*(1+P.jitter*noise());
                if(P.vee&&veeCutTime>=0){
                    // Interrupt individual firing events instead of treating the ignition cut
                    // as nothing more than a global volume duck. A short residual chatter
                    // remains at the absent combustion beats; power strokes resume at re-light.
                    double age=veeCutTime,ig=shiftGain*Math.max(0,Math.min(1,veeIgnitionVol));
                    if(ig>.01&&age>=.012&&age<.075){
                        pulse*=1-.96*ig;
                        veeCutChatterEnv=.88*ig;
                        veeSkippedFirings++;
                    }else if(ig>.01&&age>=.075&&!veeRelitThisShift){
                        pulse*=1+.36*ig;
                        veeRelitThisShift=true;
                        veeRelightEnv=1.30*ig;
                        veeRelightPhase=0;
                        veeRelightEvents++;
                    }
                }
                if(P.vee&&veeAlsRemaining>0&&targetPedal<.20&&rpm>1900){
                    if(--veeAlsFireWait<=0){
                        // Preserve the V3 cadence of 12, 15, 9 V8 firings between pulses.
                        veeAlsPulseIndex++;
                        veeAntiLagPulses++;
                        veeAlsFireWait=9+((veeAlsPulseIndex*3)%9);
                        veeAlsPulseEnvelope=veeAlsNextGain();
                        veeAlsPulsePhase=0;
                    }
                }
                if(P.clatter>0)clatterEnv=1;
                if(brapT>0&&fire%2==0&&master>.3&&popRate>0){   // brap: every other firing in the cut cracks in the exhaust (a short volley); the 팝 trim scales it
                    popT0=P.popT0*(.6+.2*noise());popA=(1.1+.2*noise())*P.brap*Math.min(1.5,popRate);popB=1.8+.4*noise();popTau=.02;popT=0;}
                // Overrun burble: a firing-locked, random subset of thuds gives the "du-du-du" that slows with the rpm.
                if(!P.rally&&liftTimer>0&&pedal<.05&&rpm>P.popRpm&&noise()>popC){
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
            double nz=noise();
            v+=pulse*(pl[0]+pl[1]*.15*nz)*(pl[2]+pl[3]*pedal);   // combustion pulse with noise in it
            v+=nz*.25*P.flow*flowK*(.2+pedal)*Math.min(1,rpm/4000);    // intake / flow noise with load (and the cam)
            if(P.vee){
                // V8: 4th-order V8 pressure rhythm, dense 6th/8th order
                // harmonics under boost; irregular rolling exhaust off-throttle.
                // Engine orders remain locked to measured RPM, not a fixed sample.
                double revRise=Math.max(0,Math.min(1,(rpm-2400)/3900));
                if(P.rally){
                    // I4: main order 2 = m4 of 720-degree phase (not V8 m8).
                    v+=(.13*Math.sin(phase*4)+.15*Math.sin(phase*8)
                         +.09*Math.sin(phase*12))*revRise*(.25+.75*pedal);
                }else v+=(.11*Math.sin(phase*8)+.14*Math.sin(phase*12)
                     +.12*Math.sin(phase*16))*revRise*(.25+.75*pedal);
                if(pedal<.15&&rpm>1600){
                    double coast=(.15-pedal)/.15;
                    v+=(.16*Math.sin(phase*4)+(P.rally?.07:.095)*Math.sin(phase*8)
                         +.0162*nz)*coast;
                }
            }
            pulse*=pulseDecay;
            double y=v*P.dry;
            for(int b=0;b<nf;b++){
                double[] c=bq[b],s=st[b];
                double o=c[0]*v+c[1]*s[0]+c[2]*s[1]-c[3]*s[2]-c[4]*s[3];
                s[1]=s[0];s[0]=v;s[3]=s[2];s[2]=o;
                y+=o*P.formants[b][2]*3;
            }
            double dc=y-hpIn+.995*hp;hpIn=y;hp=dc;
            if(P.vee&&veeBassVol>0){
                // V8 V3: RPM-synchronous low-order V8 exhaust body.
                // Half-order phase represents a 720-degree crank cycle: 2/3/4
                // multiples here are 1st/1.5th/2nd engine orders, under the
                // V8's 4th-order firing note. Their beating recreates the deep,
                // uneven rumble without adding a fixed-pitch bass drone.
                // These orders sweep from about 45-210 Hz through the preview
                // and remain distinct from the ignition-cut and ALS envelopes.
                double revFade=Math.max(0,Math.min(1,(rpm-2200)/4600));
                double lowOrders=P.rally
                        ?(.23*Math.sin(2*phase)+.46*Math.sin(4*phase)+.24*Math.sin(8*phase))
                        :(.46*Math.sin(2*phase)+.42*Math.sin(3*phase)+.33*Math.sin(4*phase));
                double bankPulse=P.rally?1.0:(.88+.12*Math.sin(phase));
                double bassTrim=Math.max(0,Math.min(2,veeBassVol));
                dc+=lowOrders*bankPulse*(.90-.24*revFade)
                        *(.80+.20*pedal)*1.12*master*bassTrim;
            }
            if(P.vee){
                // Pressure before the ignition cut, clunk, overrun and ALS. A lighter
                // response off throttle leaves room for the T02 transients.
                double body=veeMainBody.step(dc);
                double edge=veeUpperBody.step(dc);
                if(boom>0)dc+=boom*(.43+.57*pedal)*(.36*body+.19*edge);
            }
            double level=master*Math.min(1,rpm/800)*(.45+.55*pedal)*(.60+.40*Math.min(1,rpm/6000))*cut;
            if(clatterEnv>.001){clatLp+=(nz-clatLp)*.55;dc+=(nz-clatLp)*clatterEnv*P.clatter*.5*(.4+.6*pedal);clatterEnv*=.93;}   // diesel knock: a ~1 ms bright click
            double s=dc*level*ev*(P.rally?rallyLastBeatPressure:1);
            boolean rallyShiftTransient=false;
            double rallyPopReturn=0,rallyPopDuck=1;
            if(P.vee){
                // Ignition Cut: firing events are suppressed above, while the regular engine
                // fundamental falls in ~8 ms, stays cut, then returns by ~128 ms.
                if(veeCutTime>=0){
                    double age=veeCutTime;
                    double gate=age<.008?age/.008:age<.077?1:Math.max(0,(.128-age)/.051);
                    double ig=shiftGain*Math.max(0,Math.min(1,veeIgnitionVol));
                    s*=1-.90*gate*ig;
                    // Irregular residual combustion between individual skipped power strokes.
                    // Short low-mid texture; the dedicated exhaust crack remains independent.
                    if(age>=.022&&age<.105){
                        veeAfterLp+=(nz-veeAfterLp)*.11;
                        double a=Math.exp(-(age-.022)*27)*ig*(.35+.65*pedal)*master*ev;
                        double ct=Math.max(0,Math.min(2,veeCombustionVol));
                        s+=(veeAfterLp*.13+Math.sin(phase*4)*.095)*a*ct;
                    }
                    veeCutTime+=1/rate;if(veeCutTime>=.128)veeCutTime=-1;
                }
                // The missing firing beats retain a very short, irregular low-mid click.
                // Re-light adds a single pressure thump at the first resumed combustion stroke.
                if(veeCutChatterEnv>1e-5){
                    veeCutChatterLp+=(nz-veeCutChatterLp)*.16;
                    double ct=Math.max(0,Math.min(2,veeCombustionVol));
                    // Sharp, phase-locked pressure pulse with a short broadband ignition edge.
                    s+=((nz-veeCutChatterLp)*.20+Math.sin(phase*4)*.26
                            +Math.sin(phase*8)*.10)
                        *veeCutChatterEnv*ct*master*ev*(.4+.6*pedal);
                    veeCutChatterEnv*=Math.exp(-1/(.004*rate));
                }
                if(veeRelightEnv>1e-5){
                    veeRelightPhase+=2*Math.PI*145/rate;
                    if(veeRelightPhase>=2*Math.PI)veeRelightPhase-=2*Math.PI;
                    double ct=Math.max(0,Math.min(2,veeCombustionVol));
                    // First resumed combustion stroke: low pressure thump + high-order rasp.
                    s+=( .36*Math.sin(veeRelightPhase)+.15*Math.sin(phase*8) )
                        *veeRelightEnv*ct*master*ev*(.4+.6*pedal);
                    veeRelightEnv*=Math.exp(-1/(.018*rate));
                }
                // Rattling pressure pulses after throttle lift, independent of
                // gearbox ignition cut, dog clunk, ordinary overrun pops and BOV.
                // All frequencies stay below the 11,025 Hz synthesis Nyquist limit.
                if(veeAlsRemaining>0&&targetPedal<.24&&rpm>1900)
                    veeAlsRemaining=Math.max(0,veeAlsRemaining-1/rate);
                else veeAlsRemaining=0;
                double sustain=Math.sqrt(veeAlsRemaining/V8_ALS_WINDOW);
                double targetGate=veeAlsRemaining>0?sustain:0;
                veeAlsGate+=(targetGate-veeAlsGate)
                    *(1-Math.exp(-1/((targetGate>veeAlsGate?.012:.025)*rate)));
                if(veeAlsPulseEnvelope>1e-5){
                    veeAlsPulsePhase+=2*Math.PI*135/rate;
                    if(veeAlsPulsePhase>=2*Math.PI)veeAlsPulsePhase-=2*Math.PI;
                    veeAlsNoiseLp+=(nz-veeAlsNoiseLp)*.19;
                    double dryCrackle=nz-veeAlsNoiseLp;
                    double pressure=.61*Math.sin(veeAlsPulsePhase)
                            +.22*Math.sin(2*veeAlsPulsePhase)
                            +.63*dryCrackle+.16*veeAlsNoiseLp;
                    s+=pressure*veeAlsPulseEnvelope*veeAlsGate*veeAlsStrength
                            *1.82*master*ev*Math.max(0,Math.min(2,veeAntiLagVol));
                    veeAlsPulseEnvelope*=Math.exp(-1/(.017*rate));
                }
                // A short dog-ring engagement is separate from the ignition cut
                // and the later exhaust crack; it is not a sustained high note.
                if(veeClunkWait>=0){
                    veeClunkWait-=1/rate;
                    if(veeClunkWait<0){veeClunkWait=-1;veeClunkTime=0;veeMechanicalClunks++;}
                }
                if(veeClunkTime>=0){
                    double age=veeClunkTime;
                    veeClunkPhase+=2*Math.PI*170/rate;
                    veeClunkMetalPhase+=2*Math.PI*900/rate;
                    veeClunkRaspPhase+=2*Math.PI*1430/rate;
                    if(veeClunkPhase>=2*Math.PI)veeClunkPhase-=2*Math.PI;
                    if(veeClunkMetalPhase>=2*Math.PI)veeClunkMetalPhase-=2*Math.PI;
                    if(veeClunkRaspPhase>=2*Math.PI)veeClunkRaspPhase-=2*Math.PI;
                    veeClunkNoiseLp+=(nz-veeClunkNoiseLp)*.13;
                    // Three damped metal-to-metal impacts within 30 ms: initial
                    // engagement, seating, and tiny backlash click. Never a long
                    // 900/1430 Hz squeal: these tones decay in <~35 ms.
                    double impact=Math.min(1,age/.0012);
                    double body=1.02*Math.sin(veeClunkPhase)*Math.exp(-age*50);
                    double metal=(.74*Math.sin(veeClunkMetalPhase)
                            +.23*Math.sin(2*veeClunkMetalPhase)
                            +.22*Math.sin(veeClunkRaspPhase))*Math.exp(-age*110);
                    double click=(nz-veeClunkNoiseLp)*.66*Math.exp(-age*160);
                    double seat=age>=.013?(nz-veeClunkNoiseLp)*.43*Math.exp(-(age-.013)*185):0;
                    double backlash=age>=.028?(nz-veeClunkNoiseLp)*.23*Math.exp(-(age-.028)*200):0;
                    double clunk=impact*(body+metal+click+seat+backlash);
                    s+=clunk*Math.max(0,Math.min(2,veeClunkVol))*master*ev*(.84+.16*pedal);
                    veeClunkTime+=1/rate;if(veeClunkTime>=.095)veeClunkTime=-1;
                }
                // Ignition-cut exhaust crack: one separate, short broadband pressure pulse
                // after dog engagement, with a second quieter pulse ~23 ms later.
                // No continuous squeal and no reuse of the legacy random pop/crack events.
                if(veeCrackWait>=0){
                    veeCrackWait-=1/rate;
                    if(veeCrackWait<0){veeCrackWait=-1;veeCrackTime=0;veeExhaustCracks++;}
                }
                if(veeCrackTime>=0){
                    double age=veeCrackTime;
                    rallyShiftTransient=P.rally&&rallyShiftPopVol>2;
                    if(P.rally){
                        // One launch-voiced exhaust impact per real gear change.
                        // 6.0 shift trim => strongest tier; no extra pulse scheduler.
                        double gain=3.*Math.max(0,Math.min(6,rallyShiftPopVol))/6.;
                        rallyPopReturn+=shiftPop.sample(age,nz,gain,rallyDriveEffects.downshiftBodyGain());
                        if(gain>0)rallyPopDuck=Math.min(rallyPopDuck,UserRallyFx.PopVoice.duck(age));
                    }else{
                    veeCrackPhase+=2*Math.PI*155/rate;
                    if(veeCrackPhase>=2*Math.PI)veeCrackPhase-=2*Math.PI;
                    veeCrackNoiseLp+=(nz-veeCrackNoiseLp)*.18;
                    double first=Math.min(1,age/.0008)*Math.exp(-age*73);
                    double second=!P.rally&&age>=.023?Math.min(1,(age-.023)/.0008)*Math.exp(-(age-.023)*122):0;
                    double blast=.72*Math.cos(veeCrackPhase)+.64*(nz-veeCrackNoiseLp)+.26*veeCrackNoiseLp;
                    s+=(first+.50*second)*blast*(P.rally?Math.max(0,Math.min(6,rallyShiftPopVol)):Math.max(0,Math.min(2,veeExhaustCrackVol)))
                            *master*ev*(P.rally?1:(.62+.38*pedal));
                    }
                    veeCrackTime+=1/rate;
                    if(veeCrackTime>=.11)veeCrackTime=-1;
                }
            }
            double spool=Math.max(0,Math.min(1,boost/1.2));
            if(spool>0){   // turbo whistle rises with boost, with a slow wobble
                wobblePhase+=2*Math.PI*3.1/rate;
                whistlePhase+=2*Math.PI*(1800+2800*spool+30*Math.sin(wobblePhase))/rate;
                if(whistlePhase>2*Math.PI)whistlePhase-=2*Math.PI;
                s+=Math.sin(whistlePhase)*P.whistle*tv*spool*(.4+.6*pedal)*master;
            }
            if(P.rally){
                int previousPops=rallyDriveEffects.alsPulses;
                // Feed the unmodulated pitch to the scheduler: the effect
                // follows the explosion, it must not change its timing.
                double driveFx=rallyDriveEffects.step(nz,bv,veeAntiLagVol,tv,trackedRpm);
                if(!limiting&&rallyDriveEffects.alsPulses!=previousPops&&veeAntiLagVol>0){
                    rallyBeatLaunch=false;
                    double maxDepth=55+30*Math.max(0,Math.min(1,(rpm-3000)/3500));
                    double relative=Math.min(1,rallyDriveEffects.lastAlsGain
                            *rallyDriveEffects.popGate()*Math.min(1,veeAntiLagVol)/1.25);
                    rallyPopBeat.cue(maxDepth*relative,rallyDriveEffects.lastAlsInterval);
                }
                s+=(driveFx-rallyDriveEffects.popReturn())*master;
                rallyPopReturn+=rallyDriveEffects.popReturn();
                rallyPopDuck=Math.min(rallyPopDuck,rallyDriveEffects.popDuck());
                // RALLY-style RPM-linked gear mesh over the host vehicle's ACTUAL 7DCT gear signal.
                // Do not mistake the 5-speed reference rally gearbox for the host 7-speed DCT.
                // No gearbox whine while stopped in N.
                if(rallyGear>=1&&rallyGear<=7&&rallySpeedKph>2){
                    double meshHz=270+.105*rpm+12*rallyGear;
                    rallyWhinePhase+=2*Math.PI*meshHz/rate;
                    if(rallyWhinePhase>2*Math.PI)rallyWhinePhase-=2*Math.PI;
                    s+=(.064*Math.sin(rallyWhinePhase)+.024*Math.sin(2*rallyWhinePhase))
                            *Math.min(1,rallySpeedKph/24)*(.36+.64*pedal)*master;
                }
                if(rallyClutchTime>=0){
                    double age=rallyClutchTime;
                    double env=Math.exp(-age*26)*Math.min(1,age/.0025);
                    s+=env*(.29*Math.sin(2*Math.PI*99*age)
                          +.12*Math.sin(2*Math.PI*247*age)) * master;
                    rallyClutchTime+=1/rate;
                    if(rallyClutchTime>.22)rallyClutchTime=-1;
                }
                // Pop bursts are layered above the uninterrupted four-cylinder idle.
                // V8 firing-count basis in both launch modes; random count ordering and gain.
                // D/M selection: continue same phase until a NEW pedal press.
                // The same beat also modulates virtual firing RPM above.
                double goal=launchPopAllowed?1:0;
                double mixK=1-Math.exp(-1/(rate*(rallyPitchLive?.10:.045)));
                rallyLaunchMix+=(goal-rallyLaunchMix)*mixK;
                if(!limiting&&rallyLaunchMix>.001 && rallyBurstTime>=0){
                    double bt=rallyBurstTime;
                    rallyPopReturn+=rallyLaunchMix*launchPop.sample(bt,noise(),rallyBurstGain);
                    rallyPopDuck=Math.min(rallyPopDuck,1-(1-UserRallyFx.PopVoice.duck(bt))*rallyLaunchMix);
                    rallyBurstTime+=1/rate;
                }else if(!rallyLaunchEnabled){rallyBurstTime=-1;}
            }
            // Blow-off: a short band-limited hiss (about 1.5-5 kHz), as loud as the boost it dumps.
            if(!P.rally&&blowoff>.001){blowLp+=(nz-blowLp)*.25;blowBp+=((nz-blowLp)-blowBp)*.5;s+=blowBp*P.blowoff*bv*blowoff*master;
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
            double driven=s*P.drive*(volume>1?volume:1);
            double val=rallyShiftTransient?rallyShiftPeakLimit(driven):softclip(driven);
            double outScale=volume<1?volume:1;
            if(P.rally){
                rallyLastPopOutput=limiting?0:rallyPopReturn*master*volume;
                if(!limiting){
                    // Mix into the normalized bus first; then apply the master
                    // attenuation to ALL components, including the louder body.
                    double mixGain=master*(volume>1?volume:1);
                    val=UserRallyFx.PopVoice.mix(val*rallyPopDuck,rallyPopReturn*mixGain);
                    val=rallyDriveEffects.mixAir(val,P.drive*mixGain);
                }
            }
            out[off+i]=(float)(val*outScale);
            if(P.rally)rpm=trackedRpm;
        }
    }
    public boolean running(){return running;}
    /** The rpm the sound follows right now (tests and the lag readout). */
    public double rpmForTest(){return rpm;}
}
