package com.veloster.vehicle;

import android.content.Context;
import android.os.SystemClock;

/** 카세트's 테이프 소리 (tape_sound, off by default; owner 12-26): one sound as the old tape goes out, one as the next comes in, on an
 *  album change only (CassetteCluster.tapeCue: never for a side turned over), while the 카세트 screen shows. It is the least of the
 *  app's sounds: every alert takes over from it (ShiftBeep.send, EngineSound.mixTape), it plays beside the music or not at all (ShiftBeep.openMix), and the head unit's own voices (guidance,
 *  calls: SoundYield over the micom listener, held only while the screen shows) keep it silent and stop it. Without that listener
 *  nothing plays. ponytail: a voice already speaking when the screen opens is not known until its next event. */
final class TapeSound {
    private volatile SoundYield voices;private EngineSound.MicomListener ears;   // ears: the worker's, one at a time
    private volatile boolean busy,refused,wanted;private boolean shown,ringing;private EngineSound rode;
    /** Main thread, with every pass of the dashboard: show = 카세트 in view. mix: the engine sound to ride on, or null. */
    void tick(boolean show,final Context c,EngineSound mix,ShiftBeep beep,float vol){
        show&=CassetteCluster.tapeSound&&SettingsLayout.TAPE_SOUND;int k=CassetteCluster.tapeCue;CassetteCluster.tapeCue=0;
        if(show!=shown){shown=show;refused=false;k=0;}
        wanted=show;
        if(show!=(voices!=null)&&!busy&&!refused){busy=true;
            new Thread("tape-sound"){@Override public void run(){try{while(!refused&&wanted!=(voices!=null))listen(wanted,c);}finally{busy=false;}}}.start();}
        SoundYield v=voices;boolean quiet=!show||v==null||mix!=rode||v.yielding(SystemClock.uptimeMillis());rode=mix;   // the engine sound came or went: the path changed hands
        if(quiet){if(ringing){ringing=false;beep.tapeOff(mix);}}
        else if(k!=0)ringing|=beep.playTape(mix,k,vol);
    }
    private void listen(boolean open,Context c){
        if(open){
            ShiftBeep.loadTape(c);SoundYield v=new SoundYield(SoundYield.STOP);
            ears=EngineSound.MicomListener.register(v,SoundYield.SYSTEM_ALARM);
            if(ears==null){refused=true;return;}
            ShiftBeep.voices=v;voices=v;
        }else{voices=null;ShiftBeep.voices=null;if(ears!=null)ears.unregister();ears=null;}
    }
}
