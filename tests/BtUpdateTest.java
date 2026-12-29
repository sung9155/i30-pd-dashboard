package com.i30pd.seconddisplay;

import com.veloster.carplayhub.usb.UsbBundle;
import com.veloster.vehicle.BtUpdate;
import com.veloster.vehicle.BuildOrder;
import com.veloster.vehicle.CarOutlet;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 폰으로 차 앱 업데이트: the phone's sender (CarUpdate) against the car's receiver (BtUpdate) through the outlet's command path,
 *  with the car's checks done as BtInstall does them (UsbBundle: the signed manifest, the newer rule, the APK's signer).
 *  Base64, parts in order, a cut link resumed from what the car has, the end sha256, a manifest signed with another key, a
 *  lower versionCode, an APK signed by someone else, too little space, the speed test, and the release info.
 *  The wrong file (owner 12-09): an older test build under the same versionCode is refused by the car (by its name before any
 *  part, by its commit time after the last), and the phone, asking the same rule, does not send it at all. */
public final class BtUpdateTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static KeyPair kp,other;static File carDir;
    static int installed=6,hubCode=80;static String installedName="v1.29.5",hubName="1.81",signer;static long free=Long.MAX_VALUE;
    static final List<String> logs=new ArrayList<String>();

    /** The car's checks, as BtInstall makes them (no PackageManager on the host: installed is a field). */
    static final BtUpdate.Check CAR=new BtUpdate.Check(){
        UsbBundle.App app(File dir)throws Exception{
            UsbBundle b=UsbBundle.verify(Files.readAllBytes(new File(dir,"manifest.txt").toPath()),Files.readAllBytes(new File(dir,"manifest.sig").toPath()),kp.getPublic());
            b.checkDevice("pd_kr",17);boolean h=BtUpdate.hub();UsbBundle.App d=null;for(UsbBundle.App x:b.apps)if(x.packageName.equals(h?UsbBundle.HUB:UsbBundle.DASHBOARD))d=x;
            if(d==null)throw new IOException(h?"내 앱 없음":"계기판 없음");if(h&&hubCode==0)throw new IOException("내 앱 설치 안 됨 · 처음은 설치기로");
            String is=h?hubName:installedName;int code=h?hubCode:installed;
            String no=BuildOrder.refuse(is,code,h?0:BtUpdate.appBuilt,d.name,d.version,BuildOrder.built(new File(dir,d.file)));   // no file yet: 0, the names
            if(no==null&&!UsbBundle.newer(d,code,is))no="이미 같은 버전 "+d.name;
            if(no!=null)throw new IOException(no);
            UsbBundle.require(b.signer.equals(signer),"the installed app is signed differently");
            return d;}
        public void first(File dir,String sha,long size)throws Exception{UsbBundle.App d=app(dir);if(!d.sha256.equals(sha)||d.bytes!=size)throw new IOException("서명 정보와 다른 파일");}
        public String full(File dir)throws Exception{
            UsbBundle.App d=app(dir);if(!d.file.equals("dashboard.apk"))check(new File(dir,"dashboard.apk").renameTo(new File(dir,d.file)),"named");d=app(dir);   // as BtInstall.full
            UsbBundle b=UsbBundle.verify(Files.readAllBytes(new File(dir,"manifest.txt").toPath()),Files.readAllBytes(new File(dir,"manifest.sig").toPath()),kp.getPublic());
            b.checkApk(new File(dir,d.file),d);return d.name;}
        public long free(File dir){return free;}
    };

    /** The link: each command line to the car's outlet path, its answer (and later ones from CarOutlet.replies) back. cut: the
     *  link fails after that many lines. */
    static final class Wire implements CarUpdate.Link{
        final CarUpdate phone;int left;final Frame f=new Frame();Thread pump;volatile boolean on=true;
        /** A line the car sent before this attempt's first answer (an earlier install's result still on its way). */
        String early;
        Wire(CarUpdate p,int cut){phone=p;left=cut;
            pump=new Thread(){public void run(){while(on){String r=CarOutlet.replies.poll();if(r!=null)back(r);else try{Thread.sleep(5);}catch(InterruptedException e){return;}}}};pump.setDaemon(true);pump.start();}
        synchronized void back(String l){f.feed(l);if(f.kind==Frame.UP)phone.line(f.fields);}
        public void send(String line)throws IOException{
            if(left--==0)throw new IOException("link cut");
            phone.stateLine(System.currentTimeMillis());   // state lines keep coming meanwhile
            if(early!=null){back(early);early=null;}
            String r=CarOutlet.command(line);if(r!=null)back(r);}
    }

    static byte[] sign(java.security.PrivateKey k,byte[] d)throws Exception{Signature s=Signature.getInstance("SHA256withRSA");s.initSign(k);s.update(d);return s.sign();}
    static File signedApk(File dir,String alias,String pass)throws Exception{return signedApk(dir,alias,pass,alias,0);}
    /** built: the commit time the APK carries (assets/built, as scripts/build.py puts it); 0: none, a build before 12-09. */
    static File signedApk(File dir,String alias,String pass,String name,long built)throws Exception{
        File jar=new File(dir,name+".apk");
        java.util.jar.JarOutputStream o=new java.util.jar.JarOutputStream(new java.io.FileOutputStream(jar));
        java.util.Random r=new java.util.Random(3);byte[] dex=new byte[100000];r.nextBytes(dex);   // ~17 parts: not a multiple of PART
        o.putNextEntry(new java.util.zip.ZipEntry("AndroidManifest.xml"));o.write("<manifest/>".getBytes("UTF-8"));o.closeEntry();
        if(built>0){o.putNextEntry(new java.util.zip.ZipEntry(BuildOrder.BUILT));o.write(Long.toString(built).getBytes("US-ASCII"));o.closeEntry();}
        o.putNextEntry(new java.util.zip.ZipEntry("classes.dex"));o.write(dex);o.closeEntry();o.close();
        String bin=System.getProperty("java.home")+File.separator+"bin"+File.separator;File ks=new File(dir,alias+".jks");
        if(!ks.isFile())run(bin+"keytool","-genkeypair","-keystore",ks.getPath(),"-storepass",pass,"-keypass",pass,"-alias",alias,"-keyalg","RSA","-keysize","2048","-dname","CN="+alias,"-validity","3650");
        run(bin+"jarsigner","-keystore",ks.getPath(),"-storepass",pass,"-sigalg","SHA256withRSA","-digestalg","SHA-256",jar.getPath(),alias);
        return jar;
    }
    static void run(String... c)throws Exception{Process p=new ProcessBuilder(c).redirectErrorStream(true).start();byte[] o=p.getInputStream().readAllBytes();check(p.waitFor()==0,String.join(" ",c)+": "+new String(o));}
    static String certSha(File apk)throws Exception{
        try(java.util.jar.JarFile j=new java.util.jar.JarFile(apk,true)){java.util.jar.JarEntry e=j.getJarEntry("classes.dex");j.getInputStream(e).readAllBytes();
            return UsbBundle.hex(java.security.MessageDigest.getInstance("SHA-256").digest(e.getCertificates()[0].getEncoded()));}}
    static CarUpdate.Bundle bundle(File apk,String name,int code,java.security.PrivateKey key,String signerSha)throws Exception{
        CarUpdate.Bundle b=new CarUpdate.Bundle();b.apk=apk;b.size=apk.length();b.sha=BtUpdate.sha256(apk);b.name=name;b.code=code;b.built=BuildOrder.built(apk);
        b.man=("I30USB1\nrelease="+name+"\nproduct=pd_kr\nsdk=17\nsigner="+signerSha+"\napp=com.veloster.dashboard,"+code+","+b.size+","+b.sha+",dashboard.apk,"+name+"\n").getBytes("US-ASCII");
        b.sig=sign(key,b.man);return b;
    }
    /** 내 앱 (owner 12-30): out of the same signed bundle, by the same send, checked as the dashboard is; only these two packages. */
    static void hub(File tmp,CarUpdate phone,File dash,File theirs)throws Exception{
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");BtUpdate.appFile=null;BtUpdate.appName=installedName="v1.29.5";BtUpdate.appCode=installed=6;BtUpdate.appBuilt=0;BtUpdate.appSha="11".repeat(32);
        File mine=signedApk(tmp,"ours","pass123","hub",0);
        BtUpdate.hubName=null;Frame f=new Frame();f.feed(BtUpdate.status());
        check(CarUpdate.hubCar(f.fields)==null&&CarUpdate.dashCar(f.fields)==f.fields,"an older car app names no My Apps: no card");
        BtUpdate.hubName=hubName;BtUpdate.hubCode=hubCode;BtUpdate.hubSha="22".repeat(32);
        f.feed(BtUpdate.status());Map<String,String> hc=CarUpdate.hubCar(f.fields);
        check("1.81".equals(hc.get("app"))&&"80".equals(hc.get("code"))&&"v1.29.5".equals(f.fields.get("app")),"the car names both: "+BtUpdate.status());

        File zip=hubZip(tmp,"both.zip",kp.getPrivate(),line(UsbBundle.DASHBOARD,6,dash,"dashboard.apk","v1.29.6"),line(UsbBundle.HUB,81,mine,"hub.apk","1.82"),dash,mine);
        File out=new File(tmp,"hubx");out.mkdirs();java.security.PublicKey pub=kp.getPublic();
        CarUpdate.Bundle h=CarUpdate.extract(zip,out,pub,UsbBundle.HUB);
        check(h.name.equals("1.82")&&h.code==81&&h.sha.equals(BtUpdate.sha256(mine)),"the bundle's My Apps: "+h.name);
        check(CarUpdate.extract(zip,out,pub).name.equals("v1.29.6"),"and its dashboard");
        h=CarUpdate.extract(zip,out,pub,UsbBundle.HUB);
        // cut mid-way, the car's app started again, on from there; the installed one is not touched by any of it
        boolean cut=false;try{phone.send(new Wire(phone,7),h,10000);}catch(IOException e){cut=true;}
        long part=new File(carDir,BtUpdate.PART).length();check(cut&&part>0&&part<h.size,"cut: "+part);
        BtUpdate.init(carDir,CAR);f.feed(BtUpdate.status());
        check(BtUpdate.hub()&&CarUpdate.aboutHub(f.fields)&&CarUpdate.num(f.fields,"have")==part&&hubName.equals(f.fields.get("hub")),"after a restart: My Apps' part, the old one installed: "+f.fields);
        check(CarUpdate.presend(CarUpdate.dashCar(f.fields),java.util.Collections.<CarUpdate.Kept>emptyList(),"stable",null,null)==null,"nothing of the dashboard's in it");
        check(phone.send(new Wire(phone,-1),h,10000).equals("park")&&BtUpdate.name().equals("1.82")&&BtUpdate.sha256(new File(carDir,"hub.apk")).equals(h.sha),"on to the end, checked: "+BtUpdate.state());
        synchronized(logs){check(logs.contains("BTUP resume at "+part+" of "+h.size),"from where the car had it");}
        f.feed(BtUpdate.status());check(CarUpdate.dashCar(f.fields).get("up").equals("idle")&&CarUpdate.hubCar(f.fields).get("up").equals("park")&&!CarUpdate.settled(f.fields),"parked: My Apps', the dashboard's own state idle");
        BtUpdate.init(carDir,CAR);check(BtUpdate.state().equals("idle")&&!new File(carDir,"hub.apk").exists(),"a parked one, the process gone: cleared, sent again");
        BtUpdate.result(true,"1.82",true);BtUpdate.init(carDir,CAR);f.feed(BtUpdate.status());check(CarUpdate.aboutHub(f.fields)&&"done".equals(f.fields.get("up")),"the result still says whose it is: "+f.fields);
        // the changed bytes only: against the installed My Apps, not the dashboard
        byte[] old=Files.readAllBytes(mine.toPath());old[60000]^=1;File was=new File(tmp,"hub-was.apk");Files.write(was.toPath(),old);
        BtUpdate.hubFile=was;BtUpdate.hubSha=BtUpdate.sha256(was);phone.send(new Wire(phone,-1),h,10000,true);
        check(BtUpdate.state().equals("park")&&phone.delta&&phone.copied>h.size/2,"바뀐 부분만: "+phone.copied+" of "+h.size);

        // refused
        String man=new String(h.man,"US-ASCII");
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        hubCode=82;hubName="1.83";check(refused(phone,h).equals("낮은 버전"),"lower than the installed one");
        f.feed(BtUpdate.status());check(CarUpdate.aboutHub(f.fields)&&"fail".equals(CarUpdate.hubCar(f.fields).get("up")),"the refusal is My Apps'");
        hubCode=81;hubName="1.82";check(refused(phone,h).startsWith("이미 같은 버전"),"the same one");
        hubCode=0;hubName="";check(refused(phone,h).startsWith("내 앱 설치 안 됨"),"none installed");
        hubCode=80;hubName="1.81";
        String keep=signer;signer=certSha(theirs);check(refused(phone,h).contains("signed differently"),"the installed one has another signer");signer=keep;
        File tz=hubZip(tmp,"theirs.zip",kp.getPrivate(),"",line(UsbBundle.HUB,81,theirs,"hub.apk","1.82"),dash,theirs);
        String w=refused(phone,CarUpdate.extract(tz,out,pub,UsbBundle.HUB));check(w.contains("sign"),"an APK of another signer: "+w);
        h=CarUpdate.extract(zip,out,pub,UsbBundle.HUB);byte[] g=h.sig;h.sig=sign(other.getPrivate(),h.man);refused(phone,h);h.sig=g;
        h.man=man.replace(",hub.apk,1.82",",hub.apk,1.99").getBytes("US-ASCII");refused(phone,h);h.man=man.getBytes("US-ASCII");
        byte[] bad=Files.readAllBytes(h.apk.toPath());bad[50000]^=1;Files.write(h.apk.toPath(),bad);w=refused(phone,h);check(w.contains("sha256"),"a broken file: "+w);
        String other3=line("com.example.other",81,mine,"other.apk","1.82");
        h=CarUpdate.extract(zip,out,pub,UsbBundle.HUB);h.man=(head()+other3).getBytes("US-ASCII");h.sig=sign(kp.getPrivate(),h.man);refused(phone,h);   // signed with our key even
        check(broken(hubZip(tmp,"other.zip",kp.getPrivate(),"",other3,dash,mine),pub).length()>5,"the phone does not take it either");

        // what goes, and when
        CarUpdate.Kept z=kept("v1.29.6",6,0,"aa");Files.copy(zip.toPath(),new File(out,z.file()).toPath());CarUpdate.Kept k=CarUpdate.hubOf(out,z,pub);
        check(k!=null&&k.name.equals("1.82")&&k.code==81&&k.apkSha.equals(h.sha)&&CarUpdate.hubOf(out,z,other.getPublic())==null,"My Apps of a kept bundle, by its signed manifest");
        Map<String,String> c=new java.util.HashMap<String,String>();c.put("up","idle");c.put("app","v1.29.6");c.put("code","6");
        check(CarUpdate.presendHub(c,k,null,null)==null&&CarUpdate.presendHub(null,k,null,null)==null,"an older car app, no car: not sent");
        c.put("hub","");c.put("hubcode","0");c.put("hub","1.81");c.put("hubcode","80");c.put("hubapk","22".repeat(32));
        check(CarUpdate.presendHub(c,k,null,null)==k&&CarUpdate.presendHub(c,k,k.apkSha,null)==null,"later: by itself, not after 취소");
        for(String u:new String[]{"recv","check","park","ask","install"}){c.put("up",u);check(CarUpdate.presendHub(c,k,null,null)==null,"the car busy with the other ("+u+"): waits");}
        c.put("up","fail");c.put("pkg","hub");check(CarUpdate.presendHub(c,k,null,k.apkSha)==null&&CarUpdate.presendHub(c,k,null,"x")==k,"refused by the car: once");
        c.put("up","idle");c.put("hub","1.82");c.put("hubcode","81");c.put("hubapk",k.apkSha);check(CarUpdate.presendHub(c,k,null,null)==null,"on the car already");
        CarUpdate.Rel r=rel("v1.29.6","aa");check(!CarUpdate.need(z,r,k),"release without My Apps' sum: as before");
        r.hubSha=k.apkSha;check(!CarUpdate.need(z,r,k),"both kept");r.hubSha="33".repeat(32);check(CarUpdate.need(z,r,k)&&!CarUpdate.need(z,r),"only My Apps new: another bundle to fetch");
        check(r.hubSha.equals(CarUpdate.Rel.load(r.save()).hubSha),"kept with the release info");r.hubSha=null;check(CarUpdate.Rel.load(r.save()).hubSha==null,"an older phone's info: none");
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");BtUpdate.hubName=null;BtUpdate.hubSha=null;BtUpdate.hubFile=null;
    }
    static String head(){return "I30USB1\nrelease=v1.29.6\nproduct=pd_kr\nsdk=17\nsigner="+signer+"\n";}
    static String line(String pkg,int code,File apk,String file,String name)throws Exception{return "app="+pkg+","+code+","+apk.length()+","+BtUpdate.sha256(apk)+","+file+","+name+"\n";}
    static File hubZip(File tmp,String name,java.security.PrivateKey key,String l1,String l2,File dash,File hub)throws Exception{
        byte[] m=(head()+l1+l2).getBytes("US-ASCII");File zip=new File(tmp,name);
        try(java.util.zip.ZipOutputStream z=new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(zip))){
            Object[] e={"manifest.txt",m,"manifest.sig",sign(key,m),"dashboard.apk",Files.readAllBytes(dash.toPath()),"hub.apk",Files.readAllBytes(hub.toPath())};
            for(int i=0;i<e.length;i+=2){z.putNextEntry(new java.util.zip.ZipEntry("i30-update/"+e[i]));z.write((byte[])e[i+1]);}}
        return zip;}
    static String waitState(String want)throws Exception{for(int i=0;i<400;i++){String s=BtUpdate.state();if(s.equals(want))return s;Thread.sleep(10);}return BtUpdate.state();}

    /** What a tap (next, over) and 미리 보내기 (presend) send: the car's state × what the phone has kept (12-23). The phone app
     *  started again: the same, only the status line and the shelf count. Car on v1.0.0; A v1.1.0 part-sent or parked, B v1.2.0. */
    static void whatGoes(){
        CarUpdate.Kept A=kept("v1.1.0",6,0,"a1"),B=kept("v1.2.0",6,0,"b2"),T=kept("test-1223-0a1b2c3d",6,9,"c3"),old=kept("v0.9.0",6,0,"d4");
        CarUpdate.Kept[][] shelves={{A},{B},{B,A},{T},{T,B},{},{old},{old,A}};   // same, later, later + the one being sent, other channel only, both, none (또는 손상: dropped), older than the car
        // per shelf, 정식 chosen: next(recv A) · presend(recv A) · next(other states) = presend(idle, done)
        CarUpdate.Kept[] go={A,B,A,null,B,null,old,A},bg={null,B,null,null,B,null,null,null},fresh={A,B,B,null,B,null,old,old};
        for(int i=0;i<shelves.length;i++){java.util.List<CarUpdate.Kept> s=java.util.Arrays.asList(shelves[i]);
            for(String u:new String[]{null,"idle","recv","check","park","ask","install","done","fail"}){Map<String,String> c=new java.util.HashMap<String,String>();
                c.put("app","v1.0.0");c.put("code","6");c.put("apk","00");if(u!=null)c.put("up",u);
                boolean recv="recv".equals(u),held=u!=null&&(u.equals("check")||u.equals("park")||u.equals("ask")||u.equals("install"));
                if(recv)c.put("sha",A.apkSha);if(held)c.put("name","v1.1.0");
                CarUpdate.Kept n=CarUpdate.next(c,s,"stable"),p=CarUpdate.presend(c,s,"stable",null,null);String at="shelf "+i+", car "+u+": ";
                check(n==(recv?go[i]:fresh[i]),at+"a tap sends "+(n==null?null:n.name));
                check(p==(held?null:recv?bg[i]:fresh[i]==old?null:fresh[i]),at+"by itself "+(p==null?null:p.name));
                check(CarUpdate.resumes(c,n)==(recv&&n==A),at+"다시 보내기 only for what the car has part of");
                if(p!=null){check(CarUpdate.presend(c,s,"stable",CarUpdate.refused("e5".repeat(32),p.apkSha),null)==null,at+"취소: not by itself again");
                    check((CarUpdate.presend(c,s,"stable",null,p.apkSha)==null)=="fail".equals(u),at+"refused by the car: once");}
                for(CarUpdate.Kept k:shelves[i]){boolean o=CarUpdate.over(c,k);
                    check(o==(k==A&&("park".equals(u)||"ask".equals(u))||(k==B||k==T)&&"park".equals(u)),at+"over the parked v1.1.0: "+k.name+" "+o);}}}
        Map<String,String> c=new java.util.HashMap<String,String>();c.put("up","recv");c.put("sha",A.apkSha);c.put("code","6");
        c.put("app","v1.1.0");java.util.List<CarUpdate.Kept> two=java.util.Arrays.asList(B,A);
        check(CarUpdate.next(c,two,"stable")==B&&CarUpdate.presend(c,two,"stable",null,null)==B,"the car came by A another way, its part left: B");
        c.put("app","v1.0.0");check(CarUpdate.next(c,java.util.Arrays.asList(T,A),"test")==T,"정식 cut, 테스트 chosen: the 테스트 one");
        c.put("up","park");c.put("name","v1.3.0");check(!CarUpdate.over(c,B),"a later one parked: not replaced by an older");
        check(CarUpdate.presend(null,two,"stable",null,null)==null&&CarUpdate.next(null,two,"stable")==B,"no car: shown, not sent");
        String no=null;for(int i=0;i<6;i++)no=CarUpdate.refused(no,(""+i).repeat(64));
        check(no.length()==259&&no.startsWith("5".repeat(64))&&no.contains("2".repeat(64))&&!no.contains("1".repeat(64))&&CarUpdate.refused(no,"3".repeat(64)).equals(no),"the last four 취소: "+no.length());
    }

    public static void main(String[] a)throws Exception{
        // base64 both ways, every tail length
        java.util.Random r=new java.util.Random(5);
        for(int n=0;n<40;n++){byte[] d=new byte[n];r.nextBytes(d);String e=BtUpdate.b64(d,0,n);
            check(e.equals(java.util.Base64.getEncoder().encodeToString(d)),"b64 "+n);check(java.util.Arrays.equals(BtUpdate.unb64(e),d),"unb64 "+n);}
        check(BtUpdate.unb64("abc")==null&&BtUpdate.unb64("ab!d")==null&&BtUpdate.unb64("a=bc")==null,"not base64: null");

        KeyPairGenerator g=KeyPairGenerator.getInstance("RSA");g.initialize(2048);kp=g.generateKeyPair();other=g.generateKeyPair();
        File tmp=Files.createTempDirectory("btup").toFile(),dir=new File(tmp,"car");carDir=dir;
        File apk=signedApk(tmp,"ours","pass123"),theirs=signedApk(tmp,"theirs","pass456");
        signer=certSha(apk);
        BtUpdate.out=new BtUpdate.Log(){public void i(String s){synchronized(logs){logs.add(s);}}};
        BtUpdate.appName=installedName;BtUpdate.appCode=installed;BtUpdate.appSha="11".repeat(32);
        BtUpdate.init(dir,CAR);
        check(BtUpdate.status().startsWith("{\"up\":\"idle\"")&&BtUpdate.status().contains("\"app\":\"v1.29.5\",\"code\":6,\"apk\":\""+"11".repeat(32)),"status: idle, this app's build: "+BtUpdate.status());

        // 1. a cut link, then the same file again: resumes from what the car has, ends checked
        CarUpdate.Bundle b=bundle(apk,"v1.29.6",6,kp.getPrivate(),signer);
        CarUpdate phone=new CarUpdate(new CarUpdate.Log(){public void i(String s){synchronized(logs){logs.add(s);}}});
        boolean cut=false;try{phone.send(new Wire(phone,8),b,10000);}catch(IOException e){cut=e.getMessage().equals("link cut");}
        check(cut&&BtUpdate.state().equals("recv"),"cut mid-way: "+BtUpdate.state());
        long part=new File(dir,BtUpdate.PART).length();check(part>0&&part<b.size&&part%CarUpdate.PART==0,"the car kept whole parts: "+part);
        BtUpdate.init(dir,CAR);check(BtUpdate.status().contains("\"have\":"+part),"after a restart the car still knows how far: "+BtUpdate.status());
        String end=phone.send(new Wire(phone,-1),b,10000);
        check(end.equals("park")&&BtUpdate.name().equals("v1.29.6"),"checked, waits for 정차: "+end);
        synchronized(logs){check(logs.contains("BTUP resume at "+part+" of "+b.size),"resumed at the car's have: "+logs);}
        check(logNum("BTUP got ","got ")==b.size-part&&logNum("BTUP got ","sent ")==b.size-part&&noteKB()==(b.size-part)/1024,"resumed: both logs count this connection's bytes, not the job's (12-18): "+logNum("BTUP got ","sent ")+" "+noteKB());
        check(BtUpdate.sha256(new File(dir,"dashboard.apk")).equals(b.sha),"the car's file is the APK");
        check(BtUpdate.command("{\"cmd\":\"up\",\"a\":\"begin\",\"sha\":\""+b.sha+"\",\"size\":"+b.size+",\"man\":\"\",\"sig\":\"\"}").startsWith("{\"up\":\"park\""),"the same file again: where it stands");
        BtUpdate.to("ask");BtUpdate.to("install");BtUpdate.result(true,"v1.29.6");
        String result=BtUpdate.status();   // its line also goes to the phone through the wires' pumps, whenever they get to it
        BtUpdate.init(dir,CAR);check(BtUpdate.status().startsWith("{\"up\":\"done\",\"name\":\"v1.29.6\"")&&!new File(dir,"dashboard.apk").exists(),"the result survives a restart, the files go: "+BtUpdate.status());

        // 1a. 취소 mid-send, then 다시 보내기 (owner 12-19: it did not go on): the car's answers to begin / part name no sha, only its
        //     status line (once a connection) does; the card's car (CarUpdateUi.line: CarUpdate.merge) still names this build, so
        //     다시 보내기 (CarUpdateUi.again) finds it and the car goes on from where it has it (was: 저장된 버전 없음)
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");   // section 1's result gone: a fresh send
        {final CarUpdate ph=phone;final int[] parts={0};final List<Map<String,String>> seen=new ArrayList<Map<String,String>>();
            Frame st=new Frame();st.feed(BtUpdate.status());seen.add(CarUpdate.merge(st.fields,null,null));   // the line at connect
            CarUpdate.Link cl=new CarUpdate.Link(){public void send(String l)throws IOException{
                if(ph.stop)throw new IOException("중지됨");   // CarUpdateUi.push's link
                ph.stateLine(System.currentTimeMillis());
                String r=CarOutlet.command(l);
                if(r!=null){Frame f=new Frame();f.feed(r);if(f.kind==Frame.UP){seen.add(CarUpdate.merge(f.fields,seen.get(seen.size()-1),ph.lastSha));ph.line(f.fields);}}
                if(l.contains("\"a\":\"part\"")&&++parts[0]==5)ph.stop=true;}};   // 취소 tapped after the 5th part
            boolean stopped=false;try{phone.send(cl,b,10000);}catch(IOException e){stopped=e.getMessage().equals("중지됨");}
            Map<String,String> car=seen.get(seen.size()-1);long have=new File(dir,BtUpdate.PART).length();
            check(stopped&&BtUpdate.state().equals("recv")&&have==5L*CarUpdate.PART,"취소: the car keeps the parts it has: "+have);
            Frame la=new Frame();la.feed("{\"up\":\"recv\",\"have\":"+have+",\"size\":"+b.size+"}");
            check(CarUpdate.merge(la.fields,null,null).get("sha")==null,"the car's answer itself names no sha");
            check("recv".equals(car.get("up"))&&b.sha.equals(car.get("sha"))&&CarUpdate.num(car,"have")==have&&car.get("app")!=null,"취소: the card's car still names this build: "+car);
            phone.stop=false;
            String e1=phone.send(new Wire(phone,-1),b,10000);
            synchronized(logs){check(e1.equals("park")&&logs.contains("BTUP resume at "+have+" of "+b.size),"다시 보내기 after 취소: on from the car's "+have+": "+e1);}
            check(BtUpdate.sha256(new File(dir,"dashboard.apk")).equals(b.sha),"취소 then 다시 보내기: the car's file is the APK");}
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");   // parked: gone, 1b sends fresh

        // 1a2. A cut mid-send, B fetched meanwhile and A pruned (owner 12-23: 다시 보내기 said 저장된 버전 없음, every time, also after
        //      the car's app started again): what goes is B, whole, and the car installs B
        {CarUpdate.Bundle nb=bundle(signedApk(tmp,"ours","pass123","b-later",0),"v1.29.7",6,kp.getPrivate(),signer);
            try{phone.send(new Wire(phone,6),b,10000);check(false,"A was to be cut");}catch(IOException e){/* cut */}
            BtUpdate.init(dir,CAR);Frame st=new Frame();st.feed(BtUpdate.status());Map<String,String> car=CarUpdate.merge(st.fields,null,null);
            java.util.List<CarUpdate.Kept> shelf=new ArrayList<CarUpdate.Kept>();CarUpdate.Kept ka=kept(b.name,6,0,"0a"),kb=kept(nb.name,6,0,"0b");ka.apkSha=b.sha;kb.apkSha=nb.sha;
            CarUpdate.put(shelf,ka,null);check(CarUpdate.next(car,shelf,"stable")==ka&&CarUpdate.resumes(car,ka),"A still here: on with A");
            CarUpdate.put(shelf,kb,null);check(shelf.size()==1&&!car.get("sha").equals(kb.apkSha),"B fetched: A gone, the car names A");
            check(CarUpdate.next(car,shelf,"stable")==kb&&!CarUpdate.resumes(car,kb),"다시 보내기 → B from the start");
            check(CarUpdate.presend(car,shelf,"stable",b.sha,b.sha)==kb,"미리 보내기 too, A 취소 or not");
            String e2=phone.send(new Wire(phone,-1),nb,10000);
            check(e2.equals("park")&&BtUpdate.name().equals("v1.29.7")&&BtUpdate.sha256(new File(dir,"dashboard.apk")).equals(nb.sha),"the car has B: "+e2);}
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        whatGoes();

        // 1b. 바뀐 부분만 (owner 12-17): the car's installed APK (the base) is the new one with bytes moved and one changed; only
        //     what it lacks goes, the car copies the rest and the same end checks it (sha256, signatures)
        byte[] nb=Files.readAllBytes(apk.toPath()),ins=new byte[5000];new java.util.Random(9).nextBytes(ins);
        byte[] bb=new byte[nb.length+ins.length];System.arraycopy(nb,0,bb,0,30000);System.arraycopy(ins,0,bb,30000,ins.length);System.arraycopy(nb,30000,bb,35000,nb.length-30000);
        bb[35000+70000-30000]^=1;   // new byte 70000, moved by the insert
        File baseApk=new File(tmp,"base.apk");Files.write(baseApk.toPath(),bb);
        BtUpdate.appFile=baseApk;BtUpdate.appSha=BtUpdate.sha256(baseApk);
        check(BtUpdate.status().contains("\"delta\":1"),"the car says it takes 바뀐 부분만: "+BtUpdate.status());
        Frame sf=new Frame();sf.feed(BtUpdate.status());check("1".equals(sf.fields.get("delta")),"the phone reads it");
        List<String> said=new ArrayList<String>();
        String dEnd=phone.send(lines(said,new Wire(phone,-1)),b,10000,true);
        check(dEnd.equals("park")&&BtUpdate.sha256(new File(dir,"dashboard.apk")).equals(b.sha),"delta: rebuilt byte for byte, checked: "+dEnd);
        long sentB=logNum("BTUP part done ","sent "),copiedB=logNum("BTUP part done ","copied ");
        check(phone.delta&&copiedB>=b.size-4*BtUpdate.BS&&sentB+copiedB==b.size&&sentB<4*BtUpdate.BS,"delta: only the changed block goes: sent "+sentB+", copied "+copiedB+" of "+b.size);
        check(phone.size==sentB&&count(said,"\"a\":\"copy\"")>0&&count(said,"\"a\":\"sums\"")==1,"delta: the screen counts what is sent: "+phone.size);
        check(logNum("BTUP got ","copied ")==copiedB&&logNum("BTUP got ","sent ")==sentB,"the car's log: sent, copied, ms");
        check(noteKB()==sentB/1024,"delta: the phone's note says what it sent, not the file (12-18: 8707 KB for 1296): "+noteKB());
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        // the match itself: a moved block found, the runs rebuild the file
        java.util.List<long[]> runs=BtUpdate.match(nb,BtUpdate.sums(baseApk,BtUpdate.BS),BtUpdate.BS);
        java.io.ByteArrayOutputStream rb=new java.io.ByteArrayOutputStream();for(long[] x:runs)if(x[1]<0)rb.write(nb,(int)x[0],(int)x[2]);else rb.write(bb,(int)x[1],(int)x[2]);
        check(java.util.Arrays.equals(rb.toByteArray(),nb),"match: the runs make the new file");
        // 1c. an older car (no "delta" in its state): whole, no sums asked
        sf.feed(BtUpdate.status().replace(",\"delta\":1",""));
        said.clear();String oEnd=phone.send(lines(said,new Wire(phone,-1)),b,10000,"1".equals(sf.fields.get("delta")));
        check(oEnd.equals("park")&&!phone.delta&&count(said,"\"a\":\"sums\"")==0&&count(said,"\"a\":\"copy\"")==0&&logNum("BTUP part done ","copied ")==0,"older car: whole");
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        // 1d. an older phone (begin, parts, end only) to this car: whole, as before
        said.clear();oEnd=phone.send(lines(said,new Wire(phone,-1)),b,10000);
        check(oEnd.equals("park")&&count(said,"\"a\":\"sums\"")==0&&BtUpdate.sha256(new File(dir,"dashboard.apk")).equals(b.sha),"older phone: whole");
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        // 1e. the base: unreadable (sums err) or another than the one matched against (copy refused): whole at once
        BtUpdate.appFile=null;said.clear();oEnd=phone.send(lines(said,new Wire(phone,-1)),b,10000,true);
        check(oEnd.equals("park")&&!phone.delta&&count(said,"\"a\":\"copy\"")==0,"no base: whole");
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");BtUpdate.appFile=baseApk;
        // 1e1. the car app just started, its APK still being hashed (selfBusy, 12-19 실차: 기준 파일 없음 → whole 8.9 MB): sums
        //      waits for it, a delta all the same; status() (the outlet's writer) does not wait meanwhile
        {final String sha0=BtUpdate.appSha;BtUpdate.appFile=null;BtUpdate.appSha=null;BtUpdate.selfBusy=true;
            new Thread(){public void run(){try{Thread.sleep(400);}catch(InterruptedException e){return;}BtUpdate.appSha=sha0;BtUpdate.appFile=baseApk;BtUpdate.selfBusy=false;}}.start();
            final long[] stAt={0};Thread sw=new Thread(){public void run(){try{Thread.sleep(150);}catch(InterruptedException e){return;}long t=System.currentTimeMillis();BtUpdate.status();stAt[0]=System.currentTimeMillis()-t;}};sw.start();
            said.clear();oEnd=phone.send(lines(said,new Wire(phone,-1)),b,10000,true);sw.join();
            check(oEnd.equals("park")&&phone.delta&&count(said,"\"a\":\"copy\"")>0,"just started: sums waited for the hash, a delta: "+oEnd);
            check(stAt[0]<100,"status() did not wait meanwhile: "+stAt[0]+" ms");
            BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");}
        final String baseSha=BtUpdate.appSha;
        oEnd=phone.send(new CarUpdate.Link(){Wire w=new Wire(phone,-1);public void send(String l)throws IOException{if(l.contains("\"a\":\"copy\""))BtUpdate.appSha="22".repeat(32);w.send(l);}},b,10000,true);
        BtUpdate.appSha=baseSha;
        synchronized(logs){check(oEnd.equals("park")&&logs.contains("BTUP refused: "+BtUpdate.BASE_BAD)&&logs.contains("BTUP delta refused ("+BtUpdate.BASE_BAD+"): whole")&&BtUpdate.sha256(new File(dir,"dashboard.apk")).equals(b.sha),"another base: refused, then whole: "+oEnd);}
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        // 1e2. the same over a link whose answers come late (Bluetooth): the lines already in the air when the copy is refused
        //      come back refused too, after the whole send began; they must not end it (12-18)
        final java.util.concurrent.ExecutorService air=java.util.concurrent.Executors.newSingleThreadExecutor(r2->{Thread th=new Thread(r2);th.setDaemon(true);return th;});final Wire aw=new Wire(phone,-1);
        CarUpdate.deltaFails=0;int refusedAt=count(logs,"BTUP refused: "+BtUpdate.BASE_BAD);
        oEnd=phone.send(new CarUpdate.Link(){public void send(final String l){if(l.contains("\"a\":\"copy\""))BtUpdate.appSha="22".repeat(32);
            air.execute(new Runnable(){public void run(){try{Thread.sleep(20);aw.send(l);}catch(Exception e){/* none */}}});}},b,10000,true);
        BtUpdate.appSha=baseSha;air.shutdown();
        check(oEnd.equals("park")&&count(logs,"BTUP refused: "+BtUpdate.BASE_BAD)==refusedAt+1&&BtUpdate.sha256(new File(dir,"dashboard.apk")).equals(b.sha),"late answers: refused once, then whole: "+oEnd);
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        // 1f. a cut link mid-delta: on from the car's have, still delta
        CarUpdate.deltaFails=0;   // 1e's refusal counted one
        cut=false;try{phone.send(new Wire(phone,4),b,10000,true);}catch(IOException e){cut=e.getMessage().equals("link cut");}
        long dHave=new File(dir,BtUpdate.PART).length();
        check(cut&&BtUpdate.state().equals("recv")&&dHave>0&&dHave<b.size&&CarUpdate.deltaFails==1,"delta cut mid-way: "+BtUpdate.state()+" "+dHave);
        said.clear();oEnd=phone.send(lines(said,new Wire(phone,-1)),b,10000,true);
        synchronized(logs){check(oEnd.equals("park")&&phone.delta&&logs.contains("BTUP resume at "+dHave+" of "+b.size)&&CarUpdate.deltaFails==0&&BtUpdate.sha256(new File(dir,"dashboard.apk")).equals(b.sha),"delta resumed at the car's have: "+oEnd);}
        {long ds=logNum("BTUP part done ","sent ");check(logNum("BTUP got ","got ")==b.size-dHave&&logNum("BTUP got ","sent ")==ds&&noteKB()==ds/1024,"delta resumed: the logs count this connection's bytes: "+ds+" "+logNum("BTUP got ","sent ")+" "+noteKB());}
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        // 1g. the rebuilt APK wrong (the base changed under its sums): the car refuses it at the sha256, nothing to install; then whole
        byte[] bad2=bb.clone();bad2[100]^=1;Files.write(baseApk.toPath(),bad2);
        int checkedAt=count(logs,"BTUP checked: ");
        oEnd=phone.send(new Wire(phone,-1),b,10000,true);
        synchronized(logs){check(logs.contains("BTUP refused: sha256 다름")&&logs.contains("BTUP delta refused (sha256 다름): whole"),"rebuilt sha256 wrong: refused, not installed");}
        check(oEnd.equals("park")&&count(logs,"BTUP checked: ")==checkedAt+1&&BtUpdate.sha256(new File(dir,"dashboard.apk")).equals(b.sha),"then the whole APK, checked once");
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");Files.write(baseApk.toPath(),bb);
        // 1h. the delta failed DELTA_TRIES times in a row: whole
        CarUpdate.deltaFails=CarUpdate.DELTA_TRIES;said.clear();oEnd=phone.send(lines(said,new Wire(phone,-1)),b,10000,true);
        check(oEnd.equals("park")&&count(said,"\"a\":\"sums\"")==0,"failed twice: whole");
        CarUpdate.deltaFails=0;BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        BtUpdate.appFile=null;BtUpdate.appSha="11".repeat(32);

        // 1i. 바이너리 조각 (owner 12-20): a car that says "bin":1 takes a part as a line and its raw bytes, through its own reader
        //     (CarOutlet.commands, BinWire); a group's parts unanswered but its last ("k":0 on the others)
        check(BtUpdate.status().contains("\"bin\":1"),"the car says it takes bin parts: "+BtUpdate.status());
        {Frame bf=new Frame();bf.feed(BtUpdate.status());Map<String,String> was=CarUpdate.merge(bf.fields,null,null);
            Frame rf=new Frame();rf.feed("{\"up\":\"recv\",\"have\":0,\"size\":9}");check("1".equals(CarUpdate.merge(rf.fields,was,null).get("bin")),"merge keeps bin from the state line: "+was+" -> "+CarUpdate.merge(rf.fields,was,null));}
        int bp=CarUpdate.BIN_PART,bg=CarUpdate.BIN_GROUP;CarUpdate.BIN_PART=4096;CarUpdate.BIN_GROUP=3;phone.carBin=true;
        {BinWire bw=new BinWire(phone);bw.cut=5;cut=false;try{phone.send(bw,b,10000);}catch(IOException e){cut=e.getMessage().equals("link cut");}
            long bh=new File(dir,BtUpdate.PART).length();
            check(cut&&BtUpdate.state().equals("recv")&&bh==5*4096,"bin: cut after 5 parts, the car has them all (the unanswered too): "+bh);
            check(count(bw.lines,"\"a\":\"part\"")==0&&count(bw.heads,"\"k\":0")==bw.heads.size()-1,"bin: no base64 part, only a group's last answered: "+bw.heads);
            bw=new BinWire(phone);String e2=phone.send(bw,b,10000);
            synchronized(logs){check(e2.equals("park")&&logs.contains("BTUP resume at "+bh+" of "+b.size)&&BtUpdate.sha256(new File(dir,"dashboard.apk")).equals(b.sha),"bin: resumed from the car's have, checked: "+e2);}
            int groups=(int)((b.size-bh+3*4096-1)/(3*4096));
            check(bw.answers==groups&&bw.heads.size()==(int)((b.size-bh+4095)/4096),"bin: one answer a group: "+bw.answers+" for "+bw.heads.size()+" parts");
            check(noteKB()==(b.size-bh)/1024,"bin: the note counts this send's bytes: "+noteKB());}
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        {BinWire bw=new BinWire(phone);bw.lost=2;long t1=System.currentTimeMillis();String why=null;   // the link closed mid-send (12-20 실측: its answers were waited for 15 s while the car was back)
            try{phone.send(bw,b,10000);}catch(IOException e){why=e.getMessage();}
            check("연결 끊김".equals(why)&&System.currentTimeMillis()-t1<3000,"bin: a gone link ends the wait at once: "+why+" in "+(System.currentTimeMillis()-t1)+" ms");}
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        {BinWire bw=new BinWire(phone);bw.drop=4;String e2=phone.send(bw,b,10000);   // a part lost on the way: the group's answer says where the car is
            check(e2.equals("park")&&BtUpdate.sha256(new File(dir,"dashboard.apk")).equals(b.sha)&&bw.heads.size()>(int)((b.size+4095)/4096),"bin: a lost part sent again from the car's have: "+e2+", "+bw.heads.size()+" parts");}
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        BtUpdate.appFile=baseApk;BtUpdate.appSha=BtUpdate.sha256(baseApk);
        {BinWire bw=new BinWire(phone);String e2=phone.send(bw,b,10000,true);
            check(e2.equals("park")&&phone.delta&&count(bw.lines,"\"a\":\"copy\"")>0&&bw.heads.size()>0&&BtUpdate.sha256(new File(dir,"dashboard.apk")).equals(b.sha),"bin + 바뀐 부분만: copies and raw parts rebuild it: "+e2);}
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");BtUpdate.appFile=null;BtUpdate.appSha="11".repeat(32);
        phone.carBin=false;   // an older car (no "bin" in its state): base64 parts on a link that could carry bin
        {BinWire bw=new BinWire(phone);String e2=phone.send(bw,b,10000);
            check(e2.equals("park")&&bw.heads.isEmpty()&&count(bw.lines,"\"a\":\"part\"")>0,"older car: base64 parts");}
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        phone.carBin=true;   // an older phone (a plain line link) to this car: base64 parts, as before
        {List<String> l2=new ArrayList<String>();String e2=phone.send(lines(l2,new Wire(phone,-1)),b,10000);
            check(e2.equals("park")&&count(l2,"\"a\":\"part\"")>0&&BtUpdate.sha256(new File(dir,"dashboard.apk")).equals(b.sha),"older phone: base64 parts");}
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        CarUpdate.binOff=true;   // adb "btup json": base64 to a bin car
        {BinWire bw=new BinWire(phone);String e2=phone.send(bw,b,10000);check(e2.equals("park")&&bw.heads.isEmpty(),"btup json: base64 parts");}
        CarUpdate.binOff=false;phone.carBin=false;CarUpdate.BIN_PART=bp;CarUpdate.BIN_GROUP=bg;
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        // the reader: raw bytes that look like lines (a newline, a command, not UTF-8) are a part's, the lines around them read
        {java.io.ByteArrayOutputStream raw=new java.io.ByteArrayOutputStream(),ans=new java.io.ByteArrayOutputStream();
            byte[] junk=("x\n{\"cmd\":\"ping\",\"t\":9}\n\r").getBytes("UTF-8");byte[] pay=new byte[junk.length+2];System.arraycopy(junk,0,pay,0,junk.length);pay[junk.length]=(byte)0xff;pay[junk.length+1]=(byte)0xc3;
            raw.write("{\"cmd\":\"ping\",\"t\":1}\n".getBytes("UTF-8"));raw.write((BtUpdate.BIN_HEAD+"\"o\":0,\"n\":"+pay.length+"}\n").getBytes("UTF-8"));raw.write(pay);
            raw.write("{\"cmd\":\"ping\",\"t\":2}\n".getBytes("UTF-8"));
            CarOutlet.commands(new java.io.ByteArrayInputStream(raw.toByteArray()),ans);String[] got=ans.toString("UTF-8").split("\n");
            check(got.length==3&&got[0].equals("{\"pong\":1}")&&got[1].startsWith("{\"up\":\"idle\"")&&got[2].equals("{\"pong\":2}"),"reader: the part's bytes are not lines: "+java.util.Arrays.toString(got));
            for(String h:new String[]{BtUpdate.BIN_HEAD+"\"o\":0,\"n\":"+(BtUpdate.MAX_BIN+1)+"}",BtUpdate.BIN_HEAD+"\"o\":0}",BtUpdate.BIN_HEAD+"\"o\":0,\"n\":0}"}){
                boolean closed=false;try{CarOutlet.commands(new java.io.ByteArrayInputStream((h+"\nabc\n").getBytes("UTF-8")),ans);}catch(IOException e){closed=e.getMessage().startsWith("bin");}
                check(closed,"reader: a bin line it cannot follow closes the link: "+h);}
            check(BtUpdate.binLen("{\"cmd\":\"navsearch\",\"q\":\"{\\\"cmd\\\":\\\"up\\\",\\\"a\\\":\\\"bin\\\",\"}")==-1,"reader: bin only at a line's start");
            boolean cutBin=false;try{CarOutlet.commands(new java.io.ByteArrayInputStream((BtUpdate.BIN_HEAD+"\"o\":0,\"n\":10}\nabc").getBytes("UTF-8")),ans);}catch(IOException e){cutBin=true;}
            check(cutBin,"reader: a part cut short ends the link");}

        // 2. refusals: each reaches the phone with its reason, nothing is left on the car. The first one with the result's line
        // reaching the phone just before the car's answer to begin (a busy PC, or the result arriving as the owner sends again):
        // the phone skips it, not "not refused: done" (BtUpdateTest failed 4 of 12 here before 12-09)
        Wire behind=new Wire(phone,-1);behind.early=result;
        String why=refused(behind,phone,bundle(apk,"v1.29.6",6,other.getPrivate(),signer));check(why.contains("signature"),"manifest signed with another key: "+why);
        why=refused(phone,bundle(apk,"v1.29.6",5,kp.getPrivate(),signer));check(why.equals("낮은 버전"),"lower versionCode: "+why);
        why=refused(phone,bundle(apk,"v1.29.5",6,kp.getPrivate(),signer));check(why.startsWith("이미 같은 버전"),"the same build: "+why);
        why=refused(phone,bundle(apk,"v1.29.6",6,kp.getPrivate(),"ab".repeat(32)));check(why.contains("signed differently"),"another certificate than the installed app's: "+why);
        why=refused(phone,bundle(theirs,"v1.29.6",6,kp.getPrivate(),signer));check(why.contains("APK signer"),"an APK signed by someone else, listed in a good manifest: "+why);
        free=1000;why=refused(phone,b);free=Long.MAX_VALUE;check(why.equals("저장 공간 부족"),"no space: "+why);
        CarUpdate.Bundle bad=bundle(apk,"v1.29.6",6,kp.getPrivate(),signer);bad.sha="00".repeat(32);
        why=refused(phone,bad);check(why.equals("서명 정보와 다른 파일"),"a file the manifest does not name: "+why);

        // 2a. the wrong file under the same versionCode (owner 12-09): the car has a test build, an older test or the same one comes
        installedName=BtUpdate.appName="test-1209-2d37e430";BtUpdate.appBuilt=T+15*3600;
        File early=signedApk(tmp,"ours","pass123","early",T+9*3600),late=signedApk(tmp,"ours","pass123","late",T+20*3600),undated=signedApk(tmp,"ours","pass123","undated",0);
        check(BtUpdate.status().contains("\"app\":\"test-1209-2d37e430\",\"code\":6,\"apk\":\""+"11".repeat(32)+"\",\"built\":"+(T+15*3600)),"the car says its commit time: "+BtUpdate.status());
        CarUpdate.Bundle old=bundle(undated,"test-1201-0123abcd",6,kp.getPrivate(),signer);
        int seen;synchronized(logs){seen=logs.size();}   // only this attempt's lines: undated.apk can be as long as the APK sent above (the signature block deflates to a few bytes more or less each run)
        why=refused(phone,old);check(why.equals("차보다 이전 버전"),"an older test build (by its name): "+why);
        synchronized(logs){check(!logs.subList(seen,logs.size()).contains("BTUP begin "+old.size+" B"),"refused before any part");}
        CarUpdate.Bundle sameDay=bundle(early,"test-1209-8669809d",6,kp.getPrivate(),signer);
        why=refused(phone,sameDay);check(why.equals("차보다 이전 버전"),"an older test build of the same day (by its commit time, once the car has the file): "+why);
        why=refused(phone,bundle(late,"test-1209-2d37e430",6,kp.getPrivate(),signer));check(why.equals("이미 같은 버전 test-1209-2d37e430"),"the same build: "+why);
        why=refused(phone,bundle(early,"v1.29.6",6,kp.getPrivate(),signer));check(why.equals("차보다 이전 버전"),"an older release onto a test build: "+why);
        // the phone asks the same rule with what the car said of itself, before it sends anything
        java.util.Map<String,String> car=new java.util.HashMap<String,String>();
        check("차에서 받을 수 없음".equals(CarUpdate.refuse(null,sameDay))&&"차에서 받을 수 없음".equals(CarUpdate.refuse(car,sameDay)),"a car that says nothing of itself");
        car.put("app","test-1209-2d37e430");car.put("code","6");car.put("apk","11".repeat(32));car.put("built",Long.toString(T+15*3600));
        check("차보다 이전 버전".equals(CarUpdate.refuse(car,old))&&"차보다 이전 버전".equals(CarUpdate.refuse(car,sameDay)),"the phone: an older test build, by name and by commit time");
        check("이미 같은 버전 test-1209-2d37e430".equals(CarUpdate.refuse(car,bundle(late,"test-1209-2d37e430",6,kp.getPrivate(),signer))),"the phone: the same build");
        check("낮은 버전".equals(CarUpdate.refuse(car,bundle(late,"test-1210-89abcdef",5,kp.getPrivate(),signer))),"the phone: a lower versionCode");
        CarUpdate.Bundle next=bundle(late,"test-1209-fedcba98",6,kp.getPrivate(),signer);
        check(CarUpdate.refuse(car,next)==null,"the phone: a newer test build of the same day goes");
        car.put("apk",next.sha);check("이미 같은 버전 test-1209-fedcba98".equals(CarUpdate.refuse(car,next)),"the phone: the very APK the car has");
        String went=phone.send(new Wire(phone,-1),next,10000);check(went.equals("park")&&BtUpdate.name().equals("test-1209-fedcba98"),"the newer one: taken, checked, waits for 정차: "+went);
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        installedName=BtUpdate.appName="v1.29.5";BtUpdate.appBuilt=0;
        why=refused(phone,bundle(early,"v1.29.4",6,kp.getPrivate(),signer));check(why.equals("차보다 이전 버전"),"an older release onto a release: "+why);
        went=phone.send(new Wire(phone,-1),bundle(early,"test-1201-0123abcd",6,kp.getPrivate(),signer),10000);check(went.equals("park"),"a test build onto a release: never held back: "+went);
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");

        // 2b. an APK without the signed manifest (owner 12-09: bundles only): refused before any part, even with our certificate
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        CarUpdate.Bundle bare=bundle(apk,"v1.29.6",6,kp.getPrivate(),signer);bare.man=null;bare.sig=null;
        why=refused(phone,bare);check(why.equals("서명 정보 없음 · 업데이트 zip 파일만 가능")&&!new File(dir,"dashboard.apk").exists(),"APK without its manifest: "+why);
        // 3. a changed byte on the way (the end sha256 catches what the parts did not)
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");
        CarUpdate.Bundle tamper=bundle(apk,"v1.29.6",6,kp.getPrivate(),signer);File copy=new File(tmp,"copy.apk");Files.copy(apk.toPath(),copy.toPath());
        byte[] c=Files.readAllBytes(copy.toPath());c[c.length/2]^=1;Files.write(copy.toPath(),c);tamper.apk=copy;
        why=refused(phone,tamper);check(why.equals("sha256 다름"),"changed on the way: "+why);

        // 4. the speed test: 1 MB each way, numbers into the car's log
        String sp=phone.probe(new Wire(phone,-1));
        check(sp.matches("↑[0-9]+ ↓[0-9]+ KB/s"),"probe: "+sp);
        synchronized(logs){boolean up=false,note=false;for(String l:logs){up|=l.startsWith("BTUP probe up 1024 KB in ");note|=l.startsWith("BTUP phone: 1 MB up ");}check(up&&note,"car log has the speed: "+logs);}
        // 4b. 취소 at the last part (owner 12-10): stop + this thread interrupted, the car's answer to it still on the way. The car
        //     keeps no file of it; the next test skips that late answer (its ask first), a whole 1 MB up again.
        String[] carFiles=dir.list();int upsAt=ups();
        final java.util.List<String> lateAns=new java.util.ArrayList<String>();final CarUpdate ph=phone;
        boolean canceled=false;
        try{phone.probe(new CarUpdate.Link(){public void send(String l)throws IOException{if(ph.stop)throw new IOException("중지됨");
            String r=CarOutlet.command(l);if(r==null)return;
            if(l.contains("\"a\":\"probe\"")&&jnum(l,"o")+jnum(l,"n")==CarUpdate.PROBE){lateAns.add(r);ph.stop=true;Thread.currentThread().interrupt();return;}   // 취소 tapped as the last part goes
            Frame f=new Frame();f.feed(r);if(f.kind==Frame.UP)ph.line(f.fields);}});}
        catch(InterruptedException e){canceled=true;}
        check(canceled&&!Thread.interrupted()&&lateAns.size()==1&&lateAns.get(0).contains("\"have\":"+CarUpdate.PROBE),"취소: stops at once, the car's answer still on its way: "+lateAns);
        check(java.util.Arrays.equals(dir.list(),carFiles),"취소: nothing left on the car: "+java.util.Arrays.toString(dir.list()));
        phone.stop=false;
        final boolean[] firstLine={true};Wire w2=new Wire(phone,-1);
        sp=phone.probe(new CarUpdate.Link(){public void send(String l)throws IOException{if(firstLine[0]){firstLine[0]=false;w2.back(lateAns.get(0));}w2.send(l);}});   // the late answer before the car's answer to ask
        check(sp.matches("↑[0-9]+ ↓[0-9]+ KB/s")&&ups()==upsAt+2,"again after 취소: a whole 1 MB up ("+(ups()-upsAt)+" logs), "+sp);
        // 4b2. 받기 (12-21 실차: the link cut under A2DP with 4 echoes of 6 KB at once): one echo at first, ECHO_PART each, at most
        //      WIN; the link gone (offline: stop + interrupt) shows what got through, not 취소됨
        final int[] echoes={0,0,0};final Wire wEcho=new Wire(phone,-1);boolean echoCut=false;
        try{phone.probe(new CarUpdate.Link(){int fly;public void send(String l)throws IOException{if(ph.stop)throw new IOException("중지됨");
            if(l.contains("\"a\":\"echo\"")){echoes[0]++;echoes[1]=Math.max(echoes[1],(int)jnum(l,"n"));echoes[2]=Math.max(echoes[2],ph.win);
                if(echoes[0]==1)check(ph.win==1,"one echo at first");
                if(echoes[0]==60){ph.stop=true;Thread.currentThread().interrupt();return;}}
            wEcho.send(l);}});}
        catch(InterruptedException e){echoCut=true;}
        check(echoCut&&echoes[1]==CarUpdate.ECHO_PART&&echoes[2]>1&&echoes[2]<=CarUpdate.WIN,"echoes: "+echoes[1]+" B each, window up to "+echoes[2]);
        check(phone.partial().matches("↑[0-9]+ ↓[0-9]+ KB/s"),"echoCut while 받기: "+phone.partial());
        phone.stop=false;Thread.interrupted();
        // 4c. 미리 보내기 (B1, owner 12-19 "지나치게 오래"): with the phone's screen not showing the car live while it drives, as fast
        //     as a tap (the window grows, no wait after each answer: was one part and 200 ms, ~20 KB/s); while it is (shown), at
        //     most BG_WIN parts in the air and none sent while a state line is BG_LATE late. The same pump as a send: the probe's.
        {final CarUpdate p4=phone;final Wire w4=new Wire(phone,-1);final int[] maxWin={0};final long[] tick={0},lateN={0};final int[] parts={0};final boolean[] arm={false};
            final CarUpdate.Link l4=new CarUpdate.Link(){public void send(String l)throws IOException{
                if(l.contains("\"a\":\"probe\"")){maxWin[0]=Math.max(maxWin[0],p4.win);parts[0]++;
                    long t=tick[0];if(t>0&&System.currentTimeMillis()-t>CarUpdate.BG_LATE+60)lateN[0]++;}
                String r=CarOutlet.command(l);if(r!=null)w4.back(r);}};
            Thread st=new Thread(){public void run(){   // the car's state lines every 20 ms; armed, none for 700 ms from the 40th part on
                boolean quiet=false;while(!isInterrupted()){long now=System.currentTimeMillis();
                    if(arm[0]&&parts[0]>=40&&!quiet){quiet=true;try{Thread.sleep(700);}catch(InterruptedException e){return;}continue;}
                    tick[0]=now;p4.stateLine(now);try{Thread.sleep(20);}catch(InterruptedException e){return;}}}};
            st.setDaemon(true);st.start();phone.bg=true;phone.shown=false;long t0=System.currentTimeMillis();phone.probe(l4);long free=System.currentTimeMillis()-t0;
            check(maxWin[0]>CarUpdate.BG_WIN,"미리 보내기, not shown: the window grows as a tap's: "+maxWin[0]);
            check(free<171*200/2,"미리 보내기, not shown: no wait after each answer: "+free+" ms");
            maxWin[0]=0;parts[0]=0;arm[0]=true;phone.shown=true;phone.probe(l4);st.interrupt();
            check(maxWin[0]>0&&maxWin[0]<=CarUpdate.BG_WIN,"미리 보내기, shown while driving: at most BG_WIN in the air: "+maxWin[0]);
            check(lateN[0]==0,"미리 보내기, shown: no part while a state line is late: "+lateN[0]);
            phone.bg=false;phone.shown=false;}
        // the car's newest 업데이트 내역 in its state line; the kept build's list above it (owner 12-10)
        BtUpdate.appNews="test-1210b";check(BtUpdate.status().contains("\"news\":\"test-1210b\""),"status: news "+BtUpdate.status());BtUpdate.appNews=null;
        java.util.List<com.veloster.vehicle.Changes.Entry> es=com.veloster.vehicle.Changes.parse(String.join("\n","[car test-1210d] 2026-12-10","a | A","[car test-1210c] 2026-12-10","b | B","[car test-1210b] 2026-12-10","c | C",
            "[car test-1210a] 2026-12-10","d | D","[car test-1209z] 2026-12-09","e | E","[car test-1209y] 2026-12-09","f | F"),"car");
        check(ids(CarUpdate.newer(es,"test-1210b")).equals("test-1210d,test-1210c"),"newer than the car's: "+ids(CarUpdate.newer(es,"test-1210b")));
        check(ids(CarUpdate.newer(es,"test-1210d")).equals("test-1210d,test-1210c,test-1210b,test-1210a,test-1209z"),"the car has it: the last five");
        check(ids(CarUpdate.newer(es,null)).equals(ids(CarUpdate.newer(es,"v1.31.0")))&&CarUpdate.newer(es,null).size()==5,"car's not known or not listed: the last five");

        // 5. the release info (GitHub API shape, trimmed), kept for the fetch
        String json="{\"tag_name\":\"v1.29.6\",\"name\":\"v1.29.6\",\"assets\":[{\"url\":\"x\",\"name\":\""+CarUpdate.DASH+"\",\"uploader\":{\"login\":\"a\"},\"size\":20368607,\"digest\":\"sha256:"+"ac".repeat(32)+"\",\"updated_at\":\"2026-12-08T01:02:03Z\",\"browser_download_url\":\""+CarUpdate.DL+"v1.29.6/"+CarUpdate.DASH+"\"},"
            +"{\"name\":\""+CarUpdate.ZIP+"\",\"size\":20514079,\"digest\":\"sha256:"+"d9".repeat(32)+"\",\"browser_download_url\":\""+CarUpdate.DL+"v1.29.6/"+CarUpdate.ZIP+"\"}]}";
        CarUpdate.Rel rel=CarUpdate.parse(json,false);
        check(rel!=null&&rel.title.equals("v1.29.6")&&rel.apkSha.equals("ac".repeat(32))&&rel.zipSha.equals("d9".repeat(32))&&rel.zipSize==20514079&&rel.zipUrl.endsWith("/v1.29.6/"+CarUpdate.ZIP),"release read");
        check(CarUpdate.parse(json,true).title.equals("테스트 · 2026-12-08"),"test: its APK's date");
        CarUpdate.Rel back=CarUpdate.Rel.load(rel.save());
        check(back!=null&&back.zipSize==rel.zipSize&&back.zipSha.equals(rel.zipSha)&&back.zipUrl.equals(rel.zipUrl)&&back.apkSha.equals(rel.apkSha)&&back.title.equals("v1.29.6"),"kept release (what to fetch when Wi-Fi is back) reads back");
        back=CarUpdate.Rel.load(rel.save()+"\nv1.29.6\n"+T);check(back!=null&&back.zipSize==rel.zipSize,"a release kept by a phone app before 0.22 (seven lines): read");
        check(CarUpdate.Rel.load(rel.save().replace(CarUpdate.DL,"https://evil.example/"))==null&&CarUpdate.Rel.load("x")==null,"a kept release from elsewhere: dropped");
        check(CarUpdate.parse(json.replace(CarUpdate.DL,"https://evil.example/"),false)==null,"a bundle from another host refused");
        check(CarUpdate.parse(json.replace("sha256:d9","md5:d9"),false)==null&&CarUpdate.parse("<html>",false)==null,"no digest, not json: null");

        // 5a. the bundles kept on the phone (설정 → 업데이트's list): each against the car's build, by the car's own rule
        java.util.Map<String,String> mine=new java.util.HashMap<String,String>();
        mine.put("app","test-1209-2d37e430");mine.put("code","6");mine.put("apk","11".repeat(32));mine.put("built",Long.toString(T+15*3600));
        check(CarUpdate.state(mine,kept("test-1209-2d37e430",6,T+15*3600,"22"))==CarUpdate.ON_CAR&&CarUpdate.state(mine,kept("renamed",6,0,"11"))==CarUpdate.ON_CAR,"the car's build: by its name, by its APK");
        check(CarUpdate.state(mine,kept("test-1209-fedcba98",6,T+20*3600,"23"))==CarUpdate.NEW&&CarUpdate.state(mine,kept("test-1210-89abcdef",6,0,"24"))==CarUpdate.NEW&&CarUpdate.state(mine,kept("v1.0.0",7,0,"25"))==CarUpdate.NEW,"a later one: by commit time, by its day, by versionCode");
        check(CarUpdate.state(mine,kept("test-1209-8669809d",6,T+9*3600,"26"))==CarUpdate.OLD&&CarUpdate.state(mine,kept("test-1205-0123abcd",6,0,"27"))==CarUpdate.OLD&&CarUpdate.state(mine,kept("test-1210-89abcdef",5,T+30*3600,"28"))==CarUpdate.OLD,"an older one: by commit time, by its day, by versionCode");
        check(CarUpdate.state(mine,kept("v1.29.6",6,0,"29"))==CarUpdate.OTHER,"a release of no known time against a test build: cannot tell (it may go, as the car lets it)");
        check(CarUpdate.state(null,kept("v1.29.6",6,0,"29"))==CarUpdate.UNKNOWN&&CarUpdate.state(new java.util.HashMap<String,String>(),kept("v1.29.6",6,0,"29"))==CarUpdate.UNKNOWN,"no car seen yet");
        mine.put("app","v1.29.5");mine.remove("built");
        check(CarUpdate.state(mine,kept("v1.29.6",6,0,"29"))==CarUpdate.NEW&&CarUpdate.state(mine,kept("v1.29.4",6,0,"2a"))==CarUpdate.OLD&&CarUpdate.state(mine,kept("test-1209-fedcba98",6,T,"23"))==CarUpdate.NEW,"a release car: a later release, an older one, a test build");
        for(String[] on:new String[][]{{"test-1209-2d37e430",""+(T+15*3600)},{"v1.29.5","0"},{"test-1201-0123abcd","0"}})for(CarUpdate.Kept k:new CarUpdate.Kept[]{kept("test-1209-fedcba98",6,T+20*3600,"23"),kept("test-1205-0123abcd",6,0,"27"),kept("v1.29.6",6,0,"29"),kept("v1.29.4",5,0,"2a"),kept(on[0],6,0,"2b")}){
            mine.put("app",on[0]);mine.put("built",on[1]);int st=CarUpdate.state(mine,k);
            String no=BuildOrder.refuse(on[0],6,Long.parseLong(on[1]),k.name,k.code,k.built);
            check((st!=CarUpdate.NEW||no==null)&&(st==CarUpdate.OLD)==(no!=null&&st!=CarUpdate.ON_CAR),"a button (새 버전) only for what the car takes, 이전 버전 for what it refuses: "+k.name+" onto "+on[0]+" = "+st+" / "+no);}
        // the shelf (owner 12-10): the newest fetch of a channel only, the same build again takes its entry's place, the one being sent
        // stays until it is over; kept as lines
        java.util.List<CarUpdate.Kept> shelf=CarUpdate.shelf(null);check(shelf.isEmpty()&&CarUpdate.KEEP==1,"an empty shelf");
        check(CarUpdate.put(shelf,kept("test-1201-0123abcd",6,T+1,"31"),null).isEmpty(),"room for the first");
        java.util.List<CarUpdate.Kept> gone=CarUpdate.put(shelf,kept("test-1202-0123abcd",6,T+2,"32"),null);
        check(shelf.size()==1&&shelf.get(0).name.startsWith("test-1202")&&gone.size()==1&&gone.get(0).name.startsWith("test-1201"),"a newer one: the older goes");
        String sending="32".repeat(32);
        gone=CarUpdate.put(shelf,kept("test-1203-0123abcd",6,T+3,"33"),sending);
        check(shelf.size()==2&&shelf.get(0).name.startsWith("test-1203")&&shelf.get(1).name.startsWith("test-1202")&&gone.isEmpty(),"a newer one while one is sent: the one being sent stays");
        gone=CarUpdate.put(shelf,kept("test-1204-0123abcd",6,T+4,"34"),sending);
        check(shelf.size()==2&&shelf.get(0).name.startsWith("test-1204")&&shelf.get(1).name.startsWith("test-1202")&&gone.size()==1&&gone.get(0).name.startsWith("test-1203"),"another: the one between goes, the one being sent stays");
        gone=CarUpdate.prune(shelf,null);
        check(shelf.size()==1&&shelf.get(0).name.startsWith("test-1204")&&gone.size()==1&&gone.get(0).name.startsWith("test-1202"),"the send over: down to the newest");
        CarUpdate.Kept again=kept("test-1204-0123abcd",6,T+4,"34");again.zipSha="ee".repeat(32);gone=CarUpdate.put(shelf,again,null);
        check(shelf.size()==1&&shelf.get(0)==again&&gone.size()==1&&gone.get(0).zipSha.startsWith("34")&&!gone.get(0).file().equals(again.file()),"the same build in another zip: its old file goes");
        check(CarUpdate.put(shelf,again,null).isEmpty()&&shelf.size()==1,"the very same zip again: nothing to delete");
        java.util.List<CarUpdate.Kept> read=CarUpdate.shelf(CarUpdate.lines(shelf)+"junk\n"+"ab".repeat(32)+"|1|zz|6|0|x\n");
        check(read.size()==1&&read.get(0).line().equals(again.line())&&read.get(0).file().equals("ee".repeat(8)+".zip"),"the shelf reads back, a broken line dropped: "+CarUpdate.lines(read));

        // 6. the bundle: manifest, signature and the dashboard out of the zip; the signature, the dashboard's line and the APK's
        // sha256 checked on the phone, the build's name, versionCode and commit time read for the question
        File zip=zip(tmp,"b.zip",b.man,b.sig,apk);
        CarUpdate.Bundle x=CarUpdate.extract(zip,new File(tmp,"x"),kp.getPublic());
        check(x.sha.equals(b.sha)&&x.name.equals("v1.29.6")&&x.code==6&&x.built==0&&java.util.Arrays.equals(x.man,b.man)&&BtUpdate.sha256(x.apk).equals(b.sha),"bundle extracted");
        x=CarUpdate.extract(zip(tmp,"n.zip",next.man,next.sig,late),new File(tmp,"x"),kp.getPublic());
        check(x.name.equals("test-1209-fedcba98")&&x.code==6&&x.built==T+20*3600,"its commit time out of the APK: "+x.built);
        check(broken(zip,other.getPublic()).equals("서명 확인 실패"),"a manifest signed with another key");
        byte[] forged=new String(b.man,"US-ASCII").replace("v1.29.6","v1.99.9").getBytes("US-ASCII");
        check(broken(zip(tmp,"f.zip",forged,b.sig,apk),kp.getPublic()).equals("서명 확인 실패"),"a manifest changed after signing");
        check(broken(zip(tmp,"s.zip",b.man,null,apk),kp.getPublic()).equals("서명 정보 없음"),"no signature");
        byte[] hubOnly=new String(b.man,"US-ASCII").replace("com.veloster.dashboard","com.veloster.carplayhub").getBytes("US-ASCII");
        check(broken(zip(tmp,"h.zip",hubOnly,sign(kp.getPrivate(),hubOnly),apk),kp.getPublic()).equals("업데이트 파일에 계기판 없음"),"another package only");
        check(broken(zip(tmp,"t.zip",b.man,b.sig,theirs),kp.getPublic()).equals("업데이트 파일 손상"),"another APK than the manifest names");
        check(phone.eta()>=-1&&phone.gaps()!=null,"screen numbers");

        // 6a. the shelf's files (owner 12-10): a fetch is kept only whole and readable, then only it stays; a cut or wrong
        // fetch leaves the old one (sending needs no internet); the one being sent stays; the start tidies an older app's files
        File sd=new File(tmp,"shelf");sd.mkdirs();java.security.PublicKey pk=kp.getPublic();
        File z1=zip(tmp,"one.zip",b.man,b.sig,apk);long n1=z1.length();String s1=BtUpdate.sha256(z1);
        java.util.List<CarUpdate.Kept> sh=CarUpdate.store(sd,CarUpdate.shelf(null),z1,n1,s1,null,pk);
        File f1=new File(sd,sh.get(0).file());
        check(sh.size()==1&&sh.get(0).name.equals("v1.29.6")&&f1.length()==n1&&!z1.exists()&&zips(sd)==1,"the first fetch kept");
        File z2=zip(tmp,"two.zip",next.man,next.sig,late);long n2=z2.length();String s2=BtUpdate.sha256(z2);byte[] whole=Files.readAllBytes(z2.toPath());
        File half=new File(tmp,"cut.zip");Files.write(half.toPath(),java.util.Arrays.copyOf(whole,whole.length/2));
        check(stored(sd,sh,half,n2,s2,null,pk).equals("파일 확인 실패")&&!half.exists()&&f1.length()==n1&&zips(sd)==1,"a cut fetch: the old one stays");
        byte[] flip=whole.clone();flip[flip.length/2]^=1;File wrong=new File(tmp,"wrong.zip");Files.write(wrong.toPath(),flip);
        check(stored(sd,sh,wrong,n2,s2,null,pk).equals("파일 확인 실패")&&f1.length()==n1&&zips(sd)==1,"a changed fetch: the old one stays");
        File unsigned=zip(tmp,"u.zip",next.man,null,late);
        check(stored(sd,sh,unsigned,unsigned.length(),BtUpdate.sha256(unsigned),null,pk).equals("서명 정보 없음")&&f1.length()==n1&&zips(sd)==1,"a fetch that does not read: the old one stays");
        java.util.List<CarUpdate.Kept> sh2=CarUpdate.store(sd,sh,z2,n2,s2,null,pk);
        File f2=new File(sd,sh2.get(0).file());
        check(sh2.size()==2&&sh2.get(0).name.equals("test-1209-fedcba98")&&sh2.get(1).name.equals("v1.29.6")&&f1.length()==n1&&f2.length()==n2&&zips(sd)==2,"a 테스트 fetch: the 정식 one stays (each channel its own, owner 12-10)");
        check(CarUpdate.newest(sh2,"stable").name.equals("v1.29.6")&&CarUpdate.newest(sh2,"test").name.equals("test-1209-fedcba98"),"one of each channel");
        CarUpdate.Bundle later=bundle(undated,"test-1210-0a1b2c3d",6,kp.getPrivate(),signer);
        File z3=zip(tmp,"three.zip",later.man,later.sig,undated);long n3=z3.length();String s3=BtUpdate.sha256(z3);byte[] w3=Files.readAllBytes(z3.toPath());
        File cut3=new File(tmp,"cut3.zip");Files.write(cut3.toPath(),java.util.Arrays.copyOf(w3,w3.length/3));
        check(stored(sd,sh2,cut3,n3,s3,null,pk).equals("파일 확인 실패")&&f1.length()==n1&&f2.length()==n2&&zips(sd)==2,"a cut 테스트 fetch: both kept ones stay");
        java.util.List<CarUpdate.Kept> sh3=CarUpdate.store(sd,sh2,z3,n3,s3,sh2.get(0).apkSha,pk);
        File f3=new File(sd,sh3.get(0).file());
        check(sh3.size()==3&&sh3.get(0).name.equals("test-1210-0a1b2c3d")&&f2.length()==n2&&f1.length()==n1&&zips(sd)==3,"a newer 테스트 while test-1209-fedcba98 is sent: that one stays");
        check(CarUpdate.tidy(sd,sh3,sh2.get(0).apkSha).size()==3&&f2.exists(),"the start while it is still being sent: it stays");
        java.util.List<CarUpdate.Kept> sh4=CarUpdate.tidy(sd,sh3,null);
        check(sh4.size()==2&&sh4.get(0).name.equals("test-1210-0a1b2c3d")&&sh4.get(1).name.equals("v1.29.6")&&!f2.exists()&&f1.exists()&&f3.exists()&&zips(sd)==2,"the send over: the newer 테스트 only, 정식 untouched");
        // a phone app 0.37 kept one bundle (any channel), 0.27~0.36 three: each line to its channel by its build name; a build
        // of neither channel is kept (not placed: not deleted); a zip no line names goes
        CarUpdate.Kept odd=kept("dev-build",6,0,"4d");File fo=new File(sd,odd.file());Files.write(fo.toPath(),new byte[1000]);
        Files.write(new File(sd,"0123456789abcdef.zip").toPath(),new byte[]{1});
        java.util.List<CarUpdate.Kept> prior=CarUpdate.shelf(CarUpdate.lines(sh4)+odd.line()+"\n"+CarUpdate.lines(sh2));   // as the prefs line had them, newest first
        java.util.List<CarUpdate.Kept> moved=CarUpdate.tidy(sd,prior,null);
        check(moved.size()==3&&CarUpdate.newest(moved,"test").name.equals("test-1210-0a1b2c3d")&&CarUpdate.newest(moved,"stable").name.equals("v1.29.6")&&moved.get(2).name.equals("dev-build")&&fo.exists()&&zips(sd)==3,"an older app's shelf: one of each channel, the unknown one kept, stray zips gone: "+CarUpdate.lines(moved));
        // a car just started: its name not known yet (12-27 K88)
        {java.util.Map<String,String> e=new java.util.HashMap<String,String>();e.put("app","");e.put("code","0");
         check(CarUpdate.unnamed(e,false)&&CarUpdate.state(e,odd)==CarUpdate.UNKNOWN&&CarUpdate.presend(e,sh4,"test",null,null)==null,"no name yet: asked again, nothing sent by itself");
         e.remove("app");check(CarUpdate.unnamed(e,true)&&!CarUpdate.unnamed(e,false),"asked before it can answer: again; an old car app that never says one: taken as it is");
         e.put("app","test-1210-0a1b2c3d");check(!CarUpdate.unnamed(e,true),"named: taken");}
        // 받기 by itself after 취소 or a failure (12-26: again within 30 s, the whole bundle each time)
        {String z="ab",y="cd";long h=3600000,t=1765000000000L;
         check(!CarUpdate.rests(null,z,t,h)&&!CarUpdate.rests("broken",z,t,h),"nothing stopped: fetched");
         String cn=CarUpdate.rest(null,z,true,t,h);check(CarUpdate.rests(cn,z,t+30000,h)&&CarUpdate.rests(cn,z,t+h-1,h)&&!CarUpdate.rests(cn,z,t+h,h),"취소: until the next check: "+cn);
         check(!CarUpdate.rests(cn,y,t+1,h)&&!CarUpdate.rests(cn,z,t-1,h),"another bundle, or the clock set back: fetched");
         String f=CarUpdate.rest(null,z,false,t,h);check(CarUpdate.rests(f,z,t+30000,h)&&!CarUpdate.rests(f,z,t+600000,h),"a failure: 10 min: "+f);
         f=CarUpdate.rest(f,z,false,t,h);check(CarUpdate.rests(f,z,t+1199999,h)&&!CarUpdate.rests(f,z,t+1200000,h),"then 20: "+f);
         for(int i=0;i<40;i++)f=CarUpdate.rest(f,z,false,t,h);check(CarUpdate.rests(f,z,t+h-1,h)&&!CarUpdate.rests(f,z,t+h,h),"no longer than between two checks: "+f);
         String ui=new String(Files.readAllBytes(java.nio.file.Paths.get("apps/seconddisplay/src/com/i30pd/seconddisplay/CarUpdateUi.java")),"UTF-8");
         check(ui.contains("onCar(rel)||rests(rel)))return;")&&ui.contains("(manual||wifi()&&!rests(got))"),"only what starts by itself asks it, a tap does not");}
        new File(sd,sh4.get(0).file()).delete();check(CarUpdate.tidy(sd,sh4,null).size()==1,"a file gone: not listed");
        // what is fetched (owner 12-10): only a channel's kept one that is not the release's build and, for 정식, older; a channel
        // switch fetches nothing it has
        CarUpdate.Rel rs=rel("v1.29.6","29"),rt=rel("테스트 · 2026-12-10","3e");
        check(rs.ch().equals("stable")&&rt.ch().equals("test")&&CarUpdate.channel("v1.29.6").equals("stable")&&CarUpdate.channel("test-1210-0a1b2c3d").equals("test")&&CarUpdate.channel("dev-build")==null,"channels by name");
        check(CarUpdate.need(null,rs)&&CarUpdate.need(null,rt)&&!CarUpdate.need(null,null),"none kept: fetch");
        check(!CarUpdate.need(kept("v1.29.6",6,0,"29"),rs),"the same build: not again");
        check(!CarUpdate.need(kept("v1.29.6",6,0,"5a"),rs),"the same 정식 version in another build: not again");
        check(!CarUpdate.need(kept("v1.29.7",6,0,"5b"),rs),"a later 정식 kept than the release: not the older one");
        check(CarUpdate.need(kept("v1.29.5",6,0,"5c"),rs),"an older 정식 kept: fetch");
        check(!CarUpdate.need(kept("test-1210-0a1b2c3d",6,0,"3e"),rt)&&CarUpdate.need(kept("test-1209-fedcba98",6,0,"23"),rt),"테스트: the release's build or not");
        java.util.List<CarUpdate.Kept> both=new java.util.ArrayList<CarUpdate.Kept>();CarUpdate.put(both,kept("v1.29.6",6,0,"29"),null);CarUpdate.put(both,kept("test-1210-0a1b2c3d",6,0,"3e"),null);
        check(both.size()==2&&!CarUpdate.need(CarUpdate.newest(both,rs.ch()),rs)&&!CarUpdate.need(CarUpdate.newest(both,rt.ch()),rt),"정식 → 테스트 → 정식: nothing fetched again");
        // 업데이트 내역 beside a kept zip (the card shows it before sending): written once, gone with its zip at tidy
        CarUpdate.Kept nk=sh4.get(sh4.size()-1);CarUpdate.saveNews(sd,nk,"[car x] 2026-12-10\n가 | a\n");
        File nf=new File(sd,CarUpdate.newsFile(nk));check(nf.isFile()&&nf.getName().endsWith(".txt"),"news kept beside the zip");
        CarUpdate.tidy(sd,new java.util.ArrayList<CarUpdate.Kept>(),null);check(!nf.exists(),"news of a build no longer kept: gone");
        // owner 12-10 설치가 멈추고 강제 종료해야 이어짐: a car that stops reading blocks the write for ever; stalled() tells the ping
        // thread, its close() makes the blocked write throw (the link connects again, the send goes on from the car's have)
        final Object gate=new Object();final boolean[] shut={false};
        java.io.OutputStream stuck=new java.io.OutputStream(){public void write(int b)throws IOException{write(new byte[]{(byte)b},0,1);}
            public void write(byte[] b,int o,int n)throws IOException{synchronized(gate){while(!shut[0])try{gate.wait();}catch(InterruptedException e){throw new IOException(e);}}throw new IOException("closed");}};
        final Transport.Link lk=new Transport.Link(new java.io.ByteArrayInputStream(new byte[0]),stuck,"car",new java.io.Closeable(){public void close(){synchronized(gate){shut[0]=true;gate.notifyAll();}}});
        check(!lk.stalled(0),"no write: not stalled");
        final String[] got={null};Thread w=new Thread(){public void run(){try{lk.send("{\"cmd\":\"up\"}");got[0]="sent";}catch(IOException e){got[0]="threw";}}};w.setDaemon(true);   // blocked for good if a check fails: java must still end
        long t0=System.nanoTime();w.start();while(!lk.stalled(200)&&System.nanoTime()-t0<20000000000L)Thread.sleep(5);   // counted from the write itself: a busy PC may start the thread late
        long ms=(System.nanoTime()-t0)/1000000;check(lk.stalled(200)&&ms>=200&&!lk.stalled(60000),"a blocked write: stalled past 200 ms (seen after "+ms+"), not past a minute");
        lk.close();w.join(2000);check("threw".equals(got[0])&&!lk.stalled(0),"closed: the blocked write throws, nothing left writing");
        // after the restart (from upstream 61c961de verifyRestart, the idea only): the version and the APK sha256 say how it went
        String sha="ab"+"0".repeat(62);
        check(com.veloster.vehicle.BtUpdate.installed("1.50"+(char)10+sha,"1.50",sha.toUpperCase())==null,"same name and sha: installed");
        check(com.veloster.vehicle.BtUpdate.installed("1.50"+(char)10+sha,"1.49",sha).startsWith("설치 안 됨"),"the old version still runs: not installed");
        check(com.veloster.vehicle.BtUpdate.installed("1.50"+(char)10+sha,"1.50","cd"+"0".repeat(62)).startsWith("설치 확인 실패"),"same name, another file: failed");
        check(com.veloster.vehicle.BtUpdate.installed("1.50","1.50",sha)==null&&com.veloster.vehicle.BtUpdate.installed("1.50"+(char)10+sha,"1.50",null)==null,"an old pending line or no sha read: the name decides");
        String bi=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("shared/src/com/veloster/vehicle/BtInstall.java")),"UTF-8");
        check(bi.contains("boolean parked=!Float.isNaN(kmh)&&kmh<1;")&&bi.contains("if(Float.isNaN(kmh)&&bench())parked=true;")&&!bi.contains("RemoteEdits.parked(kmh)"),"the car asks only at a stop the speed signal shows now (no speed is not a stop)");
        // 이전 버전으로 (I1): only with a kept build, asked while nothing is under way: parked under that name, back=1
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");BtUpdate.prevName=null;
        check(BtUpdate.command("{\"cmd\":\"up\",\"a\":\"prev\"}").startsWith("{\"up\":\"idle\""),"no kept build: nothing");
        BtUpdate.prevName="v1.34.4";check(BtUpdate.status().contains("\"prev\":\"v1.34.4\""),"the kept one in the state");
        String pv=BtUpdate.command("{\"cmd\":\"up\",\"a\":\"prev\"}");check(pv.startsWith("{\"up\":\"park\",\"name\":\"v1.34.4\"")&&pv.contains("\"back\":1")&&BtUpdate.back(),"parked as the previous: "+pv);
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");check(!BtUpdate.back()&&BtUpdate.state().equals("idle"),"cancel: gone");
        // once a stop for one file; a file that came again after a failed install is asked about at the same stop (12-26)
        BtUpdate.asks(false);BtUpdate.command("{\"cmd\":\"up\",\"a\":\"prev\"}");
        check(!BtUpdate.asks(false)&&BtUpdate.asks(true)&&BtUpdate.state().equals("ask"),"parked: asks");
        BtUpdate.to("park");check(!BtUpdate.asks(true)&&BtUpdate.state().equals("park"),"나중에: not again at this stop");
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"prev\"}");check(!BtUpdate.asks(true),"the phone asks for the same waiting one: not again at this stop");
        BtUpdate.asks(false);check(BtUpdate.asks(true),"the next stop asks");
        BtUpdate.to("install");BtUpdate.result(false,"설치 실패");check(!BtUpdate.asks(true),"a failed install: nothing to ask");
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"prev\"}");check(BtUpdate.asks(true),"sent again after a failed install: asks at the same stop");
        BtUpdate.command("{\"cmd\":\"up\",\"a\":\"cancel\"}");BtUpdate.prevName=null;
        kept(tmp);
        hub(tmp,phone,apk,theirs);
        System.out.println("PASS: BtUpdateTest");
    }
    static String all(File d,String n)throws IOException{File f=new File(d,n);return f.isFile()?new String(Files.readAllBytes(f.toPath()),"UTF-8"):null;}
    /** 이전 버전으로's kept build (12-26): a failed install, a full disk or a copy cut short leaves the one kept before. */
    static void kept(File tmp)throws Exception{
        File d=new File(tmp,"prev"),a=new File(tmp,"a.apk"),b=new File(tmp,"b.apk");long lots=1L<<30;
        Files.write(a.toPath(),"build A".getBytes());Files.write(b.toPath(),"build B".getBytes());
        check(BtUpdate.keepNext(d,a,"A","aa",0)&&all(d,"prev.apk")==null,"none kept yet: copied even when space is short, not the previous one before the install");
        BtUpdate.settle(d,"bb");check("build A".equals(all(d,"prev.apk"))&&"A\naa\n".equals(all(d,"prev.txt"))&&all(d,"next.apk")==null&&all(d,"next.txt")==null,"B runs: A is the previous one");
        check(BtUpdate.keepNext(d,b,"B","bb",lots)&&"build A".equals(all(d,"prev.apk"))&&"A\naa\n".equals(all(d,"prev.txt")),"before C goes in: A still kept");
        BtUpdate.settle(d,"bb");check("build A".equals(all(d,"prev.apk"))&&"A\naa\n".equals(all(d,"prev.txt"))&&all(d,"next.apk")==null,"C failed, B still runs: A stays");
        check(!BtUpdate.keepNext(d,b,"B","bb",8L<<20)&&"build A".equals(all(d,"prev.apk"))&&all(d,"next.apk")==null,"a full disk: A stays, no piece");
        check(!BtUpdate.keepNext(d,new File(tmp,"none.apk"),"B","bb",lots)&&"build A".equals(all(d,"prev.apk"))&&all(d,"next.apk")==null,"a copy that failed: A stays, no piece");
        Files.write(new File(d,"next.apk").toPath(),"bui".getBytes());BtUpdate.settle(d,"cc");   // the power went while it was copied: no next.txt
        check("build A".equals(all(d,"prev.apk"))&&all(d,"next.apk")==null,"half a copy: never the previous one");
        BtUpdate.keepNext(d,b,"B","bb",lots);Files.move(new File(d,"next.apk").toPath(),new File(d,"prev.apk").toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        BtUpdate.settle(d,"cc");check("build B".equals(all(d,"prev.apk"))&&"B\nbb\n".equals(all(d,"prev.txt"))&&all(d,"next.txt")==null,"stopped between the two renames: finished at the next start");
    }
    /** The lines sent, then on to w. */
    /** 바이너리 조각's link: lines as Wire; a bin part (its line and raw bytes) through the car's own reader, CarOutlet.commands.
     *  drop: that bin part (from 0) is lost on the way; cut: the link fails at that bin part. */
    static final class BinWire extends CarUpdate.BinLink{   // lost: from that bin part on nothing reaches the car, the link reads gone
        final Wire w;int bins,drop=-1,cut=-1,answers,lost=-1;final List<String> heads=new ArrayList<String>(),lines=new ArrayList<String>();
        BinWire(CarUpdate p){w=new Wire(p,-1);}
        public void send(String l)throws IOException{lines.add(l);w.send(l);}
        void send(String h,byte[] d,int o,int n)throws IOException{
            if(bins==cut)throw new IOException("link cut");
            int i=bins++;heads.add(h);if(i==drop||lost>=0&&i>=lost)return;
            w.phone.stateLine(System.currentTimeMillis());
            java.io.ByteArrayOutputStream raw=new java.io.ByteArrayOutputStream(),ans=new java.io.ByteArrayOutputStream();
            raw.write((h+"\n").getBytes("UTF-8"));raw.write(d,o,n);
            CarOutlet.commands(new java.io.ByteArrayInputStream(raw.toByteArray()),ans);
            for(String r:ans.toString("UTF-8").split("\n"))if(!r.isEmpty()){answers++;w.back(r);}}
        boolean gone(){return lost>=0&&bins>lost;}
    }
    static CarUpdate.Link lines(final List<String> to,final Wire w){return new CarUpdate.Link(){public void send(String l)throws IOException{to.add(l);w.send(l);}};}
    static int count(List<String> l,String part){int n=0;synchronized(l){for(String x:l)if(x.contains(part))n++;}return n;}
    /** The number after key in the newest log line that starts with line. */
    static long logNum(String line,String key){synchronized(logs){for(int i=logs.size()-1;i>=0;i--)if(logs.get(i).startsWith(line)){
        java.util.regex.Matcher m=java.util.regex.Pattern.compile(key+"([0-9]+) B").matcher(logs.get(i));return m.find()?Long.parseLong(m.group(1)):-1;}}return -2;}
    /** The KB in the newest "BTUP phone: sent K KB from .." (the phone's note in the car's log). */
    static long noteKB(){synchronized(logs){for(int i=logs.size()-1;i>=0;i--)if(logs.get(i).startsWith("BTUP phone: sent ")){
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("sent ([0-9]+) KB").matcher(logs.get(i));return m.find()?Long.parseLong(m.group(1)):-1;}}return -2;}
    /** How many speed tests' 1 MB the car got whole (its log). */
    static int ups(){int n=0;synchronized(logs){for(String l:logs)if(l.startsWith("BTUP probe up 1024 KB in "))n++;}return n;}
    static long jnum(String l,String k){java.util.regex.Matcher m=java.util.regex.Pattern.compile("\""+k+"\":([0-9]+)").matcher(l);return m.find()?Long.parseLong(m.group(1)):-1;}
    static String ids(java.util.List<com.veloster.vehicle.Changes.Entry> l){StringBuilder b=new StringBuilder();for(com.veloster.vehicle.Changes.Entry e:l)b.append(b.length()>0?",":"").append(e.id);return b.toString();}
    static final long T=1796774400L;   // 2026-12-09 00:00 UTC
    static File zip(File dir,String name,byte[] man,byte[] sig,File apk)throws Exception{
        File zip=new File(dir,name);
        try(java.util.zip.ZipOutputStream z=new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(zip))){
            z.putNextEntry(new java.util.zip.ZipEntry("i30-update/manifest.txt"));z.write(man);
            if(sig!=null){z.putNextEntry(new java.util.zip.ZipEntry("i30-update/manifest.sig"));z.write(sig);}
            z.putNextEntry(new java.util.zip.ZipEntry("i30-update/dashboard.apk"));z.write(Files.readAllBytes(apk.toPath()));}
        return zip;
    }
    static CarUpdate.Kept kept(String name,int code,long built,String sha){CarUpdate.Kept k=new CarUpdate.Kept();k.name=name;k.code=code;k.built=built;k.apkSha=k.zipSha=sha.repeat(32);k.zipSize=1000;return k;}
    static CarUpdate.Rel rel(String title,String apk){CarUpdate.Rel r=new CarUpdate.Rel();r.title=title;r.apkSha=apk.repeat(32);r.zipSha="77".repeat(32);r.zipUrl=CarUpdate.DL+"x/"+CarUpdate.ZIP;r.zipSize=1000;return r;}
    static int zips(File dir){String[] l=dir.list((d,n)->n.endsWith(".zip"));return l==null?0:l.length;}
    static String stored(File dir,java.util.List<CarUpdate.Kept> shelf,File zip,long size,String sha,String hold,java.security.PublicKey key){
        try{CarUpdate.store(dir,shelf,zip,size,sha,hold,key);return "taken";}catch(IOException e){return e.getMessage();}}
    static String broken(File zip,java.security.PublicKey key){try{CarUpdate.extract(zip,new File(zip.getParentFile(),"x"),key);return "taken";}catch(IOException e){return e.getMessage();}}
    static String refused(CarUpdate phone,CarUpdate.Bundle b)throws Exception{return refused(new Wire(phone,-1),phone,b);}
    static String refused(Wire w,CarUpdate phone,CarUpdate.Bundle b)throws Exception{
        try{String s=phone.send(w,b,10000);return "not refused: "+s;}
        catch(CarUpdate.Refused e){String[] left=carDir.list();
            check(BtUpdate.state().equals("fail")&&left!=null&&java.util.Arrays.equals(left,new String[]{BtUpdate.RESULT}),"refused: only the result is left: "+java.util.Arrays.toString(left));
            return e.getMessage();}
    }
}
