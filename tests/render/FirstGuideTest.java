package com.veloster.vehicle;

import android.graphics.Canvas;
import com.veloster.i18n.UiText;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;

/** 처음 쓰는 법: who sees it and at which opening (state, at), and its page: every text at its own size in both languages, inside
 *  the page, day and night; the QR as drawn is the one for the language; the settings row with its two buttons. */
public final class FirstGuideTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    /** An app start and its openings, as VehicleDash runs them. */
    static final class Car {String saved;boolean ran,asked=true,news;
        void start(){saved=FirstGuide.state(saved,ran);ran=true;news=false;}   // the order is saved from the first start on
        int open(boolean known,boolean moving){int at=news?FirstGuide.HOLD:FirstGuide.at(FirstGuide.WAIT.equals(saved),asked,known,moving);if(at==FirstGuide.NEWS)news=true;return at;}
        void close(){saved=FirstGuide.DONE;}}
    static void look(boolean night){DayNight.HOLD.night=night;Look.sync(night);}
    static void decision(){
        final int H=FirstGuide.HOLD,P=FirstGuide.PASS,G=FirstGuide.GUIDE,N=FirstGuide.NEWS;
        Car c=new Car();c.start();   // a new install
        check(c.open(false,false)==H,"no value from the car yet: wait");check(c.open(true,true)==P,"opened on the move: not now");
        check(c.open(true,false)==G,"stopped: the guide");check(c.open(true,false)==G,"driven off, not closed: again at the next stop");
        c.start();check(c.open(true,false)==G,"and after a restart");c.close();check(c.open(true,false)==N,"closed: 업데이트 내역 from now on");
        c.start();check(c.open(true,false)==N,"never again");
        c=new Car();c.ran=true;c.start();check(c.open(true,false)==N,"an update over an app that ran here: no guide");
        c=new Car();c.asked=false;c.start();check(c.open(true,false)==H,"the 저장해 둔 설정 question first");
        c.asked=true;check(c.open(true,false)==G,"새로 시작: the guide");
        c=new Car();c.asked=false;c.start();c.close();c.asked=true;c.start();check(c.open(true,false)==N,"settings put back: none");
        check(FirstGuide.state("",false).equals(FirstGuide.DONE),"a damaged value: none");
        check(!SettingsBackup.setting(SettingsBackup.PREFS,FirstGuide.KEY),"not in a settings file");
    }
    static BufferedImage page(FirstGuide g){BufferedImage b=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        Canvas.textHook=(x,r)->check(r[0]>=0&&r[1]<=800&&r[2]>=0&&r[3]<=480,"off the page: "+x);try{g.draw(new Canvas(b.createGraphics()));}finally{Canvas.textHook=null;}return b;}
    static void save(BufferedImage b,String n)throws Exception{String d=System.getProperty("shots");if(d!=null)javax.imageio.ImageIO.write(b,"png",new File(d,n+".png"));}
    public static void main(String[] a)throws Exception{
        decision();
        Telemetry m=new Telemetry();long t=1_000_000;m.tm(7,0,true,t);m.tm(0,750,true,t);m.tm(1,88,true,t);
        FloatPanel.shape=FloatPanel.OFF;boolean was=Look.night;int[] sum=new int[2];
        for(String theme:new String[]{"n","amber"})for(String lang:new String[]{"ko","en"})for(int night=0;night<2;night++){
            UiText.configure(lang,"ko");Theme.select(theme);look(night==1);String w=theme+" "+lang+(night==1?" night":"");
            FirstGuide g=new FirstGuide();g.pictures(ClusterPicker.defaultOrder(),7,0,ClusterPicker.F1,m,m.profile(),t);FirstGuide.shrunk=0;
            check(g.label(FirstGuide.CLOSE).equals(UiText.t("건너뛰기")),w+": skip");BufferedImage none=page(g);save(none,w.replace(' ','_')+"_0");
            g.done[FirstGuide.SCREENS]=g.done[FirstGuide.FLOAT]=true;check(g.label(FirstGuide.CLOSE).equals(UiText.t("완료")),w+": done");
            BufferedImage two=page(g);save(two,w.replace(' ','_')+"_2");g.done[FirstGuide.PHONE]=true;save(page(g),w.replace(' ','_')+"_3");
            check(FirstGuide.shrunk==0,w+": "+FirstGuide.shrunk+" texts too long for their place");
            float[] b=FirstGuide.button(FirstGuide.FLOAT);check(none.getRGB((int)b[0]+8,366)!=two.getRGB((int)b[0]+8,366),w+": a done card's button looks different");
            for(String car:new String[]{"js_kr","ad_kr","adpe_kr","lffl_kr","ig_kr","os_kr","os19_kr","tlfl_kr","qx_kr","tm_kr","ig19_kr","vf_kr","vfsd_kr","nc18_kr","lfflhev_kr","lfflphev_kr","aehev_kr","aephev_kr","ighev_kr","ighev19_kr"}){CarModel.use(car);BufferedImage o=page(g);save(o,car+"_"+w.replace(' ','_'));   // every car takes updates from the phone or a USB stick
                check(FirstGuide.shrunk==0,w+": "+car);}
            CarModel.use("pd_kr");
            long q=0;for(int y=0;y<33;y++)for(int x=0;x<33;x++){int rgb=none.getRGB(532+(244-148)/2+(x+2)*4+2,72+(y+2)*4+2)&255;q=q*31+(rgb<100?1:0);}
            int k=lang.equals("ko")?0:1;check(sum[k]==0||sum[k]==(int)q,w+": the same QR day and night");sum[k]=(int)q;
            // 설정 → 언어 · 단위: name, version, two buttons, none over another
            PitRenderer p=new PitRenderer();p.setSettings(SettingsLayout.LANG,lang,-1,new int[]{0,-1,0});p.setPicker(true,true,0);p.appVersion="test-1225a-0123abcd";
            final float top=SettingsLayout.top(SettingsLayout.LANG,SettingsLayout.INFO),h=SettingsLayout.itemH(SettingsLayout.LANG),gl=SettingsLayout.guideBtnL(),il=SettingsLayout.infoBtnL();int[] in=new int[1];
            Canvas.textHook=(x,r)->{if(r[2]>top&&r[2]<top+h&&r[0]>SettingsLayout.PANE_L){in[0]++;check(r[1]<=gl-4||r[0]>=gl&&r[1]<=gl+SettingsLayout.GUIDE_BTN_W||r[0]>=il,w+": \""+x+"\" "+r[0]+".."+r[1]);}};
            BufferedImage s=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);try{p.draw(new Canvas(s.createGraphics()),800,480,false,m,t,0,false,null);}finally{Canvas.textHook=null;}
            check(in[0]==4,w+": the row's texts "+in[0]);save(s,"settings_"+w.replace(' ','_'));}
        check(sum[0]!=sum[1],"each language its own page");
        look(was);Theme.select("n");UiText.configure("ko","ko");
        System.out.println("FirstGuideTest ok");
    }
}
