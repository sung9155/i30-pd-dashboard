package com.i30pd.seconddisplay;

import com.veloster.vehicle.FloatSettings;
import com.veloster.vehicle.SoundSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 소리 · 플로팅 설정's draft (SoundSheet): only the values changed on the phone (key → the row's stored int), shown over the
 * car's values as they are now. A value the car comes to have by itself is dropped, so the car's own later changes and the
 * car's values arriving after the screen opened never show as phone changes (12-10: they did, and 차로 보내기 sent them back).
 * Kept as text (save / load) so a change made without the car is still there next start. No Android: host-tested (DraftTest).
 */
public final class Draft {
    private final SoundSettings.Row[] rows;private final boolean floating;
    private final Map<String,Integer> edits=new TreeMap<String,Integer>();
    public Draft(SoundSettings.Row[] rows,boolean floating){this.rows=rows;this.floating=floating;}

    /** The car's values for every row (missing: the default); 플로팅: 모양 끔 shows 버튼 숨김 끔 (the dashboard's keepWayBack). */
    public Map<String,Object> car(Map<String,Object> cfg){
        Map<String,Object> m=new TreeMap<String,Object>();for(SoundSettings.Row r:rows)m.put(r.key,SoundSettings.box(r,SoundSettings.get(cfg,r)));
        if(floating)FloatSettings.keepWayBack(m);else com.veloster.vehicle.SynthSet.noShifts(m,cfg);return m;
    }
    /** What the screen shows: the car's values with the phone's changes over them. */
    public Map<String,Object> view(Map<String,Object> cfg){
        Map<String,Object> m=car(cfg);
        for(SoundSettings.Row r:rows){Integer v=edits.get(r.key);if(v!=null)m.put(r.key,SoundSettings.box(r,v));}
        return m;
    }
    /** A change. 플로팅: never the window off with 내 앱's button hidden (false: refused, or changed with it). */
    public boolean put(Map<String,Object> cfg,SoundSettings.Row r,int v){
        Map<String,Object> car=car(cfg),m=view(cfg);boolean ok=true;
        if(floating)ok=FloatSettings.put(m,r,v);else m.put(r.key,SoundSettings.box(r,v));
        edits.clear();for(SoundSettings.Row x:rows){int a=SoundSettings.get(m,x);if(a!=SoundSettings.get(car,x))edits.put(x.key,a);}
        return ok;
    }
    /** Drops the changes the car has now (it took them, or was set so itself). True: something went. */
    public boolean prune(Map<String,Object> cfg){
        Map<String,Object> car=car(cfg);boolean gone=false;
        for(SoundSettings.Row r:rows){Integer v=edits.get(r.key);if(v!=null&&SoundSettings.get(car,r)==r.clamp(v)){edits.remove(r.key);gone=true;}}
        return gone;
    }
    /** Takes these changes back. True: something went. */
    public boolean drop(String... keys){boolean gone=false;for(String k:keys)gone|=edits.remove(k)!=null;return gone;}
    /** The rows the phone changed (the car's values pruned first), in the rows' order. */
    public List<SoundSettings.Row> changed(Map<String,Object> cfg){
        prune(cfg);List<SoundSettings.Row> l=new ArrayList<SoundSettings.Row>();
        for(SoundSettings.Row r:rows)if(edits.containsKey(r.key))l.add(r);
        return l;
    }
    public boolean isEmpty(){return edits.isEmpty();}
    public void clear(){edits.clear();}

    /** One "key=value" per line. */
    public String save(){StringBuilder b=new StringBuilder();for(Map.Entry<String,Integer> e:edits.entrySet())b.append(e.getKey()).append('=').append(e.getValue()).append('\n');return b.toString();}
    /** Lines save() wrote; unknown keys and bad numbers are skipped. */
    public void load(String s){
        edits.clear();if(s==null)return;
        for(String l:s.split("\n")){int i=l.indexOf('=');if(i<=0)continue;String k=l.substring(0,i);
            for(SoundSettings.Row r:rows)if(r.key.equals(k))try{edits.put(k,r.clamp(Integer.parseInt(l.substring(i+1).trim())));}catch(NumberFormatException e){/* skipped */}}
    }
}
