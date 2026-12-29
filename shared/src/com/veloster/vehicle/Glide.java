package com.veloster.vehicle;

/**
 * Display only: where a signal is by now, between its samples. The head unit hands the rpm on about every 80 ms, so a
 * needle drawn from the samples alone moves 12 times a second however often the screen is drawn. The last two samples
 * give the trend; the value follows it for one sample interval at most (the lead of the engine sound, EngineSynth).
 */
public final class Glide {
    static final float MAX_SLOPE=5;        // per ms: past 5000 rpm/s it is a gear change or a clutch, not a trend
    static final long MIN_GAP=20,MAX_GAP=300;   // ms between two samples that make a trend
    private float last=Float.NaN,slope;
    private long at,interval;

    /** v arrived at `arrived` (ms); the value to show at `now`. */
    public float value(float v,long arrived,long now){
        if(Float.isNaN(last)||arrived!=at){
            long gap=arrived-at;
            slope=!Float.isNaN(last)&&gap>=MIN_GAP&&gap<=MAX_GAP?(v-last)/gap:0;
            if(Math.abs(slope)>MAX_SLOPE)slope=0;
            interval=gap;last=v;at=arrived;
        }
        long ahead=now-at;
        // a value that stops changing sends no new sample: past 2.5 intervals the trend is over
        return slope==0||ahead<=0||ahead>2.5f*interval?v:v+slope*Math.min(ahead,interval);
    }
    public void reset(){last=Float.NaN;slope=0;}
    /** Still moving at now: a trend under way, inside its interval (past it value() returns the sample itself). */
    boolean moving(long now){long d=now-at;return slope!=0&&!Float.isNaN(last)&&d>=0&&d<interval;}
    /** Any needle or bar still between samples (the rpm, speed, pedal, boost glides): a screen that draws only when
     *  something changes keeps drawing while this is true (the phone's Board, owner 12-09). */
    public static boolean anyMoving(long now){if(RPM.moving(now))return true;for(Glide x:BAR_GLIDE)if(x.moving(now))return true;return false;}

    // ---- bars and needles (2026-12-05): speed, boost and the accelerator pedal also move ~12 times a second; their bar or
    // needle is drawn where the value is by now, their number stays the sample as it came (an in-between value never shown) ----
    private static final int[] BARS={7,9,Telemetry.BOOST};
    private static final Glide[] BAR_GLIDE={new Glide(),new Glide(),new Glide()};
    private static final float[] barRaw=new float[3],barNow=new float[3];
    /** Once a frame, beside rpm(): where each bar's signal is by now. */
    public static void bars(Telemetry.Sample[] s,long snapAt,long now){
        for(int k=0;k<BARS.length;k++){int i=BARS[k];Telemetry.Sample r=i<s.length?s[i]:null;
            if(r==null||!r.valid||r.age(snapAt)==Long.MAX_VALUE||Float.isNaN(r.value)){BAR_GLIDE[k].reset();barRaw[k]=barNow[k]=Float.NaN;continue;}
            barRaw[k]=r.value;float g=BAR_GLIDE[k].value(r.value,snapAt-r.age(snapAt),now);barNow[k]=i==Telemetry.BOOST?g:Math.max(0,i==9?Math.min(100,g):g);}
    }
    /** A bar's or needle's position for signal sig whose shown value is v (Telemetry.displayValue of this frame's sample):
     *  the glided value in the same units; anything else (another signal, a value not from this frame) as it is. */
    public static float bar(int sig,float v){
        for(int k=0;k<BARS.length;k++)if(BARS[k]==sig){
            float r=barRaw[k];if(Float.isNaN(r)||Float.isNaN(v)||Telemetry.displayValue(sig,r)!=v)return v;
            return Telemetry.displayValue(sig,barNow[k]);}
        return v;
    }
    private static final Glide RPM=new Glide();
    /** The rpm of a frame's snapshot, moved to where the engine is by now. One dashboard, one state. */
    /** snapAt: when the snapshot was taken (the engine's tick, CarState.at) - the sample's age counts from there, so
     *  the same sample has the same arrival on every frame that draws it (2026-12-04: counted from the frame's time
     *  it moved with each frame and the trend was thrown away on the second one). */
    public static void rpm(Telemetry.Sample[] s,long snapAt,long now){
        Telemetry.Sample r=s[0];float v=rpm(r,snapAt,now);
        if(!Float.isNaN(v))s[0]=new Telemetry.Sample(v,true,r.changed,r.seen,r.stale,r.age(snapAt));
    }
    /** The same, the value alone (no copy of the snapshot): NaN when the rpm is not valid. The phone's dial (2026-12-08). */
    public static float rpm(Telemetry.Sample r,long snapAt,long now){
        if(!r.valid||r.age(snapAt)==Long.MAX_VALUE){RPM.reset();return Float.NaN;}
        return RPM.value(r.value,snapAt-r.age(snapAt),now);
    }
}
