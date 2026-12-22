import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.FileInputStream;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/** 실차 기록 회귀 시험 (owner 12-19 E1): short cuts of our car's real hscan (tests/drive/*.hscb.gz, scripts/drive_cut.py) play
 *  into a Telemetry and CarEngine's tick the way the car feeds them (Telemetry.hscanPd per slot, a tick per block no closer
 *  than CarEngine.Pace.MIN_GAP_MS), no screen, and what the engine judged is compared with tests/drive/expected.txt:
 *  the runs (0-100, 60-100, 80-120, 60-120, 0-60, 201 m, 400 m, 100-0), the shift beeps, the downshift cues, LAST SHIFT's
 *  다운시프트 맞춤 (ShiftCoach), 주행 요약's distance, fuel and 급가속 · 급제동 (TripSummary). A change in any engine calculation
 *  that moves a real drive's result turns CI red; when the change is meant, write the new values:
 *    python scripts/test.py  (fails, prints both)  then  java ... -Ddrive.update=true DriveReplayTest  or  DRIVE_UPDATE=1.
 *  Each cut runs in a class loader of its own: CarEngine's and DriveStats' statics start fresh, as at an app start.
 *  Cuts: town_1202 (36 s in town, under 40 km/h, a bin with real times), stopgo_1029 (0-84 s: stops and starts in traffic),
 *  city_1029 (84-180 s; both from one 10 min drive, the old raw log with fuel and spark: times spread evenly).
 *  made_pull is no recording (drive_cut.py made): a full-throttle pull through 60-100, 80-120, 60-120, three upshifts and the beeps.
 *  It has no spark slot (0x0c), as a bin of 12-02: the profile reads diesel until the rpm passes 5200 (Telemetry.profile). No
 *  circuit lap: no recording with GPS fixes yet. */
public final class DriveReplayTest {
    static final String DIR="tests/drive/";
    static final String[] CUTS={"made_pull","town_1202","stopgo_1029","city_1029"};

    public static void main(String[] args)throws Exception{
        String[] cp=System.getProperty("java.class.path").split(java.io.File.pathSeparator);
        java.net.URL[] urls=new java.net.URL[cp.length];for(int i=0;i<cp.length;i++)urls[i]=new java.io.File(cp[i]).toURI().toURL();
        StringBuilder got=new StringBuilder();
        for(String c:CUTS){
            java.net.URLClassLoader l=new java.net.URLClassLoader(urls,ClassLoader.getPlatformClassLoader());
            got.append(l.loadClass("DriveReplayTest$Run").getMethod("run",String.class,String.class).invoke(null,c,DIR+c+".hscb.gz")).append('\n');
            l.close();
        }
        java.nio.file.Path want=java.nio.file.Paths.get(DIR+"expected.txt");
        if(Boolean.getBoolean("drive.update")||System.getenv("DRIVE_UPDATE")!=null){
            java.nio.file.Files.write(want,got.toString().getBytes("UTF-8"));System.out.print(got);System.out.println("WROTE: "+want);return;}
        String w=new String(java.nio.file.Files.readAllBytes(want),"UTF-8").replace("\r\n","\n");
        if(!w.equals(got.toString())){
            String[] a=w.split("\n"),b=got.toString().split("\n");StringBuilder d=new StringBuilder();
            for(int i=0;i<Math.max(a.length,b.length);i++){String x=i<a.length?a[i]:"",y=i<b.length?b[i]:"";if(!x.equals(y))d.append("\n  was: ").append(x).append("\n  now: ").append(y);}
            throw new AssertionError("a real drive's results moved (tests/drive/expected.txt; meant: DRIVE_UPDATE=1):"+d);
        }
        System.out.println("PASS: DriveReplayTest ("+CUTS.length+" cuts)");
    }

