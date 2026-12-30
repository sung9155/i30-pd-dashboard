import com.i30pd.seconddisplay.Frame;
import com.veloster.diagnostics.CarCrash;
import com.veloster.diagnostics.Report;
import java.io.File;
import java.nio.file.Files;
import java.util.*;

/** 오류 자동 첨부: the car's record (no messages, plain scrubbed log lines, bounded), kept 5, out as one line the phone's Frame
 *  reads, the phone's copy (new ones only), and the report's [차 오류] section. */
public class CarCrashTest {
    static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
    public static void main(String[] a)throws Exception{
        File root=Files.createTempDirectory("vn-carcrash-").toFile();
        try{
            Throwable e=new IllegalStateException("SECRET track title \"x\"");e.initCause(new NullPointerException("SECRET"));
            List<String> log=new ArrayList<String>();
            for(int i=0;i<30;i++)log.add("12-11 14:03:"+(10+i)+".000  4321  4330 I VehicleDash: line "+i);
            log.add("12-11 14:03:59.000  4321  4330 I VehicleDash: fix 37.56789,126.97812 dest 서울특별시 중구");   // Korean: dropped
            log.add("12-11 14:03:59.100  4321  4330 I VehicleDash: gps 37.56789,126.97812 phone 010-1234-5678 mac AA:BB:CC:DD:EE:FF");
            String t=CarCrash.text(1797000000000L,CarCrash.CRASH,"test-1211-abc","main",e,null,log);
            check(t.startsWith("앱 꺼짐 ")&&t.contains("IllegalStateException")&&t.contains("Caused by: java.lang.NullPointerException"),"types");
            check(!t.contains("SECRET")&&!t.contains("서울")&&!t.contains("37.56789")&&!t.contains("010-1234")&&!t.contains("AA:BB"),"private: "+t);
            check(t.contains("#.####")&&t.contains("line 29")&&!t.contains("line 15\n")&&t.contains("line 16\n")&&t.length()<=CarCrash.CHARS,"last plain lines, bounded");
            check(CarCrash.title(t).equals(t.substring(0,t.indexOf(" · "))),"title");
            StackTraceElement[] deep=new StackTraceElement[500];Arrays.fill(deep,new StackTraceElement("C","m","f",1));
            String st=CarCrash.text(1,CarCrash.STALL+" 8s","v","main",null,deep,null);check(st.startsWith("앱 멈춤 8s")&&st.length()<=CarCrash.CHARS&&st.contains("… 480"),"stall stack bounded");
            check(CarCrash.ours("12-11 14:03:10.000  4321  4330 I X: y",Collections.singleton("4321"))&&!CarCrash.ours("12-11 14:03:10.000  1111  4330 I X: y",Collections.singleton("4321")),"own pid");
            // the car keeps 5, the line has them newest first and drops the too old
            File car=new File(root,"car");long now=1797000000000L;
            for(int i=0;i<7;i++)CarCrash.keep(car,now-1000*(7-i),"r"+i+" \"q\"\\ \n x");
            CarCrash.keep(car,now-CarCrash.MAX_AGE_MS-5,"old");   // older than 30 days: pruned as the oldest anyway
            check(car.list().length==CarCrash.KEEP,"keep 5: "+Arrays.toString(car.list()));
            String line=CarCrash.outLine(car,now);
            Frame f=new Frame();f.feed(line);check(f.kind==Frame.CRASH&&f.crash.size()==5,"frame reads it");
            check("r6 \"q\"\\ \n x".equals(f.crash.get(0).get("t")),"escapes round trip, newest first");
            check(CarCrash.outLine(new File(root,"none"),now)==null&&CarCrash.outLine(null,now)==null,"no records: no line");
            // the phone: only newer than seen, again: nothing
            File ph=new File(root,"phone");long seen=CarCrash.take(ph,f.crash,0);
            check(CarCrash.kept(ph).length==5&&seen==now-1000,"phone keeps them");
            check(CarCrash.take(ph,f.crash,seen)==seen&&CarCrash.kept(ph).length==5,"same line again: nothing new");
            check("{\"ack\":\"crashclr\",\"n\":0}".equals(com.veloster.vehicle.CarOutlet.command("{\"cmd\":\"crashclr\",\"to\":123456789012345678901}")),"car: no folder, an odd number: no throw");
            // 신고 뒤 삭제: the phone's copies and the car's up to the reported id, by the outlet's command
            check(CarCrash.clear(ph,seen-2000)==3&&CarCrash.kept(ph).length==2,"phone: up to the id");
            check(CarCrash.clearLine(seen).equals("{\"cmd\":\"crashclr\",\"to\":"+seen+"}"),"clear line");
            check(Report.since("12-11 14:00:00.000 I/A( 1): old\n--- x\n12-11 14:05:00.001 I/A( 1): new\n","12-11 14:05:00.000").equals("12-11 14:05:00.001 I/A( 1): new\n"),"log after the cut");
            check(Report.since("12-11 14:00:00.000 I/A( 1): old\n","12-11 14:05:00.000").isEmpty()&&Report.since("x\n",null).equals("x\n"),"log: nothing new / no cut");
            // the report: picked sections only
            String r=Report.text("a","b","c",null,null,"car record\n","앱 기록","log");
            check(r.contains("[차 오류]\ncar record")&&!r.contains("[최근 오류]")&&r.contains("[앱 기록]\nlog"),"car section");
            String r2=Report.text("a","b","c",null,"",null,null,"log");
            check(r2.contains("[최근 오류]\n없음")&&!r2.contains("[차 오류]")&&!r2.contains("log"),"log left out");
            StringBuilder big=new StringBuilder();for(int i=0;i<20;i++)big.append("record ").append(i).append(' ').append(new String(new char[2990]).replace('\0','x')).append('\n');
            String r3=Report.text("a","b","c",null,null,big.toString(),"앱 기록","");check(r3.length()<Report.MAX_BYTES/2&&r3.contains("record 19"),"car section clipped, newest kept");
            System.out.println("PASS: car crash records: private, bounded, kept 5, line round trip, phone copy, report section");
        }finally{del(root);}
    }
    static void del(File f){File[] l=f.listFiles();if(l!=null)for(File c:l)del(c);f.delete();}
}
