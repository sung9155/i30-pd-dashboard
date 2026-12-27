package com.veloster.vehicle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 설정 → 엔진 사운드 (owner 12-23, 안 가): every cell inside the pane, none over another, big enough to tap, each engine one tile;
 *  the presses the design was chosen for (켜고 끄기 1, 같은 쪽 엔진 1, 다른 쪽 엔진 2, 크기 1, 들으며 조절 3); and what older versions
 *  saved reads as it did, since an update may change nothing the owner set. */
public final class SoundPaneTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    private static int[] vals(Object... kv){Map<String,Object> m=new HashMap<String,Object>();for(int i=0;i<kv.length;i+=2)m.put((String)kv[i],kv[i+1]);return SynthSet.read(m);}
    private static List<SoundPane.Cell> shown(SoundPane.Cell[] all){List<SoundPane.Cell> l=new ArrayList<SoundPane.Cell>();for(SoundPane.Cell c:all)if(c.shown())l.add(c);return l;}
    private static void place(SoundPane.Cell[] all,String where){
        List<SoundPane.Cell> l=shown(all);
        for(int i=0;i<l.size();i++){SoundPane.Cell c=l.get(i);String n=where+" "+c.name;
            check(c.l>=SettingsLayout.PANE_L-.01f&&c.r<=SettingsLayout.PANE_R+.01f&&c.t>=SettingsLayout.TOP-.01f&&c.b<=SettingsLayout.BOTTOM+.01f,n+" inside the pane");
            check(c.in<0||c.b<=SoundPane.BODY_B+.01f,n+" over the bar, not under it: "+c.b);
            check(c.type==SoundPane.NOTE||c.b-c.t>=40&&c.r-c.l>=100,n+" big enough");
            for(int j=0;j<i;j++){SoundPane.Cell d=l.get(j);check(c.l>=d.r-.01f||d.l>=c.r-.01f||c.t>=d.b-.01f||d.t>=c.b-.01f,n+" clear of "+d.name);}
            check(c.type==SoundPane.NOTE||SoundPane.hit(all,(c.l+c.r)/2,(c.t+c.b)/2)==c,n+" hits itself");
            if(c.seg!=null)for(int k=0;k<c.seg.length;k++)check(c.sw>=60&&c.segL(k)>=c.l&&c.segL(k)+c.sw<=c.r+.01f&&c.part(c.segL(k)+c.sw/2,c.st+c.sh/2)==k,n+" choice "+k);
            if(c.type==SoundPane.SLIDE){check(c.part(c.l+20,(c.t+c.b)/2)==SoundPane.MINUS&&c.part(c.r-20,(c.t+c.b)/2)==SoundPane.PLUS&&c.part((c.l+c.r)/2,(c.t+c.b)/2)==SoundPane.BAR,n+" − bar +");
                check(c.barAt(c.barL())==c.min&&c.barAt(c.barR())==c.max&&c.barAt(c.barX(c.def))==c.def&&c.stepped(c.min,SoundPane.MINUS)==c.min&&c.stepped(c.max,SoundPane.PLUS)==c.max,n+" its range");}}}
    /** Presses until c can be pressed, with c's own. */
    private static int presses(SoundPane.Cell[] all,SoundPane.Cell c){int n=1;
        if(c.in>=0&&(c.in!=SoundPane.tab||c.in==SoundPane.TUNE&&c.sub>=0&&c.sub!=SoundPane.fine))n++;   // its tab: one press, 세부 too (owner 12-25)
        if(c.in==SoundPane.ENGINE&&c.sub>=0&&c.sub!=SoundPane.fam)n++;
        c.show();check(c.shown()&&SoundPane.hit(all,(c.l+c.r)/2,(c.t+c.b)/2)==c,"reached: "+c.name);return n;}
    private static SoundPane.Cell cell(SoundPane.Cell[] all,int type,int row){for(SoundPane.Cell c:all)if(c.type==type&&c.row==row)return c;throw new AssertionError("no cell "+type+"/"+row);}
    private static SoundPane.Cell tile(SoundPane.Cell[] all,int kind,int k){for(SoundPane.Cell c:all)if(c.type==SoundPane.TILE&&c.kind==kind&&c.k==k)return c;throw new AssertionError("no engine "+kind+"/"+k);}
    public static void main(String[] a){com.veloster.vehicle.SettingsLayout.TRIAL_SOUNDS=true;   // the sounds on trial too, on either branch
        for(int car=0;car<2;car++){SettingsLayout.soundMyCar=car==1;
            for(int kind=0;kind<3;kind++)for(int e=0;e<(kind==0?25:SynthSet.engine(kind).names.length);e++)for(int mode=0;mode<(kind==2?3:1);mode++){
                if(kind==0&&e==SettingsLayout.SOUND_MYCAR&&car==0)continue;
                int[] v=vals("engine_sound_kind",kind,"engine_sound_a",e,"engine_sound_b",e,"engine_sound_b_mode",mode);SoundPane.Cell[] all=SoundPane.cells(v,kind==0?e:0);
                for(int t=0;t<SoundPane.TABS.length;t++)for(int c=0;c<4;c++){SoundPane.go(t);check(SoundPane.at()==t,"tab "+t);SoundPane.fam=c;place(all,"kind "+kind+" engine "+e+" tab "+t+"/"+c);}
                check(tile(all,kind,e)!=null&&SoundPane.cells(v,kind==0?e:0)==all,"its tile; nothing made again for the next frame");
                boolean reset=false;for(SoundPane.Cell c:all)reset|=c.type==SoundPane.RESET;check(reset!=(kind==0&&(e>=11&&e<17||e==19)),"기본값으로 but for a finished sound");}
            int n=0;for(SoundPane.Cell c:SoundPane.cells(vals(),0))if(c.type==SoundPane.TILE)n++;check(n==8+10+19+5+car,"every engine: "+n);}
        SettingsLayout.soundMyCar=false;
        // the presses, from the pane as it opens on 로드 · 미드십 V8
        SynthSet.vals=vals("engine_sound_kind",1);SoundPane.Cell[] all=SoundPane.cells(SynthSet.vals,0);
        SoundPane.open();check(SoundPane.tab==SoundPane.ENGINE&&SoundPane.fam==SynthSet.A,"opens on the engine that plays");
        check(presses(all,cell(all,SoundPane.WIDE,SettingsLayout.SOUND_ON))==1,"켜고 끄기: 1");
        check(presses(all,tile(all,SynthSet.A,0))==1,"같은 쪽 엔진: 1");
        SoundPane.open();check(presses(all,tile(all,SynthSet.B,5))==2,"다른 쪽 엔진: 2");
        SoundPane.open();check(presses(all,tile(all,SynthSet.OLD,21))==2,"사용자 기여: 2");SynthSet.vals=vals();SoundPane.open(21);check(SoundPane.fam==SoundPane.USER,"opens on it");SoundPane.open(3);check(SoundPane.fam==SynthSet.OLD,"기존 소리");
        {int on=0;for(int e=0;e<25;e++)for(SoundPane.Cell c:SoundPane.cells(vals(),e))if(c.row==SettingsLayout.SOUND_LAUNCH){on++;check(e>=20&&e<22&&c.sub==1&&c.in==SoundPane.TUNE,"런치 소리 in 세부");}check(on==2,"only the two 사용자 기여 engines that have one: "+on);}
        SynthSet.vals=vals("engine_sound_kind",1);all=SoundPane.cells(SynthSet.vals,0);
        SoundPane.open();check(presses(all,cell(all,SoundPane.STEP,SettingsLayout.SOUND_VOLUME))==1,"크기: 1");
        SoundPane.open();check(presses(all,cell(all,SoundPane.LISTEN,SettingsLayout.SOUND_REV))+presses(all,cell(all,SoundPane.SLIDE,SettingsLayout.SOUND_SYN+SynthSet.SL_A[4][6].at))==3,"들으며 조절: 3");
        SoundPane.open();check(presses(all,cell(all,SoundPane.RESET,SettingsLayout.SOUND_RESET))==2,"세부: 2");
        // an update: what older versions saved. Before the synthesizers there was no 소리 종류; the names changed, the numbers did not
        int[] v=vals("engine_sound",false,"engine_sound_engine",3,"engine_sound_volume",120);check(v[SynthSet.KIND.at]==SynthSet.OLD,"no 소리 종류 saved: the old sounds");
        v=vals("engine_sound_kind",2,"engine_sound_a",4,"engine_sound_b",5,"engine_sound_b_exhaust",120,"engine_sound_b_view",3,"engine_sound_b_mode",2,"engine_sound_synth_bass",1,"engine_sound_a_v8f_pops",20,"engine_sound_a_v8f_fit",1);
        check(v[SynthSet.KIND.at]==SynthSet.B&&v[SynthSet.ENGINE_A.at]==4&&v[SynthSet.ENGINE_B.at]==5&&v[SynthSet.SL_B[0].at]==120&&v[SynthSet.VIEW_B.at]==3&&v[SynthSet.MODE.at]==SynthSet.PHYS&&v[SynthSet.BASS.at]==1&&v[SynthSet.SL_A[4][4].at]==20&&v[SynthSet.FIT_A[4].at]==1,"a synthesizer's saved values as they were");
        check(SynthSet.KIND.key.equals("engine_sound_kind")&&SynthSet.ENGINE_A.names[4].equals("미드십 V8")&&SynthSet.ENGINE_B.names[5].equals("4.5 V8 플랫"),"the same engines under the new names");
        String[] keys={"engine_sound_volume","engine_sound_mix","engine_sound_pop","engine_sound_turbo","engine_sound_bov","engine_sound_lead_ms","engine_sound_pop_len","engine_sound_limiter","engine_sound_crack","engine_sound_bubble"};
        check(java.util.Arrays.equals(keys,SoundSettings.SOUND_KEYS)&&java.util.Arrays.equals(new int[]{70,100,100,100,100,80,100,0,0,0},SettingsLayout.SOUND_DEFAULT),"the old sounds' keys and defaults");
        for(int e=0;e<=22;e++)if(e!=18)check(SettingsLayout.engine(e)==e,"engine "+e+" as saved");
        Map<String,Object> m=new HashMap<String,Object>();m.put("engine_sound_fast",true);m.put("engine_sound_exhaust",3);m.put("engine_sound_yield",2);m.put("engine_sound_boost",1);m.put("engine_sound_hpf",90);m.put("engine_sound_place",1);
        for(Object[] x:new Object[][]{{"engine_sound",0},{"float_sound",0},{"engine_sound_fast",1},{"engine_sound_exhaust",3},{"engine_sound_yield",2},{"engine_sound_boost",1},{"engine_sound_hpf",90},{"engine_sound_place",3},{"engine_sound_loud",1}})
            check(SoundSettings.get(m,SoundSettings.row((String)x[0]))==(Integer)x[1],x[0]+" as saved, off when never set");
        SynthSet.vals=SynthSet.read(null);SoundPane.open();
        System.out.println("SoundPaneTest: "+checks+" checks");
    }
}
