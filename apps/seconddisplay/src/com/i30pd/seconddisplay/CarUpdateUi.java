package com.i30pd.seconddisplay;

import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 설정 → 업데이트, the car's card (CarUpdate; owner 12-10 B안 "시스템 업데이트형", UpdateCard): the chosen channel's build
 *  (정식 | 테스트 in the card; each channel keeps its newest, CarUpdate.KEEP, a switch fetches nothing it has) against the car's,
 *  the step it is at (받기 → 차로 보내기 → 차에서 설치) and one button: 받기 (a later build not on the phone), 차로 보내기,
 *  취소 while it moves, 다시 보내기 once sent or cut (the build the car has part of no longer on the phone: 차로 보내기, the newest); the car has it: 최신, the button dim; no car: 차 연결 없음, dim.
 *  차로 보내기 reads the bundle again (CarUpdate.extract: signed manifest, the dashboard in it, the APK's sha256) and, when the
 *  car's own rule lets it go, sends the parts over Bluetooth with the bar, MB and the time left; one that may not go says why
 *  in the card. A send cut by the link is 보내기 실패 and goes on by itself when the car is back. The build's 업데이트 내역 (from
 *  its APK, kept beside the zip) folded under the button. Nothing is picked by hand: the phone fetches the release's bundle
 *  by itself on an unmetered network (Wi-Fi) at most every 6 h, checks its size and sha256 and keeps it. The phone in the
 *  car often has no internet: then the kept build is all there is, and sending needs none. The car away: against the car
 *  last seen. Under it 내 앱's small card (hubCard, owner 12-30): the same bundle, channel, send and steps; a car whose dashboard does
 *  not take it (no "hub" in its line) has no such card. 속도 측정 and the line gaps sit at the top with 새 버전 확인, never folded (probeRows, owner 12-10). */
final class CarUpdateUi {
    private final MainActivity a;
    final CarUpdate up=new CarUpdate(new CarUpdate.Log(){public void i(String s){Log.i(MainActivity.TAG,s);}});
    /** The car's last {"up"} line (reader thread writes). */
    volatile Map<String,String> car;
    /** The release last seen (kept in prefs car_rel: what to fetch when Wi-Fi is back). */
    private volatile CarUpdate.Rel rel;
    /** The bundles on the phone, the newest fetch first (prefs car_kept; replaced whole, never changed in place). */
    private volatile List<CarUpdate.Kept> shelf;
    /** What the work thread is at: "fetch", "probe", or the APK sha256 of the build being read and sent. */
    private volatile String job;
    private volatile String relState,msg,speed;private volatile boolean relChecking,resume;
    private Thread work;
    /** The update key's public half (My Apps' UsbUpdateKey: what the car checks the manifest with); tests put their own. */
    java.security.PublicKey key;
    private java.security.PublicKey key()throws IOException{
        if(key==null)try{key=com.veloster.carplayhub.usb.UsbBundle.key(com.veloster.carplayhub.usb.UsbUpdateKey.DER);}catch(java.security.GeneralSecurityException e){throw new IOException("서명 확인 실패");}
        return key;}
    /** 자동 확인 at most this often: 6 h, 테스트 1 h (12-17: a test published 3 h before still read 최신). */
    static final long AUTO_MS=6*3600000L,AUTO_TEST_MS=3600000L;
    /** Test path (--es carrel name, debug builds): the release JSON from files/name, not GitHub (the API 24 emulator has no
     *  trust anchor for it). */
    String relFile;
    CarUpdateUi(MainActivity a){this.a=a;speed=a.prefs.getString("car_speed",null);rel=CarUpdate.Rel.load(a.prefs.getString("car_rel",null));
        // once at the start: a file gone (storage cleared) not listed, the older ones an app before 0.37 kept deleted
        shelf=CarUpdate.tidy(dir(),CarUpdate.shelf(a.prefs.getString("car_kept",null)),sending());
        a.prefs.edit().putString("car_kept",CarUpdate.lines(shelf)).apply();
        final File old=new File(dir(),"bundle.zip");   // the one bundle a phone app before 0.22 kept: onto the shelf
        if(old.isFile()){job="fetch";up.phase="확인 중";work=new Thread("car-keep"){public void run(){
            try{keep(old,old.length(),com.veloster.vehicle.BtUpdate.sha256(old));}catch(IOException|RuntimeException e){old.delete();}
            finally{CarUpdateUi.this.a.prefs.edit().remove("car_zip_ok").apply();refresh();}}};work.start();}
    }

