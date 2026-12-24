package android.graphics;

import org.teavm.jso.JSObject;

/** android.graphics.Paint, the part the dashboard uses. */
public class Paint {
    public enum Style{FILL,STROKE,FILL_AND_STROKE}
    public enum Cap{BUTT,ROUND}
    public enum Align{LEFT,CENTER,RIGHT}
    public enum Join{MITER,ROUND,BEVEL}
    int color=0xff000000,flags;float width,size=12,scaleX=1,skewX,shR,shX,shY;int shC;Style style=Style.FILL;Cap cap=Cap.BUTT;Align align=Align.LEFT;
    Shader shader;Typeface face;LightingColorFilter light;
    public static final int ANTI_ALIAS_FLAG=1,FILTER_BITMAP_FLAG=2,DITHER_FLAG=4;
    public Paint(){}
    public Paint(int flags){this.flags=flags;}
    public void setFilterBitmap(boolean f){flags=f?flags|2:flags&~2;}
    public void setAntiAlias(boolean a){flags=a?flags|1:flags&~1;}
    public void setColor(int c){color=c;}
    public int getColor(){return color;}
    public Style getStyle(){return style;}
    public void setAlpha(int a){color=(color&0xffffff)|((a&255)<<24);}
    public void setStyle(Style s){style=s;}
    public void setStrokeWidth(float w){width=w;}
    public float getStrokeWidth(){return width;}
    public void setStrokeCap(Cap c){cap=c;}
    public Cap getStrokeCap(){return cap;}
    public void setStrokeJoin(Join j){}
    public void setTextSize(float s){if(s!=size){size=s;font=null;}}
    public float getTextSize(){return size;}
    public void setTextAlign(Align a){align=a;}
    public Align getTextAlign(){return align;}
    public Shader setShader(Shader s){shader=s;return s;}
    public Shader getShader(){return shader;}
    public ColorFilter setColorFilter(ColorFilter f){light=f instanceof LightingColorFilter?(LightingColorFilter)f:null;return f;}
    public void setShadowLayer(float r,float x,float y,int c){shR=r;shX=x;shY=y;shC=c;}
    public void clearShadowLayer(){shR=0;}
    public Typeface getTypeface(){return face;}
    public Typeface setTypeface(Typeface t){if(t!=face){face=t;font=null;}return t;}
    public void setFakeBoldText(boolean v){}
    public void setTextScaleX(float v){scaleX=v;}
    public float getTextScaleX(){return scaleX;}
    public void setTextSkewX(float v){skewX=v;}
    public float measureText(String s,int a,int b){return measureText(s.substring(a,b));}
    public float measureText(String s){return Canvas.measure(this,s);}
    public int breakText(String s,boolean forwards,float max,float[] measured){
        int lo=0,hi=s.length();while(lo<hi){int m=(lo+hi+1)/2;if(Canvas.measure(this,s.substring(0,m))<=max)lo=m;else hi=m-1;}
        if(measured!=null)measured[0]=Canvas.measure(this,s.substring(0,lo));return lo;}
    private JSObject font,css;private int cssOf;
    JSObject font(){if(font==null)font=J.key((face==null?Typeface.DEFAULT:face).css(size));return font;}
    JSObject css(){if(css==null||cssOf!=color){css=J.css(color);cssOf=color;}return css;}
}
