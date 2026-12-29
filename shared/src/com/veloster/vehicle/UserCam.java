package com.veloster.vehicle;

/**
 * CAMV recording, replayed in crank angle. Nothing here talks to the vehicle.
 * Only the latest accepted RPM controls which cam is heard. Pitch uses UserSynth's
 * ordinary smoothing and lead. The two must stay separate at the threshold.
 */
final class UserCam {
    static final int ON = 3100, OFF = 2850, FUEL_RPM = 6450;
    private static final double FUEL_PEDAL = .90;  // inclusive; use the measured pedal, never the smoothed value
    private static final int CYCLE = 256, EDGE = 150, SUSTAIN = 162;
    private static final short[] PCM = UserCamPcm.unpack();
    private static final int END = PCM.length / CYCLE;
    private final double step, attack, release, dt;
    private final Head low = new Head(0, EDGE), high = new Head(SUSTAIN, END);
    private boolean on, valid;
    private double mix, cutLeft, cutLock;
    private int changes;
    // Under load the fuel cut interrupts combustion but leaves the intake audible.
    // This is independent of the optional extra crackle on the limiter slider.
    private boolean fuel, closing;
    private int pulses;
    private double elapsed, gate, prevHigh, period, closedTime, rebound;
    private double gain=1, fromGain=1, toGain=1, fromGate, ramp=1;
    // Instance-local noise stream, independent of the other engine sounds. Advance
    // only at pulse boundaries, never on a telemetry packet or a buffer boundary.
    private int cutSeed = ((int)System.nanoTime()) | 1;
    private double cutRandom() {
        int z=cutSeed;
        z^=z<<13; z^=z>>>17; z^=z<<5;
        cutSeed=z;
        return (z>>>8)*(1.0/16777216.0);
    }

    boolean fuelActive() { return fuel; }
    boolean cutClosed() { return fuel && gate > .84; }
    int pulseCount() { return pulses; }

    private void beginRamp(boolean close, double level) {
        closing=close;
        fromGain=gain; toGain=level;
        fromGate=gate; ramp=0;
    }
    private void nextPulse() {
        // Independent draws per cycle. Average period 94 ms, closed time ~43 ms.
        period=.060+.068*cutRandom();
        closedTime=period*(.34+.24*cutRandom());
        rebound=.55+.45*cutRandom();
        beginRamp(true,.04+.14*cutRandom());
        pulses++;
    }
    private void fuel(boolean next) {
        if (next && !fuel) {
            elapsed=0;
            nextPulse();
        } else if (!next && fuel) {
            // Recover from the current level even if a shift interrupts a ramp.
            beginRamp(false,1);
        }
        fuel=next;
    }
    private double oldRpm, oldPedal;
    private int oldGear;

    // R08, full exhaust only. The 1,000 RPM pitch offset puts idle firing
    // near 54 Hz. Leave that fundamental room and bring out its audible
    // overtones. Process the engine before pops, fuel cut and final protection.
    private static final class Tone {
        private final double b0,b1,b2,a1,a2;
        private double z1,z2;
        Tone(double rate,double hz,double db,double q,boolean shelf) {
            double a=Math.pow(10.,db/40.), w=2*Math.PI*hz/rate;
            double c=Math.cos(w), alpha=Math.sin(w)/(2*q);
            if (shelf) {
                double u=a+1,v=a-1,b=2*Math.sqrt(a)*alpha;
                double d=u-v*c+b;
                b0=a*(u+v*c+b)/d;b1=-2*a*(v+u*c)/d;b2=a*(u+v*c-b)/d;
                a1=2*(v-u*c)/d;a2=(u-v*c-b)/d;
            } else {
                double d=1+alpha/a;
                b0=(1+alpha*a)/d;b1=-2*c/d;b2=(1-alpha*a)/d;
                a1=b1;a2=(1-alpha/a)/d;
            }
        }
        double tick(double x) {
            double y=b0*x+z1;
            z1=b1*x-a1*y+z2;z2=b2*x-a2*y;
            return y;
        }
        void reset(){z1=z2=0;}
    }
    private final Tone idleTone,bodyTone;
    private static double ramp(double v){return v<=0?0:v>=1?1:smooth(v);}
    private double cabin(double x,double raw,double load) {
        if(raw>=2850) {
            if(toneActive){idleTone.reset();bodyTone.reset();toneActive=false;}
            return x;
        }
        toneActive=true;
        // Crossfade the wet paths using already-smoothed physical engine
        // speed. Both filters have constant coefficients and warm up together.
        double idle=ramp((1270-raw)/550.)*(1-.72*ramp(load/.58));
        double body=ramp((raw-770)/485.)*ramp((2850-raw)/520.);
        double audible=idleTone.tick(x)*.94;
        double warm=bodyTone.tick(x)*.925;
        return x+idle*(audible-x)+body*(warm-x);
    }
    private boolean toneActive;

