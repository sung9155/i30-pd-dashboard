package com.i30pd.seconddisplay;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTimestamp;
import android.media.AudioTrack;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import com.veloster.vehicle.PhoneEngine;
import com.veloster.vehicle.SettingsLayout;
import com.veloster.vehicle.Telemetry;
import com.veloster.vehicle.VehicleProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 폰 엔진음 (소리 내는 곳: 폰, owner 12-23): the phone makes the car's engine sound (PhoneEngine) and plays it as plain media
 *  sound; Android mixes it with the phone's music and sends both to the car over Bluetooth audio. Only there: nothing sounds
 *  while the car's Bluetooth audio is not where the track goes, and it stops at once when that ends. No audio focus and no
 *  media session, so the music goes on; quiet under guidance, silent in a call. The car's own sound rests meanwhile (psound,
 *  every 2 s) and is back by itself when this stops. Android 7+ (where a track plays is not told before). LinkService keeps the
 *  app while the car is linked, screen off or another app in front. */
final class PhoneSound {
    static final int MIN_SDK=24;
    private final MainActivity a;private volatile Thread player;private volatile String state="";
    /** Debug builds only (--es phonesound fake): no Bluetooth asked for, nothing played, the sound into files/phonesound.pcm. */
    volatile boolean fake;
    /** Debug builds only (--es phonesound silent): a real track without the car's Bluetooth, zeros only (it never plays "to the car"). */
    volatile boolean silent;
    private volatile android.bluetooth.BluetoothProfile a2dp;private boolean asked;
    private volatile Map<String,Double> vals;private volatile long at0,at1;   // the last line's values, its time and the one before
    private volatile boolean acked;private volatile AudioTrack track;private volatile long noisyAt=-10000;
    PhoneSound(MainActivity a){this.a=a;}

    boolean on(){return SettingsLayout.TRIAL_SOUNDS&&a.prefs.getBoolean("phone_sound",false);}
    int volume(){return Math.max(5,Math.min(100,a.prefs.getInt("phone_sound_vol",40)));}
    /** What the settings row says. */
    String state(){return state.isEmpty()||a.link==null?"차 연결 대기":state;}
    private void state(String s){if(s.equals(state))return;state=s;Log.i(MainActivity.TAG,"phone sound: "+s);a.runOnUiThread(new Runnable(){public void run(){if(a.screen!=null)a.screen.refresh();}});}

