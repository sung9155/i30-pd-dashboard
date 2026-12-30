package com.veloster.vehicle;

import java.io.IOException;
import java.io.OutputStream;

/** 데이터 엔진 6단계: an outlet for screens outside the head unit (the car Pi, or a phone, over adb:
 *  `adb forward tcp:7310 localabstract:i30pd_engine`, then read lines from 127.0.0.1:7310). Each client gets
 *  {"labels":[...]} and then CarEngine.state as one JSON line, each new one as the engine publishes it (kick: ~18-21 a second,
 *  the engine tick on the car 2026-12-09, never more) and only when it changed; the other lines are looked at every 1000/HZ ms.
 *  Off unless /sdcard/i30pd_engine_out exists when the tick starts; the socket (a local one: the app needs no INTERNET
 *  permission, nothing listens on the network) is VehicleDash.outlet's. Reads the published state only. */
public final class CarOutlet {
    private CarOutlet(){}
    public static final String NAME="i30pd_engine";public static final int HZ=10,MAX_CLIENTS=2;
    /** The outlet is up: the client loops end when it goes false. */
    public static volatile boolean open;

    /** The state as one JSON line (no newline). Signal values in Telemetry.LABELS order, null when not valid. */
    public static String json(CarEngine.CarState s){StringBuilder b=new StringBuilder(1200);json(b,s);return b.toString();}
    static void json(StringBuilder b,CarEngine.CarState s){
        b.append("{\"seq\":").append(s.seq).append(",\"at\":").append(s.at)
            .append(",\"fuel\":\"").append(s.profile.fuel).append("\",\"trans\":\"").append(s.profile.trans)
            .append("\",\"shift\":").append(s.cue.shift).append(",\"leds\":").append(s.cue.leds).append(",\"downs\":").append(s.downs);
        float ss=Telemetry.speedScale;if(ss!=1)b.append(",\"ss\":").append(ss);
        if(s.why!=0)b.append(",\"why\":").append(s.why);   // '—' 이유 (CarEngine.why): none when all comes   // 실제 속도로 표시 on: v[7] is scaled by this (DynoScan undoes it, all_dup 11A); off: nothing added
        b.append(",\"v\":[");
        for(int i=0;i<s.samples.length;i++){if(i>0)b.append(',');Telemetry.Sample x=s.samples[i];
            if(x==null||!x.valid||Float.isNaN(x.value)||Float.isInfinite(x.value))b.append("null");else b.append(Telemetry.outValue(i,x.value));}
        b.append("]}");
    }
    /** One client's state line, built in place (2026-12-10): the line goes out ~20 times a second, and a new StringBuilder,
     *  String, line+"\n" and getBytes each time was ~3 KB of garbage per line for the head unit's collector. Same bytes as
     *  send(out,json(s)); the line is ASCII (numbers, enum names), anything else goes the UTF-8 way. */
    static final class Line{
        private final StringBuilder b=new StringBuilder(1200);private byte[] bytes=new byte[1200];
        /** The line with its newline into bytes(); its length. */
        int fill(CarEngine.CarState s){
            b.setLength(0);json(b,s);b.append('\n');int n=b.length();if(bytes.length<n)bytes=new byte[n+256];
            for(int i=0;i<n;i++){char c=b.charAt(i);if(c>=0x80)return -1;bytes[i]=(byte)c;}
            return n;
        }
        byte[] bytes(){return bytes;}
        void send(OutputStream out,CarEngine.CarState s)throws IOException{
            int n=fill(s);if(n<0){CarOutlet.send(out,b.substring(0,b.length()-1));return;}
            synchronized(out){out.write(bytes,0,n);out.flush();}
        }
    }
    public static String labels(){
        StringBuilder b=new StringBuilder("{\"labels\":[");
        for(int i=0;i<Telemetry.LABELS.length;i++){if(i>0)b.append(',');b.append('"').append(Telemetry.key(i).replace("\\","\\\\").replace("\"","\\\"")).append('"');}
        return b.append("]}").toString();
    }
    /** CarBtOut: the Bluetooth outlet is up; its stream loop ends when it goes false. */
    public static volatile boolean btOpen;
    public static final int BT_CH=22;
    /** CarBtOut: address and channel from the first line of /sdcard/i30pd_bt_out ("AA:BB:CC:DD:EE:FF 22"), null when it
     *  holds no address. A missing or bad channel is BT_CH. "sdp" in place of the channel is channel 0: connect by the SPP
     *  UUID through SDP (an Android receiver, apps/seconddisplay, whose channel the system picks). */
    public static String[] btTarget(String line){
        if(line==null)return null;String[] p=line.trim().split("\\s+");
        if(!p[0].matches("([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}"))return null;
        int ch=BT_CH;if(p.length>1&&p[1].equalsIgnoreCase("sdp"))return new String[]{p[0].toUpperCase(java.util.Locale.US),"0"};
        if(p.length>1)try{ch=Integer.parseInt(p[1]);}catch(NumberFormatException e){/* default */}
        if(ch<1||ch>30)ch=BT_CH;
        return new String[]{p[0].toUpperCase(java.util.Locale.US),String.valueOf(ch)};
    }
    /** CarBtOut.choose (설정 → 진단 → 폰 연결): the flag file for a chosen phone, "<MAC> sdp", or no file (null = 끄기). */
    public static void btWrite(java.io.File f,String mac)throws java.io.IOException{
        if(mac==null){if(f.exists()&&!f.delete())throw new java.io.IOException("delete "+f);return;}
        if(btTarget(mac)==null)throw new IllegalArgumentException(mac);
        java.io.Writer w=new java.io.OutputStreamWriter(new java.io.FileOutputStream(f),"UTF-8");try{w.write(mac.toUpperCase(java.util.Locale.US)+" sdp\n");}finally{w.close();}
    }
    /** Protocol version in the hello line. 2 (2026-12-07): {"hello":2,..} first, then {"labels":[..]} (the key list), state
     *  lines, {"hb":at} after a second without one, and commands from the client (command). Receivers skip lines they do not
     *  know (the Pi's bt_engine_rx.py keeps every line as it is). */
    public static final int PROTO=5;
    /** 3 (2026-12-07): after the labels {"cfg":CFG,"full":true,"v":{..}}, the dashboard settings that change how a screen
     *  looks (synced()), all of them once; then {"cfg":CFG,"v":{..}} with only what changed (null: gone back to its default),
     *  when one changes. Never per frame. */
    public static final int CFG=1;
    /** 4 (2026-12-07): {"taxi":1,..} the taxi meter (TaxiCluster.line): once after the cfg line, then when it changes, at
     *  once for 운행·종료 and at most once a second for the counting. The head unit counts; the phone only shows it.
     *  Command {"cmd":"taxi","a":"button"|"receipt"}: the meter's 운행 button or its receipt pressed (taxiCmds, done on the
     *  main thread like a tap on the screen). */
    private static volatile String taxi;private static volatile int taxiSeq;
    /** VehicleDash, on the main thread: the meter's line now (the same line again sends nothing). */
    public static void taxi(String line){if(line!=null&&!line.equals(taxi)){taxi=line;taxiSeq++;}}
    /** Presses from clients, for the main thread (VehicleDash.engineMain); a few at most. */
    public static final java.util.concurrent.ConcurrentLinkedQueue<String> taxiCmds=new java.util.concurrent.ConcurrentLinkedQueue<String>();
    /** Command {"cmd":"media","k":-1|0|1}: the phone's 음악 keys ◀◀ / ▶·❚❚ / ▶▶ (issue #11), for the main thread
     *  (VehicleDash.mediaOut) as the car's own keys; {"ack":"media",..} back. An older car answers nothing. */
    public static final java.util.concurrent.ConcurrentLinkedQueue<Integer> mediaCmds=new java.util.concurrent.ConcurrentLinkedQueue<Integer>();
    /** Command {"cmd":"drag","on":true|false}: 드래그's 측정 준비 / 취소 pressed on the phone (owner 12-25), for the main thread
     *  (VehicleDash.dragOut); {"ack":"drag",..} back. An older car answers nothing, the phone's own tree runs all the same. */
    public static final java.util.concurrent.ConcurrentLinkedQueue<Boolean> dragCmds=new java.util.concurrent.ConcurrentLinkedQueue<Boolean>();
    /** 5 (2026-12-07): {"maint":1,..} the car's 정비 records, odometer and change times (RemoteEdits.line): once after the
     *  taxi line, then when they change. Command {"cmd":"edit",..}: an edit made on the phone (editCmds, done on the main
     *  thread by RemoteEdits); its answer {"ack":"edit",..} comes back through reply(). */
    private static volatile String maint;private static volatile int maintSeq;
    public static void maint(String line){if(line!=null&&!line.equals(maint)){maint=line;maintSeq++;}}
    /** {"power":1,"c":"<PowerCurve.encode()>"}: the learned 출력·토크 curve (its 학습 %, the RPM bars' shades, the MAX run),
     *  once on connecting, then when it changes. A phone that does not know the line skips it (no protocol bump). */
    private static volatile String power;private static volatile int powerSeq;
    public static void power(String encoded){String l=encoded==null?null:"{\"power\":1,\"c\":\""+encoded+"\"}";if(l!=null&&!l.equals(power)){power=l;powerSeq++;}}
    /** {"dyno":1,"c":"<VirtualDyno.Saved.encode()>"}: the kept 휠 다이노 results, once on connecting, then when one is added,
     *  removed or the 기준 moves. A phone that does not know the line skips it. */
    private static volatile String dyno;private static volatile int dynoSeq;
    public static void dyno(String encoded){String l=encoded==null?null:"{\"dyno\":1,\"c\":\""+encoded+"\"}";if(l!=null&&!l.equals(dyno)){dyno=l;dynoSeq++;}}
    /** {"trips":1,"l":[..]} the kept drive summaries (TripSummary, newest first): once on connecting, then when a drive ends.
     *  The phone takes the ones it does not have (DriveLog.car); one that does not know the line skips it (no protocol bump). */
    private static volatile String trips;private static volatile int tripsSeq;
    public static void trips(String line){if(line!=null&&!line.equals(trips)){trips=line;tripsSeq++;}}
    /** {"sums":1,..} the car's TRIP · 에코 · 기록 numbers (CarSums), when they change, once a second at most; a phone that does not know it skips it. */
    private static volatile String sums;private static volatile int sumsSeq;
    public static void sums(String line){if(line!=null&&!line.equals(sums)){sums=line;sumsSeq++;}}
    /** {"peaks":1,"p":{..}} this drive's 최고값 (Peaks.line), when one changes, once a second at most; null: no phone. A phone that
     *  does not know it skips it. Command {"cmd":"peakclr"}: the phone's 최고값 지우기 (peakClear, done on the main thread); an
     *  older car does nothing. */
    private static volatile String peaks;private static volatile int peaksSeq;
    public static void peaks(String line){if(line==null?peaks!=null:!line.equals(peaks)){peaks=line;peaksSeq++;}}
    public static volatile boolean peakClear;
    /** {"media":..} the track now (MediaLine), when it changes; a phone that does not know it skips it. */
    private static volatile String media;private static volatile int mediaSeq;
    public static void media(String line){if(line!=null&&!line.equals(media)){media=line;mediaSeq++;}}
    /** {"navi":1,..} the stock navigation's guidance for the phone's HUD pages (2026-12-11): the next turn ("t" Tbt's Korean
     *  label, the phone translates it; "a" its arrow, degrees clockwise from up; "m" metres in Tbt.distance's steps; "k" Tbt.mark
     *  when it is not a plain turn: roundabout, exit, fork, destination, over- / underpass, ferry; 12-18: "t" Tbt.TO_DEST with the pin
     *  and "m" what is left on the way to the destination without a turn, Tbt.toDest), what is
     *  left to the destination ("dk" km to 0.1, "eta" the arrival time "14:40"; "min" until 12-17 was its minute, not minutes to go), a speed camera or a section ahead ("lim" km/h, "cam" metres in
     *  SpeedCam.distance's steps, "avg" the section's average, "over" the navi's own judgement), "x" the turn's 방면 or road as the header chip has it (Tbt.towardShort); {"navi":0} with none of them.
     *  From Tbt (the cluster's dump) and SpeedCam (the navi's log): both without the navigation patch and without the
     *  dashboard on screen. VehicleDash.naviOut looks twice a second; a line goes out only when it changed. */
    private static volatile String navi;private static volatile int naviSeq;
    public static void navi(String line){if(line!=null&&!line.equals(navi)){navi=line;naviSeq++;}}
    public static final String NAVI_NONE="{\"navi\":0}";
    public static String naviLine(Tbt.State s,SpeedCam.State c){return naviLine(s,c,System.currentTimeMillis());}
    public static String naviLine(Tbt.State s,SpeedCam.State c,long wallMs){
        // a 0 that Tbt.set did not hold goes as "0 m" (owner 12-18: the phone hid the turn, the car chip said "—"); no turn on
        // the way to the destination: the pin with what is left as its distance (Tbt.toDest; the phone puts the arrival in the 방면's place)
        boolean turn=s.maneuver&&s.metres>=0,dest=Tbt.toDest(s),left=s.active&&(s.destKm>0||s.etaMin>=0);
        if(!turn&&!dest&&!c.on&&!left)return NAVI_NONE;
        StringBuilder b=new StringBuilder(160).append("{\"navi\":1");
        if(dest){b.append(",\"t\":");MediaLine.json(b,Tbt.TO_DEST);b.append(",\"a\":0,\"m\":").append(step(s.destKm*1000)).append(",\"k\":").append(Tbt.DEST_MARK);}
        if(turn){b.append(",\"t\":");MediaLine.json(b,s.label);b.append(",\"a\":").append(Math.round(Tbt.arrow(s))).append(",\"m\":").append(step(s.metres));if(s.mark!=0)b.append(",\"k\":").append(s.mark);
            String to=Tbt.towardShort(s);if(to.length()>0){b.append(",\"x\":");MediaLine.json(b,to);}}   // 방면, the header chip's (12-17)
        if(left){if(s.destKm>0)b.append(",\"dk\":").append(Math.round(s.destKm*10)/10f);if(s.etaMin>=0){b.append(",\"eta\":");MediaLine.json(b,Tbt.eta(s,wallMs));}}
        if(c.on){b.append(",\"lim\":").append(c.limit).append(",\"cam\":").append(step(c.metres));if(c.section())b.append(",\"avg\":").append(c.avg);if(c.over())b.append(",\"over\":true");}
        if(s.active)b.append(",\"way\":1");   // a route is guided and this car takes 경유지 (NaviDest): the phone shows its button
        return b.append('}').toString();
    }
    /** {"lane":N} 크루즈 · 차로 for the phone's 네온 드라이브 and 내 차 3D (CruiseLane.marks & SHOW; 0 nothing to show), when it changes
     *  and every LANE_MS while there is something: the phone lets it go LANE_KEEP_MS after the last one. A car without it never sends
     *  one; a phone that does not know the line skips it (no protocol bump). The state line, JSON or binary, is as it was. */
    static final long LANE_MS=2000,LANE_KEEP_MS=5000;
    private static volatile int laneMarks,laneSeq;private static long laneAt;
    static void lane(int marks,long now){marks=(marks&CruiseLane.SHOW)==0?0:marks&CruiseLane.SHOW;
        if(marks!=laneMarks||marks!=0&&(now-laneAt>=LANE_MS||now<laneAt)){laneMarks=marks;laneAt=now;laneSeq++;}}
    static String laneLine(int marks){return "{\"lane\":"+marks+"}";}
    /** Metres as a HUD says them: 10 m steps under 1 km, then 100 m (Tbt.distance, SpeedCam.distance); -1 for none. */
    static int step(float m){return Float.isNaN(m)||m<0?-1:m<1000?Math.round(m/10)*10:Math.round(m/100)*100;}
    /** Album art from the phone ({"cmd":"art","k":ArtCache.key,"o":offset,"n":total,"d":base64}, a few KB a part, the next part
     *  after the ack): whole images for the main thread (VehicleDash: the cache and the playing track), {key, bytes}. */
    public static final java.util.concurrent.ConcurrentLinkedQueue<Object[]> artIn=new java.util.concurrent.ConcurrentLinkedQueue<Object[]>();
    /** Synced lyrics from the phone the same way ({"cmd":"lyr",..}, UTF-8 LRC): {key, Lrc} for the main thread. */
    public static final java.util.concurrent.ConcurrentLinkedQueue<Object[]> lyrIn=new java.util.concurrent.ConcurrentLinkedQueue<Object[]>();
    /** Track info from the phone ({"cmd":"inf","k":key,"al":album,"yr":year,"g":genre}, one short line, no ack): {key, Info}. */
    public static final java.util.concurrent.ConcurrentLinkedQueue<Object[]> infIn=new java.util.concurrent.ConcurrentLinkedQueue<Object[]>();
    static String info(String line){
        try{java.util.Map<String,Object> j=SettingsBackup.parseJson(line);Object k=j.get("k");
            MediaState.Info in=new MediaState.Info(text(j.get("al")),text(j.get("yr")),text(j.get("g")));
            if(k instanceof String&&!in.empty()&&infIn.size()<4)infIn.add(new Object[]{k,in});}
        catch(RuntimeException e){/* a broken line: nothing */}
        return null;
    }
    /** {"cmd":"nolyr","k":key}: the phone looked the track up and LRCLIB has no synced lyrics (Lrc.NONE, no ack). */
    static String noLyrics(String line){
        try{Object k=SettingsBackup.parseJson(line).get("k");if(k instanceof String&&lyrIn.size()<4)lyrIn.add(new Object[]{k,Lrc.NONE});}
        catch(RuntimeException e){/* a broken line: nothing */}
        return null;
    }
    private static String text(Object o){return o instanceof String?(String)o:"";}
    private static final ArtCache.Parts ART=new ArtCache.Parts(),LYR=new ArtCache.Parts();
    /** Album art to the phone (issue #11, 12-12): the phone asks for the art of a track the car has art for ({"cmd":"artreq",
     *  "k":key,"len":bytes of the art it keeps, 0 none}); the car makes it (artSource, off the stream's thread) and sends
     *  {"artp":1,"k","o","n","d":base64} parts of ART_PART bytes, the next after the phone's {"cmd":"artack","k","ok"} and
     *  ART_GAP_MS, each only just after a state line (or on a quiet engine), so a part never stands between two of them and
     *  the state lines keep their pace (OutletArtTest). {"artp":0,"k"}: none; {"artp":2,"k"}: the same length as the
     *  phone's (it has this art). One track at a time a phone, the newest asked; no ack in ART_ACK_MS: given up. The hello's
     *  "artp":1 tells the phone it may ask (an older car: it never does). */
    public interface ArtSource{byte[] jpeg(String key);}
    public static volatile ArtSource artSource;
    static final int ART_PART=2048;static final long ART_GAP_MS=150,ART_ACK_MS=3000;
    /** While our engine sound plays (EngineSynth.playing: its audio threads in this process) the phone's picture is made this long after it was
     *  asked for: a song change already reads and decodes the screen's own, and both at once collected garbage for a third of a
     *  second, in which the sound had a gap. Well inside the phone's 8 s before it looks elsewhere (ArtFill.ASK_WAIT_MS). */
    static final long ART_LATER_MS=2500;
    private static final byte[] ART_NONE=new byte[0];
    private static final java.util.concurrent.ExecutorService ARTPREP=java.util.concurrent.Executors.newSingleThreadExecutor(new java.util.concurrent.ThreadFactory(){
        public Thread newThread(Runnable r){Thread t=new Thread(r,"car-outlet-art");t.setDaemon(true);return t;}});
    /** The art job of one phone: what it asked last, the art being made or sent, where the sending is. */
    public static final class ArtOut{String ask;int askLen;boolean making;String key;byte[] art;int off,len;boolean waiting;long next,due,since=-1;}
    /** {"cmd":"artreq","k","len"}: what the phone wants next (the phone app's 가짜 차 runs the same steps). */
    public static void artAsk(ArtOut a,String line){
        String k=artKey(line);if(k==null)return;java.util.regex.Matcher n=java.util.regex.Pattern.compile("\"len\"\\s*:\\s*(\\d{1,9})").matcher(line);
        synchronized(a){a.since=-1;a.ask=k;a.askLen=n.find()?Integer.parseInt(n.group(1)):0;}
    }
    private static String artKey(String line){
        try{Object k=SettingsBackup.parseJson(line).get("k");return k instanceof String&&!((String)k).isEmpty()?(String)k:null;}catch(RuntimeException e){return null;}
    }
    /** The stream's thread, after a state line or on a quiet engine: starts making what was asked, or the next line to send
     *  (a part, none, same), or null. */
    public static String artStep(final ArtOut a,long now){
        synchronized(a){
            if(a.ask!=null&&!a.making){a.art=null;a.waiting=false;if(a.since<0)a.since=now;if(EngineSynth.playing.get()>0&&now-a.since<ART_LATER_MS)return null;
                final String k=a.ask;final int len=a.askLen;a.ask=null;a.making=true;
                try{ARTPREP.execute(new Runnable(){public void run(){byte[] b=null;
                    try{ArtSource s=artSource;b=s==null?null:s.jpeg(k);}catch(RuntimeException|OutOfMemoryError e){b=null;}
                    synchronized(a){a.making=false;if(a.ask!=null)return;   // asked for another meanwhile: that one next
                        a.key=k;a.art=b==null||b.length==0?ART_NONE:b;a.len=len;a.off=0;a.next=0;a.waiting=false;}}});}
                catch(java.util.concurrent.RejectedExecutionException e){a.making=false;}
                return null;}
            if(a.art==null||a.making)return null;
            if(a.waiting){if(now>a.due)a.art=null;return null;}   // no ack: given up (the phone takes iTunes)
            if(now<a.next)return null;
            StringBuilder b=new StringBuilder(64);
            if(a.art==ART_NONE||a.art.length==a.len){b.append("{\"artp\":").append(a.art==ART_NONE?0:2).append(",\"k\":");MediaLine.json(b,a.key);a.art=null;return b.append('}').toString();}
            int n=Math.min(ART_PART,a.art.length-a.off);
            b.ensureCapacity(n*4/3+160);b.append("{\"artp\":1,\"k\":");MediaLine.json(b,a.key);
            b.append(",\"o\":").append(a.off).append(",\"n\":").append(a.art.length).append(",\"d\":\"").append(BtUpdate.b64(a.art,a.off,n)).append("\"}");
            a.off+=n;a.waiting=true;a.due=now+ART_ACK_MS;return b.toString();
        }
    }
    /** The phone's ack of a part: the next one after ART_GAP_MS, or the end; refused: given up. */
    public static void artAck(ArtOut a,String line,long now){
        String k=artKey(line);boolean ok=line.matches(".*\"ok\"\\s*:\\s*true.*");
        synchronized(a){if(a.art==null||k==null||!k.equals(a.key)||!a.waiting)return;
            a.waiting=false;a.next=now+ART_GAP_MS;if(!ok||a.off>=a.art.length)a.art=null;}
    }
    static String art(String line){return part("art",line);}
    /** One part of art or lyrics; the ack names the kind and what the car holds so far. */
    static String part(String kind,String line){
        String k="";boolean lyr=kind.equals("lyr");
        try{java.util.Map<String,Object> j=SettingsBackup.parseJson(line);Object kk=j.get("k");k=kk instanceof String?(String)kk:"";
            int o=((Number)j.get("o")).intValue(),n=((Number)j.get("n")).intValue();byte[] d=BtUpdate.unb64((String)j.get("d"));
            if(lyr&&n>64*1024)throw new IllegalArgumentException("too big");
            byte[] got=(lyr?LYR:ART).add(k,o,n,d);
            if(got!=null){
                if(lyr){Lrc l=Lrc.parse(new String(got,"UTF-8"));if(l==null)throw new IllegalArgumentException("not synced lyrics");if(lyrIn.size()<4)lyrIn.add(new Object[]{k,l});}
                else{if(!ArtCache.image(got))throw new IllegalArgumentException("not an image");if(artIn.size()<4)artIn.add(new Object[]{k,got});}}
            StringBuilder b=new StringBuilder("{\"ack\":\"").append(kind).append("\",\"k\":");MediaLine.json(b,k);
            return b.append(",\"have\":").append(got!=null?n:o+d.length).append(",\"ok\":true}").toString();}
        catch(RuntimeException|java.io.UnsupportedEncodingException e){StringBuilder b=new StringBuilder("{\"ack\":\"").append(kind).append("\",\"k\":");MediaLine.json(b,k);return b.append(",\"ok\":false}").toString();}
    }
    public static final java.util.concurrent.ConcurrentLinkedQueue<String> editCmds=new java.util.concurrent.ConcurrentLinkedQueue<String>();
    /** Answers no client is known for (an edit without a number id): the first client takes them. */
    public static final java.util.concurrent.ConcurrentLinkedQueue<String> replies=new java.util.concurrent.ConcurrentLinkedQueue<String>();
    /** One connected client's answers. */
    static final class Client{final java.util.concurrent.ConcurrentLinkedQueue<String> q=new java.util.concurrent.ConcurrentLinkedQueue<String>();
        /** This phone shows a 대기 단 (command "gears"): the car asks 22 01A5 every second meanwhile (ObdSchedule). */
        boolean gears;
        /** The writer has ended (finally): a "gears" line the reader still had buffered must not count it again. */
        boolean gone;
        /** Album art to this phone (artreq). */
        final ArtOut art=new ArtOut();
        /** 바뀐 값만 바이너리: this phone asked for binary state frames ({"cmd":"sbin","on":1}, StateBin). */
        volatile boolean bin;}
    /** An edit's id as RemoteEdits sees it (unique on this head unit) -> {the client, the id it sent}: two phones may both
     *  number from 1, and each answer (also the later "applied") goes back only to the phone that asked, with its own id.
     *  The newest 256 are kept. */
    private static final java.util.Map<Integer,Object[]> routes=new java.util.LinkedHashMap<Integer,Object[]>(){
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Integer,Object[]> e){return size()>256;}};
    private static int nextId=1;
    private static final java.util.regex.Pattern ID=java.util.regex.Pattern.compile("\"id\"\\s*:\\s*(-?\\d+)");
    /** An answer from the main thread (RemoteEdits): to the client that sent the edit, with its id. */
    public static void reply(String line){
        if(line==null)return;
        java.util.regex.Matcher m=ID.matcher(line);Object[] r=null;
        if(m.find())synchronized(routes){try{r=routes.get(Integer.valueOf(m.group(1)));}catch(NumberFormatException e){r=null;}}
        if(r==null){if(replies.size()<64)replies.add(line);return;}
        java.util.concurrent.ConcurrentLinkedQueue<String> q=((Client)r[0]).q;
        if(q.size()<64)q.add(line.substring(0,m.start(1))+r[1]+line.substring(m.end(1)));
    }
    public static final String[] SYNC={"theme","mode_color","mode_theme","mode_theme_eco","mode_theme_sport","car_paint","sky_8bit","torque_unit","grade_unit","rpm_step","clock_12h","header_logo","header_logo_n",
        "shift_target","redline","analog_look","retro_style","tacho_style","power_view","maint_tab","classic_look","night_look","neon_look","lambda_look","apex_look","taxi_look","boost_look","namp_look","triple_look","audio_look","lambda_down_always","eco_l100","eco_coins","eco_vsavg","eco_goal","speed_cal","speed_cal_ratio",
        "speed_cal_samples","language","lyric_size","lyric_color",LyricSync.KEY,LyricSync.ALL_KEY,PlatePixels.WIDE_KEY,PlatePixels.NARROW_KEY,
        "dyno_mass","dyno_k","dyno_sheet","dyno_pin",OverviewLayout.KEY,"screen_fx"};   // 휠 다이노 (12-11): mass kg, 보정 %, the 기준 dyno sheet ("rpm:PS,.."), the 기준 result (its wall ms as text)   // the plates: 내 차 · 네온 드라이브 · 아케이드 on the phone
    public static final String[] SYNC_PREFIX={"overview_style_","tile_"};
    public static boolean synced(String k){
        if(k==null)return false;for(String x:SYNC)if(x.equals(k))return true;for(String x:SYNC_PREFIX)if(k.startsWith(x))return true;
        return SoundSettings.remote(k)!=null;   // 소리 · 플로팅 설정 (the phone's sheets)
    }
    static volatile java.util.Map<String,Object> cfg=java.util.Collections.emptyMap();private static volatile int cfgSeq;
    /** VehicleDash, once when the outlet starts and then on a settings change (no polling): the synced values out of
     *  pit_vehicle_ui's, and the language (ui_language). Clients get what differs from what they were sent. */
    public static synchronized void config(java.util.Map<String,?> ui,String language){
        java.util.TreeMap<String,Object> m=new java.util.TreeMap<String,Object>();
        if(ui!=null)for(java.util.Map.Entry<String,?> e:ui.entrySet()){Object v=e.getValue();
            if(synced(e.getKey())&&(v instanceof String||v instanceof Boolean||v instanceof Number))m.put(e.getKey(),v);}
        if(language!=null)m.put("language",language);
        if(!m.containsKey(ShiftGuide.BEEP_KEY))m.put(ShiftGuide.BEEP_KEY,0);   // always there: a phone shows its row only then (an older car would refuse it)
        if(!m.containsKey(LyricSync.ALL_KEY))m.put(LyricSync.ALL_KEY,0);   // always there: a phone offers 가사 싱크 모든 곡 only then
        {Object e=m.get("engine_sound_engine");if(!SettingsLayout.TRIAL_SOUNDS&&e instanceof Integer)m.put("engine_sound_engine",SettingsLayout.engine((Integer)e));}   // as it plays
        if(SettingsLayout.SYNTHS){m.put(SynthSet.COUNT,SynthSet.B_ENGINES.length);if(!m.containsKey(SynthSet.KIND.key))m.put(SynthSet.KIND.key,SynthSet.OLD);SynthSet.carPops(m);}   // always there: how a phone knows this car has the synthesizers, and which (SoundSheet); without them no 소리 종류: the phone shows none
        if(SettingsLayout.TRIAL_SOUNDS){m.put(SoundSettings.USERS,SettingsLayout.USER_NAMES.length);if(!m.containsKey(SoundSettings.LAUNCH))m.put(SoundSettings.LAUNCH,false);}
        {Object g=ui==null?null:ui.get(GearRatios.KEY);if(CarModel.current()!=CarModel.PD&&g instanceof String)m.put(GearRatios.KEY,g);}   // 배운 기어비: another car's phone shows the same gear rpm
        if(CarSpec.rows(CarModel.current().product).length>0)m.put(CarSense.SENT,CarSense.text());   // 구성: the car's result, the phone picks none of its own
        m.put("car_product",CarModel.current().product);   // the phone draws the same logo (owner 12-22); not a setting, never edited back
        {Object k=ui==null?null:ui.get(CarModel.ICON_KEY);m.put("car_icon",CarModel.icon(k instanceof String?(String)k:"",CarModel.current().product));}   // 앱 아이콘 as shown, for the phone's update page
        if(!m.equals(cfg)){cfg=java.util.Collections.unmodifiableMap(m);cfgSeq++;}
    }
    /** The cfg line for now against what was sent (null: all, "full"); null when nothing differs. */
    public static String cfgLine(java.util.Map<String,Object> now,java.util.Map<String,Object> sent){
        StringBuilder b=new StringBuilder("{\"cfg\":").append(CFG).append(sent==null?",\"full\":true":"").append(",\"v\":{");int n=0;
        java.util.TreeSet<String> keys=new java.util.TreeSet<String>(now.keySet());if(sent!=null)keys.addAll(sent.keySet());
        for(String k:keys){Object v=now.get(k);if(sent!=null&&(v==null?!sent.containsKey(k):v.equals(sent.get(k))))continue;
            if(n++>0)b.append(',');str(b,k);b.append(':');
            if(v instanceof String)str(b,(String)v);else if(v instanceof Float||v instanceof Double){double d=((Number)v).doubleValue();b.append(Double.isNaN(d)||Double.isInfinite(d)?"null":String.valueOf(v));}
            else b.append(v);}   // Boolean, Integer, Long; null
        if(n==0&&sent!=null)return null;
        return b.append("}}").toString();
    }
    private static void str(StringBuilder b,String s){b.append('"');for(char c:s.toCharArray()){if(c=='"'||c=='\\')b.append('\\').append(c);else if(c<0x20)b.append(String.format("\\u%04x",(int)c));else b.append(c);}b.append('"');}
    public static String hello(){return "{\"hello\":"+PROTO+",\"hz\":"+HZ+",\"torque\":"+Telemetry.torqueUnit+",\"keys\":"+Telemetry.LABELS.length+",\"artp\":1,\"line\":"+LINE_MAX+"}";}   // artp: the car sends its album art when asked (artreq)
    // ---- 폰 엔진음 (owner 12-23): a phone makes the engine sound and plays it over Bluetooth, the car's own rests meanwhile ----
    /** The phone says so again every 2 s; one that stops saying it (or goes: stream's finally) gives the car its sound back.
     *  Only in memory: the car's 엔진 사운드 settings are never written. */
    static final long PSOUND_MS=8000;
    private static Client soundFrom;private static long soundAt;
    private static synchronized String phoneSound(boolean on,Client from){
        if(on){if(from!=null&&!from.gone){soundFrom=from;soundAt=System.nanoTime();}}else if(soundFrom==from)soundFrom=null;
        return "{\"ack\":\"psound\",\"on\":"+on+"}";}
    /** A phone makes the engine sound now. */
    static synchronized boolean phoneSounds(){return soundFrom!=null&&System.nanoTime()-soundAt<PSOUND_MS*1000000L;}

    /** A command from the client (one JSON line) and the line to send back, or null. {"cmd":"ping","t":x} -> {"pong":x}
     *  (the client's round trip); {"cmd":"rec","on":true|false} -> {"ack":"rec","on":..} and remoteRec (the phone keeps its
     *  own recording; nothing on the head unit acts on it yet). Anything else: null. */
    public static String command(String line){return command(line,null);}
    static String command(String line,Client from){
        if(line==null)return null;
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("\"cmd\"\\s*:\\s*\"(\\w+)\"").matcher(line);if(!m.find())return null;
        String c=m.group(1);
        if(c.equals("ping")){java.util.regex.Matcher t=java.util.regex.Pattern.compile("\"t\"\\s*:\\s*(-?\\d+)").matcher(line);return "{\"pong\":"+(t.find()?t.group(1):"0")+"}";}
        if(c.equals("taxi")){java.util.regex.Matcher a=java.util.regex.Pattern.compile("\"a\"\\s*:\\s*\"(button|receipt)\"").matcher(line);
            if(!a.find()||taxiCmds.size()>=4)return "{\"ack\":\"taxi\",\"ok\":false}";
            taxiCmds.add(a.group(1));return "{\"ack\":\"taxi\",\"a\":\""+a.group(1)+"\"}";}
        if(c.equals("media")){java.util.regex.Matcher k=java.util.regex.Pattern.compile("\"k\"\\s*:\\s*(-?[01]|[78])\\b").matcher(line);   // 7 랜덤, 8 반복 (the media line's "rp")
            if(!k.find()||mediaCmds.size()>=4)return "{\"ack\":\"media\",\"ok\":false}";
            mediaCmds.add(Integer.valueOf(k.group(1)));return "{\"ack\":\"media\",\"k\":"+k.group(1)+"}";}
        if(c.equals("drag")){java.util.regex.Matcher o=java.util.regex.Pattern.compile("\"on\"\\s*:\\s*(true|false)\\b").matcher(line);
            if(!o.find()||dragCmds.size()>=4)return "{\"ack\":\"drag\",\"ok\":false}";
            dragCmds.add(Boolean.valueOf(o.group(1)));return "{\"ack\":\"drag\",\"on\":"+o.group(1)+"}";}
        if(c.equals("edit")){if(editCmds.size()>=32)return "{\"ack\":\"edit\",\"id\":-1,\"state\":\"refused\",\"what\":\"\",\"why\":\"요청 과다\"}";
            if(from!=null){java.util.regex.Matcher i=ID.matcher(line);
                if(i.find())synchronized(routes){int id=nextId++;if(nextId>1000000000)nextId=1;routes.put(id,new Object[]{from,i.group(1)});line=line.substring(0,i.start(1))+id+line.substring(i.end(1));}}
            editCmds.add(line);return null;}   // answered from the main thread (reply)
        if(c.equals("artreq")){if(from!=null)artAsk(from.art,line);return null;}   // the phone wants the car's art (issue #11)
        if(c.equals("artack")){if(from!=null)artAck(from.art,line,System.currentTimeMillis());return null;}
        if(c.equals("art"))return art(line);if(c.equals("lyr"))return part("lyr",line);   // album art the phone found (MediaLine art:false)
        if(c.equals("inf"))return info(line);
        if(c.equals("nolyr"))return noLyrics(line);   // LRCLIB has none (12-11): 가사 없음; an older car ignores the line   // track info the phone found (MediaLine inf:false)
        if(c.equals("up"))return BtUpdate.command(line);   // 폰으로 차 앱 업데이트 (BtUpdate)
        if(c.equals("wx"))return Wx.command(line);   // 날씨: the forecast the phone fetched for the car's cell (Wx)
        if(c.equals("crashclr")){java.util.regex.Matcher t=java.util.regex.Pattern.compile("\"to\"\\s*:\\s*(\\d{1,18})").matcher(line);   // 신고 뒤 삭제: the records the phone reported
            int n=t.find()?com.veloster.diagnostics.CarCrash.clear(com.veloster.diagnostics.ErrorLog.dir(),Long.parseLong(t.group(1))):0;return "{\"ack\":\"crashclr\",\"n\":"+n+"}";}
        if(c.equals("psound"))return phoneSound(line.matches(".*\"on\"\\s*:\\s*true.*"),from);
        if(c.equals("gears")){boolean on=line.matches(".*\"on\"\\s*:\\s*true.*");   // 대기 단 on the phone's page now (owner 12-11)
            if(from!=null)synchronized(from){if(!from.gone&&from.gears!=on){from.gears=on;ObdSchedule.phoneGears(on);}}return null;}
        if(c.equals("dest"))return NaviDest.command(line);   // 내비 목적지 (from upstream 7c68a868): to the stock navigation, stopped only
        if(c.equals("pack")&&SettingsLayout.TRIAL_SOUNDS)return EnginePackIn.command(line);   // 녹음 엔진음 음원팩 from the phone (from upstream 1fbe28d3)
        if(c.equals("model"))return ModelPack.command(line);   // 벨로스터 3D 모델 from the phone
        if(c.equals("navsearch"))return NaviSearch.command(line,from==null?null:from.q);   // 내비 검색 (from upstream 3a23e795): the navi's own list, answered later
        if(c.equals("peakclr")){peakClear=true;return null;}   // 최고값 지우기: the next peaks line shows it
        if(c.equals("sbin")){if(from!=null)from.bin=line.matches(".*\"on\"\\s*:\\s*(1|true)\\b.*");return null;}   // 바뀐 값만 바이너리 (StateBin), the phone asks on connecting
        if(c.equals("rec")){boolean on=line.matches(".*\"on\"\\s*:\\s*true.*");remoteRec=on;return "{\"ack\":\"rec\",\"on\":"+on+"}";}
        return null;
    }
    /** Longest line taken from a client (bytes), told in the hello ("line"): 64 KB since 12-26, for a settings backup with full
     *  records coming back; a car without it takes 16 KB. */
    public static final int LINE_MAX=65536;
    /** readLine with a cap: a client's line over LINE_MAX is dropped whole ("", not a command), so a client that never sends
     *  a newline cannot grow the head unit's memory. null at the end of the stream. */
    public static String readLine(java.io.InputStream r,java.io.ByteArrayOutputStream b)throws IOException{
        b.reset();boolean over=false;int c;
        while((c=r.read())>=0){if(c=='\n')return over?"":b.toString("UTF-8");if(c=='\r')continue;if(b.size()<LINE_MAX)b.write(c);else over=true;}
        return b.size()>0&&!over?b.toString("UTF-8"):null;
    }
    /** A client's lines, and the raw bytes after a bin line (BtUpdate: 바이너리 조각) handed over whole. Bytes, not a Reader:
     *  a Reader would take the raw bytes as text. */
    public static void commands(java.io.InputStream in,OutputStream out)throws IOException{commands(in,out,null);}   // host tests
    static void commands(java.io.InputStream in,OutputStream out,Client me)throws IOException{
        java.io.InputStream r=new java.io.BufferedInputStream(in,65536);java.io.ByteArrayOutputStream buf=new java.io.ByteArrayOutputStream();String l;
        while((l=readLine(r,buf))!=null){int n=BtUpdate.binLen(l);String a;
            if(n<0)a=command(l,me);
            else{byte[] d=new byte[n];for(int g=0,k;g<n;g+=k)if((k=r.read(d,g,n-g))<0)throw new IOException("bin cut");a=BtUpdate.bin(l,d);}
            if(a!=null){if(me==null)send(out,a);else queue(me,a);}}
    }
    /** An answer for the writer (12-21 실차: the reader thread wrote 4 echo lines of 8 KB at once next to the writer's state
     *  lines, and the head unit's Bluetooth closed the link under A2DP). In order; the reader waits while ANSWERS_MAX are
     *  unsent (a phone's window, never dropped). */
    static final int ANSWERS_MAX=32;
    static void queue(Client me,String a)throws IOException{
        while(me.q.size()>=ANSWERS_MAX&&!me.gone)try{Thread.sleep(5);}catch(InterruptedException e){throw new IOException("gone");}
        me.q.add(a);synchronized(WAKE){clock.wake(WAKE);}
    }
    /** A line at least BIG long goes out BIG_GAP_MS after the last big one at the soonest, the state lines between: no
     *  4 at once (8 KB / 20 ms = 400 KB/s, far above the link's ~90 KB/s: only a burst waits). */
    static final int BIG=2048;static final long BIG_GAP_MS=20;
    /** The queued answers that may go now; the ms until the next big one may (0: none waits). */
    static long sendAnswers(OutputStream out,java.util.Queue<String> q,long[] lastBig,long now)throws IOException{
        for(String r;(r=q.peek())!=null;){
            if(r.length()>=BIG){long w=lastBig[0]+BIG_GAP_MS-now;if(w>0)return w;lastBig[0]=now;}
            q.poll();send(out,r);}
        return 0;
    }
    /** The client asked for a recording (command "rec"). */
    public static volatile boolean remoteRec;
    /** One client, until it goes away (IOException) or the outlet closes. */
    public static void stream(OutputStream out)throws IOException{stream(null,out,false);}
    /** bt: the Bluetooth outlet's client (loops on btOpen instead of open). in: the client's commands (null: none read). */
    public static void stream(final java.io.InputStream in,final OutputStream out,boolean bt)throws IOException{
        send(out,hello());send(out,labels());
        int cs=cfgSeq;java.util.Map<String,Object> sentCfg=cfg;send(out,cfgLine(sentCfg,null));
        if(in!=null){String l=com.veloster.diagnostics.CarCrash.outLine(com.veloster.diagnostics.ErrorLog.dir(),System.currentTimeMillis());if(l!=null)send(out,l);
            if(bt){l=LinkRetry.outLine();if(l!=null)send(out,l);}}   // the tries before this link, for 문제 신고 (LinkRetry); before it, 오류 자동 첨부: the kept crash · stall records, once a connection (a phone that does not know the line skips it)
        int ts=-1,ms=-1,ps=-1,ds=-1,ns=-1,rs=-1,ys=-1,ss=-1,pks=-1,las=laneMarks==0?laneSeq:-1;
        Thread rx=null;final Client me=new Client();final Line line=new Line();final StateBin.Enc enc=new StateBin.Enc();clients.incrementAndGet();
        if(in!=null){rx=new Thread("car-outlet-cmd"){public void run(){
            try{commands(in,out,me);}
            catch(IOException e){/* the client went away (or a bin line past MAX_BIN): the writer finds out on its next line */
                if(e.getMessage()!=null&&e.getMessage().startsWith("bin"))try{in.close();}catch(IOException x){/* gone */}}}};rx.setDaemon(true);rx.start();}
        try{
            long sent=-1,last=clock.now(),t0=last;boolean upSent=false,binNow=false;long[] lastBig={0};
            int locLa=Integer.MIN_VALUE,locLo=0;long locAt=0;int gpsSeen=-1;
            while(bt?btOpen:open){
                CarEngine.CarState s=CarEngine.state;long now=clock.now();
                if(cfgSeq!=cs){cs=cfgSeq;java.util.Map<String,Object> m=cfg;String l=cfgLine(m,sentCfg);sentCfg=m;if(l!=null)send(out,l);}   // a settings change: what differs only
                if(taxiSeq!=ts){ts=taxiSeq;String l=taxi;if(l!=null)send(out,l);}   // the meter: what the head unit counted
                if(maintSeq!=ms){ms=maintSeq;String l=maint;if(l!=null)send(out,l);}   // 정비 records and change times
                if(powerSeq!=ps){ps=powerSeq;String l=power;if(l!=null)send(out,l);}   // the learned curve
                if(dynoSeq!=ys){ys=dynoSeq;String l=dyno;if(l!=null)send(out,l);}   // 휠 다이노 results
                if(mediaSeq!=ds){ds=mediaSeq;String l=media;if(l!=null)send(out,l);}   // the track now
                if(naviSeq!=ns){ns=naviSeq;String l=navi;if(l!=null)send(out,l);}   // the navigation's guidance (the HUD pages)
                if(laneSeq!=las){las=laneSeq;send(out,laneLine(laneMarks));}   // 크루즈 · 차로
                if(tripsSeq!=rs){rs=tripsSeq;String l=trips;if(l!=null)send(out,l);}   // 주행 요약: the kept drives
                if(sumsSeq!=ss){ss=sumsSeq;String l=sums;if(l!=null)send(out,l);}   // TRIP · 에코 · 기록: the car's numbers (all_dup 3A)
                if(peaksSeq!=pks){pks=peaksSeq;String l=peaks;if(l!=null)send(out,l);}   // 최고값: the car's own, so the phone's is the same
                if(in!=null&&GpsFix.seq!=gpsSeen&&GpsFix.any()){gpsSeen=GpsFix.seq;int la=Wx.cell(GpsFix.lat),lo=Wx.cell(GpsFix.lon);   // 날씨: the car's 0.1° cell for the phone, at once and then when it changes (5 min apart at most)
                    if((la!=locLa||lo!=locLo)&&(locLa==Integer.MIN_VALUE||now-locAt>=300000||now<locAt)){locLa=la;locLo=lo;locAt=now;send(out,Wx.locLine(la,lo));}}
                long hold=sendAnswers(out,me.q,lastBig,now);
                for(String r;(r=replies.poll())!=null;)send(out,r);
                boolean fresh=false;
                if(s!=null&&s.seq!=sent){sent=s.seq;boolean b=me.bin;if(b!=binNow){binNow=b;enc.reset();}if(b)enc.send(out,s);else line.send(out,s);last=now;fresh=true;}   // the same moments either way
                else if(now-last>=1000){send(out,"{\"hb\":"+(s==null?0:s.at)+"}");last=now;}   // the client tells a quiet engine from a lost link
                if(in!=null&&(fresh||now-last>=200)){String l=artStep(me.art,now);if(l!=null)send(out,l);}   // album art: just after a state line, or on a quiet engine
                if(in!=null&&!upSent&&(sent!=-1||now-t0>=1000)){upSent=true;send(out,BtUpdate.status());}   // 차 업데이트 (a client that talks back): this app's build and a transfer's state, after the first state line
                synchronized(WAKE){CarEngine.CarState n=CarEngine.state;   // asleep until the next state (kick) or 1000/HZ ms for the rest and the heartbeat
                    long w=me.q.isEmpty()?1000/HZ:hold;   // an answer waiting: at once, or when its big line may go
                    if((n==null||n.seq==sent)&&w>0)try{clock.sleep(WAKE,w);}catch(InterruptedException e){return;}}
            }
        }finally{clients.decrementAndGet();if(rx!=null)rx.interrupt();synchronized(me){me.gone=true;if(me.gears){me.gears=false;ObdSchedule.phoneGears(false);}}phoneSound(false,me);}   // a phone gone: its 대기 단 too
    }
    /** What the loop tells time by and sleeps on (sleep, wake: with the lock held). Another one only in OutletPaceTest: steps of
     *  its own, so the pace is checked the same on a busy PC. */
    public static class Clock{
        public long now(){return System.currentTimeMillis();}
        public void sleep(Object lock,long ms)throws InterruptedException{lock.wait(ms);}
        public void wake(Object lock){lock.notifyAll();}
    }
    public static volatile Clock clock=new Clock();
    private static final Object WAKE=new Object();
    /** The engine published a state: the clients send it now, not on their next 100 ms look (2026-12-08: a 10 Hz poll of a
     *  12.3 Hz source dropped ~2 a second, added ~50 ms on average and sent at uneven gaps). Cheap with no client. */
    static void kick(){if(clients.get()>0)synchronized(WAKE){clock.wake(WAKE);}}
    /** Clients streaming now: the lines only they read (records, meter, curve) are not built while none is. */
    public static final java.util.concurrent.atomic.AtomicInteger clients=new java.util.concurrent.atomic.AtomicInteger();
    private static void send(OutputStream out,String line)throws IOException{byte[] b=(line+"\n").getBytes("UTF-8");synchronized(out){out.write(b);out.flush();}}
    /** An ACL up counts this long into a nap only: a try's own ACL (no audio link to the receiver: each try brings one up)
     *  can come just after the try failed, and woke the nap at once, try after try with no back-off. */
    static final long ACL_AFTER=2000;
    private static final Object NAP=new Object();private static boolean napping,woke;private static long napAt;
    /** Ends a nap now if it is at least after ms old; nothing when none is going (a wake while connected or trying is not kept
     *  for the next wait). CarBtOut's wait between tries (here: host tests). */
    public static void btWake(long after){synchronized(NAP){if(napping&&System.nanoTime()/1000000-napAt>=after){woke=true;NAP.notifyAll();}}}
    /** Asked every LinkRetry.LOOK_MS of a wait, outside NAP (btWake comes from the main thread): true = the rest is 5 s at most. */
    public interface Look{boolean sooner();}
    /** Waits ms, or less when woken: true then. */
    public static boolean btNap(long ms)throws InterruptedException{return btNap(ms,null,LinkRetry.LOOK_MS,LinkRetry.MIN_MS);}
    public static boolean btNap(long ms,Look look)throws InterruptedException{return btNap(ms,look,LinkRetry.LOOK_MS,LinkRetry.MIN_MS);}
    public static boolean btNap(long ms,Look look,long every,long soon)throws InterruptedException{   // every, soon: the tests' shorter ones
        long end;synchronized(NAP){napping=true;woke=false;napAt=System.nanoTime()/1000000;end=napAt+ms;}
        try{while(true){
            synchronized(NAP){long till=look==null?end:Math.min(end,System.nanoTime()/1000000+every);
                for(long l;!woke&&(l=till-System.nanoTime()/1000000)>0;)NAP.wait(l);
                if(woke)return true;}
            if(System.nanoTime()/1000000>=end)return false;
            if(look!=null&&look.sooner())end=Math.min(end,System.nanoTime()/1000000+soon);
        }}finally{synchronized(NAP){napping=false;}}
    }
}
