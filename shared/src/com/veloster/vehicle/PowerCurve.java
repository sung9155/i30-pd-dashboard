package com.veloster.vehicle;

/**
 * 출력·토크 screen data (no Android, host-tested): the engine's torque and power per rpm as this car makes them, learned while
 * driving, and the full-throttle runs.
 *
 * Learned curve: bins of 100 rpm (LO..LO+N*STEP); each keeps the highest torque / power seen while the engine was asked for
 * (nearly) all it has (pedal at least PEDAL_MIN % and TQI at least LOAD_MIN %: not a shift's torque cut). A bin is only as good as the best pull through it, so the curve climbs
 * to the true one the more hard pulls the car gets and never falls (a reset button clears it, see reset()). Raw units (N·m, PS).
 *
 * Runs: start when the pedal has been over RUN_ON % for ON_MS, end when it is under RUN_OFF % for OFF_MS (a DCT shift lifts for less) or after GAP_MS without a
 * sample; keeps the last run and the best one (highest power). 0-100 is DriveStats' (launch()), for a run that began with a
 * launch from a standstill; 60-120 is DriveStats' too (rolling()), for one that started inside the run.
 * ponytail: a run keeps at most MAXPTS samples (the last ones past that are dropped: 600 is 20 s at 30 Hz).
 */
public final class PowerCurve {
    public static final int LO=1000,STEP=100,N=70;                 // 1000 .. 8000 rpm
    public static final float PEDAL_MIN=80,LOAD_MIN=65,RUN_ON=80,RUN_OFF=40;   // pedal %, TQI %: TQI tops out at 89 % in our 12-01 pulls (18 frames at 85+, none at 90), so the pedal is the demand
    public static final long ON_MS=300,GAP_MS=1500,OFF_MS=1200;
    static final int MAXPTS=600;

    /** The one curve of the app: the dashboard's screen, the race page's line and the floating window all read it, and either learns into it. */
    private static final PowerCurve SHARED=new PowerCurve();
    public static PowerCurve shared(){return Example.on()?Example.curve():SHARED;}
    public final float[] tq=new float[N],ps=new float[N];          // best per bin, 0 = never seen
    public int version,bestVersion;   // bestVersion: the best run changed (what PowerStore saves)                                            // counts changes of the curve (the drawn copy is rebuilt on it)

