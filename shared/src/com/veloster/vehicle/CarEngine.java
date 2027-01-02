package com.veloster.vehicle;

/** 데이터 엔진 (docs ARCH_SPLIT): the one tick that takes the snapshot and judges from it — the shift cue, the downshift
 *  blips, 제로백·구간·기록실 (DriveStats), the 과속 차임 edge and the GPS speed calibration — whatever is on screen: the
 *  dashboard, 내 차 3D or only the floating window. Until 2026-12 this ran inside the dashboard's draw (nothing was recorded
 *  under 내 차 3D or with only the window up) and again in the window's own tick with its own edges and setting copies.
 *
 *  Two halves (4단계), each with one owning thread:
 *  - tick() on the "car-engine" thread (VehicleDash.engineTick): the snapshot of Telemetry (its lock, the 83 samples made) and
 *    the judging from it, published as one immutable CarState in the volatile `state`. Nothing else is touched there.
 *  - onMain() on the main thread, once per published state (VehicleDash.engineMain): everything with state that the screens
 *    also read or write — DriveStats, the speed calibration (Telemetry.speedScale), the sound edges and the chime, the circuit
 *    lap's top speed; VehicleDash adds the 택시·에코 totals, the floating window's peaks, 정비, 출력·토크 and the sounds.
 *  The screens read `state` (PitRenderer.draw, the floating window, the gauges) and copy its array before changing it (Glide).
 *  Pure Java: the host tests run both halves (CarEngineTest, InputLog.replay). */
public final class CarEngine {
    private CarEngine(){}
    public static final long TICK_MS=50;   // the car sends every 40-80 ms; the race screen and the floating window draw at 50 ms

    /** When the tick runs (2026-12-05): as the car's data arrives, not on a 50 ms timer. The head unit hands hscan on as one block
     *  of every signal about every 81 ms (740 a minute in the car log), so a 50 ms timer ticked 20 times a second for 12 new
     *  values and a value waited ~25 ms on average for the next tick. Now a decoded block asks for a tick (arrive), never two
     *  closer than MIN_GAP_MS (a block split over two socket reads asks twice: 1000-1190 ticks a minute on the car 2026-12-09,
     *  kept for the narrower gaps, owner 12-10), and without any block (no hscan: engine off,
     *  another car, the host) a fallback ticks every FALLBACK_MS, inside STALE_MS so the screens keep drawing the state.
     *  Pure Java and thread safe: arrive() on the hscan decoder thread, ticked() and the fallback on the engine thread. */
    public static final class Pace {
        public static final long MIN_GAP_MS=30,FALLBACK_MS=900;
        private long last=Long.MIN_VALUE/2;private boolean pending;
        /** A block arrived at now: the delay before the tick to post, or -1 when one is already on its way. */
        public synchronized long arrive(long now){if(pending)return -1;pending=true;return Math.max(0,last+MIN_GAP_MS-now);}
        /** A tick ran at now (whichever asked for it). */
        public synchronized void ticked(long now){pending=false;last=now;}
        /** The fallback's turn at now: whether it ticks (nothing ticked for FALLBACK_MS). */
        public synchronized boolean fallbackDue(long now){return now-last>=FALLBACK_MS;}
        /** How long the fallback waits from now for its next look. */
        public synchronized long fallbackDelay(long now){return Math.max(1,Math.min(FALLBACK_MS,last+FALLBACK_MS-now));}
    }

