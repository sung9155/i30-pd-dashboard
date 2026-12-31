package com.veloster.vehicle;

/**
 * 엔진 사운드's two synthesizers (owner 12-23: 로드 = A, 트랙 = B, shared/native): which sound family plays
 * (engine_sound_kind; missing = 기존, so an update changes nothing), each family's engine and its sliders with the original
 * pages' ranges, steps and defaults, stored as whole numbers (SoundSettings.Row, so the phone edits the same keys). A's sliders
 * are kept per engine, B's for all its engines, 회전수 (엔진 고유) per engine in both. No Android: host-tested.
 */
public final class SynthSet {
    private SynthSet(){}
    public static final int OLD=0,A=1,B=2;
    public static final String[] KINDS={"기존","로드","트랙"};
    /** In rig.c's order (synth_a.c E, synth_b.c). */
    public static final String[] A_ENGINES={"핫해치 4기통","부등장 박서","고회전 6기통","머슬카 V8","미드십 V8","레이스카 V10","GT V12","크루저 V트윈"},
        B_ENGINES={"2.0 직렬 4기통","2.0 박서 터보","2.6 직렬 6 터보","4.0 박서 6기통","7.0 V8 크로스","4.5 V8 플랫","3.0 V10 포뮬러","6.5 V12","1.3 로터리","레이스카 6기통"};
    /** The line under an engine's name: what it is, as the pages called it (A), or how it breathes (B). */
    private static final String[] A_ABOUT={"직렬 4기통 터보","수평대향 4기통","직렬 6기통","V8 크로스플레인","V8 플랫플레인","V10 레이스카","V12","V트윈 45°"},
        B_ABOUT={"자연흡기","터보","트윈터보","자연흡기","자연흡기","자연흡기","자연흡기","자연흡기","자연흡기","직렬 6기통"};
    public static String about(int kind,int e){return kind==A?A_ABOUT[e]:kind==B?B_ABOUT[e]:"";}
    private static final String[] A_ID={"i4t","b4","i6","v8x","v8f","v10","v12","vt"},B_ID={"i4","b4t","i6t","f6","v8x","v8f","v10","v12","r2","r6"};
    /** The race car among B's (its own two sliders), and the key by which a phone knows how many of B's engines the car has
     *  (CarOutlet.config; an older car sends none: the first 9). */
    public static final int RACE=9;public static final String COUNT="engine_sound_b_engines";
    /** The pages open on the flat-plane V8. */
    static final int A_FIRST=4,B_FIRST=5;
    /** B's exhaust length in metres at 1 (배기관 길이 shows length x this). */
    private static final double[] B_SEC={1.3,1.85,1.05,1.22,1.43,1.7,.5,1.4,1.3,1.22};
    /** A's nine sliders (rig.c P_A order): key, name, hint, least, most, unit; each engine's defaults (synth_a.html E[].d). Steps of 1. */
    private static final String[] AK={"pipe","muffler","uneven","rough","pops","turbo","exhaust","intake","mech"},
        AN={"배기관 길이","머플러","헤더 길이 편차","연소 불규칙","팝 빈도","터보","배기음","흡기음","기계음"};
    private static final int[] AMIN={4,0,0,0,0,0,0,0,0},AMAX={50,100,150,200,200,150,150,200,200};
    static final int[][] ADEF={{26,50,25,100,70,80,100,60,60},{30,45,100,100,50,50,100,60,60},{24,38,25,100,50,0,100,90,60},{32,42,40,100,60,0,100,60,60},
        {18,25,25,100,70,0,100,80,60},{8,0,25,100,80,0,100,70,80},{21,28,25,100,50,0,100,80,60},{12,30,25,100,70,0,100,60,60}};
    private static final String[] BK={"exhaust","intake","mech","turbo","pipe","muffler","rough"},BN={"배기음","흡기음","기계음","터보와 기어","배기관 길이","머플러","연소 불규칙"};
    private static final int[] BMIN={0,0,0,0,60,0,0},BMAX={160,160,160,160,170,90,30},BSTEP={5,5,5,5,5,5,1},BDEF={100,100,100,100,100,35,10};
    /** B's 팝 빈도 at the page's own rate, per engine (synth_b.c POPS; the race car: none, as the owner set it): its key, range and place as A's. */
    static final int[] BPOP={35,50,50,60,60,70,80,50,100,0};
    /** The car's default instead: 200 % for all but the race car (0: set by hand without any). A stored value stays. */
    private static int carPop(int e){return e==RACE?BPOP[e]:200;}
    /** m with the page's own 팝 빈도 for every engine of B it has none for: the phone's own engine, and what a car from before carPop plays. */
    public static void pagePops(java.util.Map<String,Object> m){for(int e=0;e<POP_B.length;e++)if(!m.containsKey(POP_B[e].key))m.put(POP_B[e].key,BPOP[e]);}
    /** m with this car's own default where nothing is stored, so that any phone shows what plays. */
    public static void carPops(java.util.Map<String,Object> m){for(SoundSettings.Row r:POP_B)if(!m.containsKey(r.key))m.put(r.key,r.def);carShifts(m);}
    /** m with 변속음 for each engine that has one: how a phone knows this car has it (EnginePage). */
    public static void carShifts(java.util.Map<String,Object> m){for(SoundSettings.Row r:SHIFT_B)if(r!=null&&!m.containsKey(r.key))m.put(r.key,r.def);}
    /** m with no 변속음 where cfg does not name one: the phone's own engine, and a car from before it, never play this car's default. */
    public static void noShifts(java.util.Map<String,Object> m,java.util.Map<String,?> cfg){for(SoundSettings.Row r:SHIFT_B)if(r!=null&&!cfg.containsKey(r.key))m.put(r.key,0);}
    /** A 변속음 row, 페달 반응: only the car plays it. */
    public static boolean shift(SoundSettings.Row r){return r==PEDAL||java.util.Arrays.asList(SHIFT_B).contains(r);}
    static final int LOOP=0,GRAIN=1,PHYS=2;

