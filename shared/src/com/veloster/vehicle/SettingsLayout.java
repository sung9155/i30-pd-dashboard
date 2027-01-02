package com.veloster.vehicle;

/**
 * Settings (the gear): categories down the left, the chosen category's choices on the right. PitRenderer draws it and
 * VehicleDash hit-tests it; a choice applies at once. No Android: host-tested.
 */
public final class SettingsLayout {
    /** Category order = the column top to bottom, in groups (a GROUP_GAP before each of GROUP_STARTS): 화면 · 화면 옵션 · 플로팅 |
     *  테마 · 차 · 번호판 · 언어 · 글꼴 | RPM · 엔진 사운드 · 알림음 | 내비 · 진단 | 완료. The constants keep their old names
     *  (MODE = 화면 옵션, PAINT = 차 · 번호판, FX = 알림음; 12-10 owner, car_settings_audit 4장: names and rows regrouped, the tabs and saved keys the same). */
    public static final int SCREENS=0,MODE=1,FLOAT=2,THEME=3,PAINT=4,LANG=5,FONT=6,RPM=7,SOUND=8,FX=9,NAVI=10,DIAG=11,DONE=12;
    public static final int[] GROUP_STARTS={THEME,RPM,NAVI,DONE};
    /** 내비 pane rows: the patch state (and the install's progress), 설치, 원래대로, then the two overlays and their opacity.
     *  길안내 띠 went to 화면 옵션 → 상단 바 (MODE_TBT, owner 12-14). */
    public static final int NAVI_STATE=0,NAVI_INSTALL=1,NAVI_REMOVE=2,NAVI_OSD=3,NAVI_HUD=4,NAVI_MINI=5,NAVI_SAFETY=6,NAVI_ALPHA=7,NAVI_MAP=8;   // NAVI_MAP: 지도 자주 그리기 (MAP_PACE)
    /** 내비 패치 states, NaviPatchStatus order: no navigation, not installed, installed, older, another update. */
    public static final String[] NAVI_PATCH_STATES={"순정 내비 없음","설치 안 됨","설치됨","패치됨 · 새 버전 있음","다른 업데이트","순정 내비 변경됨"};
    /** 내비 → 투명도 (the alerts and the turn card), opaque first: they are safety notices. Alpha per name. */
    public static final String[] NAVI_ALPHA_NAMES={"불투명","진하게","보통","연하게"};
    public static final int[] NAVI_ALPHAS={255,217,178,128};
    /** 플로팅 pane (its own layout, see the float* methods below): a preview of the window top left (a tap on a cell
     *  opens that cell's chooser), the on switch, 내 앱 button hiding and the chosen cell top right, then one row of
     *  buttons each for the shape, cell count and size, corners and colours. Every button sets its value directly. */
    public static final int FLOAT_STYLE=0,FLOAT_COUNT=1,FLOAT_SIZE=2,FLOAT_HIDE=3,FLOAT_CELL=4;
    /** Not a category: the screen chooser a mode row opens (every screen, then 원래 화면), under a title line. */
    public static final int PICK=DONE+1;
    /** Not a category: 진단's 개발자 항목 pane (the DEV_* rows). */
    public static final int DEV=PICK+1;
    /** Not a category: the sound grid sheet (12-10) over 알림음 / 엔진 사운드, for spick's list; its last tile is 완료. */
    public static final int SPICK=DEV+1;
    /** Not a category: 진단's 연결 상태 pane (owner 12-19, the '—' 이유 out of the header): ◀ 진단, 지금, then WhyLog's lines
     *  newest first (기록 없음 when none). */
    public static final int LINK=SPICK+1;
    public static final int LINK_BACK=0,LINK_NOW=1,LINK_LOG=2;
    /** The list the sheet shows (-1 none): 알림음 종류, 1·2·3단 아래 맞춤 소리 (끔 first), 차임 소리, 엔진. Set by VehicleDash. */
    public static final int SPK_BEEP=0,SPK_DOWN1=1,SPK_CHIME=4,SPK_SCOPE=5,SPK_CRUISE=6,SPK_LANE=7,SPK_GEAR=8;   // 크루즈 · 차로's three marks; 차로 보조 해제음: 끔, its sounds, then 음량 − and +; 기어 음성: GEAR_LANGS, then 수동 단수 읽기
    /** The 음량 − and + tiles of SPK_LANE. */
    public static final int LANE_QUIETER=LaneOff.NAMES.length+1,LANE_LOUDER=LANE_QUIETER+1,LANE_BESIDE=LANE_LOUDER+1;   // LANE_BESIDE: 음악 유지 (LaneOff.beside)
    public static volatile int spick=-1;
    /** Sounds in list t, without 완료. */
    public static int spickCount(int t){return t==SPK_BEEP?BEEP_SOUNDS.length:t>=SPK_DOWN1&&t<SPK_DOWN1+3?BEEP_SOUNDS.length+1:t==SPK_CHIME?SpeedChime.NAMES.length:t==SPK_SCOPE?DOWN_SCOPES.length:t==SPK_CRUISE?CRUISE_MARKS.length:t==SPK_LANE?LANE_BESIDE+1:t==SPK_GEAR?GEAR_LANGS.length+1:0;}
    public static final String[] GEAR_LANGS={"끔","한국어","영어"};
    /** RPM pane rows (the numbers, 12-10): 변속 목표, 변속 알림음 RPM (ShiftGuide.beepRpm) and 레드라인 with − and + (stepZone 1 and 2, [기본값] 0), 냉간 한계
     *  (ColdRpm) on / off and its limit with − and +, then (POWER_ON) 레이스 파워 밴드 and RPM 바 토크 음영 from 주행 모드. */
    public static final int RPM_SHIFT=0,RPM_RED=1,RPM_COLD=2,RPM_COLD_RPM=3,RPM_POWER=SettingsLayout.POWER_ON?4:-1,RPM_BARS=SettingsLayout.POWER_ON?5:-1;
    /** 휠 다이노 (12-11): the car's mass and the 보정 knob, − / + rows after the power rows. */
    public static final int RPM_DYNO_MASS=SettingsLayout.POWER_ON?6:-1,RPM_DYNO_K=SettingsLayout.POWER_ON?7:-1;   // qualified: POWER_ON is declared below
    /** 변속 알림음 RPM (12-28): numbered last (a row's number never changes, NewMarks), shown second, under 변속 목표 (row). */
    public static final int RPM_BEEP=SettingsLayout.POWER_ON?8:4;
    /** 알림음 pane rows (FX, 12-10: the shift beep rows from RPM, then the chime and the effects): FX_BEEP the optional shift
     *  beep (ShiftBeep) 끔 → 계기판 → 항상, FX_BEEP_SOUND its sound, FX_BEEP_VOL the beep volume in percent (the downshift
     *  sounds too), FX_DOWN_SCOPE cycles DOWN_SCOPES (the screens with the downshift sounds and the shift beep held while the
     *  clutch is in), FX_DOWN1..+2 the sound for a blip matched one, two or three gears down (끔 or BEEP_SOUNDS). */
    public static final int FX_BEEP=0,FX_BEEP_SOUND=1,FX_BEEP_VOL=2,FX_DOWN_SCOPE=3,FX_DOWN1=4,FX_CHIME=7,FX_CHIME_SOUND=8,FX_COIN=9,FX_CLICK=10,FX_DRAG=11,FX_VOL=12,FX_DPF=13,FX_TAPE=14,FX_GEAR=15,FX_GEAR_WORDS=16;   // FX_DRAG: 드래그 출발음 (upstream 7839d225); FX_GEAR_WORDS: FX_GEAR's cell in NewMarks since it says words
    /** FX_DPF (DPF 재생 알림, DpfChime) sits under the 차임 rows on a diesel only: set from the engine's profile (VehicleDash.engineMain). */
    public static volatile boolean diesel;
    /** 변속 알림음's third step, 항상 (pref float_beep): the beep and the downshift sounds also while only the floating
     *  window is up (CarEngine's tick, VehicleDash.engineTick). Set with the beep on; the row steps 끔 -> 계기판 -> 항상 -> 끔. */
    static volatile boolean floatBeep;
    /** 엔진 사운드 = 항상: it goes on while the floating window is up (the dashboard away), not only on the dashboard. */
    static volatile boolean floatSound;
    public static final String[] DOWN_SCOPES={"람다 · RPM","람다 · RPM · 레이스 · F1 · 퍼포먼스","모든 화면"};
    /** The same in the pane's cell, between ‹ and ›: the list its name opens says which five. */
    public static final String[] DOWN_SCOPES_SHORT={"람다 · RPM","변속 화면 5개","모든 화면"};
    /** Whether screen (ClusterPicker index) is in downshift-sound scope s: 람다 and RPM (its dial shows the downshift targets) always, the rev-match screens (F1,
     *  퍼포먼스, 레이스: their rpm turns green on a match too) from 1, every screen at 2. */
    public static boolean downScreen(int s,int screen){
        return s>=2||screen==ClusterPicker.MANUAL||screen==ClusterPicker.TACHO||s==1&&screen>=ClusterPicker.F1&&screen<=ClusterPicker.F1+2;
    }
    /** Shift beep sounds, in ShiftBeep.SOUNDS order. */
    public static final String[] BEEP_SOUNDS={"삐빅","삑","상승 3음","레이스 버저","틱틱",
        "삐빅 · 3번","삐빅 · 4번 빠르게","연타 · 5번","삐빅 · 낮게","삐빅 · 높게","두 번 · 길고 짧게","상승 2음","하강 2음","하강 3음","빠른 상승 4음","5도 위로","옥타브 위로","맑은 차임","두 음 차임","낮은 차임","유리 톡","디지털 3틱","짧은 펄스 · 낮게","긴 비프","낮은 톤"};
    /** Default downshift sounds, one/two/three gears down: the count tells the gear (2, 3, 4 beeps). */
    public static final int[] DOWN_DEFAULT={0,5,6};
    /** Sound pane rows: the virtual engine sound switch, its output route (cycles), and its volume with − and +. */
    /** Virtual engine sound (off 2026-11-04, back 2026-11-05 at the user's word). false: the 사운드 pane shows one dimmed
     *  line and the sound never starts, whatever was saved. ponytail: a flag, not a removal. */
    public static final boolean ENGINE_SOUND=true;
    /** The sounds and sound menus still on trial (owner 12-24): beta true, main false until they are released. false hides, in
     *  both apps, the recordings and their pack, 물리 모델 and 폰 엔진음; scripts/build.py then leaves their
     *  files out. What is saved stays as it is (another key is never written), and plays as a sound that is there: soundKind(), engine().
     *  Not final: the tests set the way they check, on both branches (TrialSoundsTest: false). Set before any other class here loads. */
    public static boolean TRIAL_SOUNDS=true;
    /** The two synthesizers (로드 · 트랙), apart from TRIAL_SOUNDS since v1.40.0. false: 정식 as v1.39.0 was, one family of engines, no
     *  chips, a saved 로드 · 트랙 plays as the old engine, and build.py leaves their .so out. Not final, for the tests. */
    public static boolean SYNTHS=true;
    /** 트랙 alone: false leaves 로드 · 기존, and a saved 트랙 plays as the old engine (TrialSoundsTest). */
    public static boolean TRACK=true;
    public static final int SOUND_ON=0,SOUND_ROUTE=1,SOUND_ENGINE=2,SOUND_EXHAUST=3,SOUND_VOLUME=4,SOUND_MIX=5,SOUND_POP=6,SOUND_TURBO=7,SOUND_BOV=8,SOUND_LEAD=9,
        SOUND_POP_LEN=10,SOUND_LIMITER=11,SOUND_CRACK=12,SOUND_BUBBLE=13,SOUND_FAST=14,SOUND_YIELD=15,SOUND_BOOST=16,SOUND_REV=17,SOUND_PLACE=18,SOUND_BASS=19,SOUND_LOUD=20;
    /** The last − / + row: SOUND_VOLUME..SOUND_STEP_LAST. The 시험 rows (2026-12-03, owner: "try them, off by default"):
     *  팝 연발 길이 (the overrun pop window, 100 % = as before), 리미터 · 변속 크랙 · 다운시프트 버블 (0 % = off), and the
     *  REV row, held down to hear the engine sound revving while parked (RevPreview). */
    public static final int SOUND_STEP_LAST=SOUND_BUBBLE;
    /** The number of the old 세부 chip (a tab of SoundPane since 12-25): kept, the ones after it count from it. */
    public static final int SOUND_ADV=SOUND_LOUD+1;
    /** 소리 종류 (owner 12-23): 기존 소리 or one of the two synthesizers (SynthSet); 엔진 and the rows under it are the chosen one's
     *  only. A synthesizer's rows are SOUND_SYN + SynthSet.Row.at (synth()), 기본값으로 puts them back. */
    public static final int SOUND_KIND=SOUND_ADV+1,SOUND_RESET=SOUND_ADV+2,SOUND_LAUNCH=SOUND_ADV+3,SOUND_USER=SOUND_ADV+4,SOUND_PEDAL=SOUND_ADV+5,SOUND_SYN=100;   // SOUND_LAUNCH: 런치 소리, the 사용자 기여 engines' only; SOUND_USER: no row, NewMarks' number for engines added to them; SOUND_PEDAL: the same for 페달 반응 (its row is SynthSet.PEDAL)
    public static int soundKind(){return SynthSet.vals[SynthSet.KIND.at];}
    /** The synthesizer setting row i shows, or null. */
    public static SoundSettings.Row synth(int cat,int i){return cat==SOUND&&i>=SOUND_SYN&&i-SOUND_SYN<SynthSet.ROWS.length?SynthSet.ROWS[i-SOUND_SYN]:null;}
    private static int[] synVals,synRows;private static int synMain;
    /** 저음 (owner 12-22 "너무 붕붕거려"): the steps in one place, each the Hz SourceTone cuts below (engine_sound_hpf, the same key
     *  the A/B by TEST set used, so a car with 90 saved, the owner's pick, shows +4). BASS_DEFAULT is the sound as it was. Picked for even steps of
     *  the part under 150 Hz: 2..6 dB each at 650..1000 rpm (SourceToneTest). Any other saved Hz plays as it is and shows as Hz. */
    public static final int[] BASS_HZ={225,200,175,150,135,120,105,90,75,60,30};
    public static final String[] BASS_NAMES={"-3","-2","-1","0","+1","+2","+3","+4","+5","+6","+7"};
    public static final int BASS_DEFAULT=150;
    /** The step nearest to a saved Hz (its place on the bar). */
    public static int bassIndex(int hz){int b=0;for(int k=1;k<BASS_HZ.length;k++)if(Math.abs(BASS_HZ[k]-hz)<Math.abs(BASS_HZ[b]-hz))b=k;return b;}
    public static String bassName(int hz){for(int k=0;k<BASS_HZ.length;k++)if(BASS_HZ[k]==hz)return BASS_NAMES[k];return hz+" Hz";}
    /** 저음 after a tap in zone z (1 −, 2 +, 0 default): the next step under or over it, also from a Hz between two. */
    public static int bassStep(int hz,int z){
        if(z==0)return BASS_DEFAULT;int n=BASS_HZ.length;
        if(z==2){for(int k=0;k<n;k++)if(BASS_HZ[k]<hz)return BASS_HZ[k];return hz;}
        for(int k=n-1;k>=0;k--)if(BASS_HZ[k]>hz)return BASS_HZ[k];return hz;
    }
    /** The row at position p of pane cat: 화면 옵션, 알림음 and 내비 map (Grid), the rest are their positions (엔진 사운드 has its own layout, SoundPane). */
    public static int row(int cat,int p){Grid g=grid(cat);return g==null?cat==RPM&&p>0?p==1?RPM_BEEP:p-1:p:p>=0&&p<g.id.length?g.id[p]:-1;}
    /** 안내·통화 양보 (SoundYield.OFF, DUCK, STOP) and 속도 따라 키우기 (SoundYield.speedBoost levels 0..3). */
    public static final String[] SOUND_YIELDS={"끔","줄이기","멈추기"},SOUND_BOOSTS={"끔","약","중","강"},SOUND_SPEEDS={"보통","빠름"};   // 약 · 중 · 강: +3 · +6 · +9 dB
    /** 효과음 volume in percent (0..200, − / + on FX_VOL): coin, cassette click, drag start tones and speed chime; the shift and downshift beeps keep FX_BEEP_VOL. */
    public static final int FX_VOL_DEFAULT=70,BEEP_VOL_DEFAULT=70;
    public static volatile int fxVol=FX_VOL_DEFAULT;
    /** Rows SOUND_VOLUME..SOUND_LEAD have − and + (screenZone 1 and 2); the rest of the row puts the default back.
     *  SOUND_MIX (엔진음): the engine against the turbo whistle and blow-off, 0 % leaves only those two. */
    public static final int[] SOUND_MIN={10,0,0,0,0,0,30,0,0,0},SOUND_MAX={200,100,200,200,200,150,300,200,200,200},SOUND_STEP={10,10,10,10,10,10,10,10,10,10},SOUND_DEFAULT={70,100,100,100,100,80,100,0,0,0};
    /** EngineSynth.ENGINES and EXHAUSTS names, in their order. */
    public static final String[] SOUND_ENGINES={"1.6 터보 4기통","직렬 6기통 터보","V6 트윈터보","V8 크로스플레인","V8 플랫플레인",
        "2.0 터보 핫해치","고회전 캠 전환","수평대향 터보","랠리 안티랙","경량 자연흡기","디젤 터보",
        "녹음 GT FUSION V8","녹음 V8","녹음 Honda V6","녹음 BAC Mono","녹음 Ferrari 458","녹음 BMW M1",   // 녹음: RecordedEngine.NAMES (NEMESIS, the phone brings the pack)
        "물리 모델 4기통"};   // SOUND_LOOPS: LoopEngine, its pack in the APK
    /** The synth's engines (EngineSynth.engines()) come first; the NEMESIS recordings after them. */
    public static final int SOUND_SYNTH=11;
    /** The engine played by LoopEngine (2026-12-20): after the recordings, as indexes are saved. */
    public static final int SOUND_LOOPS=17;
    /** Engines with a turbo (whistle and blow-off rows apply), per SOUND_ENGINES. */
    public static final boolean[] SOUND_HAS_TURBO={true,true,true,false,false,true,false,true,true,false,true,false,false,false,false,false,false,true};
    /** 4기통 터보 · 내 차 녹음 (item 393, owner 12-22): LoopEngine with a pack made on the PC from the owner's own recording,
     *  read from the head unit's storage (EngineSound.MYCAR_DIR). The recording and the pack are never in the repo, the APK
     *  or a release ("녹음은 하되 공개는 안 함"), so this engine is not in SOUND_ENGINES (the phone's list, SoundSettings):
     *  the car's sheet shows it after them only while that pack is there (soundMyCar). Without it, everything is as before. */
    public static final int SOUND_MYCAR=18;
    public static final String MYCAR_NAME="내 차 녹음";
    public static volatile boolean soundMyCar;
    /** 차분한 순정+ (ExhaustEngine, owner 12-22): after 내 차 녹음's 18, which is kept for it, as indexes are saved. */
    public static final int SOUND_CALM=19;
    public static final String CALM_NAME="차분한 순정+";
    /** 사용자 기여 (owner 2026-12-27, a user's own sounds as received; UserSynth): engines USER_FIRST.., on trial. Not in SOUND_ENGINES nor in
     *  engines(): the car lists them under a chip of their own (SoundPane.USER). */
    public static final int USER_FIRST=EngineSynth.USER,USER_V6=USER_FIRST+4;
    public static final String[] USER_NAMES={"2.0 터보 · 기어 울음","1.6 랠리 터보 · 촘촘한 팝","V8 트윈터보 · 감속 팝","2.0 자연흡기 · 이른 캠 전환","V6 트윈터보 · 굵은 저음"},USER_NOTES={"변속 때 점화컷","변속 · 감속 팝","단 내릴 때 블립","3100 rpm에서 음색 바뀜","가속할 때 두꺼워짐"};
    public static boolean user(int engine){return TRIAL_SOUNDS&&engine>=USER_FIRST&&engine<USER_FIRST+USER_NAMES.length;}
    /** The car's engine sheet: SOUND_ENGINES, 내 차 녹음 when its pack is there, 차분한 순정+. A tile's engine and an engine's tile. */
    public static int engines(){return (TRIAL_SOUNDS?SOUND_ENGINES.length+(soundMyCar?1:0):SOUND_SYNTH)+1;}
    public static int engineAt(int tile){return tile>=engines()-1?SOUND_CALM:tile;}
    public static String engineName(int i){return user(i)?USER_NAMES[i-USER_FIRST]:i==SOUND_CALM?CALM_NAME:i==SOUND_MYCAR?MYCAR_NAME:SOUND_ENGINES[i];}
    public static boolean hasTurbo(int i){return i!=SOUND_CALM&&(user(i)?i==USER_FIRST||i==USER_FIRST+2:i==SOUND_MYCAR||SOUND_HAS_TURBO[i]);}
    /** Which of the synth's rows the k-th 사용자 기여 engine follows, as it was made (UserSynth): the 1.6 and the V6 only 크기 and 엔진 비중. */
    private static boolean userUses(int row,int k){switch(row){
        case SOUND_EXHAUST:case SOUND_BASS:case SOUND_LOUD:return false;
        case SOUND_POP:case SOUND_POP_LEN:case SOUND_LEAD:return k!=1&&k!=4;
        case SOUND_TURBO:case SOUND_BOV:return k==0||k==2;
        case SOUND_LIMITER:case SOUND_CRACK:case SOUND_BUBBLE:return k==3;
        case SOUND_LAUNCH:return k<2;default:return true;}}
    /** Rows an old engine does not use. 차분한 순정+: its exhaust and bass are in the sound, and it has no whistle, blow-off, pops,
     *  limiter or added shift effects. A 녹음 (RecordedEngine.render) follows rpm, pedal and volume only: those, and 지연 보정
     *  (owner 12-23). A 사용자 기여 engine has its own exhaust, bass and loudness, and each its own few settings (userUses); only two of them a 런치 소리. An engine without a turbo: the whistle and the blow-off. Their saved values stay for the other engines. */
    public static boolean soundUnused(int row,int engine){
        boolean calm=engine==SOUND_CALM,rec=engine>=SOUND_SYNTH&&engine<SOUND_LOOPS;
        return (calm||rec)&&(row==SOUND_EXHAUST||row>=SOUND_MIX&&row<=SOUND_BOV||row>=SOUND_POP_LEN&&row<=SOUND_BUBBLE)
            ||row==SOUND_LAUNCH&&!user(engine)||user(engine)&&!userUses(row,engine-USER_FIRST)
            ||calm&&row==SOUND_BASS||rec&&row==SOUND_LEAD||(row==SOUND_TURBO||row==SOUND_BOV)&&!hasTurbo(engine);}
    /** A saved engine_sound_engine as played and shown: 0..17 as before (out of range wraps as it always did), 18 only with its pack, 19, 20.. 사용자 기여. */
    public static int engine(int saved){if(!TRIAL_SOUNDS)return saved>=0&&saved<SOUND_SYNTH||saved==SOUND_CALM?saved:0;return user(saved)||saved>=0&&saved<SOUND_ENGINES.length||saved==SOUND_MYCAR&&soundMyCar||saved==SOUND_CALM?saved:Math.max(0,Math.min(SOUND_ENGINES.length-1,saved%SOUND_ENGINES.length));}
    public static final String[] SOUND_EXHAUSTS={"순정","스포츠","중통 제거","풀 배기"};
    /** A − / + row's value after a tap in zone z (1 −, 2 +, 0 default). */
    public static int soundStep(int row,int value,int z){
        int k=row-SOUND_VOLUME;
        return z==1?Math.max(SOUND_MIN[k],value-SOUND_STEP[k]):z==2?Math.min(SOUND_MAX[k],value+SOUND_STEP[k]):SOUND_DEFAULT[k];
    }
    /** Output routes the 출력 경로 row cycles through, in EngineSound's route order. */
    /** Checked in the car 2026-11-03: only the alarm channel sounds (front speakers, no bass); the others stay silent on
     *  this firmware and are kept for other head units. */
    /** 2026-12-20: 기본 follows 소리 위치 (앞 = the alarm channel, 전체 · 뒤 = our own channel, EngineSound.MIX); the 음악과 섞기
     *  route (4) went into it, a saved 4 reads as 기본 (route()). */
    public static final String[] SOUND_ROUTES={"기본","내비 효과음 · 차에서 무음","미디어 소스 · 차에서 무음","안드로이드 기본 · 차에서 무음"};
    /** A saved 출력 경로 as a SOUND_ROUTES index (the old 음악과 섞기, 4: 기본). */
    public static int route(int saved){return saved>=0&&saved<SOUND_ROUTES.length?saved:0;}
    /** 소리 위치: 자동 (소스 따라, default) · 앞, stored as EngineSound.PLACE_* (SOUND_PLACE_VALUES). 전체 · 뒤 (1 · 2) were silent
     *  or front only in the car (12-21): no longer offered, a saved one reads as 자동. */
    public static final String[] SOUND_PLACES={"자동","앞"};
    public static final int PLACE_FRONT=0,PLACE_AUTO=3;   // = EngineSound.PLACE_* (kept here: the tests build this without EngineSound)
    public static final int[] SOUND_PLACE_VALUES={PLACE_AUTO,PLACE_FRONT};
    public static int place(int saved){return saved==PLACE_FRONT?PLACE_FRONT:PLACE_AUTO;}
    /** The menu segment of a place. */
    public static int placeIndex(int place){return place==PLACE_FRONT?1:0;}
    /** Mode pane rows: the two switches, then one row per ClusterPicker.MODES. */
    /** 내비 칸(OSD·HUD·패치)과 길안내(띠·칩): test 전용, 실차 미확인. 정식(main)은 false로 둘을 숨김 — 칸은 목록에서, 길안내 띠 줄은
     *  주행 모드에서 빠지고 길안내는 읽지도 그리지도 않음. beta·test는 true. */
    public static final boolean NAVI_ON=true;
    /** Whether category i is in the column (내비 only with NAVI_ON). */
    public static boolean shown(int i){return NAVI_ON||i!=NAVI;}
    /** 출력·토크 화면(33)·RPM 바 토크 농담·파워 밴드(레이스 줄·플로팅 띠): 정식(main)은 false로 셋을 숨김 — 화면 33은 없는 번호(번호는 beta와 같음),
     *  설정 줄·진단 '곡선 지우기'·플로팅 띠 칸이 빠지고, 학습도 안 돎. 저장된 설정·곡선은 무시. beta·test는 true. */
    public static final boolean POWER_ON=true;
    /** 카오디오 화면(41)의 음량 노브 · −/+ (VehicleVolume): 실차에서 확인하기 전이라 정식(main)은 false — 노브 없는 배치로 나오고 음량 서비스를
     *  부르지 않음. beta·test는 true. */
    public static final boolean VOLUME_KNOB=true;
    /** 카세트 테이프 소리 (TapeSound, FX_TAPE): 차에서 음악이 작아지는지 확인하기 전이라 정식(main)은 false — 알림음 줄이 빠지고, 저장된
     *  켬도 무시. beta·test는 true. */
    public static final boolean TAPE_SOUND=true;
    /** 알림음 → 기어 음성 (GearVoice, FX_GEAR): 후진 때 주차센서 경고음과 겹치는지 차에서 듣기 전이라 정식(main)은 false — 줄이 빠지고, 저장된 켬도
     *  무시. beta·test는 true, 그래도 처음은 끔. */
    public static final boolean GEAR_VOICE=true;
    /** 내비 → 지도 자주 그리기 (NAVI_MAP, NaviMapPatch): 차에서 CPU·끊김을 재기 전이라 정식(main)은 false — 줄이 빠지고, 저장된 켬도 무시되어
     *  패치는 전과 같음. beta·test는 true, 그래도 처음은 끔. */
    public static final boolean MAP_PACE=true;
    /** 화면 옵션 → 후방 보기 (MODE_REAR, RearPip): i30 실차 확인 전이라 정식(main)은 false — 줄과 버튼이 빠지고 저장된 켬도 무시되어 카메라를 열 길이 없다. */
    public static final boolean REAR_VIEW=true;
    /** 스마트 크루즈 작동 · 차로 인식 (CruiseLane, owner 12-29): false on main, nothing is read and no file is written (ENGINE_UI_RULES 5-2). */
    public static final boolean CRUISE_LANE=true;
    /** 화면 옵션 pane (MODE): row ids. 모드 색, 모드 화면, a row per ClusterPicker.MODES from MODE_FIRST, 음악 화면 색 (lyric_color),
     *  날씨 (Wx: 상단 바 날씨), 결빙 경고, then (owner 12-14) the header's 로고 (from 언어 · 단위), 시계 (12 / 24; the clock's hold
     *  still flips it) and 길안내 (tbt_band, from 내비). Grids.mode places them. */
    public static final int MODE_COLOR=0,MODE_SCREEN=1,MODE_FIRST=2,MODE_LYR_COLOR=MODE_FIRST+3,MODE_WEATHER=MODE_LYR_COLOR+1,MODE_ICE=MODE_WEATHER+1,
        MODE_LOGO=MODE_ICE+1,MODE_CLOCK=MODE_LOGO+1,MODE_TBT=MODE_CLOCK+1,MODE_TUNNEL=MODE_TBT+1,MODE_FX=MODE_TUNNEL+1,MODE_TAXI=MODE_FX+1,MODE_TAPE=MODE_TAXI+1,MODE_TRIPLE=MODE_TAPE+1,MODE_OPEN=MODE_TRIPLE+1,MODE_REAR=MODE_OPEN+1,MODE_CRUISE=MODE_REAR+1,MODE_LANE_OFF=MODE_CRUISE+1;   // MODE_OPEN: 시동 때 계기판 열기; MODE_FX: 화면 전환 효과 (owner 12-18); MODE_TAXI: 택시 미터 바로 시작 (upstream 89edaab9)
    /** 화면 옵션 · 알림음 · 내비 on one page (owner 12-25): cells side by side, nothing scrolls. A row is {id, share of the width, id,
     *  share, ...}: a cell is as wide as its words and buttons need at their own size, in both languages (GridPaneTest). */
    public static final class Grid{
        public final int[] id;public final float[] l,t,w;public final float h;
        Grid(float bottom,int[]... rows){
            int n=0;for(int[] r:rows)n+=r.length/2;id=new int[n];l=new float[n];t=new float[n];w=new float[n];
            h=Math.min(MAX_ITEM_H,(bottom-TOP-GAP*(rows.length-1))/rows.length);n=0;
            for(int k=0;k<rows.length;k++){float x=PANE_L;int[] r=rows[k];int sum=0;for(int i=1;i<r.length;i+=2)sum+=r[i];float u=(PANE_R-PANE_L-GAP*(r.length/2-1))/sum;
                for(int i=0;i<r.length;i+=2){id[n]=r[i];l[n]=x;t[n]=TOP+k*(h+GAP);w[n]=r[i+1]*u;x+=w[n++]+GAP;}}}
        /** The place of row id, or -1. */
        public int at(int row){for(int i=0;i<id.length;i++)if(id[i]==row)return i;return -1;}
    }
    /** Made when first asked (their sizes are declared below). */
    private static final class Grids{
        static final Grid PAINTS=new Grid(BOTTOM,new int[]{0,2,1,2,2,2},new int[]{3,2,4,2,5,2},new int[]{6,2,7,2,8,2},new int[]{9,2,10,2,11,2},new int[]{12,3,13,3},
            new int[]{PAINT_SKY,3,PAINT_WIDE_PLATE,3},new int[]{PAINT_NARROW_PLATE,3,PAINT_TRANS,3},new int[]{PAINT_ICON,6});   // the paints, the 8-bit sky (Weather), the two plates, 변속기, 앱 아이콘: places = rows
        static final Grid MODES=mode(false),MODES_CRUISE=mode(true),FX_PETROL=fx(false),FX_DIESEL=fx(true),
            NAVIS=navi();
        private static Grid navi(){
            int[][] r={{NAVI_STATE,6},{NAVI_INSTALL,3,NAVI_REMOVE,3},{NAVI_OSD,3,NAVI_HUD,3},{NAVI_SAFETY,3,NAVI_MINI,3},{NAVI_ALPHA,6},{NAVI_MAP,6}};
            return new Grid(BOTTOM-NAVI_NOTE_H,MAP_PACE?r:java.util.Arrays.copyOf(r,r.length-1));}
        /** 주행 모드 (모드 색 · 모드 화면, their three screens), 상단 바 (로고 · 날씨 · 시계 · 길안내), then the screens' own. cruise: a car whose 크루즈 · 차로
         *  is read (CarModel.cruiseLane), its cell and 차로 보조 해제음 beside the logo's; both open their list. */
        private static Grid mode(boolean cruise){
            int[][] r={{MODE_COLOR,3,MODE_SCREEN,3},{MODE_FIRST,2,MODE_FIRST+1,2,MODE_FIRST+2,2},{MODE_LOGO,4,MODE_WEATHER,2},NAVI_ON?new int[]{MODE_CLOCK,3,MODE_TBT,2,MODE_ICE,2}:new int[]{MODE_CLOCK,4,MODE_ICE,2},
                {MODE_LYR_COLOR,3,MODE_TRIPLE,3},{MODE_FX,3,MODE_OPEN,3},REAR_VIEW?new int[]{MODE_TAPE,5,MODE_TAXI,5,MODE_REAR,4}:new int[]{MODE_TAPE,3,MODE_TAXI,3},{MODE_TUNNEL,6}};
            if(cruise){r[2]=new int[]{MODE_LOGO,325,MODE_CRUISE,130,MODE_LANE_OFF,143};r[3]=NAVI_ON?new int[]{MODE_CLOCK,5,MODE_TBT,3,MODE_WEATHER,3}:new int[]{MODE_CLOCK,4,MODE_WEATHER,2};r[5]=new int[]{MODE_FX,211,MODE_OPEN,214,MODE_ICE,173};}
            return new Grid(BOTTOM,TunnelAlert.ENABLED?r:java.util.Arrays.copyOf(r,r.length-1));}   // 터널 내기 알림: 보류 (owner 12-16)
        /** The shift beep, the matched sounds, the chime; the three volumes and speeds with the effects' switches beside them. */
        private static Grid fx(boolean diesel){
            int side=diesel?FX_DPF:GEAR_VOICE?FX_GEAR:TAPE_SOUND?FX_TAPE:-1,more=diesel?TAPE_SOUND?FX_TAPE:GEAR_VOICE?FX_GEAR:-1:GEAR_VOICE&&TAPE_SOUND?FX_TAPE:-1;   // more: a switch without a place beside 변속 알림음
            int[] top=side<0?new int[]{FX_BEEP,6}:new int[]{FX_BEEP,4,side,2},a={FX_BEEP_SOUND,3,FX_DOWN_SCOPE,3},b={FX_DOWN1,3,FX_DOWN1+1,3},c={FX_DOWN1+2,3,FX_CHIME_SOUND,3};
            // 15 cells or 16: the two volumes share a row (without 기본값), rows under 48 px have no room for buttons
            int[][] r=more>=0?new int[][]{top,a,b,c,{FX_BEEP_VOL,3,FX_VOL,3},diesel&&TAPE_SOUND&&GEAR_VOICE?new int[]{FX_CHIME,25,FX_TAPE,17,FX_GEAR,17}:new int[]{FX_CHIME,4,more,2},{FX_DRAG,2,FX_CLICK,2,FX_COIN,2}}:
                new int[][]{top,a,b,c,{FX_BEEP_VOL,4,FX_DRAG,2},{FX_CHIME,4,FX_CLICK,2},{FX_VOL,4,FX_COIN,2}};
            return new Grid(BOTTOM,r);}
    }
    /** The pane's cells, or null: a pane of plain rows. */
    public static Grid grid(int cat){return cat==MODE?CarModel.current().cruiseLane()?Grids.MODES_CRUISE:Grids.MODES:cat==FX?diesel?Grids.FX_DIESEL:Grids.FX_PETROL:cat==NAVI?Grids.NAVIS:cat==PAINT?Grids.PAINTS:null;}
    /** A cell with a button at each end and its name over its value between: STEPPED − and + (a number), PICKED ‹ and › (the value
     *  before or after, round and round; the name between opens the whole list). */
    public static final int STEPPED=1,PICKED=2;
    public static int ends(int cat,int i){
        if(cat==FX)return i==FX_BEEP_VOL||i==FX_CHIME||i==FX_VOL?STEPPED:i==FX_BEEP_SOUND||i==FX_DOWN_SCOPE||i==FX_CHIME_SOUND||i>=FX_DOWN1&&i<FX_DOWN1+3?PICKED:0;
        return cat==MODE&&i==MODE_TRIPLE?PICKED:0;}
    /** The parts of such a cell under x: 1 the left button, 2 the right one, 0 [기본값], 3 the rest. A finger may land a little inside. A cell
     *  of 350 px or less has no room for [기본값]. */
    public static int part(float l,float r,boolean def,float x){return x<l+STEP_W+10?1:x>r-STEP_W-10?2:def&&r-l>350&&x>=r-STEP_W-14-DEF_W&&x<=r-STEP_W-10?0:3;}
    /** Middle of part z, for the test commands. */
    public static float partX(float l,float r,int z){return z==1?l+4+STEP_W/2:z==2?r-4-STEP_W/2:z==0?r-STEP_W-14-DEF_W/2:l+STEP_W+16;}
    /** 로고: 끔 · i30 PD · N (header_logo, header_logo_n); 시계: 24 / 12 (clock_12h). */
    public static final String[] LOGOS={"끔","i30 PD","N"},CLOCKS={"24시간","12시간"};
    /** 트리플 게이지 색 (triple_look, TripleCluster.THEME ...). */
    public static final String[] TRIPLE_COLORS={"테마","흰색","빨강","파랑"};
    /** 상단 바의 크루즈 · 차로 (cruise_mark, PitRenderer.CRUISE_ICON ...). */
    public static final String[] CRUISE_MARKS={"그림","글자","끔"};
    /** A mode row (MODE_FIRST ...): its ClusterPicker.MODES slot, or -1. */
    public static int modeSlot(int row){int k=row-MODE_FIRST;return k>=0&&k<3?k:-1;}
    public static final float TITLE_H=30;
    public static final String[] CATS={"화면","화면 옵션","플로팅","테마","차 · 번호판","언어 · 단위","글꼴","RPM","엔진 사운드","알림음","내비","진단","완료"};
    /** 차량 색 tiles by colour family, four to a family (three across since 앱 아이콘, read on from row to row): white, silver, grey, black | the blues |
     *  red, orange, copper, brown | khaki, purple. Values are CarPaint indexes (its order stays: saved ids and the Arcade cars use it). */
    /** 차량 색 tiles after the paints: the 8-bit sky, 넓은 번호판 (3D), 좁은 번호판 (pixel cars). */
    /** 변속기 (owner 12-22), the 18th tile (17 left one empty): 기본 (CarModel; the PD detects DCT / 6MT) · DCT · 자동 · 무단 · 수동, a tap steps (trans_pick). */
    public static final int PAINT_SKY=CarPaint.IDS.length,PAINT_WIDE_PLATE=PAINT_SKY+1,PAINT_NARROW_PLATE=PAINT_SKY+2,PAINT_TRANS=PAINT_SKY+3,PAINT_ICON=PAINT_SKY+4;
    /** 앱 아이콘 (owner 12-25): 자동 and CarModel.iconOrder's pictures side by side, cells this wide. */
    public static final float ICON_SEG_W=44;
    /** 로고's three where 크루즈 · 차로 and 차로 보조 해제음 are beside it. */
    static final float LOGO_SEG_W=72;
    /** The width of row i's side by side choices. */
    public static float segW(int cat,int i){return cat==PAINT&&i==PAINT_ICON?ICON_SEG_W:cat==MODE&&i==MODE_LOGO&&CarModel.current().cruiseLane()?LOGO_SEG_W:SEG_W;}
    public static final int[] PAINT_ORDER={1,10,4,3, 0,9,7,5, 2,8,11,6, 13,12};
    /** Display names for Theme.IDS, in that order. */
    public static final String[] THEME_NAMES={"N","레드","와인","코퍼","앰버","샴페인","람보","그린","세이지","에메랄드","틸","네온","아이스","그라파이트","BMW","나이트","네이비","퍼플","마젠타","로즈","모노"};
    /** Language choices (LanguageSettings ids) and their names. */
    public static final String[] LANGS={"auto","ko","en"},LANG_NAMES={"시스템","한국어","English"};
    /** 언어 · 단위: after the languages, how numbers are shown (moved from 진단; the saved keys are the same). */
    public static final int UNIT_SPEED=LANGS.length,UNIT_SPEED_RESET=UNIT_SPEED+1,UNIT_TORQUE=UNIT_SPEED+2,UNIT_RPM=UNIT_SPEED+3,UNIT_GRADE=UNIT_SPEED+4;   // 상단 바 로고 went to 화면 옵션 (MODE_LOGO, owner 12-14)
    /** 정보, the end of 언어 · 단위 (owner 12-09: not under 진단): one row, the app's version on the right, a tap opens 업데이트 내역 (the last five).
     *  One row, not two: ten rows would be under 40 tall. 경사 단위 (12-23) is the ninth, its 영점 button in the same row. */
    public static final int INFO=UNIT_GRADE+1;
    /** 앱 정보 · 라이선스 (owner 12-09): a button at the 정보 row's right (AppInfo); the rest of the row opens 업데이트 내역. */
    public static final float INFO_BTN_W=180;
    public static float infoBtnL(){return PANE_R-INFO_BTN_W-6;}
    /** [처음 쓰는 법], left of it. */
    public static final float GUIDE_BTN_W=128;
    public static float guideBtnL(){return infoBtnL()-8-GUIDE_BTN_W;}
    /** 진단 (12-10): the everyday rows (trouble codes, 폰 연결 = CarBtOut.choose, 설정 백업, 내 앱), the car / app status line
     *  (not a button), then 개발자 항목, which opens the DEV pane in its place. 연결 상태 (12-19) opens the LINK pane. */
    public static final int DIAG_DTC=0,DIAG_PHONE=1,DIAG_BACKUP=2,DIAG_HUB=3,DIAG_LINK=4,DIAG_STATUS=5,DIAG_DEV=6;
    /** OBD로 읽기 (ObdOnly), the last row and only on a unit it is for. OBD_ONLY false: not there and nothing asked (정식, docs/RELEASE_ko.md). */
    public static final int DIAG_OBD=7;public static final boolean OBD_ONLY=true;
    /** [QR 신고] (owner 12-26), at the status row's right: QrReportWin. */
    public static final float QR_BTN_W=120;
    public static float qrBtnL(){return PANE_R-QR_BTN_W-6;}
    /** 진단 → 개발자 항목 (not a category, like PICK): ◀ 진단, USB 디버깅, 시동 때 USB 디버깅, 시험 기록 지우기, then
     *  (POWER_ON) 출력·토크 곡선·기록 지우기. */
    public static final int DEV_BACK=0,DEV_USB=1,DEV_USB_BOOT=2,DEV_CLEAR=3,DEV_POWER=4,DEV_CARPLAY=POWER_ON?5:4;
    /** 카플레이 목적지 시험 (CarPlayDestWin), the last row: only in a test build, told by its version's name (VehicleDash), so no
     *  switch to turn for a stable one. */
    public static boolean carplayTest;
    public static final float TOP=60,BOTTOM=472,CAT_L=12,CAT_W=152,CAT_H=30,CAT_GAP=1,GROUP_GAP=2,GAP=6,PANE_L=178,PANE_R=788,MAX_ITEM_H=72;
    private SettingsLayout(){}

