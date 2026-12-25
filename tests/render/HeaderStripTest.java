package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.awt.image.BufferedImage;

/** 내 차's header strip (2026-12-06): the bitmap its HUD shows (PitRenderer.headerStrip) is the strip every other screen
 *  draws, pixel for pixel, and is repainted (headVersion) only when the strip changes: not on a pass where nothing did. */
public final class HeaderStripTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] a){
        Telemetry m=new Telemetry();long t=3_000_000;
        PitRenderer p=new PitRenderer();p.setSymmetric(true);p.setPage(ClusterPicker.CAR3D-ClusterPicker.F1);
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        p.draw(new Canvas(img.createGraphics()),800,480,false,m,t,0,false,null);
        int v0=p.headVersion();
        Bitmap s=p.headerStrip(800,480,false,t+100);
        check(p.headVersion()==v0,"nothing changed: no repaint");
        check(s.getWidth()==800&&s.getHeight()==52,"the strip's size: "+s.getWidth()+"x"+s.getHeight());
        int[] px=new int[800*52];s.getPixels(px,0,800,0,0,800,52);int diff=0;
        for(int y=0;y<52;y++)for(int x=0;x<800;x++)if((px[y*800+x]|0xff000000)!=(img.getRGB(x,y)|0xff000000))diff++;
        check(diff==0,"the strip as the page draws it: "+diff+" px differ");
        for(int i=0;i<5;i++)p.headerStrip(800,480,false,t+200+i);
        check(p.headVersion()==v0,"five quiet passes: still no repaint");
        sim.Clock.at+=60000;p.headerStrip(800,480,false,t+250);
        check(p.headVersion()==v0+1,"a minute turned: its clock painted again");
        sim.Clock.at-=60000;p.headerStrip(800,480,false,t+260);v0=p.headVersion();
        p.trim();p.headerStrip(800,480,false,t+300);
        check(p.headVersion()==v0+1,"after trim: painted again once");
        Theme.select("lambo");p.headerStrip(800,480,false,t+400);Theme.select("n");
        check(p.headVersion()==v0+2,"a theme change repaints it");
        // The clock is in the font of 설정 → 글꼴 (issue 15), not B's thin face, which is another family under the factory font:
        // with a thin face that looks like no other, the strip is the same. (The light() of every later screen: put back.)
        int[] before=new int[800*52],after=new int[800*52];
        p.trim();p.headerStrip(800,480,false,t+500).getPixels(before,0,800,0,0,800,52);
        java.lang.reflect.Field thin;
        try{thin=TachoCluster.class.getDeclaredField("light");thin.setAccessible(true);android.graphics.Typeface was=TachoCluster.light();thin.set(null,android.graphics.Typeface.MONOSPACE);
            p.trim();p.headerStrip(800,480,false,t+600).getPixels(after,0,800,0,0,800,52);thin.set(null,was);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
        check(java.util.Arrays.equals(before,after),"the clock and the tabs do not use the thin face");
        System.out.println("PASS HeaderStripTest");
    }
}
