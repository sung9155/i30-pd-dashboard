import com.veloster.diagnostics.CarCrash;
import com.veloster.diagnostics.Qr;
import com.veloster.diagnostics.QrReport;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;

/** QrReport: the address carries the report and nothing private, is plain ASCII, and fits a QR of 5 px a module or more. No network. */
public final class QrReportTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static StackTraceElement at(String c,String m,int l){return new StackTraceElement(c,m,c.substring(c.lastIndexOf('.')+1)+".java",l);}
    static final class AnErrorWithANameAsLongAsTheReportTakesOfIt extends RuntimeException{}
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
        for(int n=0;n<4;n++){QrReport r=report(n);Qr q=r.qr(456);String u=r.pageUrl();
            check(u.matches("[\\x21-\\x7e]+")&&u.startsWith(QrReport.PAGE+"#1~ABCD-2345~")&&u.indexOf('?')<0,"plain ASCII, all of it behind the #");
            for(String no:new String[]{"KMHH","37.12","@","00:11","speed","odo","12345","87!"})check(!u.contains(no),"private: "+no+" in "+u);
            int px=456/(q.size+8);check(px>=QrReport.PX&&r.taken==Math.min(n,2),px+" px, "+r.taken+" of "+n+" records");
            System.out.println("page"+n+": "+u.length()+" bytes, version "+q.version+(q.m?" M ":" L ")+q.size+" modules, "+px+" px");
            if(n==2)check(u.replaceAll("\\d\\d-\\d\\d_\\d\\d:\\d\\d","12-23_13:26").equals(new String(Files.readAllBytes(new File("tests/qr_page_sample.txt").toPath()),"UTF-8").trim()),"tests/qr_page_sample.txt, what qr_page.js reads, is not the app's: "+u);}
        // the longest there can be: the oldest record goes first, the QR stays readable
        StringBuilder w=new StringBuilder();for(int i=0;i<90;i++)w.append('W');String x=w.toString();QrReport r=report(0);r.version=r.build=r.car=x;r.gearbox="DCT";
        Throwable e=new AnErrorWithANameAsLongAsTheReportTakesOfIt();for(int i=0;i<2;i++){StackTraceElement[] f={at("a."+x,"m",1),at("com.veloster."+x,"m",22222),at("com.veloster."+x,"n",22222)};e.setStackTrace(f);r.records.add(CarCrash.text(1_798_000_000_000L-i*86400000L,CarCrash.CRASH,x,"main",e,null,null));}
        Qr q=r.qr(456);check(456/(q.size+8)>=QrReport.PX&&r.taken==1&&r.briefs().get(0).equals(QrReport.brief(r.records.get(0))),"the newest stays: "+r.taken+" at "+q.size);
        QrReport bad=report(0);bad.version="v1 <b>&entry.1=x\n~";bad.build=null;check(bad.pageUrl().endsWith("#1~ABCD-2345~v1bentry.1x~~pd_kr~PDCT~101"),"odd values cut: "+bad.pageUrl());
        System.out.println("PASS QrReportTest");
    }
}
