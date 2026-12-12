package com.veloster.vehicle;

import com.veloster.i18n.UiText;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.Path;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Bitmap;
import android.graphics.RectF;
import java.util.Locale;

/** Original N/PIT drawing geometry, with only received vehicle samples as values. */
public final class PitRenderer {
    /** Every colour goes through the selected theme (identity for N). */
    private static int T(int c){return Theme.current().map(c);}
    private static int D(){return Theme.current().danger;}
    private final Paint paint=new Paint(3);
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
    private final RaceRenderer raceRenderer=new RaceRenderer();
    private final NumText.Memo widths=new NumText.Memo();   // fitted(): card titles
    private final RaceRenderer.Digits digitW=new RaceRenderer.Digits();   // fittedNumber: digit widths per size
    private final LambdaCluster mtSport=new LambdaCluster();
    private final EcoCluster eco=ClusterRenderer.ECO;   // the engine's (its trip counts on CarEngine's tick)
    private final TachoCluster tacho=new TachoCluster();
    private final NeonCluster neon=new NeonCluster();
    /** The screens after RPM, in ClusterPicker order (아날로그, 신스웨이브, 정비, 레트로 8종, 출력·토크): drawn here like 에코 and RPM. */
    private final TrainCluster train=new TrainCluster();   // 파워트레인 (36)
    private final ClusterKit[] more={new AnalogCluster(),neon,new MaintenanceCluster(),new RetroCluster(),new PowerCluster(),new MusicCluster(),train};   // RetroCluster: 레트로 8종 (upstream 6289e95)
    /** Background thread (VehicleDash): the screens that build a lot on first sight draw once off screen (ClusterKit.warm). */
    public void warm(int screen,VehicleProfile p,long now){if(screen==ClusterPicker.ARCADE)clusterRenderer.warm(screen-ClusterPicker.CLASSIC,p,now);else if(screen==ClusterPicker.NEON)neon.warm(p,now);}   // ClusterPicker order: 아날로그, 신스웨이브
    private ClusterKit more(int pg){int s=pg+ClusterPicker.F1;return s==ClusterPicker.ANALOG?more[0]:s==ClusterPicker.NEON?more[1]:s==ClusterPicker.MAINT?more[2]:s==ClusterPicker.RETRO8?more[3]:s==ClusterPicker.POWER?more[4]:s==ClusterPicker.MUSIC?more[5]:s==ClusterPicker.TRAIN?more[6]:null;}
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
    public static void pixelPhone(boolean on,int l,int r,int b){PixelCluster.phone=on;PixelCluster.extL=on?l:0;PixelCluster.extR=on?r:0;PixelCluster.extB=on?b:0;}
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
    /** − / + sound rows from SettingsLayout.SOUND_VOLUME on (the first line is the name, the tap on it the default). */
    private static final String[] SOUND_ROW_NAMES={"음량","엔진음","팝 빈도","터보 휘슬","블로오프","지연 보정","팝 연발 길이 (시험)","리미터 (시험)","변속 크랙 (시험)","다운시프트 버블 (시험)"},
        SOUND_ROW_SUBS={null,"0 %면 터보 휘슬 · 블로오프만",null,null,null,"소리 늦음 줄이기 · 0이면 끔","페달 뗀 뒤 팝 시간","레드라인 점화 컷 · 0 %면 끔","올림 변속 크랙 · 0 %면 끔","내림 변속 팝 · 0 %면 끔"};
    private String soundValue(int row){
        int v=soundVals[row-SettingsLayout.SOUND_VOLUME];
        if(row==SettingsLayout.SOUND_LEAD)return v==0?UiText.t("끔"):v+" ms";
        if(row>=SettingsLayout.SOUND_LIMITER&&v==0)return UiText.t("끔");
        return v+" %";
    }
    /** The stored 변속 목표 / 레드라인 are set (not the car's default): their [기본값] chip shows (VehicleDash). */
    public boolean shiftSet,redSet;
    private final float[] defBox=new float[4];
    /** A − / + row's value is not its default: the [기본값] (차임: 끔) chip shows. */
    private boolean stepChanged(int cat,int i){
        if(cat==SettingsLayout.FX)return i==SettingsLayout.FX_CHIME?SpeedChime.kmh>0:i==SettingsLayout.FX_BEEP_VOL?beepVol!=SettingsLayout.BEEP_VOL_DEFAULT:SettingsLayout.fxVol!=SettingsLayout.FX_VOL_DEFAULT;
        if(cat==SettingsLayout.SOUND){int k=i-SettingsLayout.SOUND_VOLUME;return soundVals[k]!=SettingsLayout.SOUND_DEFAULT[k];}
        if(i==SettingsLayout.RPM_DYNO_MASS)return VirtualDyno.massKg!=VirtualDyno.MASS_DEFAULT;if(i==SettingsLayout.RPM_DYNO_K)return VirtualDyno.kPct!=VirtualDyno.K_DEFAULT;
        return i==SettingsLayout.RPM_SHIFT?shiftSet:i==SettingsLayout.RPM_RED?redSet:ColdRpm.rpm!=ColdRpm.DEFAULT;
    }
    private static String screenName(int s){return s>=0&&s<ClusterPicker.COUNT?ClusterPicker.NAMES[s]:"원래 화면";}
    /** False when the shown layout draws its own track controls (the corner album-art button is hidden). */
    public boolean mediaToggleShown(){return !(symmetric&&(isCluster(page)&&clusterRenderer.ownsMediaToggle(page-PAGE_CLASSIC)||more(page)!=null&&more(page).ownsMediaToggle()));}
    /** Body tap on a Cluster layout (taxi meter button and the like); true when it was used. */
    /** 음악 화면 설정's 느리게 / 빠르게 under the finger (-1 / +1, 0 none) and one step of it (MusicCluster). */
    public int musicHoldDir(float x,float y){return symmetric&&more(page) instanceof MusicCluster?((MusicCluster)more[5]).holdDir(x,y):0;}
    public void musicStep(int d){if(symmetric&&more(page) instanceof MusicCluster)((MusicCluster)more[5]).step(d);}
    /** The phone's 음악 page: a tap as on the car. MISS: not taken; TOOK: taken (lyrics, the gear); -1 / 0 / 1: ◀◀ / ▶·❚❚ / ▶▶
     *  pressed, for the phone to send to the car (CarOutlet "media", issue #11). */
    public int phoneMusicTap(float x,float y){boolean t=clusterTap(x,y);int k=CassetteCluster.consumeKeyCmd();return !t?MISS:k==MusicCluster.TOGGLE?0:k==-1||k==1?k:TOOK;}
    public static final int MISS=-9,TOOK=9;
    /** A 음악 화면 설정 changed (once), and its 가사 글씨: the phone sends them to the car. */
    public static boolean musicEdited(){return MusicCluster.consumeEdited();}
    public static int lyricSize(){return MusicCluster.lyricSize;}
    public boolean clusterTap(float x,float y){return symmetric&&(isCluster(page)&&clusterRenderer.tap(page-PAGE_CLASSIC,x,y)||page==PAGE_ECO&&eco.tap(x,y)||page==PAGE_MANUAL&&mtSport.tap(x,y)||more(page)!=null&&more(page).tap(x,y));}
    /** The 에코 screen shows (VehicleDash: the fare hold, the coin sound, the frame rate). */
    public boolean ecoShown(){return symmetric&&page==PAGE_ECO;}
    /** 에코 on the phone: a tap's setting key (EcoCluster.phoneTap) or null, and that setting's value now. */
    public String phoneEcoTap(float x,float y){return ecoShown()?eco.phoneTap(x,y):null;}
    public static boolean ecoSetting(String key){return "eco_coins".equals(key)?EcoCluster.coins:EcoCluster.l100;}
    /** The 에코 car images (the phone reads them from its assets: no res/raw there); false while they are missing. */
    public static boolean ecoCar(){return EcoCluster.CAR!=null;}
    public static void ecoCar(android.graphics.Bitmap car,android.graphics.Bitmap paint){EcoCluster.CAR=car;EcoCluster.PAINT=paint;}
    /** The 출력·토크 screen shows (VehicleDash: the hold that clears the curve, the frame rate). */
    /** 음악: a crossfade, a title sliding in or the shift flash (MusicCluster.moving): the page draws faster just then. */
    public boolean musicMoving(){return symmetric&&more(page) instanceof MusicCluster&&((MusicCluster)more[5]).moving();}
    public boolean powerShown(){return symmetric&&more(page) instanceof PowerCluster;}
    /** 레트로 8종's style (the car's, RemoteConfig): the phone's upright placement follows it. */
    public static int retroStyle(){return RetroCluster.validStyle(RetroCluster.style);}
    /** The 출력·토크 tab on show (4 = 휠 다이노), -1 when another screen. */
    public int powerView(){ClusterKit k=more(page);return symmetric&&k instanceof PowerCluster?((PowerCluster)k).view:-1;}
    private final HeaderTabs header=new HeaderTabs();
    /** The tab strip VehicleDash hit-tests and scrolls; the same instance draws it. */
    public HeaderTabs header(){return header;}
    private final DriveStats stats=CarEngine.stats;   // the engine's: runs are recorded on its tick, whatever is drawn
    /** Session records (CarEngine's, fed on its tick whatever is on screen). */
    public DriveStats stats(){return stats;}
    private boolean symmetric;
    private int page;
    private LapTimer lap=new LapTimer();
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
        float slot=0;for(String d:DIGIT)slot=Math.max(slot,textWidth(d,HeaderClock.SIZE,true));
        float colon=textWidth(":",HeaderClock.SIZE,true),dw=HeaderClock.digitsWidth(slot,colon);
        float mw=clockMark.length()==0?0:Math.max(textWidth("AM",HeaderClock.MARK_SIZE,true),textWidth("PM",HeaderClock.MARK_SIZE,true));
        float k=HeaderClock.fit(dw,mw,HeaderClock.cell(clock12)),gap=mw>0?HeaderClock.GAP*k:0,x=HeaderClock.textLeft(dw*k+gap+mw*k,clock12);
        float base=HeaderClock.baseline(HeaderClock.SIZE*k),size=HeaderClock.SIZE*k;   // the digits in the middle of the buttons' height; the mark stands on the same line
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
        stroke(h,19,16,13,35,RED,4);stroke(h,27,16,21,35,BLUE,4);
        text(h,"i30 PD",LOGO_X,33,LOGO_SIZE,WHITE,true);
    }
    private static final float LOGO_X=36,LOGO_SIZE=23,LOGO_PAD=8;
    private Typeface logoFace;private float logoW=HeaderTabs.LOGO_W;
    /** The "i30 PD" logo's cell: its text in the bold face in use plus LOGO_PAD, never under LOGO_W (owner 12-10: with a wide
     *  font, 설정 → 글꼴, its "D" reached the ◀ zone). Measured only when the face changes (the unit reads the system font at boot). */
    private float logoW(){
        if(logoFace!=Typeface.DEFAULT_BOLD){logoFace=Typeface.DEFAULT_BOLD;paint.setTypeface(logoFace);paint.setTextSize(LOGO_SIZE);
            logoW=Math.max(HeaderTabs.LOGO_W,(float)Math.ceil(LOGO_X+NumText.width("i30 PD",paint)+LOGO_PAD));}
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
    public void setPage(int value){page=value;}
    public void setLap(LapTimer timer){lap=timer;}
    public void setOverviewLayout(OverviewLayout value){if(value!=null)overviewLayout=value;}
    private static final String[] PREFIX={"엔진 RPM","오일 온도","냉각수 온도","앞 왼쪽 휠","앞 오른쪽 휠","뒤 왼쪽 휠","뒤 오른쪽 휠","속도 km/h","현재 기어","스로틀 %","브레이크 압력 bar","횡가속","종가속","조향각","외기 온도","출력 (계산)","토크 (계산)","부스트 (계산)","앞 왼쪽 공기압","앞 오른쪽 공기압","뒤 왼쪽 공기압","뒤 오른쪽 공기압","TCS","ESC","ABS","배터리 SOC","배터리 전압","조향 속도","e-LSD 수치","흡기 온도"};
    private int index(String prefix){for(int i=0;i<PREFIX.length;i++)if(PREFIX[i].equals(prefix))return i;return -1;}
    private String value(String prefix){int i=index(prefix);
        if(i==8){Telemetry.Sample sel=samples[Telemetry.GEAR_SELECTOR];return Telemetry.gearText(samples[8].valid?samples[8].value:Float.NaN,sel.valid?sel.value:Float.NaN,profile);}   // P / R / N like the other pages: a DCT's gear is not valid there
        if(i<0||i>=samples.length||!samples[i].valid)return "—";
        return Telemetry.format(i==Telemetry.TORQUE?Telemetry.torqueFormat():i==0||i==7||i==Telemetry.POWER||(i>=Telemetry.TPMS_FL&&i<=Telemetry.BAT_SOC)||i==Telemetry.STEERING_SPEED?"%.0f":i==11||i==12?"%+.2f":i==13?"%+.1f":i==17||i==Telemetry.BAT_VOLTAGE?"%.2f":"%.1f",i==0?RpmText.step(samples[i].value):Telemetry.displayValue(i,samples[i].value));}
    private float numeric(String prefix){int i=index(prefix);return i>=0&&i<samples.length&&samples[i].valid?Telemetry.displayValue(i,samples[i].value):0;}
    private boolean changed(String prefix){int i=index(prefix);return i>=0&&i<samples.length&&samples[i].changed;}
    // Signals past the PREFIX list (e.g. THROTTLE_POS) are read by index.
    private String valueAt(int i){if(i<0||i>=samples.length||!samples[i].valid)return "—";return Fmt.f("%.1f",Telemetry.displayValue(i,samples[i].value));}
    private float numericAt(int i){return i>=0&&i<samples.length&&samples[i].valid?Telemetry.displayValue(i,samples[i].value):0;}
    // Accelerator pedal (signal 9, PV_AV_CAN) is how deep the pedal is pressed; the throttle plate
    // (THROTTLE_POS, TPS) is the actual valve opening. Both are shown; the bar tracks the pedal.
    private void accelThrottle(Canvas c,int x,int width){
        text(c,UiText.t("가속 · 스로틀"),x,420,11,MUTED,true);
        fitted(c,valueAt(9)+" / "+valueAt(Telemetry.THROTTLE_POS)+" %",x+66,422,18,width-66,WHITE);
        box(c,x,432,x+width,438,LINE);
        float fraction=Math.max(0,Math.min(1,Glide.bar(9,numericAt(9))/100));
        if(fraction>0)box(c,x,432,x+width*fraction,438,BLUE);
    }
    public void draw(Canvas c,int width,int height,boolean cluster,Telemetry model,long now){
        draw(c,width,height,cluster,model,now,0);
    }
    public void draw(Canvas c,int width,int height,boolean cluster,Telemetry model,long now,int target){
        draw(c,width,height,cluster,model,now,target,false,null);
    }
    public void draw(Canvas c,int width,int height,boolean cluster,Telemetry model,long now,int target,boolean media,MediaState.Snapshot track){
        mediaPage=cluster && media;raceMedia=media;music=track;
        frameTime=now;thModel=model;ClusterKit.clock12=clock12;
        // the engine's tick (CarEngine) took the snapshot and judged it; its last one up to CarEngine.STALE_MS; without one (host previews, the engine stopped) the judging alone
        CarEngine.CarState st=CarEngine.fresh(now)?CarEngine.state:null;
        if(st==null){st=CarEngine.judge(model.snapshot(now),model.profile(),target,now);ClusterRenderer.meters(st.samples,st.profile,now);}
        samples=st.samples.clone();profile=st.profile;   // a copy: Glide below changes the rpm in it
        Glide.rpm(samples,st.at,now);Glide.bars(samples,st.at,now);   // what is drawn from here on (the trip counts take the samples as they came, on the engine's tick)
        // The profile's range, so the "목표" label shows the target the cue really uses (a diesel's is 2100-4700).
        shiftTarget=st.shiftTarget;cue=st.cue;ColdRpm.shown=st.cold;
        c.save();c.scale(width/800f,height/480f);
        boolean behind=picker;   // the screen list and the settings: the page under them is a still picture (settingsBackdrop)
        this.cluster=cluster;int still=behind||mediaPage?0:stillPage(media);
        chrome(c,width,height,cluster,!behind&&still==0);   // a still page carries the background in its bitmap
        if(behind)settingsBackdrop(c,width,height,cluster,model,now,media);
        else{backdropKey=0;if(still!=0)drawStill(c,width,height,still,cluster,model,now,media);else drawPage(c,cluster,model,now,media);}
        if(picker){tbtShown=false;drawPicker(c,screen(cluster));}
        else{   // the track notice, then the navigation's next turn over every page but 게이지 and 그래프 (2026-12-04: in one else-if chain the turn's branch hid the notice everywhere but on 게이지)
            if(graphLayout==null&&!mediaPage && music!=null && music.notice && !showsMusic())drawMedia(c,true);
            if(graphLayout==null&&gaugeLayout==null){drawTbt(c,Tbt.current(frameTime));drawWxBand(c);}
            else{tbtShown=false;tbtBig=false;}   // not drawn here: nothing for tbtHit to take taps for
        }
        if(cluster&&!picker&&gaugeLayout==null&&graphLayout==null&&mediaToggleShown())drawArtworkToggle(c);
        {String mb=maintBanner;   // 정비 reminder: 6 s from the first frame it can be seen (not over the list, the camera or 내 차 / 네온 드라이브); a tap opens 정비 (VehicleDash)
         if(mb!=null&&maintBannerUntil==0&&!picker&&!model.rearCamera()&&!ownView(page))maintBannerUntil=frameTime+6000;
         if(!picker&&mb!=null&&frameTime<maintBannerUntil){
            box(c,16,BANNER_T,784,BANNER_B,0xf00b0f12);box(c,16,BANNER_T,22,BANNER_B,MAINT_AMBER);
            text(c,mb,34,BANNER_T+28,19,MAINT_AMBER,true);}}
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
        if(!stillOn||graphLayout!=null||gaugeLayout!=null)return 0;
        if(!symmetric)return media||cluster?0:3;   // 전체 조망 (drawDashboard)
        if(page==PAGE_RACE&&!media)return 1;
        if(page==PAGE_CLASSIC)return 2;   // 클래식 (ClusterRenderer layout 0)
        return 0;
    }
    private void drawStill(Canvas c,int width,int height,int which,boolean cluster,Telemetry model,long now,boolean media){
        float odd=samples[Telemetry.CLUTCH_ODD].valid?samples[Telemetry.CLUTCH_ODD].value:Float.NaN,even=samples[Telemetry.CLUTCH_EVEN].valid?samples[Telemetry.CLUTCH_EVEN].value:Float.NaN;
        int k=bodyKey*31+which;k=k*31+width;k=k*31+height;k=k*31+System.identityHashCode(Theme.current());k=k*31+Theme.modeAccent();
        k=k*31+(which==1?raceRenderer.stillKey(profile,!(Float.isNaN(odd)&&Float.isNaN(even))):which==2?clusterRenderer.stillKey(profile):overviewKey());
        if(k==0)k=1;
        if(stillBmp==null||k!=stillKey){
            stillBmp=canvasBitmap(stillBmp,width,height);Canvas b=new Canvas(stillBmp);b.scale(width/800f,height/480f);
            cellRect.set(0,0,800,480);b.drawBitmap(body,null,cellRect,null);
            layer(RaceRenderer.STILL);try{drawPage(b,cluster,model,now,media);}finally{layer(RaceRenderer.ALL);}
            stillKey=k;
        }
        // below the header only (2026-12-06): chrome() drew the header first, and the whole bitmap (its background) covered it
        c.save();c.clipRect(0,52,800,480);cellRect.set(0,0,800,480);c.drawBitmap(stillBmp,null,cellRect,null);c.restore();
        layer(RaceRenderer.LIVE);try{drawPage(c,cluster,model,now,media);}finally{layer(RaceRenderer.ALL);}
    }
    /** What 전체 조망's still layer depends on: each card's place, style and title, the profile, the face and colours. */
    private int overviewKey(){
        String[] names={"SPEED / km/h","ENGINE / rpm","EMS GEAR","ACCEL / %","BRAKE / bar"};
        int k=profile.trans.ordinal();k=k*31+System.identityHashCode(Typeface.DEFAULT);
        for(int slot=0;slot<overviewLayout.count();slot++){int i=overviewLayout.signalAt(slot);k=k*31+i;
            if(overviewLayout.grouped(i))continue;boolean head=overviewLayout.headline(i);k=k*31+overviewLayout.style(i)+(head?100:0);
            k=k*31+Float.floatToIntBits(overviewLayout.left(i)+3*overviewLayout.top(i)+7*overviewLayout.width(i)+11*overviewLayout.height(i));
            k=k*31+(head?names[slot]:UiText.t(Telemetry.LABELS[i])).hashCode()+Telemetry.UNITS[i].hashCode();}
        int[] cs={PANEL,LINE,BLUE,RED,MUTED};for(int x:cs)k=k*31+T(x);
        return k;
    }
    private boolean spP(){return stillLayer!=RaceRenderer.LIVE;}
    private boolean lpP(){return stillLayer!=RaceRenderer.STILL;}
    /** The pass under way (RaceRenderer.ALL / STILL / LIVE), for every renderer that keeps layers. */
    private int stillLayer;
    private void layer(int l){stillLayer=l;raceRenderer.layer=l;clusterRenderer.layer=l;}
    /** The page on show (no header): the body of draw(), and of the settings' still backdrop. */
    private void drawPage(Canvas c,boolean cluster,Telemetry model,long now,boolean media){
        if(graphLayout!=null)graphRenderer.draw(c,model,now,graphLayout);
        else if(gaugeLayout!=null)gaugeRenderer.draw(c,model,now,gaugeLayout);
        else if(symmetric&&page==PAGE_PERFORMANCE)performanceRenderer.draw(c,samples,lap,now,profile);
        else if(symmetric&&page==PAGE_SHOW)showRenderer.draw(c,samples,frameTime,profile);
        else if(symmetric&&page==PAGE_RACE)raceRenderer.draw(c,samples,cue,frameTime,stats,profile,media,music,artwork);
        else if(symmetric&&page==PAGE_RECORDS)raceRenderer.drawRecords(c,stats,frameTime);
        else if(symmetric&&page==PAGE_MANUAL){mtSport.shiftTarget=shiftTarget;mtSport.frame(c,samples,model,stats,profile,frameTime,null);}
        else if(symmetric&&page==PAGE_ECO)eco.frame(c,samples,model,stats,profile,frameTime,null);
        else if(symmetric&&page==PAGE_TACHO){tacho.shiftTarget=shiftTarget;tacho.frame(c,samples,model,stats,profile,frameTime,null);}
        else if(symmetric&&more(page)!=null){neon.shiftTarget=shiftTarget;train.shiftTarget=shiftTarget;more(page).frame(c,samples,model,stats,profile,frameTime,music);}
        else if(symmetric&&isCluster(page))clusterRenderer.draw(c,page-PAGE_CLASSIC,samples,frameTime,stats,profile,model,music);
        else if(symmetric&&ownView(page))ownViewCard(c,page);
        else if(mediaPage)drawCombined(c);else if(cluster)drawCluster(c);else drawDashboard(c);
        // Pages without their own shift light (performance, show, every cluster layout) get the race tab's cue from the same
        // shift target: the page edge blinks red (100 ms, as on the race tab).
        if(stillLayer!=RaceRenderer.STILL&&graphLayout==null&&gaugeLayout==null&&symmetric&&cue.shift&&(page==PAGE_PERFORMANCE||page==PAGE_SHOW||isCluster(page))
            &&(frameTime/100)%2==0){
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(4);paint.setColor(T(RED));c.drawRect(3-PixelCluster.extL*4,55,797+PixelCluster.extR*4,478+PixelCluster.extB*4,paint);   // the phone's widened 8비트 · 아케이드: its edge (else 0)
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
        k=k*31+width;k=k*31+height;k=k*31+screen(cluster);k=k*31+(editing?1:2);   // not settingsCat: a tab change redrew the whole page under it (car 12-07 theme tab 215 ms); the lit tab is drawn live (catCell)
        if(!editing){k=k*31+java.util.Arrays.hashCode(order);k=k*31+(int)(hidden^hidden>>>32);k=k*31+fav;k=k*31+UiText.t(ClusterPicker.NAMES[0]).hashCode();}
        for(String cat:SettingsLayout.CATS)k=k*31+UiText.t(cat).hashCode();
        if(k==0)k=1;   // 0: none made (draw() clears it while the settings are shut, so they open over the page as it is then)
        int hh=Math.max(1,Math.round(height*52/480f));
        if(backdrop==null||k!=backdropKey){
            backdrop=canvasBitmap(backdrop,width,Math.max(1,height-hh));Canvas b=new Canvas(backdrop);b.scale(width/800f,height/480f);b.translate(0,-52);
            cellRect.set(0,0,800,480);b.drawBitmap(body,null,cellRect,null);
            drawPage(b,cluster,model,now,media);
            if(editing)settingsColumn(b);else pickerGrid(b,screen(cluster));
            backdropKey=k;
        }
        cellRect.set(0,52,800,480);c.drawBitmap(backdrop,null,cellRect,null);
        if(editing&&settingsCat!=SettingsLayout.DONE&&SettingsLayout.shown(settingsCat))catCell(c,settingsCat,true);
    }
    // Page background and header strip, painted into two bitmaps and repainted only when they change. On Android 4.2's
    // GPU renderer each drawPath (every chamfered tab and its outline: ~50 a frame) is rasterised on the UI thread every
    // frame, and the gradient, 53 scan lines and header fill were redrawn too; a cached bitmap is one texture, uploaded
    // again only after a repaint. eraseColor first marks the pixels changed so the renderer re-uploads them.
    // ponytail: the keys are int hashes; a collision would keep the old strip until the next change.
    private Bitmap body,head;private int bodyKey,headKey;
    /** The dashboard went out of sight: the page and header bitmaps, the screen list's previews and every screen's kept
     *  bitmaps go (about 9 MB after a visit to 에코, RPM and 서킷), and come back as each is drawn again. UI thread. */
    public void trim(){stillBmp=ClusterKit.recycle(stillBmp);stillKey=0;sheetBmp=ClusterKit.recycle(sheetBmp);body=ClusterKit.recycle(body);backdrop=ClusterKit.recycle(backdrop);backdropKey=0;head=ClusterKit.recycle(head);ClusterKit.recycle(thumbs);eco.trim();tacho.trim();mtSport.trim();for(ClusterKit k:more)k.trim();clusterRenderer.trim();KeyPath.clear();}   // mtSport and the kept shapes too (upstream db3dc11)
    private static Bitmap canvasBitmap(Bitmap old,int w,int h){
        if(old!=null&&old.getWidth()==w&&old.getHeight()==h){old.eraseColor(0);return old;}
        return Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
    }
    private void chrome(Canvas c,int width,int height,boolean cluster,boolean page){
        int k=System.identityHashCode(Theme.current());k=k*31+T(BG);k=k*31+T(0xff111315);k=k*31+width;k=k*31+height;
        if(body==null||k!=bodyKey){
            body=canvasBitmap(body,width,height);Canvas b=new Canvas(body);b.scale(width/800f,height/480f);
            b.drawColor(T(BG));paint.setShader(background());b.drawRect(0,0,800,480,paint);paint.setShader(null);
            for(int y=56;y<480;y+=8)stroke(b,0,y,800,y,0x063f4948,1);
            bodyKey=k;
        }
        if(page){cellRect.set(0,0,800,480);c.drawBitmap(body,null,cellRect,null);}   // under the settings: in their backdrop
        paintHead(width,height,cluster);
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
        clock();float cell=HeaderClock.cell(clock12);if(headerLogo)HeaderTabs.logoLayout(cell,headerLogoN?HeaderTabs.LOGO_W:logoW());else HeaderTabs.clockCell(cell);   // the clock's form first: the strip gives way to its cell
        String chip=chipText(Tbt.current(frameTime));HeaderTabs.chip(chip==null?0:chipWx>0?WX_CHIP_W:chipW);   // the next turn at the strip's end: the tabs give way to it too
        int cur=screen(cluster),curTab=-1;int[] shownTabs=ClusterPicker.tabs(order,hidden,fav,cur);
        float[] tabW=new float[shownTabs.length];
        for(int i=0;i<shownTabs.length;i++){tabW[i]=tabWidth(UiText.t(ClusterPicker.NAMES[shownTabs[i]]));if(shownTabs[i]==cur)curTab=i;}
        header.setTabs(shownTabs,tabW,curTab);
        boolean gearOn=picker&&editing,listOn=picker&&!editing;String time=clockText+clockMark;
        int hh=Math.max(1,Math.round(height*52/480f));
        k=System.identityHashCode(Theme.current());k=k*31+T(BLUE);k=k*31+T(0xff233b46);k=k*31+T(MUTED);k=k*31+T(WHITE);k=k*31+T(RED);k=k*31+T(LINE);
        k=k*31+width;k=k*31+hh;k=k*31+(headerLogo?headerLogoN?2:1:0);k=k*31+(gearOn?1:0)+(listOn?2:0);k=k*31+time.hashCode();k=k*31+curTab;
        k=k*31+(header.moreLeft()?1:0)+(header.moreRight()?2:0);k=k*31+(chip==null?0:(chip.hashCode()+chipDeg+chipCam*7+chipWx*131+Float.floatToIntBits(chipW)*17)*31+1);   // an empty chip (arrived) is not "no chip"
        for(int i=0;i<header.count();i++){k=k*31+UiText.t(ClusterPicker.NAMES[header.screenAt(i)]).hashCode();
            k=k*31+Float.floatToIntBits(header.x(i));k=k*31+Float.floatToIntBits(header.width(i));}
        if(head==null||k!=headKey){
            head=canvasBitmap(head,width,hh);Canvas h=new Canvas(head);h.scale(width/800f,hh/52f);
            box(h,0,0,800,52,0xff090b0c);box(h,18,51,782,52,LINE);
            if(Theme.current().mStripe){box(h,0,0,267,3,0xff5bc2e7);box(h,267,0,533,3,0xff1c69d4);box(h,533,0,800,3,0xffe22718);}  // BMW M stripe (not in the remap table)
            if(headerLogo)drawLogo(h);
            drawClock(h);
            h.save();h.clipRect(header.visL(),0,header.visR(),52);   // the tabs stop short of an arrow's zone (owner 12-10: the ◀ sat on the current tab)
            for(int i=0;i<header.count();i++)button(h,UiText.t(ClusterPicker.NAMES[header.screenAt(i)]),header.x(i),HeaderTabs.TOP,header.width(i),HeaderTabs.H,i==curTab,BLUE);
            h.restore();
            if(header.moreLeft())arrow(h,HeaderTabs.LEFT+HeaderTabs.ARROW/2-1,-1);
            if(header.moreRight())arrow(h,HeaderTabs.RIGHT-HeaderTabs.ARROW/2+1,1);
            if(chip!=null)drawChip(h,chip);
            listButton(h,listOn);gearButton(h,gearOn);homeButton(h);
            headKey=k;headVersion++;
        }
    }
    /** Screen now showing (ClusterPicker index). */
    private int screen(boolean cluster){
        return graphLayout!=null?ClusterPicker.GRAPHS:gaugeLayout!=null?ClusterPicker.GAUGES:cluster?ClusterPicker.F1:symmetric?ClusterPicker.F1+page:ClusterPicker.OVERVIEW;
    }
    /** The list of every screen (HeaderTabs.LIST_L): nine squares; lit while the list is open. */
    private void listButton(Canvas c,boolean on){
        float x=HeaderTabs.LIST_L,cx=x+HeaderTabs.GEAR_W/2,cy=HeaderTabs.TOP+HeaderTabs.H/2;int ink=on?BLUE:MUTED;
        button(c,"",x,HeaderTabs.TOP,HeaderTabs.GEAR_W,HeaderTabs.H,on,BLUE);
        for(int i=0;i<9;i++){float l=cx-10+(i%3)*8,t=cy-11+(i/3)*8;box(c,l,t,l+5,t+5,ink);}
    }
    /** Home (HeaderTabs.HOME_L): the dashboard goes behind, as the 돌아가기 text button did. A house, not an arrow: it leaves
     *  for the stock screen, it does not step back inside the app. */
    private void homeButton(Canvas c){
        float x=HeaderTabs.HOME_L,cx=x+HeaderTabs.GEAR_W/2,cy=HeaderTabs.TOP+HeaderTabs.H/2;
        button(c,"",x,HeaderTabs.TOP,HeaderTabs.GEAR_W,HeaderTabs.H,false,BLUE);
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
        float x=HeaderTabs.GEAR_L,cx=x+HeaderTabs.GEAR_W/2,cy=HeaderTabs.TOP+HeaderTabs.H/2;int ink=on?BLUE:MUTED;
        button(c,"",x,HeaderTabs.TOP,HeaderTabs.GEAR_W,HeaderTabs.H,on,BLUE);
        for(int i=0;i<8;i++){double a=i*Math.PI/4;stroke(c,cx+(float)Math.cos(a)*6,cy+(float)Math.sin(a)*6,cx+(float)Math.cos(a)*11,cy+(float)Math.sin(a)*11,ink,4);}
        paint.setColor(T(ink));c.drawCircle(cx,cy,8,paint);
        paint.setColor(T(on?0xff233b46:0xff111415));c.drawCircle(cx,cy,3.5f,paint);
    }
    /** Screen list (the header's list button, or a long press on the strip): 6 x 6 tiles of every screen switched on
     *  over a dimmed body, the current one outlined, a star on the favourites; 정비, 내 차 and 네온 드라이브 on a row of
     *  their own (ClusterPicker.grid). The gear opens settings instead. */
    private void drawPicker(Canvas c,int cur){if(editing)drawSettings(c);}   // the screen list itself is in the still backdrop
    /** The screen list's cover and 6×6 tiles (into settingsBackdrop). */
    private void pickerGrid(Canvas c,int cur){
        box(c,0,52,800,480,0xe6040506);
        int[] list=ClusterPicker.grid(order,hidden);
        for(int i=0;i<list.length;i++){
            int s=list[i];if(s<0)continue;boolean off=false,own=ClusterPicker.own(s);
            float l=ClusterPicker.left(i),t=ClusterPicker.top(i),w=ClusterPicker.TILE_W,h=ClusterPicker.TILE_H;
            box(c,l,t,l+w,t+h,s==cur?0xff1c303b:own?OWN_TILE:0xff101315);
            if(ClusterPicker.starred(order,fav,s))star(c,l+w-12,t+12,6.5f,STAR);
            if(s==cur){box(c,l,t,l+w,t+3,BLUE);box(c,l,t+h-3,l+w,t+h,BLUE);box(c,l,t,l+3,t+h,BLUE);box(c,l+w-3,t,l+w,t+h,BLUE);}
            centered(c,UiText.t(ClusterPicker.NAMES[s]),l+w/2,t+29,19,off?MUTED:s==cur?BLUE:WHITE,true);
            centered(c,UiText.t(ClusterPicker.DESC[s]),l+w/2,t+49,11,MUTED,false);
        }
    }
    /** The settings' dark cover, their categories on the left and the line beside them (in the still backdrop). */
    private void settingsColumn(Canvas c){
        box(c,0,52,800,480,0xf2040506);
        for(int i=0;i<SettingsLayout.CATS.length;i++){if(!SettingsLayout.shown(i))continue;
            float l=SettingsLayout.CAT_L,t=SettingsLayout.catTop(i);boolean done=i==SettingsLayout.DONE;
            if(done){box(c,l,t,l+SettingsLayout.CAT_W,t+SettingsLayout.CAT_H,BLUE);   // 완료: filled, not a menu item
                centered(c,UiText.t(SettingsLayout.CATS[i]),l+SettingsLayout.CAT_W/2,t+SettingsLayout.CAT_H/2+7,18,DARK_INK,true);continue;}
            catCell(c,i,false);
        }
        box(c,SettingsLayout.PANE_L-8,SettingsLayout.TOP,SettingsLayout.PANE_L-7,SettingsLayout.BOTTOM,LINE);
    }
    /** One category on the left: lit (the open one, drawn over the backdrop each frame) or plain (in the backdrop). */
    private void catCell(Canvas c,int i,boolean on){
        float l=SettingsLayout.CAT_L,t=SettingsLayout.catTop(i);
        box(c,l,t,l+SettingsLayout.CAT_W,t+SettingsLayout.CAT_H,on?0xff1c303b:0xff101315);
        if(on)box(c,l,t,l+4,t+SettingsLayout.CAT_H,BLUE);
        text(c,UiText.t(SettingsLayout.CATS[i]),l+16,t+SettingsLayout.CAT_H/2+7,18,on?BLUE:WHITE,true);
    }
    /** Settings (the gear): categories on the left (settingsColumn), the open category's choices on the right, the chosen ones outlined. */
    private void drawSettings(Canvas c){
        if(settingsCat==SettingsLayout.SCREENS&&pickSlot<0){drawScreenList(c);return;}
        if(settingsCat==SettingsLayout.FLOAT&&pickSlot<0){drawFloatPane(c);return;}
        if(settingsCat==SettingsLayout.FONT&&pickSlot<0){drawFontPane(c);return;}
        int cat=SettingsLayout.spick>=0?SettingsLayout.SPICK:pickSlot>=0?SettingsLayout.PICK:settingsCat==SettingsLayout.DIAG&&devOpen?SettingsLayout.DEV:settingsCat;float w=SettingsLayout.itemW(cat),h=SettingsLayout.itemH(cat);
        if(cat==SettingsLayout.SPICK)text(c,UiText.t(SPICK_TITLES[Math.min(SPICK_TITLES.length-1,SettingsLayout.spick)]),SettingsLayout.PANE_L,SettingsLayout.TOP+20,16,BLUE,true);
        else if(pickSlot>=0)text(c,ClusterPicker.MODE_NAMES[pickSlot]+" "+UiText.t("모드 화면"),SettingsLayout.PANE_L,SettingsLayout.TOP+20,16,BLUE,true);
        boolean paneScroll=SettingsLayout.rowScroll(cat);float paneSc=paneScroll?settingsScroll:0;   // the 사운드 pane scrolls: its rows overflow the pane
        if(cat==SettingsLayout.THEME)drawThemeBar(c);
        if(paneScroll){c.save();c.clipRect(SettingsLayout.PANE_L-6,SettingsLayout.TOP,800,SettingsLayout.BOTTOM);}
        for(int p=0;p<SettingsLayout.count(cat);p++){   // p: the place, i: the row (엔진 사운드 maps them, SettingsLayout.row)
            int i=SettingsLayout.row(cat,p);float l=SettingsLayout.left(cat,p),t=SettingsLayout.top(cat,p)-paneSc;
            if(paneScroll&&(t+h<SettingsLayout.TOP||t>SettingsLayout.BOTTOM))continue;   // scrolled out of view
            String name,sub=null,value=null;boolean sel=false,dim=false,danger=false,info=false,noSw=false;int swatch=0,swatchBg=0xff000000,sw=-1,segSel=0;String[] seg=null;   // sw: a switch (0 끔, 1 켬); seg: short choices side by side   // danger: a wipe (red name); info: not a button (the 진단 status line)
            switch(cat){
                case SettingsLayout.SCREENS:dim=(hidden&(1L<<i))!=0;name=ClusterPicker.NAMES[i];sub=dim?"미사용":"사용";break;
                case SettingsLayout.THEME:{Theme th=Theme.of(Theme.IDS[i]);sel=th==(Theme.modeThemeOn?Theme.tab(themeTab):Theme.chosen());name=SettingsLayout.THEME_NAMES[i];swatch=th.accent;   // no code line (RD, WN): the name and the swatch
                    swatchBg=th.map(0xff101315);break;}
                case SettingsLayout.PAINT:
                    if(i==CarPaint.IDS.length){name="8비트 화면 하늘";sub="자동: 와이퍼·외기온·낮 전조등";value=Weather.skyLabel();break;}
                    if(i>CarPaint.IDS.length){boolean wd=i==SettingsLayout.PAINT_WIDE_PLATE;name=wd?"넓은 번호판 (3D)":"좁은 번호판 (도트 차)";   // the text is the owner's: not translated
                        value=PlatePixels.shown(wd?PlatePixels.wide:PlatePixels.narrow);break;}
                    {int pi=SettingsLayout.PAINT_ORDER[i];sel=pi==CarPaint.index();name=CarPaint.LABELS[pi];swatch=CarPaint.color(pi);}break;
                case SettingsLayout.MODE:   // 화면 옵션: the modes, then the music screen
                    if(i==SettingsLayout.MODE_LYR_COLOR){name="음악 화면 색";sub="재생 바 · 키 · 패널";seg=SettingsLayout.LYR_COLORS;segSel=AlbumColor.on?0:1;}
                    else if(i==SettingsLayout.MODE_WEATHER){sel=Wx.headerOn;name="상단 바 날씨";sub="기온 · 날씨 그림";value=sel?"켬":"끔";}
                    else if(i==SettingsLayout.MODE_ICE){sel=Wx.iceOn;name="결빙 경고";sub="노면 결빙 위험 띠";value=sel?"켬":"끔";}
                    else if(i<SettingsLayout.MODE_FIRST){sel=i==0?modeColor:modeScreen;name=i==0?"모드 색":"모드 화면";
                        sub=i==0?"ECO 초록 · SPORT 주황":"모드 바꾸면 아래 화면으로";value=sel?"켬":"끔";}
                    else{int k=SettingsLayout.modeSlot(i);name=ClusterPicker.MODE_NAMES[k];dim=!modeScreen;value=UiText.t(screenName(modeTargets[k]))+"  ›";}
                    break;
                case SettingsLayout.SPICK:{int t2=SettingsLayout.spick,n2=SettingsLayout.spickCount(t2);   // the sound sheet: its sounds, then 완료
                    if(i==n2){name="완료";info=false;sel=true;break;}
                    int cur=t2==SettingsLayout.SPK_BEEP?beepSound:t2==SettingsLayout.SPK_CHIME?SpeedChime.sound:t2==SettingsLayout.SPK_ENGINE?soundEngine:downSounds[t2-SettingsLayout.SPK_DOWN1]+1;
                    name=t2==SettingsLayout.SPK_CHIME?SpeedChime.NAMES[i]:t2==SettingsLayout.SPK_ENGINE?SettingsLayout.SOUND_ENGINES[i]:t2==SettingsLayout.SPK_BEEP?SettingsLayout.BEEP_SOUNDS[i]:i==0?"끔":SettingsLayout.BEEP_SOUNDS[i-1];
                    sel=i==cur;break;}
                case SettingsLayout.PICK:{int s=ClusterPicker.nth(i);sel=modeTargets[pickSlot]==s;name=screenName(s);
                    if(s>=0&&(hidden&(1L<<s))!=0){dim=true;sub="미사용";}break;}
                case SettingsLayout.RPM:   // the numbers; the shift beep rows are in 알림음 since 12-10
                    if(i==SettingsLayout.RPM_COLD){sel=ColdRpm.on;name="냉간 한계";sub="엔진 찰 때 RPM 게이지 선 · 80 °C까지";value=sel?"켬":"끔";break;}
                    if(i==SettingsLayout.RPM_COLD_RPM){name="냉간 RPM";dim=!ColdRpm.on;sub="60 °C 아래 한계";break;}
                    if(i==SettingsLayout.RPM_POWER){sel=RaceRenderer.powerLine;name="레이스 파워 밴드";sub="레이스 화면 맨 아래 줄";value=sel?"켬":"끔";break;}
                    if(i==SettingsLayout.RPM_DYNO_MASS){name="차량 무게";sub="휠 다이노 · 사람·짐 포함";break;}
                    if(i==SettingsLayout.RPM_DYNO_K){name="다이노 보정";sub="휠 다이노 · 실제 다이노에 맞추기";break;}
                    if(i==SettingsLayout.RPM_BARS){sel=PowerBand.onBars;name="RPM 바 토크 음영";sub="rpm별 토크로 진하기 · 학습 30 %부터";
                        sw=sel?1:0;value=UiText.t("학습")+" "+PowerCurve.shared().shade(profile.redline).pct+" %";break;}
                    name=i==SettingsLayout.RPM_SHIFT?"변속 목표":"레드라인";
                    sub=i==SettingsLayout.RPM_SHIFT?"레이스 SHIFT ▲ · F1 LED":"SHIFT 경고 · 빨간 구간";break;
                case SettingsLayout.SOUND:{
                    if(!SettingsLayout.ENGINE_SOUND){name="엔진 사운드";dim=true;value="사용 안 함";}
                    else if(i==SettingsLayout.SOUND_ON){name="엔진 사운드";sub="항상 = 플로팅 창에서도";seg=SettingsLayout.TRI;segSel=!soundOn?0:SettingsLayout.floatSound?2:1;}
                    else if(i==SettingsLayout.SOUND_ADV){name="고급";sub="지연 보정 · 반응 속도 · 터보 · 시험 줄";value=SettingsLayout.soundAdv?"▲":"▼";}
                    else if(i==SettingsLayout.SOUND_ROUTE){name="출력 경로";dim=!soundOn;sub="차에서는 알림 채널만 소리 남";value=SettingsLayout.SOUND_ROUTES[soundRoute];}
                    else if(i==SettingsLayout.SOUND_ENGINE){name="엔진";dim=!soundOn;value=UiText.t(SettingsLayout.SOUND_ENGINES[soundEngine])+"  ›";}
                    else if(i==SettingsLayout.SOUND_EXHAUST){name="배기";dim=!soundOn;value=SettingsLayout.SOUND_EXHAUSTS[soundExhaust];}
                    else if(i==SettingsLayout.SOUND_FAST){sel=EngineSound.fast;name="소리 반응 속도";dim=!soundOn;sub="소리 끊기면 보통으로";value=EngineSound.fast?"빠름":"보통";}
                    else if(i==SettingsLayout.SOUND_YIELD){int m=EngineSound.yieldMode;sel=m>0;name="안내·통화 양보";dim=!soundOn;
                        sub="내비 안내 · 음성인식 때 · 통화는 늘 멈춤";value=SettingsLayout.SOUND_YIELDS[m];}
                    else if(i==SettingsLayout.SOUND_BOOST){int b=EngineSound.boostLevel;sel=b>0;name="속도 따라 키우기";dim=!soundOn;
                        sub="40~110 km/h · 바람·노면 소음만큼";value=SettingsLayout.SOUND_BOOSTS[b];}
                    else if(i==SettingsLayout.SOUND_REV){boolean on=RevPreview.held;sel=on;name="REV 미리 듣기 (시험)";dim=!soundOn;
                        sub="정차 중 누르는 동안 가속";value=on?"REV":"누르고 있기";}
                    else{name=SOUND_ROW_NAMES[i-SettingsLayout.SOUND_VOLUME];sub=SOUND_ROW_SUBS[i-SettingsLayout.SOUND_VOLUME];
                        boolean noTurbo=(i==SettingsLayout.SOUND_TURBO||i==SettingsLayout.SOUND_BOV)&&!SettingsLayout.SOUND_HAS_TURBO[soundEngine];
                        dim=!soundOn||noTurbo;}
                    break;}
                case SettingsLayout.FX:   // 알림음: the shift beep and the downshift sounds (from RPM, 12-10), then the chime and the effects
                    if(i==SettingsLayout.FX_BEEP){name="변속 알림음";sub="변속 목표에서 · 항상 = 플로팅에서도";seg=SettingsLayout.TRI;segSel=!beepOn?0:SettingsLayout.floatBeep?2:1;}
                    else if(i==SettingsLayout.FX_BEEP_SOUND){name="알림음 종류";dim=!beepOn;value=UiText.t(SettingsLayout.BEEP_SOUNDS[beepSound])+"  ›";}
                    else if(i==SettingsLayout.FX_BEEP_VOL){name="변속 알림음 음량";dim=!beepOn&&downSounds[0]<0&&downSounds[1]<0&&downSounds[2]<0;sub="변속 알림음 · 맞춤 소리";}
                    else if(i==SettingsLayout.FX_DOWN_SCOPE){name="맞춤 소리 화면";sub="다운시프트 맞춤 소리 나는 화면";value=SettingsLayout.DOWN_SCOPES[downScope];}
                    else if(i>=SettingsLayout.FX_DOWN1&&i<SettingsLayout.FX_DOWN1+3){int k=i-SettingsLayout.FX_DOWN1,d=downSounds[k];
                        name=k==0?"1단 아래 맞춤 소리":k==1?"2단 아래 맞춤 소리":"3단 아래 맞춤 소리";sub="블립이 목표 RPM에 맞을 때";
                        dim=d<0;value=UiText.t(d<0?"끔":SettingsLayout.BEEP_SOUNDS[d])+"  ›";}
                    else if(i==SettingsLayout.FX_CLICK){sel=CassetteCluster.clickSound;name="카세트 찰칵 소리";sub="카세트 화면 건반";value=CassetteCluster.clickSound?"켬":"끔";}
                    else if(i==SettingsLayout.FX_COIN){sel=EcoCluster.coinSound;name="에코 동전 소리";sub="에코 화면 동전";value=EcoCluster.coinSound?"켬":"끔";}
                    else if(i==SettingsLayout.FX_CHIME){int k=SpeedChime.kmh;sel=k>0;name="차임 속도";sub="넘는 동안 반복";}   // short: the value and − / + sit at the right
                    else if(i==SettingsLayout.FX_VOL){name="효과음 음량";sub="동전 · 카세트 · 차임";}
                    else{name="차임 소리";dim=SpeedChime.kmh<=0;value=UiText.t(SpeedChime.NAMES[SpeedChime.sound])+"  ›";}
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
                    else if(i==SettingsLayout.INFO){name="앱 버전 · 업데이트 내역";sub="최근 5개 버전";value=appVersion;}   // 정보
                    else{sel=headerLogo;name="상단 바 로고";sub="켜면 시계는 오른쪽으로";value=!headerLogo?"끔":headerLogoN?"N":"i30 PD";}
                    break;
                case SettingsLayout.NAVI:{NaviView n=navi;boolean patched=n.state==2||n.state==3||n.state==5;   // NaviPatchStatus: 2 PATCHED, 3 OUTDATED, 5 FACTORY_CHANGED
                    if(i==SettingsLayout.NAVI_TBT){sel=tbtBand;name="상단 바 안내";sub="회전 · 차선 · 제한속도 · 카메라";value=sel?"켬":"끔";}   // from 화면 옵션 (12-10)
                    else if(i==SettingsLayout.NAVI_STATE){name="내비 패치";
                        value=n.busy?Math.max(0,Math.min(100,n.percent))+" %":SettingsLayout.NAVI_PATCH_STATES[Math.max(0,Math.min(SettingsLayout.NAVI_PATCH_STATES.length-1,n.state))];
                        sel=n.state==2&&!n.busy;
                        sub=n.busy||n.error?UiText.t(n.step)+(n.detail.length()>0?" · "+naviDetail(n.detail):""):n.state==2?"내비 패치 적용 중 · 내비·시스템 업데이트 전 [원래대로]":n.state==3?(n.version>0&&n.latest>0?"v"+n.version+" → v"+n.latest+" · ":"")+UiText.t("알림 그대로 동작 · 업데이트로 새 기능"):n.state==5?"다른 순정 파일로 만든 패치 · 다시 설치 필요":n.state==4?"순정이 아닌 내비 업데이트가 깔려 있음":n.state==0?"이 내비에는 쓸 수 없음":"원래대로 되돌림".equals(n.step)?"순정 내비로 되돌림 · 내비 데이터 그대로":"알림(OSD)용 순정 내비 앱 수정 · 안내 카드는 패치 없이 동작";}
                    else if(i==SettingsLayout.NAVI_INSTALL){name=n.state==3?"패치 업데이트":patched?"다시 설치":"패치 설치";dim=n.busy||n.driving||n.state==0;
                        sub=n.driving?"주행 중에는 설치할 수 없음 · 정차 후":"내비 데이터 백업 후 1~2분 · 내비가 잠시 다시 시작됨";}
                    else if(i==SettingsLayout.NAVI_REMOVE){name="원래대로";dim=n.busy||!patched;sub="순정 내비·시스템 업데이트 전 먼저 · 패치만 지움 · 데이터 그대로";}
                    else if(i==SettingsLayout.NAVI_OSD){sel=n.osd;name="알림 (OSD)";value=n.osd?"켬":"끔";
                        sub="내비 알림을 계기판 모양으로 · 패치 필요";}
                    else if(i==SettingsLayout.NAVI_HUD){sel=n.hud;name="안내 카드";value=n.hud?"켬":"끔";
                        sub="내 차 3D · 네온 드라이브 화면에";}
                    else if(i==SettingsLayout.NAVI_MINI){sel=n.mini&&n.hud;dim=!n.hud;name="앞길 지도";value=n.mini?"켬":"끔";sub="안내 카드에 앞길 모양 · 패치 필요";}
                    else if(i==SettingsLayout.NAVI_SAFETY){sel=n.safety&&n.hud;dim=!n.hud;name="제한속도 · 카메라";value=n.safety?"켬":"끔";sub="안내 카드에 · 패치 필요";}
                    else{name="투명도";sub="알림 · 안내 카드";seg=SettingsLayout.NAVI_ALPHA_NAMES;segSel=Math.max(0,Math.min(SettingsLayout.NAVI_ALPHA_NAMES.length-1,n.alpha));}
                    break;}
                case SettingsLayout.DEV:   // 진단 → 개발자 항목
                    if(i==SettingsLayout.DEV_BACK){name="◀ 진단";}
                    else if(i==SettingsLayout.DEV_USB){boolean on=usbStatus.equals(UiText.t("설정: ON"));sel=on;name="USB 디버깅";value=on?"켬":"끔";
                        sub=on||usbStatus.equals(UiText.t("설정: OFF"))||usbStatus.isEmpty()?UiText.t("켜면 USB 카플레이 동글 안 됨"):usbStatus;}   // the state is the value; the line says why it is off, or that it is unknown
                    else if(i==SettingsLayout.DEV_USB_BOOT){sel=usbAtBoot;name="시동 때 USB 디버깅 켜기";value=usbAtBoot?"켬":"끔";sub="시동마다 켬 · USB 카플레이 동글 안 됨";}
                    else if(i==SettingsLayout.DEV_CLEAR){name="시험 기록 지우기";sub="시험 로그만 · 설정·기록은 그대로";danger=true;}
                    else{name="출력·토크 곡선·기록 지우기";sub="배운 곡선 · 최고 기록 · 다시 달리면 채워짐";danger=true;}   // DEV_POWER
                    break;
                default:if(i==SettingsLayout.DIAG_HUB){name="내 앱";sub="앱 실행 · 내비 설정 바로가기";value="열기  ›";}
                    else if(i==SettingsLayout.DIAG_PHONE){sel=btOutName!=null;noSw=true;name="폰 연결";value=btOutName==null?"끔":btOutName;
                        sub=btOutName==null?"i30 보조화면":btOutState;}
                    else if(i==SettingsLayout.DIAG_BACKUP){name="설정 백업 (USB)";sub="내보내기 · 가져오기 · FAT32 USB";value="열기  ›";}
                    else if(i==SettingsLayout.DIAG_DEV){name="개발자 항목";sub="USB 디버깅 · 시험 기록 · 곡선 지우기";value="  ›";}
                    else if(i==SettingsLayout.DIAG_STATUS){   // what a "no values" report needs, on one row (not a button): app, detected car, CAN, OBD, the head unit's build
                        boolean can=samples[0].valid||samples[7].valid,obd=samples[Telemetry.FUEL_LEVEL].valid||samples[Telemetry.ABS_LOAD].valid||samples[Telemetry.CAT_TEMP].valid;
                        name=appVersion+" · "+UiText.t(profile.fuel==VehicleProfile.Fuel.DIESEL?"디젤":"가솔린")+" · "+UiText.t(profile.trans==VehicleProfile.Trans.MT?"수동 6단":"DCT");
                        sub=UiText.t(can?"CAN 수신 중":"CAN 수신 없음")+" · "+UiText.t(obd?"OBD 응답 있음":"OBD 응답 없음")+" · "+UiText.t("내비 빌드")+" "+android.os.Build.VERSION.INCREMENTAL;dim=!can;info=true;}
                    else{name="고장코드 읽기";sub="엔진·변속기·제동·조향·에어백·바디 (읽기만)";value="열기  ›";}   // DIAG_DTC
            }
            if(sw<0&&!noSw&&("켬".equals(value)||"끔".equals(value))){sw="켬".equals(value)?1:0;value=null;}   // 켬 / 끔: a switch (12-10)
            if(sw>=0||seg!=null)sel=false;   // the frame is for a chosen tile, the state is the switch or the segment
            boolean done=cat==SettingsLayout.SPICK&&i==SettingsLayout.spickCount(SettingsLayout.spick);
            if(info){box(c,l,t,l+w,t+1,LINE);box(c,l,t+h-1,l+w,t+h,LINE);}   // a line, not a button: framed, no fill
            else box(c,l,t,l+w,t+h,sel?0xff1c303b:dim?0xff08090a:0xff101315);
            if(done)box(c,l,t,l+w,t+h,BLUE);
            else if(sel&&!info){box(c,l,t,l+w,t+3,BLUE);box(c,l,t+h-3,l+w,t+h,BLUE);box(c,l,t,l+3,t+h,BLUE);box(c,l+w-3,t,l+w,t+h,BLUE);}
            float tx=l+(cat==SettingsLayout.PICK||cat==SettingsLayout.SPICK?11:16),ns=cat==SettingsLayout.PICK||cat==SettingsLayout.SPICK?16:18;   // PICK: five across (네온 드라이브 fits)
            if(swatch!=0){float s=30,sy=t+(h-s)/2;   // the real colours, not remapped by the current theme
                paint.setColor(0xff303638);c.drawRect(l+14,sy,l+14+s,sy+s,paint);paint.setColor(swatchBg);c.drawRect(l+15,sy+1,l+13+s,sy+s-1,paint);
                paint.setColor(swatch);c.drawRect(l+19,sy+5,l+9+s,sy+s-5,paint);tx=l+56;}
            int ink=done?DARK_INK:dim?MUTED:sel?BLUE:danger?RED:WHITE;
            boolean step=SettingsLayout.stepRow(cat,i);   // value, then − and +
            if(done)centered(c,UiText.t(name),l+w/2,t+h/2+7,ns,ink,true);
            else if(cat==SettingsLayout.SPICK){String n=UiText.t(name);paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(ns);float m=NumText.width(n,paint);   // a long engine name shrinks to its tile
                text(c,n,tx,t+h/2+6,m>w-20?ns*(w-20)/m:ns,ink,true);}
            else if(sub==null)text(c,UiText.t(name),tx,t+h/2+7,ns,ink,true);
            else{text(c,UiText.t(name),tx,t+h/2-3,ns,ink,true);
                if(step)fitted(c,UiText.t(sub),tx,t+h/2+17,13,SettingsLayout.defL()-tx-8,MUTED);   // clear of the [기본값] chip
                else if(seg!=null)fitted(c,UiText.t(sub),tx,t+h/2+17,13,SettingsLayout.segL(seg.length,0)-tx-8,MUTED);   // clear of the choices
                else text(c,UiText.t(sub),tx,t+h/2+17,13,cat==SettingsLayout.SCREENS&&!dim?BLUE:MUTED,cat==SettingsLayout.SCREENS);}
            if(step){
                float by=t+(h-SettingsLayout.STEP_H)/2;String v=cat==SettingsLayout.FX&&i!=SettingsLayout.FX_BEEP_VOL?(i==SettingsLayout.FX_CHIME?(SpeedChime.kmh>0?SpeedChime.kmh+" km/h":UiText.t("끔")):SettingsLayout.fxVol+" %"):cat==SettingsLayout.SOUND?soundValue(i):i==SettingsLayout.FX_BEEP_VOL&&cat==SettingsLayout.FX?beepVol+" %":i==SettingsLayout.RPM_COLD_RPM?ColdRpm.rpm+" rpm":i==SettingsLayout.RPM_DYNO_MASS?String.format(java.util.Locale.US,"%,d kg",VirtualDyno.massKg):i==SettingsLayout.RPM_DYNO_K?VirtualDyno.kPct+" %":(i==SettingsLayout.RPM_SHIFT?shiftTarget:(int)profile.redline)+" rpm";
                paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(18);text(c,v,SettingsLayout.stepMinusL()-14-NumText.width(v,paint),t+h/2+7,18,dim?MUTED:BLUE,true);   // a dimmed row (sound off, no turbo) greys its value and buttons too
                stepButton(c,"−",SettingsLayout.stepMinusL(),by,dim);stepButton(c,"+",SettingsLayout.stepPlusL(),by,dim);
                boolean chime=cat==SettingsLayout.FX&&i==SettingsLayout.FX_CHIME;
                if(!dim&&stepChanged(cat,i)){defBox[0]=SettingsLayout.defL();defBox[1]=t+(h-SettingsLayout.DEF_H)/2;defBox[2]=defBox[0]+SettingsLayout.DEF_W;defBox[3]=defBox[1]+SettingsLayout.DEF_H;
                    chip(c,defBox,UiText.t(chime?"끔":"기본값"),null,false,false);}   // only while it differs: the chime's turns it off
            }
            if(cat==SettingsLayout.LANG&&i==SettingsLayout.INFO){   // 앱 정보 · 라이선스: its own button, the version just before it
                float bl=SettingsLayout.infoBtnL();button(c,UiText.t("앱 정보 · 라이선스"),bl,t+5,SettingsLayout.INFO_BTN_W,h-10,false,BLUE);
                paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(ns);float room=bl-14-(tx+paint.measureText(UiText.t(name))+16),vw=NumText.width(value,paint),vs=vw>room?Math.max(11,ns*room/vw):ns;   // a long test name (English 이름) shrinks, never under the name
                paint.setTextSize(vs);text(c,value,bl-14-NumText.width(value,paint),t+h/2+7,vs,MUTED,true);value=null;}
            if(seg!=null)drawSeg(c,seg,segSel,t+h/2,dim);
            float vr=l+w-20;if(sw>=0){drawSwitch(c,vr,t+h/2,sw==1,dim);vr-=SettingsLayout.SW_W+14;}   // a value beside a switch (RPM 바 토크 음영's 학습 %) sits left of it
            if(value!=null){paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(18);String v=UiText.t(value);text(c,v,vr-NumText.width(v,paint),t+h/2+7,18,sel||(cat==SettingsLayout.MODE&&i>=SettingsLayout.MODE_FIRST||cat==SettingsLayout.SOUND||cat==SettingsLayout.FX||cat==SettingsLayout.RPM)&&!dim?BLUE:MUTED,true);}
        }
        if(cat==SettingsLayout.NAVI&&navi.busy){   // the install as a bar along the state row's foot (in the pane's scroll)
            float l=SettingsLayout.left(cat,SettingsLayout.NAVI_STATE),t=SettingsLayout.top(cat,SettingsLayout.NAVI_STATE)-paneSc+h-7,r=l+w,k=Math.max(0,Math.min(100,navi.percent))/100f;
            box(c,l+16,t,r-16,t+4,0xff20292d);box(c,l+16,t,l+16+(r-l-32)*k,t+4,BLUE);}
        if(cat==SettingsLayout.NAVI){   // what the patch is, and the warning, under the rows (SettingsLayout.NAVI_NOTE_H), scrolling with them
            float y=SettingsLayout.top(cat,SettingsLayout.count(cat)-1)-paneSc+SettingsLayout.itemH(cat)+18,wd=SettingsLayout.PANE_R-SettingsLayout.PANE_L-12;
            fitted(c,UiText.t("내비 패치 = 순정 내비 앱을 이 차에서 고쳐 업데이트로 설치 · /system 원본은 그대로"),SettingsLayout.PANE_L+6,y,12,wd,MUTED);
            fitted(c,UiText.t("순정에 없는 수정 · 문제 생길 수 있음, 책임은 본인 · 내비·시스템 업데이트 전 [원래대로]"),SettingsLayout.PANE_L+6,y+17,12,wd,MUTED);}
        if(paneScroll){c.restore();drawScrollHint(c,settingsScroll,SettingsLayout.maxPaneScroll(cat));}
        if(cat==SettingsLayout.DIAG){   // who made it, under the rows: an APK passed on alone carries no README or LICENSE
            float y=SettingsLayout.top(cat,SettingsLayout.count(cat)-1)+SettingsLayout.itemH(cat)+20;
            fitted(c,UiText.t("i30 PD 포팅")+" · sung9155 · github.com/sung9155/i30-pd-dashboard   "+UiText.t("원작")+" · reikop/veloster-n-dashboard",SettingsLayout.PANE_L+6,y,11,SettingsLayout.PANE_R-SettingsLayout.PANE_L-12,MUTED);}
    }
    /** 설정 → 내비 (VehicleDash fills it from NaviPatchStatus / NaviPatchService and its own switches): the patch state
     *  (NaviPatchStatus order), the install in progress (step: a UiText key, detail: the failure), driving (설치 blocked),
     *  the OSD / HUD switches and the opacity index (SettingsLayout.NAVI_ALPHAS). */
    /** NaviPatchService's detail, each ' · ' piece translated (paths and sizes pass through), cut to fit the row (Latin is narrower). */
    static String naviDetail(String d){StringBuilder b=new StringBuilder();for(String p:d.split(" · ")){if(b.length()>0)b.append(" · ");b.append(UiText.t(p));}
        int max="en".equals(UiText.language())?62:44;return b.length()>max?b.substring(0,max-1)+"…":b.toString();}
    public static final class NaviView{public int state=1,percent=-1,alpha,version,latest;public String step="",detail="";public boolean busy,error,driving,osd,hud,mini=true,safety=true;}
    public NaviView navi=new NaviView();
    /** 진단 → 개발자 항목 open (VehicleDash). */
    public boolean devOpen;
    /** 진단 → USB 디버깅: the port's state (UsbDebugControl.status, read by VehicleDash when the pane opens and after a
     *  switch) and the start-up option (BootReceiver turns debugging on after a boot when it is set). */
    public String usbStatus="";public boolean usbAtBoot;
    /** 진단 → 폰 연결: the chosen phone's name (null = 끔) and 연결됨 / 재시도 중 (VehicleDash.usbRefresh). */
    public String btOutName,btOutState="";
    // --- 글꼴 pane (VehicleDash fills FontView from FontManager; drawn here only) ---
    /** The rows (names and details already in the display language), each row's own regular typeface when loaded, the set
     *  row (current), the picked row and its regular / bold for the preview, the first row shown, and the state lines. */
    public static final class FontView{
        public String[] names={},details={};public boolean[] usable={};public Typeface[] faces={};public int current=-1,pick=-1,top;
        public Typeface regular,bold;public boolean scanned,busy,loading,pending,root;public long free=-1;public String currentName="",refusal;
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
        panel(c,b[0],b[1],b[2]-b[0],b[3]-b[1],on?0xff233b46:dim?0xff0a0c0d:0xff111415,on?BLUE:LINE);   // dim: not available now
        if(on){box(c,b[0]+9,b[3]-3,b[2]-9,b[3]-1,BLUE);}
        float cx=(b[0]+b[2])/2,cy=(b[1]+b[3])/2;int ink=dim?0xff566068:on?WHITE:0xffc8d3d8;
        float room=b[2]-b[0]-12;paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(14);float ls=Math.min(14,14*room/Math.max(1,paint.measureText(label)));
        if(sub==null)centered(c,label,cx,cy+5,ls,ink,true);
        else{centered(c,label,cx,cy-1,ls,ink,true);paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(11);centered(c,sub,cx,cy+14,Math.min(11,11*room/Math.max(1,paint.measureText(sub))),on?BLUE:MUTED,false);}
    }
    private String floatValue(int sig){
        if(FloatPanel.quad(sig))return samples==null?"—":FloatPanel.inline(samples,sig);
        if(FloatPanel.calc(sig)||FloatPanel.train(sig)){float v=FloatPanel.value(samples,sig);return Float.isNaN(v)?"—":FloatPanel.valText(samples,sig,v)+" "+FloatPanel.unit(sig);}   // 계산 값: the trip, the last corner / 0-100
        if(sig==FloatPanel.WX)return Wx.temp.isEmpty()?"—":UiText.t(Wx.name)+" "+Wx.temp;
        if(samples==null||sig<0||sig>=samples.length||samples[sig]==null||!samples[sig].valid)return "—";
        String u=Telemetry.UNITS[sig];return Tiles.text(sig,samples[sig].value)+(u==null||u.isEmpty()?"":" "+u);
    }
    private void drawFloatPane(Canvas c){
        if(frameTime-floatPaneAt>1500||frameTime<floatPaneAt)FloatPanel.dayNightReset();floatPaneAt=frameTime;FloatPanel.dayNight(samples,frameTime);   // FloatService is stopped here: judge the side in use ourselves (frameTime = elapsedRealtime); the pane redraws at 1 Hz, a longer gap = it just opened
        boolean off=FloatPanel.shape==FloatPanel.OFF;int shape=off?FloatPanel.lastShape:FloatPanel.shape,n=FloatPanel.count,size=FloatPanel.size;
        float w=FloatPanel.width(shape,n,size),h=FloatPanel.height(shape,n,size);float[][] cells=FloatPanel.cellRects(shape,n,size);
        box(c,SettingsLayout.PANE_L-6,SettingsLayout.TOP,800,480,0xff040506);   // opaque: the dashboard behind must not show between the buttons
        // the preview well: the window as it will look (real size when it fits), the chosen cell outlined
        box(c,SettingsLayout.FW_L,SettingsLayout.FW_T,SettingsLayout.FW_R,SettingsLayout.FW_B,0xff0b0f12);
        stroke(c,SettingsLayout.FW_L,SettingsLayout.FW_T,SettingsLayout.FW_R,SettingsLayout.FW_T,LINE,1);stroke(c,SettingsLayout.FW_L,SettingsLayout.FW_B,SettingsLayout.FW_R,SettingsLayout.FW_B,LINE,1);
        stroke(c,SettingsLayout.FW_L,SettingsLayout.FW_T,SettingsLayout.FW_L,SettingsLayout.FW_B,LINE,1);stroke(c,SettingsLayout.FW_R,SettingsLayout.FW_T,SettingsLayout.FW_R,SettingsLayout.FW_B,LINE,1);
        float k=SettingsLayout.floatPreviewScale(w,h),px=SettingsLayout.floatPreviewX(w,h),py=SettingsLayout.floatPreviewY(w,h);
        if(samples!=null){c.save();c.translate(px,py);c.scale(k,k);FloatPanel.drawStill(c,shape,n,size,FloatPanel.example(),profile,frameTime);c.restore();}
        int sel=Math.min(floatSel,cells.length-1);float[] cr=cells[sel];float sx=px+cr[0]*k,sy=py+cr[1]*k,cw=cr[2]-cr[0],ch=cr[3]-cr[1];
        if(off){box(c,px,py,px+w*k,py+h*k,0xb0040506);centered(c,UiText.t("꺼져 있음"),px+w*k/2,py+h*k/2+6,16,MUTED,true);}
        else{paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2);paint.setColor(T(BLUE));
            if(FloatPanel.round())c.drawCircle(sx+cw*k/2,sy+ch*k/2,cw*k/2,paint);else c.drawRect(sx+2,sy+2,sx+cw*k-2,sy+ch*k-2,paint);paint.setStyle(Paint.Style.FILL);}
        text(c,UiText.t("칸을 누르면 값 바꾸기")+(k<.999f?" · "+UiText.t("축소"):k>1.001f?" · "+UiText.t("확대"):""),SettingsLayout.FW_L+10,SettingsLayout.FW_B-5,11,MUTED,false);
        // right column
        switchChip(c,SettingsLayout.F_ON_BOX,UiText.t("플로팅"),!off,false);   // the main switch
        boolean ms=FloatPanel.musicStrip&&shape!=FloatPanel.MUSIC;   // the 음악 shape shows the track itself: the strip is dim there
        if(shape==FloatPanel.LYRICS)chip(c,SettingsLayout.F_MUSIC_BOX,UiText.t("가사 막대")+"  "+UiText.t(FloatPanel.name(FloatPanel.lyricBar))+"  ›",null,false,off);   // 가사 has no strip: the chip opens its bar's values
        else switchChip(c,SettingsLayout.F_MUSIC_BOX,UiText.t("음악 띠"),ms,shape==FloatPanel.MUSIC||off);
        if(SettingsLayout.POWER_ON)switchChip(c,SettingsLayout.F_POWER_BOX,UiText.t("파워 밴드 띠"),FloatPanel.powerStrip,off);
        switchChip(c,SettingsLayout.F_HIDE_BOX,UiText.t("내 앱 버튼 숨김"),FloatPanel.hideButton,off);
        float[] cb=SettingsLayout.F_CELL_BOX;panel(c,cb[0],cb[1],cb[2]-cb[0],cb[3]-cb[1],0xff101315,LINE);
        int sig=FloatPanel.signal(sel,profile);
        fitted(c,String.format(Locale.US,UiText.t("%d번 칸"),sel+1)+" · "+UiText.t(FloatPanel.name(sig))+(!FloatPanel.graphsUsed()?"":" · "+UiText.t(FloatPanel.GRAPH_NAMES[FloatPanel.graphs[sel]])),cb[0]+12,cb[1]+16,14,cb[2]-cb[0]-24,off?MUTED:WHITE);
        {boolean cam=FloatPanel.camSlotOn(shape,n,sel);   // 단속 표시 칸: this cell shows a speed camera while the navi warns of one
         switchChip(c,SettingsLayout.F_CAM_BOX,UiText.t("단속 표시 칸"),cam,off||!SettingsLayout.NAVI_ON);}
        chip(c,SettingsLayout.F_EDIT_BOX,UiText.t("칸 값 바꾸기")+"  ›",null,false,false);
        // button rows
        for(int r=0;r<SettingsLayout.F_ROW_LABELS.length;r++)text(c,UiText.t(SettingsLayout.F_ROW_LABELS[r]),SettingsLayout.PANE_L+6,SettingsLayout.F_ROW_Y[r]+SettingsLayout.F_ROW_H/2+5,14,MUTED,true);
        text(c,UiText.t("칸 수"),SettingsLayout.F_COUNT_X-50,SettingsLayout.F_ROW_Y[(int)SettingsLayout.F_COUNT_ROW]+SettingsLayout.F_ROW_H/2+5,14,MUTED,true);
        text(c,UiText.t("배율"),SettingsLayout.F_SCALE_LABEL_X,SettingsLayout.F_ROW_Y[2]+SettingsLayout.F_ROW_H/2+5,14,MUTED,true);
        slider(c,SettingsLayout.F_SIZE_BAR,SettingsLayout.F_SIZE_KNOB,SettingsLayout.F_SIZES,size,off);
        slider(c,SettingsLayout.F_SCALE_BAR,SettingsLayout.F_SCALE_KNOB,SettingsLayout.F_SCALES,(FloatPanel.scale-FloatPanel.SCALE_MIN)/FloatPanel.SCALE_STEP,off);
        slider(c,SettingsLayout.F_ALPHA_BAR,SettingsLayout.F_ALPHA_KNOB,SettingsLayout.F_ALPHAS,FloatPanel.alpha,off);
        for(int t:SettingsLayout.F_TARGETS){if(t<SettingsLayout.F_SHAPE||t==SettingsLayout.F_SIZE||t==SettingsLayout.F_SCALE||t==SettingsLayout.F_ALPHA)continue;int g=t/10*10,i=t-g;String label;boolean on;
            switch(g){case SettingsLayout.F_SHAPE:label=SettingsLayout.F_SHAPES[i];on=shape==i+1;break;
                case SettingsLayout.F_COUNT:label=SettingsLayout.F_COUNTS[i];on=n==FloatPanel.COUNTS[i];break;
                case SettingsLayout.F_SIZE:label=SettingsLayout.F_SIZES[i];on=size==i;break;
                case SettingsLayout.F_CORNER:label=SettingsLayout.F_CORNERS[i];on=FloatPanel.corner==i&&FloatPanel.skinNow()==0;break;
                case SettingsLayout.F_COLOR:label=SettingsLayout.F_COLORS[i];on=FloatPanel.color==i&&(FloatPanel.skinNow()==0||FloatPanel.round());break;
                default:label=SettingsLayout.F_ALPHAS[i];on=FloatPanel.alpha==i;}
            chip(c,SettingsLayout.floatBox(t),UiText.t(label),null,on,off||g==SettingsLayout.F_COUNT&&!FloatPanel.fits(shape,FloatPanel.COUNTS[i]));}   // a count the shape would leave a hole in is dim
        boolean rnd=FloatPanel.round(shape),auto=FloatPanel.skin<0;   // round gauges take the theme's colours; following the screen, the look is not picked here
        switchChip(c,SettingsLayout.F_AUTO_BOX,UiText.t("계기판 따라"),auto&&!rnd,rnd||off);
        boolean dimL=rnd||auto||off,pick=!rnd&&!auto,day=FloatPanel.dayNow();   // 자동 / 낮 / 밤 and the two looks: the side in use now is lit
        for(int i=0;i<SettingsLayout.F_DN_NAMES.length;i++)chip(c,SettingsLayout.floatBox(SettingsLayout.F_DN+i),UiText.t(SettingsLayout.F_DN_NAMES[i]),null,pick&&FloatPanel.dn==i,dimL);
        if(rnd)chip(c,new float[]{SettingsLayout.F_SKIN_DAY_BOX[0],SettingsLayout.F_SKIN_BOX[1],SettingsLayout.F_SKIN_BOX[2],SettingsLayout.F_SKIN_BOX[3]},UiText.t("원형 게이지는 테마 색"),null,false,true);
        else{chip(c,SettingsLayout.F_SKIN_DAY_BOX,UiText.t("낮")+" "+UiText.t(FloatPanel.SKIN_NAMES[FloatPanel.skinDay])+" ›",null,pick&&day,dimL);
            chip(c,SettingsLayout.F_SKIN_BOX,UiText.t("밤")+" "+UiText.t(FloatPanel.SKIN_NAMES[FloatPanel.skinNight])+" ›",null,pick&&!day,dimL);}
        text(c,UiText.t("손을 떼면 적용 · 끌면 취소"),SettingsLayout.PANE_L+6,SettingsLayout.BOTTOM-4,11,MUTED,false);
        chip(c,SettingsLayout.F_FORM_BOX,UiText.t(FloatPanel.SHAPE_NAMES[shape])+"  ›",null,false,off);
        if(floatEdit==SettingsLayout.SKIN_SHEET||floatEdit==SettingsLayout.SKIN_SHEET_DAY||floatEdit==SettingsLayout.FORM_SHEET)cachedSheet(c,floatEdit);
        else{sheetBmp=null;if(floatEdit==SettingsLayout.BAR_SHEET)drawBarSheet(c);else if(floatEdit>=0)drawFloatSheet(c);}
    }
    /** A bar that snaps to names.length stops: a track with a dot per stop, the knob a chip with the current name. */
    private void slider(Canvas c,float[] bar,float knob,String[] names,int value,boolean dim){
        int n=names.length;float cy=(bar[1]+bar[3])/2;
        box(c,SettingsLayout.sliderX(bar,knob,n,0),cy-2,SettingsLayout.sliderX(bar,knob,n,n-1),cy+2,LINE);
        for(int i=0;i<n;i++){float x=SettingsLayout.sliderX(bar,knob,n,i);box(c,x-3,cy-3,x+3,cy+3,dim?LINE:0xff2a3b44);}
        int v=Math.max(0,Math.min(n-1,value));float kx=SettingsLayout.sliderX(bar,knob,n,v);
        chip(c,new float[]{kx-knob/2,bar[1],kx+knob/2,bar[3]},UiText.t(names[v]),null,!dim,dim);
    }
    /** The 모양 / 색감 sheets draw 17-20 small windows: drawn once into a bitmap and shown from it until something they show changes
     *  (a tap on the sheet redrew every window and lagged). */
    private Bitmap sheetBmp;private int sheetKey;
    private void cachedSheet(Canvas c,int which){
        int key=which;key=key*31+FloatPanel.shape;key=key*31+FloatPanel.lastShape;key=key*31+FloatPanel.count;key=key*31+FloatPanel.size;key=key*31+FloatPanel.scale;
        key=key*31+FloatPanel.skin;key=key*31+FloatPanel.skinNow();key=key*31+FloatPanel.corner;key=key*31+FloatPanel.color;key=key*31+FloatPanel.alpha;
        key=key*31+FloatPanel.dn;key=key*31+FloatPanel.skinDay;key=key*31+FloatPanel.skinNight;
        key=key*31+(FloatPanel.musicStrip?1:0)+(FloatPanel.powerStrip?2:0)+FloatPanel.lyricBar*4;key=key*31+FloatPanel.lyricSize;key=key*31+java.util.Arrays.hashCode(FloatPanel.cells);key=key*31+java.util.Arrays.hashCode(FloatPanel.graphs);
        key=key*31+Theme.current().id.hashCode();key=key*31+UiText.language().hashCode();key=key*31+(profile==null?0:profile.hashCode());key=key*31+(samples==null?0:1);
        key=key*31+FloatMusic.sheetKey();   // not the position: the progress bars in the sheet stay where they were drawn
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
    /** The chooser for one cell: this car's values with their live readings, the graph buttons, 취소 / 완료. */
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
            box(c,b[0],b[1],b[2],b[3],open?0xff1c303b:0xff101315);if(open)box(c,b[0],b[1],b[0]+3,b[3],BLUE);
            boolean mine=floatEditSig>=0&&FloatPanel.groupOf(floatEditSig)==gs[t];
            fitted(c,UiText.t(Tiles.GROUPS[gs[t]])+(mine?" ●":""),b[0]+10,b[1]+20,13,b[2]-b[0]-14,open?WHITE:MUTED);}
        int[] vs=gs.length==0?new int[0]:FloatPanel.group(gs[tab],profile);
        for(int i=0;i<Math.min(vs.length,SettingsLayout.S_MAX_VALUES);i++)chip(c,SettingsLayout.sheetValue(i),UiText.t(FloatPanel.name(vs[i])),floatValue(vs[i])+(FloatPanel.peaks(vs[i])?"  ▲":""),vs[i]==floatEditSig,false);
        if(!round&&!FloatPanel.graphsUsed()){text(c,UiText.t("그래프는 기본 스킨의 카드·띠에서만"),SettingsLayout.S_GRAPH_X,SettingsLayout.S_GRAPH_Y+SettingsLayout.S_GRAPH_H/2+5,13,MUTED,false);}
        else if(round){text(c,UiText.t("그래프는 기본 스킨의 카드·띠에서만"),SettingsLayout.S_GRAPH_X,SettingsLayout.S_GRAPH_Y+SettingsLayout.S_GRAPH_H/2+5,13,MUTED,false);}
        else for(int g=0;g<FloatPanel.GRAPH_NAMES.length;g++){float[] b=SettingsLayout.sheetGraph(g);boolean on=g==floatEditGraph;
            panel(c,b[0],b[1],b[2]-b[0],b[3]-b[1],on?0xff233b46:0xff111415,on?BLUE:LINE);
            if(on)box(c,b[0]+9,b[3]-3,b[2]-9,b[3]-1,BLUE);
            float il=b[0]+12,ir=b[0]+44,cy=(b[1]+b[3])/2;String nm=UiText.t(FloatPanel.GRAPH_NAMES[g]);int ink=on?WHITE:0xffc8d3d8;
            if(g==FloatPanel.BAR){box(c,il,cy-3,ir,cy+3,0xff2a343b);box(c,il,cy-3,il+(ir-il)*.6f,cy+3,BLUE);}
            else if(g==FloatPanel.LINE){shape.reset();float[] ys={.7f,.5f,.6f,.3f,.45f,.2f,.35f};
                for(int j=0;j<ys.length;j++){float xx=il+j*(ir-il)/(ys.length-1),yy=cy-10+ys[j]*20;if(j==0)shape.moveTo(xx,yy);else shape.lineTo(xx,yy);}
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2);paint.setColor(T(BLUE));c.drawPath(shape.kept(),paint);paint.setStyle(Paint.Style.FILL);}
            else if(g==FloatPanel.LED){float sw=(ir-il)/8;for(int j=0;j<8;j++)box(c,il+j*sw+1,cy-4,il+(j+1)*sw-1,cy+4,j<5?BLUE:0xff2a343b);}
            if(g==FloatPanel.NUM)centered(c,nm,(b[0]+b[2])/2,cy+5,14,ink,true);else fitted(c,nm,ir+8,cy+5,14,b[2]-ir-14,ink);}
        chip(c,SettingsLayout.S_CANCEL_BOX,UiText.t("취소"),null,false,false);
        chip(c,SettingsLayout.S_DONE_BOX,UiText.t("완료"),null,true,false);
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
        thumbBudget=1;   // one preview made a frame: each is a whole screen drawn small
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
        for(int s:ord)if(thumbBudget<=0)break;else if(s>=0)thumb(s);   // a frame with none to make makes the next one down the list (the list redraws 10 a second)
        drawScrollHint(c,settingsScroll,SettingsLayout.maxScreenScroll());
    }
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
    /** 맨 위로: a bar over an up arrow. */
    private void topBtn(Canvas c,float x,float y,boolean on){
        float w=SettingsLayout.SBTN_W;box(c,x,y,x+w,y+w,on?0xff16232b:0xff0c0e10);
        float cx=x+w/2,cy=y+w/2;int ink=on?BLUE:0xff2a3036;box(c,cx-8,cy-10,cx+8,cy-7,ink);
        paint.setStyle(Paint.Style.FILL);paint.setColor(T(ink));shape.reset();shape.moveTo(0,-4);shape.lineTo(-8,8);shape.lineTo(8,8);shape.close();at(c,shape.kept(),cx,cy);
    }
    /** One 화면 row at y t (shifted dx): grip, mini preview, name (a star when above the favourites line) and description,
     *  사용/미사용, 맨 위로, ▲▼. lifted = being dragged. */
    private void screenRow(Canvas c,int p,int n,int s,float t,float dx,boolean lifted){
        if(s==ClusterPicker.LINE){lineRow(c,p,n,t,dx,lifted);return;}
        if(s==ClusterPicker.OFF){offRow(c,t);return;}
        float L=SettingsLayout.PANE_L+dx,R=SettingsLayout.PANE_R+dx,rh=SettingsLayout.SCREEN_ROW_H;
        boolean off=(hidden&(1L<<s))!=0;
        box(c,L,t+4,R,t+rh-4,lifted?0xff1c303b:off?0xff08090a:0xff101315);
        if(lifted){box(c,L,t+4,R,t+6,BLUE);box(c,L,t+rh-6,R,t+rh-4,BLUE);box(c,L,t+4,L+2,t+rh-4,BLUE);box(c,R-2,t+4,R,t+rh-4,BLUE);}
        for(int k=-1;k<=1;k++)box(c,L+5,t+rh/2+k*6-1,L+19,t+rh/2+k*6+1,BLUE);   // the grip
        float tx0=L+24,tw=SettingsLayout.THUMB_W-28,th=rh-18;
        Bitmap tb=thumb(s);
        if(tb!=null){cellRect.set(tx0,t+9,tx0+tw,t+9+th);c.drawBitmap(tb,null,cellRect,paint);}
        else box(c,tx0,t+9,tx0+tw,t+9+th,0xff05070a);
        float tx=L+SettingsLayout.THUMB_W+8;int ink=off?MUTED:WHITE;
        String name=UiText.t(ClusterPicker.NAMES[s]);text(c,name,tx,t+rh/2-3,17,ink,true);
        if(p<rowFav){paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(17);star(c,tx+paint.measureText(name)+14,t+rh/2-9,7,off?0xff5a5330:STAR);}   // above the line: on the header strip (dim when 미사용)
        text(c,UiText.t(ClusterPicker.DESC[s]),tx,t+rh/2+16,11,MUTED,false);
        String use=UiText.t(off?"미사용":"사용");paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(13);
        text(c,use,SettingsLayout.topBtnL()+dx-12-paint.measureText(use),t+rh/2+5,13,off?MUTED:BLUE,true);
        float by=t+(rh-SettingsLayout.SBTN_W)/2;
        topBtn(c,SettingsLayout.topBtnL()+dx,by,p>0);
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
    private static final int TW=96,TH=54;
    private final Bitmap[] thumbs=new Bitmap[ClusterPicker.COUNT];
    private Telemetry thModel;
    private final GaugeLayout thGauge=new GaugeLayout();
    private final GraphLayout thGraph=new GraphLayout();
    private int thumbPaint=-1;private Theme thumbTheme;
    /** Settings → 화면 is open and a preview of a row is still to be made (one a frame): the list wants frames until then. */
    public boolean previewsPending(){
        if(!picker||!editing||settingsCat!=SettingsLayout.SCREENS||pickSlot>=0||thModel==null)return false;
        for(int s:ClusterPicker.rows(order,hidden,fav))if(s>=0&&s<thumbs.length&&thumbs[s]==null)return true;
        return false;
    }
    /** Previews still to be made this frame (drawScreenList); one made while scrolling stalled the frame 4 to 6 times over. */
    private int thumbBudget=1;
    /** Mini preview of a screen: the real layout rendered small, cached. Null if it could not be drawn. */
    private Bitmap thumb(int s){
        if(s<0||s>=thumbs.length||thModel==null)return null;
        if(thumbPaint!=CarPaint.index()||thumbTheme!=Theme.current()){for(int i=0;i<thumbs.length;i++)thumbs[i]=null;thumbPaint=CarPaint.index();thumbTheme=Theme.current();}
        if(thumbs[s]==null&&thumbBudget>0){thumbBudget--;
            try{
                Bitmap b=Bitmap.createBitmap(TW,TH,Bitmap.Config.ARGB_8888);
                Canvas tc=new Canvas(b);tc.drawColor(T(BG));
                tc.scale(TW/800f,TH/428f);tc.translate(0,-52);   // show the body (y 52..480) only
                drawBodyFor(tc,s);
                thumbs[s]=b;
            }catch(Throwable e){thumbs[s]=null;}
        }
        return thumbs[s];
    }
    /** Draw a given screen's body (no header) for its thumbnail, using the current frame's data. */
    private void drawBodyFor(Canvas c,int s){
        if(s==ClusterPicker.GRAPHS)graphRenderer.draw(c,thModel,frameTime,thGraph);
        else if(s==ClusterPicker.GAUGES)gaugeRenderer.draw(c,thModel,frameTime,thGauge);
        else if(s==ClusterPicker.F1)drawCluster(c);
        else if(s==ClusterPicker.OVERVIEW)drawDashboard(c);
        else{int pg=s-ClusterPicker.F1;
            if(pg==PAGE_PERFORMANCE)performanceRenderer.draw(c,samples,null,frameTime,profile);
            else if(pg==PAGE_SHOW)showRenderer.draw(c,samples,frameTime,profile);
            else if(pg==PAGE_RACE)raceRenderer.draw(c,samples,cue,frameTime,stats,profile,false,null,null);
            else if(pg==PAGE_RECORDS)raceRenderer.drawRecords(c,stats,frameTime);
            else if(pg==PAGE_MANUAL)mtSport.frame(c,samples,thModel,stats,profile,frameTime,null);
            else if(pg==PAGE_ECO)eco.frame(c,samples,thModel,stats,profile,frameTime,null);
            else if(pg==PAGE_TACHO){tacho.shiftTarget=shiftTarget;tacho.frame(c,samples,thModel,stats,profile,frameTime,null);}
            else if(more(pg)!=null){neon.shiftTarget=shiftTarget;train.shiftTarget=shiftTarget;more(pg).frame(c,samples,thModel,stats,profile,frameTime,null);}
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
        shape.reset();shape.moveTo(x+dir*4,27);shape.lineTo(x-dir*3,20);shape.lineTo(x-dir*3,34);shape.close();
        paint.setColor(T(0xcc91a5ae));c.drawPath(shape.kept(),paint);
    }
    private static final int MAINT_AMBER=0xffffb84d;   // the 정비 reminder band
    /** The reminder (VehicleDash.maintTick on CarEngine's tick sets it; until 0 = not shown yet). Kept here, not in VehicleDash: this class draws on a PC too. */
    public static volatile String maintBanner;static volatile long maintBannerUntil;
    static final float BANNER_T=56,BANNER_B=98;
    private void box(Canvas c,float l,float t,float r,float b,int color){paint.setColor(T(color));c.drawRect(l,t,r,b,paint);}
    private void panel(Canvas c,float x,float y,float w,float h,int fill,int edge){
        if(ThemeShapes.cell(c,paint,shape,cellRect,x,y,x+w,y+h,T(fill),T(edge)))return;
        shape.reset();shape.moveTo(x,y);shape.lineTo(x+w-12,y);shape.lineTo(x+w,y+12);
        shape.lineTo(x+w,y+h);shape.lineTo(x+12,y+h);shape.lineTo(x,y+h-12);shape.close();
        paint.setColor(T(fill));c.drawPath(shape.kept(),paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1);paint.setColor(T(edge));c.drawPath(shape.kept(),paint);paint.setStyle(Paint.Style.FILL);
    }
    private void stroke(Canvas c,float x,float y,float x2,float y2,int color,float width){
        paint.setColor(T(color));paint.setStrokeWidth(width);c.drawLine(x,y,x2,y2,paint);
    }
    private void text(Canvas c,String s,float x,float y,float size,int color,boolean bold){
        paint.setColor(T(color));paint.setTextSize(size);paint.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);NumText.draw(c,s,x,y,paint);
    }
    private void fitted(Canvas c,String s,float x,float y,float size,float width,int color){
        paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(size);
        float measured=widths.width(s,paint);
        text(c,s,x,y,measured>width?size*width/measured:size,color,false);
    }
    /** Left-aligned numeric readout with a fixed digit cell, so a narrow 1 in the middle does not shift the other digits (no jitter). */
    private void fittedNumber(Canvas c,String s,float x,float y,float size,float width,int color){
        float[] d=digitW.of(paint,size,false);float dw=d[10];
        float total=0;for(int k=0;k<s.length();k++){char ch=s.charAt(k);total+=ch>='0'&&ch<='9'?dw:NumText.advance(paint,ch);}
        if(total>width&&total>0){d=digitW.of(paint,size*width/total,false);dw=d[10];}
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
    private int chipDeg;
    /** 상단 바 안내 (owner 12-11, 설정 → 내비 → 상단 바 안내 = tbtBand): one chip at the tab strip's end with the next turn
     *  (arrow, distance), the lanes and the limit sign with the camera's distance, each only while it is there; nothing at
     *  all without guidance (the weather chip then, as before). The bottom-right card of 12-11 covered the pages' cells
     *  (36's gear rows, 휠 다이노, the list) and is gone from the pages with this header (NaviHud). The turn and the camera
     *  are the stock navigation's (Tbt, SpeedCam: no patch); lanes and the road's limit come with the navigation patch v2
     *  (NaviHud sets naviLanes / naviLimit). Returns the chip's key text, or null for no chip; sets the chip fields and its
     *  width (chipW): a part that does not fit what the tabs leave goes, lanes first, then the plain limit sign. */
    private String chipText(Tbt.State s){
        chipCam=0;chipWx=0;chipTurn=null;chipCamT=null;chipLanes=null;chipLimit=0;chipW=0;
        if(tbtBand){
            SpeedCam.State cam=SpeedCam.current(frameTime);   // 단속 카메라 · 구간단속
            if(cam.on){chipCam=cam.limit*2+(cam.over()?1:0);String d=SpeedCam.distance(cam.metres);chipCamT=cam.section()?UiText.t("평균")+" "+cam.avg+" · "+d:d;}
            if(s.maneuver){float m=s.metres;chipDeg=Math.round(Tbt.arrow(s));   // coarser than the band's 10 m: the header bitmap is repainted every 50 m
                chipTurn=Float.isNaN(m)||m<=0?"":m<=NEAR_M?Tbt.distance(m):m<1000?Math.round(m/50)*50+" m":Fmt.f("%.1f km",m/1000);}
            NaviLanes ln=naviLanes;if(ln!=null&&ln.count>0)chipLanes=ln;
            if(chipCam==0&&(chipTurn!=null||chipLanes!=null))chipLimit=naviLimit;   // the road's limit beside guidance only (a camera brings its own)
            if(chipTurn!=null||chipCam>0||chipLanes!=null){
                float room=Math.max(CHIP_MIN,HeaderTabs.END-HeaderTabs.LEFT-TABS_MIN);
                if(chipNeed()>room)chipLanes=null;
                if(chipNeed()>room)chipLimit=0;
                chipW=Math.min(room,chipNeed());
                return (chipTurn==null?"-":chipTurn)+"|"+(chipCamT==null?"":chipCamT)+"|"+chipLimit+"|"+(chipLanes==null?0:System.identityHashCode(chipLanes));}}
        // 날씨 (Wx, 12-10): what is left of the chip's place, a narrow chip; with 상단 바 날씨 off, only a 결빙 warning
        int lv=Wx.level;boolean warn=Wx.iceOn&&lv>=Wx.FROST;
        if(!Wx.headerOn&&!warn)return null;
        String t=Wx.temp;if(t.isEmpty()&&Wx.kind==Wx.K_NONE&&!warn)return null;
        chipWx=1+lv*8+Wx.kind+(Wx.night?64:0)+(Wx.iceOn?128:0);return t;
    }
    /** 날씨 칩: its width (the strip gives way that much) and its key part (level, icon, night, 결빙 경고). */
    static final float WX_CHIP_W=96;
    private int chipWx;
    /** A tap on the weather chip (VehicleDash): the band with the details for a while. */
    public boolean wxHit(float x,float y){return chipWx>0&&HeaderTabs.onChip(x,y);}
    /** 상단 바 안내's parts (chipText). */
    private String chipTurn,chipCamT;private NaviLanes chipLanes;private int chipLimit;private float chipW;
    /** Set by NaviHud from the patched navigation (patch v2): the engine's lane guidance (null: none) and the road's limit (0). */
    public static volatile NaviLanes naviLanes;public static volatile int naviLimit;
    /** The tabs keep at least TABS_MIN beside the chip (one tab and its arrows); the chip is at least CHIP_MIN. */
    static final float TABS_MIN=110,CHIP_MIN=150,LANE_W=17,CHIP_PAD=8;
    private float chipTurnW(){return chipTurn==null?0:36+Math.max(textWidth(chipTurn.length()>0?chipTurn:"—",22,true),20)+8;}
    private float chipCamW(){return chipCam>0?36+textWidth(chipCamT,20,true)+8:chipLimit>0?36:0;}
    /** The chip's width for its parts now, with the gaps between them. */
    private float chipNeed(){float w=chipTurnW(),c=chipCamW(),ln=chipLanes==null?0:chipLanes.count*LANE_W+6;int n=(w>0?1:0)+(c>0?1:0)+(ln>0?1:0);
        return 4+CHIP_PAD+w+ln+c+Math.max(0,n-1)*6;}
    private void drawChip(Canvas h,String dist){
        float l=HeaderTabs.RIGHT+4,r=HeaderTabs.END,t=HeaderTabs.TOP,b=t+HeaderTabs.H;
        if(chipWx>0){int lv=Wx.level;boolean risk=Wx.iceOn&&lv==Wx.RISK,warn=Wx.iceOn&&lv>=Wx.FROST;
            panel(h,l,t,r-l,b-t,risk?0xff3a0c14:warn?0xff3a2608:0xff0d2a38,risk?RED:warn?AMBER:BLUE);
            float cx=l+20,cy=(t+b)/2;int ink=risk?RED:warn?AMBER:WHITE;
            if(warn||lv==Wx.COLD||Wx.kind==Wx.K_SNOW||Wx.kind==Wx.K_FREEZE)flake(h,cx,cy,10,lv==Wx.COLD&&!warn?BLUE:ink);
            else wxIcon(h,cx,cy,Wx.kind,Wx.night);
            String d=dist.length()>0?dist:"—";float w=textWidth(d,22,true),room=r-l-40;
            text(h,d,l+36,b-11,w>room?22*room/w:22,ink,true);return;}
        boolean hot=(chipCam&1)!=0;
        panel(h,l,t,r-l,b-t,hot?0xff3a0c14:0xff0d2a38,hot?RED:BLUE);
        float tw=chipTurnW(),cw=chipCamW(),lw=chipLanes==null?0:chipLanes.count*LANE_W+6,need=tw+lw+cw,gaps=(tw>0?1:0)+(cw>0?1:0)+(lw>0?1:0)-1,
            k=Math.min(1,(r-l-CHIP_PAD-Math.max(0,gaps)*6-lw-(chipCam>0||chipLimit>0?36:0)-(tw>0?36:0))/Math.max(1,need-lw-(chipCam>0||chipLimit>0?36:0)-(tw>0?36:0)));   // the texts shrink when the room is short
        float x=l+CHIP_PAD/2,cy=(t+b)/2;
        if(tw>0){arrow(h,x+18,cy,13,chipDeg,WHITE);String d=chipTurn.length()>0?chipTurn:"—";text(h,d,x+36,b-11,22*k,WHITE,true);x+=36+textWidth(d,22*k,true)+8+6;}
        if(lw>0){   // the lanes as the card drew them: the lanes to take lit, the rest dim, dashed lines between
            int lit=WHITE,dim=(WHITE&0x00ffffff)|0x50000000;float bottom=b-6;
            for(int i=0;i<chipLanes.count;i++){float lx=x+3+i*LANE_W;
                if(i>0){paint.setStyle(Paint.Style.FILL);paint.setColor(0x40ffffff);for(float yy=t+7;yy<bottom-1;yy+=6)h.drawRect(lx-.5f,yy,lx+.5f,yy+3,paint);}
                boolean take=chipLanes.take(i);
                for(int q=0;q<3;q++){int ic=chipLanes.icons[i][q];if(ic<0)continue;laneArrow(h,lx+LANE_W/2,bottom,NaviLanes.angle(ic),take&&chipLanes.poss[i][q]>=2?lit:dim);}}
            x+=lw+6;}
        if(chipCam>0){camSign(h,x+18,cy,15,chipCam/2);text(h,chipCamT,x+36,b-12,20*k,hot?RED:WHITE,true);}
        else if(chipLimit>0)camSign(h,x+18,cy,15,chipLimit);
    }
    /** A lane's arrow in the chip (as OsdArt's card draws it, smaller): a stem, then the arrow turned to the lane's way; the U-turn
     *  goes up, over and down. Colours are N palette ones (themed by stroke / arrow). */
    private void laneArrow(Canvas c,float cx,float bottom,float angle,int color){
        float top=bottom-12;
        if(Math.abs(angle)>=180){float sd=angle<0?-5:5;stroke(c,cx-sd/2,bottom,cx-sd/2,top-6,color,2);stroke(c,cx-sd/2,top-6,cx+sd/2,top-6,color,2);arrow(c,cx+sd/2,top+1,4.5f,180,color);return;}
        double a=Math.toRadians(angle);float ex=cx+(float)Math.sin(a)*6,ey=top-(float)Math.cos(a)*6;
        stroke(c,cx,bottom,cx,top,color,2);stroke(c,cx,top,ex,ey,color,2);arrow(c,ex,ey,4.5f,angle,color);
    }
    /** chipCam: limit*2 + over (0 = a turn chip). */
    private int chipCam;
    /** A speed-limit sign: white disc, red ring, the limit in black. */
    private void camSign(Canvas c,float x,float y,float r,int limit){
        paint.setStyle(Paint.Style.FILL);paint.setColor(T(0xffffffff));c.drawCircle(x,y,r,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(r*.22f);paint.setColor(T(0xffe0202a));c.drawCircle(x,y,r*.88f,paint);paint.setStyle(Paint.Style.FILL);
        String n=String.valueOf(limit);float sz=r*(n.length()>2?.8f:1f);centered(c,n,x,y+sz*.36f,sz,0xff000000,true);
    }
    /** 날씨 icons (Wx.kind): drawn with lines and circles, no glyph (the head unit's fonts lack the weather symbols). */
    private void wxIcon(Canvas c,float x,float y,int kind,boolean night){
        if(kind==Wx.K_CLEAR||kind==Wx.K_NONE){
            if(night){paint.setColor(T(0xfff2e6a0));c.drawCircle(x,y,8,paint);paint.setColor(T(0xff0d2a38));c.drawCircle(x+4,y-3,7,paint);return;}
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
    private void drawWxBand(Canvas c){
        if(tbtShown||!Wx.band(frameTime))return;
        int lv=Wx.level;boolean risk=Wx.iceOn&&lv==Wx.RISK,warn=Wx.iceOn&&lv>=Wx.FROST;int edge=risk?RED:warn?AMBER:BLUE;
        panel(c,18,TBT_T,764,TBT_B-TBT_T,risk?0xf03a0c14:warn?0xf03a2608:0xf0101a20,edge);
        if(warn||lv==Wx.COLD)flake(c,50,82,13,edge);else wxIcon(c,50,82,Wx.kind,Wx.night);
        String tl=UiText.t(Wx.title);text(c,tl,78,91,24,WHITE,true);
        float x=78+textWidth(tl,24,true)+16;ellipsis(c,Wx.detail,x,89,15,770-x,risk?0xffffb3ba:warn?0xffffd9a0:MUTED);
    }
    private final Path tbtArrow=arrowPath();
    /** An arrow pointing up, about 2 units tall, centred on the origin: built once, turned and scaled by the canvas. */
    private static Path arrowPath(){Path a=new Path();a.moveTo(0,-1);a.lineTo(.75f,-.15f);a.lineTo(.28f,-.15f);a.lineTo(.28f,1);a.lineTo(-.28f,1);a.lineTo(-.28f,-.15f);a.lineTo(-.75f,-.15f);a.close();return a;}
    private void arrow(Canvas c,float x,float y,float size,float deg,int color){
        c.save();c.translate(x,y);c.rotate(deg);c.scale(size,size);paint.setStyle(Paint.Style.FILL);paint.setColor(T(color));c.drawPath(tbtArrow,paint);c.restore();}
    /** 설정 → 내비 → 길안내 띠 (default on): off, no band and no big view. */
    public static volatile boolean tbtBand=true;
    /** NaviHud's 안내 카드 is on screen (설정 → 내비 → 안내 카드, bottom right on every page since 12-11). */
    public static volatile boolean hudShowing;
    private void drawTbt(Canvas c,Tbt.State s){
        if(!tbtBand||hudShowing&&!tbtBig){tbtShown=false;tbtBig=false;return;}   // 설정 → 내비 → 안내 카드 on screen: the card stands in for the band
        if(!s.active)tbtBig=false;
        tbtShown=s.maneuver&&s.metres>0&&s.metres<=NEAR_M||tbtBig&&s.active;if(!tbtShown)return;   // further off: the header chip only
        String dist=Tbt.distance(s.metres),left=(Float.isNaN(s.destKm)?"":Fmt.f("%.1f km",s.destKm))+(s.minutes>=0?" · "+s.minutes+UiText.t("분"):"");
        float deg=Tbt.arrow(s);
        if(!tbtBig){
            panel(c,18,TBT_T,764,TBT_B-TBT_T,0xf0101a20,BLUE);
            arrow(c,50,82,17,deg,WHITE);
            text(c,dist,82,92,26,WHITE,true);
            text(c,UiText.t(s.label),82+textWidth(dist,26,true)+14,90,18,BLUE,true);
            if(left.length()>0)text(c,left,770-textWidth(left,14,false),88,14,MUTED,false);
            return;
        }
        panel(c,18,60,764,410,0xff0b1216,BLUE);
        arrow(c,220,250,110,deg,WHITE);
        text(c,dist.length()>0?dist:"—",380,230,72,WHITE,true);
        text(c,UiText.t(s.label),384,292,34,BLUE,true);
        if(s.dest.length()>0)text(c,UiText.t("목적지")+"  "+s.dest,384,350,18,MUTED,false);
        if(left.length()>0)text(c,UiText.t("남은 거리")+"  "+left,384,380,18,MUTED,false);
        text(c,UiText.t("누르면 닫기 · 순정 내비 안내"),36,456,12,MUTED,false);
    }
    private float textWidth(String s,float size,boolean bold){paint.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);paint.setTextSize(size);return paint.measureText(s);}
    private void drawMedia(Canvas c,boolean notice){
        long age=music==null?0:music.noticeAgeMs;
        float phase=Math.min(1f,Math.min(age/250f,(5000-age)/250f));
        phase=Math.max(0,phase);phase=1-(1-phase)*(1-phase);
        float top=347+133*(1-phase);
        panel(c,18,top,764,101,0xff12212a,BLUE);
        cover(c,30,top+12,76);
        String source=music==null||music.source.length()==0?"MEDIA":music.source;
        text(c,source,120,top+18,11,BLUE,true);
        String title=music==null||music.title.length()==0?"—":music.title;
        ellipsis(c,title,120,top+43,21,644,WHITE);
        String artist=music==null||music.artist.length()==0?"—":music.artist;
        ellipsis(c,artist,120,top+64,13,480,MUTED);
        if(music!=null && music.hasProgress()){
            String times=MediaState.time(music.positionMs)+" / "+MediaState.time(music.durationMs);
            text(c,times,622,top+64,12,WHITE,false);
            box(c,120,top+79,764,top+83,LINE);
            box(c,120,top+79,120+644*music.progress(),top+83,BLUE);
        }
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
        panel(c,18,436,52,44,mediaPage?0xff233b46:PANEL,mediaPage?BLUE:LINE);
        cover(c,24,438,40);
        text(c,music==null||music.source.length()==0?UiText.t("음악"):music.source,80,451,11,BLUE,true);
        ellipsis(c,music==null||music.title.length()==0?UiText.t("재생 중인 곡 없음"):music.title,80,472,13,120,MUTED);   // no track: say so (a lone ♪ read as a title, 12-12)
    }
    private void drawCombined(Canvas c){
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
        centered(c,"HYUNDAI i30",248,324,10,BG,true);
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
        panel(c,494,60,288,388,0xff12212a,LINE);
        cover(c,518,72,240);
        text(c,music==null||music.source.length()==0?"MEDIA":music.source,510,333,12,BLUE,true);
        ellipsis(c,music==null||music.title.length()==0?"—":music.title,510,362,21,256,WHITE);
        ellipsis(c,music==null||music.artist.length()==0?"—":music.artist,510,386,14,256,MUTED);
        if(music!=null && music.hasProgress()){
            text(c,MediaState.time(music.positionMs)+" / "+MediaState.time(music.durationMs),510,413,13,WHITE,false);
            box(c,510,428,766,432,LINE);box(c,510,428,510+256*music.progress(),432,BLUE);
        }
        button(c,"−",210,452,42,27,false,BLUE);text(c,UiText.t("목표 ")+shiftTarget+" rpm",267,471,12,BLUE,true);
        button(c,"+",440,452,42,27,false,BLUE);
        button(c,UiText.t("이전"),494,452,86,27,false,BLUE);
        button(c,music!=null&&music.playState==1?"Ⅱ":music!=null&&music.playState==0?"▶":"▶ / Ⅱ",588,452,98,27,false,BLUE);
        button(c,UiText.t("다음"),694,452,88,27,false,BLUE);
    }
    private void compactPedal(Canvas c,String label,String prefix,String unit,int x,int width,int color,float maximum){
        text(c,label,x,420,11,MUTED,true);
        fitted(c,value(prefix)+" "+unit,x+66,422,18,width-66,WHITE);
        box(c,x,432,x+width,438,LINE);
        float fraction=Math.max(0,Math.min(1,numeric(prefix)/maximum));
        if(fraction>0)box(c,x,432,x+width*fraction,438,color);
    }
    /** A settings − / + button: wide, the sign large and centred in the accent (the small grey sign was easy to miss). */
    /** The sound sheet's title, by SettingsLayout.spick. */
    private static final String[] SPICK_TITLES={"알림음 종류","1단 아래 맞춤 소리","2단 아래 맞춤 소리","3단 아래 맞춤 소리","차임 소리","엔진"};
    /** A 켬 / 끔 switch (12-10), right edge r, centred on cy: filled with the knob right while on. */
    private void drawSwitch(Canvas c,float r,float cy,boolean on,boolean dim){drawSwitch(c,r,cy,SettingsLayout.SW_W,SettingsLayout.SW_H,on,dim);}
    private void drawSwitch(Canvas c,float r,float cy,float w,float h,boolean on,boolean dim){
        float l=r-w,t=cy-h/2;boolean lit=on&&!dim;rr.set(l,t,r,t+h);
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
            panel(c,x,st,w,sh,pick?0xff233b46:0xff0d1012,pick?BLUE:LINE);
            paint.setColor(on?th.accent:0xff3a4246);c.drawRect(x+7,cy-6,x+19,cy+6,paint);   // the real colour, not remapped
            paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(13);float m=NumText.width(THEME_TABS[k],paint),room=w-30;
            text(c,THEME_TABS[k],x+24,cy+5,m>room?13*room/m:13,!on?MUTED:pick?BLUE:0xffc8d3d8,true);}
    }
    /** Short choices side by side (SettingsLayout.segL), the chosen one framed. */
    private void drawSeg(Canvas c,String[] names,int pick,float cy,boolean dim){
        int n=names.length;float h=SettingsLayout.SEG_H,t=cy-h/2,w=SettingsLayout.SEG_W-4;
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
        float w=SettingsLayout.STEP_W,h=SettingsLayout.STEP_H;panel(c,x,y,w,h,0xff141a1d,dim?LINE:BLUE);
        centered(c,s,x+w/2,y+h/2+9,26,dim?MUTED:BLUE,true);
    }
    private void button(Canvas c,String s,float x,float y,float w,float h,boolean on,int accent){
        panel(c,x,y,w,h,on?0xff233b46:0xff111415,on?accent:LINE);
        if(on)box(c,x+9,y+h-3,x+w-9,y+h-1,accent);
        paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(14);float measured=paint.measureText(s);
        text(c,s,x+12,y+h/2+5,measured>w-24?14*(w-24)/measured:14,on?accent:MUTED,true);
    }
    private void centered(Canvas c,String s,float x,float y,float size,int color,boolean bold){
        paint.setTextSize(size);paint.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
        text(c,s,x-NumText.width(s,paint)/2,y,size,color,bold);   // the width draw() gives it: with the plain measureText a narrow 1 moved the whole centred number (F1 speed / rpm / gear)
    }
    /** Start-up welcome sweep, drawn on top of the live dashboard for t in 0..1 then gone: a dark cover that fades
     * out, an accent wipe left to right and the i30 PD badge easing in. Pure overlay; it never blocks the data. */
    public void drawIntro(Canvas c,float t){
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
        float tw=paint.measureText("i30 PD"),sx=400-(tw+34*scale)/2;
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(6*scale);
        paint.setColor(T(la|0xff3b30));c.drawLine(sx,cy+14*scale,sx+13*scale,cy-16*scale,paint);
        paint.setColor(T(la|0x4aa6ff));c.drawLine(sx+13*scale,cy+14*scale,sx+26*scale,cy-16*scale,paint);
        paint.setStyle(Paint.Style.FILL);paint.setStrokeCap(Paint.Cap.BUTT);
        text(c,"i30 PD",sx+34*scale,cy+size*0.34f,size,la|0xffffff,true);
        if(le>0.55f){paint.setTextSize(13);float sw=paint.measureText("D A S H B O A R D");
            int sa=((int)((le-0.55f)/0.45f*cover*150)&0xff)<<24;
            text(c,"D A S H B O A R D",400-sw/2,cy+size*0.34f+28,13,sa|0xbcd0d8,false);}
    }
    /** Centered numeric readout with a fixed digit cell, so a narrow 1 does not make the whole value jitter (F1 RPM/speed). */
    private void centeredNumber(Canvas c,String s,float cx,float y,float size,int color,boolean bold){
        paint.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);paint.setTextSize(size);paint.setColor(T(color));paint.setTextAlign(Paint.Align.LEFT);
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
            text(c,Telemetry.UNITS[k],unitX,310,11,MUTED,false);}
        else{float v=Tiles.value(sig,samples,stats);lv=Tiles.level(sig,v);txt=Tiles.text(sig,v);}
        text(c,Tiles.caption(sig),capX,307,11,MUTED,true);
        boolean several=sig==Tiles.TIRES||sig==Tiles.CLUTCH||sig==Tiles.EXHAUST;   // a longer line starts right after the caption, clear of the unit
        text(c,txt,several?capX+85:valX,310,txt.length()>6&&size==22?18:size,lv==2?D():lv==1?AMBER:WHITE,true);
        if(sig!=Tiles.DPF)text(c,Tiles.unit(sig),unitX,310,11,MUTED,false);
        Telemetry.Peak pk=Telemetry.peak(sig);String mx=pk==null?null:pk.text(false,true);
        if(mx!=null)fitted(c,mx,capX+60,309,10,valX-capX-66,MUTED);   // power / torque: this drive's peak between caption and value
    }
    /** 7DCT clutch temperatures (odd / even gears), Telemetry.clutchLevel colours; the card fills at red. */
    private void clutchCard(Canvas c,float x,float y,float w,float h){
        float[] t={clutchT(Telemetry.CLUTCH_ODD),clutchT(Telemetry.CLUTCH_EVEN)};
        boolean hot=Telemetry.clutchLevel(t[0])==2||Telemetry.clutchLevel(t[1])==2;
        panel(c,x,y,w,h,hot?D():PANEL,hot?D():LINE);box(c,x+10,y,x+53,y+2,hot?BG:BLUE);
        fitted(c,UiText.t("DCT 클러치"),x+10,y+20,13,w-20,hot?BG:MUTED);
        String[] n={UiText.t("홀수단"),UiText.t("짝수단")};
        for(int k=0;k<2;k++){float ty=y+50+k*30;int lv=Telemetry.clutchLevel(t[k]);
            text(c,n[k],x+10,ty,12,hot?BG:MUTED,false);
            text(c,Float.isNaN(t[k])?"—":Telemetry.format("%.0f",t[k]),x+70,ty,22,hot?BG:lv==1?AMBER:BLUE,true);}
        text(c,"°C",x+w-28,y+88,11,hot?BG:MUTED,false);
        if(Float.isNaN(t[0])&&Float.isNaN(t[1])&&ObdSchedule.otherTester(System.currentTimeMillis()))fitted(c,UiText.t("다른 OBD 장치와 겹침?"),x+10,y+88,9,w-50,MUTED);   // a HUD / scan tool on the port
    }
    /** Candidate names: never reused (A·B were the 22 01A6 pairs dropped in v1.17.10; 1·2·3 were shown for a day on 2026-12-04),
     *  so an owner's "C" means one thing. The next new candidate is F. */
    private static final String[] DCT_NAMES={"C","D","E"};
    /** DCT 잔량 후보 (Telemetry.dctCandidates, while DCT_LIFE_KNOWN is false): C / D / E odd · even, then the 16 raw words of
     *  22 01A7 that move (data bytes 5..20 and 39..54) four to a line, so an owner's photo beside a scanner tests any formula. */
    private void lifeCard(Canvas c,float x,float y,float w,float h){
        panel(c,x,y,w,h,PANEL,LINE);box(c,x+10,y,x+53,y+2,BLUE);
        fitted(c,UiText.t("DCT 잔량 후보"),x+10,y+18,12,w-20,MUTED);   // owners report the number nearest their scanner
        String[] v=Math.abs(frameTime-Telemetry.dctAt)<90000?Telemetry.dctCand:null;   // 30 s polls: three missed, blank. dctAt is elapsedRealtime like frameTime (car 12-07)
        for(int k=0;k<3;k++){float ty=y+31+k*12;text(c,DCT_NAMES[k],x+10,ty,10,MUTED,true);
            String s=v==null?"—":v[k];paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(11);
            text(c,s,x+w-12-NumText.width(s,paint),ty,11,BLUE,true);}
        if(v!=null)for(int k=0;k<4;k++){String r=v[3+k/2];int m=k%2*20;   // "WWWW WWWW WWWW WWWW WWWW …": 4 words = 19 characters
            fitted(c,(k%2==0?(k==0?"05 ":"39 "):"   ")+r.substring(m,m+19),x+10,y+66+k*10,8,w-20,MUTED);}
        else fitted(c,UiText.t(ObdSchedule.otherTester(System.currentTimeMillis())?"다른 OBD 장치와 겹침?":"값을 기다리는 중"),x+10,y+80,9,w-20,MUTED);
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
    private void drawCluster(Canvas c){
        float rpm=Math.max(0,Math.min(profile.maxRpm,numeric("엔진 RPM")));
        text(c,cue.shift?"SHIFT ↑":"SHIFT / LED",20,83,11,cue.shift?RED:MUTED,true);
        text(c,shiftTarget+" rpm",690,83,11,MUTED,true);
        for(int i=0;i<15;i++){
            int color=i<5?BLUE:i<10?0xffd0ebf8:RED;
            float x=155+i*35;
            boolean lit=cue.shift?(frameTime/250)%2==0:i<cue.leds;
            paint.setColor(T(lit?color:0xff252a2c));c.drawCircle(x,79,10,paint);
            if(lit){paint.setColor(T(0x70ffffff));c.drawCircle(x-2,76,3,paint);}
        }
        PowerCurve.Shade sh=PowerBand.active(profile.redline);   // RPM 바에 토크 농담: the same bar, shaded by the learned torque
        if(sh!=null)f1Strip.draw(c,sh,18,105,782,108,profile.maxRpm,rpm,Float.MAX_VALUE,T(BLUE),T(LINE),0,0);
        else{box(c,18,105,782,108,LINE);if(rpm>0)box(c,18,105,18+764*rpm/profile.maxRpm,108,BLUE);}
        ColdRpm.hbar(c,18,105,782,108,profile.maxRpm,5);ColdRpm.label(c,782,124,11,Paint.Align.RIGHT);   // 냉간 한계
        {String ln=PowerBand.barsNote(profile.redline);if(ln!=null)text(c,ln,18,124,11,MUTED,false);}   // under 100 %: why the bar is plain / how far it is
        // Central gear is the primary cue, like a single-seat race display.
        box(c,294,120,506,367,BLUE);
        centered(c,"E M S  G E A R",400,148,15,BG,true);
        String gear=value("현재 기어");
        {paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(184);float gw=paint.measureText(gear),sz=gw>190?184*190/gw:184;   // "M7" ran past the 212-wide box
            centered(c,gear,400,321-(184-sz)*0.36f,sz,BG,true);}
        centered(c,"i 3 0  P D",400,350,11,BG,true);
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
        button(c,"−",548,452,42,27,false,BLUE);
        text(c,UiText.t("목표 ")+shiftTarget+" rpm",604,471,12,BLUE,true);
        button(c,"+",740,452,42,27,false,BLUE);
    }
    private void drawDashboard(Canvas c){
        String[] names={"SPEED / km/h","ENGINE / rpm","EMS GEAR","ACCEL / %","BRAKE / bar"};
        for(int slot=0;slot<overviewLayout.count();slot++){
            int i=overviewLayout.signalAt(slot);boolean head=overviewLayout.headline(i);
            if((i==Telemetry.CLUTCH_ODD||i==Telemetry.DCT_LIFE_ODD)&&profile.trans==VehicleProfile.Trans.MT)continue;   // a 6MT has no clutch temperatures: the slot stays empty
            if(overviewLayout.grouped(i)){if(lpP())groupCard(c,i);}else overviewCard(c,i,head?names[slot]:UiText.t(Telemetry.LABELS[i]));   // grouped cards: whole, live
        }
    }
    private void groupCard(Canvas c,int i){
        float x=overviewLayout.left(i),y=overviewLayout.top(i),w=overviewLayout.width(i);
        if(i==Telemetry.CLUTCH_ODD){clutchCard(c,x,y,w,overviewLayout.height(i));return;}
        if(i==Telemetry.DCT_LIFE_ODD){lifeCard(c,x,y,w,overviewLayout.height(i));return;}
        panel(c,x,y,w,overviewLayout.height(i),PANEL,LINE);box(c,x+10,y,x+53,y+2,BLUE);
        if(i==Telemetry.POWER){
            fitted(c,UiText.t("출력 · 토크"),x+10,y+20,13,w-20,MUTED);
            for(int n=0;n<2;n++){
                float t=y+45+n*32;
                text(c,value(PREFIX[i+n]),x+10,t,22,BLUE,true);
                text(c,Telemetry.UNITS[i+n],x+w-10-36,t,11,MUTED,false);
                String mx=Telemetry.peak(i+n).text(true,true);if(mx!=null)fitted(c,mx,x+10,t+12,10,w-20,MUTED);   // this drive's peak; hold the card to clear it
            }
        }else if(i==Telemetry.TPMS_FL){
            fitted(c,UiText.t("타이어 공기압"),x+10,y+20,13,w-20,MUTED);
            String[] corners={"FL","FR","RL","RR"};
            for(int n=0;n<4;n++){
                float l=x+10+(n%2)*69,t=y+44+(n/2)*25;
                text(c,corners[n],l,t,10,MUTED,false);
                text(c,value(PREFIX[i+n]),l+20,t,20,BLUE,true);
                float tt=samples[Telemetry.TIRE_TEMP_FL+n].value;
                if(samples[Telemetry.TIRE_TEMP_FL+n].valid&&!Float.isNaN(tt))text(c,Fmt.f("%.0f°",tt),l+47,t,10,MUTED,false);
            }
            text(c,"psi",x+10,y+88,11,MUTED,false);
        }else{
            fitted(c,"TCS · ESC · ABS",x+10,y+20,13,w-20,MUTED);
            for(int n=0;n<3;n++){
                float t=y+43+n*22;Telemetry.Sample s=samples[i+n];
                text(c,UiText.t(Telemetry.LABELS[i+n]),x+10,t,12,MUTED,false);
                text(c,s.valid?(s.value==1?UiText.t(n==2?"경고":"꺼짐"):UiText.t("정상")):"—",x+66,t,16,s.valid&&s.value==1?D():Theme.current().calm(BLUE),true);   // TCS / ESC 1 = switched off, ABS 1 = warning lamp
            }
        }
    }
    private void overviewCard(Canvas c,int i,String title){
        float x=overviewLayout.left(i),y=overviewLayout.top(i),w=overviewLayout.width(i),h=overviewLayout.height(i);
        boolean head=overviewLayout.headline(i),ok=samples[i].valid&&!Float.isNaN(samples[i].value)&&!Float.isInfinite(samples[i].value);
        int style=overviewLayout.style(i),color=samples[i].changed?0xffe9f7ff:BLUE;
        if(spP()){panel(c,x,y,w,h,PANEL,LINE);box(c,x+10,y,x+53,y+2,head&&i==0?RED:BLUE);
            fitted(c,title,x+10,y+(head?18:22),head?11:13,w-20,MUTED);}
        if(stillLayer==RaceRenderer.STILL){   // the empty track or arc and the unit; what moves comes live over them
            if(style==1){float t=y+(head?59:64);box(c,x+10,t,x+w-10,t+7,LINE);}
            else if(style!=2){float cx=x+32,cy=y+(head?46:56),radius=head?17:23;paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(head?3:4);paint.setColor(T(LINE));
                rr.set(cx-radius,cy-radius,cx+radius,cy+radius);c.drawArc(rr,150,240,false,paint);paint.setStyle(Paint.Style.FILL);}
            if(!head)text(c,Telemetry.UNITS[i],x+10,y+85,11,MUTED,false);
            return;}
        boolean live=stillLayer==RaceRenderer.LIVE;
        String number=ok||i==8?value(PREFIX[i]):"—";   // the gear card: P / R / N come from the selector while the gear itself is not valid
        float lo=GaugeRenderer.min(i,Telemetry.UNITS[i]),hi=GaugeRenderer.max(i,Telemetry.UNITS[i]);
        // Unsupported gears keep the existing dash and have no gauge position.
        boolean position=ok&&(i!=8||(samples[i].value>=1&&samples[i].value<=7));
        float f=position?Math.max(0,Math.min(1,(Glide.bar(i,Telemetry.displayValue(i,samples[i].value))-lo)/(hi-lo))):0;   // the bar glides (Glide.bar), the number does not
        if(style==2){
            fittedNumber(c,number,x+10,y+(head?61:63),head?(i==0?35:38):32,w-20,color);
        }else if(style==1){
            fittedNumber(c,number,x+10,y+(head?48:54),head?28:29,w-20,color);
            float t=y+(head?59:64),b=t+7;
            if(!live)box(c,x+10,t,x+w-10,b,LINE);if(position)box(c,x+10,t,x+10+(w-20)*f,b,BLUE);
            if(lo<0){float zero=x+10+(w-20)*(-lo)/(hi-lo);stroke(c,zero,t-2,zero,b+2,MUTED,1);}
        }else{
            float cx=x+32,cy=y+(head?46:56),radius=head?17:23;
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(head?3:4);paint.setColor(T(LINE));
            RectF arc=rr;arc.set(cx-radius,cy-radius,cx+radius,cy+radius);if(!live)c.drawArc(arc,150,240,false,paint);
            if(position){paint.setColor(T(BLUE));c.drawArc(arc,150,KeyPath.arc(240*f),false,paint);}
            paint.setStyle(Paint.Style.FILL);
            if(position){double angle=Math.toRadians(150+240*f);stroke(c,cx,cy,cx+(float)Math.cos(angle)*(radius-6),cy+(float)Math.sin(angle)*(radius-6),WHITE,1.5f);paint.setColor(T(BLUE));c.drawCircle(cx,cy,2,paint);}
            fittedNumber(c,number,x+58,y+(head?54:66),head?26:28,w-68,color);
        }
        if(!head&&!live)text(c,Telemetry.UNITS[i],x+10,y+85,11,MUTED,false);
    }
}
