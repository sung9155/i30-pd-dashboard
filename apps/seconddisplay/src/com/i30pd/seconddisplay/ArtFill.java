package com.i30pd.seconddisplay;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;
import com.veloster.vehicle.ArtCache;
import java.io.File;
import java.io.IOException;
import java.util.Map;

/** The car's track ({"media"} line) on the phone: its art from the phone's cache (files/art, ArtCache) or, online, from the
 *  iTunes Search API (ArtFind), shown in the bar (PhoneBar's music piece); and when the car says it has none (art:false), sent
 *  to it once in parts (each after the last one's ack), so the head unit keeps it too. Offline: the cache only, nothing asked,
 *  nothing retried. Tracks heard without art are listed (prefs art_recent, 50) and fetched ahead on Wi-Fi (auto). */
final class ArtFill {
    private final MainActivity a;private final ArtCache cache;
    private final java.util.concurrent.ExecutorService work=java.util.concurrent.Executors.newSingleThreadExecutor();
    /** The track now (null: none), its title, artist, key, whether the car has art; the cover for the bar. */
    volatile Map<String,Object> media;volatile String title="",artist="",key="";volatile boolean carArt=true,carLy=true;volatile Bitmap art;
    /** Synced lyrics (LRCLIB, ArtFind.pickLyrics), 200 tracks, in files/lyr2; NO_LYR: looked up, neither synced nor plain ones
     *  (not asked again). Plain lyrics are kept as Lrc's plain text ("#plain ..."), told apart by that. The files/lyr of 0.96 and
     *  before is dropped, not read: it kept synced lyrics of any length (looked up before the length came, or ahead without one:
     *  12-11, a 198 s upload kept for the car's 277 s 델리 스파이스) and "-" / "-2" nones that plain lyrics may now fill. */
    private final ArtCache lyr;static final byte[] NONE={'-'},NO_LYR={'-','3'};
    private static boolean none(byte[] b){return java.util.Arrays.equals(b,NO_LYR);}
    private byte[] kept(String k){return lyr.get(k);}
    /** Track info from the same iTunes search (ArtFind.info: album, year, genre), 500 tracks; NONE: it had none. */
    private final ArtCache inf;
    private final java.util.Set<String> lsent=java.util.Collections.synchronizedSet(new java.util.HashSet<String>()),isent=java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
    private volatile boolean carInf=true;
    private String shownKey="";
    /** The car's track as the dashboard's own MediaState, for the screens that draw it (음악, the race / taxi / cassette
     *  panels, 네온 드라이브). The car sends the position on a change only: track() runs the clock in between. */
    private final com.veloster.vehicle.MediaState state=new com.veloster.vehicle.MediaState();
    private volatile int src=-1,play=-1;private volatile long pos=-1,posAt;
    com.veloster.vehicle.MediaState.Snapshot track(long now){
        int sx=src;long p=pos;
        if(sx>=0&&play==1&&p>=0)state.update(sx,false,null,false,null,true,p+Math.max(0,now-posAt),false,0,false,now);
        state.dismissNotice();   // no track-change bar over the cut picture: the status line shows the track
        return state.snapshot(now);
    }
    private void gone(){int sx=src;src=-1;if(sx>=0)state.update(sx,false,null,false,null,false,0,false,0,true,0);}
    private void lyrics(String k,byte[] b){
        if(none(b)){state.lyrics(k,com.veloster.vehicle.Lrc.NONE);return;}   // 가사 없음 on the 음악 screen
        if(b==null||b.length<3)return;
        try{state.lyrics(k,com.veloster.vehicle.Lrc.parse(new String(b,"UTF-8")));}catch(java.io.UnsupportedEncodingException|RuntimeException e){/* no lyric line */}
    }
    private final java.util.Set<String> sent=java.util.Collections.synchronizedSet(new java.util.HashSet<String>()),missed=java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
    /** missed, kept in a file (ArtFind.MISS_MS, owner 12-12): files/art_missed2.txt, rewritten at the start without the old
     *  ones. The art_missed.txt of 1.06 and before is dropped once (issue #11: those were looked for by the exact title only,
     *  the length match may find them now). tried: looked for without the track's length and none found, this run only (not
     *  missed: the length comes a moment later, and the search again with it). */
    private final java.util.Set<String> tried=java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
    private File missFile;
    private void missLoad(){
        try{java.util.Map<String,Long> m=ArtFind.missed(new String(bytes(missFile),"UTF-8"),System.currentTimeMillis());missed.addAll(m.keySet());
            StringBuilder b=new StringBuilder();for(java.util.Map.Entry<String,Long> e:m.entrySet())b.append(ArtFind.missedLine(e.getKey(),e.getValue()));
            java.io.FileOutputStream o=new java.io.FileOutputStream(missFile);try{o.write(b.toString().getBytes("UTF-8"));}finally{o.close();}}
        catch(IOException e){/* none yet */}
    }
    /** A track the search found no art for: not asked again for 7 days. The work thread. */
    private void miss(String k){
        if(!missed.add(k))return;
        try{java.io.FileOutputStream o=new java.io.FileOutputStream(missFile,true);try{o.write(ArtFind.missedLine(k,System.currentTimeMillis()).getBytes("UTF-8"));}finally{o.close();}}
        catch(IOException e){/* this run only */}
    }
    private final java.util.concurrent.LinkedBlockingQueue<Map<String,Object>> acks=new java.util.concurrent.LinkedBlockingQueue<Map<String,Object>>();
    /** Debug builds (--es artfix dir): search.json and cover.jpg from files/<dir> instead of the network (the API 24 emulator has no TLS to it). */
    String fix;
    ArtFill(MainActivity a){this.a=a;
        // the test path (가짜 차, 시험 소켓: a.test) keeps its tracks' art, lyrics and info in their own folders, emptied at
        // each start, and lists no track (owner 12-12: sim's made-up songs stayed in the phone's caches and art_recent)
        final String t=a.test?"sim_":"";final File fd=a.getFilesDir();
        if(a.test)for(String n:new String[]{"art","lyr2","inf"}){File[] fs=new File(fd,t+n).listFiles();if(fs!=null)for(File x:fs)x.delete();}
        cache=new ArtCache(new File(fd,t+"art"),200,10L<<20);lyr=new ArtCache(new File(fd,t+"lyr2"),200,8L<<20,true);final File d=new File(fd,"lyr");later(new Runnable(){public void run(){File[] fs=d.listFiles();if(fs!=null){for(File x:fs)x.delete();d.delete();}}});inf=new ArtCache(new File(fd,t+"inf"),500,1L<<20,true);
        missFile=new File(fd,t+"art_missed2.txt");if(a.test)missFile.delete();later(new Runnable(){public void run(){new File(fd,t+"art_missed.txt").delete();missLoad();}});}

