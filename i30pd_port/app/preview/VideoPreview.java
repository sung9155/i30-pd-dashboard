package com.veloster.vehicle;

import com.veloster.i18n.UiText;
import java.awt.image.*;
import java.io.*;
import java.nio.file.*;

/** Moving screens as films (the older 설치 안내's docs/install/video, video_preview.sh; the page of today draws them live, kit/dash.js): the real renderers fed with a drive log at the log's own
 *  pace, one raw bgr24 frame per video frame on stdout. Blocks have no clock of their own: the socket sends one every
 *  40.75 ms (a log's whole time / its blocks), so block n is at n * BLOCK. The odometer is a made-up number, the clock
 *  stands at 12:00; what the log has not (coolant, oil, fuel, music) shows as on a car that has not sent it. */
public final class VideoPreview {
    static final double BLOCK=40.75;
    static final int FPS=30;
    /** One page: VideoPit (the dashboard) or VideoNeon, each compiled with its own android.graphics stand-in. */
    interface Page{
        void block(Telemetry m,long t);
        /** warm: a frame before the film, which only has to move the page on. */
        void frame(BufferedImage img,Telemetry m,long t,boolean warm) throws Exception;
    }
    /** Args: log, start s, seconds, classic | race | neon, ko | en, scale. */
    public static void main(String[] a) throws Exception {
        double start=Double.parseDouble(a[1]),secs=Double.parseDouble(a[2]);float k=Float.parseFloat(a[5]);
        UiText.configure(a[4],a[4]);Theme.select("n");
        Page page=(Page)Class.forName("com.veloster.vehicle."+(a[3].equals("neon")?"VideoNeon":"VideoPit")).getDeclaredConstructor(String.class).newInstance(a[3]);
        BufferedImage img=new BufferedImage(Math.round(800*k),Math.round(480*k),BufferedImage.TYPE_3BYTE_BGR);byte[] px=((DataBufferByte)img.getRaster().getDataBuffer()).getData();
        Telemetry m=new Telemetry();OutputStream out=new BufferedOutputStream(System.out,px.length);
        long t0=1_000_000;float top=0;int n=0;
        double from=Math.max(0,start-120);   // two minutes of the drive before the first frame: trails, held values and the neon scenery are under way
        try(BufferedReader in=Files.newBufferedReader(Paths.get(a[0]))){
            for(int f=(int)Math.round((from-start)*FPS),end=(int)Math.round(secs*FPS);f<end;f++){
                double now=(start+(double)f/FPS)*1000;
                for(String l;n*BLOCK<=now&&(l=in.readLine())!=null;)if(l.startsWith("RAW ")){
                    long rx=t0+Math.round(n++*BLOCK);if(rx-t0<from*1000)continue;
                    feed(m,l.substring(4).replace(" ","").trim(),rx);page.block(m,rx);}
                long t=t0+Math.round(now);m.tm(Telemetry.ODOMETER,12345,true,t);
                page.frame(img,m,t,f<0);if(f<0)continue;
                Telemetry.Sample v=m.snapshot(t)[7];if(v.valid)top=Math.max(top,v.value);
                out.write(px);
            }
        }
        out.flush();System.err.println(a[3]+" "+a[4]+": top speed "+top+" km/h");
        if(top>100)System.exit(3);   // a public film stays within the limit
    }
    /** TabsPreview.feed (that class needs the dashboard's stand-ins). */
    static void feed(Telemetry m,String hex,long now){
        byte[] b=new byte[hex.length()/2];for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(hex.substring(i*2,i*2+2),16);
        if(b.length<12)return;
        for(int k=0,i=11;k<(b[9]&255)&&i+2<=b.length;k++){int l=b[i+1]&255;if(i+2+l>b.length)break;m.hscanPd(0xc7,b[i]&255,java.util.Arrays.copyOfRange(b,i+2,i+2+l),now);i+=2+l;}
    }
}
