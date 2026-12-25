package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;

/**
 * 트리플 게이지 (ClusterPicker.TRIPLE, owner 2026-12-23): three round needle gauges side by side, the reading in large figures and
 * this drive's 최고값 (Peaks) under each. All of it is drawn by code (no maker's art, name or logo). The dials are ClusterKit's
 * still layer; a frame draws the needles, the peak marks, the warning lamps and the figures. Hold a gauge to give it another
 * value (Tiles.TRIPLE, TilePicker.dials). No figure above y 106, where the guidance band comes. The needle sweeps the scale once
 * on arriving (entryPhase, 화면 전환 효과), the figures and lamps stay live meanwhile.
 */
final class TripleCluster extends ClusterKit {
    /** The dials' colour (화면 옵션, pit_vehicle_ui triple_look): the theme's, or the gauge's own. */
    static final int THEME=0,WHITE=1,RED=2,BLUE=3,COLOURS=4;
    static int style;
    static int validStyle(int s){return s>=0&&s<COLOURS?s:THEME;}
    /** Dial centres and radius (Pages.ownPort cuts the phone's upright pieces between them). */
    static final float[] X={136,400,664};static final float Y=238,R0=120;
    private static final int BG=0xff06080a,CELL=0xff0c1216,EDGE=0xff1f2a31,   // the 부스트 page's ground and cards (owner 12-23: one app with its neighbours)
        PEAK=0xffffd23f,HOT=0xffff3020,WARM=0xffffa628,INK=0xfff2f5f7,HUB=0xff16181a,HUB_RIM=0xff555b61,HUB_IN=0xff2c3033;
    private static final float A0=180,SW=270;   // clockwise from 12 o'clock: 6 o'clock round to 3 o'clock
    private static final int MINORS=10;         // marks to a numbered one, the fifth of them a middle size

    @Override boolean showsMusic(){return true;}   // no track-change card over the dials (owner)

    private int ink,glow,nee;
    private void pick(){
        themeLook();
        switch(validStyle(style)){
            case WHITE:ink=0xfff1f6fd;glow=0xff6ea6f0;nee=0xffff4a2a;break;
            case RED:ink=0xffff8a76;glow=0xffff2414;nee=0xfff6f7f8;break;
            case BLUE:ink=0xff9be4ff;glow=0xff0a8cff;nee=0xffff4a2a;break;
            default:{ink=mix(0xffffffff,thAcc,.55f);glow=thAcc;int r=thAcc>>16&255,g=thAcc>>8&255,b=thAcc&255;
                nee=r>190&&g<130&&b<150?0xfff6f7f8:0xffff4a2a;}   // a red theme: a white needle, so it leaves the scale
        }
    }

    // ---- scales (Tiles.DIALS' signals) ----
    private float lo(int s){return s==Telemetry.BOOST?BoostCluster.LO:s==1?50:s==2?20:s==Telemetry.BAT_VOLTAGE?10:0;}
    private float hi(int s){return s==Telemetry.BOOST?boostTop():s==1?150:s==2?120:s==Telemetry.BAT_VOLTAGE?16:s==Tiles.CLUTCH?250:s==Telemetry.CAT_TEMP?1000:s==0?(prof.maxRpm>0?prof.maxRpm:8000)/1000f:100;}
    static float major(int s){return s==Telemetry.BOOST?.5f:s==Telemetry.BAT_VOLTAGE||s==0?1:s==Tiles.CLUTCH?50:s==Telemetry.CAT_TEMP?200:20;}
    /** Where the scale turns red: Tiles.level's red, the redline; NaN for none. */
    private float red(int s){return s==1?130:s==2?110:s==Telemetry.INTAKE?80:s==Tiles.CLUTCH?Telemetry.CLUTCH_HOT:s==0?prof.redline/1000f:Float.NaN;}
    private int level(int s,float v){return s==Tiles.CLUTCH?Telemetry.clutchLevel(v):s==0?(v*1000>=prof.redline?2:0):Tiles.level(s,v);}
    private static String name(int s){return s==Telemetry.BOOST?t("부스트"):s==1?t("유온"):s==2?t("냉각수"):s==Tiles.CLUTCH?t("클러치"):s==Telemetry.INTAKE?t("흡기"):s==Telemetry.CAT_TEMP?t("촉매"):s==Telemetry.BAT_VOLTAGE?t("전압"):s==Telemetry.ENGINE_LOAD?t("부하"):"RPM";}
    private static String unit(int s){return s==0?"×1000":Tiles.unit(s);}
    /** The reading; 0 in thousands, as the scale counts; the clutches' hotter one. */
    private float val(int s){
        if(s==Tiles.CLUTCH){float a=v(Telemetry.CLUTCH_ODD),b=v(Telemetry.CLUTCH_EVEN);return Float.isNaN(a)?b:Float.isNaN(b)?a:Math.max(a,b);}
        float x=v(s);return s==0?x/1000:x;
    }
    private static float peak(int s){return Peaks.value(s==Tiles.CLUTCH?Peaks.DCT2:s);}
    private static String num(int s,float x){return s==0?fmt("%.0f",RpmText.step(x)):s==Telemetry.BOOST?fmt("%.2f",Math.abs(x)<.005f?0:x):fmt(s==Telemetry.BAT_VOLTAGE?"%.1f":"%.0f",x);}
    private float frac(int s,float x){return clamp((x-lo(s))/(hi(s)-lo(s)),0,1);}
    private static Typeface face(){Typeface f=LambdaCluster.FACE_BOLD;return f!=null?f:Typeface.DEFAULT_BOLD;}

