"""시동과 OBD: the real ObdLive · ObdSchedule · DtcReader against a made-up micom, on a made-up clock (minutes in milliseconds).

The micom here does what the car's does (117 recorded starts, 2026-12-23): asked within about 7 s of ACC on it takes us for an
outside tester, sends its status packet on device 0x2F and passes no reply until the head unit starts again. Every time, length
and value below is made up. Also here: hscan ahead of the rest in the boot rush (VehicleDataClient.early)."""
import os
from pathlib import Path
import re
import subprocess
import tempfile
import unittest

from test_quick_entry_runtime import ROOT, java_tools

VEHICLE = ROOT / "shared/src/com/veloster/vehicle"
DASH = ROOT / "apps/dashboard/src/com/veloster/dashboard"

# ---- what Android gives both harnesses --------------------------------------------------------------------------------
ANDROID = {
"android/os/IBinder.java": "package android.os; public interface IBinder { int INTERFACE_TRANSACTION=0x5f4e5446; boolean transact(int code,Parcel data,Parcel reply,int flags) throws RemoteException; }",
"android/os/Binder.java": """package android.os; public class Binder implements IBinder {
 protected boolean onTransact(int code,Parcel data,Parcel reply,int flags) throws RemoteException {return false;}
 public boolean transact(int code,Parcel data,Parcel reply,int flags) throws RemoteException {return onTransact(code,data,reply,flags);} }""",
"android/os/RemoteException.java": "package android.os; public class RemoteException extends Exception {}",
"android/os/Parcel.java": """package android.os; import java.util.ArrayDeque; public class Parcel {
 private final ArrayDeque<Object> q=new ArrayDeque<Object>();private static final Object NULL=new Object();
 public static Parcel obtain(){return new Parcel();} public void recycle(){}
 public void writeInterfaceToken(String s){q.add(s);} public void enforceInterface(String s){Object o=q.poll();if(!s.equals(o))throw new SecurityException(s+" / "+o);}
 public void writeByte(byte b){q.add(b);} public byte readByte(){return (Byte)q.poll();}
 public void writeByteArray(byte[] b){q.add(b.clone());} public byte[] createByteArray(){return (byte[])q.poll();}
 public void writeStrongBinder(IBinder b){q.add(b==null?NULL:b);} public IBinder readStrongBinder(){Object o=q.poll();return o==NULL?null:(IBinder)o;}
 public void writeString(String s){q.add(s);} public void writeNoException(){} public void readException(){} }""",
"android/os/Build.java": 'package android.os; public class Build { public static final String PRODUCT="pd_kr", DEVICE="daudioplus_pd_kr"; public static class VERSION { public static final String INCREMENTAL="eng.vmadmin.20260114.084130"; public static final int SDK_INT=17; } }',
"android/util/Log.java": """package android.util; public class Log { public static final StringBuffer all=new StringBuffer();
 private static int add(String m){all.append(m).append('\\n');return 0;}
 public static int i(String t,String m){return add(m);} public static int w(String t,String m){return add(m);} public static int w(String t,String m,Throwable e){return add(m+" "+e);}
 public static int e(String t,String m){return add(m);} public static int e(String t,String m,Throwable e){return add(m+" "+e);} }""",
"android/content/SharedPreferences.java": "package android.content; public interface SharedPreferences { int getInt(String k,int d); boolean getBoolean(String k,boolean d); }",
"android/content/Intent.java": """package android.content; public class Intent { private final android.os.Bundle b; public Intent(android.os.Bundle b){this.b=b;} public android.os.Bundle getExtras(){return b;} public String action; public String getAction(){return action;} }""",
"android/os/Bundle.java": "package android.os; public class Bundle { public final java.util.HashMap<String,Object> m=new java.util.HashMap<String,Object>(); public Object get(String k){return m.get(k);} }",
"android/content/IntentFilter.java": "package android.content; public class IntentFilter { public String action=String.valueOf(new char[0]); public IntentFilter(){} public IntentFilter(String a){action=a;} public void addAction(String a){action+=a+' ';} }",
"android/content/BroadcastReceiver.java": "package android.content; public abstract class BroadcastReceiver { public boolean first; public final boolean isInitialStickyBroadcast(){return first;} public abstract void onReceive(Context c,Intent i); }",
}

