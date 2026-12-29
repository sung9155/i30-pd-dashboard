package com.veloster.vehicle;

/**
 * 소리 설정 (엔진 사운드 · 효과음) the phone may set on the car (RemoteEdits), one row each: the dashboard's own key,
 * stored type and range, taken from SettingsLayout / SpeedChime / ShiftGuide so they never drift apart. Kind:
 * BOOL a switch, CHOICE an index into names, RANGE min..max in step. No Android: host-tested.
 */
public final class SoundSettings {
    private SoundSettings(){}
    public static final int BOOL=0,CHOICE=1,RANGE=2;
    public static final class Row {
        public final String key,name,unit;public final int kind,min,max,step,def;public final String[] names;
        /** A CHOICE's stored values when they are not 0..names-1 (FloatSettings: -1 자동, signal numbers); null: the index. */
        public int[] vals;
        public int at=-1;   // SynthSet.ROWS: its place
        Row(String key,String name,int kind,int min,int max,int step,int def,String[] names,String unit){
            this.key=key;this.name=name;this.kind=kind;this.min=min;this.max=max;this.step=step;this.def=def;this.names=names;this.unit=unit;}
        /** A value made valid (as the dashboard clamps what it reads). */
        public int clamp(int v){if(kind==BOOL)return v!=0?1:0;if(vals!=null)return index(v)>=0||v==SettingsLayout.SOUND_MYCAR&&SettingsLayout.TRIAL_SOUNDS&&key.equals("engine_sound_engine")?v:def;   // 내 차 녹음: the car's own, shown as — on the phone
            if(key.equals("speed_chime_kmh"))return SpeedChime.clean(v);if(key.equals(ShiftGuide.BEEP_KEY))return ShiftGuide.beepClean(v);return Math.max(min,Math.min(max,v));}
        public boolean ok(Object v){
            if(kind==BOOL)return v instanceof Boolean;
            if(!(v instanceof Integer))return false;int i=(Integer)v;if(vals!=null)return index(i)>=0;
            return key.equals("speed_chime_kmh")||key.equals(ShiftGuide.BEEP_KEY)?i==clamp(i):i>=min&&i<=max;
        }
        /** A CHOICE's i-th value and a value's place in names (-1: none). */
        public int value(int i){return vals==null?i:vals[i];}
        public int index(int v){if(vals==null)return v>=0&&v<names.length?v:-1;for(int i=0;i<vals.length;i++)if(vals[i]==v)return i;return -1;}
    }
    private static Row b(String k,String n){return new Row(k,n,BOOL,0,1,1,0,null,"");}
    private static Row c(String k,String n,String[] names){return new Row(k,n,CHOICE,0,names.length-1,1,0,names,"");}
    private static Row r(String k,String n,int min,int max,int step,int def,String unit){return new Row(k,n,RANGE,min,max,step,def,null,unit);}
    /** The 10 − / + rows of the 사운드 pane: VehicleDash.SOUND_KEYS order, SettingsLayout.SOUND_MIN..DEFAULT. */
    public static final String[] SOUND_KEYS={"engine_sound_volume","engine_sound_mix","engine_sound_pop","engine_sound_turbo","engine_sound_bov","engine_sound_lead_ms",
        "engine_sound_pop_len","engine_sound_limiter","engine_sound_crack","engine_sound_bubble"};
    static final String[] SOUND_NAMES={"소리 크기","엔진 비중","팝 빈도","터보 휘슬","블로오프","지연 보정","팝 연발 길이","리미터","변속 크랙","다운시프트 버블"};
    /** 런치 소리. The car always sends it (CarOutlet.config): how a phone knows that the car has the 사용자 기여 engines; how many
     *  is USERS (test-1227g sends none: its three). */
    public static final String LAUNCH="engine_sound_launch",USERS="engine_sound_user_engines";
    /** How many 사용자 기여 engines the car behind these values has. */
    public static int users(java.util.Map<String,?> car){Object n=car.get(USERS);return Math.min(SettingsLayout.USER_NAMES.length,n instanceof Number?((Number)n).intValue():car.containsKey(LAUNCH)?3:0);}
    public static final Row[] ENGINE,FX;
    /** 엔진: SOUND_ENGINES and 차분한 순정+ (19; 18 = 내 차 녹음 is only the car's to pick), then the 사용자 기여 ones. */
    private static Row engines(){
        int k=SettingsLayout.SOUND_ENGINES.length,u=SettingsLayout.USER_NAMES.length;if(!SettingsLayout.TRIAL_SOUNDS){k=SettingsLayout.SOUND_SYNTH;u=0;}String[] names=new String[k+1+u];int[] vals=new int[k+1+u];
        for(int i=0;i<k;i++){names[i]=SettingsLayout.SOUND_ENGINES[i];vals[i]=i;}
        names[k]=SettingsLayout.CALM_NAME;vals[k]=SettingsLayout.SOUND_CALM;
        for(int i=0;i<u;i++){names[k+1+i]=SettingsLayout.USER_NAMES[i];vals[k+1+i]=SettingsLayout.USER_FIRST+i;}
        Row r=new Row("engine_sound_engine","엔진",CHOICE,0,vals[k+u],1,0,names,"");r.vals=vals;return r;}
    /** A row the chosen engine does not use (SettingsLayout.soundUnused), by its key. */
    public static boolean unused(String key,int engine){
        for(int k=0;k<SOUND_KEYS.length;k++)if(SOUND_KEYS[k].equals(key))return SettingsLayout.soundUnused(SettingsLayout.SOUND_VOLUME+k,engine);   // the whistle and blow-off of an engine without a turbo too (the phone showed them, 12-23)
        if(key.equals(LAUNCH))return SettingsLayout.soundUnused(SettingsLayout.SOUND_LAUNCH,engine);
        return key.equals("engine_sound_exhaust")?SettingsLayout.soundUnused(SettingsLayout.SOUND_EXHAUST,engine):key.equals("engine_sound_loud")?SettingsLayout.soundUnused(SettingsLayout.SOUND_LOUD,engine):key.equals("engine_sound_hpf")&&SettingsLayout.soundUnused(SettingsLayout.SOUND_BASS,engine);}
    static{
        Row[] e=new Row[12+SOUND_KEYS.length];int n=0;
        e[n++]=b("engine_sound","엔진 사운드");e[n++]=b("float_sound","항상 (플로팅에서도)");
        e[n]=engines();n++;e[n++]=c("engine_sound_exhaust","배기",SettingsLayout.SOUND_EXHAUSTS);
        for(int k=0;k<SOUND_KEYS.length;k++)e[n++]=r(SOUND_KEYS[k],SOUND_NAMES[k],SettingsLayout.SOUND_MIN[k],SettingsLayout.SOUND_MAX[k],SettingsLayout.SOUND_STEP[k],SettingsLayout.SOUND_DEFAULT[k],k==5?"ms":"%");
        e[n]=new Row("engine_sound_hpf","저음",CHOICE,0,SettingsLayout.BASS_HZ.length-1,1,SettingsLayout.BASS_DEFAULT,SettingsLayout.BASS_NAMES,"");e[n++].vals=SettingsLayout.BASS_HZ;
        e[n++]=new Row("engine_sound_loud","음악 중 크게",BOOL,0,1,1,1,null,"");
        e[n++]=new Row("engine_sound_fast","반응 속도",BOOL,0,1,1,0,SettingsLayout.SOUND_SPEEDS,"");e[n++]=c("engine_sound_route","출력 경로",SettingsLayout.SOUND_ROUTES);
        e[n]=new Row("engine_sound_place","스피커",CHOICE,0,SettingsLayout.SOUND_PLACES.length-1,1,SettingsLayout.PLACE_AUTO,SettingsLayout.SOUND_PLACES,"");   // 자동 by default
        e[n++].vals=SettingsLayout.SOUND_PLACE_VALUES;
        e[n++]=c("engine_sound_yield","안내·통화 양보",SettingsLayout.SOUND_YIELDS);e[n++]=c("engine_sound_boost","속도 따라 키우기",SettingsLayout.SOUND_BOOSTS);e[n++]=b(LAUNCH,"런치 소리");
        ENGINE=e;
        FX=new Row[]{r("speed_chime_kmh","차임 속도",0,SpeedChime.MAX,SpeedChime.STEP,0,"km/h"),c("speed_chime_sound","차임 소리",SpeedChime.NAMES),
            r("fx_vol","효과음 음량",0,200,10,70,"%"),b("shift_beep","변속 알림음"),c("shift_beep_sound","알림음 종류",SettingsLayout.BEEP_SOUNDS),
            r("shift_beep_vol","변속 알림음 음량",0,ShiftGuide.Beep.MAX_VOL,10,70,"%"),r(ShiftGuide.BEEP_KEY,"변속 알림음 RPM",0,VehicleProfile.PETROL_DCT.shiftMax,100,0,"rpm")};
    }
    /** A setting the phone may send: 소리 or 플로팅 (FloatSettings). */
    public static Row remote(String key){Row r=row(key);if(r!=null&&(r.at>=0&&!SettingsLayout.SYNTHS||r.key.equals(LAUNCH)&&!SettingsLayout.TRIAL_SOUNDS))return null;return r!=null?r:FloatSettings.row(key);}
    public static Row row(String key){
        if(key==null)return null;for(Row x:ENGINE)if(x.key.equals(key))return x;for(Row x:FX)if(x.key.equals(key))return x;for(Row x:SynthSet.ROWS)if(x.key.equals(key))return x;return null;
    }
    /** The car's values name a sound this build does not have: a synthesizer without SettingsLayout.SYNTHS, a recording or 물리 모델 without TRIAL_SOUNDS. */
    public static boolean beyond(java.util.Map<String,Object> car){
        Object k=car.get(SynthSet.KIND.key),e=car.get("engine_sound_engine");
        if(k instanceof Number&&((Number)k).intValue()!=SynthSet.OLD)return !SynthSet.has(((Number)k).intValue());
        return e instanceof Number&&row("engine_sound_engine").index(((Number)e).intValue())<0;}
    /** A stored value as an int (Boolean: 1 / 0; missing or wrong type: the row's default). */
    public static int get(java.util.Map<String,Object> m,Row r){
        Object v=m==null?null:m.get(r.key);
        if(r.kind==BOOL)return v instanceof Boolean?((Boolean)v?1:0):r.def;
        if(r.key.equals("engine_sound_hpf")&&v instanceof Number)return ((Number)v).intValue();   // a Hz between the steps (TEST set) is what plays: shown as it is
        return v instanceof Number?r.clamp(((Number)v).intValue()):r.def;   // a choice's value, not its place (Row.index)
    }
    /** The value as the dashboard stores it. */
    public static Object box(Row r,int v){return r.kind==BOOL?(Object)Boolean.valueOf(v!=0):(Object)Integer.valueOf(r.clamp(v));}
    /** The values onto a synth, as VehicleDash.soundPrefs puts them on EngineSound (the volume returned: render() takes it). */
    public static double apply(java.util.Map<String,Object> m,EngineSynth s){
        int[] v=new int[SOUND_KEYS.length];for(int k=0;k<v.length;k++)v[k]=get(m,row(SOUND_KEYS[k]));
        s.use(EngineSynth.voice(get(m,row("engine_sound_engine")),get(m,row("engine_sound_exhaust"))));
        s.engineVol=v[1]/100.0;s.popRate=v[2]/100.0;s.turboVol=v[3]/100.0;s.bovVol=v[4]/100.0;s.lead=v[5]/1000.0;
        s.popLen=v[6]/100.0;s.limiterVol=v[7]/100.0;s.crackVol=v[8]/100.0;s.bubbleVol=v[9]/100.0;
        return v[0]/100.0;
    }
    /** The car's voice for the phone's own engine sound (재생 · 데모 엔진음, owner 12-10): its engine, exhaust and effect
     *  amounts only, nothing that silences it there. 엔진 사운드 끔 and 크기 are never read (the phone's 엔진음 button and its
     *  media volume decide); 엔진 비중 0 % (only the whistle and the blow-off left) takes the default. No car values: the default sound. */
    public static void voice(java.util.Map<String,Object> m,EngineSynth s){apply(m,s);if(s.engineVol<=0)s.engineVol=SettingsLayout.SOUND_DEFAULT[1]/100.0;}
}
