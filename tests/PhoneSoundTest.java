package com.i30pd.seconddisplay;

import com.veloster.vehicle.SoundSettings;
import com.veloster.vehicle.SynthSet;
import java.util.Arrays;
import java.util.Collections;

/** 폰 엔진음 (12-23): only to the car, silent on old values and in calls, quiet under guidance; and 지연 재기 finds its sweep. */
public final class PhoneSoundTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] args){com.veloster.vehicle.SettingsLayout.TRIAL_SOUNDS=true;   // the sounds on trial too, on either branch
        String car="AA:BB:CC:DD:EE:FF",other="11:22:33:44:55:66",hidden="XX:XX:XX:XX:EE:FF";
        check(PhoneSoundRule.toCar(8,car,car,Arrays.asList(car,other)),"to the car");
        check(!PhoneSoundRule.toCar(2,"",car,Collections.singletonList(car)),"never the phone's speaker");
        check(!PhoneSoundRule.toCar(8,other,car,Arrays.asList(car,other)),"never other earphones");
        check(!PhoneSoundRule.toCar(8,car,car,Collections.<String>emptyList()),"the car's audio gone");
        check(!PhoneSoundRule.toCar(8,car,null,Collections.singletonList(car)),"no car known");
        check(PhoneSoundRule.toCar(8,hidden,car,Collections.singletonList(car)),"a hidden address, the car alone");
        check(!PhoneSoundRule.toCar(8,hidden,car,Arrays.asList(car,other)),"a hidden address, two devices");
        check(PhoneSoundRule.fresh(170)==1&&PhoneSoundRule.fresh(700)>.4f&&PhoneSoundRule.fresh(700)<.6f&&PhoneSoundRule.fresh(1000)==0&&PhoneSoundRule.fresh(99999)==0,"old values fade out");
        check(PhoneSoundRule.under(new int[]{1,1},0)==1,"music alone: full");
        check(PhoneSoundRule.under(new int[]{1,12},0)==PhoneSoundRule.DUCK,"guidance");
        check(PhoneSoundRule.under(new int[]{12,2},0)==0&&PhoneSoundRule.under(new int[0],2)==0&&PhoneSoundRule.under(new int[0],1)==0,"calls");
        check(PhoneSoundRule.both(false,true)&&!PhoneSoundRule.both(true,true)&&!PhoneSoundRule.both(false,false)&&!PhoneSoundRule.both(false,null),"never both at once");
        float g=1;int n=0;while(g>0){float w=PhoneSoundRule.step(g,0,1024,44100);check(g-w<.2f,"no jump");g=w;n++;}check(n>=5&&n<=7,"out in about 120 ms: "+n);
        check(PhoneSoundRule.lighter(0,.5)==0&&PhoneSoundRule.lighter(0,.8)==1&&PhoneSoundRule.lighter(1,.8)==2&&PhoneSoundRule.lighter(2,2)==2,"lighter only when it cannot keep up");
        // the phone's own engine: 핫해치 4기통 at the page's values before a choice, all 18 and nothing of the old sounds, kept as text
        Draft d=new Draft(PhoneVoice.ROWS,false);int[] v=SynthSet.read(d.view(PhoneVoice.BASE));
        check(v[SynthSet.KIND.at]==SynthSet.A&&v[SynthSet.ENGINE_A.at]==0&&PhoneVoice.name(v).equals("핫해치 4기통"),"the first engine");
        int[] def=SynthSet.read(null);for(SoundSettings.Row r:SynthSet.ROWS)check(r==SynthSet.KIND||r==SynthSet.ENGINE_A||v[r.at]==(PhoneVoice.BASE.containsKey(r.key)?(Integer)PhoneVoice.BASE.get(r.key):SynthSet.shift(r)?0:def[r.at])&&(SynthSet.shift(r)||PhoneVoice.def(r)==v[r.at]),"the page's own value: "+r.key);
        check(v[SoundSettings.row("engine_sound_b_i4_pops").at]==35&&v[SoundSettings.row("engine_sound_b_v12_pops").at]==50&&v[SoundSettings.row("engine_sound_b_r2_pops").at]==100&&v[SoundSettings.row("engine_sound_b_r6_pops").at]==0,"팝 빈도 as the pages, not the car's 200 %");
        int n17=0;for(int k=1;k<=2;k++)for(int e=0;e<SynthSet.engine(k).names.length;e++,n17++){d.put(PhoneVoice.BASE,SynthSet.KIND,k);d.put(PhoneVoice.BASE,SynthSet.engine(k),e);
            Draft back=new Draft(PhoneVoice.ROWS,false);back.load(d.save());int[] w=SynthSet.read(back.view(PhoneVoice.BASE));
            check(w[SynthSet.KIND.at]==k&&w[SynthSet.engine(k).at]==e&&PhoneVoice.name(w).equals(SynthSet.engine(k).names[e]),"kept: "+k+" "+e);
            int gone=k==2&&(e==0||e==SynthSet.RACE)?2:1;java.util.List<SoundSettings.Row> all=new java.util.ArrayList<SoundSettings.Row>(PhoneVoice.only(SynthSet.main(w)));all.addAll(PhoneVoice.only(SynthSet.fine(w)));
            for(SoundSettings.Row r:all)check(!r.key.contains("bass")&&!r.name.equals("변속음"),"no 저음, no 변속음 row");
            check(all.size()==SynthSet.main(w).length+SynthSet.fine(w).length-gone&&PhoneVoice.resets(w).size()==SynthSet.resets(w).length-gone,"every other slider");}
        check(n17==18,"18 engines");
        // 변속음: on at first in the car's 2.0 직렬 4기통 (owner 12-29), never the phone's own; a car that sends none has none, what a car sends stays
        {SoundSettings.Row s=SoundSettings.row("engine_sound_b_i4_shift");Draft x=new Draft(PhoneVoice.ROWS,false);x.put(PhoneVoice.BASE,SynthSet.KIND,2);x.put(PhoneVoice.BASE,SynthSet.ENGINE_B,0);check(s.def==100&&SynthSet.read(x.view(PhoneVoice.BASE))[s.at]==0,"the phone's own: none");
            Draft c=new Draft(SynthSet.ROWS,false);java.util.Map<String,Object> sent=new java.util.HashMap<String,Object>();sent.put("engine_sound_kind",2);check(SynthSet.read(c.view(sent))[s.at]==0&&c.changed(sent).isEmpty(),"an older car: none");
            for(int k:new int[]{0,55,100}){sent.put(s.key,k);check(SynthSet.read(c.view(sent))[s.at]==k&&c.changed(sent).isEmpty(),"the car's own: "+k);}}
        {Draft x=new Draft(PhoneVoice.ROWS,false);x.load("engine_sound_kind=2\nengine_sound_b=5\nengine_sound_b_exhaust=120\n");int[] w=SynthSet.read(x.view(PhoneVoice.BASE));
            check(PhoneVoice.name(w).equals("4.5 V8 플랫")&&w[SoundSettings.row("engine_sound_b_exhaust").at]==120,"an update keeps the engine and its sliders: "+x.save());}
        // the sweep in a recording: late, quieter, a cabin's echoes and road noise over it, by its own rate
        java.util.Random r=new java.util.Random(1223);int rate=LagProbe.RATE,at=12345,span=rate/2;
        for(int noise:new int[]{0,300,1200}){short[] rec=new short[rate];double low=0;
            for(int i=0;i<rec.length;i++){low+=.02*(r.nextGaussian()-low);double x=noise*(.3*r.nextGaussian()+6*low);
                for(int[] e:new int[][]{{0,1500},{260,700},{900,500},{2400,250}}){int k=i-at-e[0];if(k>=0&&k<LagProbe.LEN)x+=e[1]*LagProbe.SWEEP[k];}
                rec[i]=(short)Math.max(-32768,Math.min(32767,x));}
            int f=LagProbe.find(rec,1000,span);check(Math.abs(f-(at-1000))<=2,"found under noise "+noise+": "+f);
            check(LagProbe.find(rec,at+4000,span/2)<0,"none where there is none, noise "+noise);}
        check(LagProbe.find(new short[rate],0,span)<0,"silence");
        check(LagProbe.middle(new int[]{310,-1,305,312,900})==310&&LagProbe.middle(new int[]{310,-1,-1,312,-1})<0&&LagProbe.middle(new int[]{100,300,500,700,900})<0,"three must agree");
        System.out.println("PASS: PhoneSoundTest");
    }
}
