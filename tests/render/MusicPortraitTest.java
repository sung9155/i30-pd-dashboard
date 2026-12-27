package com.veloster.vehicle;

import java.util.List;

/** 음악 on an upright phone (owner 12-24, 나: 가사 먼저): the buttons at the foot in every shape, a finger wide and clear of
 *  each other, ⛶ closing where it opened; lyrics that come late turn the page once, shortly; the car and a phone lying down
 *  keep theirs. */
public final class MusicPortraitTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    /** USB / BT 3 keys, CarPlay 2, 내 음악 of an older car none. */
    static MediaState.Snapshot track(int keys,String t,Lrc l,long now){MediaState ms=new MediaState();int s=keys==3?1:keys==2?3:MediaState.MY_MUSIC;ms.playMode(MediaState.MY_MUSIC,-1);ms.mode(keys==3?0x36:keys==2?0x73:0x99);
        ms.update(s,true,t,true,"Moonbird",true,21000,true,200000,false,now);ms.playback(s,1);if(l!=null)ms.lyrics(ArtCache.key("Moonbird",t),l);return ms.snapshot(now);}
    static float get(MusicCluster m,String f){try{java.lang.reflect.Method g=MusicCluster.class.getDeclaredMethod(f);g.setAccessible(true);return (Float)g.invoke(m);}catch(ReflectiveOperationException e){throw new AssertionError(e);}}
    static MusicCluster cluster(PitRenderer r){try{java.lang.reflect.Field f=PitRenderer.class.getDeclaredField("more");f.setAccessible(true);return (MusicCluster)((ClusterKit[])f.get(r))[5];}catch(ReflectiveOperationException e){throw new AssertionError(e);}}
    static void draw(PitRenderer r,MediaState.Snapshot t,long now,int body){MusicFullTest.draw(r,t,now,52+body);}

    public static void main(String[] a){
        Lrc l=Lrc.parse(MusicFullTest.LRC),plain=Lrc.parse(Lrc.plainText("one\ntwo\nthree\nfour",100000));int size0=MusicCluster.lyricSize;String off0=MediaState.offline;
        // half a screen, 4:3, 16:9, 20:9, 21:9 (the 재생 바 only makes the body lower); a 320 dp wide phone is .4 dp a unit
        for(int body:new int[]{780,980,1200,1330,1572,1700})for(int keys:new int[]{3,2,0})for(Lrc ly:new Lrc[]{l,plain,Lrc.NONE,null})for(int art=0;art<2;art++){
            PitRenderer r=new PitRenderer();r.setSymmetric(true);r.setPage(ClusterPicker.page(ClusterPicker.MUSIC));r.setArtwork(art==0?null:MusicLookTest.art(0xffc81edc));
            PitRenderer.musicShape(body,true);MusicCluster.full=false;MediaState.Snapshot t=track(keys,"Drive "+(ly==null?"0":ly==Lrc.NONE?"1":ly.plain?"2":"3"),ly,1000);check(MediaState.keys(t)==keys,"keys "+keys);draw(r,t,1000,body);
            String at="body "+body+" keys "+keys+" lyrics "+(ly==null?"none yet":ly==Lrc.NONE?"none":ly.plain?"plain":"timed");
            Taps ts=new Taps();r.taps(ts);List<Taps.El> es=ts.list;check(es.size()==2+keys,at+": "+es.size()+" places");
            for(Taps.El e:es){check((e.r-e.l)*.4f>=48&&(e.b-e.t)*.4f>=48,at+": "+e.id+" "+(e.r-e.l)+" x "+(e.b-e.t)+", under 48 dp");
                check(e.l>=0&&e.r<=800&&e.b<=52+body-16&&e.t>52+body/2,at+": "+e.id+" at the foot, over the page dots");
                for(Taps.El o:es)check(o==e||o.l>=e.r||e.l>=o.r,at+": "+e.id+" and "+o.id+" overlap");}
            for(int i=0;i<keys;i++){int cmd=MediaState.keyCmd(keys,i);Taps.El e=MusicFullTest.el(r,"music.key"+(cmd+1));check(r.phoneMusicTap(e.l+1,e.b-1)==cmd,at+": key "+cmd);}
            float bar=r.musicBarY();check(bar>52+body/3&&(keys==0||bar+30<=es.get(2).t+10),at+": 연결 끊김 on the bar, "+bar);
            // ⛶ closes where it opened
            Taps.El open=MusicFullTest.el(r,"music.full"),gear=MusicFullTest.el(r,"music.settings");check(MusicFullTest.press(r,"music.full")&&MusicCluster.full,at+": opened");draw(r,t,1100,body);
            Taps.El close=MusicFullTest.el(r,"music.full"),g2=MusicFullTest.el(r,"music.settings");check(close.l==open.l&&close.t==open.t&&close.r==open.r&&close.b==open.b&&g2.l==gear.l&&g2.t==gear.t,at+": closes in its own place");
            check(MusicFullTest.el(r,"music.key1")==null&&r.phoneMusicTap(400,open.cy())==PitRenderer.MISS&&!PitRenderer.musicKey(open.cx(),open.cy()),at+": no keys in the full view, nothing at the hidden bar");
            check(MusicFullTest.press(r,"music.full")&&!MusicCluster.full,at+": closed");draw(r,t,1200,body);
            if(ly==plain){int i=ly.shown(21000);check(r.phoneMusicTap(40,52+body*.55f)==PitRenderer.TOOK||i==3||body<900,at+": a plain line on");}
            for(int z=0;z<4;z++){MusicCluster.lyricSize=z;draw(r,t,1300+z,body);LyricLayout y=MusicFullTest.lay(r);
                if(ly==l)for(int i=0;i<y.n;i++)check(y.y[i]<=bar&&y.y[i]-y.size[i]*.95f>=106,at+" size "+z+": a line at "+y.y[i]);}
            MusicCluster.lyricSize=1;
            check(MusicFullTest.press(r,"music.settings")&&MusicFullTest.press(r,"music.size2")&&MusicCluster.lyricSize==2&&r.musicBarY()==0&&MusicFullTest.press(r,"music.close"),at+": the settings window");MusicCluster.lyricSize=1;}

        // (lyrics are kept by title: a new state, a new title) late lyrics: one turn, LY_MS long, the cover only shrinking, no new picture; then still
        PitRenderer r=new PitRenderer();r.setSymmetric(true);r.setPage(ClusterPicker.page(ClusterPicker.MUSIC));r.setArtwork(MusicLookTest.art(0xffc81edc));PitRenderer.musicShape(1572,true);MusicCluster m=cluster(r);MediaState.offline=null;
        draw(r,track(3,"Late One",null,5000),5000,1572);check(!r.musicMoving()&&get(m,"turn")==0,"first sight: the large cover, at once");
        int looks=MusicCluster.looks;float e0=0;MediaState.Snapshot t=track(3,"Late One",l,8000);
        for(long n=8000;n<8000+MusicCluster.LY_MS;n+=16){draw(r,t,n,1572);float e=get(m,"turn");check(r.musicMoving()&&e>=e0&&e<1,"turning at "+n);e0=e;}
        draw(r,t,8000+MusicCluster.LY_MS,1572);check(!r.musicMoving()&&get(m,"turn")==1&&MusicCluster.looks==looks,"turned once, the backdrop kept");
        // the next track, its lyrics a second later: no large cover between; none found: the cover then
        for(long n=20000;n<21000;n+=100){draw(r,track(3,"Second Song",null,n),n,1572);check(get(m,"turn")==1,"waiting for the lyrics");}
        draw(r,track(3,"Second Song",l,21000),21000,1572);check(get(m,"turn")==1&&!r.musicMoving(),"they came: nothing turned");
        draw(r,track(3,"Third Song",null,30000),30000,1572);draw(r,track(3,"Third Song",Lrc.NONE,30500),30500,1572);draw(r,track(3,"Third Song",Lrc.NONE,31000),31000,1572);check(get(m,"turn")==0,"none: the large cover");
        // lying down: the page's own places
        PitRenderer.musicShape(330,false);draw(r,t,40000,428);check(MusicFullTest.el(r,"music.full").b<140&&MusicFullTest.el(r,"music.key1").t==MusicCluster.KEY_T-6&&r.musicBarY()==0,"landscape as before");
        MusicFullTest.shape(428,false,false);MusicCluster.lyricSize=size0;MediaState.offline=off0;PitRenderer.musicFullEdited();MusicCluster.consumeEdited();
        System.out.println("MusicPortraitTest PASS");
    }
}
