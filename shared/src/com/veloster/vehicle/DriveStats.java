package com.veloster.vehicle;

/** Session records computed from received samples only (no Android): acceleration runs, peaks, warm-up / turbo
 * cool-down advice and a short G trail. Fed once per drawn frame; every value is timed by its own sample time, so the
 * result does not depend on the frame rate. Reset when the app closes. */
public final class DriveStats {
    /** Acceleration runs in km/h: 0-100 from standstill, then rolling in-gear runs. 60-120 is also 출력·토크 풀가속's (owner
     *  12-18 all_dup 10A: one timing, on the shown speed, PowerCurve.rolling takes it); the 레이스 기록 row keeps the first three. */
    public static final float[][] RUNS={{0,100},{60,100},{80,120},{60,120}};
    public static final int TRAIL=24;
    static final float STOP_KMH=0.5f,WARM_C=70,HARD_BOOST=0.7f,HARD_RPM=4500;
    /** Turbo cool-down only after sustained hard use: HARD_SUM_MS of boost >= HARD_BOOST or rpm >= HARD_RPM within the
     *  HARD_WINDOW_MS before stopping. A city drive's short boost bursts (10/29 log: 7 s over 0.5 bar in 10 min, which
     *  showed COOL-DOWN at one of two stops) no longer count. */
    static final long RUN_LIMIT_MS=30000,COOLDOWN_MS=45000,HARD_WINDOW_MS=300000,HARD_SUM_MS=30000;

    // Runs: armed below the start speed, running after the upward crossing, finished at the end speed.
    public final float[] last=nan(RUNS.length),best=nan(RUNS.length);
    public final boolean[] running=new boolean[RUNS.length];
    public final long[] runStart=new long[RUNS.length],finishedAt=new long[RUNS.length];
    private final boolean[] armed=new boolean[RUNS.length];
    /** 100-0 braking: from the downward crossing of 100 km/h to a stop. Distance (m) and time (s), last and best this
     *  drive; NaN until one is done. A run that speeds up again, or takes longer than BRAKE_LIMIT_MS (under ~0.35 g on
     *  average), is not a braking test and counts nothing. */
    public float brakeLastM=Float.NaN,brakeLastS=Float.NaN,brakeBestM=Float.NaN;public boolean brakeRunning;public long brakeStart,brakeFinishedAt;
    /** 400 m from a standstill: time (s) and trap speed (km/h) at 400 m, last and best this drive. */
    public float quarterLastS=Float.NaN,quarterTrap=Float.NaN,quarterBestS=Float.NaN,quarterDist;public boolean quarterRunning;public long quarterStart,quarterFinishedAt;
    /** One launch from a standstill (owner 12-18: one calculation for 기록 · 드래그 · 출력·토크 풀가속): when it crossed STOP_KMH
     *  (= quarterStart; 0 none yet), and its 0-60, its 0-100 (= last[0] of the same launch), its 201 m time (s) and speed there
     *  (km/h). NaN until reached; a new launch sets them NaN. The 드래그 screen shows these, it does not time them itself. */
    public long launchAt;public float launch60=Float.NaN,launch100=Float.NaN,eighthS=Float.NaN,eighthTrap=Float.NaN;
    static final float BRAKE_FROM=100,QUARTER_M=400,EIGHTH_M=201;static final long BRAKE_LIMIT_MS=8000,QUARTER_LIMIT_MS=40000;
    private boolean brakeArmed,quarterArmed;private float brakeDist,brakeMin;
    // Peaks.
    public float maxG=Float.NaN,maxLat=Float.NaN,maxDecel=Float.NaN,maxBoost=Float.NaN,maxRpm=Float.NaN,maxSpeed=Float.NaN;
    /** G per direction (g, positive): accelerating, and lateral to each side (+lat = a left turn). Braking is maxDecel.
     *  The G 원 and 쇼 screens show these, they keep no peaks of their own (owner 12-18 all_dup 8A). */
    public float maxAcc=Float.NaN,maxLeft=Float.NaN,maxRight=Float.NaN;
    /** 7DCT clutch temperatures, hottest this session (the TCU is asked every 2 s, so a sample up to 5 s old counts). */
    public float maxClutchOdd=Float.NaN,maxClutchEven=Float.NaN;
    /** 부스트 screen (12-15): the rpm the highest boost came at, and the highest boost per RPM_BIN of rpm (NaN: none yet). */
    public float maxBoostRpm=Float.NaN;public final float[] boostByRpm=nan(32);static final float RPM_BIN=250;
    // Warm-up / cool-down.
    public boolean warmUp;private long lastHardAt=Long.MIN_VALUE/2,stoppedAt=-1,hardFrameAt=Long.MIN_VALUE;
    /** Hard-use time per frame (start ms, length ms), oldest first, kept for HARD_WINDOW_MS; and whether the current stop
     *  followed enough of it. */
    private final java.util.ArrayDeque<long[]> hard=new java.util.ArrayDeque<long[]>();private boolean coolNeeded;
    // G trail, oldest first when read through trailX/trailY(i).
    private final float[] tx=new float[TRAIL],ty=new float[TRAIL];private int tHead,tCount;
    private float prevSpeed=Float.NaN;private long prevSpeedAt=Long.MIN_VALUE,prevGAt=Long.MIN_VALUE;
    public long now;
    /** Last finished corner (|lateral G| >= CORNER_G for CORNER_MIN_MS, ended by CORNER_END_MS below it): its lowest
     * speed (km/h) and peak |lateral G|. Last finished pull (pedal >= PULL_THROTTLE): its peak boost (bar). NaN = none yet. */
    public float cornerMinSpeed=Float.NaN,cornerMaxLat=Float.NaN,pullMaxBoost=Float.NaN;
    static final float CORNER_G=0.25f,PULL_THROTTLE=70f;
    static final long CORNER_MIN_MS=1000,CORNER_END_MS=500,PULL_MIN_MS=500,PULL_END_MS=300;
    /** A hole longer than this (screen hidden, data dropout) drops the run in progress instead of counting as its time. */
    static final long GAP_MS=1000;
    private boolean inCorner,inPull;private long cornerAbove,cornerBelow,pullAbove,pullBelow,latAt=Long.MIN_VALUE,pedalAt=Long.MIN_VALUE;
    private float runMin,runLat,runBoost;

