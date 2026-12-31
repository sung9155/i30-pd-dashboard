package com.veloster.vehicle;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.List;

/**
 * Active OBD-II mode 01 poller over the head unit's MICOM diagnostic channel (the same channel {@link DtcReader}
 * uses). READ ONLY: it asks for values the hscan broadcast does not carry — ambient temperature (0x46), fuel level
 * (0x2F), catalyst temperature (0x3C) and absolute load (0x43) from the engine, the 7DCT clutch temperatures from the
 * transmission — each on its own period under one request budget (ObdSchedule), and feeds them to a sink. Only on pd_kr, only while the gate is open (ignition on), and it steps aside while
 * a trouble-code read runs (the channel is shared). The engine ECU answered these in the 2026-11-02 probe.
 * It also asks the diesel DPF PIDs 0x7A/0x7C/0x8B; a PID that gets no positive reply three times in a row (a petrol
 * engine) is dropped for the session, and their raw replies are logged at most every 10 s for a diesel owner's record.
 * Probe (2026-11-04, read only; since 12-23 on the command alone, TEST obd probe): it asks a few
 * Hyundai data identifiers (mode 22) once each and logs the raw reply: engine oil temperature, boost / wastegate and
 * per-cylinder knock retard from the engine, DCT clutch temperatures from the transmission. Which identifiers to try
 * came from the OBDb Hyundai-i30 signal set (CC BY-SA 4.0); nothing is decoded or shown until our own car's replies
 * confirm the layout.
 */
