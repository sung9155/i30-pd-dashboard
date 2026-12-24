package android.graphics;

import org.teavm.jso.JSObject;

/** android.graphics.Shader: kept as the browser's own gradient or pattern (they work in any context). */
public class Shader {
    public enum TileMode{CLAMP,REPEAT,MIRROR}
    private JSObject js;
    final JSObject on(JSObject g){if(js==null)js=make(g);return js;}
    JSObject make(JSObject g){return null;}
    static void stops(JSObject h,int[] c,float[] at){for(int i=0;i<c.length;i++)J.stop(h,at==null?i/(float)(c.length-1):at[i],J.css(c[i]));}
}
