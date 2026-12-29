import com.veloster.dashboard.OpenAtStart;

/** 시동 때 계기판 열기: when it is due, what a start is, and what it never covers. */
public final class OpenAtStartTest {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static final String HOME="com.android.launcher";
    private static String at(int acc,boolean camera,boolean call,String front){return OpenAtStart.stop(true,false,acc,camera,call,front,HOME);}
    public static void main(String[] args)throws Exception{
        check(OpenAtStart.delayMs(75000)==15000,"a cold boot: at 90 s, the end of the boot rush");
        check(OpenAtStart.delayMs(85000)==12000&&OpenAtStart.delayMs(3600000)==12000,"later (quick boot, ignition on again): 12 s, not at once");
        check(at(0,false,false,HOME)==null&&at(-1,false,false,HOME)==null,"over the home: opens, on a bench unit too");
        check(OpenAtStart.stop(false,false,0,false,false,HOME,HOME)!=null,"off: never");
        check(OpenAtStart.stop(true,true,0,false,false,HOME,HOME)!=null,"open already");
        for(int acc:new int[]{6,7,255})check(at(acc,false,false,HOME)!=null,"door opened, engine off: "+acc);
        check(at(0,true,false,HOME)!=null&&at(0,false,true,HOME)!=null,"rear camera, call");
        for(String f:new String[]{"com.daudio.app.dipo","com.google.android.projection.sink","com.mnsoft.navi","com.android.phone","com.android.settings",null})check(at(0,false,false,f)!=null,"left alone: "+f);
        check(OpenAtStart.stop(true,false,0,false,false,null,null)!=null,"nothing could be read: stays shut");
        String rx=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("apps/dashboard/src/com/veloster/dashboard/BootReceiver.java")),"UTF-8");
        check(rx.contains("if(boot)openLater(app,true);")&&!rx.contains("openLater(app,REPLACED"),"set by a boot, never by an update");
        System.out.println("PASS: OpenAtStartTest");
    }
}
