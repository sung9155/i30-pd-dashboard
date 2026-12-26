import com.veloster.diagnostics.CarCrash;
import com.veloster.diagnostics.Qr;
import com.veloster.diagnostics.QrReport;
import com.veloster.diagnostics.Report;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;

/** QrReport: both addresses carry the report and nothing private, are plain ASCII, and fit a QR of 4 px a module or more.
 *  With a folder: the QRs as PNG + .txt, for tests/qr_read.py. No network: the real form is never opened. */
public final class QrReportTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static StackTraceElement at(String c,String m,int l){return new StackTraceElement(c,m,c.substring(c.lastIndexOf('.')+1)+".java",l);}
    static QrReport report(int records){
        QrReport r=new QrReport();r.no="ABCD-2345";r.version="test-1226c-0123abcd";r.car="pd_kr";r.build="eng.vmadmin.20260114.084130";r.gearbox="DCT";r.can=true;r.phone=true;
        // what must never come out: an address, a place, a mail, a phone's address, a speed, in a message and in the log
        Throwable e=new IllegalStateException("KMHH0000000000000 37.123456 a.b@example.com 00:11:22:33:44:55");
        e.setStackTrace(new StackTraceElement[]{at("android.graphics.Canvas","throwIfRecycled",1127),at("android.graphics.Canvas","drawBitmap",1165),at("com.veloster.vehicle.MaintenanceCluster","drawTripSummary",10829),at("com.veloster.vehicle.PitRenderer","drawStillLayer",1650),at("com.veloster.vehicle.VehicleDash","onDraw",2100)});
        String app="test-1226c-0123abcd · pd_kr · PETROL · DCT · auto";long t=1_798_000_000_000L;
        if(records>0)r.records.add(CarCrash.text(t,CarCrash.CRASH,app,"main",e,null,Arrays.asList("12-26 14:03:00.000  1  1 I VehicleDash: speed 87 odo 12345 37.123456 a.b@example.com")));
        if(records>1)r.records.add(CarCrash.text(t-86400000L,CarCrash.STALL+" 12s",app,"main",null,new StackTraceElement[]{at("android.os.BinderProxy","transact",-2),at("com.veloster.vehicle.HscanDataClient","registerListener",431),at("com.veloster.vehicle.VehicleDash","engineMain",1689)},null));
        if(records>2)r.records.add(r.records.get(0));
        return r;
    }
    public static void main(String[] a)throws Exception{
        check(QrReport.brief(report(1).records.get(0)).matches("C \\d\\d-\\d\\d_\\d\\d:\\d\\d test-1226c-0123abcd IllegalStateException Canvas.throwIfRecycled:1127 MaintenanceCluster.drawTripSummary:10829 PitRenderer.drawStillLayer:1650"),QrReport.brief(report(1).records.get(0)));
        check(QrReport.brief(report(2).records.get(1)).matches("S12 \\S+ \\S+ BinderProxy.transact HscanDataClient.registerListener:431 VehicleDash.engineMain:1689"),QrReport.brief(report(2).records.get(1)));
        check(QrReport.brief("")==null&&QrReport.brief("앱 꺼짐")==null,"not a record");
        for(int n=0;n<4;n++){QrReport r=report(n);String f=r.formUrl(),p=r.pageUrl();
            for(String u:new String[]{f,p}){String all=URLDecoder.decode(u,"UTF-8");check(u.matches("[\\x21-\\x7e]+"),"plain ASCII");
                for(String no:new String[]{"KMHH","37.12","@","00:11","speed","odo","12345","87 "})check(!all.contains(no),"private: "+no+" in "+all);
                check(all.contains("ABCD-2345"),"the number");}
            String[] kv=f.substring(f.indexOf('?')+1).split("&");check(kv.length==5&&kv[0].equals("usp=pp_url"),"the form's fields");
            String log=URLDecoder.decode(kv[4].substring(kv[4].indexOf('=')+1),"UTF-8");check(kv[4].startsWith(Report.ENTRY[4])&&log.equals(r.text())&&log.startsWith(Report.numberLine("ABCD-2345")),"기록 starts with the number, as Report's");
            check(!f.contains(Report.ENTRY[3]),"설명 is the user's own");
            check(p.startsWith(QrReport.PAGE+"#1~")&&p.indexOf('?')<0,"the report stays behind the #");
            for(String u:new String[]{f,p}){byte[] b=u.getBytes(StandardCharsets.US_ASCII);Qr q=Qr.fit(b,456,4);check(q!=null,"fits at 4 px");int px=456/(q.size+8);
                QrReport t=report(n);Qr z=t.qr(u==p,456);check(z!=null&&456/(z.size+8)>=QrReport.PX&&t.taken==Math.min(n,u==p?2:1),"5 px or more: "+t.taken+" of "+n+" records");
                String name=(u==f?"form":"page")+n;System.out.println(name+": "+b.length+" bytes, version "+q.version+(q.m?" M ":" L ")+q.size+" modules, "+px+" px");
                if(a.length>0){Files.write(new File(a[0],name+".txt").toPath(),b);int s=(q.size+8)*px;BufferedImage i=new BufferedImage(s,s,BufferedImage.TYPE_INT_RGB);
                    for(int y=0;y<s;y++)for(int x=0;x<s;x++){int mx=x/px-4,my=y/px-4;i.setRGB(x,y,mx>=0&&my>=0&&mx<q.size&&my<q.size&&q.dark[my][mx]?0:0xffffff);}
                    javax.imageio.ImageIO.write(i,"png",new File(a[0],name+".png"));}}}
        QrReport bad=report(0);bad.version="v1 <b>&entry.1=x\n";bad.build=null;check(!bad.formUrl().contains("<")&&!bad.formUrl().contains("entry.1=")&&!bad.pageUrl().contains("null"),"odd values cut");
        System.out.println("PASS QrReportTest");
    }
}
