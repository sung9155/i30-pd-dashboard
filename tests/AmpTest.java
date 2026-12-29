package com.veloster.vehicle;

import java.util.Arrays;
import java.util.HashMap;

/** N앰프 (from upstream e06f4977): the iPod play order and the spectrum bands. */
public final class AmpTest {
    public static final class Node {
        final int id;
        final Node[] items;
        final long key;
        final String title;
        public Node(int id,Node... items){this.id=id;this.items=items;key=0;title=null;}
        Node(long key,String title){this.key=key;this.title=title;id=title==null?0:1;items=null;}
        public Node getItemGroup(){return this;}
        public int getItemCnt(){return items.length;}
        public Node getObjItem(int i){return items[i];}
        public int getItemId(){return id;}
        public Node[] getItemGroupArray(){return items;}
        public long[] getItemLongArray(){return new long[]{key};}
        public String[] getItemStringArray(){return new String[]{title};}
    }
    public static Node row(long id,String name){
        return new Node(9,new Node(0L,name),new Node(id,null));
    }
    public static void main(String[] args)throws Exception{
        HashMap<Long,String> names=new HashMap<Long,String>();
        AmpQueue.collect(new Node(8,new Node(3,row(1," A "),row(2,"B"),row(3,"C"))),names);
        long[] order={3,1,2};
        String[] tracks=new String[order.length];
        assert AmpQueue.append(order,tracks,0,3,names)==3;
        assert Arrays.equals(tracks,new String[]{"C","A","B"});
        assert new AmpQueue(order,tracks,"A").current==1;
        assert new AmpQueue(order,tracks,"D").current==-1;
        assert new AmpQueue(null,new String[]{"A","B","A"},"A").current==-1;
        assert new AmpQueue(null,new String[]{"A",null},"A").current==-1;
        assert AmpSpectrum.session("USB")==11&&AmpSpectrum.session("iPod")==15;
        assert AmpSpectrum.session("Bluetooth")==13&&AmpSpectrum.session("Radio")==0;
        AmpSpectrum s=new AmpSpectrum(13);
        float[] levels=new float[32],caps=new float[32],wave=new float[76];
        byte[] fft=new byte[1024],pcm=new byte[1024];
        Arrays.fill(pcm,(byte)128);
        pcm[0]=(byte)255;
        fft[0]=fft[1]=127;
        s.accept(fft,pcm,44100,100);
        assert s.copy(levels,caps,wave,100)==44100&&wave[0]>.99f&&wave[1]==0;
        for(float v:levels)assert v==0;
        fft[2]=-96;fft[3]=96;
        s.accept(fft,null,44100,150);
        assert s.copy(levels,caps,wave,150)==44100&&levels[0]>.95f&&levels[1]==0&&wave[0]==0;
        fft[2]=fft[3]=0;
        s.accept(fft,null,44100,250);
        assert s.copy(levels,caps,wave,250)==44100&&caps[0]>levels[0]&&levels[0]==0;   // 100 ms: down
        assert s.copy(levels,caps,wave,551)==0;
        s.accept(new byte[128],null,96000,600);
        assert s.copy(levels,caps,wave,600)==96000&&caps[0]==0;
        s.accept(null,null,0,650);
        assert s.copy(levels,caps,wave,650)==0;
        deck();fall();
        System.out.println("PASS AmpTest: iPod play order, spectrum bands and peaks, 카세트's peak hold");
    }
    static void close(float a,float b){assert Math.abs(a-b)<.0001f:a+" != "+b;}
    /** 카세트's needles: how long a peak stays. */
    static void deck(){
        AmpSpectrum s=new AmpSpectrum(13,true);
        float[] levels=new float[32],caps=new float[32],db=new float[2];
        byte[] fft=new byte[1024],loud=new byte[1024],quiet=new byte[1024];
        Arrays.fill(loud,(byte)(128+64));Arrays.fill(quiet,(byte)(128+16));
        s.accept(fft,loud,44100,1000);
        assert s.copyDeck(levels,caps,db,1000)!=null;close(db[0],-6.0206f);close(db[1],-6.0206f);
        s.accept(fft,quiet,44100,1050);
        assert s.copyDeck(levels,caps,db,1099)!=null;close(db[0],-18.0618f);close(db[1],-6.0206f);   // held 0.1 s
        assert s.copyDeck(levels,caps,db,1100)!=null;close(db[1],-18.0618f);   // then the value now, before the next capture
        s.accept(fft,loud,44100,1120);s.copyDeck(levels,caps,db,1120);close(db[1],-6.0206f);
        s.accept(fft,null,44100,1130);s.copyDeck(levels,caps,db,1130);assert Float.isNaN(db[0])&&Float.isNaN(db[1]);
        assert s.copyDeck(levels,caps,db,1431)==null;
    }
    /** 카세트 · 카오디오: up at once, a full bar down in 96 ms, its cap 100 ms later in 180 (from upstream 11dfd9ee); N앰프 the same (310a875b), its fall slider twice or half as fast, the decks' never. */
    static void fall(){
        for(int step:new int[]{12,25,50})for(boolean played:new boolean[]{false,true}){
          for(float k:new float[]{1,.5f,2}){
            AmpSpectrum d=new AmpSpectrum(13,played),n=new AmpSpectrum(13);d.fall=n.fall=k;
            float[] v=new float[32],c=new float[32],x=new float[76];byte[] fft=new byte[1024];
            d.accept(fft,null,44100,0);d.copy(v,c,x,0);assert v[0]==0;
            fft[2]=fft[3]=127;d.accept(fft,null,44100,step);n.accept(fft,null,44100,step);d.copy(v,c,x,step);assert v[0]==1&&c[0]==1:"the first read shows it";
            fft[2]=fft[3]=0;
            for(int t=step;t<=700;t+=step){
                d.accept(fft,null,44100,step+t);d.copy(v,c,x,step+t);close(v[0],Math.max(0,1-t/96f));close(c[0],t<=100?1:Math.max(v[0],1-(t-100)/180f));
                n.accept(fft,null,44100,step+t);n.copy(v,c,x,step+t);close(v[0],Math.max(0,1-t*k/96f));close(c[0],t<=100?1:Math.max(v[0],1-(t-100)*k/180f));}
          }
        }
    }
    static final class AmpCaptureMs{static final int DECK=25;}
}
