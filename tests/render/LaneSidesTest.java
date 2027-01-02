// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import com.veloster.i18n.UiText;
import java.awt.image.BufferedImage;

/** 풀림 표시 (LaneOff, owner 2027-01-02) on every screen and every floating shape: the two lines are there, cover nothing bright, and
 *  give way to the shift warning, the lists, 끔, 내 차 3D and 네온 드라이브. Telemetry made up. -Dlane.out=DIR writes the pictures. */
public final class LaneSidesTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static final long NOW=5_000_000;static final Telemetry MODEL=new Telemetry();static final VehicleProfile PROF=MODEL.profile();
    static String out=System.getProperty("lane.out");
    /** rpm 0: as driven, no warning. age: ms since the release, -1 none. */
    static Telemetry car(long now,int rpm){Telemetry t=new Telemetry();
        for(float[] x:new float[][]{{0,rpm==0?2200:rpm},{7,88},{8,rpm==0?6:3},{9,40},{2,90},{Telemetry.BOOST,.6f},{13,-20},{Telemetry.TPMS_FL,34},{Telemetry.TPMS_FR,34},{Telemetry.TPMS_RL,35},{Telemetry.TPMS_RR,35}})t.tm((int)x[0],x[1],true,now);return t;}
    static void state(Telemetry t,long now,long age){CarEngine.state=new CarEngine.CarState(now,1,t.snapshot(now),PROF,0,96,CruiseLane.ON,CruiseLane.LOST,0,age>=0,age<0?LaneOff.NEVER:now-age);}
    static PitRenderer screen(int s){PitRenderer r=new PitRenderer();f1=s==ClusterPicker.F1;
        if(s==ClusterPicker.GAUGES)r.setGaugeLayout(new GaugeLayout());else if(s==ClusterPicker.GRAPHS)r.setGraphLayout(new GraphLayout());else if(s>ClusterPicker.F1){r.setSymmetric(true);r.setPage(ClusterPicker.page(s));}return r;}
    static boolean f1;
    static int[] page(PitRenderer r,int rpm,long age){Telemetry t=car(NOW,rpm);state(t,NOW,age);Bitmap b=Bitmap.createBitmap(800,480,Bitmap.Config.ARGB_8888);r.draw(new Canvas(b),800,480,f1,t,NOW);return px(b,800,480);}
    static int[] px(Bitmap b,int w,int h){int[] p=new int[w*h];b.getPixels(p,0,w,0,0,w,h);return p;}
    static int lum(int c){return ((c>>16&255)*30+(c>>8&255)*59+(c&255)*11)/100;}
    static boolean lines(int[] p){int a=p[266*800+3],b=p[266*800+796],q=PitRenderer.sidesColor(1);int n=0;for(int c:new int[]{a,b})for(int s=0;s<24;s+=8)n=Math.max(n,Math.abs((c>>s&255)-(q>>s&255)));return n<4;}
    static void save(int[] p,int w,int h,String n)throws Exception{if(out==null)return;BufferedImage i=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);i.setRGB(0,0,w,h,p,0,w);javax.imageio.ImageIO.write(i,"png",new java.io.File(out,n+".png"));}

    public static void main(String[] a)throws Exception{
        UiText.configure("ko","ko");Theme.select("n");String cover="";DayNight.HOLD.night=false;
        for(int s:ClusterPicker.defaultOrder()){boolean own=s==ClusterPicker.CAR3D||s==ClusterPicker.NEON_DRIVE;
            int[] base=page(screen(s),0,-1),p=page(screen(s),0,500);check(!lines(base)&&lines(p)!=own,"screen "+s+": "+(own?"none there":"the lines"));save(p,800,480,"s"+(s<10?"0":"")+s);
            if(own)continue;int n=0;for(int y=60;y<472;y++)for(int x=0;x<6;x++)for(int k=0;k<2;k++)if(lum(base[y*800+(k==0?x:799-x)])>110)n++;
            if(n>0)cover+=" "+s+":"+n;
            check(!lines(page(screen(s),0,LaneOff.LINE_MS)),"screen "+s+": gone after 2.5 s");}
        PitRenderer r=screen(8);check(!lines(page(r,7000,500)),"a shift warning first");check(r.sidesDrawn==0,"and the frame knows");
        page(r,0,LaneOff.LINE_MS-400);check(r.sidesDrawn==.5f,"fading: "+r.sidesDrawn);check(PitRenderer.laneSides(CarEngine.state,NOW+10)!=r.sidesDrawn,"the next frame differs");
        page(r,0,500);check(PitRenderer.laneSides(CarEngine.state,NOW+600)==r.sidesDrawn,"no frame needed while they stand");
        PitRenderer.cruiseMark=PitRenderer.CRUISE_OFF;check(!lines(page(screen(8),0,500)),"끔");PitRenderer.cruiseMark=PitRenderer.CRUISE_TEXT;check(lines(page(screen(8),0,500)),"글자 too");PitRenderer.cruiseMark=0;
        DayNight.HOLD.night=true;int[] night=page(screen(8),0,500);DayNight.HOLD.night=false;int[] day=page(screen(8),0,500);check(lum(night[266*800+3])<lum(day[266*800+3])*.8f,"dimmer at night");save(night,800,480,"night08");

        // the floating window: every shape, count and size, day and night
        String fcover="";
        for(int day1=0;day1<2;day1++){DayNight.HOLD.night=day1==0;DayNight.oemDim=day1==0?2:1;FloatPanel.dayNightReset();FloatPanel.dn=DayNight.AUTO;FloatPanel.skinDay=FloatSkin.WHITE;FloatPanel.skinNight=0;FloatPanel.skin=0;
            for(int sh=1;sh<FloatPanel.SHAPE_NAMES.length;sh++)for(int n=1;n<=6;n++){if(FloatPanel.fitCount(sh,n)!=n)continue;for(int z=0;z<3;z++){
                FloatPanel.shape=FloatPanel.lastShape=sh;FloatPanel.count=n;FloatPanel.size=z;int w=FloatPanel.outW(sh,n,z),h=FloatPanel.outH(sh,n,z);String at=(day1==0?"night ":"day ")+FloatPanel.SHAPE_NAMES[sh]+" "+n+" size "+z;
                int[] b0=win(sh,n,z,w,h,0,-1),b1=win(sh,n,z,w,h,0,500),off=win(sh,n,z,w,h,0,LaneOff.LINE_MS);int in=0,far=0,hid=0;check(java.util.Arrays.equals(b0,off),at+": gone after 2.5 s");float t=4*FloatPanel.kOf(z);
                for(int y=0;y<h;y++)for(int x=0;x<w;x++){int i=y*w+x;if(b0[i]==b1[i])continue;if(x<=t||x>=w-t-1)in++;else far++;}
                check(in>0&&far==0,at+": the lines at the sides only, "+in+" "+far);
                for(int y=0;y<h;y++)for(int x=0;x<w;x++)if((x<t||x>=w-t)&&b0[y*w+x]!=b1[y*w+x]){int d=Math.abs(lum(b0[y*w+x])-lum(b0[y*w+(x<t?(int)t+1:w-(int)t-2)]));if(d>70)hid++;}
                if(hid>0)fcover+=" "+at+":"+hid+";";
                if(z==1)save(b1,w,h,"f"+day1+"_"+sh+"_"+n);
            }}}
        FloatPanel.shape=FloatPanel.lastShape=1;FloatPanel.count=4;FloatPanel.size=1;int w=FloatPanel.outW(1,4,1),h=FloatPanel.outH(1,4,1);
        check(java.util.Arrays.equals(win(1,4,1,w,h,7000,-1),win(1,4,1,w,h,7000,500)),"the window's shift light first");
        Telemetry t=car(NOW,0);state(t,NOW,500);Telemetry.Sample[] q=t.snapshot(NOW);FloatPanel.tick(4,1,q,PROF,NOW);check(!FloatPanel.tick(4,1,q,PROF,NOW+300),"no window frame while the lines stand");check(FloatPanel.tick(4,1,q,PROF,NOW+1600),"one when they fade");
        PitRenderer.cruiseMark=PitRenderer.CRUISE_OFF;check(FloatPanel.sides(q,PROF,NOW)==0,"끔: none on the window");PitRenderer.cruiseMark=0;CarEngine.state=null;
        System.out.println("PASS LaneSidesTest "+checks+" checks, bright under the lines:"+cover+" |"+fcover);
    }
    static int[] win(int sh,int n,int z,int w,int h,int rpm,long age){Telemetry t=car(NOW,rpm);state(t,NOW,age);Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.drawColor(0xff808080);FloatPanel.draw(c,sh,n,z,t.snapshot(NOW),PROF,NOW);return px(b,w,h);}
}
