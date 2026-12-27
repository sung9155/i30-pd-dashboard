package com.veloster.vehicle;

/** 라디오 (owner 12-27): the stock radio's station as a title, values from outside in range only, its saved stations as buttons on
 *  the 음악 screen (none: none drawn), 랜덤 · 반복 beside USB's keys, and nothing for the phone to look up. */
public final class RadioTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static PitRenderer screen(MediaState m){PitRenderer r=new PitRenderer();r.setSymmetric(true);r.setPage(ClusterPicker.page(ClusterPicker.MUSIC));MusicFullTest.shape(480,false,false);show(r,m);return r;}
    static void show(PitRenderer r,MediaState m){MusicFullTest.draw(r,m.snapshot(1000),1000,480);}
    static Taps taps(PitRenderer r){Taps t=new Taps();r.taps(t);return t;}
    static int named(PitRenderer r,String start){int n=0;for(Taps.El e:taps(r).list)if(e.id.startsWith(start))n++;return n;}
    public static void main(String[] a){
        MusicCluster.full=false;MediaState m=new MediaState();m.mode(2);
        check(m.radio(Float.valueOf(95.9f),"가상방송",1000),"FM");
        MediaState.Snapshot s=m.snapshot(1000);
        check(s.source.equals("Radio")&&s.title.equals("가상방송")&&s.artist.equals("FM 95.9 MHz")&&s.khz==95900&&MediaState.keys(s)==0,"name over frequency: "+s.title+" / "+s.artist);
        check(!m.notice(2000)&&!m.snapshot(2000).notice,"no song change notice over it");
        m.radio(Float.valueOf(107.75f),"",1000);check(m.snapshot(1000).title.equals("107.75 MHz")&&m.snapshot(1000).artist.equals("FM"),"no name: the frequency");
        m.mode(4);m.radio(Integer.valueOf(1134),null,1000);check(m.snapshot(1000).title.equals("1134 kHz")&&m.snapshot(1000).artist.equals("AM"),"AM");
        for(Object bad:new Object[]{null,"95.9",Float.NaN,Float.valueOf(1e9f),Float.valueOf(-3),Integer.valueOf(0),Integer.valueOf(95900),Integer.valueOf(Integer.MIN_VALUE)})
            check(!m.radio(bad,"x",1000)&&m.snapshot(1000).khz==1134,"out of range: "+bad);
        String line=new MediaLine().next(m.snapshot(1000),false,1000);
        check(line.contains("\"k\":\"\"")&&line.contains("\"art\":true")&&line.contains("\"ly\":true")&&line.contains("\"inf\":true")&&!line.contains("\"rp\""),"nothing for the phone to look up: "+line);
        // the saved stations: in range, once each, FM first; nothing usable: no buttons
        check(java.util.Arrays.equals(RadioPresets.pick(new int[][]{{1,1134},{2,95900},{4,95900},{4,107700},{2,0},{1,95900},{9,89100},null}),new int[]{95900,107700,1134}),"picked");
        check(RadioPresets.pick(new int[][]{{2,0}})==null&&RadioPresets.pick(new int[0][])==null&&RadioPresets.number(null)==-1&&RadioPresets.number("x")==-1,"none");
        PitRenderer r=screen(m);check(named(r,"music.station")==0&&named(r,"music.key")==0,"no saved ones: none drawn");
        m.presets(new int[]{95900,1134});show(r,m);check(named(r,"music.station")==2&&named(r,"music.page")==0,"two");
        CassetteCluster.keyCmd=0;check(MusicFullTest.press(r,"music.station95900")&&CassetteCluster.consumeKeyCmd()==95900,"a tap asks for that station");
        m.presets(new int[]{89100,91900,93100,95900,97300,101300,107700,1134});show(r,m);check(named(r,"music.station")==5,"eight: five and the page key");
        check(MusicFullTest.press(r,"music.page")&&CassetteCluster.consumeKeyCmd()==0,"the page key sends nothing");show(r,m);
        check(named(r,"music.station")==3&&MusicFullTest.el(r,"music.station1134").state.equals("selected"),"the rest, the station on marked");
        m.presets(new int[]{89100,91900,93100,95900,97300,101300,107700,1134});show(r,m);check(named(r,"music.station")==3,"read again the same: the page stays");
        // 랜덤 · 반복
        MediaState u=new MediaState();u.mode(0x31);u.update(0,true,"Song",true,"Me",true,0,true,200000,false,1000);u.playMode(0,7);show(r,u);
        check(named(r,"music.key")==3&&MusicFullTest.el(r,"music.random").state.equals("on")&&MusicFullTest.el(r,"music.repeat").state.equals("off"),"USB: five, 랜덤 on");
        check(MusicFullTest.press(r,"music.repeat")&&CassetteCluster.consumeKeyCmd()==MusicCluster.REPEAT&&MusicFullTest.press(r,"music.key1")&&CassetteCluster.consumeKeyCmd()==MusicCluster.TOGGLE,"their taps");
        for(Taps.El e:taps(r).list)if(e.id.startsWith("music.key")||e.id.startsWith("music.r"))for(Taps.El o:taps(r).list)check(o.id.equals(e.id)||o.b<=e.t||o.t>=e.b||o.l>=e.r-.01f||e.l>=o.r-.01f,e.id+" over "+o.id);
        System.out.println("PASS RadioTest");
    }
}
