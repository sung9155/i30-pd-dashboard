package com.veloster.vehicle;

/** Measured inputs and synthesized RPM stay separate. No I/O on the mixer. */
final class UserV6Cut {
    private final UserV6 voice;
    private final double dt;
    private double target, raw, gain=1, phase;
    boolean limiting;
    int cuts;
    private double period=.094, closed=.041;
    private int seed=0x35acf217;
    UserV6Cut(double rate){voice=new UserV6(rate);dt=1/rate;}
    private double unit(){
        int z=seed;z^=z<<13;z^=z>>>17;seed=z^(z<<5);
        return (seed>>>8)/16777216.;
    }
    void set(double rpm,double pedal,double boost,int gear,boolean dct){
        int ceiling=UserSynth.maxRpm();
        boolean valid=gear!=14&&rpm>300&&rpm<15000;
        raw=valid?Math.min(rpm,ceiling):0;
        boolean limit=valid&&rpm>=ceiling-50&&pedal>.35&&pedal<=1;
        if(limit&&!limiting)phase=period;
        limiting=limit;
        target=valid?raw+500:Double.NaN;
        voice.set(target,pedal,boost,gear,dct);
    }
    boolean running(){return voice.running();}
    double measured(){return raw;}
    double pitch(){return voice.currentRpm();}
    void render(float[] out,int off,int n,double volume){
        voice.render(out,off,n,volume);
        if(!limiting&&gain==1)return;
        for(int i=off;i<off+n;i++){
            // Ignition attenuation only. No exhaust impulse or ALS path.
            if(limiting&&phase>=period){
                phase-=period;period=.081+.024*unit();closed=period*(.38+.12*unit());cuts++;
            }
            boolean cut=limiting&&phase<closed;
            gain+=((cut?.27:1)-gain)*Math.min(1,dt/(cut?.003:.006));
            if(!limiting&&gain>.99999)gain=1;
            out[i]*=(float)gain;phase+=dt;
        }
    }
}
