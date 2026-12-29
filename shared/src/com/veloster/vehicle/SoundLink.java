package com.veloster.vehicle;

import android.content.Context;
import android.os.SystemClock;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * 엔진 사운드 in its own process (hidden engine_sound_process 1, owner 12-22 "별도 프로세스 지금 만들어"): the app keeps the
 * settings and the car values, the :sound process (SoundService) runs EngineSound's audio thread unchanged. Why: Dalvik's
 * GC_FOR_ALLOC stops every Java thread of a process (this app: 41..549 ms seen), and that is what made the ring late (the
 * '탁', 12-22 report engine_glitch). A small process with little to allocate has short pauses. After de22ev-ves, whose vesd
 * runs without UI (android/src/ves/android/Vesd.java:24-30); here the app still reads hscan (one reader, SimCar and the
 * hscan cut test reach the sound too) and sends what the sound needs over one abstract local socket, the app's own uid only.
 * <p>Records (DataOutputStream, big-endian), app to :sound: 'V' the values of SIGS and the profile (every VALUES_MS), 'S' the
 * settings (every SETTINGS_MS), 'P' route and restart count (on change), 'B' a beep's PCM, 'b' a tape sound's, 'C' stop that one. :sound to app: 'T' its state
 * (every STATE_MS). The app's UI thread never touches the socket: one "sound-link" thread writes and reads, so a stuck
 * :sound can block only it.
 */
final class SoundLink {
    static final String NAME="com.veloster.dashboard.sound";
    static final String SERVICE="com.veloster.dashboard.SoundService";
    /** The signals EngineSound.run reads (rpm, pedal, boost, selector, gear, speed; 런치 소리: brake, parking brake). */
    static final int[] SIGS={0,9,Telemetry.BOOST,Telemetry.GEAR_SELECTOR,8,7,Telemetry.BRAKE_SWITCH,Telemetry.PARK_BRAKE};
    static final long VALUES_MS=25,SETTINGS_MS=250,STATE_MS=100;
    /** :sound closes its output when no 'V' came for this long (the app hung). The synth fades long before: EngineSound plays
     *  rpm older than 1 s as engine off, as for hscan, so until then the track only plays silence. 10 s, not 3: the car's
     *  longest app pause seen is 549 ms, but on the 4.2 emulator under TEST gc the app stopped over 3 s twice and a 3 s
     *  limit closed and reopened the track (a reopen is a new output start, a candidate for the click); a dead app ends
     *  the link at once anyway (the socket closes), this is only for an app alive but stuck. */
    static final long STALL_MS=10000;
    /** The app keeps the link this long after the sound went off (a settings change restarts it at once), then closes it;
     *  :sound exits EXIT_MS after its last connection. */
    static final long LINGER_MS=5000,EXIT_MS=15000;
    /** 3 failures (the process died, never answered) in FAIL_WINDOW_MS: in the app again for this run, logged. */
    static final int FAIL_MAX=3;static final long FAIL_WINDOW_MS=120000;
    static volatile boolean failed;
    static final int STATE_LEN=1+4+4+1+1+8;

    // ---- the app's side

    /** Opens the :sound process's socket; null when it does not answer (Client counts a failure). */
    interface Dialer{Pipe dial();}
    /** Host tests only: an in-JVM :sound instead of the service and the socket. */
    static volatile Dialer dialer;
    static final class Pipe{final InputStream in;final OutputStream out;final java.io.Closeable c;
        Pipe(InputStream i,OutputStream o,java.io.Closeable c){in=i;out=o;this.c=c;}}

    static final class Client implements Runnable {
        private final EngineSound s;private final Dialer dial;
        volatile int want=-1,gen;private volatile boolean quit;private volatile Thread thread;
        private volatile int route=-1;private volatile long stateAt;
        private final java.util.concurrent.atomic.AtomicReference<Object[]> beep=new java.util.concurrent.atomic.AtomicReference<Object[]>();
        private final long[] fails=new long[FAIL_MAX];private int nFails;
        Client(final Context c,EngineSound s){this(s,new Dialer(){public Pipe dial(){Dialer d=dialer;return d!=null?d.dial():androidDial(c);}});}
        Client(EngineSound s,Dialer d){this.s=s;dial=d;}
        /** play(r) in process mode: r -1 also counts a restart, so play(-1) then play(r) restarts :sound's thread as here. */
        synchronized void want(int r){if(r<0)gen++;want=r;quit=false;
            if(r>=0&&!live()){thread=new Thread(this,"sound-link");thread.start();}}
        /** Back to playing here: :sound goes quiet, then the link ends (play() waits for that). */
        void quit(){quit=true;}
        boolean live(){Thread t=thread;return t!=null&&t.isAlive();}
        /** :sound's route, -1 while its state is old (it is dying, or not up yet). */
        int route(){return SystemClock.uptimeMillis()-stateAt<1000?route:-1;}
        void beep(short[] pcm,float g){beep.set(new Object[]{pcm,g});}
        // a tape sound (three parts) waits only in an empty place, as in EngineSound.mixTape; :sound itself decides again
        private volatile boolean cut;
        boolean tape(short[] pcm,float g){Object[] b=beep.get();return (b==null||b.length==3)&&beep.compareAndSet(b,new Object[]{pcm,g,Boolean.TRUE});}
        void cutTape(){Object[] b=beep.get();if(b!=null&&b.length==3)beep.compareAndSet(b,null);cut=true;}

