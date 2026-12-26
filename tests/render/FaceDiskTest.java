package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import com.veloster.i18n.UiText;
import java.awt.image.BufferedImage;
import java.io.File;

/** 화면의 구운 층 저장 (car 12-26: a screen's first frame took about 1 s, most of it the face baked again on every visit):
 *  1. the second visit reads the face, and its frame is the drawn one px for px; 2. after a setting that shows, a kept face is never the
 *  old look (every setting of ThumbKeyTest, there and back); 3. a cut or foreign file is not shown; 4. 카오디오 shows no panel without its
 *  keys, and says when it is ready; 5. a list preview bakes small. */
public final class FaceDiskTest {
    static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    static final Telemetry live=ThumbKeyTest.live;static final long NOW=3_000_000;
    static BufferedImage frame(PitRenderer p,int s,long at){
        p.setOverviewLayout(ThumbKeyTest.ov);p.clock12=ThumbKeyTest.c12;p.setSymmetric(s>ClusterPicker.F1);p.setPage(s>ClusterPicker.F1?ClusterPicker.page(s):0);
        BufferedImage i=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);p.draw(new Canvas(i.createGraphics()),800,480,s==ClusterPicker.F1,live,at,ThumbKeyTest.target,false,null);return i;
    }
    static int differ(BufferedImage a,BufferedImage b){int n=0;for(int y=0;y<480;y++)for(int x=0;x<800;x++)if(a.getRGB(x,y)!=b.getRGB(x,y))n++;return n;}
    /** Px the kept face changes on screen s; one that moves by itself (람다's lamps blink on the real clock) differs from itself as much. */
    static int off(int s,ThumbDisk d,BufferedImage plain,BufferedImage kept)throws Exception{int n=differ(plain,kept);for(int i=0;n>0&&i<6;i++)n=Math.min(n,differ(visit(s,i%2==0?null:d),kept));return n;}
    /** A visit by a new run of the app. */
    static BufferedImage visit(int s,ThumbDisk d)throws Exception{PitRenderer.layerDisk=d;BufferedImage i=frame(new PitRenderer(),s,NOW);if(d!=null)d.settle();return i;}
    public static void main(String[] a)throws Exception{
        UiText.configure("ko","en");EcoCluster.grade=0;DayNight.HOLD.night=false;ThumbKeyTest.car();ThumbKeyTest.fill();
        Telemetry.Sample[] ex=Example.data(VehicleProfile.PETROL_DCT).snapshot(Example.NOW);for(int i=0;i<ex.length;i++)if(ex[i]!=null&&ex[i].valid)live.tm(i,ex[i].value,true,NOW-50);
        File root=java.nio.file.Files.createTempDirectory("faces").toFile();ThumbDisk d=new ThumbDisk(root,"b1",6);
        // 1.
        int[] want={ClusterPicker.CLASSIC,ClusterPicker.F1+PitRenderer.PAGE_PERFORMANCE,ClusterPicker.F1+PitRenderer.PAGE_RECORDS,ClusterPicker.F1+PitRenderer.PAGE_SHOW,ClusterPicker.F1+PitRenderer.PAGE_RACE,ClusterPicker.TACHO,ClusterPicker.NAMP};
        java.util.List<Integer> kept=new java.util.ArrayList<Integer>();StringBuilder no=new StringBuilder();
        for(int s=0;s<ClusterPicker.COUNT;s++){if(s==ClusterPicker.CARAUDIO)continue;
            BufferedImage plain=visit(s,null);int w=d.writes;visit(s,d);boolean wrote=d.writes>w;int r=d.reads;w=d.writes;BufferedImage again=visit(s,d);
            if(wrote){check(d.reads>r&&d.writes==w,s+": the second visit bakes again");kept.add(s);}
            if(wrote){int n=off(s,d,plain,again);check(n==0,s+": the kept face is not the drawn one, "+n+" px");}
            for(int x:want)if(x==s&&!wrote)no.append(' ').append(s);
        }
        check(no.length()==0,"baked again on every visit:"+no);
        long most=0;File[] in=root.listFiles()[0].listFiles();for(File f:in)most+=f.length();System.out.println("  "+kept.size()+" screens kept "+kept+", "+most/1024+" KB in "+in.length+" files");
        // 2.
        int n=0;
        for(int k=0;k<ThumbKeyTest.sets.size();k++)for(boolean on:new boolean[]{true,false}){ThumbKeyTest.sets.get(k).to(on);
            for(int s:kept){int x=off(s,d,visit(s,null),visit(s,d));check(x==0,ThumbKeyTest.names.get(k)+" "+on+", screen "+s+": the old look's face, "+x+" px");n++;}}
        // 3.
        int s=ClusterPicker.F1+PitRenderer.PAGE_PERFORMANCE;BufferedImage plain=visit(s,null);visit(s,d);int hit=0;
        for(File g:root.listFiles())for(File f:g.listFiles())if(f.getName().startsWith("p"+PitRenderer.PAGE_PERFORMANCE+"-")){hit++;try(java.io.RandomAccessFile r=new java.io.RandomAccessFile(f,"rw")){r.setLength(r.length()*2/3);}}
        check(hit>0&&differ(plain,visit(s,d))==0,"a cut file is shown");PitRenderer.layerLook=0;visit(s,new ThumbDisk(root,"b2",6));check(root.listFiles().length==1,"another build's faces stay");
        PitRenderer.layerDisk=null;
        // 4.
        CarAudioCluster.async=true;try{PitRenderer.look(ClusterPicker.CARAUDIO,0);PitRenderer p=new PitRenderer();
            BufferedImage first=frame(p,ClusterPicker.CARAUDIO,NOW);boolean ready=p.faceReady();
            if(!ready){int px=0;for(int y=60;y<470;y+=5)for(int x=5;x<800;x+=5){int c=first.getRGB(x,y);if((c>>16&255)>0x60&&(c>>8&255)>0x60)px++;}check(px==0,"카오디오's panel without its keys, "+px);}
            for(int i=0;i<400&&!p.faceReady();i++)Thread.sleep(25);check(p.faceReady(),"never ready");frame(p,ClusterPicker.CARAUDIO,NOW+1);p.trim();
        }finally{CarAudioCluster.async=false;}
        // 5.
        Example.on(true);try{int x=ClusterKit.sheet(800,428,true).getWidth();check(x<=400,"a 76 px preview bakes "+x+" px");}finally{Example.on(false);}
        check(ClusterKit.sheet(800,428,true).getWidth()==800,"the screen itself");
        System.out.println("FaceDiskTest PASS ("+n+" looks)");
    }
}
