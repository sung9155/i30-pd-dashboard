import com.i30pd.seconddisplay.DemoDrive;
import com.i30pd.seconddisplay.DriveLog;
import com.i30pd.seconddisplay.Frame;
import com.i30pd.seconddisplay.LastCar;
import java.io.File;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 주행 리포트 (DriveLog) and 마지막 차 상태 (LastCar): a drive from the engine's start to its stop, a short stop or drop
 *  joined, a long one splits; the summary's numbers; too short dropped; replay / demo / test lines never fed (live());
 *  a restart mid-drive goes on; old drives pruned; the last state kept per value and read back; the demo's lines read. */
public final class DriveLogTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static Map<String,Double> line(double kmh,double rpm){Map<String,Double> m=new HashMap<String,Double>();m.put("차량 속도",kmh);m.put("엔진 회전수",rpm);
        m.put("순간 연료소모",6.0);m.put("부스트 (계산)",rpm/5000);m.put("냉각수 온도",90.0);m.put("유온",95.0);m.put("횡가속",0.05);m.put("종가속",0.02);m.put("브레이크 압력",0.0);m.put("가속 페달",20.0);return m;}
    /** n seconds at kmh, 10 lines a second from wall t; returns the end. */
    static long drive(DriveLog d,long t,int s,double kmh,double rpm,List<DriveLog.Trip> out){for(int i=0;i<s*10;i++){t+=100;DriveLog.Trip x=d.feed(line(kmh,rpm),t);if(x!=null)out.add(x);if(rpm>0||kmh>0)ref(t,kmh);}return t;}   // engine off: neither counts
    /** The car's count for the same speeds (TripSummary.Harsh, all_dup 4A): the phone's must equal it. */
    static com.veloster.vehicle.TripSummary.Harsh REF=new com.veloster.vehicle.TripSummary.Harsh();static int refL,refB;
    static void ref(long t,double kmh){int h=REF.speed(t,(float)kmh);if(h==com.veloster.vehicle.TripSummary.Harsh.LAUNCH)refL++;else if(h==com.veloster.vehicle.TripSummary.Harsh.BRAKE)refB++;}
    static void refNew(){REF=new com.veloster.vehicle.TripSummary.Harsh();refL=refB=0;}
    public static void main(String[] a)throws Exception{
        File dir=Files.createTempDirectory("trips").toFile();long t0=1_800_000_000_000L,t=t0;
        DriveLog d=new DriveLog(dir,t);List<DriveLog.Trip> done=new java.util.ArrayList<DriveLog.Trip>();
        refNew();t=drive(d,t,5,0,800,done);t=drive(d,t,600,60,2000,done);   // 10 min at 60 km/h: 10 km
        check(d.driving()&&done.isEmpty(),"under way");
        t=drive(d,t,60,0,0,done);   // the engine off a minute, then on again: the same drive
        t+=120000;t=drive(d,t,300,72,2400,done);   // and a 2-minute drop (no lines) before 5 more min at 72
        check(done.isEmpty()&&d.tick(t+60000)==null,"a short stop and a short drop join");
        DriveLog.Trip x=d.tick(t+DriveLog.JOIN_MS+1);check(x!=null&&!d.driving(),"nothing for JOIN_MS: the drive ends");
        check(Math.abs(x.km-16.0)<0.2,"distance 10 + 6 km: "+x.km);
        check(Math.abs(x.ms-(605+300)*1000)<2000,"time: engine running and integrated only: "+x.ms);
        check(Math.abs(x.avgKmh()-x.km/(x.ms/3600000.0))<1e-9&&x.maxKmh==72&&x.maxRpm==2400,"avg / max: "+x.avgKmh());
        check(Math.abs(x.kmPerL()-x.fuelKm/(x.ms/3600000.0*6))<0.05&&x.kmPerL()>10&&x.kmPerL()<12,"6 L/h at 60 then 72 km/h: 10.6 km/L: "+x.kmPerL());
        check(Math.abs(x.maxBoost-0.48)<1e-6&&x.maxCool==90&&x.maxOil==95,"highest boost, coolant, oil");
        check(x.smooth>=90,"a calm drive scores (SmoothCombo): "+x.smooth);
        check(x.launches==refL&&x.brakes==refB&&refL==1,"급가속 · 급제동 as the car counts them (0 to 60 in a line is one launch): "+x.launches+"/"+x.brakes+" vs "+refL+"/"+refB);
        check(x.kmh!=null&&x.kmh.length>80&&x.kmh[10]==60,"graph: 10 s buckets");
        boolean gap=false;for(int v:x.kmh)gap|=v<0;check(gap,"the drop shows as a break in the graph");
        // a harsh brake and a launch count
        long u=t+10*DriveLog.JOIN_MS;List<DriveLog.Trip> d2=new java.util.ArrayList<DriveLog.Trip>();
        refNew();u=drive(d,u,120,50,2000,d2);
        for(int i=1;i<=10;i++){u+=100;double v=50-2.0*i;d.feed(line(v,2000),u);ref(u,v);}   // 50 to 30 in a second: -20 km/h/s, a hard brake
        u=drive(d,u,60,30,2000,d2);for(int i=1;i<=10;i++){u+=100;double v=30+1.5*i;d.feed(line(v,3000),u);ref(u,v);}u=drive(d,u,60,45,2000,d2);   // +15 km/h/s
        for(int i=0;i<30;i++){u+=100;Map<String,Double> m=line(45,2000);m.put("브레이크 압력",i*4.0);m.put("종가속",0.4);d.feed(m,u);ref(u,45);}   // pressure and G alone: the ride score's, not a count
        u=drive(d,u,60,45,2000,d2);
        DriveLog.Trip y=d.tick(u+DriveLog.JOIN_MS+1);check(y!=null&&y.brakes==1&&y.launches==1&&y.brakes==refB&&y.launches==refL,"harsh brake and launch counted as the car does: "+(y==null?"none":y.brakes+" / "+y.launches+" vs "+refB+" / "+refL));
        // too short: dropped
        long s=u+10*DriveLog.JOIN_MS;drive(d,s,30,10,1500,d2);check(d.tick(s+30000+DriveLog.JOIN_MS+1)==null,"a drive under 0.2 km is dropped");
        check(d.trips.size()==2&&d.trips.get(0)==y,"the list, newest first");
        // read back: a new log (the app restarted) has them; the graph loads from its file
        DriveLog r=new DriveLog(dir,u+20*DriveLog.JOIN_MS);check(r.trips.size()==2&&Math.abs(r.trips.get(1).km-x.km)<0.01,"kept and read back");
        check(r.trips.get(1).kmh==null&&r.graph(r.trips.get(1)).kmh.length==x.kmh.length,"the graph comes from its own file");
        // a restart mid-drive: open.json goes on with the same drive
        long m0=u+40*DriveLog.JOIN_MS;DriveLog a1=new DriveLog(dir,m0);long m=drive(a1,m0,300,60,2000,d2);
        check(new File(dir,"open.json").isFile()&&!new File(dir,"open.tmp").exists(),"the drive under way written aside, then put in place (no open.tmp left)");
        DriveLog a2=new DriveLog(dir,m+60000);check(a2.driving(),"restarted a minute later: still the same drive");
        m=drive(a2,m+60000,300,60,2000,d2);DriveLog.Trip z=a2.tick(m+DriveLog.JOIN_MS+1);check(z!=null&&z.km>10-60*DriveLog.SAVE_MS/3600000.0-0.05&&z.km<10.1,"both halves in one drive, less the unsaved last seconds (SAVE_MS): "+(z==null?0:z.km));
        DriveLog a3=new DriveLog(dir,m);drive(a3,m,300,60,2000,d2);DriveLog a4=new DriveLog(dir,m+300000+DriveLog.JOIN_MS+5000);
        check(!a4.driving()&&a4.trips.get(0).km>4.4,"restarted too late: that drive is finished and kept");
        // the phone's clock set back mid-drive (a time sync): the drive goes on, nothing throws
        {DriveLog c0=new DriveLog(Files.createTempDirectory("trips").toFile(),t0);long w=drive(c0,t0,30,60,2000,d2);
         w=drive(c0,w-60000,30,60,2000,d2);check(c0.driving(),"clock back a minute: still driving");
         DriveLog.Trip k=c0.tick(w+DriveLog.JOIN_MS+1);check(k!=null&&Math.abs(k.km-1.0)<0.05,"both minutes counted: "+(k==null?0:k.km));}
        // 리포트 → hold → 지우기: that drive's summary and graph go, the others stay; one not in the list (under way): no
        {File dd=Files.createTempDirectory("trips").toFile();DriveLog k=new DriveLog(dd,t0);
         long w=drive(k,t0,60,60,2000,d2);k.tick(w+DriveLog.JOIN_MS+1);w+=10*DriveLog.JOIN_MS;w=drive(k,w,60,60,2000,d2);k.tick(w+DriveLog.JOIN_MS+1);
         check(k.trips.size()==2,"two drives: "+k.trips.size());DriveLog.Trip old=k.trips.get(1),young=k.trips.get(0);
         check(new File(dd,"g_"+old.start+".json").exists(),"its graph file");
         check(k.delete(old)&&k.trips.size()==1&&k.trips.get(0)==young&&!new File(dd,"g_"+old.start+".json").exists(),"deleted with its graph");
         check(new DriveLog(dd,w).trips.size()==1,"gone after a restart too");
         check(!k.delete(old)&&!k.delete(null),"not twice");
         // the car sends its last five summaries again at each connection: a deleted one stays away (12-26), after a restart too
         Map<String,Object> cs=new HashMap<String,Object>();cs.put("start",(double)old.start);cs.put("end",(double)old.end);cs.put("ms",(double)old.ms);cs.put("km",old.km);cs.put("car",(double)old.start);
         check(k.car(cs)==null&&new DriveLog(dd,w).car(cs)==null&&k.trips.size()==1,"deleted before the car's summary of it came: not back");
         cs.put("start",(double)(w+50*DriveLog.JOIN_MS));cs.put("end",(double)(w+50*DriveLog.JOIN_MS+60000));cs.put("car",(double)(w+50*DriveLog.JOIN_MS));
         DriveLog.Trip other=k.car(cs);check(other!=null&&k.trips.contains(other),"another drive of the car is taken");
         check(k.delete(other)&&k.car(cs)==null&&new DriveLog(dd,w).car(cs)==null,"the car's own summary, deleted: not back");
         drive(k,w+10*DriveLog.JOIN_MS,30,60,2000,d2);check(k.driving()&&k.trips.size()==1,"the drive under way is not in the list");}
        // replay, demo and the test path never feed it
        check(DriveLog.live(true,false)&&!DriveLog.live(false,false)&&!DriveLog.live(true,true),"only the connected car's lines");
        // old ones go
        int before=a4.trips.size();int gone=a4.prune((y.start+z.start)/2+DriveLog.KEEP_MS);
        check(gone==2&&a4.trips.size()==before-2&&!new File(dir,"g_"+x.start+".json").exists()&&new DriveLog(dir,t0).trips.size()==before-2,"pruned past a year: "+gone);
        // totals
        double[] tot=DriveLog.total(a4.trips,0,Long.MAX_VALUE);check(tot[4]==a4.trips.size()&&tot[0]>0,"totals");
        long wk=DriveLog.weekStart(t0);java.util.Calendar c=java.util.Calendar.getInstance();c.setTimeInMillis(wk);check(c.get(java.util.Calendar.DAY_OF_WEEK)==java.util.Calendar.MONDAY&&wk<=t0&&t0-wk<7*86400000L,"week from Monday");
        // a real drive's recording, if this machine has it: one report
        lastCar();demo();
        System.out.println("PASS DriveLogTest");
    }
    static void lastCar(){
        LastCar c=new LastCar();check(!c.any(),"nothing yet");
        Map<String,Double> m=new HashMap<String,Double>();m.put("주행거리",23456.5);m.put("앞 왼쪽 공기압",35.0);m.put("배터리 전압",12.6);
        check(c.feed(m,1000),"kept");Map<String,Double> n=new HashMap<String,Double>();n.put("배터리 전압",14.1);n.put("차량 속도",30.0);c.feed(n,5000);
        check(c.v[LastCar.FL]==35&&c.v[LastCar.BAT]==14.1&&c.at==5000,"each value keeps its last one");
        c.maint="엔진오일";c.maintDue=25000;
        LastCar r=LastCar.load(c.save());check(r.at==5000&&r.v[LastCar.ODO]==23456.5&&r.v[LastCar.FL]==35&&Double.isNaN(r.v[LastCar.FR])&&r.maint.equals("엔진오일")&&Math.abs(r.maintLeft()-1543.5)<0.01,"saved and read back: "+c.save());
        check(!r.old(5000+LastCar.OLD_MS)&&r.old(5001+LastCar.OLD_MS),"old after a day");
        check(LastCar.load("garbage").at==0&&LastCar.load(null).at==0,"a broken line: nothing");
        com.veloster.i18n.UiText.configure("ko","ko");check(LastCar.ago(3*3600000L+5).equals("3시간 전")&&LastCar.ago(20000).equals("방금"),"ago");
    }
    private static double kmh(String line){Frame f=new Frame();f.feed(DemoDrive.labels());f.feed(line);return f.values.get("차량 속도");}
    static void demo(){
        Frame f=new Frame();f.feed(DemoDrive.labels());check(f.labels().length==com.veloster.vehicle.Telemetry.LABELS.length,"labels");
        {String[] L=com.veloster.vehicle.Telemetry.LABELS;StringBuilder s=new StringBuilder("{\"seq\":1,\"v\":[");for(int i=0;i<L.length;i++)s.append(i>0?",":"").append(i==82?"91.0":"null");
         Frame o=new Frame();String wire=com.veloster.vehicle.CarOutlet.labels();o.feed(wire);o.feed(s.append("]}").toString());   // slot 82's key from before: still sent, read back as 82
         check(wire.contains("\""+com.veloster.vehicle.Telemetry.OIL_ECU_KEY_V1+"\"")&&!wire.contains("\""+L[82]+"\"")&&o.values.get(L[82])==91.0,"oil 82: the old key on the wire, slot 82 on the phone");
         check(com.veloster.vehicle.Telemetry.pick(82)==1&&com.i30pd.seconddisplay.Pages.validValue(82)==1&&com.i30pd.seconddisplay.Pages.SPARE[0]==1
             &&!com.veloster.vehicle.Tiles.available(82,com.veloster.vehicle.VehicleProfile.PETROL_DCT)&&!L[82].contains("후보"),"82 picked before reads as 유온 (1), no 후보 shown");}
        DemoDrive d=new DemoDrive();double max=0,maxRpm=0;boolean stopped=false;
        for(int i=0;i<2400;i++){check(f.feed(d.line(i*0.1)),"a state line at "+i);double v=f.values.get("차량 속도");max=Math.max(max,v);maxRpm=Math.max(maxRpm,f.values.get("엔진 회전수"));if(i>1300&&i<1400&&v==0)stopped=true;}
        check(max>100&&maxRpm>5000&&stopped,"the demo drives, revs and stops: "+max+" "+maxRpm);
        // 재생 바's seek (owner 12-10): a new drive asked for 30 s gets there from 0 (the launch under way, not a standstill),
        // the same as one played up to it; 8× (0.648 s a line) steps through and lands near
        DemoDrive p=new DemoDrive(),fast=new DemoDrive();String lp=null;for(int i=0;i<=300;i++)lp=p.line(i*0.1);for(double t=0;t<30;t+=0.648)fast.line(t);
        double played=kmh(lp),sought=kmh(new DemoDrive().line(30)),quick=kmh(fast.line(30));
        check(sought>50&&Math.abs(sought-played)<0.01&&Math.abs(quick-played)<3,"seek to 30 s: "+sought+" played "+played+" 8× "+quick);
    }
}
