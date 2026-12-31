package com.veloster.vehicle;

/** The outlet's now-playing line, {"media":1,"src","title","artist","album","pos","dur","play","art","k"} (pos, dur: ms, -1
 *  unknown; play: 1 playing, 0 paused, -1 unknown; art: the head unit has art for it, its own or kept; ly: it has synced lyrics for it; inf: it has the phone's track info (MediaState.Info); k: ArtCache.key, what
 *  the phone sends art back for; rp: USB · 내 음악's play mode, this car takes 랜덤 · 반복), or {"media":0} when nothing plays. Only when it changes: a new track or source, art, play
 *  state, or the position off where it should be by more than 0.5 s (a seek, a stall; 12-31, was 1 s: the phone's lyrics were up to 1 s off the car's), looked at as each
 *  position report comes (VehicleDash.mediaOut, MediaState.moved); the phone runs the clock in between. Plain Java. */
public final class MediaLine {
    /** Off by more than this from the clock the phone runs: sent. Looked at only as a report comes, so never more lines than
     *  reports, and a steady track sends nothing. A source in whole seconds (Android Auto) whose reports sit on the edge of one may
     *  step by 1 s on the car: the phone steps with it. */
    static final long SEEK_MS=500;
    private String sent="";private long sentPos=-1,sentAt;private boolean sentPlaying;
    public String next(MediaState.Snapshot s,boolean art,long now){
        if(s==null||s.title.length()==0){if(sent.equals("0"))return null;sent="0";return "{\"media\":0}";}
        boolean radio=MediaState.sourceOf(s.source)==MediaState.RADIO;   // a station, not a song: no key, nothing for the phone to look up (an older phone too)
        String key=radio?"":ArtCache.key(s.artist,s.title);
        long pos=s.positionMs<0?-1:s.positionMs+(s.playState==1&&s.timeAgeMs>0?s.timeAgeMs:0);
        String id=s.source+"\n"+s.title+"\n"+s.artist+"\n"+s.album+"\n"+s.durationMs+"\n"+s.playState+"\n"+art+"\n"+(s.lyrics!=null)+"\n"+s.playMode;
        boolean playing=s.playState==1;
        long expect=sentPos<0?-1:sentPos+(sentPlaying?now-sentAt:0);
        if(id.equals(sent)&&(pos<0||expect>=0&&Math.abs(pos-expect)<=SEEK_MS))return null;
        sent=id;sentPos=pos;sentAt=now;sentPlaying=playing;
        StringBuilder b=new StringBuilder(256).append("{\"media\":1,\"src\":");json(b,s.source);
        b.append(",\"title\":");json(b,s.title);b.append(",\"artist\":");json(b,s.artist);b.append(",\"album\":");json(b,s.album);
        b.append(",\"pos\":").append(pos).append(",\"dur\":").append(s.durationMs).append(",\"play\":").append(s.playState)
         .append(",\"art\":").append(art||radio).append(",\"ly\":").append(s.lyrics!=null||radio).append(",\"inf\":").append(s.info||radio);
        if(s.playMode>=0)b.append(",\"rp\":").append(s.playMode);
        b.append(",\"k\":");json(b,key);
        return b.append('}').toString();
    }
    public static void json(StringBuilder b,String s){
        b.append('"');for(int i=0;i<s.length();i++){char c=s.charAt(i);
            if(c=='"'||c=='\\')b.append('\\').append(c);else if(c=='\n')b.append("\\n");else if(c<0x20)b.append(' ');else b.append(c);}
        b.append('"');
    }
}
