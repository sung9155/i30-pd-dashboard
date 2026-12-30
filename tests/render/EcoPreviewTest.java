package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.awt.image.BufferedImage;

/** 에코's road and car take seconds to build on the head unit: no draw on the car (EcoCluster.async) may build them on its own
 *  thread. 2026-12-21: the 화면 list's 에코 preview did, and the app hung for 8 s. The builder is held up here by its own lock:
 *  a draw that builds would wait for it (or have the road while it is held). */
public final class EcoPreviewTest {
    static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    static Object get(Object o,Class<?> c,String name)throws Exception{java.lang.reflect.Field f=c.getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    static BufferedImage frame(PitRenderer p,Telemetry m,long now){
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        p.draw(new Canvas(img.createGraphics()),800,480,false,m,now,0,false,null);return img;
    }
    static int[] px(Bitmap b){int w=b.getWidth(),h=b.getHeight();int[] a=new int[w*h];b.getPixels(a,0,w,0,0,w,h);return a;}
    static PitRenderer list(){PitRenderer p=new PitRenderer();p.setPicker(true,true,0);p.setSettings(SettingsLayout.SCREENS,"ko",-1,new int[]{-1,-1,-1});return p;}
    static Bitmap[] thumbs(PitRenderer p)throws Exception{return (Bitmap[])get(p,PitRenderer.class,"thumbs");}
    static Bitmap picture(int w,int h,int rgb){int[] a=new int[w*h];java.util.Arrays.fill(a,rgb);Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);b.setPixels(a,0,w,0,0,w,h);return b;}
    static void car(){EcoCluster.CAR=picture(428,480,0xff808080);EcoCluster.PAINT=picture(428,480,0xffc0c0c0);}