    /** One cut, in its own class loader. */
    public static final class Run {
        public static String run(String name,String file)throws Exception{
            com.veloster.vehicle.Telemetry m=new com.veloster.vehicle.Telemetry();
            com.veloster.vehicle.TripSummary trip=new com.veloster.vehicle.TripSummary();
            int frames=0,ticks=0,beeps=0,downs=0;long last=Long.MIN_VALUE/2,end=0;StringBuilder dg=new StringBuilder();
            DataInputStream in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(new FileInputStream(file))));
            try{byte[] h=new byte[6];in.readFully(h);if(!"HSCB1\n".equals(new String(h,"US-ASCII")))throw new AssertionError(file+": not HSCB1");
                while(true){long t;try{t=in.readInt()&0xffffffffL;}catch(EOFException e){break;}
                    int n=in.readUnsignedByte();
                    for(int k=0;k<n;k++){int f=in.readUnsignedByte(),s=in.readUnsignedByte();byte[] d=new byte[s];in.readFully(d);m.hscanPd(0xc7,f,d,t);}
                    frames++;end=t;
                    if(t-last<com.veloster.vehicle.CarEngine.Pace.MIN_GAP_MS)continue;   // the car: a tick per block, never closer than 30 ms
                    last=t;ticks++;
                    com.veloster.vehicle.CarEngine.step(m,t,0,0,com.veloster.vehicle.ClusterPicker.MANUAL,new int[]{1,1,1});   // 람다 (수동) screen: the downshift cues are judged there
                    if(com.veloster.vehicle.CarEngine.beep)beeps++;
                    int g=com.veloster.vehicle.CarEngine.downGear;if(g>0){downs++;dg.append(g);}
                    trip.feed(com.veloster.vehicle.CarEngine.state.samples,t,1000000+t);trip.publish();}}
            finally{in.close();}
            com.veloster.vehicle.DriveStats st=com.veloster.vehicle.CarEngine.stats;com.veloster.vehicle.ShiftCoach co=st.coach;
            com.veloster.vehicle.VehicleProfile p=m.profile();
            double km=com.veloster.vehicle.TripSummary.sumKm,fkm=com.veloster.vehicle.TripSummary.sumFuelKm,fl=com.veloster.vehicle.TripSummary.sumFuelL;
            String line=String.format(Locale.US,"%s: %d frames %.1f s, %d ticks, %s %s | max %s km/h %s rpm %s bar | 0-100 %s, 60-100 %s, 80-120 %s, 60-120 %s, 0-60 %s, 201 m %s, 400 m %s, 100-0 %s m"
                    +" | beeps %d, down cues %d [%s], shifts %d, downshifts %d matched %d avg %s rpm | trip %.3f km, fuel %.4f L over %.3f km (%s km/L), launches %s",
                name,frames,end/1000.0,ticks,p.fuel,p.trans,
                f(st.maxSpeed,1),f(st.maxRpm,0),f(st.maxBoost,2),
                f(st.last[0],2),f(st.last[1],2),f(st.last[2],2),f(st.last[3],2),f(st.launch60,2),f(st.eighthS,2),f(st.quarterLastS,2),f(st.brakeLastM,1),
                beeps,downs,dg,co.count,co.downs,co.downsMatched,f(co.downAvg(),0),
                km,fl,fkm,fl>0?String.format(Locale.US,"%.1f",fkm/fl):"-",harsh(trip));
            // 다운시프트 맞춤 (12-19): a real drive's DCT downshifts mostly reach the new gear; 0 % was the rpm read at the gear
            // value's change (the gap), so this holds even if expected.txt is rewritten
            if(co.downs>=com.veloster.vehicle.ShiftCoach.MIN_DOWNS&&co.downsMatched*2<co.downs)throw new AssertionError(name+": downshifts matched "+co.downsMatched+"/"+co.downs+", under half");
            return line;
        }
        private static String f(float v,int d){return Float.isNaN(v)?"-":String.format(Locale.US,"%."+d+"f",v);}
        /** 급가속 · 급제동 counts from the drive's summary line ("launch":N,"brake":M), as the phone gets them. */
        private static String harsh(com.veloster.vehicle.TripSummary t){
            String l=t.end(2000000);if(l==null)return "-";
            java.util.regex.Matcher a=java.util.regex.Pattern.compile("\"launch\":(\\d+)").matcher(l),b=java.util.regex.Pattern.compile("\"brake\":(\\d+)").matcher(l);
            return (a.find()?a.group(1):"?")+", brakes "+(b.find()?b.group(1):"?");
        }
    }
}
