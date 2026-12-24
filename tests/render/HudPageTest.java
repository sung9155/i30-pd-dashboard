package com.veloster.vehicle;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/** HUD (PhonePage.HUD, owner 2026-12-11, v2): read off the windscreen, so pure black around bright ink, the speed big on
 *  every phone shape both ways (its digits over a third of the short side tall), a warning only with a warning (냉각수 hot:
 *  the picture differs from the same moment without it), the speed red over the car's 속도 차임, the turn signal green.
 *  Both pages (PhonePage.HUD 주행, HUD_CRUISE 크루징). -Dsd.out=<dir> keeps the pictures. */
public final class HudPageTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}

    /** scene 0 cruising (left signal on, 2 °C outside), 1 near the shift point with the coolant hot, 2 over the 속도 차임;
     *  hot false: scene 1 without the hot coolant. */
    static BufferedImage draw(int kind,int scene,boolean hot,int w,int h){
        Map<String,Double> v=new HashMap<String,Double>();String[] L=Telemetry.LABELS;
        v.put(L[0],scene==1?5900.0:2300.0);v.put(L[7],scene==2?128.0:scene==1?87.0:62.0);v.put(L[8],scene==1?3.0:5.0);v.put(L[Telemetry.GEAR_SELECTOR],5.0);
        v.put(L[2],scene==1&&hot?112.0:90.0);v.put(L[Telemetry.OIL_ECU],96.0);v.put(L[Telemetry.BAT_VOLTAGE],14.1);v.put(L[Telemetry.FUEL_LEVEL],60.0);
        v.put(L[Telemetry.BOOST],scene==1?1.2:0.1);v.put(L[14],scene==0?2.0:12.0);v.put(L[Telemetry.RANGE],420.0);
        if(scene==0)v.put(L[Telemetry.TURN_LEFT],1.0);
        RemoteState rs=new RemoteState();rs.apply(v,"PETROL","DCT",10000);
        PhonePage.overKmh=chime>=0?chime:scene==2?110:scene==0?110:0;
        BufferedImage img=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        Example.on(true);   // its clock stands still: pictures are compared, and a minute turning between two failed 크루징 (CI, 12-25)
        try{PhonePage.draw(new Canvas(img.createGraphics()),kind,w,h,CarEngine.state.samples,rs.model,CarEngine.state.profile,10400);}finally{Example.on(false);}   // 10400: the blinks (800, 160 ms) on
        return img;
    }

    /** >= 0: the 속도 차임 for the next draws, whatever the scene. */
    static int chime=-1;
    /** A {"navi"} line as the car sends it (CarOutlet.naviLine). */
    static void nav(String line){PhonePage.nav(SettingsBackup.parseJson(line));}
    static int reds(BufferedImage img){
        int n=0;for(int y=0;y<img.getHeight();y+=2)for(int x=0;x<img.getWidth();x+=2){int c=img.getRGB(x,y);if((c>>16&255)>180&&(c>>8&255)<120&&(c&255)<120)n++;}
        return n;
    }

    public static void main(String[] a)throws Exception{
        String out=System.getProperty("sd.out");if(out!=null)new File(out).mkdirs();
        int n=0;
        for(int style=0;style<2;style++){int kind=style==0?PhonePage.HUD:PhonePage.HUD_CRUISE;
        for(int scene=0;scene<3;scene++)
            for(float[] s:PhoneCardsRenderTest.SHAPES)for(int turn=0;turn<2;turn++){
                int w=(int)(turn==0?s[0]:s[1]),h=(int)(turn==0?s[1]:s[0]);   // the whole screen: no status bar in HUD 모드
                BufferedImage img=draw(kind,scene,true,w,h);n++;
                String what="style "+style+" scene "+scene+" "+w+"x"+h;
                check((img.getRGB(2,h/2)&0xffffff)==0&&(img.getRGB(w-3,h/2)&0xffffff)==0,what+": black at the sides");
                int[] box=bright(img,w,h);   // the brightest ink: the speed's digits (and the gear)
                if(scene!=2)check(box[3]-box[1]>Math.min(w,h)/3,what+": big digits, "+(box[3]-box[1])+" px tall");
                if(scene==1)check(differ(img,draw(kind,1,false,w,h)),what+": the warning shows");
                if(scene==2)check(red(img,w,h),what+": the speed red over the chime");
                if(scene==0)check(green(img,w,h),what+": the left signal");
                if(out!=null&&s==PhoneCardsRenderTest.SHAPES[0])ImageIO.write(img,"png",new File(out,"hud_"+"AB".charAt(style)+scene+"_"+(turn==0?"port":"land")+".png"));}}
        // 내비 안내 (2026-12-11): the row shows with a turn or a camera; the speed red over the camera's limit (62 over 50, under
        // the chime's 110); a known limit takes the chime's place (128 under 130, over 110: not red, the same picture as no chime)
        for(int style=0;style<2;style++){int kind=style==0?PhonePage.HUD:PhonePage.HUD_CRUISE;
            for(float[] s:PhoneCardsRenderTest.SHAPES)for(int turn=0;turn<2;turn++){
                int w=(int)(turn==0?s[0]:s[1]),h=(int)(turn==0?s[1]:s[0]);String what="style "+style+" "+w+"x"+h;
                PhonePage.nav=null;BufferedImage plain=draw(kind,0,true,w,h);
                nav("{\"navi\":1,\"t\":\"우회전\",\"a\":90,\"m\":300,\"dk\":12.3,\"eta\":\"14:40\",\"lim\":70,\"cam\":230}");BufferedImage under=draw(kind,0,true,w,h);
                check(differ(plain,under),what+": the guidance row");
                nav("{\"navi\":1,\"t\":\"우회전\",\"a\":90,\"m\":300,\"dk\":12.3,\"eta\":\"14:40\",\"lim\":50,\"cam\":230}");BufferedImage over=draw(kind,0,true,w,h);
                check(reds(over)>reds(under)+200,what+": the speed red over the camera's limit, "+reds(over)+" against "+reds(under));
                nav("{\"navi\":1,\"lim\":130,\"cam\":800}");chime=110;BufferedImage lim=draw(kind,2,true,w,h);chime=0;
                check(!differ(lim,draw(kind,2,true,w,h)),what+": the chime left alone while a limit is known");chime=-1;
                nav("{\"navi\":0}");check(!differ(plain,draw(kind,0,true,w,h)),what+": no guidance, the page as before");
                if(out!=null&&s==PhoneCardsRenderTest.SHAPES[0]){ImageIO.write(over,"png",new File(out,"hud_"+"AB".charAt(style)+"nav_"+(turn==0?"port":"land")+".png"));}
                n+=5;}}
        {   // 안내 표시 (owner 12-16): a roundabout's mark ("k", Tbt.mark) instead of the turned arrow
            int w=(int)PhoneCardsRenderTest.SHAPES[0][1],h=(int)PhoneCardsRenderTest.SHAPES[0][0];
            nav("{\"navi\":1,\"t\":\"회전교차로\",\"a\":90,\"m\":300}");BufferedImage arrow=draw(PhonePage.HUD,0,true,w,h);
            nav("{\"navi\":1,\"t\":\"회전교차로\",\"a\":90,\"m\":300,\"k\":16}");BufferedImage ring=draw(PhonePage.HUD,0,true,w,h);
            check(differ(arrow,ring),"the roundabout mark, not the arrow");n++;
            if(out!=null)ImageIO.write(ring,"png",new File(out,"hud_nav_roundabout_land.png"));}
        for(int turn=0;turn<2;turn++){   // owner 12-18: 0 m (not held) keeps its arrow and says "0 m"; no turn on the way to the
            // destination: the pin, what is left as its distance, the arrival (both HUD pages, both ways)
            int w=(int)(turn==0?PhoneCardsRenderTest.SHAPES[0][0]:PhoneCardsRenderTest.SHAPES[0][1]),h=(int)(turn==0?PhoneCardsRenderTest.SHAPES[0][1]:PhoneCardsRenderTest.SHAPES[0][0]);
            String way=turn==0?"port":"land";
            for(int style=0;style<2;style++){int kind=style==0?PhonePage.HUD:PhonePage.HUD_CRUISE;
                PhonePage.nav=null;BufferedImage plain=draw(kind,0,true,w,h);
                nav("{\"navi\":1,\"t\":\"우회전\",\"a\":90,\"m\":0,\"dk\":11.4,\"eta\":\"0:41\",\"x\":\"가람IC 방면\"}");BufferedImage zero=draw(kind,0,true,w,h);
                check(differ(plain,zero)&&"0 m".equals(PhonePage.nav.dist),way+" "+style+": 0 m shows its turn");
                nav("{\"navi\":1,\"t\":\"목적지까지\",\"a\":0,\"m\":11400,\"k\":64,\"dk\":11.4,\"eta\":\"0:41\"}");BufferedImage dest=draw(kind,0,true,w,h);
                check(differ(plain,dest)&&PhonePage.nav.toward.endsWith(" 0:41")&&PhonePage.nav.left.isEmpty()&&"11.4 km".equals(PhonePage.nav.dist),way+" "+style+": the pin, 11.4 km, the arrival");
                nav("{\"navi\":1,\"dk\":11.4}");check(!differ(plain,draw(kind,0,true,w,h)),way+" "+style+": no route (time type 3): nothing");
                if(out!=null){ImageIO.write(zero,"png",new File(out,"hud_"+"AB".charAt(style)+"nav0m_"+way+".png"));ImageIO.write(dest,"png",new File(out,"hud_"+"AB".charAt(style)+"navdest_"+way+".png"));}
                n+=3;}}
        PhonePage.nav=null;
        PhonePage.overKmh=0;
        System.out.println("PASS HudPageTest: "+n+" pictures");
    }
    /** The bounding box (l, t, r, b) of near-white pixels. */
    static int[] bright(BufferedImage img,int w,int h){
        int l=w,t=h,r=-1,b=-1;
        for(int y=0;y<h;y+=2)for(int x=0;x<w;x+=2){int c=img.getRGB(x,y);if((c>>16&255)>200&&(c>>8&255)>200&&(c&255)>200){l=Math.min(l,x);t=Math.min(t,y);r=Math.max(r,x);b=Math.max(b,y);}}
        return new int[]{l,t,r,b};
    }
    static boolean differ(BufferedImage a,BufferedImage b){
        int n=0;for(int y=0;y<a.getHeight();y+=2)for(int x=0;x<a.getWidth();x+=2)if(a.getRGB(x,y)!=b.getRGB(x,y))n++;
        return n>200;
    }
    static boolean red(BufferedImage img,int w,int h){
        int n=0;for(int y=h/4;y<h*3/4;y+=2)for(int x=0;x<w;x+=2){int c=img.getRGB(x,y);if((c>>16&255)>180&&(c>>8&255)<120&&(c&255)<120)n++;}
        return n>200;
    }
    static boolean green(BufferedImage img,int w,int h){
        int n=0;for(int y=0;y<h;y+=2)for(int x=0;x<w/2;x+=2){int c=img.getRGB(x,y);if((c>>8&255)>150&&(c>>16&255)<120&&(c&255)<160)n++;}
        return n>100;
    }
}
