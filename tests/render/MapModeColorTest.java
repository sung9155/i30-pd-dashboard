package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.lang.reflect.Field;

/** 서킷 · 와인딩: 모드 색 (ECO · SPORT) reaches the marks baked into the map (S1 · S2, the sector driven): a mode change makes the
 *  picture again, the same one a fresh screen makes (they kept the last mode's colour before 12-26), and no other frame does. */
public final class MapModeColorTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    private static CircuitCluster k=new CircuitCluster();private static final Telemetry m=new Telemetry();private static long now=1000;
    private static int map()throws Exception{
        now+=100;k.frame(new Canvas(Bitmap.createBitmap(800,480,Bitmap.Config.ARGB_8888)),m.snapshot(now),m,null,null,now,null);
        Field f=CircuitCluster.class.getDeclaredField(CircuitCluster.style==1?"wayBmp":"trackBmp");f.setAccessible(true);
        Bitmap b=(Bitmap)f.get(k);check(b!=null,"no map");int h=1;
        for(int y=0;y<b.getHeight();y++)for(int x=0;x<b.getWidth();x++)h=h*31+b.getPixel(x,y);
        return h;
    }
    public static void main(String[] a)throws Exception{
        StringBuilder bad=new StringBuilder();
        for(int s=0;s<2;s++){CircuitCluster.style=s;String name=s==0?"circuit ":"winding ";
            if(s==0){double[] q=Circuits.start(0);CircuitTrack.NOW.fix(q[0],q[1],1000);}
            else{WindingTrack.Road w=WindingTrack.road(0);GpsFix.set(w.lat0,w.lon0,5);WindingTrack.NOW.fix(w.lat0,w.lon0,5,1000);}
            int[] fresh=new int[3],kept=new int[3],mode={-1,1,3};   // NORMAL, SPORT, ECO
            for(int i=0;i<3;i++){Theme.mode(mode[i]);k=new CircuitCluster();fresh[i]=map();}
            check(fresh[0]!=fresh[1]&&fresh[1]!=fresh[2],name+"the mode shows on the map");
            for(int i=0;i<3;i++){Theme.mode(mode[i]);kept[i]=map();if(kept[i]!=fresh[i])bad.append(name).append("mode ").append(mode[i]).append(" keeps the old colour; ");}
        }
        Theme.mode(-1);CircuitCluster.style=0;
        check(bad.length()==0,bad.toString());
        System.out.println("MapModeColorTest PASS");
    }
}
