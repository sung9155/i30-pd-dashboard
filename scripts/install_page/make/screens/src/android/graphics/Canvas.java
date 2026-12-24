package android.graphics;

import org.teavm.jso.JSObject;

/** android.graphics.Canvas over a browser's 2D context: the calls the dashboard's renderers make. */
public class Canvas {
    private final JSObject g;private int depth;
    public Canvas(JSObject ctx){g=ctx;}
    public Canvas(Bitmap b){g=J.ctx(b.c);}
    private void fill(Paint p){if(p.shader!=null)J.fill(g,p.shader.on(g),(p.color>>>24)/255.0);else J.fill(g,p.css(),1);}
    private void stroke(Paint p){boolean r=p.cap==Paint.Cap.ROUND;float w=Math.max(p.width,1);if(p.shader!=null)J.stroke(g,p.shader.on(g),(p.color>>>24)/255.0,w,r);else J.stroke(g,p.css(),1,w,r);}
    private boolean set(Paint p){if(p.style==Paint.Style.STROKE){stroke(p);return true;}fill(p);return false;}
    public int save(){J.save(g);return ++depth;}
    public void restore(){if(depth>0){depth--;J.restore(g);}}
    public void restoreToCount(int n){while(depth>=n&&depth>0)restore();}
    public void scale(float x,float y){J.scale(g,x,y);}
    public void translate(float x,float y){J.translate(g,x,y);}
    public void rotate(float d){J.rotate(g,Math.toRadians(d));}
    public void rotate(float d,float x,float y){J.translate(g,x,y);J.rotate(g,Math.toRadians(d));J.translate(g,-x,-y);}
    public boolean clipRect(float l,float t,float r,float b){J.clipRect(g,l,t,r-l,b-t);return true;}
    public boolean clipPath(Path p){J.clipPath(g,p.js());return true;}
    public void drawColor(int c){J.color(g,c);}
    public void drawRect(float l,float t,float r,float b,Paint p){boolean s=set(p);J.rect(g,l,t,r-l,b-t,s);}
    public void drawRoundRect(RectF r,float rx,float ry,Paint p){boolean s=set(p);J.round(g,r.left,r.top,r.right-r.left,r.bottom-r.top,rx,ry,s);}
    public void drawCircle(float x,float y,float r,Paint p){boolean s=set(p);J.circle(g,x,y,r,s);}
    public void drawLine(float x,float y,float x2,float y2,Paint p){stroke(p);J.line(g,x,y,x2,y2);}
    public void drawLines(float[] pts,int off,int n,Paint p){stroke(p);J.lines(g,pts,off,n);}
    public void drawPoints(float[] pts,int off,int n,Paint p){fill(p);J.points(g,pts,off,n,Math.max(.5f,p.width/2));}
    public void drawBitmapMesh(Bitmap b,int cols,int rows,float[] v,int vo,int[] colors,int co,Paint p){}   // as in the PC preview: the bent picture is left out
    public void drawPath(Path path,Paint p){boolean s=set(p);J.path(g,path.js(),s);}
    public void drawArc(RectF r,float start,float sweep,boolean center,Paint p){boolean s=set(p);double a=Math.toRadians(start),b=Math.toRadians(start+Math.max(-360,Math.min(360,sweep)));
        J.arc(g,(r.left+r.right)/2,(r.top+r.bottom)/2,(r.right-r.left)/2,(r.bottom-r.top)/2,a,b,sweep<0,center,s);}
    public void drawBitmap(Bitmap b,float x,float y,Paint p){draw(b,0,0,b==null?0:b.getWidth(),b==null?0:b.getHeight(),x,y,b==null?0:b.getWidth(),b==null?0:b.getHeight(),p);}
    public void drawBitmap(Bitmap b,Object src,RectF d,Paint p){if(b==null||b.c==null)return;Rect s=src instanceof Rect?(Rect)src:null;
        if(s==null)draw(b,0,0,b.getWidth(),b.getHeight(),d.left,d.top,d.right-d.left,d.bottom-d.top,p);else draw(b,s.left,s.top,s.right-s.left,s.bottom-s.top,d.left,d.top,d.right-d.left,d.bottom-d.top,p);}
    private void draw(Bitmap b,int sx,int sy,int sw,int sh,float l,float t,float w,float h,Paint p){if(b==null||b.c==null)return;
        J.image(g,p!=null&&p.light!=null?J.tint(b.c,p.light.mul):b.c,sx,sy,sw,sh,l,t,w,h,p==null?1:(p.color>>>24)/255.0,p!=null&&(p.flags&2)!=0);}
    public void drawText(String s,int a,int b,float x,float y,Paint p){drawText(s.substring(a,b),x,y,p);}
    public void drawText(String s,float x,float y,Paint p){if(s.isEmpty())return;
        if(p.align!=Paint.Align.LEFT){float w=measure(p,s);x-=p.align==Paint.Align.CENTER?w/2:w;}
        boolean f=p.style!=Paint.Style.STROKE,o=p.style!=Paint.Style.FILL,bent=p.scaleX!=1||p.skewX!=0;
        if(f)fill(p);if(o)stroke(p);
        if(p.shR>0)J.shadow(g,p.shR,p.shX,p.shY,J.css(p.shC));
        if(bent){J.save(g);J.translate(g,x,y);J.shape(g,p.scaleX,p.skewX);J.text(g,p.font(),s,0,0,f,o);J.restore(g);}else J.text(g,p.font(),s,x,y,f,o);
        if(p.shR>0)J.noShadow(g);}
    static float measure(Paint p,String s){return s.isEmpty()?0:(float)J.measure(p.font(),s)*p.scaleX;}
}
