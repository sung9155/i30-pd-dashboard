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
 *  stand-in server: its shape (five fields, UTF-8), kept when it does not go, sent later, dropped after TRIES;
 *  a long record cut to what the form takes, one kept by an older build too. */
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
        String c=Report.clip(log.toString(),28000);
        check(utf8(c)<=28000&&utf8(c)>27800,"about 28,000 bytes: "+utf8(c));
        check(c.endsWith("line 4999 가나다라마바사\n"),"the end kept");
        check(c.startsWith("… 앞 ")&&c.split("\n")[1].startsWith("line "),"cut at a line start: "+c.substring(0,60));
        check(Report.clip("short",28000).equals("short"),"short text untouched");

        check(Report.clip(c,20000).startsWith("… 앞 "+(log.length()-Report.clip(c,20000).substring(Report.clip(c,20000).indexOf('\n')+1).length())+"자 생략\n"),"cut twice: one mark, the sum");
        for(String one:new String[]{"x","가","\ud83d\ude97","é"})for(int max=100;max<112;max++){   // one long line: never inside a character
            String l=new String(new char[400]).replace("\0",one),x=Report.clip(l,max),y=Report.clipEnd(l,max);
            check(utf8(x)<=max&&utf8(y)<=max&&x.endsWith(one)&&y.startsWith(one)&&whole(x)&&whole(y),"cut in "+max+" bytes: "+x+" / "+y);}
        check(Report.bytes("aé가\ud83d\ude97")==10,"UTF-8 bytes");
        for(int i=0;i<0x10000;i++){char one=(char)i;check(Report.bytes(""+one)==(one<0x80?1:one<0x800||Character.isSurrogate(one)?2:3),"bytes of char "+i);}
        // Character.isSurrogate is not in Android 4.2 and 4.3 (NoSuchMethodError while the report is made): in no app's source
        for(String root:new String[]{"shared/src","apps","i30pd_port/installer/android"})try(java.util.stream.Stream<java.nio.file.Path> all=Files.walk(java.nio.file.Paths.get(root))){
            for(Object f:all.filter(p->p.toString().endsWith(".java")).toArray())
                for(String l:new String(Files.readAllBytes((java.nio.file.Path)f),"UTF-8").split("\n"))check(!l.contains("isSurrogate("),f+": "+l.trim());}

        // ---- the report: head, the crash records, the log giving way first ----
        String crashes="오류 2026-12-09 11:00:00 · 버전 0.16 (16) · 시작 후 0초 · bt-link\njava.lang.SecurityException: Need BLUETOOTH_CONNECT for 5C:AB:12:34:56:78\n\tat x.Y.z(Y.java:1)\n";
        String t=Report.text("폰 앱","0.16 (16)",Report.device("samsung","SM-S938N","17",37),new String[]{"차 연결: 페어링됨 · 블루투스",null,"차 앱 버전: 모름"},crashes,"앱 기록",log.toString());
        check(utf8(t)<=Report.MAX_BYTES&&utf8(t)>Report.MAX_BYTES-300,"report in the form's room: "+utf8(t));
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
        posting=q;check(Report.send(q,url,body,"ABCD-2345")==200&&Report.waiting(q)==0,"200: sent, nothing kept");posting=null;
        check(keptWhile==1,"kept while the post is on its way (the app closed then: not lost)");
        check(types.get(0).equals("POST application/x-www-form-urlencoded; charset=UTF-8"),"POST form: "+types.get(0));
        String[] f=bodies.get(0).split("&");
        check(f.length==5,"five fields: "+f.length);
        for(int i=0;i<5;i++)check(f[i].startsWith(Report.ENTRY[i]+"="),"field "+i+" under "+Report.ENTRY[i]);
        check(URLDecoder.decode(f[0].substring(f[0].indexOf('=')+1),"UTF-8").equals("폰 앱"),"Korean as UTF-8");
        check(URLDecoder.decode(f[3].substring(f[3].indexOf('=')+1),"UTF-8").equals("시험: 시작하자마자 꺼짐 <전화번호>"),"the note is masked too");
        String sentLog=URLDecoder.decode(f[4].substring(f[4].indexOf('=')+1),"UTF-8");
        check(sentLog.startsWith("신고 번호: ABCD-2345\n앱: 폰 앱\n"),"the number is the first line of 기록, the head stays: "+sentLog.substring(0,40));
        check(utf8(sentLog)<=Report.MAX_BYTES&&sentLog.endsWith("line 4999 가나다라마바사\n"),"the record cut to the form's room, the end kept: "+sentLog.length());
        check(Report.formReady()&&Report.formUrl().startsWith("https://docs.google.com/forms/d/e/")&&Report.formUrl().endsWith("/formResponse"),"the form's address");
        // not taken: kept, tried again, dropped after TRIES
        answer=500;bodies.clear();
        check(Report.send(q,url,"a=1",null)==500&&Report.waiting(q)==1&&Report.refused(q)==0,"500: kept");
        for(int i=1;i<Report.TRIES-1;i++){check(Report.flush(q,url)==0&&Report.waiting(q)==1,"try "+i+": still kept");}
        check(Report.flush(q,url)==0&&Report.waiting(q)==0,"dropped after "+Report.TRIES+" tries");
        check(bodies.size()==Report.TRIES,"tried "+bodies.size()+" times");
        // no network (nothing listens): kept; the network back: sent in order, deleted
        srv.stop(0);
        check(Report.send(q,url,"a=first",null)==Report.OFF&&Report.keep(q,"a=second",System.currentTimeMillis()+5)!=null&&Report.waiting(q)==2,"no server: kept");
        for(int i=0;i<3*Report.TRIES;i++)check(Report.flush(q,url)==0&&Report.waiting(q)==2,"no network: never counted, never dropped");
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
        big();
        answers();
        System.out.println("ReportTest OK");
    }

    private static int utf8(String s){return s.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;}
    /** No half of a surrogate pair. */
    private static boolean whole(String s){return new String(s.getBytes(java.nio.charset.StandardCharsets.UTF_8),java.nio.charset.StandardCharsets.UTF_8).equals(s);}
    private static String[] fields(String body)throws Exception{String[] f=body.split("&");for(int i=0;i<f.length;i++)f[i]=URLDecoder.decode(f[i].substring(f[i].indexOf('=')+1),"UTF-8");return f;}
    /** The body a build before 2.85 kept: 45,000 characters of record, nothing cut for the form. */
    private static String old(String no,String log)throws Exception{
        String[] v={"i30 보조화면","2.82 (282)","xiaomi Test · Android 13 (API 33)","시험 설명",Report.numberLine(no)+"앱: i30 보조화면\n기기: Test\n차종: pd_kr\n\n[최근 오류]\n오류 newest\n\n[차 오류]\ncar record\n\n[앱 기록]\n… 앞 1000자 생략\n"+log};
        StringBuilder b=new StringBuilder();for(int i=0;i<5;i++)b.append(i>0?"&":"").append(Report.ENTRY[i]).append('=').append(java.net.URLEncoder.encode(v[i],"UTF-8"));
        return b.toString();
    }
    /** A form that takes 28,000 bytes of record and answers 413 to more (the real one's edge is between 29,764 and 33,504). */
    private static void big()throws Exception{
        final List<String[]> took=new ArrayList<String[]>();final int[] mode={0},asked={0};
        HttpServer s=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        s.createContext("/form",new HttpHandler(){public void handle(HttpExchange x)throws java.io.IOException{
            InputStream in=x.getRequestBody();java.io.ByteArrayOutputStream b=new java.io.ByteArrayOutputStream();byte[] buf=new byte[8192];for(int n;(n=in.read(buf))>0;)b.write(buf,0,n);
            asked[0]++;if(mode[0]==1){x.close();return;}   // the body read, no answer
            int code=200;try{String[] f=fields(b.toString("US-ASCII"));int all=0;for(String v:f)all+=utf8(v);
                if(utf8(f[4])>28000||all>29500||f[3].contains("refuse"))code=413;else took.add(f);}catch(Exception e){code=400;}
            x.sendResponseHeaders(code,-1);x.close();}});
        s.start();String form="http://127.0.0.1:"+s.getAddress().getPort()+"/form";
        long now=System.currentTimeMillis();
        String[] lines={"12-30 10:00:00.000 I/Test(  1): plain english line\n","12-30 10:00:00.000 I/시험(  1): 카플레이 연결 상태가 바뀜 가나다라마바사\n","12-30 10:00:00.000 I/Test(  1): \ud83d\ude97\ud83d\udd27 \ud83d\ude80\ud83c\udfb5\n"};
        for(String l:lines){
            StringBuilder log=new StringBuilder();while(log.length()<60000)log.append(l);log.append("the last line\n");
            File d=Files.createTempDirectory("big").toFile();String no=Report.number(),crash=new String(new char[200]).replace("\0","오류 줄\n");
            // new: the crash records and the note stay, the log gives way
            String text=Report.text("i30 보조화면","2.85","dev",new String[]{"차종: pd_kr"},crash,"car record\n","앱 기록",log.toString());
            check(Report.send(d,form,Report.body(Report.ENTRY,"i30 보조화면","2.85","dev","설명 줄",no,text),no)==200&&Report.waiting(d)==0,"a long record goes");
            String[] f=took.get(took.size()-1);
            check(f[3].equals("설명 줄")&&f[4].equals(Report.numberLine(no)+text)&&whole(f[4]),"what was shown is what goes");
            check(f[4].contains("차종: pd_kr\n\n[최근 오류]\n"+crash+"\n[차 오류]\ncar record\n\n[앱 기록]\n… 앞 ")&&f[4].endsWith("the last line\n")&&utf8(f[4])>27800,"only the log is cut: "+f[4].substring(0,200));
            // a very long note: cut itself, the record gives it room
            check(Report.send(d,form,Report.body(Report.ENTRY,"a","v","d",new String(new char[9000]).replace('\0','가'),no,text),no)==200,"a long note goes");
            // kept by an older build with its tries nearly gone, a short one behind it: both go, the long one cut
            String a=Report.number(),b=Report.number(),long45=old(a,log.substring(log.length()-44000));
            Report.write(new File(d,"numbers"),a+" "+now+" W\n"+b+" "+now+" W\n");
            Report.write(new File(d,"send-1000.t4"),long45);Report.write(new File(d,"send-2000.t1"),Report.body(Report.ENTRY,"a","v","d","",b,"short\n"));
            check(utf8(fields(long45)[4])>40000&&Report.flush(d,form)==2&&Report.waiting(d)==0,"both went");
            f=took.get(took.size()-2);
            check(f[0].equals("i30 보조화면")&&f[1].equals("2.82 (282)")&&f[3].equals("시험 설명")&&f[4].startsWith("신고 번호: "+a+"\n앱: i30 보조화면\n기기: Test\n차종: pd_kr\n\n[최근 오류]\n오류 newest\n\n[차 오류]\ncar record\n\n[앱 기록]\n… 앞 ")&&f[4].endsWith("the last line\n")&&whole(f[4]),"the kept one's head stays: "+f[4].substring(0,160));
            check(f[4].indexOf("자 생략")==f[4].lastIndexOf("자 생략"),"one mark");
            check(Report.sent(d,now).get(0).state==Report.ASKED&&Report.sent(d,now).get(1).state==Report.ASKED,"both are sent ones");
        }
        // crash records past the room: the newest of each stay, the log still has its share
        StringBuilder own=new StringBuilder(),car=new StringBuilder();for(int i=0;i<20;i++){own.append("own ").append(i).append(new String(new char[900]).replace('\0','가')).append('\n');car.append("car ").append(i).append(new String(new char[900]).replace('\0','가')).append('\n');}
        String t=Report.text("a","v","d",null,own.toString(),car.toString(),"앱 기록",new String(new char[9000]).replace("\0","log line\n"));
        check(utf8(t)<=Report.MAX_BYTES&&t.contains("[최근 오류]\nown 0")&&t.contains("자 생략\n\n[차 오류]\n… 앞 ")&&t.contains("car 19")&&!t.contains("car 0")&&t.contains("[앱 기록]\n… 앞 ")&&t.length()-t.indexOf("[앱 기록]")>4000,"the newest records: "+utf8(t));
        t=fields(Report.body(Report.ENTRY,"a","v","d","","ABCD-2345",new String(new char[9000]).replace("\0","no section\n")))[4];
        check(t.startsWith("신고 번호: ABCD-2345\n… 앞 ")&&t.endsWith("no section\n")&&utf8(t)<=28000&&utf8(t)>27800,"a record without sections: "+utf8(t));
        // refused though it fits: marked so, does not hold up the next, tried TRIES times
        File d=Files.createTempDirectory("ref").toFile();String no=Report.number(),b=Report.number(),bad=Report.body(Report.ENTRY,"a","v","d","refuse",no,"x");
        int code=Report.send(d,form,bad,no);
        check(code==413&&Report.refused(code)&&Report.waiting(d)==1&&Report.refused(d)==1&&Report.sent(d,now).get(0).state==Report.REFUSED,"413: refused, kept");
        check(new String(Files.readAllBytes(d.listFiles(new java.io.FilenameFilter(){public boolean accept(File x,String n){return n.startsWith("send-");}})[0].toPath())).equals(bad),"the kept body is as it was");
        Report.write(new File(d,"send-9999999999999.t4"),Report.body(Report.ENTRY,"a","v","d","",b,"short\n"));
        check(Report.flush(d,form)==1&&Report.waiting(d)==1&&took.get(took.size()-1)[4].contains(b),"the one behind it went");
        for(int i=2;i<Report.TRIES;i++)Report.flush(d,form);
        check(Report.waiting(d)==0&&Report.sent(d,now).get(0).state==Report.LOST,"given up after "+Report.TRIES);
        // an older build's file refused once more: its own tries do not count
        Report.write(new File(d,"send-5.t4"),bad);Report.flush(d,form);check(Report.waiting(d)==1&&new File(d,"send-5.r1").exists(),"counted from here on");new File(d,"send-5.r1").delete();
        // no answer to a body that went out: counted (the form may have it), the rest wait
        mode[0]=1;asked[0]=0;Report.write(new File(d,"send-6.n0"),bad);Report.write(new File(d,"send-7.n0"),bad);
        Report.flush(d,form);check(asked[0]>=1&&new File(d,"send-6.n1").exists()&&new File(d,"send-7.n0").exists(),"no answer: one counted, the next not tried");
        for(int c:new int[]{200,408,429,500,503,Report.OFF,Report.NO_ANSWER})check(!Report.refused(c),"not refused: "+c);
        for(int c:new int[]{302,400,403,404,413})check(Report.refused(c),"refused: "+c);
        s.stop(0);
        for(int i=0;i<12;i++)Report.flush(d,form);check(new File(d,"send-6.n1").exists()&&new File(d,"send-7.n0").exists(),"no network: as they were");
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
        check(Report.send(d,form,Report.body(Report.ENTRY,"a","b","c","",a,"x"),a)==200,"sent");
        code[0]=500;String kept=Report.body(Report.ENTRY,"a","b","c","",b,"y");
        check(Report.send(d,form,kept,b)==500,"not sent");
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
