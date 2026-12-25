import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import com.veloster.diagnostics.Report;
import java.io.File;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** 문제 알리기 · 기록 보내기 (Report, used by the phone app and the phone installer): the masking, the size bounds (the
 *  report, the records kept on the phone), the crash record an uncaught exception leaves, and the form POST against a
 *  stand-in server: its shape (five fields, UTF-8), kept when it does not go, sent later, dropped after TRIES. */
public final class ReportTest {
    static volatile File posting;static volatile int keptWhile=-1;
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    private static volatile int answer=200;private static final List<String> bodies=new ArrayList<String>(),types=new ArrayList<String>();

    public static void main(String[] a)throws Exception{
        // ---- masking ----
        String m=Report.mask("car 5C:AB:12:34:56:78 / 5c-ab-12-34-56-78, 010-1234-5678 01012345678 +82 10-1234-5678 +821012345678, a.b+c@mail.example.com, imei 356938035643809, id 9774d56d682e549c");
        for(String gone:new String[]{"5C:AB","5c-ab","1234-5678","01012345678","+82","mail.example","356938035643809","9774d56d682e549c"})check(!m.contains(gone),"masked: "+gone+" in "+m);
        check(m.contains("<MAC>")&&m.contains("<전화번호>")&&m.contains("<메일>")&&m.contains("<기기번호>"),"marks: "+m);
        String keep="12-09 11:20:33.123 I/SecondDisplay(12345): connected, t=1765270123456 ms, 0xff101315, v1.29.6, 4500 rpm, test-1209-0f9ca163, sha 25d751e94b8ad8a654c69be4dad163f3648d48786a80b70e73f5cccd6df01d9e, 0123456789abcdef0123";
        check(Report.mask(keep).equals(keep),"times, versions, colours, hashes stay: "+Report.mask(keep));
        check(Report.mask(null).isEmpty(),"null");

        // ---- clip: the newest lines stay, cut at a line start ----
        StringBuilder log=new StringBuilder();for(int i=0;i<5000;i++)log.append("line ").append(i).append(" 가나다라마바사\n");
        String c=Report.clip(log.toString(),45000);
        check(c.length()<=45000&&c.length()>44000,"about 45,000: "+c.length());
        check(c.endsWith("line 4999 가나다라마바사\n"),"the end kept");
        check(c.startsWith("… 앞 ")&&c.split("\n")[1].startsWith("line "),"cut at a line start: "+c.substring(0,60));
        check(Report.clip("short",45000).equals("short"),"short text untouched");

        // ---- the report: head, the crash records, the log giving way first ----
        String crashes="오류 2026-12-09 11:00:00 · 버전 0.16 (16) · 시작 후 0초 · bt-link\njava.lang.SecurityException: Need BLUETOOTH_CONNECT for 5C:AB:12:34:56:78\n\tat x.Y.z(Y.java:1)\n";
        String t=Report.text("폰 앱","0.16 (16)",Report.device("samsung","SM-S938N","17",37),new String[]{"차 연결: 페어링됨 · 블루투스",null,"차 앱 버전: 모름"},crashes,"앱 기록",log.toString());
        check(t.length()<=Report.MAX_CHARS+100,"report within the cell: "+t.length());
        check(t.startsWith("앱: 폰 앱\n앱 버전: 0.16 (16)\n기기: samsung SM-S938N · Android 17 (API 37)\n차 연결: 페어링됨 · 블루투스\n차 앱 버전: 모름\n"),"head: "+t.substring(0,120));
        check(t.contains("[최근 오류]\n오류 2026-12-09")&&t.contains("Need BLUETOOTH_CONNECT for <MAC>")&&t.contains("[앱 기록]\n")&&t.endsWith("line 4999 가나다라마바사\n"),"sections");
        check(Report.text("a","b","c",null,"","기록","x\n").contains("[최근 오류]\n없음\n"),"no crash: 없음");

        // ---- crash records: an uncaught exception leaves one; bounded, the oldest first out ----
        final File dir=Files.createTempDirectory("report").toFile();
        Report.install(dir,"0.16 (16)");
        Thread th=new Thread("bt-link"){public void run(){throw new SecurityException("Need android.permission.BLUETOOTH_CONNECT permission for 5C:AB:12:34:56:78, owner 010-1234-5678");}};
        th.start();th.join();
        File[] recs=Report.crashes(dir);
        check(recs.length==1,"one record: "+recs.length);
        String rec=Report.read(recs[0]);
        check(rec.startsWith("오류 20")&&rec.contains("버전 0.16 (16)")&&rec.contains("bt-link")&&rec.contains("java.lang.SecurityException")&&rec.contains("ReportTest"),"record: "+rec);
        check(!rec.contains("5C:AB")&&!rec.contains("1234-5678")&&rec.contains("<MAC>"),"the record is masked as it is written");
        check(Report.atStart(recs[0])&&Report.when(recs[0])>0,"lived under 15 s: a start crash");
        check(Report.unseen(dir,0)!=null&&Report.unseen(dir,Report.when(recs[0]))==null,"noticed once");
        {File old=Report.keepCrash(dir,Report.when(recs[0])-1000,60000,Report.crash(Report.when(recs[0])-1000,60000,"0.72 (72)","main",new RuntimeException("old")));
         check(Report.crashes(dir,"0.16 (16)").length==1&&Report.crashes(dir,"0.16 (16)")[0].equals(recs[0])&&Report.crashes(dir,"0.72 (72)").length==1&&Report.crashes(dir,"0.1 (1)").length==0,"this version's records only (owner 12-12: an older build's are not shown)");
         check(!Report.crashText(Report.crashes(dir,"0.16 (16)")).contains("RuntimeException: old"),"an older build's record not in the report text");old.delete();}
        check(!Report.atStart(Report.keepCrash(dir,Report.when(recs[0])+1,60000,"late")),"a later crash is not a start crash");
        String big=new String(new char[30000]).replace('\0','x');
        long base=Report.when(recs[0])+10;
        for(int i=0;i<40;i++)Report.keepCrash(dir,base+i,0,"n"+i+big);
        long sum=0;for(File f:Report.crashes(dir))sum+=f.length();
        File[] left=Report.crashes(dir);
        check(sum<=Report.KEEP_BYTES,"records within the bound: "+sum);
        check(Report.when(left[left.length-1])==base+39&&Report.when(left[0])>base,"the oldest went, the newest stays");
        check(Report.crashText(dir).startsWith("n39"),"newest first in the report");
        Throwable deep=new RuntimeException(big);
        check(Report.crash(1,2,"v","t",deep).length()<=Report.CRASH_CHARS+10,"one record bounded");

        // ---- the form ----
        HttpServer srv=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        srv.createContext("/formResponse",new HttpHandler(){public void handle(HttpExchange x)throws java.io.IOException{
            InputStream in=x.getRequestBody();java.io.ByteArrayOutputStream b=new java.io.ByteArrayOutputStream();byte[] buf=new byte[8192];for(int n;(n=in.read(buf))>0;)b.write(buf,0,n);
            synchronized(bodies){bodies.add(b.toString("ISO-8859-1"));types.add(x.getRequestMethod()+" "+x.getRequestHeaders().getFirst("Content-Type"));}
            if(posting!=null)keptWhile=Report.waiting(posting);x.sendResponseHeaders(answer,-1);x.close();}});
        srv.start();
        String url="http://127.0.0.1:"+srv.getAddress().getPort()+"/formResponse";
        File q=Files.createTempDirectory("send").toFile();
        String body=Report.body(Report.ENTRY,"폰 앱","0.16 (16)","samsung SM-S938N · Android 17 (API 37)","시험: 시작하자마자 꺼짐 010-1234-5678","ABCD-2345",t+log);
        check(body.matches("[A-Za-z0-9%+&=._*-]+"),"percent-encoded ASCII only");
        posting=q;check(Report.send(q,url,body,"ABCD-2345")&&Report.waiting(q)==0,"200: sent, nothing kept");posting=null;
        check(keptWhile==1,"kept while the post is on its way (the app closed then: not lost)");
        check(types.get(0).equals("POST application/x-www-form-urlencoded; charset=UTF-8"),"POST form: "+types.get(0));
        String[] f=bodies.get(0).split("&");
        check(f.length==5,"five fields: "+f.length);
        for(int i=0;i<5;i++)check(f[i].startsWith(Report.ENTRY[i]+"="),"field "+i+" under "+Report.ENTRY[i]);
        check(URLDecoder.decode(f[0].substring(f[0].indexOf('=')+1),"UTF-8").equals("폰 앱"),"Korean as UTF-8");
        check(URLDecoder.decode(f[3].substring(f[3].indexOf('=')+1),"UTF-8").equals("시험: 시작하자마자 꺼짐 <전화번호>"),"the note is masked too");
        String sentLog=URLDecoder.decode(f[4].substring(f[4].indexOf('=')+1),"UTF-8");
        check(sentLog.startsWith("신고 번호: ABCD-2345\n… 앞 "),"the number is the first line of 기록, over the clip: "+sentLog.substring(0,40));
        check(sentLog.length()<=Report.MAX_CHARS&&sentLog.endsWith("line 4999 가나다라마바사\n"),"the record cut to the cell, the end kept: "+sentLog.length());
        check(Report.formReady()&&Report.formUrl().startsWith("https://docs.google.com/forms/d/e/")&&Report.formUrl().endsWith("/formResponse"),"the form's address");
        // refused: kept, tried again, dropped after TRIES
        answer=500;bodies.clear();
        check(!Report.send(q,url,"a=1",null)&&Report.waiting(q)==1,"500: kept");
        for(int i=1;i<Report.TRIES-1;i++){check(Report.flush(q,url)==0&&Report.waiting(q)==1,"try "+i+": still kept");}
        check(Report.flush(q,url)==0&&Report.waiting(q)==0,"dropped after "+Report.TRIES+" tries");
        check(bodies.size()==Report.TRIES,"tried "+bodies.size()+" times");
        // no network (nothing listens): kept; the network back: sent in order, deleted
        srv.stop(0);
        check(!Report.send(q,url,"a=first",null)&&Report.keep(q,"a=second",System.currentTimeMillis()+5)!=null&&Report.waiting(q)==2,"no server: kept");
        HttpServer srv2=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        srv2.createContext("/formResponse",new HttpHandler(){public void handle(HttpExchange x)throws java.io.IOException{
            InputStream in=x.getRequestBody();java.io.ByteArrayOutputStream b=new java.io.ByteArrayOutputStream();byte[] buf=new byte[8192];for(int n;(n=in.read(buf))>0;)b.write(buf,0,n);
            synchronized(bodies){bodies.add(b.toString("ISO-8859-1"));}
            x.sendResponseHeaders(200,-1);x.close();}});
        srv2.start();bodies.clear();
        check(Report.flush(q,"http://127.0.0.1:"+srv2.getAddress().getPort()+"/formResponse")==2&&Report.waiting(q)==0,"sent later, then deleted");
        check(bodies.get(0).equals("a=first")&&bodies.get(1).equals("a=second"),"oldest first: "+bodies);
        // at most 10 wait
        for(int i=0;i<14;i++)Report.keep(q,"a="+i,1000+i);
        check(Report.waiting(q)==10,"ten kept at most: "+Report.waiting(q));
        srv2.stop(0);
        answers();
        System.out.println("ReportTest OK");
    }

