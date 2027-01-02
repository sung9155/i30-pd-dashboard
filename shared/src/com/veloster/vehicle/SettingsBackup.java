package com.veloster.vehicle;

import java.util.Map;
import java.util.TreeMap;

/**
 * 설정 백업: every preference of the app (screens, tiles, theme, floating window, records) as one text file on the head
 * unit's storage, where it survives 삭제. Written when the dashboard goes to the background; after a fresh install the
 * dashboard asks once whether to put it back. One value per line: file TAB key TAB type TAB value.
 * Plain Java (host-tested); VehicleDash reads and writes the preferences themselves (backupSave, backupOffer).
 */
public final class SettingsBackup {
    private SettingsBackup(){}
    /** Preference (pit_vehicle_ui): the question was answered, or there was nothing to ask. Nothing is written before it,
     *  so a fresh install cannot overwrite the backup with its defaults while the question is still open. */
    public static final String ASKED="backup_asked",PREFS="pit_vehicle_ui";
    public static final String DIR="i30dashboard",FILE="settings.txt";

    // ---- text ---------------------------------------------------------------------------------------------------
    /** One value as a line, or null for a type that is not kept (string sets: the app has none). */
    public static String line(String file,String key,Object v){
        String t=v instanceof Integer?"i":v instanceof Boolean?"b":v instanceof Float?"f":v instanceof Long?"l":v instanceof String?"s":null;
        return t==null?null:file+"\t"+esc(key)+"\t"+t+"\t"+esc(String.valueOf(v));
    }
    /** {file, key, value} of a line, or null when it is not one (a damaged line is skipped, not guessed). */
    public static Object[] parse(String line){
        String[] p=line.split("\t",-1);if(p.length!=4||p[0].isEmpty()||p[2].length()!=1)return null;
        String s=unesc(p[3]);Object v;
        try{switch(p[2].charAt(0)){
            case 'i':v=Integer.valueOf(s);break;case 'f':v=Float.valueOf(s);break;case 'l':v=Long.valueOf(s);break;
            case 'b':if(!s.equals("true")&&!s.equals("false"))return null;v=Boolean.valueOf(s);break;
            case 's':v=s;break;default:return null;}
        }catch(NumberFormatException e){return null;}
        return new Object[]{p[0],unesc(p[1]),v};
    }
    /** All files' values as text, in a fixed order (so "unchanged" is a string compare). */
    public static String text(Map<String,? extends Map<String,?>> files){
        StringBuilder b=new StringBuilder();
        for(Map.Entry<String,? extends Map<String,?>> f:new TreeMap<String,Map<String,?>>(files).entrySet())
            for(Map.Entry<String,?> e:new TreeMap<String,Object>(f.getValue()).entrySet()){String l=line(f.getKey(),e.getKey(),e.getValue());if(l!=null)b.append(l).append('\n');}
        return b.toString();
    }
    /** The values of a backup text, per file. */
    public static Map<String,Map<String,Object>> values(String text){
        Map<String,Map<String,Object>> out=new TreeMap<String,Map<String,Object>>();
        for(String l:text.split("\n")){Object[] p=parse(l);if(p==null)continue;
            Map<String,Object> m=out.get(p[0]);if(m==null)out.put((String)p[0],m=new TreeMap<String,Object>());
            m.put((String)p[1],p[2]);}
        return out;
    }
    private static String esc(String s){return s.replace("\\","\\\\").replace("\t","\\t").replace("\n","\\n").replace("\r","\\r");}
    private static String unesc(String s){
        if(s.indexOf('\\')<0)return s;
        StringBuilder b=new StringBuilder();
        for(int i=0;i<s.length();i++){char c=s.charAt(i);
            if(c!='\\'||i+1>=s.length()){b.append(c);continue;}
            char n=s.charAt(++i);b.append(n=='t'?'\t':n=='n'?'\n':n=='r'?'\r':n);}
        return b.toString();
    }