    public static final SoundSettings.Row KIND=c("engine_sound_kind","소리 종류",KINDS,OLD),ENGINE_A=c("engine_sound_a","엔진",A_ENGINES,A_FIRST),ENGINE_B=c("engine_sound_b","엔진",B_ENGINES,B_FIRST);
    static final SoundSettings.Row[][] SL_A=new SoundSettings.Row[8][];
    static final SoundSettings.Row[] SL_B=new SoundSettings.Row[7],FIT_A=new SoundSettings.Row[8],FIT_B=new SoundSettings.Row[B_ENGINES.length],POP_B=new SoundSettings.Row[B_ENGINES.length],
        /** The race car's own: 0 none, 100 the most, 36 dB between. Its shift crack (engine_sound_b_r6_crack) is no setting any
         *  more: a stored or restored one is not read, the synthesizer always gets 0 (params). */
        RACE_B={r("engine_sound_b_r6_whine","기어 울음",0,100,5,65),r("engine_sound_b_r6_clack","기어 체결음",0,100,5,0)},
        /** 변속음 (owner 12-26) by engine, null = has none: 0 off, 100 the sound the owner picked. On at first for the 2.0 직렬 4기통 alone (owner 12-29, test); a stored value stays, 0 too. Another engine: a line in synth_b.c's SHIFT and its number in SHIFTS. */
        SHIFT_B=new SoundSettings.Row[B_ENGINES.length];
    static final int[] SHIFTS={0,RACE};
    static final SoundSettings.Row VIEW_A=c("engine_sound_a_view","듣는 위치",new String[]{"배기구 뒤","운전석","터널"},0),
        MODE=c("engine_sound_b_mode","합성 방식",new String[]{"루프","그래뉼러","물리"},PHYS),LOOPS=r("engine_sound_b_loops","루프 수",2,12,1,6),GRAINS=r("engine_sound_b_grain","그레인 길이",1,12,1,4),
        VIEW_B=c("engine_sound_b_view","듣는 위치",new String[]{"추격","실내","배기구","트랙 옆"},0),SPACE=c("engine_sound_b_space","공간",new String[]{"무향","서킷","터널"},1),
        /** Both families' own 저음 (owner 12-23: the old sounds' 저음 · 저음 더 · 음악 중 크게 were made for them, these play as their pages do). */
        BASS=c("engine_sound_synth_bass","저음",new String[]{"원본","조금 줄임","많이 줄임"},0);
    /** 페달 반응 (owner 12-31, off at first): brighter with the pedal, a low murmur after a lift, a quicker pedal. One for both synthesizers and 차분한 순정+
     *  (PedalTone); no other engine has it. PEDAL_BY: how much of what the owner picked (rig.c P_PEDAL), 보통 = all of it. */
    static final SoundSettings.Row PEDAL=c("engine_sound_pedal","페달 반응",new String[]{"끔","약하게","보통","강하게"},0);
    static final double[] PEDAL_BY={0,.5,1,1.5};
    /** The engine that plays (kind, and 기존's number) has 페달 반응. */
    static boolean pedal(int kind,int old){return kind!=OLD||old==SettingsLayout.SOUND_CALM;}
    /** BASS: what is cut under this many Hz, 0 = nothing. */
    static final int[] BASS_HZ={0,60,150};
    /** Every setting here; Row.at is its place. */
    public static final SoundSettings.Row[] ROWS;
    static{
        java.util.List<SoundSettings.Row> l=new java.util.ArrayList<SoundSettings.Row>();l.add(KIND);l.add(ENGINE_A);l.add(ENGINE_B);l.add(VIEW_A);
        String[] fit={"내 차","엔진 고유"};
        for(int e=0;e<8;e++){SL_A[e]=new SoundSettings.Row[9];for(int k=0;k<9;k++)l.add(SL_A[e][k]=r("engine_sound_a_"+A_ID[e]+"_"+AK[k],AN[k],AMIN[k],AMAX[k],1,ADEF[e][k]));
            l.add(FIT_A[e]=c("engine_sound_a_"+A_ID[e]+"_fit","회전수",fit,e==5?1:0));}   // V10: idles at 3800 of its own, the car's 750 would be a stutter
        for(int k=0;k<7;k++)l.add(SL_B[k]=r("engine_sound_b_"+BK[k],BN[k],BMIN[k],BMAX[k],BSTEP[k],BDEF[k]));
        l.add(MODE);l.add(LOOPS);l.add(GRAINS);l.add(VIEW_B);l.add(SPACE);
        for(int e=0;e<9;e++)l.add(FIT_B[e]=c("engine_sound_b_"+B_ID[e]+"_fit","회전수",fit,e==6?1:0));
        l.add(BASS);
        for(int e=0;e<9;e++)l.add(POP_B[e]=r("engine_sound_b_"+B_ID[e]+"_"+AK[4],AN[4],AMIN[4],AMAX[4],1,carPop(e)));
        l.add(FIT_B[RACE]=c("engine_sound_b_r6_fit","회전수",fit,0));l.add(POP_B[RACE]=r("engine_sound_b_r6_pops",AN[4],AMIN[4],AMAX[4],1,carPop(RACE)));for(SoundSettings.Row q:RACE_B)l.add(q);
        for(int e:SHIFTS)l.add(SHIFT_B[e]=r("engine_sound_b_"+B_ID[e]+"_shift","변속음",0,100,5,e==0?100:0));   // at the end: the places before stay
        l.add(PEDAL);
        ROWS=l.toArray(new SoundSettings.Row[0]);for(int i=0;i<ROWS.length;i++)ROWS[i].at=i;
    }
    private static SoundSettings.Row c(String k,String n,String[] names,int def){return new SoundSettings.Row(k,n,SoundSettings.CHOICE,0,names.length-1,1,def,names,"");}
    private static SoundSettings.Row r(String k,String n,int min,int max,int step,int def){return new SoundSettings.Row(k,n,SoundSettings.RANGE,min,max,step,def,null,"%");}

