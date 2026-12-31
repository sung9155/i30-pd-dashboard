package com.veloster.vehicle;

/** Merges partial OEM widget updates. Times are received milliseconds, never extrapolated. */
public final class MediaState {
    /** 오프라인 표시 (P1): the phone app's "오프라인 · 3시간 전" while it has no internet (lyrics cannot be looked up), null
     *  when online and always on the car. The 음악 screen shows it where 가사 없음 would be. */
    public static volatile String offline;
    public static final String[] ACTIONS={"com.hkmc.audio.usb.widgetupdate","com.hkmc.audio.btaudio.widgetupdate",
        "com.hkmc.audio.ipod.widgetupdate","com.hkmc.dipoaudio.widgetupdate","com.hkmc.gpmaudio.widgetupdate",
        "com.hkmc.audio.mymusic.widgetupdate","com.hkmc.radio.widgetupdate"};
    private static final String[] SOURCES={"USB","Bluetooth","iPod","CarPlay","Android Auto","My Music","Radio"};
    /** 내 음악's AV mode is 0x37 on V141; on firmware where it is another one it is still learned from the first mode that is
     *  not one of the others and comes right before 내 음악's titled update (myMode). The radio's: FM 2, AM 4 (MODES has FM's). */
    private static final int[] MODES={0x31,0x36,0x34,0x73,0x74,0x37,0x2};
    public static final int MY_MUSIC=5,RADIO=6;
    /** Tuning ranges of the Korean unit, kHz: a number inside one also says which band it is. */
    static final int FM_LO=87500,FM_HI=108000,AM_LO=531,AM_HI=1602;
    static boolean fm(int khz){return khz>=FM_LO&&khz<=FM_HI;}
    static boolean am(int khz){return khz>=AM_LO&&khz<=AM_HI;}
    private int myMode=-1,unknownMode=-1;
    /** A source by the name a Snapshot (and the outlet's media line) gives it, -1 unknown. */
    public static int sourceOf(String name){for(int i=0;i<SOURCES.length;i++)if(SOURCES[i].equals(name))return i;return -1;}
    public static int modeForSource(String source){for(int i=0;i<SOURCES.length;i++)if(SOURCES[i].equals(source))return MODES[i];return -1;}
    /** The transport keys drawn for a track (owner 12-20: a key the source cannot take is not drawn): 3 ◀◀ ▶/❚❚ ▶▶ (USB, BT,
     *  iPod, Android Auto, 내 음악), 2 ◀◀ ▶▶ (CarPlay: DiPO takes no play / pause, MediaControl.toggle, item 253), 0 no row (the
     *  radio, no track; 내 음악 of a car too old to press it: playMode -1). The 음악 screen, 레이스 · F1 media, 8비트 and 카세트, on the car and the phone. */
    public static int keys(Snapshot m){int s=m==null?-1:sourceOf(m.source);return s==3?2:s>=0&&s<=4||s==MY_MUSIC&&m.playMode>=0?3:0;}
    /** 랜덤 · 반복 can be pressed (USB, 내 음악: their play mode is known, or taken as 순서대로 until the stock app says). */
    public static boolean modeKeys(Snapshot m){return m!=null&&m.playMode>=0;}
    /** The stock players' play mode (their widget updates' "repeat"): which ones shuffle, which repeat one song. */
    public static boolean shuffled(int mode){return mode==7||mode==9||mode==10||mode==12||mode==14;}
    public static boolean repeatsOne(int mode){return mode==1||mode==12||mode==14;}
    /** What key i of n sends (VehicleDash.mediaKey): -1 ◀◀, 0 ▶/❚❚, 1 ▶▶. */
    public static int keyCmd(int n,int i){return n==3?i-1:i==0?-1:1;}
    /** Key i of n over a row whose three keys stand at l / r (left, right edges): the three as they are; the two with the outer
     *  ones' widths and the row's own gap, centred on the row (no hole where ▶/❚❚ was). {left, right}. */
    public static float[] keyX(float[] l,float[] r,int n,int i){
        if(n==3)return new float[]{l[i],r[i]};
        float w0=r[0]-l[0],w2=r[2]-l[2],gap=l[1]-r[0],x=(l[0]+r[2]-w0-gap-w2)/2;
        return i==0?new float[]{x,x+w0}:new float[]{x+w0+gap,x+w0+gap+w2};
    }
    private static final long SETTLE_MS=600,NOTICE_MS=5000;
    /** A little over the phone's ASK_AGAIN_MS (ArtFill): it asks again only that long after a none. */
    static final long RETRY_MS=35000;
    private final Track[] tracks=new Track[ACTIONS.length];
    private int active=-1;
    private boolean modeKnown;
    /** USB's and 내 음악's play mode, kept over tracks: 0 until the stock app says; -1: this source's keys cannot be pressed (the phone with an older car). */
    private int usbMode=0,myPlayMode=0;
    /** The play mode the stock app sent (0-14), or from the car's line (-1: none in it). */
    public synchronized void playMode(int source,int mode){
        if(mode<-1||mode>14)return;if(source==0)usbMode=mode;else if(source==MY_MUSIC)myPlayMode=mode;}
    /** The stock radio's stations (RadioPresets, kHz, FM first), null: none or not read; the station on now. */
    private volatile int[] presets;private int khz;
    public void presets(int[] stations){if(!java.util.Arrays.equals(presets,stations))presets=stations;}   // read again the same: the same array, the page stays
    /** The radio's station (the stock radio's widget update, only while it plays): frequency a Float in MHz (FM) or an Integer
     *  in kHz (AM), the station's name or "". Out of range: nothing. The name with "FM 95.9 MHz" under it, or without a name the
     *  frequency with the band under it. No track-change notice: the stock radio shows its own. */
    public synchronized boolean radio(Object frequency,String name,long now){
        int k=khz(frequency);if(k<0)return false;
        String band=fm(k)?"FM":"AM",f=mhz(k)+(fm(k)?" MHz":" kHz"),n=clean(name);khz=k;
        update(RADIO,true,n.isEmpty()?f:n,true,n.isEmpty()?band:band+" "+f,false,-1,false,-1,false,now);
        playback(RADIO,1);if(active==RADIO)pendingAt=-1;
        return true;
    }
    static int khz(Object f){
        if(f instanceof Float){float m=((Float)f).floatValue();int k=m>=87&&m<=109?Math.round(m*1000):-1;return fm(k)?k:-1;}   // NaN: neither
        if(f instanceof Integer){int k=((Integer)f).intValue();return am(k)?k:-1;}
        return -1;}
    /** 95900 as "95.9", 1134 as "1134" (no String.format: made for a key's label too). */
    static String mhz(int khz){return fm(khz)?khz/1000+"."+khz%1000/100+(khz%100==0?"":String.valueOf(khz%100/10)):String.valueOf(khz);}
    private String announced="";
    private long pendingAt=-1,noticeUntil;
    private long artSerial;
    private static final class Track {
        String title="",artist="",album="";
        int playState=-1;
        boolean advancing;   // the position is climbing with real time: playing, even when the OEM flag says otherwise (BT reports playing_state false while it plays)
        boolean stalled;   // two reports at the same place: paused, for a source with no play flag (BT, 12-21: it keeps reporting while paused)
        long position=-1,duration=-1,timeAt=-1;
        String artworkUri="";byte[] artworkBytes;long artworkRevision;
        long artFailed,artFailedAt;boolean artLogged;   // the stock art's revision that could not be shown (0: none), when, and whether its first reading is logged (artRead)
        void noFail(){artFailed=0;artLogged=false;}
        /** Art to show, or not read yet. Failed: none, also while the stock app sends the address again (it may do so every
         *  second), until a read works; an address nobody has read RETRY_MS on (screen off: no loader) counts again, so the
         *  phone asks and that reads it. */
        boolean hasArt(long now){return (artworkBytes!=null||artworkUri.length()>0)&&(artFailed==0||artFailed!=artworkRevision&&now-artFailedAt>=RETRY_MS);}
        /** 카세트's own (BT): the album the phone names over AVRCP, and what asking for it came to. Not album: that one is shown. */
        String tag="";int tagRead;long song;
        void newSong(long n){song=n;tag="";tagRead=TAG_UNREAD;}
        Lrc lyrics;   // from the phone (lyrics()), by the track's key
        Info info;   // from the phone (info()), by the track's key
    }
    /** What the phone's iTunes search knows of a track (album, release year, genre; "" when it has not), made once when it
     *  comes, so a frame reads strings and allocates nothing. meta: year · genre, "" when neither. */
    public static final class Info{
        public final String album,year,genre,meta;
        public Info(String album,String year,String genre){
            this.album=clean(album);this.year=clean(year);this.genre=clean(genre);
            meta=this.year.isEmpty()?this.genre:this.genre.isEmpty()?this.year:this.year+" · "+this.genre;
        }
        public boolean empty(){return album.isEmpty()&&meta.isEmpty();}
    }
    /** Track info the phone sent, by ArtCache.key, the last 100 (memory only, like LYRICS; the phone keeps it on disk). */
    private static final java.util.LinkedHashMap<String,Info> INFO=new java.util.LinkedHashMap<String,Info>(16,.75f,true){
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String,Info> e){return size()>100;}};
    /** Lyrics the phone sent, by ArtCache.key, the last 40 (a track played again finds them; memory only, the phone keeps them on disk). */
    private static final java.util.LinkedHashMap<String,Lrc> LYRICS=new java.util.LinkedHashMap<String,Lrc>(16,.75f,true){
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String,Lrc> e){return size()>40;}};
    public static final class Snapshot {
        /** album: the stock app's (BT metadata) first, else the phone's (Info); meta (year · genre) only from the phone, "" none. */
        public final String source,title,artist,album,meta,year;
        /** The phone's Info is here (the outlet's media line says so: inf). */
        public final boolean info;
        public final long positionMs,durationMs,timeAgeMs;
        public final boolean notice;
        public final long noticeAgeMs,artworkRevision;
        public final String artworkUri;
        public final byte[] artworkBytes;
        /** The track has art of its own (not known to be unreadable): what the outlet tells the phone, with the kept one. */
        public final boolean hasArt;
        /** 카세트 (BT): the album over AVRCP, "" none, and TAG_*. */
        final String tag;final int tagRead;
        private final MediaState owner;
        /** What reading this snapshot's art came to (ArtworkLoader, any thread): MediaState.artRead. */
        public boolean artRead(boolean shown,long now){return owner.artRead(artworkRevision,shown,now);}
        public final int playState;
        /** USB, 내 음악: the stock player's play mode (shuffled, repeatsOne), -1 other sources or keys that cannot be pressed. */
        public final int playMode;
        /** The radio: the station on (kHz, 0 none) and the stock radio's saved ones (null: none). */
        public final int khz;public final int[] presets;
        /** The track's synced lyrics, or null. */
        public final Lrc lyrics;
        /** The phone looked them up and there are none (Lrc.NONE): 가사 없음, not while it is still looking or offline (offline). */
        public final boolean noLyrics;
        /** Where the track is now: the received position, run on while it plays (ms), -1 unknown. */
        public long nowMs(){if(positionMs<0)return -1;long p=positionMs+(playState==1&&timeAgeMs>0?timeAgeMs:0);return durationMs>0?Math.min(p,durationMs):p;}
        /** Where the synced lyrics are now: nowMs moved by 가사 싱크, 모든 곡 + 이 곡 (LyricSync, owner 12-30), -1 unknown. */
        public long lyricMs(){long p=nowMs();return p<0?p:Math.max(0,p+LyricSync.get(this));}
        private Snapshot(MediaState owner,long now,String s,String t,String a,long p,long d,long age,boolean n,long noticeAge,Track track){
            this.owner=owner;hasArt=track!=null&&track.hasArt(now);tag=track==null?"":track.tag;tagRead=track==null?TAG_UNREAD:track.tagRead;
            int src=sourceOf(s);playMode=src==0?owner.usbMode:src==MY_MUSIC?owner.myPlayMode:-1;khz=src==RADIO?owner.khz:0;presets=src==RADIO?owner.presets:null;
            source=s;title=t;artist=a;Info in=track==null?null:track.info;
            album=track==null?"":track.album.length()>0||in==null?track.album:in.album;meta=in==null?"":in.meta;year=in==null?"":in.year;info=in!=null;positionMs=p;durationMs=d;timeAgeMs=age;notice=n;
            noticeAgeMs=noticeAge;artworkRevision=track==null?0:track.artworkRevision;
            artworkUri=track==null?"":track.artworkUri;artworkBytes=track==null?null:track.artworkBytes;lyrics=track==null||track.lyrics==Lrc.NONE?null:track.lyrics;noLyrics=track!=null&&track.lyrics==Lrc.NONE;
            playState=track==null?-1:(track.advancing&&age>=0&&age<3000?1:track.playState<0&&track.stalled?0:track.playState);   // a climbing position overrides a stuck OEM flag; with no flag (BT) a standing one is a pause
        }
        public boolean hasProgress(){return positionMs>=0 && durationMs>0;}
        public float progress(){return hasProgress()?Math.min(1f,positionMs/(float)durationMs):0;}
    }
    /** State-only updates neither invent progress nor trigger a track-change popup. */
    public synchronized void playback(int source,int state){
        if(source<0||source>=tracks.length||state< -1||state>1)return;
        if(tracks[source]==null)tracks[source]=new Track();
        if(tracks[source].playState!=state)moved++;
        tracks[source].playState=state;
    }
    /** A play flag that is right (Android Auto's "state", the phone's copy of the car's, and from 12-31 every stock player's but BT's:
     *  CarPlay sends it without a position): on again runs from where it stood, not on by the time it was paused; a pause stops the clock at once where
     *  it had run to, not on for up to 3 s by the climbing-position guess (advancing, for BT's stuck flag) and then back
     *  (issue #11, 12-12). */
    public synchronized void playbackSure(int source,int state,long now){
        if(source<0||source>=tracks.length||state< -1||state>1)return;
        Track t=tracks[source];if(t==null)tracks[source]=t=new Track();
        if(state==0){
            boolean ran=t.playState==1||t.advancing&&t.timeAt>=0&&now-t.timeAt<3000;
            if(ran&&t.position>=0&&t.timeAt>=0&&now>t.timeAt){t.position+=now-t.timeAt;if(t.duration>0)t.position=Math.min(t.position,t.duration);}
            if(t.timeAt>=0)t.timeAt=now;
            if(t.advancing)moved++;t.advancing=false;
        }else if(state==1&&t.playState==0&&!t.advancing&&t.timeAt>=0)t.timeAt=now;
        playback(source,state);
    }
    /** Counts the position reports and play changes: the outlet sends a seek, a pause or a stall at once (VehicleDash.mediaOut). */
    public volatile int moved;
    public synchronized void dismissNotice(){
        if(active>=0&&tracks[active]!=null)announced=active+"\n"+tracks[active].title+"\n"+tracks[active].artist;
        pendingAt=-1;noticeUntil=0;
    }
    /** A music source is on but its track has no title yet (or the source is not known): MediaReceiver asks once more. */
    public synchronized boolean titleMissing(){return !modeKnown||active>=0&&active<tracks.length&&(tracks[active]==null||tracks[active].title.isEmpty());}
    public static int source(String action){for(int i=0;i<ACTIONS.length;i++)if(ACTIONS[i].equals(action))return i;return -1;}
    public synchronized void mode(int mode){
        int next=mode==0x31?0:mode==0x36?1:mode==0x34?2:mode==0x73?3:mode==0x74?4:mode==0x37||mode==myMode&&myMode>=0?MY_MUSIC:mode==0x2||mode==0x4?RADIO:-1;
        unknownMode=next<0&&mode>0?mode:-1;   // 0: no mode at all, never 내 음악's
        if(!modeKnown || active!=next){
            active=next;pendingAt=-1;noticeUntil=0;announced="";
            if(next>=0){tracks[next]=new Track();tracks[next].artworkRevision=++artSerial;}
        }
        modeKnown=true;
    }
    /** The stock audio is off, or the device that played is gone: no track, whatever the stock apps still send, until the next
     *  mode. A pause is not this: its track stays. */
    public void off(){mode(0);}
    private static String clean(String value){
        if(value==null)return "";
        StringBuilder b=new StringBuilder();
        for(int i=0;i<value.length() && b.length()<256;i++){
            char c=value.charAt(i);b.append(Character.isISOControl(c)?' ':c);
        }
        return b.toString().trim();
    }
    public synchronized void update(int source,boolean hasTitle,String title,boolean hasArtist,String artist,
            boolean hasPosition,long position,boolean hasDuration,long duration,boolean invisible,long now){
        if(source<0 || source>=tracks.length)return;
        Track t=tracks[source];if(t==null)tracks[source]=t=new Track();
        // USB, iPod, 내 음악: invisible hides the time only (순정 홈 WidgetAvView.mTimeInVisible), and a new USB track's title comes
        // with it (MusicService.onPlayReady, isResponseCurrentData false; a restart of the same one has none): a track, not the end of one.
        if(invisible&&!(source!=1&&source!=3&&source!=4&&hasTitle&&clean(title).length()>0)){
            tracks[source]=new Track();
            if(active==source){if(!modeKnown)active=-1;pendingAt=-1;noticeUntil=0;announced="";}
            return;
        }
        String before=t.title+"\n"+t.artist,from=t.artist;boolean other=false;
        if(hasTitle){
            String next=clean(title);
            if(!t.title.equals(next)){
                // A new track must not inherit the previous track's elapsed time or artist.
                other=true;t.position=-1;t.duration=-1;t.timeAt=-1;t.advancing=false;t.stalled=false;
                t.artworkUri="";t.artworkBytes=null;t.artworkRevision=++artSerial;t.noFail();t.album="";
                if(!hasArtist)t.artist="";
            }
            t.title=next;
        }
        if(hasArtist)t.artist=clean(artist);
        if(other||!from.isEmpty()&&!t.artist.isEmpty()&&!from.equals(t.artist))t.newSong(++songs);
        if(hasPosition){
            if(t.position>=0&&t.timeAt>=0&&position>=0&&now-t.timeAt>400){long dp=position-t.position,dt=now-t.timeAt;t.advancing=dp>dt/2&&dp<dt*4;t.stalled=dp>=0&&dp<dt/4;}   // climbing with real time = playing, standing = paused
            t.position=position>=0?position:-1;t.timeAt=now;moved++;
        }
        if(hasDuration)t.duration=duration>0?duration:-1;
        boolean switched=(!modeKnown||source==MY_MUSIC&&unknownMode>=0&&myMode<0) && hasTitle && t.title.length()>0 && active!=source;
        if(switched&&source==MY_MUSIC&&unknownMode>=0){myMode=unknownMode;unknownMode=-1;}   // 내 음악 started right after that mode: its value
        if(switched)active=source;
        if(!before.equals(t.title+"\n"+t.artist)){String k=ArtCache.key(t.artist,t.title);synchronized(LYRICS){t.lyrics=LYRICS.get(k);t.info=INFO.get(k);}}
        if(active==source){
            if(t.title.length()==0){pendingAt=-1;noticeUntil=0;announced="";}
            else if(switched || !before.equals(t.title+"\n"+t.artist))pendingAt=now;
        }
    }
    public synchronized void artwork(int source,boolean hasUri,String uri,byte[] bytes,boolean clear){
        if(source<0||source>=tracks.length)return;
        Track t=tracks[source];if(t==null)tracks[source]=t=new Track();
        if(clear)return;   // keep the track's art: a mid-track 'default' flag (sent on BT position updates) must not wipe it; art resets on a track change
        if(bytes!=null && bytes.length>0 && bytes.length<=2*1024*1024){
            if(!java.util.Arrays.equals(t.artworkBytes,bytes)){
                t.artworkBytes=bytes.clone();t.artworkUri="";t.artworkRevision=++artSerial;
            }
        }else if(hasUri){
            String next=uri==null||uri.length()>2048?"":uri.trim();
            // USB, 내 음악: the music file's path; the stock app has put its cover (embedded or the folder's) in its own files/image,
            // a world-readable PNG, before it says so, and the stock home reads that one (WidgetUtils.getArtwork, stepofspec >= 36: i30 PD 90).
            if((source==0||source==MY_MUSIC) && next.startsWith("/"))next="/data/data/com.daudio.av.app."+(source==0?"usbmusic":"mymusic")+"/files/image";
            if(source==2 && "image".equals(next))next="/data/data/com.daudio.av.app.ipodmusic/files/image";
            if(source==3 && "artwork_update".equals(next))next="/data/data/com.daudio.app.dipo/files/image";
            if(source==4 && "/data/data/com.google.android.projection.sink/files/gpm_artwork".equals(next))next="/data/data/com.google.android.projection.sink/files/image";
            // OEM reuses the same image pathname for subsequent covers.
            t.artworkUri=next;t.artworkBytes=null;t.artworkRevision=++artSerial;
        }
    }
    /** The album line, when the producer sends one ("album"); cleared with a new title. */
    public synchronized void album(int source,String album){
        if(source<0||source>=tracks.length||album==null||tracks[source]==null)return;tracks[source].album=clean(album);
    }
    /** How the album over AVRCP (Snapshot.tag) stands: not asked for, being read, read, none given, the song had changed meanwhile, no answer. */
    static final int TAG_UNREAD=0,TAG_READING=1,TAG_READ=2,TAG_NONE=3,TAG_OTHER=4,TAG_FAILED=5;
    static final String[] TAG={"not asked","reading","read","none","song changed","no answer"};
    private long songs;
    /** The BT song on whose album has not been asked for, now being read: its number, else 0. Once a song. */
    synchronized long tagWanted(){
        Track t=active==1?tracks[1]:null;if(t==null||t.title.isEmpty()||t.tagRead!=TAG_UNREAD)return 0;
        t.tagRead=TAG_READING;return t.song;
    }
    /** That song is still the one on: else nothing is asked. */
    synchronized boolean tagStill(long song){return active==1&&tracks[1]!=null&&tracks[1].song==song;}
    /** What reading it came to (MediaControl.bluetoothAlbum, null: no answer). Dropped when the song has changed since. */
    synchronized void tag(long song,String[] read){
        if(!tagStill(song))return;
        Track t=tracks[1];
        if(read==null)t.tagRead=TAG_FAILED;
        else if(!t.title.equals(clean(read[1])))t.tagRead=TAG_OTHER;
        else{t.tag=clean(read[0]);t.tagRead=t.tag.isEmpty()?TAG_NONE:TAG_READ;}
    }
    /** The art key (ArtCache.key) of a source's track now, "" when none. */
    public synchronized String key(int source){Track t=source>=0&&source<tracks.length?tracks[source]:null;return t==null?"":ArtCache.key(t.artist,t.title);}
    /** What reading the art of that revision came to: shown, there is a picture (the stock one, or
     *  the one kept for the track). Not shown: the track counts as one without art (hasArt, fill), until a new address or
     *  image from the stock app is read. A revision that is gone (the next track, a newer address) changes nothing. True:
     *  the track's first result, to be logged. */
    synchronized boolean artRead(long revision,boolean shown,long now){
        for(Track t:tracks)if(t!=null&&t.artworkRevision==revision&&(t.artworkBytes!=null||t.artworkUri.length()>0)){
            t.artFailed=shown?0:revision;t.artFailedAt=now;
            boolean first=!t.artLogged;t.artLogged=true;return first;
        }
        return false;
    }
    /** Why art could not be read, for the log: never the path (the exception's message has it). */
    static String artWhy(Exception e){
        String m=String.valueOf(e.getMessage());
        return e instanceof SecurityException||m.contains("EACCES")||m.contains("EPERM")||m.contains("ermission denied")?"denied"
            :e instanceof java.io.FileNotFoundException?"missing":e.getClass().getSimpleName();
    }
    /** Art from elsewhere (the cache, the phone) for the playing track named by key: taken only while that track has none of its
     *  own, or its own could not be read (artRead). */
    public synchronized boolean fill(String key,byte[] bytes){
        if(active<0||key==null||key.isEmpty()||bytes==null||bytes.length==0||bytes.length>2*1024*1024)return false;
        Track t=tracks[active];if(t==null||!key.equals(ArtCache.key(t.artist,t.title))||(t.artworkBytes!=null||t.artworkUri.length()>0)&&t.artFailed!=t.artworkRevision)return false;
        t.artworkBytes=bytes.clone();t.artworkUri="";t.artworkRevision=++artSerial;t.artFailed=0;return true;
    }
    /** Lyrics from the phone for the track named by key: kept, and shown when that track is the one playing (any source). */
    public synchronized boolean lyrics(String key,Lrc l){
        if(key==null||key.isEmpty()||l==null)return false;
        synchronized(LYRICS){Lrc had=LYRICS.get(key);if(l==Lrc.NONE&&had!=null&&had!=Lrc.NONE)return false;LYRICS.put(key,l);}   // none never over real lyrics
        boolean on=false;for(Track t:tracks)if(t!=null&&key.equals(ArtCache.key(t.artist,t.title))){t.lyrics=l;on|=t==(active>=0?tracks[active]:null);}
        return on;
    }
    /** Track info from the phone for the track named by key: kept, and shown when that track is the one playing (any source). */
    public synchronized boolean info(String key,Info in){
        if(key==null||key.isEmpty()||in==null)return false;
        synchronized(LYRICS){INFO.put(key,in);}
        boolean on=false;for(Track t:tracks)if(t!=null&&key.equals(ArtCache.key(t.artist,t.title))){t.info=in;on|=t==(active>=0?tracks[active]:null);}
        return on;
    }
    /** snapshot(now).notice without the snapshot: the frame's pacing asks it every tick. */
    public synchronized boolean notice(long now){return active>=0&&noticed(settled(now),now);}
    private boolean noticed(Track t,long now){return t.title.length()>0 && now<noticeUntil;}
    /** The playing track, its change announced once it has stood SETTLE_MS. */
    private Track settled(long now){
        Track t=tracks[active];
        if(pendingAt>=0 && now-pendingAt>=SETTLE_MS){
            String key=active+"\n"+t.title+"\n"+t.artist;
            if(!announced.equals(key)){announced=key;noticeUntil=pendingAt+SETTLE_MS+NOTICE_MS;}
            pendingAt=-1;
        }
        return t;
    }
    public synchronized Snapshot snapshot(long now){
        if(active<0)return new Snapshot(this,now,"","","",-1,-1,-1,false,0,null);
        Track t=settled(now);
        return new Snapshot(this,now,SOURCES[active],t.title,t.artist,t.position,t.duration,
            t.timeAt<0?-1:Math.max(0,now-t.timeAt),noticed(t,now),
            Math.max(0,now-(noticeUntil-NOTICE_MS)),t);
    }
    public static String time(long ms){
        if(ms<0)return "—";
        long seconds=ms/1000;return seconds/60+":"+(seconds%60<10?"0":"")+seconds%60;
    }
}
