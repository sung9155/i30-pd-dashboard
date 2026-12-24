package com.veloster.vehicle;

import java.io.*;
import java.nio.*;
import java.nio.file.*;

/** The same drive through the app's own classes, as raw floats: Ref <pack folder> <out file>. check.mjs compares synth.js with it. */
public final class Ref {
    public static void main(String[] a)throws Exception{
        final File dir=new File(a[0]);ByteBuffer o=ByteBuffer.allocate(45*120*551*4).order(ByteOrder.LITTLE_ENDIAN);
        ExhaustEngine calm=ExhaustEngine.open(new EngineSamplePack.Files(){public InputStream open(String n)throws IOException{return new FileInputStream(new File(dir,n));}});calm.lead=0;calm.volume=.7;
        for(int v=0;v<45;v++){EngineSynth s=v<44?new EngineSynth(11025,EngineSynth.voice(v/4,v%4)):null;float[] b=new float[551];
            for(int i=0;i<120;i++){double t=i/20.0,rpm=t<1?800:t<4?800+(t-1)*1800:Math.max(800,6200-(t-4)*2700),p=t<1?0:t<4?.8:0;int g=t<2.5?3:4;
                if(s!=null){s.set(rpm,p,p,g,true);s.render(b,0,551,.7);}else{calm.set(rpm,p,g);calm.render(b,0,551);}
                for(float x:b)o.putFloat(x);}}
        Files.write(Paths.get(a[1]),o.array());
    }
}
