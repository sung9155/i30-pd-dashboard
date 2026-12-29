package com.veloster.vehicle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 세컨드 디스플레이: the one place the received values become what the dashboard's renderers read. Each state line goes
 *  into a phone-side Telemetry (by label) and a CarEngine.CarState with the sender's profile is published as
 *  CarEngine.state, so PitRenderer and FloatPanel draw the phone's pages from the same code as the car's. In this package
 *  for CarState's constructor; the dashboard's own code is unchanged. Plain Java: host-tested. One thread calls apply. */
public final class RemoteState {
    private static final Map<String,Integer> INDEX=new HashMap<String,Integer>();
    static{for(int i=0;i<Telemetry.LABELS.length;i++)INDEX.put(Telemetry.LABELS[i],i);}
    public final Telemetry model=new Telemetry();
    { ArcadeGame.enabled=false; }   // the phone has no games (owner 2026-12-09): its 아케이드 page is the gauges only
    private long seq;
    /** The car's shift target (RemoteConfig; 0 = the powertrain's own): F1's 목표 and the shift lamps on every page. It was always 0 here (12-25). */
    public static volatile int shiftTarget;
    /** The labels the sender has that this app does not (a newer head unit): shown as 기타 값. */
    public volatile List<String> unknown=new ArrayList<String>();   // replaced, never changed: the UI thread walks it while a labels line comes (12-09)
    private static final int[] NO_DOWN={-1,-1,-1,-1,-1,-1,-1,-1};

    /** The sender's key list (its labels line). */
    public void labels(String[] l){List<String> u=new ArrayList<String>();if(l!=null)for(String s:l)if(s!=null&&!INDEX.containsKey(s))u.add(s);unknown=u;}
    /** The sender's torque unit (its hello): the numbers come in it, and the screens then label them the same. */
    public static void torque(int unit){Telemetry.setTorqueUnit(unit);}

    /** The car's 크루즈 · 차로 (its {"lane"} line), let go a while after the last one. */
    public void lane(int marks,long now){model.cruiseTold(marks,now+CarOutlet.LANE_KEEP_MS);}

    /** One state line: values by label (absent = not valid), the sender's fuel and trans ("PETROL"/"DCT"), now on the clock
     *  the screens draw with. Publishes and returns the state. */
    public CarEngine.CarState apply(Map<String,Double> v,String fuel,String trans,long now){
        for(int i=0;i<Telemetry.LABELS.length;i++){Double d=v.get(Telemetry.LABELS[i]);
            model.tm(i,d==null?0:raw(i,d.floatValue()),d!=null,now);}
        CarEngine.CarState s=new CarEngine.CarState(now,++seq,model.snapshot(now),profile(fuel,trans),shiftTarget);
        CarEngine.state=s;CarEngine.onMain(s,0,-1,NO_DOWN);   // 기록·트립 pages read CarEngine.stats; nothing plays a sound here
        return s;
    }
    /** ☷'s previews without the car (Board.thumb): state lines (values by label) into m, a step ms apart, the last at now;
     *  nothing published (CarEngine.state stays the car's). */
    public static void fill(Telemetry m,List<Map<String,Double>> lines,long step,long now){
        m.keepsPeak=false;   // a made-up drive: not the drive's peak power
        for(int k=0;k<lines.size();k++){long t=now-(lines.size()-1-k)*step;Map<String,Double> v=lines.get(k);
            for(int i=0;i<Telemetry.LABELS.length;i++){Double d=v.get(Telemetry.LABELS[i]);m.tm(i,d==null?0:raw(i,d.floatValue()),d!=null,t);}}
    }
    /** The outlet sends Telemetry.displayValue; back to what the Telemetry holds (the phone's speed scale is 1). */
    static float raw(int i,float shown){
        if(i==Telemetry.STEERING)return shown==0?0:-shown;
        if(i==Telemetry.TORQUE){float k=Telemetry.displayValue(Telemetry.TORQUE,1);return k==0?shown:shown/k;}
        return shown;
    }
    static VehicleProfile profile(String fuel,String trans){
        try{return VehicleProfile.car(VehicleProfile.Fuel.valueOf(fuel),VehicleProfile.Trans.valueOf(trans));}
        catch(RuntimeException e){return VehicleProfile.PETROL_DCT;}   // null or a name this build does not know
    }
}