# ---- the poller against the micom -------------------------------------------------------------------------------------
SIM = {
**ANDROID,
"android/os/SystemClock.java": "package android.os; public class SystemClock { public static long elapsedRealtime(){return sim.Clock.up();} }",
"android/os/ServiceManager.java": """package android.os; public class ServiceManager { public static IBinder diag,system;public static long diagFrom;
 public static IBinder getService(String n){return n.equals("com.hkmc.micom.hscanmicomservice")?sim.Clock.up()<diagFrom?null:diag:n.equals("com.hkmc.micom.system")?system:null;} }""",
"com/hkmc/micom/ISystemService.java": """package com.hkmc.micom; public interface ISystemService { int getMicomBootMode();
 abstract class Stub { public static ISystemService asInterface(android.os.IBinder b){return b==null?null:new Proxy((sim.BootMode)b);} private static class Proxy implements ISystemService { final sim.BootMode b;Proxy(sim.BootMode b){this.b=b;} public int getMicomBootMode(){return b.mode;} } } }""",
"sim/BootMode.java": "package sim; public class BootMode extends android.os.Binder { final public int mode; public BootMode(int m){mode=m;} }",
"android/content/Context.java": """package android.content; import java.util.*; public class Context implements SharedPreferences {
 public final HashMap<String,Object> prefs=new HashMap<String,Object>();public Intent sticky;private final List<BroadcastReceiver> rx=new ArrayList<BroadcastReceiver>();
 public Context getApplicationContext(){return this;} public SharedPreferences getSharedPreferences(String n,int m){return this;}
 public int getInt(String k,int d){Object v=prefs.get(k);return v==null?d:(Integer)v;} public boolean getBoolean(String k,boolean d){Object v=prefs.get(k);return v==null?d:(Boolean)v;}
 /** The stock broadcast is sticky: returned at once, its own callback seconds later (the main thread is busy at a start). */
 public BroadcastReceiver screen;   // OBD로 읽기 listens to it, on its own units alone
 public void screen(String action){Intent i=new Intent(null);i.action=action;screen.onReceive(this,i);}
 public Intent registerReceiver(final BroadcastReceiver r,IntentFilter f){if(f.action.contains("SCREEN_OFF")){screen=r;return null;}
  if(!f.action.equals("com.hkmc.intent.action.ACTION_ACC_STATUS_CHANGED"))throw new AssertionError(f.action);
  rx.add(r);final Intent i=sticky;if(i!=null)sim.Clock.in(9000,new Runnable(){public void run(){r.first=true;r.onReceive(Context.this,i);r.first=false;}});return i;}
 public void acc(Object st,long late){android.os.Bundle b=new android.os.Bundle();b.m.put("android.ibox.mode.EXTRA_ACC_STATUS",st);final Intent i=new Intent(b);sticky=i;
  for(final BroadcastReceiver r:rx)sim.Clock.in(late,new Runnable(){public void run(){r.onReceive(Context.this,i);}});} }""",
"com/veloster/vehicle/VehicleDash.java": """package com.veloster.vehicle; public class VehicleDash { public static VehicleProfile car=VehicleProfile.PETROL_DCT;
 public static float now(int s){return s==0?1800:s==9?15:0;} public static VehicleProfile profileNow(){return car;} }""",
"sim/Clock.java": """package sim; import java.util.PriorityQueue;
/** One thread, one clock: a sleep or a wait runs what falls due meanwhile and moves the time. up(): since boot; now(): the wall clock. */
public final class Clock {
 public static final class Stop extends Error {}
 private static final class Ev implements Comparable<Ev>{final long t,n;final Runnable r;Ev(long t,long n,Runnable r){this.t=t;this.n=n;this.r=r;}public int compareTo(Ev o){return t!=o.t?Long.compare(t,o.t):Long.compare(n,o.n);}}
 private static final PriorityQueue<Ev> Q=new PriorityQueue<Ev>();private static long up,seq;public static long end=Long.MAX_VALUE;
 public static long wall=1700000000000L;public static long up(){return up;} public static long now(){return wall+up;}
 public static void in(long ms,Runnable r){Q.add(new Ev(up+ms,seq++,r));} public static void at(long t,Runnable r){in(Math.max(0,t-up),r);}
 private static boolean event(long to){if(Q.isEmpty()||Q.peek().t>Math.min(to,end))return false;Ev e=Q.poll();up=Math.max(up,e.t);e.r.run();return true;}
 public static void sleep(long ms) throws InterruptedException {long to=up+Math.max(1,ms);while(event(to));up=Math.max(up,Math.min(to,end));if(up>=end)throw new Stop();}
 /** lock.wait(ms): back after the next event, which may have been the notify. */
 public static void await(Object lock,long ms) throws InterruptedException {long to=up+Math.max(1,ms);if(!event(to)){up=Math.min(to,end);if(up>=end)throw new Stop();}} }""",
"sim/Micom.java": """package sim; import android.os.*; import java.util.*;
/** The micom's diagnostic channel and the ECUs behind it. */
public final class Micom extends Binder {
 public static final int EMS=0x27,TCU=0x26,BCM=0x30;public static final long GUARD=7000;
 public boolean diesel,power,locked;public long onAt=Long.MIN_VALUE/2,refuseUntil;
 public long rtt=45;public boolean mute;   // the engine's reply time, and no reply at all (OBD로 읽기)
 public int listening(){return listeners.size();}
 public int outside;   // another tester on the engine: 0 none, 1 a HUD (we are answered nine times in ten), 2 one that keeps the engine to itself
 public final Map<String,byte[]> says=new HashMap<String,byte[]>();public int pending;   // ECU 번호: the replies by "ecu request"; how many times 7F xx 78 goes ahead of a CVN
 public final List<long[]> asked=new ArrayList<long[]>();   // {up, ecu, service, identifier}
 private final Set<IBinder> listeners=new LinkedHashSet<IBinder>();private final Random dice=new Random(7);
 @Override protected boolean onTransact(int code,Parcel d,Parcel r,int f){
  d.enforceInterface("com.hkmc.hscan.IHscanMicomService");
  if(code==1)listeners.add(d.readStrongBinder());else if(code==2)listeners.remove(d.readStrongBinder());
  else{for(int i=0;i<4;i++)d.readByte();ask(d.readByte()&0x7f,d.createByteArray());}
  r.writeNoException();return true;}
 private void ask(int ecu,byte[] q){
  long now=Clock.up();int id=q.length>2?(q[1]&255)<<8|q[2]&255:q.length>1?q[1]&255:0;asked.add(new long[]{now,ecu,q[0],id});
  if(power&&now-onAt<GUARD&&!locked){locked=true;reply(30,0x2f,new byte[]{0,1,(byte)0x96});}   // taken for an outside tester
  if(!power||locked)return;
  StringBuilder k=new StringBuilder(String.format("%X",ecu));for(byte x:q)k.append(String.format(" %02X",x&255));byte[] said=says.get(k.toString());
  if(mute)return;if(said!=null){long t=rtt;if(q[0]==9&&q[1]==6)for(int i=0;i<pending;i++,t+=4000)reply(t,ecu,new byte[]{0x7f,9,0x78});reply(t,ecu,said);return;}
  if(ecu==EMS&&(outside==2||outside==1&&dice.nextInt(10)==0))return;
  int n=now<refuseUntil&&q[0]!=1?0:bytes(ecu,q[0],id);if(n<0)return;
  byte[] a=new byte[n==0?3:n];if(n==0){a[0]=0x7f;a[1]=q[0];a[2]=0x31;}else{a[0]=(byte)(q[0]+0x40);System.arraycopy(q,1,a,1,q.length-1);}
  reply(n>8?150:45,ecu,a);}
 /** The reply's length; 0 a refusal, -1 silence. */
 private int bytes(int ecu,int sid,int id){
  if(sid==0x19||sid==0x18)return 3;   // no trouble codes
  if(ecu==EMS&&sid==1)return id==0x43||id==0x2f?diesel?-1:3:id==0x7a||id==0x7c?diesel?9:-1:id==0x00||id==0x01||id==0x0b||id==0x3c||id==0x46?6:-1;
  if(ecu==EMS&&sid==0x22)return id==0xE0F1?80:id==0xE001||id==0xE003||id==0xE00A?diesel?0:59:id==0xED03||id==0xED1D?diesel?59:0:0;
  if(ecu==TCU&&sid==0x22)return id>=0x1A4&&id<=0x1A9?37:0;
  return ecu==BCM&&sid==0x22&&id==0xC00B?23:ecu==EMS?0:-1;}
 private void reply(long ms,final int ecu,final byte[] a){Clock.in(ms,new Runnable(){public void run(){heard(ecu,a);}});}
 public void heard(int ecu,byte[] a){
  for(IBinder l:new ArrayList<IBinder>(listeners)){Parcel d=Parcel.obtain(),r=Parcel.obtain();d.writeInterfaceToken("com.hkmc.hscan.IHscanMicomListener");
   d.writeByte((byte)0xc7);d.writeByte((byte)0x80);d.writeByte((byte)(0x80|ecu));d.writeByteArray(a);
   try{l.transact(3,d,r,0);}catch(RemoteException e){throw new RuntimeException(e);}}}
 /** The other tester's own traffic: speed and rpm, four a second. */
 public void tester(final int kind,long from,final long to){Clock.at(from,new Runnable(){int i;public void run(){
  if(Clock.up()>=to){outside=0;return;}outside=kind;heard(EMS,i++%2==0?new byte[]{0x41,0x0c,0x1c,0x20}:new byte[]{0x41,0x0d,0x14});Clock.in(250,this);}});}
 public int count(long from,long to,int ecu){int n=0;for(long[] q:asked)if(q[0]>=from&&q[0]<to&&(ecu<0||q[1]==ecu))n++;return n;}
 public long first(long from){for(long[] q:asked)if(q[0]>=from)return q[0];return -1;} }""",
"com/veloster/vehicle/Start.java": """package com.veloster.vehicle; import android.content.Context;import android.os.ServiceManager;import android.util.Log;import java.util.*;import sim.*;
/** One start-up a run (args[0]): a new process, as on the head unit. */
public final class Start {
 static final int OIL=Telemetry.DID_E001,CLUTCH=Telemetry.DID_CLUTCH,TYRE=Telemetry.DID_TIRE,LOAD=0x43,FUEL=0x2f,CAT=0x3c,DPF=Telemetry.DID_DPF;
 static final Context car=new Context();static final Micom m=new Micom();static final Map<Integer,List<Long>> got=new HashMap<Integer,List<Long>>();static final ObdLive live=new ObdLive();
 static void check(boolean ok,String what){if(!ok)throw new AssertionError(what+"\\n"+tail());}
 static String tail(){String s=Log.all.toString();return s.substring(Math.max(0,s.length()-3000));}
 static void boot(int why){ServiceManager.diag=m;ServiceManager.system=why<0?null:new BootMode(why);}
 /** The ACC line itself; the stock broadcast reaches the app `late` ms after it. */
 static void acc(long at,final boolean on,final long late){Clock.at(at,new Runnable(){public void run(){m.power=on;if(on)m.onAt=Clock.up();car.acc(on?0:6,late);}});}
 static void at(long t,Runnable r){Clock.at(t,r);}
 static void run(long from,long to){at(from,new Runnable(){public void run(){poll();}});Clock.end=to;try{Clock.sleep(to);}catch(Clock.Stop e){/* over */}catch(InterruptedException e){throw new RuntimeException(e);}}
 static void poll(){try{java.lang.reflect.Field f=ObdLive.class.getDeclaredField("running");f.setAccessible(true);f.setBoolean(live,true);
   java.lang.reflect.Method l=ObdLive.class.getDeclaredMethod("loop",ObdLive.Sink.class,ObdLive.Gate.class);l.setAccessible(true);
   l.invoke(live,new ObdLive.Sink(){public void value(int k,byte[] d){List<Long> t=got.get(k);if(t==null)got.put(k,t=new ArrayList<Long>());t.add(Clock.up());}},new ObdLive.Gate(){public boolean open(){return true;}});
  }catch(java.lang.reflect.InvocationTargetException e){if(e.getCause() instanceof Error)throw (Error)e.getCause();throw new RuntimeException(e.getCause());}catch(Exception e){throw new RuntimeException(e);}}
 /** The first value of k after `from`, in ms from there; -1 none. */
 static long after(int k,long from){if(got.containsKey(k))for(long t:got.get(k))if(t>=from)return t-from;return -1;}
 /** The longest a value of k stood without a new one in [from, to). */
 static long gap(int k,long from,long to){long prev=from,g=0;if(got.containsKey(k))for(long t:got.get(k))if(t>=from&&t<to){g=Math.max(g,t-prev);prev=t;}return Math.max(g,to-prev);}
 static final long S=1000,BOOT=90*S;   // the poller starts 90 s after boot (BootQuiet)
 static void watch(long at){at(at,new Runnable(){public void run(){ObdLive.watch(car);}});}

 public static void main(String[] a) throws Exception {Start.class.getDeclaredMethod(a[0]).invoke(null);System.out.println("PASS "+a[0]);}

 /** 껐다 켬 with the head unit on: the case that lost every value for the drive. */
 static void restart(){boot(1);acc(19*S,true,200);watch(75*S);long off=300*S,on=320*S;acc(off,false,300);acc(on,true,1200);run(BOOT,600*S);
  check(!m.locked,"the micom took us for an outside tester");
  check(m.count(off+300,on+12*S,-1)==0,"asked while ACC was off or in its first 12 s: "+(m.first(off+300)-on));
  long first=m.first(on);check(first>=on+12*S&&first<on+14*S,"first request "+(first-on)+" ms after ACC on");
  check(Log.all.indexOf("OBD acc 6: paused")>=0&&Log.all.indexOf("OBD acc 0: ask in 12 s")>0,"the log says so");
  check(java.util.regex.Pattern.compile("OBD first ask 12\\\\.\\\\d s after acc on: 43 answered").matcher(Log.all).find(),"the first request and its answer are in the log");
  for(int k:new int[]{OIL,CLUTCH,CAT,FUEL,TYRE})check(after(k,on)>0&&after(k,on)<18*S,String.format("%X back %d ms after ACC on",k,after(k,on)));}
 /** The hidden obd_acc_wait, read at every start; a value that is not a whole number is the 12 s. */
 static void hidden(){boot(1);acc(19*S,true,200);watch(75*S);Object[] v={15,7.5f,"x",-3};long[] want={15*S,12*S,12*S,0};
  for(int i=0;i<v.length;i++){final Object x=v[i];long t=(300+i*200)*S;acc(t,false,300);at(t+S,new Runnable(){public void run(){car.prefs.put("obd_acc_wait",x);}});acc(t+20*S,true,1200);}
  run(BOOT,1200*S);
  for(int i=0;i<v.length;i++){long on=(320+i*200)*S,first=m.first(on);check(first>=on+want[i]&&first<on+want[i]+2500,v[i]+": first request "+(first-on)+" ms after ACC on");}}
 /** What the 12 s are for (and that this micom does what the car's does): with none, no reply for the rest of the drive. */
 static void no_wait(){boot(1);car.prefs.put("obd_acc_wait",0);acc(19*S,true,200);watch(75*S);acc(300*S,false,300);acc(320*S,true,1200);run(BOOT,900*S);
  check(m.locked&&after(OIL,320*S)<0&&after(LOAD,320*S)<0,"asked at once: nothing back");check(Log.all.indexOf("OBD micom status 2F: 000196, acc 0, asking")>0,"the status packet is logged");}
 /** The ignition started the head unit: ACC has been on since, nothing to wait for when the poller starts. */
 static void cold(){boot(1);acc(19*S,true,200);watch(88*S);run(BOOT,300*S);
  check(!m.locked&&m.first(0)-BOOT<S,"asked "+(m.first(0)-BOOT)+" ms after the poller started");
  check(Log.all.indexOf("OBD acc 0: ask in 0 s (on since boot)")>=0&&java.util.regex.Pattern.compile("OBD first ask 90\\\\.\\\\d s after boot: 43 answered").matcher(Log.all).find(),"the log says so");}
 /** ... but not in the first 12 s of ACC on when the dashboard is opened by hand as soon as the screen is up: the stock broadcast
  *  came 18-34 s into such boots, and for how long it has been there is not said. */
 static void opened_early(){boot(1);acc(19*S,true,200);watch(24*S);run(24*S,200*S);long first=m.first(0);check(!m.locked&&first>=31*S&&first<37*S,"first request at "+first);}
 static void opened_early_slow(){boot(1);acc(34*S,true,200);watch(38*S);run(38*S,200*S);long first=m.first(0);check(!m.locked&&first>=46*S&&first<48*S,"first request at "+first);}
 /** ... nor opened before the broadcast. */
 static void opened_first(){boot(1);watch(30*S);acc(33*S,true,1500);run(30*S,200*S);long first=m.first(0);check(!m.locked&&first>=45*S&&first<48*S,"first request at "+first);}
 /** The door (or the phone) woke the head unit and ACC came on later, before we listened: when is not known, so 12 s from now. */
 static void woken(){boot(2);car.acc(6,0);acc(86*S,true,200);watch(88*S);run(BOOT,300*S);
  long first=m.first(0);check(!m.locked&&first>=100*S&&first<101*S,"first request at "+first);check(after(OIL,86*S)<18*S,"oil "+after(OIL,86*S));}
 /** ... or after: 12 s from ACC on; nothing goes before it. */
 static void woken_first(){boot(2);car.acc(255,0);watch(75*S);acc(200*S,true,1500);run(BOOT,400*S);
  long first=m.first(0);check(!m.locked&&first>=212*S&&first<215*S,"first request at "+first);}
 /** Why it booted is not to be had (another firmware): the 12 s, not a guess. */
 static void unknown(){boot(-1);acc(80*S,true,200);watch(88*S);run(BOOT,300*S);long first=m.first(0);check(!m.locked&&first>=100*S&&first<101*S,"first request at "+first);}
 /** 시동 때 계기판 열기 hears the ignition come on again, once each time; one that is on already when we begin to listen is no start. */
 static void started_again(){boot(1);final List<Long> n=new ArrayList<Long>();ObdLive.started=new Runnable(){public void run(){n.add(Clock.up());}};
  acc(19*S,true,200);watch(75*S);acc(300*S,false,300);acc(320*S,true,1200);acc(500*S,false,300);acc(505*S,true,300);run(BOOT,600*S);
  check(n.size()==2&&n.get(0)>=320*S&&n.get(0)<322*S&&n.get(1)>=505*S,"starts heard: "+n);}
 /** The app starts anew long after boot (an update, a crash): the boot's reason says nothing about this ACC on. */
 static void late_process(){boot(1);acc(596*S,true,200);watch(600*S);run(600*S,900*S);long first=m.first(0);check(!m.locked&&first>=612*S&&first<613*S,"first request at "+first);}
 /** No ACC status at all (a bench unit): asks as ever. */
 static void bench(){boot(1);m.power=true;watch(75*S);run(BOOT,200*S);check(m.first(0)-BOOT<S&&after(OIL,BOOT)<4*S,"asks at once");}
 /** The diagnostic service comes late: tried again, then as usual. */
 static void late_service(){boot(1);ServiceManager.diagFrom=130*S;acc(19*S,true,200);watch(75*S);run(BOOT,400*S);check(after(OIL,BOOT)<65*S&&after(OIL,BOOT)>40*S,"oil "+after(OIL,BOOT));}
 /** 고장코드 읽기 goes through the same gate: it waits the 12 s out, and sends nothing while ACC is off. */
 static void trouble_codes() throws Exception {boot(1);acc(19*S,true,200);watch(75*S);final long on=320*S;acc(300*S,false,300);acc(on,true,1200);final List<List<Dtc.Ecu>> r=new ArrayList<List<Dtc.Ecu>>();
  Runnable read=new Runnable(){public void run(){try{r.add(DtcReader.readAll(null));}catch(Exception e){throw new RuntimeException(e);}}};
  Clock.end=600*S;try{Clock.sleep(305*S);read.run();check(m.asked.isEmpty(),"ACC off: nothing sent");check(r.get(0).size()==6&&r.get(0).get(0).error!=null,"every ECU: no reply");
   Clock.sleep(on+3*S-Clock.up());read.run();}catch(Clock.Stop e){check(false,"never came back");}
  long first=m.first(0);check(!m.locked&&first>=on+12*S&&first<on+14*S,"first request "+(first-on)+" ms after ACC on");Dtc.Ecu e=r.get(1).get(0);check(e.error==null,"the engine answered");
  // the lamp and the permanent codes: once a read, to the engine alone; this one is silent on the multi-PID ask and refuses 0A
  StringBuilder own=new StringBuilder();for(long[] q:m.asked)if(q[2]!=0x19&&q[2]!=0x18)own.append(String.format("%X:%X/%X ",q[1],q[2],q[3]));
  check(own.toString().equals("27:1/121 27:1/1 27:A/0 "),"asked besides the lists: "+own);check(e.lamp&&e.obd!=null&&e.obd.clearKm<0&&e.permanent<0,"lamp in, the rest unknown");
  check(!r.get(0).get(0).lamp||r.get(0).get(0).obd==null,"ACC off: nothing known");
  java.lang.reflect.Method p=ObdLive.class.getDeclaredMethod("passive",int.class,byte[].class);p.setAccessible(true);   // our own read's replies are no other tester
  for(boolean busy:new boolean[]{true,false}){ObdLive.diagBusy=busy;for(int i=0;i<3;i++)p.invoke(live,Micom.EMS,new byte[]{0x59,0x02,(byte)0xff});check(ObdLive.listening(Clock.up())!=busy,"listen only, our read "+busy);}ObdLive.diagBusy=false;}

 /** ECU 번호: through the same gate, each item once, reads only; the poller stands still meanwhile and goes on after it. */
 static void ecu_numbers() throws Exception {boot(1);acc(19*S,true,200);watch(75*S);final long on=320*S;acc(300*S,false,300);acc(on,true,1200);
  m.says.put("27 09 00",new byte[]{0x49,0,0x55,0x40,0,0});m.says.put("27 09 04",cal());m.says.put("27 09 06",new byte[]{0x49,6,1,0,0,0,7});m.pending=2;   // 09 0A: listed, and refused
  m.says.put("27 22 F1 87",new byte[]{0x62,(byte)0xf1,(byte)0x87,'T','E','S','T'});m.says.put("27 22 F1 97",new byte[]{0x62,(byte)0xe0,1,'N','O'});m.says.put("26 22 F1 82",new byte[]{0x62,(byte)0xf1,(byte)0x82,'G','B','O','X'});
  Clock.end=900*S;try{Clock.sleep(150*S);   // the ACC on, past its 12 s: nothing but the car stops it
   for(String car:new String[]{"jsn_kr","ighev_kr","osev_kr","aeev_kr","lfflhev_kr","aephev_kr",""}){CarModel.use(car);
    try{DtcReader.readIds(true,null);check(false,car+" was read");}catch(IllegalStateException e){check(m.asked.isEmpty()&&!ObdLive.diagBusy,car+": nothing sent, the poller not stopped");}}
   m.pending=0;for(String car:new String[]{"ad_kr","adpe_kr","js_kr","lffl_kr","ig_kr","ig19_kr","os_kr","os19_kr","tlfl_kr","qx_kr","tm_kr","vf_kr","vfsd_kr","nc18_kr"}){CarModel.use(car);   // the 시험 cars: these two units, reads only, and nothing else opens
    m.asked.clear();EcuId.Read r=DtcReader.readIds(true,null);check(r.got.containsKey("27.F187")&&r.got.containsKey("26.F182")&&m.count(0,Long.MAX_VALUE,Micom.TCU)>0,car+" read: "+r.got);
    for(long[] q:m.asked)check((q[1]==Micom.EMS||q[1]==Micom.TCU)&&(q[2]==9||q[2]==0x22)&&q[3]!=0xF190&&q[3]!=0xF18C&&!(q[2]==9&&q[3]==2),car+": a read of the engine or the transmission: "+Arrays.toString(q));
    m.asked.clear();DtcReader.readIds(false,null);check(!m.asked.isEmpty()&&m.count(0,Long.MAX_VALUE,Micom.TCU)==0,car+", a manual: no transmission asked");
    m.asked.clear();try{DtcReader.readAll(null);check(false,car+": trouble codes read");}catch(IllegalStateException e){check(m.asked.isEmpty()&&!ObdLive.diagBusy,car+": trouble codes stay closed");}}
   check(Clock.up()<300*S,"all read before the ACC goes off");CarModel.use("pd_kr");m.pending=2;m.asked.clear();Clock.sleep(305*S-Clock.up());EcuId.Read r=DtcReader.readIds(true,null);check(m.asked.isEmpty()&&r.got.isEmpty(),"ACC off: nothing sent");
   Clock.sleep(on+3*S-Clock.up());r=DtcReader.readIds(true,null);
   long first=m.first(0);check(!m.locked&&first>=on+12*S&&first<on+14*S,"first request "+(first-on)+" ms after ACC on");
   check(r.got.toString().equals("{26.F182=47424F58, 27.0904=54455354303100000000000000000000, 27.0906=00000007, 27.F187=54455354}"),"read: "+r.got);
   Set<String> seen=new HashSet<String>();StringBuilder car=new StringBuilder();for(long[] q:m.asked){check(seen.add(q[1]+"/"+q[2]+"/"+q[3]),"asked twice: "+Arrays.toString(q));
    check((q[2]==9||q[2]==0x22)&&q[3]!=0xF190&&q[3]!=0xF18C&&!(q[2]==9&&q[3]==2),"a read, no VIN, no serial number: "+Arrays.toString(q));if(q[2]==9)car.append(String.format("%X:%02X ",q[1],q[3]));}
   check(car.toString().equals("27:00 27:0A 27:04 27:06 26:00 "),"service 09: what the ECU has: "+car);check(!ObdLive.diagBusy,"the poller is let go");
   m.asked.clear();m.pending=8;long t=Clock.up();r=DtcReader.readIds(false,null);check(Clock.up()-t<30*S&&!r.got.containsKey("27.0906")&&r.got.containsKey("27.F187"),"a CVN that never comes is left after 15 s: "+(Clock.up()-t));
   check(m.count(0,Long.MAX_VALUE,Micom.TCU)==0,"a manual: no transmission asked");
   Clock.sleep(30*S);m.asked.clear();m.power=false;t=Clock.up();DtcReader.readIds(true,null);check(m.asked.size()==6&&Clock.up()-t<12*S,"silent: three asks an ECU, "+m.asked.size());m.power=true;
   m.asked.clear();final int[] n={0};try{DtcReader.readIds(true,new DtcReader.Progress(){public void step(String e){if(++n[0]==3)throw new IllegalStateException("moving");}});check(false,"went on");}catch(IllegalStateException e){/* stopped */}
   check(m.asked.size()==2&&!ObdLive.diagBusy,"stopped on the way: no more requests, the poller let go");
  }catch(Clock.Stop e){check(false,"never came back");}}
 private static byte[] cal(){byte[] b=new byte[19];b[0]=0x49;b[1]=4;b[2]=1;b[3]='T';b[4]='E';b[5]='S';b[6]='T';b[7]='0';b[8]='1';return b;}
 /** ... and the live values stand still for the read alone: their pace is the same before and after it. */
 static void ecu_numbers_live(){boot(1);acc(19*S,true,200);watch(75*S);final long[] t=new long[2];
  at(300*S,new Runnable(){public void run(){ObdLive.diagBusy=true;}});at(320*S,new Runnable(){public void run(){ObdLive.diagBusy=false;}});run(BOOT,700*S);
  for(int k:new int[]{LOAD,OIL,CLUTCH,CAT})check(after(k,320*S)<25*S,String.format("%X back %d ms after the read",k,after(k,320*S)));
  int b=m.count(200*S,300*S,-1),c=m.count(400*S,500*S,-1);check(m.count(302*S,320*S,-1)==0&&Math.abs(b-c)<=b/10,"requests in 100 s: "+b+", then "+c);}

 /** The head unit's clock is put back on the way (by hand, by GPS), a reply under way too: the requests go on as they were, none waits
  *  for the clock to catch up. Forward again: no burst. */
 static void clock_back(){boot(1);acc(19*S,true,200);watch(75*S);
  at(300*S+20,new Runnable(){public void run(){Clock.wall-=600*S;}});at(500*S+20,new Runnable(){public void run(){Clock.wall+=600*S;}});run(BOOT,700*S);
  for(int k:new int[]{LOAD,OIL,CLUTCH,CAT,FUEL,TYRE})check(gap(k,280*S,700*S)<Telemetry.STALE_MS,String.format("%X stood %d ms",k,gap(k,280*S,700*S)));
  int b=m.count(200*S,300*S,-1);for(long t=300*S;t<700*S;t+=100*S){int n=m.count(t,t+100*S,-1);check(Math.abs(n-b)<=b/10,"requests in 100 s: "+b+", then "+n);}}
 /** ... while 고장코드 읽기 waits for an ECU that says nothing. */
 static void clock_back_codes(){boot(1);m.power=true;Clock.end=3000*S;try{Clock.sleep(200*S);
   Clock.in(60,new Runnable(){public void run(){Clock.wall-=600*S;}});m.locked=true;long t=Clock.up();DtcReader.readAll(null);check(Clock.up()-t<120*S,"the read took "+(Clock.up()-t)+" ms");}
  catch(Clock.Stop e){check(false,"never came back");}catch(Exception e){throw new RuntimeException(e);}}
 /** A HUD beside us: the engine answers us too, so every value stays, not even dim (OLD_MS). */
 static void hud(){boot(1);acc(19*S,true,200);watch(75*S);m.tester(1,0,Long.MAX_VALUE);run(BOOT,900*S);
  for(int k:new int[]{LOAD,OIL,CAT,CLUTCH})check(gap(k,BOOT+15*S,900*S)<Telemetry.OLD_MS,String.format("%X stood %d ms",k,gap(k,BOOT+15*S,900*S)));
  check(gap(FUEL,BOOT+15*S,900*S)<Telemetry.STALE_MS,"fuel stood "+gap(FUEL,BOOT+15*S,900*S));
  check(java.util.regex.Pattern.compile("\\\\| listen [1-9]\\\\d*/[1-9]").matcher(ObdLive.summary()).find(),"the status line counts them: "+ObdLive.summary());}
 /** A tester that keeps the engine to itself (a DAG3): one short request every 10 s at most, and all back once it is unplugged. */
 static void taken(){boot(1);acc(19*S,true,200);watch(75*S);m.tester(2,0,400*S);run(BOOT,700*S);
  int n=m.count(BOOT+10*S,400*S,Micom.EMS);check(n<=31,"asked the engine "+n+" times in 300 s");
  for(long[] q:m.asked)if(q[0]>BOOT+10*S&&q[0]<400*S&&q[1]==Micom.EMS)check(q[2]==1&&q[3]==0,"01 00 only");
  check(gap(CLUTCH,BOOT+5*S,400*S)<5*S,"the transmission answers us all the while");
  check(after(OIL,400*S)>0&&after(OIL,400*S)<25*S,"oil back "+after(OIL,400*S)+" ms after it was unplugged");}
 /** ... plugged in on the way. */
 static void taken_midway(){boot(1);acc(19*S,true,200);watch(75*S);m.tester(2,300*S,600*S);run(BOOT,900*S);
  int n=m.count(312*S,600*S,Micom.EMS);check(n<=30,"asked the engine "+n+" times in 288 s");check(after(OIL,600*S)>0&&after(OIL,600*S)<25*S,"oil back "+after(OIL,600*S));}
 /** A diesel answers no 01 43 at all: beside a HUD that is no reason to rest the engine. */
 static void diesel_hud(){boot(1);m.diesel=true;VehicleDash.car=VehicleProfile.DIESEL_DCT;acc(19*S,true,200);watch(75*S);m.tester(1,0,Long.MAX_VALUE);run(BOOT,900*S);
  check(gap(DPF,BOOT+15*S,900*S)<Telemetry.OLD_MS,"the DPF block stood "+gap(DPF,BOOT+15*S,900*S));}
 /** A remote start refuses everything but the standard values for minutes: oil and clutch come once it stops. */
 static void refused(){boot(5);m.refuseUntil=240*S;acc(19*S,true,200);watch(75*S);run(BOOT,900*S);
  for(int k:new int[]{OIL,CLUTCH,TYRE})check(after(k,240*S)>0&&after(k,240*S)<125*S,String.format("%X %d ms after the refusals stopped",k,after(k,240*S)));}
 /** The 19 identifiers no screen shows are asked on the command only (TEST obd probe), once each. */
 static void probe(){boot(1);acc(19*S,true,200);watch(75*S);final int[] n={0,0};
  at(800*S,new Runnable(){public void run(){n[0]=m.asked.size();for(long[] q:m.asked)check(q[3]!=0xE003&&q[3]!=0xE00A&&q[3]!=0xE0F2&&q[1]!=0x24,"no probe by itself");ObdLive.probeNow=true;}});
  run(BOOT,1500*S);int e003=0,tpms=0;for(long[] q:m.asked){if(q[3]==0xE003)e003++;if(q[1]==0x24)tpms++;}
  check(e003==1&&tpms==2,"once each: E003 "+e003+", TPMS "+tpms);int lines=0;for(String l:Log.all.toString().split("\\n"))if(l.startsWith("OBD probe "))lines++;check(lines==19,"19 lines in the log: "+lines);}
}
""",
}

