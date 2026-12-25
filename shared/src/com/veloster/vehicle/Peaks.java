package com.veloster.vehicle;

import java.util.Arrays;

/** 최고값: this drive's highest reading of each signal where one means something (boost, rpm, speed, pedal, temperatures, G),
 *  one store for every place that shows it (the floating window's cells, 전체 조망's cards; owner 12-23), so both show the same
 *  figure and clearing it clears both. Fed from the engine's state on the main thread (VehicleDash.engineMain, the window's own
 *  tick), whatever is on show. G and yaw keep the largest size either way. A signal starts over when it has been missing for
 *  IDLE_MS (the car was off), when the clock is that far back, or by reset (전체 조망 편집's MAX 지움). Power and torque are
 *  Telemetry.Peak's (their spikes left out). The phone shows the car's own (line, {"peaks":1,..} over CarOutlet, once a second
 *  at most and only when one changed), so a phone that joined late or lost the link reads the same as the car; its 'clear'
 *  goes to the car (CarOutlet.peakClear). The app started again on the way goes on with them (PeakStore). Synchronized: the phone feeds it from its reader thread and draws on another. */
public final class Peaks {
    private Peaks(){}
    static final long IDLE_MS=600000;
    private static final int[] SIG={0,1,2,7,9,10,11,12,Telemetry.BOOST,Telemetry.INTAKE,Telemetry.ENGINE_LOAD,Telemetry.THROTTLE_POS,Telemetry.FUEL_RATE,
        Telemetry.YAW,Telemetry.STEERING_SPEED,Telemetry.CLUTCH_ODD,Telemetry.CLUTCH_EVEN,Telemetry.CAT_TEMP,Telemetry.DPF_TEMP,Telemetry.EGT_CAT,
        Telemetry.TIRE_TEMP_FL,Telemetry.TIRE_TEMP_FR,Telemetry.TIRE_TEMP_RL,Telemetry.TIRE_TEMP_RR};
    /** Both 7DCT clutches as one (DCT2): the hotter one. */
    public static final int DCT2=2002;
    private static final int N=Telemetry.LABELS.length;
    private static final boolean[] HAS=new boolean[N];
    private static final float[] raw=new float[N];private static final long[] at=new long[N];
    /** The last text made for each signal (N: both clutches) and what it was made of. */
    private static final String[] memo=new String[N+1];private static final long[] memoKey=new long[N+1];
    static{Arrays.fill(raw,Float.NaN);for(int s:SIG)HAS[s]=true;}
    /** Whether signal s has a peak here (both clutches as one, DCT2, too). */
    public static boolean has(int s){return s==DCT2||s>=0&&s<N&&HAS[s];}
    /** Left / right, accelerate / brake: the largest swing either way counts. */
    private static boolean swings(int s){return s==11||s==12||s==Telemetry.YAW;}
    /** The state's readings (index = signal; none or a short array: no reading). */
    public static synchronized void feed(Telemetry.Sample[] q,long now){
        for(int s:SIG){   // a few ms back is no new drive: the window's tick (its own clock) can run before the main thread takes an earlier state
            if(!Float.isNaN(raw[s])&&Math.abs(now-at[s])>IDLE_MS)raw[s]=Float.NaN;
            Telemetry.Sample m=s<q.length?q[s]:null;if(m==null||!m.valid||Float.isNaN(m.value))continue;
            float v=swings(s)?Math.abs(m.value):m.value;
            if(Float.isNaN(raw[s])||v>raw[s])raw[s]=v;
            at[s]=now;
        }
    }
    /** The peak as shown (corrected speed, the torque unit), NaN for none yet or a signal without one. */
    public static synchronized float value(int s){
        if(Example.on())return Float.NaN;
        if(s==DCT2){float a=raw[Telemetry.CLUTCH_ODD],b=raw[Telemetry.CLUTCH_EVEN];return Float.isNaN(a)?b:Float.isNaN(b)?a:Math.max(a,b);}
        Telemetry.Peak p=Telemetry.peak(s);float x=p!=null?p.value:s>=0&&s<N?raw[s]:Float.NaN;
        return Float.isNaN(x)?x:Telemetry.displayValue(s,x);
    }
    /** "▲ 118" as the floating window writes it, null for none; the same String until the figure changes (no string a frame). */
    public static synchronized String text(int s){
        float v=value(s);if(Float.isNaN(v))return null;
        int f=s==DCT2?Telemetry.CLUTCH_ODD:s,i=s==DCT2?N:s;long k=Tiles.textKey(f,v);
        if(memo[i]==null||memoKey[i]!=k){memo[i]="▲ "+Tiles.text(f,v);memoKey[i]=k;}
        return memo[i];
    }
    /** How often the driver has cleared something here (PeakStore: the kept file at once, too). */
    private static int resets;
    static synchronized int resets(){return resets;}
    /** When a signal here was last read (elapsed ms). */
    static synchronized long seen(){long t=Long.MIN_VALUE/2;for(int s:SIG)if(at[s]>t&&!Float.isNaN(raw[s]))t=at[s];return t;}
    public static synchronized void reset(int s){resets++;
        if(s==DCT2){raw[Telemetry.CLUTCH_ODD]=raw[Telemetry.CLUTCH_EVEN]=Float.NaN;return;}
        Telemetry.Peak p=Telemetry.peak(s);if(p!=null)p.reset();else if(s>=0&&s<N)raw[s]=Float.NaN;
    }
    /** Every peak starts over (the phone's 최고값 지우기). */
    public static synchronized void clear(){resets++;Arrays.fill(raw,Float.NaN);Telemetry.POWER_PEAK.reset();Telemetry.TORQUE_PEAK.reset();}
    /** All the peaks as the outlet's line, {"peaks":1,"p":{"0":5120.0,"15":[204.0,5800.0],..}}: signal -> the figure (speed as
     *  shown, 실제 속도로 표시 in it; torque N·m), power and torque with their rpm; one without a peak is left out. */
    public static synchronized String line(){return line(true);}
    /** The same as kept in the file: speed as read, without 실제 속도로 표시 (it comes on top again when shown). */
    static synchronized String kept(){return line(false);}
    private static String line(boolean shown){
        StringBuilder b=new StringBuilder(320).append("{\"peaks\":1,\"p\":{");int n=0;
        for(int s:SIG){if(Float.isNaN(raw[s])||Float.isInfinite(raw[s]))continue;b.append(n++>0?",\"":"\"").append(s).append("\":").append(s==7&&shown?Telemetry.displayValue(7,raw[s]):raw[s]);}
        for(int s:new int[]{Telemetry.POWER,Telemetry.TORQUE}){float[] v=(s==Telemetry.POWER?Telemetry.POWER_PEAK:Telemetry.TORQUE_PEAK).get();if(Float.isNaN(v[0]))continue;
            b.append(n++>0?",\"":"\"").append(s).append("\":[").append(v[0]);if(!Float.isNaN(v[1]))b.append(',').append(v[1]);b.append(']');}
        return b.append("}}").toString();
    }
    /** The phone: a line()'s "p" in place of everything kept here, seen at now. False when it is not one. */
    public static synchronized boolean take(Object p,long now){
        if(!(p instanceof java.util.Map))return false;clear();
        for(java.util.Map.Entry<?,?> e:((java.util.Map<?,?>)p).entrySet()){int s;try{s=Integer.parseInt(String.valueOf(e.getKey()));}catch(NumberFormatException x){continue;}
            Object v=e.getValue();Telemetry.Peak k=Telemetry.peak(s);
            if(k!=null&&v instanceof java.util.List){java.util.List<?> l=(java.util.List<?>)v;float x=l.isEmpty()?Float.NaN:num(l.get(0));if(!Float.isNaN(x))k.take(x,l.size()>1?num(l.get(1)):Float.NaN);}
            else if(k==null&&s>=0&&s<N&&HAS[s]&&!Float.isNaN(num(v))){raw[s]=num(v);at[s]=now;}}   // a signal a newer car keeps: skipped
        return true;
    }
    /** The app started again on the same drive: a kept()'s "p", last read at `at`, under what came in since (the higher stays).
     *  Not when something was cleared since `was` (resets()). False: nothing taken. */
    static synchronized boolean restore(Object p,long seenAt,int was){
        if(!(p instanceof java.util.Map)||resets!=was)return false;
        for(java.util.Map.Entry<?,?> e:((java.util.Map<?,?>)p).entrySet()){int s;try{s=Integer.parseInt(String.valueOf(e.getKey()));}catch(NumberFormatException x){continue;}
            Object v=e.getValue();Telemetry.Peak k=s==Telemetry.POWER?Telemetry.POWER_PEAK:s==Telemetry.TORQUE?Telemetry.TORQUE_PEAK:null;
            if(k!=null&&v instanceof java.util.List){java.util.List<?> l=(java.util.List<?>)v;if(!l.isEmpty())k.restore(num(l.get(0)),l.size()>1?num(l.get(1)):Float.NaN,seenAt);}
            else if(k==null&&s>=0&&s<N&&HAS[s]&&!Float.isNaN(num(v))){float x=num(v);if(Float.isNaN(raw[s])){raw[s]=x;at[s]=seenAt;}else if(x>raw[s])raw[s]=x;}}
        return true;
    }
    private static float num(Object o){float f=o instanceof Number?((Number)o).floatValue():Float.NaN;return Float.isInfinite(f)?Float.NaN:f;}
}