    private File dir(){return new File(a.getExternalFilesDir(null),"carupdate");}
    /** The car as it is now, else as it was when last seen (prefs car_last: app, code, built, apk). */
    private Map<String,String> seen(){Map<String,String> c=car;if(c!=null)return c;
        String[] f=a.prefs.getString("car_last","").split("\n");if(f.length<4)return null;
        c=new HashMap<String,String>();c.put("app",f[0]);c.put("code",f[1]);c.put("built",f[2]);c.put("apk",f[3].trim());if(f.length>4&&!f[4].trim().isEmpty())c.put("news",f[4].trim());
        if(f.length>7){c.put("hub",f[5].trim());c.put("hubcode",f[6].trim());c.put("hubapk",f[7].trim());}return c;}
    /** The release's dashboard is the one on the car. */
    private boolean dashOnCar(CarUpdate.Rel r){Map<String,String> c=seen();return r!=null&&c!=null&&r.apkSha.equals(c.get("apk"));}
    /** Both of the release's builds are on the car (My Apps: where the car takes it): nothing to fetch. */
    private boolean onCar(CarUpdate.Rel r){Map<String,String> c=seen();if(!dashOnCar(r))return false;
        String h=c.get("hub");return h==null||h.isEmpty()||r.hubSha==null||r.hubSha.equals(c.get("hubapk"));}
    /** The release's bundle is not the kept one, by either of its two builds. */
    private boolean needs(CarUpdate.Rel r){CarUpdate.Kept k=keptFor(r);return CarUpdate.need(k,r,hubOf(k));}
    /** My Apps in a kept bundle (its manifest read once), null: none. */
    private String hubFor;private CarUpdate.Kept hubIs;
    private synchronized CarUpdate.Kept hubOf(CarUpdate.Kept k){
        if(k==null)return null;if(!k.zipSha.equals(hubFor)){try{hubIs=CarUpdate.hubOf(dir(),k,key());}catch(IOException e){hubIs=null;}hubFor=k.zipSha;}
        return hubIs;}
    /** The chosen channel's My Apps: in its kept bundle. */
    private CarUpdate.Kept hubKept(){return hubOf(CarUpdate.newest(shelf,test()?"test":"stable"));}
    private boolean test(){Map<String,String> c=car;String ch=a.prefs.getString("car_ch",null),app=c!=null?c.get("app"):a.prefs.getString("car_app",null);
        return ch!=null?ch.equals("test"):app!=null&&app.startsWith("test-");}   // 자동: the channel the car's build came from
    private boolean wifi(){try{android.net.ConnectivityManager m=(android.net.ConnectivityManager)a.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
        return a.online()&&!m.isActiveNetworkMetered();}catch(RuntimeException e){return false;}}
    private static String at(long ms){return new java.text.SimpleDateFormat("MM-dd HH:mm",Locale.US).format(new java.util.Date(ms));}
    /** The channel's name on the screen. */
    private CarUpdate.Kept keptFor(CarUpdate.Rel r){return r==null?null:CarUpdate.newest(shelf,r.ch());}
    private String offlineText(){long t=a.prefs.getLong("car_rel_at",0);return "오프라인"+(t>0?" · 마지막 확인 "+at(t):"");}

    /** An {"up"} line (reader thread). */
    void line(Frame f){
        if(CarUpdate.unnamed(f.fields,car==null&&asks>0)&&asks<CarUpdate.ASKS&&a.board!=null){asks++;final Transport.Link l=a.link;
            a.board.postDelayed(new Runnable(){public void run(){if(l!=null&&a.link==l)a.send("{\"cmd\":\"up\",\"a\":\"ask\"}");}},CarUpdate.ASK_MS);return;}
        Map<String,String> was=car,c=CarUpdate.merge(f.fields,was,up.lastSha);boolean first=was==null;
        car=c;up.line(c);
        String u=c.get("up");   // the car's install result, once each (it repeats it at every connection): a short note
        if("done".equals(u)||"fail".equals(u)){final String what=CarUpdate.aboutHub(c)?"내 앱":"차";String told=(CarUpdate.aboutHub(c)?"hub ":"")+u+":"+("done".equals(u)?c.get("name"):c.get("why"));
            if(!told.equals(a.prefs.getString("car_up_told",null))){a.prefs.edit().putString("car_up_told",told).apply();
                a.toast("done".equals(u)?what+" 업데이트 완료 · "+c.get("name"):what+" 업데이트 실패 · "+c.get("why"));}}
        String app=c.get("app");
        if(app!=null&&(first||!app.equals(was.get("app"))||c.get("hub")!=null&&!(c.get("hub")+c.get("hubapk")).equals(was.get("hub")+was.get("hubapk"))))a.prefs.edit().putString("car_app",app).putString("car_last",app+"\n"+CarUpdate.num(c,"code")+"\n"+CarUpdate.num(c,"built")+"\n"+c.get("apk")+"\n"+(c.get("news")==null?"":c.get("news"))+(c.get("hub")==null?"":"\n"+c.get("hub")+"\n"+CarUpdate.num(c,"hubcode")+"\n"+c.get("hubapk"))).apply();   // news: the car's newest 업데이트 내역 (newer)
        if(first)auto();
        if("recv".equals(c.get("up"))&&!busy()&&(resume||c.get("sha")!=null&&c.get("sha").equals(sending()))){   // the car is back and says how far: on from there (owner 12-10: also after this app was closed mid-send, not only by a tap)
            CarUpdate.Kept k=next(c),h=hubKept();if(CarUpdate.resumes(c,k))ask(k,up.bg);else if(CarUpdate.resumes(c,h))askHub(up.bg);else sent();}   // that build gone from the phone, or the other channel chosen: nothing to go on with (presend, or a tap, sends the newest)
        if("done".equals(c.get("up"))&&!busy()){new File(dir(),"dashboard.apk").delete();sent();}   // installed: what was sent goes, the newest bundle stays listed (차에 설치됨)
        presend();
        refresh();
    }
    /** 미리 보내기 (B1, owner 12-19, on by default): the car connected with nothing under way, a kept build of the chosen channel
     *  later than the car's and not said no to (취소, a refusal: prefs car_presend_no): sent in the link's gaps (CarUpdate.bg),
     *  the car checks it and asks at its next stop (BtInstall.tick), as after 차로 보내기. */
    void presend(){
        Map<String,String> c=car;if(c==null||a.link==null||busy()||!a.prefs.getBoolean("car_presend",true))return;
        String no=a.prefs.getString("car_presend_no",null),last=a.prefs.getString("car_presend_sha",null);
        CarUpdate.Kept k=CarUpdate.settled(c)?CarUpdate.presend(CarUpdate.dashCar(c),shelf,test()?"test":"stable",no,last):null;
        if(k==null){   // then My Apps (the dashboard first, as the USB update does)
            CarUpdate.Kept h=CarUpdate.presendHub(c,hubKept(),no,a.prefs.getString("car_presend_hub",null));if(h==null)return;
            a.prefs.edit().putString("car_presend_hub",h.apkSha).apply();Log.i(MainActivity.TAG,"BTUP presend hub "+h.name);askHub(true);return;}
        a.prefs.edit().putString("car_presend_sha",k.apkSha).apply();
        Log.i(MainActivity.TAG,"BTUP presend "+k.name);ask(k,true);
    }
    private CarUpdate.Kept next(Map<String,String> c){return CarUpdate.next(c,shelf,test()?"test":"stable");}
    /** Not by itself again (취소, 거부, 이전 버전으로): a tap still sends it. */
    private void no(String sha){a.prefs.edit().putString("car_presend_no",CarUpdate.refused(a.prefs.getString("car_presend_no",null),sha)).apply();}
    private boolean busy(){Thread w=work;return w!=null&&w.isAlive();}
    /** The link gone: as 취소 for a speed test under way (owner 12-10: the same clean end). */
    void offline(){car=null;asks=0;lost=true;cancelProbe();}
    /** Asked again on this link for the car's name (CarUpdate.unnamed). */
    private volatile int asks;
    /** The link went during a speed test: what got through is shown, not 취소됨 (12-21 실차). */
    private volatile boolean lost;

