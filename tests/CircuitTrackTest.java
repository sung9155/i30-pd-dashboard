package com.veloster.vehicle;

/** Circuit laps are timed and saved to 기록실 from the GPS fixes alone (CircuitTrack, fed in Gps.fix): no CircuitCluster made,
 *  nothing drawn, as with another page, the settings or only the floating window up. Until 2026-12 the laps were fed from the
 *  screen's tick, so a lap driven while the dashboard did not draw was lost. */
public final class CircuitTrackTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    /** A fix at distance along the circuit's track (metres from its first point), as the GPS gives it. */
    static void fix(CircuitTrack s,double along,long t){
        double[] o=Circuits.start(s.circuit),p=s.trackPath.at(along);
        double lat=o[0]+p[1]/110540,lon=o[1]+p[0]/(111320*Math.cos(Math.toRadians(o[0])));
        GpsFix.set(lat,lon,3,Float.NaN,t);s.fix(lat,lon,t);
    }
    static CircuitTrack on(int c){GpsFix.at=0;CircuitTrack s=new CircuitTrack();s.choose(c,true);return s;}
    /** S1 · S2 · S3 (from upstream 61c961de, tests/CircuitSessionTest): 120 fixes a lap, one a second. */
    static void sectors(int c,boolean reverse){
        CircuitTrack s=on(c);int steps=120;double step=s.trackPath.length/steps*(reverse?-1:1);long t=10000;
        fix(s,-step/2,t);fix(s,step/2,t+=1000);
        check(s.lap.state()==CircuitLap.TIMING&&s.lap.reverse()==reverse,c+": lap 1 from the line, reverse "+reverse);
        int[] g="kic".equals(Circuits.id(c))?CircuitTrack.KIC_GATES:CircuitTrack.THIRDS;
        for(int n=1;n<=2;n++){
            for(int i=1;i<=steps;i++){fix(s,(i+.5)*step,t+=1000+(n-1)*10);
                if(i==70)check(s.lap.firstSplit()>0&&s.lap.secondSplit()<0&&s.sectorNow(0)>0&&s.sectorNow(1)<0,c+": S1 done at 70/120");}
            long[] k=s.lap.finishedSectors;
            check(s.lap.laps==n&&k[0]>0&&k[1]>0&&k[2]>0&&k[0]+k[1]+k[2]==s.lap.last,c+": sectors add up to the lap "+java.util.Arrays.toString(k)+" "+s.lap.last);
            if(n==1){check(Math.abs(k[0]-120000L*g[0]/100000.0)<40&&Math.abs(k[0]+k[1]-120000L*g[1]/100000.0)<40,c+": the lines at "+g[0]+", "+g[1]+": "+java.util.Arrays.toString(k));
                check(s.sectorBest[0]==k[0],"best after one lap = that lap");}
        }
        check(s.sectorBest[0]<s.lap.finishedSectors[0],"the slower second lap keeps the first's best S1");
        // GPS lost mid-lap: no fix for 6 s gives the lap up, back to the line, the finished laps kept; nothing interpolated over it
        long last=s.lap.last,best=s.lap.best;
        for(int i=1;i<=70;i++)fix(s,(i+.5)*step,t+=1000);
        fix(s,76.5*step,t+=6000);
        check(s.lap.state()==CircuitLap.WAIT&&s.lap.firstSplit()<0&&s.lost&&s.lap.last==last&&s.lap.best==best&&s.lap.laps==2,c+": outage gives the lap up");
        // through the line during an outage: the line is not guessed across the gap; the next real crossing starts a lap
        fix(s,steps*step-step/2,t+=1000);fix(s,step/2,t+=7000);fix(s,1.5*step,t+=1000);
        check(s.lap.state()==CircuitLap.WAIT&&s.lap.laps==2,c+": no crossing across a gap");
        for(int i=2;i<steps;i++)fix(s,(i+.5)*step,t+=1000);
        fix(s,steps*step+step/2,t+=1000);
        check(s.lap.state()==CircuitLap.TIMING&&!s.lost&&s.lap.laps==2,c+": a real crossing starts it again");
        // no fix at all for 5 s (the screen may be away): CarEngine's expire gives it up
        fix(s,steps*step+1.5*step,t+=1000);s.expire(t+4999);
        check(s.lap.state()==CircuitLap.TIMING,"4.999 s: still timing");
        s.expire(t+5000);
        check(s.lap.state()==CircuitLap.WAIT&&s.lost,c+": expire after 5 s");
        s.choose(s.chosen,true);
        check(s.lap.laps==0&&s.lap.finishedSectors[0]<0&&!s.lost&&s.sectorBest[0]==LapLog.sector(s.log,reverse,0).s[0],"초기화 clears this session's sectors, the kept best stays (LapLog)");
    }
    /** CornerPeaks alone (upstream's cornerBounds): readings between fixes go to the corner they were in; gaps, a step back
     *  and a jump are not placed. */
    static void cornerBounds(){
        double[] o=Circuits.start(0);
        CornerPeaks g=new CornerPeaks("inje",new TrackPath(Circuits.outline(0,o[0],o[1])));
        g.fix(450,1000,false,false);
        g.sample(2f,1100);g.sample(.73f,1750);g.sample(Float.POSITIVE_INFINITY,1800);   // straight, inside C01, junk
        g.fix(500,2000,false,false);
        g.sample(-.98f,2180);g.sample(.25f,2200);g.fix(540,3000,false,false);
        g.sample(.83f,3900);g.fix(610,4000,false,false);   // the next bend, in the same fix interval
        check(g.now(0)==98&&g.now(1)==83&&g.latest()==1&&g.number(1)==2,"C01 98, C02 83: "+g.now(0)+" "+g.now(1));
        g.sample(1.21f,4300);g.fix(620,7100,false,false);   // a gap
        g.sample(1.31f,7400);g.fix(600,8100,false,false);   // backwards
        g.sample(1.41f,8200);g.fix(1000,9100,false,false);  // a jump
        check(g.now(1)==83&&g.now(2)==-1,"bad stretches not placed: "+g.now(2));
        g.interrupt();g.sample(1.61f,9400);g.fix(500,11000,false,false);
        check(g.now(0)==-1&&g.latest()==-1,"interrupt drops this lap's peaks");
    }
    /** Three laps at 25 m a fix with a G peak in the middle of each corner: this lap's and the last lap's peaks. */
    static void corners(int c){
        CircuitTrack s=on(c);double len=s.trackPath.length;int[] e=CornerPeaks.windows(Circuits.id(c));
        int[] peaks=new int[e.length/2],prev=peaks.clone();java.util.Arrays.fill(prev,-1);
        double step=len/Math.ceil(len/25);int steps=(int)Math.round(len/step);long t=10000;
        fix(s,-step/2,t);fix(s,step/2,t+=1000);
        for(int lap=1;lap<=3;lap++){
            java.util.Arrays.fill(peaks,-1);
            for(int n=0;n<steps;n++){
                for(int i=0;i<peaks.length;i++){double f=(e[i*2]+e[i*2+1])/2.0/step-n-.5;if(f<0||f>=1)continue;
                    int gg=75+i+lap*5;long at=t+Math.round(1000*f);s.lateral(-gg/100f,at);s.lateral(Float.NaN,at);s.lateral(.1f,at);peaks[i]=gg;}
                if(n==steps-1)for(int i=0;i<peaks.length;i++)check(s.corners.now(i)==peaks[i]&&s.corners.before(i)==prev[i],c+" lap "+lap+" C"+(i+1)+": "+s.corners.now(i)+" / "+s.corners.before(i));
                fix(s,(n+1.5)*step,t+=1000);
            }
            prev=peaks.clone();
        }
        check(s.lap.laps==3,"three laps: "+s.lap.laps);
        s.expire(t+5000);check(s.corners.latest()==-1&&s.corners.before(0)==prev[0],"an outage drops this lap's peaks, keeps the last lap's");
    }
    public static void main(String[] args)throws Exception{
        final java.util.HashMap<String,String> saved=new java.util.HashMap<String,String>();
        Records.store(new Records.Store(){public String get(String k){return saved.get(k);}public void put(String k,String l){saved.put(k,l);}public void clear(){saved.clear();}});
        int ci=0;String key=Records.lapKey(Circuits.name(ci));
        CircuitTrack run=CircuitTrack.NOW;
        // the circuit's own track at ~120 km/h, one fix a second: a lap and a half from just before the line
        int n=Circuits.points(ci);double t=0,next=0;double[] at=Circuits.point(ci,n-3);
        run.fix(at[0],at[1],0);
        check(run.circuit==ci,"자동 picks the circuit the car is at");
        for(int lap=0;lap<3;lap++)for(int i=0;i<n;i++){
            if(lap==2&&i>n*0.45)break;
            double[] a=Circuits.point(ci,i),b=Circuits.point(ci,(i+1)%n);
            double kx=111320*Math.cos(Math.toRadians(a[0])),len=Math.hypot((b[1]-a[1])*kx,(b[0]-a[0])*110540),v=lap==1?33.3*1.03:33.3;
            for(double d=next;d<len;d+=v){double f=d/len;t+=1000;run.speed(lap==1?123:120);run.fix(a[0]+f*(b[0]-a[0]),a[1]+f*(b[1]-a[1]),(long)t);next=d+v-len;}
            if(next<0)next=0;
        }
        check(run.lap.laps==2,"two laps timed: "+run.lap.laps);
        String[] e=Records.entries(key);
        check(e.length==2,"both laps in 기록실 without a screen: "+saved);
        check(Records.value(e[0])<Records.value(e[1])&&Math.abs(Records.value(e[0])*1000-run.lap.best)<1,"best first, the lap's own time");
        check(run.lastVmax==123f,"top speed of the last lap: "+run.lastVmax);
        // 초기화 (or a pick from the list) starts over on the same circuit, from the last fix; the saved laps stay
        run.choose(run.chosen,true);
        check(run.lap.laps==0&&run.circuit==ci&&Records.entries(key).length==2,"reset: laps over, records kept");
        // the screen only shows: no Records.add or feeding of its own; the fix path feeds CircuitTrack
        String cl=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("shared/src/com/veloster/vehicle/CircuitCluster.java")),"UTF-8");
        check(!cl.contains("Records.add")&&!cl.contains("lap.fix("),"CircuitCluster does not time or save laps");
        String gps=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("shared/src/com/veloster/vehicle/Gps.java")),"UTF-8");
        check(gps.contains("CircuitTrack.NOW.fix(GpsFix.lat,GpsFix.lon,GpsFix.at)"),"each GPS fix times the laps");
        String fl=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("apps/dashboard/src/com/veloster/dashboard/FloatService.java")),"UTF-8");
        check(fl.contains("VehicleDataClient.hold(FloatService.this,FloatService.class,true)")&&fl.contains("VehicleDash.recordsAttach(this)"),"the floating window holds the car data (GPS with it) and 기록실");
        String vd=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("shared/src/com/veloster/vehicle/VehicleDash.java")),"UTF-8");
        check(vd.contains("Gps.hold(engineCtx,ENGINE,on)"),"GPS runs with the engine tick (데이터 엔진 2단계)");
        String ce=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("shared/src/com/veloster/vehicle/CarEngine.java")),"UTF-8");
        check(ce.contains("CircuitTrack.NOW.expire(fx)")&&ce.contains("CircuitTrack.NOW.lateral(lg.value,fx-lg.age(now))"),"GPS outage and lateral G from the engine's main half, screen or not");
        for(int c=0;c<Circuits.count();c++)sectors(c,false);
        for(int c=0;c<Circuits.count();c++)if(!Circuits.directionKnown(c)){sectors(c,true);break;}
        cornerBounds();
        corners(0);
        System.out.println("PASS: CircuitTrackTest (laps, S1-S3 on "+Circuits.count()+" circuits, GPS outage, corner G)");
    }
}
