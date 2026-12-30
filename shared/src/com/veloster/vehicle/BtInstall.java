package com.veloster.vehicle;

import android.content.Context;
import com.veloster.carplayhub.usb.UsbBundle;
import com.veloster.carplayhub.usb.UsbInstaller;
import java.io.File;
import java.io.IOException;

/** 폰으로 차 앱 업데이트, the head unit's checks and install (BtUpdate has the transfer). The trust boundary is the USB
 *  update's (docs/USB_UPDATE.md): manifest.txt signed with the update key, for this head unit, the dashboard (or My Apps, owner
 *  12-30: BtUpdate.hub, the same checks and install) newer than the one installed and signed with the same certificate, the APK's size, sha256, signer, package and version as the manifest says
 *  (UsbInstaller.check / UsbBundle.checkApk; My Apps' code, compiled in here). The phone is only the carrier.
 *  Installs at 정차 only, after one tap on the car's screen; replacing this app ends the process, MY_PACKAGE_REPLACED brings
 *  the floating window back (BootReceiver), and the result is told to the phone on its next connection (BtUpdate.init). Replacing My Apps leaves this process and the
 *  floating window as they are: the result is told at once, and My Apps brings its own edge button back (QuickEntryReceiver).
 *  Only over an installed My Apps: the first one comes with an installer. */
public final class BtInstall {
    private BtInstall(){}
    private static Context app;private static android.app.AlertDialog asking;
    static final String PREFS="bt_update";

    /** 시험 창구 (owner 12-19 item 363, docs/TEST_SHORTCUTS.md `btup bench`): a bench unit (K88: not pd_kr / API 17) takes the
     *  phone's bundle, so 미리 받기 and resuming are seen at home. Skips only the head unit check (and, the installed app signed
     *  otherwise, the install: checked, sent, resumed, then "설치 건너뜀"); the manifest's signature and every APK check stay.
     *  Test builds only (a release's name, vX.Y.Z, refuses), never on pd_kr, in memory (a restart ends it), BENCH_MAX_MIN at most. */
    static volatile long benchUntil;static final int BENCH_MIN=30,BENCH_MAX_MIN=120;
    static boolean bench(){return benchUntil!=0&&android.os.SystemClock.elapsedRealtime()<benchUntil;}
    /** 집 헤드유닛 (scripts/k88head.py): the car this bench unit is from the process's start, before CarModel.use; nothing on a
     *  head unit or in a release (UsbBundle.benchCar). TEST `car` still changes it. */
    public static void benchCar(Context c){
        if(CarModel.bench!=null)return;
        try{String said=(String)Class.forName("android.os.SystemProperties").getMethod("get",String.class,String.class).invoke(null,"debug.i30pd.car","");
            if(!said.isEmpty())CarModel.bench=UsbBundle.benchCar(c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName,android.os.Build.PRODUCT,said);
        }catch(Exception e){/* none */}
    }
    /** "btup bench [MIN]" · "btup off" · "btup": the TEST line. */
    public static String test(Context c,String[] w){
        String how=w.length>1?w[1]:"",me=null;   // the name from c: app is null until the engine's first start
        try{me=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception e){/* null: refused */}long now=android.os.SystemClock.elapsedRealtime();
        if(how.equals("off")){benchUntil=0;return "TEST btup bench off";}
        if(!how.equals("bench"))return "TEST btup bench [MINUTES] | btup off: "+(bench()?"bench on, "+(benchUntil-now)/60000+" min left":"bench off")+", state "+BtUpdate.state();
        String no=UsbBundle.benchRefuse(me,android.os.Build.PRODUCT);if(no!=null)return "TEST refused btup bench: "+no;
        int m=Math.max(1,Math.min(BENCH_MAX_MIN,w.length>2?Integer.parseInt(w[2]):BENCH_MIN));
        benchUntil=now+m*60000L;return "TEST btup bench on "+m+" min ("+android.os.Build.PRODUCT+" / API "+android.os.Build.VERSION.SDK_INT+", app "+me+")";
    }