    private static boolean hard(float rpm,float nm,float pedal,float load){return rpm>=LO&&rpm<LO+N*STEP&&!Float.isNaN(nm)&&pedal>=PEDAL_MIN&&load>=LOAD_MIN;}   // pedal down, engine delivering (a shift cut reads low); NaN fails
    /** One sample with no hold (the host tests' bins): rpm, torque N·m, power PS (NaN allowed), TQI % (engine load). */
    public void learn(float rpm,float nm,float psv,float pedal,float load){
        if(!hard(rpm,nm,pedal,load))return;
        count(rpm);keep(rpm,nm,rpm,psv);
    }
    private final Telemetry.Peak tqHold=new Telemetry.Peak(),psHold=new Telemetry.Peak();
    /** One sample at time now (PowerCluster.learn, every powerTick): a bin keeps a value only once it held for Telemetry.Peak.HOLD_MS
     *  (the lowest of the last 0.3 s, at its own rpm), the filter of MAX 이번 주행: a one-sample spike never becomes the curve's
     *  peak (owner 12-18 all_dup 9A). The curve's shape is the same samples, so it looks as before. */
    public void learn(long now,float rpm,float nm,float psv,float pedal,float load){
        boolean ok=hard(rpm,nm,pedal,load);
        tqHold.feed(ok?nm:Float.NaN,rpm,now);psHold.feed(ok?psv:Float.NaN,rpm,now);
        if(!ok)return;
        count(rpm);keep(tqHold.heldR,tqHold.heldV,psHold.heldR,psHold.heldV);
    }
    private void count(float rpm){int i=binOf(rpm);if(cnt[i]<255){cnt[i]++;if(cnt[i]<=CONF_N&&cnt[i]%(CONF_N/4)==0)confVersion++;}}
    private void keep(float tr,float nm,float pr,float psv){
        boolean ch=false;int i=binOf(tr),j=binOf(pr);
        if(i>=0&&nm>tq[i]){tq[i]=nm;ch=true;}
        if(j>=0&&psv>ps[j]){ps[j]=psv;ch=true;}   // NaN compares false
        if(ch)version++;
    }
    /** 곡선·기록 지우기: the curve and every run. */
    public void reset(){java.util.Arrays.fill(tq,0);java.util.Arrays.fill(ps,0);java.util.Arrays.fill(cnt,0);confVersion++;cur=last=best=null;onSince=lowSince=-1;version++;bestVersion++;}
    public int bins(){int n=0;for(int i=0;i<N;i++)if(tq[i]>0)n++;return n;}
    public static float rpmOf(int i){return LO+i*STEP+STEP/2f;}
    /** Smoothed copy (3 bins, empty bins skipped) of a curve; 0 where nothing is known within a bin of data. */
    public static float[] smooth(float[] a){
        float[] o=new float[N];
        for(int i=0;i<N;i++){if(a[i]<=0)continue;float s=0;int n=0;for(int k=i-1;k<=i+1;k++)if(k>=0&&k<N&&a[k]>0){s+=a[k];n++;}o[i]=s/n;}
        return o;
    }
    /** Highest value of a curve and the rpm of its bin (rpm NaN when empty). */
    public static float[] peak(float[] a){float b=0;int at=-1;for(int i=0;i<Math.min(N,a.length);i++)if(a[i]>b){b=a[i];at=i;}return new float[]{b,at<0?Float.NaN:rpmOf(at)};}
    /** Value of a curve at an rpm, interpolated between the two bin centres; NaN outside what is known (no bin within one step). */
    public static float at(float[] a,float rpm){
        float f=(rpm-LO)/STEP-.5f;int i=(int)Math.floor(f);float u=f-i;
        float x=i>=0&&i<N?a[i]:0,y=i+1>=0&&i+1<N?a[i+1]:0;
        if(x>0&&y>0)return x+(y-x)*u;
        if(x>0&&u<.5f)return x;if(y>0&&u>=.5f)return y;
        return Float.NaN;
    }
    /** The rpm span where a curve is at least frac of its peak, around the peak; {NaN,NaN} when empty. */
    public static float[] band(float[] a,float frac){
        float[] pk=peak(a);if(Float.isNaN(pk[1]))return new float[]{Float.NaN,Float.NaN};
        int c=(int)((pk[1]-LO)/STEP),l=c,h=c;float lim=pk[0]*frac;
        while(l>0&&a[l-1]>=lim)l--;while(h<N-1&&a[h+1]>=lim)h++;
        return new float[]{LO+l*STEP,LO+(h+1)*STEP};
    }

