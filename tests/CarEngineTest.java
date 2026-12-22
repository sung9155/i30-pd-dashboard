import com.veloster.vehicle.CarEngine;
import com.veloster.vehicle.ClusterPicker;
import com.veloster.vehicle.Records;
import com.veloster.vehicle.ShiftGuide;
import com.veloster.vehicle.Telemetry;

/** 데이터 엔진 1단계: CarEngine's tick alone — no dashboard view, no PitRenderer frame, as with only the floating window up or
 *  under 내 차 3D — records a 0-100 run in 기록실 and fires the shift beep's edge once per crossing. Until 2026-12 both ran in
 *  the dashboard's draw (and the beep a second time in the window's own tick). */
public final class CarEngineTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    private static long t;private static int beeps;
    private static void step(Telemetry m,float kmh,float rpm,int screen){
        t+=50;m.tm(7,kmh,true,t);m.tm(0,rpm,true,t);m.tm(8,3,true,t);m.tm(12,kmh>0?.35f:0,true,t);
        CarEngine.step(m,t,0,0,screen,new int[]{-1,-1,-1});if(CarEngine.beep)beeps++;
    }
    public static void main(String[] args)throws Exception{
        final java.util.HashMap<String,String> saved=new java.util.HashMap<String,String>();
        Records.store(new Records.Store(){public String get(String k){return saved.get(k);}public void put(String k,String l){saved.put(k,l);}public void clear(){saved.clear();}});
        Telemetry m=new Telemetry();t=10000;
        int[] screens={ClusterPicker.CAR3D,ClusterPicker.OVERVIEW};   // 내 차 3D, then the window's screen: the tick does not care
        for(int run=0;run<2;run++){
            int top=ShiftGuide.target(0,m.profile());
            for(int i=0;i<30;i++)step(m,0,800,screens[run]);
            float v=0;int crossings=0;boolean high=false;
            while(v<130){v+=.625f;boolean h=((int)v/40)%2==1;if(h&&!high)crossings++;high=h;step(m,v,h?top+200:3000,screens[run]);}   // +12.5 km/h a second; the rpm crosses the shift point
            for(int i=0;i<40;i++)step(m,Math.max(0,130-i*4),1500,screens[run]);
            check(Math.abs(CarEngine.stats.last[0]-8f)<.1f,"0-100 in 8 s without a screen: "+CarEngine.stats.last[0]);
            check(Records.entries(Records.runKey(0)).length==run+1,"기록실 keeps the run: "+saved);
            check(beeps==crossings*(run+1)&&crossings>0,"one beep per crossing: "+beeps+" / "+crossings);
            for(int i=0;i<100;i++)step(m,0,800,screens[run]);   // stop for a while before the next run
        }
        // one path: the dashboard's draw and the floating window no longer judge or play on their own
        String vd=read("shared/src/com/veloster/vehicle/VehicleDash.java"),pr=read("shared/src/com/veloster/vehicle/PitRenderer.java"),
            fs=read("apps/dashboard/src/com/veloster/dashboard/FloatService.java"),dc=read("apps/dashboard/src/com/veloster/dashboard/VehicleDataClient.java");
        check(!vd.contains("shiftTick")&&!vd.contains("chimeTick")&&!vd.contains("FLOAT_EDGE")&&!vd.contains("FLOAT_DOWNS")&&!vd.contains("floatBeepSound")&&!vd.contains("beepEdge"),"no second judging path in VehicleDash");
        check(vd.contains("CarEngine.tick(DATA,now,shiftTarget)")&&vd.indexOf("CarEngine.tick(")==vd.lastIndexOf("CarEngine.tick("),"VehicleDash runs the one tick");
        check(!pr.contains("stats.update(")&&!pr.contains("ShiftGuide.evaluate("),"PitRenderer draws what the tick judged");
        check(!fs.contains("Tick(this)")&&!fs.contains("maintTick"),"FloatService only draws (and shows the 정비 reminder)");
        check(dc.contains("VehicleDash.engine(context,true)")&&dc.contains("VehicleDash.engine(context,false)"),"the tick runs with the car data client");
        // 4단계: the screens and the window share the tick's snapshot while it is fresh, their own read otherwise (boot rush, previews)
        check(CarEngine.fresh(t)&&CarEngine.fresh(t+900)&&!CarEngine.fresh(t+1100)&&!CarEngine.fresh(t-1),"the last tick is drawn for 1 s (a stall does not move the reads to main)");
        check(CarEngine.afterFrame(50,40)==50&&CarEngine.afterFrame(50,300)==50&&CarEngine.afterFrame(50,1878)==1878&&CarEngine.afterFrame(1000,400)==1000,"a stalled frame (over 300 ms) delays the next by as long");
        check(vd.contains("delay=CarEngine.afterFrame(delay,lastFrameMs);")&&vd.contains("postDelayed(this,delay);")&&vd.contains("lastFrameMs=took/1e6f;"),"the dashboard's loop waits out a stalled frame");
        check(vd.contains("if(CarEngine.fresh(now))return CarEngine.state.samples;")&&read("shared/src/com/veloster/vehicle/GaugeRenderer.java").contains("st!=null?st.samples.clone():data.snapshot(now)"),"one snapshot a tick for the window and the gauges");
        check(!vd.contains("DATA.snapshot("),"no snapshot of its own in VehicleDash");
        // 2026-12-05: the tick runs as hscan blocks arrive (CarEngine.Pace), a fallback when none comes
        {CarEngine.Pace p=new CarEngine.Pace();
         check(p.arrive(1000)==0&&p.arrive(1001)==-1,"a block asks for a tick now; one already on its way is not asked twice");
         p.ticked(1002);check(p.arrive(1010)==22,"never two ticks closer than MIN_GAP_MS (a block split over two reads): "+p.arrive(1010));
         p.ticked(1032);
         check(!p.fallbackDue(1032+CarEngine.Pace.FALLBACK_MS-1)&&p.fallbackDue(1032+CarEngine.Pace.FALLBACK_MS),"the fallback ticks only after FALLBACK_MS without a tick");
         check(p.fallbackDelay(1100)==1032+CarEngine.Pace.FALLBACK_MS-1100&&p.fallbackDelay(5000)==1,"the fallback looks again when its time is due");
         check(CarEngine.Pace.FALLBACK_MS<CarEngine.STALE_MS,"a fallback tick keeps the state fresh for the screens");
         int ticks=0;long last=-1;CarEngine.Pace q=new CarEngine.Pace();   // the car: a block every 81 ms for a minute
         for(long now=0;now<60000;now+=81){long d=q.arrive(now);if(d>=0){q.ticked(now+d);ticks++;check(last<0||now+d-last>=CarEngine.Pace.MIN_GAP_MS,"gap");last=now+d;}}
         check(ticks>=735&&ticks<=742,"about 740 ticks a minute, one per block ("+ticks+")");
         check(vd.contains("PACE.ticked(now);CarEngine.tick(DATA,now,shiftTarget);")&&vd.contains("if(PACE.fallbackDue(now))engineTick();")
             &&read("apps/dashboard/src/com/veloster/dashboard/HscanDataClient.java").contains("if (delivered) VehicleDash.hscanArrived();"),"wired: the block asks, the engine thread ticks, the fallback goes on");}
        // 2026-12-12 (ENGINE_UI_RULES 2-3): hscan stops with the engine on: speed / rpm go "—" after 2.5 s, and the chime and the
        // shift beep stop judging on the old values; a slow value (coolant) keeps its minute
        {Telemetry h=new Telemetry();com.veloster.vehicle.SpeedChime.kmh=100;long t0=t+100000;int top=ShiftGuide.target(0,h.profile());
         h.tm(2,90,true,t0);
         for(int i=0;i<10;i++){t0+=81;h.tm(7,130,true,t0);h.tm(0,top+300,true,t0);h.tm(8,3,true,t0);CarEngine.step(h,t0,0,0,ClusterPicker.OVERVIEW,new int[]{-1,-1,-1});}
         check(CarEngine.chimeDue,"over 100 km/h: the chime is due");
         long cut=t0;boolean rang=false;
         for(long now=cut+100;now<=cut+3000;now+=100){CarEngine.step(h,now,0,0,ClusterPicker.OVERVIEW,new int[]{-1,-1,-1});if(now>=cut+Telemetry.FAST_STALE_MS)rang|=CarEngine.chimeDue||CarEngine.beep;}
         Telemetry.Sample sp=h.sample(7,cut+3000),rp=h.sample(0,cut+3000),cool=h.sample(2,cut+3000);
         check(!sp.valid&&sp.stale&&!rp.valid&&rp.stale,"3 s without hscan: speed and rpm read stale (shown —)");
         check(h.sample(7,cut+2400).valid,"a 2.4 s gap still shows the last speed");
         check(!rang,"no chime or shift beep on the stale values");
         check(cool.valid&&!cool.stale&&!h.sample(2,cut+60000).valid,"coolant keeps STALE_MS (60 s)");
         // '—' 이유 (C1): the chip's reason from the same stale speed; OBD's from ObdLive's unanswered requests
         check(CarEngine.state.why==CarEngine.WHY_HSCAN,"3 s without hscan: the reason is hscan 끊김");
         check(CarEngine.judge(h.snapshot(cut+2000),h.profile(),0,cut+2000).why==0,"2 s: no reason yet (the values still show)");
         check(CarEngine.judge(new Telemetry().snapshot(cut),h.profile(),0,cut).why==0,"no hscan ever (another car, the host): no reason");
         // 새 값이 올 때 그리기 (3-10): look = the values and flags, not the age; another value, another look
         check(CarEngine.judge(h.snapshot(cut+1000),h.profile(),0,cut+1000).look==CarEngine.judge(h.snapshot(cut+1500),h.profile(),0,cut+1500).look,"same values later: the same look");
         check(CarEngine.judge(h.snapshot(cut+1000),h.profile(),0,cut+1000).look!=CarEngine.judge(h.snapshot(cut+3000),h.profile(),0,cut+3000).look,"speed gone stale: another look");
         com.veloster.vehicle.ObdSchedule.deadAt=1;check(CarEngine.judge(h.snapshot(cut+2000),h.profile(),0,cut+2000).why==CarEngine.WHY_OBD,"OBD unanswered: OBD 응답 없음");
         com.veloster.vehicle.ObdSchedule.deadAt=0;
         check(com.veloster.vehicle.CarOutlet.json(CarEngine.state).contains(",\"why\":1")&&!com.veloster.vehicle.CarOutlet.json(CarEngine.judge(h.snapshot(cut+2000),h.profile(),0,cut+2000)).contains("why"),"the phone gets the reason on the state line, nothing when all comes");
         // 느린 값 나이 (C2): coolant (slow) dims from OLD_MS until '—' at STALE_MS; a fast value never dims, it goes '—'
         check(!Telemetry.old(h.sample(2,cut+29000),2)&&Telemetry.old(h.sample(2,cut+31000),2)&&!Telemetry.old(h.sample(2,cut+61000),2),"coolant: dim at 30 s, '—' at 60 s");
         check(!Telemetry.old(h.sample(7,cut+2000),7)&&Telemetry.OLD_MS==Telemetry.STALE_MS/2,"speed (fast) is never dimmed");
         check(Telemetry.staleMs(Telemetry.CLUTCH_ODD)==Telemetry.STALE_MS&&Telemetry.staleMs(Telemetry.TORQUE)==Telemetry.FAST_STALE_MS,"OBD values slow, hscan's fast");
         com.veloster.vehicle.SpeedChime.kmh=0;}
        System.out.println("PASS: CarEngineTest");
    }
    private static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),"UTF-8");}
}
