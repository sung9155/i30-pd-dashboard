package com.i30pd.seconddisplay;

import com.veloster.vehicle.CarOutlet;
import com.veloster.vehicle.MaintItems;
import com.veloster.vehicle.RemoteEdits;
import com.veloster.vehicle.SettingsBackup;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** 가짜 차 (test path only: a debuggable build's --es sim MODE; MainActivity.testPath drops it from a release): the head
 *  unit's outlet on a local socket in the phone, so the app's own transport (local), line parser and command path run as
 *  with the car. Commands are answered by the car's own code: CarOutlet.command (ping, rec, taxi) and RemoteEdits
 *  (settings, 정비, 백업, 되돌리기; settings wait for 0 km/h as in the car). State lines: DemoDrive (the outlet's line format).
 *  MODE (--es sim again switches it live): normal 12 Hz, slow 2 Hz, fast 30 Hz, hb (heartbeat only), junk (broken lines,
 *  NaN, out of range values mixed in), drop (the link closes every 20 s), park (0 km/h, idle), rec (normal, but the app keeps
 *  it as the car's drive: 주행 리포트, 마지막 차 상태), off (the car gone: no socket at all, as the head unit switched off).
 *  The 택시 meter counts here (SimTaxi) and goes out as the car's taxi line. accoff: ACC off, the drive so far ends in the car's
 *  TripSummary and its kept drives go out (주행 요약), then only heartbeats, as the head unit parked. fuel: normal, with a
 *  refuel 3 days ago and more spark retard after it in the car's FuelCheck (주유 기록, 정비 → 상태). */
final class SimCar {
    static final String SOCK="i30pd_sim";
    static volatile String mode="normal";
    private static Thread server;
    private static final com.veloster.vehicle.SimTaxi taxi=new com.veloster.vehicle.SimTaxi();
    static boolean off(){return "off".equals(mode);}
    /** A new mode; off: the server socket goes (a connect wakes its accept, closing it unbinds the name: the app's connect fails). */
    static void mode(String m){mode=m;android.util.Log.i("SimCar","mode "+m);
        if("fuel".equals(m)){com.veloster.vehicle.FuelCheck f=com.veloster.vehicle.FuelCheck.shared();long w=System.currentTimeMillis()-3*86400000L;
            f.level(22,w,61200);for(int i=0;i<300;i++)f.spark(14+(i%5)*.2f,2200+(i%6)*400,30+(i%4)*10,88,18);
            f.level(86,w+600000,61203);f.level(86,w+620000,61203);for(int i=0;i<300;i++)f.spark(10.5f+(i%5)*.2f,2200+(i%6)*400,30+(i%4)*10,88,19);}
        if("accoff".equals(m))synchronized(TRIP){String l=TRIP.end(System.currentTimeMillis());if(l!=null){kept=com.veloster.vehicle.TripSummary.keep(kept,l);tripSeq++;}android.util.Log.i("SimCar","trip "+(l==null?"none":com.veloster.vehicle.TripSummary.log(l)));}
        if(off())new Thread("sim-car-wake"){public void run(){android.net.LocalSocket x=new android.net.LocalSocket();
            try{x.connect(new android.net.LocalSocketAddress(SOCK));}catch(IOException e){/* not listening */}finally{try{x.close();}catch(IOException e){/* gone */}}}}.start();}

    /** The build this car says it has (test path: --es simapp). */
    static String app="v1.29.5";static long built;
    /** Its My Apps (--es simhub 1.81@80; "none": a dashboard that does not take it from the phone; "" not installed). */
    static String hub="1.81@80";
    private static void hub(String name,int code){com.veloster.vehicle.BtUpdate.hubSha=name.isEmpty()?null:"1111111111111111111111111111111111111111111111111111111111111111";com.veloster.vehicle.BtUpdate.hubCode=code;com.veloster.vehicle.BtUpdate.hubName=name;}
    /** Its newest 업데이트 내역 (--es simnews test-1210m: the update card lists the kept build's above it). */
    static String news;
    /** A {"navi"} line the car sends (--es simnav '{"navi":1,"t":"우회전",..}': the HUD pages' guidance row, CarOutlet.naviLine). */
    static volatile String navi;
    /** --ei simlane N: the car's 크루즈 · 차로 bits (CarOutlet.lane), said again every 2 s. */
    static volatile int lane;
    /** --ei simcrash N: the car hands N made-up crash · stall records on connecting (오류 자동 첨부, test path only). */
    static volatile int crashes;
    /** --ez simcarart true: the tracks have art of their own on the car (a colour square each), sent when the phone asks
     *  (CarOutlet.artAsk / artStep / artAck, the car's own steps; issue #11). */
    static volatile boolean carArt;
    private static byte[] square(String key){
        android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(300,300,android.graphics.Bitmap.Config.ARGB_8888);
        b.eraseColor(0xff000000|(key.hashCode()&0x7f7f7f)|0x303030);java.io.ByteArrayOutputStream o=new java.io.ByteArrayOutputStream();
        b.compress(android.graphics.Bitmap.CompressFormat.JPEG,85,o);b.recycle();return o.toByteArray();
    }
    /** The car's language setting (--es simlang ko|en; captures in either language whatever the emulator's). */
    static String lang="auto";
    static void app(String s){if(s==null)return;int i=s.indexOf('@');app=i<0?s:s.substring(0,i);try{built=i<0?0:Long.parseLong(s.substring(i+1));}catch(NumberFormatException e){built=0;}}
    static synchronized void start(){
        if(server!=null)return;
        // 차 업데이트: the car's receiver with stand-in checks (the manifest's sha and size, the car's build rule; --es sim
        // uplow: refused as older; --es simapp NAME or NAME@COMMIT_TIME: the build this car says it has)
        com.veloster.vehicle.BtUpdate.appName=app;com.veloster.vehicle.BtUpdate.appBuilt=built;com.veloster.vehicle.BtUpdate.appCode=6;com.veloster.vehicle.BtUpdate.appSha="0000000000000000000000000000000000000000000000000000000000000000";com.veloster.vehicle.BtUpdate.appNews=news;
        if(!"none".equals(hub)){int i=hub.indexOf('@');hub(i<0?hub:hub.substring(0,i),i<0?0:Integer.parseInt(hub.substring(i+1)));}
        com.veloster.vehicle.BtUpdate.init(new java.io.File(System.getProperty("java.io.tmpdir"),"simcar-up"),new com.veloster.vehicle.BtUpdate.Check(){
            public void first(java.io.File d,String sha,long size)throws Exception{
                if("uplow".equals(mode))throw new IOException("낮은 버전");
                String m=man(d);
                if(!m.contains(","+size+","+sha+","))throw new IOException("서명 정보와 다른 파일");
                boolean h=com.veloster.vehicle.BtUpdate.hub();if(h&&com.veloster.vehicle.BtUpdate.hubName==null)throw new IOException("서명 정보와 다른 파일");
                String no=h?com.veloster.vehicle.BuildOrder.refuse(com.veloster.vehicle.BtUpdate.hubName,com.veloster.vehicle.BtUpdate.hubCode,0,name(m),code(m),0):com.veloster.vehicle.BuildOrder.refuse(app,6,built,name(m),6,0);
                if(no!=null)throw new IOException(no);}
            String pkg(){return com.veloster.vehicle.BtUpdate.hub()?"carplayhub":"dashboard";}
            int code(String m){return Integer.parseInt(m.replaceFirst("(?s).*app=com.veloster."+pkg()+",([0-9]+),.*","$1"));}
            String name(String m){return m.replaceFirst("(?s).*app=com.veloster."+pkg()+",[^\n]*,([^,\n]+)\n.*","$1");}
            public String full(java.io.File d)throws Exception{return name(man(d));}
            public long free(java.io.File d){return d.getUsableSpace();}});
        server=new Thread("sim-car"){public void run(){
            while(true){
                if(off()){android.os.SystemClock.sleep(300);continue;}
                android.net.LocalServerSocket ss=null;
                try{ss=new android.net.LocalServerSocket(SOCK);
                    while(!off()){final android.net.LocalSocket s=ss.accept();if(off()){s.close();break;}
                        new Thread("sim-car-link"){public void run(){try{serve(s);}catch(Exception e){android.util.Log.i("SimCar","link end: "+e);}finally{try{s.close();}catch(IOException x){/* gone */}}}}.start();}}
                catch(IOException e){android.util.Log.w("SimCar","server",e);android.os.SystemClock.sleep(1000);}
                finally{if(ss!=null)try{ss.close();}catch(IOException e){/* gone */}}
            }}};
        server.setDaemon(true);server.start();
    }

    /** The car's settings and records, in memory. */
    private static final Map<String,Object> prefs=new TreeMap<String,Object>();
    private static final Map<String,Long> prefAt=new TreeMap<String,Long>();
    private static final Map<String,String> maint=new TreeMap<String,String>();
    private static final DemoDrive demo=new DemoDrive(),parked=new DemoDrive();
    private static volatile double kmh,odo=23456.7;
    static{prefs.put("theme","n");prefs.put("torque_unit",0);prefs.put("float_on",true);}
    /** --ei simretro N (test path): the car's 레트로 9종 style, as its settings would send it. */
    static void put(String k,Object v){synchronized(prefs){prefs.put(k,v);}if(k.equals("car_product")||k.equals("car_icon"))cfgSeq++;}
    private static final RemoteEdits.Car CAR=new RemoteEdits.Car(){
        public float speed(){return (float)kmh;}
        public float odo(){return (float)odo;}
        public int today(){return MaintItems.today();}
        public long now(){return System.currentTimeMillis();}
        public MaintItems.Store store(){return new MaintItems.Store(){
            public String get(String k){synchronized(maint){return maint.get(k);}}
            public void put(String k,String v){synchronized(maint){maint.put(k,v);}}};}
        public Object pref(String k){synchronized(prefs){return prefs.get(k);}}
        public long prefAt(String k){synchronized(prefs){Long t=prefAt.get(k);return t==null?0:t;}}
        public void apply(Map<String,Object> v,Map<String,Long> at){synchronized(prefs){prefs.putAll(v);prefAt.putAll(at);}cfgSeq++;android.util.Log.i("SimCar","apply "+v);}
        public void notice(String text){android.util.Log.i("SimCar","notice: "+text);}
        public String backupJson(){Map<String,Map<String,?>> f=new TreeMap<String,Map<String,?>>();synchronized(prefs){f.put("pit_vehicle_ui",new TreeMap<String,Object>(prefs));}
            return SettingsBackup.toJson("sim","2026-12-09 00:00",f);}
        public void restore(Map<String,Object> json){android.util.Log.i("SimCar","restore "+json.keySet());}
    };
    private static volatile int cfgSeq;private static long askAt;
    /** 주행 요약: the car's sums of the demo drive, its kept lines, their change count. */
    private static final com.veloster.vehicle.TripSummary TRIP=new com.veloster.vehicle.TripSummary();private static volatile String kept;private static volatile int tripSeq;
    private static String man(java.io.File d)throws IOException{java.io.FileInputStream in=new java.io.FileInputStream(new java.io.File(d,"manifest.txt"));
        try{byte[] b=new byte[2048];int n=0,k;while(n<b.length&&(k=in.read(b,n,b.length-n))>0)n+=k;return new String(b,0,n,"US-ASCII");}finally{in.close();}}

    private static void serve(android.net.LocalSocket s)throws Exception{
        final OutputStream out=s.getOutputStream();
        final java.util.concurrent.ConcurrentLinkedQueue<Object> cmds=new java.util.concurrent.ConcurrentLinkedQueue<Object>();   // a line, or a bin line and its bytes (바이너리 조각), in order
        final java.io.InputStream r=new java.io.BufferedInputStream(s.getInputStream(),65536);
        final CarOutlet.ArtOut artOut=new CarOutlet.ArtOut();
        if(carArt)CarOutlet.artSource=new CarOutlet.ArtSource(){public byte[] jpeg(String k){android.util.Log.i("SimCar","art asked");return square(k);}};
        Thread rx=new Thread("sim-car-cmd"){public void run(){try{String l;java.io.ByteArrayOutputStream b=new java.io.ByteArrayOutputStream();
            while((l=CarOutlet.readLine(r,b))!=null){int n=com.veloster.vehicle.BtUpdate.binLen(l);if(n<0){cmds.add(l);continue;}
                byte[] d=new byte[n];for(int g=0,k;g<n;g+=k)if((k=r.read(d,g,n-g))<0)return;cmds.add(new Object[]{l,d});}}catch(IOException e){/* closed */}}};rx.setDaemon(true);rx.start();
        send(out,CarOutlet.hello());send(out,DemoDrive.labels());
        if(crashes>0){java.io.File d=new java.io.File(System.getProperty("java.io.tmpdir"),"simcrash");long now=System.currentTimeMillis();
            java.util.List<String> log=java.util.Arrays.asList("12-11 14:03:10.000  4321  4330 I VehicleDash: ENGINE start","12-11 14:03:11.000  4321  4330 I VehicleDash: gps 37.56789,126.97812");
            for(int i=0;i<crashes;i++)com.veloster.diagnostics.CarCrash.keep(d,now-3600000L*(i+1),i%2==0?com.veloster.diagnostics.CarCrash.text(now-3600000L*(i+1),com.veloster.diagnostics.CarCrash.CRASH,"test-sim","main",new IllegalStateException("SECRET"),null,log)
                :com.veloster.diagnostics.CarCrash.text(now-3600000L*(i+1),com.veloster.diagnostics.CarCrash.STALL+" 8s","test-sim","main",null,Thread.currentThread().getStackTrace(),log));
            String l=com.veloster.diagnostics.CarCrash.outLine(d,now);if(l!=null)send(out,l);}
        Map<String,Object> sent=cfg();send(out,CarOutlet.cfgLine(sent,null));int cs=cfgSeq;
        send(out,com.veloster.vehicle.BtUpdate.status());   // 차 업데이트: the build and a transfer's state, as CarOutlet.stream sends it
        long t0=System.currentTimeMillis(),lastState=0,lastHb=0,lastMaint=0;long laneAt=0;String lastMaintLine=null,sentNav=null;int n=0,ts=-1;
        java.util.Random rnd=new java.util.Random(7);
        while(true){
            String m=mode;long now=System.currentTimeMillis();
            if(m.equals("drop")&&now-t0>20000){android.util.Log.i("SimCar","drop");return;}
            if(m.equals("off"))return;
            taxi.presses();
            if(lane!=0&&now-laneAt>=2000){laneAt=now;send(out,"{\"lane\":"+lane+"}");}
            {String nv=navi;if(nv!=null&&!nv.equals(sentNav)){sentNav=nv;send(out,nv);}}
            for(Object o;(o=cmds.poll())!=null;){if(o instanceof Object[]){String a=com.veloster.vehicle.BtUpdate.bin((String)((Object[])o)[0],(byte[])((Object[])o)[1]);if(a!=null)send(out,a);continue;}String l=(String)o;if(l.contains("\"artreq\""))CarOutlet.artAsk(artOut,l);if(l.contains("\"artack\""))CarOutlet.artAck(artOut,l,now);String a=l.contains("\"edit\"")?RemoteEdits.edit(l,CAR):CarOutlet.command(l);if(l.contains("crashclr"))android.util.Log.i("SimCar",l+" -> "+a);if(l.contains("\"media\""))for(Integer k;(k=CarOutlet.mediaCmds.poll())!=null;)android.util.Log.i("SimCar","media key "+k+": "+l+" -> "+a);if(l.contains("\"drag\""))for(Boolean k;(k=CarOutlet.dragCmds.poll())!=null;)android.util.Log.i("SimCar","drag "+k+" -> "+a);if(l.contains("\"edit\""))android.util.Log.i("SimCar","edit "+(l.length()>300?l.substring(0,300)+"…":l)+" -> "+a);if(a!=null)send(out,a);}
            for(String a:RemoteEdits.tick(CAR))send(out,a);
            for(String a;(a=CarOutlet.replies.poll())!=null;)send(out,a);   // 차 업데이트: the car's later answers (checked, refused)
            {String st=com.veloster.vehicle.BtUpdate.state();   // the car's screen: asks at 0 km/h, the tap comes 6 s later
                if(st.equals("park")&&kmh<1){com.veloster.vehicle.BtUpdate.to("ask");askAt=now;send(out,com.veloster.vehicle.BtUpdate.status());}
                else if(st.equals("ask")&&kmh>=1){com.veloster.vehicle.BtUpdate.to("park");send(out,com.veloster.vehicle.BtUpdate.status());}
                else if(st.equals("ask")&&now-askAt>30000){if(com.veloster.vehicle.BtUpdate.hub()){String hn=com.veloster.vehicle.BtUpdate.name();hub(hn,com.veloster.vehicle.BtUpdate.hubCode+1);com.veloster.vehicle.BtUpdate.result(true,hn);}else{com.veloster.vehicle.BtUpdate.appName=app=com.veloster.vehicle.BtUpdate.name();built=com.veloster.vehicle.BtUpdate.appBuilt=0;com.veloster.vehicle.BtUpdate.result(true,app);}for(String a;(a=CarOutlet.replies.poll())!=null;)send(out,a);}}   // the owner taps 설치 on the car: 30 s here; the car then says the new build is its own, as the real one after its restart
            {for(Object[] a;(a=CarOutlet.artIn.poll())!=null;){simArt.add((String)a[0]);android.util.Log.i("SimCar","art in "+((byte[])a[1]).length+" B");}   // the phone's art: kept, the line says so
                for(Object[] a;(a=CarOutlet.lyrIn.poll())!=null;){simMedia.lyrics((String)a[0],(com.veloster.vehicle.Lrc)a[1]);android.util.Log.i("SimCar","lyrics in "+((com.veloster.vehicle.Lrc)a[1]).at.length+" lines");}
                for(Object[] a;(a=CarOutlet.infIn.poll())!=null;){simMedia.info((String)a[0],(com.veloster.vehicle.MediaState.Info)a[1]);android.util.Log.i("SimCar","info in");}
                int ti=(int)((now-t0)/40000%TRACKS.length);String[] tr=TRACKS[ti];   // a track every 40 s, over BT, no art of its own
                if(ti!=simTrack){simTrack=ti;simMedia.mode(0x36);simMedia.update(1,true,tr[1],true,tr[0],true,0,true,tr.length>2?Integer.parseInt(tr[2].trim())*1000:200000,false,android.os.SystemClock.elapsedRealtime());if(tr.length>3)simMedia.album(1,tr[3]);simMedia.playback(1,1);}
                String ml=simLine.next(simMedia.snapshot(android.os.SystemClock.elapsedRealtime()),carArt||simArt.contains(com.veloster.vehicle.ArtCache.key(tr[0],tr[1])),now);if(ml!=null)send(out,ml);}
            if(tripSeq!=ts){ts=tripSeq;String l=com.veloster.vehicle.TripSummary.outLine(kept);if(l!=null)send(out,l);}   // as CarOutlet: on connecting, then when one ends
            if(cfgSeq!=cs){cs=cfgSeq;Map<String,Object> c=cfg();String l=CarOutlet.cfgLine(c,sent);sent=c;if(l!=null)send(out,l);}
            if(now-lastMaint>=2000){lastMaint=now;String l=RemoteEdits.line(CAR,CarOutlet.SYNC);if(l!=null&&!l.equals(lastMaintLine)){lastMaintLine=l;send(out,l);}}
            long gap=m.equals("slow")?500:m.equals("fast")?33:81;
            if(!m.equals("hb")&&!m.equals("accoff")&&now-lastState>=gap){lastState=now;
                boolean pk=m.equals("park");DemoDrive d=pk?parked:demo;String line=d.line(pk?5:(now-t0)/1000.0);kmh=d.kmh();odo=d.odo();   // park: its own drive held at 5 s (0 km/h), not the moving one frozen
                if(m.equals("junk")&&++n%7==0)line=junk(line,rnd);
                send(out,line);lastHb=now;String tl=taxi.feed(kmh,now);if(tl!=null)send(out,tl);
                double[] q=d.now();synchronized(TRIP){TRIP.feed(android.os.SystemClock.elapsedRealtime(),now,(float)q[0],(float)kmh,android.os.SystemClock.elapsedRealtime(),(float)q[1],(float)q[2],(float)q[3],(float)q[4],(float)odo);}}
            else if(now-lastHb>=1000){lastHb=now;send(out,"{\"hb\":"+(now-t0)+"}");}
            if(carArt&&(lastState==now||now-lastState>=200)){String al=CarOutlet.artStep(artOut,now);if(al!=null)send(out,al);}   // as CarOutlet.stream: just after a state line
            Thread.sleep(10);
        }
    }
    private static volatile String[][] TRACKS={{"Moonbird","Coastline Drive"},{"Blue Wiper","Lantern Rain"},{"Redline Club","Gear Four"}};
    /** --es simtrack "artist|title[|seconds[|album]];...": real songs instead (LRCLIB wants the length within 3 s; default 200), the first playing now. */
    static void tracks(String s){if(s==null||s.isEmpty())return;String[] p=s.split(";");String[][] t=new String[p.length][];
        for(int i=0;i<p.length;i++){String[] x=p[i].split("\\|",4);t[i]=x.length<2?new String[]{"",x[0]}:x;}TRACKS=t;simTrack=-1;}
    private static final com.veloster.vehicle.MediaState simMedia=new com.veloster.vehicle.MediaState();
    private static final com.veloster.vehicle.MediaLine simLine=new com.veloster.vehicle.MediaLine();private static int simTrack=-1;
    private static final java.util.Set<String> simArt=java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
    private static Map<String,Object> cfg(){synchronized(prefs){Map<String,Object> m=new TreeMap<String,Object>();
        for(Map.Entry<String,Object> e:prefs.entrySet())if(CarOutlet.synced(e.getKey()))m.put(e.getKey(),e.getValue());m.put("language",lang);if(prefs.containsKey(com.veloster.vehicle.SynthSet.KIND.key)){m.put(com.veloster.vehicle.SynthSet.COUNT,com.veloster.vehicle.SynthSet.B_ENGINES.length);m.put(com.veloster.vehicle.SoundSettings.USERS,com.veloster.vehicle.SettingsLayout.USER_NAMES.length);com.veloster.vehicle.SynthSet.carShifts(m);if(!m.containsKey(com.veloster.vehicle.SoundSettings.LAUNCH))m.put(com.veloster.vehicle.SoundSettings.LAUNCH,false);}
        Object p=prefs.get("car_product");if(p!=null)m.put("car_product",p);p=prefs.get("car_icon");if(p!=null)m.put("car_icon",p);return m;}}   // --es simlook car_product=js_kr: another car model; none, as an older car app
    /** A broken line, one of: cut short, not JSON, NaN / huge / negative values, a value list too short or too long. */
    private static String junk(String l,java.util.Random r){
        switch(r.nextInt(6)){
            case 0:return l.substring(0,l.length()/2);
            case 1:return "garbage \u0000\u00ff{{";
            case 2:return l.replaceFirst("\"v\":\\[[^,]*","\"v\":[NaN");
            case 3:return l.replaceFirst("\"v\":\\[[^,]*","\"v\":[1e309").replace(",12.000,",",-99999,");
            case 4:return l.replaceFirst("\"v\":\\[.*\\]","\"v\":[1,2]");
            default:return l.replace("]}",",1,2,3,4,5,6,7,8,9]}");
        }
    }
    private static void send(OutputStream out,String line)throws IOException{byte[] b=(line+"\n").getBytes("UTF-8");synchronized(out){out.write(b);out.flush();}}
}
