package com.i30pd.seconddisplay;

import com.veloster.carplayhub.usb.UsbBundle;
import com.veloster.vehicle.BtUpdate;
import com.veloster.vehicle.BuildOrder;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** 차 업데이트 (owner 12-09): the phone takes the release's USB update bundle (i30-usb-update.zip: the signed manifest and the
 *  dashboard APK, checked against the release's size and sha256 as the PC installer does), keeps the newest one of each
 *  channel (Kept: the list the screen shows, each against the car's build: state; store, tidy; owner 12-10: 정식 and 테스트
 *  each their own, a channel switch fetches nothing it has) and hands the chosen one to the car over the outlet's Bluetooth link in numbered parts (BtUpdate has the protocol and the car's half; the car checks the signature).
 *  Before anything is sent the phone checks the bundle itself (extract: the manifest's signature with the update key, the
 *  dashboard in it, the APK's size and sha256) and asks the car's own rule whether this build may go onto the car's
 *  (refuse: BuildOrder): a wrong file costs a tap, not the minutes of sending it.
 *  While it sends, the car's state lines go on: at most `win` parts in flight, halved when a state line is late (GAP_BAD),
 *  grown again after 16 good answers. Speed, the time left and the line gaps are kept for the screen and the logs.
 *  내 앱 (owner 12-30): the same bundle carries My Apps' APK, named in the same signed manifest: the same send, checks and rule
 *  with that APK (hubOf: its line in a kept bundle; hubCar: what the car said of its My Apps, as state and refuse read a car).
 *  Plain Java: host-tested (BtUpdateTest, the round trip against the car's BtUpdate). */
final class CarUpdate {
    static final String API="https://api.github.com/repos/sung9155/i30-pd-dashboard/releases/",
        DL="https://github.com/sung9155/i30-pd-dashboard/releases/download/",DASH="dashboard-i30pd-platform.apk",HUB="myapps-i30pd-platform.apk",ZIP="i30-usb-update.zip";
    static final int PART=6144,WIN=4;static final long GAP_BAD=400,PROBE=1<<20;
    /** 바이너리 조각 (owner 12-20, a car that says "bin":1): a part's raw bytes (BtUpdate.BIN_HEAD), BIN_GROUP parts back to back
     *  with one answer (the last's); WIN_MAX: answered ones in the air at most. Chosen by K88 runs (2026-12-20); adb on a test
     *  build: "btup bin PART GROUP WIN" / "btup json" (MainActivity.test). binOff: base64 lines as before, to a bin car too. */
    static volatile int BIN_PART=16384,BIN_GROUP=2,WIN_MAX=16;static volatile boolean binOff;

    /** A release (정식: latest, 테스트: tag test): its name, the dashboard APK's sha256, the bundle's address, size and sha256. */
    static final class Rel{String title,apkSha,zipUrl,zipSha,hubSha;long zipSize;   // hubSha: its My Apps', null: not said
        /** One line per field, for prefs (a phone app before 0.22 kept two more: the build name and commit time, now Kept's). */
        String save(){return title+"\n"+apkSha+"\n"+zipUrl+"\n"+zipSha+"\n"+zipSize+(hubSha==null?"":"\n"+hubSha);}
        static Rel load(String s){if(s==null)return null;String[] f=s.split("\n",-1);if(f.length<5)return null;
            Rel r=new Rel();r.title=f[0];r.apkSha=f[1];r.zipUrl=f[2];r.zipSha=f[3];if(f.length>5&&f[5].matches("[0-9a-f]{64}"))r.hubSha=f[5];
            try{r.zipSize=Long.parseLong(f[4].trim());}catch(NumberFormatException e){return null;}
            return r.apkSha.matches("[0-9a-f]{64}")&&r.zipSha.matches("[0-9a-f]{64}")&&r.zipUrl.startsWith(DL)?r:null;}
        /** Its channel: 정식's title is its tag (v1.30.0), 테스트's "테스트 · date". */
        String ch(){return BuildOrder.release(title)>=0?"stable":"test";}}
    static Rel parse(String json,boolean test){
        if(json==null)return null;Rel r=new Rel();
        int d=json.indexOf("\""+DASH+"\""),z=json.indexOf("\""+ZIP+"\"");if(d<0||z<0)return null;
        int h=json.indexOf("\""+HUB+"\"");if(h>=0)r.hubSha=digest(json,h);
        r.apkSha=digest(json,d);r.zipSha=digest(json,z);r.zipUrl=after(json,z,"browser_download_url");
        try{r.zipSize=Long.parseLong(json.substring(z).replaceFirst("(?s)^.*?\"size\"\\s*:\\s*(\\d+).*$","$1"));}catch(NumberFormatException e){return null;}
        String tag=after(json,0,"tag_name"),up=after(json,d,"updated_at");
        r.title=test?"테스트 · "+(up==null?"":up.substring(0,Math.min(10,up.length()))):tag;
        if(r.apkSha==null||r.zipSha==null||r.zipUrl==null||r.title==null||!r.zipUrl.startsWith(DL))return null;   // only a file of this repository's releases
        return r;
    }
    private static String digest(String j,int from){String s=after(j,from,"digest");return s!=null&&s.matches("sha256:[0-9a-f]{64}")?s.substring(7):null;}
    private static String after(String j,int from,String key){java.util.regex.Matcher m=java.util.regex.Pattern.compile("\""+key+"\"\\s*:\\s*\"([^\"]*)\"").matcher(j);return m.find(from)?m.group(1):null;}
    /** A bundle kept on the phone (carupdate/file(), its size and sha256 checked when it came): the dashboard in it as its
     *  signed manifest names it (name, code), that APK's sha256 and commit time (built, 0: a build before 12-09). One line
     *  each in prefs, the newest fetch first. */
    static final class Kept{String zipSha,apkSha,name;long zipSize,built;int code;
        String file(){return zipSha.substring(0,16)+".zip";}
        String line(){return zipSha+"|"+zipSize+"|"+apkSha+"|"+code+"|"+built+"|"+name;}
        static Kept of(String l){String[] f=l.split("\\|",6);if(f.length!=6||!f[0].matches("[0-9a-f]{64}")||!f[2].matches("[0-9a-f]{64}")||f[5].isEmpty())return null;
            Kept k=new Kept();k.zipSha=f[0];k.apkSha=f[2];k.name=f[5];
            try{k.zipSize=Long.parseLong(f[1]);k.code=Integer.parseInt(f[3]);k.built=Long.parseLong(f[4]);}catch(NumberFormatException e){return null;}
            return k;}}
    /** How many bundles of a channel stay on the phone (owner 12-10: the newest fetch only, a list of three was a bother; 정식
     *  and 테스트 each one, so a channel switch fetches nothing it has); the one being sent (hold) stays besides until the car
     *  has it. A bundle of neither channel (channel: null) is never pruned: what cannot be placed is not deleted. */
    static final int KEEP=1;
    /** A kept build's 업데이트 내역 beside its zip (the card shows it before sending; owner 12-10). */
    static String newsFile(Kept k){return k.zipSha.substring(0,16)+".txt";}
    /** changes (the APK's own, null: a build before 업데이트 내역) beside k's zip; a failure only leaves it unshown. */
    static void saveNews(File dir,Kept k,String changes){
        if(changes==null)return;File f=new File(dir,newsFile(k));if(f.isFile())return;
        try{FileOutputStream o=new FileOutputStream(f);try{o.write(changes.getBytes("UTF-8"));}finally{o.close();}}catch(IOException e){f.delete();}}
    /** A build's channel by its name: "stable" (v1.30.0), "test" (test-1210-928639d0), null: neither. */
    static String channel(String name){return BuildOrder.release(name)>=0?"stable":name!=null&&name.startsWith("test-")?"test":null;}
    /** The channel's newest kept bundle (the shelf is newest fetch first), null: none. */
    static Kept newest(List<Kept> shelf,String ch){for(Kept k:shelf)if(ch.equals(channel(k.name)))return k;return null;}
    /** Whether r's bundle is to be fetched, k the channel's kept one (null: none): only when it is not that build and, by the
     *  names where both are 정식, an older version (owner 12-10: the same version is not fetched again; a 테스트 release is
     *  the channel's newest by its place, so another build there is the later one). */
    static boolean need(Kept k,Rel r){return need(k,r,null);}
    /** hub: My Apps in k's bundle (hubOf, null: not known). The same dashboard with another My Apps is another bundle. */
    static boolean need(Kept k,Rel r,Kept hub){
        if(r==null)return false;if(k==null)return true;if(k.apkSha.equals(r.apkSha))return hub!=null&&r.hubSha!=null&&!r.hubSha.equals(hub.apkSha);
        long have=BuildOrder.release(k.name),is=BuildOrder.release(r.title);return have<0||is<0||is>have;}
    /** 받기 by itself rests for a bundle (its zip's sha256) that was stopped or failed: "sha until fails", kept in prefs. 취소: as
     *  long as between two checks (every); a failure: 10 min, then twice as long each time, every at most. A tap does not ask. */
    static final long RETRY_MS=600000;
    static String rest(String was,String sha,boolean cancelled,long now,long every){
        String[] p=was==null?new String[0]:was.split(" ");int n=1;
        if(p.length==3&&p[0].equals(sha))try{n=Math.min(10,Integer.parseInt(p[2])+1);}catch(NumberFormatException e){/* the first */}
        return sha+" "+(now+(cancelled?every:Math.min(every,RETRY_MS<<(n-1))))+" "+n;
    }
    static boolean rests(String was,String sha,long now,long every){
        String[] p=was==null?new String[0]:was.split(" ");if(p.length!=3||!p[0].equals(sha))return false;
        try{long left=Long.parseLong(p[1])-now;return left>0&&left<=every;}catch(NumberFormatException e){return false;}   // more than every: the clock was set back
    }
    static List<Kept> shelf(String lines){List<Kept> l=new ArrayList<Kept>();if(lines!=null)for(String x:lines.split("\n")){Kept k=Kept.of(x.trim());if(k!=null)l.add(k);}return l;}
    static String lines(List<Kept> l){StringBuilder b=new StringBuilder();for(Kept k:l)b.append(k.line()).append('\n');return b.toString();}
    /** k onto the shelf, first (the same build again takes its old entry's place); what no longer has a place comes back:
     *  the older fetches past KEEP but hold's (the APK sha256 of the one being sent, null: none). Their files go. */
    static List<Kept> put(List<Kept> shelf,Kept k,String hold){
        List<Kept> out=new ArrayList<Kept>();
        for(Iterator<Kept> i=shelf.iterator();i.hasNext();){Kept x=i.next();if(x.apkSha.equals(k.apkSha)){i.remove();if(!x.zipSha.equals(k.zipSha))out.add(x);}}
        shelf.add(0,k);out.addAll(prune(shelf,hold));
        return out;}
    /** Each channel down to its KEEP newest (hold's and those of no channel stay); what goes comes back. */
    static List<Kept> prune(List<Kept> shelf,String hold){List<Kept> out=new ArrayList<Kept>();Map<String,Integer> n=new HashMap<String,Integer>();
        for(Iterator<Kept> i=shelf.iterator();i.hasNext();){Kept k=i.next();String c=channel(k.name);if(c==null)continue;
            int m=n.containsKey(c)?n.get(c):0;n.put(c,m+1);if(m>=KEEP&&!k.apkSha.equals(hold)){i.remove();out.add(k);}}
        return out;}
    /** A fetched zip onto the shelf in dir, only once it is whole (size and sha256: the release's) and reads (extract); then
     *  what has no place goes, files too. Not whole or not readable: that zip goes, it throws, and the shelf and its files
     *  are as they were (owner 12-10: a cut fetch keeps the old one; the phone in the car often has no internet). */
    static List<Kept> store(File dir,List<Kept> shelf,File zip,long size,String sha,String hold,java.security.PublicKey key)throws IOException{
        if(zip.length()!=size||!BtUpdate.sha256(zip).equals(sha)){zip.delete();throw new IOException("파일 확인 실패");}
        Bundle b;try{b=extract(zip,new File(dir,"read"),key);}catch(IOException e){zip.delete();throw e;}
        b.apk.delete();
        Kept k=new Kept();k.zipSha=sha;k.zipSize=size;k.apkSha=b.sha;k.name=b.name;k.code=b.code;k.built=b.built;
        saveNews(dir,k,b.changes);
        File to=new File(dir,k.file());
        if(!to.getAbsoluteFile().equals(zip.getAbsoluteFile())){to.delete();if(!zip.renameTo(to))throw new IOException("저장 실패");}
        List<Kept> l=new ArrayList<Kept>(shelf);
        for(Kept x:put(l,k,hold))if(!x.file().equals(k.file())){new File(dir,x.file()).delete();new File(dir,newsFile(x)).delete();}
        return l;}
    /** The shelf as its files are (an entry whose file is gone or cut: dropped), each channel down to KEEP (+ hold), and the
     *  zips in dir no entry names deleted (an app before 0.37 kept three, 0.37 one of either channel: each entry goes to its
     *  channel by its name; bundle.zip, the app before 0.22's, is read at the start). */
    static List<Kept> tidy(File dir,List<Kept> shelf,String hold){
        List<Kept> l=new ArrayList<Kept>();for(Kept k:shelf)if(new File(dir,k.file()).length()==k.zipSize)l.add(k);
        prune(l,hold);
        java.util.Set<String> names=new java.util.HashSet<String>();for(Kept k:l)names.add(k.file());
        for(Kept k:l)names.add(newsFile(k));
        File[] fs=dir.listFiles();if(fs!=null)for(File f:fs)if((f.getName().endsWith(".zip")&&!f.getName().equals("bundle.zip")||f.getName().endsWith(".txt"))&&!names.contains(f.getName()))f.delete();
        return l;}
    /** A kept build against the car's (what the car said of itself: app, code, built, apk; null: no car seen yet): the car
     *  has it, a later one (it may go), one the rule cannot place (정식 onto a test build of no known time: the car would
     *  take it, the screen shows it without a button, owner 12-09: only a later build is offered), an older one (the car refuses it: BuildOrder, the car's own rule). */
    static final int UNKNOWN=0,ON_CAR=1,NEW=2,OTHER=3,OLD=4;
    static int state(Map<String,String> car,Kept k){
        if(car==null||car.get("app")==null||car.get("app").isEmpty())return UNKNOWN;
        String app=car.get("app");int code=(int)num(car,"code");long built=num(car,"built");
        if(k.apkSha.equals(car.get("apk"))||k.code==code&&k.name.equals(app))return ON_CAR;
        if(BuildOrder.refuse(app,code,built,k.name,k.code,k.built)!=null)return OLD;
        return k.code>code||BuildOrder.order(app,built,k.name,k.built)>0?NEW:OTHER;}

    /** A car whose app has just started, before it knows its own name (its first {"up"} line: "app":"", and asked then, a 실패
     *  without one; waiting: such a line came on this link): not taken, asked again (CarUpdateUi.line). 12-27 K88: taken as it
     *  was until the next connection, every kept build counted as newer than "" and went by itself, the car's own one too. */
    static boolean unnamed(Map<String,String> f,boolean waiting){String app=f.get("app");return app==null?waiting:app.isEmpty();}
    static final int ASKS=30;static final long ASK_MS=2000;

    /** My Apps in k's bundle, by its signed manifest: a Kept of the same zip whose apkSha, name and code are My Apps' (built 0: its
     *  versionCode goes up with each build). null: none in it, or not readable (extract says why when it is sent). */
    static Kept hubOf(File dir,Kept k,java.security.PublicKey key){
        if(k==null)return null;
        try{java.util.zip.ZipFile z=new java.util.zip.ZipFile(new File(dir,k.file()));
            try{for(UsbBundle.App a:UsbBundle.verify(read(z,"i30-update/manifest.txt",2048),read(z,"i30-update/manifest.sig",512),key).apps)if(a.packageName.equals(UsbBundle.HUB)){
                Kept h=new Kept();h.zipSha=k.zipSha;h.zipSize=a.bytes;h.apkSha=a.sha256;h.name=a.name;h.code=a.version;return h;}}
            finally{z.close();}}
        catch(Exception e){/* below */}
        return null;}
    /** What the car says is about My Apps (its checks, question, install or result), not the dashboard. */
    static boolean aboutHub(Map<String,String> car){return car!=null&&"hub".equals(car.get("pkg"));}
    /** The car as its My Apps: app, code, built, apk are My Apps', the state only when it is about My Apps (or a part of a file, by its sha). null: a dashboard that
     *  does not take My Apps from the phone, or no car. app "": My Apps is not installed. */
    static Map<String,String> hubCar(Map<String,String> car){
        if(car==null||car.get("hub")==null)return null;
        Map<String,String> c=new HashMap<String,String>();c.put("app",car.get("hub"));c.put("code",car.get("hubcode"));c.put("built",car.get("hubbuilt"));c.put("apk",car.get("hubapk"));
        if(aboutHub(car)||"recv".equals(car.get("up")))for(String k:new String[]{"up","sha","name","why","have","size"})if(car.get(k)!=null)c.put(k,car.get(k));
        return c;}
    /** Nothing waits or runs on the car: a send may start. */
    static boolean settled(Map<String,String> car){String u=car.get("up");return u==null||u.equals("idle")||u.equals("done")||u.equals("fail")||u.equals("recv");}
    /** The car as its dashboard: a state about My Apps is not the dashboard's. */
    static Map<String,String> dashCar(Map<String,String> car){
        if(!aboutHub(car)||"recv".equals(car.get("up")))return car;Map<String,String> c=new HashMap<String,String>(car);c.put("up","idle");c.remove("name");c.remove("why");return c;}
    /** 미리 보내기's My Apps, null: nothing by itself: a later one, not said no to, once after the car refused it, and nothing
     *  waiting on the car or half sent (the dashboard goes first: a begin would drop its part). */
    static Kept presendHub(Map<String,String> car,Kept h,String no,String last){
        Map<String,String> c=hubCar(car);
        if(c==null||h==null||!settled(car)||"recv".equals(car.get("up"))||state(c,h)!=NEW||no!=null&&no.contains(h.apkSha))return null;
        return "fail".equals(c.get("up"))&&h.apkSha.equals(last)?null:h;}

    /** The car holds part of k (recv, its sha): a send of k goes on from there. */
    static boolean resumes(Map<String,String> car,Kept k){return car!=null&&k!=null&&"recv".equals(car.get("up"))&&k.apkSha.equals(car.get("sha"));}
    /** The build a send to this car takes, null: none kept in the channel. The one the car has part of, when it is still on the
     *  phone, of this channel and one the car takes; else the channel's newest, from the start (the car's begin clears a part of
     *  another file). 12-23: a send of A cut or 취소, B fetched and A pruned: 다시 보내기 looked for A alone and only said
     *  저장된 버전 없음, every time. */
    static Kept next(Map<String,String> car,List<Kept> shelf,String ch){
        for(Kept k:shelf)if(resumes(car,k)&&ch.equals(channel(k.name))){int st=state(car,k);if(st!=ON_CAR&&st!=OLD)return k;}
        return newest(shelf,ch);}
    /** 미리 보내기's build for this car, null: nothing by itself. no: the builds said no to (취소, 거부; refused's list), last: the
     *  one 미리 보내기 sent last. The car busy with one (check, park, ask, install) keeps it; a part of a build still here waits
     *  for a tap (취소) or line()'s own resume (a cut link); a part of one that is gone does not hold a later one back. */
    static Kept presend(Map<String,String> car,List<Kept> shelf,String ch,String no,String last){
        if(car==null)return null;String u=car.get("up");
        if(u!=null&&!u.equals("idle")&&!u.equals("done")&&!u.equals("fail")&&!u.equals("recv"))return null;
        Kept k=next(car,shelf,ch);
        if(k==null||resumes(car,k)||state(car,k)!=NEW||no!=null&&no.contains(k.apkSha))return null;
        return "fail".equals(u)&&k.apkSha.equals(last)?null:k;}   // the car refused this one: once is enough
    /** sha onto the builds said no to, the last four (prefs car_presend_no; one sha alone: an app before 2.09). */
    static String refused(String no,String sha){if(no!=null&&no.contains(sha))return no;String s=sha+(no==null||no.isEmpty()?"":" "+no);return s.length()>259?s.substring(0,259):s;}
    /** The car waits to install one (park, ask): whether k may go over it by a tap. The same: harmless (the car says where it
     *  stands). Another: not an
     *  older one, and not while the car's screen asks about the first (it closes when the car moves or on 나중에). */
    static boolean over(Map<String,String> car,Kept k){
        String u=car.get("up"),n=car.get("name");if(k==null||n==null||!"park".equals(u)&&!"ask".equals(u))return false;
        if(k.name.equals(n))return true;
        return u.equals("park")&&state(car,k)==NEW&&BuildOrder.order(n,0,k.name,k.built)>=0;}

    /** What goes to the car: the signed manifest, its signature, the dashboard APK out of the bundle; the dashboard's build
     *  as the manifest names it (name, code) and its commit time out of the APK (built, 0: a build before 12-09). */
    static final class Bundle{byte[] man,sig;File apk;String sha,name,changes;long size,built;int code;}   // changes: the APK's own 업데이트 내역 (Changes), null before it
    /** Why this bundle does not go to this car, in a few words, or null: it may (the car's own rule, BuildOrder.refuse, on
     *  what the car said of itself: app, code, built). */
    static String refuse(Map<String,String> car,Bundle b){
        if(car==null||car.get("app")==null)return "차에서 받을 수 없음";   // a dashboard without 폰으로 차 앱 업데이트 says nothing of itself
        if(b.sha.equals(car.get("apk")))return "이미 같은 버전 "+b.name;
        return BuildOrder.refuse(car.get("app"),(int)num(car,"code"),num(car,"built"),b.name,b.code,b.built);
    }
    /** The bundle's dashboard out of the zip, checked: manifest.txt signed with the update key (key: UsbUpdateKey's, the car's
     *  check), the dashboard named in it, the APK of that size and sha256. Throws with the reason the screen shows. */
    static Bundle extract(File zip,File dir,java.security.PublicKey key)throws IOException{return extract(zip,dir,key,UsbBundle.DASHBOARD);}
    /** pkg: UsbBundle.DASHBOARD or HUB. */
    static Bundle extract(File zip,File dir,java.security.PublicKey key,String pkg)throws IOException{
        final String none="업데이트 파일에 "+(pkg.equals(UsbBundle.HUB)?"내 앱":"계기판")+" 없음";
        Bundle b=new Bundle();dir.mkdirs();b.apk=new File(dir,"dashboard.apk");String file=null;
        java.util.zip.ZipFile z=new java.util.zip.ZipFile(zip);
        try{if(z.getEntry("i30-update/manifest.txt")==null||z.getEntry("i30-update/manifest.sig")==null)throw new IOException("서명 정보 없음");
            b.man=read(z,"i30-update/manifest.txt",2048);b.sig=read(z,"i30-update/manifest.sig",512);
            UsbBundle u;try{u=UsbBundle.verify(b.man,b.sig,key);}catch(Exception e){throw new IOException("서명 확인 실패");}
            for(UsbBundle.App d:u.apps)if(d.packageName.equals(pkg)){b.size=d.bytes;b.sha=d.sha256;file=d.file;b.name=d.name;b.code=d.version;}
            if(file==null)throw new IOException(none);
            java.util.zip.ZipEntry e=z.getEntry("i30-update/"+file);if(e==null)throw new IOException(none);
            InputStream in=z.getInputStream(e);FileOutputStream o=new FileOutputStream(b.apk);
            try{byte[] buf=new byte[65536];int n;long got=0;while((n=in.read(buf))>0){got+=n;if(got>b.size)throw new IOException("업데이트 파일 손상");o.write(buf,0,n);}}finally{in.close();o.close();}}
        finally{z.close();}
        if(b.apk.length()!=b.size||!BtUpdate.sha256(b.apk).equals(b.sha)){b.apk.delete();throw new IOException("업데이트 파일 손상");}
        b.built=BuildOrder.built(b.apk);b.changes=com.veloster.vehicle.Changes.fromApk(b.apk);
        return b;
    }
    private static byte[] read(java.util.zip.ZipFile z,String name,int max)throws IOException{
        java.util.zip.ZipEntry e=z.getEntry(name);if(e==null)throw new IOException("업데이트 파일에 없음: "+name);
        InputStream in=z.getInputStream(e);java.io.ByteArrayOutputStream o=new java.io.ByteArrayOutputStream();
        try{byte[] b=new byte[1024];int n;while((n=in.read(b))>0){o.write(b,0,n);if(o.size()>max)throw new IOException("업데이트 파일 손상");}}finally{in.close();}
        return o.toByteArray();
    }

    // ---- the link ----
    interface Link{void send(String line)throws IOException;}
    /** A link that carries raw bytes after a line too (Transport.Link's, one write). */
    abstract static class BinLink implements Link{abstract void send(String head,byte[] d,int off,int n)throws IOException;
        /** The link this send writes to is closed or replaced: its answers will not come (answer gives up at once). */
        boolean gone(){return false;}}
    private volatile Link cur;
    interface Log{void i(String s);}
    /** The car refused (its reason, for the screen). */
    static final class Refused extends IOException{Refused(String w){super(w);}}
    private final LinkedBlockingQueue<Map<String,String>> in=new LinkedBlockingQueue<Map<String,String>>();
    final Log log;CarUpdate(Log l){log=l;}
    /** An {"up":..} line from the car (MainActivity.handle, the reader thread): the fields. */
    void line(Map<String,String> f){if(running)in.add(new HashMap<String,String>(f));}
    /** The APK sha256 of this phone's last begin: what the car's answers to it are about. */
    volatile String lastSha;
    /** The car's {"up"} line f onto the last one (was): a reply says only where it stands, the build fields kept from before;
     *  its answers to begin and part carry no sha (only its status line, once a connection, does): this phone's last begin's
     *  (sent). 12-19: 취소, then 다시 보내기 found no sha and said 저장된 버전 없음 (a cut link resumed: the status line has it). */
    static Map<String,String> merge(Map<String,String> f,Map<String,String> was,String sent){
        Map<String,String> c=new HashMap<String,String>(f);
        if(was!=null)for(String k:new String[]{"app","code","apk","built","news","hub","hubcode","hubapk","hubbuilt"})if(!c.containsKey(k)&&was.containsKey(k))c.put(k,was.get(k));
        if(was!=null&&!f.containsKey("app"))for(String k:new String[]{"delta","prev","bin"})if(was.containsKey(k))c.put(k,was.get(k));   // 바뀐 부분만, 이전 버전으로 (I1), 바이너리 조각: as the car's last state line said (none: an older car app); f's, not c's "app" (12-20: c had it from was just above, so a reply dropped them and the next send went whole)
        if("recv".equals(c.get("up"))&&c.get("sha")==null&&sent!=null)c.put("sha",sent);
        return c;}
    /** A state line came (reader thread): its gap since the last one, while sending. */
    void stateLine(long now){long l=lastState;lastState=now;if(running&&l>0){long g=now-l;gapMax=Math.max(gapMax,g);gapSum+=g;gapN++;if(g>300)gapLate++;}}
    private volatile long lastState;

    // ---- for the screen (read on the UI thread) ----
    volatile boolean running,stop;volatile String phase="";
    /** 미리 보내기 (B1, owner 12-19): as a tap's send, unless the phone shows the car live while it drives (shown: MainActivity,
     *  each state line): then at most BG_WIN parts in the air, none while a state line is BG_LATE late (the data lines first).
     *  12-19 owner "지나치게 오래": one part and 200 ms after each answer were ~20 KB/s, a sixth of the link. */
    volatile boolean bg,shown;static final int BG_WIN=4;static final long BG_LATE=250;volatile long have,size;volatile double kbs;volatile int win;
    volatile long gapMax,gapSum,gapN,gapLate;
    /** Seconds left at the current speed; -1 not known. */
    long eta(){double k=kbs;return k>0?(long)((size-have)/1024.0/k):-1;}
    String gaps(){return gapN==0?"—":String.format(Locale.US,"%d / %d ms",gapSum/gapN,gapMax);}

    /** 바뀐 부분만 (owner 12-17): failed this many times in a row (a link cut while sending that way counts), the next send
     *  goes whole. ponytail: in memory, a restart of the phone app tries the delta again. */
    static final int DELTA_TRIES=2;static int deltaFails;
    /** For the screen: this send carries only the changed bytes (size: those), copied: the bytes the car takes from its own APK. */
    volatile boolean delta;volatile long copied;
    /** The car said "bin":1 (its state line, kept by merge): parts go as raw bytes when the link can (BinLink). */
    volatile boolean carBin;

    /** Sends the bundle whole (from where the car has it); see the other. */
    String send(Link k,Bundle b,final long timeoutMs)throws IOException,InterruptedException{return send(k,b,timeoutMs,false);}
    /** Sends the bundle (from where the car has it) and waits for the car's checks. The car's last answer: park, ask, …; a
     *  refusal throws Refused. carDelta: the car said "delta":1 (its state line, ask's answer): only the bytes its installed
     *  APK lacks go (BtUpdate.match), unless that way failed DELTA_TRIES times. The car's base not the one matched against, or
     *  the rebuilt APK's sha256 wrong: whole, at once. Blocks: its own thread. */
    String send(Link k,Bundle b,final long timeoutMs,boolean carDelta)throws IOException,InterruptedException{
        boolean d=carDelta&&deltaFails<DELTA_TRIES;
        try{String r=send1(k,b,timeoutMs,d,null);if(delta)deltaFails=0;return r;}
        catch(Refused e){
            if(!delta||!(BtUpdate.BASE_BAD.equals(e.getMessage())||"sha256 다름".equals(e.getMessage())))throw e;
            deltaFails++;log.i("BTUP delta refused ("+e.getMessage()+"): whole");
            return send1(k,b,timeoutMs,false,e.getMessage());}
        catch(IOException e){if(delta&&!stop)deltaFails++;throw e;}
    }
    /** stale: the refusal that ended the delta just before: the lines still in the air then (up to win parts and copies)
     *  each come back refused the same way, late over Bluetooth, after this send's in.clear(); they are skipped until
     *  begin's own answer, which the car sends after them all (12-18: the whole send after a refused delta ended on them). */
    private String send1(Link k,Bundle b,final long timeoutMs,boolean d,String stale)throws IOException,InterruptedException{
        start("보내는 중",b.size);delta=false;copied=0;lastSha=b.sha;cur=k;
        try{in.clear();
            k.send("{\"cmd\":\"up\",\"a\":\"begin\",\"sha\":\""+b.sha+"\",\"size\":"+b.size
                +(b.man==null?"":",\"man\":\""+BtUpdate.b64(b.man,0,b.man.length)+"\",\"sig\":\""+BtUpdate.b64(b.sig,0,b.sig.length)+"\"")+"}");
            // begin never answers "done" (from done it starts over): one is an earlier install's result still on its way
            // (CarOutlet.replies), not this answer. Taken as it, send returned "done" for a file the car was refusing.
            Map<String,String> r;do r=answer(30000,stale);while("done".equals(r.get("up")));String up=r.get("up");
            if(!up.equals("recv"))return up;   // checked or installing already: where it stands
            long from=num(r,"have");if(from>0)log.i("BTUP resume at "+from+" of "+b.size);
            final RandomAccessFile f=new RandomAccessFile(b.apk,"r");long sent;
            try{Src src=new Src(){byte[] at(long o,int n)throws IOException{byte[] x=new byte[n];f.seek(o);f.readFully(x);return x;}};
                if(d&&from<b.size){Delta dl=plan(k,b);
                    if(dl!=null){src=dl;delta=true;copied=dl.copied;phase=String.format(Locale.US,"바뀐 부분 %.1f MB",dl.data/1048576.0);}}
                sent=pump(k,"part",from,b.size,src,"recv");}
            finally{f.close();}
            note(k,String.format(Locale.US,"sent %d KB from %d%s%s, %.1f KB/s at the end, win %d, state gaps avg/max %s, late>300ms %d",sent/1024,from,delta?" (delta)":"",binNow?" (bin)":"",kbs,win,gaps(),gapLate));   // this send's bytes (12-18: was the file's rest, a delta's copies too)
            phase="차에서 확인 중";k.send("{\"cmd\":\"up\",\"a\":\"end\",\"sha\":\""+b.sha+"\"}");
            for(long until=System.currentTimeMillis()+timeoutMs;;){Map<String,String> a=answer(Math.max(1,until-System.currentTimeMillis()));
                if(!"check".equals(a.get("up"))&&!"recv".equals(a.get("up")))return a.get("up");}
        }finally{done();}
    }
    /** 바뀐 부분만: the car's block sums of its installed APK, then the new APK matched against them; null: the car cannot
     *  read its APK (it sends whole then). */
    private Delta plan(Link k,Bundle b)throws IOException,InterruptedException{
        long t0=System.currentTimeMillis();byte[] sums=null;String base=null;int bs=0;
        for(int i=0,t=1;i<t;){
            k.send("{\"cmd\":\"up\",\"a\":\"sums\",\"i\":"+i+"}");
            Map<String,String> r;do r=answer(30000);while(!"sums".equals(r.get("up")));
            if(r.get("err")!=null){log.i("BTUP sums: "+r.get("err")+": whole");return null;}
            t=(int)num(r,"t");bs=(int)num(r,"bs");base=r.get("base");if(sums==null)sums=new byte[t*12];
            byte[] x=BtUpdate.unb64(r.get("d"));
            if(x==null||num(r,"i")!=i||bs<=0||base==null||x.length%12!=0||i*12L+x.length>sums.length)throw new IOException("데이터 손상");
            System.arraycopy(x,0,sums,i*12,x.length);if(x.length==0)break;i+=x.length/12;}
        byte[] nw=new byte[(int)b.size];RandomAccessFile f=new RandomAccessFile(b.apk,"r");try{f.readFully(nw);}finally{f.close();}
        Delta dl=new Delta(BtUpdate.match(nw,sums==null?new byte[0]:sums,bs),nw,base);
        log.i(String.format(Locale.US,"BTUP delta: base %s, %d blocks, send %d B, copy %d B, %d runs, %d ms",base.substring(0,12),sums==null?0:sums.length/12,dl.data,dl.copied,dl.runs.size(),System.currentTimeMillis()-t0));
        return dl;
    }
    /** The new APK as runs (BtUpdate.match): data in parts, copies as one line each (at most COPY_MAX: the car copies on its
     *  reader thread). */
    static final int COPY_MAX=1<<20;
    static final class Delta extends Src{
        final java.util.List<long[]> runs;final byte[] nw;final String base;long data,copied;
        Delta(java.util.List<long[]> r,byte[] n,String b){runs=r;nw=n;base=b;for(long[] x:r)if(x[1]<0)data+=x[2];else copied+=x[2];}
        long[] at(long o){for(long[] x:runs)if(o<x[0]+x[2])return x;throw new IllegalArgumentException("past the end "+o);}
        byte[] at(long o,int n){return java.util.Arrays.copyOfRange(nw,(int)o,(int)o+n);}
        int len(long o,long total,int part){long[] x=at(o);return (int)Math.min(x[1]<0?part:COPY_MAX,x[0]+x[2]-o);}
        boolean put(Link k,String a,long o,int n,long total,boolean bin,boolean ask)throws IOException{long[] x=at(o);if(x[1]<0)return super.put(k,a,o,n,total,bin,ask);
            k.send("{\"cmd\":\"up\",\"a\":\"copy\",\"o\":"+o+",\"n\":"+n+",\"s\":"+(x[1]+o-x[0])+",\"b\":\""+base+"\"}");return true;}
        long sent(long o){long s=0;for(long[] x:runs){if(o<=x[0])break;if(x[1]<0)s+=Math.min(x[2],o-x[0]);}return s;}}
    /** 속도 측정: 1 MB to the car and 1 MB back, as KB/s each way; the line gaps meanwhile. Also into the car's log.
     *  취소 (owner 12-10, CarUpdateUi.cancelProbe): stop, and this thread interrupted out of its wait. The car keeps nothing of
     *  a speed test (BtUpdate.probe: two counters in memory, no file), so nothing is to be cleaned there; the answers to parts
     *  already on the way still come, and the next test skips them: the car answers in order, so its answer to ask comes
     *  after them all (a late {"up":"probe","have":X} taken as this test's would end its upload early). */
    String probe(Link k)throws IOException,InterruptedException{
        start("속도 측정 · 보내기",PROBE);cur=k;upKbs=-1;downT0=0;
        try{in.clear();k.send("{\"cmd\":\"up\",\"a\":\"ask\"}");
            for(Map<String,String> r;;){r=in.poll(15000,TimeUnit.MILLISECONDS);if(r==null)throw new IOException("응답 없음");
                if(!"probe".equals(r.get("up"))&&!"echo".equals(r.get("up")))break;}
            final byte[] junk=new byte[PART];new java.util.Random(1).nextBytes(junk);
            long t0=System.currentTimeMillis();
            pump(k,"probe",0,PROBE,new Src(){byte[] at(long o,int n){return n==junk.length?junk:java.util.Arrays.copyOf(junk,n);}},"probe");
            long up=System.currentTimeMillis()-t0;upKbs=PROBE/1024*1000/Math.max(1,up);phase="속도 측정 · 받기";have=0;
            t0=downT0=System.currentTimeMillis();long got=0,next=0;int fly=0,w=1,good=0;win=w;
            while(got<PROBE){
                while(fly<w&&next<PROBE){
                    long g=System.currentTimeMillis()-lastState;
                    if(fly>0&&lastState>0&&g>GAP_BAD&&g<5000){w=Math.max(1,w/2);good=0;break;}   // a state line is late: fewer echoes in the air (pump's way)
                    int n=(int)Math.min(ECHO_PART,PROBE-next);k.send("{\"cmd\":\"up\",\"a\":\"echo\",\"o\":"+next+",\"n\":"+n+",\"t\":"+PROBE+"}");next+=n;fly++;}
                Map<String,String> r=answer(15000);if(!"echo".equals(r.get("up")))continue;
                byte[] d=BtUpdate.unb64(r.get("d"));fly--;if(d!=null)got+=d.length;have=got;speed(got);
                if(++good>=8&&w<WIN){w++;good=0;}win=w;}
            long down=System.currentTimeMillis()-t0;
            String s=String.format(Locale.US,"1 MB up %d KB/s (%.1f s), down %d KB/s (%.1f s), state gaps avg/max %s, late>300ms %d",
                PROBE/1024*1000/Math.max(1,up),up/1000.0,PROBE/1024*1000/Math.max(1,down),down/1000.0,gaps(),gapLate);
            log.i("BTUP probe "+s);note(k,s);
            return String.format(Locale.US,"↑%d ↓%d KB/s",PROBE/1024*1000/Math.max(1,up),PROBE/1024*1000/Math.max(1,down));
        }finally{done();}
    }
    /** 받기 (12-21 실차: 4 echoes of 6 KB at once, the link cut under A2DP): ECHO_PART an echo, one in the air at first, one
     *  more after 8 good up to WIN, halved on a late state line. An older car answers any n up to BtUpdate.MAX_PART. */
    static final int ECHO_PART=4096;
    /** A speed test cut short (the link gone): 보내기's KB/s (−1: not done) and 받기's so far. */
    volatile long upKbs=-1,downT0;
    String partial(){
        long ms=System.currentTimeMillis()-downT0;
        if(upKbs<0)return String.format(Locale.US,"↑%d KB/s",(long)kbs);
        return downT0>0&&have>0?String.format(Locale.US,"↑%d ↓%d KB/s",upKbs,have/1024*1000/Math.max(1,ms)):String.format(Locale.US,"↑%d KB/s",upKbs);}
    void note(Link k,String s){try{k.send("{\"cmd\":\"up\",\"a\":\"note\",\"s\":\""+s.replace("\"","'").replace("\\","/")+"\"}");}catch(IOException e){/* gone */}}

    /** What pump sends: by default the bytes at o in parts of PART; sent(o): the bytes really sent up to target offset o (the
     *  screen's progress; a delta's copies take none). */
    abstract static class Src{abstract byte[] at(long o,int n)throws IOException;
        int len(long o,long total,int part){return (int)Math.min(part,total-o);}
        /** The bytes at o..o+n onto the link; true: the car answers this one (bin: only when ask, "k":0 else). */
        boolean put(Link k,String a,long o,int n,long total,boolean bin,boolean ask)throws IOException{byte[] d=at(o,n);
            if(bin){((BinLink)k).send(BtUpdate.BIN_HEAD+"\"o\":"+o+",\"n\":"+n+(ask?"":",\"k\":0")+"}",d,0,n);return ask;}
            k.send("{\"cmd\":\"up\",\"a\":\""+a+"\",\"o\":"+o+",\"n\":"+n+(a.equals("probe")?",\"t\":"+total:"")+",\"d\":\""+BtUpdate.b64(d,0,n)+"\"}");return true;}
        long sent(long o){return o;}}
    private long mark,markB,t0;private volatile boolean binNow;
    private void start(String p,long n){running=true;phase=p;have=0;size=n;kbs=0;win=WIN;gapMax=gapSum=gapN=gapLate=0;t0=mark=System.currentTimeMillis();markB=0;}
    private void done(){running=false;}
    private void speed(long acked){long now=System.currentTimeMillis();
        if(now-mark>=2000){kbs=(acked-markB)/1024.0*1000/(now-mark);mark=now;markB=acked;}
        else if(kbs==0&&now-t0>=500)kbs=acked/1024.0*1000/(now-t0);}
    /** The parts from..size, at most win answered ones in flight; each answered one by the car's have (its file length). An
     *  answer that is not the part's end (a part lost or out of order) sends again from the car's have once those in flight
     *  are answered. 바이너리 조각 (carBin, a BinLink, "part"): raw parts of BIN_PART, BIN_GROUP a group, the group's last
     *  answered (it says where the car stands for them all); a copy line in a group is answered as ever. */
    /** The bytes this pump really sent (a delta's copies not). */
    private long pump(Link k,String a,long from,long total,Src src,String ack)throws IOException,InterruptedException{
        long next=from,acked=from;ArrayDeque<Long> ends=new ArrayDeque<Long>();boolean resync=false;int good=0;long logAt=System.currentTimeMillis();
        boolean bin=binNow=carBin&&!binOff&&a.equals("part")&&k instanceof BinLink;int part=bin?Math.min(BIN_PART,BtUpdate.MAX_BIN):PART,grp=bin?Math.max(1,BIN_GROUP):1;
        have=src.sent(from);markB=have;size=src.sent(total);long sent0=have;
        while(acked<total){
            boolean soft=bg&&shown;long bad=soft?BG_LATE:GAP_BAD;
            if(soft){win=Math.min(win,BG_WIN);for(long g;lastState>0&&(g=System.currentTimeMillis()-lastState)>bad&&g<5000;)Thread.sleep(10);}   // 미리 보내기 on a live screen while driving: the data lines first
            while(!resync&&next<total&&ends.size()<win){
                long g=System.currentTimeMillis()-lastState;
                if(!ends.isEmpty()&&lastState>0&&g>bad&&g<5000){win=Math.max(1,win/2);good=0;break;}   // a state line is late: fewer parts in the air
                for(int i=0;;i++){int n=src.len(next,total,part);boolean last=i>=grp-1||next+n>=total;
                    if(src.put(k,a,next,n,total,bin,last))ends.add(next+n);
                    next+=n;if(last)break;}}
            Map<String,String> r=answer(15000);
            if(!ack.equals(r.get("up")))continue;
            long h=num(r,"have");Long e=ends.poll();
            if(e==null||h!=e)resync=true;
            acked=h;have=src.sent(h);
            if(resync&&ends.isEmpty()){next=acked;resync=false;}
            if(++good>=16&&win<(soft?BG_WIN:WIN_MAX)){win++;good=0;}
            speed(have);
            long now=System.currentTimeMillis();
            if(now-logAt>=5000){logAt=now;log.i(String.format(Locale.US,"BTUP %s %d/%d kbs=%.1f win=%d gaps=%s late=%d%s%s",a,acked,total,kbs,win,gaps(),gapLate,bg?soft?" bg soft":" bg":"",bin?" bin":""));}
        }
        long ms=Math.max(1,System.currentTimeMillis()-t0);
        long sent=src.sent(total)-sent0;
        log.i(String.format(Locale.US,"BTUP %s done %d B in %d ms = %d KB/s, win=%d, state gaps avg/max %s, late>300ms %d, sent %d B, copied %d B%s%s",a,total-from,ms,sent/1024*1000/ms,win,gaps(),gapLate,sent,total-from-sent,bg?" (bg)":"",bin?" (bin "+part/1024+" KB x"+grp+")":""));
        return sent;
    }
    /** The car's next answer; a refusal throws, none in time throws (the link is gone or the car stopped reading). */
    private Map<String,String> answer(long ms)throws IOException,InterruptedException{return answer(ms,null);}
    /** skip: a refusal with this reason is an earlier one's echo (send1's stale), not this answer. */
    private Map<String,String> answer(long ms,String skip)throws IOException,InterruptedException{
        for(long end=System.currentTimeMillis()+ms;;){Link k=cur;
            if(k instanceof BinLink&&((BinLink)k).gone())throw new IOException("연결 끊김");   // 12-20 실측: a cut link waited out 15 s, the car back meanwhile
            Map<String,String> r=in.poll(Math.max(1,Math.min(500,end-System.currentTimeMillis())),TimeUnit.MILLISECONDS);
            if(r==null){if(System.currentTimeMillis()<end)continue;throw new IOException("응답 없음");}
            if("fail".equals(r.get("up"))){String w=r.get("why")==null?"거부":r.get("why");if(w.equals(skip))continue;throw new Refused(w);}
            return r;}
    }
    /** A kept build's 업데이트 내역 the car does not have yet: the builds above the car's own newest (carTop: its state line's
     *  news, the top of its own changes.txt), at most NEWER; the car's not among them (a car app whose state line has no news, another
     *  channel's build) or the car has this one: the last Changes.RECENT, as the phone app's own list. */
    static final int NEWER=10;
    static List<com.veloster.vehicle.Changes.Entry> newer(List<com.veloster.vehicle.Changes.Entry> all,String carTop){
        if(carTop!=null)for(int i=1;i<all.size();i++)if(all.get(i).id.equals(carTop))return new ArrayList<com.veloster.vehicle.Changes.Entry>(all.subList(0,Math.min(i,NEWER)));
        return com.veloster.vehicle.Changes.recent(all);}
    static long num(Map<String,String> r,String k){try{return Long.parseLong(r.get(k));}catch(RuntimeException e){return 0;}}
}
