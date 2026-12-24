package com.veloster.vehicle;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;

/** 그리기 빠르게 (speed_draw, 12-20): the same picture, made less often.
 *  파워트레인: a gear's ratio learning a little every sample no longer rebakes the still each frame (only past STILL_DRIFT),
 *  and a frame over the older still looks as one drawn whole. */
public final class SpeedDrawTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static BufferedImage img(){return new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);}
    static BufferedImage shot(PitRenderer r,boolean f1,Telemetry m,long now){BufferedImage i=img();r.draw(new Canvas(i.createGraphics()),800,480,f1,m,now,0,false,null);return i;}
    static int diff(BufferedImage x,BufferedImage y){int n=0;for(int j=0;j<480;j++)for(int i=0;i<800;i++)if(x.getRGB(i,j)!=y.getRGB(i,j))n++;return n;}

    /** A state of plain values (no turn lamp, no shift cue), published as the engine's tick does. */
    static void hold(Telemetry m,long t){
        for(float[] x:new float[][]{{0,2100},{7,62},{9,22},{10,0},{2,88},{8,4},{Telemetry.BOOST,.1f},{11,.1f},{12,-.1f},{Telemetry.INTAKE,31},{Telemetry.TPMS_FL,34},{Telemetry.TPMS_FR,34},{Telemetry.TPMS_RL,33},{Telemetry.TPMS_RR,33},{Telemetry.BAT_VOLTAGE,14.1f},{Telemetry.ODOMETER,12345}})m.tm((int)x[0],x[1],true,t);
        CarEngine.tick(m,t,0);
    }

    public static void main(String[] a)throws Exception{
        Telemetry m=new Telemetry();long t=3_000_000;DriveStats st=new DriveStats();
        TrainCluster tc=new TrainCluster();
        // 3rd gear at 60 km/h, rpm wobbling as a real reading does: the learned ratio moves a little every sample
        int frames=0;
        for(int i=0;i<300;i++){t+=81;float rpm=2400+(i%7-3)*8;
            m.tm(0,rpm,true,t);m.tm(7,60,true,t);m.tm(8,3,true,t);st.ratios.update(t,3,rpm,60,false);
            tc.frame(new Canvas(img().createGraphics()),m.snapshot(t),m,st,VehicleProfile.PETROL_DCT,t,null);frames++;}
        System.out.println("  파워트레인: "+tc.bakes+" bakes in "+frames+" frames of a learning gear");
        check(tc.bakes<=8,"파워트레인 rebaked "+tc.bakes+" times in "+frames+" frames");
        // a frame over that still = a frame drawn whole now
        BufferedImage x=img(),y=img();
        tc.frame(new Canvas(x.createGraphics()),m.snapshot(t),m,st,VehicleProfile.PETROL_DCT,t,null);
        TrainCluster fresh=new TrainCluster();fresh.frame(new Canvas(y.createGraphics()),m.snapshot(t),m,st,VehicleProfile.PETROL_DCT,t,null);
        int n=diff(x,y);System.out.println("  파워트레인 kept still vs fresh: "+n+" px differ");
        check(n<400,"파워트레인 over the kept still differs in "+n+" px");
        // 80년대 · 람다: their still layers (ClusterKit.still) made once while the values move, and a frame over the still looks as
        // one drawn whole (i30pd_nostill), but for soft edges of a lit segment over its unlit one
        for(int scr:new int[]{12,23}){
            PitRenderer a1=new PitRenderer(),b1=new PitRenderer();a1.setSymmetric(true);b1.setSymmetric(true);a1.setPage(ClusterPicker.page(scr));b1.setPage(ClusterPicker.page(scr));
            int worst=0,most=0;
            for(int i=0;i<40;i++){t+=81;float k=i/39f;
                m.tm(0,900+5400*k,true,t);m.tm(7,20+120*k,true,t);m.tm(8,1+(i/8),true,t);m.tm(Telemetry.BOOST,-.2f+1.3f*k,true,t);m.tm(2,60+30*k,true,t);m.tm(Telemetry.INTAKE,30+10*k,true,t);
                BufferedImage xa=img(),ya=img();
                PitRenderer.stillOn=true;a1.draw(new Canvas(xa.createGraphics()),800,480,false,m,t,0,false,null);
                PitRenderer.stillOn=false;b1.draw(new Canvas(ya.createGraphics()),800,480,false,m,t,0,false,null);PitRenderer.stillOn=true;
                int nd=0;for(int j=52;j<480;j++)for(int q=0;q<800;q++){int u=xa.getRGB(q,j),w=ya.getRGB(q,j);if(u==w)continue;nd++;
                    for(int sh=0;sh<24;sh+=8)worst=Math.max(worst,Math.abs(((u>>sh)&255)-((w>>sh)&255)));}
                most=Math.max(most,nd);}
            ClusterKit kit=scr==12?ClusterRenderer.VFD:null;
            System.out.println("  screen "+scr+": over the still vs whole, up to "+most+" px, "+worst+" levels"+(kit!=null?", "+kit.bakes+" bakes":""));
            check(most<3000&&worst<=64,"screen "+scr+" over its still differs in "+most+" px, up to "+worst);
            if(kit!=null)check(kit.bakes<=2,"80년대 baked its still "+kit.bakes+" times in 40 frames");
        }
        // ENGINE_UI_RULES 3-10: the screens of VehicleDash.VALUES_ONLY skip their frames while the car's state stays, so the same state a
        // moment later has to be the same picture; a screen that counts by itself must be in clockRuns (퍼포먼스's lap is)
        String src=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("shared/src/com/veloster/vehicle/VehicleDash.java")),"UTF-8");
        int at=src.indexOf("long VALUES_ONLY=");java.util.regex.Matcher q=java.util.regex.Pattern.compile("1L<<(?:ClusterPicker\\.([A-Z0-9]+)|([0-9]+))").matcher(src.substring(at,src.indexOf(';',at)));
        java.util.TreeSet<Integer> only=new java.util.TreeSet<Integer>();
        while(q.find())only.add(q.group(1)!=null?ClusterPicker.class.getField(q.group(1)).getInt(null):Integer.valueOf(q.group(2)));
        check(only.size()>=20&&only.contains(0)&&only.contains(4),"VALUES_ONLY not read from VehicleDash: "+only);
        PitRenderer perf=null;
        for(int scr:only){PitRenderer r=new PitRenderer();if(scr==ClusterPicker.GAUGES)r.setGaugeLayout(new GaugeLayout());else if(scr>ClusterPicker.F1){r.setSymmetric(true);r.setPage(ClusterPicker.page(scr));}
            if(scr==4)perf=r;boolean f1=scr==ClusterPicker.F1;
            for(int pass=0;pass<2;pass++){t+=1000;hold(m,t);shot(r,f1,m,t);}   // its needles at rest
            for(int ms:new int[]{33,99,165}){BufferedImage x0,y0;long sec;
                do{t+=1000;hold(m,t);sec=System.currentTimeMillis()/1000;x0=shot(r,f1,m,t);y0=shot(r,f1,m,t+ms);}while(System.currentTimeMillis()/1000!=sec);   // a clock on it turned in between (엔진's seconds, the header's minute): both again
                int nd=diff(x0,y0);check(nd==0,"screen "+scr+" moved by itself: "+nd+" px "+ms+" ms after the same state");}}
        LapTimer lap=new LapTimer();lap.tap(t);perf.setLap(lap);
        check(diff(shot(perf,false,m,t+33),shot(perf,false,m,t+66))>0,"퍼포먼스's running lap stands still: this check sees nothing");
        System.out.println("  "+only.size()+" screens of values alone: the same state, the same picture");
        System.out.println("PASS SpeedDrawTest");
    }
}
