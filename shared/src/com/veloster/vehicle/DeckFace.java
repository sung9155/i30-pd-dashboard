package com.veloster.vehicle;

import android.graphics.*;

/** One new 카세트 deck (owner 12-26; every one our own drawing: no maker's name, model or photo). Made for one key (deck, needles, night,
 *  language, keys, boost scale) and never changed: bake() prints what stands still on a worker thread, show() draws the rest over it on
 *  the UI thread. The tape, its reels and the readings are CassetteCluster's. Coordinates are the body's (800 x 428, below the
 *  header). bake() must not use `path`, kept() or the shape memo: KeyPath's store belongs to the UI thread. */
final class DeckFace extends ClusterKit {
    static final int SILVER=1,VFD=2,AMBER=3,BOOM=4,POCKET=5,COUNT=6;
    static final String[] NAMES={"기본 데크","은빛 세로바늘","형광 막대","주황 화살표","빨간 붐박스","크림 휴대용"};
    private static final Paint.Align L=Paint.Align.LEFT,C=Paint.Align.CENTER,R=Paint.Align.RIGHT;
    private static final Typeface B=Typeface.DEFAULT_BOLD,N=Typeface.DEFAULT;
    /** The lid {l,t,r,b}, its window, the row of keys, and the two needles (a tap changes what they read). */
    private static final int[][] BAY={null,{152,12,648,274},{370,12,786,264},{14,114,420,416},{262,116,538,308},{12,10,528,318}};
    private static final int[][] WIN={null,{190,22,610,262},{381,22,775,252},{24,124,410,354},{268,122,532,280},{22,18,518,308}};
    private static final int[][] KEYS={null,{312,350,784,414},{14,358,470,416},{434,350,786,416},{262,320,538,412},{12,332,786,414}};
    static final int[][][] NEEDLES={null,{{10,10,144,276},{656,10,790,276}},{{18,274,784,348}},{{434,118,786,238}},{{22,14,220,106},{580,14,778,106}},{{548,212,782,318}}};
    /** Cells that light up: kept lit in a second picture and put down by the piece (null: drawn one by one). */
    private static final int[][] LIT={null,null,{28,30,690,326},{40,82,776,330},{240,71,562,95},{560,130,770,196}};
    private static final float[] TAPE={0,.84f,.80f,.79f,.54f,1f};
    final long key;final int id;private final boolean car,night;private final int[] ks;private final float top;
    private final float[][] keyAt;
    private Bitmap panel,door,lit,down,cone,tape;private Canvas tapeCanvas;private final int[] bay,win,row,box;private final float ts;
    private final int lamp;private boolean baking;
    private CassetteCluster d;   // whose tape and readings (show)
    /** Any thread. car: the needles read the pedal and the boost; top: the boost scale's end (DriveStats.boostTop). */
    DeckFace(long key,int id,boolean car,boolean night,int[] ks,float top){
        this.key=key;this.id=id;this.car=car;this.night=night;this.ks=ks;this.top=top;bay=BAY[id];win=WIN[id];row=KEYS[id];box=LIT[id];ts=TAPE[id];
        lamp=new int[]{0,0xffff5a48,0xff62ecff,0xffff9a2e,0xffffb04a,0xff1b2417}[id];
        keyAt=new float[ks.length][];for(int j=0;j<ks.length;j++)keyAt[j]=keyBox(id,ks.length,j);}
    /** The lid of deck i (body coordinates), for the entry glint. */
    static int[] lid(int i){return BAY[i];}
    @Override protected void draw(Canvas c){}   // drawn through show()
    void drop(){panel=recycle(panel);door=recycle(door);lit=recycle(lit);down=recycle(down);cone=recycle(cone);tape=recycle(tape);tapeCanvas=null;tapeOf=null;super.trim();}
    // ClusterKit's keeps large ones in the UI thread's store
    @Override protected void round(Canvas c,float l,float t,float rr,float b,float rad,int color){p.setStyle(Paint.Style.FILL);p.setColor(color);r.set(l,t,rr,b);c.drawRoundRect(r,rad,rad,p);}

