package com.veloster.vehicle;

import com.veloster.i18n.UiText;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/** The head unit's screen settings (CarOutlet cfg lines) put where the shared drawing reads them, as VehicleDash does on the
 *  car. Two groups the phone can follow or not: look (테마, 모드 테마, 모드 색, 차 색, 8비트 하늘) and units · display (the rest). The
 *  last settings received are kept (line(), saved by the app) and used while the head unit is away. The torque unit is not
 *  here: the hello carries it and the values are decoded with it (RemoteState.torque). In this package for the drawing's
 *  package-private switches. Plain Java: host-tested. */
public final class RemoteConfig {
    {CircuitCluster.phone=true;}   // this is the phone: 서킷 without the switch and 랩 기록
    /** What the head unit sent last (its keys, CarOutlet.SYNC). */
    public final Map<String,Object> car=new TreeMap<String,Object>();
    public boolean modeColor,clock12,speedCal;public int shiftTarget,speedCalSamples;public float speedCalRatio=Float.NaN;
    public final OverviewLayout overview=new OverviewLayout();
    private String ratios;

    /** A cfg line's values: all (full) or only what changed (null: back to its default). */
    public void merge(Map<String,Object> v,boolean full){
        if(full)car.clear();
        if(v!=null)for(Map.Entry<String,Object> e:v.entrySet())if(e.getValue()==null)car.remove(e.getKey());else car.put(e.getKey(),e.getValue());
        if(car.containsKey(SynthSet.KIND.key))SynthSet.pagePops(car);   // a car from before its own 팝 빈도 default sends none: it plays the page's
    }
    /** The kept settings as one cfg line (CarOutlet's own format), for the app to save. */
    public String line(){return CarOutlet.cfgLine(car,null);}

