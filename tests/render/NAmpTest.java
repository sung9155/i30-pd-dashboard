package com.veloster.vehicle;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;

/** N앰프 (39, from upstream e06f4977): draws with and without music, a spectrum fed by hand (no sound: the Visualizer
 *  is not run here), the PD's values on the sliders (ECU oil, computed power and torque); the transport keys give
 *  VehicleDash a command; trim() lets go of the face and the queue. -Damp.dump=DIR writes the pictures. */
public final class NAmpTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] args)throws Exception{
        final int A=ClusterPicker.NAMP;
        check(A==39&&ClusterPicker.has(A)&&!ClusterPicker.own(A)&&ClusterPicker.NAMES[A].equals("N앰프"),"N앰프: 39, a dashboard");
        PitRenderer r=new PitRenderer();r.setSymmetric(true);r.setPage(ClusterPicker.page(A));
        check(r.ampShown(),"shown on its page");
        Telemetry m=new Telemetry();long t=5_000;
        float[][] v={{0,4200},{7,96},{9,62},{10,4},{Telemetry.BOOST,.8f},{Telemetry.OIL_ECU,104},{2,91},{Telemetry.INTAKE,33},
            {Telemetry.TPMS_FL,34},{Telemetry.TPMS_FR,34},{Telemetry.TPMS_RL,33},{Telemetry.TPMS_RR,33},{Telemetry.TCS,0},{Telemetry.ESC,0},{Telemetry.ABS,0}};
        for(float[] x:v)m.tm((int)x[0],x[1],true,t);
        BufferedImage empty=draw(r,m,t,null);
        // Bluetooth plays by its position whatever the stock flag says: two reports at one place are a pause at once.
        MediaState bt=new MediaState();bt.mode(0x36);bt.playback(1,0);long b=t-3000;
        for(long at=0;at<=2000;at+=1000)bt.update(1,at==0,"긴 터널",at==0,"Moonbird",true,60000+at,true,61000,false,b+at);   // the length is the track before's
        draw(r,m,b+2000,bt.snapshot(b+2000));check(r.amp.session()==13,"climbing under a stale pause flag: playing");
        bt.update(1,false,null,false,null,true,62000,true,61000,false,b+3000);
        draw(r,m,b+3000,bt.snapshot(b+3000));check(r.amp.session()==0,"standing: paused at once");
        MediaState ms=new MediaState();ms.mode(0x36);ms.update(1,true,"해안도로의 밤",true,"Moonbird",true,64000,true,200000,false,t-500);ms.playback(1,1);
        MediaState.Snapshot song=ms.snapshot(t);
        check("Bluetooth".equals(song.source),"a Bluetooth track");
        draw(r,m,t,song);
        check(r.amp.session()==13,"playing over Bluetooth: its session ("+r.amp.session()+")");
        AmpSpectrum s=new AmpSpectrum(13);byte[] fft=new byte[1024],wave=new byte[1024];
        for(int k=2;k<fft.length;k+=2){int bin=k/2;fft[k]=(byte)Math.max(0,Math.min(127,120-bin/3));fft[k+1]=(byte)(bin%7*9);}
        for(int k=0;k<wave.length;k++)wave[k]=(byte)(128+90*Math.sin(k/9.0));
        s.accept(fft,wave,44100,t);r.amp.spectrum=s;
        BufferedImage full=draw(r,m,t+40,song);
        check(r.amp.rate==44100,"the spectrum reaches the face");
        check(differ(empty,full)>5000,"music, spectrum and the queue show");
        check(r.clusterTap(205,228)&&NAmpCluster.consume()==1,"the next key: a next-track command");
        check(r.clusterTap(40,228)&&NAmpCluster.consume()==-1&&NAmpCluster.consume()==NAmpCluster.NONE,"previous, then nothing left");
        check(r.clusterTap(400,165),"EQ key");BufferedImage spectrum=draw(r,m,t+80,song);
        check(r.clusterTap(400,165),"EQ again");
        check(r.clusterTap(690,445)&&r.clusterTap(690,445),"the TPMS key, then its temperatures");draw(r,m,t+120,song);
        String dump=System.getProperty("amp.dump");
        if(dump!=null){write(empty,dump,"namp_empty.png");write(full,dump,"namp_playing.png");write(spectrum,dump,"namp_spectrum.png");}
        // a 300-track iPod queue: 11 rows a time, dragged by finger or bar; a tap on its title shows the tracks played here
        String[] q=new String[300];long[] ids=new long[300];for(int i=0;i<300;i++){ids[i]=i;q[i]=i==150?"해안도로의 밤":i==152?null:"곡 "+(i+1);}
        check(!r.amp.scroll(600,200,150,-50),"a short list does not scroll");
        r.amp.setQueue(new AmpQueue(ids,q,"해안도로의 밤"));BufferedImage list=draw(r,m,t+130,song);
        check(r.amp.scroll(600,200,134,-66),"a long one follows the finger");BufferedImage moved=draw(r,m,t+140,song);
        check(differ(list,moved)>1000,"three rows on");
        check(r.amp.scroll(785,200,390,0),"the bar: its end");draw(r,m,t+150,song);
        check(!r.amp.scroll(300,200,390,0),"not from the player");
        r.amp.setQueue(new AmpQueue(null,new String[]{"가","나","다"},"해안도로의 밤"));BufferedImage usb=draw(r,m,t+160,song);
        check(r.clusterTap(640,70),"the title: 최근 재생");BufferedImage recent=draw(r,m,t+170,song);check(differ(usb,recent)>300,"the other list");
        if(dump!=null){write(list,dump,"namp_ipod.png");write(usb,dump,"namp_usb.png");write(recent,dump,"namp_recent.png");}
        r.trim();check(r.amp.spectrum==null&&!r.amp.scroll(600,200,150,-50),"trim drops the spectrum and the queue");
        check(r.clusterTap(105,310),"PEAK");BufferedImage peaks=draw(r,m,t+200,song);r.trim();
        check(differ(peaks,draw(r,m,t+200,song))==0,"the peaks and the tracks played outlive a trim (home and back)");
        keptWords();
        System.out.println("NAmpTest PASS");
    }
    static BufferedImage draw(PitRenderer r,Telemetry m,long now,MediaState.Snapshot song){
        BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        r.draw(new Canvas(img.createGraphics()),800,480,false,m,now,0,false,song);
        return img;
    }
    static int differ(BufferedImage a,BufferedImage b){int n=0;for(int y=0;y<480;y++)for(int x=0;x<800;x++)if(a.getRGB(x,y)!=b.getRGB(x,y))n++;return n;}
    static void write(BufferedImage i,String dir,String name)throws java.io.IOException{javax.imageio.ImageIO.write(i,"png",new java.io.File(dir,name));}
    /** The labels and units stand in the kept still part: another language or torque unit makes it again. */
    private static void keptWords(){
        final java.util.Set<String> said=new java.util.HashSet<String>();Canvas.textHook=(t,b)->said.add(t);
        boolean was=PitRenderer.stillOn;int look=NAmpCluster.style,unit=Telemetry.torqueUnit;String lang=com.veloster.i18n.UiText.language();PitRenderer.stillOn=true;
        try{PitRenderer p=new PitRenderer();p.setSymmetric(true);p.setPage(ClusterPicker.page(ClusterPicker.NAMP));NAmpCluster.style=2;Telemetry m=new Telemetry();long now=9_000_000;
            for(String l:new String[]{"ko","en"})for(int u=0;u<2;u++){com.veloster.i18n.UiText.configure(l,l);Telemetry.setTorqueUnit(u);said.clear();now+=100;
                p.draw(new Canvas(new java.awt.image.BufferedImage(800,480,1).createGraphics()),800,480,false,m,now,0,false,null);
                if(!said.contains(Telemetry.TORQUE_UNITS[u]))throw new AssertionError("N앰프: the torque unit stays the old one ("+l+" "+Telemetry.TORQUE_UNITS[u]+")");}
        }finally{Canvas.textHook=null;PitRenderer.stillOn=was;NAmpCluster.style=look;Telemetry.setTorqueUnit(unit);com.veloster.i18n.UiText.configure(lang,lang);}
    }
}
