package com.veloster.vehicle;

import com.i30pd.seconddisplay.PhoneSoundRule;
import java.util.Map;

/** An engine sound made on the phone from rpm, pedal, boost, speed and gear: one of the owner's synthesizers (SynthRig, the
 *  dashboard's own library) as its page plays it, 44.1 kHz stereo with the reverb at the whole rate, no cut, no tone; a phone that
 *  cannot keep up goes lighter by itself (level). The old sound (EngineSynth, 11.025 kHz mono) where the settings say so (미리듣기
 *  of the car's) or the library does not open. The audio thread's. */
public final class PhoneEngine {
    /** What the synthesizer runs ahead of the car's rpm. The whole delay is 0.23 to 0.41 s, but on the drives recorded so far
     *  looking further ahead than this was worse at a steady speed and at the shifts (12-23, docs/PHONE_ENGINE_SOUND_ko.md). */
    static final double LEAD=.15;
    /** 0: as the pages. 1: the reverb at half the rate, 2: 22.05 kHz too, as the head unit does. Never back up while the app runs. */
    public static volatile int level;
    /** Frames a block: 23 ms in every case. */
    public final int rate,channels,block;
    private final SynthRig rig;private final EngineSynth old;private final float[] f;private final int kind,at;
    private Map<String,Object> had;private int[] set;private long busy,made;
    /** 미리듣기: also the volume and an engine at 0 % as set, no looking ahead. */
    public boolean preview;
    public double volume=SettingsLayout.SOUND_DEFAULT[0]/100.0;
    private PhoneEngine(int kind){this.kind=kind;at=level;SynthRig r=SynthRig.open(kind,at==2?22050:44100,at==2?512:1024,at==0);
        rig=r;old=r==null?new EngineSynth():null;rate=r==null?EngineSynth.RATE:at==2?22050:44100;channels=r==null?1:2;block=r==null?256:rate*1024/44100;f=r==null?new float[block]:null;}
    public static PhoneEngine open(Map<String,Object> v){return new PhoneEngine(SynthSet.read(v)[SynthSet.KIND.at]);}
    /** The settings need another one (the other synthesizer), or this phone a lighter one. */
    public boolean other(Map<String,Object> v){return rig!=null&&at!=level||v!=had&&SynthSet.read(v)[SynthSet.KIND.at]!=kind;}
    /** This phone can play the synthesizers. */
    public static boolean can(){return SynthRig.there();}
    /** The library's sound, not the old one. */
    public boolean synth(){return rig!=null;}
    /** One block of pcm. v: the settings (the same map while nothing changed). rpm NaN: the engine off. pedal 0..1. */
    public boolean render(Map<String,Object> v,double rpm,double pedal,double boost,double kmh,int gear,double redline,boolean dct,short[] pcm){
        if(v!=had){had=v;if(rig!=null)set=SynthSet.read(v);else if(preview)SoundSettings.apply(v,old);else SoundSettings.voice(v,old);
            if(preview)volume=SoundSettings.get(v,SoundSettings.row("engine_sound_volume"))/100.0;}
        if(rig==null){old.redline=redline;old.set(rpm,pedal,Double.isNaN(boost)?0:boost,gear,dct,kmh);old.render(f,0,block,volume);
            for(int i=0;i<block;i++)pcm[i]=(short)Math.round(Math.max(-1,Math.min(1,f[i]))*32767);return true;}
        long t0=System.nanoTime();
        double[] in=rig.in;in[SynthRig.RPM]=rpm;in[SynthRig.PEDAL]=pedal;in[SynthRig.BOOST]=boost;in[SynthRig.SPEED]=kmh;in[SynthRig.REDLINE]=redline;in[SynthRig.LEAD]=preview?0:LEAD;
        in[SynthRig.GEAR]=gear;in[SynthRig.DCT]=dct?1:0;in[SynthRig.VOLUME]=volume;in[SynthRig.Y0]=in[SynthRig.Y1]=in[SynthRig.G0]=in[SynthRig.G1]=1;in[SynthRig.CUT]=in[SynthRig.TONE]=0;
        rig.set(set,android.os.SystemClock.uptimeMillis());boolean ok=rig.render(null,0,pcm,block);
        busy+=System.nanoTime()-t0;made+=block;
        if(made>=5L*rate){double load=busy/1e9/(made/(double)rate);int to=PhoneSoundRule.lighter(at,load);busy=made=0;
            if(to>level){level=to;android.util.Log.i("SecondDisplay","phone engine: "+Math.round(load*100)+" % of the time to make it, lighter: "+(to==1?"half-rate reverb":"22.05 kHz"));}}
        return ok;
    }
    /** 시연 주행 from the next block on (SynthRig.lap); render's values are not used then. */
    public void lap(int on){if(rig!=null)rig.lap(on);}
    /** 시연 주행's rpm, throttle, brake, gear, km/h. */
    public boolean lapNow(double[] o){return rig!=null&&rig.lapNow(o);}
    public void close(){if(rig!=null)rig.close();}
}
