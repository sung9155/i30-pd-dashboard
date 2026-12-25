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
        if(failed>0)throw new AssertionError(failed+" of "+checks+" failed");
        System.out.println("PASS "+checks+" learned-keep checks");
    }
}