    // ---- RPM 바에 토크 농담: how sure each bin is, and the shade the bars take from it ----
    /** Full-load samples (learn() accepts one each 25 ms tick) for a bin to count as learned: about three pulls through its
     *  100 rpm. Partial-load samples are not counted: the torque signal is (TQI_ACOR - TQFR) % x the ECU's standard torque, so
     *  torque / TQI is that one constant at every rpm and says nothing about the curve. */
    public static final int CONF_N=20;
    /** The bars stay as they were until this share of 2000 rpm .. (redline - 500) is learned. */
    public static final float SHOW_AT=.3f;
    /** Torque at or under LOW of the peak is the faintest shade, FAINT of the bar's own colour. */
    public static final float LOW=.5f,FAINT=.3f;
    public final int[] cnt=new int[N];
    /** Bumped when a bin's count reaches a quarter step of CONF_N (the shade can change). */
    public int confVersion;
    static int binOf(float rpm){return rpm>=LO&&rpm<LO+N*STEP?(int)((rpm-LO)/STEP):-1;}
    /** Share (0..1) of the bins from 2000 rpm to 500 under the redline that have CONF_N samples. */
    public float learned(float redline){
        int a=(2000-LO)/STEP,b=Math.min(N,(int)((redline-500-LO)/STEP));if(b<=a)return 0;
        int n=0;for(int i=a;i<b;i++)if(cnt[i]>=CONF_N)n++;return n/(float)(b-a);
    }
    /** What the bars draw with: per bin, lit = how much of the bar's own colour a lit cell keeps (1 = as before, FAINT = the
     *  weakest torque), tint = how far an unlit cell leans toward that colour (0 = as before). Both follow the bin's sureness
     *  (count / CONF_N): a bin with few samples stays near the plain bar. shown is false (all 1 / 0) under SHOW_AT. */
    public static final class Shade {
        public final float[] lit=new float[N],tint=new float[N];public boolean shown;public int pct;
        public float lit(float rpm){int i=binOf(rpm);return i<0?1:lit[i];}
        public float tint(float rpm){int i=binOf(rpm);return i<0?0:tint[i];}
        /** Its values, the same number in every run. */
        int key(){return (java.util.Arrays.hashCode(lit)*31+java.util.Arrays.hashCode(tint))*31+pct*2+(shown?1:0);}
        boolean same(Shade o){return o!=null&&o.shown==shown&&o.pct==pct&&java.util.Arrays.equals(o.lit,lit)&&java.util.Arrays.equals(o.tint,tint);}
    }
    private Shade shade;private int shV=Integer.MIN_VALUE,shC;private float shR;
    /** The shade for a redline. Worked out again only when the curve or a count step changed, and handed back as the same object
     *  unless a value moved by a 16th: screens rebuild their cached bars only when the object changes. */
    public synchronized Shade shade(float redline){
        if(shade!=null&&version==shV&&confVersion==shC&&redline==shR)return shade;
        shV=version;shC=confVersion;shR=redline;
        Shade s=new Shade();float l=learned(redline);s.pct=Math.round(l*100);s.shown=l>=SHOW_AT;
        float[] t=smooth(tq);float pk=peak(t)[0];
        for(int i=0;i<N;i++){
            if(!s.shown||t[i]<=0||pk<=0){s.lit[i]=1;s.tint[i]=0;continue;}
            float c=Math.min(1,cnt[i]/(float)CONF_N),k=Math.max(0,Math.min(1,(t[i]/pk-LOW)/(1-LOW)));
            s.lit[i]=q(1-c*(1-(FAINT+(1-FAINT)*k)));s.tint[i]=q(c*k);
        }
        if(!s.same(shade))shade=s;
        return shade;
    }
    private static float q(float x){return Math.round(x*16)/16f;}

    // ---- full-throttle runs ----
    public static final class Run {
        public final float[] rpm,nm,ps,kmh;final long[] ms;
        public Run(){this(MAXPTS);}
        private Run(int size){rpm=new float[size];nm=new float[size];ps=new float[size];kmh=new float[size];ms=new long[size];}
        public int n;public float peakPs,peakPsRpm,peakNm,peakNmRpm;
        public float t0100=Float.NaN,t60120=Float.NaN,startKmh=Float.NaN;
        private final Telemetry.Peak hp=new Telemetry.Peak(),hn=new Telemetry.Peak();
        /** Peaks are 0.3 s plateaus, as MAX 이번 주행 (owner 12-18 all_dup 9A). */
        public void add(long t,float r,float tqv,float psv,float v){
            if(n==0)startKmh=v;
            if(n<MAXPTS){rpm[n]=r;nm[n]=tqv;ps[n]=psv;kmh[n]=v;ms[n]=t;n++;}
            hp.feed(psv,r,t);hn.feed(tqv,r,t);
            if(hp.value>peakPs){peakPs=hp.value;peakPsRpm=hp.rpm;}
            if(hn.value>peakNm){peakNm=hn.value;peakNmRpm=hn.rpm;}
        }
        public float seconds(){return n<2?0:(ms[Math.min(n,MAXPTS)-1]-ms[0])/1000f;}
    }
    public Run cur,last,best;private long onSince=-1,lastAt,lowSince=-1;
    /** A launch that began this long before the run's first sample still belongs to it: the pedal is held ON_MS before a run
     *  starts, and a hard launch is past 5 km/h by then. */
    static final long LAUNCH_SLACK_MS=3000;
    /** 0-100 (owner 12-18: one calculation for 기록 · 드래그 · 풀가속): DriveStats' launch100 for its launch at `at`, taken by the run
     *  in progress when the launch began with it (LAUNCH_SLACK_MS before its first sample at most). VehicleDash.powerTick, after DriveStats. */
    public void launch(long at,float t0100){
        Run r=cur;if(r==null||r.n==0||Float.isNaN(t0100)||!Float.isNaN(r.t0100))return;
        if(at>=r.ms[0]-LAUNCH_SLACK_MS&&at<=r.ms[Math.min(r.n,MAXPTS)-1])r.t0100=t0100;
    }
    /** 60-120 the same way: DriveStats' run (RUNS[3]) that started at `at`, finished, taken by the run in progress it started in. */
    public void rolling(long at,float t60120){
        Run r=cur;if(r==null||r.n==0||Float.isNaN(t60120)||!Float.isNaN(r.t60120))return;
        if(at>=r.ms[0]&&at<=r.ms[Math.min(r.n,MAXPTS)-1])r.t60120=t60120;
    }
    public boolean recording(){return cur!=null;}

