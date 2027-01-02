package com.veloster.vehicle;

import java.util.HashMap;
import java.util.Map;

/** What the car taught the app stays over a restart (made-up drives): the first car state before the settings are read, an app
 *  killed at any moment, a diesel or a 6MT that is a petrol DCT until its first values are in, a saved text with nothing in it. */
public final class LearnedKeepTest {
    static int checks,failed;
    static void check(boolean ok,String m){checks++;if(!ok){failed++;System.out.println("FAIL "+m);}}
    static final class Prefs implements MaintItems.Store{
        final Map<String,String> m=new HashMap<String,String>();int puts;
        public String get(String k){String v=m.get(k);return v==null?"":v;}public void put(String k,String v){puts++;m.put(k,v);}
    }
    static final VehicleProfile DCT=VehicleProfile.PETROL_DCT,DSL=VehicleProfile.of(VehicleProfile.Fuel.DIESEL,VehicleProfile.Trans.DCT),MT=VehicleProfile.PETROL_MT;
    static final String FOUR="133.0,80.0,56.0,43.0,0.0,0.0,0.0,0.0";
    static Prefs with(String text){Prefs p=new Prefs();if(text!=null)p.m.put(GearRatios.KEY,text);return p;}
    static boolean near(float a,float b){return Math.abs(a-b)<.01f;}
    /** Gear g held 2 s at 50 km/h; the state's save asked each time, as engineMain does. Returns the time after it. */
    static long drive(GearRatios r,Prefs p,VehicleProfile car,int g,float k,long t){
        for(int i=0;i<=20;i++,t+=100){r.update(t,g,k*50,50,false);r.keep(p,car,t);}return t;}
    static GearRatios restart(Prefs p,VehicleProfile car,long t){GearRatios r=new GearRatios();r.load(p,DCT);r.keep(p,car,t);return r;}

    /** What engineMain asks for each state, the dashboard up or not. */
    static void engineState(Telemetry t,Prefs p){t.dpfRegenKeep(p);}
    /** A regeneration ends at 12345.6 km (0x03's odometer); returns the time after it. */
    static long regenEnds(Telemetry t,long n){
        t.hscanPd(0xc7,0x03,new byte[]{0x40,(byte)0xe2,0x01,0x00},n);t.obd(0x8b,new byte[]{0x51,0x01,0x40,0,0,0,0},n);t.dpfRegenJudged(1);
        t.obd(0x8b,new byte[]{0x51,0x00,0x05,0,0,0,0},n+=100);t.dpfRegenJudged(0);return n;}