    /** A {"media"} line (the reader thread). */
    void line(Map<String,Object> m){
        if(m==null)return;
        if(!Integer.valueOf(1).equals(num(m.get("media")))){media=null;title="";artist="";key="";art=null;shownKey="";gone();return;}
        media=m;title=s(m.get("title"));artist=s(m.get("artist"));final String k=s(m.get("k"));key=k;carArt=!Boolean.FALSE.equals(m.get("art"));carLy=!Boolean.FALSE.equals(m.get("ly"));carInf=!Boolean.FALSE.equals(m.get("inf"));   // an older car sends no inf: nothing sent
        final String t=title,ar=artist;final boolean car=carArt;Integer d=num(m.get("dur"));final int sec=d!=null&&d>0?d/1000:0;
        long now=android.os.SystemClock.uptimeMillis();int sx=Math.max(0,com.veloster.vehicle.MediaState.sourceOf(s(m.get("src"))));if(sx!=src)gone();
        Integer ps=num(m.get("pos")),pl=num(m.get("play"));pos=ps==null?-1:ps;posAt=now;play=pl==null?-1:pl;src=sx;
        state.update(sx,true,t,true,ar,true,pos,true,d==null?-1:d,false,now);state.album(sx,s(m.get("album")));Integer rp=num(m.get("rp"));state.playMode(sx,rp==null?-1:rp);   // none: an older car, or a source without 랜덤 · 반복
        state.playbackSure(sx,play,now);   // the car's play is the one it decided: a pause stops here at once
        long ms=d==null?-1:d.longValue();
        if(!k.equals(shownKey)){shownKey=k;art=null;recent(ar,t,car&&carLy,ms);}
        else if(ms>0&&dur<=0)recent(ar,t,car&&carLy,ms);   // the length came: kept with the track for auto
        secs=sec;dur=ms;ask(k,ar,t,sec,car);
    }
    private volatile int secs;
    private final ArtFind.Retry lyrRetry=new ArtFind.Retry(),artRetry=new ArtFind.Retry();
    /** The track's length in ms from the car, -1 unknown (a track change sends -1 for a moment): the iTunes length match. */
    private volatile long dur=-1;
    /** The network came back (MainActivity's netWatch): the track now asked again, what found nothing offline included. */
    void again(){if(online()){lyrRetry.clear();artRetry.clear();}Map<String,Object> m=media;String k=key;if(m!=null&&!k.isEmpty()&&online())ask(k,artist,title,secs,carArt);}
    /** The cover for the bar, and the art and lyrics for the car when it has none. */
    private void ask(final String k,final String ar,final String t,final int sec,final boolean car){
        // not before the car says the track's length (a track change sends dur -1 for a moment): without it any upload's synced
        // lyrics were taken, a 198 s one for a 277 s track off by a minute at the end, and a none was kept for good (12-11)
        if(!carLy&&ArtFind.lyricsAskable(sec)&&!lsent.contains(k)&&!lyrRetry.waits(k,android.os.SystemClock.uptimeMillis()))a.board.postDelayed(new Runnable(){public void run(){   // lyrics: the car has none for it (it keeps 40 in memory)
            if(!k.equals(key)||carLy||lsent.contains(k))return;lsent.add(k);
            later(new Runnable(){public void run(){giveLyrics(k,ar,t,sec);}});}},2000);
        later(new Runnable(){public void run(){fill(k,ar,t);}});
        if(!carInf&&!isent.contains(k))a.board.postDelayed(new Runnable(){public void run(){   // track info: after fill (the same search)
            if(!k.equals(key)||carInf||isent.contains(k))return;isent.add(k);
            later(new Runnable(){public void run(){giveInfo(k);}});}},2000);
        if(!car&&!sent.contains(k)&&!artRetry.waits(k,android.os.SystemClock.uptimeMillis()))a.board.postDelayed(new Runnable(){public void run(){   // the car's own art may come a few seconds late (BT: its search)
            if(!k.equals(key)||carArt||sent.contains(k))return;sent.add(k);
            later(new Runnable(){public void run(){give(k,ar,t);}});}},6000);
    }
    /** The link went: what was sent goes with it (a new connection may be a car without it). */
    void offline(){gone();media=null;title="";artist="";key="";art=null;shownKey="";sent.clear();lsent.clear();isent.clear();
        carSends=false;synchronized(askedAt){askedAt.clear();noneAt.clear();}}
    /** The car sends its own album art when asked (its hello's "artp", issue #11): the art the car shows comes first, iTunes
     *  only when it has none or does not answer in ASK_WAIT_MS; so a phone without internet gets the car's art too. */
    private volatile boolean carSends;
    void carSends(boolean on){carSends=on;}
    /** This connection: when the car was asked for a track's art, when it said it has none (uptime ms). */
    private final java.util.Map<String,Long> askedAt=new java.util.HashMap<String,Long>(),noneAt=new java.util.HashMap<String,Long>();
    private final ArtCache.Parts carParts=new ArtCache.Parts();
    static final long ASK_WAIT_MS=8000,ASK_AGAIN_MS=30000;
    /** Asks the car for k's art once a connection, with the length of the one kept here (the car answers "same" for it);
     *  again ASK_AGAIN_MS after a none (its art may come late). True while the answer is awaited: no iTunes cover meanwhile.
     *  The work thread. */
    private boolean askCar(final String k,int have){
        long now=android.os.SystemClock.uptimeMillis();
        synchronized(askedAt){Long none=noneAt.get(k),at=askedAt.get(k);
            if(none!=null&&now-none<ASK_AGAIN_MS)return false;
            if(at!=null&&(none==null||at>none))return now-at<ASK_WAIT_MS;   // asked: its answer, else iTunes
            askedAt.put(k,now);}
        Transport.Link l=a.link;if(l==null)return false;
        StringBuilder b=new StringBuilder(96).append("{\"cmd\":\"artreq\",\"k\":");com.veloster.vehicle.MediaLine.json(b,k);
        try{l.send(b.append(",\"len\":").append(have).append('}').toString());}catch(IOException e){return false;}
        final String ar=artist,t=title;
        a.board.postDelayed(new Runnable(){public void run(){if(k.equals(key))later(new Runnable(){public void run(){fill(k,ar,t);}});}},ASK_WAIT_MS+200);   // no answer: iTunes
        return true;
    }
    /** An {"artp"} line (the reader thread): a part of the car's art (acked; whole: kept and shown, in place of an iTunes
     *  one), none (iTunes), or the same as ours (nothing). */
    void carPart(Map<String,Object> m){
        if(m==null)return;final String k=s(m.get("k"));Integer kind=num(m.get("artp"));if(k.isEmpty()||kind==null)return;
        if(kind.intValue()==0){synchronized(askedAt){noneAt.put(k,android.os.SystemClock.uptimeMillis());}
            final String ar=artist,t=title;if(k.equals(key))later(new Runnable(){public void run(){fill(k,ar,t);}});return;}
        if(kind.intValue()!=1)return;   // 2: the car's is the one kept here
        byte[] got=null;boolean ok=false;
        try{got=carParts.add(k,num(m.get("o")).intValue(),num(m.get("n")).intValue(),com.veloster.vehicle.BtUpdate.unb64(s(m.get("d"))));ok=true;}
        catch(RuntimeException e){/* out of order or broken: refused, the car gives up */}
        StringBuilder b=new StringBuilder(96).append("{\"cmd\":\"artack\",\"k\":");com.veloster.vehicle.MediaLine.json(b,k);tell(b.append(",\"ok\":").append(ok).append('}').toString());
        if(got==null||!ArtCache.image(got))return;
        final byte[] img=got;later(new Runnable(){public void run(){
            cache.put(k,img);if(k.equals(key))art=decode(img);Log.i(MainActivity.TAG,"ART from the car "+img.length+" B");}});
    }
    /** An {"ack":"art"} line (the reader thread). */
    void ack(Map<String,Object> v){if(acks.size()<16)acks.add(v);}

