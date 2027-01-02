package com.veloster.vehicle;

/**
 * 휠 다이노 (owner 12-11): wheel power and torque from a full-throttle pull on the road, no dyno.
 *
 * The force at the wheels is what accelerates the car plus what holds it back. The ESC's longitudinal accelerometer (ESP12
 * LONG_ACCEL, Telemetry 12 in g) feels gravity on a slope too, so mass x ax is the wheel force minus the road's resistances
 * on any grade; the spinning parts (wheels, shafts, engine) take a little more, (delta - 1) x mass x the speed's own slope:
 *   F = m (ax + (delta - 1) a + Crr g) + 1/2 rho CdA v^2,   P = F v x k (k = the 보정 knob).
 * Each 100 rpm bin keeps the two parts apart, A = v (ax + (delta - 1) a + Crr g) [W/kg] and B = 1/2 rho CdA v^3 [W], so a result
 * is worked out again for another mass or k (P = k (m A + B)) on the car and on the phone. Torque is the engine-side figure a
 * dyno sheet prints: power / engine speed.
 *
 * Why the accelerometer and not the speed or rpm slope (2026-12-02 pull, report 2026-12-11/dyno_fuel): the cluster speed
 * arrives in bursts (two values at one ms, then 150 ms of none), and rpm per km/h rose 50 (cruise) to 56 (pull) in 3rd, the
 * clutch or tyres slipping under the mapped torque, so the rpm slope is not the car's. The speed slope (1 s regression) only
 * feeds the small rotating part and the slope check.
 *
 * A pull: pedal >= PEDAL_MIN %, one gear, no brake, >= MIN_KMH; it ends when one of those breaks or no sample for GAP_MS.
 * Counted when it lasted MIN_S and swept MIN_SPAN rpm; a slope over MAX_GRADE (ax and the speed slope disagree) or rpm per
 * km/h moving more than MAX_SLIP (wheelspin) gives a reason instead. No accelerometer: the speed slope, flat road assumed.
 * ponytail: Crr and the rotating mass are fixed, CdA and the mass the car's (CarSpec; the i30 PD's below); k takes up what they and the mass miss. No SAE / STD
 * air correction: a boost-controlled turbo follows it poorly; each result keeps the air and intake temperature instead.
 * No Android: host-tested (VirtualDynoTest).
 */
public final class VirtualDyno {
    public static final float PEDAL_MIN=90,MIN_KMH=15,MIN_S=2,MIN_SPAN=1500,MAX_GRADE=.06f,MAX_SLIP=.08f;
    public static final long GAP_MS=1500;
    public static final float CDA=.66f,CRR=.012f,RHO=1.2f,G=9.81f,TYRE_R=.3175f;   // 225/45R17
    public static final int MASS_DEFAULT=1480,MASS_MIN=1000,MASS_MAX=2500,K_DEFAULT=100,K_MIN=70,K_MAX=130;
    static final int MAXPTS=600,KEEP=10;
    /** Where the kept results are saved (pit_vehicle_ui). */
    static final String KEY="dyno_results";

    /** 설정 (dyno_mass kg, dyno_k %, dyno_sheet), the car's and the phone's: what a result is shown with. */
    public static volatile int massKg=MASS_DEFAULT,kPct=K_DEFAULT;   // massKg 0: no weight known, a result reads "—"
    private static volatile int massSet;   // the user's, 0 = the car's own
    /** A driver and a bag over the kerb weight: the PD's 1,380 kg (1.6 T DCT) and its 1480 above. */
    static final int LOAD_KG=100;
    /** The car's own: the PD's as always, another car's from CarSpec, 0 / NaN while not known. */
    public static int massDefault(){if(CarModel.current()==CarModel.PD)return MASS_DEFAULT;int m=CarSpec.massKg();return m>0?m+LOAD_KG:0;}
    static float cda(){return CarModel.current()==CarModel.PD?CDA:CarSpec.cda();}
    static float tyreR(){if(CarModel.current()==CarModel.PD)return TYRE_R;float r=CarSpec.tyreR();return Float.isNaN(r)?TYRE_R:r;}   // only in the small rotating part, so not known is no reason for "—"
    /** The user's weight (0 = the car's own). */
    public static void mass(int kg){massSet=kg<=0?0:Math.max(MASS_MIN,Math.min(MASS_MAX,kg));follow();}
    static void follow(){int m=massSet>0?massSet:massDefault();if(m!=massKg)massKg=m;}
    /** One − / + : from the weight on screen, the PD's while that reads "—". */
    public static int step(int kg){return Math.max(MASS_MIN,Math.min(MASS_MAX,(massKg>0?massKg:MASS_DEFAULT)+kg));}
    public static String massText(){return massKg>0?String.format(java.util.Locale.US,"%,d",massKg):"—";}
    public static volatile float[] sheet=new float[0];

