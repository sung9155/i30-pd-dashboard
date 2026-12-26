package com.i30pd.seconddisplay;

import com.veloster.vehicle.MaintItems;
import com.veloster.vehicle.SettingsBackup;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 폰에서 정비 기록 · 설정 편집 (protocol 5, the head unit's RemoteEdits): edits made here, with or without the car, wait as
 * 보낼 것 (kept in the preferences as text, one JSON line each; a newer edit of the same item replaces the waiting one). On
 * a connection the car's values come first ({"maint":1,..}: records, odometer, change times); only then the waiting edits
 * go, each once per connection. The car answers each: saved / applied (gone from 보낼 것), waiting (it waits for 0 km/h),
 * older (the car's later change stays), refused (why). Each answer leaves one line in the results. No Android: host-tested.
 */
public final class Edits {
    public static final class Edit { public int id;public long at;public String line,what;public boolean sent,waiting; }
    public final List<Edit> pending=new ArrayList<Edit>();
    /** The newest answers first, one line each. */
    public final List<String> results=new ArrayList<String>();
    /** The car's last {"maint"} line: null until it came on this connection. */
    public Map<String,Object> car;
    private int nextId=1;

    /** A record edit: only what was typed (-1 / 0: left as the car has it). */
    public Edit maint(MaintItems.Id it,int km,int date,int everyKm,int everyMo,int dot,long at){
        String item=it.name().toLowerCase(Locale.US);
        return add("maint:"+item,MaintItems.label(it),"{\"cmd\":\"edit\",\"id\":%d,\"at\":"+at+",\"maint\":\""+item+"\",\"km\":"+km+",\"date\":"+date
            +",\"every_km\":"+everyKm+",\"every_mo\":"+everyMo+",\"dot\":"+dot+"}",at);
    }
    /** A setting edit (Boolean, Integer, Float or String). */
    public Edit setting(String key,Object v,long at){return setting(key,v,at,key);}
    /** what: the setting's name as the list shows it. */
    public Edit setting(String key,Object v,long at,String what){
        String j=v instanceof String?"\""+((String)v).replace("\\","\\\\").replace("\"","\\\"")+"\"":String.valueOf(v);
        return add("key:"+key,what,"{\"cmd\":\"edit\",\"id\":%d,\"at\":"+at+",\"key\":\""+key+"\",\"v\":"+j.replace("%","%%")+"}",at);   // a % in a string value is no format
    }
    /** 차 설정 되돌리기: a whole backup (SettingsBackup JSON, one line) for the car to import at 0 km/h. */
    public Edit restore(String json,long at,String what){
        return add("restore",what,"{\"cmd\":\"edit\",\"id\":%d,\"at\":"+at+",\"restore\":"+oneLine(json).replace("%","%%")+"}",at);
    }
    /** JSON on one line, without the blanks between its values (the car indents each by 6: 1.5 KB of a backup). */
    public static String oneLine(String json){
        StringBuilder b=new StringBuilder(json.length());boolean in=false;
        for(int i=0;i<json.length();i++){char c=json.charAt(i);
            if(in&&c=='\\'&&i+1<json.length()){b.append(c).append(json.charAt(++i));continue;}
            if(c=='"')in=!in;if(c=='\r'||c=='\n'||!in&&(c==' '||c=='\t'))continue;b.append(c);}
        return b.toString();
    }
    private Edit add(String slot,String what,String fmt,long at){
        for(Iterator<Edit> i=pending.iterator();i.hasNext();){Edit e=i.next();if(slot.equals(slotOf(e)))i.remove();}   // the newer edit replaces the waiting one
        Edit e=new Edit();e.id=nextId++;e.at=at;e.what=what;e.line=String.format(Locale.US,fmt,e.id);pending.add(e);return e;
    }
    private static String slotOf(Edit e){if(e.line.contains("\"restore\":"))return "restore";int m=e.line.indexOf("\"maint\":\"");if(m>=0)return "maint:"+e.line.substring(m+9,e.line.indexOf('"',m+9));
        int k=e.line.indexOf("\"key\":\"");return k<0?"":"key:"+e.line.substring(k+7,e.line.indexOf('"',k+7));}

    /** The value of a setting edit still waiting for the car (sent or not), or null: a whole number or true / false only. */
    public Object waiting(String key){
        for(Edit e:pending){if(!("key:"+key).equals(slotOf(e)))continue;int v=e.line.indexOf("\"v\":");if(v<0)return null;
            String t=e.line.substring(v+4,e.line.length()-1);if(t.equals("true")||t.equals("false"))return Boolean.valueOf(t);
            try{return Integer.valueOf(t);}catch(NumberFormatException x){return null;}}
        return null;
    }
    /** The car's values came (a {"maint"} line): the waiting edits may go now. */
    public void car(Map<String,Object> m){car=m;}
    /** The lines to send now: none before the car's values came, each waiting edit once per connection. */
    public List<String> due(){
        List<String> out=new ArrayList<String>();if(car==null)return out;
        for(Edit e:pending)if(!e.sent){e.sent=true;out.add(e.line);}
        return out;
    }
    /** The link went: the next connection pulls the car's values again and sends what still waits. How many had gone without
     *  the car's answer (owner 12-10: those are not shown as sent; 보내기 실패). */
    public int offline(){car=null;int cut=0;for(Edit e:pending){if(e.sent&&!e.waiting)cut++;e.sent=false;}return cut;}
    /** An {"ack":"edit"} line's values. */
    public void ack(Map<String,Object> a){
        Object o=a.get("id");if(!(o instanceof Number))return;int id=((Number)o).intValue();
        String state=String.valueOf(a.get("state")),why=a.get("why") instanceof String?(String)a.get("why"):"";
        for(Iterator<Edit> i=pending.iterator();i.hasNext();){Edit e=i.next();if(e.id!=id)continue;
            if(state.equals("waiting")){e.waiting=true;result(e.what+": 정차 시 적용");return;}
            i.remove();
            if(state.equals("applied"))applied(id,System.currentTimeMillis());else before.remove(id);
            result(e.what+": "+(state.equals("saved")?"저장됨 · 폰 값":state.equals("applied")?"적용됨 · 폰 값"
                :state.equals("older")?"차 값 유지 · 차 수정이 최신":"거부 · "+why));
            return;}
    }
    // ---- 되돌리기 (B2, owner 12-19): the car's values before a group of setting edits, kept once the car applied them ----
    /** Edit id → {key, the car's value before it, its name}: noted when the edit goes (MainActivity.sendEdits, the car's cfg). */
    private final java.util.TreeMap<Integer,Object[]> before=new java.util.TreeMap<Integer,Object[]>();
    /** The last group the car applied ({key, value before, name} each) and when (wall ms): 되돌리기 sends these back. */
    public final List<Object[]> last=new ArrayList<Object[]>();public long lastAt;
    /** Applied answers this close together are one group (the car applies its waiting edits at once, RemoteEdits.tick). */
    public static final long GROUP_MS=3000;
    /** A setting edit's key, null for a record or a restore. */
    public static String keyOf(Edit e){String s=slotOf(e);return s.startsWith("key:")?s.substring(4):null;}
    /** The car's value of e's setting before it (old: null, the car never said: nothing to go back to). */
    public void before(Edit e,Object old){String k=keyOf(e);if(k!=null&&old!=null&&!before.containsKey(e.id))before.put(e.id,new Object[]{k,old,e.what});}
    private void applied(int id,long now){Object[] b=before.remove(id);if(b==null)return;
        if(now-lastAt>GROUP_MS)last.clear();lastAt=now;
        for(Iterator<Object[]> i=last.iterator();i.hasNext();)if(i.next()[0].equals(b[0]))i.remove();last.add(b);}
    /** The last group's names for the screen ("테마 · 외 2"), "" when there is none. */
    public String lastName(){return last.isEmpty()?"":last.get(0)[2]+(last.size()>1?" · 외 "+(last.size()-1):"");}
    /** 되돌리기: the last group's old values as new edits (each its own, as any setting edit), the group gone. */
    public int undo(long at){int n=0;for(Object[] b:last){setting((String)b[0],b[1],at,(String)b[2]);n++;}last.clear();return n;}

    private void result(String s){results.add(0,s);while(results.size()>8)results.remove(results.size()-1);}
    /** The car's record of an item, from its last {"maint"} line (null: none, or not received). */
    @SuppressWarnings("unchecked")
    public MaintItems.Rec carRec(MaintItems.Id it){
        if(car==null||!(car.get("items") instanceof Map))return null;Object o=((Map<String,Object>)car.get("items")).get(it.name().toLowerCase(Locale.US));
        if(!(o instanceof Map))return null;Map<String,Object> m=(Map<String,Object>)o;MaintItems.Rec r=new MaintItems.Rec();
        r.km=n(m.get("km"),-1);r.date=n(m.get("date"),0);r.everyKm=n(m.get("every_km"),-1);r.everyMo=n(m.get("every_mo"),-1);r.dot=n(m.get("dot"),0);return r;
    }
    public float odo(){Object o=car==null?null:car.get("odo");return o instanceof Number?((Number)o).floatValue():Float.NaN;}
    private static int n(Object o,int d){return o instanceof Number?((Number)o).intValue():d;}

    // ---- kept in the preferences ----
    public String save(){StringBuilder b=new StringBuilder();for(Edit e:pending)b.append(e.at).append('\t').append(e.what.replace('\t',' ')).append('\t').append(e.line).append('\n');
        b.append("#results");for(String r:results)b.append('\t').append(r.replace('\t',' '));
        if(!last.isEmpty()){b.append("\n#undo\t").append(lastAt);for(Object[] u:last)b.append('\t').append(u[0]).append('\u001f').append(ApplyState.json(u[1])).append('\u001f').append(String.valueOf(u[2]).replace('\t',' '));}   // 마지막 묶음 보관
        return b.toString();}
    public void load(String s){
        pending.clear();results.clear();last.clear();lastAt=0;if(s==null)return;
        for(String l:s.split("\n")){
            if(l.startsWith("#undo\t")){String[] p=l.split("\t");try{lastAt=Long.parseLong(p[1]);}catch(NumberFormatException x){continue;}
                for(int i=2;i<p.length;i++){String[] u=p[i].split("\u001f",3);if(u.length<3)continue;
                    try{Object v=SettingsBackup.parseJson("{\"v\":"+u[1]+"}").get("v");if(v!=null)last.add(new Object[]{u[0],v,u[2]});}catch(RuntimeException x){/* dropped */}}
                continue;}
            if(l.startsWith("#results")){String[] p=l.split("\t");for(int i=1;i<p.length;i++)results.add(p[i]);continue;}
            String[] p=l.split("\t",3);if(p.length<3)continue;
            try{SettingsBackup.parseJson(p[2]);Edit e=new Edit();e.at=Long.parseLong(p[0]);e.what=p[1];e.line=p[2];
                Object id=SettingsBackup.parseJson(p[2]).get("id");e.id=id instanceof Number?((Number)id).intValue():0;nextId=Math.max(nextId,e.id+1);pending.add(e);}
            catch(RuntimeException x){/* a damaged line: dropped */}}
    }
}