# ---- hscan ahead of the rest (VehicleDataClient.early): real threads, a socket the test feeds -------------------------
EARLY = {
**ANDROID,
"android/os/SystemClock.java": "package android.os; public class SystemClock { public static long elapsedRealtime(){return System.nanoTime()/1000000;} }",
"android/os/Handler.java": "package android.os; public class Handler { public boolean postDelayed(Runnable r,long ms){return true;} public void removeCallbacks(Runnable r){} }",
"android/os/Process.java": """package android.os; public class Process { public static final int THREAD_PRIORITY_BACKGROUND=10,THREAD_PRIORITY_DEFAULT=0;
 public static final java.util.Map<String,Integer> nice=new java.util.concurrent.ConcurrentHashMap<String,Integer>(); public static void setThreadPriority(int p){nice.put(Thread.currentThread().getName(),p);} }""",
"android/content/Context.java": "package android.content; public class Context { public Context getApplicationContext(){return this;} }",
"android/net/LocalSocketAddress.java": "package android.net; public class LocalSocketAddress { public enum Namespace { ABSTRACT } public LocalSocketAddress(String n,Namespace s){} }",
"android/net/LocalSocket.java": """package android.net; import java.io.*; import java.util.concurrent.*; public class LocalSocket {
 public static final BlockingQueue<byte[]> feed=new LinkedBlockingQueue<byte[]>();public static volatile int connects,open;private volatile boolean up;
 public void connect(LocalSocketAddress a) throws IOException {connects++;open++;up=true;} public void setSoTimeout(int ms) throws IOException {} public synchronized void close() throws IOException {if(up)open--;up=false;}
 public InputStream getInputStream(){return new InputStream(){public int read(){throw new AssertionError();}
  @Override public int read(byte[] b) throws IOException {try{byte[] x=feed.poll(50,TimeUnit.MILLISECONDS);if(!up)return -1;if(x==null)throw new InterruptedIOException();System.arraycopy(x,0,b,0,x.length);return x.length;}catch(InterruptedException e){return -1;}}};} }""",
"com/veloster/vehicle/ObdLive.java": """package com.veloster.vehicle; public class ObdLive { public interface Sink{void value(int k,byte[] d);} public interface Gate{boolean open();} public static final java.util.List<String> did=new java.util.ArrayList<String>();
 public static void watch(android.content.Context c){did.add("watch");} public void start(Sink s,Gate g){did.add("start");} public void stop(){did.add("stop");} }""",
"com/veloster/vehicle/TmHscan.java": "package com.veloster.vehicle; public class TmHscan { public interface Sink{void value(int s,float v,boolean ok);} public interface Gate{boolean open();} public void start(Sink s,Gate g){} public void stop(){} }",
"com/veloster/dashboard/RearPip.java": "package com.veloster.dashboard; final class RearPip { static void lookBack(android.content.Context c){} static void gear(int g){} static void stock(boolean on){} }",
"com/veloster/vehicle/VehicleDash.java": """package com.veloster.vehicle; public class VehicleDash { public static volatile int records,clears;public static String engine="";
 public static final Object LOCK=new Object();
 public static void hscanPd(int c,int f,byte[] d,long at){synchronized(LOCK){records++;}} public static void hscanArrived(){} public static void ignition(boolean on){clears++;} public static void engine(android.content.Context c,boolean on){engine+=on?"on ":"off ";}
 public static void rpm(byte[] b){} public static void gforce(byte[] b){} public static void temperatures(byte[] b){} public static void units(byte[] b){} public static void additional(byte[] b){} public static void wheels(byte[] b){}
 public static void speed(int v){} public static void rearView(int v){} public static void calculateObserved(){} public static void obd(int k,byte[] d){} public static void tm(int s,float v,boolean ok){} }""",
"com/veloster/dashboard/BootReceiver.java": "package com.veloster.dashboard; public class BootReceiver { static void watchStarts(android.content.Context c){} }",
"com/veloster/dashboard/Early.java": """package com.veloster.dashboard; import android.net.LocalSocket;import android.os.Process;import com.veloster.vehicle.*;
public final class Early {
 static final android.content.Context car=new android.content.Context();
 static void check(boolean ok,String what){if(!ok)throw new AssertionError(what+"\\n"+android.util.Log.all);}
 static byte[] block(){byte[] b=new byte[264],h={(byte)255,11,(byte)142,1,(byte)139,(byte)199,1,0,(byte)199,1,0,8,8,5,11,(byte)0xca,9,11,10,0,0x7f};System.arraycopy(h,0,b,0,h.length);for(int i=0;i<263;i++)b[263]^=b[i];return b;}
 /** A block sent now reaches the model (within 5 s). */
 static boolean arrives() throws Exception {int n=VehicleDash.records;for(int i=0;i<250;i++){LocalSocket.feed.add(block());Thread.sleep(20);if(VehicleDash.records>n)return true;}return false;}
 public static void main(String[] a) throws Exception {
  VehicleDataClient.early(car);VehicleDataClient.early(car);
  check(arrives()&&LocalSocket.connects==1,"rpm and speed come at once, over one connection");
  check(VehicleDash.engine.isEmpty()&&ObdLive.did.isEmpty()&&!VehicleDataClient.held(),"nothing else has started: no OBD, no engine tick");
  check(Process.nice.get("n-hscan-decode")==Process.THREAD_PRIORITY_BACKGROUND&&!Process.nice.containsKey("n-hscan-read"),"the decoding yields to the stock start-up, the reading does not (hscand waits for no one)");
  VehicleDataClient.hold(car,"float",true);
  check(ObdLive.did.toString().equals("[watch, start]"),"ACC is watched before the poller starts: "+ObdLive.did);
  check(VehicleDash.engine.equals("on ")&&VehicleDash.clears==0,"the rush over: the engine starts, the values stay");
  check(arrives()&&LocalSocket.connects==1,"the same connection goes on");check(Process.nice.get("n-hscan-decode")==Process.THREAD_PRIORITY_DEFAULT,"at its usual priority again");
  VehicleDataClient.early(car);check(LocalSocket.connects==1,"held already: nothing to do");
  VehicleDataClient.hold(car,"float",false);Thread.sleep(200);check(LocalSocket.open==0&&VehicleDash.engine.equals("on off "),"let go: closed");
  VehicleDataClient.early(car);check(arrives()&&LocalSocket.connects==2,"early again");VehicleDataClient.hold(car,"float",false);
  int n=VehicleDash.records;LocalSocket.feed.add(block());Thread.sleep(200);check(LocalSocket.open==0&&VehicleDash.records==n,"the window went during the rush: closed too, nothing more arrives");
  VehicleDataClient.hold(car,"dash",true);check(VehicleDash.clears==1&&arrives(),"a start without it: from blank, as ever");
  reads_on();System.out.println("PASS early");System.exit(0);}
 /** hscand writes to its subscribers in turn and waits for each without a limit (2027-01-01): a main thread that hangs with the client's and the
  *  model's locks must not stop the reading. Called with values coming. */
 static void reads_on() throws Exception {
  final Object client;java.lang.reflect.Method m=VehicleDataClient.class.getDeclaredMethod("shared",android.content.Context.class);m.setAccessible(true);client=m.invoke(null,car);int n;
  synchronized(client){synchronized(VehicleDash.LOCK){n=VehicleDash.records;
   for(int i=0;i<100;i++){LocalSocket.feed.add(block());long t=System.nanoTime();while(!LocalSocket.feed.isEmpty()){check(System.nanoTime()-t<1000000000L,"block "+i+" is left unread while the main thread hangs");Thread.sleep(1);}}
   check(VehicleDash.records<=n+1,"the model was held: "+(VehicleDash.records-n));}}
  check(arrives(),"values again after it");}
}
""",
}


