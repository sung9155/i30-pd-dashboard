// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import com.i30pd.seconddisplay.Edits;
import com.i30pd.seconddisplay.Frame;
import java.util.HashMap;
import java.util.Map;

/** 가사 싱크 (owner 12-30): 모든 곡 + 이 곡, one sum everywhere, each its own to set, hold and reset; what was saved before
 *  still reads the same; a phone or a car from before 모든 곡 loses no track's value. */
public final class LyricSyncTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static final class Car implements RemoteEdits.Car {
        final Map<String,Object> prefs=new HashMap<String,Object>();final Map<String,Long> at=new HashMap<String,Long>();float speed=0;
        public float speed(){return speed;}public float odo(){return Float.NaN;}public int today(){return 20260101;}public long now(){return 1;}
        public MaintItems.Store store(){return new MaintItems.Store(){public String get(String k){return "";}public void put(String k,String v){}};}
        public Object pref(String k){return prefs.get(k);}public long prefAt(String k){Long t=at.get(k);return t==null?0:t;}
        public void apply(Map<String,Object> v,Map<String,Long> t){prefs.putAll(v);at.putAll(t);}
        public void notice(String s){}public String backupJson(){return "{}";}public void restore(Map<String,Object> j){}
    }
    static Map<String,Object> cfg(Car c){CarOutlet.config(c.prefs,"ko");return new HashMap<String,Object>(CarOutlet.cfg);}
    /** The phone's edits to the car and its answers back. */
    static void send(Edits e,Car car){Frame f=new Frame();f.feed(RemoteEdits.line(car,CarOutlet.SYNC));e.car(f.maint);
        for(String l:e.due()){String a=RemoteEdits.edit(l,car);if(a!=null){f.feed(a);e.ack(f.ack);}}
        for(String l:RemoteEdits.tick(car)){f.feed(l);e.ack(f.ack);}}

    public static void main(String[] a){
        Lrc l=Lrc.parse(MusicLookTest.LRC);MediaState.Snapshot one=MusicFullTest.track("Song One",l,12000),two=MusicFullTest.track("Song Two",l,12000),
            plain=MusicFullTest.track("Plain",Lrc.parse(Lrc.plainText("one\ntwo",200000)),12000);
        String k1=LyricSync.key(one),k2=LyricSync.key(two);long now=one.nowMs();

        // an update: only the tracks' list was saved, no ALL_KEY
        LyricSync.setAll(0);LyricSync.load(k1+"=1000;"+k2+"=-500");
        check(LyricSync.all()==0&&one.lyricMs()==now+1000&&two.lyricMs()==now-500,"saved before: the lines stay where they were");
        String saved=LyricSync.save();
        LyricSync.setAll(1500);check(one.lyricMs()==now+2500&&two.lyricMs()==now+1000&&LyricSync.save().equals(saved),"both, and opposite signs; the tracks' list untouched");
        check(MusicFullTest.track("Third",l,12000).lyricMs()==now+1500&&plain.lyricMs()==now,"only 모든 곡 on a track never set; plain lyrics do not move");
        LyricSync.set(k1,0);check(one.lyricMs()==now+1500&&LyricSync.all()==1500&&LyricSync.get(k2)==-500,"이 곡 back to 0: the rest stays");
        LyricSync.setAll(99999);LyricSync.set(k1,99999);check(LyricSync.all()==LyricSync.LIMIT&&LyricSync.get(one)==2*LyricSync.LIMIT,"each up to 30 s");
        LyricSync.setAll(-99999);LyricSync.set(k1,-99999);check(LyricSync.all()==-LyricSync.LIMIT&&one.lyricMs()==0,"each down to -30 s, never before the start");

        // the window: each row on its own
        LyricSync.setAll(0);LyricSync.load("");MusicCluster.takeEdited();MusicFullTest.shape(428,false,false);
        PitRenderer r=new PitRenderer();r.setSymmetric(true);r.setPage(ClusterPicker.page(ClusterPicker.MUSIC));
        MusicFullTest.draw(r,one,1000,480);MusicFullTest.press(r,"music.settings");MusicFullTest.draw(r,one,1000,480);
        check(MusicFullTest.press(r,"music.all.faster")&&LyricSync.all()==500&&LyricSync.get(k1)==0&&PitRenderer.musicEdited()==MusicCluster.ALL,"모든 곡 빠르게: only that is sent");
        check(MusicFullTest.press(r,"music.slower")&&LyricSync.all()==500&&LyricSync.get(k1)==-500&&PitRenderer.musicEdited()==MusicCluster.SONG,"이 곡 느리게");
        Taps.El h=MusicFullTest.el(r,"music.all.slower");int d=r.musicHoldDir(h.cx(),h.cy());for(int i=0;i<4;i++)r.musicStep(d);
        check(d==-2&&LyricSync.all()==-1500&&LyricSync.get(k1)==-500,"모든 곡 held");
        h=MusicFullTest.el(r,"music.faster");d=r.musicHoldDir(h.cx(),h.cy());for(int i=0;i<4;i++)r.musicStep(d);
        check(d==1&&LyricSync.all()==-1500&&LyricSync.get(k1)==1500,"이 곡 held");
        MusicFullTest.draw(r,two,2000,480);check(MusicFullTest.press(r,"music.faster")&&LyricSync.get(k2)==500&&LyricSync.get(k1)==1500,"the next track: its own value");
        check(MusicFullTest.press(r,"music.sync0")&&LyricSync.get(k2)==0&&LyricSync.all()==-1500&&LyricSync.get(k1)==1500,"이 곡 초기화");
        LyricSync.set(k2,500);check(MusicFullTest.press(r,"music.all.sync0")&&LyricSync.all()==0&&LyricSync.get(k2)==500,"모든 곡 초기화");
        MusicFullTest.draw(r,plain,3000,480);check(MusicFullTest.el(r,"music.all.faster")==null&&MusicFullTest.el(r,"music.faster")==null&&MusicFullTest.el(r,"music.size1")!=null,"plain lyrics: no timing, the sizes stay");

        // new phone, new car
        Car car=new Car();car.prefs.put(LyricSync.KEY,k1+"=1000");
        RemoteConfig ph=new RemoteConfig();ph.merge(cfg(car),true);ph.apply(true,"n",true);
        check(LyricSync.allOn&&LyricSync.all()==0&&LyricSync.get(k1)==1000,"the car's values on the phone");
        Edits e=new Edits();e.setting(LyricSync.ALL_KEY,-2000,5000);car.speed=50;send(e,car);ph.apply(true,"n",true);
        check(LyricSync.all()==0,"the car has not taken it");LyricSync.waiting(e.waiting(LyricSync.KEY),e.waiting(LyricSync.ALL_KEY));
        check(LyricSync.all()==-2000&&LyricSync.get(k1)==1000,"driving: as picked here until the car stops");
        car.speed=0;send(e,car);check(Integer.valueOf(-2000).equals(car.prefs.get(LyricSync.ALL_KEY))&&(k1+"=1000").equals(car.prefs.get(LyricSync.KEY))&&e.pending.isEmpty(),"below 0 taken at the stop, the tracks' list as it was");
        ph.merge(cfg(car),true);ph.apply(true,"n",false);check(LyricSync.all()==-2000&&LyricSync.get(k1)==1000,"units not followed: still the car's timing");
        e.setting(LyricSync.ALL_KEY,30500,6000);send(e,car);check(Integer.valueOf(-2000).equals(car.prefs.get(LyricSync.ALL_KEY))&&e.results.get(0).contains("거부"),"past 30 s: refused");
        check(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":9,\"at\":7000,\"key\":\"lyric_sync_all\",\"v\":\"x\"}",car).contains("refused"),"a text: refused");
        LyricSync.load(k1+"=1000;"+k2+"=\"%");e.setting(LyricSync.KEY,k1+"=1000;a\"b|c|200=500",8000);
        check((k1+"=1000;a\"b|c|200=500").equals(e.waiting(LyricSync.KEY)),"a track with a quote in its name comes back whole");

        // new phone, a car from before: no ALL_KEY in its line
        Map<String,Object> old=cfg(car);old.remove(LyricSync.ALL_KEY);LyricSync.load("");
        ph=new RemoteConfig();ph.merge(old,true);ph.apply(true,"n",true);LyricSync.waiting(null,Integer.valueOf(1000));
        check(!LyricSync.allOn&&LyricSync.all()==0&&LyricSync.get(k1)==1000&&one.lyricMs()==now+1000,"an older car: the same lines as it shows");
        MusicFullTest.draw(r,one,4000,480);check(MusicFullTest.el(r,"music.all.faster")==null&&r.musicHoldDir(h.cx(),h.cy())==1&&MusicFullTest.press(r,"music.faster")&&LyricSync.get(k1)==1500,"이 곡 still works there");
        // a phone from before, new car: it sends the tracks' list, size and colour, never ALL_KEY
        car.prefs.put(LyricSync.ALL_KEY,2000);e=new Edits();e.setting(LyricSync.KEY,k1+"=500",9000);e.setting("lyric_size",2,9000);send(e,car);
        check(Integer.valueOf(2000).equals(car.prefs.get(LyricSync.ALL_KEY))&&(k1+"=500").equals(car.prefs.get(LyricSync.KEY)),"an older phone: 모든 곡 stays");

        LyricSync.allOn=true;LyricSync.setAll(0);LyricSync.load("");MusicCluster.takeEdited();MusicCluster.full=false;Theme.select("n");
        System.out.println("PASS LyricSyncTest "+checks+" checks");
    }
}
