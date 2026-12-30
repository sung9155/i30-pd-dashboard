package com.veloster.vehicle;

/** 마지막 화면 (speed_start, owner 12-20): the page the dashboard was left on, drawn as it opens before any car value ('—'),
 *  kept at the stop (files/last_shot: a header, then RGB 565 pixels) and put up as the window's background at the next
 *  start, before the dashboard is built; its first frame covers it. A picture of other settings is never shown: the key
 *  is the screen, the language, the build, day / night and the settings the phone follows (CarOutlet.synced, the ones a
 *  drive moves left out). No file, another key or another size: the start is as before (a black window). */
public final class LastShot {
    private LastShot(){}
    public static final String FILE="last_shot";
    static final int MAGIC=0x4c53484f,VERSION=1;
    /** Synced keys a drive or a song changes: not the picture's. */
    static final String[] MOVING={"speed_cal_ratio","speed_cal_samples","dyno_mass","dyno_k","dyno_sheet","dyno_pin",LyricSync.KEY,LyricSync.ALL_KEY};
    private static Telemetry.Sample[] blank;
    /** Every value never received, as a fresh start has them. */
    static synchronized Telemetry.Sample[] blank(){
        if(blank==null){blank=new Telemetry.Sample[Telemetry.LABELS.length];for(int i=0;i<blank.length;i++)blank[i]=new Telemetry.Sample(0f,false,false,false,false,Long.MAX_VALUE);}
        return blank;
    }
    /** The picture's key: pit_vehicle_ui's synced values (not the moving ones), the screen, the language as saved, the build. */
    public static int key(java.util.Map<String,?> ui,String language,long build,boolean night){
        java.util.TreeMap<String,Object> m=new java.util.TreeMap<String,Object>();
        if(ui!=null)for(java.util.Map.Entry<String,?> e:ui.entrySet()){String k=e.getKey();
            if(CarOutlet.synced(k)&&!moving(k)&&e.getValue()!=null)m.put(k,e.getValue());}
        Object scr=ui==null?null:ui.get("cluster_screen");
        int h=m.toString().hashCode();h=h*31+(scr==null?-1:scr.hashCode());h=h*31+(language==null?0:language.hashCode());
        h=h*31+(int)(build^(build>>>32));h=h*31+(night?1:0);
        return h;
    }
    /** A kept picture's side by its key: 1 night, 0 day, -1 other settings (day: this start's key for the day). The file is read
     *  before the car has said which it is; the picture shows only if that agrees (VehicleDash.shotPick). */
    static int side(int kept,int day){return kept==day?0:kept==day+1?1:-1;}   // key adds the night last
    private static boolean moving(String k){for(String x:MOVING)if(x.equals(k))return true;return false;}
}
