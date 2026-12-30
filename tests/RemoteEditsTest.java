import com.veloster.vehicle.CarOutlet;
import com.veloster.vehicle.FuelCheck;
import com.veloster.vehicle.MaintItems;
import com.veloster.vehicle.RemoteEdits;
import com.veloster.vehicle.SettingsBackup;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 세컨드 디스플레이 편집 on the head unit (RemoteEdits): checked as manual entry is, the later edit wins per item, records
 *  merge and save at once, settings wait for 0 km/h and go in together; the records line the phone reads first. */
public final class RemoteEditsTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static final class Car implements RemoteEdits.Car {
        float speed=0,odo=52000;final Map<String,String> st=new HashMap<String,String>();final Map<String,Object> prefs=new HashMap<String,Object>();
        final Map<String,Long> at=new HashMap<String,Long>();int applies;String notice;
        public float speed(){return speed;}public float odo(){return odo;}public int today(){return 20261207;}public long now(){return 1765000000000L;}
        public MaintItems.Store store(){return new MaintItems.Store(){public String get(String k){String v=st.get(k);return v==null?"":v;}public void put(String k,String v){st.put(k,v);}};}
        public Object pref(String k){return prefs.get(k);}
        public long prefAt(String k){Long a=at.get(k);return a==null?0:a;}
        public void apply(Map<String,Object> v,Map<String,Long> a){applies++;prefs.putAll(v);at.putAll(a);}
        public void notice(String t){notice=t;}
        Map<String,Object> restored;
        public String backupJson(){return SettingsBackup.toJson("t","2026-12-08 10:00",java.util.Collections.<String,Map<String,?>>singletonMap("pit_vehicle_ui",prefs));}
        public void restore(Map<String,Object> j){restored=j;}
    }
    static Map<String,Object> ack(String l){check(l!=null,"an answer");Map<String,Object> m=SettingsBackup.parseJson(l);check("edit".equals(m.get("ack")),"an edit answer: "+l);return m;}
    static String state(String l){return (String)ack(l).get("state");}
    static int audio(Car car,int id,long at,int v){String l=RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":"+id+",\"at\":"+at+",\"key\":\"audio_look\",\"v\":"+v+"}",car);
        check(l==null,"카오디오's pick is taken: "+l);RemoteEdits.tick(car);return (Integer)car.prefs.get("audio_look");}
    public static void main(String[] a){
        // 카오디오 from any phone app (12-26): deck and lights go in, whatever the number's size; the displays stay the car's
        {Car c=new Car();c.prefs.put("audio_look",0|1<<3|2<<15);c.prefs.put("audio_own",5);
         check(audio(c,1,100,4|2<<3|4<<15)==(4|1<<3|6<<15),"the phone's deck and light, not its display: "+c.prefs.get("audio_look"));
         check(audio(c,2,200,5|4<<18)==(5|1<<3|2<<15|4<<18)&&Integer.valueOf(5).equals(c.prefs.get("audio_own")),"a number past 20000 too; the decks' own displays untouched");
         for(int v:new int[]{-1,1<<21,1<<26})check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":3,\"at\":300,\"key\":\"audio_look\",\"v\":"+v+"}",c)).equals("refused"),"out of range "+v);
         check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":4,\"at\":300,\"key\":\"audio_own\",\"v\":0}",c)).equals("refused"),"audio_own is not the phone's");
         check(!RemoteEdits.line(c,CarOutlet.SYNC).contains("audio_own"),"nor sent to it");}
        com.veloster.i18n.UiText.configure("ko","ko");   // not the PC's language (an English CI runner read "Engine oil" for 엔진오일)
        StringBuilder deep=new StringBuilder("{\"cfg\":");for(int i=0;i<50000;i++)deep.append('[');
        try{SettingsBackup.parseJson(deep.toString());check(false,"too deep: refused");}catch(IllegalArgumentException e){/* refused, no StackOverflowError */}
        Car car=new Car();
        // 정비: saved at once, even while driving; the empty fields keep the car's (nothing deleted)
        car.speed=60;
        MaintItems.Rec r=new MaintItems.Rec();r.km=40000;r.date=20250101;r.everyKm=8000;MaintItems.save(car.store(),MaintItems.Id.OIL,r);
        car.st.put("maint_oil_at","1000");
        String l=RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":1,\"at\":2000,\"maint\":\"oil\",\"km\":50000,\"date\":20261201}",car);
        check(state(l).equals("saved"),"a record saves while driving: "+l);
        MaintItems.Rec now=MaintItems.load(car.store(),MaintItems.Id.OIL);
        check(now.km==50000&&now.date==20261201&&now.everyKm==8000,"merged: the phone's km and date, the car's interval kept");
        check(car.notice!=null&&car.notice.contains("엔진오일"),"the dashboard's notice line: "+car.notice);
        check(car.st.get("maint_oil_at").equals("2000"),"the edit's time kept for the next conflict");
        com.veloster.i18n.UiText.configure("en","en");
        RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":90,\"at\":2000,\"maint\":\"oil\",\"km\":50000}",car);
        check(car.notice.startsWith("Phone service record: ")&&!car.notice.contains("엔진"),"the notice in English: "+car.notice);
        com.veloster.i18n.UiText.configure("ko","ko");
        // conflict: an edit made before the car's own last change loses, the car's value stays
        l=RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":2,\"at\":1500,\"maint\":\"oil\",\"km\":45000}",car);
        check(state(l).equals("older")&&MaintItems.load(car.store(),MaintItems.Id.OIL).km==50000,"older edit: the car wins: "+l);
        // refusals, as manual entry
        l=RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":3,\"at\":3000,\"maint\":\"air\",\"km\":60000}",car);
        check(state(l).equals("refused")&&((String)ack(l).get("why")).contains("계기판"),"km above the odometer: "+l);
        l=RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":4,\"at\":3000,\"maint\":\"tire_replace\",\"dot\":6025}",car);
        check(state(l).equals("refused")&&((String)ack(l).get("why")).contains("DOT"),"a DOT week that is not one: "+l);
        l=RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":5,\"at\":3000,\"maint\":\"tire_replace\",\"dot\":5226}",car);
        check(state(l).equals("refused"),"a DOT week still to come: "+l);
        l=RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":6,\"at\":3000,\"maint\":\"tire_replace\",\"dot\":1224}",car);
        check(state(l).equals("saved")&&MaintItems.load(car.store(),MaintItems.Id.TIRE_REPLACE).dot==1224,"a good DOT saves");
        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":7,\"at\":3000,\"maint\":\"wiper\",\"date\":20270101}",car)).equals("refused"),"a date to come");
        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":8,\"at\":3000,\"maint\":\"wiper\",\"date\":20261341}",car)).equals("refused"),"not a date");
        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":9,\"at\":3000,\"maint\":\"warp\"}",car)).equals("refused"),"unknown item");
        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":10,\"at\":3000,\"key\":\"speed_cal_ratio\",\"v\":1.1}",car)).equals("refused"),"learned values stay the car's");
        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":11,\"at\":3000,\"key\":\"cluster_screen\",\"v\":3}",car)).equals("refused"),"not a synced setting");
        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":12,\"at\":3000,\"key\":\"theme\",\"v\":\"warp\"}",car)).equals("refused"),"unknown theme");
        car.prefs.put("clock_12h",false);
        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":13,\"at\":3000,\"key\":\"clock_12h\",\"v\":7}",car)).equals("refused"),"wrong type");
        // settings: wait while driving, go in together at 0 km/h
        car.speed=60;
        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":20,\"at\":3000,\"key\":\"theme\",\"v\":\"red\"}",car)).equals("waiting"),"driving: waits");
        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":21,\"at\":3000,\"key\":\"clock_12h\",\"v\":true}",car)).equals("waiting"),"driving: waits");
        check(RemoteEdits.tick(car).isEmpty()&&car.applies==0&&RemoteEdits.pending(),"nothing applied while moving");
        car.speed=0;
        List<String> done=RemoteEdits.tick(car);
        check(done.size()==2&&state(done.get(0)).equals("applied")&&car.applies==1,"stopped: both at once, one restart");
        check("red".equals(car.prefs.get("theme"))&&Boolean.TRUE.equals(car.prefs.get("clock_12h"))&&car.prefAt("theme")==3000,"values and their edit times");
        check(!RemoteEdits.pending()&&RemoteEdits.tick(car).isEmpty(),"done");
        // parked: no wait (null now, tick answers this same moment)
        check(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":22,\"at\":4000,\"key\":\"mode_color\",\"v\":true}",car)==null&&state(RemoteEdits.tick(car).get(0)).equals("applied"),"parked: at once");
        // 플로팅 배율 (12-09): an int in the car's settings, as loadFloat reads it (FloatService.startIfOn takes it in place)
        check(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":24,\"at\":4000,\"key\":\"float_scale\",\"v\":130}",car)==null&&state(RemoteEdits.tick(car).get(0)).equals("applied")
            &&Integer.valueOf(130).equals(car.prefs.get("float_scale")),"플로팅 배율 from the phone: "+car.prefs.get("float_scale"));
        check(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":25,\"at\":4000,\"key\":\"float_scale\",\"v\":87}",car)==null&&state(RemoteEdits.tick(car).get(0)).equals("applied")
            &&Integer.valueOf(87).equals(car.prefs.get("float_scale")),"a dragged 배율 (1 %) as it is: "+car.prefs.get("float_scale"));
        // a setting the car changed later wins
        car.at.put("theme",9000L);
        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":23,\"at\":5000,\"key\":\"theme\",\"v\":\"n\"}",car)).equals("older")&&"red".equals(car.prefs.get("theme")),"car's later theme stays");
        // review 2026-12-08: a phone record starts the reminders over, as manual entry does (MaintJudge.recorded)
        car.st.put("maint_air_band","2");car.st.put("maint_air_told","20261101");
        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":40,\"at\":6000,\"maint\":\"air\",\"km\":51000}",car)).equals("saved")
            &&"0".equals(car.st.get("maint_air_band"))&&"0".equals(car.st.get("maint_air_told")),"reminder band reset: "+car.st.get("maint_air_band"));
        // a key the car never set: its type is the key's, not anything (a String redline threw at every dashboard start)
        check(car.pref("redline")==null&&state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":41,\"at\":6000,\"key\":\"redline\",\"v\":\"x\"}",car)).equals("refused"),"redline as text");
        // 카오디오's pick is 21 bits: the walnut and amber decks' light and display are over the 20000 the other numbers stop at
        String au=RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":45,\"at\":6000,\"key\":\"audio_look\",\"v\":2097151}",car);check(au==null||!state(au).equals("refused"),"audio_look, every bit: "+au);
        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":46,\"at\":6000,\"key\":\"audio_look\",\"v\":2097152}",car)).equals("refused"),"audio_look past its bits");
        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":47,\"at\":6000,\"key\":\"analog_look\",\"v\":20001}",car)).equals("refused"),"another look: as before");
        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":42,\"at\":6000,\"key\":\"shift_target\",\"v\":true}",car)).equals("refused"),"shift_target as yes/no");
        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":43,\"at\":6000,\"key\":\"tile_race_0\",\"v\":1.5}",car)).equals("refused"),"a tile as a fraction");

        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":44,\"at\":6000,\"key\":\"car_paint\",\"v\":7}",car)).equals("refused"),"a never-set text setting as a number: refused, no throw");
        int before=car.applies;
        check(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":45,\"at\":6000,\"key\":\"redline\",\"v\":6500}",car)==null&&state(RemoteEdits.tick(car).get(0)).equals("applied")&&car.applies==before+1,"redline as a number goes in");
        // the same edit again (its answer lost with the link, the phone resent it): answered, not applied twice
        check(state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":45,\"at\":6000,\"key\":\"redline\",\"v\":6500}",car)).equals("applied")&&RemoteEdits.tick(car).isEmpty()&&car.applies==before+1,"resent: not again");
        // a name with a line break stays on one answer line
        String nl=RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":46,\"at\":6000,\"maint\":\"wa\\nrp\"}",car);
        check(nl.indexOf('\n')<0&&state(nl).equals("refused"),"one line: "+nl);
        // the line the phone reads first
        Map<String,Object> m=SettingsBackup.parseJson(RemoteEdits.line(car,CarOutlet.SYNC));
        @SuppressWarnings("unchecked") Map<String,Object> items=(Map<String,Object>)m.get("items"),oil=(Map<String,Object>)items.get("oil");
        check(((Number)m.get("odo")).intValue()==52000&&((Number)oil.get("km")).intValue()==50000&&((Number)oil.get("at")).longValue()==2000,"records, odometer, change times");
        @SuppressWarnings("unchecked") Map<String,Object> at=(Map<String,Object>)m.get("at");
        check(((Number)at.get("theme")).longValue()==9000,"settings' change times");
        // the same line from a copy (the car builds it off the main thread)
        final Car live=car;check(RemoteEdits.line(new RemoteEdits.Reads(){public float odo(){return live.odo();}public int today(){return live.today();}public MaintItems.Store store(){return live.store();}
            public long prefAt(String k){return live.prefAt(k);}},CarOutlet.SYNC,FuelCheck.shared().line()).equals(RemoteEdits.line(car,CarOutlet.SYNC)),"the same line");
        // the outlet: an edit is queued for the main thread, its answer goes out through reply()
        check(CarOutlet.command("{\"cmd\":\"edit\",\"id\":30,\"at\":1,\"key\":\"theme\",\"v\":\"n\"}")==null&&CarOutlet.editCmds.size()==1,"queued, answered later");
        System.out.println("PASS RemoteEditsTest: conflict, refusal, wait until stopped, merge, records line");
    }
}
