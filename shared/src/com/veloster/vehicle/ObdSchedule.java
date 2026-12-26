package com.veloster.vehicle;

/**
 * When ObdLive asks what: every live diagnostic request has its own period, set by how fast the value moves and
 * where it shows (engine load on a gauge and clutch temperature every second, DPF every 2 s, catalyst every 5 s,
 * ambient and fuel level every 30 s), and all of them share one budget so the request traffic stays a small
 * fraction of the bus: one request at a time, at least GAP_MS apart, a longer pause after a multi-frame reply, and
 * the table itself must fit in BUDGET requests a second (ObdScheduleTest). A late request is sent once, never
 * caught up in a burst. Pure Java so the host tests can run it; ObdLive does the talking.
 */
public final class ObdSchedule {
    /** At most this many requests a second, everything included: a ceiling with room for more values, ~0.3 % of a
     *  500 kbit/s bus even with multi-frame replies. The head unit's MICOM channel is the tighter limit (it also
     *  carries the OEM telematics and our trouble-code reads), so if the car lags, lower this first. */
    public static final int BUDGET=10;
    public static final long GAP_MS=1000/BUDGET;
    /** Pause after a reply: the gap, plus a little for each extra CAN frame a long (ISO-TP multi-frame) reply took. */
    public static long gapAfter(int replyBytes){return GAP_MS+(replyBytes<=7?0:(replyBytes-7+6)/7*15);}

