// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.dashboard;

/**
 * 후방 보기: is there a picture in the frames that keep coming? A camera that lost its picture still sends frames, black or one flat
 * colour (RearGate.fresh cannot tell). Only a perfectly even picture counts: a dark night still has noise, a lamp, a lane, or the
 * camera's own parking lines. Black with the lines left over is therefore called a picture; the log's "even" shows it. No Android:
 * host-tested (RearSignalTest). One thread.
 */
final class RearSignal {
    /** The small copy looked at. */
    static final int W=48,H=32;
    /** 1/EDGE of each side is not looked at (the analog picture's own borders). */
    static final int EDGE=8;
    /** Even: no colour channel differs by more than this anywhere (0..255). To be set from the car's log ("spread"). */
    static final int SPREAD=3;
    /** Even for this long: no signal. One real picture ends it. */
    static final int LOST_MS=1000;
    /** Between two looks; a look that took N ms is followed by at least BUSY x N ms (2 % of the UI thread at most). */
    static final int EVERY_MS=400,BUSY=50;
    /** A log line at least this often while open. */
    static final int LOG_MS=5000;

    boolean lost;
    /** The last copy was not filled in: it says nothing. */
    boolean unread;
    /** Of the last look; rgb: the mean colour; even: % of the pixels within SPREAD of the middle brightness. */
    float luma,sd;int spread,even,rgb;
    private long since=-1;
    private final int[] hist=new int[256];

    static long next(long now,double ms){return now+Math.max(EVERY_MS,(long)(ms*BUSY));}

    /** W x H pixels as they lie in the bitmap's memory (0xAABBGGRR; not getPixels: a camera's frames may have alpha 0, which it
     *  turns into 0). blank: a pixel of the copy before it was filled in. True when `lost` changed. */
    boolean look(int[] px,int blank,long now){
        unread=px[W*H/2]==blank;if(unread){boolean was=lost;since=-1;lost=false;return was;}
        int n=0,r0=255,g0=255,b0=255,r1=0,g1=0,b1=0;long rs=0,gs=0,bs=0,ys=0,yy=0;
        java.util.Arrays.fill(hist,0);
        for(int y=H/EDGE;y<H-H/EDGE;y++)for(int x=W/EDGE;x<W-W/EDGE;x++){
            int p=px[y*W+x],r=p&255,g=p>>8&255,b=p>>16&255,l=(r*77+g*150+b*29)>>8;
            r0=Math.min(r0,r);r1=Math.max(r1,r);g0=Math.min(g0,g);g1=Math.max(g1,g);b0=Math.min(b0,b);b1=Math.max(b1,b);
            rs+=r;gs+=g;bs+=b;ys+=l;yy+=l*l;hist[l]++;n++;}
        luma=(float)ys/n;sd=(float)Math.sqrt(Math.max(0,(double)yy/n-(double)luma*luma));
        rgb=(int)(rs/n)<<16|(int)(gs/n)<<8|(int)(bs/n);spread=Math.max(r1-r0,Math.max(g1-g0,b1-b0));
        int mid=0;for(int c=hist[0];c*2<n;)c+=hist[++mid];
        int near=0;for(int l=Math.max(0,mid-SPREAD);l<=Math.min(255,mid+SPREAD);l++)near+=hist[l];
        even=near*100/n;
        boolean was=lost;
        if(spread>SPREAD){since=-1;lost=false;}
        else{if(since<0)since=now;lost=now-since>=LOST_MS;}
        return lost!=was;
    }
    public String toString(){return String.format(java.util.Locale.US,"%s, luma %.1f sd %.2f spread %d even %d%% rgb %06x",unread?"not read":lost?"none":"ok",luma,sd,spread,even,rgb);}
}
