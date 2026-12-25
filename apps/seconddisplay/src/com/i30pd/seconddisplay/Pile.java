package com.i30pd.seconddisplay;

import java.util.ArrayList;
import java.util.List;

/** A placement of a car screen's pieces on the phone (owner 12-24: the layout itself fills the phone's shape): pieces side by side
 *  (across) or one under the other (down), piles in piles. In a pile every item is as tall (across) or as wide (down) as the
 *  others, so each piece keeps its shape and no hole stays between them. */
final class Pile{
    final boolean across;
    /** Each a piece {x, y, w, h} (car px; or a card or strip piece of Pages') or a Pile. */
    private final Object[] in;
    /** An item of the outer pile: the least share of the pile's width (across: height) it keeps while the pile is too long for the
     *  phone; the gauge gives way before everything shrinks. */
    float share=1;
    /** Its sides on the page: the item's own edge columns, not the car screen's left one (a gradient ground beside a dial). */
    boolean edged;
    private Pile(boolean across,Object[] in){this.across=across;this.in=in;}
    static Pile across(Object... in){return new Pile(true,in);}
    static Pile down(Object... in){return new Pile(false,in);}
    Pile share(float s){share=s;return this;}
    Pile edged(){edged=true;return this;}
    /** Rows of {share, x, y, w, h, x, y, w, h, ...}, a longer one by one: edged (Pages.row, Pages.edged). */
    static Pile rows(float[][] rows){
        Object[] o=new Object[rows.length];
        for(int r=0;r<o.length;r++){int n=(rows[r].length-1)/4;Object[] ps=new Object[n];for(int i=0;i<n;i++)ps[i]=java.util.Arrays.copyOfRange(rows[r],1+4*i,5+4*i);
            Pile p=across(ps).share(rows[r][0]);p.edged=(rows[r].length-1)%4!=0;o[r]=p;}
        return down(o);
    }
    /** One piece only: the car's page itself, wider or taller. */
    boolean one(){return in.length==1&&in[0] instanceof float[];}
    /** Width over height of an item. */
    static float aspect(Object o){
        if(o instanceof float[])return ((float[])o)[2]/((float[])o)[3];
        Pile p=(Pile)o;float s=0;for(Object i:p.in){float a=aspect(i);s+=p.across?a:1/a;}return p.across?s:1/s;
    }
    private float share(int i){return in[i] instanceof Pile?Math.min(1,((Pile)in[i]).share):1;}
    /** The outer pile's length (down: height, across: width) over its width (height), each item at its share times t, 1 at most. */
    float length(float t){float s=0;for(int i=0;i<in.length;i++){float a=aspect(in[i]);s+=Math.min(1,share(i)*t)*(across?a:1/a);}return s;}
    /** {src x, y, w, h, dst x, y, w, h, piece}, as Pages.cut: the ground first (0), then the pieces (1). The items grow to the full
     *  width (height), all by one factor, or shrink together when even their shares are too long; what is left is even gaps
     *  between them. */
    List<float[]> place(float w,float h){
        float c=across?h:w,room=across?w:h,t=1;
        if(c*length(1)>room)c=room/length(1);
        else if(c*length(99)<=room)t=99;
        else{float lo=1,hi=99;for(int i=0;i<40;i++){t=(lo+hi)/2;if(c*length(t)>room)hi=t;else lo=t;}t=lo;}
        float left=Math.max(0,room-c*length(t)),gap=across?left/(in.length+1):in.length>1?left/(in.length-1):0,at=across?gap:in.length>1?0:left/2,top=0;   // side by side: as much at the phone's two sides as between them
        List<float[]> ground=new ArrayList<float[]>(),out=new ArrayList<float[]>();ground.add(new float[]{799,479,1,1,0,0,w,h,0});
        if(across){ground.add(new float[]{0,Pages.HEADER,1,480-Pages.HEADER,0,0,w,h,0});if(gap>1)ground.add(new float[]{799,Pages.HEADER,1,480-Pages.HEADER,w-gap,0,gap,h,0});}   // the car screen's left edge under all of it, its right edge at the right
        for(int i=0;i<in.length;i++){float a=aspect(in[i]),s=c*Math.min(1,share(i)*t),l=s*(across?a:1/a);
            if(across)lay(in[i],at,(h-s)/2,l,s,out);
            else{int n=out.size();lay(in[i],(w-s)/2,at,s,l,out);
                float bottom=i+1<in.length?at+l+gap/2:h;ground(ground,out.subList(n,out.size()),in[i],w,at,l,top,bottom);top=bottom;}
            at+=l+gap;}
        ground.addAll(out);return ground;
    }
    private static void lay(Object o,float x,float y,float w,float h,List<float[]> out){
        if(o instanceof float[]){float[] p=(float[])o;out.add(new float[]{p[0],p[1],p[2],p[3],x,y,w,h,1});return;}
        Pile p=(Pile)o;for(Object i:p.in){float a=aspect(i);if(p.across){lay(i,x,y,h*a,h,out);x+=h*a;}else{lay(i,x,y,w,w/a,out);y+=w/a;}}
    }
    /** What lies beside, over and under one row (y, tall l) between top and bottom: the car screen's left edge at the row's height, right of it its right one
     *  (its own two sides: edged), stretched where the row runs past the screen; under value cards the ground's corner. */
    private static void ground(List<float[]> out,List<float[]> row,Object o,float w,float y,float l,float top,float bottom){
        float y0=9999,y1=0,x0=9999,x1=0;for(float[] p:row)if(p[0]>=0){y0=Math.min(y0,p[1]);y1=Math.max(y1,p[1]+p[3]);x0=Math.min(x0,p[0]);x1=Math.max(x1,p[0]+p[2]);}
        if(y1==0){out.add(new float[]{799,479,1,1,0,top,w,bottom-top,0});return;}
        float a=Math.max(Math.min(y0,Pages.HEADER),y0+(y1-y0)*(top-y)/l),b=Math.min(Math.max(480,y1),y0+(y1-y0)*(bottom-y)/l),hh=Math.max(1,b-a);
        if(o instanceof Pile&&((Pile)o).edged){out.add(new float[]{x0,a,1,hh,0,top,w/2,bottom-top,0});out.add(new float[]{x1-1,a,1,hh,w/2,top,w-w/2,bottom-top,0});}
        else{float r=0;for(float[] p:row)r=Math.max(r,p[4]+p[6]);out.add(new float[]{0,a,1,hh,0,top,w,bottom-top,0});if(r<w-1)out.add(new float[]{Math.max(800,x1)-1,a,1,hh,r,top,w-r,bottom-top,0});}
    }
}
