"""카세트's album over Bluetooth: MediaControl reads it from a double of the stock AVRCP service (transaction 29: 2 title, 3 album), and
MediaReceiver asks once a song, off the main thread, only while 카세트 is in view, and drops what comes back for a song skipped since.
Nothing sounds.
"""
from pathlib import Path
import os
import subprocess
import tempfile
import unittest

from test_quick_entry_runtime import java_tools

ROOT = Path(__file__).resolve().parents[1]
STUBS = {
    'android/content/Context.java': '''package android.content; public class Context {public static java.util.Set<String> actions=new java.util.HashSet<String>();
 public static android.os.IBinder service=new android.os.IBinder();public static int flags=-1,bound,unbound;
 public Context getApplicationContext(){return this;}public ContentResolver getContentResolver(){return null;}
 public Intent registerReceiver(BroadcastReceiver r,IntentFilter f){return null;}public void unregisterReceiver(BroadcastReceiver r){}public void sendBroadcast(Intent i){}
 public boolean bindService(Intent i,ServiceConnection c,int f){if(!i.cls.endsWith("AvrcpControllerService"))throw new AssertionError(i.cls);if(Thread.currentThread().getName().equals("main"))throw new AssertionError("on the main thread");
  flags=f;if(service==null)return false;bound++;c.onServiceConnected(null,service);return true;}
 public void unbindService(ServiceConnection c){unbound++;}}''',
    'android/content/Intent.java': '''package android.content; public class Intent {String action,cls;java.util.Map<String,Object> m=new java.util.HashMap<String,Object>();
 public Intent(String a){action=a;}public Intent setClassName(String p,String c){cls=c;return this;}public Intent setPackage(String p){return this;}public String getAction(){return action;}
 public Intent putExtra(String k,Object v){m.put(k,v);return this;}public Intent putExtra(String k,int v){m.put(k,v);return this;}public boolean hasExtra(String k){return m.containsKey(k);}
 public String getStringExtra(String k){return (String)m.get(k);}public long getLongExtra(String k,long d){return m.containsKey(k)?(Long)m.get(k):d;}public int getIntExtra(String k,int d){return m.containsKey(k)?(Integer)m.get(k):d;}
 public boolean getBooleanExtra(String k,boolean d){return m.containsKey(k)?(Boolean)m.get(k):d;}public byte[] getByteArrayExtra(String k){return (byte[])m.get(k);}public android.os.Bundle getExtras(){return null;}}''',
    # the radio's saved stations: not asked here
    'android/os/Bundle.java': 'package android.os; public class Bundle {public Object get(String k){return null;}}',
    'android/net/Uri.java': 'package android.net; public class Uri {public static Uri parse(String s){return null;}}',
    'android/database/Cursor.java': 'package android.database; public interface Cursor {int getCount();boolean moveToNext();int getInt(int i);String getString(int i);void close();}',
    'android/content/ContentResolver.java': 'package android.content; public class ContentResolver {public android.database.Cursor query(android.net.Uri u,String[] p,String w,String[] a,String o){return null;}}',
    'android/provider/Settings.java': 'package android.provider; public class Settings {public static class System {public static int getInt(android.content.ContentResolver r,String k,int d){return d;}}}',
    'android/content/IntentFilter.java': 'package android.content; public class IntentFilter {public IntentFilter(){}public IntentFilter(String a){}public void addAction(String a){Context.actions.add(a);}}',
    'android/content/BroadcastReceiver.java': 'package android.content; public abstract class BroadcastReceiver {public abstract void onReceive(Context c,Intent i);}',
    'android/content/ComponentName.java': 'package android.content; public class ComponentName {}',
    'android/content/ServiceConnection.java': 'package android.content; public interface ServiceConnection {void onServiceConnected(ComponentName n,android.os.IBinder b);void onServiceDisconnected(ComponentName n);}',
    'android/os/IBinder.java': '''package android.os; public class IBinder {
 public static String title="Second",album="Sea",api="com.broadcom.bt.avrcp.IBluetoothAvrcpController";public static boolean known=true,dies;public static String next;public static int calls;public static volatile java.util.concurrent.CountDownLatch gate;
 public String getInterfaceDescriptor(){return api;}
 public boolean transact(int code,Parcel q,Parcel r,int f){
  if(code!=29||!api.equals(q.token)||q.in.size()!=1)throw new AssertionError("only the getter: "+code);
  calls++;if(dies)throw new RuntimeException("dead");if(!known)return false;
  int k=q.in.get(0);if(k==3){java.util.concurrent.CountDownLatch g=gate;if(g!=null)try{g.await();}catch(InterruptedException e){}}
  r.out=k==2?title:k==3?album:"wrong";if(k==3&&next!=null)title=next;return true;}}''',
    'android/os/Parcel.java': 'package android.os; public class Parcel {static int open;public String token,out;public java.util.List<Integer> in=new java.util.ArrayList<Integer>();public static Parcel obtain(){return new Parcel();}public void recycle(){}public void writeInterfaceToken(String t){token=t;}public void writeInt(int v){in.add(v);}public void writeString(String s){}public void readException(){}public int readInt(){return 0;}public String readString(){return out;}}',
    'android/os/Handler.java': 'package android.os; public class Handler {public Handler(Looper l){}public boolean post(Runnable r){return true;}public void removeCallbacks(Runnable r){}public boolean postDelayed(Runnable r,long ms){return true;}}',
    'android/os/Looper.java': 'package android.os; public class Looper {public static Looper getMainLooper(){return null;}}',
    'android/os/SystemClock.java': 'package android.os; public class SystemClock {public static long elapsedRealtime(){return System.nanoTime()/1000000;}}',
    'android/util/Log.java': 'package android.util; public class Log {public static int i(String t,String m){return 0;}public static int w(String t,String m){return 0;}public static int w(String t,String m,Throwable e){return 0;}public static int e(String t,String m,Throwable e){throw new AssertionError(m,e);}}',
    'com/hkmc/mode/ModeManager.java': 'package com.hkmc.mode; public class ModeManager {public static int mode=0x36;public ModeManager(android.content.Context c){}public int getCurrentMode(){return mode;}}',
    'com/hkmc/power/MicomPowerManager.java': 'package com.hkmc.power; public class MicomPowerManager {public static boolean off;public MicomPowerManager(android.content.Context c){}public boolean isAvDisabled(){return off;}}',
    'com/veloster/vehicle/BtAlbumProbe.java': '''package com.veloster.vehicle;
import android.content.*;import android.os.IBinder;
public class BtAlbumProbe {
 static MediaState s=new MediaState();static MediaReceiver r=new MediaReceiver(s);static Context c=new Context();
 static void check(boolean b,String w){if(!b)throw new AssertionError(w);}
 static void song(String t){r.onReceive(c,new Intent(MediaState.ACTIONS[1]).putExtra("filename",t).putExtra("artist","Band").putExtra("audio_current_time",(Object)Long.valueOf(0)));}
 static MediaState.Snapshot now(){return s.snapshot(android.os.SystemClock.elapsedRealtime());}
 static void until(int read)throws Exception{for(int i=0;i<3000&&now().tagRead!=read;i++)Thread.sleep(1);check(now().tagRead==read,MediaState.TAG[now().tagRead]+", not "+MediaState.TAG[read]);}
 static void mode(int m){r.onReceive(c,new Intent("com.hkmc.intent.action.MODE_CHANGED").putExtra("com.hkmc.mode.EXTRA_MODE_TYPE",m));}
 static void av(boolean on){com.hkmc.power.MicomPowerManager.off=!on;Intent i=new Intent(on?"com.hkmc.intent.action.AV_ENABLED":"com.hkmc.intent.action.AV_DISABLED");if(Context.actions.contains(i.getAction()))r.onReceive(c,i);}
 static void play(int source,String t){r.onReceive(c,new Intent(MediaState.ACTIONS[source]).putExtra("filename",t).putExtra("artist","Band"));}
 public static void main(String[] a){try{run();}catch(Throwable e){e.printStackTrace();System.exit(1);}}
 static void run()throws Exception{
  r.start(c);
  // not in view: nothing asked
  song("Second");Thread.sleep(50);check(IBinder.calls==0&&now().tagRead==MediaState.TAG_UNREAD,"카세트 away: not asked");
  // in view: the song on is read, once, whatever is sent after
  r.deckVisible(true);until(MediaState.TAG_READ);check(now().tag.equals("Sea"),"the album");check(now().album.isEmpty(),"not the album the screens and the phone show");
  check(IBinder.calls==3&&Context.flags==0,"three getters, no service started");for(int i=0;i<20;i++)song("Second");r.deckVisible(false);r.deckVisible(true);Thread.sleep(50);check(IBinder.calls==3,"once a song");
  // none, another song's, no answer, a dead service, none running, not this service: quiet
  IBinder.album=null;IBinder.title="Third";song("Third");until(MediaState.TAG_NONE);
  IBinder.album="Sky";song("Fourth");until(MediaState.TAG_OTHER);check(now().tag.isEmpty(),"another song's album: dropped");
  IBinder.title="Fifth";IBinder.next="Sixth";song("Fifth");until(MediaState.TAG_OTHER);IBinder.next=null;
  IBinder.known=false;song("Seventh");until(MediaState.TAG_FAILED);IBinder.known=true;
  IBinder.dies=true;song("Eighth");until(MediaState.TAG_FAILED);IBinder.dies=false;
  IBinder b=Context.service;Context.service=null;song("Ninth");until(MediaState.TAG_FAILED);Context.service=b;
  IBinder.api="other";int n=IBinder.calls;song("Tenth");until(MediaState.TAG_FAILED);check(IBinder.calls==n,"not asked of another service");IBinder.api="com.broadcom.bt.avrcp.IBluetoothAvrcpController";
  check(Context.bound==Context.unbound,"let go every time");
  // skipped on while it reads: the answer is dropped, the song between is not asked, the last one is
  IBinder.gate=new java.util.concurrent.CountDownLatch(1);IBinder.title="A";IBinder.album="Old";n=IBinder.calls;song("A");while(IBinder.calls<n+2)Thread.sleep(1);
  song("B");song("C");check(now().tagRead==MediaState.TAG_READING&&now().tag.isEmpty(),"C waits");java.util.concurrent.CountDownLatch g=IBinder.gate;IBinder.gate=null;
  s.tag(0,new String[]{"X","C"});IBinder.title="C";IBinder.album="New";g.countDown();until(MediaState.TAG_READ);check(now().tag.equals("New")&&IBinder.calls==n+6,"the last song's alone: "+(IBinder.calls-n));
  // the other sources: never
  n=IBinder.calls;for(int[] m:new int[][]{{0,0x31},{2,0x34},{3,0x73}}){com.hkmc.mode.ModeManager.mode=m[1];s.mode(m[1]);r.onReceive(c,new Intent(MediaState.ACTIONS[m[0]]).putExtra("filename","Second").putExtra("artist","Band"));}
  song("Late BT");Thread.sleep(50);check(IBinder.calls==n&&now().tagRead==MediaState.TAG_UNREAD,"BT alone");
  // the stock audio off, or the playing phone / iPod / USB gone (ModeManager.setAVOff): AV_DISABLED alone, no MODE_CHANGED (car logs 12-07, 12-19)
  int[] modes={0x31,0x36,0x34,0x73,0x74};
  for(int i=0;i<modes.length;i++){
   com.hkmc.mode.ModeManager.mode=modes[i];mode(modes[i]);play(i,"Left over");check(now().title.equals("Left over"),"playing "+i);
   if(i!=1&&i!=4){r.onReceive(c,new Intent(MediaState.ACTIONS[i]).putExtra("playstate",0));check(now().title.equals("Left over"),"a paused song stays "+i);}
   av(false);check(now().title.isEmpty()&&now().source.isEmpty(),"audio off: the song goes "+i+": "+now().title);
   check(new MediaLine().next(now(),false,1).endsWith(":0}"),"and on the phone");
   play(5,"My music");check(now().title.isEmpty(),"내 음악 answering the stock home is not playing "+i);
   av(true);play(i,"Back");check(now().title.equals("Back"),"audio on again, the same source "+i+": "+now().title);
   // off while nobody listened (the dashboard closed): getCurrentMode still names the last source
   r.stop();com.hkmc.power.MicomPowerManager.off=true;r.start(c);check(now().title.isEmpty(),"opened with the audio off "+i);av(true);
  }
  System.out.println("PASS");System.exit(0);
 }}''',
}


