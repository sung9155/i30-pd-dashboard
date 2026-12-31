"""엔진 사운드 while the music's output stands (12-26 review): the head unit's main output goes to sleep about a minute after the
music paused, and 자동's ring with it. The real EngineSound and ShiftBeep against a real-time AudioTrack double whose main
output can stop. No sound. Each case is its own JVM, all at once.
"""
from pathlib import Path
import subprocess
import tempfile
import unittest

from test_engine_mix import STUBS, USERS
from test_quick_entry_runtime import java_tools

ROOT = Path(__file__).resolve().parents[1]
S = dict(STUBS)
S['android/media/AudioTrack.java'] = '''package android.media; public class AudioTrack {
 public static final int MODE_STATIC=0,MODE_STREAM=1,STATE_INITIALIZED=1,STATE_NO_STATIC_DATA=2,SUCCESS=0;
 public static volatile boolean awake=true;   // the main output (stream 3) runs
 public static final java.util.List<AudioTrack> tracks=new java.util.concurrent.CopyOnWriteArrayList<AudioTrack>();
 public final int stream,rate,mode,ch;public volatile boolean released;public volatile int peak;boolean written,playing;double head;long last=System.nanoTime();short[] pcm=new short[0];
 public final java.util.ArrayList<Short> heard=new java.util.ArrayList<Short>();   // the main output's first channel, as played
 public AudioTrack(int s,int r,int c,int e,int b,int m,int ses){stream=s;rate=r;mode=m;ch=c==12?2:1;tracks.add(this);}
 public AudioTrack(int s,int r,int c,int e,int b,int m){this(s,r,c,e,b,m,0);}
 public static int getMinBufferSize(int r,int c,int e){return 4096;}
 public int getState(){return mode==0&&!written?2:1;}
 public synchronized void play(){playing=true;last=System.nanoTime();}
 public int setLoopPoints(int a,int b,int c){return 0;}public int setStereoVolume(float l,float r){return 0;}
 public static void sleepOutput(boolean sleep){for(AudioTrack t:tracks)t.getPlaybackHeadPosition();awake=!sleep;}
 public synchronized int getPlaybackHeadPosition(){long n=System.nanoTime(),a=(long)head;if(playing&&(awake||stream!=3))head+=(n-last)*1e-9*rate;last=n;
  if(stream==3&&pcm.length>0&&!released)for(long i=a;i<(long)head;i++)heard.add(pcm[(int)(i*ch%pcm.length)]);return (int)head;}
 public int write(short[] p,int o,int n){synchronized(this){getPlaybackHeadPosition();written=true;for(int i=o;i<o+n;i++)peak=Math.max(peak,Math.abs(p[i]));if(mode==0)pcm=p.clone();}
  if(mode==1)try{Thread.sleep(n/ch*1000L/rate);}catch(InterruptedException e){}return n;}
 public void pause(){} public void flush(){} public void stop(){} public void release(){getPlaybackHeadPosition();released=true;}}'''
S['android/content/Context.java'] = S['android/content/Context.java'].replace('public class Context {', 'public class Context {public android.content.res.Resources getResources(){return null;}')
S['android/content/res/Resources.java'] = 'package android.content.res; public class Resources {public int getIdentifier(String a,String b,String c){return 0;}public java.io.InputStream openRawResource(int i){return null;}}'
S['com/veloster/vehicle/Telemetry.java'] = S['com/veloster/vehicle/Telemetry.java'].replace('VehicleProfile profile(){', 'volatile VehicleProfile profile;VehicleProfile profile(){if(profile!=null)return profile;')
S['android/os/SystemClock.java'] = '''package android.os; public class SystemClock {public static long elapsedRealtime(){return 1000000+System.nanoTime()/1000000%100000000;}public static long uptimeMillis(){return elapsedRealtime();}
 public static void sleep(long ms){try{Thread.sleep(ms);}catch(InterruptedException e){Thread.currentThread().interrupt();}}}'''
