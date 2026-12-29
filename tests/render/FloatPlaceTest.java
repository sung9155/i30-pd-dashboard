// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import android.graphics.*;
import com.veloster.i18n.UiText;
import java.awt.image.BufferedImage;
import java.util.HashMap;

/** 플로팅 → 실제 크기로 보기: the place is the floating window's own (key, start, edges), only a drag changes it, the buttons keep clear
 *  of the window, and 낮 / 밤 changes no setting. -Damp.dump=dir writes pictures. */
public final class FloatPlaceTest {
    private static final class Mem extends HashMap<String,Integer> implements FloatPlace.Store{int puts;
        public int get(String k,int none){Integer v=super.get(k);return v==null?none:v;}
        public void put(String kx,int x,String ky,int y){puts++;put(kx,x);put(ky,y);}}
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    private static void set(int shape,int n,int size,int scale,int scaleY){FloatPanel.shape=FloatPanel.lastShape=shape;FloatPanel.count=n;FloatPanel.size=size;FloatPanel.scale=scale;FloatPanel.scaleY=scaleY;}
    private static void on(FloatPlace p,String s){check(p.x>=0&&p.y>=0&&(p.x==0||p.x+p.w<=800)&&(p.y==0||p.y+p.h<=480),s+": on the screen (one larger than it: from its corner), "+p.x+","+p.y+" "+p.w+"x"+p.h);}

