package com.veloster.vehicle;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/** 최고값 이어 가기 (owner 12-25; 기록's 12-26): this drive's peaks (Peaks, power and torque in them) and 기록's runs and peaks
 *  (DriveStats.numbers) in one small file, so the app started
 *  again on the way goes on with them. Only for the same boot (the kernel's boot id: elapsedRealtime starts over with it) and
 *  within Peaks.IDLE_MS of the last reading; anything else, a broken file too, is a new drive without a word.
 *  Looked at once a minute and written only when a peak changed; one that stays gets its time renewed every SEEN_MS, else a
 *  long steady drive would look like a gap. At once: after a finished run (0→100 …), 최고값 지우기 / MAX 지움, when the car data stops, at ACC off and
 *  on the way out of a crash. Every read and write on this class's own thread, never the main one.
 *  Plain Java: host-tested (PeakStoreTest). */
final class PeakStore {
    static final long EVERY_MS=60000,SEEN_MS=300000;
    /** Reads the boot id, on the store's thread; "" when it cannot: nothing is kept then. */
    interface Boot{String id();}
    private final ExecutorService io=Executors.newSingleThreadExecutor(new ThreadFactory(){
        public Thread newThread(Runnable r){Thread t=new Thread(r,"peak-store");t.setDaemon(true);return t;}});
    private final File file;private final DriveStats stats;
    private volatile String boot="";private volatile boolean loaded;
    // main thread (and, before loaded, the store's)
    private int resets,done;private long lookedAt=Long.MIN_VALUE/2,seen=Long.MIN_VALUE/2;private String line="";
    volatile int writes;   // for the test
    /** Peaks taken up from the file: how old their last reading was (ms), -1 none (VehicleDash's log line, once). */
    volatile long wentOn=-1;

    /** Main thread, once a process, when the car data starts. */
    PeakStore(File file,DriveStats stats,final Boot b,final long now){
        this.file=file;this.stats=stats;done=stats.done;resets=Peaks.resets();
        io.execute(new Runnable(){public void run(){try{load(b.id(),now);}catch(RuntimeException e){/* a new drive */}loaded=true;}});
    }
    private void load(String id,long now){
        boot=id==null?"":id;String s=read(file);if(s==null||boot.isEmpty())return;
        String[] l=s.split("\n");if(l.length!=5||!l[0].equals(crc(l[1]+l[2]+l[3]+"\n"+l[4]))||!l[1].equals(boot))return;
        long at=Long.parseLong(l[2]);if(at>now||now-at>Peaks.IDLE_MS)return;
        stats.goOn(numbers(l[4]),at);
        if(Peaks.restore(SettingsBackup.parseJson(l[3]).get("p"),at,resets)){line=l[3]+"\n"+l[4];seen=at;wentOn=now-at;}
    }
    /** Every engine state, after Peaks.feed; main thread. */
    void tick(long now){
        if(!loaded)return;
        if(Peaks.resets()!=resets||stats.done!=done){save();return;}
        if(now>=lookedAt&&now-lookedAt<EVERY_MS)return;
        lookedAt=now;if(!kept().equals(line)||Peaks.seen()-seen>=SEEN_MS)save();
    }
    /** What there is now, if it is newer than the file; main thread. */
    void save(){
        if(!loaded||boot.isEmpty())return;
        done=stats.done;String l=kept();long at=Peaks.seen();if(Peaks.resets()==resets&&at==seen&&l.equals(line))return;
        resets=Peaks.resets();line=l;seen=at;write(l,at);
    }
    /** The app is going down with an error (any thread): saved by the store's thread, waited for at most ms. */
    void last(long ms){
        if(!loaded||boot.isEmpty())return;
        try{io.submit(new Runnable(){public void run(){put(kept(),Peaks.seen());}}).get(ms,TimeUnit.MILLISECONDS);}
        catch(Exception e){/* the file of up to a minute ago stays */}
    }
    /** The file's last two lines: the peaks, and 기록's numbers (comma-separated, NaN for none). */
    private String kept(){StringBuilder b=new StringBuilder(640).append(Peaks.kept()).append('\n');float[] n=stats.numbers();for(int i=0;i<n.length;i++)b.append(i>0?",":"").append(n[i]);return b.toString();}
    private static float[] numbers(String s){String[] p=s.split(",");float[] n=new float[p.length];for(int i=0;i<n.length;i++)n[i]=Float.parseFloat(p[i]);return n;}
    private void write(final String l,final long at){io.execute(new Runnable(){public void run(){put(l,at);}});}
    private void put(String l,long at){
        try{write(file,crc(boot+at+l)+"\n"+boot+"\n"+at+"\n"+l);writes++;}
        catch(IOException e){/* write() left no old figures that a clear took away */}
    }
    /** The whole file at once: written beside it, then renamed over it. It cannot (full): no file is left. TaxiKeep's too. */
    static void write(File file,String text)throws IOException{
        File t=new File(file.getPath()+".new");
        try{FileOutputStream o=new FileOutputStream(t);
            try{o.write(text.getBytes("UTF-8"));o.getFD().sync();}finally{o.close();}
            if(!t.renameTo(file)){file.delete();t.renameTo(file);}}   // Windows (the tests) does not rename over a file
        catch(IOException e){file.delete();t.delete();throw e;}
    }
    static String read(File f){
        if(f.length()<=0||f.length()>8192)return null;
        try{FileInputStream i=new FileInputStream(f);
            try{byte[] b=new byte[(int)f.length()];int n=0;for(int k;n<b.length&&(k=i.read(b,n,b.length-n))>0;)n+=k;return new String(b,0,n,"UTF-8");}finally{i.close();}}
        catch(IOException e){return null;}
    }
    static String crc(String s){java.util.zip.CRC32 c=new java.util.zip.CRC32();byte[] b=s.getBytes(java.nio.charset.Charset.forName("UTF-8"));c.update(b,0,b.length);return Long.toHexString(c.getValue());}
    /** For the test: everything asked for so far is done. */
    void settle()throws Exception{io.submit(new Runnable(){public void run(){}}).get(5,TimeUnit.SECONDS);}
}
