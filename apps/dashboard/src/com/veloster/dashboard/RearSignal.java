// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.dashboard;

/**
 * 후방 보기: is there a picture in the frames that keep coming? A camera that lost its picture still sends frames, black or one flat
 * colour (RearGate.fresh cannot tell). Only a perfectly even picture counts, at any speed: a dark night still has noise, a lamp, a
 * lane, or the camera's own parking lines. The car's own cut is one flat dark grey.
 * No picture while driving: the window hides, and shows again with the picture; standing still it stays, with the words.
 * No Android: host-tested (RearSignalTest). One thread.
 */
final class RearSignal {
    /** The small copy looked at. */
    static final int W=48,H=32;
    /** 1/EDGE of each side is not looked at (the analog picture's own borders). */
    static final int EDGE=8;
    /** Even: no colour channel differs by more than this anywhere (0..255). To be set from the car's log ("spread"). */
    static final int SPREAD=3;
    /** The window hides from MOVE_KMH, and stands there again (with the words) after STILL_MS below 1 km/h; hidden, it comes back when
     *  the picture has been there for BACK_MS (at the car's own limit it may come and go) and its brightness has settled, from one look to
     *  the next no more than SETTLED apart (it comes back dark), or after BACK_MAX_MS. */
    static final int MOVE_KMH=5,STILL_MS=1000,BACK_MS=1500,SETTLED=12,BACK_MAX_MS=4000;
    /** Even for this long: no signal. Not hidden, one real picture ends it. */
    static final int LOST_MS=1000;
    /** Between two looks; a look that took N ms is followed by at least BUSY x N ms (2 % of the UI thread at most; the car takes 3 to 40 ms).
     *  A good picture below SLOW_KMH, where the car cuts nothing, is looked at less often. */
    static final int EVERY_MS=400,SLOW_MS=1000,SLOW_KMH=20,BUSY=50;
    /** A log line at least this often while open. */
    static final int LOG_MS=5000;

    boolean lost;
    /** lost, and driving: the window is not to be seen. */
    boolean hidden;
    /** The last copy was not filled in: it says nothing. */
    boolean unread;
    /** Of the last look; rgb: the mean colour; even: % of the pixels within SPREAD of the middle brightness. */
    float luma,sd;int spread,even,rgb;
    /** Between which speeds the present state began: the last look before it and the first of it. */
    String began="";
    private long since=-1,back=-1,still=-1;private float last=Float.NaN,before=Float.NaN;
    private final int[] hist=new int[256];

    long next(long now,double ms){return now+Math.max(!lost&&since<0&&last<SLOW_KMH?SLOW_MS:EVERY_MS,(long)(ms*BUSY));}

    /** W x H pixels as they lie in the bitmap's memory (0xAABBGGRR; not getPixels: a camera's frames may have alpha 0, which it
     *  turns into 0). blank: a pixel of the copy before it was filled in. kmh NaN: not known. True when `lost` or `hidden` changed. */
    boolean look(int[] px,int blank,long now,float kmh){
        boolean was=lost,hid=hidden;
        unread=px[W*H/2]==blank;if(unread){since=-1;picture(now,kmh);place(now,kmh);return lost!=was||hidden!=hid;}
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
        if(spread>SPREAD){since=-1;picture(now,kmh);}
        else{back=-1;if(since<0){since=now;if(!lost)began(kmh);}if(now-since>=LOST_MS)lost=true;}
        place(now,kmh);
        return lost!=was||hidden!=hid;
    }
    private void picture(long now,float kmh){
        if(back<0){back=now;if(lost)began(kmh);}
        boolean settled=unread||Math.abs(luma-before)<=SETTLED||now-back>=BACK_MAX_MS;
        if(!hidden||now-back>=BACK_MS&&settled)lost=false;}
    private void began(float kmh){began=(Float.isNaN(last)?"":Math.round(last)+"-")+(Float.isNaN(kmh)?"?":""+Math.round(kmh))+" km/h";}
    private void place(long now,float kmh){
        last=kmh;before=luma;
        if(kmh<1){if(still<0)still=now;}else still=-1;
        if(!lost||still>=0&&now-still>=STILL_MS)hidden=false;
        else if(kmh>=MOVE_KMH)hidden=true;
    }
    /** TEST rear night: a made-up dark road as it lies in the bitmap's memory: noise, a lane line, headlights. */
    static final int NIGHT=-4;
    static void night(int[] p,java.util.Random r){
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int v=10+y/3+r.nextInt(9);if((x-34)*(x-34)+(y-9)*(y-9)<6||x==20-(y-10)/2&&y>10)v=190;
            p[y*W+x]=0xff000000|v<<16|v<<8|v;}
    }
    public String toString(){return String.format(java.util.Locale.US,"%s, luma %.1f sd %.2f spread %d even %d%% rgb %06x",unread?"not read":lost?"none":"ok",luma,sd,spread,even,rgb);}
}
