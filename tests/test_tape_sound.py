"""카세트's tape sound (owner 12-26) and its keys on their own channel beside the music (from upstream 6e165dac): never the alarm path, not
even when the channel cannot be had; an alert stops them, their channel closes and only then the alarm path opens; they never take it
from an alert. The head unit's voices keep the tape silent and stop it, it plays only while the screen shows, and never where those
voices cannot be heard of. The real TapeSound, ShiftBeep, EngineAudioRoute and SoundYield over AudioTrack and micom doubles: nothing sounds.
"""
from pathlib import Path
import subprocess
import tempfile
import unittest

from test_engine_mix import STUBS, USERS
from test_quick_entry_runtime import java_tools

ROOT = Path(__file__).resolve().parents[1]
V = 'com/veloster/vehicle/'
EXTRA = {
    'android/content/res/Resources.java': 'package android.content.res; public class Resources {static final String[] N={"cassette_latch","cassette_up","cassette_tap","tape_out","tape_in"};public int getIdentifier(String n,String t,String p){return java.util.Arrays.asList(N).indexOf(n)+1;}public java.io.InputStream openRawResource(int id){try{return new java.io.FileInputStream(new java.io.File(System.getProperty("raw"),N[id-1]+".pcm"));}catch(java.io.IOException e){throw new RuntimeException(e);}}}',
    V + 'CassetteCluster.java': 'package com.veloster.vehicle; class CassetteCluster {static volatile int tapeCue;static volatile boolean tapeSound=true;}',
    # as V141: every registered listener hears every event
    'android/os/ServiceManager.java': '''package android.os; public class ServiceManager {
 public static final java.util.List<IBinder> listeners=new java.util.concurrent.CopyOnWriteArrayList<IBinder>();public static volatile boolean available=true;
 public static IBinder getService(String s){return !available?null:new IBinder(){
  public boolean transact(int code,Parcel d,Parcel r,int f){if(code==3)listeners.add(d.binder);else if(code==4)listeners.remove(d.binder);return true;}
 };}
 public static void event(int code,int type){for(IBinder l:listeners){Parcel p=Parcel.obtain();p.writeInt(type);l.transact(code,p,null,1);}}
}''',
    # as V141: one id per client name from 0x44 on. Every open and close is checked for whose it is and in what order
    'com/hkmc/media/MicomAudioManager.java': '''package com.hkmc.media;
import android.media.AudioTrack;
import android.os.ServiceManager;
public class MicomAudioManager {
 public static final java.util.List<Integer> starts=new java.util.concurrent.CopyOnWriteArrayList<Integer>(),ends=new java.util.concurrent.CopyOnWriteArrayList<Integer>();
 public static final java.util.List<String> names=new java.util.concurrent.CopyOnWriteArrayList<String>();
 public static final java.util.Map<Integer,StreamTypeParameter> types=new java.util.concurrent.ConcurrentHashMap<Integer,StreamTypeParameter>();
 public static volatile String wrong="";public static volatile boolean allow=true,denyGroup,resetOnStart;
 public MicomAudioManager(android.content.Context c){}
 private static void check(boolean ok,String m){if(!ok)wrong+=m+"; ";}
 public int createStreamType(String owner,int channel,int type){
  check(channel==4&&type==1000,"the private request");if(!names.contains(owner))names.add(owner);int id=0x44+names.indexOf(owner);
  StreamTypeParameter p=new StreamTypeParameter();p.name=owner;p.muteMain=true;types.put(id,p);return id;}
 public StreamTypeParameter getStreamTypeParameter(int t){return types.get(t).copy();}
 public void setStreamTypeParameter(int t,StreamTypeParameter p){check(types.containsKey(t),"a built-in source set");types.put(t,p.copy());}
 public boolean setStreamTypeVolumeGroup(int t,int g){if(denyGroup)return false;types.get(t).volumeGroup=g;return true;}
 public int getAudioMode(){return -1;}
 static int open(int t){int n=0;for(int x:starts)if(x==t)n++;for(int x:ends)if(x==t)n--;return n;}
 public boolean startAudio(int t){
  if(t==0x41)for(int id:types.keySet())check(open(id)==0,"the alarm path opened over 0x"+Integer.toHexString(id));
  else{StreamTypeParameter p=types.get(t);check(p!=null&&p.priority==3&&!p.muteMain&&p.position==3,"0x"+Integer.toHexString(t)+" beside the music, front");check(open(0x41)==0,"a mix opened under an alert");}
  if(t!=0x41&&!allow)return false;starts.add(t);if(resetOnStart&&t!=0x41){StreamTypeParameter p=types.get(t);p.name="another";}
  event(true,t);return true;}
 public boolean endAudio(int t){
  check(open(t)==1,"0x"+Integer.toHexString(t)+" closed, not open");for(AudioTrack a:AudioTrack.tracks)check(a.released||a.stream!=(t==0x41?12:5),"closed under a track");
  ends.add(t);event(false,t);return true;}
 public static void event(boolean start,int type){ServiceManager.event(start?0x20:0x21,type);}
}''',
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
 /** The sound's thread has ended, however long a busy PC takes. */
 static void idle()throws Exception{java.lang.reflect.Field f=ShiftBeep.class.getDeclaredField("busy");f.setAccessible(true);for(int i=0;i<1000&&f.getBoolean(b);i++)Thread.sleep(5);check(!f.getBoolean(b),"the path let go");}
 static void quiet()throws Exception{for(int i=0;i<600&&MicomAudioManager.ends.size()<MicomAudioManager.starts.size();i++)Thread.sleep(5);idle();Thread.sleep(20);SystemClock.now+=2000;}
 static void listening(boolean on)throws Exception{for(int i=0;i<400&&heard()!=on;i++){s.tick(on,C,null,b,.7f);Thread.sleep(5);}Thread.sleep(30);check(heard()==on,"the voices listened for: "+on);}
 static boolean heard(){return !ServiceManager.listeners.isEmpty();}
 static final int MIX=0x44;static java.util.List<Integer> S=MicomAudioManager.starts,E=MicomAudioManager.ends;
 public static void main(String[] a)throws Exception{
  ShiftBeep.loadCassette(C);
  // not where the voices cannot be heard of
  ServiceManager.available=false;for(int i=0;i<20;i++){tick(1);Thread.sleep(10);}check(n()==0,"no listener: silent");s.tick(false,C,null,b,.7f);ServiceManager.available=true;
  // the switch off, then on
  CassetteCluster.tapeSound=false;for(int i=0;i<10;i++){tick(1);Thread.sleep(5);}check(n()==0&&!heard(),"off: silent, nobody listens");CassetteCluster.tapeSound=true;
  listening(true);long t0=System.nanoTime();tick(1);wait(1);check(CassetteCluster.tapeCue==0,"taken once");
  check(last().requested==2*(1323+22050*1025/1000),"꺼냄, after its 60 ms: "+last().requested);
  tick(0);Thread.sleep(50);check(!last().stopped,"our own opening of the path is no voice");
  // an alert: at once, on the same opening
  check(last().stream==5&&S.equals(java.util.Arrays.asList(MIX))&&MicomAudioManager.names.get(0).endsWith(".cassette"),"beside the music, its own channel: "+S);
  check(b.play(null,0,1),"a shift beep takes over");wait(2);long ms=(System.nanoTime()-t0)/1000000;check(ms<900&&AudioTrack.tracks.get(0).stopped,"the tape sound stopped, after "+ms+" ms of its 1,165");
  check(last().stream==12&&S.equals(java.util.Arrays.asList(MIX,0x41))&&E.equals(java.util.Arrays.asList(MIX)),"the tape's channel closed, then the alarm path: "+S+E);
  check(!b.play(null,0,1),"a second alert waits its turn as before");tick(2);Thread.sleep(60);check(n()==2,"a tape sound never takes it from an alert");
  b.playCassette(null,ShiftBeep.TAP,1);Thread.sleep(60);check(n()==2,"nor a key");
  quiet();check(E.equals(S),"each closed once: "+E);
  // 과속 차임 and the DPF ring the same way
  for(int k:new int[]{0,DPF}){int was=n();tick(2);wait(was+1);check(b.playChime(null,k,1),"chime "+k);wait(was+2);check(AudioTrack.tracks.get(was).stopped&&!last().stopped,"chime "+k+" plays, the tape does not");quiet();}
  // 넣음 follows 꺼냄 even when that still sounds (the first deck is quicker)
  int was=n();tick(3);wait(was+1);tick(4);wait(was+2);check(AudioTrack.tracks.get(was).stopped,"the next tape sound takes over");quiet();check(S.size()==E.size()&&S.get(S.size()-1)==MIX&&S.get(S.size()-2)==0x41,"both on one opening");
  // guidance speaks: stopped, silent, and half a second after
  was=n();tick(1);wait(was+1);ServiceManager.event(0xf,3);tick(0);for(int i=0;i<100&&!last().stopped;i++)Thread.sleep(5);check(last().stopped,"a voice stops it");quiet();
  tick(1);Thread.sleep(50);check(n()==was+1,"silent under guidance");check(b.play(null,0,1),"an alert still rings");wait(was+2);quiet();
  ServiceManager.event(0x10,3);tick(2);Thread.sleep(50);check(n()==was+2,"nor right after");SystemClock.now+=SoundYield.HOLDOFF_MS+1;tick(2);wait(was+3);
  // the keys: the same channel; over a tape sound, not the other way round; an alert over a key
  quiet();was=n();for(int k=1;k<=3;k++){b.playCassette(null,k,.7f);wait(was+k);check(last().stream==5,"key "+k);quiet();check(E.get(E.size()-1)==MIX,"key "+k+" closed its own");}
  tick(1);wait(was+4);b.playCassette(null,ShiftBeep.TAP,.7f);wait(was+5);check(AudioTrack.tracks.get(was+3).stopped&&last().stream==5,"a key over the tape");tick(2);Thread.sleep(20);check(n()==was+5,"no tape over a key");
  check(b.playDrag(null,1,1),"a drag lamp over a key");wait(was+6);check(last().stream==12,"on the alarm path");quiet();
  // the channel cannot be had, at any step: that sound is left out, the alarm path is not opened for it, and the next one tries again
  for(int f=0;f<4;f++){int s0=S.size(),e0=E.size(),hear=ServiceManager.listeners.size();
   MicomAudioManager.denyGroup=f==0;MicomAudioManager.allow=f!=1;MicomAudioManager.resetOnStart=f==2;ServiceManager.available=f!=3;
   int m=n();b.playCassette(null,1,1);idle();check(n()==m+1&&!last().playing&&last().released,"refused "+f+": silent");check(!S.subList(s0,S.size()).contains(0x41),"refused "+f+": no alarm path");check(ServiceManager.listeners.size()==hear,"refused "+f+": nobody left listening");
   MicomAudioManager.denyGroup=MicomAudioManager.resetOnStart=false;MicomAudioManager.allow=ServiceManager.available=true;
   if(f==2){S.remove(S.size()-1);}
   check(S.size()==s0&&E.size()==e0,"refused "+f+": nothing of another's closed "+S+E);
   check(b.play(null,0,1),"alerts as ever");wait(m+2);check(last().stream==12,"on the alarm path");quiet();
   b.playCassette(null,1,1);wait(m+3);check(last().playing,"the next key plays");quiet();}
  // 차로 보조 해제음 (beside): our channel, never the alarm path; no voice and no engine channel is closed for it; over a key, under an alert
  {int m=n(),s0=S.size();b.playCassette(null,1,1);wait(m+1);check(b.playChime(null,8,1,true),"over a key");wait(m+2);check(last().stream==5&&!b.playChime(null,8,1,true),"beside the music, one at a time");
   ServiceManager.event(0xf,3);Thread.sleep(60);check(!last().stopped,"guidance starting does not stop it");ServiceManager.event(0x10,3);
   tick(2);b.playCassette(null,1,1);Thread.sleep(40);check(n()==m+2,"no tape, no key over it");
   EngineAudioRoute engine=EngineAudioRoute.prepare(C,EngineAudioRoute.FRONT);check(engine!=null&&engine.start(),"the engine's own beside it");
   idle();check(!S.subList(s0,S.size()).contains(0x41)&&E.get(E.size()-1)==MIX&&!E.subList(s0,E.size()).contains(engine.type()),"closed only its own "+S+E);engine.close();quiet();S.remove((Integer)engine.type());E.remove((Integer)engine.type());
   b.playChime(null,8,1,true);wait(m+3);check(b.play(null,0,1),"a shift beep takes over");wait(m+4);check(last().stream==12&&AudioTrack.tracks.get(m+2).stopped,"on the alarm path");quiet();
   check(b.playChime(null,8,1),"the way before");wait(m+5);check(last().stream==12,"the alarm path by choice");quiet();
   MicomAudioManager.denyGroup=true;b.playChime(null,8,1,true);wait(m+6);check(last().stream==12&&last().playing,"no channel: not lost, the alarm path");quiet();MicomAudioManager.denyGroup=false;
   // 에코's coin: never over it, on its channel or the alarm path instead; else as ever: over a key, on the alarm path, and nothing over the coin
   b.playChime(null,8,1,true);wait(m+7);b.playCoin(null,500,1);Thread.sleep(60);check(n()==m+7&&!last().stopped,"no coin over it");quiet();
   MicomAudioManager.denyGroup=true;b.playChime(null,8,1,true);wait(m+8);b.playCoin(null,500,1);Thread.sleep(60);check(n()==m+8&&!last().stopped,"nor on the alarm path");quiet();MicomAudioManager.denyGroup=false;
   b.playCassette(null,1,1);wait(m+9);b.playCoin(null,500,1);wait(m+10);check(last().stream==12&&AudioTrack.tracks.get(m+8).stopped,"a coin over a key");check(!b.play(null,0,1)&&!b.playChime(null,8,1,true),"nothing over the coin");quiet();
   b.playCoin(null,10,1);wait(m+11);check(last().stream==12,"a coin alone");quiet();
   check(S.size()==E.size(),"each closed once "+S+E);SystemClock.now+=2000;}
  // the micom gives the channel to another meanwhile: not ours to close
  {int e0=E.size(),m=n();b.playCassette(null,1,1);wait(m+1);Thread.sleep(20);SystemClock.now+=SoundYield.Channel.ACK_MS+1;MicomAudioManager.event(false,MIX);Thread.sleep(400);check(last().released&&E.size()==e0,"taken back: not closed again");S.remove(S.size()-1);}
  // the engine sound's channel, opened while a tape sound still plays, is another one
  {int m=n();tick(1);wait(m+1);EngineAudioRoute engine=EngineAudioRoute.prepare(C,EngineAudioRoute.FRONT);check(engine!=null&&engine.type()!=MIX&&engine.start(),"the engine's own");s.tick(false,C,null,b,.7f);Thread.sleep(150);check(E.get(E.size()-1)==MIX&&!E.contains(engine.type()),"the tape closed only its own");engine.close();check(E.get(E.size()-1)==engine.type(),"and the engine its own");SystemClock.now+=2000;listening(true);was=n()-2;tick(2);wait(was+3);}
  // the screen left: stopped, nobody listens, a cue then is gone
  s.tick(false,C,null,b,.7f);for(int i=0;i<100&&!last().stopped;i++)Thread.sleep(5);check(last().stopped,"left: stopped");listening(false);quiet();CassetteCluster.tapeCue=1;s.tick(false,C,null,b,.7f);listening(true);s.tick(true,C,null,b,.7f);Thread.sleep(50);check(n()==was+3,"an old cue does not sound on the way back");
  check(MicomAudioManager.starts.size()==MicomAudioManager.ends.size(),"every opening closed");listening(false);
  check(MicomAudioManager.wrong.isEmpty(),MicomAudioManager.wrong);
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
                'EngineSound', 'SoundLink', 'SourceTone', 'EngineSynth', 'RpmProjection', 'SoundYield', 'EngineAudioRoute', 'RevPreview', 'RecordedEngine',
                'EngineSamplePack', 'LoopEngine', 'LaunchWatch', *USERS, 'ExhaustEngine', 'PedalTone', 'SynthRig', 'CpuWatch', 'RingTail', 'SourceWatch', 'ShiftBeep', 'Chimes', 'TapeSound')]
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
