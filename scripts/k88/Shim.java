package k88;

import android.content.Context;
import android.os.IBinder;
import java.io.*;
import java.lang.reflect.*;
import java.util.Map;

/** In the bench's automotive.jar (scripts/k88head.py calls it from ModeManager's constructor): the system services the stock
 *  framework hands out by name and 8.1 does not know, here "dipo" (CarPlay's state). */
public final class Shim {
    private static boolean done;
    public static java.io.File sdcard(){return new java.io.File("/sdcard");}
    /** No attribute of the theme is known: a styleable of zeros. */
    public static int[] ints(){return new int[64];}
    public static android.net.Uri uri(){return android.net.Uri.parse("content://k88.none");}
    public static String text(){return "";}
    public static String removed(){return "removed";}
    /** The car's own properties (props, of scripts/k88/stock.py) for the stock code that asks; the K88's stay as they are. */
    private static java.util.Properties car;
    private static synchronized String own(String k){
        if(car==null){car=new java.util.Properties();try{Reader r=new InputStreamReader(new FileInputStream("/data/local/tmp/k88head/props"),"UTF-8");try{car.load(r);}finally{r.close();}}catch(IOException e){}}
        String v=car.getProperty(k);if(v!=null)return v;
        try{return (String)Class.forName("android.os.SystemProperties").getMethod("get",String.class).invoke(null,k);}catch(Exception e){return "";}
    }
    public static String get(String k){return own(k);}
    public static String get(String k,String d){String v=own(k);return v.isEmpty()?d:v;}
    public static int getInt(String k,int d){try{return Integer.parseInt(own(k));}catch(NumberFormatException e){return d;}}
    public static long getLong(String k,long d){try{return Long.parseLong(own(k));}catch(NumberFormatException e){return d;}}
    public static boolean getBoolean(String k,boolean d){String v=own(k);return v.equals("1")||v.equals("true")||v.equals("y")||v.equals("on")||!(v.equals("0")||v.equals("false")||v.equals("n")||v.equals("off"))&&d;}
    public static String product(){return get("ro.product.name");}
    public static String device(){return get("ro.product.device");}
    public static synchronized void install(){
        if(done)return;done=true;
        try{Class<?> reg=Class.forName("android.app.SystemServiceRegistry"),f=Class.forName("android.app.SystemServiceRegistry$ServiceFetcher");
            Field t=reg.getDeclaredField("SYSTEM_SERVICE_FETCHERS");t.setAccessible(true);
            @SuppressWarnings("unchecked") Map<String,Object> all=(Map<String,Object>)t.get(null);
            all.put("dipo",Proxy.newProxyInstance(f.getClassLoader(),new Class<?>[]{f},new InvocationHandler(){public Object invoke(Object p,Method m,Object[] a)throws Throwable{
                if(!m.getName().equals("getService"))return m.getName().equals("hashCode")?(Object)1:m.getName().equals("equals")?(Object)(p==a[0]):"dipo";
                IBinder b=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"dipo");if(b==null)return null;
                Class<?> i=Class.forName("android.dipo.IDiPOManager");
                return Class.forName("android.dipo.DiPOManager").getConstructor(Context.class,i).newInstance(a[0],Class.forName("android.dipo.IDiPOManager$Stub").getMethod("asInterface",IBinder.class).invoke(null,b));}}));
        }catch(Throwable e){android.util.Log.w("K88Shim","dipo: "+e);}
    }
}
