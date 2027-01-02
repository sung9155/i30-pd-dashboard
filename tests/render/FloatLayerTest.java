// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;

/** The floating window is drawn in two parts (the unmoving one kept as a bitmap) and only when tick() says it changed: neither
 *  may leave an older picture standing. */
public final class FloatLayerTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    private static int[] draw(int shape,int n,Telemetry.Sample[] q,long now,boolean layer){
        FloatPanel.layerOn=layer;int w=FloatPanel.width(shape,n,1),h=FloatPanel.height(shape,n,1);
        BufferedImage b=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);FloatPanel.draw(new Canvas(b.createGraphics()),shape,n,1,q,VehicleProfile.PETROL_DCT,now);
        return b.getRGB(0,0,w,h,null,0,w);}
    private static int differ(int[] a,int[] b){int d=0;for(int i=0;i<a.length;i++){int m=0;for(int s=0;s<32;s+=8)m=Math.max(m,Math.abs((a[i]>>>s&255)-(b[i]>>>s&255)));if(m>24)d++;}return d;}
    public static void main(String[] args){
        FloatPanel.glideOn=false;FloatPanel.skin=FloatPanel.skinDay=FloatPanel.skinNight=0;long now=1_000_000;Telemetry m=new Telemetry();
        // the rpm segments: lit while the unmoving part was kept, they must still be there, unlit, when the revs fall
        for(int shape:new int[]{FloatPanel.TOWER,FloatPanel.VRPM,FloatPanel.VCAP}){
            int n=shape==FloatPanel.VCAP?6:shape==FloatPanel.VRPM?7:4;FloatPanel.shape=shape;FloatPanel.count=n;FloatPanel.release();
            java.util.Arrays.fill(FloatPanel.cells,2);for(int rpm:new int[]{5000,5000,5000,5000,5000,5000,5000,900}){now+=100;m.tm(0,rpm,true,now);Telemetry.Sample[] q=m.snapshot(now);FloatPanel.tick(n,1,q,VehicleProfile.PETROL_DCT,now);
                int d=differ(draw(shape,n,q,now,true),draw(shape,n,q,now,false));check(d==0,FloatPanel.SHAPE_NAMES[shape]+" at "+rpm+" rpm: "+d+" px unlike the window drawn whole");}
        }
        // 음악: its gear is no cell, and with no song playing nothing else need change
        FloatPanel.shape=FloatPanel.MUSIC;FloatPanel.count=1;m.tm(8,3,true,now);FloatPanel.tick(1,1,m.snapshot(now),VehicleProfile.PETROL_DCT,now);
        check(!FloatPanel.tick(1,1,m.snapshot(now),VehicleProfile.PETROL_DCT,now),"음악: the same again is not drawn again");
        m.tm(8,4,true,now);check(FloatPanel.tick(1,1,m.snapshot(now),VehicleProfile.PETROL_DCT,now),"음악: another gear is drawn");
        System.out.println("PASS FloatLayerTest");
    }
}
