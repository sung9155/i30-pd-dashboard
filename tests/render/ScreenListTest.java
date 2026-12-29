package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import java.awt.image.BufferedImage;

/** The screen list (header ▦: the 6×6 tiles) over the 전체 조망 page: the page, the cover and the tiles are one still picture
 *  made when the list opens, so a frame with the list up draws the header only, and looks the same. */
public final class ScreenListTest {
    static int texts,bitmaps;
    static BufferedImage frame(PitRenderer p,Telemetry m,long now){
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        p.draw(new Canvas(img.createGraphics()){
            @Override public void drawText(String s,float x,float y,Paint q){texts++;super.drawText(s,x,y,q);}
        },800,480,false,m,now,0,false,null);
        return img;
    }
    static boolean same(BufferedImage a,BufferedImage b){return same(a,b,480);}
    static boolean same(BufferedImage a,BufferedImage b,int h){
        for(int y=0;y<h;y++)for(int x=0;x<800;x++)if(a.getRGB(x,y)!=b.getRGB(x,y))return false;
        return true;
    }
    /** -Dshots=dir: the list in both looks, whole, ten screens on, one on, in English. */
    static void shots(PitRenderer p,Telemetry m)throws Exception{
        NewMarks.load(null,true,"test-1225b",ClusterPicker.defaultOrder(),1,20000,false);   // as after an update
        long ten=0,one=ClusterPicker.ALL&~(1L<<22);for(int s:new int[]{0,8,26,25,3,1,22,34,32,28})ten|=1L<<s;ten=ClusterPicker.ALL&~ten;
        String d=System.getProperty("shots");String[] n={"all","ten","one"};long[] off={0,ten,one};
        for(String lang:new String[]{"ko","en"}){com.veloster.i18n.UiText.configure(lang,"ko");
            for(int g=0;g<2;g++)for(int i=0;i<3;i++){ClusterPicker.groups=g==0;p.setPicker(true,false,off[i]);
                android.graphics.Canvas.textHook=(x,r)->{if(r[0]<0||r[1]>800)throw new AssertionError("off the page: "+x);};
                BufferedImage b;try{b=frame(p,m,1_150_000);}finally{android.graphics.Canvas.textHook=null;}
                if(d!=null)javax.imageio.ImageIO.write(b,"png",new java.io.File(d,"list_"+(g==0?"groups_":"mine_")+n[i]+"_"+lang+".png"));}}
        com.veloster.i18n.UiText.configure("ko","ko");NewMarks.load(null,false,null,null,1,20000,false);}
    public static void main(String[] a)throws Exception{com.veloster.i18n.UiText.configure("ko","ko");
        PitRenderer p=new PitRenderer();Telemetry m=new Telemetry();
        p.setPicker(true,false,0);p.setFav(7);
        BufferedImage first=frame(p,m,1_000_000);   // the list opens: page, cover and tiles made once
        texts=0;int frames=20;BufferedImage last=null;long t0=System.nanoTime();
        for(int i=1;i<=frames;i++)last=frame(p,m,1_000_000+i*100);
        float perFrame=texts/(float)frames,ms=(System.nanoTime()-t0)/1e6f/frames;
        // 묶음: another picture at once, still one still one; the switch in the header with it (drawn once)
        ClusterPicker.groups=true;
        BufferedImage gr=frame(p,m,1_100_000);if(same(gr,last))throw new AssertionError("묶음 looks as 내 순서");
        texts=0;for(int i=1;i<=5;i++)if(!same(gr,frame(p,m,1_100_000+i*100)))throw new AssertionError("묶음: a later frame differs");
        if(texts/5>30)throw new AssertionError("묶음: "+texts/5+" texts a frame");
        shots(p,m);ClusterPicker.groups=false;p.setPicker(true,false,0);
        BufferedImage back=frame(p,m,1_200_000);if(!same(first.getSubimage(0,52,800,428),back.getSubimage(0,52,800,428),428))throw new AssertionError("back to 내 순서: as it was");   // under the bar: its clock ticks
        String out=System.getProperty("vn.out");if(out!=null){javax.imageio.ImageIO.write(last,"png",new java.io.File(out));}
        System.out.println("ScreenListTest: "+perFrame+" texts a frame, "+String.format(java.util.Locale.US,"%.1f",ms)+" ms a frame (Java2D)");
        if(!same(first,last))throw new AssertionError("a later frame of the list looks different from the first");
        if(perFrame>30)throw new AssertionError("a frame with the list up drew "+perFrame+" texts (the tiles and the page under them again?)");
        // nothing moves under the list: VehicleDash redraws it once a second (a touch at once), not 10 times
        if(p.previewsPending())throw new AssertionError("the list wants frames");
        // Settings → 화면 makes one preview a frame: frames at 10 a second until every row has one, then once a second
        p.setPicker(true,true,0);p.setSettings(SettingsLayout.SCREENS,"ko",-1,new int[]{-1,-1,-1});
        if(!p.previewsPending())throw new AssertionError("previews to make");
        int n=0;while(p.previewsPending()&&n<200){frame(p,m,2_000_000+n);n++;}
        if(p.previewsPending())throw new AssertionError("previews never all made");
        System.out.println("PASS ScreenListTest ("+n+" frames to make the previews)");
    }
}