    public static float catTop(int i){int g=0;for(int s:GROUP_STARTS)if(i>=s)g++;return TOP+(i-(!NAVI_ON&&i>NAVI?1:0))*(CAT_H+CAT_GAP)+g*GROUP_GAP;}   // without 내비, 진단 opens its group
    /** Category under the point, or -1. The finger's place is wider than the button drawn (owner 12-25: 30 tall is little): from the
     *  screen's edge to the pane, and a gap between two goes to the nearer. */
    public static int cat(float x,float y){
        if(x<0||x>PANE_L-4||y<TOP-5||y>480)return -1;
        int at=-1;float d=0;
        for(int i=0;i<CATS.length;i++){if(!shown(i))continue;float t=catTop(i),q=Math.max(0,Math.max(t-y,y-t-CAT_H));if(at<0||q<d){at=i;d=q;}}
        return d<=8?at:-1;
    }

    /** Choices in a category's pane (완료 has none). */
    public static int count(int cat){
        switch(cat){case SCREENS:return ClusterPicker.listed();case THEME:return Theme.IDS.length;
            case RPM:return RPM_BEEP+1;case SOUND:return ENGINE_SOUND?0:1;case SPICK:return spickCount(spick)+1;case MODE:case FX:case NAVI:case PAINT:return grid(cat).id.length;case LANG:return INFO+1;case DIAG:return DIAG_DEV+(ObdOnly.car()?2:1);case LINK:return LINK_LOG+Math.max(1,WhyLog.SHARED.size());case DEV:return DEV_CARPLAY+(carplayTest?1:0);case FLOAT:return 0;
            case PICK:return ClusterPicker.listed()+1;default:return 0;}
    }
    public static int cols(int cat){return cat==SCREENS?5:cat==PICK?6:cat==SPICK?spick==SPK_SCOPE?1:spick==SPK_GEAR||spick==SPK_LANE?3:4:cat==THEME?7:cat==PAINT?2:1;}   // PICK 6 since 카오디오 (41 choices: 9 rows of 5 were too short to tap); SCREENS 5 since 부스트 (37 screens: 10 rows of 4 were too short to tap)
    private static float paneTop(int cat){return cat==PICK||cat==SPICK?TOP+TITLE_H:cat==THEME?TOP+THEME_BAR_H+THEME_PREV_H:TOP;}
    /** 테마 pane: the 주행 모드 따라가기 row above the tiles (owner 12-11): its switch, then ECO · NORMAL · SPORT (segL, 3 cells). */
    public static final float THEME_BAR_H=46;
    /** 테마 pane (owner 12-14 안 A1): under the row, the picked theme on 레이스 · RPM · 게이지 (or, with 주행 모드 따라가기 on, 레이스 in
     *  the ECO · NORMAL · SPORT themes), then the themes 7 across. Preview sizes keep the body's 800 x 428. */
    public static final float THEME_PREV_H=148;
    public static final int[][] THEME_PREV={{230,123},{180,96},{180,96}};
    public static final int[] THEME_PREV_MODE={196,105};
    public static boolean themeBar(float y){return y>=TOP&&y<TOP+THEME_BAR_H-GAP;}
    /** The '모드 색 켬' note under the row's name (shown while 모드 색 is on and 주행 모드 따라가기 off): a tap turns 모드 색 off (owner 12-11). */
    public static boolean themeNote(float x,float y){return themeBar(y)&&y>=TOP+(THEME_BAR_H-GAP)/2+2&&x>=PANE_L&&x<PANE_L+THEME_NOTE_W;}
    public static final float THEME_NOTE_W=200;
    private static int rows(int cat){return (count(cat)+cols(cat)-1)/cols(cat);}
    /** The width of the choice at place p. */
    public static float itemW(int cat,int p){Grid g=grid(cat);return g==null?itemW(cat):g.w[p];}
    public static float itemW(int cat){int n=cols(cat);return (PANE_R-PANE_L-GAP*(n-1))/n;}
    /** Short choices side by side at a row's right (12-10): n cells SEG_W wide; segHit is the cell under x, or -1. */
    public static final float SEG_W=84,SEG_H=34;
    public static float segL(int n,int k){return segL(PANE_R,n,k,SEG_W);}
    public static int segHit(float x,int n){return segHit(PANE_R,x,n,SEG_W);}
    /** The same at the right end r of a cell, with cells w wide. */
    public static float segL(float r,int n,int k,float w){return r-(r==PANE_R&&w==SEG_W?16:8)-(n-k)*w;}
    public static int segHit(float r,float x,int n,float w){float a=segL(r,n,0,w);if(x<a||x>=a+n*w)return -1;return (int)((x-a)/w);}
    /** 끔 / 계기판 / 항상 (변속 알림음, 엔진 사운드), 앨범 아트 / 테마 (음악 화면 색). */
    public static final String[] TRI={"끔","계기판","항상"},LYR_COLORS={"앨범 아트","테마"};
    /** A switch at a row's right: SW_W x SW_H. */
    public static final float SW_W=46,SW_H=26;
    /** A row with a value, − and + (and the [기본값] chip while changed). */
    public static boolean stepRow(int cat,int i){return cat==RPM&&(i==RPM_SHIFT||i==RPM_BEEP||i==RPM_RED||i==RPM_COLD_RPM||i>=0&&(i==RPM_DYNO_MASS||i==RPM_DYNO_K))
        ||ends(cat,i)==STEPPED;}
    public static float itemH(int cat){Grid g=grid(cat);if(g!=null)return g.h;int r=Math.max(1,rows(cat));float b=cat==DIAG?BOTTOM-22:BOTTOM;   // 진단 keeps a line under its rows for the credit
        return Math.min(MAX_ITEM_H,(b-paneTop(cat)-vgap(cat)*(r-1)-(cat==LANG?INFO_GAP:0))/r);}
    /** Under the 내비 rows: two lines on what the patch is and its warning (PitRenderer). */
    public static final float NAVI_NOTE_H=38;
    /** The space that sets 정보 (INFO) apart from the rest of 언어 · 단위: its own group. */
    public static final float INFO_GAP=10;
    /** Row gap: 언어 · 단위 has 9 rows since 정보 (12-09), RPM since 변속 알림음 RPM (12-28); 3 keeps them over 40 tall. 화면 옵션 (9) and 진단 (6): the usual gap. */
    private static float vgap(int cat){return cat==LANG||cat==RPM?3:GAP;}
    public static float left(int cat,int i){Grid g=grid(cat);return g!=null?g.l[i]:PANE_L+(i%cols(cat))*(itemW(cat)+GAP);}
    public static float top(int cat,int i){Grid g=grid(cat);return g!=null?g.t[i]:paneTop(cat)+(i/cols(cat))*(itemH(cat)+vgap(cat))+(cat==LANG&&i>=INFO?INFO_GAP:0);}
    /** How far a pane can scroll (0 = it fits): only the 화면 list does. */
    public static float maxPaneScroll(int cat){
        return cat==SCREENS?maxScreenScroll():0;
    }

