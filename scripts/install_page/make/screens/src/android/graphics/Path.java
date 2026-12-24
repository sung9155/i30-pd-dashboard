package android.graphics;

import org.teavm.jso.JSObject;

/** android.graphics.Path over Path2D. */
public class Path {
    private JSObject p=J.path();
    JSObject js(){return p;}
    public Path(){}
    public Path(Path s){p=J.path(s.p);}
    public void reset(){p=J.path();}
    public void moveTo(float x,float y){J.moveTo(p,x,y);}
    public void lineTo(float x,float y){J.lineTo(p,x,y);}
    public void close(){J.close(p);}
    public void arcTo(RectF o,float start,float sweep){J.arcTo(p,(o.left+o.right)/2,(o.top+o.bottom)/2,(o.right-o.left)/2,(o.bottom-o.top)/2,Math.toRadians(start),Math.toRadians(start+Math.max(-360,Math.min(360,sweep))),sweep<0);}
    public void quadTo(float a,float b,float c,float d){J.quad(p,a,b,c,d);}
    public void cubicTo(float a,float b,float c,float d,float e,float f){J.cubic(p,a,b,c,d,e,f);}
    public void addPath(Path s){J.add(p,s.p);}
    public enum Direction{CW,CCW}
    public void addRoundRect(RectF r,float rx,float ry,Direction d){float l=r.left,t=r.top,x=r.right,y=r.bottom;rx=Math.min(rx,(x-l)/2);ry=Math.min(ry,(y-t)/2);double P=Math.PI;
        J.moveTo(p,l+rx,t);J.lineTo(p,x-rx,t);J.arcTo(p,x-rx,t+ry,rx,ry,-P/2,0,false);J.lineTo(p,x,y-ry);J.arcTo(p,x-rx,y-ry,rx,ry,0,P/2,false);
        J.lineTo(p,l+rx,y);J.arcTo(p,l+rx,y-ry,rx,ry,P/2,P,false);J.lineTo(p,l,t+ry);J.arcTo(p,l+rx,t+ry,rx,ry,P,P*1.5,false);J.close(p);}
}
