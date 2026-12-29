package com.i30pd.seconddisplay;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The dashboard's outlet lines (CarOutlet, protocol 2): {"hello":2,..}, {"labels":[..]} (the key list), then
 *  {"seq":..,"shift":..,"v":[..]} with the values in labels order (null when not valid), {"hb":at} after a quiet second,
 *  {"pong":t} / {"ack":..} answering our commands. Protocol 1 senders (no hello, no heartbeat) read the same. Lines it does
 *  not know are skipped. Plain Java so the host tests run it. Not thread-safe: one reader thread feeds it. */
public final class Frame {
    private static final Pattern STR=Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\""),
        FIELD=Pattern.compile("\"(\\w+)\":(\"[^\"]*\"|true|false|-?[0-9.eE+-]+)");
    public static final int NONE=0,STATE=1,LABELS=2,HELLO=3,HEARTBEAT=4,PONG=5,ACK=6,CFG=7,TAXI=8,MAINT=9,POWER=10,UP=11,MEDIA=12,LOC=13,NAVI=14,TRIPS=15,CRASH=16,DYNO=17,ARTP=18,SUMS=19,PEAKS=20,BTLOG=21,LANE=22;
    /** What only a live line may change: the car's settings, curve, meter, records and answers (a replay of an old drive is not this car now). */
    public static boolean liveOnly(int kind){return kind==CFG||kind==POWER||kind==TAXI||kind==MAINT||kind==ACK||kind==UP||kind==MEDIA||kind==LOC||kind==NAVI||kind==TRIPS||kind==CRASH||kind==DYNO||kind==ARTP||kind==SUMS||kind==PEAKS||kind==BTLOG||kind==LANE;}
    /** The last cfg line's values (null in it: back to the default) and whether it was the whole set. */
    public Map<String,Object> cfg;public boolean cfgFull;
    /** The last taxi line's values (protocol 4: the head unit's meter, TaxiCluster.line). */
    public Map<String,Object> taxi;
    /** Protocol 5: the last {"maint"} line (the car's 정비 records, odometer, change times) and the last ack line as JSON. */
    public Map<String,Object> maint,ack;
    /** The last {"power"} line's curve (PowerCurve.encode()): the car's learned 출력·토크. */
    public String power;
    /** The last {"dyno"} line (VirtualDyno.Saved.encode()): the car's kept 휠 다이노 results. */
    public String dyno,sums;
    /** The last {"peaks"} line's "p" (Peaks.line): the car's 최고값. */
    public Object peaks;
    /** The last {"media"} line (CarOutlet, MediaLine): the car's track now and whether it has its art. */
    public Map<String,Object> media;
    /** The last {"artp"} line (CarOutlet.artStep): a part of the car's album art, or none / same (issue #11). */
    public Map<String,Object> artp;
    /** The last {"navi"} line (CarOutlet.naviLine): the navigation's next turn, a camera ahead; {"navi":0} for none. */
    public Map<String,Object> navi;
    /** The last {"loc":1,"g":"37.6,127.0"} line's cell (Wx.locLine): where the car is, to 0.1°, for the weather (WxFetch). */
    public String loc;
    /** The last {"trips":1,"l":[..]} line's drive summaries (the car's TripSummary, newest first). */
    public java.util.List<Map<String,Object>> trips;
    /** The last {"crash":1,"l":[{"id":ms,"t":text}..]} line's records (the car app's CarCrash, newest first). */
    public java.util.List<Map<String,Object>> crash;
    /** The last {"btlog":1,"l":[text..]} line: the car's tries to reach a phone, with CarPlay on / off / unknown (LinkRetry). */
    public java.util.List<String> btlog;
    /** The last {"lane"} line (CarOutlet.lane): the car's 크루즈 · 차로 bits, 0 nothing to show. */
    public int lane;
    private String[] labels;
    /** Values by label of the last state line; null until labels and a state line came. */
    public Map<String,Double> values;
    /** seq, at, fuel, trans, shift, leds, downs of the last state line, as text; hello's and ack's fields too. */
    public final Map<String,String> fields=new HashMap<String,String>();
    /** What the last line was (NONE: not ours). */
    public int kind;
    /** The sender's protocol (1 until a hello says more), its torque unit (Telemetry.setTorqueUnit), the last pong's t. */
    public int proto=1,torque;public long pong=-1;
    /** The last state line's '—' 이유 (CarEngine.why, "why"): 0 when the car's values all come. */
    public int why;

    public String[] labels(){return labels;}

    /** One line; false unless it was a state line (garbage, a state line before any labels, the other kinds: see kind).
     *  A recording's "<ms> " prefix is skipped. */
    public boolean feed(String line){
        kind=NONE;
        if(line==null)return false;int b=line.indexOf('{');if(b<0)return false;line=line.substring(b).trim();
        if(line.startsWith("{\"labels\":[")){
            java.util.ArrayList<String> l=new java.util.ArrayList<String>();Matcher m=STR.matcher(line.substring(10));
            while(m.find()){String k=m.group(1).replace("\\\"","\"").replace("\\\\","\\");
                l.add(k.startsWith(com.veloster.vehicle.Telemetry.LIFE_KEY_V1)?null:k.equals(com.veloster.vehicle.Telemetry.OIL_ECU_KEY_V1)?com.veloster.vehicle.Telemetry.LABELS[com.veloster.vehicle.Telemetry.OIL_ECU]:k);}   // slot 82's key from before (Telemetry.key); an older car's clutch life (candidate E): dropped
            labels=l.toArray(new String[0]);kind=LABELS;return false;
        }
        if(line.startsWith("{\"hello\":")){fields(line);proto=num("hello",1);torque=num("torque",0);kind=HELLO;return false;}
        if(line.startsWith("{\"hb\":")){kind=HEARTBEAT;return false;}
        if(line.startsWith("{\"up\":")){fields(line);kind=UP;return false;}   // 차 업데이트 (CarUpdate, BtUpdate): the car's side of a transfer
        if(line.startsWith("{\"media\":")){try{media=com.veloster.vehicle.SettingsBackup.parseJson(line);kind=MEDIA;}catch(RuntimeException e){/* a broken line: skipped */}return false;}
        if(line.startsWith("{\"artp\":")){try{artp=com.veloster.vehicle.SettingsBackup.parseJson(line);kind=ARTP;}catch(RuntimeException e){/* a broken line: skipped */}return false;}
        if(line.startsWith("{\"navi\":")){try{navi=com.veloster.vehicle.SettingsBackup.parseJson(line);kind=NAVI;}catch(RuntimeException e){/* a broken line: skipped */}return false;}
        if(line.startsWith("{\"lane\":")){fields(line);lane=num("lane",0);kind=LANE;return false;}
        if(line.startsWith("{\"loc\":")){fields(line);String g=fields.get("g");if(g!=null&&WxFetch.cell(g)!=null){loc=g;kind=LOC;}return false;}
        if(line.startsWith("{\"trips\":")){try{trips=list(line);kind=TRIPS;}catch(RuntimeException e){/* a broken line: skipped */}return false;}
        if(line.startsWith("{\"crash\":")){try{crash=list(line);kind=CRASH;}catch(RuntimeException e){/* a broken line: skipped */}return false;}
        if(line.startsWith("{\"btlog\":")){try{Object l=com.veloster.vehicle.SettingsBackup.parseJson(line).get("l");java.util.List<String> o=new java.util.ArrayList<String>();
            if(l instanceof java.util.List)for(Object x:(java.util.List<?>)l)if(x instanceof String&&o.size()<16)o.add((String)x);btlog=o;kind=BTLOG;}catch(RuntimeException e){/* a broken line: skipped */}return false;}
        if(line.startsWith("{\"sums\":")){sums=line;kind=SUMS;return false;}   // the car's TRIP · 에코 · 기록 numbers (CarSums)
        if(line.startsWith("{\"peaks\":")){try{peaks=com.veloster.vehicle.SettingsBackup.parseJson(line).get("p");kind=PEAKS;}catch(RuntimeException e){/* a broken line: skipped */}return false;}
        if(line.startsWith("{\"dyno\":")){fields(line);dyno=fields.get("c");kind=DYNO;return false;}
        if(line.startsWith("{\"power\":")){fields(line);power=fields.get("c");kind=POWER;return false;}
        if(line.startsWith("{\"pong\":")){fields(line);try{pong=Long.parseLong(fields.get("pong"));}catch(NumberFormatException e){pong=-1;}kind=PONG;return false;}
        if(line.startsWith("{\"ack\":")){fields(line);try{ack=com.veloster.vehicle.SettingsBackup.parseJson(line);}catch(RuntimeException e){ack=null;}kind=ACK;return false;}
        if(line.startsWith("{\"maint\":")){
            try{maint=com.veloster.vehicle.SettingsBackup.parseJson(line);kind=MAINT;}catch(RuntimeException e){/* a broken line: skipped */}
            return false;}
        if(line.startsWith("{\"cfg\":")){   // protocol 3: the dashboard's screen settings, all ("full") or what changed
            try{Map<String,Object> j=com.veloster.vehicle.SettingsBackup.parseJson(line);Object v=j.get("v");
                if(v instanceof Map){@SuppressWarnings("unchecked") Map<String,Object> m=(Map<String,Object>)v;cfg=m;cfgFull=Boolean.TRUE.equals(j.get("full"));kind=CFG;}}
            catch(RuntimeException e){/* a broken line: skipped */}
            return false;}
        if(line.startsWith("{\"taxi\":")){
            try{Map<String,Object> j=com.veloster.vehicle.SettingsBackup.parseJson(line);if(j!=null){taxi=j;kind=TAXI;}}
            catch(RuntimeException e){/* a broken line: skipped */}
            return false;}
        int v=line.indexOf("\"v\":[");
        if(labels==null||v<0)return false;
        int e=line.indexOf(']',v);if(e<0)return false;
        String[] p=line.substring(v+5,e).split(",");
        Map<String,Double> out=new HashMap<String,Double>();
        for(int i=0;i<p.length&&i<labels.length;i++){
            String s=p[i].trim();if(s.isEmpty()||s.equals("null"))continue;
            if(labels[i]!=null)try{double d=Double.parseDouble(s);if(!Double.isNaN(d)&&!Double.isInfinite(d))out.put(labels[i],d);}catch(NumberFormatException x){/* skip one bad value */}   // NaN / 1e309: no value (a 1e309 rpm made 주행's MAX 2147483647, 12-09)
        }
        fields(line.substring(0,v));why=num("why",0);
        values=out;kind=STATE;return true;
    }
    private void fields(String s){fields.clear();Matcher m=FIELD.matcher(s);   // this line's only: no stale "shift", no growth from noise
        while(m.find())fields.put(m.group(1),m.group(2).replace("\"",""));}
    private int num(String k,int d){try{return Integer.parseInt(fields.get(k));}catch(RuntimeException e){return d;}}

    /** A command line for the sender (CarOutlet.command). */
    public static String ping(long t){return "{\"cmd\":\"ping\",\"t\":"+t+"}";}
    public static String taxi(String a){return "{\"cmd\":\"taxi\",\"a\":\""+a+"\"}";}
    /** 음악 keys: -1 ◀◀, 0 ▶/❚❚, 1 ▶▶ (the car presses them as its own, issue #11). */
    public static String media(int k){return "{\"cmd\":\"media\",\"k\":"+k+"}";}
    /** 드래그's 측정 준비 / 취소 pressed here: the car's 드래그 screen too, when it shows it. */
    public static String drag(boolean on){return "{\"cmd\":\"drag\",\"on\":"+on+"}";}
    public static String rec(boolean on){return "{\"cmd\":\"rec\",\"on\":"+on+"}";}
    /** This phone shows a 대기 단 (the 파워트레인 screen) or no longer: the car asks the TCU's 01A5 every second meanwhile. */
    public static String gears(boolean on){return "{\"cmd\":\"gears\",\"on\":"+on+"}";}
    public static String psound(boolean on){return "{\"cmd\":\"psound\",\"on\":"+on+"}";}   // 폰 엔진음: this phone makes the engine sound, the car's own rests (CarOutlet.phoneSound; again every 2 s)
    /** Longest line taken (chars): a backup reply is tens of KB; past this a line is skipped whole. */
    public static final int MAX_LINE=1<<20;
    /** A {"x":1,"l":[{..},..]} line's objects. */
    private static java.util.List<Map<String,Object>> list(String line){
        Object l=com.veloster.vehicle.SettingsBackup.parseJson(line).get("l");java.util.List<Map<String,Object>> out=new java.util.ArrayList<Map<String,Object>>();
        if(l instanceof java.util.List)for(Object o:(java.util.List<?>)l)if(o instanceof Map){@SuppressWarnings("unchecked") Map<String,Object> m=(Map<String,Object>)o;out.add(m);}
        return out;
    }
    /** BufferedReader.readLine with a ceiling: a line over max comes back "" (nothing to show), so a stream without a newline
     *  cannot fill the memory. "\r" at the end goes. Null at the end of the stream. */
    public static String readLine(java.io.Reader r,StringBuilder b,int max)throws java.io.IOException{
        b.setLength(0);boolean over=false;int c;
        while((c=r.read())!=-1){
            if(c=='\n'){if(over)return "";int n=b.length();if(n>0&&b.charAt(n-1)=='\r')b.setLength(n-1);return b.toString();}
            if(over)continue;
            if(b.length()>=max){over=true;b.setLength(0);continue;}
            b.append((char)c);
        }
        return over||b.length()==0?null:b.toString();
    }
}
