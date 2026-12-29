package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.awt.image.BufferedImage;

/** N앰프's six looks and their pictures, 카세트's needles and tape change (owner 12-23): what a tap hits (the keys, the
 *  picture, the list and the halves never overlap), what is kept, "—" and unlit bars without a signal, the picture and its
 *  worker let go. -Damp.dump=DIR writes the pictures; it also prints each scene's time on this PC. No sound. */
public final class AmpFacesTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static final int A=ClusterPicker.NAMP,K=ClusterPicker.CASSETTE;
    static final String[] SONGS={"빈 정류장","유리빛 도로","해안도로의 밤","새벽 두 시의 창문","Low Light","마지막 신호등","Gravel Choir","여름 테이프","먼 등대","Paper Moon Exit","오래된 지도"};
    static final float[][] CAR={{0,3580},{7,86},{9,58},{10,0},{Telemetry.BOOST,.86f},{Telemetry.POWER,146},{Telemetry.TORQUE,286},{Telemetry.OIL_ECU,96},{2,89},{Telemetry.INTAKE,29},
        {Telemetry.TPMS_FL,34},{Telemetry.TPMS_FR,34},{Telemetry.TPMS_RL,33},{Telemetry.TPMS_RR,33},{Telemetry.TCS,0},{Telemetry.ESC,0},{Telemetry.ABS,0}};
    static String dump=System.getProperty("amp.dump");
    public static void main(String[] args)throws Exception{
        com.veloster.i18n.UiText.configure("ko","ko");
        looks();taps(false);taps(true);volume();faces();film();scales();reverse();cassette();sides();
        for(int i=0;i<2;i++)PitRenderer.look(i==0?A:K,0);
        System.out.println("AmpFacesTest PASS");
    }

    static void looks(){
        check("namp_look".equals(PitRenderer.lookKey(A))&&CarOutlet.synced("namp_look"),"N앰프's look and pictures kept, and on the phone");
        check("cassette_needles".equals(PitRenderer.lookKey(K))&&!CarOutlet.synced("cassette_needles"),"카세트's needles kept, the car's own");
        PitRenderer.look(A,0);check(NAmpCluster.style==0&&java.util.Arrays.equals(NAmpCluster.film,AmpFaces.FIRST),"at first: the face as before, each look's own picture");
        NAmpCluster.style=5;NAmpCluster.film[5]=2;NAmpCluster.film[1]=0;int v=PitRenderer.look(A);
        PitRenderer.look(A,0);PitRenderer.look(A,v);
        check(NAmpCluster.style==5&&NAmpCluster.film[5]==2&&NAmpCluster.film[1]==0&&NAmpCluster.film[2]==AmpFaces.BARS,"look and pictures come back");
        for(int bad:new int[]{-1,7,6})  {PitRenderer.look(A,bad);check(PitRenderer.look(A)==0,"a bad value: as delivered");}
        PitRenderer.look(A,3|15<<11);check(NAmpCluster.style==3&&NAmpCluster.film[3]==1,"a bad picture: that look's first");PitRenderer.look(A,0);
    }

    static PitRenderer screen(int s){PitRenderer r=new PitRenderer();r.setSymmetric(true);r.setPage(ClusterPicker.page(s));return r;}
    static Telemetry car(long t){Telemetry m=new Telemetry();for(float[] x:CAR)m.tm((int)x[0],x[1],true,t);return m;}
    static MediaState.Snapshot song(String source,long t){
        MediaState ms=new MediaState();boolean cp="CarPlay".equals(source);ms.mode(cp?0x73:0x36);int k=cp?3:1;
        ms.update(k,true,"해안도로의 밤",true,"Moonbird",true,93000,true,228000,false,t-100);ms.album(k,"Night Coast");ms.playback(k,1);return ms.snapshot(t);}
    static AmpSpectrum music(long t){
        AmpSpectrum s=new AmpSpectrum(13);byte[] f=new byte[1024],w=new byte[1024];
        for(int i=1;i<430;i++)f[2*i]=(byte)(1+(int)(Math.pow(.5+.5*Math.sin(Math.log(i)*3.65+.6),2)*45));
        for(int k=0;k<1024;k++)w[k]=(byte)(128+32*Math.cos(k*.037)+17*Math.sin(k*.18));
        s.accept(f,w,44100,t);return s;}

    /** vol: with the car's volume on the face. */
    static void taps(boolean vol){
        long t=5000;Telemetry m=car(t);m.tm(7,0,true,t);PitRenderer r=screen(A);r.amp.knob=vol;r.amp.volume=18;PitRenderer.look(A,0);MediaState.Snapshot song=song("Bluetooth",t);draw(r,m,t,song);
        check(r.clusterTap(400,68)&&NAmpCluster.style==1&&r.clusterTap(700,440)&&NAmpCluster.style==2,"the title bar's right half, then a face's right half: the next look");
        check(r.clusterTap(60,340)&&r.clusterTap(60,440)&&NAmpCluster.style==0&&r.clusterTap(100,68)&&NAmpCluster.style==5,"the left halves: back, round");
        ClusterKit.driving=true;check(r.clusterTap(780,300)&&NAmpCluster.style==5&&r.clusterTap(780,300)&&NAmpCluster.style==0,"driving: the first tap names it, the second steps");ClusterKit.driving=false;
        // every pixel pair of each face is one thing only, and that thing does just its own
        for(int s=1;s<6;s++){
            PitRenderer.look(A,s);draw(r,m,t,song);int[] n=new int[5];
            for(int y=54;y<480;y+=6)for(int x=2;x<800;x+=6){
                PitRenderer.look(A,s);int k=r.amp.faces.hit(x,y);boolean eq=r.amp.eq,pl=r.amp.playlist;NAmpCluster.consume();float[] b=r.amp.volBox();boolean in=b!=null&&x>=b[0]&&x<=b[2]&&y>=b[1]&&y<=b[3];
                check(r.clusterTap(x,y),"every place does something");
                int cmd=NAmpCluster.consume();boolean step=NAmpCluster.style!=s,film=NAmpCluster.film[s]!=AmpFaces.FIRST[s],sw=r.amp.eq!=eq||r.amp.playlist!=pl;
                check(in==(k==AmpFaces.VOLUME),"the volume is where the finger takes it "+s+" "+x+","+y);
                if(in){check(cmd==NAmpCluster.NONE&&!step&&!film&&!sw,"the volume does nothing else "+s+" "+x+","+y);n[4]++;}
                else if(k<=1){check(cmd==k&&!step&&!film&&!sw,"a key only sends its key "+s+" "+x+","+y);n[0]++;}
                else if(k==AmpFaces.PICTURE){check(cmd==NAmpCluster.NONE&&!step&&film&&!sw,"the picture only changes the picture "+s+" "+x+","+y);n[1]++;}
                else if(k>=AmpFaces.PREV){check(cmd==NAmpCluster.NONE&&step&&!film&&!sw&&(k==AmpFaces.PREV)==(x<400),"a half only steps the look "+s+" "+x+","+y);n[2]++;}
                else{check(s==1&&cmd==NAmpCluster.NONE&&!step,"세 칸 앰프's buttons "+x+","+y);n[3]++;}
                r.amp.eq=eq;r.amp.playlist=pl;
            }
            check(n[0]>40&&n[1]>200&&n[2]>200&&(n[3]>0)==(s==1)&&(n[4]>50)==vol,"look "+s+": keys, picture and halves all there "+java.util.Arrays.toString(n));
            PitRenderer.look(A,s);NAmpCluster.consume();
            Taps d=new Taps();r.taps(d);check(d.find("namp.film")!=null&&d.find("namp.play")!=null&&(d.find("vol.bar")!=null)==vol,"named for the test shortcuts");
            for(Taps.El e:d.list){int k=r.amp.faces.hit(e.cx(),e.cy());
                check(e.id.equals("vol.bar")?k==AmpFaces.VOLUME:e.id.equals("namp.prev")?k==-1:e.id.equals("namp.play")?k==0:e.id.equals("namp.next")?k==1:e.id.equals("namp.film")?k==AmpFaces.PICTURE:e.id.equals("look.prev")?k==AmpFaces.PREV:e.id.equals("look.next")?k==AmpFaces.NEXT:k>=AmpFaces.BUTTON&&k<AmpFaces.PICTURE,"look "+s+" "+e.id+" is where it says");}
        }
        // the list: only a drag that starts on it moves it, and only where there is one
        String[] q=new String[300];long[] ids=new long[300];for(int i=0;i<300;i++){ids[i]=i;q[i]=i==150?"해안도로의 밤":"곡 "+(i+1);}
        r.amp.setQueue(new AmpQueue(ids,q,"해안도로의 밤"));
        for(int s=1;s<6;s++){PitRenderer.look(A,s);draw(r,m,t,song);int at=r.amp.first;
            check(r.amp.scroll(600,200,142,-58)==(s==1||s==3),"look "+s+": the list drags where there is one");
            check(s==1||s==3?r.amp.first==at+2:r.amp.first==at,"two rows on");
            check(!r.amp.scroll(100,120,60,-58)&&!r.amp.scroll(300,430,400,-58),"not from the picture or the keys");}
        // a source that cannot pause has no middle key; the phone has none
        MediaState.Snapshot cp=song("CarPlay",t);PitRenderer.look(A,4);draw(r,m,t,cp);
        check(r.amp.faces.hit(400,432)>1&&r.amp.faces.hit(316,432)==-1&&r.amp.faces.hit(484,432)==1,"CarPlay: ◀◀ ▶▶ alone");
        ClusterKit.phone=true;draw(r,m,t,song);check(r.amp.faces.hit(316,432)>1&&r.lookControl(316,432),"the phone: no keys, its taps go to the face");ClusterKit.phone=false;
        r.trim();
    }

    /** The car's volume on the six faces (owner 12-29, from upstream 310a875b): on none without the service or on a phone, "VOL —" when not
     *  known; the first face's bars get their height from a finger up / down on them. */
    static void volume()throws Exception{
        long t=5000;Telemetry m=car(t);MediaState.Snapshot song=song("Bluetooth",t);PitRenderer r=screen(A);PitRenderer.look(A,0);draw(r,m,t-40,song);
        r.amp.spectrum=music(t);long[] ids=new long[SONGS.length];for(int i=0;i<ids.length;i++)ids[i]=i;r.amp.setQueue(new AmpQueue(ids,SONGS,"해안도로의 밤"));
        for(int s=0;s<6;s++){PitRenderer.look(A,s);r.amp.faces.film.release();r.amp.knob=true;r.amp.volume=18;
            if(dump!=null){run(r,m,t,song,s<4?1:28);write(draw(r,m,t,song),"volume"+s);}
            NAmpCluster.film[s]=AmpFaces.BARS;   // a scene moves on its own thread: no two pictures of it are the same
            r.amp.knob=false;check(r.amp.volBox()==null,"no service: nothing to turn");BufferedImage none=draw(r,m,t,song);
            r.amp.knob=true;BufferedImage on=draw(r,m,t,song);check(r.amp.volText().equals("VOL 18")&&NAmpTest.differ(none,on)>300,"look "+s+": the volume shows");
            r.amp.volume=45;BufferedImage full=draw(r,m,t,song);check(NAmpTest.differ(on,full)>20,"look "+s+": and moves");
            r.amp.volume=-1;BufferedImage un=draw(r,m,t,song);write(un,"volume_unknown"+s);check(r.amp.volText().equals("VOL —")&&NAmpTest.differ(on,un)>20,"look "+s+": not known");
            r.amp.volume=18;check(NAmpTest.differ(on,draw(r,m,t,song))==0,"look "+s+": the same again");
            float[] b=r.amp.volBox();check(b[0]>=0&&b[1]>=52&&b[2]<=800&&b[3]<=480&&b[2]-b[0]>=100&&b[3]-b[1]>=33,"look "+s+": large enough for a finger");
            r.amp.knob=false;check(NAmpTest.differ(none,draw(r,m,t,song))==0,"look "+s+": the service gone, the face as before");
        }
        // the first face: the picture's height by a finger on it, up / down only; the keys, the list and the volume are not its
        PitRenderer.look(A,0);r.amp.knob=true;BufferedImage as=draw(r,m,t,song);NAmpCluster a=r.amp;
        for(int[] p:new int[][]{{250,165},{345,165},{100,110},{60,228},{600,200},{640,440},{100,380}})check(!a.gain(p[0],p[1],p[0],p[1]-40),"not from "+p[0]+","+p[1]);
        check(!a.gain(100,155,100,146)&&!a.gain(100,155,130,135),"not for a shake or a swipe");
        check(a.gain(100,155,100,115)&&a.gaining&&a.gain(100,155,300,115),"up on the waveform, then wherever the finger goes");a.gaining=false;
        BufferedImage up=draw(r,m,t,song);check(NAmpTest.differ(as,up)>50,"higher");check(a.gain(100,155,100,195),"and back down");a.gaining=false;
        check(r.clusterTap(400,165)&&!a.eq&&a.gain(200,400,200,300),"the wide spectrum");a.gaining=false;write(draw(r,m,t,song),"gain");a.gain(200,300,200,460);a.gaining=false;a.gain(200,400,200,320);a.gaining=false;r.clusterTap(400,165);
        check(r.clusterTap(445,165)&&!a.playlist&&a.gain(600,200,600,230),"the list's place, when the bars are there");a.gaining=false;r.clusterTap(445,165);
        check(r.clusterTap(250,165)&&NAmpCluster.style==0&&NAmpCluster.consume()==NAmpCluster.NONE,"a tap that reaches the volume's place does nothing");
        for(int s=1;s<6;s++){PitRenderer.look(A,s);check(!a.gain(300,200,300,120),"the other faces have no height to set");}
        PitRenderer.look(A,0);ClusterKit.phone=true;try{a.knob=false;draw(r,m,t,song);check(a.volBox()==null,"the phone: no volume");}finally{ClusterKit.phone=false;}
        r.trim();
    }
    static void faces()throws Exception{
        long t=5000;Telemetry m=car(t);MediaState.Snapshot song=song("Bluetooth",t);
        for(String th:new String[]{"n","amber"}){
            Theme.select(th);PitRenderer r=screen(A);PitRenderer.look(A,0);draw(r,m,t-40,song);
            r.amp.spectrum=music(t);long[] ids=new long[SONGS.length];for(int i=0;i<ids.length;i++)ids[i]=i;r.amp.setQueue(new AmpQueue(ids,SONGS,"해안도로의 밤"));
            for(int s=0;s<6;s++){PitRenderer.look(A,s);r.amp.faces.film.release();run(r,m,t,song,s<4?1:28);write(draw(r,m,t,song),"face"+s+"_"+th);}
            if(th.equals("n")){
                PitRenderer.look(A,2);draw(r,m,t,song);r.amp.faces.film.release();
                for(int f=0;f<AmpFaces.FILMS;f++){NAmpCluster.film[2]=f;run(r,m,t,song,f==7?30:f==2?60:28);write(draw(r,m,t,song),"film"+f);}
            }
        }
        Theme.select("n");
        // no car value, no track, no signal: "—", unlit bars, no wave
        PitRenderer r=screen(A);Telemetry none=new Telemetry();
        for(int s=1;s<6;s++){PitRenderer.look(A,s);NAmpCluster.film[s]=AmpFaces.BARS;BufferedImage a=draw(r,none,t,null);write(a,"none"+s);
            check(!has(a,0xff9fd6ee)&&!has(a,0xffffba59)&&!has(a,0xffff5343),"look "+s+": no signal, no bar lit");}
        // a signal that stopped 0.3 s ago is no signal
        PitRenderer.look(A,5);NAmpCluster.film[5]=AmpFaces.BARS;draw(r,m,t,song);r.amp.spectrum=music(t);check(has(draw(r,m,t+40,song),0xff9fd6ee),"playing: bars");
        check(!has(draw(r,m,t+400,song),0xff9fd6ee),"stopped: unlit, not the last bars");
        PitRenderer.look(A,0);r.trim();
    }
    /** n frames 50 ms apart up to t, the worker's picture taken every time. */
    static void run(PitRenderer r,Telemetry m,long t,MediaState.Snapshot song,int n)throws Exception{
        for(int i=n;i>0;i--){draw(r,m,t-i*50,song);while(!r.amp.faces.film.settled())Thread.sleep(1);}}

    static void film()throws Exception{
        AmpFilm f=new AmpFilm();
        for(int id=0;id<8;id++){double sum=0;float worst=0;int n=0;
            for(int i=0;i<140;i++){f.next(id,1000+id*10000+i*50,90,3000,.5f,320,120);while(!f.settled())Thread.sleep(0,200000);if(i>=40){sum+=f.took;worst=Math.max(worst,f.took);n++;}}
            System.out.printf("  scene %d %s: %.2f ms a frame on this PC, worst %.2f%n",id,AmpFaces.FILM[id],sum/n,worst);}
        AmpScenes fine=new AmpScenes(),half=new AmpScenes();half.coarse=true;long d=0;
        for(int i=0;i<200;i++){fine.render(0,1000+i*50,90,3000,0);half.render(0,1000+i*50,90,3000,0);
            for(int k=0;k<fine.pixels.length;k+=7)d+=Math.abs((fine.pixels[k]>>8&255)-(half.pixels[k]>>8&255));}
        check(d/200/(fine.pixels.length/7)<12&&half.pixels[0]==half.pixels[1]&&half.pixels[0]==half.pixels[AmpScenes.W],"the maze at half the resolution: the same picture");
        Bitmap b=f.next(0,99000,Float.NaN,Float.NaN,Float.NaN,320,120);check(!b.isRecycled(),"no speed, rpm or music: still a picture");
        f.release();check(b.isRecycled(),"off the screen: the bitmap goes");
        for(int i=0;i<200&&!f.idle();i++)Thread.sleep(10);check(f.idle(),"and the worker");
        f.next(3,100000,0,0,0,320,120);for(int i=0;i<300&&!f.idle();i++)Thread.sleep(10);check(f.idle(),"nobody draws it any more: the worker ends itself");f.release();
        // a trim while a frame is being computed, then the screen again
        for(int i=0;i<50;i++){f.next(i%8,200000+i*50,90,3000,0,360,120);if(i%3==0)f.release();}f.release();
        PitRenderer r=screen(A);PitRenderer.look(A,5);draw(r,car(5000),5000,null);check(!r.amp.faces.film.idle(),"drawn: at work");r.trim();
        for(int i=0;i<200&&!r.amp.faces.film.idle();i++)Thread.sleep(10);check(r.amp.faces.film.idle(),"trim lets the picture go");PitRenderer.look(A,0);
    }

    static void close(float a,float b){check(Math.abs(a-b)<.0001f,a+" != "+b);}
    /** 카세트's dB scales: the marks, where red starts (from upstream 576937e8). */
    static void scales(){
        DeckMotion.Scale peak=DeckMotion.Scale.PEAK,rms=DeckMotion.Scale.RMS;
        float[] at={-36,-24,-12,-6,-3,-1,0};
        for(int i=0;i<7;i++){close(peak.level(at[i]),i/6f);close(rms.level(-36+6*i),i/6f);}
        close(peak.level(-2),.75f);close(rms.level(-3),11/12f);
        for(DeckMotion.Scale s:DeckMotion.Scale.values()){
            close(s.level(Float.NaN),0);close(s.level(Float.NEGATIVE_INFINITY),0);close(s.level(-50),0);close(s.level(1),1);
            check(!s.hot(Float.NaN)&&!s.hot(Float.NEGATIVE_INFINITY)&&s.hot(0),"red at 0, not without a level");
        }
        check(peak.hot(-1)&&!peak.hot(-1.01f)&&!peak.hot(-3)&&!peak.hot(-6)&&rms.hot(-6)&&!rms.hot(-6.01f),"red from -1 and from -6");
    }
    static void step(DeckMotion m,MediaState ms,long t,boolean seated){m.update(t,ms==null?null:ms.snapshot(t),0,0,seated);}
    static MediaState at(MediaState ms,String title,long pos,long t){ms.update(2,title!=null,title,false,null,true,pos,title!=null,100000,false,t);ms.playback(2,1);return ms;}
    /** Auto-reverse by itself (from upstream 43f24c7b tests/DeckMotionTest). */
    static void reverse(){
        DeckMotion m=new DeckMotion();MediaState ms=at(new MediaState(),"One",99999,1000);
        step(m,ms,1000,true);step(m,ms,1050,true);check(m.leftAngle<0&&m.rightAngle<0&&m.rightPack>.99f,"side A: onto the right");
        at(ms,"Two",0,1100);float first=m.rightPack;check(!m.selectTrack(1100,true,first),"braking: the old label");
        step(m,ms,1100,true);float l=m.leftAngle,r=m.rightAngle;step(m,ms,1170,true);check(m.leftAngle<l&&m.rightAngle<r,"still slowing down");
        l=m.leftAngle;r=m.rightAngle;
        for(int t:new int[]{1240,1300,1330,1400,1420}){
            check(m.selectTrack(t,!m.sideB,first)==(t>=1330),"the label turns over at rest "+t);step(m,ms,t,true);
            check(m.sideB==(t>=1330)&&m.reversing()&&m.playing&&m.wound==0&&m.rightPack>.99f,"the song goes on, the tape stands "+t);close(m.leftAngle,l);close(m.rightAngle,r);}
        step(m,ms,1500,true);check(m.leftAngle>l&&m.rightAngle>r,"the other way");
        check(m.selectTrack(1620,false,first)&&!m.reversing(),"done");
        at(ms,null,20000,1620);step(m,ms,1620,true);close(m.wound,.2f);close(m.rightPack,.8f);
        // no frame between: the change neither lost nor counted twice, over a short gap in the widget
        float second=m.rightPack;step(m,null,1700,false);at(ms,"Three",0,1800);
        check(!m.selectTrack(1800,true,second),"braking");step(m,ms,1800,true);close(m.rightPack,second);
        check(m.selectTrack(2450,true,second)&&!m.sideB&&!m.reversing(),"late: at once");step(m,ms,2450,true);close(m.rightPack,second);
        check(m.selectTrack(2500,false,second)&&!m.sideB,"once");
        at(ms,null,50000,2500);step(m,ms,2500,true);close(m.wound,.5f);close(m.rightPack,.9f);
        // three songs in one stop: one turn; back to the first while braking: none
        check(!m.selectTrack(3000,true,.9f)&&!m.selectTrack(3100,true,.9f)&&m.selectTrack(3240,true,.9f)&&m.sideB&&m.selectTrack(3300,true,.9f)&&m.sideB,"one stop, one turn");
        m.newTape();check(!m.selectTrack(4000,true,.9f)&&m.selectTrack(4100,false,.9f)&&!m.sideB&&!m.reversing(),"back to the label's song");
        check(!m.selectTrack(5000,true,.9f),"braking");m.newTape();check(!m.sideB&&!m.reversing(),"a new tape: side A");step(m,ms,5050,true);close(m.rightPack,.5f);
    }

    static final Bitmap COVER=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888);
    static long clock;static BufferedImage shot;
    /** ms of a song in 50 ms frames: album null = not sent, art = the loader's cover (null: none sent). Returns the deck's way: 'U' the tape came out. */
    static String roll(PitRenderer r,MediaState ms,String title,String album,Bitmap art,long pos,int time)throws Exception{
        StringBuilder s=new StringBuilder();
        for(int i=0;i*50<time;i++){clock+=50;ms.update(0,true,title,true,"Moonbird",true,pos+i*50,true,228000,false,clock);if(album!=null)ms.album(0,album);ms.playback(0,1);
            if(art!=null)ms.artwork(0,true,"/x/"+title,null,false);r.setArtwork(art);shot=draw(r,car(clock),clock,ms.snapshot(clock));
            float lift=(Float)field(CassetteCluster.class,"lift").get(r.deck());if(lift>.9f&&s.indexOf("U")<0)s.append('U');}
        return s.append(motion(r).sideB?'B':'A').toString();}
    static java.lang.reflect.Field field(Class<?> c,String n)throws Exception{java.lang.reflect.Field f=c.getDeclaredField(n);f.setAccessible(true);return f;}
    static DeckMotion motion(PitRenderer r)throws Exception{return (DeckMotion)field(CassetteCluster.class,"motion").get(r.deck());}
    static void eq(String a,String b,String why){check(a.equals(b),why+": "+a+", not "+b);}
    /** Auto-reverse on the screen (owner 12-25), USB (Bluetooth waits longer: CassetteBtTest): the same album turns the side, another one brings a new tape on side A. */
    static void sides()throws Exception{
        ClusterKit.ASSETS=new android.content.res.AssetManager();clock=500000;COVER.eraseColor(0xff3060a0);Bitmap other=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888);other.eraseColor(0xffc04020);
        String X="Night Coast",Y="Quiet Exits";PitRenderer r=screen(K);MediaState ms=new MediaState();ms.mode(0x31);
        eq(roll(r,ms,"해안도로의 밤",X,COVER,100000,1500),"A","the first song");write(shot,"side_A");float a=motion(r).leftAngle;
        r.setArtwork(COVER);eq(roll(r,ms,"유리빛 도로",X,COVER,0,300),"B","the second turns the tape");write(shot,"side_turning");check(motion(r).reversing(),"at rest");float held=motion(r).rightPack;
        eq(roll(r,ms,"유리빛 도로",X,COVER,300,1200),"B","and stays");check(Math.abs(motion(r).rightPack-held)<.02f,"wound on from where it was");
        eq(roll(r,ms,"유리빛 도로",X,COVER,80000,1000),"B","side B");write(shot,"side_B");
        check(motion(r).rightPack<held,"back onto the left");
        roll(r,ms,"곡 3",X,COVER,0,100);roll(r,ms,"곡 4",X,COVER,0,100);eq(roll(r,ms,"곡 5",X,COVER,0,700),"A","three skips: one turn");
        eq(roll(r,ms,"곡 6",Y,other,0,2000),"UA","another album: a new tape, side A");
        eq(roll(r,ms,"곡 7",Y,other,0,700),"B","turned");roll(r,ms,"곡 8",Y,other,0,100);eq(roll(r,ms,"곡 9",X,COVER,0,2000),"UA","another album while it turns");
        // the album's name after the title
        eq(roll(r,ms,"곡 10",null,COVER,0,700)+roll(r,ms,"곡 10",X,COVER,700,700),"BB","late, the same: no second turn");
        roll(r,ms,"곡 11",null,other,0,300);eq(roll(r,ms,"곡 11",Y,other,300,2000),"UA","late, another");
        // no cover at all: the names alone
        r=screen(K);ms=new MediaState();ms.mode(0x31);roll(r,ms,"곡 1",X,null,0,3000);
        eq(roll(r,ms,"곡 2",X,null,0,700),"B","no cover, the same album");
        eq(roll(r,ms,"곡 3",null,null,0,700),"A","no name yet: a turn");
        eq(roll(r,ms,"곡 3",Y,null,700,4000),"UA","then another album's");check((Float)field(CassetteCluster.class,"lift").get(r.deck())==0,"the next tape comes in without a cover too");
        eq(roll(r,ms,"곡 4",Y,null,0,700),"B","and turns");
        // the switch off: no tape moves, the new one is there on side A
        CassetteCluster.tapeMotion=false;r=screen(K);ms=new MediaState();ms.mode(0x31);roll(r,ms,"곡 1",X,COVER,0,700);
        eq(roll(r,ms,"곡 2",X,COVER,0,700),"B","끔: the side still turns");roll(r,ms,"곡 3",Y,other,0,50);eq(roll(r,ms,"곡 3",Y,other,50,700),"A","끔: another album, side A at once");CassetteCluster.tapeMotion=true;
        // paused: still, and it says so (VehicleDash draws 5 a second); a skip while paused turns the tape
        for(int i=0;i<60;i++){clock+=50;ms.playbackSure(0,0,clock);draw(r,car(clock),clock,ms.snapshot(clock));}check(!r.deckMoving(),"paused: still");
        roll(r,ms,"곡 3",Y,other,900,200);check(r.deckMoving(),"playing: moves");
        // SIDE never meets the source, the longest beside a cover
        for(String src:new String[]{"Bluetooth","Android Auto","CarPlay","USB"}){float w=Math.min(1,(666-573)/Math.max(1,r.deck().width(src,15,android.graphics.Typeface.DEFAULT_BOLD)));
            check(w>.6f,"readable "+src+" "+w);}
        r.setArtwork(null);r.trim();ClusterKit.ASSETS=null;
    }
    /** A steady wave of this height (0-127 of 128): its RMS and peak are the same. */
    static AmpSpectrum steady(int height,long t){
        AmpSpectrum s=new AmpSpectrum(13,true);byte[] f=new byte[1024],w=new byte[1024];
        for(int i=1;i<430;i++)f[2*i]=(byte)(1+(int)(Math.pow(.5+.5*Math.sin(Math.log(i)*3.65+.6),2)*45));
        java.util.Arrays.fill(w,(byte)(128+height));s.accept(f,w,44100,t);return s;}

    static void cassette()throws Exception{
        ClusterKit.ASSETS=new android.content.res.AssetManager();
        PitRenderer r=screen(K);long t=100000;MediaState ms=new MediaState();ms.mode(0x36);
        String arts=System.getProperty("amp.art");Bitmap a1=art(arts,"art1.png",0xff3060a0),a2=art(arts,"art2.png",0xffc04020);
        Telemetry m=car(t);BufferedImage music=null,car=null;
        for(int i=0;i<30;i++){t+=50;m=car(t);play(ms,"해안도로의 밤","Night Coast","/x/a",84000+i*50,t);r.setArtwork(a1);
            draw(r,m,t,ms.snapshot(t));r.deck().spectrum=music(t);music=draw(r,m,t,ms.snapshot(t));}
        write(music,"cas_music_n");
        // the deck round a seated tape (owner 12-24): the lamp above, the head and the rollers below
        check(bright(music,180,60,238,80)>100&&bright(music,180,302,240,320)>100,"the lamp and the head in sight with a tape in");
        // the lamps (their lit ink) at levels around each scale's red: -7.2, -5.9, -3.0, -1.2, -0.9 dB
        int[] heights={56,65,91,112,116};
        for(int k=0;k<5;k++){BufferedImage b=null;for(int i=0;i<30;i++){t+=50;r.deck().spectrum=steady(heights[k],t);b=draw(r,car(t),t,ms.snapshot(t));}
            write(b,"cas_level"+k);
            check(count(b,570,97,579,106,0xffff4322)>0==(k>0),"RMS lamp from -6 dB, level "+k);check(count(b,756,97,765,106,0xffff4322)>0==(k==4),"PEAK lamp from -1 dB, level "+k);}
        check(r.clusterTap(500,140)&&PitRenderer.look(K)==1,"the needles: the car's");for(int i=0;i<20;i++){t+=50;m=car(t);r.deck().spectrum=music(t);car=draw(r,m,t,ms.snapshot(t));}
        write(car,"cas_car_n");check(NAmpTest.differ(music,car)>800,"pedal and boost on the needles");
        check(r.clusterTap(700,190)&&PitRenderer.look(K)==0,"again: the music");
        check(!r.clusterTap(500,300)&&!r.clusterTap(200,200)&&PitRenderer.look(K)==0,"the spectrum and the tape: nothing");
        check(r.clusterTap(60,400)&&CassetteCluster.consumeKeyCmd()==-1&&PitRenderer.look(K)==0,"◀◀ only sends its key");CassetteCluster.cue=0;
        // no signal: the bars unlit, the needles at rest with "— dB"
        r.deck().spectrum=null;BufferedImage off=null;for(int i=0;i<30;i++){t+=50;off=draw(r,m,t,ms.snapshot(t));}
        write(off,"cas_nosignal");check(count(off,440,249,758,329,0xff5effc0)==0,"no signal: no bar lit");
        Theme.select("amber");t+=50;r.deck().spectrum=music(t);write(draw(r,car(t),t,ms.snapshot(t)),"cas_music_amber");Theme.select("n");
        // another song of the album stays in; another album lifts the tape out and drops the next in; the switch turns that off
        check(!moves(r,ms,m,t+=100,"유리빛 도로","Night Coast",a1),"the same album: the tape stays");
        check(moves(r,ms,m,t+=5000,"새벽 두 시의 창문","Quiet Exits",a2),"another album: a new tape");
        CassetteCluster.tapeMotion=false;check(!moves(r,ms,m,t+=5000,"먼 등대","Paper Moon",a1),"끔: no movement");CassetteCluster.tapeMotion=true;
        // the phone: no music signal there, so the car's needles, no keys, no switch
        ClusterKit.phone=true;check(!r.clusterTap(500,140)&&!r.clusterTap(60,400),"the phone: neither the switch nor the keys");ClusterKit.phone=false;
        r.trim();ClusterKit.ASSETS=null;draw(r,m,t+100,ms.snapshot(t));r.setArtwork(null);
    }
    static void play(MediaState ms,String title,String album,String uri,long pos,long t){
        ms.update(1,true,title,true,"Moonbird",true,pos,true,228000,false,t);ms.album(1,album);ms.playback(1,1);ms.artwork(1,true,uri,null,false);}
    static boolean moves(PitRenderer r,MediaState ms,Telemetry m,long t,String title,String album,Bitmap art)throws Exception{
        boolean out=false;
        for(int i=0;i<40;i++){play(ms,title,album,"/x/"+album,1000+i*50,t+i*50);r.setArtwork(i<4?null:art);BufferedImage b=draw(r,m,t+i*50,ms.snapshot(t+i*50));
            java.lang.reflect.Field f=CassetteCluster.class.getDeclaredField("lift");f.setAccessible(true);float lift=f.getFloat(r.deck());out|=lift>.9f;
            if("Quiet Exits".equals(album)&&(i==4||i==14||i==39))write(b,"cas_change_"+i);if(i==39)check(lift==0,"seated again");}
        return out;
    }
    static Bitmap art(String dir,String name,int fill)throws Exception{
        if(dir!=null){BufferedImage i=javax.imageio.ImageIO.read(new java.io.File(dir,name));Bitmap b=Bitmap.createBitmap(i.getWidth(),i.getHeight(),Bitmap.Config.ARGB_8888);
            int[] px=i.getRGB(0,0,i.getWidth(),i.getHeight(),null,0,i.getWidth());for(int k=0;k<px.length;k++)px[k]|=0xff000000;b.setPixels(px,0,i.getWidth(),0,0,i.getWidth(),i.getHeight());return b;}
        Bitmap b=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888);b.eraseColor(fill);return b;}
    static BufferedImage draw(PitRenderer r,Telemetry m,long now,MediaState.Snapshot s){return NAmpTest.draw(r,m,now,s);}
    static boolean has(BufferedImage b,int c){return count(b,0,52,800,480,c)>0;}
    static int bright(BufferedImage b,int l,int t,int r,int bt){int m=0;for(int y=t;y<bt;y++)for(int x=l;x<r;x++)m=Math.max(m,b.getRGB(x,y)>>16&255);return m;}
    static int count(BufferedImage b,int l,int t,int r,int bt,int c){int n=0;for(int y=t;y<bt;y++)for(int x=l;x<r;x++)if((b.getRGB(x,y)|0xff000000)==c)n++;return n;}
    static void write(BufferedImage b,String name)throws Exception{if(dump!=null)NAmpTest.write(b,dump,name+".png");}
}
