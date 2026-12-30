package com.veloster.vehicle;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;

/** N 에이펙스 (12-14, upstream af19dfe3): the tabs and the tyre view are one kept look, taps and the phone's steps move it,
 *  and every tab draws without data. */
public final class ApexTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] args){
        final int A=ClusterPicker.APEX;
        check(A==37&&ClusterPicker.has(A)&&ClusterPicker.own(A)&&"apex_look".equals(PitRenderer.lookKey(A)),"N 에이펙스: 37, the own row, kept as apex_look");
        PitRenderer.look(A,5);check(PitRenderer.look(A)==5&&ApexCluster.panel==2&&ApexCluster.view==1,"타이어 · 숫자 kept");
        PitRenderer.look(A,9);check(PitRenderer.look(A)==0,"out of range: 코너 · 그림");
        PitRenderer r=new PitRenderer();r.setSymmetric(true);r.setPage(ClusterPicker.page(A));
        check(r.clusterTap(415+124+60,90)&&ApexCluster.panel==1,"the 엔진 tab");
        check(!r.clusterTap(ApexCluster.VIEW_X+100,140)&&ApexCluster.view==0,"the views only on 타이어");
        check(r.clusterTap(415+2*124+60,90)&&r.clusterTap(ApexCluster.VIEW_X+ApexCluster.VIEW_W+10,140)&&PitRenderer.look(A)==5,"타이어, then 숫자");
        check(r.lookControl(500,90)&&!r.lookControl(200,300),"tabs are controls, the dial is not");
        check(r.lookStep(1)&&ApexCluster.panel==0&&r.lookStep(-1)&&ApexCluster.panel==2,"the phone's steps go round the tabs");
        for(int v=0;v<6;v++){PitRenderer.look(A,v);draw(r,1000+v*50);}
        r.trim();draw(r,2000);
        PitRenderer.look(A,0);
        battery();
        System.out.println("ApexTest PASS");
    }
    /** The battery box (12-30): the sensor's three readings beside the voltage, or the voltage alone; on the car and in a long phone's
     *  side column no text over another or out of its box, the voltage the largest, and a new number of digits moves no unit. */
    private static void battery(){
        final long NOW=9_000_000;android.graphics.Typeface was=LambdaCluster.FACE_BOLD;
        java.io.File f=new java.io.File("apps/dashboard/res/raw/chakra_petch_bold.ttf");check(f.isFile(),"run from the repository");
        android.graphics.Typeface[] faces={null,android.graphics.Typeface.createFromFile(f)};
        float[][] all={null,{6.5f,78,24,0},{-13,63,16,1},{0,5,0,0},{-120.5f,100,-10,1},{120.5f,100,60,0}};int n=0;
        try{for(final int ex:new int[]{0,80})for(android.graphics.Typeface face:faces)for(String lang:new String[]{"ko","en"})for(String theme:new String[]{"n","red","emerald"}){
            LambdaCluster.FACE_BOLD=face;com.veloster.i18n.UiText.configure(lang,lang);Theme.select(theme);ClusterKit.ex=ex;ClusterKit.phone=ex>0;PitRenderer.look(ClusterPicker.APEX,2);
            final float l=ex>0?802:415,t=ex>0?60:396,rr=ex>0?878:787,b=ex>0?472:468;float unit=0;
            for(float[] q:all){
                Telemetry m=new Telemetry();m.tm(Telemetry.BAT_VOLTAGE,14.12f,true,NOW);
                if(q!=null){m.tm(Telemetry.BAT_CURRENT,q[0],true,NOW);m.tm(Telemetry.BAT_SOC,q[1],true,NOW);m.tm(Telemetry.BAT_TEMP,q[2],true,NOW);m.tm(Telemetry.BAT_REF,q[3],true,NOW);}
                final java.util.List<FaceOverlapTest.Ink> ink=new java.util.ArrayList<FaceOverlapTest.Ink>();
                PitRenderer r=new PitRenderer();r.setSymmetric(true);r.setPage(ClusterPicker.page(ClusterPicker.APEX));
                Canvas.textHook=(s,p)->{if(p[2]<=t||p[2]>b||p[1]<=l||p[0]>=rr)return;
                    FaceOverlapTest.Ink k=FaceOverlapTest.ink(s,p),o=ink.isEmpty()?null:ink.get(ink.size()-1);   // a number comes in pieces (NumText): one again
                    if(o!=null&&o.size==k.size&&o.box.getCenterY()>k.box.getMinY()-3&&o.box.getCenterY()<k.box.getMaxY()+3&&Math.abs(k.box.getMinX()-o.box.getMaxX())<k.size*.5){o.s+=s;o.box=o.box.createUnion(k.box);}
                    else ink.add(k);};
                try{r.draw(new Canvas(new BufferedImage(800+ex,480,BufferedImage.TYPE_INT_RGB).createGraphics()),800,480,false,m,NOW,0,false,null);}finally{Canvas.textHook=null;}
                String w=ex+" "+lang+" "+theme+" "+java.util.Arrays.toString(q);n++;float volt=0,rest=0;StringBuilder said=new StringBuilder();
                for(int i=0;i<ink.size();i++){FaceOverlapTest.Ink a=ink.get(i);said.append(a.s).append('|');
                    check(a.box.getMinX()>=l&&a.box.getMaxX()<=rr&&a.box.getMinY()>=t&&a.box.getMaxY()<=b,"in its box: "+a.s+" "+a.box+" "+w);
                    if(a.s.startsWith("14.1"))volt=a.size;else rest=Math.max(rest,a.size);
                    if("%".equals(a.s)){check(unit==0||unit==(float)a.box.getMinX(),"the unit stays put "+w);unit=(float)a.box.getMinX();}
                    for(int j=0;j<i;j++){java.awt.geom.Rectangle2D x=a.box.createIntersection(ink.get(j).box);check(x.getWidth()<=0||x.getHeight()<=0,a.s+" over "+ink.get(j).s+" "+w);}}
                check(volt>rest,"the voltage the largest "+w+": "+said);
                check(said.indexOf("%")>=0==(q!=null)&&said.indexOf("—")<0&&ink.size()==(q!=null?ex>0?12:11:ex>0?3:2),"the sensor's readings only once heard "+w+": "+said);
            }}
        }finally{LambdaCluster.FACE_BOLD=was;com.veloster.i18n.UiText.configure("ko","ko");Theme.select("n");ClusterKit.ex=0;ClusterKit.phone=false;PitRenderer.look(ClusterPicker.APEX,0);}
        check(n==144,"battery pictures "+n);
    }
    static void draw(PitRenderer r,long now){
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        r.draw(new Canvas(img.createGraphics()),800,480,false,new Telemetry(),now,0,false,null);
    }
}