    public static final class Result {
        public long wall;public int gear,lo,n;public boolean ok;public String why="";
        public float amb=Float.NaN,iat=Float.NaN,grade,rpm0,rpm1;
        /** Per 100 rpm bin from bin lo: A W/kg, B W (see the class), the ECU's own PS (EMS11 torque) for the same samples. */
        public float[] a=new float[0],b=new float[0],ecu=new float[0];
        /** Wheel PS at bin i (PowerCurve's bins) for this mass and k; 0 outside the pull. */
        public float ps(int i,int mass,int k){int j=i-lo;return j<0||j>=n||mass<=0||a[j]==0&&b[j]==0?0:Math.max(0,k/100f*(mass*a[j]+b[j])/735.5f);}
        public float[] curve(int mass,int k){float[] o=new float[PowerCurve.N];for(int i=0;i<o.length;i++)o[i]=ps(i,mass,k);return o;}
        public float[] ecuCurve(){float[] o=new float[PowerCurve.N];for(int j=0;j<n;j++)if(lo+j>=0&&lo+j<o.length)o[lo+j]=ecu[j];return o;}
        /** {PS, rpm} at the peak of the smoothed curve. */
        public float[] peakPs(int mass,int k){return PowerCurve.peak(PowerCurve.smooth(curve(mass,k)));}
        /** {N·m, rpm}: torque = power / engine speed, at its own peak. */
        public float[] peakNm(int mass,int k){float[] t=nm(PowerCurve.smooth(curve(mass,k)));return PowerCurve.peak(t);}
    }
    /** Torque N·m from a PS curve (PowerCurve bins). */
    public static float[] nm(float[] ps){float[] o=new float[ps.length];for(int i=0;i<ps.length;i++)o[i]=ps[i]<=0?0:ps[i]*7023.5f/PowerCurve.rpmOf(i);return o;}

    // ---- the pull being recorded ----
    private final float[] t=new float[MAXPTS],v=new float[MAXPTS],rpm=new float[MAXPTS],ax=new float[MAXPTS],ps=new float[MAXPTS];
    private int n,gear;private long t0,last=Long.MIN_VALUE;private float amb=Float.NaN,iat=Float.NaN,lastKmh=Float.NaN,lastRpm=Float.NaN;
    public boolean recording(){return n>0;}