    // ---- the file ------------------------------------------------------------------------------------------------
    /** Writes text to f through a temporary file: the old backup stays whole until the new one is complete. */
    public static synchronized void write(java.io.File f,String text) throws java.io.IOException {   // one at a time: two saves share the .tmp, and the loser of the rename deleted the good file
        java.io.File tmp=new java.io.File(f.getPath()+".tmp"),dir=f.getParentFile();
        if(dir.mkdirs()){dir.setReadable(true,false);dir.setWritable(true,false);dir.setExecutable(true,false);}   // open to every app id: a reinstalled app may get another id (storage that keeps owners)
        java.io.FileOutputStream out=new java.io.FileOutputStream(tmp);
        try{out.write(text.getBytes("UTF-8"));out.getFD().sync();}finally{out.close();}
        tmp.setReadable(true,false);
        if(!tmp.renameTo(f)){f.delete();if(!tmp.renameTo(f))throw new java.io.IOException("rename "+tmp);}   // a file system that does not rename over a file
    }
    /** Every preference file's values, read when asked (on the thread that writes). */
    public interface Files{Map<String,? extends Map<String,?>> all();}
    private static String kept;
    /** The backup brought up to what the settings are now, nothing written when it says so already; true: written. On one thread
     *  only (VehicleDash.BEHIND), so a later call always writes the later settings. The app ending on the way leaves the backup there was. */
    public static boolean keep(java.io.File f,Files now) throws java.io.IOException {
        String t=text(now.all());if(t.equals(kept))return false;
        write(f,t);kept=t;return true;
    }
    public static String read(java.io.File f) throws java.io.IOException {
        java.io.ByteArrayOutputStream b=new java.io.ByteArrayOutputStream();byte[] k=new byte[8192];   // to its end, not f.length(): that is 0 for a /proc file
        java.io.FileInputStream in=new java.io.FileInputStream(f);try{for(int n;(n=in.read(k))>0;)b.write(k,0,n);}finally{in.close();}
        return b.toString("UTF-8");
    }

    // ---- 설정 내보내기 · 가져오기 (USB): one readable JSON file at the stick's root --------------------------------------
    /** Where the head unit mounts USB sticks: /storage/usb0 on the PD (seen in the car's boot records). Not /storage/sdcard1,
     *  which is the navigation map card here. My Apps' USB update reads the same list (UsbInstaller.ROOTS). */
    public static final String[] USB_ROOTS={"/storage/usb0","/storage/usb1","/storage/usb2","/storage/usb3","/mnt/usb","/mnt/usb0","/mnt/usb_storage"};
    public static final String USB_FILE="i30pd_settings.json",APP="i30pd-dashboard";
    /** The preference files that hold settings. Not 기록실 (pit_vehicle_records) nor the font state (vn_fonts: this unit's files). */
    public static final String[] USB_PREFS={"pit_vehicle_ui","nmode_vehicle_gauges","nmode_vehicle_graphs","ui_language","car3d","neon_drive"};
    /** Kept out of the file and left as they are on import (주유 기록, 휠 다이노 and 배운 기어비 do go in: BackupRecords): what this car taught the app (power curve, speed
     *  calibration, DPF regen odometer), 정비 기록, the restore question, the stock-changing USB switch, the last location,
     *  what was opened since an update (NewMarks), whether 처음 쓰는 법 was seen (FirstGuide), the last QR 신고 number. */
    public static boolean setting(String file,String key){
        if(file.equals("neon_drive"))return !key.equals("lat")&&!key.equals("lon");
        if(!file.equals("pit_vehicle_ui"))return true;
        return !key.startsWith("maint_")&&!key.startsWith("speed_cal_")&&!key.equals(ASKED)&&!key.equals("power_curve")
            &&!key.equals("dpf_regen_end_odo")&&!key.equals("usb_debug_at_boot")&&!key.equals("new_marks")&&!key.equals("first_guide")&&!key.equals("qr_last")&&!key.equals("custom_layout");   // custom_layout: 커스텀 화면 (removed 12-11), an old one neither saved nor brought back
    }
    private static boolean known(String file){for(String f:USB_PREFS)if(f.equals(file))return true;return false;}