    // ---- materials ----
    private static int shade(int c,float f){int o=c&0xff000000;for(int s=0;s<24;s+=8)o|=Math.min(255,Math.max(0,Math.round(((c>>s)&255)*f)))<<s;return o;}
    private static int alpha(int c,int a){return c&0xffffff|a<<24;}
    private final java.util.Random rnd=new java.util.Random(11);
    private void grad(Canvas c,float l,float t,float rr,float b,float rad,int top,int bot){p.setStyle(Paint.Style.FILL);p.setShader(new LinearGradient(0,t,0,b,top,bot,Shader.TileMode.CLAMP));p.setColor(0xff000000);r.set(l,t,rr,b);c.drawRoundRect(r,rad,rad,p);p.setShader(null);}
    private void plate(Canvas c,float l,float t,float rr,float b,float rad,int color,boolean brushed){
        round(c,l-1,t,rr+1,b+3,rad+1,0x99000000);grad(c,l,t,rr,b,rad,shade(color,1.15f),shade(color,.80f));
        if(brushed){Path q=new Path();r.set(l,t,rr,b);q.addRoundRect(r,rad,rad,Path.Direction.CW);c.save();c.clipPath(q);
            for(float y=t;y<b;y++){int a=rnd.nextInt(24);line(c,l,y,rr,y,1,rnd.nextBoolean()?a<<24|0xffffff:a<<24);}
            for(int i=0;i<(b-t)*3;i++){float y=t+rnd.nextFloat()*(b-t),x=l+rnd.nextFloat()*(rr-l);line(c,x,y,x+40+rnd.nextFloat()*200,y,1,rnd.nextBoolean()?0x10ffffff:0x10000000);}c.restore();}
        outline(c,l+.5f,t+.5f,rr-.5f,b-.5f,rad,1,shade(color,.45f));line(c,l+rad,t+1.5f,rr-rad,t+1.5f,1.5f,night?0x28ffffff:0x80ffffff);}
    private void window(Canvas c,float l,float t,float rr,float b,float rad,int top,int bot,int bezel){grad(c,l-5,t-5,rr+5,b+5,rad+4,shade(bezel,.45f),shade(bezel,1.22f));round(c,l-2,t-2,rr+2,b+2,rad+1,0xff050607);grad(c,l,t,rr,b,rad,top,bot);}
    private void screw(Canvas c,float x,float y,int metal){dot(c,x,y+1,5.5f,0x88000000);dot(c,x,y,5,shade(metal,.9f));line(c,x-3,y-2,x+3,y+2,1.4f,shade(metal,.35f));}

    // ---- keys ----
    private static final String[] WORD={"PREV","PLAY","NEXT","STOP","PAUSE"};
    static float[] keyBox(int id,int n,int j){int[] row=KEYS[id];float w=(row[2]-row[0]+6)/5f,x=row[0]+(5-n)*w/2+j*w;return new float[]{x,row[1],x+w-6,row[3]};}
    private void glyph(Canvas c,int k,float x,float y,float s,int col){
        if(k==3){fill(c,x-s*.8f,y-s*.8f,x+s*.8f,y+s*.8f,col);return;}
        if(k==4){fill(c,x-s*.75f,y-s*.9f,x-s*.2f,y+s*.9f,col);fill(c,x+s*.2f,y-s*.9f,x+s*.75f,y+s*.9f,col);return;}
        if(k==1){tri(c,x+s*.1f,y,s*.85f,s,col);return;}
        int q=k==0?-1:1;tri(c,x-q*s*.65f,y,q*s*.65f,s*.8f,col);tri(c,x+q*s*.65f,y,q*s*.65f,s*.8f,col);}
    private void tri(Canvas c,float x,float y,float w,float h,int col){
        if(col==0)return;Path q=baking?new Path():path;q.reset();q.moveTo(x-w,y-h);q.lineTo(x+w,y);q.lineTo(x-w,y+h);q.close();p.setStyle(Paint.Style.FILL);p.setColor(col);c.drawPath(baking?q:path.kept(),p);}
    private void keyDraw(Canvas c,int k,float[] b,boolean down){
        float l=b[0],t=b[1],rr=b[2],bt=b[3],x=(l+rr)/2;
        if(id==VFD){   // a flat touch plate; the held one is lit
            round(c,l,t,rr,bt,4,down?0xff0e2a30:night?0xff14171b:0xff23272c);outline(c,l+.5f,t+.5f,rr-.5f,bt-.5f,4,1.2f,down?lamp:0xff4a525a);
            glyph(c,k,x,(t+bt)/2,12,down?lamp:night?0xff7f98a0:0xffdfe7ea);return;}
        int face=id==SILVER?night?0xff777c82:0xffe6e8ea:id==AMBER?night?0xff1d1c1b:0xff33302d:id==BOOM?night?0xff6b6f74:0xffd9dcdf:k==1?night?0xff9a4a16:0xffee7a2a:night?0xff5f594c:0xfff3ead6;
        int ink=id==AMBER?night?lamp:0xffffd9a8:id==POCKET&&k==1?0xffffffff:night?0xfff3ead6:0xff1b1c1e;
        round(c,l-2,t-2,rr+2,bt+2,8,night?0xdd000000:0xb0000000);float o=down?4:0,rad=id==POCKET?16:6;
        if(!down)round(c,l,t+4,rr,bt,rad,shade(face,.45f));
        grad(c,l,t+o,rr,bt-6+o,rad,shade(face,down?.80f:1.12f),shade(face,down?.92f:.80f));
        line(c,l+rad,t+o+1.5f,rr-rad,t+o+1.5f,1.5f,night?0x38ffffff:0x99ffffff);
        if(down&&id!=POCKET)fill(c,x-14,bt-13,x+14,bt-9,id==AMBER?lamp:id==SILVER?0xff39d68a:0xffff4b35);
        glyph(c,k,x,(t+bt-(id==BOOM?18:8))/2+o,id==POCKET?15:id==BOOM?12:12,ink);
        if(id==BOOM)fitText(c,WORD[k],x,bt-22+o,11,rr-l-4,ink,C,B);}

