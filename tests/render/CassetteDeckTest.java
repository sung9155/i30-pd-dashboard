package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.awt.image.BufferedImage;

/** 카세트's six decks (owner 12-26): what was saved before them is the first deck with the same needles; the open tab steps on; every
 *  key and needle is where the deck draws it; the lid's exchange and what it asks the sound for; one boost scale with the other
 *  screens; the phone keeps the first. -Ddeck.dump=DIR writes the pictures. No sound. */
public final class CassetteDeckTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static final int K=ClusterPicker.CASSETTE,N=DeckFace.COUNT;static final String dump=System.getProperty("deck.dump");
    static long clock=700000;
    static float lift(PitRenderer r)throws Exception{return (Float)AmpFacesTest.field(CassetteCluster.class,"lift").get(r.deck());}
    static MediaState media(int mode){MediaState m=new MediaState();m.mode(mode);return m;}
    static String cues="";static int meshes;
    /** ms of a song in 50 ms frames; notes the cues and that the needles have a signal. */
    static BufferedImage roll(PitRenderer r,MediaState ms,String title,String album,Bitmap art,long pos,int time){
        BufferedImage b=null;
        for(int i=0;i*50<time;i++){clock+=50;ms.update(1,true,title,true,"Moonbird",true,pos+i*50,true,228000,false,clock);ms.album(1,album);ms.playback(1,1);ms.artwork(1,true,"/x/"+album,null,false);
            r.setArtwork(art);r.deck().spectrum=AmpFacesTest.music(clock);b=AmpFacesTest.draw(r,AmpFacesTest.car(clock),clock,ms.snapshot(clock));int k=CassetteCluster.tapeCue;CassetteCluster.tapeCue=0;if(k!=0)cues+=k;}
        return b;}
    static void write(BufferedImage b,String n)throws Exception{if(dump!=null)javax.imageio.ImageIO.write(b,"png",new java.io.File(dump,n+".png"));}
    public static void main(String[] a)throws Exception{
        com.veloster.i18n.UiText.configure("ko","ko");ClusterKit.ASSETS=new android.content.res.AssetManager();Canvas.mesh=true;
        String X="Night Coast",Y="Quiet Exits";Bitmap one=AmpFacesTest.art(System.getProperty("amp.art"),"art1.png",0xff3060a0),two=AmpFacesTest.art(System.getProperty("amp.art"),"art2.png",0xffc04020);
        // ---- saved before the decks: nothing moves
        for(int v=0;v<2;v++){PitRenderer.look(K,v);check(CassetteCluster.deck()==0&&CassetteCluster.carNeedles==(v==1)&&PitRenderer.look(K)==v,"an old value "+v+": the first deck, its needles");}
        for(int v=0;v<2*N;v++){PitRenderer.look(K,v);check(PitRenderer.look(K)==v,"kept "+v);}
        for(int v:new int[]{-1,2*N,999}){PitRenderer.look(K,v);check(PitRenderer.look(K)==0,"a bad value: as delivered");}
        // ---- places
        for(int i=1;i<N;i++){java.util.List<float[]> l=new java.util.ArrayList<float[]>();for(int j=0;j<5;j++)l.add(DeckFace.keyBox(i,5,j));
            for(int[] q:DeckFace.NEEDLES[i])l.add(new float[]{q[0],q[1],q[2],q[3]});int[] g=DeckFace.lid(i);l.add(new float[]{g[0],g[1],g[2],g[3]});
            for(int j=0;j<l.size();j++){float[] q=l.get(j);check(q[0]>=0&&q[1]>=0&&q[2]<=800&&q[3]<=428&&q[2]-q[0]>=48&&q[3]-q[1]>=44,DeckFace.NAMES[i]+" place "+j);
                for(int k=0;k<j;k++){float[] o=l.get(k);check(q[0]>=o[2]||q[2]<=o[0]||q[1]>=o[3]||q[3]<=o[1],DeckFace.NAMES[i]+": "+j+" over "+k);}}}
        // ---- the first deck as it was, whatever came between
        PitRenderer.look(K,0);PitRenderer r=AmpFacesTest.screen(K);MediaState ms=media(0x36);roll(r,ms,"해안도로의 밤",X,one,84000,1500);
        // ---- the open tab: the next deck, the needles kept; driving: two taps
        PitRenderer.look(K,1);for(int i=1;i<=N;i++){ClusterKit.driving=false;check(r.tabAgain()&&PitRenderer.look(K)==1+2*(i%N),"the tab: deck "+i%N);roll(r,ms,"해안도로의 밤",X,one,85500,100);}
        ClusterKit.driving=true;check(r.tabAgain()&&CassetteCluster.deck()==0,"driving: a first tap names it");check(r.tabAgain()&&CassetteCluster.deck()==1,"the second steps");ClusterKit.driving=false;
        // ---- every deck: day, night, pedal, its keys, its lid
        boolean night=DayNight.HOLD.night;
        for(int i=0;i<N;i++){
            DayNight.HOLD.night=false;PitRenderer.look(K,i*2);r=AmpFacesTest.screen(K);ms=media(0x36);cues="";roll(r,ms,"유리빛 도로",X,one,0,500);BufferedImage day=roll(r,ms,"해안도로의 밤",X,one,84000,2500);write(day,i+"_day");
            check(cues.isEmpty(),"the first tape and a side turned over: no sound");
            DayNight.HOLD.night=true;BufferedImage dark=roll(r,ms,"해안도로의 밤",X,one,86500,300);write(dark,i+"_night");DayNight.HOLD.night=false;
            check(i==0||NAmpTest.differ(day,dark)>9000,"night "+i);
            roll(r,ms,"해안도로의 밤",X,one,86800,300);
            float top=r.deck().motion.boostRange();check(top==(i==0?1.5f:DriveStats.boostTop(Float.NaN)),"deck "+i+": the boost scale ends at "+top);
            if(i>0){
                int[] q=DeckFace.NEEDLES[i][0];check(r.clusterTap((q[0]+q[2])/2,52+(q[1]+q[3])/2)&&PitRenderer.look(K)==i*2+1,"the needles: the car's");
                BufferedImage car=roll(r,ms,"해안도로의 밤",X,one,87100,1500);write(car,i+"_car");check(NAmpTest.differ(day,car)>500,"pedal and boost");
                check(r.clusterTap((q[0]+q[2])/2,52+(q[1]+q[3])/2),"back");
                int[] want={-1,2,1,5,5};for(int j=0;j<5;j++){float[] b=DeckFace.keyBox(i,5,j);check(r.clusterTap((b[0]+b[2])/2,52+(b[1]+b[3])/2)&&CassetteCluster.consumeKeyCmd()==want[j]&&CassetteCluster.cue!=0,"key "+j);CassetteCluster.cue=0;}
                int[] g=DeckFace.lid(i);check(!r.clusterTap((g[0]+g[2])/2,52+(g[1]+g[3])/2),"the tape: nothing");
                for(int[] f:new int[][]{{0x73,3},{0x10,0}}){MediaState o=media(f[0]);clock+=50;if(f[1]>0){o.update(3,true,"해안도로의 밤",true,"Moonbird",true,93000,true,228000,false,clock);o.playback(3,1);}
                    r.deck().spectrum=null;BufferedImage b=null;for(int k=0;k<60;k++){clock+=50;b=AmpFacesTest.draw(r,AmpFacesTest.car(clock),clock,o.snapshot(clock));}write(b,i+(f[1]>0?"_carplay":"_none"));}
                ms=media(0x36);roll(r,ms,"해안도로의 밤",X,one,0,3000);}
            // another album: out, away, in; two sounds, the lidless ones for the first deck. The switch off: neither
            cues="";boolean away=false;int frames=(i==0?560+600:960+240+1040)/50+3;
            for(int k=0;k<frames;k++){BufferedImage b=roll(r,ms,"먼 등대",Y,two,k*50,50);away|=lift(r)>.99f;if(k==5||k==12||k==18||k==28||k==36)write(b,i+"_change_"+k);}
            check(away&&lift(r)==0,"deck "+i+": out, and in again within "+frames*50+" ms, lift "+lift(r));check(cues.equals(i==0?"34":"12"),"deck "+i+" asks for "+cues);
            CassetteCluster.tapeMotion=false;cues="";roll(r,ms,"해안도로의 밤",X,one,0,3000);check(cues.isEmpty()&&lift(r)==0,"끔: at once, no sound");CassetteCluster.tapeMotion=true;
            r.trim();
        }
        // ---- the car: made on a worker; the frame before it shows no half-made one
        CarAudioCluster.async=true;PitRenderer.look(K,2);r=AmpFacesTest.screen(K);java.lang.reflect.Field face=AmpFacesTest.field(CassetteCluster.class,"face");roll(r,media(0x36),"해안도로의 밤",X,one,0,50);check(face.get(r.deck())==null,"not on the drawing thread");
        for(int i=0;i<200&&!r.deck().ready();i++)Thread.sleep(25);check(face.get(r.deck())!=null,"ready");
        DeckFace was=(DeckFace)face.get(r.deck());ClusterKit.driving=false;check(r.tabAgain(),"next");roll(r,media(0x36),"해안도로의 밤",X,one,0,50);check(face.get(r.deck())==was,"the old one stays until the next is made");
        for(int i=0;i<200&&!r.deck().ready();i++)Thread.sleep(25);check(face.get(r.deck())!=was,"then the next");PitRenderer.look(K,0);roll(r,media(0x36),"해안도로의 밤",X,one,0,50);check(face.get(r.deck())==null,"the first deck: the other's pictures let go");r.trim();CarAudioCluster.async=false;
        // ---- the phone keeps the first deck, whatever number it is told
        ClusterKit.phone=true;BufferedImage[] p=new BufferedImage[2];for(int i=0;i<2;i++){PitRenderer.look(K,i*6);clock=990000;r=AmpFacesTest.screen(K);p[i]=roll(r,media(0x36),"해안도로의 밤",X,null,84000,1000);check(!r.lookStep(1)&&CassetteCluster.deck()==0,"no step there");}
        check(NAmpTest.differ(p[0],p[1])==0,"the phone: the same picture");ClusterKit.phone=false;
        PitRenderer.look(K,0);r.setArtwork(null);DayNight.HOLD.night=night;ClusterKit.ASSETS=null;Canvas.mesh=false;
        System.out.println("CassetteDeckTest PASS");
    }
}
