package com.i30pd.seconddisplay;

import com.veloster.vehicle.SettingsBackup;
import com.veloster.vehicle.Telemetry;
import com.veloster.vehicle.TripSummary;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 주행 리포트: the car's live values grouped into drives, from the engine's start to its stop or the link's end; a stop or a
 *  drop shorter than JOIN_MS joins the next part to the same drive. A finished drive is one summary (distance, time, speeds,
 *  fuel when the car sends 순간 연료소모, the highest boost / rpm / coolant / oil, the 승차감 score and harsh counts from
 *  SmoothCombo) and a small graph (speed and rpm every BUCKET_MS). Kept in the phone only:
 *  trips.jsonl (a summary a line), g_<start>.json (its graph), open.json (the drive under way, so a restart goes on).
 *  Older than KEEP_MS goes. Fed only with the connected car's lines (never a replay or the test path). Times are wall ms.
 *  Plain Java: host-tested. Locked: the line thread feeds, the screen reads. */
public final class DriveLog {
    public static final long JOIN_MS=300000,BUCKET_MS=10000,KEEP_MS=365L*86400000L,SAVE_MS=30000;
    /** Longest gap between two lines still integrated (a Bluetooth hiccup); longer gaps count no time or distance. */
    public static final long GAP_MS=5000;
    /** A drive shorter than this is dropped (the engine started, nothing driven). */
    public static final double MIN_KM=0.2;
    /** Graph points kept at most: past it the buckets merge two into one. */
    public static final int MAX_POINTS=720;

    public static final class Trip {
        public long start,end,ms;public double km,maxKmh,fuelKm,fuelL,maxBoost=Double.NaN,maxRpm=Double.NaN,maxCool=Double.NaN,maxOil=Double.NaN;
        public int smooth=-1,launches,brakes;
        /** The 12 V battery (the car's sensor), nothing in it for a car or a car app without it. */
        public final TripSummary.Battery bat=new TripSummary.Battery();
        /** The car's summary in it (TripSummary, sent at ACC off): its id (the car's start, wall ms), 0 = the phone's alone. */
        public long car;
        /** The graph (null until loaded for a summary from the list): speed km/h and rpm a bucket, -1 where nothing came. */
        public int[] kmh,rpm;public long bucket=BUCKET_MS;
        public double avgKmh(){return ms<=0?Double.NaN:km/(ms/3600000.0);}
        /** km/L over the time fuel came (NaN: the car did not send it). */
        public double kmPerL(){return fuelL>0.01&&fuelKm>0?fuelKm/fuelL:Double.NaN;}
        String summary(){
            StringBuilder b=new StringBuilder("{\"v\":1,\"start\":").append(start).append(",\"end\":").append(end).append(",\"ms\":").append(ms)
                .append(",\"km\":").append(d(km)).append(",\"max_kmh\":").append(d(maxKmh)).append(",\"fuel_km\":").append(d(fuelKm)).append(",\"fuel_l\":").append(d(fuelL))
                .append(",\"boost\":").append(d(maxBoost)).append(",\"rpm\":").append(d(maxRpm)).append(",\"cool\":").append(d(maxCool)).append(",\"oil\":").append(d(maxOil))
                .append(",\"smooth\":").append(smooth).append(",\"launch\":").append(launches).append(",\"brake\":").append(brakes);
            if(car>0)b.append(",\"car\":").append(car);
            b.append(bat.json());
            return b.append('}').toString();
        }
        String graph(){StringBuilder b=new StringBuilder("{\"b\":").append(bucket).append(",\"kmh\":");ints(b,kmh);b.append(",\"rpm\":");ints(b,rpm);return b.append('}').toString();}
        static Trip of(Map<String,Object> m){
            if(m==null||!(m.get("start") instanceof Number))return null;
            Trip t=new Trip();t.start=l(m,"start");t.end=l(m,"end");t.ms=l(m,"ms");t.km=x(m,"km");t.maxKmh=x(m,"max_kmh");t.fuelKm=x(m,"fuel_km");t.fuelL=x(m,"fuel_l");
            t.maxBoost=x(m,"boost");t.maxRpm=x(m,"rpm");t.maxCool=x(m,"cool");t.maxOil=x(m,"oil");t.smooth=(int)l(m,"smooth");t.launches=(int)l(m,"launch");t.brakes=(int)l(m,"brake");t.car=l(m,"car");
            if(m.containsKey("smooth")&&!(m.get("smooth") instanceof Number))t.smooth=-1;
            t.bat.read(m);
            return t;
        }
        void graph(Map<String,Object> m){if(m==null)return;bucket=Math.max(1000,l(m,"b"));kmh=arr(m.get("kmh"));rpm=arr(m.get("rpm"));}
    }
    private static String d(double v){return Double.isNaN(v)||Double.isInfinite(v)?"null":String.format(Locale.US,"%.3f",v);}
    private static void ints(StringBuilder b,int[] a){b.append('[');if(a!=null)for(int i=0;i<a.length;i++){if(i>0)b.append(',');b.append(a[i]);}b.append(']');}
    private static long l(Map<String,Object> m,String k){Object o=m.get(k);return o instanceof Number?((Number)o).longValue():0;}
    private static double x(Map<String,Object> m,String k){Object o=m.get(k);return o instanceof Number?((Number)o).doubleValue():Double.NaN;}
    @SuppressWarnings("unchecked")
    private static int[] arr(Object o){if(!(o instanceof List))return null;List<Object> l=(List<Object>)o;int[] a=new int[l.size()];
        for(int i=0;i<a.length;i++)a[i]=l.get(i) instanceof Number?((Number)l.get(i)).intValue():-1;return a;}

