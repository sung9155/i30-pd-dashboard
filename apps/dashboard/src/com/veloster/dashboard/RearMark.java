// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.dashboard;

import com.veloster.diagnostics.CarCrash;
import com.veloster.diagnostics.Report;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;

/**
 * 후방 보기 → why the app went (owner 12-31): a file that lies there while the camera is ours, and the two records the crash records'
 * way takes to the phone and the QR. One without the other: the app ended itself (ended), or was gone with the window up (gone:
 * killed, or a native crash, which leave no record of their own). No Android: host-tested (RearWaitTest).
 */
final class RearMark {
    static final String FILE="rear-open";
    private static final String GONE="후방 보기 중 앱이 사라짐",ENDED="후방 카메라가 반납되지 않아 앱을 끝냄";
    private RearMark(){}
    /** This start of the head unit; null when it cannot be read, then nothing is said to be gone. */
    static String boot(){try{String s=Report.read(new File("/proc/sys/kernel/random/boot_id")).trim();return s.isEmpty()?null:s;}catch(IOException e){return null;}}
    /** installed: the package's last update; wall: when the window opened, also what tells one opening from another. */
    static void put(File dir,String boot,long installed,int pid,long wall)throws IOException{
        if(dir==null||boot==null)return;
        dir.mkdirs();Report.write(new File(dir,FILE),boot+"\n"+installed+"\n"+pid+"\n"+wall+"\n");}
    static void clear(File dir){if(dir!=null)new File(dir,FILE).delete();}
    /** {pid, wall} of a window that never closed: the same start of the head unit, the same installation, its process gone (proc:
     *  /proc/PID/cmdline is not pkg's), no record of its end yet. Otherwise null. */
    static String[] gone(File dir,String boot,long installed,File proc,String pkg){
        String[] m;try{m=Report.read(new File(dir,FILE)).split("\n");}catch(IOException e){return null;}
        if(m.length!=4)return null;   // cut off while written
        if(!m[0].equals(boot)||!m[1].equals(String.valueOf(installed))||alive(proc,m[2],pkg))return null;
        for(File f:CarCrash.kept(dir))try{if(Report.read(f).contains(opened(m[3])))return null;}catch(IOException e){/* not that one */}
        return new String[]{m[2],m[3]};
    }
    static boolean alive(File proc,String pid,String pkg){try{return Report.read(new File(proc,pid+"/cmdline")).startsWith(pkg);}catch(IOException e){return false;}}
    private static String opened(String wall){return "opened "+wall;}

    /** The app ends itself. why: the window's reason to close, ms ago; by: what the camera could not wait for; stack: vn-rear's. */
    static String ended(long now,String version,long wall,String why,long ms,String by,StackTraceElement[] stack){
        return CarCrash.note(now,version,"vn-rear",Arrays.asList(ENDED,"RearEnd:"+RearGate.code(why)+":"+ms+"ms:"+RearGate.code(by),"  "+opened(String.valueOf(wall))),stack,null);}
    /** The system's own line that it was told to end the app (Android's settings, adb) after the window opened. log: threadtime lines. */
    static boolean stopped(java.util.List<String> log,String wall){
        String from;try{from=new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS",java.util.Locale.US).format(new java.util.Date(Long.parseLong(wall)));}catch(NumberFormatException e){return false;}
        for(String l:log)if(l.contains("Force stopping")&&l.contains("com.veloster.dashboard")&&l.compareTo(from)>0)return true;
        return false;}
    /** Written at the next start; now: that start. log: what logcat still has. */
    static String gone(long now,String version,String wall,java.util.List<String> log){
        long s=-1;try{s=(now-Long.parseLong(wall))/1000;}catch(NumberFormatException e){/* -1 */}
        return CarCrash.note(now,version,"vn-rear",Arrays.asList(GONE,"RearGone:opened_"+s+"s_ago","  "+opened(wall)),null,log);}
}
