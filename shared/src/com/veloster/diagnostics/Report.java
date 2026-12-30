package com.veloster.diagnostics;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** 문제 알리기 · 기록 보내기, one place for the phone app (seconddisplay) and the phone installer: the crash record kept on the
 *  phone, the masking, the report's shape, the Google Form POST and the kept-for-later queue. Plain Java (host-tested:
 *  tests/ReportTest.java), Java 7 syntax (the phone app runs from Android 4.2).
 *  Folder layout under one directory (files/report): crash-<ms>.txt (records), send-<ms>.n<tries> (form bodies waiting; .r<tries>:
 *  the form refused it; .t<tries>: kept by a build before 2.85, its tries not counted),
 *  numbers (보낸 신고: number, ms, W/S), answer-<number>.new/.txt (its answer, not read yet / read), asked (the last look). */
public final class Report {
    private Report(){}

    // ---- where it goes: the owner's Google Form (anyone with the link answers, no sign-in, no mail address collected;
    //      the answers land in the owner's sheet). Emptied, 보내기 is the share sheet. Another way of sending later: here. ----
    /** The form's id (the long one in https://docs.google.com/forms/d/e/<id>/viewform). */
    public static final String FORM_ID="1FAIpQLSfh_wdzi5BnJwM95fYZ31K7xyMc_dbSt_hJFApyhgoX74KfBQ";
    /** The five fields' entry numbers ("entry.123456"), in this order: 앱, 앱 판, 기기·Android, 설명, 기록. */
    public static final String[] ENTRY={"entry.608256431","entry.982317182","entry.1982121629","entry.480437140","entry.2115638557"};
    public static boolean formReady(){if(FORM_ID.isEmpty())return false;for(String e:ENTRY)if(e.isEmpty())return false;return true;}
    public static String formUrl(){return "https://docs.google.com/forms/d/e/"+FORM_ID+"/formResponse";}

    /** The form answers HTTP 413 to a long record (seen 2026-12-30: 33,504 bytes of UTF-8 refused, 29,764 taken): the record
     *  goes at this many bytes at most, fit() says what gives way. */
    public static final int MAX_BYTES=28000;
    /** All five answers together, the most seen taken; a long note takes its room from the record, itself NOTE_BYTES at most. */
    static final int ALL_BYTES=29500,NOTE_BYTES=8000;
    /** Crash records kept on the phone: the oldest go first past this. */
    public static final long KEEP_BYTES=256*1024;
    /** One crash record's size. */
    public static final int CRASH_CHARS=8000;
    /** Tries that reached the form's server before a kept report is dropped; without a network nothing is counted. */
    public static final int TRIES=5;
    /** A crash this soon after the start is a start crash: the next start opens the report before anything else. */
    public static final long START_MS=15000;

    // ---- masking ----
    /** What could identify a person or a device: MAC addresses, Korean mobile numbers, mail addresses, 15-digit device
     *  numbers (IMEI), 16-hex Android ids. Applied to everything kept and everything sent. */
    public static String mask(String t){
        if(t==null)return "";
        return t.replaceAll("\\b(?:[0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}\\b","<MAC>")
                .replaceAll("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+","<메일>")
                .replaceAll("(?<![\\d.])(?:\\+?82[-. ]?1|01)[016789][-. ]?\\d{3,4}[-. ]?\\d{4}(?![\\d.])","<전화번호>")
                .replaceAll("(?<![\\dA-Fa-f])\\d{15}(?![\\dA-Fa-f])","<기기번호>")
                .replaceAll("(?<![\\dA-Fa-f])(?=[0-9a-f]*[a-f])(?=[0-9a-f]*\\d)[0-9a-f]{16}(?![\\dA-Fa-f])","<기기번호>");
    }

