package com.veloster.vehicle;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 설정 → 진단 → 시험 기록 지우기: what car tests leave on the head unit that this app may delete. Only by name, never a
 * whole folder: in the navi storage's i30dashboard folder the method traces (dash-*.trace, up to 64 MB each, and the
 * trace.go trigger), the rear view's log (rear_view*.log), the cruise and lane log (scc_lane*.log), the play position log (media_pos*.log) and the oil-temperature log of an old test build (ecu_temp.csv); in the app's own folder the small
 * error log (diagnostics/errors*.log). settings.txt (설정 백업), the records in the preferences and vndashboard/ (navi
 * backups, already kept to 2) are never on this list. /data/local/tmp (the Pi's jars) belongs to the shell user: the
 * app cannot delete there, `carpi.sh clean` does. Plain Java (host-tested).
 */
public final class TestFiles {
    private TestFiles(){}
    /** A method trace kept beside the newest ones at most (the Pi pulls a trace within 20 s and deletes it). */
    public static final int KEEP_TRACES=2;

    public static boolean isTest(String name){
        return name.equals("trace.go")||name.equals("ecu_temp.csv")||name.equals("carplay_dest.log")||name.equals("rear_view.log")||name.equals("rear_view.1.log")||name.equals(CruiseLane.FILE)||name.equals(CruiseLane.OLD)||name.equals(MediaLog.FILE)||name.equals(MediaLog.OLD)||name.startsWith("dash-")&&name.endsWith(".trace");
    }
    private static boolean isLog(String name){return name.equals("errors.log")||name.equals("errors.previous.log");}

    /** The files to delete: test leftovers in sdDir (navi storage/i30dashboard) and the error logs in diagDir. */
    public static List<File> list(File sdDir,File diagDir){
        List<File> out=new ArrayList<File>();
        add(out,sdDir,false);add(out,diagDir,true);
        return out;
    }
    private static void add(List<File> out,File dir,boolean logs){
        String[] names=dir==null?null:dir.list();if(names==null)return;
        Arrays.sort(names);
        for(String n:names){File f=new File(dir,n);if(f.isFile()&&(logs?isLog(n):isTest(n)))out.add(f);}
    }
    public static long size(List<File> files){long s=0;for(File f:files)s+=f.length();return s;}
    /** Deletes them; the bytes freed. */
    public static long delete(List<File> files){long s=0;for(File f:files){long n=f.length();if(f.delete())s+=n;}return s;}

    /** Before a new trace: the older traces beyond the newest keep-1 go, so a trace the Pi never pulled cannot pile up. */
    public static void pruneTraces(File dir,int keep){
        File[] all=dir.listFiles();if(all==null)return;
        List<File> traces=new ArrayList<File>();
        for(File f:all)if(f.isFile()&&f.getName().startsWith("dash-")&&f.getName().endsWith(".trace"))traces.add(f);
        java.util.Collections.sort(traces,new java.util.Comparator<File>(){public int compare(File a,File b){return Long.compare(b.lastModified(),a.lastModified());}});
        for(int i=Math.max(0,keep-1);i<traces.size();i++)traces.get(i).delete();
    }
    /** "12.3 MB" / "420 KB" for the dialog. */
    public static String mb(long bytes){
        return bytes>=1<<20?String.format(java.util.Locale.US,"%.1f MB",bytes/1048576.0):((bytes+1023)>>10)+" KB";
    }
}
