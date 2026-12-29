package com.veloster.vehicle;

import java.awt.image.BufferedImage;

/** 레트로 9종 below zero (a winter cold start): coolant, oil and intake keep their minus and both digits inside the slot of
 *  the three-digit ghost (they read 0 before 12-26); no value is still dashes. A folder as argument: the pictures are saved there. */
public final class RetroColdTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    private static BufferedImage draw(int style,float temp,boolean ok){
        RetroCluster.style=style;Telemetry m=new Telemetry();long t=1_000_000;
        m.tm(0,1450,true,t);m.tm(7,0,true,t);
        for(int s:new int[]{1,2,Telemetry.INTAKE,Telemetry.AMBIENT})m.tm(s,temp,ok,t);
        BufferedImage g=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        new RetroCluster().frame(new android.graphics.Canvas(g.createGraphics()),m.snapshot(t),m,CarEngine.stats,VehicleProfile.PETROL_MT,t,null);
        return g;
    }
    private static int differ(BufferedImage a,BufferedImage b){int n=0;for(int y=0;y<480;y++)for(int x=0;x<800;x++)if(a.getRGB(x,y)!=b.getRGB(x,y))n++;return n;}
    public static void main(String[] a)throws Exception{
        java.lang.reflect.Method num=RetroCluster.class.getDeclaredMethod("num",float.class,int.class);num.setAccessible(true);
        Object[][] want={{-12f,"-12"},{-1f," -1"},{-40f,"-40"},{-48f,"-48"},{-250f,"-99"},{-.4f,"  0"},{0f,"  0"},{85f," 85"},{1200f,"999"},{Float.NaN,"---"}};
        StringBuilder bad=new StringBuilder();
        for(Object[] w:want){String s=(String)num.invoke(null,w[0],3);if(!s.equals(w[1]))bad.append(w[0]).append(" reads [").append(s).append("] ");}
        // the bars and lamps are at their foot at both temperatures: only the figures differ
        int[] shows=new int[9];
        for(int i=0;i<9;i++){
            BufferedImage cold=draw(i,-12,true),zero=draw(i,0,true),none=draw(i,0,false);
            shows[i]=differ(zero,none);   // this style writes a temperature
            if(shows[i]>0&&differ(cold,zero)==0)bad.append("style ").append(i).append(" draws -12 as 0; ");
            if(a.length>0){javax.imageio.ImageIO.write(cold,"png",new java.io.File(a[0],"retro"+i+"_cold.png"));javax.imageio.ImageIO.write(none,"png",new java.io.File(a[0],"retro"+i+"_none.png"));}
        }
        int n=0;for(int s:shows)if(s>0)n++;
        System.out.println("styles with a temperature: "+n+" "+java.util.Arrays.toString(shows));
        check(n>=6,"the styles with a temperature: "+n);
        check(bad.length()==0,bad.toString());
        RetroCluster.style=0;System.out.println("RetroColdTest PASS");
    }
}
