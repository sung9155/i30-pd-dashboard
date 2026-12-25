package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

/**
 * What 퍼포먼스, 게이지 and 기록 (owner 2026-12-23), 워프, 쇼 and 엔진 (12-24) share: B's frameless faces (Look.R_CARD, 8 apart, 12 from the edge) in the colours
 * from before B (Look.info), thin numbers, flat accent bars. The only relief is a faint shade on a face; no gloss, shadow or glow,
 * so the value is what is seen first. What stands still is drawn once (PitRenderer.drawStill's bitmap: STILL), then each frame
 * the bars, needles and numbers over it (LIVE). A bar is a round rectangle of one size, clipped to its value: a rectangle or arc
 * that changes size is a new texture every frame on 4.2 (ENGINE_UI_RULES 3-3).
 */
abstract class PlateKit extends ClusterKit {
    static final int YEL=0xffffd23f,AMB=0xffffb84d,GRN=0xff4cd964;
    static final Paint.Align LEFT=Paint.Align.LEFT,MID=Paint.Align.CENTER,RIGHT=Paint.Align.RIGHT;
    static final Typeface REG=Typeface.DEFAULT,BOLD=Typeface.DEFAULT_BOLD;
    { themed=b=info=true; }
    /** RaceRenderer.ALL, STILL or LIVE (PitRenderer.layer), or UNDER. */
    int layer;
    /** What changes under the faces (쇼's edge light): drawn before the still picture, whose ground is clear there. */
    static final int UNDER=3;
    /** 폰 세로 (Board, PitRenderer.tall): a page in its own arrangement, taller than the car's screen, drawn whole each time. H: the body's
     *  height there; the pages laid out by it (byH: 워프, 쇼, 엔진) have their 0 at the body's top. */
    static boolean port;static float H=1480;
    protected boolean byH;
    /** A gauge card beside 쇼 (PhoneCards.side): 쇼's step at night. */
    boolean dusky;
    /** The car's body; the phone's: taller (port), or 쇼 lying down out to the phone's edges (Board: PixelCluster's ext, 0 in the car). */
    @Override void body(Canvas c){c.clipRect(-PixelCluster.extL*4,52,800+Math.max(0,ex)+PixelCluster.extR*4,port?2000:480+PixelCluster.extB*4);}
    /** What stands still, over the page's whole body; and what moves over it. */
    protected abstract void ground(Canvas c);
    protected abstract void live(Canvas c);
    protected void under(Canvas c){}
    @Override protected final void draw(Canvas c){
        ink();boolean all=layer==RaceRenderer.ALL,low=port&&byH;if(low){c.save();c.translate(0,52);}
        if(all||layer==UNDER)under(c);if(all||layer==RaceRenderer.STILL)ground(c);if(all||layer==RaceRenderer.LIVE)live(c);
        if(low)c.restore();
    }
    /** What every ground depends on besides the theme (PitRenderer.drawStill adds that), then each screen's own. */
    protected int stillKey(VehicleProfile v){
        int k=v.trans.ordinal();k=k*31+Float.floatToIntBits(v.maxRpm);k=k*31+Float.floatToIntBits(v.redline);k=k*31+System.identityHashCode(Typeface.DEFAULT);
        return k*31+com.veloster.i18n.UiText.language().hashCode();
    }
    /** The same with what a ground follows besides the profile (own: 쇼, 엔진), read from the samples and stats about to be drawn. */
    final int stillKey(VehicleProfile v,Telemetry.Sample[] samples,DriveStats stats){prof=v;s=samples;st=stats;ink();return stillKey(v)*31+own();}
    protected int own(){return 0;}

