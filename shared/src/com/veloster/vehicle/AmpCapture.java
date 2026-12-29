package com.veloster.vehicle;

import android.media.audiofx.Visualizer;
import android.os.SystemClock;

/** All audio-effect calls run off the UI thread. Switching sources detaches the old buffer immediately. */
final class AmpCapture implements Runnable {
    private volatile AmpSpectrum current;
    private Thread worker;
    // Worker-only. Retry quickly during Bluetooth handoff, then back off if it stays unavailable.
    private int retryMs;
    private static int initialRetry(AmpSpectrum target){
        return target.session==AmpSpectrum.BLUETOOTH?250:4000;
    }

    /** How often the sound is read (N앰프 too since 12-29, after upstream 310a875b; its 12 ms is not taken, never measured on the
     *  head unit), and the wait after a read that gave nothing. */
    static final int DECK_MS=25,MISS_MS=50;
    /** The wait until the next read, lateMs after this one was due: the reads and a late wake do not add up, and after a
     *  stall it goes on from now instead of catching up (from upstream e3adaba9). */
    static int deckWait(long lateMs){return (int)Math.max(2,DECK_MS-lateMs);}
    AmpSpectrum select(int session){return select(session,false,false);}
    AmpSpectrum select(int session,boolean asPlayed){return select(session,asPlayed,true);}
    /** asPlayed: the waveform at the level it plays, for 카세트's music needles (from upstream 576937e8). A change of it is a new
     *  capture with a new effect, so neither screen keeps the other's levels. */
    private synchronized AmpSpectrum select(int session,boolean asPlayed,boolean deck){
        if(current==null?session!=0:current.session!=session||current.asPlayed!=asPlayed||current.deck!=deck){
            current=session==0?null:new AmpSpectrum(session,asPlayed,deck);
            notifyAll();
            if(worker==null&&current!=null){
                worker=new Thread(this,"N-Amp FFT");
                worker.start();
            }
        }
        return current;
    }
    private synchronized boolean waitFor(AmpSpectrum target,int ms){
        if(current==target)try{wait(ms);}catch(InterruptedException ignored){}
        return current==target;
    }
    public void run(){
        AmpSpectrum previous=null;
        for(;;){
            AmpSpectrum target;
            synchronized(this){
                target=current;
                if(target==null){worker=null;return;}
            }
            if(target!=previous){previous=target;retryMs=initialRetry(target);}
            try{capture(target);}
            catch(SecurityException denied){waitFor(target,30000);}
            catch(RuntimeException unavailable){
                waitFor(target,retryMs);
                retryMs=Math.min(4000,retryMs*2);
            }
            catch(LinkageError missing){waitFor(target,30000);}
        }
    }
    private void capture(AmpSpectrum target){
        Visualizer effect=new Visualizer(target.session);
        boolean enabled=false,scaled=false;
        try{
            int[] sizes=Visualizer.getCaptureSizeRange();
            // Reuse a running effect without calling setCaptureSize or setEnabled.
            // Android can still disable a shared effect when a handle is released.
            boolean running=effect.getEnabled();
            int n=running?effect.getCaptureSize():Math.min(1024,sizes[1]);
            if(n<128||n<sizes[0]||n>sizes[1]||(!running&&effect.setCaptureSize(n)!=Visualizer.SUCCESS))
                throw new IllegalStateException();
            byte[] fft=new byte[n],wave=new byte[n];
            if(current!=target)return;
            if(!running){
                // The default capture lifts a quiet passage to full scale: the peak needle stood in the red. Refused: the default stays.
                if(target.asPlayed)try{scaled=effect.setScalingMode(Visualizer.SCALING_MODE_AS_PLAYED)==Visualizer.SUCCESS;}
                catch(RuntimeException unsupported){}
                if(effect.setEnabled(true)!=Visualizer.SUCCESS)throw new IllegalStateException();
                enabled=true;
            }
            int hz=effect.getSamplingRate()/1000;
            if(hz<8000)throw new IllegalStateException();
            int misses=0;long due=SystemClock.elapsedRealtime();
            while(current==target){
                if(effect.getFft(fft)==Visualizer.SUCCESS){
                    target.accept(fft,effect.getWaveForm(wave)==Visualizer.SUCCESS?wave:null,hz,SystemClock.elapsedRealtime());
                    misses=0;
                    retryMs=initialRetry(target);
                }else if(++misses>=3)throw new IllegalStateException();
                long now=SystemClock.elapsedRealtime();int wait=misses==0?deckWait(now-due):MISS_MS;due=now+wait;
                if(!waitFor(target,wait))return;
            }
        }finally{
            try{
                if(enabled)effect.setEnabled(false);
                if(scaled)effect.setScalingMode(Visualizer.SCALING_MODE_NORMALIZED);   // an effect another handle keeps alive goes on as it was
            }finally{effect.release();}
        }
    }
}
