"""The page's copies of four app files with what a visitor never sees taken out (settings, screen list, taxi zone map): the build fails if a line it edits is gone."""
import pathlib, sys
F = pathlib.Path(sys.argv[1]) / 'shared/src/com/veloster/vehicle'; G = pathlib.Path(sys.argv[2]) / 'com/veloster/vehicle'; G.mkdir(parents=True, exist_ok=True)
def sub(s, a, b):
    assert s.count(a) == 1, (s.count(a), a)
    return s.replace(a, b)
s = (F / 'PitRenderer.java').read_text(encoding='utf-8')
s = sub(s, 'private boolean picker,editing;', 'private static final boolean picker=false,editing=false;')
s = sub(s, '{picker=open;editing=edit;hidden=hiddenScreens;}', '{hidden=hiddenScreens;}')
s = sub(s, 'if(FloatPanel.quad(sig))return samples==null?"—":FloatPanel.inline(samples,sig);', '')
(G / 'PitRenderer.java').write_text(s, encoding='utf-8', newline='\n')
(G / 'TaxiZoneData.java').write_text('''package com.veloster.vehicle;
/** The page has no GPS: no zones. */
final class TaxiZoneData {
    static final int SOUTH=1,WEST=1,NORTH=0,EAST=0,STRIDE=6;static final String[] TARIFFS={};static final int[] BOXES={};
    static String name(int i){return "";}
    static String ring(int i){return "";}
}
''', encoding='utf-8', newline='\n')
(G / 'ThumbDisk.java').write_text('''package com.veloster.vehicle;
import android.graphics.Bitmap;
/** The page has no screen list: no previews kept, only the key arithmetic. */
public final class ThumbDisk {
    public static final class Ask{public final long key;public volatile boolean done;public volatile Bitmap b;Ask(long k){key=k;}}
    public void look(long l){}
    public Ask ask(String n,long k,Runnable then){return new Ask(k);}
    public Bitmap read(String n,long k){return null;}
    public void write(String n,long k,Bitmap b){}
    public static long mix(long h,long v){h=(h^v)*0x9E3779B97F4A7C15L;return h^h>>>32;}
    public static long mix(long h,String s){if(s==null)return mix(h,-1);h=mix(h,s.length());for(int i=0;i<s.length();i++)h=mix(h,s.charAt(i));return h;}
}
''', encoding='utf-8', newline='\n')
