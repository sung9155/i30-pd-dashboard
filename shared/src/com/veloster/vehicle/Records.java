package com.veloster.vehicle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;

/** 기록실: the best few acceleration runs and circuit laps, kept across drives. A list is plain text, best first
 *  ("6.830@2026-11-18,7.010@2026-11-20", seconds), one per kind, so the store is a string per key. No Android here: the
 *  dashboard hands in the store (VehicleDash); on the host and before that, add() does nothing. */
public final class Records {
    public static final int KEEP=5;
    /** Where the lists live (SharedPreferences in the app). */
    public interface Store{String get(String key);void put(String key,String list);void clear();}
    private static volatile Store store;
    private static final HashMap<String,String[]> CACHE=new HashMap<String,String[]>();   // the records screen asks every frame
    private Records(){}

    public static void store(Store s){boolean first=store==null&&s!=null;synchronized(CACHE){store=s;CACHE.clear();}if(first)CircuitTrack.NOW.stored();}
    public static String runKey(int run){return "run_"+run;}
    /** 100-0 braking distance (m) and its time (s), and the 400 m time (s): each a list of its own, smaller is better. */
    public static final String BRAKE="brake_100",BRAKE_TIME="brake_100_s",QUARTER="quarter_400";
    /** 기록's five kinds, in its order (RecordsRenderer; CarSums sends their best). */
    static final String[] SHOWN={runKey(0),runKey(1),runKey(2),BRAKE,QUARTER};
    /** 201 m (1/8 mile) from a stop, seconds (owner 12-18: the 드래그 screen's distance, timed by DriveStats). */
    public static final String EIGHTH="eighth_201";
    /** 다운시프트 맞춤 (owner 12-19 C3): a drive's average |REV| (rpm), smaller is better, with "맞춤 / 다운시프트" after its date. */
    public static final String DOWN="down_err2";   // 2: 12-19 drives before the DCT fix kept the gap (±500 ~ 700, 0 %), not a match
    /** By the circuit's name, not its index: the list of circuits can grow or be reordered. */
    public static String lapKey(String circuit){return "lap_"+circuit;}

    /** The list with the value added in its place (smaller is better) and the best KEEP kept; NaN or <= 0 changes nothing. */
    public static String insert(String list,float value,String date){
        if(list==null)list="";
        if(Float.isNaN(value)||value<=0)return list;
        ArrayList<String> e=new ArrayList<String>();
        if(list.length()>0)for(String x:list.split(","))e.add(x);
        int at=0;while(at<e.size()&&value(e.get(at))<=value)at++;   // a tie keeps the older record first
        e.add(at,String.format(Locale.US,"%.3f@%s",value,date));
        StringBuilder b=new StringBuilder();
        for(int i=0;i<Math.min(KEEP,e.size());i++)b.append(i==0?"":",").append(e.get(i));
        return b.toString();
    }
    public static float value(String entry){try{return Float.parseFloat(entry.substring(0,entry.indexOf('@')));}catch(RuntimeException x){return Float.NaN;}}
    public static String date(String entry){int i=entry.indexOf('@');return i<0?"":entry.substring(i+1);}

    /** A kind's records, best first; empty when there are none (or no store). */
    public static String[] entries(String key){
        if(Example.on())return NONE;
        synchronized(CACHE){
            String[] e=CACHE.get(key);
            if(e==null){Store s=store;String l=s==null?null:s.get(key);e=l==null||l.length()==0?new String[0]:l.split(",");CACHE.put(key,e);}
            return e;
        }
    }
    /** Lists are kept here (the car; the phone has no store). */
    private static final String[] NONE=new String[0];
    static boolean kept(){return Example.on()||store!=null;}
    /** The phone: the car's best of a kind (CarSums) as its one entry, without a date. */
    static void fromCar(String key,double v){
        synchronized(CACHE){if(store!=null||Float.compare((float)v,best(key))==0)return;
            CACHE.put(key,Double.isNaN(v)?new String[0]:new String[]{String.format(Locale.US,"%.3f@",v)});}
    }
    public static float best(String key){String[] e=entries(key);return e.length==0?Float.NaN:value(e[0]);}
    /** A finished run or lap, seconds; saved only when it makes the list. */
    public static void add(String key,float seconds){add(key,seconds,null);}
    /** The same with a note after the date ("7/10"): shown with it, no ',' or '@' in it. */
    public static void add(String key,float seconds,String note){
        synchronized(CACHE){
            Store s=store;if(s==null)return;
            String old=s.get(key);if(old==null)old="";
            String d=new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new java.util.Date());
            String now=insert(old,seconds,note==null?d:d+" "+note.replace(",","").replace("@",""));
            if(!now.equals(old)){s.put(key,now);CACHE.remove(key);}
        }
    }
    /** A text of its own beside the lists (LapLog); "" without one or a store. */
    static String raw(String key){Store s=store;String v=s==null?null:s.get(key);return v==null?"":v;}
    static void put(String key,String text){Store s=store;if(s!=null)s.put(key,text);}
    public static void clear(){synchronized(CACHE){Store s=store;if(s!=null)s.clear();CACHE.clear();}}
}
