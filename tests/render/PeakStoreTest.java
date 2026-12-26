package com.veloster.vehicle;

import java.io.File;
import java.nio.file.Files;

/** 최고값 이어 가기 (owner 12-25): the app started again on the way goes on with this drive's peaks, power and torque with their
 *  rpm too; another boot, over ten minutes, a cleared one and a broken file do not. Written only when a peak changed. */
public final class PeakStoreTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    private static boolean is(int s,float v){float x=Peaks.value(s);return Float.isNaN(v)?Float.isNaN(x):Math.abs(x-v)<.01f;}
    private static PeakStore.Boot boot(final String id){return new PeakStore.Boot(){public String id(){return id;}};}
    /** A new process: nothing in memory, the store over the same file. */
    private static PeakStore start(File f,String id,long now)throws Exception{fresh();PeakStore s=new PeakStore(f,new DriveStats(),boot(id),now);s.settle();return s;}
    private static void fresh()throws Exception{Peaks.clear();java.lang.reflect.Field l=Telemetry.Peak.class.getDeclaredField("lastAt");l.setAccessible(true);
        l.setLong(Telemetry.POWER_PEAK,Long.MIN_VALUE);l.setLong(Telemetry.TORQUE_PEAK,Long.MIN_VALUE);}
    private static void drive(Telemetry m,PeakStore s,long t,float cool,float ps,float nm){
        for(int i=0;i<8;i++){long n=t+i*81;m.tm(2,cool,true,n);m.tm(7,100,true,n);m.tm(0,4000,true,n);m.tm(Telemetry.POWER,ps,true,n);m.tm(Telemetry.TORQUE,nm,true,n);
            Peaks.feed(m.snapshot(n),n);s.tick(n);}}
    /** 기록 (owner 12-26): this drive's runs and peaks there go on under the same rule as Peaks. */
    private static void records()throws Exception{
        File dir=Files.createTempDirectory("records").toFile(),f=new File(dir,"peaks");long t=100000;
        DriveStats d=new DriveStats();fresh();PeakStore s=new PeakStore(f,d,boot("A"),t);s.settle();
        for(int i=0;i<=200;i++){long n=t+i*100;float v=Math.min(110,40+i*.5f);d.update(n,v,n,3000,.8f,.3f,.1f,n,90);feed(n);s.tick(n);}   // 60 -> 100 at 5 km/h a second
        float run=d.best[1];check(Math.abs(run-8)<.1f&&d.maxSpeed==110,"a run of 8 s: "+run);
        s.settle();long end=t+20000;   // killed without a word: a finished run is on the disk at once
        d=new DriveStats();fresh();s=new PeakStore(f,d,boot("A"),end+5000);s.settle();check(d.best[1]==run&&d.last[1]==run,"60 -> 100 after a restart: "+d.best[1]);
        for(int i=0;i<700;i++){long n=end+6000+i*100;d.update(n,50,n,1500,0,0,0,n,90);feed(n);s.tick(n);}s.settle();
        check(d.maxSpeed>=100&&d.maxRpm==3000&&d.maxLat==.3f&&Float.isNaN(d.best[0]),"its peaks too: "+d.maxSpeed+" "+d.maxRpm);
        end+=76000;
        d=new DriveStats();fresh();d.update(end,120,end,1000,0,0,0,end,90);s=new PeakStore(f,d,boot("A"),end+10);s.settle();check(d.maxSpeed==120&&d.maxRpm==3000&&d.best[1]==run,"under what came in since: the higher stays");
        d=new DriveStats();fresh();s=new PeakStore(f,d,boot("B"),end);s.settle();check(Float.isNaN(d.maxSpeed)&&Float.isNaN(d.best[1]),"another boot: a new drive");
        d=new DriveStats();fresh();s=new PeakStore(f,d,boot("A"),end+Peaks.IDLE_MS+9000);s.settle();check(Float.isNaN(d.maxSpeed),"over ten minutes: a new drive");
        d=new DriveStats();fresh();s=new PeakStore(f,d,boot("A"),end+Peaks.IDLE_MS-120000);s.settle();check(d.maxSpeed>=100,"eight minutes: goes on");
        long n=end+20000+Peaks.IDLE_MS;d.update(n,30,n,900,0,0,0,n,90);check(d.maxSpeed==30&&Float.isNaN(d.best[1]),"but the first reading came after ten: a new drive");
        d.update(n+100,31,n+100,900,0,0,0,n+100,90);n+=Peaks.IDLE_MS+5000;d.update(n,20,n,900,0,0,0,n,90);check(d.maxSpeed==20,"ten minutes without a reading in one run of the app: a new drive, as 전체 조망");
        for(int i=0;i<700;i++){n+=1000;d.update(n,i==0?90:0,n,800,0,0,0,n,90);}check(d.maxSpeed==90,"standing with the engine on for eleven minutes is the same drive");
        for(File x:dir.listFiles())x.delete();dir.delete();
    }
    private static void feed(long n){Telemetry m=new Telemetry();m.tm(2,90,true,n);Peaks.feed(m.snapshot(n),n);}
    public static void main(String[] a)throws Exception{
        records();
        File dir=Files.createTempDirectory("peaks").toFile(),f=new File(dir,"peaks");long t=100000;
        PeakStore s=start(f,"A",t);Telemetry m=new Telemetry();
        Telemetry.speedScale=.95f;   // 실제 속도로 표시: kept as read, not scaled twice
        drive(m,s,t,104,120,265);s.settle();
        drive(m,s,t+60000,104,120,265);s.settle();check(f.length()>0&&is(2,104),"kept: "+Peaks.kept());int w=s.writes;
        for(int i=2;i<6;i++)drive(m,s,t+i*60000L,104,120,265);s.settle();check(s.writes==w,"nothing changed, nothing written: "+(s.writes-w));
        for(int i=6;i<30;i++)drive(m,s,t+i*60000L,90,50,100);s.settle();check(s.writes-w<=5&&s.writes>w,"a steady drive: only its time, every five minutes: "+(s.writes-w));
        long end=t+30*60000L;String max=Telemetry.TORQUE_PEAK.text(true,true);

        s=start(f,"A",end+5000);check(is(2,104)&&is(7,95)&&is(Telemetry.POWER,120)&&is(Telemetry.TORQUE,265)&&max.equals(Telemetry.TORQUE_PEAK.text(true,true)),"started again: "+Peaks.kept());
        m=new Telemetry();drive(m,s,end+6000,91,60,110);check(is(2,104)&&is(Telemetry.TORQUE,265)&&is(Telemetry.POWER,120),"still there with new readings");
        drive(m,s,end+7000,106,60,280);check(is(2,106)&&is(Telemetry.TORQUE,280),"and goes up");
        s.save();s.settle();s=start(f,"A",end+9000);check(is(2,106)&&is(Telemetry.TORQUE,280),"going down: kept at once");
        drive(new Telemetry(),s,end+10000,107,60,110);s.last(1000);s=start(f,"A",end+11000);check(is(2,107),"a crash: kept on the way out");

        byte[] good=Files.readAllBytes(f.toPath());
        s=start(f,"B",end+11000);check(is(2,Float.NaN)&&is(Telemetry.TORQUE,Float.NaN),"another boot: a new drive");
        s=start(f,"",end+11000);check(is(2,Float.NaN),"no boot id: nothing");drive(new Telemetry(),s,end+11000,70,1,1);s.save();s.settle();check(java.util.Arrays.equals(good,Files.readAllBytes(f.toPath())),"and nothing written");
        s=start(f,"A",end+10700+Peaks.IDLE_MS);check(is(2,Float.NaN),"over ten minutes: a new drive");
        s=start(f,"A",1000);check(is(2,Float.NaN),"a time to come: a new drive");
        s=start(f,"A",end+10000+Peaks.IDLE_MS-60000);check(is(2,107),"nine minutes: goes on");
        drive(new Telemetry(),s,end+20000+Peaks.IDLE_MS,60,20,30);check(is(2,60)&&is(Telemetry.TORQUE,30),"but the first reading came after ten: a new drive "+Peaks.kept());

        for(int i=0;i<good.length;i++){byte[] b=good.clone();b[i]^=1;Files.write(f.toPath(),b);start(f,"A",end+11000);check(is(2,Float.NaN),"one bit off at "+i+": "+Peaks.kept());}
        for(int n:new int[]{0,1,9,good.length/2,good.length-1}){Files.write(f.toPath(),java.util.Arrays.copyOf(good,n));start(f,"A",end+11000);check(is(2,Float.NaN),"cut at "+n);}
        Files.write(f.toPath(),new byte[9000]);start(f,"A",end+11000);check(is(2,Float.NaN),"not ours");

        // clearing: the file at once (not at the next minute), one or all; before the file was read, too
        Files.write(f.toPath(),good);s=start(f,"A",end+11000);m=new Telemetry();drive(m,s,end+12000,80,10,10);
        Peaks.reset(2);drive(m,s,end+13000,81,10,10);s.settle();s=start(f,"A",end+14000);check(is(2,81)&&is(Telemetry.TORQUE,280),"MAX 지움: "+Peaks.kept());
        Peaks.clear();m=new Telemetry();drive(m,s,end+15000,75,10,10);s.settle();s=start(f,"A",end+16000);check(is(2,75)&&!(Peaks.value(Telemetry.TORQUE)>10),"최고값 지우기: "+Peaks.kept());
        Files.write(f.toPath(),good);fresh();final java.util.concurrent.CountDownLatch go=new java.util.concurrent.CountDownLatch(1);
        s=new PeakStore(f,new DriveStats(),new PeakStore.Boot(){public String id(){try{go.await();}catch(InterruptedException e){}return "A";}},end+11000);
        Peaks.clear();go.countDown();s.settle();check(is(2,Float.NaN),"cleared while the file was being read");
        Peaks.clear();Telemetry.speedScale=1;for(File x:dir.listFiles())x.delete();dir.delete();
        System.out.println("PASS: peaks kept over a restart (same boot, ten minutes, cleared, broken)");
    }
}