    /** One sample (ms on one clock; the same speed and rpm as the last sample adds nothing). axG: g, NaN = none; brake: 1 pressed;
     *  ecuPs: the ECU's power (NaN = none). Returns a result when a pull ends that counts or misses by a reason, else null. */
    public Result feed(long ms,float kmh,float r,float gearValue,float pedal,float brake,float axG,float ecuPs,float ambC,float iatC){
        Result out=null;int g=Float.isNaN(gearValue)?0:(int)gearValue;
        boolean on=pedal>=PEDAL_MIN&&g>=1&&!(brake>=1)&&kmh>=MIN_KMH&&r>0;
        if(n>0&&(!on||g!=gear||ms-last>GAP_MS||ms<last))out=finish();
        if(!on)return out;
        if(n>0&&kmh==lastKmh&&r==lastRpm)return out;
        if(n==0){gear=g;t0=ms;amb=Float.NaN;iat=Float.NaN;}
        if(n<MAXPTS){t[n]=(ms-t0)/1000f;v[n]=kmh/3.6f;rpm[n]=r;ax[n]=Float.isNaN(axG)?Float.NaN:axG*G;ps[n]=ecuPs;n++;}
        if(!Float.isNaN(ambC))amb=ambC;if(!Float.isNaN(iatC))iat=Float.isNaN(iat)?iatC:Math.max(iat,iatC);
        last=ms;lastKmh=kmh;lastRpm=r;
        return out;
    }
    /** Ends a pull now (the app stopping); its result or null. */
    public Result finish(){
        int m=n;n=0;lastKmh=lastRpm=Float.NaN;
        if(m<4||t[m-1]<1||rpm[m-1]-rpm[0]<500)return null;   // a blip, or what is left after an upshift: not a pull, no reason shown
        Result res=new Result();res.gear=gear;res.amb=amb;res.iat=iat;res.rpm0=rpm[0];res.rpm1=rpm[m-1];
        if(t[m-1]<MIN_S||rpm[m-1]-rpm[0]<MIN_SPAN){res.why="구간 짧음";return res;}
        float r0=avgRatio(0,m/5+1),r1=avgRatio(m-m/5-1,m);
        if(Math.abs(r1-r0)/r0>MAX_SLIP){res.why="휠 스핀";return res;}
        float cda=cda();if(Float.isNaN(cda)){res.why="공기 저항 모름";return res;}   // another car, its drag not known: no result rather than the i30's
        int haveAx=0;for(int i=0;i<m;i++)if(!Float.isNaN(ax[i]))haveAx++;boolean useAx=haveAx>=m*4/5;
        float ratio=avgRatio(0,m),iTot=ratio*3.6f*2*(float)Math.PI*tyreR()/60,delta=1.03f+.0012f*iTot*iTot;
        float[] A=new float[m],B=new float[m],kin=new float[m];double gsum=0;int gn=0;
        for(int i=0;i<m;i++){
            kin[i]=slope(i,m,.5f);float x=useAx?mean(i,m,.25f):kin[i];
            if(useAx&&!Float.isNaN(x)&&!Float.isNaN(kin[i])){gsum+=x-kin[i];gn++;}
            A[i]=v[i]*(x+(delta-1)*kin[i]+CRR*G);B[i]=.5f*RHO*cda*v[i]*v[i]*v[i];
        }
        res.grade=gn==0?0:(float)(gsum/gn/G);
        if(Math.abs(res.grade)>MAX_GRADE){res.why="경사";return res;}
        int lo=PowerCurve.binOf(rpm[0]),hi=PowerCurve.binOf(rpm[m-1]);
        if(lo<0||hi<lo){res.why="구간 짧음";return res;}
        res.lo=lo;res.n=hi-lo+1;res.a=new float[res.n];res.b=new float[res.n];res.ecu=new float[res.n];int[] c=new int[res.n],ce=new int[res.n];
        for(int i=0;i<m;i++){int j=PowerCurve.binOf(rpm[i])-lo;if(j<0||j>=res.n||Float.isNaN(A[i]))continue;res.a[j]+=A[i];res.b[j]+=B[i];c[j]++;
            if(!Float.isNaN(ps[i])){res.ecu[j]+=ps[i];ce[j]++;}}
        for(int j=0;j<res.n;j++){if(c[j]>0){res.a[j]/=c[j];res.b[j]/=c[j];}if(ce[j]>0)res.ecu[j]/=ce[j];}
        res.ok=true;return res;
    }
    private float avgRatio(int a,int b){float s=0;int k=0;for(int i=a;i<b;i++)if(v[i]>0){s+=rpm[i]/(v[i]*3.6f);k++;}return k==0?Float.NaN:s/k;}
    /** Slope of the speed over t +- half s (least squares): m/s^2. */
    private float slope(int i,int m,float half){double st=0,sv=0;int k=0;for(int j=0;j<m;j++)if(Math.abs(t[j]-t[i])<=half){st+=t[j];sv+=v[j];k++;}
        if(k<3)return Float.NaN;double mt=st/k,mv=sv/k,sxx=0,sxy=0;for(int j=0;j<m;j++)if(Math.abs(t[j]-t[i])<=half){sxx+=(t[j]-mt)*(t[j]-mt);sxy+=(t[j]-mt)*(v[j]-mv);}
        return sxx==0?Float.NaN:(float)(sxy/sxx);}
    private float mean(int i,int m,float half){double s=0;int k=0;for(int j=0;j<m;j++)if(Math.abs(t[j]-t[i])<=half&&!Float.isNaN(ax[j])){s+=ax[j];k++;}return k==0?Float.NaN:(float)(s/k);}

