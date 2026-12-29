package com.veloster.vehicle;

import java.util.Map;

/**
 * 플로팅 설정 the phone may set on the car (RemoteEdits), as the dashboard's 플로팅 pane stores them (VehicleDash.loadFloat /
 * saveFloat): one SoundSettings.Row each. Plain Java, so the car's outlet and the host tests can use it: the names and
 * ranges are copies of FloatPanel's and FloatSkin's (Android drawing classes), and FloatSettingsTest (render) holds them
 * equal. The owner's rule: the floating window off and 내 앱's button hidden never together (wayBack).
 */
public final class FloatSettings {
    private FloatSettings(){}
    /** FloatPanel.SHAPE_NAMES (index = the shape; 0 = off), SIZE_NAMES, ALPHA_NAMES, GRAPH_NAMES, MAX_CELLS. */
    static final String[] SHAPES={"끔","카드","가로 띠","세로 띠","원형 게이지","캡슐","큰 값 + 목록","단수 중심","사선","계기 + 목록","변속등","얇은 띠","가로 막대","세로 막대","계기 묶음","RPM 막대","세로 단수","음악","세로 띠 + RPM","세로 캡슐","가사"},
        SIZES={"작게","보통","크게","아주 크게"},ALPHAS={"진하게","보통","연하게"},GRAPHS={"막대","선 그래프","칸 막대","숫자만"},
        SKINS={"기본","레이스","F1","레트로","80년대","HUD","8비트","카세트","야간","카드","화이트","순정"},DN={"자동","낮","밤"},
        LOOKS={"계기판 따라","낮·밤 색"};
    public static final int MAX_CELLS=7,WHITE=10;
    /** 단속 표시 칸 (FloatPanel.camSlot): -1 끔, 0..5 that cell, CAM_LAST the last cell shown (the default, any count). */
    public static final int CAM_LAST=6;
    static final int[] CAM_VALS={-1,0,1,2,3,4,5,CAM_LAST};
    static final String[] CAM_NAMES={"끔","1번 칸","2번 칸","3번 칸","4번 칸","5번 칸","6번 칸","맨 아래 칸"};
    /** 배율 (%): FloatPanel.SCALE_MIN, SCALE_MAX, SCALE_STEP. */
    public static final int SCALE_MIN=80,SCALE_MAX=150,SCALE_STEP=10;
    /** FloatPanel.CHOICES with their short names: the 가사 막대's list, and the first of a cell's. */
    static final int[] CHOICE_VALS={Telemetry.BOOST,2,Telemetry.INTAKE,Telemetry.BAT_VOLTAGE,9,7,0,Telemetry.AMBIENT,Telemetry.FUEL_LEVEL,
        Telemetry.ENGINE_LOAD,Telemetry.POWER,Telemetry.TORQUE,10,Telemetry.CLUTCH_ODD,Telemetry.CLUTCH_EVEN,Telemetry.DPF_SOOT,Telemetry.DPF_TEMP};
    static final String[] CHOICE_NAMES={"부스트","냉각수","흡기","배터리","페달","속도","RPM","외기온","연료","엔진 부하","출력","토크","브레이크","클러치 홀수","클러치 짝수","DPF 포집","DPF 온도"};
    /** 계산 값 (owner 12-10): what the dashboard works out itself, not one Telemetry signal: the 에코 screen's trip (economy over
     *  the last ~3 s and the trip, distance, fuel cost) and the drive's records (the last corner, the last 0-100). Saved like a
     *  signal; FloatPanel draws them. */
    public static final int ECO_NOW=2004,ECO_TRIP=2005,TRIP_KM=2006,FUEL_COST=2007,CORNER_SPEED=2008,CORNER_G=2009,ZERO100=2010;
    public static final int[] CALC={ECO_NOW,ECO_TRIP,TRIP_KM,FUEL_COST,CORNER_SPEED,CORNER_G,ZERO100};
    public static final String[] CALC_NAMES={"순간 연비","트립 연비","트립 거리","트립 연료비","코너 최저 속도","코너 최대 G","제로백"};
    public static boolean calc(int s){return s>=ECO_NOW&&s<=ZERO100;}
    public static String calcName(int s){return calc(s)?CALC_NAMES[s-ECO_NOW]:null;}
    /** 파워트레인 칸 (owner 12-11, FloatPanel draws them): 대기 단 (7DCT), both clutches' slip, the rpm one gear up · down, a 6MT's rev-match target. */
    public static final int READY=2022,SLIP2=2023,UPDN=2024,MATCH=2025;
    public static final int[] TRAIN={READY,SLIP2,UPDN,MATCH};
    public static final String[] TRAIN_NAMES={"대기 단","클러치 슬립","올림·내림","레브 매칭"};
    /** 배터리 종합 (owner 12-24, FloatPanel draws it): voltage, charge, current and temperature in one cell; only when picked. */
    public static final int BAT4=2030;
    /** A cell's choices (what the car takes from the phone): -1 자동, CHOICE_VALS, every other Telemetry signal (the car's
     *  chooser offers them by group, FloatPanel.group), the tyre pressure / temperature, DCT and 날씨 values, then CALC, the 파워트레인 칸 and 배터리 종합. */
    static final int[] CELL_VALS;static final String[] CELL_NAMES;
    static{
        int n=Telemetry.LABELS.length,k=0;int[] v=new int[1+n+4+CALC.length+TRAIN.length+1];String[] m=new String[v.length];
        v[k]=-1;m[k++]="자동";
        for(int i=0;i<CHOICE_VALS.length;i++){v[k]=CHOICE_VALS[i];m[k++]=CHOICE_NAMES[i];}
        for(int i=0;i<n;i++){boolean in=false;for(int c:CHOICE_VALS)in|=c==i;if(!in){v[k]=i;m[k++]=Telemetry.name(i);}}
        v[k]=2000;m[k++]="타이어 공기압";v[k]=2001;m[k++]="타이어 온도";v[k]=2002;m[k++]="DCT 클러치";v[k]=2021;m[k++]="날씨";   // FloatPanel.WX
        for(int i=0;i<CALC.length;i++){v[k]=CALC[i];m[k++]=CALC_NAMES[i];}
        for(int i=0;i<TRAIN.length;i++){v[k]=TRAIN[i];m[k++]=TRAIN_NAMES[i];}   // 파워트레인 칸 (12-11)
        v[k]=BAT4;m[k++]="배터리 종합";
        CELL_VALS=v;CELL_NAMES=m;
    }
    public static final SoundSettings.Row[] ROWS;
    static{
        java.util.List<SoundSettings.Row> l=new java.util.ArrayList<SoundSettings.Row>();
        l.add(c("float_shape","모양",SHAPES,null,0));l.add(b("float_hide_button","내 앱 버튼 숨김",1));
        l.add(new SoundSettings.Row("float_count","칸 수",SoundSettings.RANGE,1,MAX_CELLS,1,4,null,""));
        l.add(c("float_size","크기",SIZES,null,1));
        l.add(new SoundSettings.Row("float_scale","배율",SoundSettings.RANGE,SCALE_MIN,SCALE_MAX,SCALE_STEP,100,null,"%"));   // FloatPanel.scale
        l.add(c("float_alpha","투명도",ALPHAS,null,1));
        l.add(c("float_skin","색감",LOOKS,new int[]{-1,0},-1));l.add(c("float_dn","낮·밤",DN,null,2));
        l.add(c("float_skin_day","낮 색",SKINS,null,WHITE));l.add(c("float_skin_night","밤 색",SKINS,null,0));
        l.add(b("float_music_strip","음악 띠",0));if(SettingsLayout.POWER_ON)l.add(b("float_power_strip","파워 밴드 띠",0));
        l.add(c("float_lyric_bar","가사 막대",CHOICE_NAMES,CHOICE_VALS,0));   // FloatPanel.lyricBar: CHOICES (no 자동, no pseudo), RPM
        l.add(c("float_lyric_size","가사 글씨",SIZES,null,1));   // FloatPanel.lyricSize: 작게 · 보통 · 크게 · 아주 크게 (owner 12-10)
        l.add(c("float_cam_slot","단속 표시 칸",CAM_NAMES,CAM_VALS,CAM_LAST));
        for(int k=0;k<MAX_CELLS;k++)l.add(c("float_cell_"+k,"칸 "+(k+1),CELL_NAMES,CELL_VALS,-1));
        for(int k=0;k<MAX_CELLS;k++)l.add(c("float_graph_"+k,"칸 "+(k+1)+" 모양",GRAPHS,null,0));
        ROWS=l.toArray(new SoundSettings.Row[0]);
    }
    private static SoundSettings.Row b(String k,String n,int def){return new SoundSettings.Row(k,n,SoundSettings.BOOL,0,1,1,def,null,"");}
    private static SoundSettings.Row c(String k,String n,String[] names,int[] vals,int def){
        SoundSettings.Row r=new SoundSettings.Row(k,n,SoundSettings.CHOICE,vals==null?0:-1,vals==null?names.length-1:Integer.MAX_VALUE,1,def,names,"");r.vals=vals;return r;}
    public static SoundSettings.Row row(String key){if(key==null)return null;for(SoundSettings.Row r:ROWS)if(r.key.equals(key))return r;return null;}
    /** The owner's rule: a way back to the dashboard stays (the window on, or 내 앱's button shown). */
    public static boolean wayBack(Map<String,Object> m){
        return SoundSettings.get(m,row("float_shape"))!=0||SoundSettings.get(m,row("float_hide_button"))==0;
    }
    /** The dashboard's keepWayBack: 모양 끔 = 버튼 숨김 끔 (its defaults are 끔 + 숨김 켬; the window off shows the button). */
    public static void keepWayBack(Map<String,Object> m){
        if(SoundSettings.get(m,row("float_shape"))==0)m.put("float_hide_button",SoundSettings.box(row("float_hide_button"),0));
    }
    /** A phone edit: 모양 끔 brings the button back; 숨김 켬 with the window off is put back. False = refused (or changed with it: say why). */
    public static boolean put(Map<String,Object> m,SoundSettings.Row r,int v){
        Object was=m.get(r.key);m.put(r.key,SoundSettings.box(r,v));
        if(wayBack(m))return true;
        if(r.key.equals("float_shape"))keepWayBack(m);else m.put(r.key,was);
        return false;
    }
}
