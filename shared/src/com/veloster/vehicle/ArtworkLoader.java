package com.veloster.vehicle;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.view.View;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.lang.ref.WeakReference;

/** One background decoder with a replaceable pending job; never fetches artwork from a network. */
public final class ArtworkLoader {
    // A provider can keep a read blocked after close(): the worker never pins the page or its Activity (from upstream ee728de7).
    private final Context context;
    private final WeakReference<View> view;
    private long revision=-1,generation;
    private String trackKey="";
    private MediaState.Snapshot pending;
    private boolean running,closed;
    private volatile Bitmap bitmap;
    public ArtworkLoader(Context c,View v){context=c.getApplicationContext();view=new WeakReference<View>(v);}
    public Bitmap bitmap(){return bitmap;}
    public synchronized void request(MediaState.Snapshot track){
        if(closed)return;
        if(track==null){clear();return;}   // null: the screen no longer shows a cover
        if(track.artworkRevision==revision)return;
        generation++;
        revision=track.artworkRevision;
        String nextKey=track.source+"\n"+track.title;
        if(!trackKey.equals(nextKey))bitmap=null;   // the same track keeps what it shows until the decoder has the next (its own art, or the kept one)
        trackKey=nextKey;pending=track;
        if(running)return;
        running=true;
        new Thread(new Runnable(){public void run(){decodePending();}},"NMode-artwork").start();
    }
    public synchronized void open(){closed=false;revision=-1;}
    public synchronized void close(){closed=true;clear();}
    /** A return to the same track can reuse its revision while the old read is still in flight: a new generation drops it. */
    private void clear(){generation++;revision=-1;pending=null;bitmap=null;trackKey="";}
    private synchronized boolean current(long job){return generation==job;}
    private void decodePending(){
        while(true){
            final MediaState.Snapshot track;
            final long job;
            synchronized(this){
                if(closed||pending==null){running=false;return;}
                track=pending;pending=null;job=generation;
            }
            Bitmap decoded=null;Stock stock=null;
            try{
                String key=ArtCache.key(track.artist,track.title);ArtCache cache=ArtCache.shared;
                stock=new Stock(context,track);byte[] bytes=stock.bytes;
                if(!current(job))continue;
                decoded=decode(bytes);stock.ok=decoded!=null;int len=decoded==null?0:bytes.length;
                if(decoded!=null&&track.artworkBytes==null&&cache!=null)cache.put(key,bytes);   // a file the stock app may overwrite (iPod, CarPlay, USB): kept by track
                if(decoded==null&&cache!=null){byte[] kept=cache.get(key);decoded=decode(kept);len=kept==null?0:kept.length;}   // none from the stock app (or unreadable): the one kept for this track
                if(decoded!=null)last=new Shown(key,len,decoded);
            }catch(Exception e){android.util.Log.i("VehicleDash","Album artwork unavailable");}
            catch(OutOfMemoryError e){if(stock!=null)stock.why="no memory";android.util.Log.i("VehicleDash","Album artwork exceeds decoder memory");}
            if(stock!=null)stock.tell(track,decoded!=null);
            synchronized(this){if(generation!=job)continue;bitmap=decoded;}
            postRedraw(job);   // the floating window's has no view: its tick sees the new art
        }
    }
    private void postRedraw(final long job){
        if(view.get()==null)return;
        // not View.post: before the window is up API 17 keeps it in this thread's own queue, never run (from upstream 2c3e2f7b)
        new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable(){public void run(){View target=view.get();if(target!=null&&current(job))target.invalidate();}});
    }
    /** The track's own art as the stock app gave it (its bytes, or its file or content address read here: never on the main
     *  thread) and what became of it. tell: the one place a failure is told to the track (MediaState.artRead: the phone is
     *  asked and its picture taken) and logged, with the good ones, once a track and
     *  without the title or the path. */
    private static final class Stock{
        final byte[] bytes;final String from;private String why="broken";boolean ok;
        Stock(Context c,MediaState.Snapshot t){
            byte[] b=t.artworkBytes;String u=t.artworkUri;from=b!=null?"bytes":u.length()==0?null:u.startsWith("content:")?"content":"file";
            if(b==null&&from!=null)try{b=read(c,u);if(b==null)why="missing";else if(b.length==0)why="empty";else if(b.length>MAX)why="too big";}
                catch(Exception e){why=MediaState.artWhy(e);}
                catch(OutOfMemoryError e){why="no memory";b=null;}
            bytes=b;
        }
        void tell(MediaState.Snapshot t,boolean shown){
            if(from==null)return;
            if(t.artRead(shown,android.os.SystemClock.elapsedRealtime()))
                android.util.Log.i("VehicleDash","Stock album art: "+t.source+", "+from+", "+(ok?"ok":why)+", "+(bytes==null?0:Math.min(bytes.length,MAX))+" B"+(ok?"":shown?", kept one shown":", phone asked"));
        }
    }
    private static final int MAX=2*1024*1024;
    /** The picture decoded last for a screen: the phone's copy of the same bytes is made from it, not from a second decoding. */
    private static final class Shown{final String key;final int len;final WeakReference<Bitmap> art;
        Shown(String k,int n,Bitmap b){key=k;len=n;art=new WeakReference<Bitmap>(b);}}
    private static volatile Shown last;
    /** The phone's picture and its JPEG, used again for every track (forPhone's one thread). */
    private static Bitmap sheet;private static final ByteArrayOutputStream JPEG=new ByteArrayOutputStream(48*1024);
    private Bitmap decode(byte[] bytes){
        if(bytes==null || bytes.length==0 || bytes.length>2*1024*1024)return null;
        BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
        if(options.outWidth<=0 || options.outHeight<=0 || options.outWidth>8192 || options.outHeight>8192)return null;
        options.inSampleSize=1;
        while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>512)options.inSampleSize*=2;
        options.inJustDecodeBounds=false;
        return BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
    }
    /** The art for the phone (CarOutlet.artSource, its own thread; issue #11): the kept one for the track (ArtCache), else
     *  the playing track's own (its bytes, or the stock app's file) when it is that track; as a JPEG of at most PHONE_PX a
     *  side (85 %), or the kept bytes as they are when they are a JPEG that small already (the phone's own iTunes cover
     *  comes back the same, so its "len" matches: nothing sent). Null: none. */
    public static final int PHONE_PX=300;
    public static byte[] forPhone(Context c,String key,MediaState.Snapshot t){
        long t0=android.os.SystemClock.uptimeMillis();ArtCache cache=ArtCache.shared;byte[] b=cache==null?null:cache.get(key);String from="kept";Stock stock=null;
        if(b==null&&t!=null&&key.equals(ArtCache.key(t.artist,t.title))){from="track";stock=new Stock(c,t);b=stock.bytes;}
        byte[] out=null;
        try{out=small(b,key);}catch(OutOfMemoryError e){out=null;if(stock!=null)stock.why="no memory";}
        if(stock!=null){stock.ok=out!=null;stock.tell(t,stock.ok);}   // no screen, no loader: this is where an unreadable one is found
        android.util.Log.i("VehicleDash","Media art for the phone: "+(out==null?"none":out.length+" B from "+from)+" in "+(android.os.SystemClock.uptimeMillis()-t0)+" ms");
        return out;
    }
    private static byte[] small(byte[] b,String key){
        if(b==null||b.length==0||b.length>2*1024*1024)return null;
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(b,0,b.length,o);
        int w=o.outWidth,h=o.outHeight;if(w<=0||h<=0||w>8192||h>8192)return null;
        if(Math.max(w,h)<=PHONE_PX&&b[0]==(byte)0xff&&b[1]==(byte)0xd8)return b;   // a small JPEG: as it is
        o.inJustDecodeBounds=false;o.inSampleSize=1;while(Math.max(w,h)/(o.inSampleSize*2)>=PHONE_PX)o.inSampleSize*=2;
        Shown l=last;Bitmap d=l!=null&&l.len==b.length&&l.key.equals(key)?l.art.get():null;if(d!=null&&Math.max(d.getWidth(),d.getHeight())<Math.min(PHONE_PX,Math.max(w,h)))d=null;
        boolean own=d==null;if(own)d=BitmapFactory.decodeByteArray(b,0,b.length,o);if(d==null)return null;   // not own: a screen may be drawing it, never recycled here
        float k=Math.min(1f,PHONE_PX/(float)Math.max(d.getWidth(),d.getHeight()));
        int sw=Math.max(1,Math.round(d.getWidth()*k)),sh=Math.max(1,Math.round(d.getHeight()*k));Bitmap s=d;
        if(k<1f){if(sheet==null||sheet.getWidth()!=sw||sheet.getHeight()!=sh)sheet=Bitmap.createBitmap(sw,sh,Bitmap.Config.ARGB_8888);else sheet.eraseColor(0);
            s=sheet;new android.graphics.Canvas(s).drawBitmap(d,null,new android.graphics.Rect(0,0,sw,sh),new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));}
        try{JPEG.reset();return s.compress(Bitmap.CompressFormat.JPEG,85,JPEG)?JPEG.toByteArray():null;}
        finally{if(own)d.recycle();}
    }
    private static byte[] read(Context context,String value)throws Exception{
        Uri uri=Uri.parse(value);
        if(uri.getScheme()==null)uri=Uri.fromFile(new File(value));
        String scheme=uri.getScheme();
        if(!"file".equals(scheme)&&!"content".equals(scheme))return null;
        InputStream in=context.getContentResolver().openInputStream(uri);
        if(in==null)return null;
        try{
            ByteArrayOutputStream out=new ByteArrayOutputStream(Math.max(8192,Math.min(MAX,in.available())));byte[] block=new byte[8192];int count;
            while((count=in.read(block))!=-1){out.write(block,0,count);if(out.size()>MAX)break;}   // over: decode refuses it
            return out.toByteArray();
        }finally{in.close();}
    }
}
