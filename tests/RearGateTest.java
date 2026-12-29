package com.veloster.dashboard;

/** 후방 보기: when the window may hold the camera (both MOVING values), what is known of the picture, and the window's place and gestures. */
public final class RearGateTest {
    static int checks;
    static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static final int U=RearGate.UNKNOWN;
    static RearGate.Stock stock(int variant,int reverse,int front,int rear,int call){RearGate.Stock s=new RearGate.Stock();s.variant=variant;s.reverse=reverse;s.front=front;s.rear=rear;s.call=call;return s;}
    static String at(boolean moving,float kmh,char lever){return RearGate.blocked(moving,stock(0,0,0,0,0),0,U,-1,kmh,lever);}
    public static void main(String[] a){
        check(RearGate.MOVING,"the owner's choice, 12-28");
        // every stock answer, and not answered: only all-known, all-no and a single rear camera lets it through; the same moving or not
        int[] three={U,0,1};
        for(boolean moving:new boolean[]{false,true}){
            for(int v:new int[]{U,0,1,2,3,7})for(int r:three)for(int f:three)for(int w:three)for(int c:three){
                String no=RearGate.blocked(moving,stock(v,r,f,w,c),0,U,-1,0,'P');
                check((no==null)==(v==0&&r==0&&f==0&&w==0&&c==0),"variant "+v+" reverse "+r+" front "+f+" rear "+w+" call "+c+": "+no);
                if(r==1)check(no==RearGate.REVERSE,"reverse is named first");}
            check(RearGate.blocked(moving,new RearGate.Stock(),0,U,-1,0,'P')!=null,"nothing answered: not opened");
            // our own signals: R from the lever or the micom, any stock view, and the time the stock app keeps the camera after one
            for(float kmh:new float[]{0,5,Float.NaN}){
                check(RearGate.REVERSE==at(moving,kmh,'R'),"R on the lever");
                check(RearGate.REVERSE==RearGate.blocked(moving,stock(0,0,0,0,0),0,7,-1,kmh,'P'),"R from the micom");}
            for(int view=-1;view<8;view++)check((RearGate.blocked(moving,stock(0,0,0,0,0),view,0,-1,0,'P')==null)==(view==0),"stock view "+view);
            for(long ago:new long[]{0,3000,3999})check(RearGate.SOON==RearGate.blocked(moving,stock(0,0,0,0,0),0,0,ago,0,'P'),"just after a stock view");
            check(RearGate.blocked(moving,stock(0,0,0,0,0),0,0,4000,0,'P')==null,"and then again");
        }
        // standing still only: speed 0 known, and P or N
        for(char l:new char[]{'P','N','D','R',0})for(float k:new float[]{0,0.5f,1,60,Float.NaN})
            check((at(false,k,l)==null)==(k==0&&(l=='P'||l=='N')),"stopped only: "+k+" km/h, lever "+(int)l);
        // moving too: any known speed in any known gear but R; a manual's clutch down too; a lost signal closes
        for(char l:new char[]{'P','N','D','R','?',0})for(float k:new float[]{0,1,9.9f,10,60,200,Float.NaN})
            check((at(true,k,l)==null)==(k>=0&&(l=='P'||l=='N'||l=='D'||l=='?')),"moving too: "+k+" km/h, lever "+(int)l);
        check(at(true,Float.NaN,'D')==RearGate.SILENT&&at(true,30,(char)0)==RearGate.SILENT,"their reasons");
        check(at(false,0,'?')==RearGate.STILL,"standing still only: a manual's clutch down closes");
        // a manual, slow, the clutch down: open and stays open; R by any of its signals closes as in D
        for(float k:new float[]{0,3,9.9f}){
            check(at(true,k,'?')==null&&RearGate.blocked(true,0,U,-1,k,'?')==null,"the clutch closes nothing, "+k);
            check(RearGate.blocked(true,stock(0,1,0,0,0),0,U,-1,k,'?')==RearGate.REVERSE&&RearGate.blocked(true,stock(0,0,0,0,0),0,7,-1,k,'?')==RearGate.REVERSE
                &&RearGate.blocked(true,stock(0,0,0,0,0),1,U,-1,k,'?')==RearGate.STOCK&&RearGate.blocked(true,stock(0,0,0,0,1),0,U,-1,k,'?')==RearGate.CALL,"clutch down, then R, "+k);}
        // open in D, straight to R: whichever of the signals is first, the others still at D and moving
        for(float k:new float[]{0,3,60}){
            check(at(true,k,'D')==null&&at(true,k,'R')==RearGate.REVERSE,"D, then R on the lever, "+k);
            check(RearGate.blocked(true,stock(0,0,0,0,0),0,7,-1,k,'D')==RearGate.REVERSE,"D, then R from the micom, "+k);
            check(RearGate.blocked(true,stock(0,1,0,0,0),0,5,-1,k,'D')==RearGate.REVERSE,"D, then R from the stock service, "+k);
            check(RearGate.blocked(true,stock(0,0,0,0,0),1,5,-1,k,'D')==RearGate.STOCK,"D, then the stock view, "+k);
            check(RearGate.blocked(true,stock(0,0,0,0,1),0,5,-1,k,'D')==RearGate.CALL,"a call in D, "+k);}
        check(RearGate.fresh(3099,100,0)&&!RearGate.fresh(3100,100,0),"no first frame in 3 s");
        check(RearGate.fresh(9049,100,8200)&&!RearGate.fresh(9050,100,8200)&&!RearGate.fresh(8000,100,8200),"the picture stood still");
        for(int[] s:new int[][]{{800,480},{1024,600},{480,320}})sizes(s[0],s[1]);
        gestures();kept();
        System.out.println("PASS: "+checks+" rear view checks");
    }
    static void sizes(int w,int h){
        RearBox b=new RearBox(w,h);float k=Math.min(w/800f,h/480f);
        for(int i=0;i<9;i++){
            if(i%4==3){check(b.full()&&b.x==0&&b.y==0&&b.width==w&&b.height==h,"the whole screen");b.nextSize();continue;}
            int video=Math.round(new int[]{280,360,480}[i%4]*k);check(!b.full(),"a window");
            check(b.width-2*b.border==video&&b.height-b.bar-b.border==Math.round(video*.6f)&&b.sizeLabel().equals(i%4+1+" / 4"),"size "+i);
            check(b.x==b.right&&b.y==b.bottom&&b.x+b.width<w&&b.y+b.height<h&&b.y>52*h/480,"in the corner, under the header");b.nextSize();}
        while(b.full()||!b.sizeLabel().startsWith("1"))b.nextSize();
        b.down(100,100);check(b.move(-10000,-10000,8)&&!b.finishTap(),"a drag");
        for(int i=0;i<3;i++){check(b.x==b.left&&b.y==b.top,"stays in its corner at every size");b.nextSize();}
        b.down(0,0);b.move(57,46,8);b.finishTap();int x=b.x,y=b.y;for(int i=0;i<40;i++)b.nextSize();check(b.x==x&&b.y==y,"the sizes do not move a dragged window");
    }
    /** The next window opens at the last size and place; anything unreadable: the first size in the corner. */
    static void kept(){
        RearBox b=new RearBox(800,480);b.nextSize();b.down(0,0);b.move(-120,-60,8);b.finishTap();
        RearBox n=new RearBox(800,480);n.restore(b.save());
        check(n.sizeLabel().equals("2 / 4")&&n.x==b.x&&n.y==b.y&&n.width==b.width&&n.height==b.height&&n.x<n.right,"size and place kept: "+b.save());
        n.nextSize();check(n.sizeLabel().equals("3 / 4"),"and steps on from there");
        n.nextSize();n.down(400,200);check(n.full()&&!n.move(100,100,8)&&!n.finishTap(),"whole screen: no drag, and a touch closes nothing");
        RearBox m=new RearBox(800,480);m.restore(n.save());check(m.full()&&m.width==800&&m.height==480,"the whole screen kept");
        m.nextSize();check(!m.full()&&m.width<n.width&&m.x<m.right,"smaller again, where it was");
        for(String s:new String[]{null,"","1","1,0.5","4,0,0","-1,0,0","1,NaN,0","1,0,1.1","1,-0.1,0","a,b,c"}){
            RearBox d=new RearBox(800,480);d.restore(s);check(d.save().equals("0,1.0,1.0")&&d.x==d.right&&d.y==d.bottom,"not taken: "+s);}
    }
    static void gestures(){
        RearBox b=new RearBox(800,480);
        b.down(50,50);check(!b.move(54,45,8)&&b.finishTap()&&!b.finishTap(),"a tap closes, once");
        b.down(50,50);check(b.move(85,50,8)&&b.move(50,50,8)&&!b.finishTap(),"a drag back to its start is no tap");
        b.down(50,50);b.cancel();check(!b.move(90,50,8)&&!b.finishTap(),"a second finger");
        b.down(50,50);b.nextSize();check(!b.finishTap(),"a size step drops the tap");
    }
}
