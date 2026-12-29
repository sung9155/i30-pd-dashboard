package com.i30pd.seconddisplay;

import com.veloster.vehicle.MediaLine;
import com.veloster.vehicle.SettingsBackup;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 내비 목적지 on the phone (from upstream 7c68a868, its N Web page's search): Photon's answer (photon.komoot.io, no key, the
 *  same service as upstream) as places in Korea, the car's dest command, and the kept 최근 · 즐겨찾기 lists. The car checks
 *  the same limits again (NaviDest). Plain Java: host-tested (PlacesTest). */
final class Places {
    private Places(){}
    static final int RECENT=20,STARS=30;
    static final class Place{
        final boolean route;final String name,addr,lat,lon;
        Place(boolean route,String name,String addr,String lat,String lon){this.route=route;this.name=name;this.addr=addr;this.lat=lat;this.lon=lon;}
        /** The same place: its coordinates, or the words of a search. */
        String key(){return route?lat+","+lon:"?"+name;}
    }
    /** 보낼 목적지 comes up once per run, not again at each reconnect; kept again (연결 시 보내기 pressed once more), again. */
    static final class Once{
        private String key;
        void kept(){key=null;}
        boolean first(Place p){if(p==null||p.key().equals(key))return false;key=p.key();return true;}
    }
    /** Words for the navi to search itself (works offline), or null when empty. */
    static Place words(String q){String n=clean(q,100);return n.isEmpty()?null:new Place(false,n,"","","");}
    /** Upstream's text(): control and format characters to spaces, runs of spaces to one, at most n characters, trimmed. */
    static String clean(String s,int n){
        if(s==null)return "";StringBuilder b=new StringBuilder(s.length());
        for(int i=0;i<s.length();i++){char c=s.charAt(i);boolean bad=Character.isISOControl(c)||Character.getType(c)==Character.FORMAT||c==0x2028||c==0x2029;
            b.append(bad||Character.isWhitespace(c)?' ':c);}
        String t=b.toString().replaceAll(" +"," ").trim();if(t.length()>n)t=t.substring(0,n).trim();return t;
    }
    static boolean inKorea(double lat,double lon){return lat>=33&&lat<=39&&lon>=124&&lon<=132;}
    static String url(String q){
        try{return "https://photon.komoot.io/api/?q="+java.net.URLEncoder.encode(q,"UTF-8")+"&limit=15&bbox=124,33,132,39";}
        catch(java.io.UnsupportedEncodingException e){throw new IllegalStateException(e);}
    }
    /** Photon's GeoJSON: points in Korea, named or with an address, each place once (dup: the same name and address or a
     *  near spot, 12-17 "서울역" listed 회현동 세종대로 지하2 twice). */
    @SuppressWarnings("unchecked")
    static List<Place> photon(String json){
        List<Place> out=new ArrayList<Place>();java.util.HashSet<String> seen=new java.util.HashSet<String>();
        Object fs=SettingsBackup.parseJson(json).get("features");if(!(fs instanceof List))return out;
        for(Object o:(List<Object>)fs){
            if(!(o instanceof Map))continue;Map<String,Object> f=(Map<String,Object>)o;
            Object g=f.get("geometry"),pr=f.get("properties");if(!(g instanceof Map)||!(pr instanceof Map))continue;
            Map<String,Object> p=(Map<String,Object>)pr;Object xy=((Map<String,Object>)g).get("coordinates");
            if(!"Point".equals(((Map<String,Object>)g).get("type"))||!"KR".equals(p.get("countrycode"))||!(xy instanceof List)||((List<Object>)xy).size()<2)continue;
            Object x=((List<Object>)xy).get(0),y=((List<Object>)xy).get(1);if(!(x instanceof Number)||!(y instanceof Number))continue;
            double lon=((Number)x).doubleValue(),lat=((Number)y).doubleValue();if(!inKorea(lat,lon))continue;
            java.util.LinkedHashSet<String> parts=new java.util.LinkedHashSet<String>();
            for(String k:new String[]{"state","city","county","district",p.get("street")!=null?"street":"locality","housenumber"}){Object v=p.get(k);if(v!=null&&!String.valueOf(v).isEmpty())parts.add(String.valueOf(v));}
            StringBuilder a=new StringBuilder();for(String s:parts)a.append(a.length()>0?" ":"").append(s);
            String addr=clean(a.toString(),160),name=clean(p.get("name") instanceof String?(String)p.get("name"):"",100);
            if(name.isEmpty()){name=clean(addr,100);addr="";}
            if(name.isEmpty())continue;
            Place pl=new Place(true,name,addr,deg(lat),deg(lon));if(seen.add(pl.key())&&!dup(out,pl))out.add(pl);
        }
        return out;
    }
    /** Closer than this (m), the same spot whatever its name; the same name, this far apart is still the same place. */
    static final double SAME_SPOT_M=20,SAME_NAME_M=150;
    /** p is already listed: the same name and address, or the same name close by, or any place on the same spot. */
    static boolean dup(List<Place> l,Place p){
        for(Place o:l){if(o.route!=p.route)continue;boolean name=o.name.equals(p.name);
            if(name&&o.addr.equals(p.addr))return true;
            double m=metres(o,p);if(m<SAME_SPOT_M||name&&m<SAME_NAME_M)return true;}
        return false;
    }
    /** Two places apart, metres (flat: a city block, not across the country). */
    static double metres(Place a,Place b){
        try{double la=Double.parseDouble(a.lat),lb=Double.parseDouble(b.lat),dx=(Double.parseDouble(a.lon)-Double.parseDouble(b.lon))*Math.cos(Math.toRadians((la+lb)/2)),dy=la-lb;
            return Math.sqrt(dx*dx+dy*dy)*111195;}
        catch(NumberFormatException e){return Double.MAX_VALUE;}
    }
    static String deg(double d){return String.format(Locale.US,"%.6f",d);}
    /** The car's command (CarOutlet "dest", NaviDest); id: hex, new for each press of 보내기. */
    static String line(Place p,String id){return line(p,id,false);}
    /** way: 경유지, a place only. */
    static String line(Place p,String id,boolean way){
        StringBuilder b=new StringBuilder(200).append("{\"cmd\":\"dest\",\"id\":\"").append(id).append("\",\"t\":\"").append(way&&p.route?"way":p.route?"route":"search").append("\",\"n\":");
        MediaLine.json(b,p.name);b.append(",\"a\":");MediaLine.json(b,p.addr);
        return b.append(",\"la\":\"").append(p.lat).append("\",\"lo\":\"").append(p.lon).append("\"}").toString();
    }
    /** 내비 검색 (from upstream 3a23e795): the car asks its stock navigation (CarOutlet "navsearch" → NaviSearch); at most 60
     *  characters, like the car checks. */
    static String naviLine(String q,String id){
        StringBuilder b=new StringBuilder(120).append("{\"cmd\":\"navsearch\",\"id\":\"").append(id).append("\",\"q\":");
        MediaLine.json(b,q.length()>60?q.substring(0,60).trim():q);return b.append('}').toString();
    }
    /** The car's list ([[name,addr,metres,lat,lon,fuel],..], nearest first) as places, each one's row (distance · address ·
     *  fuel price) into rows. Anything odd in a row: the row is skipped. */
    @SuppressWarnings("unchecked")
    static List<Place> navi(Object l,List<String> rows){
        List<Place> out=new ArrayList<Place>();if(!(l instanceof List))return out;
        for(Object o:(List<Object>)l){
            if(!(o instanceof List)||((List<Object>)o).size()<6)continue;List<Object> r=(List<Object>)o;
            String name=clean(str(r.get(0)),100),addr=clean(str(r.get(1)),160),la=str(r.get(3)),lo=str(r.get(4)),fuel=str(r.get(5));
            double lat,lon;try{lat=Double.parseDouble(la);lon=Double.parseDouble(lo);}catch(NumberFormatException e){continue;}
            if(name.isEmpty()||!inKorea(lat,lon))continue;
            int m=r.get(2) instanceof Number?((Number)r.get(2)).intValue():-1;
            StringBuilder t=new StringBuilder(name).append('\n');
            if(m>=0)t.append(m<1000?m+" m":String.format(Locale.US,"%.1f km",m/1000.0));
            if(!addr.isEmpty())t.append(m>=0?" · ":"").append(addr);
            if(fuel.matches("[1-9][0-9]{2,4}"))t.append(" · ").append(String.format(Locale.US,"%,d",Integer.parseInt(fuel))).append("원");
            out.add(new Place(true,name,addr,deg(lat),deg(lon)));if(rows!=null)rows.add(t.toString());
        }
        return out;
    }
    /** A kept list as one string ({"l":[{"t","n","a","la","lo"},..]}). */
    static String save(List<Place> l){
        StringBuilder b=new StringBuilder("{\"l\":[");
        for(int i=0;i<l.size();i++){Place p=l.get(i);if(i>0)b.append(',');b.append("{\"t\":\"").append(p.route?"route":"search").append("\",\"n\":");MediaLine.json(b,p.name);
            b.append(",\"a\":");MediaLine.json(b,p.addr);b.append(",\"la\":\"").append(p.lat).append("\",\"lo\":\"").append(p.lon).append("\"}");}
        return b.append("]}").toString();
    }
    @SuppressWarnings("unchecked")
    static List<Place> load(String s,int max){
        List<Place> out=new ArrayList<Place>();if(s==null||s.isEmpty())return out;
        try{Object l=SettingsBackup.parseJson(s).get("l");if(l instanceof List)for(Object o:(List<Object>)l){
            if(!(o instanceof Map)||out.size()>=max)continue;Map<String,Object> m=(Map<String,Object>)o;
            String n=str(m.get("n"));if(n.isEmpty())continue;
            out.add("route".equals(m.get("t"))?new Place(true,n,str(m.get("a")),str(m.get("la")),str(m.get("lo"))):new Place(false,n,"","",""));}}
        catch(RuntimeException e){/* a broken list: empty */}
        return out;
    }
    private static String str(Object o){return o instanceof String?(String)o:"";}
    /** p first in l (once), at most max. */
    static List<Place> front(List<Place> l,Place p,int max){
        List<Place> out=new ArrayList<Place>();out.add(p);
        for(Place x:l)if(!x.key().equals(p.key())&&out.size()<max)out.add(x);
        return out;
    }
    /** l with its i-th moved to to (clamped): 위로 · 아래로 · 맨 위로 in 즐겨찾기. */
    static List<Place> move(List<Place> l,int i,int to){
        List<Place> out=new ArrayList<Place>(l);if(i<0||i>=out.size())return out;
        Place p=out.remove(i);out.add(Math.max(0,Math.min(out.size(),to)),p);return out;
    }
    /** p under a new name (이름 바꾸기); a search's words are its name, so they change too. Blank: null. */
    static Place named(Place p,String name){String n=clean(name,100);return n.isEmpty()?null:new Place(p.route,n,p.addr,p.lat,p.lon);}
    static int find(List<Place> l,Place p){for(int i=0;i<l.size();i++)if(l.get(i).key().equals(p.key()))return i;return -1;}
    /** The car's answer as the toast; null: nothing to say (dup: sent already). */
    static String result(String r){
        if("sent".equals(r))return "내비로 보냄";
        if("unavailable".equals(r))return "순정 내비 사용 불가";
        if("moving".equals(r)||"wait".equals(r))return "정차 중에만";
        if("noroute".equals(r))return "안내 중에만";
        if("slow".equals(r))return "잠시 후 다시";
        if("dup".equals(r))return null;
        return "보내기 실패";
    }
}
