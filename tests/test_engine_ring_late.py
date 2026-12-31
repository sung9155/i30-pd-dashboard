"""엔진음 끊김 (12-26 차 기록): the ring after a late, 반응 속도 on the music's output, the lead a synthesizer's ring has learned.
The real audio worker and ring on test_engine_mix's doubles, with a synthesizer stub. No sound, numbers only."""
from pathlib import Path
import subprocess
import tempfile
import unittest

from test_engine_mix import HARNESS, STUBS, USERS
from test_quick_entry_runtime import java_tools

ROOT = Path(__file__).resolve().parents[1]
RIG = '''package com.veloster.vehicle; final class SynthRig {
 static final int RPM=0,PEDAL=1,BOOST=2,SPEED=3,REDLINE=4,LEAD=5,GEAR=6,DCT=7,VOLUME=8,Y0=9,Y1=10,CUT=11,G0=12,G1=13,TONE=14,AT=15,AGE=16;
 final double[] in=new double[17];final int unit;int pops;static volatile int refused;
 private SynthRig(int u){unit=u;}static boolean there(){return true;}static boolean neon(){return false;}
 static SynthRig open(int kind,int rate,int unit){return new SynthRig(unit);}
 void set(int[] v,long now){}double rpmNow(){return 2000;}void close(){}
 boolean render(short[] beep,float gain,short[] out,int n){if(n%unit!=0){refused++;return false;}for(int i=0;i<n*2;i++)out[i]=(short)(i%200*30);return true;}   // rig.c: whole units only
}'''
MAIN = '''package com.veloster.vehicle; import android.media.AudioTrack;import android.os.SystemClock;import com.hkmc.media.MicomAudioManager;
public class RingLate extends EngineMixRuntime {
 static void src(){reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=14;}
 /** The mixer takes 46.4 ms (512 frames) at a time; the thread gets a third of a core for 1 s (a block takes 33 ms, in the scheduler's 10 ms). How many lates. */
 static int lates(int blk,int seed){
  java.util.Random r=new java.util.Random(seed);EngineSound.ringLead=2048;EngineSound.Ring g=new EngineSound.Ring(EngineSound.SYNTH_RING*8,8,2);g.w=2048*8;g.rpm=2000;short[] b=new short[blk*8];
  double t=r.nextDouble()*46.4;
  while(t<5000){
   int head=(int)(t/46.44)*512,a=g.ahead(head%EngineSound.SYNTH_RING*8,blk*8)/8,lead=g.lead((long)t);
   if(a>=lead){t+=(a-lead)*1000/11025+5;continue;}
   double cost=.47*blk*1000/11025;if(t>=1500&&t<2500){double need=cost*2;cost+=10*((int)(need/10)+(r.nextDouble()<need%10/10?1:0));}
   t+=cost;g.put(b,b.length);}
  return (int)g.late;}
 /** One late of over ms at 4000 rpm: [ms from our end until ours goes on, biggest step around it / biggest step of the sound, silent samples]. */
 static double[] seam(int over){
  EngineSound.ringLead=2048;EngineSound.Ring g=new EngineSound.Ring(EngineSound.RING);int n=EngineSound.RING,w=0,head=0,from=0,to=0;short[] p=new short[60000],b=new short[512];
  for(int k=0;head<p.length;k++){int go=k==60?w+over*11025/1000:Math.max(head,w-2048+60);if(k==60)from=w;
   while(head<go&&head<p.length){p[head]=g.pcm[head%n];head++;}
   long l=g.late;int a=g.ahead(head%n,512);if(g.late!=l){w=head+a;to=w;}
   for(int i=0;i<512;i++)b[i]=(short)(9000*Math.sin(2*Math.PI*133.33*(w+i)/11025));g.rpm=4000;g.put(b,512);w+=512;}
  int own=0,at=0,zero=0;for(int i=20000;i<from-1;i++)own=Math.max(own,Math.abs(p[i]-p[i-1]));
  for(int i=from-1;i<to+300;i++){at=Math.max(at,Math.abs(p[i]-p[i-1]));if(p[i]==0&&p[i-1]==0)zero++;}
  check(g.late==1,"one late: "+g.late);return new double[]{(to-from)/11.025,at/(double)own,zero};}
 static int block(){String s=android.util.Log.engineStart;s=s.substring(s.indexOf(" block ")+7);return Integer.parseInt(s.substring(0,s.indexOf(' ')));}
 /** The frame of the ring the first sound is at: the lead it opened with, or START_SILENCE when that is longer. */
 static int start(AudioTrack t,short[] b){int up=t.rate/11025*2,i=0;while(i<b.length&&b[i]==0)i++;return i/up;}
 public static void main(String[] a)throws Exception{try{run(a[0]);System.out.println("PASS "+a[0]);System.exit(0);}catch(Throwable e){e.printStackTrace();System.exit(1);}}
 static void run(String what)throws Exception{
  EngineSound.SOURCE_POLL_MS=20;
  if(what.equals("restart")){
   for(int blk:new int[]{256,512}){double n=0;for(int s=0;s<200;s++)n+=lates(blk,s);n/=200;System.out.println("block "+blk+": "+n+" lates in a starved second");check(n<=(blk==256?2.2:1.5),"few lates in a row, block "+blk+": "+n);}
   for(int over:new int[]{5,20,60,150,190}){double[] r=seam(over);System.out.println("late "+over+" ms: played on "+r[0]+" ms, step x"+r[1]+", silent "+r[2]);
    check(r[0]>=over+90&&r[0]<=over+145,"writes again two mixer steps ahead, at most a block more: "+r[0]);check(r[1]<=1.1,"no step at the seams, late "+over+": "+r[1]);check(r[2]==0,"no hole, late "+over);}
   for(int lead:new int[]{256,512,1024}){EngineSound.ringLead=lead;EngineSound.Ring g=new EngineSound.Ring(EngineSound.RING);g.rpm=700;short[] b=new short[512];int head=5000,n=EngineSound.RING;   // a small pick: the restart is not itself taken for a late
    for(int k=0;k<200;k++){int ah=g.ahead(head%n,512);if(ah<lead)g.put(b,512);head+=100;}check(g.late==1,"lead "+lead+": one late, not again: "+g.late);}
  }else if(what.equals("fast")){
   for(int kind:new int[]{0,2}){SynthSet.KIND.at=0;EngineSound s;
    for(boolean fast:new boolean[]{false,true}){src();s=sound();s.synth=new int[]{kind};EngineSound.fast=fast;s.play(0);AudioTrack t=track(1);block(t);check(t.session==13&&block()==512,"the music's output, kind "+kind+", fast "+fast+": block "+block());closed(s,t);check(EngineSound.fast==fast,"the setting stays");}
    src();EngineSound.place=EngineSound.PLACE_FRONT;s=sound();s.synth=new int[]{kind};EngineSound.fast=true;s.play(0);AudioTrack t=track(1);block(t);check(block()==256,"the other outputs keep it: "+block());closed(s,t);
    // the source goes from the music to the radio and back: the synthesizer's unit fits both outputs' blocks
    src();s=sound();s.synth=new int[]{kind};s.play(0);t=track(1);block(t);MicomAudioManager.audioMode=2;final AudioTrack one=t;
    permits(t,new java.util.concurrent.Callable<Boolean>(){public Boolean call(){return AudioTrack.tracks.size()>=2;}});AudioTrack u=track(2);block(u);next(u,50);next(u,50);check(u.session!=13&&SynthRig.refused==0&&!u.released,"plays on another output, kind "+kind);closed(s,u);}
   EngineSound.fast=false;
  }else{
   int[] at=new int[5];
   for(int k=0;k<5;k++){src();EngineSound s=sound();s.synth=new int[]{2};s.play(0);AudioTrack t=track(1);block(t);at[k]=start(t,heard(t));
    if(k>0)for(int l=0;l<(k==1?2:12);l++){SystemClock.now+=2000;next(t,50);}   // away longer than the ring: a late each
    closed(s,t);}
   System.out.println("the first sound at frame "+java.util.Arrays.toString(at));
   check(at[0]==at[1]&&at[1]<=EngineSound.START_SILENCE+2,"no late: starts as before, "+at[1]);
   check(at[2]>=2048*5/4&&at[2]<at[3],"after lates the next ring starts with the lead it had come to: "+at[2]+" "+at[3]);
   check(at[3]<=EngineSound.LEAD_MAX+2&&at[4]<=EngineSound.LEAD_MAX+2,"never past the top, however many: "+at[3]+" "+at[4]);
  }
 }
}'''


class RingLateTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        java, javac = java_tools()
        cls.java, cls.tmp = java, tempfile.TemporaryDirectory(prefix='vn-ring-late-')
        root = Path(cls.tmp.name)
        stubs = dict(STUBS)
        stubs['com/veloster/vehicle/SettingsLayoutRoutes.java'] = 'package com.veloster.vehicle; class SettingsLayoutRoutes {static final int N=9;}'
        stubs['com/veloster/vehicle/SynthRig.java'] = RIG
        stubs['com/veloster/vehicle/SynthSet.java'] = STUBS['com/veloster/vehicle/SynthSet.java'].replace('BASS_HZ={0}', 'BASS_HZ={0,0,0}')   # one row for every setting here
        stubs['EngineMixRuntime.java'] = HARNESS
        stubs['RingLate.java'] = MAIN
        sources = []
        for name, body in stubs.items():
            p = root / name
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_text(body, encoding='utf-8')
            sources.append(p)
        sources += [ROOT / 'shared/src/com/veloster/vehicle' / (n + '.java') for n in (
            'EngineSound', 'SoundLink', 'SourceTone', 'EngineSynth', 'RpmProjection', 'SoundYield', 'EngineAudioRoute', 'RevPreview', 'RecordedEngine',
            'EngineSamplePack', 'LoopEngine', 'LaunchWatch', *USERS, 'ExhaustEngine', 'PedalTone', 'CpuWatch', 'RingTail', 'SourceWatch')]
        r = subprocess.run([javac, '-encoding', 'UTF-8', '-nowarn', '-d', str(root), *map(str, sources)], capture_output=True, text=True, errors='replace')
        if r.returncode:
            raise AssertionError(r.stderr)

    @classmethod
    def tearDownClass(cls):
        cls.tmp.cleanup()

    def run_part(self, what):
        r = subprocess.run([self.java, '-Dvn.assets=' + str(ROOT / 'apps/dashboard/assets'), '-cp', self.tmp.name, 'com.veloster.vehicle.RingLate', what],
                           capture_output=True, text=True, errors='replace', timeout=60)
        print(r.stdout[-1500:])
        self.assertEqual(r.returncode, 0, r.stdout + r.stderr)

    def test_a_late_restarts_two_mixer_steps_ahead(self):
        self.run_part('restart')

    def test_fast_reaction_leaves_the_music_output_alone(self):
        self.run_part('fast')

    def test_learned_lead_goes_on_in_the_next_ring(self):
        self.run_part('learned')


if __name__ == '__main__':
    unittest.main()
