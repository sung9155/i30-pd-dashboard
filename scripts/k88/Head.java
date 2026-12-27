package k88;

import android.content.Intent;
import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.Parcelable;
import android.os.RemoteException;
import android.os.SystemClock;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;

/**
 * 집 헤드유닛 대역 (docs/K88_HEAD_UNIT_ko.md): one root app_process that answers as the stock head unit's services do. The
 * interfaces are the stock automotive.jar's own, found by name and read by reflection, so nothing of theirs is written here:
 * a call answers what `set` told it, else what the matching setX was given, else 0 / false / null. The car's hscan stream and
 * the engine units' replies come from HeadSignals. scripts/k88head.py starts it and talks to it (@k88head, a line in, lines out).
 */
public final class Head {
    static final TreeMap<String,String> told=new TreeMap<String,String>();         // "mode.getCurrentMode" -> value, by `set`
    static final HashMap<String,Object> given=new HashMap<String,Object>();        // "mode.CurrentMode" -> what setCurrentMode got
    static final ArrayDeque<String> calls=new ArrayDeque<String>();static final TreeMap<String,Integer> counts=new TreeMap<String,Integer>();
    static final ArrayList<Object[]> listeners=new ArrayList<Object[]>();          // {service, the IInterface}
    static final TreeMap<String,String> up=new TreeMap<String,String>();           // short name -> service name
    static volatile String tbt="",navi="",hscan="on",obd="real";
    static volatile long accAt=SystemClock.elapsedRealtime()-3600000;static volatile boolean obdLocked;
    static volatile HeadSignals drive=new HeadSignals("0:0:P:0:0",false);static volatile long driveAt=SystemClock.elapsedRealtime();
    static volatile Object[] car;   // {CarModel, slot(int), size(int,int)}

