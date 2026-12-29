package com.veloster.vehicle;

/** 내비 목적지 (from upstream 7c68a868 NaviDestination · Destination, owner 12-15): a place the phone app found (or only the
 *  words to search for), sent to the stock navigation through its own OpenAPI receiver. Upstream takes it over a web page on
 *  a Bluetooth PAN; here it comes over the phone link already up (CarOutlet command), no web server, no INTERNET permission.
 *  {"cmd":"dest","id":"<hex>","t":"route"|"way"|"search","n":name,"a":address,"la":"37.5","lo":"127.0"} -> {"ack":"dest","id":..,"r":..}
 *  r: sent (the broadcast went out; whether guidance started is not known), unavailable (no receiver, or it is off),
 *  failed, moving (only while stopped: speed 0 and fresh, no rear camera), wait (no fresh speed), dup (this id was sent
 *  already: the phone sending again after a reconnect), noroute (경유지 with no guidance on), slow (under 2.5 s after the last one sent), bad (the input). */
public final class NaviDest {
    /** VehicleDash: the stock navigation's receiver, and the car data's clock (elapsedRealtime). */
    public interface Sink{boolean present();boolean send(NaviDest d);long now();}
    public static volatile Sink sink;
    /** VehicleDash's car data (the speed and the rear camera); null: not stopped as far as anyone knows. */
    public static volatile Telemetry data;

    public static final String PACKAGE="com.mnsoft.navi",RECEIVER=PACKAGE+".message.NaviOpenAPIRecevier",   // sic: the navi's own spelling
        ACTION="com.hkmc.intent.action.",EXTRA="com.hkmc.navi.EXTRA_";
    public final String id,name,addr,lat,lon;public final boolean route,way;
    private NaviDest(String id,boolean route,boolean way,String name,String addr,String lat,String lon){this.id=id;this.route=route;this.way=way;this.name=name;this.addr=addr;this.lat=lat;this.lon=lon;}
    /** 경유지 (owner 12-27): ACTION_WAY_POINT, only while a route is guided (what the navi does without one is decided in its
     *  native code, not read); ACTION_ROUTE_SEARCH (a place) or ACTION_SEARCH (words the navi searches itself). */
    public String action(){return ACTION+(way?"ACTION_WAY_POINT":route?"ACTION_ROUTE_SEARCH":"ACTION_SEARCH");}
    /** The extras as upstream sends them: key (without EXTRA) and value, a String or an Integer. Decimal degree strings: the
     *  Korean receiver parses and scales them itself. */
    public Object[] extras(){
        if(!route)return new Object[]{"SEARCH",name};
        if(way)return new Object[]{"LONGITUDE",lon,"LATITUDE",lat,"KEYWORD",name,"ADDRESS",addr};
        return new Object[]{"LONGITUDE",lon,"LATITUDE",lat,"DISPLAY_LONGITUDE",lon,"DISPLAY_LATITUDE",lat,"KEYWORD",name,"ADDR",addr,"PHONENUM","","BG_SEARCH",Integer.valueOf(0)};
    }

    /** The phone's line as a destination, or null: upstream's checks (length, control and format characters, coordinates
     *  inside Korea, nothing extra on a search). */
    static NaviDest parse(String line){
        if(line==null||line.length()>1200)return null;
        java.util.Map<String,Object> j;try{j=SettingsBackup.parseJson(line);}catch(RuntimeException e){return null;}
        String id=s(j.get("id")),t=s(j.get("t")),n=s(j.get("n")),a=s(j.get("a")),la=s(j.get("la")),lo=s(j.get("lo"));
        if(id==null||!id.matches("[0-9a-f]{8,24}")||n==null||!text(n,100)||n.isEmpty())return null;
        if(a==null)a="";if(la==null)la="";if(lo==null)lo="";
        if(!text(a,160))return null;
        if("search".equals(t)){if(!a.isEmpty()||!la.isEmpty()||!lo.isEmpty())return null;return new NaviDest(id,false,false,n,"","","");}
        boolean way="way".equals(t);if(!way&&!"route".equals(t)||!coordinate(la,33,39)||!coordinate(lo,124,132))return null;
        return new NaviDest(id,true,way,n,a,la,lo);
    }
    private static String s(Object o){return o instanceof String?(String)o:null;}
    static boolean text(String v,int max){
        if(v.length()>max||!v.equals(v.trim()))return false;
        for(int i=0;i<v.length();i++){char c=v.charAt(i);if(Character.isISOControl(c)||Character.getType(c)==Character.FORMAT||c==0x2028||c==0x2029)return false;}
        return true;
    }
    static boolean coordinate(String v,int min,int max){
        if(!v.matches("[1-9][0-9]{1,2}(\\.[0-9]{1,8})?"))return false;
        double d=Double.parseDouble(v);return d>=min&&d<=max;
    }
    /** ready, moving or wait (upstream's Readings.navState): only while stopped, the speed under 2.5 s old. */
    static String stopped(Telemetry t,long now){
        if(t==null)return "wait";
        synchronized(t){
            if(t.rearCamera())return "moving";
            Telemetry.Sample v=t.sample(7,now);
            if(!v.valid||v.age(now)>=2500)return "wait";
            return v.value==0?"ready":"moving";
        }
    }
    /** One send at a time: the ids sent (the newest 64), 2.5 s between two. */
    static final class Gate{
        private final java.util.LinkedHashSet<String> sent=new java.util.LinkedHashSet<String>();private long last;
        synchronized String submit(Sink k,NaviDest d,String stopped,long now){
            if(d==null)return "bad";
            if(sent.contains(d.id))return "dup";
            if(!sent.isEmpty()&&now-last<2500)return "slow";
            if(!"ready".equals(stopped))return stopped;
            if(d.way&&!Tbt.current(now).active)return "noroute";
            if(k==null||!k.present())return "unavailable";
            boolean ok;try{ok=k.send(d);}catch(RuntimeException e){ok=false;}
            if(!ok)return "failed";
            last=now;sent.add(d.id);if(sent.size()>64)sent.remove(sent.iterator().next());
            return "sent";
        }
    }
    static final Gate GATE=new Gate();
    /** The command's answer (CarOutlet, the link's reader thread). */
    static String command(String line){
        Sink k=sink;long now=k==null?0:k.now();
        NaviDest d=parse(line);String r=GATE.submit(k,d,d==null?null:stopped(data,now),now);
        String id=null;java.util.regex.Matcher m=java.util.regex.Pattern.compile("\"id\"\\s*:\\s*\"([0-9a-f]{1,24})\"").matcher(line==null?"":line);if(m.find())id=m.group(1);
        return "{\"ack\":\"dest\""+(id!=null?",\"id\":\""+id+"\"":"")+",\"r\":\""+r+"\"}";
    }
}