S['com/veloster/vehicle/SynthSet.java'] = S['com/veloster/vehicle/SynthSet.java'].replace('return new int[1];', 'return new int[]{Standing.kind};').replace('BASS_HZ={0}', 'BASS_HZ={0,0,0}')
S['com/veloster/vehicle/SynthRig.java'] = '''package com.veloster.vehicle; class SynthRig {static final int RPM=0,PEDAL=1,BOOST=2,SPEED=3,REDLINE=4,LEAD=5,GEAR=6,DCT=7,VOLUME=8,Y0=9,Y1=10,CUT=11,G0=12,G1=13,TONE=14,AT=15,AGE=16;final double[] in=new double[17];int pops;
 static volatile int opened,rendered;static volatile double dct;static SynthRig open(int k,int r,int u){if(k==0)return null;SynthRig x=new SynthRig();x.pops=opened++==0?3:0;return x;}static boolean neon(){return true;}void set(int[] v,long n){}
 boolean render(short[] b,float g,short[] o,int n){dct=in[DCT];rendered++;for(int i=0;i<n;i++){double e=in[G0]+(in[G1]-in[G0])*i/n;o[2*i]=o[2*i+1]=(short)(e*1000+(b!=null?b[i]*g:0));}return true;}double rpmNow(){return 2500;}void close(){}}'''
S['com/veloster/vehicle/Standing.java'] = '''package com.veloster.vehicle; import android.media.AudioTrack;import android.content.Context;import com.hkmc.media.MicomAudioManager;
public class Standing {static int kind;static EngineSound s;static Telemetry data=new Telemetry();static ShiftBeep beep=new ShiftBeep(new Context());
 static void check(boolean b,String x){if(!b){System.out.println("FAILED "+x);System.exit(1);}}
 static void start(){MicomAudioManager.audioMode=14;s=new EngineSound(new Context(),data);s.synth=new int[]{kind};s.volume(70);s.play(0);}
 static EngineSound path(){return s.route()==0?s:null;}   // VehicleDash.mixPath
 static int count(int stream,int mode){int n=0;for(AudioTrack t:AudioTrack.tracks)if(t.stream==stream&&t.mode==mode)n++;return n;}
 static int own(){return count(12,0);}static int front(){return count(12,1);}
 interface Is{boolean is();}static long wait(Is c,long ms)throws Exception{long t=System.nanoTime();while(!c.is()&&System.nanoTime()-t<ms*1000000)Thread.sleep(5);return (System.nanoTime()-t)/1000000;}
 /** What the main output plays in ms from its waking on: the biggest step from the silence before, the peak, and that of the first 0.1 s. */
 static int[] wake(long ms)throws Exception{AudioTrack.sleepOutput(false);AudioTrack.sleepOutput(false);AudioTrack t=null;for(AudioTrack x:AudioTrack.tracks)if(x.stream==3&&!x.released)t=x;int a;synchronized(t){a=t.heard.size();}
  Thread.sleep(ms);int step=0,peak=0,p=0,first=0;synchronized(t){for(int i=a;i<t.heard.size();i++){int v=t.heard.get(i);step=Math.max(step,Math.abs(v-p));peak=Math.max(peak,Math.abs(v));if(i-a<t.rate/10)first=peak;p=v;}check(t.heard.size()-a>1000,"it plays again");}return new int[]{step,peak,first};}
 public static void main(String[] a)throws Exception{String c=a[0];kind=Integer.parseInt(a[1]);
  if(c.equals("gearbox")){int n=0;for(VehicleProfile.Trans t:VehicleProfile.Trans.values()){VehicleProfile q=VehicleProfile.of(VehicleProfile.Fuel.PETROL,t);data.profile=q;if(n++==0){start();Thread.sleep(800);}else Thread.sleep(300);
    boolean own=t==VehicleProfile.Trans.DCT||t==VehicleProfile.Trans.AT;check(SynthRig.rendered>0&&SynthRig.dct==(own?1:0),t+": gear number first "+SynthRig.dct);}System.out.println("PASS");System.exit(0);}
  if(c.equals("flame")){start();Thread.sleep(800);long f=EngineSynth.flameAt;check(f>0,"the first rig's pop");EngineSound.synthRate=22050;wait(new Is(){public boolean is(){return SynthRig.opened==2;}},3000);Thread.sleep(700);check(SynthRig.opened==2&&EngineSynth.flameAt==f,"no flame for a new rig");System.out.println("PASS");System.exit(0);}
  if(c.equals("asleep")){AudioTrack.sleepOutput(true);start();long t=wait(new Is(){public boolean is(){return front()==1;}},4000);check(front()==1&&t<2500,"the front while it sleeps");Thread.sleep(500);check(path()==s,"its beeps ride there");
   AudioTrack.sleepOutput(false);final int n=count(3,0);wait(new Is(){public boolean is(){return count(3,0)>n&&EngineSound.onMusic;}},4000);check(EngineSound.onMusic,"the music's output again once it runs");System.out.println("PASS");System.exit(0);}
  start();Thread.sleep(1500);check(own()==0&&path()==s,"runs");
  if(c.equals("ride")){beep.playChime(path(),0,1);Thread.sleep(600);check(own()==0,"a running output: the beep rides, no track of its own");System.out.println("PASS");System.exit(0);}
  if(c.equals("early")){AudioTrack.sleepOutput(true);Thread.sleep(60);beep.playChime(s,0,1);long t=wait(new Is(){public boolean is(){return own()>0;}},1500);check(own()==1&&t<600,"asked just after it stopped: on its own track, "+t);
   Thread.sleep(300);int[] w=wake(900);check(own()==1&&s.beep.get()==null,"once");System.out.println("PASS");System.exit(0);}
  if(c.equals("begun")){beep.playChime(s,0,1);wait(new Is(){public boolean is(){EngineSound.Beep b=s.beep.get();return b!=null&&b.pos>0;}},500);AudioTrack.sleepOutput(true);Thread.sleep(2300);check(own()==1&&s.beep.get()==null,"begun but unheard: whole on its own track, "+own());
   int[] w=wake(150);check(w[1]<50,"none of it left in the ring "+w[1]);System.out.println("PASS");System.exit(0);}
  AudioTrack.sleepOutput(true);Thread.sleep(2300);
  if(c.equals("off")){s.play(-1);long t=wait(new Is(){public boolean is(){return !s.sounding();}},4000);check(!s.sounding()&&t<500,"off at once "+t);}
  else if(c.equals("radio")){MicomAudioManager.audioMode=1;long t=wait(new Is(){public boolean is(){return front()==1;}},4000);check(front()==1&&t<1500,"the front at the next reading "+t);}
  else if(c.equals("chime")){check(path()==null,"off for a beep");beep.playChime(path(),0,1);beep.playChime(s,0,1);Thread.sleep(200);check(own()==1,"its own track");
   wait(new Is(){public boolean is(){return own()==2;}},3000);check(own()==2,"one given to us goes there once that is free");int[] w=wake(150);check(w[1]<50&&s.beep.get()==null,"nothing late with the music "+w[1]);Thread.sleep(700);check(own()==2&&path()==s,"and we carry the next");}
  else if(c.equals("wake")){int[] w=wake(1200);check(w[1]>900&&w[2]<50&&(kind==0||w[0]<40),"up from silence, no step: "+w[0]+" of "+w[1]+", at first "+w[2]);}
  System.out.println("PASS");System.exit(0);}}'''
