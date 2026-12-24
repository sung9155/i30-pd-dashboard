package android.graphics;

import org.teavm.jso.JSObject;

public class BitmapShader extends Shader {
    private final Bitmap b;
    public BitmapShader(Bitmap b,TileMode x,TileMode y){this.b=b;}
    @Override JSObject make(JSObject g){return J.pattern(g,b.c,0,0);}
}