    UserCam(double rate) {
        idleTone=new Tone(rate,87.,10.8,.84,true);
        bodyTone=new Tone(rate,195.,4.4,1.85,false);
        dt = 1.0 / rate;
        step = CYCLE / (120.0 * rate);
        attack = dt / .014;   // span is in time, independent of acceleration or block length
        release = dt / .042;
    }

    // The two default master-volume targets are percentages on the existing scale.
    // Reuse the cam crossfade so the short gain ramp is sample-accurate in either direction.
    static final int LOW_VOLUME = 150, HIGH_VOLUME = 200;
    static double highVolume(double low) {
        return Math.min(2.0, low * ((double) HIGH_VOLUME / LOW_VOLUME));
    }
    // Per-state K-weighted level matching against the whine engine V10 at its
    // original 70% master. Entries are amplitude ratios for a unity-volume
    // CAMV waveform; a bounded table avoids boosting narrow spectral nulls.
    private static final double[] LOAD = {0,.2,.5,.8,1};
    private static final double[] LOW_RPM = {720,1000,1500,2000,2500,3000,3500,3599};
    private static final double[][] LOW_MATCH = {
        {2.007,2.007,2.007,2.007,2.007},
        {1.958,1.398,1.041,0.795,0.608},
        {1.458,1.134,0.877,0.702,0.551},
        {1.221,1.021,0.872,0.711,0.551},
        {1.275,1.175,1.088,0.793,0.649},
        {1.889,1.678,1.505,1.153,0.906},
        {2.400,2.400,2.400,2.134,1.709},
        {2.071,2.336,2.400,1.264,1.011}
    };
    private static final double[] HIGH_RPM = {2851,3000,3100,3200,3300,3400,3500,3599,3600,4000,4500,5000,5500,6000,6400};
    private static final double[][] HIGH_MATCH = {
        {1.686,1.401,1.272,1.099,0.878},
        {1.771,1.470,1.197,0.944,0.741},
        {1.818,1.519,1.261,1.008,0.791},
        {1.967,1.643,1.329,1.036,0.819},
        {2.212,1.881,1.583,1.218,0.973},
        {2.266,1.926,1.554,1.151,0.907},
        {2.108,1.832,1.709,1.394,1.118},
        {1.738,1.513,1.285,0.942,0.754},
        {1.631,1.352,1.141,0.961,0.772},
        {1.100,0.959,0.851,0.679,0.556},
        {1.368,1.217,0.987,0.671,0.555},
        {1.537,1.418,1.174,0.767,0.622},
        {2.147,2.089,1.455,0.830,0.686},
        {1.290,1.265,0.868,0.543,0.461},
        {2.314,2.059,1.203,0.636,0.524}
    };
    // Independent level calibration for the resonator-delete exhaust.
    private static final double[] RESONATOR_LOW_RPM = {720,1000,1500,2000,2500,2850,3000,3099};
    private static final double[][] RESONATOR_LOW_MATCH = {
        {1.13644,1.13644,1.13644,1.13644,1.13644},
        {1.41829,1.01621,0.76576,0.59567,0.46171},
        {1.26947,1.00041,0.78921,0.64371,0.50997},
        {0.96318,0.83523,0.77073,0.68247,0.52975},
        {0.75427,0.73299,0.83727,0.77399,0.63376},
        {1.28201,1.21573,1.45028,1.34636,1.07669},
        {1.49810,1.36915,1.34867,1.12869,0.88787},
        {1.61469,1.49307,1.49838,1.26387,0.98514},
    };
    private static final double[] RESONATOR_HIGH_RPM = {2851,3000,3099,3100,3200,3300,3400,3500,3599,3600,4000,4500,5000,5500,6000,6400};
    private static final double[][] RESONATOR_HIGH_MATCH = {
        {1.18668,1.02916,1.05549,1.10045,0.86040},
        {1.39354,1.18350,1.03844,0.91463,0.72069},
        {1.49406,1.27434,1.12542,0.98977,0.76341},
        {1.49367,1.27364,1.12431,0.98742,0.76159},
        {1.67489,1.41801,1.21871,1.02525,0.79955},
        {1.98352,1.70123,1.54746,1.26788,0.97653},
        {2.12503,1.82044,1.53011,1.17338,0.89685},
        {1.92507,1.67986,1.74916,1.53545,1.16139},
        {1.56311,1.33603,1.15634,0.91503,0.73408},
        {1.56758,1.33582,1.14909,0.91569,0.73168},
        {1.10141,0.97525,0.86415,0.66583,0.54559},
        {1.33421,1.15205,0.93276,0.66206,0.54806},
        {1.49189,1.31574,1.09307,0.75185,0.61081},
        {2.13336,2.03510,1.41137,0.81544,0.67247},
        {1.20525,1.12207,0.81188,0.53453,0.45359},
        {2.17260,1.86379,1.13289,0.62391,0.51564},
    };
    // Full exhaust, +1000 rpm sound clock. Rows use *input* rpm, columns follow LOAD.
    // Matched offline at 11,025 Hz and 150/200% through the same peak limiter.
    // Preserve the R05 low/high level ratio at the measured 3100 rpm changeover.
    private static final double[] STRAIGHT_LOW_RPM = {
        720,800,900,1000,1100,1200,1300,1400,1500,1600,1700,1800,
        1900,2000,2100,2200,2300,2400,2500,2600,2700,2800,2850,2900,
        3000,3050,3099
    };
    private static final double[][] STRAIGHT_LOW_MATCH = {
        {0.8522600, 0.9006421, 0.9766624, 1.0280790, 0.9744508}, // 720
        {0.8072051, 0.8533735, 0.9252732, 0.9696315, 0.9101271}, // 800
        {0.7611371, 0.8223303, 0.9118783, 0.9359338, 0.8696514}, // 900
        {0.7405614, 0.7897280, 0.9130683, 0.8826401, 0.8221102}, // 1000
        {0.7021499, 0.7984562, 0.9730404, 0.8709680, 0.7883974}, // 1100
        {0.6701101, 0.8018816, 1.0305482, 0.8780900, 0.7824261}, // 1200
        {0.6452024, 0.7825630, 1.0365800, 0.8616661, 0.7765676}, // 1300
        {0.6076020, 0.7341000, 0.9213485, 0.7681154, 0.6937266}, // 1400
        {0.5769284, 0.7154594, 0.9059494, 0.7807125, 0.6996117}, // 1500
        {0.6027942, 0.7407574, 0.9664648, 0.8127117, 0.7356287}, // 1600
        {0.7228803, 0.7908083, 1.0457218, 0.8219298, 0.7166310}, // 1700
        {0.7118695, 0.7273084, 0.9154872, 0.8248009, 0.6913040}, // 1800
        {0.7351033, 0.7114488, 0.8949145, 0.8556226, 0.7628127}, // 1900
        {0.7481428, 0.7015007, 0.8501801, 0.8395156, 0.7499269}, // 2000
        {0.8142351, 0.7353207, 0.8914470, 0.8616977, 0.7866251}, // 2100
        {0.9861248, 0.9837600, 1.3676558, 0.8518709, 0.8072274}, // 2200
        {1.1003720, 1.1609119, 1.7682086, 0.9076282, 0.8438049}, // 2300
        {1.1285017, 1.0640279, 1.5159111, 1.0501029, 0.9782352}, // 2400
        {1.1460266, 1.0986731, 1.4315053, 1.0007484, 0.9340453}, // 2500
        {1.2828539, 1.3931100, 1.6966553, 0.8412444, 0.7832838}, // 2600
        {1.3750301, 1.5305886, 1.9495676, 0.8712135, 0.8046890}, // 2700
        {1.4423667, 1.6008248, 2.0417635, 0.9268818, 0.8497177}, // 2800
        {1.5348358, 1.6955350, 1.9543319, 0.9380345, 0.8612379}, // 2850
        {1.6077737, 1.7601135, 1.8235079, 0.8995791, 0.7976218}, // 2900
        {1.6549231, 1.6569776, 1.5042132, 0.9015788, 0.7662020}, // 3000
        {1.6859233, 1.6662971, 1.5677977, 0.8894454, 0.7017989}, // 3050
        {1.7128171, 1.6335722, 1.4777982, 0.8853818, 0.6942551}, // 3099
    };
    private static final double[] STRAIGHT_HIGH_RPM = {
        2851,3000,3100,3200,3300,3400,3500,3600,3700,3800,3900,4000,
        4200,4400,4500,4600,4800,5000,5200,5300,5400,5500,5600,5700,
        5800,5900,6000,6100,6200,6300,6400,6500,6600,6700,6800,6900
    };
    private static final double[][] STRAIGHT_HIGH_MATCH = {
        {1.6898076, 1.4178176, 1.0347488, 0.6666184, 0.5172973}, // 2851
        {1.7248295, 1.4472024, 1.0561943, 0.6804344, 0.5280185}, // 3000
        {1.7510959, 1.4692410, 1.0722785, 0.6907963, 0.5360594}, // 3100
        {1.9755219, 1.6799277, 1.1994087, 0.7281467, 0.5700979}, // 3200
        {2.1000000, 2.0686054, 1.5229224, 0.8922319, 0.7077930}, // 3300
        {2.1000000, 2.1000000, 1.4954613, 0.8386856, 0.6632065}, // 3400
        {2.1000000, 2.0616134, 1.7303222, 1.1298423, 0.8561448}, // 3500
        {1.7793688, 1.6105385, 1.1647785, 0.7124495, 0.5726548}, // 3600
        {1.6472710, 1.5156653, 1.0962177, 0.6709001, 0.5420549}, // 3700
        {1.4691349, 1.3205873, 0.9770470, 0.6245376, 0.5104521}, // 3800
        {1.3522846, 1.2456957, 0.9303150, 0.5840337, 0.5140395}, // 3900
        {1.2093223, 1.1213485, 0.8521351, 0.5407464, 0.5130229}, // 4000
        {1.3273697, 1.2657213, 0.9334390, 0.5640617, 0.5347509}, // 4200
        {1.5027055, 1.5353236, 1.0246550, 0.5505759, 0.5221992}, // 4400
        {1.5417086, 1.5501011, 1.0598086, 0.5781032, 0.5441704}, // 4500
        {1.5696298, 1.5891859, 1.0646933, 0.5656785, 0.5351673}, // 4600
        {1.5853312, 1.6269152, 1.1451109, 0.6226013, 0.5480902}, // 4800
        {1.4514186, 1.2654315, 0.9231454, 0.6067305, 0.5303419}, // 5000
        {1.3849427, 1.0401298, 0.7660226, 0.5580575, 0.4859769}, // 5200
        {1.5355713, 1.2347360, 0.8883433, 0.5921482, 0.5155565}, // 5300
        {1.6559324, 1.3848694, 0.9858985, 0.6555577, 0.5679862}, // 5400
        {1.6513286, 1.3672481, 0.9788292, 0.6529131, 0.5453752}, // 5500
        {1.5448831, 1.3706444, 0.9803205, 0.6297366, 0.5410577}, // 5600
        {1.2661472, 1.0871556, 0.8597303, 0.6042893, 0.5172416}, // 5700
        {1.1536042, 0.9664085, 0.7890364, 0.5510529, 0.5199884}, // 5800
        {1.2902866, 1.0784955, 0.8259421, 0.5402849, 0.5095465}, // 5900
        {1.3968946, 1.2322535, 0.9818609, 0.6204218, 0.5764512}, // 6000
        {1.4397540, 1.2695250, 0.9955515, 0.6269815, 0.5858413}, // 6100
        {1.5875153, 1.5530299, 1.0081787, 0.6247672, 0.5814061}, // 6200
        {1.7606328, 1.6291879, 1.0357685, 0.6359245, 0.5882693}, // 6300
        {1.7792069, 1.6038230, 1.0547120, 0.6417979, 0.5912179}, // 6400
        {1.6549569, 1.4564132, 1.0849972, 0.6557987, 0.6014096}, // 6500
        {1.6345926, 1.4296004, 1.0689078, 0.6468839, 0.5964714}, // 6600
        {1.6317690, 1.3996604, 1.0838709, 0.6663579, 0.6089675}, // 6700
        {1.6233989, 1.3897707, 1.0416136, 0.6328463, 0.5882299}, // 6800
        {1.6100105, 1.3782993, 1.0441124, 0.6334101, 0.5886771}, // 6900
    };
    // Level maps measured for the straight exhaust with a +500 RPM pitch offset.
    // Keyed by unmodified telemetry so the switch and limiter remain on the real tach.
    private static final double[][] PLUS500_LOW_MATCH = {
        {0.821869,0.821869,0.821869,0.821869,0.821869},
        {1.086032,0.859104,0.731224,0.624114,0.491777},
        {0.721727,0.639668,0.582858,0.473644,0.373819},
        {0.606603,0.597600,0.618400,0.466201,0.384251},
        {0.709930,0.654554,0.654061,0.566157,0.465920},
        {1.365731,1.461428,1.899504,1.022614,0.825284},
        {1.478479,1.485342,1.554783,0.923780,0.732644},
        {1.698943,1.913135,1.906513,0.824462,0.649575},
    };
    // Local trim around engagement compensates the peak limiter at 150 -> 200%.
    private static final double[][] PLUS500_HIGH_MATCH = {
        {1.1035350,0.9085480,0.8228460,0.7193180,0.5854070},
        {1.3195059,1.0813309,0.8570961,0.6186357,0.4908811},
        {1.4758064,1.2299093,0.9727983,0.6621649,0.5158608},
        {1.4712208,1.2237162,0.9697040,0.6637679,0.5172187},
        {1.6901313,1.4305548,1.0741403,0.6867029,0.5449563},
        {1.9289716,1.6425259,1.2539646,0.8223140,0.6612031},
        {2.0744010,1.7882799,1.2511798,0.7842119,0.6271649},
        {1.8792800,1.6588680,1.4431870,1.0737270,0.8102050},
        {1.4905540,1.2817030,0.9841400,0.6723750,0.5468790},
        {1.4941600,1.2809550,0.9796590,0.6730840,0.5453330},
        {1.0263520,0.9114400,0.7408380,0.5177710,0.4286320},
        {1.2929310,1.1886940,0.8693690,0.5266280,0.4402840},
        {1.4508040,1.4721980,1.1203520,0.6319190,0.5171690},
        {1.6569610,1.4506030,0.9929300,0.6521870,0.5438250},
        {0.9274240,0.8524340,0.6409970,0.4462180,0.3809550},
        {1.6083170,1.3478580,0.8226910,0.4694190,0.3928660},
    };