        public void run(){
            Pipe p=null;DataOutputStream out=null;DataInputStream in=null;
            int sentRoute=Integer.MIN_VALUE,sentGen=-1;long lastS=0,offAt=-1,quietAt=-1;
            try{
                while(true){
                    long up=SystemClock.uptimeMillis();int w=want,g=gen;
                    boolean off=quit||w<0;
                    if(!off)offAt=-1;else if(offAt<0)offAt=up;
                    if(p==null){
                        if(off)break;
                        p=dial.dial();
                        if(p==null){if(fail("no answer"))break;continue;}
                        out=new DataOutputStream(new BufferedOutputStream(p.out,4096));in=new DataInputStream(new BufferedInputStream(p.in,256));
                        sentRoute=Integer.MIN_VALUE;lastS=0;android.util.Log.i("VehicleDash","Engine sound: linked to the :sound process");}
                    try{
                        if(up-lastS>=SETTINGS_MS||sentRoute==Integer.MIN_VALUE){settings(out,s);lastS=up;}
                        values(out,s.data);
                        int r=off?-1:w;
                        if(r!=sentRoute||g!=sentGen){out.writeByte('P');out.writeInt(r);out.writeInt(g);sentRoute=r;sentGen=g;}
                        if(cut){cut=false;out.writeByte('C');}
                        Object[] b=beep.getAndSet(null);
                        if(b!=null){short[] pcm=(short[])b[0];out.writeByte(b.length==3?'b':'B');out.writeFloat((Float)b[1]);out.writeInt(pcm.length);for(short v:pcm)out.writeShort(v);}
                        out.flush();
                        while(in.available()>=STATE_LEN)state(in);
                        if(off){   // :sound off first (its state says route -1), then close: quit waits for that, at most 1 s
                            if(route==-1&&stateAt>=offAt){if(quietAt<0)quietAt=up;}else quietAt=-1;
                            if(quit&&(quietAt>=0||up-offAt>=1000)||up-offAt>=LINGER_MS)break;}
                        SystemClock.sleep(VALUES_MS);
                    }catch(IOException e){   // :sound died (or was killed): again, a few times
                        android.util.Log.w("VehicleDash","Engine sound: the :sound process went away: "+e);
                        close(p);p=null;route=-1;
                        if(off||fail("gone"))break;}
                }
            }finally{
                close(p);route=-1;
                synchronized(this){if(thread==Thread.currentThread())thread=null;}
                EngineSound.pathType=-1;EngineSound.onMusic=false;EngineSynth.voiced=false;EngineSound.revActive=false;
                android.util.Log.i("VehicleDash","Engine sound: link to :sound closed"+(failed?" (failed, in the app from now)":""));
            }
        }
        /** True when the link gives up: FAIL_MAX in FAIL_WINDOW_MS (then the app plays it itself, SoundLink.failed). */
        private boolean fail(String why){
            long up=SystemClock.uptimeMillis();fails[nFails++%FAIL_MAX]=up;
            int recent=0;for(long f:fails)if(f>0&&up-f<FAIL_WINDOW_MS)recent++;
            android.util.Log.w("VehicleDash","Engine sound: :sound "+why+" ("+recent+"/"+FAIL_MAX+")");
            if(recent<FAIL_MAX){SystemClock.sleep(300);return false;}
            failed=true;return true;
        }
        private void state(DataInputStream in)throws IOException{
            if(in.readByte()!='T')throw new IOException("bad state record");
            int r=in.readInt(),pt=in.readInt();boolean voiced=in.readBoolean(),rev=in.readBoolean();long flame=in.readLong();EngineSound.onMusic=in.readBoolean();
            route=r;EngineSound.pathType=pt;EngineSynth.voiced=voiced;EngineSound.revActive=rev;
            if(flame!=EngineSynth.flameAt)EngineSynth.flameAt=flame;stateAt=SystemClock.uptimeMillis();
        }
    }
    static void close(Pipe p){if(p!=null)try{p.c.close();}catch(IOException ignored){/* gone */}}

