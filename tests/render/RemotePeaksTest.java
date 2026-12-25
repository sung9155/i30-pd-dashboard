package com.veloster.vehicle;

import com.i30pd.seconddisplay.Frame;
import java.util.Map;

/** 폰 최고값 = 차 최고값 (owner 12-23): a phone that joins late, a link lost and back, an older car without the line, a replay and
 *  the demo apart from the car, 최고값 지우기, and the line itself (Peaks.line, CarOutlet: only when one changed). */
public final class RemotePeaksTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    /** One line of the car (or a recording) as MainActivity.handle does it. */
    static void state(RemotePeaks r,Telemetry m,Object of,long now,float coolant,float ps){
        r.source(of,now);m.tm(2,coolant,true,now);m.tm(0,3000,true,now);m.tm(15,ps,true,now);r.feed(m.snapshot(now),now);}
    static Object p(String line){return ((Map<?,?>)SettingsBackup.parseJson(line)).get("p");}
    static boolean is(int s,float v){float x=Peaks.value(s);return Float.isNaN(v)?Float.isNaN(x):Math.abs(x-v)<.01f;}
    /** The floating window's tick (its clock: the moment it runs) between the engine making a state and the main thread taking it
     *  (its clock: when the state was made): a few ms back is the same drive, for the peaks and the window's line graph. */
    static void sameDrive(){
        Peaks.clear();CarOutlet.peaks(null);FloatPanel.shape=FloatPanel.CARD;FloatPanel.cells[0]=2;Telemetry m=new Telemetry();long t=1000000;float top=0;int back=0;
        for(int i=0;i<3000;i++,t+=81){float c=90+12*(float)Math.sin(i/200.0);top=Math.max(top,c);m.tm(2,c,true,t);Telemetry.Sample[] q=m.snapshot(t);
            FloatPanel.tick(1,1,q,VehicleProfile.PETROL_DCT,t+3);          // the window's frame first
            if(i%40==0)FloatPanel.track(1,q,VehicleProfile.PETROL_DCT,t);   // the dashboard coming up: the line graph from the state too
            Peaks.feed(q,t);if(!is(2,top))back++;}                          // then the state, made 3 ms before
        check(back==0,"one drive, the peak only goes up: "+back+" of 3000 states below it, now "+Peaks.value(2)+" for "+top);
        check(FloatPanel.samples(0)==FloatPanel.HIST,"the window's line graph starts over: "+FloatPanel.samples(0)+" of "+FloatPanel.HIST);
        Peaks.reset(2);check(is(2,Float.NaN),"MAX 지움: at once");m.tm(2,80,true,t);Peaks.feed(m.snapshot(t),t);Peaks.feed(m.snapshot(t),t-3);check(is(2,80),"over again from the reading now");
        Peaks.feed(new Telemetry.Sample[0],t-3+Peaks.IDLE_MS);check(is(2,80),"ten minutes: still this drive");
        m.tm(2,60,true,t+Peaks.IDLE_MS+1);Peaks.feed(m.snapshot(t+Peaks.IDLE_MS+1),t+Peaks.IDLE_MS+1);check(is(2,60),"over ten minutes without a value: a new drive");
        m=new Telemetry();m.tm(2,50,true,5000);Peaks.feed(m.snapshot(5000),5000);check(is(2,50),"the clock far back (a restart): a new drive");Peaks.clear();
    }
    public static void main(String[] a){
        sameDrive();
        // the car's own store and its line, back again on the other side: power with its rpm
        Peaks.clear();Telemetry car=new Telemetry();for(int i=0;i<12;i++){car.tm(2,104,true,1000+i*50);car.tm(0,5800,true,1000+i*50);car.tm(15,204,true,1000+i*50);car.tm(12,-.8f,true,1000+i*50);}
        Peaks.feed(car.snapshot(1600),1600);String line=Peaks.line();
        check(line.startsWith("{\"peaks\":1,\"p\":{")&&line.length()<600,line);
        String tag=Telemetry.POWER_PEAK.text(true,true);Peaks.clear();check(is(2,Float.NaN)&&is(15,Float.NaN),"clear: power too");
        check(Peaks.take(p(line),5000)&&is(2,104)&&is(15,204)&&is(12,.8f)&&tag.equals(Telemetry.POWER_PEAK.text(true,true)),"line and back: "+Peaks.line());
        check(Peaks.line().equals(line),"the same line again: nothing sent twice");
        check(!Peaks.take("x",5000)&&is(2,104),"not a peaks line: nothing changes");
        // the phone reads it, live only
        Frame f=new Frame();check(!f.feed(line)&&f.kind==Frame.PEAKS&&f.peaks!=null&&Frame.liveOnly(Frame.PEAKS),"Frame: the peaks line");
        f=new Frame();f.feed("{\"peaks\":1,\"p\":{\"2\":");check(f.kind!=Frame.PEAKS,"a broken line is skipped");

        // late: the drive's 104 was before this phone came
        Peaks.clear();Telemetry m=new Telemetry();RemotePeaks r=new RemotePeaks(m);
        r.link();state(r,m,null,10000,91,40);check(is(2,91)&&!r.fromCar(),"before the car's line: what was heard");
        r.line(p(line),10100);check(is(2,104)&&is(15,204)&&r.fromCar(),"joined late: the car's");
        for(int i=0;i<10;i++)state(r,m,null,10200+i*80,91,250);check(is(15,204),"power: the car's plateau, not the phone's own");
        state(r,m,null,11100,106,40);check(is(2,106),"a newer high between two lines");
        // the link lost, the car went on to 109, back
        r.link();state(r,m,null,40000,92,40);check(is(2,106)&&!r.fromCar(),"back: still there till the line");
        r.line(p(line.replace("\"2\":104.0","\"2\":109.0")),40100);check(is(2,109),"the link was away for the 109: "+Peaks.line());
        // the car started its drive over (10 min off): lower figures replace the old ones
        r.line(p("{\"peaks\":1,\"p\":{\"2\":70.0}}"),50000);state(r,m,null,50100,71,10);check(is(2,71)||is(2,92),"a new drive: "+Peaks.line());
        r.line(p("{\"peaks\":1,\"p\":{\"2\":71.0}}"),51000);check(is(2,71)&&is(15,Float.NaN),"the car's, power gone too: "+Peaks.line());
        // a replay: its own from its start, the car's back at the end
        Object rec=new Object();r.source(rec,60000);r.jump();state(r,m,rec,60000,50,10);check(is(2,50)&&!r.fromCar(),"a replay starts over: "+Peaks.line());
        state(r,m,rec,60100,120,10);state(r,m,rec,60200,60,10);check(is(2,120),"the recording's own high");
        r.jump();state(r,m,rec,60300,55,10);check(is(2,55),"a seek: from there on");
        Object demo=new Object();state(r,m,demo,61000,80,10);check(is(2,80),"another recording is not mixed in");
        r.source(null,62000);check(is(2,71),"after it the car's again: "+Peaks.line());
        state(r,m,rec,63000,130,10);r.line(p("{\"peaks\":1,\"p\":{\"2\":72.0}}"),63100);check(is(2,72)&&r.fromCar(),"the car's line ends a replay's figures: "+Peaks.line());
        // 최고값 지우기: the car is told; an older car is not
        check(r.clear()&&is(2,Float.NaN),"clear goes to the car");
        // an older car: gathered while linked, kept over a short loss, over again after 10 min of nothing
        Peaks.clear();m=new Telemetry();r=new RemotePeaks(m);r.link();for(int i=0;i<12;i++)state(r,m,null,100000+i*80,95,150);
        check(is(2,95)&&is(15,150)&&!r.fromCar(),"an older car: the phone's own, power too: "+Peaks.line());
        r.link();state(r,m,null,160000,90,20);check(is(2,95),"a short loss keeps it");
        check(!r.clear()&&is(2,Float.NaN),"clear: only here");
        for(int i=0;i<12;i++)state(r,m,null,170000+i*80,97,20);r.link();state(r,m,null,170000+700000,60,20);check(is(2,60),"after 10 min away a new drive: "+Peaks.line());
        // the outlet: a changed line only
        CarOutlet.peakClear=false;check(CarOutlet.command("{\"cmd\":\"peakclr\"}")==null&&CarOutlet.peakClear,"the car takes 최고값 지우기");CarOutlet.peakClear=false;
        System.out.println("RemotePeaksTest OK");
    }
}
