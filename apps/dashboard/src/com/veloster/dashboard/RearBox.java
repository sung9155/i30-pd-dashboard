package com.veloster.dashboard;

/** 후방 보기: the window's place, its three sizes and the whole screen, and its gestures (upstream RearPipPolicy, 97329c37). No Android: host-tested. */
final class RearBox {
    /** FULL: the picture over the whole screen, as the stock reverse view draws it (800x480, stretched, nothing cut off). */
    private static final int FULL=0;
    private static final int[] VIDEO_WIDTHS={280,360,480,FULL};
    private final int screenWidth,screenHeight;
    private final float scale;
    final int left,top,bar,border;
    int right,bottom,width,height,x,y;
    private int size;
    // Position within the available travel. A full size cycle must not drift away from a dragged position.
    private float anchorX=1,anchorY=1;
    private boolean tracking,dragging;
    private float downX,downY;
    private int fromX,fromY;

    RearBox(int w,int h){
        screenWidth=w;screenHeight=h;
        scale=Math.min(w/800f,h/480f);
        border=Math.max(1,Math.round(2*scale));
        bar=Math.round(40*scale);
        left=Math.round(10*scale);
        top=Math.round(52*h/480f)+left;
        layout();
    }
    boolean full(){return VIDEO_WIDTHS[size]==FULL;}
    private void layout(){
        if(full()){width=screenWidth;height=screenHeight;x=y=0;return;}   // the anchors wait for the next size
        int video=Math.round(VIDEO_WIDTHS[size]*scale);
        width=video+border*2;
        height=bar+Math.round(video*.6f)+border;
        right=Math.max(left,screenWidth-width-left);
        bottom=Math.max(top,screenHeight-height-left);
        x=left+Math.round(anchorX*(right-left));
        y=top+Math.round(anchorY*(bottom-top));
    }
    /** Size and place for the next window, "size,x,y"; what cannot be read or is out of range leaves it as it is. */
    String save(){return size+","+anchorX+","+anchorY;}
    void restore(String s){
        if(s==null)return;
        try{
            String[] v=s.split(",");int n=Integer.parseInt(v[0]);float ax=Float.parseFloat(v[1]),ay=Float.parseFloat(v[2]);
            if(n<0||n>=VIDEO_WIDTHS.length||!(ax>=0&&ax<=1&&ay>=0&&ay<=1))return;
            size=n;anchorX=ax;anchorY=ay;layout();
        }catch(RuntimeException e){/* not ours */}
    }
    String sizeLabel(){return (size+1)+" / "+VIDEO_WIDTHS.length;}
    void nextSize(){
        cancel();
        size=(size+1)%VIDEO_WIDTHS.length;
        layout();
    }
    void down(float rawX,float rawY){
        tracking=!full();dragging=false;   // whole screen: only its buttons do anything
        downX=rawX;downY=rawY;fromX=x;fromY=y;
    }
    void cancel(){tracking=false;}
    boolean move(float rawX,float rawY,int slop){
        if(!tracking)return false;
        int dx=Math.round(rawX-downX),dy=Math.round(rawY-downY);
        if(Math.abs(dx)>slop||Math.abs(dy)>slop)dragging=true;
        if(!dragging)return false;
        x=Math.max(left,Math.min(right,fromX+dx));
        y=Math.max(top,Math.min(bottom,fromY+dy));
        if(right>left)anchorX=(float)(x-left)/(right-left);
        if(bottom>top)anchorY=(float)(y-top)/(bottom-top);
        return true;
    }
    boolean finishTap(){
        boolean tap=tracking&&!dragging;
        cancel();
        return tap;
    }
}
