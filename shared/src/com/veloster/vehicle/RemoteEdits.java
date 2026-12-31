package com.veloster.vehicle;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * 세컨드 디스플레이 편집 (protocol 5): 정비 기록 and the synced screen settings (CarOutlet.SYNC) edited on the phone, even while
 * away from the car, sent here as {"cmd":"edit","id":n,"at":ms,...} lines.
 * <ul>
 * <li>Checked like manual entry: a record km above the odometer, a DOT week that is not one, a date to come, an unknown item
 *  or setting, a value of the wrong type are refused, with the reason.</li>
 * <li>The later edit wins, per item: an edit made before the car's own last change of that item is answered with the car's
 *  value ("older").</li>
 * <li>Records merge: fields the phone left empty keep the car's, so nothing is ever deleted. They save at once.</li>
 * <li>Settings change how the screen looks: they wait for 0 km/h, then go in together (Car.apply).</li>
 * </ul>
 * Replies {"ack":"edit","id":n,"state":"saved"|"applied"|"waiting"|"older"|"refused","what":"..","why":".."} go back through
 * CarOutlet.reply. The car's side of the conversation: {"maint":1,...} (line()), its records, the odometer and when each item
 * and setting last changed, sent before any edit is taken. Main thread only (VehicleDash.editsOut). No Android: host-tested.
 */
public final class RemoteEdits {
    private RemoteEdits(){}
    public static final int MAINT=1;
    /** What line() needs: in the car's app a copy taken on the main thread, read by the thread that builds the text. */
    public interface Reads {
        float odo();int today();
        MaintItems.Store store();
        /** When the setting last changed on the car, wall ms (0: not known, older than any edit). */
        long prefAt(String key);
    }
    /** What the edits need from the head unit. */
    public interface Car extends Reads {
        float speed();long now();
        /** The setting's value now (null: never set, the default). */
        Object pref(String key);
        /** The waiting settings, together, with the time each was edited; then the dashboard shows them (it restarts). */
        void apply(Map<String,Object> values,Map<String,Long> at);
        /** One line on the dashboard: what came from the phone. */
        void notice(String text);
        /** 차 설정 백업: every setting as the USB export writes it (SettingsBackup.toJson). */
        String backupJson();
        /** 되돌리기: a backup imported as the USB import does (files written, the app started again). */
        void restore(Map<String,Object> json);
    }
    /** Settings the phone may not set: what the car learned (the speed calibration's numbers) and the language (another file). */
    static boolean editable(String k){return CarOutlet.synced(k)&&!k.equals("speed_cal_ratio")&&!k.equals("speed_cal_samples")&&!k.equals("language");}

    private static final Map<String,Object> waiting=new TreeMap<String,Object>();
    private static final Map<String,Long> waitingAt=new TreeMap<String,Long>();
    private static final Map<String,Integer> waitingId=new TreeMap<String,Integer>();

