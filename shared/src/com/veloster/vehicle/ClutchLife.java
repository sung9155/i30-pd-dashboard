package com.veloster.vehicle;

/**
 * DCT 클러치 잔량 추이 (owner 12-10): the date, odometer and odd / even clutch life (Telemetry.DCT_LIFE_ODD / EVEN) kept as
 * one text value, a point a day at most and only when either side moved by 1 % or more since the last point; the first
 * value is the first point. "20261210 123456 43 48;" per point (km -1: no odometer then), the oldest dropped past MAX.
 * The car keeps it in 정비's store (KEY, out of the settings backup like the other 정비 records), the phone in its prefs
 * from the values the car sends. A rise of JUMP or more between two points reads as a clutch replaced. No Android.
 */
public final class ClutchLife {
    private ClutchLife(){}
    public static final String KEY="maint_clutch_life";
    /** ponytail: 500 points is decades of 1 % steps; past it the oldest go. */
    static final int MAX=500;
    public static final int JUMP=10;

    /** A parsed log, oldest first. */
    public static final class Log {
        public final int n;public final int[] day,odd,even;public final int[] km;
        Log(int n){this.n=n;day=new int[n];odd=new int[n];even=new int[n];km=new int[n];}
        /** Point i is higher than the one before by JUMP or more on either side: the clutch (or the TCU) was replaced. */
        public boolean replaced(int i){return i>0&&i<n&&(odd[i]-odd[i-1]>=JUMP||even[i]-even[i-1]>=JUMP);}
    }
    public static final Log EMPTY=new Log(0);

    public static Log parse(String s){
        if(s==null||s.length()==0)return EMPTY;
        String[] pts=s.split(";");Log l=new Log(pts.length);int n=0;
        for(String p:pts){String[] f=p.trim().split(" ");if(f.length!=4)continue;
            try{l.day[n]=Integer.parseInt(f[0]);l.km[n]=Integer.parseInt(f[1]);l.odd[n]=Integer.parseInt(f[2]);l.even[n]=Integer.parseInt(f[3]);n++;}
            catch(NumberFormatException e){/* a broken point is skipped */}}
        if(n==l.n)return l;
        Log o=new Log(n);System.arraycopy(l.day,0,o.day,0,n);System.arraycopy(l.km,0,o.km,0,n);System.arraycopy(l.odd,0,o.odd,0,n);System.arraycopy(l.even,0,o.even,0,n);return o;
    }

    private static boolean ok(float v){return !Float.isNaN(v)&&v>=0&&v<=100;}

    /** Remembers the last point so a tick only compares numbers; the stored text is read once and on a new point. */
    public static final class Recorder {
        private boolean loaded;private int day=-1,odd,even;
        /** The log with today's point added, or null when none is due: both sides 0..100, and the first point, or a later
         *  day with a side 1 or more away from the last point. stored: the log as kept now. */
        public String feed(String stored,int today,float km,float o,float e){
            if(!ok(o)||!ok(e))return null;
            int oi=Math.round(o),ei=Math.round(e);
            if(!loaded){loaded=true;Log l=parse(stored);if(l.n>0){day=l.day[l.n-1];odd=l.odd[l.n-1];even=l.even[l.n-1];}}
            if(day>=0&&(today<=day||Math.abs(oi-odd)<1&&Math.abs(ei-even)<1))return null;
            String s=stored==null?"":stored;
            int cut=0,count=0;for(int i=0;i<s.length();i++)if(s.charAt(i)==';')count++;
            for(;count>=MAX;count--)cut=s.indexOf(';',cut)+1;
            day=today;odd=oi;even=ei;
            return s.substring(cut)+today+" "+(Float.isNaN(km)||km<=0?-1:Math.round(km))+" "+oi+" "+ei+";";
        }
    }
}
