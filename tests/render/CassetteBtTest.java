package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;

/** 카세트 over Bluetooth (owner 12-27): the title comes first, a default picture with it, the cover 3.0-5.2 s later (car logs) and the
 *  album only when it can be read. One move a song: a new tape for another album, the side turned over for the same one or when
 *  nothing tells. USB, iPod and CarPlay decide as before. No sound. */
public final class CassetteBtTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static PitRenderer r;static MediaState ms;static long clock=100000,at,song;static int src,n;static String moves,why;static boolean turning;static Bitmap shown;
    /** The frames of ms milliseconds, 50 apart: T a tape out, S a side, each with when (tenths of a second after the last title). */
    static void run(int time)throws Exception{
        for(int i=0;i<time;i+=50){
            clock+=50;ms.playback(src,1);r.setArtwork(shown);r.draw(new Canvas(new java.awt.image.BufferedImage(8,8,java.awt.image.BufferedImage.TYPE_INT_RGB).createGraphics()),800,480,false,AmpFacesTest.car(clock),clock,0,false,ms.snapshot(clock));   // a corner of the screen: what is drawn is CassetteDeckTest's
            int k=CassetteCluster.tapeCue;CassetteCluster.tapeCue=0;
            if(k==ShiftBeep.TAPE_OUT||k==ShiftBeep.TAPE_OUT+ShiftBeep.PLAIN)moves+="T"+(clock-at)/100+" ";
            boolean v=r.deck().motion.reversing();if(v&&!turning)moves+="S"+(clock-at)/100+" ";turning=v;
        }
    }
    static void title(String t){at=clock;ms.update(src,true,t,true,"Band",true,0,true,200000,false,clock);shown=null;ms.artwork(src,false,null,null,true);}
    static void art(Bitmap b){ms.artwork(src,false,null,new byte[]{(byte)++n,(byte)(n>>8)},false);shown=b;}
    static void asked(){song=ms.tagWanted();check(song!=0,"asked once");check(ms.tagWanted()==0,"and only once");}
    static void tag(String album){ms.tag(song,album==null?null:new String[]{album,ms.snapshot(clock).title});}
    /** A first song, seated, with what is known of it. */
    static void start(int source,int mode,String tag,String album,Bitmap cover)throws Exception{
        if(r!=null)r.trim();r=AmpFacesTest.screen(ClusterPicker.CASSETTE);ms=new MediaState();ms.mode(mode);src=source;clock+=100000;moves="";turning=false;android.util.Log.info="";
        title("First");if(tag!=null){asked();tag(tag);}if(album!=null)ms.album(src,album);if(cover!=null)art(cover);
        run(700);check(moves.isEmpty(),"the first tape: no move, "+moves);
    }
    static void bt(String tag,Bitmap cover)throws Exception{start(1,0x36,tag,null,cover);}
    static void is(String want,String log,String what)throws Exception{
        run(want.isEmpty()?1000:want.equals("S55")?6300:4200);check(moves.trim().equals(want),what+": "+moves+"not "+want);why=android.util.Log.info;
        check(log==null?why.isEmpty():why.startsWith("Cassette BT: ")&&why.contains(log),what+": the log: "+why);
        check(!why.contains("Band")&&!why.contains("Sky")&&!why.contains("Second"),"no name in the log: "+why);
        check((Float)AmpFacesTest.field(CassetteCluster.class,"lift").get(r.deck())==0&&!r.deck().motion.reversing(),what+": seated");
        check(r.deck().mounted.title.equals(ms.snapshot(clock).title),what+": its label");
    }
    static boolean plain(){return r.deck().palette==null;}

    public static void main(String[] a)throws Exception{
        com.veloster.i18n.UiText.configure("ko","ko");ClusterKit.ASSETS=new android.content.res.AssetManager();Canvas.mesh=true;
        Bitmap one=AmpFacesTest.art(null,"x",0xff3060a0),two=AmpFacesTest.art(null,"y",0xffc04020);
        for(int deck=0;deck<2;deck++){   // the first deck, one with a lid
            PitRenderer.look(ClusterPicker.CASSETTE,deck*2);
            // ---- no album: the cover, whenever it comes
            bt(null,one);title("Second");run(500);art(two);is("T5","new tape by cover","another cover at 0.5 s");check(!plain(),"printed");
            for(int late:new int[]{3000,3500,5200}){bt(null,one);title("Second");run(late);art(two);is("T"+late/100,"new tape by cover","another cover at "+late+" ms");}
            for(int late:new int[]{500,4000}){bt(null,one);title("Second");run(late);art(one);is("S"+late/100,"side by cover","the same cover at "+late+" ms");}
            bt(null,null);title("Second");run(3500);art(two);is("T35","new tape by first cover","none before, one now");check(!plain(),"printed");
            // ---- nothing at all: the side, as before
            bt(null,one);title("Second");is("S55","side by nothing came","no cover, no album");check(plain(),"a plain tape");
            bt(null,null);title("Second");is("S55","side by nothing came","nor before");
            // ---- the album over AVRCP: at once
            bt("Sky",one);title("Second");asked();run(400);tag("Sea");is("T4","new tape by album","another album");check(plain(),"in without its cover");
            bt("Sky",one);title("Second");asked();run(400);tag("Sky");is("S4","side by album","the same album");check(!plain(),"its print stays without a cover");
            bt("Sky",one);title("Second");asked();run(400);tag("sky");run(3000);art(two);is("S4","side by album","the album before the cover");
            bt("Sky",one);title("Second");asked();art(two);run(300);tag("Sky");is("S3","side by album","a cover from the cache waits for the album being read");
            if(deck>0)continue;   // how it is decided is not the deck's
            // none given, no answer, another song's: the cover then
            for(int k=0;k<3;k++){bt("Sky",one);title("Second");asked();run(300);if(k==0)tag("");else if(k==1)tag(null);else ms.tag(song,new String[]{"Sea","Third"});
                run(3200);art(two);is("T35",k==0?"album none":k==1?"album no answer":"album song changed","no album "+k);}
            // the album after the side was turned: only the tape's name; the next song goes by it
            bt("Sky",one);title("Second");asked();run(6500);tag("Sea");is("S55","side by nothing came","the album at 6.5 s: no second move");
            moves="";title("Third");asked();tag("Sea");is("S0","side by album","and it is that album's tape");
            bt(null,one);title("Second");run(6500);art(two);is("S55","side by nothing came","a cover at 6.5 s: no second move");check(!plain(),"but its print");
            // ---- the phone app's album: only against its own kind, after AVRCP
            start(1,0x36,null,"Sky",one);title("Second");run(300);ms.album(1,"Sea");is("T3","new tape by phone app album","the phone's, AVRCP not asked");
            start(1,0x36,"Sky","Sky (Deluxe)",one);title("Second");asked();ms.album(1,"Second - Single");run(400);tag("Sky");is("S4","side by album","AVRCP first");
            start(1,0x36,"Sky",null,one);title("Second");asked();ms.album(1,"Sky (Deluxe)");run(400);tag("");run(2600);art(one);is("S30","side by cover","never one kind against the other");
            // ---- skipped on while it waits: one move, the last song's
            bt("Sky",one);title("B");asked();run(1000);title("C");asked();run(1000);title("Second");asked();run(300);tag("Sea");is("T3","new tape by album","three skips, another album");
            bt(null,one);title("B");run(3000);title("C");run(3000);title("Second");run(3000);art(one);is("S30","side by cover","three skips, the same cover");
            bt(null,one);title("B");run(3000);title("C");run(4000);title("Second");is("S55","side by nothing came","three skips, nothing");
            bt("Sky",one);title("B");asked();long old=song;run(200);title("Second");asked();ms.tag(old,new String[]{"Sky","B"});run(200);tag("Sea");is("T2","new tape by album","the skipped song's answer is dropped");
            bt(null,one);title("B");run(2000);title("First");art(one);is("",null,"back to the song on the label");
            // skipped while the reels brake for the side: no second one
            bt("Sky",one);title("B");asked();tag("Sky");run(100);title("Second");asked();run(300);tag("Sky");run(2000);check(moves.trim().equals("S0"),"braking: one side, "+moves);
            // the same title by another artist is another song
            bt("Sky",one);at=clock;ms.update(1,true,"First",true,"Others",true,0,true,200000,false,clock);asked();tag("Sea");is("T0","new tape by album","the same title, another artist");
            // the switch off: no tape moves
            CassetteCluster.tapeMotion=false;bt("Sky",one);title("Second");asked();tag("Sea");run(100);is("","new tape by album","끔");check(!r.deck().motion.sideB,"side A");CassetteCluster.tapeMotion=true;
        }
        PitRenderer.look(ClusterPicker.CASSETTE,0);
        // ---- the other sources: as they were, and no word in the log
        for(int[] s:new int[][]{{0,0x31},{2,0x34},{3,0x73},{4,0x74}}){
            start(s[0],s[1],null,null,one);title("Second");check(ms.tagWanted()==0,"no album asked");run(3500);art(two);is("S25",null,"source "+s[0]+": 2.5 s");
            start(s[0],s[1],null,null,null);title("Second");is("S0",null,"source "+s[0]+": no cover before");
            start(s[0],s[1],null,"Sky",one);title("Second");ms.album(s[0],"Sky");is("S0",null,"source "+s[0]+": the same album");
            start(s[0],s[1],null,"Sky",one);title("Second");ms.album(s[0],"Sea");is("T0",null,"source "+s[0]+": another");
            start(s[0],s[1],null,null,one);title("Second");run(500);art(two);is("T5",null,"source "+s[0]+": another cover");
        }
        r.setArtwork(null);r.trim();ClusterKit.ASSETS=null;Canvas.mesh=false;
        System.out.println("CassetteBtTest PASS");
    }
}
