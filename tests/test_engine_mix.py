"""음악과 섞기 (EngineSound.MIX, from upstream 6095b96b · 9ae46ddd · 67d589cf, its tests/test_engine_sound.py): the real
audio worker against AudioTrack / micom doubles. No sound: checks the channel requests, the buffer and that nothing but our
own channel (or, when the mix is not usable, route 0's alarm path as before) is ever opened, configured or closed.
"""
from pathlib import Path
import subprocess
import tempfile
import unittest

from test_quick_entry_runtime import java_tools

ROOT = Path(__file__).resolve().parents[1]
USERS = sorted(p.stem for p in (ROOT / 'shared/src/com/veloster/vehicle').glob('User*.java'))   # the 사용자 기여 engines
STUBS = {
    'android/content/Context.java': 'package android.content; public class Context {public String getPackageName(){return "com.veloster.dashboard";}public Context getApplicationContext(){return this;}public java.io.File getFilesDir(){return new java.io.File(System.getProperty("java.io.tmpdir"),"vn-engine-mix-files");}public android.content.res.AssetManager getAssets(){return new android.content.res.AssetManager();}public static final int BIND_AUTO_CREATE=1,BIND_IMPORTANT=64;public boolean bindService(android.content.Intent i,ServiceConnection c,int f){return true;}public void unbindService(ServiceConnection c){}}',
    'android/content/ServiceConnection.java': 'package android.content; public interface ServiceConnection {void onServiceConnected(ComponentName n,android.os.IBinder b);void onServiceDisconnected(ComponentName n);}',
    'android/content/ComponentName.java': 'package android.content; public class ComponentName {}',
    'android/content/Intent.java': 'package android.content; public class Intent {public Intent setClassName(String a,String b){return this;}}',
    'android/net/LocalSocketAddress.java': 'package android.net; public class LocalSocketAddress {public LocalSocketAddress(String n){}}',
    'android/net/Credentials.java': 'package android.net; public class Credentials {public int getUid(){return 0;}}',
    'android/net/LocalSocket.java': 'package android.net; public class LocalSocket implements java.io.Closeable {public void connect(LocalSocketAddress a)throws java.io.IOException{throw new java.io.IOException("no socket here");}public java.io.InputStream getInputStream()throws java.io.IOException{return null;}public java.io.OutputStream getOutputStream()throws java.io.IOException{return null;}public Credentials getPeerCredentials()throws java.io.IOException{return new Credentials();}public void close()throws java.io.IOException{}}',
    'android/net/LocalServerSocket.java': 'package android.net; public class LocalServerSocket {public LocalServerSocket(String n)throws java.io.IOException{}public LocalSocket accept()throws java.io.IOException{throw new java.io.IOException("no socket here");}}',
    'android/content/res/AssetManager.java': 'package android.content.res; public class AssetManager {public java.io.InputStream open(String name)throws java.io.IOException{return new java.io.FileInputStream(new java.io.File(System.getProperty("vn.assets"),name));}}',
    'android/media/AudioFormat.java': 'package android.media; public class AudioFormat {public static final int CHANNEL_OUT_MONO=4,CHANNEL_OUT_STEREO=12,ENCODING_PCM_16BIT=2;}',
    'android/media/AudioManager.java': 'package android.media; public class AudioManager {public static final int STREAM_MUSIC=3;}',
    'android/media/AudioTrack.java': '''package android.media;
import java.util.concurrent.*;
public class AudioTrack {
 public static final int MODE_STATIC=0,MODE_STREAM=1,STATE_INITIALIZED=1,STATE_NO_STATIC_DATA=2,SUCCESS=0;
 public static volatile AudioTrack current;public final int stream,requested,mode;public int session;
 public static boolean refuseSmall,refuseSession,refuseStatic,freezeHead;
 public volatile boolean playing,written;public int loopStart=-1,loopEnd=-1,loopCount,head;
 public static final java.util.List<AudioTrack> tracks=new CopyOnWriteArrayList<AudioTrack>();
 private boolean initialized;
 public volatile boolean stopped,released;
 public final BlockingQueue<short[]> blocks=new LinkedBlockingQueue<short[]>();
 public final Semaphore next=new Semaphore(0);
 public int rate;public volatile boolean dead;   // dead: this track's position never moves again (the output left it behind)
 public AudioTrack(int s,int r,int c,int e,int b,int mode){stream=s;rate=r;requested=b;this.mode=mode;initialized=!refuseSmall||b>=4096;tracks.add(this);current=this;}
 public AudioTrack(int s,int r,int c,int e,int b,int mode,int ses){this(s,r,c,e,b,mode);session=ses;if(refuseSession)initialized=false;}
 public static int getMinBufferSize(int r,int c,int e){return 4096;}
 public int getState(){return !initialized?0:mode==MODE_STATIC&&!written?STATE_NO_STATIC_DATA:STATE_INITIALIZED;}public void play(){playing=true;}
 public int setLoopPoints(int s,int e,int c){if(mode!=MODE_STATIC||playing||refuseStatic)return -3;loopStart=s;loopEnd=e;loopCount=c;return SUCCESS;}
 public int getPlaybackHeadPosition(){if(!freezeHead&&!dead)head+=256*Math.max(1,rate/11025);return head;}   // a static ring: the mixer plays 256 frames per look
 public int write(short[] pcm,int off,int n){
  if(mode==MODE_STATIC&&!playing){written=true;return n;}   // the ring's first, silent fill
  blocks.add(java.util.Arrays.copyOfRange(pcm,off,off+n));
  try{next.acquire();return n;}catch(InterruptedException stopped){Thread.currentThread().interrupt();return -1;}
 }
 public volatile boolean flushed;public void pause(){}public void flush(){flushed=true;}
 public void stop(){stopped=true;}public void release(){released=true;}
}''',
    'android/os/SystemClock.java': '''package android.os; public class SystemClock {
 public static volatile long now=10000;public static long elapsedRealtime(){return now;}public static long uptimeMillis(){return now;}
 public static void sleep(long ms){try{Thread.sleep(ms);}catch(InterruptedException e){Thread.currentThread().interrupt();}}
}''',
    'android/os/Process.java': 'package android.os; public class Process {public static final int THREAD_PRIORITY_DEFAULT=0,THREAD_PRIORITY_BACKGROUND=10,THREAD_PRIORITY_URGENT_DISPLAY=-8;public static int myTid(){return 1;}public static void setThreadPriority(int p){}public static int myPid(){return 1;}public static int myUid(){return 0;}}',
    'android/os/Debug.java': 'package android.os; public class Debug {public static long threadCpuTimeNanos(){return System.nanoTime();}}',
    'android/os/IBinder.java': 'package android.os; public interface IBinder {boolean transact(int code,Parcel data,Parcel reply,int flags);}',
    'android/os/Binder.java': '''package android.os; public class Binder implements IBinder {
 public static final int INTERFACE_TRANSACTION=1598968902;public void attachInterface(Object owner,String descriptor){}
 public boolean transact(int code,Parcel d,Parcel r,int flags){return onTransact(code,d,r,flags);}
 protected boolean onTransact(int code,Parcel d,Parcel r,int flags){return false;}
}''',
    'android/os/Parcel.java': '''package android.os; public class Parcel {
 public IBinder binder;public int value;public static Parcel obtain(){return new Parcel();}
 public void writeInterfaceToken(String d){}public void enforceInterface(String d){}
 public void writeStrongBinder(IBinder b){binder=b;}public void writeInt(int v){value=v;}
 public int readInt(){return value;}public void writeString(String s){}public void readException(){}public void recycle(){}
}''',
    'android/os/ServiceManager.java': '''package android.os; public class ServiceManager {
 public static volatile IBinder listener;public static boolean available=true;
 public static IBinder getService(String s){return !available?null:new IBinder(){
  public boolean transact(int code,Parcel d,Parcel r,int f){if(code==3)listener=d.binder;else if(code==4)listener=null;return true;}
 };}
 public static void event(int code,int type){IBinder l=listener;if(l!=null){Parcel p=Parcel.obtain();p.writeInt(type);l.transact(code,p,null,1);}}
}''',
    'android/util/Log.java': '''package android.util; public class Log {
 public static volatile String engineStart="",engineSource="";
 public static int i(String a,String b){if(b.startsWith("Engine sound on:"))engineStart=b;if(b.startsWith("Engine sound source:"))engineSource=b;return 0;}public static int w(String a,String b){return 0;}
 public static int w(String a,String b,Throwable t){return 0;}public static int e(String a,String b,Throwable t){return 0;}
}''',
    'com/hkmc/media/MicomAudioManager.java': '''package com.hkmc.media;
import android.os.ServiceManager;
public class MicomAudioManager {
 public static final java.util.List<Integer> starts=new java.util.concurrent.CopyOnWriteArrayList<Integer>();
 public static final java.util.List<Integer> ends=new java.util.concurrent.CopyOnWriteArrayList<Integer>();
 public static boolean allow=true,dropSettings,denyGroup,resetOnStart,badIdentity;
 public static int allocated=0x44,created,configured,startPosition=-9;
 public static volatile int audioMode=-1;public static volatile long slow;public int getAudioMode(){if(slow>0)try{Thread.sleep(slow);}catch(InterruptedException e){}return audioMode;}
 public static StreamTypeParameter state;
 public MicomAudioManager(android.content.Context c){}
 public int createStreamType(String owner,int channel,int type){
  created++;if(channel!=4||type!=1000)throw new AssertionError("private alert request");
  state=new StreamTypeParameter();state.name=owner;return allocated;
 }
 public StreamTypeParameter getStreamTypeParameter(int type){
  if(type!=allocated)throw new AssertionError("only read own channel");
  StreamTypeParameter p=state.copy();if(badIdentity)p.name="another-app";return p;
 }
 public void setStreamTypeParameter(int type,StreamTypeParameter p){
  if(type<0x44||type!=allocated)throw new AssertionError("do not modify a built-in source");
  configured++;if(!dropSettings)state=p.copy();
 }
 public boolean setStreamTypeVolumeGroup(int type,int group){
  if(type!=allocated||group!=0x26)throw new AssertionError("V141 voice guidance group");
  if(denyGroup)return false;state.volumeGroup=group;return true;
 }
 public boolean startAudio(int type){
  starts.add(type);if(type!=allocated&&type!=0x41)throw new AssertionError("only our channel, or route 0's alarm path");
  if(type==allocated)startPosition=state.position;   // startAudioImplTTS reads the position here
  if(!allow)return false;if(resetOnStart&&type==allocated){state.priority=1;state.position=-1;}event(true,type);return true;
 }
 public boolean endAudio(int type){
  if(type!=allocated&&type!=0x41)throw new AssertionError("never close music or another source");
  ends.add(type);event(false,type);return true;
 }
 public static void event(boolean start,int type){ServiceManager.event(start?0x20:0x21,type);}
}''',
    'com/hkmc/media/StreamTypeParameter.java': '''package com.hkmc.media;
public class StreamTypeParameter {
 public String name;public int channel=4,type=0x3c,group=0x32,priority=1,volumeGroup=-1,position=-1;
 public boolean muteMain;
 public StreamTypeParameter copy(){StreamTypeParameter p=new StreamTypeParameter();p.name=name;p.channel=channel;p.type=type;p.group=group;p.priority=priority;p.volumeGroup=volumeGroup;p.muteMain=muteMain;p.position=position;return p;}
 public int getSoundPosition(){return position;}public void setSoundPosition(int p){position=p;}
 public String getName(){return name;}public int getChannel(){return channel;}public int getType(){return type;}
 public int getTypeGroup(){return group;}public int getVolumeGroup(){return volumeGroup;}
 public int getSoundPriority(){return priority;}public boolean isMuteMain(){return muteMain;}
 public void setSoundPriority(int p){priority=p;}public void setMuteMain(boolean m){muteMain=m;}
}''',
    'android/os/Environment.java': 'package android.os; public class Environment {public static java.io.File getExternalStorageDirectory(){return new java.io.File(System.getProperty("java.io.tmpdir"),"vn-engine-mix-sdcard");}}',
    'com/veloster/vehicle/SettingsLayout.java': 'package com.veloster.vehicle; public class SettingsLayout {public static final int SOUND_MYCAR=18,SOUND_CALM=19,USER_V6=24;public static boolean TRIAL_SOUNDS=true;}',
    'com/veloster/vehicle/SynthSet.java': 'package com.veloster.vehicle; public class SynthSet {public static final class Row {public int at;}static final int OLD=0,A=1,B=2,LOOP=0,PHYS=2;static final Row KIND=new Row();static final Row BASS=KIND,PEDAL=KIND;static final int[] BASS_HZ={0};static final double[] PEDAL_BY={0,0,0};static final Row[] ROWS={KIND};static final String[] B_ENGINES={};static int[] read(java.util.Map<String,?> m){return new int[1];}static Row engine(int k){return KIND;}static double[] params(int[] v){return new double[0];}}',   # 기존 소리: the old sounds only (tests/native and SynthSetTest have the new ones)
    'com/veloster/vehicle/EnginePackIn.java': 'package com.veloster.vehicle; public class EnginePackIn {public static volatile int gen;}',
    'com/veloster/vehicle/ShiftGuide.java': '''package com.veloster.vehicle; public class ShiftGuide {
 public static class Beep {public static final int MAX_VOL=300;public static float soft(float x){return Math.max(-1,Math.min(1,x));}}
}''',
    'com/veloster/vehicle/VehicleProfile.java': '''package com.veloster.vehicle; public class VehicleProfile {
 public enum Trans {DCT,MT,AT,IVT}public enum Fuel {PETROL,DIESEL}public float redline=6500;public Trans trans=Trans.DCT;public Fuel fuel=Fuel.PETROL;
 private static final VehicleProfile[][] ALL=new VehicleProfile[16][16];   // one per kind, as the real of() (no new object per call)
 public static VehicleProfile of(Fuel f,Trans t){VehicleProfile p=ALL[f.ordinal()][t.ordinal()];if(p==null){p=new VehicleProfile();p.fuel=f;p.trans=t;ALL[f.ordinal()][t.ordinal()]=p;}return p;}
}''',
    'com/veloster/vehicle/Telemetry.java': '''package com.veloster.vehicle; public class Telemetry {
 public static final int BOOST=17,GEAR_SELECTOR=30,PARK_BRAKE=35,BRAKE_SWITCH=43;public static final long FAST_STALE_MS=2500;
 public static class Sample {public boolean valid=true;public float value;public long ageMs;Sample(float f){value=f;}
  public Sample(float v,boolean ok,boolean diff,boolean seen,boolean old,long age){value=v;valid=ok;ageMs=age;}public long age(long at){return ageMs;}}
 private final VehicleProfile p=new VehicleProfile();public VehicleProfile profile(){return p;}
 public static volatile boolean rpmOn=true;public static volatile float rpm=2500,kph=60;
 public Sample sample(int i,long now){if(i==0&&!rpmOn)return new Sample(0,false,false,false,true,Long.MAX_VALUE);return new Sample(i==0?rpm:i==9?40:i==7?kph:i==BOOST?.5f:3);}
}''',
}