# ---- OBD로 읽기 (ObdOnly): a unit without Blue Link, the same micom ------------------------------------------------------
ONLY = {
"android/os/Build.java": ANDROID["android/os/Build.java"].replace('"pd_kr"', '"ig_kr"').replace('"daudioplus_pd_kr"', '"daudiopluslow_ig_kr"'),
"com/veloster/vehicle/Only.java": """package com.veloster.vehicle; import android.content.Context;import android.os.*;import android.util.Log;import java.util.*;import sim.*;
/** One case a run (args[0]). The values land in a real Telemetry. */
public final class Only {
 static final long S=1000,ON=100*S,ASK=ON+12*S;static final Context car=new Context();static final Micom m=new Micom();static final ObdLive live=new ObdLive();static final Telemetry data=new Telemetry();
 static final int[] ALL={0x04,0x05,0x0c,0x0d,0x0f,0x11,0x20,0x2f,0x40,0x42};
 static void check(boolean ok,String what){if(!ok)throw new AssertionError(what+"\\n"+Log.all);}
 static void at(long t,Runnable r){Clock.at(t,r);}
 static void say(String q,int... a){byte[] b=new byte[a.length];for(int i=0;i<b.length;i++)b[i]=(byte)a[i];m.says.put("27 "+q,b);}
 /** The engine's lists and a value for each PID it has. */
 static void engine(int... pids){for(int l=0;l<3;l++){int k=0;for(int p:pids)if(p>l*32&&p<=l*32+32)k|=1<<(32-(p-l*32));
   say(String.format("01 %02X",l*32),0x41,l*32,k>>>24,k>>>16&255,k>>>8&255,k&255);}
  for(int p:pids)if(p%32!=0)say(String.format("01 %02X",p),p==0x0c||p==0x42?new int[]{0x41,p,p==0x0c?0x1a:0x36,p==0x0c?0xf8:0xb0}:new int[]{0x41,p,p==0x0d?60:0x80});}
 static void run(long to){ServiceManager.diag=m;ObdLive.watch(car);
  at(90*S,new Runnable(){public void run(){poll();}});
  Clock.end=to;try{Clock.sleep(to);}catch(Clock.Stop e){}catch(InterruptedException e){throw new RuntimeException(e);}}
 static void poll(){try{java.lang.reflect.Field f=ObdLive.class.getDeclaredField("running");f.setAccessible(true);f.setBoolean(live,true);
   java.lang.reflect.Method l=ObdLive.class.getDeclaredMethod("loopOnly",ObdLive.Sink.class,ObdLive.Gate.class);l.setAccessible(true);
   l.invoke(live,new ObdLive.Sink(){public void value(int k,byte[] d){data.obd(k,d,Clock.up());}},new ObdLive.Gate(){public boolean open(){return true;}});
  }catch(java.lang.reflect.InvocationTargetException e){if(e.getCause() instanceof Error)throw (Error)e.getCause();throw new RuntimeException(e.getCause());}catch(Exception e){throw new RuntimeException(e);}}
 static void acc(long t,final boolean on){at(t,new Runnable(){public void run(){m.power=on;if(on)m.onAt=Clock.up();car.acc(on?0:6,300);}});}
 static void on(){car.prefs.put("obd_only",true);acc(ON,true);}
 static float v(int slot){Telemetry.Sample s=data.sample(slot,Clock.up());return s.valid?s.value:Float.NaN;}
 /** Service 01 to the engine alone, from the list of eight and the three lists. */
 static void clean(){for(long[] q:m.asked)check(q[1]==0x27&&q[2]==1&&(q[3]%32==0&&q[3]<=0x40||Arrays.binarySearch(ALL,(int)q[3])>=0),String.format("sent %X: %X %X",q[1],q[2],q[3]));}
 static int asks(int pid,long from,long to){int n=0;for(long[] q:m.asked)if(q[3]==pid&&q[0]>=from&&q[0]<to)n++;return n;}
 public static void main(String[] a) throws Exception {ObdOnly.unit(Build.PRODUCT,"daudioplus_ig_kr");check(!ObdOnly.car()&&SettingsLayout.count(SettingsLayout.DIAG)==7,"not with Blue Link: no row either");ObdOnly.unit("pd_kr","daudiopluslow_pd_kr");check(!ObdOnly.car(),"no i30 PD");Only.class.getDeclaredMethod(a[0]).invoke(null);clean();System.out.println("PASS "+a[0]);}

 /** Never turned on: no request and not even a listener, through ignitions. */
 static void off(){engine(ALL);acc(ON,true);acc(400*S,false);acc(500*S,true);run(1000*S);check(ObdOnly.car()&&SettingsLayout.count(SettingsLayout.DIAG)==8,"the row");check(m.asked.isEmpty()&&m.listening()==0,m.asked.size()+" requests, "+m.listening()+" listeners");}
 static void values(){on();engine(ALL);final float[] g=new float[8];final int[] k={0,7,2,Telemetry.INTAKE,Telemetry.ENGINE_LOAD,Telemetry.THROTTLE_POS,Telemetry.BAT_VOLTAGE,Telemetry.FUEL_LEVEL};
  final int[] holes={0};for(long t=ASK+15*S;t<590*S;t+=100)at(t,new Runnable(){public void run(){for(int i=0;i<8;i++){g[i]=v(k[i]);if(Float.isNaN(g[i]))holes[0]++;}}});
  run(600*S);check(m.first(0)>=ASK&&!m.locked,"first asked "+(m.first(0)-ON)+" ms after ACC on");check(holes[0]==0,holes[0]+" times a value was missing");
  float[] w={1726,60,88,88,50.2f,50.2f,14f,0};for(int i=0;i<7;i++)check(Math.abs(g[i]-w[i])<.1f,"slot "+k[i]+": "+g[i]);
  check(asks(0x0c,ASK+15*S,ASK+75*S)>=50&&asks(0x05,ASK+15*S,ASK+75*S)<=7,"pace");for(int i=0;i<3;i++)check(asks(i*32,0,600*S)==1,"a list once");
  check(ObdOnly.said()[0].equals("응답 중")&&ObdOnly.said()[1].contains("45 ms"),Arrays.toString(ObdOnly.said()));
  check(Log.all.indexOf("OBD only lists")>0,"in the log");}
 /** No answer: a handful of requests, further and further apart, then none until the next ignition. */
 static void silent(){on();m.mute=true;run(3000*S);check(m.asked.size()==6,m.asked.size()+" requests");check(m.count(1000*S,3000*S,-1)==0,"still asking");
  check(ObdOnly.said()[0].startsWith("답 없음")&&!data.sample(0,Clock.up()).seen&&!ObdOnly.unsure(),ObdOnly.said()[0]);}
 static void again(){on();m.mute=true;acc(2000*S,false);acc(2100*S,true);run(2200*S);check(m.count(1000*S,2112*S,-1)==0&&m.count(2112*S,2200*S,-1)>=2,"asked anew after the next ignition");}
 /** Only what the list says. */
 static void some(){on();engine(0x05,0x0c,0x0d);run(400*S);check(asks(0x20,0,400*S)==0&&asks(0x04,0,400*S)==0&&asks(0x42,0,400*S)==0,"asked what the engine has not");check(v(0)==1726&&Float.isNaN(v(Telemetry.ENGINE_LOAD)),"rpm "+v(0));}
 /** A reply in 300 ms: slower, and the moving values stay; in 900 ms: over the wait, none of ours, and nothing invented. */
 static void slow(){on();engine(ALL);m.rtt=300;final int[] holes={0};for(long t=ASK+20*S;t<590*S;t+=100)at(t,new Runnable(){public void run(){for(int s:new int[]{0,7,Telemetry.ENGINE_LOAD,Telemetry.THROTTLE_POS})if(Float.isNaN(v(s)))holes[0]++;}});
  run(600*S);check(holes[0]==0,holes[0]+" times a moving value was missing");
  for(int i=1;i<m.asked.size();i++)check(m.asked.get(i)[0]-m.asked.get(i-1)[0]>=400,"asked before the reply and the pause");}
 static void too_slow(){on();engine(ALL);m.rtt=900;run(3000*S);check(m.count(1000*S,3000*S,-1)==0,"gave up: "+m.asked.size());check(Float.isNaN(v(0)),"no value");}
 /** Refused: the list (nothing asked beyond it), or one PID (let go, the rest goes on). */
 static void refused(){on();say("01 00",0x7f,1,0x11);run(3000*S);check(m.asked.size()==6,m.asked.size()+" requests");}
 static void refused_one(){on();engine(ALL);say("01 0F",0x7f,1,0x12);run(1000*S);check(Float.isNaN(v(Telemetry.INTAKE))&&v(0)==1726,"no intake, rpm goes on");check(asks(0x0f,0,1000*S)<=20,asks(0x0f,0,1000*S)+" asks");}
 /** The replies stop on the road: the values go within their own age, the car is not taken for a standing one, and they come back. */
 static void cut(){on();engine(ALL);at(300*S,new Runnable(){public void run(){check(v(7)==60&&ObdOnly.unsure(),"driving");m.mute=true;}});
  at(303*S,new Runnable(){public void run(){Telemetry.Sample s=data.sample(7,Clock.up());check(!s.valid&&Float.isNaN(v(0)),"an old value is shown");check(ObdOnly.unsure(),"no speed taken for a stop");}});
  at(320*S,new Runnable(){public void run(){m.mute=false;}});run(400*S);check(v(7)==60&&v(0)==1726,"back");}
 /** The ignition off for the engine but ACC left on (radio): given up within ten minutes. */
 static void engine_off(){on();engine(ALL);at(300*S,new Runnable(){public void run(){m.mute=true;}});run(4000*S);check(m.count(900*S,4000*S,-1)==0,"an engine asleep is asked on");check(m.count(300*S,900*S,-1)<=12,m.count(300*S,900*S,-1)+" requests");}
 static void acc_off(){on();engine(ALL);acc(300*S,false);at(310*S,new Runnable(){public void run(){check(!ObdOnly.unsure(),"ACC off is a stop");}});acc(500*S,true);run(600*S);
  check(m.count(300*S+400,512*S,-1)==0,"asked with ACC off or within 12 s of on");check(!m.locked&&v(0)==1726,"back");}
 static void screen(){on();engine(ALL);at(300*S,new Runnable(){public void run(){car.screen("com.mobis.intent.action.SCREEN_OFF");}});at(400*S,new Runnable(){public void run(){car.screen("com.mobis.intent.action.SCREEN_ON");}});run(500*S);
  check(m.count(300*S+100,400*S,-1)==0,"asked with the screen off");check(v(0)==1726,"back");}
 /** Turned off: the request in flight is the last, the listener goes; on again: from the list. */
 static void turn(){on();engine(ALL);at(300*S,new Runnable(){public void run(){ObdOnly.turn(false);}});at(302*S,new Runnable(){public void run(){check(m.listening()==0,"still listening");}});
  at(400*S,new Runnable(){public void run(){check(Float.isNaN(v(0))&&Float.isNaN(v(7)),"old values");ObdOnly.turn(true);}});run(500*S);
  check(m.count(300*S+100,400*S,-1)==0,"asked while off");check(v(0)==1726&&asks(0,0,500*S)==2,"on again");}
 /** Our trouble-code read has the channel to itself. */
 static void codes(){on();engine(ALL);at(300*S,new Runnable(){public void run(){ObdLive.diagBusy=true;}});at(330*S,new Runnable(){public void run(){ObdLive.diagBusy=false;}});run(400*S);check(m.count(300*S+100,330*S,-1)==0&&v(0)==1726,"beside a code read");}
 /** Another tester that keeps the engine to itself: rested, 01 00 alone every ten seconds, and back once it goes. */
 static void tester(){on();engine(ALL);for(long t=300*S;t<400*S;t+=250)at(t,new Runnable(){public void run(){m.heard(0x27,new byte[]{0x41,0x43,0,0x20});}});at(300*S,new Runnable(){public void run(){m.mute=true;}});at(400*S,new Runnable(){public void run(){m.mute=false;}});run(450*S);
  check(m.count(310*S,400*S,-1)<=20,m.count(310*S,400*S,-1)+" requests beside it");check(v(0)==1726,"back");}
}
""",
}