    // ---- the reason a pull did not count, as the screens say it ----
    /** "측정 안 됨 · 구간 짧음" etc. (UiText keys). */
    public static String whyText(String why){return why==null||why.length()==0?"":"측정 안 됨 · "+why;}

    // ---- 기준 (a dyno sheet): "rpm:PS,rpm:PS,..." wheel PS, as typed ----
    /** PowerCurve bins of a sheet, interpolated between its points; empty array when nothing readable. */
    public static float[] parseSheet(String s){
        if(s==null||s.trim().length()==0)return new float[0];
        java.util.List<float[]> p=new java.util.ArrayList<float[]>();
        for(String x:s.split("[,;\\s]+")){int c=x.indexOf(':');if(c<=0)continue;
            try{float r=Float.parseFloat(x.substring(0,c)),w=Float.parseFloat(x.substring(c+1));if(r>=500&&r<=9000&&w>0&&w<1000)p.add(new float[]{r,w});}catch(NumberFormatException e){/* skipped */}}
        if(p.size()<2)return new float[0];
        java.util.Collections.sort(p,new java.util.Comparator<float[]>(){public int compare(float[] a,float[] b){return Float.compare(a[0],b[0]);}});
        float[] o=new float[PowerCurve.N];
        for(int i=0;i<o.length;i++){float r=PowerCurve.rpmOf(i);
            for(int k=0;k+1<p.size();k++){float[] a=p.get(k),b=p.get(k+1);if(r>=a[0]&&r<=b[0]&&b[0]>a[0]){o[i]=a[1]+(b[1]-a[1])*(r-a[0])/(b[0]-a[0]);break;}}}
        return o;
    }
    private static volatile String sheetText="";
    public static String sheetText(){return sheetText;}
    /** The car's settings (prefs on the car, its cfg line on the phone): clamped; the sheet parsed when its text changed. */
    public static void configure(int mass,int k,String sheetS,String pin){
        mass(mass);kPct=Math.max(K_MIN,Math.min(K_MAX,k));
        if(sheetS==null)sheetS="";if(!sheetS.equals(sheetText)){sheetText=sheetS;sheet=parseSheet(sheetS);}
        long p=0;try{p=Long.parseLong(pin);}catch(RuntimeException e){/* none */}
        Saved sv=saved();synchronized(sv){if(sv.pinned!=p){sv.pinned=p;sv.version++;}}
    }
    public static boolean sheetOk(String s){float[] a=parseSheet(s);for(float x:a)if(x>0)return true;return false;}
    /** The k (%) that puts a result's peak on the sheet's: what [기준에 맞추기] sets; -1 when either is missing. */
    public static int matchK(Result r,float[] sheetBins,int mass){
        if(r==null||!r.ok)return -1;float pk=PowerCurve.peak(sheetBins)[0],me=r.peakPs(mass,100)[0];
        if(pk<=0||me<=0)return -1;return Math.max(K_MIN,Math.min(K_MAX,Math.round(100*pk/me)));
    }

