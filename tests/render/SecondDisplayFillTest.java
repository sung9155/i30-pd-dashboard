package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import com.i30pd.seconddisplay.Pages;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.*;

/** 폰 화면 채움 (owner 12-24: the layout itself fills the phone, larger first, then re-placed, other cards only when neither does): every
 *  dashboard page and look drawn, then placed as Board does (Pages.placed) on phones of 16:9 to 21:9 and on tablets, both ways up, under
 *  the 상단바 and without it. Fails on an empty band at an edge or between two rows, a value card that only fills, a word cut by a piece's edge, a bit of one in another piece, a word left out (LEFT), one too small, a piece scaled unevenly,
 *  and on ink outside the part of itself a page shows lying down (Pages.drawn). The phone's own pages (PhonePage) on the same phones: see own().
 *  A key the phone takes is in one piece, where it is drawn (Pages.TAKES).
 *  -Dfill.table=true: every page x phone; -Dfill.out=DIR: the pictures. */
public final class SecondDisplayFillTest {
    /** The widest empty band beside, over or between the pieces, % of that side (in the phone's own arrangement what is left is one band between two rows; a tablet: a phone's upright design is long for it); the smallest word, dp, on a phone 360 dp wide or more; a piece's two scales apart, %. */
    static final float EDGE=8.5f,EDGE_OWN=15,EDGE_TABLET=19,MIN_DP=4.5f,STRETCH=.5f;static final int PIPE=6;
    /** Looks whose ground itself has lines, a weave or a panel out to the edge: their gaps show it too (piped). */
    static final List<String> LINED=Arrays.asList("8_1","8_3","18_0","20_0","20_1","21_0","25_4","26_4","27_0","27_1");
    /** w, h, px per dp: 16:9 (Mi A1), 18:9, 19.5:9, 20:9, low and high resolution, 21:9, 16:10 tablets, a 4:3 tablet, a big 화면 배율. */
    static final float[][] SHAPES={{1080,1920,2.625f},{1080,2160,2.75f},{1080,2340,2.625f},{1080,2400,2.625f},{720,1280,2},{1440,3200,3.5f},{1080,2520,2.625f},{1600,2560,2},{800,1280,1.33f},{1536,2048,2},{1080,2400,3.5f}};
    /** Of these, the ones the phone's own arrangements (Pages.room) are drawn for: each is another drawing. */
    static final List<float[]> DRAWN=Arrays.asList(SHAPES[0],SHAPES[3],SHAPES[9]);
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static final class Word{String s;float l,t,r,b,size;}
    static final long SETTLE=4000;
    static final List<Word> words=new ArrayList<Word>();static BufferedImage pic;static Taps keys;
    /** The page's picture; the words of a bitmap baked for it (a scale, a glass) count where the bitmap goes. */
    static final class Watch extends Canvas{
        final Graphics2D g;final Map<Bitmap,List<Word>> in=new IdentityHashMap<Bitmap,List<Word>>();
        Watch(Graphics2D g){super(g);this.g=g;}
        void put(Bitmap b,float kx,float ky,float x,float y){List<Word> l=in.get(b);if(l==null)return;java.awt.geom.AffineTransform t=g.getTransform();double sx=t.getScaleX(),sy=t.getScaleY();
            for(Word o:l){Word w=new Word();w.s=o.s;w.size=(float)(o.size*kx*sx);w.l=(float)((x+o.l*kx)*sx+t.getTranslateX());w.r=(float)((x+o.r*kx)*sx+t.getTranslateX());w.t=(float)((y+o.t*ky)*sy+t.getTranslateY());w.b=(float)((y+o.b*ky)*sy+t.getTranslateY());words.add(w);}}
        @Override public void drawBitmap(Bitmap b,float x,float y,Paint p){super.drawBitmap(b,x,y,p);put(b,1,1,x,y);}
        @Override public void drawBitmap(Bitmap b,Object src,RectF d,Paint p){super.drawBitmap(b,src,d,p);if(b==null)return;Rect s=new Rect();if(src instanceof Rect)s=(Rect)src;else s.set(0,0,b.getWidth(),b.getHeight());
            float kx=(d.right-d.left)/(s.right-s.left),ky=(d.bottom-d.top)/(s.bottom-s.top);put(b,kx,ky,d.left-s.left*kx,d.top-s.top*ky);}
        void word(String x,float[] b){if(Canvas.drawing.turned())return;Word w=new Word();w.s=x;w.size=b[3];float in=.06f*b[3];w.l=b[0]+in;w.r=Math.max(w.l+.5f,b[1]-in);w.t=b[2]-.70f*b[3];w.b=b[2];
            List<Word> l=words;if(Canvas.drawing!=this){l=this.in.get(Canvas.drawing.on);if(l==null)this.in.put(Canvas.drawing.on,l=new ArrayList<Word>());}l.add(w);}
    }
    /** A page as the board records it: the look dots and name by the board; upright its own taller drawing and still art; ex, ey: wider, taller (Pages.room); over: placed in pieces. */
    static void draw(int s,boolean port,int tall,float ex,float ey,boolean over,List<float[]> ps,float d,Telemetry m,long t){
        final PitRenderer p=new PitRenderer();boolean sym=s>ClusterPicker.F1;p.setSymmetric(sym);p.setPage(sym?ClusterPicker.page(s):0);
        pic=new BufferedImage(800+(int)Math.ceil(Math.max(0,ex)),Math.max(480,tall)+(int)Math.ceil(ey),BufferedImage.TYPE_INT_RGB);words.clear();final Watch c=new Watch(pic.createGraphics());
        Canvas.textHook=(x,b)->{if(!x.trim().isEmpty())c.word(x,b);};
        PitRenderer.tall(tall>480?tall:0);PitRenderer.tachoBare(over&&s==ClusterPicker.TACHO);PitRenderer.lookOverlay(true,over);PitRenderer.room(ex,ey,1);
        if(ps!=null)p.readable(ps,d);
        try{p.draw(c,800,480,s==ClusterPicker.F1,m,t-SETTLE);words.clear();p.draw(c,800,480,s==ClusterPicker.F1,m,t);
            p.taps(keys=new Taps());if(s==ClusterPicker.F1)for(int i=0;i<2;i++){float[] f=PitRenderer.f1Step(false,i>0);keys.add("f1.shift."+i,"","",f[0],f[1],f[2],f[3],Taps.TAP);}}   // the second time: a tube's switching on (레트로 9종) is over
        finally{Canvas.textHook=null;p.readable(null,0);PitRenderer.tall(0);PitRenderer.tachoBare(false);PitRenderer.lookOverlay(false);PitRenderer.room(0,0);}
        for(Iterator<Word> i=words.iterator();i.hasNext();)if(i.next().b<Pages.HEADER)i.remove();   // the car's header: the phone has its own
    }
    /** How much of a word the pieces that show one unbroken part of the page show, 0 to 1 (points over it): the most, the least but none; and the px to a car px of the first. */
    static float[] shown(Word w,List<float[]> ps,float[][] rd){
        Map<String,float[]> by=new HashMap<String,float[]>();int N=60;
        for(float[] o:ps){if(o[8]==0||o[0]<0)continue;float k=o[6]/o[2];
            String key=Math.round(k*200)+"/"+Math.round(o[4]-o[0]*k)+"/"+Math.round(o[5]-o[1]*k);float[] n=by.get(key);if(n==null)by.put(key,n=new float[]{0,k});
            boolean in=false;if(rd!=null)for(float[] r:rd)in|=r[0]>=o[0]&&r[0]<=o[0]+o[2]&&r[1]>=o[1]&&r[1]<=o[1]+o[3];
            for(int i=0;i<N;i++){float x=w.l+(w.r-w.l)*(i%12+.5f)/12,y=w.t+(w.b-w.t)*(i/12+.5f)/5;if(x<o[0]||x>o[0]+o[2]||y<o[1]||y>o[1]+o[3])continue;
                if(rd!=null){boolean c=false;for(float[] r:rd)if((x-r[0])*(x-r[0])+(y-r[1])*(y-r[1])<r[2]*r[2]&&(!in||r[0]>=o[0]&&r[0]<=o[0]+o[2]&&r[1]>=o[1]&&r[1]<=o[1]+o[3]))c=true;if(c!=in)continue;}
                n[0]+=1f/N;}}
        float hi=0,lo=1,k=0;for(float[] n:by.values()){if(n[0]>hi){hi=n[0];k=n[1];}if(n[0]>0)lo=Math.min(lo,n[0]);}return new float[]{hi,hi==0?0:lo,k};
    }
    /** A placement on a w x h area: {the page's own pieces and time strips, value cards, % of it; the widest empty band beside, over or between the pieces, % of its side; the most a piece is stretched, %}. */
    static float[] filled(Pages.Page pg,List<float[]> ps,float w,float h,float d){
        float own=0,cards=0,uneven=0;List<float[]> xs=new ArrayList<float[]>(),ys=new ArrayList<float[]>();int v=PitRenderer.look(pg.screen);
        for(float[] o:ps){if(o[8]==0)continue;if(o[0]>=0)uneven=Math.max(uneven,100*Math.abs(o[6]/o[2]/(o[7]/o[3])-1));if(o[0]>=0||Pages.strip(o))own+=o[6]*o[7];else cards+=o[6]*o[7];xs.add(new float[]{o[4],o[4]+o[6]});ys.add(new float[]{o[5],o[5]+o[7]});}
        if(Pages.room(pg,w,h,d,v)==null&&!Pages.designed(pg,w,h,v)&&!Pages.scene(pg.screen,v))for(float[] b:Pages.spare(ps,w,Pages.SPARE_MIN_DP*d)){if(h>w||w/h>1.6f||!ownCells(pg.screen))cards+=b[2]*b[3];xs.add(new float[]{b[0],b[0]+b[2]});ys.add(new float[]{b[1],b[1]+b[3]});}
        return new float[]{100*own/(w*h),100*cards/(w*h),Math.max(100*gap(xs,w)/w,100*gap(ys,h)/h),uneven};
    }
    /** The room under a page on a 4:3 tablet lying down, which the page is as wide as already, takes cells of its own look, not value cards. */
    static boolean ownCells(int s){return Pages.tileLayout(s)>=0||Pages.faced(s)||s==ClusterPicker.TAXI;}
    /** The widest part of 0 to n no span covers. */
    static float gap(List<float[]> spans,float n){Collections.sort(spans,new Comparator<float[]>(){public int compare(float[] p,float[] q){return Float.compare(p[0],q[0]);}});
        float at=0,g=0;for(float[] s:spans){g=Math.max(g,s[0]-at);at=Math.max(at,s[1]);}return Math.max(g,n-at);}
    /** The share of a key the piece with the most of it shows. */
    static float held(Taps.El e,List<float[]> ps){float in=0;for(float[] o:ps)if(o[8]>0&&o[0]>=0)in=Math.max(in,Math.max(0,Math.min(e.r,o[0]+o[2])-Math.max(e.l,o[0]))*Math.max(0,Math.min(e.b,o[1]+o[3])-Math.max(e.t,o[1])));return in/((e.r-e.l)*(e.b-e.t));}
    /** What shows down the two sides of a placement, where no piece covers them: the car screen's edge column drawn out wide. The steps in brightness there no ground has: a dial's rim, a lamp or a grid
     *  line on that column comes out as a pipe or a band across the gap (레트로 9종's 그린 아크 at 16 : 9, 12-25). The picture's last row is drawn in part. */
    static int piped(List<float[]> ps,float w,float h){int n=0;
        for(float x:new float[]{1.5f,w-1.5f}){int was=-1;for(float y=1.5f;y<h;y+=2){float[] at=null;for(float[] o:ps)if(x>=o[4]&&x<o[4]+o[6]&&y>=o[5]&&y<o[5]+o[7])at=o;
            if(at==null||at[8]>0){was=-1;continue;}
            int c=lum(pic.getRGB(Math.min(pic.getWidth()-1,(int)at[0]),Math.max(0,Math.min(pic.getHeight()-2,(int)(at[1]+(y-at[5])/at[7]*at[3])))));if(was>=0&&Math.abs(c-was)>PIPE)n++;was=c;}}
        return n;}
    /** Ink outside the box a page lying down shows (Pages.drawn), px: a step in brightness no ground has. */
    static int outside(float[] b){int n=0;for(int y=(int)Pages.HEADER+2;y<478;y++)for(int x=1;x<798;x++){if(x>=b[0]&&x<b[2]&&y>=b[1]&&y<b[3])continue;int c=lum(pic.getRGB(x,y));if(Math.max(Math.abs(c-lum(pic.getRGB(x+1,y))),Math.abs(c-lum(pic.getRGB(x,y+1))))>40)n++;}return n;}
    static int lum(int c){return ((c>>16&255)*299+(c>>8&255)*587+(c&255)*114)/1000;}
    /** Smaller than a driver reads on a phone at arm's length (NumText.LEAST_DP; a unit beside its number UNIT_DP), but for the words named here. 7 %: a word fitted into its box. */
    static boolean small(int s,String w,float dp){
        if(dp>=(NumText.unit(w)?NumText.UNIT_DP:NumText.LEAST_DP)*.93f)return false;
        for(String[] e:SMALL)if(e[0].equals(""+s)&&w.trim().matches(e[1]))return false;
        return true;}
    /** {screen (-1: a page of the phone's own), words, why they may be smaller}. */
    static final String[][] SMALL={
        {"18","GEAR|STAGE","드래그: the plate round the gear, the lamps' name between them: known by their place, no room to grow"},
        {"20","C-60.*","카세트: printed on the tape, says nothing"},
        {"32","[0-9]{1,2}","레트로 9종: the far numbers of a scale drawn in perspective"}};
    static final TreeMap<String,Integer> bad=new TreeMap<String,Integer>();
    static void bad(String s){Integer c=bad.get(s);bad.put(s,c==null?1:c+1);}
    public static void main(String[] a){
        boolean phone=ClusterKit.phone,table=Boolean.getBoolean("fill.table");ClusterKit.phone=CircuitCluster.phone=true;
        Telemetry m=new Telemetry();long t=9000;for(long at=t-SETTLE;at<=t;at+=SETTLE){for(int i=0;i<Telemetry.LABELS.length;i++)if(!Telemetry.noSource(i)&&Telemetry.pick(i)==i)m.tm(i,GaugeRenderer.max(i,Telemetry.UNITS[i])*.97f,true,at);   // the longest values, every lamp on
            m.tm(7,188,true,at);m.tm(0,6888,true,at);m.tm(8,4,true,at);m.tm(Telemetry.GEAR_SELECTOR,3,true,at);for(int i=0;i<4;i++)m.tm(Telemetry.TIRE_TEMP_FL+i,48,true,at);}
        int n=0,looks=0;
        for(int s:Pages.dashScreens()){if(s==ClusterPicker.GAUGES||s==ClusterPicker.GRAPHS||s==ClusterPicker.CAR3D||s==ClusterPicker.NEON_DRIVE)continue;   // the phone's own card grid, the 3D view, the whole-phone scene (NeonDriveTest)
            for(int show=0;show<(s==ClusterPicker.CARAUDIO?4:1);show++){PitRenderer.audioShow(show);   // 카오디오: the phone's own displays
            int was=PitRenderer.look(s);for(int v=0;v<11;v++){PitRenderer.look(s,v);if(PitRenderer.look(s)!=v||s==ClusterPicker.ANALOG&&v>4||s==ClusterPicker.BOOST&&(v&1)!=0&&v!=1||(s==ClusterPicker.NAMP||s==ClusterPicker.CARAUDIO)&&v>5||s==ClusterPicker.CASSETTE&&v>1)continue;looks++;
                for(boolean port:new boolean[]{true,false}){if(port&&s==ClusterPicker.MUSIC)continue;   // 음악 upright: drawn in the phone's own shape (MusicPortraitTest)
                    String at=s+"_"+v+(port?" 세로":" 가로");boolean tall=port&&Pages.tall(s,800,1480)>480,scene=port?PitRenderer.pixelScreen(s):Pages.scene(s,v);draw(s,port,tall&&!Pages.whole(s)?Pages.tall(s,800,1480):480,0,0,port,null,0,m,t);List<Word> plain=new ArrayList<Word>(words);BufferedImage flat=pic;Taps flatKeys=keys;
                    if(!port&&!scene){int k=outside(Pages.drawn(s,v));if(k>0)bad(at+": "+k+" px drawn outside Pages.drawn");}
                    if(System.getProperty("fill.out")!=null)try{javax.imageio.ImageIO.write(pic,"png",new java.io.File(System.getProperty("fill.out"),s+"_"+v+(show>0?"s"+show:"")+(port?"p":"l")+".png"));}catch(java.io.IOException e){throw new RuntimeException(e);}
                    float least=99;String tiny="";
                    for(float[] q:SHAPES)for(boolean hide:new boolean[]{false,true}){float w=port?q[0]:q[1],h=(port?q[1]:q[0])-(hide?0:Pages.barDp(q[0]/q[2])*q[2]);n++;
                        Pages.Page pg=new Pages.Page();pg.type=Pages.DASH;pg.screen=s;pg.rows=Pages.rowsFor(s,port);List<float[]> ps=Pages.placed(pg,w,h,q[2],v);String on=" on "+(int)w+" x "+(int)h;
                        float[] f=filled(pg,ps,w,h,q[2]);boolean tablet=q[1]/q[0]<1.7f,cards=false;for(float[] o:ps)cards|=o[8]>0&&o[0]<0;
                        if(table)System.out.printf(Locale.US,"%s%s: its own %.0f %%, cards %.0f %%, empty band %.1f %%%n",at,on,f[0],f[1],f[2]);
                        if(f[3]>STRETCH)bad(at+on+": a piece "+f[3]+" % off its shape");
                        float[] room=Pages.room(pg,w,h,q[2],v);
                        if(s!=0&&s!=17&&!scene&&(f[1]>1||f[2]>(tablet?EDGE_TABLET:room!=null?EDGE_OWN:EDGE)))bad(at+on+": value cards "+Math.round(f[1])+" %, empty band "+Math.round(f[2])+" %");   // 전체 조망 is cards, 야간 dark round its figures
                        List<Word> ws=plain;Taps ks=flatKeys;float[][] rd=port?Pages.rounds(s,v):null;
                        if(room!=null){if(hide||!DRAWN.contains(q))continue;boolean whole=room[2]>0;rd=whole?null:Pages.rounds(s,v);draw(s,port,480,room[0],room[1],!whole,ps,q[2],m,t);ws=new ArrayList<Word>(words);ks=keys;}   // its own arrangement: drawn for this phone
                        else if(!hide&&!tall&&!scene&&DRAWN.contains(q)){draw(s,port,480,0,0,port,ps,q[2],m,t);ws=new ArrayList<Word>(words);}   // its words at this phone's sizes
                        else pic=flat;
                        if(!scene&&!LINED.contains(s+"_"+v)&&piped(ps,w,h)>0)bad(at+": bands across the gap beside the pieces");
                        if(room==null&&(tall||scene))continue;
                        for(Taps.El e:ks.list)if(Pages.TAKES.matcher(e.id).lookingAt()){float in=held(e,ps);if(in<(e.id.startsWith("lambda")||e.id.equals("namp.film")?.6f:.97f))bad(at+": key "+e.id+" "+Math.round(100*in)+" % in one piece");   // what a finger takes (Board.taps): not cut between two; the Λ and the film are large, a part of them does
                            if(e.id.startsWith("f1.shift")){boolean seen=false;for(Word x:ws)seen|=x.s.equals(e.id.endsWith("1")?"+":"−")&&x.l>=e.l&&x.r<=e.r&&x.t>=e.t&&x.b<=e.b;if(!seen)bad(at+": "+e.id+" not where it is drawn");}}
                        for(Word x:ws){if(x.b>480+(room==null?0:room[1]))continue;float[] g=shown(x,ps,rd);String k=g[0]<.05f?cards?null:"left out":g[0]<.97f?"cut":g[1]<.97f&&g[1]>.05f?"a bit of it in another piece":null;   // cards of the design show what its pieces leave out
                            if(k!=null)bad(at+": \""+x.s+"\" at "+Math.round(x.l)+","+Math.round(x.t)+" "+k);
                            if(!hide&&DRAWN.contains(q)&&g[0]>=.97f&&small(s,x.s,g[2]*x.size/q[2]))bad(at+": \""+x.s+"\" at "+Math.round(x.l)+","+Math.round(x.t)+" too small to read: "+g[2]*x.size/q[2]+" dp");
                            if(q[0]/q[2]>=360&&g[0]>=.97f&&g[2]*x.size/q[2]<least){least=g[2]*x.size/q[2];tiny="\""+x.s+"\""+on;}}}
                    if(table)System.out.printf(Locale.US,"%s: smallest word %.1f dp %s%n",at,least,tiny);if(least<MIN_DP)bad(at+": "+tiny+" "+least+" dp");}
            }PitRenderer.look(s,was);}PitRenderer.audioShow(0);}
        int own=0;float[] was=CarEngine.stats.numbers();CarEngine.stats.maxG=CarEngine.stats.maxBoost=1.88f;CarEngine.stats.maxRpm=6888;
        for(String lang:new String[]{"ko","en"}){com.veloster.i18n.UiText.configure(lang,lang);
            for(final int k:new int[]{PhonePage.DRIVE,PhonePage.PERF,PhonePage.STATUS,PhonePage.TELEMETRY,PhonePage.HUD,PhonePage.HUD_CRUISE})for(float[] q:SHAPES)for(boolean port:new boolean[]{true,false})for(boolean hide:new boolean[]{false,true}){
                final int w=(int)(port?q[0]:q[1]),h=(int)((port?q[1]:q[0])-(hide?0:Pages.barDp(q[0]/q[2])*q[2]));final Telemetry fm=m;final long ft=t;own++;
                String f=own(w,h,q[2],c->PhonePage.draw(c,k,w,h,fm.snapshot(ft),fm,VehicleProfile.PETROL_DCT,ft));if(!f.isEmpty())bad(PhonePage.NAMES[k]+" "+lang+" on "+w+" x "+h+":"+f);}}
        CarEngine.stats.take(was);com.veloster.i18n.UiText.configure("ko","ko");
        ClusterKit.phone=phone;CircuitCluster.phone=false;
        StringBuilder out=new StringBuilder();for(Map.Entry<String,Integer> e:bad.entrySet())out.append(e.getKey()).append(e.getValue()>1?" ("+e.getValue()+" phones)":"").append('\n');
        check(bad.isEmpty(),bad.size()+" faults\n"+out);
        System.out.println("PASS SecondDisplayFillTest: "+looks+" looks both ways up on "+2*SHAPES.length+" phones, "+n+" placements; "+own+" of the phone's own pages");
    }
    /** A page of the phone's own (PhonePage, ReportPage) drawn w x h px, d px a dp: what is wrong with its words, "" for nothing. One outside the page, on
     *  another, under MIN_DP, or a number smaller than the unit after it (a card too small for its layout: 텔레메트리's speed on a tablet, 12-25). */
    static String own(int w,int h,float d,FaceOverlapTest.Draw page){
        final List<FaceOverlapTest.Ink> k=new ArrayList<FaceOverlapTest.Ink>();final List<float[]> b=new ArrayList<float[]>();StringBuilder o=new StringBuilder();
        Canvas.textHook=(x,f)->{if(!x.trim().isEmpty()){k.add(FaceOverlapTest.ink(x,f));b.add(f);}};
        try{page.on(new Canvas(new BufferedImage(1,1,BufferedImage.TYPE_INT_RGB).createGraphics()));}finally{Canvas.textHook=null;}
        for(int i=0;i<k.size();i++){FaceOverlapTest.Ink t=k.get(i);float[] p=b.get(i);String s=" \""+t.s+"\" at "+Math.round(p[0])+","+Math.round(p[2]);
            if(t.box.getMinX()<0||t.box.getMinY()<0||t.box.getMaxX()>w||t.box.getMaxY()>h)o.append(s).append(" outside;");
            if(small(-1,t.s,t.size/d)&&Math.min(w,h)/d>=360)o.append(s).append(" ").append(t.size/d).append(" dp;");
            for(int j=0;j<k.size();j++){float[] q=b.get(j);String n=k.get(j).s;
                if(j<i){java.awt.geom.Rectangle2D x=t.box.createIntersection(k.get(j).box);if(x.getWidth()>1&&x.getHeight()>1)o.append(s).append(" on \"").append(n).append("\";");}
                if(j!=i&&q[2]==p[2]&&q[1]<=p[0]+1&&p[0]-q[1]<p[3]&&q[3]<p[3]&&Character.isDigit(n.charAt(n.length()-1))&&!Character.isDigit(t.s.charAt(0)))o.append(s).append(" larger than its number \"").append(n).append("\";");}}
        return o.toString();
    }
}