    public static void main(String[] a){
        // the kept picture (마지막 화면) puts the dashboard, and so the settings, after the first car states
        {Prefs p=with("PETROL_DCT:"+FOUR);GearRatios r=new GearRatios();r.keep(p,DCT,1000);r.keep(p,DCT,1081);
         check(p.get(GearRatios.KEY).equals("PETROL_DCT:"+FOUR),"a state before the settings leaves the saved ratios: "+p.get(GearRatios.KEY));
         r.load(p,DCT);check(near(r.perKmh(3),56),"and they are there after it: "+r.perKmh(3));}
        // a new car: nothing learned is never written; killed right after the start, nothing is lost
        {Prefs p=new Prefs();GearRatios r=new GearRatios();r.keep(p,DCT,1000);r.load(p,DCT);r.keep(p,DCT,99000);check(p.puts==0,"nothing learned: nothing written");}
        {Prefs p=with("PETROL_DCT:"+FOUR);for(int i=0;i<5;i++)new GearRatios().keep(p,DCT,1000+i);restart(p,DCT,9000);check(p.get(GearRatios.KEY).equals("PETROL_DCT:"+FOUR),"killed five times at the start");}
        // one more gear: added to the saved ones
        {Prefs p=with("PETROL_DCT:"+FOUR);GearRatios r=restart(p,DCT,1000);drive(r,p,DCT,5,33,100000);
         check(p.get(GearRatios.KEY).startsWith("PETROL_DCT:133.0,80.0,56.0,43.0,33.0,"),"5th added: "+p.get(GearRatios.KEY));}
        // a backup put back while the app runs on: what is learned after it does not write over its gears
        {Prefs p=new Prefs();GearRatios r=restart(p,DCT,1000);drive(r,p,DCT,5,33,100000);p.put(GearRatios.KEY,"PETROL_DCT:"+FOUR);drive(r,p,DCT,6,27,300000);r.keep(p,DCT,400000);
         GearRatios n=restart(p,DCT,1000);check(near(n.perKmh(2),80)&&near(n.perKmh(5),33)&&near(n.perKmh(6),27),"restored under a running app: "+p.get(GearRatios.KEY));}
        // a text of zeros (written by the versions before): nothing learned, learned again
        {Prefs p=with("PETROL_DCT:0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0");GearRatios r=restart(p,DCT,1000);check(Float.isNaN(r.perKmh(3)),"zeros are not ratios");
         drive(r,p,DCT,3,56,100000);check(near(restart(p,DCT,1000).perKmh(3),56),"learned again and kept");}
        // a diesel, a 6MT: the settings are read while the car still counts as a petrol DCT
        for(VehicleProfile car:new VehicleProfile[]{DSL,MT}){String n=car.fuel+"_"+car.trans;
            Prefs p=with(n+":"+FOUR);GearRatios r=restart(p,car,5000);check(near(r.perKmh(3),56),n+": the saved ratios are back once the car is known: "+r.perKmh(3));
            drive(r,p,car,5,33,100000);r=restart(p,car,5000);check(near(r.perKmh(2),80)&&near(r.perKmh(5),33),n+": and one more gear does not cost the others: "+p.get(GearRatios.KEY));}
        // told wrong for a while (no spark signal: a petrol car looks like a diesel): its own come back, on this start and the next
        {Prefs p=with("PETROL_DCT:"+FOUR);GearRatios r=restart(p,DCT,1000);drive(r,p,DSL,5,33,100000);
         check(near(restart(p,DCT,1000).perKmh(2),80),"killed while told wrong: the petrol ones are still there: "+p.get(GearRatios.KEY));
         r.keep(p,DCT,200000);check(near(r.perKmh(2),80)&&near(restart(p,DCT,1000).perKmh(2),80),"back to petrol: "+r.perKmh(2));}
        // another gearbox's ratios are not used for this one
        {Prefs p=with("PETROL_DCT:"+FOUR);GearRatios r=restart(p,MT,5000);check(Float.isNaN(r.perKmh(3)),"DCT ratios on a 6MT: "+r.perKmh(3));}
        // 지우기: gone for good
        {Prefs p=with("PETROL_DCT:"+FOUR);GearRatios r=restart(p,DCT,1000);drive(r,p,DSL,5,33,100000);r.clear(p);r.keep(p,DCT,900000);check(Float.isNaN(r.perKmh(2))&&Float.isNaN(restart(p,DCT,1000).perKmh(2))&&Float.isNaN(restart(p,DSL,1000).perKmh(5)),"cleared");}

        // 차 구성 인식: the first states before the settings do not narrow (and save) over what earlier drives found
        try{CarModel.use("pd_kr");CarSense.reset();Telemetry.Hints h=new Telemetry().hints();h.fuel=VehicleProfile.Fuel.PETROL;
            for(long t=0;t<=5000;t+=100)CarSense.tick(h,null,t);
            check(!CarSense.dirty(),"차 구성: nothing to save before the settings are read");
            String all=CarSense.text();CarSense.load("",null,null);for(long t=5100;t<=9000;t+=100)CarSense.tick(h,null,t);
            check(CarSense.dirty(),"차 구성: saved after it ("+all+")");}
        finally{CarModel.use("pd_kr");CarSense.reset();CarSense.load("",null,null);}

        // DPF 재생: one that ended with only the floating window up, then the dashboard opened (its view reads the settings)
        {Prefs p=new Prefs();p.m.put(Telemetry.REGEN_KEY,"12000.0");Telemetry t=new Telemetry();long n=regenEnds(t,1000);
         float live=t.dpfRegenEnd();check(live>12340,"it ended at "+live);
         engineState(t,p);check(t.dpfRegenEnd()==live&&p.get(Telemetry.REGEN_KEY).equals(String.valueOf(live)),"the dashboard opened: the new end stays, "+t.dpfRegenEnd()+", saved "+p.get(Telemetry.REGEN_KEY));
         t.obd(0x8b,new byte[]{0x51,0x00,0x05,0,0,0,0},n);check(t.sample(Telemetry.DPF_SINCE_KM,n).value<1,"재생 후 거리 from the new end: "+t.sample(Telemetry.DPF_SINCE_KM,n).value);}
        // the same, the app killed before the dashboard is opened: the engine's own states saved it
        {Prefs p=new Prefs();p.m.put(Telemetry.REGEN_KEY,"12000.0");Telemetry t=new Telemetry();engineState(t,p);check(t.dpfRegenEnd()==12000&&p.puts==0,"read, not written again");
         regenEnds(t,1000);engineState(t,p);float live=t.dpfRegenEnd();t=new Telemetry();engineState(t,p);check(live>12340&&t.dpfRegenEnd()==live,"killed: the next start has it, "+t.dpfRegenEnd()+", "+live);}
        {Prefs p=new Prefs();Telemetry t=new Telemetry();engineState(t,p);engineState(t,p);check(p.puts==0&&Float.isNaN(t.dpfRegenEnd()),"a petrol car: nothing written");}

        // 서킷 랩: GPS on the circuit before 기록실's store is there: the kept laps are not written over by the next one
        {final Map<String,String> m=new HashMap<String,String>();Records.Store rs=new Records.Store(){public String get(String k){return m.get(k);}public void put(String k,String v){m.put(k,v);}public void clear(){m.clear();}};
         CircuitTrack s=CircuitTrack.NOW;String key=LapLog.key(Circuits.id(0));Records.store(null);GpsFix.at=0;s.choose(0,true);
         java.util.ArrayList<LapLog.Lap> old=new java.util.ArrayList<LapLog.Lap>();LapLog.add(old,new LapLog.Lap(1,100000,new long[]{30000,30000,40000},120,false));m.put(key,LapLog.text(old));
         Records.store(rs);int steps=120;double step=s.trackPath.length/steps;long t=10000;
         CircuitTrackTest.fix(s,-step/2,t);for(int i=0;i<=steps;i++)CircuitTrackTest.fix(s,(i+.5)*step,t+=1000);
         check(s.lap.laps==1&&LapLog.parse(m.get(key)).size()==2,"laps kept: "+s.lap.laps+" driven, "+LapLog.parse(m.get(key)).size()+" in 기록실");
         check(s.lap.best==100000,"the best is the kept one: "+s.lap.best);
         Records.store(null);}
        if(failed>0)throw new AssertionError(failed+" of "+checks+" failed");
        System.out.println("PASS "+checks+" learned-keep checks");
    }
}
