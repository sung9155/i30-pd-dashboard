package com.veloster.vehicle;

import android.content.SharedPreferences;

/**
 * The learned power curve and the best full-throttle run in one preference ("power_curve", PowerCurve.encode()): read once,
 * written only when either changed and at most once a minute (the head unit's flash is small; a pull of 20 s changes it
 * every frame). A power cut loses at most that minute of learning. Cleared by 설정 → 진단 → 출력·토크 곡선·기록 지우기 or a hold on
 * the 출력·토크 screen (VehicleDash.powerClear).
 */
final class PowerStore {
    static final String KEY="power_curve";
    static final long EVERY_MS=60000;
    private static boolean loaded;
    private static int savedVersion=-1,savedBest=-1,savedConf=-1;
    private static long lastAt=Long.MIN_VALUE/2;
    private PowerStore(){}

    /** Once per process, off the main thread (VehicleDash.powerLoad). */
    static synchronized void load(SharedPreferences p){
        if(loaded)return;loaded=true;
        String s=null;try{s=p.getString(KEY,null);}catch(ClassCastException e){}
        PowerCurve c=PowerCurve.shared();
        if(s!=null&&!c.decode(s))p.edit().remove(KEY).apply();   // not ours: start over
        savedVersion=c.version;savedBest=c.bestVersion;savedConf=c.confVersion;
    }
    /** Every frame; cheap until a minute has passed since the last write and something changed. */
    static synchronized void maybeSave(SharedPreferences p,long now){
        if(!loaded||now-lastAt<EVERY_MS)return;
        PowerCurve c=PowerCurve.shared();
        if(c.version==savedVersion&&c.bestVersion==savedBest&&c.confVersion==savedConf)return;
        lastAt=now;savedVersion=c.version;savedBest=c.bestVersion;savedConf=c.confVersion;
        p.edit().putString(KEY,c.encode()).apply();
    }
    static synchronized void clear(SharedPreferences p){
        loaded=true;   // cleared before the load came round: nothing to read any more
        PowerCurve c=PowerCurve.shared();c.reset();savedVersion=c.version;savedBest=c.bestVersion;savedConf=c.confVersion;lastAt=Long.MIN_VALUE/2;
        p.edit().remove(KEY).apply();
    }
}
