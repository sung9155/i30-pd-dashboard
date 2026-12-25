package com.veloster.vehicle;

/** 카오디오's volume (from upstream 4c1937d4 VehicleVolume): the head unit's own AV volume, read while that screen shows and moved
 *  one step at a time by the owner's finger only. Nothing is sent at the start, on a deck change or on the way out, and no
 *  level is kept or put back. Every service call is on its own thread. Host-tested with a stand-in (VehicleVolumeTest). */
final class VehicleVolume implements Runnable {
    static final int MAX=45;   // MICOM VolumeMaxLevel of the music sources
    /** At most one step every GAP_MS (about 8 a second), however fast the knob is turned; a step not sent within KEEP_MS is dropped,
     *  so the volume stops with the finger. Knobs to tune in the car. */
    static final int GAP_MS=120,KEEP_MS=180;
    private static final int POLL_MS=300,CONFIRM_MS=60,RETRY_MS=1800;
    interface Port {
        void open()throws Exception;
        /** The music on now, or null: a call, guidance, a chime, our engine sound, or not known. */
        Reading read()throws Exception;
        void step(int direction)throws Exception;
        void close()throws Exception;
    }
    static final class Reading {
        final int stream,group,value;final boolean muted;
        Reading(int stream,int group,int value,boolean muted){this.stream=stream;this.group=group;this.value=value;this.muted=muted;}
        boolean matches(Reading o){return o!=null&&o.stream==stream&&o.group==group;}
        boolean permits(int d){return !muted&&(d==1&&value<MAX||d==-1&&value>0);}
    }
    private final Port port;
    private volatile Reading reading;
    private volatile boolean gone;
    private boolean visible,running;
    private int epoch,pending;
    private long expires;
    VehicleVolume(Port port){this.port=port;}
    /** The music's volume now, null when it is not music or not readable: a finger's gesture keeps the one it began on. */
    Reading reading(){return reading;}
    /** What the screen shows: -1 (VOL —) when unknown or muted. */
    int value(){Reading r=reading;return r==null||r.muted?-1:r.value;}
    /** The service is missing or failed at its last call: the screen has no knob then. */
    boolean gone(){return gone;}
    synchronized void show(boolean on){
        if(visible==on)return;
        visible=on;epoch++;reading=null;pending=0;
        if(on&&!running){running=true;Thread t=new Thread(this,"car-audio-volume");t.setDaemon(true);t.start();}
        notifyAll();
    }
    /** One step (+1 / -1) of a gesture that began on start. */
    synchronized void step(Reading start,int direction){
        if(!visible||start==null||!start.matches(reading)||!reading.permits(direction))return;
        pending=direction;expires=System.nanoTime()+KEEP_MS*1000000L;   // the newest one only, never a queue
        notifyAll();
    }
    private synchronized boolean current(int job){return visible&&epoch==job;}
    public void run(){
        for(;;){
            int job;
            synchronized(this){if(!visible){running=false;return;}job=epoch;}
            try{
                port.open();
                long confirm=0,sent=System.nanoTime()-GAP_MS*1000000L;
                while(current(job)){
                    int d=0;Reading start;long limit;
                    synchronized(this){start=reading;limit=expires;if(System.nanoTime()-sent>=GAP_MS*1000000L){d=pending;pending=0;}}
                    Reading now=port.read();   // read again just before a step: the sound may have changed since the finger moved
                    gone=false;
                    if(d!=0&&start!=null&&start.matches(now)&&now.permits(d)&&System.nanoTime()<limit&&current(job)){
                        port.step(d);sent=System.nanoTime();confirm=sent+400000000L;}   // never resent: the next reads show what it did
                    synchronized(this){
                        if(!current(job))break;
                        if(now==null||!now.matches(start)||now.muted)pending=0;
                        reading=now;
                        long t=System.nanoTime(),gap=(sent-t)/1000000+GAP_MS;
                        if(pending==0)wait(t<confirm?CONFIRM_MS:POLL_MS);else if(gap>0)wait(gap);
                    }
                }
            }catch(Exception|LinkageError e){
                synchronized(this){if(current(job)){if(!gone)android.util.Log.w("VehicleDash","Car audio volume: no service: "+e);gone=true;reading=null;pending=0;try{wait(RETRY_MS);}catch(InterruptedException x){/* looked at again above */}}}
            }finally{try{port.close();}catch(Exception|LinkageError e){/* gone with the service */}}
        }
    }
}
