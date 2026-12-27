package com.veloster.vehicle;

/**
 * 런치 소리 (engine_sound_launch, off by default; 사용자 기여, 2026-12-27): when UserSynth may play it. It only reads: the car
 * stands (0 km/h), the parking brake is on, the lever in N, an automatic, and every one of those values and the rpm came
 * within FRESH_MS. Then the brake pedal twice, held a third time for HOLD_MS, and let go: the sound, for LAST_MS at most. Any of
 * it gone, or the brake again: over at once. Nothing beeps before it and nothing reaches the car. No Android: host-tested.
 */
final class LaunchWatch {
    static final long FRESH_MS=2500,HOLD_MS=2000,TAP_MS=1000,GAP_MS=2500,LAST_MS=6000;
    static final int NEUTRAL=2;   // Telemetry.GEAR_SELECTOR
    private boolean was=true;private int presses;private long downAt,upAt,until=-1;
    /** The value came, and lately (the parking brake's is good for 60 s elsewhere). */
    static boolean fresh(boolean valid,long ageMs){return valid&&ageMs<=FRESH_MS;}
    /** One look (each block of the sound). ready: everything above but the pedal. */
    boolean step(long now,boolean ready,boolean brake){
        if(!ready){presses=0;until=-1;was=true;return false;}   // was: a pedal already down when it turns ready is no press
        if(brake&&!was){until=-1;if(presses>0&&now-upAt>GAP_MS)presses=0;presses++;downAt=now;}
        else if(!brake&&was){
            long held=now-downAt;upAt=now;
            if(presses>=3){if(held>=HOLD_MS)until=now+LAST_MS;presses=0;}
            else if(held>TAP_MS)presses=0;}
        was=brake;
        if(until>=0&&now>=until)until=-1;
        return until>=0;
    }
}