def build(folder, sources, extra=()):
    """javac of generated sources plus the real files; the folder of classes."""
    java, javac = java_tools()
    files = [str(x) for x in extra]
    for name, text in sources.items():
        path = Path(folder, "gen", name)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")
        files.append(str(path))
    done = subprocess.run([javac, "-encoding", "UTF-8", "-nowarn", "-proc:none", "-implicit:class", "-d", str(Path(folder, "c")),
                           "-sourcepath", os.pathsep.join((str(ROOT / "shared/src"), str(ROOT / "i30pd_port/app/preview"))), *files], capture_output=True, text=True, encoding="utf-8", errors="replace")
    if done.returncode:
        raise AssertionError(done.stdout + done.stderr)
    return java, str(Path(folder, "c"))


def on_made_up_clock(path):
    """The real source, its clock and sleeps the made-up ones."""
    text = path.read_text(encoding="utf-8")
    for real, made_up in (("System.currentTimeMillis()", "sim.Clock.now()"), ("Thread.sleep(", "sim.Clock.sleep("), ("lock.wait(", "sim.Clock.await(lock,")):
        text = text.replace(real, made_up)
    return text


class ObdStartTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tmp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(cls.tmp.cleanup)
        real = {"com/veloster/vehicle/" + n + ".java": on_made_up_clock(VEHICLE / (n + ".java")) for n in ("ObdLive", "ObdSchedule", "DtcReader")}
        cls.java, cls.classes = build(cls.tmp.name, {**SIM, **real}, [])

    def start(self, name):
        ran = subprocess.run([self.java, "-XX:TieredStopAtLevel=1", "-cp", self.classes, "com.veloster.vehicle.Start", name],
                             capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=60)
        self.assertEqual(ran.returncode, 0, ran.stdout + ran.stderr)
        self.assertIn("PASS " + name, ran.stdout)