    /** At the start, every 30 s with the phone app's own check (it returns early until due), when a network comes up
     *  (MainActivity's receiver) and when the car connects: on Wi-Fi only, at most every 6 h (테스트 1 h) unless the release's bundle is neither kept nor the car's build, the release and its bundle. Never on mobile data,
     *  never offline. */
    void auto(){
        if(relFile!=null||!wifi())return;
        if(System.currentTimeMillis()-a.prefs.getLong("car_rel_at",0)<every()&&(!needs(rel)||onCar(rel)||rests(rel)))return;
        check(false);
    }

    private long every(){return test()?AUTO_TEST_MS:AUTO_MS;}
    /** Stopped by the user or failed a while ago: not fetched by itself yet (12-26: 취소 came back within 30 s, a failure fetched
     *  the whole bundle every 30 s). */
    private boolean rests(CarUpdate.Rel r){return CarUpdate.rests(a.prefs.getString("car_rest",null),r.zipSha,System.currentTimeMillis(),every());}
    private void refresh(){a.runOnUiThread(new Runnable(){public void run(){if(a.screen!=null&&a.screen.open()&&a.screen.group==SettingsScreen.UPDATE)a.screen.refresh();}});}
    private final Runnable tick=new Runnable(){public void run(){refresh();if(busy())a.board.postDelayed(this,500);}};
    private void go(String what,Thread t){if(what.equals("fetch")||what.equals("probe"))hubJob=false;job=what;work=t;t.start();if(a.board!=null)a.board.post(tick);}

