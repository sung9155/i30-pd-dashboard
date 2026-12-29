# SPDX-License-Identifier: GPL-3.0-only
"""곡 바뀜 알림 off on the dashboard only: the stock setting (media_notification) is 0 while the dashboard shows and 1 again when it
leaves, is killed or the car restarts; a 0 of the driver's own is left alone. While it is off, ▶▶ to Bluetooth goes to the BT
service (no band), else as the car's key, and a new BT song's name goes to the car's cluster as the stock app would send it, once. Doubles of the settings, the alarm and the stock service. Nothing sounds.
"""
from pathlib import Path
import os
import subprocess
import tempfile
import unittest

from test_bt_album import STUBS as BT
from test_quick_entry_runtime import java_tools

ROOT = Path(__file__).resolve().parents[1]
SETTINGS = '''package android.provider; public class Settings {public static class System {public static Integer value=1;public static boolean refuse;public static int writes;
 public static int getInt(android.content.ContentResolver r,String k,int d){if(!k.equals("media_notification"))throw new AssertionError(k);return value==null?d:value;}
 public static boolean putInt(android.content.ContentResolver r,String k,int v){if(refuse)return false;writes++;value=v;return true;}}}'''

HUB = {
    'android/provider/Settings.java': SETTINGS,
    'android/content/ContentResolver.java': 'package android.content; public class ContentResolver {}',
    'android/content/Context.java': '''package android.content; public class Context {public static final int MODE_PRIVATE=0;public static final String ALARM_SERVICE="alarm";
 public static SharedPreferences prefs=new SharedPreferences();public static android.app.AlarmManager alarms=new android.app.AlarmManager();
 public ContentResolver getContentResolver(){return null;}public SharedPreferences getSharedPreferences(String n,int m){return prefs;}
 public Object getSystemService(String n){return alarms;}public void sendOrderedBroadcast(Intent i,String p,BroadcastReceiver r,Object h,int c,String d,Object e){}}''',
    'android/content/SharedPreferences.java': '''package android.content; public class SharedPreferences {public java.util.Map<String,Boolean> m=new java.util.HashMap<String,Boolean>();
 public boolean getBoolean(String k,boolean d){return m.containsKey(k)?m.get(k):d;}public boolean contains(String k){return m.containsKey(k);}public Editor edit(){return new Editor();}
 public class Editor {public Editor putBoolean(String k,boolean v){m.put(k,v);return this;}public boolean commit(){return true;}}}''',
    'android/content/Intent.java': 'package android.content; public class Intent {public String a;public Intent(String a){this.a=a;}public Intent setClass(Context c,Class<?> k){return this;}public Intent setClassName(String p,String c){return this;}public Intent addFlags(int f){return this;}}',
    'android/content/BroadcastReceiver.java': 'package android.content; public abstract class BroadcastReceiver {public abstract void onReceive(Context c,Intent i);public int getResultCode(){return 0;}}',
    'android/app/PendingIntent.java': 'package android.app; public class PendingIntent {public static PendingIntent getBroadcast(android.content.Context c,int r,android.content.Intent i,int f){return new PendingIntent();}}',
    'android/app/AlarmManager.java': 'package android.app; public class AlarmManager {public static final int ELAPSED_REALTIME=3;public long at;public void set(int t,long w,PendingIntent i){at=w;}public void cancel(PendingIntent i){at=0;}}',
    'android/os/SystemClock.java': 'package android.os; public class SystemClock {public static long elapsedRealtime(){return 1000;}}',
    'android/util/Log.java': 'package android.util; public class Log {public static int i(String t,String m){return 0;}public static int w(String t,String m){return 0;}public static int w(String t,String m,Throwable e){throw new AssertionError(m,e);}}',
    'com/veloster/i18n/UiText.java': 'package com.veloster.i18n; public class UiText {public static String t(String s){return s;}}',
    'com/veloster/vehicle/UsbDebugControl.java': 'package com.veloster.vehicle; public class UsbDebugControl {public static final String AT_BOOT_QUERY="q";public static boolean immediate(){return false;}public static String status(){return "";}public static boolean request(android.content.Context c,boolean o){return true;}}',
    'com/veloster/carplayhub/StarKey.java': 'package com.veloster.carplayhub; class StarKey {static String get(android.content.Context c){return "";}static boolean lent(android.content.Context c){return false;}static String status(android.content.Context c){return "";}static boolean set(android.content.Context c,boolean o){return true;}}',
    'com/veloster/carplayhub/BrightnessService.java': 'package com.veloster.carplayhub; class BrightnessService {static boolean changed(android.content.Context c){return false;}static boolean pending(android.content.Context c){return false;}static boolean enabled(android.content.Context c){return false;}static boolean off(android.content.Context c){return true;}}',
    'com/veloster/carplayhub/SelfRemove.java': 'package com.veloster.carplayhub; class SelfRemove {static final String DASHBOARD="d";}',
    'com/veloster/carplayhub/Probe.java': '''package com.veloster.carplayhub;
import android.content.Context;import android.provider.Settings;
public class Probe {
 static Context c=new Context();static StockChanges.Notice n=StockChanges.NOTICE;
 static void check(boolean b,String w){if(!b)throw new AssertionError(w+": "+Settings.System.value+" "+Context.prefs.m);}
 static void is(Integer v,String w){check(v==null?Settings.System.value==null:v.equals(Settings.System.value),w);}
 static void fresh(Integer v){Settings.System.value=v;Settings.System.refuse=false;Context.prefs.m.clear();Context.alarms.at=0;}
 public static void main(String[] a){
  // the switch off: never written
  fresh(1);n.dashboard(c,true);n.dashboard(c,false);is(1,"off");check(n.canOff(c)&&n.state(c).equals("켬")&&!n.changed(c)&&Settings.System.writes==0,"offered, nothing written");
  // on: 0 only while the dashboard shows, written once however often it asks
  check(n.off(c)&&n.changed(c)&&!n.canOff(c),"on");is(1,"My Apps in front: still the stock value");
  n.dashboard(c,true);n.dashboard(c,true);is(0,"shown");check(Settings.System.writes==1&&Context.alarms.at==76000,"one write, the alarm set");
  n.dashboard(c,false);is(1,"left");check(Context.alarms.at==0&&n.changed(c),"alarm gone, still switched on");
  // killed while showing: the alarm (or the boot) gives it back, and the next show takes it again
  n.dashboard(c,true);n.dashboard(c,false);is(1,"given back without the dashboard");n.dashboard(c,true);is(0,"taken again");
  // killed between the mark and the write
  Settings.System.value=1;n.dashboard(c,false);is(1,"mark alone");n.dashboard(c,true);is(0,"and on");
  // 되돌리기 while lent
  check(n.restore(c)&&!n.changed(c),"restored");is(1,"restored");n.dashboard(c,true);is(1,"stays");
  // off in the stock settings, or no value: left alone, and says so
  for(Integer v:new Integer[]{0,null}){fresh(v);check(!n.canOff(c)&&!n.off(c)&&n.state(c).startsWith("이미 꺼짐"),"already off");n.dashboard(c,true);n.dashboard(c,false);is(v,"not ours");}
  fresh(1);n.off(c);Settings.System.value=0;n.dashboard(c,true);n.dashboard(c,false);is(0,"the driver's own 0 with the switch on");check(n.restore(c),"nothing to give back");is(0,"still");
  // 내 앱 1.74 to 1.80 switched it off for good: now on the dashboard only
  fresh(0);Context.prefs.m.put("notice_off",true);n.dashboard(c,false);is(1,"old version's 0 given back");n.dashboard(c,true);is(0,"shown");
  // refused writes: nothing marked when not taken, tried again when not given back
  fresh(1);n.off(c);Settings.System.refuse=true;n.dashboard(c,true);is(1,"refused");check(Context.alarms.at==0,"no alarm");
  Settings.System.refuse=false;n.dashboard(c,true);Settings.System.refuse=true;n.dashboard(c,false);is(0,"refused back");check(!n.restore(c),"says so");Settings.System.refuse=false;n.dashboard(c,false);is(1,"next word");
  System.out.println("PASS");
 }}''',
}