class ObdOnlyTests(unittest.TestCase):
    """OBD로 읽기: what it sends, and when it stops."""
    @classmethod
    def setUpClass(cls):
        cls.tmp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(cls.tmp.cleanup)
        real = {"com/veloster/vehicle/" + n + ".java": on_made_up_clock(VEHICLE / (n + ".java")) for n in ("ObdLive", "ObdSchedule", "DtcReader")}
        sim = {k: v for k, v in SIM.items() if not k.endswith("Start.java")}
        cls.java, cls.classes = build(cls.tmp.name, {**sim, **ONLY, **real}, [])

    def one(self, name):
        ran = subprocess.run([self.java, "-XX:TieredStopAtLevel=1", "-cp", self.classes, "com.veloster.vehicle.Only", name],
                             capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=60)
        self.assertEqual(ran.returncode, 0, ran.stdout + ran.stderr[-4000:])
        self.assertIn("PASS " + name, ran.stdout)


for _name in re.findall(r"^ static void (\w+)\(\)\{(?:on\(\);|engine\()", ONLY["com/veloster/vehicle/Only.java"], re.M):
    setattr(ObdOnlyTests, "test_" + _name, lambda self, name=_name: self.one(name))


class EarlyHscanTests(unittest.TestCase):
    def test_hscan_ahead_of_the_rest(self):
        with tempfile.TemporaryDirectory() as tmp:
            java, classes = build(tmp, EARLY, [DASH / (n + ".java") for n in ("VehicleDataClient", "HscanDataClient", "HscanFrameDecoder")]
                                  + sorted((ROOT / "compile-stubs/src/com/hkmc").rglob("*.java")))
            ran = subprocess.run([java, "-cp", classes, "com.veloster.dashboard.Early"], capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=60)
            self.assertEqual(ran.returncode, 0, ran.stdout + ran.stderr)
            self.assertIn("PASS early", ran.stdout)


