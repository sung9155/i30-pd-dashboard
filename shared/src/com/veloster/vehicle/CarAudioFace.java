package com.veloster.vehicle;

import android.graphics.*;

/** One 카오디오 front panel (owner 12-25; upstream 89d5adef's idea, every deck our own drawing: no maker's name, model or photo).
 *  Made for one key (deck, display, light, night, knob or not, language) and never changed: bake() prints what stands still
 *  into one 16-bit picture on a worker thread, live() draws the bars, needles, words and pointer over it on the UI thread.
 *  Coordinates are the body's (800 x 428, below the header). bake() must not use `path`, kept() or the shape memo: KeyPath's
 *  store belongs to the UI thread. */
class CarAudioFace extends ClusterKit {
    static final int SILVER=0,TWIN=1,DIAL=2,BLUE=3,WALNUT=4,AMBER=5,DECKS=6;
    static final String[] NAMES={"은빛 2단","쌍둥이 노브","큰 다이얼","파란 창","월넛 쌍바늘","앰버 나이트"};
    static final int BARS=0,MIRROR=1,NEEDLE=2,MODES=3;
    static final Paint.Align L=Paint.Align.LEFT,C=Paint.Align.CENTER,R=Paint.Align.RIGHT;
    static final Typeface B=Typeface.DEFAULT_BOLD,N=Typeface.DEFAULT;
    // 데크별 표시: a deck's own ones, after the three every deck had
    static final int MESH=3,LEVEL=4,DOTS=5,FAN=6,ARC=7,TRACE=8,SEA=9,ONE=10,TRIO=11,FALL=12,PILLAR=13,SONG=14;   // SONG: the phone's (CarAudioPhone)
    /** What 1 · 2 of a deck stand for in audio_own. */
    static final int[][] OWN={{MESH,LEVEL},{DOTS,FAN},{ARC,TRACE},{SEA},{ONE,TRIO},{FALL,PILLAR}};
    /** What 표시 steps through. A kept one outside it stays on show until the key is pressed. */
    static final int[][] CYCLE={{BARS,MESH,LEVEL},{BARS,DOTS,FAN},{BARS,ARC,TRACE},{BARS,MIRROR,SEA},{NEEDLE,ONE,TRIO},{BARS,FALL,PILLAR}};
    private boolean dials(){return mode==NEEDLE||mode==ONE||mode==TRIO;}
    private int count(){return mode==ONE?1:mode==TRIO?3:2;}
    /** Each deck's own light. */
    private static final int[] LAMP={0xff8fe6f2,0xfff1f4f6,0xffaee6ff,0xff0a1c4a,0xffbfe0ff,0xffff9a2e};
    /** The analyser's window {l,t,r,b} and its cells up a bar. */
    private static final int[][] SCOPE={{34,28,766,206},{194,122,606,314},{352,108,768,262},{64,112,736,280},{62,32,738,238},{250,128,766,404}};
    private static final int[] ROWS={18,20,16,14,20,14};
    static final int PREV=0,PLAY=1,NEXT=2,DISP=3,LIGHT=4,DECK=5,DOWN=6,UP=7;
    final long key;final int deck,mode;final boolean night,theme,knob,en;
    /** The marks and words on the keys, larger on the phone (CarAudioPhone). */
    float mark=1;int word=20;
    int[][] keys;   // {l,t,r,b,id}
    int[] dial;     // the volume knob {x,y,r}, or null
    int[] pad;   // the round track key {x,y,r}
    Bitmap panel;private Bitmap column;
    int lamp,faint;int ink;
    // the bars' and needles' places, worked out once
    private final int[] g,left=new int[32];private final int bandW,rows,cellH,bottom;private final float[][] geo;

    /** UI thread (the theme's accent is read here). */
    CarAudioFace(long key,int deck,int mode,boolean night,boolean theme,boolean knob,boolean en){
        this.key=key;this.deck=deck;this.mode=mode;this.night=night;this.theme=theme;this.knob=knob;this.en=en;
        themeLook();colours();layout();
        g=SCOPE[deck].clone();if(!knob){if(deck==TWIN)g[3]=388;if(deck==DIAL)g[3]=320;}
        bandW=(g[2]-g[0])/32;for(int i=0;i<32;i++)left[i]=g[0]+((g[2]-g[0])-32*bandW)/2+i*bandW;
        rows=ROWS[deck];bottom=g[3]-18;cellH=(bottom-g[1])/rows;   // the last 18 px are the frequencies
        geo=new float[count()][];for(int i=0;i<geo.length;i++)geo[i]=geo(i);
    }
    static int[] scope(int deck){return SCOPE[deck];}
    /** The round track key's middle, its radius. */
    int in(){return pad[2]>100?58:32;}
    /** Still right for what the page draws now (the phone: its shape, the car's scales). */
    boolean fits(CarAudioCluster a){return true;}
    boolean baked(){return panel!=null;}
    void drop(){panel=recycle(panel);column=recycle(column);dotLit=recycle(dotLit);super.trim();}
    @Override protected void draw(Canvas c){}   // drawn through live()