    /** The car's card (UpdateCard, owner 12-10 B안): the chosen channel's build (the one being sent, else the channel's kept
     *  one, else the release not fetched yet) against the car's, the step it is at and the one button for it: 받기 · 차로
     *  보내기 · 취소 · 다시 보내기; the car has it: 최신, the button dim; no car: 차 연결 없음, the button dim. */
    void rows(List<String> it,List<Runnable> ac){
        final Map<String,String> said=car,live=CarUpdate.dashCar(said),c=seen();final boolean busy=busy();final String j=job;final boolean t=test();
        final boolean hubBusy=busy&&hubJob||said!=null&&CarUpdate.aboutHub(said)&&!CarUpdate.settled(said);   // My Apps on its way: the dashboard waits
        final CarUpdate.Rel r=rel!=null&&rel.ch().equals(t?"test":"stable")?rel:null;
        CarUpdate.Kept k0=null;if(busy&&j!=null)for(CarUpdate.Kept x:shelf)if(x.apkSha.equals(j))k0=x;
        if(k0==null)k0=CarUpdate.next(live,shelf,t?"test":"stable");final CarUpdate.Kept k=k0;
        String u=live==null?null:live.get("up");
        UpdateCard d=new UpdateCard(a);d.name="차 대시보드";d.sub="지금 "+(c==null||c.get("app")==null?"—":c.get("app"));
        d.seg=t?1:0;
        if(!busy)d.segTap=new Runnable[]{chTap(false),chTap(true)};   // a send or fetch under way: its channel stays
        if(busy&&"fetch".equals(j)){   // 1 받기, under way
            d.chip="받는 중";d.big=r!=null?r.title:"—";d.step=0;
            d.bar=up.size>0?(float)up.have/up.size:2;d.bigSub=up.size>0?mb(up.have)+" / "+mb(up.size)+left():up.phase;
            d.btn="취소";d.btnKind=UpdateCard.QUIET;d.btnTap=new Runnable(){public void run(){up.stop=true;}};}
        else if(k!=null&&busy&&k.apkSha.equals(j)){   // 2 차로 보내기, under way
            d.chip=up.bg?"미리 보내는 중":"보내는 중";d.big=k.name;d.step=1;
            d.bar=up.running&&up.size>0?(float)up.have/up.size:2;d.bigSub=up.running&&up.size>0?mb(up.have)+" / "+mb(up.size)+left():up.phase;
            d.btn="취소";d.btnKind=UpdateCard.QUIET;d.btnTap=new Runnable(){public void run(){no(k.apkSha);up.stop=true;resume=false;}};}   // 취소: not by itself again for this build
        else if(k!=null&&live!=null&&(u!=null&&(u.equals("check")||u.equals("park")||u.equals("ask")||u.equals("install")))){   // 3 차에서 설치: the car has one
            d.chip="보냄";d.chipKind=UpdateCard.OK;d.big=live.get("name")!=null?live.get("name"):k.name;d.step=2;
            d.note=u.equals("check")?"차에서 확인 중":u.equals("install")?"설치 중":"정차 후 차 화면의 설치 누르기";
            final boolean over=CarUpdate.over(live,k),same=k.name.equals(live.get("name"));   // a later one kept meanwhile: named, so what replaces what is seen
            d.btn=over&&!same?"차로 보내기":"다시 보내기";if(over&&!same)d.bigSub="받은 버전 "+k.name;d.btnKind=over?UpdateCard.GHOST:UpdateCard.DIM;
            if(d.btnKind==UpdateCard.GHOST)d.btnTap=new Runnable(){public void run(){ask(k);}};}
        else if(r!=null&&CarUpdate.need(k,r)&&!dashOnCar(r)&&(k==null||CarUpdate.state(c,k)!=CarUpdate.NEW)){   // 1 받기: a later build than the one kept
            d.chip="새 버전";d.big=r.title;d.bigSub=mb(r.zipSize);d.step=0;d.btn="받기";
            if(relFile!=null||a.online())d.btnTap=new Runnable(){public void run(){prefetch(r);}};
            else{d.btnKind=UpdateCard.DIM;d.note=offlineText();}}
        else if(k!=null){
            int st=CarUpdate.state(c,k);d.big=k.name;d.bigSub=mb(k.zipSize)+" · 받은 버전";   // owner 12-12: 받아 둠 → 받은 버전
            if(st==CarUpdate.ON_CAR||st==CarUpdate.OLD){d.chip="최신";d.chipKind=UpdateCard.OK;d.step=3;d.bigSub=st==CarUpdate.ON_CAR?"차에 설치됨":"차에 더 새 버전";d.btn="최신 버전";d.btnKind=UpdateCard.DIM;}
            else if(live==null){d.chip="차 연결 없음";d.chipKind=UpdateCard.WARN;d.step=1;d.btn="차로 보내기";d.btnKind=UpdateCard.DIM;d.note="차 연결 필요";}
            else if(st==CarUpdate.NEW){d.chip="새 버전";d.step=1;
                d.btn=CarUpdate.resumes(live,k)?"다시 보내기":"차로 보내기";d.btnTap=new Runnable(){public void run(){ask(k);}};}   // 다시: a send the link cut or 취소, on from where the car has it; the car's part of another file: this one from the start
            else{d.chip=st==CarUpdate.OTHER?"다른 버전":null;d.btn="차로 보내기";d.btnKind=UpdateCard.DIM;
                if(st==CarUpdate.UNKNOWN)d.note="차에서 받을 수 없음";}}   // a dashboard without 폰으로 차 앱 업데이트 says nothing of itself
        else{   // nothing kept, the release the car's or not known
            if(r!=null&&dashOnCar(r)){d.chip="최신";d.chipKind=UpdateCard.OK;d.big=c.get("app");d.bigSub="차에 설치됨";d.step=3;d.btn="최신 버전";d.btnKind=UpdateCard.DIM;}
            else{d.big="—";d.bigSub="저장된 버전 없음";d.btn=relChecking?"확인 중":"새 버전 확인";d.btnKind=UpdateCard.GHOST;
                if(!relChecking)d.btnTap=new Runnable(){public void run(){check(true);}};
                d.note=relState!=null?relState:relFile!=null||a.online()?"Wi-Fi에서 자동 받기":offlineText();d.noteWarn=false;}}
        if(live==null&&d.chip==null){d.chip="차 연결 없음";d.chipKind=UpdateCard.WARN;}
        // what went wrong last, or the car's 실패 (the car's line says it already when its why is in msg)
        String why=live!=null&&"fail".equals(u)?carState(live):null;
        if(!busy&&(msg!=null&&!msgHub||why!=null)){d.note=why!=null?why:msg;d.noteWarn=true;}
        if(hubBusy&&d.btnTap!=null){d.btnTap=null;d.btnKind=UpdateCard.DIM;if(d.note==null)d.note="내 앱 업데이트 후 가능";}
        if(k!=null&&d.big!=null&&d.big.equals(k.name)){   // owner 12-10: the kept build's 업데이트 내역 above the car's own (newer), the phone app's list shape
            final List<com.veloster.vehicle.Changes.Entry> news=CarUpdate.newer(news(k),c==null?null:c.get("news"));
            if(!news.isEmpty()){List<String> l=news.get(0).lines("ko".equals(com.veloster.i18n.UiText.language()));
                d.log=l.subList(0,Math.min(2,l.size())).toArray(new String[0]);
                final String nm=k.name;d.more=new Runnable(){public void run(){a.newsDialog("차 업데이트 내역 · "+nm,news);}};}}
        d.put(it,ac);
        hubCard(it,ac,r);
    }
    /** 내 앱's small card (owner 12-30): its build on the car → the one in the channel's kept bundle, one button, the send's bar and the
     *  step it is at. The car away: as last seen, the button dim. Not there at all for a car that does not take it. */
    private void hubCard(List<String> it,List<Runnable> ac,final CarUpdate.Rel r){
        final Map<String,String> said=car,c=CarUpdate.hubCar(seen());if(c==null)return;
        final boolean busy=busy(),mine=CarUpdate.aboutHub(said);final CarUpdate.Kept z=CarUpdate.newest(shelf,test()?"test":"stable"),h=hubKept();
        final String now=c.get("app"),u=said==null?null:said.get("up");
        UpdateCard d=new UpdateCard(a);d.small=true;d.asset="hub_icon.png";d.name="내 앱";d.sub=now;
        if(now.isEmpty()){d.sub="설치 안 됨";d.note="처음에는 설치기로 설치";d.put(it,ac);return;}
        if(busy&&hubJob){
            d.sub=now+(h==null?"":" → "+h.name);d.bar=up.running&&up.size>0?(float)up.have/up.size:2;d.bigSub=up.running&&up.size>0?mb(up.have)+" / "+mb(up.size)+left():up.phase;
            d.btn="취소";d.btnKind=UpdateCard.QUIET;final String sha=job;d.btnTap=new Runnable(){public void run(){no(sha);up.stop=true;resume=false;}};}
        else if(mine&&!CarUpdate.settled(said)){
            d.sub=now+" → "+said.get("name");d.note="check".equals(u)?"차에서 확인 중":"install".equals(u)?"설치 중":"정차 후 차 화면의 설치 누르기";
            if("check".equals(u))d.sub=now;}   // the car names it once it is checked
        else if(h!=null&&CarUpdate.state(c,h)==CarUpdate.NEW){
            d.sub=now+" → "+h.name;d.btn=CarUpdate.resumes(said,h)?"다시 보내기":"차로 보내기";
            if(said!=null&&!busy&&CarUpdate.settled(said))d.btnTap=new Runnable(){public void run(){askHub(false);}};
            else{d.btnKind=UpdateCard.DIM;if(said!=null&&!CarUpdate.settled(said))d.note="계기판 설치 후 가능";else if(said==null)d.note="차 연결 필요";}}
        else if(r!=null&&CarUpdate.need(z,r,h)&&!onCar(r)&&(!CarUpdate.need(z,r)||dashOnCar(r))){   // only My Apps is new in the release (else the card above has 받기)
            d.sub=now+" · 새 버전 있음";d.btn="받기";
            if(!busy&&(relFile!=null||a.online()))d.btnTap=new Runnable(){public void run(){prefetch(r);}};else d.btnKind=UpdateCard.DIM;}
        else if(h!=null||r!=null&&r.hubSha!=null&&r.hubSha.equals(c.get("apk")))d.sub=now+" · 최신";
        String why=mine&&"fail".equals(u)&&(h==null||CarUpdate.state(c,h)==CarUpdate.NEW)?carState(said):null;   // refused, then put on another way (12-30, K88): over
        if(!busy&&(msg!=null&&msgHub||why!=null)){d.note=why!=null?why:msg;d.noteWarn=true;}
        d.put(it,ac);
    }
    /** The work thread sends My Apps, not the dashboard; msg is about My Apps. */
    private volatile boolean hubJob,msgHub;
    /** 업데이트's top rows of the car (owner 12-10, never folded): 속도 측정 (취소 while it runs, how far under it), and the line
     *  gaps of a send or test under way. */
    static final boolean SPEED_PROBE=true;   // 속도 측정's button: hidden in 정식 (false there, owner 12-21)
    void probeRows(List<String> it,List<Runnable> ac){
        final boolean busy=busy(),on=busy&&"probe".equals(job);
        if(!SPEED_PROBE){}
        else if(a.link==null)put(it,ac,"⊘ 속도 측정: 차 연결 없음",null);
        else if(on){put(it,ac,"속도 측정: 취소",new Runnable(){public void run(){cancelProbe();}});put(it,ac,"· "+progress(),null);}
        else put(it,ac,"속도 측정: "+(speed==null?"1 MB 왕복":speed),new Runnable(){public void run(){probe();}});
        final boolean pre=a.prefs.getBoolean("car_presend",true);   // 미리 보내기 (B1)
        put(it,ac,"차 업데이트 미리 보내기: "+(pre?"켬":"끔"),new Runnable(){public void run(){a.prefs.edit().putBoolean("car_presend",!pre).remove("car_presend_no").apply();if(!pre)presend();refresh();}});
        if(busy&&up.gapN>0)put(it,ac,"수신 간격: "+up.gaps(),null);
        final Map<String,String> c=car;final String pv=c==null?null:c.get("prev");   // 이전 버전으로 (I1): the build the car kept; the car asks at its next stop
        if(pv!=null&&!busy){String u=c.get("up");final boolean free=u==null||u.equals("idle")||u.equals("done")||u.equals("fail")||u.equals("recv");   // recv: a part left, not a send under way (busy); the car drops it
            put(it,ac,(free?"":"⊘ ")+"이전 버전으로: "+pv,free?new Runnable(){public void run(){Log.i(MainActivity.TAG,"BTUP prev "+pv);
                CarUpdate.Kept nk=CarUpdate.newest(shelf,test()?"test":"stable");if(nk!=null)no(nk.apkSha);   // not sent straight back by 미리 보내기
                a.send("{\"cmd\":\"up\",\"a\":\"prev\"}");a.toast("정차 후 차 화면에서 설치");}}:null);}
    }
    boolean checking(){return relChecking;}
    /** 정식 / 테스트 tapped: that channel (its kept build shown at once, nothing fetched it has), then its release asked. */
    private Runnable chTap(final boolean toTest){return new Runnable(){public void run(){
        if(busy()||test()==toTest)return;
        a.prefs.edit().putString("car_ch",toTest?"test":"stable").remove("car_rel").apply();rel=null;msg=null;relState=null;check(true);}};}
    private static String mb(long b){return String.format(Locale.US,"%.1f MB",b/1048576.0);}
    private String left(){long eta=up.eta();return up.size>0&&eta>=0?String.format(Locale.US," · 남은 시간 %d:%02d",eta/60,eta%60):"";}
    /** A kept build's own 업데이트 내역 (carupdate/<zip>.txt, written when it was kept or read), the car's section. */
    private String newsFor;private List<com.veloster.vehicle.Changes.Entry> newsList;
    private List<com.veloster.vehicle.Changes.Entry> news(CarUpdate.Kept k){
        if(!k.zipSha.equals(newsFor)){newsFor=k.zipSha;String s=null;
            try{s=file(new File(dir(),CarUpdate.newsFile(k)));}catch(IOException e){/* none: a build before 업데이트 내역, or kept before 0.48 */}
            newsList=com.veloster.vehicle.Changes.parse(s,com.veloster.vehicle.Changes.CAR);}
        return newsList;}
    private static void put(List<String> it,List<Runnable> ac,String s,Runnable r){it.add(s);ac.add(r);}
    /** The work under way in a few words: its phase, % once its size is known, KB/s, the time left. */
    private String progress(){long eta=up.eta();
        return up.phase+(up.size>0?" "+up.have*100/up.size+" %":"")+(up.kbs>0?String.format(Locale.US," · %.0f KB/s",up.kbs):"")+(up.size>0&&eta>=0?String.format(Locale.US," · 남은 시간 %d:%02d",eta/60,eta%60):"");}
    /** The car's state in a few words; null when there is nothing to say. */
    static String carState(Map<String,String> c){
        String u=c.get("up");if(u==null)return null;
        if(u.equals("recv"))return String.format(Locale.US,"받음 %.1f / %.1f MB",num(c,"have")/1048576.0,num(c,"size")/1048576.0);
        if(u.equals("check"))return "확인 중";
        if(u.equals("park"))return (c.get("back")!=null?"이전 버전 · ":"")+"정차 시 설치 · "+c.get("name");
        if(u.equals("ask"))return "차 화면에서 설치 확인";
        if(u.equals("install"))return "설치 중";
        if(u.equals("done"))return "설치됨 "+c.get("name");
        if(u.equals("fail"))return "실패 · "+c.get("why");
        return null;
    }
    private static long num(Map<String,String> c,String k){return CarUpdate.num(c,k);}