    // ---- the needles: level and peak, or pedal and boost ----
    private static boolean music(int k){return k==CassetteCluster.RMS||k==CassetteCluster.PEAK;}
    private float at(int k){DeckMotion m=d.motion;return k==CassetteCluster.RMS?m.rms.value():k==CassetteCluster.PEAK?m.peak.value():k==CassetteCluster.PEDAL?m.throttle.value():m.boost.value();}
    private String name(int k){return k==CassetteCluster.RMS?"RMS":k==CassetteCluster.PEAK?"PEAK":t(k==CassetteCluster.PEDAL?"가속 페달":"부스트");}
    private final int[] shown={Integer.MIN_VALUE,Integer.MIN_VALUE};private final String[] words=new String[2];
    /** The number under needle i, in words only when it changes. */
    private String reading(int k){
        int i=k==left()?0:1;float x=music(k)?d.db[k==CassetteCluster.RMS?0:1]:k==CassetteCluster.PEDAL?d.v(9):d.v(Telemetry.BOOST);
        int q=Float.isNaN(x)?Integer.MAX_VALUE:Float.isInfinite(x)?-99999:Math.round(x*(music(k)?10:k==CassetteCluster.PEDAL?1:100));
        if(q!=shown[i]||words[i]==null){shown[i]=q;words[i]=music(k)?CassetteCluster.decibel(x):k==CassetteCluster.PEDAL?fmt("%.0f",x)+" %":fmt("%.2f",x)+" bar";}
        return words[i];}
    private static float red(int k){return music(k)?5f/6:DeckMotion.RED_FRACTION;}
    private float[] marks(int k){int n=music(k)?7:k==CassetteCluster.PEDAL?6:(int)(top*2)+1;float[] f=new float[n];for(int i=0;i<n;i++)f[i]=k==CassetteCluster.BOOST?(.2f+.5f*i)/(top+.2f):i/(float)(n-1);return f;}
    private String mark(int k,int i){return music(k)?String.valueOf((k==CassetteCluster.PEAK?DeckMotion.Scale.PEAK:DeckMotion.Scale.RMS).marks[i]):k==CassetteCluster.PEDAL?String.valueOf(i*20):Fmt.f("%.1f",i*.5f);}
    private int left(){return car?CassetteCluster.PEDAL:CassetteCluster.RMS;}
    private int right(){return car?CassetteCluster.BOOST:CassetteCluster.PEAK;}

    /** 은빛: a needle up and down, its axis outside the window: dir 1 on the left, -1 on the right. */
    private void tall(Canvas c,int k,int l,int dir,boolean still){
        int w=122,t=16,b=270;float piv=dir>0?l-6:l+w+6,cy=140,rad=78,sw=116;int ink=night?0xff2b1808:0xff2a2118,redInk=0xffc3241a;
        if(still){window(c,l,t,l+w,b,5,night?0xffffd993:0xfffaf2dc,night?0xffc98c3c:0xffe4d5ae,night?0xff5a6066:0xffb9bec2);
            for(int i=0;i<=40;i++){float f=i/40f;arm(c,piv,cy,dir,(f-.5f)*sw,rad,rad+5,1,f>=red(k)-.001f?redInk:ink);}
            float pf=0;for(int i=0;i<=30;i++){float f=i/30f;if(i>0){float a=(pf-.5f)*sw,q=(f-.5f)*sw;line(c,vx(piv,dir,a,rad),vy(cy,a,rad),vx(piv,dir,q,rad),vy(cy,q,rad),f>red(k)?4:1.6f,f>red(k)?redInk:ink);}pf=f;}
            float[] m=marks(k);for(int i=0;i<m.length;i++){float a=(m[i]-.5f)*sw;arm(c,piv,cy,dir,a,rad,rad+9,2.2f,m[i]>=red(k)-.001f?redInk:ink);text(c,mark(k,i),vx(piv,dir,a,rad+22),vy(cy,a,rad+22)+5,15,m[i]>=red(k)-.001f?redInk:ink,C,B);}
            fitText(c,name(k),l+w/2f,38,16,w-12,ink,C,B);return;}
        text(c,reading(k),l+w/2f,260,17,ink,C,B);
        c.save();c.clipRect(l+1,t+1,l+w-1,b-1);float a=(at(k)-.5f)*sw;
        line(c,piv,cy+3,vx(piv,dir,a,rad+6),vy(cy,a,rad+6)+3,3,0x40301808);line(c,piv,cy,vx(piv,dir,a,rad+6),vy(cy,a,rad+6),2.6f,0xff17120e);arm(c,piv,cy,dir,a,rad-14,rad+6,2.8f,redInk);dot(c,piv,cy,15,0xff17120e);c.restore();}
    private static float vx(float piv,int dir,float a,float q){return piv+dir*(float)Math.cos(Math.toRadians(a))*q;}
    private static float vy(float cy,float a,float q){return cy-(float)Math.sin(Math.toRadians(a))*q;}
    private void arm(Canvas c,float piv,float cy,int dir,float a,float q0,float q1,float w,int col){line(c,vx(piv,dir,a,q0),vy(cy,a,q0),vx(piv,dir,a,q1),vy(cy,a,q1),w,col);}