    /** One edit line; the reply line. */
    @SuppressWarnings("unchecked")
    public static String edit(String line,Car car){
        Map<String,Object> m;
        try{m=SettingsBackup.parseJson(line);}catch(IllegalArgumentException e){return ack(-1,"refused","","JSON 아님");}
        int id=i(m.get("id"),-1);long at=m.get("at") instanceof Number?((Number)m.get("at")).longValue():0;
        if(m.get("maint") instanceof String)return maint(id,at,(String)m.get("maint"),m,car);
        if(m.get("key") instanceof String)return setting(id,at,(String)m.get("key"),m.get("v"),car);
        if(Boolean.TRUE.equals(m.get("backup")))return "{\"ack\":\"edit\",\"id\":"+id+",\"state\":\"backup\",\"what\":\"\",\"why\":\"\",\"backup\":"
            +car.backupJson().replace("\r","").replace("\n","")+"}";   // one line (its strings hold no raw line break)
        if(m.get("restore") instanceof Map)return restore(id,(Map<String,Object>)m.get("restore"),car);
        return ack(id,"refused","","대상 없음");
    }
    /** At 0 km/h the waiting settings go in; the replies for them (empty while moving or when none wait). */
    public static List<String> tick(Car car){
        List<String> out=new ArrayList<String>();
        if(restoring!=null&&parked(car.speed())){Map<String,Object> j=restoring;restoring=null;out.add(ack(restoringId,"applied","설정 되돌리기",""));
            car.notice(com.veloster.i18n.UiText.t("폰 설정 되돌리기"));car.restore(j);return out;}   // the app starts again: the rest waits for that
        if(waiting.isEmpty()||!parked(car.speed()))return out;
        Map<String,Object> v=new TreeMap<String,Object>(waiting);Map<String,Long> a=new TreeMap<String,Long>(waitingAt);
        for(Map.Entry<String,Integer> e:waitingId.entrySet())out.add(ack(e.getValue(),"applied",e.getKey(),""));
        waiting.clear();waitingAt.clear();waitingId.clear();
        car.notice(String.format(Locale.US,com.veloster.i18n.UiText.t("폰 설정 적용 · %d개"),v.size()));
        car.apply(v,a);
        return out;
    }
    public static boolean pending(){return !waiting.isEmpty()||restoring!=null;}
    private static Map<String,Object> restoring;private static int restoringId;
    /** 되돌리기: checked as the USB import checks a file (a settings object; unknown keys are ignored there), then at 0 km/h. */
    private static String restore(int id,Map<String,Object> json,Car car){
        try{SettingsBackup.imported(json,new TreeMap<String,Map<String,?>>());}catch(IllegalArgumentException e){return ack(id,"refused","설정 되돌리기","형식 오류");}
        restoring=json;restoringId=id;
        return parked(car.speed())?null:ack(id,"waiting","설정 되돌리기","정차 시 적용");
    }
    static boolean parked(float kmh){return Float.isNaN(kmh)?!ObdOnly.unsure():kmh<1;}   // as 정비's manual entry (MaintDialogs.parked): no speed signal
    // (ACC, the engine off) counts as stopped, or an edit made then would wait for ever; these settings only change the look

    // ---- 정비 ----
    private static String maint(int id,long at,String item,Map<String,Object> m,Car car){
        MaintItems.Id it=null;for(MaintItems.Id x:MaintItems.Id.values())if(x.name().toLowerCase(Locale.US).equals(item))it=x;
        if(it==null)return ack(id,"refused",item,"모르는 항목");
        String what=MaintItems.label(it);
        MaintItems.Store st=car.store();MaintItems.Rec cur=MaintItems.load(st,it);long carAt=maintAt(st,it);
        if(carAt>at)return ack(id,"older",what,"차 수정이 최신");
        int km=i(m.get("km"),-1),date=i(m.get("date"),0),ek=i(m.get("every_km"),-1),em=i(m.get("every_mo"),-1),dot=i(m.get("dot"),0),today=car.today();
        if(km<-1||ek<-1||em<-1||dot<0||date<0)return ack(id,"refused",what,"음수 값");
        if(MaintItems.kmAhead(km,car.odo()))return ack(id,"refused",what,String.format(Locale.US,"계기판(%2$,d km)보다 큼: %1$,d km",km,(int)Telemetry.odoKm(car.odo())));
        if(date>0&&(MaintItems.parseDate(String.valueOf(date))!=date))return ack(id,"refused",what,"날짜 오류");
        if(date>today&&it!=MaintItems.Id.INSPECTION)return ack(id,"refused",what,"미래 날짜");   // 정기검사 is a due date
        if(dot>0&&MaintItems.dotAgeMonths(dot,today)<0)return ack(id,"refused",what,"DOT 오류 · 주·연 4자리");
        if(ek>500000||em>240)return ack(id,"refused",what,"주기 초과");
        MaintItems.Rec r=new MaintItems.Rec();   // merge: what the phone left empty keeps the car's
        r.km=km>=0?km:cur.km;r.date=date>0?date:cur.date;r.everyKm=ek>=0?ek:cur.everyKm;r.everyMo=em>=0?em:cur.everyMo;r.dot=dot>0?dot:cur.dot;
        MaintItems.save(st,it,r);MaintJudge.recorded(st,it);st.put(atKey(it),String.valueOf(at));   // as manual entry: the reminders start over
        car.notice(com.veloster.i18n.UiText.t("폰 정비 기록: ")+com.veloster.i18n.UiText.t(what));
        return ack(id,"saved",what,"");
    }
    static String atKey(MaintItems.Id it){return "maint_"+it.name().toLowerCase(Locale.US)+"_at";}
    static long maintAt(MaintItems.Store st,MaintItems.Id it){try{String s=st.get(atKey(it));return s==null||s.isEmpty()?0:Long.parseLong(s);}catch(NumberFormatException e){return 0;}}

