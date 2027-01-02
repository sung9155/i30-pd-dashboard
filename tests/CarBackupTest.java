import com.i30pd.seconddisplay.BackupStore;
import com.i30pd.seconddisplay.Edits;
import com.veloster.vehicle.BackupRecords;
import com.veloster.vehicle.CarOutlet;
import com.veloster.vehicle.FloatSettings;
import com.veloster.vehicle.RemoteEdits;
import com.veloster.vehicle.SoundSettings;
import com.veloster.vehicle.SettingsBackup;
import com.veloster.vehicle.SoundSettings;
import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 차 설정 백업 over Bluetooth (the car's whole settings to the phone and back, at 0 km/h, checked as the USB import) and
 *  플로팅 설정 from the phone (the dashboard's keys and ranges; never the window off with 내 앱's button hidden). */
public final class CarBackupTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static String refuel(long w){return w+",52000,20,80,-1,자료 모으는 중";}
    static String pull(long w){return w+",3,20,1,20,25,0,2000,2100,1,1,100";}
    static Map<String,Object> back(Map<String,Object> mine,Object... file){
        Map<String,Object> f=new java.util.TreeMap<String,Object>();for(int i=0;i<file.length;i+=2)f.put((String)file[i],file[i+1]);
        String j=SettingsBackup.toJson("t","2026-12-20 10:00",java.util.Collections.<String,Map<String,?>>singletonMap("pit_vehicle_ui",f));
        return BackupRecords.imported(SettingsBackup.parseJson(j),java.util.Collections.<String,Map<String,?>>singletonMap("pit_vehicle_ui",mine)).get("pit_vehicle_ui");
    }
    /** An old backup put back keeps what the car recorded since (주유 · 휠 다이노); a reset or new one takes the file's (12-26). */
    static void records(){
        Map<String,Object> mine=new HashMap<String,Object>();
        mine.put("fuel_log","1|80|0:0|7:1|"+refuel(200)+";"+refuel(300));mine.put("dyno_results","1|300|"+pull(200)+";"+pull(300));mine.put("dyno_pin","300");mine.put("theme","race");
        String oldFuel="1|20|0:0|5:1|"+refuel(100)+";"+refuel(200),oldDyno="1|100|"+pull(100)+";"+pull(200);
        Map<String,Object> m=back(mine,"fuel_log",oldFuel,"dyno_results",oldDyno,"dyno_pin","100","theme","basic");
        com.veloster.vehicle.FuelCheck f=new com.veloster.vehicle.FuelCheck();check(f.decode((String)m.get("fuel_log")),"a fuel log");
        check(f.refuels.size()==3&&f.refuels.get(0).wall==100&&f.refuels.get(2).wall==300,"both lists of refuels: "+m.get("fuel_log"));
        check(((String)m.get("fuel_log")).startsWith("1|80")&&((String)m.get("fuel_log")).contains("|7:1|"),"the car's own level and tank: "+m.get("fuel_log"));
        com.veloster.vehicle.VirtualDyno.Saved v=new com.veloster.vehicle.VirtualDyno.Saved();check(v.decode((String)m.get("dyno_results")),"the dyno results");
        check(v.list.size()==3&&v.latest().wall==300&&v.pinned==300&&"300".equals(m.get("dyno_pin")),"both lists of results, the car's 기준: "+m.get("dyno_results"));
        check("basic".equals(m.get("theme")),"the settings are the file's");
        m=back(mine,"theme","basic");check(mine.get("fuel_log").equals(m.get("fuel_log"))&&((String)m.get("dyno_results")).contains("300,3,"),"a file without them: the car's stay");
        m=back(new HashMap<String,Object>(),"fuel_log",oldFuel,"dyno_results",oldDyno,"dyno_pin","100");
        check(oldFuel.equals(m.get("fuel_log"))&&oldDyno.equals(m.get("dyno_results"))&&"100".equals(m.get("dyno_pin")),"a reset or new car: the file's as they are");
        m=back(mine,"fuel_log","broken","dyno_results","broken");check(mine.get("fuel_log").equals(m.get("fuel_log"))&&((String)m.get("dyno_results")).contains("300,3,"),"broken ones in the file: the car's stay");
        // 배운 기어비: the car's own stay, the gears it lacks come from the file; a file from before them takes nothing away
        String four="PETROL_DCT:133.0,80.0,56.0,43.0,0.0,0.0,0.0,0.0",own="PETROL_DCT:0.0,0.0,55.0,0.0,33.0,0.0,0.0,0.0",mt="PETROL_MT:130.0,70.0,0.0,0.0,0.0,0.0,0.0,0.0";
        mine.put("gear_ratios",own);check(own.equals(back(mine,"theme","basic").get("gear_ratios")),"a file without ratios: the learned ones stay");
        check("PETROL_DCT:133.0,80.0,55.0,43.0,33.0,0.0,0.0,0.0".equals(back(mine,"gear_ratios",four).get("gear_ratios")),"both: "+back(mine,"gear_ratios",four));
        check(own.equals(back(mine,"gear_ratios","broken").get("gear_ratios")),"broken ratios in the file: the car's stay");
        m=back(mine,"gear_ratios",mt);check(own.equals(m.get("gear_ratios"))&&mt.equals(m.get("gear_ratios_was")),"another gearbox's: beside them");
        mine.put("gear_ratios","");check(four.equals(back(mine,"gear_ratios",four).get("gear_ratios"))&&four.equals(back(new HashMap<String,Object>(),"gear_ratios",four).get("gear_ratios")),"none learned here: the file's");
        StringBuilder many=new StringBuilder("1|0|");for(int i=1;i<=10;i++)many.append(i>1?";":"").append(pull(1000+i));
        m=back(mine,"dyno_results",many.toString());v.decode((String)m.get("dyno_results"));check(v.list.size()==10&&v.pinned()!=null&&v.pinned==300,"ten at most, the 기준 among them");
    }
    public static void main(String[] a)throws Exception{
        RemoteEditsTest.Car car=new RemoteEditsTest.Car();
        car.prefs.put("theme","race");car.prefs.put("float_shape",4);car.prefs.put("clock_12h",true);car.prefs.put("maint_oil_km",50000);
        // backup: the car's answer is one line, the phone keeps its JSON
        String line=RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":0,\"backup\":true}",car);
        check(line!=null&&!line.contains("\n")&&line.contains("\"state\":\"backup\""),"one ack line: "+line);
        String json=BackupStore.extract(line);
        check(json!=null&&BackupStore.check(json)==null,"the backup checks");
        Map<String,Object> ui=(Map<String,Object>)((Map<String,Object>)SettingsBackup.parseJson(json).get("settings")).get("pit_vehicle_ui");
        check("race".equals(ui.get("theme"))&&Integer.valueOf(4).equals(ui.get("float_shape"))&&!ui.containsKey("maint_oil_km"),"settings in, records out: "+ui);
        check(BackupStore.extract("{\"ack\":\"edit\",\"id\":1,\"state\":\"saved\"}")==null,"not a backup");
        check(BackupStore.extract("{\"ack\":\"edit\",\"id\":0,\"state\":\"backup\",\"backup\":{\"app\":1}}")==null,"no settings object: refused");

        // kept as dated files, newest first
        File dir=new File(System.getProperty("java.io.tmpdir"),"cb"+System.nanoTime());
        BackupStore.save(dir,json,1765000000000L);BackupStore.save(dir,json,1765100000000L);
        List<File> fs=BackupStore.list(dir);check(fs.size()==2&&fs.get(0).getName().compareTo(fs.get(1).getName())>0,"two, newest first");
        check(BackupStore.when(fs.get(0)).matches("\\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d"),"its date: "+BackupStore.when(fs.get(0)));
        check(SettingsBackup.read(fs.get(1)).equals(json),"read back the same");
        for(File f:fs)f.delete();dir.delete();

        // 되돌리기: waits while moving, imported at 0 km/h; a bad file is refused, a too big one never sent
        check(BackupStore.check("{\"settings\":5}")!=null&&BackupStore.check("not json")!=null,"format checked");
        // a backup of a car with full records (12-26: over 15,000 letters was refused): kept, and back on one line the car takes
        StringBuilder big=new StringBuilder("{\"settings\":{\"pit_vehicle_ui\":{");for(int i=0;i<1500;i++)big.append(i>0?",":"").append("\"k").append(i).append("\":12345");
        String bg=big.append("}}}").toString();check(bg.length()>15000&&BackupStore.check(bg)==null,"over 15 KB: kept");
        check(BackupStore.extract("{\"ack\":\"edit\",\"id\":0,\"state\":\"backup\",\"backup\":"+bg+"}")!=null,"taken from the car's answer");
        String long1=new Edits().restore(bg,1,"설정 복원").line;
        check(long1.getBytes("UTF-8").length>16384&&long1.equals(CarOutlet.readLine(new java.io.ByteArrayInputStream((long1+"\n").getBytes("UTF-8")),new java.io.ByteArrayOutputStream())),"the car reads the whole line");
        com.i30pd.seconddisplay.Frame hf=new com.i30pd.seconddisplay.Frame();check(hf.feed(CarOutlet.hello())||hf.kind==com.i30pd.seconddisplay.Frame.HELLO,"a hello");
        check(String.valueOf(CarOutlet.LINE_MAX).equals(hf.fields.get("line")),"the hello says how long a line may be: "+hf.fields.get("line"));
        check("{\"a b\":\"c  \\\" d\",\"e\":[1,2]}".equals(Edits.oneLine("{\r\n      \"a b\": \"c  \\\" d\",\n\t\"e\": [1, 2]\n}")),"blanks out between the values, not in the strings");
        Edits ed=new Edits();Edits.Edit e=ed.restore(json,5000,"설정 복원");
        check(!e.line.contains("\n"),"one line");
        car.speed=40;check(RemoteEditsTest.state(RemoteEdits.edit(e.line,car)).equals("waiting"),"waits while moving");
        check(RemoteEdits.pending(),"pending");
        car.speed=0;List<String> out=RemoteEdits.tick(car);
        check(out.size()==1&&RemoteEditsTest.state(out.get(0)).equals("applied")&&car.restored!=null,"applied at 0 km/h");
        check(car.restored.get("settings") instanceof Map,"the whole backup handed to the import");
        check(RemoteEditsTest.state(RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":9,\"at\":1,\"restore\":{\"app\":\"x\"}}",car)).equals("refused"),"no settings: refused");
        Edits ed2=new Edits();ed2.restore(json,1,"a");ed2.restore(json,2,"b");check(ed2.pending.size()==1,"a newer restore replaces the waiting one");

        String bigCar=String.valueOf(CarOutlet.LINE_MAX);
        check(BackupStore.fits(json,BackupStore.carLine(null))&&!BackupStore.fits(bg,BackupStore.carLine(null))&&BackupStore.fits(bg,BackupStore.carLine(bigCar)),"an older car (no \"line\"): a big one not sent, it would be dropped without a word; a car of 12-26: sent");
        records();

        // 플로팅 설정: keys the car takes, its ranges, the way back kept
        for(SoundSettings.Row r:FloatSettings.ROWS)check(CarOutlet.synced(r.key),"synced: "+r.key);
        car.speed=0;
        String l=RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":21,\"at\":9000,\"key\":\"float_cell_3\",\"v\":555}",car);
        check(RemoteEditsTest.state(l).equals("refused"),"a cell value that is no choice: refused");
        l=RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":22,\"at\":9000,\"key\":\"float_shape\",\"v\":99}",car);
        check(RemoteEditsTest.state(l).equals("refused"),"no such shape: refused");
        l=RemoteEdits.edit("{\"cmd\":\"edit\",\"id\":23,\"at\":9000,\"key\":\"float_skin\",\"v\":-1}",car);
        check(l==null||RemoteEditsTest.state(l).equals("applied"),"계기판 따라 (-1) taken: "+l);
        Map<String,Object> m=new HashMap<String,Object>();
        check(!FloatSettings.wayBack(m),"defaults (off, button hidden): no way back -> the phone asks for one");
        m.put("float_hide_button",false);check(FloatSettings.wayBack(m),"button shown");
        m.put("float_hide_button",true);m.put("float_shape",1);check(FloatSettings.wayBack(m),"window on");
        m.put("float_shape",0);check(!FloatSettings.wayBack(m),"both off: refused on the phone");
        java.util.Map<String,Object> d=new java.util.TreeMap<String,Object>();FloatSettings.keepWayBack(d);
        check(FloatSettings.wayBack(d)&&Boolean.FALSE.equals(d.get("float_hide_button")),"defaults shown as the dashboard: off, button shown");
        SoundSettings.Row hide=FloatSettings.row("float_hide_button"),shape=FloatSettings.row("float_shape");
        check(!FloatSettings.put(d,hide,1)&&Boolean.FALSE.equals(d.get("float_hide_button")),"hiding the button with the window off: put back");
        check(FloatSettings.put(d,shape,1)&&FloatSettings.put(d,hide,1),"window on, then the button hidden: fine");
        check(!FloatSettings.put(d,shape,0)&&FloatSettings.wayBack(d)&&Boolean.FALSE.equals(d.get("float_hide_button")),"window off while hidden: the button comes back");
        System.out.println("PASS CarBackupTest: backup line, dated files, restore at 0 km/h, format and size checks, floating keys and the way back");
    }
}
