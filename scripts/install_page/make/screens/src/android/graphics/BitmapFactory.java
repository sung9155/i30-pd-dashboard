package android.graphics;

import android.content.res.AssetManager;
import java.io.InputStream;

/** android.graphics.BitmapFactory: the page decodes the pictures; a stream here only names one. */
public class BitmapFactory {
    public static class Options{public boolean inMutable,inScaled=true,inPurgeable,inInputShareable,inDither;public Bitmap.Config inPreferredConfig;public int inSampleSize=1;}
    public static Bitmap decodeStream(InputStream in){return in instanceof AssetManager.Named?Bitmap.art(((AssetManager.Named)in).path):null;}
    public static Bitmap decodeStream(InputStream in,Rect pad,Options o){return decodeStream(in);}
}