    private void later(Runnable r){try{work.execute(r);}catch(java.util.concurrent.RejectedExecutionException e){/* closing */}}
    /** The cover for the bar: kept, or fetched when online. */
    private void fill(String k,String artist,String title){
        if(k.isEmpty()||!k.equals(key))return;
        byte[] b=cache.get(k);boolean noInf=!inf.has(k);long ms=k.equals(key)?dur:-1;
        boolean car=carArt&&carSends&&askCar(k,b==null?0:b.length)&&b==null;   // the car's art on its way: no iTunes cover meanwhile
        if((b==null&&!car||noInf)&&online()&&!missed.contains(k)&&(ms>0||!tried.contains(k))){byte[] f=fetch(k,artist,title,b==null&&!car,ms,ms>0);if(b==null)b=f;}   // art kept before 0.56: searched again for the info
        if(b!=null&&k.equals(key))art=decode(b);
        lyrics(k,kept(k));   // the lyric line of the 음악 screen: what this phone keeps
        info(k,inf.get(k));
    }
    private void info(String k,byte[] b){String[] f=ArtFind.info(b);if(f!=null)state.info(k,new com.veloster.vehicle.MediaState.Info(f[0],f[1],f[2]));}
    /** Track info for the car (inf:false): what this phone keeps (fill looked it up); none: asked again when the network is back. */
    private void giveInfo(String k){
        byte[] b=inf.get(k);String[] f=ArtFind.info(b);
        if(b==null){isent.remove(k);return;}
        Transport.Link l=a.link;if(f==null||l==null||!k.equals(key))return;
        try{l.send(ArtFind.infoLine(k,f));Log.i(MainActivity.TAG,"INF sent: "+f[0].length()+"/"+f[1]+"/"+f[2].length());}catch(IOException e){Log.i(MainActivity.TAG,"inf send: "+e.getMessage());}
    }
    /** The car has no art for this track: ours, in parts, each after the car's ack (3 s at most); one try per connection. */
    private void give(String k,String artist,String title){
        byte[] b=cache.get(k);if(b==null&&!online()){sent.remove(k);return;}   // offline: asked again when the network is back
        long ms=k.equals(key)?dur:-1;
        if(b==null&&!missed.contains(k))b=fetch(k,artist,title,true,ms,ms>0);
        if(b!=null)send("art",k,b);
        else if(!missed.contains(k)&&!tried.contains(k)){artRetry.failed(k,android.os.SystemClock.uptimeMillis());sent.remove(k);}   // a timeout, not "none"
    }
    /** Lyrics for the car (ly:false): kept, or looked up when online; none found is kept too (NO_LYR), so it is asked once. */
    private void giveLyrics(String k,String artist,String title,int sec){
        byte[] b=kept(k);if(b==null&&!online()){lsent.remove(k);return;}   // offline: asked again when the network is back
        if(b==null)b=fetchLyrics(k,artist,title,sec);
        if(b==null){lyrRetry.failed(k,android.os.SystemClock.uptimeMillis());lsent.remove(k);return;}   // a timeout, not "none"
        lyrics(k,b);if(b!=null&&b.length>2)send("lyr",k,b);
        else if(none(b))tell(ArtFind.noLyricsLine(k));   // LRCLIB has none: the car says 가사 없음 (an older car ignores it)
    }
    private byte[] fetchLyrics(String k,String artist,String title,int sec){
        try{String json=fix!=null?read("lyrics.json"):text(ArtFind.lyricsUrl(artist,title),4*1024*1024),j2=null;   // a hit song lists every upload: 570 KB seen (512 KB missed it)
            String l=ArtFind.pickLyrics(json,artist,title,sec),q=l==null&&fix==null?ArtFind.lyricsQuery(artist,title):null;
            if(q!=null)l=ArtFind.pickLyrics(j2=text(q,4*1024*1024),artist,title,sec);   // none: once more by free text
            boolean plain=false;
            if(l==null){l=ArtFind.pickPlain(json,artist,title,sec);if(l==null)l=ArtFind.pickPlain(j2,artist,title,sec);plain=l!=null;}   // no synced one of this length: plain lyrics (owner 12-11)
            if(l==null){lyr.put(k,NO_LYR);Log.i(MainActivity.TAG,"LYR none: "+title);return NO_LYR;}
            byte[] b=l.getBytes("UTF-8");lyr.put(k,b);Log.i(MainActivity.TAG,"LYR found "+(plain?"plain ":"")+b.length+" B: "+title);return b;}
        catch(IOException|RuntimeException e){Log.i(MainActivity.TAG,"LYR fetch: "+e+": "+title);return null;}   // offline, a timeout: quiet, asked again next time
    }
    private void tell(String line){Transport.Link l=a.link;if(l==null)return;try{l.send(line);}catch(IOException e){Log.i(MainActivity.TAG,"nolyr send: "+e.getMessage());}}
    /** Parts (art or lyr) to the car, each after its ack (3 s at most). */
    private void send(String kind,String k,byte[] b){
        Transport.Link l=a.link;if(l==null||!k.equals(key))return;
        acks.clear();long t0=System.currentTimeMillis();
        try{for(String line:ArtFind.parts(kind,k,b)){l.send(line);
                Map<String,Object> v=acks.poll(3,java.util.concurrent.TimeUnit.SECONDS);
                if(v==null||!Boolean.TRUE.equals(v.get("ok")))throw new IOException(v==null?"no answer":"refused");
                Thread.sleep(80);}   // the car's state lines go between the parts
            Log.i(MainActivity.TAG,(kind.equals("art")?"ART":"LYR")+" sent "+b.length+" B in "+(System.currentTimeMillis()-t0)+" ms");}
        catch(IOException e){Log.i(MainActivity.TAG,kind+" send: "+e.getMessage());}
        catch(InterruptedException e){Thread.currentThread().interrupt();}
    }
    /** iTunes: the search (its track info kept: inf, NONE when it has none), then the cover unless !art; kept in the cache. The
     *  artist's other name in brackets is searched too when the first finds nothing (ArtFind.url2). durMs: the track's length
     *  for the length match (-1 unknown). Null when not found; sure: remembered (missed, NONE), else only tried this run (the
     *  track's length was not known yet). */
    private byte[] fetch(String k,String artist,String title,boolean art,long durMs,boolean sure){
        try{String json=fix!=null?read("search.json"):text(ArtFind.url(artist,title),1<<20);
            String u=ArtFind.pick(json,artist,title,durMs),q=u==null&&fix==null?ArtFind.url2(artist,title):null;
            if(q!=null){String j2=text(q,1<<20);String u2=ArtFind.pick(j2,artist,title,durMs);if(u2!=null){json=j2;u=u2;}}   // none: once more by the other name
            byte[] i=ArtFind.info(json,artist,title,durMs);if(i!=null||sure)inf.put(k,i==null?NONE:i);if(k.equals(key))info(k,i);
            if(!art)return null;
            if(u==null){if(sure)miss(k);else tried.add(k);Log.i(MainActivity.TAG,"ART none"+(sure?"":" yet")+": "+title);return null;}
            byte[] img=fix!=null?bytes(new File(dir(),"cover.jpg")):get(u,300*1024);
            if(!ArtCache.image(img)){miss(k);return null;}
            cache.put(k,img);Log.i(MainActivity.TAG,"ART found "+img.length+" B: "+title);return img;}
        catch(IOException|RuntimeException e){Log.i(MainActivity.TAG,"ART fetch: "+e);return null;}   // offline or a timeout: quiet, the next track tries again
    }
    /** On Wi-Fi (netWatch, the start): covers for the tracks heard without art, a few at a time, one a second. */
    void auto(){
        if(a.test||!wifi())return;   // the test path: the real list is not its business
        later(new Runnable(){public void run(){
            String[] r=a.prefs.getString("art_recent","").split("\n\n");int n=0;
            for(String e:r){String[] p=e.split("\n");if(p.length<2)continue;String ar=p[0],t=p[1],k=ArtCache.key(ar,t);
                long ms=-1;if(p.length>2)try{ms=Long.parseLong(p[2]);}catch(NumberFormatException x){/* none */}
                if(k.isEmpty())continue;
                // no lyrics here: the list keeps no length, and lyrics are looked up only with it (ArtFind.lyricsAskable, 12-11)
                if(cache.has(k)&&inf.has(k)||missed.contains(k))continue;
                if(fetch(k,ar,t,!cache.has(k),ms,true)==null&&!online())return;   // sure: a listed one is not asked again each start
                if(polite.anyBlocked(android.os.SystemClock.uptimeMillis()))return;   // 429: the rest waits for the next time
                if(++n>=20)return;
                try{Thread.sleep(1000);}catch(InterruptedException x){return;}}}});
    }
    /** The last 50 tracks heard without the car's art or lyrics, newest first ("artist\ntitle[\nlength ms]", blank line
     *  between; the length since 1.07, for the length match). */
    private void recent(String artist,String title,boolean carArt,long ms){
        if(carArt||title.isEmpty()||a.test)return;   // the test path's tracks are not heard ones
        String id=artist+"\n"+title,e=ms>0?id+"\n"+ms:id;String[] r=a.prefs.getString("art_recent","").split("\n\n");
        StringBuilder b=new StringBuilder(e);int n=1;for(String x:r)if(!x.isEmpty()&&!x.equals(id)&&!x.startsWith(id+"\n")&&n++<50)b.append("\n\n").append(x);
        a.prefs.edit().putString("art_recent",b.toString()).apply();
    }
    private boolean online(){return fix!=null||a.online();}
    private boolean wifi(){if(fix!=null)return true;try{android.net.ConnectivityManager m=(android.net.ConnectivityManager)a.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
        return a.online()&&!m.isActiveNetworkMetered();}catch(RuntimeException e){return false;}}
    private static Bitmap decode(byte[] b){try{BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=b.length>200*1024?2:1;return BitmapFactory.decodeByteArray(b,0,b.length,o);}catch(OutOfMemoryError e){return null;}}
    /** One request at a time (the work thread), 300 ms after the last, with our User-Agent; a 429 / 503 stops that server until its
     *  Retry-After is over. All of these throw an IOException: the caller keeps nothing ("none" is only for an answer). */
    private final Polite polite=new Polite();private String ua;
    private byte[] get(String url,int max)throws IOException{
        String host=new java.net.URL(url).getHost();
        if(polite.blocked(host,android.os.SystemClock.uptimeMillis()))throw new IOException("waiting (HTTP 429): "+host);
        try{long w=polite.gap(android.os.SystemClock.uptimeMillis());if(w>0)Thread.sleep(w);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("interrupted");}
        if(ua==null){String v="";try{v=a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;}catch(Exception e){/* none */}ua=Polite.ua(v);}
        java.net.HttpURLConnection c=(java.net.HttpURLConnection)new java.net.URL(url).openConnection();
        try{c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setUseCaches(false);c.setRequestProperty("User-Agent",ua);
            int code=c.getResponseCode();polite.sent(android.os.SystemClock.uptimeMillis());
            if(Polite.limited(code)){polite.limit(host,android.os.SystemClock.uptimeMillis(),c.getHeaderField("Retry-After"));throw new IOException("HTTP "+code+" "+host);}
            if(code!=200)throw new IOException("HTTP "+code);
            java.io.InputStream in=c.getInputStream();java.io.ByteArrayOutputStream o=new java.io.ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
            try{while((n=in.read(buf))>0){o.write(buf,0,n);if(o.size()>max)throw new IOException("too big");}}finally{in.close();}
            return o.toByteArray();}
        finally{c.disconnect();polite.sent(android.os.SystemClock.uptimeMillis());}
    }
    private String text(String url,int max)throws IOException{return new String(get(url,max),"UTF-8");}
    private File dir(){return new File(a.getExternalFilesDir(null),fix);}
    private String read(String n)throws IOException{return new String(bytes(new File(dir(),n)),"UTF-8");}
    private static byte[] bytes(File f)throws IOException{java.io.FileInputStream in=new java.io.FileInputStream(f);try{byte[] b=new byte[(int)f.length()];int o=0;while(o<b.length){int r=in.read(b,o,b.length-o);if(r<0)break;o+=r;}return b;}finally{in.close();}}
    private static String s(Object o){return o instanceof String?(String)o:"";}
    private static Integer num(Object o){return o instanceof Number?Integer.valueOf(((Number)o).intValue()):null;}
}