    // ---- the services ------------------------------------------------------------------------------------------------
    static final class Stock extends Binder {
        final String key;final Class<?> iface;final HashMap<Integer,Method> methods=new HashMap<Integer,Method>();
        Stock(String key,String name)throws Exception{
            this.key=key;iface=Class.forName(name);attachInterface(null,name);
            HashMap<String,Method> by=new HashMap<String,Method>();for(Method m:iface.getMethods())by.put(m.getName(),m);
            for(Field f:Class.forName(name+"$Stub").getDeclaredFields())if(f.getName().startsWith("TRANSACTION_")){
                f.setAccessible(true);String n=f.getName().substring(12);Method m=by.get(n);
                if(m==null)m=by.get(n.replaceFirst("_\\d+$",""));   // overloads: name_3
                if(m!=null)methods.put(f.getInt(null),m);}
        }
        @Override protected void dump(FileDescriptor fd,PrintWriter w,String[] a){if(key.equals("cluster"))w.print(tbt);w.flush();}
        @Override protected boolean onTransact(int code,Parcel in,Parcel out,int flags)throws RemoteException{
            Method m=methods.get(code);if(m==null)return super.onTransact(code,in,out,flags);
            in.enforceInterface(iface.getName());
            Class<?>[] t=m.getParameterTypes();Object[] a=new Object[t.length];
            try{for(int i=0;i<t.length;i++)a[i]=read(in,t[i]);}catch(Throwable e){note(key+"."+m.getName()+" args: "+e);}
            Object r=null;try{r=call(this,m,a);}catch(Throwable e){note(key+"."+m.getName()+" failed: "+e);}
            if((flags&FLAG_ONEWAY)==0&&out!=null){out.writeNoException();write(out,m.getReturnType(),r);}
            return true;
        }
    }
    static Object read(Parcel p,Class<?> t)throws Exception{
        if(t==int.class)return p.readInt();if(t==boolean.class)return p.readInt()!=0;if(t==long.class)return p.readLong();
        if(t==byte.class)return p.readByte();if(t==float.class)return p.readFloat();if(t==double.class)return p.readDouble();if(t==char.class)return (char)p.readInt();
        if(t==String.class)return p.readString();if(t==byte[].class)return p.createByteArray();if(t==int[].class)return p.createIntArray();
        if(t==String[].class)return p.createStringArray();if(t==IBinder.class)return p.readStrongBinder();
        if(IInterface.class.isAssignableFrom(t)){IBinder b=p.readStrongBinder();return b==null?null:Class.forName(t.getName()+"$Stub").getMethod("asInterface",IBinder.class).invoke(null,b);}
        if(t==CharSequence.class||Parcelable.class.isAssignableFrom(t)){if(p.readInt()==0)return null;
            return ((Parcelable.Creator<?>)(t==CharSequence.class?android.text.TextUtils.CHAR_SEQUENCE_CREATOR:t.getField("CREATOR").get(null))).createFromParcel(p);}
        throw new IOException("type "+t.getName());
    }
    static void write(Parcel p,Class<?> t,Object v){
        if(t==void.class)return;
        if(t==int.class)p.writeInt(v==null?0:((Number)v).intValue());else if(t==boolean.class)p.writeInt(Boolean.TRUE.equals(v)?1:0);
        else if(t==long.class)p.writeLong(v==null?0:((Number)v).longValue());else if(t==byte.class)p.writeByte(v==null?0:((Number)v).byteValue());
        else if(t==float.class)p.writeFloat(v==null?0:((Number)v).floatValue());else if(t==double.class)p.writeDouble(v==null?0:((Number)v).doubleValue());
        else if(t==String.class)p.writeString((String)v);else if(t==byte[].class)p.writeByteArray((byte[])v);
        else if(t==int[].class)p.writeIntArray((int[])v);else if(t==String[].class)p.writeStringArray((String[])v);
        else if(t==IBinder.class)p.writeStrongBinder((IBinder)v);else if(IInterface.class.isAssignableFrom(t))p.writeStrongBinder(v==null?null:((IInterface)v).asBinder());
        else if(List.class.isAssignableFrom(t)||Map.class.isAssignableFrom(t))p.writeInt(-1);
        else if(v==null)p.writeInt(0);else{p.writeInt(1);((Parcelable)v).writeToParcel(p,Parcelable.PARCELABLE_WRITE_RETURN_VALUE);}
    }
    static Object parse(Class<?> t,String s){
        if(t==String.class)return s.equals("null")?null:s;if(s.equals("null"))return null;
        if(t==boolean.class)return s.equals("1")||s.equals("true");
        if(t==int.class)return Integer.decode(s);if(t==long.class)return Long.decode(s);if(t==byte.class)return Integer.decode(s).byteValue();
        if(t==float.class)return Float.valueOf(s);if(t==double.class)return Double.valueOf(s);
        if(t==byte[].class)return hex(s);
        if(t==int[].class){String[] p=s.isEmpty()?new String[0]:s.split(",");int[] r=new int[p.length];for(int i=0;i<r.length;i++)r[i]=Integer.decode(p[i]);return r;}
        if(t==String[].class)return s.split(",");
        if(t==android.content.ComponentName.class)return android.content.ComponentName.unflattenFromString(s);
        if(Parcelable.class.isAssignableFrom(t)){Parcel p=Parcel.obtain();try{for(String x:s.split(","))p.writeInt(Integer.decode(x));p.setDataPosition(0);   // its ints as they are parcelled
            return ((Parcelable.Creator<?>)t.getField("CREATOR").get(null)).createFromParcel(p);}catch(Exception e){throw new IllegalArgumentException(e);}finally{p.recycle();}}
        throw new IllegalArgumentException("cannot give a "+t.getName());
    }
    static byte[] hex(String s){byte[] r=new byte[s.length()/2];for(int i=0;i<r.length;i++)r[i]=(byte)Integer.parseInt(s.substring(2*i,2*i+2),16);return r;}
    static void note(String s){synchronized(calls){calls.add(SystemClock.elapsedRealtime()/1000+" "+s);if(calls.size()>400)calls.poll();}}