    /** The release of the chosen channel (GitHub API, one small GET), then its bundle when it is neither kept nor the car's
     *  build: on Wi-Fi, or when asked (새 버전 확인). Offline: nothing, the row says so. A failure is quiet unless asked. */
    void check(final boolean manual){
        if(relChecking)return;
        if(relFile==null&&!a.online()){if(manual){relState=offlineText();refresh();}return;}   // with the phone app's own check: quiet
        relChecking=true;relState=null;refresh();
        final boolean t=test();
        new Thread("car-rel"){public void run(){
            CarUpdate.Rel got=null;boolean moved=false;
            try{CarUpdate.Rel r=CarUpdate.parse(relFile!=null?file(relFile):Update.get(CarUpdate.API+(t?"tags/test":"latest"),1<<20),t);
                if(r==null)throw new IOException("release");
                moved=t!=test();if(moved)return;   // 정식 | 테스트 tapped meanwhile: this answer is the other channel's
                rel=got=r;a.prefs.edit().putString("car_rel",r.save()).putLong("car_rel_at",System.currentTimeMillis()).apply();}
            catch(IOException|RuntimeException e){Log.i(MainActivity.TAG,"car release: "+e);moved=t!=test();relState=manual?"확인 실패":null;}
            finally{relChecking=false;refresh();
                if(moved)a.runOnUiThread(new Runnable(){public void run(){check(manual||a.prefs.getString("car_ch",null)!=null);}});}   // the chosen one is asked now: chTap's own check found this one under way
            if(got!=null&&needs(got)&&!onCar(got)&&(manual||wifi()&&!rests(got)))prefetch(got);}}.start();
    }
    /** The bundle onto the phone, kept for sending without internet. */
    private void prefetch(final CarUpdate.Rel r){
        a.runOnUiThread(new Runnable(){public void run(){
            if(busy())return;up.stop=false;fetchCh=r.ch();msgHub=false;
            go("fetch",new Thread("car-prefetch"){public void run(){
                try{fetch(r);msg=null;a.prefs.edit().remove("car_rest").apply();}
                catch(IOException|RuntimeException e){
                    if(up.stop||a.online())a.prefs.edit().putString("car_rest",CarUpdate.rest(a.prefs.getString("car_rest",null),r.zipSha,up.stop,System.currentTimeMillis(),every())).apply();   // the network went: on as soon as it is back
                    Log.i(MainActivity.TAG,"car bundle: "+e);msg=up.stop?"중지됨":a.online()?"받기 실패 · "+e.getMessage():offlineText();}
                finally{refresh();}}});}});
    }
    /** The channel of the fetch under way. */
    private volatile String fetchCh;
    /** 차에 설치: the kept bundle read and checked again, then the question. */
    private void ask(final CarUpdate.Kept k){ask(k,false);}
    /** bg: 미리 보내기 (presend), in the link's gaps; a tap sends at full speed. */
    private void ask(final CarUpdate.Kept k,boolean bg){ask(k,null,bg);}
    /** 내 앱 out of the channel's kept bundle, the same way. */
    private void askHub(boolean bg){CarUpdate.Kept z=CarUpdate.newest(shelf,test()?"test":"stable"),h=hubOf(z);if(h!=null)ask(z,h,bg);}
    /** hub: My Apps' line in k's bundle (null: the dashboard goes). */
    private void ask(final CarUpdate.Kept k,final CarUpdate.Kept hub,boolean bg){
        Log.i(MainActivity.TAG,"BTUP send "+(bg?"in the gaps":"tapped")+": "+(hub==null?k.name:"hub "+hub.name)+(busy()?" · busy "+job:"")+(a.link==null?" · no link":""));
        if(busy())return;if(a.link==null){if(!bg)a.toast("차 연결 없음");return;}
        msg=null;up.stop=false;up.bg=bg;up.phase="확인 중";up.size=0;up.kbs=0;hubJob=msgHub=hub!=null;
        go(hub==null?k.apkSha:hub.apkSha,new Thread("car-ask"){public void run(){
            CarUpdate.Bundle b=null;
            try{b=CarUpdate.extract(new File(dir(),k.file()),dir(),key(),hub==null?com.veloster.carplayhub.usb.UsbBundle.DASHBOARD:com.veloster.carplayhub.usb.UsbBundle.HUB);if(hub==null){CarUpdate.saveNews(dir(),k,b.changes);newsFor=null;}}
            catch(IOException|RuntimeException e){Log.i(MainActivity.TAG,"BTUP bundle: "+e);msg="실패 · "+e.getMessage();drop(k);}   // a kept bundle that does not read: gone, fetched again next time
            if(up.stop)sent();   // 취소 before the first part: not on by itself when the car is back either
            else if(b!=null)push(b);   // owner 12-10 B안: no question, the card shows the car's build and this one; the car asks on its screen
            refresh();}});
    }
    /** The checked bundle in parts, on ask's thread, from where the car has it. Never past the car's rule, the resume by itself
     *  neither. */
    private void push(final CarUpdate.Bundle picked){
            String no=CarUpdate.refuse(hubJob?CarUpdate.hubCar(car):car,picked);if(no!=null){sent();msg="보낼 수 없음 · "+no;refresh();return;}
            msg=null;
            for(int tries=0;;tries++){final Transport.Link l=a.link;   // 12-20 실측: cut and back within the send's wait: on over the new link at once
            try{CarUpdate.Bundle b=picked;
                if(l==null)throw new IOException("연결 안 됨");
                resume=true;a.prefs.edit().putString("car_sending",picked.sha).apply();   // its bundle stays on the phone until this ends (a fetch meanwhile does not take it)
                CarUpdate.Link k=new CarUpdate.BinLink(){public void send(String line)throws IOException{if(up.stop)throw new IOException("중지됨");l.send(line);}
                    void send(String h,byte[] d,int o,int n)throws IOException{if(up.stop)throw new IOException("중지됨");l.send(h,d,o,n);}
                    boolean gone(){return a.link!=l;}};
                Map<String,String> c=car;up.carBin=c!=null&&"1".equals(c.get("bin"));   // 바이너리 조각: a car that says it can
                String st=up.send(k,b,300000,c!=null&&"1".equals(c.get("delta")));   // 바뀐 부분만: a car that says it can
                sent();up.note(k,"phone rtt "+a.rtt+" ms");
                Log.i(MainActivity.TAG,"BTUP car says "+st);break;}
            catch(CarUpdate.Refused e){sent();msg="거부 · "+e.getMessage();picked.apk.delete();if(up.bg)no(picked.sha);break;}
            catch(IOException e){Log.i(MainActivity.TAG,"BTUP send: "+e);
                Transport.Link now=a.link;if(!up.stop&&tries<3&&now!=null&&now!=l){Log.i(MainActivity.TAG,"BTUP send: the link is back, on");continue;}msg=up.stop?"중지됨 · 보낸 부분은 차에 남음":a.link==null?"보내기 실패 · 연결 시 이어서 보내기":"보내기 실패 · "+e.getMessage();if(up.stop)sent();else a.toast("보내기 실패");break;}   // owner 12-10: a cut send is never shown as sent
            catch(InterruptedException e){sent();break;}
            finally{refresh();}}
    }
    /** The release's bundle from GitHub: its size and sha256 as the release says (the PC installer's check), then kept. */
    private void fetch(CarUpdate.Rel r)throws IOException{
        File d=dir();d.mkdirs();File part=new File(d,"bundle.part");
        up.phase="받는 중";up.size=r.zipSize;up.have=0;up.kbs=0;
        java.net.HttpURLConnection c=relFile!=null?null:Update.open(r.zipUrl);long t0=System.currentTimeMillis();   // carrel test path: a local zip, the emulator has no TLS to GitHub
        try{InputStream in=c!=null?c.getInputStream():new java.io.FileInputStream(new File(a.getExternalFilesDir(null),"bundle-src.zip"));FileOutputStream o=new FileOutputStream(part);
            try{byte[] b=new byte[65536];int n;long got=0;while((n=in.read(b))>0){if(up.stop)throw new IOException("중지됨");o.write(b,0,n);got+=n;up.have=got;
                long ms=System.currentTimeMillis()-t0;if(ms>500)up.kbs=got/1024.0*1000/ms;if(got>r.zipSize)throw new IOException("크기 다름");}}
            finally{in.close();o.close();}}
        finally{if(c!=null)c.disconnect();}
        up.phase="확인 중";up.size=0;   // size · sha256 · signature: the row says so, not 받는 중 100 %
        keep(part,r.zipSize,r.zipSha);
    }
    /** A bundle that came (zip, of that size and sha256) onto the shelf (CarUpdate.store: whole and readable first, then the
     *  older one goes; the one being sent stays). */
    private synchronized void keep(File zip,long size,String zipSha)throws IOException{
        List<CarUpdate.Kept> l=CarUpdate.store(dir(),shelf,zip,size,zipSha,sending(),key());
        shelf=l;a.prefs.edit().putString("car_kept",CarUpdate.lines(l)).apply();
        Log.i(MainActivity.TAG,"BTUP bundle kept: "+l.get(0).name+" "+size+" B, "+l.size()+" on the phone");
        final Thread me=Thread.currentThread();   // 미리 보내기: once this fetch's thread has ended (12-23 K88: still alive here, so busy(), and nothing went until the next connection)
        if(a.board!=null)a.runOnUiThread(new Runnable(){public void run(){if(me.isAlive())a.board.postDelayed(this,200);else presend();}});   // not View.post at first: it may be before the window is up
    }
    /** The APK sha256 of the bundle being sent (prefs car_sending, set when its parts start), null: none. */
    private String sending(){return a.prefs.getString("car_sending",null);}
    /** A send is over (the car has it, refused it, or it was stopped): its bundle no longer held, the shelf down to the newest. */
    private synchronized void sent(){
        resume=false;a.prefs.edit().remove("car_sending").apply();
        shelf=CarUpdate.tidy(dir(),shelf,null);a.prefs.edit().putString("car_kept",CarUpdate.lines(shelf)).apply();
    }
    private synchronized void drop(CarUpdate.Kept k){
        List<CarUpdate.Kept> l=new java.util.ArrayList<CarUpdate.Kept>(shelf);l.remove(k);new File(dir(),k.file()).delete();new File(dir(),CarUpdate.newsFile(k)).delete();
        shelf=l;a.prefs.edit().putString("car_kept",CarUpdate.lines(l)).apply();
    }
    /** Test path (--es carkeep a.zip,b.zip, debug builds): files/NAME onto the shelf as if fetched, in that order (the last
     *  one the newest fetch). */
    void keepFiles(final String[] names){
        go("fetch",new Thread("car-keep"){public void run(){up.phase="확인 중";up.size=0;
            for(String n:names)try{File f=new File(a.getExternalFilesDir(null),n.trim());dir().mkdirs();keep(f,f.length(),com.veloster.vehicle.BtUpdate.sha256(f));}
                catch(IOException|RuntimeException e){Log.i(MainActivity.TAG,"carkeep "+n+": "+e);}
            refresh();}});
    }
    private String file(String n)throws IOException{return file(new File(a.getExternalFilesDir(null),n));}
    private static String file(File f)throws IOException{InputStream in=new java.io.FileInputStream(f);
        try{java.io.ByteArrayOutputStream o=new java.io.ByteArrayOutputStream();byte[] b=new byte[8192];int k;while((k=in.read(b))>0)o.write(b,0,k);return o.toString("UTF-8");}finally{in.close();}}