    // --- SCREENS as a reorderable, scrollable list (one row per screen, in display order) ---
    public static final float SCREEN_ROW_H=62,THUMB_W=104,SBTN_W=46;
    /** The pane whose rows overflow (it draws the scroll bar and the "more below" hint). */
    public static boolean scrolls(int cat){return cat==SCREENS;}
    /** Rows are dragged by the grip column (the grip and the thumbnail); the rest of the row scrolls or taps. */
    public static boolean onGrip(float x){return x>=PANE_L&&x<PANE_L+THUMB_W;}
    /** The display position a dragged row lands on for a finger at y, clamped to the list. */
    public static int dropRow(float y,float scroll){return Math.max(0,Math.min(ClusterPicker.listed()+1,(int)Math.floor((y-TOP+scroll)/SCREEN_ROW_H)));}   // LISTED+2 rows: the favourites line and the 미사용 line
    /** Scroll step per tick while a row is held near the top or bottom edge (40 px), else 0. */
    public static float autoScroll(float y){return y<TOP+40?-8:y>BOTTOM-40?8:0;}
    public static float maxScreenScroll(){return Math.max(0,(ClusterPicker.listed()+2)*SCREEN_ROW_H-(BOTTOM-TOP));}
    public static float upBtnL(){return PANE_R-2*SBTN_W-14;}
    public static float downBtnL(){return PANE_R-SBTN_W-6;}
    /** Display position of the screen row under y given the scroll, or -1. */
    public static int screenRow(float y,float scroll){
        if(y<TOP||y>BOTTOM)return -1;
        int p=(int)((y-TOP+scroll)/SCREEN_ROW_H);
        return p>=0&&p<=ClusterPicker.listed()+1?p:-1;
    }
    /** − / + rows (RPM, 엔진 사운드, 효과음): two wide buttons STEP_W x STEP_H at the right. A finger that lands between them
     *  goes to the nearer one, a little left of − still counts as −; the [기본값] chip puts the default back (0);
     *  anywhere else (the name, the value) does nothing (-1), so a near miss never resets a volume (2026-11-26: the 46 px
     *  squares sat edge to edge with the next row's, and a miss reset the value). */
    public static final float STEP_W=70,STEP_H=40;
    public static float stepMinusL(){return PANE_R-2*STEP_W-12;}
    public static float stepPlusL(){return PANE_R-STEP_W-4;}
    /** The [기본값] chip left of the value (0 in stepZone), drawn only while the value is not the default (12-10 owner: the
     *  name no longer resets — a tap on 차임 속도's name turned the chime off unseen). Left of the widest value ("6500 rpm"). */
    public static final float DEF_W=78,DEF_H=34;
    public static float defL(){return stepMinusL()-DEF_W-112;}
    public static int stepZone(float x){
        float mid=(stepMinusL()+STEP_W+stepPlusL())/2;
        if(x>=stepMinusL()-12&&x<mid)return 1;
        if(x>=mid&&x<=PANE_R)return 2;
        return x>=defL()-4&&x<=defL()+DEF_W+4?0:-1;   // the name and the value do nothing
    }
    /** For an x inside a screen row: 1 = move up, 2 = move down, 4 = the 사용 / 미사용 chip, 0 = the row body (맨 위로 gone
     *  12-14 owner: the grip drags a row anywhere)
     *  (nothing since 12-14 owner: a scroll that stopped on a row sent a favourite under the 미사용 line). */
    public static int screenZone(float x){
        if(x>=upBtnL()&&x<upBtnL()+SBTN_W)return 1;
        if(x>=downBtnL()&&x<downBtnL()+SBTN_W)return 2;
        if(x>=useL()-6&&x<upBtnL()-2)return 4;
        return 0;
    }
    /** The 사용 / 미사용 chip left of ▲, SBTN_W tall. */
    public static final float USE_W=84;
    public static float useL(){return upBtnL()-USE_W-10;}
    /** 되돌리기 after a 사용 / 미사용 change (3 s, owner 12-14): a bar over the list's foot. */
    public static final float[] UNDO_BOX={PANE_L+110,BOTTOM-56,PANE_R-110,BOTTOM-8};
    public static final long UNDO_MS=3000;
    public static boolean onUndo(float x,float y){return x>=UNDO_BOX[0]&&x<=UNDO_BOX[2]&&y>=UNDO_BOX[1]&&y<=UNDO_BOX[3];}
    // --- 글꼴 pane (FontManager, its own layout like 플로팅): the font list on the left, FONT_ROWS rows a page with ▲ ▼ and
    //     새로고침 under it; the preview, the state box and 적용 / 재부팅 on the right ---
    public static final int FONT_ROWS=6,FONT_UP=1,FONT_DOWN=2,FONT_SCAN=3,FONT_APPLY=4,FONT_REBOOT=5,FONT_PICK=10;
    public static final float FL_R=470,FL_ROW_H=46,FL_STEP=50,FB_T=364,FB_H=44,FP_L=482,FP_B=296,FS_T=304,FS_B=404,FA_T=414,FA_H=50,FA_SPLIT=640;
    public static float fontRow(int i){return TOP+2+i*FL_STEP;}
    /** The box of a 글꼴 target ({l, t, r, b}): FONT_PICK + i is the i-th row shown. */
    public static float[] fontBox(int t){
        switch(t){case FONT_UP:return new float[]{PANE_L,FB_T,PANE_L+58,FB_T+FB_H};case FONT_DOWN:return new float[]{PANE_L+64,FB_T,PANE_L+122,FB_T+FB_H};
            case FONT_SCAN:return new float[]{PANE_L+128,FB_T,FL_R,FB_T+FB_H};
            case FONT_APPLY:return new float[]{FP_L,FA_T,FA_SPLIT-4,FA_T+FA_H};case FONT_REBOOT:return new float[]{FA_SPLIT+4,FA_T,PANE_R,FA_T+FA_H};}
        int i=t-FONT_PICK;return i>=0&&i<FONT_ROWS?new float[]{PANE_L,fontRow(i),FL_R,fontRow(i)+FL_ROW_H}:null;
    }
    /** The 글꼴 target under x,y, or -1. */
    public static int fontHit(float x,float y){
        for(int t=FONT_UP;t<FONT_PICK+FONT_ROWS;t++){float[] b=fontBox(t);if(b!=null&&in(b,x,y))return t;}
        return -1;
    }
    // --- 플로팅 pane on one page (owner 12-25): the preview top left (a tap on a cell opens its values), the settings beside and
    //     under it, 8 rows of F_ROW_H; no tabs ---
    public static final float F_ROW_H=46,F_STEP_H=52.2f;
    private static final float F_COL=(PANE_R-PANE_L-GAP)/2,F_R=PANE_L+F_COL+GAP,F_T3=(PANE_R-PANE_L-2*GAP)/3;
    private static float fy(int row){return TOP+row*F_STEP_H;}
    /** The preview well (the window drawn as large as fits, up to twice its real size), its caption and 실제 크기로 보기 below it: three rows. */
    public static final float FW_L=PANE_L,FW_T=TOP,FW_R=PANE_L+F_COL,FW_B=TOP+2*F_STEP_H+F_ROW_H,FW_CAPTION=48;
    /** 실제 크기로 보기, under the preview beside its caption. */
    private static final float[] F_REAL_BOX={FW_L+126,FW_B-44,FW_R,FW_B};
    /** Tap targets: a preview cell (F_CELL + k), then one cell of the page each. */
    public static final int F_ON=1,F_HIDE=2,F_SKIN=4,F_FORM=5,F_AUTO=6,F_MUSIC=7,F_SKIN_DAY=8,F_POWER=9,F_CELL=10,F_CAM=19,F_COUNT=30,F_DN=90,SKIN_SHEET=100,FORM_SHEET=101,SKIN_SHEET_DAY=102,BAR_SHEET=103,REAL_SHEET=104,F_REAL=123,F_SIZE=120,F_SCALE=121,F_ALPHA=122;   // BAR_SHEET: 가사 막대 고르기 (FloatPanel.CHOICES on the 모양 sheet's 5 x 4 grid)
    public static final int[] F_TARGETS={F_COUNT,F_SIZE,F_SCALE,F_ALPHA, F_ON,F_FORM,F_AUTO,F_DN,F_SKIN_DAY,F_SKIN,F_CAM, F_MUSIC,F_POWER,F_HIDE};
    private static final float[][] F_BOX=new float[F_TARGETS.length][];
    static{for(int i=0;i<F_BOX.length;i++){float l=i<4?PANE_L:i<11?F_R:PANE_L+(i-11)*(F_T3+GAP),t=fy(i<4?3+i:i<11?i-4:7);F_BOX[i]=new float[]{l,t,l+(i<11?F_COL:F_T3),t+F_ROW_H};}}
    public static final String[] F_DN_NAMES={"자동","낮","밤"};
    public static final String[] F_COUNTS={"1","2","4"},F_SIZES={"작게","보통","크게","아주 크게"},F_ALPHAS={"진하게","보통","연하게"};
    /** 칸 수 and 낮 · 밤: three choices F_SEG_W wide in their cell (68 until 12-25). */
    public static final float F_SEG_W=70;
    /** The cell of target t ({l, t, r, b}), or null (preview cells are placed by floatPreview*). */
    public static float[] floatBox(int t){if(t==F_REAL)return F_REAL_BOX;for(int i=0;i<F_TARGETS.length;i++)if(F_TARGETS[i]==t)return F_BOX[i];return null;}
    /** As ends(): 크기 · 배율 · 투명도 −  +, 모양 and the two looks ‹ ›. */
    public static int floatEnds(int t){return t>=F_SIZE&&t<=F_ALPHA?STEPPED:t==F_FORM||t==F_SKIN||t==F_SKIN_DAY?PICKED:0;}
    /** The shape before or after cur, in the 모양 sheet's order (FORM_SLOTS), round and round: indexes into FloatPanel.FORMS. */
    public static int nextForm(int cur,int d){
        int n=FORM_SLOTS.length,rank=0;for(int s:FORM_SLOTS)if(s<FORM_SLOTS[cur])rank++;
        rank=(rank+d+n)%n;for(int i=0;i<n;i++){int k=0;for(int s:FORM_SLOTS)if(s<FORM_SLOTS[i])k++;if(k==rank)return i;}
        return cur;}
    /** The preview's scale for a window w x h: as large as fits the well with an 8 px margin, at most twice the real size
     *  (a small window would otherwise be a dot in the well; the caption says when it is not 1:1). */
    public static float floatPreviewScale(float w,float h){return Math.min(2,Math.min((FW_R-FW_L-16)/w,(FW_B-FW_CAPTION-FW_T-12)/h));}
    public static float floatPreviewX(float w,float h){return (FW_L+FW_R)/2-w*floatPreviewScale(w,h)/2;}
    public static float floatPreviewY(float w,float h){return (FW_T+FW_B-FW_CAPTION)/2-h*floatPreviewScale(w,h)/2;}
    /** The target under x,y on the 플로팅 pane, or -1. The preview has cols x rows cells of cw x ch at size 1. */
    public static int floatHit(float x,float y,int cols,int rows,float cw,float ch){
        float[][] cells=new float[cols*rows][];for(int i=0;i<cells.length;i++)cells[i]=new float[]{(i%cols)*cw,(i/cols)*ch,(i%cols+1)*cw,(i/cols+1)*ch};
        return floatHit(x,y,cols*cw,rows*ch,cells);
    }
    /** The same for any window w x h whose cells are these rectangles (FloatPanel.cellRects). */
    public static int floatHit(float x,float y,float w,float h,float[][] cells){
        if(in(F_REAL_BOX,x,y))return F_REAL;
        for(int i=0;i<F_TARGETS.length;i++)if(in(F_BOX[i],x,y))return F_TARGETS[i]==F_POWER&&!POWER_ON?-1:F_TARGETS[i];
        float k=floatPreviewScale(w,h),px=floatPreviewX(w,h),py=floatPreviewY(w,h),lx=(x-px)/k,ly=(y-py)/k;
        for(int i=0;i<cells.length;i++){float[] b=cells[i];if(lx>=b[0]&&lx<b[2]&&ly>=b[1]&&ly<b[3])return F_CELL+i;}
        return -1;
    }

