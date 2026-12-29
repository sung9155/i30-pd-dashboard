package com.veloster.vehicle;

import android.graphics.*;

/** A 카오디오 front panel in the phone's own shape (owner 12-26): the same six decks, their materials and keys (CarAudioFace), stacked for a
 *  standing phone and widened for a lying one, W x H car px. Never made in the car.
 *  The phone hears no sound and cannot turn the car's volume: no knob, and what was the analyser shows the track or the car, picked on
 *  this phone (CarAudioCluster.PHONE). SONG, the first: album, length, time left. BARS: the rpm, a
 *  column every 1/32 of the scale; MIRROR: the pedal's last 3 s, about the middle line; NEEDLE: rpm and boost (or throttle). The
 *  speed, the gear and the rpm stand in that window; nothing else of the car does. */
final class CarAudioPhone extends CarAudioFace {
    // no initialisers here: layout() runs in the parent's constructor
    private int W,H;
    /** The track's window, the car's window {l,t,r,b}; one: they are one window, the deck's. */
    int[] T,S;private boolean one;private int[] glass;
    /** In S: the readouts and the scope. */
    int[] D,G;private float bw;private int rows,cell,base;
    private float max,red,top;private boolean turbo;private float at;
    private Bitmap lit;
    /** Of the one last drawn: PageCeremony's light. */
    static int[] scope;
    /** Read by layout() while the parent's constructor runs (UI thread). */
    private static CarAudioCluster from;

    CarAudioPhone(long key,int deck,int mode,boolean night,boolean theme,boolean en,CarAudioCluster a){super(hold(key,a),deck,mode,night,theme,false,en);}
    private static long hold(long key,CarAudioCluster a){from=a;return key;}
    @Override boolean fits(CarAudioCluster a){
        return W==Math.round(800+ex)&&H==Math.round(428+ey)&&at==px&&max==a.prof.maxRpm&&red==a.prof.redline&&top==a.boostTop()&&turbo==a.turbo&&(panel==null||!stale(panel,W,H));}
    @Override void drop(){super.drop();lit=recycle(lit);}
    @Override int in(){return Math.round(pad[2]*.42f);}
    private boolean up(){return H>W;}
    /** The readouts in a row over the scope; else in a column left of it: a wide window. */
    private boolean row(){return up()||one&&glass[2]-glass[0]<420&&glass[3]-glass[1]>=310;}

