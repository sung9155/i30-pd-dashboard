package com.veloster.vehicle;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 폰으로 차 앱 업데이트 (owner 12-09): the head unit's half of the transfer over the outlet's line link (CarBtOut ↔ the phone).
 *  Plain Java, host-tested (BtUpdateTest); the checks and the install itself are the car's (BtInstall, Check).
 *
 *  The phone sends the USB update bundle's signed manifest.txt / manifest.sig (docs/USB_UPDATE.md: the update key, not the
 *  public platform key, is what makes a file ours) and then the dashboard APK in numbered parts, one command line each:
 *  <pre>
 *  {"cmd":"up","a":"begin","sha":"&lt;apk sha256&gt;","size":N,"man":"&lt;b64&gt;","sig":"&lt;b64&gt;"}  → {"up":"recv","have":X}: resume from X
 *    (no man / sig: an APK picked from the phone's files; the car then checks package, certificate and version alone)
 *  {"cmd":"up","a":"part","o":OFFSET,"n":LEN,"d":"&lt;b64&gt;"}  → {"up":"recv","have":X} (X ≠ OFFSET+LEN: the phone goes back to X)
 *  {"cmd":"up","a":"end","sha":"&lt;apk sha256&gt;"}  → {"up":"check"}, later {"up":"park"} or {"up":"fail","why":..} (CarOutlet.replies)
 *  {"cmd":"up","a":"ask"} → the state; {"cmd":"up","a":"cancel"} → gone, {"up":"idle"}
 *  {"cmd":"up","a":"probe","o":..,"n":..,"t":TOTAL,"d":..} → {"up":"probe","have":X}: the speed test, nothing kept
 *  {"cmd":"up","a":"echo","o":..,"n":..} → {"up":"echo","o":..,"d":..}: the speed test back to the phone
 *  </pre>
 *  바뀐 부분만 (owner 12-17, rsync's way): a car that says "delta":1 in its state (ask's answer) also takes
 *  <pre>
 *  {"cmd":"up","a":"sums","i":I} → {"up":"sums","bs":BS,"base":"&lt;installed APK sha256&gt;","t":BLOCKS,"i":I,"d":"&lt;b64&gt;"}: the
 *    installed APK's blocks I.. (SUMS_LINE of them), 12 bytes each (weak rolling sum, MD5's first 8); can't read it: {"up":"sums","err":..}
 *  {"cmd":"up","a":"copy","o":OFFSET,"n":LEN,"s":FROM,"b":"&lt;base sha256&gt;"} → as part: the installed APK's bytes FROM..FROM+LEN
 *  </pre>
 *  바이너리 조각 (owner 12-20): a car that says "bin":1 also takes a part as raw bytes, no base64 (a third fewer bytes on the
 *  air, nothing to decode on the head unit):
 *  <pre>
 *  {"cmd":"up","a":"bin","o":OFFSET,"n":LEN[,"k":0]}\n and then LEN raw bytes → as part; "k":0: no answer when it went on
 *    (the phone's group of parts ends with one that is answered: one answer a group)
 *  </pre>
 *  The line must start exactly so (BIN_HEAD) and LEN be at most MAX_BIN, else the link is closed (CarOutlet's reader cannot
 *  tell where the next line starts). A phone or a car without it: base64 parts, as before.
 *  The new APK is rebuilt byte for byte into the same apk.part (a resume does not care which way a byte came) and goes
 *  through the same end: sha256, the signatures, the install. Another base than the phone matched against: BASE_BAD, the
 *  phone sends it whole. A phone or a car without it: whole, as before.
 *  Not upstream 627f2410's way (unchanged zip entries by name/CRC/size, 12-21 measured on released APKs): it sends only 0.2~1 %
 *  less (v1.34.5 → 1.35.0: 2,478,468 B against these blocks' 2,492,024 B; both together 2,476,966), the rest is classes.dex
 *  (deflated, neither way finds it) and pictures that changed. ponytail: kept the blocks, no second protocol for ~15 KB.
 *  내 앱 (owner 12-30): the bundle's manifest names My Apps' APK too, and it comes the same way: begin's sha says which of the two
 *  (begin; Check.first verifies that manifest), the base of a delta is then the installed My Apps. A car that takes it says "hub" (its versionName, "" when it
 *  is not installed), "hubcode", "hubapk", "hubbuilt" in its state, and "pkg":"hub" when what the state is about is My Apps. A car
 *  without it refuses such a begin (서명 정보와 다른 파일); a phone without it reads past these fields.
 *  States: idle, recv (have), check (sha256 and signatures), park (checked, waits for 정차), ask (the car's screen asks),
 *  install, done (name), fail (why). The state (with this app's name, versionCode, APK sha256 and commit time: app, code,
 *  apk, built; its newest 업데이트 내역: news) goes to every client when it
 *  connects (CarOutlet.stream), so a result made before a restart (the install ends this process) reaches the phone. */
public final class BtUpdate {
    private BtUpdate(){}
    /** The car's checks (BtInstall). first: the signed manifest names this sha and size as a dashboard (hub: My Apps) newer than the one
     *  installed (BuildOrder, by the names) and signed as it is (before any part comes); full: the received APK as well (its
     *  sha256, signer, package, version, and newer by its commit time). Each throws with the reason the phone shows. free: bytes free where the parts go. */
    /** Run first on the checking thread: puts it below the screen (BtInstall; this file has no Android). */
    static volatile Runnable low;
    public interface Check{void first(File dir,String sha,long size)throws Exception;String full(File dir)throws Exception;long free(File dir);}
    public static final String MAN="manifest.txt",SIG="manifest.sig",PART="apk.part",META="meta.txt",RESULT="result.txt";
    /** A part is at most this (raw bytes): its line, base64, stays under CarOutlet.readLine's 16 KB. */
    public static final int MAX_PART=8192;
    /** 바뀐 부분만: block size (12-17 v1.34.2 → test APK: 2.43 MB to send at 0.5~8 KB blocks alike, 4 KB = 22 KB of sums), blocks per
     *  sums line (6 KB, 8 KB of base64), the reason a copy is refused when the installed APK is not the one matched against. */
    public static final int BS=4096,SUMS_LINE=512;public static final String BASE_BAD="기준 파일 다름";
    /** This app's own APK (BtInstall: sourceDir; null: not known, no delta). */
    public static volatile File appFile;
    /** My Apps as installed (BtInstall): versionName ("": not installed, null: not read yet), versionCode, APK sha256, commit time, its APK. */
    public static volatile String hubName,hubSha;public static volatile int hubCode;public static volatile long hubBuilt;public static volatile File hubFile;
    /** What the state is about: My Apps, not the dashboard. */
    static boolean hub;public static synchronized boolean hub(){return hub;}
    private static File base(){return hub?hubFile:appFile;}private static String baseSha(){return hub?hubSha:appSha;}
    private static byte[] sums;private static String sumsOf;private static long gotData,gotCopy,gotFrom;   // this connection's: a resume starts them again (12-18: the log said the whole job's)
    static File dir;static Check check;
    static String state="idle",why="",name="";static long size,have;static String sha;
    /** This app as installed (BtInstall): versionName, versionCode, APK sha256 (null until hashed), its commit time
     *  (BuildOrder.built: 0 for a build before 12-09 or until read). */
    public static volatile String appName="",appSha;public static volatile int appCode;public static volatile long appBuilt;
    /** This app's newest 업데이트 내역 (the top [car ..] of its own changes.txt, null: none or not read yet): the phone lists a
     *  kept build's 업데이트 내역 above it (owner 12-10). */
    public static volatile String appNews;
    /** 이전 버전으로 (I1): the build installed before this one, kept by BtInstall (null: none); back: the parked install is that one. */
    public static volatile String prevName;static boolean back;
    private static long probeHave,probeT0,partT0,echoT0;

    /** The car side starts it once a process: where the parts go, the checks, and a result left by the last process. */
    public static synchronized void init(File d,Check c){
        dir=d;check=c;d.mkdirs();
        String[] r=read(new File(d,RESULT));
        if(r!=null&&r.length>=2){state=r[0];if(state.equals("done"))name=r[1];else why=r[1];hub=r.length>2&&r[2].equals("hub");return;}
        String[] m=read(new File(d,META));File p=new File(d,PART);
        if(m!=null&&m.length>=2&&p.isFile()){sha=m[0];hub=m.length>2&&m[2].equals("hub");try{size=Long.parseLong(m[1]);}catch(NumberFormatException e){size=0;}have=p.length();state="recv";}
        else if(new File(d,MAN).isFile())clear();   // a check or an install cut short: the phone sends it again
    }
    /** The line every client gets when it connects, and the answer to ask. */
    public static synchronized String status(){
        StringBuilder b=new StringBuilder("{\"up\":\"").append(state).append('"');
        if(state.equals("recv"))b.append(",\"have\":").append(have).append(",\"size\":").append(size).append(",\"sha\":\"").append(sha).append('"');
        if(state.equals("fail"))b.append(",\"why\":").append(q(why));
        if(state.equals("done")||state.equals("park")||state.equals("ask")||state.equals("install"))b.append(",\"name\":").append(q(name));
        b.append(",\"app\":").append(q(appName)).append(",\"code\":").append(appCode);
        if(appSha!=null)b.append(",\"apk\":\"").append(appSha).append('"');
        if(appBuilt>0)b.append(",\"built\":").append(appBuilt);
        if(appNews!=null)b.append(",\"news\":").append(q(appNews));
        if(prevName!=null)b.append(",\"prev\":").append(q(prevName));
        if(back)b.append(",\"back\":1");
        if(hub&&!state.equals("idle"))b.append(",\"pkg\":\"hub\"");
        if(hubName!=null){b.append(",\"hub\":").append(q(hubName)).append(",\"hubcode\":").append(hubCode);
            if(hubSha!=null)b.append(",\"hubapk\":\"").append(hubSha).append('"');
            if(hubBuilt>0)b.append(",\"hubbuilt\":").append(hubBuilt);}
        return b.append(",\"delta\":1,\"bin\":1}").toString();   // 바뀐 부분만: this car takes sums / copy; 바이너리 조각: bin
    }
    private static String q(String s){StringBuilder b=new StringBuilder("\"");for(char c:(s==null?"":s).toCharArray()){if(c=='"'||c=='\\')b.append('\\');if(c>=0x20)b.append(c);}return b.append('"').toString();}

    private static final Pattern A=Pattern.compile("\"a\"\\s*:\\s*\"(\\w+)\"");
    static String str(String l,String k){Matcher m=Pattern.compile("\""+k+"\"\\s*:\\s*\"([^\"]*)\"").matcher(l);return m.find()?m.group(1):null;}
    static long num(String l,String k){Matcher m=Pattern.compile("\""+k+"\"\\s*:\\s*(-?\\d{1,12})").matcher(l);return m.find()?Long.parseLong(m.group(1)):-1;}

    /** One {"cmd":"up",..} line (CarOutlet.command, the client's reader thread) and its answer. sums while this app's APK is
     *  still being hashed (selfBusy: BtInstall, just after a start) waits for it, at most SELF_WAIT, outside the lock (status(),
     *  the outlet's writer, never waits): 12-19 실차 the phone's 미리 보내기 came 0.5 s after a restart, got "기준 파일 없음"
     *  and sent the whole 8.9 MB. */
    public static String command(String l){
        if(l.contains("\"a\":\"sums\""))for(long until=System.currentTimeMillis()+SELF_WAIT;selfBusy&&System.currentTimeMillis()<until;)
            try{Thread.sleep(50);}catch(InterruptedException e){Thread.currentThread().interrupt();break;}
        return command1(l);}
    public static volatile boolean selfBusy;static final long SELF_WAIT=20000;
    private static synchronized String command1(String l){
        Matcher m=A.matcher(l);if(!m.find())return null;String a=m.group(1);
        if(dir==null)return "{\"up\":\"fail\",\"why\":\"차에서 받을 수 없음\"}";
        try{
            if(a.equals("ask"))return status();
            if(a.equals("cancel")){if(!busy())clear();return status();}
            if(a.equals("prev")){if(busy()||prevName==null)return status();if(!(back&&state.equals("park")))job++;clear();state="park";name=prevName;back=true;log("prev asked "+prevName);return status();}   // 이전 버전으로: asks at the next stop (BtInstall.tick)
            if(a.equals("probe"))return probe(l);
            if(a.equals("note")){String t=str(l,"s");if(t!=null)log("phone: "+(t.length()>300?t.substring(0,300):t));return null;}   // the phone's own numbers (speed, line gaps) into this log
            if(a.equals("echo")){long o=num(l,"o"),n=Math.min(num(l,"n"),MAX_PART),t=num(l,"t");if(o<0||n<=0)return null;
                long now=System.currentTimeMillis();if(o==0)echoT0=now;
                if(t>0&&o+n>=t){long ms=Math.max(1,now-echoT0);log("probe down "+t/1024+" KB asked in "+ms+" ms (sent: the phone times it)");}
                byte[] d=new byte[(int)n];for(int i=0;i<d.length;i++)d[i]=(byte)(o+i);return "{\"up\":\"echo\",\"o\":"+o+",\"d\":\""+b64(d,0,d.length)+"\"}";}
            if(a.equals("begin"))return begin(l);
            if(a.equals("part"))return part(l);
            if(a.equals("copy"))return copy(l);
            if(a.equals("sums"))return sums(l);
            if(a.equals("end"))return end(l);
        }catch(Exception e){fail(e.getMessage()==null?e.toString():e.getMessage());return status();}
        return null;
    }
    static boolean busy(){return state.equals("check")||state.equals("install");}

    private static String begin(String l)throws Exception{
        String s=str(l,"sha");long n=num(l,"size");
        if(s==null||!s.matches("[0-9a-f]{64}")||n<=0||n>64L*1024*1024)throw new IOException("잘못된 요청");
        if(busy()||s.equals(sha)&&(state.equals("park")||state.equals("ask")))return status();   // the same file again: where it stands
        if(s.equals(sha)&&state.equals("recv")&&n==size){log("resume at "+have+" of "+size);partT0=System.currentTimeMillis();gotFrom=have;gotData=gotCopy=0;return recv();}
        clear();
        String m=str(l,"man"),g=str(l,"sig");
        byte[] man=unb64(m),sig=unb64(g);   // the release bundle's signed manifest, always (owner 12-09: no APK without it)
        if(man==null||sig==null||man.length==0||sig.length==0)throw new IOException("서명 정보 없음 · 업데이트 zip 파일만 가능");
        if(man.length>2048||sig.length>512)throw new IOException("잘못된 요청");
        write(new File(dir,MAN),man);write(new File(dir,SIG),sig);
        if(check.free(dir)<2*n+(8L<<20))throw new IOException("저장 공간 부족");   // the parts, then the installer's own copy
        hub=Pattern.compile("\napp=com\\.veloster\\.carplayhub,[0-9]+,[0-9]+,"+s+",").matcher(new String(man,"US-ASCII")).find();   // which of the two; the manifest's signature is first's
        check.first(dir,s,n);
        write(new File(dir,META),(s+"\n"+n+"\n"+(hub?"hub\n":"")).getBytes("US-ASCII"));new File(dir,PART).delete();
        sha=s;size=n;have=0;state="recv";partT0=System.currentTimeMillis();gotData=gotCopy=gotFrom=0;log("begin "+n+" B"+(hub?" (hub)":""));
        return recv();
    }
    private static String recv(){return "{\"up\":\"recv\",\"have\":"+have+",\"size\":"+size+"}";}
    private static String part(String l)throws Exception{
        if(!state.equals("recv"))return status();
        long o=num(l,"o"),n=num(l,"n");
        if(o!=have)return recv();   // a part again or one after a lost one: the phone goes on from have
        byte[] d=unb64(str(l,"d"));
        if(d==null||d.length!=n||n<=0||n>MAX_PART)throw new IOException("데이터 손상 "+o);
        return put(d);
    }
    private static String put(byte[] d)throws IOException{
        if(have+d.length>size)throw new IOException("데이터 손상 "+have);
        FileOutputStream f=new FileOutputStream(new File(dir,PART),true);try{f.write(d);}finally{f.close();}
        have+=d.length;gotData+=d.length;return recv();
    }
    /** 바이너리 조각: the line a part's raw bytes follow, the most of them a part (the reader holds one in memory). */
    public static final String BIN_HEAD="{\"cmd\":\"up\",\"a\":\"bin\",";public static final int MAX_BIN=65536;
    /** The raw bytes line l announces, -1: l is a plain line. Throws when they cannot be told apart from what follows. */
    public static int binLen(String l)throws IOException{
        if(!l.startsWith(BIN_HEAD))return -1;long n=num(l,"n");
        if(n<=0||n>MAX_BIN)throw new IOException("bin "+n);return (int)n;}
    /** A bin line's bytes (CarOutlet's reader read them whole) and the answer: null for a "k":0 part that went on. */
    public static synchronized String bin(String l,byte[] d){
        boolean quiet=l.contains("\"k\":0");
        try{if(dir==null)return "{\"up\":\"fail\",\"why\":\"차에서 받을 수 없음\"}";
            if(!state.equals("recv"))return quiet?null:status();
            if(num(l,"o")!=have)return quiet?null:recv();   // the phone goes on from have (its group's last part is answered)
            String r=put(d);return quiet?null:r;}
        catch(Exception e){fail(e.getMessage()==null?e.toString():e.getMessage());return status();}
    }
    /** 바뀐 부분만: bytes of the installed APK onto the part, as a part would bring them. */
    private static String copy(String l)throws Exception{
        if(!state.equals("recv"))return status();
        long o=num(l,"o"),n=num(l,"n"),s=num(l,"s");
        if(o!=have)return recv();
        File base=base();String b=str(l,"b"),is=baseSha();
        if(base==null||is==null||!is.equals(b))throw new IOException(BASE_BAD);
        if(n<=0||s<0||s+n>base.length()||have+n>size)throw new IOException("데이터 손상 "+o);
        java.io.RandomAccessFile in=new java.io.RandomAccessFile(base,"r");FileOutputStream f=new FileOutputStream(new File(dir,PART),true);
        try{in.seek(s);byte[] d=new byte[65536];for(long left=n;left>0;){int k=in.read(d,0,(int)Math.min(d.length,left));if(k<0)throw new IOException(BASE_BAD);f.write(d,0,k);left-=k;}}
        finally{in.close();f.close();}
        have+=n;gotCopy+=n;return recv();
    }
    /** 바뀐 부분만: the installed APK's block sums, SUMS_LINE a line (once a process: the APK does not change under it). */
    private static String sums(String l){
        long i=num(l,"i");File base=base();String is=baseSha();
        try{if(base==null||is==null)throw new IOException("기준 파일 없음");
            if(sums==null||!is.equals(sumsOf)){long t0=System.currentTimeMillis();sums=sums(base,BS);sumsOf=is;log("sums "+sums.length/12+" blocks in "+(System.currentTimeMillis()-t0)+" ms");}}
        catch(IOException e){log("sums: "+e.getMessage());return "{\"up\":\"sums\",\"err\":"+q(e.getMessage())+"}";}
        int t=sums.length/12,from=(int)Math.max(0,Math.min(i,t)),n=Math.min(SUMS_LINE,t-from);
        return "{\"up\":\"sums\",\"bs\":"+BS+",\"base\":\""+is+"\",\"t\":"+t+",\"i\":"+from+",\"d\":\""+b64(sums,from*12,n*12)+"\"}";
    }
    private static String end(String l)throws Exception{
        if(!state.equals("recv"))return status();
        if(have!=size)return recv();
        if(!sha.equals(str(l,"sha")))throw new IOException("sha256 다름");
        state="check";final long took=System.currentTimeMillis()-partT0;
        final long got=size-gotFrom;
        log("got "+got+" B"+(gotFrom>0?" from "+gotFrom:"")+" in "+took+" ms"+(took>0?" = "+got*1000/1024/took+" KB/s":"")+", sent "+gotData+" B, copied "+gotCopy+" B");
        Thread t=new Thread("bt-update-check"){public void run(){Runnable l=low;if(l!=null)l.run();checkAll();}};t.start();   // seconds on the head unit: not on the link's reader, behind the screen (B1)
        return status();
    }
    static void checkAll(){
        String out;
        try{File p=new File(dir,PART);
            if(!sha256(p).equals(sha))throw new IOException("sha256 다름");
            File apk=new File(dir,"dashboard.apk");apk.delete();if(!p.renameTo(apk))throw new IOException("저장 실패");
            String n=check.full(dir);
            synchronized(BtUpdate.class){name=n;state="park";job++;}log("checked: "+n);}
        catch(Exception e){fail(e.getMessage()==null?e.toString():e.getMessage());}
        out=status();CarOutlet.reply(out);
    }
    /** The question once a stop for one parked file: job counts what came to park (a file received again after a failed install
     *  is another one), asked is the one this stop has asked about. */
    private static int job,asked;
    /** Every engine tick: true when the screen should ask now (park → ask). */
    public static synchronized boolean asks(boolean parked){
        if(!parked){asked=0;return false;}
        if(!state.equals("park")||asked==job)return false;
        asked=job;state="ask";return true;
    }

    // ---- 이전 버전으로's kept build (BtInstall.prevDir): prev.apk + prev.txt (name, sha256). The installed APK is copied beside it as
    //      next.*, which takes its place only once another build runs: a failed install or a full disk leaves the kept one. ----
    static File nextApk(File d){return new File(d,"next.apk");}
    public static void dropNext(File d){nextApk(d).delete();new File(d,"next.txt").delete();}
    /** src (this app: name, sha) copied to next.*; false: not kept. free: bytes free. With a kept build there, only when the
     *  installer's own two copies still fit after this one; without one the copy is tried in any case. */
    public static boolean keepNext(File d,File src,String name,String sha,long free){
        dropNext(d);d.mkdirs();
        if(new File(d,"prev.apk").isFile()&&free<3*src.length()+(8L<<20)){log("prev: no room, the older one stays");return false;}
        try{java.io.InputStream in=new java.io.FileInputStream(src);
            try{FileOutputStream o=new FileOutputStream(nextApk(d));try{byte[] b=new byte[65536];int n;while((n=in.read(b))>0)o.write(b,0,n);}finally{o.close();}}finally{in.close();}
            if(nextApk(d).length()!=src.length())throw new IOException("short copy");
            write(new File(d,"next.txt"),(name+"\n"+sha+"\n").getBytes("UTF-8"));return true;}
        catch(IOException e){dropNext(d);log("prev: "+e);return false;}
    }
    /** running: the sha256 of the APK installed now. next.* of another build: that one was replaced, it is the previous one now;
     *  of this very build: the install did not happen, next.* goes. A stop between the two renames is finished here too. */
    public static void settle(File d,String running){
        File apk=nextApk(d),txt=new File(d,"next.txt");String[] k=read(txt);
        if(k==null||k.length<2||k[1].equalsIgnoreCase(running)||apk.isFile()&&!move(apk,new File(d,"prev.apk"))){dropNext(d);return;}
        move(txt,new File(d,"prev.txt"));
    }
    private static boolean move(File a,File b){if(a.renameTo(b))return true;b.delete();return a.renameTo(b);}   // the second: a host that does not rename over a file

    /** The car: parked (park → ask: the screen asks), moving again before the answer (ask → park), or what came of it. */
    public static synchronized void to(String st){state=st;}
    public static synchronized String state(){return state;}
    public static synchronized String name(){return name;}
    public static synchronized boolean back(){return back;}
    /** The install ended (the process lived through it) or failed: kept for the next connection, the files gone. */
    public static void result(boolean ok,String text){result(ok,text,hub());}
    /** ofHub: the install was My Apps' (a pending one read back after a restart: the state no longer says). */
    public static synchronized void result(boolean ok,String text,boolean ofHub){
        clear();hub=ofHub;state=ok?"done":"fail";if(ok)name=text;else why=text;
        try{write(new File(dir,RESULT),(state+"\n"+text.replace('\n',' ')+"\n"+(hub?"hub\n":"")).getBytes("UTF-8"));}catch(IOException e){/* the state in memory still goes */}
        log((ok?"done ":"fail ")+text);CarOutlet.reply(status());
    }
    static synchronized void fail(String w){boolean h=hub;clear();hub=h;state="fail";why=w;log("refused: "+w);
        try{write(new File(dir,RESULT),("fail\n"+w.replace('\n',' ')+"\n"+(hub?"hub\n":"")).getBytes("UTF-8"));}catch(IOException e){/* in memory */}}
    /** The pending install ("name" or "name\nsha256" since 12-16) against what runs now: null when it is that build,
     *  else why not. The sha256 is checked when both are known (from upstream 61c961de's verifyRestart, the idea only). */
    public static String installed(String want,String name,String sha){
        String[] w=want.split("\n");
        if(!w[0].equals(name))return "설치 안 됨 · "+name;
        if(w.length>1&&sha!=null&&!w[1].equalsIgnoreCase(sha))return "설치 확인 실패 · 다른 파일";
        return null;
    }
    /** Everything received goes (the result too: a new transfer starts clean). */
    static void clear(){File[] fs=dir.listFiles();if(fs!=null)for(File f:fs)f.delete();state="idle";sha=null;size=have=0;why="";name="";back=false;hub=false;}

    private static String probe(String l)throws IOException{
        long o=num(l,"o"),n=num(l,"n"),t=num(l,"t");
        if(o==0){probeHave=0;probeT0=System.currentTimeMillis();}
        if(o!=probeHave)return "{\"up\":\"probe\",\"have\":"+probeHave+"}";
        byte[] d=unb64(str(l,"d"));if(d==null||d.length!=n||n>MAX_PART)throw new IOException("데이터 손상 "+o);
        probeHave+=n;
        if(probeHave==t){long ms=Math.max(1,System.currentTimeMillis()-probeT0);log("probe up "+t/1024+" KB in "+ms+" ms = "+t*1000/1024/ms+" KB/s");}
        return "{\"up\":\"probe\",\"have\":"+probeHave+"}";
    }
    /** Where the BTUP lines go (BtInstall: logcat VehicleDash); the host: standard out. */
    public interface Log{void i(String s);}
    public static volatile Log out=new Log(){public void i(String s){System.out.println(s);}};
    static void log(String s){out.i("BTUP "+s);}

    // ---- 바뀐 부분만 (rsync's way): the car's block sums, the phone's match against them ----
    /** Weak rolling sum of d[o..o+n) (rsync's: a = Σx, b = Σ(n−i)x, each mod 2^16). */
    static int weak(byte[] d,int o,int n){int a=0,b=0;for(int i=0;i<n;i++){int x=d[o+i]&255;a+=x;b+=(n-i)*x;}return (a&0xffff)|(b&0xffff)<<16;}
    static java.security.MessageDigest md5(){try{return java.security.MessageDigest.getInstance("MD5");}catch(java.security.NoSuchAlgorithmException e){throw new RuntimeException(e);}}
    /** f's whole blocks of bs (a short tail block: none, its bytes go as data), 12 bytes each: weak (4, big end), MD5's first 8. */
    public static byte[] sums(File f,int bs)throws IOException{
        long len=f.length();if(len>64L*1024*1024)throw new IOException("기준 파일 너무 큼");
        int t=(int)(len/bs);byte[] out=new byte[t*12],d=new byte[bs];java.security.MessageDigest m=md5();
        java.io.InputStream in=new java.io.BufferedInputStream(new java.io.FileInputStream(f),65536);
        try{for(int k=0;k<t;k++){int g=0;while(g<bs){int r=in.read(d,g,bs-g);if(r<0)throw new IOException("기준 파일 읽기 실패");g+=r;}
            int w=weak(d,0,bs);out[k*12]=(byte)(w>>>24);out[k*12+1]=(byte)(w>>>16);out[k*12+2]=(byte)(w>>>8);out[k*12+3]=(byte)w;
            m.update(d,0,bs);System.arraycopy(m.digest(),0,out,k*12+4,8);}}
        finally{in.close();}
        return out;
    }
    /** The new file d against the base's sums (bs): what to send, in order, as {target offset, base offset (−1: data), length}
     *  runs; neighbouring copies of neighbouring base blocks are one run. The weak sum rolls a byte at a time, so a block
     *  that moved is still found. */
    public static java.util.List<long[]> match(byte[] d,byte[] sums,int bs){
        int t=sums.length/12,cap=Integer.highestOneBit(Math.max(1,t)*2)*2;int[] head=new int[cap],next=new int[t];java.util.Arrays.fill(head,-1);
        int[] ws=new int[t];
        for(int k=t-1;k>=0;k--){int w=(sums[k*12]&255)<<24|(sums[k*12+1]&255)<<16|(sums[k*12+2]&255)<<8|sums[k*12+3]&255;ws[k]=w;int h=mix(w)&(cap-1);next[k]=head[h];head[h]=k;}
        java.util.List<long[]> out=new java.util.ArrayList<long[]>();java.security.MessageDigest m=md5();
        int n=d.length,i=0,data=0,a=0,b=0;boolean fresh=true;
        while(t>0&&i+bs<=n){
            if(fresh){int w=weak(d,i,bs);a=w&0xffff;b=w>>>16;fresh=false;}
            int w=(a&0xffff)|(b&0xffff)<<16,hit=-1;byte[] strong=null;
            for(int k=head[mix(w)&(cap-1)];k>=0;k=next[k]){if(ws[k]!=w)continue;
                if(strong==null){m.update(d,i,bs);strong=m.digest();}
                boolean same=true;for(int j=0;j<8&&same;j++)same=strong[j]==sums[k*12+4+j];
                if(same){hit=k;break;}}
            if(hit>=0){
                if(data<i)out.add(new long[]{data,-1,i-data});
                long[] last=out.isEmpty()?null:out.get(out.size()-1);
                if(last!=null&&last[1]>=0&&last[1]+last[2]==(long)hit*bs&&last[0]+last[2]==i)last[2]+=bs;else out.add(new long[]{i,(long)hit*bs,bs});
                i+=bs;data=i;fresh=true;continue;}
            if(i+bs<n){int x=d[i]&255,y=d[i+bs]&255;a+=y-x;b+=a-bs*x;}   // roll one byte on
            i++;}
        if(data<n)out.add(new long[]{data,-1,n-data});
        return out;
    }
    private static int mix(int w){return w^w>>>15^w>>>7;}

    // ---- small helpers (API 17 and the host: no java.util.Base64) ----
    static void write(File f,byte[] b)throws IOException{FileOutputStream o=new FileOutputStream(f);try{o.write(b);}finally{o.close();}}
    static String[] read(File f){if(!f.isFile()||f.length()>4096)return null;
        try{byte[] b=new byte[(int)f.length()];java.io.FileInputStream i=new java.io.FileInputStream(f);try{int n=0;while(n<b.length){int k=i.read(b,n,b.length-n);if(k<0)break;n+=k;}}finally{i.close();}
            return new String(b,"UTF-8").trim().split("\n");}catch(IOException e){return null;}}
    public static String sha256(File f)throws IOException{
        try{java.security.MessageDigest d=java.security.MessageDigest.getInstance("SHA-256");java.io.InputStream in=new java.io.FileInputStream(f);
            try{byte[] b=new byte[65536];int n;while((n=in.read(b))>0)d.update(b,0,n);}finally{in.close();}
            StringBuilder s=new StringBuilder();for(byte x:d.digest())s.append(String.format(Locale.US,"%02x",x&255));return s.toString();}
        catch(java.security.NoSuchAlgorithmException e){throw new IOException(e.toString());}
    }
    private static final char[] B="ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();
    public static String b64(byte[] d,int off,int len){
        StringBuilder s=new StringBuilder((len+2)/3*4);
        for(int i=off;i<off+len;i+=3){int r=off+len-i,v=(d[i]&255)<<16|(r>1?(d[i+1]&255)<<8:0)|(r>2?d[i+2]&255:0);
            s.append(B[v>>18&63]).append(B[v>>12&63]).append(r>1?B[v>>6&63]:'=').append(r>2?B[v&63]:'=');}
        return s.toString();
    }
    /** null when not base64. */
    public static byte[] unb64(String s){
        if(s==null||s.length()%4!=0)return null;
        int pad=s.endsWith("==")?2:s.endsWith("=")?1:0;byte[] o=new byte[s.length()/4*3-pad];int k=0;
        for(int i=0;i<s.length();i+=4){int v=0;
            for(int j=0;j<4;j++){char c=s.charAt(i+j);int x=c>='A'&&c<='Z'?c-'A':c>='a'&&c<='z'?c-'a'+26:c>='0'&&c<='9'?c-'0'+52:c=='+'?62:c=='/'?63:c=='='&&i+j>=s.length()-pad?0:-1;
                if(x<0)return null;v=v<<6|x;}
            for(int j=0;j<3&&k<o.length;j++)o[k++]=(byte)(v>>16-8*j);}
        return o;
    }
}
