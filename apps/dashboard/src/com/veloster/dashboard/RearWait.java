// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.dashboard;

/**
 * 후방 보기, closed but the camera is not back (owner 12-31): when the process has to end so that the camera service takes the camera
 * back. Up to RELEASE_MS never. After it at once when the camera is wanted (R, a stock view) or that cannot be read; otherwise
 * RearPip waits on, asked here every STEP_MS, to LIMIT_MS at most. No Android: host-tested (RearWaitTest).
 */
final class RearWait {
    static final int LIMIT_MS=10000,STEP_MS=10,
        /** The stock services are asked every 40 ms from ASK_MS on (a release takes 70 to 160 ms in the car); no answer for UNHEARD_MS is not read. */
        ASK_MS=500,UNHEARD_MS=300;
    /** One step counts at most this for UNHEARD_MS: after the whole app stood still, the asking gets its turn before it is called silent. */
    private static final int COUNTS_MS=20;
    static final String LIMIT="limit";
    private final long asked;private long last,heard;private int unheard;private String wanted;
    /** asked: when the window was told to close. */
    RearWait(long asked){this.asked=last=asked;}

    /** Why the process ends now, null: wait on. must: closed for R, a stock view or a crash, no reason to wait; own, stock: RearGate.wanted
     *  from our own signals, and with the stock services' last answer, which came at heardAt (0: none yet). */
    String next(long now,String must,String own,String stock,long heardAt){
        if(heardAt!=heard){heard=heardAt;unheard=0;}else unheard+=(int)Math.min(Math.max(0,now-last),COUNTS_MS);
        last=now;
        if(calls(own))wanted=own;else if(calls(stock))wanted=stock;   // it may not say so again
        if(now-asked<=RearGate.RELEASE_MS)return null;
        if(must!=null)return must;
        if(wanted!=null)return wanted;
        if(own!=null)return own;
        if(stock!=null)return stock;
        if(unheard>=UNHEARD_MS)return RearGate.UNREAD;
        return now-asked>LIMIT_MS?LIMIT:null;
    }
    private static boolean calls(String why){return why==RearGate.REVERSE||why==RearGate.STOCK;}
}
