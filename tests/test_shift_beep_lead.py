"""ShiftBeep's own-track sounds (shift beep, downshift, speed chime, drag lamps, coin, cassette keys, gear voice) start with silence, so
the output's opening does not eat the sound (the head unit's main output is mute for its first ~20 ms, tcc-pcm-ch1.c). The real
ShiftBeep plays into an AudioTrack double that keeps the PCM; nothing sounds.
"""
from pathlib import Path
import os
import subprocess
import tempfile
import unittest

from test_quick_entry_runtime import java_tools

ROOT = Path(__file__).resolve().parents[1]
STUBS = {
    'android/content/Context.java': 'package android.content; public class Context {public Context getApplicationContext(){return this;}public String getPackageName(){return "p";}public android.content.res.Resources getResources(){return new android.content.res.Resources();}}',
    'android/content/res/Resources.java': 'package android.content.res; public class Resources {static String[] N={"cassette_latch","cassette_up","cassette_tap"};static{java.util.List<String> l=new java.util.ArrayList<String>(java.util.Arrays.asList(N));for(String s:new String[]{"ko","en"})for(char c:"prndm12345678".toCharArray())l.add("gear_"+s+"_"+c);N=l.toArray(N);}public int getIdentifier(String n,String t,String p){return java.util.Arrays.asList(N).indexOf(n)+1;}public java.io.InputStream openRawResource(int id){try{return new java.io.FileInputStream(System.getProperty("raw")+"/"+N[id-1]+System.getProperty("ext"));}catch(java.io.IOException e){throw new RuntimeException(e);}}}',
    'android/util/Log.java': 'package android.util; public class Log {public static int w(String t,String m){throw new AssertionError(m);}public static int w(String t,String m,Throwable e){throw new AssertionError(m,e);}}',
    'android/media/AudioFormat.java': 'package android.media; public class AudioFormat {public static final int CHANNEL_OUT_MONO=4,ENCODING_PCM_16BIT=2;}',
    'android/media/AudioTrack.java': 'package android.media; public class AudioTrack {public static final int MODE_STATIC=0,STATE_INITIALIZED=1;public static volatile short[] last;public AudioTrack(int s,int r,int c,int e,int b,int m){if(r!=22050)throw new AssertionError("rate");}public int write(short[] p,int o,int n){last=p.clone();return n;}public int getState(){return 1;}public int setStereoVolume(float l,float r){return 0;}public void play(){Thread.currentThread().interrupt();}public void stop(){}public void release(){}}',
    # the engine sound off: every sound takes its own track. play() above interrupts the beep thread, so its sleep ends at once.
    'com/veloster/vehicle/EngineSound.java': 'package com.veloster.vehicle; class EngineSound {static int pathType=-1;static Object newRouter(android.content.Context c){return null;}static boolean micomStart(Object r,int t){return true;}static void endMicom(Object r,int t){}void mixBeep(short[] p,float g){}interface Own{boolean ring();}void mixBeep(short[] p,float g,Own o){}boolean mixTape(short[] p,float g){return false;}void cutTape(){}static class MicomListener{static MicomListener register(SoundYield y,int t){return new MicomListener();}void unregister(){}}}',
    'com/veloster/vehicle/EngineAudioRoute.java': 'package com.veloster.vehicle; class EngineAudioRoute {static final int PCM_STREAM=5;static EngineAudioRoute prepareCassette(android.content.Context c){return new EngineAudioRoute();}int type(){return 0x44;}boolean start(){return true;}void close(){}}',
    'android/os/SystemClock.java': 'package android.os; public class SystemClock {public static long uptimeMillis(){return 0;}}',
    'com/veloster/vehicle/LeadProbe.java': '''package com.veloster.vehicle;
import android.media.AudioTrack;
public class LeadProbe {
 static ShiftBeep b=new ShiftBeep(new android.content.Context());static int n;
 static boolean busy()throws Exception{java.lang.reflect.Field f=ShiftBeep.class.getDeclaredField("busy");f.setAccessible(true);return f.getBoolean(b);}   // a sound sent before the last one ended is refused
 static short[] played()throws Exception{for(int i=0;i<2000&&AudioTrack.last==null;i++)Thread.sleep(1);short[] p=AudioTrack.last;AudioTrack.last=null;for(int i=0;i<5000&&busy();i++)Thread.sleep(1);if(p==null)throw new AssertionError("not played");return p;}
 /** 60 ms of zeros (at least the 30 asked for), then `original` byte for byte; null: the sound itself starts within 3 ms. */
 static void check(String what,short[] p,short[] original){n++;
  int lead=0;while(lead<p.length&&p[lead]==0)lead++;
  if(lead<22050*30/1000)throw new AssertionError(what+": only "+lead+" silent samples");
  if(original==null){if(lead<1323||lead>1323+66)throw new AssertionError(what+": sound at "+lead);return;}
  if(p.length!=1323+original.length)throw new AssertionError(what+": length");
  for(int i=0;i<original.length;i++)if(p[1323+i]!=original[i])throw new AssertionError(what+": sample "+i);}
 public static void main(String[] a)throws Exception{
  java.lang.reflect.Method m=ShiftBeep.class.getDeclaredMethod("build",double[][].class,int.class,int.class);m.setAccessible(true);
  for(int s=0;s<ShiftBeep.SOUNDS.length;s++){b.play(null,s,1);check("beep "+s,played(),(short[])m.invoke(null,ShiftBeep.SOUNDS[s],22050,0));}
  b.play(null,0,3);check("beep at 300 %",played(),null);
  java.lang.reflect.Field f=ShiftBeep.class.getDeclaredField("DRAG_NOTES");f.setAccessible(true);double[][][] d=(double[][][])f.get(null);
  for(int c=1;c<=d.length;c++){b.playDrag(null,c,1);check("drag "+c,played(),(short[])m.invoke(null,d[c-1],22050,0));}
  for(int s=0;s<Chimes.SOUNDS.length;s++){b.playChime(null,s,1);check("chime "+s,played(),null);}
  for(int won:new int[]{10,100,500}){b.playCoin(null,won,1);check("coin "+won,played(),null);}
  ShiftBeep.loadCassette(new android.content.Context());String[] raw={"cassette_latch","cassette_up","cassette_tap"};
  for(int k=1;k<=3;k++){b.playCassette(null,k,1);byte[] r=java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(System.getProperty("raw"),raw[k-1]+System.getProperty("ext")));
   short[] o=new short[r.length/2];java.nio.ByteBuffer.wrap(r).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(o);check("cassette "+k,played(),o);}
  if(b.playGear(null,0,3,1)!=0)throw new AssertionError("끔");
  for(int k=0;k<26;k++){int ms=b.playGear(null,1+k/13,k%13,1);byte[] r=java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(System.getProperty("raw"),"gear_"+(k<13?"ko_":"en_")+"prndm12345678".charAt(k%13)+System.getProperty("ext")));
   short[] o=new short[r.length/2];java.nio.ByteBuffer.wrap(r).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(o);if(ms!=(1323+o.length)*1000/22050)throw new AssertionError("gear "+k+": "+ms+" ms");check("gear "+k,played(),o);}
  System.out.println("PASS "+n+" sounds");
 }}''',
}


