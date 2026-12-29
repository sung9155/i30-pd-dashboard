package com.i30pd.seconddisplay;

import com.veloster.vehicle.SettingsBackup;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * 차 설정 백업 on the phone: the car's whole settings (SettingsBackup JSON, as its USB export) kept as dated files
 * (car_settings_yyyyMMdd_HHmmss.json, newest first), checked before one goes back to the car. No Android: host-tested.
 */
public final class BackupStore {
    private BackupStore(){}
    static final String PREFIX="car_settings_";
    /** The longest line a car takes (bytes, CarOutlet.LINE_MAX) when its hello does not say: before 12-26 it dropped a longer one
     *  without a word, and a restore is one line. Only for sending: a backup of any size is kept. */
    public static final int OLD_LINE=16384;
    /** The hello's "line" (null: an older car). */
    public static int carLine(String hello){try{return Math.max(OLD_LINE,Integer.parseInt(hello));}catch(NumberFormatException e){return OLD_LINE;}}
    /** Whether the restore of this backup fits a car's line of max bytes (100: the command around it). */
    public static boolean fits(String json,int max){
        try{return Edits.oneLine(json).getBytes("UTF-8").length+100<=max;}catch(java.io.UnsupportedEncodingException e){throw new IllegalStateException(e);}}
    /** The backup in the car's answer ({"ack":"edit",..,"state":"backup",..,"backup":{..}}), its JSON as sent; else null. */
    public static String extract(String line){
        if(line==null||!line.startsWith("{\"ack\":\"edit\"")||!line.contains("\"state\":\"backup\""))return null;
        int i=line.indexOf(",\"backup\":");if(i<0||!line.endsWith("}"))return null;
        String j=line.substring(i+10,line.length()-1);
        return check(j)==null?j:null;
    }
    /** Why this text cannot go back to the car (null: it can): JSON, a settings object the import takes. */
    public static String check(String json){
        try{Map<String,Object> m=SettingsBackup.parseJson(json);SettingsBackup.imported(m,new TreeMap<String,Map<String,?>>());}
        catch(RuntimeException e){return "형식 오류";}
        return null;
    }
    public static String name(long wall){
        java.text.SimpleDateFormat f=new java.text.SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US);return PREFIX+f.format(new java.util.Date(wall))+".json";
    }
    /** The saved backups, newest first. */
    public static List<File> list(File dir){
        File[] fs=dir.listFiles();List<File> out=new ArrayList<File>();if(fs==null)return out;
        Arrays.sort(fs);for(int i=fs.length-1;i>=0;i--)if(fs[i].getName().startsWith(PREFIX)&&fs[i].getName().endsWith(".json"))out.add(fs[i]);
        return out;
    }
    public static File save(File dir,String json,long wall)throws IOException{dir.mkdirs();File f=new File(dir,name(wall));SettingsBackup.write(f,json);return f;}
    /** "2026-12-08 14:03" from a file's name. */
    public static String when(File f){String n=f.getName();if(n.length()<PREFIX.length()+15)return n;String d=n.substring(PREFIX.length());
        return d.substring(0,4)+"-"+d.substring(4,6)+"-"+d.substring(6,8)+" "+d.substring(9,11)+":"+d.substring(11,13);}
}
