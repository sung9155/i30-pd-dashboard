package com.veloster.vehicle;

/** V8 twin turbo. A 사용자 기여 engine sound by 인치범, as received: only the names were changed, not a number of it. UserSynthTest holds its samples, so a change here is a change of the sound. */
public final class UserV8 {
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
        boolean vee;
        Engine(double[] cyl,double jitter,double fScale,double popMul,double popRpm,double[] coast,double[] full,double[] pulse,double flow,double whistle,double blowoff){
            this.cyl=cyl;this.jitter=jitter;this.fScale=fScale;this.popMul=popMul;this.popRpm=popRpm;this.coast=coast;this.full=full;
            this.pulse=pulse;this.flow=flow;this.whistle=whistle;this.blowoff=blowoff;}
        Engine fire(double... pos){firePos=pos;return this;}
        Engine cam(double rpm,double lift){camRpm=rpm;camLift=lift;return this;}
        Engine brap(double v){brap=v;return this;}
        Engine flutter(double v){flutter=v;return this;}
        Engine clatter(double v){clatter=v;return this;}
        Engine vee(){vee=true;return this;}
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
        final boolean vee;
        Voice(Engine e,Exhaust x){
            cyl=e.cyl;jitter=e.jitter;firePos=e.firePos;camRpm=e.camRpm;camLift=e.camLift;brap=e.brap;flutter=e.flutter;clatter=e.clatter;vee=e.vee;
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

    public static final int V8_ENGINE=11, V8_EXHAUST=4;
    /** Audio ceiling for this edition only. Never write to a vehicle profile. */
    public static final int V8_RPM=6500;
    public double soundRedline(double profileRpm){return p.vee?redline:profileRpm;}
    public double soundRpm(double input){
        if(!p.vee)return input;
        return Double.isInfinite(input)?Double.NaN:Math.min(input,redline);
    }
    // 0..4 came from the listening page (engine-sound.html); 5..10, the fours added 2026-11-27, live only here
    // (their samples are rendered from this class). Indexes are saved, so new engines only ever go at the end.
    static final String[] ENGINE_IDS={"i4t","i6","v6","v8","v8flat","i4hot","i4cam","boxer","i4rally","i4light","i4diesel","v8b"};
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
            new double[]{0.43,0.55,0.38,0.63},0.075,0.017,0.045).vee()};
    static final String[] EXHAUST_IDS={"stock","sport","resonator","straight","v8b"};
    static final Exhaust[] EXHAUSTS={
        new Exhaust(new double[][]{{105,1.1,1},{420,2.2,0.55},{1150,3,0.18}},0.35,0.3,1,1,1,1,0.8,0.15,2.5,60,0.01,0.08,1.3),
        new Exhaust(new double[][]{{78,1,1.15},{300,1.8,0.5},{900,2.5,0.1}},0.42,0.34,1.7,0.75,1.1,0.9,0.78,0.19,2.5,52,0.012,0.1,1.5),
        new Exhaust(new double[][]{{95,1.2,0.9},{430,1.6,0.7},{1500,2,0.35},{82,7,0.7}},0.38,0.34,1.15,1.35,1.2,1.75,0.82,0.19,3,58,0.011,0.12,1.56),
        new Exhaust(new double[][]{{88,1,1.1},{380,1.5,0.7},{1300,2.2,0.3}},0.4,0.36,1.5,1.25,1.3,1.75,0.88,0.275,3.5,50,0.012,0.25,1.75),
        // V8: dense 400-850 Hz motorsport exhaust bands, coupled with
        // low-frequency uneven firing and a broad 800 Hz acceleration rasp.
        new Exhaust(new double[][]{{95,1.15,1.10},{190,1.65,0.65},{430,2.1,0.98},{790,2.25,0.90},{1250,2.7,0.34}},
            0.37,0.37,1.25,1.46,1.25,1.28,0.67,0.12,2.5,75,0.010,0.12,1.02)};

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

    // A gearbox ratio change is not a trend. Follow the actual input during the shift,
    // then re-arm lead on a new RPM observation rather than replaying a stale slope.
    private double veeFollowLeft;
    private static final double V8_FOLLOW_S=.32;

    // Fixed tones and exponential tails advance without per-sample trig or exponentials.
    // All objects are created once per V8 synth, never on a gear edge.
    private static final class Rotor {
        private final double ds,dc;
        double sin,cos=1;
        Rotor(double rate,double hz){
            double step=2*Math.PI*hz/rate;
            ds=Math.sin(step);dc=Math.cos(step);
        }
        void reset(){sin=0;cos=1;}
        void step(){
            double x=sin*dc+cos*ds;
            cos=cos*dc-sin*ds;
            sin=x;
        }
    }
    private static final class Tail {
        private final double factor,first,delay;
        private double gain;
        Tail(double rate,double decay,double delay){
            this.delay=delay;
            factor=Math.exp(-decay/rate);
            // Include the fractional sample between the onset and the first active sample.
            first=Math.exp(-decay*(Math.ceil(rate*delay)/rate-delay));
            reset();
        }
        void reset(){gain=first;}
        double at(double age){
            if(age<delay)return 0;
            double y=gain;gain*=factor;return y;
        }
    }
    private static final class VeeDsp {
        final double[] h=new double[17];
        final Rotor clunk,metal,rasp,crack,relight,als;
        final Tail after,body,ring,click,seat,backlash,burst,echo;
        final double chatterK,relightK,alsK,riseK,fallK;
        VeeDsp(double rate){
            clunk=new Rotor(rate,170);metal=new Rotor(rate,900);rasp=new Rotor(rate,1430);
            crack=new Rotor(rate,155);relight=new Rotor(rate,145);als=new Rotor(rate,135);
            after=new Tail(rate,27,.022);body=new Tail(rate,50,0);ring=new Tail(rate,110,0);
            click=new Tail(rate,160,0);seat=new Tail(rate,185,.013);backlash=new Tail(rate,200,.028);
            burst=new Tail(rate,73,0);echo=new Tail(rate,122,.023);
            chatterK=Math.exp(-1/(.004*rate));relightK=Math.exp(-1/(.018*rate));
            alsK=Math.exp(-1/(.017*rate));riseK=1-Math.exp(-1/(.012*rate));fallK=1-Math.exp(-1/(.025*rate));
        }
        void engage(){body.reset();ring.reset();click.reset();seat.reset();backlash.reset();}
    }
    private VeeDsp veeDsp;

    // A lift/downshift opens a virtual throttle in the sound path only.
    // All orders follow the same crank phase as the V8. No extra calls to
    // noise(), changes to the driver's pedal, or changes to the ALS clock.
    public volatile double veeAutoBlipVol=1;
    public int veeAutoBlips;
    public double veeBlipLevel(){return p.vee?veeBlip.level:0;}
    public double veeBlipDuration(){return p.vee?veeBlip.length/rate:0;}

    private static final class VeeBlip {
        private final VeeResonance throat, intake, edge;
        private final double rate;
        private int previousGear, lastTo, age, length, abortLeft, abortSize;
        private long lastAt;
        private double startRpm, travel, level, entry, force;
        VeeBlip(double rate){
            this.rate=rate;
            throat=new VeeResonance(rate,425,1.35);
            intake=new VeeResonance(rate,820,1.75);
            edge=new VeeResonance(rate,1580,1.10);
            abortSize=Math.max(1,(int)Math.round(.006*rate));
            reset();
        }
        void reset(){
            previousGear=lastTo=age=length=abortLeft=0;
            level=entry=force=travel=0;
            lastAt=-1000000;
            clearFilters();
        }
        private void clearFilters(){
            throat.z1=throat.z2=intake.z1=intake.z2=edge.z1=edge.z2=0;
        }
        private static double unit(double x){return Math.max(0,Math.min(1,x));}
        private static double smooth(double x){x=unit(x);return x*x*(3-2*x);}
        private void track(double rpm){
            travel=Math.max(travel,unit((rpm-startRpm)/2500));
            // Delay between successive CAN messages must not restart a blip.
            length=(int)Math.round(rate*(.172+.088*travel));
        }
        boolean update(int gear,double rpm,double filteredRpm,double pedal,double speed,
                       boolean live,long now){
            int from=previousGear;
            boolean moving=Double.isNaN(speed)||(speed>0&&!Double.isInfinite(speed));
            boolean valid=live&&gear>0&&pedal>=0&&pedal<=1&&moving;
            previousGear=valid?gear:0;
            if(!valid||gear>from){
                if(age<length&&abortLeft==0)abortLeft=abortSize;
                return false;
            }
            if(gear==from){
                if(age<length&&abortLeft==0&&age<.100*rate)track(rpm);
                return false;
            }
            // Only a lower forward gear. Reject duplicate reports and a
            // momentary bounce back to the same gear, not consecutive 3-2-1.
            if(gear==lastTo&&now-lastAt<.26*rate)return false;
            lastTo=gear;lastAt=now;
            startRpm=filteredRpm>300?filteredRpm:rpm;
            travel=0;track(rpm);
            entry=level;
            if(entry==0)clearFilters();
            force=(1-.50*pedal)*(.58+.42*unit((rpm-800)/1500));
            age=abortLeft=0;
            return true;
        }
        boolean active(){return age<length;}
        double step(double[] h,double nz,double pulse){
            double u=(double)age/length;
            // Brief induction edge, strong combustion, then manifold closure.
            double attack=smooth(u/.125);
            double load=attack*(1-smooth((u-.32)/.52));
            double tail=attack*(1-smooth((u-.43)/.57));
            double env=(.82+.24*travel)*force;
            double gate=abortLeft>0?smooth((double)abortLeft/abortSize):1;
            double pickup=entry*(1-attack);
            level=(env*tail+pickup)*gate;
            double open=(env*load+pickup)*gate;
            double rush=gate*env*smooth(u/.060)*(1-smooth((u-.10)/.38));
            // V8 firing order, its harmonics and a rough intake pressure wave.
            // Use the existing, +500 rpm shifted phase even during the blip.
            double cos16=1-2*h[8]*h[8];
            double h24=h[8]*(1+2*cos16),h32=2*h[16]*cos16;
            double banks=1+.13*h[1]+.10*h[3];
            double body=.23*h[4]+.61*h[8]+.17*h[6]+.11*h[10];
            double mouth=.52*h[12]+.63*h[16]+.33*h24+.16*h32+.13*h[13]+.12*h[15];
            double grain=(.18+.36*pulse)*nz;
            double low=throat.step(body+.30*grain);
            double air=intake.step(mouth+grain+.13*h[8]);
            double rasp=edge.step(.62*nz+.26*h24+.20*h32);
            double exhaust=softclip((body+.37*low+.24*mouth)*banks);
            double breath=softclip((mouth+.52*air+.35*rasp+.17*grain)*banks);
            double value=.44*level*exhaust+.66*open*breath+.40*rush*rasp;
            age++;
            if(abortLeft>0&&--abortLeft==0)age=length;
            if(age>=length)level=0;
            return value;
        }
    }
    private VeeBlip veeBlip;

    // V8 sound. Shift envelopes run in audio time.
    private double veeCutTime=-1,veeShiftLock,veeClunkWait=-1,veeClunkTime=-1,veeClunkNoiseLp,veeAfterLp;
    private double veeCrackWait=-1,veeCrackTime=-1,veeCrackNoiseLp;
    // Firing-synchronous ignition interruption: missing power strokes, short cut chatter,
    // then the first re-lit combustion stroke. Independent of gearbox clunk and exhaust crack.
    private double veeCutChatterEnv,veeCutChatterLp,veeRelightEnv;
    private boolean veeRelitThisShift;
    // Refresh the firing-synchronous window on each qualifying input.
    static final double V8_ALS_WINDOW=1.55;
    private double veeAlsRemaining,veeAlsStrength,veeAlsPulseEnvelope;
    private double veeBoostedReleaseWindow;
    private double veeAlsNoiseLp,veeAlsGate;
    private int veeAlsFireWait,veeAlsPulseIndex;
    // Control is based on the actual RPM input. The +500 tone offset does not move these boundaries.
    private static final double ALS_END=1500, ALS_TAPER=2500;
    private double veeTaper,veePopLevel;
    private int veeWaitSeed=0x474d5208;
    // Paired firing gaps and relative attacks from four
    // decelerations, percentile matched against the reference.
    private static final int[] GAP={8,11,7,13,11,8,27,28,13,15,8,27,10,16,15,15,27,15,27,17,10,27,10,18,20,17,27,18,28,18,11,7,13,11,25,11,16,16,8,8,28,28,22,16,26,28,28,27,10,18,18,13,10,20,28,27,22,13,27,27,13,22,27,26,28,28,10,7,11,10,16,8,11,25,13,13,7,17,10,10,10,10,10,8,10,8,8,10,10,8,10,10,10,11,10,10};
    private static final int[] ACCENT={85,111,200,58,100,200,192,151,70,165,53,71,56,100,133,63,147,78,118,141,100,136,153,78,63,175,84,82,192,154,200,103,76,199,122,200,105,49,75,53,74,84,63,93,58,73,63,64,177,71,137,98,140,70,176,81,140,46,161,48,78,107,53,60,111,105,200,173,80,200,122,178,133,168,87,108,71,111,107,78,62,83,112,92,158,104,91,60,119,103,73,79,86,159,60,88};
    private int motif;
    private int nextFireWait(){
        if((veeAlsPulseIndex-1)%6==0){
            int x=veeWaitSeed;
            x^=x<<13;x^=x>>>17;x^=x<<5;veeWaitSeed=x;
            motif=((x>>>8)&15)*6;
        }else motif++;
        int pattern=GAP[motif];
        if(veeTaper<=0)return pattern;
        int r=veeWaitSeed;
        r^=r<<13;r^=r>>>17;r^=r<<5;
        veeWaitSeed=r;
        double random=(r>>>8)/16777216.;
        return pattern+(int)Math.round(veeTaper*(10+46*veeTaper)*(.35+1.30*random));
    }
    // Four pressure responses with different pitch drops and decay. Build once, before playback.
    private static final class VeeBurble {
        final double rate;
        final float[][] tone;
        final int[] cursor=new int[4];
        final double[] gain=new double[4];
        final double[] hitWeight={.98,.75,.87,1.17};
        final double[] gaps={.048,.051,.049,.113};
        int lock,stage;
        VeeBurble(double rate){
            this.rate=rate;
            int n=(int)(rate*.157);
            tone=new float[4][];for(int k=0;k<4;k++)tone[k]=new float[n];
            int state=0x5eed6508;
            double[] tail={87,94,82,76},start={146,155,141,134},decays={.023,.0195,.021,.028};
            for(int j=0;j<4;j++){
                double a=0,b=0;
                for(int i=0;i<n;i++){
                    double t=i/rate;
                    state^=state<<13;state^=state>>>17;state^=state<<5;
                    double z=(state>>>8)/8388608.-1.;
                    a+=.31*(z-a);b+=.088*(a-b);
                    double ph=2*Math.PI*(tail[j]*t+(start[j]-tail[j])*.012*(1-Math.exp(-t/.012)));
                    double wave=.78*Math.sin(ph)+.41*Math.sin(1.96*ph+.23)*Math.exp(-t*13)
                            +.21*Math.sin(2.93*ph-.48)*Math.exp(-t*28)+.74*(a-b);
                    double attack=1-Math.exp(-t/.0014);
                    double amp=attack*Math.exp(-t/decays[j])*Math.min(1,(n-i)/(.018*rate));
                    tone[j][i]=(float)(amp*wave);
                }
            }
            clear();
        }
        void clear(){for(int j=0;j<4;j++)cursor[j]=tone[j].length;lock=0;stage=0;}
        boolean cue(double strength,double raw){
            if(lock>0 && raw>=ALS_TAPER)return false;
            int j=stage++&3;
            gain[j]=hitWeight[j]*(.62+.39*strength);
            lock=(int)(gaps[j]*rate*(1+.23*Math.max(0,Math.min(1,(6200-raw)/3700))));
            cursor[j]=0;
            return true;
        }
        double step(){
            if(lock>0)lock--;
            double v=0;
            for(int j=0;j<4;j++)
                if(cursor[j]<tone[j].length)v+=gain[j]*tone[j][cursor[j]++];
            return v;
        }
    }
    // A pressure-driven exhaust chamber follows the existing four burble strokes.
    // It has no external clock and never schedules an ALS explosion.
    private static final class VeeColdChamber {
        final double rate, rise, cut, speedK;
        final double[] decay=new double[4], accent={1.06,.77,.92,1.28};
        final double[] mouth=new double[1025];
        final VeeResonance low, tube, lip, throat;
        double pressure, envelope, amount, cycle, strong, decayK, freq, flutter, air, dc, warm;
        int seed=0x763009ae, odd;
        VeeColdChamber(double rate){
            this.rate=rate;
            rise=1-Math.exp(-1/(.0025*rate));cut=Math.exp(-1/(.0045*rate));
            speedK=1-Math.exp(-1/(.013*rate));
            double[] tau={.046,.037,.043,.054};
            for(int i=0;i<4;i++)decay[i]=Math.exp(-1/(tau[i]*rate));
            double mean=0;
            for(int i=0;i<1024;i++){
                double t=i/1024.;
                double wave=burst(t,.013,.120)-.69*burst(t-.157,.027,.176)
                           +.33*burst(t-.347,.025,.088)-.15*burst(t-.515,.02,.073);
                mean+=mouth[i]=wave;
            }
            for(int i=0;i<1024;i++)mouth[i]-=mean/1024;
            mouth[1024]=mouth[0];
            low=new VeeResonance(rate,74,2.1);
            tube=new VeeResonance(rate,154,1.72);
            lip=new VeeResonance(rate,273,2.4);
            throat=new VeeResonance(rate,472,1.75);
            clear();
        }
        static double burst(double t,double rise,double decay){
            if(t<=0)return 0;
            return (1-Math.exp(-t/rise))*Math.exp(-t/decay);
        }
        double rand(){
            int k=seed;k^=k<<13;k^=k>>>17;k^=k<<5;seed=k;
            return (k>>>8)/8388608.-1;
        }
        void clear(){
            pressure=envelope=amount=air=dc=warm=0;
            strong=1;cycle=1;freq=75;flutter=1;odd=0;decayK=decay[0];
            low.z1=low.z2=tube.z1=tube.z2=lip.z1=lip.z2=throat.z1=throat.z2=0;
        }
        void cue(double hit,int j){
            if(envelope<.011)cycle=1;
            pressure=accent[j]*(.72+.29*hit);
            amount=1;
            decayK=decay[j];
        }
        double step(double rpm,boolean armed){
            if(!armed)pressure*=cut;
            if(pressure<.00002&&envelope<.00002){pressure=envelope=0;return 0;}
            double rev=Math.max(0,Math.min(1,(rpm-1500)/5300));
            envelope+=(pressure-envelope)*rise;
            pressure*=decayK;
            amount*=.9962;
            if(cycle>=1){
                cycle-=1;
                odd^=1;
                strong=(odd==0?.86:1.08)*(.97+.205*rand());
                flutter=1+.068*rand();
            }
            // A weaker return stroke, slightly uneven periods and a rough valve edge.
            freq+=speedK*((60.5+15.2*rev+8.5*amount)*flutter-freq);
            double f=cycle*1024;int i=(int)f;
            double a=mouth[i]+(mouth[i+1]-mouth[i])*(f-i);
            cycle+=freq/rate;
            double n=rand();
            air+=.34*(n-air);
            warm+=.098*(air-warm);
            double rough=air-warm;
            double x=strong*a*(1+.56*rough)+(.145+.20*amount)*rough;
            dc+=.016*(x-dc);x-=dc;
            double bottom=low.step(x);
            double core=tube.step(x);
            double bark=lip.step(x);
            double grain=throat.step(x);
            double chest=2.72*bottom+1.81*core;
            double edge=.92*bark+.65*grain+.50*x;
            double flow=softclip(1.61*(chest+edge));
            return envelope*(.68*flow+.65*chest+.52*edge);
        }
    }
    private VeeColdChamber veeCold;
    public double veeColdMix=1.0;
    private VeeBurble veeBurble;
    public double veeBurbleMix=1.0;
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
        return ACCENT[motif]*.01*(.89+.22*u);
    }

    /** Detectable lift events and actual synthesized exhaust pulse events (testing). */
    public int veeAntiLagActivations,veeAntiLagPulses;
    /** V8 gains. Ignition depth 0..1, other trims 0..2. */
    public volatile double veeIgnitionVol=1,veeCombustionVol=1,veeClunkVol=.90,veeExhaustCrackVol=.90;
    public volatile double veeAntiLagVol=1;
    public volatile double veeBassVol=1;
    /** T03 resonance gain. */
    public volatile double veeBoomVol=1;
    private VeeResonance veeBrakeLow,veeBrakeMid;
    private double coastHold,brakeBlend,downBloom,brakeAttack,brakeRelease,bloomFall;
    private VeeResonance veeMainBody,veeUpperBody,veeAlsBody,veeAlsUpper;
    public double veeAlsLevel(){ return veeAntiLagActive()?veePopLevel:0; }
    public double veeEffectGain(){return veeAlsGate*veePopLevel;}
    // Offline preview telemetry. No effect on the sample path or random state.
    public interface VeeObserver { void fire(long at,double rpm,int wait,double gain,double scale,boolean burble); }
    public VeeObserver observer;
    private long audioPosition;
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

    final UserShift edge=new UserShift(UserShift.V8);
    private double shiftGain=1;
    final UserStart raceStart;
    void applyRaceLaunch(UserLaunch.Output out){raceStart.apply(out);}
    void resetRaceLaunch(){raceStart.abort();}
    public UserV8(){this(RATE,voice(0,0));}
    public UserV8(double rate,Voice v){this.rate=rate;raceStart=new UserStart(rate,true);interval=rate*.05;use(v);}

    /** Switches the voice in place: inputs, phase and smoothing carry on, so there is no gap. */
    public void use(Voice v){
        edge.reset();shiftGain=1;
        raceStart.reset();
        if(v.vee||(p!=null&&p.vee)){
            lastGear=0;crackN=0;crackWait=0;shiftHold=0;bubbleT=0;brapT=0;
        }
        if(v.vee&&veeBlip==null)veeBlip=new VeeBlip(rate);
        if(veeBlip!=null)veeBlip.reset();
        p=v;
        veeFollowLeft=0;
        if(v.vee){
            if(veeDsp==null)veeDsp=new VeeDsp(rate);
            if(veeBurble==null)veeBurble=new VeeBurble(rate);
            if(veeCold==null)veeCold=new VeeColdChamber(rate);
            veeBurble.clear();veeCold.clear();
            veeTaper=1;veePopLevel=0;
            rpm=soundRpm(rpm);targetRpm=soundRpm(targetRpm);
            lastRaw=soundRpm(lastRaw);
        }
        veeBrakeLow=v.vee?new VeeResonance(rate,123,.95):null;
        veeBrakeMid=v.vee?new VeeResonance(rate,217,1.02):null;
        coastHold=brakeBlend=downBloom=0;
        brakeAttack=1-Math.exp(-1/(.046*rate));
        brakeRelease=1-Math.exp(-1/(.012*rate));
        bloomFall=Math.exp(-1/(.72*rate));
        veeMainBody=v.vee?new VeeResonance(rate,165,4.8):null;
        veeUpperBody=v.vee?new VeeResonance(rate,218,6.2):null;
        veeAlsBody=v.vee?new VeeResonance(rate,92,3.5):null;
        veeAlsUpper=v.vee?new VeeResonance(rate,165,4.8):null;
        // Voice selection cannot carry a cut/clunk from the previous preset into the next one.
        veeCutTime=-1;veeClunkWait=-1;veeClunkTime=-1;veeCrackWait=-1;veeCrackTime=-1;veeShiftLock=0;
        veeCutChatterEnv=0;veeRelightEnv=0;veeRelitThisShift=false;
        veeAlsRemaining=0;veeAlsPulseEnvelope=0;veeAlsGate=0;veeAlsFireWait=0;veeAlsPulseIndex=0;veeBoostedReleaseWindow=0;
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
        rpm=soundRpm(rpm);
        running=!Double.isNaN(rpm)&&rpm>300;
        boolean shiftReady=p.vee&&running&&dct&&speedKph>=8&&speedKph<=260;
        double pd0=Double.isNaN(pedal)?0:Math.max(0,Math.min(1,pedal));
        int g=gear>=1&&gear<=7?gear:0;boolean up=false,down=false;
        if(running&&g>0&&lastGear>0){up=g>lastGear;down=g<lastGear;}
        edge.input(rpm,pedal,gear,p.vee&&running&&dct,speedKph);
        if(p.vee&&veeBlip.update(g,rpm,this.rpm,pedal,speedKph,running,audioPosition))veeAutoBlips++;
        if(shiftReady&&(up||down))veeFollowLeft=V8_FOLLOW_S;
        if(p.vee && running && g>0 && rpm>900 && !Double.isNaN(pedal) && pd0<=.12){
            if(rpm<lastRaw || (shiftReady&&down))coastHold=.32;
            if(shiftReady&&down)downBloom=1;
        } else {coastHold=0;downBloom=0;}
        // Trigger once on a measured DCT upshift. Clunk and exhaust are independent.
        if(edge.up){
            veeClunkWait=.008;
            if(edge.gain>0){
                shiftGain=edge.gain;
                veeDsp.after.reset();
                veeCutTime=0;veeClunkWait=.045;veeCrackWait=.073;veeRelitThisShift=false;veeIgnitionCuts++;
                veeCutChatterEnv=.65*shiftGain*Math.max(0,Math.min(1,veeIgnitionVol));
            }
        }else if(edge.down&&speedKph>=8&&rpm>=1800&&veeShiftLock<=0){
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
                    // The gear notification can trail the first RPM drop by one update.
                    if(shiftReady&&g>0&&veeFollowLeft<=0&&pd0>=.45&&sl*rate< -850)veeFollowLeft=V8_FOLLOW_S;
                    boolean drop=-sl*rate>5000&&lastPedal>.5&&lastRaw>3000;
                    if(drop&&!p.vee&&p.brap>0&&shiftHold<=0){brapT=.12;shiftCracks++;}   // a flat-out upshift: ignition cut
                    if(drop&&!p.vee&&!dct&&crackVol>0&&p.brap<=0&&shiftHold<=0)crack();   // 6MT: the same rpm drop is the upshift
                }
                lastRaw=rpm;sinceNew=0;
            }
            if(p.vee&&veeFollowLeft>0)slope=0;
        }else{lastRaw=Double.NaN;slope=0;veeFollowLeft=0;}
        double pd=pd0,b=Double.isNaN(boost)?0:boost;
        if(lastPedal-pd>.25&&Math.max(b,peakBoost)>.3)blowoff=Math.min(1,Math.max(b,peakBoost));
        if(lastPedal>.2&&pd<.05)liftTimer=p.popWindow*popLen;
        if(p.vee){
            double former=veeTaper;
            veeTaper=running?Math.max(0,Math.min(1,(ALS_TAPER-rpm)/(ALS_TAPER-ALS_END))):1;
            veePopLevel=(1-veeTaper)*(1+.60*veeTaper);
            if(former>0 && veeTaper==0)veeAlsFireWait=Math.min(veeAlsFireWait,12);
            // Only the ALS sequencer can schedule a new pop in the sparse tail.
            if(veeTaper>0)liftTimer=0;
            if(veeTaper>=1){
                veeAlsPulseEnvelope=0;veeAlsGate=0;veeBurble.clear();veeCold.clear();
                veeAlsBody.z1=veeAlsBody.z2=veeAlsUpper.z1=veeAlsUpper.z2=0;
            }
            boolean coast=running&&!Double.isNaN(pedal)&&pd<=.12&&rpm>ALS_END&&g>0;
            if(coast){
                if(veeAlsRemaining<=0){veeAlsFireWait=0;veeAlsPulseIndex=0;veeBurble.clear();veeCold.clear();veeAntiLagActivations++;}
                veeAlsRemaining=V8_ALS_WINDOW;veeAlsStrength=1;
            }else veeAlsRemaining=0;
        }
        if(!p.vee&&crackVol>0&&up){   // (off: nothing here, so the sound stays sample for sample what it was)
            if(dct&&lastPedal>.3&&shiftHold<=0){if(p.brap>0){brapT=.12;shiftCracks++;}else crack();}   // a DCT upshift under load: once, brap or crack
            if(brapT>0||crackN>0)shiftHold=SHIFT_HOLD;}   // the rpm drop that follows is the same shift
        if(!p.vee&&down&&bubbleVol>0&&pd0<=.2&&rpm/redline>=.35&&bubbleT<=0){double n=Math.min(1,rpm/redline);
            if(noise()*.5+.5<.2+.45*n){bubbleLen=.12+.25*n;bubbleT=bubbleLen;}}   // not every downshift: likelier high up
        // The optional limiter affects audio alone and is off by default.
        if(p.vee)raceStart.input(rpm,pedal,g,running,redline,limiterVol>0);
        limiting=!p.vee&&limiterVol>0&&running&&pd0>LIMIT_PEDAL&&rpm/redline>=LIMIT_AT;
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
        long at=audioPosition;audioPosition+=n;
        Voice P=p;int nc=P.cyl.length,nf=bq.length;double popC=1-(1-P.popChance)*popRate,tv=turboVol,bv=bovVol,ev=engineVol;double[] pl=P.pulse;
        // T03 reference balance at the standard 100% mix settings.
        if(P.vee){popC=1-(1-P.popChance)*(popRate*.30);tv*=.55;bv*=.23;}
        double k=1-Math.exp(-1/(.08*rate)),ka=1-Math.exp(-1/(.025*rate)),kr=lead>0?1-Math.exp(-1/(.03*rate)):k,leadN=lead*rate,ke=1-Math.exp(-1/(.15*rate)),
            pulseDecay=Math.exp(-1/(.0025*rate)),blowDecay=Math.exp(-1/(.15*rate)),dt=n/rate;
        if(!running&&master<1e-5){master=0;for(int i=0;i<n;i++)out[off+i]=0;return;}   // fully faded: silence
        double load=pedal;
        double boom=P.vee?Math.max(0,Math.min(2,veeBoomVol)):0;
        // Read volatile controls once per block, as for engineVol.
        double igDepth=P.vee?shiftGain*Math.max(0,Math.min(1,veeIgnitionVol)):0;
        double combustion=P.vee?Math.max(0,Math.min(2,veeCombustionVol)):0;
        double clunkMix=P.vee?Math.max(0,Math.min(2,veeClunkVol)):0;
        double crackMix=P.vee?shiftGain*Math.max(0,Math.min(2,veeExhaustCrackVol)):0;
        double alsMix=P.vee?Math.max(0,Math.min(2,veeAntiLagVol)):0;
        double blipMix=P.vee?Math.max(0,Math.min(2,veeAutoBlipVol)):0;
        double bassTrim=P.vee?Math.max(0,Math.min(2,veeBassVol)):0;
        double cam=P.camRpm>0?Math.max(0,Math.min(1,(rpm-P.camRpm)/250+.5)):0,lift=1+P.camLift*cam;   // 250 rpm crossfade at the changeover
        for(int m=0;m<16;m++)amp[m]=(P.coast[m]+(P.full[m]-P.coast[m])*load)*(m>=5?lift:1);
        double flowK=1+.6*P.camLift*cam,cut=brapT>0?.35:1;   // the ignition cut drops the engine itself under the brap
        liftTimer=Math.max(0,liftTimer-dt);flameHold=Math.max(0,flameHold-dt);brapT=Math.max(0,brapT-dt);
        shiftHold=Math.max(0,shiftHold-dt);bubbleT=Math.max(0,bubbleT-dt);
        VeeDsp fx=P.vee?veeDsp:null;
        double[] h=P.vee?fx.h:null;
        if(P.vee){
            veeShiftLock=Math.max(0,veeShiftLock-dt);
            veeFollowLeft=Math.max(0,veeFollowLeft-dt);
        }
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
            double f=(P.vee?raceStart.step(rpm)+500:rpm)/120;   // half-order frequency: one cycle per two revolutions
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
                if(P.vee&&veeCutTime>=0){
                    // Interrupt individual firing events instead of treating the ignition cut
                    // as nothing more than a global volume duck. A short residual chatter
                    // remains at the absent combustion beats; power strokes resume at re-light.
                    double age=veeCutTime,ig=igDepth;
                    if(ig>.01&&age>=.012&&age<.075){
                        pulse*=1-.96*ig;
                        veeCutChatterEnv=.88*ig;
                        veeSkippedFirings++;
                    }else if(ig>.01&&age>=.075&&!veeRelitThisShift){
                        pulse*=1+.36*ig;
                        veeRelitThisShift=true;
                        veeRelightEnv=1.30*ig;
                        fx.relight.reset();
                        veeRelightEvents++;
                    }
                }
                if(P.vee&&veeAlsRemaining>0&&targetPedal<.20&&lastRaw>ALS_END){
                    if(--veeAlsFireWait<=0){
                        // V8 firing-locked timing, with wider spacing as RPM falls.
                        veeAlsPulseIndex++;
                        veeAntiLagPulses++;
                        veeAlsFireWait=nextFireWait();
                        veeAlsPulseEnvelope=veeAlsNextGain();
                        boolean cue=veeBurble.cue(veeAlsPulseEnvelope,lastRaw);
                        if(cue)veeCold.cue(veeAlsPulseEnvelope,(veeBurble.stage-1)&3);
                        if(observer!=null)observer.fire(at+i,lastRaw,veeAlsFireWait,veeAlsPulseEnvelope,veePopLevel,cue);
                        fx.als.reset();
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
            if(P.vee){
                // Reuse the phase-locked orders in the V8, bass, cut and relight layers.
                h[1]=cur;v=amp[0]*cur;
                for(int m=2;m<=16;m++){
                    double hm=c2*h[m-1]-h[m-2];
                    h[m]=hm;v+=amp[m-1]*hm;
                }
            }else{
                for(int m=0;m<16;m++){v+=amp[m]*cur;double next=c2*cur-prev;prev=cur;cur=next;}
            }
            v*=P.orderGain;
            double nz=noise();
            v+=pulse*(pl[0]+pl[1]*.15*nz)*(pl[2]+pl[3]*pedal);   // combustion pulse with noise in it
            v+=nz*.25*P.flow*flowK*(.2+pedal)*Math.min(1,rpm/4000);    // intake / flow noise with load (and the cam)
            if(P.vee){
                // V8: 4th-order V8 pressure rhythm, dense 6th/8th order
                // harmonics under boost; irregular rolling exhaust off-throttle.
                // Engine orders remain locked to measured RPM, not a fixed sample.
                double revRise=Math.max(0,Math.min(1,(rpm-2400)/3900));
                v+=(.19*h[2]+.16*h[3]+.12*h[4])*(.85+.15*h[1]);
                v+=(.11*h[8]+.14*h[12]
                     +.12*h[16])*revRise*(.25+.75*pedal);
                if(pedal<.15&&rpm>1600){
                    double coast=(.15-pedal)/.15;
                    v+=(.16*h[4]+.095*h[8]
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
            if(P.vee&&bassTrim>0){
                // V8 V3: RPM-synchronous low-order V8 exhaust body.
                // Half-order phase represents a 720-degree crank cycle: 2/3/4
                // multiples here are 1st/1.5th/2nd engine orders, under the
                // V8's 4th-order firing note. Their beating recreates the deep,
                // uneven rumble without adding a fixed-pitch bass drone.
                // These orders sweep from about 45-210 Hz through the preview
                // and remain distinct from the ignition-cut and ALS envelopes.
                double revFade=Math.max(0,Math.min(1,(rpm-2200)/4600));
                double lowOrders=.46*h[2]+.42*h[3]
                        +.33*h[4];
                double bankPulse=.88+.12*h[1];
                dc+=lowOrders*bankPulse*(.90-.24*revFade)
                        *(.80+.20*pedal)*1.12*master*bassTrim;
            }
            if(P.vee){
                // Pressure before the ignition cut, clunk, overrun and ALS. A lighter
                // response off throttle leaves room for the T02 transients.
                double body=veeMainBody.step(dc);
                double edge=veeUpperBody.step(dc);
                if(boom>0)dc+=boom*(.60+.57*pedal)*(.48*body+.23*edge);
            }
            double level=master*Math.min(1,rpm/800)*(.45+.55*pedal)*(.60+.40*Math.min(1,rpm/6000))*cut;
            if(clatterEnv>.001){clatLp+=(nz-clatLp)*.55;dc+=(nz-clatLp)*clatterEnv*P.clatter*.5*(.4+.6*pedal);clatterEnv*=.93;}   // diesel knock: a ~1 ms bright click
            double s=dc*level*ev;
            if(P.vee)s*=raceStart.motor;
            double overrun=0,burble=0,cold=0;
            if(P.vee){
                double engineOnly=softclip(s*P.drive*(volume>1?volume:1));
                double lo=veeBrakeLow.step(engineOnly), mid=veeBrakeMid.step(engineOnly);
                double target=coastHold>0 ? Math.min(1,Math.max(0,(rpm-900)/500)) * (1+.24*downBloom) : 0;
                if(coastHold>0)coastHold-=1/rate;
                downBloom*=bloomFall;
                brakeBlend+=(target-brakeBlend)*(target>brakeBlend?brakeAttack:brakeRelease);
                if(brakeBlend<1e-6)brakeBlend=0;
                overrun=(.525*lo+.465*mid)*brakeBlend*bassTrim;
            }
            if(P.vee){
                // Ignition Cut: firing events are suppressed above, while the regular engine
                // fundamental falls in ~8 ms, stays cut, then returns by ~128 ms.
                if(veeCutTime>=0){
                    double age=veeCutTime;
                    double gate=age<.008?age/.008:age<.077?1:Math.max(0,(.128-age)/.051);
                    double ig=igDepth;
                    s*=1-.90*gate*ig;
                    // Irregular residual combustion between individual skipped power strokes.
                    // Short low-mid texture; the dedicated exhaust crack remains independent.
                    if(age>=.022&&age<.105){
                        veeAfterLp+=(nz-veeAfterLp)*.11;
                        double a=fx.after.at(age)*ig*(.35+.65*pedal)*master*ev;
                        double ct=combustion;
                        s+=(veeAfterLp*.13+h[4]*.095)*a*ct;
                    }
                    veeCutTime+=1/rate;if(veeCutTime>=.128)veeCutTime=-1;
                }
                // The missing firing beats retain a very short, irregular low-mid click.
                // Re-light adds a single pressure thump at the first resumed combustion stroke.
                if(veeCutChatterEnv>1e-5){
                    veeCutChatterLp+=(nz-veeCutChatterLp)*.16;
                    double ct=combustion;
                    // Sharp, phase-locked pressure pulse with a short broadband ignition edge.
                    s+=((nz-veeCutChatterLp)*.20+h[4]*.26
                            +h[8]*.10)
                        *veeCutChatterEnv*ct*master*ev*(.4+.6*pedal);
                    veeCutChatterEnv*=fx.chatterK;
                }
                if(veeRelightEnv>1e-5){
                    fx.relight.step();
                    double ct=combustion;
                    // First resumed combustion stroke: low pressure thump + high-order rasp.
                    s+=( .36*fx.relight.sin+.15*h[8] )
                        *veeRelightEnv*ct*master*ev*(.4+.6*pedal);
                    veeRelightEnv*=fx.relightK;
                }
                // Rattling pressure pulses after throttle lift, independent of
                // gearbox ignition cut, dog clunk, ordinary overrun pops and BOV.
                // All frequencies stay below the 11,025 Hz synthesis Nyquist limit.
                if(veeAlsRemaining>0&&targetPedal<.24&&lastRaw>ALS_END)
                    veeAlsRemaining=Math.max(0,veeAlsRemaining-1/rate);
                else veeAlsRemaining=0;
                double targetGate=veeAlsRemaining>0?Math.sqrt(veeAlsRemaining/V8_ALS_WINDOW):0;
                veeAlsGate+=(targetGate-veeAlsGate)*(targetGate>veeAlsGate?fx.riseK:fx.fallK);
                if(veeAlsPulseEnvelope>1e-5){
                    fx.als.step();
                    veeAlsNoiseLp+=(nz-veeAlsNoiseLp)*.19;
                    double dryCrackle=nz-veeAlsNoiseLp;
                    double pressure=.61*fx.als.sin
                            +.22*(2*fx.als.sin*fx.als.cos)
                            +.63*dryCrackle+.16*veeAlsNoiseLp;
                    double hit=pressure*veeAlsPulseEnvelope*veeAlsGate*veeAlsStrength;
                    s+=hit*1.82*master*ev*alsMix*veePopLevel;
                    s+=(1.35*veeAlsBody.step(hit)+.85*veeAlsUpper.step(hit))*master*ev*alsMix*veePopLevel;
                    veeAlsPulseEnvelope*=fx.alsK;
                }
                burble=veeBurble.step()*master*ev*alsMix*veeAlsGate*veePopLevel*veeBurbleMix;
                s+=.28*burble;
                cold=veeCold.step(rpm,veeAlsRemaining>0)*master*ev*alsMix*veeAlsGate*veePopLevel*veeBurbleMix*veeColdMix;
                // A short dog-ring engagement is separate from the ignition cut
                // and the later exhaust crack; it is not a sustained high note.
                if(veeClunkWait>=0){
                    veeClunkWait-=1/rate;
                    if(veeClunkWait<0){veeClunkWait=-1;veeClunkTime=0;fx.engage();veeMechanicalClunks++;}
                }
                if(veeClunkTime>=0){
                    double age=veeClunkTime;
                    fx.clunk.step();
                    fx.metal.step();
                    fx.rasp.step();
                    veeClunkNoiseLp+=(nz-veeClunkNoiseLp)*.13;
                    // Three damped metal-to-metal impacts within 30 ms: initial
                    // engagement, seating, and tiny backlash click. Never a long
                    // 900/1430 Hz squeal: these tones decay in <~35 ms.
                    double impact=Math.min(1,age/.0012);
                    double body=1.02*fx.clunk.sin*fx.body.at(age);
                    double metal=(.74*fx.metal.sin
                            +.23*(2*fx.metal.sin*fx.metal.cos)
                            +.22*fx.rasp.sin)*fx.ring.at(age);
                    double click=(nz-veeClunkNoiseLp)*.66*fx.click.at(age);
                    double seat=age>=.013?(nz-veeClunkNoiseLp)*.43*fx.seat.at(age):0;
                    double backlash=age>=.028?(nz-veeClunkNoiseLp)*.23*fx.backlash.at(age):0;
                    double clunk=impact*(body+metal+click+seat+backlash);
                    s+=clunk*clunkMix*master*ev*(.84+.16*pedal);
                    veeClunkTime+=1/rate;if(veeClunkTime>=.095)veeClunkTime=-1;
                }
                // Ignition-cut exhaust crack: one separate, short broadband pressure pulse
                // after dog engagement, with a second quieter pulse ~23 ms later.
                // No continuous squeal and no reuse of the legacy random pop/crack events.
                if(veeCrackWait>=0){
                    veeCrackWait-=1/rate;
                    if(veeCrackWait<0){veeCrackWait=-1;veeCrackTime=0;fx.burst.reset();fx.echo.reset();veeExhaustCracks++;}
                }
                if(veeCrackTime>=0){
                    double age=veeCrackTime;
                    fx.crack.step();
                    veeCrackNoiseLp+=(nz-veeCrackNoiseLp)*.18;
                    double first=Math.min(1,age/.0008)*fx.burst.at(age);
                    double second=age>=.023?Math.min(1,(age-.023)/.0008)*fx.echo.at(age):0;
                    double blast=.72*fx.crack.cos+.64*(nz-veeCrackNoiseLp)+.26*veeCrackNoiseLp;
                    s+=(first+.50*second)*blast*crackMix
                            *master*ev*(.62+.38*pedal);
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
            s+=(softclip((body*1.7+punch*PUNCH)*1.3)*.85+cr)*P.popGain*master*ev*(P.vee?veePopLevel:1);
            if(P.vee)s+=raceStart.extra*master*ev*1.28;
            double baseOut=softclip(s*P.drive*(volume>1?volume:1));
            if(P.vee&&veeBlip.active()){
                double blip=veeBlip.step(h,nz,pulse);
                baseOut+=blip*blipMix*master*ev*Math.max(1,volume);
            }
            double mixed=(baseOut+overrun+.85*burble+cold)*(volume<1?volume:1);
            double peak=Math.abs(mixed);
            if(peak>.80)mixed=Math.copySign(.80+.19*softclip((peak-.80)/.19),mixed);
            out[off+i]=(float)mixed;
        }
    }
    public boolean running(){return running;}
    /** The rpm the sound follows right now (tests and the lag readout). */
    public double rpmForTest(){return rpm;}
}
