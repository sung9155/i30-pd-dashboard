package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** Settings → 화면 scrolled over the 전체 조망 page: a scroll frame draws the visible rows, not the page under them again,
 *  and a row that moves draws the shapes it drew before (Android 4.2 rasterises every new Path object). */
public final class SettingsScrollTest {
    static int texts;static final Set<Path> paths=Collections.newSetFromMap(new IdentityHashMap<Path,Boolean>());static int newPaths;
    static BufferedImage frame(PitRenderer p,Telemetry m,int[] order,float sc){
        p.setOrder(order,sc);
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        p.draw(new Canvas(img.createGraphics()){
            @Override public void drawText(String s,float x,float y,Paint q){texts++;super.drawText(s,x,y,q);}
            @Override public void drawPath(Path path,Paint q){if(paths.add(path))newPaths++;super.drawPath(path,q);}
        },800,480,false,m,1_000_000,0,false,null);return img;
    }
    /** The accent over the word of category i's pill. */
    static boolean pill(BufferedImage b,int i){return (b.getRGB(Math.round(SettingsLayout.CAT_L+SettingsLayout.CAT_W+4-NewMarks.W/2),Math.round(SettingsLayout.catTop(i)+SettingsLayout.CAT_H/2-5.5f))&0xffffff)==(Look.accent()&0xffffff);}
    /** 차 · 번호판's 엔진 · 변속기: half a pane wide, so no car's engine name runs over the row's name, its NEW or its value (그랜저's "3.3 가솔린 · 8단 자동" did). */
    static void transRow(){
        final java.util.List<float[]> at=new java.util.ArrayList<float[]>();final java.util.List<String> said=new java.util.ArrayList<String>();
        final float l=SettingsLayout.left(SettingsLayout.PAINT,SettingsLayout.PAINT_TRANS),r=l+SettingsLayout.itemW(SettingsLayout.PAINT);
        for(String car:new String[]{"pd_kr","ad_kr","adpe_kr","js_kr","lffl_kr","ig_kr","os_kr","os19_kr","tlfl_kr","qx_kr","tm_kr","ig19_kr","vf_kr","vfsd_kr","nc18_kr","lfflhev_kr","lfflphev_kr","aehev_kr","aephev_kr","ighev_kr","ighev19_kr"})for(String lang:new String[]{"ko","en"}){
            CarModel.use(car);com.veloster.i18n.UiText.configure(lang,lang);
            for(CarSpec row:CarSpec.rows(CarModel.current().product)){
                CarSense.pick(row);NewMarks.load(null,true,"v1.35.8",null,1000,20000,false);
                final float t=SettingsLayout.top(SettingsLayout.PAINT,SettingsLayout.PAINT_TRANS),h=SettingsLayout.itemH(SettingsLayout.PAINT);
                PitRenderer p=new PitRenderer();p.setPicker(true,true,0);p.setSettings(SettingsLayout.PAINT,lang,-1,new int[]{-1,-1,-1});p.setOrder(ClusterPicker.defaultOrder(),0);
                at.clear();said.clear();
                p.draw(new Canvas(new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB).createGraphics()){
                    @Override public void drawText(String s,float x,float y,Paint q){if(x>=l&&x<r&&y>t&&y<=t+h){at.add(new float[]{x,y-q.getTextSize()*.75f,x+q.measureText(s),y});said.add(s);}super.drawText(s,x,y,q);}
                },800,480,false,new Telemetry(),1_000_000,0,false,null);
                if(!String.join("",said).contains(row.name()))throw new AssertionError(car+" "+lang+": no "+row.name()+" in "+said);
                for(int i=0;i<at.size();i++){float[] a=at.get(i);if(a[2]>r)throw new AssertionError(car+" "+lang+": "+said.get(i)+" out of its cell");
                    for(int k=0;k<i;k++){float[] b=at.get(k);if(a[0]<b[2]&&b[0]<a[2]&&a[1]<b[3]&&b[1]<a[3])throw new AssertionError(car+" "+lang+": "+said.get(i)+" over "+said.get(k));}}
            }
            CarSense.pick(null);
        }
    }
    public static void main(String[] a){
        PitRenderer p=new PitRenderer();Telemetry m=new Telemetry();int[] order=ClusterPicker.defaultOrder();
        p.setPicker(true,true,0);p.setFav(7);p.setSettings(SettingsLayout.SCREENS,"ko",-1,new int[]{-1,-1,-1});
        float max=SettingsLayout.maxScreenScroll();
        for(float sc=0;sc<=max;sc+=8)frame(p,m,order,sc);   // every preview made (one a frame) and every shape seen once
        texts=0;newPaths=0;int frames=0;
        for(float sc=3.37f;sc<=max;sc+=8.3f){frame(p,m,order,sc);frames++;}   // a finger's fractional offsets
        float perFrame=texts/(float)frames;
        if(newPaths!=0)throw new AssertionError("scrolling drew "+newPaths+" new paths");
        if(perFrame>40)throw new AssertionError("scroll frame drew "+perFrame+" texts (the page under the settings drawn again?)");
        // NEW left on five categories: their pills are one still bitmap, so a scroll frame draws no text for them; one opened loses its own
        SettingsLayout.diesel=true;NewMarks.load(null,true,"v1.35.8",null,1000,20000,false);frame(p,m,order,0);
        texts=0;for(int i=0;i<frames;i++)frame(p,m,order,3.37f+i*8.3f);
        if(texts/(float)frames!=perFrame)throw new AssertionError("with NEW marks left a scroll frame drew "+texts/(float)frames+" texts, "+perFrame+" without");
        if(!pill(frame(p,m,order,0),SettingsLayout.PAINT)||!pill(frame(p,m,order,0),SettingsLayout.FX)||pill(frame(p,m,order,0),SettingsLayout.THEME))throw new AssertionError("the pills are not where the marks are");
        NewMarks.tick(0,0,false,true,SettingsLayout.PAINT,0);BufferedImage after=frame(p,m,order,0);
        if(pill(after,SettingsLayout.PAINT)||!pill(after,SettingsLayout.FX))throw new AssertionError("an opened category keeps its pill, or another lost it");
        transRow();
        System.out.println("PASS SettingsScrollTest: "+perFrame+" texts a frame, no new paths");
    }
}
