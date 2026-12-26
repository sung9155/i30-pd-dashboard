package com.veloster.vehicle;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;

/** 마지막 화면 (speed_start 12-20): the kept picture is the page as a fresh start draws it before any car value — drawn with
 *  values in the car (blank) it matches the page with every value gone ('—') below the header; its key follows the screen, the theme and the
 *  other synced settings, the language, the build and day / night, not what a drive moves (speed calibration, dyno). */
public final class LastShotTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static BufferedImage draw(PitRenderer p,Telemetry m,long now){
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        p.draw(new Canvas(img.createGraphics()),800,480,false,m,now,0,false,null);return img;
    }
    static PitRenderer page(int pg){PitRenderer r=new PitRenderer();if(pg>=0){r.setSymmetric(true);r.setPage(pg);}return r;}
    public static void main(String[] a){
        Theme.select("n");Theme.mode(-1);
        java.util.Map<String,Object> ui=new java.util.HashMap<String,Object>();ui.put("theme","n");ui.put("cluster_screen",5);ui.put("taxi_look",1);ui.put("speed_cal_ratio",1.02f);ui.put("trip_km",12f);
        int k=LastShot.key(ui,"auto",100,false);
        check(k==LastShot.key(new java.util.HashMap<String,Object>(ui),"auto",100,false),"the same settings: the same key");
        ui.put("speed_cal_ratio",1.03f);ui.put("trip_km",13f);check(k==LastShot.key(ui,"auto",100,false),"what a drive moves: the same key");
        ui.put("theme","lambo");check(k!=LastShot.key(ui,"auto",100,false),"another theme: another key");ui.put("theme","n");
        ui.put("cluster_screen",8);check(k!=LastShot.key(ui,"auto",100,false),"another screen: another key");ui.put("cluster_screen",5);
        ui.put("taxi_look",0);check(k!=LastShot.key(ui,"auto",100,false),"another look: another key");ui.put("taxi_look",1);
        check(k!=LastShot.key(ui,"en",100,false)&&k!=LastShot.key(ui,"auto",101,false)&&k!=LastShot.key(ui,"auto",100,true),"language, build, night: another key");
        // which side a kept picture is of, by its key alone
        int day=LastShot.key(ui,"auto",100,false),night=LastShot.key(ui,"auto",100,true);
        check(LastShot.side(day,day)==0&&LastShot.side(night,day)==1&&LastShot.side(LastShot.key(ui,"en",100,true),day)==-1,"day, night, other settings");
        // a fresh start (HOLD at night, nothing judged): the side is the one the first frame takes, whatever the car says, and asking changes nothing
        DayNight.HOLD.night=true;
        for(int dim:new int[]{DayNight.UNKNOWN,0,1,2,3})for(int il:new int[]{DayNight.UNKNOWN,0,1}){
            FloatPanel.dayNightReset();DayNight.HOLD.night=true;DayNight.oemDim=dim;DayNight.oemIllum=il;
            boolean n=FloatPanel.nightAtStart(5000);check(DayNight.HOLD.night,"asking judges nothing");
            if(dim==1)check(!n,"낮 고정: the day's picture");if(dim==2)check(n,"밤 고정: the night's");
            FloatPanel.dayNight(null,5000);check(n==DayNight.HOLD.night,"dim "+dim+" illum "+il+": as the first frame");
            DayNight.oemDim=n?1:2;check(FloatPanel.nightAtStart(5100)==n,"judged already: as it is held");}
        DayNight.oemDim=DayNight.oemIllum=DayNight.UNKNOWN;FloatPanel.dayNightReset();DayNight.HOLD.night=true;
        Telemetry fed=new Telemetry();long t=2_000_000;
        for(float[] x:new float[][]{{0,3200},{7,88},{9,40},{2,90},{8,4},{Telemetry.BOOST,.6f},{13,-20},{Telemetry.TPMS_FL,34},{Telemetry.DOOR_DRIVER,1}})fed.tm((int)x[0],x[1],true,t);
        int pages=0;
        for(int pg:new int[]{PitRenderer.PAGE_RACE,PitRenderer.PAGE_CLASSIC,-1}){
            PitRenderer shot=page(pg);shot.blank=true;BufferedImage x;try{x=draw(shot,fed,t);}finally{shot.blank=false;}
            BufferedImage y=draw(page(pg),fed,t+3_600_000);   // the same car an hour on: every value old ("—"), its own cells (a diesel's DPF, a clutch)
            int n=0;for(int j=52;j<480;j++)for(int i=0;i<800;i++)if(x.getRGB(i,j)!=y.getRGB(i,j))n++;
            check(n==0,"page "+pg+": the kept picture differs from the page with no value in "+n+" px");
            BufferedImage z=draw(shot,fed,t);int m=0;for(int j=52;j<480;j++)for(int i=0;i<800;i++)if(z.getRGB(i,j)!=y.getRGB(i,j))m++;
            check(m>0,"page "+pg+": the next frame draws the values again");
            pages++;
        }
        System.out.println("PASS LastShotTest: key, "+pages+" pages");
    }
}
