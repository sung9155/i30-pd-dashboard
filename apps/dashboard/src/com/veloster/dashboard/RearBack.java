// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.dashboard;

/**
 * 후방 보기 after reverse (owner 12-29): R closed a window that was up, so it opens again once the car is out of R and in P or N. One wait,
 * for that one R; D ends it. No Android: host-tested (RearBackTest). It never says whether the camera may open: that is RearGate, asked
 * here and again by the window itself.
 */
final class RearBack {
    /** P or N this long without a break. The lever is heard every 0.17 s, and a position only passed through shows once. */
    static final int CALM_MS=500;
    /** Out of R and the stock camera gone, but our screen covered or a stock service silent: this long, then it is over. No car signal: SILENT_MS. */
    static final int LIMIT_MS=10000,SILENT_MS=2000,STEP_MS=100;
    static final int WAIT=0,OPEN=1,DROP=2;
    private boolean reversed,freed;private long busy,calm,stuck,silent;

    /** The window's end that leaves a wait behind. had: it held the camera; again: it was opened by a wait itself. */
    static boolean arms(String why,boolean had,boolean again){return (had||again)&&(why==RearGate.REVERSE||why==RearGate.STOCK)||again&&why==RearGate.SOON;}
    /** A stock view may be heard before the R it is for; without an R it leads nowhere. */
    RearBack(String why,boolean again,long now){reversed=again||why==RearGate.REVERSE;busy=now;}
    /** The stock app said it let the camera go (REVERSE_OFF, sent right after its release). */
    void freed(){freed=true;}

    /** no: RearGate, the stock services asked; reverse: any of them says R; ready: our screen is in front, nothing over the window's place. */
    int next(long now,String no,boolean reverse,char lever,boolean ready){
        if(reverse)reversed=true;
        if(reverse||no==RearGate.REVERSE||no==RearGate.STOCK){busy=now;calm=stuck=silent=0;freed=false;return WAIT;}
        if(!reversed||lever=='D'||no==RearGate.CALL)return DROP;
        if(no==RearGate.SILENT){calm=0;if(silent==0)silent=now;return now-silent<SILENT_MS?WAIT:DROP;}
        silent=0;
        if(lever!='P'&&lever!='N'){calm=0;return WAIT;}   // a manual's clutch: neutral or first is not known yet
        if(calm==0)calm=now;
        if(now-calm<CALM_MS||no==RearGate.SOON||!freed&&now-busy<RearGate.HANDOVER_MS)return WAIT;
        if(no==null&&ready)return OPEN;
        if(stuck==0)stuck=now;
        return now-stuck<LIMIT_MS?WAIT:DROP;
    }
}