    static Object call(Stock s,Method m,Object[] a)throws Exception{
        String n=m.getName(),id=s.key+"."+n;Class<?> r=m.getReturnType();
        synchronized(counts){Integer c=counts.get(id);counts.put(id,c==null?1:c+1);if(c==null||c<5)note(id+Arrays.deepToString(a));}
        for(Object o:a)if(o instanceof IInterface)synchronized(listeners){
            IBinder b=((IInterface)o).asBinder();for(Iterator<Object[]> i=listeners.iterator();i.hasNext();){Object[] l=i.next();if(l[0].equals(s.key)&&((IInterface)l[1]).asBinder()==b)i.remove();}
            if(!n.startsWith("un")&&!n.startsWith("remove"))listeners.add(new Object[]{s.key,o});}
        if(n.equals("registerBCMListener"))new Thread(){public void run(){SystemClock.sleep(200);String on;synchronized(told){on=told.get("bcm.getIGNStatus");}   // told at once, as the micom does
            try{fire("onIgnitionChanged",new String[]{on});}catch(Exception e){note("bcm "+e);}}}.start();
        if(n.equals("registerWindowVisibilityListener"))front();
        if(s.key.equals("hscanmicomservice")&&n.equals("sendPacket")){ask((Byte)a[4]&0x7f,(byte[])a[5]);return null;}
        if(n.startsWith("set")&&a.length>0)synchronized(given){given.put(s.key+"."+n.substring(3),a[a.length-1]);if(n.equals("setCustomKey"))given.put("mode.CustomKeyAction",a[0]);}
        String v;synchronized(told){v=told.get(id);}
        if(v!=null&&r!=void.class)return parse(r,v);
        if(n.startsWith("get")||n.startsWith("is"))synchronized(given){Object g=given.get(s.key+"."+n.substring(n.startsWith("is")?2:3));
            if(g!=null&&(r.isInstance(g)||r==int.class&&g instanceof Integer||r==boolean.class&&g instanceof Boolean))return g;}
        if(r==android.content.ComponentName.class)return top();
        if(r.isArray())return Array.newInstance(r.getComponentType(),0);
        return r==boolean.class?(Object)!(n.startsWith("get")||n.startsWith("is")||n.startsWith("has")||n.startsWith("check")):null;
    }
    static android.content.ComponentName top()throws Exception{
        Object am=Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);List<?> f=(List<?>)am.getClass().getMethod("getTasks",int.class,int.class).invoke(am,1,0);
        return f.isEmpty()?null:((android.app.ActivityManager.RunningTaskInfo)f.get(0)).topActivity;
    }
    private static boolean watching;
    /** The stock window manager tells who came to the front; the stock home draws nothing before it hears its own name. */
    static synchronized void front(){
        if(watching)return;watching=true;
        new Thread(){public void run(){String last="";int n=0;while(true){SystemClock.sleep(500);try{
            android.content.ComponentName top=top();if(top==null)continue;String now=top.flattenToString();
            // twice: the listener is there before the activity has resumed
            if(!now.equals(last)||++n==4){if(!now.equals(last))n=0;last=now;fire("notifyWindowVisibility",new String[]{now,"1"});}
        }catch(Exception e){note("front "+e);SystemClock.sleep(5000);}}}}.start();
    }
    static int fire(String method,String[] a)throws Exception{
        ArrayList<Object[]> now;synchronized(listeners){now=new ArrayList<Object[]>(listeners);}int n=0;
        for(Object[] l:now)for(Class<?> i:l[1].getClass().getInterfaces())for(Method m:i.getMethods())if(m.getName().equals(method)&&m.getParameterTypes().length==a.length){
            Object[] v=new Object[a.length];for(int k=0;k<v.length;k++)v[k]=parse(m.getParameterTypes()[k],a[k]);
            m.setAccessible(true);try{m.invoke(l[1],v);n++;}catch(InvocationTargetException dead){synchronized(listeners){listeners.remove(l);}}}
        return n;
    }

    // ---- the engine units: the micom's answer, 40 ms later ------------------------------------------------------------
    static void ask(final int ecu,final byte[] q){
        if(obd.equals("silent"))return;
        // Asked within 7 s of ignition the real micom takes us for a tester and passes nothing until the head unit restarts (tests/test_obd_start.py).
        if(obd.equals("real")&&SystemClock.elapsedRealtime()-accAt<7000)obdLocked=true;
        final boolean locked=obdLocked;
        new Thread(){public void run(){SystemClock.sleep(40);
            byte[] r;int from=ecu;if(locked){r=new byte[]{0,1,(byte)0x96};from=0x2f;}else synchronized(Head.class){r=drive.obd(ecu,q);}
            if(r==null)return;ArrayList<Object[]> now;synchronized(listeners){now=new ArrayList<Object[]>(listeners);}
            for(Object[] l:now)if(l[0].equals("hscanmicomservice"))try{
                Method m=null;for(Method x:l[1].getClass().getMethods())if(x.getName().equals("onEventFromMicom"))m=x;
                m.setAccessible(true);m.invoke(l[1],(byte)0xc7,(byte)0x80,(byte)(0x80|from),r);}catch(Exception e){synchronized(listeners){listeners.remove(l);}}
        }}.start();
    }

    // ---- hscan_mux ----------------------------------------------------------------------------------------------------
    static final HeadSignals.Slots SLOTS=new HeadSignals.Slots(){
        public int car(int pd){Object[] c=car;if(c==null)return pd<256?pd:-1;
            try{for(int i=0;i<256;i++)if((Integer)((Method)c[1]).invoke(c[0],i)==pd)return i;}catch(Exception e){throw new IllegalStateException(e);}return -1;}
        public int size(int pd,int full){Object[] c=car;try{return c==null?full:(Integer)((Method)c[2]).invoke(c[0],pd,full);}catch(Exception e){throw new IllegalStateException(e);}}};
    static volatile byte[] frame=new byte[0];
    static void stream()throws Exception{
        new Thread(){public void run(){while(true){long t=SystemClock.elapsedRealtime();
            try{synchronized(Head.class){drive.at((t-driveAt)/1000.0);frame=drive.block(SLOTS);}}catch(Throwable e){note("hscan "+e);}
            SystemClock.sleep(Math.max(1,81-(SystemClock.elapsedRealtime()-t)));}}}.start();
        final LocalServerSocket server=new LocalServerSocket("hscan_mux");
        new Thread(){public void run(){while(true)try{final LocalSocket s=server.accept();
            new Thread(){public void run(){try{OutputStream o=s.getOutputStream();while(!hscan.equals("closed")){if(hscan.equals("on"))o.write(frame);SystemClock.sleep(81);}}catch(IOException gone){}
                try{s.close();}catch(IOException e){}}}.start();}catch(IOException e){SystemClock.sleep(500);}}}.start();
    }

    // ---- broadcasts ---------------------------------------------------------------------------------------------------
    static void bcast(String action,String[] kv,boolean sticky)throws Exception{
        Intent i=new Intent(action);
        for(String s:kv){int e=s.indexOf('='),c=s.indexOf(':',e);if(e<1||c!=e+2)throw new IllegalArgumentException("key=t:value (i l s z b I): "+s);
            String k=s.substring(0,e),v=s.substring(c+1);
            switch(s.charAt(e+1)){case 'f':i.putExtra(k,Float.parseFloat(v));break;case 'i':i.putExtra(k,(int)Integer.decode(v));break;case 'l':i.putExtra(k,(long)Long.decode(v));break;case 's':i.putExtra(k,v);break;
                case 'z':i.putExtra(k,v.equals("true")||v.equals("1"));break;case 'b':i.putExtra(k,hex(v));break;case 'I':i.putExtra(k,(int[])parse(int[].class,v));break;
                default:throw new IllegalArgumentException(s);}}
        Object am=Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);
        for(Method m:am.getClass().getMethods())if(m.getName().equals("broadcastIntent")){m.invoke(am,null,i,null,null,0,null,null,null,-1,null,action.endsWith("MODE_SHORTCUT_LONG"),sticky,sticky?-1:0);return;}
        throw new NoSuchMethodException("broadcastIntent");
    }
    /** The navigation's lines, sent again every second as it does: "6127 hex" lanes, "40 int,int" speed limit, "cam text" its log. */
    static void navi(){new Thread(){public void run(){while(true){for(String line:navi.split("\n")){String[] p=line.trim().split("\\s+",2);if(p[0].isEmpty())continue;
        try{if(p[0].equals("cam")){android.util.Log.i("Navi",p[1]);continue;}
            String v=p.length>1?p[1]:"";
            if(p[0].equals("6127")){byte[] d=Arrays.copyOf(hex(v),81);StringBuilder h=new StringBuilder();for(byte b:d)h.append(String.format("%02x",b&255));bcast("com.veloster.navi.CLUSTER",new String[]{"type=i:6127","bytes=b:"+h,"ints=I:"},false);}
            else bcast("com.veloster.navi.CLUSTER",new String[]{"type=i:"+p[0],"ints=I:"+v},false);
        }catch(Exception e){note("navi "+e);}}SystemClock.sleep(1000);}}}.start();}

    // ---- commands -----------------------------------------------------------------------------------------------------
    static String[] rest(String[] w,int from){return Arrays.copyOfRange(w,from,w.length);}
    static String join(String[] w,int from){StringBuilder b=new StringBuilder();for(int i=from;i<w.length;i++)b.append(i>from?" ":"").append(w[i]);return b.toString();}
    static String text(String s){return s.replace("\\n","\n");}
    static String run(String line)throws Exception{
        String[] w=line.trim().split(" ");String v=w[0];
        if(v.equals("set")){String k=w[1];int d=k.indexOf('.');if(d<0||!up.containsKey(k.substring(0,d)))return "ERR no service "+k;
            synchronized(told){if(w.length<3)told.remove(k);else told.put(k,join(w,2));}return "ok";}
        if(v.equals("fire"))return "ok "+fire(w[1],rest(w,2))+" listeners";
        if(v.equals("bcast")){boolean st=w[1].equals("sticky");String[] kv=rest(w,st?3:2);
            for(int i=0;i<kv.length;i++)kv[i]=kv[i].replace("%20"," ");bcast(w[st?2:1],kv,st);return "ok";}
        if(v.equals("drive")){HeadSignals d=new HeadSignals(join(w,2),w[1].equals("loop"));synchronized(Head.class){drive=d;driveAt=SystemClock.elapsedRealtime();}return "ok "+d.length()+" s";}
        if(v.equals("mode")){synchronized(Head.class){drive.now.mode=Integer.parseInt(w[1]);}return "ok";}
        if(v.equals("car")){Class<?> c=Class.forName("com.veloster.vehicle.CarModel");Object m=c.getMethod("of",String.class).invoke(null,w[1]);
            car=new Object[]{m,c.getMethod("slot",int.class),c.getMethod("size",int.class,int.class)};return "ok "+w[1];}
        if(v.equals("hscan")){hscan=w[1];return "ok";}
        if(v.equals("obd")){obd=w[1];obdLocked=false;return "ok";}
        if(v.equals("acc")){int s=Integer.parseInt(w[1]);if(s==0){accAt=SystemClock.elapsedRealtime();obdLocked=false;}
            bcast("com.hkmc.intent.action.ACTION_ACC_STATUS_CHANGED",new String[]{"android.ibox.mode.EXTRA_ACC_STATUS=i:"+s},true);
            synchronized(told){told.put("bcm.getIGNStatus",s==0?"1":"0");}fire("onIgnitionChanged",new String[]{s==0?"1":"0"});
            return "ok "+(s==0?fire("onAccOn",new String[]{"0"}):s==255?fire("onAccOff",new String[]{"0"}):0);}
        if(v.equals("tbt")){tbt=text(join(w,1));return "ok";}
        if(v.equals("navi")){navi=text(join(w,1));return "ok";}
        if(v.equals("state")){StringBuilder b=new StringBuilder();HeadSignals.State s=drive.now;
            b.append(String.format(Locale.US,"%.0f km/h, %.0f rpm, %c%d, hscan %s, obd %s%s\n",s.kmh,s.rpm,s.lever,s.gear,hscan,obd,obdLocked?" (locked out)":""));
            synchronized(told){b.append(told).append('\n');}synchronized(listeners){for(Object[] l:listeners)b.append(l[0]).append(' ').append(l[1].getClass().getName()).append('\n');}
            return b.append(up.keySet()).toString();}
        if(v.equals("calls")){StringBuilder b=new StringBuilder();if(w.length>1)synchronized(counts){for(Map.Entry<String,Integer> e:counts.entrySet())b.append(e.getValue()).append(' ').append(e.getKey()).append('\n');}
            else synchronized(calls){for(String s:calls)b.append(s).append('\n');calls.clear();}return b.toString();}
        if(v.equals("clear")){Object am=Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);int n=0;   // the sticky ones outlive us
            for(String x:new String[]{"com.hkmc.intent.action.ACTION_ACC_STATUS_CHANGED","com.hkmc.intent.action.MODE_CHANGED"})
                for(Method m:am.getClass().getMethods())if(m.getName().equals("unbroadcastIntent")){m.invoke(am,null,new Intent(x),-1);n++;}
            return "ok "+n;}
        if(v.equals("quit")){new Thread(){public void run(){SystemClock.sleep(200);System.exit(0);}}.start();return "ok";}
        return "ERR unknown "+v;
    }

    static void add(String service,String iface){
        String key=service.substring(service.lastIndexOf('.')+1);
        try{Class<?> sm=Class.forName("android.os.ServiceManager");
            Object there=sm.getMethod("checkService",String.class).invoke(null,service);
            if(there!=null&&((IBinder)there).isBinderAlive()){System.out.println("already there, left alone: "+service);return;}
            sm.getMethod("addService",String.class,IBinder.class).invoke(null,service,new Stock(key,iface));up.put(key,service);
        }catch(Throwable e){System.out.println("no "+service+": "+(e instanceof InvocationTargetException?e.getCause():e));}
    }
    public static void main(String[] a)throws Exception{
        android.os.Looper.prepareMainLooper();
        String s="com.hkmc.micom.",h="com.hkmc.";
        for(String[] x:new String[][]{{s+"audiosetup",h+"media.IMicomAudioService"},{s+"bcm",h+"bcm.IBCMService"},{s+"datc",h+"datc.IDATCService"},{s+"cluster",h+"cluster.IClusterService"},{s+"factory",h+"factory.IMicomFactoryService"},
            {s+"lockscreen",h+"lockscreen.ILockScreen"},{s+"log",h+"logging.ILogService"},{s+"misc",h+"misc.IMiscService"},{s+"pgs",h+"pgs.IPgsService"},{s+"radio",h+"media.IRadioService"},
            {s+"regulation",h+"regulation.IRegulationManager"},{s+"system",h+"micom.ISystemService"},{s+"telematics",h+"telematics.IExternalTeleService"},{s+"time",h+"time.ITimePolicyService"},
            {s+"tis",h+"tis.ITrafficInformationManager"},{s+"usagelogging",h+"server.IUsageLoggingService"},{s+"videosetup",h+"setup.IVideoSetupService"},{s+"mode",h+"mode.IModeManager"},
            {s+"power",h+"power.IMicomPowerService"},{s+"hscanmicomservice",h+"hscan.IHscanMicomService"},{h+"engineeringmode",h+"device.IEngineeringMode"},
            {"com.mobis.auto.server.BridgeService",h+"internal.server.IBridgeServer"},{"com.mobis.auto.server.ExtendedActivityManagerService","com.mobis.auto.server.IExtendedActivityManagerService"},
            {"com.mobis.auto.server.OsdService","com.mobis.auto.server.IOsdService"},
            {h+"lockscreen",h+"lockscreen.ILockScreen"},{h+"misc",h+"misc.IMiscService"},{h+"factory",h+"factory.IFactoryService"},{s+"aux",h+"media.IAuxService"},{s+"vehicleoption",h+"vehicleoption.IVehicleOptionService"},{h+"bluelight",h+"bluelight.IBluelightService"},{h+"inputpolicy",h+"server.IHkmcInputPolicyService"},{h+"regulation",h+"regulation.IRegulationManager"},
            {h+"tis",h+"tis.ITrafficInformationManager"},{h+"usagelogging",h+"server.IUsageLoggingService"},{h+"telematics",h+"telematics.IExternalTeleService"},
            {"dipo","android.dipo.IDiPOManager"},{"gpm",h+"gpm.IGpmInterfaces"},{"tm_hscan_service",h+"telematics.hscan.tm_interface.ITM_HSCANService"}})add(x[0],x[1]);
        synchronized(told){told.put("mode.isScreenOn","1");told.put("mode.isUserClickedAgree","1");told.put("system.getMicomBootMode","1");told.put("bcm.getIGNStatus","1");told.put("videosetup.getDim","0");}
        stream();navi();
        final LocalServerSocket control=new LocalServerSocket("k88head");System.out.println("up "+up.size()+" services");System.out.flush();
        new Thread(){public void run(){while(true)try{final LocalSocket c=control.accept();
            new Thread(){public void run(){try{BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"));OutputStream o=c.getOutputStream();String l;
                while((l=r.readLine())!=null){String re;try{re=Head.run(l);}catch(Throwable e){re="ERR "+(e instanceof InvocationTargetException?e.getCause():e);}o.write((re+"\n.\n").getBytes("UTF-8"));o.flush();}
            }catch(IOException e){}try{c.close();}catch(IOException e){}}}.start();}catch(IOException e){SystemClock.sleep(300);}}}.start();
        android.os.Looper.loop();
    }
}
