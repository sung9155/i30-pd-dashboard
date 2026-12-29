// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.dashboard;

/**
 * 플로팅 창 끌어서 크기 조절 (from 동현's proposal on v1.36.0, NOTICE.md): what a press on the window means by how long it lasted, and
 * one drag of an edge (its way alone) or a corner (both ways, their proportion kept): 배율 by whole %, the opposite side fixed,
 * inside the screen. No Android: host-tested (FloatResizeTest).
 */
final class FloatResize {
    /** 내 앱 from HUB_MS, the edit at HOLD_MS (parked only); the progress line from SHOW_MS, so a tap does not flash it. */
    static final int HUB_MS=700,HOLD_MS=2000,SHOW_MS=300,EDIT_MS=5000;
    static final int DASH=0,HUB=1,EDIT=2;
    /** A press let go after ms without a move. editable: parked the whole time and still; else 2 s and more is 내 앱 too. */
    static int release(long ms,boolean editable){return ms<HUB_MS?DASH:editable&&ms>=HOLD_MS?EDIT:HUB;}
    static final int LEFT=1,TOP=2,WIDE=4,HIGH=8;
    /** How far in a side's grip sits: past the corners' where the window is too low (or narrow) for them one above the other. */
    static int inset(int along,int across){return across<96&&along>=180?48:Math.min(10,along/4);}
    /** The grip under x,y of a w x h window: WIDE a side, HIGH the top or bottom, both a corner, with LEFT / TOP; 0 for the middle: there the window is moved as ever. */
    static int grip(float x,float y,int w,int h){
        float dx=Math.min(x,w-x),dy=Math.min(y,h-y);int at=(x<w/2f?LEFT:0)|(y<h/2f?TOP:0);
        if(dx<Math.min(32,w/3f)&&dy<Math.min(32,h/3f))return at|WIDE|HIGH;
        if(dx<w*.4f&&Math.abs(dx-inset(w,h))<=23&&Math.abs(y-h*.5f)<=Math.min(23,h*.32f))return at&LEFT|WIDE;
        if(dy<h*.4f&&Math.abs(dy-inset(h,w))<=23&&Math.abs(x-w*.5f)<=Math.min(23,w*.32f))return at&TOP|HIGH;
        return 0;}

    private final int uw,uh,fx,fy,x0,y0,w0,h0,mx,my,grip;private final int[] range;
    /** 가로 · 세로 배율 now, and the window's place. */
    int sx,sy,x,y;
    /** unit: the window at 100 %, {w, h}; range: {lowest x, lowest y, highest x, highest y} (FloatPanel.unit, range); from fx,fy %, the window
     *  w x h at x,y, in a sw x sh screen. */
    FloatResize(int[] unit,int[] range,int fx,int fy,int x,int y,int w,int h,int grip,int sw,int sh){
        uw=unit[0];uh=unit[1];this.range=range;this.fx=sx=fx;this.fy=sy=fy;x0=this.x=x;y0=this.y=y;w0=w;h0=h;this.grip=grip;
        mx=most(uw,fx,range[2],(grip&LEFT)!=0?x+w:sw-x);my=most(uh,fy,range[3],(grip&TOP)!=0?y+h:sh-y);}
    private static int px(int u,int p){return Math.max(1,Math.round(u*p/100f));}
    /** The largest % that stays on the screen; never under the one it has (past the screen already: only smaller). */
    private static int most(int u,int from,int most,int room){int p=Math.max(from,most);while(p>from&&px(u,p)>room)p--;return p;}
    int w(){return sx==fx?w0:px(uw,sx);}
    int h(){return sy==fy?h0:px(uh,sy);}
    /** Where a w x h window goes with the side (corner) opposite the grip where it was. */
    int left(int w){return (grip&LEFT)!=0?x0+w0-w:x0;}
    int top(int h){return (grip&TOP)!=0?y0+h0-h:y0;}
    /** The finger dx,dy from where it took the grip. */
    void to(float dx,float dy){
        if((grip&LEFT)!=0)dx=-dx;if((grip&TOP)!=0)dy=-dy;int lx=Math.min(fx,range[0]),ly=Math.min(fy,range[1]);
        if((grip&(WIDE|HIGH))==(WIDE|HIGH)){
            float f=1+(dx*w0+dy*h0)/((float)w0*w0+(float)h0*h0);
            f=Math.max(Math.max(lx/(float)fx,ly/(float)fy),Math.min(f,Math.min(mx/(float)fx,my/(float)fy)));
            sx=Math.round(fx*f);sy=Math.round(fy*f);}
        else if((grip&WIDE)!=0)sx=Math.max(lx,Math.min(mx,Math.round(fx+100*dx/uw)));
        else sy=Math.max(ly,Math.min(my,Math.round(fy+100*dy/uh)));
        x=left(w());y=top(h());}
}