    /** The numbers the phone shows as the car's (CarSums, owner 12-18 all_dup 3A), in a fixed order; take() reads them back. The
     *  runs in progress (MEASURING) stay the phone's own: only finished values and peaks are here. */
    public float[] numbers(){
        float[] a={maxG,maxLat,maxDecel,maxAcc,maxLeft,maxRight,maxBoost,maxRpm,maxSpeed,maxBoostRpm,maxClutchOdd,maxClutchEven,
            brakeLastM,brakeLastS,brakeBestM,quarterLastS,quarterTrap,quarterBestS,launch60,launch100,eighthS,eighthTrap,cornerMinSpeed,cornerMaxLat,pullMaxBoost};
        float[] o=java.util.Arrays.copyOf(a,a.length+2*RUNS.length);System.arraycopy(last,0,o,a.length,RUNS.length);System.arraycopy(best,0,o,a.length+RUNS.length,RUNS.length);
        return o;
    }
    public static final int NUMBERS=25+2*RUNS.length;
    /** numbers() of the car: false (nothing changed) when it is not that many. */
    public boolean take(float[] a){
        if(a==null||a.length!=NUMBERS)return false;int i=0;
        maxG=a[i++];maxLat=a[i++];maxDecel=a[i++];maxAcc=a[i++];maxLeft=a[i++];maxRight=a[i++];maxBoost=a[i++];maxRpm=a[i++];maxSpeed=a[i++];maxBoostRpm=a[i++];maxClutchOdd=a[i++];maxClutchEven=a[i++];
        brakeLastM=a[i++];brakeLastS=a[i++];brakeBestM=a[i++];quarterLastS=a[i++];quarterTrap=a[i++];quarterBestS=a[i++];launch60=a[i++];launch100=a[i++];eighthS=a[i++];eighthTrap=a[i++];cornerMinSpeed=a[i++];cornerMaxLat=a[i++];pullMaxBoost=a[i++];
        System.arraycopy(a,i,last,0,RUNS.length);System.arraycopy(a,i+RUNS.length,best,0,RUNS.length);
        return true;
    }