    public static void main(String[] a)throws Exception{
        UiText.configure("ko","ko");FloatPlace p=new FloatPlace();Mem m=new Mem();
        // ---- opened and closed: nothing is saved
        set(1,4,1,100,0);p.open(true);p.sync(m);
        check(p.x==FloatPanel.defaultX(1,4,1)&&p.y==FloatPanel.defaultY(1,4,1),"never dragged: the window's own corner");
        float cx=p.x+p.w/2f,cy=p.y+p.h/2f;int x0=p.x,y0=p.y;
        check(p.down(cx,cy)&&!p.move(cx+5,cy+4)&&!p.dragging(),"a tap's wobble moves nothing");p.up(m);
        check(m.puts==0&&p.x==x0&&p.y==y0,"a tap, and closing: nothing saved");
        // ---- dragged: the real window's keys
        p.down(cx,cy);check(p.move(300+p.w/2f,200+p.h/2f)&&p.dragging()&&m.puts==0,"dragging: saved only when let go");p.up(m);
        check(m.puts==1&&m.get("float_x_1_4_1",-1)==p.x&&m.get("float_y_1_4_1",-1)==p.y&&!p.dragging(),"let go: float_x_/float_y_<shape>_<n>_<size>, "+m);
        int[] q=FloatPlace.load(m,1,4,1);check(q[0]==p.x&&q[1]==p.y,"the real window comes up there");
        // ---- each shape, count and size has its own; 배율 has not
        int dx=p.x,dy=p.y;set(1,4,2,100,0);p.sync(m);check(p.x==FloatPanel.defaultX(1,4,2)&&p.y==FloatPanel.defaultY(1,4,2),"another size: its own place");
        set(1,4,1,90,0);p.sync(m);check(p.x==dx&&p.y==dy&&p.w==FloatPanel.outW(1,4,1),"배율: the same place, the new size");
        check(m.puts==1,"looking at others saves nothing");
        // ---- another finger, or the view left: back
        cx=p.x+p.w/2f;cy=p.y+p.h/2f;p.down(cx,cy);p.move(cx-90,cy-50);p.cancel();check(p.x==dx&&p.y==dy&&m.puts==1&&!p.dragging(),"cancelled: where it was, not saved");p.up(m);check(m.puts==1,"and its lift is nothing");
        check(!p.down(p.x>400?2:790,p.y>240?2:470)&&!p.move(300,300),"a finger on the map moves nothing");
        // ---- the edges, a stale place, every window; the buttons keep clear and stay under a finger
        int windows=0,hidden=0;
        for(int s=1;s<=FloatPanel.LAST_SHAPE;s++)for(int n=1;n<=FloatPanel.MAX_CELLS;n++)for(int z=0;z<FloatPanel.SIZE_NAMES.length;z++)for(int sc:new int[]{50,100,150}){
            set(s,n,z,sc,0);String at="shape "+s+" cells "+n+" size "+z+" "+sc+" %";Mem k=new Mem();p.open(true);p.sync(k);on(p,at);windows++;
            for(float[] to:new float[][]{{-500,-500},{1300,-500},{1300,900},{-500,900},{400,240}}){
                float fx=p.x+p.w/2f,fy=p.y+p.h/2f;check(p.down(fx,fy),at+": the finger takes it");p.move(fx+30,fy);p.move(to[0],to[1]);on(p,at+" dragged out");p.up(k);
                int[] r=FloatPlace.load(k,s,n,z);check(r[0]==p.x&&r[1]==p.y,at+": saved where it was let go");
                int l=p.barL(),t=p.barT();check(l>=0&&t>=0&&l+FloatPlace.BAR_W<=800&&t+FloatPlace.BAR_H<=480,"the bar on the screen");
                int best=Integer.MAX_VALUE;for(int c=0;c<4;c++)best=Math.min(best,p.hides(c));
                int h=Math.max(0,Math.min(l+FloatPlace.BAR_W,p.x+p.w)-Math.max(l,p.x))*Math.max(0,Math.min(t+FloatPlace.BAR_H,p.y+p.h)-Math.max(t,p.y));
                check(h==best,at+": the corner that hides least, "+h+" / "+best);if(h>0)hidden++;
                check(p.w*p.h-h>=60*30||h==0,at+": enough of the window left to take, "+(p.w*p.h-h));
                for(int b=0;b<5;b++){float[] x=p.box(b);check(p.button((x[0]+x[2])/2,(x[1]+x[3])/2)==b&&x[3]-x[1]>=40&&x[2]-x[0]>=44&&p.onBar(x[0],x[1])&&p.onBar(x[2]-1,x[3]-1),"button "+b);if(b>0)check(x[0]>p.box(b-1)[2],"buttons apart");}}
            k.clear();k.put("float_x_"+s+"_"+n+"_"+z+(FloatPanel.round()?"_r":""),5000);k.put("float_y_"+s+"_"+n+"_"+z+(FloatPanel.round()?"_r":""),-70);k.puts=0;p.open(true);p.sync(k);on(p,at+" a stale place");check(p.y==0&&p.x==Math.max(0,800-p.w)&&k.puts==0,at+": brought back, not saved");}
        System.out.println(windows+" windows; places where even the best corner hides some of the window: "+hidden);

        // ---- the picture: the window's own drawing where it stands, and 낮 / 밤 leaves everything as it was
        PitRenderer r=new PitRenderer();
        for(int d=0;d<3;d++)for(int car=0;car<2;car++)for(int sh:new int[]{1,FloatPanel.ROUND,FloatPanel.LAST_SHAPE}){
            FloatPanel.dn=d;set(sh,4,1,110,0);DayNight.HOLD.night=car==1;p.open(car==1);p.sync(m);r.real=p;
            int skin=FloatPanel.skin,sd=FloatPanel.skinDay,sn=FloatPanel.skinNight;
            BufferedImage one=draw(r,true);p.night=!p.night;BufferedImage two=draw(r,true);
            check(DayNight.HOLD.night==(car==1)&&FloatPanel.dn==d&&FloatPanel.skin==skin&&FloatPanel.skinDay==sd&&FloatPanel.skinNight==sn,"낮 / 밤 is only looked at");
            check(diff(one,two)>50000,"the map changes");p.night=!p.night;check(diff(one,draw(r,true))==0,"and back");}
        String out=System.getProperty("amp.dump");
        FloatPanel.dn=DayNight.AUTO;FloatPanel.skin=FloatSkin.WHITE;
        for(int s=1;s<=FloatPanel.LAST_SHAPE;s++){set(s,FloatPanel.fitCount(s,s%3==0?6:4),1,100,0);DayNight.HOLD.night=s%2==1;p.open(s%2==1);p.sync(new Mem());BufferedImage b=draw(r,true);if(out!=null)save(b,out+"/real_"+s+".png");}
        set(1,4,1,100,0);DayNight.HOLD.night=false;FloatPanel.skin=-1;p.open(false);p.sync(new Mem());p.night=true;if(out!=null)save(draw(r,true),out+"/real_note.png");
        UiText.configure("en","en");FloatPanel.shape=FloatPanel.OFF;p.sync(new Mem());if(out!=null){save(draw(r,true),out+"/real_en.png");FloatPanel.shape=1;save(draw(r,false),out+"/settings_en.png");UiText.configure("ko","ko");save(draw(r,false),out+"/settings.png");}
        System.out.println("ALL OK");
    }
    private static BufferedImage draw(PitRenderer r,boolean real){BufferedImage i=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        r.setPicker(true,true,0);r.setSettings(SettingsLayout.FLOAT,UiText.language(),-1,null);r.setFloatEdit(real?SettingsLayout.REAL_SHEET:-1,0,-1,0,0);
        r.draw(new Canvas(i.createGraphics()),800,480,false,new Telemetry(),1000000L,0,false,null);return i;}
    private static int diff(BufferedImage a,BufferedImage b){int n=0;for(int y=0;y<480;y++)for(int x=0;x<800;x++)if(a.getRGB(x,y)!=b.getRGB(x,y))n++;return n;}
    private static void save(BufferedImage b,String f)throws Exception{javax.imageio.ImageIO.write(b,"png",new java.io.File(f));}
}