    // ---- places ----
    @Override void layout(){
        W=Math.round(800+ex);H=Math.round(428+ey);at=px;max=from.prof.maxRpm;red=from.prof.redline;top=from.boostTop();turbo=from.turbo;from=null;
        if(up())standing();else lying();
        if(pad!=null)mark=Math.min(mark,pad[2]*.0095f);
        int in=up()?14:12;
        if(row()){int h=Math.min(104,Math.max(78,(S[3]-S[1])/4));D=new int[]{S[0]+in,S[1]+6,S[2]-in,S[1]+h};G=new int[]{S[0]+in,D[3]+8,S[2]-in,S[3]-8};}
        else{int w=deck==TWIN||deck==DIAL?132:166;D=new int[]{S[0]+in,S[1]+4,S[0]+in+w,S[3]-6};G=new int[]{D[2]+16,S[1]+8,S[2]-in,S[3]-6};}
        bw=(G[2]-G[0])/32f;base=G[3]-22;int h=base-G[1];cell=deck==AMBER?15:deck==BLUE?13:deck==DIAL?11:12;rows=Math.max(8,h/cell);cell=h/rows;
    }
    /** Three keys in a row over l to r, the middle one mid wide. */
    private static int[][] three(int l,int r,int t,int b,int mid,int gap,int i,int j,int k){int s=(r-l-mid-2*gap)/2;return new int[][]{{l,t,l+s,b,i},{l+s+gap,t,r-s-gap,b,j},{r-s,t,r,b,k}};}
    private static int[][] join(int[][] a,int[][] b){int[][] o=java.util.Arrays.copyOf(a,a.length+b.length);System.arraycopy(b,0,o,a.length,b.length);return o;}
    private void standing(){
        mark=1.7f;word=25;
        int t=Math.max(100,Math.min(170,Math.round(H*.16f))),f=64,foot=H-28;   // the track keys under the thumb, the deck's own over them
        if(deck==TWIN||deck==DIAL&&H<780){   // a big dial, the deck's keys left of it (DIAL: on a 4:3 tablet, too short for the dial under them)
            int q=Math.min(150,Math.round(H*.17f)),y=foot-q-4,h=Math.min(76,(2*q-32)/3),g=(2*q-3*h)/2;pad=new int[]{W-26-q,y,q};
            keys=new int[3][];for(int i=0;i<3;i++)keys[i]=new int[]{26,y-q+i*(h+g),W-2*q-52,y-q+i*(h+g)+h,DISP+i};
            one=true;glass=new int[]{26,26,W-26,y-q-30};T=new int[]{glass[0]+6,glass[1]+4,glass[2]-6,glass[1]+136};S=new int[]{glass[0]+6,T[3]+4,glass[2]-6,glass[3]-4};return;}
        switch(deck){
            case SILVER:{int k=foot-t,q=k-16-f;T=new int[]{26,q-20-134,W-26,q-20};S=new int[]{26,24,W-26,T[1]-44};
                keys=join(three(22,W-22,k,foot,190,12,PREV,PLAY,NEXT),three(22,W-22,q,q+f,156,12,DISP,LIGHT,DECK));break;}
            case DIAL:{int q=Math.min(186,(H-528)/2),y=foot-q,k=y-q-22-f;pad=new int[]{W/2,y,q};
                keys=three(24,W-24,k,k+f,156,12,DISP,LIGHT,DECK);
                one=true;glass=new int[]{26,26,W-26,k-22};T=new int[]{glass[0]+6,glass[1]+4,glass[2]-6,glass[1]+132};S=new int[]{glass[0]+6,T[3],glass[2]-6,glass[3]-4};break;}
            case BLUE:{int k=foot-t,q=k-16-f;keys=join(three(30,W-30,k,foot,196,14,PREV,PLAY,NEXT),three(30,W-30,q,q+f,150,14,DISP,LIGHT,DECK));
                one=true;glass=new int[]{38,36,W-38,q-32};T=new int[]{glass[0]+8,glass[1]+6,glass[2]-8,glass[1]+142};S=new int[]{glass[0]+8,T[3]+4,glass[2]-8,glass[3]-6};break;}
            case WALNUT:{int k=foot-t,q=k-16-f;T=new int[]{48,q-22-130,W-48,q-22};S=new int[]{48,22,W-48,T[1]-24};
                keys=join(new int[][]{{44,k,250,foot,PLAY},{262,k,371,foot,PREV},{383,k,W-44,foot,NEXT}},three(44,W-44,q,q+f,142,12,DISP,LIGHT,DECK));break;}
            default:{int k=foot-t,q=k-14-f;T=new int[]{26,26,W-26,160};S=new int[]{26,180,W-26,q-22};
                keys=join(three(22,W-22,k,foot,156,12,PREV,PLAY,NEXT),three(22,W-22,q,q+f,156,12,DISP,LIGHT,DECK));}
        }
    }
    private void lying(){
        mark=1.2f;word=22;
        switch(deck){
            case SILVER:{int u=H-172;S=new int[]{24,20,W-24,u-22};T=new int[]{354,u+20,W-24,H-24};
                keys=join(three(20,328,u+16,H-92,116,8,PREV,PLAY,NEXT),three(20,328,H-82,H-20,96,8,DISP,LIGHT,DECK));break;}
            case TWIN:{boolean s=W<840;int q=s?106:112,y=H/2,kw=s?108:134;pad=new int[]{W-24-q,y,q};keys=new int[3][];int h=92,g=20,k=y-(3*h+2*g)/2;for(int i=0;i<3;i++)keys[i]=new int[]{24,k+i*(h+g),24+kw,k+i*(h+g)+h,DISP+i};
                one=true;glass=new int[]{52+kw,26,W-2*q-(s?44:54),H-26};break;}
            case DIAL:{int q=(H-76)/2;q=Math.min(q,168);pad=new int[]{26+q,H/2,q};int l=2*q+58;keys=three(l-6,W-20,H-84,H-20,(W-l-46)/3,10,DISP,LIGHT,DECK);
                one=true;glass=new int[]{l,24,W-26,H-108};break;}
            case BLUE:{int l=36,r=W-36,m=l+(r-l)*56/100;keys=join(three(l,m-12,H-100,H-24,(m-12-l)*2/5,10,PREV,PLAY,NEXT),three(m+12,r,H-100,H-24,(r-m-32)/3,10,DISP,LIGHT,DECK));
                one=true;glass=new int[]{42,30,W-42,H-126};break;}
            case WALNUT:{int u=H-176;S=new int[]{48,20,W-48,u-8};T=new int[]{374,u+18,W-48,H-24};
                keys=join(new int[][]{{44,u+12,182,H-92,PLAY},{190,u+12,265,H-92,PREV},{273,u+12,348,H-92,NEXT}},three(44,348,H-82,H-20,96,8,DISP,LIGHT,DECK));break;}
            default:{int b=(H-40-3*10)/5;T=new int[]{256,24,W-24,128};S=new int[]{256,146,W-24,H-22};
                int y1=20+b*3/2,y2=y1+10+b*5/4;keys=new int[][]{{20,20,232,y1,PLAY},{20,y1+10,121,y2,PREV},{131,y1+10,232,y2,NEXT},{20,y2+10,121,y2+10+(H-30-y2-10)/2,DISP},{131,y2+10,232,y2+10+(H-30-y2-10)/2,LIGHT},{20,y2+20+(H-30-y2-10)/2,232,H-20,DECK}};}
        }
        if(one){int h=deck==BLUE?92:104;T=new int[]{glass[0]+6,glass[1]+2,glass[2]-6,glass[1]+h};S=new int[]{glass[0]+6,T[3]+4,glass[2]-6,glass[3]-4};}
    }