CASES = [(c, k) for c in ('off', 'radio', 'chime', 'wake') for k in '01'] + [('ride', '1'), ('early', '1'), ('begun', '1'), ('asleep', '0'), ('asleep', '1'), ('gearbox', '1'), ('flame', '1')]


class EngineStandingTests(unittest.TestCase):
    def test_output_asleep(self):
        java, javac = java_tools()
        with tempfile.TemporaryDirectory(prefix='vn-engine-standing-') as tmp:
            root, src = Path(tmp), []
            for name, body in S.items():
                p = root / name
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_text(body, encoding='utf-8')
                src.append(p)
            src += [ROOT / 'shared/src/com/veloster/vehicle' / (n + '.java') for n in (
                'EngineSound', 'ShiftBeep', 'Chimes', 'SoundLink', 'SourceTone', 'EngineSynth', 'RpmProjection', 'SoundYield', 'EngineAudioRoute', 'RevPreview', 'RecordedEngine',
                'EngineSamplePack', 'LoopEngine', 'LaunchWatch', *USERS, 'ExhaustEngine', 'PedalTone', 'CpuWatch', 'RingTail', 'SourceWatch')]
            r = subprocess.run([javac, '-encoding', 'UTF-8', '-nowarn', '-d', tmp, *map(str, src)], capture_output=True, text=True, errors='replace')
            self.assertEqual(r.returncode, 0, r.stderr)
            bad = []
            for i in range(0, len(CASES), 5):   # they mostly sleep, but timing needs a free CPU
                ps = [(c, subprocess.Popen([java, '-Xmx64m', '-cp', tmp, 'com.veloster.vehicle.Standing', *c], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors='replace')) for c in CASES[i:i + 5]]
                bad += [(c, o[-600:]) for c, p in ps for o in [p.communicate(timeout=60)[0]] if p.returncode or 'PASS' not in o]
            self.assertFalse(bad, '\n'.join(f'{c}: {o}' for c, o in bad))


if __name__ == '__main__':
    unittest.main()
