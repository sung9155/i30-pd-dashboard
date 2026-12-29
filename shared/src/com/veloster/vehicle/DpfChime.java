package com.veloster.vehicle;

/**
 * DPF 재생 알림 (item 419): rings once when a diesel's regeneration begins and once when it ends (two low notes, up and
 * down, like a USB stick going in and out), so the driver does not switch the engine off in the middle. Off by default, 설정 → 알림음, only shown on a diesel. Judged from
 * Telemetry.DPF_REGEN alone, by the time of its samples (a value that stopped coming never counts as held):
 * - on for START_MS with the engine running: a start, also when the app came up in the middle of one.
 * - off for END_MS with the engine running throughout: the end.
 * - no value (3, NaN, old) changes nothing. The engine seen off, or not seen for GAP_MS, during a regeneration: its end was
 *   not watched, so a 0 after that is silent, and a 1 is the same regeneration going on (silent too) unless the engine had
 *   been away NEW_START_MS, a new start, told again.
 * The same judging, state(), counts the regenerations (정비, MaintLog) and marks where the last one ended (km since,
 * Telemetry.dpfRegenJudged), the chime on or off: a pause is neither an end nor a new regeneration there.
 * No Android: host-tested.
 */
public final class DpfChime {
    public static final int START=1,END=2;
    /** The sounds, places in Chimes.SOUNDS: change those two rows to change the sounds. */
    static final int START_SOUND=6,END_SOUND=7;
    /** hscan brings the bit about 12 times a second, OBD 01 8B (when hscan has none) every 2 s. A regeneration runs for many
     *  minutes, so 5 s costs nothing: 60 hscan samples or 3 replies. */
    static final long START_MS=5000;
    /** The diesel drive of 2026-11-05: the ECU paused a regeneration for 12.2 s at idle (bit 0, the soot byte unchanged) and
     *  went on with it as the car pulled away. An end told there would invite switching off (and counted two), so well over that.
     *  ponytail: one pause seen; a longer one still rings an end and then a start. Retune from a recording of a real end. */
    static final long END_MS=30000;
    /** Samples further apart than this are not one stretch (over the 2 s OBD period). */
    static final long SAMPLE_GAP_MS=10000;
    static final long GAP_MS=5000,NEW_START_MS=MaintLog.NEW_START_MS;
    static final float RUN_RPM=MaintLog.START_RPM;
    public static volatile boolean on;

    private boolean active,unwatched;private int due;private volatile int state=-1;
    private float raw=Float.NaN;private long at=Long.MIN_VALUE/2,since,runAt=Long.MIN_VALUE/2;

    /** One engine state. regen: 0 or 1, NaN = no value, sampled at regenAt; rpm NaN = unknown. wall: the clock for the log. */
    public void feed(float regen,long regenAt,float rpm,float soot,long now,long wall){
        boolean run=rpm>RUN_RPM;
        if(run){
            if(now-runAt>=NEW_START_MS)active=false;else if(now-runAt>GAP_MS)unwatched=true;
            runAt=now;
        }else if(!Float.isNaN(rpm))unwatched=true;
        if(Float.isNaN(regen)||regenAt<=at)return;   // nothing new
        if(regen!=raw){note(wall,(Float.isNaN(raw)?"-":raw>0?"1":"0")+">"+(regen>0?"1":"0")+(Float.isNaN(soot)?"":String.format(java.util.Locale.US," soot %.1f",soot)));since=regenAt;}
        else if(regenAt-at>SAMPLE_GAP_MS||!run)since=regenAt;
        raw=regen;at=regenAt;
        if(!run)return;
        if(regen>0&&at-since>=START_MS){state=1;unwatched=false;if(!active){active=true;ask(START,wall);}}
        else if(regen<=0&&at-since>=END_MS){state=0;if(!active)return;active=false;if(unwatched)note(wall,"end unwatched");else ask(END,wall);}
    }
    /** 1 regenerating, 0 not, -1 not judged yet (this run of the app). The engine off or no value leaves it as it was, so a
     *  regeneration going on at the next start is still the same one. */
    public int state(){return state;}
    private void ask(int k,long wall){due=on?k:0;if(!on)note(wall,k==START?"start (chime off)":"end (chime off)");}
    /** START or END waiting to be rung, else 0. */
    public int due(){return on?due:0;}
    /** The ring asked for by due() actually played (a sound still playing makes the next state try again). */
    public void rang(long wall){note(wall,due==START?"rang start":"rang end");due=0;}

    // ---- 진단 기록: the last changes and rings, on every status line (the head unit's log keeps only the last seconds) ----
    private final java.util.ArrayDeque<String> notes=new java.util.ArrayDeque<String>();
    private synchronized void note(long wall,String what){
        if(notes.size()>=8)notes.removeFirst();
        notes.add(new java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.US).format(new java.util.Date(wall))+" "+what);
    }
    /** " | dpf 18:40:46 0>1 soot 13.1, 18:40:51 rang start"; empty before the first value (a petrol). */
    public synchronized String status(){
        if(notes.isEmpty())return "";
        StringBuilder b=new StringBuilder(" | dpf ");boolean first=true;for(String n:notes){if(!first)b.append(", ");first=false;b.append(n);}return b.toString();
    }
}
