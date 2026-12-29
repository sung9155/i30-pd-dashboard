package com.veloster.vehicle;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.TreeSet;

/** 배터리 칸 (owner 12-24): the overview's voltage card as a number shows the sensor's four readings; a car without the sensor, a card turned
 *  to its bar and the floating 배터리 cell stay as they were; 배터리 종합 is the plain voltage until the sensor is heard. */
public final class BatteryCardTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    private static final long NOW=9_000_000;
    private static Telemetry car(boolean sensor,float amps){Telemetry m=new Telemetry();m.tm(Telemetry.BAT_VOLTAGE,14.2f,true,NOW);
        if(sensor){m.tm(Telemetry.BAT_REF,1,true,NOW);m.tm(Telemetry.BAT_SOC,64,true,NOW);m.tm(Telemetry.BAT_CURRENT,amps,true,NOW);m.tm(Telemetry.BAT_TEMP,26,true,NOW);}return m;}
    private static int[] px(BufferedImage i){return i.getRGB(0,0,i.getWidth(),i.getHeight(),null,0,i.getWidth());}
    /** The card's own texts, and its pixels into out. */
    private static String card(Telemetry m,int size,int style,int[][] out){OverviewLayout o=new OverviewLayout();int v=Telemetry.BAT_VOLTAGE;o.style(v,style);
        if(size>0){for(int s:new int[]{1,29,17,11,12,13,14,27})o.on(s,false);o.size(v,size);o.move(v,5);}
        PitRenderer r=new PitRenderer();r.setOverviewLayout(o);final float x=o.left(v),y=o.top(v),w=o.width(v),h=o.height(v);final TreeSet<String> t=new TreeSet<String>();
        BufferedImage i=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        Canvas.textHook=(s,b)->{if(b[0]>=x-1&&b[1]<=x+w+1&&b[2]>y&&b[2]<y+h)t.add(s);};
        try{r.draw(new Canvas(i.createGraphics()),800,480,false,m,NOW,0,false,null);}finally{Canvas.textHook=null;}
        if(out!=null)out[0]=px(i.getSubimage((int)x,(int)y,(int)w,(int)h));return t.toString();}
    private static int[] cell(Telemetry m,int sig,int shape,int skin){FloatPanel.cells[0]=sig;FloatPanel.shape=shape;FloatPanel.skin=0;FloatPanel.skinDay=FloatPanel.skinNight=skin;int n=FloatPanel.fitCount(shape,1);
        BufferedImage i=new BufferedImage(FloatPanel.width(shape,n,1),FloatPanel.height(shape,n,1),BufferedImage.TYPE_INT_ARGB);
        FloatPanel.drawStill(new Canvas(i.createGraphics()),shape,n,1,m.snapshot(NOW),VehicleProfile.PETROL_DCT,1000);return px(i);}
    public static void main(String[] a){
        for(int size=0;size<4;size++){
            String four=card(car(true,3.5f),size,2,null),volt=card(car(false,0),size,2,null),bar=card(car(true,3.5f),size,1,null),barV=card(car(false,0),size,1,null);
            check(four.contains("%")&&four.contains(" A,")&&four.contains("°")&&four.contains(com.veloster.i18n.UiText.t("충전율 참고")),"four readings, size "+size+": "+four);
            check(!volt.contains("%")&&!volt.contains("°"),"no sensor: the voltage alone, size "+size+": "+volt);
            check(bar.equals(barV)&&!bar.contains("%"),"turned to its bar: as before, size "+size+": "+bar);}
        int[][] p=new int[3][],q=new int[1][];float[] amps={3.5f,-3.5f,0};
        for(int k=0;k<3;k++){card(car(true,amps[k]),0,2,q);p[k]=q[0];}
        check(!Arrays.equals(p[0],p[1])&&!Arrays.equals(p[0],p[2])&&!Arrays.equals(p[1],p[2]),"charging, discharging and 0 A look different");
        boolean gl=FloatPanel.glideOn;FloatPanel.glideOn=false;int n=0;
        try{for(int sh:FloatPanel.FORMS)for(int sk=0;sk<FloatPanel.skinCount();sk++){if(FloatPanel.musical(sh))continue;Arrays.fill(FloatPanel.cells,Telemetry.BOOST);n++;
            check(Arrays.equals(cell(car(false,0),FloatPanel.BAT4,sh,sk),cell(car(false,0),Telemetry.BAT_VOLTAGE,sh,sk)),"no sensor: 배터리 종합 is the 배터리 cell, shape "+sh+" skin "+sk);
            check(Arrays.equals(cell(car(true,3.5f),Telemetry.BAT_VOLTAGE,sh,sk),cell(car(false,0),Telemetry.BAT_VOLTAGE,sh,sk)),"the 배터리 cell as it was, shape "+sh+" skin "+sk);}
            check(!Arrays.equals(cell(car(true,3.5f),FloatPanel.BAT4,FloatPanel.CARD,0),cell(car(true,3.5f),Telemetry.BAT_VOLTAGE,FloatPanel.CARD,0)),"배터리 종합 shows more");
            // the window is drawn again when only the current changes
            FloatPanel.shape=FloatPanel.CARD;FloatPanel.cells[0]=FloatPanel.BAT4;FloatPanel.tick(1,1,car(true,3.5f).snapshot(NOW),VehicleProfile.PETROL_DCT,1000);
            check(!FloatPanel.tick(1,1,car(true,3.5f).snapshot(NOW),VehicleProfile.PETROL_DCT,1050),"nothing changed: not drawn");
            check(FloatPanel.tick(1,1,car(true,3.6f).snapshot(NOW),VehicleProfile.PETROL_DCT,1100),"a new current: drawn");
        }finally{FloatPanel.glideOn=gl;Arrays.fill(FloatPanel.cells,-1);}
        System.out.println("PASS: BatteryCardTest ("+n+" floating looks)");
    }
}