KEYS = dict(BT)
KEYS.pop('com/veloster/vehicle/BtAlbumProbe.java')
KEYS.update({
    'android/provider/Settings.java': SETTINGS,
    'android/os/IBinder.java': '''package android.os; public class IBinder {public static java.util.List<String> sent=new java.util.ArrayList<String>();
 public String getInterfaceDescriptor(){return "com.broadcom.bt.avrcp.IBluetoothAvrcpController";}
 public boolean transact(int code,Parcel q,Parcel r,int f){sent.add(code+""+q.in);return true;}}''',
    'com/hkmc/mode/ModeManager.java': '''package com.hkmc.mode; public class ModeManager {public static int mode=0x36;public static boolean call;public static java.util.List<String> keys=new java.util.ArrayList<String>();
 public ModeManager(android.content.Context c){}public int getCurrentMode(){return mode;}public boolean isCallingStatus(){return call;}
 public void handleKeyForService(int a,int k,int x,int y,int z,boolean b){keys.add(a+":"+k);}}''',
    'com/hkmc/media/MicomAudioManager.java': 'package com.hkmc.media; public class MicomAudioManager {public static boolean mute;public MicomAudioManager(android.content.Context c){}public boolean getUserMuteState(){return mute;}}',
    'com/veloster/vehicle/KeyProbe.java': '''package com.veloster.vehicle;
import android.content.Context;import android.os.IBinder;import android.provider.Settings;import com.hkmc.mode.ModeManager;
public class KeyProbe {
 static void step(boolean next,int mode,String service,String keys)throws Exception{IBinder.sent.clear();ModeManager.keys.clear();ModeManager.mode=mode;
  if(!MediaControl.step(new Context(),next,mode)||!IBinder.sent.toString().equals(service)||!ModeManager.keys.toString().equals(keys))throw new AssertionError(IBinder.sent+" "+ModeManager.keys+", not "+service+" "+keys);}
 public static void main(String[] a)throws Exception{Thread t=new Thread(new Runnable(){public void run(){try{go();System.out.println("PASS");System.exit(0);}catch(Throwable e){e.printStackTrace();System.exit(1);}}},"keys");t.start();}
 static void go()throws Exception{
  String key="[0:222, 1:222]";
  step(true,0x36,"[]",key);                                               // the stock value: the car's key, as before
  Settings.System.value=null;step(true,0x36,"[]",key);                    // no such setting: as before
  Settings.System.value=0;step(true,0x36,"[27[7, 0]]","[]");step(false,0x36,"[27[8, 0]]","[]");   // off: the BT service, once
  step(true,0x73,"[]",key);step(true,0x31,"[]",key);                      // other sources: the key
  ModeManager.call=true;step(true,0x36,"[]",key);ModeManager.call=false;  // in a call, or muted: the key
  com.hkmc.media.MicomAudioManager.mute=true;step(true,0x36,"[]",key);com.hkmc.media.MicomAudioManager.mute=false;
  Context.service=null;step(true,0x36,"[]",key);                          // the service not running: the key
 }}''',
})

