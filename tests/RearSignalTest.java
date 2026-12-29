// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.dashboard;

import java.util.Random;

/** 후방 보기, 영상 신호 없음: which pictures count as none, and when. */
public final class RearSignalTest {
    static int checks;static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}
    static final int W=RearSignal.W,H=RearSignal.H;static final Random R=new Random(7);
    static int[] flat(int rgb){int[] p=new int[W*H];java.util.Arrays.fill(p,0xff000000|rgb);return p;}
    static int[] noise(int base,int by){int[] p=new int[W*H];for(int i=0;i<p.length;i++){int v=Math.max(0,base+R.nextInt(2*by+1)-by);p[i]=0xff000000|v<<16|v<<8|v;}return p;}
    static int[] spot(int[] p,int x,int y,int w,int h,int rgb){for(int j=y;j<y+h;j++)for(int i=x;i<x+w;i++)p[j*W+i]=0xff000000|rgb;return p;}
    static int[] day(){int[] p=new int[W*H];for(int i=0;i<p.length;i++){int v=200-120*(i/W)/H+R.nextInt(20);p[i]=0xff000000|v<<16|v<<8|v;}return p;}
    static final int BLANK=0x80081020;
    /** ARGB as the tests write it, handed over as the bitmap's memory; alpha: a camera's frames may have 0. */
    static boolean look(RearSignal s,int[] p,long t){int[] m=new int[p.length];for(int i=0;i<m.length;i++)m[i]=p[i]==BLANK?BLANK:(p[i]&0xff00)|(p[i]&255)<<16|p[i]>>16&255|ALPHA;return s.look(m,BLANK,t,KMH);}
    static float KMH=0;
    static int ALPHA=0xff000000;
    static int[] blank(){int[] p=new int[W*H];java.util.Arrays.fill(p,BLANK);return p;}
    /** The same picture for 10 s. */
    static boolean lost(int[] p){RearSignal s=new RearSignal();for(long t=5000;t<=15000;t+=400)look(s,p,t);return s.lost;}
    public static void main(String[] a){for(int k=0;k<2;k++){ALPHA=k==0?0xff000000:0;run();}System.out.println("PASS: "+checks+" rear signal checks");}
    /** Looks 400 ms apart at a speed: the state after the last. */
    static long T;static RearSignal at(RearSignal s,float kmh,int looks,String what){
        KMH=kmh;for(int i=0;i<looks;i++){int[] m=new int[W*H];
            if(what.equals("night")){RearSignal.night(m,R);s.look(m,BLANK,T+=400,kmh);}
            else look(s,what.equals("day")?day():what.equals("cut")?flat(0x131313):what.equals("dark")?noise(9,6):what.equals("dim")?spot(noise(30,8),0,0,W,H/2,0x202020):blank(),T+=400);}
        KMH=0;return s;}
    static void is(RearSignal s,boolean lost,boolean hidden,String what){check(s.lost==lost&&s.hidden==hidden,what+": "+s+", hidden "+s.hidden);}
    static void drive(){
        T=0;RearSignal s;
        // the car's flat grey while driving: hidden after 1 s; back 1.5 s after the picture, at any speed; no words either way
        for(float v:new float[]{6,20,30,60,110}){
            s=at(new RearSignal(),v,10,"day");is(s,false,false,"a picture");is(at(s,v,3,"cut"),false,false,"cut for 0.8 s");is(at(s,v,1,"cut"),true,true,"cut at "+v);
            is(at(s,v,200,"cut"),true,true,"and stays so");is(at(s,v,4,"day"),true,true,"back for 1.2 s");is(at(s,v,1,"day"),false,false,"seen again");}
        is(at(new RearSignal(),45,20,"cut"),true,true,"opened while there is none");
        // the speeds it began between
        s=at(at(new RearSignal(),52,5,"day"),55,1,"cut");at(s,59,9,"cut");check(s.began.equals("52-55 km/h"),"cut: "+s.began);
        at(s,51,1,"cut");at(s,47,1,"day");at(s,44,9,"day");check(s.began.equals("51-47 km/h")&&!s.lost,"back: "+s.began);
        // it comes back dark: seen again once its brightness has settled, 4 s at most
        s=at(at(new RearSignal(),50,5,"day"),50,9,"cut");at(s,30,4,"dim");is(at(s,30,1,"day"),true,true,"just grown bright");is(at(s,30,1,"day"),false,false,"settled");
        s=at(at(new RearSignal(),50,5,"day"),50,9,"cut");for(int i=0;i<5;i++)at(at(s,30,1,"dim"),30,1,"day");is(s,true,true,"up and down for 3.6 s");at(s,30,1,"dim");is(s,false,false,"4 s at most");
        // standing still: the words, and the window
        is(at(new RearSignal(),0,10,"cut"),true,false,"none at a stop");s=at(at(new RearSignal(),40,10,"day"),40,10,"cut");is(at(s,0,3,"cut"),true,true,"just stopped");is(at(s,0,1,"cut"),true,false,"stopped: the words");
        is(at(s,3,5,"cut"),true,false,"creeping");is(at(s,8,1,"cut"),true,true,"off again");is(at(at(s,0,5,"cut"),0,1,"day"),false,false,"back at a stop: at once");
        // at the car's limit: gone for less than 1 s is not hidden, there for less than 1.5 s is not shown
        s=at(new RearSignal(),45,10,"day");for(int i=0;i<30;i++){at(s,45,2,"cut");is(at(s,45,2,"day"),false,false,"short gaps");}
        at(s,45,6,"cut");for(int i=0;i<30;i++){at(s,45,3,"day");is(at(s,45,1,"cut"),true,true,"short glimpses");}
        for(float v:new float[]{0,10,30,60,110})for(String n:new String[]{"night","dark","dim"})is(at(at(new RearSignal(),v,5,"day"),v,300,n),false,false,n+" at "+v);
        // a copy that was not read: no word on the picture, hidden comes back like with one
        s=at(at(new RearSignal(),40,10,"day"),40,10,"cut");is(at(s,40,4,"blank"),true,true,"not read");is(at(s,40,1,"blank"),false,false,"for 1.5 s: seen again");
        // how often: a good picture when slow once a second, else 0.4 s, and never more than 2 % of the time
        s=at(new RearSignal(),10,1,"day");check(s.next(0,10)==1000,"slow");check(at(s,10,1,"cut").next(0,5)==400&&at(s,40,1,"day").next(0,5)==400&&s.next(0,40)==2000,"fast, or in doubt");
    }
    static void run(){
        for(int c:new int[]{0,0x101010,0x0000ff,0x1020c0,0x00ff00,0x808080,0xffffff})check(lost(flat(c)),"one colour "+Integer.toHexString(c));
        check(lost(spot(spot(flat(0),0,0,W,4,0x303030),0,0,6,H,0xffffff)),"black inside the picture's own borders");
        // dark, but a picture
        for(int i=0;i<200;i++){check(!lost(noise(2,2)),"a little noise in the dark");check(!lost(noise(20,6)),"a noisy dark picture");}
        check(!lost(spot(flat(0),24,20,1,1,0x404030)),"a number plate lamp, one dot");
        check(!lost(spot(flat(0x050505),20,10,1,14,0x1a1a18)),"a faint lane line");
        check(!lost(spot(flat(0),10,16,28,1,0xe0d020)),"black with the parking lines left: not called none");
        check(!lost(day()),"a picture by day");
        int[] slope=new int[W*H];for(int i=0;i<slope.length;i++)slope[i]=0xff000000|(i%W/8)*0x010101;check(!lost(slope),"a faint glow to one side");
        check(!lost(blank()),"a copy that was not read says nothing");
        // when
        RearSignal s=new RearSignal();long t=1000;
        check(!look(s,day(),t)&&!s.lost,"a picture");
        check(!look(s,flat(0),t+=400)&&!look(s,flat(0),t+=400)&&!look(s,flat(0),t+=400),"dark for 0.8 s");
        check(!look(s,day(),t+=400)&&!s.lost,"a flicker is not shown");
        t+=400;long from=t;check(!look(s,flat(0),t),"dark again: counted anew");
        check(!look(s,flat(0),from+999)&&look(s,flat(0),from+1000)&&s.lost,"shown at 1 s, once");
        check(!look(s,flat(0xff),from+1400)&&s.lost,"another flat colour: still none");
        check(look(s,day(),from+1800)&&!s.lost,"the picture is back: gone at once");
        check(!look(s,flat(0),from+2200)&&!s.lost,"and counted anew");
        check(!look(s,blank(),from+3000)&&!look(s,flat(0),from+3400)&&!s.lost,"an unread copy starts the second again");
        look(s,flat(0),from+5000);look(s,flat(0),from+6000);check(s.lost&&look(s,blank(),from+6400)&&!s.lost&&s.toString().startsWith("not read"),"an unread copy takes the words away");
        drive();
        // what the log says
        s=new RearSignal();look(s,flat(0x0000ff),0);check(!s.unread&&s.toString().equals("ok, luma 28.0 sd 0.00 spread 0 even 100% rgb 0000ff"),s.toString());
        look(s,spot(flat(0),10,16,28,1,0xe0d020),400);check(s.spread==224&&s.even>=95&&s.even<100,"mostly even: "+s);
        check(s.next(100,1)==1100&&s.next(100,40)==2100,"a slow look is followed by a longer rest");
    }
}
