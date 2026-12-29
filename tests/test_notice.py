# SPDX-License-Identifier: GPL-3.0-only
"""곡 바뀜 알림 off on the dashboard only: the stock setting (media_notification) is 0 while the dashboard shows and 1 again when it
leaves, is killed or the car restarts; a 0 of the driver's own is left alone. And while it is off, ▶▶ to Bluetooth goes to the BT
service (no band), else as the car's key. Doubles of the settings, the alarm and the stock service. Nothing sounds.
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


def run(test, stubs, main, sources, sourcepath=()):
    java, javac = java_tools()
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        for name, text in stubs.items():
            p = tmp / 'src' / name
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_text(text, encoding='utf-8')
        first = tmp / 'src' / (main.replace('.', '/') + '.java')
        extra = [tmp / 'src' / n for n in stubs if n.startswith('com/hkmc/')]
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


if __name__ == '__main__':
    unittest.main()