    private final File dir;
    /** The finished drives, newest first (a new list on each change: the screen reads it without the lock). */
    public volatile List<Trip> trips=new ArrayList<Trip>();
    /** The drive under way (null between drives). */
    /** The oil temperature (on a PD the engine ECU's, settled 2026-11-24), else slot 82's (a car before it filled 1 too). */
    static double oil(Map<String,Double> v){double o=val(v,"유온");return Double.isNaN(o)?val(v,com.veloster.vehicle.Telemetry.LABELS[com.veloster.vehicle.Telemetry.OIL_ECU]):o;}
    private Trip cur;private SmoothCombo sc;private TripSummary.Harsh harsh=new TripSummary.Harsh();
    private long lastAt,onAt,savedAt;private double odo0=Double.NaN,odo1=Double.NaN;
    private final List<double[]> pts=new ArrayList<double[]>();   // per bucket: speed sum, count, rpm sum, count

    public DriveLog(File dir,long wall){
        this.dir=dir;dir.mkdirs();
        List<Trip> l=read();Collections.reverse(l);trips=l;
        try{Map<String,Object> m=SettingsBackup.parseJson(text(new File(dir,"open.json")));resume(m,wall);}
        catch(IOException|RuntimeException e){/* none, or broken: nothing under way */}
    }