    /** How many runs were finished: a new one is kept at once (PeakStore). */
    volatile int done;
    private long seenAt=Long.MIN_VALUE;   // the last reading: over Peaks.IDLE_MS without one is a new drive, as for Peaks
    /** The app started again on the same drive (PeakStore): a numbers() last read at `at`, under what came in since: the higher
     *  peak and the quicker best stay, the last run is the newer one's. */
    synchronized void goOn(float[] kept,long at){
        if(kept==null||kept.length!=NUMBERS)return;
        float[] a=numbers();
        for(int i=0;i<NUMBERS;i++){float k=kept[i];if(i==MAX_BOOST_RPM||Float.isNaN(k))continue;
            boolean low=i==BRAKE_BEST||i==QUARTER_BEST||i>=NUMBERS-RUNS.length,high=i<BRAKE_LAST;
            if(Float.isNaN(a[i])||high&&k>a[i]||low&&k<a[i]){a[i]=k;if(i==MAX_BOOST)a[MAX_BOOST_RPM]=kept[MAX_BOOST_RPM];}}
        take(a);if(seenAt==Long.MIN_VALUE)seenAt=at;
    }
    private static final int MAX_BOOST=6,MAX_BOOST_RPM=9,BRAKE_LAST=12,BRAKE_BEST=14,QUARTER_BEST=17;   // places in numbers()
    private static float[] nan(int n){float[] a=new float[n];for(int i=0;i<n;i++)a[i]=Float.NaN;return a;}
    private static float max(float a,float b){return Float.isNaN(a)?b:Float.isNaN(b)?a:Math.max(a,b);}

    /** 6MT shift measurements for the 수동 screen, and the gear ratios learned for gearboxes without a table (7DCT, diesel). */
    public final ShiftCoach coach=new ShiftCoach();public final GearRatios ratios=new GearRatios();
    /** A petrol 7DCT (set by PitRenderer from the profile): shifts are measured from the gear value, the CLUTCH bit there means P/N. */
    public boolean dct;
    /** A torque converter (CarEngine, from the profile): its gear ratios are learned locked only. */
    public boolean at;
    public synchronized void update(Telemetry.Sample[] s,long now){
        update(now,f(s,7,now)*Telemetry.speedScale,at(s,7,now),f(s,0,now),f(s,Telemetry.BOOST,now),f(s,11,now),f(s,12,now),at(s,12,now),f(s,2,now),f(s,9,now));
        if(ColdRpm.on)warmUp=ColdRpm.warming(s);   // one warm-up judgement: the cold limit's (oil first, to 80 °C); coolant under 70 only with it off
        Telemetry.Sample cl=s[Telemetry.CLUTCH];float gear=s[8].valid?s[8].value:Float.NaN;boolean in=cl.valid&&cl.value>0;
        if(dct)coach.updateAuto(now,f(s,0,now),f(s,7,now),gear,f(s,12,now),ratios);else coach.update(now,f(s,0,now),f(s,7,now),gear,in,f(s,10,now),f(s,9,now),f(s,12,now),ratios);
        if(at)ratios.updateAt(now,gear,f(s,0,now),f(s,7,now),at(s,0,now),at(s,7,now));else ratios.update(now,gear,f(s,0,now),f(s,7,now),in,at(s,0,now),at(s,7,now));
        for(int k=0;k<2;k++){Telemetry.Sample x=s[Telemetry.CLUTCH_ODD+k];if(!x.valid||x.age(now)>5000)continue;
            if(k==0)maxClutchOdd=max(maxClutchOdd,x.value);else maxClutchEven=max(maxClutchEven,x.value);}
    }
    private static float f(Telemetry.Sample[] s,int i,long now){return s[i].valid&&s[i].age(now)<=1000?s[i].value:Float.NaN;}
    private static long at(Telemetry.Sample[] s,int i,long now){return now-s[i].age(now);}

