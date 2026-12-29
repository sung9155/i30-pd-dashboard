// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

/**
 * Where the floating window stands: its saved place (one per shape, count and size, as FloatService has kept it since the window
 * could be dragged) and what keeps it on the screen. The real window and 설정 → 플로팅 → 실제 크기로 보기 both go through here.
 * An instance is that view: the window on now, a finger's drag of it, and the bar of buttons, which keeps clear of the window.
 * No Android: tested (FloatPlaceTest).
 */
public final class FloatPlace {
    /** The preferences (pit_vehicle_ui). */
    public interface Store{int get(String key,int none);void put(String keyX,int x,String keyY,int y);}
    public static final int SW=800,SH=480;
    private static String key(int shape,int n,int size){return shape+"_"+n+"_"+size+(FloatPanel.round()?"_r":"");}
    /** v, moved so that a window w long lies within a screen sw long. */
    public static int inside(int v,int w,int sw){return Math.max(0,Math.min(sw-w,v));}
    /** {x, y} of this window: where it was left, else its shape's own corner; a place kept from a smaller window is brought back on screen. */
    public static int[] load(Store s,int shape,int n,int size){String at=key(shape,n,size);
        return new int[]{inside(s.get("float_x_"+at,FloatPanel.defaultX(shape,n,size)),FloatPanel.outW(shape,n,size),SW),
                         inside(s.get("float_y_"+at,FloatPanel.defaultY(shape,n,size)),FloatPanel.outH(shape,n,size),SH)};}
    public static void save(Store s,int shape,int n,int size,int x,int y){String at=key(shape,n,size);s.put("float_x_"+at,x,"float_y_"+at,y);}

    // ---- 실제 크기로 보기 ------------------------------------------------------------------------------------------
    /** The side shown: the map's, and the car's day / night the window is drawn for. Only this view's. */
    public boolean night;
    public int x,y,w,h,shape;
    private int n,size,x0,y0,corner;private float px,py;private boolean held,moved;private String shown="";
    /** How far a finger goes before it moves the window (as on the real one). */
    static final int SLOP=12;
    public void open(boolean night){this.night=night;held=moved=false;shown="";corner=0;}
    /** Follows the window as it is set now (배율 here, anything from the phone); its saved place is read only when it became another. */
    public void sync(Store s){
        int f=FloatPanel.shape==FloatPanel.OFF?FloatPanel.lastShape:FloatPanel.shape,c=FloatPanel.count,z=FloatPanel.size,ow=FloatPanel.outW(f,c,z),oh=FloatPanel.outH(f,c,z);
        String k=key(f,c,z)+" "+ow+" "+oh;if(k.equals(shown))return;
        shown=k;shape=f;n=c;size=z;w=ow;h=oh;held=moved=false;int[] p=load(s,f,c,z);x=p[0];y=p[1];clear();}
    /** A finger down at px, py: true when it has the window (a thin one is taken 10 px around it too). */
    public boolean down(float px,float py){moved=false;this.px=px;this.py=py;x0=x;y0=y;return held=px>=x-10&&px<x+w+10&&py>=y-10&&py<y+h+10;}
    /** True: it moved. */
    public boolean move(float qx,float qy){
        float dx=qx-px,dy=qy-py;if(!held||!moved&&Math.abs(dx)+Math.abs(dy)<SLOP)return false;
        moved=true;x=inside(x0+(int)dx,w,SW);y=inside(y0+(int)dy,h,SH);return true;}
    /** Let go: a window that was moved stays, saved as its place. */
    public void up(Store s){if(held&&moved){save(s,shape,n,size,x,y);clear();}held=moved=false;}
    /** The finger was taken away (another finger, the screen left): back where it was. */
    public void cancel(){if(held&&moved){x=x0;y=y0;}held=moved=false;}
    /** The window is following a finger: no bar then. */
    public boolean dragging(){return held&&moved;}

    /** The buttons. */
    public static final int NONE=-1,MINUS=0,PLUS=1,DAY=2,NIGHT=3,CLOSE=4;
    public static final int BAR_W=508,BAR_H=78,M=8;
    /** The bar goes to the corner where it hides least of the window, and stays while that one is as good as any. */
    private void clear(){int best=corner;for(int i=0;i<4;i++)if(hides(i)<hides(best))best=i;corner=best;}
    int hides(int c){int l=barL(c),t=barT(c);return Math.max(0,Math.min(l+BAR_W,x+w)-Math.max(l,x))*Math.max(0,Math.min(t+BAR_H,y+h)-Math.max(t,y));}
    private static int barL(int c){return (c&1)==0?M:SW-M-BAR_W;}
    private static int barT(int c){return c<2?SH-M-BAR_H:M;}
    public int barL(){return barL(corner);}
    public int barT(){return barT(corner);}
    private static final int[][] KEYS={{8,64},{200,64},{274,64},{340,64},{414,86}};
    /** Button i's box, {l, t, r, b}; the bar's 18 px under them are a line of words. */
    public float[] box(int i){float l=barL()+KEYS[i][0],t=barT()+8;return new float[]{l,t,l+KEYS[i][1],t+46};}
    public boolean onBar(float px,float py){int l=barL(),t=barT();return px>=l&&px<l+BAR_W&&py>=t&&py<t+BAR_H;}
    public int button(float px,float py){for(int i=0;i<KEYS.length;i++){float[] b=box(i);if(px>=b[0]&&px<b[2]&&py>=b[1]&&py<b[3])return i;}return NONE;}
    /** Why the window did not change with 낮 / 밤, or that it is switched off; null: nothing to say (a UiText phrase). */
    public String note(){
        if(FloatPanel.shape==FloatPanel.OFF)return "플로팅 창이 꺼져 있음";
        if(night==DayNight.HOLD.night)return null;
        if(FloatPanel.round(shape))return "원형 게이지는 테마 색";
        if(FloatPanel.skin<0)return "창 색은 계기판을 따름";
        return FloatPanel.dn==DayNight.AUTO||(FloatPanel.dn==DayNight.NIGHT)==night?null:FloatPanel.dn==DayNight.NIGHT?"창 색은 밤 색감으로 고정됨":"창 색은 낮 색감으로 고정됨";}
}