    /** One state line from the car (values by label). Returns the drive this line ended (a long gap before it), else null. */
    public synchronized Trip feed(Map<String,Double> v,long wall){
        Trip done=cur!=null&&wall-lastAt>JOIN_MS?finish():null;
        double kmh=val(v,"차량 속도"),rpm=val(v,"엔진 회전수");
        boolean on=rpm>0||kmh>0;   // rolling at 0 rpm: a hybrid on its motor
        if(cur==null){if(!on)return done;cur=new Trip();cur.start=wall;sc=new SmoothCombo(wall);harsh=new TripSummary.Harsh();onAt=0;odo0=odo1=Double.NaN;pts.clear();}
        long dt=onAt>0&&wall>onAt&&wall-onAt<=GAP_MS?wall-onAt:0;
        lastAt=wall;
        double odo=val(v,"주행거리");if(odo>0){if(Double.isNaN(odo0))odo0=odo;odo1=odo;}
        if(!on){onAt=0;return done;}
        onAt=wall;cur.end=wall;cur.ms+=dt;
        if(!Double.isNaN(kmh)){double dk=kmh*dt/3600000.0;cur.km+=dk;cur.maxKmh=Math.max(cur.maxKmh,kmh);
            double fr=val(v,"순간 연료소모");if(!Double.isNaN(fr)&&fr>=0){cur.fuelL+=fr*dt/3600000.0;cur.fuelKm+=dk;}}
        cur.maxRpm=max(cur.maxRpm,rpm);cur.maxBoost=max(cur.maxBoost,val(v,"부스트 (계산)"));cur.maxCool=max(cur.maxCool,val(v,"냉각수 온도"));cur.maxOil=max(cur.maxOil,oil(v));
        cur.bat.feed(val(v,Telemetry.LABELS[Telemetry.BAT_SOC]),val(v,Telemetry.LABELS[Telemetry.BAT_VOLTAGE]),val(v,Telemetry.LABELS[Telemetry.BAT_REF])>0);
        sc.feed(wall,kmh,val(v,"횡가속"),val(v,"종가속"),val(v,"브레이크 압력"),val(v,"가속 페달"));
        if(!Double.isNaN(kmh)){int h=harsh.speed(wall,(float)kmh);if(h==TripSummary.Harsh.LAUNCH)cur.launches++;else if(h==TripSummary.Harsh.BRAKE)cur.brakes++;}   // the car's definition (all_dup 4A)
        int b=(int)Math.max(0,(wall-cur.start)/BUCKET_MS);   // the clock set back mid-drive (a time sync): pts.get(-1) threw on the reader thread (12-09)
        while(pts.size()<=b)pts.add(new double[4]);double[] p=pts.get(b);
        if(!Double.isNaN(kmh)){p[0]+=kmh;p[1]++;}if(!Double.isNaN(rpm)){p[2]+=rpm;p[3]++;}
        if(wall-savedAt>=SAVE_MS){savedAt=wall;keep();}
        return done;
    }
    /** Whether a line feeds the drives: the connected car's own only (record: not a replay or the demo; test: not the test path). */
    public static boolean live(boolean record,boolean test){return record&&!test;}
    /** Nothing came for JOIN_MS: the drive ends (the app calls it now and then). Returns it, else null. */
    public synchronized Trip tick(long wall){return cur!=null&&wall-lastAt>JOIN_MS?finish():null;}
    /** A drive under way (for the screen). */
    public synchronized boolean driving(){return cur!=null;}

    private static double val(Map<String,Double> m,String k){Double d=m==null?null:m.get(k);return d==null||d.isInfinite()?Double.NaN:d;}
    private static double max(double a,double b){return Double.isNaN(b)?a:Double.isNaN(a)?b:Math.max(a,b);}

    /** The drive under way as a trip (summary and graph), without ending it. */
    private Trip snapshot(){
        Trip t=Trip.of(SettingsBackup.parseJson(cur.summary()));   // a copy: the odometer's distance must not feed back into the sum
        if(!Double.isNaN(odo0)&&odo1-odo0>=0&&odo1-odo0<2000&&odo1-odo0>t.km*0.8)t.km=Math.max(t.km,odo1-odo0);   // the odometer counts the joined gaps too
        t.smooth=sc.cells>=5?sc.pct():-1;   // 급가속 · 급제동 are cur's (feed, TripSummary.Harsh); the combo's own breaks score the ride only
        int m=pts.size();long bk=BUCKET_MS;int k=1;while(m>MAX_POINTS*k){k*=2;}bk*=k;int g=(m+k-1)/k;
        t.bucket=bk;t.kmh=new int[g];t.rpm=new int[g];
        for(int i=0;i<g;i++){double s=0,c=0,r=0,q=0;for(int j=i*k;j<Math.min(m,(i+1)*k);j++){double[] p=pts.get(j);s+=p[0];c+=p[1];r+=p[2];q+=p[3];}
            t.kmh[i]=c>0?(int)Math.round(s/c):-1;t.rpm[i]=q>0?(int)Math.round(r/q):-1;}
        return t;
    }
    private Trip finish(){
        Trip t=snapshot();cur=null;sc=null;pts.clear();new File(dir,"open.json").delete();
        if(t.km<MIN_KM)return null;
        try{append(t);}catch(IOException e){/* the storage went: the summary stays in this run's list */}
        List<Trip> l=new ArrayList<Trip>(trips);l.add(0,t);trips=l;
        return t;
    }
    private void append(Trip t)throws IOException{
        write(new File(dir,"g_"+t.start+".json"),t.graph(),false);
        write(new File(dir,"trips.jsonl"),t.summary()+"\n",true);
    }
    private static String text(File f)throws IOException{StringBuilder b=new StringBuilder();BufferedReader r=Recorder.reader(f);try{String l;while((l=r.readLine())!=null)b.append(l).append((char)10);}finally{r.close();}return b.toString();}
    /** t becomes f: a rename (Linux, Android: over f at once); where it will not go over f (Windows, the host tests) f goes first. */
    static boolean place(File t,File f){return t.renameTo(f)||f.delete()&&t.renameTo(f);}
    private static void write(File f,String s,boolean add)throws IOException{Writer w=new OutputStreamWriter(new FileOutputStream(f,add),"UTF-8");try{w.write(s);}finally{w.close();}}

