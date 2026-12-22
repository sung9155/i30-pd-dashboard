package com.veloster.vehicle;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * 출력·토크 screen proposal (PowerCluster): replays the car's own hscan logs (12-01 pulls: 207 PS @5820, 29.4 kgf·m
 * @4555) through Telemetry.hscanPd and the screen's tick(), so the curve and the runs are what the app would have learned, then
 * renders the four views, the floating / race one-liners and the comparison sheets.
 * Usage: PowerPreview <repo root> <out dir> <log>...   (logs in drive order; the dump has no clock: 25 ms a frame is assumed)
 */
public final class PowerPreview {
    static final long STEP=25;static boolean LOGRUNS=true;
    static Telemetry feedTo(PowerCluster k,DriveStats st,List<String> raw,int upTo,long[] clock,Telemetry m){
        for(int n=0;n<=upTo&&n<raw.size();n++){
            String hex=raw.get(n);byte[] b=new byte[hex.length()/2];
            for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(hex.substring(i*2,i*2+2),16);
            if(b.length<12)continue;int c=b[9]&255,i=11;
            for(int q=0;q<c&&i+2<=b.length;q++){int f=b[i]&255,l=b[i+1]&255;if(i+2+l>b.length)break;byte[] p=new byte[l];System.arraycopy(b,i+2,p,0,l);m.hscanPd(0xc7,f,p,clock[0]);i+=2+l;}
            Telemetry.Sample[] s=m.snapshot(clock[0]);st.update(s,clock[0]);PowerCurve.Run was=k.pc.last;k.background(s,clock[0]);learnFrom(s,clock[0]);
            if(k.pc.last!=was&&LOGRUNS)System.out.println("run "+n+": "+k.pc.last.peakPs+" PS @"+k.pc.last.peakPsRpm+" start "+k.pc.last.startKmh+" km/h, "+k.pc.last.seconds()+" s, 0-100 "+k.pc.last.t0100+", 60-120 "+k.pc.last.t60120);
            clock[0]+=STEP;
        }
        return m;
    }
    static float rv(Telemetry.Sample[] s,int i){return s[i].valid?s[i].value:Float.NaN;}
    /** What VehicleDash.powerTick does in the app, from a snapshot. */
    static void learnFrom(Telemetry.Sample[] s,long now){PowerCluster.learn(rv(s,0),rv(s,Telemetry.TORQUE),rv(s,Telemetry.POWER),rv(s,9),rv(s,Telemetry.ENGINE_LOAD),rv(s,7),now);}
    static List<String> read(String f)throws Exception{
        List<String> raw=new ArrayList<>();
        for(String line:Files.readAllLines(new File(f).toPath(),StandardCharsets.UTF_8))if(line.startsWith("RAW "))raw.add(line.substring(4).replace(" ","").trim());
        return raw;
    }
    static BufferedImage shot(PowerCluster k,Telemetry m,DriveStats st,long now,int view,VehicleProfile prof){
        k.view=view;BufferedImage img=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=img.createGraphics();g.setColor(new Color(0x06080a));g.fillRect(0,0,800,480);
        g.setColor(new Color(0x0c1216));g.fillRect(0,0,800,52);g.setColor(new Color(0x8b979d));g.setFont(new Font("Malgun Gothic",Font.PLAIN,18));
        g.drawString("i30 계기판  ·  출력·토크  (시안, 헤더 생략)",16,32);g.dispose();
        android.graphics.Canvas c=new android.graphics.Canvas(img.createGraphics());
        k.frame(c,m.snapshot(now),m,st,prof,now,null);k.frame(c,m.snapshot(now),m,st,prof,now+500,null);   // second frame: the cached art settles after the 500 ms rebuild gate
        return img;
    }
    /** Counts what a frame hands the canvas (the cached pictures are drawn into other canvases and not counted). */
    static final class Count extends android.graphics.Canvas {
        int bmp,path,text,line,shape;
        Count(Graphics2D g){super(g);}
        @Override public void drawBitmap(android.graphics.Bitmap b,float x,float y,android.graphics.Paint p){bmp++;super.drawBitmap(b,x,y,p);}
        @Override public void drawPath(android.graphics.Path q,android.graphics.Paint p){path++;super.drawPath(q,p);}
        @Override public void drawText(String s,float x,float y,android.graphics.Paint p){text++;super.drawText(s,x,y,p);}
        @Override public void drawLine(float a,float b,float c,float d,android.graphics.Paint p){line++;super.drawLine(a,b,c,d,p);}
        @Override public void drawRect(float l,float tt,float r,float bb,android.graphics.Paint p){shape++;super.drawRect(l,tt,r,bb,p);}
        @Override public void drawRoundRect(android.graphics.RectF r,float rx,float ry,android.graphics.Paint p){shape++;super.drawRoundRect(r,rx,ry,p);}
        @Override public void drawCircle(float x,float y,float r,android.graphics.Paint p){shape++;super.drawCircle(x,y,r,p);}
        public String toString(){return "bitmap "+bmp+", text "+text+", line "+line+", shape "+shape+", path "+path;}
    }
    /** A made-up 1.6 T-GDi torque curve for the synthetic run (N·m): plateau 2500-4500, 203 PS at 5600. */
    static float synNm(float rpm){float[] r={1000,1500,2000,2500,3000,3900,4500,5000,5600,6000,6500,7000},k={15,22.5f,28.5f,31.2f,31.9f,32f,30.4f,28.4f,25.9f,24f,21.6f,19f};
        for(int i=0;i<r.length-1;i++)if(rpm<=r[i+1]){float u=(rpm-r[i])/(r[i+1]-r[i]);return(k[i]+(k[i+1]-k[i])*u)*9.80665f*0.97f;}return k[k.length-1]*9.80665f;}
    static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    static void save(File out,String name,BufferedImage i)throws Exception{ImageIO.write(i,"png",new File(out,name+".png"));}
    static BufferedImage scale(BufferedImage s,double f){
        BufferedImage o=new BufferedImage((int)(s.getWidth()*f),(int)(s.getHeight()*f),BufferedImage.TYPE_INT_RGB);Graphics2D g=o.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);g.drawImage(s,0,0,o.getWidth(),o.getHeight(),null);g.dispose();return o;
    }
    static void caption(Graphics2D g,String s,int x,int y,int size,Color c){g.setColor(c);g.setFont(new Font("Malgun Gothic",Font.BOLD,size));g.drawString(s,x,y);}

    public static void main(String[] a)throws Exception{
        String root=a[0];File out=new File(a[1]);out.mkdirs();
        Theme.select(System.getProperty("preview.theme","n"));Telemetry.setTorqueUnit(Integer.getInteger("preview.torque",1));
        {File m=new File(root,"apps/dashboard/res/raw/chakra_petch_medium.ttf");if(m.isFile()){LambdaCluster.FACE=android.graphics.Typeface.createFromFile(m);LambdaCluster.FACE_BOLD=android.graphics.Typeface.createFromFile(new File(root,"apps/dashboard/res/raw/chakra_petch_bold.ttf"));}}
        VehicleProfile prof=VehicleProfile.PETROL_DCT;
        PowerCluster k=new PowerCluster();DriveStats st=new DriveStats();long[] clock={1_000_000};
        Telemetry m=null;
        for(int i=2;i<a.length;i++){Telemetry t=new Telemetry();feedTo(k,st,read(a[i]),Integer.MAX_VALUE,clock,t);m=t;}
        System.out.println("learned bins "+k.pc.bins()+", best run "+(k.pc.best==null?"none":k.pc.best.peakPs+" PS @"+k.pc.best.peakPsRpm+" 0-100 "+k.pc.best.t0100+" 60-120 "+k.pc.best.t60120+" n "+k.pc.best.n)+", last "+(k.pc.last==null?"none":k.pc.last.peakPs));
        // the logs hold one pull of 1 s or more: a 0-100 / 60-120 run is made up here (ref torque x 0.97, the learned gear ratios,
        // 1.5 t, drag, shifts at 6300 rpm with a 0.35 s lift) so the 풀가속 tab shows its times; it is the 마지막 런, the logged pull stays 최고 런
        PowerCurve.Run real=k.pc.best,syn=new PowerCurve.Run();
        {float kmh=0,tms=0;int g=1;double v=0;long t0=clock[0];float shiftUntil=-1;
         while(v<135/3.6&&tms<14000){float kk=st.ratios.rpmIn(100,g)/100f;float rpm=Math.max(1500,(float)(v*3.6)*kk);
            if(shiftUntil>tms){v-=0.04*0.6;rpm=(float)(v*3.6)*st.ratios.rpmIn(100,g+1)/100f;syn.add(t0+(long)tms,rpm,0,0,(float)(v*3.6));tms+=40;continue;}
            float nm=synNm(Math.min(rpm,6900));float ps=nm*rpm/PowerCluster.PS_DIV;
            double f=nm*kk*0.37699*0.9,drag=0.5*1.2*0.65*v*v+190,acc=Math.min((f-drag)/1500.0,7.0);
            if(rpm>=6300&&g<7){g++;shiftUntil=tms+350;}
            syn.add(t0+(long)tms,rpm,nm,ps,(float)(v*3.6));v+=acc*0.04;tms+=40;}
         k.pc.last=syn;System.out.println("synthetic run: "+syn.peakPs+" PS 0-100 "+syn.t0100+" 60-120 "+syn.t60120+" "+syn.seconds()+" s");}
        // the moment shown: mid-pull of the 12-01 run (frame 13282 of can_eve_pt: 3rd to 4th gear, 207 PS)
        List<String> eve=read(a[a.length-1]);Telemetry live=new Telemetry();long[] c2={clock[0]};
        feedTo(k,st,eve,13283,c2,live);long now=c2[0];k.pc.last=syn;
        BufferedImage[] v=new BufferedImage[4];
        for(int i=0;i<4;i++){if(i==3)k.pc.cur=null;v[i]=shot(k,live,st,now,i,prof);save(out,"view"+(i+1)+"_"+new String[]{"dyno","traction","powerband","run"}[i],v[i]);}
        for(int i=0;i<4;i++){k.view=i;BufferedImage tmp=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);Count cc=new Count(tmp.createGraphics());
            k.frame(cc,live.snapshot(now),live,st,prof,now,null);cc=new Count(tmp.createGraphics());k.frame(cc,live.snapshot(now),live,st,prof,now+10,null);   // second frame: the cache is good
            System.out.println("steady frame view "+(i+1)+": "+cc);}
        // ---- the real wiring: PitRenderer draws the page, the taps are VehicleDash's (clusterTap) ----
        PowerCurve.shared().last=syn;
        PitRenderer e=new PitRenderer();e.setSymmetric(true);e.setPage(ClusterPicker.page(ClusterPicker.POWER));
        if(!e.powerShown())throw new AssertionError("the 출력·토크 page is not the power screen");
        BufferedImage[] tab=new BufferedImage[4];
        for(int i=0;i<4;i++){
            for(int f=0;f<2;f++){tab[i]=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);e.draw(new android.graphics.Canvas(tab[i].createGraphics()),800,480,false,live,now+f*600,0,false,null);}
            save(out,"p_tab"+(i+1),tab[i]);
            if(!e.clusterTap(600,300))throw new AssertionError("a tap on the right half did not step the tab");   // next tab, 4th -> 1st
        }
        check(e.clusterTap(100,300),"left half taps");check(e.clusterTap(100,300),"left half taps");   // 1st -> 4th -> 3rd
        e.clusterTap(16+194*1+50,52+20);   // the strip: tab 2
        BufferedImage strip2=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);e.draw(new android.graphics.Canvas(strip2.createGraphics()),800,480,false,live,now+1200,0,false,null);
        save(out,"p_tab_after_strip_tap",strip2);
        // race page: the line off (as before) and on
        PitRenderer race=new PitRenderer();race.setSymmetric(true);race.setPage(PitRenderer.PAGE_RACE);
        BufferedImage roff=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB),ron=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        RaceRenderer.powerLine=false;race.draw(new android.graphics.Canvas(roff.createGraphics()),800,480,false,live,now,0,false,null);save(out,"p_race_off",roff);
        RaceRenderer.powerLine=true;race.draw(new android.graphics.Canvas(ron.createGraphics()),800,480,false,live,now,0,false,null);race.draw(new android.graphics.Canvas(ron.createGraphics()),800,480,false,live,now+700,0,false,null);save(out,"p_race_on",ron);
        RaceRenderer.powerLine=false;
        // floating window: the card with and without the strip
        int shape0=FloatPanel.shape;boolean glide0=FloatPanel.glideOn;FloatPanel.glideOn=false;
        BufferedImage[] fl=new BufferedImage[2];
        for(int on=0;on<2;on++){FloatPanel.powerStrip=on==1;FloatPanel.shape=FloatPanel.CARD;int n=4,sz=1;
            int w=FloatPanel.width(FloatPanel.CARD,n,sz),h=FloatPanel.height(FloatPanel.CARD,n,sz);
            fl[on]=new BufferedImage(w+40,h+40,BufferedImage.TYPE_INT_RGB);java.awt.Graphics2D g2=fl[on].createGraphics();g2.setColor(new Color(0x20262b));g2.fillRect(0,0,w+40,h+40);g2.translate(20,20);
            Telemetry.Sample[] q=live.snapshot(now);FloatPanel.draw(new android.graphics.Canvas(g2),FloatPanel.CARD,n,sz,q,prof,now);FloatPanel.draw(new android.graphics.Canvas(g2),FloatPanel.CARD,n,sz,q,prof,now+700);
            save(out,"p_float_"+(on==1?"on":"off"),fl[on]);}
        FloatPanel.powerStrip=false;FloatPanel.shape=shape0;FloatPanel.glideOn=glide0;
        System.out.println("float height "+FloatPanel.height(FloatPanel.CARD,4,1)+" -> with the strip "+(fl[1].getHeight()-40));

        // ---- one sheet: the four tabs, the race line off / on, the floating strip ----
        BufferedImage sheet=new BufferedImage(1640,1530,BufferedImage.TYPE_INT_RGB);Graphics2D g=sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);g.setColor(new Color(0x101417));g.fillRect(0,0,1640,1530);
        caption(g,"출력·토크 (화면 33) — 실차 12-01 로그 재생(207 PS @5820), 이 차가 낸 값만, 다이노 기준선 없음 · 오른쪽 절반 탭 = 다음 탭",20,30,20,new Color(0x5fe3e0));
        String[] ti={"1 다이노","2 견인력","3 파워밴드","4 풀가속"};
        for(int i=0;i<4;i++){int x=20+(i%2)*810,y=80+(i/2)*500;caption(g,ti[i],x,y-10,20,new Color(0xe9eef1));g.drawImage(tab[i],x,y,null);}
        caption(g,"레이스 화면 맨 아래 줄: 끔(기존) / 켬(설정 → 주행 모드 → 레이스 파워 밴드)",20,1090,20,new Color(0xe9eef1));
        g.drawImage(scale(roff,0.98),20,1100,null);g.drawImage(scale(ron,0.98),830,1100,null);
        g.dispose();save(out,"p_sheet",sheet);
    }
}
