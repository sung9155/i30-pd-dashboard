package com.veloster.diagnostics;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** 오류 자동 첨부 (owner 12-11): the car app's crash (uncaught) and stall (main thread stuck, ANR) records, kept on the head
 *  unit and handed to the phone on connecting ({"crash":1,"l":[{"id":ms,"t":text}..]}, CarOutlet). The phone keeps the ones
 *  it has not had and the user picks what goes with 문제 신고 (ReportUi): nothing is sent from here.
 *  A record holds the time, the version, the thread, the stack (types and code places, no messages: ErrorLog's rule) and the app's own last log lines, scrubbed and ASCII only (Korean text there can be a place or a track name).
 *  Plain Java (tests/CarCrashTest.java); also the masking 로그 저장 (My Apps, SupportLog) uses. */
public final class CarCrash {
    private CarCrash(){}
    /** Records kept (the oldest goes first) and their age limit: one 5 × CHARS line to the phone at most. */
    public static final int KEEP=5,CHARS=3000,LOG_LINES=15;
    public static final long MAX_AGE_MS=30L*24*3600*1000;
    /** The main thread unanswered this long is a stall (the system's input ANR is 5 s). */
    public static final long STALL_MS=6000;
    public static final String CRASH="앱 꺼짐",STALL="앱 멈춤";

    // ---- scrub (one place: this record and 로그 저장) ----
    private static final Pattern PRIVATE_TAG=Pattern.compile("(?i)\\s[VDIWEF]\\s+[^:]*(pbap|phonebook|contact|calllog|sms|mms|bluetoothmap|message)[^:]*:");
    private static final Pattern EMAIL=Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern PHONE=Pattern.compile("(?<![0-9.])(\\+?82[- ]?|0)[0-9]{1,2}[- ]?[0-9]{3,4}[- ]?[0-9]{4}(?![0-9])");
    private static final Pattern MAC=Pattern.compile("(?i)\\b([0-9a-f]{2}:){5}[0-9a-f]{2}\\b");
    // ponytail: any number with 4+ decimals is treated as a coordinate (a GPS fix has 5+); also hides rare long timings
    private static final Pattern COORD=Pattern.compile("-?[0-9]{1,3}\\.[0-9]{4,}");
    /** A log line with what could identify a person masked: coordinates, phone numbers, mail and Bluetooth addresses; null
     *  (drop it) for contacts / message / phonebook tags. */
    public static String scrub(String line){
        if(PRIVATE_TAG.matcher(line).find())return null;
        line=EMAIL.matcher(line).replaceAll("***@***");
        line=MAC.matcher(line).replaceAll("XX:XX:XX:XX:XX:XX");
        line=COORD.matcher(line).replaceAll("#.####");
        return PHONE.matcher(line).replaceAll("***-****-****");
    }
    /** scrub, and null for anything not plain ASCII (a Korean place, road or track name). */
    public static String plain(String line){
        if(line==null)return null;
        for(int i=0;i<line.length();i++){char c=line.charAt(i);if(c>126||c<32&&c!='\t')return null;}
        return scrub(line);
    }
    /** logcat -v threadtime: "12-06 15:30:12.345  1234  1250 I Tag: text": the pid (third field) is one of pids, or the line
     *  names one of our packages (crashes, ActivityManager start / died lines). */
    public static boolean ours(String line,java.util.Collection<String> pids){
        if(line.contains("com.veloster."))return true;
        // the third field by index, no split: logcat -d gives tens of thousands of lines (12-07 car: 31 GCs while saving)
        int i=0,n=line.length();
        for(int f=0;f<2;f++){while(i<n&&line.charAt(i)<=' ')i++;while(i<n&&line.charAt(i)>' ')i++;}
        while(i<n&&line.charAt(i)<=' ')i++;
        int e=i;while(e<n&&line.charAt(e)>' ')e++;
        if(e==i)return false;
        for(String p:pids)if(p.length()==e-i&&line.regionMatches(i,p,0,e-i))return true;
        return false;
    }

    // ---- the record ----
    /** One record, CHARS at most. stack: the error's (crash) or the main thread's (stall); log: the process's logcat lines,
     *  oldest first (the last LOG_LINES plain ones are kept). */
    public static String text(long wall,String kind,String version,String thread,Throwable error,StackTraceElement[] stack,List<String> log){return text(wall,kind,version,thread,error,stack,log,null);}
    /** link: the phone link's last tries (LinkRetry.lines: result and CarPlay), null when none. */
    public static String text(long wall,String kind,String version,String thread,Throwable error,StackTraceElement[] stack,List<String> log,List<String> link){
        StringBuilder b=new StringBuilder();
        b.append(kind).append(' ').append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US).format(new java.util.Date(wall)))
         .append(" · ").append(version).append(" · ").append(thread).append('\n');
        if(error!=null){
            Throwable c=error;
            for(int depth=0;c!=null&&depth<3;depth++){
                b.append(depth==0?"":"Caused by: ").append(c.getClass().getName()).append('\n');   // no message: it can carry a title or a path (ErrorLog's rule)
                frames(b,c.getStackTrace(),depth==0?14:6);
                Throwable next=c.getCause();if(next==c)break;c=next;
            }
        }else frames(b,stack,20);
        return tail(b,log,link);
    }
    /** A stall's record. why: StallWatch's lines, under the first line, so they stay however short the text is cut; a, b: the main
     *  thread's stack and the one 1 s later (null: it had answered). The first line is what older phone apps and QrReport read. */
    static String stall(long wall,long ms,String version,List<String> why,StackTraceElement[] a,StackTraceElement[] b,List<String> log,List<String> link){
        String t=text(wall,STALL+" "+ms/1000+"s",version,"main",null,null,null);StringBuilder s=new StringBuilder(t);
        for(String l:why){l=plain(l);if(l!=null)s.append(l).append('\n');}
        frames(s,a,20);
        if(b!=null)if(same(a,b))s.append("-- 1 s later: the same --\n");else{s.append("-- 1 s later --\n");frames(s,b,8);}
        return tail(s,log,link);
    }
    /** The app went without an exception (후방 보기, RearMark). lines: under the first line, our own words; QrReport takes the last one
     *  that does not begin with two spaces for the error's name. stack, log: null when there is none. */
    public static String note(long wall,String version,String thread,List<String> lines,StackTraceElement[] stack,List<String> log){
        StringBuilder s=new StringBuilder(text(wall,CRASH,version,thread,null,null,null));
        for(String l:lines)s.append(l).append('\n');
        frames(s,stack,20);
        return tail(s,log,null);
    }
    private static boolean same(StackTraceElement[] a,StackTraceElement[] b){
        if(a==null||a.length!=b.length)return false;
        for(int i=0;i<a.length;i++)if(!a[i].equals(b[i]))return false;
        return true;
    }
    /** The link and log lines, the newest log lines that still fit. */
    private static String tail(StringBuilder b,List<String> log,List<String> link){
        if(link!=null&&!link.isEmpty()){b.append("-- phone link --\n");for(String l:link)b.append(l).append('\n');}
        if(log!=null){
            List<String> keep=new ArrayList<String>();int room=CHARS-b.length()-12;
            for(int i=log.size()-1;i>=0&&keep.size()<LOG_LINES;i--){String l=plain(log.get(i));if(l==null)continue;if(l.length()>200)l=l.substring(0,200);if((room-=l.length()+1)<0)break;keep.add(0,l);}
            if(!keep.isEmpty()){b.append("-- log --\n");for(String l:keep)b.append(l).append('\n');}
        }
        return b.length()>CHARS?b.substring(0,CHARS-2)+"…\n":b.toString();
    }
    private static void frames(StringBuilder b,StackTraceElement[] s,int max){
        if(s==null)return;
        for(int i=0;i<s.length&&i<max;i++)b.append("  at ").append(s[i]).append('\n');
        if(s.length>max)b.append("  … ").append(s.length-max).append('\n');
    }

    // ---- kept on the car ----
    private static File[] records(File dir){
        File[] l=dir==null?null:dir.listFiles(new java.io.FilenameFilter(){public boolean accept(File d,String n){return n.startsWith("car-")&&n.endsWith(".txt");}});
        if(l==null)return new File[0];
        Arrays.sort(l,new java.util.Comparator<File>(){public int compare(File a,File b){long x=id(a),y=id(b);return x<y?-1:x>y?1:0;}});
        return l;
    }
    /** The record's time in its name (car-<ms>.txt), 0 when not one. */
    static long id(File f){String n=f.getName();try{return Long.parseLong(n.substring(4,n.length()-4));}catch(RuntimeException e){return 0;}}
    /** Writes a record (car-<wall>.txt) and keeps the newest KEEP; never throws (the process may be going down). */
    public static void keep(File dir,long wall,String text){
        try{if(!dir.isDirectory()&&!dir.mkdirs())return;
            Report.write(new File(dir,"car-"+wall+".txt"),text);
            File[] l=records(dir);for(int i=0;i<l.length-KEEP;i++)l[i].delete();}
        catch(Throwable ignored){/* best effort */}
    }
    /** The outlet's line, newest first, records older than MAX_AGE_MS dropped from the disk; null when none. */
    public static String outLine(File dir,long now){
        File[] l=records(dir);StringBuilder b=new StringBuilder("{\"crash\":1,\"l\":[");int n=0;
        for(int i=l.length-1;i>=0;i--){
            long id=id(l[i]);if(now-id>MAX_AGE_MS){l[i].delete();continue;}
            String t;try{t=Report.read(l[i]);}catch(java.io.IOException e){continue;}
            if(n++>0)b.append(',');
            b.append("{\"id\":").append(id).append(",\"t\":").append(q(t)).append('}');
        }
        return n==0?null:b.append("]}").toString();
    }
    // ---- kept on the phone (ReportUi) ----
    /** The phone's copy of a car line's records: the ones newer than seen go into dir as car-<id>.txt (the newest KEEP*2 kept);
     *  returns the newest id had, the next seen. ponytail: newest-id watermark; a head unit clock set back hides records
     *  until it passes the old time again (a set of ids if that happens). */
    public static long take(File dir,List<java.util.Map<String,Object>> l,long seen){
        long top=seen;
        if(l!=null)for(java.util.Map<String,Object> m:l){
            Object id=m.get("id"),t=m.get("t");if(!(id instanceof Number)||!(t instanceof String))continue;
            long i=((Number)id).longValue();if(i<=seen)continue;
            try{if(!dir.isDirectory()&&!dir.mkdirs())return seen;Report.write(new File(dir,"car-"+i+".txt"),Report.mask((String)t));}
            catch(java.io.IOException e){continue;}
            if(i>top)top=i;
        }
        File[] k=records(dir);for(int i=0;i<k.length-KEEP*2;i++)k[i].delete();
        return top;
    }
    /** 신고 뒤 삭제 (owner 12-11): the records up to id to (car-<id>.txt) deleted, on the phone after a report went and on
     *  the car by the phone's clearLine; how many went. */
    public static int clear(File dir,long to){int n=0;for(File f:records(dir))if(id(f)<=to&&f.delete())n++;return n;}
    /** The phone's command to the car (CarOutlet.command): its records up to to are gone from the phone, delete them there. */
    public static String clearLine(long to){return "{\"cmd\":\"crashclr\",\"to\":"+to+"}";}
    /** The records in dir, oldest first. */
    public static File[] kept(File dir){return records(dir);}
    /** A record's short name for the pick list: its first line up to the version ("꺼짐 2026-12-11 14:03:22"). */
    public static String title(String text){
        int n=text.indexOf('\n');String h=n<0?text:text.substring(0,n);int v=h.indexOf(" · ");return v<0?h:h.substring(0,v);
    }
    static String q(String s){
        StringBuilder b=new StringBuilder("\"");
        for(int i=0;i<s.length();i++){char c=s.charAt(i);
            if(c=='"'||c=='\\')b.append('\\').append(c);else if(c=='\n')b.append("\\n");else if(c=='\t')b.append("\\t");else if(c>=0x20)b.append(c);}
        return b.append('"').toString();
    }
}
