package com.veloster.vehicle;

import java.util.Map;

/**
 * 설정 가져오기 · 되돌리기 with the records a settings file also carries: 주유 기록 (FuelCheck) and 휠 다이노 (VirtualDyno). They stay in
 * the file, for a reset or a new head unit, but putting one back never takes away what the car recorded since: both lists
 * together, the newest kept as usual (12-26: an old backup put them back to the day it was made). Apart from SettingsBackup,
 * which My Apps compiles too without these classes. Plain Java: host-tested (CarBackupTest).
 */
public final class BackupRecords {
    private BackupRecords(){}
    private static final String UI=SettingsBackup.PREFS,DYNO=VirtualDyno.KEY,PIN="dyno_pin";

    /** SettingsBackup.imported, the car's own records kept. */
    public static Map<String,Map<String,Object>> imported(Map<String,Object> json,Map<String,? extends Map<String,?>> current){
        Map<String,Map<String,Object>> out=SettingsBackup.imported(json,current);
        Map<String,?> cur=current.get(UI);Map<String,Object> m=out.get(UI);if(cur==null||m==null)return out;
        String fuel=s(cur.get(FuelCheck.KEY)),dyno=s(cur.get(DYNO));
        if(fuel!=null)m.put(FuelCheck.KEY,FuelCheck.merge(fuel,s(m.get(FuelCheck.KEY))));
        VirtualDyno.Saved a=new VirtualDyno.Saved();
        if(dyno!=null&&a.decode(dyno)&&!a.list.isEmpty()){   // none here: the file's as they are, its 기준 with them
            a.merge(s(m.get(DYNO)));m.put(DYNO,a.encode());m.put(PIN,String.valueOf(a.pinned));}
        return out;
    }
    private static String s(Object o){return o instanceof String?(String)o:null;}
}
