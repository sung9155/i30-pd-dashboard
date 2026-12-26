package com.i30pd.seconddisplay;

import com.veloster.vehicle.SoundSettings;
import com.veloster.vehicle.SynthSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** 폰 엔진음's own engine (owner 12-23): one of the owner's 17 synthesizer engines, kept on this phone (SoundSheet's phone page,
 *  a Draft over BASE) and never the car's 소리 종류. The names are SynthSet's, the car's own words. The app's
 *  own 저음 row is left out: the phone plays the pages as they are; 변속음 too (it is tuned for the car). No Android: host-tested. */
public final class PhoneVoice {
    private PhoneVoice(){}
    static final SoundSettings.Row[] ROWS;
    static{List<SoundSettings.Row> l=new ArrayList<SoundSettings.Row>();for(SoundSettings.Row r:SynthSet.ROWS)if(plain(r))l.add(r);ROWS=l.toArray(new SoundSettings.Row[0]);}
    /** Before anything is chosen: 로드's 핫해치 4기통, every slider at the page's default. */
    static final Map<String,Object> BASE=new TreeMap<String,Object>();
    static{BASE.put(SynthSet.KIND.key,SynthSet.A);BASE.put(SynthSet.ENGINE_A.key,0);SynthSet.pagePops(BASE);}
    private static boolean plain(SoundSettings.Row r){return !r.key.equals("engine_sound_synth_bass")&&!SynthSet.shift(r);}
    /** l without what the phone has not (SynthSet.main, fine). */
    static List<SoundSettings.Row> only(SoundSettings.Row[] l){List<SoundSettings.Row> o=new ArrayList<SoundSettings.Row>();for(SoundSettings.Row r:l)if(plain(r))o.add(r);return o;}
    /** What 기본값으로 puts back. */
    static List<SoundSettings.Row> resets(int[] v){return only(SynthSet.resets(v));}
    /** r's default here: the page's own, where the car's differs (팝 빈도). */
    static int def(SoundSettings.Row r){Object o=BASE.get(r.key);return o instanceof Integer?(Integer)o:r.def;}
    static String name(int[] v){SoundSettings.Row r=SynthSet.engine(v[SynthSet.KIND.at]);return r.names[v[r.at]];}
}
