package com.veloster.vehicle;

/**
 * 지연 보정: where the rpm is by the time the sound is heard, for EngineSynth and ExhaustEngine (from upstream 812410bd; rig.c's rig_car
 * keeps the same rules). A new sample is told by its time, not by its value: the same rpm read again means the engine has levelled
 * out, so the pitch must not go on rising. A gear change, or more than 200 ms without a sample, ends the trend too. The audio
 * thread's alone.
 */
final class RpmProjection {
    private static final int GAP_MS=200;
    /** Faster than 5000 rpm/s is a gear change or a clutch event, not a trend. Never more than 400 rpm from the last sample. */
    private static final double FAST=5000,MOST=400;
    private final double rate;
    private double raw=Double.NaN,slope,age,interval;   // rpm per frame; frames
    private long stamp;

    RpmProjection(double rate){this.rate=rate;}
    /** at: when the sample came (ms, any clock), ageMs: how long ago that is. at 0: not known, then only another value is a new sample.
     *  True: the rpm fell faster than a trend, from above 3000 (the callers' upshift). */
    boolean update(double rpm,boolean shift,long at,long ageMs){
        if(!(rpm>300)){raw=Double.NaN;slope=0;age=0;stamp=0;return false;}
        boolean timed=at>0,held=rpm==raw&&(!timed||at==stamp);
        double gap=GAP_MS*rate/1000,el=!timed?stamp==0?age:0:stamp>0?(at-stamp)*rate/1000:0;
        if(timed)age=ageMs*rate/1000;else if(!held)age=0;
        if(held){if(shift||age>gap)slope=0;return false;}
        double v=!Double.isNaN(raw)&&el>0?(rpm-raw)/el:0;boolean drop=v*rate<-FAST&&raw>3000;
        slope=shift||el>gap||age>gap||Math.abs(v)*rate>FAST?0:v;interval=el;raw=rpm;stamp=timed?at:0;
        return drop;
    }
    /** The rpm to sound `offset` frames from now, heard `lead` frames later. */
    double target(double lead,int offset){
        if(slope==0||lead<=0||age+offset>GAP_MS*rate/1000)return raw;
        return Math.max(300,raw+Math.max(-MOST,Math.min(MOST,slope*(lead+Math.min(age+offset,1.5*interval)))));
    }
    void advance(int frames){age+=frames;}
}
