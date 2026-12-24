package com.veloster.vehicle;

import org.teavm.jso.JSExport;
import org.teavm.jso.typedarrays.Int8Array;

/** The stable app's engine sounds for the install page: EngineSynth's engines and exhausts as they are (the app's own defaults,
 *  no latency compensation), and 차분한 순정+ (ExhaustEngine) from the page's smaller copy of its loops (calm.py). */
public final class WebSynth {
    private static EngineSynth synth;private static ExhaustEngine pack,calm;private static float[] out=new float[0];
    public static void main(String[] a){}
    @JSExport public static int engines(){return EngineSynth.engines();}
    @JSExport public static int exhausts(){return EngineSynth.exhausts();}
    /** engine 0..engines()-1; -1: 차분한 순정+, silent until pack() has its loops. */
    @JSExport public static void open(double rate,int engine,int exhaust){
        if(engine<0){synth=null;calm=pack==null?null:new ExhaustEngine(pack);if(calm!=null)calm.lead=0;}
        else{calm=null;synth=new EngineSynth(rate,EngineSynth.voice(engine,exhaust));}}
    @JSExport public static void set(double rpm,double pedal,double boost,int gear){
        if(synth!=null)synth.set(rpm,pedal,boost,gear,true);else if(calm!=null)calm.set(rpm,pedal,gear);}
    @JSExport public static float[] render(int n,double volume){
        if(out.length!=n)out=new float[n];
        if(synth!=null)synth.render(out,0,n,volume);else if(calm!=null){calm.volume=volume;calm.render(out,0,n);}else java.util.Arrays.fill(out,0);
        return out;}

    // ---- calm.bin: count, then {layer 0 off · 1 on · 2 thump, rpm, samples, first sample, step index, IMA ADPCM nibbles low first};
    // layer + 128: the samples themselves ----
    private static Int8Array b;private static int at;
    private static int u8(){return b.get(at++)&255;}
    private static int u16(){int v=u8();return v|u8()<<8;}
    private static int u32(){int v=u16();return v|u16()<<16;}
    @JSExport public static void pack(Int8Array bytes){
        b=bytes;at=0;int n=u16();java.util.List<java.util.List<RecordedEngine.Layer>> l=new java.util.ArrayList<>();for(int i=0;i<3;i++)l.add(new java.util.ArrayList<>());
        for(int i=0;i<n;i++){int layer=u8();double rpm=u32()/1000.0;short[] s=new short[u32()];
            if(layer>127){for(int j=0;j<s.length;j++)s[j]=(short)u16();}
            else{int v=(short)u16(),k=u8(),two=0;for(int j=0;j<s.length;j++){int c;if((j&1)==0){two=u8();c=two&15;}else c=two>>4;v=step(v,k,c);k=index(k,c);s[j]=(short)v;}}
            l.get(layer&127).add(new RecordedEngine.Layer(s,rpm,rpm));}
        short[][] thumps=new short[l.get(2).size()][];for(int i=0;i<thumps.length;i++)thumps[i]=l.get(2).get(i).pcm;
        pack=new ExhaustEngine(new LoopEngine(l.get(0).toArray(new RecordedEngine.Layer[0]),l.get(1).toArray(new RecordedEngine.Layer[0]),EngineSynth.RATE),thumps);b=null;}
    private static final int[] STEP={7,8,9,10,11,12,13,14,16,17,19,21,23,25,28,31,34,37,41,45,50,55,60,66,73,80,88,97,107,118,130,143,157,173,190,209,230,253,279,307,337,371,408,449,494,544,598,658,724,796,876,963,1060,1166,1282,1411,1552,1707,1878,2066,2272,2499,2749,3024,3327,3660,4026,4428,4871,5358,5894,6484,7132,7845,8630,9493,10442,11487,12635,13899,15289,16818,18500,20350,22385,24623,27086,29794,32767},
        INDEX={-1,-1,-1,-1,2,4,6,8};
    private static int step(int v,int k,int c){int s=STEP[k],d=s>>3;if((c&4)!=0)d+=s;if((c&2)!=0)d+=s>>1;if((c&1)!=0)d+=s>>2;v+=(c&8)!=0?-d:d;return v<-32768?-32768:v>32767?32767:v;}
    private static int index(int k,int c){k+=INDEX[c&7];return k<0?0:k>88?88:k;}
}
