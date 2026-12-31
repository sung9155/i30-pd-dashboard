// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.dashboard;

import com.veloster.diagnostics.CarCrash;
import com.veloster.diagnostics.QrReport;
import com.veloster.diagnostics.Report;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;

/** 후방 보기, the camera not back: when the app ends itself and when it waits, and the records of an app that went (RearWait, RearGate.wanted, RearMark). */
public final class RearWaitTest {
    static int checks;
    static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static final int U=RearGate.UNKNOWN;
    static RearGate.Stock stock(int reverse,int front,int rear,int call){RearGate.Stock s=new RearGate.Stock();s.variant=0;s.reverse=reverse;s.front=front;s.rear=rear;s.call=call;return s;}
    static String wanted(RearGate.Stock s,int view,int gear,long ago,float kmh,char lever){return RearGate.wanted(s,view,gear,ago,kmh,lever);}

    /** The guard's loop with time made up: closed at 0, the stock services answer every 40 ms from ASK_MS on. */
    static class Run{
        String must,own,stock,by;long ownAt=-1,ownEnd=Long.MAX_VALUE,stockFrom=-1,stockTo=Long.MAX_VALUE,hangs=Long.MAX_VALUE,frozenAt=-1,frozenMs;long ended=-1;
        Run go(){
            RearWait w=new RearWait(5000);long heard=0;
            for(long t=0;t<=20000;t+=RearWait.STEP_MS){
                if(t==frozenAt)t+=frozenMs;   // the whole app: the guard is the first to run again
                else if(t>=RearWait.ASK_MS&&t<hangs&&t%40==0)heard=5000+t;
                by=w.next(5000+t,must,t>=ownAt&&ownAt>=0&&t<ownEnd?own:null,heard!=0&&stockFrom>=0&&heard-5000>=stockFrom&&heard-5000<stockTo?stock:null,heard);
                if(by!=null){ended=t;return this;}
            }
            return this;}
        boolean at(long from,long to,String why){return ended>=from&&ended<=to&&why.equals(by);}
        public String toString(){return by+" at "+ended;}
    }
    public static void main(String[] a)throws Exception{
        long soon=RearGate.RELEASE_MS+RearWait.STEP_MS;Run r;
        check(RearGate.RELEASE_MS==1000&&RearWait.LIMIT_MS==10000,"the limits the owner set");
        // nobody asks for the camera: to the limit, not before, not after
        r=new Run().go();check(r.at(10000,10010,RearWait.LIMIT),"no reverse: 10 s, "+r);
        // closed for R, a stock view or a crash: at 1 s as before
        for(String m:new String[]{RearGate.REVERSE,RearGate.STOCK,"crash"}){r=new Run();r.must=m;r.go();check(r.at(1000,soon,m),"closed for it: "+r);}
        // R while it waits, from our own signals and from a stock service
        for(String m:new String[]{RearGate.REVERSE,RearGate.STOCK,RearGate.SOON}){
            r=new Run();r.own=m;r.ownAt=3000;r.go();check(r.at(3000,3010,m),"own signal at 3 s: "+r);
            r=new Run();r.stock=m;r.stockFrom=3000;r.go();check(r.at(3000,3050,m),"stock service at 3 s: "+r);}
        // R before the first second is over: at 1 s, also when it is no longer there then
        r=new Run();r.own=RearGate.REVERSE;r.ownAt=300;r.go();check(r.at(1000,soon,RearGate.REVERSE),"R at 0.3 s: "+r);
        r=new Run();r.own=RearGate.REVERSE;r.ownAt=300;r.ownEnd=600;r.go();check(r.at(1000,soon,RearGate.REVERSE),"R from 0.3 to 0.6 s: "+r);
        r=new Run();r.stock=RearGate.STOCK;r.stockFrom=520;r.stockTo=640;r.go();check(r.at(1000,soon,RearGate.STOCK),"a stock view for a moment: "+r);
        // cannot be read: at once after 1 s; the asking hangs: no later than 0.3 s after its last answer, at 1 s when there was none
        r=new Run();r.own=RearGate.SILENT;r.ownAt=0;r.go();check(r.at(1000,soon,RearGate.SILENT),"no speed or lever: "+r);
        r=new Run();r.stock=RearGate.UNREAD;r.stockFrom=2000;r.go();check(r.at(2000,2050,RearGate.UNREAD),"a stock service gone at 2 s: "+r);
        r=new Run();r.stock=RearGate.UNREAD;r.stockFrom=520;r.stockTo=640;r.go();check(r.at(10000,10010,RearWait.LIMIT),"unread for a moment, read again: "+r);
        r=new Run();r.hangs=0;r.go();check(r.at(1000,soon,RearGate.UNREAD),"never answered: "+r);
        r=new Run();r.hangs=2000;r.go();check(r.at(2000,2320,RearGate.UNREAD),"the asking hangs at 2 s: "+r);
        r=new Run();r.hangs=900;r.go();check(r.at(1000,1300,RearGate.UNREAD),"hangs just before 1 s: "+r);
        // the whole app stood still for 3 s: the asking gets its turn; the limit goes by the clock
        r=new Run();r.frozenAt=1500;r.frozenMs=3000;r.go();check(r.at(10000,10020,RearWait.LIMIT),"a standstill is not silence: "+r);
        r=new Run();r.frozenAt=200;r.frozenMs=3000;r.go();check(r.at(10000,10020,RearWait.LIMIT),"nor before the first answer: "+r);
        r=new Run();r.frozenAt=1500;r.frozenMs=3000;r.hangs=1500;r.go();check(r.at(4500,4850,RearGate.UNREAD),"silent after it: "+r);

        // what counts as wanted: a call and standing still do not, what is not known does
        for(char l:new char[]{'P','N','D','?'})for(float k:new float[]{0,3,60}){
            check(wanted(null,0,U,-1,k,l)==null&&wanted(stock(0,0,0,0),0,U,-1,k,l)==null&&wanted(stock(0,0,0,1),0,U,-1,k,l)==null&&wanted(stock(0,0,0,U),0,0,4000,k,l)==null,"nobody, "+l+k);
            check(wanted(stock(1,0,0,1),0,U,-1,k,l)==RearGate.REVERSE&&wanted(stock(0,1,0,1),0,U,-1,k,l)==RearGate.STOCK&&wanted(stock(0,0,1,1),0,U,-1,k,l)==RearGate.STOCK,"the stock side, a call or not");
            check(wanted(stock(U,0,0,1),0,U,-1,k,l)==RearGate.UNREAD&&wanted(stock(0,U,0,1),0,U,-1,k,l)==RearGate.UNREAD&&wanted(stock(0,0,U,1),0,U,-1,k,l)==RearGate.UNREAD,"unread, a call or not");
            for(RearGate.Stock s:new RearGate.Stock[]{null,stock(0,0,0,0)})
                check(wanted(s,0,7,-1,k,l)==RearGate.REVERSE&&wanted(s,1,U,-1,k,l)==RearGate.STOCK&&wanted(s,0,U,100,k,l)==RearGate.SOON,"our own signals");}
        check(wanted(null,0,U,-1,0,'R')==RearGate.REVERSE&&wanted(null,0,U,-1,Float.NaN,'D')==RearGate.SILENT&&wanted(null,0,U,-1,5,(char)0)==RearGate.SILENT,"the lever, no car signal");

        File root=Files.createTempDirectory("vn-rearmark-").toFile();
        try{
            // the record of an app that ended itself: what the phone shows and what the QR takes
            long now=1797000000000L,wall=now-183000;
            StackTraceElement[] at={new StackTraceElement("android.hardware.Camera","native_release",null,-2),new StackTraceElement("android.hardware.Camera","release","Camera.java",300),new StackTraceElement("com.veloster.dashboard.RearPip","free","RearPip.java",277)};
            String t=RearMark.ended(now,"test-x · pd_kr",wall,RearGate.FAILED,1011,RearGate.REVERSE,at);
            check(t.startsWith("앱 꺼짐 ")&&t.contains("RearEnd:no-picture:1011ms:reverse\n")&&t.contains("native_release")&&t.contains("RearPip.free"),t);
            String b=QrReport.brief(t);check(b!=null&&b.startsWith("C ")&&b.contains(" RearEnd:no-picture:1011ms:reverse Camera.native_release RearPip.free:277"),"QR: "+b);
            check(CarCrash.title(t).startsWith("앱 꺼짐 ")&&!CarCrash.title(t).contains("test-x"),"the phone's list");
            for(String why:new String[]{RearGate.REVERSE,RearGate.STOCK,RearGate.CALL,RearGate.UNREAD,RearGate.OTHER,RearGate.SOON,RearGate.STILL,RearGate.SILENT,RearGate.FAILED,null,"tap","texture gone",RearWait.LIMIT})
                check(RearGate.code(why).matches("[a-z-]+"),"plain letters: "+why);

            // gone with the window up: the same start of the head unit and the same installation, once
            File dir=new File(root,"d"),proc=new File(root,"proc");String pkg="com.veloster.dashboard";
            check(RearMark.gone(dir,"b1",7,proc,pkg)==null,"no window was open");
            RearMark.put(dir,"b1",7,4321,wall);
            String[] m=RearMark.gone(dir,"b1",7,proc,pkg);check(m!=null&&m[0].equals("4321")&&m[1].equals(String.valueOf(wall)),"gone: "+Arrays.toString(m));
            check(RearMark.gone(dir,"b2",7,proc,pkg)==null&&RearMark.gone(dir,null,7,proc,pkg)==null,"the car was switched off, or cannot be told");
            check(RearMark.gone(dir,"b1",8,proc,pkg)==null,"an update or an installation");
            new File(proc,"4321").mkdirs();Report.write(new File(proc,"4321/cmdline"),pkg+"\0");check(RearMark.gone(dir,"b1",7,proc,pkg)==null,"still running (the sound's process asks)");
            Report.write(new File(proc,"4321/cmdline"),"other\0");check(RearMark.gone(dir,"b1",7,proc,pkg)!=null,"the number is another process's now");
            String g=RearMark.gone(now,"test-x",m[1],Arrays.asList("12-11 14:03:10.000  4321  4330 F libc    : Fatal signal 11 (SIGSEGV)"));
            check(g.contains("후방 보기 중 앱이 사라짐")&&g.contains("Fatal signal 11")&&QrReport.brief(g).endsWith(" RearGone:opened_183s_ago"),"its record: "+g+QrReport.brief(g));
            String at0=new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS",java.util.Locale.US).format(new java.util.Date(wall+1000)),l=" 960  980 I ActivityManager: Force stopping ";
            check(RearMark.stopped(Arrays.asList(at0+l+"package com.veloster.dashboard uid=10050"),m[1])&&!RearMark.stopped(Arrays.asList("01-01 00:00:00.000"+l+"com.veloster.dashboard appid=1",at0+l+"com.other"),m[1]),"told to stop while the window was up, or before it");
            CarCrash.keep(dir,now,g);check(RearMark.gone(dir,"b1",7,proc,pkg)==null,"not twice");
            // the app ended itself and was gone before the mark was off
            CarCrash.clear(dir,now);CarCrash.keep(dir,now,t);check(RearMark.gone(dir,"b1",7,proc,pkg)==null,"already recorded");
            RearMark.put(dir,"b1",7,4400,wall+1);check(RearMark.gone(dir,"b1",7,proc,pkg)!=null,"the next window is another one");
            RearMark.clear(dir);check(RearMark.gone(dir,"b1",7,proc,pkg)==null,"closed");
            Report.write(new File(dir,RearMark.FILE),"b1\n7\n43");check(RearMark.gone(dir,"b1",7,proc,pkg)==null,"cut off while written");
            RearMark.put(null,"b1",7,1,1);RearMark.put(new File(root,"e"),null,7,1,1);check(!new File(root,"e").exists(),"no folder, no start: nothing");
        }finally{del(root);}
        System.out.println("PASS: 후방 보기 camera not back: waits, ends for R / stock / unread / 10 s, records ("+checks+" checks)");
    }
    static void del(File f){File[] l=f.listFiles();if(l!=null)for(File c:l)del(c);f.delete();}
}