public final class ObdLive {
    public interface Sink { void value(int pid,byte[] data); }   // data: the reply bytes after the PID
    public interface Gate { boolean open(); }
    /** DtcReader raises this while it reads trouble codes; the poller pauses so the two never share the channel. */
    public static volatile boolean diagBusy;
    // ---- 12초 문 (owner 12-23, ObdSchedule.AccHold): nothing to the micom while ACC is off, nor in its first 12 s on ----
    static final ObdSchedule.AccHold ACC=new ObdSchedule.AccHold();
    static final String ACC_ACTION="com.hkmc.intent.action.ACTION_ACC_STATUS_CHANGED",ACC_EXTRA="android.ibox.mode.EXTRA_ACC_STATUS";
    private static android.content.SharedPreferences prefs;private static android.content.BroadcastReceiver accRx;
    /** The gate: both ways out to the micom (askRaw here, DtcReader.ask) look at it right before they send. */
    static boolean held(){return ACC.hold(SystemClock.elapsedRealtime(),waitMs());}
    /** The hidden obd_acc_wait (whole seconds, TEST set), to try another wait in the car; anything else in it is the 12 s. */
    private static long waitMs(){
        try{return prefs==null?ObdSchedule.AccHold.WAIT_MS:Math.max(0,prefs.getInt("obd_acc_wait",(int)(ObdSchedule.AccHold.WAIT_MS/1000)))*1000L;}
        catch(ClassCastException e){return ObdSchedule.AccHold.WAIT_MS;}}
    /** The stock ACC status in its broadcast (0 ACCON, 6 DELAYMODE, 7 PRESYSTEMOFF, 255 OFF); -1: none. */
    static int accOf(android.content.Intent i){
        Object v=i==null||i.getExtras()==null?null:i.getExtras().get(ACC_EXTRA);
        try{return v==null?-1:Integer.parseInt(v.toString());}catch(NumberFormatException e){return -1;}}
    /** Hears the stock ACC status for the process's life: from the boot receiver, and from the car data's start before anything can
     *  ask. The status now is what registerReceiver returns; its callback comes 0.5-9.5 s later, the main thread being busy at a start. Main thread. */
    public static void watch(android.content.Context c){
        if(accRx!=null)return;
        android.content.Context app=c.getApplicationContext();prefs=app.getSharedPreferences("pit_vehicle_ui",0);
        ObdOnly.unit(android.os.Build.PRODUCT,android.os.Build.DEVICE);if(ObdOnly.car())only(app);
        accRx=new android.content.BroadcastReceiver(){@Override public void onReceive(android.content.Context x,android.content.Intent i){
            if(!isInitialStickyBroadcast())acc(accOf(i),false);}};
        try{acc(accOf(app.registerReceiver(accRx,new android.content.IntentFilter(ACC_ACTION))),true);}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","OBD acc: "+e);}
    }
    /** OBD로 읽기: its switch as kept, and the screen going off and on (the head unit's own broadcast, and Android's). On such a unit alone. */
    private static void only(android.content.Context app){
        try{ObdOnly.load(prefs.getBoolean(ObdOnly.KEY,false));}catch(ClassCastException e){ObdOnly.load(false);}
        android.content.IntentFilter f=new android.content.IntentFilter();for(String s:SCREEN)f.addAction(s);
        try{app.registerReceiver(new android.content.BroadcastReceiver(){@Override public void onReceive(android.content.Context x,android.content.Intent i){
            ObdOnly.dark=String.valueOf(i.getAction()).endsWith("_OFF");}},f);}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","OBD screen: "+e);}
    }
    private static final String[] SCREEN={"android.intent.action.SCREEN_OFF","android.intent.action.SCREEN_ON","com.mobis.intent.action.SCREEN_OFF","com.mobis.intent.action.SCREEN_ON"};
    /** first: on already when we began to listen, and since when is not said: if the ignition itself booted the head unit, BOOT_ON_MS
     *  in at the latest, else counted from now. ponytail: for that boot's first BOOT_MS only; ACC off and on again within them, unheard (our process
     *  dead), and asked at once would still lock us out: keep the last ACC change in a file if that is ever seen. */
    private static void acc(int st,boolean first){
        if(st<0)return;   // not said (a bench unit)
        long now=SystemClock.elapsedRealtime();boolean boot=first&&st==0&&now<BOOT_MS&&bootedByAcc();
        int was=ACC.acc();if(!ACC.acc(st,boot?Math.min(now,ObdSchedule.AccHold.BOOT_ON_MS):now))return;
        android.util.Log.i("VehicleDash","OBD acc "+st+(st!=0?": paused":": ask in "+Math.max(0,ACC.on()+waitMs()-now)/1000+" s"+(boot?" (on since boot)":"")));
        if(st==0)ObdSchedule.show(ObdSchedule.missing(null));   // the engine starts again: every slow value reads "—" by now
        Runnable r=started;if(r!=null&&st==0&&was>0)r.run();   // off before: known. A new process that finds it on (an update, a crash) saw no start
    }
    /** Run when the ignition comes on again in this process's life (시동 때 계기판 열기, BootReceiver.watchStarts). Main thread. */
    public static volatile Runnable started;
    /** The stock ACC status: 0 on, more off, -1 not said. */
    public static int accNow(){return ACC.acc();}
    private static final long BOOT_MS=180000;
    /** The stock boot reason: 1 BOOT_NORMAL = the ignition (every cold start in the logs), 2 a door, 5 a remote start. By name: its
     *  number differs between firmwares. Not to be had: false, the 12 s are waited. */
    private static boolean bootedByAcc(){
        try{Object s=Class.forName("com.hkmc.micom.ISystemService$Stub").getMethod("asInterface",IBinder.class).invoke(null,service("com.hkmc.micom.system"));
            return ((Number)Class.forName("com.hkmc.micom.ISystemService").getMethod("getMicomBootMode").invoke(s)).intValue()==1;}
        catch(Throwable e){return false;}}
    private static IBinder service(String name) throws Exception {return (IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,name);}
    /** A request of ours is in flight (DtcReader waits for it to end before it sends its own). */
    static volatile boolean asking;
    /** Our last request that timed out: its reply, arriving late, is ours and not another tester's. */
    private volatile int lateEcu=-1;private volatile byte[] lateReq;private volatile long lateUntil;private static final long LATE_MS=3000;
    private boolean late(int ecu,byte[] r){byte[] q=lateReq;if(q==null||ecu!=lateEcu||SystemClock.elapsedRealtime()>=lateUntil)return false;
        boolean ours=positive(r,q)||r.length>=2&&(r[0]&255)==0x7f&&(r[1]&255)==(q[0]&255);if(ours)lateReq=null;return ours;}