    @Override protected void draw(Canvas c){
        pick();long k=key(key(key(key(0x3d,ink),glow),boostTop()),prof.redline+prof.maxRpm+(noted?.5f:0));
        for(int i=0;i<3;i++){int s=Tiles.signal(Tiles.TRIPLE,i,prof);k=key(key(key(k,s),name(s).hashCode()),Math.round(width("1000",17.2f,face())*64));}
        if(k!=shKey){shKey=k;shN=0;for(int i=0;i<3;i++)figures(i,Tiles.signal(Tiles.TRIPLE,i,prof));}
        still(c,k);
        for(int i=0;i<3;i++){c.save();seat(c,i);live(c,X[i],Y,R0,i,Tiles.signal(Tiles.TRIPLE,i,prof));c.restore();}
    }
    /** A card's width; a phone lying down has the three ex wider. */
    private static float wide(){return (768+ex)/3;}
    /** 폰 가로: dial i with its figures larger, in the middle of its wider card (60 to 472). */
    private static void seat(Canvas c,int i){
        if(ey>0){if(i>0)c.translate(8+(i-.5f)*pair()+(i-1)*8-X[i],low()-106);else{float k=big()/R0;c.translate((800+ex)/2,72+big());c.scale(k,k);c.translate(-X[0],-Y);}return;}
        if(ex<=0)return;
        float w=wide(),k=Math.min(1.2f,(w-16)/(2*R0));
        c.translate(8+i*(w+8)+w/2,266-164*k+R0*k);c.scale(k,k);c.translate(-X[i],-Y);   // 328 from a dial's top to its 최고값's foot
    }
    /** 폰 세로 up to 18:9 (Shapes: ex, ey): the first dial as large as the page is wide, its reading and its 최고값 in the two lower corners
     *  of its card, the other two cards under it as the car has them. Their top and width; the reading's size; the large dial's radius, clear of the reading. */
    private static float low(){return 106+ey;}
    private static float pair(){return (776+ex)/2;}
    private static float cornerZ(){return clamp(73+(low()-568)*.185f,60,110);}
    private static float big(){float z=cornerZ(),d=low()-24-z*.74f-72,x=Math.max(0,(800+ex)/2-24-2.45f*z);return Math.min(Math.min((760+ex)/2,(low()-92)/2),(d*d+x*x-64)/(2*d+16));}
    @Override void trim(){super.trim();shN=0;java.util.Arrays.fill(sh,null);}