    /** This build has the family. */
    static boolean has(int kind){return kind==OLD||SettingsLayout.SYNTHS&&(kind==A||SettingsLayout.TRACK);}
    /** The values by Row.at, from stored ones (missing or of another type: the default; out of range: the nearest). */
    public static int[] read(java.util.Map<String,?> m){
        int[] v=new int[ROWS.length];for(int i=0;i<v.length;i++){Object o=m==null?null:m.get(ROWS[i].key);v[i]=o instanceof Integer?ROWS[i].clamp((Integer)o):ROWS[i].def;}
        if(!has(v[KIND.at]))v[KIND.at]=OLD;return v;}   // 정식: whatever a test build saved
    /** This process's values: read by VehicleDash (soundLoad, soundPrefs), changed by its settings. */
    public static volatile int[] vals=read(null);
    /** 소리 조절's 자주 쓰는 것 for v: the listening place, then the sliders heard at once. Both screens (SoundPane, the phone's
     *  EnginePage) read these two lists. 기존: none (its rows are SettingsLayout's). */
    public static SoundSettings.Row[] main(int[] v){
        int k=v[KIND.at];if(k==OLD)return new SoundSettings.Row[0];SoundSettings.Row[] s=k==A?SL_A[v[ENGINE_A.at]]:SL_B;
        SoundSettings.Row[] l=k==A?new SoundSettings.Row[]{VIEW_A,s[6],s[7],s[8],s[5],s[4],s[1]}:new SoundSettings.Row[]{VIEW_B,s[0],s[1],s[2],s[3],POP_B[v[ENGINE_B.at]],s[5]};
        if(k==B&&v[ENGINE_B.at]==RACE){l=java.util.Arrays.copyOf(l,8);l[7]=RACE_B[0];}
        if(k==B&&SHIFT_B[v[ENGINE_B.at]]!=null){l=java.util.Arrays.copyOf(l,l.length+1);l[l.length-1]=SHIFT_B[v[ENGINE_B.at]];}return l;}
    /** 세부: the rest; of 루프 수 · 그레인 길이 · 연소 불규칙 only the one the 합성 방식 uses, as on the page. */
    public static SoundSettings.Row[] fine(int[] v){
        int k=v[KIND.at],m=v[MODE.at];if(k==OLD)return new SoundSettings.Row[0];
        if(k==A){int e=v[ENGINE_A.at];SoundSettings.Row[] s=SL_A[e];return new SoundSettings.Row[]{FIT_A[e],BASS,s[0],s[2],s[3]};}
        SoundSettings.Row[] l={SPACE,MODE,FIT_B[v[ENGINE_B.at]],BASS,SL_B[4],m==LOOP?LOOPS:m==GRAIN?GRAINS:SL_B[6]};
        if(v[ENGINE_B.at]==RACE){l=java.util.Arrays.copyOf(l,7);l[6]=RACE_B[1];}return l;
    }
    /** What 기본값으로 puts back: A = this engine's sliders and 회전수 (the listening place is for all engines), B = all but its engine (what is per engine: this one's), both 저음. */
    public static SoundSettings.Row[] resets(int[] v){
        java.util.List<SoundSettings.Row> l=new java.util.ArrayList<SoundSettings.Row>();
        if(v[KIND.at]==A){for(SoundSettings.Row r:SL_A[v[ENGINE_A.at]])l.add(r);l.add(FIT_A[v[ENGINE_A.at]]);}
        else if(v[KIND.at]==B){for(SoundSettings.Row r:SL_B)l.add(r);for(SoundSettings.Row r:new SoundSettings.Row[]{MODE,LOOPS,GRAINS,VIEW_B,SPACE,FIT_B[v[ENGINE_B.at]],POP_B[v[ENGINE_B.at]]})l.add(r);if(v[ENGINE_B.at]==RACE)for(SoundSettings.Row r:RACE_B)l.add(r);if(SHIFT_B[v[ENGINE_B.at]]!=null)l.add(SHIFT_B[v[ENGINE_B.at]]);}
        if(v[KIND.at]!=OLD)l.add(BASS);return l.toArray(new SoundSettings.Row[0]);
    }
    public static SoundSettings.Row engine(int kind){return kind==A?ENGINE_A:kind==B?ENGINE_B:null;}
    /** An 엔진 사운드 key only the old sounds use (their engine, exhaust, effect amounts and tone): not shown for a synthesizer. */
    public static boolean oldOnly(String key){
        for(int k=0;k<SoundSettings.SOUND_KEYS.length;k++)if(SoundSettings.SOUND_KEYS[k].equals(key))return !key.equals("engine_sound_volume")&&!key.equals("engine_sound_lead_ms");
        return key.equals("engine_sound_engine")||key.equals("engine_sound_exhaust")||key.equals("engine_sound_hpf")||key.equals("engine_sound_loud")||key.equals(SoundSettings.LAUNCH);}
    /** A RANGE row's value as its page writes it (v: all values, for B's length in metres). */
    public static String text(SoundSettings.Row r,int x,int[] v){
        if(r.kind==SoundSettings.CHOICE)return r.names[r.clamp(x)];
        if(r.key.endsWith("_pipe"))return r.key.startsWith("engine_sound_b")?String.format(java.util.Locale.US,"%.2f m",B_SEC[v[ENGINE_B.at]]*x/100):String.format(java.util.Locale.US,"%.1f m",x/10.0);
        if(r==SL_B[5])return x<5?"직관":Math.round(x/.9)+" %";
        if(r==SL_B[6])return x==0?"없음":String.format(java.util.Locale.US,"%.1f배",x/10.0);
        if(r==LOOPS)return x+"개";if(r==GRAINS)return x+"사이클";
        return x+" %";
    }
    /** text() with its words in the display language. */
    public static String shownText(SoundSettings.Row r,int x,int[] v){String s=text(r,x,v);for(String u:new String[]{"사이클","배","개"})if(s.endsWith(u))return s.substring(0,s.length()-u.length())+com.veloster.i18n.UiText.t(u);return com.veloster.i18n.UiText.t(s);}
    /** x moved by one step (z 1 −, 2 +). */
    public static int step(SoundSettings.Row r,int x,int z){return Math.max(r.min,Math.min(r.max,x+(z==1?-r.step:r.step)));}
    /** The value at part f (0..1) of the slider, on a step. */
    public static int at(SoundSettings.Row r,float f){return Math.max(r.min,Math.min(r.max,r.min+Math.round(f*(r.max-r.min)/r.step)*r.step));}

