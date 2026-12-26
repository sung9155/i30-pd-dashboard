package com.i30pd.seconddisplay;

import com.veloster.vehicle.FloatSettings;
import com.veloster.vehicle.SettingsLayout;
import com.veloster.vehicle.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 설정 → 차 화면 (owner 12-10, 점검 3단계; 모드 테마 12-11): the car settings a phone can sensibly pick (the old 정비 · 차 설정 dialog's nine,
 * each a key the car's RemoteEdits takes), their names and values as the car's settings screen says them (테마: N, 레드, ...
 * not n, red), and the draft: the phone's changes only, over the car's values, as 소리 · 플로팅 (Draft). No Android: host-tested.
 */
public final class CarScreen {
    public static final String[] KEYS={"theme","mode_theme","mode_theme_eco","mode_theme_sport","mode_color","clock_12h","header_logo","header_logo_n","shift_target","redline","lyric_color","eco_coins","screen_fx"};
    /** 모드 색 as the car names it (owner 12-14, M4); 로고 = header_logo with header_logo_n, one row of three chips (M7). */
    public static final String[] NAMES={"테마","주행 모드 따라가기","ECO 테마","SPORT 테마","모드 색","시계","로고","N 로고","변속 목표","레드라인","음악 화면 색","에코 동전 소리","화면 전환 효과"};
    /** The heading over a key (null: under the one before). */
    public static final String[] HEADS={"색",null,null,null,null,"상단 바",null,null,"변속",null,"음악 화면","에코","기타"};
    /** 로고: 끔 · i30 PD · N (the car's 화면 옵션 → 상단 바 → 로고). */
    public static final String[] LOGOS=SettingsLayout.LOGOS;
    /** The 로고 chip for header_logo / header_logo_n (null = not said: off). */
    public static int logo(Object on,Object n){return !Boolean.TRUE.equals(on)?0:Boolean.TRUE.equals(n)?2:1;}
    public static final String[] LYRIC_COLORS={"앨범 아트","테마"};
    public static final int THEME=0,BOOL=1,RPM=2,CHOICE=3;

    public static int index(String k){for(int i=0;i<KEYS.length;i++)if(KEYS[i].equals(k))return i;return -1;}
    public static int kind(String k){return k.equals("theme")||k.startsWith("mode_theme_")?THEME:k.equals("shift_target")||k.equals("redline")?RPM:k.equals("lyric_size")||k.equals("lyric_color")?CHOICE:BOOL;}
    public static String[] choices(String k){return k.equals("lyric_size")?FloatSettings.row("float_lyric_size").names:k.equals("lyric_color")?LYRIC_COLORS:null;}
    /** The theme's name on the car's settings screen (unknown: the id). */
    public static String themeName(String id){for(int i=0;i<Theme.IDS.length&&i<SettingsLayout.THEME_NAMES.length;i++)if(Theme.IDS[i].equals(id))return SettingsLayout.THEME_NAMES[i];return id;}
    /** A value as the row shows it (null: the car has not said: 기본). */
    public static String show(String k,Object v){
        if(v==null&&k.equals("screen_fx"))return "끔";   // 화면 전환 효과: off until the car says (owner 12-18)
        if(v==null)return k.equals("mode_theme_eco")?themeName(Theme.ECO_DEFAULT):k.equals("mode_theme_sport")?themeName(Theme.SPORT_DEFAULT):"기본";   // 모드 테마's suggested pair until the car says
        switch(kind(k)){
            case THEME:return themeName(String.valueOf(v));
            case BOOL:return Boolean.TRUE.equals(v)?"켬":"끔";
            case RPM:{int r=v instanceof Number?((Number)v).intValue():0;return r<=0?"자동":String.format(java.util.Locale.US,"%,d rpm",r);}
            default:{String[] nm=choices(k);int i=v instanceof Number?((Number)v).intValue():-1;return i>=0&&i<nm.length?nm[i]:String.valueOf(v);}
        }
    }
    /** As Edits writes it; a car's number (it may come as 6500.0) as a whole one. */
    public static String js(Object v){return v instanceof Number?String.valueOf(((Number)v).intValue()):ApplyState.json(v);}

    private final Map<String,Object> ch=new TreeMap<String,Object>();
    public Object view(Map<String,Object> car,String k){return ch.containsKey(k)?ch.get(k):car.get(k);}
    public boolean changed(Map<String,Object> car,String k){return ch.containsKey(k)&&!js(ch.get(k)).equals(js(car.get(k)));}
    /** A change; back to the car's value is none. */
    public void put(Map<String,Object> car,String k,Object v){if(car.get(k)!=null&&js(v).equals(js(car.get(k))))ch.remove(k);else ch.put(k,v);}
    /** The car took them: gone. true: some went. */
    public boolean prune(Map<String,Object> car){boolean any=false;for(String k:new ArrayList<String>(ch.keySet()))if(!changed(car,k)){ch.remove(k);any=true;}return any;}
    /** key → value as sent, for ApplyState. */
    public Map<String,String> changes(Map<String,Object> car){prune(car);Map<String,String> m=new TreeMap<String,String>();for(Map.Entry<String,Object> e:ch.entrySet())m.put(e.getKey(),js(e.getValue()));return m;}
    public Object get(String k){return ch.get(k);}
    public List<String> keys(){return new ArrayList<String>(ch.keySet());}
    public boolean isEmpty(){return ch.isEmpty();}
    public void clear(){ch.clear();}
    /** "key\tvalue" lines (the value as sent: "n", true, 6500). */
    public String save(){StringBuilder b=new StringBuilder();for(Map.Entry<String,Object> e:ch.entrySet())b.append(e.getKey()).append('\t').append(js(e.getValue())).append('\n');return b.toString();}
    public void load(String s){
        ch.clear();if(s==null)return;
        for(String l:s.split("\n")){int t=l.indexOf('\t');if(t<=0)continue;String k=l.substring(0,t),v=l.substring(t+1).trim();if(index(k)<0)continue;
            int kd=kind(k);
            if(kd==THEME){if(v.length()>=2&&v.startsWith("\"")&&v.endsWith("\""))ch.put(k,v.substring(1,v.length()-1));}
            else if(kd==BOOL){if(v.equals("true")||v.equals("false"))ch.put(k,Boolean.valueOf(v));}
            else try{ch.put(k,Integer.valueOf(Integer.parseInt(v)));}catch(NumberFormatException e){/* a damaged line: dropped */}}
    }
}
