package com.i30pd.seconddisplay;

import android.app.Activity;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.veloster.vehicle.Changes;
import com.veloster.vehicle.ClusterPicker;
import com.veloster.vehicle.RemoteState;
import com.veloster.vehicle.Telemetry;
import com.veloster.vehicle.Theme;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 세컨드 디스플레이: the dashboard's CarBtOut lines on a phone. Pages swiped left/right (Pages: the dashboard's own screens
 *  through PitRenderer, floating shapes, free tiles with an editor), shift lamp and per-value warnings, every drive kept
 *  (Recorder) and played back, night dimming, screen kept on, landscape and portrait (state kept: configChanges).
 *  Test path: --es replay <file in files/rec or files/> [--ef speed 2] [--ez paused true] [--ei page N] [--es orient land|port] [--ei shiftrpm R]
 *  [--ez edit true] [--es night auto|day|night] plays the file in a loop instead of waiting for the head unit. */
public final class MainActivity extends Activity {
    static final String TAG="SecondDisplay";
    final Frame frame=new Frame();final RemoteState remote=new RemoteState();
    /** 최고값: the car's own, or the highest heard here (an older car, a replay). */
    final com.veloster.vehicle.RemotePeaks peaks=new com.veloster.vehicle.RemotePeaks(remote.model);
    /** The head unit's screen settings (cfg lines), kept in prefs "car_cfg"; main thread only. */
    final com.veloster.vehicle.RemoteConfig cfg=new com.veloster.vehicle.RemoteConfig();
    /** 정비 기록 · 설정 edited here, waiting to go to the car (Edits). UI thread. */
    final Edits edits=new Edits();
    final SoundSheet sound=new SoundSheet(this,false),floatSet=new SoundSheet(this,true),engineSet=new SoundSheet(this);
    final EnginePage engine=new EnginePage(this);
    /** 설정 → 차 화면 (테마 · 시계 · 변속 · 음악 화면: CarScreen), sent with the same [차에 적용] bar. */
    final CarSheet carSheet=new CarSheet(this);   // 소리 설정 · 미리듣기, 플로팅 설정 · 미리보기
    Transport transport;
    volatile Transport.Link link;
    volatile String status="";volatile long lastAt,rtt=-1,maxGap;
    /** 링크 상태 숫자 (P4): links lost after the car spoke, this run, and when the last one was (wall ms; 0: none). */
    volatile int drops;volatile long dropAt;volatile boolean everLinked;String method="블루투스";volatile int lines;volatile boolean shiftHu;
    volatile Map<String,Double> values=new HashMap<String,Double>();
    volatile boolean alive=true;
    // replay
    volatile File replayFile;volatile float replaySpeed=1;volatile boolean replayLoop=true;Thread replayer;
    Recorder recorder;File recDir;
    Pages pages;SharedPreferences prefs;Board board;
    /** The page shown in each set (0 landscape, 1 portrait), the same index in both (go): the sets are one list, so turning
     *  the phone keeps the page, placed for the new shape (owner 2026-12-11). Which set is up follows the screen (Board.onSizeChanged). */
    final int[] pageAt=new int[2];volatile boolean portrait;
    /** Graph tiles' last minute, by key (the line thread writes, the screen reads). */
    final java.util.concurrent.ConcurrentHashMap<String,Trace> traces=new java.util.concurrent.ConcurrentHashMap<String,Trace>();
    /** 텔레메트리's last seconds, on the car's clock (Trail): fed by every state line, live or replayed. */
    final com.veloster.vehicle.Trail trail=new com.veloster.vehicle.Trail();
    volatile java.util.Set<String> graphKeys=new java.util.HashSet<String>();
    /** 주행 리포트 (DriveLog) and 마지막 차 상태 (LastCar): fed by the connected car's lines only. */
    DriveLog driveLog;LastCar lastCar=new LastCar();private long lastSaved;private volatile DriveLog.Trip selTrip;
    /** The lines come from the test path (local socket, --es feed): not this car's drives. */
    volatile boolean test;
    /** On the screen (onStart .. onStop: not behind another app, nor with the screen off): 차 켜지면 자동 실행 leaves it alone (StartReceiver, same process). */
    private volatile boolean visible;
    static boolean shown(){MainActivity a=live;return a!=null&&a.visible;}
    /** Opened on 리포트 because no car was there (the page it left, each set): the car's first line goes back. */
    private int[] beforeReport;
    ToneGenerator tone;final TileAlarm alarm=new TileAlarm();

    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        // 문제 알리기: every uncaught exception leaves a record (files/report); after one at the start the report comes up
        // before the rest of this start, which may be what crashes
        com.veloster.diagnostics.Report.install(ReportUi.dir(this),ReportUi.version(this));
        final int crashed=ReportUi.fresh(this);
        if(crashed==2){bare=true;startActivity(new Intent(this,ReportActivity.class));finish();return;}
        live=this;com.veloster.vehicle.PitRenderer.onPhone();
        testPath(getIntent());
        fakeBt=getIntent().getStringExtra("btstate");
        prefs=getSharedPreferences("sd",0);newLoad();com.veloster.vehicle.PitRenderer.musicFull(prefs.getBoolean(com.veloster.vehicle.PitRenderer.MUSIC_FULL,false));edits.load(prefs.getString("edits",null));
        dynoIn();com.veloster.vehicle.VirtualDyno.changed=new Runnable(){public void run(){runOnUiThread(new Runnable(){public void run(){dynoPin();}});}};   // 휠 다이노 tab's [기준으로] on the phone: sent to the car
        {String lo=getIntent().getStringExtra("local"),sim=getIntent().getStringExtra("sim");
            if(sim!=null){SimCar.mode(sim);SimCar.app(getIntent().getStringExtra("simapp"));if(getIntent().hasExtra("simhub"))SimCar.hub=getIntent().getStringExtra("simhub");SimCar.news=getIntent().getStringExtra("simnews");SimCar.navi=getIntent().getStringExtra("simnav");SimCar.crashes=getIntent().getIntExtra("simcrash",0);SimCar.lane=getIntent().getIntExtra("simlane",0);SimCar.carArt=getIntent().getBooleanExtra("simcarart",false);ReportUi.url=getIntent().getStringExtra("formurl");ReportUi.answers=getIntent().getStringExtra("answerurl");SimCar.tracks(getIntent().getStringExtra("simtrack"));if(getIntent().hasExtra("simretro"))SimCar.put("retro_style",getIntent().getIntExtra("simretro",0));if(getIntent().hasExtra("simtacho"))SimCar.put("tacho_style",getIntent().getIntExtra("simtacho",0));if(getIntent().hasExtra("simtheme"))SimCar.put("theme",getIntent().getStringExtra("simtheme"));simLook(getIntent());DemoDrive.scene(getIntent().getStringExtra("simscene"));if(getIntent().hasExtra("simcoins"))SimCar.put("eco_coins",getIntent().getBooleanExtra("simcoins",false));if(getIntent().hasExtra("simlang"))SimCar.lang=getIntent().getStringExtra("simlang");SimCar.start();lo=SimCar.SOCK;}   // 가짜 차 (test path only)
            transport=lo!=null?local(lo):new BtTransport();if(lo!=null){method=sim!=null?"가짜 차":"시험 소켓";test=!"rec".equals(sim)&&!"accoff".equals(sim);}}   // sim rec: kept as the car's drives (debug builds only)
        carUp=new CarUpdateUi(this);carUp.relFile=getIntent().getStringExtra("carrel");
        art=new ArtFill(this);if(test)art.fix=getIntent().getStringExtra("artfix");art.auto();
        if(!test)WxJob.schedule(this);   // 날씨 미리 받기: every 3 h with a network, set again at each start
        driveLog=new DriveLog(new File(getFilesDir(),"trips"),System.currentTimeMillis());lastCar=LastCar.load(prefs.getString("last_car",null));
        new Thread("trip-prune"){public void run(){driveLog.prune(System.currentTimeMillis());
            File g=new File(getFilesDir(),"games"),fs[]=g.listFiles();if(fs!=null){for(File x:fs)x.delete();g.delete();}}}.start();   // the games' scores (the games left the app, owner 2026-12-09)
        com.veloster.vehicle.ModelPack.use(getFilesDir());   // 벨로스터 3D 모델: 내 차 has it, or says how to get it
        recDir=new File(getExternalFilesDir(null),"rec");recorder=new Recorder(recDir);
        {String kept=prefs.getString("car_cfg",null);if(kept!=null){Frame f=new Frame();f.feed(kept);if(f.kind==Frame.CFG)cfg.merge(f.cfg,true);}
            String as=com.veloster.vehicle.PitRenderer.AUDIO_SHOW;if(!prefs.contains(as))prefs.edit().putInt(as,com.veloster.vehicle.PitRenderer.audioShowFrom(cfg.car.get("audio_look"))).apply();com.veloster.vehicle.PitRenderer.audioShow(prefs.getInt(as,0));}   // the last ones, while the head unit is away; before the pages, which are the car's (Pages.fit)
        applyCfg();
        pages=loadPages();
        Intent in=getIntent();
        if(in.hasExtra("orient"))prefs.edit().putString("orient",in.getStringExtra("orient")).apply();
        if(in.hasExtra("shiftrpm"))prefs.edit().putInt("shift_rpm",in.getIntExtra("shiftrpm",0)).apply();
        if(in.hasExtra("night"))prefs.edit().putString("night",in.getStringExtra("night")).apply();
        if(in.hasExtra("dim"))prefs.edit().putBoolean("dim",in.getBooleanExtra("dim",false)).apply();
        if(in.hasExtra("hud"))prefs.edit().putBoolean("hud",in.getBooleanExtra("hud",false)).apply();   // --ez hud true · --es hud_flip x|y: HUD 모드 (test path)
        if(in.hasExtra("hud_flip"))prefs.edit().putString("hud_flip",in.getStringExtra("hud_flip")).apply();
        if(in.hasExtra("bar_hide"))prefs.edit().putBoolean("bar_hide",in.getBooleanExtra("bar_hide",false)).apply();   // --ez bar_hide true: 상단바 숨기기 (test path)
        if(in.hasExtra("aa"))prefs.edit().putInt("aa",in.getIntExtra("aa",0)).apply();   // --ei aa 0|2|4: 안티 엘리어싱 (test path)
        if(in.hasExtra("car3d_high"))prefs.edit().putBoolean("car3d_high",in.getBooleanExtra("car3d_high",true)).apply();   // --ez car3d_high false: 3D 품질 기본
        if(in.hasExtra("autostart"))prefs.edit().putBoolean("autostart",in.getBooleanExtra("autostart",false)).apply();   // --ez autostart true: 차 켜지면 자동 실행 without its steps (the emulators, test path)
        if(!prefs.getBoolean("report_added",false)){Pages.addReport(pages.land);Pages.addReport(pages.port);pages.align(portrait);prefs.edit().putBoolean("report_added",true).apply();savePages();}
        if(!prefs.getBoolean("telemetry_added",false)){Pages.addPhone(pages.land,Pages.TELEMETRY);Pages.addPhone(pages.port,Pages.TELEMETRY);pages.align(portrait);prefs.edit().putBoolean("telemetry_added",true).apply();savePages();}   // 텔레메트리 (owner 2026-12-10) into a set saved before it, once
        if(in.hasExtra("screens")){pages.land.clear();pages.port.clear();   // --es screens 1,2,28,29 (test builds): those 계기판 screens as the pages, not saved; p5: PhonePage 5 (HUD)
            for(String x:in.getStringExtra("screens").split(","))try{if(x.trim().startsWith("p")){int k=Integer.parseInt(x.trim().substring(1));pages.land.add(Pages.phone(k));pages.port.add(Pages.phone(k));continue;}
                int n=Integer.parseInt(x.trim());
                for(int o=0;o<2;o++){Pages.Page p=new Pages.Page();p.type=Pages.DASH;p.screen=n;p.rows=Pages.rowsFor(n,o==1);(o==1?pages.port:pages.land).add(p);}}catch(NumberFormatException e){/* skipped */}}
        pageAt[0]=pageAt[1]=prefs.getInt(portrait?"page_port":"page_land",0);pageExtra(in);graphKeys=pages.graphKeys();
        if(pages.dropped>0&&!in.hasExtra("screens"))savePages();   // copies of a page saved before 0.38: cleaned when read (Pages.dedup), the file too
        if(!in.hasExtra("page")&&in.getStringExtra("replay")==null)reportFirst();
        reportFrom(in);
        try{tone=new ToneGenerator(AudioManager.STREAM_MUSIC,90);}catch(RuntimeException e){tone=null;}
        // a mounted display: over the lock screen and switching the screen on when it starts (charger, the head unit)
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED|WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        if(android.os.Build.VERSION.SDK_INT>=27){setShowWhenLocked(true);setTurnScreenOn(true);}   // the same for 8.1+ (the flags are deprecated there): 차 켜지면 자동 실행 over the lock screen
        battery(listen(battery,new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)));   // sticky: the level now, then each change
        btWatch();
        listen(netWatch,new android.content.IntentFilter(android.net.ConnectivityManager.CONNECTIVITY_ACTION));   // Wi-Fi back: 차 업데이트 fetches ahead (CarUpdateUi.auto, 6 h at most)
        if(android.os.Build.VERSION.SDK_INT>=28){WindowManager.LayoutParams lp=getWindow().getAttributes();lp.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;getWindow().setAttributes(lp);}   // a notch or hole: drawn under too
        board=new Board(this);board.alwaysDraw=getIntent().getBooleanExtra("draw_always",false);board.frameLog=getIntent().getBooleanExtra("frame_log",false);board.pixelOld=getIntent().getBooleanExtra("pixel_old",false);
        {android.widget.FrameLayout root=new android.widget.FrameLayout(this);root.addView(board,new android.widget.FrameLayout.LayoutParams(-1,-1));setContentView(root);}   // 내 차's 3D view goes over the board (Board.syncCar)
        board.editing=in.getBooleanExtra("edit",false);
        applyScreen();
        new Thread("bt-link"){public void run(){linkLoop();}}.start();
        String r=in.getStringExtra("replay");
        if(r!=null){File f=new File(r);if(!f.isAbsolute()){f=new File(recDir,r);if(!f.exists())f=new File(getExternalFilesDir(null),r);}
            replay(f,in.getFloatExtra("speed",1));replayPaused=in.getBooleanExtra("paused",false);}   // --ez paused true: 재생 바 shown, paused (the previews)
        feed(in);shots(in);open(in);carKeep(in);viewshot(in);
        updateIntent(in);tripIntent(in);checkUpdate(false,true);
        askStart();whatsNew(in);
        if(crashed==1)board.postDelayed(new Runnable(){public void run(){if(isFinishing())return;
            dlg("오류 기록 있음").setMessage("지난 실행 중 오류 발생").setNegativeButton("닫기",null).setPositiveButton("보내기",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){report();}}).show();}},1500);
        if(online())ReportUi.flush(this);
        {final int ct=in.getIntExtra("crashtest",-1);   // --ei crashtest S: an uncaught exception S seconds in (the test path: the crash record and the next start's notice)
            if(ct>=0)new Thread("crash-test"){public void run(){SystemClock.sleep(ct*1000L);throw new IllegalStateException("crashtest 5C:AB:12:34:56:78 010-1234-5678 someone@example.com");}}.start();}
    }
    /** NEW 표시 (NewMarks), the phone's own: read before this start writes anything (report_added: it ran here before). */
    private void newLoad(){
        long at=0;try{at=getPackageManager().getPackageInfo(getPackageName(),0).lastUpdateTime;}catch(Exception e){/* no update counted */}
        com.veloster.vehicle.NewMarks.load(prefs.getString(com.veloster.vehicle.NewMarks.KEY,null),prefs.contains("news_seen")||prefs.contains("report_added"),prefs.getString("news_seen",null),null,at,(int)(System.currentTimeMillis()/86400000L),true);newSave.run();
    }
    final Runnable newSave=new Runnable(){public void run(){if(!com.veloster.vehicle.NewMarks.dirty)return;com.veloster.vehicle.NewMarks.dirty=false;
        prefs.edit().putString(com.veloster.vehicle.NewMarks.KEY,com.veloster.vehicle.NewMarks.state()).apply();}};
    /** Left before anything was set up (the report screen took this start): onDestroy has nothing to undo. */
    private boolean bare;
    /** A receiver for system broadcasts only (battery, network, Bluetooth). Android 13+ wants the export said; exported,
     *  because the Bluetooth ones come from the Bluetooth app, not the system itself (protected: no other app can send them). */
    private Intent listen(android.content.BroadcastReceiver r,android.content.IntentFilter f){
        return android.os.Build.VERSION.SDK_INT>=33?registerReceiver(r,f,Context.RECEIVER_EXPORTED):registerReceiver(r,f);}
    /** Android 12+: 근처 기기 (BLUETOOTH_CONNECT: the car's link waits on it, BLUETOOTH_SCAN: 차에 연결's search) and, 13+,
     *  알림 (새 버전). Asked once, at the first start; refused, the display still runs and 차에 연결 asks again. */
    private void askStart(){
        if(android.os.Build.VERSION.SDK_INT<31||fakeBt!=null||!(transport instanceof BtTransport)||prefs.getBoolean("perm_asked",false))return;
        List<String> need=new ArrayList<String>();
        for(String p:new String[]{"android.permission.BLUETOOTH_CONNECT","android.permission.BLUETOOTH_SCAN",android.os.Build.VERSION.SDK_INT>=33?"android.permission.POST_NOTIFICATIONS":null})
            if(p!=null&&checkSelfPermission(p)!=android.content.pm.PackageManager.PERMISSION_GRANTED)need.add(p);
        if(need.isEmpty())return;
        prefs.edit().putBoolean("perm_asked",true).apply();requestPermissions(need.toArray(new String[0]),REQ_START);
    }
    /** 업데이트 내역 (Changes: assets/changes.txt, the same file the dashboard carries): once on the first start after an update,
     *  not on a first install, not for the same build again (news_seen: the newest build's name when last looked);
     *  설정 → 업데이트 → 업데이트 내역 has the last five. A test start with extras (shots, pages) stays clear of it unless it says --ez news true. */
    private void whatsNew(Intent in){
        List<Changes.Entry> all=news(Changes.PHONE);String seen=prefs.getString("news_seen",null),top=Changes.top(all);boolean updated=false;
        try{android.content.pm.PackageInfo pi=getPackageManager().getPackageInfo(getPackageName(),0);updated=pi.firstInstallTime!=pi.lastUpdateTime;}catch(Exception e){/* as a first install */}
        final List<Changes.Entry> fresh=Changes.fresh(all,seen,updated);
        if(top!=null&&!top.equals(seen))prefs.edit().putString("news_seen",top).apply();
        Log.i(TAG,"NEWS seen "+seen+", newest "+top+", "+(updated?"updated":"first install")+": "+fresh.size()+" shown");
        if(fresh.isEmpty()||in.getExtras()!=null&&!in.getBooleanExtra("news",false))return;
        board.postDelayed(new Runnable(){public void run(){if(!isFinishing())newsDialog("업데이트 내역 · "+myName(),fresh);}},700);
    }
    /** This APK's summaries for an app (the phone's own, or the car's as of this build). */
    List<Changes.Entry> news(String app){
        try{return Changes.parse(Changes.read(getAssets().open(Changes.ASSET)),app);}catch(IOException e){return new ArrayList<Changes.Entry>();}}
    /** Builds as a list (name · date, then its lines) under one 닫기. */
    void newsDialog(String title,List<Changes.Entry> es){
        Sheet s=dlg(title);boolean ko="ko".equals(com.veloster.i18n.UiText.language());
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(s.px(20),0,s.px(20),s.px(8));
        for(Changes.Entry e:es){
            TextView h=s.label(e.id+"  ·  "+e.date,14,Sheet.MUTED,true);h.setPadding(0,s.px(12),0,s.px(4));l.addView(h);
            for(String x:e.lines(ko)){TextView t=s.label("·  "+x,16,Sheet.WHITE,false);t.setPadding(0,s.px(3),0,s.px(3));l.addView(t);}}
        android.widget.ScrollView v=new android.widget.ScrollView(this);v.addView(l);
        s.setView(v).setPositiveButton("닫기",null).show();
    }
    /** 앱 정보 · 라이선스 (AppInfo, owner 12-09): this app, the original and the fork, what this APK carries, the MIT text, the GPL behind a button; no internet. */
    void aboutDialog(){
        Sheet s=dlg("앱 정보 · 라이선스");boolean ko="ko".equals(com.veloster.i18n.UiText.language());
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(s.px(6),0,s.px(6),s.px(8));
        for(String[] ln:com.veloster.vehicle.AppInfo.lines(true,ko,getApplicationInfo().loadLabel(getPackageManager())+" "+myName())){
            char k=ln[0].charAt(0);boolean head=k==com.veloster.vehicle.AppInfo.HEAD,name=k==com.veloster.vehicle.AppInfo.NAME,text=k==com.veloster.vehicle.AppInfo.TEXT,link=k==com.veloster.vehicle.AppInfo.LINK;
            TextView t=s.label("",head?13:name?16:text||link?12:14,head||link?Sheet.MUTED:Sheet.WHITE,head||name);t.setText(ln[1]);   // as written, not through PhoneText
            t.setPadding(0,s.px(head?16:name?10:text?6:2),0,0);l.addView(t);}
        s.setView(l).setPositiveButton("닫기",null).setNeutralButton(com.veloster.vehicle.AppInfo.GPL_BUTTON,new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){gplDialog();}}).show();
    }
    private void gplDialog(){
        String g;try{g=com.veloster.vehicle.AppInfo.flow(Changes.read(getAssets().open(com.veloster.vehicle.AppInfo.GPL)));}catch(IOException e){g="gnu.org/licenses/gpl-3.0.html";}
        Sheet s=dlg("GNU GPL v3");TextView t=s.label("",12,Sheet.WHITE,false);t.setText(g);s.setView(t).setPositiveButton("닫기",null).show();
    }
    /** The car's build: now, else the last one seen (prefs car_app, 12-17: 모름 though the update card knew it), else 모름. */
    private String carVersion(Map<String,String> c){
        if(c!=null&&c.get("app")!=null)return c.get("app");
        String last=prefs.getString("car_app",null);return last!=null?last+" (마지막 연결)":"모름";}
    /** 문제 알리기's lines of this app's own state. */
    String[] reportState(){
        Map<String,String> c=carUp==null?null:carUp.car;
        return new String[]{"차종: "+com.veloster.vehicle.CarSense.line(remote==null?null:remote.model),"차 연결: "+connectState()+" · "+method,"차 앱 버전: "+carVersion(c),"프로토콜: "+frame.proto,"차 연결 시도:"+(prefs.getString("car_link","").isEmpty()?" 없음":"\n"+prefs.getString("car_link",""))};
    }
    void report(){ReportUi.open(this,reportState(),null,new Runnable(){public void run(){if(screen!=null)screen.refresh();}});}
    /** 보낸 신고 changed (sent, an answer came or was read): the settings' row and mark. */
    void reportNews(){if(screen!=null)screen.refresh();}
    /** 신고 뒤 삭제: the report went, its records are gone here; the car deletes its copies now (or on the next connection's
     *  line: ReportUi.carClear), the settings' counts read 0. */
    void reportCleared(){long to=getSharedPreferences("report",0).getLong("car_clear",0);if(to>0)send(com.veloster.diagnostics.CarCrash.clearLine(to));if(screen!=null)screen.refresh();}
    /** The extras below are the PC's test path (scripts: local socket, replay, shots, pages). The activity is exported (the
     *  launcher), so a release build drops them all: another app could otherwise point it at its own socket as the car. Only
     *  a build made with build.py --test (debuggable) reads them. */
    private void testPath(Intent in){if((getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)==0)in.replaceExtras((Bundle)null);}
    /** --es feed name: the lines of files/name handed in as if the head unit sent them (a cfg line, say): the test path for
     *  what a replay does not carry. */
    private void feed(Intent in){
        String f=in.getStringExtra("feed");if(f==null)return;test=true;
        try{BufferedReader r=new BufferedReader(new java.io.InputStreamReader(new java.io.FileInputStream(new File(getExternalFilesDir(null),f)),"UTF-8"));
            try{String l;while((l=r.readLine())!=null)handle(l,true);}finally{r.close();}}
        catch(IOException e){Log.w(TAG,"feed "+f,e);}
    }
    /** --es viewshot name: the screen as it is (the page, the open dialog over it, centred) into files/shots/name.png, 2.5 s in:
     *  the test path's screenshot where screencap gives nothing (the API 24 emulator). */
    private void viewshot(Intent in){
        final String n0=in.getStringExtra("viewshot");if(n0==null)return;final int after=in.getIntExtra("viewshot_s",0);   // --ei viewshot_s: that many seconds in (a demo drive under way)
        final int every=in.getIntExtra("viewshot_every",0),ms=in.getIntExtra("viewshot_ms",0);   // --ei viewshot_every S: again each S seconds as name_1, name_2.. (before / after a tap); --ei viewshot_ms N: at N ms, then each N ms, 8 in all (an entrance, 12-18)
        board.postDelayed(new Runnable(){int k;public void run(){final String n=every>0||ms>0?n0+"_"+(++k):n0;if(every>0)board.postDelayed(this,every*1000L);else if(ms>0&&k<8)board.postDelayed(this,ms);
            View root=getWindow().getDecorView();root.measure(View.MeasureSpec.makeMeasureSpec(root.getWidth(),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(root.getHeight(),View.MeasureSpec.EXACTLY));root.layout(0,0,root.getWidth(),root.getHeight());   // rows just replaced (설정 → 업데이트 while sending) are laid out before drawing
            android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(root.getWidth(),root.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c=new android.graphics.Canvas(b);root.draw(c);
            if(Sheet.last!=null&&Sheet.last.isShowing()){View v=Sheet.last.getWindow().getDecorView();c.drawColor(0x99000000);
                c.save();c.translate((root.getWidth()-v.getWidth())/2f,(root.getHeight()-v.getHeight())/2f);v.draw(c);c.restore();}
            File d=new File(getExternalFilesDir(null),"shots");d.mkdirs();java.io.FileOutputStream o=null;
            try{o=new java.io.FileOutputStream(new File(d,n+".png"));b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,o);}catch(IOException e){Log.w(TAG,"viewshot",e);}
            finally{if(o!=null)try{o.close();}catch(IOException e){}b.recycle();}
            Log.i(TAG,"viewshot done");}},ms>0?ms:after>0?after*1000L:2500);
    }
    /** --es open theme | cartheme (테마 고르기, --es themepick ID) | edits | settings | settings:N (that group) | menu | pages | level | list (the page grid; list:PX scrolled PX down; listedit, listedit:PX: its 편집) | demo (--ez paused, --ei seek S: 재생 바 held at S s) | dyno (휠 다이노) | dynoscan (its 기록에서 찾기) | sound | tile | maint:oil (the test path's way into the edit screens). */
    private void open(final Intent in){
        final String o=in.getStringExtra("open");if(o==null)return;
        ThemePick.test=in.getStringExtra("themepick");   // --es themepick ID: that theme tapped in the preview (theme, cartheme)
        board.postDelayed(new Runnable(){public void run(){
            if(o.equals("theme"))phoneTheme();else if(o.equals("cartheme")){settings(SettingsScreen.CAR);carSheet.edit("theme");}else
            if(o.equals("edits"))settings(SettingsScreen.CAR);else if(o.equals("report"))report();else if(o.equals("settings"))settings();else if(o.equals("about"))aboutDialog();else if(o.equals("news"))newsDialog("업데이트 내역 · "+myName(),Changes.recent(news(Changes.PHONE)));else if(o.startsWith("settings:"))settings(Integer.parseInt(o.substring(9)));else if(o.equals("menu"))menu();else if(o.equals("dest"))Dest.open(MainActivity.this);else if(o.equals("dyno"))dyno();else if(o.equals("dynoscan"))dynoScan();else if(o.equals("pages"))pagesMenu();else if(o.equals("level"))level();else if(o.equals("sound"))sound.open();else if(o.equals("preview"))sound.preview();else if(o.equals("float"))floatSet.open();else if(o.equals("backups"))backups();else if(o.startsWith("list")){board.listOpen=true;board.listEdit=o.startsWith("listedit");board.listScroll=o.indexOf(':')>0?Float.parseFloat(o.substring(o.indexOf(':')+1)):0;board.invalidate();}else if(o.equals("demo")){demo();replayPaused=in.getBooleanExtra("paused",false);if(in.hasExtra("seek"))replaySeek.set(in.getIntExtra("seek",0)*1000L);}else if(o.equals("tile")){Pages.Page p=current();if(p.type==Pages.FREE&&!p.tiles.isEmpty())tileDialog(p,p.tiles.get(0),false);}
            else if(o.startsWith("maint:"))for(com.veloster.vehicle.MaintItems.Id it:com.veloster.vehicle.MaintItems.Id.values())if(it.name().equalsIgnoreCase(o.substring(6)))maintDialog(it);}},800);
    }
    /** --es carkeep a.zip,b.zip: files/NAME kept as if the phone had fetched them (설정 → 업데이트's list), the last one the
     *  newest; the test path's stand-in for GitHub. */
    private void carKeep(Intent in){String f=in.getStringExtra("carkeep");if(f!=null)carUp.keepFiles(f.split(","));}
    /** --es shot 1080x2400,2400x1080@2.75 (@: the density that phone has; this one's when left out): each page of the set that shape shows, drawn off screen, into files/shots (a second
     *  in, so the replay has filled the values). */
    private void shots(Intent in){
        final String sh=in.getStringExtra("shot");if(sh==null)return;
        board.postDelayed(new Runnable(){public void run(){
            for(String s:sh.split(",")){String[] p=s.trim().split("[x@]");try{board.shot(Integer.parseInt(p[0]),Integer.parseInt(p[1]),p.length>2?Float.parseFloat(p[2]):0,new File(getExternalFilesDir(null),"shots"));}catch(RuntimeException e){Log.w(TAG,"shot "+s,e);}}
            Log.i(TAG,"shots done");}},3000);
    }
    /** The test path again on a running display: page, orientation, shift rpm, edit, replay. */
    @Override protected void onNewIntent(Intent in){super.onNewIntent(in);testPath(in);test(in);}
    /** 시험용 바로가기 (docs/TEST_SHORTCUTS.md): the display up now, for TestReceiver (adb only: DUMP). */
    static volatile MainActivity live;
    /** 화면 설명 · 이름으로 누르기 (owner 12-18, docs/TEST_SHORTCUTS.md, com.veloster.vehicle.Taps): the board's elements (Board.taps), or
     *  with 설정 up its clickable views (set.N, their text); made on request. */
    private com.veloster.vehicle.Taps uiTaps(List<View> views){
        com.veloster.vehicle.Taps t;
        if(screen!=null&&screen.isShown()){t=new com.veloster.vehicle.Taps();uiViews(screen,views);int[] at=new int[2];
            for(int i=0;i<views.size();i++){View v=views.get(i);v.getLocationInWindow(at);String s=uiText(v).trim(),nm=uiName(v);
                t.add("set."+i,nm!=null&&!s.startsWith(nm)?nm+": "+s:s,v.isSelected()?"selected":"",at[0],at[1],at[0]+v.getWidth(),at[1]+v.getHeight(),com.veloster.vehicle.Taps.TAP|(v.isLongClickable()?com.veloster.vehicle.Taps.HOLD:0));}}
        else t=board.taps();
        final android.app.Dialog d=Sheet.last;
        if(d!=null&&d.isShowing()){com.veloster.vehicle.TapsNodes.views(t,d.getWindow().getDecorView(),0,null,1,1);   // a sheet over it (⚙'s menu, a list): dlg.N, each its own click
            t.add("dlg.close","back","",0,0,0,0,com.veloster.vehicle.Taps.TAP).act=new Runnable(){public void run(){d.cancel();}};}
        int o=portrait?1:0;List<Pages.Page> l=pages.of(portrait);Pages.Page pg=pageAt[o]<l.size()?l.get(pageAt[o]):null;
        t.head="page "+pageAt[o]+"/"+l.size()+(pg==null?"":(pg.type==Pages.DASH?" screen ":" phone ")+pg.screen)+(portrait?", port":", land")+(screen!=null&&screen.open()?", settings":"")+(board.listOpen?", list open":"")
            +(link!=null?", linked":", no car")+(test?" (test)":"")+(driving()?", driving "+liveKmh+" km/h":"")+(d!=null&&d.isShowing()?", a sheet over it (dlg.N)":hasWindowFocus()?"":", a window over it (uiautomator dump)");
        return t;
    }
    private static void uiViews(View v,List<View> out){
        if(!v.isShown())return;
        int n=out.size();   // the innermost clickable views: a pane that takes touches (to keep them) is not a button when its rows are
        if(v instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++)uiViews(g.getChildAt(i),out);}
        if(out.size()==n&&(v.isClickable()||v.isLongClickable())&&uiText(v).trim().length()>0)out.add(v);
    }
    /** A chip's row name (SettingsScreen.Chips: the name over a row of chips): only for a view whose parent holds two or more
     *  clickable ones, the first plain text in the parent's parent; null for anything else. */
    private static String uiName(View v){
        if(!(v.getParent() instanceof android.view.ViewGroup))return null;android.view.ViewGroup row=(android.view.ViewGroup)v.getParent();int n=0;
        for(int i=0;i<row.getChildCount();i++)if(row.getChildAt(i).isClickable())n++;
        if(n<2||!(row.getParent() instanceof android.view.ViewGroup))return null;android.view.ViewGroup g=(android.view.ViewGroup)row.getParent();
        for(int i=0;i<g.getChildCount();i++){View c=g.getChildAt(i);if(c!=row&&c instanceof android.widget.TextView&&!c.isClickable()){String s=((android.widget.TextView)c).getText().toString().trim();if(s.length()>0)return s;}}
        return null;
    }
    private static String uiText(View v){
        if(v instanceof android.widget.TextView)return ((android.widget.TextView)v).getText().toString().replace('\n',' ');
        if(!(v instanceof android.view.ViewGroup))return v.getContentDescription()==null?"":v.getContentDescription().toString();
        StringBuilder b=new StringBuilder();android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++){String s=uiText(g.getChildAt(i)).trim();if(s.length()>0)b.append(b.length()>0?" ":"").append(s);}
        return b.toString();
    }
    /** "ui", "press ID [tap|hold|left|right|up|down]", "touch X Y [how]" (px; "tap" is the settings rows' own): true when it was one of them. */
    private boolean ui(String[] w){
        final String T=com.veloster.vehicle.TestShortcut.TAG;
        if(!w[0].equals("ui")&&!w[0].equals("press")&&!w[0].equals("touch"))return false;
        if(!w[0].equals("ui")&&driving()&&!test){Log.i(T,"TEST refused "+w[0]+": driving ("+liveKmh+" km/h)");return true;}
        List<View> views=new java.util.ArrayList<View>();com.veloster.vehicle.Taps t=uiTaps(views);
        if(w[0].equals("ui")){String s=t.text();for(String line:s.split("\n"))Log.i(T,line);
            try{java.io.File f=new java.io.File(getExternalFilesDir(null),"ui.txt");java.io.FileOutputStream o=new java.io.FileOutputStream(f);try{o.write(s.getBytes("UTF-8"));}finally{o.close();}}catch(Exception e){Log.i(T,"UI file: "+e);}
            return true;}
        com.veloster.vehicle.Taps.El e;String how;
        try{if(w[0].equals("touch")){float x=Float.parseFloat(w[1]),y=Float.parseFloat(w[2]);e=new com.veloster.vehicle.Taps().add("touch","","",x,y,x,y,7);how=w.length>3?w[3]:"tap";}
            else{e=t.find(w[1]);how=w.length>2?w[2]:"tap";}}
        catch(RuntimeException x){Log.i(T,"TEST "+w[0]+": press ID [how] | touch X Y [how] (px)");return true;}
        if(e==null){Log.i(T,"TEST press "+w[1]+": no such element (ui lists them)");return true;}
        final String what="TEST "+(w[0].equals("touch")?"touch "+w[1]+" "+w[2]:"press "+e.id+" \""+e.label+"\"")+" "+how;
        final Runnable after=new Runnable(){public void run(){Log.i(T,what+": now "+uiTaps(new java.util.ArrayList<View>()).head);}};
        Runnable own="hold".equals(how)?e.holdAct:"tap".equals(how)?e.act:null;   // a sheet's row or button: its own click
        if(own==null&&e.act!=null){Log.i(T,what+": tap"+(e.holdAct!=null?" | hold":""));return true;}
        if(own!=null){own.run();board.postDelayed(after,300);return true;}
        if(e.id.startsWith("set.")){View v=views.get(Integer.parseInt(e.id.substring(4)));if(how.equals("hold"))v.performLongClick();else v.performClick();board.postDelayed(after,300);return true;}
        if(com.veloster.vehicle.Taps.gesture(e,how,0,1)==null){Log.i(T,what+": tap | hold | left | right | up | down");return true;}
        board.touch(e,how,after);return true;
    }
    /** The extras the made-up car takes (a release build drops them, as testPath; never beside a car that moves). */
    private static final String[] FAKE={"sim","simnav","simtrack","simscene","simtacho","simtheme","feed","replay","report_from","phonesound","simkind"};
    /** onNewIntent's test path, also from TestReceiver (adb's broadcast, any build): fake data refused while the car moves,
     *  then --es c "set KEY VALUE | get [KEY..] | dump" (the sd settings, one line each, tag I30TEST), then the extras below. */
    void test(Intent in){
        boolean debug=(getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0,moving=driving()&&!test;
        for(String k:FAKE)if(in.hasExtra(k)&&(moving||!debug)){in.removeExtra(k);Log.i(com.veloster.vehicle.TestShortcut.TAG,"TEST refused "+k+": "+(moving?"driving ("+liveKmh+" km/h)":"not a test build"));}
        String c=in.getStringExtra("c");if(c!=null&&ui(c.trim().split(" +")))c=null;
        if(c!=null){String[] w=c.trim().split(" +");StringBuilder b=new StringBuilder("TEST ");java.util.Map<String,?> all=prefs.getAll();
            if(w[0].equals("set")&&w.length>2){String v=c.trim().split(" +",3)[2];Object was=all.get(w[1]),o=com.veloster.vehicle.TestShortcut.typed(was,v);SharedPreferences.Editor e=prefs.edit();
                if(o instanceof Boolean)e.putBoolean(w[1],(Boolean)o);else if(o instanceof Integer)e.putInt(w[1],(Integer)o);else if(o instanceof Long)e.putLong(w[1],(Long)o);else if(o instanceof Float)e.putFloat(w[1],(Float)o);else e.putString(w[1],(String)o);
                e.commit();settingsChanged();b.append("set ").append(w[1]).append(' ').append(was).append(" -> ").append(o);}
            else if(w[0].equals("get")){b.append("get");if(w.length==1)for(java.util.Map.Entry<String,?> e:new java.util.TreeMap<String,Object>(all).entrySet())if(e.getValue()==null||String.valueOf(e.getValue()).length()<200)b.append(' ').append(e.getKey()).append('=').append(e.getValue());
                for(int i=1;i<w.length;i++)b.append(' ').append(w[i]).append('=').append(all.containsKey(w[i])?all.get(w[i]):"(none)");}
            else if(w[0].equals("dump")){int o=portrait?1:0;List<Pages.Page> l=pages.of(portrait);Pages.Page pg=pageAt[o]<l.size()?l.get(pageAt[o]):null;
                b.append("state app ").append(myName()).append(", page ").append(pageAt[o]).append('/').append(l.size()).append(pg==null?"":(pg.type==Pages.DASH?" screen ":" phone ")+pg.screen).append(portrait?", port":", land")
                    .append(screen!=null&&screen.open()?", settings":"").append(link!=null?", linked":", no car").append(test?" (test)":"").append(driving()?", driving "+liveKmh+" km/h":"")
                    .append(", phone_screen_fx ").append(prefs.getBoolean("phone_screen_fx",false)).append(", bar_hide ").append(prefs.getBoolean("bar_hide",false)).append(", theme ").append(prefs.getString("theme","n"));}
            else if(w[0].equals("rows")||w[0].equals("tap")){b=null;
                if(driving()&&!test)Log.i(com.veloster.vehicle.TestShortcut.TAG,"TEST refused "+w[0]+": driving ("+liveKmh+" km/h)");
                else if(w[0].equals("rows")&&w.length>1){int g=-1;try{g=Integer.parseInt(w[1]);}catch(NumberFormatException e){for(int i=0;i<SettingsScreen.NAMES.length;i++)if(com.veloster.vehicle.TestShortcut.same(w[1],SettingsScreen.NAMES[i]))g=i;}
                    if(g<0||g>=SettingsScreen.NAMES.length)Log.i(com.veloster.vehicle.TestShortcut.TAG,"TEST rows "+w[1]+": no such group (0.."+(SettingsScreen.NAMES.length-1)+")");
                    else{final int gr=g;settings(g);board.postDelayed(new Runnable(){public void run(){if(!screen.open()||screen.group!=gr)settings(gr);screen.testRows();}},400);}}   // QA 12-19: rows N back to back: each prints its own group (opened again, at once, if the next one took the screen)
                else if(screen==null)Log.i(com.veloster.vehicle.TestShortcut.TAG,"TEST "+w[0]+": settings not open (rows N)");
                else if(w[0].equals("rows"))screen.testRows();
                else if(w.length<2)Log.i(com.veloster.vehicle.TestShortcut.TAG,"TEST tap NAME|PLACE [VALUE]");
                else screen.testTap(w[1],w.length>2?c.trim().split(" +",3)[2]:null);}
            else if(w[0].equals("prefs")){b=null;   // S2 (owner 12-19): every preference file as SettingsBackup's text and back; a load shows after the app starts again
                Log.i(com.veloster.vehicle.TestShortcut.TAG,w.length>1&&w[1].equals("load")&&driving()&&!test?"TEST refused prefs load: driving ("+liveKmh+" km/h)":com.veloster.vehicle.PrefsSnap.test(this,w.length>1?w[1]:"",w.length>2?w[2]:null));}
            else if(w[0].equals("bt")&&w.length>1&&w[1].equals("back")){btCut.end(SystemClock.uptimeMillis());b.append("bt back");}
            else if(w[0].equals("bt")&&w.length>1&&w[1].equals("cut")){
                if(driving()&&!test)b.append("refused bt cut: driving (").append(liveKmh).append(" km/h)");
                else{int secs=com.veloster.vehicle.TestShortcut.Cut.secs(w,2);btCut.start(SystemClock.uptimeMillis(),secs);Transport.Link l=link;
                    if(l!=null)l.close();else if(transport instanceof BtTransport)((BtTransport)transport).drop();
                    b.append("bt cut ").append(secs).append(" s: ").append(l!=null?"link closed":"not linked now (listening stopped)");}}
            else if(w[0].equals("btup")){   // 바이너리 조각 실측 (12-20): the next 차로 보내기's part size, group, window; json: base64 lines as before
                try{if(w.length>1&&w[1].equals("json"))CarUpdate.binOff=true;
                    else if(w.length>1&&(w[1].equals("whole")||w[1].equals("delta")))CarUpdate.deltaFails=w[1].equals("whole")?CarUpdate.DELTA_TRIES:0;   // 통째로 재기: as after two failed deltas
                    else if(w.length>1&&w[1].equals("bin")){CarUpdate.binOff=false;
                        if(w.length>2)CarUpdate.BIN_PART=Math.max(512,Math.min(com.veloster.vehicle.BtUpdate.MAX_BIN,Integer.parseInt(w[2])));
                        if(w.length>3)CarUpdate.BIN_GROUP=Math.max(1,Math.min(16,Integer.parseInt(w[3])));
                        if(w.length>4)CarUpdate.WIN_MAX=Math.max(1,Math.min(64,Integer.parseInt(w[4])));}}
                catch(NumberFormatException e){b.append("btup bin PART GROUP WIN | json | whole | delta: ");}
                b.append("btup ").append(CarUpdate.binOff?"json":"bin "+CarUpdate.BIN_PART+" B x"+CarUpdate.BIN_GROUP).append(", win max ").append(CarUpdate.WIN_MAX).append(CarUpdate.deltaFails>=CarUpdate.DELTA_TRIES?", whole":", delta");}
            else b.append(c).append(": set KEY VALUE | get [KEY..] | dump | prefs save | prefs load | rows [GROUP] | tap NAME [VALUE] | bt cut [SECONDS] | bt back | btup [bin PART GROUP WIN|json|whole|delta]");
            if(b!=null)Log.i(com.veloster.vehicle.TestShortcut.TAG,b.toString());}
        DemoDrive.scene(in.getStringExtra("simscene"));if(in.hasExtra("simtacho"))SimCar.put("tacho_style",in.getIntExtra("simtacho",0));if(in.hasExtra("simtheme"))SimCar.put("theme",in.getStringExtra("simtheme"));simLook(in);
        if(in.hasExtra("simkind"))SimCar.put(com.veloster.vehicle.SynthSet.KIND.key,in.getIntExtra("simkind",0));   // 소리 종류 the fake car has (from its next connection)
        if(in.hasExtra("phonesound")){String ps=in.getStringExtra("phonesound");phoneSound.fake="fake".equals(ps);phoneSound.silent="silent".equals(ps);phoneSound.linked();}   // --es phonesound fake: 폰 엔진음 into files/phonesound.pcm, nothing played; silent: a real track, zeros only
        {SimCar.tracks(in.getStringExtra("simtrack"));String sm=in.getStringExtra("sim");if(sm!=null){SimCar.mode(sm);if(!sm.equals("off"))test=!sm.equals("rec")&&!sm.equals("accoff");Log.i(TAG,"sim mode "+sm+" test="+test);}}
        if(in.hasExtra("orient"))prefs.edit().putString("orient",in.getStringExtra("orient")).apply();
        if(in.hasExtra("shiftrpm"))prefs.edit().putInt("shift_rpm",in.getIntExtra("shiftrpm",0)).apply();
        if(in.hasExtra("night"))prefs.edit().putString("night",in.getStringExtra("night")).apply();
        if(in.hasExtra("dim"))prefs.edit().putBoolean("dim",in.getBooleanExtra("dim",false)).apply();
        if(in.hasExtra("hud"))prefs.edit().putBoolean("hud",in.getBooleanExtra("hud",false)).apply();   // --ez hud true · --es hud_flip x|y: HUD 모드 (test path)
        if(in.hasExtra("hud_flip"))prefs.edit().putString("hud_flip",in.getStringExtra("hud_flip")).apply();
        if(in.hasExtra("bar_hide"))prefs.edit().putBoolean("bar_hide",in.getBooleanExtra("bar_hide",false)).apply();   // --ez bar_hide true: 상단바 숨기기 (test path)
        pageExtra(in);board.pageChanged();
        if(in.hasExtra("edit"))board.editing=in.getBooleanExtra("edit",false);
        String r=in.getStringExtra("replay");if(r!=null){replay(new File(recDir,r),in.getFloatExtra("speed",1));replayPaused=in.getBooleanExtra("paused",false);}
        board.nightSet=false;applyScreen();
        feed(in);shots(in);open(in);carKeep(in);viewshot(in);
        updateIntent(in);tripIntent(in);
    }
    /** --es local name: the test path's sender on a local socket instead of Bluetooth (on the PC: adb reverse
     *  localabstract:name tcp:port, and a sender listening there). */
    private static Transport local(final String name){return new Transport(){
        private volatile android.net.LocalSocket s;private volatile boolean closed;
        public Transport.Link open()throws IOException,InterruptedException{
            while(!closed){android.net.LocalSocket x=new android.net.LocalSocket();
                try{x.connect(new android.net.LocalSocketAddress(name));s=x;return new Transport.Link(x.getInputStream(),x.getOutputStream(),"시험 "+name,x);}
                catch(IOException e){x.close();Thread.sleep(2000);}}
            throw new InterruptedException();}
        public void close(){closed=true;android.net.LocalSocket x=s;if(x!=null)try{x.close();}catch(IOException e){/* gone */}}
        public String waiting(){return "시험 송신기 기다림 · "+name;}};}
    /** --ei page N: in the set --es orient names, else in both (go). */
    private void pageExtra(Intent in){if(!in.hasExtra("page"))return;String o=in.getStringExtra("orient");int n=in.getIntExtra("page",0);
        if("port".equals(o)||"land".equals(o))pageAt["port".equals(o)?1:0]=n;else pageAt[0]=pageAt[1]=n;}
    @Override protected void onStart(){super.onStart();visible=true;}
    @Override protected void onStop(){visible=false;super.onStop();}
    @Override protected void onResume(){super.onResume();front=true;immersive();keep.run();if(board!=null)board.carShown(true);StartReceiver.cancel(this);installPending();replaySound.sync();ui.post(alarmShow);if(online())ReportUi.flush(this,false);
        if(link!=null&&!LinkService.on)linkNote(true);}   // refused in the background (Android 12+): again now the display shows   // shown: 차 켜지면 자동 실행's note goes
    @Override protected void onPause(){super.onPause();front=false;gearsSync();if(board!=null)board.carShown(false);ui.post(alarmShow);replaySound.sync();}   // 재생 엔진음 stops behind
    @Override public void onWindowFocusChanged(boolean f){super.onWindowFocusChanged(f);if(f)immersive();}
    void immersive(){getWindow().getDecorView().setSystemUiVisibility(   // the window, not the page: 설정 hides the page (SettingsScreen)
        View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);}
    /** 차 없이 열면 리포트부터 (마지막 차 상태와 주행 기록): each set on its 리포트 page; the car's first line goes back. */
    private void reportFirst(){
        int[] was={pageAt[0],pageAt[1]};boolean any=false;
        for(int set=0;set<2;set++){List<Pages.Page> l=pages.of(set==1);for(int i=0;i<l.size();i++){Pages.Page p=l.get(i);if(p.type==Pages.PHONE&&p.screen==Pages.REPORT){pageAt[set]=i;any=true;break;}}}
        if(any)beforeReport=was;
    }
    /** --es report_from <recording in files/rec>: the test path's report from a real drive (DriveLog.fromRecording) into the
     *  drives, as if it had been driven connected. */
    private void reportFrom(Intent in){
        String r=in.getStringExtra("report_from");if(r==null)return;
        try{for(String one:r.split(",")){File f=new File(recDir,one);List<DriveLog.Trip> l=DriveLog.fromRecording(f,driveLog);if(!l.isEmpty())selTrip=l.get(l.size()-1);Log.i(TAG,"report_from "+one+": "+l.size());
                BufferedReader br=Recorder.reader(f);Frame fr=new Frame();try{String s;while((s=br.readLine())!=null)if(fr.feed(s))lastCar.feed(fr.values,Recorder.time(s));}finally{br.close();}}   // its last values as 마지막 차 상태
            saveLast();}
        catch(IOException e){Log.w(TAG,"report_from",e);}
    }
    /** The 리포트 page's inputs (Board, each frame). */
    void reportIn(com.veloster.vehicle.ReportPage.In r){
        List<DriveLog.Trip> l=driveLog.trips;DriveLog.Trip s=selTrip;if(s==null||!l.contains(s))s=l.isEmpty()?null:l.get(0);
        String cl=prefs.getString(CLUTCH,null);if(cl!=clutchSrc){clutchSrc=cl;clutch=com.veloster.vehicle.ClutchLife.parse(cl);}r.clutch=clutch;   // parsed once per change
        r.trips=l;r.sel=driveLog.graph(s);r.car=lastCar;r.live=link!=null&&fresh()&&replayFile==null&&!test;r.driving=driveLog.driving();r.wall=System.currentTimeMillis();
    }
    void selectTrip(DriveLog.Trip t){selTrip=t;}
    /** 리포트 → AI 질문: about the drive the page shows. */
    void askAi(com.veloster.vehicle.ReportPage.In r){
        if(driving()||r.driving&&r.live){toast("주행 중 · 정차 후 사용");return;}
        com.veloster.vehicle.CarSpec s=com.veloster.vehicle.CarSpec.current();   // no car's settings kept: none was ever connected, so none is named
        String car=prefs.getString("car_cfg",null)==null?null:com.veloster.i18n.UiText.t("현대")+" "+com.veloster.i18n.UiText.t(com.veloster.vehicle.CarModel.current().name)+(s==null?"":" · "+s.name());
        AskAi.open(this,car,r.sel,r.trips,r.car);
    }
    /** DCT 클러치 잔량 추이 (ClutchLife, prefs CLUTCH): the car's odd / even values, looked at once a minute, a point a day at most. */
    static final String CLUTCH="clutch_life_2";   // _2: ClutchLife.KEY
    private final com.veloster.vehicle.ClutchLife.Recorder clutchRec=new com.veloster.vehicle.ClutchLife.Recorder();private long clutchAt;
    private String clutchSrc;private com.veloster.vehicle.ClutchLife.Log clutch=com.veloster.vehicle.ClutchLife.EMPTY;
    private void clutchLog(Map<String,Double> v,long wall){
        if(wall>=clutchAt&&wall-clutchAt<60000)return;
        Double o=v.get(LastCar.KEYS[LastCar.LIFE_ODD]),e=v.get(LastCar.KEYS[LastCar.LIFE_EVEN]),k=v.get(LastCar.KEYS[LastCar.ODO]);if(o==null||e==null)return;
        clutchAt=wall;String l=clutchRec.feed(prefs.getString(CLUTCH,null),com.veloster.vehicle.MaintItems.today(),k==null?Float.NaN:k.floatValue(),o.floatValue(),e.floatValue());
        if(l!=null)prefs.edit().putString(CLUTCH,l).apply();
    }
    /** 리포트 list → hold a drive → one confirm → gone (owner 12-09). The drive under way is not in the list. */
    void deleteTrip(final DriveLog.Trip t){
        if(!driveLog.trips.contains(t)){toast("주행 중 · 종료 후 삭제");return;}
        dlg("이 주행 삭제").setMessage(new java.text.SimpleDateFormat("MM-dd HH:mm",Locale.US).format(new java.util.Date(t.start))+String.format(Locale.US," · %.1f km",t.km))
            .setPositiveButton("삭제",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){
                new Thread("trip-delete"){public void run(){boolean ok=driveLog.delete(t);if(ok&&selTrip==t)selTrip=null;toast(ok?"삭제됨":"삭제 실패");}}.start();}})
            .setNegativeButton("취소",null).show();}
    private void tripDone(final DriveLog.Trip t){if(t==null)return;selTrip=t;Log.i(TAG,"drive kept: "+String.format(Locale.US,"%.1f km",t.km));
        toast(String.format(Locale.US,"주행 리포트 · %.1f km",t.km));}
    /** 주행 요약 (the car's TripSummary lines, newest first): the ones not had yet go into the drives (DriveLog.car, the phone's
     *  own drive of the same time becomes one with it); the newest new one is the report's drive and, ended in the last day,
     *  one notification. Reader thread. */
    private void carTrips(List<Map<String,Object>> l){
        if(l==null)return;DriveLog.Trip top=null;
        for(int i=l.size()-1;i>=0;i--){DriveLog.Trip t=driveLog.car(l.get(i));if(t!=null){top=t;Log.i(TAG,"car trip "+t.car+String.format(Locale.US,": %.1f km, launches %d, brakes %d",t.km,t.launches,t.brakes));}}
        if(top==null)return;selTrip=top;
        if(System.currentTimeMillis()-top.end<DAY_MS)notifyTrip(top);
    }
    static final String ACT_TRIP="com.i30pd.seconddisplay.TRIP";static final int TRIP_NOTE=4;   // 1 update, 2 StartReceiver (cancelled at each resume), 3 LinkService: with its number the link's own notification wrote over the summary and took it along (12-26)
    /** 주행 요약's notification (replaced by the next); a tap opens the 리포트 page on that drive. */
    void notifyTrip(DriveLog.Trip t){
        try{Intent i=new Intent(this,MainActivity.class).setAction(ACT_TRIP).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            android.app.PendingIntent pi=android.app.PendingIntent.getActivity(this,TRIP_NOTE,i,android.app.PendingIntent.FLAG_UPDATE_CURRENT|(android.os.Build.VERSION.SDK_INT>=23?android.app.PendingIntent.FLAG_IMMUTABLE:0));
            android.app.NotificationManager nm=(android.app.NotificationManager)getSystemService(Context.NOTIFICATION_SERVICE);
            if(android.os.Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(new android.app.NotificationChannel("trip",com.veloster.vehicle.PhoneText.tr("주행 요약"),android.app.NotificationManager.IMPORTANCE_DEFAULT));
            android.app.Notification n=(android.os.Build.VERSION.SDK_INT>=26?new android.app.Notification.Builder(this,"trip"):new android.app.Notification.Builder(this)).setSmallIcon(android.R.drawable.ic_menu_recent_history)
                .setContentTitle(com.veloster.vehicle.PhoneText.tr("주행 요약")+String.format(Locale.US," · %.1f km",t.km)).setContentText(tripText(t)).setContentIntent(pi).setAutoCancel(true).build();
            nm.notify(TRIP_NOTE,n);}
        catch(RuntimeException e){Log.w(TAG,"notify trip: "+e);}
    }
    /** The notification's line: time · average · fuel · harsh counts (numbers and short nouns). */
    static String tripText(DriveLog.Trip t){
        long m=Math.round(t.ms/60000.0);double kpl=t.kmPerL();
        StringBuilder b=new StringBuilder().append(m/60).append(':').append(m%60<10?"0":"").append(m%60)
            .append(String.format(Locale.US," · %.0f km/h",t.avgKmh()));
        if(!Double.isNaN(kpl))b.append(String.format(Locale.US," · %.1f km/L",kpl));
        b.append(" · ").append(com.veloster.vehicle.PhoneText.tr("급가속")).append(' ').append(t.launches).append(" · ").append(com.veloster.vehicle.PhoneText.tr("급제동")).append(' ').append(t.brakes);
        return b.toString();
    }
    private void tripIntent(Intent in){
        if(!ACT_TRIP.equals(in.getAction()))return;beforeReport=null;
        for(int set=0;set<2;set++){List<Pages.Page> l=pages.of(set==1);for(int i=0;i<l.size();i++){Pages.Page p=l.get(i);if(p.type==Pages.PHONE&&p.screen==Pages.REPORT){pageAt[set]=i;break;}}}
        if(board!=null)board.pageChanged();
    }
    private void saveLast(){lastSaved=System.currentTimeMillis();prefs.edit().putString("last_car",lastCar.save()).apply();}
    /** The phone's battery for the bar (PhoneBar BATT): the sticky ACTION_BATTERY_CHANGED, no permission, no polling: the
     *  system sends it when the level or the charger changes. -1: not known yet. */
    volatile int batt=-1;volatile boolean charging;
    private final android.content.BroadcastReceiver battery=new android.content.BroadcastReceiver(){
        @Override public void onReceive(android.content.Context c,Intent i){battery(i);}};
    private void battery(Intent i){
        if(i==null)return;int lv=i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL,-1),sc=i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE,100),st=i.getIntExtra(android.os.BatteryManager.EXTRA_STATUS,-1);
        batt=lv<0||sc<=0?-1:Math.round(lv*100f/sc);charging=st==android.os.BatteryManager.BATTERY_STATUS_CHARGING||st==android.os.BatteryManager.BATTERY_STATUS_FULL;
        if(board!=null)board.invalidate();
    }
    @Override protected void onDestroy(){if(bare){super.onDestroy();return;}
        try{unregisterReceiver(battery);unregisterReceiver(btWatch);unregisterReceiver(netWatch);}catch(IllegalArgumentException e){/* never registered */}
        if(scanning)try{android.bluetooth.BluetoothAdapter.getDefaultAdapter().cancelDiscovery();}catch(RuntimeException e){/* gone */}   // a search left running slows the link
        if(live==this)live=null;
        if(isFinishing()&&!isChangingConfigurations()){AutoStart.State s=StartReceiver.state(prefs);   // closed by the user: not again in this drive (AutoStart)
            AutoStart.closed(s,System.currentTimeMillis(),link!=null||aclCar);StartReceiver.save(prefs,s);}
        ui.removeCallbacks(linkGone);ui.removeCallbacks(alarmShow);LinkService.hide(this);if(alarmNoted)LinkService.cancel(this);   // the display closed: the link with it
        alive=false;phoneSound.close();transport.close();stopReplay();recorder.stop();tx.shutdown();if(tone!=null)tone.release();super.onDestroy();}

    /** Orientation, screen-on and night brightness from the settings. */
    void applyScreen(){
        String o=prefs.getString("orient","auto");
        setRequestedOrientation(o.equals("land")?ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:o.equals("port")?ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT:ActivityInfo.SCREEN_ORIENTATION_USER);
        keepOn();
        board.hud(prefs.getBoolean("hud",false),"y".equals(prefs.getString("hud_flip","x")));
        if(board.barHide!=prefs.getBoolean("bar_hide",false)){board.barHide=!board.barHide;board.invalidate();}
        {boolean fx=prefs.getBoolean("phone_screen_fx",false);if(com.veloster.vehicle.PitRenderer.screenFx&&!fx)board.fxOff();com.veloster.vehicle.PitRenderer.screenFx=fx;}   // 폰 화면 전환 효과 (owner 12-18): this phone's own, not the car's screen_fx (차 화면 → 기타)
        night(night());
    }
    /** HUD 모드 off (a hold on the flipped board, Board.onLongPress): the phone as always again. */
    void hudOff(){prefs.edit().putBoolean("hud",false).apply();settingsChanged();toast("HUD 모드 끔");}
    /** 화면 켜 두기: while the car talks, a replay runs (not paused), or within 5 min of the last line (or of the start); the engine off
     *  and the phone left in its holder, the screen sleeps (review 2 보통 1: it stayed on all night). Checked each 30 s. */
    private volatile long carAt;   // the car's last line, or a replay last seen running (not lastAt: a paused replay feeds its moment again)
    static final long DEAD_MS=5000,STALL_MS=10000;private final long startAt=SystemClock.uptimeMillis();
    private final Runnable keep=new Runnable(){public void run(){keepOn();offlineNote();tripDone(driveLog.tick(System.currentTimeMillis()));checkUpdate(false,false);board.removeCallbacks(this);board.postDelayed(this,30000);}};
    void keepOn(){long now=SystemClock.uptimeMillis();boolean playing=replayFile!=null&&!replayPaused;if(playing)carAt=now;   // paused or over: 5 min from here
        boolean on=prefs.getBoolean("keep_on",true)&&ScreenRule.on(link!=null,playing,now-Math.max(carAt,startAt));
        if(on)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
    private boolean nightShown;
    /** 밤 모드: 자동 = the tail lamps when the car sends them, else 19:00 to 07:00. */
    boolean night(){
        String m=prefs.getString("night","auto");if(m.equals("day"))return false;if(m.equals("night"))return true;
        Double t=values.get(Telemetry.LABELS[Telemetry.TAIL_LAMP]);if(t==null)t=values.get(Telemetry.LABELS[Telemetry.HEAD_LAMP]);
        if(t!=null)return t>0;
        int h=java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);return h>=19||h<7;
    }
    /** The window's brightness is the phone's own (BRIGHTNESS_OVERRIDE_NONE) unless 밤에 어둡게 is on (off by default) and it
     *  is night: then it slides to night_level over DIM_MS, and back to the phone's level before letting go. Before
     *  2026-12-07 the night (19:00-07:00 by default) set 15 % at once, so the app opened dark in the evening. */
    static final long DIM_MS=1500;
    private android.animation.ValueAnimator dimAnim;private float dimNow=-1;   // -1: not overriding
    void night(boolean on){
        com.veloster.vehicle.DayNight.HOLD.night=on;com.veloster.vehicle.Look.sync(on);   // B 밤 (Look): the app's 낮 / 밤 for the car's pages and sheets
        if(on==nightShown&&board.nightSet)return;nightShown=on;board.nightSet=true;board.night=on;
        if(board.hud){if(dimAnim!=null){dimAnim.cancel();dimAnim=null;}brightness(1f);return;}   // HUD 모드: full brightness, the glass needs it (off: slides back from 1 below)
        final boolean dim=on&&prefs.getBoolean("dim",false);
        if(dimAnim!=null){dimAnim.cancel();dimAnim=null;}
        if(!dim&&dimNow<0)return;   // nothing held: the phone's own brightness stays
        float sys=systemLevel(),to=dim?Math.max(1,prefs.getInt("night_level",30))/100f:sys,from=dimNow<0?sys:dimNow;
        final android.animation.ValueAnimator va=android.animation.ValueAnimator.ofFloat(from,to);va.setDuration(DIM_MS);dimAnim=va;
        va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener(){public void onAnimationUpdate(android.animation.ValueAnimator x){brightness((Float)x.getAnimatedValue());}});
        va.addListener(new android.animation.AnimatorListenerAdapter(){@Override public void onAnimationEnd(android.animation.Animator x){if(dimAnim==va&&!dim){dimAnim=null;brightness(-1);}}});
        va.start();
    }
    private void brightness(float v){dimNow=v;WindowManager.LayoutParams lp=getWindow().getAttributes();lp.screenBrightness=v<0?WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE:v;getWindow().setAttributes(lp);}
    /** The phone's brightness setting as 0..1 (read only), where a dim starts from and returns to. */
    private float systemLevel(){try{return Math.max(0.02f,android.provider.Settings.System.getInt(getContentResolver(),android.provider.Settings.System.SCREEN_BRIGHTNESS)/255f);}catch(android.provider.Settings.SettingNotFoundException e){return 0.5f;}}
    /** The car's screen settings or this phone's own, by the two 차량 설정 따르기 switches. */
    private void keepLook(String k){Object v=edits.waiting(k);if(v!=null)cfg.car.put(k,v);}
    /** 넘긴 하위 페이지 (owner 12-13): a look picked here that the car has not taken yet (it applies edits at 정차) stays as
     *  picked over the car's older value, at start and as cfg lines come, until the car's answer. */
    void applyCfg(){for(int sc:com.veloster.vehicle.PitRenderer.LOOK_SCREENS)keepLook(com.veloster.vehicle.PitRenderer.lookKey(sc));keepLook("eco_coins");keepLook("lambda_down_always");keepLook("shift_target");
        cfg.apply(prefs.getBoolean("follow_look",true),prefs.getString("theme","n"),prefs.getBoolean("follow_units",true));
        com.veloster.vehicle.LyricSync.waiting(edits.waiting(com.veloster.vehicle.LyricSync.KEY),edits.waiting(com.veloster.vehicle.LyricSync.ALL_KEY));   // 가사 싱크 picked here, not in the car yet: as picked, until its answer
        fitPages();if(board!=null)board.pageChanged();}
    /** The pages for the car linked now (Pages.fit): the page on show stays on show, one the car has not gives way to the next. */
    private void fitPages(){if(pages==null)return;Pages.Page[] cur=new Pages.Page[2];for(int s=0;s<2;s++){List<Pages.Page> l=pages.of(s==1);cur[s]=l.get(Math.max(0,Math.min(l.size()-1,pageAt[s])));}
        if(peek!=null&&Pages.missing(peek))peek=null;
        if(!pages.fit())return;
        for(int s=0;s<2;s++){int k=pages.of(s==1).indexOf(cur[s]);pageAt[s]=k>=0?k:Math.min(pageAt[s],pages.of(s==1).size()-1);}
        if(board!=null&&list().get(page()).off)go(Pages.step(list(),page(),1));}

    // ---- lines in ----
    /** "bt cut N" (시험용 바로가기, adb): the link closed here and no listening for N s, as a phone that went away. */
    final com.veloster.vehicle.TestShortcut.Cut btCut=new com.veloster.vehicle.TestShortcut.Cut();
    void linkLoop(){
        while(alive){
            for(long h;alive&&(h=btCut.left(SystemClock.uptimeMillis()))>0;)SystemClock.sleep(Math.min(h,200));
            Transport.Link l=null;
            try{status="";
                l=transport.open();carLine=BackupStore.OLD_LINE;peaks.link();linkAt=SystemClock.uptimeMillis();link=l;everLinked=true;status="연결됨 · "+l.peer;Log.i(TAG,"connected "+l.peer);
                String back=btCut.back(SystemClock.uptimeMillis());if(back!=null)Log.i(com.veloster.vehicle.TestShortcut.TAG,"TEST bt back: linked "+back);
                if(transport instanceof BtTransport&&((BtTransport)transport).peer!=null)prefs.edit().putString("car_bt",((BtTransport)transport).peer).apply();   // 차에 연결 knows the car
                if(!test&&prefs.getBoolean("auto_rec",true))startRec();   // 가짜 차 · 시험 소켓: no drive file (owner 12-12; sim rec is kept on purpose: test false)
                runOnUiThread(new Runnable(){public void run(){linkChanged();linkNote(true);phoneSound.linked();Dest.linked(MainActivity.this);PackOut.linked();}});   // 보낼 목적지 kept before the car (owner 12-15)
                final Transport.Link lk=l;
                final long at=SystemClock.uptimeMillis();
                wxSent=null;wxNow();   // 날씨: the kept forecast for the new connection
                new Thread("bt-ping"){public void run(){int pings=0,l0=lines;while(link==lk){send(Frame.ping(SystemClock.uptimeMillis()));SystemClock.sleep(2000);if(++pings%300==0)wxNow();
                    if(pings%30==0){int l1=lines;String ln=linkLine(l1-l0,60);l0=l1;if(recorder.on())recorder.line(System.currentTimeMillis(),ln);}   // P4: the link's numbers into the drive file each minute   // and every 10 min: a fetch when due   // through tx: a car that stops reading blocks the write there, not this silence check
                    long q=SystemClock.uptimeMillis();if(link==lk&&q-at>DEAD_MS&&q-lastAt>DEAD_MS){Log.i(TAG,"silent, closing");lk.close();return;}
                    if(link==lk&&lk.stalled(STALL_MS)){Log.i(TAG,"write stalled "+STALL_MS+" ms, closing");lk.close();return;}}}}.start();   // the car reads no more: the write would wait for ever (Transport.Link.stalled)   // the car sends hb each second: a link silent 5 s is dead, close it so the next accept takes the car back (review 2 의심 1)
                send(com.veloster.vehicle.StateBin.ASK);   // 바뀐 값만 바이너리 (12-20): a car that knows it sends binary state frames, an older one ignores it
                java.io.InputStream r=new java.io.BufferedInputStream(l.in,16384);String line;java.io.ByteArrayOutputStream lb=new java.io.ByteArrayOutputStream();
                com.veloster.vehicle.StateBin.Dec dec=new com.veloster.vehicle.StateBin.Dec();boolean binSeen=false;
                while(alive&&(line=com.veloster.vehicle.StateBin.read(r,lb,Frame.MAX_LINE,dec))!=null){   // bounded: a stream with no newline cannot fill the memory
                    if(!binSeen&&dec.ready){binSeen=true;Log.i(TAG,"LINK state bin on");}
                    handle(line,true);}   // a frame comes back as the car's JSON line: parsing, drive files, replays as before
            }catch(InterruptedException e){return;}
            catch(IOException e){Log.i(TAG,"dropped: "+e);}
            finally{if(alive&&l!=null&&lastAt>=linkAt){drops++;dropAt=System.currentTimeMillis();com.veloster.vehicle.WhyLog.SHARED.note(com.veloster.vehicle.CarEngine.WHY_LINK,dropAt);Log.i(TAG,"LINK drop "+drops+", rtt "+rtt+" ms");}   // P4: a link the car had spoken on
                link=null;com.veloster.vehicle.PhonePage.nav(null);if(l!=null)l.close();if(recorder.on())recorder.pause(System.currentTimeMillis());if(lastCar.any())saveLast();carUp.offline();art.offline();runOnUiThread(new Runnable(){public void run(){if(edits.offline()>0)toast("보내기 실패 · 연결 시 재전송");editsChanged();linkChanged();linkNote(false);phoneSound.linked();}});}
            if(alive){status="";rtt=-1;SystemClock.sleep(500);}
        }
    }
    /** The status line's left part. */
    String statusText(){
        File f=replayFile;if(f==DEMO)return "데모 주행";if(f!=null)return "재생 "+replaySpeed+"× · "+f.getName();
        String s=status;return link==null&&s.isEmpty()?transport.waiting():s;
    }
    /** One line from the head unit or a replay (record: keep it in the drive file). */
    synchronized void handle(String line,boolean record){
        long now=SystemClock.uptimeMillis();
        if(record&&recorder.on()&&!line.startsWith("{\"artp\":"))recorder.line(System.currentTimeMillis(),line);   // not the car's album art parts (issue #11)
        final File played=replayFile;if(!record&&played==null)return;   // a replay stopped this moment: its last line is no longer shown (nor the car's peak)
        if(record&&replayFile!=null)stopReplay();   // the car is here: a replay's key list would remap its values (review 2 보통 3)
        boolean state=frame.feed(line);
        if(!record&&Frame.liveOnly(frame.kind))state=false;   // a replay: what the car keeps or decides (its settings, curve, meter,
        // records, answers) is not this car now
        else switch(frame.kind){
            case Frame.LABELS:remote.labels(frame.labels());break;
            case Frame.HELLO:if(record)carLine=BackupStore.carLine(frame.fields.get("line"));RemoteState.torque(frame.torque);art.carSends("1".equals(frame.fields.get("artp")));break;   // the car sends its album art when asked
            case Frame.PONG:if(frame.pong>0)rtt=now-frame.pong;break;
            case Frame.CFG:{final Map<String,Object> v=frame.cfg;final boolean full=frame.cfgFull;
                runOnUiThread(new Runnable(){public void run(){cfg.merge(v,full);phoneSound.settings();if(!test)prefs.edit().putString("car_cfg",cfg.line()).apply();sound.carChanged();floatSet.carChanged();carSheet.carChanged();String th=Theme.current().id;applyCfg();
                    if(screen!=null&&!th.equals(Theme.current().id))screen.restyle();   // the car's theme came (차 화면 → 차에 적용): the whole screen in it, not only the rows that changed
                    editsChanged();linkChanged();}});break;}
            case Frame.DYNO:{final String c=frame.dyno;if(c!=null)runOnUiThread(new Runnable(){public void run(){prefs.edit().putString("car_dyno",c).apply();dynoIn();}});break;}   // the car's 휠 다이노 results
            case Frame.POWER:if(frame.power!=null)com.veloster.vehicle.PowerCurve.shared().decode(frame.power);break;   // the car's learned curve: 학습 %, RPM bar shades, MAX
            case Frame.MAINT:{final Map<String,Object> v=frame.maint;runOnUiThread(new Runnable(){public void run(){edits.car(v);sendEdits();editsChanged();
                if(!test){lastCar.maint(edits,remote.model.profile(),com.veloster.vehicle.MaintItems.today());saveLast();}}});break;}
            case Frame.ACK:{final Map<String,Object> v=frame.ack;
                if(v!=null&&("art".equals(v.get("ack"))||"lyr".equals(v.get("ack")))){art.ack(v);break;}
                if(v!=null&&"media".equals(v.get("ack"))){mediaAsked=0;break;}   // ◀◀ ▶/❚❚ ▶▶: the car took it
                if(v!=null&&"dest".equals(v.get("ack"))){Dest.ack(MainActivity.this,v);break;}   // 내비 목적지: the car's answer
                if(v!=null&&"psound".equals(v.get("ack"))){phoneSound.ack(Boolean.TRUE.equals(v.get("on")));break;}   // 폰 엔진음: the car's own rests
                if(PackOut.answer(MainActivity.this,v))break;   // 녹음 엔진음 음원팩, 벨로스터 3D 모델: the car's answer
                if(v!=null&&"navsearch".equals(v.get("ack"))){Dest.naviAck(MainActivity.this,v);break;}   // 내비 검색: the stock navigation's list
                if(v!=null&&"backup".equals(v.get("state"))){final String j=BackupStore.extract(line);runOnUiThread(new Runnable(){public void run(){backupIn(j);}});break;}
                if(v!=null&&"edit".equals(v.get("ack")))runOnUiThread(new Runnable(){public void run(){
                int n=edits.results.size();String top=n>0?edits.results.get(0):null;long la=edits.lastAt;edits.ack(v);saveEdits();if("older".equals(v.get("state"))||"refused".equals(v.get("state")))applyCfg();   // the car's value stays: here too
                if(edits.lastAt!=la)undoBar();   // 되돌리기 5 s (B2)
                if(!edits.results.isEmpty()&&edits.results.get(0)!=top)toast(edits.results.get(0));editsChanged();}});break;}
            case Frame.UP:carUp.line(frame);break;
            case Frame.MEDIA:art.line(frame.media);break;
            case Frame.ARTP:art.carPart(frame.artp);break;   // the car's album art (issue #11)
            case Frame.NAVI:com.veloster.vehicle.PhonePage.nav(frame.navi);break;   // the HUD pages' guidance row
            case Frame.LANE:remote.lane(frame.lane,now);break;   // 크루즈 · 차로: 네온 드라이브, 내 차 3D
            case Frame.LOC:if(!test&&!frame.loc.equals(prefs.getString(WxJob.CELL,null)))prefs.edit().putString(WxJob.CELL,frame.loc).apply();wxNow();break;   // 날씨: the car's 0.1° cell   // the car's track: the bar shows it, its art filled when the car has none
            case Frame.SUMS:if(com.veloster.vehicle.CarSums.take(frame.sums,com.veloster.vehicle.CarEngine.stats))sumsAt=now;break;   // TRIP · 에코 · 기록: the car's numbers, not counted here (all_dup 3A)
            case Frame.PEAKS:peaks.line(frame.peaks,SystemClock.elapsedRealtime());break;   // 최고값: the car's own
            case Frame.TRIPS:if(DriveLog.live(record,test))carTrips(frame.trips);break;   // 주행 요약: the car's drives (ACC off), new ones kept
            case Frame.BTLOG:{StringBuilder b=new StringBuilder();for(String s:frame.btlog){Log.i(TAG,"CAR LINK "+s);b.append(b.length()>0?"\n":"").append(s);}   // the car's tries with CarPlay on / off, for 문제 신고
                if(!test)prefs.edit().putString("car_link",b.toString()).apply();break;}
            case Frame.CRASH:{String clr=ReportUi.carClear(this,frame.crash);if(clr!=null)send(clr);   // 신고 뒤 삭제: the reported ones deleted on the car too
                final int n=ReportUi.carTake(this,frame.crash);if(n>0){Log.i(TAG,"car crash records: "+n+" new");final int all=ReportUi.carCount(this);runOnUiThread(new Runnable(){public void run(){toast("차 오류 기록 · "+all);if(screen!=null)screen.refresh();}});}break;}   // 오류 자동 첨부: kept for 문제 신고, nothing sent
            case Frame.TAXI:{final Map<String,Object> v=frame.taxi;runOnUiThread(new Runnable(){public void run(){com.veloster.vehicle.RemoteConfig.taxi(v);}});break;}
            default:break;
        }
        if(state&&record){phoneSound.line(frame.values,now);carUp.up.stateLine(now);com.veloster.vehicle.WhyLog.SHARED.note(frame.why,System.currentTimeMillis());   // '—' 이유 · 연결 끊김 기록 (설정 → 연결 · 주행 기록)
               // 차 업데이트 paces its parts by these gaps
            Double kmh=frame.values.get(Telemetry.LABELS[7]);liveKmh=kmh==null?Double.NaN:kmh;liveAt=now;
            SettingsScreen sc=screen;carUp.up.shown=front&&driving()&&(sc==null||!sc.open());}   // 미리 보내기: gentle only while the car is shown live and drives   // the car's speed (driving()): a replay's (record false) never
        if(state){long up=SystemClock.elapsedRealtime();peaks.source(record?null:played,up);   // elapsed: the phone asleep counts (an older car's next drive)
            peaks.feed(remote.apply(frame.values,frame.fields.get("fuel"),frame.fields.get("trans"),now).samples,up);
            if(!tripsDue){tripsDue=true;runOnUiThread(trips);}   // 에코 · VFD · 워프 trips: on the UI thread, which draws them (the car: its main thread)
            if(DriveLog.live(record,test)){long wall=System.currentTimeMillis();   // the car's own drive: never a replay, the demo or the test path
                tripDone(driveLog.feed(frame.values,wall));
                if(lastCar.feed(frame.values,wall)&&wall-lastSaved>10000)saveLast();
                clutchLog(frame.values,wall);
                if(beforeReport!=null){final int[] b=beforeReport;beforeReport=null;runOnUiThread(new Runnable(){public void run(){
                    Pages.Page p=current();if(p.type==Pages.PHONE&&p.screen==Pages.REPORT){pageAt[0]=b[0];pageAt[1]=b[1];board.pageChanged();}}});}}
            {String k=Telemetry.LABELS[Telemetry.GRADE];Double g=frame.values.get(k);if(g!=null)frame.values.put(k,(double)Telemetry.displayValue(Telemetry.GRADE,g.floatValue()));}   // 경사 comes in %: the tiles, their graphs and warnings in the unit shown
            values=frame.values;shiftHu="true".equals(frame.fields.get("shift"));warnings();
            for(String k:graphKeys){Trace t=traces.get(k);if(t==null){t=new Trace();traces.put(k,t);}Double d=values.get(k);t.add(now,d==null?Double.NaN:d);}
            long at;try{at=Long.parseLong(frame.fields.get("at"));}catch(RuntimeException e){at=now;}   // a sender without "at": the phone's clock
            trail.add(at,now,val(9),val(10),val(Telemetry.BRAKE_SWITCH),val(Telemetry.STEERING),val(11),val(12));}
        if(frame.kind!=Frame.NONE){if(record&&lastAt<linkAt)runOnUiThread(heardNote);   // the first line on this link: 연결 중 → 연결됨 (owner 12-12)
            if(lastAt>0&&record)maxGap=Math.max(maxGap,now-lastAt);lastAt=now;if(record)carAt=now;lines++;if(board!=null)board.wake();}
    }
    /** The trips the car's engine tick counts (ClusterRenderer.trips), here from the latest state: until 1.11 nothing counted
     *  them on the phone (에코: its bottles empty, its fare 0). One post at a time. */
    private volatile boolean tripsDue;
    /** When the car's numbers last came (CarSums): without them for SUMS_MS (a replay, the demo, a car before 12-18) the phone
     *  counts the drive itself, as before. */
    private volatile long sumsAt=Long.MIN_VALUE/2;static final long SUMS_MS=3000;
    private final com.veloster.vehicle.TripSummary ownTrip=new com.veloster.vehicle.TripSummary();
    private final Runnable trips=new Runnable(){public void run(){tripsDue=false;com.veloster.vehicle.CarEngine.CarState s=com.veloster.vehicle.CarEngine.state;
        if(s==null)return;
        if(SystemClock.uptimeMillis()-sumsAt>SUMS_MS)com.veloster.vehicle.CarSums.own(ownTrip,s.samples,s.at,System.currentTimeMillis());
        com.veloster.vehicle.ClusterRenderer.trips(s.samples,s.profile,s.at);}};
    /** The last state line's value of signal i as sent (Telemetry.displayValue), NaN when it did not send it. */
    private float val(int i){Double d=values.get(Telemetry.LABELS[i]);return d==null?Float.NaN:d.floatValue();}
    /** 칸 경고음: the tiles over their limits on every page in use (TileAlarm: when; here: the tone, and what stops it all: 설정 or
     *  칸 편집 in front, a replay or 데모, 경고음 off). */
    private void warnings(){
        try{SettingsScreen sc=screen;Board b=board;
            boolean on=alive&&tone!=null&&prefs.getBoolean("sound",true)&&replayFile==null&&b!=null&&!(front&&(b.editing||sc!=null&&sc.open()));
            if(alarm.step(pages,b!=null&&b.getHeight()>b.getWidth(),on,values,SystemClock.uptimeMillis())){tone.startTone(ToneGenerator.TONE_PROP_BEEP2,300);ui.post(alarmShow);}
            if(alarm.started()&&front&&!b.listOpen&&alarm.rings(current(),SystemClock.uptimeMillis()))toast("화면 누르기: 경고음 멈춤");}
        catch(java.util.ConcurrentModificationException|java.util.NoSuchElementException|IndexOutOfBoundsException e){/* the editor changed a page this moment (the reader can see it half done): the next line looks again */}
    }
    /** 어느 칸 때문인지 where its tile is not in sight: a bar over another page, ☷ or 내 차, the link's notification behind another
     *  app. From the beep until there is nothing to name (TileAlarm.sounding: 2 s after the last line too). UI thread. */
    private final Runnable alarmShow=new Runnable(){public void run(){ui.removeCallbacks(this);if(!alive||board==null)return;
        long now=SystemClock.uptimeMillis();List<Pages.Tile> l=alarm.sounding(front&&!board.listOpen?current():null,now);boolean rings=alarm.rings(now);
        java.util.LinkedHashSet<String> s=new java.util.LinkedHashSet<String>();
        for(Pages.Tile t:l){Double v=values.get(t.key);int i=TileDraw.index(t.key);if(v!=null)s.add(com.veloster.i18n.UiText.t(t.title())+" "+TileDraw.text(i,v)+(i<0?"":" "+Telemetry.UNITS[i]));}
        String text=android.text.TextUtils.join(" · ",s);
        alarmBar(front?text:"",rings);alarmNote(front?"":text,rings);
        if(rings||!alarm.sounding(null,now).isEmpty())ui.postDelayed(this,500);}};   // the numbers move, the page may turn
    /** A tap on the tile's page, on the bar, or 조용히 in the notification. */
    void quiet(){alarm.mute();alarmShow.run();board.invalidate();}
    private LinearLayout alarmView;private boolean alarmNoted;
    private void alarmBar(String text,boolean rings){
        if(text.isEmpty()){if(alarmView!=null){((android.view.ViewGroup)alarmView.getParent()).removeView(alarmView);alarmView=null;}return;}
        if(alarmView==null){alarmView=bar(new Runnable(){public void run(){quiet();}});alarmView.setOnClickListener(new View.OnClickListener(){public void onClick(View v){quiet();}});}
        ((TextView)alarmView.getChildAt(0)).setText(text);((TextView)alarmView.getChildAt(1)).setText(com.veloster.vehicle.PhoneText.tr(rings?"조용히":"닫기"));}
    private void alarmNote(String text,boolean rings){
        if(!text.isEmpty()){alarmNoted=true;LinkService.alarm(this,text,rings);}
        else if(alarmNoted){alarmNoted=false;if(LinkService.on)LinkService.show(this,link==null?"재연결 중":heard()?"연결됨":"연결 중");else LinkService.cancel(this);}}
    /** Shift lamp: 설정's rpm when set, else the head unit's own judgement. */
    boolean shiftNow(){
        int r=prefs.getInt("shift_rpm",0);if(r<0)return false;
        if(r==0)return shiftHu&&fresh();
        Double v=values.get(Telemetry.LABELS[0]);return v!=null&&v>=r&&fresh();
    }
    boolean fresh(){return lastAt>0&&SystemClock.uptimeMillis()-lastAt<2000;}
    /** When this link opened (uptime ms): the car has sent a line on it once lastAt is past it. */
    volatile long linkAt;
    /** A line came on the open link: before it, the bar and 설정 say 연결 중 (owner 12-12). */
    boolean heard(){return link!=null&&lastAt>=linkAt;}
    // ---- 연결 알림 (LinkService, owner 12-12): up while the car is linked, so the system keeps the app behind another ----
    final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable linkGone=new Runnable(){public void run(){if(link==null)LinkService.hide(MainActivity.this);}};
    private final Runnable heardNote=new Runnable(){public void run(){if(link!=null)LinkService.show(MainActivity.this,"연결됨");}};
    /** UI thread. The link came (연결 중 till its first line) or went (재연결 중 for Recorder.RESUME_MS, the drive file's wait
     *  too, then down: a link back in that minute keeps it without a new start, which the background could refuse). */
    void linkNote(boolean up){ui.removeCallbacks(linkGone);
        if(up)LinkService.show(this,heard()?"연결됨":"연결 중");
        else if(LinkService.on){LinkService.show(this,"재연결 중");ui.postDelayed(linkGone,Recorder.RESUME_MS);}}

    // ---- recording ----
    void startRec(){
        try{recorder.start(System.currentTimeMillis());
            Recorder.prune(recDir,prefs.getInt("rec_mb",500)*1048576L,prefs.getInt("rec_days",30)*86400000L,System.currentTimeMillis(),recorder.current());
            send(Frame.rec(true));}
        catch(IOException e){toast("기록 실패: "+e.getMessage());}
    }
    void stopRec(boolean cmd){recorder.stop();if(cmd)send(Frame.rec(false));}
    /** One thread for the commands, so they reach the car in the order made (a thread each could swap REC on / off or two
     *  edits, 2026-12-09). */
    private final java.util.concurrent.ExecutorService tx=java.util.concurrent.Executors.newSingleThreadExecutor();
    // ---- 날씨 (WxFetch, WxJob): the forecast for the car's cell, fetched when due and online, sent when it changed ----
    private volatile String wxSent;private final java.util.concurrent.atomic.AtomicBoolean wxBusy=new java.util.concurrent.atomic.AtomicBoolean();
    void wxNow(){
        if(test||!wxBusy.compareAndSet(false,true))return;
        new Thread("wx"){public void run(){try{
            if(online())WxJob.fetch(MainActivity.this);
            String l=WxJob.carLine(MainActivity.this);
            if(l!=null&&!online())l=l.substring(0,l.length()-1)+",\"off\":1}";   // 오프라인 (P1): the car's band says the kept forecast's age
            if(l!=null&&link!=null&&!l.equals(wxSent)){wxSent=l;send(l);Log.i(TAG,"WX sent "+l.length()+" B");}}
            finally{wxBusy.set(false);}}}.start();
    }
    void send(String cmd){final Transport.Link l=link;final String c=cmd;if(l!=null)try{tx.execute(new Runnable(){public void run(){try{l.send(c);}catch(IOException e){/* the reader sees the drop */}}});}catch(java.util.concurrent.RejectedExecutionException e){/* closing (onDestroy) */}}

    /** 재생 바 (ReplayBar, owner 12-10): the moment played (its line's time, ms), a seek asked (ms, -1: none), paused, held
     *  (a finger on the bar: the thread waits as paused, showing each moment sought), the file's index (null while read). */
    volatile long replayAt;final java.util.concurrent.atomic.AtomicLong replaySeek=new java.util.concurrent.atomic.AtomicLong(-1);
    volatile boolean replayPaused,replayHold;volatile ReplaySeek replayIdx;
    /** 재생 엔진음 (재생 바's button). */
    final ReplaySound replaySound=new ReplaySound(this);final PhoneSound phoneSound=new PhoneSound(this);
    void replay(final File f,float speed){
        if(link!=null){toast("차 연결 중 · 재생 불가");return;}
        stopReplay();alarm.clear();replayFile=f;replaySpeed=speed;replayPaused=false;replayHold=false;replaySeek.set(-1);replayAt=0;
        new Thread("replay-index"){public void run(){try{long t0=SystemClock.uptimeMillis();ReplaySeek x=ReplaySeek.of(f);if(replayFile==f)replayIdx=x;
            Log.i(TAG,"REPLAY index "+x.n+" points, "+f.length()/1024+" KB in "+(SystemClock.uptimeMillis()-t0)+" ms");}catch(IOException e){/* no seeking: it plays on */}}}.start();
        replayer=new Thread("replay"){public void run(){
            while(alive&&replayFile==f){
                try{if(!play(f)&&alive&&replayFile==f){toast("차 값 없음");stopReplay();break;}}   // no state line in it (a file of hello and labels only, kept before 12-10): it looped from the top without a pause, a core busy
                catch(IOException e){status="재생 파일 없음 · "+f;SystemClock.sleep(2000);}
                if(!replayLoop)break;
            }}};
        replayer.start();replaySound.sync();
    }
    /** The file once from the start, or from where a seek puts it (the labels line in force fed first); returns at its end,
     *  false when it read the whole file from the start without a state line (none in it). */
    private boolean play(File f)throws IOException{
        BufferedReader r=ReplaySeek.open(f,0);peaks.jump();   // from the start (again)
        try{long prev=-1,fedAt=0;boolean jump=true,sought=false;String last=null;   // jump: the start or a seek: lines without waiting up to the first state line (paused too)
            while(alive&&replayFile==f){
                ReplaySeek ix=replayIdx;
                if(ix!=null&&replaySeek.get()>=0){int i=ix.find(replaySeek.getAndSet(-1));r.close();
                    if(ix.labels(i)>=0){BufferedReader q=ReplaySeek.open(f,ix.labels(i));try{String l=q.readLine();if(l!=null)handle(l,false);}finally{q.close();}}
                    r=ReplaySeek.open(f,ix.offset(i));prev=-1;jump=true;replayAt=ix.time(i);traces.clear();peaks.jump();sought=true;continue;}   // the graphs' last minute was another moment
                if(ScreenRule.held(replayPaused,replayHold,front)&&!jump){long now=SystemClock.uptimeMillis();   // paused: the moment held, fed again so the screen does not go grey (연결 끊김)
                    if(front&&last!=null&&now-fedAt>=500){fedAt=now;handle(last,false);}SystemClock.sleep(front?30:300);continue;}
                String l=r.readLine();if(l==null)return last!=null||sought;
                long t=Recorder.time(l);
                if(!jump){long d=t>0&&prev>0&&t>prev?Math.min(2000,(long)((t-prev)/replaySpeed)):t<0?(long)(100/replaySpeed):0,end=SystemClock.uptimeMillis()+d;
                    for(long left=d;left>0&&alive&&replayFile==f&&replaySeek.get()<0&&!ScreenRule.held(replayPaused,replayHold,front);left=end-SystemClock.uptimeMillis())SystemClock.sleep(Math.min(50,left));   // a seek or a pause cuts the wait
                    if(replaySeek.get()>=0&&replayIdx!=null)continue;}   // the seek first: this line was before it
                if(t>0){prev=t;replayAt=t;}
                handle(l,false);
                if(frame.kind==Frame.STATE){last=l;jump=false;}}   // the moment sought is on screen
            return true;}   // stopped
        finally{r.close();}
    }
    // ---- 데모 주행 (DemoDrive): played as a replay, so nothing of it is kept ----
    static final File DEMO=new File("demo");
    boolean demoOn(){return replayFile==DEMO;}
    void demo(){
        if(link!=null){toast("차 연결 중 · 데모 불가");return;}
        stopReplay();alarm.clear();replayFile=DEMO;replaySpeed=1;replaySeek.set(-1);replayAt=0;
        ReplaySeek loop=new ReplaySeek();loop.last=Math.round(DemoDrive.LOOP_S*1000);loop.n=1;replayIdx=loop;   // 재생 바: one loop the track
        replayer=new Thread("demo"){public void run(){DemoDrive d=new DemoDrive();handle(DemoDrive.labels(),false);double t=0;String l=null;long was=SystemClock.uptimeMillis(),fedAt=0;
            for(long due=was;alive&&replayFile==DEMO;){long now=SystemClock.uptimeMillis(),sk=replaySeek.getAndSet(-1);boolean held=ScreenRule.held(replayPaused,replayHold,front);
                if(sk>=0){d=new DemoDrive();t=sk/1000.0;l=null;traces.clear();peaks.jump();}   // a seek: a new drive driven up to there (DemoDrive.line); the graphs' last minute was another moment
                else if(!held)t+=(now-was)/1000.0*replaySpeed;
                was=now;
                if(l==null||!held){l=d.line(t);handle(l,false);fedAt=now;}
                else if(front&&now-fedAt>=500){handle(l,false);fedAt=now;}   // paused: the moment held, fed again so the screen does not go grey (연결 끊김)
                replayAt=Math.round(t%DemoDrive.LOOP_S*1000);
                due=Math.max(due+(front?81:300),now);SystemClock.sleep(Math.max(0,due-SystemClock.uptimeMillis()));}}};   // the car's pace: one line a hscan chunk (81 ms, ~12 Hz); 2×..8× moves t faster; late (a busy phone), no burst to catch up
        replayer.start();replaySound.sync();
    }
    void stopReplay(){if(replayFile!=null)alarm.clear();replayFile=null;replayIdx=null;replayPaused=false;replayHold=false;Thread t=replayer;replayer=null;if(t!=null)t.interrupt();replaySound.sync();}

    // ---- pages ----
    File pagesFile(){return new File(getFilesDir(),"pages.json");}
    Pages loadPages(){
        portrait=getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_PORTRAIT;   // the set two old ones merge on (Pages.align); onSizeChanged keeps it after
        Pages p;try{p=Pages.parse(read(pagesFile()),portrait);}catch(Exception e){p=Pages.defaults();}
        p.fit();return p;
    }
    void savePages(){
        File t=new File(getFilesDir(),"pages.tmp");   // written aside, then put in place: a kill mid-write (an update, the system) left half a file, read back as the defaults (the user's set gone)
        try{java.io.Writer w=new java.io.OutputStreamWriter(new java.io.FileOutputStream(t),"UTF-8");try{w.write(pages.toJson());}finally{w.close();}
            if(!DriveLog.place(t,pagesFile()))throw new IOException("rename");}
        catch(IOException e){t.delete();toast("저장 실패: "+e.getMessage());}
        graphKeys=pages.graphKeys();
        prefs.edit().putInt("page_land",pageAt[0]).putInt("page_port",pageAt[1]).apply();
    }
    static String read(File f)throws IOException{
        StringBuilder b=new StringBuilder();BufferedReader r=Recorder.reader(f);try{String l;while((l=r.readLine())!=null)b.append(l).append('\n');}finally{r.close();}return b.toString();
    }
    /** The set the screen shows now. */
    List<Pages.Page> list(){return pages.of(portrait);}
    int page(){return Math.max(0,Math.min(list().size()-1,pageAt[portrait?1:0]));}
    /** 대기 단 (owner 12-11): the car asks the TCU's 01A5 every second while this phone shows the 파워트레인 screen in front.
     *  Told on a change only, afresh on a new link (the car lets a dropped one go by itself). UI thread (Board's frame, onPause). */
    private Transport.Link gearsLink;private boolean gearsOn;
    void gearsSync(){Transport.Link l=link;Pages.Page p=l==null?null:current();boolean on=front&&p!=null&&p.type==Pages.DASH&&p.screen==com.veloster.vehicle.ClusterPicker.TRAIN;
        if(l!=gearsLink){gearsLink=l;gearsOn=false;}
        if(l!=null&&on!=gearsOn){gearsOn=on;send(Frame.gears(on));}}
    Pages.Page current(){return peek!=null?peek:list().get(page());}
    /** A layout picked from ☷'s 다른 화면: on show over the set until the next page turn, never saved (as the dashboard's
     *  list shows a screen that is not a favourite). 페이지로 추가 (hold it in ☷) keeps it. */
    Pages.Page peek;
    void peek(Pages.Page p){if(p.type==Pages.DASH)p.rows=Pages.rowsFor(p.screen,portrait);peek=p;board.pageChanged();}
    /** A page turn (a sideways flick): the next page that is on (Pages.step); from a 다른 화면 layout, back to the page it covered. */
    void turn(int dir){go(peek!=null?page():Pages.step(list(),page(),dir));}
    /** ☷ 편집's drag: page from to place to, the page on show kept on show (saved when the finger lifts). */
    void movePage(int from,int to){Pages.Page[] cur=new Pages.Page[2];for(int s=0;s<2;s++){List<Pages.Page> l=pages.of(s==1);cur[s]=l.get(Math.max(0,Math.min(l.size()-1,pageAt[s])));}
        pages.move(from,to);for(int s=0;s<2;s++)pageAt[s]=pages.of(s==1).indexOf(cur[s]);}   // both sets (one list), each keeps its page on show
    /** ☷ 편집's 켬 · 끔: the last page on stays on. */
    void togglePage(int i){if(!pages.toggle(i)){toast("켠 사용 화면 1개 이상 필요");return;}savePages();board.invalidate();}
    void go(int p){peek=null;int n=list().size();if(n==0)return;pageAt[0]=pageAt[1]=((p%n)+n)%n;board.pageChanged();   // both sets (one list): turning the phone keeps the page (owner 2026-12-11)
        prefs.edit().putInt("page_land",pageAt[0]).putInt("page_port",pageAt[1]).apply();}

    static String pageName(Pages.Page p){
        if(p.type==Pages.PHONE)return com.veloster.vehicle.PhonePage.NAMES[Math.max(0,Math.min(com.veloster.vehicle.PhonePage.NAMES.length-1,p.screen))];
        if(p.type==Pages.FREE)return "칸 배치"+(p.name.isEmpty()?"":" · "+p.name);
        return "계기판 · "+(p.screen>=0&&p.screen<ClusterPicker.NAMES.length?ClusterPicker.NAMES[p.screen]:"?");
    }
    String setName(){return portrait?"세로":"가로";}   // a tile page's placement: each set its own

    // ---- dialogs ----
    /** Every dialog in the dashboard settings' look (Sheet). */
    Sheet dlg(String title){return new Sheet(this,title);}
    /** 음악 · 8비트 · 아케이드's ◀◀ ▶/❚❚ ▶▶ (-1, 0, 1) to the car, which presses it and answers; an older dashboard answers nothing. */
    void mediaKey(int k){final long at=mediaAsked=SystemClock.uptimeMillis();send(Frame.media(k));
        board.postDelayed(new Runnable(){public void run(){if(mediaAsked==at){mediaAsked=0;toast("차 응답 없음");}}},3000);}
    private volatile long mediaAsked;
    void toast(final String s){runOnUiThread(new Runnable(){public void run(){String t=com.veloster.vehicle.PhoneText.tr(s);
        if(board!=null&&board.replayBarOn()){board.replayBar.say(t,SystemClock.uptimeMillis());board.invalidate();return;}   // 재생 바 위에 (ReplayBar.say)
        com.veloster.vehicle.Win.toast(MainActivity.this,t,true);}});}   // B band (Win.toast)

    void menu(){
        final Pages.Page p=current();
        final List<String> items=new ArrayList<String>();final List<Runnable> acts=new ArrayList<Runnable>();
        if(p.type==Pages.FREE){items.add("칸 편집");acts.add(new Runnable(){public void run(){board.editing=true;}});tileRows(items,acts);}   // pages: the top bar's ☷ (Board.listOpen)
        items.add("## HUD 모드");acts.add(null);   // owner 12-11: one tap from ⚙, the flip with it (was 설정 → 화면 · 밤); off: hold the screen
        for(final String f:new String[]{"x","y"}){items.add(f.equals("x")?"켜기 · 좌우 반전":"켜기 · 상하 반전");
            acts.add(new Runnable(){public void run(){prefs.edit().putBoolean("hud",true).putString("hud_flip",f).apply();settingsChanged();}});}
        items.add("ⓘ 화면 길게 누르면 HUD 모드 끔");acts.add(null);
        items.add("## 주행 기록");acts.add(null);
        if(recorder.on()||link!=null){items.add(recorder.on()?"기록 중지":"기록 시작");acts.add(new Runnable(){public void run(){if(recorder.on())stopRec(true);else startRec();}});}
        else{items.add("⊘ 기록 시작: 차 연결 필요");acts.add(null);}   // owner 12-10: only the car's lines go in a recording
        items.add("기록 목록");acts.add(new Runnable(){public void run(){records();}});
        items.add(demoOn()?"데모 중지":"데모 주행");acts.add(new Runnable(){public void run(){if(demoOn())stopReplay();else demo();}});
        if(replayFile!=null&&!demoOn()){items.add("재생 중지");acts.add(new Runnable(){public void run(){stopReplay();}});
            items.add("재생 속도: "+replaySpeed+"×"+Sheet.OPENS);acts.add(new Runnable(){public void run(){speedMenu();}});}
        items.add("## 차");acts.add(null);
        {int n=edits.pending.size();items.add(n>0?"차 설정: "+(link!=null?"전송 중 ":"연결 시 적용 ")+n:"차 설정");acts.add(new Runnable(){public void run(){settings(SettingsScreen.CAR);}});}   // 차 화면 · 플로팅 · 소리 · 정비 기록 · 백업: in 설정 (점검 3단계)
        items.add("모든 값");acts.add(new Runnable(){public void run(){allValues();}});
        items.add("휠 다이노");acts.add(new Runnable(){public void run(){dyno();}});
        items.add((Dest.pending(this)!=null?"내비 목적지: 연결 시 전송":"내비 목적지")+Sheet.OPENS);acts.add(new Runnable(){public void run(){Dest.open(MainActivity.this);}});   // from upstream 7c68a868: to the stock navigation
        items.add("## 앱");acts.add(null);
        {final Update.Info u=newUpdate();if(u!=null){items.add("새 버전 "+u.name);acts.add(new Runnable(){public void run(){updateDialog();}});}}
        items.add("설정");acts.add(new Runnable(){public void run(){settings();}});
        dlg(pageName(p)).setItems(items.toArray(new String[0]),new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){Runnable r=acts.get(w);if(r!=null)r.run();}}).show();
    }
    /** 칸 배치's own rows, in its ⚙ and in 칸 편집's: 최고값 and 모드별 색상 (every 칸 배치 page of this phone), 최고값 지우기 (the car's
     *  too when the figures are the car's: 전체 조망 and 플로팅 there start over with it). */
    private void tileRows(List<String> items,List<Runnable> acts){
        for(final String[] k:new String[][]{{"최고값",TILE_PEAKS},{"모드별 색상",TILE_MODE}}){
            items.add(k[0]+": "+onOff(prefs.getBoolean(k[1],true)));acts.add(new Runnable(){public void run(){prefs.edit().putBoolean(k[1],!prefs.getBoolean(k[1],true)).apply();board.invalidate();}});}
        final boolean car=peaks.fromCar();
        if(car&&link==null){items.add("⊘ 최고값 지우기: 차 연결 필요");acts.add(null);}
        else{items.add("최고값 지우기");acts.add(new Runnable(){public void run(){if(peaks.clear())send("{\"cmd\":\"peakclr\"}");toast(car?"최고값 지움 · 차 포함":"최고값 지움");board.invalidate();}});}
    }
    static final String TILE_PEAKS="tile_peaks",TILE_MODE="tile_mode";
    /** 칸 편집's ⚙. */
    void tileMenu(){
        final List<String> items=new ArrayList<String>();final List<Runnable> acts=new ArrayList<Runnable>();tileRows(items,acts);
        dlg("칸 표시").setItems(items.toArray(new String[0]),new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){Runnable r=acts.get(w);if(r!=null)r.run();}}).setNegativeButton("닫기",null).show();
    }
    // ---- 차 설정 백업 (BackupStore; the car's RemoteEdits backup / restore) ----
    File backupDir(){return new File(getExternalFilesDir(null),"backups");}
    private boolean backupWanted;
    void backups(){settings(SettingsScreen.BACKUP);}
    /** 설정 → 정비 기록 · 백업: the car's records (each opens its own), what waits to go, the backups, 차에 복원 on its own (amber). */
    private boolean maintAll;
    private void backupRows(List<String> items,List<Runnable> acts){
        float odo=edits.odo();
        items.add("## "+com.veloster.vehicle.PhoneText.tr("정비 기록")+(Float.isNaN(odo)?"":String.format(Locale.US," · %,d km",(int)Telemetry.odoKm(odo))));acts.add(null);
        if(edits.car==null){items.add("ⓘ "+com.veloster.vehicle.PhoneText.tr(link!=null?"차 값 받는 중":"차 연결 없음 · 마지막 받은 값"));acts.add(null);}
        for(Edits.Edit e:edits.pending)if(!e.line.contains("\"key\":")){items.add("ⓘ "+com.veloster.vehicle.PhoneText.tr(link==null?"연결 시 적용":e.waiting?"전송됨":"전송 중")+": "+e.what+(e.waiting?" · "+com.veloster.vehicle.PhoneText.tr("정차 시 적용"):""));acts.add(null);}
        if(!edits.last.isEmpty()){items.add("마지막 적용 되돌리기: "+edits.lastName()+" · "+new java.text.SimpleDateFormat("MM-dd HH:mm",Locale.US).format(new java.util.Date(edits.lastAt)));acts.add(new Runnable(){public void run(){undo();}});}   // 마지막 묶음 보관 (B2)
        List<com.veloster.vehicle.MaintItems.Id> ms=com.veloster.vehicle.MaintItems.shown(remote.model.profile());
        for(int i=0;i<ms.size()&&(maintAll||i<3);i++){final com.veloster.vehicle.MaintItems.Id it=ms.get(i);   // the first three, 더 보기 for the rest (mock 3)
            items.add(com.veloster.vehicle.MaintItems.label(it)+" — "+recText(edits.carRec(it))+Sheet.OPENS);acts.add(new Runnable(){public void run(){maintDialog(it);}});}
        if(ms.size()>3){items.add(maintAll?"접기: ▴":"더 보기: ▾");acts.add(new Runnable(){public void run(){maintAll=!maintAll;screen.refresh();}});}
        fuelRows(items,acts);
        items.add("## "+com.veloster.vehicle.PhoneText.tr("차 설정 백업"));acts.add(null);
        items.add("ⓘ "+com.veloster.vehicle.PhoneText.tr("차 설정 · 주유·휠 다이노 포함 · 정비·주행 기록 제외"));acts.add(null);
        items.add(link!=null?"지금 백업 받기":"⊘ 지금 백업 받기: 차 연결 없음");acts.add(link==null?null:new Runnable(){public void run(){
            if(link==null){toast("차 연결 없음");return;}backupWanted=true;send("{\"cmd\":\"edit\",\"id\":0,\"backup\":true}");toast("차 설정 받는 중");}});
        final List<File> fs=BackupStore.list(backupDir());
        for(final File f:fs){items.add(BackupStore.when(f)+" — "+(f.length()/1024+1)+" KB"+Sheet.OPENS);acts.add(new Runnable(){public void run(){backupActions(f);}});}
        items.add("## "+com.veloster.vehicle.PhoneText.tr("차에 복원"));acts.add(null);   // hard to undo: apart, amber (mock 3)
        items.add(link==null?"⊘ 백업으로 복원: 차 연결 없음":fs.isEmpty()?"⊘ 백업으로 복원: 백업 없음":"! 백업으로 복원: 정차 시 · 앱 다시 시작");
        acts.add(link==null||fs.isEmpty()?null:new Runnable(){public void run(){String[] nm=new String[fs.size()];for(int i=0;i<nm.length;i++)nm[i]=BackupStore.when(fs.get(i));
            choose("백업으로 복원",nm,new Pick(){public void picked(int v){restore(fs.get(v));}});}});
    }
    /** 주유 기록 (the car's FuelCheck, in its maint line): newest first; the station is the phone's own note (blank allowed). */
    private void fuelRows(List<String> items,List<Runnable> acts){
        Object o=edits.car==null?null:edits.car.get("fuel");List<com.veloster.vehicle.FuelCheck.Refuel> l=com.veloster.vehicle.FuelCheck.parseLine(o instanceof String?(String)o:prefs.getString("car_fuel",""));
        if(o instanceof String&&!o.equals(prefs.getString("car_fuel","")))prefs.edit().putString("car_fuel",(String)o).apply();   // kept for when the car is away
        items.add("## "+com.veloster.vehicle.PhoneText.tr("주유 기록"));acts.add(null);
        if(l.isEmpty()){items.add("ⓘ "+com.veloster.vehicle.PhoneText.tr("주유 기록 없음 · 연료 15 %↑ 오르면 자동"));acts.add(null);return;}
        for(int i=l.size()-1;i>=0;i--){final com.veloster.vehicle.FuelCheck.Refuel r=l.get(i);final String key="fuel_station_"+r.wall,st=prefs.getString(key,"");
            StringBuilder b=new StringBuilder(new java.text.SimpleDateFormat("MM-dd",Locale.US).format(new java.util.Date(r.wall)));
            if(!Float.isNaN(r.odo))b.append(String.format(Locale.US," · %,d km",(int)Telemetry.odoKm(r.odo)));
            if(r.litres>0)b.append(String.format(Locale.US," · %.0f L",r.litres));
            b.append(" · ").append(com.veloster.vehicle.PhoneText.tr(r.verdict));if(!st.isEmpty())b.append(" · ").append(st);
            items.add(b.toString());acts.add(new Runnable(){public void run(){text("주유소 · 비우면 없음",st,false,new Text(){public void done(String s){prefs.edit().putString(key,s).apply();if(screen!=null)screen.refresh();}});}});}
    }
    /** The car's answer: kept (newest first); null: it did not check. */
    void backupIn(String json){
        if(!backupWanted)return;backupWanted=false;
        if(json==null){toast("백업 형식 오류");return;}
        try{BackupStore.save(backupDir(),json,System.currentTimeMillis());toast("차 설정 백업 저장됨");if(screen!=null)screen.refresh();}catch(IOException e){toast("저장 실패");}
    }
    /** A kept backup: 공유 or 삭제 (차에 복원 is its own row). */
    void backupActions(final File f){
        choose(BackupStore.when(f),new String[]{"공유","삭제"},new Pick(){public void picked(int v){
            if(v==1){if(!f.delete())toast("삭제 실패");backups();return;}
            String json;try{json=com.veloster.vehicle.SettingsBackup.read(f);}catch(IOException e){toast("읽기 실패");return;}
            try{File dir=new File(getExternalFilesDir(null),"export");dir.mkdirs();File out=new File(dir,f.getName());com.veloster.vehicle.SettingsBackup.write(out,json);
                Uri u=Uri.parse("content://"+ShareProvider.AUTH+"/export/"+out.getName());
                startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM,u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),com.veloster.vehicle.PhoneText.tr("공유")));}
            catch(IOException e){toast("공유 실패");}}});
    }
    /** The longest line this link's car takes (its hello). */
    private volatile int carLine=BackupStore.OLD_LINE;
    /** 차에 복원: asked once more (the car's app restarts). */
    void restore(final File f){
        String json;try{json=com.veloster.vehicle.SettingsBackup.read(f);}catch(IOException e){toast("읽기 실패");return;}
        if(link==null){toast("차 연결 없음");return;}
        final String j=json;String why=BackupStore.check(j);if(why!=null){toast(why);return;}
        if(!BackupStore.fits(j,carLine)){toast(carLine>BackupStore.OLD_LINE?"용량 초과":"용량 초과 · 차 앱 업데이트 필요");return;}
        dlg("차에 복원").setMessage(com.veloster.vehicle.PhoneText.tr("이 백업으로 차 설정 복원 · 정차 시 적용 · 앱 다시 시작")+"\n"+BackupStore.when(f))
            .setPositiveButton("복원",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){
                edits.restore(j,System.currentTimeMillis(),"설정 복원");saveEdits();if(link!=null)sendEdits();toast(link!=null?"전송됨 · 정차 시 적용":"연결 시 전송");if(screen!=null)screen.refresh();}})
            .setNegativeButton("취소",null).show();
    }
    // ---- 휠 다이노 (12-11): the car's results, the phone's own from its recordings (DynoScan), the car's settings through edits ----
    /** Walls of the results found here (not on the car). */
    private final java.util.Set<Long> dynoPhone=new java.util.HashSet<Long>();
    /** The car's kept list (its last line, kept) and the phone's finds, one list; a find the car also has is left out. */
    void dynoIn(){
        com.veloster.vehicle.VirtualDyno.Saved sv=com.veloster.vehicle.VirtualDyno.saved(),ph=new com.veloster.vehicle.VirtualDyno.Saved();
        String car=prefs.getString("car_dyno",null);ph.decode(prefs.getString("dyno_phone",""));
        synchronized(sv){if(car==null||!sv.decode(car)){sv.list.clear();sv.version++;}
            List<com.veloster.vehicle.VirtualDyno.Result> c=new ArrayList<com.veloster.vehicle.VirtualDyno.Result>(sv.list);dynoPhone.clear();
            for(com.veloster.vehicle.VirtualDyno.Result r:ph.list)if(!DynoScan.dup(r,c)){sv.add(r);dynoPhone.add(r.wall);}}
    }
    void dynoSet(String key,Object v,String what){edits.setting(key,v,System.currentTimeMillis(),what);saveEdits();if(link!=null)sendEdits();toast(link!=null?"전송됨":"연결 시 전송");}
    void dynoPin(){com.veloster.vehicle.VirtualDyno.Saved sv=com.veloster.vehicle.VirtualDyno.saved();long p;synchronized(sv){p=sv.pinned;}dynoSet("dyno_pin",String.valueOf(p),"다이노 기준");}
    static String dynoRow(com.veloster.vehicle.VirtualDyno.Result r){
        int m=com.veloster.vehicle.VirtualDyno.massKg,k=com.veloster.vehicle.VirtualDyno.kPct;float[] p=r.peakPs(m,k),q=r.peakNm(m,k);
        return new java.text.SimpleDateFormat("MM-dd HH:mm",Locale.US).format(new java.util.Date(r.wall))+" · "+("en".equals(com.veloster.i18n.UiText.language())?"G"+r.gear:r.gear+"단")+(m==0?" · — PS":String.format(Locale.US," · %.0f PS @%d · %.0f N·m",p[0],Math.round(p[1]/50)*50,q[0]));
    }
    void dyno(){
        final com.veloster.vehicle.VirtualDyno.Saved sv=com.veloster.vehicle.VirtualDyno.saved();final List<com.veloster.vehicle.VirtualDyno.Result> l;final long pin;
        synchronized(sv){l=new ArrayList<com.veloster.vehicle.VirtualDyno.Result>(sv.list);pin=sv.pinned;}
        final List<String> items=new ArrayList<String>();final List<Runnable> acts=new ArrayList<Runnable>();
        items.add("## 결과");acts.add(null);
        if(l.isEmpty()){items.add("ⓘ 결과 없음 · 3단 풀가속 · 평지");acts.add(null);}
        for(int i=l.size()-1;i>=0;i--){final com.veloster.vehicle.VirtualDyno.Result r=l.get(i);final boolean mine=dynoPhone.contains(r.wall);
            items.add(dynoRow(r)+(r.wall==pin?" · 기준":"")+(mine?" · 폰":""));
            acts.add(new Runnable(){public void run(){
                String[] o=mine?new String[]{r.wall==pin?"기준 해제":"기준으로","지우기"}:new String[]{r.wall==pin?"기준 해제":"기준으로"};
                choose(dynoRow(r),o,new Pick(){public void picked(int v){
                    if(v==0){synchronized(sv){sv.pinned=sv.pinned==r.wall?0:r.wall;sv.version++;}dynoPin();return;}
                    com.veloster.vehicle.VirtualDyno.Saved ph=new com.veloster.vehicle.VirtualDyno.Saved();ph.decode(prefs.getString("dyno_phone",""));
                    for(com.veloster.vehicle.VirtualDyno.Result x:new ArrayList<com.veloster.vehicle.VirtualDyno.Result>(ph.list))if(x.wall==r.wall)ph.remove(x);
                    prefs.edit().putString("dyno_phone",ph.encode()).apply();dynoIn();}});}});}
        items.add("## 설정");acts.add(null);
        items.add("차량 무게: "+com.veloster.vehicle.VirtualDyno.massText()+" kg"+Sheet.OPENS);acts.add(new Runnable(){public void run(){
            text("차량 무게 · kg · 사람·짐 포함",com.veloster.vehicle.VirtualDyno.massKg>0?String.valueOf(com.veloster.vehicle.VirtualDyno.massKg):"",true,new Text(){public void done(String s){int v=dynoInt(s);
                if(v<com.veloster.vehicle.VirtualDyno.MASS_MIN||v>com.veloster.vehicle.VirtualDyno.MASS_MAX){toast("범위 밖");return;}dynoSet("dyno_mass",Integer.valueOf(v),"차량 무게");}});}});
        items.add("다이노 보정: "+com.veloster.vehicle.VirtualDyno.kPct+" %"+Sheet.OPENS);acts.add(new Runnable(){public void run(){
            text("다이노 보정 · %",String.valueOf(com.veloster.vehicle.VirtualDyno.kPct),true,new Text(){public void done(String s){int v=dynoInt(s);
                if(v<com.veloster.vehicle.VirtualDyno.K_MIN||v>com.veloster.vehicle.VirtualDyno.K_MAX){toast("범위 밖");return;}dynoSet("dyno_k",Integer.valueOf(v),"다이노 보정");}});}});
        final float[] sh=com.veloster.vehicle.VirtualDyno.sheet;final float[] pk=com.veloster.vehicle.PowerCurve.peak(sh);
        items.add("기준 다이노: "+(pk[0]>0?String.format(Locale.US,"%.0f PS @%d",pk[0],Math.round(pk[1]/50)*50):"없음"));acts.add(new Runnable(){public void run(){
            text("기준 다이노 · rpm:PS, … · 비우면 없음",com.veloster.vehicle.VirtualDyno.sheetText(),false,new Text(){public void done(String s){
                if(!s.isEmpty()&&!com.veloster.vehicle.VirtualDyno.sheetOk(s)){toast("다이노 기준 형식 오류");return;}dynoSet("dyno_sheet",s,"기준 다이노");}});}});
        com.veloster.vehicle.VirtualDyno.Result last=l.isEmpty()?null:l.get(l.size()-1);
        final int mk=com.veloster.vehicle.VirtualDyno.matchK(last,sh,com.veloster.vehicle.VirtualDyno.massKg);
        if(mk>0){items.add("기준에 맞추기: 보정 "+mk+" %");acts.add(new Runnable(){public void run(){dynoSet("dyno_k",Integer.valueOf(mk),"다이노 보정");}});}
        items.add("## 주행 기록");acts.add(null);
        items.add("기록에서 찾기");acts.add(new Runnable(){public void run(){dynoScan();}});
        dlg("휠 다이노").setItems(items.toArray(new String[0]),new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){Runnable r=acts.get(w);if(r!=null)r.run();}}).show();
    }
    static int dynoInt(String s){try{return Math.round(Float.parseFloat(s.trim()));}catch(NumberFormatException e){return -1;}}
    /** Every recording through DynoScan (off the UI thread); the finds kept in the phone. */
    void dynoScan(){
        toast("기록 찾는 중");
        new Thread("dyno-scan"){public void run(){
            com.veloster.vehicle.VirtualDyno.Saved ph=new com.veloster.vehicle.VirtualDyno.Saved();ph.decode(prefs.getString("dyno_phone",""));int n=0;
            for(File f:Recorder.list(recDir))try{for(com.veloster.vehicle.VirtualDyno.Result r:DynoScan.scan(f)){int was=ph.list.size();ph.add(r);if(ph.list.size()>was)n++;}}catch(IOException e){/* unreadable: next */}
            final String enc=ph.encode();final int found=n;
            runOnUiThread(new Runnable(){public void run(){prefs.edit().putString("dyno_phone",enc).apply();dynoIn();toast(found>0?"새 결과: "+found:"새 결과 없음");}});}}.start();
    }
    // ---- 정비 기록 · 설정 편집 (Edits → the head unit's RemoteEdits) ----
    /** Kept for the next start; the test path's (가짜 차: its answers took edits made for the real car) only in memory (owner 12-12). */
    void saveEdits(){if(test)return;prefs.edit().putString("edits",edits.save()).apply();}
    /** The waiting edits go once the car's values came (Edits.due). */
    void sendEdits(){
        if(edits.car!=null)for(Edits.Edit e:edits.pending)if(!e.sent){String k=Edits.keyOf(e);if(k!=null)edits.before(e,cfg.car.get(k));}   // 되돌리기 (B2): the car's value as it goes
        for(String l:edits.due())send(l);saveEdits();}
    /** 되돌리기 (B2, owner 12-19): after the car applied a group of phone settings, a bar at the bottom for UNDO_MS:
     *  '차에 적용됨 · 테마 [되돌리기]'. The group stays kept (정비 기록 · 백업 → 마지막 적용 되돌리기) after the bar goes. */
    static final long UNDO_MS=5000;private android.view.View undoView;
    private final Runnable undoGone=new Runnable(){public void run(){if(undoView!=null){((android.view.ViewGroup)undoView.getParent()).removeView(undoView);undoView=null;}}};
    void undoBar(){
        if(edits.last.isEmpty())return;board.removeCallbacks(undoGone);undoGone.run();
        LinearLayout b=bar(new Runnable(){public void run(){undoGone.run();undo();}});
        ((TextView)b.getChildAt(0)).setText(com.veloster.vehicle.PhoneText.tr("차에 적용됨 · "+edits.lastName()));((TextView)b.getChildAt(1)).setText(com.veloster.vehicle.PhoneText.tr("되돌리기"));
        undoView=b;board.postDelayed(undoGone,UNDO_MS);
        Log.i(TAG,"UNDO offered: "+edits.lastName());}
    /** A bar over the bottom of whatever is shown: a line (child 0) and a button (child 1), their text the caller's. */
    private LinearLayout bar(final Runnable press){
        Sheet look=new Sheet(this,null);LinearLayout b=new LinearLayout(this);b.setGravity(android.view.Gravity.CENTER_VERTICAL);
        b.setBackgroundColor(Sheet.col(0xf0101a20));b.setPadding(look.px(14),look.px(8),look.px(8),look.px(8));
        TextView t=look.label("",15,Sheet.WHITE,false);t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        TextView u=look.label("",15,Sheet.DARK_INK,true);u.setGravity(android.view.Gravity.CENTER);u.setPadding(look.px(16),0,look.px(16),0);
        u.setBackgroundDrawable(look.new Box(Sheet.col(Sheet.BLUE),Sheet.col(Sheet.BLUE),false,false));
        u.setOnClickListener(new android.view.View.OnClickListener(){public void onClick(android.view.View v){press.run();}});
        b.addView(u,new LinearLayout.LayoutParams(-2,look.px(40)));
        android.widget.FrameLayout.LayoutParams lp=new android.widget.FrameLayout.LayoutParams(-1,-2,android.view.Gravity.BOTTOM);
        addContentView(b,lp);return b;}
    /** The last applied group back to the car's values before it (edits like any other: at 0 km/h). */
    void undo(){String n=edits.lastName();int k=edits.undo(System.currentTimeMillis());if(k==0)return;
        saveEdits();if(link!=null)sendEdits();toast((link!=null?"되돌리기 전송 · 정차 시 적용":"연결 시 전송")+" · "+n);editsChanged();Log.i(TAG,"UNDO sent "+k+": "+n);}
    private void editsChanged(){sound.state();floatSet.state();carSheet.state();if(screen!=null)screen.refresh();}   // the [차에 적용] bars: where the edits are, the time they finished
    /** The group's [차에 적용] bar (null: a phone-only group). */
    ApplyBar.Src barSrc(int g){return g==SettingsScreen.SOUND||g==SettingsScreen.ENGINE&&!engine.phone?sound:g==SettingsScreen.FLOAT?floatSet:g==SettingsScreen.CAR?carSheet:null;}
    static String recText(com.veloster.vehicle.MaintItems.Rec r){
        if(r==null||!r.any()&&r.dot<=0)return "기록 없음";
        StringBuilder b=new StringBuilder();if(r.km>=0)b.append(String.format(Locale.US,"%,d km",r.km));
        if(r.date>0)b.append(b.length()>0?" · ":"").append(r.date/10000).append('-').append(String.format(Locale.US,"%02d-%02d",r.date/100%100,r.date%100));
        if(r.dot>0)b.append(b.length()>0?" · ":"").append("DOT ").append(String.format(Locale.US,"%04d",r.dot));
        return b.toString();
    }
    /** One record: what was typed only (empty keeps the car's); checked here too as the car checks it. */
    void maintDialog(final com.veloster.vehicle.MaintItems.Id it){
        com.veloster.vehicle.MaintItems.Rec r=edits.carRec(it);
        android.widget.LinearLayout box=new android.widget.LinearLayout(this);box.setOrientation(android.widget.LinearLayout.VERTICAL);int pad=(int)(16*getResources().getDisplayMetrics().density);box.setPadding(pad,pad/2,pad,0);
        final android.widget.EditText km=field(box,"교환 · 점검 km",r!=null&&r.km>=0?String.valueOf(r.km):"",true),date=field(box,"날짜 2026-12-01",r!=null&&r.date>0?recText(dateOnly(r)):"",false);
        final android.widget.EditText dot=it==com.veloster.vehicle.MaintItems.Id.TIRE_REPLACE?field(box,"DOT 주·연 (1224)",r!=null&&r.dot>0?String.format(Locale.US,"%04d",r.dot):"",true):null;
        final android.widget.EditText ek=field(box,"주기 km · 비우면 기본값",r!=null&&r.everyKm>=0?String.valueOf(r.everyKm):"",true),em=field(box,"주기 개월 · 비우면 기본값",r!=null&&r.everyMo>=0?String.valueOf(r.everyMo):"",true);
        dlg(com.veloster.vehicle.MaintItems.label(it)).setView(box).setPositiveButton("저장",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){
            int k=num(km,-1),dt=date.getText().length()==0?0:com.veloster.vehicle.MaintItems.parseDate(date.getText().toString()),dd=dot==null?0:num(dot,0);
            if(date.getText().length()>0&&dt==0){toast("날짜 오류");return;}
            if(com.veloster.vehicle.MaintItems.kmAhead(k,edits.odo())){toast(String.format(Locale.US,com.veloster.vehicle.PhoneText.tr("계기판(%2$,d km)보다 큼: %1$,d km"),k,(int)Telemetry.odoKm(edits.odo())));return;}
            if(dd>0&&com.veloster.vehicle.MaintItems.dotAgeMonths(dd,com.veloster.vehicle.MaintItems.today())<0){toast("DOT 오류 · 주·연 4자리");return;}
            if(k<0&&dt==0&&dd==0&&ek.getText().length()==0&&em.getText().length()==0){toast("변경 사항 없음");return;}
            edits.maint(it,k,dt,num(ek,-1),num(em,-1),dd,System.currentTimeMillis());saveEdits();if(link!=null)sendEdits();if(screen!=null)screen.refresh();}})
            .setNegativeButton("취소",null).show();
    }
    private static com.veloster.vehicle.MaintItems.Rec dateOnly(com.veloster.vehicle.MaintItems.Rec r){com.veloster.vehicle.MaintItems.Rec d=new com.veloster.vehicle.MaintItems.Rec();d.date=r.date;return d;}
    android.widget.EditText field(android.widget.LinearLayout box,String hint,String v,boolean number){
        android.widget.EditText t=new android.widget.EditText(this);t.setHint(hint);t.setText(v);t.setSingleLine(true);
        if(number)t.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);box.addView(t);return t;}
    static int num(android.widget.EditText t,int d){try{return t.getText().length()==0?d:Integer.parseInt(t.getText().toString().trim());}catch(NumberFormatException e){return d;}}

    void speedMenu(){
        final float[] sp={0.5f,1,2,4,8};
        dlg("재생 속도").setItems(new String[]{"0.5×","1×","2×","4×","8×"},new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){replaySpeed=sp[w];}}).show();
    }

    /** The set shown now (가로 or 세로): its pages, adding, export / import of both sets. */
    void pagesMenu(){
        final List<Pages.Page> l=list();final List<String> items=new ArrayList<String>();final List<Runnable> acts=new ArrayList<Runnable>();
        items.add("## 사용 화면: "+l.size());acts.add(null);
        for(int i=0;i<l.size();i++){final int k=i;items.add((i==page()?"▶ ":"")+(i+1)+". "+pageName(l.get(i)));acts.add(new Runnable(){public void run(){pageActions(k);}});}
        items.add("## 추가");acts.add(null);
        items.add("계기판 화면");acts.add(new Runnable(){public void run(){pickScreen(new Pick(){public void picked(int s){Pages.Page p=new Pages.Page();p.type=Pages.DASH;p.screen=s;p.rows=Pages.rowsFor(s,portrait);add(p);}});}});
        items.add("주행 · 성능 · 상태");acts.add(new Runnable(){public void run(){choose("주행 · 성능 · 상태",com.veloster.vehicle.PhonePage.NAMES,new Pick(){public void picked(int s){add(Pages.phone(s));}});}});
        items.add("빈 칸 배치");acts.add(new Runnable(){public void run(){Pages.Page p=new Pages.Page();p.type=Pages.FREE;p.name="새 화면";add(p);board.editing=true;}});
        items.add("## 백업");acts.add(null);
        items.add("내보내기");acts.add(new Runnable(){public void run(){exportPages();}});
        items.add("가져오기 · 클립보드");acts.add(new Runnable(){public void run(){ClipboardManager cm=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
            CharSequence t=cm.hasPrimaryClip()&&cm.getPrimaryClip().getItemCount()>0?cm.getPrimaryClip().getItemAt(0).coerceToText(MainActivity.this):null;importPages(t==null?"":t.toString());}});
        items.add("가져오기 · 파일");acts.add(new Runnable(){public void run(){Intent i=new Intent("android.intent.action.OPEN_DOCUMENT").addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            try{startActivityForResult(i,1);}catch(RuntimeException e){toast("파일 선택 앱 없음");}}});
        items.add("초기화");acts.add(new Runnable(){public void run(){dlg("사용 화면 초기화").setMessage("가로 · 세로 모두").setPositiveButton("초기화",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int x){
            pages=Pages.defaults();pageAt[0]=pageAt[1]=0;go(0);savePages();}}).setNegativeButton("취소",null).show();}});
        dlg("사용 화면").setItems(items.toArray(new String[0]),new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){Runnable r=acts.get(w);if(r!=null)r.run();}}).show();
    }
    /** A page into the set at the end; one already there (the same screen, the same edits: Pages.find) is shown instead (owner 2026-12-10). */
    void add(Pages.Page p){int at=Pages.find(list(),p);if(at>=0){Pages.Page o=list().get(at);if(o.off){o.off=false;pages.twinOf(portrait,at).off=false;savePages();}go(at);toast("이미 있음");return;}
        pages.add(p,portrait);go(list().size()-1);savePages();}   // the other set gets it too, placed for its shape
    /** ☷'s 미사용, held (or tapped in 편집): 올리기 (owner 2026-12-11), a window that asks where: 맨 앞, after the page on show,
     *  맨 뒤 (was: added at the end at once). Out of 편집 the list closes on the page put up. */
    void raise(final Pages.Page o){
        if(o.type==Pages.DASH)o.rows=Pages.rowsFor(o.screen,portrait);
        final int n=list().size(),cur=page();final List<String> items=new ArrayList<String>();final List<Integer> at=new ArrayList<Integer>();
        items.add("## 올릴 자리");at.add(-1);
        items.add("맨 앞");at.add(0);
        if(peek==null&&cur<n-1&&cur>=0){items.add("지금 화면 다음: "+(cur+1)+". "+pageName(list().get(cur)));at.add(cur+1);}
        items.add("맨 뒤");at.add(n);
        dlg(pageName(o)).setItems(items.toArray(new String[0]),new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){
            int k=at.get(w);if(k<0)return;if(!board.listEdit)board.listOpen=false;
            add(o);if(list().size()>n&&k<n){movePage(n,k);savePages();board.pageChanged();}}}).show();
    }
    /** A page out of the set (☷ 편집: dropped on 미사용으로, or its menu): a screen goes back to 미사용; 칸 배치 (not in 미사용) asks
     *  first, it is gone. The last page and the last page on stay. The page on show in each set stays on show. */
    void unuse(final int i){
        final List<Pages.Page> l=list();final Pages.Page p=l.get(i);
        if(l.size()<=1){toast("사용 화면 1개 이상 필요");return;}if(!p.off&&Pages.onCount(l)<=1){toast("켠 사용 화면 1개 이상 필요");return;}
        Runnable out=new Runnable(){public void run(){Pages.Page[] cur=new Pages.Page[2];for(int s=0;s<2;s++){List<Pages.Page> x=pages.of(s==1);cur[s]=x.get(Math.max(0,Math.min(x.size()-1,pageAt[s])));}
            pages.remove(i);for(int s=0;s<2;s++){int k=pages.of(s==1).indexOf(cur[s]);pageAt[s]=k>=0?k:Math.min(i,pages.of(s==1).size()-1);}
            go(page());savePages();}};
        if(p.type!=Pages.FREE){out.run();return;}
        final Runnable o=out;dlg("칸 배치 삭제").setMessage(pageName(p)+"\n미사용에 안 남음 · 되돌릴 수 없음")
            .setPositiveButton("삭제",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){o.run();}}).setNegativeButton("취소",null).show();
    }
    void pageActions(final int i){
        final List<Pages.Page> l=list();final Pages.Page p=l.get(i);
        List<String> o=new ArrayList<String>();o.add("이 화면으로 이동");o.add("앞으로 이동 (←)");o.add("뒤로 이동 (→)");o.add("이름 바꾸기");
        if(p.type==Pages.DASH)o.add("화면 바꾸기");
        o.add(p.type==Pages.FREE?"삭제":"미사용으로");
        final String[] it=o.toArray(new String[0]);
        dlg(pageName(p)).setItems(it,new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){String a=it[w];
            if(a.equals("이 화면으로 이동")){board.listOpen=false;go(i);}
            else if(a.equals("앞으로 이동 (←)")){movePage(i,i-1);go(Math.max(0,i-1));savePages();}
            else if(a.equals("뒤로 이동 (→)")){movePage(i,i+1);go(Math.min(l.size()-1,i+1));savePages();}
            else if(a.equals("이름 바꾸기"))text("이름",p.name,false,new Text(){public void done(String s){p.name=s;pages.twinOf(portrait,i).name=s;savePages();}});
            else if(a.equals("화면 바꾸기"))pickScreen(new Pick(){public void picked(int s){int s0=p.screen;float[][] r0=p.rows;p.screen=s;p.rows=Pages.rowsFor(s,portrait);
                int at=Pages.find(l,p);if(at>=0){p.screen=s0;p.rows=r0;go(at);toast("이미 있음");return;}
                Pages.Page t=pages.twinOf(portrait,i);t.screen=s;t.rows=Pages.rowsFor(s,!portrait);board.pageChanged();savePages();}});   // a screen another page shows as it is: that page
            else if(a.equals("삭제")||a.equals("미사용으로"))unuse(i);
        }}).show();
    }
    interface Pick{void picked(int v);}
    interface Text{void done(String s);}
    void pickScreen(final Pick k){
        final List<Integer> s=Pages.dashScreens();String[] names=new String[s.size()];
        for(int i=0;i<names.length;i++){int v=s.get(i);names[i]=ClusterPicker.NAMES[v]+" — "+ClusterPicker.DESC[v];}   // no inner screen number (owner 12-14)
        dlg("계기판 화면").setItems(names,new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){k.picked(s.get(w));}}).show();
    }
    void text(String title,String now,boolean number,final Text k){
        final EditText e=new EditText(this);e.setText(now);e.setSingleLine();if(number)e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL|InputType.TYPE_NUMBER_FLAG_SIGNED);
        dlg(title).setView(e).setPositiveButton("확인",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){k.done(e.getText().toString().trim());}}).setNegativeButton("취소",null).show();
    }
    void exportPages(){
        String j=pages.toJson();
        try{File f=new File(getExternalFilesDir(null),"pages_export.json");java.io.Writer w=new java.io.OutputStreamWriter(new java.io.FileOutputStream(f),"UTF-8");try{w.write(j);}finally{w.close();}}catch(IOException e){/* the share still carries it */}
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT,"i30 보조화면 사용 화면").putExtra(Intent.EXTRA_TEXT,j),com.veloster.vehicle.PhoneText.tr("사용 화면 내보내기")));
    }
    void importPages(String text){
        try{Pages p=Pages.parse(text,portrait);p.fit();pages=p;pageAt[0]=pageAt[1]=0;go(0);savePages();toast("가져오기 완료: 사용 화면 "+p.of(portrait).size());}
        catch(RuntimeException e){toast("사용 화면 형식 오류");}
    }
    @Override protected void onActivityResult(int req,int res,Intent data){
        if(req==REQ_BT_ON){if(res==RESULT_OK)connectCar();else toast("블루투스 켜기 거부됨");connectChanged();return;}
        if(req==Dest.REQ_VOICE){Dest.heard(this,res,data);return;}   // 내비 목적지 음성 입력
        if(req==REQ_AUTO){autoOn();return;}   // back from a 차 켜지면 자동 실행 step (전체 화면 알림, companion, battery)
        if(req==1&&res==RESULT_OK&&data!=null&&data.getData()!=null){
            try{java.io.InputStream in=getContentResolver().openInputStream(data.getData());if(in==null)throw new IOException("no stream");   // the file app died
                java.io.ByteArrayOutputStream b=new java.io.ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
                try{while((n=in.read(buf))>0)b.write(buf,0,n);}finally{in.close();}
                importPages(b.toString("UTF-8"));}
            catch(IOException|RuntimeException e){toast("읽기 실패");}
        }
    }

    void records(){
        final List<File> l=Recorder.list(recDir);
        if(l.isEmpty()){toast("기록 없음");return;}   // was with the folder's full path in the toast
        String[] n=new String[l.size()];long all=0;for(int i=0;i<n.length;i++){n[i]=Recorder.describe(l.get(i))+(l.get(i).equals(recorder.current())&&recorder.on()?" · 기록 중":"");all+=l.get(i).length();}
        dlg("주행 기록: "+l.size()).setMessage("합계 "+Recorder.size(all)).setItems(n,new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){recordActions(l.get(w));}}).show();
    }
    void recordActions(final File f){
        dlg(Recorder.describe(f)).setItems(new String[]{"재생 1×","재생 2×","재생 4×","CSV 내보내기 (공유)","삭제"},new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){
            if(w<3)replay(f,w==0?1:w==1?2:4);
            else if(w==3)csv(f);
            else if(f.equals(recorder.current())&&recorder.on())toast("기록 중 · 종료 후 삭제");   // deleted while written: the writes go on into nothing, the space held till the link ends
            else dlg("삭제").setMessage(f.getName()).setPositiveButton("삭제",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d2,int x){if(!f.delete())toast("삭제 실패");}}).setNegativeButton("취소",null).show();
        }}).show();
    }
    void csv(final File f){
        new Thread("csv"){public void run(){
            try{File dir=new File(getExternalFilesDir(null),"export");dir.mkdirs();File out=new File(dir,f.getName().replace(".jsonl",".csv"));
                File[] old=dir.listFiles();if(old!=null)for(File x:old)if(x.getName().endsWith(".csv")&&!x.equals(out))x.delete();   // the last CSV only: each one stayed (a 20 MB drive, a CSV as big) and nothing cleared them
                java.io.Writer w=new java.io.OutputStreamWriter(new java.io.FileOutputStream(out),"UTF-8");int rows;
                try{w.write('﻿');rows=Recorder.toCsv(f,w);}finally{w.close();}   // BOM: spreadsheets read the Korean headers as UTF-8
                final Uri u=Uri.parse("content://"+ShareProvider.AUTH+"/export/"+out.getName());final int r=rows;
                runOnUiThread(new Runnable(){public void run(){
                    Intent i=new Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM,u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(i,String.format(Locale.US,com.veloster.vehicle.PhoneText.tr("CSV %d줄 공유"),r)));}});}
            catch(IOException e){toast("CSV 만들기 실패: "+e.getMessage());}
        }}.start();
    }
    void allValues(){
        Map<String,Double> v=values;StringBuilder b=new StringBuilder();
        for(int i=0;i<Telemetry.LABELS.length;i++){Double d=v.get(Telemetry.LABELS[i]);if(d!=null)b.append(Telemetry.LABELS[i]).append(" = ").append(Board.text(i,d)).append(' ').append(Telemetry.UNITS[i]).append('\n');}
        List<String> u=new ArrayList<String>(remote.unknown);
        b.append("\n기타 값 (앱 미지원): ").append(u.size()).append("\n");
        for(String k:u){Double d=v.get(k);b.append(k).append(" = ").append(d==null?"—":Board.fmt(d)).append('\n');}
        b.append("\n프로토콜: ").append(frame.proto).append(" · 키: ").append(frame.labels()==null?0:frame.labels().length);
        TextView t=new TextView(this);t.setText(b);t.setPadding(40,20,40,20);t.setTextIsSelectable(true);
        android.widget.ScrollView s=new android.widget.ScrollView(this);s.addView(t);
        dlg("모든 값").setView(s).setPositiveButton("닫기",null).show();
    }

    /** 설정 (SettingsScreen): the whole screen, the dashboard settings' groups. null until first opened. */
    SettingsScreen screen;
    /** 설정 → 업데이트, the car's rows: 차 업데이트 over Bluetooth, 속도 측정 (CarUpdate). */
    CarUpdateUi carUp;
    ArtFill art;
    /** 새 버전's row: what the last 지금 확인 said (null: not pressed yet). */
    private String updState;
    void settings(){settings(-1);}
    /** Opens 설정 (g: that group; -1: the group list), or, when that group is already open, redraws its changed rows. */
    void settings(int g){
        if(screen==null){screen=new SettingsScreen(this,new SettingsScreen.Rows(){public void rows(int g,List<String> it,List<Runnable> ac){settingsRows(g,it,ac);}});
            screen.setVisibility(View.GONE);addContentView(screen,new android.view.ViewGroup.LayoutParams(-1,-1));}
        if(screen.open()&&(g<0||g==screen.group)){screen.refresh();return;}
        screen.show(g);
    }
    /** A setting changed: the screen's state again, and the rows whose text changed (no reload: the group and scroll stay). */
    void settingsChanged(){board.nightSet=false;applyScreen();if(screen!=null)screen.refresh();}
    @Override public void onBackPressed(){if(screen!=null&&screen.back())return;if(board!=null&&board.listOpen&&board.listEdit){board.listEdit=false;board.invalidate();return;}super.onBackPressed();}
    /** One group's rows. A row that does nothing in the current state is left out (이 폰 테마 while the car's colours are
     *  followed, 밤 밝기 with 밤에 어둡게 off). */
    private void settingsRows(int g,List<String> it,List<Runnable> ac){
        switch(g){
            case 0:{boolean got=!cfg.car.isEmpty(),look=prefs.getBoolean("follow_look",true);String o=prefs.getString("orient","auto");
                follow(it,ac,"색 · 테마","follow_look",look);   // 차와 동일 | 이 폰 (owner 12-14: the row that flipped read as one that opens)
                if(!look)put(it,ac,"이 폰 테마: "+themeName(prefs.getString("theme","n"))+Sheet.OPENS,new Runnable(){public void run(){phoneTheme();}});
                follow(it,ac,"단위","follow_units",prefs.getBoolean("follow_units",true));
                chips(it,ac,"화면 방향",new String[]{"자동","가로","세로"},"orient",new String[]{"auto","land","port"});
                put(it,ac,"화면 켜 두기: "+onOff(prefs.getBoolean("keep_on",true)),toggle("keep_on",true));
                put(it,ac,"상단바 숨기기: "+onOff(prefs.getBoolean("bar_hide",false)),toggle("bar_hide",false));   // owner 12-15: the top edge shows it for 3 s
                put(it,ac,"폰 화면 전환 효과: "+onOff(prefs.getBoolean("phone_screen_fx",false)),toggle("phone_screen_fx",false));   // owner 12-18: the car's entrance and opening sweep on this phone
                put(it,ac,"ⓘ "+com.veloster.vehicle.PhoneText.tr("페이지 넘길 때 · 앱 열 때 연출"),null);
                if(com.veloster.vehicle.CarModel.current().model3d()){int q=aa(),u=com.veloster.car3d.PhoneCar.samplesInUse();   // 내 차 3D (owner 2026-12-10): the phone has the power the head unit lacks
                    String[] nm=new String[AA.length];int at=0;for(int k=0;k<nm.length;k++){nm[k]=aaName(AA[k]);if(AA[k]==q)at=k;}
                    put(it,ac,new SettingsScreen.Chips("안티 엘리어싱",nm,at,false,new Pick(){public void picked(int v){prefs.edit().putInt("aa",AA[v]).apply();board.carReset();settingsChanged();}}));
                    put(it,ac,"ⓘ "+com.veloster.vehicle.PhoneText.tr("계단 현상 줄임 · 배터리 더 씀")+(u>=0&&u!=q?" · "+com.veloster.vehicle.PhoneText.tr("이 폰")+": "+aaName(u):""),null);   // under its name, as in the other groups (owner 12-12)
                    put(it,ac,new SettingsScreen.Chips("3D 품질",new String[]{"기본","높음"},carHigh()?1:0,false,new Pick(){public void picked(int v){prefs.edit().putBoolean("car3d_high",v==1).apply();board.carReset();settingsChanged();}}));}
                if(com.veloster.vehicle.CarModel.current().pack3d()){if(PackOut.MODEL.carHas<0)PackOut.MODEL.ask(this);   // 벨로스터: its 3D model is a download
                    put(it,ac,"벨로스터 3D 모델 — "+PackOut.MODEL.state(this)+Sheet.OPENS,new Runnable(){public void run(){PackOut.MODEL.tap(MainActivity.this);}});}
                {String n=prefs.getString("night","auto");   // 밤: with 화면 (점검 5단계, P9)
                put(it,ac,"## 낮·밤",null);
                chips(it,ac,"",new String[]{"자동","항상 낮","항상 밤"},"night",new String[]{"auto","day","night"});   // the heading names it (owner 12-14: 밤 over 낮·밤 전환)
                put(it,ac,"밤에 어둡게: "+onOff(prefs.getBoolean("dim",false)),toggle("dim",false));
                if(prefs.getBoolean("dim",false))put(it,ac,"밤 밝기: "+prefs.getInt("night_level",30)+" %"+Sheet.OPENS,new Runnable(){public void run(){level();}});}
                break;}
            case SettingsScreen.APP:{int n=com.veloster.diagnostics.Report.crashes(ReportUi.dir(this),ReportUi.version(this)).length,no=com.veloster.diagnostics.Report.refused(ReportUi.dir(this)),w=com.veloster.diagnostics.Report.waiting(ReportUi.dir(this))-no,an=com.veloster.diagnostics.Report.fresh(ReportUi.dir(this)),cn=ReportUi.carCount(this);   // 문제 신고 · 앱 정보 (점검 5단계)
                put(it,ac,"문제 신고"+(an>0?": 답변 도착":n>0?": 오류 기록 "+n:""),new Runnable(){public void run(){report();}});
                if(cn>0)put(it,ac,"차 오류 기록 · "+cn,new Runnable(){public void run(){report();}});   // 오류 자동 첨부: the car's records, picked in 문제 신고
                if(w>0)put(it,ac,"ⓘ 전송 대기 "+w+" · 인터넷 연결 시 전송",null);
                if(no>0)put(it,ac,"ⓘ 전송 거부됨 "+no+" · 앱 시작 시 재시도",null);
                put(it,ac,"앱 정보 · 라이선스",new Runnable(){public void run(){aboutDialog();}});
                break;}
            case 2:{int sr=prefs.getInt("shift_rpm",0);
                put(it,ac,"변속 램프: "+(sr<0?"끔":sr==0?"차와 동일":sr+" rpm")+Sheet.OPENS,new Runnable(){public void run(){
                    choose("변속 램프",new String[]{"끔","차와 동일","4500","5000","5500","6000","6500","직접 입력"},new Pick(){public void picked(int v){
                        if(v==7){text("변속 램프 rpm",String.valueOf(Math.max(0,prefs.getInt("shift_rpm",0))),true,new Text(){public void done(String s){try{prefs.edit().putInt("shift_rpm",Integer.parseInt(s)).apply();}catch(NumberFormatException x){toast("숫자만 입력");}settingsChanged();}});return;}
                        prefs.edit().putInt("shift_rpm",v==0?-1:v==1?0:4000+500*(v-1)).apply();settingsChanged();}});}});
                put(it,ac,"경고음: "+onOff(prefs.getBoolean("sound",true)),toggle("sound",true));break;}
            case 3:
                connectRows(it,ac);
                autoRows(it,ac);
                put(it,ac,"연결 시 기록: "+onOff(prefs.getBoolean("auto_rec",true)),toggle("auto_rec",true));
                {final int[] mb={100,200,500,1000,2000},dd={7,30,90,365,0};int m=indexOf(mb,prefs.getInt("rec_mb",500)),d=indexOf(dd,prefs.getInt("rec_days",30));
                put(it,ac,new SettingsScreen.Chips("기록 용량",new String[]{"100 MB","200 MB","500 MB","1 GB","2 GB"},m,false,new Pick(){public void picked(int v){prefs.edit().putInt("rec_mb",mb[v]).apply();settingsChanged();}}));
                put(it,ac,new SettingsScreen.Chips("기록 보관 기간",new String[]{"7일","30일","90일","1년","무기한"},d,false,new Pick(){public void picked(int v){prefs.edit().putInt("rec_days",dd[v]).apply();settingsChanged();}}));}
                break;
            case SettingsScreen.SOUND:sound.rows(it,ac);break;
            case SettingsScreen.ENGINE:engine.rows(it,ac);break;
            case SettingsScreen.BACKUP:backupRows(it,ac);break;
            case SettingsScreen.CAR:carSheet.rows(it,ac);break;
            case SettingsScreen.UPDATE:{final Update.Info u=newUpdate();
                // the checks and the speed test first, never folded (owner 12-10; they were under 더 보기 below the cards)
                long t=prefs.getLong("car_rel_at",0);   // the car's release (12-17: the phone app's time here hid a 6 h old car check)
                put(it,ac,"새 버전 확인: "+(carUp.checking()||checking?"확인 중":t>0?"마지막 확인 "+new java.text.SimpleDateFormat("MM-dd HH:mm",Locale.US).format(new java.util.Date(t)):"지금 확인"),new Runnable(){public void run(){
                    if(!online()){updState=offlineSince(prefs.getLong("upd_ok_at",0));carUp.check(true);screen.refresh();return;}   // no internet (the car's phone often has none): no try, the cards say so
                    updState="확인 중";carUp.check(true);checkUpdate(true,false);screen.refresh();}});
                put(it,ac,"새 버전 자동 확인: "+onOff(prefs.getBoolean("upd_auto",true)),toggle("upd_auto",true));
                carUp.probeRows(it,ac);
                carUp.rows(it,ac);   // then the car's card (owner 12-10 B안)
                UpdateCard p=new UpdateCard(this);p.small=true;p.name="i30 보조화면";   // this phone app's: now → new, its button, its channel
                final int pct=updPct;final File ready=updReady(u);
                p.sub=u!=null?myName()+" → "+u.name+(pct>=0?" · 받는 중 "+pct+" %":updState!=null&&!updState.equals("최신 버전")&&!updState.equals("확인 중")?" · "+updState:""):myName()+" · "+(updState!=null&&!updState.equals("최신 버전")?updState:"최신");
                if(u!=null&&pct>=0){p.btn="취소";p.btnKind=UpdateCard.QUIET;p.btnTap=new Runnable(){public void run(){updCancel.set(true);}};}
                else if(u!=null){p.btn=ready!=null?"설치":"업데이트";p.btnTap=new Runnable(){public void run(){phoneUpdate();}};}
                p.seg=phoneTest()?1:0;p.segTap=new Runnable[]{phoneChTap(false),phoneChTap(true)};
                p.more=new Runnable(){public void run(){List<Changes.Entry> r=Changes.recent(news(Changes.PHONE));if(r.isEmpty())toast("업데이트 내역 없음");else newsDialog("업데이트 내역 · "+myName(),r);}};
                p.put(it,ac);break;}
        }
    }
    private static void put(List<String> it,List<Runnable> ac,String s,Runnable r){it.add(s);ac.add(r);}
    private static void put(List<String> it,List<Runnable> ac,SettingsScreen.Chips c){it.add(c.key());ac.add(c);}
    /** A string preference picked from a few as chips. */
    private void chips(List<String> it,List<Runnable> ac,String name,String[] names,final String key,final String[] vals){
        String c=prefs.getString(key,vals[0]);int at=0;for(int i=0;i<vals.length;i++)if(vals[i].equals(c))at=i;
        put(it,ac,new SettingsScreen.Chips(name,names,at,false,new Pick(){public void picked(int v){prefs.edit().putString(key,vals[v]).apply();settingsChanged();}}));}
    /** 색 · 테마 / 단위: 차와 동일 | 이 폰 as chips. */
    private void follow(List<String> it,List<Runnable> ac,String name,final String key,boolean same){
        put(it,ac,new SettingsScreen.Chips(name,new String[]{"차와 동일","이 폰"},same?0:1,false,new Pick(){public void picked(int v){
            prefs.edit().putBoolean(key,v==0).apply();applyCfg();settingsChanged();if(key.equals("follow_look"))screen.restyle();}}));}
    private static int indexOf(int[] a,int v){for(int i=0;i<a.length;i++)if(a[i]==v)return i;return -1;}
    /** 안티 엘리어싱's steps (MSAA samples) and the saved one; the default 4x, what the phone had before the setting (owner 2026-12-10). */
    static final int[] AA={0,2,4};
    int aa(){int v=prefs.getInt("aa",4);return v==0||v==2?v:4;}
    /** 내 차 3D 품질 (2026-12-11): 높음 (the default) = full render size, sharper reflection, 60 frames a second while it moves; 기본 = as the head unit draws it. */
    boolean carHigh(){return prefs.getBoolean("car3d_high",true);}
    /** 높음 on its default (never picked): a phone that draws it too slowly goes to 기본 by itself, saved (owner 2026-12-11). */
    Runnable carSlow(){if(prefs.contains("car3d_high"))return null;
        return new Runnable(){public void run(){if(prefs.contains("car3d_high"))return;android.util.Log.i("Car3D","high too slow: quality to default");prefs.edit().putBoolean("car3d_high",false).apply();board.carReset();}};}
    static String aaName(int s){return s<=0?"끔":s+"×";}
    private Runnable toggle(final String k,final boolean def){return new Runnable(){public void run(){prefs.edit().putBoolean(k,!prefs.getBoolean(k,def)).apply();
        if(k.startsWith("follow_"))applyCfg();settingsChanged();if(k.equals("follow_look"))screen.restyle();}};}
    // ---- 차에 연결 (12-09 owner: the phone finds the car): Bluetooth on (asked) → this phone searches (startDiscovery,
    //      ACTION_FOUND) → the car (CarPick: "i30" …, bonded ones too) on top → tap: createBond here → the car's confirm
    //      window → 페어링됨 → 차 설정 → 폰 연결 (the car's CarBtOut connects to BtTransport, unchanged). State from
    //      Bluetooth broadcasts (no polling); a 1 s tick only for Hz while this group is open ----
    static final int REQ_BT_ON=2,REQ_PERM=4,REQ_START=8,REQ_AUTO=16,REQ_MIC=32;
    // ---- 차 켜지면 자동 실행 (owner 12-10, StartReceiver): off by default; turning it on walks the steps in order, each
    //      asked once per turn-on (autoAsked): the car paired here → 근처 기기 (12+) → 알림 (13+) → 전체 화면 알림 (14+) →
    //      optional: the car as a companion device (10+) → 배터리 제한 없음 (6+, a Xiaomi line). A step said no to leaves the
    //      rest working; what is still missing shows under the row ----
    private final java.util.Set<String> autoAsked=new java.util.HashSet<String>();
    private void autoRows(List<String> it,List<Runnable> ac){
        boolean on=prefs.getBoolean("autostart",false);
        put(it,ac,"차 켜지면 자동 실행: "+onOff(on),new Runnable(){public void run(){
            if(prefs.getBoolean("autostart",false)){prefs.edit().putBoolean("autostart",false).apply();settingsChanged();return;}
            autoAsked.clear();autoOn();}});
        if(!on)return;
        String m=autoMissing();
        if(m!=null)put(it,ac,"ⓘ 부족: "+m,new Runnable(){public void run(){autoAsked.clear();autoOn();}});
        if(android.os.Build.VERSION.SDK_INT<26)put(it,ac,"ⓘ 충전 시에도 실행",null);   // StartReceiver: Android 7 and older get POWER_CONNECTED
    }
    boolean granted(String p){return android.os.Build.VERSION.SDK_INT<23||checkSelfPermission(p)==android.content.pm.PackageManager.PERMISSION_GRANTED;}
    /** What 차 켜지면 자동 실행 still lacks on this Android, " · " joined; null: nothing. */
    private String autoMissing(){
        StringBuilder b=new StringBuilder();int v=android.os.Build.VERSION.SDK_INT;
        if(v>=31&&!granted("android.permission.BLUETOOTH_CONNECT"))b.append(" · 근처 기기");
        if(v>=33&&!granted("android.permission.POST_NOTIFICATIONS"))b.append(" · 알림 권한");
        if(v>=34&&!StartReceiver.fsi(this))b.append(" · 전체 화면 알림");
        return b.length()==0?null:b.substring(3);
    }
    /** The companion device steps exist (Android 10+, the system part present). */
    private android.companion.CompanionDeviceManager cdm(){
        if(android.os.Build.VERSION.SDK_INT<29||!getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_COMPANION_DEVICE_SETUP))return null;
        try{return (android.companion.CompanionDeviceManager)getSystemService(Context.COMPANION_DEVICE_SERVICE);}catch(RuntimeException e){return null;}
    }
    private boolean cdmHas(android.companion.CompanionDeviceManager cm){String car=car();
        try{for(String a:cm.getAssociations())if(a.equalsIgnoreCase(car))return true;}catch(RuntimeException e){/* none */}return false;}
    private static boolean xiaomi(){String m=android.os.Build.MANUFACTURER;return m!=null&&m.toLowerCase(Locale.US).matches(".*(xiaomi|redmi|poco).*");}
    /** The next step of turning 차 켜지면 자동 실행 on; each answer comes back here. */
    void autoOn(){
        if(car()==null){dlg("차 등록 먼저").setMessage("차에 연결로 i30 페어링 후 켜기").setPositiveButton("확인",null).show();return;}
        int v=android.os.Build.VERSION.SDK_INT;
        if(v>=31&&!granted("android.permission.BLUETOOTH_CONNECT")){
            if(autoAsked.add("bt")){requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT"},REQ_AUTO);return;}
            toast("근처 기기 권한 필요");settingsChanged();return;}
        if(!prefs.getBoolean("autostart",false)){prefs.edit().putBoolean("autostart",true).apply();settingsChanged();}
        if(v>=33&&!granted("android.permission.POST_NOTIFICATIONS")&&autoAsked.add("note")){requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},REQ_AUTO);return;}
        if(v>=34&&!StartReceiver.fsi(this)&&autoAsked.add("fsi")){
            autoAsk("전체 화면 알림","잠금 화면에서 바로 열기","설정 열기",new Runnable(){public void run(){
                try{startActivityForResult(new Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,android.net.Uri.parse("package:"+getPackageName())),REQ_AUTO);}
                catch(RuntimeException e){autoOn();}}});return;}
        final android.companion.CompanionDeviceManager cm=cdm();
        if(cm!=null&&!cdmHas(cm)&&autoAsked.add("cdm")){
            autoAsk("선택: 동반 기기 등록","화면이 켜져 있어도 바로 열기","등록",new Runnable(){public void run(){associate(cm);}});return;}
        if(v>=23&&!((android.os.PowerManager)getSystemService(Context.POWER_SERVICE)).isIgnoringBatteryOptimizations(getPackageName())&&autoAsked.add("batt")){
            autoAsk("선택: 배터리 제한 없음",xiaomi()?"절전 중에도 자동 실행\n샤오미: 보안 앱 → 자동 시작 허용":"절전 중에도 자동 실행","허용",new Runnable(){public void run(){
                try{startActivityForResult(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,android.net.Uri.parse("package:"+getPackageName())),REQ_AUTO);}
                catch(RuntimeException e){autoOn();}}});return;}
        if(xiaomi()&&autoAsked.add("mi")){autoAsk("샤오미","보안 앱 → 자동 시작 허용","확인",new Runnable(){public void run(){autoOn();}});return;}
        String m=autoMissing();toast(m==null?"자동 실행 켬":"자동 실행 켬 · 부족: "+m);settingsChanged();
    }
    /** One step's window: [go] does it (its answer comes back to autoOn), 건너뛰기 goes on to the next. */
    private void autoAsk(String title,String msg,String go,final Runnable r){
        dlg(title).setMessage(msg).setNegativeButton("건너뛰기",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){autoOn();}})
            .setPositiveButton(go,new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){r.run();}}).show();}
    /** The car (car_bt, bonded already: the system lists it at once) as this app's companion device: Android 10+ lets a
     *  companion app open its display from the background, so the screen-on case opens too, not only a heads-up. */
    private void associate(android.companion.CompanionDeviceManager cm){
        try{android.companion.AssociationRequest r=new android.companion.AssociationRequest.Builder().setSingleDevice(true)
                .addDeviceFilter(new android.companion.BluetoothDeviceFilter.Builder().setAddress(car()).build()).build();
            cm.associate(r,new android.companion.CompanionDeviceManager.Callback(){
                @Override public void onDeviceFound(android.content.IntentSender s){   // 13+: onAssociationPending calls this
                    try{startIntentSenderForResult(s,REQ_AUTO,null,0,0,0);}catch(android.content.IntentSender.SendIntentException e){autoOn();}}
                @Override public void onFailure(CharSequence e){Log.w(TAG,"companion: "+e);toast("등록 안 됨 · 알림으로 열기");autoOn();}},null);}
        catch(RuntimeException e){Log.w(TAG,"companion: "+e);toast("등록 안 됨 · 알림으로 열기");autoOn();}
    }
    /** --es btstate off|find|found|pairing|fail|nofind|paired|on|none: that state shown (captures; the emulator has no Bluetooth). */
    private String fakeBt;
    private volatile boolean aclCar;private int hz,hzLines;private boolean ticking;
    private boolean scanning,choosing;private String bonding,pairNote;
    private final java.util.LinkedHashMap<String,String> found=new java.util.LinkedHashMap<String,String>();   // address → name, this search
    /** The car's address (prefs car_bt): picked and bonded here, or the last car that connected. */
    private String car(){return prefs.getString("car_bt",null);}
    final android.content.BroadcastReceiver btWatch=new android.content.BroadcastReceiver(){public void onReceive(Context c,Intent i){
        String a=i.getAction();android.bluetooth.BluetoothDevice d=i.getParcelableExtra(android.bluetooth.BluetoothDevice.EXTRA_DEVICE);
        String addr=d==null?null:d.getAddress(),car=car();
        if(android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED.equals(a)){aclCar=false;scanning=false;bonding=null;if(i.getIntExtra(android.bluetooth.BluetoothAdapter.EXTRA_STATE,0)==android.bluetooth.BluetoothAdapter.STATE_ON&&transport instanceof BtTransport)((BtTransport)transport).on();}
        if(android.bluetooth.BluetoothDevice.ACTION_FOUND.equals(a)&&addr!=null&&scanning){String n=i.getStringExtra(android.bluetooth.BluetoothDevice.EXTRA_NAME);
            if(n==null)try{n=d.getName();}catch(RuntimeException e){/* no permission */}
            if(n!=null||!found.containsKey(addr))found.put(addr,n==null?addr:n);}
        if(android.bluetooth.BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(a)&&scanning){scanning=false;if(CarPick.cars(found.values())==0)pairNote="차를 찾지 못함";}
        if(android.bluetooth.BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(a)&&addr!=null){int st=i.getIntExtra(android.bluetooth.BluetoothDevice.EXTRA_BOND_STATE,0);
            if(addr.equals(bonding)&&st==android.bluetooth.BluetoothDevice.BOND_BONDED){prefs.edit().putString("car_bt",addr).apply();bonding=null;choosing=false;pairNote=null;}
            else if(addr.equals(bonding)&&st==android.bluetooth.BluetoothDevice.BOND_NONE){bonding=null;pairNote="페어링 실패";}
            else if(st==android.bluetooth.BluetoothDevice.BOND_NONE&&addr.equals(car)){prefs.edit().remove("car_bt").apply();aclCar=false;}}
        if(addr!=null&&addr.equals(car)){if(android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED.equals(a))aclCar=true;else if(android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(a))aclCar=false;}
        connectChanged();}};
    void btWatch(){android.content.IntentFilter f=new android.content.IntentFilter();
        for(String a:new String[]{android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED,android.bluetooth.BluetoothDevice.ACTION_BOND_STATE_CHANGED,
            android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED,android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED,
            android.bluetooth.BluetoothDevice.ACTION_FOUND,android.bluetooth.BluetoothAdapter.ACTION_DISCOVERY_FINISHED})f.addAction(a);
        listen(btWatch,f);}
    private boolean connectOpen(){return screen!=null&&screen.open()&&screen.group==3;}
    void connectChanged(){if(connectOpen())screen.refresh();}
    /** The car came or went: the open settings group again (its send buttons dimmed without a car: 차 연결 없음, owner 12-10). */
    void linkChanged(){if(screen!=null)screen.refresh();}
    private final Runnable connTick=new Runnable(){public void run(){int l=lines;hz=Math.max(0,l-hzLines);hzLines=l;
        if(!connectOpen()){ticking=false;return;}screen.refresh();board.postDelayed(this,1000);}};
    private boolean carBonded(android.bluetooth.BluetoothAdapter ad){String car=car();return car!=null&&ad.getRemoteDevice(car).getBondState()==android.bluetooth.BluetoothDevice.BOND_BONDED;}
    /** This phone has been paired with a car: the kept one, or a bonded one named as a car. */
    private boolean bondedHere(android.bluetooth.BluetoothAdapter ad){
        if(fakeBt!=null||ad==null)return false;
        try{if(carBonded(ad))return true;for(android.bluetooth.BluetoothDevice d:ad.getBondedDevices())if(CarPick.isCar(d.getName()))return true;}
        catch(RuntimeException e){/* no permission */}
        return false;
    }
    /** One line: 블루투스 꺼짐 / 차 찾는 중 / 페어링 중 / 페어링 실패 / 차를 찾지 못함 / 페어링됨 / 연결 중 / 연결됨 (Hz) / 페어링 안 됨. */
    String connectState(){
        if(fakeBt!=null)return CarPick.fakeState(fakeBt);
        android.bluetooth.BluetoothAdapter ad=android.bluetooth.BluetoothAdapter.getDefaultAdapter();
        if(ad==null)return "블루투스 없음";
        try{if(!ad.isEnabled())return "블루투스 꺼짐";
            if(link!=null)return heard()?"연결됨 · "+hz+" Hz":"연결 중";
            if(bonding!=null)return "페어링 중";
            if(!choosing&&carBonded(ad))return aclCar?"연결 중":"페어링됨";
            if(scanning)return "차 찾는 중";
            return pairNote!=null?pairNote:"페어링 안 됨";}
        catch(RuntimeException e){return "블루투스 권한 없음";}   // SecurityException: a phone that withholds Bluetooth
    }
    /** 링크 상태 숫자 (P4): 왕복 ms · 초당 줄 · 끊김 횟수 · 마지막 끊김, one row under 차에 연결. */
    String linkStats(boolean on){long r=rtt;
        return "왕복 "+(on&&r>=0?r+" ms":"—")+" · 줄 "+(on?hz+"/s":"—")+" · 끊김 횟수 "+drops+(dropAt>0?" · 마지막 "+new java.text.SimpleDateFormat("HH:mm",Locale.US).format(new java.util.Date(dropAt)):"");}
    /** The drive file's line for the link (P4): {"link":1,"rtt":ms,"lps":lines a second,"drops":n}; a replay skips it (Frame: no "v"). */
    String linkLine(int lineCount,int sec){return "{\"link\":1,\"rtt\":"+rtt+",\"lps\":"+lineCount/Math.max(1,sec)+",\"drops\":"+drops+"}";}
    /** '—' 이유 (owner 12-19: here, not in the link chip): the car's values now, then the last drops (WhyLog) newest first. */
    private void whyRows(List<String> it,List<Runnable> ac,boolean on){
        com.veloster.vehicle.WhyLog g=com.veloster.vehicle.WhyLog.SHARED;int w=g.now();
        if(on)put(it,ac,"차 값: "+(w==0?"정상":com.veloster.vehicle.CarEngine.WHY[w]),null);
        boolean en=!"ko".equals(com.veloster.i18n.UiText.language());   // the row is translated by pieces (Sheet); the length comes in its language
        for(int i=0;i<g.size();i++)put(it,ac,"ⓘ "+g.at(i)+" · "+com.veloster.vehicle.CarEngine.WHY[g.why(i)]+" · "+(g.open(i)?"지금":g.length(i,en)),null);
    }
    /** 연결 · 기록's first rows: the button with the state, then by state the devices found, the steps, this phone. */
    private void connectRows(List<String> it,List<Runnable> ac){
        if(!ticking){ticking=true;hzLines=lines;board.postDelayed(connTick,1000);}
        String st=connectState();boolean on=st.startsWith("연결됨"),paired=st.equals("페어링됨")||st.equals("연결 중"),busy=st.equals("차 찾는 중")||st.equals("페어링 중");
        put(it,ac,(busy?"▶ ":"")+"차에 연결: "+st,on||paired||busy?null:new Runnable(){public void run(){connectCar();}});
        put(it,ac,"ⓘ "+linkStats(on),null);   // P4: 왕복 · 초당 줄 · 끊김
        whyRows(it,ac,on);
        if(on)return;
        android.bluetooth.BluetoothAdapter ba=android.bluetooth.BluetoothAdapter.getDefaultAdapter();String name=null,addr=null;
        try{if(ba!=null){name=ba.getName();addr=ba.getAddress();}}catch(RuntimeException e){/* no permission */}
        if(addr==null||addr.startsWith("02:00:00"))try{String sa=android.provider.Settings.Secure.getString(getContentResolver(),"bluetooth_address");if(sa!=null&&!sa.startsWith("02:00:00"))addr=sa;}catch(RuntimeException e){/* Android 12+ refuses this key to new apps */}   // Android 6+ hides it from getAddress
        if(addr!=null&&addr.startsWith("02:00:00"))addr=null;
        if(fakeBt!=null&&name==null){name=android.os.Build.MODEL;addr="5C:AB:12:34:56:78";}
        if(paired){
            put(it,ac,"ⓘ 다음: 차 설정 → 진단 → 폰 연결 → 이 폰",null);
            put(it,ac,"ⓘ 이 폰: "+(name==null?"—":name)+(addr!=null?" · "+addr:""),null);
            put(it,ac,"다시 선택",new Runnable(){public void run(){choosing=true;pairNote=null;connectCar();}});
            return;}
        if(st.equals("페어링 중")){
            put(it,ac,"ⓘ 차 화면 확인 창 누르기",null);
            put(it,ac,"ⓘ 내비·플로팅에 가려질 수 있음",null);
            return;}
        java.util.Map<String,String> list=fakeBt!=null?CarPick.fakeFound(fakeBt):found;
        for(final String a:CarPick.order(list)){final String n=list.get(a);
            put(it,ac,(CarPick.isCar(n)?"★ ":"")+n,new Runnable(){public void run(){pick(a);}});}
        if(CarPick.firstHint(st,bondedHere(ba)))put(it,ac,"ⓘ 첫 페어링: 카플레이 연결 해제 후 검색",null);   // under CarPlay the stock Bluetooth hides the car (owner 12-24)
        if(st.equals("차를 찾지 못함"))put(it,ac,"ⓘ 차 블루투스 켜짐 확인 · 다시 검색",null);
        else if(st.equals("페어링 실패"))put(it,ac,"ⓘ 차 확인 창을 못 눌렀으면 다시 시도",null);
        put(it,ac,"ⓘ 폰 검색 → i30 선택 → 차 확인 창 → 차 설정 폰 연결",null);
        put(it,ac,"ⓘ 이 폰: "+(name==null?"—":name),null);
    }
    /** 차에 연결 / 다시 선택: Bluetooth on first (asked), the scan permission (asked), then a search. */
    void connectCar(){
        if(fakeBt!=null)return;
        android.bluetooth.BluetoothAdapter ad=android.bluetooth.BluetoothAdapter.getDefaultAdapter();
        if(ad==null){toast("블루투스 없음");return;}
        try{String[] need=scanPerms();if(need.length>0){requestPermissions(need,REQ_PERM);return;}   // first: Android 12+ wants 근처 기기 for the switch-on request too
            if(!ad.isEnabled()){startActivityForResult(new Intent(android.bluetooth.BluetoothAdapter.ACTION_REQUEST_ENABLE),REQ_BT_ON);return;}
            if(!locationOn())toast("위치 꺼짐 · 검색 결과가 없을 수 있음");
            found.clear();pairNote=null;
            for(android.bluetooth.BluetoothDevice d:ad.getBondedDevices()){String n=d.getName();if(CarPick.isCar(n))found.put(d.getAddress(),n);}   // a car paired before: on the list at once
            ad.cancelDiscovery();scanning=ad.startDiscovery();if(!scanning)pairNote="검색 실패";}
        catch(RuntimeException e){toast("블루투스 권한 없음 · 폰 설정 → 앱 → 권한");}
        connectChanged();
    }
    /** What the search still needs: Android 12+ asks 근처 기기 (BLUETOOTH_SCAN neverForLocation, BLUETOOTH_CONNECT);
     *  Android 6 .. 11 discovery needs a location permission. */
    private String[] scanPerms(){
        if(android.os.Build.VERSION.SDK_INT<23)return new String[0];
        boolean nearby=android.os.Build.VERSION.SDK_INT>=31&&getApplicationInfo().targetSdkVersion>=31;
        String[] want=nearby?new String[]{"android.permission.BLUETOOTH_SCAN","android.permission.BLUETOOTH_CONNECT"}
            :new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION,android.Manifest.permission.ACCESS_COARSE_LOCATION};
        List<String> out=new ArrayList<String>();
        for(String p:want)if(checkSelfPermission(p)!=android.content.pm.PackageManager.PERMISSION_GRANTED)out.add(p);
        if(!nearby&&out.size()<want.length)return new String[0];   // either location permission is enough (approximate is granted alone)
        return out.toArray(new String[0]);
    }
    private boolean locationOn(){
        if(android.os.Build.VERSION.SDK_INT<28)return true;
        try{return ((android.location.LocationManager)getSystemService(Context.LOCATION_SERVICE)).isLocationEnabled();}catch(RuntimeException e){return true;}
    }
    @Override public void onRequestPermissionsResult(int req,String[] p,int[] r){
        if(req==REQ_START){connectChanged();return;}   // BtTransport sees the grant on its next try (2 s)
        if(req==REQ_AUTO){autoOn();return;}
        if(req==REQ_MIC){if(granted("android.permission.RECORD_AUDIO"))phoneSound.measure();else toast("권한 거부됨");return;}
        if(req!=REQ_PERM)return;
        if(scanPerms().length==0)connectCar();else{toast("권한 거부됨 · 검색 불가");connectChanged();}
    }
    /** A device from the list: already bonded → it is the car; else pair from this phone (the car shows a confirm window). */
    void pick(String addr){
        if(fakeBt!=null)return;
        android.bluetooth.BluetoothAdapter ad=android.bluetooth.BluetoothAdapter.getDefaultAdapter();if(ad==null)return;
        try{ad.cancelDiscovery();scanning=false;android.bluetooth.BluetoothDevice d=ad.getRemoteDevice(addr);
            if(d.getBondState()==android.bluetooth.BluetoothDevice.BOND_BONDED){prefs.edit().putString("car_bt",addr).apply();choosing=false;pairNote=null;}
            else if(android.os.Build.VERSION.SDK_INT<19){toast("폰 설정 → 블루투스에서 페어링");}
            else{pairNote=null;bonding=addr;if(!d.createBond()){bonding=null;pairNote="페어링 실패";}}}
        catch(RuntimeException e){bonding=null;pairNote="페어링 실패";}
        connectChanged();
    }
    final android.content.BroadcastReceiver netWatch=new android.content.BroadcastReceiver(){public void onReceive(Context c,Intent i){if(carUp!=null)carUp.auto();if(art!=null){art.auto();art.again();}if(online()){ReportUi.flush(MainActivity.this);}wxNow();offlineNote();}};   // wxNow offline too: the car's line says off
    // ---- 업데이트 (Update: the phone-test release's phone.json and APK, docs/PHONE_RELEASE.md) ----
    static final String ACT_UPDATE="com.i30pd.seconddisplay.UPDATE";static final long DAY_MS=86400000L;
    private volatile boolean checking;private Thread updGet;
    int myCode(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionCode;}catch(Exception e){return 0;}}
    String myName(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception e){return "?";}}
    private String builtCh;
    /** 폰 앱 채널: the one picked (upd_ch), else the build's own: a stable release build carries assets/channel "stable"
     *  (scripts/build.py --stable), a phone-test build nothing (so a test phone stays on test after its update). */
    boolean phoneTest(){String c=prefs.getString("upd_ch",null);if(c!=null)return !c.equals("stable");
        if(builtCh==null){builtCh="test";try{java.io.InputStream in=getAssets().open("channel");try{byte[] b=new byte[16];int n=in.read(b);if(n>0)builtCh=new String(b,0,n,"US-ASCII").trim();}finally{in.close();}}catch(java.io.IOException e){/* no mark: test */}}
        return !builtCh.equals("stable");}
    /** The phone card's 정식 / 테스트 half tapped: that channel (the other half: nothing). */
    private Runnable phoneChTap(final boolean toTest){return new Runnable(){public void run(){if(phoneTest()!=toTest)switchPhoneCh();}};}
    /** 폰 앱 채널 정식 ↔ 테스트: forget the other release's phone.json, then ask the new one (offline: the card says 최신). */
    private void switchPhoneCh(){
        prefs.edit().putString("upd_ch",phoneTest()?"stable":"test").remove("upd_code").remove("upd_name").remove("upd_sha").remove("upd_apk").apply();
        updState=null;if(online()){updState="확인 중";checkUpdate(true,false);}screen.refresh();}
    /** The last phone.json seen, when it is newer than this build (null: none). */
    Update.Info newUpdate(){
        String sha=prefs.getString("upd_sha",null),apk=prefs.getString("upd_apk",null);if(sha==null||apk==null)return null;
        if(!Update.base(phoneTest()).equals(prefs.getString("upd_base",Update.TEST)))return null;   // another channel's json (builds before the channel row: phone-test)
        Update.Info u=new Update.Info(prefs.getInt("upd_code",0),prefs.getString("upd_name","?"),sha,apk,Update.base(phoneTest()));return Update.newer(myCode(),u)?u:null;}
    /** The car moving, from its own lines only (a replay's values never lock: owner 12-10). */
    boolean driving(){return Update.driving(liveAt,liveKmh,SystemClock.uptimeMillis());}
    /** The connected car's speed and when its last state line came (uptime), set by handle() from the car's lines only. */
    volatile double liveKmh=Double.NaN;volatile long liveAt;
    boolean online(){return ReportUi.online(this);}
    /** 오프라인 표시 (P1): online now noted (prefs online_at), else the 음악 screen's "오프라인 · 3시간 전" (MediaState.offline).
     *  At the start, every 30 s (keep) and when a network comes or goes. */
    void offlineNote(){long now=System.currentTimeMillis();
        if(online()){prefs.edit().putLong("online_at",now).apply();com.veloster.vehicle.MediaState.offline=null;return;}
        long at=prefs.getLong("online_at",0);
        com.veloster.vehicle.MediaState.offline=com.veloster.vehicle.PhoneText.tr("오프라인")+(at>0&&now>=at?" · "+com.veloster.vehicle.Wx.ago(now-at):"");}
    /** 오프라인 · 마지막 확인 MM-dd HH:mm (t: the last check, 0 none). */
    static String offlineSince(long t){return "오프라인"+(t>0?" · 마지막 확인 "+new java.text.SimpleDateFormat("MM-dd HH:mm",Locale.US).format(new java.util.Date(t)):"");}
    /** One small GET of phone.json: at the start and once a day with 자동 확인 on and a network up, failures quiet; 지금 확인
     *  (manual) always, and says what it found. */
    void checkUpdate(final boolean manual,boolean start){
        long now=System.currentTimeMillis();
        if(!manual&&carUp!=null&&prefs.getBoolean("upd_auto",true))carUp.auto();   // the car's release on its own clock (테스트 1 h, Wi-Fi)
        if(!manual&&(!prefs.getBoolean("upd_auto",true)||!start&&now-prefs.getLong("upd_at",0)<DAY_MS||!online()))return;
        if(checking)return;checking=true;prefs.edit().putLong("upd_at",now).apply();
        if(carUp!=null)carUp.check(manual);   // the car's release with it (12-17), quiet without internet
        new Thread("upd-check"){public void run(){
            try{final String base=Update.base(phoneTest());final Update.Info u=Update.parse(Update.get(base+"phone.json",16384),base);if(u==null)throw new java.io.IOException("phone.json");
                if(!base.equals(Update.base(phoneTest()))){checking=false;runOnUiThread(new Runnable(){public void run(){checkUpdate(true,false);}});return;}   // 폰 앱 채널 changed meanwhile: ask the new one
                prefs.edit().putLong("upd_ok_at",System.currentTimeMillis()).putInt("upd_code",u.code).putString("upd_name",u.name).putString("upd_sha",u.sha).putString("upd_apk",u.apk).putString("upd_base",base).apply();
                runOnUiThread(new Runnable(){public void run(){
                    boolean fresh=Update.newer(myCode(),u);
                    if(fresh&&prefs.getInt("upd_noted",0)<u.code){prefs.edit().putInt("upd_noted",u.code).apply();notifyUpdate("새 버전 "+u.name,"누르면 설치");}
                    updState="최신 버전";if(screen!=null)screen.refresh();}});}   // newer: the row shows it (newUpdate)
            catch(java.io.IOException|RuntimeException e){Log.i(TAG,"update check: "+e);
                runOnUiThread(new Runnable(){public void run(){if("확인 중".equals(updState))updState="확인 실패";if(screen!=null)screen.refresh();}});}
            finally{checking=false;}}}.start();
    }
    /** One notification; a tap opens the app's 새 버전 dialog (an action, not an extra: a release build drops extras). */
    void notifyUpdate(String title,String text){
        try{Intent i=new Intent(this,MainActivity.class).setAction(ACT_UPDATE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            android.app.PendingIntent pi=android.app.PendingIntent.getActivity(this,0,i,android.app.PendingIntent.FLAG_UPDATE_CURRENT|(android.os.Build.VERSION.SDK_INT>=23?android.app.PendingIntent.FLAG_IMMUTABLE:0));
            android.app.NotificationManager nm=(android.app.NotificationManager)getSystemService(Context.NOTIFICATION_SERVICE);
            if(android.os.Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(new android.app.NotificationChannel("update",com.veloster.vehicle.PhoneText.tr("업데이트"),android.app.NotificationManager.IMPORTANCE_DEFAULT));   // Android 8+: no channel, no notification
            android.app.Notification n=(android.os.Build.VERSION.SDK_INT>=26?new android.app.Notification.Builder(this,"update"):new android.app.Notification.Builder(this)).setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(com.veloster.vehicle.PhoneText.tr(title)).setContentText(com.veloster.vehicle.PhoneText.tr(text)).setContentIntent(pi).setAutoCancel(true).build();
            nm.notify(1,n);}
        catch(RuntimeException e){Log.w(TAG,"notify: "+e);}
    }
    private void updateIntent(Intent in){if(ACT_UPDATE.equals(in.getAction()))board.postDelayed(new Runnable(){public void run(){updateDialog();}},500);}
    File updateFile(Update.Info u){File d=new File(getExternalFilesDir(null),"update");d.mkdirs();return new File(d,u.apk);}
    /** 새 버전 (the menu's row, the notification): 설정 → 업데이트, where the phone card shows it, and the next step. */
    void updateDialog(){if(screen==null||!screen.open()||screen.group!=SettingsScreen.UPDATE)settings(SettingsScreen.UPDATE);phoneUpdate();}
    /** The download under way: 0..100 (size unknown: 0), -1 none; 취소 sets updCancel (the next progress step throws). */
    volatile int updPct=-1;private final java.util.concurrent.atomic.AtomicBoolean updCancel=new java.util.concurrent.atomic.AtomicBoolean();
    /** Downloaded and checked, its installer screen still to open (prefs upd_pending, a process killed meanwhile too): when
     *  this app is in front again and, Android 8+, allowed to install. */
    private File updPending;volatile boolean front;
    /** The phone card's one button (owner 12-10): 받기 (progress in the card, 취소) → sha256 check → the installer screen.
     *  It stopped and went on only after the app was killed (owner 12-10): the installer started when the download ended
     *  with this app behind (Android 10+ drops an activity started from the background) or before installs were allowed (the
     *  settings and back, Android 11+ kills the app there) was lost, and the dialog that held the download, once tapped
     *  away, left a 받는 중 toast for every tap. Now nothing waits on a dialog: the card shows where it is, an install not
     *  possible now waits (upd_pending) and goes on in onResume, the same after a restart. */
    void phoneUpdate(){
        final Update.Info u=newUpdate();if(u==null){toast("최신 버전");return;}
        if(updGet!=null&&updGet.isAlive())return;   // one download at a time (two wrote the same file, 12-09): the card shows it
        final File f=updateFile(u);
        try{if(f.isFile()&&Update.keep(f,u.sha)){install(f);return;}}catch(java.io.IOException e){/* fetch it again */}
        if(!online()){toast(offlineSince(prefs.getLong("upd_ok_at",0)));return;}   // not kept and no internet: no download that can only fail
        updCancel.set(false);updPct=0;updState=null;updRefresh();
        updGet=new Thread("upd-get"){public void run(){
            boolean ok=false;String why="받기 실패";
            try{ok=Update.download(u,f,new Update.Progress(){public void at(int p){if(updCancel.get())throw new IllegalStateException("cancelled");updPct=Math.max(0,p);updRefresh();}});if(!ok)why="파일 확인 실패";}
            catch(java.io.IOException|RuntimeException e){Log.i(TAG,"update get: "+e);f.delete();}
            final boolean done=ok;final String w=updCancel.get()?"중지됨":why;
            runOnUiThread(new Runnable(){public void run(){updPct=-1;updState=done?null:w;if(done)install(f);updRefresh();}});}};
        updGet.start();
    }
    private long updShownAt;
    /** The card again, at most 4 times a second while it downloads. */
    private void updRefresh(){long now=SystemClock.uptimeMillis();if(updPct>=0&&now-updShownAt<250)return;updShownAt=now;
        runOnUiThread(new Runnable(){public void run(){if(screen!=null&&screen.open()&&screen.group==SettingsScreen.UPDATE)screen.refresh();}});}
    /** Kept and checked for the newer build: 설치 in the card. */
    File updReady(Update.Info u){File f=u==null?null:updateFile(u);return f!=null&&f.isFile()&&f.length()>0&&(updGet==null||!updGet.isAlive())?f:null;}
    /** The package installer on f: driving, a notification; this app behind or not allowed to install yet, it waits for
     *  onResume (askAllow: the settings screen once). A content URI (Android 7+: a file URI throws at targetSdk
     *  24+), a file URI before. */
    void install(File f){
        if(driving()){notifyUpdate("새 버전","정차 후 설치");toast("주행 중 · 정차 후 설치");return;}
        updPending=f;prefs.edit().putString("upd_pending",f.getPath()).apply();
        if(!front)return;
        if(android.os.Build.VERSION.SDK_INT>=26&&!getPackageManager().canRequestPackageInstalls()){askAllow();return;}
        updPending=null;prefs.edit().remove("upd_pending").apply();
        Uri u=android.os.Build.VERSION.SDK_INT>=24?Uri.parse("content://"+ShareProvider.AUTH+"/update/"+f.getName()):Uri.fromFile(f);
        try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(u,ShareProvider.APK).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_ACTIVITY_NEW_TASK));}
        catch(RuntimeException e){toast("설치 화면 열기 실패");}
    }
    /** Installs from this app need the phone's own switch once. Its name differs from phone to phone, so the note names no
     *  setting (owner 12-12, as the phone installer 2026-12-12.2): a short box, then the settings screen; back with it on,
     *  installPending goes on (upd_pending, the update's prefs and the channel are kept: Android 11- restarts the app there). */
    private void askAllow(){
        if(isFinishing())return;
        dlg("설치 허용 필요").setMessage("다음 화면에서 허용 켜기\n돌아오면 이어서 설치").setNegativeButton("닫기",null)
            .setPositiveButton("설정 열기",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){
                try{startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}
                catch(RuntimeException e){toast("폰 설정에서 이 앱 설치 허용");}}}).show();
    }
    /** Back in front: an install that waited goes on (allowed now, the file still the newer build's and whole). */
    private void installPending(){
        File f=updPending;if(f==null){String p=prefs.getString("upd_pending",null);if(p!=null)f=new File(p);}
        if(f==null)return;
        Update.Info u=newUpdate();
        boolean ok=false;try{ok=u!=null&&f.equals(updateFile(u))&&f.isFile()&&Update.keep(f,u.sha);}catch(java.io.IOException e){/* not whole */}
        if(!ok){updPending=null;prefs.edit().remove("upd_pending").apply();return;}   // installed meanwhile, or another build: nothing to go on with
        if(android.os.Build.VERSION.SDK_INT>=26&&!getPackageManager().canRequestPackageInstalls()){updPending=null;return;}   // came back without allowing: the card's 설치 asks again (not in a loop)
        install(f);
    }
    /** The dashboard's name for a theme id (SettingsLayout.THEME_NAMES, Theme.IDS order). */
    static String themeName(String id){return CarScreen.themeName(id);}
    /** 밤 밝기: a slider, 5..100 %; shown at once while it moves when the screen is dimmed now. */
    private void level(){
        final android.widget.SeekBar sb=new android.widget.SeekBar(this);sb.setMax(95);sb.setProgress(Math.max(0,prefs.getInt("night_level",30)-5));
        final TextView tv=new TextView(this);tv.setTextSize(18);tv.setPadding(40,30,40,0);tv.setText(prefs.getInt("night_level",30)+" %");
        LinearLayout ll=new LinearLayout(this);ll.setOrientation(LinearLayout.VERTICAL);ll.addView(tv);ll.addView(sb);sb.setPadding(40,30,40,30);
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(android.widget.SeekBar s,int p,boolean u){tv.setText((p+5)+" %");prefs.edit().putInt("night_level",p+5).apply();if(dimNow>=0&&dimAnim==null)brightness((p+5)/100f);}
            public void onStartTrackingTouch(android.widget.SeekBar s){}
            public void onStopTrackingTouch(android.widget.SeekBar s){}});
        dlg("밤 밝기").setView(ll).setPositiveButton("확인",null).show().setOnDismissListener(new DialogInterface.OnDismissListener(){public void onDismiss(DialogInterface d){if(screen!=null)screen.refresh();}});
    }
    private static String onOff(boolean b){return b?"켬":"끔";}
    /** 이 폰 테마 with its preview (ThemePick): taken on 적용 only. */
    void phoneTheme(){
        chooseTheme("이 폰 테마",prefs.getString("theme","n"),"적용",new Pick(){public void picked(int v){prefs.edit().putString("theme",Theme.IDS[v]).apply();applyCfg();settingsChanged();if(screen!=null)screen.restyle();}});
    }
    /** A theme with its preview (ThemePick); after the pick, as choose. */
    void chooseTheme(String title,String now,String ok,final Pick k){
        ThemePick.show(this,title,now,ok,new Pick(){public void picked(int v){k.picked(v);board.nightSet=false;applyScreen();}});
    }
    void choose(String title,String[] items,final Pick k){
        dlg(title).setItems(items,new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){k.picked(w);board.nightSet=false;applyScreen();}}).show();
    }

    /** 칸 편집: value, name, warning limits, sound, delete. */
    /** 칸 편집: value, look (number, bar, graph, gear), name, scale, warning limits, sound, delete. */
    void tileDialog(final Pages.Page p,final Pages.Tile t,final boolean fresh){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(48,16,48,0);
        final TextView key=new TextView(this);key.setTextSize(18);key.setPadding(0,16,0,16);
        final TextView kind=new TextView(this);kind.setTextSize(18);kind.setPadding(0,16,0,16);
        final EditText name=new EditText(this);name.setHint("이름 · 비우면 기본값");name.setText(t.name);name.setSingleLine();
        final EditText min=new EditText(this);min.setHint("최소 · 비우면 자동");num(min,t.min);
        final EditText max=new EditText(this);max.setHint("최대 · 비우면 자동");num(max,t.max);
        final EditText hi=new EditText(this);hi.setHint("경고 ≥ · 비우면 없음");num(hi,t.hi);
        final EditText lo=new EditText(this);lo.setHint("경고 ≤ · 비우면 없음");num(lo,t.lo);
        final TextView snd=new TextView(this);snd.setTextSize(18);snd.setPadding(0,16,0,16);
        for(View v:new View[]{key,kind,name,hi,lo,snd,min,max})l.addView(v);
        android.widget.ScrollView sv=new android.widget.ScrollView(this);sv.addView(l);
        final String[] chosen={t.key};final int[] look={t.kind},beep={!t.sound?0:t.loop?2:1};final String[] beeps={"끔","한 번","계속 울림"};
        final Runnable show=new Runnable(){public void run(){key.setText(com.veloster.vehicle.PhoneText.tr("값: "+(look[0]==Pages.GEAR?"(단수)":chosen[0].isEmpty()?"선택 ›":chosen[0])));   // again after a pick: the sheet translated only the first
            kind.setText(com.veloster.vehicle.PhoneText.tr("모양: "+Pages.KIND_NAMES[look[0]])+"  ›");
            snd.setText(com.veloster.vehicle.PhoneText.tr("경고음: "+beeps[beep[0]])+"  ›");}};show.run();
        key.setOnClickListener(new View.OnClickListener(){public void onClick(View v){pickValue(new Text(){public void done(String s){chosen[0]=s;show.run();}});}});
        kind.setOnClickListener(new View.OnClickListener(){public void onClick(View v){dlg("모양").setItems(Pages.KIND_NAMES,new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){look[0]=w;show.run();}}).show();}});
        snd.setOnClickListener(new View.OnClickListener(){public void onClick(View v){dlg("경고음").setItems(beeps,new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){beep[0]=w;show.run();}}).show();}});
        final List<Pages.Tile> ts=p.tiles;
        final boolean[] kept={!fresh};
        dlg((fresh?"칸 추가":"칸 편집")+" · "+setName()+" 배치").setView(sv)
            .setPositiveButton("확인",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){
                t.key=chosen[0];t.kind=look[0];t.name=name.getText().toString().trim();t.min=dbl(min);t.max=dbl(max);t.hi=dbl(hi);t.lo=dbl(lo);t.sound=beep[0]>0;t.loop=beep[0]==2;alarm.clear();
                kept[0]=true;if(t.key.isEmpty()&&t.kind!=Pages.GEAR)ts.remove(t);savePages();}})
            .setNeutralButton("칸 삭제",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){ts.remove(t);savePages();}})
            .setNegativeButton("취소",null).show()
            .setOnDismissListener(new DialogInterface.OnDismissListener(){public void onDismiss(DialogInterface d){if(!kept[0]){ts.remove(t);board.invalidate();}}});   // 취소, the back key, a tap outside: no empty tile left (it comes after 확인's own tap)
        if(fresh&&t.key.isEmpty())key.performClick();
    }
    private static void num(EditText e,double v){e.setSingleLine();e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL|InputType.TYPE_NUMBER_FLAG_SIGNED);if(!Double.isNaN(v))e.setText(Board.fmt(v));}
    private static double dbl(EditText e){try{return Double.parseDouble(e.getText().toString().trim());}catch(NumberFormatException x){return Double.NaN;}}
    /** 게이지 · 그래프: hold a card (Board) → its value, a gauge's look, the page's 크게 / 촘촘히 or 1분 / 5분, back to the first
     *  placement. This page only (the other set and the car keep theirs); saved with the pages. */
    void cardDialog(final Pages.Page p,final int i,int sig,int look){
        final boolean graph=p.screen==ClusterPicker.GRAPHS;
        final List<String> items=new ArrayList<String>();final List<Runnable> acts=new ArrayList<Runnable>();
        final Runnable done=new Runnable(){public void run(){board.invalidate();savePages();}};
        items.add("값: "+Telemetry.name(sig)+Sheet.OPENS);acts.add(new Runnable(){public void run(){pickValue(new Text(){public void done(String s){
            int v=Pages.validValue(Board.index(s));if(v<0){toast("표시할 수 없는 값");return;}p.vals[i]=v;done.run();}});}});
        if(!graph){final String[] looks={"원형","막대","숫자"};
            items.add("모양: "+looks[look]+Sheet.OPENS);acts.add(new Runnable(){public void run(){choose("모양",looks,new Pick(){public void picked(int v){p.looks[i]=v;done.run();}});}});
            items.add("크기: "+(p.dense?"작게":"크게"));acts.add(new Runnable(){public void run(){p.dense=!p.dense;done.run();}});}
        else{items.add("범위: "+(p.window==300000?"5분":"1분"));acts.add(new Runnable(){public void run(){p.window=p.window==300000?60000:300000;done.run();}});}
        items.add("기본값으로");acts.add(new Runnable(){public void run(){java.util.Arrays.fill(p.vals,-1);java.util.Arrays.fill(p.looks,-1);done.run();}});
        dlg((graph?"그래프 ":"게이지 ")+(i+1)).setItems(items.toArray(new String[0]),new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){acts.get(w).run();}}).setNegativeButton("닫기",null).show();
    }
    /** Every value: the ones coming in first (with their value now), then the rest, then 기타 값. */
    void pickValue(final Text k){
        Map<String,Double> v=values;final List<String> keys=new ArrayList<String>();List<String> shown=new ArrayList<String>();
        for(int pass=0;pass<2;pass++)for(int i=0;i<Telemetry.LABELS.length;i++){if(i==Telemetry.OIL_ECU||i==Telemetry.BAT_REF)continue;String s=Telemetry.LABELS[i];Double d=v.get(s);   // 82: the same as 유온 (1)
            if((pass==0)!=(d!=null))continue;keys.add(s);shown.add(Telemetry.name(i)+": "+(d!=null?Board.text(i,d)+" "+Telemetry.UNITS[i]:"—"));}
        for(String s:remote.unknown){keys.add(s);Double d=v.get(s);shown.add("기타 · "+s+(d!=null?"  = "+Board.fmt(d):""));}
        dlg("값 선택").setItems(shown.toArray(new String[0]),new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){k.done(keys.get(w));}}).show();
    }
    /** 가짜 차 (test path only): --es simlook classic_look=3 puts a screen's 모습 (PitRenderer.lookKey) on the fake car, car_product=js_kr its model, car_icon=js its 앱 아이콘. */
    private static void simLook(android.content.Intent in){String l=in.getStringExtra("simlook");int e=l==null?-1:l.indexOf('=');if(e>0){String k=l.substring(0,e),v=l.substring(e+1);SimCar.put(k,k.equals("car_product")||k.equals("car_icon")?(Object)v:Integer.valueOf(v));}}
}