HARNESS = '''package com.veloster.vehicle;
import android.media.AudioTrack;import android.os.*;import android.content.Context;
import com.hkmc.media.MicomAudioManager;import java.util.concurrent.TimeUnit;
public class EngineMixRuntime {
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
 static int cases;
 static void reset(){
  check(ServiceManager.listener==null,"listener released");AudioTrack.current=null;
  AudioTrack.tracks.clear();AudioTrack.refuseSmall=AudioTrack.refuseSession=AudioTrack.refuseStatic=AudioTrack.freezeHead=false;EngineSound.ringRefused=false;EngineSound.ringLead=EngineSound.RING_AHEAD;android.util.Log.engineStart="";
  MicomAudioManager.starts.clear();MicomAudioManager.ends.clear();MicomAudioManager.allow=true;
  MicomAudioManager.dropSettings=MicomAudioManager.denyGroup=MicomAudioManager.resetOnStart=MicomAudioManager.badIdentity=false;
  MicomAudioManager.allocated=0x44;MicomAudioManager.created=MicomAudioManager.configured=0;MicomAudioManager.state=null;MicomAudioManager.startPosition=-9;
  EngineSound.place=EngineSound.PLACE_ALL;MicomAudioManager.audioMode=-1;android.util.Log.engineSource="";
  ServiceManager.available=true;SystemClock.now+=10000;
 }
 static AudioTrack track(int n)throws Exception{
  long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);
  while(AudioTrack.tracks.size()<n&&System.nanoTime()<until)Thread.sleep(1);
  check(AudioTrack.current!=null,"worker made a track");return AudioTrack.current;
 }
 static short[] block(AudioTrack t)throws Exception{short[] p=t.blocks.poll(2,TimeUnit.SECONDS);check(p!=null,"worker wrote PCM");return p;}
 static short[] next(AudioTrack t,long ms)throws Exception{SystemClock.now+=ms;t.next.release();return block(t);}
 static boolean audible(short[] pcm){for(short p:pcm)if(p!=0)return true;return false;}
 static EngineSound sound(){EngineSound s=new EngineSound(new Context(),new Telemetry());s.volume(70);return s;}
 /** Past the start's silence and fade-in (EngineSound.START_SILENCE_MS + FADE_IN_MS): the first block heard. */
 static short[] heard(AudioTrack t)throws Exception{for(int k=0;k<40;k++){short[] p=next(t,50);if(audible(p))return p;}return new short[0];}
 /** play(-1) returns at once; the old thread fades out and drains on its own (writes go on until the track stops). */
 static void stop(EngineSound sound,AudioTrack t)throws Exception{sound.play(-1);pump(t);}
 static void pump(AudioTrack t)throws Exception{long until=System.nanoTime()+3000000000L;while(!(t.stopped&&t.released)&&System.nanoTime()<until){t.next.release();Thread.sleep(1);}}
 /** The last write before the stop: zeros (a stream: all of it; the ring: all the head reaches after the fade). */
 static boolean endsSilent(AudioTrack t){short[] last=null;for(short[] p:t.blocks)last=p;if(last==null)return true;int z=0;for(short v:last)if(v==0)z++;return t.mode==AudioTrack.MODE_STATIC?z>=last.length/2:z==last.length;}
 static void closed(EngineSound sound,AudioTrack t)throws Exception{stop(sound,t);check(t.stopped&&t.released,"track closed");check(endsSilent(t),"ends on silence");cases++;}
 static void mix()throws Exception{
  check(EngineSound.MIX==SettingsLayoutRoutes.N,"the mix has no route name: 기본 opens it by 소리 위치");
  for(int mode:new int[]{SoundYield.OFF,SoundYield.DUCK,SoundYield.STOP}){
   reset();EngineSound.yieldMode=mode;EngineSound sound=sound();
   sound.play(EngineSound.MIX);AudioTrack t=track(1);block(t);short[] pcm=next(t,50);
   check(t.stream==5&&t.requested==2048&&pcm.length==256,"notification output, 2048 B, blocks of 256");
   check(android.util.Log.engineStart.contains("ahead 116 ms"),"about 116 ms ahead: "+android.util.Log.engineStart);
   check(MicomAudioManager.starts.size()==1&&MicomAudioManager.starts.get(0)==0x44,"our channel only, mode="+mode);
   check(MicomAudioManager.state.priority==3&&!MicomAudioManager.state.muteMain&&MicomAudioManager.state.volumeGroup==0x26,"same mix, voice guidance volume");
   check(MicomAudioManager.startPosition==6&&MicomAudioManager.state.position==6,"every speaker before and after the start");
   check(android.util.Log.engineStart.contains("position 6 0x207 mode 5"),"the log says the position and mode: "+android.util.Log.engineStart);
   check(audible(heard(t)),"our own callbacks do not silence it, mode="+mode);
   next(t,50);check(MicomAudioManager.starts.size()==1,"opened once");
   closed(sound,t);check(MicomAudioManager.ends.size()==1&&MicomAudioManager.ends.get(0)==0x44,"closes our channel once");
  }
 }
 static void foreign()throws Exception{
  for(int mode:new int[]{SoundYield.OFF,SoundYield.DUCK,SoundYield.STOP}){
   reset();EngineSound.yieldMode=mode;EngineSound sound=sound();
   sound.play(EngineSound.MIX);AudioTrack t=track(1);block(t);next(t,50);
   SystemClock.now+=1500;MicomAudioManager.event(true,0x44);   // someone else started our type
   next(t,200);closed(sound,t);
   check(!MicomAudioManager.ends.contains(0x41),"never the alarm path, mode="+mode);
  }
 }
 /** Not usable here: back to route 0 (the alarm path as before), nothing of the mix opened or closed. */
 static void fallback()throws Exception{
  for(int fault=0;fault<6;fault++){
   reset();EngineSound.yieldMode=SoundYield.OFF;
   if(fault==0)MicomAudioManager.allocated=3;
   if(fault==1)MicomAudioManager.allocated=-1;
   if(fault==2)MicomAudioManager.dropSettings=true;
   if(fault==3)MicomAudioManager.denyGroup=true;
   if(fault==4)MicomAudioManager.badIdentity=true;
   if(fault==5)ServiceManager.available=false;
   EngineSound sound=sound();sound.play(EngineSound.MIX);AudioTrack t=track(1);block(t);next(t,50);
   check(t.stream==12,"route 0's navi stream, fault="+fault);
   check(MicomAudioManager.starts.size()==1&&MicomAudioManager.starts.get(0)==0x41,"the alarm path once, fault="+fault);
   if(fault<2)check(MicomAudioManager.configured==0,"a bad id is never configured");
   closed(sound,t);check(!MicomAudioManager.ends.contains(0x44),"our channel never closed when not ours, fault="+fault);
  }
 }
 static void lostIdentity()throws Exception{
  reset();EngineAudioRoute r=EngineAudioRoute.prepare(new Context(),EngineAudioRoute.ALL);check(r!=null&&r.start(),"route opened");
  MicomAudioManager.badIdentity=true;r.close();
  check(MicomAudioManager.ends.isEmpty(),"a changed owner is never closed");cases++;
 }
 static void bufferRefused()throws Exception{
  reset();EngineSound.yieldMode=SoundYield.OFF;AudioTrack.refuseSmall=true;
  EngineSound sound=sound();sound.play(EngineSound.MIX);AudioTrack t=track(2);block(t);check(audible(heard(t)),"plays");
  check(AudioTrack.tracks.size()==2&&AudioTrack.tracks.get(0).released&&t.requested==4096,"refused: the minimum once");
  closed(sound,t);check(MicomAudioManager.starts.size()==1&&MicomAudioManager.ends.size()==1,"own channel once");
 }
 static void legacyRoute0()throws Exception{
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_FRONT;EngineSound sound=sound();sound.play(0);AudioTrack t=track(1);block(t);next(t,50);
  check(t.stream==12&&t.requested==4096&&MicomAudioManager.created==0,"앞: route 0 as before, no private channel");
  check(android.util.Log.engineStart.contains("position 3 (firmware) 0x207 mode 3"),"앞 logged: "+android.util.Log.engineStart);
  closed(sound,t);
 }
 /** 소리 위치 전체 · 뒤 on 기본 (route 0): our own channel with the position set before startAudio, set again after it. */
 static void places()throws Exception{
  int[][] cases={{EngineSound.PLACE_ALL,6,5},{EngineSound.PLACE_REAR,4,4}};
  for(int[] c:cases)for(boolean reset:new boolean[]{false,true}){
   reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=c[0];MicomAudioManager.resetOnStart=reset;EngineSound sound=sound();
   sound.play(0);AudioTrack t=track(1);block(t);check(audible(heard(t)),"plays, place="+c[0]);
   check(t.stream==5&&MicomAudioManager.starts.size()==1&&MicomAudioManager.starts.get(0)==0x44,"our channel, not the alarm path, place="+c[0]);
   check(MicomAudioManager.startPosition==c[1],"position "+c[1]+" when startAudio reads it");
   check(MicomAudioManager.state.position==c[1]&&MicomAudioManager.state.priority==3,"set again after a start that reset it="+reset);
   check(android.util.Log.engineStart.contains("position "+c[1]+" 0x207 mode "+c[2]),"logged: "+android.util.Log.engineStart);
   check(sound.route()==0,"the beep still rides on it (mixPath)");
   closed(sound,t);check(MicomAudioManager.ends.size()==1&&MicomAudioManager.ends.get(0)==0x44,"closes our channel");
  }
  // not usable: 기본 falls back to the alarm path as before
  reset();EngineSound.yieldMode=SoundYield.OFF;MicomAudioManager.allocated=-1;EngineSound sound=sound();
  sound.play(0);AudioTrack t=track(1);block(t);next(t,50);
  check(t.stream==12&&MicomAudioManager.starts.size()==1&&MicomAudioManager.starts.get(0)==0x41,"전체 not usable: the alarm path");
  closed(sound,t);
 }
 /** 자동 (소스 따라): a source the Android main output carries gets our track on its session (music stream, no micom call);
  *  any other source route 0. A source change swaps the output inside the thread: the new track first, the old one cut. */
 static void auto()throws Exception{
  check(EngineSound.sourceSession(9)==11&&EngineSound.sourceSession(25)==12&&EngineSound.sourceSession(18)==10&&EngineSound.sourceSession(10)==22
   &&EngineSound.sourceSession(23)==21&&EngineSound.sourceSession(14)==13&&EngineSound.sourceSession(1)==0&&EngineSound.sourceSession(-1)==0,"source sessions");
  for(int mode:new int[]{SoundYield.OFF,SoundYield.DUCK}){
   reset();EngineSound.yieldMode=mode;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=2;EngineSound sound=sound();
   sound.play(0);AudioTrack a=track(1);block(a);next(a,50);
   check(a.stream==12&&a.session==0&&MicomAudioManager.created==0,"radio: route 0, mode="+mode);
   check(android.util.Log.engineSource.contains("mode 2 (radio) session 0 -> route 0"),"logged: "+android.util.Log.engineSource);
   if(mode==SoundYield.OFF)check(MicomAudioManager.starts.size()==1&&MicomAudioManager.starts.get(0)==0x41,"the alarm path");
   MicomAudioManager.audioMode=9;Thread.sleep(100);a.next.release(100);
   AudioTrack b=track(2);check(b!=a,"a new track");block(b);check(audible(heard(b))||mode!=SoundYield.OFF,"plays on the source's session");
   check(b.stream==3&&b.session==11,"USB: music stream on session 11, mode="+mode);
   check(a.stopped&&a.released&&!a.flushed&&endsSilent(a),"the old track faded out to silence, then stopped");
   check(android.util.Log.engineSource.contains("mode 9 (USB) session 11 -> route 5"),"logged: "+android.util.Log.engineSource);
   check(android.util.Log.engineStart.contains("session 11"),"start logged: "+android.util.Log.engineStart);
   if(mode==SoundYield.OFF)check(MicomAudioManager.ends.size()==1&&MicomAudioManager.ends.get(0)==0x41&&MicomAudioManager.starts.size()==1,"route 0's path closed, nothing opened for USB");
   next(b,50);check(AudioTrack.tracks.size()==2,"same source: no swap");
   MicomAudioManager.audioMode=2;Thread.sleep(100);b.next.release(100);
   AudioTrack c=track(3);block(c);next(c,50);
   check(c.stream==12&&c.session==0&&b.released,"radio: back to route 0, mode="+mode);
   closed(sound,c);
  }
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=25;EngineSound sound=sound();
  sound.play(0);AudioTrack t=track(1);block(t);check(audible(heard(t)),"plays");
  check(t.stream==3&&t.session==12&&MicomAudioManager.starts.isEmpty()&&MicomAudioManager.created==0,"USB video from the start: session 12, no micom call");
  closed(sound,t);check(MicomAudioManager.ends.isEmpty(),"nothing closed that was not opened");
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=14;sound=sound();
  sound.play(0);t=track(1);block(t);check(audible(heard(t)),"plays");
  check(t.stream==3&&t.session==13&&MicomAudioManager.starts.isEmpty()&&MicomAudioManager.created==0,"bluetooth: session 13, no micom call");
  check(android.util.Log.engineSource.contains("mode 14 (bluetooth) session 13 -> route 5"),"logged: "+android.util.Log.engineSource);
  closed(sound,t);
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=14;AudioTrack.refuseSession=true;sound=sound();
  sound.play(0);t=track(2);block(t);check(audible(heard(t)),"plays");
  check(t.stream==12&&t.session==0&&MicomAudioManager.starts.size()==1&&MicomAudioManager.starts.get(0)==0x41,"session refused (the ring, no stream tried): route 0 (front)");
  check(!EngineSound.ringRefused,"a refused session is not the ring's fault");
  closed(sound,t);
  slowSource();
  ring();
 }
 /** The source's question takes 700 ms (system_server collecting its garbage): the sound goes on without a pause, and the change is still followed. */
 static void slowSource()throws Exception{
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=2;EngineSound sound=sound();
  sound.play(0);AudioTrack t=track(1);block(t);MicomAudioManager.slow=700;long most=0,end=System.nanoTime()+1600000000L;int n=0;
  while(System.nanoTime()<end){SystemClock.now+=50;long t0=System.nanoTime();next(t,100);most=Math.max(most,(System.nanoTime()-t0)/1000000);n++;Thread.sleep(5);}
  check(most<350,"the longest wait for a block while the source is asked: "+most+" ms");
  MicomAudioManager.audioMode=9;Thread.sleep(1600);t.next.release(100);AudioTrack b=track(2);MicomAudioManager.slow=0;
  check(b!=t&&b.session==11,"the change followed");closed(sound,b);
  System.out.println("slow source: "+n+" blocks, the longest wait "+most+" ms");
 }
 /** 자동 on a source's session: a static track looping over RING (the mixer never waits for it, so the music never stops
  *  with it), filled ahead of the play position, the tone (SourceTone) never past its ceiling; a ring that never moves or is
  *  refused: route 0, never a stream on the session (it starved the BT music, owner 12-21); one that stops after running: waits. */
 static void ring()throws Exception{
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=14;EngineSound sound=sound();
  sound.play(0);AudioTrack t=track(1);short[] b=block(t);int peak=0;boolean any=false;
  for(int k=0;k<12;k++){for(short v:b){peak=Math.max(peak,Math.abs(v));any|=v!=0;}b=next(t,50);}
  check(t.mode==AudioTrack.MODE_STATIC&&t.requested==EngineSound.RING*2&&t.loopStart==0&&t.loopEnd==EngineSound.RING&&t.loopCount==-1,"a static track looping over the ring");
  check(b.length==EngineSound.RING&&t.session==13&&MicomAudioManager.starts.isEmpty(),"the whole ring on session 13, no micom call");
  check(any&&peak<=SourceTone.CEIL*32000+1,"audible, never past the tone's ceiling: "+peak);
  check(android.util.Log.engineStart.contains("session 13 (source's) ring "+EngineSound.RING+" lead 2048 tone"),"logged: "+android.util.Log.engineStart);
  closed(sound,t);
  // the hidden lead (engine_sound_lead): the ring is kept that far ahead
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=14;EngineSound.ringLead=1024;sound=sound();
  sound.play(0);t=track(1);block(t);for(int k=0;k<6;k++)next(t,50);
  check(android.util.Log.engineStart.contains("ring "+EngineSound.RING+" lead 1024 tone"),"lead 1024 logged: "+android.util.Log.engineStart);
  closed(sound,t);
  // the ring's own arithmetic: played frames stay (a late writer leaves the last loop's sound, not a hole); run past: late, writing again just ahead
  int n=EngineSound.RING;EngineSound.Ring g=new EngineSound.Ring(n);short[] ones=new short[512];java.util.Arrays.fill(ones,(short)7);
  g.put(ones,512);check(g.ahead(0,512)==512,"512 ahead");
  check(g.ahead(300,512)==212&&g.pcm[299]==7&&g.pcm[300]==7,"played frames kept");
  check(g.ahead(n+1000,512)==1024&&g.late==1&&g.w==2024&&g.pcm[511]==7,"run past: late, write RESTART ahead of it, the old sound kept");
  g.put(ones,512);check(g.ahead(1100,512)==1436&&g.late==1,"back on time");cases++;
  // the ring's seams (owner 12-22 "탁"): the track runs past our end into the sound of a loop ago, then we write again
  // ahead of it. With a glide, no step between neighbours bigger than a smooth signal makes; without, the full jump.
  EngineSound.lateOld=true;   // the hidden old way; the new one: late()
  for(int fade:new int[]{0,88}){EngineSound.ringFade=fade;EngineSound.Ring r=new EngineSound.Ring(4096);
      java.util.Arrays.fill(r.pcm,(short)-20000);   // a loop ago: low
      short[] hi=new short[512];java.util.Arrays.fill(hi,(short)20000);r.put(hi,512);   // our sound: high, ends at 512
      int step=0;for(int i=1;i<1024;i++)step=Math.max(step,Math.abs(r.pcm[i]-r.pcm[i-1]));   // the track plays on past 512
      check(fade==0?step==40000:step<=40000/88+1,"ring end step "+step+" fade "+fade);
      r.ahead(1000,512);check(r.fresh,"late seen");r.put(hi,512);   // late: we write again from 2024, the track plays old to there
      step=0;for(int i=1000;i<2600;i++)step=Math.max(step,Math.abs(r.pcm[i]-r.pcm[i-1]));
      check(fade==0?step==40000:step<=40000/88+1,"ring resume step "+step+" fade "+fade);}
  EngineSound.ringFade=0;EngineSound.lateOld=false;cases++;
  // the hidden auto lead (engine_sound_lead_auto, owner 12-22): a late raises the lead x1.25 up to LEAD_MAX, each calm 10 s takes
  // 128 back toward the owner's pick; lowering never reads as a late; off: the pick, as before
  {EngineSound.ringLead=1536;EngineSound.leadAuto=true;EngineSound.Ring r=new EngineSound.Ring(EngineSound.RING);long up=1000;
   check(r.lead(up)==1536,"starts at the pick");
   r.w=0;r.ahead(5000,512);up+=100;check(r.late==1&&r.lead(up)==1920,"late: x1.25 "+r.lead);
   for(int k=0;k<8;k++){r.w=0;r.ahead(9000,512);}check(r.lead(up)==EngineSound.LEAD_MAX,"capped at "+EngineSound.LEAD_MAX+": "+r.lead);
   up+=9999;check(r.lead(up)==4096,"no step before 10 s calm");up+=1;check(r.lead(up)==4096-128,"one step after 10 s calm");
   up+=5000;check(r.lead(up)==3968,"not again within 10 s");
   r.w=(r.head+3968+512)%EngineSound.RING;up+=5000;int l=r.lead(up);check(l==3840&&r.ahead(r.head,512)==3968+512&&r.late==9,"a step down: the old fill is no late");
   r.w=0;r.ahead(15000,512);up+=1;check(r.lead(up)==4096,"late again: up from 3840, capped");
   up+=9000;check(r.lead(up)==4096,"the new late restarts the calm");
   for(int k=0;k<40;k++){up+=10000;r.lead(up);}check(r.lead(up)==1536,"back to the pick, no lower: "+r.lead);
   EngineSound.leadAuto=false;r.w=0;r.ahead(5000,512);check(r.lead(up)==1536,"off: the pick, lates or not");
   EngineSound.leadAuto=true;EngineSound.ringLead=2048;check(r.lead(up)==2048,"the pick raised past it: the pick");
   EngineSound.leadAuto=false;EngineSound.ringLead=EngineSound.RING_AHEAD;
   
   // a synthesizer's ring (stereo, 1 s): the lead goes up by itself; away longer than the ring is a late whatever the position says
   EngineSound.Ring q=new EngineSound.Ring(EngineSound.SYNTH_RING*8,8,2);q.look(1000);q.w=2048*8;check(q.lead(1000)==2048&&q.ahead(0,4096)==2048*8&&q.late==0,"starts as the old sounds");
   q.look(2000);q.ahead(0,4096);check(q.late==1&&q.lead(2000)==2560&&q.w==8192,"a second away, the head where it was: late, "+q.w);q.look(2050);q.ahead(800,4096);check(q.late==1,"once");cases++;}
  // the position never moves: route 0 (front), not a stream on the session
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=14;AudioTrack.freezeHead=true;sound=sound();
  sound.play(0);t=track(1);block(t);SystemClock.now+=EngineSound.RING_STILL_MS+100;t.next.release();
  AudioTrack s2=track(2);block(s2);
  next(s2,50);check(s2.mode==AudioTrack.MODE_STREAM&&s2.session==0&&s2.stream==12&&!t.released&&!EngineSound.ringRefused&&MicomAudioManager.starts.get(0)==0x41,"a ring that never moved: route 0, the silent ring kept to see the output wake");
  SystemClock.now+=60000;for(int k=0;k<4;k++)next(s2,50);
  check(!s2.released&&!EngineSound.onMusic,"and it stays there while the output sleeps");
  closed(sound,s2);
  // it ran, then stops (the output's, e.g. the music paused): the same ring waits
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=14;sound=sound();
  sound.play(0);t=track(1);block(t);next(t,50);next(t,50);AudioTrack.freezeHead=true;SystemClock.now+=EngineSound.RING_STILL_MS+100;
  Thread.sleep(300);SystemClock.now+=EngineSound.RING_STILL_MS+100;Thread.sleep(300);AudioTrack.freezeHead=false;next(t,50);
  check(AudioTrack.tracks.size()==1&&!t.released&&!EngineSound.ringRefused,"a ring that stopped after running: kept");
  closed(sound,t);
  // refused by the firmware: route 0 from the start
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=14;AudioTrack.refuseStatic=true;sound=sound();
  sound.play(0);t=track(2);block(t);check(audible(heard(t)),"plays");
  check(t.mode==AudioTrack.MODE_STREAM&&t.session==0&&t.stream==12&&AudioTrack.tracks.get(0).released&&MicomAudioManager.starts.get(0)==0x41,"ring refused: route 0");
  closed(sound,t);
 }
 static EngineSound.Val val(SoundLink.Fed f,int sig,long now){EngineSound.Val v=new EngineSound.Val();f.sample(sig,now,v);return v;}
 static void permits(AudioTrack t,java.util.concurrent.Callable<Boolean> until)throws Exception{long end=System.nanoTime()+3000000000L;while(!until.call()&&System.nanoTime()<end){t.next.release();Thread.sleep(1);}}
 /** The ring stood after running and its track never moves again (owner 12-22, test-1222g: the music came back,
  *  ours not, until 엔진음 off and on): after STILL_REOPEN_MS a new track on the same session, which plays once it moves. */
 static void reopen()throws Exception{
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=14;EngineSound sound=sound();
  sound.play(0);final AudioTrack t=track(1);block(t);next(t,50);next(t,50);t.dead=true;t.next.release(20);
  SystemClock.now+=EngineSound.RING_STILL_MS+100;Thread.sleep(300);
  check(AudioTrack.tracks.size()==1&&!t.released,"it waits first");
  SystemClock.now+=EngineSound.STILL_REOPEN_MS;
  permits(t,new java.util.concurrent.Callable<Boolean>(){public Boolean call(){return AudioTrack.tracks.size()>=2&&t.released;}});
  AudioTrack t2=AudioTrack.tracks.get(1);
  check(t.released&&t2.mode==AudioTrack.MODE_STATIC&&t2.session==13&&!EngineSound.ringRefused,"a new ring track on the session, the old one let go");
  check(audible(heard(t2)),"and the sound comes back on it");
  closed(sound,t2);
 }
 /** 튐 기록 (owner 12-22): a step between neighbours the head plays, bigger than 1.5 x the last second's biggest and 1000, is
  *  recorded with its kind, rpm and limiter gain; a smooth sound none; the seams of a late too. */
 static void clicks()throws Exception{
  EngineSound.Ring r=new EngineSound.Ring(8192);short[] b=new short[512];r.rpm=700;
  for(int k=0;k<30;k++){for(int i=0;i<512;i++)b[i]=(short)(3000*Math.sin((k*512+i)*.05));r.put(b,512);}
  check(r.clicks.put==0,"a smooth sound: none ("+r.clicks.put+")");
  for(int i=0;i<512;i++)b[i]=(short)(3000*Math.sin((30*512+i)*.05)+(i>=200?9000:0));float[] g=new float[512];java.util.Arrays.fill(g,.5f);r.gain=g;r.put(b,512);
  check(r.clicks.put==1&&r.clicks.kind[0]==EngineSound.Clicks.OWN&&r.clicks.step[0]>8500&&r.clicks.rpm[0]==700&&r.clicks.gain[0]==50,"a step: one click, its size, rpm, gain");
  EngineSound.lateOld=true;r=new EngineSound.Ring(4096);java.util.Arrays.fill(r.pcm,(short)-20000);short[] hi=new short[512];java.util.Arrays.fill(hi,(short)20000);
  r.put(hi,512);r.ahead(1000,512);r.put(hi,512);
  check(r.clicks.put==3&&r.clicks.kind[0]==EngineSound.Clicks.OWN&&r.clicks.kind[1]==EngineSound.Clicks.OUT&&r.clicks.kind[2]==EngineSound.Clicks.IN&&r.clicks.step[1]==40000&&r.clicks.step[2]==40000,
   "into the old sound, the seam out at the late, the seam in after it: "+r.clicks.put);
  for(int k=0;k<200;k++){java.util.Arrays.fill(hi,(short)(k%2==0?20000:-20000));r.put(hi,512);}
  check(r.clicks.put-r.clicks.got==EngineSound.Clicks.N&&r.clicks.lost>0,"full: dropped and counted, never past its arrays");EngineSound.lateOld=false;
  cases++;
 }
 static void up(EngineSound.Up4 u,float[] f,short[] o){float[] b=new float[512];short[] q=new short[2048];   // in blocks, as run() does
  for(int i=0;i<f.length;i+=512){System.arraycopy(f,i,b,0,512);u.run(b,512,q);System.arraycopy(q,0,o,i*4,2048);}}
 /** engine_sound_ring44 (owner 12-22): 자동's ring at 44.1 kHz (Up4 from 11.025), live both ways over a fade. */
 static void ring44()throws Exception{
  float[] f=new float[4096];short[] o=new short[4096*4];EngineSound.Up4 u=new EngineSound.Up4();
  java.util.Arrays.fill(f,.5f);up(u,f,o);check(Math.abs(o[o.length-1]-16000)<=1,"a level stays: "+o[o.length-1]);
  for(int i=0;i<f.length;i++)f[i]=(float)(.8*Math.sin(2*Math.PI*1000*i/11025.0));up(u,f,o);double err=0;
  for(int m=400;m<o.length;m++)err=Math.max(err,Math.abs(o[m]/32000.0-.8*Math.sin(2*Math.PI*1000*(m-15.5)/44100.0)));
  check(err<.02,"1 kHz through it, max error "+err);
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=14;EngineSound.ring44=true;EngineSound sound=sound();
  sound.play(0);final AudioTrack t=track(1);block(t);short[] b=heard(t);
  check(t.rate==44100&&t.requested==EngineSound.RING*4*2&&t.loopEnd==EngineSound.RING*4&&b.length==EngineSound.RING*4&&t.session==13,"the ring at 44.1 kHz on the session");
  check(android.util.Log.engineStart.contains("ring "+EngineSound.RING*4+" at 44100 Hz lead 2048"),"logged: "+android.util.Log.engineStart);
  EngineSound.ring44=false;
  permits(t,new java.util.concurrent.Callable<Boolean>(){public Boolean call(){return AudioTrack.tracks.size()>=2;}});
  AudioTrack t2=AudioTrack.tracks.get(1);check(t.released&&endsSilent(t)&&t2.rate==11025&&t2.requested==EngineSound.RING*2&&t2.session==13,"set back: the 11.025 ring, after the old one faded out");
  check(audible(heard(t2)),"plays");
  closed(sound,t2);cases++;
 }
 /** engine_sound_smooth (owner 12-22 "아이들 소리를 좀 부드럽게"): at and above 1000 rpm the same bytes; at idle the limiter's
  *  gain swings less per firing. */
 static double[] idle(int rpm,double amount){
  EngineSynth y=new EngineSynth(EngineSynth.RATE,EngineSynth.voice(0,0));SourceTone t=new SourceTone(EngineSynth.RATE,30,false,0);EngineSound.Smooth sm=new EngineSound.Smooth();
  float[] b=new float[512];double sum=0,lo=1,hi=0;int n=0,k=0,per=(int)(120.0/rpm/4*EngineSynth.RATE);long hash=17;
  for(int blk=0;blk<120;blk++){y.set(rpm,0,-.6,1,true);y.render(b,0,512,1);if(blk>=40)sm.run(b,512,y.rpmForTest(),amount,t);t.process(b,0,512);
   if(blk>=60)for(int i=0;i<512;i++){hash=hash*31+Float.floatToIntBits(b[i]);lo=Math.min(lo,t.gain[i]);hi=Math.max(hi,t.gain[i]);if(++k==per){sum+=hi-lo;n++;lo=1;hi=0;k=0;}}}
  return new double[]{hash,sum/n};
 }
 static void smooth()throws Exception{
  for(int rpm:new int[]{1000,1500,3000})check(idle(rpm,0)[0]==idle(rpm,1)[0],"from 1000 rpm up: the same bytes ("+rpm+")");
  double[] a=idle(650,0),b=idle(650,1);check(a[0]!=b[0]&&b[1]<a[1]*.6,"at 650 rpm the gain swings less per firing: "+a[1]+" -> "+b[1]);
  cases++;
 }
 /** 늦을 때 이어지는 소리 (owner 12-22 "가속할 때 어색해"): the ring driven as run() does, one late of over ms at the 80th block;
  *  what the head played, from our end (0) to where we go on ([0]). fast: revving 1500 rpm on at 900 rpm/s. */
 static int[] late(boolean old,int up,int over,boolean rev,short[] played,int[] seam){
  EngineSound.lateOld=old;EngineSound.ringLead=1536;int n=EngineSound.RING*up,u=512*up,head=0,w=0;EngineSound.Ring g=new EngineSound.Ring(n,up);short[] b=new short[u];double ph=0;
  for(int k=0;head<played.length;k++){
   int to=k==80?w+over*EngineSynth.RATE*up/1000:Math.max(head,w-1536*up+60*up);if(k==80)seam[0]=w;
   while(head<to&&head<played.length){played[head]=g.pcm[head%n];head++;}
   long l=g.late;int a=g.ahead(head%n,u);if(g.late!=l){w=head+a;seam[1]=w;}
   double rpm=1500;for(int i=0;i<u;i++){rpm=1500+(rev?900*(w+i)/(double)(EngineSynth.RATE*up):0);ph+=2*Math.PI*rpm/30/(EngineSynth.RATE*up);b[i]=(short)(8000*Math.sin(ph)+3000*Math.sin(ph/2));}   // firings, and half as often
   g.rpm=rpm;g.put(b,u);w+=u;}
  EngineSound.lateOld=false;EngineSound.ringLead=EngineSound.RING_AHEAD;return new int[]{(int)g.late,g.clicks.put};
 }
 static double cross(short[] p,int a,int b){int n=0;for(int i=a+1;i<b;i++)if(p[i-1]<0&&p[i]>=0)n++;return n;}
 static void late()throws Exception{
  for(int up:new int[]{1,4})for(boolean rev:new boolean[]{false,true})for(int over:new int[]{20,60,150,400}){
   short[] p=new short[7*EngineSynth.RATE*up];int[] s=new int[2];int[] r=late(false,up,over,rev,p,s);String at="up "+up+" rev "+rev+" late "+over+" ms";
   check(r[0]==1&&r[1]==0,at+": one late, no click recorded: "+r[0]+" "+r[1]);
   int own=0,gap=0;for(int i=s[0]-EngineSynth.RATE*up;i<s[1]+4000*up;i++){int d=Math.abs(p[i]-p[i-1]);if(i<s[0]-1)own=Math.max(own,d);else gap=Math.max(gap,d);}
   check(gap<=own*(rev?1.5:1.1)+40,at+": no step at either seam: "+gap+" against "+own);
   if(over==150){double c=cross(p,s[0],s[1])/(s[1]-s[0]),before=cross(p,s[0]-(s[1]-s[0]),s[0])/(s[1]-s[0]);check(c>=before*.93,at+": the pitch goes on, not back: "+before+" -> "+c);}
   if(over==400){int q=s[0]+EngineSound.TAIL*up,m=0;for(int i=q;i<s[1];i++)m=Math.max(m,Math.abs(p[i]));check(m==0,at+": past the tail silence, not the loop ago: "+m);}}
  // on time: what is played does not depend on it, byte for byte
  EngineSound.ringLead=1536;for(int up:new int[]{1,4}){short[] a=new short[5*EngineSynth.RATE*up],b=new short[a.length];
   for(int o=0;o<2;o++){EngineSound.lateOld=o==1;int n=EngineSound.RING*up,u=512*up,head=0,w=0;EngineSound.Ring g=new EngineSound.Ring(n,up);short[] x=new short[u],out=o==0?a:b;java.util.Random rd=new java.util.Random(3);
    while(head<a.length){int to=Math.max(head,w-1536*up+rd.nextInt(1400*up));if(w>1536*up)while(head<to&&head<a.length){out[head]=g.pcm[head%n];head++;}
     g.ahead(head%n,u);for(int i=0;i<u;i++)x[i]=(short)(rd.nextInt(20000)-10000);g.rpm=700+rd.nextInt(5000);g.put(x,u);w+=u;}check(g.late==0,"on time");}
   check(java.util.Arrays.equals(a,b),"on time: the same bytes, up "+up);}
  // a stop after the head stood or ran far: a stall of any length never damages what is written, and drain's zeros stay zeros
  {EngineSound.lateOld=false;java.util.Random rd=new java.util.Random(5);EngineSound.Ring g=new EngineSound.Ring(EngineSound.RING);int n=EngineSound.RING;long head=0;short[] x=new short[512];
   for(int k=0;k<4000;k++){head+=rd.nextInt(40)==0?rd.nextInt(3*n):rd.nextInt(600);int a=g.ahead((int)(head%n),512);if(a>=1536)continue;
    for(int i=0;i<512;i++)x[i]=(short)(k+i+1);g.rpm=rd.nextInt(8000);boolean f=g.fresh;int w=g.w;g.put(x,512);for(int i=f?EngineSound.SEAM:0;i<512;i++)check(g.pcm[(w+i)%n]==x[i],"ours stays ours, block "+k);}
   g.tail=false;int a=g.ahead((int)(head%n),512),w=g.w;g.put(new short[n-a-512],n-a-512);for(int i=0;i<n-a-512;i++)check(g.pcm[(w+i)%n]==0||g.pcm[(w+i)%n]!=0&&i<EngineSound.SEAM,"drained");}
  EngineSound.lateOld=false;EngineSound.ringLead=EngineSound.RING_AHEAD;cases++;
 }
 /** The :sound process allocates nothing per block (owner 12-22: a GC there paused 6+779 ms): the values in, the synth, the
  *  tone, the smoothing, the 44.1 kHz filter and the ring with its click record. */
 static void noAlloc()throws Exception{
  com.sun.management.ThreadMXBean mx=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();
  java.io.ByteArrayOutputStream bo=new java.io.ByteArrayOutputStream();SoundLink.values(new java.io.DataOutputStream(bo),new Telemetry());
  byte[] rec=bo.toByteArray();java.io.ByteArrayInputStream bi=new java.io.ByteArrayInputStream(rec);java.io.DataInputStream in=new java.io.DataInputStream(bi);
  SoundLink.Fed fed=new SoundLink.Fed();EngineSound.Val v=new EngineSound.Val();
  EngineSynth y=new EngineSynth(EngineSynth.RATE,EngineSynth.voice(0,0));SourceTone t=new SourceTone(EngineSynth.RATE,30,false,0);EngineSound.Smooth sm=new EngineSound.Smooth();
  EngineSound.Up4 u=new EngineSound.Up4();EngineSound.Ring r=new EngineSound.Ring(EngineSound.RING*4,4);float[] f=new float[512];short[] o=new short[2048];
  long before=0;
  for(int k=0;k<3000;k++){
   if(k==1000)before=mx.getThreadAllocatedBytes(Thread.currentThread().getId());
   bi.reset();in.readByte();fed.read(in);fed.sample(0,SystemClock.now,v);fed.sample(9,SystemClock.now,v);
   y.set(v.value*(k%50<25?.3:1),.2,.1,2,true);y.render(f,0,512,1);sm.run(f,512,y.rpmForTest(),1,t);t.process(f,0,512);
   if(k%7==0)f[100]+=.9f;u.run(f,512,o);r.rpm=y.rpmForTest();r.gain=t.gain;r.ahead(k*2048,2048);r.put(o,2048);}
  long used=mx.getThreadAllocatedBytes(Thread.currentThread().getId())-before;
  check(used<512,"no allocation over 2000 blocks: "+used+" B");cases++;   // one per block would be 32 kB; the JVM itself leaves 150-250 B once, when it swaps in compiled code
 }
 static double level(short[] b){double s=0;for(short v:b)s+=v*(double)v;return Math.sqrt(s/b.length);}
 /** 차분한 순정+ (owner 12-22, "시안 그대로"): 저음's saved Hz and the hidden tone values never reach it, 음악 중 크게 off is a plain
  *  half; a late ring plays on from it without a step; nothing allocated per block; the played-on line once a minute at most. */
 static void calm()throws Exception{
  double[] l=new double[3];
  for(int k=0;k<3;k++){
   reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=14;
   EngineSound.toneCut=k==1?225:150;EngineSound.stage=k==1?1:0;EngineSound.bass=k==1?2:0;EngineSound.smooth=k==1?1:0;EngineSound.loud=k!=2;
   EngineSound s=sound();s.voice(SettingsLayout.SOUND_CALM,3);s.volume(100);s.trims(200,200,200,80);s.trialFx(200,200,200,300);s.engineMix(0);s.play(0);AudioTrack t=track(1);block(t);short[] h=heard(t);
   check(t.session==13&&audible(h)&&!EngineSynth.voiced,"plays on the music's output, the screen keeps its own flames");l[k]=level(h);closed(s,t);}
  EngineSound.toneCut=150;EngineSound.stage=0;EngineSound.bass=0;EngineSound.smooth=0;EngineSound.loud=true;
  check(Math.abs(l[1]/l[0]-1)<.05&&Math.abs(l[2]/l[0]-.5)<.03,"the other engines' tone never touches it, 음악 중 크게 off = half: "+l[0]+" "+l[1]+" "+l[2]);cases++;
  // a drive through the ring with the car's lates (12-22: a few a minute; here 12 in 20 s), revving and lifting
  final String root=System.getProperty("vn.assets")+"/engineexhaust";
  ExhaustEngine e=ExhaustEngine.open(EngineSamplePack.in(new java.io.File(root)));SourceTone flat=new SourceTone(EngineSynth.RATE,0,false,0,false);
  com.sun.management.ThreadMXBean mx=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();
  int n=EngineSound.RING,head=0,w=0,late=0;EngineSound.Ring g=new EngineSound.Ring(n);float[] f=new float[512];short[] b=new short[512],p=new short[20*EngineSynth.RATE];int[] from=new int[64],to=new int[64];long before=0;
  for(int k=0;head<p.length;k++){
   if(k==60)before=mx.getThreadAllocatedBytes(Thread.currentThread().getId());
   int go=k>80&&k%35==0?w+(20+k%7*25)*EngineSynth.RATE/1000:Math.max(head,w-2048+60);if(go>w&&w>0)from[late]=w;
   while(head<go&&head<p.length){p[head]=g.pcm[head%n];head++;}
   long was=g.late;int a=g.ahead(head%n,512);if(g.late!=was){w=head+a;to[late++]=w;}
   double q=k%160/160.0,rpm=q<.6?1000+q*6000:4600-(q-.6)*9000;e.set(rpm,q<.6?.8:0,q<.3?2:3);e.render(f,0,512);flat.process(f,0,512);for(int i=0;i<512;i++)b[i]=(short)Math.round(f[i]*32000);
   g.rpm=e.rpmNow();g.put(b,512);w+=512;}
  long used=mx.getThreadAllocatedBytes(Thread.currentThread().getId())-before;check(used<512,"nothing allocated while playing: "+used+" B");
  int own=0,seam=0;boolean[] near=new boolean[p.length];for(int k=0;k<late;k++)for(int i=Math.max(1,from[k]-2);i<Math.min(p.length,to[k]+200);i++)near[i]=true;
  double in=0,out=0;int ni=0,no=0;for(int i=EngineSynth.RATE;i<p.length;i++){int d=Math.abs(p[i]-p[i-1]);if(near[i]){seam=Math.max(seam,d);in+=p[i]*(double)p[i];ni++;}else{own=Math.max(own,d);out+=p[i]*(double)p[i];no++;}}
  check(late>=8&&seam<=own*1.1,late+" lates, no step at a seam: "+seam+" against "+own);
  double lv=10*Math.log10(in/ni/(out/no));check(Math.abs(lv)<4,"as loud while it plays on: "+lv+" dB");
  System.out.println("calm: "+late+" lates, biggest step at a seam "+seam+" against "+own+", level "+lv+" dB, played on "+g.clicks.playMs+" ms");
  // 이어 붙인 기록: counted per late, a line a minute at most, one at the end
  EngineSound.Clicks c=g.clicks;long up=SystemClock.uptimeMillis();check(c.plays==late&&c.playPast==0,"every late counted: "+c.plays);
  check(c.playedLine(up+30000,false,"in the app")==null,"not within the minute");String s=c.playedLine(up+61000,false,"in the app");
  check(s!=null&&s.contains("played on "+late+" times in 61 s, "+c.playMs+" ms in all, longest ")&&s.contains("past the tail 0")&&s.endsWith("in the app"),"the line: "+s);
  check(c.playedLine(up+200000,false,":sound")==null,"nothing new: no line");c.played(500,true);s=c.playedLine(up+62000,true,":sound");
  check(s!=null&&s.contains("played on 1 times")&&s.contains("500 ms in all, longest 500 ms, past the tail 1"),"at the end what is left: "+s);cases++;
 }
 /** An in-JVM :sound: SoundLink.serve on a second EngineSound fed by the app's link, over pipes; pause blocks the app's writes
  *  (an app that stopped), kill breaks them (the process died). */
 static final class FakeSound implements SoundLink.Dialer{
  final EngineSound side;final SoundLink.Fed fed=new SoundLink.Fed();volatile boolean pause,kill;volatile int dials;volatile SoundLink.Pipe last;
  FakeSound(){side=new EngineSound(new Context(),fed);side.volume(70);}
  public SoundLink.Pipe dial(){dials++;if(kill)return null;
   try{final java.io.PipedInputStream toSound=new java.io.PipedInputStream(1<<16),toApp=new java.io.PipedInputStream(1<<16);
    final java.io.PipedOutputStream appOut=new java.io.PipedOutputStream(toSound),soundOut=new java.io.PipedOutputStream(toApp);
    java.io.OutputStream gated=new java.io.OutputStream(){
     public void write(int b)throws java.io.IOException{gate();appOut.write(b);}
     public void write(byte[] b,int o,int n)throws java.io.IOException{gate();appOut.write(b,o,n);}
     public void flush()throws java.io.IOException{appOut.flush();}
     void gate()throws java.io.IOException{while(pause&&!kill)SystemClock.sleep(5);if(kill)throw new java.io.IOException("killed");}};
    final java.io.Closeable both=new java.io.Closeable(){public void close()throws java.io.IOException{appOut.close();soundOut.close();}};
    final SoundLink.Pipe sound=new SoundLink.Pipe(toSound,soundOut,both);
    new Thread(new Runnable(){public void run(){SoundLink.serve(sound,side,fed);}},"fake-sound").start();
    return last=new SoundLink.Pipe(toApp,gated,both);}catch(java.io.IOException e){return null;}
  }
 }
 static boolean waitFor(java.util.concurrent.Callable<Boolean> c,long ms)throws Exception{long until=System.nanoTime()+ms*1000000;while(System.nanoTime()<until){if(c.call())return true;Thread.sleep(5);}return c.call();}
 /** 엔진 사운드 in its own process (engine_sound_process 1, owner 12-22): never two players, the sound stops with the app,
  *  a stalled app fades it off, a dead process is dialled again a few times and then the app plays it itself; the records
  *  carry every setting, beep and state as the app had them. */
 static void process()throws Exception{
  // the records: settings (내 차 녹음 = engine 18), values with REV held, state back
  {EngineSound a=sound(),b=sound();EngineSound.ringFade=88;EngineSound.stage=1;EngineSound.leadAuto=true;EngineSound.bass=.5;EngineSound.smooth=.5;EngineSound.ring44=true;EngineSound.loud=false;EngineSound.lateOld=true;EngineSound.toneCut=90;EngineSound.launch=true;a.volume(150);a.voice(SettingsLayout.SOUND_MYCAR,1);a.trims(80,60,40,120);a.engineMix(30);a.trialFx(10,20,30,140);EnginePackIn.gen=7;
   java.io.ByteArrayOutputStream bo=new java.io.ByteArrayOutputStream();java.io.DataOutputStream o=new java.io.DataOutputStream(bo);SoundLink.settings(o,a);
   EngineSound.ringFade=0;EngineSound.stage=0;EngineSound.leadAuto=false;EngineSound.bass=0;EnginePackIn.gen=0;EngineSound.smooth=0;EngineSound.ring44=false;EngineSound.loud=true;EngineSound.lateOld=false;EngineSound.toneCut=150;EngineSound.launch=false;
   java.io.DataInputStream in=new java.io.DataInputStream(new java.io.ByteArrayInputStream(bo.toByteArray()));check(in.readByte()=='S',"S");SoundLink.applySettings(in,b);
   check(EngineSound.ringFade==88&&EngineSound.stage==1&&EngineSound.leadAuto&&EngineSound.bass==.5&&EnginePackIn.gen==7&&EngineSound.smooth==.5&&EngineSound.ring44&&!EngineSound.loud&&EngineSound.lateOld&&EngineSound.toneCut==90&&EngineSound.launch,"statics carried");EngineSound.launch=false;
   check(b.volume==1.5f&&b.voiceEngine==SettingsLayout.SOUND_MYCAR&&b.voiceExhaust==1&&b.popRate==.8&&b.lead==.12&&b.engineMix==.3&&b.popLen==1.4,"the synth's settings carried");
   check(in.available()==0,"settings record read whole");
   EngineSound.ringFade=0;EngineSound.stage=0;EngineSound.leadAuto=false;EngineSound.bass=0;EnginePackIn.gen=0;EngineSound.smooth=0;EngineSound.ring44=false;EngineSound.loud=true;EngineSound.lateOld=false;EngineSound.toneCut=150;
   bo.reset();RevPreview.held=true;SoundLink.values(o,new Telemetry());RevPreview.held=false;SoundLink.Fed fed=new SoundLink.Fed();
   in=new java.io.DataInputStream(new java.io.ByteArrayInputStream(bo.toByteArray()));check(in.readByte()=='V',"V");fed.read(in);
   check(RevPreview.held&&in.available()==0,"REV 미리 듣기 held carried");RevPreview.held=false;
   EngineSound.Val r=val(fed,0,SystemClock.now);check(r.valid&&r.value==2500,"rpm carried");
   check(val(fed,Telemetry.BOOST,SystemClock.now).value==.5f&&val(fed,7,SystemClock.now).value==60,"boost and speed carried");
   check(!val(fed,0,SystemClock.now+Telemetry.FAST_STALE_MS).valid,"old values go invalid as in the app");
   check(!val(fed,5,SystemClock.now).valid,"a signal the sound does not read: never valid");cases++;}
  // state back: route, path, voiced, REV, flame onto the app's statics
  {final java.io.ByteArrayOutputStream bo=new java.io.ByteArrayOutputStream();java.io.DataOutputStream o=new java.io.DataOutputStream(bo);
   for(int k=0;k<40;k++){o.writeByte('T');o.writeInt(5);o.writeInt(0x41);o.writeBoolean(true);o.writeBoolean(true);o.writeLong(123456);o.writeBoolean(true);}
   final java.io.InputStream st=new java.io.ByteArrayInputStream(bo.toByteArray());
   EngineSound s=sound();SoundLink.Client c=new SoundLink.Client(s,new SoundLink.Dialer(){public SoundLink.Pipe dial(){return new SoundLink.Pipe(st,new java.io.ByteArrayOutputStream(),new java.io.ByteArrayOutputStream());}});
   c.want(0);final SoundLink.Client cc=c;check(waitFor(new java.util.concurrent.Callable<Boolean>(){public Boolean call(){return cc.route()==5;}},2000),"route from :sound");
   check(EngineSound.pathType==0x41&&EngineSynth.voiced&&EngineSound.revActive&&EngineSynth.flameAt==123456,"path, voiced, REV, flame from :sound");
   c.quit();check(waitFor(new java.util.concurrent.Callable<Boolean>(){public Boolean call(){SystemClock.now+=100;return !cc.live();}},3000),"quit ends the link");
   check(EngineSound.pathType==-1&&!EngineSynth.voiced&&!EngineSound.revActive,"the link's state cleared when it ends");EngineSynth.flameAt=Long.MIN_VALUE/2;cases++;}
  // the whole loop on the car's path (자동, bluetooth: the ring)
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=14;
  final FakeSound fs=new FakeSound();SoundLink.dialer=fs;SoundLink.failed=false;EngineSound.process=1;
  final EngineSound app=sound();app.play(0);AudioTrack t=track(1);block(t);
  check(waitFor(new java.util.concurrent.Callable<Boolean>(){public Boolean call(){return app.route()==0;}},2000),"the app sees :sound's route (0, as in the app): "+app.route());
  check(t.mode==AudioTrack.MODE_STATIC&&t.session==13&&AudioTrack.tracks.size()==1,"one player, the ring on the source's session");
  check(audible(heard(t)),":sound plays the app's values");
  // a beep rides on :sound's stream
  short[] bp=new short[300];java.util.Arrays.fill(bp,(short)9000);app.mixBeep(bp,1f);
  check(waitFor(new java.util.concurrent.Callable<Boolean>(){public Boolean call(){EngineSound.Beep b=fs.side.beep.get();return b!=null&&b.pcm.length==300;}},2000),"the beep went to :sound");
  check(app.beep.get()==null,"never queued in the app");
  // a 카세트 tape sound rides only where nothing else does, here and there; a cut goes over too, an alert replaces it
  final short[] tp=new short[9000];java.util.Arrays.fill(tp,(short)7000);
  for(int k=0;k<40&&fs.side.beep.get()!=null;k++)next(t,20);check(fs.side.beep.get()==null,"the beep played out");
  check(app.mixTape(tp,1f)&&app.beep.get()==null,"taken, not queued in the app");
  check(waitFor(new java.util.concurrent.Callable<Boolean>(){public Boolean call(){EngineSound.Beep b=fs.side.beep.get();return b!=null&&b.tape&&b.pcm.length==9000;}},2000),"the tape sound went to :sound");
  app.cutTape();check(waitFor(new java.util.concurrent.Callable<Boolean>(){public Boolean call(){EngineSound.Beep b=fs.side.beep.get();return b==null||b.cut||b.pcm.length<9000;}},2000),"cut there");
  app.mixTape(tp,1f);app.mixBeep(bp,1f);check(waitFor(new java.util.concurrent.Callable<Boolean>(){public Boolean call(){EngineSound.Beep b=fs.side.beep.get();return b!=null&&!b.tape;}},2000),"an alert replaces it");
  app.mixTape(tp,1f);Thread.sleep(100);check(!fs.side.beep.get().tape,"never the other way");
  // the app stops (a hang, not a GC): :sound closes after STALL_MS; values again: it plays again
  fs.pause=true;Thread.sleep(100);SystemClock.now+=SoundLink.STALL_MS+200;t.next.release(100);
  final AudioTrack t1=t;check(waitFor(new java.util.concurrent.Callable<Boolean>(){public Boolean call(){return t1.released;}},3000),"no values for "+SoundLink.STALL_MS+" ms: :sound off");
  fs.pause=false;AudioTrack t2=track(2);block(t2);check(t2!=t&&AudioTrack.tracks.size()==2&&!t2.released,"values again: plays again");
  // engine_sound_process back to 0: the app plays only after :sound went quiet (never both)
  EngineSound.process=0;app.play(-1);
  for(int k=0;k<200&&AudioTrack.tracks.size()==2;k++){t2.next.release();app.play(0);Thread.sleep(10);}
  AudioTrack t3=track(3);check(t2.released&&t3!=t2,"in the app only after :sound closed its track");block(t3);
  stop(app,t3);check(t3.stopped&&t3.released&&endsSilent(t3),"in-app closes as before, on silence");
  // the process dies: dialled again, then after FAIL_MAX the app plays it itself
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=14;EngineSound.process=1;
  final FakeSound dead=new FakeSound();dead.kill=true;SoundLink.dialer=dead;final EngineSound app2=sound();app2.play(0);
  check(waitFor(new java.util.concurrent.Callable<Boolean>(){public Boolean call(){return SoundLink.failed;}},5000)&&dead.dials==SoundLink.FAIL_MAX,"gave up after "+SoundLink.FAIL_MAX+" dials: "+dead.dials);
  Thread.sleep(50);app2.play(0);AudioTrack t4=track(1);block(t4);check(t4.session==13&&AudioTrack.tracks.size()==1,"then in the app, the ring as before");
  stop(app2,t4);
  SoundLink.dialer=null;SoundLink.failed=false;EngineSound.process=0;cases++;
 }
 /** Every output's start and end (owner 12-22, kernel sources 1절: the outputs turn their volume back in one step and stop
  *  with no mute): START_SILENCE_MS of zeros, then up from 0, a beep after that; a stop fades down to 0, then a buffer of
  *  zeros before the track stops; a yield's endAudio only once the faded sound has left the track. */
 static void fades()throws Exception{
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_FRONT;EngineSound sound=sound();
  short[] bp=new short[300];java.util.Arrays.fill(bp,(short)9000);
  sound.play(0);AudioTrack t=track(1);sound.mixBeep(bp,1f);
  java.util.List<Short> all=new java.util.ArrayList<Short>();short[] p=block(t);
  check(sound.beep.get()!=null,"a beep waits for the fade-in");
  for(int k=0;k<30;k++){for(short v:p)all.add(v);p=next(t,50);}
  check(sound.beep.get()==null,"then it plays");
  int first=0;while(first<all.size()&&all.get(first)==0)first++;
  check(first>=EngineSound.START_SILENCE&&first<EngineSound.START_SILENCE+512,"silence first: "+first+" frames");
  int a=0,b=0;for(int i=first;i<first+EngineSound.FADE_IN/10;i++)a=Math.max(a,Math.abs(all.get(i)));
  for(int i=first+EngineSound.FADE_IN;i<all.size();i++)b=Math.max(b,Math.abs(all.get(i)));
  check(b>0&&a*3<b,"then up from 0: "+a+" against "+b);
  sound.play(-1);java.util.List<Short> tail=new java.util.ArrayList<Short>();long until=System.nanoTime()+3000000000L;
  while(!(t.stopped&&t.released)&&System.nanoTime()<until){short[] q=t.blocks.poll(5,TimeUnit.MILLISECONDS);if(q!=null)for(short v:q)tail.add(v);t.next.release();}
  for(short[] q:t.blocks)for(short v:q)tail.add(v);
  int last=tail.size()-1;while(last>=0&&tail.get(last)==0)last--;
  check(t.stopped&&t.released&&last>=0&&last<EngineSound.FADE_OUT+2*512,"faded within "+EngineSound.FADE_OUT+" frames: last sound at "+last);
  int end=0;for(int i=Math.max(0,last-20);i<=last;i++)end=Math.max(end,Math.abs(tail.get(i)));
  check(end*10<b,"down to 0 before the zeros: "+end);
  check(tail.size()-1-last>=2048-512,"a buffer of zeros before the stop: "+(tail.size()-1-last));cases++;
  // 양보 on route 0: the prompt's fade reaches 0 in what we write; endAudio waits until that has played
  reset();EngineSound.yieldMode=SoundYield.STOP;EngineSound.place=EngineSound.PLACE_FRONT;sound=sound();
  sound.play(0);t=track(1);heard(t);for(int k=0;k<6;k++)next(t,50);
  check(MicomAudioManager.starts.size()==1&&MicomAudioManager.ends.isEmpty(),"the alarm path open");
  ServiceManager.event(0xf,3);   // a navi prompt starts
  long silentAt=-1;for(int k=0;k<60&&MicomAudioManager.ends.isEmpty();k++){short[] q=next(t,50);if(silentAt<0&&!audible(q))silentAt=SystemClock.now;}
  check(silentAt>0&&MicomAudioManager.ends.size()==1,"yielded, then closed");
  check(SystemClock.now-silentAt>=200,"endAudio only after the faded sound left the track: "+(SystemClock.now-silentAt)+" ms");
  ServiceManager.event(0x10,3);closed(sound,t);
 }
 /** 카세트's tape sound on the engine stream (owner 12-26): only in an empty place, replaced by any beep, faded out when cut. */
 static void tape()throws Exception{
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_FRONT;EngineSound sound=sound();sound.play(0);AudioTrack t=track(1);heard(t);for(int k=0;k<20;k++)next(t,50);
  short[] tp=new short[9000],bp=new short[300];java.util.Arrays.fill(tp,(short)7000);java.util.Arrays.fill(bp,(short)9000);
  check(sound.mixTape(tp,1f)&&sound.beep.get().tape,"an empty place: taken");next(t,50);sound.mixBeep(bp,1f);EngineSound.Beep alert=sound.beep.get();check(!alert.tape,"a beep replaces it");
  check(!sound.mixTape(tp,1f)&&sound.beep.get()==alert,"never the other way");sound.cutTape();check(sound.beep.get()==alert&&!alert.cut,"a cut leaves an alert alone");
  for(int k=0;k<10&&sound.beep.get()!=null;k++)next(t,50);check(sound.beep.get()==null,"played out");
  check(sound.mixTape(tp,1f)&&sound.mixTape(tp,1f),"the next tape sound takes the last one's place");next(t,50);next(t,50);sound.cutTape();
  EngineSound.Beep b=sound.beep.get();b.pos=1000;short[] end=b.end(100).pcm;check(end.length==100&&end[0]==7000&&end[99]==70&&end[50]==3500,"down to nothing over the block");
  next(t,50);next(t,50);next(t,50);check(sound.beep.get()==null,"gone within two blocks");closed(sound,t);
 }
 static EngineSound.Val val(float v,long age){EngineSound.Val x=new EngineSound.Val();x.value=v;x.valid=true;x.ageMs=age;return x;}
 /** 런치 소리: every condition is needed, each value no older than 2.5 s; a 사용자 기여 engine plays, and on the drive's 60 km/h there is no launch. */
 static void launch()throws Exception{
  VehicleProfile dct=new VehicleProfile(),mt=new VehicleProfile();mt.trans=VehicleProfile.Trans.MT;
  check(EngineSound.launchReady(dct,val(0,80),val(1,80),val(2,80),val(0,80)),"standing, parking brake, N");
  check(!EngineSound.launchReady(mt,val(0,80),val(1,80),val(2,80),val(0,80)),"a manual");
  check(!EngineSound.launchReady(dct,val(1,80),val(1,80),val(2,80),val(0,80)),"rolling");
  check(!EngineSound.launchReady(dct,val(0,80),val(0,80),val(2,80),val(0,80)),"no parking brake");
  for(int g=0;g<5;g++)check(EngineSound.launchReady(dct,val(0,80),val(1,80),val(g,80),val(0,80))==(g==2),"lever "+g);
  for(int k=0;k<4;k++){EngineSound.Val[] v={val(0,80),val(1,80),val(2,80),val(0,80)};v[k].ageMs=2600;check(!EngineSound.launchReady(dct,v[0],v[1],v[2],v[3]),"old value "+k);
   v[k].ageMs=80;v[k].valid=false;check(!EngineSound.launchReady(dct,v[0],v[1],v[2],v[3]),"no value "+k);}
  reset();EngineSound.launch=true;EngineSound s=sound();s.voice(20,0);s.play(0);AudioTrack t=track(1);check(audible(heard(t)),"engine 20 plays");EngineSound.launch=false;closed(s,t);
 }
 /** A 사용자 기여 engine leaves the app as UserSynth makes it, to the sample: on route 0 and on the music's output, where the other
  *  engines get SourceTone. Whatever 저음, 음악 중 크게 and 공회전 부드럽게 say. */
 static void userAsMade()throws Exception{
  try(java.io.InputStream in=new java.io.FileInputStream(System.getProperty("vn.assets")+"/sounds/user_v6.bin")){UserV6.prepare(in);}
  for(int e=20;e<25;e++)for(int mode=0;mode<2;mode++){
   reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=mode==0?EngineSound.PLACE_FRONT:EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=14;
   EngineSound.toneCut=225;EngineSound.smooth=1;EngineSound.loud=mode==1;
   EngineSound s=sound();s.voice(e,2);s.play(0);AudioTrack t=track(1);short[] got=new short[40*512];int n=0;
   if(mode==0)for(short[] b=block(t);n<got.length;b=next(t,50)){System.arraycopy(b,0,got,n,b.length);n+=b.length;}
   else{got=block(t);for(;n<30;n++)got=next(t,50);}   // the whole ring
   EngineSynth y=new EngineSynth(EngineSynth.RATE,EngineSynth.voice(e,0));y.lead=.08;float[] f=new float[512];short[] want=new short[60*512];
   for(int k=0;k<60;k++){y.set(2500,.4,.5,3,true,60);y.render(f,0,512,.7f);for(int i=0;i<512;i++)want[k*512+i]=(short)Math.round(f[i]*32000);}
   int from=EngineSound.START_SILENCE+EngineSound.FADE_IN+10,len=mode==0?6000:3000;boolean found=false;   // the ring: a run of six blocks somewhere in it (this double's clock makes it late now and then, a seam)
   for(int at=from;at<(mode==0?from+1:from+12000)&&!found;at+=512)for(int d=mode==0?from:0,to=mode==0?from+1:got.length;d<to&&!found;d++){int i=0;while(i<len&&got[(d+i)%got.length]==want[at+i])i++;found=i==len;}
   check(found&&audible(java.util.Arrays.copyOfRange(want,from,from+len)),"engine "+e+" on "+(mode==0?"route 0":"the music's output")+": as it was made");closed(s,t);}
  EngineSound.toneCut=150;EngineSound.smooth=0;EngineSound.loud=true;
 }
 /** 녹음 without the pack: no track, no path, route() off (a beep takes its own track). */
 static void recordingWithoutPack()throws Exception{
  reset();EngineSound sound=sound();sound.voice(EngineSynth.engines(),0);sound.play(0);Thread.sleep(100);
  check(AudioTrack.tracks.isEmpty()&&MicomAudioManager.starts.isEmpty()&&sound.route()==-1,"nothing opened without the pack");
  sound.play(-1);cases++;
 }
 static void run(AudioTrack t,long ms)throws Exception{for(long k=0;k<ms;k+=50)next(t,50);}
 static void path(int starts,int ends,String s){check(MicomAudioManager.starts.size()==starts&&MicomAudioManager.ends.size()==ends,s+": opened "+MicomAudioManager.starts.size()+", closed "+MicomAudioManager.ends.size());}
 /** 양보 끔 on the alarm path: open only while the rpm comes (or a beep, 미리듣기 needs it), so a car without rpm never has its music lowered. */
 static void quietPath()throws Exception{
  // rpm from the start: opened once; a short cut, 0 rpm (idle stop) and reverse keep it; gone for good: closed once; back: open on the next block
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_FRONT;EngineSound s=sound();s.play(0);AudioTrack t=track(1);block(t);check(audible(heard(t)),"plays");path(1,0,"rpm");
  for(int k=0;k<5;k++){Telemetry.rpmOn=false;run(t,5000);Telemetry.rpmOn=true;run(t,1000);}path(1,0,"cuts of 5 s");
  Telemetry.rpm=0;run(t,120000);path(1,0,"0 rpm for two minutes");Telemetry.rpm=2500;
  Telemetry.rpmOn=false;run(t,EngineSound.RPM_GONE_MS+1000);path(1,0,"not yet");run(t,2000);path(1,1,"rpm gone: let go");check(EngineSound.pathType==-1&&s.route()==0,"no path held, still the way for a beep");
  run(t,60000);path(1,1,"stays closed");
  Telemetry.rpmOn=true;next(t,50);next(t,50);path(2,1,"back at once");check(EngineSound.pathType==0x41&&audible(next(t,50)),"heard again");
  closed(s,t);path(2,2,"closed at the end");
  // no rpm at all: never opened, nothing closed; a beep opens it, is heard whole, and it goes again
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_FRONT;Telemetry.rpmOn=false;s=sound();s.play(0);t=track(1);block(t);run(t,60000);path(0,0,"no rpm");
  short[] beep=new short[3000];java.util.Arrays.fill(beep,(short)12000);s.mixBeep(beep,1);int n=0;
  for(int k=0;k<20;k++)for(short v:next(t,50))if(v>11000)n++;
  check(n==3000,"the beep whole: "+n);path(1,0,"for the beep");run(t,2500);path(1,1,"after the beep");
  // refused: the beep is dropped, not late; tried again
  MicomAudioManager.allow=false;s.mixBeep(beep,1);run(t,200);check(s.beep.get()==null,"no path: the beep is dropped");MicomAudioManager.allow=true;
  for(int k=0;k<60;k++)check(!audible(next(t,50)),"never late");path(2,1,"refused once");
  Telemetry.kph=0;run(t,200);RevPreview.held=true;run(t,1000);path(3,1,"a preview opens it");check(audible(next(t,50)),"the preview is heard");
  RevPreview.held=false;for(int k=0;k<400&&MicomAudioManager.ends.size()<2;k++)next(t,50);path(3,2,"after the preview");
  Telemetry.kph=60;s.play(-1);pump(t);check(t.released,"track closed");path(3,2,"nothing to close at the end");cases++;
  // the music's output: no path before, none now; our own channel (2 s of silence, as before)
  reset();EngineSound.yieldMode=SoundYield.OFF;EngineSound.place=EngineSound.PLACE_AUTO;MicomAudioManager.audioMode=14;s=sound();s.play(0);t=track(1);block(t);run(t,500);
  check(t.stream==3&&t.session==13,"bluetooth");path(0,0,"the music's output without rpm");closed(s,t);path(0,0,"and at its end");
  reset();EngineSound.yieldMode=SoundYield.OFF;Telemetry.rpmOn=true;s=sound();s.play(EngineSound.MIX);t=track(1);block(t);heard(t);path(1,0,"our channel");Telemetry.rpmOn=false;run(t,2500);path(1,1,"our channel: 2 s, as before");
  Telemetry.rpmOn=true;closed(s,t);
 }
 public static void main(String[] args)throws Exception{
  EngineSound.SOURCE_POLL_MS=20;
  try{mix();foreign();fallback();lostIdentity();bufferRefused();legacyRoute0();quietPath();places();auto();recordingWithoutPack();fades();tape();reopen();clicks();ring44();smooth();late();noAlloc();calm();launch();userAsMade();process();}
  catch(Throwable failure){failure.printStackTrace();System.exit(1);}
  System.out.println("PASS "+cases+" engine mix cases");
 }
}'''


