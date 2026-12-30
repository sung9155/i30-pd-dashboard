package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import com.i30pd.seconddisplay.Pages;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** 가사 전체 화면 (owner 12-24): closed until opened, ⛶ and the gear never take each other's touch, the lyrics always under the
 *  bands that come over the track's line, on the car and in every phone shape; this device's own setting. */
public final class MusicFullTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static final String LRC="[00:10.00] a line that is far too long for one row of the page at the largest size, so it takes two or three rows of it here\n[00:14.00] two\n[00:15.00]\n[00:20.00] three\n[00:22.00] four\n[00:24.00] five\n[00:26.00] six\n[00:28.00] seven";
    static MediaState.Snapshot track(String t,Lrc l,int pos){MediaState ms=new MediaState();ms.mode(0x36);ms.update(1,true,t,true,"Moonbird",true,pos,true,200000,false,1000);ms.playback(1,1);if(l!=null)ms.lyrics(ArtCache.key("Moonbird",t),l);return ms.snapshot(1000);}
    static void draw(PitRenderer r,MediaState.Snapshot t,long now,int h){BufferedImage img=new BufferedImage(800,h,BufferedImage.TYPE_INT_RGB);r.draw(new Canvas(img.createGraphics()),800,480,false,new Telemetry(),now,0,false,t);}
    static void shape(int h,boolean port,boolean phone){MusicCluster.phone=false;MusicCluster.bodyH=MusicCluster.BODY_H;MusicCluster.uk=1;if(phone)PitRenderer.musicShape(h,port);}
    static Taps.El el(PitRenderer r,String id){Taps t=new Taps();r.taps(t);for(Taps.El e:t.list)if(e.id.equals(id))return e;return null;}
    static boolean press(PitRenderer r,String id){Taps.El e=el(r,id);return e!=null&&r.clusterTap(e.cx(),e.cy());}

    public static void main(String[] a){
        check(!MusicCluster.full&&!CarOutlet.synced(PitRenderer.MUSIC_FULL)&&PitRenderer.lookKey(ClusterPicker.MUSIC)==null,"an update shows the page as it was; its own on each device, no look to step");
        Lrc l=Lrc.parse(LRC);PitRenderer r=new PitRenderer();r.setSymmetric(true);r.setPage(ClusterPicker.page(ClusterPicker.MUSIC));int size0=MusicCluster.lyricSize;
        Bitmap art=MusicLookTest.art(0xffc81edc);r.setArtwork(art);MediaState.Snapshot t=track("Coastline Drive",l,21000);
        LyricSync.load("");draw(r,t,1000,480);
        // the two buttons: apart, 52 px of the car's screen wide each, in both views; a touch between never takes the wrong one
        for(int f=0;f<2;f++){
            Taps.El full=el(r,"music.full"),gear=el(r,"music.settings");
            check(full.r<=gear.l&&full.r-full.l>=52&&full.b-full.t>=52&&gear.r<=800&&full.t>=52,"⛶ "+full.l+".."+full.r+", the gear "+gear.l+".."+gear.r);
            check(r.clusterTap(gear.l+1,gear.cy())&&el(r,"music.close")!=null&&(f==1)==MusicCluster.full,"the gear's left edge: the settings");
            check(press(r,"music.close")&&el(r,"music.close")==null,"closed");
            check(r.clusterTap(full.r-1,full.cy())&&(f==0)==MusicCluster.full&&PitRenderer.musicFullEdited()&&!PitRenderer.musicFullEdited()&&MusicCluster.edited==0,"⛶'s right edge: the view, saved once, nothing for the other device");
            draw(r,t,1000,480);}
        check(!MusicCluster.full&&el(r,"music.key0")!=null,"back");
        press(r,"music.full");check(MusicCluster.full&&el(r,"music.key0")==null&&!r.clusterTap(100,430)&&CassetteCluster.keyCmd==0,"no media keys under the lyrics");PitRenderer.musicFullEdited();

        // no lyric under the guidance (to y 106) or a notice (to 98); all inside the body; every size, every shape
        int[][] shapes={{428,0,0},{1572,1,1},{1330,1,1},{324,0,1},{255,0,1},{560,0,1}};
        for(int[] s:shapes)for(int z=0;z<4;z++)for(int pos:new int[]{0,11000,14500,21000,29000})for(int k=0;k<2;k++){
            shape(s[0],s[1]==1,s[2]==1);MusicCluster.lyricSize=z;Lrc y=k==0?l:Lrc.parse(Lrc.plainText(LRC.replaceAll("\\[[^]]*\\] ?",""),200000));
            MediaState.Snapshot m=track("Coastline Drive",y,pos);draw(r,m,1000,52+s[0]);
            LyricLayout lay=lay(r);int now=0;String at="body "+s[0]+" size "+z+" at "+pos;
            for(int i=0;i<lay.n;i++){if(lay.tier[i]==0)now++;check(lay.y[i]-lay.size[i]*.95f>=106&&lay.y[i]<=52+s[0],at+": line at "+lay.y[i]);}
            check(now>0,at+": the line now shows");}
        shape(428,false,false);MusicCluster.lyricSize=1;

        // one picture a view, not a frame, and no fade between the views; a new track fades
        r.trim();draw(r,t,2000,480);int n=MusicCluster.looks;for(int i=0;i<5;i++)draw(r,t,2000+i*200,480);check(MusicCluster.looks==n,"five frames, no new picture");
        press(r,"music.full");draw(r,t,4000,480);check(MusicCluster.looks==n+1&&!r.musicMoving(),"closed: at once");press(r,"music.full");draw(r,t,4100,480);check(!r.musicMoving(),"opened: at once");
        r.setArtwork(MusicLookTest.art(0xff2080f0));draw(r,track("Second Song",l,500),4200,480);check(MusicCluster.full&&r.musicMoving(),"a new track: still open, fading");
        draw(r,track("Second Song",null,500),6000,480);check(MusicCluster.full,"a track without lyrics: still open");
        draw(r,new MediaState().snapshot(1000),6100,480);check(MusicCluster.full&&press(r,"music.full")&&!MusicCluster.full,"nothing playing: open, and ⛶ closes it");press(r,"music.full");

        // plain lyrics: the lower half a line on, the upper half back, from edge to edge
        Lrc p=Lrc.parse(Lrc.plainText("one\ntwo\nthree\nfour",100000));MediaState.Snapshot m=track("P",p,100);draw(r,m,7000,480);int i0=p.shown(100);
        check(r.clusterTap(40,430)&&p.shown(100)==i0+1&&r.clusterTap(780,150)&&p.shown(100)==i0,"plain lyrics step by hand");
        check(!r.clusterTap(300,90)&&p.shown(100)==i0,"the track's line is no step");

        // the settings window: every place of it works where it is drawn, in each shape
        for(int[] s:shapes){shape(s[0],s[1]==1,s[2]==1);LyricSync.load("");MusicCluster.lyricSize=1;draw(r,t,8000,52+s[0]);check(press(r,"music.settings"),"open");draw(r,t,8000,52+s[0]);
            Taps ts=new Taps();r.taps(ts);for(Taps.El e:ts.list)check(e.l>=0&&e.r<=800&&e.t>=52&&e.b<=52+s[0],"body "+s[0]+": "+e.id+" "+e.t+".."+e.b);
            check(press(r,"music.faster")&&LyricSync.get(LyricSync.key(t))==LyricSync.STEP,"빠르게");Taps.El sl=el(r,"music.slower");check(r.musicHoldDir(sl.cx(),sl.cy())==-1,"느리게 held");
            check(press(r,"music.size3")&&MusicCluster.lyricSize==3&&press(r,"music.color1")&&!AlbumColor.on&&press(r,"music.color0")&&AlbumColor.on,"size, colour");
            check(press(r,"music.sync0")&&LyricSync.get(LyricSync.key(t))==0&&press(r,"music.close")&&el(r,"music.close")==null,"reset, closed");}

        // the phone's one piece: the page's own shape, clear of the hole, nothing stretched
        for(float[] w:new float[][]{{1080,2140,0,0,0},{2340,940,80,0,0},{1080,2340,0,90,0},{2340,1080,0,0,90},{1600,1090,0,0,0}}){
            List<float[]> ps=Pages.full(w[0],w[1],w[2],w[3],w[4]);float[] o=ps.get(ps.size()-1);
            check(o[8]==1&&Math.abs(o[6]/o[2]-o[7]/o[3])<.01f&&o[4]==w[2]&&o[5]==w[3]&&Math.abs(o[4]+o[6]-(w[0]-w[4]))<.5f&&Math.abs(o[5]+o[7]-w[1])<.5f,"piece "+java.util.Arrays.toString(o));}
        MusicCluster.full=false;PitRenderer.musicFullEdited();MusicCluster.consumeEdited();MusicCluster.lyricSize=size0;LyricSync.load("");shape(428,false,false);
        System.out.println("MusicFullTest PASS");
    }
    static LyricLayout lay(PitRenderer r){try{java.lang.reflect.Field f=PitRenderer.class.getDeclaredField("more");f.setAccessible(true);java.lang.reflect.Field g=MusicCluster.class.getDeclaredField("lay");g.setAccessible(true);return (LyricLayout)g.get(((ClusterKit[])f.get(r))[5]);}catch(ReflectiveOperationException e){throw new AssertionError(e);}}
}
