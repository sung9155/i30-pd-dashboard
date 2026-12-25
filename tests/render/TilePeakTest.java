package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.RectF;
import com.i30pd.seconddisplay.Pages;
import com.i30pd.seconddisplay.TileDraw;
import com.i30pd.seconddisplay.Trace;
import com.veloster.i18n.UiText;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 폰 칸 배치's 최고값 · 모드별 색상 (owner 12-23): every look of a tile at every size on several phones, usual and widest readings,
 *  ko / en: the yellow figure is inside the tile, over no text, bar, arc or line, and the value keeps its size; a tile with room
 *  has it; nothing for gear, on / off, voltage. The mode's line changes nothing but the tile's top edge, a tile over its limit
 *  looks as before, and 출력 · 토크 have no decimals. */
public final class TilePeakTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static final class T{String s;float[] b;T(String s,float[] b){this.s=s;this.b=b;}}
    static List<T> texts=new ArrayList<T>();
    static Pages.Tile tile(int kind,int sig,String name){Pages.Tile t=new Pages.Tile();t.kind=kind;t.key=Telemetry.LABELS[sig];t.name=name;return t;}
    static BufferedImage draw(Pages.Tile t,float w,float h,float dp,Map<String,Double> v,Trace tr,boolean peaks,boolean marks,boolean ring){
        BufferedImage im=new BufferedImage((int)Math.ceil(w)+20,(int)Math.ceil(h)+20,BufferedImage.TYPE_INT_RGB);TileDraw d=new TileDraw();d.dp=dp;texts=new ArrayList<T>();
        Canvas.textHook=(s,b)->texts.add(new T(s,b));
        try{d.draw(new Canvas(im.createGraphics()),t,new RectF(10,10,10+w,10+h),v,true,false,tr,peaks,marks,ring,60000);}finally{Canvas.textHook=null;}
        return im;}
    static T peak(){T r=null;for(T t:texts)if(t.s.startsWith("▲ ")){check(r==null,"two peaks");r=t;}return r;}
    /** The number (white; NumText draws a narrow digit by itself, so a piece of it). */
    static T value(){for(T t:texts)if(((int)t.b[4]&0xffffff)==(Look.map(PitRenderer.WHITE)&0xffffff))return t;return null;}
    /** Only the tile's face and the yellow (and their blends) where the figure is. */
    static void clear(BufferedImage im,T p,String what){
        int x0=(int)p.b[0],x1=(int)Math.ceil(p.b[1]),y0=(int)(p.b[2]-p.b[3]*.74f),y1=(int)Math.ceil(p.b[2]);
        int f=Look.map(PitRenderer.PANEL),q=0xffd23f;float[] d=new float[3];float len=0;
        for(int k=0;k<3;k++){d[k]=(q>>16-8*k&255)-(f>>16-8*k&255);len+=d[k]*d[k];}
        for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++){int c=im.getRGB(x,y);float u=0,off=0;
            for(int k=0;k<3;k++)u+=((c>>16-8*k&255)-(f>>16-8*k&255))*d[k];u/=len;
            for(int k=0;k<3;k++)off=Math.max(off,Math.abs((c>>16-8*k&255)-(f>>16-8*k&255)-u*d[k]));
            check(off<14&&u>-.05f&&u<1.05f,what+": over something at "+x+","+y+" "+Integer.toHexString(c));}
    }
    public static void main(String[] a){
        Theme.select("n");Trace tr=new Trace();for(int i=0;i<600;i++)tr.add(i*100,40+30*Math.sin(i/40.0));
        float[][] sig={{0,3200,6400},{0,800,7012},{2,91,104},{7,64,122},{9,32,100},{17,.42f,1.23f},{17,-.83f,.03f},{58,222,812},{15,96,204},{15,8,299},{16,0,265,0},{16,24,265,1},{16,250,380,2},{66,73,142}};
        // px, px, dp: 20:9, 16:9, an old 720p, a long one, each on its side too
        float[][] phones={{2340,1080,2.75f},{1280,720,2}};int[][] sizes={{1,1},{1,2},{2,1},{2,2},{3,1},{3,2},{2,3},{4,3},{6,3},{1,4},{12,6}};
        int n=0,shown=0,room=0,roomShown=0;
        for(String lang:new String[]{"ko","en"}){UiText.configure(lang,"ko");
            for(float[] s:sig){int id=(int)s[0];Telemetry.setTorqueUnit(s.length>3?(int)s[3]:0);Peaks.clear();Telemetry m=new Telemetry();for(int k=0;k<12;k++)m.tm(id,s[2],true,1000+k*50);Peaks.feed(m.snapshot(1600),1600);
                Map<String,Double> v=new HashMap<String,Double>();v.put(Telemetry.LABELS[id],(double)Telemetry.displayValue(id,s[1]));
                for(float[] ph:phones)for(int port=0;port<2;port++){float W=port==1?ph[1]:ph[0],H=(port==1?ph[0]:ph[1])-34*ph[2];int cols=Pages.cols(port==1),rows=Pages.rows(port==1);
                    for(int[] z:sizes)if(z[0]<=cols&&z[1]<=rows)for(int kind:new int[]{Pages.NUM,Pages.BAR,Pages.GRAPH,Pages.RING,Pages.ARC,Pages.VBAR})for(String name:lang.equals("ko")?new String[]{"","유온","아주 긴 이름의 칸 하나"}:new String[]{""}){
                        float w=z[0]*W/cols-6*ph[2],h=z[1]*H/rows-6*ph[2];Pages.Tile t=tile(kind,id,name);String what=lang+" "+t.key+" "+s[1]+" kind "+kind+" "+z[0]+"x"+z[1]+" on "+W+"x"+H+" '"+name+"'";
                        draw(t,w,h,ph[2],v,tr,false,false,false);check(peak()==null,what+": a peak with 최고값 off");T was=value();
                        BufferedImage im=draw(t,w,h,ph[2],v,tr,true,true,false);T now=value(),p=peak();n++;
                        check(was!=null&&now!=null&&was.b[3]==now.b[3],what+": the value's size changed");
                        check(now.b[2]-now.b[3]*.74f>=10,what+": the value left the tile");
                        if(p!=null){shown++;check(p.s.equals("▲ "+TileDraw.text(id,Telemetry.displayValue(id,s[2]))),what+": "+p.s);
                            check(p.b[0]>=10&&p.b[1]<=10+w&&p.b[2]<=10+h&&p.b[2]-p.b[3]*.74f>=10+3*ph[2],what+": the peak left the tile");
                            for(T o:texts)if(o!=p&&!o.s.isEmpty())check(p.b[1]<=o.b[0]||p.b[0]>=o.b[1]||p.b[2]<=o.b[2]-o.b[3]*.72f||p.b[2]-p.b[3]*.72f>=o.b[2],what+": over '"+o.s+"'");
                            clear(im,p,what);}
                        if((id==15||id==16)&&name.isEmpty()&&kind==Pages.NUM)check(p!=null,what+": a number tile without its peak, "+Telemetry.UNITS[id]);   // 토크 265 on 2 x 1, where 마력 51 had it (owner 12-25)
                        if(z[0]>=2&&z[1]>=2&&!name.startsWith("아주")&&port==0){room++;if(p!=null)roomShown++;}
                    }}}}
        UiText.configure("ko","ko");Telemetry.setTorqueUnit(0);
        System.out.println("TilePeakTest: "+n+" tiles, "+shown+" with the peak; two cells each way on its side: "+roomShown+"/"+room);
        check(roomShown>=room*.9,"tiles with room have it: "+roomShown+"/"+room);
        for(int s:new int[]{8,22,23,24,30,Telemetry.BAT_VOLTAGE,Telemetry.AMBIENT,Telemetry.DCT_LIFE_ODD,Telemetry.DRIVE_MODE,Telemetry.TPMS_FL})check(TileDraw.peakOf(s)<0,"no peak for "+Telemetry.LABELS[s]);
        check(TileDraw.peakOf(-1)<0,"no peak for a value this app does not know");
        // 출력 · 토크 without decimals
        check(TileDraw.text(15,.13).equals("0")&&TileDraw.text(16,0).equals("0")&&TileDraw.text(15,203.6).equals("204"),"PS and N·m: whole numbers "+TileDraw.text(15,.13)+" "+TileDraw.text(16,0));
        // a tyre's own name on one cell: short, not cut
        draw(tile(Pages.NUM,70,""),195,159,2.75f,new HashMap<String,Double>(),tr,true,false,false);boolean s4=false;for(T x:texts)s4|=x.s.equals("앞왼 온도");check(s4,"앞왼 온도 on a narrow tile: "+texts.get(0).s+" "+texts.size());
        // 모드별 색상: the line is the mode's accent; only the top edge of a number tile differs; none on a tile over its limit
        Map<String,Double> v=new HashMap<String,Double>();v.put(Telemetry.LABELS[2],91.0);Pages.Tile t=tile(Pages.NUM,2,"");
        for(int[] mode:new int[][]{{0,Look.map(PitRenderer.BLUE)},{1,0xffff5a36},{3,0xff6fe39a}}){Theme.mode(mode[0]);
            BufferedImage x=draw(t,300,200,2,v,tr,true,false,false),y=draw(t,300,200,2,v,tr,true,true,false);
            check((y.getRGB(160,12)&0xffffff)==(mode[1]&0xffffff),"mode "+mode[0]+": "+Integer.toHexString(y.getRGB(160,12)));
            for(int j=0;j<220;j++)for(int i=0;i<320;i++)if(j>=17||j<9)check(x.getRGB(i,j)==y.getRGB(i,j),"the mode's line is only on the top edge "+i+","+j);
            t.hi=90;x=draw(t,300,200,2,v,tr,true,false,false);y=draw(t,300,200,2,v,tr,true,true,false);
            for(int j=0;j<220;j++)for(int i=0;i<320;i++)check(x.getRGB(i,j)==y.getRGB(i,j),"a warning has no mode colour on it");
            t.hi=Double.NaN;}
        Theme.mode(0);
        // 계속 경고음: every look shows which tile it is, and at a glance (its whole face)
        for(int kind=0;kind<=Pages.VBAR;kind++){t=tile(kind,2,"");t.hi=90;BufferedImage x=draw(t,300,200,2,v,tr,true,true,false),y=draw(t,300,200,2,v,tr,true,true,true);int d=0;
            for(int j=0;j<220;j++)for(int i=0;i<320;i++)if(x.getRGB(i,j)!=y.getRGB(i,j))d++;check(d>300*200*.7,"kind "+kind+" ringing looks like a plain warning: "+d);}
        System.out.println("TilePeakTest OK");
    }
}
