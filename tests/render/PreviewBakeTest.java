package com.veloster.vehicle;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;

/** 화면 list's previews bake their faces at a quarter (ClusterKit.PREVIEW): each must look as one baked whole does. 레트로's glass was its
 *  800 px plate put unscaled on the small sheet: one corner of it over the whole preview, and kept so on the disk (12-26). */
public final class PreviewBakeTest {
    static final int W=76,H=41;static final float LIMIT=.35f;   // sound ones up to .31 (thin lines thinned), 레트로 with its plate gone .38 to .70 (its VFD, mostly dark, .26)
    static BufferedImage shot(int s,float bake,int w,int h)throws Exception{
        PitRenderer p=new PitRenderer();
        p.draw(new Canvas(new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB).createGraphics()),800,480,false,new Telemetry(),3_000_000,0,false,null);
        ClusterKit.PREVIEW=bake;
        try{for(int i=0;i<200&&!ready(p,s);i++)Thread.sleep(20);
            BufferedImage b=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);p.picture(new Canvas(b.createGraphics()),s,w,w*428/800f);return b;}
        finally{ClusterKit.PREVIEW=.25f;}
    }
    /** The faces made on their own thread (PitRenderer.thumb waits for them too). */
    static boolean ready(PitRenderer p,int s)throws Exception{
        if(s==ClusterPicker.ECO)return EcoCluster.ready();
        java.lang.reflect.Method m=PitRenderer.class.getDeclaredMethod("maker");m.setAccessible(true);PitRenderer k=(PitRenderer)m.invoke(p);
        Example.on(true);try{return s==ClusterPicker.DRAG?k.drag().ready():s!=ClusterPicker.CASSETTE||k.deck().ready();}finally{Example.on(false);}
    }
    /** The mean colour of 19 x 10 cells: what is where, not how a thin line fell on the pixels. */
    static float[] cells(BufferedImage a){
        int w=a.getWidth(),h=a.getHeight();float[] o=new float[19*10*3];
        for(int j=0;j<10;j++)for(int i=0;i<19;i++){int x0=i*w/19,x1=(i+1)*w/19,y0=j*h/10,y1=(j+1)*h/10;long[] t=new long[3];
            for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++){int p=a.getRGB(x,y);for(int k=0;k<3;k++)t[k]+=p>>8*k&255;}
            for(int k=0;k<3;k++)o[(j*19+i)*3+k]=t[k]/(float)((x1-x0)*(y1-y0));}
        return o;
    }
    /** The mean difference of the cells, in parts of the whole picture's own contrast. */
    static float diff(BufferedImage a,BufferedImage b){
        float[] p=cells(a),q=cells(b);float n=0,m=0,v=0;for(float x:p)m+=x/p.length;for(int i=0;i<p.length;i++){n+=Math.abs(p[i]-q[i]);v+=Math.abs(p[i]-m);}
        return n/Math.max(v,2f*p.length);
    }
    public static void main(String[] a)throws Exception{
        com.veloster.i18n.UiText.configure("ko","ko");Theme.select("n");Theme.mode(-1);
        String out=System.getProperty("vn.out");StringBuilder bad=new StringBuilder(),all=new StringBuilder();int n=0;
        for(int s=0;s<ClusterPicker.COUNT;s++){if(s==ClusterPicker.CARAUDIO)continue;   // baked whole, on its own thread
            boolean looks=false;for(int l:PitRenderer.LOOK_SCREENS)looks|=l==s;
            int was=looks?PitRenderer.look(s):0;
            for(int v=0;v<(looks?14:1);v++){
                if(looks){PitRenderer.look(s,v);if(PitRenderer.look(s)!=v)continue;}
                for(int f=0;f<(s==ClusterPicker.MUSIC?2:1);f++){MusicCluster.full=f==1;
                    BufferedImage whole=shot(s,1,800,428),small=shot(s,.25f,W,H);float d=diff(whole,small);n++;
                    String name=ClusterPicker.NAMES[s]+" "+v+(f==1?" full":"");all.append(String.format(java.util.Locale.US,"%s %.2f, ",name,d));
                    if(d>LIMIT)bad.append(String.format(java.util.Locale.US," %s %.2f",name,d));
                    if(out!=null){BufferedImage o=new BufferedImage(W*8+8,H*4,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D g=o.createGraphics();g.drawImage(whole,0,0,W*4,H*4,null);g.drawImage(small,W*4+8,0,W*4,H*4,null);
                        javax.imageio.ImageIO.write(o,"png",new java.io.File(out,"p"+s+"_"+v+"_"+f+".png"));}
                }MusicCluster.full=false;
            }
            if(looks)PitRenderer.look(s,was);
        }
        System.out.println(all);
        if(bad.length()>0)throw new AssertionError("baked small, not the same picture:"+bad);
        // 음악 bakes small too: its still was 800 x 428 in full colour for a 76 px picture
        java.lang.reflect.Method q=MusicCluster.class.getDeclaredMethod("q");q.setAccessible(true);
        Example.on(true);try{if((Float)q.invoke(null)!=ClusterKit.PREVIEW)throw new AssertionError("음악's preview is baked whole");}finally{Example.on(false);}
        if((Float)q.invoke(null)!=1f)throw new AssertionError("음악 on screen is baked whole");
        System.out.println("PASS PreviewBakeTest ("+n+" pictures)");
        System.exit(0);
    }
}