    /** Every frame. pedal = accelerator % (the demand), nm/psv raw (N·m, PS), kmh may be NaN. A pedal lift shorter than OFF_MS
     *  (a DCT shift) keeps the run going; those samples are not added. */
    public void frame(long now,float rpm,float nm,float psv,float pedal,float kmh){
        if(cur!=null&&now-lastAt>GAP_MS)finish();
        if(Float.isNaN(pedal)||Float.isNaN(rpm)||Float.isNaN(nm))return;
        lastAt=now;
        if(cur==null){
            if(pedal>=RUN_ON){if(onSince<0)onSince=now;if(now-onSince>=ON_MS){cur=new Run();lowSince=-1;}}else onSince=-1;
            if(cur==null)return;
        }
        if(pedal<RUN_OFF){if(lowSince<0)lowSince=now;if(now-lowSince>=OFF_MS)finish();return;}
        lowSince=-1;
        cur.add(now,rpm,nm,Float.isNaN(psv)?0:psv,kmh);
    }
    private void finish(){
        Run r=cur;cur=null;onSince=-1;lowSince=-1;
        if(r==null||r.n<10||r.seconds()<1.0f)return;   // a blip, not a pull
        last=r;if(best==null||r.peakPs>best.peakPs){best=r;bestVersion++;}
    }

    // ---- taps on the screen (here so the host tests reach them) ----
    public static final int TABS=5;
    static final float HEADER=52,STRIP_Y=4,STRIP_B=40,TAB_W=152,BODY_H=428;   // 5 tabs since 휠 다이노 (12-11)
    /** The tab a tap at x, y (screen coordinates, 800 wide, the 52 px header above the body) lands on, or -1 for none: the strip picks
     *  its own tab; anywhere else on the body the right half is the next tab and the left half the previous one, round the ends. */
    public static int tabAt(int view,float x,float y){
        float ty=y-HEADER;
        if(ty>=STRIP_Y&&ty<=STRIP_B){int i=(int)((x-16)/TAB_W);return x<16||i>=TABS?-1:i;}
        if(ty<0||ty>BODY_H)return -1;
        return (view+(x<400?TABS-1:1))%TABS;
    }
    /** Under the strip: where a long press asks to clear the curve (the strip and the header stay plain taps). */
    public static boolean onBody(float y){return y-HEADER>STRIP_B&&y-HEADER<=BODY_H;}

