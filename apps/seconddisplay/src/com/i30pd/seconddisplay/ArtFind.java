package com.i30pd.seconddisplay;

import com.veloster.vehicle.ArtCache;
import com.veloster.vehicle.BtUpdate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Album art for a track the car has none for (its {"media"} line says art:false): the iTunes Search API (no key) by
 *  artist + title, tags stripped (ArtCache.strip: " - Single", "(feat. X)"), the 300 px cover of the best match; and the
 *  art back to the car in parts ({"cmd":"art",..}: CarOutlet.art), one after another's ack. Plain Java: host-tested. */
final class ArtFind {
    private ArtFind(){}
    static final int PART=6144,SIZE=300;
    static final String API="https://itunes.apple.com/search?media=music&entity=song&limit=10&term=";

    /** The search by the artist's main name (mainName: "G-DRAGON (권지용)" as G-DRAGON) and the title. */
    static String url(String artist,String title){return term(mainName(artist),title);}
    /** The second search, only when the first had no pick: the artist's other name in brackets ("악뮤 (AKMU)" as AKMU, the
     *  store's own spelling of many Korean artists); null without one. */
    static String url2(String artist,String title){
        java.util.regex.Matcher m=ALIAS.matcher(ArtCache.strip(artist));
        return m.find()?term(m.group(2).trim(),title):null;
    }
    private static String term(String artist,String title){
        try{return API+java.net.URLEncoder.encode((artist+" "+ArtCache.strip(title)).trim(),"UTF-8");}
        catch(java.io.UnsupportedEncodingException e){throw new IllegalStateException(e);}
    }
    static final String LYRICS_API="https://lrclib.net/api/search?";
    /** LRCLIB (no key): the search by title and artist, tags stripped, the artist by its main name (mainName: LRCLIB finds
     *  nothing for "G-DRAGON (권지용)", 20 for "G-DRAGON"). */
    static String lyricsUrl(String artist,String title){
        try{return LYRICS_API+"track_name="+java.net.URLEncoder.encode(ArtCache.strip(title),"UTF-8")+"&artist_name="+java.net.URLEncoder.encode(mainName(artist),"UTF-8");}
        catch(java.io.UnsupportedEncodingException e){throw new IllegalStateException(e);}
    }
    /** The second search, only when the first had none: LRCLIB's free text (q), the main name and the title; null without
     *  an artist (the first was by the title alone already). */
    static String lyricsQuery(String artist,String title){
        String a=mainName(artist);if(a.isEmpty())return null;
        try{return LYRICS_API+"q="+java.net.URLEncoder.encode(a+" "+ArtCache.strip(title),"UTF-8");}
        catch(java.io.UnsupportedEncodingException e){throw new IllegalStateException(e);}
    }
    private static final java.util.regex.Pattern ALIAS=java.util.regex.Pattern.compile("^(.+?)\\s+[(\\[]([^)\\]]+)[)\\]]$");
    /** The artist without its other-language name in brackets ("G-DRAGON (권지용)", "지드래곤 (G-DRAGON)"): only one after a
     *  space at the end, so "(G)I-DLE" stays. */
    static String mainName(String artist){
        String a=ArtCache.strip(artist);java.util.regex.Matcher m=ALIAS.matcher(a);
        return m.find()?m.group(1).trim():a;
    }
    /** For comparing: the Unicode dashes of some uploads ("G‐Dragon") as '-'. */
    static String fold(String s){return s.replaceAll("[‐-―−﹘﹣－]","-");}
    /** How well a result's artist (ka) is the track's (wa), both keyed: 3 the same, 2 one within the other, 1 no artist to
     *  compare, 0 another; a name in brackets counts as a name too ("지드래곤 (G-Dragon)" is G-DRAGON). */
    static int artistScore(String ka,String wa){
        if(wa.isEmpty())return 1;
        int s=0;for(String x:names(ka))for(String y:names(wa)){if(x.isEmpty()||y.isEmpty())continue;
            if(x.equals(y))return 3;if(x.contains(y)||y.contains(x))s=2;}
        return s;
    }
    private static String[] names(String a){
        java.util.regex.Matcher m=ALIAS.matcher(a);
        return m.find()?new String[]{a,m.group(1).trim(),m.group(2).trim()}:new String[]{a};
    }
    /** The synced lyrics (LRC) of the result that is this track: the title must match, then the artist; with a duration
     *  (seconds, 0 unknown) only within 3 s of it, the closest first. Null when none has synced lyrics (plain lyrics are
     *  not taken: nothing to scroll them by). */
    /** Lyrics are looked up only with the track's length known (seconds > 0): pickLyrics then keeps to the uploads within 3 s. */
    static boolean lyricsAskable(int seconds){return seconds>0;}
    static String pickLyrics(String json,String artist,String title,int seconds){
        if(json==null)return null;
        Map<String,Object> j;try{j=com.veloster.vehicle.SettingsBackup.parseJson("{\"r\":"+json+"}");}catch(RuntimeException e){return null;}
        Object rs=j==null?null:j.get("r");if(!(rs instanceof List))return null;
        String want=fold(ArtCache.key(artist,title));int nl=want.indexOf('\n');if(nl<0)return null;
        String wa=want.substring(0,nl),wt=want.substring(nl+1);
        String best=null;double score=-1;
        for(Object o:(List<?>)rs){if(!(o instanceof Map))continue;Map<?,?> m=(Map<?,?>)o;
            Object a=m.get("artistName"),t=m.get("trackName"),l=m.get("syncedLyrics"),d=m.get("duration");
            if(!(t instanceof String)||!(l instanceof String)||((String)l).trim().isEmpty()||Boolean.TRUE.equals(m.get("instrumental")))continue;
            String k=fold(ArtCache.key(a instanceof String?(String)a:"",(String)t));int i=k.indexOf('\n');
            int ts=alias(k.substring(i+1),wt);if(ts<0)continue;
            int as=artistScore(k.substring(0,i),wa);if(as==0)continue;
            double off=seconds>0&&d instanceof Number?Math.abs(((Number)d).doubleValue()-seconds):0;
            if(seconds>0&&off>3)continue;
            double sc=as*10-off-ts;if(sc>score){score=sc;best=(String)l;}}
        return best!=null&&com.veloster.vehicle.Lrc.parse(best)!=null?best:null;
    }
    /** No synced upload of this track's length (pickLyrics null): the plain lyrics (no times) of the same title and artist, the
     *  closest length first, as Lrc's plain text spread over the track (owner 12-11, 델리 스파이스: LRCLIB has 197-199 s
     *  uploads, the car's track 277 s). Null when none has any. */
    static String pickPlain(String json,String artist,String title,int seconds){
        if(json==null)return null;
        Map<String,Object> j;try{j=com.veloster.vehicle.SettingsBackup.parseJson("{\"r\":"+json+"}");}catch(RuntimeException e){return null;}
        Object rs=j==null?null:j.get("r");if(!(rs instanceof List))return null;
        String want=fold(ArtCache.key(artist,title));int nl=want.indexOf('\n');if(nl<0)return null;
        String wa=want.substring(0,nl),wt=want.substring(nl+1);
        String best=null;double score=-1e9;
        for(Object o:(List<?>)rs){if(!(o instanceof Map))continue;Map<?,?> m=(Map<?,?>)o;
            Object a=m.get("artistName"),t=m.get("trackName"),l=m.get("plainLyrics"),d=m.get("duration");
            if(!(t instanceof String)||!(l instanceof String)||((String)l).trim().isEmpty()||Boolean.TRUE.equals(m.get("instrumental")))continue;
            String k=fold(ArtCache.key(a instanceof String?(String)a:"",(String)t));int i=k.indexOf('\n');
            int ts=alias(k.substring(i+1),wt);if(ts<0)continue;
            int as=artistScore(k.substring(0,i),wa);if(as==0)continue;
            double off=seconds>0&&d instanceof Number?Math.abs(((Number)d).doubleValue()-seconds):0;
            double sc=as*1000-off-ts;if(sc>score){score=sc;best=(String)l;}}
        if(best==null)return null;
        String text=com.veloster.vehicle.Lrc.plainText(best,seconds*1000L);
        return com.veloster.vehicle.Lrc.parse(text)!=null?text:null;
    }
    /** 0: the same title; 5: one is the other with its other-language name in brackets ("Through the Night (밤편지)"
     *  for 밤편지, LRCLIB's way for Korean songs); -1: another song. */
    static int alias(String t,String want){
        if(t.equals(want))return 0;
        return t.contains("("+want+")")||t.startsWith(want+" (")||want.contains("("+t+")")||want.startsWith(t+" (")?5:-1;
    }
    /** The cover URL (SIZE px) of the best result (best); null when nothing matches (a different song's art is worse than none). */
    static String pick(String json,String artist,String title){return pick(json,artist,title,0);}
    /** durMs: the car's length of the track (0 unknown), for a store that names it otherwise (best). */
    static String pick(String json,String artist,String title,long durMs){
        Map<?,?> m=best(json,artist,title,durMs);String u=m==null?null:(String)m.get("artworkUrl100");
        if(u==null||!u.startsWith("https://"))return null;
        return u.replaceAll("/\\d+x\\d+(bb)?\\.(jpg|png)$","/"+SIZE+"x"+SIZE+"bb.jpg");
    }
    /** The same result's album (collectionName, tags stripped; "" for a single named as the song), release year and genre,
     *  "album\nyear\ngenre" in UTF-8 for the cache; null when nothing matches or it says none of them. */
    static byte[] info(String json,String artist,String title){return info(json,artist,title,0);}
    static byte[] info(String json,String artist,String title,long durMs){
        Map<?,?> m=best(json,artist,title,durMs);if(m==null)return null;
        String al=ArtCache.strip(str(m.get("collectionName"))),d=str(m.get("releaseDate")),g=str(m.get("primaryGenreName")).trim();
        if(al.equalsIgnoreCase(ArtCache.strip(title)))al="";   // "Song - Single": the title again
        String y=d.matches("(19|20)\\d\\d.*")?d.substring(0,4):"";
        if(al.isEmpty()&&y.isEmpty()&&g.isEmpty())return null;
        try{return (al.replace('\n',' ')+"\n"+y+"\n"+g.replace('\n',' ')).getBytes("UTF-8");}catch(java.io.UnsupportedEncodingException e){throw new IllegalStateException(e);}
    }
    /** The cached info back, {album, year, genre}; null for none (NONE, or not three fields). */
    static String[] info(byte[] b){
        if(b==null||b.length<2)return null;
        try{String[] f=new String(b,"UTF-8").split("\n",-1);return f.length==3?f:null;}catch(java.io.UnsupportedEncodingException e){return null;}
    }
    /** The car's 가사 없음 for a track LRCLIB has no synced lyrics for (CarOutlet.noLyrics). */
    /** Tracks the search found no art for (owner 12-12): not asked again for this long, across starts (each start asked up to
     *  20 again on Wi-Fi: ArtFill.auto). 3 days (was 7, issue #11): a new song reaches the store in days, and the length
     *  match (best) finds more now. */
    static final long MISS_MS=3L*86400000L;
    /** A kept list ("key\twall ms" lines) read at now: the keys still within MISS_MS (a clock set back: kept), each once. */
    static java.util.Map<String,Long> missed(String text,long now){
        java.util.Map<String,Long> m=new java.util.LinkedHashMap<String,Long>();if(text==null)return m;
        for(String l:text.split("\n")){int t=l.lastIndexOf('\t');if(t<=0)continue;
            try{long at=Long.parseLong(l.substring(t+1).trim());if(now-at<MISS_MS)m.put(l.substring(0,t),at);}catch(NumberFormatException e){/* a broken line */}}
        return m;
    }
    /** What failed on the way (a timeout, no answer: not "none found"): asked again after a minute, or when the network is back. */
    static final class Retry{
        static final long WAIT_MS=60000;
        private final Map<String,Long> at=new java.util.HashMap<String,Long>();
        synchronized void failed(String k,long now){at.put(k,now);}
        synchronized boolean waits(String k,long now){Long t=at.get(k);return t!=null&&now-t<WAIT_MS;}
        synchronized void clear(){at.clear();}
    }
    static String missedLine(String key,long at){return key.replace('\n',' ').replace('\t',' ')+"\t"+at+"\n";}
    static String noLyricsLine(String key){StringBuilder b=new StringBuilder(80).append("{\"cmd\":\"nolyr\",\"k\":");com.veloster.vehicle.MediaLine.json(b,key);return b.append('}').toString();}
    /** {"cmd":"inf","k","al","yr","g"} for the car (CarOutlet.info): one short line. */
    static String infoLine(String key,String[] f){
        StringBuilder b=new StringBuilder(160).append("{\"cmd\":\"inf\",\"k\":");com.veloster.vehicle.MediaLine.json(b,key);
        b.append(",\"al\":");com.veloster.vehicle.MediaLine.json(b,f[0]);b.append(",\"yr\":");com.veloster.vehicle.MediaLine.json(b,f[1]);
        b.append(",\"g\":");com.veloster.vehicle.MediaLine.json(b,f[2]);return b.append('}').toString();
    }
    private static String str(Object o){return o instanceof String?(String)o:"";}
    /** The search result whose artist and title match best: the title must match (tags stripped, case folded; or with the
     *  other-language name in brackets, alias), then the artist (another one only when it is the top result's: the store
     *  spells Korean artists in Latin, "IU" for 아이유). None: with the car's length known (durMs > 0), the first result
     *  within DUR_MS of it by the same artist or the top result's that is not an instrumental, karaoke or MR (issue #11: the US store names Korean songs in English,
     *  "Through the Night" for 밤편지, and lists them by relevance). Null when none does. */
    static Map<?,?> best(String json,String artist,String title){return best(json,artist,title,0);}
    static final long DUR_MS=2000;
    private static final java.util.regex.Pattern INST=java.util.regex.Pattern.compile("(?i)(\\binst\\b|instrumental|karaoke|\\bmr\\b)");
    static Map<?,?> best(String json,String artist,String title,long durMs){
        if(json==null)return null;
        Map<String,Object> j;try{j=com.veloster.vehicle.SettingsBackup.parseJson(json);}catch(RuntimeException e){return null;}
        Object rs=j==null?null:j.get("results");if(!(rs instanceof List))return null;
        String want=fold(ArtCache.key(artist,title));int nl=want.indexOf('\n');if(nl<0)return null;
        String wa=want.substring(0,nl),wt=want.substring(nl+1);
        Map<?,?> best=null,near=null;int score=0;String top=null;
        for(Object o:(List<?>)rs){if(!(o instanceof Map))continue;Map<?,?> m=(Map<?,?>)o;
            Object a=m.get("artistName"),t=m.get("trackName"),u=m.get("artworkUrl100"),d=m.get("trackTimeMillis");
            if(!(t instanceof String)||!(u instanceof String))continue;
            String k=fold(ArtCache.key(a instanceof String?(String)a:"",(String)t));int i=k.indexOf('\n');String ka=k.substring(0,i);
            if(top==null)top=ka;
            int ts=alias(k.substring(i+1),wt),s=artistScore(ka,wa);
            if(ts>=0){if(s==0&&!ka.equals(top))continue;s=s*10+10-ts;if(s>score){score=s;best=m;}continue;}   // a title match by another artist only as the top result's ("Sung Si Kyung | 두 사람" for 성시경)
            if(near==null&&durMs>0&&d instanceof Number&&Math.abs(((Number)d).longValue()-durMs)<=DUR_MS
                &&(s>1||ka.equals(top))&&!INST.matcher((String)t).find())near=m;}
        return best!=null?best:near;
    }
    static List<String> parts(String key,byte[] img){return parts("art",key,img);}
    /** The command lines for an image (cmd art) or lyrics (cmd lyr): offset, total, base64 of PART bytes each (a line stays far
     *  under the car's 16 KB). */
    static List<String> parts(String cmd,String key,byte[] img){
        List<String> out=new ArrayList<String>();
        for(int o=0;o<img.length;o+=PART){int n=Math.min(PART,img.length-o);
            StringBuilder b=new StringBuilder(n*4/3+160).append("{\"cmd\":\"").append(cmd).append("\",\"k\":");com.veloster.vehicle.MediaLine.json(b,key);
            b.append(",\"o\":").append(o).append(",\"n\":").append(img.length).append(",\"d\":\"").append(BtUpdate.b64(img,o,n)).append("\"}");
            out.add(b.toString());}
        return out;
    }
}