    // ---- the drive under way, kept so a restart mid-drive goes on ----
    private void keep(){
        StringBuilder b=new StringBuilder("{\"trip\":").append(snapshot().summary()).append(",\"last\":").append(lastAt).append(",\"on\":").append(onAt)
            .append(",\"odo0\":").append(d(odo0)).append(",\"odo1\":").append(d(odo1)).append(",\"km_int\":").append(d(cur.km)).append(",\"pts\":[");
        for(int i=0;i<pts.size();i++){double[] p=pts.get(i);if(i>0)b.append(',');b.append('[').append(d(p[0])).append(',').append(d(p[1])).append(',').append(d(p[2])).append(',').append(d(p[3])).append(']');}
        b.append("],\"sc\":").append(sc.json(lastAt).trim()).append('}');
        File t=new File(dir,"open.tmp");   // aside, then in place: a kill mid-write left half a file, and the drive under way was lost at the next start
        try{write(t,b.toString(),false);if(!place(t,new File(dir,"open.json")))t.delete();}catch(IOException e){t.delete();/* next time */}
    }
    @SuppressWarnings("unchecked")
    private void resume(Map<String,Object> m,long wall){
        Trip t=Trip.of((Map<String,Object>)m.get("trip"));if(t==null)return;
        cur=t;lastAt=l(m,"last");onAt=0;odo0=x(m,"odo0");odo1=x(m,"odo1");if(!Double.isNaN(x(m,"km_int")))t.km=x(m,"km_int");
        pts.clear();if(m.get("pts") instanceof List)for(Object o:(List<Object>)m.get("pts")){double[] p=new double[4];
            if(o instanceof List)for(int i=0;i<4&&i<((List<Object>)o).size();i++){Object v=((List<Object>)o).get(i);p[i]=v instanceof Number?((Number)v).doubleValue():0;}pts.add(p);}
        sc=SmoothCombo.of((Map<String,Object>)m.get("sc"),lastAt);if(sc==null)sc=new SmoothCombo(lastAt);
        savedAt=wall;
        if(wall-lastAt>JOIN_MS||wall<lastAt)finish();   // the app was away too long: that drive is over
    }

