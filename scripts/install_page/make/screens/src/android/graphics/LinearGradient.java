package android.graphics;

import org.teavm.jso.JSObject;

public class LinearGradient extends Shader {
    private final float x0,y0,x1,y1;private final int[] c;private final float[] at;
    public LinearGradient(float x0,float y0,float x1,float y1,int[] c,float[] at,TileMode m){this.x0=x0;this.y0=y0;this.x1=x1;this.y1=y1;this.c=c.clone();this.at=at==null?null:at.clone();}
    public LinearGradient(float x0,float y0,float x1,float y1,int a,int b,TileMode m){this(x0,y0,x1,y1,new int[]{a,b},null,m);}
    @Override JSObject make(JSObject g){JSObject h=J.linear(g,x0,y0,x1,y1);stops(h,c,at);return h;}
}