    public static void main(String[] a)throws Exception{
        final Telemetry m=new Telemetry();EcoCluster.coins=true;EcoCluster.hintDone=true;car();
        PitRenderer p=list();int n=1;frame(p,m,2_000_000);while(p.previewsPending()&&n<200)frame(p,m,2_000_000+n++);   // as before: built by the draw (the phone, the previews)
        int[] want=px(thumbs(p)[ClusterPicker.ECO]);

        EcoCluster.async=true;p.trim();car();
        final PitRenderer q=list();final boolean[] done=new boolean[1];final Throwable[] bad=new Throwable[1];
        Thread ui=new Thread("ui"){@Override public void run(){try{
            for(int i=0;i<60;i++)frame(q,m,2_000_000+i);
            PitRenderer eco=new PitRenderer();eco.setSymmetric(true);eco.setPage(PitRenderer.PAGE_ECO);frame(eco,m,2_000_100);   // the screen itself: a plain road until then
            done[0]=true;}catch(Throwable e){bad[0]=e;}}};
        ui.setDaemon(true);
        synchronized(EcoCluster.class){
            ui.start();ui.join(20000);
            if(bad[0]!=null)throw new AssertionError(bad[0]);
            check(done[0],"a draw waits for 에코's road: it builds it on its own thread");
            check(get(null,EcoCluster.class,"asphalt")==null,"a draw built 에코's road on its own thread");
            Bitmap[] t=thumbs(q);
            for(int s:ClusterPicker.defaultOrder())check((t[s]==null)==(s==ClusterPicker.ECO),"preview "+s+(t[s]==null?" held up by 에코's":" made without its road"));
            check(q.previewsPending(),"the list still wants 에코's preview");
        }
        long end=System.currentTimeMillis()+30000;for(n=0;q.previewsPending()&&System.currentTimeMillis()<end;n++){frame(q,m,2_000_000+n);Thread.sleep(20);}
        check(!q.previewsPending(),"에코's preview never came");
        check(java.util.Arrays.equals(want,px(thumbs(q)[ClusterPicker.ECO])),"에코's preview differs from the one the draw built");

        Object road=get(null,EcoCluster.class,"asphalt");q.restyle();   // the phone's settings (VehicleDash.applySynced)
        check(get(null,EcoCluster.class,"asphalt")==road&&EcoCluster.CAR!=null,"a settings change let 에코's road or car go");
        q.trim();check(get(null,EcoCluster.class,"asphalt")==null&&EcoCluster.CAR==null,"out of sight: 에코's pictures kept");
        kept(m);
        EcoCluster.async=false;EcoCluster.coins=false;
        System.out.println("PASS EcoPreviewTest");
    }
    static int reads;   // times the two APK images were asked for
    /** The road's frames and the car, last. */
    static int[][] built()throws Exception{EcoCluster.warm();Bitmap[] road=(Bitmap[])get(null,EcoCluster.class,"asphalt");
        int[][] o=new int[road.length+1][];for(int i=0;i<road.length;i++)o[i]=px(road[i]);o[road.length]=px((Bitmap)get(null,EcoCluster.class,"car"));return o;}
    static boolean same(int[][] a,int[][] b){return java.util.Arrays.deepEquals(a,b);}
    /** The pictures kept on the disk (the car's app): the same ones, painted again only for another paint, install or a broken file. */
    static void kept(Telemetry m)throws Exception{
        java.io.File dir=java.nio.file.Files.createTempDirectory("eco").toFile();Runnable apk=new Runnable(){public void run(){reads++;car();}};
        CarPaint.select(0);EcoCluster.drop();car();int[][] want=built();   // no folder: built, as the phone does
        EcoCluster.drop();EcoCluster.keepIn(dir,1,apk);check(same(want,built())&&reads==1,"the first start with a folder builds the same pictures");
        java.io.File road=new java.io.File(dir,"road"),car=new java.io.File(dir,"car");check(road.isFile()&&car.isFile()&&dir.list().length==2,"road and car kept, no .tmp left");
        EcoCluster.drop();check(!EcoCluster.painted(),"let go");check(same(want,built())&&reads==1&&EcoCluster.CAR==null&&EcoCluster.painted(),"the next start reads the same pictures, the APK images stay unread");
        CarPaint.select(1);int[][] other=built();int c=want.length-1;check(reads==2&&!java.util.Arrays.equals(want[c],other[c])&&java.util.Arrays.equals(want[0],other[0]),"another paint: painted again");
        CarPaint.select(0);check(same(want,built())&&reads==2,"and back (the two images are still in memory)");
        for(java.io.File f:new java.io.File[]{road,car}){   // cut short, then a changed byte
            java.io.RandomAccessFile r=new java.io.RandomAccessFile(f,"rw");long n=r.length();r.setLength(n/2);r.close();
            EcoCluster.drop();check(same(want,built())&&f.length()==n,f.getName()+" cut short: built and kept again");
            r=new java.io.RandomAccessFile(f,"rw");r.seek(n/2);int b=r.read();r.seek(n/2);r.write(b^1);r.close();
            EcoCluster.drop();check(same(want,built()),f.getName()+" with a wrong byte: built again");}
        int n=reads;EcoCluster.drop();EcoCluster.keepIn(dir,2,apk);check(same(want,built())&&reads==n+1,"another install: built again");
        EcoCluster.drop();EcoCluster.keepIn(dir,2,new Runnable(){public void run(){}});CarPaint.select(1);EcoCluster.warm();check(get(null,EcoCluster.class,"asphalt")!=null&&!EcoCluster.painted()&&EcoCluster.ready(),"no images in the APK: the road alone, not asked for again");
        EcoCluster.drop();EcoCluster.hold=true;boolean ready=EcoCluster.ready();Thread.sleep(200);check(!ready&&get(null,EcoCluster.class,"asphalt")==null,"in the boot rush: nothing built");
        EcoCluster.hold=false;check(!EcoCluster.ready(),"after it: asked for");for(int i=0;i<500&&!EcoCluster.ready();i++)Thread.sleep(20);check(EcoCluster.ready(),"and built");
        CarPaint.select(0);EcoCluster.drop();EcoCluster.keepIn(null,0,null);for(java.io.File f:dir.listFiles())f.delete();dir.delete();
    }
}
