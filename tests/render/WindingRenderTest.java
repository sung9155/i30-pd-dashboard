package com.veloster.vehicle;

import java.awt.image.BufferedImage;

/** 서킷 | 와인딩: the switch and its two taps on the move, 랩 기록 open and shut, and 와인딩 drawn all along every road, both ways:
 *  every word starts on the screen, the road and the way followed;
 *  a shape made now and then, not each frame. */
public final class WindingRenderTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] a){
        check("circuit_look".equals(PitRenderer.lookKey(ClusterPicker.CIRCUIT))&&!CarOutlet.synced("circuit_look"),"kept on the car, not sent to the phone");
        PitRenderer.look(ClusterPicker.CIRCUIT,7);check(PitRenderer.look(ClusterPicker.CIRCUIT)==0,"an odd value is 서킷");
        CircuitCluster k=new CircuitCluster();Telemetry m=new Telemetry();long now=1000000;
        android.graphics.Canvas c=new android.graphics.Canvas(new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB).createGraphics());
        ClusterKit.driving=false;k.frame(c,m.snapshot(now),m,null,null,now,null);
        check(!k.lookStep(1),"no look step: the switch only");
        check(k.tap(430,80)&&CircuitCluster.style==1,"parked: one tap");check(k.tap(360,80)&&CircuitCluster.style==0,"back");
        ClusterKit.driving=true;check(k.tap(430,80)&&CircuitCluster.style==0,"moving: the first asks");check(k.tap(430,80)&&CircuitCluster.style==1,"the second goes");ClusterKit.driving=false;
        for(String l:new String[]{"ko","en"}){com.veloster.i18n.UiText.configure(l,l);
        android.graphics.Canvas.textHook=(s,b)->{if(b[0]<0||b[0]>800)throw new AssertionError("outside: "+s);};
        for(int i=0;i<WindingTrack.count();i++)for(int dir=1;dir>=-1;dir-=2){
            WindingTrack.Road r=WindingTrack.road(i);WindingTrack.NOW.on=false;double len=r.path.length;long t=System.nanoTime()/1000000-(long)(len/15)*1000-1000;
            for(double d=1;d<len;d+=15){double[] p=r.path.at(dir>0?d:len-d);double la=r.lat0+p[1]/110540,lo=r.lon0+p[0]/r.kx;t+=1000;now+=1000;
                WindingTrack.NOW.fix(la,lo,4,t);GpsFix.set(la,lo,4,54);k.frame(c,m.snapshot(now),m,null,null,now,null);}
            check(WindingTrack.NOW.road==i&&WindingTrack.NOW.dir==dir,r.id+" "+dir);}
        android.graphics.Canvas.textHook=null;}
        check(k.tap(100,80)&&k.tap(100,130+44)&&WindingTrack.NOW.chosen>=0,"a road picked from the list");k.tap(100,80);k.tap(100,130);check(WindingTrack.NOW.chosen==-1,"자동 again");
        // 4.2 bakes a shape it has not seen into a texture: between fixes only the canvas moves the road and the car
        final java.util.IdentityHashMap<android.graphics.Path,Boolean> seen=new java.util.IdentityHashMap<>();final int[] fresh={0};
        android.graphics.Canvas count=new android.graphics.Canvas(new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB).createGraphics()){
            @Override public void drawPath(android.graphics.Path q,android.graphics.Paint p){if(seen.put(q,true)==null)fresh[0]++;}};
        WindingTrack.Road r=WindingTrack.road(3);WindingTrack w=WindingTrack.NOW;w.on=true;w.road=3;w.dir=1;w.v=0;int frames=0;GpsFix.set(r.lat0,r.lon0,4,54);
        long t0=System.nanoTime();for(double d=60;d<2000;d+=.8,frames++){w.s=d;now+=50;if(frames%400==0)GpsFix.set(r.lat0,r.lon0,4,54);k.frame(count,m.snapshot(now),m,null,null,now,null);}
        System.out.println("winding: "+frames+" frames, "+fresh[0]+" shapes made, "+(System.nanoTime()-t0)/1000/frames+" us a frame here");
        check(fresh[0]<40,"the road is rebuilt every 100 m, nothing every frame: "+fresh[0]);
        k.tap(360,80);check(CircuitCluster.style==0,"서킷");
        check(k.tap(520,460),"랩 기록");check(k.tap(200,300),"the panel closes it");check(!k.tap(200,300),"closed");
        // the phone: no switch, no 랩 기록, whatever is kept
        new RemoteConfig();check(CircuitCluster.phone,"RemoteConfig marks the phone");final StringBuilder words=new StringBuilder();com.veloster.i18n.UiText.configure("ko","ko");
        CircuitCluster.style=1;android.graphics.Canvas.textHook=(s,b)->words.append(s).append('|');k.frame(c,m.snapshot(now),m,null,null,now,null);android.graphics.Canvas.textHook=null;
        for(String s:new String[]{"와인딩","랩 기록","최고 구간 합"})check(words.indexOf(s)<0,"on the phone: "+s);
        check(words.indexOf("초기화")>=0&&words.indexOf("BEST")>=0,"the rest: "+words);
        CircuitCluster.style=0;k.tap(430,80);k.tap(430,80);check(CircuitCluster.style==0&&!k.tap(520,460),"neither takes a tap");CircuitCluster.phone=false;CircuitCluster.style=0;   // the name's list opened and closed
        k.trim();k.frame(c,m.snapshot(now),m,null,null,now,null);
        System.out.println("WindingRenderTest PASS");
    }
}
