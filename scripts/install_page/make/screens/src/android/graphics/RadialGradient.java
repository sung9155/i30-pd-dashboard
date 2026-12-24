package android.graphics;

import org.teavm.jso.JSObject;

public class RadialGradient extends Shader {
    private final float x,y,r;private final int[] c;private final float[] at;
    public RadialGradient(float x,float y,float r,int[] c,float[] at,TileMode m){this.x=x;this.y=y;this.r=r;this.c=c.clone();this.at=at==null?null:at.clone();}
    public RadialGradient(float x,float y,float r,int a,int b,TileMode m){this(x,y,r,new int[]{a,b},null,m);}
    @Override JSObject make(JSObject g){JSObject h=J.radial(g,x,y,r);stops(h,c,at);return h;}
}
