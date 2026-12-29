package com.veloster.vehicle;

/** A finger on 카오디오's volume knob, or N앰프's volume bar (slide) (from upstream 4c1937d4 ReceiverKnob): turned round its middle about 12° a step, or slid up /
 *  down from near the middle 13 px a step; a tap on its right / left half is one step up / down. At most one step a touch
 *  event. No Android: host-tested (VehicleVolumeTest). */
final class KnobDrag {
    private float cx,cy,x0,y0;private double angle,travel;
    private boolean vertical,line,moved,held;
    /** The bar: a finger moved this far is a step. As the knob's, not the bar's own scale (2 px a level on the smallest). */
    static final int LINE_PX=10;
    boolean held(){return held;}
    void cancel(){held=false;}
    /** dial {x, y, r}; true when the finger is on it: then the whole gesture is the knob's. */
    boolean begin(int[] dial,float x,float y){
        held=line=false;if(dial==null)return false;
        cx=dial[0];cy=dial[1];x0=x-cx;y0=y-cy;float d=x0*x0+y0*y0,r=dial[2]+10;
        held=d<=r*r;vertical=d<dial[2]*dial[2]*.32f;angle=Math.atan2(y0,x0);travel=0;moved=false;return held;
    }
    /** The same on a bar {l, t, r, b}: slid right / left LINE_PX a step, a tap on its right / left half one step. */
    boolean slide(float[] b,float x,float y){
        held=b!=null&&x>=b[0]&&x<=b[2]&&y>=b[1]&&y<=b[3];if(!held)return false;
        cx=(b[0]+b[2])/2;cy=y;x0=x-cx;y0=0;line=true;travel=0;moved=false;return true;
    }
    /** The step (+1, -1, 0) this move or the finger's lift makes. */
    int move(float x,float y,boolean up){
        if(!held)return 0;
        x-=cx;y-=cy;if(up)held=false;
        if(!moved&&Math.abs(x-x0)<8&&Math.abs(y-y0)<8)return !up?0:x0>4?1:x0<-4?-1:0;
        moved=true;
        if(line){travel+=(x-x0)/LINE_PX;x0=x;}
        else if(vertical){travel+=(y0-y)/13;y0=y;}
        else{
            if(x*x+y*y<144)return 0;   // over the middle an angle means nothing
            double a=Math.atan2(y,x),d=a-angle;if(d>Math.PI)d-=2*Math.PI;if(d<-Math.PI)d+=2*Math.PI;angle=a;
            if(Math.abs(d)>Math.PI/2){travel=0;return 0;}
            travel+=d*4.77;
        }
        if(Math.abs(travel)<1)return 0;
        int s=travel>0?1:-1;travel%=1;return s;   // a jump of the finger is one step, not many
    }
}