    // ---- the list ----
    /** The summaries in trips.jsonl, oldest first. */
    private List<Trip> read(){
        List<Trip> out=new ArrayList<Trip>();File f=new File(dir,"trips.jsonl");if(!f.isFile())return out;
        try{BufferedReader r=Recorder.reader(f);try{String s;while((s=r.readLine())!=null){
            try{Trip t=Trip.of(SettingsBackup.parseJson(s));if(t!=null)out.add(t);}catch(RuntimeException e){/* a broken line: skipped */}}}finally{r.close();}}
        catch(IOException e){/* none */}
        return out;
    }
    /** Drops drives older than KEEP_MS (their summaries and graphs). Returns how many went. */
    public synchronized int prune(long wall){
        List<Trip> keep=new ArrayList<Trip>();int gone=0;
        for(Trip t:read()){if(wall-t.start>KEEP_MS){gone++;new File(dir,"g_"+t.start+".json").delete();}else keep.add(t);}
        File[] fs=dir.listFiles();if(fs!=null)for(File f:fs){String n=f.getName();   // a graph whose summary is gone
            if(n.startsWith("g_")&&n.endsWith(".json"))try{if(wall-Long.parseLong(n.substring(2,n.length()-5))>KEEP_MS)f.delete();}catch(NumberFormatException e){/* not ours */}}
        if(gone==0)return 0;
        return rewrite(keep)?gone:0;
    }
    /** 리포트 → a drive held → 지우기 (owner 12-09): its summary and graph go. Only a finished drive of the list (the one
     *  under way is not in it). Returns whether it went. */
    public synchronized boolean delete(Trip t){
        if(t==null||!trips.contains(t))return false;
        List<Trip> keep=new ArrayList<Trip>();for(Trip x:trips)if(x!=t)keep.add(x);Collections.reverse(keep);   // the same objects: a selection stays
        if(!rewrite(keep))return false;
        new File(dir,"g_"+t.start+".json").delete();
        List<long[]> g=gone();g.add(new long[]{t.start,t.end,t.car});StringBuilder b=new StringBuilder();
        for(int i=Math.max(0,g.size()-GONE);i<g.size();i++)b.append(g.get(i)[0]).append(' ').append(g.get(i)[1]).append(' ').append(g.get(i)[2]).append('\n');
        try{write(new File(dir,"gone.txt"),b.toString(),false);}catch(IOException e){/* no room: the car's may come back */}
        return true;
    }
    /** The last deleted drives (start, end, the car's id or 0): the car sends its last five again at each connection, and a deleted
     *  one came back without its graph (12-26). */
    private static final int GONE=30;
    private List<long[]> gone(){
        List<long[]> l=new ArrayList<long[]>();
        try{for(String s:text(new File(dir,"gone.txt")).split("\n")){String[] p=s.trim().split(" ");if(p.length==3)l.add(new long[]{Long.parseLong(p[0]),Long.parseLong(p[1]),Long.parseLong(p[2])});}}
        catch(IOException|RuntimeException e){/* none */}
        return l;
    }
    /** trips.jsonl becomes keep (oldest first), through a temp file; the list follows (newest first). */
    private boolean rewrite(List<Trip> keep){
        StringBuilder b=new StringBuilder();for(Trip t:keep)b.append(t.summary()).append('\n');
        try{File tmp=new File(dir,"trips.tmp");write(tmp,b.toString(),false);File f=new File(dir,"trips.jsonl");if(!place(tmp,f))return false;}   // over the old one at once: a kill between a delete and the rename lost every drive
       catch(IOException e){return false;}
        List<Trip> l=new ArrayList<Trip>(keep);Collections.reverse(l);trips=l;
        return true;
    }
    /** 주행 요약 from the car (its TripSummary line, sent at ACC off and again on each connection): the drive it is, or null
     *  when it was had already (or is under MIN_KM). The phone's own drive of the same time becomes that one (the car saw all
     *  of it: its numbers, the phone's graph and 승차감); one under way ends now (the car says so). Else a drive of its own,
     *  no graph. */
    public synchronized Trip car(Map<String,Object> m){
        Trip c=Trip.of(m);if(c==null||c.car<=0||c.km<MIN_KM)return null;
        for(Trip t:trips)if(t.car==c.car){
            if(c.bat.any()&&!t.bat.any()){t.bat.read(m);List<Trip> l=new ArrayList<Trip>(trips);Collections.reverse(l);rewrite(l);}   // taken by a phone app without the battery
            return null;}
        List<long[]> gone=gone();for(long[] g:gone)if(g[2]==c.car)return null;
        Trip mine=null;
        if(cur!=null&&cur.start<=c.end+60000&&lastAt>=c.start)mine=finish();   // the drive under way is this one
        if(mine==null)for(Trip t:trips)if(t.car==0&&t.start<=c.end&&t.end>=c.start){mine=t;break;}
        if(mine==null)for(long[] g:gone)if(g[2]==0&&g[0]<=c.end&&g[1]>=c.start)return null;   // deleted here before the car's own summary of it came
        List<Trip> keep=new ArrayList<Trip>(trips);
        if(mine!=null){mine.car=c.car;mine.end=Math.max(mine.end,c.end);mine.ms=c.ms;mine.km=c.km;mine.maxKmh=c.maxKmh;mine.fuelKm=c.fuelKm;mine.fuelL=c.fuelL;
            mine.maxBoost=c.maxBoost;mine.maxRpm=c.maxRpm;mine.maxCool=c.maxCool;mine.maxOil=c.maxOil;mine.launches=c.launches;mine.brakes=c.brakes;
            if(c.bat.any())mine.bat.read(m);}   // an older car app sends none: the phone's own stay
        else{c.kmh=new int[0];c.rpm=new int[0];keep.add(c);}
        Collections.sort(keep,new java.util.Comparator<Trip>(){public int compare(Trip a,Trip b){return a.start<b.start?-1:a.start>b.start?1:0;}});   // oldest first: a late one in its place
        rewrite(keep);
        return mine!=null?mine:c;
    }
    /** The graph of a drive from the list (loaded once). */
    public synchronized Trip graph(Trip t){
        if(t==null||t.kmh!=null)return t;
        try{t.graph(SettingsBackup.parseJson(text(new File(dir,"g_"+t.start+".json"))));}catch(IOException|RuntimeException e){t.kmh=new int[0];t.rpm=new int[0];}
        if(t.kmh==null){t.kmh=new int[0];t.rpm=new int[0];}
        return t;
    }