    // At full load the sampled bank dominates. Feed part of that signal through the
    // actual preset's formants as well, with its own delay state. No per-sample allocation.
    private double[][] pipeCoeffs,pipeBands,pipeState;
    void routeExhaust(int exhaust,double[][] coeffs,double[][] bands){
        if(exhaust!=3){idleTone.reset();bodyTone.reset();toneActive=false;}
        if(exhaust!=3){pipeCoeffs=null;pipeBands=null;pipeState=null;return;}
        pipeCoeffs=coeffs;pipeBands=bands;pipeState=new double[coeffs.length][4];
    }
    private double pipe(double v){
        double filtered=.4*v;
        for(int k=0;k<pipeCoeffs.length;k++){
            double[] c=pipeCoeffs[k],d=pipeState[k];
            double z=c[0]*v+c[1]*d[0]+c[2]*d[1]-c[3]*d[2]-c[4]*d[3];
            d[1]=d[0];d[0]=v;d[3]=d[2];d[2]=z;
            filtered+=z*pipeBands[k][2]*3;
        }
        return .75*v+.25*filtered;
    }
    private double lowMatch=1,highMatch=1,lowGoal=1,highGoal=1;
    private boolean matchReady,phaseLock;
    private static double calibrated(double r,double p,double[] rs,double[][] values){
        r=Math.max(rs[0],Math.min(rs[rs.length-1],r));
        p=Math.max(0,Math.min(1,p));
        int i=0,j=0;
        while(i<rs.length-2&&r>rs[i+1])i++;
        while(j<LOAD.length-2&&p>LOAD[j+1])j++;
        double u=(r-rs[i])/(rs[i+1]-rs[i]),v=(p-LOAD[j])/(LOAD[j+1]-LOAD[j]);
        double a=values[i][j]+v*(values[i][j+1]-values[i][j]);
        double b=values[i+1][j]+v*(values[i+1][j+1]-values[i+1][j]);
        return a+u*(b-a);
    }
    // Call at block rate, using the last valid input, then interpolate per sample.
    void matchTarget(double rpm,double load,int exhaust){
        if(Double.isNaN(rpm)||Double.isInfinite(rpm))return;
        boolean resonator=exhaust==2,straight=exhaust==3;
        phaseLock=resonator||straight;
        if(straight&&UserSynth.CAMV_OFFSET_RPM==500){
            lowGoal=calibrated(rpm,load,RESONATOR_LOW_RPM,PLUS500_LOW_MATCH);
            highGoal=calibrated(rpm,load,RESONATOR_HIGH_RPM,PLUS500_HIGH_MATCH);
        }else{
            lowGoal=calibrated(rpm,load,straight?STRAIGHT_LOW_RPM:resonator?RESONATOR_LOW_RPM:LOW_RPM,straight?STRAIGHT_LOW_MATCH:resonator?RESONATOR_LOW_MATCH:LOW_MATCH);
            highGoal=calibrated(rpm,load,straight?STRAIGHT_HIGH_RPM:resonator?RESONATOR_HIGH_RPM:HIGH_RPM,straight?STRAIGHT_HIGH_MATCH:resonator?RESONATOR_HIGH_MATCH:HIGH_MATCH);
        }
        if(!matchReady){lowMatch=lowGoal;highMatch=highGoal;matchReady=true;}
    }
    double matchedGain(double volume,double high,double a,double step){
        lowMatch+=(lowGoal-lowMatch)*step;
        highMatch+=(highGoal-highMatch)*step;
        // Calibration is referenced to unity. Keep the absolute master settings
        // intact as the cam ramps between the two gains.
        return (1-a)*volume*lowMatch + a*high*highMatch;
    }
    boolean high() { return on; }
    int count() { return changes; }
    double blend() { return smooth(mix); }
    private static double smooth(double x) { return x * x * (3 - 2 * x); }