    private static final String SERVICE="com.hkmc.micom.hscanmicomservice";
    private static final String SIFACE="com.hkmc.hscan.IHscanMicomService";
    private static final String LIFACE="com.hkmc.hscan.IHscanMicomListener";
    private static final int EMS=0x27,TCU=0x26,TPMS=0x24,BCM=0x30;   // MiComDefine TP_DEVICE_* (TPMS 0x24 read from the firmware's <clinit>)
    /** ECU, then the request: 22 + data identifier. */
    private static final int[][] PROBE={{EMS,0x22,0xE0,0x01},{EMS,0x22,0xED,0x02},{EMS,0x22,0xE0,0x11},{EMS,0x22,0xE0,0x21},
        {EMS,0x22,0xE0,0x0A},{EMS,0x22,0xE0,0x03},{TCU,0x22,0x01,0xA4},{TCU,0x22,0x01,0xA5},
        // tyre temperatures: Kia Ceed CD (the PD's sibling) and other Hyundai / Kia answer 22 C00B on 7A0, older ones 21 06
        // on 7D6 (OBDb); which TP_DEVICE the micom maps to 7A0 is unknown, so ask the TPMS and the BCM
        {TPMS,0x22,0xC0,0x0B},{BCM,0x22,0xC0,0x0B},{TPMS,0x21,0x06},
        // diesel (OBDb Hyundai-i30): differential pressure E0F1, successful regenerations E0F2, KWP 21 06 regeneration state, 21 03 block
        {EMS,0x22,0xE0,0xF1},{EMS,0x22,0xE0,0xF2},{EMS,0x21,0x06},{EMS,0x21,0x03},
        // the live ED03 poll logs its drop only once, early, and the record keeps only the log tail: ask it here too
        {EMS,0x22,0xED,0x03},{EMS,0x22,0xED,0x06},   // ED06: regeneration completed state (Kia Ceed 2018 in OBDb)
        // ED1D, the soot load the DPF tile leads with: on a v1.8.6 diesel it showed "—" and its one drop line can fall off the tail
        {EMS,0x22,0xED,0x1D},
        // exhaust gas temperature bank 1, the standard PID (01 7C, DPF temperature, got no answer on a diesel PD)
        {EMS,0x01,0x78}};
    /** TEST obd probe: each of them once, read only (owner 12-23: no longer by itself 20 s into every start, when the values on
     *  show are due too). */
    static volatile boolean probeNow;
    private static final long REPLY_MS=300,SLOW_REPLY_MS=1200;   // a mode 01 PID is one frame; a mode 22 block (ED03 ~59 B, 01A4) is multi-frame and slower
    private final long[] dpfLogged=new long[256];
    /** Burst (sports drive): while the pedal is past half or the engine is past 4000 rpm, and 3 s after, ask the
     *  boost (E003) and knock (E00A) blocks every 0.5 s and the oil block (E001) every 5 s, each logged with rpm,
     *  pedal and computed boost so a pull lines up with the hscan record. Capped so the record's log tail keeps it. */
    private static final float BURST_PEDAL=50,BURST_RPM=4000;private static final long BURST_HOLD=3000,BURST_EVERY=500;
    private static final int BURST_MAX=2400;
    private static final byte[][] BURST={{0x22,(byte)0xE0,0x03},{0x22,(byte)0xE0,0x0A},{0x22,(byte)0xE0,0x01}};
    private long burstUntil,nextBurst;private int burstLines,burstStep;