    // ---- the still dial ----
    /** The faces' gradients in drawing order, kept until the dials change: the upright phone draws the dials every frame. */
    private final Shader[] sh=new Shader[32];private int shN,shAt;private long shKey;
    private boolean had(){return shAt<shN;}
    private Shader keep(Shader s){sh[shAt]=s;shN=++shAt;return s;}
    private void disc(Canvas c,float x,float y,float r,Shader s){p.setStyle(Paint.Style.FILL);p.setColor(0xffffffff);p.setShader(s);c.drawCircle(x,y,r,p);p.setShader(null);}
    float lowest(int s){return lo(s);}
    float highest(int s){return hi(s);}
    private void grad(Canvas c,float x,float y,float r,int top,int bot){
        disc(c,x,y,r,had()?sh[shAt++]:keep(new LinearGradient(x-r*.35f,y-r,x+r*.35f,y+r,top,bot,Shader.TileMode.CLAMP)));}
    @Override protected void stillPart(Canvas c){
        fill(c,0,52,800+ex,480+ey,BG);shAt=0;
        for(int i=0;i<3;i++){float w=wide(),l=8+i*(w+8),top=noted&&ex<=0?106:60,b=472;
            if(ey>0){l=i<2?8:16+pair();w=i>0?pair():784+ex;top=i>0?low():60;b=i>0?low()+366:low()-8;}
            round(c,l,top,l+w,b,10,CELL);outline(c,l,top,l+w,b,10,1,EDGE);}
        for(int i=0;i<3;i++){c.save();seat(c,i);dial(c,X[i],Y,R0,i,Tiles.signal(Tiles.TRIPLE,i,prof));c.restore();}
    }
    private void dial(Canvas c,float x,float y,float r,int i,int s){
        // the housing: a black rolled ring, a lit lip, a deep recess, a face lit from its rim
        grad(c,x,y,r,0xff4b5056,0xff0c0e10);grad(c,x,y,r*.985f,0xff1d2023,0xff08090a);grad(c,x,y,r*.93f,0xff040505,0xff3a3f45);grad(c,x,y,r*.915f,0xff000000,0xff101316);
        float R=r*.905f;
        disc(c,x,y,R,had()?sh[shAt++]:keep(new RadialGradient(x,y,R,new int[]{0xff050607,0xff030405,mix(glow,0xff020303,.10f),mix(glow,0xff020303,.30f)},new float[]{0,.70f,.93f,1},Shader.TileMode.CLAMP)));
        float rz=red(s);
        if(!Float.isNaN(rz)&&rz<hi(s)){float a=A0+SW*frac(s,rz)-90,n=A0+SW-90-a;p.setStyle(Paint.Style.STROKE);super.r.set(x-R*.965f,y-R*.965f,x+R*.965f,y+R*.965f);
            p.setStrokeWidth(R*.075f);p.setColor(0x38ff3020);c.drawArc(super.r,a,n,false,p);p.setStrokeWidth(R*.035f);p.setColor(0xffff3a26);c.drawArc(super.r,a,n,false,p);p.setStyle(Paint.Style.FILL);}
        // the scale, three widths of mark (size 0 the numbered, 1 the middle, 2 the fine ones), its red part apart
        for(int size=2;size>=0;size--)for(int hot=0;hot<2;hot++)marks(c,x,y,R,s,size,hot==1,rz);
        float z=Math.max(15,R*.135f);   // name and unit in the open quarter
        lit(c,name(s),x+R*.45f,y+R*.38f,z,ink,glow);text(c,unit(s),x+R*.45f,y+R*.54f,Math.max(13,R*.11f),mix(ink,0xff000000,.62f),Paint.Align.CENTER,face());
        // the glass: one faint crescent of light, top left
        disc(c,x,y,R*.985f,had()?sh[shAt++]:keep(new LinearGradient(x-R*.6f,y-R,x+R*.1f,y+R*.15f,new int[]{0x20ffffff,0x0bffffff,0x00ffffff,0x00ffffff},new float[]{0,.42f,.43f,1},Shader.TileMode.CLAMP)));
        for(int k=0;k<lab[i].length;k++)figure(c,x,y,i,k,1,false);   // over the glass, as over() draws them
    }
    // ---- the scale's figures: where the needle passes one it is drawn again over it, a thin edge in the face's colour round its digits (owner 12-24) ----
    private final String[][] lab=new String[3][];
    /** {l,t,r,b} of each, px of R0 from the dial's centre; the numbered marks start at MARK. */
    final float[][][] box=new float[3][][];
    private final boolean[][] hots=new boolean[3][];
    private static final float MARK=R0*.905f*.785f;
    private void figures(int i,int s){
        float R=R0*.905f,mj=major(s),rz=red(s);int a=(int)Math.ceil(lo(s)/mj-1e-3),n=(int)Math.floor(hi(s)/mj+1e-3)-a+1;
        lab[i]=new String[n];box[i]=new float[n][];hots[i]=new boolean[n];
        for(int k=0;k<n;k++){
            float v=(a+k)*mj,g=A0+SW*frac(s,v);String l=s==Telemetry.BOOST?(a+k==0?"0":Telemetry.format("%.1f",v)):String.valueOf(Math.round(v));boolean wide=l.length()>2;
            float z=R*(wide&&s!=Telemetry.BOOST?.158f:.172f),hw=width(l,z,face())/2,hh=z*.36f,dx=px(0,1,g),dy=py(0,1,g),d=R*(wide?.595f:.63f);
            while(Math.hypot(Math.abs(d*dx)+hw,Math.abs(d*dy)+hh)>MARK-2)d-=.5f;   // 촉매's 1000, a wide font: further in, off the marks
            lab[i][k]=l;box[i][k]=new float[]{d*dx-hw,d*dy-hh,d*dx+hw,d*dy+hh};hots[i][k]=v>=rz-1e-3;
        }
    }
    private void figure(Canvas c,float x,float y,int i,int k,float on,boolean edge){
        float[] b=box[i][k];float z=(b[3]-b[1])/.72f,tx=x+(b[0]+b[2])/2,ty=y+b[3];int col=hots[i][k]?0xffff6a58:ink;
        if(edge)edge(c,lab[i][k],tx,ty,z,z*.46f,0xff040506,face());
        text(c,lab[i][k],tx,ty,z,on<1?mix(col,0xff020303,on):col,Paint.Align.CENTER,face());
    }
    /** The figures the needle passes, again over it; on: how far the dials have lit up. */
    private void over(Canvas c,float x,float y,int i,float f,float on){
        float dx=px(0,1,A0+SW*f),dy=py(0,1,A0+SW*f);
        for(int k=0;k<lab[i].length;k++){
            float[] b=box[i][k];
            if(passes(dx,dy,11,(b[0]+b[2])/2,(b[1]+b[3])/2,(b[2]-b[0])/2,(b[3]-b[1])/2))figure(c,x,y,i,k,on,true);
        }
    }
    private float[] seg=new float[4*128];
    /** One size of mark on one part of the scale as a single batch per stroke: the soft light under them, then the marks. */
    private void marks(Canvas c,float x,float y,float R,int s,int size,boolean hot,float rz){
        float st=major(s)/MINORS,r2=R*.925f,r1=R*(size==0?.785f:size==1?.835f:.868f),w=R*(size==0?.027f:size==1?.0165f:.0092f);int n=0;
        for(int k=(int)Math.ceil(lo(s)/st-1e-2);k<=(int)Math.floor(hi(s)/st+1e-2);k++){
            int m=Math.abs(k%MINORS);if((m==0?0:m==MINORS/2?1:2)!=size)continue;
            float v=k*st;if(v>=rz-st*.01f!=hot)continue;   // rz NaN: never hot
            if(n+4>seg.length)seg=java.util.Arrays.copyOf(seg,seg.length*2);
            float a=A0+SW*frac(s,v);seg[n++]=px(x,r1,a);seg[n++]=py(y,r1,a);seg[n++]=px(x,r2,a);seg[n++]=py(y,r2,a);
        }
        if(n==0)return;
        int col=hot?0xffff6a58:ink,g=(hot?0xff2414:glow)&0xffffff;p.setStyle(Paint.Style.STROKE);
        if(size==0)strokes(c,n,w*4.2f,g|0x16000000);
        if(size<2)strokes(c,n,w*2.6f,g|0x30000000);
        strokes(c,n,w,size==0?col:mix(col,0xff000000,size==1?.86f:.66f));
        p.setStyle(Paint.Style.FILL);
    }
    private void strokes(Canvas c,int n,float w,int col){p.setStrokeWidth(w);p.setColor(col);c.drawLines(seg,0,n,p);}
    private void lit(Canvas c,String s,float x,float y,float z,int col,int g){
        Typeface f=s.charAt(0)>0x7f?Typeface.DEFAULT_BOLD:face();
        p.setTypeface(f);p.setTextSize(z);p.setTextAlign(Paint.Align.CENTER);p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(z*.50f);p.setColor(g&0xffffff|0x12000000);c.drawText(s,x,y,p);p.setStrokeWidth(z*.24f);p.setColor(g&0xffffff|0x26000000);c.drawText(s,x,y,p);
        p.setStrokeJoin(Paint.Join.MITER);p.setStyle(Paint.Style.FILL);text(c,s,x,y,z,col,Paint.Align.CENTER,f);
    }