# the BT song's name to the cluster: MediaReceiver's timing on a hand-run Handler, the call itself on doubles of the stock services
SONG = dict(KEYS)
SONG.pop('com/veloster/vehicle/KeyProbe.java')
SONG.update({
    'android/util/Log.java': 'package android.util; public class Log {public static int i(String t,String m){return 0;}public static int w(String t,String m){if(!m.contains("dead"))throw new AssertionError(m);return 0;}public static int e(String t,String m,Throwable e){throw new AssertionError(m,e);}}',
    'android/os/Handler.java': '''package android.os; public class Handler {public static java.util.List<Runnable> jobs=new java.util.ArrayList<Runnable>();public static java.util.List<Long> after=new java.util.ArrayList<Long>();
 public Handler(Looper l){}public synchronized void removeCallbacks(Runnable r){int i=jobs.indexOf(r);if(i>=0){jobs.remove(i);after.remove(i);}}public boolean post(Runnable r){return postDelayed(r,0);}
 public synchronized boolean postDelayed(Runnable r,long ms){jobs.add(r);after.add(ms);return true;}}''',
    'android/os/Parcel.java': '''package android.os; public class Parcel {public static boolean band;public String token;public java.util.List<Object> in=new java.util.ArrayList<Object>();public static Parcel obtain(){return new Parcel();}public void recycle(){}
 public void writeInterfaceToken(String t){token=t;}public void writeInt(int v){in.add(v);}public void writeString(String s){in.add(s);}public void readException(){}public int readInt(){return band?1:0;}public String readString(){return "";}}''',
    'android/os/IBinder.java': '''package android.os; public class IBinder {public static java.util.List<String> sent=java.util.Collections.synchronizedList(new java.util.ArrayList<String>());public static boolean dies;public static int tries;
 public String getInterfaceDescriptor(){return "";}
 public boolean transact(int code,Parcel q,Parcel r,int f){
  if(q.token.equals("com.mobis.auto.server.IOsdService")){if(code!=4||!q.in.isEmpty())throw new AssertionError("only asked whether a band is up: "+code);return true;}
  if(!q.token.equals("com.hkmc.cluster.IClusterService")||code!=3)throw new AssertionError("nothing but updateClusterInfo: "+q.token+" "+code);
  tries++;if(dies)throw new RuntimeException("dead");sent.add(q.in.toString());return true;}}''',
    'android/os/ServiceManager.java': 'package android.os; public class ServiceManager {public static IBinder getService(String n){if(!n.equals("com.hkmc.micom.cluster")&&!n.equals("com.mobis.auto.server.OsdService"))throw new AssertionError(n);return new IBinder();}}',
    'com/veloster/vehicle/SongProbe.java': '''package com.veloster.vehicle;
import android.content.*;import android.os.*;import android.provider.Settings;import com.hkmc.mode.ModeManager;
public class SongProbe {
 static MediaReceiver r=new MediaReceiver(new MediaState());static Context c=new Context();
 static void song(String t){r.onReceive(c,new Intent(MediaState.ACTIONS[1]).putExtra("filename",t).putExtra("artist","Band"));}
 static void mode(int m){ModeManager.mode=m;r.onReceive(c,new Intent("com.hkmc.intent.action.MODE_CHANGED").putExtra("com.hkmc.mode.EXTRA_MODE_TYPE",m));}
 static long wait;
 /** One round of the handler: every job now waiting, then what the worker thread posts back. */
 static void turn()throws Exception{java.util.List<Runnable> now=new java.util.ArrayList<Runnable>(Handler.jobs);wait=Handler.after.isEmpty()?0:Handler.after.get(0);Handler.jobs.clear();Handler.after.clear();for(Runnable j:now)j.run();MediaReceiver.idle();
  if(!Handler.after.isEmpty()&&Handler.after.get(0)==0){Runnable back=Handler.jobs.remove(0);Handler.after.remove(0);back.run();}}
 static void sent(String want,String why){String s=IBinder.sent.toString();IBinder.sent.clear();if(!s.equals(want))throw new AssertionError(why+": "+s+", not "+want);}
 static String name(String t){return "[[54, 0, 0, "+t+", 1]]";}
 static void guide(boolean on){Tbt.set(new Tbt.State(on,on,"TURN","",90,300,5,10,"",""),SystemClock.elapsedRealtime());}
 public static void main(String[] a){try{go();System.out.println("PASS");System.exit(0);}catch(Throwable e){e.printStackTrace();System.exit(1);}}
 static void go()throws Exception{
  Settings.System.value=0;r.start(c);r.front(true);turn();
  song("One");turn();sent("[]","the song on when we came up: the stock app sent it");
  song("Two");song("Two");if(!Handler.after.toString().equals("[700]"))throw new AssertionError(Handler.after+"");turn();sent(name("Two"),"once");song("Two");turn();sent("[]","the same song again");
  song("Three");song("Four");turn();sent(name("Four"),"skipped through: the last one only");
  StringBuilder l=new StringBuilder();while(l.length()<100)l.append('x');song(l.toString());turn();sent(name(l.substring(0,64)),"64 letters, as the stock service");
  song("");song("  ");turn();sent("[]","no name");
  Settings.System.value=1;song("On");turn();sent("[]","the setting on: the stock app sends");
  Settings.System.value=null;song("None");turn();sent("[]","no such setting");Settings.System.value=0;
  Parcel.band=true;song("Wheel");turn();turn();sent("[]","a stock band up (the wheel key): the stock app sent it");Parcel.band=false;
  // a call, guidance: held, the last song sent once after it
  ModeManager.call=true;song("Call 1");turn();song("Call 2");turn();sent("[]","in a call");turn();sent("[]","still");if(wait!=3000)throw new AssertionError("looked at again: "+wait);
  ModeManager.call=false;turn();sent(name("Call 2"),"after the call");turn();sent("[]","once");
  guide(true);song("Guided");turn();turn();sent("[]","while guided");guide(false);turn();sent(name("Guided"),"after it");
  // another source, or it changes while held
  mode(0x31);song("USB on");turn();sent("[]","another source");mode(0x36);song("Back");turn();sent("[]","just changed: the stock app sends");song("Next");turn();sent(name("Next"),"and on");
  ModeManager.call=true;song("Held");turn();mode(0x74);ModeManager.call=false;turn();turn();sent("[]","held, then another source");mode(0x36);song("Again");
  // the dashboard away: seen, not sent; and nothing left waiting
  r.front(false);song("Away");turn();sent("[]","away");r.front(true);song("Away");turn();sent("[]","sent by the stock app meanwhile");song("Here");r.front(false);turn();sent("[]","left before it went");r.front(true);
  // a dead service: one try
  IBinder.dies=true;IBinder.tries=0;song("Dead");turn();turn();turn();if(IBinder.tries!=1||!Handler.jobs.isEmpty())throw new AssertionError("tried "+IBinder.tries);IBinder.dies=false;
  song("Last");r.stop();turn();sent("[]","stopped");
 }}''',
})


