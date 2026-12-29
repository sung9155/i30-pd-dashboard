package com.veloster.vehicle;

import android.graphics.Bitmap;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.zip.CRC32;

/** 화면 목록 미리보기 저장 (owner 12-24; the phone's since 12-10, Board): each preview as raw RGB 565 in the app's cache folder,
 *  thumbs/BUILD-LOOK/NAME.565, so a later start shows it instead of drawing the screen again. LOOK is everything all previews
 *  follow (PitRenderer.lookKey), the file's own key what one screen follows besides (screenKey): a file of another key,
 *  size or checksum is not shown and is deleted. Written to NAME.tmp, then renamed: a power cut leaves the old one or none.
 *  Files are touched on one thread of its own, only once a list asks; it ends 5 s after the last. No room or no folder: drawn as before. */
public final class ThumbDisk {
    static final int MAGIC=0x54483536,HEAD=28;
    private final File root;private final String build;private final int keep;
    private volatile File dir;
    private final ExecutorService io;
    /** Files read and written since the start ("dump"-style logs, tests). */
    public volatile int reads,writes;
    /** build: this install (an update's previews are another build's: deleted). keep: looks kept, the oldest made go first
     *  (a drive's modes and day / night go back and forth: each is written once). */
    public ThumbDisk(File root,String build,int keep){
        this.root=root;this.build=Long.toHexString(mix(1,build));this.keep=keep;
        ThreadPoolExecutor e=new ThreadPoolExecutor(1,1,5,TimeUnit.SECONDS,new LinkedBlockingQueue<Runnable>(),new java.util.concurrent.ThreadFactory(){
            public Thread newThread(Runnable r){Thread t=new Thread(r,"thumb-disk");t.setDaemon(true);return t;}});
        e.allowCoreThreadTimeOut(true);io=e;
    }
    /** The look now: its folder (made at the first write); other builds' folders and the oldest past keep are deleted. */
    public void look(long look){
        final File d=new File(root,build+"-"+Long.toHexString(look));dir=d;
        io.execute(new Runnable(){public void run(){purge(d);}});
    }
    private void purge(File now){
        File[] all=root.listFiles();if(all==null)return;
        java.util.ArrayList<File> mine=new java.util.ArrayList<File>();
        for(File f:all)if(!f.equals(now)){if(f.getName().startsWith(build+"-"))mine.add(f);else delete(f);}
        while(mine.size()>=keep){int o=0;for(int i=1;i<mine.size();i++)if(mine.get(i).lastModified()<mine.get(o).lastModified())o=i;delete(mine.remove(o));}
    }
    private static void delete(File f){File[] in=f.listFiles();if(in!=null)for(File x:in)x.delete();f.delete();}