    /** 주황 · 붐박스: a needle in a fan. */
    private void fan(Canvas c,int k,int l,int t,int rr,int b,float drop,float rad,float sw,boolean still){
        float cx=(l+rr)/2f,cy=b+drop;boolean dark=id==AMBER;int ink=dark?lamp:0xff2a2118,hot=dark?0xffff4a26:0xffc3241a;
        if(still){if(dark)window(c,l,t,rr,b,6,0xff17100a,0xff070504,night?0xff2a2826:0xff4a4642);else window(c,l,t,rr,b,5,night?0xffffd993:0xfffaf2dc,night?0xffc98c3c:0xffe4d5ae,0xff2a2c2f);
            r.set(cx-rad,cy-rad,cx+rad,cy+rad);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setColor(ink);c.drawArc(r,-90-sw/2,sw*red(k),false,p);p.setStrokeWidth(4);p.setColor(hot);c.drawArc(r,-90-sw/2+sw*red(k),sw*(1-red(k)),false,p);p.setStyle(Paint.Style.FILL);
            float[] m=marks(k);for(int i=0;i<m.length;i++){float a=(m[i]-.5f)*sw;int col=m[i]>=red(k)-.001f?hot:ink;line(c,px(cx,rad,a),py(cy,rad,a),px(cx,rad+7,a),py(cy,rad+7,a),2,col);text(c,mark(k,i),px(cx,rad+16,a),py(cy,rad+16,a)+4,13,col,C,B);}
            return;}
        text(c,name(k),l+8,b-7,13,ink,L,B);text(c,reading(k),rr-8,b-7,13,ink,R,B);
        c.save();c.clipRect(l+1,t+1,rr-1,b-22);float a=(at(k)-.5f)*sw;line(c,cx,cy,px(cx,rad+4,a),py(cy,rad+4,a),2.4f,dark?0xffffe2bd:0xff17120e);c.restore();}

    /** 형광: a row of cells, its numbers below. */
    private static final int CELLS=52;
    private void strip(Canvas c,int k,int y,boolean still){
        float x0=150,x1=690,st=(x1-x0)/CELLS;int hot=0xffff5a3c;
        if(still){for(int i=0;i<CELLS;i++)fill(c,x0+i*st,y,x0+i*st+st-2.4f,y+13,(i+.5f)/CELLS>=red(k)?full?hot:0xff34140e:full?lamp:0xff10292e);if(full)return;
            float[] m=marks(k);for(int i=0;i<m.length;i++)text(c,mark(k,i),x0+m[i]*(x1-x0-2),y+26,12,m[i]>=red(k)-.001f?hot:0xff8fd6e0,C,N);return;}
        fitText(c,name(k),26,y+13,16,114,lamp,L,B);text(c,reading(k),776,y+13,15,lamp,R,B);
        piece(c,(int)x0,y-1,Math.round(x0+Math.round(at(k)*CELLS)*st),y+14);}
    /** 휴대용: twelve lamps. */
    private void leds(Canvas c,int k,int y,boolean still){
        for(int i=0;i<12;i++){float x=562+i*18.6f;int col=i/11f>=red(k)-.001f?0xffff4a32:i>=7?0xffffc23c:0xff4be07c;
            if(still){dot(c,x,y,7,night?0xff14130f:0xff6b6454);dot(c,x,y,5.5f,shade(col,night?.16f:.30f));}
            else if(at(k)*12>i+.02f){dot(c,x,y,8.5f,alpha(col,70));dot(c,x,y,5.5f,col);}}
        if(!still){int ink=night?0xffe9dfc8:0xff2b2820;fitText(c,name(k),554,y-14,15,110,ink,L,B);text(c,reading(k),774,y-14,15,ink,R,B);}}

    // ---- the analyser ----
    private boolean full;   // bake(): every cell lit, for `lit`
    /** A piece of the lit picture over the unlit one. */
    private void piece(Canvas c,int l,int t,int rr,int b){if(rr>l&&b>t)blit(c,lit,l-box[0],t-box[1],rr-l,b-t,l,t,rr,b);}
    private void bars(Canvas c,float l,float t,float rr,float b,int n,int rows,int kind,int on,int off,int hot,String[] hz,int hzInk){
        float w=(rr-l)/n,ch=(b-t)/rows;int m=32/n;
        if(baking){for(int i=0;i<n;i++){float x=l+i*w;
            if(kind==0){round(c,x+w/2-2.5f,t,x+w/2+2.5f,b,2.5f,off);continue;}   // a thin post
            for(int q=0;q<rows;q++){float y=b-(q+1)*ch;int col=!full?off:q>=rows-3?hot:on;if(kind==2)dot(c,x+w/2,y+ch/2,Math.min(w,ch)*.40f,col);else fill(c,x+1,y+1.2f,x+w-1.5f,y+ch-.8f,col);}}
            return;}
        if(hz==null)return;
        for(int i=0;i<n;i++){float v=0,cap=0,x=l+i*w;for(int j=0;j<m;j++){v=Math.max(v,d.bars[i*m+j]);cap=Math.max(cap,d.caps[i*m+j]);}
            if(kind==0){float cx=x+w/2;if(v>0)round(c,cx-2.5f,b-(b-t)*v,cx+2.5f,b,2.5f,on);if(cap>0)fill(c,cx-5,b-(b-t)*cap-2,cx+5,b-(b-t)*cap+1,hot);continue;}
            int up=Math.round(v*rows),cq=Math.round(cap*rows)-1;piece(c,Math.round(x),Math.round(b-up*ch),Math.round(x+w),(int)b);
            if(kind==1&&cq>=up&&cq>=0)fill(c,x+1,b-(cq+1)*ch+1.2f,x+w-1.5f,b-cq*ch-.8f,hot);}
        if(hzInk!=0)for(int i=0;i<hz.length;i++)text(c,hz[i],l+(i*5+.5f)*(rr-l)/32,b+14,12,hzInk,i==0?L:C,N);}

