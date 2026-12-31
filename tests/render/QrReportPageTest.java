package com.veloster.vehicle;

import android.graphics.Canvas;
import com.veloster.diagnostics.CarCrash;
import com.veloster.diagnostics.QrReport;
import com.veloster.i18n.UiText;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;

/** QR 신고: the page for every car, fuel, gearbox, language, day and night — texts beside the QR, inside the page and not small — the QR
 *  as drawn, what a report takes from the car (none of it: engine off), and the 진단 status row clear of its button.
 *  -Dshots=FOLDER: the pictures, with .txt beside each page for tests/qr_read.py. */
public final class QrReportPageTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static final String BUILD="eng.vmadmin.20260114.084130";
    static void save(BufferedImage b,String n,QrReport r)throws Exception{String d=System.getProperty("shots");if(d==null)return;n=n.replace(' ','_');
        javax.imageio.ImageIO.write(b,"png",new File(d,n+".png"));if(r!=null)Files.write(new File(d,n+".txt").toPath(),r.pageUrl().getBytes("US-ASCII"));}
    static void look(boolean night){DayNight.HOLD.night=night;Look.sync(night);}
    static BufferedImage page(QrReport r,String was,String w){
        final QrReportPage p=new QrReportPage(r,was);BufferedImage b=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);
        Canvas.textHook=(x,q)->check(q[0]>=QrReportPage.L-1&&q[1]<=QrReportPage.R+1&&q[2]>=0&&q[3]<=480,w+": \""+x+"\" "+Arrays.toString(q));
        try{p.draw(new Canvas(b.createGraphics()));}finally{Canvas.textHook=null;}
        check(p.least>=10.5f,w+": a text of "+p.least+" px");
        com.veloster.diagnostics.Qr z=r.qr(456);int px=456/(z.size+8),at=12+(456-z.size*px)/2,paper=Look.night?0xc8:0xff;check(px>=QrReport.PX,w+": "+px+" px");
        for(int y=-4;y<z.size+4;y++)for(int x=-4;x<z.size+4;x++){boolean dark=x>=0&&y>=0&&x<z.size&&y<z.size&&z.dark[y][x];
            for(int e:new int[]{0,px-1})check((b.getRGB(at+x*px+e,at+y*px+e)&255)==(dark?0:paper),w+": square "+x+","+y);}
        return b;}
    static String log(int i){long t=1_798_000_000_000L-i*86400000L;String app="test-1226d-0123abcd · pd_kr · PETROL · DCT · auto";
        StackTraceElement a=new StackTraceElement("android.os.BinderProxy","transact","B.java",-2),o=new StackTraceElement("com.veloster.vehicle.HscanDataClient","registerListener","H.java",431),v=new StackTraceElement("com.veloster.vehicle.VehicleDash","engineMain","V.java",1689);
        if(i%2==1)return CarCrash.text(t,CarCrash.STALL+" 12s",app,"main",null,new StackTraceElement[]{a,o,v},null);
        Throwable e=new IllegalStateException("speed 87");e.setStackTrace(new StackTraceElement[]{a,o,v});return CarCrash.text(t,CarCrash.CRASH,app,"main",e,null,null);}
    public static void main(String[] a)throws Exception{
        boolean was=Look.night;File dir=Files.createTempDirectory("qr").toFile(),none=Files.createTempDirectory("qr0").toFile();
        for(int i=2;i>=0;i--)CarCrash.keep(dir,1_798_000_000_000L-i*86400000L,log(i));
        // what the car says: nothing with the engine off or no state yet, and it still makes a report
        Telemetry m=new Telemetry();long t=1_000_000;VehicleProfile prof=m.profile();
        QrReport off=QrReportPage.report("ABCD-2345","v",BUILD,null,prof,false,null);check(!off.can&&!off.obd&&!off.phone&&off.records.isEmpty(),"no state: a report without values");
        Telemetry.Sample[] s=new Telemetry.Sample[FloatPanel.example().length];check(!QrReportPage.can(s)&&!QrReportPage.obd(s),"no samples");
        s[0]=new Telemetry.Sample(0,true,false,true,false,0);check(QrReportPage.can(s)&&!QrReportPage.obd(s),"ignition on, OBD silent");
        s[Telemetry.FUEL_LEVEL]=s[0];check(QrReportPage.obd(s),"OBD");
        check(!SettingsBackup.setting(SettingsBackup.PREFS,QrReportPage.KEY),"the last number is not in a settings file");
        int pages=0;
        for(String lang:new String[]{"ko","en"})for(int night=0;night<2;night++){UiText.configure(lang,"ko");look(night==1);
            for(String car:new String[]{"pd_kr","ad_kr","adpe_kr","js_kr","jsn_kr","os_kr","os19_kr","tlfl_kr","qx_kr","tm_kr","ig19_kr","osev_kr","lffl_kr","lfflhev_kr","lfflphev_kr","ig_kr","ighev_kr","nc18_kr"}){CarModel.use(car);
                for(VehicleProfile.Fuel f:new VehicleProfile.Fuel[]{VehicleProfile.Fuel.PETROL,VehicleProfile.Fuel.DIESEL})for(VehicleProfile.Trans g:VehicleProfile.Trans.values()){
                    VehicleProfile v=VehicleProfile.car(f,g);String w=lang+(night==1?" night ":" day ")+car+" "+f+" "+g;
                    QrReport r=QrReportPage.report("ABCD-2345","test-1226d-0123abcd",BUILD,s,v,true,dir);
                    check(r.car.equals(car)&&r.diesel==(f==VehicleProfile.Fuel.DIESEL)&&r.gearbox.equals(g.name()),w+": "+r.pageUrl());
                    check(r.records.size()==3&&r.records.get(0).equals(log(0)),w+": the newest record first");
                    BufferedImage b=page(r,"EFGH-6789|1797900000000",w);check(r.taken==2,w+": "+r.taken+" records");pages++;
                    if(car.equals("pd_kr")||f==VehicleProfile.Fuel.PETROL&&g==VehicleProfile.Trans.AT)save(b,w,r);
                    if(g!=VehicleProfile.Trans.MT&&!car.equals("lffl_kr"))continue;
                    Telemetry.transPick=g;row(m,t,w);Telemetry.transPick=null;}}
            CarModel.use("pd_kr");QrReport r=QrReportPage.report("ABCD-2345","test-1226d-0123abcd",BUILD,null,prof,false,none);save(page(r,null,lang+" first"),lang+(night==1?" night":" day")+" first off",r);
            for(String bad:new String[]{"","x","ABCD-2345","ABCD-2345|x","<b>|1"})page(r,bad,lang+" last "+bad);}
        obdRow();
        look(was);UiText.configure("ko","ko");
        System.out.println("PASS QrReportPageTest ("+pages+" pages)");
    }
    /** 설정 → 진단 on a unit without Blue Link: OBD로 읽기 is the last row, inside the pane in both languages, off and on; the values it brings are no CAN. */
    static void obdRow()throws Exception{
        ObdOnly.unit("ig_kr","daudiopluslow_ig_kr");CarModel.use("ig_kr");check(SettingsLayout.count(SettingsLayout.DIAG)==SettingsLayout.DIAG_OBD+1,"the row");
        Telemetry m=new Telemetry();long t=1_000_000;m.obd(0x0c,0x1a,0xf8,t);m.obd(0x0d,60,0,t);
        for(String lang:new String[]{"ko","en"})for(int k=0;k<3;k++){UiText.configure(lang,"ko");look(false);ObdOnly.turn(k>0);
            if(k==2){ObdOnly.Run r=ObdOnly.now=new ObdOnly.Run(0);r.done(r.next(1),1,46,new byte[]{0x41,0,0,0x18,0,0},false);check(r.live!=null&&r.has(0x0c)&&!r.has(0x05),"its list");}
            PitRenderer p=new PitRenderer();p.setSettings(SettingsLayout.DIAG,UiText.language(),-1,new int[]{0,-1,0});p.setPicker(true,true,0);p.appVersion="test-1231f-0123abcd";
            float top=SettingsLayout.top(SettingsLayout.DIAG,SettingsLayout.DIAG_OBD),h=SettingsLayout.itemH(SettingsLayout.DIAG);final float y0=top;final float y1=top+h;final int[] in=new int[1];
            BufferedImage s=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);for(int i=0;i<2;i++)p.draw(new Canvas(s.createGraphics()),800,480,false,m,t,0,false,null);
            final java.util.List<float[]> q=new java.util.ArrayList<float[]>();Canvas.textHook=(x,r)->{if(r[2]>y0&&r[3]<y1&&r[0]>SettingsLayout.PANE_L){q.add(r.clone());check(r[1]<=796,"\""+x+"\" "+Arrays.toString(r));}};
            try{p.draw(new Canvas(s.createGraphics()),800,480,false,m,t,0,false,null);}finally{Canvas.textHook=null;}
            save(s,"obd row "+lang+" "+k,null);check(q.size()>=2,"the row's texts: "+q.size()+" at "+y0);
            Telemetry.Sample[] v=m.snapshot(t);check(QrReportPage.can(v)==(k==0)&&QrReportPage.obd(v)==(k>0),"what the status row says "+k);}
        ObdOnly.turn(false);ObdOnly.unit("pd_kr","daudioplus_pd_kr");CarModel.use("pd_kr");check(SettingsLayout.count(SettingsLayout.DIAG)==SettingsLayout.DIAG_OBD,"no row on the i30 PD");}
    /** 설정 → 진단: the row's two texts end before [QR 신고]. */
    static void row(Telemetry m,long t,String w)throws Exception{
        PitRenderer p=new PitRenderer();p.setSettings(SettingsLayout.DIAG,UiText.language(),-1,new int[]{0,-1,0});p.setPicker(true,true,0);p.appVersion="test-1226d-0123abcd";
        final float top=SettingsLayout.top(SettingsLayout.DIAG,SettingsLayout.DIAG_STATUS),h=SettingsLayout.itemH(SettingsLayout.DIAG),l=SettingsLayout.qrBtnL();final int[] in=new int[1];
        final java.util.function.BiConsumer<String,float[]> hook=(x,r)->{if(r[2]>top&&r[2]<top+h&&r[0]>SettingsLayout.PANE_L){in[0]++;check(r[1]<=l-4||r[0]>=l&&r[1]<=l+SettingsLayout.QR_BTN_W,w+": \""+x+"\" "+r[0]+".."+r[1]);}};
        BufferedImage s=new BufferedImage(800,480,BufferedImage.TYPE_INT_RGB);p.draw(new Canvas(s.createGraphics()),800,480,false,m,t,0,false,null);p.draw(new Canvas(s.createGraphics()),800,480,false,m,t,0,false,null);   // the screen behind is drawn and kept
        in[0]=0;Canvas.textHook=hook;try{p.draw(new Canvas(s.createGraphics()),800,480,false,m,t,0,false,null);}finally{Canvas.textHook=null;}
        check(in[0]==3,w+": the row's texts "+in[0]);save(s,"row "+w,null);}
}