    // ---- 설정 ----
    /** The phone's audio_look over the car's: its deck (3 bits) and lights (the third of each deck's 3 bits), never a display
     *  (it shows none, and its copy may be old). Here and not in CarAudioCluster: this file builds without the renderers. */
    static int audioLook(int car,int phone){int shows=0;for(int i=3;i<21;i+=3)shows|=3<<i;return car&shows|phone&~shows;}
    private static String setting(int id,long at,String k,Object v,Car car){
        if(!editable(k))return ack(id,"refused",k,"폰 편집 불가");
        if(car.prefAt(k)>at)return ack(id,"older",k,"차 수정이 최신");
        Object cur=car.pref(k),val=v;
        if(val==null||val.getClass()!=type(k))return ack(id,"refused",k,"형식 오류");   // by the key, not the car's value: a key never set
        // took anything, and the dashboard's getInt then threw at every start
        if(k.equals("audio_look")){int a=(Integer)val;if(a<0||a>>21!=0)return ack(id,"refused",k,"범위 밖");val=audioLook(cur instanceof Integer?(Integer)cur:0,a);}   // deck and lights; the displays stay the car's
        if(at>0&&car.prefAt(k)==at&&val.equals(cur))return ack(id,"applied",k,"");   // the same edit again (its answer was lost with
        // the link, the phone resent it): already in, not applied twice
        if((k.equals("theme")||k.startsWith("mode_theme_"))&&!known(Theme.IDS,(String)val))return ack(id,"refused",k,"모르는 테마");
        if(k.equals("dyno_sheet")&&((String)val).length()>0&&!VirtualDyno.sheetOk((String)val))return ack(id,"refused",k,"다이노 기준 형식 오류");
        if(k.equals("dyno_mass")&&((Integer)val<VirtualDyno.MASS_MIN||(Integer)val>VirtualDyno.MASS_MAX)||k.equals("dyno_k")&&((Integer)val<VirtualDyno.K_MIN||(Integer)val>VirtualDyno.K_MAX))return ack(id,"refused",k,"범위 밖");
        if(k.equals("lyric_size")&&((Integer)val<0||(Integer)val>=FloatSettings.SIZES.length))return ack(id,"refused",k,"범위 밖");
        if(k.equals("lyric_color")&&((Integer)val<0||(Integer)val>1))return ack(id,"refused",k,"범위 밖");
        if(k.equals(LyricSync.KEY)&&!LyricSync.ok((String)val))return ack(id,"refused",k,"형식 오류");
        if(k.equals(LyricSync.ALL_KEY))return Math.abs((long)(Integer)val)>LyricSync.LIMIT?ack(id,"refused",k,"범위 밖"):wait(id,at,k,val,car);   // below 0 too
        if(k.equals(OverviewLayout.KEY)&&!OverviewLayout.ok((String)val))return ack(id,"refused",k,"형식 오류");
        {SoundSettings.Row sr=SoundSettings.remote(k);if(sr!=null&&!sr.ok(val))return ack(id,"refused",k,"범위 밖");}   // the dashboard's own range
        if(val instanceof Integer&&((Integer)val<-1||(Integer)val>(k.equals("audio_look")?(1<<21)-1:20000)))return ack(id,"refused",k,"범위 밖");   // audio_look: 21 bits (CarAudioCluster.look)
        return wait(id,at,k,val,car);
    }
    private static String wait(int id,long at,String k,Object val,Car car){
        waiting.put(k,val);waitingAt.put(k,at);waitingId.put(k,id);
        return parked(car.speed())?null:ack(id,"waiting",k,"정차 시 적용");   // null: tick() applies it this same moment
    }
    /** The type each synced setting is stored as (what VehicleDash reads it with). */
    static Class<?> type(String k){
        SoundSettings.Row sr=SoundSettings.remote(k);if(sr!=null)return sr.kind==SoundSettings.BOOL?Boolean.class:Integer.class;
        if(k.equals("theme")||k.startsWith("mode_theme_")||k.equals("car_paint")||k.equals("sky_8bit")||k.equals("dyno_sheet")||k.equals("dyno_pin")||k.equals(LyricSync.KEY)||k.equals(OverviewLayout.KEY))return String.class;
        if(k.equals("dyno_mass")||k.equals("dyno_k")||k.equals("eco_goal"))return Integer.class;
        if(k.equals("torque_unit")||k.equals("grade_unit")||k.equals("rpm_step")||k.equals("shift_target")||k.equals("redline")||k.equals("analog_look")
            ||k.equals("retro_style")||k.equals("tacho_style")||k.equals("power_view")||k.equals("maint_tab")||k.endsWith("_look")||k.equals("lyric_size")||k.equals("lyric_color")||k.equals(LyricSync.ALL_KEY)||k.startsWith("overview_style_")||k.startsWith("tile_"))return Integer.class;
        return Boolean.class;   // mode_color, clock_12h, header_logo, lambda_down_always, eco_l100, eco_coins, speed_cal
    }
    private static boolean known(String[] ids,String s){for(String x:ids)if(x.equals(s))return true;return false;}

