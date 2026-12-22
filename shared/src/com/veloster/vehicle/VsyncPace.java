package com.veloster.vehicle;

/**
 * The dashboard loop's waits that are a whole number of display refreshes (33, 50, 100 ms at 60 Hz) run in step with the
 * display (2026-12-22). A plain postDelayed runs 1-3 ms late each time, so on the car's 60.35 Hz a 33 ms page drew every
 * 34.5 ms and a 50 ms page every 52.6 ms (car logs): most frames 2 or 3 refreshes apart, one in every few a refresh later,
 * a small regular hitch on a needle. Here the next run is aimed at the middle of the refresh before the one it is for, so
 * being a few ms late changes nothing. Only the timing: how long to wait stays VehicleDash.pace's (ENGINE_UI_RULES 3-1), and a
 * wait that is not a multiple (a page whose cost sets it, 34-49 ms) keeps the timer: rounding it up would draw less, down
 * would take more of the main thread than FRAME_SHARE. Pure Java; the main thread's.
 */
final class VsyncPace {
    /** One refresh in ms, 0 (= keep the timer) when the display reports something that cannot be one. */
    static double period(float hz){return hz>=30&&hz<=130?1000.0/hz:0;}
    /** How many refreshes the wait is, 0 when it is not a multiple (or the timer is right: one refresh, over 100 ms). */
    static int steps(long wait,double period){
        if(!(period>0)||wait>100)return 0;
        int k=(int)Math.round(wait/period);double over=k*period-wait;
        return k>=2&&over>=-.6&&over<=1?k:0;
    }
    /** When to run (same clock as frameMs) so the frame drawn is the one k refreshes after frameMs. */
    static long at(double frameMs,int k,double period){return Math.round(frameMs+(k-.5)*period);}

    // ---- refreshes between the loop's drawn frames, for the status line: 1 / 2 / 3 / 4 / 5 / 6 and more ----
    private final int[] seen=new int[6];private double last;
    void frame(double ms,double period){
        if(last>0&&period>0)seen[(int)Math.max(0,Math.min(5,Math.round((ms-last)/period)-1))]++;
        last=ms;
    }
    int seen(int k){return seen[k-1];}
    /** " steps 0/70/2/0/0/0" since the last call; "" when nothing was drawn. */
    String take(){
        int n=0;StringBuilder b=new StringBuilder(" steps ");
        for(int k=0;k<6;k++){n+=seen[k];b.append(k==0?"":"/").append(seen[k]);seen[k]=0;}
        return n==0?"":b.toString();
    }
}
