package com.veloster.vehicle;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;

/** 워프 · 쇼 · 엔진 (owner 12-24, the larger drafts), on the car and 폰 세로 at every phone's height. Wherever the values stand, no needle, star,
 *  light, ball or other text is over a number or a name or ends behind it (FaceOverlapTest.look): the rpm up its scale with the rest
 *  going through theirs, as 7DCT, 6MT and diesel, cold, braking and turning, 토크 농담 on and off, and nothing received. In every
 *  theme, by day and at night, each text reads on what is under it, and the night's page is darker. The accent is the one on
 *  show: the chosen theme's in NORMAL, ECO, SPORT and with no mode yet, the mode's only while 모드 색 is on; the redline keeps
 *  the warning's colour. 쇼's edge light reaches the phone's edges, not the car screen's, when the phone lies down.
 *  -Dface.out=DIR keeps the picture of each kind of failure. */
public final class WarpShowEngineTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static final int WARP=21,SHOW=7,ENGINE=19;static final int[] PAGES={SHOW,ENGINE,WARP};static final String[] NAMES={"쇼","엔진","워프"};
    /** Phones' areas under the 상단바 at a width of 800: a tablet, 16:9, 18:9, 19.5:9, 20:9, 21:9 and past the tallest. */
    static final float[] HEIGHTS={1180,1316,1502,1640,1684,1773,1900};
    private static final float[] SPD={0,9,88,188,288},TMP={-10,31,99,112,128,31,140},BRK={0,18.4f,0,62,0,0,188.8f};
    private static final int[] MODES={0,1,3};
    private static void fuel(Telemetry m,boolean diesel){if(diesel)try{java.lang.reflect.Field z=Telemetry.class.getDeclaredField("zeroSpark");z.setAccessible(true);z.setInt(m,9);}catch(ReflectiveOperationException e){throw new RuntimeException(e);}}
    /** The k-th frame's values, the rpm given. */
    static Telemetry feed(long t,int k,float rpm,boolean mt,boolean diesel){
        Telemetry m=new Telemetry();fuel(m,diesel);float a=.6f+.8f*(k%3)/2;
        FaceOverlapTest.set(m,t,0,rpm,7,SPD[k%5],8,k%11==10?Float.NaN:1+k%(mt?6:7),Telemetry.GEAR_SELECTOR,mt?Float.NaN:k%5,Telemetry.BOOST,-1+3.2f*(k%34)/33,2,TMP[k%7],1,TMP[(k+1)%7],Telemetry.OIL_ECU,TMP[(k+1)%7],Telemetry.INTAKE,TMP[(k+2)%7],
            10,BRK[k%7],11,(float)Math.sin(k*.4)*a,12,(float)Math.cos(k*.4)*a,Telemetry.CLUTCH_ODD,mt?Float.NaN:TMP[k%7]+60,Telemetry.CLUTCH_EVEN,mt?Float.NaN:TMP[(k+3)%7]+60,Telemetry.ENGINE_LOAD,k%111,Telemetry.FUEL_RATE,k%5==0?0:k*.7f%44,
            Telemetry.TORQUE,k*17%500,Telemetry.POWER,k*13%380,Telemetry.BAT_VOLTAGE,11.8f+k%30*.1f,Telemetry.RANGE,k*37%999,Telemetry.ODOMETER,k%2==0?12345:287654,Telemetry.DRIVE_MODE,MODES[k%3],Telemetry.MIL,k%4==0?1:0,Telemetry.DOOR_DRIVER,k%9==0?1:0,
            Telemetry.PARK_BRAKE,k%13==0?1:0,Telemetry.TURN_LEFT,k%4==1?1:0,Telemetry.TURN_RIGHT,k%4==3?1:0,Telemetry.TPMS_FL,k%17==0?24:35);
        if(diesel)FaceOverlapTest.set(m,t,Telemetry.DPF_REGEN,k%2,Telemetry.DPF_SOOT,k%2==0?18.8f:Float.NaN,Telemetry.DPF_DP,38);else m.tm(Telemetry.SPARK,-20+k%60,true,t);
        return m;
    }
    static void best(PitRenderer p,int k){DriveStats d=p.stats();d.maxBoost=k%2==0?1.24f:-.12f;d.maxG=k%2==0?1.88f:.08f;if(k%3==0)Telemetry.POWER_PEAK.reset();else Telemetry.POWER_PEAK.take(k%3==1?388:62,6200);}
    /** The rpm up its scale on page i; ph: the phone's area height (0: the car). */
    static long sweep(int i,float ph,VehicleProfile.Trans tr,boolean diesel,long t){
        boolean mt=tr==VehicleProfile.Trans.MT;Telemetry.transPick=tr;PitRenderer p=FaceOverlapTest.page(PAGES[i]);String at=NAMES[i]+" "+tr+(diesel?" diesel":"")+(ph>0?" "+(int)ph:"")+" rpm ";
        for(int k=0,rpm=0;rpm<=(diesel?6000:8000);rpm+=ph==0?70:290,k++){t+=250;best(p,k);PowerBand.onBars=k%5==0;   // 250 ms a frame: the stars stream
            FaceOverlapTest.draw(at+rpm,p,PAGES[i],ph,null,feed(t,k,rpm,mt,diesel),t);}
        PowerBand.onBars=false;Telemetry.POWER_PEAK.reset();FaceOverlapTest.draw(at+"—",FaceOverlapTest.page(PAGES[i]),PAGES[i],ph,null,new Telemetry(),t+=9000);Telemetry.transPick=null;return t;
    }

    private static BufferedImage picture(int s,Telemetry m,long t){
        BufferedImage i=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);PitRenderer p=FaceOverlapTest.page(s);p.stats().maxBoost=1.2f;p.draw(new Canvas(i.createGraphics()),800,480,false,m,t,0,false,null);return i;}
    private static int count(BufferedImage i,int rgb){int n=0;for(int y=52;y<480;y++)for(int x=0;x<800;x++)if((i.getRGB(x,y)&0xffffff)==(rgb&0xffffff))n++;return n;}
    /** 엔진's names are thin: the strongest pixel of GEAR's name, over the ground, how much of rgb it is (0: another hue). */
    private static double name(BufferedImage i,int rgb){int g=i.getRGB(560,300),b=0;double best=-1;for(int y=294;y<309;y++)for(int x=575;x<625;x++){int q=i.getRGB(x,y),l=(q>>16&255)+(q>>8&255)+(q&255);if(l>best){best=l;b=q;}}
        double s=0,n=0,off=0;for(int k=0;k<24;k+=8){double u=(b>>k&255)-(g>>k&255),v=(rgb>>k&255)-(g>>k&255);s+=u*v;n+=v*v;}s/=n;for(int k=0;k<24;k+=8)off=Math.max(off,Math.abs((b>>k&255)-(g>>k&255)-s*((rgb>>k&255)-(g>>k&255))));return off>12?0:s;}
    private static double light(BufferedImage i){double s=0;for(int y=52;y<480;y++)for(int x=0;x<800;x++){int c=i.getRGB(x,y);s+=.299*(c>>16&255)+.587*(c>>8&255)+.114*(c&255);}return s/800/428;}
    /** Every theme, day and night: the texts read (look), the accent is the one on show, the warning's colour its own, the night darker. */
    static long themes(long t){
        for(String id:Theme.IDS){double[][] lum=new double[2][3];
            for(int night=0;night<2;night++)for(int i=0;i<3;i++){int s=PAGES[i];String at=id+(night==1?" 밤 ":" ")+NAMES[i];
                Theme.select(id);DayNight.HOLD.night=night==1;
                for(int k:new int[]{7,13,20,33})for(float ph:new float[]{0,1502}){t+=5000;PitRenderer p=FaceOverlapTest.page(s);best(p,k);float rpm=k==7?3310:k==13?7200:k==20?1420:900;
                    FaceOverlapTest.draw(at+" "+k,p,s,ph,null,feed(t,k,rpm,false,false),t);}
                t+=5000;FaceOverlapTest.draw(at+" —",FaceOverlapTest.page(s),s,0,null,new Telemetry(),t);
                Telemetry m=new Telemetry();FaceOverlapTest.set(m,t+=5000,0,4600,7,88,8,3,Telemetry.BOOST,.9f,2,92,Telemetry.SPARK,8);lum[night][i]=light(picture(s,m,t));
                if(night==1){check(lum[1][i]<lum[0][i]*(id.equals("night")?1.01:.87),at+": darker than by day, "+lum[1][i]+" of "+lum[0][i]);continue;}   // 야간 is dark by day too
                for(int mode:new int[]{-1,0,1,3})for(int on=0;on<2;on++){   // the car's mode (-1: not known), 모드 색 off and on
                    if(on==1&&mode<=0)continue;Theme.mode(on==1?mode:-1);int want=on==1?mode==3?0xff6fe39a:0xffff5a36:Theme.of(id).accent;m=new Telemetry();
                    FaceOverlapTest.set(m,t+=5000,0,4600,7,88,8,3,Telemetry.BOOST,.9f,2,92,Telemetry.SPARK,8,Telemetry.DRIVE_MODE,mode<0?Float.NaN:mode);BufferedImage q=picture(s,m,t);
                    int n=count(q,PlateKit.dusk(want,.25f));double e=s==ENGINE?name(q,PlateKit.dusk(ClusterKit.mix(want,0xff9fabb1,.8f),.3f)):1;check(s==ENGINE?e>.6:n>2000,at+" mode "+mode+(on==1?" 모드 색":"")+": the accent on show, "+(s==ENGINE?"a name's "+e:n+" px")+" of "+Integer.toHexString(want));}
                Theme.mode(-1);m=new Telemetry();FaceOverlapTest.set(m,t+=5000,0,7400,7,88,8,3,Telemetry.SPARK,8);int warn=s==ENGINE?0xffff3030:Theme.of(id).danger,n=count(picture(s,m,t),warn);
                check(n>(s==ENGINE?300:3000),at+" over the redline: the warning's own colour, "+n+" px of "+Integer.toHexString(warn));}}
        DayNight.HOLD.night=false;Theme.select("n");return t;
    }

    /** 쇼 on a phone lying down (Board.pixelDash, Pages.lit): its light round the wider area. */
    static void wide(long t){
        check(com.i30pd.seconddisplay.Pages.lit(SHOW,0,2274,1080)&&!com.i30pd.seconddisplay.Pages.lit(SHOW,0,1080,2274)&&!com.i30pd.seconddisplay.Pages.lit(WARP,0,2274,1080),"쇼 alone, lying down");
        Telemetry m=new Telemetry();FaceOverlapTest.set(m,t,0,2480,7,64,8,3,10,70,Telemetry.SPARK,8);
        for(int side=0;side<2;side++){int w=side==0?1000:800,h=side==0?480:580;BufferedImage i=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);PitRenderer.pixelPhone(true,0,(w-800)/4,(h-480)/4);
            try{FaceOverlapTest.page(SHOW).draw(new Canvas(i.createGraphics()),800,480,false,m,t,0,false,null);}finally{PitRenderer.pixelPhone(false,0,0,0);}
            int in=(w>800?i.getRGB(810,300):i.getRGB(400,485))>>16&255,edge=(w>800?i.getRGB(w-1,300):i.getRGB(400,h-1))>>16&255,left=i.getRGB(0,300)>>16&255;
            check(edge>150&&Math.abs(edge-left)<8&&in<40,"a brake's light at the area's edge, none where the car's screen ends: "+edge+" "+left+" "+in);}
    }

    public static void main(String[] a)throws Exception{
        long t=70_000_000;PitRenderer.stillOn=false;LambdaCluster.FACE_BOLD=android.graphics.Typeface.createFromFile("apps/dashboard/res/raw/chakra_petch_bold.ttf");String was=Theme.chosen().id;
        PowerCurve pc=PowerCurve.shared();for(int n=0;n<PowerCurve.CONF_N;n++)for(int r=1050;r<5600;r+=100)pc.learn(r,r<2200?110+(r-1000)*.12f:r<4200?254:254-(r-4200)*.07f,100,95,85);   // the last bins not yet: its note shows
        try{String only=System.getProperty("cockpit.only","sweep,phone,themes");
            for(int i=0;i<3;i++){if(only.contains("sweep"))for(int k=0;k<3;k++)t=sweep(i,0,k==1?VehicleProfile.Trans.MT:VehicleProfile.Trans.DCT,k==2,t+100000);
                if(only.contains("phone"))for(int h=0;h<HEIGHTS.length;h++)t=sweep(i,HEIGHTS[h],h%3==1?VehicleProfile.Trans.MT:VehicleProfile.Trans.DCT,h%3==2,t+100000);}
            if(only.contains("themes")){com.veloster.i18n.UiText.configure("en","en");t=themes(t+100000);wide(t+=100000);}
        }finally{com.veloster.i18n.UiText.configure("ko","ko");PitRenderer.stillOn=true;Theme.mode(-1);DayNight.HOLD.night=false;Theme.select(was);pc.reset();Telemetry.transPick=null;PowerBand.onBars=false;Telemetry.POWER_PEAK.reset();}
        check(FaceOverlapTest.bads==0,FaceOverlapTest.bads+" places:\n"+FaceOverlapTest.bad);
        System.out.println("PASS WarpShowEngineTest: "+FaceOverlapTest.frames+" frames, nothing over a number, the accent on show in every theme");
    }
}