    /** The car's records and change times for the phone (before it sends anything). */
    public static String line(Reads car,String[] keys){return line(car,keys,FuelCheck.shared().line());}
    /** fu: FuelCheck.line(). */
    public static String line(Reads car,String[] keys,String fu){
        StringBuilder b=new StringBuilder("{\"maint\":").append(MAINT);
        float o=car.odo();if(!Float.isNaN(o)&&o>0)b.append(",\"odo\":").append((int)Telemetry.odoKm(o));
        b.append(",\"today\":").append(car.today()).append(",\"items\":{");
        MaintItems.Store st=car.store();String sep="";
        for(MaintItems.Id it:MaintItems.Id.values()){MaintItems.Rec r=MaintItems.load(st,it);long a=maintAt(st,it);if(!r.any()&&r.dot<=0&&r.everyKm<0&&r.everyMo<0&&a==0)continue;
            b.append(sep).append('"').append(it.name().toLowerCase(Locale.US)).append("\":{\"km\":").append(r.km).append(",\"date\":").append(r.date)
                .append(",\"every_km\":").append(r.everyKm).append(",\"every_mo\":").append(r.everyMo).append(",\"dot\":").append(r.dot).append(",\"at\":").append(a).append('}');sep=",";}
        if(fu.length()>0)b.append("},\"fuel\":\"").append(fu.replace("\\","").replace("\"","")).append("\",\"at\":{");   // 주유 기록 (12-11)
        else b.append("},\"at\":{");
        sep="";
        for(String k:keys){long a=car.prefAt(k);if(a<=0)continue;b.append(sep).append('"').append(k).append("\":").append(a);sep=",";}
        return b.append("}}").toString();
    }

    static String ack(int id,String state,String what,String why){
        return "{\"ack\":\"edit\",\"id\":"+id+",\"state\":\""+state+"\",\"what\":\""+esc(what)+"\""+(why.isEmpty()?"":",\"why\":\""+esc(why)+"\"")+"}";}
    private static String esc(String s){StringBuilder b=new StringBuilder();
        for(char c:s.toCharArray()){if(c=='\\'||c=='"')b.append('\\').append(c);else if(c<0x20)b.append(String.format(Locale.US,"\\u%04x",(int)c));else b.append(c);}
        return b.toString();}   // a control character in a name would split the reply line
    private static int i(Object o,int d){return o instanceof Integer?(Integer)o:o instanceof Long?(int)(long)(Long)o:d;}
}
