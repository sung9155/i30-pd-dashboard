package com.veloster.vehicle;

/**
 * 파워트레인 screen's numbers (owner 2026-12-11): the rpm each gear would turn at this speed and what that is for the engine,
 * and the gear a 7DCT has waiting on its other shaft. rpm per km/h of a gear: learned while driving (this car's tyres)
 * first, else the i30 PD's petrol tables (6MT: Telemetry's; 7DCT: the overall ratios our TCU reports in 22 01A4), else none (a
 * diesel before the gear has been driven). No Android: host-tested.
 */
public final class GearRpm {
    private GearRpm(){}
    /** Petrol 7DCT overall ratios (gearbox x final drive), 1st to 7th: 22 01A4 data 13..14 / 1000 on our car (2026-12-11). */
    static final float[] DCT_OVERALL={16.913f,10.093f,6.594f,4.756f,3.754f,3.083f,2.591f};
    /** rpm per km/h for an overall ratio of 1: 225/40 R18 (2.058 m round), the same tyre as Telemetry's 6MT table. */
    static final float K=8.1f;
    /** What gear g's rpm is: under LOW_RPM, fine, in the power band, past the cold limit, at or past the redline. */
    public static final int LOW=0,OK=1,POWER=2,COLD=3,OVER=4;

    /** Other cars (owner 12-25): the gearboxes whose ratios two sources agree on (docs/GEAR_RATIOS_ko.md), 1st up. A car's engine
     *  and tyres are not on hscan, so its box is told from the gears it has driven: two or more whose rpm per km/h are one
     *  multiple of a table's. DCT and MT: gearbox x final drive; AT: the gearbox alone, its final drive differs by market. */
    private static final float[][] BOXES={DCT_OVERALL,
        {16.871f,9.953f,6.484f,4.595f,3.530f,2.806f,2.288f},                 // DCT D7UF1: LF 1.6 T-GDi, 4.294 / 3.174
        {14.777f,8.764f,5.780f,4.360f,3.475f,2.828f},                        // MT M6CF3: 1.6 T-GDi, 4.467
        {4.400f,2.726f,1.834f,1.392f,1.000f,0.774f},                         // AT A6GF1: AD
        {4.212f,2.637f,1.800f,1.386f,1.000f,0.772f},                         // AT A6MF: LF
        {4.808f,2.901f,1.864f,1.424f,1.219f,1.000f,0.799f,0.648f},           // AT A8LF1: LF 2.0 T-GDi
        // one source only: never shown, but a car that fits these as well is not told apart yet
        {15.425f,8.342f,5.846f,4.421f,3.580f,3.102f},                        // MT M6CF1: 1.6 GDi, 4.267
        {15.140f,8.217f,5.419f,4.289f,3.602f,3.166f},                        // MT: 2.0 MPi, 4.188
        {4.639f,2.826f,1.841f,1.386f,1.000f,0.772f}};                        // AT A6MF2
    private static final VehicleProfile.Trans[] BOX={VehicleProfile.Trans.DCT,VehicleProfile.Trans.DCT,VehicleProfile.Trans.MT,VehicleProfile.Trans.AT,VehicleProfile.Trans.AT,VehicleProfile.Trans.AT,
        VehicleProfile.Trans.MT,VehicleProfile.Trans.MT,VehicleProfile.Trans.AT};
    static final int D7GF1=0,D7UF1=1,M6CF3=2,A6GF1=3,A8LF1=5;   // CarSpec's rows name their box
    private static final int KNOWN=6;
    /** Learned gears fit one table within this (max / min): our 7DCT's own spread is 1.4 %. */
    static final float FIT=1.025f;
    /** rpm per km/h over the box's ratio: {learned gears, smallest, largest, mean}. */
    private static float[] scale(float[] r,GearRatios learned){
        float min=Float.MAX_VALUE,max=0,sum=0;int n=0;
        if(learned!=null)for(int i=1;i<=r.length;i++){float l=learned.perKmh(i);if(Float.isNaN(l))continue;float k=l/r[i-1];min=Math.min(min,k);max=Math.max(max,k);sum+=k;n++;}
        return new float[]{n,min,max,n==0?Float.NaN:sum/n};
    }
    /** Learned gears clearly (twice the usual spread) not one multiple of this box: CarSense drops a car that has it. */
    static boolean rulesOut(int box,GearRatios learned){float[] k=scale(BOXES[box],learned);return k[0]>=2&&k[2]>k[1]*(2*FIT-1);}
    /** Gear g on the tables the learned gears fit: rpm per km/h, or the table's own ratio (overall). NaN: no table fits, or those that
     *  fit differ on this gear. The car's box known (CarSense.box): that table alone, from one learned gear, or from none when the
     *  stock tyre is known too (not an automatic: its final drive is not). */
    private static float fit(VehicleProfile p,GearRatios learned,int g,boolean overall){
        float lo=Float.MAX_VALUE,hi=0,out=Float.NaN;int own=CarSense.box();
        if(own>=0&&(BOX[own]!=p.trans||BOXES[own].length!=p.topGear))own=-1;
        for(int b=0;b<BOXES.length;b++){float[] r=BOXES[b];if(own>=0?b!=own:BOX[b]!=p.trans||r.length!=p.topGear)continue;
            float[] s=scale(r,learned);float k=s[3];
            if(own>=0&&s[0]==0)k=p.trans==VehicleProfile.Trans.AT?Float.NaN:(float)(1000/60d/(2*Math.PI*CarSpec.tyreR()));
            else if(s[0]<(own>=0?1:2)||s[2]>s[1]*FIT)continue;
            if(Float.isNaN(k))continue;
            float x=overall?r[g-1]:k*r[g-1];lo=Math.min(lo,x);hi=Math.max(hi,x);if(b<KNOWN&&Float.isNaN(out))out=x;}
        return hi<=lo*FIT?out:Float.NaN;
    }
    /** The gear's overall ratio for the screen, NaN unknown. k: its rpm per km/h. Off the PD the tyres are not known, so it is the
     *  table's; an automatic's final drive is not known at all. */
    public static float overall(VehicleProfile p,GearRatios learned,int g,float k){
        if(Float.isNaN(k)||g<1||g>p.topGear)return Float.NaN;
        if(CarModel.current().pdGears(p.trans))return k/K;
        return p.fuel!=VehicleProfile.Fuel.PETROL||p.trans==VehicleProfile.Trans.AT?Float.NaN:fit(p,learned,g,true);
    }

