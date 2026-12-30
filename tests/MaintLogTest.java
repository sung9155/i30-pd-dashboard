import com.veloster.vehicle.MaintItems;
import com.veloster.vehicle.MaintLog;
import com.veloster.vehicle.Telemetry;
import java.util.HashMap;

/** 정비: usage since the last oil change and in total, from the samples both the dashboard and the floating window see. */
public final class MaintLogTest {
    static int n;
    static void check(boolean ok,String what){n++;if(!ok)throw new AssertionError(what);}
    static final HashMap<String,String> kept=new HashMap<String,String>();
    static int puts;
    static final MaintItems.Store STORE=new MaintItems.Store(){public String get(String k){String v=kept.get(k);return v==null?"":v;}public void put(String k,String v){puts++;kept.put(k,v);}};
    static long now,wall;static int dpf=-1;
    static void reset(){kept.clear();now=100000;wall=1700000000000L;MaintLog.attach(STORE);}
    /** A sample array with the given signals valid (rpm 0, speed 7, coolant 2 ...); the rest not received. */
    static Telemetry.Sample[] s(float rpm,float kmh,float... more){
        Telemetry.Sample[] q=new Telemetry.Sample[100];
        for(int i=0;i<q.length;i++)q[i]=new Telemetry.Sample(Float.NaN,false,false,false,false,Long.MAX_VALUE);
        q[0]=v(rpm);q[7]=v(kmh);
        for(int i=0;i+1<more.length;i+=2)q[(int)more[i]]=v(more[i+1]);
        return q;}
    static Telemetry.Sample v(float x){return Float.isNaN(x)?new Telemetry.Sample(x,false,false,false,false,Long.MAX_VALUE):new Telemetry.Sample(x,true,false,true,false,0);}
    /** Runs the same samples for seconds, a tick every 100 ms (twice when dup). */
    static void run(Telemetry.Sample[] q,double seconds,boolean dup){
        for(int i=0;i<seconds*10;i++){now+=100;wall+=100;MaintLog.tick(q,now,wall,dpf);if(dup){MaintLog.tick(q,now,wall,dpf);MaintLog.tick(q,now+50,wall+50,dpf);}}}
    static void dpf(int state,double seconds){dpf=state;run(s(2000,60),seconds,false);}
    static void regens(int k,String what){check(MaintLog.sinceOil().dpfRegens==k&&MaintLog.total().dpfRegens==k,what+" ("+MaintLog.total().dpfRegens+")");}
    static void close(float a,float b,float tol,String what){check(Math.abs(a-b)<=tol,what+": "+a+" vs "+b);}

