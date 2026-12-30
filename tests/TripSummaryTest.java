import com.i30pd.seconddisplay.DriveLog;
import com.i30pd.seconddisplay.Frame;
import com.veloster.vehicle.SettingsBackup;
import com.veloster.vehicle.TripSummary;
import java.io.File;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 시동 끈 뒤 주행 요약: the car's sums (TripSummary: time, distance, speeds, fuel, peaks, 급가속 · 급제동 by the speed's rate),
 *  its end at ACC off or after QUIET_MS, too short dropped, the newest KEEP kept and sent as one line; the phone (Frame,
 *  DriveLog.car) takes each once, one with its own drive of the same time, a drive of its own when it was away. */
public final class TripSummaryTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static long now,wall;static String ended;
    /** s seconds at a constant speed change: from v0 to v1 (km/h), 10 states a second. */
    static void go(TripSummary t,double s,double v0,double v1,float rpm){
        int k=(int)Math.round(s*10);
        for(int i=1;i<=k;i++){now+=100;wall+=100;float v=(float)(v0+(v1-v0)*i/k);
            String l=t.feed(now,wall,rpm,v,now,rpm>3000?1.2f:0.3f,90,rpm>0?98:Float.NaN,6f,12000f+(float)(now/3600000.0*60));if(l!=null)ended=l;}
    }
    static double num(Map<String,Object> m,String k){Object o=m.get(k);return o instanceof Number?((Number)o).doubleValue():Double.NaN;}
    public static void main(String[] a)throws Exception{
        now=1000;wall=1_800_000_000_000L;long w0=wall;
        TripSummary t=new TripSummary();
        check(t.end(wall)==null&&!t.active(),"nothing yet: no line");
        go(t,5,0,0,800);check(t.active(),"the engine on: a drive");
        go(t,10,0,60,2500);   // 6 km/h a second: no launch
        go(t,600,60,60,2000);   // 10 min at 60
        go(t,4,60,0,1500);   // 15 km/h a second: a hard brake
        go(t,3,0,36,4000);   // 12 km/h a second: a hard launch
        go(t,10,36,0,1200);   // 3.6 a second: calm
        go(t,20,0,0,800);
        String line=t.end(wall);check(line!=null&&!t.active(),"ACC off: the line, and starts over");
        Map<String,Object> m=SettingsBackup.parseJson(line);
        double km=num(m,"km"),ms=num(m,"ms");
        check(Math.abs(km-(10*30+600*60+4*30+3*18+10*18)/3600.0)<0.02,"distance: the speed's sum "+km);
        check(Math.abs(ms-652000)<300,"time: the engine on "+ms);
        check(num(m,"max_kmh")==60&&num(m,"rpm")==4000&&Math.abs(num(m,"boost")-1.2)<1e-3&&num(m,"cool")==90&&num(m,"oil")==98,"peaks "+line);
        check(Math.abs(num(m,"fuel_l")-6*ms/3600000)<0.01,"fuel: 6 L/h for the time");
        check(num(m,"launch")==1&&num(m,"brake")==1,"one hard launch (12 km/h/s), one hard brake (15), the gentle ones not: "+m.get("launch")+" / "+m.get("brake"));
        check(num(m,"car")==w0+100&&num(m,"start")==w0+100&&num(m,"smooth")==-1,"its id is its start; no 승차감 from the car");
        System.out.println("TripSummary: "+TripSummary.log(line)+" (launch >= "+TripSummary.LAUNCH_KMH_S+" km/h/s, brake >= "+TripSummary.BRAKE_KMH_S+" km/h/s over "+TripSummary.RATE_MS+" ms)");
        // a hybrid: 10 min on its motor (0 rpm) are part of the drive, with their distance; standing at 0 rpm for QUIET_MS still ends it
        {TripSummary u=new TripSummary();ended=null;go(u,60,60,60,1500);go(u,600,60,60,0);check(ended==null,"0 rpm at 60 km/h: still driving");go(u,60,60,60,1500);
         Map<String,Object> q=SettingsBackup.parseJson(u.end(wall));check(Math.abs(num(q,"km")-12)<.05&&Math.abs(num(q,"ms")-720000)<300,"the motor's km count: "+num(q,"km"));
         u=new TripSummary();go(u,60,60,60,1500);go(u,121,0,0,0);check(ended!=null,"parked, the engine off: over");}
        // one episode counts once; a brake from 100 at 9 km/h/s does not count, at 12 counts
        {TripSummary u=new TripSummary();go(u,1,0,0,800);go(u,8,0,100,5000);go(u,20,100,100,2500);go(u,10,100,10,1500);go(u,5,10,70,2000);go(u,5,70,10,1500);
         Map<String,Object> q=SettingsBackup.parseJson(u.end(wall));check(num(q,"launch")==2&&num(q,"brake")==1,"0-100 in 8 s once, 10-70 in 5 s once; 100-10 in 10 s no, 70-10 in 5 s yes: "+q.get("launch")+" / "+q.get("brake"));}
        // a hole in the speed (no samples 3 s) is no rate
        {TripSummary u=new TripSummary();go(u,60,30,30,2000);now+=3000;wall+=3000;go(u,1,0,0,800);go(u,20,0,0,800);go(u,20,0,30,1500);
         Map<String,Object> q=SettingsBackup.parseJson(u.end(wall));check(num(q,"brake")==0,"30 to 0 across a 3 s hole: not a brake");}
        // too short: dropped; the engine away QUIET_MS ends it by itself
        {TripSummary u=new TripSummary();go(u,30,10,10,1500);check(u.end(wall)==null,"under 0.2 km: no line");
         ended=null;go(u,120,40,40,2000);go(u,TripSummary.QUIET_MS/1000.0-1,0,0,0);check(ended==null&&u.active(),"engine off under QUIET_MS: still the drive");
         go(u,3,0,0,0);check(ended!=null&&!u.active(),"QUIET_MS without the engine: the drive ends (no ACC broadcast)");}
        // kept: the newest KEEP, newest first; the same line twice once
        String kept=null;String[] lines=new String[7];
        for(int i=0;i<7;i++){TripSummary u=new TripSummary();go(u,1,0,0,800);go(u,60+i,50,50,2000);lines[i]=u.end(wall);kept=TripSummary.keep(kept,lines[i]);}
        kept=TripSummary.keep(kept,lines[6]);
        String[] k=kept.split("\n");check(k.length==TripSummary.KEEP&&k[0].equals(lines[6])&&k[4].equals(lines[2]),"5 kept, newest first, no twin");
        String out=TripSummary.outLine(kept);check(TripSummary.outLine(null)==null,"none: no line");
        Frame f=new Frame();f.feed(out);check(f.kind==Frame.TRIPS&&f.trips.size()==5&&Frame.liveOnly(Frame.TRIPS),"the phone reads the line (a replay's is not this car now)");
        // the phone away: each a drive of its own, no graph, in its place by time; again (next connection): nothing new
        File dir=Files.createTempDirectory("trips").toFile();DriveLog d=new DriveLog(dir,wall);int got=0;
        for(int i=f.trips.size()-1;i>=0;i--)if(d.car(f.trips.get(i))!=null)got++;
        check(got==5&&d.trips.size()==5&&d.trips.get(0).car==(long)num(SettingsBackup.parseJson(lines[6]),"car"),"5 new drives, the newest on top");
        check(d.trips.get(0).start>d.trips.get(4).start&&d.graph(d.trips.get(0)).kmh.length==0,"newest first; no graph");
        for(Map<String,Object> x:f.trips)check(d.car(x)==null,"sent again: had already");
        DriveLog back=new DriveLog(dir,wall);check(back.trips.size()==5&&back.trips.get(0).car>0,"kept with its car id after a restart");
        for(Map<String,Object> x:f.trips)check(back.car(x)==null,"and still had after a restart");
        // the phone connected the whole drive: one drive, the car's numbers, the phone's graph
        {File dd=Files.createTempDirectory("trips").toFile();long pw=wall+3600000;DriveLog p=new DriveLog(dd,pw);TripSummary c=new TripSummary();
         now+=3600000;wall=pw;long nw=wall;
         for(int i=0;i<6000;i++){now+=100;wall+=100;c.feed(now,wall,2000,50,now,0.4f,88,95,5,Float.NaN);
             if(i>=50&&i<5900){Map<String,Double> v=new HashMap<String,Double>();v.put("차량 속도",50.0);v.put("엔진 회전수",2000.0);p.feed(v,wall);}}   // the phone joins 5 s late, drops 10 s early
         check(p.driving()&&p.trips.isEmpty(),"the phone's drive under way");
         String cl=c.end(wall);DriveLog.Trip one=p.car(SettingsBackup.parseJson(cl));
         check(one!=null&&!p.driving()&&p.trips.size()==1&&p.trips.get(0)==one,"ACC off: the phone's drive ends and is the car's: one drive");
         check(one.car==nw+100&&Math.abs(one.km-50*600/3600.0)<0.02&&one.start>nw+100,"the car's distance (all of it), the phone's start (its graph's name): "+one.km);
         check(p.graph(one).kmh.length>50,"the phone's graph kept");
         check(p.car(SettingsBackup.parseJson(cl))==null&&p.trips.size()==1,"the next connection sends it again: still one");
         DriveLog r=new DriveLog(dd,wall);check(r.trips.size()==1&&r.trips.get(0).car==one.car&&r.graph(r.trips.get(0)).kmh.length>50,"one after a restart, with its graph");}
        // the phone's finished drive of the same time (joined after JOIN_MS) becomes the car's too
        {File dd=Files.createTempDirectory("trips").toFile();long pw=wall+3600000;DriveLog p=new DriveLog(dd,pw);TripSummary c=new TripSummary();now+=3600000;wall=pw;
         for(int i=0;i<3000;i++){now+=100;wall+=100;c.feed(now,wall,2000,40,now,0.4f,88,95,5,Float.NaN);Map<String,Double> v=new HashMap<String,Double>();v.put("차량 속도",40.0);v.put("엔진 회전수",2000.0);p.feed(v,wall);}
         String cl=c.end(wall);check(p.tick(wall+DriveLog.JOIN_MS+1)!=null&&p.trips.size()==1&&p.trips.get(0).car==0,"the phone ended its own first");
         check(p.car(SettingsBackup.parseJson(cl))==p.trips.get(0)&&p.trips.size()==1&&p.trips.get(0).car>0,"then the car's: the same drive");}
        System.out.println("PASS TripSummaryTest");
    }
}