    /** rpm per km/h of gear g (1..topGear), NaN when not known. */
    public static float perKmh(VehicleProfile p,GearRatios learned,int g){
        if(g<1||g>p.topGear)return Float.NaN;
        boolean pd=CarModel.current().pdGears(p.trans);
        if(!pd&&p.trans==VehicleProfile.Trans.IVT)return Float.NaN;   // no fixed ratios
        float l=learned==null?Float.NaN:learned.perKmh(g);if(!Float.isNaN(l))return l;
        if(p.fuel!=VehicleProfile.Fuel.PETROL)return Float.NaN;
        if(!pd)return fit(p,learned,g,false);
        return p.trans==VehicleProfile.Trans.MT?Telemetry.mtPerKmh(g):p.trans==VehicleProfile.Trans.DCT&&g<=DCT_OVERALL.length?K*DCT_OVERALL[g-1]:Float.NaN;   // AT / IVT: learned only
    }
    /** Fills pk[1..topGear] (pk[0] unused) and returns it. */
    public static float[] fill(VehicleProfile p,GearRatios learned,float[] pk){
        for(int g=0;g<pk.length;g++)pk[g]=g==0?Float.NaN:perKmh(p,learned,g);return pk;
    }
    /** Where the power band starts: the learned power curve's 95 % band, else 70 % of the redline (to 100 rpm).
     *  ponytail: 70 % is a guess for a car with no full-load pulls yet (1.6 T-GDi peak power near 5500 of a 6500 redline). */
    public static float bandFrom(float learnedLo,float redline){
        return !Float.isNaN(learnedLo)&&learnedLo<redline?learnedLo:Math.round(redline*0.7f/100)*100f;
    }
    /** The state of rpm: cold (the cold limit now, 0 = none) before the power band, the redline before all. */
    public static int state(float rpm,float redline,float bandLo,int cold){
        if(rpm>=redline)return OVER;
        if(cold>0&&rpm>=cold)return COLD;
        if(rpm>=bandLo)return POWER;
        return rpm<RevMatch.LOW_RPM?LOW:OK;
    }
    /** The gear waiting on the 7DCT's other shaft: the gear of the other parity that turns that shaft at the speed the
     *  driving shaft gives, within 4 %; 0 when none matches (no gear there yet, a shift under way, a shaft under 300 rpm).
     *  cur: the gear driving (1..7), odd / even: the input shafts' rpm (01A4), pk: perKmh by gear (fill). */
    public static int ready(int cur,float odd,float even,float[] pk){
        if(cur<1||cur>=pk.length||Float.isNaN(pk[cur]))return 0;
        boolean onOdd=cur%2==1;float drive=onOdd?odd:even,idle=onOdd?even:odd;
        if(!(drive>300)||!(idle>300))return 0;
        float kmh=drive/pk[cur],err=0.04f;int best=0;
        for(int g=onOdd?2:1;g<pk.length;g+=2){if(Float.isNaN(pk[g]))continue;
            float e=Math.abs((float)Math.log(idle/(kmh*pk[g])));if(e<err){err=e;best=g;}}
        return best;
    }