    // ---- the words in the windows ----
    private String status,side,source,elapsed="--:--",remain="--:--";private long second=-1,rest=-1;private float progress;private boolean playing;
    private void read(boolean has,boolean known){
        MediaState.Snapshot m=d.music;playing=d.motion.playing;boolean end=known&&m.positionMs>=m.durationMs,paused=has&&m.playState==0&&!end;
        status=playing?"PLAY":end?"END":paused?"PAUSE":has?"READY":"STOP";side=!has?"":d.motion.sideB?"SIDE B":"SIDE A";source=m==null||m.source.isEmpty()?"TAPE":m.source;
        long pos=known?Math.min(m.positionMs,m.durationMs):has?m.positionMs:-1;long a=pos<0?-1:pos/1000,z=known?m.durationMs-a*1000:-1;
        if(a!=second){second=a;elapsed=pos<0?"--:--":CassetteCluster.mmss(pos);}if(z!=rest){rest=z;remain=z<0?"--:--":"-"+MediaState.time(z);}progress=known?d.motion.wound:0;}
    /** Only the way the tape runs is lit; neither while it turns over. */
    private boolean out;   // the tape is out: no side
    private void arrows(Canvas c,float x,float y,float gap,float s,int on,int off){boolean b=d.motion.sideB,go=playing&&!out&&!d.motion.reversing();
        tri(c,x-gap,y,-s*.8f,s,go&&b?on:off);tri(c,x+gap,y,s*.8f,s,go&&!b?on:off);}
    private void track(Canvas c,float l,float rr,float y,float h,int on,int off){fill(c,l,y,rr,y+h,off);if(progress>0)fill(c,l,y,l+(rr-l)*progress,y+h,on);}
    private void art(Canvas c,float x,float y,float s){Bitmap a=d.coverLoading?null:d.artwork;if(a==null)return;r.set(x,y,x+s,y+s);c.drawBitmap(a,null,r,d.coverPaint);outline(c,x,y,x+s,y+s,0,1,0x66ffffff);}
    private void time(Canvas c,float x,float y,float h,int on,int off){segGlow=id==POCKET?0:2;seg7(c,elapsed,x,y,h,on,off,true);segGlow=0;}