    /** UTF-8 bytes of t (no array made). */
    public static int bytes(String t){int n=0;for(int i=0;i<t.length();i++)n+=size(t.charAt(i));return n;}
    /** One char's share: a surrogate pair is 4 bytes, 2 a half. Compared by hand: Character.isSurrogate came with Android 4.4, the apps run from 4.2. */
    private static int size(char c){return c<0x80?1:c<0x800||c>=0xd800&&c<=0xdfff?2:3;}
    private static final java.util.regex.Pattern CUT=java.util.regex.Pattern.compile("^… 앞 (\\d{1,9})자 생략\n");
    /** The end of the text, max bytes of UTF-8 at most, cut at a line start (never inside a character), with one line saying how
     *  much went; a text cut before says the sum. */
    public static String clip(String t,int max){
        if(bytes(t)<=max)return t;
        int gone=0;java.util.regex.Matcher m=CUT.matcher(t);if(m.find()){gone=Integer.parseInt(m.group(1));t=t.substring(m.end());}
        int from=t.length(),left=max-40;
        while(from>0&&(left-=size(t.charAt(from-1)))>=0)from--;
        if(from>0&&from<t.length()&&Character.isLowSurrogate(t.charAt(from))&&Character.isHighSurrogate(t.charAt(from-1)))from++;
        int nl=from>0&&t.charAt(from-1)=='\n'?-1:t.indexOf('\n',from);
        if(nl>=0&&nl<t.length()-1&&nl-from<1000)from=nl+1;   // a very long line is cut inside, not lost whole
        return "… 앞 "+(gone+from)+"자 생략\n"+t.substring(from);
    }
    /** The start of the text, max bytes at most (the phone's crash records: the newest is first). */
    public static String clipEnd(String t,int max){
        if(bytes(t)<=max)return t;
        int to=0,left=max-40;
        while(to<t.length()&&(left-=size(t.charAt(to)))>=0)to++;
        if(to>0&&Character.isHighSurrogate(t.charAt(to-1)))to--;
        int nl=t.lastIndexOf('\n',to-1);if(nl>=0&&to-nl<1000)to=nl+1;
        return t.substring(0,to)+(to>0&&t.charAt(to-1)!='\n'?"\n":"")+"… 뒤 "+(t.length()-to)+"자 생략\n";
    }
    private static final String CRASHES="\n[최근 오류]\n",CAR="\n[차 오류]\n",LOGS[]={"\n[앱 기록]\n","\n[화면 기록]\n"};
    /** A record (text(), with or without its number line) in max bytes of UTF-8. The number, the device and the state lines stay;
     *  the log's oldest lines go first; each kind of crash record has a third of the room, its newest kept. */
    static String fit(String t,int max){
        if(bytes(t)<=max)return t;
        int log=-1;String title="";for(String l:LOGS){int i=t.indexOf(l);if(i>=0&&(log<0||i<log)){log=i;title=l;}}
        String lines=log<0?"":t.substring(log+title.length()),top=log<0?t:t.substring(0,log);
        int car=top.indexOf(CAR);String cars=car<0?"":top.substring(car+CAR.length());if(car>=0)top=top.substring(0,car);
        int own=top.indexOf(CRASHES);String crashes=own<0?"":top.substring(own+CRASHES.length());if(own>=0)top=top.substring(0,own);
        if(log<0&&car<0&&own<0){int n=t.startsWith("신고 번호: ")?t.indexOf('\n')+1:0;return t.substring(0,n)+clip(t.substring(n),max-bytes(t.substring(0,n)));}   // no sections: the number and the end
        String b=clipEnd(top,max/6)+(own<0?"":CRASHES+clipEnd(crashes,max/3))+(car<0?"":CAR+clip(cars,max/3));
        return log<0?b:b+title+clip(lines,max-bytes(b)-bytes(title));
    }

    /** 신고 뒤 삭제: logcat -v time's lines from the first one stamped after cut ("MM-dd HH:mm:ss.SSS"), "" when none; cut
     *  null: all. The lines a report already took stay out of the next. */
    public static String since(String log,String cut){
        if(cut==null)return log;
        for(int i=0;i<log.length();){int e=log.indexOf('\n',i);if(e<0)e=log.length();
            if(e-i>=18&&Character.isDigit(log.charAt(i))&&log.substring(i,i+18).compareTo(cut)>0)return log.substring(i);
            i=e+1;}
        return "";
    }

