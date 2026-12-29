package com.veloster.vehicle;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/** 정식 without the sounds on trial (SettingsLayout.TRIAL_SOUNDS and SYNTHS false, owner 12-24; then with the synthesizers, v1.40.0), over settings a test build left: whatever
 *  was chosen plays as a sound that is there, no key is written by reading, the pane has the eleven engines and 차분한 순정+ only,
 *  and a phone and a car of the other kind never get a row or a command they cannot answer. */
public final class TrialSoundsTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    private static Map<String,Object> saved(int kind,int engine){Map<String,Object> m=new HashMap<String,Object>();
        m.put("engine_sound",true);m.put("engine_sound_kind",kind);m.put("engine_sound_engine",engine);m.put("engine_sound_a",6);m.put("engine_sound_b",7);m.put("engine_sound_b_exhaust",120);m.put("engine_sound_volume",90);return m;}
    public static void main(String[] a){
        SettingsLayout.TRIAL_SOUNDS=SettingsLayout.SYNTHS=false;SettingsLayout.soundMyCar=true;   // even with the owner's own pack in the car
        for(int kind=0;kind<3;kind++)for(int e=-3;e<40;e++){
            Map<String,Object> m=saved(kind,e),was=new HashMap<String,Object>(m);int[] v=SynthSet.read(m);int plays=SettingsLayout.engine(e);
            check(v[SynthSet.KIND.at]==SynthSet.OLD,"never a synthesizer: "+kind);
            check(plays==(e>=0&&e<11||e==SettingsLayout.SOUND_CALM?e:0),"engine "+e+" plays "+plays);
            CarOutlet.config(m,"ko");String cfg=CarOutlet.cfgLine(CarOutlet.cfg,null);
            check(!cfg.contains(SoundSettings.LAUNCH)&&SoundSettings.remote(SoundSettings.LAUNCH)==null&&!cfg.contains("engine_sound_kind")&&!cfg.contains("engine_sound_b")&&cfg.contains("\"engine_sound_engine\":"+plays+",")&&cfg.contains("\"engine_sound_volume\":90"),"what a phone hears of it: "+cfg);
            check(m.equals(was),"nothing saved is touched");
            int n=0;boolean own=false;
            for(SoundPane.Cell c:SoundPane.cells(v,plays)){check(c.type!=SoundPane.CHIP||c.in!=SoundPane.ENGINE,"no 로드 · 트랙 chip");
                if(c.type==SoundPane.TILE){n++;own|=c.k==plays;check(c.kind==SynthSet.OLD&&(c.k<11||c.k==SettingsLayout.SOUND_CALM),"tile "+c.name);
                    check(c.t>=SoundPane.CHIP_T&&c.b<=SoundPane.BODY_B&&c.l>=SoundPane.L&&c.r<=SoundPane.R+.01f&&c.b-c.t>=40,"inside the pane: "+c.name);}
                check(c.name==null||!c.name.contains("녹음")&&!c.name.contains("물리")&&!c.name.contains("기존"),"word "+c.name);check(c.note==null||!c.note.contains("기존"),"word "+c.note);}
            check(n==12&&own,"eleven engines and 차분한 순정+, the one that plays among them: "+n);}
        SoundPane.open();SoundPane.Cell hit=SoundPane.hit(SoundPane.cells(SynthSet.vals,0),SoundPane.L+20,SoundPane.CHIP_T+20);
        check(hit!=null&&hit.type==SoundPane.TILE&&hit.k==0,"the pane opens on its engines");
        // back on a test build: read as chosen there (the same saved map)
        SettingsLayout.TRIAL_SOUNDS=SettingsLayout.SYNTHS=true;int[] v=SynthSet.read(saved(2,17));
        check(v[SynthSet.KIND.at]==SynthSet.B&&v[SynthSet.ENGINE_B.at]==7&&SettingsLayout.engine(17)==17,"a test build finds its sound again");SettingsLayout.TRIAL_SOUNDS=SettingsLayout.SYNTHS=false;
        // the phone's rows, and edits from a phone on the test channel
        SoundSettings.Row r=SoundSettings.row("engine_sound_engine");check(r.names.length==12&&r.ok(19)&&!r.ok(11)&&!r.ok(17)&&!r.ok(18)&&!r.ok(20)&&r.clamp(18)==0&&r.clamp(14)==0,"the engines a phone may set");
        for(SoundSettings.Row x:SynthSet.ROWS)check(SoundSettings.remote(x.key)==null&&!CarOutlet.synced(x.key),"not taken from a phone: "+x.key);
        check(CarOutlet.command("{\"cmd\":\"pack\",\"a\":\"ask\"}")==null,"the recordings' pack: no answer, as an older car");
        // this phone app and a car on the test channel
        Map<String,Object> car=new TreeMap<String,Object>(saved(1,0));check(SoundSettings.beyond(car),"로드 in the car");
        check(SoundSettings.beyond(saved(0,13))&&SoundSettings.beyond(saved(0,17))&&SoundSettings.beyond(saved(0,18))&&SoundSettings.beyond(saved(0,21)),"a recording, 물리 모델, 내 차 녹음 in the car");
        check(!SoundSettings.beyond(saved(0,3))&&!SoundSettings.beyond(saved(0,19))&&!SoundSettings.beyond(new HashMap<String,Object>()),"a sound both have");
        // v1.40.0: 로드 · 트랙 there, the recordings, 물리 모델, 내 차 녹음 and 사용자 기여 (20..24 of the test builds) not
        SettingsLayout.SYNTHS=true;
        for(int kind=0;kind<3;kind++)for(int e=-3;e<40;e++){
            Map<String,Object> m=saved(kind,e),was=new HashMap<String,Object>(m);int[] w=SynthSet.read(m);int plays=SettingsLayout.engine(e),old=0,road=0,track=0;
            check(w[SynthSet.KIND.at]==kind&&plays==(e>=0&&e<11||e==SettingsLayout.SOUND_CALM?e:0),"kind "+kind+", engine "+e);
            for(SoundPane.Cell c:SoundPane.cells(w,plays)){if(c.type==SoundPane.TILE){if(c.kind==SynthSet.OLD)old++;else if(c.kind==SynthSet.A)road++;else track++;}
                check(c.name==null||!c.name.contains("녹음")&&!c.name.contains("물리 모델")&&!c.name.contains("변속음")&&!c.name.contains("기여")&&!c.name.contains("런치"),"word "+c.name);}
            check(old==12&&road==SynthSet.A_ENGINES.length&&track==SynthSet.B_ENGINES.length,"tiles "+old+" "+road+" "+track);
            CarOutlet.config(m,"ko");check(CarOutlet.cfg.get("engine_sound_engine").equals(plays)&&CarOutlet.cfg.get(SynthSet.KIND.key).equals(kind),"what a phone hears of it");check(m.equals(was),"nothing saved is touched");}
        check(!SoundSettings.beyond(saved(2,13))&&SoundSettings.beyond(saved(0,13))&&SoundSettings.beyond(saved(0,22)),"a car on the test channel: 트랙 here too, a recording and 사용자 기여 not");
        check(SoundSettings.remote(SynthSet.KIND.key)!=null&&CarOutlet.command("{\"cmd\":\"pack\",\"a\":\"ask\"}")==null,"the synthesizers from a phone, no pack");
        SettingsLayout.TRACK=false;int[] nt=SynthSet.read(saved(2,17));int chips=0;for(SoundPane.Cell c:SoundPane.cells(nt,0)){if(c.type==SoundPane.CHIP)chips++;check(c.kind!=SynthSet.B||c.type!=SoundPane.TILE&&c.type!=SoundPane.CHIP,"no 트랙");}
        check(chips==2&&nt[SynthSet.KIND.at]==SynthSet.OLD&&SynthSet.read(saved(1,3))[SynthSet.KIND.at]==SynthSet.A&&SoundSettings.beyond(saved(2,3))&&!SoundSettings.beyond(saved(1,3)),"트랙 alone switched off");SettingsLayout.TRACK=true;
        System.out.println("TrialSoundsTest: "+checks+" checks");
    }
}