    /** The cell chooser sheet over the whole screen: a column of tabs on the left (자동, then Tiles.GROUPS that this car
     *  has), the open group's readings in S_COLS columns, the graph buttons under them, 닫기. A reading is the cell's at once and
     *  closes the sheet, as a shape or a look does; a graph is the cell's at once too, the sheet stays (owner 12-25: no 완료). */
    public static final float SH_L=96,SH_T=24,SH_R=704,SH_B=466;
    public static final float S_TAB_X=110,S_TAB_W=106,S_TAB_Y=104,S_TAB_H=30,S_TAB_GAP=4;
    public static final float S_GX=228,S_GY=104,S_GW=460,S_ROW_H=40,S_VGAP=5,S_HGAP=6;
    public static final int S_COLS=3,S_MAX_VALUES=15,S_VAL=100,S_GRAPH=200,S_CLOSE=300,S_TAB=400,S_IN=0;
    public static final float S_GRAPH_Y=334,S_GRAPH_H=50,S_GRAPH_X=S_GX,S_GRAPH_W=107,S_GRAPH_GAP=10;
    public static final float[] S_CLOSE_BOX={568,410,688,452};
    /** The cell preview at the sheet's top right (one cell at size 1). */
    public static final float S_CELL_X=560,S_CELL_Y=32;
    public static float[] sheetTab(int i){float y=S_TAB_Y+i*(S_TAB_H+S_TAB_GAP);return new float[]{S_TAB_X,y,S_TAB_X+S_TAB_W,y+S_TAB_H};}
    public static float[] sheetValue(int i){float cw=(S_GW-(S_COLS-1)*S_HGAP)/S_COLS,x=S_GX+(i%S_COLS)*(cw+S_HGAP),y=S_GY+(i/S_COLS)*(S_ROW_H+S_VGAP);return new float[]{x,y,x+cw,y+S_ROW_H};}
    public static float[] sheetGraph(int g){float x=S_GRAPH_X+g*(S_GRAPH_W+S_GRAPH_GAP);return new float[]{x,S_GRAPH_Y,x+S_GRAPH_W,S_GRAPH_Y+S_GRAPH_H};}
    private static boolean in(float[] b,float x,float y){return x>=b[0]&&x<=b[2]&&y>=b[1]&&y<=b[3];}
    /** What the sheet has under x,y with tabs tabs, n readings and graphs graph buttons: S_TAB + i, S_VAL + i,
     *  S_GRAPH + g, S_CLOSE, S_IN (on the sheet, nothing there) or -1 (outside the sheet). */
    /** The 모양 sheet: wider than the other sheets, a 5 x 4 grid of slots (FORM_SLOTS), each a shape drawn small. */
    public static final float F_SH_L=24,F_SH_R=776,F5_X=40,F5_W=(F_SH_R-F_SH_L-32-4*10)/5f;
    /** Each of FloatPanel.FORMS' slot (row * 5 + column): rows 칸·목록, 계기, 변속·RPM, then 세로·분할·음악 — like shapes together. */
    public static final int[] FORM_SLOTS={0,1,2,3,4, 5,6,7,8, 10,11,12,13,14, 15,16,17,9,18, 19};   // 사선 beside the dials, so 음악 and 가사 (12-09) end the last row together
    public static final float K_X=112,K_Y=72,K_GAP=10,K_W=(SH_R-SH_L-32-3*K_GAP)/4,K_H=(SH_B-K_Y-14-2*K_GAP)/3;
    public static final float F4_Y=64,F4_H=(SH_B-F4_Y-10-3*K_GAP)/4;   // four rows: 16 shapes
    public static float[] tile5(int slot){float x=F5_X+(slot%5)*(F5_W+K_GAP),y=F4_Y+(slot/5)*(F4_H+K_GAP);return new float[]{x,y,x+F5_W,y+F4_H};}
    /** 가사 글씨 on the 가사 막대 sheet (owner 12-10): the free end of its last row (slots 17-19, after FloatPanel.CHOICES), the
     *  name over four buttons 작게 · 보통 · 크게 · 아주 크게. */
    public static final int LYR_SIZE_SLOT=17;
    public static float[] lyricSizeBox(int i){float[] a=tile5(LYR_SIZE_SLOT),b=tile5(LYR_SIZE_SLOT+2);float w=(b[2]-a[0]-3*8)/4,x=a[0]+i*(w+8);return new float[]{x,a[1]+34,x+w,a[3]};}
    /** The 가사 글씨 button under x,y, or -1. */
    public static int lyricSizeHit(float x,float y){for(int i=0;i<4;i++)if(in(lyricSizeBox(i),x,y))return i;return -1;}
    /** A skin tile, -1 elsewhere on the sheet, -2 outside it (closes). */
    /** The 색감 sheet: 4 x 3 tiles, each look on the shape chosen now. */
    public static float[] tile4(int i){float x=K_X+(i%4)*(K_W+K_GAP),y=K_Y+(i/4)*(K_H+K_GAP);return new float[]{x,y,x+K_W,y+K_H};}
    public static int hit4(float x,float y,int n){
        if(x<SH_L||x>SH_R||y<SH_T||y>SH_B)return -2;
        for(int i=0;i<n;i++)if(in(tile4(i),x,y))return i;
        return -1;
    }
    /** The shape (index into slots) under x,y on the 모양 sheet, -1 elsewhere on it, -2 outside (closes). */
    public static int hitForm(float x,float y,int[] slots){
        if(x<F_SH_L||x>F_SH_R||y<SH_T||y>SH_B)return -2;
        for(int i=0;i<slots.length;i++)if(in(tile5(slots[i]),x,y))return i;
        return -1;
    }
    public static int sheetHit(float x,float y,int tabs,int n,int graphs){
        if(x<SH_L||x>SH_R||y<SH_T||y>SH_B)return -1;
        for(int i=0;i<tabs;i++)if(in(sheetTab(i),x,y))return S_TAB+i;
        for(int i=0;i<Math.min(n,S_MAX_VALUES);i++)if(in(sheetValue(i),x,y))return S_VAL+i;
        for(int g=0;g<graphs;g++)if(in(sheetGraph(g),x,y))return S_GRAPH+g;
        if(in(S_CLOSE_BOX,x,y))return S_CLOSE;
        return S_IN;
    }

    /** Choice under the point in cat's pane, or -1. */
    public static int item(int cat,float x,float y){return item(cat,x,y,0);}
    /** Choice under the point given the pane's scroll, or -1 (nothing outside the TOP..BOTTOM viewport). */
    public static int item(int cat,float x,float y,float scroll){
        if(y<TOP||y>BOTTOM)return -1;
        for(int i=0;i<count(cat);i++){float l=left(cat,i),t=top(cat,i)-scroll;if(x>=l&&x<=l+itemW(cat,i)&&y>=t&&y<=t+itemH(cat))return i;}
        return -1;
    }
}