class BtAlbumTest(unittest.TestCase):
    def test_the_album_is_read_once_a_song_and_a_skipped_one_dropped(self):
        java, javac = java_tools()
        with tempfile.TemporaryDirectory() as tmp:
            tmp = Path(tmp)
            for name, text in STUBS.items():
                p = tmp / 'src' / name
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_text(text, encoding='utf-8')
            subprocess.run([str(javac), '-encoding', 'UTF-8', '-nowarn', '-proc:none', '-sourcepath',
                            os.pathsep.join((str(tmp / 'src'), str(ROOT / 'shared/src'), str(ROOT / 'i30pd_port/app/preview'))), '-d', str(tmp / 'out'),
                            str(tmp / 'src/com/hkmc/mode/ModeManager.java'), str(tmp / 'src/com/hkmc/power/MicomPowerManager.java'), str(tmp / 'src/com/veloster/vehicle/BtAlbumProbe.java')], check=True)
            out = subprocess.run([str(java), '-cp', str(tmp / 'out'), 'com.veloster.vehicle.BtAlbumProbe'], capture_output=True, text=True, encoding='utf-8', errors='replace', timeout=60)
            self.assertEqual(out.returncode, 0, out.stdout + out.stderr)


if __name__ == '__main__':
    unittest.main()