    /** bindService (the process, if it is not up), then the socket, retried for 4 s while the process starts. Bound, not
     *  started: Android 4.2 puts a started service's process in the cpu cgroup bg_non_interactive (seen on the V141
     *  emulator 12-22, oom_adj 5: few % of the CPU when it is busy, twice the ring lates), a bound one in its client's
     *  group (BIND_IMPORTANT: and its priority), so :sound gets the CPU the app has. Closing the pipe unbinds. */
    static Pipe androidDial(final Context c){
        final android.content.ServiceConnection conn=new android.content.ServiceConnection(){
            public void onServiceConnected(android.content.ComponentName n,android.os.IBinder b){}
            public void onServiceDisconnected(android.content.ComponentName n){}};
        try{if(!c.bindService(new android.content.Intent().setClassName(c.getPackageName(),SERVICE),conn,Context.BIND_AUTO_CREATE|Context.BIND_IMPORTANT))throw new RuntimeException("bindService false");}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","Engine sound: no :sound service",e);return null;}
        long until=SystemClock.uptimeMillis()+4000;
        while(SystemClock.uptimeMillis()<until){
            final android.net.LocalSocket so=new android.net.LocalSocket();
            try{so.connect(new android.net.LocalSocketAddress(NAME));
                return new Pipe(so.getInputStream(),so.getOutputStream(),new java.io.Closeable(){public void close()throws IOException{
                    try{c.unbindService(conn);}catch(RuntimeException ignored){/* gone with the app */}so.close();}});}
            catch(IOException e){try{so.close();}catch(IOException ignored){/* never opened */}SystemClock.sleep(100);}
        }
        try{c.unbindService(conn);}catch(RuntimeException ignored){/* gone with the app */}
        return null;
    }

    static void values(DataOutputStream out,Telemetry data)throws IOException{
        long now=SystemClock.elapsedRealtime();out.writeByte('V');out.writeLong(now);
        for(int k:SIGS){Telemetry.Sample x=data.sample(k,now);out.writeFloat(x.value);out.writeBoolean(x.valid);out.writeInt((int)Math.min(Integer.MAX_VALUE,x.age(now)));}
        VehicleProfile p=data.profile();out.writeByte(p.fuel.ordinal());out.writeByte(p.trans.ordinal());out.writeFloat(p.redline);out.writeBoolean(RevPreview.held);
    }
    static void settings(DataOutputStream out,EngineSound s)throws IOException{
        out.writeByte('S');
        out.writeBoolean(EngineSound.fast);out.writeInt(EngineSound.yieldMode);out.writeInt(EngineSound.boostLevel);out.writeInt(EngineSound.place);
        out.writeInt(EngineSound.ringLead);out.writeInt(EngineSound.ringFade);out.writeBoolean(EngineSound.leadAuto);out.writeInt(EngineSound.stage);
        out.writeDouble(EngineSound.bass);out.writeDouble(EngineSound.toneCut);out.writeDouble(EngineSound.smooth);out.writeBoolean(EngineSound.ring44);out.writeBoolean(EngineSound.loud);out.writeBoolean(EngineSound.lateOld);out.writeBoolean(EngineSound.launch);
        out.writeFloat(s.volume);out.writeInt(s.voiceEngine);out.writeInt(s.voiceExhaust);
        out.writeDouble(s.popRate);out.writeDouble(s.turboVol);out.writeDouble(s.bovVol);out.writeDouble(s.lead);out.writeDouble(s.engineMix);
        out.writeDouble(s.limiterVol);out.writeDouble(s.crackVol);out.writeDouble(s.bubbleVol);out.writeDouble(s.popLen);
        out.writeInt(EnginePackIn.gen);
        out.writeInt(EngineSound.synthRate);int[] v=s.synth;out.writeInt(v.length);for(int x:v)out.writeInt(x);
    }
    static void applySettings(DataInputStream in,EngineSound s)throws IOException{
        EngineSound.fast=in.readBoolean();EngineSound.yieldMode=in.readInt();EngineSound.boostLevel=in.readInt();EngineSound.place=in.readInt();
        EngineSound.ringLead=in.readInt();EngineSound.ringFade=in.readInt();EngineSound.leadAuto=in.readBoolean();EngineSound.stage=in.readInt();
        EngineSound.bass=in.readDouble();EngineSound.toneCut=in.readDouble();EngineSound.smooth=in.readDouble();EngineSound.ring44=in.readBoolean();EngineSound.loud=in.readBoolean();EngineSound.lateOld=in.readBoolean();EngineSound.launch=in.readBoolean();
        s.volume=in.readFloat();int e=in.readInt(),x=in.readInt();if(e!=s.voiceEngine||x!=s.voiceExhaust)s.voice(e,x);
        s.popRate=in.readDouble();s.turboVol=in.readDouble();s.bovVol=in.readDouble();s.lead=in.readDouble();s.engineMix=in.readDouble();
        s.limiterVol=in.readDouble();s.crackVol=in.readDouble();s.bubbleVol=in.readDouble();s.popLen=in.readDouble();
        EnginePackIn.gen=in.readInt();
        EngineSound.synthRate=in.readInt();int n=in.readInt();if(n!=SynthSet.ROWS.length)throw new IOException("settings "+n);
        int[] was=s.synth,v=was;for(int i=0;i<n;i++){int y=in.readInt();if(y!=v[i]){if(v==was)v=was.clone();v[i]=y;}}if(v!=was)s.synth=v;   // the same array while nothing changed: nothing allocated
    }