    /** One tick's snapshot and what was judged from it. Never changed once made; `samples` is read-only for everyone. */
    public static final class CarState {
        public final long at,seq;public final Telemetry.Sample[] samples;public final VehicleProfile profile;
        public final ShiftGuide.Cue cue;public final int downs,shiftTarget;public final boolean clutchIn;
        /** 냉간 RPM 한계 (ColdRpm): the rpm the gauges mark while the engine is cold, 0 = none. */
        public final int cold;
        /** '—' 이유 (why): 0, WHY_HSCAN or WHY_OBD. */
        public final int why;
        /** What a screen shows of this tick, hashed (values and flags, not their age): equal = the same picture (VehicleDash.sameFrame).
         *  seq goes up with every hscan block (~12 a second) whether a value moved or not. */
        public final long look;
        CarState(long at,long seq,Telemetry.Sample[] s,VehicleProfile p,int target){this(at,seq,s,p,target,ColdRpm.temp(s));}
        /** 스마트 크루즈 작동 · 차로 인식 (CruiseLane.cruise, lane), NONE = '—'; drawn through CruiseLane.marks. */
        public final int cruise,lane;
        /** 차로 보조 해제음: releases by the car so far (LaneOff.count). */
        public final int laneOffs;
        /** 풀림 표시 (LaneOff.left, lineAt): drawn through PitRenderer.laneLeft and laneSides. */
        public final boolean laneLeft;final long laneLine;
        CarState(long at,long seq,Telemetry.Sample[] s,VehicleProfile p,int target,float temp){this(at,seq,s,p,target,temp,CruiseLane.NONE,CruiseLane.NONE,0,false,LaneOff.NEVER);}
        CarState(long at,long seq,Telemetry.Sample[] s,VehicleProfile p,int target,float temp,int cruise,int lane,int laneOffs,boolean laneLeft,long laneLine){this.laneLeft=laneLeft;this.laneLine=laneLine;this.cruise=cruise;this.lane=lane;this.laneOffs=laneOffs;
            this.at=at;this.seq=seq;samples=s;profile=p;shiftTarget=ShiftGuide.target(target,p);
            cue=ShiftGuide.evaluate(s,shiftTarget,p,at);downs=RevMatch.downs(s,p);
            clutchIn=p.trans==VehicleProfile.Trans.MT&&s[Telemetry.CLUTCH].valid&&s[Telemetry.CLUTCH].value>0;
            cold=ColdRpm.limit(temp,p);why=why(s);
            long h=(cruise+1)*131L+(lane+1)*521L+(laneLeft?4099L:0)+laneLine*8209L+shiftTarget*31L+downs*7L+cold+(clutchIn?1:0)+why*3L+(cue==null?0:cue.leds*2L+(cue.shift?1:0))*11L+System.identityHashCode(p);
            for(Telemetry.Sample x:s)h=h*1000003L+(x==null?7:Float.floatToIntBits(x.value)*16L+(x.valid?1:0)+(x.changed?2:0)+(x.seen?4:0)+(x.stale?8:0));
            look=h;
        }
    }
    /** '—' 이유 (owner 12-19 C1): why values read '—', kept as lines in WhyLog (engineMain) for 설정 → 진단 → 연결 상태
     *  and sent to the phone ("why" on the state line, its 연결 · 주행 기록). Not in the header since owner 12-19 ("생각보다 자주 남"). WHY_HSCAN: the speed came since the ignition and has stopped
     *  (Telemetry.FAST_STALE_MS, hscan's 2.5 s: the speed and rpm read '—'); WHY_OBD: ObdLive's requests went unanswered
     *  (ObdSchedule.deadAt) and nothing came since. A car that never sent hscan (or the host) shows none. */
    /** WHY_LINK: the phone's own (the car link dropped), only in the phone's WhyLog. */
    public static final int WHY_HSCAN=1,WHY_OBD=2,WHY_LINK=3;
    public static final String[] WHY={"","hscan 끊김","OBD 응답 없음","연결 끊김"};
    static int why(Telemetry.Sample[] s){Telemetry.Sample v=s[7];boolean cut=v!=null&&v.seen&&v.stale;return cut&&!ObdOnly.on?WHY_HSCAN:cut||ObdSchedule.deadAt!=0?WHY_OBD:0;}
    /** The last published tick (null before the first). */
    public static volatile CarState state;
    private static long seq;   // engine thread
    private static final ColdRpm.Hold COLD=new ColdRpm.Hold();   // engine thread
    /** Ticks that threw (caught: the tick goes on, the screens keep the last state or read on their own), and the last one. */
    public static volatile int errors;public static volatile Throwable lastError;

    /** The judging alone, not published: the screens' own when no tick is fresh (host previews, the boot rush, a stopped engine). */
    public static CarState judge(Telemetry.Sample[] s,VehicleProfile p,int target,long now){return new CarState(now,0,s,p,target);}
    /** The engine thread's half. target: 설정 → RPM's shift point (0 = the profile's). Returns the published state, or on an
     *  error the last one (kept). */
    public static CarState tick(Telemetry data,long now,int target){
        try{data.dpfRegenJudged(dpf.state());data.grade();data.cruiseTick(now);CarSense.tick(data.hints(),stats.ratios,now);VehicleProfile.follow();Telemetry.Sample[] q=data.snapshot(now);CarState s=new CarState(now,seq+1,q,data.profile(),target,COLD.temp(ColdRpm.temp(q)),data.cruise(now),data.lane(now),data.laneOffs(),data.laneLeft(now),data.laneLine(now));seq=s.seq;state=s;CarOutlet.kick();return s;}
        catch(Throwable e){errors++;lastError=e;return state;}
    }
    /** How old the last tick may be and still be drawn. Until 2026-12-04 it was 200 ms: when the head unit stalls (system_server
     *  GC, the stock GPS time fixes) the engine thread starves too, and every frame then read and judged the car on the main
     *  thread, just when it had the least CPU. Now the last state is drawn up to 1 s; older (engine stopped) the screen reads. */
    public static final long STALE_MS=1000;
    /** A tick ran in the last STALE_MS: its snapshot and cue are what the screen draws. */
    public static boolean fresh(long now){CarState s=state;return s!=null&&s.seq>0&&now>=s.at&&now-s.at<=STALE_MS;}
    /** A frame that took this long means the device is stalled (the ANR of 2026-12-04: a 1.9 s frame, then the main
     *  thread stuck in eglSwapBuffers). */
    public static final float STALL_MS=300;
    /** The wait before the next frame: after a stalled frame at least as long as that frame took, so frames do not pile up
     *  behind a stalled compositor; otherwise `delay` as it was. */
    public static long afterFrame(long delay,float lastFrameMs){return lastFrameMs>STALL_MS?Math.max(delay,(long)lastFrameMs):delay;}

