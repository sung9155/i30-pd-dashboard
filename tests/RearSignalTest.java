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
    /** The same picture for 10 s. */
    static boolean lost(int[] p){RearSignal s=new RearSignal();for(long t=5000;t<=15000;t+=400)s.look(p,t);return s.lost;}
    public static void main(String[] a){
        for(int c:new int[]{0,0x101010,0x0000ff,0x1020c0,0x00ff00,0x808080,0xffffff})check(lost(flat(c)),"one colour "+Integer.toHexString(c));
        check(lost(spot(spot(flat(0),0,0,W,4,0x303030),0,0,6,H,0xffffff)),"black inside the picture's own borders");
        // dark, but a picture
        for(int i=0;i<200;i++){check(!lost(noise(2,2)),"a little noise in the dark");check(!lost(noise(20,6)),"a noisy dark picture");}
        check(!lost(spot(flat(0),24,20,1,1,0x404030)),"a number plate lamp, one dot");
        check(!lost(spot(flat(0x050505),20,10,1,14,0x1a1a18)),"a faint lane line");
        check(!lost(spot(flat(0),10,16,28,1,0xe0d020)),"black with the parking lines left: not called none");
        check(!lost(day()),"a picture by day");
        int[] slope=new int[W*H];for(int i=0;i<slope.length;i++)slope[i]=0xff000000|(i%W/8)*0x010101;check(!lost(slope),"a faint glow to one side");
        check(!lost(new int[W*H]),"a copy that was not read says nothing");
        // when
        RearSignal s=new RearSignal();long t=1000;
        check(!s.look(day(),t)&&!s.lost,"a picture");
        check(!s.look(flat(0),t+=400)&&!s.look(flat(0),t+=400)&&!s.look(flat(0),t+=400),"dark for 0.8 s");
        check(!s.look(day(),t+=400)&&!s.lost,"a flicker is not shown");
        t+=400;long from=t;check(!s.look(flat(0),t),"dark again: counted anew");
        check(!s.look(flat(0),from+999)&&s.look(flat(0),from+1000)&&s.lost,"shown at 1 s, once");
        check(!s.look(flat(0xff),from+1400)&&s.lost,"another flat colour: still none");
        check(s.look(day(),from+1800)&&!s.lost,"the picture is back: gone at once");
        check(!s.look(flat(0),from+2200)&&!s.lost,"and counted anew");
        check(!s.look(new int[W*H],from+3000)&&!s.look(flat(0),from+3400)&&!s.lost,"an unread copy starts the second again");
        // what the log says
        s=new RearSignal();s.look(flat(0x0000ff),0);check(s.toString().equals("ok, luma 28.0 sd 0.00 spread 0 even 100% rgb 0000ff"),s.toString());
        s.look(spot(flat(0),10,16,28,1,0xe0d020),400);check(s.spread==224&&s.even>=95&&s.even<100,"mostly even: "+s);
        check(RearSignal.next(100,1)==500&&RearSignal.next(100,20)==1100,"a slow look is followed by a longer rest");
        System.out.println("PASS: "+checks+" rear signal checks");
    }
}
