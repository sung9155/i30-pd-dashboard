package com.veloster.vehicle;

import java.util.HashSet;
import java.util.Set;

/** NEW 표시 (NewMarks): what an update marks, for whom, and when a mark goes; and that every new screen, look and settings row
 *  has its line in NewMarks.TABLE. */
public final class NewMarksTest {
    static int checks;
    static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}
    static final int[] OLD=ordered(39);   // the order v1.35.8 saves: every screen it had, none of the later ones
    static int[] ordered(int below){int[] d=ClusterPicker.defaultOrder();int n=0;for(int s:d)if(s<below)n++;int[] o=new int[n];n=0;for(int s:d)if(s<below)o[n++]=s;return o;}
    static final int DAY=20000;
    static final int CL=ClusterPicker.CLASSIC,OV=ClusterPicker.OVERVIEW,TR=ClusterPicker.TRIPLE,NA=ClusterPicker.CARAUDIO;
    static void car(String saved,boolean before,String prev,int[] order){NewMarks.load(saved,before,prev,order,1000,DAY,false);}
    static int left(){String[] p=NewMarks.state().split("\\|",-1);return p[3].length()==0?0:p[3].split(",").length;}
    static boolean any(){return left()>0||NewMarks.list()||NewMarks.gear();}
    static int lines(boolean phone){int n=0;for(Object[] t:NewMarks.TABLE)if(t[phone?4:3]!=null)n++;return n;}
    static void page(int s){NewMarks.tick(s,PitRenderer.look(s),false,false,-1,0);}

    public static void main(String[] a){SettingsLayout.TRIAL_SOUNDS=true;
        SettingsLayout.diesel=true;   // DPF 알림 is a diesel's row: every line has its place
        table();
        // ---- who gets marks
        car(null,false,null,null);check(!any()&&NewMarks.dirty,"a first install: no mark at all, and that is saved");
        String fresh=NewMarks.state();car(fresh,true,"test-1224z",ClusterPicker.defaultOrder());check(!any()&&!NewMarks.dirty,"its next start: still none, nothing to save");
        NewMarks.load(null,false,null,null,1000,DAY,true);check(!any(),"a first install of the phone app: none");
        car(null,true,"v1.35.8",OLD);check(left()==lines(false)&&NewMarks.list()&&NewMarks.gear(),"v1.35.8 (no record of marks): every line of the car, "+left()+" of "+lines(false));
        car(null,true,null,OLD);check(left()==lines(false),"a build before 업데이트 내역 (no news_seen): every line");
        car(null,true,"v1.35.8",ClusterPicker.defaultOrder());check(!NewMarks.tab(TR)&&!NewMarks.tab(NA)&&NewMarks.tile(CL),"screens the saved order already names are not new, the rest is");
        NewMarks.load(null,true,"2.03",null,1000,DAY,true);check(left()==lines(true)&&NewMarks.cat(NewMarks.PHONE+4),"phone 2.03: every line of the phone");
        SettingsLayout.TRIAL_SOUNDS=SettingsLayout.SYNTHS=false;NewMarks.load(null,true,"2.03",null,1000,DAY,true);check(left()==lines(true)-1&&!NewMarks.cat(NewMarks.PHONE+4),"정식 without 폰 소리: no mark for it");
        String st=NewMarks.state();SettingsLayout.TRIAL_SOUNDS=SettingsLayout.SYNTHS=true;NewMarks.load(st,true,"2.03",null,1000,DAY,true);check(NewMarks.cat(NewMarks.PHONE+4),"its first build with it: marked then");
        car(null,true,"test-1223q",ClusterPicker.defaultOrder());
        check(NewMarks.look(CL,4)&&NewMarks.cat(SettingsLayout.SOUND)&&NewMarks.tile(ClusterPicker.MUSIC)&&left()==17&&NewMarks.view(),"a test user on 1223q: only what came after it (1225c, 1225d, 1225q, 1225t, 1226a, 1226e x2, 1227c, 1227e, 1227f, 1227h, 1228e, 1229c, 1229k, 1230a, 1231c, 0102b), "+left());
        car(null,true,"test-0102b",ClusterPicker.defaultOrder());check(!any(),"a test user on the newest build: none");
        car(null,true,"test-0102a",ClusterPicker.defaultOrder());check(left()==1&&NewMarks.row(SettingsLayout.FX,SettingsLayout.FX_GEAR_WORDS),"from 0102a: 기어 음성 again, now with words");
        NewMarks.load(null,true,"2.18",null,1000,DAY,true);check(left()==3,"phone 2.18: 2.24, 2.58 and 2.69 only, "+left());
        NewMarks.load(null,true,"9.99",null,1000,DAY,true);check(!any(),"the newest phone build: none");
        check(NewMarks.after("0105a","test-1230b",false)&&!NewMarks.after("1230b","test-0105a",false),"over new year");
        check(NewMarks.after("1224za","test-1224z",false)&&!NewMarks.after("1224z","test-1224za",false)&&!NewMarks.after("1224c","test-1224c",false),"z, then za; the same build is not after itself");
        car("garbage|x",true,"v1.35.8",OLD);check(!any()&&NewMarks.dirty,"a damaged record: none, never all at once");

        // ---- a line a later update adds: marked for everyone who has a record, also a first install of today
        String known=fresh.replace(",s"+TR+".0","").replace("s"+TR+".0,","");check(!known.equals(fresh),"test setup");
        car(known,true,"test-1223p",ClusterPicker.defaultOrder());check(!NewMarks.tab(TR),"(in the saved order already: no)");
        car(known,true,"test-1223p",OLD);check(NewMarks.tab(TR)&&left()==1,"a line it did not know, later than the build it ran: marked");

        car(null,true,"test-1227g",ClusterPicker.defaultOrder());check(left()==7&&NewMarks.row(SettingsLayout.FX,SettingsLayout.FX_GEAR_WORDS)&&NewMarks.row(SettingsLayout.SOUND,SettingsLayout.SOUND_PEDAL)&&NewMarks.row(SettingsLayout.MODE,SettingsLayout.MODE_LANE_OFF)&&NewMarks.row(SettingsLayout.MODE,SettingsLayout.MODE_CRUISE)&&NewMarks.row(SettingsLayout.FLOAT,SettingsLayout.F_REAL)&&NewMarks.row(SettingsLayout.SOUND,SettingsLayout.SOUND_USER)&&NewMarks.row(SettingsLayout.RPM,SettingsLayout.RPM_BEEP),"from 1227g: the two engines after its three, 변속 알림음 RPM and 플로팅 실제 크기로 보기");
        // ---- the list's own buttons (묶음 | 내 순서): ☷ until the list opens, the buttons while it is open that once
        car(null,true,"test-1225b",ClusterPicker.defaultOrder());check(left()==16&&NewMarks.list()&&NewMarks.view()&&NewMarks.cat(SettingsLayout.PAINT)&&NewMarks.cat(SettingsLayout.MODE)&&NewMarks.cat(SettingsLayout.SOUND),"an update to it: ☷ and the buttons, and the settings rows of 1225q, 1225t, 1226a and 1226e, and the 카세트 decks, and 1227c, 1227e, 1227f and 1227h");
        page(OV);check(NewMarks.view(),"a page: stays");NewMarks.tick(OV,0,true,false,-1,0);check(!NewMarks.list()&&NewMarks.view(),"the list open: on the buttons");
        page(OV);check(!NewMarks.view()&&left()==15,"closed: gone, the settings rows stay");
        // ---- opened
        car(null,true,"v1.35.8",OLD);
        check(NewMarks.tab(TR)&&NewMarks.tile(TR)&&NewMarks.tile(CL)&&!NewMarks.tab(CL)&&NewMarks.look(CL,4)&&!NewMarks.look(CL,0),"a new screen: tab and tile. A look: the tile and its dot, no tab");
        page(OV);check(NewMarks.list()&&NewMarks.gear()&&left()==lines(false),"another page open: nothing goes");
        PitRenderer.look(CL,0);page(CL);check(NewMarks.look(CL,4),"클래식 with another look: 입체 stays marked");
        PitRenderer.look(CL,4);page(CL);check(!NewMarks.look(CL,4)&&!NewMarks.tile(CL)&&NewMarks.dirty,"입체 shown: gone, to be saved");
        String s=NewMarks.state();car(s,true,"test-1224z",ClusterPicker.defaultOrder());check(!NewMarks.look(CL,4)&&NewMarks.tab(TR),"after a restart: gone stays gone, the rest stays");
        NewMarks.tick(OV,0,true,false,-1,0);check(!NewMarks.list()&&NewMarks.tile(TR)&&NewMarks.tab(TR),"the list open: ☷ clears, its tiles keep theirs");
        page(TR);check(!NewMarks.tab(TR)&&!NewMarks.tile(TR)&&NewMarks.tab(NA),"the new screen shown: its tab and tile clear, the other's stay");
        NewMarks.tick(OV,0,false,true,-1,0);check(!NewMarks.gear()&&NewMarks.cat(SettingsLayout.MODE)&&NewMarks.cat(SettingsLayout.SOUND),"settings open: ⚙ clears, the categories keep theirs");
        NewMarks.tick(OV,0,false,true,SettingsLayout.MODE,0);check(!NewMarks.cat(SettingsLayout.MODE)&&NewMarks.row(SettingsLayout.MODE,SettingsLayout.MODE_OPEN),"화면 옵션 open: its mark clears, the row shows its own");
        NewMarks.tick(OV,0,false,true,SettingsLayout.MODE,0);check(NewMarks.row(SettingsLayout.MODE,SettingsLayout.MODE_OPEN),"the row keeps it while the category is open");
        NewMarks.tick(OV,0,false,true,SettingsLayout.SOUND,0);check(!NewMarks.row(SettingsLayout.MODE,SettingsLayout.MODE_OPEN)&&NewMarks.row(SettingsLayout.MODE,SettingsLayout.MODE_REAR)&&!NewMarks.cat(SettingsLayout.SOUND),"left: the row that was drawn clears, one further down does not; 엔진 사운드 opened: cleared");
        car(null,true,"v1.35.8",OLD);
        for(int i=0;i<42;i++)NewMarks.tick(ClusterPicker.has(i)?i:OV,4,false,false,-1,0);PitRenderer.look(ClusterPicker.RETRO8,8);NewMarks.tick(ClusterPicker.RETRO8,8,false,false,-1,0);
        for(int c=0;c<SettingsLayout.CATS.length;c++){NewMarks.tick(OV,0,false,true,c,0);for(int i=0;i<30;i++)NewMarks.row(c,i);NewMarks.row(c,SettingsLayout.F_REAL);}
        NewMarks.tick(OV,0,true,false,-1,0);NewMarks.tick(OV,0,false,false,-1,0);check(!any(),"everything opened: nothing left, "+NewMarks.state());

        // ---- what this owner cannot open lights no button
        car(null,true,"test-1223p",OLD);long off=(1L<<TR)|(1L<<ClusterPicker.RETRO8)|(1L<<CL)|(1L<<NA)|(1L<<ClusterPicker.MUSIC);NewMarks.tick(OV,0,false,false,-1,off);
        NewMarks.tick(OV,0,true,false,-1,off);NewMarks.tick(OV,0,false,false,-1,off);check(!NewMarks.list(),"only switched-off screens are new: ☷ stays plain");
        NewMarks.tick(OV,0,false,false,-1,0);check(NewMarks.list(),"switched on again: marked");

        // ---- never opened: 3 updates and 14 days, both
        car(null,true,"v1.35.8",OLD);s=NewMarks.state();int all=left();
        for(int u=1;u<=5;u++){NewMarks.load(s,true,"x",ClusterPicker.defaultOrder(),1000+u,DAY,false);s=NewMarks.state();}
        NewMarks.load(s,true,"x",ClusterPicker.defaultOrder(),1005,DAY+20,false);check(left()==all,"five updates in one day count once at most: 20 days on, still marked");
        car(null,true,"v1.35.8",OLD);s=NewMarks.state();
        for(int u=1;u<=3;u++){NewMarks.load(s,true,"x",ClusterPicker.defaultOrder(),1000+u,DAY+u,false);s=NewMarks.state();}
        check(left()==all,"three updates in three days: still marked");
        NewMarks.load(s,true,"x",ClusterPicker.defaultOrder(),1003,DAY+13,false);check(left()==all,"day 13: still");
        NewMarks.load(s,true,"x",ClusterPicker.defaultOrder(),1003,DAY+14,false);check(!any(),"3 updates and 14 days: gone");
        car(null,true,"v1.35.8",OLD);s=NewMarks.state();NewMarks.load(s,true,"x",ClusterPicker.defaultOrder(),1000,DAY+100,false);check(left()==all,"100 days without an update: still");

        // no cost once everything is seen, and little before: 60 ticks a second
        car(null,true,"v1.35.8",OLD);page(OV);long t=System.nanoTime();for(int i=0;i<1000000;i++)page(OV);double ns=(System.nanoTime()-t)/1e6;check(ns<3000,"a tick took "+ns+" ns");
        System.out.println("PASS NewMarksTest ("+checks+" checks, "+Math.round(ns)+" ns a frame with every mark left)");
    }

    /** The looks each screen had in v1.35.8, or when the screen itself came (then its SCREEN or PART line speaks for them);
     *  the settings rows' highest number + 1 on 2026-12-24. Do not raise these for a new one: it gets its line in NewMarks.TABLE. Raised only when that line is taken out at the bottom (VFD, 12-30). */
    static final int LOOKS_NAMP=6;   // N앰프: its low 3 bits, the film of each look sits above them
    static final int[][] LOOKS={{ClusterPicker.TACHO,5},{ClusterPicker.RETRO8,9},{ClusterPicker.POWER,5},{ClusterPicker.MAINT,3},{ClusterPicker.CLASSIC,3},{ClusterPicker.NIGHT,4},{ClusterPicker.NEON,2},
        {ClusterPicker.MANUAL,3},{ClusterPicker.APEX,6},{ClusterPicker.TAXI,2},{ClusterPicker.BOOST,10},{ClusterPicker.CIRCUIT,2},{ClusterPicker.NAMP,LOOKS_NAMP},{ClusterPicker.CASSETTE,12},{ClusterPicker.TRIPLE,4},{ClusterPicker.CARAUDIO,6}};
    static final int[][] ROWS={{SettingsLayout.MODE,16},{SettingsLayout.PAINT,18},{SettingsLayout.LANG,9},{SettingsLayout.RPM,8},{SettingsLayout.FX,14},{SettingsLayout.NAVI,8},{SettingsLayout.DIAG,7}};
    static final String ADD=" has no line in NewMarks.TABLE (shared/src/com/veloster/vehicle/NewMarks.java): add one with the first build that has it";
    static boolean line(int kind,int a,int b){for(Object[] t:NewMarks.TABLE)if((Integer)t[0]==kind&&(Integer)t[1]==a&&(b<0||(Integer)t[2]==b))return true;return false;}
    static void table(){
        check(NewMarks.TABLE.length<=NewMarks.MAX,"more than "+NewMarks.MAX+" lines: take the oldest out from the bottom");
        Set<String> keys=new HashSet<String>();
        for(Object[] t:NewMarks.TABLE){int kind=(Integer)t[0],x=(Integer)t[1],b=(Integer)t[2];String k=NewMarks.key(kind,x,b);
            check(keys.add(k),"twice in the table: "+k);
            check(t[3]!=null||t[4]!=null,k+": in neither app");
            check(t[3]==null||((String)t[3]).matches("(0[1-9]|1[0-2])[0-3][0-9][a-z]{1,2}"),k+": the car's build is MMDDx");
            check(t[4]==null||((String)t[4]).matches("[0-9]+\\.[0-9]{2}"),k+": the phone's version is 2.18");
            if(kind==NewMarks.SCREEN||kind==NewMarks.PART||kind==NewMarks.LOOK)check(ClusterPicker.has(x),k+": no such screen");
            if(kind==NewMarks.LOOK){int was=PitRenderer.look(x);PitRenderer.look(x,b);check(PitRenderer.look(x)==b,k+": no such look");PitRenderer.look(x,was);}
            if(kind==NewMarks.ROW&&x<NewMarks.PHONE){boolean f=x==SettingsLayout.SOUND&&(b==SettingsLayout.SOUND_USER||b==SettingsLayout.SOUND_PEDAL);if(x==SettingsLayout.SOUND)for(SoundPane.Cell c:SoundPane.cells(SynthSet.vals,0))f|=c.row==b;for(int p=0;p<SettingsLayout.count(x);p++)f|=SettingsLayout.row(x,p)==(x==SettingsLayout.FX&&b==SettingsLayout.FX_GEAR_WORDS?SettingsLayout.FX_GEAR:b);if(x==SettingsLayout.FLOAT){float[] q=SettingsLayout.floatBox(b);f=q!=null&&SettingsLayout.floatHit((q[0]+q[2])/2,(q[1]+q[3])/2,2,2,124,64)==b;}check(f,k+": no such row in "+SettingsLayout.CATS[x]);}}
        for(int s:ClusterPicker.defaultOrder())if(s>ClusterPicker.NAMP)check(line(NewMarks.SCREEN,s,0),"screen "+s+" "+ClusterPicker.NAMES[s]+ADD);
        for(int s:PitRenderer.LOOK_SCREENS){if(s==ClusterPicker.ANALOG)continue;   // its style is any number, wrapped when drawn
            int base=-1;for(int[] l:LOOKS)if(l[0]==s)base=l[1];check(base>=0,"screen "+s+" got looks: add its count to LOOKS here");
            int was=PitRenderer.look(s),n=0;for(int v=0;v<(s==ClusterPicker.NAMP||s==ClusterPicker.CARAUDIO?8:100);v++){PitRenderer.look(s,v);if(PitRenderer.look(s)==v&&(n++)>=base)check(line(NewMarks.LOOK,s,v),"look "+v+" of "+ClusterPicker.NAMES[s]+ADD);}
            PitRenderer.look(s,was);}
        for(int[] r:ROWS)for(int p=0;p<SettingsLayout.count(r[0]);p++){int i=SettingsLayout.row(r[0],p);check(i<r[1]||line(NewMarks.ROW,r[0],r[0]==SettingsLayout.FX&&i==SettingsLayout.FX_GEAR?SettingsLayout.FX_GEAR_WORDS:i),"row "+i+" of settings "+SettingsLayout.CATS[r[0]]+ADD);}
    }
}
