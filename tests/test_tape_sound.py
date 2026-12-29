"""카세트's tape sound (owner 12-26) on its own path: an alert takes the path from it at once and the path stays open for it, it never
takes one from an alert, the head unit's voices keep it silent and stop it, it plays only while the screen shows, and never where
those voices cannot be heard of. The real TapeSound, ShiftBeep and SoundYield over an AudioTrack double: nothing sounds.
"""
from pathlib import Path
import subprocess
import tempfile
import unittest

from test_engine_mix import STUBS
from test_quick_entry_runtime import java_tools

ROOT = Path(__file__).resolve().parents[1]
V = 'com/veloster/vehicle/'
EXTRA = {
    'android/content/res/Resources.java': 'package android.content.res; public class Resources {static final String[] N={"cassette_latch","cassette_up","cassette_tap","tape_out","tape_in"};public int getIdentifier(String n,String t,String p){return java.util.Arrays.asList(N).indexOf(n)+1;}public java.io.InputStream openRawResource(int id){try{return new java.io.FileInputStream(new java.io.File(System.getProperty("raw"),N[id-1]+".pcm"));}catch(java.io.IOException e){throw new RuntimeException(e);}}}',
    V + 'CassetteCluster.java': 'package com.veloster.vehicle; class CassetteCluster {static volatile int tapeCue;static volatile boolean tapeSound=true;}',
    V + 'TapeProbe.java': '''package com.veloster.vehicle;
import android.media.AudioTrack;
import android.os.*;
import com.hkmc.media.MicomAudioManager;
public class TapeProbe {
 static final android.content.Context C=new android.content.Context();static ShiftBeep b=new ShiftBeep(C);static TapeSound s=new TapeSound();
 static void check(boolean ok,String m){if(!ok)throw new AssertionError(m);}
 static int n(){return AudioTrack.tracks.size();}static AudioTrack last(){return AudioTrack.tracks.get(n()-1);}
 static void tick(int cue){CassetteCluster.tapeCue=cue;s.tick(true,C,null,b,.7f);}
 static void wait(int tracks)throws Exception{for(int i=0;i<400&&n()<tracks;i++)Thread.sleep(5);check(n()==tracks,tracks+" tracks, not "+n());for(int i=0;i<200&&!last().playing;i++)Thread.sleep(5);}
 static void quiet()throws Exception{for(int i=0;i<600&&MicomAudioManager.ends.size()<MicomAudioManager.starts.size();i++)Thread.sleep(5);Thread.sleep(20);SystemClock.now+=2000;}
 static void listening(boolean on)throws Exception{for(int i=0;i<400&&(ServiceManager.listener!=null)!=on;i++){s.tick(on,C,null,b,.7f);Thread.sleep(5);}Thread.sleep(30);check((ServiceManager.listener!=null)==on,"the voices listened for: "+on);}
 public static void main(String[] a)throws Exception{
  // not where the voices cannot be heard of
  ServiceManager.available=false;for(int i=0;i<20;i++){tick(1);Thread.sleep(10);}check(n()==0,"no listener: silent");s.tick(false,C,null,b,.7f);ServiceManager.available=true;
  // the switch off, then on
  CassetteCluster.tapeSound=false;for(int i=0;i<10;i++){tick(1);Thread.sleep(5);}check(n()==0&&ServiceManager.listener==null,"off: silent, nobody listens");CassetteCluster.tapeSound=true;
  listening(true);long t0=System.nanoTime();tick(1);wait(1);check(CassetteCluster.tapeCue==0,"taken once");
  check(last().requested==2*(1323+22050*1025/1000),"꺼냄, after its 60 ms: "+last().requested);
  tick(0);Thread.sleep(50);check(!last().stopped,"our own opening of the path is no voice");
  // an alert: at once, on the same opening
  int st=MicomAudioManager.starts.size();check(b.play(null,0,1),"a shift beep takes the path");wait(2);long ms=(System.nanoTime()-t0)/1000000;check(ms<900&&AudioTrack.tracks.get(0).stopped,"the tape sound stopped, after "+ms+" ms of its 1,165");
  check(MicomAudioManager.starts.size()==st&&MicomAudioManager.ends.isEmpty(),"the path stays open between them");
  check(!b.play(null,0,1),"a second alert waits its turn as before");tick(2);Thread.sleep(60);check(n()==2,"a tape sound never takes it from an alert");
  quiet();check(MicomAudioManager.ends.size()==1,"closed once: "+MicomAudioManager.ends);
  // 과속 차임 and the DPF ring the same way
  for(int k:new int[]{0,DPF}){int was=n();tick(2);wait(was+1);check(b.playChime(null,k,1),"chime "+k);wait(was+2);check(AudioTrack.tracks.get(was).stopped&&!last().stopped,"chime "+k+" plays, the tape does not");quiet();}
  // 넣음 follows 꺼냄 even when that still sounds (the first deck is quicker)
  int was=n();tick(3);wait(was+1);tick(4);wait(was+2);check(AudioTrack.tracks.get(was).stopped,"the next tape sound takes over");quiet();
  // guidance speaks: stopped, silent, and half a second after
  was=n();tick(1);wait(was+1);ServiceManager.event(0xf,3);tick(0);for(int i=0;i<100&&!last().stopped;i++)Thread.sleep(5);check(last().stopped,"a voice stops it");quiet();
  tick(1);Thread.sleep(50);check(n()==was+1,"silent under guidance");check(b.play(null,0,1),"an alert still rings");wait(was+2);quiet();
  ServiceManager.event(0x10,3);tick(2);Thread.sleep(50);check(n()==was+2,"nor right after");SystemClock.now+=SoundYield.HOLDOFF_MS+1;tick(2);wait(was+3);
  // the screen left: stopped, nobody listens, a cue then is gone
  s.tick(false,C,null,b,.7f);for(int i=0;i<100&&!last().stopped;i++)Thread.sleep(5);check(last().stopped,"left: stopped");listening(false);quiet();CassetteCluster.tapeCue=1;s.tick(false,C,null,b,.7f);listening(true);s.tick(true,C,null,b,.7f);Thread.sleep(50);check(n()==was+3,"an old cue does not sound on the way back");
  check(MicomAudioManager.starts.size()==MicomAudioManager.ends.size(),"every opening closed");listening(false);
  System.out.println("PASS tape sound");System.exit(0);
 }
 static final int DPF=6;
}''',
}