    // ---- this frame's colours, out of the theme ----
    protected int bg,face,line,trk,fg,mut,acc,dim,red,zone,soft;
    protected void ink(){
        bg=col(0xff070b0e);face=col(0xff101920);line=col(0xff293943);
        fg=col(0xfff2f6f8);mut=col(0xff8fa0a8);acc=col(0xffa4d9ef);dim=col(0xff233b46);red=danger();zone=col(0xffff4059);soft=mix(fg,mut,.45f);
        trk=mix(mut,face,.15f);   // an unlit track: as far from the face in every theme as in N (contrast 1.2; TRACK itself is 1.07 in some)
    }
    /** 밤: B's own step (Look.sync) for 워프, 쇼 and 엔진, which are brighter than what they replaced (owner 12-24). k toward the night ground: .3 a face
     *  or a quiet line, .25 a number, the accent or a light; a warning's colour and the ground stay. */
    protected static int dusk(int c,float k){return Look.night?c&0xff000000|Look.mix(c,Look.BG,k)&0xffffff:c;}
    /** The same for a text's ink that comes out of the theme, no fainter than it reads on its ground (와인's accent and 야간's names are dark by day already). */
    protected static int dusk(int c,float k,int on){return Look.night?Theme.readable(dusk(c,k),on,3.2):c;}
    /** This frame's shared inks so (쇼, and the gauge cards beside it on the phone). */
    protected final void dusk(){face=dusk(face,.3f);acc=dusk(acc,.25f,face);fg=dusk(fg,.25f);line=dusk(line,.3f);trk=dusk(trk,.3f);mut=dusk(mut,.3f,face);soft=dusk(soft,.3f,face);}
    /** Ink on a filled face: dark or white, whichever reads better; on the accent's. */
    protected final int inkOn(int fill){return Theme.contrast(0xff000000,fill)>=Theme.contrast(0xffffffff,fill)?mix(bg,fill,.94f):0xffffffff;}
    protected final int onAcc(){return inkOn(acc);}
    /** White on the redline's colour, black on the themes where that is a light one. */
    protected final int onZone(){return Theme.current().readableOn(zone,0xffffffff);}
    /** The scales' digits: Chakra Petch bold, as 람다. */
    static Typeface scale(){Typeface f=LambdaCluster.FACE_BOLD;return f!=null?f:BOLD;}

    // ---- faces (colours as given: already out of the theme) ----
    protected final void rr(Canvas c,float l,float t,float rr,float b,float rad,int color){p.setStyle(Paint.Style.FILL);p.setColor(color);r.set(l,t,rr,b);c.drawRoundRect(r,rad,rad,p);}
    protected final void rect(Canvas c,float l,float t,float rr,float b,int color){p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawRect(l,t,rr,b,p);}
    /** Only x0..x1 of the round rectangle (l, t, rr, b): a bar's lit part. */
    protected final void cut(Canvas c,float x0,float x1,float l,float t,float rr,float b,float rad,int color){if(!(x1>x0))return;c.save();c.clipRect(x0,t,x1,b);rr(c,l,t,rr,b,rad,color);c.restore();}
    /** A B card with half the old 퍼포먼스 card's shade; night: dusk()'s share. ponytail: a new shader each, so on a still ground only (the phone's cards: a few a frame). */
    static void plate(Canvas c,Paint p,RectF r,float l,float t,float rr,float b,float rad,float night){
        int face=Look.info(0xff101920);p.setShader(new LinearGradient(0,t,0,b,dusk(mix(Look.info(0xff1d262d),face,.55f),night),dusk(mix(face,Look.info(0xff070b0e),.78f),night),Shader.TileMode.CLAMP));
        p.setStyle(Paint.Style.FILL);p.setColor(0xffffffff);r.set(l,t,rr,b);c.drawRoundRect(r,rad,rad,p);p.setShader(null);
    }
    protected final void plate(Canvas c,float l,float t,float rr,float b){plate(c,p,r,l,t,rr,b,Look.R_CARD,byH||dusky?.3f:0);}
    protected final void tick(Canvas c,float x,float y,float r0,float r1,float deg,float w,int color){line(c,px(x,r0,deg),py(y,r0,deg),px(x,r1,deg),py(y,r1,deg),w,color);}

