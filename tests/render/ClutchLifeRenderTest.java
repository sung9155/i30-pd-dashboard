package com.veloster.vehicle;

import android.graphics.Canvas;
import com.i30pd.seconddisplay.LastCar;
import com.i30pd.seconddisplay.Pages;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** DCT 클러치 잔량 추이 (ClutchGraph): drawn inside its box for no point, one point, a made-up history and one with a
 *  replacement, in Korean and English; the car's bake time; the phone's 리포트 with the 차 상태 cell and the graph open on
 *  every audit phone shape, the cell inside the page. -Dsd.out=<dir> keeps the pictures (made-up data). */
public final class ClutchLifeRenderTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    /** A made-up history: 2024-03 to 2026-12, 61 000 to 123 000 km, odd 61 to 43, even 64 to 48; swap: a new clutch at 80 000 km. */
    static String history(boolean swap){
        StringBuilder b=new StringBuilder();int[][] p={{20240310,61000,61,64},{20240702,66200,59,63},{20241015,71800,57,61},{20250120,76400,55,60},
            {20250503,80900,53,58},{20250811,85300,51,56},{20251102,89700,49,54},{20260214,110000,47,52},{20260520,115000,46,51},{20260830,120000,44,49},{20261210,123456,43,48}};
        for(int[] q:p){int o=q[2],e=q[3];if(swap&&q[1]>=80000){o=97-(q[1]-80000)/2600;e=98-(q[1]-80000)/3000;}
            b.append(q[0]).append(' ').append(q[1]).append(' ').append(o).append(' ').append(e).append(';');}
        return b.toString();
    }
    public static void main(String[] a)throws Exception{
        String out=System.getProperty("sd.out");if(out!=null)new File(out).mkdirs();
        String[] logs={"","20261210 123456 43 48;",history(false),history(true)},names={"none","one","history","replaced"};
        int W=520,H=362,X=264,Y=106;long bake=0;int bakes=0;
        for(String lang:new String[]{"ko","en"}){com.veloster.i18n.UiText.configure(lang,lang);
            for(int i=0;i<logs.length;i++){ClutchLife.Log l=ClutchLife.parse(logs[i]);
                BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
                long t0=System.nanoTime();ClutchGraph.draw(new Canvas(img.createGraphics()),X,Y,X+W,Y+H,l,true);bake+=System.nanoTime()-t0;bakes++;
                for(int y=0;y<480;y++)for(int x=0;x<800;x++)if((x<X||x>=X+W||y<Y||y>=Y+H)&&(img.getRGB(x,y)&0xffffff)!=0)throw new AssertionError(names[i]+" "+lang+": drawn outside at "+x+","+y);
                if(out!=null)ImageIO.write(img,"png",new File(out,"car_graph_"+names[i]+"_"+lang+".png"));}}
        com.veloster.i18n.UiText.configure("ko","ko");
        {ClutchLife.Log l=ClutchLife.parse(history(false));long best=Long.MAX_VALUE;   // warm: the car bakes once per open
         for(int i=0;i<20;i++){BufferedImage img=new BufferedImage(W,H,BufferedImage.TYPE_INT_ARGB);long t0=System.nanoTime();ClutchGraph.draw(new Canvas(img.createGraphics()),0,0,W,H,l,true);best=Math.min(best,System.nanoTime()-t0);}
         System.out.println("ClutchGraph warm bake "+String.format(java.util.Locale.US,"%.2f",best/1e6)+" ms, bitmap "+W*H*4+" B while open");}
        // phone 리포트: the 차 상태 cell, then the graph in the report's place
        float[][] shapes=PhoneCardsRenderTest.SHAPES;
        for(float[] s:shapes)for(int turn=0;turn<2;turn++)for(int open=0;open<2;open++){
            float d=s[2];int w=(int)(turn==0?s[0]:s[1]),full=(int)(turn==0?s[1]:s[0]);int h=full-Math.round(Pages.barDp(Math.min(w,full)/d)*d);
            ReportPage.In in=new ReportPage.In();in.trips=new java.util.ArrayList<com.i30pd.seconddisplay.DriveLog.Trip>();in.wall=System.currentTimeMillis();
            LastCar lc=new LastCar();java.util.Map<String,Double> v=new java.util.HashMap<String,Double>();
            v.put("주행거리",123456.0);v.put("연료 잔량",62.0);v.put("주행가능거리",410.0);v.put("배터리 전압",12.6);
            for(int k=3;k<7;k++)v.put(LastCar.KEYS[k],34.0);v.put(LastCar.KEYS[LastCar.LIFE_ODD],43.0);v.put(LastCar.KEYS[LastCar.LIFE_EVEN],48.0);
            lc.feed(v,in.wall);in.car=lc;in.live=true;in.clutch=ClutchLife.parse(history(false));in.clutchOpen=open==1;
            BufferedImage img=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);ReportPage.draw(new Canvas(img.createGraphics()),w,h,in);
            float[] b=in.clutchBox;String what=(turn==0?"port":"land")+"_"+w+"x"+h+(open==1?"_open":"");
            if(!Telemetry.DCT_LIFE_KNOWN){check(b[2]==0&&b[3]==0,what+": no clutch cell while no formula matches a scanner");continue;}   // 2026-12-10: E failed
            check(b[2]>b[0]&&b[3]>b[1]&&b[0]>=0&&b[1]>=0&&b[2]<=w&&b[3]<=h,what+": the clutch cell inside the page "+java.util.Arrays.toString(b));
            check((b[3]-b[1])/d>=36,what+": the clutch cell tall enough to press: "+(b[3]-b[1])/d+" dp");
            if(out!=null&&(s==shapes[0]))ImageIO.write(img,"png",new File(out,"phone_report_"+what+".png"));}
        System.out.println("PASS ClutchLifeRenderTest: graph bake "+String.format(java.util.Locale.US,"%.1f",bake/1e6/bakes)+" ms on this PC (Java2D), the phone cell on "+shapes.length*2+" shapes");
    }
}
