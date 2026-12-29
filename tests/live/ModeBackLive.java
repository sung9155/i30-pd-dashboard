package com.veloster.vehicle;

import java.lang.reflect.*;
import java.util.*;

/** 주행 모드 화면 on the dashboard's own view: test_mode_back.py compiles the real VehicleDash (as RevPreviewLive), with
 *  PitRenderer.draw() only telling drew() which page it was asked for, and faceReady() answering ready for a 카세트 / 카오디오 page. */
public final class ModeBackLive {
    static final int NORMAL=0,SPORT=1,ECO=3;
    static final Map<Object,Integer> drawn=new IdentityHashMap<Object,Integer>();static boolean ready;static int checks;
    /** The page last drawn into a canvas (the renderer's own; under F1 all are 0). */
    static void drew(Object canvas,int page){drawn.put(canvas,page);}
    static boolean face(int page){return ready||page!=ClusterPicker.page(ClusterPicker.CASSETTE)&&page!=ClusterPicker.page(ClusterPicker.CARAUDIO);}

    static final class Act extends android.app.Activity {
        @Override public android.content.SharedPreferences getSharedPreferences(String n,int m){return PREFS;}
        @Override public android.content.Context getApplicationContext(){return this;}
        @Override public String getPackageName(){return "test";}
    }
    static <T> T proxy(Class<T> c,InvocationHandler h){return c.cast(Proxy.newProxyInstance(ModeBackLive.class.getClassLoader(),new Class<?>[]{c},h));}
    static final android.content.SharedPreferences.Editor EDIT=proxy(android.content.SharedPreferences.Editor.class,new InvocationHandler(){public Object invoke(Object p,Method m,Object[] a){
        return m.getReturnType()==boolean.class?(Object)true:m.getReturnType()==void.class?null:p;}});
    static final android.content.SharedPreferences PREFS=proxy(android.content.SharedPreferences.class,new InvocationHandler(){public Object invoke(Object p,Method m,Object[] a){
        return m.getName().equals("edit")?EDIT:m.getName().equals("getAll")?new HashMap<String,Object>():m.getName().equals("contains")?(Object)false:m.getName().startsWith("get")?a[1]:null;}});

    static VehicleDash dash;static Telemetry data;static final android.graphics.Canvas SCREEN=new android.graphics.Canvas();
    static Field field(Class<?> c,String n)throws Exception{Field f=c.getDeclaredField(n);f.setAccessible(true);return f;}
    static Object get(String n)throws Exception{return field(VehicleDash.class,n).get(dash);}
    static void set(String n,Object v)throws Exception{field(VehicleDash.class,n).set(dash,v);}
    static void check(boolean ok,String w)throws Exception{checks++;if(!ok)throw new AssertionError(w+" (screen "+get("screen")+", back "+get("modeBack")+")");}
    /** One tick and one frame, the drive mode as given. */
    static void frame(int mode)throws Exception{
        android.os.SystemClock.now+=100;data.tm(Telemetry.DRIVE_MODE,mode,true,android.os.SystemClock.now);
        dash.run();dash.onDraw(SCREEN);}
    static void mode(int m)throws Exception{frame(m);frame(m);}
    /** screen s on show in NORMAL, no jump behind it. */
    static void at(int s)throws Exception{
        ready=true;mode(NORMAL);set("screen",s);Method m=VehicleDash.class.getDeclaredMethod("showCluster");m.setAccessible(true);m.invoke(dash);set("modeBack",-1);mode(NORMAL);
        check((Integer)get("screen")==s,"starts on "+s);}

    public static void main(String[] x)throws Exception{
        Act act=new Act();
        Constructor<VehicleDash> k=VehicleDash.class.getDeclaredConstructor(android.app.Activity.class);k.setAccessible(true);
        dash=k.newInstance(act);field(VehicleDash.class,"current").set(null,new java.lang.ref.WeakReference<VehicleDash>(dash));
        data=(Telemetry)get("DATA");set("sound",EngineSound.shared(act,data));set("resumed",true);set("modeScreen",true);set("hidden",0L);set("aimPosted",true);   // no Choreographer here
        field(CarModel.class,"now").set(null,CarModel.PD);   // a car with the 3D screen (the constructor asked an empty Build.PRODUCT)
        int[] to=(int[])get("modeTargets");
        List<String> bad=new ArrayList<String>();
        for(int deck:new int[]{ClusterPicker.CASSETTE,ClusterPicker.CARAUDIO})for(int colour=0;colour<3;colour++)for(int part=0;part<2;part++)try{
            String w=(deck==ClusterPicker.CASSETTE?"cassette":"car audio")+(colour==0?"":colour==1?", mode colour":", mode theme")+": ";
            field(VehicleDash.class,"modeColor").set(null,colour==1);Theme.modeThemeOn=colour==2;
            to[ClusterPicker.modeSlot(NORMAL)]=-1;to[ClusterPicker.modeSlot(ECO)]=ClusterPicker.GAUGES;to[ClusterPicker.modeSlot(SPORT)]=deck;
            at(ClusterPicker.CLASSIC);
            if(part==0){   // back to the first screen after two jumps
                mode(ECO);check((Integer)get("screen")==ClusterPicker.GAUGES,w+"ECO opens the gauges");
                mode(SPORT);check((Integer)get("screen")==deck,w+"SPORT opens it");
                mode(NORMAL);check((Integer)get("screen")==ClusterPicker.CLASSIC,w+"NORMAL goes back to the first screen");
            }else{   // its face still being made: the screen before stays over it
                ready=false;frame(SPORT);
                for(int i=0;i<3;i++){check((Long)get("heldUntil")!=0,w+"the screen before is held, frame "+i);
                    Object c=field(Crossfade.class,"canvas").get(get("fade"));
                    check(drawn.get(c)==ClusterPicker.page(ClusterPicker.CLASSIC),w+"what is held is the screen before, frame "+i+": page "+drawn.get(c));frame(SPORT);}
                ready=true;frame(SPORT);check((Long)get("heldUntil")==0,w+"its face ready: let go");
            }
        }catch(AssertionError e){bad.add(e.getMessage());}
        // 내 차 3D draws no frame of this view: the mode still opens its screen, and leaves it
        field(VehicleDash.class,"modeColor").set(null,false);Theme.modeThemeOn=false;
        try{to[ClusterPicker.modeSlot(ECO)]=ClusterPicker.CAR3D;to[ClusterPicker.modeSlot(SPORT)]=ClusterPicker.F1;
            at(ClusterPicker.CLASSIC);set("carPage",page());
            mode(ECO);check((Integer)get("screen")==ClusterPicker.CAR3D,"ECO opens the 3D car");
            mode(NORMAL);check((Integer)get("screen")==ClusterPicker.CLASSIC,"NORMAL leaves the 3D car");
        }catch(AssertionError e){bad.add(e.getMessage());}
        if(!bad.isEmpty())throw new AssertionError(bad.size()+" failed\n  "+String.join("\n  ",bad));
        System.out.println("PASS ModeBackLive: "+checks+" checks");
    }
    /** A CarPage, its view and menu as they are before their constructors: only that there is one matters here. */
    static Object page()throws Exception{Object p=bare(com.veloster.car3d.CarPage.class),at=p;for(String n:new String[]{"view","menu"}){Field f=field(at.getClass(),n);Object o=bare(f.getType());f.set(at,o);at=o;}return p;}
    static Object bare(Class<?> c)throws Exception{
        Field u=Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");u.setAccessible(true);
        return u.getType().getMethod("allocateInstance",Class.class).invoke(u.get(null),c);}
}