def run(test, stubs, main, sources, sourcepath=()):
    java, javac = java_tools()
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        for name, text in stubs.items():
            p = tmp / 'src' / name
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_text(text, encoding='utf-8')
        first = tmp / 'src' / (main.replace('.', '/') + '.java')
        extra = [tmp / 'src' / n for n in stubs if n.startswith('com/hkmc/') or n.endswith('/ServiceManager.java')]   # asked for by name only
        subprocess.run([str(javac), '-encoding', 'UTF-8', '-nowarn', '-proc:none', '-sourcepath',
                        os.pathsep.join(map(str, (tmp / 'src',) + tuple(sourcepath))), '-d', str(tmp / 'out'),
                        *map(str, [first] + extra + list(sources))], check=True)
        out = subprocess.run([str(java), '-cp', str(tmp / 'out'), main], capture_output=True, text=True, encoding='utf-8', errors='replace', timeout=60)
        test.assertEqual(out.returncode, 0, out.stdout + out.stderr)


class NoticeTest(unittest.TestCase):
    def test_off_on_the_dashboard_only_and_always_given_back(self):
        hub = ROOT / 'apps/hub/src/com/veloster/carplayhub'
        run(self, HUB, 'com.veloster.carplayhub.Probe', [hub / 'StockChanges.java', hub / 'QuickEntryPolicy.java'])

    def test_next_song_without_the_band(self):
        run(self, KEYS, 'com.veloster.vehicle.KeyProbe', [], (ROOT / 'shared/src', ROOT / 'i30pd_port/app/preview'))

    def test_the_song_name_still_reaches_the_cluster(self):
        run(self, SONG, 'com.veloster.vehicle.SongProbe', [], (ROOT / 'shared/src', ROOT / 'i30pd_port/app/preview'))


if __name__ == '__main__':
    unittest.main()