    public static void main(String[] a){
        reset();run(s(2000,60),600,false);
        MaintLog.Usage u=MaintLog.sinceOil();
        close((float)u.movingKm,10,0.2f,"10 min at 60 km/h");close((float)u.engineS,600,2,"engine seconds");
        check(u.starts==1,"one start");check(Math.abs(u.seenKm-u.movingKm)<1e-6,"seen = moving while ticking");

        reset();run(s(2000,60),600,true);u=MaintLog.sinceOil();
        close((float)u.movingKm,10,0.2f,"doubleTickCountsOnce: km");close((float)u.engineS,600,2,"doubleTickCountsOnce: engine");

        reset();run(s(2000,60),300,false);MaintLog.flush();MaintLog.attach(STORE);   // the app restarted mid-drive
        run(s(2000,60),300,false);u=MaintLog.sinceOil();
        check(u.starts==1,"restartMidDriveSameStart: still one start ("+u.starts+")");close((float)u.movingKm,10,0.3f,"restart keeps the km");
        run(s(0,0),200,false);run(s(2000,60,Telemetry.ENGINE_RUNTIME,5),60,false);u=MaintLog.sinceOil();
        check(u.starts==2&&u.shortStarts==0&&u.judgedStarts==1,"the 10 km drive across the restart is not short");

        reset();
        for(int k=0;k<3;k++){run(s(2000,60,Telemetry.ENGINE_RUNTIME,5),180,false);run(s(0,0),200,false);}   // three 3 km drives, each seen from its start
        u=MaintLog.sinceOil();check(u.starts==3&&u.shortStarts==2&&u.judgedStarts==2,"two finished 3 km drives are short ("+u.starts+"/"+u.shortStarts+"/"+u.judgedStarts+")");
        reset();run(s(2000,60,Telemetry.AMBIENT,-5),720,false);run(s(0,0),200,false);run(s(2000,60,Telemetry.ENGINE_RUNTIME,5),10,false);
        u=MaintLog.sinceOil();check(u.shortStarts==1,"12 km at -5 °C is short (16 km rule)");

        reset();run(s(900,0,2,25),300,false);u=MaintLog.sinceOil();
        check(u.coldStarts==1,"coolant 25 °C at the start: a cold start");close((float)u.idleS,300,2,"5 min idle");
        // 냉간 시동 by the oil temperature first (owner 12-10), the coolant when no oil reading comes in OIL_WAIT_MS
        reset();run(s(900,0,1,30,2,60),60,false);check(MaintLog.sinceOil().coldStarts==1,"oil 30 °C, coolant 60 °C: cold by the oil");
        reset();run(s(900,0,1,70,2,25),60,false);check(MaintLog.sinceOil().coldStarts==0,"oil 70 °C, coolant 25 °C: warm by the oil");
        reset();run(s(900,0,2,25),5,false);check(MaintLog.sinceOil().coldStarts==0,"no oil yet at 5 s: not judged");
        run(s(900,0,2,25),10,false);check(MaintLog.sinceOil().coldStarts==1,"no oil in 10 s: the coolant 25 °C");
        reset();run(s(900,0,2,25),3,false);run(s(900,0,1,60,2,25),60,false);check(MaintLog.sinceOil().coldStarts==0,"oil 60 °C late (3 s): warm, not the cold coolant");
        reset();run(s(900,0,2,25),3,false);run(s(900,0,1,20,2,25),600,false);check(MaintLog.sinceOil().coldStarts==1,"oil 20 °C late: one cold start, counted once");
        run(s(0,0),200,false);run(s(900,0,1,50,2,30),60,false);u=MaintLog.sinceOil();   // a restart: the coolant cooled, the oil still warm
        check(u.starts==2&&u.coldStarts==1,"restart with cold coolant, warm oil: not cold ("+u.starts+"/"+u.coldStarts+")");

        reset();float[] t={180,210,190,205};
        for(float c:t)run(s(2000,40,Telemetry.CLUTCH_ODD,c),2,false);
        u=MaintLog.sinceOil();check(u.clutchHot==2&&u.clutchMax==210,"clutch over 200 °C twice, max 210 ("+u.clutchHot+", "+u.clutchMax+")");

        reset();run(s(2000,60),600,false);MaintLog.oilChanged(97000);
        check(MaintLog.sinceOil().engineS==0&&MaintLog.sinceOil().odoAtOil==97000&&MaintLog.total().engineS>590,"oil change resets since-oil, keeps totals");
        run(s(2000,60),60,false);MaintLog.flush();double eng=MaintLog.sinceOil().engineS;
        MaintLog.attach(STORE);check(Math.abs(MaintLog.sinceOil().engineS-eng)<1e-3&&MaintLog.sinceOil().odoAtOil==97000,"flush + attach keeps the values");

        reset();run(s(0,0,Telemetry.BAT_VOLTAGE,12.6f),40,false);u=MaintLog.sinceOil();
        close(u.restV,12.6f,0.01f,"rest voltage after 30 s engine off");
        run(s(0,0),5,false);run(s(800,0,Telemetry.BAT_VOLTAGE,14.2f),5,false);u=MaintLog.sinceOil();
        close(u.startV,14.2f,0.01f,"first voltage after a start");check(u.restHistory.length==1&&Math.abs(u.restHistory[0]-12.6f)<0.01f,"rest voltage kept in the history");
        // the battery sensor's voltage reads 0.3-0.4 V over 0x0a's (12-23): the history says how many of its newest are the sensor's
        check(u.restSensors==0,"0x0a's, as before");
        run(s(0,0,Telemetry.BAT_VOLTAGE,12.9f,Telemetry.BAT_CURRENT,-6),220,false);run(s(800,0,Telemetry.BAT_VOLTAGE,14.4f,Telemetry.BAT_CURRENT,20),5,false);MaintLog.flush();MaintLog.attach(STORE);u=MaintLog.sinceOil();
        check(u.restHistory.length==2&&u.restSensors==1&&u.restSensor&&Math.abs(u.restHistory[1]-12.9f)<0.01f,"one of two is the sensor's, saved and read back: "+u.restHistory.length+"/"+u.restSensors);
        kept.put("maint_log",kept.get("maint_log").replaceAll(";\\d+,[01](?=\\||$)",""));MaintLog.attach(STORE);u=MaintLog.sinceOil();check(u.restHistory.length==2&&u.restSensors==0,"a save from before reads as 0x0a's");
        run(s(0,0,Telemetry.BAT_VOLTAGE,12.6f),220,false);run(s(800,0,Telemetry.BAT_VOLTAGE,14.0f),5,false);check(MaintLog.sinceOil().restSensors==0,"the sensor gone: 0x0a's again");

        reset();run(s(2000,50),20,false);run(s(2000,1),5,false);run(s(2000,50),20,false);run(s(2000,0),5,false);
        check(MaintLog.sinceOil().stops==2,"two stops after moving");
        reset();run(s(2000,60,Telemetry.ODOMETER,95000),5,false);
        check(MaintLog.sinceOil().odoAtOil==95000,"no oil record yet: the first odometer seen is where the counting began");
        MaintLog.oilChanged(96000);run(s(2000,60,Telemetry.ODOMETER,96500),5,false);check(MaintLog.sinceOil().odoAtOil==96000,"an oil record is not overwritten");
        // Review fixes: a restart with a stale save is the same drive; a drive after rpm went missing is a new start;
        // a drive's length comes from the odometer when it is known (the app may have seen only its end).
        reset();run(s(2000,60),70,false);   // a save happened at 60 s
        run(s(2000,60),25,false);MaintLog.attach(STORE);wall+=40000;now+=40000;   // a crash, no flush; back 40 s later
        run(s(2000,60),30,false);check(MaintLog.sinceOil().starts==1,"restart after a stale save: still one start ("+MaintLog.sinceOil().starts+")");
        reset();run(s(2000,60),60,false);
        for(int i=0;i<3000;i++){now+=100;wall+=100;MaintLog.tick(s(Float.NaN,Float.NaN),now,wall,dpf);}   // 5 min with no rpm at all
        run(s(2000,60),30,false);check(MaintLog.sinceOil().starts==2,"rpm missing for 5 min, then running: a new start ("+MaintLog.sinceOil().starts+")");
        reset();now=40*60000;   // the dashboard opened 40 min after the head unit came up, no engine run time: the drive's start was not seen
        run(s(2000,60,Telemetry.ODOMETER,1027),180,false);run(s(0,0,Telemetry.ODOMETER,1030),200,false);run(s(2000,60,Telemetry.ENGINE_RUNTIME,5,Telemetry.ODOMETER,1030),5,false);
        check(MaintLog.sinceOil().shortStarts==0&&MaintLog.sinceOil().judgedStarts==0,"a drive seen only at its end is not judged short");
        reset();run(s(2000,60,Telemetry.ENGINE_RUNTIME,5,Telemetry.ODOMETER,1000),20,false);   // seen from the start at 1,000 km, then a 2 min gap in ticks
        now+=120000;wall+=120000;run(s(2000,60,Telemetry.ODOMETER,1028),120,false);run(s(0,0,Telemetry.ODOMETER,1030),200,false);run(s(2000,60,Telemetry.ENGINE_RUNTIME,5),5,false);
        check(MaintLog.sinceOil().shortStarts==0&&MaintLog.sinceOil().judgedStarts==1,"its length by the odometer (30 km), not the 2 km the app saw");
        // Minor fixes. One write a minute, none while nothing changes (it was three rewrites of the settings file a minute).
        reset();puts=0;run(s(2000,60),600,false);check(puts>=9&&puts<=11,"10 min of driving: one write a minute ("+puts+")");
        MaintLog.flush();puts=0;for(int i=0;i<3000;i++){now+=100;wall+=100;MaintLog.tick(s(Float.NaN,Float.NaN),now,wall,dpf);}
        check(puts==0,"5 min with nothing changing: no write ("+puts+")");
        MaintLog.attach(STORE);check(MaintLog.sinceOil().engineS>590,"the one-key save reads back");
        kept.clear();kept.put("maint_since_oil","100.0,0,0,0,0,0,0,1,0,0,0,0,0,0,NaN,95000.0,NaN,NaN,0;");kept.put("maint_total","200.0,0,0,0,0,0,0,1,0,0,0,0,0,0,NaN,NaN,NaN,NaN,0;");kept.put("maint_open","0,NaN,NaN");
        MaintLog.attach(STORE);check(MaintLog.sinceOil().engineS==100&&MaintLog.total().engineS==200&&MaintLog.sinceOil().odoAtOil==95000,"the three keys of the first test build still read");
        // A past oil change typed in, or its km corrected: what was counted wholly after it stays.
        reset();run(s(2000,60,Telemetry.ODOMETER,98000),600,false);MaintLog.oilChanged(95000);
        check(MaintLog.sinceOil().engineS>590&&MaintLog.sinceOil().odoAtOil==95000,"a change before the counting began keeps the evidence ("+MaintLog.sinceOil().engineS+")");
        MaintLog.oilChanged(95500);check(MaintLog.sinceOil().engineS>590&&MaintLog.sinceOil().odoAtOil==95500,"correcting its km keeps it too");
        MaintLog.flush();MaintLog.attach(STORE);MaintLog.oilChanged(95400);check(MaintLog.sinceOil().engineS>590,"also after a restart");
        run(s(2000,60,Telemetry.ODOMETER,98010),5,false);MaintLog.oilChanged(98010);
        check(MaintLog.sinceOil().engineS==0&&MaintLog.sinceOil().odoAtOil==98010,"a change after the counting began starts over");
        // The same rest voltage is not kept twice (a start with no new reading).
        reset();run(s(0,0,Telemetry.BAT_VOLTAGE,12.6f),40,false);run(s(800,0),5,false);
        for(int i=0;i<3000;i++){now+=100;wall+=100;MaintLog.tick(s(Float.NaN,Float.NaN),now,wall,dpf);}
        run(s(800,0),5,false);u=MaintLog.sinceOil();
        check(u.starts==2&&u.restHistory.length==1,"a second start with no new rest reading adds nothing ("+u.restHistory.length+")");
        // The head unit's clock set mid-drive (GPS time) is not a new start; across a restart the saved wall time still decides.
        reset();run(s(2000,60),60,false);wall+=600000;run(s(2000,60),30,false);
        check(MaintLog.sinceOil().starts==1,"clock set 10 min forward mid-drive: same start ("+MaintLog.sinceOil().starts+")");
        wall-=3600000;run(s(2000,60),30,false);check(MaintLog.sinceOil().starts==1,"clock set an hour back mid-drive: same start ("+MaintLog.sinceOil().starts+")");
        MaintLog.flush();MaintLog.attach(STORE);wall+=600000;now+=600000;run(s(2000,60),30,false);
        check(MaintLog.sinceOil().starts==2,"the app back 10 min later: a new start");
        reset();run(s(2000,60,Telemetry.TPMS_FL,29),3,false);
        check(MaintLog.sinceOil().tpmsLow==0,"a tyre already low when the app starts is not a new warning");
        MaintLog.flush();MaintLog.attach(STORE);run(s(2000,60,Telemetry.TPMS_FL,29),3,false);check(MaintLog.sinceOil().tpmsLow==0,"nor on every start after it");
        run(s(2000,60,Telemetry.TPMS_FL,34),1,false);run(s(2000,60,Telemetry.TPMS_FL,29),1,false);check(MaintLog.sinceOil().tpmsLow==1,"falling under the limit while watched: one warning");
        run(s(2000,60,Telemetry.TPMS_FL,30.5f),1,false);run(s(2000,60,Telemetry.TPMS_FL,29.5f),1,false);check(MaintLog.sinceOil().tpmsLow==1,"a wobble around the limit is the same warning");
        run(s(2000,60,Telemetry.TPMS_FL,34),1,false);run(s(2000,60,Telemetry.TPMS_FL,29),1,false);check(MaintLog.sinceOil().tpmsLow==2,"pumped up and low again: a second one");
        // DPF 재생 횟수, from DpfChime's judging (dpf: 1 regenerating, 0 not, -1 not judged)
        reset();dpf(0,10);dpf(1,600);dpf(0,10);regens(1,"one regeneration");dpf(1,600);dpf(0,10);regens(2,"the next one");
        dpf(1,100);MaintLog.flush();MaintLog.attach(STORE);wall+=3600000;now+=3600000;dpf(-1,5);dpf(1,300);regens(3,"switched off in the middle, the app restarted, still regenerating: the same one");
        dpf(0,10);MaintLog.flush();MaintLog.attach(STORE);dpf(-1,5);dpf(1,300);regens(4,"none when last seen, regenerating when the app came back: another one");
        reset();dpf(-1,5);dpf(1,300);regens(0,"the very first thing seen is a regeneration: its start was not seen");
        {String c="5000.0,0,0,0,0,0,0,9,0,0,0,0,7,0,NaN,95000.0,NaN,NaN,0;";kept.put("maint_log",c+"|"+c+"|0,NaN,NaN,0,NaN,NaN");MaintLog.attach(STORE);}
        regens(7,"a count kept by an older build stays");dpf(1,60);regens(7,"and is not raised by a regeneration going on");dpf(0,10);dpf(1,60);regens(8,"the next one counts on");dpf=-1;
        // a hybrid: 5 min on its motor are the same drive, and 0 rpm there is no rest voltage
        try{com.veloster.vehicle.CarModel.use("lfflhev_kr");reset();run(s(1500,60,Telemetry.BAT_VOLTAGE,14.1f),60,false);run(s(0,60,Telemetry.BAT_VOLTAGE,14.1f),300,false);run(s(1500,60,Telemetry.BAT_VOLTAGE,14.1f),60,false);u=MaintLog.sinceOil();
            check(u.starts==1&&u.restHistory.length==0&&Float.isNaN(u.restV)&&Float.isNaN(u.startV),"hybrid: "+u.starts+" starts, rest "+u.restV+", start "+u.startV);close((float)u.movingKm,7,.2f,"its km on the motor too");close((float)u.engineS,120,3,"its engine only while it runs");}finally{com.veloster.vehicle.CarModel.use("pd_kr");}
        System.out.println("PASS "+n+" maintenance log checks");
    }
}
