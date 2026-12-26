package com.veloster.vehicle;

import android.graphics.Canvas;
import com.veloster.i18n.UiText;
import java.awt.image.BufferedImage;

/** 카오디오 (41): six decks with every display, day and night, with and without the knob; what a tap hits; what is kept; the panel
 *  made off the UI thread and one kept; no signal, volume not known. No sound: the capture is fed by hand, the volume is
 *  VehicleVolumeTest's. -Daudio.dump=DIR writes the pictures. */
public final class CarAudioTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static final int A=ClusterPicker.CARAUDIO,D=CarAudioFace.DECKS;static final Telemetry M=new Telemetry();
    static PitRenderer page(){PitRenderer r=new PitRenderer();r.setSymmetric(true);r.setPage(ClusterPicker.page(A));r.audio.knob=true;r.audio.volume=18;return r;}
    static BufferedImage draw(PitRenderer r,long now,MediaState.Snapshot song){return NAmpTest.draw(r,M,now,song);}
    static int differ(BufferedImage a,BufferedImage b){return NAmpTest.differ(a,b);}
    static AmpSpectrum sound(long t){
        AmpSpectrum s=new AmpSpectrum(13,true);byte[] fft=new byte[1024],wave=new byte[1024];
        for(int k=2;k<fft.length;k+=2){double x=Math.log(k/2)/Math.log(420),l=.18+.55*Math.exp(-Math.pow((x-.3)/.16,2))+.4*Math.exp(-Math.pow((x-.62)/.1,2))+.24*Math.exp(-Math.pow((x-.88)/.07,2))+.06*Math.sin(x*70);fft[k]=(byte)Math.max(1,Math.min(127,Math.exp(l*4.85)));}
        for(int k=0;k<wave.length;k++)wave[k]=(byte)(128+40*Math.sin(k/9.0)+24*Math.sin(k/2.3));
        s.accept(fft,wave,44100,t);return s;
    }
    static MediaState.Snapshot song(long t,String title,boolean plays){MediaState ms=new MediaState();ms.mode(0x36);ms.update(1,true,title,true,"Moonbird",true,85000,true,228000,false,t-500);ms.playback(1,plays?1:0);return ms.snapshot(t);}
    public static void main(String[] args)throws Exception{
        String dump=System.getProperty("audio.dump");UiText.configure("ko","ko");
        check(A==41&&ClusterPicker.NAMES[A].equals("카오디오")&&!ClusterPicker.own(A)&&"audio_look".equals(PitRenderer.lookKey(A))&&CarOutlet.synced("audio_look"),"41, kept, on the phone too");
        // ---- kept as one number
        PitRenderer.look(A,0);check(PitRenderer.look(A)==0&&CarAudioCluster.deck==CarAudioFace.SILVER&&CarAudioCluster.mode[CarAudioFace.WALNUT]==CarAudioFace.NEEDLE&&CarAudioCluster.mode[CarAudioFace.AMBER]==CarAudioFace.BARS,"as delivered: 은빛 2단, bars, the walnut deck's needles");
        for(int bad:new int[]{-1,6,7,1<<21,Integer.MAX_VALUE}){PitRenderer.look(A,bad);check(PitRenderer.look(A)==0,"out of range "+bad);}
        int all=5|(1|4)<<3|2<<6|4<<9|1<<12|6<<15|1<<18;PitRenderer.look(A,all);check(PitRenderer.look(A)==all,"every deck's display and light kept: "+PitRenderer.look(A));
        PitRenderer.look(A,0);
        // ---- every arrangement: inside the screen, a finger's size, nothing over another; each key answers in its middle
        int n=0;for(int d=0;d<D;d++)for(int x=0;x<2;x++){CarAudioFace f=new CarAudioFace(1,d,0,false,false,x==0,false);boolean[] in=new boolean[8];
            for(int[] k:f.keys){in[k[4]]=true;check(k[0]>=4&&k[2]<=796&&k[1]>=4&&k[3]<=424&&k[2]-k[0]>=56&&k[3]-k[1]>=44,"key "+k[4]+" of deck "+d);
                for(int[] o:f.keys)check(o==k||k[0]>=o[2]||o[0]>=k[2]||k[1]>=o[3]||o[1]>=k[3],"keys "+k[4]+" and "+o[4]+" of deck "+d);
                if(f.dial!=null){float cx=Math.max(k[0],Math.min(k[2],f.dial[0])),cy=Math.max(k[1],Math.min(k[3],f.dial[1]));check(Math.hypot(cx-f.dial[0],cy-f.dial[1])>f.dial[2]+10,"the knob's touch is clear of key "+k[4]+" of deck "+d);}}
            for(int k=0;k<8;k++){float[] b=f.box(k);boolean vol=k>=CarAudioFace.DOWN;check((b!=null)==(!vol||x==0&&d==CarAudioFace.BLUE),"key "+k+" of deck "+d);if(b!=null){n++;check(f.hit((b[0]+b[2])/2,(b[1]+b[3])/2)==k,"key "+k+" of deck "+d+" answers");}}
            check((f.dial!=null)==(x==0&&d!=CarAudioFace.BLUE),"a knob, or 파란 창's − +: deck "+d);check(f.hit(400,150)<0||d==9,"the window is no key");}
        // ---- drawn: with sound, displays, day and night
        long t=5_000_000;PitRenderer r=page();
        for(int d=0;d<D;d++){BufferedImage was=null;
            for(int m=0;m<3;m++)for(int night=0;night<2;night++){CarAudioCluster.deck=d;CarAudioCluster.mode[d]=m;DayNight.HOLD.night=night==1;
                r.audio.playing=false;draw(r,t,song(t,"해안도로의 밤",true));check(r.audio.session()==13,"playing over Bluetooth");
                r.audio.spectrum=sound(t);BufferedImage i=null;for(int k=0;k<20;k++)i=draw(r,t+k*14,song(t,"해안도로의 밤",true));
                check(r.audio.barsOn&&!r.audio.quiet,"the bars run");check(was==null||differ(was,i)>3000,"deck "+d+" display "+m+" night "+night+" looks its own");was=i;
                if(dump!=null)NAmpTest.write(i,dump,"d"+d+"_m"+m+(night==1?"_night":"_day")+".png");t+=1000;}
            DayNight.HOLD.night=false;}
        PitRenderer.look(A,0);
        // ---- one panel, made once; the theme's light and the language make another
        int b0=r.audio.bakes;draw(r,t,song(t,"가",true));int b1=r.audio.bakes;check(b1<=b0+1,"one panel a change");for(int k=0;k<5;k++)draw(r,t+k,song(t,"가",true));check(r.audio.bakes==b1,"nothing made again while it stands");
        String theme=Theme.current().id;Theme.select("red");draw(r,t+9,song(t,"가",true));check(r.audio.bakes==b1,"the deck's own light: another theme changes nothing");
        CarAudioCluster.theme[0]=true;draw(r,t+10,song(t,"가",true));check(r.audio.bakes==b1+1,"the theme's light");Theme.select(theme);draw(r,t+11,song(t,"가",true));check(r.audio.bakes==b1+2,"follows the theme");CarAudioCluster.theme[0]=false;
        // ---- taps
        long at=t+20;ClusterKit.driving=false;
        for(int d=0;d<D;d++){CarAudioCluster.deck=d;draw(r,at,song(at,"가",true));CarAudioFace f=new CarAudioFace(1,d,0,false,false,true,false);
            for(int k=0;k<3;k++){float[] q=f.box(k);check(r.clusterTap((q[0]+q[2])/2,52+(q[1]+q[3])/2)&&CarAudioCluster.consume()==k-1&&CarAudioCluster.consume()==CarAudioCluster.NONE,"deck "+d+": track key "+k);}
            int look=PitRenderer.look(A);float[] q=f.box(CarAudioFace.DISP);check(r.clusterTap(q[0]+9,60+q[1])&&PitRenderer.look(A)!=look,"표시");q=f.box(CarAudioFace.LIGHT);check(r.clusterTap(q[0]+9,60+q[1])&&CarAudioCluster.theme[d],"조명");
            q=f.box(CarAudioFace.DECK);check(r.clusterTap(q[0]+9,60+q[1])&&CarAudioCluster.deck==(d+1)%D,"데크");check(CarAudioCluster.consume()==CarAudioCluster.NONE&&CarAudioCluster.consumeVolume()==0,"those send nothing");}
        CarAudioCluster.deck=CarAudioFace.BLUE;draw(r,at,song(at,"가",true));CarAudioFace bf=new CarAudioFace(1,3,0,false,false,true,false);float[] up=bf.box(CarAudioFace.UP),dn=bf.box(CarAudioFace.DOWN);
        check(r.clusterTap(up[0]+20,up[1]+80)&&CarAudioCluster.consumeVolume()==1&&r.clusterTap(dn[0]+20,dn[1]+80)&&CarAudioCluster.consumeVolume()==-1&&CarAudioCluster.consumeVolume()==0,"파란 창's + and −: one step each");
        check(!r.clusterTap(400,220),"the window: nothing");
        PitRenderer.look(A,0);draw(r,at+60,song(at,"가",true));ClusterKit.driving=true;float[] dk=new CarAudioFace(1,0,0,false,false,true,false).box(CarAudioFace.DECK);r.clusterTap(dk[0]+9,60+dk[1]);check(CarAudioCluster.deck==0,"driving: the first tap only names it");r.clusterTap(dk[0]+9,60+dk[1]);check(CarAudioCluster.deck==1,"the second steps");ClusterKit.driving=false;
        // ---- no signal, volume not known, no knob, no track
        for(int d=0;d<D;d++){CarAudioCluster.deck=d;long u=at+5000+d*3000;r.audio.volume=18;r.audio.spectrum=null;BufferedImage known=draw(r,u,song(u,"해안도로의 밤",true));check(r.audio.quiet&&!r.audio.barsOn&&r.audio.volText.equals("VOL 18"),"playing with nothing to measure: 신호 없음");
            r.audio.volume=-1;BufferedImage un=draw(r,u,song(u,"해안도로의 밤",true));check(r.audio.volText.equals("VOL —")&&differ(known,un)>40,"deck "+d+": the volume is not known");
            r.audio.spectrum=sound(u);for(int k=0;k<20;k++)un=draw(r,u+k*14,song(u,"해안도로의 밤",true));if(dump!=null)NAmpTest.write(un,dump,"volume_unknown_d"+d+".png");
            r.audio.knob=false;check(r.audio.dial()==null,"no service: no knob to turn");for(int k=0;k<2;k++)un=draw(r,u+300,song(u,"해안도로의 밤",true));check(r.audio.dial()==null&&differ(known,un)>5000,"deck "+d+" without a knob");if(dump!=null)NAmpTest.write(un,dump,"no_knob_d"+d+".png");
            draw(r,u+400,null);check(!r.audio.quiet&&r.audio.title.equals("재생 중인 곡 없음")&&r.audio.session()==0,"no track");r.audio.knob=true;}
        // ---- Korean and English fit
        UiText.configure("en","en");PitRenderer.look(A,0);r.audio.volume=45;BufferedImage en=null;for(int d=0;d<D;d++){CarAudioCluster.deck=d;at+=40000;r.audio.spectrum=sound(at);for(int k=0;k<20;k++)en=draw(r,at+k*14,song(at,"Coastline Drive (Extended Night Mix)",true));if(dump!=null)NAmpTest.write(en,dump,"en_d"+d+".png");}
        UiText.configure("ko","ko");
        // ---- the car: the panel comes off this thread; the old one stands until then; leaving lets it go, and one made meanwhile too
        CarAudioCluster.async=true;try{
            PitRenderer.look(A,0);PitRenderer c=page();at+=50000;draw(c,at,null);check(c.audio.bakes==1&&c.audio.moving(),"asked for, not waited for");settle(c);BufferedImage one=draw(c,at+1,null);
            CarAudioCluster.deck=CarAudioFace.TWIN;draw(c,at+2,null);settle(c);BufferedImage two=draw(c,at+3,null);check(differ(one,two)>50000,"the next deck");
            check(c.audio.release()&&!c.audio.release(),"off the screen: let go, once");draw(c,at+4,null);c.trim();Thread.sleep(400);check(!c.audio.release(),"one made for a screen already left is dropped");
        }finally{CarAudioCluster.async=false;}
        // ---- the phone: no knob, no "no signal"
        ClusterKit.phone=true;try{PitRenderer.look(A,0);PitRenderer p=page();p.audio.knob=false;p.audio.volume=-1;for(int d=0;d<D;d++){CarAudioCluster.deck=d;draw(p,at,song(at,"가",true));check(p.audio.dial()==null&&!p.audio.quiet,"phone deck "+d);}
            check(p.lookStep(1)&&CarAudioCluster.deck==0&&p.lookControl(400,300),"beside the picture: the next deck");check(PitRenderer.audioKey()==PitRenderer.MISS,"no key");phone(p,at);needles(at);}finally{PitRenderer.room(0,0);ClusterKit.phone=false;}
        PitRenderer.look(A,0);
        System.out.println("CarAudioTest PASS "+n+" keys");
    }
    /** The phone's needles stand where their numbers say (12-26: 28 % low, pulled to 0 and back each frame): low, middle and top, rpm with
     *  the throttle or the boost, two windows or the narrow one's single needle, at 13 to 120 frames a second. */
    static void needles(long at){
        CarAudioCluster.deck=CarAudioFace.WALNUT;CarAudioCluster.mode[CarAudioFace.WALNUT]=CarAudioFace.NEEDLE;
        for(int[] w:new int[][]{{536,858},{880,428},{536,715}})for(boolean turbo:new boolean[]{false,true})for(int hz:new int[]{13,60,90,120}){
            PitRenderer.room(w[0]-800,w[1]-428);PitRenderer p=page();p.audio.knob=false;p.audio.volume=-1;Telemetry m=new Telemetry();long t=at+=60000;
            for(float f:new float[]{.1f,.5f,1,.5f,.1f}){
                for(long end=t+1500;t<end;t+=1000/hz){m.tm(0,f*8000,true,t);m.tm(9,f*100,true,t);if(turbo)m.tm(Telemetry.BOOST,f*2,true,t);NAmpTest.draw(p,m,t,song(t,"가",true));}
                CarAudioCluster u=p.audio;float r=u.v(0)/u.prof.maxRpm,s=turbo?u.v(Telemetry.BOOST)/u.boostTop():u.v(9)/100;
                check(r>f*.9f&&s>f*.9f&&Math.abs(u.rms.value()-r)<.005f&&Math.abs(u.peak.value()-s)<.005f,w[0]+"x"+w[1]+(turbo?" boost ":" throttle ")+hz+" Hz at "+f+": rpm "+r+" needle "+u.rms.value()+", second "+s+" needle "+u.peak.value());}
        }}
    /** The phone's own panels (CarAudioPhone), standing and lying, from a long phone to a 4:3 tablet: every key inside, a finger's size,
     *  over no window, no dial and no other key, and it answers where it is drawn; no volume; the window tall enough for its scope. */
    static void phone(PitRenderer p,long at){
        for(int[] w:new int[][]{{536,715},{536,785},{536,858},{536,890},{536,1130},{536,1250},{800,428},{880,428},{980,428},{1060,428},{800,560}})for(int d=0;d<D;d++)for(int m=0;m<3;m++){
            PitRenderer.room(w[0]-800,w[1]-428);CarAudioCluster.deck=d;CarAudioCluster.mode[d]=m;draw(p,at,song(at,"가",true));
            CarAudioFace f=p.audio.shown();String s=w[0]+"x"+w[1]+" deck "+d+" display "+m;check(f instanceof CarAudioPhone&&f.fits(p.audio)&&f.dial==null,s+": the phone's own, no knob");
            CarAudioPhone q=(CarAudioPhone)f;check(q.G[3]-q.G[1]>=90&&q.S[3]-q.S[1]>=(w[1]>w[0]?210:130)&&q.T[3]-q.T[1]>=88,s+": windows "+java.util.Arrays.toString(q.G)+java.util.Arrays.toString(q.T));
            if(m==CarAudioFace.NEEDLE)for(int i=0;i<q.needles();i++){float[] g=q.meter(i);float[] arc=q.arc(g);check((arc[3]-33)*2*arc[0]/8*Math.PI/180>=17.5&&g[3]>=90&&g[0]>=q.G[0]-1&&g[0]+g[2]<=q.G[2]+1&&g[1]+g[3]<=q.G[3]+1,s+": needle "+i+" "+java.util.Arrays.toString(g));}
            for(int k=0;k<8;k++){float[] b=f.box(k);check((b!=null)==(k<CarAudioFace.DOWN),s+": key "+k);if(b==null)continue;
                check(b[0]>=4&&b[1]>=4&&b[2]<=w[0]-4&&b[3]<=w[1]-4&&b[2]-b[0]>=56&&b[3]-b[1]>=44,s+": key "+k+" "+java.util.Arrays.toString(b));
                for(int[] g:new int[][]{q.T,q.S})check(b[2]<=g[0]||b[0]>=g[2]||b[3]<=g[1]||b[1]>=g[3],s+": key "+k+" over a window");
                for(int j=0;j<k;j++){float[] o=f.box(j);check(b[2]<=o[0]||b[0]>=o[2]||b[3]<=o[1]||b[1]>=o[3],s+": keys "+j+" and "+k);}
                float x=(b[0]+b[2])/2,y=52+(b[1]+b[3])/2;check(p.lookControl(x,y),s);int look=PitRenderer.look(A);boolean hit=p.clusterTap(x,y);int c=PitRenderer.audioKey();
                check(hit&&(k<=CarAudioFace.NEXT?c==k-1&&PitRenderer.look(A)==look:c==PitRenderer.MISS&&PitRenderer.look(A)!=look),s+": key "+k+" answers");PitRenderer.look(A,look);}
        }}
    static void settle(PitRenderer c)throws Exception{for(int i=0;i<200&&!c.audio.ready();i++)Thread.sleep(20);check(c.audio.ready(),"made in time");}
}