    /** The settings as JSON: the app and its version first, then one object per preference file (keys in order). */
    public static String toJson(String version,String saved,Map<String,? extends Map<String,?>> files){
        StringBuilder b=new StringBuilder("{\n  \"app\": ").append(q(APP)).append(",\n  \"version\": ").append(q(version))
            .append(",\n  \"saved\": ").append(q(saved)).append(",\n  \"settings\": {");
        String fs="";
        for(String f:USB_PREFS){Map<String,?> m=files.get(f);if(m==null)continue;
            b.append(fs).append("\n    ").append(q(f)).append(": {");fs=",";String ks="";
            for(Map.Entry<String,?> e:new TreeMap<String,Object>(m).entrySet()){Object v=e.getValue();
                if(!setting(f,e.getKey())||line(f,e.getKey(),v)==null)continue;
                String j=v instanceof String?q((String)v):v instanceof Float&&(((Float)v).isNaN()||((Float)v).isInfinite())?"null":String.valueOf(v);   // a float always prints a '.' or 'E': it reads back as a float
                b.append(ks).append("\n      ").append(q(e.getKey())).append(": ").append(j);ks=",";}
            b.append(ks.isEmpty()?"}":"\n    }");}
        return b.append(fs.isEmpty()?"}":"\n  }").append("\n}\n").toString();
    }
    /** A JSON file's object, or an IllegalArgumentException when it is not JSON. Integers read as Integer (Long when larger),
     *  numbers with '.' or 'e' as Float, null as null; arrays read as lists (nothing of ours has one: a later version's key). */
    @SuppressWarnings("unchecked")
    public static Map<String,Object> parseJson(String text){
        Object[] r=new Object[1];int i=value(text,skip(text,0),r,0);
        if(skip(text,i)!=text.length()||!(r[0] instanceof Map))throw new IllegalArgumentException("not a JSON object");
        return (Map<String,Object>)r[0];
    }
    /** The app version the file names, or "" (a hand-made file). */
    public static String version(Map<String,Object> json){Object v=json.get("version");return v instanceof String?(String)v:"";}
    /** The preference files after an import: each known file's settings become the file's values (a key the file lacks goes
     *  back to its default, one the app does not know is ignored); records and learned values stay as they are. A value of
     *  another type than the one in use is converted when it can be (7 for a float), else skipped. One way back to the
     *  dashboard stays: the floating window off never comes with 내 앱's button hidden (FloatPanel.keepWayBack). */
    @SuppressWarnings("unchecked")
    public static Map<String,Map<String,Object>> imported(Map<String,Object> json,Map<String,? extends Map<String,?>> current){
        Object s=json.get("settings");if(!(s instanceof Map))throw new IllegalArgumentException("no settings");
        Map<String,Object> in=(Map<String,Object>)s;Map<String,Map<String,Object>> out=new TreeMap<String,Map<String,Object>>();
        for(String f:USB_PREFS){
            Map<String,?> cur=current.get(f);Object o=in.get(f);
            if(cur==null&&!(o instanceof Map))continue;
            Map<String,Object> m=new TreeMap<String,Object>();
            if(cur!=null)for(Map.Entry<String,?> e:cur.entrySet())if(!setting(f,e.getKey()))m.put(e.getKey(),e.getValue());
            if(o instanceof Map)for(Map.Entry<String,Object> e:((Map<String,Object>)o).entrySet()){
                if(!setting(f,e.getKey()))continue;
                Object v=coerce(e.getValue(),cur==null?null:cur.get(e.getKey()));if(v!=null)m.put(e.getKey(),v);}
            out.put(f,m);}
        Map<String,Object> ui=out.get("pit_vehicle_ui");
        if(ui!=null){Object shape=ui.get("float_shape");if(!(shape instanceof Integer)||(Integer)shape==0)ui.put("float_hide_button",false);}   // 0 = FloatPanel.OFF, also the default
        return out;
    }
    private static Object coerce(Object v,Object cur){
        if(!(v instanceof Integer||v instanceof Long||v instanceof Float||v instanceof Boolean||v instanceof String))return null;   // null, lists, objects
        if(cur==null||cur.getClass()==v.getClass())return v;   // ponytail: a key absent here keeps the file's type (no Long key exists yet)
        if(cur instanceof Float&&(v instanceof Integer||v instanceof Long))return ((Number)v).floatValue();
        if(cur instanceof Long&&v instanceof Integer)return ((Integer)v).longValue();
        return null;
    }
    /** What an import changes, for the question before it: the groups touched (by name) and how many values. */
    public static String changes(Map<String,? extends Map<String,?>> current,Map<String,Map<String,Object>> after){
        java.util.LinkedHashSet<String> groups=new java.util.LinkedHashSet<String>();int n=0;
        for(Map.Entry<String,Map<String,Object>> f:after.entrySet()){
            Map<String,?> cur=current.get(f.getKey());if(cur==null)cur=new TreeMap<String,Object>();
            java.util.TreeSet<String> keys=new java.util.TreeSet<String>(f.getValue().keySet());keys.addAll(cur.keySet());
            for(String k:keys){Object a=cur.get(k),b=f.getValue().get(k);if(a==null?b==null:a.equals(b))continue;n++;groups.add(group(f.getKey(),k));}}
        if(n==0)return "";
        StringBuilder b=new StringBuilder();for(String g:groups)b.append(b.length()>0?", ":"").append(g);
        return b.append(" (").append(n).append(")").toString();
    }
    /** The 설정 group a value belongs to, as the settings screen names it. */
    static String group(String file,String k){
        if(file.equals("nmode_vehicle_gauges")||file.equals("nmode_vehicle_graphs"))return "칸 구성";
        if(file.equals("ui_language")||k.equals("language")||k.equals("torque_unit")||k.equals("grade_unit")||k.equals("grade_zero")||k.equals("rpm_step")||k.equals("clock_12h"))return "언어 · 단위";
        if(file.equals("car3d")||k.startsWith("car3d_"))return "내 차 3D";
        if(file.equals("neon_drive"))return "네온 드라이브";
        if(k.startsWith("float_"))return "플로팅 창";
        if(k.startsWith("cluster_"))return "화면 배치 · 순서";
        if(k.startsWith("mode_")||k.startsWith("lyric_")||k.equals("music_full")||k.equals("screen_fx")||k.equals("taxi_launch")||k.equals("tape_motion")||k.equals("open_at_start")||k.startsWith("rear_")||k.equals("cruise_mark"))return "화면 옵션";
        if(k.startsWith("tile_")||k.startsWith("overview_style_"))return "칸 구성";
        if(k.equals("theme")||k.equals("car_paint")||k.equals("sky_8bit")||k.startsWith("plate_")||k.startsWith("analog_")||k.startsWith("retro_"))return "테마 · 색";
        if(k.startsWith("engine_sound"))return "엔진 사운드";
        if(k.startsWith("shift_")||k.startsWith("downshift_")||k.startsWith("lambda_")||k.equals("redline")||k.equals("shift_target"))return "변속 알림";
        if(k.startsWith("speed_chime")||k.equals("fx_vol")||k.equals("cassette_click")||k.equals("tape_sound")||k.startsWith("gear_voice")||k.equals("drag_sound")||k.equals("dpf_chime")||k.startsWith("eco_coin"))return "알림음";
        if(k.startsWith("header_logo"))return "로고";
        if(k.startsWith("navi_"))return "내비";
        return "기타";
    }