class WaysOutTests(unittest.TestCase):
    def test_every_request_passes_the_gate(self):
        """Requests to the micom go out in two places, and both look at the 12 s gate right before (docs/ENGINE_UI_RULES.md 2-2)."""
        sources = [p for d in ("shared/src", "apps") for p in (ROOT / d).rglob("*.java")]
        texts = {p.name: p.read_text(encoding="utf-8") for p in sources if "hscanmicomservice" in p.read_text(encoding="utf-8")}
        self.assertEqual(sorted(texts), ["DtcReader.java", "ObdLive.java"])
        self.assertEqual([t.count("transact(3") for t in texts.values()], [1, 1])
        live, dtc = texts["ObdLive.java"], texts["DtcReader.java"]
        self.assertEqual(live.count("send(svc,"), 1)
        self.assertRegex(live, r"private byte\[\] askRaw\([^)]*\)\{\s+if\(held\(\)\)return null;")
        self.assertRegex(dtc, r"private byte\[\] ask\([^)]*\) throws Exception \{\s+while\(ObdLive\.held\(\)\)")

    def test_no_wall_clock(self):
        """The request schedule and its waits run on a clock nobody sets, and so does whoever compares a time with theirs."""
        for name in ("ObdLive", "ObdSchedule", "DtcReader"):
            self.assertNotIn("currentTimeMillis", (VEHICLE / (name + ".java")).read_text(encoding="utf-8"), name)
        for path in [p for d in ("shared/src", "apps") for p in (ROOT / d).rglob("*.java")]:
            for line in path.read_text(encoding="utf-8").splitlines():
                if re.search(r"otherTester|deadAt|gearsUntil|ObdLive\.listening", line):
                    self.assertNotIn("currentTimeMillis", line, path.name)

    def test_acc_is_heard_from_boot(self):
        """The stock ACC status is watched from the boot receiver (after its slot), not only once the car data starts at 90 s."""
        body = (DASH / "BootReceiver.java").read_text(encoding="utf-8")
        body = body[body.index("public void onReceive"):body.index("static void reportWayBack")]
        post, watch = body.index(".post("), body.index("ObdLive.watch(app)")
        self.assertLess(post, watch)
        self.assertLess(watch, body.index("FloatService.startIfOn(app)"))


for _name in re.findall(r"^ static void (\w+)\(\)(?: throws Exception )?\{boot\(", SIM["com/veloster/vehicle/Start.java"], re.M):
    setattr(ObdStartTests, "test_" + _name, lambda self, name=_name: self.start(name))


if __name__ == "__main__":
    unittest.main()