    /** look / units: the car's, or this phone's own (its theme; the rest at the dashboard's defaults). */
    public void apply(boolean look,String ownTheme,boolean units){
        Map<String,Object> l=look?car:Collections.<String,Object>emptyMap(),u=units?car:Collections.<String,Object>emptyMap();
        CarModel.use(s(car,"car_product","pd_kr"));CarSense.remote(s(car,CarSense.SENT,null));   // the car's model (its logo, boost or load): an older car sends none, the PD
        CarModel.iconPick=s(car,"car_icon","");   // 앱 아이콘 picked in the car, for its update card; an older car sends none: i30
        {Object g=car.get(GearRatios.KEY);if(g instanceof String&&!g.equals(ratios)){ratios=(String)g;CarEngine.stats.ratios.restore(ratios,ratios.substring(0,Math.max(0,ratios.indexOf(':'))));}}   // 배운 기어비, not from an i30 PD
        Theme.select(look&&car.get("theme") instanceof String?(String)car.get("theme"):ownTheme);
        CarPaint.select(s(l,"car_paint","blue"));Weather.selectSky(s(l,"sky_8bit","auto"));modeColor=b(l,"mode_color");
        Theme.modeThemeOn=b(l,"mode_theme");Theme.ecoTheme=s(l,"mode_theme_eco",Theme.ECO_DEFAULT);Theme.sportTheme=s(l,"mode_theme_sport",Theme.SPORT_DEFAULT);   // 모드 테마: the car's, only while following its look
        PlatePixels.wide=s(l,PlatePixels.WIDE_KEY,"");PlatePixels.narrow=s(l,PlatePixels.NARROW_KEY,"");   // the owner's plates (blank: i30 PD)
        RpmText.set(i(u,"rpm_step",RpmText.DEFAULT));Telemetry.setGradeUnit(i(u,"grade_unit",0));clock12=b(u,"clock_12h");PitRenderer.headerLogo=b(u,"header_logo");PitRenderer.headerLogoN=b(u,"header_logo_n");
        shiftTarget=i(car,"shift_target",0);FloatPanel.shiftTarget=RemoteState.shiftTarget=shiftTarget;VehicleProfile.setRedline(i(u,"redline",0));   // the target: the car's, whatever is followed, as the looks below (F1's − / + on the phone set it)
        // 넘긴 하위 페이지 (owner 12-13): the car's, whatever is followed (a look, not a unit; the phone's taps write car too: Board.lookSet)
        for(int sc:PitRenderer.LOOK_SCREENS)PitRenderer.look(sc,i(car,PitRenderer.lookKey(sc),0));
        MusicCluster.lyricSize=LyricLayout.clean(i(u,"lyric_size",1));   // 음악 화면 가사 글씨 (owner 12-10)
        // 가사 싱크 (owner 12-12, 12-30): the car's, whatever is followed, once it has sent it (an edit here goes to the car whole:
        // from a list without the car's tracks it wiped them). A car from before 모든 곡 sends no ALL_KEY: none here either
        {Object ls=car.get(LyricSync.KEY);if(ls instanceof String)LyricSync.load((String)ls);}
        LyricSync.allOn=car.get(LyricSync.ALL_KEY) instanceof Number;LyricSync.setAll(i(car,LyricSync.ALL_KEY,0));
        AlbumColor.on=i(u,"lyric_color",0)!=1;   // 음악 화면 색: 0 앨범 아트, 1 테마 (owner 12-10)
        LambdaCluster.downAlways=b(u,"lambda_down_always");EcoCluster.l100=b(u,"eco_l100");EcoCluster.coins=b(car,"eco_coins");EcoCluster.vsAvg=b(car,"eco_vsavg");EcoCluster.goal=EcoCluster.goalOk(i(car,"eco_goal",0));
        speedCal=b(u,"speed_cal");speedCalSamples=i(u,"speed_cal_samples",0);
        Object r=u.get("speed_cal_ratio");speedCalRatio=r instanceof Number?((Number)r).floatValue():Float.NaN;
        UiText.configure(UiText.selection(s(u,"language","auto")),java.util.Locale.getDefault().getLanguage());
        for(int k=0;k<Telemetry.LABELS.length;k++){int st=i(u,"overview_style_"+k,2);try{overview.style(k,st<0||st>2?2:st);}catch(IllegalArgumentException e){/* not a card */}}
        overview.load(s(car,OverviewLayout.KEY,""));   // 조망 맞춤 (owner 12-13): the car's, whatever is followed (the phone's edits write car too, as the looks)
        for(int k=0;k<Tiles.KEYS.length;k++)for(int j=0;j<Tiles.picked[k].length;j++)Tiles.picked[k][j]=i(u,Tiles.key(k,j),-1);
        VirtualDyno.configure(i(u,"dyno_mass",0),i(u,"dyno_k",VirtualDyno.K_DEFAULT),s(u,"dyno_sheet",""),s(u,"dyno_pin","0"));   // 휠 다이노 (12-11)
    }
    /** The head unit's taxi meter (a taxi line, Frame.taxi) into the 택시 screen: shown as counted there, never counted here. */
    public static void taxi(Map<String,Object> v){if(v!=null)ClusterRenderer.TAXI.restore(v);}
    /** Each frame: 모드 테마 and 모드 색 (the drive mode's theme, its accent) when the car's are on, as VehicleDash.modeLook. */
    public void mode(Telemetry.Sample s){mode(s,false);}
    /** own: 모드 색 on this page whatever the car's setting (칸 배치's 모드별 색상, owner 12-23). */
    public void mode(Telemetry.Sample s,boolean own){int m=s!=null&&s.valid?(int)s.value:-1;Theme.mode(modeColor||own?m:-1);Theme.show(Theme.forMode(m));}

    private static String s(Map<String,Object> m,String k,String d){Object v=m.get(k);return v instanceof String?(String)v:d;}
    private static boolean b(Map<String,Object> m,String k){return Boolean.TRUE.equals(m.get(k));}
    private static int i(Map<String,Object> m,String k,int d){Object v=m.get(k);return v instanceof Number?((Number)v).intValue():d;}
}