class ShiftBeepLeadTest(unittest.TestCase):
    def test_every_own_track_sound_starts_with_silence(self):
        java, javac = java_tools()
        raw = next(ROOT.glob('apps/dashboard/res/raw/cassette_latch.*'))
        with tempfile.TemporaryDirectory() as tmp:
            tmp = Path(tmp)
            for name, text in STUBS.items():
                p = tmp / 'src' / name
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_text(text, encoding='utf-8')
            subprocess.run([str(javac), '-encoding', 'UTF-8', '-nowarn', '-proc:none', '-sourcepath',
                            os.pathsep.join((str(tmp / 'src'), str(ROOT / 'shared/src'), str(ROOT / 'i30pd_port/app/preview'))), '-d', str(tmp / 'out'),
                            str(tmp / 'src/com/veloster/vehicle/LeadProbe.java')], check=True)
            out = subprocess.run([str(java), '-Draw=' + str(raw.parent), '-Dext=' + raw.suffix, '-cp', str(tmp / 'out'),
                                  'com.veloster.vehicle.LeadProbe'], capture_output=True, text=True)
            self.assertEqual(out.returncode, 0, out.stdout + out.stderr)
            self.assertIn('PASS 73 sounds', out.stdout)


if __name__ == '__main__':
    unittest.main()
