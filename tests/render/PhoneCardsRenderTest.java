package com.veloster.vehicle;

import android.graphics.Canvas;
import com.i30pd.seconddisplay.Pages;
import java.awt.image.BufferedImage;

/** 폰 게이지 · 그래프 (PhoneCards): on every audit phone shape, landscape and portrait, the grid Pages picks holds whole
 *  cards (none squashed, none outside the area, none overlapping), the cards cover most of the area, the smallest text is
 *  readable, and a picked value, look and the page's JSON read back. -Dsd.out=<dir> keeps the pictures. */
public final class PhoneCardsRenderTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    /** w, h, density (portrait; landscape turned): 16:9 Mi A1, 18:9, 19.5:9, 20:9, 720p, 1440p, a tablet. */
    static final float[][] SHAPES={{1080,1920,3},{1080,2160,2.75f},{1080,2340,2.625f},{1080,2400,2.625f},{720,1280,2},{1440,3200,3.5f},{1600,2560,2}};
    public static void main(String[] a)throws Exception{
        Telemetry m=new Telemetry();long t=1000;
        for(int k=0;k<900;k++){t+=81;double x=k/40.0;
            m.tm(0,(float)(2500+1800*Math.sin(x)),true,t);m.tm(7,(float)(60+40*Math.sin(x/3)),true,t);m.tm(1,(float)(80+15*Math.sin(x/5)),true,t);m.tm(2,90,true,t);
            m.tm(9,(float)(40+40*Math.sin(x*1.3)),true,t);m.tm(10,(float)Math.max(0,20*Math.sin(x/2)),true,t);m.tm(11,(float)(0.4*Math.sin(x)),true,t);m.tm(12,(float)(0.3*Math.cos(x)),true,t);
            m.tm(Telemetry.STEERING,(float)(90*Math.sin(x/2)),true,t);m.tm(Telemetry.POWER,(float)(100+60*Math.sin(x)),true,t);m.tm(Telemetry.TORQUE,(float)(180+60*Math.sin(x)),true,t);
            m.tm(Telemetry.INTAKE,31,true,t);m.tm(Telemetry.BOOST,(float)(0.5+0.6*Math.sin(x)),true,t);m.tm(8,3,true,t);m.tm(Telemetry.BAT_VOLTAGE,14.1f,true,t);m.tm(Telemetry.AMBIENT,7,true,t);}
        long now=t+10;CarEngine.state=null;String out=System.getProperty("sd.out");int n=0;
        PhoneCards pc=new PhoneCards();
        for(float[] s:SHAPES)for(int turn=0;turn<2;turn++)for(int kind=0;kind<3;kind++){
            float d=s[2];int w=(int)(turn==0?s[0]:s[1]),full=(int)(turn==0?s[1]:s[0]);int h=full-Math.round(Pages.barDp(Math.min(w,full)/d)*d);
            Pages.Page pg=new Pages.Page();pg.screen=kind==2?ClusterPicker.GRAPHS:ClusterPicker.GAUGES;pg.dense=kind==1;
            BufferedImage img=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);Canvas c=new Canvas(img.createGraphics());
            int[] sig=new int[Pages.MAX_GAUGES],look=new int[Pages.MAX_GAUGES];float cover,textDp;int count;pc.dp=d;final java.util.TreeSet<String> small=new java.util.TreeSet<String>();Canvas.textHook=(x,b)->{if(!x.trim().isEmpty()&&SecondDisplayFillTest.small(-1,x,b[3]/d))small.add(x+" "+b[3]/d);};String what=(turn==0?"port":"land")+"_"+(kind==0?"gauges":kind==1?"dense":"graphs")+"_"+w+"x"+h;
            if(kind==2){count=Pages.graphRows(h,Math.min(w,full));for(int i=0;i<count;i++)sig[i]=Pages.cardValue(pg,i);
                pc.graphs(c,w,h,count,sig,pg.window,m,now);float u=h/(count*PhoneCards.ROW_H);cover=1;textDp=10*u/d;
                check(count>=(turn==0?5:2)&&count<=Pages.MAX_GRAPHS,what+": "+count+" graphs");
                check(w/u>=380,what+": a graph card "+w/u+" units wide has room for its name, value and min / max");}
            else{int[] g=Pages.gaugeGrid(w,h,d,pg.dense);count=g[0]*g[1];check(count>=2&&count<=Pages.MAX_GAUGES,what+": "+count+" gauges");
                for(int i=0;i<count;i++){sig[i]=Pages.cardValue(pg,i);look[i]=Pages.cardLook(pg,i,g[0]);}
                java.util.Set<Integer> seen=new java.util.HashSet<Integer>();for(int i=0;i<count;i++)check(seen.add(sig[i])&&!Telemetry.noSource(sig[i]),what+": place "+i+" repeats or cannot show "+sig[i]);
                pc.gauges(c,w,h,g[0],g[1],sig,look,m,now);float k=Math.min(w/(float)g[0]/PhoneCards.CELL_W,h/(float)g[1]/PhoneCards.CELL_H);
                cover=count*PhoneCards.CELL_W*PhoneCards.CELL_H*k*k/(w*(float)h);textDp=10*k/d;
                check(GaugeRenderer.CARD_W*k/d>=(pg.dense?113:150),what+": a gauge "+GaugeRenderer.CARD_W*k/d+" dp wide");}
            Canvas.textHook=null;check(small.isEmpty()||Math.min(w,full)/d<360,what+": too small to read, dp: "+small);
            check(pc.rects.size()==count,what+": a place for each card");
            for(int i=0;i<count;i++){float[] r=pc.rects.get(i);check(r[0]>=-0.5f&&r[1]>=-0.5f&&r[2]<=w+0.5f&&r[3]<=h+0.5f,what+": card "+i+" inside");
                check(pc.hit((r[0]+r[2])/2,(r[1]+r[3])/2)==i,what+": card "+i+" is the one under its middle");}
            check(cover>=0.72f,what+": the cards cover "+Math.round(cover*100)+" % of the area");
            check(textDp>=4.5f,what+": smallest text "+textDp+" dp");
            n++;if(out!=null)javax.imageio.ImageIO.write(img,"png",new java.io.File(out,what+".png"));}
        // a picked value and look stay through the page's JSON; a value the cards cannot show falls back to the default
        Pages p=Pages.defaults();Pages.Page gp=new Pages.Page(),rp=new Pages.Page();   // added as the menu's 계기판 화면 does
        gp.type=rp.type=Pages.DASH;gp.screen=ClusterPicker.GAUGES;rp.screen=ClusterPicker.GRAPHS;p.port.add(gp);p.port.add(rp);
        check(Pages.cards(gp)&&Pages.cards(rp)&&Pages.dashScreens().contains(ClusterPicker.GAUGES)&&Pages.dashScreens().contains(ClusterPicker.GRAPHS),"게이지 · 그래프 in the screen list, as card pages");
        gp.vals[2]=Telemetry.BAT_VOLTAGE;gp.looks[2]=1;gp.dense=true;rp.vals[0]=7;rp.window=300000;
        Pages back=Pages.parse(p.toJson());Pages.Page g2=null,r2=null;
        for(Pages.Page q:back.port){if(q.screen==ClusterPicker.GAUGES)g2=q;if(q.screen==ClusterPicker.GRAPHS)r2=q;}
        check(g2.vals[2]==Telemetry.BAT_VOLTAGE&&g2.looks[2]==1&&g2.dense&&g2.vals[0]==-1&&Pages.cardValue(g2,0)==0&&Pages.cardLook(g2,0,2)==0&&Pages.cardLook(g2,5,2)==2,"a gauge's value, look and 촘촘히 read back");
        check(r2.vals[0]==7&&r2.window==300000&&Pages.cardValue(r2,1)==2,"a graph's value and 5분 read back");
        check(Pages.validValue(3)==-1&&Pages.validValue(-5)==-1&&Pages.validValue(Telemetry.LABELS.length)==-1&&Pages.validValue(7)==7,"only values the cards can show");
        System.out.println("PASS PhoneCardsRenderTest ("+n+" pictures)");
    }
}
