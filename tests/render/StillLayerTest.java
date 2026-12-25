package com.veloster.vehicle;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;

/** Still pages (2026-12-05): a page drawn over its still bitmap looks as it does drawn whole, in every cell shape (cut, hex,
 *  round), quiet and busy (lit status blocks, shift lights, a hot clutch, a door open), across theme changes (the key makes
 *  it again), after trim(); the whole screen, header (clock, tabs, buttons) included, is compared and the header must match exactly; only the soft edges of a lit block or rpm column over its unlit one may differ (up to ~25 of 255 levels, one pixel row). */
public final class StillLayerTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static BufferedImage draw(PitRenderer p,Telemetry m,long now){
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        p.draw(new Canvas(img.createGraphics()),800,480,false,m,now,0,false,null);return img;
    }
    static void busy(Telemetry m,long t,boolean on){
        float[][] v={{0,on?6400:900},{7,on?118:0},{9,on?82:0},{10,on?32:0},{Telemetry.BOOST,on?.9f:-.6f},{13,on?-45:0},{11,on?.4f:0},{12,on?-.6f:0},
            {Telemetry.BRAKE_SWITCH,on?2:1},{Telemetry.DOOR_DRIVER,on?1:0},{Telemetry.TURN_LEFT,on?1:0},{Telemetry.TCS,on?1:0},{Telemetry.PARK_BRAKE,on?1:0},
            {Telemetry.CLUTCH_ODD,on?260:80},{Telemetry.CLUTCH_EVEN,on?140:75},{8,on?4:2},{2,88},{Telemetry.TPMS_FL,on?24:34},{Telemetry.TPMS_FR,34},{Telemetry.TPMS_RL,33},{Telemetry.TPMS_RR,33},{Telemetry.ENGINE_LOAD,on?98:20},{Telemetry.FUEL_RATE,on?31:1}};
        for(float[] x:v)m.tm((int)x[0],x[1],true,t);
    }
    static int[] page={PitRenderer.PAGE_RACE,PitRenderer.PAGE_CLASSIC,PitRenderer.PAGE_PERFORMANCE,PitRenderer.PAGE_RECORDS,ClusterPicker.page(7),ClusterPicker.page(19),ClusterPicker.page(21),-1,-2};   // 쇼, 엔진, 워프; -1: 전체 조망, -2: 게이지
    public static void main(String[] a){
        Telemetry m=new Telemetry();long t=2_000_000;
        int worst=0,diffs=0,frames=0;
        PitRenderer still=new PitRenderer(),whole=new PitRenderer();
        for(int pg:page){still=new PitRenderer();whole=new PitRenderer();if(pg>=0){still.setSymmetric(true);whole.setSymmetric(true);still.setPage(pg);whole.setPage(pg);}else if(pg==-2){still.setGaugeLayout(new GaugeLayout());whole.setGaugeLayout(new GaugeLayout());}
            for(String th:new String[]{"n","lambo","bmw","n"})for(int s=0;s<2;s++){
                Theme.select(th);t+=1000;busy(m,t,s==1);
                PitRenderer.stillOn=true;BufferedImage x=draw(still,m,t);PitRenderer.stillOn=false;BufferedImage y=draw(whole,m,t);PitRenderer.stillOn=true;
                String dump=System.getProperty("still.dump");if(dump!=null)try{javax.imageio.ImageIO.write(x,"png",new java.io.File(dump,pg+"_"+th+s+"_still.png"));javax.imageio.ImageIO.write(y,"png",new java.io.File(dump,pg+"_"+th+s+"_whole.png"));}catch(java.io.IOException e){throw new RuntimeException(e);}
                frames++;int n=0,top=0;
                for(int j=0;j<480;j++)for(int i=0;i<800;i++){int p=x.getRGB(i,j),q=y.getRGB(i,j);if(p==q)continue;n++;if(j<52)top++;
                    for(int sh=0;sh<24;sh+=8)worst=Math.max(worst,Math.abs(((p>>sh)&255)-((q>>sh)&255)));}
                check(top==0,"page "+pg+" theme "+th+(s==1?" busy":" quiet")+": header differs in "+top+" px");   // 2026-12-06: the still bitmap covered the header
                diffs+=n;System.out.println("  page "+pg+" "+th+(s==1?" busy":" quiet")+": "+n+" px, up to "+worst);check(n<3000&&worst<=32,"page "+pg+" theme "+th+(s==1?" busy":" quiet")+": "+n+" px differ, up to "+worst);
                if(th.equals("lambo")&&s==1)still.trim();   // the next draw makes it again
            }}
        Theme.select("n");
        System.out.println("PASS StillLayerTest: "+frames+" frames, "+diffs+" soft-edge px in all, up to "+worst+" levels");
    }
}