    /** A 22 01A5 reply this old at most still says which gear waits (ms): it is asked every second while on show. */
    static final long GEARS_FRESH_MS=2500;
    /** The gear waiting on the other shaft: the TCU's own (gOdd / gEven: Telemetry.DCT_GEAR_*, NaN none) when fresh and the
     *  driving gear is on its shaft (8 R or 0: none waits), else ready()'s estimate (a shift under way, no reply yet, 60 s). */
    public static int waiting(int cur,float gOdd,float gEven,boolean fresh,float odd,float even,float[] pk){
        if(fresh&&cur>=1&&cur<=7){float on=cur%2==1?gOdd:gEven,other=cur%2==1?gEven:gOdd;
            if(on==cur&&!Float.isNaN(other)){int o=Math.round(other);return o>=1&&o<=7&&o%2!=cur%2?o:0;}}
        return ready(cur,odd,even,pk);
    }
    /** A clutch closed: its slip (22 01A4, engine - its shaft) under this, rpm. */
    static final float LOCK_RPM=50;
    /** The clutch that drives (owner 12-11: the 파워트레인 clutch boxes and the float's slip cell): 1 the odd one (1 3 5 7),
     *  2 the even one (2 4 6 R), 0 neither or not known (both boxes look plain). sel: GEAR_SELECTOR (0 P 1 R 2 N 3 D 4 M, NaN
     *  none), cur: the gear (1..8, 0 none), slips: 01A4's (NaN none). P and N: neither. R: even. Else the TCU's clutches, the
     *  one closed while the other is open; both or neither (a shift, a launch, stopped in D): the gear's parity. */
    public static int drives(float sel,int cur,float slipOdd,float slipEven){return drives(sel,cur,slipOdd,slipEven,Float.NaN,Float.NaN);}
    /** gOdd / gEven: the gear each shaft has engaged (22 01A5, fresh; NaN none). Where the slips do not settle it, a shaft with
     *  nothing engaged cannot drive: the gear's parity, unless its shaft is empty and the other one holds a forward gear. */
    public static int drives(float sel,int cur,float slipOdd,float slipEven,float gOdd,float gEven){
        int s=Float.isNaN(sel)?-1:Math.round(sel);
        if(s==0||s==2)return 0;
        if(s==1)return 2;
        boolean o=Math.abs(slipOdd)<LOCK_RPM,e=Math.abs(slipEven)<LOCK_RPM;   // NaN: open
        if(o!=e)return o?1:2;
        boolean fo=gOdd>=1&&gOdd<=7,fe=gEven>=2&&gEven<=6;   // a forward gear engaged on that shaft
        int par=cur>=1&&cur<=8?(cur%2==1?1:2):0;
        if(par==1&&gOdd==0&&fe)return 2;
        if(par==2&&gEven==0&&fo)return 1;
        if(par==0&&fo!=fe)return fo?1:2;
        return par;
    }
    /** A change of the driving clutch eases over this (a shift, a slip at the edge: no jump, no blink), ms. */
    static final long FADE_MS=300;
    /** Until when (the caller's clock) a Pick still moves: the phone's board keeps drawing meanwhile. */
    private static volatile long until=Long.MIN_VALUE;
    public static boolean fading(long now){return now<until;}
    /** The clutch boxes' selected look, 0..1 each, moving toward drives() at 1 / FADE_MS. The first step, or one after the
     *  screen was away longer than FADE_MS, goes there at once. */
    public static final class Pick{
        public float odd,even;private long at=Long.MIN_VALUE;
        public void step(int d,long now){
            float k=at==Long.MIN_VALUE||now-at>=FADE_MS||now<at?1:(now-at)/(float)FADE_MS;at=now;
            odd=toward(odd,d==1?1:0,k);even=toward(even,d==2?1:0,k);
            if(odd!=(d==1?1:0)||even!=(d==2?1:0))until=now+FADE_MS;
        }
        private static float toward(float x,float to,float k){return x<to?Math.min(to,x+k):Math.max(to,x-k);}
    }
}
