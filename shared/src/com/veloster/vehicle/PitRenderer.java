package com.veloster.vehicle;

import com.veloster.i18n.UiText;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.Path;
import android.graphics.LinearGradient;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Bitmap;
import android.graphics.RectF;
import java.util.Locale;

/** Original N/PIT drawing geometry, with only received vehicle samples as values. */
public final class PitRenderer {
    /** 진단, on a unit that is sent no car values (CarModel.silent): why every value reads '—'. */
    private static final String SILENT="차 값이 오지 않는 표준형 내비";
    /** Every colour goes through the selected theme (identity for N). */
    private static int T(int c){return bOn&&!info?Look.map(c):Theme.current().map(c);}
    private static int D(){return Theme.current().danger;}
    /** B 그랜드 투어러 (Look, owner 12-19) is being drawn: the settings, the screen list, the header and 전체 조망's cards.
     *  Set round those parts only (b()), never round a screen's own drawing (drawBodyFor, the gauges). UI thread. */
    private static boolean bOn;
    /** Starts (on) or ends a B part; returns what it was, to put back. */
    private static boolean b(boolean on){boolean was=bOn;bOn=on;return was;}
    private static void bBack(boolean was){bOn=was;}
    /** F1 · F1 미디어 (info screens): B's shapes, the colours as before B (Look.info, owner 12-19 item 356). */
    private static boolean info;
    /** B's thin numbers: not on F1 · F1 미디어, whose digits are bold as before B (owner 12-19 item 366; their B buttons stay). */
    private static boolean thin(){return bOn&&!info;}
    /** F1 · F1 미디어: square faces (cards, chips, the gear box), as before B; their buttons stay B round (owner 12-19 item 367). */
    private static boolean square;
    /** B's thin digits (Roboto Light, as 타코). */
    private static Typeface light(){return TachoCluster.light();}
    /** B: a rounded fill (no edge) in a Look token or an N colour already mapped. */
    private void round(Canvas c,float l,float t,float r,float b,float rad,int argb){paint.setStyle(Paint.Style.FILL);paint.setColor(argb);rr.set(l,t,r,b);c.drawRoundRect(rr,rad,rad,paint);}
    /** B: a rounded edge, w px inside the box. */
    private void ring(Canvas c,float l,float t,float r,float b,float rad,float w,int argb){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(w);paint.setColor(argb);rr.set(l+w/2,t+w/2,r-w/2,b-w/2);c.drawRoundRect(rr,rad,rad,paint);paint.setStyle(Paint.Style.FILL);}
    private final Paint paint=new Paint(3|Paint.DITHER_FLAG);   // dither: the body's gradient in 16 bits
    /** Reused by cover · overviewCard (no RectF per frame: ENGINE_UI_RULES 3-4). */
    private final RectF rr=new RectF();
    private final KeyPath shape=new KeyPath();   // draw shape.kept(): see KeyPath
    private Shader background;private Theme backgroundTheme;
    /** The page gradient is a Shader built once per theme (a cached Shader would keep the old theme's colours). */
    private Shader background(){
        if(backgroundTheme!=Theme.current()){backgroundTheme=Theme.current();background=new LinearGradient(0,0,800,480,T(0xff111315),T(0xff030405),Shader.TileMode.CLAMP);}
        return background;
    }
    private final android.graphics.RectF cellRect=new android.graphics.RectF();
    /** The N palette (Theme.map remaps it); public for the phone app's own pieces (Board, Sheet, PhonePage). */
    public static final int BG=0xff040506,PANEL=0xff101315,LINE=0xff303638,BLUE=0xffa4d9ef,WHITE=0xffe1edf2,MUTED=0xff91a5ae,RED=0xffff4059,AMBER=0xffffb84d;
    private Telemetry.Sample[] samples;
    private int shiftTarget;
    private long frameTime,floatPaneAt=-100000;
    private ShiftGuide.Cue cue;
    private VehicleProfile profile=VehicleProfile.PETROL_DCT;
    private boolean mediaPage,raceMedia;
    private MediaState.Snapshot music;
    private Bitmap artwork;
    private final GaugeRenderer gaugeRenderer=new GaugeRenderer();
    private final GraphRenderer graphRenderer=new GraphRenderer();
    private final PerformanceRenderer performanceRenderer=new PerformanceRenderer();
    private final RaceRenderer raceRenderer=new RaceRenderer();private final RecordsRenderer recordsRenderer=new RecordsRenderer();
    private final NumText.Memo widths=new NumText.Memo();   // fitted(): card titles
    private final NumText.Memo peakW=new NumText.Memo();   // peakTag(): apart, so 13 peaks do not push the titles out
    private final RaceRenderer.Digits digitW=new RaceRenderer.Digits();   // fittedNumber: digit widths per size
    private final LambdaCluster mtSport=new LambdaCluster();
    private final EcoCluster eco=Example.on()?new EcoCluster():ClusterRenderer.ECO;   // the engine's (its trip counts on CarEngine's tick)
    private final TachoCluster tacho=new TachoCluster();
    private final NeonCluster neon=new NeonCluster();
    /** The screens after RPM, in ClusterPicker order (아날로그, 신스웨이브, 정비, 레트로 9종, 출력·토크): drawn here like 에코 and RPM. */
    private final TrainCluster train=new TrainCluster();private final ApexCluster apex=new ApexCluster();   // 파워트레인 (36)
    final NAmpCluster amp=new NAmpCluster();   // N앰프 (39): VehicleDash gives it the spectrum and the playlist
    /** N앰프 on screen now (VehicleDash: the Visualizer runs only then). */
    public boolean ampShown(){return symmetric&&more(page)==amp;}
    /** 카오디오 (41): VehicleDash gives it the same capture and the volume. */
    final CarAudioCluster audio=new CarAudioCluster();
    /** The phone: the track key the last tap on 카오디오 pressed (-1, 0, 1), or MISS. */
    public static int audioKey(){int k=CarAudioCluster.consume();return k==CarAudioCluster.NONE?MISS:k;}
    public boolean audioShown(){return symmetric&&more(page)==audio;}
    /** The page on show has its face: 카오디오's panel and 카세트's deck are made on a thread. UI thread. */
    boolean faceReady(){return audioShown()?audio.ready()||audio.settled():page!=ClusterPicker.CASSETTE-ClusterPicker.F1||!symmetric||deck().ready();}
    /** 카세트 (20): its bars and music needles take the same capture (VehicleDash). */
    CassetteCluster deck(){return (CassetteCluster)clusterRenderer.kit(ClusterPicker.CASSETTE-ClusterPicker.CLASSIC);}
    /** The phone app: see ClusterKit.phone. */
    public static void onPhone(){ClusterKit.phone=true;}
    /** The phone: the page's red shift edge is on in the frame just drawn. Its board draws it round its own page (the car body's came out in bits, cut with the pieces). */
    public static boolean shiftEdge;
    private final ClusterKit[] more={new AnalogCluster(),neon,new MaintenanceCluster(),new RetroCluster(),new PowerCluster(),new MusicCluster(),train,apex,new BoostCluster(),amp,new TripleCluster(),audio};   // RetroCluster: 레트로 9종 (upstream 6289e95)
    /** Background thread (VehicleDash): the screens that build a lot on first sight draw once off screen (ClusterKit.warm). */
    public void warm(int screen,VehicleProfile p,long now){if(screen==ClusterPicker.ARCADE)clusterRenderer.warm(screen-ClusterPicker.CLASSIC,p,now);else if(screen==ClusterPicker.NEON)neon.warm(p,now);}   // ClusterPicker order: 아날로그, 신스웨이브
    private ClusterKit more(int pg){int s=pg+ClusterPicker.F1;return s==ClusterPicker.ANALOG?more[0]:s==ClusterPicker.NEON?more[1]:s==ClusterPicker.MAINT?more[2]:s==ClusterPicker.RETRO8?more[3]:s==ClusterPicker.POWER?more[4]:s==ClusterPicker.MUSIC?more[5]:s==ClusterPicker.TRAIN?more[6]:s==ClusterPicker.APEX?more[7]:s==ClusterPicker.BOOST?more[8]:s==ClusterPicker.NAMP?more[9]:s==ClusterPicker.TRIPLE?more[10]:s==ClusterPicker.CARAUDIO?audio:null;}
    private final ShowRenderer showRenderer=new ShowRenderer();
    private final ClusterRenderer clusterRenderer=new ClusterRenderer();
    public static final int PAGE_PERFORMANCE=1,PAGE_RACE=2,PAGE_RECORDS=3,PAGE_SHOW=4,PAGE_CLASSIC=5,PAGE_RETRO=6,PAGE_RALLY=7;
    /** Pages ClusterRenderer draws: PAGE_CLASSIC and up (layout = page - PAGE_CLASSIC, screen = ClusterPicker.CLASSIC + layout). */
    /** The 수동 screen (LambdaCluster): drawn here, not through the cluster layout list. */
    public static final int PAGE_MANUAL=ClusterPicker.MANUAL-ClusterPicker.F1;
    public static boolean isCluster(int page){return page>=PAGE_CLASSIC&&page<PAGE_MANUAL;}
    /** The 에코 screen (EcoCluster): drawn here like 람다; its taps and the fare hold come through VehicleDash. */
    public static final int PAGE_ECO=ClusterPicker.ECO-ClusterPicker.F1;
    /** The 타코 screen (TachoCluster): drawn here too. */
    public static final int PAGE_TACHO=ClusterPicker.TACHO-ClusterPicker.F1;
    /** 8비트 · 아케이드 (PixelCluster) on the phone only (Board.pixelDash): whole screen px per scene px, the scene widened by
     *  l, r, b scene px to fill the phone's area; off: the car's picture. The car never calls it. */
    /** The phone's RPM 세로 배치: the 타코 dial without its arc cells (TachoCluster.bare), set round the recording. */
    public static void tachoBare(boolean on){TachoCluster.bare=on;}
    /** Such a page's one ground under its pieces, for a look whose ground glows (TachoCluster.ground). */
    public boolean tachoGround(Canvas c,float w,float h,java.util.List<float[]> ps){return tacho.ground(c,w,h,ps);}
    /** 폰 세로 (Board, Pages.tall): 퍼포먼스, 기록, 워프, 쇼 and 엔진 in their own arrangement, h car px down to its end (the header's 52 in it); 0: the car's. */
    public static void tall(float h){PlateKit.port=h>0;if(h>0)PlateKit.H=h-52;}
    /** 폰 (Board, Shapes.room): the car px a screen's graph or window gets beyond the car's 800 x 480; 0, 0 after the picture. */
    public static void room(float x,float y){ClusterKit.ex=x;ClusterKit.ey=y;}
    /** The same, with the px a car px that page is recorded at. */
    public static void room(float x,float y,float px){room(x,y);ClusterKit.px=px;}
    private int textFor;
    /** 폰 (Board), round a page's recording: its pieces (Pages.placed, screen px, d a dp), so that no word on it is smaller than NumText.LEAST_DP; null after it.
     *  What the page keeps drawn is made again for other pieces. */
    public void readable(java.util.List<float[]> ps,float d){
        if(ps==null){NumText.pieces(null);return;}
        float dy=0;if(symmetric)switch(page+ClusterPicker.F1){case ClusterPicker.ANALOG:case ClusterPicker.BOOST:case ClusterPicker.CARAUDIO:case ClusterPicker.NEON:case ClusterPicker.POWER:case ClusterPicker.TACHO:case ClusterPicker.TRAIN:dy=52;}   // they draw from y 0
        int n=0;for(float[] o:ps)if(o[8]>0&&o[0]>=0)n++;float[] q=new float[5*n];n=0;
        for(float[] o:ps)if(o[8]>0&&o[0]>=0){q[n++]=o[0];q[n++]=o[1]-dy;q[n++]=o[0]+o[2];q[n++]=o[1]+o[3]-dy;q[n++]=o[6]/o[2]/d;}
        int k=java.util.Arrays.hashCode(q);if(k!=textFor){if(textFor!=0)trim();textFor=k;}
        NumText.pieces(q);
    }
    /** 폰 세로 (Board): while on, the look dots and name band are noted (ClusterKit.noted), not drawn; on starts empty. */
    public static void lookOverlay(boolean on){lookOverlay(on,on);}
    /** still: the still art is drawn as well, sharp at the phone's px, not taken from its 800 px bitmap (upright). */
    public static void lookOverlay(boolean on,boolean still){ClusterKit.noted=on;ClusterKit.overlay=still;if(on){ClusterKit.ovDot=-1;ClusterKit.ovDots=0;ClusterKit.ovBand=null;}}
    /** What the last noted frame had: {look, count} (count 0: none), the band's line or null. */
    public static int overlayDot(){return ClusterKit.ovDot;}
    public static int overlayDots(){return ClusterKit.ovDots;}
    public static String overlayBand(){return ClusterKit.ovBand;}
    public static void pixelPhone(boolean on,int l,int r,int b){pixelPhone(on,l,r,b,0,0);}
    public static void pixelPhone(boolean on,int l,int r,int b,int inL,int inR){PixelCluster.phone=on;PixelCluster.extL=on?l:0;PixelCluster.extR=on?r:0;PixelCluster.extB=on?b:0;PixelCluster.inL=inL;PixelCluster.inR=inR;}
    /** The screens PixelCluster draws: 8비트 (side) and 아케이드 (chase). */
    public static boolean pixelScreen(int screen){return screen==ClusterPicker.ARCADE-1||screen==ClusterPicker.ARCADE;}
    private boolean picker,editing;
    private long hidden;
    /** Screen list over the body while open, its edit mode and the hidden screens (VehicleDash owns the gesture). */
    public void setPicker(boolean open,boolean edit,long hiddenScreens){picker=open;editing=edit;hidden=hiddenScreens;}
    private int[] order=ClusterPicker.defaultOrder();
    private float settingsScroll;
    public void setOrder(int[] o,float scroll){order=o;settingsScroll=scroll;}
    private int fav=ClusterPicker.FAV_DEFAULT;
    /** How many screens of the order sit above the favourites line (ClusterPicker.rows): the header strip. */
    public void setFav(int f){fav=ClusterPicker.validFav(f);}
    /** Drive-mode options shown on their edit tiles: accent colour by mode, screen by mode. */
    private boolean modeColor,modeScreen;
    public void setModeOptions(boolean color,boolean screen){modeColor=color;modeScreen=screen;}
    private boolean speedCalOn;private float speedCalRatio=Float.NaN;private int speedCalSamples;
    public void setSpeedCal(boolean on,float ratio,int samples){speedCalOn=on;speedCalRatio=ratio;speedCalSamples=samples;}
    /** The installed build's name (v1.16.3, test-1121-abc1234) for the 진단 status row. */
    public String appVersion="";
    /** Settings category open on the left (SettingsLayout) and the saved language choice, for the gear's settings. */
    private int settingsCat,pickSlot=-1;
    private String langSel="auto";
    private int[] modeTargets=ClusterPicker.MODE_DEFAULT.clone();
    /** pick = the ClusterPicker.MODES slot whose screen is being chosen, or -1; targets = each mode's screen (-1 원래 화면). */
    public void setSettings(int cat,String language,int pick,int[] targets){settingsCat=cat;langSel=language;pickSlot=pick;modeTargets=targets;}
    /** Virtual engine sound settings: switch, route (SettingsLayout.SOUND_ROUTES), engine and exhaust, and the − / + values. */
    private boolean soundOn;private int soundRoute,soundEngine,soundExhaust;private int[] soundVals=SettingsLayout.SOUND_DEFAULT;
    private boolean beepOn;private int beepSound,beepVol=70,downScope;private int[] downSounds={-1,-1,-1};
    public void setBeep(boolean on,int sound,int vol,int[] downs,int scope){beepOn=on;beepSound=sound;beepVol=vol;downSounds=downs;downScope=scope;}
    public void setSound(boolean on,int route,int engine,int exhaust,int[] vals){soundOn=on;soundRoute=route;soundEngine=engine;soundExhaust=exhaust;soundVals=vals;}
    private String soundValue(int row){
        if(row==SettingsLayout.SOUND_BASS)return SettingsLayout.bassName((int)EngineSound.toneCut)+(EngineSound.bass>0?" *":"");   // *: the hidden 저음 더 is on too
        int v=soundVals[row-SettingsLayout.SOUND_VOLUME];
        if(row==SettingsLayout.SOUND_LEAD)return v==0?UiText.t("끔"):v+" ms";
        if(row>=SettingsLayout.SOUND_LIMITER&&v==0)return UiText.t("끔");
        return v+" %";
    }
    /** 저음 and 음악 중 크게 only touch the engine sound on the music's own output (스피커 자동, EngineSound.SRC). */
    private boolean onMusic(){return soundRoute==0&&EngineSound.place==EngineSound.PLACE_AUTO;}
    /** What cell c (SoundPane) is set to: a choice's place, a slider's value (저음: its step), 1 / 0. */
    int soundAt(SoundPane.Cell c){
        SoundSettings.Row q=SettingsLayout.synth(SettingsLayout.SOUND,c.row);if(q!=null)return SynthSet.vals[q.at];
        switch(c.row){
            case SettingsLayout.SOUND_ON:return !soundOn?0:SettingsLayout.floatSound?2:1;
            case SettingsLayout.SOUND_PLACE:return SettingsLayout.placeIndex(EngineSound.place);
            case SettingsLayout.SOUND_YIELD:return EngineSound.yieldMode;case SettingsLayout.SOUND_BOOST:return EngineSound.boostLevel;
            case SettingsLayout.SOUND_FAST:return EngineSound.fast?1:0;case SettingsLayout.SOUND_LOUD:return EngineSound.loud?1:0;case SettingsLayout.SOUND_LAUNCH:return EngineSound.launch?1:0;
            case SettingsLayout.SOUND_ROUTE:return soundRoute;case SettingsLayout.SOUND_EXHAUST:return soundExhaust;
            case SettingsLayout.SOUND_BASS:return SettingsLayout.bassIndex((int)EngineSound.toneCut);
            case SettingsLayout.SOUND_REV:return RevPreview.held?1:0;}
        return c.row>=SettingsLayout.SOUND_VOLUME&&c.row<=SettingsLayout.SOUND_STEP_LAST?soundVals[c.row-SettingsLayout.SOUND_VOLUME]:0;}
    /** Why a cell does nothing now (greyed, not tapped), null: it works. Never because the sound is off: a preview plays then too. */
    String soundOff(SoundPane.Cell c){
        if(c.type==SoundPane.TAB||c.type==SoundPane.CHIP||c.type==SoundPane.TILE)return null;
        if(c.row==SettingsLayout.SOUND_SYN+SynthSet.PEDAL.at)return SynthSet.pedal(SettingsLayout.soundKind(),soundEngine)?null:"이 엔진에는 안 쓰임";
        switch(c.row){
            case SettingsLayout.SOUND_PLACE:return soundRoute!=0?"출력 경로 기본일 때":null;
            case SettingsLayout.SOUND_FAST:return EngineSound.onMusic&&onMusic()?"음악 스피커에서는 효과 없음":null;
            case SettingsLayout.SOUND_BASS:case SettingsLayout.SOUND_LOUD:return onMusic()?null:"스피커 자동일 때";
            case SettingsLayout.SOUND_LAUNCH:return profile.trans==VehicleProfile.Trans.MT?"자동 변속기만":null;
            case SettingsLayout.SOUND_LEAD:return SettingsLayout.soundKind()==SynthSet.OLD&&SettingsLayout.soundUnused(c.row,soundEngine)?"이 엔진에는 안 쓰임":null;}
        return null;}
    private String[] soundText=new String[0];private int[] soundFor=new int[0];private Object soundTextOf;private String soundLang;
    /** Slider and step values as text, made again only when they change (no allocation in a still frame). */
    private String soundText(SoundPane.Cell[] cs,int i){
        SoundPane.Cell c=cs[i];SoundSettings.Row q=SettingsLayout.synth(SettingsLayout.SOUND,c.row);if(q!=null)return synthValue(q);
        if(soundTextOf!=cs||!UiText.language().equals(soundLang)){soundTextOf=cs;soundLang=UiText.language();soundText=new String[cs.length];soundFor=new int[cs.length];}
        int v=c.row==SettingsLayout.SOUND_BASS?(int)EngineSound.toneCut*2+(EngineSound.bass>0?1:0):soundAt(c);
        if(soundText[i]==null||soundFor[i]!=v){soundFor[i]=v;soundText[i]=soundValue(c.row);}
        return soundText[i];}
    /** 미리듣기 was refused (the car moves, the phone plays the sound): why, in the button until then (VehicleDash.revTap). */
    public String revNote;public long revNoteUntil;
    /** The stored 변속 목표 / 레드라인 are set (not the car's default): their [기본값] chip shows (VehicleDash). */
    public boolean shiftSet,redSet;
    private final float[] defBox=new float[4];
    /** A − / + row's value is not its default: the [기본값] (차임: 끔) chip shows. */
    private boolean stepChanged(int cat,int i){
        if(cat==SettingsLayout.FX)return i==SettingsLayout.FX_CHIME?SpeedChime.kmh>0:i==SettingsLayout.FX_BEEP_VOL?beepVol!=SettingsLayout.BEEP_VOL_DEFAULT:SettingsLayout.fxVol!=SettingsLayout.FX_VOL_DEFAULT;
        if(i==SettingsLayout.RPM_DYNO_MASS)return VirtualDyno.massKg!=VirtualDyno.massDefault();if(i==SettingsLayout.RPM_DYNO_K)return VirtualDyno.kPct!=VirtualDyno.K_DEFAULT;
        return i==SettingsLayout.RPM_SHIFT?shiftSet:i==SettingsLayout.RPM_BEEP?ShiftGuide.beepRpm>0:i==SettingsLayout.RPM_RED?redSet:ColdRpm.rpm!=ColdRpm.DEFAULT;
    }
    private static String screenName(int s){return s>=0&&s<ClusterPicker.COUNT&&(ClusterPicker.missing()&(1L<<s))==0?ClusterPicker.NAMES[s]:"원래 화면";}
    /** False when the shown layout draws its own track controls (the corner album-art button is hidden). */
    public boolean mediaToggleShown(){return !(symmetric&&(isCluster(page)&&clusterRenderer.ownsMediaToggle(page-PAGE_CLASSIC)||more(page)!=null&&more(page).ownsMediaToggle()));}
    /** Body tap on a Cluster layout (taxi meter button and the like); true when it was used. */
    /** 음악 화면 설정's 느리게 / 빠르게 under the finger (이 곡 -1 / +1, 모든 곡 -2 / +2, 0 none) and one step of it (MusicCluster). */
    public int musicHoldDir(float x,float y){return symmetric&&more(page) instanceof MusicCluster?((MusicCluster)more[5]).holdDir(x,y):0;}
    public void musicStep(int d){if(symmetric&&more(page) instanceof MusicCluster)((MusicCluster)more[5]).step(d);}
    /** The phone's 음악 page: a tap as on the car. MISS: not taken; TOOK: taken (lyrics, the gear); -1 / 0 / 1: ◀◀ / ▶·❚❚ / ▶▶
     *  pressed, for the phone to send to the car (CarOutlet "media", issue #11). */
    public int phoneMusicTap(float x,float y){boolean t=clusterTap(x,y);int k=CassetteCluster.consumeKeyCmd();return !t?MISS:k==MusicCluster.TOGGLE?0:k==-1||k==1||k==MusicCluster.RANDOM||k==MusicCluster.REPEAT?k:TOOK;}
    public static final int MISS=-9,TOOK=9;
    /** A 음악 화면 설정 changed (once), and its 가사 글씨: the phone sends them to the car. */
    public static final int MUSIC_SONG=MusicCluster.SONG,MUSIC_ALL=MusicCluster.ALL,MUSIC_SIZE=MusicCluster.SIZE,MUSIC_COLOR=MusicCluster.COLOR;
    /** What was changed since asked last: MusicCluster.SONG, ALL, SIZE, COLOR bits, 0 nothing. */
    public static int musicEdited(){return MusicCluster.takeEdited();}
    public static int lyricSize(){return MusicCluster.lyricSize;}
    /** 가사 전체 화면 (MusicCluster.full), this device's own: whether it is on, whether a tap changed it (once), the body's
     *  height the phone gives it (800 wide). */
    public static boolean musicFull(){return MusicCluster.full;}
    public static void musicFull(boolean on){MusicCluster.full=on;}
    public static boolean musicFullEdited(){boolean e=MusicCluster.fullEdited;MusicCluster.fullEdited=false;return e;}
    public static void musicShape(int bodyH,boolean port){MusicCluster.shape(bodyH,port);}
    /** Where 연결 끊김 goes on the phone's page upright: the position bar's y, 0: nowhere of its own. */
    public float musicBarY(){return symmetric&&more(page) instanceof MusicCluster?((MusicCluster)more[5]).barY():0;}
    public static boolean musicKey(float x,float y){return MusicCluster.key(x,y);}
    public static final String MUSIC_FULL="music_full";
    /** 화면 설명 (Taps): what clusterTap takes on the page on show, from each screen's ClusterKit.taps. */
    public void taps(Taps t){t.w=800+Math.max(0,ClusterKit.ex);t.h=480+ClusterKit.ey;if(!symmetric)return;if(isCluster(page))clusterRenderer.taps(page-PAGE_CLASSIC,t);if(page==PAGE_ECO)eco.taps(t);if(page==PAGE_MANUAL)mtSport.taps(t);
        if(page==PAGE_TACHO)tacho.taps(t);if(more(page)!=null)more(page).taps(t);}
    public boolean clusterTap(float x,float y){return symmetric&&(isCluster(page)&&clusterRenderer.tap(page-PAGE_CLASSIC,x,y)||page==PAGE_ECO&&eco.tap(x,y)||page==PAGE_MANUAL&&mtSport.tap(x,y)||page==PAGE_TACHO&&tacho.tap(x,y)||more(page)!=null&&more(page).tap(x,y));}
    /** The 에코 screen shows (VehicleDash: the fare hold, the coin sound, the frame rate). */
    public boolean ecoShown(){return symmetric&&page==PAGE_ECO;}
    /** 에코 on the phone: a tap's setting key (EcoCluster.phoneTap) or null, and that setting's value now. */
    public String phoneEcoTap(float x,float y){return ecoShown()?eco.phoneTap(x,y):null;}
    public static boolean ecoSetting(String key){return "eco_coins".equals(key)?EcoCluster.coins:"eco_vsavg".equals(key)?EcoCluster.vsAvg:EcoCluster.l100;}
    /** The 에코 car images (the phone reads them from its assets: no res/raw there); false while they are missing. */
    public static boolean ecoCar(){return EcoCluster.CAR!=null;}
    public static void ecoCar(android.graphics.Bitmap car,android.graphics.Bitmap paint){EcoCluster.CAR=car;EcoCluster.PAINT=paint;}
    /** The 출력·토크 screen shows (VehicleDash: the hold that clears the curve, the frame rate). */
    /** 음악: a crossfade, a title sliding in or the shift flash (MusicCluster.moving): the page draws faster just then. */
    boolean deckMoving(){return deck().moving();}
    public boolean musicMoving(){return symmetric&&more(page) instanceof MusicCluster&&((MusicCluster)more[5]).moving();}
    public boolean powerShown(){return symmetric&&more(page) instanceof PowerCluster;}
    /** 레트로 9종's style (the car's, RemoteConfig): the phone's upright placement follows it. */
    public static int retroStyle(){return RetroCluster.validStyle(RetroCluster.style);}
    /** The RPM screen's look (TachoCluster, the car's via RemoteConfig): the phone's upright placement follows it. */
    public static int tachoStyle(){return TachoCluster.validStyle(TachoCluster.style);}
    /** 넘긴 하위 페이지 (owner 12-13): the screens that keep a look or tab, and the setting each is kept in. */
    public static final int[] LOOK_SCREENS={ClusterPicker.TACHO,ClusterPicker.RETRO8,ClusterPicker.ANALOG,ClusterPicker.POWER,ClusterPicker.MAINT,
        ClusterPicker.CLASSIC,ClusterPicker.NIGHT,ClusterPicker.NEON,ClusterPicker.MANUAL,ClusterPicker.APEX,ClusterPicker.TAXI,ClusterPicker.BOOST,ClusterPicker.CIRCUIT,ClusterPicker.NAMP,ClusterPicker.CASSETTE,ClusterPicker.TRIPLE,ClusterPicker.CARAUDIO};
    private static final String[] LOOK_KEYS={"tacho_style","retro_style","analog_look","power_view","maint_tab","classic_look","night_look","neon_look","lambda_look","apex_look","taxi_look","boost_look","circuit_look","namp_look","cassette_needles","triple_look","audio_look"};   // cassette_needles (0 music, 1 pedal and boost, + 2 x the deck): the car's own, the phone has no music signal; circuit_look stays off CarOutlet.SYNC: the phone has no GPS position for either view
    /** The setting that keeps screen s's look or tab (ClusterPicker id), null for none. */
    public static String lookKey(int s){for(int i=0;i<LOOK_SCREENS.length;i++)if(LOOK_SCREENS[i]==s)return LOOK_KEYS[i];return null;}
    /** The number look(s) gives for screen s's look dot i (클래식: its kept numbers are not in the dots' order). */
    public static int lookAt(int s,int i){return s==ClusterPicker.CLASSIC?i<ClusterRenderer.CLASSIC_IDS.length?ClusterRenderer.CLASSIC_IDS[i]:-1:i;}
    /** The look or tab screen s shows now (에코: its left panel, for the phone's previews). */
    public static int look(int s){
        switch(s){case ClusterPicker.TACHO:return tachoStyle();case ClusterPicker.RETRO8:return retroStyle();case ClusterPicker.ANALOG:return AnalogCluster.style;
            case ClusterPicker.POWER:return PowerCluster.view;case ClusterPicker.MAINT:return MaintenanceCluster.tab;case ClusterPicker.CLASSIC:return ClusterRenderer.validClassic(ClusterRenderer.classic);
            case ClusterPicker.NIGHT:return NightCluster.validStyle(NightCluster.style);
            case ClusterPicker.NEON:return NeonCluster.validStyle(NeonCluster.style);case ClusterPicker.MANUAL:return LambdaCluster.validStyle(LambdaCluster.style);
            case ClusterPicker.ECO:return EcoCluster.coins?1:0;case ClusterPicker.APEX:return ApexCluster.look();case ClusterPicker.TAXI:return TaxiCluster.validStyle(TaxiCluster.style);case ClusterPicker.BOOST:return BoostCluster.validStyle(BoostCluster.style);case ClusterPicker.CIRCUIT:return CircuitCluster.style;case ClusterPicker.NAMP:return NAmpCluster.look();case ClusterPicker.CASSETTE:return CassetteCluster.look();case ClusterPicker.TRIPLE:return TripleCluster.validStyle(TripleCluster.style);case ClusterPicker.CARAUDIO:return CarAudioCluster.look();default:return 0;}
    }
    /** 카오디오's displays of one deck only, kept as audio_own beside audio_look (put back after it): the car's own, not in CarOutlet.SYNC. */
    public static final String AUDIO_OWN="audio_own";
    public static int audioOwn(){return CarAudioCluster.own();}
    public static void audioOwn(int v){CarAudioCluster.own(v);}
    /** The phone's 표시 in 카오디오 (CarAudioCluster.PHONE): this phone's own, never sent. */
    public static final String AUDIO_SHOW="audio_show";
    public static int audioShow(){return CarAudioCluster.phoneShow;}
    public static void audioShow(int v){CarAudioCluster.phoneShow=v<0||v>=CarAudioCluster.PHONE.length?0:v;}
    /** The first start of a phone app with it: phone 2.61 showed audio_look's display, so one picked other than the deck's first stays. */
    public static int audioShowFrom(Object look){return look instanceof Integer?CarAudioCluster.phoneFrom((Integer)look):0;}
    public static boolean audioShowEdited(){boolean e=CarAudioCluster.showEdited;CarAudioCluster.showEdited=false;return e;}
    /** Puts back a kept look or tab (the car's settings at start, the phone's copy of them); out of range = the first. */
    public static void look(int s,int v){
        switch(s){case ClusterPicker.TACHO:TachoCluster.style=TachoCluster.validStyle(v);break;case ClusterPicker.RETRO8:RetroCluster.style=RetroCluster.validStyle(v);break;
            case ClusterPicker.ANALOG:AnalogCluster.style=v;break;case ClusterPicker.POWER:PowerCluster.view=v<0||v>=PowerCurve.TABS?0:v;break;
            case ClusterPicker.MAINT:MaintenanceCluster.tab=MaintenanceCluster.validTab(v);break;case ClusterPicker.CLASSIC:ClusterRenderer.classic=ClusterRenderer.validClassic(v);break;
            case ClusterPicker.NIGHT:NightCluster.style=NightCluster.validStyle(v);break;
            case ClusterPicker.NEON:NeonCluster.style=NeonCluster.validStyle(v);break;case ClusterPicker.MANUAL:LambdaCluster.style=LambdaCluster.validStyle(v);break;case ClusterPicker.APEX:ApexCluster.look(v);break;case ClusterPicker.TAXI:TaxiCluster.style=TaxiCluster.validStyle(v);break;case ClusterPicker.BOOST:BoostCluster.style=BoostCluster.validStyle(v);break;case ClusterPicker.CIRCUIT:CircuitCluster.style=CircuitCluster.validStyle(v);break;case ClusterPicker.NAMP:NAmpCluster.look(v);break;case ClusterPicker.CASSETTE:CassetteCluster.look(v);break;case ClusterPicker.TRIPLE:TripleCluster.style=TripleCluster.validStyle(v);break;case ClusterPicker.CARAUDIO:CarAudioCluster.look(v);break;default:}
    }
    /** 모습 one on for the page on show (the phone's tap beside a control: dir -1 the left half, +1 the right); false = no looks. */
    public boolean lookStep(int dir){
        return symmetric&&(isCluster(page)&&clusterRenderer.step(page-PAGE_CLASSIC,dir)||page==PAGE_MANUAL&&mtSport.lookStep(dir)||page==PAGE_TACHO&&tacho.lookStep(dir)||more(page)!=null&&more(page).lookStep(dir));
    }
    /** The open screen's own tab again: the next deck where the screen has decks (ClusterKit.tabAgain). */
    boolean tabAgain(){ClusterKit k=isCluster(page)?clusterRenderer.kit(page-PAGE_CLASSIC):more(page);return symmetric&&k!=null&&k.tabAgain();}
    /** A tap at x, y (car body px) on the page on show is one of its own controls (the Λ, the taxi button), not a look step. */
    public boolean lookControl(float x,float y){
        return symmetric&&(isCluster(page)&&clusterRenderer.control(page-PAGE_CLASSIC,x,y)||page==PAGE_MANUAL&&mtSport.control(x,y)||more(page)!=null&&more(page).control(x,y));
    }
    /** 택시: the meter's control at x, y (car body px) for the phone to send ("button", "receipt"), or null. */
    public static String taxiControl(float x,float y){return ClusterRenderer.TAXI.which(x,y);}
    /** 람다's "targets always at full strength" (the Λ tap), for the phone to send. */
    public static boolean lambdaDownAlways(){return LambdaCluster.downAlways;}
    /** Sets the RPM look (the phone's tap, sent to the car as tacho_style). */
    public static void tachoStyle(int s){TachoCluster.style=TachoCluster.validStyle(s);}
    /** The 출력·토크 tab on show (4 = 휠 다이노), -1 when another screen. */
    public int powerView(){ClusterKit k=more(page);return symmetric&&k instanceof PowerCluster?((PowerCluster)k).view:-1;}
    private final HeaderTabs header=new HeaderTabs();
    /** The tab strip VehicleDash hit-tests and scrolls; the same instance draws it. */
    public HeaderTabs header(){return header;}
    private final DriveStats stats=Example.on()?Example.stats():CarEngine.stats;   // the engine's: runs are recorded on its tick, whatever is drawn
    /** Session records (CarEngine's, fed on its tick whatever is on screen). */
    public DriveStats stats(){return stats;}
    private boolean symmetric;
    private int page;
    private LapTimer lap;   // the car's (VehicleDash); none on the phone and in previews
    private GraphLayout graphLayout;
    private GaugeLayout gaugeLayout;
    private OverviewLayout overviewLayout=new OverviewLayout();
    /** The header clock on the 12-hour clock ("4:52 PM") instead of the 24-hour one; held to change (VehicleDash keeps it). */
    public boolean clock12;
    private long clockMinute=Long.MIN_VALUE;
    private boolean clockWas12;
    private String clockText="",clockMark="";
    /** Reads the time once a minute (and when the form changes): clockText the digits, clockMark "AM" / "PM" or nothing. */
    private void clock(){
        long now=System.currentTimeMillis(),minute=now/60000;
        if(minute==clockMinute&&clock12==clockWas12)return;
        clockMinute=minute;clockWas12=clock12;
        java.util.Calendar at=java.util.Calendar.getInstance();at.setTimeInMillis(now);   // the unit's own time zone, as before
        int hour=at.get(java.util.Calendar.HOUR_OF_DAY);
        clockText=HeaderClock.digits(hour,at.get(java.util.Calendar.MINUTE),clock12);clockMark=HeaderClock.mark(hour,clock12);
    }
    private static final String[] DIGIT={"0","1","2","3","4","5","6","7","8","9"};
    /** Digits and mark side by side on one baseline in the clock's cell, the mark the smaller: the 24-hour text centred,
     *  the 12-hour text against the cell's right end (HeaderClock.textLeft). Every digit is drawn in the middle of a
     *  slot as wide as the face's widest digit (the unit's Mobis Bold has a narrow "1"; the colon keeps its own width),
     *  and a one-digit hour leaves its first slot empty (HeaderClock.lead): the colon and the minutes stand where they
     *  stood whatever the digits. The mark's slot is as wide as the wider of AM and PM, for the same reason. */
    private void drawClock(Canvas c){
        boldFace=CLOCK_FACE;try{clockDigits(c);}finally{boldFace=null;}
    }
    /** The clock's face: the font of 설정 → 글꼴, not B's thin digits. sans-serif-light is Roboto Light under the factory
     *  font, so there the clock alone was not in the unit's Mobis (issue 15). */
    private static final Typeface CLOCK_FACE=Typeface.DEFAULT;
    /** Stands in for the bold face while set (B: the thin face for the cards' numbers). */
    private Typeface boldFace;
    private void clockDigits(Canvas c){
        float slot=0;for(String d:DIGIT)slot=Math.max(slot,textWidth(d,HeaderClock.SIZE,true));
        float colon=textWidth(":",HeaderClock.SIZE,true),dw=HeaderClock.digitsWidth(slot,colon);
        float mw=clockMark.length()==0?0:Math.max(textWidth("AM",HeaderClock.MARK_SIZE,true),textWidth("PM",HeaderClock.MARK_SIZE,true));
        float k=HeaderClock.fit(dw,mw,HeaderClock.cell(clock12)),gap=mw>0?HeaderClock.GAP*k:0,x=HeaderClock.textLeft(dw*k+gap+mw*k,clock12);
        float base=HeaderClock.baseline(HeaderClock.SIZE*k),size=HeaderClock.SIZE*k;   // the digits in the middle of the bar; the mark stands on the same line
        float at=x+HeaderClock.lead(clockText)*slot*k;
        for(int i=0;i<clockText.length();i++){
            char ch=clockText.charAt(i);
            if(ch==':'){text(c,":",at,base,size,WHITE,true);at+=colon*k;continue;}
            String d=ch>='0'&&ch<='9'?DIGIT[ch-'0']:String.valueOf(ch);
            text(c,d,at+(slot*k-textWidth(d,size,true))/2,base,size,WHITE,true);at+=slot*k;
        }
        if(mw>0)text(c,clockMark,x+dw*k+gap,base,HeaderClock.MARK_SIZE*k,WHITE,true);
    }
    /** 설정 → 언어 · 단위 → 상단 바 로고 (default off, 2026-12-01): the old "i30 PD" logo back at the bar's left end, and
     *  the clock moves to the strip's right end, before the list button, where it stood before 2026-11-28 (HeaderTabs.logoLayout). */
    public static volatile boolean headerLogo;
    /** With headerLogo: the Hyundai N emblem instead of "i30 PD" (2026-12-08; 끔 -> i30 PD -> N). Saved as its own
     *  "header_logo_n", so "header_logo" alone still means i30 PD to an older build and to the phone app. */
    public static volatile boolean headerLogoN;
    /** The logo as it was drawn before 2026-11-28: two slanted bars, red and blue, and "i30 PD". */
    private void drawLogo(Canvas h){
        if(headerLogoN){drawN(h);return;}
        String s=logoText();if(s.isEmpty())return;   // a car not in CarModel.NAMES: the cell stays empty
        stroke(h,19,16,13,35,RED,4);stroke(h,27,16,21,35,BLUE,4);
        text(h,s,LOGO_X,33,logoSize(s),WHITE,true);
    }
    /** The logo's words (owner 12-22): the car's short name from CarModel, "i30 PD" on the PD; "" = not known. */
    public static String logoText(){return UiText.t(CarModel.current().logo);}
    /** LOGO_SIZE, smaller only when the words would pass LOGO_MAX ("i30 PD" is about 70 px: as before). */
    private float logoSize(String s){paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(LOGO_SIZE);float w=NumText.width(s,paint);return w>LOGO_MAX?LOGO_SIZE*LOGO_MAX/w:LOGO_SIZE;}
    private static final float LOGO_X=36,LOGO_SIZE=23,LOGO_PAD=8,LOGO_MAX=150;
    private Typeface logoFace;private String logoFor;private float logoW=HeaderTabs.LOGO_W;
    /** The "i30 PD" logo's cell: its text in the bold face in use plus LOGO_PAD, never under LOGO_W (owner 12-10: with a wide
     *  font, 설정 → 글꼴, its "D" reached the ◀ zone). Measured only when the face changes (the unit reads the system font at boot). */
    private float logoW(){
        String s=logoText();
        if(logoFace!=Typeface.DEFAULT_BOLD||!s.equals(logoFor)){logoFace=Typeface.DEFAULT_BOLD;logoFor=s;float size=logoSize(s);paint.setTypeface(logoFace);paint.setTextSize(size);
            logoW=Math.max(HeaderTabs.LOGO_W,(float)Math.ceil(LOGO_X+NumText.width(s,paint)+LOGO_PAD));}
        return logoW;
    }
    /** The N emblem, traced from the badge (820 x 335 there, 1 = its height here): the shadow, the white N, the red slit in its
     *  dark outline (always red, not themed). Shadow in MUTED, not the badge's black: on the dark bar black is gone. Built once; the header is a cached bitmap. */
    private static final float N_H=30,N_W=N_H*820/335f;
    private static final Path[] N_LOGO=nLogo();
    private static Path[] nLogo(){
        int[][] p={
            {868,167,970,167,828,472,638,472,585,460,557,450,538,440,510,420,487,400,465,380,440,360,424,350,403,340,380,338,375,318,450,335,700,330,760,250},   // shadow
            {295,175,360,175,415,190,451,210,486,240,520,280,548,310,560,316,628,170,680,170,690,137,862,137,711,465,640,465,592,450,567,440,535,420,511,400,490,380,
             468,360,445,340,432,330,414,320,395,315,375,320,369,330,310,463,162,463},   // white N
            {628,170,692,170,628,318,612,336,588,333,566,328,566,312},   // outline round the slit
            {636,176,683,176,620,312,608,328,588,326,572,322,574,310}};  // red slit
        Path[] r=new Path[p.length];
        for(int i=0;i<p.length;i++){Path a=new Path();for(int j=0;j<p[i].length;j+=2){float x=(p[i][j]-150)/335f,y=(p[i][j+1]-137)/335f;if(j==0)a.moveTo(x,y);else a.lineTo(x,y);}a.close();r[i]=a;}
        return r;
    }
    private void drawN(Canvas h){drawN(h,paint,(HeaderTabs.LOGO_W-N_W)/2,(52-N_H)/2,N_H);}
    /** The N emblem with its left top at x, y, hh high (N_W/N_H wide per height): the header's, and the phone app's bar (PhoneBar). */
    static void drawN(Canvas h,Paint paint,float x,float y,float hh){
        int[] col={MUTED,WHITE,0xff090b0c,RED};
        h.save();h.translate(x,y);h.scale(hh,hh);
        for(int i=0;i<N_LOGO.length;i++){paint.setColor(i==3?RED:T(col[i]));h.drawPath(N_LOGO[i],paint);}
        h.restore();
    }   // the slit stays red in every theme (owner 12-08)
    static final float N_ASPECT=N_W/N_H;
    public void setArtwork(Bitmap value){artwork=value;ClusterKit.artwork=value;}
    public void setGaugeLayout(GaugeLayout value){gaugeLayout=value;}
    public void setGraphLayout(GraphLayout value){graphLayout=value;}
    public void setSymmetric(boolean value){symmetric=value;}
    /** Performance and race are variants of the symmetric page (symmetric must also be set), so every other tab check stays as is. */
    public void setPage(int value){
        page=value;
    }
    // 진입 연출 (from upstream af19dfe3 · 4236b2ea · f67af01f PageCeremony; every screen 12-14): once on arriving, 1.1 s (드래그 1.4).
    /** Starts screen s's entrance (VehicleDash, on arriving from another screen). 내 차 and 네온 드라이브 are views of their own: none. */
    public void enter(int s){if(!screenFx||ownView(s-ClusterPicker.F1))motion.cancelEntry();else motion.enter(s);}
    /** 화면 전환 효과 (owner 12-18, pit_vehicle_ui screen_fx, off by default since 12-18): off = the new screen at once, no entrance. */
    public static volatile boolean screenFx=false;
    /** The last draw's parts (ns): the header strip, and the still layer when it was made. For VehicleDash's FIRST line. */
    long tHead,tStill;
    /** The last draw baked a still layer (drawStill): a one-off cost VehicleDash leaves out of its frame pace (drawCost). */
    public boolean baked;
    public void cancelEntry(){motion.cancelEntry();}
    /** An entrance is under way (VehicleDash draws faster meanwhile). */
    public boolean entering(){return motion.entering(screen(cluster));}
    private final DashMotion motion=new DashMotion();private final PageCeremony ceremony=new PageCeremony();
    /** The 드래그 screen (its start tones: VehicleDash plays the cue it sets). */
    public DragCluster drag(){return (DragCluster)clusterRenderer.kit(ClusterPicker.DRAG-ClusterPicker.CLASSIC);}
    /** 드래그's baked tree on the phone: its own assets (assets/drag, 2x), and read now for a preview drawn once. */
    public static void treeArt(android.content.res.AssetManager a){DragCluster.PHONE=a;Dial3d.PHONE=a;}   // and 클래식 입체's (assets/dial3d)
    public void treeNow(){drag().readNow();}
    void pauseDrag(){DragCluster d=drag();if(d!=null)d.pause();}
    /** 드래그's 측정 준비 · 취소, its notice already answered: on the phone's page (its own window asks), and on the car's screen when the phone's was pressed. */
    public void dragArm(boolean on){drag().arm(on);}
    public boolean dragArmed(){return drag().armed();}
    /** 8비트 · 아케이드: a media key pressed on the phone (-1 ◀◀, 0 ▶/❚❚, 1 ▶▶, sent to the car), lit as on the car. */
    public void pixelPress(int screen,int cmd){((PixelCluster)clusterRenderer.kit(screen-ClusterPicker.CLASSIC)).press(cmd);}
    private ClusterKit entryKit(int s){return s==ClusterPicker.RETRO8?more[3]:s==ClusterPicker.TRIPLE?more[10]:s==ClusterPicker.DRAG||s==ClusterPicker.CASSETTE?clusterRenderer.kit(s-ClusterPicker.CLASSIC):null;}
    public void setLap(LapTimer timer){lap=timer;}
    public void setOverviewLayout(OverviewLayout value){if(value!=null)overviewLayout=value;}
    /** 전체 조망 편집 (owner 12-13): each card veiled with its two chips (hide, size), empty places outlined; ovDrag the card
     *  being dragged (-1 none). ovList: the 항목 list over the page (the car's; the phone opens its own list). */
    public boolean ovEdit,ovList;public int ovDrag=-1;
    public OverviewLayout overviewLayout(){return overviewLayout;}
    private static final String[] PREFIX={"엔진 RPM","오일 온도","냉각수 온도","앞 왼쪽 휠","앞 오른쪽 휠","뒤 왼쪽 휠","뒤 오른쪽 휠","속도 km/h","현재 기어","스로틀 %","브레이크 압력 bar","횡가속","종가속","조향각","외기 온도","출력 (계산)","토크 (계산)","부스트 (계산)","앞 왼쪽 공기압","앞 오른쪽 공기압","뒤 왼쪽 공기압","뒤 오른쪽 공기압","TCS","ESC","ABS","배터리 SOC","배터리 전압","조향 속도","e-LSD 수치","흡기 온도"};
    private int index(String prefix){for(int i=0;i<PREFIX.length;i++)if(PREFIX[i].equals(prefix))return i;return -1;}
    private String value(String prefix){return value(index(prefix));}
    private String value(int i){
        if(i==8){Telemetry.Sample sel=samples[Telemetry.GEAR_SELECTOR];return Telemetry.gearText(samples[8].valid?samples[8].value:Float.NaN,sel.valid?sel.value:Float.NaN,profile);}   // P / R / N like the other pages: a DCT's gear is not valid there
        if(i<0||i>=samples.length||!samples[i].valid)return "—";
        if(i==Telemetry.GRADE||i==Telemetry.BAT_CURRENT||i==Telemetry.BAT_TEMP||i==Telemetry.ODOMETER)return Tiles.text(i,Telemetry.displayValue(i,samples[i].value));
        return Telemetry.format(i==Telemetry.TORQUE?Telemetry.torqueFormat():i==0||i==7||i==Telemetry.POWER||(i>=Telemetry.TPMS_FL&&i<=Telemetry.BAT_SOC)||i==Telemetry.STEERING_SPEED?"%.0f":i==11||i==12?"%+.2f":i==13?"%+.1f":i==17||i==Telemetry.BAT_VOLTAGE?"%.2f":"%.1f",i==0?RpmText.step(samples[i].value):Telemetry.displayValue(i,samples[i].value));}
    private float numeric(String prefix){int i=index(prefix);return i>=0&&i<samples.length&&samples[i].valid?Telemetry.displayValue(i,samples[i].value):0;}
    private boolean changed(String prefix){int i=index(prefix);return i>=0&&i<samples.length&&samples[i].changed;}
    // Signals past the PREFIX list (e.g. THROTTLE_POS) are read by index.
    private String valueAt(int i){if(i<0||i>=samples.length||!samples[i].valid)return "—";return Fmt.f("%.1f",Telemetry.displayValue(i,samples[i].value));}
    private float numericAt(int i){return i>=0&&i<samples.length&&samples[i].valid?Telemetry.displayValue(i,samples[i].value):0;}
    // Accelerator pedal (signal 9, PV_AV_CAN) is how deep the pedal is pressed; the throttle plate
    // (THROTTLE_POS, TPS) is the actual valve opening. Both are shown; the bar tracks the pedal.
    private void accelThrottle(Canvas c,int x,int width){
        String lab=UiText.t("가속 · 스로틀");text(c,lab,x,415,11,MUTED,true);float lx=Math.max(66,widths.width(lab,paint)+8);   // the bar clear of the keys under it (y 436), the value of its name
        fitted(c,valueAt(9)+" / "+valueAt(Telemetry.THROTTLE_POS)+" %",x+lx,417,18,width-lx,WHITE);
        box(c,x,426,x+width,432,LINE);
        float fraction=Math.max(0,Math.min(1,Glide.bar(9,numericAt(9))/100));
        if(fraction>0)box(c,x,426,x+width*fraction,432,BLUE);
    }
    public void draw(Canvas c,int width,int height,boolean cluster,Telemetry model,long now){
        draw(c,width,height,cluster,model,now,0);
    }
    public void draw(Canvas c,int width,int height,boolean cluster,Telemetry model,long now,int target){
        draw(c,width,height,cluster,model,now,target,false,null);
    }
    private Telemetry.Sample[] own=new Telemetry.Sample[0];
    /** 마지막 화면 (LastShot): this draw shows the page as it opens before any car value ('—'), for the next start's picture. */
    public boolean blank;
    public void draw(Canvas c,int width,int height,boolean cluster,Telemetry model,long now,int target,boolean media,MediaState.Snapshot track){
        mediaPage=cluster && media;raceMedia=media;music=track;baked=false;tStill=0;
        frameTime=now;thModel=model;ClusterKit.clock12=clock12;Look.sync(DayNight.HOLD.night);   // B 밤: the car's night (judged by VehicleDash before its fade) or the 야간 theme
        // the engine's tick (CarEngine) took the snapshot and judged it; its last one up to CarEngine.STALE_MS; without one (host previews, the engine stopped) the judging alone
        CarEngine.CarState st=blank?CarEngine.judge(LastShot.blank(),model.profile(),target,now):CarEngine.fresh(now)?CarEngine.state:null;   // 마지막 화면: no car value (the trips not counted)
        if(st==null){st=CarEngine.judge(model.snapshot(now),model.profile(),target,now);ClusterRenderer.meters(st.samples,st.profile,now);}
        if(own.length!=st.samples.length)own=st.samples.clone();else System.arraycopy(st.samples,0,own,0,own.length);
        samples=own;profile=st.profile;layerCar=profile;layerTarget=target;   // a copy (one array, every frame's): Glide below changes the rpm in it
        ClusterKit.snapAt=st.at;ClusterKit.driving=samples.length>7&&samples[7].valid&&samples[7].value>0;   // 모습: two taps while moving (M2)
        Glide.rpm(samples,st.at,now);Glide.bars(samples,st.at,now);   // what is drawn from here on (the trip counts take the samples as they came, on the engine's tick)
        // The profile's range, so the "목표" label shows the target the cue really uses (a diesel's is 2100-4700).
        shiftTarget=st.shiftTarget;cue=st.cue;ClusterKit.shiftCue=st.cue;ColdRpm.shown=st.cold;
        c.save();c.scale(width/800f,height/480f);
        if(picker&&editing&&settingsCat==SettingsLayout.FLOAT&&pickSlot<0&&floatEdit==SettingsLayout.REAL_SHEET&&real!=null){drawFloatReal(c);c.restore();return;}   // the whole screen: nothing under it is drawn
        if(realMap!=null||realWin!=null)realDrop();
        boolean behind=picker;   // the screen list and the settings: the page under them is a still picture (settingsBackdrop)
        this.cluster=cluster;int still=behind||mediaPage?0:stillPage(media);
        chrome(c,width,height,cluster,!behind&&still==0&&!TachoCluster.clear());   // a still page carries the background in its bitmap
        if(behind)settingsBackdrop(c,width,height,cluster,model,now,media);
        else{backdropKey=0;
            // 진입 연출: the face settles (scale / slide) and its trim lights once; values are live from the first frame
            int scr=screen(cluster);boolean in=motion.advance(scr,frameTime);float ph=in?motion.phase():1;
            ClusterKit ek=in?entryKit(scr):null;if(ek!=null)ek.entryPhase=ph;
            if(in)ceremony.begin(c,scr,ph);
            try{if(still!=0)drawStill(c,width,height,still,cluster,model,now,media);else drawPage(c,cluster,model,now,media);}
            finally{if(in)ceremony.finish(c,scr,ph,RetroCluster.style,gaugeLayout,overviewLayout,ApexCluster.panel);if(ek!=null)ek.entryPhase=1;}}
        if(picker){tbtShown=false;drawPicker(c,screen(cluster));}
        else if(blank){/* 마지막 화면: the page alone (no track notice, guidance or banner of that moment) */}
        else{   // the track notice, then the navigation's next turn over every page but 게이지 and 그래프 (2026-12-04: in one else-if chain the turn's branch hid the notice everywhere but on 게이지)
            if(graphLayout==null&&!mediaPage && music!=null && music.notice && !showsMusic())drawMedia(c,true);
            if(graphLayout==null&&gaugeLayout==null){drawTbt(c,Tbt.current(frameTime));drawWxBand(c);}
            else{tbtShown=false;tbtBig=false;}   // not drawn here: nothing for tbtHit to take taps for
        }
        if(cluster&&!picker&&gaugeLayout==null&&graphLayout==null&&mediaToggleShown()&&!(tbtBig&&tbtShown))drawArtworkToggle(c);   // not over the big guidance view (12-17: it hid 누르면 닫기; the view takes the taps there anyway)
        if(ovEdit&&overviewShown())drawOvEdit(c);
        sidesDrawn=laneSides(st,now);if(sidesDrawn>0&&!picker&&!ownView(page)&&!model.rearCamera())drawSides(c,sidesDrawn);
        if(!blank){String mb=maintBanner;boolean mt=bannerMaint;   // 정비 reminder: 6 s from the first frame it can be seen (not over the list, the camera or 내 차 / 네온 드라이브); a tap opens 정비 (VehicleDash)
         boolean seen=!model.rearCamera()&&!ownView(page)&&(!picker||!mt);   // a short notice (VehicleDash.say, was a toast): 4 s, over the list too
         if(mb!=null&&maintBannerUntil==0&&seen)maintBannerUntil=frameTime+(mt?6000:4000);
         if(seen&&mb!=null&&frameTime<maintBannerUntil){boolean was=b(true);   // B: a face, no frame; the reminder a warning's amber tint and ink
            round(c,16,BANNER_T,784,BANNER_B,Look.R_BTN,mt?chipFace(false,true):Look.S2);
            fitted(c,mb,32,BANNER_T+28,18,736,mt?MAINT_AMBER:WHITE);bBack(was);}}
        c.restore();
    }
    // ---- still pages (2026-12-05): the race page draws what does not move (panels, captions, units, unlit blocks) once into
    // a bitmap with the background, made again when its key changes (theme, profile, tiles, size, font), and each frame only
    // what moves over it. Car logs: the race page drew 26 ms a frame (15 fps by the pace rule), ~250 draw calls of which half
    // never change. trim() lets it go.
    private Bitmap stillBmp;private int stillKey;
    /** Which page keeps a still layer now (0 = none, drawn whole): the race page without its music panel. */
    /** Off while /sdcard/i30pd_nostill exists (looked at when the car data starts, VehicleDash.engine): the car's A/B. */
    public static volatile boolean stillOn=true;
    private boolean cluster;   // the last draw's
    private int stillPage(boolean media){
        if(!stillOn||graphLayout!=null||PlateKit.port||ClusterKit.ex!=0||ClusterKit.ey!=0)return 0;
        if(gaugeLayout!=null)return 4;
        if(!symmetric)return media||cluster?0:3;   // 전체 조망 (drawDashboard)
        if(page==PAGE_RACE&&!media)return 1;
        if(page==PAGE_CLASSIC)return 2;   // 클래식 (ClusterRenderer layout 0)
        return plated()!=null?5:0;
    }
    /** The page on show when it is one of PlateKit's (퍼포먼스, 기록, 쇼, 엔진, 워프), else null. */
    private PlateKit plated(){
        ClusterKit k=isCluster(page)?clusterRenderer.kit(page-PAGE_CLASSIC):null;
        return page==PAGE_PERFORMANCE?performanceRenderer:page==PAGE_RECORDS?recordsRenderer:page==PAGE_SHOW?showRenderer:k instanceof PlateKit?(PlateKit)k:null;
    }
    private void drawStill(Canvas c,int width,int height,int which,boolean cluster,Telemetry model,long now,boolean media){
        if(which==3&&!ovEdit)keepPeaks(now);
        float odd=samples[Telemetry.CLUTCH_ODD].valid?samples[Telemetry.CLUTCH_ODD].value:Float.NaN,even=samples[Telemetry.CLUTCH_EVEN].valid?samples[Telemetry.CLUTCH_EVEN].value:Float.NaN;
        int k=bodyKey*31+which;k=k*31+width;k=k*31+height;k=k*31+Theme.current().id.hashCode();k=k*31+Theme.modeAccent();k=k*31+Look.key();   // B 낮 · 밤
        k=k*31+(which==1?raceRenderer.stillKey(profile,!(Float.isNaN(odd)&&Float.isNaN(even))):which==2?clusterRenderer.stillKey(profile):which==3?overviewKey():which==4?gaugeRenderer.stillKey(gaugeLayout,profile):plated().stillKey(profile,samples,stats)*31+page);
        if(k==0)k=1;
        boolean lit=which==5&&page==PAGE_SHOW;   // its edge light lies under its faces: their ground stays clear
        if(stillBmp==null||k!=stillKey){long t0=System.nanoTime();
            stillBmp=canvasBitmap(stillBmp,width,height);
            boolean disk=which!=3&&which!=4;String n="p"+page+"-"+look(page+ClusterPicker.F1);   // 전체 조망 has the peaks in it, 게이지 is edited: drawn
            if(!disk||!ClusterKit.stored(stillBmp,n,k)){
            Canvas b=new Canvas(stillBmp);b.scale(width/800f,height/480f);
            if(!lit){cellRect.set(0,0,800,480);b.drawBitmap(body,null,cellRect,null);}
            boolean frozen=which==3&&ovEdit;   // 편집: the whole page with its veil and chips in the one bitmap, made again on each change
            layer(frozen?RaceRenderer.ALL:RaceRenderer.STILL);try{drawPage(b,cluster,model,now,media);}finally{layer(RaceRenderer.ALL);}
            if(disk)ClusterKit.store(stillBmp,n,k);}
            stillKey=k;baked=true;tStill=System.nanoTime()-t0;
        }
        if(lit){showRenderer.layer=PlateKit.UNDER;showRenderer.draw(c,samples,stats,frameTime,profile);}
        // below the header only (2026-12-06): chrome() drew the header first, and the whole bitmap (its background) covered it
        c.save();c.clipRect(0,52,800,480);cellRect.set(0,0,800,480);c.drawBitmap(stillBmp,null,cellRect,null);c.restore();
        if(which==3&&ovEdit)return;   // 편집: the values wait (parked, editing); nothing drawn over the bitmap
        layer(RaceRenderer.LIVE);try{drawPage(c,cluster,model,now,media);}finally{layer(RaceRenderer.ALL);}
    }
    /** What 전체 조망's still layer depends on: each card's place, style and title, the profile, the face and colours. */
    private int overviewKey(){
        int k=overviewShape(overviewLayout,profile);k=k*31+System.identityHashCode(Typeface.DEFAULT);k=k*31+overviewLayout.gen;k=k*31+ovPeakGen;k=k*31+(ovEdit?1:0);k=k*31+ovDrag;
        int[] cs={PANEL,LINE,BLUE,RED,MUTED};for(int x:cs)k=k*31+T(x);k=k*31+Look.key()+11;k=k*31+(batFour()?batRef()?2:1:0);
        return k;
    }
    /** Its cards alone (place, size, style, title): the same number in every run, for the kept previews (screenKey) too. */
    private static int overviewShape(OverviewLayout overviewLayout,VehicleProfile profile){
        int k=profile.trans.ordinal();
        for(int slot=0;slot<overviewLayout.count();slot++){int i=overviewLayout.signalAt(slot);k=k*31+i;
            if(overviewLayout.grouped(i))continue;boolean head=overviewLayout.headline(i);k=k*31+overviewLayout.style(i)+(head?100:0);
            k=k*31+Float.floatToIntBits(overviewLayout.left(i)+3*overviewLayout.top(i)+7*overviewLayout.width(i)+11*overviewLayout.height(i));
            k=k*31+(head?HEAD[overviewLayout.headIndex(i)]:UiText.t(Telemetry.name(i))).hashCode()+Telemetry.UNITS[i].hashCode();}
        return k;
    }
    private boolean spP(){return stillLayer!=RaceRenderer.LIVE;}
    /** 전체 조망 is the page on show (not under the list or the settings). */
    public boolean overviewShown(){return !symmetric&&!cluster&&!mediaPage&&!picker&&graphLayout==null&&gaugeLayout==null;}
    private boolean lpP(){return stillLayer!=RaceRenderer.STILL;}
    /** The pass under way (RaceRenderer.ALL / STILL / LIVE), for every renderer that keeps layers. */
    private int stillLayer;
    private void layer(int l){stillLayer=l;raceRenderer.layer=l;clusterRenderer.layer=l;gaugeRenderer.layer=l;performanceRenderer.layer=l;recordsRenderer.layer=l;showRenderer.layer=l;}
    /** The page on show (no header): the body of draw(), and of the settings' still backdrop. */
    private void drawPage(Canvas c,boolean cluster,Telemetry model,long now,boolean media){
        int scr=page+ClusterPicker.F1;
        if(picker){motion.cancelEntry();drag().dismissNotice();}
        if(symmetric&&scr==ClusterPicker.DRAG)((DragCluster)clusterRenderer.kit(scr-ClusterPicker.CLASSIC)).shift=cue;   // 변속등: the race tab's cue (our shift target)
        else if(!picker)drag().drop();   // left (or its preview made): the tree's pictures go
        drawBody(c,cluster,model,now,media);
    }
    private void drawBody(Canvas c,boolean cluster,Telemetry model,long now,boolean media){
        if(graphLayout!=null)graphRenderer.draw(c,model,now,graphLayout);
        else if(gaugeLayout!=null)gaugeRenderer.draw(c,model,now,gaugeLayout);
        else if(symmetric&&page==PAGE_PERFORMANCE)performanceRenderer.draw(c,samples,lap,now,profile);
        else if(symmetric&&page==PAGE_SHOW)showRenderer.draw(c,samples,stats,frameTime,profile);
        else if(symmetric&&page==PAGE_RACE)raceRenderer.draw(c,samples,cue,frameTime,stats,profile,media,music,artwork);
        else if(symmetric&&page==PAGE_RECORDS)recordsRenderer.draw(c,samples,stats,frameTime,profile);
        else if(symmetric&&page==PAGE_MANUAL){mtSport.shiftTarget=shiftTarget;mtSport.frame(c,samples,model,stats,profile,frameTime,null);}
        else if(symmetric&&page==PAGE_ECO)eco.frame(c,samples,model,stats,profile,frameTime,null);
        else if(symmetric&&page==PAGE_TACHO){tacho.shiftTarget=shiftTarget;tacho.frame(c,samples,model,stats,profile,frameTime,null);}
        else if(symmetric&&more(page)!=null){neon.shiftTarget=shiftTarget;train.shiftTarget=shiftTarget;apex.shiftTarget=shiftTarget;apex.cue=cue;more(page).frame(c,samples,model,stats,profile,frameTime,music);}
        else if(symmetric&&isCluster(page))clusterRenderer.draw(c,page-PAGE_CLASSIC,samples,frameTime,stats,profile,model,music);
        else if(symmetric&&ownView(page))ownViewCard(c,page);
        else if(mediaPage)drawCombined(c);else if(cluster)drawCluster(c);else drawDashboard(c);
        // Pages without their own shift light (performance, show, every cluster layout) get the race tab's cue from the same
        // shift target: the page edge blinks red (100 ms, as on the race tab).
        boolean edge=stillLayer!=RaceRenderer.STILL&&!PlateKit.port&&graphLayout==null&&gaugeLayout==null&&symmetric&&cue.shift&&(page==PAGE_PERFORMANCE||page==PAGE_SHOW||isCluster(page)||ClusterKit.phone&&page==PAGE_RACE)
            &&(frameTime/100)%2==0;
        if(ClusterKit.phone)shiftEdge=edge;
        else if(edge){
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(4);paint.setColor(T(RED));c.drawRect(3,55,797,478,paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }
    /** Under the settings (95 % dark) the page, the category column and the line beside it are one still bitmap, made when
     *  the settings open or the category, screen, theme or language changes: every scroll frame drew the whole page under
     *  them again (전체 조망: 150 texts a frame) and the 4.2 GPU renderer filled the screen twice. The screen list (90 % dark)
     *  likewise: page, cover and its 6×6 tiles in one, made again when the order, hidden screens, favourites or screen change
     *  (12-03: 140 texts a frame → the header's only, tests/render/ScreenListTest). */
    private Bitmap backdrop;private int backdropKey;
    private void settingsBackdrop(Canvas c,int width,int height,boolean cluster,Telemetry model,long now,boolean media){
        int k=System.identityHashCode(Theme.current());k=k*31+T(BG);k=k*31+T(BLUE);k=k*31+T(WHITE);k=k*31+T(LINE);k=k*31+T(0xff1c303b);
        k=k*31+Look.key()+3;k=k*31+width;k=k*31+height;k=k*31+screen(cluster);k=k*31+(editing?1:2);   // not settingsCat: a tab change redrew the whole page under it (car 12-07 theme tab 215 ms); the lit tab is drawn live (catCell)
        if(!editing){k=k*31+java.util.Arrays.hashCode(order);k=k*31+(int)(hidden^hidden>>>32);k=k*31+fav;k=k*31+(int)ClusterPicker.missing();k=k*31+(ClusterPicker.groups?1:0);k=k*31+UiText.t(ClusterPicker.NAMES[0]).hashCode();}
        for(String cat:SettingsLayout.CATS)k=k*31+UiText.t(cat).hashCode();
        if(k==0)k=1;   // 0: none made (draw() clears it while the settings are shut, so they open over the page as it is then)
        int hh=Math.max(1,Math.round(height*52/480f));
        if(backdrop==null||k!=backdropKey){
            backdrop=canvasBitmap(backdrop,width,Math.max(1,height-hh));Canvas b=new Canvas(backdrop);b.scale(width/800f,height/480f);b.translate(0,-52);
            cellRect.set(0,0,800,480);b.drawBitmap(body,null,cellRect,null);
            drawPage(b,cluster,model,now,media);
            boolean was=b(true);try{if(editing)settingsColumn(b);else pickerGrid(b,screen(cluster));}finally{bBack(was);}
            backdropKey=k;
        }
        cellRect.set(0,52,800,480);c.drawBitmap(backdrop,null,cellRect,null);
        if(editing&&settingsCat!=SettingsLayout.DONE&&SettingsLayout.shown(settingsCat)){boolean was=b(true);try{catCell(c,settingsCat,true);}finally{bBack(was);}}
        if(editing&&NewMarks.any())newPills(c,width,height-hh,k);
    }
    /** The categories' NEW pills in one small still bitmap, made again only when a mark goes, another category opens or the look
     *  changes: drawn each frame they took 0.2-0.3 ms of a scroll on K88 (12-24). Not in the backdrop: one that goes would bake the
     *  page under it again. */
    private Bitmap pills;private int pillsKey;private boolean pillsOn;
    private void newPills(Canvas c,int width,int height,int look){
        int k=(look*31+NewMarks.version)*31+settingsCat*2+(SettingsLayout.diesel?1:0);
        float sx=width/800f,r=SettingsLayout.CAT_L+SettingsLayout.CAT_W+4;int l=(int)((r-NewMarks.W)*sx)-1,w=(int)Math.ceil(r*sx)+1-l;
        if(pills==null||k!=pillsKey){pillsKey=k;pillsOn=false;
            pills=canvasBitmap(pills,w,Math.max(1,height));Canvas b=new Canvas(pills);b.translate(-l,0);b.scale(sx,height/428f);b.translate(0,-52);
            for(int i=0;i<SettingsLayout.CATS.length;i++)if(i!=settingsCat&&NewMarks.cat(i)){pillsOn=true;NewMarks.draw(b,paint,r,SettingsLayout.catTop(i)+SettingsLayout.CAT_H/2,1);}}
        if(pillsOn){cellRect.set(l/sx,52,(l+w)/sx,480);c.drawBitmap(pills,null,cellRect,null);}
    }
    // Page background and header strip, painted into two bitmaps and repainted only when they change. On Android 4.2's
    // GPU renderer each drawPath (every chamfered tab and its outline: ~50 a frame) is rasterised on the UI thread every
    // frame, and the gradient, 53 scan lines and header fill were redrawn too; a cached bitmap is one texture, uploaded
    // again only after a repaint. eraseColor first marks the pixels changed so the renderer re-uploads them.
    // ponytail: the keys are int hashes; a collision would keep the old strip until the next change.
    private Bitmap body,head;private int bodyKey,headKey;
    /** "audit" (TEST, owner 12-19 T5): the canvas the header layer is drawn on, for one frame (null: a plain one); forgetHead
     *  makes that frame draw it again. The header bitmap sits at the screen's 0,0, so its texts are where the screen shows them. */
    public interface Layer{Canvas on(Bitmap b);}
    static Layer layer;
    void forgetHead(){headKey^=0x5a5a5a5a;}
    /** The dashboard went out of sight: the page and header bitmaps, the screen list's previews and every screen's kept
     *  bitmaps go (about 9 MB after a visit to 에코, RPM and 서킷), and come back as each is drawn again. UI thread. */
    public void trim(){restyle();EcoCluster.drop();}
    /** Settings came in at once (the phone's): every picture that follows one is drawn again. */
    void restyle(){realDrop();stillBmp=ClusterKit.recycle(stillBmp);stillKey=0;sheetBmp=ClusterKit.recycle(sheetBmp);body=ClusterKit.recycle(body);backdrop=ClusterKit.recycle(backdrop);backdropKey=0;pills=ClusterKit.recycle(pills);head=ClusterKit.recycle(head);ClusterKit.recycle(thumbs);java.util.Arrays.fill(thumbAsk,null);maker=null;ClusterKit.recycle(themeThumbs);eco.trim();tacho.trim();mtSport.trim();for(ClusterKit k:more)k.trim();clusterRenderer.trim();performanceRenderer.trim();KeyPath.clear();noticeArt=ClusterKit.recycle(noticeArt);noticeFor=null;}   // mtSport and the kept shapes too (upstream db3dc11)
    private static Bitmap canvasBitmap(Bitmap old,int w,int h){return canvasBitmap(old,w,h,Bitmap.Config.ARGB_8888);}
    /** RGB_565 for the page body (gradient edge to edge): half the memory (from upstream 5dae7c40). The still page and the settings backdrop stay 32-bit: cells quantised in 565 moved up to 14 levels from the page drawn whole (StillLayerTest). */
    private static Bitmap canvasBitmap(Bitmap old,int w,int h,Bitmap.Config config){
        if(old!=null&&old.getWidth()==w&&old.getHeight()==h&&old.getConfig()==config){old.eraseColor(0);return old;}
        return Bitmap.createBitmap(w,h,config);
    }
    private void chrome(Canvas c,int width,int height,boolean cluster,boolean page){
        int k=Theme.current().id.hashCode();k=k*31+T(BG);k=k*31+T(0xff111315);k=k*31+width;k=k*31+height;
        if(body==null||k!=bodyKey){
            body=canvasBitmap(body,width,height,Bitmap.Config.RGB_565);Canvas b=new Canvas(body);b.scale(width/800f,height/480f);
            b.drawColor(T(BG));if(ClusterKit.phone)b.drawColor(Look.mix(T(0xff111315),T(0xff030405),.6f));   // a phone: one plain ground, the gradient's steps showed where its pieces of the page meet
            else{paint.setShader(background());b.drawRect(0,0,800,480,paint);paint.setShader(null);
                for(int y=56;y<480;y+=8)stroke(b,0,y,800,y,0x063f4948,1);}
            bodyKey=k;
        }
        if(page){cellRect.set(0,0,800,480);c.drawBitmap(body,null,cellRect,null);}   // under the settings: in their backdrop
        long t0=System.nanoTime();paintHead(width,height,cluster);tHead=System.nanoTime()-t0;
        cellRect.set(0,0,800,52);c.drawBitmap(head,null,cellRect,null);
    }
    /** 내 차 is a GL view over this page (VehicleDash.syncOverlay), which hides the strip: its HUD draws this bitmap of it for a
     *  few seconds after a tap. Repainted only when the strip changes (headVersion counts the repaints). UI thread. */
    public Bitmap headerStrip(int width,int height,boolean cluster,long now){frameTime=now;paintHead(width,height,cluster);return head;}
    public int headVersion(){return headVersion;}
    private int headVersion;
    private void paintHead(int width,int height,boolean cluster){int k;
        // Header (2026-11-28): the clock where the logo was, the favourites as tabs (the screens above the settings' line;
        // the screen on show rides at the end when it is not one), then the list of every screen, the gear and home.
        // PitRenderer measures the labels and feeds HeaderTabs, which scrolls sideways when they overflow.
        if(blank){clockText="";clockMark="";clockMinute=Long.MIN_VALUE;}else clock();   // 마지막 화면: no time of that moment (read again on the next frame)
        float cell=HeaderClock.cell(clock12);if(headerLogo)HeaderTabs.logoLayout(cell,headerLogoN?HeaderTabs.LOGO_W:logoW());else HeaderTabs.clockCell(cell);   // the clock's form first: the strip gives way to its cell
        boolean listOn=picker&&!editing;   // the list open: 묶음 | 내 순서 in the chip's place
        String chip=blank||listOn?null:chipText(Tbt.current(frameTime));HeaderTabs.chip(listOn?HeaderTabs.VIEW_ROOM:chip==null?0:chipWx>0?wxChipW(chip):chipW);   // the next turn at the strip's end: the tabs give way to it too
        CarEngine.CarState cs=CarEngine.state;int cm=blank||cruiseMark==CRUISE_OFF||cs==null?0:CruiseLane.marks(cs.cruise,cs.lane);   // 크루즈 · 차로, left of the chip: the guidance keeps its place
        if((cm&CruiseLane.SHOW)==0)cm=0;if(!blank&&laneLeft(cs)&&!ownView(page))cm|=CruiseLane.LEFT;float mw=cruiseMark==CRUISE_TEXT?HeaderTabs.CRUISE_TEXT:HeaderTabs.CRUISE_PIC;
        if(header.mark(cruiseMark==CRUISE_OFF||HeaderTabs.CHIP_L-HeaderTabs.LEFT-TABS_MIN<mw?-1:cm!=0?mw:0,frameTime)!=mw)cm=0;
        int cur=screen(cluster),curTab=-1;int[] shownTabs=ClusterPicker.tabs(order,hidden,fav,cur);
        float[] tabW=new float[shownTabs.length];
        for(int i=0;i<shownTabs.length;i++){tabW[i]=tabWidth(UiText.t(ClusterPicker.NAMES[shownTabs[i]]));if(shownTabs[i]==cur)curTab=i;}
        header.setTabs(shownTabs,tabW,curTab);
        boolean gearOn=picker&&editing;String time=clockText+clockMark;
        int hh=Math.max(1,Math.round(height*52/480f));
        k=System.identityHashCode(Theme.current());k=k*31+T(BLUE);k=k*31+T(0xff233b46);k=k*31+T(MUTED);k=k*31+T(WHITE);k=k*31+T(RED);k=k*31+T(LINE);
        k=k*31+width;k=k*31+hh;k=k*31+Look.key()+5;k=k*31+(headerLogo?headerLogoN?2:1:0);k=k*31+(headerLogo?logoText().hashCode():0);k=k*31+(HeaderTabs.rearOn?rearOpen?2:1:0);k=k*31+(gearOn?1:0)+(listOn?ClusterPicker.groups?6:2:0);if(listOn)k=k*31+UiText.t(HeaderTabs.VIEWS[1]).hashCode();k=k*31+time.hashCode();k=k*31+curTab;k=k*31+(cm==0?0:cm+32*(cruiseMark+1));k=k*31+NewMarks.version;
        k=k*31+(header.moreLeft()?1:0)+(header.moreRight()?2:0)+(header.moving()?4:0);k=k*31+(chip==null?0:(chip.hashCode()+chipDeg+chipMark*977+chipCam*7+chipWx*131+Float.floatToIntBits(chipW)*17)*31+1);   // an empty chip (arrived) is not "no chip"
        for(int i=0;i<header.count();i++){k=k*31+UiText.t(ClusterPicker.NAMES[header.screenAt(i)]).hashCode();
            k=k*31+Float.floatToIntBits(header.x(i));k=k*31+Float.floatToIntBits(header.width(i));}
        if(head==null||k!=headKey){
            head=canvasBitmap(head,width,hh);Canvas h=layer!=null?layer.on(head):new Canvas(head);h.scale(width/800f,hh/52f);
            boolean wasB=b(true);try{
            box(h,0,0,800,52,0xff090b0c);box(h,18,51,782,52,LINE);
            if(Theme.current().mStripe){box(h,0,0,267,3,0xff5bc2e7);box(h,267,0,533,3,0xff1c69d4);box(h,533,0,800,3,0xffe22718);}  // BMW M stripe (not in the remap table)
            if(headerLogo)drawLogo(h);
            drawClock(h);
            h.save();h.clipRect(header.visL(),0,header.visR(),52);   // the tabs stop short of an arrow's zone (owner 12-10: the ◀ sat on the current tab)
            for(int i=0;i<header.count();i++)if(header.shown(i)){String nm=UiText.t(ClusterPicker.NAMES[header.screenAt(i)]);float x=header.x(i),w=header.width(i);
                if(bOn)headTab(h,nm,x,w,i==curTab);else button(h,nm,x,HeaderTabs.TOP,w,HeaderTabs.H,i==curTab,BLUE);if(i!=curTab&&NewMarks.tab(header.screenAt(i)))NewMarks.draw(h,paint,x+w,8f,1);}
            h.restore();
            if(header.moreLeft())arrow(h,HeaderTabs.LEFT+HeaderTabs.ARROW/2-1,-1);
            if(header.moreRight())arrow(h,HeaderTabs.RIGHT-HeaderTabs.ARROW/2+1,1);
            if(chip!=null)drawChip(h,chip);if(listOn)viewSwitch(h);if(cm!=0)drawCruise(h,cm,mw);
            if(HeaderTabs.rearOn)rearButton(h,rearOpen);listButton(h,listOn);gearButton(h,gearOn);homeButton(h);
            if(!listOn&&NewMarks.list())NewMarks.draw(h,paint,HeaderTabs.LIST_L+HeaderTabs.GEAR_W+1,8f,1);if(!gearOn&&NewMarks.gear())NewMarks.draw(h,paint,HeaderTabs.GEAR_L+HeaderTabs.GEAR_W+1,8f,1);
            }finally{bBack(wasB);}
            headKey=k;headVersion++;
        }
    }
    /** Screen now showing (ClusterPicker index). */
    private int screen(boolean cluster){
        return graphLayout!=null?ClusterPicker.GRAPHS:gaugeLayout!=null?ClusterPicker.GAUGES:cluster?ClusterPicker.F1:symmetric?ClusterPicker.F1+page:ClusterPicker.OVERVIEW;
    }
    /** B's header tab: plain text, the current one on a grey face with an accent dot under it (시안 B 2). */
    private void headTab(Canvas c,String s,float x,float w,boolean on){
        float t=HeaderTabs.TOP,b=t+HeaderTabs.H;if(on){round(c,x,t,x+w,b,HeaderTabs.H/2,Look.S2);paint.setColor(T(BLUE));c.drawCircle(x+w/2,b-5,2,paint);}
        paint.setTypeface(on?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);paint.setTextSize(14);float m=paint.measureText(s);
        centered(c,s,x+w/2,t+HeaderTabs.H/2+4,m>w-16?14*(w-16)/m:14,on?WHITE:MUTED,on);
    }
    /** 묶음 | 내 순서 (HeaderTabs.view), as drawSeg draws a choice. */
    private void viewSwitch(Canvas c){
        float t=HeaderTabs.TOP,b=t+HeaderTabs.H,l=HeaderTabs.viewL(0),w=HeaderTabs.VIEW_W;if(bOn)round(c,l,t,l+2*w,b,Look.R_BTN,Look.S2);
        for(int k=0;k<2;k++){boolean on=(k==0)==ClusterPicker.groups;float x=HeaderTabs.viewL(k);String s=UiText.t(HeaderTabs.VIEWS[k]);
            if(!bOn)panel(c,x,t,w,b-t,on?0xff233b46:0xff0d1012,on?BLUE:LINE);else if(on)round(c,x+3,t+3,x+w-3,b-3,Look.R_BTN-2,T(BLUE));
            paint.setTypeface(on?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);paint.setTextSize(15);float m=NumText.width(s,paint);
            centered(c,s,x+w/2,t+HeaderTabs.H/2+5.5f,m>w-12?15*(w-12)/m:15,on?bOn?DARK_INK:BLUE:bOn?WHITE:MUTED,on);}
        if(NewMarks.view())NewMarks.draw(c,paint,l+w-4,8,1);
    }
    /** The list of every screen (HeaderTabs.LIST_L): nine squares; lit while the list is open. */
    private void listButton(Canvas c,boolean on){
        float x=HeaderTabs.LIST_L,cx=x+HeaderTabs.GEAR_W/2,cy=HeaderTabs.TOP+HeaderTabs.H/2;int ink=bOn?(on?DARK_INK:WHITE):on?BLUE:MUTED;
        button(c,"",x,HeaderTabs.TOP,HeaderTabs.GEAR_W,HeaderTabs.H,on,BLUE);
        if(bOn){paint.setColor(T(ink));for(int i=0;i<9;i++)c.drawCircle(cx-7+(i%3)*7,cy-7+(i/3)*7,1.6f,paint);return;}   // B: nine fine dots (시안)
        for(int i=0;i<9;i++){float l=cx-10+(i%3)*8,t=cy-11+(i/3)*8;box(c,l,t,l+5,t+5,ink);}
    }
    /** 후방 보기's window is up (VehicleDash). */
    boolean rearOpen;
    /** 후방 보기 (HeaderTabs.REAR_L): a video camera (owner 12-28; it was a room mirror); lit while the window is up. */
    private void rearButton(Canvas c,boolean on){
        float x=HeaderTabs.REAR_L,cx=x+HeaderTabs.GEAR_W/2,cy=HeaderTabs.TOP+HeaderTabs.H/2;int ink=bOn?(on?DARK_INK:WHITE):on?BLUE:MUTED;float w=bOn?1.6f:2.4f;
        button(c,"",x,HeaderTabs.TOP,HeaderTabs.GEAR_W,HeaderTabs.H,on,BLUE);
        shape.reset();shape.moveTo(cx-8.5f,cy-7);shape.lineTo(cx+1,cy-7);shape.quadTo(cx+3.5f,cy-7,cx+3.5f,cy-4.5f);shape.lineTo(cx+3.5f,cy+4.5f);shape.quadTo(cx+3.5f,cy+7,cx+1,cy+7);
        shape.lineTo(cx-8.5f,cy+7);shape.quadTo(cx-11,cy+7,cx-11,cy+4.5f);shape.lineTo(cx-11,cy-4.5f);shape.quadTo(cx-11,cy-7,cx-8.5f,cy-7);shape.close();
        shape.moveTo(cx+3.5f,cy-2.2f);shape.lineTo(cx+11,cy-6);shape.lineTo(cx+11,cy+6);shape.lineTo(cx+3.5f,cy+2.2f);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(w);paint.setStrokeJoin(Paint.Join.ROUND);paint.setColor(T(ink));c.drawPath(shape.kept(),paint);paint.setStrokeJoin(Paint.Join.MITER);paint.setStyle(Paint.Style.FILL);
    }
    /** Home (HeaderTabs.HOME_L): the dashboard goes behind, as the 돌아가기 text button did. A house, not an arrow: it leaves
     *  for the stock screen, it does not step back inside the app. */
    private void homeButton(Canvas c){
        float x=HeaderTabs.HOME_L,cx=x+HeaderTabs.GEAR_W/2,cy=HeaderTabs.TOP+HeaderTabs.H/2;
        button(c,"",x,HeaderTabs.TOP,HeaderTabs.GEAR_W,HeaderTabs.H,false,BLUE);
        if(bOn){shape.reset();shape.moveTo(cx-9,cy-1);shape.lineTo(cx,cy-10);shape.lineTo(cx+9,cy-1);shape.moveTo(cx-6,cy-3);shape.lineTo(cx-6,cy+9);shape.lineTo(cx+6,cy+9);shape.lineTo(cx+6,cy-3);   // B: a thin outline house
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.6f);paint.setStrokeJoin(Paint.Join.ROUND);paint.setColor(T(WHITE));c.drawPath(shape.kept(),paint);paint.setStrokeJoin(Paint.Join.MITER);paint.setStyle(Paint.Style.FILL);return;}
        paint.setStyle(Paint.Style.FILL);paint.setColor(T(MUTED));shape.reset();shape.moveTo(cx,cy-12);shape.lineTo(cx+13,cy);shape.lineTo(cx-13,cy);shape.close();c.drawPath(shape.kept(),paint);
        box(c,cx-8,cy,cx+8,cy+10,MUTED);box(c,cx-2.5f,cy+3,cx+2.5f,cy+10,0xff111415);
    }
    private static final int STAR=0xffffc83d,OWN_TILE=0xff17141f;   // a favourite's star; the list's tiles that are not dashboards
    /** Drawn, not the ★ glyph: the head unit's fonts may lack it. Built at its size (Android 4.2's GPU renderer rasterises
     *  a path at its own size and stretches it under a canvas scale: a unit star would blur). */
    private void star(Canvas c,float cx,float cy,float r,int color){
        paint.setStyle(Paint.Style.FILL);paint.setColor(T(color));shape.reset();
        for(int i=0;i<10;i++){double a=-Math.PI/2+i*Math.PI/5;float q=i%2==0?r:r*0.42f,x=(float)Math.cos(a)*q,y=(float)Math.sin(a)*q;if(i==0)shape.moveTo(x,y);else shape.lineTo(x,y);}
        shape.close();at(c,shape.kept(),cx,cy);
    }
    /** Gear (HeaderTabs.GEAR_L): opens the settings; lit while they are open. */
    private void gearButton(Canvas c,boolean on){
        float x=HeaderTabs.GEAR_L,cx=x+HeaderTabs.GEAR_W/2,cy=HeaderTabs.TOP+HeaderTabs.H/2;int ink=bOn?(on?DARK_INK:WHITE):on?BLUE:MUTED;
        button(c,"",x,HeaderTabs.TOP,HeaderTabs.GEAR_W,HeaderTabs.H,on,BLUE);
        if(bOn){for(int i=0;i<8;i++){double a=i*Math.PI/4+Math.PI/8;stroke(c,cx+(float)Math.cos(a)*7,cy+(float)Math.sin(a)*7,cx+(float)Math.cos(a)*10,cy+(float)Math.sin(a)*10,ink,2.6f);}   // B: a thin ring gear
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.6f);paint.setColor(T(ink));c.drawCircle(cx,cy,7,paint);c.drawCircle(cx,cy,2.6f,paint);paint.setStyle(Paint.Style.FILL);return;}
        for(int i=0;i<8;i++){double a=i*Math.PI/4;stroke(c,cx+(float)Math.cos(a)*6,cy+(float)Math.sin(a)*6,cx+(float)Math.cos(a)*11,cy+(float)Math.sin(a)*11,ink,4);}
        paint.setColor(T(ink));c.drawCircle(cx,cy,8,paint);
        paint.setColor(T(on?0xff233b46:0xff111415));c.drawCircle(cx,cy,3.5f,paint);
    }
    /** Screen list (the header's list button, or a long press on the strip): 6 x 6 tiles of every screen switched on
     *  over a dimmed body, the current one outlined, a star on the favourites; 정비, 내 차 and 네온 드라이브 on a row of
     *  their own (ClusterPicker.grid). The gear opens settings instead. */
    private void drawPicker(Canvas c,int cur){if(!editing)return;boolean was=b(true);try{drawSettings(c);}finally{bBack(was);}}   // the screen list itself is in the still backdrop
    /** The screen list's cover and 6×6 tiles (into settingsBackdrop). */
    private void pickerGrid(Canvas c,int cur){
        box(c,0,52,800,480,ClusterPicker.groups?0xf4040506:0xe6040506);   // 묶음: the rows' names stand on the cover itself, the page's words must not show through them
        boolean gr=ClusterPicker.groups;int[] list=ClusterPicker.grid(order,hidden,gr);
        for(int i=0;i<list.length;i++){
            int s=list[i];if(s<0)continue;boolean off=false,own=!gr&&ClusterPicker.own(s);
            float l=ClusterPicker.left(i,gr),t=ClusterPicker.top(i),w=ClusterPicker.width(gr),h=ClusterPicker.TILE_H;
            if(gr&&i%ClusterPicker.COLS==0){int g=ClusterPicker.groupOf(s);boolean on=ClusterPicker.groupOf(cur)==g;String n=UiText.t(ClusterPicker.GROUP_NAMES[g]);   // the row's name
                paint.setTypeface(on?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);paint.setTextSize(16);float m=NumText.width(n,paint),z=Math.min(16,16*ClusterPicker.G_NAME_W/m);text(c,n,ClusterPicker.G_NAME_L,t+h/2+z*.36f,z,on?BLUE:bOn?0xffc8d3d8:MUTED,on);}
            if(bOn){boolean on=s==cur;round(c,l,t,l+w,t+h,Look.R_CARD,on?Look.S3:own?Look.S2:Look.S1);if(on)ring(c,l,t,l+w,t+h,Look.R_CARD,2,T(BLUE));   // B: faces; the current one lit with an accent edge, a favourite's dot
                if(ClusterPicker.starred(order,fav,s)){paint.setColor(T(BLUE));c.drawCircle(l+w-11,t+11,3,paint);}
                String nm=UiText.t(ClusterPicker.NAMES[s]);paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(17);float nw=NumText.width(nm,paint);
                text(c,nm,l+12,t+h*0.47f,nw>w-24?17*(w-24)/nw:17,on?WHITE:WHITE,true);
                String d=UiText.t(ClusterPicker.DESC[s]);paint.setTextSize(11);paint.setTypeface(Typeface.DEFAULT);float dw=NumText.width(d,paint);
                text(c,d,l+12,t+h-12,dw>w-20?11*(w-20)/dw:11,0xff566068,false);if(NewMarks.tile(s))NewMarks.draw(c,paint,l+w-8,t,1);continue;}
            box(c,l,t,l+w,t+h,s==cur?0xff1c303b:own?OWN_TILE:0xff101315);
            if(ClusterPicker.starred(order,fav,s))star(c,l+w-12,t+12,6.5f,STAR);
            if(s==cur){box(c,l,t,l+w,t+3,BLUE);box(c,l,t+h-3,l+w,t+h,BLUE);box(c,l,t,l+3,t+h,BLUE);box(c,l+w-3,t,l+w,t+h,BLUE);}
            centered(c,UiText.t(ClusterPicker.NAMES[s]),l+w/2,t+h*0.47f,19,off?MUTED:s==cur?BLUE:WHITE,true);
            {String d=UiText.t(ClusterPicker.DESC[s]);paint.setTextSize(11);paint.setTypeface(Typeface.DEFAULT);float dw=NumText.width(d,paint);
                centered(c,d,l+w/2,t+h-13,dw>w-8?11*(w-8)/dw:11,MUTED,false);}   // long ones ran into the next tile (12-15)
        }
    }
    /** The settings' dark cover, their categories on the left and the line beside them (in the still backdrop). */
    private void settingsColumn(Canvas c){
        box(c,0,52,800,480,0xff040506);   // opaque (was 95 %): the dashboard's numbers showed through behind the categories

        for(int i=0;i<SettingsLayout.CATS.length;i++){if(!SettingsLayout.shown(i))continue;
            float l=SettingsLayout.CAT_L,t=SettingsLayout.catTop(i);boolean done=i==SettingsLayout.DONE;
            if(done&&bOn){round(c,l,t,l+SettingsLayout.CAT_W,t+SettingsLayout.CAT_H,Look.R_BTN,T(BLUE));   // B: 완료 an accent pill
                centered(c,UiText.t(SettingsLayout.CATS[i]),l+SettingsLayout.CAT_W/2,t+SettingsLayout.CAT_H/2+7,18,DARK_INK,true);continue;}
            if(done){box(c,l,t,l+SettingsLayout.CAT_W,t+SettingsLayout.CAT_H,BLUE);   // 완료: filled, not a menu item
                centered(c,UiText.t(SettingsLayout.CATS[i]),l+SettingsLayout.CAT_W/2,t+SettingsLayout.CAT_H/2+7,18,DARK_INK,true);continue;}
            catCell(c,i,false);
        }
        if(!bOn)box(c,SettingsLayout.PANE_L-8,SettingsLayout.TOP,SettingsLayout.PANE_L-7,SettingsLayout.BOTTOM,LINE);   // B: the faces part them, no line
    }
    /** One category on the left: lit (the open one, drawn over the backdrop each frame) or plain (in the backdrop). */
    private void catCell(Canvas c,int i,boolean on){
        float l=SettingsLayout.CAT_L,t=SettingsLayout.catTop(i);
        if(bOn){if(on){round(c,l,t+1,l+SettingsLayout.CAT_W,t+SettingsLayout.CAT_H-1,Look.R_BTN,Look.S3);paint.setColor(T(BLUE));c.drawCircle(l+11,t+SettingsLayout.CAT_H/2,3.5f,paint);}   // B: the open one a lit face with an accent dot
            boolean fresh=!on&&NewMarks.cat(i);String cn=UiText.t(SettingsLayout.CATS[i]);float cs=18;if(fresh){paint.setTypeface(android.graphics.Typeface.DEFAULT);paint.setTextSize(18);cs=Math.min(18,18*(SettingsLayout.CAT_W-16-NewMarks.W)/paint.measureText(cn));}   // room for its NEW (settingsBackdrop draws that live)
            text(c,cn,l+(on?22:16),t+SettingsLayout.CAT_H/2+7,cs,on?WHITE:MUTED,on);return;}
        box(c,l,t,l+SettingsLayout.CAT_W,t+SettingsLayout.CAT_H,on?0xff1c303b:0xff101315);
        if(on)box(c,l,t,l+4,t+SettingsLayout.CAT_H,BLUE);
        text(c,UiText.t(SettingsLayout.CATS[i]),l+16,t+SettingsLayout.CAT_H/2+7,18,on?BLUE:WHITE,true);
    }
    /** Settings (the gear): categories on the left (settingsColumn), the open category's choices on the right, the chosen ones outlined. */
    /** "rows" · "tap" (시험용 바로가기, VehicleDash.test): the settings pane's rows as drawn: place, row, name, value and where (t
     *  unscrolled). Filled by the next drawSettings while not null, every row, scrolled out or not. */
    public static final class Row{public int p,i,sw=-1,segSel;public SoundPane.Cell cell;public String name,value;public String[] seg;public boolean dim,sel,step,info;public float l,t,w,h;}
    public java.util.List<Row> rows;
    private static String plain(String s){return s==null?null:s.replace(" / Cell","");}
    private void drawSettings(Canvas c){
        if(settingsCat==SettingsLayout.SCREENS&&pickSlot<0){drawScreenList(c);return;}
        if(settingsCat==SettingsLayout.FLOAT&&pickSlot<0){drawFloatPane(c);return;}
        if(settingsCat==SettingsLayout.FONT&&pickSlot<0){drawFontPane(c);return;}
        if(settingsCat==SettingsLayout.SOUND&&SettingsLayout.ENGINE_SOUND&&pickSlot<0){drawSoundPane(c);return;}
        int cat=SettingsLayout.spick>=0?SettingsLayout.SPICK:pickSlot>=0?SettingsLayout.PICK:settingsCat==SettingsLayout.DIAG&&devOpen?SettingsLayout.DEV:settingsCat==SettingsLayout.DIAG&&linkOpen?SettingsLayout.LINK:settingsCat;float h=SettingsLayout.itemH(cat);SettingsLayout.Grid grid=SettingsLayout.grid(cat);
        if(cat==SettingsLayout.SPICK)text(c,UiText.t(SPICK_TITLES[Math.min(SPICK_TITLES.length-1,SettingsLayout.spick)])+(SettingsLayout.spick==SettingsLayout.SPK_LANE?" · "+UiText.t("음량")+" "+LaneOff.vol+" %":""),SettingsLayout.PANE_L,SettingsLayout.TOP+20,16,BLUE,true);
        else if(pickSlot>=0)text(c,ClusterPicker.MODE_NAMES[pickSlot]+" "+UiText.t("모드 화면"),SettingsLayout.PANE_L,SettingsLayout.TOP+20,16,BLUE,true);
        if(cat==SettingsLayout.THEME){drawThemeBar(c);drawThemePreview(c);}
        for(int p=0;p<SettingsLayout.count(cat);p++){   // p: the place, i: the row (엔진 사운드 maps them, SettingsLayout.row)
            int i=SettingsLayout.row(cat,p);float l=SettingsLayout.left(cat,p),t=SettingsLayout.top(cat,p),w=SettingsLayout.itemW(cat,p);
            String name,sub=null,value=null;boolean sel=false,dim=false,danger=false,info=false,noSw=false;int swatch=0,swatchBg=0xff000000,sw=-1,segSel=0;String[] seg=null;   // sw: a switch (0 끔, 1 켬); seg: short choices side by side   // danger: a wipe (red name); info: not a button (the 진단 status line)
            switch(cat){
                case SettingsLayout.SCREENS:dim=(hidden&(1L<<i))!=0;name=ClusterPicker.NAMES[i];sub=dim?"미사용":"사용";break;
                case SettingsLayout.THEME:{Theme th=Theme.of(Theme.IDS[i]);sel=th==(Theme.modeThemeOn?Theme.tab(themeTab):Theme.chosen());name=SettingsLayout.THEME_NAMES[i];swatch=th.swatch;   // no code line (RD, WN): the name and the swatch
                    swatchBg=th.map(0xff101315);break;}
                case SettingsLayout.PAINT:
                    if(i==CarPaint.IDS.length){name="8비트 화면 하늘";sub="자동: 와이퍼·외기온·낮 전조등";value=Weather.skyLabel();break;}
                    if(i==SettingsLayout.PAINT_TRANS){name="엔진 · 변속기";sub=CarSense.name();value=UiText.t(CarSense.picked()?"직접 고름":"자동")+"  ›";break;}   // half a pane wide: the long name under, not over the row's own   // a tap opens the car's list (VehicleDash.specDialog)
                    if(i==SettingsLayout.PAINT_ICON){String[] o=CarModel.iconOrder(CarModel.current().product);seg=new String[o.length+1];seg[0]="자동";   // owner 12-25: where the picture shows, not the launcher's
                        for(int k=0;k<o.length;k++){seg[k+1]=o[k].equals("i30")?o[k]:o[k].toUpperCase(java.util.Locale.US);if(o[k].equals(CarModel.iconPick))segSel=k+1;}
                        android.graphics.Bitmap[] all=iconPics;if(all!=null){segPics=new android.graphics.Bitmap[seg.length];for(int k=0;k<o.length;k++)segPics[k+1]=all[java.util.Arrays.asList(CarModel.ICONS).indexOf(o[k])];}
                        name="앱 아이콘";sub="내 앱 · 폰 업데이트 화면";break;}
                    if(i>CarPaint.IDS.length){boolean wd=i==SettingsLayout.PAINT_WIDE_PLATE;name=wd?"넓은 번호판 (3D)":"좁은 번호판 (도트 차)";   // the text is the owner's: not translated
                        value=PlatePixels.shown(wd?PlatePixels.wide:PlatePixels.narrow)+"  ›";break;}   // ›: a tap opens the plate dialog
                    {int pi=SettingsLayout.PAINT_ORDER[i];sel=pi==CarPaint.index();name=CarPaint.LABELS[pi];swatch=CarPaint.color(pi);}break;
                case SettingsLayout.MODE:   // 화면 옵션: 주행 모드 | 상단 바 | 기타 (their places: SettingsLayout.Grid)
                    if(i==SettingsLayout.MODE_LYR_COLOR){name="음악 화면 색";sub="재생 바 · 키 · 패널";seg=SettingsLayout.LYR_COLORS;segSel=AlbumColor.on?0:1;}
                    else if(i==SettingsLayout.MODE_LOGO){name="로고";sub="켜면 시계 오른쪽";seg=SettingsLayout.LOGOS;segSel=!headerLogo?0:headerLogoN?2:1;}
                    else if(i==SettingsLayout.MODE_CLOCK){name="시계";sub="시계 길게 눌러도 바뀜";seg=SettingsLayout.CLOCKS;segSel=clock12?1:0;}
                    else if(i==SettingsLayout.MODE_TBT){sel=tbtBand;name="길안내";sub="회전 · 카메라";value=sel?"켬":"끔";}   // from 내비 (12-14)
                    else if(i==SettingsLayout.MODE_WEATHER){sel=Wx.headerOn;name="날씨";sub="기온 · 날씨 그림";value=sel?"켬":"끔";}
                    else if(i==SettingsLayout.MODE_ICE){sel=Wx.iceOn;name="결빙 경고";sub="노면 결빙 띠";value=sel?"켬":"끔";}
                    else if(i==SettingsLayout.MODE_FX){sel=screenFx;name="화면 전환 효과";sub="열 때 · 바꿀 때 연출";value=sel?"켬":"끔";}   // owner 12-18
                    else if(i==SettingsLayout.MODE_OPEN){sel=openAtStart;name="시동 때 계기판 열기";sub="순정 홈일 때 한 번";value=sel?"켬":"끔";}   // owner 12-25
                    else if(i==SettingsLayout.MODE_REAR){sel=HeaderTabs.rearOn;name="후방 보기";sub="상단 바 버튼";value=sel?"켬":"끔";}
                    else if(i==SettingsLayout.MODE_CRUISE){name="크루즈 · 차로";value=UiText.t(SettingsLayout.CRUISE_MARKS[cruiseMark])+"  ›";}   // owner 12-29
                    else if(i==SettingsLayout.MODE_LANE_OFF){name="차로 보조 해제음";value=UiText.t(LaneOff.sound==0?"끔":LaneOff.NAMES[LaneOff.sound-1])+"  ›";}   // owner 12-30
                    else if(i==SettingsLayout.MODE_TAPE){sel=CassetteCluster.tapeMotion;name="테이프 교체 움직임";sub="카세트 · 앨범 바뀔 때";value=sel?"켬":"끔";}   // owner 12-23
                    else if(i==SettingsLayout.MODE_TRIPLE){name="트리플 게이지 색";value=SettingsLayout.TRIPLE_COLORS[Math.max(0,Math.min(3,look(ClusterPicker.TRIPLE)))];}   // owner 12-23
                    else if(i==SettingsLayout.MODE_TAXI){sel=TaxiCluster.launchStart;name="택시 미터 바로 시작";sub="계기판 켜면 · 정차 중에도";value=sel?"켬":"끔";}   // upstream 89edaab9, off: on departure
                    else if(i==SettingsLayout.MODE_TUNNEL){sel=TunnelAlert.on;name="터널 내기 알림";sub="터널 앞 내기 · 나오면 외기";value=sel?"켬":"끔";}   // item 291
                    else if(i<SettingsLayout.MODE_FIRST){sel=i==0?modeColor:modeScreen;name=i==0?"모드 색":"모드 화면";
                        sub=i==0?"ECO 초록 · SPORT 주황":modeScreen?"모드 바꾸면 아래 화면으로":"꺼짐 · 아래 화면 고르면 켬";value=sel?"켬":"끔";}
                    else{int k=SettingsLayout.modeSlot(i);name=ClusterPicker.MODE_NAMES[k];dim=!modeScreen;   // why it is grey: said once on 모드 화면 (owner 12-14)
                        value=UiText.t(screenName(modeTargets[k]))+"  ›";}
                    break;
                case SettingsLayout.SPICK:{int t2=SettingsLayout.spick,n2=SettingsLayout.spickCount(t2);   // the sound sheet: its sounds, then 완료
                    if(i==n2){name="완료";info=false;sel=true;break;}
                    if(t2==SettingsLayout.SPK_CRUISE){name=SettingsLayout.CRUISE_MARKS[i];sel=i==cruiseMark;break;}
                    if(t2==SettingsLayout.SPK_GEAR){boolean g=i==SettingsLayout.GEAR_LANGS.length;name=g?"수동 단수 읽기":SettingsLayout.GEAR_LANGS[i];sel=i==GearVoice.lang;
                        if(g){dim=GearVoice.lang==GearVoice.OFF;value=GearVoice.gears?"켬":"끔";}break;}
                    if(t2==SettingsLayout.SPK_LANE){name=i==0?"끔":i==SettingsLayout.LANE_QUIETER?"음량 −":i==SettingsLayout.LANE_LOUDER?"음량 +":i==SettingsLayout.LANE_BESIDE?"음악 유지 · 시험":LaneOff.NAMES[i-1];
                        if(i==SettingsLayout.LANE_BESIDE){dim=LaneOff.sound==0;value=LaneOff.beside?"켬":"끔";break;}
                        sel=i==LaneOff.sound;dim=i>=SettingsLayout.LANE_QUIETER&&(LaneOff.sound==0||LaneOff.vol==(i==SettingsLayout.LANE_QUIETER?LaneOff.VOL_STEP:LaneOff.VOL_MAX));break;}
                    int cur=t2==SettingsLayout.SPK_BEEP?beepSound:t2==SettingsLayout.SPK_CHIME?SpeedChime.sound:t2==SettingsLayout.SPK_SCOPE?downScope:downSounds[t2-SettingsLayout.SPK_DOWN1]+1;
                    name=t2==SettingsLayout.SPK_SCOPE?SettingsLayout.DOWN_SCOPES[i]:t2==SettingsLayout.SPK_CHIME?SpeedChime.NAMES[i]:t2==SettingsLayout.SPK_BEEP?SettingsLayout.BEEP_SOUNDS[i]:i==0?"끔":SettingsLayout.BEEP_SOUNDS[i-1];
                    sel=i==cur;break;}
                case SettingsLayout.PICK:{int s=ClusterPicker.pick(i);sel=modeTargets[pickSlot]==s;name=screenName(s);
                    if(s>=0&&(hidden&(1L<<s))!=0){dim=true;sub="미사용";}break;}
                case SettingsLayout.RPM:   // the numbers; the shift beep rows are in 알림음 since 12-10
                    if(i==SettingsLayout.RPM_BEEP){name="변속 알림음 RPM";dim=!beepOn;sub=!beepOn?"변속 알림음 꺼짐":ShiftGuide.beepRpm>0?"변속 목표와 따로":"변속 목표와 같게";break;}
                    if(i==SettingsLayout.RPM_COLD){sel=ColdRpm.on;name="냉간 한계";sub="엔진 찰 때 RPM 게이지 선 · 80 °C까지";value=sel?"켬":"끔";break;}
                    if(i==SettingsLayout.RPM_COLD_RPM){name="냉간 RPM";dim=!ColdRpm.on;sub="60 °C 아래 한계";break;}
                    if(i==SettingsLayout.RPM_POWER){sel=RaceRenderer.powerLine;name="레이스 파워 밴드";sub="레이스 화면 맨 아래 줄";value=sel?"켬":"끔";break;}
                    if(i==SettingsLayout.RPM_DYNO_MASS){name="차량 무게";sub="휠 다이노 · 사람·짐 포함";break;}
                    if(i==SettingsLayout.RPM_DYNO_K){name="다이노 보정";sub="휠 다이노 · 실제 다이노에 맞추기";break;}
                    if(i==SettingsLayout.RPM_BARS){sel=PowerBand.onBars;name="RPM 바 토크 음영";sub="rpm별 토크로 진하기 · 학습 30 %부터";
                        sw=sel?1:0;value=UiText.t("학습")+" "+PowerCurve.shared().shade(profile.redline).pct+" %";break;}
                    name=i==SettingsLayout.RPM_SHIFT?"변속 목표":"레드라인";
                    sub=i==SettingsLayout.RPM_SHIFT?"레이스 SHIFT ▲ · F1 LED":"SHIFT 경고 · 빨간 구간";break;
                case SettingsLayout.SOUND:name="엔진 사운드";dim=true;value="사용 안 함";break;   // only with ENGINE_SOUND false (drawSoundPane)
                case SettingsLayout.FX:   // 알림음: the shift beep and the downshift sounds (from RPM, 12-10), then the chime and the effects
                    if(i==SettingsLayout.FX_BEEP){name="변속 알림음";sub="변속 목표에서 · 항상 = 플로팅에서도";seg=SettingsLayout.TRI;segSel=!beepOn?0:SettingsLayout.floatBeep?2:1;}
                    else if(i==SettingsLayout.FX_BEEP_SOUND){name="알림음 종류";dim=!beepOn;value=BEEP_CELL[beepSound];}
                    else if(i==SettingsLayout.FX_BEEP_VOL){name="변속 알림음 음량";dim=!beepOn&&downSounds[0]<0&&downSounds[1]<0&&downSounds[2]<0;}
                    else if(i==SettingsLayout.FX_DOWN_SCOPE){name="맞춤 소리 화면";value=SettingsLayout.DOWN_SCOPES_SHORT[downScope];}
                    else if(i>=SettingsLayout.FX_DOWN1&&i<SettingsLayout.FX_DOWN1+3){int k=i-SettingsLayout.FX_DOWN1,d=downSounds[k];
                        name=DOWN_NAMES[k];
                        value=d<0?"끔":BEEP_CELL[d];}
                    else if(i==SettingsLayout.FX_CLICK){sel=CassetteCluster.clickSound;name="카세트 찰칵 소리 / Cell";sub="카세트 화면 건반";value=CassetteCluster.clickSound?"켬":"끔";}
                    else if(i==SettingsLayout.FX_TAPE){sel=CassetteCluster.tapeSound;name="테이프 소리";sub="앨범 바뀔 때";value=CassetteCluster.tapeSound?"켬":"끔";}
                    else if(i==SettingsLayout.FX_GEAR){name="기어 음성";dim=profile.trans==VehicleProfile.Trans.MT;sel=GearVoice.lang!=GearVoice.OFF;
                        value=dim?"수동변속기 제외":UiText.t(SettingsLayout.GEAR_LANGS[GearVoice.lang])+(sel&&GearVoice.gears?" · "+UiText.t("단수"):"")+"  ›";}
                    else if(i==SettingsLayout.FX_DRAG){sel=DragCluster.soundEnabled;name="드래그 출발음 / Cell";sub="드래그 화면 신호등";value=DragCluster.soundEnabled?"켬":"끔";}
                    else if(i==SettingsLayout.FX_COIN){sel=EcoCluster.coinSound;name="에코 동전 소리";sub="에코 화면 동전";value=EcoCluster.coinSound?"켬":"끔";}
                    else if(i==SettingsLayout.FX_CHIME){int k=SpeedChime.kmh;sel=k>0;name="차임 속도";}
                    else if(i==SettingsLayout.FX_DPF){sel=DpfChime.on;name="DPF 재생 알림 / Cell";sub="시작 · 끝에 한 번씩";value=DpfChime.on?"켬":"끔";}
                    else if(i==SettingsLayout.FX_VOL){name="효과음 음량";}
                    else{name="차임 소리";dim=SpeedChime.kmh<=0;value=CHIME_CELL[SpeedChime.sound];}
                    break;
                case SettingsLayout.LANG:
                    if(i<SettingsLayout.UNIT_SPEED){sel=SettingsLayout.LANGS[i].equals(langSel);name=SettingsLayout.LANG_NAMES[i];}
                    else if(i==SettingsLayout.UNIT_SPEED){sel=speedCalOn;name="실제 속도로 표시";value=speedCalOn?"켬":"끔";
                        // plain words: how far the speedometer is off, not the ratio (speedometer = GPS / ratio)
                        if(Float.isNaN(speedCalRatio))sub=String.format(Locale.US,UiText.t("GPS로 속도계 오차 재는 중 · %d %%"),Math.min(99,speedCalSamples*100/SpeedCal.MIN_SAMPLES));
                        else{float off=(1/speedCalRatio-1)*100;
                            sub=String.format(Locale.US,UiText.t(Math.abs(off)<0.05f?"속도계가 실제와 같음":off>0?"속도계가 실제보다 %.1f %% 높게 나옴":"속도계가 실제보다 %.1f %% 낮게 나옴"),Math.abs(off))
                                +UiText.t(speedCalOn?" · 실제 속도로 표시 중":" · 켜면 실제 속도로 표시");}}
                    else if(i==SettingsLayout.UNIT_SPEED_RESET){name="속도 GPS 보정 값 초기화";sub="잰 값 지우기";dim=speedCalSamples==0;}
                    else if(i==SettingsLayout.UNIT_TORQUE){name="토크 단위";sub="출력·토크 칸 · 게이지 · 그래프";value=Telemetry.TORQUE_UNITS[Telemetry.torqueUnit];}
                    else if(i==SettingsLayout.UNIT_RPM){name="RPM 숫자 단위";sub="RPM 숫자만 · 바늘·막대는 그대로";value=RpmText.step+" rpm";}
                    else if(i==SettingsLayout.UNIT_GRADE){name="경사 단위";sub=gradeZeroText();value=Telemetry.GRADE_UNITS[Telemetry.gradeUnit];}
                    else{name="앱 버전 · 업데이트 내역";sub=appVersion;}   // 정보 (INFO); 상단 바 로고 went to 화면 옵션 (12-14)
                    break;
                case SettingsLayout.NAVI:{NaviView n=navi;boolean patched=n.state==2||n.state==3||n.state==5;   // NaviPatchStatus: 2 PATCHED, 3 OUTDATED, 5 FACTORY_CHANGED
                    if(i==SettingsLayout.NAVI_STATE){name="내비 패치";
                        value=n.busy?Math.max(0,Math.min(100,n.percent))+" %":SettingsLayout.NAVI_PATCH_STATES[Math.max(0,Math.min(SettingsLayout.NAVI_PATCH_STATES.length-1,n.state))];
                        sel=n.state==2&&!n.busy;
                        sub=n.busy||n.error?UiText.t(n.step)+(n.detail.length()>0?" · "+naviDetail(n.detail):""):n.state==2&&n.mapStale()?"지도 자주 그리기 바뀜 · [다시 설치] 필요":n.state==2?"내비 패치 적용 중 · 내비·시스템 업데이트 전 [원래대로]":n.state==3?(n.version>0&&n.latest>0?"v"+n.version+" → v"+n.latest+" · ":"")+UiText.t("알림 그대로 동작 · 업데이트로 새 기능"):n.state==5?"다른 순정 파일로 만든 패치 · 다시 설치 필요":n.state==4?"순정이 아닌 내비 업데이트가 깔려 있음":n.state==0?"이 내비에는 쓸 수 없음":"원래대로 되돌림".equals(n.step)?"순정 내비로 되돌림 · 내비 데이터 그대로":"알림(OSD)용 순정 내비 앱 수정 · 안내 카드는 패치 없이 동작";}
                    else if(i==SettingsLayout.NAVI_INSTALL){name=n.state==3?"패치 업데이트":patched?"다시 설치":"패치 설치";dim=n.busy||n.driving||n.state==0||!CarModel.current().asks();
                        sub=n.driving?"주행 중에는 설치할 수 없음 · 정차 후":"내비 데이터 백업 후 1~2분 · 내비가 잠시 다시 시작됨";}
                    else if(i==SettingsLayout.NAVI_REMOVE){name="원래대로";dim=n.busy||!patched;sub="순정 내비·시스템 업데이트 전 먼저 · 패치만 지움 · 데이터 그대로";}
                    else if(i==SettingsLayout.NAVI_OSD){sel=n.osd;name="알림 (OSD)";value=n.osd?"켬":"끔";
                        sub="내비 알림을 계기판 모양으로 · 패치 필요";}
                    else if(i==SettingsLayout.NAVI_HUD){sel=n.hud;name="안내 카드";value=n.hud?"켬":"끔";
                        sub="내 차 3D · 네온 드라이브 화면에";}
                    else if(i==SettingsLayout.NAVI_MINI){sel=n.mini&&n.hud;dim=!n.hud;name="앞길 지도";value=n.mini?"켬":"끔";sub="안내 카드에 앞길 모양 · 패치 필요";}
                    else if(i==SettingsLayout.NAVI_SAFETY){sel=n.safety&&n.hud;dim=!n.hud;name="제한속도 · 카메라";value=n.safety?"켬":"끔";sub="안내 카드에 · 패치 필요";}
                    else if(i==SettingsLayout.NAVI_MAP){sel=n.map;dim=n.busy||n.state==0||!CarModel.current().asks();name="지도 자주 그리기";value=n.map?"켬":"끔";
                        sub=n.mapStale()?n.map?"아직 적용 안 됨 · [다시 설치] 필요":"아직 적용 중 · [다시 설치]로 이것만 빠짐":!n.map?"순정 내비 전체 지도 · CPU 더 씀 · 패치 필요":!patched?"[패치 설치] 때 함께 적용 · CPU 더 씀":n.mapIn==2?"이 내비에는 쓸 수 없음 · 길안내 연동은 그대로":"전체 지도에 적용 중 · CPU 더 씀";}
                    else{name="투명도";sub="알림 · 안내 카드";seg=SettingsLayout.NAVI_ALPHA_NAMES;segSel=Math.max(0,Math.min(SettingsLayout.NAVI_ALPHA_NAMES.length-1,n.alpha));}
                    break;}
                case SettingsLayout.LINK:{WhyLog g=WhyLog.SHARED;int k=i-SettingsLayout.LINK_LOG;   // 진단 → 연결 상태: 지금, then the drops newest first (lines, not buttons)
                    if(i==SettingsLayout.LINK_BACK)name="◀ 진단";
                    else if(i==SettingsLayout.LINK_NOW){int y=g.now();info=true;sel=y!=0;name="지금";value=y==0?"정상":CarEngine.WHY[y];}
                    else if(k>=g.size()){info=true;name="끊김 기록 없음";}
                    else{info=true;name=g.at(k)+"  "+UiText.t(CarEngine.WHY[g.why(k)]);value=g.open(k)?"지금":g.length(k,"en".equals(UiText.language()));}
                    break;}
                case SettingsLayout.DEV:   // 진단 → 개발자 항목
                    if(i==SettingsLayout.DEV_BACK){name="◀ 진단";}
                    else if(i==SettingsLayout.DEV_USB){boolean on=usbStatus.equals(UiText.t("설정: ON"));sel=on;name="USB 디버깅";value=on?"켬":"끔";
                        sub=on||usbStatus.equals(UiText.t("설정: OFF"))||usbStatus.isEmpty()?UiText.t("켜면 USB 카플레이 동글 안 됨"):usbStatus;}   // the state is the value; the line says why it is off, or that it is unknown
                    else if(i==SettingsLayout.DEV_USB_BOOT){sel=usbAtBoot;name="시동 때 USB 디버깅 켜기";value=usbAtBoot?"켬":"끔";sub="시동마다 켬 · USB 카플레이 동글 안 됨";}
                    else if(i==SettingsLayout.DEV_CLEAR){name="시험 기록 지우기";sub="시험 로그만 · 설정·기록은 그대로";danger=true;}
                    else if(SettingsLayout.carplayTest&&i==SettingsLayout.DEV_CARPLAY){name="카플레이 목적지 시험";sub="정차 중 · 카플레이 연결 때";value="열기  ›";}
                    else{name="출력·토크 곡선·기록 지우기";sub="배운 곡선·기어비 · 최고 기록 · 다시 달리면 채워짐";danger=true;}   // DEV_POWER
                    break;
                default:if(i==SettingsLayout.DIAG_LINK){int y=WhyLog.SHARED.now();name="연결 상태";sub=y!=0?CarEngine.WHY[y]:CarModel.silent(CarModel.current().product,android.os.Build.DEVICE)?SILENT:"정상";value="기록  ›";}   // '—' 이유 (owner 12-19: here, not in the header)
                    else if(i==SettingsLayout.DIAG_OBD){String[] o=ObdOnly.said();sel=ObdOnly.on;name="OBD로 읽기 · 시험";sub=UiText.t(o[0])+o[1];value=ObdOnly.on?"켬":"끔";}
                    else if(i==SettingsLayout.DIAG_HUB){name="내 앱";sub="앱 실행 · 내비 설정 바로가기";value="열기  ›";}
                    else if(i==SettingsLayout.DIAG_PHONE){sel=btOutName!=null;noSw=true;name="폰 연결";value=(btOutName==null?UiText.t("끔"):btOutName)+"  ›";   // ›: a tap opens the phone list
                        sub=btOutName==null?"첫 페어링은 카플레이 연결 해제 후":btOutState;}
                    else if(i==SettingsLayout.DIAG_BACKUP){name="설정 백업 (USB)";sub="내보내기 · 가져오기 · FAT32 USB";value="열기  ›";}
                    else if(i==SettingsLayout.DIAG_DEV){name="개발자 항목";sub="USB 디버깅 · 시험 기록 · 곡선 지우기";value="  ›";}
                    else if(i==SettingsLayout.DIAG_STATUS){   // what a "no values" report needs, on one row (not a button): app, detected car, CAN, OBD, the head unit's build
                        boolean can=QrReportPage.can(samples),obd=QrReportPage.obd(samples);
                        name=appVersion+" · "+UiText.t(profile.fuel==VehicleProfile.Fuel.DIESEL?"디젤":"가솔린")+" · "+UiText.t(profile.trans==VehicleProfile.Trans.MT?"수동 6단":VehicleProfile.transName(profile.trans))
                            +(CarModel.current().mode==CarModel.FULL?"":" · "+UiText.t(CarModel.current().name)+" · "+UiText.t(CarModel.current().mode==CarModel.TRIAL?"시험":"기록만"));
                        sub=UiText.t(can?"CAN 수신 중":CarModel.silent(CarModel.current().product,android.os.Build.DEVICE)?SILENT:"CAN 수신 없음")+" · "+UiText.t(obd?"OBD 응답 있음":"OBD 응답 없음")+" · "+UiText.t("내비 빌드")+" "+android.os.Build.VERSION.INCREMENTAL;dim=!can;info=true;}
                    else{name="고장코드 읽기";sub="엔진·변속기·제동·조향·에어백·바디 (읽기만)";value="열기  ›";}   // DIAG_DTC
            }
            if(sw<0&&!noSw&&(grid==null||SettingsLayout.ends(cat,i)==0)&&("켬".equals(value)||"끔".equals(value))){sw="켬".equals(value)?1:0;value=null;}   // 켬 / 끔: a switch (12-10)
            if(sw>=0||seg!=null||grid!=null&&SettingsLayout.ends(cat,i)!=0)sel=false;   // the frame is for a chosen tile, the state is the switch or the segment
            Row rw=null;if(rows!=null){rw=new Row();rw.p=p;rw.i=i;rw.name=plain(name);rw.value=plain(value);rw.seg=seg;rw.segSel=segSel;rw.sw=sw;rw.dim=dim;rw.sel=sel;rw.info=info;rw.step=SettingsLayout.stepRow(cat,i);rw.l=l;rw.t=t;rw.w=w;rw.h=h;rows.add(rw);}
            if(grid!=null&&(cat!=SettingsLayout.PAINT||i==SettingsLayout.PAINT_ICON)){int e=SettingsLayout.ends(cat,i);String v=e==SettingsLayout.STEPPED?stepText(cat,i):value;if(rw!=null&&e==SettingsLayout.STEPPED)rw.value=v;
                boolean chime=cat==SettingsLayout.FX&&i==SettingsLayout.FX_CHIME,fresh=NewMarks.row(cat,cat==SettingsLayout.FX&&i==SettingsLayout.FX_GEAR?SettingsLayout.FX_GEAR_WORDS:i);
                paneCell(c,l,t,w,h,e,UiText.t(name),sub==null?null:UiText.t(sub),v==null?null:UiText.t(v),sw,seg,seg==null&&sel?1:segSel,SettingsLayout.segW(cat,i),dim,e==SettingsLayout.STEPPED&&!dim&&stepChanged(cat,i)?UiText.t(chime?"끔":"기본값"):null,0,fresh);segPics=null;continue;}
            if(cat==SettingsLayout.THEME){themeTile(c,i,l,t,w,h,sel,swatch,swatchBg);continue;}   // 7 across under the preview (owner 12-14 안 A1)
            boolean done=cat==SettingsLayout.SPICK&&i==SettingsLayout.spickCount(SettingsLayout.spick);
            if(bOn){   // B: a rounded face, no frame; the chosen one in the accent's tint with a clear accent edge
                if(info)box(c,l+8,t+h-1,l+w-8,t+h,LINE);else round(c,l,t,l+w,t+h,Look.R_CARD,done?T(BLUE):sel?T(0xff1c303b):Look.S1);
                if(sel&&!info&&!done)ring(c,l,t,l+w,t+h,Look.R_CARD,2,T(BLUE));}
            else if(info){box(c,l,t,l+w,t+1,LINE);box(c,l,t+h-1,l+w,t+h,LINE);}   // a line, not a button: framed, no fill
            else box(c,l,t,l+w,t+h,sel?0xff1c303b:dim?0xff08090a:0xff101315);
            if(bOn){}else if(done)box(c,l,t,l+w,t+h,BLUE);
            else if(sel&&!info){box(c,l,t,l+w,t+3,BLUE);box(c,l,t+h-3,l+w,t+h,BLUE);box(c,l,t,l+3,t+h,BLUE);box(c,l+w-3,t,l+w,t+h,BLUE);}
            float tx=l+(cat==SettingsLayout.PICK||cat==SettingsLayout.SPICK?11:16),ns=cat==SettingsLayout.PICK||cat==SettingsLayout.SPICK?16:18;
            if(swatch!=0){float s=30,sy=t+(h-s)/2;   // the real colours, not remapped by the current theme
                paint.setColor(0xff303638);c.drawRect(l+14,sy,l+14+s,sy+s,paint);paint.setColor(swatchBg);c.drawRect(l+15,sy+1,l+13+s,sy+s-1,paint);
                paint.setColor(swatch);c.drawRect(l+19,sy+5,l+9+s,sy+s-5,paint);tx=l+56;}
            int ink=done?DARK_INK:dim?MUTED:sel?BLUE:danger?RED:WHITE;
            boolean step=SettingsLayout.stepRow(cat,i);   // value, then − and +
            if(done)centered(c,UiText.t(name),l+w/2,t+h/2+7,ns,ink,true);
            else if(cat==SettingsLayout.SPICK){String n=UiText.t(name);paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(ns);float m=NumText.width(n,paint),room=w-20-(sw>=0?SettingsLayout.SW_W+10:0);   // a long engine name shrinks to its tile, clear of its switch
                text(c,n,tx,t+h/2+6,m>room?ns*room/m:ns,ink,true);if(m>room&&sw>=0)shrunk++;}
            else if(cat==SettingsLayout.PICK){fitted(c,UiText.t(name),tx,t+h/2+(sub==null?7:-3),ns,w-18,ink);if(sub!=null)fitted(c,UiText.t(sub),tx,t+h/2+17,13,w-18,MUTED);}   // six across: a long name shrinks to its tile
            else if(sub==null)text(c,UiText.t(name),tx,t+h/2+7,swatch!=0?roomFor(UiText.t(name),ns,!bOn,l+w-8-tx):ns,ink,!bOn);   // B: the name regular, the state carries the weight
            else if(cat==SettingsLayout.DIAG&&i==SettingsLayout.DIAG_STATUS){float room=SettingsLayout.qrBtnL()-10-tx;fitted(c,UiText.t(name),tx,t+h/2-3,ns,room,ink);fitted(c,UiText.t(sub),tx,t+h/2+17,13,room,MUTED);   // the status row, clear of its button
                button(c,UiText.t("QR 신고"),SettingsLayout.qrBtnL(),t+5,SettingsLayout.QR_BTN_W,h-10,false,BLUE);}
            else{text(c,UiText.t(name),tx,t+h/2-3,ns,ink,!bOn);
                if(step)fitted(c,UiText.t(sub),tx,t+h/2+17,13,SettingsLayout.defL()-tx-8,MUTED);   // clear of the [기본값] chip
                else if(seg!=null)fitted(c,UiText.t(sub),tx,t+h/2+17,13,SettingsLayout.segL(seg.length,0)-tx-8,MUTED);   // clear of the choices
                else if(cat==SettingsLayout.PAINT&&value!=null){paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(18);fitted(c,UiText.t(sub),tx,t+h/2+17,13,l+w-20-NumText.width(UiText.t(value),paint)-10-tx,MUTED);}   // clear of the value
                else text(c,UiText.t(sub),tx,t+h/2+17,13,cat==SettingsLayout.SCREENS&&!dim?BLUE:MUTED,cat==SettingsLayout.SCREENS);}
            if(t+h>SettingsLayout.TOP&&t<SettingsLayout.BOTTOM&&NewMarks.row(cat,i)){paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(ns);NewMarks.draw(c,paint,tx+NumText.width(UiText.t(name),paint)+8+NewMarks.W,sub==null?t+h/2+.5f:t+h/2-9,1);}
            if(step){
                float by=t+(h-SettingsLayout.STEP_H)/2;String v=stepText(cat,i);
                paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(18);text(c,v,SettingsLayout.stepMinusL()-14-NumText.width(v,paint),t+h/2+7,18,dim?MUTED:BLUE,true);   // a dimmed row (sound off, no turbo) greys its value and buttons too
                if(rw!=null)rw.value=v;
                stepButton(c,"−",SettingsLayout.stepMinusL(),by,dim);stepButton(c,"+",SettingsLayout.stepPlusL(),by,dim);
                if(!dim&&stepChanged(cat,i)){defBox[0]=SettingsLayout.defL();defBox[1]=t+(h-SettingsLayout.DEF_H)/2;defBox[2]=defBox[0]+SettingsLayout.DEF_W;defBox[3]=defBox[1]+SettingsLayout.DEF_H;
                    chip(c,defBox,UiText.t("기본값"),null,false,false);}   // only while it differs
            }
            if(cat==SettingsLayout.LANG&&i==SettingsLayout.UNIT_GRADE){   // 영점: its own button, the unit just before it
                boolean can=Grade.canPress();float bl=SettingsLayout.infoBtnL();String bt=UiText.t(Grade.zero!=0?"영점 지우기":"평지에서 영점");
                button(c,can?bt:"",bl,t+5,SettingsLayout.INFO_BTN_W,h-10,false,BLUE);if(!can)centered(c,bt,bl+SettingsLayout.INFO_BTN_W/2,t+h/2+5,14,MUTED,false);   // greyed until it can be pressed
                paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(18);text(c,value,bl-14-NumText.width(value,paint),t+h/2+7,18,MUTED,true);value=null;}
            if(cat==SettingsLayout.LANG&&i==SettingsLayout.INFO){   // 처음 쓰는 법 and 앱 정보 · 라이선스: their own buttons
                float bl=SettingsLayout.infoBtnL();button(c,UiText.t("앱 정보 · 라이선스"),bl,t+5,SettingsLayout.INFO_BTN_W,h-10,false,BLUE);
                button(c,UiText.t("처음 쓰는 법"),SettingsLayout.guideBtnL(),t+5,SettingsLayout.GUIDE_BTN_W,h-10,false,BLUE);}
            if(seg!=null)drawSeg(c,seg,segSel,t+h/2,dim);
            float vr=l+w-20;if(sw>=0){drawSwitch(c,vr,t+h/2,sw==1,dim);vr-=SettingsLayout.SW_W+14;}   // a value beside a switch (RPM 바 토크 음영's 학습 %) sits left of it
            if(value!=null){paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(18);String v=UiText.t(value);text(c,v,vr-NumText.width(v,paint),t+h/2+7,18,sel||(cat==SettingsLayout.MODE&&i>=SettingsLayout.MODE_FIRST||cat==SettingsLayout.SOUND||cat==SettingsLayout.FX||cat==SettingsLayout.RPM)&&!dim?BLUE:MUTED,true);}
        }
        if(cat==SettingsLayout.NAVI&&navi.busy){   // the install as a bar along the state row's foot (in the pane's scroll)
            float l=SettingsLayout.left(cat,SettingsLayout.NAVI_STATE),t=SettingsLayout.top(cat,SettingsLayout.NAVI_STATE)+h-7,r=SettingsLayout.PANE_R,k=Math.max(0,Math.min(100,navi.percent))/100f;
            box(c,l+16,t,r-16,t+4,0xff20292d);box(c,l+16,t,l+16+(r-l-32)*k,t+4,BLUE);}
        if(cat==SettingsLayout.NAVI){   // what the patch is, and the warning, under the rows (SettingsLayout.NAVI_NOTE_H)
            float y=SettingsLayout.top(cat,SettingsLayout.count(cat)-1)+SettingsLayout.itemH(cat)+16,wd=SettingsLayout.PANE_R-SettingsLayout.PANE_L-12;
            fitted(c,UiText.t("내비 패치 = 순정 내비 앱을 이 차에서 고쳐 업데이트로 설치 · /system 원본은 그대로"),SettingsLayout.PANE_L+6,y,12,wd,MUTED);
            fitted(c,UiText.t("순정에 없는 수정 · 문제 생길 수 있음, 책임은 본인 · 내비·시스템 업데이트 전 [원래대로]"),SettingsLayout.PANE_L+6,y+17,12,wd,MUTED);}
        if(cat==SettingsLayout.DIAG){   // who made it, under the rows: an APK passed on alone carries no README or LICENSE
            float y=SettingsLayout.top(cat,SettingsLayout.count(cat)-1)+SettingsLayout.itemH(cat)+20;
            fitted(c,UiText.t("i30 PD 포팅")+" · sung9155 · github.com/sung9155/i30-pd-dashboard   "+UiText.t("원작")+" · reikop/veloster-n-dashboard",SettingsLayout.PANE_L+6,y,11,SettingsLayout.PANE_R-SettingsLayout.PANE_L-12,MUTED);}
    }
    private static final String[] DOWN_NAMES={"1단 아래 맞춤 소리 / Cell","2단 아래 맞춤 소리 / Cell","3단 아래 맞춤 소리 / Cell"};
    /** The sounds as a cell shows them: the ones too long for it in English under a short name ("… / Cell"). */
    private static final String[] BEEP_CELL=cellNames(SettingsLayout.BEEP_SOUNDS),CHIME_CELL=cellNames(SpeedChime.NAMES);
    private static String[] cellNames(String[] a){a=a.clone();for(int i=0;i<a.length;i++)if("삐빅 · 높게".equals(a[i])||"빠른 상승 4음".equals(a[i])||"GR86 삐삐삐".equals(a[i]))a[i]+=" / Cell";return a;}
    private String stepText(int cat,int i){return cat==SettingsLayout.FX&&i!=SettingsLayout.FX_BEEP_VOL?(i==SettingsLayout.FX_CHIME?(SpeedChime.kmh>0?SpeedChime.kmh+" km/h":UiText.t("끔")):SettingsLayout.fxVol+" %"):i==SettingsLayout.FX_BEEP_VOL&&cat==SettingsLayout.FX?beepVol+" %":i==SettingsLayout.RPM_COLD_RPM?ColdRpm.rpm+" rpm":i==SettingsLayout.RPM_DYNO_MASS?VirtualDyno.massText()+" kg":i==SettingsLayout.RPM_DYNO_K?VirtualDyno.kPct+" %":profile.rpmText(i==SettingsLayout.RPM_SHIFT?shiftTarget:i==SettingsLayout.RPM_BEEP?ShiftGuide.beepTarget(ShiftGuide.beepRpm,shiftTarget,profile):profile.redline)+" rpm";}
    /** Texts of a cell drawn smaller than asked, to fit, and which (GridPaneTest: none, in either language). */
    static int shrunk;static final java.util.Set<String> SHRUNK=new java.util.TreeSet<String>();
    private float roomFor(String s,float size,boolean bold,float room){paint.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);paint.setTextSize(size);float m=NumText.width(s,paint);
        if(m<=room)return size;shrunk++;SHRUNK.add(s);return size*room/m;}
    /** CarModel.ICONS' pictures (VehicleDash.warmEco, before the settings can be opened); null: their names instead. segPics: the cell's being drawn. */
    static volatile android.graphics.Bitmap[] iconPics;private android.graphics.Bitmap[] segPics;private final Paint bmpPaint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private static final float CELL_NAME=17,CELL_SMALL=14.5f,CELL_SUB=13;
    /** One cell of a one-page pane (SettingsLayout.Grid, 플로팅), its texts already in the language: a switch, choices side by side, a value
     *  that opens its list (ends with ›) or a state (segSel 1: a good one, lit), or (ends) a button at each end with the name over the value between. atEnd: a bit per button (or choice)
     *  with nowhere to go. sub is left out where it does not fit in one line (two in a tall cell). */
    private void paneCell(Canvas c,float l,float t,float w,float h,int ends,String name,String sub,String value,int sw,String[] seg,int segSel,float segW,boolean dim,String def,int atEnd,boolean fresh){
        float r=l+w,cy=t+h/2;int ink=dim?MUTED:WHITE;
        if(bOn)round(c,l,t,r,t+h,Look.R_CARD,Look.S1);else box(c,l,t,r,t+h,dim?0xff08090a:0xff101315);
        if(ends!=0){float kw=SettingsLayout.STEP_W,e=h<50?2:4;   // the buttons as tall as the cell: 70 x 44 and more
            for(int k=0;k<2;k++){float x=k==0?l+e:r-e-kw;boolean off=dim||(atEnd&(k+1))!=0;String s=ends==SettingsLayout.STEPPED?(k==0?"−":"+"):k==0?"‹":"›";
                if(bOn)round(c,x,t+e,x+kw,t+h-e,Look.R_BTN,Look.S2);else panel(c,x,t+e,kw,h-2*e,0xff141a1d,off?LINE:BLUE);
                centered(c,s,x+kw/2,cy+9,26,off?0xff566068:bOn?WHITE:BLUE,!bOn);}
            float a=l+kw+e+4,b=r-kw-e-4;if(w>350)b-=SettingsLayout.DEF_W+4;float mid=(a+b)/2,room=b-a;   // a wide one keeps [기본값]'s place free, so the value never moves
            centered(c,name,mid,cy-5,roomFor(name,CELL_SMALL,false,room),MUTED,false);
            if(value!=null)centered(c,value,mid,cy+16,roomFor(value,CELL_NAME,true,room),dim?MUTED:BLUE,true);
            if(def!=null&&w>350){defBox[2]=r-kw-14;defBox[0]=defBox[2]-SettingsLayout.DEF_W;defBox[1]=cy-SettingsLayout.DEF_H/2;defBox[3]=defBox[1]+SettingsLayout.DEF_H;chip(c,defBox,def,null,false,false);}
            if(fresh){paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(CELL_SMALL);if(mid+NumText.width(name,paint)/2+4<=b-NewMarks.W)NewMarks.draw(c,paint,b,t+9,1);else NewMarks.draw(c,paint,r-8,t+2,1);}   // never over the name either
            return;}
        float x=r-14;boolean over=false;
        if(seg!=null){int n=seg.length;float a=SettingsLayout.segL(r,n,0,segW),k=h<50?2:4;if(bOn)round(c,a-3,t+k,a+n*segW-1,t+h-k,Look.R_BTN,Look.S2);
            for(int i=0;i<n;i++){float sx=a+i*segW;boolean on=i==segSel;String s=UiText.t(seg[i]);
                if(bOn){if(on&&!dim)round(c,sx,t+k+3,sx+segW-4,t+h-k-3,Look.R_BTN-2,T(BLUE));}else panel(c,sx,t+k,segW-4,h-2*k,on&&!dim?0xff233b46:0xff0d1012,on&&!dim?BLUE:LINE);
                if(segPics!=null&&segPics[i]!=null){float z=Math.min(segW-4,h-2*k-6)-(on?4:0),px=sx+(segW-4)/2;cellRect.set(px-z/2,cy-z/2,px+z/2,cy+z/2);c.drawBitmap(segPics[i],null,cellRect,bmpPaint);continue;}   // 앱 아이콘
                centered(c,s,sx+(segW-4)/2,cy+5,roomFor(s,14,on,segW-10),dim||(atEnd&1<<i)!=0?0xff566068:on?bOn?DARK_INK:BLUE:MUTED,on);}
            x=a-9;}
        else if(sw>=0){drawSwitch(c,x,cy,sw==1,dim);x-=SettingsLayout.SW_W+8;}
        else if(value!=null){String v=value;boolean lit=!dim&&(segSel==1||v.endsWith("›"));paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(16);over=w<240;   // a narrow one: the name over the value
            float z=roomFor(v,16,true,over?w-28:w*.6f);if(over)text(c,v,l+14,cy+17,z,lit?BLUE:MUTED,true);else{paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(z);x-=NumText.width(v,paint);text(c,v,x,cy+6,z,lit?BLUE:MUTED,true);x-=10;}}
        float room=x-l-14;String s2=null;
        if(sub!=null&&!over){paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(CELL_SUB);
            if(NumText.width(sub,paint)>room){int cut=-1;if(h>=62)for(int k=sub.indexOf(' ');k>0;k=sub.indexOf(' ',k+1)){if(NumText.width(sub.substring(0,k),paint)>room)break;cut=sub.startsWith(" · ",k)||cut<0||!sub.startsWith(" · ",cut)?k:cut;}
                if(cut<0)sub=h>=62?sub:null;else{s2=sub.substring(sub.startsWith(" · ",cut)?cut+3:cut+1);sub=sub.substring(0,cut);}}}
        float ny=over||sub!=null?s2!=null?cy-12:cy-4:cy+6;
        text(c,name,l+14,ny,roomFor(name,over?CELL_SMALL:CELL_NAME,false,over?w-28:room),over?MUTED:ink,false);
        if(fresh){paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(CELL_NAME);float e=l+14+NumText.width(name,paint)+8+NewMarks.W;if(e<=x)NewMarks.draw(c,paint,e,ny-6,1);else NewMarks.draw(c,paint,r-8,t+2,1);}   // no room behind the name: on the cell's corner, never over the name
        if(sub!=null&&!over)text(c,sub,l+14,s2!=null?cy+7:cy+15,roomFor(sub,CELL_SUB,false,room),MUTED,false);
        if(s2!=null)text(c,s2,l+14,cy+24,roomFor(s2,CELL_SUB,false,room),MUTED,false);
    }
    /** 설정 → 엔진 사운드 (SoundPane's cells; owner 12-23, 안 가): the tabs, the open one's cells, the bar under them all. */
    private void drawSoundPane(Canvas c){
        SoundPane.Cell[] cs=SoundPane.cells(SynthSet.vals,soundEngine);
        round(c,SoundPane.L,SoundPane.BAR_T,SoundPane.R,SoundPane.BAR_B,Look.R_CARD,Look.S1);   // the bar's one face
        for(int i=0;i<cs.length;i++){SoundPane.Cell q=cs[i];if(q.shown())soundCell(c,cs,i);if(rows!=null)soundRow(cs,i);}
    }
    /** "rows" · "tap" · "ui": every cell of every tab. */
    private void soundRow(SoundPane.Cell[] cs,int i){
        SoundPane.Cell q=cs[i];Row w=new Row();w.cell=q;w.p=i;w.i=q.row;w.name=q.name;w.seg=q.seg;w.dim=soundOff(q)!=null;w.l=q.l;w.t=q.t;w.w=q.r-q.l;w.h=q.b-q.t;w.info=q.type==SoundPane.NOTE;
        w.sel=soundSel(q);w.step=q.type==SoundPane.SLIDE||q.type==SoundPane.STEP;if(w.step)w.value=soundText(cs,i);
        if(q.seg!=null)w.segSel=soundAt(q);if(q.type==SoundPane.SWITCH)w.sw=soundAt(q);if(q.type==SoundPane.CYCLE)w.value=SettingsLayout.SOUND_ROUTES[soundRoute];
        if(q.type==SoundPane.LISTEN)w.value=RevPreview.held?"켬":"끔";
        rows.add(w);}
    private boolean soundSel(SoundPane.Cell q){
        if(q.type==SoundPane.TAB)return q.k==SoundPane.at();
        if(q.type==SoundPane.CHIP)return q.kind==SoundPane.fam;
        return q.type==SoundPane.TILE&&q.kind==SettingsLayout.soundKind()&&q.k==(q.kind==SynthSet.OLD?soundEngine:SynthSet.vals[SynthSet.engine(q.kind).at]);}
    /** One line, smaller when it would not fit. */
    private void line(Canvas c,String s,float x,float y,float size,float width,int color,boolean bold,boolean mid){
        paint.setTypeface(face(size,bold));paint.setTextSize(size);float m=NumText.width(s,paint);if(m>width)size*=width/m;
        if(mid)centered(c,s,x,y,size,color,bold);else text(c,s,x,y,size,color,bold);}
    private void soundCell(Canvas c,SoundPane.Cell[] cs,int i){
        SoundPane.Cell q=cs[i];float cy=(q.t+q.b)/2,cx=(q.l+q.r)/2,w=q.r-q.l;boolean sel=soundSel(q);String off=soundOff(q),nm=UiText.t(q.name),note=off!=null?off:q.note;boolean dim=off!=null;
        int ink=dim?0xff566068:WHITE;
        switch(q.type){
            case SoundPane.TAB:{float h=(q.b-q.t)/2;round(c,q.l,q.t,q.r,q.b,h,sel?Look.S3:Look.S1);if(sel)ring(c,q.l,q.t,q.r,q.b,h,2,T(BLUE));
                line(c,nm,cx,cy+6,16,w-24,sel?WHITE:MUTED,sel,true);if(q.k==3&&!sel&&NewMarks.row(SettingsLayout.SOUND,SettingsLayout.SOUND_PEDAL))NewMarks.draw(c,paint,q.r-8,q.t+3,1);return;}
            case SoundPane.CHIP:{round(c,q.l,q.t,q.r,q.b,Look.R_BTN,sel?T(0xff1c303b):Look.S1);
                line(c,nm,cx,cy+5,15,w-60,sel?BLUE:MUTED,sel,true);if(q.kind==SynthSet.B&&!sel&&NewMarks.row(SettingsLayout.SOUND,SettingsLayout.SOUND_ENGINE))NewMarks.draw(c,paint,q.r-8,cy,1);
                if(q.kind==SoundPane.USER&&!sel&&NewMarks.row(SettingsLayout.SOUND,SettingsLayout.SOUND_USER))NewMarks.draw(c,paint,q.r-8,cy,1);
                if(q.count>0){paint.setTypeface(face(15,sel));paint.setTextSize(15);text(c,q.count<COUNTS.length?COUNTS[q.count]:"",cx+Math.min(w-60,NumText.width(nm,paint))/2+7,cy+5,12,MUTED,false);}return;}
            case SoundPane.TILE:{round(c,q.l,q.t,q.r,q.b,Look.R_CARD,sel?T(0xff1c303b):Look.S1);if(sel)ring(c,q.l,q.t,q.r,q.b,Look.R_CARD,2,T(BLUE));
                boolean gone=q.kind==SynthSet.OLD&&q.k>=SettingsLayout.SOUND_SYNTH&&q.k<SettingsLayout.SOUND_LOOPS&&!EnginePackIn.ready;
                if(q.kind==SynthSet.OLD&&q.note==null){line(c,nm,q.l+10,gone?cy-1:cy+5,15,w-18,sel?BLUE:gone?MUTED:WHITE,sel,false);if(gone)line(c,UiText.t("음원팩 없음"),q.l+10,cy+14,11,w-18,MUTED,false,false);}   // a recording whose pack the phone has not brought: silent
                else{boolean fresh=q.kind==SynthSet.B&&q.k==SynthSet.RACE&&NewMarks.row(SettingsLayout.SOUND,SettingsLayout.SOUND_ENGINE)||q.kind==SynthSet.OLD&&q.k>=SettingsLayout.USER_FIRST+3&&NewMarks.row(SettingsLayout.SOUND,SettingsLayout.SOUND_USER);if(fresh)NewMarks.draw(c,paint,q.r-8,cy+13.5f,1);line(c,nm,q.l+13,cy-2,17,w-24,sel?BLUE:WHITE,sel,false);line(c,UiText.t(q.note),q.l+13,cy+18,13,w-24,sel?WHITE:MUTED,false,false);}
                return;}
            case SoundPane.WIDE:if(q.in>=0){round(c,q.l,q.t,q.r,q.b,Look.R_CARD,Look.S1);line(c,nm,q.l+14,cy+6,17,q.sl-q.l-26,ink,false,false);}soundSeg(c,q,dim);return;
            case SoundPane.CARD:{round(c,q.l,q.t,q.r,q.b,Look.R_CARD,Look.S1);paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(13);float m=NumText.width(nm,paint);text(c,nm,q.l+12,q.t+19,13,dim?0xff566068:0xffc8d3d8,false);
                if(note!=null){String s=UiText.t(note);paint.setTextSize(12);float n=NumText.width(s,paint),room=w-m-36,z=n>room?12*room/n:12;text(c,s,q.r-12-Math.min(n,room),q.t+19,z,dim?AMBER:0xff566068,false);}
                if(q.row==SettingsLayout.SOUND_SYN+SynthSet.PEDAL.at&&NewMarks.row(SettingsLayout.SOUND,SettingsLayout.SOUND_PEDAL))NewMarks.draw(c,paint,q.l+20+m+NewMarks.W,q.t+14,1);
                soundSeg(c,q,dim);return;}
            case SoundPane.SLIDE:{round(c,q.l,q.t,q.r,q.b,Look.R_CARD,Look.S1);soundKey(c,q.minusL(),q.pmT(),false,dim);soundKey(c,q.plusL(),q.pmT(),true,dim);
                float l=q.barL(),r=q.barR(),y=q.t+39,x=q.barX(soundAt(q)),d=q.barX(q.def);String v=soundText(cs,i);
                paint.setTypeface(face(15,false));paint.setTextSize(15);float vw=NumText.width(v,paint);text(c,v,r-vw+6,q.t+20,15,dim?0xff566068:BLUE,false);
                line(c,dim&&note!=null?nm+" · "+UiText.t(note):nm,l-6,q.t+20,15,r-l-vw-2,ink,false,false);
                round(c,l,y-2.5f,r,y+2.5f,2.5f,Look.S3);if(x>l)round(c,l,y-2.5f,x,y+2.5f,2.5f,dim?T(0xff566068):T(BLUE));
                box(c,d-1,y-8,d+1,y+8,MUTED);paint.setColor(T(dim?0xff566068:WHITE));c.drawCircle(x,y,9,paint);return;}
            case SoundPane.SWITCH:round(c,q.l,q.t,q.r,q.b,Look.R_CARD,Look.S1);line(c,nm,q.l+14,cy-2,16,w-90,ink,false,false);line(c,UiText.t(note),q.l+14,cy+16,12,w-90,MUTED,false,false);
                drawSwitch(c,q.r-14,cy,soundAt(q)==1,dim);return;
            case SoundPane.STEP:soundKey(c,q.minusL(),q.pmT(),false,false);soundKey(c,q.plusL(),q.pmT(),true,false);
                line(c,nm,cx,cy-11,12,w-116,MUTED,false,true);line(c,soundText(cs,i),cx,cy+14,22,w-112,WHITE,false,true);return;
            case SoundPane.CYCLE:{round(c,q.l,q.t,q.r,q.b,Look.R_CARD,Look.S1);line(c,nm,q.l+14,cy-1,17,200,WHITE,false,false);line(c,UiText.t(note),q.l+14,cy+17,12,240,MUTED,false,false);
                String v=UiText.t(SettingsLayout.SOUND_ROUTES[soundRoute]);paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(17);float m=NumText.width(v,paint),z=m>320?17*320/m:17;text(c,v,q.r-16-Math.min(m,320),cy+6,z,BLUE,true);return;}
            case SoundPane.NOTE:case SoundPane.RESET:round(c,q.l,q.t,q.r,q.b,Look.R_CARD,q.type==SoundPane.RESET?Look.S2:Look.S1);
                line(c,nm,q.l+16,cy-2,16,w-32,WHITE,false,false);line(c,UiText.t(note),q.l+16,cy+16,12,w-32,MUTED,false,false);return;
            case SoundPane.LISTEN:{boolean on=RevPreview.held,no=!on&&revNote!=null&&frameTime<revNoteUntil;String s=UiText.t(on?"멈춤":no?revNote:"미리듣기");
                round(c,q.l,q.t,q.r,q.b,Look.R_BTN,on?T(BLUE):Look.S2);int fg=on?DARK_INK:no?AMBER:WHITE;
                if(no){line(c,s,cx,cy+5,15,w-16,fg,true,true);return;}
                paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(16);float m=Math.min(NumText.width(s,paint),w-52),x=cx-(m+20)/2;
                paint.setColor(T(fg));if(on)c.drawRect(x,cy-6,x+12,cy+6,paint);else{shape.reset();shape.moveTo(0,-7);shape.lineTo(12,0);shape.lineTo(0,7);shape.close();at(c,shape.kept(),x,cy);}   // drawn: the head unit's fonts may lack the glyphs
                line(c,s,x+20,cy+6,16,w-52,fg,true,false);return;}
        }
    }
    private static final String[] COUNTS=new String[24];static{for(int i=1;i<COUNTS.length;i++)COUNTS[i]=String.valueOf(i);}
    private void soundKey(Canvas c,float x,float y,boolean plus,boolean dim){round(c,x,y,x+SoundPane.PM_W,y+SoundPane.PM_H,Look.R_BTN,Look.S2);
        float cx=x+SoundPane.PM_W/2,cy=y+SoundPane.PM_H/2;paint.setColor(T(dim?0xff566068:WHITE));c.drawRect(cx-6,cy-1,cx+6,cy+1,paint);if(plus)c.drawRect(cx-1,cy-6,cx+1,cy+6,paint);}
    private void soundSeg(Canvas c,SoundPane.Cell q,boolean dim){
        int n=q.seg.length,at=soundAt(q);round(c,q.sl-3,q.st-3,q.sl+n*q.sw+3,q.st+q.sh+3,Look.R_BTN,Look.S2);
        for(int k=0;k<n;k++){float x=q.segL(k);boolean on=k==at;if(on)round(c,x,q.st,x+q.sw,q.st+q.sh,Look.R_BTN-2,dim?Look.S3:T(BLUE));
            line(c,UiText.t(q.seg[k]),x+q.sw/2,q.st+q.sh/2+5,14,q.sw-10,dim?0xff566068:on?DARK_INK:MUTED,on&&!dim,true);}}
    /** 경사 단위's second line: the zero in use, or what the button waits for. */
    private static String gradeZeroText(){
        if(Grade.zero!=0)return UiText.t("영점")+" "+Fmt.f("%+.1f",Grade.zero)+" %";
        int z=Grade.zeroState;return z==Grade.READY?"영점 가능 · 평지일 때만":z==Grade.TILTED?"영점 안 됨 · 경사 2 % 넘음":z==Grade.SETTLING?"영점 · 정차 값 확인 중":"영점 · 평지에 정차 후";
    }
    /** 설정 → 내비 (VehicleDash fills it from NaviPatchStatus / NaviPatchService and its own switches): the patch state
     *  (NaviPatchStatus order), the install in progress (step: a UiText key, detail: the failure), driving (설치 blocked),
     *  the OSD / HUD switches and the opacity index (SettingsLayout.NAVI_ALPHAS). */
    /** NaviPatchService's detail, each ' · ' piece translated (paths and sizes pass through), cut to fit the row (Latin is narrower). */
    static String naviDetail(String d){StringBuilder b=new StringBuilder();for(String p:d.split(" · ")){if(b.length()>0)b.append(" · ");b.append(UiText.t(p));}
        int max="en".equals(UiText.language())?62:44;return b.length()>max?b.substring(0,max-1)+"…":b.toString();}
    public static final class NaviView{public int state=1,percent=-1,alpha,version,latest;public String step="",detail="";public boolean busy,error,driving,osd,hud,mini=true,safety=true,map;
        /** 지도 자주 그리기 in the installed patch (NaviPatcher.MAP_NONE · MAP_ON · MAP_UNFIT). */
        public int mapIn;
        /** The installed patch is not as the switch says: 다시 설치 (NaviPatcher.mapPaceStale). */
        public boolean mapStale(){return SettingsLayout.MAP_PACE&&(state==2||state==3||state==5)&&(map?mapIn==0:mapIn==1);}}
    public NaviView navi=new NaviView();
    /** 진단 → 개발자 항목 open (VehicleDash). */
    public boolean devOpen;
    /** 진단 → 연결 상태 open (VehicleDash). */
    public boolean linkOpen;
    /** 진단 → USB 디버깅: the port's state (UsbDebugControl.status, read by VehicleDash when the pane opens and after a
     *  switch) and the start-up option (BootReceiver turns debugging on after a boot when it is set). */
    public String usbStatus="";public boolean usbAtBoot;/** 시동 때 계기판 열기 as the settings show it (BootReceiver reads the preference). */static boolean openAtStart;
    /** 진단 → 폰 연결: the chosen phone's name (null = 끔) and 연결됨 / 재시도 중 (VehicleDash.usbRefresh). */
    public String btOutName,btOutState="";
    // --- 글꼴 pane (VehicleDash fills FontView from FontManager; drawn here only) ---
    /** The rows (names and details already in the display language), each row's own regular typeface when loaded, the set
     *  row (current), the picked row and its regular / bold for the preview, the first row shown, and the state lines. */
    public static final class FontView{
        public String[] names={},details={};public boolean[] usable={};public Typeface[] faces={};public int current=-1,pick=-1,top;
        public Typeface regular,bold;public Bitmap image;public boolean scanned,busy,loading,pending,root;public long free=-1;public String currentName="",refusal;
    }
    private FontView fontView=new FontView();
    public void setFonts(FontView v){if(v!=null)fontView=v;}
    private static final String[] FONT_SAMPLE={"가나다라 i30 PD 계기판","목적지까지 12.4 km","서울특별시 강남구 테헤란로 152","ABCDEFG abcdefg 0123456789"};
    private static final float[] FONT_SAMPLE_SIZE={26,21,16,16};
    /** Text in a given typeface, shrunk to width. */
    private void faceText(Canvas c,String s,Typeface face,boolean fakeBold,float x,float y,float size,float width,int color){
        paint.setColor(T(color));paint.setTypeface(face!=null?face:Typeface.DEFAULT);paint.setFakeBoldText(fakeBold);paint.setTextSize(size);
        float m=paint.measureText(s);if(m>width)paint.setTextSize(size*width/m);
        c.drawText(s,x,y,paint);paint.setFakeBoldText(false);
    }
    private void drawFontPane(Canvas c){
        FontView f=fontView;int n=f.names.length;float L=SettingsLayout.PANE_L,R=SettingsLayout.FL_R,rw=R-L-24;
        for(int i=0;i<SettingsLayout.FONT_ROWS;i++){
            int k=f.top+i;if(k>=n)break;
            boolean sel=k==f.pick,cur=k==f.current,ok=f.usable[k];float t=SettingsLayout.fontRow(i);
            panel(c,L,t,R-L,SettingsLayout.FL_ROW_H,sel?0xff1c303b:ok?PANEL:0xff08090a,sel?BLUE:LINE);
            faceText(c,(cur?"● ":"")+f.names[k],f.faces[k],false,L+12,t+22,17,rw,ok?(sel?WHITE:0xffc9d6dc):MUTED);
            fitted(c,f.details[k],L+12,t+39,11,rw,cur?BLUE:MUTED);
        }
        if(!f.scanned)text(c,UiText.t(f.busy?"글꼴을 찾는 중…":"새로고침 → 글꼴 찾기"),L+12,SettingsLayout.TOP+30,14,MUTED,false);
        boolean up=f.top>0,down=f.top+SettingsLayout.FONT_ROWS<n;
        chip(c,SettingsLayout.fontBox(SettingsLayout.FONT_UP),"▲",null,false,!up);
        chip(c,SettingsLayout.fontBox(SettingsLayout.FONT_DOWN),"▼",null,false,!down);
        chip(c,SettingsLayout.fontBox(SettingsLayout.FONT_SCAN),UiText.t("새로고침"),null,false,f.busy);
        float hy=SettingsLayout.FB_T+SettingsLayout.FB_H;
        fitted(c,UiText.t("순정 · 앱에 포함된 글꼴 · 내비에 설치된 글꼴"),L+2,hy+20,11,R-L-4,MUTED);
        fitted(c,UiText.t("적용 → 재부팅 뒤 반영"),L+2,hy+38,11,R-L-4,MUTED);
        // the preview of the picked row, in its own regular and bold
        float PL=SettingsLayout.FP_L,PR=SettingsLayout.PANE_R,top=SettingsLayout.TOP+2,pw=PR-PL-20;
        panel(c,PL,top,PR-PL,SettingsLayout.FP_B-top,0xff0b0f12,LINE);
        text(c,UiText.t("미리보기"),PL+10,top+18,11,MUTED,true);
        boolean picked=f.pick>=0&&f.pick<n;float mid=(PL+PR)/2,my=(top+SettingsLayout.FP_B)/2+5;
        if(!picked)centered(c,UiText.t("왼쪽에서 글꼴 선택"),mid,my,14,MUTED,false);
        else if(f.loading)centered(c,UiText.t("불러오는 중…"),mid,my,14,MUTED,false);
        else if(f.image!=null){paint.setColor(T(WHITE));c.drawBitmap(f.image,PL+6,top+24,paint);   // baked (FontPreviews): baselines as below
            fitted(c,f.details[f.pick],PL+10,SettingsLayout.FP_B-12,11,pw,MUTED);}
        else if(f.regular==null)centered(c,UiText.t("글꼴 열기 실패"),mid,my,14,MUTED,false);
        else{float y=top+56;
            for(int i=0;i<FONT_SAMPLE.length;i++){boolean bold=i==1;
                faceText(c,FONT_SAMPLE[i],bold&&f.bold!=null?f.bold:f.regular,bold&&f.bold==null,PL+10,y,FONT_SAMPLE_SIZE[i],pw,WHITE);y+=FONT_SAMPLE_SIZE[i]+22;}
            fitted(c,f.details[f.pick],PL+10,SettingsLayout.FP_B-12,11,pw,MUTED);}
        // the state: what system_fonts.xml says now, a reboot still owed, the space, and why this head unit is not changed
        float st=SettingsLayout.FS_T;
        panel(c,PL,st,PR-PL,SettingsLayout.FS_B-st,PANEL,LINE);
        if(f.scanned){
            fitted(c,UiText.t("설정된 글꼴")+"  "+f.currentName,PL+10,st+24,13,pw-60,WHITE);
            fitted(c,UiText.t(f.pending?"재부팅 뒤 반영":"지금 글꼴과 같음"),PL+10,st+48,12,pw,f.pending?AMBER:MUTED);
            String line=f.refusal!=null?f.refusal:f.free>=0?String.format(Locale.US,UiText.t("시스템 남은 공간")+" %.1f MB",f.free/1048576.0):"";
            fitted(c,line,PL+10,st+72,11,pw,f.refusal!=null?AMBER:MUTED);
        }
        if(f.busy){paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(12);String w=UiText.t("작업 중…");text(c,w,PR-10-paint.measureText(w),st+24,12,BLUE,true);}
        chip(c,SettingsLayout.fontBox(SettingsLayout.FONT_APPLY),UiText.t("선택한 글꼴 적용"),null,false,!f.scanned||f.refusal!=null||!picked||f.busy);
        chip(c,SettingsLayout.fontBox(SettingsLayout.FONT_REBOOT),UiText.t("재부팅"),null,f.pending,false);
    }
    // --- 플로팅 pane: preview, switches, button rows, and the cell chooser sheet ---
    private int floatEdit=-1,floatSel,floatEditSig=-1,floatEditGraph,floatEditTab;
    /** edit: the cell whose chooser is open (-1 none); sel: the cell shown in the right box; sig / graph: the chooser's pick. */
    public void setFloatEdit(int edit,int sel,int sig,int graph,int tab){floatEdit=edit;floatSel=sel;floatEditSig=sig;floatEditGraph=graph;floatEditTab=tab;}
    /** A button with its label centred (and a small second line); on = the chosen one. */
    private void chip(Canvas c,float[] b,String label,String sub,boolean on,boolean dim){
        if(bOn)round(c,b[0],b[1],b[2],b[3],Look.R_BTN,on?T(BLUE):dim?Look.S1:Look.S2);   // B: the chosen one filled with the accent (as button() and the segments), no edge
        else{panel(c,b[0],b[1],b[2]-b[0],b[3]-b[1],on?0xff233b46:dim?0xff0a0c0d:0xff111415,on?BLUE:LINE);   // dim: not available now
            if(on){box(c,b[0]+9,b[3]-3,b[2]-9,b[3]-1,BLUE);}}
        float cx=(b[0]+b[2])/2,cy=(b[1]+b[3])/2;int ink=dim?0xff566068:on?(bOn?DARK_INK:WHITE):0xffc8d3d8;
        float room=b[2]-b[0]-12;paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(14);float ls=Math.min(14,14*room/Math.max(1,paint.measureText(label)));
        if(sub==null)centered(c,label,cx,cy+5,ls,ink,true);
        else{centered(c,label,cx,cy-1,ls,ink,true);paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(11);centered(c,sub,cx,cy+14,Math.min(11,11*room/Math.max(1,paint.measureText(sub))),on?(bOn?DARK_INK:BLUE):MUTED,false);}
    }
    private String floatValue(int sig){
        if(FloatPanel.quad(sig))return samples==null?"—":FloatPanel.inline(samples,sig);
        if(FloatPanel.calc(sig)||FloatPanel.train(sig)){float v=FloatPanel.value(samples,sig);return Float.isNaN(v)?"—":FloatPanel.valText(samples,sig,v)+" "+FloatPanel.unit(sig);}   // 계산 값: the trip, the last corner / 0-100
        if(sig==FloatPanel.BAT4)return floatValue(Telemetry.BAT_VOLTAGE)+" · "+floatValue(Telemetry.BAT_SOC);
        if(sig==FloatPanel.WX)return Wx.temp.isEmpty()?"—":UiText.t(Wx.name)+" "+Wx.temp;
        if(samples==null||sig<0||sig>=samples.length||samples[sig]==null||!samples[sig].valid)return "—";
        String u=Telemetry.UNITS[sig];return Tiles.text(sig,samples[sig].value)+(u==null||u.isEmpty()?"":" "+u);
    }
    private void drawFloatPane(Canvas c){
        if(frameTime-floatPaneAt>1500||frameTime<floatPaneAt)FloatPanel.dayNightReset();floatPaneAt=frameTime;FloatPanel.dayNight(samples,frameTime);   // FloatService is stopped here: judge the side in use ourselves (frameTime = elapsedRealtime); the pane redraws at 1 Hz, a longer gap = it just opened
        boolean off=FloatPanel.shape==FloatPanel.OFF;int shape=off?FloatPanel.lastShape:FloatPanel.shape,n=FloatPanel.count,size=FloatPanel.size;
        float w=FloatPanel.outW(shape,n,size),h=FloatPanel.outH(shape,n,size),zx=FloatPanel.outX(shape,n,size),zy=FloatPanel.outY(shape,n,size);float[][] cells=FloatPanel.cellRects(shape,n,size);   // zx, zy: 가로 · 세로 배율 apart
        box(c,SettingsLayout.PANE_L-6,SettingsLayout.TOP,800,480,0xff040506);   // opaque: the dashboard behind must not show between the buttons
        // the preview well: the window as it will look (real size when it fits), the chosen cell outlined
        box(c,SettingsLayout.FW_L,SettingsLayout.FW_T,SettingsLayout.FW_R,SettingsLayout.FW_B,0xff0b0f12);
        float k=SettingsLayout.floatPreviewScale(w,h),px=SettingsLayout.floatPreviewX(w,h),py=SettingsLayout.floatPreviewY(w,h);
        if(samples!=null){c.save();c.translate(px,py);c.scale(k*zx,k*zy);FloatPanel.drawStill(c,shape,n,size,FloatPanel.example(),profile,frameTime);c.restore();}
        int sel=Math.min(floatSel,cells.length-1);float[] cr=cells[sel];float sx=px+cr[0]*k,sy=py+cr[1]*k,cw=cr[2]-cr[0],ch=cr[3]-cr[1];
        if(off){box(c,px,py,px+w*k,py+h*k,0xb0040506);centered(c,UiText.t("꺼져 있음"),px+w*k/2,py+h*k/2+6,16,MUTED,true);}
        else{paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2);paint.setColor(T(BLUE));
            if(FloatPanel.round()){c.save();c.translate(sx,sy);c.scale(1,ch/cw);c.drawCircle(cw*k/2,cw*k/2,cw*k/2,paint);c.restore();}else c.drawRect(sx+2,sy+2,sx+cw*k-2,sy+ch*k-2,paint);paint.setStyle(Paint.Style.FILL);}
        {String t=UiText.t("칸을 누르면 값 바꾸기"),z=k<.999f?UiText.t("축소"):k>1.001f?UiText.t("확대"):null;   // two lines beside the button
            text(c,t,SettingsLayout.FW_L+8,SettingsLayout.FW_B-(z==null?18:25),roomFor(t,11,false,114),MUTED,false);if(z!=null)text(c,z,SettingsLayout.FW_L+8,SettingsLayout.FW_B-10,11,MUTED,false);}
        {float[] b=SettingsLayout.floatBox(SettingsLayout.F_REAL);chip(c,b,UiText.t("실제 크기로 보기")+"  ›",null,false,false);if(NewMarks.row(SettingsLayout.FLOAT,SettingsLayout.F_REAL))NewMarks.draw(c,paint,b[2]-4,b[1],1);}
        // the page's cells (SettingsLayout.F_TARGETS)
        for(int t:SettingsLayout.F_TARGETS)if(t!=SettingsLayout.F_POWER||SettingsLayout.POWER_ON)floatCell(c,t,off,shape,n,size,sel);
        if(floatEdit==SettingsLayout.SKIN_SHEET||floatEdit==SettingsLayout.SKIN_SHEET_DAY||floatEdit==SettingsLayout.FORM_SHEET)cachedSheet(c,floatEdit);
        else{sheetBmp=null;if(floatEdit==SettingsLayout.BAR_SHEET)drawBarSheet(c);else if(floatEdit>=0)drawFloatSheet(c);}
    }
    /** One setting of the 플로팅 page. Round gauges take the theme's colours; while 계기판 따라 is on the looks are not picked here. */
    private void floatCell(Canvas c,int t,boolean off,int shape,int n,int size,int sel){
        float[] b=SettingsLayout.floatBox(t);int ends=SettingsLayout.floatEnds(t),sw=-1,pick=0,at=0;String name,sub=null,value=null;String[] seg=null;boolean dim=off,rnd=FloatPanel.round(shape),follow=FloatPanel.skin<0;
        switch(t){
            case SettingsLayout.F_ON:name="플로팅 창";sw=off?0:1;dim=false;break;
            case SettingsLayout.F_FORM:name="모양";value=FloatPanel.SHAPE_NAMES[shape];break;
            case SettingsLayout.F_AUTO:name="계기판 따라";sub=rnd?"원형 게이지는 테마 색":null;sw=follow&&!rnd?1:0;dim|=rnd;break;
            case SettingsLayout.F_DN:name="낮 · 밤";seg=SettingsLayout.F_DN_NAMES;pick=FloatPanel.dn;dim|=rnd||follow;break;
            case SettingsLayout.F_SKIN_DAY:case SettingsLayout.F_SKIN:{boolean day=t==SettingsLayout.F_SKIN_DAY;name=day?"낮 색감":"밤 색감";value=FloatPanel.SKIN_NAMES[day?FloatPanel.skinDay:FloatPanel.skinNight];dim|=rnd||follow;break;}
            case SettingsLayout.F_CAM:name="단속 표시 칸";sub=String.format(Locale.US,UiText.t("%d번 칸"),sel+1);sw=FloatPanel.camSlotOn(shape,n,sel)?1:0;dim|=!SettingsLayout.NAVI_ON;break;   // this cell shows a speed camera while the navi warns of one
            case SettingsLayout.F_COUNT:name="칸 수";seg=SettingsLayout.F_COUNTS;pick=-1;for(int i=0;i<seg.length;i++)if(n==FloatPanel.COUNTS[i])pick=i;
                for(int i=0;i<seg.length;i++)if(!off&&!FloatPanel.fits(shape,FloatPanel.COUNTS[i]))at|=1<<i;break;
            case SettingsLayout.F_SIZE:name="크기";value=SettingsLayout.F_SIZES[size];at=ends(size,SettingsLayout.F_SIZES.length);break;
            case SettingsLayout.F_SCALE:{int k=FloatPanel.shownX();name="배율";value=FloatPanel.scaleText();if(FloatPanel.scaleY==0)at=(k<=FloatPanel.minScale()?1:0)|(k>=FloatPanel.maxScale()?2:0);break;}   // two ways: either key makes them one
            case SettingsLayout.F_ALPHA:name="투명도";value=SettingsLayout.F_ALPHAS[FloatPanel.alpha];at=ends(FloatPanel.alpha,SettingsLayout.F_ALPHAS.length);break;
            case SettingsLayout.F_MUSIC:if(shape==FloatPanel.LYRICS){name="가사 막대";value=FloatPanel.name(FloatPanel.lyricBar);}   // 가사 has no strip: its bar's values
                else{name="음악 띠";sw=FloatPanel.musicStrip&&shape!=FloatPanel.MUSIC?1:0;dim|=shape==FloatPanel.MUSIC;}break;   // the 음악 shape shows the track itself
            case SettingsLayout.F_POWER:name="파워 밴드 띠 / Cell";sw=FloatPanel.powerStrip?1:0;break;
            default:name="내 앱 버튼 숨김 / Cell";sw=FloatPanel.hideButton?1:0;}
        paneCell(c,b[0],b[1],b[2]-b[0],b[3]-b[1],ends,UiText.t(name),sub==null?null:UiText.t(sub),value==null?null:UiText.t(value),sw,seg,pick,SettingsLayout.F_SEG_W,dim,null,at,false);
    }
    private static int ends(int k,int n){return (k<=0?1:0)|(k>=n-1?2:0);}
    // ---- 실제 크기로 보기 (owner 12-29, 방식 A; the idea from upstream b28a97ab): the example map over the whole screen and the window on it at
    // its real size and place, drawn by the floating window's own code; both are bitmaps, made again only when what they show changes,
    // so a drag moves a picture. VehicleDash keeps the place (FloatPlace) and takes the touches.
    /** The view, while it may be open (VehicleDash). */
    public FloatPlace real;
    private Bitmap realMap,realWin;private int realMapNight=-1,realKey;
    private void realDrop(){realMap=ClusterKit.recycle(realMap);realWin=ClusterKit.recycle(realWin);realMapNight=-1;realKey=0;}
    private void drawFloatReal(Canvas c){
        FloatPlace f=real;int nt=f.night?1:0;boolean was=b(true);
        if(realMap==null||realMapNight!=nt){realMap=canvasBitmap(realMap,800,480,Bitmap.Config.RGB_565);FloatMap.draw(new Canvas(realMap),!f.night);realMapNight=nt;}
        c.drawBitmap(realMap,0,0,null);
        int n=FloatPanel.count,size=FloatPanel.size,key=((floatKey(nt)*31+FloatPanel.scaleY)*31+f.w)*31+f.h;
        if(realWin==null||realKey!=key){boolean car=DayNight.HOLD.night;
            realWin=canvasBitmap(realWin,Math.max(1,f.w),Math.max(1,f.h));Canvas b=new Canvas(realWin);b.scale(FloatPanel.outX(f.shape,n,size),FloatPanel.outY(f.shape,n,size));
            DayNight.HOLD.night=f.night;   // the car's day or night as picked here, for this drawing only
            try{FloatPanel.drawStill(b,f.shape,n,size,FloatPanel.example(),profile,frameTime);}finally{DayNight.HOLD.night=car;Look.sync(car);}
            realKey=key;}
        c.drawBitmap(realWin,f.x,f.y,null);
        if(!f.dragging()){int l=f.barL(),t=f.barT();   // not under a finger's way
            round(c,l,t,l+FloatPlace.BAR_W,t+FloatPlace.BAR_H,Look.R_CARD,Look.S1);
            boolean one=FloatPanel.scaleY==0;int at=FloatPanel.shownX();
            for(int i=0;i<5;i++){boolean on=i==FloatPlace.CLOSE||i==(f.night?FloatPlace.NIGHT:FloatPlace.DAY),end=one&&(i==FloatPlace.MINUS&&at<=FloatPanel.minScale()||i==FloatPlace.PLUS&&at>=FloatPanel.maxScale());
                float[] b=f.box(i);
                if(i<=FloatPlace.PLUS){round(c,b[0],b[1],b[2],b[3],Look.R_BTN,Look.S2);centered(c,i==FloatPlace.MINUS?"−":"+",(b[0]+b[2])/2,(b[1]+b[3])/2+9,26,end?0xff566068:WHITE,false);}
                else chip(c,b,UiText.t(REAL_KEYS[i]),null,on,false);}
            float mid=(f.box(FloatPlace.MINUS)[2]+f.box(FloatPlace.PLUS)[0])/2;String sc=FloatPanel.scaleText(),note=f.note(),line=f.w+" × "+f.h+(note==null?"":"  ·  "+UiText.t(note));
            centered(c,UiText.t("배율"),mid,t+25,12,MUTED,false);centered(c,sc,mid,t+47,roomFor(sc,16,true,120),BLUE,true);
            centered(c,line,l+FloatPlace.BAR_W/2f,t+70,roomFor(line,12,false,FloatPlace.BAR_W-20),note==null?MUTED:WHITE,false);}
        bBack(was);
    }
    private static final String[] REAL_KEYS={"","","낮","밤","닫기"};
    /** What a picture of the floating window depends on. */
    private int floatKey(int which){
        int key=which;key=key*31+FloatPanel.shape;key=key*31+FloatPanel.lastShape;key=key*31+FloatPanel.count;key=key*31+FloatPanel.size;key=key*31+FloatPanel.scale;
        key=key*31+FloatPanel.skin;key=key*31+FloatPanel.skinNow();key=key*31+FloatPanel.color;key=key*31+FloatPanel.alpha;
        key=key*31+FloatPanel.dn;key=key*31+FloatPanel.skinDay;key=key*31+FloatPanel.skinNight;
        key=key*31+(FloatPanel.musicStrip?1:0)+(FloatPanel.powerStrip?2:0)+FloatPanel.lyricBar*4;key=key*31+FloatPanel.lyricSize;key=key*31+java.util.Arrays.hashCode(FloatPanel.cells);key=key*31+java.util.Arrays.hashCode(FloatPanel.graphs);
        key=key*31+Theme.current().id.hashCode();key=key*31+UiText.language().hashCode();key=key*31+(profile==null?0:profile.hashCode());key=key*31+(samples==null?0:1);
        key=key*31+FloatMusic.sheetKey();   // not the position: the progress bars in the sheet stay where they were drawn
        return key;
    }
    /** The 모양 / 색감 sheets draw 17-20 small windows: drawn once into a bitmap and shown from it until something they show changes
     *  (a tap on the sheet redrew every window and lagged). */
    private Bitmap sheetBmp;private int sheetKey;
    private void cachedSheet(Canvas c,int which){
        int key=floatKey(which);
        if(sheetBmp==null||sheetKey!=key){
            if(sheetBmp==null)sheetBmp=Bitmap.createBitmap(800,480,Bitmap.Config.ARGB_8888);else sheetBmp.eraseColor(0);
            Canvas sc=new Canvas(sheetBmp);if(which==SettingsLayout.FORM_SHEET)drawFormSheet(sc);else drawSkinSheet(sc,which==SettingsLayout.SKIN_SHEET_DAY);sheetKey=key;}
        c.drawBitmap(sheetBmp,0,0,null);
    }
    /** 가사 막대 고르기: FloatPanel.CHOICES as tiles on the 모양 sheet's grid, each with its value now; a value the car lacks is dim.
     *  Text only, so drawn each time (the pane redraws once a second). */
    private void drawBarSheet(Canvas c){
        box(c,0,0,800,480,0xc0000000);
        panel(c,SettingsLayout.F_SH_L,SettingsLayout.SH_T,SettingsLayout.F_SH_R-SettingsLayout.F_SH_L,SettingsLayout.SH_B-SettingsLayout.SH_T,0xff101315,LINE);
        text(c,UiText.t("가사 막대"),SettingsLayout.F5_X,SettingsLayout.SH_T+30,18,WHITE,true);
        text(c,UiText.t("가사 위 막대에 보일 값 · 누르면 바로 적용"),SettingsLayout.F5_X+120,SettingsLayout.SH_T+30,11,MUTED,false);
        for(int i=0;i<FloatPanel.CHOICES.length;i++){int sig=FloatPanel.CHOICES[i];float[] b=SettingsLayout.tile5(i);boolean on=sig==FloatPanel.lyricBar,ok=FloatPanel.available(sig,profile);
            panel(c,b[0],b[1],b[2]-b[0],b[3]-b[1],on?0xff1c303b:0xff0b0f12,on?BLUE:LINE);
            text(c,UiText.t(FloatPanel.CHOICE_NAMES[i]),b[0]+10,b[1]+24,15,!ok?LINE:on?WHITE:MUTED,true);
            if(ok)text(c,floatValue(sig),b[0]+10,b[3]-14,13,on?BLUE:MUTED,false);}
        {float[] a=SettingsLayout.tile5(SettingsLayout.LYR_SIZE_SLOT);text(c,UiText.t("가사 글씨"),a[0]+4,a[1]+24,15,WHITE,true);   // 가사 글씨 (owner 12-10)
         for(int i=0;i<FloatSettings.SIZES.length;i++)chip(c,SettingsLayout.lyricSizeBox(i),UiText.t(FloatSettings.SIZES[i]),null,FloatPanel.lyricSize==i,false);}
    }
    /** 모양 고르기: every shape drawn small with the cells' readings and the skin now; a tap picks it. */
    private void drawFormSheet(Canvas c){
        box(c,0,0,800,480,0xc0000000);
        panel(c,SettingsLayout.F_SH_L,SettingsLayout.SH_T,SettingsLayout.F_SH_R-SettingsLayout.F_SH_L,SettingsLayout.SH_B-SettingsLayout.SH_T,0xff101315,LINE);
        text(c,UiText.t("모양 고르기"),SettingsLayout.F5_X,SettingsLayout.SH_T+30,18,WHITE,true);
        text(c,UiText.t("누르면 바로 적용 · 칸 수는 모양에 맞춤"),SettingsLayout.F5_X+120,SettingsLayout.SH_T+30,11,MUTED,false);
        int cur=FloatPanel.shape==FloatPanel.OFF?FloatPanel.lastShape:FloatPanel.shape,n=FloatPanel.count;
        for(int i=0;i<FloatPanel.FORMS.length;i++){int f=FloatPanel.FORMS[i],fn=FloatPanel.fitCount(f,n);float[] b=SettingsLayout.tile5(SettingsLayout.FORM_SLOTS[i]);boolean on=f==cur;
            panel(c,b[0],b[1],b[2]-b[0],b[3]-b[1],on?0xff1c303b:0xff0b0f12,on?BLUE:LINE);
            text(c,UiText.t(FloatPanel.SHAPE_NAMES[f]),b[0]+10,b[1]+20,13,on?WHITE:MUTED,true);
            if(samples!=null){float fw=FloatPanel.width(f,fn,1),fh=FloatPanel.height(f,fn,1),s=Math.min(1,Math.min((b[2]-b[0]-16)/fw,(b[3]-b[1]-34)/fh));
                c.save();c.translate((b[0]+b[2])/2-fw*s/2,b[1]+28+(b[3]-b[1]-34-fh*s)/2);c.scale(s,s);FloatPanel.drawStill(c,f,fn,1,FloatPanel.example(),profile,frameTime);c.restore();}}
    }
    /** 낮 / 밤 색감 고르기: every skin as a tile with the chosen cell drawn in it; a tap picks it for that side. */
    private void drawSkinSheet(Canvas c,boolean day){
        box(c,0,0,800,480,0xc0000000);
        panel(c,SettingsLayout.SH_L,SettingsLayout.SH_T,SettingsLayout.SH_R-SettingsLayout.SH_L,SettingsLayout.SH_B-SettingsLayout.SH_T,0xff101315,LINE);
        String title=UiText.t(day?"낮 색감 고르기":"밤 색감 고르기");text(c,title,SettingsLayout.K_X,SettingsLayout.SH_T+30,18,WHITE,true);
        float tx=SettingsLayout.K_X+Math.max(120,paint.measureText(title)+12);fitted(c,UiText.t("지금 모양에 입힌 모습 · 누르면 바로 적용"),tx,SettingsLayout.SH_T+30,11,SettingsLayout.SH_R-16-tx,MUTED);   // the hint after the title, however long
        int keep=FloatPanel.skin,keepDn=FloatPanel.dn,cur=day?FloatPanel.skinDay:FloatPanel.skinNight,f=FloatPanel.shape==FloatPanel.OFF?FloatPanel.lastShape:FloatPanel.shape,n=FloatPanel.count;
        try{
        for(int i=0;i<FloatPanel.skinCount();i++){float[] b=SettingsLayout.tile4(i);boolean on=i==cur;
            panel(c,b[0],b[1],b[2]-b[0],b[3]-b[1],on?0xff1c303b:0xff0b0f12,on?BLUE:LINE);
            text(c,UiText.t(FloatPanel.SKIN_NAMES[i]),b[0]+10,b[1]+20,13,on?WHITE:MUTED,true);
            if(samples!=null){FloatPanel.skin=0;FloatPanel.dn=day?DayNight.DAY:DayNight.NIGHT;if(day)FloatPanel.skinDay=i;else FloatPanel.skinNight=i;float fw=FloatPanel.width(f,n,1),fh=FloatPanel.height(f,n,1),sc=Math.min(1,Math.min((b[2]-b[0]-16)/fw,(b[3]-b[1]-34)/fh));
                c.save();c.translate((b[0]+b[2])/2-fw*sc/2,b[1]+28+(b[3]-b[1]-34-fh*sc)/2);c.scale(sc,sc);FloatPanel.drawStill(c,f,n,1,FloatPanel.example(),profile,frameTime);c.restore();}}
        }finally{FloatPanel.skin=keep;FloatPanel.dn=keepDn;if(day)FloatPanel.skinDay=cur;else FloatPanel.skinNight=cur;}
    }
    /** The chooser for one cell: this car's values with their live readings, the graph buttons, 닫기; a value is the cell's at once. */
    private void drawFloatSheet(Canvas c){
        box(c,0,0,800,480,0xc0000000);
        panel(c,SettingsLayout.SH_L,SettingsLayout.SH_T,SettingsLayout.SH_R-SettingsLayout.SH_L,SettingsLayout.SH_B-SettingsLayout.SH_T,0xff101315,LINE);
        text(c,String.format(Locale.US,UiText.t("%d번 칸 값"),floatEdit+1),SettingsLayout.S_TAB_X,SettingsLayout.SH_T+32,18,WHITE,true);
        text(c,UiText.t("작은 글씨: 지금 값 · ▲: 최고값 표시 · 이 차에 없는 값은 숨김"),SettingsLayout.S_TAB_X,SettingsLayout.SH_T+52,11,MUTED,false);
        boolean round=FloatPanel.round();
        if(samples!=null){c.save();c.translate(SettingsLayout.S_CELL_X+(round?62-34:0),SettingsLayout.S_CELL_Y-(round?6:0));if(round)c.scale(.63f,.63f);
            FloatPanel.drawCell(c,FloatPanel.CARD,1,FloatPanel.example(),FloatPanel.resolve(floatEditSig,floatEdit,profile),floatEditGraph,floatEdit,frameTime);c.restore();}
        int[] gs=FloatPanel.groups(profile);int tab=Math.max(0,Math.min(floatEditTab,gs.length-1));
        chip(c,SettingsLayout.sheetTab(0),UiText.t("자동"),UiText.t(FloatPanel.name(FloatPanel.resolve(-1,floatEdit,profile))),floatEditSig<0,false);
        for(int t=0;t<gs.length;t++){float[] b=SettingsLayout.sheetTab(t+1);boolean open=t==tab;   // a group tab: open = its readings are shown
            if(bOn){if(open)round(c,b[0],b[1],b[2],b[3],Look.R_BTN,Look.accentBg());}   // B: the open group a tinted face, no bar
            else{box(c,b[0],b[1],b[2],b[3],open?0xff1c303b:0xff101315);if(open)box(c,b[0],b[1],b[0]+3,b[3],BLUE);}

            boolean mine=floatEditSig>=0&&FloatPanel.groupOf(floatEditSig)==gs[t];
            fitted(c,UiText.t(Tiles.GROUPS[gs[t]])+(mine?" ●":""),b[0]+10,b[1]+20,13,b[2]-b[0]-14,open?WHITE:MUTED);}
        int[] vs=gs.length==0?new int[0]:FloatPanel.group(gs[tab],profile);
        for(int i=0;i<Math.min(vs.length,SettingsLayout.S_MAX_VALUES);i++)chip(c,SettingsLayout.sheetValue(i),UiText.t(FloatPanel.name(vs[i])),floatValue(vs[i])+(FloatPanel.peaks(vs[i])?"  ▲":""),vs[i]==floatEditSig,false);
        if(!round&&!FloatPanel.graphsUsed()){text(c,UiText.t("그래프는 기본 스킨의 카드·띠에서만"),SettingsLayout.S_GRAPH_X,SettingsLayout.S_GRAPH_Y+SettingsLayout.S_GRAPH_H/2+5,13,MUTED,false);}
        else if(round){text(c,UiText.t("그래프는 기본 스킨의 카드·띠에서만"),SettingsLayout.S_GRAPH_X,SettingsLayout.S_GRAPH_Y+SettingsLayout.S_GRAPH_H/2+5,13,MUTED,false);}
        else for(int g=0;g<FloatPanel.GRAPH_NAMES.length;g++){float[] b=SettingsLayout.sheetGraph(g);boolean on=g==floatEditGraph;
            boolean lit=on&&bOn;int mark=lit?DARK_INK:BLUE;   // B: the chosen one filled with the accent, its little graph in the dark ink
            if(bOn)round(c,b[0],b[1],b[2],b[3],Look.R_BTN,on?T(BLUE):Look.S2);
            else{panel(c,b[0],b[1],b[2]-b[0],b[3]-b[1],on?0xff233b46:0xff111415,on?BLUE:LINE);
                if(on)box(c,b[0]+9,b[3]-3,b[2]-9,b[3]-1,BLUE);}
            float il=b[0]+12,ir=b[0]+44,cy=(b[1]+b[3])/2;String nm=UiText.t(FloatPanel.GRAPH_NAMES[g]);int ink=lit?DARK_INK:on?WHITE:0xffc8d3d8;
            if(g==FloatPanel.BAR){box(c,il,cy-3,ir,cy+3,lit?0x5504121a:0xff2a343b);box(c,il,cy-3,il+(ir-il)*.6f,cy+3,mark);}
            else if(g==FloatPanel.LINE){shape.reset();float[] ys={.7f,.5f,.6f,.3f,.45f,.2f,.35f};
                for(int j=0;j<ys.length;j++){float xx=il+j*(ir-il)/(ys.length-1),yy=cy-10+ys[j]*20;if(j==0)shape.moveTo(xx,yy);else shape.lineTo(xx,yy);}
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2);paint.setColor(T(mark));c.drawPath(shape.kept(),paint);paint.setStyle(Paint.Style.FILL);}
            else if(g==FloatPanel.LED){float sw=(ir-il)/8;for(int j=0;j<8;j++)box(c,il+j*sw+1,cy-4,il+(j+1)*sw-1,cy+4,j<5?mark:lit?0x5504121a:0xff2a343b);}

            if(g==FloatPanel.NUM)centered(c,nm,(b[0]+b[2])/2,cy+5,14,ink,true);else fitted(c,nm,ir+8,cy+5,14,b[2]-ir-14,ink);}
        chip(c,SettingsLayout.S_CLOSE_BOX,UiText.t("닫기"),null,false,false);
    }
    private static final int DARK_INK=0xff04121a;
    /** A pane that overflows: a scroll bar right of the pane, a fade and "▼ 아래에 더 있음" while rows are below,
     *  a fade at the top once scrolled. */
    private int fadeBg;private LinearGradient fadeDown,fadeUp;
    private void drawScrollHint(Canvas c,float scroll,float max){
        if(max<=0)return;
        float L=SettingsLayout.PANE_L,R=SettingsLayout.PANE_R,top=SettingsLayout.TOP,bot=SettingsLayout.BOTTOM,h=bot-top,vis=Math.max(32,h*h/(max+h)),y=top+(h-vis)*(scroll/max);
        box(c,791,top,797,bot,0xff0f1518);box(c,791,y,797,y+vis,BLUE);
        int bg=T(0xff040506),clear=bg&0x00ffffff;
        if(fadeBg!=bg){fadeBg=bg;fadeDown=new LinearGradient(0,bot-56,0,bot,clear,bg,Shader.TileMode.CLAMP);fadeUp=new LinearGradient(0,top,0,top+20,bg,clear,Shader.TileMode.CLAMP);}   // made once per theme, not per frame
        if(scroll<max-1){paint.setShader(fadeDown);c.drawRect(L,bot-56,R,bot,paint);paint.setShader(null);
            centered(c,UiText.t("▼ 아래에 더 있음"),(L+R)/2,bot-8,13,BLUE,true);}
        if(scroll>1){paint.setShader(fadeUp);c.drawRect(L,top,R,top+20,paint);paint.setShader(null);}
    }
    /** A 화면 row being dragged by its grip: its display position (-1 none) and the finger's y. */
    private int dragRow=-1;private float dragY;
    public void setScreenDrag(int row,float y){dragRow=row;dragY=y;}
    /** The 화면 category as a reorderable, scrollable list: a mini preview, the name, 사용/미사용, and ▲▼ to move it. */
    private void drawScreenList(Canvas c){
        int[] ord=ClusterPicker.rows(order,hidden,fav);rowFav=ClusterPicker.favOf(ord);   // the screens in use with the favourites line, the 미사용 line, the screens switched off
        float L=SettingsLayout.PANE_L,R=SettingsLayout.PANE_R,rh=SettingsLayout.SCREEN_ROW_H,top=SettingsLayout.TOP,bot=SettingsLayout.BOTTOM;
        boolean drag=dragRow>=0&&dragRow<ord.length;
        thumbBudget=listHeld?0:1;   // one preview made a frame: each is a whole screen drawn small; none under a finger
        thumbsLook();
        c.save();c.clipRect(L-6,top,800,bot);
        for(int p=0;p<ord.length;p++){
            float t=top+p*rh-settingsScroll;
            if(t+rh<top||t>bot)continue;
            if(drag&&p==dragRow){box(c,L,t+4,R,t+rh-4,0xff08090a);continue;}   // the lifted row's empty place
            screenRow(c,p,ord.length,ord[p],t,0,false);
        }
        if(drag){int to=SettingsLayout.dropRow(dragY,settingsScroll);if(ord[dragRow]==ClusterPicker.LINE&&to==0)to=1;   // the line lands under the first screen
            float ly=top+(to>dragRow?to+1:to)*rh-settingsScroll;
            box(c,L,ly-2,R,ly+1,BLUE);   // where it lands
            screenRow(c,dragRow,ord.length,ord[dragRow],dragY-rh/2,8,true);}
        c.restore();
        for(int s:ord)if(thumbBudget<=0&&thumbDisk==null)break;else if(s>=0)thumb(s);   // every kept one asked for in the first frame; a frame with none to make makes the next one down the list
        if(maker!=null&&!thumbsMissing(ord))maker=null;   // all there: the second renderer goes
        drawScrollHint(c,settingsScroll,SettingsLayout.maxScreenScroll());
        if(undoUntil>frameTime){float[] b=SettingsLayout.UNDO_BOX;   // 되돌리기 (VehicleDash.undoScreens)
            panel(c,b[0],b[1],b[2]-b[0],b[3]-b[1],0xff1c303b,BLUE);
            centered(c,undoText+"  ·  "+UiText.t("되돌리기"),(b[0]+b[2])/2,(b[1]+b[3])/2+6,16,WHITE,true);}
    }
    /** 되돌리기 bar: shown until undoUntil (elapsedRealtime), its line e.g. "레이스 미사용". */
    public volatile long undoUntil;public volatile String undoText="";
    /** The favourites line, a row like the screens (dragged by its grip, ▲▼): above it the header strip's screens, below
     *  it the ones only the list shows. Arrows say which side is which. */
    private int rowFav;   // the favourites line's row in the list on show
    /** The 미사용 line: fixed (no grip, no buttons); the screens under it are switched off. */
    private void offRow(Canvas c,float t){
        float L=SettingsLayout.PANE_L,R=SettingsLayout.PANE_R,rh=SettingsLayout.SCREEN_ROW_H,m=t+rh/2;
        box(c,L+30,m-1,R-12,m+1,MUTED);
        tri(c,L+38,m+15,false,MUTED);text(c,UiText.t("미사용 · 상단 바와 목록에 안 나옴"),L+54,m+20,13,MUTED,true);
    }
    private void lineRow(Canvas c,int p,int n,float t,float dx,boolean lifted){
        float L=SettingsLayout.PANE_L+dx,R=SettingsLayout.PANE_R+dx,rh=SettingsLayout.SCREEN_ROW_H,m=t+rh/2;
        if(lifted)box(c,L,t+4,R,t+rh-4,0xff1c303b);
        for(int k=-1;k<=1;k++)box(c,L+5,m+k*6-1,L+19,m+k*6+1,STAR);   // the grip
        float lx=L+30,le=SettingsLayout.upBtnL()+dx-12;
        box(c,lx,m-1,le,m+1,STAR);
        tri(c,lx+8,m-16,true,STAR);star(c,lx+28,m-16,7,STAR);text(c,UiText.t("즐겨찾기 · 상단 바에 표시"),lx+42,m-11,13,STAR,true);
        tri(c,lx+8,m+15,false,MUTED);text(c,UiText.t("전체 목록에만 표시"),lx+24,m+20,13,MUTED,true);
        float by=t+(rh-SettingsLayout.SBTN_W)/2;
        moveBtn(c,SettingsLayout.upBtnL()+dx,by,true,p>1);   // never above the first screen
        moveBtn(c,SettingsLayout.downBtnL()+dx,by,false,p<n-1);
    }
    private void tri(Canvas c,float cx,float cy,boolean up,int color){
        paint.setStyle(Paint.Style.FILL);paint.setColor(T(color));shape.reset();
        if(up){shape.moveTo(0,-6);shape.lineTo(-7,5);shape.lineTo(7,5);}else{shape.moveTo(0,6);shape.lineTo(-7,-5);shape.lineTo(7,-5);}
        shape.close();at(c,shape.kept(),cx,cy);
    }
    /** One 화면 row at y t (shifted dx): grip, mini preview, name (a star when above the favourites line) and description,
     *  사용/미사용, ▲▼. lifted = being dragged. */
    private void screenRow(Canvas c,int p,int n,int s,float t,float dx,boolean lifted){
        if(s==ClusterPicker.LINE){lineRow(c,p,n,t,dx,lifted);return;}
        if(s==ClusterPicker.OFF){offRow(c,t);return;}
        float L=SettingsLayout.PANE_L+dx,R=SettingsLayout.PANE_R+dx,rh=SettingsLayout.SCREEN_ROW_H;
        boolean off=(hidden&(1L<<s))!=0;
        box(c,L,t+4,R,t+rh-4,lifted?0xff1c303b:off?0xff08090a:0xff101315);
        if(lifted)ring(c,L,t+4,R,t+rh-4,Look.R_CARD,2,T(BLUE));   // B: the row being moved, a rounded accent edge
        for(int k=-1;k<=1;k++)box(c,L+5,t+rh/2+k*6-1,L+19,t+rh/2+k*6+1,BLUE);   // the grip
        float tx0=L+24,ty0=t+(rh-TH)/2;   // the body's own 800:428 shape, centred in the row (a 76x44 box stretched it 8 % tall)
        Bitmap tb=thumb(s);
        if(tb!=null)c.drawBitmap(tb,tx0,ty0,paint);
        else box(c,tx0,ty0,tx0+TW,ty0+TH,0xff05070a);
        float tx=L+SettingsLayout.THUMB_W+8;int ink=off?MUTED:WHITE;
        String name=UiText.t(ClusterPicker.NAMES[s]);text(c,name,tx,t+rh/2-3,17,ink,true);
        if(p<rowFav){paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(17);star(c,tx+paint.measureText(name)+14,t+rh/2-9,7,off?0xff5a5330:STAR);}   // above the line: on the header strip (dim when 미사용)
        float by=t+(rh-SettingsLayout.SBTN_W)/2,ul=SettingsLayout.useL()+dx;
        fitted(c,UiText.t(ClusterPicker.DESC[s]),tx,t+rh/2+16,11,ul-tx-8,MUTED);
        round(c,ul,by,ul+SettingsLayout.USE_W,by+SettingsLayout.SBTN_W,SettingsLayout.SBTN_W/2,off?Look.S2:Look.accentBg());   // the only place that switches it (owner 12-14): a B pill, 사용 tinted with the accent

        centered(c,UiText.t(off?"미사용":"사용"),ul+SettingsLayout.USE_W/2,by+SettingsLayout.SBTN_W/2+5,14,off?MUTED:BLUE,true);
        moveBtn(c,SettingsLayout.upBtnL()+dx,by,true,p>0);
        moveBtn(c,SettingsLayout.downBtnL()+dx,by,false,p<n-1&&!(p==0&&rowFav==1));   // the only favourite stays above the line
    }
    private void moveBtn(Canvas c,float x,float y,boolean up,boolean on){
        float w=SettingsLayout.SBTN_W;box(c,x,y,x+w,y+w,on?0xff16232b:0xff0c0e10);
        float cx=x+w/2,cy=y+w/2;paint.setColor(T(on?BLUE:0xff2a3036));
        shape.reset();
        if(up){shape.moveTo(0,-7);shape.lineTo(-8,5);shape.lineTo(8,5);}
        else{shape.moveTo(0,7);shape.lineTo(-8,-5);shape.lineTo(8,-5);}
        shape.close();at(c,shape.kept(),cx,cy);
    }
    /** A kept shape built round (0, 0) drawn at x, y: a row that scrolls moves it without a new shape (KeyPath hashes the
     *  points, so one built at the row's y was a new path, rasterised again, every scroll frame). */
    private void at(Canvas c,Path p,float x,float y){c.save();c.translate(x,y);c.drawPath(p,paint);c.restore();}
    // Mini previews for the screen list: each layout rendered once at thumbnail size and cached, rebuilt when the
    // car paint or theme changes (so the 8-bit and themed previews stay right).
    private static final int TW=(int)SettingsLayout.THUMB_W-28,TH=Math.round(TW*428/800f);   // 76 x 41: one scale both ways
    private final Bitmap[] thumbs=new Bitmap[ClusterPicker.COUNT];
    private Telemetry thModel;
    private final GaugeLayout thGauge=new GaugeLayout();
    private final GraphLayout thGraph=new GraphLayout();
    // ---- the pictures (owner 12-24): Example's values, never the car's, so one look gives one picture; kept by the app's cache
    // folder (ThumbDisk) and in memory while the list or the settings are used. A second PitRenderer draws them: the
    // screens keep their own state (needles, runs, trips), and what each kept for its picture goes at once.
    /** The disk's previews (VehicleDash); null: the phone (its own list, Board) and the PC, drawn each run. */
    static volatile ThumbDisk thumbDisk;
    /** The screens' baked faces (ClusterKit.stored); null: the phone and the PC, baked each visit. */
    static volatile ThumbDisk layerDisk;static long layerLook;private static VehicleProfile layerCar;private static int layerTarget;
    /** Its folder for the look on show; null: none kept, or a preview is being drawn. UI thread. */
    static synchronized ThumbDisk layers(){
        ThumbDisk d=layerDisk;if(d==null||layerCar==null||Example.on()||ClusterKit.phone)return null;
        long l=lookKey(layerCar,layerTarget);if(l!=layerLook){layerLook=l;d.look(l);}
        return d;
    }
    /** Runs when the disk answered (any thread): the list draws again. */
    static volatile Runnable thumbWake;
    private final ThumbDisk.Ask[] thumbAsk=new ThumbDisk.Ask[ClusterPicker.COUNT];
    private final long[] thumbKey=new long[ClusterPicker.COUNT];private long thumbLook;
    private PitRenderer maker;
    /** What every preview follows, whatever the screen: the theme and accent on show, the paint, the plate, the language, the font,
     *  B's day / night, the units, the car (fuel, gearbox, turbo, product), the redline and shift target, 토크 농담. A setting that changes
     *  how a screen looks at rest belongs here, or in screenKey when it is one screen's: ThumbKeyTest. */
    public static long lookKey(VehicleProfile p,int target){return ThumbDisk.mix(ThumbDisk.mix(styleKey(p,target),Theme.current().id),Theme.modeAccent());}
    /** lookKey but the theme. */
    private static long styleKey(VehicleProfile p,int target){
        long h=ThumbDisk.mix(3,CarPaint.index());h=ThumbDisk.mix(h,PlatePixels.narrow);
        h=ThumbDisk.mix(h,UiText.language());h=ThumbDisk.mix(h,fontKey());h=ThumbDisk.mix(h,Look.key());
        h=ThumbDisk.mix(h,Telemetry.torqueUnit*100+Telemetry.gradeUnit*10+(ClusterKit.clock12?1:0));h=ThumbDisk.mix(h,RpmText.step);
        h=ThumbDisk.mix(h,p.fuel.ordinal()*100+p.trans.ordinal()*10+(p.turbo?1:0));h=ThumbDisk.mix(h,CarModel.current().product);
        h=ThumbDisk.mix(h,(long)p.redline<<20|target);
        return ThumbDisk.mix(h,(PowerBand.onBars?1:0)+(RaceRenderer.powerLine?2:0));
    }
    /** What one screen's preview follows besides: its look or tab, its tiles, 에코's and 람다's choices, 음악's, the sky. */
    public static long screenKey(int s,VehicleProfile p,OverviewLayout ov){
        long h=ThumbDisk.mix(s,look(s));int l=s==ClusterPicker.F1?Tiles.F1:s==ClusterPicker.CLASSIC?Tiles.CLASSIC:s==ClusterPicker.TRIPLE?Tiles.TRIPLE:s==ClusterPicker.F1+PAGE_RACE?Tiles.RACE:s==ClusterPicker.F1+PAGE_RETRO?Tiles.RETRO:-1;
        if(l>=0)for(int i=0;i<Tiles.picked[l].length;i++)h=ThumbDisk.mix(h,Tiles.signal(l,i,p));
        if(s==ClusterPicker.TRIPLE)h=ThumbDisk.mix(h,look(ClusterPicker.TACHO));   // its dial wears RPM's look
        if(s==ClusterPicker.POWER)h=ThumbDisk.mix(ThumbDisk.mix(h,VirtualDyno.massKg*1000L+VirtualDyno.kPct),VirtualDyno.sheetText());
        if(s==ClusterPicker.ECO)h=ThumbDisk.mix(h,(EcoCluster.price(p)*1000L+EcoCluster.goal)*8+(EcoCluster.l100?1:0)+(EcoCluster.vsAvg?2:0)+(EcoCluster.coins?4:0));
        if(s==ClusterPicker.MANUAL)h=ThumbDisk.mix(h,(LambdaCluster.downAlways?1:0)+(LambdaCluster.FACE!=null?2:0));   // its font is read off the UI thread
        if(s==ClusterPicker.MUSIC)h=ThumbDisk.mix(h,(MusicCluster.full?1:0)+(AlbumColor.on?2:0)+MusicCluster.lyricSize*4);
        if(s==ClusterPicker.CARAUDIO)h=ThumbDisk.mix(h,ClusterKit.phone?audioShow():audioOwn());
        if(pixelScreen(s))h=ThumbDisk.mix(h,Weather.skyId());
        if(s==ClusterPicker.OVERVIEW)h=ThumbDisk.mix(h,overviewShape(ov,p));
        return h;
    }
    private static Typeface fontOf;private static long fontIs;
    /** The unit's font: the widths of a line of it (regular and bold), and the font list's and folder's dates (a new set of the same
     *  widths). The app reads the font at its start, so once a run. */
    static synchronized long fontKey(){
        if(fontOf!=null&&fontOf==Typeface.DEFAULT)return fontIs;
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);long h=5;p.setTextSize(200);
        for(int b=0;b<2;b++){p.setTypeface(b==0?Typeface.DEFAULT:Typeface.DEFAULT_BOLD);h=ThumbDisk.mix(h,Float.floatToIntBits(p.measureText("RPM 0123456789 km/h 계기판")));h=ThumbDisk.mix(h,Float.floatToIntBits(p.measureText("ABCDEFGabcdefg 속도")));}
        for(String f:new String[]{"/system/fonts","/system/etc/system_fonts.xml","/system/etc/fallback_fonts.xml","/system/etc/fonts.xml"})h=ThumbDisk.mix(h,new java.io.File(f).lastModified());
        fontOf=Typeface.DEFAULT;return fontIs=h;
    }
    /** Once a frame of the list: another look now, every picture of the old one goes. */
    private void thumbsLook(){
        long l=lookKey(profile,shiftTarget);if(l==thumbLook)return;
        thumbLook=l;java.util.Arrays.fill(thumbs,null);java.util.Arrays.fill(thumbAsk,null);ThumbDisk d=thumbDisk;if(d!=null)d.look(l);
    }
    /** Screen s's body (y 52..480) in w x h px, drawn into c with Example's values as it looks parked in the list: no NEW marks, no track. */
    void picture(Canvas c,int s,float w,float h){
        Bitmap art=ClusterKit.artwork;boolean drv=ClusterKit.driving,quiet=NewMarks.quiet;ShiftGuide.Cue sc=ClusterKit.shiftCue;int cold=ColdRpm.shown;long snap=ClusterKit.snapAt;
        Example.on(true);NewMarks.quiet=true;ClusterKit.artwork=null;ClusterKit.driving=false;ClusterKit.snapAt=Example.NOW;
        try{
            PitRenderer m=maker;if(m==null)m=maker=new PitRenderer();
            if(m.thModel==null||m.profile!=profile||m.shiftFor!=shiftTarget){m.profile=profile;m.shiftFor=shiftTarget;m.thModel=Example.data(profile);}
            CarEngine.CarState st=CarEngine.judge(m.thModel.snapshot(Example.NOW),profile,shiftTarget,Example.NOW);
            m.samples=st.samples;m.shiftTarget=st.shiftTarget;m.cue=st.cue;ClusterKit.shiftCue=st.cue;ColdRpm.shown=st.cold;m.frameTime=Example.NOW;m.overviewLayout=overviewLayout;m.clock12=clock12;
            c.save();c.scale(w/800f,h/428f);c.translate(0,-52);
            try{m.drawBodyFor(c,s);}finally{c.restore();m.letGo(s);}
        }finally{Example.on(false);NewMarks.quiet=quiet;ClusterKit.artwork=art;ClusterKit.driving=drv;ClusterKit.shiftCue=sc;ColdRpm.shown=cold;ClusterKit.snapAt=snap;}
    }
    private int shiftFor;
    /** What screen s kept to draw its one picture. */
    private void letGo(int s){
        int pg=s-ClusterPicker.F1;ClusterKit k=pg==PAGE_MANUAL?mtSport:pg==PAGE_ECO?eco:pg==PAGE_TACHO?tacho:pg==PAGE_PERFORMANCE?performanceRenderer:pg==PAGE_SHOW?showRenderer:pg==PAGE_RECORDS?recordsRenderer
            :more(pg)!=null?more(pg):isCluster(pg)?clusterRenderer.kit(pg-PAGE_CLASSIC):null;
        if(k!=null)k.trim();else if(pg==PAGE_CLASSIC)clusterRenderer.solidTrim();
    }
    /** Settings → 화면 is open and a preview of a row is still to be made (one a frame): the list wants frames until then. */
    public boolean previewsPending(){
        if(themePreviewsPending())return true;
        if(!picker||!editing||settingsCat!=SettingsLayout.SCREENS||pickSlot>=0||thModel==null)return false;
        return thumbsMissing(ClusterPicker.rows(order,hidden,fav));
    }
    /** The 화면 list is scrolled or a row dragged (VehicleDash, ListTimer.held): no preview made meanwhile. */
    public boolean listHeld;
    /** Previews made since the start. */
    int thumbsMade;
    /** Rows of the 화면 list still without a preview; -1: the list is not on show. */
    int previewsLeft(){
        if(!picker||!editing||settingsCat!=SettingsLayout.SCREENS||pickSlot>=0||thModel==null)return -1;
        int n=0;for(int s:ClusterPicker.rows(order,hidden,fav))if(s>=0&&s<thumbs.length&&thumbs[s]==null)n++;return n;
    }
    private boolean thumbsMissing(int[] rows){for(int s:rows)if(s>=0&&s<thumbs.length&&thumbs[s]==null)return true;return false;}
    /** Previews still to be made this frame (drawScreenList); one made while scrolling stalled the frame 4 to 6 times over. */
    private int thumbBudget=1;
    /** Mini preview of a screen: the kept one (the disk asked once, meanwhile null), else the real layout rendered small and kept.
     *  Null if it could not be drawn. */
    private Bitmap thumb(int s){
        if(s<0||s>=thumbs.length||thModel==null)return null;
        long key=screenKey(s,profile,overviewLayout);
        if(thumbs[s]!=null&&thumbKey[s]!=key)thumbs[s]=null;   // its look, a tile: drawn again
        ThumbDisk d=thumbDisk;boolean own=ownView(s-ClusterPicker.F1);   // a name and a line: not kept, not one of the frame's
        if(thumbs[s]==null&&d!=null&&!own){ThumbDisk.Ask a=thumbAsk[s];
            if(a==null||a.key!=key)a=thumbAsk[s]=d.ask("s"+s,key,thumbWake);
            if(!a.done)return null;
            if(a.b!=null){Bitmap b=a.b;a.b=null;if(b.getWidth()==TW&&b.getHeight()==TH){thumbs[s]=b;thumbKey[s]=key;}}}
        if(thumbs[s]==null&&(own||thumbBudget>0&&(s!=ClusterPicker.ECO||EcoCluster.ready())&&(s!=ClusterPicker.DRAG||maker().drag().ready())&&(s!=ClusterPicker.CARAUDIO||maker().audio.ready())&&(s!=ClusterPicker.CASSETTE||maker().deck().ready()))){if(!own)thumbBudget--;   // 에코's pictures are built off this thread: its row stays empty and the others go on until then
            try{
                Bitmap b=Bitmap.createBitmap(TW,TH,Bitmap.Config.RGB_565);   // as it is kept: a stored one and a fresh one are the same px
                Canvas tc=new Canvas(b);tc.drawColor(T(BG));if(own){tc.scale(TW/800f,TW/800f);tc.translate(0,-52);drawBodyFor(tc,s);}else picture(tc,s,TW,TW*428/800f);
                thumbs[s]=b;thumbKey[s]=key;if(!own)thumbsMade++;
                if(d!=null&&!own&&(s!=ClusterPicker.ECO||!EcoCluster.coins||EcoCluster.painted()))d.write("s"+s,key,b);   // 에코's car not read yet: this run's only
            }catch(Throwable e){thumbs[s]=null;}
        }
        return thumbs[s];
    }
    /** The screens the previews draw: 드래그's pictures, 카오디오's panel and 카세트's decks are read or made off this thread by them. */
    private PitRenderer maker(){if(maker==null){Example.on(true);try{maker=new PitRenderer();}finally{Example.on(false);}}return maker;}
    /** Draw a given screen's body (no header) with the values set here (picture). */
    private void drawBodyFor(Canvas c,int s){boolean was=b(false);try{bodyFor(c,s);}finally{bBack(was);}}
    private void bodyFor(Canvas c,int s){
        if(s==ClusterPicker.GRAPHS)graphRenderer.draw(c,thModel,frameTime,thGraph);
        else if(s==ClusterPicker.GAUGES)gaugeRenderer.draw(c,thModel,frameTime,thGauge);
        else if(s==ClusterPicker.F1)drawCluster(c);
        else if(s==ClusterPicker.OVERVIEW)drawDashboard(c);
        else{int pg=s-ClusterPicker.F1;
            if(pg==PAGE_PERFORMANCE)performanceRenderer.draw(c,samples,null,frameTime,profile);
            else if(pg==PAGE_SHOW)showRenderer.draw(c,samples,stats,frameTime,profile);
            else if(pg==PAGE_RACE)raceRenderer.draw(c,samples,cue,frameTime,stats,profile,false,null,null);
            else if(pg==PAGE_RECORDS)recordsRenderer.draw(c,samples,stats,frameTime,profile);
            else if(pg==PAGE_MANUAL)mtSport.frame(c,samples,thModel,stats,profile,frameTime,null);
            else if(pg==PAGE_ECO)eco.frame(c,samples,thModel,stats,profile,frameTime,null);
            else if(pg==PAGE_TACHO){tacho.shiftTarget=shiftTarget;tacho.frame(c,samples,thModel,stats,profile,frameTime,null);}
            else if(more(pg)!=null){neon.shiftTarget=shiftTarget;train.shiftTarget=shiftTarget;apex.shiftTarget=shiftTarget;apex.cue=cue;more(pg).frame(c,samples,thModel,stats,profile,frameTime,null);}
            else if(isCluster(pg))clusterRenderer.draw(c,pg-PAGE_CLASSIC,samples,frameTime,stats,profile,thModel,null);
            else if(ownView(pg))ownViewCard(c,pg);
        }
    }
    /** 내 차 and 네온 드라이브 are their own views over this one (VehicleDash.syncOverlay): their name shows until they cover it. */
    private static boolean ownView(int pg){int s=pg+ClusterPicker.F1;return s==ClusterPicker.CAR3D||s==ClusterPicker.NEON_DRIVE;}
    private void ownViewCard(Canvas c,int pg){int s=pg+ClusterPicker.F1;
        centered(c,UiText.t(ClusterPicker.NAMES[s]),400,262,26,WHITE,true);centered(c,UiText.t(ClusterPicker.DESC[s]),400,292,15,MUTED,false);}
    /** Pixel width of a header tab: its label plus side padding, with a sensible minimum. */
    /** Tab widths by label: every page measured all 26 tab labels every frame. ponytail: grows by a language's labels only. */
    private final java.util.HashMap<String,Float> tabW0=new java.util.HashMap<String,Float>();
    private float tabWidth(String label){Float w=tabW0.get(label);
        if(w==null){paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(14);w=Math.max(56f,paint.measureText(label)+24f);tabW0.put(label,w);}
        return w;}
    /** Faint chevron in the zone (HeaderTabs.ARROW) at a strip edge that has more tabs past it; dir -1 points left. */
    private void arrow(Canvas c,float x,int dir){
        float cy=HeaderTabs.TOP+HeaderTabs.H/2;shape.reset();shape.moveTo(x+dir*4,cy);shape.lineTo(x-dir*3,cy-7);shape.lineTo(x-dir*3,cy+7);shape.close();
        paint.setColor(T(0xcc91a5ae));c.drawPath(shape.kept(),paint);
    }
    private static final int MAINT_AMBER=0xffffb84d;   // the 정비 reminder band
    /** The reminder (VehicleDash.maintTick on CarEngine's tick sets it; until 0 = not shown yet). Kept here, not in VehicleDash: this class draws on a PC too. */
    public static volatile String maintBanner;static volatile long maintBannerUntil;static volatile boolean bannerMaint;   // bannerMaint: the 정비 reminder (a tap opens 정비), else a short notice
    static final float BANNER_T=56,BANNER_B=98;
    private void box(Canvas c,float l,float t,float r,float b,int color){
        if(bOn&&b-t<=2.5f&&r-l>=30&&color==LINE)return;   // B: no rules
        paint.setColor(T(color));
        if(bOn&&!square&&b-t>=24&&r-l>=24&&r-l<760){rr.set(l,t,r,b);c.drawRoundRect(rr,Look.R_CARD,Look.R_CARD,paint);return;}   // B: a big face rounded
        c.drawRect(l,t,r,b,paint);}
    private void panel(Canvas c,float x,float y,float w,float h,int fill,int edge){
        if(bOn){float r=square?0:Look.R_BTN;round(c,x,y,x+w,y+h,r,T(fill));if(edge==BLUE)ring(c,x,y,x+w,y+h,r,2,T(BLUE));return;}   // B: no frame; the chosen one keeps a clear accent edge
        if(square){paint.setColor(T(fill));c.drawRect(x,y,x+w,y+h,paint);   // F1's corner music toggle: square in every theme (item 368)
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1);paint.setColor(T(edge));c.drawRect(x,y,x+w,y+h,paint);paint.setStyle(Paint.Style.FILL);return;}
        if(ThemeShapes.cell(c,paint,shape,cellRect,x,y,x+w,y+h,T(fill),T(edge)))return;
        shape.reset();shape.moveTo(x,y);shape.lineTo(x+w-12,y);shape.lineTo(x+w,y+12);
        shape.lineTo(x+w,y+h);shape.lineTo(x+12,y+h);shape.lineTo(x,y+h-12);shape.close();
        paint.setColor(T(fill));c.drawPath(shape.kept(),paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1);paint.setColor(T(edge));c.drawPath(shape.kept(),paint);paint.setStyle(Paint.Style.FILL);
    }
    /** A value card's accent stub on its top edge; B has none (faces only). */
    /** A card's number: B thin and in text colour, else bold in color. */
    private void num(Canvas c,String s,float x,float y,float size,int color){
        if(!thin()){text(c,s,x,y,size,color,true);return;}
        boldFace=light();try{text(c,s,x,y,size,color==BLUE?WHITE:color,true);}finally{boldFace=null;}}   // B: the accent kept for state, values in text colour; a warning colour stays
    private void stub(Canvas c,float x,float y,int color){if(!bOn)box(c,x+10,y,x+53,y+2,color);}
    private void stroke(Canvas c,float x,float y,float x2,float y2,int color,float width){
        paint.setColor(T(color));paint.setStrokeWidth(width);c.drawLine(x,y,x2,y2,paint);
    }
    private void text(Canvas c,String s,float x,float y,float size,int color,boolean bold){
        paint.setColor(T(color));paint.setTextSize(size);paint.setTypeface(face(size,bold));NumText.draw(c,s,x,y,paint);
    }
    private void fitted(Canvas c,String s,float x,float y,float size,float width,int color){
        paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(size);
        float measured=widths.width(s,paint);
        NumText.room=width;try{text(c,s,x,y,measured>width?size*width/measured:size,color,false);}finally{NumText.room=0;}
    }
    /** Left-aligned numeric readout with a fixed digit cell, so a narrow 1 in the middle does not shift the other digits (no jitter). */
    private void fittedNumber(Canvas c,String s,float x,float y,float size,float width,int color){
        Typeface face=thin()?light():Typeface.DEFAULT;   // B: thin digits (시안 B 1)
        float[] d=digitW.of(paint,size,face);float dw=d[10];
        float total=0;for(int k=0;k<s.length();k++){char ch=s.charAt(k);total+=ch>='0'&&ch<='9'?dw:NumText.advance(paint,ch);}
        if(total>width&&total>0){d=digitW.of(paint,size*width/total,face);dw=d[10];}
        paint.setColor(T(color));float cx=x;
        for(int k=0;k<s.length();k++){char ch=s.charAt(k);String g=NumText.str(ch);
            if(ch>='0'&&ch<='9'){c.drawText(g,cx+(dw-d[ch-'0'])/2,y,paint);cx+=dw;}else{float gw=NumText.advance(paint,ch);c.drawText(g,cx,y,paint);cx+=gw;}}
    }
    private void ellipsis(Canvas c,String s,float x,float y,float size,float width,int color){
        paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(size);
        if(paint.measureText(s)>width){
            int lo=0,hi=s.length();while(lo<hi){int m=(lo+hi+1)/2;if(paint.measureText(s.substring(0,m)+"…")<=width)lo=m;else hi=m-1;}int end=lo;   // binary search
            if(end>0 && Character.isHighSurrogate(s.charAt(end-1)))end--;
            s=s.substring(0,end)+"…";
        }
        text(c,s,x,y,size,color,false);
    }
    /** The page already shows the track (race tab music panel, taxi radio, cassette): no track-change bar over it. */
    private boolean showsMusic(){
        return gaugeLayout==null&&symmetric&&(page==PAGE_RACE&&raceMedia||isCluster(page)&&clusterRenderer.showsMusic(page-PAGE_CLASSIC)||more(page)!=null&&more(page).showsMusic());
    }
    // ---- 길안내: the stock navigation's next turn (Tbt), a band over the top of every page while a turn is announced;
    // a tap opens it over the whole page (big arrow and distance), another tap closes it.
    public boolean tbtBig;private boolean tbtShown;
    static final float TBT_T=58,TBT_B=106;
    /** True when (x, y) is on the band, or anywhere on the page while it is open big. */
    public boolean tbtHit(float x,float y){return HeaderTabs.onChip(x,y)||tbtShown&&(tbtBig?y>52:y>=TBT_T&&y<=TBT_B&&x>=18&&x<=782);}
    /** 2026-11-30: the next turn lives in the header (a chip at the tab strip's end) and the band comes down over the page
     *  only from NEAR_M before the turn; past it (the next turn further on) the chip alone again. Nothing in a corner of
     *  the page any more: the card covered the race tab's steering panel. */
    static final float NEAR_M=300;
    private int chipDeg,chipMark;
    /** 상단 바 안내 (owner 12-11, 설정 → 내비 → 상단 바 안내 = tbtBand): one chip at the tab strip's end with the next turn
     *  (arrow, distance), the lanes and the limit sign with the camera's distance, each only while it is there; nothing at
     *  all without guidance (the weather chip then, as before). The bottom-right card of 12-11 covered the pages' cells
     *  (36's gear rows, 휠 다이노, the list) and is gone from the pages with this header (NaviHud). The turn and the camera
     *  are the stock navigation's (Tbt, SpeedCam: no patch); lanes and the road's limit come with the navigation patch v2
     *  (NaviHud sets naviLanes / naviLimit). Returns the chip's key text, or null for no chip; sets the chip fields and its
     *  width (chipW): a part that does not fit what the tabs leave goes, lanes first, then the plain limit sign. */
    private String chipText(Tbt.State s){
        chipCam=0;chipWx=0;chipTurn=null;chipCamT=null;chipLanes=null;chipLaneD=null;chipLimit=0;chipW=0;chipTun=null;chipTow=null;
        {int tun=TunnelAlert.shared().shown(frameTime);   // 터널 내기 알림 (item 291): a few seconds, then the guidance again
         if(tun!=TunnelAlert.NONE){chipTun=UiText.t(tun==TunnelAlert.ENTER?"터널 · 내기 전환":"외기 복귀");
             float room=Math.max(CHIP_MIN,HeaderTabs.END-HeaderTabs.LEFT-TABS_MIN);chipW=Math.min(room,CHIP_PAD+40+textWidth(chipTun,20,true)+10);return "tun|"+chipTun;}}
        if(tbtBand){
            SpeedCam.State cam=SpeedCam.current(frameTime);   // 단속 카메라 · 구간단속
            if(cam.on){chipCam=cam.limit*2+(cam.over()?1:0);String d=SpeedCam.distance(cam.metres);chipCamT=cam.section()?UiText.t("평균")+" "+cam.avg+" · "+d:d;}
            if(s.maneuver){float m=s.metres;chipDeg=Math.round(Tbt.arrow(s));chipMark=s.mark;chipTurn=Float.isNaN(m)||m<0?"":chipDist(m);}   // 0 m as it is (owner 12-18); "—" without a distance (ARRIVED)
            else if(Tbt.toDest(s)){chipDeg=0;chipMark=Tbt.DEST_MARK;chipTurn=chipDist(s.destKm*1000);}   // no turn yet (owner 12-18 시안 A): the pin, what is left, the arrival after it
            NaviLanes ln=naviLanes;if(ln!=null&&ln.count>0)chipLanes=ln;
            if(chipTurn!=null){String tw=s.maneuver?Tbt.towardShort(s):Tbt.etaText(s,System.currentTimeMillis());if(tw.length()>0)chipTow=tw;}   // 방면 after the distance (owner 12-17: 안 A)
            // owner 12-14 (안 B): lanes with no turn arrow get the next point's distance after them, small, as the stock row's
            // "70 m". The lanes' own distance is not in 6127 (the packer drops remainDistance); Tbt's is the nearest we have.
            // None when Tbt has none or is stale (Tbt.current: NONE after 6 s).
            if(chipTurn==null&&chipLanes!=null&&s.active&&!Float.isNaN(s.metres)&&s.metres>0)chipLaneD=chipDist(s.metres);
            if(chipCam==0&&(chipTurn!=null||chipLanes!=null))chipLimit=naviLimit;   // the road's limit beside guidance only (a camera brings its own)
            // owner 12-17: the lanes jumped sideways each time the 50 came and went. The chip's right end is fixed and it grows to
            // the left, so the sign (the road's limit, or the camera's with its distance) is its left end: it comes and goes
            // there, and the turn and the lanes on the right stay put (owner: "과속 표지가 왼쪽에 나오면").
            if(chipTurn!=null||chipCam>0||chipLanes!=null){
                float room=Math.max(CHIP_MIN,HeaderTabs.END-HeaderTabs.LEFT-TABS_MIN);
                // short of room: the lanes' distance smaller, narrower lanes, no distance, no lanes, then no plain limit sign
                chipLaneW=LANE_W;chipLaneDs=LANE_D;if(chipNeed()>room-(cruiseMark==CRUISE_OFF||!CarModel.current().cruiseLane()?0:cruiseMark==CRUISE_TEXT?HeaderTabs.CRUISE_TEXT:HeaderTabs.CRUISE_PIC))chipTow=null;   // 방면 goes first, also for the 크루즈 mark's room (kept free with the cruise off too, else the 방면 would come and go with it)
                if(chipNeed()>room)chipLaneDs=LANE_D_MIN;
                if(chipNeed()>room)chipLaneW=LANE_MIN;
                if(chipNeed()>room)chipLaneD=null;
                if(chipNeed()>room){chipLanes=null;chipLaneD=null;}
                if(chipNeed()>room)chipLimit=0;
                chipW=Math.min(room,chipNeed());
                return (chipTurn==null?"-":chipTurn)+"|"+(chipCamT==null?"":chipCamT)+"|"+chipLimit+"|"+(chipLanes==null?0:System.identityHashCode(chipLanes))+"|"+(chipLaneD==null?"":chipLaneD+chipLaneDs)+"|"+(chipTow==null?"":chipTow);}}
        // 날씨 (Wx, 12-10): what is left of the chip's place, a narrow chip; with 상단 바 날씨 off, only a 결빙 warning
        int lv=Wx.level;boolean warn=Wx.iceOn&&lv>=Wx.FROST;
        if(!Wx.headerOn&&!warn)return null;
        String t=Wx.temp;if(t.isEmpty()&&Wx.kind==Wx.K_NONE&&!warn)return null;
        chipWx=1+lv*8+Wx.kind+(Wx.night?64:0)+(Wx.iceOn?128:0);return t;
    }
    /** 날씨 칩 (owner 12-21 A: the right end stood empty in a fixed 96): as wide as the icon and the number, the same margin
     *  both sides. Digits measured as 0s, so 4° -> 5° keeps the width and only a new digit moves the tabs. chipWx: the key
     *  part (level, icon, night, 결빙 경고). */
    static final float WX_PAD=12,WX_ICON=22,WX_GAP=7;
    private int chipWx;private String wxWFor;private float wxW;
    private float wxChipW(String d){
        if(!d.equals(wxWFor)){wxWFor=d;wxW=4+WX_PAD+WX_ICON+WX_GAP+textWidth(wxText(d).replaceAll("[0-9]","0"),22,true)+WX_PAD;}   // 4: the gap left of the pill
        return wxW;}
    private static String wxText(String d){return d.length()>0?d:"—";}
    /** A tap on the weather chip (VehicleDash): the band with the details for a while. */
    public boolean wxHit(float x,float y){return chipWx>0&&HeaderTabs.onChip(x,y);}
    /** 상단 바 안내's parts (chipText). */
    private String chipTurn,chipCamT,chipLaneD;private NaviLanes chipLanes;private int chipLimit;private float chipW,chipLaneW=LANE_W,chipLaneDs=LANE_D;
    /** "70 m" / "350 m" / "1.2 km": 10 m within NEAR_M, then 50 m (the header bitmap is repainted on a change, not every 10 m). */
    private static String chipDist(float m){return m<=NEAR_M?Tbt.distance(m):m<1000?Math.round(m/50)*50+" m":Fmt.f("%.1f km",m/1000);}
    /** Set by NaviHud from the patched navigation (patch v2): the engine's lane guidance (null: none) and the road's limit (0). */
    public static volatile NaviLanes naviLanes;public static volatile int naviLimit;
    /** The tabs keep at least TABS_MIN beside the chip (one tab and its arrows); the chip is at least CHIP_MIN. */
    static final float TABS_MIN=110,CHIP_MIN=150,LANE_W=17,LANE_MIN=12,LANE_D=16,LANE_D_MIN=13,CHIP_PAD=8;
    private float chipTurnW(){if(chipTurn==null)return 0;String d=chipTurn.length()>0?chipTurn:"—";
        return 36+distW(d,22)+(chipTow==null?0:6+towW(17))+8;}
    /** 상단 바 칩의 방면 (owner 12-17, 시안 A·B·C 중 A): 거리 뒤 한 줄, 칩이 왼쪽으로 늘어남. 첫 지명만(Tbt.towardShort),
     *  TOW_MAX 넘으면 말줄임, 자리가 모자라면 먼저 뺌. 차로 줄은 오른쪽 끝에 그대로. */
    static final float TOW_MAX=120;
    private String chipTow;
    private float towW(float sz){paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(sz);return Math.min(paint.measureText(chipTow),TOW_MAX);}
    /** The sign's part at the left end: the limit sign, and a camera's distance after it. */
    private float chipCamW(){return chipCam>0?36+distW(chipCamT,20)+8:chipLimit>0?36:0;}
    /** A distance's room: at least its digits as 0s, "000 m" or "00.0 km" (1.2 km and 12.5 km alike), so 350 m -> 340 m or
     *  9.9 -> 10.0 km does not move the tabs or the chip a pixel (12-17 emulator: 12.5 km widened it). */
    private float distW(String d,float sz){return Math.max(textWidth(d,sz,true),textWidth(d.endsWith("km")?"00.0 km":"000 m",sz,true));}
    /** The chip's width for its parts now, with the gaps between them. */
    private float chipLanesW(){return chipLanes==null?0:chipLanes.count*chipLaneW+6+(chipLaneD==null?0:distW(chipLaneD,chipLaneDs)+6);}
    private float chipNeed(){float w=chipTurnW(),c=chipCamW(),ln=chipLanesW();int n=(w>0?1:0)+(c>0?1:0)+(ln>0?1:0);
        return 4+CHIP_PAD+w+ln+c+Math.max(0,n-1)*6;}
    /** 터널 내기 알림's text in the chip (null: none). */
    private String chipTun;private final RectF tunArc=new RectF();
    /** 상단 바의 크루즈 · 차로 (owner 12-29; cruise_mark): a picture or the words, one place, in CruiseLane.marks' states only. */
    static final int CRUISE_ICON=0,CRUISE_TEXT=1,CRUISE_OFF=2;public static int cruiseMark=CRUISE_ICON;
    private final Path cruisePath=new Path();
    /** 풀림 표시 (LaneOff, owner 2027-01-02), with the 크루즈 · 차로 mark's own choice: 꺼짐 in its place in the bar ... */
    static boolean laneLeft(CarEngine.CarState s){return s!=null&&s.laneLeft&&cruiseMark!=CRUISE_OFF;}
    /** ... and the lines at both sides now, 0..1; a shift warning goes first. */
    static float laneSides(CarEngine.CarState s,long now){return s==null||cruiseMark==CRUISE_OFF||s.cue!=null&&s.cue.shift?0:LaneOff.line(s.laneLine,now);}
    /** As bright as in the last frame (VehicleDash.sameFrame). */
    float sidesDrawn;
    static int sidesColor(float a){return Math.round(255*a*(DayNight.HOLD.night?.6f:1))<<24|T(AMBER)&0xffffff;}
    private void drawSides(Canvas c,float a){
        paint.setStyle(Paint.Style.FILL);paint.setColor(sidesColor(a));
        for(int x=0;x<800;x+=794){rr.set(x,60,x+6,472);c.drawRoundRect(rr,3,3,paint);}
    }
    private void drawCruise(Canvas c,int m,float w){
        float l=HeaderTabs.RIGHT+4,r=HeaderTabs.RIGHT+w,t=HeaderTabs.TOP,b=t+HeaderTabs.H,cx=(l+r)/2,cy=(t+b)/2;
        boolean left=(m&CruiseLane.LEFT)!=0;round(c,l,t,r,b,(b-t)/2,chipFace(false,left));
        boolean on=(m&CruiseLane.CRUISING)!=0,steer=(m&CruiseLane.STEERING)!=0,solid=steer||(m&CruiseLane.BOTH_SIDES)!=0,text=cruiseMark==CRUISE_TEXT&&!left;
        int line=steer?BLUE:solid?WHITE:MUTED;float h=left?17:text?18:22,top=text?(r-l)/2-18:h*.30f,foot=text?top+4:h*.62f;
        if(left){cy=t+12.5f;centered(c,UiText.t("꺼짐"),cx,b-5,12,AMBER,true);   // the picture (the words' place too) small over 꺼짐: both sides broken in two
            for(int s=-1;s<=1;s+=2)for(float a=0;a<1;a+=.6f)stroke(c,cx+s*h*(.32f+.34f*a),cy-h/2+h*a,cx+s*h*(.32f+.34f*(a+.4f)),cy-h/2+h*(a+.4f),AMBER,2.1f);}
        else if(solid||(m&CruiseLane.DOTTED)!=0)for(int s=-1;s<=1;s+=2)for(int k=0;k<(solid?1:3);k++){
            float a=solid?0:k/2.6f,e=solid?1:a+.23f;   // the lane's two sides: whole when seen, three dashes when not
            stroke(c,cx+s*(top+(foot-top)*a),cy-h/2+h*a,cx+s*(top+(foot-top)*e),cy-h/2+h*e,line,solid?3:2);}
        paint.setStyle(Paint.Style.FILL);int ink=on?BLUE:MUTED;
        if(text){centered(c,"SCC",cx,cy+4.6f,13,ink,true);return;}
        float q=h/30;paint.setColor(T(ink));rr.set(cx-7*q,cy+q,cx+7*q,cy+9*q);c.drawRoundRect(rr,2.4f*q,2.4f*q,paint);   // the car between them
        cruisePath.reset();cruisePath.moveTo(cx-5.6f*q,cy+2*q);cruisePath.lineTo(cx-3.8f*q,cy-4.5f*q);cruisePath.lineTo(cx+3.8f*q,cy-4.5f*q);cruisePath.lineTo(cx+5.6f*q,cy+2*q);cruisePath.close();c.drawPath(cruisePath,paint);
        c.drawRect(cx-6.4f*q,cy+8*q,cx-3.6f*q,cy+11.5f*q,paint);c.drawRect(cx+3.6f*q,cy+8*q,cx+6.4f*q,cy+11.5f*q,paint);
    }
    private void drawChip(Canvas h,String dist){
        float l=HeaderTabs.CHIP_L+4,r=HeaderTabs.END,t=HeaderTabs.TOP,b=t+HeaderTabs.H;
        if(chipTun!=null){   // B pill (owner 12-19, no frame); a tunnel mouth (an arch on the road), then the words
            round(h,l,t,r,b,(b-t)/2,chipFace(false,false));
            float cx=l+CHIP_PAD/2+20,cy=(t+b)/2+2;tunArc.set(cx-13,cy-11,cx+13,cy+15);
            paint.setStrokeWidth(2.4f);paint.setColor(T(WHITE));h.drawArc(tunArc,180,180,false,paint);
            stroke(h,cx-13,cy+2,cx-13,cy+9,WHITE,2.4f);stroke(h,cx+13,cy+2,cx+13,cy+9,WHITE,2.4f);stroke(h,cx-17,cy+9,cx+17,cy+9,WHITE,2);
            paint.setStyle(Paint.Style.FILL);
            float room=r-l-CHIP_PAD-44,w=textWidth(chipTun,20,true);
            text(h,chipTun,l+CHIP_PAD/2+40,b-12,w>room?20*room/w:20,WHITE,true);return;}
        if(chipWx>0){int lv=Wx.level;boolean risk=Wx.iceOn&&lv==Wx.RISK,warn=Wx.iceOn&&lv>=Wx.FROST;
            int face=chipFace(risk,warn&&!risk);round(h,l,t,r,b,(b-t)/2,face);   // B pill, no frame: a warning tints the face and the ink
            float cx=l+WX_PAD+WX_ICON/2,cy=(t+b)/2;int ink=risk?RED:warn?AMBER:WHITE;
            if(warn||lv==Wx.COLD||Wx.kind==Wx.K_SNOW||Wx.kind==Wx.K_FREEZE)flake(h,cx,cy,10,lv==Wx.COLD&&!warn?BLUE:ink);
            else wxIcon(h,cx,cy,Wx.kind,Wx.night,face);
            text(h,wxText(dist),cx+WX_ICON/2+WX_GAP,b-11,22,ink,true);return;}
        boolean hot=(chipCam&1)!=0;
        // B face, no frame (owner 12-19). Corners R_BTN, not a pill: a pill's ends would put an edge lane, its pocket line or the sign outside (owner 12-14)
        int face=chipFace(hot,false);round(h,l,t,r,b,Look.R_BTN,face);
        float tw=chipTurnW(),cw=chipCamW(),lw=chipLanesW(),gaps=(tw>0?1:0)+(cw>0?1:0)+(lw>0?1:0)-1,
            fixed=lw+(cw>0?36:0)+(tw>0?44:0),
            k=Math.min(1,(r-l-CHIP_PAD-Math.max(0,gaps)*6-fixed)/Math.max(1,tw+cw-(cw>0?36:0)-(tw>0?44:0)));   // the texts shrink when the room is short
        float x=l+CHIP_PAD/2,cy=(t+b)/2;
        if(cw>0){camSign(h,x+18,cy,15,chipCam>0?chipCam/2:chipLimit);   // the sign first (owner 12-17): it comes and goes at the chip's moving end
            if(chipCam>0){text(h,chipCamT,x+36,b-12,20*k,hot?RED:WHITE,true);x+=36+distW(chipCamT,20*k)+8+6;}else x+=36+6;}
        if(tw>0){mark(h,x+18,cy,11,chipMark,chipDeg,WHITE);   // 11: the band's margin rule in the 38 px chip (owner 12-21)
           String d=chipTurn.length()>0?chipTurn:"—";
            text(h,d,x+36,b-11,22*k,WHITE,true);float dw=distW(d,22*k);
            if(chipTow!=null)ellipsis(h,chipTow,x+36+dw+6,b-12,17,TOW_MAX,WHITE);
            x+=36+dw+(chipTow==null?0:6+towW(17))+8+6;}
        if(lw>0){   // the lanes as the stock navigation's row: 추천 blue, the route's lanes lit, the rest dim (NaviLanes.shade), dashed lines between
            int lit=WHITE,dim=(WHITE&0x00ffffff)|0x50000000;float bottom=b-6,lwi=chipLaneW,sc=lwi/LANE_W;
            for(int i=0;i<chipLanes.count;i++){float lx=x+3+i*lwi;
                if(chipLanes.has(chipLanes.bus,i))busLane(h,paint,lx+1,t+5,lx+lwi-1,b-4,chipLanes.icons[i][0]>=0?17:0);
                if(i>0){paint.setStyle(Paint.Style.FILL);paint.setColor(0x40ffffff);for(float yy=t+7;yy<bottom-1;yy+=6)h.drawRect(lx-.5f,yy,lx+.5f,yy+3,paint);}
                int ways=0;float uturn=0;for(int q=0;q<3;q++){float an=NaviLanes.angle(chipLanes.icons[i][q]);if(Float.isNaN(an))continue;ways++;if(Math.abs(an)>=180)uturn=Math.signum(an);}
                float cx=lx+lwi/2-(ways>1?uturn*2*sc:0);   // U-turn + another way: the stem a little away from the U-turn's side, as the stock icon
                laneArrows(h,cx,bottom,i,lit,dim,sc,ways>1);
                NaviMarks.lane(h,paint,shape,chipLanes,i,lx,lx+lwi,t+5,1,T(lit),chipLanes.has(chipLanes.bus,i)?NaviLanes.BUS_SLOT:face);}   // 하이패스 H 칩, 고가 Π, 지하차도 ∩ + 꺼지는 머리 (owner 12-16, 12-17)
            // 포켓 차로 (left / right pocket, NaviLanes): an outline along the outer side and under them, as the stock row draws
            // its turn bay (12-13 photo: U-turn + left framed). Count = the pocket nibble, read from the firmware, not yet seen on the car.
            int lp=Math.min(chipLanes.leftPocket,chipLanes.count),rp=Math.min(chipLanes.rightPocket,chipLanes.count);float x0=x+1.5f,x1=x+4.5f+chipLanes.count*lwi,yb=b-4;
            if(lp>0){stroke(h,x0,t+7,x0,yb,0xc0ffffff,1.5f);stroke(h,x0,yb,x0+lp*lwi,yb,0xc0ffffff,1.5f);}
            if(rp>0){stroke(h,x1,t+7,x1,yb,0xc0ffffff,1.5f);stroke(h,x1-rp*lwi,yb,x1,yb,0xc0ffffff,1.5f);}
            if(chipLaneD!=null)text(h,chipLaneD,x+10+chipLanes.count*lwi,cy+chipLaneDs*.36f,chipLaneDs,WHITE,true);   // the lanes' distance (owner 12-14)
            x+=lw+6;}
    }
    /** 버스 전용차로 in a lane slot (상단 바 칩, 안내 카드; owner 12-16: a bus icon): a light blue slot and a blue bus seen
     *  from the front (windscreen, lamps, wheels), in the slot's room above the arrow when the lane has one (arrowH),
     *  nothing but the slot when that is too small. Fixed colours: the same in every theme, and a box, not an arrow, so
     *  it does not read as the blue 추천 차로 arrow. */
    static void busLane(Canvas c,Paint p,float l,float t,float r,float b,float arrowH){
        p.setStyle(Paint.Style.FILL);p.setColor(NaviLanes.BUS_SLOT);c.drawRect(l,t,r,b,p);
        float room=b-t-arrowH-2,w=Math.min(r-l-3,room/1.2f);if(w<8)return;
        float h=w*1.2f,x=(l+r-w)/2,y=t+1+(room-h)/2,bh=h*.86f;
        p.setColor(NaviLanes.BUS_BLUE);c.drawRect(x,y,x+w,y+bh,p);   // body
        c.drawRect(x+w*.08f,y+bh,x+w*.3f,y+h,p);c.drawRect(x+w*.7f,y+bh,x+w*.92f,y+h,p);   // wheels
        p.setColor(0xffe6eeff);c.drawRect(x+w*.14f,y+bh*.14f,x+w*.86f,y+bh*.54f,p);   // windscreen
        c.drawRect(x+w*.14f,y+bh*.7f,x+w*.32f,y+bh*.84f,p);c.drawRect(x+w*.68f,y+bh*.7f,x+w*.86f,y+bh*.84f,p);   // lamps
    }
    /** A lane's ways in the chip as the stock row draws them: a stem up, then an arm to the way with a clear head at its
     *  end; the U-turn goes up, over and down. Several ways of one lane share the stem (U-turn + left, ahead + right).
     *  NaN (no image / an unknown number): nothing. s = lane width / LANE_W, the height stays. Each way is one outline
     *  (arrowOutline) and the ways of one colour are one path filled once, so a dim (see-through) arrow is not darker
     *  where a stem, a bend or a head overlap (owner 12-16). Dim first, then lit, then 추천 blue on top. */
    private void laneArrows(Canvas c,float cx,float bottom,int i,int lit,int dim,float s,boolean shared){
        for(int pass=0;pass<3;pass++){boolean any=false;lanePath.reset();
            for(int q=0;q<3;q++){int ic=chipLanes.icons[i][q];if(ic<0)continue;int ps=chipLanes.poss[i][q];
                if(NaviLanes.shade(ps)!=pass)continue;float an=NaviLanes.angle(ic);if(Float.isNaN(an))continue;
                laneOutline(lanePath,cx,bottom,an,s,shared);any=true;}
            if(any){paint.setStyle(Paint.Style.FILL);paint.setColor(T(pass==0?dim:pass==1?lit:NaviLanes.REC_BLUE));c.drawPath(lanePath.kept(),paint);}}
    }
    private void laneOutline(Path q,float cx,float bottom,float angle,float s,boolean shared){
        float y0=bottom-14,hl=5.5f*Math.max(s,.8f);float[] v=pts;int n=0;v[n++]=cx;v[n++]=bottom;
        if(Math.abs(angle)>=180){float side=angle<0?-1:1,u=7*s,r=u/2,
                top=shared?bottom-11:y0-r*1.6f,from=shared?bottom-5:y0,leg=shared?bottom-8:y0+3;   // shared: a low hook under the other way's arm (stock U-turn + left)
            v[n++]=cx;v[n++]=from;n=quad(v,n,cx,from,cx,top,cx+side*r,top);n=quad(v,n,cx+side*r,top,cx+side*u,top,cx+side*u,from);
            v[n++]=cx+side*u;v[n++]=leg;float k=hl*(shared?.7f:.85f);arrowOutline(q,v,n/2,2,k,k*.75f);return;}
        if(angle==0){v[n++]=cx;v[n++]=y0-1;}
        else{double a=Math.toRadians(angle);float arm=3.5f*s;v[n++]=cx;v[n++]=y0;v[n++]=cx+(float)Math.sin(a)*arm;v[n++]=y0-(float)Math.cos(a)*arm;}
        arrowOutline(q,v,n/2,2,hl,hl*.75f);
    }
    private final KeyPath lanePath=new KeyPath();private final float[] pts=new float[ARROW_PTS];
    /** Room for an arrow's points (x, y pairs, at most 16) and arrowOutline's normals after them. */
    static final int ARROW_PTS=64;
    /** A quadratic curve from (x0, y0) (already in v) by (x1, y1) to (x2, y2), as 4 more points. */
    static int quad(float[] v,int n,float x0,float y0,float x1,float y1,float x2,float y2){
        for(int i=1;i<=4;i++){float t=i/4f,u=1-t;v[n++]=u*u*x0+2*u*t*x1+t*t*x2;v[n++]=u*u*y0+2*u*t*y1+t*t*y2;}return n;}
    /** An arrow as one closed outline (owner 12-16: the bend drew darker): the polyline v[0..2n) w wide, mitred at the
     *  bends and flat at the start, with a head hl long and 2 hw wide on the end along the last segment, added to q as
     *  one contour. Filled once, nothing is painted twice: a stroke and a separate head, or two lines with round caps,
     *  overlapped at the bend and under the head, darker in a see-through colour and a seam at the edges. The left side
     *  goes first, so every contour turns the same way and several in one path fill as their union. Points on top of
     *  the previous one are dropped. v holds up to 16 points; the normals go after them (ARROW_PTS). */
    static void arrowOutline(Path q,float[] v,int n,float w,float hl,float hw){
        int m=1;for(int i=1;i<n;i++){float dx=v[2*i]-v[2*m-2],dy=v[2*i+1]-v[2*m-1];if(dx*dx+dy*dy<1e-4f)continue;v[2*m]=v[2*i];v[2*m+1]=v[2*i+1];m++;}
        if(m<2)return;float h=w/2;
        for(int i=0;i<m-1;i++){float dx=v[2*i+2]-v[2*i],dy=v[2*i+3]-v[2*i+1],l=(float)Math.sqrt(dx*dx+dy*dy);v[32+2*i]=dy/l;v[33+2*i]=-dx/l;}   // left normals
        for(int side=0;side<2;side++){float sg=side==0?1:-1;   // the left side forward, the head, the right side back
            for(int j=0;j<m;j++){int i=side==0?j:m-1-j;float nx,ny;
                if(i==0){nx=v[32];ny=v[33];}else if(i==m-1){nx=v[2*m+28];ny=v[2*m+29];}
                else{float ax=v[30+2*i],ay=v[31+2*i],bx=v[32+2*i],by=v[33+2*i],dd=Math.max(.25f,1+ax*bx+ay*by);nx=(ax+bx)/dd;ny=(ay+by)/dd;}   // mitre
                float px=v[2*i]+sg*nx*h,py=v[2*i+1]+sg*ny*h;
                if(j==0&&side==0)q.moveTo(px,py);else q.lineTo(px,py);
                if(side==0&&i==m-1){float ex=v[2*i],ey=v[2*i+1];q.lineTo(ex+nx*hw,ey+ny*hw);q.lineTo(ex-ny*hl,ey+nx*hl);q.lineTo(ex-nx*hw,ey-ny*hw);}}}
        q.close();
    }
    /** B: a header chip's face, S2; a warning tints it (red: over the camera's limit, 노면 결빙 위험; amber: 결빙 주의). */
    private static int chipFace(boolean red,boolean amber){return red?Look.mix(Look.S2,T(RED),.25f):amber?Look.mix(Look.S2,T(AMBER),.2f):Look.S2;}
    /** chipCam: limit*2 + over (0 = a turn chip). */
    private int chipCam;
    /** A speed-limit sign: white disc, red ring, the limit in black. */
    private void camSign(Canvas c,float x,float y,float r,int limit){
        paint.setStyle(Paint.Style.FILL);paint.setColor(T(0xffffffff));c.drawCircle(x,y,r,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(r*.22f);paint.setColor(T(0xffe0202a));c.drawCircle(x,y,r*.88f,paint);paint.setStyle(Paint.Style.FILL);
        String n=String.valueOf(limit);float sz=r*(n.length()>2?.8f:1f);centered(c,n,x,y+sz*.36f,sz,0xff000000,true);
    }
    /** 날씨 icons (Wx.kind): drawn with lines and circles, no glyph (the head unit's fonts lack the weather symbols). */
    private void wxIcon(Canvas c,float x,float y,int kind,boolean night,int face){
        if(kind==Wx.K_CLEAR||kind==Wx.K_NONE){
            if(night){paint.setColor(T(0xfff2e6a0));c.drawCircle(x,y,8,paint);paint.setColor(face);c.drawCircle(x+4,y-3,7,paint);return;}
            paint.setColor(T(0xffffd23f));c.drawCircle(x,y,5.5f,paint);
            for(int i=0;i<8;i++){double a=i*Math.PI/4;float ca=(float)Math.cos(a),sa=(float)Math.sin(a);stroke(c,x+ca*8,y+sa*8,x+ca*11,y+sa*11,0xffffd23f,2);}
            return;}
        float cy=kind==Wx.K_RAIN?y-3:y;
        paint.setColor(T(0xffc8d4da));c.drawCircle(x-5,cy+1,5,paint);c.drawCircle(x+1,cy-3,6.5f,paint);c.drawCircle(x+7,cy+1,4.5f,paint);c.drawRect(x-5,cy+1,x+7,cy+6,paint);
        if(kind==Wx.K_RAIN)for(int i=0;i<3;i++)stroke(c,x-4+i*5,cy+9,x-6+i*5,cy+14,0xff5bc8f5,2);
    }
    /** A snowflake: three crossing strokes. */
    private void flake(Canvas c,float x,float y,float r,int color){
        for(int i=0;i<3;i++){double a=i*Math.PI/3+Math.PI/2;float dx=(float)Math.cos(a)*r,dy=(float)Math.sin(a)*r;stroke(c,x-dx,y-dy,x+dx,y+dy,color,2.2f);}
    }
    /** 결빙 띠 (Wx): under the header like the turn band, for Wx.BAND_MS after a new 노면 결빙 위험 or a tap on the weather chip.
     *  The two lines are Wx's (built on its tick, not here). Not over the turn band. */
    private void drawWxBand(Canvas c){boolean was=b(true),wi=info;info=true;try{drawWxBand0(c);}finally{bBack(was);info=wi;}}
    private void drawWxBand0(Canvas c){
        if(tbtShown||!Wx.band(frameTime))return;
        int lv=Wx.level;boolean risk=Wx.iceOn&&lv==Wx.RISK,warn=Wx.iceOn&&lv>=Wx.FROST;int edge=risk?RED:warn?AMBER:BLUE;
        panel(c,18,TBT_T,764,TBT_B-TBT_T,risk?0xf03a0c14:warn?0xf03a2608:0xf0101a20,LINE);   // B: the tint says it, no frame
        if(warn||lv==Wx.COLD)flake(c,50,82,13,edge);else wxIcon(c,50,82,Wx.kind,Wx.night,T(0xff0d2a38));
        String tl=UiText.t(Wx.title);text(c,tl,78,91,24,WHITE,true);
        float x=78+textWidth(tl,24,true)+16;ellipsis(c,Wx.detail,x,89,15,770-x,risk?0xffffb3ba:warn?0xffffd9a0:MUTED);
    }
    /** The guidance's mark (Tbt.mark: roundabout, exit, fork, destination, over- / underpass, ferry; NaviMarks), else the
     *  turn arrow. The dim parts (main road, bridge, waves) in the arrow's colour at the lanes' dim alpha. */
    private void mark(Canvas c,float x,float y,float size,int mk,float deg,int color){
        if(!NaviMarks.draw(c,paint,shape,pts,x,y,size,mk,deg,T(color),T((color&0x00ffffff)|0x50000000)))arrow(c,x,y,size,deg,color);}
    private void arrow(Canvas c,float x,float y,float size,float deg,int color){turnArrow(c,paint,shape,pts,x,y,size,deg,T(color));}
    /** The turn as the stock icon (owner 12-16: 우회전 ↱, not a turned →): a stem up, bent to the way, a head at the end;
     *  ahead straight up; the U-turn a hook to the left (KR, Tbt.arrow gives 180). In a box ±size around (x, y), deg
     *  clockwise from up in any range (Tbt.arrow: 45 slight, 90 turn, 135 sharp, roundabout exits in 30° steps). One
     *  outline filled once (arrowOutline). The header chip, the 300 m band, the big view and the phone's HUD.
     *  q: a scratch KeyPath (drawn kept), v: ARROW_PTS scratch floats. */
    static void turnArrow(Canvas c,Paint p,KeyPath q,float[] v,float x,float y,float size,float deg,int color){
        float d=((deg%360)+540)%360-180,k=size;int n=0;
        if(Math.abs(d)>=170){v[n++]=x+.4f*k;v[n++]=y+k;   // up the right leg, over, down the left one
            for(int i=0;i<=8;i++){double a=Math.PI*i/8;v[n++]=x+.4f*k*(float)Math.cos(a);v[n++]=y-.3f*k-.3f*k*(float)Math.sin(a);}
            v[n++]=x-.4f*k;v[n++]=y;}
        else if(Math.abs(d)<10){v[n++]=x;v[n++]=y+k;v[n++]=x;v[n++]=y-.4f*k;}
        else{double a=Math.toRadians(d);float sn=(float)Math.sin(a),cs=(float)Math.cos(a),sx=(cs<0?-.6f:-.45f)*sn,jy=cs>=0?-.1f-.25f*cs:-.1f+.65f*cs;   // the stem on the other side so the head stays in the box; a sharp turn bends high and comes back down
            float arm=cs<0?.75f:.5f;v[n++]=x+sx*k;v[n++]=y+k;v[n++]=x+sx*k;v[n++]=y+jy*k;v[n++]=x+(sx+arm*sn)*k;v[n++]=y+(jy-arm*cs)*k;}
        q.reset();arrowOutline(q,v,n/2,.28f*k,.6f*k,.46f*k);p.setColor(color);p.setStyle(Paint.Style.FILL);c.drawPath(q.kept(),p);}
    /** 설정 → 내비 → 길안내 띠 (default on): off, no band and no big view. */
    public static volatile boolean tbtBand=true;
    /** NaviHud's 안내 카드 is on screen (설정 → 내비 → 안내 카드, bottom right on every page since 12-11). */
    public static volatile boolean hudShowing;
    /** 길안내 띠 · 큰 안내 · 날씨 띠: B's shapes, the colours as before B (info, owner 12-19 item 364). */
    private void drawTbt(Canvas c,Tbt.State s){boolean was=b(true),wi=info;info=true;try{drawTbt0(c,s);}finally{bBack(was);info=wi;}}
    private void drawTbt0(Canvas c,Tbt.State s){
        if(!tbtBand||hudShowing&&!tbtBig){tbtShown=false;tbtBig=false;return;}   // 설정 → 내비 → 안내 카드 on screen: the card stands in for the band
        if(!s.active)tbtBig=false;
        tbtShown=s.maneuver&&s.metres>=0&&s.metres<=NEAR_M||tbtBig&&s.active;if(!tbtShown)return;   // further off: the header chip only; 0 m too (owner 12-18)
        boolean dest=Tbt.toDest(s);   // no turn on the way (owner 12-18): the pin, what is left big, the arrival under it, as the chip
        String dist=dest?Tbt.distance(s.destKm*1000):Tbt.distance(s.metres),left=(Float.isNaN(s.destKm)?"":Fmt.f("%.1f km",s.destKm))+(s.etaMin>=0?(Float.isNaN(s.destKm)?"":" · ")+Tbt.etaText(s,System.currentTimeMillis()):"");
        float deg=dest?0:Tbt.arrow(s);int mk=dest?Tbt.DEST_MARK:s.mark;
        if(!tbtBig){
            panel(c,18,TBT_T,764,TBT_B-TBT_T,0xff101a20,LINE);   // B face, no frame (item 364); opaque: the cells' titles showed through (12-17 emulator)
            mark(c,50,82,13,mk,deg,WHITE);   // 13: about a fifth of the band free above and below for every mark (17 nearly touched its edges, owner 12-21 photo)
            text(c,dist,82,92,26,WHITE,true);
            String lb=UiText.t(s.label),to=Tbt.towardText(s);float lx=82+textWidth(dist,26,true)+14,lr=770-(left.length()>0?textWidth(left,14,false)+16:0);
            text(c,lb,lx,90,18,BLUE,true);
            if(to.length()>0){float tx=lx+textWidth(lb,18,true);ellipsis(c," · "+to,tx,90,18,lr-tx,WHITE);}   // 방면 (owner 12-17, Tbt.toward)
            if(left.length()>0)text(c,left,770-textWidth(left,14,false),88,14,MUTED,false);
            return;
        }
        panel(c,18,60,764,410,0xff0b1216,LINE);
        mark(c,220,250,110,mk,deg,WHITE);
        text(c,dist.length()>0?dist:"—",380,230,72,WHITE,true);
        text(c,UiText.t(dest?Tbt.TO_DEST:s.label),384,292,34,BLUE,true);
        {String to=dest?Tbt.etaText(s,System.currentTimeMillis()):Tbt.towardText(s);if(to.length()>0)ellipsis(c,to,384,328,24,370,WHITE);}   // 방면 (owner 12-17); on the way to the destination its arrival
        if(s.dest.length()>0)text(c,UiText.t("목적지")+"  "+s.dest,384,364,18,MUTED,false);   // a line's gap under the 방면 (it sat close at 350, 12-17)
        if(left.length()>0&&!dest)text(c,UiText.t("남은 거리")+"  "+left,384,392,18,MUTED,false);
        text(c,UiText.t("누르면 닫기 · 순정 내비 안내"),36,456,12,MUTED,false);
    }
    private float textWidth(String s,float size,boolean bold){paint.setTypeface(face(size,bold));paint.setTextSize(size);return paint.measureText(s);}
    /** The face text() draws in: boldFace for bold when set; in B a bold number from 26 px thin (Look). */
    private Typeface face(float size,boolean bold){return bold&&boldFace!=null?boldFace:bold&&thin()&&size>=26?light():bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT;}
    /** 곡 바뀜 카드 (MediaState notice: 5 s over a page that is not 음악) in B (owner 12-21): a face without a frame as
     *  VehicleDash.say's band, the art in round corners as 택시's 음악 칸 and 음악 화면, a round progress line. Place, size,
     *  words and time as before. */
    private void drawMedia(Canvas c,boolean notice){boolean was=b(true);try{drawNotice(c);}finally{bBack(was);}}
    private void drawNotice(Canvas c){
        long age=music==null?0:music.noticeAgeMs;
        float phase=Math.min(1f,Math.min(age/250f,(5000-age)/250f));
        phase=Math.max(0,phase);phase=1-(1-phase)*(1-phase);
        float top=347+133*(1-phase);
        round(c,18,top,782,top+101,Look.R_CARD,Look.S2);
        noticeCover(c,30,top+12);
        String source=music==null||music.source.length()==0?"MEDIA":music.source;
        text(c,source,120,top+18,11,BLUE,true);
        String title=music==null||music.title.length()==0?"—":music.title;
        ellipsis(c,title,120,top+43,21,644,WHITE);
        String artist=music==null||music.artist.length()==0?"—":music.artist;
        ellipsis(c,artist,120,top+64,13,480,MUTED);
        if(music!=null && music.hasProgress()){
            String times=MediaState.time(music.positionMs)+" / "+MediaState.time(music.durationMs);
            text(c,times,622,top+64,12,WHITE,false);
            round(c,120,top+79,764,top+83,2,Look.S3);   // B: a 4 px round line, as 음악 화면's
            round(c,120,top+79,Math.max(124,120+644*music.progress()),top+83,2,Look.accent());
        }
    }
    /** The card's art: cut square with round corners (Look.R_CARD) once per picture, a frame copies it 1:1 (ENGINE_UI_RULES 3-4;
     *  4.2's GPU canvas cannot clip to a path). No art: a face with ♪, as 음악 화면's empty cover. */
    private static final int NOTICE_ART=76;
    private Bitmap noticeArt,noticeFor;private final android.graphics.Rect noticeSrc=new android.graphics.Rect();
    private void noticeCover(Canvas c,float x,float y){
        Bitmap a=artwork;int s=NOTICE_ART;
        if(a==null||a.isRecycled()||a.getWidth()<=0||a.getHeight()<=0){round(c,x,y,x+s,y+s,Look.R_CARD,Look.S3);centered(c,"♪",x+s/2f,y+s*.61f,s*.35f,BLUE,true);return;}
        if(noticeArt==null||noticeArt.isRecycled()){noticeArt=Bitmap.createBitmap(s,s,Bitmap.Config.ARGB_8888);noticeFor=null;}
        if(a!=noticeFor){noticeFor=a;int w=a.getWidth(),h=a.getHeight(),sq=Math.min(w,h);noticeArt.eraseColor(0);Canvas bc=new Canvas(noticeArt);
            rr.set(0,0,s,s);android.graphics.Path clip=new android.graphics.Path();clip.addRoundRect(rr,Look.R_CARD,Look.R_CARD,android.graphics.Path.Direction.CW);bc.clipPath(clip);
            noticeSrc.set((w-sq)/2,(h-sq)/2,(w+sq)/2,(h+sq)/2);bc.drawBitmap(a,noticeSrc,rr,paint);}
        c.drawBitmap(noticeArt,x,y,null);
    }
    private void cover(Canvas c,float x,float y,float size){
        box(c,x,y,x+size,y+size,0xff1c303b);
        if(artwork!=null){
            float scale=Math.min(size/artwork.getWidth(),size/artwork.getHeight());
            float w=artwork.getWidth()*scale,h=artwork.getHeight()*scale;
            rr.set(x+(size-w)/2,y+(size-h)/2,x+(size+w)/2,y+(size+h)/2);c.drawBitmap(artwork,null,rr,paint);
        }else{
            centered(c,"♪",x+size/2,y+size*.61f,size*.35f,BLUE,true);
            if(size>100)centered(c,"ALBUM ART",x+size/2,y+size*.84f,11,MUTED,false);
        }
    }
    private void drawArtworkToggle(Canvas c){
        square=true;try{panel(c,18,436,52,42,mediaPage?0xff233b46:PANEL,mediaPage?BLUE:LINE);}finally{square=false;}   // square as the F1 cards (owner 12-19 item 368)
        cover(c,25,438,38);
        text(c,music==null||music.source.length()==0?UiText.t("음악"):music.source,80,451,11,BLUE,true);
        ellipsis(c,music==null||music.title.length()==0?UiText.t("재생 중인 곡 없음"):music.title,80,472,13,120,MUTED);   // no track: say so (a lone ♪ read as a title, 12-12)
    }
    /** F1 · F1 미디어 in B (Look, owner 12-19): faces, thin big numbers, no rules; the bulbs and the gear's accent face stay. */
    private void drawCombined(Canvas c){boolean was=b(true),wi=info;info=true;square=true;try{drawCombined0(c);}finally{bBack(was);info=wi;square=false;}}
    private void drawCombined0(Canvas c){
        panel(c,18,60,464,388,PANEL,LINE);
        text(c,cue.shift?"SHIFT ↑":"SHIFT / LED",30,83,11,cue.shift?RED:MUTED,true);
        for(int i=0;i<15;i++){
            boolean lit=cue.shift?(frameTime/250)%2==0:i<cue.leds;
            paint.setColor(T(lit?(i<5?BLUE:i<10?WHITE:RED):0xff252a2c));
            c.drawCircle(36+i*30.5f,105,7,paint);
        }
        float rpm=Math.max(0,Math.min(profile.maxRpm,numeric("엔진 RPM")));
        box(c,30,124,470,127,LINE);if(rpm>0)box(c,30,124,30+440*rpm/profile.maxRpm,127,BLUE);
        ColdRpm.hbar(c,30,124,470,127,profile.maxRpm,4);   // 냉간 한계
        box(c,180,143,316,340,BLUE);
        centered(c,"EMS GEAR",248,164,11,BG,true);
        {String g=value("현재 기어");paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(130);float gw=paint.measureText(g);
            float sz=gw>116?130*116/gw:130;   // "M7" in the manual gate ran past the 136-wide box: two characters shrink to fit, one stays 130
            centered(c,g,248,290-(130-sz)*0.36f,sz,BG,true);}
        {String lg=CarModel.current().logo;centered(c,"i30 PD".equals(lg)?"HYUNDAI i30":UiText.t(lg),248,324,10,BG,true);}   // the car's name under the gear (owner 12-22); blank when not known
        centered(c,"SPEED",98,177,12,MUTED,true);
        centeredNumber(c,value("속도 km/h"),98,253,57,WHITE,true);
        centered(c,"km/h",98,280,12,MUTED,false);
        centered(c,"ENGINE",398,177,12,MUTED,true);
        centeredNumber(c,value("엔진 RPM"),398,253,46,WHITE,true);
        centered(c,"rpm",398,280,12,MUTED,false);
        text(c,"INTAKE",32,372,11,MUTED,true);text(c,value("흡기 온도")+" °C",116,375,22,WHITE,true);
        text(c,"COOLANT",258,372,11,MUTED,true);text(c,value("냉각수 온도")+" °C",368,375,22,WHITE,true);
        accelThrottle(c,32,208);
        compactPedal(c,UiText.t("브레이크"),"브레이크 압력 bar","bar",258,212,RED,100);
        panel(c,494,60,288,388,0xff12212a,LINE);   // the media card's blue-black (as before B, item 356)
        cover(c,518,72,240);
        text(c,music==null||music.source.length()==0?"MEDIA":music.source,510,333,12,BLUE,true);
        ellipsis(c,music==null||music.title.length()==0?"—":music.title,510,362,21,256,WHITE);
        ellipsis(c,music==null||music.artist.length()==0?"—":music.artist,510,386,14,256,MUTED);
        if(music!=null && music.hasProgress()){
            text(c,MediaState.time(music.positionMs)+" / "+MediaState.time(music.durationMs),510,413,13,WHITE,false);
            box(c,510,428,766,432,LINE);box(c,510,428,510+256*music.progress(),432,BLUE);
        }
        button(c,"−",210,438,42,40,false,BLUE);text(c,UiText.t("목표 ")+profile.rpmText(shiftTarget)+" rpm",267,464,12,BLUE,true);
        button(c,"+",440,438,42,40,false,BLUE);
        String[] lab={UiText.t("이전"),music!=null&&music.playState==1?"Ⅱ":music!=null&&music.playState==0?"▶":"▶ / Ⅱ",UiText.t("다음")};int n=MediaState.keys(music);
        for(int i=0;i<n;i++){float[] e=MediaState.keyX(F1_KEY_L,F1_KEY_R,n,i);button(c,lab[MediaState.keyCmd(n,i)+1],e[0],438,e[1]-e[0],40,false,BLUE);}   // as MediaState.keys says (owner 12-20)
    }
    /** F1 미디어's 이전 ▶/Ⅱ 다음 (x edges; VehicleDash.F1_PREV.. taps them). */
    static final float[] F1_KEY_L={494,588,694},F1_KEY_R={580,686,782};
    /** F1's shift target − (plus false) or + (true) as drawn, beside the media keys when they show: what a tap takes, on the car and the phone. */
    public static float[] f1Step(boolean media,boolean plus){float l=plus?(media?440:740):(media?210:548);return new float[]{l,436,l+42,480};}
    private void compactPedal(Canvas c,String label,String prefix,String unit,int x,int width,int color,float maximum){
        text(c,label,x,415,11,MUTED,true);
        fitted(c,value(prefix)+" "+unit,x+66,417,18,width-66,WHITE);
        box(c,x,426,x+width,432,LINE);
        float fraction=Math.max(0,Math.min(1,numeric(prefix)/maximum));
        if(fraction>0)box(c,x,426,x+width*fraction,432,color);
    }
    /** A settings − / + button: wide, the sign large and centred in the accent (the small grey sign was easy to miss). */
    /** The sound sheet's title, by SettingsLayout.spick. */
    private static final String[] SPICK_TITLES={"알림음 종류","1단 아래 맞춤 소리","2단 아래 맞춤 소리","3단 아래 맞춤 소리","차임 소리","맞춤 소리 화면","크루즈 · 차로","차로 보조 해제음","기어 음성"};
    /** A synthesizer value as shown: made again only when a value or the language changed. */
    private final String[] synText=new String[SynthSet.ROWS.length];private int[] synFor;private String synLang;
    private String synthValue(SoundSettings.Row r){
        int[] v=SynthSet.vals;if(v!=synFor||!UiText.language().equals(synLang)){synFor=v;synLang=UiText.language();java.util.Arrays.fill(synText,null);}
        String s=synText[r.at];if(s==null)s=synText[r.at]=SynthSet.shownText(r,v[r.at],v);return s;}
    /** A 켬 / 끔 switch (12-10), right edge r, centred on cy: filled with the knob right while on. */
    private void drawSwitch(Canvas c,float r,float cy,boolean on,boolean dim){drawSwitch(c,r,cy,SettingsLayout.SW_W,SettingsLayout.SW_H,on,dim);}
    private void drawSwitch(Canvas c,float r,float cy,float w,float h,boolean on,boolean dim){
        float l=r-w,t=cy-h/2;boolean lit=on&&!dim;
        if(bOn){round(c,l,t,r,t+h,h/2,lit?T(BLUE):dim?Look.S2:Look.S3);   // B: an accent pill with a dark knob; off: a grey track, light knob
            paint.setColor(lit?Look.BG:dim?Look.TEXT3:Look.TEXT2);c.drawCircle(on?r-h/2:l+h/2,cy,h/2-4,paint);return;}
        rr.set(l,t,r,t+h);
        paint.setColor(T(lit?BLUE:0xff1d2326));c.drawRoundRect(rr,h/2,h/2,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1);paint.setColor(T(lit?BLUE:LINE));c.drawRoundRect(rr,h/2,h/2,paint);paint.setStyle(Paint.Style.FILL);
        paint.setColor(T(lit?DARK_INK:dim?0xff3a4246:on?BLUE:MUTED));c.drawCircle(on?r-h/2:l+h/2,cy,h/2-4,paint);
    }
    /** 테마 pane with 주행 모드 따라가기 on (VehicleDash): the mode whose theme the tiles pick (0 ECO, 1 NORMAL, 2 SPORT). */
    public int themeTab=1;
    private static final String[] THEME_TABS={"ECO","NORMAL","SPORT"};
    /** The 주행 모드 따라가기 row over the theme tiles: the switch, then a cell per mode with its theme's swatch. */
    private void drawThemeBar(Canvas c){
        boolean on=Theme.modeThemeOn;float l=SettingsLayout.PANE_L,t=SettingsLayout.TOP,h=SettingsLayout.THEME_BAR_H-SettingsLayout.GAP,cy=t+h/2,sl=SettingsLayout.segL(3,0);
        box(c,l,t,SettingsLayout.PANE_R,t+h,0xff101315);
        if(modeColor&&!on){text(c,UiText.t("주행 모드 따라가기"),l+16,cy,18,WHITE,true);text(c,UiText.t("모드 색 켬 · 누르면 끔"),l+16,cy+16,13,AMBER,true);}   // 12-11: 모드 색's SPORT orange over the chosen theme looked like the theme had not taken
        else text(c,UiText.t("주행 모드 따라가기"),l+16,cy+7,18,WHITE,true);
        drawSwitch(c,sl-14,cy,on,false);
        float sh=SettingsLayout.SEG_H,st=cy-sh/2,w=SettingsLayout.SEG_W-4;
        for(int k=0;k<3;k++){float x=SettingsLayout.segL(3,k);boolean pick=on&&k==themeTab;Theme th=Theme.tab(k);
            round(c,x,st,x+w,st+sh,sh/2,pick?T(BLUE):Look.S2);   // B: a pill, the picked mode filled with the accent
            paint.setColor(Look.BG);c.drawCircle(x+14,cy,7.5f,paint);paint.setColor(on?th.swatch:0xff3a4246);c.drawCircle(x+14,cy,6,paint);   // its theme's colour as a dot (the real colour, not remapped)
            paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(13);float m=NumText.width(THEME_TABS[k],paint),room=w-30;
            text(c,THEME_TABS[k],x+26,cy+5,m>room?13*room/m:13,!on?MUTED:pick?DARK_INK:0xffc8d3d8,true);}

    }
    /** Short choices side by side (SettingsLayout.segL), the chosen one framed. */
    private void drawSeg(Canvas c,String[] names,int pick,float cy,boolean dim){
        int n=names.length;float h=SettingsLayout.SEG_H,t=cy-h/2,w=SettingsLayout.SEG_W-4;
        if(bOn){float l0=SettingsLayout.segL(n,0)-3,r0=SettingsLayout.segL(n,n-1)+w+3;round(c,l0,t-3,r0,t+h+3,Look.R_BTN,Look.S2);   // B: one track, the chosen one a filled pill
            for(int k=0;k<n;k++){float x=SettingsLayout.segL(n,k);boolean on=k==pick&&!dim;if(on)round(c,x,t,x+w,t+h,Look.R_BTN-2,T(BLUE));
                String s=UiText.t(names[k]);paint.setTypeface(on?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);paint.setTextSize(14);float m=NumText.width(s,paint);
                centered(c,s,x+w/2,cy+5,m>w-10?14*(w-10)/m:14,on?DARK_INK:dim?0xff566068:MUTED,on);}
            return;}
        for(int k=0;k<n;k++){float x=SettingsLayout.segL(n,k);boolean on=k==pick;
            panel(c,x,t,w,h,on&&!dim?0xff233b46:0xff0d1012,on&&!dim?BLUE:LINE);
            String s=UiText.t(names[k]);paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(14);float m=NumText.width(s,paint);
            centered(c,s,x+w/2,cy+5,m>w-10?14*(w-10)/m:14,dim?MUTED:on?BLUE:0xffc8d3d8,true);}
    }
    /** A floating-column switch (12-10): the name left, the state as a switch, no frame for on. */
    private void switchChip(Canvas c,float[] b,String label,boolean on,boolean dim){
        panel(c,b[0],b[1],b[2]-b[0],b[3]-b[1],dim?0xff0a0c0d:0xff111415,LINE);
        float cy=(b[1]+b[3])/2,room=b[2]-b[0]-34-24;paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(14);float m=paint.measureText(label);   // a smaller switch: 계기판 따라's chip is 132 wide
        text(c,label,b[0]+10,cy+5,m>room?14*room/m:14,dim?0xff566068:0xffc8d3d8,true);
        drawSwitch(c,b[2]-8,cy,34,20,on,dim);
    }
    private void stepButton(Canvas c,String s,float x,float y,boolean dim){
        float w=SettingsLayout.STEP_W,h=SettingsLayout.STEP_H;
        if(bOn){round(c,x,y,x+w,y+h,Look.R_BTN,Look.S2);centered(c,s,x+w/2,y+h/2+9,26,dim?0xff566068:WHITE,false);return;}   // B: a grey key, the sign in text colour
        panel(c,x,y,w,h,0xff141a1d,dim?LINE:BLUE);
        centered(c,s,x+w/2,y+h/2+9,26,dim?MUTED:BLUE,true);
    }
    /** A 테마 tile: the swatch (the real colours, not remapped) over the name; with 주행 모드 따라가기 on, the modes that use it on a strip at the top. */
    private void themeTile(Canvas c,int i,float l,float t,float w,float h,boolean sel,int swatch,int swatchBg){
        if(bOn){round(c,l,t,l+w,t+h,Look.R_CARD,sel?Look.S3:Look.S1);if(sel)ring(c,l,t,l+w,t+h,Look.R_CARD,2,T(BLUE));}   // B: faces, the chosen one lit with an edge
        else box(c,l,t,l+w,t+h,sel?0xff1c303b:0xff101315);
        if(sel&&!bOn){box(c,l,t,l+w,t+3,BLUE);box(c,l,t+h-3,l+w,t+h,BLUE);box(c,l,t,l+3,t+h,BLUE);box(c,l+w-3,t,l+w,t+h,BLUE);}
        Theme th=Theme.of(Theme.IDS[i]);String md=null;
        if(Theme.modeThemeOn)for(int k=0;k<3;k++)if(Theme.tab(k)==th)md=md==null?THEME_TABS[k]:md+" · "+THEME_TABS[k];
        float s=26,sx=l+(w-s)/2,sy=t+(md!=null?19:8);
        paint.setColor(0xff303638);c.drawRect(sx,sy,sx+s,sy+s,paint);paint.setColor(swatchBg);c.drawRect(sx+1,sy+1,sx+s-1,sy+s-1,paint);
        paint.setColor(swatch);c.drawRect(sx+5,sy+5,sx+s-5,sy+s-5,paint);
        String n=UiText.t(SettingsLayout.THEME_NAMES[i]);paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(13);float m=NumText.width(n,paint);
        centered(c,n,l+w/2,t+h-9,m>w-8?13*(w-8)/m:13,sel?BLUE:WHITE,true);
        if(md!=null){box(c,l+3,t+3,l+w-3,t+16,0xff04121a);paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(10);float mw=NumText.width(md,paint);
            centered(c,md,l+w/2,t+14,mw>w-10?10*(w-10)/mw:10,BLUE,true);}
    }
    // 테마 pane preview (owner 12-14 안 A1): the picked theme on 레이스 · RPM · 게이지, or 레이스 in the ECO · NORMAL · SPORT themes.
    // Each is the screen's body drawn small in that theme (drawBodyFor, Theme.show for the call), kept until the theme it shows
    // changes; one made a frame (thumbBudget, like the 화면 list), none while the pane is shut. Not on the disk: three, once a run.
    private final Bitmap[] themeThumbs=new Bitmap[3];private final Theme[] themeThumbOf=new Theme[3];private final int[] themeThumbScreen=new int[3];private final long[] themeThumbKey=new long[3];
    private static final int[] THEME_PREV_SCREENS={ClusterPicker.F1+PAGE_RACE,ClusterPicker.F1+PAGE_TACHO,ClusterPicker.GAUGES};
    private Theme themePreviewOf(int k){return Theme.modeThemeOn?Theme.tab(k):Theme.chosen();}
    private int themePreviewScreen(int k){return Theme.modeThemeOn?THEME_PREV_SCREENS[0]:THEME_PREV_SCREENS[k];}
    private boolean themeThumbOk(int k){Bitmap b=themeThumbs[k];int[] sz=Theme.modeThemeOn?SettingsLayout.THEME_PREV_MODE:SettingsLayout.THEME_PREV[k];
        return b!=null&&themeThumbOf[k]==themePreviewOf(k)&&themeThumbScreen[k]==themePreviewScreen(k)&&b.getWidth()==sz[0]&&b.getHeight()==sz[1]&&themeThumbKey[k]==themeKey(k);}
    private long themeKey(int k){return ThumbDisk.mix(styleKey(profile,shiftTarget),screenKey(themePreviewScreen(k),profile,overviewLayout));}
    private Bitmap themeThumb(int k){
        if(themeThumbOk(k)||thumbBudget<=0||thModel==null)return themeThumbs[k];
        thumbBudget--;int[] sz=Theme.modeThemeOn?SettingsLayout.THEME_PREV_MODE:SettingsLayout.THEME_PREV[k];Theme th=themePreviewOf(k),was=Theme.shown();int s=themePreviewScreen(k);
        Bitmap b=themeThumbs[k];if(b==null||b.getWidth()!=sz[0]||b.getHeight()!=sz[1]){ClusterKit.recycle(b);b=Bitmap.createBitmap(sz[0],sz[1],Bitmap.Config.ARGB_8888);}
        Theme.show(th);
        try{Canvas tc=new Canvas(b);tc.drawColor(T(BG));picture(tc,s,sz[0],sz[1]);   // the body (y 52..480), as the 화면 list
            float cw=Look.R_CARD;ring(tc,-cw,-cw,sz[0]+cw,sz[1]+cw,Look.R_CARD+cw/2,cw,Look.BG);   // B: the corners rounded (the pane's colour over them), once as it is made
            themeThumbs[k]=b;themeThumbOf[k]=th;themeThumbScreen[k]=s;themeThumbKey[k]=themeKey(k);}
        catch(Throwable e){themeThumbs[k]=null;}
        finally{Theme.show(was);}
        return themeThumbs[k];
    }
    private boolean themePreviewsPending(){
        if(!picker||!editing||settingsCat!=SettingsLayout.THEME||pickSlot>=0||thModel==null)return false;
        for(int k=0;k<3;k++)if(!themeThumbOk(k))return true;
        return false;
    }
    private void drawThemePreview(Canvas c){
        thumbBudget=1;if(maker!=null&&!themePreviewsPending())maker=null;float l=SettingsLayout.PANE_L,t=SettingsLayout.TOP+SettingsLayout.THEME_BAR_H;
        if(Theme.modeThemeOn){int[] sz=SettingsLayout.THEME_PREV_MODE;float step=(SettingsLayout.PANE_R-l-3*sz[0])/2+sz[0];
            for(int k=0;k<3;k++){float x=l+k*step;boolean on=k==themeTab;previewFrame(c,themeThumb(k),x,t,sz[0],sz[1],on);
                fitted(c,THEME_TABS[k]+" · "+UiText.t(SettingsLayout.THEME_NAMES[themeIndex(Theme.tab(k))]),x,t+sz[1]+16,12,sz[0],on?BLUE:MUTED);}
            return;}
        int[] a=SettingsLayout.THEME_PREV[0],b=SettingsLayout.THEME_PREV[1];float x1=l+a[0]+10,x2=SettingsLayout.PANE_R-b[0];
        previewFrame(c,themeThumb(0),l,t,a[0],a[1],true);previewFrame(c,themeThumb(1),x1,t,b[0],b[1],false);previewFrame(c,themeThumb(2),x2,t,b[0],b[1],false);
        text(c,UiText.t(ClusterPicker.NAMES[THEME_PREV_SCREENS[0]]),l,t+a[1]+16,12,MUTED,true);
        text(c,UiText.t(ClusterPicker.NAMES[THEME_PREV_SCREENS[1]]),x1,t+b[1]+16,12,MUTED,true);text(c,UiText.t(ClusterPicker.NAMES[THEME_PREV_SCREENS[2]]),x2,t+b[1]+16,12,MUTED,true);
        String nm=UiText.t(SettingsLayout.THEME_NAMES[themeIndex(Theme.chosen())]);text(c,nm,x1,t+a[1]+16,20,WHITE,true);
        paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(20);fitted(c,UiText.t("누르면 바로 적용"),x1+NumText.width(nm,paint)+14,t+a[1]+16,12,SettingsLayout.PANE_R-x1-NumText.width(nm,paint)-14,MUTED);
    }
    private static int themeIndex(Theme th){for(int i=0;i<Theme.IDS.length;i++)if(Theme.IDS[i].equals(th.id))return i;return 0;}
    /** A preview with its frame (the accent while it is the one being picked); an empty well until it is made. */
    private void previewFrame(Canvas c,Bitmap b,float x,float y,float w,float h,boolean on){
        if(b!=null)c.drawBitmap(b,x,y,null);else round(c,x,y,x+w,y+h,Look.R_CARD,Look.S1);   // B: a rounded face (themeThumb rounds the kept one), the picked one an accent edge
        if(on)ring(c,x-4,y-4,x+w+4,y+h+4,Look.R_CARD+4,2,T(BLUE));
    }
    private void button(Canvas c,String s,float x,float y,float w,float h,boolean on,int accent){
        if(bOn){round(c,x,y,x+w,y+h,Look.R_BTN,on?T(accent):Look.S2);
            if(s.length()>0){paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(14);float m=paint.measureText(s);centered(c,s,x+w/2,y+h/2+5,m>w-24?14*(w-24)/m:14,on?DARK_INK:WHITE,true);}
            return;}
        panel(c,x,y,w,h,on?0xff233b46:0xff111415,on?accent:LINE);
        if(on)box(c,x+9,y+h-3,x+w-9,y+h-1,accent);
        paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(14);float measured=paint.measureText(s);
        text(c,s,x+12,y+h/2+5,measured>w-24?14*(w-24)/measured:14,on?accent:MUTED,true);
    }
    private void centered(Canvas c,String s,float x,float y,float size,int color,boolean bold){
        paint.setTextSize(size);paint.setTypeface(face(size,bold));
        text(c,s,x-NumText.width(s,paint)/2,y,size,color,bold);   // the width draw() gives it: with the plain measureText a narrow 1 moved the whole centred number (F1 speed / rpm / gear)
    }
    /** Start-up welcome sweep, drawn on top of the live dashboard for t in 0..1 then gone: a dark cover that fades
     * out, an accent wipe left to right and the i30 PD badge easing in. Pure overlay; it never blocks the data. */
    public void drawIntro(Canvas c,float t){boolean was=b(true);boldFace=bOn?light():null;try{intro(c,t);}finally{boldFace=null;bBack(was);}}   // B: the warm black, the accent's sweep, a thin "i30 PD"
    private void intro(Canvas c,float t){
        float cover=t<0.72f?1f:Math.max(0f,1f-(t-0.72f)/0.28f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(T((((int)(cover*255))&0xff)<<24|0x060a0e));c.drawRect(0,0,800,480,paint);
        float sp=Math.min(1f,t/0.55f),se=1f-(1f-sp)*(1f-sp),x=800*se;
        if(sp<1f){
            paint.setColor(T((((int)(cover*36))&0xff)<<24|0x5bc8f5));c.drawRect(0,0,x,480,paint);
            paint.setColor(T((((int)(cover*210))&0xff)<<24|0x5bc8f5));c.drawRect(x-3,0,x+1,480,paint);
        }
        float lp=Math.max(0f,Math.min(1f,(t-0.2f)/0.5f)),le=1f-(1f-lp)*(1f-lp);
        int la=((int)(le*cover*255)&0xff)<<24;
        float scale=0.72f+0.28f*le,size=60*scale,cy=244+(1f-le)*12;
        paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(size);
        String lg=logoText();if(lg.isEmpty())lg=null;   // a car not known: no name, no bars (owner 12-22)
        if(lg!=null&&!lg.equals("i30 PD")){float w0=paint.measureText(lg),mx=560;if(w0>mx){size*=mx/w0;paint.setTextSize(size);}}   // a long name stays inside the screen
        float tw=lg==null?0:paint.measureText(lg),sx=400-(tw+34*scale)/2;
        if(lg!=null){
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(6*scale);
        paint.setColor(T(la|0xff3b30));c.drawLine(sx,cy+14*scale,sx+13*scale,cy-16*scale,paint);
        paint.setColor(T(la|0x4aa6ff));c.drawLine(sx+13*scale,cy+14*scale,sx+26*scale,cy-16*scale,paint);
        paint.setStyle(Paint.Style.FILL);paint.setStrokeCap(Paint.Cap.BUTT);
        text(c,lg,sx+34*scale,cy+size*0.34f,size,la|0xffffff,true);}
        if(le>0.55f){paint.setTextSize(13);float sw=paint.measureText("D A S H B O A R D");
            int sa=((int)((le-0.55f)/0.45f*cover*150)&0xff)<<24;
            text(c,"D A S H B O A R D",400-sw/2,cy+size*0.34f+28,13,sa|0xbcd0d8,false);}
    }
    /** Centered numeric readout with a fixed digit cell, so a narrow 1 does not make the whole value jitter (F1 RPM/speed). */
    private void centeredNumber(Canvas c,String s,float cx,float y,float size,int color,boolean bold){
        paint.setTypeface(face(size,bold));paint.setTextSize(size);paint.setColor(T(color));paint.setTextAlign(Paint.Align.LEFT);
        float dw=0;for(char d='0';d<='9';d++)dw=Math.max(dw,NumText.advance(paint,d));
        float total=0;for(int k=0;k<s.length();k++){char ch=s.charAt(k);total+=ch>='0'&&ch<='9'?dw:NumText.advance(paint,ch);}
        float x=cx-total/2;
        for(int k=0;k<s.length();k++){char ch=s.charAt(k);String g=NumText.str(ch);float gw=NumText.advance(paint,ch);
            if(ch>='0'&&ch<='9'){c.drawText(g,x+(dw-gw)/2,y,paint);x+=dw;}else{c.drawText(g,x,y,paint);x+=gw;}}
    }
    // F1 accelerator card: big pedal number (signal 9), with the actual throttle plate (TPS) beside it.
    private void accelPedal(Canvas c,int x){
        panel(c,x,377,376,57,0xff111516,LINE);
        text(c,"ACCEL",x+14,396,10,MUTED,true);
        text(c,UiText.t("스로틀")+" "+valueAt(Telemetry.THROTTLE_POS)+"%",x+232,396,10,MUTED,true);
        fitted(c,valueAt(9),x+14,423,25,85,WHITE);
        text(c,"%",x+105,422,11,MUTED,false);
        float fraction=Math.max(0,Math.min(1,Glide.bar(9,numericAt(9))/100));
        for(int i=0;i<20;i++)box(c,x+148+i*10.6f,403,x+155+i*10.6f,421,fraction>i/20f?BLUE:LINE);
    }
    /** One of F1's two lines under speed and rpm: caption, value, unit; several-value entries in a smaller line. */
    private void f1Tile(Canvas c,int i,float capX,float valX,float unitX){
        int sig=Tiles.signal(Tiles.F1,i,profile);String txt;int lv=0;float size=22;
        if(sig==Tiles.TIRES){StringBuilder b=new StringBuilder();for(int k=0;k<4;k++){float x=clutchT(Telemetry.TPMS_FL+k);lv=Math.max(lv,Tiles.level(Telemetry.TPMS_FL+k,x));b.append(k>0?" ":"").append(Tiles.text(Telemetry.TPMS_FL+k,x));}
            boolean anyT=false;StringBuilder tb=new StringBuilder(" | ");for(int k=0;k<4;k++){float t=clutchT(Telemetry.TIRE_TEMP_FL+k);if(!Float.isNaN(t))anyT=true;tb.append(k>0?" ":"").append(Tiles.tyreTemp(t));}
            txt=b.toString()+(anyT?tb.append("C"):"");size=anyT?13:16;}   // the tyre temperatures ride after the pressures, a size smaller
        else if(sig==Tiles.CLUTCH){float o=clutchT(Telemetry.CLUTCH_ODD),e=clutchT(Telemetry.CLUTCH_EVEN);lv=Math.max(Telemetry.clutchLevel(o),Telemetry.clutchLevel(e));txt=Tiles.text(Telemetry.CLUTCH_ODD,o)+" / "+Tiles.text(Telemetry.CLUTCH_EVEN,e);size=18;}
        else if(sig==Tiles.EXHAUST){txt=Tiles.text(Telemetry.DPF_TEMP,clutchT(Telemetry.DPF_TEMP))+" / "+Tiles.text(Telemetry.EGT_CAT,clutchT(Telemetry.EGT_CAT));size=18;}
        else if(sig==Tiles.DPF){int k=Tiles.dpfLead(clutchT(Telemetry.DPF_SOOT),clutchT(Telemetry.DPF_TRIGGER),clutchT(Telemetry.DPF_DP));
            txt=Tiles.text(k,clutchT(k));lv=clutchT(Telemetry.DPF_REGEN)>0?1:0;
            f1Unit(c,Telemetry.UNITS[k],i,unitX);}
        else{float v=Tiles.value(sig,samples,stats);lv=Tiles.level(sig,v);txt=Tiles.text(sig,v);}
        text(c,Tiles.caption(sig),capX,307,11,MUTED,true);
        boolean several=sig==Tiles.TIRES||sig==Tiles.CLUTCH||sig==Tiles.EXHAUST;   // a longer line starts right after the caption, clear of the unit
        text(c,txt,several?capX+85:valX,310,txt.length()>6&&size==22?18:size,lv==2?D():lv==1?AMBER:!several&&sig>=0&&samples!=null&&sig<samples.length&&Telemetry.old(samples[sig],sig)?MUTED:WHITE,true);
        if(sig!=Tiles.DPF)f1Unit(c,Tiles.unit(sig),i,unitX);
        Telemetry.Peak pk=Telemetry.peak(sig);String mx=pk==null?null:pk.text(false,true);
        if(mx!=null)fitted(c,mx,capX+60,309,10,valX-capX-66,MUTED);   // power / torque: this drive's peak between caption and value
    }
    /** An F1 tile's unit at x, moved left to end 3 px inside the tile (12-17: the right tile's "km/L" from 760 ran past its
     *  edge at 782, cut to "km/" where the phone replays the tile alone). */
    private void f1Unit(Canvas c,String u,int i,float x){
        paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(11);
        text(c,u,Math.min(x,Tiles.RECTS[Tiles.F1][i][2]-3-widths.width(u,paint)),310,11,MUTED,false);
    }
    /** 7DCT clutch temperatures (odd / even gears), Telemetry.clutchLevel colours; the card fills at red. */
    private void clutchCard(Canvas c,float x,float y,float w,float h){
        float[] t={clutchT(Telemetry.CLUTCH_ODD),clutchT(Telemetry.CLUTCH_EVEN)};
        boolean hot=Telemetry.clutchLevel(t[0])==2||Telemetry.clutchLevel(t[1])==2;
        panel(c,x,y,w,h,hot?D():PANEL,hot?D():LINE);stub(c,x,y,hot?BG:BLUE);
        fitted(c,UiText.t("DCT 클러치"),x+10,y+20,13,w-20,hot?BG:MUTED);
        String[] n={UiText.t("홀수단"),UiText.t("짝수단")};
        for(int k=0;k<2;k++){float ty=y+50+k*30;int lv=Telemetry.clutchLevel(t[k]);
            text(c,n[k],x+10,ty,12,hot?BG:MUTED,false);
            num(c,Float.isNaN(t[k])?"—":Telemetry.format("%.0f",t[k]),x+70,ty,22,hot?BG:lv==1?AMBER:BLUE);   // B: thin digits, text colour (amber · the red face kept)
            if(bOn&&!hot){float bl=x+70,br=x+w-34,f=Float.isNaN(t[k])?0:Math.max(0,Math.min(1,t[k]/Telemetry.CLUTCH_HOT));   // B: a 3 px line to the red level under each
                round(c,bl,ty+5,br,ty+8,1.5f,info?T(LINE):Look.S3);if(f>0)round(c,bl,ty+5,bl+Math.max(3,(br-bl)*f),ty+8,1.5f,T(lv==1?AMBER:BLUE));}}
        text(c,"°C",x+w-28,y+88,11,hot?BG:MUTED,false);
        if(Float.isNaN(t[0])&&Float.isNaN(t[1])&&ObdSchedule.otherTester(frameTime))fitted(c,UiText.t("다른 OBD 장치와 겹침?"),x+10,y+88,9,w-50,MUTED);   // a HUD / scan tool on the port
    }
    /** Candidate names: never reused (A·B were the 22 01A6 pairs dropped in v1.17.10; 1·2·3 were shown for a day on 2026-12-04),
     *  so an owner's "C" means one thing. F (22 01A9) became the clutch life on 12-22. */
    private static final String[] DCT_NAMES={"F","C","D","E"};
    /** The candidates' card (DCT_CDE): F (22 01A9, its raw hex beside the name) on top, then C / D / E, then the 16 raw words of 22 01A7 that move (data bytes 5..20 and 39..54) four to
     *  a line, so an owner's photo beside a scanner tests any formula. */
    /** C · D · E and 01A7's raw words on the card (ENGINE_UI_RULES 5-2): off everywhere since F was settled (12-22). */
    static final boolean DCT_CDE=false;
    private void lifeCard(Canvas c,float x,float y,float w,float h){
        panel(c,x,y,w,h,PANEL,LINE);stub(c,x,y,BLUE);
        if(!DCT_CDE){   // DCT 클러치 잔량, laid out as the clutch temperatures' card; no warning colour: a scanner calls it a reference too
            fitted(c,UiText.t("DCT 클러치 잔량"),x+10,y+20,13,w-20,MUTED);
            String[] n={UiText.t("홀수단"),UiText.t("짝수단")};float[] p={clutchT(Telemetry.DCT_LIFE_ODD),clutchT(Telemetry.DCT_LIFE_EVEN)};
            for(int k=0;k<2;k++){float ty=y+50+k*30;text(c,n[k],x+10,ty,12,MUTED,false);num(c,Tiles.text(Telemetry.DCT_LIFE_ODD+k,p[k]),x+70,ty,22,BLUE);
                if(bOn&&!Float.isNaN(p[k])){float bl=x+70,br=x+w-34,f=Math.max(0,Math.min(1,p[k]/100));
                    round(c,bl,ty+5,br,ty+8,1.5f,info?T(LINE):Look.S3);if(f>0)round(c,bl,ty+5,bl+Math.max(3,(br-bl)*f),ty+8,1.5f,T(BLUE));}}
            text(c,"%",x+w-22,y+88,11,MUTED,false);
            if(Float.isNaN(p[0])&&Float.isNaN(p[1])&&ObdSchedule.otherTester(frameTime))fitted(c,UiText.t("다른 OBD 장치와 겹침?"),x+10,y+91,9,w-50,MUTED);
            return;}
        fitted(c,UiText.t("DCT 잔량 후보"),x+10,y+18,12,w-20,MUTED);   // owners report the number nearest their scanner
        String[] v=Math.abs(frameTime-Telemetry.dctAt)<90000?Telemetry.dctCand:null;   // 30 s polls: three missed, blank. dctAt is elapsedRealtime like frameTime (car 12-07)
        String[] f=Math.abs(frameTime-Telemetry.dctFAt)<900000?Telemetry.dctF:null;   // 300 s polls (a stored value): three missed, blank
        for(int k=0;k<4;k++){float ty=y+31+k*11;text(c,DCT_NAMES[k],x+10,ty,10,MUTED,!thin());
            if(k==0&&f!=null)text(c,f[1],x+20,ty,8,MUTED,false);   // the raw two bytes, hex
            String s=k==0?f==null?"—":f[0]:v==null?"—":v[k-1];paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(11);
            text(c,s,x+w-12-NumText.width(s,paint),ty,11,bOn&&!info?WHITE:BLUE,true);}   // B: candidates in text colour (the accent is for state)
        if(v!=null)for(int k=0;k<4;k++){String r=v[3+k/2];int m=k%2*20;   // "WWWW WWWW WWWW WWWW WWWW …": 4 words = 19 characters
            fitted(c,(k%2==0?(k==0?"05 ":"39 "):"   ")+r.substring(m,m+19),x+10,y+72+k*8,8,w-20,MUTED);}
        else fitted(c,UiText.t(ObdSchedule.otherTester(frameTime)?"다른 OBD 장치와 겹침?":"값을 기다리는 중"),x+10,y+84,9,w-20,MUTED);
    }
    private float clutchT(int i){Telemetry.Sample k=samples[i];return k.valid?k.value:Float.NaN;}
    /** F1 brake card: the clutch temperatures where a 6MT shows its clutch switch; filled at red, nothing before the TCU answers. */
    private void clutchTempChip(Canvas c,float x,float y){
        float o=clutchT(Telemetry.CLUTCH_ODD),e=clutchT(Telemetry.CLUTCH_EVEN);if(Float.isNaN(o)&&Float.isNaN(e))return;
        int lv=Math.max(Telemetry.clutchLevel(o),Telemetry.clutchLevel(e));
        panel(c,x,y,132,18,lv==2?D():0xff111516,lv==2?D():lv==1?AMBER:LINE);
        centered(c,"ODD "+(Float.isNaN(o)?"—":Telemetry.format("%.0f",o)+"°")+"  EVEN "+(Float.isNaN(e)?"—":Telemetry.format("%.0f",e)+"°"),x+66,y+13,10,lv==2?BG:lv==1?AMBER:MUTED,true);
    }
    /** 6MT clutch switch as a chip: filled with the accent and IN while pressed, OUT outlined, a dash with no signal. */
    private void clutchChip(Canvas c,float x,float y){
        Telemetry.Sample k=samples[Telemetry.CLUTCH];boolean seen=k.valid,in=seen&&k.value>0;
        panel(c,x,y,132,18,in?BLUE:0xff111516,in?BLUE:LINE);
        centered(c,"CLUTCH "+(!seen?"—":in?"IN":"OUT"),x+66,y+13,10,in?BG:MUTED,true);
    }
    private void pedal(Canvas c,String label,String prefix,String unit,int x,int color,float maximum){
        panel(c,x,377,376,57,0xff111516,LINE);
        text(c,label,x+14,396,10,MUTED,true);
        String v=value(prefix);
        fitted(c,v,x+14,423,25,85,WHITE);
        text(c,unit,x+105,422,11,MUTED,false);
        float fraction=Math.max(0,Math.min(1,numeric(prefix)/maximum));
        for(int i=0;i<20;i++)box(c,x+148+i*10.6f,403,x+155+i*10.6f,421,fraction>i/20f?color:LINE);
    }
    private final PowerBand.Strip f1Strip=new PowerBand.Strip();
    private static Shader bulb(int rgb){int h=rgb&0xffffff;
        return new RadialGradient(0,0,32,new int[]{0xffffffff,0xfffffff3,rgb,0xff000000|h,0x82000000|h,0x32000000|h,h},new float[]{0,.12f,.26f,.33f,.4f,.6f,1},Shader.TileMode.CLAMP);}
    private static final Shader[] BULBS={bulb(0xff47ff75),bulb(0xffff2438),bulb(0xff617fff),bulb(0xff70dcff)};
    private static final Shader BULB_RIM=new LinearGradient(0,-17,0,17,new int[]{0xffb4bcc6,0xff485059,0xff0b0c10,0xff676971},new float[]{0,.14f,.75f,1},Shader.TileMode.CLAMP),
        BULB_GLASS=new RadialGradient(-3,-4,14,new int[]{0xff2a3038,0xff101317,0xff050607},new float[]{0,.6f,1},Shader.TileMode.CLAMP);
    private void drawCluster(Canvas c){boolean was=b(true),wi=info;info=true;square=true;try{drawCluster0(c);}finally{bBack(was);info=wi;square=false;}}
    /** The gear on its accent plate: the car's 212 x 247 one, or as much larger as another shape has room for. */
    private void gearPlate(Canvas c,float l,float t,float r,float b){
        final float wide=(r-l)/212/((b-t)/247),k=Math.min((r-l)/212,(b-t)/247),z=184*k*Math.max(1,Math.min(1.25f,wide)),x=(l+r)/2;box(c,l,t,r,b,BLUE);   // a plate wider than the car's 212x247: a taller gear between the two labels
        centered(c,"E M S  G E A R",x,t+28*k,15*k,BG,true);
        String gear=value("현재 기어");paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(z);float gw=paint.measureText(gear),most=r-l-22*k,sz=gw>most?z*most/gw:z;   // "M7" ran past the 212-wide box
        centered(c,gear,x,t+201*k+(b-t-247*k)/2+(z-184*k)*0.14f-(z-sz)*0.36f,sz,BG,true);
        {String lg=CarModel.current().logo;centered(c,"i30 PD".equals(lg)?"i 3 0  P D":lg.replaceAll("(?<=.)(?=.)"," "),x,b-17*k,11*k,BG,true);}   // the car's name, as on the other face (drawCluster)
    }
    private void drawCluster0(Canvas c){
        if(ClusterKit.phone)box(c,0,52,800,480+ClusterKit.ey,BG);   // one plain ground under a phone's pieces: the page's gradient showed where they meet
        float rpm=Math.max(0,Math.min(profile.maxRpm,numeric("엔진 RPM")));
        float z=NumText.least(11,20,83,NumText.VALUE_DP);boolean tall=z>16;   // upright on the phone: the word alone, the number over its unit
        text(c,cue.shift?"SHIFT ↑":tall?"SHIFT":"SHIFT / LED",20,tall?88:83,tall?cue.shift?z*.85f:z:z,cue.shift?RED:MUTED,true);
        if(tall){paint.setTextAlign(Paint.Align.RIGHT);text(c,profile.rpmText(shiftTarget),782,84,z,WHITE,true);text(c,"rpm",782,101,z*.67f,MUTED,true);paint.setTextAlign(Paint.Align.LEFT);}
        else text(c,profile.rpmText(shiftTarget)+" rpm",z>12?672:690,83,z,MUTED,true);
        int flash=cue.shift?((frameTime/390)%2==0?255:165):255;
        for(int i=0;i<15;i++){   // 3D 변속등 (upstream 2d191424): green, red, blue in fives, all blue-white to shift
            c.save();c.translate(152+i*33+6*(i/5),79);c.scale(.8f,.8f);
            paint.setShader(BULB_RIM);c.drawCircle(0,0,16.5f,paint);paint.setShader(null);
            paint.setColor(0xff070809);c.drawCircle(0,0,15,paint);
            paint.setShader(BULB_GLASS);c.drawCircle(0,0,12,paint);paint.setShader(null);
            if(cue.shift||i<cue.leds){paint.setShader(BULBS[cue.shift?3:i/5]);paint.setAlpha(flash);c.drawCircle(0,0,32,paint);paint.setShader(null);paint.setAlpha(255);}
            else{paint.setColor(0x38ffffff);c.drawCircle(-4,-5,3,paint);}
            c.restore();
        }
        PowerCurve.Shade sh=PowerBand.active(profile.redline);   // RPM 바에 토크 농담: the same bar, shaded by the learned torque
        if(sh!=null)f1Strip.draw(c,sh,18,105,782,108,profile.maxRpm,rpm,Float.MAX_VALUE,T(BLUE),T(LINE),0,0);
        else{box(c,18,105,782,108,LINE);if(rpm>0)box(c,18,105,18+764*rpm/profile.maxRpm,108,BLUE);}
        ColdRpm.hbar(c,18,105,782,108,profile.maxRpm,5);ColdRpm.label(c,782,124,11,Paint.Align.RIGHT);   // 냉간 한계
        {String ln=PowerBand.barsNote(profile.redline);if(ln!=null)text(c,ln,18,124,11,MUTED,false);}   // under 100 %: why the bar is plain / how far it is
        // Central gear is the primary cue, like a single-seat race display; a phone upright: as wide as the page, under the car's picture (Shapes).
        if(ClusterKit.phone&&ClusterKit.ey>0)gearPlate(c,18,486,782,474+ClusterKit.ey);else gearPlate(c,294,120,506,367);
        text(c,"SPEED",22,148,14,MUTED,true);
        text(c,"km/h",229,148,12,MUTED,false);
        centered(c,value("속도 km/h"),150,253,88,WHITE,true);
        box(c,18,276,276,278,LINE);
        f1Tile(c,0,22,175,250);   // hold to pick (Tiles): intake air by default, coolant on the right
        text(c,"ENGINE",526,148,14,MUTED,true);
        text(c,"rpm",749,148,12,MUTED,false);
        centered(c,value("엔진 RPM"),653,247,69,RevMatch.matched(samples,profile)>0?0xff3ddc84:WHITE,true);   // green: a 6MT blip on a lower gear's rpm
        box(c,524,276,782,278,LINE);
        f1Tile(c,1,528,685,760);
        accelPedal(c,18);
        pedal(c,"BRAKE PRESSURE", "브레이크 압력 bar", "bar",406,RED,100);
        if(profile.trans==VehicleProfile.Trans.MT)clutchChip(c,406+230,382);   // 6MT: the clutch beside the brake (EMS12 CLU_ACK)
        else clutchTempChip(c,406+230,382);   // 7DCT: the clutch temperatures in the same place
        button(c,"−",548,438,42,40,false,BLUE);
        text(c,UiText.t("목표 ")+profile.rpmText(shiftTarget)+" rpm",604,464,12,BLUE,true);
        button(c,"+",740,438,42,40,false,BLUE);
    }
    private static final String[] HEAD={"SPEED / km/h","ENGINE / rpm","EMS GEAR","ACCEL / %","BRAKE / bar"};
    private void drawDashboard(Canvas c){boolean was=b(true);try{dashboard(c);}finally{bBack(was);}}   // 값 칸: B faces and thin numbers
    private void dashboard(Canvas c){
        OverviewLayout o=overviewLayout;
        if(bOn&&spP())box(c,0,52,800,480,BG);   // B: the warm black under the cards (in the still layer)
        if(ovEdit&&spP())for(int r=0;r<OverviewLayout.ROWS;r++)for(int q=0;q<OverviewLayout.COLS;q++)if(o.free(r,q)){   // 편집: the empty places
            float x=OverviewLayout.X0+q*OverviewLayout.CW,y=OverviewLayout.Y0+r*OverviewLayout.CH;round(c,x,y,x+OverviewLayout.CW-OverviewLayout.GX,y+OverviewLayout.CH-OverviewLayout.GY,Look.R_CARD,Look.S1);}
        for(int slot=0;slot<o.count();slot++){
            int i=o.signalAt(slot);
            if((i==Telemetry.CLUTCH_ODD||i==Telemetry.DCT_LIFE_ODD)&&profile.trans!=VehicleProfile.Trans.DCT&&!ovEdit)continue;   // only a DCT has these clutches: the slot stays empty
            float x=o.left(i),y=o.top(i),w=o.width(i),h=o.height(i);int sz=o.size(i);
            if(ovEdit){if(lpP())editMarks(c,i,x,y,w,h);continue;}   // 편집: the name and the chips only (owner 12-21: values under the chips crowded them)
            if(o.grouped(i)){if(lpP()){   // grouped cards: whole, live; 2 x 2 the same card twice as large
                if(sz==OverviewLayout.S22){c.save();c.translate(x,y);c.scale(2,2);groupCard(c,i,0,0,w/2,h/2);c.restore();}else groupCard(c,i,x,y,w,h);}}
            else if(i==Telemetry.BAT_VOLTAGE&&o.style(i)==2&&batFour())batteryCard(c,x,y,w,h,sz);
            else{String title=o.headline(i)?HEAD[o.headIndex(i)]:UiText.t(Telemetry.name(i));
                if(sz==OverviewLayout.S11)overviewCard(c,i,title,x,y,w,h);else bigCard(c,i,title,x,y,w,h,sz);}
        }
    }
    /** 편집: the card's face and name, no values (owner 12-21: the chips crowded the numbers, MAX 지움 over 출력 · 토크's PS), the
     *  accent edge while dragged, the hide chip at its bottom left, the size chip at its bottom right (OverviewLayout.chip). */
    private void editMarks(Canvas c,int i,float x,float y,float w,float h){
        OverviewLayout o=overviewLayout;
        panel(c,x,y,w,h,PANEL,LINE);
        fitted(c,o.headline(i)?HEAD[o.headIndex(i)]:o.grouped(i)?UiText.t(GROUP_KO[groupIndex(i)]):UiText.t(Telemetry.name(i)),x+10,y+22,14,w-20,WHITE);
        if(i==ovDrag)ring(c,x,y,x+w,y+h,Look.R_CARD,3,Look.accent());   // B: only the card in hand has an edge (owner 12-20 remnants 2)
        float[] r=OverviewLayout.chipRect(x,y,w,h,OverviewLayout.CHIP_HIDE);
        round(c,r[0],r[1],r[2],r[3],(r[3]-r[1])/2,Look.S2);float m=(r[0]+r[2])/2,n=(r[1]+r[3])/2;   // B pills, no frame
        stroke(c,m-6,n-6,m+6,n+6,WHITE,2.5f);stroke(c,m-6,n+6,m+6,n-6,WHITE,2.5f);
        r=OverviewLayout.chipRect(x,y,w,h,OverviewLayout.CHIP_SIZE);
        round(c,r[0],r[1],r[2],r[3],(r[3]-r[1])/2,Look.S2);centered(c,OverviewLayout.SIZE_NAMES[overviewLayout.size(i)],(r[0]+r[2])/2,r[3]-8,15,WHITE,true);
        if(OverviewLayout.hasMax(i)){r=OverviewLayout.chipRect(x,y,w,h,OverviewLayout.CHIP_MAX);   // the card's peak starts over here (owner 12-14; was the card's hold)
            round(c,r[0],r[1],r[2],r[3],(r[3]-r[1])/2,Look.S2);centered(c,UiText.t("MAX 지움"),(r[0]+r[2])/2,r[3]-10,14,WHITE,true);}
    }
    /** 편집's bar over the header and, with ovList, the 항목 list (every card: 켬 · 끔, its size, 자리 없음). The car's only:
     *  the phone draws its own bar and opens a list (it shows the page from under the header). */
    private void drawOvEdit(Canvas c){boolean was=b(true);try{ovEdit(c);}finally{bBack(was);}}   // B, as 전체 조망 and 설정 (owner 12-20 remnants 2)
    private void ovEdit(Canvas c){
        box(c,0,0,800,52,BG);box(c,0,51,800,52,LINE);
        text(c,UiText.t("조망 편집"),20,33,20,WHITE,true);fitted(c,UiText.t("끌어서 순서"),150,32,13,270,MUTED);
        String[] b={UiText.t("항목"),UiText.t("기본값"),UiText.t("완료")};
        for(int k=0;k<3;k++){float[] r=OverviewLayout.barRect(k+1);boolean on=k==2||k==0&&ovList;
            button(c,b[k],r[0],r[1],r[2]-r[0],r[3]-r[1],on,BLUE);}
        if(!ovList)return;
        box(c,0,52,800,480,0xf2000000|(BG&0xffffff));
        OverviewLayout o=overviewLayout;
        for(int k=0;k<o.all();k++){int s=o.item(k);float[] r=OverviewLayout.listRect(k);boolean on=o.on(s);
            round(c,r[0],r[1],r[2],r[3],Look.R_BTN,on?Look.S2:Look.S1);   // B rows: faces, the tick an accent dot
            if(on)round(c,r[0]+10,r[1]+8,r[0]+28,r[1]+26,9,Look.accent());else ring(c,r[0]+10,r[1]+8,r[0]+28,r[1]+26,9,2,Look.TEXT3);
            String name=UiText.t(overviewName(o,s));
            String note=!on?UiText.t("끔"):!o.placed(s)?UiText.t("자리 없음"):OverviewLayout.SIZE_NAMES[o.size(s)];
            paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(13);float nw=NumText.width(note,paint);
            fitted(c,name,r[0]+38,r[3]-11,16,r[2]-r[0]-60-nw,on?WHITE:MUTED);
            text(c,note,r[2]-10-nw,r[3]-11,13,on&&!o.placed(s)?AMBER:MUTED,false);}
    }
    private static final String[] HEAD_KO={"차량 속도","엔진 회전수","EMS 기어","가속 페달","브레이크 압력"};
    /** The list's names of the grouped cards (their own titles). */
    private static final String[] GROUP_KO={"타이어 공기압","TCS · ESC · ABS","DCT 클러치","DCT 클러치 잔량","출력 · 토크"};
    private static int groupIndex(int s){return s==Telemetry.TPMS_FL?0:s==Telemetry.TCS?1:s==Telemetry.CLUTCH_ODD?2:s==Telemetry.DCT_LIFE_ODD?3:4;}
    /** The list's name of a card (the phone's list too). */
    public static String overviewName(OverviewLayout o,int s){return o.headline(s)?HEAD_KO[o.headIndex(s)]:o.grouped(s)?GROUP_KO[groupIndex(s)]:Telemetry.name(s);}
    private void groupCard(Canvas c,int i,float x,float y,float w,float h){
        if(i==Telemetry.CLUTCH_ODD){clutchCard(c,x,y,w,h);
            boolean hot=Telemetry.clutchLevel(clutchT(Telemetry.CLUTCH_ODD))==2||Telemetry.clutchLevel(clutchT(Telemetry.CLUTCH_EVEN))==2;   // on the red face: its dark text
            peakTag(c,Peaks.DCT2,UiText.t("DCT 클러치"),x+10,x+w-10,y+20,11,hot?BG:PEAK);return;}
        if(i==Telemetry.DCT_LIFE_ODD){lifeCard(c,x,y,w,h);return;}
        panel(c,x,y,w,h,PANEL,LINE);stub(c,x,y,BLUE);
        if(i==Telemetry.POWER){
            fitted(c,UiText.t("출력 · 토크"),x+10,y+20,13,w-20,MUTED);
            for(int n=0;n<2;n++){
                float t=y+45+n*32;
                num(c,value(PREFIX[i+n]),x+10,t,22,BLUE);
                text(c,Telemetry.UNITS[i+n],x+w-10-36,t,11,MUTED,false);
                String mx=Telemetry.peak(i+n).text(true,true);if(mx!=null)fitted(c,mx,x+10,t+12,10,w-20,MUTED);   // this drive's peak; hold the card to clear it
            }
        }else if(i==Telemetry.TPMS_FL){
            fitted(c,UiText.t("타이어 공기압"),x+10,y+20,13,w-20,MUTED);
            String[] corners={"FL","FR","RL","RR"};
            for(int n=0;n<4;n++){
                float l=x+10+(n%2)*69,t=y+44+(n/2)*25;
                text(c,corners[n],l,t,10,MUTED,false);
                num(c,value(PREFIX[i+n]),l+20,t,20,BLUE);
                float tt=samples[Telemetry.TIRE_TEMP_FL+n].value;
                if(samples[Telemetry.TIRE_TEMP_FL+n].valid&&!Float.isNaN(tt))fitted(c,Fmt.f("%.0f°",tt),l+47,t,10,19,MUTED);   // 3 digits narrowed: they reached the next FR/RR (12-16)
            }
            text(c,"psi",x+10,y+88,11,MUTED,false);
        }else{
            fitted(c,"TCS · ESC · ABS",x+10,y+20,13,w-20,MUTED);
            for(int n=0;n<3;n++){
                float t=y+43+n*22;Telemetry.Sample s=samples[i+n];
                text(c,UiText.t(Telemetry.LABELS[i+n]),x+10,t,12,MUTED,false);
                text(c,s.valid?(s.value==1?UiText.t(n==2?"경고":"꺼짐"):UiText.t("정상")):"—",x+66,t,16,s.valid&&s.value==1?D():bOn?WHITE:Theme.current().calm(BLUE),!bOn||s.valid&&s.value==1);   // B: 정상 regular in text colour, 꺼짐 · 경고 bold red   // TCS / ESC 1 = switched off, ABS 1 = warning lamp
            }
        }
    }
    /** 최고값's yellow (dash-design), as 부스트 · 출력·토크 draw theirs. */
    private static final int PEAK=0xffffd23f;
    /** This drive's highest reading of sig (Peaks, the floating window's own figure), right-aligned at r (20 px: left, at l). left: what is already on
     *  that line (13 px, from l), null for nothing; no room beside it, no peak. */
    private void peakTag(Canvas c,int sig,String left,float l,float r,float y,float size,int color){
        String kept=stillLayer!=RaceRenderer.ALL&&sig<ovPeak.length?ovPeak[sig]:null,s=stillLayer==RaceRenderer.STILL?kept:Peaks.text(sig);
        if(stillLayer==RaceRenderer.LIVE&&(s==null?kept==null:s.equals(kept)))return;   // in the still layer already
        paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(size);
        float w=s==null?0:peakW.width(s,paint),k=stillLayer!=RaceRenderer.LIVE||kept==null?0:peakW.width(kept,paint);
        if(left!=null){paint.setTextSize(13);l+=widths.width(left,paint)+6;}
        boolean atL=size==20;   // 2 x 2: under the unit, from the left
        if(k>0&&k<=r-l)box(c,(atL?l:r-k)-1,y-size,(atL?l+k:r)+1,y+3,PANEL);   // the kept one, no longer true: the card's face over it
        if(s!=null&&w<=r-l)text(c,s,atL?l:r-w,y,size,color,false);
    }
    /** The peaks in the still layer (index = signal): one still rising is drawn live over it, and all go in once none has
     *  changed for PEAK_REST_MS, so a pull makes the layer again once, not at each new figure, and at rest no peak costs a frame. */
    private final String[] ovPeak=new String[Telemetry.LABELS.length],ovPeakLast=new String[Telemetry.LABELS.length];
    private long ovPeakAt;private int ovPeakGen;
    static final long PEAK_REST_MS=3000;
    private void keepPeaks(long now){
        boolean differ=false;
        for(int k=0;k<overviewLayout.count();k++){int s=overviewLayout.signalAt(k);if(!Peaks.has(s)||overviewLayout.grouped(s))continue;
            String t=Peaks.text(s);if(t==null?ovPeakLast[s]!=null:!t.equals(ovPeakLast[s])){ovPeakLast[s]=t;ovPeakAt=now;}
            differ|=t==null?ovPeak[s]!=null:!t.equals(ovPeak[s]);}
        if(differ&&(now-ovPeakAt>=PEAK_REST_MS||now<ovPeakAt)){System.arraycopy(ovPeakLast,0,ovPeak,0,ovPeak.length);ovPeakGen++;}
    }
    private void overviewCard(Canvas c,int i,String title,float x,float y,float w,float h){
        boolean head=overviewLayout.headline(i),ok=samples[i].valid&&!Float.isNaN(samples[i].value)&&!Float.isInfinite(samples[i].value);
        int style=overviewLayout.style(i),color=bOn?WHITE:samples[i].changed?0xffe9f7ff:BLUE;
        if(spP()){panel(c,x,y,w,h,PANEL,LINE);stub(c,x,y,head&&i==0?RED:BLUE);
            fitted(c,title,x+10,y+(head?18:22),head?11:13,w-20,MUTED);}
        if(stillLayer==RaceRenderer.STILL){   // the empty track or arc and the unit; what moves comes live over them
            if(style==1){float t=y+(head?59:64);if(bOn)round(c,x+10,t+2,x+w-10,t+5,1.5f,Look.S3);else box(c,x+10,t,x+w-10,t+7,LINE);}
            else if(style!=2){float cx=x+32,cy=y+(head?46:56),radius=head?17:23;paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(head?3:4);paint.setColor(T(LINE));
                rr.set(cx-radius,cy-radius,cx+radius,cy+radius);c.drawArc(rr,150,240,false,paint);paint.setStyle(Paint.Style.FILL);}
            if(!head)text(c,Telemetry.UNITS[i],x+10,y+85,11,MUTED,false);
            peakTag(c,i,null,x+45,x+w-10,y+85,12,PEAK);return;}
        boolean live=stillLayer==RaceRenderer.LIVE;
        String number=ok||i==8?value(i):"—";   // the gear card: P / R / N come from the selector while the gear itself is not valid
        float lo=GaugeRenderer.min(i,Telemetry.UNITS[i]),hi=GaugeRenderer.max(i,Telemetry.UNITS[i]);
        // Unsupported gears keep the existing dash and have no gauge position.
        boolean position=ok&&(i!=8||(samples[i].value>=1&&samples[i].value<=8));
        float f=position?Math.max(0,Math.min(1,(Glide.bar(i,Telemetry.displayValue(i,samples[i].value))-lo)/(hi-lo))):0;   // the bar glides (Glide.bar), the number does not
        if(style==2){
            fittedNumber(c,number,x+10,y+(head?61:63),head?(i==0?35:38):32,w-20,color);
        }else if(style==1){
            fittedNumber(c,number,x+10,y+(head?48:54),head?28:29,w-20,color);
            float t=y+(head?59:64),b=t+7;
            if(bOn){if(!live)round(c,x+10,t+2,x+w-10,t+5,1.5f,Look.S3);if(position)round(c,x+10,t+2,x+10+Math.max(3,(w-20)*f),t+5,1.5f,T(BLUE));}   // B: a 3 px line
            else{if(!live)box(c,x+10,t,x+w-10,b,LINE);if(position)box(c,x+10,t,x+10+(w-20)*f,b,BLUE);}
            if(lo<0){float zero=x+10+(w-20)*(-lo)/(hi-lo);stroke(c,zero,t-2,zero,b+2,MUTED,1);}
        }else{
            float cx=x+32,cy=y+(head?46:56),radius=head?17:23;
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(head?3:4);paint.setColor(T(LINE));
            RectF arc=rr;arc.set(cx-radius,cy-radius,cx+radius,cy+radius);if(!live)c.drawArc(arc,150,240,false,paint);
            if(position){paint.setColor(T(BLUE));DialArt.sweep(c,cx,cy,radius,150,240*f,head?3:4,paint);}   // lines (from upstream 760eed8f)
            paint.setStyle(Paint.Style.FILL);
            if(position){double angle=Math.toRadians(150+240*f);stroke(c,cx,cy,cx+(float)Math.cos(angle)*(radius-6),cy+(float)Math.sin(angle)*(radius-6),WHITE,1.5f);paint.setColor(T(BLUE));c.drawCircle(cx,cy,2,paint);}
            fittedNumber(c,number,x+58,y+(head?54:66),head?26:28,w-68,color);
        }
        if(!head&&!live)text(c,Telemetry.UNITS[i],x+10,y+85,11,MUTED,false);
        peakTag(c,i,null,x+45,x+w-10,y+85,12,PEAK);   // the unit's line, at the right
        if(i==Telemetry.GRADE&&ok)GradeMark.draw(c,paint,x+w-10,y+85,24,Telemetry.displayValue(i,samples[i].value),T(BLUE));
    }
    // ---- 배터리 칸 (owner 12-24, "가"): the voltage card as a number carries the battery sensor's charge, current and temperature on a line under it ----
    static final int[] BAT={Telemetry.BAT_SOC,Telemetry.BAT_CURRENT,Telemetry.BAT_TEMP};
    private static final String[] BAT_KO={"충전율","전류","온도"},BAT_EN={"Charge","Current","Temp"};static final String[] BAT_U={"%","A","°C"};
    /** The sensor has been heard since the start (a short gap shows —). A car without one keeps the voltage's own card, and so does a card turned to its bar or arc. */
    private boolean batFour(){return samples!=null&&samples.length>Telemetry.BAT_REF&&samples[Telemetry.BAT_SOC].seen;}
    private boolean batRef(){return samples[Telemetry.BAT_REF].valid&&samples[Telemetry.BAT_REF].value>0;}
    static String batName(int k){return ("ko".equals(UiText.language())?BAT_KO:BAT_EN)[k];}
    /** Reading k with its unit small after it; al: x is its left end (-1), middle (0) or right end (1). Returns its width. */
    private float batVal(Canvas c,int k,String u,float x,float y,float size,int al){
        String s=value(BAT[k]);float us=Math.max(11,size*.68f);
        paint.setTypeface(light());paint.setTextSize(size);float w=NumText.width(s,paint);
        paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(us);float uw=widths.width(u,paint)+1;
        float l=al<0?x:al>0?x-w-uw:x-(w+uw)/2;num(c,s,l,y,size,BLUE);text(c,u,l+w+1,y,us,MUTED,false);return w+uw;}
    /** The voltage and its V, in the room of "00.00" always, so the V stays put. Returns the V's right end. */
    private float batVolt(Canvas c,float x,float y,float size){
        float dw=digitW.of(paint,size,light())[10],vw=4*dw+NumText.advance(paint,'.'),us=Math.max(12,size*.4f);
        fittedNumber(c,value(Telemetry.BAT_VOLTAGE),x,y,size,vw+1,WHITE);text(c,"V",x+vw+3,y,us,MUTED,false);return x+vw+3+us*.7f;}
    /** A bolt while charging, a down arrow while discharging, nothing at 0 A or without the reading: middle cx, foot b, h high. */
    private void batMark(Canvas c,float cx,float b,float h){
        Telemetry.Sample a=samples[Telemetry.BAT_CURRENT];if(!a.valid||a.value==0)return;BatteryMark.draw(c,paint,cx,b,h,a.value>0,a.value>0?T(BLUE):T(WHITE));}
    private void batteryCard(Canvas c,float x,float y,float w,float h,int sz){
        boolean big=sz==OverviewLayout.S22,wide=sz==OverviewLayout.S21,tall=sz==OverviewLayout.S12,one=!big&&!wide&&!tall;float l=x+10,r=x+w-10;
        if(spP()){panel(c,x,y,w,h,PANEL,LINE);stub(c,x,y,BLUE);float z=big?16:13,ty=y+(big?26:one?20:22);text(c,UiText.t("배터리"),l,ty,z,MUTED,false);
            if(batRef()){String nt=UiText.t("충전율 참고");float ns=big?14:11;paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(ns);text(c,nt,r-widths.width(nt,paint),ty,ns,MUTED,false);}
            for(int k=0;k<3&&!one;k++){if(wide)text(c,batName(k),l+(k==0?0:k==1?92:208),y+88,11,MUTED,false);else if(tall)text(c,batName(k),l,y+114+k*34,12,MUTED,false);else text(c,batName(k),l+(k==2?202:k*96),y+148,15,MUTED,false);}}
        if(!lpP())return;
        if(one){batVolt(c,l,y+58,35);batMark(c,r-7,y+58,22);
            float a=l+batVal(c,0,"%",l,y+86,16,-1),b=r-batVal(c,2,"°",r,y+86,16,1);batVal(c,1,"A",(a+b)/2,y+86,16,0);return;}
        if(wide){batMark(c,batVolt(c,l,y+63,44)+22,y+63,28);for(int k=0;k<3;k++)batVal(c,k,BAT_U[k],l+(k==0?79:k==1?198:282),y+88,17,1);}
        else if(tall){batVolt(c,l,y+66,38);batMark(c,r-8,y+66,24);for(int k=0;k<3;k++)batVal(c,k,BAT_U[k],r,y+114+k*34,22,1);}
        else{batMark(c,batVolt(c,l,y+96,66)+24,y+96,40);for(int k=0;k<3;k++)batVal(c,k,BAT_U[k],l+(k==2?202:k*96),y+180,26,-1);}
    }
    /** A value card larger than 1 x 1 (owner 12-13): the number larger and its gauge with the scale's ends, whatever the
     *  1 x 1 style. 2 x 1: the number at the left, a bar at the right; 1 x 2: the number on top, an arc under it; 2 x 2: a
     *  large number at the left, a large arc at the right. Still pass: panel, title, unit, empty track and the ends. */
    private void bigCard(Canvas c,int i,String title,float x,float y,float w,float h,int sz){
        boolean head=overviewLayout.headline(i),ok=samples[i].valid&&!Float.isNaN(samples[i].value)&&!Float.isInfinite(samples[i].value),live=stillLayer==RaceRenderer.LIVE;
        int color=bOn?WHITE:samples[i].changed?0xffe9f7ff:BLUE;
        float lo=GaugeRenderer.min(i,Telemetry.UNITS[i]),hi=GaugeRenderer.max(i,Telemetry.UNITS[i]);
        boolean position=ok&&(i!=8||(samples[i].value>=1&&samples[i].value<=8));
        float f=position?Math.max(0,Math.min(1,(Glide.bar(i,Telemetry.displayValue(i,samples[i].value))-lo)/(hi-lo))):0;
        boolean big=sz==OverviewLayout.S22;
        if(spP()){panel(c,x,y,w,h,PANEL,LINE);stub(c,x,y,head&&i==0?RED:BLUE);
            fitted(c,title,x+10,y+(big?26:22),big?16:13,w-20,MUTED);
            text(c,Telemetry.UNITS[i],x+10,y+(sz==OverviewLayout.S21?88:sz==OverviewLayout.S12?94:150),big?15:11,MUTED,false);}
        if(sz==OverviewLayout.S21){
            float l=x+w*0.52f,r=x+w-14,t=y+46,b=t+10;
            if(!live){box(c,l,t,r,b,LINE);scaleEnds(c,lo,hi,l,r,b+20,11);
                if(lo<0){float z=l+(r-l)*(-lo)/(hi-lo);stroke(c,z,t-3,z,b+3,MUTED,1);}}
            if(lpP()&&position)box(c,l,t,l+(r-l)*f,b,BLUE);
        }else{
            float cx=big?x+w*0.73f:x+w/2,cy=big?y+116:y+150,rad=big?62:42,sw=big?9:6;
            if(!live){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(sw);paint.setColor(T(LINE));rr.set(cx-rad,cy-rad,cx+rad,cy+rad);c.drawArc(rr,150,240,false,paint);paint.setStyle(Paint.Style.FILL);
                scaleEnds(c,lo,hi,cx-rad*0.87f,cx+rad*0.87f,cy+rad*0.5f+(big?24:18),big?13:11);}
            if(lpP()&&position){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(sw);paint.setColor(T(BLUE));DialArt.sweep(c,cx,cy,rad,150,240*f,sw,paint);paint.setStyle(Paint.Style.FILL);
                double a=Math.toRadians(150+240*f);stroke(c,cx,cy,cx+(float)Math.cos(a)*(rad-sw-4),cy+(float)Math.sin(a)*(rad-sw-4),WHITE,big?2.5f:1.5f);paint.setColor(T(BLUE));c.drawCircle(cx,cy,big?4:3,paint);}
        }
        if(lpP()){String number=ok||i==8?value(i):"—";
            if(sz==OverviewLayout.S21)fittedNumber(c,number,x+10,y+66,head?40:36,w*0.52f-22,color);
            else if(sz==OverviewLayout.S12)fittedNumber(c,number,x+10,y+68,head?40:36,w-20,color);
            else fittedNumber(c,number,x+10,y+118,head?66:60,w*0.46f-10,color);}
        if(i==Telemetry.GRADE&&ok&&lpP()){float gv=Telemetry.displayValue(i,samples[i].value);   // where the peak would be: this value has none
            if(sz==OverviewLayout.S21)GradeMark.draw(c,paint,x+w-14,y+34,30,gv,T(BLUE));else if(sz==OverviewLayout.S12)GradeMark.draw(c,paint,x+w-10,y+94,30,gv,T(BLUE));else GradeMark.draw(c,paint,x+58,y+184,48,gv,T(BLUE));}
        if(sz==OverviewLayout.S21)peakTag(c,i,title,x+10,x+w-14,y+34,15,PEAK);   // over the bar's right end
        else if(sz==OverviewLayout.S12)peakTag(c,i,null,x+45,x+w-10,y+94,14,PEAK);   // the unit's line, over the arc
        else peakTag(c,i,null,x+10,x+118,y+182,20,PEAK);   // under the unit
    }
    /** A gauge's two ends under it: lo centred at l, hi at r. */
    private void scaleEnds(Canvas c,float lo,float hi,float l,float r,float y,float size){
        centered(c,scaleText(lo),l,y,size,MUTED,false);centered(c,scaleText(hi),r,y,size,MUTED,false);}
    private static String scaleText(float v){return Fmt.f(Math.abs(v)<10&&v!=Math.round(v)?"%.1f":"%.0f",v);}
}