    /** Once a process, at the engine's first start (VehicleDash.engine). */
    public static synchronized void start(Context c){
        if(app!=null)return;app=c.getApplicationContext();watchHub();
        BtUpdate.out=new BtUpdate.Log(){public void i(String s){android.util.Log.i("VehicleDash",s);}};
        final File dir=new File(app.getFilesDir(),"bt-update");
        final android.content.SharedPreferences p=app.getSharedPreferences(PREFS,0);
        final String want=p.getString("pending",null);
        if(want!=null){p.edit().remove("pending").commit();UsbInstaller.clean(app);}   // the last process started an install and ended (replaced, or killed)
        BtUpdate.low=new Runnable(){public void run(){android.os.Process.setThreadPriority(5);}};   // not MIN_PRIORITY: Android puts that in the background group (EcoCluster.warm)
        BtUpdate.init(dir,CHECK);BtUpdate.selfBusy=true;
        new Thread("bt-update-self"){public void run(){   // this app's APK sha256: the phone compares it with the release's
            hubSelf();   // before this app's own name: a phone asks again until that is there (CarUpdate.unnamed), so it gets both
            try{android.content.pm.PackageInfo pi=app.getPackageManager().getPackageInfo(app.getPackageName(),0);
                BtUpdate.appName=pi.versionName;BtUpdate.appCode=pi.versionCode;BtUpdate.appBuilt=BuildOrder.built(new File(pi.applicationInfo.sourceDir));
                File f=new File(pi.applicationInfo.sourceDir);   // its sum is kept by path, size and time: an installed APK does not change in place (an install just done: taken anew)
                String at=f.getPath()+"|"+f.length()+"|"+f.lastModified(),sum=want==null&&at.equals(p.getString("self_at",null))?p.getString("self_sha",null):null;
                if(sum==null){sum=BtUpdate.sha256(f);p.edit().putString("self_at",at).putString("self_sha",sum).apply();}
                BtUpdate.appSha=sum;BtUpdate.appFile=f;
                BtUpdate.settle(prevDir(),sum);   // the build this one replaced is the previous one now; not replaced: its copy goes
                String[] k=prev();if(k!=null&&k[0].equals(pi.versionName))forget();else if(k!=null)BtUpdate.prevName=k[0];}   // appFile: the base a delta copies from; the kept one is this one: gone
            catch(Exception e){android.util.Log.w("VehicleDash","BTUP self: "+e);}
            finally{BtUpdate.selfBusy=false;}   // a sums asked meanwhile waited for this
            if(want!=null){boolean h=want.endsWith("\nhub");String why=BtUpdate.installed(want,h?BtUpdate.hubName:myName(),h?BtUpdate.hubSha:BtUpdate.appSha);   // what is installed now says how it went: its version and the APK's sha256
                told(why==null,why==null?want.split("\n")[0]:why,h);}
            try{BtUpdate.appNews=Changes.top(Changes.parse(Changes.read(app.getAssets().open(Changes.ASSET)),Changes.CAR));}
            catch(Exception e){android.util.Log.w("VehicleDash","BTUP news: "+e);}}}.start();
    }
    /** The result to the phone (now or at its next connection) and a short note on the car's screen. */
    private static void told(boolean ok,String text){told(ok,text,BtUpdate.hub());}
    private static void told(boolean ok,String text,boolean hub){
        BtUpdate.result(ok,text,hub);
        VehicleDash.say((hub?com.veloster.i18n.UiText.t("내 앱")+" ":"")+(ok?com.veloster.i18n.UiText.t("업데이트 완료")+" · "+text:PitRenderer.naviDetail(text)));
    }
    /** My Apps as it is installed now, for the phone (BtUpdate.hubName ..; not installed: ""). A 270 KB file: hashed each time. */
    private static synchronized void hubSelf(){
        try{android.content.pm.PackageInfo p=app.getPackageManager().getPackageInfo(UsbBundle.HUB,0);File f=new File(p.applicationInfo.sourceDir);
            BtUpdate.hubFile=f;BtUpdate.hubSha=BtUpdate.sha256(f);BtUpdate.hubCode=p.versionCode;BtUpdate.hubBuilt=BuildOrder.built(f);BtUpdate.hubName=p.versionName;}
        catch(android.content.pm.PackageManager.NameNotFoundException e){BtUpdate.hubFile=null;BtUpdate.hubSha=null;BtUpdate.hubCode=0;BtUpdate.hubBuilt=0;BtUpdate.hubName="";}
        catch(Exception e){android.util.Log.w("VehicleDash","BTUP hub: "+e);}
    }
    /** My Apps came or went (this install, the stock installer screen after a refused one, USB, a cable): read again and said to the phone. */
    private static void watchHub(){
        android.content.IntentFilter f=new android.content.IntentFilter(android.content.Intent.ACTION_PACKAGE_ADDED);f.addAction(android.content.Intent.ACTION_PACKAGE_REMOVED);f.addDataScheme("package");
        app.registerReceiver(new android.content.BroadcastReceiver(){public void onReceive(Context c,android.content.Intent i){
            if(i.getData()==null||!UsbBundle.HUB.equals(i.getData().getSchemeSpecificPart())||i.getBooleanExtra(android.content.Intent.EXTRA_REPLACING,false)&&android.content.Intent.ACTION_PACKAGE_REMOVED.equals(i.getAction()))return;
            new Thread("bt-update-hub"){public void run(){hubSelf();
                if(BtUpdate.state().equals("install"))return;   // install()'s own thread tells
                if(BtUpdate.hub()&&BtUpdate.sha!=null&&BtUpdate.sha.equals(BtUpdate.hubSha)){dismissLater();app.getSharedPreferences(PREFS,0).edit().remove("pending").commit();UsbInstaller.clean(app);told(true,BtUpdate.hubName);}   // the waiting one went in another way
                else CarOutlet.reply(BtUpdate.status());}}.start();}},f);
    }
    private static void dismissLater(){new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable(){public void run(){dismiss();}});}
    private static String myName(){try{return app.getPackageManager().getPackageInfo(app.getPackageName(),0).versionName;}catch(Exception e){return "?";}}

    /** The signed manifest checked against this head unit and what is installed; the line in it of what comes (BtUpdate.hub: My Apps', else the dashboard's). Not the build
     *  installed and not an older one (BuildOrder, the phone's rule too): by the names before the parts come (received: false),
     *  then by the received APK's commit time as well. */
    static UsbBundle.App offer(File dir,UsbInstaller.Offer[] out,boolean received)throws Exception{
        UsbInstaller u=new UsbInstaller(app);u.bench=bench();UsbInstaller.Offer o=u.check(dir);
        boolean hub=BtUpdate.hub();String pkg=hub?UsbBundle.HUB:UsbBundle.DASHBOARD;
        UsbBundle.App d=null;for(UsbBundle.App a:o.bundle.apps)if(a.packageName.equals(pkg))d=a;
        if(d==null)throw new IOException(hub?"내 앱 없음":"계기판 없음");
        android.content.pm.PackageInfo have;
        try{have=app.getPackageManager().getPackageInfo(pkg,0);}catch(android.content.pm.PackageManager.NameNotFoundException e){throw new IOException("내 앱 설치 안 됨 · 처음은 설치기로");}
        String no=BuildOrder.refuse(have.versionName,have.versionCode,hub?BtUpdate.hubBuilt:BtUpdate.appBuilt,d.name,d.version,received?BuildOrder.built(new File(dir,d.file)):0);
        if(no==null&&!o.apps.contains(d))no="이미 같은 버전 "+d.name;   // the USB update's own rule (UsbBundle.newer) said no
        if(no!=null)throw new IOException(no);
        o.apps.retainAll(java.util.Collections.singletonList(d));   // one at a time: the other one is a transfer of its own
        if(out!=null)out[0]=o;
        return d;
    }
    static final BtUpdate.Check CHECK=new BtUpdate.Check(){
        public void first(File dir,String sha,long size)throws Exception{
            UsbBundle.App d=offer(dir,null,false);
            if(!d.sha256.equals(sha)||d.bytes!=size)throw new IOException("서명 정보와 다른 파일");}
        public String full(File dir)throws Exception{
            UsbInstaller.Offer[] o=new UsbInstaller.Offer[1];
            File f=new File(dir,"dashboard.apk");
            UsbBundle.App d=offer(dir,null,false);   // the file's name in the manifest, then the whole check with the file there
            if(!d.file.equals("dashboard.apk"))if(!f.renameTo(new File(dir,d.file)))throw new IOException("저장 실패");
            f=new File(dir,d.file);d=offer(dir,o,true);
            o[0].bundle.checkApk(f,d);   // size, sha256, one signer = the manifest's = the installed app's (check), every entry
            android.content.pm.PackageInfo a=app.getPackageManager().getPackageArchiveInfo(f.getPath(),0);
            if(a==null||!d.packageName.equals(a.packageName)||a.versionCode!=d.version||!d.name.equals(a.versionName))throw new IOException("패키지 · 버전 다름");
            return d.name;}
        public long free(File dir){android.os.StatFs s=new android.os.StatFs(dir.getPath());return (long)s.getAvailableBlocks()*s.getBlockSize();}
    };

    /** 이전 버전으로 (I1): the APK installed before the phone's install, one kept. bt-prev/prev.apk + prev.txt (name, sha256),
     *  readable by the package manager and by the PC installer's shell (install.ps1 9번: pm install -r -d). */
    static File prevDir(){return new File(app.getFilesDir(),"bt-prev");}
    static String[] prev(){String[] k=BtUpdate.read(new File(prevDir(),"prev.txt"));return k!=null&&k.length>=2&&new File(prevDir(),"prev.apk").isFile()?k:null;}
    static void forget(){File[] fs=prevDir().listFiles();if(fs!=null)for(File f:fs)f.delete();BtUpdate.prevName=null;}
    /** The installed APK copied before it is replaced (seconds, the install's thread), beside the kept one until the new build
     *  runs (BtUpdate.settle, start). Failing keeps the older one. */
    static void keepPrev(){
        File src=BtUpdate.appFile;if(src==null||BtUpdate.appSha==null)return;
        File d=prevDir();new File(d,"prev.tmp").delete();   // an older build's, cut short
        if(!BtUpdate.keepNext(d,src,BtUpdate.appName,BtUpdate.appSha,CHECK.free(app.getFilesDir())))return;
        app.getFilesDir().setExecutable(true,false);d.setExecutable(true,false);d.setReadable(true,false);BtUpdate.nextApk(d).setReadable(true,false);
        android.util.Log.i("VehicleDash","BTUP prev kept "+BtUpdate.appName);
    }

    /** Main thread, once per engine state (VehicleDash.engineMain): checked and parked → the question on the screen, once a
     *  stop for one file (BtUpdate.asks); moving again → it goes, the install waits for the next stop. */
    public static void tick(float kmh){
        if(app==null)return;
        String st=BtUpdate.state();boolean parked=!Float.isNaN(kmh)&&kmh<1;   // a stop the speed signal shows now: no speed (hscan stale, ACC) is not one
        if(Float.isNaN(kmh)&&bench())parked=true;   // 시험 창구: a bench unit never has a speed
        if(!parked&&st.equals("ask")){BtUpdate.to("park");dismiss();}
        if(BtUpdate.asks(parked))ask();
    }
    private static void dismiss(){if(asking!=null){try{asking.dismiss();}catch(RuntimeException e){/* gone */}asking=null;}}
    private static void ask(){
        final String n=BtUpdate.name();final boolean hub=BtUpdate.hub();
        try{android.app.AlertDialog d=new Win(app)
                .setTitle(com.veloster.i18n.UiText.t(BtUpdate.back()?"이전 버전으로":"폰에서 받은 새 버전"))
                .setMessage((hub?com.veloster.i18n.UiText.t("내 앱")+" "+BtUpdate.hubName:myName())+" → "+n+"\n"+com.veloster.i18n.UiText.t(hub?"설치 중 내 앱 잠시 닫힘":"설치 중 계기판 잠시 닫힘"))
                .setPositiveButton(com.veloster.i18n.UiText.t("설치"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface x,int w){asking=null;install();}})
                .setNegativeButton(com.veloster.i18n.UiText.t("나중에"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface x,int w){asking=null;BtUpdate.to("park");CarOutlet.reply(BtUpdate.status());}})
                .setCancelable(false).create();
            d.getWindow().setType(android.view.WindowManager.LayoutParams.TYPE_SYSTEM_ALERT);d.show();asking=d;
            CarOutlet.reply(BtUpdate.status());}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","BTUP ask: "+e);BtUpdate.to("park");}
    }
    /** After the tap: the dashboard through My Apps' silent install (INSTALL_PACKAGES, hidden installPackage on API 17); refused,
     *  the system installer screen with the checked copy. Replacing this app ends the process: the result comes from start(). */
    static void install(){
        BtUpdate.to("install");CarOutlet.reply(BtUpdate.status());
        if(BtUpdate.back()){installPrev();return;}
        new Thread("bt-update-install"){public void run(){
            UsbInstaller inst=new UsbInstaller(app);UsbInstaller.Offer[] o=new UsbInstaller.Offer[1];
            try{UsbBundle.App d=offer(BtUpdate.dir,o,true);
                if(o[0].otherSigner){told(false,"시험 창구 · 설치 건너뜀 (서명 다름)");return;}   // bench only: checked and sent, not installed
                boolean hub=BtUpdate.hub();
                app.getSharedPreferences(PREFS,0).edit().putString("pending",d.name+"\n"+d.sha256+(hub?"\nhub":"")).commit();
                android.util.Log.i("VehicleDash","BTUP install "+(hub?"hub ":"")+d.name);
                if(!hub)keepPrev();
                inst.install(o[0],new UsbInstaller.Progress(){public void step(int a,int p){}public void percent(int p){}});
                app.getSharedPreferences(PREFS,0).edit().remove("pending").commit();if(hub)hubSelf();else BtUpdate.settle(prevDir(),d.sha256);told(true,d.name);}   // only when the process lived through it
            catch(Exception e){app.getSharedPreferences(PREFS,0).edit().remove("pending").commit();
                if(UsbInstaller.refused(e)&&o[0]!=null)try{   // no INSTALL_PACKAGES: the stock installer screen, one tap
                    android.content.Intent i=inst.installerIntent(o[0],o[0].apps.get(0));
                    app.getSharedPreferences(PREFS,0).edit().putString("pending",o[0].apps.get(0).name+"\n"+o[0].apps.get(0).sha256+(BtUpdate.hub()?"\nhub":"")).commit();
                    app.startActivity(i);BtUpdate.to("park");CarOutlet.reply(BtUpdate.status());android.util.Log.i("VehicleDash","BTUP silent install refused, installer screen: "+e);return;}   // not installed there: the next stop asks again
                    catch(Exception x){e=x;}
                if(!BtUpdate.hub())BtUpdate.dropNext(prevDir());   // nothing was replaced: the kept one stays
                told(false,"설치 실패 · "+(e.getMessage()==null?e.toString():e.getMessage()));}}}.start();
    }
    /** 이전 버전으로: the kept APK, same checks a received one gets that fit (sha256 as kept, package, our certificate by the
     *  package manager), installed over a newer versionCode (INSTALL_ALLOW_DOWNGRADE). 실차 확인 남음 (12-19). */
    private static void installPrev(){
        new Thread("bt-update-prev"){public void run(){
            BtUpdate.dropNext(prevDir());
            try{String[] k=prev();if(k==null)throw new IOException("보관본 없음");
                File f=new File(prevDir(),"prev.apk");
                if(!k[1].equalsIgnoreCase(BtUpdate.sha256(f)))throw new IOException("보관본 손상");
                android.content.pm.PackageInfo a=app.getPackageManager().getPackageArchiveInfo(f.getPath(),0);
                if(a==null||!UsbBundle.DASHBOARD.equals(a.packageName)||!k[0].equals(a.versionName))throw new IOException("패키지 · 버전 다름");
                app.getSharedPreferences(PREFS,0).edit().putString("pending",k[0]+"\n"+k[1]).commit();
                android.util.Log.i("VehicleDash","BTUP prev install "+k[0]);
                new UsbInstaller(app).installOne(f,a.packageName,a.versionCode,a.versionName,UsbInstaller.INSTALL_REPLACE_EXISTING|UsbInstaller.INSTALL_ALLOW_DOWNGRADE);
                app.getSharedPreferences(PREFS,0).edit().remove("pending").commit();told(true,k[0]);}
            catch(Exception e){app.getSharedPreferences(PREFS,0).edit().remove("pending").commit();
                told(false,"이전 버전 설치 실패 · "+(e.getMessage()==null?e.toString():e.getMessage()));}}}.start();
    }
}
