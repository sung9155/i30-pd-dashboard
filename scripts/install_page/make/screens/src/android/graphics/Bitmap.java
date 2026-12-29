package android.graphics;

import org.teavm.jso.JSObject;

/** android.graphics.Bitmap over a canvas element. */
public class Bitmap {
    public enum Config{ARGB_8888,RGB_565}
    final JSObject c;private final Config config;private final int w,h;private boolean recycled;
    Bitmap(JSObject c,Config k){this.c=c;config=k;w=J.width(c);h=J.height(c);}
    public Config getConfig(){return config;}
    public static Bitmap createBitmap(int w,int h,Config k){return new Bitmap(J.canvas(w,h,k==Config.RGB_565),k);}
    public static Bitmap createBitmap(int[] px,int w,int h,Config k){Bitmap b=createBitmap(w,h,k);b.setPixels(px,0,w,0,0,w,h);return b;}
    public static Bitmap createBitmap(Bitmap s,int x,int y,int w,int h){Bitmap b=createBitmap(w,h,Config.ARGB_8888);J.image(J.ctx(b.c),s.c,x,y,w,h,0,0,w,h,1,false);return b;}
    public static Bitmap createScaledBitmap(Bitmap s,int w,int h,boolean f){Bitmap b=createBitmap(w,h,Config.ARGB_8888);J.image(J.ctx(b.c),s.c,0,0,s.w,s.h,0,0,w,h,1,f);return b;}
    public void eraseColor(int k){J.erase(J.raw(c),k);}
    public int getWidth(){return w;}
    public int getHeight(){return h;}
    public void recycle(){recycled=true;}
    public boolean isRecycled(){return recycled;}
    public void setHasAlpha(boolean a){}
    public int getPixel(int x,int y){int[] p=new int[1];J.read(c,p,0,1,x,y,1,1);return p[0];}
    public void getPixels(int[] px,int off,int stride,int x,int y,int w,int h){J.read(c,px,off,stride,x,y,w,h);}
    public void setPixels(int[] px,int off,int stride,int x,int y,int w,int h){J.write(c,px,off,stride,x,y,w,h);}
    /** The app keeps the eco road and car in a file with these (EcoCluster.keepIn); the page keeps none and never gets here. */
    public int getRowBytes(){return w*4;}
    public void copyPixelsToBuffer(java.nio.Buffer b){throw new UnsupportedOperationException();}
    public void copyPixelsFromBuffer(java.nio.Buffer b){throw new UnsupportedOperationException();}
    /** A picture the page has loaded, by its asset path. */
    public static Bitmap art(String path){JSObject c=J.art(path);return c==null?null:new Bitmap(c,Config.ARGB_8888);}
}
