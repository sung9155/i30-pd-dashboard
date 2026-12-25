package com.veloster.vehicle;

/**
 * The circuit laps as data, apart from any screen: which circuit (자동 or the driver's pick), the lap clock (CircuitLap) and the
 * top speeds, fed by every GPS fix (Gps.fix) and saved to 기록실 there. Until 2026-12 this lived in CircuitCluster and was fed
 * from its tick, which runs only while the dashboard draws: a lap driven with the floating window alone, or while the
 * dashboard stood still, was not kept. CircuitCluster now only shows NOW. UI thread only (fixes are handed to it), no Android.
 */
final class CircuitTrack {
    static final CircuitTrack NOW=new CircuitTrack();
    final CircuitLap lap=new CircuitLap();
    /** The circuit the car is at (-1: none), the one the driver fixed (-1: 자동), and the track in the lap's metres. */
    int circuit=-1,chosen=-1;
    float[] track;
    TrackPath trackPath;
    /** Counts atCircuit (a new circuit or 초기화), so a screen knows its stamped track is out of date. */
    int gen;
    /** The last fix's time on the fix clock and when it was taken (ms, nanoTime), to run the lap clock between fixes. */
    long fixT,fixNano;
    /** Top speed this lap and the last one (km/h), and the laps seen, to roll them over. */
    float vmax=Float.NaN,lastVmax=Float.NaN;
    private int lapsSeen;
    /** Metres from the car to each track at the last fix. */
    final double[] dist=new double[Circuits.count()];
    /** S1 · S2 · S3 (from upstream 61c961de): the lines on KIC's full course from the FIA 2013 Korean GP map (its two
     *  intermediate markers projected on this centreline, upstream docs/WEB_GAUGE_AUDIT_ko.md), elsewhere thirds of the lap. */
    static final int[] KIC_GATES={52600,79600},THIRDS={33333,66667};
    /** The best of each sector of the kept laps driven this way round (ms, -1: none); the laps' own sectors are in lap.finishedSectors. */
    final long[] sectorBest={-1,-1,-1};
    /** 코너별 최대 횡G this lap and the last (null off a circuit). */
    CornerPeaks corners;
    /** The laps kept for this circuit, newest first (LapLog, in 기록실's store): the best lap and sectors start from them. */
    java.util.ArrayList<LapLog.Lap> log=new java.util.ArrayList<LapLog.Lap>();
    private boolean seededReverse;
    /** A lap was given up for a GPS outage (shown until the line starts the next one). */
    boolean lost;

    /** No fix for GpsFix.STALE_MS: the lap being timed goes, the timing waits for the line again (CarEngine.onMain, which runs
     *  with or without a screen). now: the fix clock (System.nanoTime in ms). */
    void expire(long now){if(fixT>0&&now-fixT>=GpsFix.STALE_MS&&lap.state()==CircuitLap.TIMING)interrupt();}
    private void interrupt(){if(lap.state()==CircuitLap.TIMING)lost=true;lap.interrupt();vmax=Float.NaN;if(corners!=null)corners.interrupt();}
    /** A lateral G reading (g) at its time on the fix clock: kept for the corner it was in, placed at the next fix. */
    void lateral(float g,long at){if(corners!=null&&lap.state()==CircuitLap.TIMING)corners.sample(g,at);}

