// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import android.graphics.Bitmap;
import com.veloster.i18n.UiText;
import java.awt.image.BufferedImage;
import java.util.Arrays;

/** 상단 바의 크루즈 · 차로 (owner 12-29) beside everything else the bar can hold: logo, clock, 후방 보기, language, no chip / weather /
 *  a turn / a turn with lanes and a limit. It stands between the tabs and the chip, moves neither the chip nor the buttons, takes no
 *  room with nothing to show, and gives way when the tabs would have too little. -Dmark.out=DIR writes the strips. */
public final class CruiseMarkTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static final int N=CruiseLane.NONE,OFF=CruiseLane.OFF,ON=CruiseLane.ON,W=CruiseLane.WAIT,L=CruiseLane.LOST,B=CruiseLane.BOTH,A=CruiseLane.ASSIST;
    static final Telemetry MODEL=new Telemetry();static long now=5_000_000;
    static void car(int cruise,int lane){car(cruise,lane,false);}
    static void car(int cruise,int lane,boolean left){CarEngine.state=new CarEngine.CarState(now,1,MODEL.snapshot(now),MODEL.profile(),0,0,cruise,lane,0,left,LaneOff.NEVER);}
    static int[] strip(PitRenderer p){Bitmap s=p.headerStrip(800,480,false,now+=100);int[] px=new int[800*52];s.getPixels(px,0,800,0,0,800,52);return px;}
    /** The same from x to the bar's right end. */
    static boolean same(int[] a,int[] b,float from){for(int y=0;y<52;y++)for(int x=(int)Math.ceil(from);x<800;x++)if(a[y*800+x]!=b[y*800+x])return false;return true;}
    static void chip(int k){
        Tbt.set(Tbt.NONE,now);PitRenderer.naviLanes=null;PitRenderer.naviLimit=0;Wx.headerOn=k==1;Wx.temp=k==1?"-12°":"";Wx.kind=k==1?1:Wx.K_NONE;
        if(k>1)Tbt.set(Tbt.parse(NaviChipTest.dump("TURN","350.0 METER","11.4","41",1)),now);
        if(k==3){PitRenderer.naviLimit=100;PitRenderer.naviLanes=NaviLanes.plain(4);}
    }
    public static void main(String[] a)throws Exception{
        String out=System.getProperty("mark.out");int shown=0,none=0;float least=999;
        int[] order=ClusterPicker.defaultOrder(),o=new int[order.length];int k=0;for(int s:order)if(s>2)o[k++]=s;o[k++]=0;o[k++]=1;o[k++]=2;
        String[] chips={"no chip","weather","turn","turn + lanes + limit"};
        for(String lang:new String[]{"ko","en"})for(int logo=0;logo<3;logo++)for(int c12=0;c12<2;c12++)for(int rear=0;rear<2;rear++)for(int c=0;c<4;c++)for(int style=0;style<2;style++){
            UiText.configure(lang,lang);PitRenderer.headerLogo=logo>0;PitRenderer.headerLogoN=logo==2;HeaderTabs.rearOn=rear==1;PitRenderer.cruiseMark=style;chip(c);
            String at=lang+(logo==0?"":logo==1?" i30 PD":" N")+(c12==1?" 12h":"")+(rear==1?" rear":"")+", "+chips[c]+", "+(style==0?"picture":"words");
            PitRenderer p=new PitRenderer();p.clock12=c12==1;p.setOrder(o,0);p.setFav(20);p.setSymmetric(true);p.setPage(ClusterPicker.nth(4)-ClusterPicker.F1);
            car(OFF,W);int[] base=strip(p);float chip=HeaderTabs.CHIP_L,right=HeaderTabs.RIGHT;
            check(right==chip,at+": nothing to show takes no room");
            for(int[] q:new int[][]{{N,N},{OFF,L},{N,W},{OFF,N}}){car(q[0],q[1]);check(Arrays.equals(strip(p),base),at+": no mark for "+q[0]+" "+q[1]);}
            int[][] st={{ON,N},{ON,W},{OFF,B},{ON,B},{OFF,A},{ON,A},{ON,L,1},{OFF,L,1}};int[][] px=new int[st.length][];
            for(int i=0;i<st.length;i++){car(st[i][0],st[i][1],st[i].length>2);px[i]=strip(p);
                check(HeaderTabs.CHIP_L==chip&&same(px[i],base,chip),at+": the chip, the clock and the buttons as they were");
                float w=style==0?HeaderTabs.CRUISE_PIC:HeaderTabs.CRUISE_TEXT;
                if(HeaderTabs.RIGHT==chip){check(chip-HeaderTabs.LEFT-PitRenderer.TABS_MIN<w&&Arrays.equals(px[i],base),at+": left out only without room");none++;continue;}
                shown++;least=Math.min(least,HeaderTabs.RIGHT-HeaderTabs.LEFT);
                check(HeaderTabs.RIGHT==chip-w&&HeaderTabs.RIGHT-HeaderTabs.LEFT>=PitRenderer.TABS_MIN,at+": room for the tabs");
                HeaderTabs h=p.header();int cur=h.current();check(h.x(cur)>=h.visL()-.5f&&h.x(cur)+h.width(cur)<=h.visR()+.5f,at+": the current tab in view");
                check(h.hit(HeaderTabs.RIGHT+10,26)==-1&&!HeaderTabs.onChip(HeaderTabs.RIGHT+10,26)&&!HeaderTabs.list(HeaderTabs.RIGHT+10,26)&&!HeaderTabs.rear(HeaderTabs.RIGHT+10,26),at+": a tap on it is nothing");
                for(int j=0;j<i;j++)check(!Arrays.equals(px[i],px[j]),at+": state "+i+" looks other than "+j);
                if(out!=null){BufferedImage im=new BufferedImage(800,52,BufferedImage.TYPE_INT_RGB);im.setRGB(0,0,800,52,px[i],0,800);
                    javax.imageio.ImageIO.write(im,"png",new java.io.File(out,(at+" "+i).replaceAll("[ ,+]+","_")+".png"));}}
            car(N,N,true);check(HeaderTabs.RIGHT==HeaderTabs.CHIP_L||!Arrays.equals(strip(p),base),at+": 꺼짐 by itself too");   // 꺼짐 (owner 2027-01-02) is the last two
            car(ON,A,true);PitRenderer.cruiseMark=PitRenderer.CRUISE_OFF;int[] off=strip(p);check(HeaderTabs.RIGHT==HeaderTabs.CHIP_L&&same(off,base,HeaderTabs.CHIP_L)||c>1,at+": 끔 = gone at once");
        }
        check(shown>none*3,"shown in most layouts: "+shown+", left out "+none);
        PitRenderer.headerLogo=PitRenderer.headerLogoN=HeaderTabs.rearOn=false;PitRenderer.cruiseMark=0;PitRenderer.naviLanes=null;PitRenderer.naviLimit=0;Wx.temp="";CarEngine.state=null;Tbt.set(Tbt.NONE,now);
        System.out.println("PASS CruiseMarkTest "+checks+" checks, drawn "+shown+", no room "+none+", the narrowest strip "+least);
    }
}
