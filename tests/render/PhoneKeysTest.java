package com.veloster.vehicle;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** The car's keys pressed on the phone (owner 12-25, Board.keyTap): 8비트 · 아케이드's ◀◀ ▶/❚❚ ▶▶ and F1's 목표 − / + are drawn where a
 *  finger takes them (Taps), a phone upright and lying down; a pressed key lights itself alone; 드래그 armed from the phone runs the
 *  same tree as the car's own key, and the car takes the command. Nothing is played. */
public final class PhoneKeysTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    private static final class Word{String s;float l,r,base,size;}
    private static final List<Word> words=new ArrayList<Word>();
    private static PitRenderer page(int s){PitRenderer r=new PitRenderer();boolean sym=s>ClusterPicker.F1;r.setSymmetric(sym);r.setPage(sym?ClusterPicker.page(s):0);return r;}
    /** One frame, w x h, x0 px of scene left of the car's 800; the words with where they stand. */
    private static BufferedImage frame(PitRenderer r,int w,int h,int x0,Telemetry m,long t,boolean f1,MediaState.Snapshot song){
        BufferedImage i=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);Canvas c=new Canvas(i.createGraphics());c.translate(x0,0);words.clear();
        Canvas.textHook=(x,b)->{Word o=new Word();o.s=x;o.l=b[0];o.r=b[1];o.base=b[2];o.size=b[3];words.add(o);};
        try{r.draw(c,800,480,f1,m,t,0,false,song);}finally{Canvas.textHook=null;}return i;}
    /** The word s stands inside l t r b (car px, x0 to the right in the picture), and nowhere else on the page. */
    private static void on(String at,String s,float l,float t,float r,float b,int x0){int n=0;
        for(Word o:words)if(o.s.equals(s)){n++;check(o.l>=l+x0&&o.r<=r+x0&&o.base<=b&&o.base-.7f*o.size>=t,at+": "+s+" drawn at "+o.l+".."+o.r+", "+o.base+", taken at "+(l+x0)+".."+(r+x0)+", "+t+".."+b);}
        check(n==1,at+": "+s+" drawn "+n+" times");}
    private static MediaState.Snapshot song(boolean play){MediaState s=new MediaState();s.mode(0x36);s.update(1,true,"Lantern Rain",true,"Blue Wiper",true,30000,true,200000,false,1000);s.playback(play?1:2,1);return s.snapshot(1000);}

    /** l, r, b: scene px past the car's 200 x 107 at its left, right and bottom (Board.pixelDash). */
    private static void pixel(int s,int l,int r,int b,long t){
        String at="screen "+s+" + "+l+" "+r+" "+b;PitRenderer p=page(s);Telemetry m=new Telemetry();m.tm(7,62,true,t);m.tm(0,2300,true,t);m.tm(8,4,true,t);
        PitRenderer.pixelPhone(true,l,r,b);
        try{for(int play=0;play<2;play++){MediaState.Snapshot k=song(play==1);int w=800+(l+r)*4,h=480+b*4;
            frame(p,w,h,l*4,m,t,false,k);BufferedImage was=frame(p,w,h,l*4,m,t,false,k);
            Taps taps=new Taps();p.taps(taps);String[] lab={"◀◀",play==1?"❚❚":"▶","▶▶"};
            for(int i=0;i<3;i++){Taps.El e=taps.find("8bit.key"+i);check(e!=null,at+": no key "+i);on(at,lab[i],e.l,e.t,e.r,e.b,l*4);
                check(e.l+l*4>=0&&e.r+l*4<=w&&e.t>=0&&e.b<=h,at+": key "+i+" off the picture");
                p.pixelPress(s,i-1);BufferedImage hot=frame(p,w,h,l*4,m,t,false,k);int n=0;
                for(int y=0;y<h;y++)for(int x=0;x<w;x++)if(was.getRGB(x,y)!=hot.getRGB(x,y)){n++;check(x>=e.l+l*4&&x<=e.r+l*4&&y>=e.t&&y<=e.b,at+": key "+i+" pressed changes "+x+","+y);}
                check(n>500,at+": key "+i+" does not light: "+n);p.pixelPress(s,9);}}
            Taps none=new Taps();frame(p,800+(l+r)*4,480+b*4,l*4,m,t,false,null);p.taps(none);check(none.find("8bit.key1")==null,at+": keys without a track");}
        finally{PitRenderer.pixelPhone(false,0,0,0);}
    }
    private static void f1(long t){
        PitRenderer p=page(ClusterPicker.F1);Telemetry m=new Telemetry();m.tm(7,62,true,t);m.tm(0,2300,true,t);m.tm(8,4,true,t);
        frame(p,800,480,0,m,t,true,null);float[] a=PitRenderer.f1Step(false,false),b=PitRenderer.f1Step(false,true);
        on("F1","−",a[0],a[1],a[2],a[3],0);on("F1","+",b[0],b[1],b[2],b[3],0);
        VehicleProfile v=VehicleProfile.PETROL_DCT;int at=ShiftGuide.target(0,v);
        check(ShiftGuide.step(0,v,100)==at+100&&ShiftGuide.step(0,v,-100)==at-100&&ShiftGuide.step(5000,v,100)==5100,"100 rpm a press, from what is on screen");
        check(ShiftGuide.step(v.shiftTop(),v,100)==v.shiftTop()&&ShiftGuide.step(v.shiftMin,v,-100)==v.shiftMin,"no further than the engine's range");
    }
    /** Armed at 2 s, the ms each lamp row came (cue names it, nothing is played). */
    private static String tree(boolean phone){
        PitRenderer p=page(ClusterPicker.DRAG);DragCluster d=p.drag();Telemetry m=new Telemetry();long t=1_000_000,arm=0;StringBuilder o=new StringBuilder();
        for(int i=0;i<300;i++,t+=20){m.tm(7,0,true,t);m.tm(0,800,true,t);m.tm(9,0,true,t);m.tm(Telemetry.BRAKE_SWITCH,1,true,t);
            if(i==100){if(phone)p.dragArm(true);else check(d.tap(130,433)&&d.noticeTap(520,350,520,350),"the car's own key");arm=t;check(p.dragArmed(),"armed");}
            frame(p,800,480,0,m,t,false,null);int c=d.cue(t);if(c!=0){o.append(c).append('@').append(t-arm).append(' ');d.clearCue();}}
        p.dragArm(false);check(!p.dragArmed(),"취소");return o.toString();
    }
    public static void main(String[] a){
        boolean sound=DragCluster.soundEnabled;long t=500_000;
        for(int s:new int[]{ClusterPicker.ARCADE-1,ClusterPicker.ARCADE}){pixel(s,0,0,70,t);pixel(s,0,0,120,t);pixel(s,38,38,1,t);pixel(s,6,6,0,t);}
        f1(t);
        try{DragCluster.soundEnabled=true;String car=tree(false),phone=tree(true);check(car.split(" ").length==4&&car.equals(phone),"the same tree: "+car+"| "+phone);}finally{DragCluster.soundEnabled=sound;}
        CarOutlet.dragCmds.clear();
        check("{\"ack\":\"drag\",\"on\":true}".equals(CarOutlet.command("{\"cmd\":\"drag\",\"on\":true}"))&&"{\"ack\":\"drag\",\"on\":false}".equals(CarOutlet.command("{\"cmd\":\"drag\",\"on\":false}")),"the car answers");
        check(CarOutlet.command("{\"cmd\":\"drag\"}").contains("\"ok\":false")&&CarOutlet.command("{\"cmd\":\"drag\",\"on\":truely}").contains("\"ok\":false"),"anything else refused");
        check(Boolean.TRUE.equals(CarOutlet.dragCmds.poll())&&Boolean.FALSE.equals(CarOutlet.dragCmds.poll())&&CarOutlet.dragCmds.isEmpty(),"in order, for the main thread");
        System.out.println("PASS PhoneKeysTest: 8비트 · 아케이드, F1, 드래그 keys where a finger takes them");
    }
}