    // ---- the main thread's half (owner: main) ----
    /** The session's runs and records (the screens show them, 기록실 keeps them). */
    public static final DriveStats stats=new DriveStats();
    public static final SpeedChime chime=new SpeedChime();
    /** DPF 재생 알림: what it waits to ring is dpf.due(). */
    public static final DpfChime dpf=new DpfChime();
    /** 기어 음성: what it waits to say is gear.due(). */
    static final GearVoice gear=new GearVoice();
    public static final SpeedCal speedCal=new SpeedCal();public static volatile boolean speedCalOn;
    /** The sounds the last onMain decided: the shift beep's edge, the downshift sound (-1 none), the speed chime due. */
    public static boolean beep,chimeDue;public static int downSound=-1,downGear;
    private static long lastSeq;
    private static final ShiftGuide.Beep BEEP=new ShiftGuide.Beep();private static final RevMatch.Cue DOWN=new RevMatch.Cue();
    /** Once per published state (a state already seen does nothing and returns false). downScope / screen: the 맞춤 소리 화면
     *  scope against the screen shown; downSounds: the sound per gear (-1 off). */
    public static boolean onMain(CarState st,int downScope,int screen,int[] downSounds){
        if(st==null||st.seq==lastSeq)return false;lastSeq=st.seq;
        long now=st.at;Telemetry.Sample[] samples=st.samples;VehicleProfile profile=st.profile;
        Telemetry.Sample sp=samples[7];
        Telemetry.Sample yw=samples[Telemetry.YAW],bs=samples[Telemetry.BRAKE_SWITCH],bp=samples[10];
        speedCal.update(now,sp.valid&&sp.age(now)<=500?sp.value:Float.NaN,yw.valid?yw.value:Float.NaN,Telemetry.braking(bs.valid?bs.value:Float.NaN,bp.valid?bp.value:Float.NaN),
            GpsFix.seq,GpsFix.fresh()?GpsFix.speedKmh:Float.NaN,GpsFix.accuracy);
        float r=speedCal.ratio();Telemetry.speedScale=speedCalOn&&!Float.isNaN(r)?r:1;
        stats.dct=profile.trans==VehicleProfile.Trans.DCT&&profile.fuel==VehicleProfile.Fuel.PETROL;stats.at=profile.trans==VehicleProfile.Trans.AT;if(!ObdOnly.on)stats.update(samples,now);   // OBD로 읽기: a speed a second is too few to time a run or to learn a gear by
        // the downshift-sound screens keep the shift beep for the clutch out: a downshift blip often crosses the upshift target
        boolean scoped=SettingsLayout.downScreen(downScope,screen);
        beep=BEEP.fire(ShiftGuide.reached(samples,ShiftGuide.beepTarget(ShiftGuide.beepRpm,st.shiftTarget,profile),profile,now)&&!(scoped&&st.clutchIn),now);   // st.cue.shift, or at its own rpm (설정 → RPM); the lights keep the target
        int dn=DOWN.fire(scoped?st.downs:0,now);downGear=dn;downSound=dn>0?downSounds[dn-1]:-1;   // the blip landed on a gear's target
        CircuitTrack.NOW.speed(sp.valid?Telemetry.displayValue(7,sp.value):Float.NaN);   // a lap's top speed between fixes (the laps are timed in Gps.fix)
        {long fx=System.nanoTime()/1000000;Telemetry.Sample lg=samples[11];   // the fix clock: a lap given up after 5 s without GPS, a corner's lateral G
            CircuitTrack.NOW.expire(fx);if(lg.valid)CircuitTrack.NOW.lateral(lg.value,fx-lg.age(now));}
        chimeDue=chime.due(sp.valid?Telemetry.displayValue(7,sp.value):Float.NaN,now);   // rang() once it played
        {Telemetry.Sample g=samples[Telemetry.DPF_REGEN],r0=samples[0],so=samples[Telemetry.DPF_SOOT];
            dpf.feed(g.valid?g.value:Float.NaN,now-g.age(now),r0.valid?r0.value:Float.NaN,so.valid?so.value:Float.NaN,now,System.currentTimeMillis());}
        gear.feed(samples,profile,now);
        return true;
    }
    /** Both halves on one thread (host tests, InputLog.replay). */
    public static void step(Telemetry data,long now,int target,int downScope,int screen,int[] downSounds){onMain(tick(data,now,target),downScope,screen,downSounds);}
}