    void layout(){
        dial=null;pad=null;
        switch(deck){
            case SILVER:
                if(knob)dial=new int[]{102,322,58};
                keys=knob?new int[][]{{620,246,780,322,PLAY},{620,334,696,410,PREV},{704,334,780,410,NEXT},{204,362,332,410,DISP},{340,362,468,410,LIGHT},{476,362,604,410,DECK}}
                    :new int[][]{{104,246,190,410,PLAY},{20,246,96,410,PREV},{198,246,274,410,NEXT},{676,246,780,296,DISP},{676,303,780,353,LIGHT},{676,360,780,410,DECK}};break;
            case TWIN:
                if(knob)dial=new int[]{90,190,62};pad=new int[]{710,knob?190:214,72};
                keys=new int[][]{{180,352,322,404,DISP},{329,352,471,404,LIGHT},{478,352,620,404,DECK}};
                if(!knob){keys=new int[][]{{24,86,156,162,DISP},{24,176,156,252,LIGHT},{24,266,156,342,DECK}};}break;
            case DIAL:
                if(knob){dial=new int[]{168,214,122};keys=new int[][]{{336,284,480,352,PREV},{488,284,632,352,PLAY},{640,284,784,352,NEXT},{336,362,480,412,DISP},{488,362,632,412,LIGHT},{640,362,784,412,DECK}};}
                else{pad=new int[]{168,214,138};keys=new int[][]{{336,344,480,412,DISP},{488,344,632,412,LIGHT},{640,344,784,412,DECK}};}break;
            case BLUE:
                keys=knob?new int[][]{{40,316,112,404,DOWN},{118,316,190,404,UP},{214,316,296,404,PREV},{304,316,416,404,PLAY},{424,316,506,404,NEXT},{530,316,602,404,DISP},{609,316,681,404,LIGHT},{688,316,760,404,DECK}}
                    :new int[][]{{40,316,148,404,PREV},{156,316,306,404,PLAY},{314,316,422,404,NEXT},{446,316,546,404,DISP},{553,316,653,404,LIGHT},{660,316,760,404,DECK}};break;
            case WALNUT:
                if(knob){dial=new int[]{120,336,52};keys=new int[][]{{610,266,752,336,PLAY},{610,344,678,410,PREV},{684,344,752,410,NEXT},{206,362,330,410,DISP},{336,362,460,410,LIGHT},{466,362,590,410,DECK}};}
                else keys=new int[][]{{48,266,190,336,PLAY},{48,344,116,410,PREV},{122,344,190,410,NEXT},{610,266,752,310,DISP},{610,316,752,360,LIGHT},{610,366,752,410,DECK}};break;
            default:
                if(knob){dial=new int[]{122,96,54};keys=new int[][]{{20,196,118,262,PREV},{126,196,224,262,NEXT},{20,270,118,336,PLAY},{126,270,224,336,DISP},{20,344,118,410,LIGHT},{126,344,224,410,DECK}};}
                else keys=new int[][]{{20,20,224,132,PLAY},{20,140,118,226,PREV},{126,140,224,226,NEXT},{20,234,224,287,DISP},{20,295,224,348,LIGHT},{20,356,224,410,DECK}};
        }
    }
    // ---- materials ----
    static int shade(int c,float f){int o=c&0xff000000;for(int s=0;s<24;s+=8)o|=Math.min(255,Math.max(0,Math.round(((c>>s)&255)*f)))<<s;return o;}
    static int alpha(int c,int a){return c&0xffffff|a<<24;}
    final java.util.Random rnd=new java.util.Random(7);
    void grad(Canvas c,float l,float t,float rr,float b,float rad,int top,int bot){
        p.setStyle(Paint.Style.FILL);p.setShader(new LinearGradient(0,t,0,b,top,bot,Shader.TileMode.CLAMP));p.setColor(0xff000000);r.set(l,t,rr,b);c.drawRoundRect(r,rad,rad,p);p.setShader(null);
    }
    void box(Canvas c,float l,float t,float rr,float b,float rad,int color){p.setStyle(Paint.Style.FILL);p.setColor(color);r.set(l,t,rr,b);c.drawRoundRect(r,rad,rad,p);}
    void rim(Canvas c,float l,float t,float rr,float b,float rad,float w,int color){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setColor(color);r.set(l,t,rr,b);c.drawRoundRect(r,rad,rad,p);p.setStyle(Paint.Style.FILL);}
    /** A plate: grain 0 matt, 1 brushed across. */
    void plate(Canvas c,float l,float t,float rr,float b,float rad,int color,int grain){
        box(c,l-1,t,rr+1,b+3,rad+1,0x99000000);
        grad(c,l,t,rr,b,rad,shade(color,1.16f),shade(color,.80f));
        Path q=new Path();r.set(l,t,rr,b);q.addRoundRect(r,rad,rad,Path.Direction.CW);
        c.save();c.clipPath(q);
        if(grain==1)for(float y=t;y<b;y+=1){int a=rnd.nextInt(26);p.setStrokeWidth(1);p.setColor(rnd.nextBoolean()?a<<24|0xffffff:a<<24);c.drawLine(l,y,rr,y,p);}
        if(grain==1)for(int i=0;i<(b-t)*3;i++){float y=t+rnd.nextFloat()*(b-t),x=l+rnd.nextFloat()*(rr-l),w=40+rnd.nextFloat()*220;p.setStrokeWidth(1);p.setColor(rnd.nextBoolean()?0x12ffffff:0x12000000);c.drawLine(x,y,x+w,y,p);}
        c.restore();
        rim(c,l+.5f,t+.5f,rr-.5f,b-.5f,rad,1,alpha(shade(color,.45f),255));
        p.setStrokeWidth(1.5f);p.setColor(night?0x30ffffff:0x90ffffff);c.drawLine(l+rad,t+1.5f,rr-rad,t+1.5f,p);
    }
    /** A sunk window. */
    void window(Canvas c,float l,float t,float rr,float b,float rad,int top,int bot,int bezel){
        grad(c,l-6,t-6,rr+6,b+6,rad+5,shade(bezel,.45f),shade(bezel,1.25f));
        box(c,l-3,t-3,rr+3,b+3,rad+2,0xff050607);
        grad(c,l,t,rr,b,rad,top,bot);
    }
    void wood(Canvas c,int l,int t,int rr,int b){
        int w=rr-l,h=b-t;int[] px=new int[w*h];
        for(int x=0;x<w;x++)for(int y=0;y<h;y++)px[y*w+x]=grain(x,y,w,l,night);
        Bitmap m=bitmap(w,h);m.setPixels(px,0,w,0,0,w,h);p.setColor(0xffffffff);c.drawBitmap(m,l,t,p);m.recycle();
    }
    /** One point of it. Its own method: with the sums in the loop above, Android 8.1 (ART) lost them when it swapped in compiled code
     *  halfway through the first panel of a run, and the rest of that board came out black (K88, 4 of 4 starts). */
    private static int grain(int x,int y,int w,int l,boolean night){
        double g=Math.sin((x+3.2*Math.sin(y*.013+l)+1.6*Math.sin(y*.041))*.95+Math.sin(y*.006)*3);
        double fine=Math.sin(x*4.7+Math.sin(y*.05)*2)*.05;
        return shade(0xff7a4a2a,(float)((.86+.20*g+fine)*(night?.42f:1f)*(x<2||x>w-3?.6:1)));
    }
    /** A turned aluminium disc: the light splits by angle. */
    private void metalDisc(Canvas c,float x,float y,float rad,int color){
        for(int i=0;i<180;i++){double a=Math.toRadians(i*2);float v=(float)(.66+.44*Math.pow(Math.abs(Math.cos(a-2.2)),5)+.16*Math.pow(Math.abs(Math.sin(a-2.2)),9))+(rnd.nextFloat()-.5f)*.05f;
            p.setStyle(Paint.Style.FILL);p.setColor(shade(color,v));r.set(x-rad,y-rad,x+rad,y+rad);c.drawArc(r,i*2,2.6f,true,p);}
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);for(float q=4;q<rad;q+=3){p.setColor(rnd.nextBoolean()?0x10ffffff:0x14000000);c.drawCircle(x,y,q,p);}p.setStyle(Paint.Style.FILL);
    }
    private void shadowDisc(Canvas c,float x,float y,float rad){for(int i=8;i>0;i--){p.setColor(0x11000000);c.drawCircle(x+1,y+3+i*.4f,rad+i,p);}}
    private void bakeKnob(Canvas c){
        int x=dial[0],y=dial[1],q=dial[2];boolean dark=deck==TWIN||deck==AMBER;
        int metal=night?dark?0xff3a3d42:0xff6f7478:dark?0xff62666c:deck==WALNUT?0xffd8cdb8:0xffd2d6da;
        shadowDisc(c,x,y,q);
        p.setColor(0xff0c0d0f);c.drawCircle(x,y,q+2,p);
        // the knurled side
        p.setStrokeWidth(2.2f);int teeth=Math.round(q*1.5f);for(int i=0;i<teeth;i++){float a=i*360f/teeth;p.setColor(i%2==0?shade(metal,.95f):shade(metal,.38f));c.drawLine(px(x,q-9,a),py(y,q-9,a),px(x,q,a),py(y,q,a),p);}
        p.setColor(shade(metal,.32f));c.drawCircle(x,y,q-8,p);
        metalDisc(c,x,y,q-10,metal);
        ring(c,x,y,q-10,1.5f,alpha(0xffffff,night?60:150));
        if(deck==DIAL){p.setColor(0xff08090b);c.drawCircle(x,y,62,p);p.setShader(new LinearGradient(0,y-58,0,y+58,0xff1b2026,0xff0a0c0f,Shader.TileMode.CLAMP));p.setColor(0xff000000);c.drawCircle(x,y,58,p);p.setShader(null);text(c,"VOL",x,y-26,16,shade(lampInk(),.85f),C,B);}
    }
    int lampInk(){return deck==BLUE?0xff8fc4ff:theme?thAcc:LAMP[deck];}
    void bakePad(Canvas c){
        int x=pad[0],y=pad[1],q=pad[2];boolean big=q>100;
        int metal=night?big?0xff6f7478:0xff34373c:big?0xffd2d6da:0xff5b5f65;
        shadowDisc(c,x,y,q);p.setColor(0xff0b0c0e);c.drawCircle(x,y,q+2,p);
        metalDisc(c,x,y,q,metal);ring(c,x,y,q-1,1.5f,alpha(0xffffff,night?50:130));
        float in=in();
        p.setColor(0xff08090a);c.drawCircle(x,y,in+3,p);
        p.setShader(new LinearGradient(0,y-in,0,y+in,night?0xff2a2e33:0xff3b4046,0xff14171a,Shader.TileMode.CLAMP));p.setColor(0xff000000);c.drawCircle(x,y,in,p);p.setShader(null);
        int k=night?lampInk():big?0xff16191c:0xffffffff;float o=(q+in)/2+1;
        float sk=(big?17:11)*mark;skip(c,x-o,y,sk,-1,k);skip(c,x+o,y,sk,1,k);
    }
    // ---- keys ----
    void bakeKey(Canvas c,int[] k){
        float l=k[0],t=k[1],rr=k[2],b=k[3],rad=deck==BLUE?Math.min(20,(rr-l)/2):deck==TWIN?(b-t)/2:deck==AMBER?6:8;
        boolean dark=deck==TWIN||deck==AMBER||deck==SILVER||deck==DIAL;boolean lit=deck==DIAL&&(knob?k[4]<=NEXT:true);
        int face=lit?theme?shade(thAcc,night?.42f:.6f):night?0xff1450b8:0xff2468dc:dark?night?0xff1d2023:0xff2c3034:deck==WALNUT?night?0xff5a5347:0xffe6dcc8:night?0xff555b61:0xffdde1e4;
        // reads as a key: a deep recess, its thickness below, light on top
        box(c,l-3,t-3,rr+3,b+3,rad+3,night?0xcc000000:0xaa000000);
        box(c,l,t+2,rr,b,rad,shade(face,.42f));
        grad(c,l,t,rr,b-5,rad,shade(face,1.28f),shade(face,.86f));
        p.setStrokeWidth(1.5f);p.setColor(night?0x40ffffff:0x88ffffff);c.drawLine(l+rad*.8f,t+1.5f,rr-rad*.8f,t+1.5f,p);
        int col=ink(k,lit,dark);
        if(k[4]==PLAY)return;   // play / pause is live()'s
        float x=(l+rr)/2,y=(t+b-5)/2;
        if(k[4]==PREV||k[4]==NEXT){skip(c,x,y,Math.min(16*mark,(rr-l)*.2f),k[4]==PREV?-1:1,col);return;}
        if(k[4]==DOWN||k[4]==UP){p.setColor(col);r.set(x-13,y-2.5f,x+13,y+2.5f);c.drawRect(r.left,r.top,r.right,r.bottom,p);if(k[4]==UP)c.drawRect(x-2.5f,y-13,x+2.5f,y+13,p);return;}
        String s=label(k[4],en);float size=word;p.setTypeface(B);while(size>13&&width(s,size,B)>rr-l-12)size--;
        text(c,s,x,y+size*.36f,size,col,C,B);
        if(night&&(dark||lit)){p.setColor(alpha(col,60));c.drawRect(x-12,b-11,x+12,b-9,p);}
    }
    private int ink(int[] k,boolean lit,boolean dark){return lit?0xffffffff:dark?night?lampInk():0xfff2f5f7:night?deck==WALNUT?0xfffff2d6:0xffd6eaff:0xff1a1d20;}
    static String label(int id,boolean en){return id==DISP?en?"DISP":"표시":id==LIGHT?en?"LIGHT":"조명":en?"DECK":"데크";}   // short words for the keys' width, not the app's dictionary
    private void skip(Canvas c,float x,float y,float s,int d,int color){
        p.setStyle(Paint.Style.FILL);p.setColor(color);Path q=new Path();
        for(int i=0;i<2;i++){float o=x+d*(i*s-s);q.moveTo(o,y-s*.8f);q.lineTo(o+d*s,y);q.lineTo(o,y+s*.8f);q.close();}
        c.drawPath(q,p);
    }
    void play(Canvas c,boolean playing){
        float x,y,s;int col;
        if(pad!=null){x=pad[0];y=pad[1];s=(pad[2]>100?24:14)*mark;col=lampInk();}
        else{int[] k=null;for(int[] q:keys)if(q[4]==PLAY)k=q;x=(k[0]+k[2])/2f;y=(k[1]+k[3]-5)/2f;s=Math.min(22*mark,(k[3]-k[1])*.26f);boolean dark=deck!=BLUE&&deck!=WALNUT;col=ink(k,deck==DIAL,dark);}
        if(playing){fill(c,x-s*.7f,y-s*.85f,x-s*.2f,y+s*.85f,col);fill(c,x+s*.2f,y-s*.85f,x+s*.7f,y+s*.85f,col);}
        else{path.reset();path.moveTo(x-s*.6f,y-s*.9f);path.lineTo(x+s*.9f,y);path.lineTo(x-s*.6f,y+s*.9f);path.close();poly(c,col);}
    }
    // ---- the panel ----
    private void colours(){
        lamp=theme?thAcc:LAMP[deck];
        if(deck==BLUE)lamp=night?theme?mix(0xffffffff,thAcc,.72f):0xffd9ebff:theme?shade(thAcc,.16f):0xff07143a;else if(deck==WALNUT&&theme)lamp=mix(0xffffffff,thAcc,.6f);
        ink=lamp;faint=alpha(lamp,deck==BLUE?night?26:30:24);
    }
    void bake(){
        Bitmap full=bitmap(800,428);Canvas c=new Canvas(full);   // in full colour, then once to 16 bits: the grain's many thin layers, each rounded, turned grey pink and green
        c.drawColor(0xff08090a);
        int silver=night?0xff50555a:0xffc3c8cc,black=night?0xff15171a:0xff24272b,gun=night?0xff24282d:0xff454b52;
        switch(deck){
            case SILVER:
                plate(c,4,3,796,226,10,silver,1);plate(c,4,232,796,424,10,silver,1);
                window(c,22,18,778,212,8,0xff0d1417,0xff04080a,silver);
                window(c,knob?204:296,250,knob?604:656,knob?346:406,7,0xff0d1417,0xff04080a,silver);break;
            case TWIN:
                plate(c,4,3,796,424,16,black,0);
                p.setShader(new LinearGradient(0,4,0,200,0x2affffff,0x03ffffff,Shader.TileMode.CLAMP));p.setColor(0xff000000);r.set(6,5,794,170);c.drawRoundRect(r,14,14,p);p.setShader(null);
                p.setColor(night?0xff3b4046:0xff9aa1a8);c.drawRect(24,414,776,416,p);
                window(c,180,24,620,knob?330:404,10,0xff0b0c0e,0xff020303,black);break;
            case DIAL:
                plate(c,4,3,796,424,22,gun,1);
                window(c,340,22,780,knob?270:328,8,0xff0b1015,0xff030507,gun);break;
            case BLUE:
                plate(c,4,3,796,424,30,silver,1);
                rim(c,20,14,780,302,22,2,night?0x55000000:0x55ffffff);
                window(c,40,28,760,292,14,theme?shade(thAcc,night?.40f:1.05f):night?0xff0c2f86:0xff4fa4f4,theme?shade(thAcc,night?.22f:.85f):night?0xff061c5c:0xff2f86e6,silver);break;
            case WALNUT:
                wood(c,0,0,32,428);wood(c,768,0,800,428);
                plate(c,32,3,768,424,4,night?0xff4b463d:0xffd9cfbc,1);
                window(c,48,18,752,248,8,theme?shade(thAcc,.17f):0xff0b1c3f,theme?shade(thAcc,.08f):0xff040c1e,night?0xff4b463d:0xffd9cfbc);
                window(c,206,270,590,knob?346:406,6,theme?shade(thAcc,.11f):0xff0a1428,theme?shade(thAcc,.05f):0xff040914,night?0xff4b463d:0xffd9cfbc);break;
            default:
                plate(c,4,3,796,424,8,night?0xff141313:0xff232120,0);
                for(int i=0;i<4;i++){p.setColor(0xff050505);c.drawCircle(i%2==0?11:789,i<2?10:417,2.5f,p);}
                window(c,240,22,780,108,5,0xff150a02,0xff080401,0xff232120);window(c,240,122,780,410,5,0xff100802,0xff060301,0xff232120);
        }
        for(int[] k:keys)bakeKey(c,k);
        if(dial!=null)bakeKnob(c);if(pad!=null)bakePad(c);
        if(dial!=null){p.setStrokeCap(Paint.Cap.ROUND);tick(c,TICKS,deck==SILVER||deck==WALNUT?night?0x40ffffff:0x66000000:0x38ffffff);p.setStrokeCap(Paint.Cap.BUTT);}
        if(dials())for(int i=0;i<geo.length;i++)face(c,i);else if(mode<=MIRROR){grid(c);makeColumn();}else own(c);
        Bitmap b=opaqueBitmap(800,428);p.setColor(0xffffffff);new Canvas(b).drawBitmap(full,0,0,p);recycle(full);panel=b;
    }
    // ---- bars ----
    private int cellColor(int row){   // row 0: the lowest
        float f=mode==MIRROR?Math.abs(row+.5f-rows/2f)/(rows/2f):(row+.5f)/rows;
        if(deck==AMBER)return f>.8f?reddish()?0xffffd24a:0xffff4a22:lamp;
        if(deck==SILVER)return f>.8f?0xffffb65c:lamp;
        if(deck==DIAL)return mix(0xffffffff,lamp,f*.55f);
        return lamp;
    }
    private void cells(Canvas c,float x,int w,boolean lit){
        int h=cellH,n=rows;float gapX=deck==BLUE?1.5f:deck==AMBER?4:2,gapY=deck==AMBER?4:deck==BLUE?2:h>8?3:2;
        for(int j=0;j<n;j++){float y=bottom-(j+1)*h;int col=lit?cellColor(j):alpha(cellColor(j),deck==BLUE?20:22);p.setColor(col);
            if(deck==AMBER){r.set(x+gapX/2,y+gapY/2,x+w-gapX/2,y+h-gapY/2);c.drawRoundRect(r,3,3,p);}else c.drawRect(x+gapX/2,y+gapY/2,x+w-gapX/2,y+h-gapY/2,p);}
    }
    private void grid(Canvas c){for(int i=0;i<32;i++)cells(c,left[i],bandW,false);}
    private void makeColumn(){int h=cellH*rows;column=bitmap(bandW,h);Canvas c=new Canvas(column);c.translate(0,h-bottom);cells(c,0,bandW,true);}
    private void bars(Canvas c,CarAudioCluster a){
        int n=rows,h=cellH,w=bandW,H=h*n;
        for(int i=0;i<32;i++){
            int x=left[i],lit=Math.min(n,Math.round(a.bars[i]*n)),cap=a.caps[i]<=0?0:Math.min(n,Math.max(lit+1,Math.round(a.caps[i]*n)));
            if(mode==MIRROR){lit=Math.max(2,lit+1&~1);int o=(n-lit)/2*h;blit(c,column,0,o,w,lit*h,x,bottom-H+o,x+w,bottom-H+o+lit*h);continue;}
            if(lit>0)blit(c,column,0,H-lit*h,w,lit*h,x,bottom-lit*h,x+w,bottom);
            if(cap>0)blit(c,column,0,H-cap*h,w,h,x,bottom-cap*h,x+w,bottom-(cap-1)*h);
        }
        if(a.labels!=null)for(int i=0;i<a.labels.length;i++)text(c,a.labels[i],left[i*5]+bandW/2f,g[3]-2,13,alpha(lamp,190),C,N);
    }
    // ---- needles: the marks outside, the numbers inside; a number the needle passes is drawn again over it ----
    private static final DeckMotion.Scale[] MARKS={DeckMotion.Scale.RMS,DeckMotion.Scale.PEAK};
    private static final String[][] NUMBERS={{"-36","-30","-24","-18","-12","-6","0"},{"-36","-24","-12","-6","-3","-1","0"}};
    /** A tall window shows the needle's pivot, its value below; a low one has the pivot outside, name and value in its lower corners. */
    private boolean tall(){return mode==NEEDLE&&(deck==TWIN||deck==DIAL||deck==AMBER);}
    private float half(){return tall()?62:mode==ONE?38:46;}
    private float[] geo(int i){float w=(g[2]-g[0])/(float)count(),h=g[3]-g[1],s=(float)Math.sin(Math.toRadians(half()));
        if(mode==ONE)return new float[]{g[0]+w/2,g[1]+24+430,430};
        float q=tall()?Math.min((w/2-7)/s,h-46):Math.min((w/2-14)/s,h*1.08f);return new float[]{g[0]+w*(i+.5f),tall()?g[1]+(h-q-40)/2+q:g[1]+12+q,q};}
    int dialInk(){return deck==BLUE?lamp:deck==WALNUT?theme?lamp:0xffcfe5ff:deck==TWIN?0xfff1f4f6:lamp;}
    boolean reddish(){return theme&&((thAcc>>16)&255)>2*((thAcc>>8)&255);}
    int hot(){return reddish()?0xffffd24a:deck==BLUE?night?0xffff9c8c:0xff8e1030:0xffff5b3c;}
    private void face(Canvas c,int i){
        float[] q=geo[i];int col=dialInk();
        if(deck==WALNUT&&(mode!=TRIO||i==0)){float x=mode==TRIO?(g[0]+g[2])/2f:q[0];p.setShader(new RadialGradient(x,g[3]+30,mode==NEEDLE?260:420,theme?alpha(shade(thAcc,.7f),190):0xd22f6fe0,0x00081a40,Shader.TileMode.CLAMP));p.setColor(0xff000000);float w=mode==NEEDLE?(g[2]-g[0])/2f:g[2]-g[0];c.drawRect(x-w/2-8,g[1]-14,x+w/2+8,g[3]+10,p);p.setShader(null);}
        r.set(q[0]-q[2],q[1]-q[2],q[0]+q[2],q[1]+q[2]);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(col);c.drawArc(r,-90-half(),2*half()*5/6f,false,p);
        p.setStrokeWidth(5);p.setColor(hot());c.drawArc(r,-90-half()+2*half()*5/6f,2*half()/6f,false,p);p.setStyle(Paint.Style.FILL);
        for(int k=0;k<=30;k++){float a=-half()+2*half()*k/30f;boolean m=k%5==0;float z=mode==ONE?1.7f:1;line(c,px(q[0],q[2],a),py(q[1],q[2],a),px(q[0],q[2]-(m?14:8)*z,a),py(q[1],q[2]-(m?14:8)*z,a),(m?3:1.5f)*z,k>=25?hot():col);}
        for(int k=0;k<7;k++)number(c,i,k,q,false);
        float w=(g[2]-g[0])/(float)count();
        if(mode==ONE)return;if(mode==TRIO){text(c,part(i),q[0],g[3]-12,22,col,C,B);return;}
        if(!tall())text(c,i==0?"RMS":"PEAK",g[0]+w*i+16,g[3]-8,17,alpha(col,215),L,B);
    }
    private void number(Canvas c,int i,int k,float[] q,boolean over){
        if(mode==TRIO&&k%2==1)return;
        float a=-half()+2*half()*k/6f,d=q[2]-(mode==ONE?46:q[2]>150?28:25),x=px(q[0],d,a),y=py(q[1],d,a),size=mode==ONE?26:q[2]>150?17:15;String s=mode==TRIO?PART[k/2]:NUMBERS[i][k];
        if(over)edge(c,s,x,y+size*.36f,size,mode==ONE?6:4,deck==BLUE?theme?shade(thAcc,night?.33f:.95f):night?0xff092668:0xff3b92ec:0xff060a10,B);
        text(c,s,x,y+size*.36f,size,k>=5?hot():dialInk(),C,B);
    }
    private void needle(Canvas c,int i,CarAudioCluster a0){
        float[] q=geo[i];float a=-half()+2*half()*(mode==TRIO?a0.part[i]:i==0?a0.rms:a0.peak).value(),e=q[2]-4;
        float dx=px(0,1,a),dy=py(0,1,a),foot=Math.max(0,(q[1]-(g[3]+(deck==WALNUT?8:0)))/-dy);
        int col=deck==BLUE?night?0xffffffff:0xff07143a:deck==AMBER?0xffffd9a8:0xffffffff;
        line(c,q[0]+dx*foot+2,q[1]+dy*foot+2,q[0]+dx*(e-2)+2,q[1]+dy*(e-2)+2,3.5f,0x66000000);
        line(c,q[0]+dx*foot,q[1]+dy*foot,q[0]+dx*e,q[1]+dy*e,mode==ONE?5:3.5f,col);
        if(tall()){dot(c,q[0],q[1],9,shade(col,.55f));dot(c,q[0],q[1],5,col);}
        String s=tall()?i==0?a0.rmsLong:a0.peakLong:i==0?a0.rmsText:a0.peakText;
        if(mode==TRIO)dot(c,q[0],q[1],8,col);else if(mode==ONE){text(c,a0.rmsText,g[2]-14,g[3]-9,22,dialInk(),R,B);text(c,a0.peakText,g[0]+62,g[3]-9,16,hot(),L,B);dot(c,g[0]+8,g[3]-14,5,hot());text(c,"PEAK",g[0]+18,g[3]-9,15,hot(),L,B);if(a0.db[1]>-90){float m=-half()+2*half()*DeckMotion.Scale.RMS.level(a0.db[1]);dot(c,px(q[0],q[2]+10,m),py(q[1],q[2]+10,m),6,hot());}}else if(tall())text(c,s,q[0],q[1]+35,20,dialInk(),C,B);else text(c,s,g[0]+(g[2]-g[0])/2f*(i+1)-16,g[3]-8,17,dialInk(),R,B);
        for(int k=0;k<7;k++){float b=-half()+2*half()*k/6f,d=q[2]-(mode==ONE?46:26);if(passes(dx,dy,2,px(0,d,b),py(0,d,b),mode==ONE?22:12,mode==ONE?12:8))number(c,i,k,q,true);}
    }

    // ================ 데크별 표시 ================ what stands still is baked by own(), what moves is one or a few calls in ownLive()
    private Bitmap dotLit;private final float[] ln=new float[4*512];
    private static final String[] PART={"0","3","6","9"};
    private String part(int i){return en?i==0?"LOW":i==1?"MID":"HIGH":i==0?"저음":i==1?"중음":"고음";}
    private void lines(Canvas c,int n,float w,int color){if(n<=0)return;p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setColor(color);c.drawLines(ln,0,n,p);p.setStyle(Paint.Style.FILL);}
    private int seg(int n,float a,float b,float x,float y){ln[n]=a;ln[n+1]=b;ln[n+2]=x;ln[n+3]=y;return n+4;}
    private void hz(Canvas c,CarAudioCluster a){if(a.labels!=null)for(int i=0;i<a.labels.length;i++)text(c,a.labels[i],left[i*5]+bandW/2f,g[3]-2,13,alpha(lamp,190),C,N);}
    // 레벨 미터: 60 slanted cells a row
    private static final int LV=60;private float lvX,lvW;private int lvH;
    private float lvY(int i){return g[1]+(i==0?30:104);}
    private void slant(Canvas c,float x0,float y0,boolean lit){for(int i=0;i<LV;i++){int col=i>=LV*5/6?0xffffb65c:lamp;line(c,x0+(i+.5f)*lvW-5,y0+lvH-1,x0+(i+.5f)*lvW+5,y0+1,lvW-4,lit?col:alpha(col,30));}}
    // 부채 레벨
    private static final int FN=22;private float fanX(int s,int i){return (g[0]+g[2])/2f+s*(34+i*7.8f);}private float fanY(){return (g[1]+bottom)/2f+4;}private float fanH(int i){return 7+i*3.1f;}
    // 반원
    private float arcR0=42,arcR1;private float arcY(){return g[3]-10;}private float arcA(int i){return -84+168f*i/31;}
    // 세 기둥
    private static final int PN=13;private int pW,pH;private int pillX(int k){return g[0]+(g[2]-g[0])/3*k+((g[2]-g[0])/3-pW)/2;}
    private void pill(Canvas c,float x,float y,int j,boolean lit){int col=j>=PN-2?reddish()?0xffffd24a:0xffff4a22:lamp;p.setColor(lit?col:alpha(col,24));r.set(x,y+2,x+pW,y+pH-2);c.drawRoundRect(r,5,5,p);}
    private void own(Canvas c){
        int w=g[2]-g[0],h=g[3]-g[1];p.setStyle(Paint.Style.FILL);
        switch(mode){
            case MESH:{int Z=CarAudioCluster.ROWS,n=0;float st=w/(float)(30+Z);for(int z=0;z<Z;z++)n=seg(n,g[0]+z*st,bottom-1-z*5.6f,g[0]+(31+z)*st,bottom-1-z*5.6f);for(int i=0;i<32;i+=5)n=seg(n,g[0]+i*st,bottom-1,g[0]+(i+Z-1)*st,bottom-1-(Z-1)*5.6f);lines(c,n,1,alpha(lamp,40));break;}   // the floor
            case FALL:{int bh=g[3]-20-g[1],n=0;fill(c,left[0],g[1],left[31]+bandW,g[1]+bh,0xff1c0f04);for(int i=0;i<=32;i++)n=seg(n,left[0]+i*bandW,g[1],left[0]+i*bandW,g[1]+bh);for(int j=0;j<=CarAudioCluster.FALLS;j++)n=seg(n,left[0],g[1]+j*bh/(float)CarAudioCluster.FALLS,left[31]+bandW,g[1]+j*bh/(float)CarAudioCluster.FALLS);lines(c,n,3,0xff0a0502);break;}
            case LEVEL:lvW=w/(float)LV;lvX=g[0];lvH=38;for(int i=0;i<2;i++){slant(c,lvX,lvY(i),false);text(c,i==0?"RMS":"PEAK",g[0]+2,lvY(i)-8,17,lamp,L,B);}
                {String[] n={"-36","-30","-24","-18","-12","-6","0 dB"};for(int k=0;k<7;k++)text(c,n[k],k==6?g[2]:g[0]+w*k/6f,g[3]-5,15,k>=5?0xffffb65c:alpha(lamp,210),k==0?L:k==6?R:C,B);}break;
            case DOTS:for(int i=0;i<32;i++)for(int j=0;j<14;j++){p.setColor(alpha(lamp,34));c.drawCircle(left[i]+bandW/2f,dotY(j),2,p);}
                column=bitmap(bandW,14*11);{Canvas k=new Canvas(column);for(int j=0;j<14;j++){p.setColor(alpha(lamp,150));k.drawCircle(bandW/2f,14*11-(j+.5f)*11,2.6f,p);}}
                dotLit=bitmap(14,14);p.setColor(lamp);new Canvas(dotLit).drawCircle(7,7,5.4f,p);break;
            case FAN:{int n=0;for(int s=-1;s<2;s+=2)for(int i=0;i<FN;i++)n=seg(n,fanX(s,i),fanY()-fanH(i),fanX(s,i),fanY()+fanH(i));lines(c,n,4.6f,alpha(lamp,36));
                ring(c,(g[0]+g[2])/2f,fanY(),20,2,alpha(lamp,190));for(int k=1;k<4;k++)for(int s=-1;s<2;s+=2)text(c,new String[]{"","-24","-12","0"}[k],fanX(s,k*7),g[3]-1,14,alpha(lamp,200),C,B);break;}
            case ARC:{arcR1=arcY()-g[1]-2;float x=(g[0]+g[2])/2f;int n=0;for(int i=0;i<32;i++)n=seg(n,px(x,arcR0,arcA(i)),py(arcY(),arcR0,arcA(i)),px(x,arcR1,arcA(i)),py(arcY(),arcR1,arcA(i)));lines(c,n,5,alpha(lamp,28));
                r.set(x-arcR0+8,arcY()-arcR0+8,x+arcR0-8,arcY()+arcR0-8);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(alpha(lamp,150));c.drawArc(r,180,180,false,p);p.setStyle(Paint.Style.FILL);
                text(c,"RMS",g[0]+4,g[1]+16,14,alpha(lamp,190),L,B);text(c,"PEAK",g[2]-4,g[1]+16,14,alpha(lamp,190),R,B);break;}
            case TRACE:{float y=(g[1]+g[3])/2f;int n=0;for(int k=0;k<=8;k++)n=seg(n,g[0]+w*k/8f,g[1]+4,g[0]+w*k/8f,g[3]-4);for(int k=0;k<5;k++)n=seg(n,g[0],g[1]+4+(h-8)*k/4f,g[2],g[1]+4+(h-8)*k/4f);lines(c,n,1,alpha(lamp,34));line(c,g[0],y,g[2],y,1.5f,alpha(lamp,90));break;}
            case PILLAR:pH=(g[3]-24-g[1])/PN;pW=(w/3)-34;for(int k=0;k<3;k++){for(int j=0;j<PN;j++)pill(c,pillX(k),g[3]-24-(j+1)*pH,j,false);text(c,part(k),pillX(k)+pW/2f,g[3]-1,18,lamp,C,B);}
                column=bitmap(pW,pH*PN);{Canvas k=new Canvas(column);for(int j=0;j<PN;j++)pill(k,0,pH*(PN-1-j),j,true);}break;
            default:
        }
    }
    private float dotY(int j){return bottom-(j+.5f)*11;}
    private void ownLive(Canvas c,CarAudioCluster a){
        float mid=(g[0]+g[2])/2f;int w=g[2]-g[0],n=0;
        switch(mode){
            case MESH:mesh(c,a);if(a.labels!=null)for(int i=0;i<a.labels.length;i++)text(c,a.labels[i],g[0]+i*5*w/(31f+CarAudioCluster.ROWS-1)+(i==0?8:0),g[3]-1,13,alpha(lamp,190),C,N);break;
            case LEVEL:for(int i=0;i<2;i++){int k=Math.round((i==0?a.rms:a.top).value()*LV);for(int u=0;u<2;u++){n=0;for(int j=u*LV*5/6;j<(u==0?Math.min(k,LV*5/6):k);j++)n=seg(n,lvX+(j+.5f)*lvW-5,lvY(i)+lvH-1,lvX+(j+.5f)*lvW+5,lvY(i)+1);lines(c,n,lvW-4,u==0?lamp:0xffffb65c);}
                text(c,i==0?a.rmsText:a.peakText,g[2],lvY(i)-8,19,lamp,R,B);}break;
            case DOTS:if(a.barsOn){for(int i=0;i<32;i++){int k=Math.min(13,Math.round(a.bars[i]*14)-1),q=Math.min(13,Math.round(a.caps[i]*14)-1);if(k<0)continue;
                if(k>0)blit(c,column,0,(14-k)*11,bandW,k*11,left[i],bottom-k*11,left[i]+bandW,bottom);
                float x=left[i]+bandW/2f,y=dotY(k);blit(c,dotLit,0,0,14,14,x-7,y-7,x+7,y+7);if(q>k){n=seg(n,x-3.5f,dotY(q),x+3.5f,dotY(q));}}
                lines(c,n,3,lamp);hz(c,a);}break;
            case FAN:{int lit=Math.round(a.rms.value()*FN),pk=Math.round(a.top.value()*FN)-1;
                for(int s=-1;s<2;s+=2)for(int i=0;i<lit;i++)n=seg(n,fanX(s,i),fanY()-fanH(i),fanX(s,i),fanY()+fanH(i));lines(c,n,4.6f,lamp);
                n=0;if(pk>=lit)for(int s=-1;s<2;s+=2)n=seg(n,fanX(s,pk),fanY()-fanH(pk),fanX(s,pk),fanY()+fanH(pk));lines(c,n,4.6f,hot());
                float q=4+12*a.rms.value();dot(c,mid,fanY(),q,lamp);break;}
            case ARC:if(a.barsOn){int m=0;
                for(int i=0;i<32;i++){float b=arcR0+(arcR1-arcR0)*a.bars[i];n=seg(n,px(mid,arcR0,arcA(i)),py(arcY(),arcR0,arcA(i)),px(mid,b,arcA(i)),py(arcY(),b,arcA(i)));}lines(c,n,5,lamp);
                n=0;for(int i=0;i<32;i++){float b=arcR0+(arcR1-arcR0)*a.caps[i];if(a.caps[i]>.02f)n=seg(n,px(mid,b-3,arcA(i)),py(arcY(),b-3,arcA(i)),px(mid,b,arcA(i)),py(arcY(),b,arcA(i)));}lines(c,n,5,0xffffffff);}
                text(c,a.rmsText,g[0]+4,g[1]+37,18,lamp,L,B);text(c,a.peakText,g[2]-4,g[1]+37,18,lamp,R,B);break;
            case TRACE:if(a.barsOn){float y=(g[1]+g[3])/2f,h=(g[3]-g[1])/2f-6,st=w/(float)(a.wave.length-1);
                float[] v=a.wave;for(int i=1;i<v.length;i++)n=seg(n,g[0]+(i-1)*st,y-clamp(1.5f*v[i-1],-1,1)*h,g[0]+i*st,y-clamp(1.5f*v[i],-1,1)*h);lines(c,n,3,lamp);}break;
            case SEA:sea(c,a);break;
            case FALL:if(a.fall!=null){int bh=g[3]-20-g[1];blit(c,a.fall,0,0,32,CarAudioCluster.FALLS,left[0],g[1],left[31]+bandW,g[1]+bh);
                float rh=bh/(float)CarAudioCluster.FALLS;for(int i=0;i<=32;i++)n=seg(n,left[0]+i*bandW,g[1],left[0]+i*bandW,g[1]+bh);for(int j=0;j<=CarAudioCluster.FALLS;j++)n=seg(n,left[0],g[1]+j*rh,left[31]+bandW,g[1]+j*rh);lines(c,n,3,0xff0a0502);hz(c,a);}break;
            case PILLAR:for(int k=0;k<3;k++){int lit=Math.round(a.part[k].value()*PN);if(lit>0)blit(c,column,0,(PN-lit)*pH,pW,lit*pH,pillX(k),g[3]-24-lit*pH,pillX(k)+pW,g[3]-24);}break;
            default:
        }
    }
    /** 그물망: the last 11 readings, each a line a step up and to the right; a line hidden behind the nearer ones is not drawn. */
    private void mesh(Canvas c,CarAudioCluster a){
        int Z=CarAudioCluster.ROWS,cols=32+Z-1;float st=(g[2]-g[0])/(float)(cols-1),dy=5.6f,H=98,y0=bottom-1;java.util.Arrays.fill(hor,1e6f);
        for(int z=0;z<a.rows;z++){float[] v=a.row(z),u=z+1<a.rows?a.row(z+1):null;float y=y0-z*dy;int n=0,m=0;
            for(int i=0;i<32;i++)yy[i]=y-v[i]*H;
            for(int i=1;i<32;i++){int k=i+z;boolean p0=yy[i-1]<=hor[k-1],p1=yy[i]<=hor[k];if(!p0&&!p1)continue;
                float x0=g[0]+(k-1)*st,x1=g[0]+k*st,b0=yy[i-1],b1=yy[i];
                if(p0!=p1){float d0=b0-hor[k-1],d1=b1-hor[k],t=Math.abs(hor[k-1])>1e5f||Math.abs(hor[k])>1e5f?p0?1:0:d0/(d0-d1);if(p0){x1=x0+(x1-x0)*t;b1=b0+(b1-b0)*t;}else{x0+=(x1-x0)*t;b0+=(b1-b0)*t;}}
                n=seg(n,x0,b0,x1,b1);}
            for(int i=0;i<32;i++)if(yy[i]<hor[i+z])hor[i+z]=yy[i];
            lines(c,n,z==0?3:1.8f,alpha(lamp,z==0?255:210-14*z));
            if(u!=null){n=0;for(int i=0;i<32;i+=1){int k=i+z+1;float y1=y-dy-u[i]*H;if(yy[i]>hor[i+z]+.01f||y1>hor[k])continue;n=seg(n,g[0]+(i+z)*st,yy[i],g[0]+k*st,y1);}lines(c,n,1,alpha(lamp,130-9*z));}
        }
    }
    private final float[] hor=new float[32+CarAudioCluster.ROWS],yy=new float[32];
    /** 파도: three waves of LCD columns, their heights the low, middle and high bands. */
    private void sea(Canvas c,CarAudioCluster a){
        int w=g[2]-g[0],N=84,cell=6;float cw=w/(float)N,b=g[3]-2,h=b-g[1]-4;double t=a.now/1000.;
        for(int k=2;k>=0;k--){float v=a.part[k].value(),base=h*(k==0?.22f:k==1?.42f:.60f),amp=h*(k==0?.50f:k==1?.52f:.40f)*v;int n=0;
            for(int i=0;i<N;i++){double q=i/(double)N*Math.PI*2;double s=.5+.5*Math.sin(q*(k==0?1.6:k==1?2.7:4.2)+t*(k==0?1.1:k==1?-1.5:2.1)+k*1.9);s=s*s;
                float y=Math.round((base*(.35f+.65f*Math.min(1,v*2))+amp*(float)s)/cell)*cell;if(y>0)n=seg(n,g[0]+(i+.5f)*cw,b,g[0]+(i+.5f)*cw,b-y);wv[i]=b-y;}
            lines(c,n,cw-1.5f,alpha(lamp,k==0?150:k==1?84:44));n=0;for(int i=0;i<N;i++)n=seg(n,g[0]+(i+.5f)*cw,wv[i],g[0]+(i+.5f)*cw,wv[i]+cell-1.5f);lines(c,n,cw-1.5f,alpha(lamp,k==0?255:k==1?190:120));}
    }
    private final float[] wv=new float[84];
    // ---- the knob's pointer and ring ----
    private static final int TICKS=28;private final float[] pts=new float[TICKS*4];
    private void tick(Canvas c,int n,int color){
        if(n<=0)return;float q=dial[2]+9,len=deck==DIAL?13:8;
        for(int i=0;i<n;i++){float a=-135+270f*i/(TICKS-1);pts[4*i]=px(dial[0],q,a);pts[4*i+1]=py(dial[1],q,a);pts[4*i+2]=px(dial[0],q+len,a);pts[4*i+3]=py(dial[1],q+len,a);}
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(deck==DIAL?5:3.5f);p.setColor(color);c.drawLines(pts,0,4*n,p);p.setStyle(Paint.Style.FILL);
    }
    private void knobLive(Canvas c,CarAudioCluster a0){
        int volume=a0.volume;float turn=a0.turn;
        int lit=lampInk();boolean plate=deck==SILVER||deck==WALNUT;
        int on=plate&&!night?theme?shade(lit,.55f):deck==SILVER?0xff006f86:0xff1f5fc8:lit;
        tick(c,turn<=0?0:Math.round(1+(TICKS-1)*turn/VehicleVolume.MAX),on);
        float a=-135+270f*turn/VehicleVolume.MAX,q=dial[2];boolean known=volume>=0;if(known){
        line(c,px(dial[0],q-13,a),py(dial[1],q-13,a),px(dial[0],q-(deck==DIAL?44:30),a),py(dial[1],q-(deck==DIAL?44:30),a),6,0xff101214);
        line(c,px(dial[0],q-14,a),py(dial[1],q-14,a),px(dial[0],q-(deck==DIAL?43:29),a),py(dial[1],q-(deck==DIAL?43:29),a),3,night||!plate?lit:0xffffffff);}
        if(deck==DIAL)text(c,a0.volNumber,dial[0],dial[1]+30,52,lit,C,N);
        else{int col=plate?night?lit:0xff14181b:lit;float y=deck==TWIN?dial[1]+112:dial[1]+q+(deck==AMBER?31:29);
            text(c,a0.volText,dial[0],y,deck==TWIN?24:20,col,C,B);}
    }
    // ---- the track ----
    private void track(Canvas c,CarAudioCluster a){
        String title=a.title,artist=a.artist,source=a.source,time=a.time;int volume=a.volume;
        int in=ink,dim=alpha(ink,deck==BLUE?225:200);
        switch(deck){
            case SILVER:{float l=knob?220:314,rr=knob?588:640,y=knob?0:22;
                marquee(c,title,l,284+y,rr-l-92,27,in,B,34);seg7(c,time,rr,263+y,24,in,alpha(ink,22),false);
                marquee(c,artist,l,312+y*1.4f,rr-l-150,18,dim,N,30);text(c,source,rr,312+y*1.4f,16,dim,R,N);bar(c,l,331+y*2,rr,5,a.progress);break;}
            case TWIN:{float l=198,rr=602;marquee(c,title,l,62,300,30,in,B,34);text(c,time,rr,62,28,in,R,N);marquee(c,artist,l,89,240,19,dim,N,30);text(c,source,rr,89,17,dim,R,N);bar(c,l,103,rr,5,a.progress);break;}
            case DIAL:{float l=356,rr=764;marquee(c,title,l,56,300,28,in,B,34);text(c,time,rr,56,26,in,R,N);marquee(c,artist,l,81,240,18,dim,N,30);text(c,source,rr,81,16,dim,R,N);bar(c,l,93,rr,5,a.progress);break;}
            case BLUE:{float l=62,rr=738;marquee(c,title,l,68,knob?380:430,32,in,B,34);seg7(c,time,rr,42,30,in,alpha(ink,18),false);marquee(c,artist,l,94,260,19,in,N,30);
                text(c,source,rr,94,17,in,R,B);if(knob){text(c,a.volText,520,94,17,in,R,B);for(int i=0;i<15;i++)fill(c,528+i*6,81,532+i*6,95,i<volume/3?in:alpha(ink,34));}
                bar(c,l,102,rr,4,a.progress);break;}
            case WALNUT:{float l=222,rr=574,y=knob?0:22;marquee(c,title,l,302+y,rr-l-96,26,in,B,34);text(c,time,rr,302+y,25,in,R,N);marquee(c,artist,l,326+y*1.4f,rr-l-120,17,dim,N,30);text(c,source,rr,326+y*1.4f,16,dim,R,N);bar(c,l,335+y*2,rr,4,a.progress);break;}
            default:{float l=256,rr=766;marquee(c,title,l,60,360,31,in,B,34);seg7(c,time,rr,34,30,in,alpha(ink,22),false);marquee(c,artist,l,86,300,18,dim,N,30);text(c,source,rr,86,16,dim,R,N);bar(c,l,96,rr,4,a.progress);}
        }
    }
    private void bar(Canvas c,float l,float y,float rr,float h,float progress){fill(c,l,y,rr,y+h,alpha(ink,deck==BLUE?60:52));fill(c,l,y,l+(rr-l)*progress,y+h,ink);}
    /** The moving part over the panel; before the panel is made, over a flat stand-in in the same places. */
    void live(Canvas c,CarAudioCluster a){
        now=a.now;boolean known=baked();
        if(known){p.setColor(0xffffffff);c.drawBitmap(panel,0,0,p);
            if(dials()){for(int i=0;i<geo.length;i++)needle(c,i,a);}else if(mode>MIRROR)ownLive(c,a);else if(a.barsOn||mode==MIRROR&&!a.quiet)bars(c,a);
            if(a.quiet){String s=t("신호 없음");float w=width(s,20,B)+36,x=(g[0]+g[2])/2f,y=(g[1]+bottom)/2f;box(c,x-w/2,y-20,x+w/2,y+20,8,deck==BLUE?night?0xff092668:0xff3b92ec:0xff080a0c);text(c,s,x,y+7,20,ink,C,B);}
        }else flat(c);
        track(c,a);
        if(!known)return;
        play(c,a.playing);if(dial!=null)knobLive(c,a);
        if(a.pressed>=0&&a.now<a.pressedUntil){float[] q=box(a.pressed);if(q!=null)box(c,q[0],q[1],q[2],q[3],q[4],0x50000000);}
    }
    /** Plate and window colours only: one frame or a few, on the way in. */
    private void flat(Canvas c){
        int plate=deck==TWIN?night?0xff15171a:0xff24272b:deck==DIAL?night?0xff24282d:0xff454b52:deck==WALNUT?night?0xff4b463d:0xffd9cfbc:deck==AMBER?night?0xff141313:0xff232120:night?0xff50555a:0xffc3c8cc;
        c.drawColor(0xff08090a);c.drawRect(4,3,796,424,fillOf(plate));
        int glass=deck==BLUE?theme?shade(thAcc,night?.31f:.95f):night?0xff092668:0xff3b92ec:0xff080b0d;
        switch(deck){
            case SILVER:pane(c,22,18,778,212,glass);pane(c,knob?204:296,250,knob?604:656,knob?346:406,glass);break;
            case TWIN:pane(c,180,24,620,knob?330:404,glass);break;
            case DIAL:pane(c,340,22,780,knob?270:328,glass);break;
            case BLUE:pane(c,40,28,760,292,glass);break;
            case WALNUT:pane(c,48,18,752,248,glass);pane(c,206,270,590,knob?346:406,glass);break;
            default:pane(c,240,22,780,108,glass);pane(c,240,122,780,410,glass);
        }
    }
    private Paint fillOf(int color){p.setStyle(Paint.Style.FILL);p.setColor(color);return p;}
    private void pane(Canvas c,float l,float t,float rr,float b,int color){c.drawRect(l,t,rr,b,fillOf(color));}
    /** Key k's face and corner {l,t,r,b,radius}; the round track key's sides are PREV and NEXT, its middle PLAY. */
    float[] box(int k){
        for(int[] q:keys)if(q[4]==k)return new float[]{q[0],q[1],q[2],q[3]-5,deck==TWIN?(q[3]-q[1])/2f:deck==BLUE?20:7};
        if(pad==null||k>NEXT)return null;
        float x=pad[0],y=pad[1],q=pad[2],in=in();
        return k==PLAY?new float[]{x-in,y-in,x+in,y+in,in}:k==PREV?new float[]{x-q,y-in,x-in-4,y+in,10}:new float[]{x+in+4,y-in,x+q,y+in,10};
    }
    /** The key under a finger (body px), or -1. */
    int hit(float x,float y){
        for(int[] q:keys)if(x>=q[0]-3&&x<=q[2]+3&&y>=q[1]-3&&y<=q[3]+3)return q[4];
        if(pad==null)return -1;
        float dx=x-pad[0],dy=y-pad[1],d=dx*dx+dy*dy,q=pad[2]+6,in=in()+2;
        return d>q*q?-1:d<=in*in?PLAY:Math.abs(dy)>Math.abs(dx)*1.6f?-1:dx<0?PREV:NEXT;
    }
}
