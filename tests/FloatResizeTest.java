// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.dashboard;

/** 플로팅 창 끌어서 크기 조절: what a press means by its length, and an edge or a corner dragged: the other side stays, inside the screen, within the limits. */
public final class FloatResizeTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static final int L=FloatResize.LEFT,T=FloatResize.TOP,W=FloatResize.WIDE,H=FloatResize.HIGH;
    public static void main(String[] a){
        // the press
        for(boolean parked:new boolean[]{false,true}){
            check(FloatResize.release(0,parked)==FloatResize.DASH&&FloatResize.release(699,parked)==FloatResize.DASH,"short: the dashboard");
            check(FloatResize.release(700,parked)==FloatResize.HUB&&FloatResize.release(1999,parked)==FloatResize.HUB,"0.7 s: 내 앱");}
        check(FloatResize.release(2000,true)==FloatResize.EDIT,"2 s parked: the edit");
        check(FloatResize.release(2000,false)==FloatResize.HUB&&FloatResize.release(9000,false)==FloatResize.HUB,"2 s driving or speed not known: 내 앱");
        // the eight grips where they are drawn, on every window from the smallest up, and the middle that moves it
        for(int[] s:new int[][]{{248,128},{77,21},{96,26},{108,108},{54,54},{992,128},{48,472},{600,96},{300,190},{800,480},{180,60}}){int w=s[0],h=s[1];
            int ix=FloatResize.inset(w,h),iy=FloatResize.inset(h,w);
            int[][] g={{2,2,L|T|W|H},{w-2,2,T|W|H},{2,h-2,L|W|H},{w-2,h-2,W|H},{ix,h/2,L|W},{w-ix,h/2,W},{w/2,iy,T|H},{w/2,h-iy,H}};
            for(int[] p:g)check(FloatResize.grip(p[0],p[1],w,h)==p[2],w+"x"+h+" at "+p[0]+","+p[1]+": "+FloatResize.grip(p[0],p[1],w,h)+", not "+p[2]);
            check(FloatResize.grip(w/2f,h/2f,w,h)==0,"the middle of "+w+"x"+h);}
        // the drag: every grip, windows at the edges and in the middle, any way the finger goes
        int[][] units={{248,128},{96,26},{496,128},{108,108},{600,380},{96,472},{992,128}};int n=0;
        for(int[] u:units){int[] r={min(u[0]),min(u[1]),Math.max(100,Math.min(150,80000/u[0])),Math.max(100,Math.min(150,48000/u[1]))};
            for(int[] from:new int[][]{{100,100},{r[0],r[3]},{r[2],r[1]},{87,93}})for(int g:new int[]{W,L|W,H,T|H,W|H,L|W|H,T|W|H,L|T|W|H})for(int px=0;px<3;px++)for(int py=0;py<3;py++){
                int w=Math.round(u[0]*from[0]/100f),h=Math.round(u[1]*from[1]/100f),x=(800-w)*px/2,y=(480-h)*py/2;boolean l=(g&L)!=0,t=(g&T)!=0,over=w>800||h>480;
                FloatResize d=new FloatResize(u,r,from[0],from[1],x,y,w,h,g,800,480);check(d.sx==from[0]&&d.sy==from[1]&&d.x==x&&d.y==y&&d.w()==w&&d.h()==h,"starts as it is");
                for(int dx=-900;dx<=900;dx+=60)for(int dy=-500;dy<=500;dy+=50){d.to(dx,dy);n++;
                    check(d.sx>=Math.min(from[0],r[0])&&d.sx<=Math.max(from[0],r[2])&&d.sy>=Math.min(from[1],r[1])&&d.sy<=Math.max(from[1],r[3]),"limits "+d.sx+" x "+d.sy);
                    check(over||d.x>=0&&d.y>=0&&d.x+d.w()<=800&&d.y+d.h()<=480,"on the screen "+d.x+","+d.y+" "+d.w()+"x"+d.h());
                    check((l?d.x+d.w()==x+w:d.x==x)&&(t?d.y+d.h()==y+h:d.y==y),"the opposite side stays, grip "+g);
                    if((g&W)==0)check(d.sx==from[0],"top / bottom: the height alone");if((g&H)==0)check(d.sy==from[1],"a side: the width alone");
                    if((g&W)!=0&&(g&H)!=0)check(Math.abs(d.sx*from[1]-d.sy*from[0])<=(from[0]+from[1])*.51f,"a corner keeps the proportion: "+d.sx+" x "+d.sy);}
                d.to(0,0);check(d.sx==from[0]&&d.sy==from[1]&&d.x==x&&d.y==y&&d.w()==w,"back where it was");}}
        // the grip stays under the finger; 1 % steps
        int[] u={248,128},r={50,65,150,150};
        FloatResize d=new FloatResize(u,r,100,100,100,100,248,128,W|H,800,480);d.to(24.8f,12.8f);check(d.sx==110&&d.sy==110,"the corner follows: "+d.sx);d.to(2.5f,1.3f);check(d.sx==101&&d.sy==101,"by 1 %: "+d.sx);
        d=new FloatResize(u,r,100,100,100,100,248,128,L|W,800,480);d.to(-124,90);check(d.sx==140&&d.sy==100&&d.x==1&&d.x+d.w()==348,"a side alone, to the screen's edge "+d.sx+" x "+d.sy+" at "+d.x);
        d=new FloatResize(u,r,100,100,300,100,248,128,L|W,800,480);d.to(-124,90);check(d.sx==150&&d.sy==100&&d.x==176&&d.w()==372,"가로 150 %: "+d.sx+" at "+d.x);
        d=new FloatResize(u,r,100,100,300,100,248,128,T|H,800,480);d.to(50,200);check(d.sx==100&&d.sy==65&&d.y==100+128-d.h(),"세로 down to its smallest: "+d.sy);
        System.out.println("PASS "+checks+" float resize checks ("+n+" drags)");
    }
    private static int min(int u){return Math.max(50,Math.min(80,(8300+u-1)/u));}
}