    /** NaN means not received; speedAt/gAt are the sample times. */
    public void update(long now,float speed,long speedAt,float rpm,float boost,float lat,float lon,long gAt,float coolant){
        update(now,speed,speedAt,rpm,boost,lat,lon,gAt,coolant,Float.NaN);
    }
    /** throttle is the accelerator pedal %; NaN (not received) never advances the pull timer. */
    public synchronized void update(long now,float speed,long speedAt,float rpm,float boost,float lat,float lon,long gAt,float coolant,float throttle){
        if(!(Float.isNaN(speed)&&Float.isNaN(rpm)&&Float.isNaN(coolant))){
            if(seenAt!=Long.MIN_VALUE&&Math.abs(now-seenAt)>Peaks.IDLE_MS){take(nan(NUMBERS));java.util.Arrays.fill(boostByRpm,Float.NaN);}
            seenAt=now;}
        corner(speed,lat,gAt);pull(boost,throttle,now);
        this.now=now;
        if(!Float.isNaN(boost)&&!Float.isNaN(rpm)){if(Float.isNaN(maxBoost)||boost>maxBoost)maxBoostRpm=rpm;
            int b=(int)(rpm/RPM_BIN);if(b>=0&&b<boostByRpm.length)boostByRpm[b]=max(boostByRpm[b],boost);}
        maxRpm=max(maxRpm,rpm);maxBoost=max(maxBoost,boost);maxSpeed=max(maxSpeed,speed);
        if(!Float.isNaN(lat))maxLat=max(maxLat,Math.abs(lat));
        if(!Float.isNaN(lon)&&lon<0)maxDecel=max(maxDecel,-lon);
        if(!Float.isNaN(lon)&&lon>0)maxAcc=max(maxAcc,lon);
        if(!Float.isNaN(lat)&&lat>0)maxLeft=max(maxLeft,lat);
        if(!Float.isNaN(lat)&&lat<0)maxRight=max(maxRight,-lat);
        warmUp=!Float.isNaN(coolant)&&coolant<WARM_C;
        long frame=hardFrameAt==Long.MIN_VALUE?0:Math.max(0,Math.min(GAP_MS,now-hardFrameAt));hardFrameAt=now;   // a hole counts nothing
        if((!Float.isNaN(boost)&&boost>=HARD_BOOST)||(!Float.isNaN(rpm)&&rpm>=HARD_RPM)){lastHardAt=now;if(frame>0)hard.addLast(new long[]{now,frame});}
        while(!hard.isEmpty()&&now-hard.peekFirst()[0]>HARD_WINDOW_MS)hard.removeFirst();
        for(int i=0;i<RUNS.length;i++)if(running[i]&&now-prevSpeedAt>GAP_MS)running[i]=false;   // speed stopped arriving
        if(now-prevSpeedAt>GAP_MS){brakeRunning=false;quarterRunning=false;}
        if(!Float.isNaN(speed)&&speedAt!=prevSpeedAt){
            if(!Float.isNaN(prevSpeed)&&speedAt-prevSpeedAt>GAP_MS){for(int i=0;i<RUNS.length;i++)running[i]=false;brakeRunning=quarterRunning=false;prevSpeed=Float.NaN;}   // no crossing inside a hole
            runs(speed,speedAt);brake(speed,speedAt);quarter(speed,speedAt);
            if(speed<STOP_KMH&&stoppedAt<0){stoppedAt=speedAt;long sum=0;for(long[] h:hard)sum+=h[1];coolNeeded=sum>=HARD_SUM_MS;}   // decided once, at the stop
            else if(speed>=STOP_KMH)stoppedAt=-1;
            prevSpeed=speed;prevSpeedAt=speedAt;}
        if(!Float.isNaN(lat)&&!Float.isNaN(lon)&&gAt!=prevGAt){
            maxG=max(maxG,(float)Math.sqrt(lat*lat+lon*lon));
            tx[tHead]=lat;ty[tHead]=lon;tHead=(tHead+1)%TRAIL;if(tCount<TRAIL)tCount++;
            prevGAt=gAt;
        }
    }
    /** A NaN lateral sample leaves the corner state alone, and the gap it spans is not counted on either side. */
    private void corner(float speed,float lat,long t){
        if(Float.isNaN(lat)){latAt=Long.MIN_VALUE;return;}
        if(t==latAt)return;
        long dt=latAt==Long.MIN_VALUE?0:t-latAt;latAt=t;
        if(dt>GAP_MS){inCorner=false;dt=0;}
        float a=Math.abs(lat);
        if(a>=CORNER_G){
            if(!inCorner){inCorner=true;cornerAbove=0;runMin=Float.NaN;runLat=a;}else cornerAbove+=dt;
            cornerBelow=0;runLat=Math.max(runLat,a);if(!Float.isNaN(speed))runMin=Float.isNaN(runMin)?speed:Math.min(runMin,speed);
        }else if(inCorner&&(cornerBelow+=dt)>=CORNER_END_MS){
            if(cornerAbove>=CORNER_MIN_MS){cornerMinSpeed=runMin;cornerMaxLat=runLat;}
            inCorner=false;
        }
    }
    private void pull(float boost,float throttle,long t){
        if(Float.isNaN(throttle)){pedalAt=Long.MIN_VALUE;return;}
        long dt=pedalAt==Long.MIN_VALUE?0:t-pedalAt;pedalAt=t;
        if(dt>GAP_MS){inPull=false;dt=0;}
        if(throttle>=PULL_THROTTLE){
            if(!inPull){inPull=true;pullAbove=0;runBoost=Float.NaN;}else pullAbove+=dt;
            pullBelow=0;runBoost=max(runBoost,boost);
        }else if(inPull&&(pullBelow+=dt)>=PULL_END_MS){
            if(pullAbove>=PULL_MIN_MS&&!Float.isNaN(runBoost))pullMaxBoost=runBoost;   // a pedal blip is not a pull
            inPull=false;
        }
    }
    private void runs(float speed,long t){
        for(int i=0;i<RUNS.length;i++){
            float from=RUNS[i][0]==0?STOP_KMH:RUNS[i][0],to=RUNS[i][1];
            if(running[i]){
                if(speed<from||t-runStart[i]>RUN_LIMIT_MS)running[i]=false;   // backed off or gave up
                else if(speed>=to){
                    long end=cross(prevSpeed,prevSpeedAt,speed,t,to);
                    last[i]=(end-runStart[i])/1000f;if(Float.isNaN(best[i])||last[i]<best[i])best[i]=last[i];
                    running[i]=false;finishedAt[i]=end;Records.add(Records.runKey(i),last[i]);done++;   // 기록실
                    if(i==0&&runStart[0]==launchAt)launch100=last[0];
                }
            }else if(armed[i]&&speed>=from&&!Float.isNaN(prevSpeed)&&prevSpeed<from){
                running[i]=true;runStart[i]=cross(prevSpeed,prevSpeedAt,speed,t,from);
            }
            armed[i]=RUNS[i][0]==0?speed<STOP_KMH||(armed[i]&&speed<from):speed<from;
        }
    }
    /** Metres covered between two speed samples (km/h, linear in between). */
    private static float metres(float v0,long t0,float v1,long t1){return (v0+v1)/2/3.6f*(t1-t0)/1000f;}
    private void brake(float speed,long t){
        if(brakeRunning){
            if(speed>brakeMin+1||t-brakeStart>BRAKE_LIMIT_MS){brakeRunning=false;return;}   // sped up again, or a gentle slow-down
            brakeMin=Math.min(brakeMin,speed);
            if(speed<STOP_KMH){
                long end=cross(prevSpeed,prevSpeedAt,speed,t,STOP_KMH);
                brakeDist+=metres(prevSpeed,prevSpeedAt,STOP_KMH,end);
                brakeLastM=brakeDist;brakeLastS=(end-brakeStart)/1000f;brakeFinishedAt=end;brakeRunning=false;
                if(Float.isNaN(brakeBestM)||brakeLastM<brakeBestM)brakeBestM=brakeLastM;
                Records.add(Records.BRAKE,brakeLastM);Records.add(Records.BRAKE_TIME,brakeLastS);done++;
            }else brakeDist+=metres(prevSpeed,prevSpeedAt,speed,t);
        }else if(brakeArmed&&!Float.isNaN(prevSpeed)&&prevSpeed>=BRAKE_FROM&&speed<BRAKE_FROM){
            brakeRunning=true;brakeStart=cross(prevSpeed,prevSpeedAt,speed,t,BRAKE_FROM);brakeMin=speed;
            brakeDist=metres(BRAKE_FROM,brakeStart,speed,t);
        }
        brakeArmed=speed>=BRAKE_FROM;
    }
    private void quarter(float speed,long t){
        if(quarterRunning){
            if(speed<STOP_KMH||t-quarterStart>QUARTER_LIMIT_MS){quarterRunning=false;return;}   // stopped again, or gave up
            float d=metres(prevSpeed,prevSpeedAt,speed,t);
            if(Float.isNaN(launch60)&&prevSpeed<60&&speed>=60)launch60=(cross(prevSpeed,prevSpeedAt,speed,t,60)-quarterStart)/1000f;
            if(Float.isNaN(eighthS)&&quarterDist+d>=EIGHTH_M){   // 1/8 mile, placed like the 400 m below
                double f=(EIGHTH_M-quarterDist)/d;long end=prevSpeedAt+Math.round((t-prevSpeedAt)*f);
                eighthS=(end-quarterStart)/1000f;eighthTrap=(float)(prevSpeed+(speed-prevSpeed)*f);
                Records.add(Records.EIGHTH,eighthS);done++;
            }
            if(quarterDist+d>=QUARTER_M){   // the 400 m mark falls in this step: place it by the distance left
                double f=(QUARTER_M-quarterDist)/d;long end=prevSpeedAt+Math.round((t-prevSpeedAt)*f);
                quarterLastS=(end-quarterStart)/1000f;quarterTrap=(float)(prevSpeed+(speed-prevSpeed)*f);quarterFinishedAt=end;
                quarterDist=QUARTER_M;quarterRunning=false;
                if(Float.isNaN(quarterBestS)||quarterLastS<quarterBestS)quarterBestS=quarterLastS;
                Records.add(Records.QUARTER,quarterLastS);done++;
            }else quarterDist+=d;
        }else if(quarterArmed&&!Float.isNaN(prevSpeed)&&prevSpeed<STOP_KMH&&speed>=STOP_KMH){
            quarterRunning=true;quarterStart=cross(prevSpeed,prevSpeedAt,speed,t,STOP_KMH);quarterDist=metres(STOP_KMH,quarterStart,speed,t);
            launchAt=quarterStart;launch60=launch100=eighthS=eighthTrap=Float.NaN;
        }
        quarterArmed=speed<STOP_KMH;
    }
    /** Time where speed crossed v between two samples (linear). */
    private static long cross(float v0,long t0,float v1,long t1,float v){
        if(Float.isNaN(v0)||v1==v0)return t1;
        return t0+Math.round((t1-t0)*(double)Math.max(0,Math.min(1,(v-v0)/(v1-v0))));
    }
    /** Remaining turbo cool-down (ms) while parked after sustained hard use (HARD_SUM_MS in the HARD_WINDOW_MS before
     *  the stop); 0 = done, -1 = not needed. */
    public long coolDownLeft(){
        if(stoppedAt<0||!coolNeeded)return -1;
        return Math.max(0,COOLDOWN_MS-(now-Math.max(stoppedAt,lastHardAt)));
    }
    public int trailCount(){return tCount;}
    public float trailX(int i){return tx[(tHead-tCount+i+TRAIL)%TRAIL];}
    public float trailY(int i){return ty[(tHead-tCount+i+TRAIL)%TRAIL];}
    /** Top of a boost bar: 2.0 bar (owner 12-16: every boost scale -0.2 .. 2.0), widened in 0.5 bar steps once the highest boost seen goes past it. */
    public static float boostTop(float peak){return Float.isNaN(peak)?2f:Math.max(2f,(float)Math.ceil((peak+0.05f)*2)/2);}
    public float boostTop(){return boostTop(maxBoost);}
}
