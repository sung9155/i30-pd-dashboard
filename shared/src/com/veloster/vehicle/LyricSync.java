package com.veloster.vehicle;

/**
 * 가사 싱크 (owner 12-12; 12-30 두 가지): 모든 곡 (all, ALL_KEY, one whole number of ms) and 이 곡 (per track), added up in one place,
 * get(Snapshot), so every screen with lyrics takes both; neither ever changes the other. Per track, how far the synced lyrics run ahead (+, 빠르게) or behind (-, 느리게) the song, in ms,
 * set on the 음악 screen's own settings (MusicCluster). Key: ArtCache.key(artist, title) and the length in seconds. Saved as
 * one string in pit_vehicle_ui (KEY, "key=ms;key=ms", oldest first, at most MAX), so the settings path syncs it both ways
 * (CarOutlet.SYNC to the phone, RemoteEdits back). No Android.
 */
public final class LyricSync {
    public static final String KEY="lyric_sync",ALL_KEY="lyric_sync_all";
    public static final int STEP=500,LIMIT=30000,MAX=100;
    private static final java.util.LinkedHashMap<String,Integer> M=new java.util.LinkedHashMap<String,Integer>();
    private LyricSync(){}
    private static volatile int all;
    /** False on a phone whose car does not know 모든 곡 (an older version: its settings line has no ALL_KEY): no offset here
     *  either, or the two would show other lines (RemoteConfig). */
    static volatile boolean allOn=true;
    public static int all(){return allOn?all:0;}
    public static void setAll(int ms){all=clamp(ms);}
    private static int clamp(int ms){return Math.max(-LIMIT,Math.min(LIMIT,ms));}

    public static String key(String artist,String title,long durMs){
        return (ArtCache.key(artist,title)+"|"+Math.max(0,Math.round(durMs/1000.0))).replace('\n','|').replace(';',',').replace('=','-');}
    /** The playing track's key, made again only when its strings or length change (ENGINE_UI_RULES 3-4: no allocation a frame;
     *  a snapshot's strings stay the same objects while a track plays). */
    public static synchronized String key(MediaState.Snapshot m){
        if(m.artist!=kA||m.title!=kT||m.durationMs!=kD){kA=m.artist;kT=m.title;kD=m.durationMs;kK=key(kA,kT,kD);}
        return kK;
    }
    private static String kA,kT,kK;private static long kD;
    public static synchronized int get(String k){Integer v=M.get(k);return v==null?0:v;}
    /** The offset for a track's lyrics, 모든 곡 + 이 곡: only synced ones (plain lyrics have no times to move). */
    public static int get(MediaState.Snapshot m){return m==null||m.lyrics==null||m.lyrics.plain?0:all()+get(key(m));}
    public static synchronized void set(String k,int ms){
        ms=clamp(ms);M.remove(k);if(ms!=0)M.put(k,ms);   // the newest last
        while(M.size()>MAX)M.remove(M.keySet().iterator().next());
    }
    /** The phone: its edits the car has not taken yet over the car's values (RemoteConfig.apply), null none. */
    public static void waiting(Object songs,Object every){
        if(songs instanceof String)load((String)songs);if(every instanceof Integer)setAll((Integer)every);}
    public static synchronized String save(){
        StringBuilder b=new StringBuilder();for(java.util.Map.Entry<String,Integer> e:M.entrySet()){if(b.length()>0)b.append(';');b.append(e.getKey()).append('=').append(e.getValue());}
        return b.toString();
    }
    /** The saved string back (a bad entry is skipped). */
    public static synchronized void load(String s){
        M.clear();if(s==null)return;
        for(String e:s.split(";")){int i=e.lastIndexOf('=');if(i<=0)continue;
            try{int v=Integer.parseInt(e.substring(i+1).trim());if(v!=0)M.put(e.substring(0,i),clamp(v));}catch(NumberFormatException x){/* skipped */}}
        while(M.size()>MAX)M.remove(M.keySet().iterator().next());
    }
    /** A string the phone may send (RemoteEdits): short enough and every entry key=whole ms. */
    public static boolean ok(String s){
        if(s==null||s.length()>MAX*160)return false;if(s.isEmpty())return true;
        for(String e:s.split(";")){int i=e.lastIndexOf('=');if(i<=0)return false;try{Integer.parseInt(e.substring(i+1).trim());}catch(NumberFormatException x){return false;}}
        return true;
    }
    /** "+0.5초" / "-1.0초" / "0.0초". */
    public static String text(int ms){return (ms>0?"+":ms<0?"-":"")+Math.abs(ms)/1000+"."+Math.abs(ms)%1000/100+com.veloster.i18n.UiText.t("초");}
}