    // ---- the panel ----
    /** Worker thread. In full colour, then once to 16 bits (as CarAudioFace). */
    void bake(){
        baking=true;Bitmap work=bitmap(800,428);Canvas c=new Canvas(work);c.drawColor(0xff08090a);
        int silver=night?0xff555a60:0xffc6cace,black=night?0xff131518:0xff25282c;
        switch(id){
            case SILVER:plate(c,4,3,796,424,8,silver,true);tall(c,left(),16,1,true);tall(c,right(),662,-1,true);
                window(c,18,290,298,412,5,0xff120b0c,0xff060304,silver);window(c,316,290,784,336,5,0xff120b0c,0xff060304,silver);
                bars(c,28,300,288,390,16,1,0,0xffff5a48,0xff34191a,0xffffd0a0,null,0);break;
            case VFD:plate(c,4,3,796,424,4,black,false);grad(c,6,5,794,150,4,0x24ffffff,0x02ffffff);
                window(c,18,18,354,262,3,0xff061114,0xff020607,black);window(c,18,276,784,346,3,0xff061114,0xff020607,black);window(c,486,360,784,414,3,0xff061114,0xff020607,black);break;
            case AMBER:plate(c,4,3,796,424,12,night?0xff181614:0xff2f2b28,true);window(c,20,14,784,102,6,0xff1a1008,0xff080502,black);
                fan(c,left(),436,120,606,236,-12,66,112,true);fan(c,right(),616,120,784,236,-12,66,112,true);window(c,436,250,784,338,5,0xff140c06,0xff060301,black);tri(c,322,48,-19.2f,24,0xff3a2410);tri(c,478,48,19.2f,24,0xff3a2410);break;
            case BOOM:{int red=night?0xff541410:0xffc42a20;plate(c,4,3,796,424,30,red,false);grad(c,10,7,790,70,24,night?0x18ffffff:0x40ffffff,0x04ffffff);
                round(c,14,10,786,108,18,0xff101113);fan(c,left(),26,18,216,102,34,96,84,true);fan(c,right(),584,18,774,102,34,96,84,true);window(c,230,20,570,100,5,0xff120d06,0xff060402,0xff2a2c2f);
                speaker(c,134,264);speaker(c,666,264);break;}
            default:{int cream=night?0xff4f4a3e:0xffe9dfc6;plate(c,4,3,796,424,24,cream,false);
                window(c,548,18,780,206,8,night?0xff58d7bd:0xffb7c4a6,night?0xff2f9c88:0xff9aa98a,night?0xff2c2a24:0xff8d8672);
                leds(c,left(),250,true);leds(c,right(),300,true);}
        }
        // the bay behind the lid: dark, with the two spindles
        round(c,bay[0]-4,bay[1]-4,bay[2]+4,bay[3]+4,6,0xff030303);grad(c,bay[0],bay[1],bay[2],bay[3],3,0xff17130f,0xff0a0807);
        float cx=(win[0]+win[2])/2f,cy=(win[1]+win[3])/2f-8*ts;for(int s=-1;s<=1;s+=2){float x=cx+s*107*ts-1;dot(c,x,cy,24*ts,0xff050404);ring(c,x,cy,23*ts,1.5f,0xff5c5146);dot(c,x,cy,13*ts,0xff4b443d);dot(c,x,cy,6*ts,0xffa99f90);}
        fill(c,cx-60*ts,win[3]-26*ts,cx+60*ts,win[3]-4,0xff3a342d);
        for(int j=0;j<ks.length;j++)keyDraw(c,ks[j],keyAt[j],false);
        if(box!=null){cells(c);panel=half(work,0,0,800,428);full=true;cells(c);full=false;lit=half(work,box[0],box[1],box[2],box[3]);}else panel=half(work,0,0,800,428);
        if(ks.length>0){for(int j=0;j<ks.length;j++)keyDraw(c,ks[j],keyAt[j],true);down=half(work,row[0]-DOWN,row[1]-DOWN,row[2]+DOWN,row[3]+DOWN);}
        recycle(work);cover();
        if(id==BOOM){cone=bitmap(2*CONE,2*CONE);Canvas q=new Canvas(cone);p.setShader(new RadialGradient(CONE-10,CONE-10,CONE*1.5f,night?0xff777b80:0xffe4e6e8,night?0xff26282a:0xff6a6e72,Shader.TileMode.CLAMP));p.setColor(0xff000000);q.drawCircle(CONE,CONE,CONE-.5f,p);p.setShader(null);}
        baking=false;}
    private static final int DOWN=4,CONE=40;
    private static Bitmap half(Bitmap from,int l,int t,int rr,int b){Bitmap o=opaqueBitmap(rr-l,b-t);new Canvas(o).drawBitmap(from,-l,-t,new Paint(Paint.DITHER_FLAG));return o;}
    /** The cells of this deck, unlit or all lit (full). */
    private void cells(Canvas c){
        if(id==VFD){bars(c,28,30,344,238,16,18,1,lamp,0xff0d2226,0xffff5a3c,null,0);strip(c,left(),281,true);strip(c,right(),313,true);}
        else if(id==AMBER){bars(c,444,258,776,330,32,8,2,lamp,0xff2a190a,0xffff4a26,null,0);for(int i=0;i<61;i++)fill(c,40+i*12,82,49+i*12,92,full?lamp:0xff2a190a);}
        else if(id==BOOM)bars(c,240,71,562,95,32,6,1,0xffffb04a,0xff2c1f0e,0xffff5a34,null,0);
        else{int ink=night?0xff06241d:0xff1b2417;bars(c,560,130,770,196,16,9,1,ink,night?0x18062a20:0x141b2417,ink,null,0);}}
    private void speaker(Canvas c,float x,float y){
        int rim=night?0xff70757a:0xffd5d8db;dot(c,x,y+3,120,0x66000000);dot(c,x,y,118,rim);ring(c,x,y,113,1.5f,shade(rim,.5f));dot(c,x,y,110,0xff0c0d0e);
        p.setShader(new RadialGradient(x,y,108,new int[]{0xff0b0b0c,0xff26282b,0xff121314,0xff2c2f32},new float[]{0,.55f,.82f,1},Shader.TileMode.CLAMP));p.setColor(0xff000000);c.drawCircle(x,y,104,p);p.setShader(null);
        for(float q=46;q<100;q+=9)ring(c,x,y,q,1,0x30ffffff);for(int i=0;i<4;i++)screw(c,px(x,111,45+90*i),py(y,111,45+90*i),rim);}
    /** The lid: its frame and the window one sees through. */
    private void cover(){
        int w=bay[2]-bay[0],h=bay[3]-bay[1];door=bitmap(w,h);Canvas c=new Canvas(door);c.translate(-bay[0],-bay[1]);
        int frame=id==SILVER?night?0xff62676d:0xffd6d9dc:id==VFD?night?0xff1a1d21:0xff2c3035:id==AMBER?night?0xff211e1b:0xff3a3531:id==BOOM?night?0xff2b2d30:0xff34373b:night?0xff5e5849:0xfff5ecd8;
        plate(c,bay[0],bay[1],bay[2],bay[3]-2,id==POCKET?16:5,frame,id==SILVER);
        int[] none=new int[(win[2]-win[0])*(win[3]-win[1])];java.util.Arrays.fill(none,night?0x2a0b0d10:0x160b0d10);
        door.setPixels(none,0,win[2]-win[0],win[0]-bay[0],win[1]-bay[1],win[2]-win[0],win[3]-win[1]);
        outline(c,win[0]-1,win[1]-1,win[2]+1,win[3]+1,2,3,0xff090a0b);
        Path q=new Path();float x=win[0]+(win[2]-win[0])*.60f;q.moveTo(x,win[1]);q.lineTo(x+70*ts,win[1]);q.lineTo(x-20*ts,win[3]);q.lineTo(x-90*ts,win[3]);q.close();p.setColor(night?0x08ffffff:0x12ffffff);c.drawPath(q,p);
        int ink=id==SILVER||id==POCKET?0xff2a2c2e:0xffc9ced2;
        if(id==AMBER){text(c,"AUTO REVERSE",217,394,17,lamp,C,B);line(c,40,387,130,387,1.5f,0xff6b5a48);line(c,304,387,394,387,1.5f,0xff6b5a48);}
        if(id==BOOM)text(c,"STEREO",400,299,13,ink,C,B);}