    // ---- kept results: the last KEEP, and which one is the 기준 ----
    public static final class Saved {
        public final java.util.List<Result> list=new java.util.ArrayList<Result>();   // oldest first
        public long pinned;   // wall ms of the 기준 result, 0 = none
        public int version;
        public void add(Result r){if(r==null||!r.ok)return;for(Result x:list)if(x.wall==r.wall)return;list.add(r);
            java.util.Collections.sort(list,new java.util.Comparator<Result>(){public int compare(Result a,Result b){return a.wall<b.wall?-1:a.wall>b.wall?1:0;}});
            while(list.size()>KEEP){Result o=list.get(0);if(o.wall==pinned&&list.size()>1)o=list.get(1);list.remove(o);}version++;}
        public Result latest(){return list.isEmpty()?null:list.get(list.size()-1);}
        public Result pinned(){for(Result r:list)if(r.wall==pinned)return r;return null;}
        /** The saved list, read elsewhere, unless results came meanwhile (an import). */
        void take(Saved o){if(!list.isEmpty())return;list.addAll(o.list);pinned=o.pinned;version++;}
        /** Another list's results (encode) beside these, the newest KEEP; its 기준 only when there is none here. */
        void merge(String other){
            Saved o=new Saved();if(other==null||!o.decode(other))return;
            if(pinned()==null)pinned=o.pinned()==null?0:o.pinned;   // before the adding: the 기준 is not the one dropped
            for(Result r:o.list)add(r);
        }
        public void remove(Result r){if(list.remove(r)){if(r.wall==pinned)pinned=0;version++;}}
        /** "1|pinned|res;res..." */
        public String encode(){StringBuilder b=new StringBuilder("1|").append(pinned).append('|');for(int i=0;i<list.size();i++){if(i>0)b.append(';');enc(b,list.get(i));}return b.toString();}
        public boolean decode(String s){
            try{String[] p=s.split("\\|",-1);if(p.length!=3||!p[0].equals("1"))return false;
                java.util.List<Result> l=new java.util.ArrayList<Result>();if(p[2].length()>0)for(String x:p[2].split(";"))l.add(dec(x));
                list.clear();for(Result r:l)add(r);pinned=Long.parseLong(p[1]);version++;return true;}catch(RuntimeException e){return false;}
        }
    }
    private static void enc(StringBuilder b,Result r){
        b.append(r.wall).append(',').append(r.gear).append(',').append(r.lo).append(',').append(r.n).append(',').append(f(r.amb)).append(',').append(f(r.iat)).append(',').append(f(r.grade*100))
         .append(',').append(Math.round(r.rpm0)).append(',').append(Math.round(r.rpm1));
        for(int j=0;j<r.n;j++)b.append(',').append(f(r.a[j])).append(',').append(Math.round(r.b[j])).append(',').append(f(r.ecu[j]));
    }
    private static String f(float x){return Float.isNaN(x)?"n":String.valueOf(Math.round(x*100)/100f);}
    private static float pf(String s){return s.equals("n")?Float.NaN:Float.parseFloat(s);}
    private static Result dec(String s){
        String[] q=s.split(",");Result r=new Result();r.wall=Long.parseLong(q[0]);r.gear=Integer.parseInt(q[1]);r.lo=Integer.parseInt(q[2]);r.n=Integer.parseInt(q[3]);
        if(r.lo<0||r.n<1||r.lo+r.n>PowerCurve.N||q.length!=9+3*r.n)throw new IllegalArgumentException(s);
        r.amb=pf(q[4]);r.iat=pf(q[5]);r.grade=pf(q[6])/100;r.rpm0=Float.parseFloat(q[7]);r.rpm1=Float.parseFloat(q[8]);
        r.a=new float[r.n];r.b=new float[r.n];r.ecu=new float[r.n];
        for(int j=0;j<r.n;j++){r.a[j]=pf(q[9+3*j]);r.b[j]=pf(q[10+3*j]);r.ecu[j]=pf(q[11+3*j]);}
        r.ok=true;return r;
    }
    /** The one list of the car (VehicleDash saves it, the 휠 다이노 tab draws it). */
    private static final Saved SHARED=new Saved();
    public static Saved saved(){return Example.on()?NONE:SHARED;}
    private static final Saved NONE=new Saved();
    /** The last pull that did not count: its reason and when (the tab shows it for a while). */
    public static volatile String lastWhy="";public static volatile long lastWhyAt;
    /** Run after the 휠 다이노 tab changed the kept list (its [기준으로]): the car saves it, the phone sends the 기준 to the car. */
    public static volatile Runnable changed;
    /** A pull is being recorded now (the tab's dot). */
    public static volatile boolean pulling;
}