    public static final class Poll {
        public final int ecu,key;public final byte[] req;public final long every;final int dropAfter;
        /** The period on a petrol engine, where this request only checks something a diesel needs (0B, the diesel boost scale)
         *  or tells little (00): asked less there, so the fast ones get the channel. Equal to `every` for the rest. */
        public final long petrolEvery;
        long due;int misses;
        /** Pulled ahead once (show): goes right after the FIRST_MS ones, then back to its period. */
        boolean soon;
        /** Permanent refusals in a row (refusedNrc), and the NRC once it counts as unsupported: not asked again this run. */
        int refused;public int unsupported;
        /** For the diagnostics line: requests sent, positive answers, the last bad reply ("none" = timeout, else its first bytes). */
        int sent,answered;public String bad="";
        /** key is what the sink gets (a mode 01 PID, or Telemetry.DID_*); dropAfter = misses in a row that stop it, 0 = never. */
        public Poll(int ecu,byte[] req,int key,long every,int dropAfter){this(ecu,req,key,every,dropAfter,every);}
        public Poll(int ecu,byte[] req,int key,long every,int dropAfter,long petrolEvery){this.ecu=ecu;this.req=req;this.key=key;this.every=every;this.dropAfter=dropAfter;this.petrolEvery=petrolEvery;}
        public boolean active(){return unsupported==0&&(dropAfter==0||misses<dropAfter);}
        /** A dropped request is always tried again: once a RETRY_MS, or three periods on if it has answered before (done()).
         *  A refusal (7F) is not proof the ECU lacks it: on the shared diagnostic channel another tester's reply is taken for
         *  ours (2026-11-27: the Pi's DID sweep dropped 01A4 / E001; the same morning's Bluelink remote start, boot mode
         *  SMS_MESSAGE, left E001 "0/3 7F 22 31 off" and 01A4 "1/4 7F off" for the whole drive while a probe got 62 E0 01).
         *  ponytail: an ECU that really lacks it (a petrol engine's DPF identifiers) costs one request a minute each. */
        public boolean retrying(){return unsupported==0&&!active();}
        public int dropAfter(){return dropAfter;}
        public int misses(){return misses;}
    }
    static final int EMS=0x27,TCU=0x26,BCM=0x30;   // MiComDefine TP_DEVICE_*
    /** The live table. Fast: what a gauge shows moving; slow: what drifts over minutes. */
    public static ObdSchedule standard(){
        return new ObdSchedule(
            pid(0x43,1000,0),                                                              // absolute load (gauges)
            new Poll(EMS,new byte[]{0x01,0x00},0x00,10000,0,60000),                         // supported PIDs: a diesel's tally (2026-12-05: once a minute on a petrol)
            pid(0x01,5000,0),                                                              // monitor status: A bit 7 = the engine warning lamp (MIL), the engine ECU's own word                                                             // supported PIDs: every OBD engine answers it, so its tally says whether the engine answers at all (a diesel's 43 / 3C / 2F may simply be unsupported)
            new Poll(TCU,new byte[]{0x22,0x01,(byte)0xA4},Telemetry.DID_CLUTCH,1000,3),    // 7DCT clutch temperatures (a launch heats them in seconds); a 6MT has no TCU
            pid(0x3c,5000,0),                                                              // catalyst temperature
            pid(0x7a,2000,3),pid(0x7c,2000,3),pid(0x8b,2000,3),                            // diesel DPF (pressure moves during a regeneration); a petrol engine drops them
            new Poll(EMS,new byte[]{0x22,(byte)0xED,0x03},Telemetry.DID_DPF,2000,3),
            new Poll(EMS,new byte[]{0x21,0x03},Telemetry.LID_DPF,2000,3),                   // the same block over KWP (exhaust temperature); whichever answers
            new Poll(EMS,new byte[]{0x22,(byte)0xE0,(byte)0xF1},Telemetry.DID_DPF2,5000,3),   // distance since regeneration; a DAG3 asks it, so it also arrives while we listen
            new Poll(EMS,new byte[]{0x22,(byte)0xED,0x1D},Telemetry.DID_SOOT,2000,3),         // soot load g (Kia Ceed 2018 in OBDb); a petrol drops it       // Hyundai diesel DPF block (the PD diesel ignores the standard PIDs); a petrol EMS says 7F 31
            new Poll(TCU,new byte[]{0x22,0x01,(byte)0xA7},Telemetry.DID_TCU_LIFE,30000,3),     // the old clutch life candidates: raw hex for the diagnostics record (a 6MT has no TCU)
            new Poll(TCU,new byte[]{0x22,0x01,(byte)0xA5},0x1A5,60000,3),new Poll(TCU,new byte[]{0x22,0x01,(byte)0xA6},0x1A6,300000,3),new Poll(TCU,new byte[]{0x22,0x01,(byte)0xA9},Telemetry.DID_TCU_F,300000,3),   // 01A9: the clutch life (2 B, stored); 01A5 / 01A6: their hex on the status line (ObdLive.keepTcu)
            new Poll(BCM,new byte[]{0x22,(byte)0xC0,0x0B},Telemetry.DID_TIRE,30000,3),         // tyre temperatures every 30 s (was 10 s; the sensors report every few tens of seconds, and STALE_MS is 60 s); an ECU that lacks it drops it
            new Poll(EMS,new byte[]{0x22,(byte)0xE0,0x01},Telemetry.DID_E001,5000,3),        // engine oil temperature (data byte 34), 51 B
            pid(0x46,30000,0),pid(0x2f,30000,0),                                           // ambient, fuel level
            new Poll(EMS,new byte[]{0x01,0x0b},0x0b,2000,3,10000));                         // (petrol: every 10 s, 2026-12-05)                                                             // intake manifold pressure: checks the diesel boost scale (VehicleDash logs it beside the hscan byte)
    }
    private static Poll pid(int pid,long every,int dropAfter){return new Poll(EMS,new byte[]{0x01,(byte)pid},pid,every,dropAfter);}
    private final Poll[] polls;
    public static final long RETRY_MS=60000,RETRY_MAX_MS=120000;
    /** One that has never answered rests RETRY_MS after its drop, then twice that, at most RETRY_MAX_MS (owner, 2026-12-06): a petrol
     *  car's six diesel requests (7A 7C 8B ED03 2103 ED1D, 12-05: 0/26 each) waited ~4.5 s of replies a minute. Not off for good:
     *  a HUD or DAG3 pulled out mid-drive gives the channel back, and the first answer brings it to its period at once. */
    static long restMs(Poll p){long w=RETRY_MS;for(int k=p.dropAfter;k<p.misses&&w<RETRY_MAX_MS;k++)w*=2;return Math.min(w,RETRY_MAX_MS);}
    /** The engine is a diesel (ObdLive sets it from the profile each turn): the petrol-only longer periods do not apply. */
    public volatile boolean diesel;
    /** A request's period on this engine. */
    public long period(Poll p){return p.key==Telemetry.DID_TCU_GEARS&&gearsWanted()?FIRST_MS:diesel?p.every:p.petrolEvery;}
    /** 22 01A5 (the gear each 7DCT shaft has engaged) right after each 01A4 answer, about every FIRST_MS, while a 대기 단 is on show (the 파워트레인 screen, the float's
     *  대기 단 / 클러치 슬립 cells: they call wantGears each frame), else its own 60 s (owner 12-11). One TCU request more a second
     *  only then, inside BUDGET. On a clock of its own (nanoTime, nobody sets it): compared with nothing else. */
    private static volatile long gearsUntil=Long.MIN_VALUE/2;
    public static void wantGears(){gearsUntil=System.nanoTime()/1000000+3000;}
    static boolean gearsWanted(){return System.nanoTime()/1000000<gearsUntil||phones.get()>0;}
    /** Phones showing a 대기 단 now (CarOutlet command "gears", owner 12-11): each says so when its page changes, and a phone
     *  whose link drops is let go (CarOutlet.stream). */
    private static final java.util.concurrent.atomic.AtomicInteger phones=new java.util.concurrent.atomic.AtomicInteger();
    static void phoneGears(boolean on){if(on)phones.incrementAndGet();else phones.decrementAndGet();}
    static int phonesShowing(){return phones.get();}
    /** At most this period: the values a gauge shows moving (load 43, the DCT clutch 01A4). Due together with slower ones they go
     *  first: one request at a time and each waits for its reply (~3 a second in the car, 2026-12-05), so taken by due time alone
     *  43 came every 1.3-2 s instead of 1 s. */
    static final long FIRST_MS=1000;
    public ObdSchedule(Poll... polls){this.polls=polls;}
    public Poll[] polls(){return polls;}
    /** The active request that has waited longest past its due time, or null when nothing is due yet. */
    public Poll next(long now){
        Poll best=null;int[] ks=shown;if(ks!=taken){taken=ks;soon(ks,now);}
        for(Poll p:polls){if(p.key==Telemetry.DID_TCU_GEARS&&p.active()&&p.due>now+FIRST_MS&&gearsWanted())p.due=now;   // on show now: not a minute away
            if((p.active()||p.retrying())&&p.due<=now&&(best==null||before(p,best)))best=p;}
        return best;
    }
    private boolean before(Poll a,Poll b){boolean fa=a.active()&&period(a)<=FIRST_MS,fb=b.active()&&period(b)<=FIRST_MS;return fa!=fb?fa:a.soon!=b.soon?a.soon:a.due<b.due;}
    /** 보이는 칸 먼저 (speed_data 12-20): a screen just came up (VehicleDash.showCluster, the app's first screen too) and these
     *  slow values on it read "—". Each is asked once right after the FIRST_MS ones, then keeps its own period: no request
     *  more, no period shorter. At a start every request is due at once and went in table order, so on a petrol the oil (E001)
     *  waited behind the diesel and TCU blocks (~10 s, ObdScheduleTest); now ~1-2 s. Resting / unsupported ones are not pulled. */
    private static volatile int[] shown;private int[] taken;
    public static void show(int[] keys){if(keys.length>0)shown=keys;}
    private void soon(int[] ks,long now){for(Poll p:polls)if(p.active()&&(diesel||!dieselOnly(p.key)))for(int k:ks)if(k==p.key){p.soon=true;p.due=Math.min(p.due,now);}}
    /** The slow values a screen shows, by the slot each fills: {request key, Telemetry slot, diesel only}. The fast ones (43, 01A4)
     *  are FIRST_MS anyway. */
    static final int[][] SHOWS={{Telemetry.DID_E001,1,0},{0x3c,Telemetry.CAT_TEMP,0},{0x46,Telemetry.AMBIENT,0},{0x2f,Telemetry.FUEL_LEVEL,0},
        {0x01,Telemetry.MIL,0},{Telemetry.DID_TIRE,Telemetry.TIRE_TEMP_FL,0},{0x7c,Telemetry.DPF_TEMP,1},{Telemetry.DID_DPF,Telemetry.DPF_TEMP,1},
        {Telemetry.LID_DPF,Telemetry.DPF_TEMP,1},{Telemetry.DID_SOOT,Telemetry.DPF_SOOT,1},{Telemetry.DID_DPF2,Telemetry.DPF_SINCE_KM,1},
        {0x7a,Telemetry.DPF_DP,1},{0x8b,Telemetry.DPF_TRIGGER,1}};
    private static boolean dieselOnly(int key){for(int[] r:SHOWS)if(r[0]==key)return r[2]!=0;return false;}
    /** The request keys of SHOWS whose slot reads "—" in q (null q: all): what show() pulls on a new screen. */
    public static int[] missing(Telemetry.Sample[] q){
        int n=0;int[] k=new int[SHOWS.length];
        for(int[] r:SHOWS)if(q==null||r[1]>=q.length||q[r[1]]==null||!q[r[1]].valid)k[n++]=r[0];
        return java.util.Arrays.copyOf(k,n);
    }
    /** Milliseconds until the next active request is due (0 when one is due, -1 when none is left). */
    public long untilNext(long now){
        long w=-1;for(Poll p:polls)if(p.active()||p.retrying()){long d=Math.max(0,p.due-now);w=w<0?d:Math.min(w,d);}
        return w;
    }
    /** After an answer (ok) or a miss: next due one period from now, so a late request does not burst. */
    /** A dropped request that has answered before is asked again after three of its periods (at least 3 s), not a minute:
     *  the ECU is there and was only busy. At a minute the 7DCT clutch temperatures went stale (60 s) and showed "-" after
     *  three missed replies in a row (an owner's record: 01A4 802/819, "none retry"). One that never answered (a 6MT has no
     *  TCU, a DAG3 holding the engine, another tester's refusal at a remote start) rests restMs: 60 s, then 2 min. */
    public void done(Poll p,long now,boolean ok){done(p,now,now,ok);}
    /** sent: when the request went out. A FIRST_MS request answered counts its period from there, the rest from the answer:
     *  counted from the answer, each period also took the reply and the request ahead of it (~0.3 s), so 43 came every 1.33 s
     *  (2026-12-05, the car and the host simulation alike). */
    public void done(Poll p,long sent,long now,boolean ok){done(p,sent,now,ok,0);}
    /** nrc: refusedNrc of the reply (0 for anything else). REFUSED_MAX permanent refusals in a row of a request that never
     *  answered, with no other tester heard, and it is unsupported for this run: not asked again until the app starts anew
     *  (another car, an ECU update). Owner, 2026-12-06: our petrol says 7F 22 31 to ED03 / ED1D and 7F 21 11 to 2103 whatever is
     *  plugged in. REFUSED_MAX = the three that drop it plus the first retry a minute on, so a foreign 7F at a remote start
     *  (11-27) has to last a minute too. Silence is never this: a HUD may be holding the channel (restMs). */
    static final int REFUSED_MAX=4;
    /** Oil, clutch and tyre temperatures (owner 12-23): never unsupported for a refusal, asked every 2 min (restMs) till they answer. A
     *  remote start refused them for minutes, and they stayed "—" for the whole drive. */
    private static boolean kept(int key){return key==Telemetry.DID_E001||key==Telemetry.DID_CLUTCH||key==Telemetry.DID_TIRE;}
    public void done(Poll p,long sent,long now,boolean ok,int nrc){
        p.refused=!ok&&nrc!=0&&p.answered==0&&!otherTester(now)?p.refused+1:0;
        if(p.refused>=REFUSED_MAX&&!kept(p.key))p.unsupported=nrc;
        if(p.ecu==EMS){if(ok){unheard=0;engineAnswers=true;}else if((p.answered>0||p.key==0x00||!engineAnswers)&&++unheard>=SHARED_MISSES)restUntil=now+SHARED_REST_MS;}
        p.misses=ok?0:p.misses+1;p.sent++;if(ok)p.answered++;
        if(ok&&p.key==Telemetry.DID_CLUTCH&&gearsWanted())for(Poll g:polls)if(g.key==Telemetry.DID_TCU_GEARS&&g.active())g.due=Math.min(g.due,now);   // 01A5 right after 01A4 (owner 12-11)
        p.soon=false;long e=period(p);if(ok&&e<=FIRST_MS&&sent<=now)now=Math.max(sent,now-e/2);p.due=now+(p.active()?(ok?e:missedEvery(p,e)):p.answered>0?Math.min(RETRY_MS,Math.max(3000,e*3)):restMs(p));}
    /** A slow value (fuel level, asked every 30 s) whose reply was missed is asked again in FAST_MS, not a period on: two
     *  misses at 30 s let it pass STALE_MS (60 s) and show "-" (owners of 1.6T and 1.4T petrol cars, 2026-11-12), and at start
     *  it would wait a period for a first value. Back to its period on an answer. One that has never answered gets FAST_TRIES
     *  quick tries, then its period: an engine without it (the diesel's 01 2F) is not asked every 5 s for the whole drive. */
    static final long SLOW_MS=30000,FAST_MS=5000;static final int FAST_TRIES=10;
    private static long missedEvery(Poll p,long every){return every>=SLOW_MS&&(p.answered>0||p.misses<=FAST_TRIES)?FAST_MS:every;}
    /** Requests in a row with no reply at all (not even a refusal) after which ObdLive takes the service again and registers its
     *  listener anew, and says so in the log (~15 requests is ~20 s; a car where one ECU never answers still hears the others, which
     *  resets the count). It mends a lost listener only: after a request too soon after ACC on (AccHold) nothing we do brings the
     *  replies back. */
    public static final int SILENT_MAX=15;private int silent;
    /** When (elapsedRealtime) the requests stopped being answered (SILENT_MAX in a row, ObdLive), 0 while they are: the header's '—' 이유
     *  "OBD 응답 없음" (CarEngine.why) until a reply comes again. */
    public static volatile long deadAt;
    /** After each request: whether anything came back. True once SILENT_MAX in a row heard nothing (then counted afresh). */
    public boolean silent(boolean heard){silent=heard?0:silent+1;if(silent<SILENT_MAX)return false;silent=0;return true;}
    /** 12초 문 (owner 12-23): nothing is asked while ACC is off, nor for WAIT_MS after it came on. Asked in the first seconds of ACC on, the
     *  micom takes us for an outside tester (its status packet on device 0x2F, "OBD micom status 2F" in the log) and passes us no
     *  reply at all until the head unit itself starts again: registering anew or starting the app again does nothing. Of 117 recorded
     *  starts every one asked within 6.6 s of ACC on ended so and none asked from 7.4 s on, short and long requests alike; the stock
     *  services wait about 9 s. Times are elapsedRealtime. Pure, host-tested; ObdLive.held is the gate. */
    public static final class AccHold {
        public static final long WAIT_MS=12000;
        /** ACC on, in a boot the ignition made: its broadcast came 18-34 s in (32 boots) and does not say since when; so too while no status
         *  is known (a dashboard opened at once, a bench unit). */
        public static final long BOOT_ON_MS=35000;
        private int acc=-1;private long on=BOOT_ON_MS;
        /** A stock ACC status (0 ACCON, 6 DELAYMODE, 7 PRESYSTEMOFF, 255 OFF) and since when. True if it changed. */
        public synchronized boolean acc(int st,long at){if(acc==st)return false;acc=st;if(st==0)on=at;return true;}
        /** wait: WAIT_MS, or the car's hidden obd_acc_wait. */
        public synchronized boolean hold(long now,long wait){return acc>0||now<on+wait;}
        public synchronized int acc(){return acc;}
        public synchronized long on(){return on;}
    }
    /** 남의 진단기 (owner 12-23): a tester heard on the engine (ObdLive.listening) is no reason to stop asking it: beside a HUD it answers us
     *  most of the time. Only SHARED_MISSES of our requests in a row unanswered (a DAG3 polls nonstop and the engine then answers none
     *  of ours) rest it for SHARED_REST_MS; then 01 00 alone, which every engine answers, says whether it is free. A request this
     *  engine never answered counts only while it has answered none (01 43 on a diesel says nothing). */
    static final int SHARED_MISSES=3;static final long SHARED_REST_MS=10000;
    private int unheard;private long restUntil;private boolean engineAnswers;
    /** What to send for p, an engine request that is due while a tester is heard: p, 01 00 after a rest, or null: resting, p is due
     *  again when that is over, no miss counted. */
    public Poll shared(Poll p,long now){
        if(unheard<SHARED_MISSES)return p;if(now<restUntil){p.due=restUntil;return null;}
        for(Poll q:polls)if(q.ecu==EMS&&q.key==0x00)return q;return p;}
    /** Every request's tally on one short line ("ED1D 0/3 7F 22 31 off, 43 40/40, ..."): the 5 s diagnostics line
     *  carries it, so a record whose log tail lost the early drop lines still shows how each request went. */
    /** The request a positive reply answers (its service + 0x40, then the same PID / identifier from ecu), or null. ObdLive
     *  uses it on replies another tester asked for: an OBD dongle on the same engine (a diesel PD, 2026-11-06) gets the
     *  answers while ours go unanswered, and the head unit hears them all. */
    public Poll match(int ecu,byte[] reply){
        for(Poll p:polls)if(p.ecu==ecu&&positive(reply,p.req))return p;
        return null;
    }
    /** A positive reply to req: its service + 0x40, then the same PID / data identifier. */
    public static boolean positive(byte[] r,byte[] req){
        if(r==null||r.length<=req.length||(r[0]&255)!=(req[0]&255)+0x40)return false;
        for(int i=1;i<req.length;i++)if(r[i]!=req[i])return false;
        return true;
    }
    /** What answers req among the replies heard from its ECU so far: the positive one, else the last refusal (7F sid,
     *  not 78 pending), else null. A refusal alone does not end the wait: on the shared diagnostic channel another tester's
     *  single-frame 7F (a HUD dongle or the Pi's DID sweep asking what the TCU lacks) arrives before our own multi-frame
     *  reply, and UDS 7F 22 31 carries no identifier to tell them apart (2026-11-27, our car: 01A4, which our TCU answers,
     *  went "19/35 7F 22 31" during the Pi sweep; a 7DCT owner: both DCT cards blank with an OBD HUD plugged in).
     *  ponytail: a real refusal now costs the whole reply window (1.2 s for mode 22), once a minute per refused request. */
    /** The NRC of a refusal that means this ECU lacks req (11 service / 12 sub-function not supported, 31 out of range), else 0.
     *  Busy (21), pending (78) and the rest are passing. */
    public static int refusedNrc(byte[] r,byte[] req){
        if(r==null||r.length<3||(r[0]&255)!=0x7f||(r[1]&255)!=(req[0]&255))return 0;
        int n=r[2]&255;return n==0x11||n==0x12||n==0x31?n:0;
    }
    public static byte[] pick(java.util.List<byte[]> heard,byte[] req){
        int sid=req[0]&255;byte[] refused=null;
        for(byte[] a:heard){if(positive(a,req))return a;
            if(a!=null&&a.length>=3&&(a[0]&255)==0x7f&&(a[1]&255)==sid&&(a[2]&255)!=0x78)refused=a;}
        return refused;
    }
    /** elapsedRealtime (ObdLive's clock, as every time here but gearsUntil): when a reply we did not ask for last came in (another tester on the diagnostic channel: a HUD, a DAG3, a scan tool):
     *  the DCT cards say so while they have no value. */
    public static volatile long otherTesterAt=Long.MIN_VALUE/2;
    public static boolean otherTester(long now){return now-otherTesterAt<30000;}
    /** now: the same clock as done(); a request resting between retries shows how long it still rests ("ED03 0/26 none retry 45s"). */
    public String summary(long now){
        StringBuilder b=new StringBuilder();
        for(Poll p:polls){if(b.length()>0)b.append(", ");
            hex(b,p.req,1,false);
            b.append(' ').append(p.answered).append('/').append(p.sent);
            if(p.answered<p.sent&&p.bad.length()>0)b.append(' ').append(p.bad);
            if(p.unsupported!=0)b.append(String.format(" unsupported %02X",p.unsupported));
            else if(!p.active())b.append(" retry ").append(Math.max(0,(p.due-now+999)/1000)).append('s');}
        return b.toString();
    }
    /** r's bytes from the from-th as two digits each, a space after each with gaps. String.format left about 480 B of garbage a byte. */
    static void hex(StringBuilder b,byte[] r,int from,boolean gaps){
        final String d="0123456789ABCDEF";
        for(int i=from;i<r.length;i++){b.append(d.charAt(r[i]>>4&15)).append(d.charAt(r[i]&15));if(gaps)b.append(' ');}
    }
    /** Requests a second if every entry stays active. */
    public double perSecond(){double s=0;for(Poll p:polls)s+=1000.0/period(p);return s;}
}