    /** The shape in `path`, a face fading from (x0, y0) to (x1, y1). A new shader each: a still ground only. */
    protected final void fade(Canvas c,float x0,float y0,float x1,float y1,int a,int z){
        p.setShader(new LinearGradient(x0,y0,x1,y1,dusk(a,.3f),dusk(z,.3f),Shader.TileMode.CLAMP));p.setStyle(Paint.Style.FILL);p.setColor(0xffffffff);c.drawPath(path.kept(),p);p.setShader(null);}
    /** A frame of four filled sides: a stroked rectangle is a texture as large as itself on 4.2. */
    protected final void edge(Canvas c,float l,float t,float rr,float b,float w,int color){rect(c,l,t,rr,t+w,color);rect(c,l,b-w,rr,b,color);rect(c,l,t+w,l+w,b-w,color);rect(c,rr-w,t+w,rr,b-w,color);}
    /** 폰 세로: the page edge's shift blink (PitRenderer.drawBody has the car's). */
    protected final void shiftEdge(Canvas c){if(shiftNow()&&(now/100)%2==0)edge(c,4,4,796,H-4,6,zone);}
    // round a middle x, y; deg from 3 o'clock, clockwise (tick() counts from 12)
    protected static float cos(float deg){return (float)Math.cos(Math.toRadians(deg));}
    protected static float sin(float deg){return (float)Math.sin(Math.toRadians(deg));}
    /** An arc of one length (still grounds; a moving one is DialArt.sweep). */
    protected final void arc(Canvas c,float x,float y,float rad,float from,float sweep,float w,int color){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setColor(color);r.set(x-rad,y-rad,x+rad,y+rad);c.drawArc(r,from,sweep,false,p);p.setStyle(Paint.Style.FILL);}
    protected final void ray(Canvas c,float x,float y,float r0,float r1,float deg,float w,int color){float u=cos(deg),q=sin(deg);line(c,x+r0*u,y+r0*q,x+r1*u,y+r1*q,w,color);}
    /** A scale's figure, its middle rad out; bold at any size (폰 세로's are over 26 px). */
    protected final void at(Canvas c,String n,float x,float y,float rad,float deg,float size,int color){firm=true;text(c,n,x+rad*cos(deg),y+rad*sin(deg)+size*.36f,size,color,MID,scale());firm=false;}
    protected static int alpha(int color,float a){return color&0xffffff|Math.round(clamp(a,0,1)*255)<<24;}

    // ---- text ----
    /** A number and its unit behind it as one run; x: the end al names, or the middle. */
    protected final void num(Canvas c,String v,String unit,float x,float y,float size,float us,int color,Paint.Align al){
        firm=plain(size);float w=wide(v,size),u=width(unit,us,REG),g=Math.max(4,size*.14f),l=al==LEFT?x:al==RIGHT?x-w-g-u:x-(w+g+u)/2;
        val(c,v,l,y,size,color,LEFT);text(c,unit,l+w+g,y,us,mut,LEFT,REG);firm=false;
    }
    /** Only a page's largest number is thin (B): a thin stroke fades first at the size of the others. */
    private static boolean plain(float size){return size<(port?100:56);}
    protected final void sub(Canvas c,String v,float x,float y,float size,int color,Paint.Align al){firm=plain(size);val(c,v,x,y,size,color,al);firm=false;}
    private final String[] j0=new String[10],j1=new String[10],j=new String[10];
    /** a + b, made again only when one of them changes (i: the line's own slot). */
    protected final String join(int i,String a,String b){if(j[i]==null||!a.equals(j0[i])||!b.equals(j1[i])){j0[i]=a;j1[i]=b;j[i]=a+b;}return j[i];}
    protected final void name(Canvas c,String ko,float x,float y,float size,int color,Paint.Align al){text(c,t(ko),x,y,size,color,al,BOLD);}
    protected final void val(Canvas c,String v,float x,float y,float size,int color,Paint.Align al){text(c,v,x,y,num(size),color,al,REG);}
    /** val()'s size and width. The places are for the factory font's digits (.5625 em); a wider font's (설정 → 글꼴, a phone's own) are that much smaller. */
    private float num(float size){if(narrow==0)narrow=Math.min(1,56.25f/width("0",100,REG));return size*narrow;}
    private static float narrow;
    protected final float wide(String v,float size){return width(v,num(size),REG);}
    /** The degree ring after the number v (its left edge x, its size), at the digits' top. */
    protected final void deg(Canvas c,String v,float x,float y,float size){size=num(size);float d=size*.62f;text(c,"°",x+width(v,size,REG)+1,y-(size-d)*.70f,d,mut,LEFT,REG);}
    /** A name over 26 px stays bold (폰 세로), the numbers' thin face is for numbers. */
    protected final void firm(Canvas c,String s,float x,float y,float size,int color,Paint.Align al){firm=true;text(c,s,x,y,size,color,al,BOLD);firm=false;}
    protected final int on(float v){return Float.isNaN(v)?mut:fg;}
    /** A value's ink by its warning step (Tiles.level). */
    protected final int warn(int sig,float v,int normal){int l=Tiles.level(sig,v);return Float.isNaN(v)?mut:l==2?red:l==1?AMB:normal;}
}