    // ---- the panel ----
    @Override void bake(){
        Bitmap b=sheet(W,H,true);Canvas c=on(b);c.drawColor(0xff08090a);
        int silver=night?0xff50555a:0xffc3c8cc,black=night?0xff15171a:0xff24272b,gun=night?0xff24282d:0xff454b52,cream=night?0xff4b463d:0xffd9cfbc,dark=night?0xff141313:0xff232120;
        switch(deck){
            case SILVER:{int m=S[3]+(up()?20:14);   // two units, one on the other
                plate(c,4,3,W-4,m,10,silver,1);plate(c,4,m+7,W-4,H-4,10,silver,1);
                glass(c,S,0xff0d1417,0xff04080a,silver);glass(c,T,0xff0d1417,0xff04080a,silver);break;}
            case TWIN:plate(c,4,3,W-4,H-4,up()?26:16,black,0);
                p.setShader(new LinearGradient(0,4,0,220,0x2affffff,0x03ffffff,Shader.TileMode.CLAMP));p.setColor(0xff000000);r.set(6,5,W-6,190);c.drawRoundRect(r,up()?24:14,up()?24:14,p);p.setShader(null);
                p.setColor(night?0xff3b4046:0xff9aa1a8);c.drawRect(24,H-14,W-24,H-12,p);
                glass(c,glass,0xff0b0c0e,0xff020303,black);break;
            case DIAL:plate(c,4,3,W-4,H-4,22,gun,1);glass(c,glass,0xff0b1015,0xff030507,gun);break;
            case BLUE:plate(c,4,3,W-4,H-4,30,silver,1);rim(c,18,16,W-18,glass[3]+18,22,2,night?0x55000000:0x55ffffff);
                glass(c,glass,theme?shade(thAcc,night?.40f:1.05f):night?0xff0c2f86:0xff4fa4f4,theme?shade(thAcc,night?.22f:.85f):night?0xff061c5c:0xff2f86e6,silver);break;
            case WALNUT:wood(c,0,0,32,H);wood(c,W-32,0,W,H);plate(c,32,3,W-32,H-4,4,cream,1);
                glass(c,S,theme?shade(thAcc,.17f):0xff0b1c3f,theme?shade(thAcc,.08f):0xff040c1e,cream);
                glass(c,T,theme?shade(thAcc,.11f):0xff0a1428,theme?shade(thAcc,.05f):0xff040914,cream);break;
            default:plate(c,4,3,W-4,H-4,8,dark,0);
                for(int i=0;i<4;i++){p.setColor(0xff050505);c.drawCircle(i%2==0?12:W-12,i<2?12:H-12,3,p);}
                glass(c,T,0xff150a02,0xff080401,dark);glass(c,S,0xff100802,0xff060301,dark);
        }
        for(int[] k:keys)bakeKey(c,k);
        if(pad!=null)bakePad(c);
        if(mode==NEEDLE)for(int i=0;i<needles();i++)dialFace(c,i);
        else if(mode!=SONG){
            for(int i=0;i<32;i++)column(c,G[0]+i*bw,i,false);
            if(mode==BARS)for(int k=1;k<max/1000;k++)text(c,""+k,G[0]+32*bw*k*1000/max,G[3]-2,17,k*1000>=red?hot():alpha(lamp,200),C,B);
            else{text(c,t("가속 페달"),G[0],G[3]-2,17,alpha(lamp,200),L,B);}
            lit=sheet(32*bw,rows*cell,false);Canvas l=on(lit);l.translate(-G[0],-(base-rows*cell));for(int i=0;i<32;i++)column(l,G[0]+i*bw,i,true);
        }
        panel=b;
    }
    private void glass(Canvas c,int[] q,int a,int b,int bezel){window(c,q[0],q[1],q[2],q[3],deck==BLUE?16:8,a,b,bezel);}
    /** Column i of the scope: BARS rises with the rpm it stands for, red from the red line; MIRROR all of it. */
    private int height(int i){return mode==MIRROR?rows:Math.max(2,Math.round(rows*(.3f+.7f*(float)Math.pow(i/31f,1.3))));}
    private void column(Canvas c,float x,int i,boolean on){
        float gx=deck==BLUE?1.5f:deck==AMBER?4:2,gy=deck==AMBER?4:deck==BLUE?2:3;boolean hot=mode==BARS&&(i+.5f)/32*max>=red;p.setStyle(Paint.Style.FILL);
        for(int j=0;j<height(i);j++){float y=base-(j+1)*cell,f=mode==MIRROR?Math.abs(j+.5f-rows/2f)/(rows/2f):(float)i/31;
            int k=hot?hot():deck==DIAL?mix(0xffffffff,lamp,f*.55f):mode==MIRROR&&f>.8f&&(deck==AMBER||deck==SILVER)?deck==AMBER?hot():0xffffb65c:lamp;
            p.setColor(on?k:alpha(k,deck==BLUE?34:30));
            if(deck==AMBER){r.set(x+gx/2,y+gy/2,x+bw-gx/2,y+cell-gy/2);c.drawRoundRect(r,3,3,p);}else c.drawRect(x+gx/2,y+gy/2,x+bw-gx/2,y+cell-gy/2,p);}
    }
    /** Of the lit columns, l to rr and up from the base b0 to b1 cells (car px of the scope). */
    private void show(Canvas c,int i0,int i1,int up0,int up1){
        float x=G[0]+i0*bw,y=base-up1*cell,w=(i1-i0)*bw,h=(up1-up0)*cell;if(w<=0||h<=0)return;
        from0.set(Math.round((x-G[0])*at),Math.round((y-(base-rows*cell))*at),Math.round((x-G[0]+w)*at),Math.round((y-(base-rows*cell)+h)*at));r.set(x,y,x+w,y+h);c.drawBitmap(lit,from0,r,smooth);
    }
    private final Rect from0=new Rect();private final Paint smooth=new Paint(Paint.FILTER_BITMAP_FLAG);

