package com.veloster.vehicle;

import java.util.HashMap;
import java.util.Map;

/**
 * 12-11 실차 재현 (테마 동기화): the car's saved theme was 그라파이트 yet the screen was orange. The orange was exactly the
 * SPORT 모드 색 accent (ff5a36 / 3a160c) over 그라파이트, not another theme: 모드 색 was on and the car in SPORT. Checks:
 * a phone theme edit waits for 0 km/h, then the shown theme is the saved one (VehicleDash.applySynced selects it); 모드 색
 * paints the SPORT accent over the chosen theme (the 12-11 orange); with 주행 모드 따라가기 on the mode's theme wins over
 * 모드 색 (owner 12-11 order: 모드 테마 > 모드 색 > 고른 테마); the phone, following the car, shows the same colours.
 */
public final class ThemeSyncTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static final class Car implements RemoteEdits.Car {
        float speed;final Map<String,Object> prefs=new HashMap<String,Object>();final Map<String,String> st=new HashMap<String,String>();
        public float speed(){return speed;}public float odo(){return 52000;}public int today(){return 20261211;}public long now(){return 1765440000000L;}
        public MaintItems.Store store(){return new MaintItems.Store(){public String get(String k){String v=st.get(k);return v==null?"":v;}public void put(String k,String v){st.put(k,v);}};}
        public Object pref(String k){return prefs.get(k);}
        public long prefAt(String k){return 0;}
        /** As VehicleDash's: saved, then applySynced puts the saved theme on screen (Theme.select). */
        public void apply(Map<String,Object> v,Map<String,Long> a){prefs.putAll(v);Theme.select((String)prefs.get("theme"));}
        public void notice(String t){}
        public String backupJson(){return "{}";}
        public void restore(Map<String,Object> j){}
    }
    private static final int ACCENT=0xffa4d9ef,SPORT=0xffff5a36;
    public static void main(String[] args){
        com.veloster.i18n.UiText.configure("ko","ko");
        Theme.select("n");Theme.show(null);Theme.mode(-1);Theme.modeThemeOn=false;
        Car car=new Car();car.prefs.put("theme","n");car.speed=50;
        String a=RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":1,\"at\":1765440000000,\"key\":\"theme\",\"v\":\"graphite\"}",car);
        check(a!=null&&a.contains("waiting")&&"n".equals(Theme.chosen().id),"driving: the phone's theme waits");
        RemoteEdits.tick(car);check("n".equals(Theme.chosen().id),"still driving: nothing yet");
        car.speed=0;RemoteEdits.tick(car);
        check("graphite".equals(car.prefs.get("theme"))&&"graphite".equals(Theme.current().id),"0 km/h: saved and shown together");
        Theme g=Theme.current();int own=g.map(ACCENT);
        check(own==g.accent,"그라파이트 accent while no drive-mode colour");
        // 12-11: 모드 색 on, SPORT, 주행 모드 따라가기 off -> graphite with the SPORT accent (the orange seen)
        Theme.mode(1);Theme.show(Theme.forMode(1));
        check(Theme.current()==g&&Theme.current().map(ACCENT)==SPORT,"모드 색 · SPORT: the orange over 그라파이트 (the 12-11 screen)");
        // 주행 모드 따라가기 on: SPORT's theme, its own accent; 모드 색 does not paint over it
        Theme.modeThemeOn=true;Theme.show(Theme.forMode(1));Theme r=Theme.current();
        check("red".equals(r.id)&&r.map(ACCENT)==r.accent&&r.map(ACCENT)!=SPORT,"모드 테마 > 모드 색: SPORT's theme in its own accent");
        Theme.mode(0);Theme.show(Theme.forMode(0));
        check(Theme.current()==g&&Theme.current().map(ACCENT)==own,"NORMAL: the chosen 그라파이트 again");
        Theme.modeThemeOn=false;Theme.mode(1);Theme.show(Theme.forMode(1));
        check(Theme.current().map(ACCENT)==SPORT&&Theme.chosen()==g,"따라가기 off: back to 모드 색 over 그라파이트, the choice kept");
        // the phone following the car (차량 설정 따르기): the same colours in the same mode
        {RemoteConfig c=new RemoteConfig();java.util.Map<String,Object> m=new java.util.TreeMap<String,Object>();m.put("engine_sound_kind",2);c.merge(m,true);check(c.car.get("engine_sound_b_i4_pops").equals(35),"a car from before: the page's");
            m.put("engine_sound_b_i4_pops",200);c.merge(m,true);check(c.car.get("engine_sound_b_i4_pops").equals(200),"a car that says it");c.merge(new java.util.TreeMap<String,Object>(),true);check(c.car.isEmpty(),"no synthesizers: none added");}
        RemoteConfig cfg=new RemoteConfig();Map<String,Object> v=new HashMap<String,Object>(car.prefs);v.put("mode_color",Boolean.TRUE);cfg.merge(v,true);
        Telemetry.Sample sport=new Telemetry.Sample(1,true,false,true,false,0);
        Theme.select("n");Theme.mode(-1);Theme.show(null);
        cfg.apply(true,"rose",true);cfg.mode(sport);
        check("graphite".equals(Theme.current().id)&&Theme.current().map(ACCENT)==SPORT,"phone: 그라파이트 with the SPORT 모드 색, as the car");
        v.put("mode_theme",Boolean.TRUE);cfg.merge(v,true);cfg.apply(true,"rose",true);cfg.mode(sport);
        check("red".equals(Theme.current().id)&&Theme.current().map(ACCENT)==Theme.current().accent,"phone: 모드 테마 wins over 모드 색, as the car");
        Theme.show(null);Theme.mode(-1);Theme.modeThemeOn=false;Theme.select("n");
        System.out.println("PASS ThemeSyncTest "+checks+" checks");
    }
}