    // ---- a frame ----
    private boolean press(int k,boolean on){return on||k==d.tapKey&&now<d.tapUntil;}
    /** UI thread, over the body. lift: 0 the lid shut on the tape, 1 the tape away (CassetteCluster). */
    void show(Canvas c,CassetteCluster of,String[] hz,boolean has,boolean known,float lift){
        d=of;now=d.now;read(has,known);out=lift>0;if(out)side="";
        c.save();c.translate(0,52);c.drawBitmap(panel,0,0,null);
        int pressed=playing?1:has&&d.music.playState==0&&(!known||d.music.progress()<1)?4:-1;
        for(int j=0;j<ks.length;j++)if(press(ks[j],ks[j]==pressed)){float[] b=keyAt[j];int l=Math.round(b[0])-DOWN,rr=Math.round(b[2])+DOWN;   // the row's gaps are 6: half to each key is enough
            blit(c,down,l-row[0]+DOWN,0,rr-l,down.getHeight(),l,row[1]-DOWN,rr,row[3]+DOWN);}
        int k0=left(),k1=right();
        switch(id){
            case SILVER:tall(c,k0,16,1,false);tall(c,k1,662,-1,false);
                bars(c,28,300,288,390,16,1,0,0xffff5a48,0xff34191a,0xffffd0a0,hz,0xffd8b3a6);
                time(c,328,299,27,0xffffb39a,0xff2c1513);text(c,remain,456,321,18,0xffffb39a,L,B);
                arrows(c,563,313,40,10,0xff39f09a,0xff2c3a33);text(c,side,563,319,15,0xffffd9cc,C,B);fitText(c,source,774,319,15,140,0xffd8b3a6,R,B);track(c,326,774,330,3,0xffff5a48,0xff34191a);break;
            case VFD:bars(c,28,30,344,238,16,18,1,lamp,0,0xffff5a3c,hz,0xff8fd6e0);strip(c,k0,281,false);strip(c,k1,313,false);
                time(c,496,369,26,lamp,0xff0d2226);arrows(c,646,382,38,10,lamp,0xff17363c);text(c,side,646,388,15,lamp,C,B);text(c,status,774,382,13,0xffff8a5c,R,B);fitText(c,source,774,400,13,66,0xff8fd6e0,R,N);track(c,498,772,406,4,lamp,0xff0d2226);break;
            case AMBER:{boolean pic=d.artwork!=null&&!d.coverLoading;int x=pic?100:40;art(c,24,20,76);time(c,x+12,26,40,lamp,0xff2a190a);
                arrows(c,400,48,78,24,lamp,0);text(c,side,400,57,25,0xffffd9a8,C,B);
                text(c,remain,772,46,24,lamp,R,B);fitText(c,source,772,70,15,120,0xffffc98a,R,B);text(c,status,760-Math.min(120,width(source,15,B)),70,15,0xffffc98a,R,B);
                piece(c,x,82,x+Math.round(progress*(772-x)/12)*12,92);
                fan(c,k0,436,120,606,236,-12,66,112,false);fan(c,k1,616,120,784,236,-12,66,112,false);bars(c,444,258,776,330,32,8,2,lamp,0,0,hz,0);break;}
            case BOOM:{String title=d.music==null?"":d.music.title;fan(c,k0,26,18,216,102,34,96,84,false);fan(c,k1,584,18,774,102,34,96,84,false);
                marquee(c,title.isEmpty()?t("재생 중인 곡 없음"):title,240,42,212,19,0xffffd9a0,B,40);text(c,elapsed,562,42,19,0xffffb04a,R,B);
                arrows(c,535,59,20,6,0xffffb04a,0xff3a2a14);text(c,out?"":d.motion.sideB?"B":"A",535,64,14,0xffffd9a0,C,B);fitText(c,source,240,64,14,170,0xffc99a5c,L,N);text(c,remain,500,64,14,0xffc99a5c,R,N);
                bars(c,240,71,562,95,32,6,1,0xffffb04a,0,0xffff5a34,hz,0);
                float low=0;if(hz!=null)for(int i=0;i<6;i++)low+=d.bars[i]/6;   // the speakers' middles come out with the low bands
                for(int i=-1;i<=1;i+=2){float x=400+i*266,q=34+low*5;dot(c,x+1,264+3,q+3,0x88000000);r.set(x-q,264-q,x+q,264+q);c.drawBitmap(cone,null,r,d.coverPaint);}break;}
            default:{int ink=night?0xff06241d:0xff1b2417,off=night?0x18062a20:0x141b2417;
                text(c,status,560,42,17,ink,L,B);arrows(c,730,36,36,9,ink,night?0x40062a20:0x331b2417);text(c,side,730,42,15,ink,C,B);
                time(c,560,58,48,ink,off);text(c,remain,770,80,17,ink,R,B);fitText(c,source,770,104,15,72,ink,R,N);
                track(c,560,770,116,5,ink,night?0x30062a20:0x281b2417);bars(c,560,130,770,196,16,9,1,ink,0,ink,hz,0);leds(c,k0,250,false);leds(c,k1,300,false);}
        }
        mouth(c,lift);c.restore();
    }