    /** 신고 번호 · 답: the number, the list's states, and the look for answers against a stand-in site. */
    private static void answers()throws Exception{
        java.util.Set<String> seen=new java.util.HashSet<String>();
        for(int i=0;i<2000;i++){String n=Report.number();check(Report.isNumber(n)&&n.matches("[2-9A-HJKMNP-Z]{4}-[2-9A-HJKMNP-Z]{4}"),"a number: "+n);seen.add(n);}
        check(seen.size()==2000,"no number twice");
        for(String bad:new String[]{null,"","ABCD2345","abcd-2345","ABCD-234O","ABCD-2341","../../x","ABCD-2345\n","ABCD-2345.txt","ABCD-23456"})check(!Report.isNumber(bad),"not a number: "+bad);

        check(Report.answer("2026-12-25\n고쳤습니다.\n둘째 줄\n\n--- en ---\nFixed.\n")[1].equals("고쳤습니다.\n둘째 줄"),"Korean");
        check(Report.answer("2026-12-25\r\n고쳤습니다.\r\n--- en ---\r\nFixed.")[2].equals("Fixed."),"English, CRLF");
        check(Report.answer("2026-12-25\n답\u202e\u0007\t끝")[1].equals("답끝")&&Report.answer("2026-12-25\n답")[2].isEmpty(),"control and direction marks go; no English");
        for(String bad:new String[]{"","2026-12-25","2026-12-25\n \n","<!doctype html>\n<p>login</p>"})check(Report.answer(bad)==null,"not an answer: "+bad);

        final java.util.Map<String,String> site=new java.util.HashMap<String,String>();final List<String> asked=new ArrayList<String>();final int[] code={200};
        HttpServer s=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        s.createContext("/",new HttpHandler(){public void handle(HttpExchange x)throws java.io.IOException{
            String p=x.getRequestURI().toString();InputStream in=x.getRequestBody();byte[] b=new byte[8192];while(in.read(b)>0);
            if(p.equals("/form")){x.sendResponseHeaders(code[0],-1);x.close();return;}
            synchronized(asked){asked.add(p);}String t=site.get(p);
            if(t==null)x.sendResponseHeaders(404,-1);else{byte[] o=t.getBytes("UTF-8");x.sendResponseHeaders(200,o.length);x.getResponseBody().write(o);}
            x.close();}});
        s.start();
        String root="http://127.0.0.1:"+s.getAddress().getPort(),form=root+"/form",base=root+"/answers/";
        File d=new File(Files.createTempDirectory("answers").toFile(),"report");long now=System.currentTimeMillis();
        String a="AAAA-2222",b="BBBB-3333";
        check(Report.sent(d,now).isEmpty()&&!Report.due(d,now),"nothing sent: nothing to look for");
        check(Report.send(d,form,Report.body(Report.ENTRY,"a","b","c","",a,"x"),a),"sent");
        code[0]=500;String kept=Report.body(Report.ENTRY,"a","b","c","",b,"y");
        check(!Report.send(d,form,kept,b),"not sent");
        List<Report.Sent> l=Report.sent(d,now);
        check(l.size()==2&&l.get(0).no.equals(b)&&l.get(0).state==Report.WAIT&&l.get(1).state==Report.ASKED,"newest first, waiting and sent");
        check(Report.look(d,base,now)==0&&asked.equals(java.util.Arrays.asList("/answers/"+a+".txt")),"404 is quiet, only the sent one is asked for: "+asked);
        code[0]=200;
        check(Report.flush(d,form)==1&&Report.sent(d,now).get(0).state==Report.ASKED&&Report.sent(d,now).get(0).no.equals(b),"sent later under the same number");
        check(Report.due(d,now)&&!Report.due(d,now+Report.ASK_MS-1)&&Report.due(d,now+Report.ASK_MS),"four looks a day at most");
        site.put("/answers/"+a+".txt","2026-12-25\n고쳤습니다.\n\n--- en ---\nFixed.\n");
        check(Report.look(d,base,now)==1&&Report.fresh(d)==1&&Report.sent(d,now).get(1).state==Report.NEW,"an answer came");
        check(Report.look(d,base,now)==0&&Report.fresh(d)==1,"the same one is not new twice");
        String[] w=Report.open(d,a);
        check(w[0].equals("2026-12-25")&&w[1].equals("고쳤습니다.")&&w[2].equals("Fixed.")&&Report.fresh(d)==0&&Report.sent(d,now).get(1).state==Report.READ,"read: the mark goes");
        check(Report.look(d,base,now)==0&&Report.fresh(d)==0&&Report.open(d,a)!=null&&Report.open(d,b)==null,"read stays read, and opens without a network");
        site.put("/answers/"+a+".txt","2026-12-26\n하나 더.\n");
        check(Report.look(d,base,now)==1&&Report.open(d,a)[1].equals("하나 더."),"a changed answer is new again");
        site.put("/answers/"+b+".txt","<!doctype html>login");check(Report.look(d,base,now)==0,"not an answer: left out");
        site.put("/answers/"+b+".txt","2026-12-25\n"+new String(new char[30000]).replace('\0','x'));check(Report.look(d,base,now)==0,"too long: left out");
        asked.clear();long later=now+Report.LOOK_MS+60000;
        check(Report.look(d,base,later)==0&&asked.isEmpty()&&!Report.due(d,later)&&Report.sent(d,later).get(0).state==Report.OVER,"60 days on: not asked for any more");
        code[0]=500;Report.send(d,form,kept.replace(b,"CCCC-4444"),"CCCC-4444");for(int i=1;i<Report.TRIES;i++)Report.flush(d,form);
        check(Report.sent(d,now).get(0).state==Report.LOST,"given up after "+Report.TRIES+" tries");
        code[0]=200;for(int i=0;i<12;i++){String n=Report.number();Report.send(d,form,Report.body(Report.ENTRY,"a","b","c","",n,"x"),n);}
        check(Report.sent(d,now).size()==10&&Report.open(d,a)==null,"ten kept, an old one's answer goes with it");
        s.stop(0);
        check(Report.look(d,base,now)==0,"no network: quiet");
    }
}
