import com.veloster.vehicle.SettingsBackup;
import java.util.Map;
import java.util.TreeMap;

/** 설정 백업: the text keeps every value and its type, damaged lines are skipped, the file is replaced whole. */
public final class SettingsBackupTest {
    static int checks;
    static void check(boolean ok,String m){checks++;if(!ok)throw new AssertionError(m);}
    public static void main(String[] a) throws Exception {
        Map<String,Object> ui=new TreeMap<String,Object>();
        ui.put("theme","n");ui.put("tile_classic_0",17);ui.put("mode_color",true);ui.put("speed_cal_ratio",0.9731f);ui.put("regen_odo",Float.NaN);
        ui.put("last",1234567890123L);ui.put("note","tab\there\nnew line \\ back");ui.put("empty","");ui.put("neg",-1);
        Map<String,Object> rec=new TreeMap<String,Object>();rec.put("run_0","5.36@2026-11-21,5.37@2026-11-21");
        Map<String,Map<String,Object>> all=new TreeMap<String,Map<String,Object>>();all.put("pit_vehicle_ui",ui);all.put("pit_vehicle_records",rec);
        String text=SettingsBackup.text(all);
        Map<String,Map<String,Object>> back=SettingsBackup.values(text);
        check(back.equals(all),"every value and type comes back: "+back);
        check(back.get("pit_vehicle_ui").get("tile_classic_0") instanceof Integer&&back.get("pit_vehicle_ui").get("last") instanceof Long
            &&back.get("pit_vehicle_ui").get("speed_cal_ratio") instanceof Float&&back.get("pit_vehicle_ui").get("mode_color") instanceof Boolean,"types");
        check(SettingsBackup.text(back).equals(text),"the same settings give the same text (no rewrite)");
        check(SettingsBackup.line("f","k",new java.util.HashSet<String>())==null,"a string set is not kept");
        // damaged or foreign lines are skipped, the rest still restores
        Map<String,Map<String,Object>> part=SettingsBackup.values("garbage\nf\tk\ti\tnot a number\nf\tk2\tb\tmaybe\nf\tk3\tx\t1\n\tk\ti\t1\nf\tok\ti\t7\n");
        check(part.size()==1&&part.get("f").size()==1&&part.get("f").get("ok").equals(7),"only the good line: "+part);
        check(SettingsBackup.values("").isEmpty(),"an empty file restores nothing");
        // the file: written whole, replaced whole
        java.io.File dir=java.nio.file.Files.createTempDirectory("backup").toFile(),f=new java.io.File(new java.io.File(dir,"sub"),"settings.txt");
        SettingsBackup.write(f,text);check(SettingsBackup.read(f).equals(text),"written and read");
        check(SettingsBackup.read(new java.io.File(f.getPath()){@Override public long length(){return 0;}}).equals(text),"a /proc file says it is 0 long: read all the same (/proc/mounts, where the USB stick is looked up)");
        SettingsBackup.write(f,"f\tk\ti\t1\n");check(SettingsBackup.read(f).equals("f\tk\ti\t1\n")&&f.getParentFile().list().length==1,"replaced, no temporary file left");
        // keep: the settings as they are when it runs, only when they changed; the app ending on the way leaves the last whole file
        final Map<String,Map<String,Object>> live=new TreeMap<String,Map<String,Object>>(back);
        SettingsBackup.Files now=new SettingsBackup.Files(){public Map<String,Map<String,Object>> all(){return live;}};
        check(SettingsBackup.keep(f,now)&&SettingsBackup.read(f).equals(text),"kept as the text made on the main thread was");
        long t0=f.lastModified();check(!SettingsBackup.keep(f,now)&&f.lastModified()==t0,"unchanged: not written");
        java.io.File tmp=new java.io.File(f.getPath()+".tmp");java.nio.file.Files.write(tmp.toPath(),text.substring(0,40).getBytes("UTF-8"));
        check(SettingsBackup.read(f).equals(text),"killed while writing: the last backup is whole");
        live.put("ui_language",new TreeMap<String,Object>(java.util.Collections.singletonMap("language","en")));
        check(SettingsBackup.keep(f,now)&&SettingsBackup.values(SettingsBackup.read(f)).equals(live)&&!tmp.exists(),"the next save is whole, over what was left behind");
        try{SettingsBackup.keep(f,new SettingsBackup.Files(){public Map<String,Map<String,Object>> all(){throw new IllegalStateException();}});check(false,"throws");}catch(IllegalStateException e){check(SettingsBackup.values(SettingsBackup.read(f)).equals(live),"a failed read of the settings leaves the file");}
        f.delete();f.getParentFile().delete();dir.delete();
        usb();
        System.out.println("PASS "+checks+" settings backup checks");
    }
    /** 설정 내보내기 → 가져오기 (USB JSON): settings come back with their types, records and learned values stay out and
     *  stay put, missing keys go to defaults, unknown ones are ignored, and the floating window keeps a way back. */
    static void usb(){
        Map<String,Map<String,Object>> cur=new TreeMap<String,Map<String,Object>>();
        Map<String,Object> ui=new TreeMap<String,Object>();
        ui.put("theme","n \"quoted\" \\ 한글\t");ui.put("cluster_order","3,1,2");ui.put("float_shape",1);ui.put("float_hide_button",true);
        ui.put("float_x_1",120);ui.put("float_scale",87);ui.put("float_axes",87060);ui.put("torque_unit",1);ui.put("rpm_step",50);ui.put("shift_beep",true);ui.put("shift_beep_rpm",4500);ui.put("speed_chime_kmh",105);
        ui.put("header_logo","i30N");ui.put("eco_price_0",1689);
        ui.put("power_curve","LEARNED");ui.put("maint_log","oil");ui.put("speed_cal_ratio",0.97f);ui.put("backup_asked",true);ui.put("usb_debug_at_boot",true);ui.put("dpf_regen_end_odo",1234f);ui.put("new_marks","1|2|s40.0|s40.0:1:0:0");
        cur.put("pit_vehicle_ui",ui);
        Map<String,Object> rec=new TreeMap<String,Object>();rec.put("run_0","5.36@2026-11-21");cur.put("pit_vehicle_records",rec);
        Map<String,Object> neon=new TreeMap<String,Object>();neon.put("hud",false);neon.put("lat",37.5f);neon.put("lon",127f);cur.put("neon_drive",neon);
        Map<String,Object> c3=new TreeMap<String,Object>();c3.put("yaw",1f);c3.put("scene",2);cur.put("car3d",c3);
        String json=SettingsBackup.toJson("1.27.2","2026-12-06 10:00",cur);
        check(json.contains("\"version\": \"1.27.2\"")&&json.contains("\"rpm_step\": 50")&&json.contains("\"yaw\": 1.0"),"readable, with the version: "+json);
        for(String out:new String[]{"LEARNED","maint_log","speed_cal","backup_asked","usb_debug_at_boot","dpf_regen","new_marks","run_0","\"lat\""})check(!json.contains(out),"not exported: "+out);
        Map<String,Object> parsed=SettingsBackup.parseJson(json);
        check(SettingsBackup.version(parsed).equals("1.27.2"),"version read");
        // the round trip onto the same unit: nothing changes
        Map<String,Map<String,Object>> same=SettingsBackup.imported(parsed,cur);
        check(SettingsBackup.changes(cur,same).isEmpty(),"exported then imported here changes nothing: "+SettingsBackup.changes(cur,same)+" "+same);
        // onto a unit set differently: the settings come over, its records and learned values stay
        Map<String,Map<String,Object>> other=new TreeMap<String,Map<String,Object>>();
        Map<String,Object> ou=new TreeMap<String,Object>();ou.put("theme","red");ou.put("float_shape",0);ou.put("float_hide_button",false);ou.put("power_curve","MINE");ou.put("maint_log","mine");ou.put("fx_vol",30);ou.put("new_marks","mine");ou.put("eco_price_0",1500);
        other.put("pit_vehicle_ui",ou);Map<String,Object> oc=new TreeMap<String,Object>();oc.put("yaw",2f);other.put("car3d",oc);other.put("pit_vehicle_records",new TreeMap<String,Object>(rec));
        Map<String,Map<String,Object>> after=SettingsBackup.imported(parsed,other);Map<String,Object> au=after.get("pit_vehicle_ui");
        check(au.get("theme").equals(ui.get("theme"))&&au.get("rpm_step").equals(50)&&au.get("shift_beep_rpm").equals(4500)&&au.get("torque_unit").equals(1)&&au.get("float_shape").equals(1)&&au.get("float_hide_button").equals(true),"settings over: "+au);
        check("mine".equals(au.get("new_marks")),"NEW 표시: what this unit has opened stays its own");
        check(au.get("power_curve").equals("MINE")&&au.get("maint_log").equals("mine")&&!after.containsKey("pit_vehicle_records"),"learned curve, 정비 and records stay");
        check(!au.containsKey("fx_vol"),"a key the file lacks goes back to its default");
        check(au.get("eco_price_0").equals(1689)&&after.get("car3d").get("yaw") instanceof Float,"an int stays an int, a float a float");
        Map<String,Map<String,Object>> nan=new TreeMap<String,Map<String,Object>>();nan.put("car3d",new TreeMap<String,Object>());nan.get("car3d").put("dist",Float.NaN);
        String nj=SettingsBackup.toJson("1","",nan);check(nj.contains("\"dist\": null")&&!SettingsBackup.imported(SettingsBackup.parseJson(nj),nan).get("car3d").containsKey("dist"),"NaN goes out as null, back as the default: "+nj);
        check(after.get("car3d").get("yaw").equals(1f)&&after.get("car3d").get("scene").equals(2),"other files too");
        check(SettingsBackup.changes(other,after).contains("플로팅 창")&&SettingsBackup.changes(other,after).contains("언어 · 단위"),"the question names the groups: "+SettingsBackup.changes(other,after));
        // another version: unknown keys and files are ignored, a wrong type is skipped, an int where a float is used converts
        Map<String,Object> v2=SettingsBackup.parseJson("{\"app\":\"i30pd-dashboard\",\"version\":\"9.0\",\"new_top\":[1,{\"a\":null}],\"settings\":{\"pit_vehicle_ui\":{\"theme\":\"n\",\"future_key\":[1,2],\"eco_price_0\":1700,\"fx_vol\":\"loud\",\"float_shape\":0,\"float_hide_button\":true},\"car3d\":{\"yaw\":3},\"future_file\":{\"x\":1}}}");
        Map<String,Map<String,Object>> a2=SettingsBackup.imported(v2,other);Map<String,Object> u2=a2.get("pit_vehicle_ui");
        check(!a2.containsKey("future_file")&&!u2.containsKey("future_key"),"unknown file and list key ignored");
        check(a2.get("car3d").get("yaw").equals(3f)&&u2.get("eco_price_0").equals(1700)&&!u2.containsKey("fx_vol"),"converted / skipped: "+a2);
        check(u2.get("float_hide_button").equals(false),"window off + button hidden never both");
        check(SettingsBackup.imported(SettingsBackup.parseJson("{\"settings\":{\"pit_vehicle_ui\":{}}}"),other).get("pit_vehicle_ui").get("float_hide_button").equals(false),"no shape = off: the button stays");
        for(String broken:new String[]{"","{","{\"a\":}","[1]","{\"a\":1}x","{\"a\":\"\\u12\"}"}){
            boolean threw=false;try{SettingsBackup.parseJson(broken);}catch(IllegalArgumentException e){threw=true;}check(threw,"not JSON: "+broken);}
        // 화면 목록 묶음 | 내 순서: a setting like the order; a file without it leaves none, and the next start of an app that ran here reads 내 순서
        String gk=com.veloster.vehicle.ClusterPicker.GROUPS_KEY;ui.put(gk,true);check(SettingsBackup.imported(SettingsBackup.parseJson(SettingsBackup.toJson("1","",cur)),cur).get("pit_vehicle_ui").get(gk).equals(true)&&SettingsBackup.setting("pit_vehicle_ui",gk),"묶음 in the file and back");
        other.get("pit_vehicle_ui").put(gk,true);check(!SettingsBackup.imported(v2,other).get("pit_vehicle_ui").containsKey(gk)&&!com.veloster.vehicle.ClusterPicker.groupsAtStart(true),"a file from before 묶음: 내 순서");
        boolean threw=false;try{SettingsBackup.imported(SettingsBackup.parseJson("{\"x\":1}"),other);}catch(IllegalArgumentException e){threw=true;}check(threw,"no settings object");
    }
}
