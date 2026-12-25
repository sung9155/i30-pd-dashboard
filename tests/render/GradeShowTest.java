package com.veloster.vehicle;

import android.graphics.Canvas;
import com.veloster.i18n.UiText;
import java.awt.image.BufferedImage;
import java.io.File;

/** 경사 (owner 12-23) in every place it can be picked: 전체 조망 at each size and style, the floating window's shapes and looks,
 *  the phone's card: its sloped line sits on empty face (nothing under it), its texts stay inside, — with no value. Its row in
 *  설정 → 언어 · 단위. With -Dgrade.out=DIR: the pictures. */
public final class GradeShowTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static int G=Telemetry.GRADE;
    interface Draw{void on(Canvas c);}
    static BufferedImage img(int w,int h,Draw d){BufferedImage i=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);d.on(new Canvas(i.createGraphics()));return i;}
    static final int TOL=10;static final StringBuilder bad=new StringBuilder();static int bads;
    /** The mark's pixels were plain face before it (each like its neighbours); how many there are. */
    static int mark(int w,int h,Draw d,String what)throws Exception{
        GradeMark.on=false;BufferedImage off=img(w,h,d);GradeMark.on=true;BufferedImage on=img(w,h,d);
        int n=0;for(int y=1;y<h-1;y++)for(int x=1;x<w-1;x++)if(off.getRGB(x,y)!=on.getRGB(x,y)){n++;
            for(int q:new int[]{off.getRGB(x-1,y),off.getRGB(x+1,y),off.getRGB(x,y-1),off.getRGB(x,y+1)})for(int sh=0;sh<24;sh+=8)
                if(Math.abs(((off.getRGB(x,y)>>sh)&255)-((q>>sh)&255))>TOL){if(bad.length()<3000)bad.append(what).append(": the mark over something at "+x+","+y+"\n");if(bads++<12)save(on,"bad"+bads);return n;}}
        return n;
    }
    static void save(BufferedImage i,String name)throws Exception{String o=System.getProperty("grade.out");if(o!=null)javax.imageio.ImageIO.write(i,"png",new File(o,name+".png"));}
    static Telemetry.Sample s(float v){boolean ok=!Float.isNaN(v);return new Telemetry.Sample(v,ok,false,ok,false,0);}
    public static void main(String[] a)throws Exception{
        Theme.select("n");long t=9_000_000;int n=0;
        for(String lang:new String[]{"ko","en"}){UiText.configure(lang,"ko");for(int u=0;u<2;u++){Telemetry.setGradeUnit(u);
            for(float v:new float[]{12,-9,3,0,-40,Float.NaN}){
                for(int z=0;z<4;z++)for(int st=0;st<(z==0?3:1);st++){final OverviewLayout o=new OverviewLayout();check(!o.on(G),"off at first");
                    for(int q=0;q<o.all();q++)o.on(o.item(q),o.item(q)==G);o.size(G,z);o.style(G,z==0?st:2);
                    final Telemetry m=new Telemetry();t+=5000;final long at=t;m.tm(7,50,true,at);if(!Float.isNaN(v))m.tm(G,v,true,at);
                    String what=lang+" unit "+u+" "+OverviewLayout.SIZE_NAMES[z]+" style "+st+" "+v;final java.util.ArrayList<String> said=new java.util.ArrayList<String>();String want=Float.isNaN(v)?"—":Tiles.text(G,Telemetry.displayValue(G,v));
                    int k=mark(800,480,c->{PitRenderer p=new PitRenderer();p.setOverviewLayout(o);Canvas.textHook=(x,b)->{if(b[2]>58)said.add(x);};   /* a number comes in runs: NumText */ try{p.draw(c,800,480,false,m,at,0,false,null);}finally{Canvas.textHook=null;}},what);
                    {char[] w=want.toCharArray();String all=String.join("",said);for(char ch:w)check(all.indexOf(ch)>=0,what+": shows "+want+", not "+said);}check(k>0==!Float.isNaN(v),what+": mark "+k);n++;}
                // the floating window: every shape, look, count and size, 경사 in every cell
                if(v==3||v==0||v==-9)continue;   // one up, one down, none is enough there: 12,000 pictures
                final Telemetry.Sample[] q=FloatPanel.example().clone();q[G]=s(v);FloatPanel.glideOn=false;java.util.Arrays.fill(FloatPanel.cells,G);
                for(final int sh:FloatPanel.FORMS)for(int sk=0;sk<FloatPanel.skinCount();sk++)for(final int c0:FloatPanel.counts(sh))for(final int size:new int[]{0,1,3}){
                    if(sh==FloatPanel.MUSIC||size!=1&&u==1)continue;
                    FloatPanel.skin=0;FloatPanel.dn=DayNight.NIGHT;DayNight.HOLD.night=true;FloatPanel.skinDay=FloatPanel.skinNight=sk;FloatPanel.shape=sh;FloatPanel.count=c0;FloatPanel.size=size;
                    final float W=FloatPanel.width(sh,c0,size),H=FloatPanel.height(sh,c0,size);final String what=lang+" unit "+u+" float shape "+sh+" look "+sk+" x"+c0+" size "+size+" "+v;
                    mark((int)W,(int)H,c->{Canvas.textHook=(x,b)->check(b[0]>=-1&&b[1]<=W+1&&b[2]>=1&&b[2]<=H+1,what+": "+x+" outside");try{FloatPanel.drawStill(c,sh,c0,size,q,VehicleProfile.PETROL_DCT,1000);}finally{Canvas.textHook=null;}},what);n++;}
            }}}
        UiText.configure("ko","ko");Telemetry.setGradeUnit(0);
        // the phone's card
        for(final float v:new float[]{7,-5,0})for(final float ml:new float[]{0,18})check(mark(170,120,c->{SpareCell k=new SpareCell();k.minLabel=ml;k.draw(c,G,v);},"phone card "+v+" "+ml)>0,"phone card");
        // the phone's 칸 배치 tiles: every look and size, two phones; the car's % arrives in the unit shown (MainActivity)
        int tiles=0;for(String lang:new String[]{"ko","en"})for(int u=0;u<2;u++){UiText.configure(lang,"ko");Telemetry.setGradeUnit(u);
            for(final int kind:new int[]{com.i30pd.seconddisplay.Pages.NUM,com.i30pd.seconddisplay.Pages.BAR,com.i30pd.seconddisplay.Pages.GRAPH,com.i30pd.seconddisplay.Pages.RING,com.i30pd.seconddisplay.Pages.RING+1,com.i30pd.seconddisplay.Pages.VBAR})
            for(float[] ph:new float[][]{{2340,1080,2.75f},{1280,720,2}})for(int[] z:new int[][]{{1,1},{2,1},{2,2},{3,2},{4,3},{6,3},{12,6}})for(float v:new float[]{12,-9,0,Float.NaN}){
                final float w=ph[0]*z[0]/12,h=ph[1]*z[1]/6,dp=ph[2];final com.i30pd.seconddisplay.Pages.Tile tl=new com.i30pd.seconddisplay.Pages.Tile();tl.kind=kind;tl.key=Telemetry.LABELS[G];
                final java.util.Map<String,Double> m=new java.util.HashMap<String,Double>();if(!Float.isNaN(v))m.put(tl.key,(double)Telemetry.displayValue(G,v));
                int k=mark((int)w+20,(int)h+20,c->{com.i30pd.seconddisplay.TileDraw d=new com.i30pd.seconddisplay.TileDraw();d.dp=dp;d.draw(c,tl,new android.graphics.RectF(10,10,10+w,10+h),m,true,false,null,true,true,false,1000);},"tile "+kind+" "+z[0]+"x"+z[1]+" "+dp+" "+v);
                check(kind!=com.i30pd.seconddisplay.Pages.NUM||z[0]<3||k>0==!Float.isNaN(v),"a tile with room has the mark");tiles++;}}
        UiText.configure("ko","ko");Telemetry.setGradeUnit(0);
        check("+4".equals(com.i30pd.seconddisplay.TileDraw.text(G,4))&&com.i30pd.seconddisplay.Pages.range(Telemetry.LABELS[G])[0]==-Tiles.GRADE_SPAN,"the tile's own text and scale");
        // 설정 → 언어 · 단위: the row, its texts inside the pane and off the button
        for(String lang:new String[]{"ko","en"}){UiText.configure(lang,"ko");for(int z=0;z<5;z++){Grade.zero(z==4?-.7f:0);Grade.zeroState=Math.min(z,3);
            final PitRenderer p=new PitRenderer();p.setSettings(SettingsLayout.LANG,"ko",-1,new int[]{0,-1,0});p.setPicker(true,true,0);p.appVersion="test-1223g";final Telemetry m=new Telemetry();m.tm(7,0,true,t);
            final float top=SettingsLayout.top(SettingsLayout.LANG,SettingsLayout.UNIT_GRADE),h=SettingsLayout.itemH(SettingsLayout.LANG),bl=SettingsLayout.infoBtnL();final int[] in=new int[1];final String w=lang+" zero "+z;
            Canvas.textHook=(x,b)->{if(b[2]>top&&b[2]<top+h&&b[0]>SettingsLayout.PANE_L){in[0]++;check(b[1]<=bl-8||b[0]>=bl&&b[1]<=SettingsLayout.PANE_R,w+": \""+x+"\" runs into the button "+b[0]+".."+b[1]);}};
            BufferedImage i;final long at=t;try{i=img(800,480,c->p.draw(c,800,480,true,m,at,0,true,null));}finally{Canvas.textHook=null;}
            check(in[0]>=4,w+": name, state, unit, button: "+in[0]);save(i,"settings_"+lang+"_"+z);}}
        check(SettingsLayout.itemH(SettingsLayout.LANG)>=40,"rows tall enough to tap: "+SettingsLayout.itemH(SettingsLayout.LANG));
        UiText.configure("ko","ko");Grade.zero(0);
        check(bads==0,bads+" places:\n"+bad);
        System.out.println("GradeShowTest ok, "+n+" places, "+tiles+" tiles, row "+SettingsLayout.itemH(SettingsLayout.LANG));
    }
}