    /** One preview asked for: done once the disk answered, b null when there is none to show. */
    public static final class Ask{public final long key;public volatile boolean done;public volatile Bitmap b;Ask(long k){key=k;}}
    /** Reads NAME off this thread; then (may be null) runs on the disk's thread when it is answered. */
    public Ask ask(final String name,long key,final Runnable then){
        final Ask a=new Ask(key);final File d=dir;
        io.execute(new Runnable(){public void run(){try{a.b=read(d,name,a.key);}finally{a.done=true;if(then!=null)then.run();}}});
        return a;
    }
    public Bitmap read(String name,long key){return read(dir,name,key);}
    private Bitmap read(File d,String name,long key){
        File f=new File(d,name+".565");long len=f.length();if(d==null||len==0&&!f.exists())return null;
        DataInputStream in=null;boolean bad=true;
        try{in=new DataInputStream(new BufferedInputStream(new FileInputStream(f)));
            if(in.readInt()!=MAGIC||in.readLong()!=key)return null;   // another key's
            int w=in.readInt(),h=in.readInt();long crc=in.readLong();
            if(w<1||h<1||w>2048||h>2048||len!=HEAD+2L*w*h)throw new IOException("size");
            byte[] px=new byte[2*w*h];in.readFully(px);if(crc(px)!=crc)throw new IOException("sum");
            Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.RGB_565);b.copyPixelsFromBuffer(ByteBuffer.wrap(px));reads++;bad=false;return b;}
        catch(IOException e){return null;}
        catch(RuntimeException e){return null;}catch(OutOfMemoryError e){bad=false;return null;}
        finally{if(in!=null)try{in.close();}catch(IOException e){/* read */}if(bad)f.delete();}
    }
    /** Keeps b (RGB 565): its pixels are copied here, the file is written off this thread. */
    public void write(final String name,final long key,Bitmap b){
        final File d=dir;final int w=b.getWidth(),h=b.getHeight();if(d==null||b.getRowBytes()!=2*w)return;
        final byte[] px;try{px=new byte[2*w*h];b.copyPixelsToBuffer(ByteBuffer.wrap(px));}catch(RuntimeException e){return;}catch(OutOfMemoryError e){return;}
        io.execute(new Runnable(){public void run(){
            File t=new File(d,name+".tmp");DataOutputStream o=null;
            try{if(!d.isDirectory()&&!d.mkdirs())return;
                ByteBuffer all=ByteBuffer.allocate(HEAD+px.length);all.putInt(MAGIC).putLong(key).putInt(w).putInt(h).putLong(crc(px)).put(px);
                o=new DataOutputStream(new FileOutputStream(t));o.write(all.array());o.close();o=null;
                if(t.renameTo(new File(d,name+".565")))writes++;else t.delete();}
            catch(IOException e){t.delete();}
            finally{if(o!=null)try{o.close();}catch(IOException e){/* deleted */}}}});
    }
    // ---- 화면의 구운 층 (12-26): a screen's still picture in full colour, so its first frame reads it instead of drawing it again. Deflated
    // (1.4 MB of mostly flat panels is about a tenth), in strips: neither way holds a second whole picture for long. zlib's own sum tells a cut one.
    private static final int LAYER=0x4c415931,STRIP=32;private volatile boolean saving;
    private static int bpp(Bitmap b){return b.getConfig()==Bitmap.Config.RGB_565?2:4;}
    /** Puts NAME's picture into b (clear before: laid over nothing, the px are the file's), on this thread: false (b cleared) when there is none of this key and size. */
    public boolean load(String name,long key,Bitmap b){
        File d=dir;if(d==null)return false;File f=new File(d,name+".lay");if(!f.exists())return false;
        int w=b.getWidth(),h=b.getHeight(),n=bpp(b);DataInputStream in=null;Bitmap s=null;java.util.zip.Inflater z=new java.util.zip.Inflater();
        try{in=new DataInputStream(new BufferedInputStream(new FileInputStream(f),16384));
            if(in.readInt()!=LAYER||in.readLong()!=key||in.readInt()!=w||in.readInt()!=h||in.readInt()!=n)return false;   // another look's: written over once this one is drawn
            DataInputStream px=new DataInputStream(new java.util.zip.InflaterInputStream(in,z,16384));
            byte[] row=new byte[w*STRIP*n];s=Bitmap.createBitmap(w,STRIP,b.getConfig());android.graphics.Canvas c=new android.graphics.Canvas(b);
            for(int y=0;y<h;y+=STRIP){px.readFully(row,0,w*Math.min(STRIP,h-y)*n);s.copyPixelsFromBuffer(ByteBuffer.wrap(row));c.drawBitmap(s,0,y,null);}
            if(px.read()!=-1)throw new IOException("size");reads++;return true;}
        catch(IOException e){f.delete();}catch(RuntimeException e){f.delete();}catch(OutOfMemoryError e){/* drawn */}
        finally{if(in!=null)try{in.close();}catch(IOException e){/* read */}if(s!=null)s.recycle();z.end();}
        b.eraseColor(0);return false;
    }
    /** Keeps b as NAME: copied here, written off this thread. One at a time (the next visit keeps one passed over now). */
    public void save(final String name,final long key,Bitmap b){
        final File d=dir;final int w=b.getWidth(),h=b.getHeight(),n=bpp(b);if(d==null||saving||b.getRowBytes()!=n*w)return;
        final byte[] px;try{px=new byte[n*w*h];b.copyPixelsToBuffer(ByteBuffer.wrap(px));}catch(RuntimeException e){return;}catch(OutOfMemoryError e){return;}
        saving=true;
        io.execute(new Runnable(){public void run(){
            File t=new File(d,name+".tmp");DataOutputStream o=null;java.util.zip.Deflater z=new java.util.zip.Deflater(1);
            try{if(!d.isDirectory()&&!d.mkdirs())return;
                java.io.OutputStream f=new java.io.BufferedOutputStream(new FileOutputStream(t),16384);o=new DataOutputStream(f);
                o.writeInt(LAYER);o.writeLong(key);o.writeInt(w);o.writeInt(h);o.writeInt(n);o.flush();
                o=new DataOutputStream(new java.util.zip.DeflaterOutputStream(f,z,16384));o.write(px);o.close();o=null;
                if(t.renameTo(new File(d,name+".lay")))writes++;else t.delete();}
            catch(IOException e){t.delete();}
            finally{z.end();saving=false;if(o!=null)try{o.close();}catch(IOException e){/* deleted */}}}});
    }
    /** Everything asked so far is on the disk or answered (tests). */
    void settle()throws Exception{io.submit(new Runnable(){public void run(){}}).get();}
    private static long crc(byte[] b){CRC32 c=new CRC32();c.update(b,0,b.length);return c.getValue();}

    // ---- 64-bit keys (no allocation: the list works them out each frame) ----
    public static long mix(long h,long v){h=(h^v)*0x9E3779B97F4A7C15L;return h^h>>>32;}
    public static long mix(long h,String s){if(s==null)return mix(h,-1);h=mix(h,s.length());for(int i=0;i<s.length();i++)h=mix(h,s.charAt(i));return h;}
}
