package com.veloster.vehicle;

import java.io.*;

public class CpuWatchTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static void put(File f,String s)throws IOException{FileOutputStream o=new FileOutputStream(f);o.write(s.getBytes("US-ASCII"));o.close();}
    public static void main(String[] a)throws Exception{
        File s=File.createTempFile("sched",""),p=File.createTempFile("stat","");
        put(s,"1000000000 5000000000 77\n");put(p,"cpu  100 0 100 800 0 0 0 0 0 0\ncpu0 1 2 3 4\n");
        CpuWatch w=new CpuWatch(s.getPath(),p.getPath());check(w.since(5).equals(""),"nothing marked yet");w.mark(1000);put(s,"1020000000 5280000000 99\n");
        check(w.since(1312).equals(", since the last block 312 ms: ran 20, waited for a CPU 280, slept 12"),w.since(1312));
        // the time that went into making the block itself (before: "since the last block 0 ms" and nothing to tell the cause by)
        w.begin(2000);w.made(2015);w.put(2340);put(s,"1340000000 5285000000 120\n");w.mark(2350);
        check(w.since(2350).equals(", since the last block 0 ms: ran 0, waited for a CPU 0, slept 0; making it 350 ms (synth 15, ring 325, track 10): ran 320, waited 5, slept 25"),w.since(2350));
        check(!w.load(),"the first reading has nothing to compare with");put(p,"cpu  600 0 580 820 0 0 0 0 0 0\n");check(!w.load()&&!w.shed,"once is not enough");
        put(p,"cpu  1100 0 1070 830 0 0 0 0 0 0\n");check(w.load()&&w.shed,"1 % idle twice: half the rate");
        for(int i=0;i<11;i++)check(!w.step(.3),"not back within a minute");check(!w.step(.1)&&w.shed,"a busy moment starts the minute again");
        for(int i=0;i<11;i++)w.step(.3);check(w.shed&&w.step(.3)&&!w.shed,"a calm minute: back");check(!w.step(.03)&&!w.step(.1)&&!w.step(.03)&&!w.shed,"twice running");
        w.close();s.delete();p.delete();CpuWatch none=new CpuWatch("/no/such","/no/such");none.mark(1);check(none.since(2).equals("")&&!none.load(),"no such files");none.close();
        System.out.println("CpuWatchTest OK");
    }
}