class EngineMixTests(unittest.TestCase):
    def test_mix_route_and_fallback(self):
        java, javac = java_tools()
        routes = (ROOT / 'shared/src/com/veloster/vehicle/SettingsLayout.java').read_text(encoding='utf-8')
        names = routes[routes.index('SOUND_ROUTES={'):].split('};', 1)[0].count('"') // 2
        with tempfile.TemporaryDirectory(prefix='vn-engine-mix-') as tmp:
            root = Path(tmp)
            sources = []
            stubs = dict(STUBS)
            stubs['com/veloster/vehicle/SettingsLayoutRoutes.java'] = 'package com.veloster.vehicle; class SettingsLayoutRoutes {static final int N=%d;}' % names
            for name, body in stubs.items():
                p = root / name
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_text(body, encoding='utf-8')
                sources.append(p)
            harness = root / 'EngineMixRuntime.java'
            harness.write_text(HARNESS, encoding='utf-8')
            sources += [harness] + [ROOT / 'shared/src/com/veloster/vehicle' / (name + '.java')
                                    for name in ('EngineSound', 'SoundLink', 'SourceTone', 'EngineSynth', 'RpmProjection', 'LaunchWatch', *USERS, 'SoundYield', 'EngineAudioRoute', 'RevPreview', 'RecordedEngine', 'EngineSamplePack', 'LoopEngine', 'ExhaustEngine', 'PedalTone', 'SynthRig', 'CpuWatch', 'RingTail', 'SourceWatch')]
            result = subprocess.run([javac, '-encoding', 'UTF-8', '-nowarn', '-d', str(root), *map(str, sources)], capture_output=True, text=True, errors='replace')
            self.assertEqual(result.returncode, 0, result.stderr)
            result = subprocess.run([java, '-Dvn.assets=' + str(ROOT / 'apps/dashboard/assets'), '-cp', str(root), 'com.veloster.vehicle.EngineMixRuntime'],
                                    capture_output=True, text=True, errors='replace', timeout=60)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            self.assertIn('PASS 68 engine mix cases', result.stdout)


if __name__ == '__main__':
    unittest.main()