    private final Object lock=new Object();
    private final List<byte[]> replies=new ArrayList<byte[]>();
    private int expectEcu=-1;
    private volatile boolean running;
    /** When the requests began to go unanswered (0: answered), for the "replies back" line. */
    private static volatile ObdSchedule current;
    /** The live requests' tally for the diagnostics line; empty before the poller starts (or off the PD). */
    public static String summary(){ObdSchedule s=current;if(ObdOnly.on)return ObdOnly.summary(SystemClock.elapsedRealtime());if(s==null)return "";StringBuilder b=new StringBuilder(" | obd ").append(s.summary(SystemClock.elapsedRealtime()));
        if(passive>0)b.append(" | passive ").append(passive);
        if(held())b.append(" | acc hold ").append(ACC.acc());
        if(listening(SystemClock.elapsedRealtime()))b.append(" | listen ").append(sharedHeard).append('/').append(sharedSent);
        synchronized(RAW){if(!RAW.isEmpty()){java.util.List<String> keys=new java.util.ArrayList<String>(RAW.keySet());   // two raw blocks a line, in turn
            for(int i=0;i<Math.min(2,keys.size());i++){String k=keys.get((rawTurn+i)%keys.size());b.append(" | raw ").append(k).append(": ").append(RAW.get(k));}
            rawTurn+=2;}}
        // repeated every 5 s: the head unit's log keeps only the last seconds, so a one-off line never reaches a record
        synchronized(PROBED){if(!PROBED.isEmpty()){b.append(" | probe");for(java.util.Map.Entry<String,String> e:PROBED.entrySet())b.append(' ').append(e.getKey()).append('=').append(e.getValue());}}
        synchronized(OTHER){if(!OTHER.isEmpty()){b.append(" | other");for(String o:OTHER)b.append(" [").append(o).append(']');}}
        synchronized(STRAY){for(int i=0;i<128;i++)if(STRAY[i]>0)b.append(" | stray ").append(String.format("%02X",i)).append(' ').append(STRAY[i]).append(' ').append(strayHead[i]);}
        synchronized(TCU_RAW){for(java.util.Map.Entry<String,String> e:TCU_RAW.entrySet())b.append(" | tcu ").append(e.getKey()).append(": ").append(e.getValue());}
        b.append(" | pair mil ").append(Telemetry.pairMilObd).append('/').append(Telemetry.pairMilHscan).append(" fuel ").append(Telemetry.pairFuelObd).append('/').append(Telemetry.pairFuelHscan);   // OBD / hscan candidate (Telemetry.pair*)
        return b.toString();}
    /** Replies that came back from another device than the one asked (per TP_DEVICE code), with the last one's first bytes:
     *  shows an ECU answering under another code (a diesel engine, say), which the matching would otherwise drop unseen. */
    private static final int[] STRAY=new int[128];private static final String[] strayHead=new String[128];
    private Thread thread;
    private volatile Sink sink;
    /** Replies another tester asked for that we could use (the same request as one of ours), and the kinds we could not. */
    private static volatile int passive;
    private static final java.util.Set<String> OTHER=new java.util.LinkedHashSet<String>();
    /** The latest reply of each engine block we do not decode ("27 62 E0 F1" -> hex): two ride on each status line in turn,
     *  so a record shows a DAG3's E0F1 / ED07 / ED01 (or our probe's) in full. */
    private static final java.util.Map<String,String> RAW=new java.util.LinkedHashMap<String,String>();private static int rawTurn;
    private static void keepRaw(int ecu,byte[] r){
        if(ecu!=EMS||r==null||r.length<4||(r[0]&255)!=0x62)return;
        int did=(r[1]&255)<<8|(r[2]&255);if(did==Telemetry.DID_DPF||did==Telemetry.DID_SOOT)return;   // decoded, and logged by dpfLog
        String k=String.format("%02X %02X %02X %02X",ecu,r[0]&255,r[1]&255,r[2]&255);StringBuilder b=new StringBuilder();
        ObdSchedule.hex(b,r,3,false);
        synchronized(RAW){if(RAW.containsKey(k)||RAW.size()<8)RAW.put(k,b.toString());}
    }
    /** Another tester on the engine: three of its replies within 10 s, and for 30 s after the last one ObdSchedule.shared decides
     *  whether the engine is asked (a HUD: yes; a DAG3 polls it nonstop and it then answers none of ours, 2026-11-07/08: once in 10 s). */
    private static volatile long foreignLast,foreignAt=Long.MIN_VALUE/2;private static int foreignN;
    private static void noteForeign(int ecu){
        if(ecu!=EMS)return;long now=SystemClock.elapsedRealtime();
        if(now-foreignLast>10000)foreignN=0;foreignLast=now;if(++foreignN>=3)foreignAt=now;
    }
    static boolean listening(long now){return now-foreignAt<30000;}
    private static volatile int sharedSent,sharedHeard;   // our engine requests while a tester was heard, and how many were answered
    /** The latest probe answer per request ("27 22ED03" -> "none" / "7F 22 31" / "62 ED 03 59B"), for the status line. */
    private static final java.util.Map<String,String> PROBED=new java.util.LinkedHashMap<String,String>();
    /** A positive reply that is not the answer to our request in flight: if it answers one of our requests, use it; else
     *  log the first reply of each kind (ECU + first three bytes) once, up to 40 kinds, so a record shows who else asks. */
    private void passive(int ecu,byte[] r){
        ObdSchedule s=current;Sink k=sink;
        if(r==null||r.length<2||diagBusy)return;   // our own trouble-code read's replies: not another tester (a read used to start a 30 s listen-only spell)
        ObdSchedule.Poll p=s==null?null:s.match(ecu,r);boolean own=late(ecu,r);
        if(!own&&(p==null||p.key!=Telemetry.DID_E001))ObdSchedule.otherTesterAt=SystemClock.elapsedRealtime();   // not the N Mode feeder's oil ask
        if((r[0]&255)==0x7f)return;
        // The stock N Mode app's feeder asks E001 (oil) itself when it hears no one else ask it: its replies are not a tester
        // holding the engine, so they do not count towards listening (a DAG3 asks other blocks too).
        if(!own&&(p==null||p.key!=Telemetry.DID_E001))noteForeign(ecu);
        keepRaw(ecu,r);keepTcu(ecu,r);
        if(p!=null&&k!=null){byte[] d=new byte[r.length-p.req.length];System.arraycopy(r,p.req.length,d,0,d.length);k.value(p.key,d);passive++;return;}
        StringBuilder head=new StringBuilder(String.format("%02X",ecu));for(int i=0;i<Math.min(3,r.length);i++)head.append(String.format(" %02X",r[i]&255));
        synchronized(OTHER){if(OTHER.size()>=40||!OTHER.add(head.toString()+" "+r.length+"B"))return;}
        StringBuilder b=new StringBuilder();for(byte x:r)b.append(String.format("%02X ",x&255));
        android.util.Log.i("VehicleDash","OBD other ecu "+String.format("%02X",ecu)+": "+b.toString().trim()+" ("+r.length+" B)");
    }