class TapeSoundTest(unittest.TestCase):
    def test_every_other_sound_comes_first(self):
        java, javac = java_tools()
        with tempfile.TemporaryDirectory(prefix='vn-tape-') as tmp:
            root = Path(tmp)
            stubs = {**STUBS, **EXTRA}
            context = 'android/content/Context.java'
            stubs[context] = stubs[context].replace('public class Context {', 'public class Context {public android.content.res.Resources getResources(){return new android.content.res.Resources();}')
            track = 'android/media/AudioTrack.java'
            stubs[track] = stubs[track].replace('public class AudioTrack {', 'public class AudioTrack {\n public int setStereoVolume(float l,float r){return 0;}')
            settings = V + 'SettingsLayout.java'
            stubs[settings] = stubs[settings].replace('public class SettingsLayout {', 'public class SettingsLayout {static final boolean TAPE_SOUND=true;')
            sources = []
            for name, body in stubs.items():
                p = root / name
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_text(body, encoding='utf-8')
                sources.append(p)
            sources += [ROOT / 'shared/src' / V / (n + '.java') for n in (
                'EngineSound', 'SoundLink', 'SourceTone', 'EngineSynth', 'SoundYield', 'EngineAudioRoute', 'RevPreview', 'RecordedEngine',
                'EngineSamplePack', 'LoopEngine', 'ExhaustEngine', 'SynthRig', 'CpuWatch', 'RingTail', 'SourceWatch', 'ShiftBeep', 'TapeSound')]
            built = subprocess.run([javac, '-encoding', 'UTF-8', '-nowarn', '-d', str(root), *map(str, sources)], capture_output=True, text=True, errors='replace')
            self.assertEqual(built.returncode, 0, built.stderr)
            ran = subprocess.run([java, '-Draw=' + str(ROOT / 'apps/dashboard/res/raw'), '-cp', str(root), 'com.veloster.vehicle.TapeProbe'],
                                 capture_output=True, text=True, errors='replace', timeout=60)
            self.assertEqual(ran.returncode, 0, ran.stdout + ran.stderr)

    def test_off_at_first_and_by_the_switch(self):
        dash = (ROOT / 'shared/src' / V / 'VehicleDash.java').read_text(encoding='utf-8')
        self.assertIn('getBoolean("tape_sound",false)', dash)
        # after the alerts' and the keys' own calls; stopped when the app leaves
        self.assertIn('d.tape.tick(false,', dash[dash.index('public static void pauseStandalone('):][:1500])


if __name__ == '__main__':
    unittest.main()