    // ---- the report ----
    /** The report both apps send, masked and within MAX_BYTES with its number line: the head lines, then the app's own sections
     *  (title, text), the crash records before the last section (the log, which gives way first: fit). */
    public static String text(String app,String version,String device,String[] state,String crashes,String logTitle,String log){
        return text(app,version,device,state,crashes==null?"":crashes,null,logTitle,log);
    }
    /** The same with the picks of 문제 신고 (ReportUi): crashes null leaves out [최근 오류], car null or empty leaves out
     *  [차 오류] (the car app's records, CarCrash: the newest kept), logTitle null leaves out the log. */
    public static String text(String app,String version,String device,String[] state,String crashes,String car,String logTitle,String log){
        StringBuilder b=new StringBuilder();
        b.append("앱: ").append(app).append('\n').append("앱 버전: ").append(version).append('\n').append("기기: ").append(device).append('\n');
        if(state!=null)for(String s:state)if(s!=null)b.append(s).append('\n');
        if(crashes!=null)b.append(CRASHES).append(crashes.isEmpty()?"없음\n":crashes);
        if(car!=null&&!car.isEmpty())b.append(CAR).append(car);
        if(logTitle!=null)b.append("\n[").append(logTitle).append("]\n").append(log==null?"":log);
        return fit(mask(b.toString()),MAX_BYTES-bytes(numberLine("XXXX-XXXX")));
    }

    /** 기기 · Android: the same line in both apps. */
    public static String device(String maker,String model,String release,int sdk){
        return (maker==null?"":maker+" ")+model+" · Android "+release+" (API "+sdk+")";
    }