    /** rig.c's parameter array (synth.h P_*). */
    static final int P_N=21;
    static double[] params(int[] v){
        double[] p=new double[P_N];int k=v[KIND.at];p[0]=k==B?1:0;p[20]=PEDAL_BY[v[PEDAL.at]];
        if(k==B){int e=v[ENGINE_B.at];p[1]=e;p[2]=v[FIT_B[e].at];p[3]=v[VIEW_B.at];for(int i=0;i<4;i++)p[4+i]=v[SL_B[i].at]/100.0;
            p[8]=v[SL_B[4].at]/100.0;p[9]=v[SL_B[5].at]/100.0;p[10]=v[SL_B[6].at]/10.0;p[11]=v[MODE.at];p[12]=v[LOOPS.at];p[13]=v[GRAINS.at];p[14]=v[SPACE.at];p[15]=v[POP_B[e].at]/100.0;p[16]=0;for(int i=0;i<2;i++)p[17+i]=v[RACE_B[i].at]/100.0;if(SHIFT_B[e]!=null)p[19]=v[SHIFT_B[e].at]/100.0;}   // 16: P_CRACK
        else{int e=v[ENGINE_A.at];p[1]=e;p[2]=v[FIT_A[e].at];p[3]=v[VIEW_A.at];p[4]=v[SL_A[e][0].at]/10.0;for(int i=1;i<9;i++)p[4+i]=v[SL_A[e][i].at]/100.0;}
        return p;
    }
}