    void fix(double lat,double lon,long t){
        for(int i=0;i<dist.length;i++)dist[i]=Circuits.distanceFast(i,lat,lon);
        int c=chosen;
        if(c<0){c=Circuits.pick(lat,lon,circuit);if(c<0)c=nearest();}
        if(c!=circuit){circuit=c;atCircuit();}
        if(fixT>0&&(t<=fixT||t-fixT>=GpsFix.STALE_MS))interrupt();   // a gap: no line or sector guessed across it, timing or waiting
        boolean near=circuit>=0&&dist[circuit]<=Circuits.OFF_M;
        if(!near&&corners!=null)corners.interrupt();   // off the track: no corner to give a reading to
        lap.fix(lat,lon,t);fixT=t;fixNano=System.nanoTime()/1000000;
        if(lap.state()==CircuitLap.TIMING&&lap.reverse()!=seededReverse)seed(lap.reverse());   // the way round is known at the line
        if(lap.state()==CircuitLap.TIMING){lost=false;
            if(near)corners.fix(trackPath.along(lap.x(),lap.y()),t,lap.reverse(),lap.laps!=lapsSeen);}
        if(lap.laps!=lapsSeen){
            if(lap.laps>lapsSeen)for(int i=0;i<3;i++){long ms=lap.finishedSectors[i];if(ms>0&&(sectorBest[i]<0||ms<sectorBest[i]))sectorBest[i]=ms;}
            if(lap.laps>lapsSeen&&lap.last>0&&circuit>=0){Records.add(Records.lapKey(Circuits.name(circuit)),lap.last/1000f);keep();}   // 기록실
            lapsSeen=lap.laps;lastVmax=vmax;vmax=Float.NaN;}
    }
    /** The lap just finished into the kept ones, and its course when it is the best. */
    private void keep(){
        if(lap.last>LapLog.MAX_MS)return;
        LapLog.add(log,new LapLog.Lap(System.currentTimeMillis(),lap.last,lap.finishedSectors,vmax,lap.reverse()));
        String id=Circuits.id(circuit);Records.put(LapLog.key(id),LapLog.text(log));
        if(lap.last==lap.best&&lap.bestS()!=null)Records.put(LapLog.courseKey(id,lap.reverse()),LapLog.course(lap.bestS(),lap.bestT()));
    }
    /** The best lap, its course and the best sectors of the kept laps driven that way round. */
    private void seed(boolean reverse){
        seededReverse=reverse;LapLog.Lap b=LapLog.best(log,reverse);
        Object[] c=b==null?null:LapLog.course(Records.raw(LapLog.courseKey(Circuits.id(circuit),reverse)),trackPath.length,b.ms);
        lap.seed(b==null?-1:b.ms,c==null?null:(double[])c[0],c==null?null:(long[])c[1]);
        for(int k=0;k<3;k++){LapLog.Lap l=LapLog.sector(log,reverse,k);sectorBest[k]=l==null?-1:l.s[k];}
    }
    /** 기록 지우기: the kept laps are gone from the store, so from here too; the lap under way goes on. */
    void forget(){log.clear();if(circuit>=0)seed(lap.reverse());}
    /** A speed reading (km/h): the top speed of the lap being timed. */
    void speed(float v){if(lap.state()==CircuitLap.TIMING&&!Float.isNaN(v))vmax=Float.isNaN(vmax)?v:Math.max(vmax,v);}
    /** A new circuit (or none, or 초기화): the laps start over, on that circuit's line. */
    void atCircuit(){
        lap.reset();track=null;trackPath=null;corners=null;fixT=0;gen++;vmax=lastVmax=Float.NaN;lapsSeen=0;lost=false;
        java.util.Arrays.fill(sectorBest,-1);log.clear();
        if(circuit<0)return;
        double[] s=Circuits.start(circuit);
        track=Circuits.outline(circuit,s[0],s[1]);trackPath=new TrackPath(track);
        lap.track(s[0],s[1],trackPath,Circuits.directionKnown(circuit));
        int[] g="kic".equals(Circuits.id(circuit))?KIC_GATES:THIRDS;lap.gates(g[0],g[1]);
        corners=new CornerPeaks(Circuits.id(circuit),trackPath);
        kept();
    }
    /** 기록실's store came after the circuit (a fix before the dashboard was built): its laps now, before the next one is kept. */
    void stored(){if(circuit>=0&&lap.laps==0)kept();}
    private void kept(){
        log=LapLog.parse(Records.raw(LapLog.key(Circuits.id(circuit))));
        seed(!Circuits.directionKnown(circuit)&&!log.isEmpty()&&log.get(0).reverse);   // the last way round, until the line tells
    }
    /** The list's pick (-1: 자동) or 초기화 (pick = chosen): start over and take the last fix again. */
    void choose(int pick,boolean reset){
        chosen=pick;
        int c=chosen>=0?chosen:circuit;
        if(chosen<0&&GpsFix.any()){c=Circuits.pick(GpsFix.lat,GpsFix.lon,-1);if(c<0)c=nearest();}
        if(reset||c!=circuit||chosen>=0){circuit=c;atCircuit();if(GpsFix.any())fix(GpsFix.lat,GpsFix.lon,GpsFix.at);}
    }
    int nearest(){int b=0;for(int i=1;i<dist.length;i++)if(dist[i]<dist[b])b=i;return b;}
    /** The lap clock now (ms), -1 when no lap is timed. */
    long current(){return lap.state()==CircuitLap.TIMING?fixT+(System.nanoTime()/1000000-fixNano)-lap.startAt:-1;}
    /** This lap's finished sectors so far (ms, -1: not yet or not measured). */
    long sectorNow(int i){long a=lap.firstSplit(),b=lap.secondSplit();
        if(lap.state()!=CircuitLap.TIMING)return -1;
        return i==0?a:i==1?(a>0&&b>a?b-a:-1):-1;}
}