    // ---- the :sound process's side

    /** The app's values as EngineSound reads them: their age at sending plus the time since (elapsedRealtime is the
     *  system's clock, the same in both processes), invalid past Telemetry.FAST_STALE_MS as in the app. */
    static final class Fed implements EngineSound.Source {
        private final float[] v=new float[SIGS.length];private final boolean[] ok=new boolean[SIGS.length];private final int[] age=new int[SIGS.length];
        private long at=-1;private VehicleProfile prof=VehicleProfile.of(VehicleProfile.Fuel.PETROL,VehicleProfile.Trans.DCT);
        private final float[] rv=new float[SIGS.length];private final boolean[] rok=new boolean[SIGS.length];private final int[] rage=new int[SIGS.length];
        private static final VehicleProfile.Fuel[] FUELS=VehicleProfile.Fuel.values();private static final VehicleProfile.Trans[] TRANS=VehicleProfile.Trans.values();   // values() copies its array on every call
        /** One 'V' record (its type byte already read); the socket is read before the lock. Allocates nothing (the :sound GC). */
        void read(DataInputStream in)throws IOException{
            long sent=in.readLong();for(int k=0;k<SIGS.length;k++){rv[k]=in.readFloat();rok[k]=in.readBoolean();rage[k]=in.readInt();}
            int fuel=in.readByte(),trans=in.readByte();float red=in.readFloat();boolean held=in.readBoolean();
            VehicleProfile p=VehicleProfile.of(FUELS[fuel],TRANS[trans]);p.redline=red;
            RevPreview.held=held;
            synchronized(this){System.arraycopy(rv,0,v,0,v.length);System.arraycopy(rok,0,ok,0,ok.length);System.arraycopy(rage,0,age,0,age.length);prof=p;at=sent;}   // the app's time, not this one's: a value keeps its own time on every record (RpmProjection)
        }
        synchronized long at(){return at;}
        public synchronized void sample(int sig,long now,EngineSound.Val o){
            int k=-1;for(int i=0;i<SIGS.length;i++)if(SIGS[i]==sig)k=i;
            if(k<0||at<0){o.value=0;o.valid=false;o.ageMs=Long.MAX_VALUE;return;}
            long a=age[k]+Math.max(0,now-at);o.value=v[k];o.valid=ok[k]&&a<Telemetry.FAST_STALE_MS;o.ageMs=a;
        }
        public synchronized VehicleProfile profile(){return prof;}
    }

