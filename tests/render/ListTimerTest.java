package com.veloster.vehicle;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;

/** 화면 list (ENGINE_UI_RULES 3-5): no preview is made under a finger, the making goes on after it, and one line tells what it took. */
public final class ListTimerTest {
    static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    static int now=2_000_000;
    static void frame(PitRenderer p,Telemetry m){p.draw(new Canvas(new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB).createGraphics()),800,480,false,m,now++,0,false,null);}
    static void list(PitRenderer p,boolean on){p.setPicker(on,on,0);p.setSettings(SettingsLayout.SCREENS,"ko",-1,new int[]{-1,-1,-1});}
    public static void main(String[] a)throws Exception{
        // held: down and moving, down at rest, lifted, an UP that never came, never touched
        check(ListTimer.held(1000,900,true)&&ListTimer.held(1000,1005,true),"under a moving finger (the touch may be newer than the frame's time)");
        check(ListTimer.held(1299,1000,false)&&!ListTimer.held(1300,1000,false),"0.3 s after it is lifted: the next flick");
        check(ListTimer.held(2999,1000,true)&&!ListTimer.held(3000,1000,true),"a lost ACTION_UP holds 2 s, not for ever");
        check(!ListTimer.held(1000,Long.MIN_VALUE/2,false),"never touched");
        // the list
        com.veloster.i18n.UiText.configure("ko","ko");PitRenderer p=new PitRenderer();Telemetry m=new Telemetry();
        frame(p,m);check(p.previewsLeft()==-1,"no list");
        list(p,true);p.listHeld=true;int all=p.previewsLeft();check(all>20,"rows to make");
        for(int i=0;i<10;i++)frame(p,m);
        check(p.thumbsMade==0,p.thumbsMade+" previews made under a finger");check(p.previewsPending(),"still wanted: the frames go on");
        p.listHeld=false;frame(p,m);frame(p,m);check(p.thumbsMade==2,"lifted: one a frame");
        p.listHeld=true;frame(p,m);list(p,false);frame(p,m);check(p.previewsLeft()==-1,"left");
        p.listHeld=false;list(p,true);int n=0;while(p.previewsPending()&&n++<400){frame(p,m);if(n>60)Thread.sleep(20);}
        check(p.previewsLeft()==0&&!p.previewsPending(),"opened again: all made");
        // the line
        ListTimer t=new ListTimer();check(!t.on(),"off");long ms=1_000_000;
        t.start(1000,50*ms,7);t.frame(1000,300*ms,100*ms,1,false);t.frame(1400,10*ms,9*ms,0,true);t.frame(1600,10*ms,9*ms,0,false);t.frame(1700,200*ms,60*ms,1,false);
        String s=t.end(2000,250*ms,true,12);
        check(s.equals("LIST previews shown 1000 ms (main cpu 200, finger 200), made 2 in 500 ms (cpu 160), 4 frames 520 ms (cpu 178), longest 300, files read 5"),s);check(!t.on(),"ended");
        t.start(5000,0,12);t.frame(5000,1*ms,1*ms,0,true);s=t.end(5500,2*ms,false,12);
        check(s.startsWith("LIST left 500 ms (main cpu 2, finger 500), made 0 in 0 ms"),s);
        System.out.println("PASS ListTimerTest");
        System.exit(0);
    }
}