    /** 속도 측정 (1 MB each way): the screen, prefs, the phone's log and the car's. */
    void probe(){
        if(busy())return;final Transport.Link l=a.link;if(l==null){a.toast("차 연결 없음");return;}
        up.stop=false;lost=false;
        go("probe",new Thread("car-probe"){public void run(){
            try{CarUpdate.Link k=new CarUpdate.Link(){public void send(String line)throws IOException{if(up.stop)throw new IOException("중지됨");l.send(line);}};
                String s=up.probe(k);   // rtt goes to the car log (note)
                speed=s;a.prefs.edit().putString("car_speed",s).apply();up.note(k,"phone rtt "+a.rtt+" ms");}
            catch(IOException|InterruptedException e){
                if(e instanceof CarUpdate.Refused){speed="실패 · "+e.getMessage();return;}
                if(lost||!up.stop){   // the link went (its send can fail before offline comes) or the car stopped answering: what got through
                    speed=("응답 없음".equals(e.getMessage())?"응답 없음":"끊김")+" · "+up.partial();Log.i(MainActivity.TAG,"BTUP probe cut at "+up.have+", "+up.phase+": "+e.getMessage());return;}
                speed="취소됨";Log.i(MainActivity.TAG,"BTUP probe canceled at "+up.have+", "+up.phase);   // the last speed stays in prefs
                if(a.link==l)up.note(new CarUpdate.Link(){public void send(String line)throws IOException{l.send(line);}},"probe canceled");}
            finally{refresh();}}});
    }
    /** 속도 측정's 취소 (and the link gone): nothing more sent, the wait for the car's answer ends now (the send of a line under
     *  way finishes: the socket's write is not interrupted, so no line is cut). Nothing to clean on either side: CarUpdate.probe. */
    private void cancelProbe(){Thread w=work;Log.i(MainActivity.TAG,"BTUP probe cancel: job "+job+", alive "+(w!=null&&w.isAlive()));if(w==null||!w.isAlive()||!"probe".equals(job))return;up.stop=true;w.interrupt();refresh();}
}