    // ---- the two needles: rpm, boost or throttle ----
    private boolean stacked(){float h=G[3]-G[1];return h>=200&&G[2]-G[0]>=225&&h>(G[2]-G[0])*.68f;}
    /** One needle only, the rpm: no room for two. */
    private boolean single(){return !stacked()&&G[2]-G[0]<470;}
    int needles(){return single()?1:2;}
    /** Meter i's box {l, t, w, h}. */
    float[] meter(int i){float w=G[2]-G[0],h=G[3]-G[1];return single()?new float[]{G[0],G[1],w,h}:stacked()?new float[]{G[0],G[1]+i*(h+6)/2,w,(h-6)/2}:new float[]{G[0]+i*(w+8)/2,G[1],(w-8)/2,h};}
    /** Its half angle, pivot and radius. */
    float[] arc(float[] m){
        boolean deep=m[3]>m[2]*.72f;float half=deep?62:48,s=(float)Math.sin(Math.toRadians(half));
        float q=deep?Math.min((m[2]/2-8)/s,m[3]-62):Math.min((m[2]/2-12)/s,m[3]*1.1f);return new float[]{half,m[0]+m[2]/2,deep?m[1]+(m[3]-q-52)/2+q:m[1]+10+q,q,deep?1:0};}
    private int marks(int i){return i==0?Math.round(max/1000):turbo?Math.round(top/.5f):5;}
    private String mark(int i,int k){return i==0?""+k:turbo?Fmt.f("%.1f",k*.5f):""+k*20;}
    private boolean hot(int i,float f){return i==0?f*max>=red-1:turbo&&f>=.75f;}
    private void dialFace(Canvas c,int i){
        float[] m=meter(i),q=arc(m);float h=q[0];int col=dialInk();
        if(deck==WALNUT){float gx=q[1],gy=q[4]>0?q[2]:m[1]+m[3]+10;p.setShader(new RadialGradient(gx,gy,m[2]*.62f,theme?alpha(shade(thAcc,.7f),190):0xd22f6fe0,0x00081a40,Shader.TileMode.CLAMP));p.setColor(0xff000000);c.drawRect(m[0],m[1],m[0]+m[2],m[1]+m[3],p);p.setShader(null);}
        int n=marks(i)*(marks(i)>6?2:5);float hs=i==0?red/max:turbo?.75f:1;
        r.set(q[1]-q[3],q[2]-q[3],q[1]+q[3],q[2]+q[3]);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.5f);p.setColor(col);c.drawArc(r,-90-h,2*h*hs,false,p);
        if(hs<1){p.setStrokeWidth(6);p.setColor(hot());c.drawArc(r,-90-h+2*h*hs,2*h*(1-hs),false,p);}p.setStyle(Paint.Style.FILL);
        for(int k=0;k<=n;k++){float f=(float)k/n,a=-h+2*h*f;boolean big=k*marks(i)%n==0;line(c,px(q[1],q[3],a),py(q[2],q[3],a),px(q[1],q[3]-(big?16:9),a),py(q[2],q[3]-(big?16:9),a),big?3.5f:1.5f,hot(i,f)?hot():col);}
        for(int k=0;k<=marks(i);k++)number(c,i,k,q,false);
        boolean wide=m[2]>260;String s=i==0?wide?"RPM ×1000":"RPM":t(turbo?"부스트":"스로틀")+(wide?turbo?" bar":" %":"");   // narrow: the needle needs the room
        if(q[4]==0)text(c,s,m[0]+8,m[1]+m[3]-6,17,alpha(col,215),L,B);
    }
    private void number(Canvas c,int i,int k,float[] q,boolean over){
        float f=(float)k/marks(i),a=-q[0]+2*q[0]*f,d=q[3]-33,x=px(q[1],d,a),y=py(q[2],d,a)+7;
        if(over)edge(c,mark(i,k),x,y,20,4,deck==BLUE?theme?shade(thAcc,night?.33f:.95f):night?0xff092668:0xff3b92ec:0xff060a10,B);
        text(c,mark(i,k),x,y,20,hot(i,f)?hot():dialInk(),C,B);
    }
    private void needle(Canvas c,int i,CarAudioCluster u){
        float[] m=meter(i),q=arc(m);float a=-q[0]+2*q[0]*(i==0?u.rms:u.peak).value(),e=q[3]-5,dx=px(0,1,a),dy=py(0,1,a),foot=Math.max(0,(q[2]-(m[1]+m[3]))/-dy);
        int col=deck==BLUE?night?0xffffffff:0xff07143a:deck==AMBER?0xffffd9a8:0xffffffff;
        line(c,q[1]+dx*foot+2,q[2]+dy*foot+2,q[1]+dx*e+2,q[2]+dy*e+2,4,0x66000000);line(c,q[1]+dx*foot,q[2]+dy*foot,q[1]+dx*e,q[2]+dy*e,4,col);
        for(int k=0;k<=marks(i);k++){float b=-q[0]+2*q[0]*k/marks(i),d=q[3]-33;if(passes(dx,dy,2,px(0,d,b),py(0,d,b),14,10))number(c,i,k,q,true);}
        String s=i==0?fmt("%.0f",RpmText.step(u.v(0))):turbo?fmt("%.1f",u.v(Telemetry.BOOST))+" bar":fmt("%.0f",u.v(9))+" %";
        if(q[4]>0){dot(c,q[1],q[2],10,shade(col,.55f));dot(c,q[1],q[2],5.5f,col);text(c,i==0?s+" rpm":t(turbo?"부스트":"스로틀")+" "+s,q[1],q[2]+44,24,dialInk(),C,B);}
        else text(c,s,m[0]+m[2]-8,m[1]+m[3]-6,20,dialInk(),R,B);
    }

    // ---- what moves ----
    private boolean tube(){return deck==SILVER||deck==BLUE||deck==AMBER;}
    /** A number in the deck's own figures, right edge or left edge x. */
    private void figure(Canvas c,String s,float x,float y,float h,boolean left){
        if(tube()&&!"—".equals(s))seg7(c,s,x,y-h,h,ink,alpha(ink,20),left);else text(c,s,x,y,h*1.36f,ink,left?L:R,deck==DIAL||deck==TWIN?TachoCluster.light():B);}
    /** The speed, the gear, the rpm: in a row over the scope, or in a column left of it. */
    private void car(Canvas c,CarAudioCluster u){
        String v=fmt("%.0f",u.v(7)),g=u.gear(),n=fmt("%.0f",RpmText.step(u.v(0)));boolean m=manualGate(g);String d=m?g.substring(1):g;int dim=alpha(ink,deck==BLUE?235:205);
        if(row()){float b=D[3]-26,h=Math.min(Math.min(56,(D[2]-D[0])*.145f),b-D[1]-4);
            float sw=tube()?seg7W("888",h):width("888",h*1.36f,B);figure(c,v,D[0]+sw,b,h,false);text(c,"km/h",D[0]+sw,D[3]-2,18,dim,R,B);
            float x=(D[0]+sw+D[2]-(tube()?seg7W("8888",h*.62f):width("8888",h*.62f*1.36f,B)))/2;text(c,d,x,b,h*1.36f,ink,C,B);text(c,m?"M":"GEAR",x,D[3]-2,18,dim,C,B);
            figure(c,n,D[2],b,h*.62f,false);text(c,"rpm",D[2],D[3]-2,18,dim,R,B);
        }else{float a=D[3]-D[1],h=Math.min(64,a*.32f),b=D[1]+h+6;figure(c,v,D[2],b,h,false);text(c,"km/h",D[2],b+20,17,dim,R,B);
            float h2=Math.min(44,a*.24f),b2=Math.min(D[3]-22,b+34+h2);text(c,d,D[2],b2,h2*1.36f,ink,R,B);text(c,m?"M":"GEAR",D[2],b2+20,17,dim,R,B);}   // no rpm number: the scope beside it is the rpm
        p.setColor(alpha(ink,50));p.setStyle(Paint.Style.FILL);if(row())c.drawRect(D[0],D[3]+3,D[2],D[3]+4.5f,p);else c.drawRect(D[2]+8,D[1]+4,D[2]+9.5f,D[3]-4,p);
    }
    /** Album over length and time left, large, in the deck's own figures; what is not known leaves its place to the rest. */
    private void song(Canvas c,CarAudioCluster u){
        boolean al=u.album.length()>0,ln=u.length.length()>0,lf=u.left.length()>0;int n=(al?1:0)+(ln||lf?1:0),dim=alpha(ink,deck==BLUE?235:205);
        float x=G[0],w=G[2]-x,h=G[3]-G[1];
        if(n==0){text(c,en?"No track info":"곡 정보 없음",x+w/2,G[1]+h/2+9,26,dim,C,B);return;}
        int rows3=(al?1:0)+(ln?1:0)+(lf?1:0);boolean tall=ln&&lf&&h/rows3>=120;// standing long: one under another, so the width does not hold the figures small
        if(tall)n=rows3;
        float rh=h/n,v=Math.min(up()?64:54,rh*(n==1?.36f:.44f)),s=Math.max(17,Math.min(24,v*.42f)),y=G[1]+(rh-s-v*.9f-10)/2+s*.8f;
        if(al){text(c,en?"ALBUM":"앨범",x,y,s,dim,L,B);float q=v;while(q>v*.6f&&width(u.album,q,B)>w)q-=2;marquee(c,u.album,x,y+10+v*.9f,w,q,ink,B,34);y+=rh;}
        for(int i=1;i<n;i++)fill(c,x,G[1]+rh*i-1,G[2],G[1]+rh*i+.5f,alpha(ink,60));
        if(tall){float f=Math.min(120,Math.min(rh*.56f,w/2.8f)),d=(f-v)*.45f;for(int i=0;i<2;i++,y+=rh){text(c,i==0?en?"LENGTH":"곡 길이":en?"TIME LEFT":"남은 시간",x,y-d,s,dim,L,B);figure(c,i==0?u.length:u.left,x,y+10+v*.9f+d*.6f,f*.74f,true);}return;}
        float z=Math.min(v,(ln&&lf?w/2-12:w)/2.8f),b=y+10+v*.9f;
        if(ln){text(c,en?"LENGTH":"곡 길이",x,y,s,dim,L,B);figure(c,u.length,x,b,z*.74f,true);}
        if(lf){float x2=ln?x+w/2+6:x;text(c,en?"TIME LEFT":"남은 시간",x2,y,s,dim,L,B);figure(c,u.left,x2,b,z*.74f,true);}
    }
    private void words(Canvas c,CarAudioCluster u){
        float l=T[0]+14,rr=T[2]-14,h=T[3]-T[1],z=up()?36:30,z2=up()?23:20,all=z*.75f+z2+12+18,y=T[1]+(h-all)/2+z*.75f;int dim=alpha(ink,deck==BLUE?235:205);
        float tw=tube()?seg7W("00:00",z*.86f):width("00:00",z*.92f,N);
        marquee(c,u.title,l,y,rr-l-tw-20,z,ink,B,34);if(tube())seg7(c,u.time,rr,y-z*.8f,z*.86f,ink,alpha(ink,20),false);else text(c,u.time,rr,y,z*.92f,ink,R,N);
        float y2=y+z2+12,sw=width(u.source,z2*.86f,B);marquee(c,u.artist,l,y2,rr-l-sw-18,z2,dim,N,30);text(c,u.source,rr,y2,z2*.86f,dim,R,B);
        float yb=Math.min(T[3]-10,y2+16);fill(c,l,yb,rr,yb+6,alpha(ink,60));fill(c,l,yb,l+(rr-l)*u.progress,yb+6,ink);
    }
    @Override void live(Canvas c,CarAudioCluster u){
        now=u.now;scope=S;if(panel==null)bake();
        put(c,panel,0,0,W,H);
        if(mode==SONG)song(c,u);
        else if(mode==NEEDLE)for(int i=0;i<needles();i++)needle(c,i,u);
        else if(mode==BARS){float n=u.v(0);if(!Float.isNaN(n)&&n>0)show(c,0,Math.max(1,Math.min(32,Math.round(n/max*32))),0,rows);}
        else{for(int i=0;i<32;i++){int k=Math.max(1,Math.round(u.trace[i]*rows/2f)),m=rows/2;show(c,i,i+1,m-k,m+k);}
            text(c,fmt("%.0f",u.v(9))+" %",G[0]+32*bw,G[3]-2,17,ink,R,B);}
        car(c,u);words(c,u);play(c,u.playing);
        if(u.pressed>=0&&u.now<u.pressedUntil){float[] q=box(u.pressed);if(q!=null)box(c,q[0],q[1],q[2],q[3],q[4],0x50000000);}
    }
}