    public void start(final Sink sink,final Gate gate){
        final boolean only=ObdOnly.car();if(running||!only&&!"pd_kr".equals(CarModel.product(android.os.Build.PRODUCT)))return;
        running=true;
        thread=new Thread(new Runnable(){public void run(){if(only)loopOnly(sink,gate);else loop(sink,gate);}},"n-obd-poll");
        thread.setDaemon(true);thread.start();
    }
    public void stop(){running=false;Thread t=thread;if(t!=null)t.interrupt();}

    private void loop(Sink sink,Gate gate){
        // The service may not be up yet (a floating window from boot), or refuse the listener once: tried again every 30 s.
        // One miss used to end the polling for the drive: running stayed true, so start() did nothing more.
        IBinder svc=null;Binder listener=new Listener(),token=new Binder();
        while(running){
            try{svc=service(SERVICE);if(svc!=null)call(svc,1,listener,token);}
            catch(Throwable e){svc=null;}
            if(svc!=null)break;
            android.util.Log.i("VehicleDash","OBD service not ready, again in 30 s");nap(30000);
        }
        if(svc==null)return;   // stopped while waiting
        ObdSchedule sched=ObdSchedule.standard();current=sched;this.sink=sink;
        ObdSchedule.show(ObdSchedule.missing(null));   // 보이는 칸 먼저, whoever shows them: the floating window at boot has no screen change to say so (owner 12-23)
        try{
            while(running){
                if(diagBusy||gate==null||!gate.open()||held()){nap(500);continue;}
                if(probeNow){probeNow=false;probe(svc);continue;}
                sched.diesel=VehicleDash.profileNow().fuel==VehicleProfile.Fuel.DIESEL;
                long now=SystemClock.elapsedRealtime();
                float rpm=VehicleDash.now(0),ped=VehicleDash.now(9);
                if(ped>=BURST_PEDAL||rpm>=BURST_RPM)burstUntil=now+BURST_HOLD;
                if(now<burstUntil&&now>=nextBurst&&burstLines<BURST_MAX&&!listening(now)){burst(svc);long end=SystemClock.elapsedRealtime();nextBurst=end+Math.max(BURST_EVERY,2*(end-now));continue;}   // from its end, and two thirds of the time to the schedule: one burst takes longer than BURST_EVERY, so counted from its start the next was always due and nothing scheduled (clutch, oil, catalyst) was asked while driving hard
                ObdSchedule.Poll p=sched.next(now);
                if(p==null){long w=sched.untilNext(now);nap(w<0?1000:Math.min(w,500));continue;}
                boolean beside=p.ecu==EMS&&listening(now);   // another tester on the engine: ask it too, unless it leaves us no answer
                if(beside){p=sched.shared(p,now);if(p==null)continue;sharedSent++;}
                long sentAt=SystemClock.elapsedRealtime();
                byte[] r=askRaw(svc,p.ecu,p.req,p.req[0]==0x01?REPLY_MS:SLOW_REPLY_MS);
                long deadAt=ObdSchedule.deadAt;if(r!=null&&deadAt!=0){android.util.Log.i("VehicleDash","OBD replies back after "+(SystemClock.elapsedRealtime()-deadAt)/1000+" s");ObdSchedule.deadAt=0;}
                if(beside&&r!=null)sharedHeard++;
                if(sched.silent(r!=null||listening(now))){   // nothing heard for a while, another tester's replies included: register again
                    if(ObdSchedule.deadAt==0)ObdSchedule.deadAt=sentAt;
                    try{call(svc,2,listener,token);}catch(Throwable e){}
                    IBinder again=null;try{again=service(SERVICE);if(again!=null)call(again,1,listener,token);}catch(Throwable e){again=null;}
                    if(again!=null)svc=again;
                    android.util.Log.i("VehicleDash","OBD "+ObdSchedule.SILENT_MAX+" requests unanswered: listener registered again"+(again!=null?"":" (service missing, kept the old one)")+", acc "+ACC.acc());}
                boolean ok=positive(r,p.req);
                if(p.dropAfter()>0&&p.ecu==EMS)dpfLog(p,r,ok);   // the diesel-only PIDs
                if(!ok){StringBuilder x=new StringBuilder();if(r!=null)for(int i=0;i<Math.min(3,r.length);i++)x.append(i==0?"":" ").append(String.format("%02X",r[i]&255));p.bad=r==null?"none":x.toString();}
                sched.done(p,sentAt,SystemClock.elapsedRealtime(),ok,ObdSchedule.refusedNrc(r,p.req));
                if(ok){keepTcu(p.ecu,r);byte[] d=new byte[r.length-p.req.length];System.arraycopy(r,p.req.length,d,0,d.length);sink.value(p.key,d);}
                nap(ObdSchedule.gapAfter(r==null?0:r.length));
            }
        }finally{try{call(svc,2,listener,token);}catch(Throwable e){}}
    }
    /** OBD로 읽기 (ObdOnly): nothing at all, not even a listener, until its switch is on. Then the same as loop: one request, its reply, the
     *  pause, behind the same gate; no probe and no burst (those are the PD's own requests). */
    private void loopOnly(Sink sink,Gate gate){
        IBinder svc=null;Binder listener=new Listener(),token=new Binder();long lineAt=0;this.sink=sink;
        try{
            while(running){
                if(!ObdOnly.on){if(svc!=null){try{call(svc,2,listener,token);}catch(Throwable e){}svc=null;current=null;ObdSchedule.deadAt=0;}nap(1000);continue;}
                if(svc==null){try{svc=service(SERVICE);if(svc!=null)call(svc,1,listener,token);}catch(Throwable e){svc=null;}
                    if(svc==null){android.util.Log.i("VehicleDash","OBD service not ready, again in 30 s");nap(30000);continue;}}
                if(diagBusy||ObdOnly.dark||gate==null||!gate.open()||held()||ACC.acc()!=0){if(ACC.acc()!=0){ObdOnly.now=null;ObdOnly.heard=false;}nap(500);continue;}   // ACC not said is not on
                ObdOnly.Run r=ObdOnly.now;if(r==null||r.since!=ACC.on()){ObdOnly.heard=false;ObdOnly.now=r=new ObdOnly.Run(ACC.on());ObdSchedule.deadAt=0;}
                current=r.live;long now=SystemClock.elapsedRealtime();
                if(now-lineAt>=60000){lineAt=now;android.util.Log.i("VehicleDash","OBD only "+r.line(now));}
                ObdSchedule.Poll p=r.next(now);
                if(p==null){long w=r.untilNext(now);nap(w<0?1000:Math.max(1,Math.min(w,500)));continue;}
                boolean beside=listening(now);if(beside&&r.live!=null){p=r.live.shared(p,now);if(p==null)continue;}
                long sentAt=SystemClock.elapsedRealtime();byte[] a=askRaw(svc,p.ecu,p.req,ObdOnly.REPLY_MS);
                if(!ObdOnly.on||ObdOnly.now!=r)continue;   // turned off (or on again) meanwhile
                r.done(p,sentAt,SystemClock.elapsedRealtime(),a,beside);current=r.live;
                if(r.live!=null&&a!=null)ObdSchedule.deadAt=0;else if(r.live==null&&a==null&&ObdSchedule.deadAt==0)ObdSchedule.deadAt=sentAt;
                if(r.live!=null&&positive(a,p.req)&&p.key%0x20!=0){byte[] d=new byte[a.length-p.req.length];System.arraycopy(a,p.req.length,d,0,d.length);sink.value(p.key,d);}
                nap(ObdSchedule.gapAfter(a==null?0:a.length));
            }
        }finally{if(svc!=null)try{call(svc,2,listener,token);}catch(Throwable e){}}
    }
    /** Raw DPF replies (and the drop) into the log, so a diesel owner's diagnostics record shows what the ECU sends. */
    /** The latest TCU 22 01A5 / 01A6 / 01A7 / 01A9 reply in full hex ("01A7" -> 110 hex digits), ours or another tester's: every
     *  status line carries them so a record taken beside a scanner shows the whole blocks (DCT clutch life, not found yet). */
    private static final java.util.Map<String,String> TCU_RAW=new java.util.TreeMap<String,String>();
    static void keepTcu(int ecu,byte[] r){
        if(ecu!=TCU||r==null||r.length<4||(r[0]&255)!=0x62||(r[1]&255)!=0x01)return;int did=r[2]&255;if(did<0xA5||did>0xA9)return;
        StringBuilder b=new StringBuilder(2*r.length);ObdSchedule.hex(b,r,3,false);
        synchronized(TCU_RAW){TCU_RAW.put(String.format("01%02X",did),b.toString());}
    }
    static String tcuRaw(String did){synchronized(TCU_RAW){return TCU_RAW.get(did);}}
    private void dpfLog(ObdSchedule.Poll p,byte[] r,boolean ok){
        long now=SystemClock.elapsedRealtime();int k=p.key&255;
        if(ok&&now-dpfLogged[k]<10000)return;
        if(!ok&&p.misses()!=p.dropAfter()-1)return;   // log only the miss that drops it, with its 7F code if any
        dpfLogged[k]=now;StringBuilder b=new StringBuilder();
        if(r!=null)ObdSchedule.hex(b,r,0,true);
        android.util.Log.i("VehicleDash","OBD "+String.format("%02X",p.key)+(ok?": "+b.toString().trim():": "+(r==null?"no reply":b.toString().trim())+" "+p.dropAfter()+"x, dropped"));
    }
    static boolean positive(byte[] r,byte[] req){return ObdSchedule.positive(r,req);}
    /** The probe into the log: the whole reply in hex, a negative response code, or no reply. */
    private void probe(IBinder svc){
        for(int[] p:PROBE){
            if(!running||diagBusy)return;
            if(p[0]==EMS&&listening(SystemClock.elapsedRealtime()))continue;   // the engine is another tester's for now: keep the last answer
            byte[] req=new byte[p.length-1];for(int i=1;i<p.length;i++)req[i-1]=(byte)p[i];
            byte[] r=askRaw(svc,p[0],req,1200);keepRaw(p[0],r);keepTcu(p[0],r);
            StringBuilder b=new StringBuilder();
            if(r!=null)ObdSchedule.hex(b,r,0,true);
            StringBuilder q=new StringBuilder();for(int i=1;i<p.length;i++)q.append(String.format(i==2?" %02X":"%02X",p[i]));
            String what=String.format("ecu %02X ",p[0])+q+": "+(r==null?"no reply":b.toString().trim()+" ("+r.length+" B)");
            android.util.Log.i("VehicleDash","OBD probe "+what);
            StringBuilder k=new StringBuilder(String.format("%02X ",p[0]));for(int i=1;i<p.length;i++)k.append(String.format("%02X",p[i]));
            StringBuilder v=new StringBuilder();if(r==null)v.append("none");else{for(int i=0;i<Math.min(3,r.length);i++)v.append(i==0?"":" ").append(String.format("%02X",r[i]&255));if(r[0]!=0x7f)v.append(' ').append(r.length).append('B');}
            synchronized(PROBED){PROBED.put(k.toString(),v.toString());}
            nap(ObdSchedule.gapAfter(r==null?0:r.length));   // the probe keeps to the same budget (its replies run to 104 B)
        }
    }
    private void burst(IBinder svc){
        int n=burstStep++%10==0?3:2;
        for(int i=0;i<n&&running&&!diagBusy;i++){
            byte[] r=askRaw(svc,EMS,BURST[i],SLOW_REPLY_MS);
            StringBuilder b=new StringBuilder();if(r!=null)ObdSchedule.hex(b,r,0,true);
            android.util.Log.i("VehicleDash",String.format("OBD burst rpm %.0f ped %.0f boost %.2f 22 %02X%02X: ",
                VehicleDash.now(0),VehicleDash.now(9),VehicleDash.now(Telemetry.BOOST),BURST[i][1]&255,BURST[i][2])+(r==null?"no reply":b.toString().trim()));
            burstLines++;
            nap(ObdSchedule.gapAfter(r==null?0:r.length));
        }
    }
    private void nap(long ms){try{Thread.sleep(ms);}catch(InterruptedException e){}}

