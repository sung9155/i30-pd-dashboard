package com.i30pd.seconddisplay;

import com.veloster.vehicle.ArtCache;
import com.veloster.vehicle.CarOutlet;
import com.veloster.vehicle.MediaLine;
import com.veloster.vehicle.MediaState;
import java.io.File;
import java.nio.file.Files;
import java.util.List;

/** 앨범 아트: the cache key and its tag stripping, the cache's limits, the phone's iTunes pick, the parts through the car's
 *  outlet command (in order, out of order, not an image), the media line only on change, and the MyMusic mode learnt. */
public final class AlbumArtTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static String lrclib(String n)throws java.io.IOException{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("tests/data/lrclib",n+".json")),"UTF-8");}
    static String it(String artist,String title,long ms,String id){return "{\"artistName\":\""+artist+"\",\"trackName\":\""+title+"\",\"trackTimeMillis\":"+ms+",\"artworkUrl100\":\"https://is1.mzstatic.com/"+id+"/100x100bb.jpg\"}";}
    static byte[] jpeg(int n,int seed){byte[] b=new byte[n];for(int i=0;i<n;i++)b[i]=(byte)(i*31+seed);b[0]=(byte)0xff;b[1]=(byte)0xd8;b[2]=(byte)0xff;return b;}

    public static void main(String[] a)throws Exception{
        // key and tags
        check(ArtCache.strip("Tollgate (feat. Redline) - Single").equals("Tollgate"),"single+feat");
        check(ArtCache.strip("Get Up - EP").equals("Get Up"),"ep");
        check(ArtCache.strip("Hey Jude [Remastered 2015]").equals("Hey Jude"),"remaster");
        check(ArtCache.key("Redline feat. Wiper","Tollgate (feat. Redline)").equals("redline\ntollgate"),ArtCache.key("Redline feat. Wiper","Tollgate (feat. Redline)"));
        check(ArtCache.key("Moonbird","  Coastline  Drive ").equals(ArtCache.key("moonbird","Coastline Drive")),"case/space");
        check(ArtCache.key("x","").isEmpty(),"no title");

        // cache: put/get, not an image, LRU over the file limit
        File dir=Files.createTempDirectory("art").toFile();ArtCache c=new ArtCache(dir,3,1<<20);
        check(!c.put("k",new byte[]{1,2,3,4,5,6,7,8,9,10}),"not an image");
        for(int i=0;i<3;i++){check(c.put("k"+i,jpeg(100+i,i)),"put "+i);new File(dir,"x").setLastModified(0);}
        File[] fs=dir.listFiles();for(File f:fs)f.setLastModified(1000);
        c.get("k0");   // a use: k1 is now the oldest
        for(File f:dir.listFiles())if(f.lastModified()==1000)f.setLastModified(500);
        c.put("k3",jpeg(200,3));
        check(c.count()==3&&c.has("k0")&&c.has("k3"),"lru keeps the used one, count "+c.count());
        check(java.util.Arrays.equals(c.get("k3"),jpeg(200,3)),"bytes back");

        // iTunes pick: the title must match, the artist ranks, the size is 300
        String json="{\"results\":[{\"artistName\":\"Other\",\"trackName\":\"Tollgate\",\"artworkUrl100\":\"https://is1.mzstatic.com/a/100x100bb.jpg\"},"
            +"{\"artistName\":\"Redline\",\"trackName\":\"Tollgate (feat. Redline)\",\"artworkUrl100\":\"https://is1.mzstatic.com/b/100x100bb.jpg\"},"
            +"{\"artistName\":\"Redline\",\"trackName\":\"Other Song\",\"artworkUrl100\":\"https://is1.mzstatic.com/c/100x100bb.jpg\"}]}";
        check("https://is1.mzstatic.com/b/300x300bb.jpg".equals(ArtFind.pick(json,"Redline","Tollgate")),ArtFind.pick(json,"Redline","Tollgate"));
        check(ArtFind.pick(json,"Redline","Nothing")==null,"no title match");
        check(ArtFind.pick("{\"results\":[{\"artistName\":\"A\",\"trackName\":\"T\",\"artworkUrl100\":\"http://x/100x100bb.jpg\"}]}","A","T")==null,"https only");

        // issue #11: the US store names Korean songs in English (real answers, 12-12): the car's length picks it
        String iu="{\"results\":["+it("IU","Through the Night",253300,"a")+","+it("IU","Through the Night",253300,"b")+","+it("Dragon Stone","Through the Night (Acoustic)",256600,"c")
            +","+it("Lee Jae Joon","밤편지 (feat. Kim Kyung Min)",216200,"d")+","+it("형제사진관","밤편지 (Cover Version)",286300,"e")+"]}";
        check(ArtFind.pick(iu,"아이유","밤편지")==null,"no length: none (a different song's art is worse than none)");
        check(String.valueOf(ArtFind.pick(iu,"아이유","밤편지",253000)).contains("/a/300x300"),"the length: the top one "+ArtFind.pick(iu,"아이유","밤편지",253000));
        check(ArtFind.pick(iu,"아이유","밤편지",256600)==null,"another artist's within 2 s: not taken");
        check(ArtFind.pick(iu,"아이유","밤편지",286300)==null,"a cover by another artist, its title in brackets: not the top artist's");
        String lim="{\"results\":["+it("Lim Young Woong","Love Always Run Away (Inst.)",242800,"i")+","+it("Lim Young Woong","Love Always Run Away",242800,"a")+","+it("Lim Young Woong","Trust in Me",242800,"t")+"]}";
        check(String.valueOf(ArtFind.pick(lim,"임영웅","사랑은 늘 도망가",242000)).contains("/a/300x300"),"not the Inst., the first after it "+ArtFind.pick(lim,"임영웅","사랑은 늘 도망가",242000));
        check(ArtFind.pick(lim,"임영웅","사랑은 늘 도망가",246000)==null,"3.2 s off: none");
        String ssk="{\"results\":["+it("Sung Si Kyung","두 사람",256100,"a")+","+it("코케","두 사람",178700,"k")+"]}";
        check(String.valueOf(ArtFind.pick(ssk,"성시경","두 사람")).contains("/a/300x300"),"the title by the top result's artist (Latin name)");
        check(ArtFind.pick("{\"results\":["+it("코케","두 사람",178700,"k")+","+it("Sung Si Kyung","두 사람",256100,"a")+"]}","성시경","두 사람")!=null,"the top one's title match");
        check(ArtFind.pick("{\"results\":["+it("Other","x",1000,"o")+","+it("코케","두 사람",178700,"k")+"]}","성시경","두 사람")==null,"another artist's title, not the top: none");
        check(String.valueOf(ArtFind.pick("{\"results\":["+it("IU","Through the Night (밤편지)",253300,"a")+"]}","아이유","밤편지")).contains("/a/"),"the title in brackets");
        check(ArtFind.info(iu.replace("\"trackTimeMillis\":253300,","\"trackTimeMillis\":253300,\"primaryGenreName\":\"K-Pop\","),"아이유","밤편지",253000)!=null,"info by the length too");
        check(ArtFind.url("G-DRAGON (권지용)","Untitled").endsWith("term=G-DRAGON+Untitled"),ArtFind.url("G-DRAGON (권지용)","Untitled"));
        check(ArtFind.url2("악뮤 (AKMU)","x").endsWith("term=AKMU+x")&&ArtFind.url2("IU","x")==null&&ArtFind.url2("(G)I-DLE","x")==null,"the other name: "+ArtFind.url2("악뮤 (AKMU)","x"));

        // parts through the car's command path
        byte[] img=jpeg(15000,7);List<String> ps=ArtFind.parts("redline\ntollgate",img);
        check(ps.size()==3,"3 parts");for(String p:ps)check(p.length()<16384,"line size");
        String r=null;for(String p:ps)r=CarOutlet.command(p);
        check(r.contains("\"ok\":true")&&r.contains("\"have\":15000"),r);
        Object[] got=CarOutlet.artIn.poll();check(got!=null&&"redline\ntollgate".equals(got[0])&&java.util.Arrays.equals((byte[])got[1],img),"assembled");
        r=CarOutlet.command(ps.get(1));check(r.contains("\"ok\":false"),"out of order: "+r);
        List<String> bad=ArtFind.parts("k",new byte[20]);check(CarOutlet.command(bad.get(0)).contains("\"ok\":false")&&CarOutlet.artIn.isEmpty(),"not an image");

        // LRCLIB etiquette (Polite): User-Agent, 300 ms gap, Retry-After, a limit is not "none"
        check(Polite.ua("0.43").equals("i30-seconddisplay 0.43 (https://github.com/sung9155/i30-pd-dashboard)"),Polite.ua("0.43"));
        check(!Polite.ua("0.43").contains("@"),"no contact");
        check(Polite.retryMs("5")==5000&&Polite.retryMs(null)==60000&&Polite.retryMs("soon")==60000&&Polite.retryMs("999999")==3600000,"retry-after");
        check(Polite.limited(429)&&Polite.limited(503)&&!Polite.limited(404)&&!Polite.limited(200),"codes");
        Polite po=new Polite();check(po.gap(0)==0,"first request at once");po.sent(1000);
        check(po.gap(1100)==200&&po.gap(1300)==0,"300 ms between");
        check(!po.blocked("lrclib.net",1000),"free");po.limit("lrclib.net",2000,"10");
        check(po.blocked("lrclib.net",11999)&&!po.blocked("lrclib.net",12000)&&!po.blocked("itunes.apple.com",3000),"waits only that server, 10 s");
        check(po.anyBlocked(5000)&&!po.anyBlocked(12000),"any");

        // media line: on change only
        MediaState m=new MediaState();m.mode(0x36);
        m.update(1,true,"Coastline Drive",true,"Moonbird",true,1000,true,200000,false,0);
        MediaLine ml=new MediaLine();
        String l=ml.next(m.snapshot(0),false,0);check(l!=null&&l.contains("\"art\":false")&&l.contains("\"k\":\"moonbird\\ncoastline drive\""),l);
        check(ml.next(m.snapshot(500),false,500)==null,"same");
        check(ml.next(m.snapshot(600),true,600).contains("\"art\":true"),"art changed");
        m.update(1,true,"Lantern Rain",true,"Blue Wiper",false,0,false,0,false,700);check(ml.next(m.snapshot(700),false,700).contains("Lantern Rain"),"new track");

        // MyMusic: an unknown mode, then a titled MyMusic update, learns it
        MediaState mm=new MediaState();mm.mode(0x99);
        mm.update(MediaState.MY_MUSIC,true,"Song",true,"Me",false,0,false,0,false,0);
        check("My Music".equals(mm.snapshot(0).source),"switched");
        mm.mode(0x31);mm.mode(0x99);mm.update(MediaState.MY_MUSIC,true,"Song 2",true,"Me",false,0,false,0,false,10);
        check("My Music".equals(mm.snapshot(10).source),"the learnt mode maps to My Music");
        // lyrics: LRC parse, the line at a time, LRCLIB pick (title, artist, duration; plain only refused), parts, ly flag, kept per track
        String lrc="[ar:Moonbird]\n[00:12.10] 비 그친 해안도로\n[00:14.20][00:40.00] Headlights on\n[00:17.80] 창문을 내리고\n[00:21.00]\nplain line";
        com.veloster.vehicle.Lrc lrc1=com.veloster.vehicle.Lrc.parse(lrc);
        check(lrc1!=null&&lrc1.at.length==5&&lrc1.at[0]==12100&&lrc1.line[1].equals("Headlights on")&&lrc1.at[4]==40000&&lrc1.line[3].isEmpty(),"lrc parsed, sorted, a repeated stamp twice");
        check(lrc1.index(0)==-1&&lrc1.index(12100)==0&&lrc1.index(15000)==1&&lrc1.index(99999)==4,"the line now");
        check(com.veloster.vehicle.Lrc.parse("just\nplain\nlyrics\nhere")==null,"plain lyrics are not synced");
        String lj="[{\"artistName\":\"Moonbird\",\"trackName\":\"Coastline Drive\",\"duration\":201.0,\"instrumental\":false,\"syncedLyrics\":\"[00:01.00] a\\n[00:02.00] b\\n[00:03.00] long\"},"
            +"{\"artistName\":\"Moonbird\",\"trackName\":\"Coastline Drive\",\"duration\":155.0,\"instrumental\":false,\"syncedLyrics\":\"[00:01.00] x\\n[00:02.00] y\\n[00:03.00] short\"},"
            +"{\"artistName\":\"Moonbird\",\"trackName\":\"Coastline Drive\",\"duration\":155.0,\"instrumental\":false,\"syncedLyrics\":null,\"plainLyrics\":\"plain\"}]";
        check(ArtFind.pickLyrics(lj,"Moonbird","Coastline Drive - Single",155).contains("short"),"the duration picks the version");
        check(ArtFind.pickLyrics(lj,"Moonbird","Coastline Drive",0).contains("long")||ArtFind.pickLyrics(lj,"Moonbird","Coastline Drive",0).contains("short"),"no duration: any synced one");
        check(ArtFind.pickLyrics(lj,"Moonbird","Coastline Drive",240)==null,"no version within 3 s: none");
        // 12-11 델리 스파이스 "항상 엔진을 켜둘께": LRCLIB has only 197-199 s uploads, the car's track 277 s → none (not a minute off);
        // a track change's dur -1 used to ask with no length and take any of them: not asked until the length comes
        {String dj="[{\"artistName\":\"델리 스파이스\",\"trackName\":\"항상 엔진을 켜둘께\",\"duration\":197.0,\"syncedLyrics\":\"[00:10.00] a\\n[00:20.00] b\\n[00:30.00] c\"},"
            +"{\"artistName\":\"Deli Spice\",\"trackName\":\"항상 엔진을 켜둘께\",\"duration\":198.0,\"syncedLyrics\":\"[00:10.00] a\\n[00:20.00] b\\n[00:30.00] c\"}]";
         check(ArtFind.pickLyrics(dj,"델리 스파이스","항상 엔진을 켜둘께",277)==null&&ArtFind.pickLyrics(dj,"델리 스파이스","항상 엔진을 켜둘께",198)!=null,"277 s: none, 198 s: found");
         check(!ArtFind.lyricsAskable(0)&&!ArtFind.lyricsAskable(-1)&&ArtFind.lyricsAskable(277),"asked only with the length known");
         // owner 12-11 (A): no synced one of this length → the plain lyrics, spread over the 277 s track, stepped by a tap
         String pj="[{\"artistName\":\"델리 스파이스\",\"trackName\":\"항상 엔진을 켜둘께\",\"duration\":198.0,\"syncedLyrics\":\"[00:10.00] a\\n[00:20.00] b\\n[00:30.00] c\",\"plainLyrics\":\"하나\\n\\n둘\\n셋\\n넷\"},"
            +"{\"artistName\":\"Other\",\"trackName\":\"항상 엔진을 켜둘께\",\"duration\":277.0,\"plainLyrics\":\"x\\ny\\nz\"}]";
         check(ArtFind.pickLyrics(pj,"델리 스파이스","항상 엔진을 켜둘께",277)==null,"no synced one of 277 s");
         String pt=ArtFind.pickPlain(pj,"델리 스파이스","항상 엔진을 켜둘께",277);
         com.veloster.vehicle.Lrc pl=com.veloster.vehicle.Lrc.parse(pt);
         check(pl!=null&&pl.plain&&pl.line.length==4&&pl.line[0].equals("하나")&&pl.at[1]==277000/4&&pl.at[3]==277000*3/4,"plain: the artist's, blank lines gone, spread over the track ("+pt+")");
         check(ArtFind.pickPlain(pj,"Nobody","항상 엔진을 켜둘께",277)==null&&ArtFind.pickPlain("[]","a","b",10)==null,"plain: the same artist only");
         check(pl.shown(0)==0&&pl.shown(140000)==2&&pl.shown(-1)==0,"plain: the track's progress");
         float lx=540;   // MusicCluster: the lyrics between x 298 and 782, y 124 and 390
         check(pl.tap(lx,340,0)&&pl.shown(0)==1&&pl.shown(140000)==3,"a tap low: a line on, the progress goes on from there");
         check(pl.tap(lx,140,0)&&pl.tap(lx,140,0)==false&&pl.shown(0)==0,"a tap high: back, not before the first");
         check(!pl.tap(100,300,0),"a tap off the lyrics: nothing");
         com.veloster.vehicle.Lrc sy=com.veloster.vehicle.Lrc.parse("[00:01.00] a\n[00:02.00] b\n[00:03.00] c");
         check(!sy.plain&&!sy.tap(lx,340,1500)&&sy.shown(1500)==0,"synced lyrics: taps do nothing");
         check(com.veloster.vehicle.Lrc.parse("#plain 1000\na\nb")==null&&com.veloster.vehicle.Lrc.parse("#plain x\na\nb\nc")==null,"plain: 3 lines and a length");}
        check(ArtFind.pickLyrics(lj,"Other","Coastline Drive",155)==null&&ArtFind.pickLyrics(lj,"Moonbird","Other",155)==null,"another artist or title: none");
        String kj="[{\"artistName\":\"IU\",\"trackName\":\"Through the Night (밤편지)\",\"duration\":253.0,\"syncedLyrics\":\"[00:01.00] a\n[00:02.00] b\n[00:03.00] alias\"},{\"artistName\":\"IU\",\"trackName\":\"밤편지\",\"duration\":253.0,\"syncedLyrics\":\"[00:01.00] a\n[00:02.00] b\n[00:03.00] same\"}]";
        check(ArtFind.pickLyrics(kj,"IU","밤편지",253).contains("same"),"the same title wins over its other-language name");
        check(ArtFind.pickLyrics(kj.substring(0,kj.indexOf("},{"))+"}]","IU","밤편지",253).contains("alias"),"Korean title in brackets (LRCLIB): found");
        check(ArtFind.pickLyrics(kj,"IU","밤",253)==null,"part of a title: none");
        check(ArtFind.pickLyrics("[{\"artistName\":\"A\",\"trackName\":\"T\",\"syncedLyrics\":null,\"plainLyrics\":\"x\"}]","A","T",0)==null,"plain only: none");
        check(ArtFind.lyricsUrl("Redline","Tollgate (feat. X) - Single").equals("https://lrclib.net/api/search?track_name=Tollgate&artist_name=Redline"),ArtFind.lyricsUrl("Redline","Tollgate (feat. X) - Single"));
        // 12-10 report: G-DRAGON 'Missing You (feat. 김윤아 of 자우림)'. Real LRCLIB answers (tests/data/lrclib, lyrics replaced by "#id")
        String gd=lrclib("missing_you_g-dragon"),gdk=lrclib("missing_you_g-dragon_kwonjiyong"),jd=lrclib("missing_you_jidragon"),qgd=lrclib("q_g-dragon_missing_you");
        String feat="Missing You (feat. 김윤아 of 자우림)";
        check(ArtFind.lyricsUrl("G-DRAGON (권지용)",feat).equals("https://lrclib.net/api/search?track_name=Missing+You&artist_name=G-DRAGON"),"artist's name in brackets: searched without it (LRCLIB has 0 with it) "+ArtFind.lyricsUrl("G-DRAGON (권지용)",feat));
        check(gdk.trim().equals("[]"),"LRCLIB: none for G-DRAGON (권지용)");
        check(ArtFind.mainName("(G)I-DLE").equals("(G)I-DLE")&&ArtFind.mainName("지드래곤 (G-DRAGON)").equals("지드래곤"),"only a name in brackets at the end goes");
        for(String ar:new String[]{"G-DRAGON","G-Dragon","g-dragon","G‐DRAGON","G-DRAGON (권지용)","G-DRAGON, 김윤아","G-DRAGON feat. 김윤아"})
            for(int sec:new int[]{0,207,209,226})check(ArtFind.pickLyrics(gd,ar,feat,sec)!=null,"found: "+ar+" "+sec+" s");
        String l226=ArtFind.pickLyrics(gd,"G-DRAGON",feat,226);check(l226!=null&&l226.matches("(?s).*#(4798765|3364932|3364931|13052576|29064465)\n.*"),"the length picks a 226 s version");
        check(ArtFind.pickLyrics(gd,"G-DRAGON",feat,180)==null,"no version within 3 s: none");
        check(ArtFind.pickLyrics(jd,"지드래곤 (G-DRAGON)",feat,207)!=null&&ArtFind.pickLyrics(jd,"지드래곤",feat,207)!=null,"Korean name: its own uploads");
        check(ArtFind.pickLyrics(jd,"G-DRAGON",feat,207)==null,"Korean uploads for an English name: none (the plain one is '지드래곤 (G-Dragon)')");
        check(ArtFind.artistScore("지드래곤 (g-dragon)","g-dragon")==3&&ArtFind.artistScore("g-dragon","g-dragon (권지용)")==3&&ArtFind.artistScore("tina turner","g-dragon")==0,"either name in brackets counts");
        check(ArtFind.lyricsQuery("G-DRAGON (권지용)",feat).equals("https://lrclib.net/api/search?q=G-DRAGON+Missing+You")&&ArtFind.lyricsQuery("",feat)==null,"second search: free text, none without an artist");
        check(ArtFind.pickLyrics(qgd,"G-DRAGON",feat,207)!=null&&ArtFind.pickLyrics(qgd,"BIGBANG",feat,207)==null,"the free-text answer: picked by the same rules");
        byte[] lb=lrc.getBytes("UTF-8");List<String> lp=ArtFind.parts("lyr","moonbird\ncoastline drive",lb);
        r=null;for(String p:lp)r=CarOutlet.command(p);check(r.contains("\"ack\":\"lyr\"")&&r.contains("\"ok\":true"),r);
        Object[] gl=CarOutlet.lyrIn.poll();check(gl!=null&&((com.veloster.vehicle.Lrc)gl[1]).at.length==5,"lyrics assembled on the car");
        check(CarOutlet.command(ArtFind.parts("lyr","k","no times here at all".getBytes("UTF-8")).get(0)).contains("\"ok\":false")&&CarOutlet.lyrIn.isEmpty(),"not synced lyrics refused");
        MediaState ly=new MediaState();ly.mode(0x36);ly.update(1,true,"Coastline Drive",true,"Moonbird",true,0,true,200000,false,0);
        MediaLine lml=new MediaLine();check(lml.next(ly.snapshot(0),true,0).contains("\"ly\":false"),"no lyrics yet");
        check(ly.lyrics("moonbird\ncoastline drive",lrc1)&&ly.snapshot(10).lyrics==lrc1&&lml.next(ly.snapshot(10),true,10).contains("\"ly\":true"),"lyrics shown, the line says so");
        ly.update(1,true,"Other",true,"Someone",false,0,false,0,false,20);check(ly.snapshot(20).lyrics==null,"another track: none");
        ly.update(1,true,"Coastline Drive",true,"Moonbird",false,0,false,0,false,30);check(ly.snapshot(30).lyrics==lrc1,"back to it: kept");
        // 가사 없음 (12-11): the phone looked, LRCLIB has none; one short line, no ack; an older car ignores the cmd
        String nl=ArtFind.noLyricsLine("delispice\n항상 엔진을 켜둘께");check(nl.equals("{\"cmd\":\"nolyr\",\"k\":\"delispice\\n항상 엔진을 켜둘께\"}"),nl);
        check(CarOutlet.command(nl)==null,"no answer to nolyr");Object[] nn=CarOutlet.lyrIn.poll();
        check(nn!=null&&"delispice\n항상 엔진을 켜둘께".equals(nn[0])&&nn[1]==com.veloster.vehicle.Lrc.NONE,"nolyr queued as Lrc.NONE");
        // 음악 keys from the phone (issue #11): queued for the car's main thread, anything else refused
        CarOutlet.mediaCmds.clear();check(CarOutlet.command("{\"cmd\":\"media\",\"k\":-1}").equals("{\"ack\":\"media\",\"k\":-1}")&&CarOutlet.command("{\"cmd\":\"media\",\"k\":0}")!=null&&CarOutlet.command("{\"cmd\":\"media\",\"k\":1}")!=null,"media keys acked");
        check(CarOutlet.command("{\"cmd\":\"media\",\"k\":10}").contains("\"ok\":false")&&CarOutlet.command("{\"cmd\":\"media\"}").contains("\"ok\":false"),"other keys refused");
        check(Integer.valueOf(-1).equals(CarOutlet.mediaCmds.poll())&&Integer.valueOf(0).equals(CarOutlet.mediaCmds.poll())&&Integer.valueOf(1).equals(CarOutlet.mediaCmds.poll())&&CarOutlet.mediaCmds.isEmpty(),"in order, for the main thread");
        MediaState nm=new MediaState();nm.mode(0x36);nm.update(1,true,"항상 엔진을 켜둘께",true,"Delispice",true,0,true,200000,false,0);
        check(!nm.snapshot(0).noLyrics,"still looking: no 가사 없음");
        check(nm.lyrics(ArtCache.key("Delispice","항상 엔진을 켜둘께"),com.veloster.vehicle.Lrc.NONE)&&nm.snapshot(5).noLyrics&&nm.snapshot(5).lyrics==null,"none: 가사 없음, no lyric lines");
        check(new MediaLine().next(nm.snapshot(5),true,5).contains("\"ly\":false"),"none: the car still says ly false (another phone may have them)");
        check(!ly.lyrics("moonbird\ncoastline drive",com.veloster.vehicle.Lrc.NONE)&&ly.snapshot(40).lyrics==lrc1&&!ly.snapshot(40).noLyrics,"none never over real lyrics");
        // track info (album, year, genre) from the same iTunes result, cached, sent as one line, the stock album first
        String ij="{\"results\":[{\"artistName\":\"Other\",\"trackName\":\"Tollgate\",\"collectionName\":\"Wrong\",\"releaseDate\":\"1999-01-01T00:00:00Z\",\"primaryGenreName\":\"Rock\",\"artworkUrl100\":\"https://x/100x100bb.jpg\"},"
            +"{\"artistName\":\"Redline\",\"trackName\":\"Tollgate\",\"collectionName\":\"Night Signals - EP\",\"releaseDate\":\"2019-05-24T07:00:00Z\",\"primaryGenreName\":\"K-Pop\",\"artworkUrl100\":\"https://x/100x100bb.jpg\"}]}";
        String[] inf=ArtFind.info(ArtFind.info(ij,"Redline","Tollgate"));
        check(inf!=null&&inf[0].equals("Night Signals")&&inf[1].equals("2019")&&inf[2].equals("K-Pop"),java.util.Arrays.toString(inf));
        String[] single=ArtFind.info(ArtFind.info(ij.replace("Night Signals - EP","Tollgate - Single").replace("2019-05-24","bad"),"Redline","Tollgate"));
        check(single!=null&&single[0].isEmpty()&&single[1].isEmpty()&&single[2].equals("K-Pop"),"a single: no album line, a bad date: no year");
        check(ArtFind.info(ij,"Redline","Nothing")==null&&ArtFind.info(new byte[]{'-'})==null,"no match, NONE: none");
        String il=ArtFind.infoLine("redline\ntollgate",inf);check(il.length()<400&&CarOutlet.command(il)==null,"no ack: "+il);
        Object[] gi=CarOutlet.infIn.poll();MediaState.Info in=gi==null?null:(MediaState.Info)gi[1];
        check(in!=null&&"redline\ntollgate".equals(gi[0])&&in.album.equals("Night Signals")&&in.meta.equals("2019 · K-Pop"),"info on the car");
        check(CarOutlet.command("{\"cmd\":\"inf\",\"k\":\"x\",\"al\":\"\",\"yr\":\"\",\"g\":\"\"}")==null&&CarOutlet.infIn.isEmpty(),"an empty one: nothing");
        MediaState im=new MediaState();im.mode(0x36);im.update(1,true,"Tollgate",true,"Redline",true,0,true,200000,false,0);
        MediaLine iml=new MediaLine();check(iml.next(im.snapshot(0),true,0).contains("\"inf\":false"),"no info yet");
        check(im.info("redline\ntollgate",in),"shown");MediaState.Snapshot is=im.snapshot(10);
        check(is.album.equals("Night Signals")&&is.year.equals("2019")&&is.meta.equals("2019 · K-Pop")&&iml.next(is,true,10).contains("\"inf\":true"),"the phone's album when the stock app sends none");
        im.album(1,"Stock Album");check(im.snapshot(20).album.equals("Stock Album")&&im.snapshot(20).year.equals("2019"),"the stock album first");
        im.update(1,true,"Other",true,"Someone",false,0,false,0,false,30);check(im.snapshot(30).meta.isEmpty()&&im.snapshot(30).album.isEmpty(),"another track: none");
        im.update(1,true,"Tollgate",true,"Redline",false,0,false,0,false,40);check(im.snapshot(40).album.equals("Night Signals"),"back to it: kept");
        check(new MediaState.Info("","","Pop").meta.equals("Pop")&&new MediaState.Info("","2001","").meta.equals("2001")&&new MediaState.Info("A","","").meta.isEmpty(),"meta");
        {long now=100L*86400000L;String kept=ArtFind.missedLine("a b",now-ArtFind.MISS_MS+60000)+ArtFind.missedLine("old",now-ArtFind.MISS_MS-1)+"broken\n"+ArtFind.missedLine("x\ty",now);
         java.util.Map<String,Long> mi=ArtFind.missed(kept,now);
         check(mi.containsKey("a b")&&!mi.containsKey("old")&&mi.containsKey("x y")&&mi.size()==2,"art not found: kept 3 days, older ones and broken lines gone: "+mi.keySet());}
        // a timeout is asked again (12-26: the track stayed without art or lyrics until the app restarted), a minute later at the soonest
        {ArtFind.Retry again=new ArtFind.Retry();check(!again.waits("a",0),"never failed");again.failed("a",1000);
         check(again.waits("a",1000+ArtFind.Retry.WAIT_MS-1)&&!again.waits("b",2000)&&!again.waits("a",1000+ArtFind.Retry.WAIT_MS),"a minute's rest, that track only");
         again.failed("a",1000);again.clear();check(!again.waits("a",1001),"the network is back: at once");
         String af=new String(Files.readAllBytes(java.nio.file.Paths.get("apps/seconddisplay/src/com/i30pd/seconddisplay/ArtFill.java")),"UTF-8");
         check(af.contains("lyrRetry.failed(k,android.os.SystemClock.uptimeMillis());lsent.remove(k);")&&af.contains("artRetry.failed(k,android.os.SystemClock.uptimeMillis());sent.remove(k);"),"ArtFill lets a failed one be asked again");}
        System.out.println("AlbumArtTest ok");
    }
}