    /** The phone's own engine (PhoneVoice; without the trial sounds the car's), a copy: it changes on the UI thread. Of the car's settings only whether its sound is on. */
    private volatile Map<String,Object> set;private volatile Object carOn;
    void settings(){set=new java.util.TreeMap<String,Object>(SettingsLayout.TRIAL_SOUNDS?a.engineSet.draftMap():a.cfg.car);carOn=a.cfg.car.get("engine_sound");}
    Map<String,Object> voice(){if(set==null)settings();return set;}
    /** The thread to match: chosen and the car linked. UI thread. */
    void sync(){
        boolean want=on()&&a.link!=null&&a.alive&&Build.VERSION.SDK_INT>=MIN_SDK;
        if(want&&!asked){asked=true;proxy();a.registerReceiver(noisy,new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));}
        if(want&&player==null){settings();acked=false;Thread t=new Thread("phone-sound"){public void run(){play(this);}};player=t;t.start();}
        else if(!want&&player!=null){player=null;state("");}
    }
    /** The link went or came: the car must answer again. */
    void linked(){player=null;state("");sync();}
    void close(){player=null;if(!asked)return;asked=false;try{a.unregisterReceiver(noisy);}catch(IllegalArgumentException e){/* never registered */}
        android.bluetooth.BluetoothProfile p=a2dp;a2dp=null;if(p!=null)try{android.bluetooth.BluetoothAdapter.getDefaultAdapter().closeProfileProxy(android.bluetooth.BluetoothProfile.A2DP,p);}catch(RuntimeException e){/* gone */}}
    void ack(boolean on){acked=on;}
    /** A state line from the car itself (never a replay). The line thread. */
    void line(Map<String,Double> v,long now){at0=at1;at1=now;vals=v;}

    private void proxy(){
        android.bluetooth.BluetoothAdapter ad=android.bluetooth.BluetoothAdapter.getDefaultAdapter();if(ad==null)return;
        try{ad.getProfileProxy(a.getApplicationContext(),new android.bluetooth.BluetoothProfile.ServiceListener(){
            public void onServiceConnected(int p,android.bluetooth.BluetoothProfile x){a2dp=x;}
            public void onServiceDisconnected(int p){a2dp=null;}},android.bluetooth.BluetoothProfile.A2DP);}
        catch(RuntimeException e){Log.w(MainActivity.TAG,"phone sound a2dp: "+e);}
    }
    /** The track's output went (car off, Bluetooth audio off): the system says so before it moves the sound to the phone's
     *  speaker, so nothing of what is still in the track may play. */
    private final BroadcastReceiver noisy=new BroadcastReceiver(){public void onReceive(Context c,Intent i){noisyAt=SystemClock.uptimeMillis();hush(track);}};
    /** Moved to another output (the phone's output list): the same, and a rest of 2 s before it looks again. */
    private final android.media.AudioRouting.OnRoutingChangedListener moved=Build.VERSION.SDK_INT<MIN_SDK?null:new android.media.AudioRouting.OnRoutingChangedListener(){
        public void onRoutingChanged(android.media.AudioRouting r){AudioTrack t=track;if(t==null||r!=t)return;
            try{if(t.getRoutedDevice()!=null&&!routed(t)){noisyAt=SystemClock.uptimeMillis();hush(t);}}catch(IllegalStateException e){/* released */}}};
    private static void hush(AudioTrack t){if(t!=null)try{t.setVolume(0);t.pause();t.flush();}catch(IllegalStateException e){/* released */}}
    /** The A2DP devices connected now. */
    private List<String> linkedOuts(){List<String> l=new ArrayList<String>();android.bluetooth.BluetoothProfile p=a2dp;
        if(p!=null)try{for(android.bluetooth.BluetoothDevice d:p.getConnectedDevices())l.add(d.getAddress());}catch(RuntimeException e){/* 근처 기기 not allowed */}return l;}
    private boolean carOut(){return fake||silent||SystemClock.uptimeMillis()-noisyAt>2000&&linkedOuts().contains(a.prefs.getString("car_bt",""));}
    private boolean routed(AudioTrack t){AudioDeviceInfo d=t.getRoutedDevice();
        return d!=null&&PhoneSoundRule.toCar(d.getType(),Build.VERSION.SDK_INT>=28?d.getAddress():null,a.prefs.getString("car_bt",null),linkedOuts());}
    private float under(AudioManager am){
        int[] u=new int[0];
        if(Build.VERSION.SDK_INT>=26){List<android.media.AudioPlaybackConfiguration> l=am.getActivePlaybackConfigurations();u=new int[l.size()];for(int i=0;i<u.length;i++)u[i]=l.get(i).getAudioAttributes().getUsage();}
        return PhoneSoundRule.under(u,am.getMode());}
    /** ms of sound the track holds: 60, and 20 more each time it ran dry. */
    private static final int HOLD_MS=60;
    private static AudioTrack open(int rate,int channels){
        int mask=channels==2?AudioFormat.CHANNEL_OUT_STEREO:AudioFormat.CHANNEL_OUT_MONO,min=AudioTrack.getMinBufferSize(rate,mask,AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack t=new AudioTrack(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
            new AudioFormat.Builder().setSampleRate(rate).setChannelMask(mask).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build(),Math.max(min,rate/4*2*channels),AudioTrack.MODE_STREAM,AudioManager.AUDIO_SESSION_ID_GENERATE);
        if(t.getState()!=AudioTrack.STATE_INITIALIZED){t.release();throw new IllegalStateException("no track");}
        t.setBufferSizeInFrames(rate*HOLD_MS/1000);return t;}
    private double val(Map<String,Double> m,int i,double none){Double d=m==null?null:m.get(Telemetry.LABELS[i]);return d==null?none:d;}

    /** 미리듣기 plays: the other engine sounds of this phone rest. */
    boolean previewing(){return a.sound.previewing()||a.engineSet.previewing();}
    private void play(Thread me){
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
        AudioManager am=(AudioManager)a.getSystemService(Context.AUDIO_SERVICE);PhoneEngine en=null;AudioTrack t=null;short[] pcm=null;java.io.OutputStream file=null;Map<String,Object> use=null;
        float gain=0,duck=0;long look=0,told=-10000,asked0=0,oldAt=SystemClock.uptimeMillis(),stats=oldAt,cpu=0,frames=0;boolean claimed=false,to=false,both=true;int dry=0,tail=0;
        try{while(player==me||(t!=null||fake&&en!=null)&&tail<4){   // stopped (the link went, 차 chosen): faded out first, then what the track holds
            boolean go=player==me;if(!go&&gain<=0)tail++;
            long now=SystemClock.uptimeMillis(),age=now-at0;Map<String,Object> set=voice();Map<String,Double> v=vals;
            double rpm=val(v,0,Double.NaN);boolean runs=age<PhoneSoundRule.GONE_MS&&rpm>300;if(runs)oldAt=now;
            // every 200 ms: the car's Bluetooth audio there, where the track goes, what else sounds
            if(go&&now-look>=200){look=now;boolean out=carOut();to=fake||t!=null&&out&&routed(t);duck=under(am);
                boolean claim=t!=null||fake?to:claimed&&out;   // the car's own sound rests from the moment this one can play, and on while the engine is off
                if(claim!=claimed||claim&&now-told>=2000){if(claim&&!claimed)asked0=now;claimed=claim;told=now;if(!claim)acked=false;a.send(Frame.psound(claim));}
                both=PhoneSoundRule.both(acked,carOn);boolean old=both&&claimed&&now-asked0>5000;
                String s=!out?"차 블루투스 오디오 대기":old?"차 앱 업데이트 필요":now-oldAt>5000?"시동 대기":measuring?"지연 재는 중":duck==0?"통화 중 · 쉼":duck<1?"안내 중 · 작게":both||!to?"준비 중":en!=null&&!en.synth()?"재생 중 · 합성기 안 됨":"재생 중";
                state(s);
                if(!out||old||now-oldAt>5000||measuring){   // nothing to play: the track goes, so the phone's Bluetooth audio may sleep
                    if(t!=null){track=null;hush(t);t.release();t=null;}gain=0;SystemClock.sleep(200);continue;}
            }else if(go&&t==null&&!fake){SystemClock.sleep(20);continue;}
            boolean swap=en!=null&&en.other(set);   // the other synthesizer: this one faded out first, the track kept
            if(en==null||swap&&gain<=0){int was=en==null?0:en.rate*en.channels;if(en!=null)en.close();swap=false;
                com.veloster.vehicle.UserV6Load.prepare(a);en=PhoneEngine.open(set);if(t!=null&&en.rate*en.channels!=was){track=null;hush(t);t.release();t=null;}pcm=new short[en.block*en.channels];gain=0;Log.i(MainActivity.TAG,"phone sound: "+(en.synth()?"synthesizer, level "+PhoneEngine.level:"old sound")+" "+en.rate+" Hz x"+en.channels);}
            if(fake){if(file==null)file=new java.io.BufferedOutputStream(new java.io.FileOutputStream(new java.io.File(a.getFilesDir(),"phonesound.pcm")));}
            else if(t==null){t=open(en.rate,en.channels);track=t;t.addOnRoutingChangedListener(moved,a.ui);t.play();dry=0;to=false;}   // silence until the track says it plays to the car
            if(!swap)use=set;VehicleProfile prof=a.remote.model.profile();long c0=android.os.Debug.threadCpuTimeNanos();
            en.render(use,age<PhoneSoundRule.GONE_MS?rpm:Double.NaN,val(v,9,0)/100,val(v,Telemetry.BOOST,Double.NaN),val(v,7,0),(int)Math.round(val(v,8,-1)),prof.redline,prof.trans==VehicleProfile.Trans.DCT,pcm);
            float want=go&&!swap&&to&&!both&&!previewing()?PhoneSoundRule.fresh(age)*duck*volume()/100f:0,g=gain;gain=PhoneSoundRule.step(gain,want,en.block,en.rate);
            for(int i=0,ch=en.channels;i<en.block;i++){float k=g+(gain-g)*i/en.block;for(int c=0;c<ch;c++)pcm[i*ch+c]=(short)(pcm[i*ch+c]*k);}
            cpu+=android.os.Debug.threadCpuTimeNanos()-c0;frames+=en.block;
            if(fake){byte[] b=new byte[pcm.length*2];for(int i=0;i<pcm.length;i++){b[2*i]=(byte)pcm[i];b[2*i+1]=(byte)(pcm[i]>>8);}file.write(b);SystemClock.sleep(Math.max(0,en.block*1000L/en.rate-(SystemClock.uptimeMillis()-now)));}
            else{int n=t.write(pcm,0,pcm.length);   // blocks: the track's pace
                if(n<=0){track=null;t.release();t=null;to=false;SystemClock.sleep(200);continue;}   // paused by noisy, or the audio server went
                int d=t.getUnderrunCount();if(d>dry){dry=d;t.setBufferSizeInFrames(t.getBufferSizeInFrames()+en.rate/50);}}
            if(now-stats>=30000){Log.i(MainActivity.TAG,"phone sound: cpu "+String.format(java.util.Locale.US,"%.1f",cpu/1e6/(frames*1000.0/en.rate)*100)+" % of a core, dry "+dry+", holds "+(t==null?0:t.getBufferSizeInFrames()*1000/en.rate)+" ms, age "+age);stats=now;cpu=frames=0;}
        }}catch(java.io.IOException e){Log.w(MainActivity.TAG,"phone sound file",e);}
        catch(RuntimeException e){Log.w(MainActivity.TAG,"phone sound",e);state("소리 재생 실패");}
        finally{if(t!=null){if(track==t)track=null;hush(t);t.release();}if(en!=null)en.close();if(file!=null)try{file.close();}catch(java.io.IOException e){/* full */}if(claimed)a.send(Frame.psound(false));if(player==me)player=null;}
    }

    // ---- 지연 재기: five short sweeps to the car, heard by the phone's microphone (only when the user presses it) ----
    private volatile boolean measuring;
    boolean measuring(){return measuring;}
    /** ms last measured (0: never): from handing the sound to Android until the microphone hears it from the car. */
    int lag(){return a.prefs.getInt("phone_sound_lag",0);}
    void measure(){
        if(measuring)return;measuring=true;
        new Thread("sound-lag"){public void run(){String r="측정 실패";
            try{SystemClock.sleep(600);r=probe();}catch(RuntimeException e){Log.w(MainActivity.TAG,"sound lag",e);}
            measuring=false;final String m=r;a.runOnUiThread(new Runnable(){public void run(){a.toast(m);if(a.screen!=null)a.screen.refresh();}});}}.start();
    }
    private String probe(){
        final int rate=LagProbe.RATE,gap=rate*3/2;AudioTrack t=null;AudioRecord r=null;
        if(fake||!carOut())return "차 블루투스 오디오 연결 안 됨";
        try{
            final int total=rate/2+gap*(LagProbe.TIMES+1);final short[] rec=new short[total];
            r=new AudioRecord(android.media.MediaRecorder.AudioSource.VOICE_RECOGNITION,rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(rate,AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT)));
            if(r.getState()!=AudioRecord.STATE_INITIALIZED)return "마이크 사용 불가";
            t=open(rate,1);track=t;short[] quiet=new short[441],sweep=new short[LagProbe.LEN];for(int i=0;i<sweep.length;i++)sweep[i]=(short)(LagProbe.SWEEP[i]*10000);
            r.startRecording();t.play();final long[] sent=new long[LagProbe.TIMES];final AudioRecord mic=r;final long[] zero={0};
            Thread in=new Thread("sound-lag-mic"){public void run(){AudioTimestamp ts=new AudioTimestamp();
                for(int n=0,k;n<total;n+=k){k=mic.read(rec,n,Math.min(4410,total-n));if(k<=0)return;
                    if(mic.getTimestamp(ts,AudioTimestamp.TIMEBASE_MONOTONIC)==AudioRecord.SUCCESS)zero[0]=ts.nanoTime-ts.framePosition*1000000000L/rate;}}};
            in.start();long end=SystemClock.uptimeMillis()+500;
            for(int k=0;k<LagProbe.TIMES;k++){
                while(SystemClock.uptimeMillis()<end)if(t.write(quiet,0,quiet.length)<=0)return "차 블루투스 오디오 끊김";
                if(!routed(t))return "차로 나가는 소리 아님";
                sent[k]=System.nanoTime();if(t.write(sweep,0,sweep.length)<=0)return "차 블루투스 오디오 끊김";end=SystemClock.uptimeMillis()+gap*1000L/rate;}
            try{in.join(12000);}catch(InterruptedException e){return "측정 실패";}
            if(zero[0]==0||in.isAlive())return "마이크 사용 불가";
            int[] ms=new int[LagProbe.TIMES];
            for(int k=0;k<ms.length;k++){int s=LagProbe.find(rec,(int)((sent[k]-zero[0])*rate/1000000000L),rate);ms[k]=s<0?-1:(int)(s*1000L/rate);}
            int m=LagProbe.middle(ms);Log.i(MainActivity.TAG,"sound lag "+java.util.Arrays.toString(ms)+" -> "+m+" ms, link rtt "+a.rtt);
            if(m<0)return "소리 못 찾음 · 차 음량 올리고 다시";
            a.prefs.edit().putInt("phone_sound_lag",m).apply();return com.veloster.vehicle.PhoneText.tr("소리 지연")+" "+m+" ms";
        }finally{track=null;if(t!=null){hush(t);t.release();}if(r!=null){try{r.stop();}catch(IllegalStateException e){/* never started */}r.release();}}
    }
}