    // ---- a frame ----
    private final Path needle=new Path(),mark=new Path();private Shader beam;private int beamCol;
    {   // both on the axis from the dial's centre, for R0: the same Path objects every frame (4.2 keeps their textures)
        float R=R0*.905f,w=R*.022f;
        needle.moveTo(-R*.17f,-w);needle.lineTo(R*.55f,-w*.62f);needle.lineTo(R*.885f,-w*.26f);needle.lineTo(R*.885f,w*.26f);needle.lineTo(R*.55f,w*.62f);needle.lineTo(-R*.17f,w);needle.close();
        float h=R0*.985f*(float)Math.tan(Math.toRadians(3.4));mark.moveTo(R*.93f,0);mark.lineTo(R0*.985f,-h);mark.lineTo(R0*.985f,h);mark.close();
    }
    private void needle(Canvas c,float x,float y,float R,float f){
        float w=R*.050f;
        if(beam==null||beamCol!=nee){int g=nee&0xffffff;beamCol=nee;beam=new LinearGradient(0,-w,0,w,new int[]{g,g|0x3c000000,g|0x90000000,g|0x3c000000,g},new float[]{0,.32f,.5f,.68f,1},Shader.TileMode.CLAMP);}
        c.save();c.translate(x,y);c.rotate(A0+SW*f-90);p.setStyle(Paint.Style.FILL);
        p.setColor(0xffffffff);p.setShader(beam);c.drawRect(0,-w,R*.87f,w,p);p.setShader(null);
        p.setColor(nee);c.drawPath(needle,p);c.restore();
    }
    private static float ease(float x){x=clamp(x,0,1);return x*x*(3-2*x);}
    /** A dial's figures as text, made again only when the shown digits change. */
    private final String[] txt=new String[6];private final long[] txtKey=new long[6];
    private String memo(int at,int s,float x,String head){
        long k=(Float.isNaN(x)?Long.MIN_VALUE:Math.round((double)(s==0?RpmText.step(x):x)*1000))*31+s*7L+head.hashCode();
        if(txt[at]==null||txtKey[at]!=k){txt[at]=head+num(s,x);txtKey[at]=k;}
        return txt[at];
    }
    private void live(Canvas c,float x,float y,float r,int i,int s){
        float R=r*.905f,v=val(s),pk=peak(s),f=Float.isNaN(v)?Float.NaN:frac(s,s==0?v:Glide.bar(s,v));int lv=Float.isNaN(v)?0:level(s,v);
        float on=1;
        if(entryPhase<1){   // the dials light up, the needle runs to the end of the scale and back to the reading
            float t=entryPhase*DashMotion.DRAG_ENTRY_MS/1000f,dark=1-ease(t/.35f);on=1-dark*.93f;if(dark>0)dot(c,x,y,R,Math.round(dark*237)<<24|0x020303);
            f=t<.7f?ease(t/.6f):1+((Float.isNaN(f)?0:f)-1)*ease((t-.7f)/.7f);
        }
        if(!Float.isNaN(pk)){c.save();c.translate(x,y);c.rotate(A0+SW*frac(s,s==0?pk/1000:pk)-90);p.setStyle(Paint.Style.FILL);p.setColor(PEAK);c.drawPath(mark,p);c.restore();}
        if(lv>0){int w=lv==2?HOT:WARM,g=w&0xffffff;float lx=x+R*.45f,ly=y+R*.75f,q=R*.05f;dot(c,lx,ly,q*2.7f,g|0x20000000);dot(c,lx,ly,q*1.75f,g|0x50000000);dot(c,lx,ly,q,w);dot(c,lx,ly,q*.5f,0xfffff0e0);}
        if(!Float.isNaN(f)){needle(c,x,y,R,f);over(c,x,y,i,f,on);}
        dot(c,x,y,R*.085f,HUB);ring(c,x,y,R*.085f,1.4f,HUB_RIM);if(!Float.isNaN(f))dot(c,x,y,R*.034f,HUB_IN);
        int ink=lv==2?0xffff5a48:lv==1?WARM:Look.map(INK);
        if(i==0&&ey>0){   // seat() undone: the corners are the card's
            float k=R0/big(),z=cornerZ(),b=low()-24;c.translate(x,y);c.scale(k,k);c.translate(-(800+ex)/2,-72-big());
            text(c,memo(i,s,s==0?v*1000:v,""),776+ex,b,z,ink,Paint.Align.RIGHT,face());
            if(!Float.isNaN(pk))text(c,memo(3+i,s,pk,t("최고 ")),24,b,z*.42f,PEAK,Paint.Align.LEFT,face());
            return;}
        text(c,memo(i,s,s==0?v*1000:v,""),x,y+r+59,54,ink,Paint.Align.CENTER,face());
        if(!Float.isNaN(pk))text(c,memo(3+i,s,pk,t("최고 ")),x,y+r+88,20,PEAK,Paint.Align.CENTER,face());
    }
}
