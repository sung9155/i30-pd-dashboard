package android.content.res;

import java.io.IOException;
import java.io.InputStream;

/** The app's assets as the page loaded them: pictures by name, the one text file as bytes. */
public final class AssetManager {
    public static final class Named extends InputStream {public final String path;Named(String p){path=p;}@Override public int read(){return -1;}}
    @org.teavm.jso.JSBody(params={"p"},script="return !!(window.I30_ART&&window.I30_ART[p]);") private static native boolean has(String p);
    @org.teavm.jso.JSBody(params={"p"},script="return window.I30_ART&&window.I30_ART['text:'+p]||null;") private static native String text(String p);
    public InputStream open(String path) throws IOException {
        String t=text(path);if(t!=null)return new java.io.ByteArrayInputStream(t.getBytes());
        if(!has(path))throw new IOException(path);
        return new Named(path);}
}
