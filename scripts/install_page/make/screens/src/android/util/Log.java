package android.util;

/** Preview-only android.util.Log. */
public final class Log {
    public static int w(String tag,String msg,Throwable t){System.err.println(tag+": "+msg+" "+t);return 0;}
    public static int w(String tag,String msg){System.err.println(tag+": "+msg);return 0;}
}