    // ---- crash records ----
    /** One record: when, how long the app had lived, the thread, the stack with its messages (masked, bounded). */
    public static String crash(long wall,long livedMs,String version,String thread,Throwable e){
        StringWriter w=new StringWriter();
        try{e.printStackTrace(new PrintWriter(w,true));}catch(RuntimeException x){w.write(String.valueOf(e.getClass()));}
        String s="오류 "+new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",java.util.Locale.US).format(new java.util.Date(wall))
                +" · 버전 "+version+" · 시작 후 "+livedMs/1000+"초 · "+thread+"\n"+mask(w.toString());
        return s.length()>CRASH_CHARS?s.substring(0,CRASH_CHARS)+"\n…\n":s;
    }
    /** Writes the record and trims the folder; never throws (the app is going down). The file name carries the time and
     *  the time lived: crash-<wall ms>-<lived ms>.txt. */
    public static File keepCrash(File dir,long wall,long livedMs,String text){
        try{if(!dir.isDirectory()&&!dir.mkdirs())return null;
            File f=new File(dir,"crash-"+wall+"-"+livedMs+".txt");write(f,text);prune(dir,KEEP_BYTES);return f;}
        catch(Throwable x){return null;}
    }
    private static volatile boolean installed;
    /** Every uncaught exception leaves a record in dir, then goes on to the system's handler (the app still stops). */
    public static synchronized void install(final File dir,final String version){
        if(installed)return;installed=true;
        final long born=System.currentTimeMillis();
        final Thread.UncaughtExceptionHandler prev=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler(){public void uncaughtException(Thread t,Throwable e){
            try{long now=System.currentTimeMillis();keepCrash(dir,now,Math.max(0,now-born),crash(now,Math.max(0,now-born),version,t.getName(),e));}
            catch(Throwable x){/* the record is best effort */}
            finally{if(prev!=null)prev.uncaughtException(t,e);}}});
    }
    private static final Comparator<File> BY_NAME=new Comparator<File>(){public int compare(File a,File b){return a.getName().compareTo(b.getName());}};
    private static File[] named(File dir,final String prefix){
        File[] l=dir.listFiles(new java.io.FilenameFilter(){public boolean accept(File d,String n){return n.startsWith(prefix);}});
        if(l==null)return new File[0];Arrays.sort(l,BY_NAME);return l;
    }
    /** The crash records, oldest first. */
    public static File[] crashes(File dir){return named(dir,"crash-");}
    /** The records this version left (" · 버전 <version> · " in the first line), oldest first: an older build's are not shown
     *  (owner 12-12: a 0.72 crash stayed as 오류 기록 1 for good); they stay in the folder until prune. */
    public static File[] crashes(File dir,String version){
        String mark=" · 버전 "+version+" · ";java.util.List<File> out=new java.util.ArrayList<File>();
        for(File f:crashes(dir))try{String t=read(f);int n=t.indexOf('\n');if((n<0?t:t.substring(0,n)).contains(mark))out.add(f);}catch(IOException e){/* gone */}
        return out.toArray(new File[0]);
    }
    /** All records as one text, newest first. */
    public static String crashText(File dir){return crashText(crashes(dir));}
    /** These records (oldest first) as one text, newest first. */
    public static String crashText(File[] l){
        StringBuilder b=new StringBuilder();
        for(int i=l.length-1;i>=0;i--)try{b.append(read(l[i])).append('\n');}catch(IOException e){/* gone */}
        return b.toString();
    }
    /** The newest record when it is newer than the last one seen (the wall time in its name), else null. */
    public static File unseen(File dir,long seen){File[] l=crashes(dir);if(l.length==0)return null;File f=l[l.length-1];return when(f)>seen?f:null;}
    /** The wall time in a record's name (0: not one). */
    public static long when(File f){return part(f,1);}
    /** That record came within START_MS of the app's start. */
    public static boolean atStart(File f){long l=part(f,2);return l>=0&&l<START_MS;}
    private static long part(File f,int i){String[] p=f.getName().replace(".txt","").split("-");try{return p.length>i?Long.parseLong(p[i]):0;}catch(NumberFormatException e){return 0;}}
    /** Oldest crash records out until the folder's records fit in max bytes (the newest one always stays). */
    public static void prune(File dir,long max){
        File[] l=crashes(dir);long sum=0;for(File f:l)sum+=f.length();
        for(int i=0;i<l.length-1&&sum>max;i++){long n=l[i].length();if(l[i].delete())sum-=n;}
    }

    // ---- the form ----
    /** application/x-www-form-urlencoded: the five fields under the given entry names (ENTRY's order); the report's number
     *  is the first line of 기록, whatever the clip took. */
    public static String body(String[] entry,String app,String version,String device,String note,String no,String log){
        return encode(entry,new String[]{app,version,device,note==null?"":mask(note),numberLine(no)+log});
    }
    /** The body in the form's room: the note NOTE_BYTES at most, the record MAX_BYTES, all five ALL_BYTES. */
    private static String encode(String[] entry,String[] v){
        v[3]=clipEnd(v[3],NOTE_BYTES);int others=0;for(int i=0;i<4;i++)others+=bytes(v[i]);
        v[4]=fit(v[4],Math.min(MAX_BYTES,ALL_BYTES-others));StringBuilder b=new StringBuilder();
        try{for(int i=0;i<v.length;i++){if(i>0)b.append('&');b.append(URLEncoder.encode(entry[i],"UTF-8")).append('=').append(URLEncoder.encode(v[i],"UTF-8"));}}
        catch(java.io.UnsupportedEncodingException e){throw new IllegalStateException(e);}
        return b.toString();
    }
    /** A kept body made to fit: the builds before 2.85 kept up to 45,000 characters, which the form always refuses. One that is
     *  not five fields goes as it is. */
    static String fitBody(String body){
        String[] f=body.split("&",-1);if(f.length!=5)return body;
        String[] k=new String[5],v=new String[5];
        try{for(int i=0;i<5;i++){int e=f[i].indexOf('=');if(e<0)return body;k[i]=URLDecoder.decode(f[i].substring(0,e),"UTF-8");v[i]=URLDecoder.decode(f[i].substring(e+1),"UTF-8");}}
        catch(java.io.UnsupportedEncodingException|IllegalArgumentException e){return body;}
        return encode(k,v);
    }
    /** What a try came to: the form's HTTP code (200: it went), OFF: the server was not reached (no network), NO_ANSWER: the
     *  body went out and no answer came (the form may have it). */
    public static final int OFF=0,NO_ANSWER=-1;
    /** The form will not take it, whenever it is asked: not a busy or broken server (408, 429, 5xx). */
    public static boolean refused(int code){return code>=300&&code<500&&code!=408&&code!=429;}
    /** One POST, the body percent-encoded UTF-8 (body()): the HTTP code, OFF or NO_ANSWER. The outcome goes to the phone's log. */
    static int post(String url,String body){
        HttpURLConnection c=null;boolean out=false;int code;String why="";
        try{c=(HttpURLConnection)new URL(url).openConnection();byte[] b=body.getBytes("UTF-8");
            c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setRequestMethod("POST");c.setDoOutput(true);c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Content-Type","application/x-www-form-urlencoded; charset=UTF-8");c.setFixedLengthStreamingMode(b.length);
            OutputStream o=c.getOutputStream();out=true;try{o.write(b);}finally{o.close();}
            code=c.getResponseCode();if(code<=0)code=NO_ANSWER;}
        catch(IOException|RuntimeException e){code=out?NO_ANSWER:OFF;why=" "+e.getClass().getSimpleName();}
        finally{if(c!=null)c.disconnect();}
        System.out.println("REPORT "+(code==OFF?"no network":code==NO_ANSWER?"no answer":"HTTP "+code)+why+", "+body.length()+" B");
        return code;
    }
    /** One body at a time: a flush() beside a slow send() would post the same report twice. */
    private static final Object POSTING=new Object();
    /** Sends now, or keeps the body for flush(): 200 when it went, else post()'s code. Kept before the try: an app closed while a
     *  slow network holds the post must not lose the report. no: the number in the body, in 보낸 신고 from here on. */
    public static int send(File dir,String url,String body,String no){
        remember(dir,no,System.currentTimeMillis());
        synchronized(POSTING){
            File f=keep(dir,body,System.currentTimeMillis());
            int code=post(url,fitBody(body));
            if(code==200){if(f!=null)f.delete();went(dir,body);}else if(f!=null)tried(dir,f,code);
            return code;
        }
    }
    /** A body that did not go, waiting for a network: send-<ms>.n<tries made>. At most 10 wait (the oldest goes). */
    public static File keep(File dir,String body,long now){
        try{if(!dir.isDirectory()&&!dir.mkdirs())return null;
            File f=new File(dir,"send-"+now+".n0");write(f,body);
            File[] l=named(dir,"send-");for(int i=0;i<l.length-10;i++)l[i].delete();
            return f;}
        catch(IOException e){return null;}
    }
    public static int waiting(File dir){return named(dir,"send-").length;}
    /** How many of the waiting the form refused. */
    public static int refused(File dir){int n=0;for(File f:named(dir,"send-"))if(no(f))n++;return n;}
    private static boolean no(File f){return f.getName().contains(".r");}
    /** A try that did not go: OFF counts nothing (a phone without a network keeps its reports), any other one counts and the
     *  TRIESth drops the body: also NO_ANSWER, as the form may have taken it and would get it again and again. */
    private static void tried(File dir,File f,int code){
        if(code==OFF)return;
        String n=f.getName();int at=n.lastIndexOf('.'),tries=0;
        if(at>0&&!n.startsWith(".t",at))try{tries=Integer.parseInt(n.substring(at+2));}catch(RuntimeException x){/* an odd name: from 0 */}
        if(++tries>=TRIES||!f.renameTo(new File(dir,(at>0?n.substring(0,at):n)+(refused(code)?".r":".n")+tries)))f.delete();
    }
    /** Call with a network up: each kept body is tried once, made to fit first (the file stays as it was until it went); sent
     *  ones are deleted. One the form refuses does not hold up the rest. Returns how many went. */
    public static int flush(File dir,String url){
        int sent=0;
        synchronized(POSTING){for(File f:named(dir,"send-")){
            String body;try{body=read(f);}catch(IOException e){continue;}
            int code=post(url,fitBody(body));
            if(code==200){f.delete();went(dir,body);sent++;continue;}
            tried(dir,f,code);
            if(!refused(code))break;   // the network or the server is not answering: the rest wait for the next call
        }}
        return sent;
    }

    // ---- 신고 번호 · 답 (owner 12-25): the answer to a report is a small public text file named by the report's number, on the
    //      guide's site. The app asks only for its own numbers (nothing else leaves the phone), docs/REPORT_ANSWERS_ko.md. ----
    public static final String ANSWERS="https://sung9155.github.io/i30-pd-dashboard/install/answers/";
    /** The letters of a number: no 0 O, no 1 I L. The same rule in install_page/src/faq.js and scripts/answer.py. */
    static final String LETTERS="23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    /** The reports kept in the list, how long an answer is looked for, and how often (at most four times a day). */
    static final int KEEP_SENT=10;
    public static final long LOOK_MS=60L*86400000,ASK_MS=6L*3600000;
    static final int ANSWER_BYTES=20000;
    /** A new report's number, XXXX-XXXX: random only, nothing of the phone or the time in it. */
    public static String number(){
        java.security.SecureRandom r=new java.security.SecureRandom();StringBuilder b=new StringBuilder();
        for(int i=0;i<8;i++){if(i==4)b.append('-');b.append(LETTERS.charAt(r.nextInt(LETTERS.length())));}
        return b.toString();
    }
    public static boolean isNumber(String s){return s!=null&&s.matches("["+LETTERS+"]{4}-["+LETTERS+"]{4}");}
    public static String numberLine(String no){return "신고 번호: "+no+"\n";}

    /** One report of 보낸 신고. */
    public static final class Sent{
        public final String no;public final long at;public final int state;
        Sent(String no,long at,int state){this.no=no;this.at=at;this.state=state;}
    }
    /** WAIT: goes with a network; LOST: tried TRIES times; ASKED: went, no answer yet; OVER: none in LOOK_MS; NEW: an answer not
     *  read; READ; REFUSED: kept, the form would not take it. */
    public static final int WAIT=0,LOST=1,ASKED=2,OVER=3,NEW=4,READ=5,REFUSED=6;
    /** The sent reports, the newest first. */
    public static synchronized List<Sent> sent(File dir,long now){
        List<Sent> out=new ArrayList<Sent>();StringBuilder wait=new StringBuilder(),no=new StringBuilder();
        for(File f:named(dir,"send-"))try{(no(f)?no:wait).append(read(f)).append('\n');}catch(IOException e){/* gone */}
        for(String[] n:numbers(dir)){long at=Long.parseLong(n[1]);
            out.add(0,new Sent(n[0],at,answerFile(dir,n[0],true).exists()?NEW:answerFile(dir,n[0],false).exists()?READ
                    :n[2].equals("S")?(now-at>LOOK_MS?OVER:ASKED):wait.indexOf(n[0])>=0?WAIT:no.indexOf(n[0])>=0?REFUSED:LOST));}
        return out;
    }
    /** How many answers have not been read. */
    public static int fresh(File dir){int n=0;for(File f:named(dir,"answer-"))if(f.getName().endsWith(".new"))n++;return n;}
    /** The answer kept for a number ({date, Korean, English or ""}), marked read; null when there is none. */
    public static synchronized String[] open(File dir,String no){
        File n=answerFile(dir,no,true),f=answerFile(dir,no,false);
        if(n.exists()){f.delete();n.renameTo(f);}
        try{return f.exists()?answer(read(f)):null;}catch(IOException e){return null;}
    }
    /** It is time to look again: something went in the last LOOK_MS, and the last look was ASK_MS ago. Counts as a look. */
    public static synchronized boolean due(File dir,long now){
        boolean any=false;for(String[] n:numbers(dir))any|=looked(n,now);
        if(!any)return false;
        File f=new File(dir,"asked");long last=0;
        try{last=Long.parseLong(read(f));}catch(IOException|NumberFormatException e){/* never */}
        if(now>=last&&now-last<ASK_MS)return false;
        try{write(f,String.valueOf(now));return true;}catch(IOException e){return false;}
    }
    /** Looks for the answers to the reports of the last LOOK_MS under base (ANSWERS), quietly; off the screen's thread. How
     *  many came or changed. */
    public static int look(File dir,String base,long now){
        int came=0;List<String[]> l;synchronized(Report.class){l=numbers(dir);}
        for(String[] n:l)if(looked(n,now))try{
            String t=fetch(base+n[0]+".txt");if(t==null||answer(t)==null)continue;
            synchronized(Report.class){File r=answerFile(dir,n[0],false),f=answerFile(dir,n[0],true);
                if(f.exists()?read(f).equals(t):r.exists()&&read(r).equals(t))continue;
                write(f,t);came++;}
        }catch(IOException|RuntimeException e){break;}   // no network after all: the rest at the next look
        return came;
    }
    private static boolean looked(String[] n,long now){return n[2].equals("S")&&now-Long.parseLong(n[1])<=LOOK_MS;}
    /** An answer file: the date, the Korean text, then after a line "--- en ---" the English one (may be missing). Shown as
     *  plain text only. null: not one (a login page of a public Wi-Fi ..). */
    public static String[] answer(String t){
        t=t.replace("\r\n","\n").replaceAll("[\\p{Cc}\\p{Cf}&&[^\\n]]","");
        int n=t.indexOf('\n');if(n!=10||!t.substring(0,n).matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))return null;
        String[] w=t.substring(n+1).split("\n--- en ---\n",2);
        return w[0].trim().isEmpty()?null:new String[]{t.substring(0,n),w[0].trim(),w.length>1?w[1].trim():""};
    }
    /** null: not there (404) or longer than an answer is; anything else but 200 is an IOException. */
    private static String fetch(String url)throws IOException{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        try{c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setInstanceFollowRedirects(false);c.setUseCaches(false);
            int code=c.getResponseCode();if(code==404)return null;if(code!=200)throw new IOException("HTTP "+code);
            InputStream in=c.getInputStream();
            try{ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[4096];
                for(int n;(n=in.read(buf))>0;){b.write(buf,0,n);if(b.size()>ANSWER_BYTES)return null;}
                return b.toString("UTF-8");}
            finally{in.close();}}
        finally{c.disconnect();}
    }
    private static File answerFile(File dir,String no,boolean fresh){return new File(dir,"answer-"+no+(fresh?".new":".txt"));}
    /** The lines of `numbers`, the oldest first: {number, ms, W or S}. */
    private static List<String[]> numbers(File dir){
        List<String[]> out=new ArrayList<String[]>();
        try{for(String l:read(new File(dir,"numbers")).split("\n")){String[] p=l.split(" ");
            if(p.length==3&&isNumber(p[0])&&p[1].matches("[0-9]{1,18}"))out.add(p);}}
        catch(IOException e){/* none yet */}
        return out;
    }
    private static void numbers(File dir,List<String[]> l){
        while(l.size()>KEEP_SENT){String no=l.remove(0)[0];answerFile(dir,no,true).delete();answerFile(dir,no,false).delete();}
        StringBuilder b=new StringBuilder();for(String[] p:l)b.append(p[0]).append(' ').append(p[1]).append(' ').append(p[2]).append('\n');
        try{if(dir.isDirectory()||dir.mkdirs())write(new File(dir,"numbers"),b.toString());}catch(IOException e){/* the report still goes */}
    }
    private static synchronized void remember(File dir,String no,long now){
        if(!isNumber(no))return;
        List<String[]> l=numbers(dir);l.add(new String[]{no,String.valueOf(now),"W"});numbers(dir,l);
    }
    /** The form took this body: its number is a sent one. */
    private static synchronized void went(File dir,String body){
        List<String[]> l=numbers(dir);boolean any=false;
        for(String[] p:l)if(p[2].equals("W")&&body.contains(p[0])){p[2]="S";any=true;}
        if(any)numbers(dir,l);
    }

    // ---- files ----
    public static void write(File f,String s)throws IOException{FileOutputStream o=new FileOutputStream(f);try{o.write(s.getBytes("UTF-8"));}finally{o.close();}}
    public static String read(File f)throws IOException{
        InputStream in=new FileInputStream(f);
        try{ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];for(int n;(n=in.read(buf))>0;)b.write(buf,0,n);return b.toString("UTF-8");}
        finally{in.close();}
    }
}