    // ---- the lid and the tape ----
    private static final int COLS=6,ROWS=10;private final float[] mesh=new float[(COLS+1)*(ROWS+1)*2];private float edgeY,edgeK;
    private Object tapeOf,tapePrint;
    private static float ease(float x){x=clamp(x,0,1);return x*x*(3-2*x);}
    /** Lift 0 .. .35 opens the lid, .38 .. 1 takes the tape up and away. */
    private void mouth(Canvas c,float lift){
        float cx=(win[0]+win[2])/2f,cy=(win[1]+win[3])/2f,tw=480*ts,th=282*ts;
        if(lift<=0){tapeOf=null;c.save();c.clipRect(win[0],win[1],win[2],win[3]);c.translate(cx-274*ts,cy-208*ts);c.scale(ts,ts);d.drawTape(c);c.restore();c.drawBitmap(door,bay[0],bay[1],null);return;}
        float open=ease(lift/.35f),go=(lift-.38f)/.62f,up=ease(go),a=(float)Math.toRadians(34*open),h=bay[3]-bay[1];
        if(go<1){
            Object of=d.mounted==null?this:d.mounted;
            if(tape==null){tape=bitmap(480,282);tapeCanvas=new Canvas(tape);tapeCanvas.translate(-34,-67);tapeOf=null;}
            if(tapeOf!=of||tapePrint!=d.palette){tapeOf=of;tapePrint=d.palette;tape.eraseColor(0);d.drawTape(tapeCanvas);}   // one picture a trip: the reels stand still
            float size=1+.10f*up,move=up*(bay[3]+24),lean=a*.85f*(1-up*.8f),thick=74*ts*(float)Math.sin(a*(1-up));
            c.save();if(go<=0)c.clipRect(bay[0],0,bay[2],bay[3]);
            edge(cy-th/2,lean,h);float l=cx-tw/2*edgeK*size,rr=cx+tw/2*edgeK*size,y=edgeY-move;
            path.reset();path.moveTo(l+thick*.3f,y-thick);path.lineTo(rr-thick*.3f,y-thick);path.lineTo(rr,y+1);path.lineTo(l,y+1);path.close();poly(c,d.palette==null?0xff2a221c:mix(d.palette.trim,0xff6f6a66,.35f));   // its top edge
            lean(c,tape,cx,tw*size,cy-th/2,cy+th/2,lean,h,-move);c.restore();}
        float w=bay[2]-bay[0],x=(bay[0]+bay[2])/2f,lip=9*(float)Math.sin(a)/(float)Math.sin(Math.toRadians(34));
        lean(c,door,x,w,bay[1],bay[3],a,h,0);edge(bay[1],a,h);
        fill(c,x-w/2*edgeK,edgeY-lip,x+w/2*edgeK,edgeY+1,id==POCKET||id==SILVER?0xff8d9094:0xff4a4e53);line(c,x-w/2*edgeK,edgeY-lip,x+w/2*edgeK,edgeY-lip,1.5f,0xffd5d8da);
    }
    /** Where height y of a face leaning out by a round the lid's bottom edge lands (edgeY), and how much larger it looks (edgeK). */
    private void edge(float y,float a,float h){float up=bay[3]-y,hz=bay[1]+h*.42f;edgeK=1/(1-up*(float)Math.sin(a)/(h*4.2f));edgeY=hz+(bay[3]-up*(float)Math.cos(a)-hz)*edgeK;}
    /** Picture b, w wide round cx, leaning: one drawBitmapMesh (the way of upstream's DeckDoor). */
    private void lean(Canvas c,Bitmap b,float cx,float w,float y0,float y1,float a,float h,float dy){
        int n=0;for(int i=0;i<=ROWS;i++){edge(y0+(y1-y0)*i/ROWS,a,h);for(int j=0;j<=COLS;j++){mesh[n++]=cx+w*edgeK*(j/(float)COLS-.5f);mesh[n++]=edgeY+dy;}}
        c.drawBitmapMesh(b,COLS,ROWS,mesh,0,null,0,d.coverPaint);}
    /** The key under x, y (body coordinates), NEEDLE_TAP for the needles, -1 nothing. */
    static final int NEEDLE_TAP=9;
    static int hit(int id,int[] ks,float x,float y){
        for(int j=0;j<ks.length;j++)if(in(keyBox(id,ks.length,j),x,y))return ks[j];
        for(int[] q:NEEDLES[id])if(x>=q[0]&&x<=q[2]&&y>=q[1]&&y<=q[3])return NEEDLE_TAP;
        return -1;}
}
