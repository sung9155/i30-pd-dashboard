package com.veloster.vehicle;

import android.graphics.Canvas;
import com.i30pd.seconddisplay.DriveLog;
import com.i30pd.seconddisplay.Pages;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 주행 요약 on the phone's 리포트: the car's summary alone (the phone was away: 차 요약, no graph) and one with the phone's own
 *  graph, on every audit shape and a 4:3 tablet, both turns, Korean and English: drawn without a throw, the rows inside the page,
 *  the drive's numbers in one size and weight, no word on another or outside (SecondDisplayFillTest.own).
 *  -Dsd.out=<dir> keeps the pictures (made-up data). */
public final class TripCardRenderTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static DriveLog.Trip trip(boolean graph){
        DriveLog.Trip t=new DriveLog.Trip();t.car=1_796_000_000_000L;t.start=t.car;t.end=t.start+1_520_000;t.ms=1_480_000;t.km=18.4;t.maxKmh=112;
        t.fuelKm=18.4;t.fuelL=1.42;t.maxBoost=1.18;t.maxRpm=5600;t.maxCool=93;t.maxOil=104;t.launches=2;t.brakes=1;
        if(graph){int n=150;t.kmh=new int[n];t.rpm=new int[n];for(int i=0;i<n;i++){t.kmh[i]=(int)(45+40*Math.sin(i/9.0));t.rpm[i]=1800+t.kmh[i]*20;}t.smooth=82;}
        else{t.kmh=new int[0];t.rpm=new int[0];}
        return t;
    }
    public static void main(String[] a)throws Exception{
        String out=System.getProperty("sd.out");if(out!=null)new File(out).mkdirs();int n=0;
        com.i30pd.seconddisplay.LastCar car=new com.i30pd.seconddisplay.LastCar();double[] cv={188888,88,888,35,35,34,34,14.4,88.8,88.8};System.arraycopy(cv,0,car.v,0,cv.length);car.maintDue=197776;
        java.util.List<float[]> shapes=new java.util.ArrayList<float[]>(java.util.Arrays.asList(PhoneCardsRenderTest.SHAPES));shapes.add(new float[]{1536,2048,2});
        for(String lang:new String[]{"ko","en"}){com.veloster.i18n.UiText.configure(lang,lang);
            for(float[] s:shapes)for(int turn=0;turn<2;turn++)for(int g=0;g<2;g++){
                float d=s[2];int w=(int)(turn==0?s[0]:s[1]),full=(int)(turn==0?s[1]:s[0]);int h=full-Math.round(Pages.barDp(Math.min(w,full)/d)*d);
                ReportPage.In in=new ReportPage.In();java.util.ArrayList<DriveLog.Trip> l=new java.util.ArrayList<DriveLog.Trip>();DriveLog.Trip t=trip(g==1);l.add(t);
                in.trips=l;in.sel=t;in.wall=t.end+60000;in.car=g==0?new com.i30pd.seconddisplay.LastCar():car;car.at=t.end;
                BufferedImage img=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);final float unit=Math.min(w,h)/480f;final java.util.TreeMap<Integer,Integer> digits=new java.util.TreeMap<Integer,Integer>();   // by size, tenths of a unit
                Canvas.textHook=(x,b)->{for(char ch:x.toCharArray())if(ch>='0'&&ch<='9')digits.merge(Math.round(b[3]/unit*10),1,Integer::sum);};try{ReportPage.draw(new Canvas(img.createGraphics()),w,h,in);}finally{Canvas.textHook=null;}n++;
                int size=0;for(int k:digits.keySet())if(digits.get(k)>=(g==1?30:28))size=k;   // the drive's twelve values: 28 digits, 30 with the graph's smoothness
                String at=w+"x"+h+" "+lang;check(size>=150&&size<Look.VALUE*10,at+": the drive's numbers in one size and weight (thin from "+Look.VALUE+" up): "+digits);
                String f=SecondDisplayFillTest.own(w,h,d,c->ReportPage.draw(c,w,h,in));check(f.isEmpty(),at+":"+f);
                check(in.rows.size()==1,"one row");float[] r=in.rows.get(0);check(r[0]>=0&&r[1]>=0&&r[2]<=w&&r[3]<=h,"the row inside the page");
                if(out!=null&&s==PhoneCardsRenderTest.SHAPES[2])ImageIO.write(img,"png",new File(out,"trip_"+(g==1?"merged":"car_only")+"_"+(turn==0?"port":"land")+"_"+lang+".png"));}}
        com.veloster.i18n.UiText.configure("ko","ko");
        System.out.println("PASS TripCardRenderTest: "+n+" pages");
    }
}