    /** One request; the positive reply, the negative one (7F sid code), or null on a timeout or while the gate is shut (held). */
    private byte[] askRaw(IBinder svc,int ecu,byte[] req,long waitMs){
        if(held())return null;
        long on=ACC.on(),at=SystemClock.elapsedRealtime();byte[] r=send(svc,ecu,req,waitMs);
        if(on!=told){told=on;boolean boot=on==ObdSchedule.AccHold.BOOT_ON_MS;   // whether the micom passes us replies this time: decided by the first request after ACC on
            StringBuilder q=new StringBuilder();for(int i=1;i<req.length;i++)q.append(String.format("%02X",req[i]&255));
            android.util.Log.i("VehicleDash",String.format(java.util.Locale.US,"OBD first ask %.1f s after %s: %s %s",(boot?at:at-on)/1000f,boot?"boot":"acc on",q,r==null?"none":"answered"));}
        return r;
    }
    private static long told=-1;   // the ACC on (AccHold.on) whose first request is in the log
    private byte[] send(IBinder svc,int ecu,byte[] req,long waitMs){
        int sid=req[0]&255;
        synchronized(lock){replies.clear();expectEcu=ecu;}
        asking=true;
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(SIFACE);
            in.writeByte((byte)0xc7);in.writeByte((byte)0x40);in.writeByte((byte)0x80);
            in.writeByte((byte)0x40);in.writeByte((byte)(0x80|ecu));
            in.writeByteArray(req);
            svc.transact(3,in,out,0);out.readException();
        }catch(Throwable e){asking=false;return null;}
        finally{in.recycle();out.recycle();}
        long end=SystemClock.elapsedRealtime()+waitMs;List<byte[]> heard=new ArrayList<byte[]>();
        synchronized(lock){
            try{
                while(true){
                    while(!replies.isEmpty()){
                        byte[] a=replies.remove(0);
                        if(positive(a,req))return a;
                        // a positive reply to another request (a dongle's, on the same ECU): use it, keep waiting for ours
                        if(a.length>=1&&(a[0]&255)==sid+0x40){passive(ecu,a);continue;}
                        heard.add(a);   // a refusal may be another tester's (a HUD's): keep waiting for ours, ObdSchedule.pick
                    }
                    long left=end-SystemClock.elapsedRealtime();
                    if(left<=0){byte[] got=ObdSchedule.pick(heard,req);if(got==null){lateEcu=ecu;lateReq=req;lateUntil=SystemClock.elapsedRealtime()+LATE_MS;}return got;}
                    lock.wait(left);
                }
            }catch(InterruptedException e){return ObdSchedule.pick(heard,req);}
            finally{expectEcu=-1;asking=false;}
        }
    }

    private final class Listener extends Binder {
        @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags) throws android.os.RemoteException {
            if(code==INTERFACE_TRANSACTION){reply.writeString(LIFACE);return true;}
            if(code<1||code>3)return super.onTransact(code,data,reply,flags);
            data.enforceInterface(LIFACE);
            if(code==3){
                int rcv=data.readByte()&255;data.readByte();int fl=data.readByte()&255;
                byte[] d=data.createByteArray();
                if(rcv==0xc7&&(fl&0x80)==0x80&&(fl&0x7f)==0x2f&&d!=null){   // the micom took us for an outside tester (ObdSchedule.AccHold): only logged, nothing brings the replies back
                    StringBuilder x=new StringBuilder();for(byte b:d)x.append(String.format("%02X",b&255));
                    android.util.Log.i("VehicleDash","OBD micom status 2F: "+x+", acc "+ACC.acc()+(asking?", asking":""));}
                if(rcv==0xc7&&(fl&0x80)!=0&&d!=null){int k=fl&0x7f;boolean mine,asking;
                    synchronized(lock){mine=k==expectEcu;asking=expectEcu>=0;if(mine){replies.add(d);lock.notifyAll();}}
                    if(!mine){if(asking)synchronized(STRAY){STRAY[k]++;StringBuilder x=new StringBuilder();
                            for(int i=0;i<Math.min(3,d.length);i++)x.append(i==0?"":" ").append(String.format("%02X",d[i]&255));strayHead[k]=x.toString();}
                        passive(k,d);}}   // another ECU's reply, or one while we ask nothing: another tester's
            }
            if(reply!=null)reply.writeNoException();
            return true;
        }
    }
    private static void call(IBinder svc,int code,IBinder listener,IBinder token) throws Exception {
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(SIFACE);
            in.writeStrongBinder(listener);in.writeStrongBinder(token);
            svc.transact(code,in,out,0);out.readException();
        }finally{in.recycle();out.recycle();}
    }
}
