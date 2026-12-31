package com.veloster.vehicle;

import java.util.*;

/** 엔진 사운드's two synthesizers (SynthSet): an update keeps the sound there was, the pages' ranges and defaults, what the settings and the phone show. */
public class SynthSetTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    private static int[] with(Object... kv){Map<String,Object> m=new HashMap<String,Object>();for(int i=0;i<kv.length;i+=2)m.put((String)kv[i],kv[i+1]);return SynthSet.read(m);}
    /** 소리 조절's settings (SettingsLayout rows) for these values, both chips. */
    private static List<Integer> rows(){List<Integer> l=new ArrayList<Integer>();for(SoundPane.Cell c:SoundPane.cells(SynthSet.vals,0))if(c.row>=0&&c.type!=SoundPane.TILE&&c.type!=SoundPane.CHIP)l.add(c.row);return l;}
    public static void main(String[] a)throws Exception{com.veloster.vehicle.SettingsLayout.TRIAL_SOUNDS=true;   // the sounds on trial too, on either branch
        // an update: the old keys only, any engine: 기존 소리, the same number, the rows as they were with 소리 종류 added
        for(int e:new int[]{0,5,11,17,18,19}){int[] v=with("engine_sound",true,"engine_sound_engine",e,"engine_sound_exhaust",2);check(v[SynthSet.KIND.at]==SynthSet.OLD,"an update keeps the old sounds");}
        check(SettingsLayout.SOUND_ENGINES.length==18&&SettingsLayout.SOUND_MYCAR==18&&SettingsLayout.SOUND_CALM==19&&SettingsLayout.SOUND_LOOPS==17&&SettingsLayout.SOUND_ENGINES[11].startsWith("녹음"),"0..19 as they were");
        SynthSet.vals=SynthSet.read(null);List<Integer> old=rows();for(int r=0;r<=SettingsLayout.SOUND_REV;r++)check(old.contains(r)||r==SettingsLayout.SOUND_KIND||r==SettingsLayout.SOUND_ENGINE||r==SettingsLayout.SOUND_ADV,"every old row: "+r);
        // the originals' lists, defaults (synth_a.c is checked against the pages by tests/native) and ranges
        check(SynthSet.A_ENGINES.length==8&&SynthSet.B_ENGINES.length==10&&SynthSet.B_ENGINES[8].equals("1.3 로터리")&&SynthSet.B_ENGINES[SynthSet.RACE].equals("레이스카 6기통"),"18 engines, the new one last");
        String c=new String(java.nio.file.Files.readAllBytes(new java.io.File(System.getProperty("vn.root","."),"shared/native/synth_a.c").toPath()),"UTF-8");
        java.util.regex.Matcher m=java.util.regex.Pattern.compile(",DEF\\(([^)]*)\\)").matcher(c);int e=0;
        while(m.find()){String[] d=m.group(1).split(",");Map<String,Object> none=new HashMap<String,Object>();none.put("engine_sound_kind",1);none.put("engine_sound_a",e);int[] v=SynthSet.read(none);SoundSettings.Row[] s=SynthSet.SL_A[e];
            for(int k=0;k<9;k++)check(Math.round(Double.parseDouble(d[k])*(k==0?10:100))==v[s[k].at],"engine "+e+" default "+k);e++;}
        check(e==8,"8 rows of defaults");
        c=new String(java.nio.file.Files.readAllBytes(new java.io.File(System.getProperty("vn.root","."),"shared/native/synth_b.c").toPath()),"UTF-8");
        m=java.util.regex.Pattern.compile(" POPS\\[B_ENGINES\\]=\\{([^}]*)\\}").matcher(c);check(m.find(),"synth_b.c POPS");String[] pb=m.group(1).split(",");check(pb.length==10,"10 engines");pb[SynthSet.RACE]="0";
        // the car's own default: 200 % for nine, the race car none; what is stored stays, the old default too; a phone is told what plays, its own engine and an older car keep the page's
        Map<String,Object> sent=new HashMap<String,Object>(),page=new HashMap<String,Object>();sent.put("engine_sound_b_i4_pops",35);page.put("engine_sound_b_i4_pops",120);SynthSet.carPops(sent);SynthSet.pagePops(page);
        for(int i=0;i<10;i++){String k=SynthSet.POP_B[i].key;check(SynthSet.POP_B[i].def==(i==SynthSet.RACE?0:200)&&sent.get(k).equals(i==0?35:SynthSet.POP_B[i].def)&&page.get(k).equals(i==0?120:SynthSet.BPOP[i])&&SynthSet.BPOP[i]==Math.round(Double.parseDouble(pb[i])*100),"defaults, "+k);
            check(with(k,35)[SynthSet.POP_B[i].at]==35,"stored: kept, "+k);pb[i]=String.valueOf(SynthSet.POP_B[i].def/100.0);}   // the race car: none until asked for, C's value only the strength of one
        for(int i=0;i<10;i++){SoundSettings.Row q=SynthSet.POP_B[i],o=SynthSet.SL_A[0][4];int[] t=with("engine_sound_kind",2,"engine_sound_b",i);
            check(SynthSet.params(t)[15]==Double.parseDouble(pb[i])&&SynthSet.params(with("engine_sound_kind",2,"engine_sound_b",i,q.key,0))[15]==0&&SynthSet.params(with("engine_sound_kind",2,"engine_sound_b",i,q.key,200))[15]==2,"nothing saved: the car's default, "+q.key);
            check(q.name.equals(o.name)&&q.min==o.min&&q.max==o.max&&q.step==o.step&&java.util.Arrays.asList(SynthSet.main(t)).contains(q)&&java.util.Arrays.asList(SynthSet.resets(t)).contains(q),"as 로드's: "+q.key);
            check(SynthSet.params(with("engine_sound_kind",2,"engine_sound_b",i,SynthSet.POP_B[(i+1)%10].key,7))[15]==Double.parseDouble(pb[i]),"each engine its own");}
        Set<String> keys=new HashSet<String>();for(SoundSettings.Row r:SynthSet.ROWS){check(keys.add(r.key)&&r.key.startsWith("engine_sound_")&&SoundSettings.row(r.key)==r&&r.def>=r.min&&r.def<=r.max&&(r.max-r.min)%r.step==0&&(r.def-r.min)%r.step==0,r.key);
            check(CarOutlet.synced(r.key),"the phone may set "+r.key);}
        for(SoundSettings.Row r:SoundSettings.ENGINE)check(!keys.contains(r.key),"no old key taken: "+r.key);
        // owner 12-24: 로드's pops slider is called as the old sounds' one; its key, range and stored value stay
        SoundSettings.Row pop=SoundSettings.row("engine_sound_a_v10_pops");check(pop.name.equals("팝 빈도")&&pop.min==0&&pop.max==200&&pop.def==80&&with("engine_sound_a_v10_pops",135)[pop.at]==135,"팝 빈도: the name only");
        // stored, read back, wrong values
        int[] v=with("engine_sound_kind",1,"engine_sound_a",5,"engine_sound_a_v10_pipe",50,"engine_sound_a_v8f_pipe",7,"engine_sound_a_v10_pops","x","engine_sound_a_view",9);
        check(v[SynthSet.ENGINE_A.at]==5&&v[SoundSettings.row("engine_sound_a_v10_pipe").at]==50&&v[SoundSettings.row("engine_sound_a_v8f_pipe").at]==7&&v[SoundSettings.row("engine_sound_a_v10_pops").at]==80&&v[SoundSettings.row("engine_sound_a_view").at]==2,"per engine, wrong types and ranges mended");
        check(v[SoundSettings.row("engine_sound_a_v10_fit").at]==1&&v[SoundSettings.row("engine_sound_a_v12_fit").at]==0&&v[SoundSettings.row("engine_sound_b_v10_fit").at]==1&&v[SoundSettings.row("engine_sound_b_r2_fit").at]==0,"회전수 맞춤: the V10s only");
        // what is shown: the chosen family's rows only, B's one slider for its method
        SynthSet.vals=v;List<Integer> ra=rows();check(!ra.contains(SettingsLayout.SOUND_EXHAUST)&&!ra.contains(SettingsLayout.SOUND_POP)&&!ra.contains(-1),"none of the old sounds' rows");
        for(int must:new int[]{SettingsLayout.SOUND_VOLUME,SettingsLayout.SOUND_LEAD,SettingsLayout.SOUND_YIELD,SettingsLayout.SOUND_BOOST,SettingsLayout.SOUND_RESET})check(ra.contains(must),"the shared rows stay: "+must);
        // the old sounds' correction (owner 12-23): neither its rows nor its keys for a synthesizer, on the car and the phone; the synthesizers' own 저음 instead, untouched unless picked
        check(!ra.contains(SettingsLayout.SOUND_BASS)&&!ra.contains(SettingsLayout.SOUND_LOUD)&&SynthSet.oldOnly("engine_sound_hpf")&&SynthSet.oldOnly("engine_sound_loud")&&!SynthSet.oldOnly("engine_sound_volume"),"저음 · 음악 중 크게 are the old sounds'");
        check(ra.contains(SettingsLayout.SOUND_SYN+SynthSet.BASS.at)&&SynthSet.BASS.def==0&&SynthSet.BASS_HZ[0]==0&&SynthSet.BASS_HZ.length==SynthSet.BASS.names.length&&with("engine_sound_kind",2,"engine_sound_hpf",150,"engine_sound_bass",50,"engine_sound_loud",true)[SynthSet.BASS.at]==0,"원본 그대로, whatever the old sounds have saved");
        int sliders=0;for(int r:ra){SoundSettings.Row s=SettingsLayout.synth(SettingsLayout.SOUND,r);if(s!=null)check(s==SynthSet.BASS||s==SynthSet.PEDAL||s.key.startsWith("engine_sound_a_"),"A's only");if(s!=null&&s.kind==SoundSettings.RANGE)sliders++;}check(sliders==9,"A's nine sliders: "+sliders);
        for(int mode=0;mode<3;mode++){SynthSet.vals=with("engine_sound_kind",2,"engine_sound_b_mode",mode);int n=0;String three="";
            for(int r:rows()){SoundSettings.Row s=SettingsLayout.synth(SettingsLayout.SOUND,r);if(s==null)continue;check(s==SynthSet.BASS||s==SynthSet.PEDAL||s.key.startsWith("engine_sound_b_"),"B's only");if(s.kind==SoundSettings.RANGE)n++;if(s.key.endsWith("_loops")||s.key.endsWith("_grain")||s.key.endsWith("_rough"))three+=s.key.substring(15);}
            check(n==8&&three.equals(mode==0?"loops":mode==1?"grain":"rough"),"B mode "+mode+": "+n+" "+three);}
        // the race car (owner 12-25): his values, its own two sliders for it alone, every place before it as it was
        {int[] r=with("engine_sound_kind",2,"engine_sound_b",9);double[] p=SynthSet.params(r);check(p[1]==9&&p[2]==0&&p[15]==0&&p[16]==0&&p[17]==.65&&p[18]==0&&p[4]==1&&p[8]==1&&p[9]==.35&&p[10]==1&&p[11]==2&&p[14]==1,"the owner's values: "+java.util.Arrays.toString(p));
         check(SynthSet.POP_B[8].at==SynthSet.ROWS.length-8&&SynthSet.FIT_B[9].at==SynthSet.ROWS.length-7&&SynthSet.SHIFT_B[9].at==SynthSet.ROWS.length-2&&SynthSet.PEDAL.at==SynthSet.ROWS.length-1,"added at the end");
         check(p.length==21&&java.util.regex.Pattern.compile("P_CRACK,P_WHINE,P_CLACK,P_SHIFT,P_PEDAL,P_N\\}").matcher(new String(java.nio.file.Files.readAllBytes(new java.io.File(System.getProperty("vn.root","."),"shared/native/synth.h").toPath()),"UTF-8")).find(),"synth.h's order");
         for(int i=0;i<10;i++)for(SoundSettings.Row q:SynthSet.RACE_B){int[] t=with("engine_sound_kind",2,"engine_sound_b",i);List<SoundSettings.Row> all=new ArrayList<SoundSettings.Row>(java.util.Arrays.asList(SynthSet.main(t)));all.addAll(java.util.Arrays.asList(SynthSet.fine(t)));
             check(all.contains(q)==(i==9)&&all.size()==(i==9?16:i==0?14:13)&&java.util.Arrays.asList(SynthSet.resets(t)).contains(q)==(i==9),"engine "+i+": "+q.key);}}
        // 변속음 (owner 12-26): 2.0 직렬 4기통 and the race car, as in synth_b.c's SHIFT; on at first in the 2.0 직렬 4기통 alone (owner 12-29), a chosen value (0 too) stays, an old 변속 크랙 value turns nothing on
        {java.util.regex.Matcher s=java.util.regex.Pattern.compile(" SHIFT\\[B_ENGINES\\]=\\{(.*)\\};").matcher(c);check(s.find(),"synth_b.c SHIFT");Set<Integer> has=new HashSet<Integer>();java.util.regex.Matcher n=java.util.regex.Pattern.compile("\\[(\\d+)\\]=").matcher(s.group(1));while(n.find())has.add(Integer.parseInt(n.group(1)));
         Map<String,Object> car=new HashMap<String,Object>();SynthSet.carPops(car);check(has.size()==2,"two engines");
         for(int i=0;i<10;i++){SoundSettings.Row q=SynthSet.SHIFT_B[i];check(has.contains(i)==(q!=null),"engine "+i);int[] t=with("engine_sound_kind",2,"engine_sound_b",i,"engine_sound_b_r6_crack",100,"engine_sound_crack",100);int first=i==0?100:0;check(SynthSet.params(t)[19]==first/100.0,"never chosen: "+i);if(q==null)continue;
             check(q.name.equals("변속음")&&q.min==0&&q.max==100&&q.def==first&&java.util.Arrays.asList(SynthSet.main(t)).contains(q)&&java.util.Arrays.asList(SynthSet.resets(t)).contains(q)&&car.get(q.key).equals(first)&&SynthSet.text(q,55,t).equals("55 %"),q.key);
             check(SynthSet.params(with("engine_sound_kind",2,"engine_sound_b",i,q.key,100))[19]==1&&SynthSet.params(with("engine_sound_kind",2,"engine_sound_b",9-i,q.key,100))[19]==(i==9?1:0),"each engine its own");
             for(int k:new int[]{0,40,100}){Map<String,Object> own=new HashMap<String,Object>();own.put(q.key,k);SynthSet.carPops(own);check(own.get(q.key).equals(k)&&SynthSet.params(with("engine_sound_kind",2,"engine_sound_b",i,q.key,k))[19]==k/100.0,"chosen "+k+": kept, "+q.key);}}}
        // 변속 크랙 is no setting any more: no row, not the phone's to set, a stored or restored value plays nothing and changes nothing else
        {String k="engine_sound_b_r6_crack";for(SoundSettings.Row q:SynthSet.ROWS)check(!q.key.equals(k)&&!q.name.equals("변속 크랙"),"no row: "+q.key);
         check(SoundSettings.row(k)==null&&!CarOutlet.synced(k)&&SynthSet.RACE_B.length==2,"neither the settings nor the phone know it");
         Map<String,Object> ui=new HashMap<String,Object>(),file=new HashMap<String,Object>(),sets=new HashMap<String,Object>();ui.put(k,100);ui.put("engine_sound_kind",2);ui.put("engine_sound_b",9);sets.put("pit_vehicle_ui",ui);file.put("settings",sets);
         Map<String,Object> back=SettingsBackup.imported(file,new HashMap<String,Map<String,Object>>()).get("pit_vehicle_ui");check(back.get("engine_sound_kind").equals(2),"a backup restored");
         double[] was=SynthSet.params(with("engine_sound_kind",2,"engine_sound_b",9)),now=SynthSet.params(SynthSet.read(back));check(now[1]==9&&now[16]==0&&java.util.Arrays.equals(was,now),"restored with 100: none, all else the same: "+java.util.Arrays.toString(now));}
        // the texts as on the pages
        int[] b=with("engine_sound_kind",2);
        check(SynthSet.text(SoundSettings.row("engine_sound_b_pipe"),100,b).equals("1.70 m")&&SynthSet.text(SoundSettings.row("engine_sound_a_v8f_pipe"),18,b).equals("1.8 m")&&SynthSet.text(SoundSettings.row("engine_sound_b_muffler"),0,b).equals("직관")&&SynthSet.text(SoundSettings.row("engine_sound_b_muffler"),35,b).equals("39 %")&&SynthSet.text(SoundSettings.row("engine_sound_b_rough"),0,b).equals("없음"),"the pages' values");
        // steps, the bar, resets
        SoundSettings.Row p=SoundSettings.row("engine_sound_b_pipe");check(SynthSet.step(p,60,1)==60&&SynthSet.step(p,60,2)==65&&SynthSet.at(p,0)==60&&SynthSet.at(p,1)==170&&SynthSet.at(p,.5f)==115,"steps of the page");
        SynthSet.vals=v;Set<String> back=new HashSet<String>();for(SoundSettings.Row r:SynthSet.resets(v))back.add(r.key);check(back.size()==11&&back.contains("engine_sound_synth_bass")&&back.contains("engine_sound_a_v10_pipe")&&back.contains("engine_sound_a_v10_fit")&&!back.contains("engine_sound_a_v8f_pipe"),"이 엔진 기본값으로: this engine's only");
        // (the marker a phone knows the car by, engine_sound_kind always in the cfg: CarBtOutTest)
        SynthSet.vals=SynthSet.read(null);System.out.println("SynthSetTest OK");
    }
}
