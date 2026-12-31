package com.veloster.vehicle;

import java.awt.image.BufferedImage;

/** 세컨드 디스플레이 상단바 (PhoneBar) from a narrow portrait phone to a tablet, with and without a notch at the sides: every
 *  piece inside the safe area, none over another, nothing clipped; the speed, the link's state and the menu always there;
 *  pieces go by priority (speed · state > rate > the rest). -Dbar.out=<dir> keeps the pictures.
 *  Text is measured with Pretendard from the repo, on every PC: several checks hang on a dp of text width, and the PC's own
 *  font gave another result on an English Windows (Malgun Gothic) and on the Linux CI runner than on a Korean Windows. */
public final class PhoneBarTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    /** The battery's percent inside its body (owner 2026-12-10, as an iPhone's): "100" with a dp to spare each side, the
     *  icon and its nub or bolt inside the bar and over no other piece. */
    private static void pctClear(PhoneBar b,String at,float l,float r){
        if(b.wd[PhoneBar.BATT]<=0)return;
        for(String v:new String[]{"5","85","100"})check(b.width(v,b.pctSize(v),android.graphics.Typeface.DEFAULT_BOLD)<=PhoneBar.BW-4-2+.01f,at+": "+v+" inside the battery");
        check(b.pctSize("85")==PhoneBar.PCT&&b.pctSize("100")>=PhoneBar.PCT*0.8f,at+": two digits full size, 100 not much smaller");
        float pl=b.x[PhoneBar.BATT],pr=pl+PhoneBar.BW+5;   // the bolt's right tip
        check(pl>=l+2&&pr<=r-2,at+": the battery inside the bar");
        for(int i=0;i<PhoneBar.N;i++)if(i!=PhoneBar.BATT&&b.wd[i]>0)check(pr<=b.x[i]+.01f||pl>=b.x[i]+b.wd[i]-.01f,at+": the battery over piece "+i);
    }
    public static void main(String[] a)throws Exception{
        com.veloster.i18n.UiText.configure("ko","ko");
        System.setProperty("preview.base","apps/dashboard/assets/fonts/Pretendard-Regular.ttf");   // before the first Paint (run from the repo's root, as scripts/test.py does)
        String out=System.getProperty("bar.out");
        PhoneBar.Info in=new PhoneBar.Info();
        in.link=0;in.method="블루투스";in.quality=4;in.hz=20;in.ms=34;in.speed=87;in.gear="D4";in.clock="22:35";in.page="성능";in.logo=true;in.rec=true;in.charging=true;
        float[] widths={280,320,360,411,480,640,731,850,1000,1280};int all=0;
        for(int bat:new int[]{-1,85,100,9})for(int link=0;link<4;link++)for(float w:widths)for(float side:new float[]{0,32}){if(side>0&&w<600)continue;   // a notch at the sides: landscape only
            in.link=link;in.speed=link<2?87:Float.NaN;in.batt=bat;
            float h=PhoneBar.height(Math.min(w,w>600?411:w)),l=side,r=side;
            PhoneBar b=PhoneBar.layout(in,w,h,l,r);String at=w+"dp link "+link+" side "+side+" battery "+bat;
            check(b.wd[PhoneBar.SPEED]>0&&b.wd[PhoneBar.LINK]>0&&b.wd[PhoneBar.MENU]>0,at+": speed, state and menu always");
            float last=-1;Integer prev=null;
            Integer[] order=new Integer[PhoneBar.N];for(int i=0;i<PhoneBar.N;i++)order[i]=i;
            java.util.Arrays.sort(order,(p,q)->Float.compare(b.x[p],b.x[q]));
            for(int i:order){if(b.wd[i]<=0)continue;
                check(b.x[i]>=l+PhoneBar.PAD-.01f&&b.x[i]+b.wd[i]<=w-r-PhoneBar.PAD+.01f,at+": piece "+i+" inside the safe area");
                check(b.x[i]>=last-.01f,at+": piece "+i+" over "+prev);last=b.x[i]+b.wd[i];prev=i;}
            pctClear(b,at,l,w-r);
            if(bat<0)for(int i=0;i<PhoneBar.N;i++)if(b.wd[i]>0)for(int j=0;j<PhoneBar.N;j++)
                if(PhoneBar.PRI[j]<PhoneBar.PRI[i]&&b.wd[j]==0&&!(j==PhoneBar.GEAR&&in.gear.isEmpty())&&!(j==PhoneBar.MUSIC&&in.title.isEmpty())&&!(j==PhoneBar.SIGNAL&&link==1))check(false,at+": "+i+" kept but "+j+" (before it) dropped");
            all++;
            if(out!=null&&side==0&&bat<0){float dp=2.625f;int pw=Math.round(w*dp),ph=Math.round(h*dp);
                BufferedImage img=new BufferedImage(pw,ph,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D g=img.createGraphics();
                g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,java.awt.RenderingHints.VALUE_ANTIALIAS_ON);g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                PhoneBar.draw(new android.graphics.Canvas(g),pw,w>600?411*dp:ph*20,dp,0,0,0,in,1000);
                new java.io.File(out).mkdirs();javax.imageio.ImageIO.write(img,"png",new java.io.File(out,"bar_"+link+"_"+(int)w+".png"));}
        }
        // the battery never pushes out another piece (owner 2026-12-08): every width, with and without it, the same pieces shown
        for(float w:widths)for(int link=0;link<4;link++){in.link=link;float h=PhoneBar.height(Math.min(w,w>600?411:w));
            in.batt=-1;PhoneBar b0=PhoneBar.layout(in,w,h,0,0);float[] w0=b0.wd.clone();in.batt=85;PhoneBar b1=PhoneBar.layout(in,w,h,0,0);
            for(int i=0;i<PhoneBar.N;i++)if(b1.tight==0?!PhoneBar.SPARE[i]&&i!=PhoneBar.BATT:i==PhoneBar.LINK||i==PhoneBar.SPEED||i==PhoneBar.MENU||i==PhoneBar.SET||i==PhoneBar.LOGO)check((w0[i]>0)==(b1.wd[i]>0),w+"dp link "+link+": the battery pushed out piece "+i+" "+java.util.Arrays.toString(w0)+" / "+java.util.Arrays.toString(b1.wd)+" tight "+b1.tight);
}
        in.link=0;in.batt=85;in.speed=87;
        int bat0=in.batt;in.title="Coastline Drive";in.artist="Moonbird";in.batt=-1;in.link=0;
        check(PhoneBar.layout(in,850,48,0,0).wd[PhoneBar.MUSIC]>0,"the track on a wide bar");
        check(PhoneBar.layout(in,850,48,0,0).wd[PhoneBar.METHOD]>0||PhoneBar.layout(in,850,48,0,0).wd[PhoneBar.PAGE]==0,"the page name goes before the track");
        in.title="";in.artist="";in.batt=bat0;
        for(float w:new float[]{320,360,393,411,640,731,850,914}){PhoneBar bb=PhoneBar.layout(in,w,48,0,0);StringBuilder sb=new StringBuilder();for(int i=0;i<PhoneBar.N;i++)sb.append(bb.wd[i]>0?Math.round(bb.wd[i])+" ":"- ");System.out.println("battery at "+w+" dp: "+sb+" tight "+bb.tight);}
        // 290: 재연결 중 with gaps of 8 leaves no room for ⚙; the squeeze keeps it and the battery (before 12-09 step 0 dropped ⚙ and put the battery in its place)
        for(float w:new float[]{290,300,320,340,360,393,411})for(int link=0;link<4;link++){in.link=link;PhoneBar bb=PhoneBar.layout(in,w,48,0,0);   // owner 2026-12-08: Mi A1 portrait is 360 dp
            check(bb.wd[PhoneBar.BATT]>0&&bb.wd[PhoneBar.LINK]>0&&bb.wd[PhoneBar.SPEED]>0&&bb.wd[PhoneBar.MENU]>0&&bb.wd[PhoneBar.SET]>0,w+" dp link "+link+": the battery, link, speed and both buttons");
            if(w>=393)check(bb.wd[PhoneBar.HZ]>0,w+" dp link "+link+": the rate stays");}
        // English (Connected, Reconnecting: wider chips) on a phone upright: the same pieces, the battery and its percent (under
        // 340 dp the English chip leaves no room for the battery at all, as before)
        com.veloster.i18n.UiText.configure("en","en");
        for(float w:new float[]{340,360,393,411})for(int link=0;link<4;link++){in.link=link;PhoneBar bb=PhoneBar.layout(in,w,48,0,0);
            check(bb.wd[PhoneBar.BATT]>0&&bb.wd[PhoneBar.LINK]>0&&bb.wd[PhoneBar.SPEED]>0&&bb.wd[PhoneBar.MENU]>0&&bb.wd[PhoneBar.SET]>0,"en "+w+" dp link "+link+": the battery, link, speed and both buttons");
            pctClear(bb,"en "+w+" dp link "+link,0,w);
            if(w>=411||w>=393&&link<2)check(bb.wd[PhoneBar.HZ]>0,"en "+w+" dp link "+link+": the rate stays (the squeezed state chip makes room for the 0.70 battery)");}
        if(out!=null)for(int lk=0;lk<4;lk++)for(float w:new float[]{360,393,411,731,914}){in.link=lk;in.batt=85;float dp=2.625f,hh=PhoneBar.height(Math.min(w,w>600?411:w));
            int pw=Math.round(w*dp),ph=Math.round(hh*dp);BufferedImage img=new BufferedImage(pw,ph,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D g=img.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,java.awt.RenderingHints.VALUE_ANTIALIAS_ON);g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            PhoneBar.draw(new android.graphics.Canvas(g),pw,w>600?411*dp:ph*20,dp,0,0,0,in,1000);javax.imageio.ImageIO.write(img,"png",new java.io.File(out,"en_batt_85c_L"+in.link+"_"+(int)w+".png"));}
        // 차종별 로고 (owner 12-22): the car's name from the car (cfg car_product), "i30 PD" as before, none for an unknown car
        {RemoteConfig rc=new RemoteConfig();int bt0=in.batt;in.batt=-1;in.link=0;String pg0=in.page,me0=in.method;in.page="";in.method="";in.rec=false;   // room for the logo (it goes first when the bar is full)
         float pdW=PhoneBar.layout(in,850,PhoneBar.height(411),0,0).wd[PhoneBar.LOGO];check(pdW==100,"i30 PD: the logo as before, 100 dp: "+pdW);
         for(String car:new String[]{"ad_kr","adpe_kr","js_kr","lffl_kr","ig_kr","os_kr","os19_kr","tlfl_kr","qx_kr","tm_kr","ig19_kr","vf_kr","vfsd_kr","nc18_kr","lfflhev_kr","lfflphev_kr","aehev_kr","aephev_kr","ighev_kr","ighev19_kr","osev_kr","pd_kr"}){java.util.Map<String,Object> v=new java.util.HashMap<String,Object>();v.put("car_product",car);rc.merge(v,true);rc.apply(true,"n",true);
             check(CarModel.current().product.equals(car),car+": the phone follows the car");
             for(float w:new float[]{411,731,914}){float hh=PhoneBar.height(Math.min(w,w>600?411:w));PhoneBar b=PhoneBar.layout(in,w,hh,0,0);float lw=b.wd[PhoneBar.LOGO];
                 check(car.equals("osev_kr")?lw==0:car.equals("pd_kr")?lw==100||lw==0:lw<=23*(hh-12)/38f+120+4+.01f,car+" "+w+" dp: logo width "+lw);
                 for(int i=0;i<PhoneBar.N;i++)if(i!=PhoneBar.LOGO&&b.wd[i]>0&&lw>0)check(b.x[i]>=b.x[PhoneBar.LOGO]+lw-.01f||b.x[i]+b.wd[i]<=b.x[PhoneBar.LOGO]+.01f,car+" "+w+" dp: logo over piece "+i);
                 if(out!=null&&w!=731&&lw>=0){float dp=2.625f;int pw=Math.round(w*dp),ph=Math.round(hh*dp);BufferedImage img=new BufferedImage(pw,ph,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D g=img.createGraphics();
                     g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,java.awt.RenderingHints.VALUE_ANTIALIAS_ON);g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                     PhoneBar.draw(new android.graphics.Canvas(g),pw,w>600?411*dp:ph*20,dp,0,0,0,in,1000);javax.imageio.ImageIO.write(img,"png",new java.io.File(out,"car_"+car+"_"+(int)w+".png"));}}}
         rc.merge(new java.util.HashMap<String,Object>(),true);rc.apply(true,"n",true);check(CarModel.current().product.equals("pd_kr"),"an older car sends no car_product: the PD");
         check(CarModel.icon(CarModel.iconPick,"").equals("i30"),"an older car sends no 앱 아이콘: i30 on the update card");
         for(String[] k:new String[][]{{"js","js"},{"i30","i30"},{"dn9","i30"}}){java.util.Map<String,Object> v=new java.util.HashMap<String,Object>();v.put("car_icon",k[0]);rc.merge(v,false);rc.apply(true,"n",true);check(CarModel.icon(CarModel.iconPick,"").equals(k[1]),"앱 아이콘 "+k[0]+" on the update card");}
         rc.merge(new java.util.HashMap<String,Object>(),true);rc.apply(true,"n",true);
         in.page=pg0;in.method=me0;in.rec=true;in.batt=bt0;com.veloster.i18n.UiText.configure("ko","ko");}
        com.veloster.i18n.UiText.configure("ko","ko");
        in.link=0;check(PhoneBar.layout(in,411,48,0,0).tight==0,"411 dp: nothing squeezed");
        check(PhoneBar.layout(in,731,48,0,0).wd[PhoneBar.BATT]>0,"landscape 16:9: the battery");
        if(out!=null)for(int[] v:new int[][]{{100,0},{85,1},{62,0},{50,0},{21,0},{15,0},{9,0},{100,1}})for(float w:new float[]{320,360,411,731,914}){in.batt=v[0];in.charging=v[1]!=0;float dp=2.625f,hh=PhoneBar.height(Math.min(w,w>600?411:w));
            int pw=Math.round(w*dp),ph=Math.round(hh*dp);BufferedImage img=new BufferedImage(pw,ph,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D g=img.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,java.awt.RenderingHints.VALUE_ANTIALIAS_ON);g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            PhoneBar.draw(new android.graphics.Canvas(g),pw,w>600?411*dp:ph*20,dp,0,0,0,in,1000);javax.imageio.ImageIO.write(img,"png",new java.io.File(out,"batt_"+v[0]+(v[1]!=0?"c":"")+"_"+(int)w+".png"));}
        in.batt=85;in.charging=true;
        in.link=0;PhoneBar b=PhoneBar.layout(in,411,48,0,0);
        check(b.wd[PhoneBar.HZ]>0&&b.wd[PhoneBar.SET]>0&&b.wd[PhoneBar.MENU]>0,"a 411 dp portrait phone keeps the rate, ☷ and ⚙ (the delay gives way to the gear, owner 2026-12-08)");
        b=PhoneBar.layout(in,280,48,0,0);check(b.wd[PhoneBar.HZ]==0||b.wd[PhoneBar.SPEED]>0,"the rate goes before the speed");
        // the page name: without the battery, as this was written (12-07). With it the page name (SPARE) may give way: it stayed
        // by under 1 dp of Arial's digits, and went with Malgun Gothic's or Pretendard's.
        in.batt=-1;b=PhoneBar.layout(in,731,48,0,0);check(b.wd[PhoneBar.CLOCK]>0&&b.wd[PhoneBar.GEAR]>0&&b.wd[PhoneBar.PAGE]>0,"landscape: gear, clock, page name");
        in.batt=85;b=PhoneBar.layout(in,731,48,0,0);check(b.wd[PhoneBar.CLOCK]>0&&b.wd[PhoneBar.GEAR]>0&&b.wd[PhoneBar.BATT]>0,"landscape with the battery: gear and clock stay");
        check(PhoneBar.height(411)==48&&PhoneBar.height(800)>48,"a thumb's 48 dp, taller on a tablet");
        System.out.println("PASS PhoneBarTest: "+all+" widths x states x notches");
    }
}