    void input(double raw, double pedal, int gear, boolean dct) {
        if (!(raw > 300) || Double.isInfinite(raw)) {
            valid = false;
            on = false;
            fuel(false);
            cutLeft = cutLock = 0;
            oldGear = 0;
            return;
        }
        if (!valid) {
            valid = true;
            on = raw >= ON;
            mix = on ? 1 : 0;
            if (on) high.start(raw+UserSynth.CAMV_OFFSET_RPM, false);
            else low.start(raw+UserSynth.CAMV_OFFSET_RPM, false);
        } else {
            if (!on && raw >= ON) {
                on = true;
                changes++;
                // Launch exactly once at the captured onset. A partially open blend is
                // reversed continuously if two boundary crossings are very close.
                if (mix <= 0) high.start(raw+UserSynth.CAMV_OFFSET_RPM, true);
            } else if (on && raw <= OFF) {
                on = false;
                if (mix >= 1) low.start(raw+UserSynth.CAMV_OFFSET_RPM, false);
            }
            // A short, independent interruption of combustion on a loaded DCT upshift.
            // No artificial shift event when either the gear or the load is unknown.
            if (dct && gear > 1 && gear <= 7 && oldGear == gear - 1 && oldPedal > .50
                    && oldRpm > 3000 && cutLock <= 0) {
                cutLeft = .072;
                cutLock = .36;
            }
        }
        // Never fire a fuel pulse in the DCT interruption, on a lift, or on
        // a predicted overshoot. The raw threshold is inclusive, without pre-fade.
        fuel(raw >= UserSynth.maxRpm()-50 && pedal >= FUEL_PEDAL && cutLeft <= 0);
        oldGear = gear >= 1 && gear <= 7 ? gear : 0;
        oldRpm = raw;
        oldPedal = pedal;
    }

