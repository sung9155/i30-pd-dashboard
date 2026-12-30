package com.veloster.vehicle;

import android.graphics.Canvas;
import com.i30pd.seconddisplay.Pages;
import com.i30pd.seconddisplay.TileDraw;
import com.veloster.i18n.UiText;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** 배터리 충전율 · 전류 · 온도 (owner 12-23) in every place they can be picked, 참고 and not: 전체 조망 at each size and style, its 항목
 *  list, the floating window's shapes, looks and sizes, 게이지 · 그래프, the phone's card and 칸 배치 tiles: no text over another, none
 *  outside. The car's screens at their defaults are the same with the sensor as without, 전체 조망's 배터리 card and N 에이펙스's battery box apart. With -Dbat.out=DIR: the pictures. */
public final class BatteryShowTest {
    static final int SOC=Telemetry.BAT_SOC,A=Telemetry.BAT_CURRENT,T=Telemetry.BAT_TEMP;static final int[] ALL={SOC,A,T};
    static final StringBuilder bad=new StringBuilder();static int bads;
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    interface Draw{void on(Canvas c);}
    /** Draws it and checks its texts from y top on: inside w x h, none over another. */
    static BufferedImage at(int w,int h,float top,Draw d,String what){
        BufferedImage i=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);final List<Object[]> l=new ArrayList<Object[]>();
        Canvas.textHook=(x,b)->{if(b[2]>top&&!x.trim().isEmpty())l.add(new Object[]{x,b});};
        try{d.on(new Canvas(i.createGraphics()));}finally{Canvas.textHook=null;}
        for(int k=0;k<l.size();k++){float[] p=(float[])l.get(k)[1];if(p[0]<-1||p[1]>w+1||p[2]>h+1)say(what+": \""+l.get(k)[0]+"\" outside "+p[0]+".."+p[1]+" of "+w);
            for(int j=0;j<k;j++){float[] q=(float[])l.get(j)[1];if(l.get(k)[0].equals(l.get(j)[0])&&Math.abs(p[0]-q[0])<3&&Math.abs(p[2]-q[2])<3)continue;   // a glow: the same text twice
                float x=Math.min(p[1],q[1])-Math.max(p[0],q[0]),y=Math.min(p[2],q[2])-Math.max(p[2]-.7f*p[3],q[2]-.7f*q[3]);
                if(x>1.5f&&y>1.5f)say(what+": \""+l.get(k)[0]+"\" over \""+l.get(j)[0]+"\" by "+x+" x "+y);}}
        return i;}
    static void say(String s){if(bads++<25)bad.append(s).append('\n');}
    static void save(BufferedImage i,String n)throws Exception{String o=System.getProperty("bat.out");if(o!=null)javax.imageio.ImageIO.write(i,"png",new File(o,n+".png"));}
    static void feed(Telemetry m,float soc,float a,float t,boolean ref,long now){m.tm(Telemetry.BAT_REF,ref?1:0,true,now);if(Float.isNaN(soc))return;m.tm(SOC,soc,true,now);m.tm(A,a,true,now);m.tm(T,t,true,now);}
    static Telemetry.Sample s(float v){boolean ok=!Float.isNaN(v);return new Telemetry.Sample(v,ok,false,ok,false,0);}

    public static void main(String[] args)throws Exception{
        Theme.select("n");long t=9_000_000;int n=0,tiles=0;final float X=Float.NaN;
        float[][] vs={{100,-50.5f,-12},{64,3.5f,26},{X,X,X}};
        for(String lang:new String[]{"ko","en"})for(final boolean ref:new boolean[]{false,true}){UiText.configure(lang,"ko");
            for(final float[] v:vs){String who=lang+(ref?" ref ":" ")+v[0]+" ";
                for(int z=0;z<4;z++)for(int st=0;st<(z==0?3:1);st++){final OverviewLayout o=new OverviewLayout();for(int q=0;q<o.all();q++)o.on(o.item(q),false);
                    for(int s:ALL){o.on(s,true);o.size(s,z);o.style(s,z==0?st:2);}
                    final Telemetry m=new Telemetry();t+=5000;final long at=t;feed(m,v[0],v[1],v[2],ref,at);
                    BufferedImage i=at(800,480,58,c->{PitRenderer p=new PitRenderer();p.setOverviewLayout(o);p.draw(c,800,480,false,m,at,0,false,null);},who+"overview "+OverviewLayout.SIZE_NAMES[z]+" style "+st);
                    if(v[0]==64)save(i,"overview_"+lang+(ref?"_ref_":"_")+z+st);n++;}
                for(int st=0;st<3;st++){final int style=st;for(final int s:ALL)at(252,190,0,c->{GaugeRenderer g=new GaugeRenderer();Telemetry.Sample[] q=new Telemetry().snapshot(0);q[s]=s(v[s==SOC?0:s==A?1:2]);g.begin(q,null,0,VehicleProfile.PETROL_DCT);g.card(c,0,s,style,252,190);},who+"gauge "+s+" "+st);}
                for(final int s:ALL){final Telemetry m=new Telemetry();for(int k=0;k<40;k++)feed(m,v[0],v[1]+(k%7),v[2],ref,t+k*500);final long at=t+20000;
                    at(800,480,53,c->{GraphLayout g=new GraphLayout();for(int k=0;k<GraphLayout.SLOTS;k++)g.signal(k,s);new GraphRenderer().draw(c,m,at,g);},who+"graph "+s);
                    for(final float ml:new float[]{0,18})at(147,98,0,c->{SpareCell k=new SpareCell();k.minLabel=ml;k.draw(c,s,v[s==SOC?0:s==A?1:2]);},who+"phone card "+s);}
                if(v[0]==100)continue;
                final Telemetry.Sample[] q=FloatPanel.example().clone();for(int k=0;k<3;k++)q[ALL[k]]=s(v[k]);FloatPanel.glideOn=false;
                for(int k=0;k<FloatPanel.cells.length;k++)FloatPanel.cells[k]=ALL[k%3];
                for(final int sh:FloatPanel.FORMS)for(int sk=0;sk<FloatPanel.skinCount();sk++)for(final int c0:FloatPanel.counts(sh))for(final int size:new int[]{0,1,3}){if(sh==FloatPanel.MUSIC)continue;
                    FloatPanel.skin=0;FloatPanel.dn=DayNight.NIGHT;DayNight.HOLD.night=true;FloatPanel.skinDay=FloatPanel.skinNight=sk;FloatPanel.shape=sh;FloatPanel.count=c0;FloatPanel.size=size;
                    BufferedImage i=at((int)Math.ceil(FloatPanel.width(sh,c0,size)),(int)Math.ceil(FloatPanel.height(sh,c0,size)),0,c->FloatPanel.drawStill(c,sh,c0,size,q,VehicleProfile.PETROL_DCT,1000),who+"float shape "+sh+" look "+sk+" x"+c0+" size "+size);
                    if(v[0]==64&&"ko".equals(lang)&&sh==FloatPanel.CARD&&sk==0&&c0==4&&size==1)save(i,"float"+(ref?"_ref":""));n++;}
            }
            // the phone's 칸 배치 tiles
            for(final int kind:new int[]{Pages.NUM,Pages.BAR,Pages.GRAPH,Pages.RING,Pages.RING+1,Pages.VBAR})for(final int s:ALL)
                for(float[] ph:new float[][]{{2340,1080,2.75f},{1280,720,2}})for(int[] z:new int[][]{{2,1},{2,2},{3,2},{4,3},{6,3},{12,6}})for(final float[] v:vs){
                    final float w=ph[0]*z[0]/12,h=ph[1]*z[1]/6,dp=ph[2],val=v[s==SOC?0:s==A?1:2];final boolean[] full=new boolean[1];
                    for(final int sig:new int[]{s==SOC?Telemetry.ENGINE_LOAD:s==A?Telemetry.STEERING:Telemetry.INTAKE,s}){   // a value of the same width from before first: a tile already too small for that one is not these values' doing
                        final Pages.Tile tl=new Pages.Tile();tl.kind=kind;tl.key=Telemetry.LABELS[sig];final java.util.Map<String,Double> m=new java.util.HashMap<String,Double>();if(!Float.isNaN(val))m.put(tl.key,(double)val);
                        int b0=bads,l0=bad.length();at((int)w+20,(int)h+20,0,c->{TileDraw d=new TileDraw();d.dp=dp;d.draw(c,tl,new android.graphics.RectF(10,10,10+w,10+h),m,true,false,null,true,true,false,1000);},lang+" tile "+kind+" "+sig+" "+z[0]+"x"+z[1]+" "+dp+" "+val);
                        if(sig!=s)full[0]=bads>b0;if(sig!=s||full[0]){bads=b0;bad.setLength(l0);}}tiles++;}
            // 항목: 24 rows, names clear of the notes
            final OverviewLayout o=new OverviewLayout();for(int k=0;k<o.all();k++)o.on(o.item(k),false);final Telemetry m=new Telemetry();t+=5000;final long at=t;feed(m,64,3.5f,26,ref,at);
            save(at(800,480,53,c->{PitRenderer p=new PitRenderer();p.setOverviewLayout(o);p.ovEdit=p.ovList=true;p.draw(c,800,480,false,m,at,0,false,null);},lang+" 항목 list"),"list_"+lang+(ref?"_ref":""));
        }
        UiText.configure("ko","ko");
        check("+4.0".equals(TileDraw.text(A,4))&&"-50.5".equals(TileDraw.text(A,-50.5))&&"26".equals(TileDraw.text(T,26))&&"64".equals(TileDraw.text(SOC,64)),"the phone tile's texts are the car's");
        check(Pages.range(Telemetry.LABELS[A])[0]==-50&&Pages.range(Telemetry.LABELS[T])[1]==60&&Pages.range(Telemetry.LABELS[SOC])[1]==100,"its scales");
        Pages.Tile k=new Pages.Tile();k.key="배터리 SOC";Telemetry flag=new Telemetry();flag.tm(Telemetry.BAT_REF,1,true,t);check("충전율 참고".equals(k.title()),"a tile saved before reads 참고: "+k.title());
        flag.tm(Telemetry.BAT_REF,0,true,t);check("배터리 충전율".equals(k.title())&&"배터리 SOC".equals(k.key),"or 배터리 충전율, its key kept");

        // every car screen as it opens: the same picture with the sensor's values and without (레트로's FUEL stays FUEL)
        int screens=0;for(int sc=0;sc<ClusterPicker.COUNT;sc++)for(int look=0;look<8;look++){if(!ClusterPicker.has(sc)||look>0&&!hasLook(sc))break;
            t+=5000;BufferedImage[] two=new BufferedImage[2];
            for(int q=0;q<2;q++){final Telemetry m=new Telemetry();m.tm(0,2100,true,t);m.tm(7,50,true,t);m.tm(2,88,true,t);m.tm(Telemetry.BAT_VOLTAGE,14.2f,true,t);m.tm(Telemetry.FUEL_LEVEL,41,true,t);if(q==1)feed(m,64,3.5f,26,true,t);
                final int page=sc;final long at=t;PitRenderer.look(sc,look);two[q]=new BufferedImage(800,480,BufferedImage.TYPE_INT_ARGB);
                PitRenderer p=new PitRenderer();if(page==ClusterPicker.GAUGES)p.setGaugeLayout(new GaugeLayout());else if(page==ClusterPicker.GRAPHS)p.setGraphLayout(new GraphLayout());else if(page>0){p.setSymmetric(true);p.setPage(ClusterPicker.page(page));}
                CarEngine.state=null;p.draw(new Canvas(two[q].createGraphics()),800,480,false,m,at,0,false,null);}
            PitRenderer.look(sc,0);screens++;if(sc==ClusterPicker.RETRO8)save(two[1],"retro"+look);
            OverviewLayout ov=new OverviewLayout();int V=Telemetry.BAT_VOLTAGE;   // but 전체 조망's 배터리 card (owner 12-24, BatteryCardTest); F1 without its page switch draws 전체 조망 here; and N 에이펙스's 타이어 tab right of the voltage (12-30, ApexTest)
            for(int y=52;y<480;y++)for(int x=0;x<800;x++)if(!((sc==0||sc==ClusterPicker.F1)&&x>=ov.left(V)-1&&x<=ov.left(V)+ov.width(V)+1&&y>=ov.top(V)-1&&y<=ov.top(V)+ov.height(V)+1)&&!(sc==ClusterPicker.APEX&&look%3==2&&x>=540&&x<=787&&y>=396&&y<=468)&&two[0].getRGB(x,y)!=two[1].getRGB(x,y)){save(two[0],"was");save(two[1],"now");throw new AssertionError("screen "+sc+" look "+look+" differs at "+x+","+y);}}
        check(bads==0,bads+" places:\n"+bad);
        System.out.println("BatteryShowTest ok, "+n+" places, "+tiles+" tiles, "+screens+" screens unchanged");
    }
    static boolean hasLook(int s){for(int x:PitRenderer.LOOK_SCREENS)if(x==s)return true;return false;}
}
