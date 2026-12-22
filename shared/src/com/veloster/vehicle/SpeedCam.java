package com.veloster.vehicle;

import java.util.Calendar;

/**
 * 단속 카메라 · 구간단속 from the stock navigation's own log (tag Navi, read by SpeedCamReader). The cluster dump has no
 * distance for a camera (its TBT Trap Info is all zeros on our car), but the navi engine logs each warning about every
 * 0.6 s while it lasts (seen on the car 2026-11-27, 12-01, 12-02):
 *   [NEngRG][P][Camera][t] [pos:.. ico:101 cam:123 lnk:.. rd:91 rt:4294967295 spdLmt:60 orgSpdLmt:60 [OverSpeed ]chkType:0 ..]
 *   [NEngRG][P][Camera][t] [pos:.. ico:1 cam:123456 lnk:.. rd:4899 rt:220 spdLmt:80 avgSpd:76 orgSpdLmt:80 chkType:1 ..]
 * rd = metres to the camera (a section: to its end), spdLmt the limit, avgSpd only inside a section (your average so far),
 * "OverSpeed" when the navi judges you too fast. The lines stop once the camera is passed: the state goes stale after
 * STALE_MS and nothing is shown. Position (pos) is never kept. No Android here: the parser runs on the host.
 */
public final class SpeedCam {
    /** limit km/h, metres to the camera or the section's end, avg = the section average (-1: a single camera). */
    public static final class State{
        public final boolean on;public final int limit,avg;public final float metres;public final boolean overFlag;
        State(boolean on,int limit,float metres,int avg,boolean overFlag){this.on=on;this.limit=limit;this.metres=metres;this.avg=avg;this.overFlag=overFlag;}
        public boolean section(){return avg>=0;}
        /** Too fast: in a section the average above the limit, at a single camera the navi's own OverSpeed. */
        public boolean over(){return section()?avg>limit:overFlag;}
    }
    public static final State NONE=new State(false,0,Float.NaN,-1,false);
    /** The navi logs every ~0.6 s, with gaps up to ~3.2 s on the car (12-01). */
    static final long STALE_MS=4000;
    private static volatile State current=NONE;private static volatile long at;
    public static State current(long now){return now-at>STALE_MS?NONE:current;}
    public static void set(State s,long now){current=s;at=now;}
    private SpeedCam(){}

    /** One logcat line, or null when it is not a camera line or its numbers are out of range. */
    public static State parse(String line){
        if(line==null)return null;int i=line.indexOf("[Camera][");if(i<0)return null;
        int b=line.indexOf("[pos:",i);if(b<0)return null;int e=line.indexOf(']',b);if(e<0)e=line.length();
        String blk=line.substring(b,e);   // the first (nearest) camera when the navi lists two
        int rd=num(blk,"rd:"),lim=num(blk,"spdLmt:"),avg=num(blk,"avgSpd:");
        if(rd<0||rd>100000||lim<10||lim>200)return null;
        return new State(true,lim,rd,avg>=0&&avg<=300?avg:-1,blk.contains("OverSpeed"));
    }
    /** The number after key (" key" or at the start, so "spdLmt:" is not found in "orgSpdLmt:"), -1 if none. */
    static int num(String s,String key){
        int i=s.indexOf(" "+key);if(i<0)return -1;i+=key.length()+1;int j=i;
        while(j<s.length()&&Character.isDigit(s.charAt(j)))j++;
        if(j==i||j-i>9)return -1;return Integer.parseInt(s.substring(i,j));
    }
    /** A `logcat -v time` line's clock ("12-01 12:00:30.710 ...") in ms of `now`'s year, or -1. The reader skips the
     *  buffer's old lines with it (logcat on 4.2 starts with everything it holds). ponytail: new year's eve lines read a
     *  year off and are skipped as old, for those seconds only. */
    public static long stamp(String line,Calendar now){
        if(line==null||line.length()<18||line.charAt(2)!='-'||line.charAt(5)!=' '||line.charAt(8)!=':')return -1;
        try{Calendar c=(Calendar)now.clone();
            c.set(now.get(Calendar.YEAR),Integer.parseInt(line.substring(0,2))-1,Integer.parseInt(line.substring(3,5)),
                Integer.parseInt(line.substring(6,8)),Integer.parseInt(line.substring(9,11)),Integer.parseInt(line.substring(12,14)));
            c.set(Calendar.MILLISECOND,Integer.parseInt(line.substring(15,18)));return c.getTimeInMillis();}
        catch(NumberFormatException e){return -1;}
    }
    /** "230 m" / "4.9 km": 10 m steps near, 0.1 km from 1 km (the header is repainted only when this text changes). */
    public static String distance(float m){
        if(Float.isNaN(m)||m<0)return "";
        return m<1000?Math.round(m/10)*10+" m":Fmt.f("%.1f km",m/1000);
    }
    /** What a window shows of s, for its change hash: 0 for nothing. */
    public static int key(State s){
        if(!s.on)return 0;return ((s.limit*31+distance(s.metres).hashCode())*31+s.avg)*2+(s.over()?1:0);
    }
}
