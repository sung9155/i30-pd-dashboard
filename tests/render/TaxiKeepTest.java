package com.veloster.vehicle;

import java.io.File;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** 택시 운행 이어 가기: the head unit off for under an hour and on again goes on with the trip or its receipt, the time off not
 *  counted; an hour or more, a clock set back, a broken file and a trip put back to vacant start anew; a clock not set yet is
 *  waited for. The wall clock is sim.Clock (scripts/test.py). */
public final class TaxiKeepTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    private static final long MIN=60000,BUILT=sim.Clock.at-86400000L;
    private static File file,apk;private static long up=100000;
    /** One process of the car's app: a meter over the file. */
    private static final class Car{
        final Telemetry m=new Telemetry();final TaxiCluster t=new TaxiCluster();TaxiKeep k;
        /** The process before is gone: nothing of it is written later over this one's file (real life has one process). */
        private static TaxiKeep before;
        Car()throws Exception{if(before!=null)before.settle();t.keep(k=new TaxiKeep(file,apk));k.settle();before=k;}
        /** Ticks of 100 ms at kmh, the wall clock going on with them. */
        Car run(float kmh,float sec){for(int i=0;i<Math.round(sec*10);i++){up+=100;sim.Clock.at+=100;m.tm(7,kmh,true,up);t.background(m.snapshot(up),up);}return this;}
        String line(){return t.line().replaceAll("\"hour\":[-0-9]+","");}
        Object f(String n)throws Exception{java.lang.reflect.Field x=TaxiCluster.class.getDeclaredField(n);x.setAccessible(true);return x.get(t);}
        int fare()throws Exception{return ((TaxiFare)f("fare")).total();}
        boolean hired()throws Exception{return (Boolean)f("hired");}
        float sec()throws Exception{return (Float)f("tripSec");}
        /** The power goes: up starts over, the wall clock on by ms. */
        void off(long ms)throws Exception{k.settle();up=50000;sim.Clock.at+=ms;}
    }
    private static Car trip()throws Exception{if(Car.before!=null)Car.before.settle();file.delete();Car c=new Car();c.run(60,150).run(8,51);check(c.hired()&&c.fare()>4800,"a trip: "+c.line());return c;}
    /** What a trip of trip() is worth when the unit goes off for ms: goes on (true) or starts anew. */
    private static boolean goesOn(long ms)throws Exception{
        Car a=trip();a.t.kept(true);String was=a.line();a.off(ms);
        Car b=new Car().run(0,.1f);boolean on=b.hired();
        if(on)check(b.line().equals(was),"the same numbers, the time off not counted:\n"+was+"\n"+b.line());
        else check(b.sec()==0&&b.fare()<=6800&&b.run(0,1).k!=null&&settled(b)&&!file.exists(),"a new meter, the old file gone: "+b.line());
        return on;
    }
    private static boolean settled(Car c)throws Exception{c.k.settle();return true;}

    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("taxi").toFile();file=new File(dir,"taxi");apk=new File(dir,"a.apk");
        try(ZipOutputStream z=new ZipOutputStream(new java.io.FileOutputStream(apk))){z.putNextEntry(new ZipEntry(BuildOrder.BUILT));z.write(String.valueOf(BUILT/1000).getBytes("US-ASCII"));}
        // 1. the hour
        check(goesOn(5000)&&goesOn(59*MIN)&&goesOn(60*MIN-1000),"under an hour: goes on");
        check(!goesOn(60*MIN)&&!goesOn(60*MIN+1000)&&!goesOn(9*60*MIN),"an hour and more: anew");

        // 2. the power cut without a word: at most the last 10 s are missing; then the trip goes on counting as if never off
        Car a=trip();float sec=a.sec();a.off(20*MIN);
        Car b=new Car().run(60,.1f);check(b.hired()&&b.sec()>sec-10.2f&&b.sec()<=sec+.01f,"power cut: "+sec+" -> "+b.sec());
        java.util.Calendar noon=sim.Clock.calendar();noon.add(java.util.Calendar.DATE,1);noon.set(java.util.Calendar.HOUR_OF_DAY,12);sim.Clock.at=noon.getTimeInMillis();   // no night rate starting between the two: the test ran at any hour (12-27, failed when started near noon)
        a=trip();a.t.kept(true);a.off(10*MIN);b=new Car();a.t.keep=null;a.run(0,.1f);a.run(60,400);b.run(0,.1f);b.run(60,400);
        check(Math.abs(a.fare()-b.fare())==0&&a.f("km").equals(b.f("km")),"the fraction of the next step is kept: "+a.line()+"\n"+b.line());

        // 3. on for over an hour, standing: not reset, and off for a short time after it still goes on
        a=trip();for(int i=0;i<70*60;i++){up+=1000;sim.Clock.at+=1000;a.m.tm(7,0,true,up);a.t.background(a.m.snapshot(up),up);}
        check(a.hired()&&a.sec()>70*60,"70 minutes on: "+a.sec());a.off(5*MIN);b=new Car().run(0,.1f);check(b.hired()&&b.sec()>70*60,"and off for 5: goes on: "+b.k.why()+" "+b.line());

        // 4. the clock
        a=trip();a.t.kept(true);long right=sim.Clock.at;sec=a.sec();a.off(5*MIN);long on=sim.Clock.at;sim.Clock.at=1420070400000L;   // 2015-01-01 until it is set
        b=new Car().run(60,30);check(!b.hired(),"not judged on a clock not set yet");
        sim.Clock.at=on+30000;b.run(60,.1f);check(b.hired()&&Math.abs(b.sec()-sec-30)<.3f,"set: goes on, the 30 s driven meanwhile counted: "+sec+" "+b.sec());
        a=trip();a.t.kept(true);a.off(-10*MIN);b=new Car().run(60,TaxiKeep.WAIT_MS/1000-1);check(!b.hired(),"behind the file: waits");
        b.run(60,3);check(b.hired()&&Math.abs(b.sec()-TaxiKeep.WAIT_MS/1000-2)<1,"set back for good: a new trip, from its first metre: "+b.sec());
        sim.Clock.at=1420070400000L;a=trip();a.t.kept(true);a.off(5*MIN);b=new Car().run(0,.1f);check(!b.hired(),"kept on a clock never set: not used");sim.Clock.at=right+86400000L;

        // 5. broken files, each cut and a changed byte: anew, nothing thrown
        a=trip();a.t.kept(true);a.off(MIN);byte[] good=Files.readAllBytes(file.toPath());
        for(int n=0;n<good.length;n+=7){Files.write(file.toPath(),java.util.Arrays.copyOf(good,n));b=new Car().run(0,.1f);check(!b.hired(),"cut at "+n);b.k.settle();}
        for(int n=0;n<good.length;n+=11){byte[] x=good.clone();x[n]^=1;Files.write(file.toPath(),x);b=new Car().run(0,.1f);check(!b.hired(),"byte "+n);b.k.settle();}
        Files.write(file.toPath(),good);Files.write(new File(dir,"taxi.new").toPath(),java.util.Arrays.copyOf(good,40));
        check(new Car().run(0,.1f).hired(),"cut while writing: the one before is whole");

        // 6. the receipt, then vacant
        a=trip();check(a.t.press("button"),"운행 종료");a.run(0,1);int total=a.fare();String was=a.line();
        for(int i=0;i<90*60;i++){up+=1000;sim.Clock.at+=1000;a.t.background(a.m.snapshot(up),up);}a.t.kept(true);   // 90 min on the receipt, then ACC off
        a.off(30*MIN);TaxiCluster.launchStart=true;TaxiCluster.launch();
        b=new Car().run(0,1);check(!b.hired()&&(Boolean)b.f("ended")&&b.fare()==total&&b.line().equals(was),"the receipt again, not a new trip: "+b.line());
        check(b.t.press("receipt"),"closed");b.run(0,1);b.off(MIN);b=new Car().run(0,1);check(!b.hired()&&!(Boolean)b.f("ended")&&!file.exists(),"vacant stays vacant");

        // 7. 택시 미터 바로 시작: a kept trip goes on, without one a new trip starts
        a=trip();a.t.kept(true);sec=a.sec();a.off(MIN);TaxiCluster.launch();b=new Car().run(0,.1f);check(b.hired()&&b.sec()==sec,"goes on, not anew");
        b.t.press("button");b.run(0,1);check(b.fare()>4800&&!b.hired(),"and launch does not start another");
        b.t.press("receipt");b.run(0,1);b.off(MIN);TaxiCluster.launch();b=new Car().run(0,.1f);check(b.hired()&&b.sec()<1,"no trip kept: starts at once");TaxiCluster.launchStart=false;

        // 8. the phone shows the same after a resume; the start area is kept, no position
        a=trip();java.lang.reflect.Field z=TaxiCluster.class.getDeclaredField("startZone");z.setAccessible(true);z.set(a.t,7);
        java.lang.reflect.Field o=TaxiCluster.class.getDeclaredField("outside");o.setAccessible(true);o.set(a.t,true);a.t.kept(true);a.off(MIN);
        b=new Car().run(0,.1f);check((Integer)b.f("startZone")==7&&(Boolean)b.f("outside"),"start area and 시계외");
        com.i30pd.seconddisplay.Frame fr=new com.i30pd.seconddisplay.Frame();fr.feed("1 "+b.t.line());TaxiCluster phone=new TaxiCluster();phone.restore(fr.taxi);
        check(phone.line().equals(b.t.line().replace("\"gps\":true","\"gps\":false")),"the phone: "+phone.line()+"\n"+b.t.line());
        b.k.settle();String kept=new String(Files.readAllBytes(file.toPath()),"UTF-8");check(!kept.contains("lat")&&!kept.contains("lon"),"no position: "+kept);
        System.out.println("PASS "+checks+" taxi resume checks");
    }
}