    // ---- totals ----
    /** km, ms, km with fuel, litres, drives: the drives starting in [from, to). */
    public static double[] total(List<Trip> l,long from,long to){
        double[] s=new double[5];for(Trip t:l)if(t.start>=from&&t.start<to){s[0]+=t.km;s[1]+=t.ms;if(t.fuelL>0){s[2]+=t.fuelKm;s[3]+=t.fuelL;}s[4]++;}return s;
    }
    /** A week's 12 V battery: Monday, the average charge its drives started with, the lowest and highest charge and voltage. */
    public static final class Week{public long start;public double socStart,socMin,socMax,vMin,vMax;public boolean ref;private int n;}
    /** The weeks with battery values, oldest first (l newest first). */
    public static List<Week> weeks(List<Trip> l){
        List<Week> out=new ArrayList<Week>();Week w=null;
        for(int i=l==null?-1:l.size()-1;i>=0;i--){TripSummary.Battery b=l.get(i).bat;if(!b.any())continue;
            long s=weekStart(l.get(i).start);double lo=Math.min(b.soc0,b.soc1),hi=Math.max(b.soc0,b.soc1);
            if(w==null||w.start!=s){out.add(w=new Week());w.start=s;w.socStart=b.soc0;w.socMin=lo;w.socMax=hi;w.vMin=b.vMin;w.vMax=b.vMax;w.ref=b.ref;w.n=1;continue;}
            w.socStart+=(b.soc0-w.socStart)/++w.n;w.socMin=Math.min(w.socMin,lo);w.socMax=Math.max(w.socMax,hi);w.ref|=b.ref;
            if(!Double.isNaN(b.vMin))w.vMin=Double.isNaN(w.vMin)?b.vMin:Math.min(w.vMin,b.vMin);w.vMax=max(w.vMax,b.vMax);}
        return out;
    }
    /** Monday 00:00 of the week of wall (local time). */
    public static long weekStart(long wall){Calendar c=Calendar.getInstance();c.setTimeInMillis(wall);c.set(Calendar.HOUR_OF_DAY,0);c.set(Calendar.MINUTE,0);c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0);
        int back=(c.get(Calendar.DAY_OF_WEEK)+5)%7;c.add(Calendar.DAY_OF_MONTH,-back);return c.getTimeInMillis();}
    /** The 1st, 00:00 of the month of wall. */
    public static long monthStart(long wall){Calendar c=Calendar.getInstance();c.setTimeInMillis(wall);c.set(Calendar.DAY_OF_MONTH,1);c.set(Calendar.HOUR_OF_DAY,0);c.set(Calendar.MINUTE,0);c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0);return c.getTimeInMillis();}

    /** A recording's lines (Recorder: "<wall ms> <line>") through a log, as the live lines would come: the test path's way to
     *  a report from a real drive (MainActivity --es report_from, ReportRenderTest). Returns the drives it made. */
    public static List<Trip> fromRecording(File rec,DriveLog log)throws IOException{
        List<Trip> out=new ArrayList<Trip>();Frame f=new Frame();BufferedReader r=Recorder.reader(rec);long last=0;
        try{String s;while((s=r.readLine())!=null){if(!f.feed(s))continue;long t=Recorder.time(s);if(t<=0)continue;last=t;Trip d=log.feed(f.values,t);if(d!=null)out.add(d);}}finally{r.close();}
        Trip d=log.tick(last+JOIN_MS+1);if(d!=null)out.add(d);
        return out;
    }
}