    /** One connection from the app, until it closes: the records into s, its state back every STATE_MS. Returns when the
     *  app goes (EOF, a broken socket); the sound is off then. */
    static void serve(final Pipe p,final EngineSound s,final Fed fed){
        final DataInputStream in=new DataInputStream(new BufferedInputStream(p.in,4096));
        final DataOutputStream out=new DataOutputStream(new BufferedOutputStream(p.out,64));
        final int[] want={-1};final boolean[] done={false};
        Thread back=new Thread(new Runnable(){public void run(){
            boolean stalled=false;
            try{
                while(!done[0]){
                    long up=SystemClock.elapsedRealtime(),at=fed.at();
                    boolean late=at>=0&&up-at>STALL_MS;
                    if(late!=stalled){stalled=late;android.util.Log.w("VehicleDash","Engine sound (:sound): "+(late?"no values from the app for "+STALL_MS+" ms, off":"values again"));}
                    synchronized(want){s.play(stalled||at<0?-1:want[0]);}   // no values yet: quiet until the first   // also retries a thread that ended by itself, as soundTick does in the app
                    int r=s.route();if(r<0&&s.sounding())r=-2;   // -2: off but still fading out (the app plays here only after -1)
                    out.writeByte('T');out.writeInt(r);out.writeInt(EngineSound.pathType);out.writeBoolean(EngineSynth.voiced);out.writeBoolean(EngineSound.revActive);out.writeLong(EngineSynth.flameAt);out.writeBoolean(EngineSound.onMusic);out.flush();
                    SystemClock.sleep(STATE_MS);
                }
            }catch(IOException e){/* the app went: the reader sees it too */}
        }},"sound-state");
        int lastGen=Integer.MIN_VALUE;
        try{
            back.start();
            while(true){
                int t=in.readByte();
                if(t=='V')fed.read(in);
                else if(t=='S')applySettings(in,s);
                else if(t=='P'){int r=in.readInt(),g=in.readInt();
                    synchronized(want){if(g!=lastGen){if(lastGen!=Integer.MIN_VALUE)s.play(-1);lastGen=g;}want[0]=r;if(r<0||fed.at()>=0)s.play(r);}}
                else if(t=='C')s.cutTape();
                else if(t=='B'||t=='b'){float g=in.readFloat();int n=in.readInt();if(n<0||n>EngineSynth.RATE*4)throw new IOException("beep "+n);
                    short[] pcm=new short[n];for(int i=0;i<n;i++)pcm[i]=in.readShort();if(t=='B')s.mixBeep(pcm,g);else s.mixTape(pcm,g);}
                else throw new IOException("bad record "+t);
            }
        }catch(IOException e){android.util.Log.i("VehicleDash","Engine sound (:sound): the app closed the link ("+e.getMessage()+")");}
        finally{done[0]=true;synchronized(want){want[0]=-1;s.play(-1);}close(p);try{back.join(1000);}catch(InterruptedException e){Thread.currentThread().interrupt();}}
    }

    private static Thread server;
    /** SoundService.onCreate: the socket (this uid only), one app connection at a time; the process ends EXIT_MS after the last. */
    static synchronized void startServer(final Context c){
        if(server!=null)return;
        server=new Thread(new Runnable(){public void run(){
            android.net.LocalServerSocket ss=null;
            for(int k=0;ss==null;k++){   // an old :sound still exiting holds the name for up to EXIT_MS: wait for it
                try{ss=new android.net.LocalServerSocket(NAME);}
                catch(IOException e){if(k>=40){android.util.Log.e("VehicleDash","Engine sound (:sound): no socket",e);System.exit(0);}SystemClock.sleep(500);}}
            final Fed fed=new Fed();final EngineSound s=new EngineSound(c.getApplicationContext(),fed);
            final long[] idleSince={SystemClock.uptimeMillis()};
            Thread exit=new Thread(new Runnable(){public void run(){
                while(true){SystemClock.sleep(1000);long i;synchronized(idleSince){i=idleSince[0];}
                    if(i>0&&SystemClock.uptimeMillis()-i>EXIT_MS){android.util.Log.i("VehicleDash","Engine sound (:sound): no app for "+EXIT_MS+" ms, exit");System.exit(0);}}
            }},"sound-exit");exit.setDaemon(true);exit.start();
            android.util.Log.i("VehicleDash","Engine sound (:sound): up, pid "+android.os.Process.myPid());
            while(true){
                android.net.LocalSocket so;
                try{so=ss.accept();}catch(IOException e){android.util.Log.e("VehicleDash","Engine sound (:sound): accept",e);SystemClock.sleep(500);continue;}
                try{if(so.getPeerCredentials().getUid()!=android.os.Process.myUid()){android.util.Log.w("VehicleDash","Engine sound (:sound): not our uid, closed");so.close();continue;}}
                catch(IOException e){try{so.close();}catch(IOException ignored){/* gone */}continue;}
                synchronized(idleSince){idleSince[0]=0;}
                try{serve(new Pipe(so.getInputStream(),so.getOutputStream(),so),s,fed);}
                catch(IOException e){close(new Pipe(null,null,so));}
                synchronized(idleSince){idleSince[0]=SystemClock.uptimeMillis();}
            }
        }},"sound-serve");
        server.start();
    }
}
