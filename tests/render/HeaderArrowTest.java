package com.veloster.vehicle;

import android.graphics.Bitmap;
import com.veloster.i18n.UiText;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/** The header strip's ◀ ▶ (owner 12-10, car photo): with the logo on and more tabs than fit, the ◀ sat on the current tab,
 *  half of it and its outline hidden. Every layout (logo off / i30 PD / N, 한/영, few / many tabs, first / last / a middle tab
 *  reached from the end): nothing but the chevron in an arrow's zone, and the current tab clear of both zones.
 *  scripts/test.py runs it once per font (-Dpreview.base: Pretendard, DejaVu, the widest of the font pack in bold), as the
 *  logo's width follows the font (12-10: DejaVu's "D" reached the ◀ on CI, as a wide 설정 → 글꼴 font would on the car).
 *  -Dheader.out=DIR writes the strips as one PNG per font (the before / after pictures). */
public final class HeaderArrowTest {
    private static int checks;
    private static String fail="";
    private static void check(boolean b,String s){checks++;if(!b)fail+=s+"\n";}
    public static void main(String[] a)throws Exception{
        String font=new java.io.File(System.getProperty("preview.base","system")).getName().replace(".ttf","");
        int[] order=ClusterPicker.defaultOrder();   // the screens the page can show without a layout first (0 is the overview; 1, 2 need one)
        int[] o=new int[order.length];int k=0;for(int s:order)if(s>2)o[k++]=s;o[k++]=0;o[k++]=1;o[k++]=2;
        String[] when={"first","last","middle after last"};
        int rows=2*3*2*2*when.length,RH=52+16;
        BufferedImage sheet=new BufferedImage(800,rows*RH,BufferedImage.TYPE_INT_RGB);Graphics2D g=sheet.createGraphics();int row=0;
        for(int rear=0;rear<2;rear++)for(int logo=0;logo<3;logo++)for(String lang:new String[]{"ko","en"})for(int fav:new int[]{3,20}){
            int[] bar=ClusterPicker.bar(o,0,fav);
            for(int wi=0;wi<when.length;wi++){
                HeaderTabs.rearOn=rear==1;PitRenderer.headerLogo=logo>0;PitRenderer.headerLogoN=logo==2;UiText.configure(lang,lang);
                PitRenderer p=new PitRenderer();p.setOrder(o,0);p.setFav(fav);p.setSymmetric(true);
                int[] seq=wi==0?new int[]{bar[0]}:wi==1?new int[]{bar[bar.length-1]}:new int[]{bar[bar.length-1],bar[bar.length/2]};
                Bitmap s=null;long t=3_000_000;
                for(int scr:seq){p.setPage(scr-ClusterPicker.F1);s=p.headerStrip(800,480,false,t+=100);}
                String name=font+" "+(rear==1?"rear button, ":"")+(logo==0?"no logo":logo==1?"i30 PD":"N")+" "+lang+" "+bar.length+" tabs, "+when[wi];
                int[] px=new int[800*52];s.getPixels(px,0,800,0,0,800,52);
                BufferedImage strip=new BufferedImage(800,52,BufferedImage.TYPE_INT_RGB);strip.setRGB(0,0,800,52,px,0,800);
                g.setColor(Color.DARK_GRAY);g.fillRect(0,row*RH,800,16);g.setColor(Color.WHITE);g.drawString(name,4,row*RH+12);
                g.drawImage(strip,0,row*RH+16,null);row++;
                HeaderTabs h=p.header();int bg=px[4*800+(int)HeaderTabs.LEFT+7]|0xff000000;
                if(h.moreLeft())zone(px,bg,HeaderTabs.LEFT,name+": ◀");
                if(h.moreRight())zone(px,bg,HeaderTabs.RIGHT-HeaderTabs.ARROW,name+": ▶");
                int ink=0;for(int y=(int)HeaderTabs.TOP;y<=HeaderTabs.TOP+HeaderTabs.H;y++)for(int x=(int)HeaderTabs.LEFT-2;x<HeaderTabs.LEFT;x++)if((px[y*800+x]|0xff000000)!=bg)ink++;
                check(ink==0,name+": the logo / clock clear of the strip ("+ink+" px just left of it)");
                int c=h.current();
                check(c>=0&&h.x(c)>=h.visL()-0.5f&&h.x(c)+h.width(c)<=h.visR()+0.5f,name+": the current tab clear of the arrows ("+(c<0?"none":h.x(c)+".."+(h.x(c)+h.width(c)))+" in "+h.visL()+".."+h.visR()+")");
                check(!h.moreLeft()||h.hit(HeaderTabs.LEFT+HeaderTabs.ARROW/2,27)==-1,name+": a tap on the ◀ is not the tab under it");
                check(fav>3||(!h.moreLeft()&&!h.moreRight()),name+": three tabs fit, no arrows");
                check(fav<20||wi==0||h.moreLeft(),name+": many tabs scrolled, ◀ shows");
            }
        }
        PitRenderer.headerLogo=PitRenderer.headerLogoN=false;UiText.configure("ko","ko");
        String out=System.getProperty("header.out");
        if(out!=null)javax.imageio.ImageIO.write(sheet,"png",new java.io.File(out,"header_arrows_"+font+".png"));
        if(!fail.isEmpty())throw new AssertionError(fail);
        System.out.println("PASS HeaderArrowTest "+font+" "+checks+" checks");
    }
    /** An arrow's zone (ARROW wide from x0, the tab rows): the bar's background, and the chevron only in its own box. */
    private static void zone(int[] px,int bg,float x0,String name){
        int stray=0;
        for(int y=(int)HeaderTabs.TOP;y<=HeaderTabs.TOP+HeaderTabs.H;y++)for(int x=(int)Math.ceil(x0);x<x0+HeaderTabs.ARROW;x++){
            boolean chevron=y>=19&&y<=35&&x>=x0+1&&x<=x0+HeaderTabs.ARROW-1;
            if(!chevron&&(px[y*800+x]|0xff000000)!=bg)stray++;
        }
        check(stray==0,name+" zone has "+stray+" px of tab");
    }
}
