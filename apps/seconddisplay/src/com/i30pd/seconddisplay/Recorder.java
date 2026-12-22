package com.i30pd.seconddisplay;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 주행 기록: every received line kept as "<wall ms> <line>" (the Pi's bt_engine_rx.py format), one file a connection,
 *  drive_yyyyMMdd_HHmmss.jsonl; old files go past a size or age limit; CSV out. Plain Java: host-tested. */
public final class Recorder {
    private final File dir;private Writer w;private File cur;
    /** A state line went in: a file without one (the link dropped before the car sent values) goes at stop. */
    private boolean any;
    /** When the writer was last flushed: the app killed with the file open (an update, the system) lost the writer's last
     *  8 KB and ended on half a line (Mi A1 12-11: three files cut at a 4 KB edge). */
    private long flushed;
    /** Flushed at most this often (ms): at most this much of a drive goes with the process. */
    public static final long FLUSH_MS=5000;
    /** A link back within this long of its drop goes on in the same file (owner 12-12: a drive was cut into a file a drop). */
    public static final long RESUME_MS=60000;
    /** When pause() closed the file (wall ms), -1: none to go on with. */
    private long pausedAt=-1;
    public Recorder(File dir){this.dir=dir;}
    public synchronized boolean on(){return w!=null;}
    public synchronized File current(){return cur;}
    /** A new file, or the paused one again when the link came back within RESUME_MS (the car's hello and labels lines go in
     *  again there: the replay, seek and CSV take a later labels line already). */
    public synchronized void start(long wallMs)throws IOException{
        boolean resume=w==null&&pausedAt>=0&&cur!=null&&cur.isFile()&&wallMs>=pausedAt&&wallMs-pausedAt<=RESUME_MS;
        stop();dir.mkdirs();
        if(!resume)cur=new File(dir,new java.text.SimpleDateFormat("'drive_'yyyyMMdd_HHmmss'.jsonl'",Locale.US).format(new java.util.Date(wallMs)));
        w=new OutputStreamWriter(new FileOutputStream(cur,true),"UTF-8");any=resume;flushed=wallMs;
    }
    /** The link dropped: the file ends as at stop(), kept to go on with by a start() within RESUME_MS. */
    public synchronized void pause(long wallMs){stop();if(cur!=null)pausedAt=wallMs;}
    public synchronized void line(long wallMs,String line){
        if(w==null)return;
        try{w.write(wallMs+" "+line+"\n");if(!any&&line.contains("\"v\":["))any=true;if(wallMs-flushed>=FLUSH_MS){w.flush();flushed=wallMs;}}catch(IOException e){stop();}   // the storage went away: stop quietly
    }
    /** Ends the file; one without a state line goes (a link that dropped at once left a 0-byte file each time, 12-09; one
     *  with only the hello and labels lines showed as an empty drive, owner 12-10). */
    public synchronized void stop(){pausedAt=-1;boolean was=w!=null;if(w!=null)try{w.close();}catch(IOException e){/* gone */}w=null;if(cur!=null&&(cur.length()==0||was&&!any)&&cur.delete())cur=null;}

    /** The recordings, newest first. */
    public static List<File> list(File dir){
        File[] f=dir.listFiles();if(f==null)return new ArrayList<File>();
        List<File> out=new ArrayList<File>();for(File x:f)if(x.isFile()&&x.getName().endsWith(".jsonl"))out.add(x);
        java.util.Collections.sort(out,new Comparator<File>(){public int compare(File a,File b){return b.getName().compareTo(a.getName());}});
        return out;
    }
    /** Deletes the oldest past maxBytes in all or older than maxAgeMs (0: no limit), never keep (the one being written).
     *  Returns how many went. */
    public static int prune(File dir,long maxBytes,long maxAgeMs,long now,File keep){
        List<File> l=list(dir);long total=0;int gone=0;
        for(File f:l){boolean old=maxAgeMs>0&&now-f.lastModified()>maxAgeMs;total+=f.length();
            if(!f.equals(keep)&&(old||f.length()==0||maxBytes>0&&total>maxBytes)&&f.delete())gone++;}   // 0 bytes: left by links that dropped at once (before stop() deleted them)
        return gone;
    }
    /** First and last time in the file (ms) and its lines; {0,0,0} when empty. */
    public static long[] span(File f)throws IOException{
        long first=0,last=0,n=0;BufferedReader r=reader(f);
        try{String l;while((l=r.readLine())!=null){long t=time(l);if(t<0)continue;if(n++==0)first=t;last=t;}}finally{r.close();}
        return new long[]{first,last,n};
    }
    /** First and last time (ms) from the file's head and tail only: the list shows many files of tens of MB (a span() of each
     *  read them all on the UI thread, 12-09). {0,0} when there is none. */
    public static long[] ends(File f)throws IOException{
        java.io.RandomAccessFile r=new java.io.RandomAccessFile(f,"r");
        try{long len=r.length();if(len==0)return new long[2];
            byte[] h=new byte[(int)Math.min(24,len)];r.readFully(h);long first=Math.max(0,time(new String(h,"ISO-8859-1")));
            long last=-1,pos=len;
            while(pos>0&&last<0){long from=Math.max(0,pos-65536);byte[] b=new byte[(int)(pos-from)];r.seek(from);r.readFully(b);
                for(int i=b.length-1;i>=-1&&last<0;i--){if(i>=0&&b[i]!=10)continue;if(i<0&&from>0)break;int st=i+1;if(st>=b.length)continue;
                    long t=time(new String(b,st,Math.min(b.length-st,24),"ISO-8859-1"));if(t>0)last=t;}
                pos=from;}
            return new long[]{first,Math.max(first,last)};}
        finally{r.close();}
    }
    /** The "<ms> " prefix, or -1. */
    public static long time(String l){int s=l.indexOf(' ');if(s<=0)return -1;try{return Long.parseLong(l.substring(0,s));}catch(NumberFormatException e){return -1;}}
    static BufferedReader reader(File f)throws IOException{return new BufferedReader(new InputStreamReader(new FileInputStream(f),"UTF-8"));}

    /** The state lines as CSV: time_ms, seconds from the start, shift, then a column per label (the file's labels line; a
     *  later labels line restarts nothing, its new labels just fill the same named columns). Returns the rows. */
    public static int toCsv(File in,Writer out)throws IOException{
        BufferedReader r=reader(in);Frame f=new Frame();String[] cols=null;int rows=0;long t0=-1;
        try{String l;
            while((l=r.readLine())!=null){boolean state=f.feed(l);
                if(cols==null&&f.labels()!=null){cols=f.labels();StringBuilder h=new StringBuilder("time_ms,t_s,shift");for(String c:cols)h.append(',').append(csv(c));out.write(h.append("\r\n").toString());}
                if(!state||cols==null)continue;
                long t=time(l);if(t0<0)t0=t;
                StringBuilder b=new StringBuilder().append(t).append(',').append(String.format(Locale.US,"%.3f",(t-t0)/1000.0)).append(',').append("true".equals(f.fields.get("shift"))?1:0);
                Map<String,Double> v=f.values;
                for(String c:cols){Double d=v.get(c);b.append(',');if(d!=null)b.append(d);}
                out.write(b.append("\r\n").toString());rows++;}
        }finally{r.close();}
        out.flush();return rows;
    }
    private static String csv(String s){return s.contains(",")||s.contains("\"")?"\""+s.replace("\"","\"\"")+"\"":s;}

    /** "397 KB", from 1 MB "4.1 MB", from 1 GB "1.2 GB". */
    public static String size(long b){
        if(b<1048576)return Math.max(b>0?1:0,(b+512)/1024)+" KB";
        double m=b/1048576.0;return m<1024?String.format(Locale.US,m<100?"%.1f MB":"%.0f MB",m):String.format(Locale.US,"%.1f GB",m/1024);
    }
    /** For the list: "12-07 14:41 · 1:15 · 397 KB" (1:09:59 from an hour, as the 재생 바). */
    public static String describe(File f){
        String n=f.getName();String when=n.length()>=20?n.substring(10,12)+"-"+n.substring(12,14)+" "+n.substring(15,17)+":"+n.substring(17,19):n;
        long[] s;try{s=ends(f);}catch(IOException e){s=new long[2];}
        char[] d=new char[12];
        return when+" · "+new String(d,0,ReplaySeek.dur(d,0,s[1]-s[0]))+" · "+size(f.length());
    }
}
