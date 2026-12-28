package com.veloster.vehicle;

import java.io.File;

/** 지연 보정 (RpmProjection, from upstream 812410bd) as the audio thread uses it: a new rpm every 81 ms, read by a block every 46 ms, so most
 *  readings are read twice. What is heard once the engine levels off, changes gear or falls silent must be the car's rpm, not the trend. */
public final class RpmProjectionTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static final int LEVEL=0,GEAR=1,SILENT=2;
    private static final double T=.081,LATE=.010;   // between two samples; from the sample to the first read
    private static double sample(double t){return Math.max(0,Math.floor((t-LATE)/T)*T+LATE);}
    private static ExhaustEngine pack;
    /** The rpm heard at second `until`: from 1 s away from 3500 to 2 s, 1000 rpm/s times way, then as how says. */
    private static double heard(boolean calm,int how,int way,boolean timed,double until){
        EngineSynth s=new EngineSynth();ExhaustEngine e=calm?new ExhaustEngine(pack):null;s.lead=.08;if(calm)e.lead=.08;
        float[] x=new float[512];double t0=.02,out=0;
        for(int i=0;t0+i*512.0/EngineSynth.RATE<until;i++){double t=t0+i*512.0/EngineSynth.RATE,at=sample(t);if(how!=LEVEL&&at>2)at=sample(2);
            double rpm=3500+way*(Math.min(at,2)-1)*1000;int gear=how==GEAR&&t>=2.03?4:3;long ms=timed?5000+Math.round(at*1000):0,age=Math.round((t-at)*1000);
            if(calm){e.set(rpm,.6,gear,ms,age);e.render(x,0,512);out=e.rpmNow();}
            else{s.set(rpm,.6,.4,gear,true,Double.NaN,ms,age);s.render(x,0,512,1);out=s.rpmForTest();}}
        return out;}
    private static void near(double x,double want,double by,String s){check(Math.abs(x-want)<=by,s+": "+Math.round(x)+", not "+Math.round(want));}
    private static void rules(){
        RpmProjection p=new RpmProjection(1000);   // a frame is a millisecond
        check(!p.update(2000,false,1000,5)&&p.target(80,0)==2000,"the first sample: no trend");
        p.update(2162,false,1081,5);near(p.target(80,0),2162+2*85,.1,"up, its own age with it");
        p.advance(46);p.update(2162,false,1081,51);near(p.target(80,0),2162+2*131,.1,"read again: still rising");
        check(p.target(0,30)==2162,"보정 off: as it comes");
        p.update(2162,false,1162,5);check(p.target(80,0)==2162,"the same rpm in a new sample: levelled off");
        p.update(2000,false,1243,5);near(p.target(80,0),2000-2*85,.1,"down");
        p.update(2000,true,1243,20);check(p.target(80,0)==2000,"a gear change between two samples");
        p.update(1900,true,1324,5);check(p.target(80,0)==1900,"a gear change with a new sample");
        p.update(2100,false,1405,5);check(p.target(150,0)>2100&&p.target(300,0)<=2500,"400 rpm at most");
        p.update(2100,false,1405,206);check(p.target(80,0)==2100,"200 ms without a sample");
        p.update(2300,false,1700,5);check(p.target(80,0)==2300,"nothing drawn across the hole");
        p.update(5000,false,1781,5);check(p.target(80,0)==5000,"faster than a trend: held");
        check(p.update(4000,false,1862,5)&&p.target(80,0)==4000,"a fall that fast is an upshift");
        p.update(Double.NaN,false,1900,0);p.update(3000,false,1943,5);check(p.target(80,0)==3000,"after no rpm: afresh");
        p.update(3100,false,7,0);check(p.target(80,0)==3100,"another clock (미리듣기): afresh");
        // no times (the phone's lines say the same rpm again): another value is a sample, and nothing new for 200 ms ends it
        p=new RpmProjection(1000);p.update(2000,false,0,0);p.advance(100);p.update(2200,false,0,0);p.advance(50);p.update(2200,false,0,0);
        check(p.target(80,0)>2300,"no times: rising through a repeat");p.advance(151);p.update(2200,false,0,0);check(p.target(80,0)==2200,"no times: over after 200 ms");
    }
    public static void main(String[] a)throws Exception{
        rules();
        pack=ExhaustEngine.open(EngineSamplePack.in(new File(System.getProperty("vn.root","."),"apps/dashboard/assets/engineexhaust")));
        for(boolean calm:new boolean[]{false,true})for(int way=-1;way<=1;way+=2){String n=(calm?"calm":"synth")+(way>0?" up ":" down ");double end=3500+way*1000,last=3500+way*(sample(2)-1)*1000,by=calm?25:15;
            near(heard(calm,LEVEL,way,true,1.9),3500+way*980,60,n+"while it moves: ahead by the setting");
            near(heard(calm,LEVEL,way,true,2.3),end,by,n+"levelled off");
            near(heard(calm,GEAR,way,true,2.2),last,by,n+"gear change");
            near(heard(calm,SILENT,way,true,2.45),last,by,n+"nothing comes");
            near(heard(calm,LEVEL,way,false,2.6),end,by,n+"no times, levelled off");}
        check(SettingsLayout.SOUND_DEFAULT[SettingsLayout.SOUND_LEAD-SettingsLayout.SOUND_VOLUME]==80,"지연 보정 stays 80 ms");
        System.out.println("PASS "+checks+" rpm projection checks");
    }
}