    /** Render one sample into the existing volume, limiter, overrun and soft-clip path. */
    double sample(double base, double rpm, double pedal, double phase) {
        // Invalid input: let the stock master fade the current sound, never launch a new grain attack.
        if (valid) mix = on ? Math.min(1, mix + attack) : Math.max(0, mix - release);
        double a = smooth(mix);
        double inc = step * Math.min(UserSynth.CAMV_MAX_SOUND_RPM, Math.max(0, rpm));
        double x = a < 1 ? low.next(inc, rpm, phase, phaseLock) : 0;
        double y = a > 0 ? high.next(inc, rpm, phase, phaseLock) : 0;
        // The recorded intake loses brightness at the lower replay speed.
        // A mild high shelf around engagement tapers away by 4,600 rpm.
        double rawHigh = y;
        if (a>0 && rpm<4600) {
            double shelf = smooth(Math.min(1,(4600-rpm)/600.0));
            y += .38*shelf*(rawHigh-prevHigh);
        }
        prevHigh = rawHigh;
        double bank = (x * (1-a) + y * 1.39 * a) * (1 + .90*a*(1-a));
        if(pipeCoeffs!=null)bank=pipe(bank);
        // Keep idle and the trailing throttle anchored to the ordinary NA order/pulse model.
        double k = smooth(Math.max(0, Math.min(1, (rpm-930)/1370)));
        double wet = k * (.23 + .75 * Math.min(1, pedal*1.25));
        double out = base * (1-wet) + bank * wet * 1.62;
        // No new clock or phase reset during the low-speed transition.
        if (rpm > 800 && rpm < 2300)
            out = UserCamLow.blend(out, phase, rpm, pedal);
        if (pipeCoeffs!=null && a<1)
            out+= (1-a)*(cabin(out,rpm-UserSynth.CAMV_OFFSET_RPM,pedal)-out);
        if (fuel || ramp < 1) {
            if (fuel) {
                if (elapsed >= period) {
                    elapsed -= period;
                    nextPulse();
                } else if (closing && elapsed >= closedTime) {
                    beginRamp(false,rebound);
                }
                elapsed += dt;
            }
            if (ramp < 1) {
                ramp=Math.min(1,ramp+dt/(closing?.0035:.0055));
                double u=smooth(ramp);
                gain=ramp==1 ? toGain : fromGain+(toGain-fromGain)*u;
                gate=fromGate+((closing?1.0:0.0)-fromGate)*u;
            }
            // Leave a small, continuous intake component while combustion drops.
            out=out*gain+bank*.10*gate;
        }
        if (cutLeft > 0) {
            double env = Math.min(1, Math.min((.072-cutLeft)/.006, cutLeft/.037));
            out *= 1 - .76*smooth(env);
            cutLeft -= dt;
        }
        if (cutLock > 0) cutLock -= dt;
        return out;
    }

