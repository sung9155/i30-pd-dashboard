package com.i30pd.seconddisplay;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import com.veloster.vehicle.PhoneEngine;
import java.util.Map;

/** PhoneEngine on the phone's own output, at the media volume: 재생 엔진음 (ReplaySound) and 미리듣기 (SoundSheet). */
abstract class EnginePlay {
    abstract boolean on();
    /** The sound's settings; another map: changed. */
    abstract Map<String,Object> voice();
    /** How loud, 0..1 (폰 엔진음 크기); a change is ramped. */
    float level(){return 1;}
    /** The next block into pcm. */
    abstract void render(PhoneEngine en,Map<String,Object> voice,short[] pcm);
    /** Until on() is false. The calling thread's; its writes keep the pace. */
    @SuppressWarnings("deprecation")
    final void run(MainActivity a){
        PhoneEngine en=null;AudioTrack t=null;short[] pcm=null;int loud=0,made=0;float gain=0;Map<String,Object> use=null;
        try{while(true){boolean go=on();Map<String,Object> v=voice();
            if(!go&&(en==null||gain<=0))return;   // ended: faded out first
            boolean swap=en!=null&&en.other(v);   // the other synthesizer: this one faded out first, the track kept
            if(en==null||swap&&gain<=0){int was=en==null?0:en.rate*en.channels;if(en!=null)en.close();com.veloster.vehicle.UserV6Load.prepare(a);en=PhoneEngine.open(v);swap=false;pcm=new short[en.block*en.channels];gain=0;
                if(t!=null&&en.rate*en.channels!=was){stop(t);t=null;}}
            if(t==null){
                int mask=en.channels==2?AudioFormat.CHANNEL_OUT_STEREO:AudioFormat.CHANNEL_OUT_MONO,min=AudioTrack.getMinBufferSize(en.rate,mask,AudioFormat.ENCODING_PCM_16BIT);
                t=new AudioTrack(AudioManager.STREAM_MUSIC,en.rate,mask,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,pcm.length*2*4),AudioTrack.MODE_STREAM);
                if(t.getState()!=AudioTrack.STATE_INITIALIZED){a.toast("소리 재생 실패");return;}
                t.play();}
            if(!swap)use=v;render(en,use,pcm);
            float g=gain;gain=PhoneSoundRule.step(gain,go&&!swap?level():0,en.block,en.rate);
            if(g<1||gain<1)for(int i=0,ch=en.channels;i<en.block;i++){float k=g+(gain-g)*i/en.block;for(int c=0;c<ch;c++)pcm[i*ch+c]=(short)(pcm[i*ch+c]*k);}
            if(a.phoneSound.fake||a.phoneSound.silent){   // a test: made, never heard
                for(short x:pcm)loud=Math.max(loud,Math.abs(x));java.util.Arrays.fill(pcm,(short)0);
                if((made+=en.block)>=2*en.rate){android.util.Log.i(MainActivity.TAG,"engine play: "+(en.synth()?"synthesizer":"old sound")+" "+en.rate+" Hz, peak "+loud+", not heard (test)");made=loud=0;}}
            if(t.write(pcm,0,pcm.length)<0)return;
        }}catch(RuntimeException e){android.util.Log.w(MainActivity.TAG,"engine play",e);}
        finally{stop(t);if(en!=null)en.close();}
    }
    private static void stop(AudioTrack t){if(t!=null){try{t.stop();}catch(IllegalStateException e){/* never started */}t.release();}}
}