    // ---- saved form: one string for one preference key ----
    /** "2|tq|ps|best|cnt": tq and ps in tenths, comma separated, cnt the full-load samples per bin (RPM 바에 토크 농담; a "1|tq|ps|best"
     *  from before them reads with CONF_N / 2 for each bin that has a value); the best run keeps at most KEEP samples (rpm, N·m x10, PS x10, km/h x10, ms from the start). */
    public static final int KEEP=120;
    public String encode(){return copy().text();}
    /** The numbers encode() writes, copied: the text can be made on another thread while this curve goes on learning. */
    public synchronized Copy copy(){
        Copy k=new Copy();k.tq=tq.clone();k.ps=ps.clone();k.cnt=cnt.clone();Run r=best;if(r==null)return k;
        int n=Math.min(r.n,MAXPTS),step=(n+KEEP-1)/KEEP;Run o=k.best=new Run((n+step-1)/Math.max(1,step));
        o.peakPs=r.peakPs;o.peakPsRpm=r.peakPsRpm;o.peakNm=r.peakNm;o.peakNmRpm=r.peakNmRpm;o.t0100=r.t0100;o.t60120=r.t60120;o.startKmh=r.startKmh;
        for(int i=0;i<n;i+=step){int j=o.n++;o.rpm[j]=r.rpm[i];o.nm[j]=r.nm[i];o.ps[j]=r.ps[i];o.kmh[j]=r.kmh[i];o.ms[j]=r.ms[i];}
        return k;
    }
    public static final class Copy{private float[] tq,ps;private int[] cnt;private Run best;
      public String text(){
        StringBuilder b=new StringBuilder("2|");
        for(int i=0;i<N;i++){if(i>0)b.append(',');b.append(Math.round(tq[i]*10));}
        b.append('|');for(int i=0;i<N;i++){if(i>0)b.append(',');b.append(Math.round(ps[i]*10));}
        b.append('|');Run r=best;
        if(r!=null){int n=r.n;
            b.append(Math.round(r.peakPs*10)).append(',').append(Math.round(r.peakPsRpm)).append(',').append(Math.round(r.peakNm*10)).append(',').append(Math.round(r.peakNmRpm)).append(',')
             .append(Float.isNaN(r.t0100)?-1:Math.round(r.t0100*100)).append(',').append(Float.isNaN(r.t60120)?-1:Math.round(r.t60120*100)).append(',').append(Float.isNaN(r.startKmh)?-1:Math.round(r.startKmh*10));
            for(int i=0;i<n;i++)b.append(';').append(Math.round(r.rpm[i])).append(',').append(Math.round(r.nm[i]*10)).append(',').append(Math.round(r.ps[i]*10)).append(',').append(Float.isNaN(r.kmh[i])?-1:Math.round(r.kmh[i]*10)).append(',').append(r.ms[i]-r.ms[0]);}
        b.append('|');for(int i=0;i<N;i++){if(i>0)b.append(',');b.append(cnt[i]);}
        return b.toString();
      }
    }
    /** Reads encode()'s string; false (and nothing changed) when it is not one. */
    public synchronized boolean decode(String s){
        try{
            String[] p=s.split("\\|",-1);boolean v2=p.length==5&&p[0].equals("2");if(!v2&&(p.length!=4||!p[0].equals("1")))return false;
            String[] a=p[1].split(","),c=p[2].split(",");if(a.length!=N||c.length!=N)return false;
            float[] t=new float[N],w=new float[N];for(int i=0;i<N;i++){t[i]=Integer.parseInt(a[i])/10f;w[i]=Integer.parseInt(c[i])/10f;if(t[i]<0||t[i]>2000||w[i]<0||w[i]>1000)return false;}
            Run r=null;
            if(p[3].length()>0){String[] q=p[3].split(";");String[] h=q[0].split(",");if(h.length!=7||q.length<2||q.length-1>MAXPTS)return false;
                r=new Run();r.peakPs=Integer.parseInt(h[0])/10f;r.peakPsRpm=Integer.parseInt(h[1]);r.peakNm=Integer.parseInt(h[2])/10f;r.peakNmRpm=Integer.parseInt(h[3]);
                int t1=Integer.parseInt(h[4]),t2=Integer.parseInt(h[5]),sk=Integer.parseInt(h[6]);r.t0100=t1<0?Float.NaN:t1/100f;r.t60120=t2<0?Float.NaN:t2/100f;r.startKmh=sk<0?Float.NaN:sk/10f;
                for(int i=1;i<q.length;i++){String[] f=q[i].split(",");if(f.length!=5)return false;int k=i-1;
                    r.rpm[k]=Integer.parseInt(f[0]);r.nm[k]=Integer.parseInt(f[1])/10f;r.ps[k]=Integer.parseInt(f[2])/10f;int kk=Integer.parseInt(f[3]);r.kmh[k]=kk<0?Float.NaN:kk/10f;r.ms[k]=Long.parseLong(f[4]);}
                r.n=q.length-1;}
            int[] k=new int[N];
            if(v2){String[] q=p[4].split(",");if(q.length!=N)return false;for(int i=0;i<N;i++){k[i]=Integer.parseInt(q[i]);if(k[i]<0||k[i]>255)return false;}}
            else for(int i=0;i<N;i++)k[i]=t[i]>0?CONF_N/2:0;   // learned before the counts: half sure
            System.arraycopy(t,0,tq,0,N);System.arraycopy(w,0,ps,0,N);System.arraycopy(k,0,cnt,0,N);best=r;version++;bestVersion++;confVersion++;return true;
        }catch(RuntimeException e){return false;}
    }
}