    /**
     * Two overlapping read positions. Six cycles between moves and two cycles of
     * overlap, with an integer number of cycles skipped or repeated. The dominant
     * firing orders stay phase locked, including when the pedal is held. The low
     * head cannot reach the recorded attack. The high head never loops over it.
     */
    private static final class Head {
        private static final int HOP = 6*CYCLE, OVERLAP = 2*CYCLE;
        private final int first, last;
        private int turn;
        private double pos, other, age;
        private boolean moving,starting;
        Head(int from, int to) {
            first = from;
            last = to - 9;    // eight cycles plus interpolation guard
        }
        void start(double rpm, boolean edge) {
            pos = CYCLE * (edge ? EDGE : choose(rpm));
            other = age = 0;
            moving = false;
            starting = true;
            turn = 0;
        }
        private int choose(double rpm) {
            // Cover the longer high-cam range using adjacent post-switch cycles.
            // Read step and formants follow the sound clock, including the pitch offset.
            double source = first==SUSTAIN && rpm<5050
                ? 4710 + Math.max(0,rpm-ON)*(340.0/(5050-ON)) : rpm;
            int wanted = UserCamPcm.index(source) - 3;
            // Rotate between nearby, phase-aligned cycles on a held note.
            int u = (turn++ * 3) & 7;
            int delta = u < 4 ? u : 3-u;
            return Math.max(first, Math.min(last, Math.max(first+2, Math.min(last-2, wanted)) + delta));
        }
        private static double read(double p) {
            int i = (int)p;
            return PCM[i] + (PCM[i+1]-PCM[i]) * (p-i);
        }
        double next(double inc, double rpm,double phase,boolean lock) {
            if(starting){
                starting=false;
                // Align the recorded crank cycle to the existing synthetic firing
                // phase; otherwise partial-load mixing can cancel the high cam.
                if(lock){
                    double offset=CYCLE*phase/(2*Math.PI)-inc;
                    offset-=CYCLE*Math.floor(offset/CYCLE);
                    pos+=offset;age+=offset;
                }
            }
            if (age >= HOP) {
                age -= HOP;
                other = choose(rpm)*CYCLE + age;
                moving = true;
            }
            double s = read(pos);
            if (moving) {
                double k = smooth(age / OVERLAP);
                s += (read(other)-s) * k;
                other += inc;
                if (age + inc >= OVERLAP) {
                    pos = other - inc;
                    moving = false;
                }
            }
            pos += inc;
            age += inc;
            return s * (1.0/26000.0);
        }
    }
}