    // ---- a small JSON reader (Android 4.2's org.json is not on the host test path) -------------------------------------
    private static String q(String s){
        StringBuilder b=new StringBuilder("\"");
        for(int i=0;i<s.length();i++){char c=s.charAt(i);
            if(c=='"'||c=='\\')b.append('\\').append(c);else if(c=='\n')b.append("\\n");else if(c=='\r')b.append("\\r");else if(c=='\t')b.append("\\t");
            else if(c<0x20)b.append(String.format("\\u%04x",(int)c));else b.append(c);}
        return b.append('"').toString();
    }
    private static int skip(String s,int i){while(i<s.length()&&Character.isWhitespace(s.charAt(i)))i++;return i;}
    private static IllegalArgumentException bad(int i){return new IllegalArgumentException("JSON error at "+i);}
    private static int value(String s,int i,Object[] r,int depth){
        if(i>=s.length()||depth>64)throw bad(i);   // depth: 50,000 "[" in one line overflowed the stack (an Error, past every catch) and killed the app (12-09)
        char c=s.charAt(i);
        if(c=='{'){Map<String,Object> m=new TreeMap<String,Object>();i=skip(s,i+1);
            if(i<s.length()&&s.charAt(i)=='}'){r[0]=m;return i+1;}
            while(true){if(i>=s.length()||s.charAt(i)!='"')throw bad(i);
                i=string(s,i,r);String k=(String)r[0];i=skip(s,i);if(i>=s.length()||s.charAt(i)!=':')throw bad(i);
                i=value(s,skip(s,i+1),r,depth+1);m.put(k,r[0]);i=skip(s,i);
                if(i<s.length()&&s.charAt(i)==','){i=skip(s,i+1);continue;}
                if(i<s.length()&&s.charAt(i)=='}'){r[0]=m;return i+1;}throw bad(i);}}
        if(c=='['){java.util.List<Object> l=new java.util.ArrayList<Object>();i=skip(s,i+1);
            if(i<s.length()&&s.charAt(i)==']'){r[0]=l;return i+1;}
            while(true){i=value(s,i,r,depth+1);l.add(r[0]);i=skip(s,i);
                if(i<s.length()&&s.charAt(i)==','){i=skip(s,i+1);continue;}
                if(i<s.length()&&s.charAt(i)==']'){r[0]=l;return i+1;}throw bad(i);}}
        if(c=='"')return string(s,i,r);
        for(String w:new String[]{"true","false","null"})if(s.startsWith(w,i)){r[0]=w.equals("null")?null:Boolean.valueOf(w);return i+w.length();}
        int e=i;while(e<s.length()&&"+-0123456789.eE".indexOf(s.charAt(e))>=0)e++;
        String n=s.substring(i,e);if(n.isEmpty())throw bad(i);
        try{if(n.indexOf('.')<0&&n.indexOf('e')<0&&n.indexOf('E')<0){long v=Long.parseLong(n);r[0]=v==(int)v?(Object)Integer.valueOf((int)v):(Object)Long.valueOf(v);}
            else r[0]=Float.valueOf(n);}catch(NumberFormatException x){throw bad(i);}
        return e;
    }
    private static int string(String s,int i,Object[] r){
        StringBuilder b=new StringBuilder();i++;
        while(i<s.length()){char c=s.charAt(i++);
            if(c=='"'){r[0]=b.toString();return i;}
            if(c!='\\'){b.append(c);continue;}
            if(i>=s.length())break;char n=s.charAt(i++);
            switch(n){case 'n':b.append('\n');break;case 't':b.append('\t');break;case 'r':b.append('\r');break;case 'b':b.append('\b');break;case 'f':b.append('\f');break;
                case 'u':if(i+4>s.length())throw bad(i);try{b.append((char)Integer.parseInt(s.substring(i,i+4),16));}catch(NumberFormatException x){throw bad(i);}i+=4;break;
                default:b.append(n);}}
        throw bad(i);
    }
}
