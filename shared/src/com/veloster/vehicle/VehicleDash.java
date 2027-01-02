package com.veloster.vehicle;

import com.veloster.i18n.UiText;
import com.veloster.i18n.LanguageSettings;
import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import java.lang.ref.WeakReference;

/** Opt-in in-activity panel; keeps the original content and all OEM controls alive. */
public final class VehicleDash extends View implements Runnable {
    private static final Telemetry DATA=new Telemetry();
    private static WeakReference<VehicleDash> current=new WeakReference<VehicleDash>(null);
    private final Activity activity;
    private final PitRenderer renderer=new PitRenderer();
    /** One track for the process: the floating window reads it while the dashboard is away (floatMusic). */
    private static final MediaState mediaState=new MediaState();
    private static final MediaReceiver mediaReceiver=new MediaReceiver(mediaState);
    private final ArtworkLoader artwork;
    private final GaugeLayout gaugeLayout=new GaugeLayout();
    private final GaugeEditor gaugeEditor;
    private final GraphLayout graphLayout=new GraphLayout();
    private final GraphEditor graphEditor;
    private final OverviewLayout overviewLayout=new OverviewLayout();
    private int overviewDown=-1;
    private boolean cluster, media, gauges, graphs, symmetric, touching;
    /** Symmetric-tab variant (PitRenderer.PAGE_*). Lap timer on the performance page: tap starts, tap stops, tap again resets. */
    private int page;
    /** Screen showing (ClusterPicker index); saved, so the dashboard reopens on it. */
    private int screen;
    /** Screens the driver hid (ClusterPicker bit mask); saved, so it survives a reboot. */
    private long hidden;
    /** Screen list open (long press on the Cluster tab), and its edit mode where a tile tap shows or hides it. */
    private boolean picker,editing;
    /** Options: accent colour follows the drive mode; SPORT/ECO open their screen (ClusterPicker.onMode). */
    private static volatile boolean modeColor;private boolean modeScreen;
    /** 테마 pane with 주행 모드 따라가기 on: the mode being picked (0 ECO, 1 NORMAL = the chosen theme, 2 SPORT), shown while the
     *  pane is open (themePreview, so the pick is seen whatever mode the car is in). */
    private int themeTab=1;private static volatile Theme themePreview;
    /** 모드 테마 (owner 12-11): the switch and the ECO / SPORT themes. */
    static void modeThemeLoad(SharedPreferences p){
        try{Theme.modeThemeOn=p.getBoolean("mode_theme",false);Theme.ecoTheme=p.getString("mode_theme_eco",Theme.ECO_DEFAULT);Theme.sportTheme=p.getString("mode_theme_sport",Theme.SPORT_DEFAULT);}
        catch(ClassCastException e){Theme.modeThemeOn=false;}
    }
    /** GPS speed calibration (설정 → 진단): learned all the time, applied to the shown speed and the runs only when on. */
    private static long speedCalSavedAt;private static int speedCalSavedN=-1;   // the 과속 차임 and the speed calibration are CarEngine's
    private int lastMode=-1,modeBack=-1;
    /** Settings category open on the left of the gear's settings (SettingsLayout). */
    private int settingsCat=SettingsLayout.SCREENS;
    // ---- 진단 → USB 디버깅: '내 앱''s switch (UsbDebugControl) in the dashboard, and the start-up option (BootReceiver) ----
    private long usbReadAt=Long.MIN_VALUE/2;private boolean usbBusy;
    private void usbRefresh(){usbReadAt=SystemClock.elapsedRealtime();renderer.usbStatus=UsbDebugControl.status();
        renderer.usbAtBoot=activity.getSharedPreferences("pit_vehicle_ui",0).getBoolean(com.veloster.dashboard.BootReceiver.USB_AT_BOOT,false);
        String mac=CarBtOut.chosen();renderer.btOutName=mac==null?null:btName(mac);
        renderer.btOutState=mac==null?"":CarBtOut.connected?"연결됨":CarBtOut.running()?"재시도 중":"대기";}
    private static void btOutChoose(String mac){CarBtOut.choose(mac);if(engineOn&&engineCtx!=null){cfgWatch(engineCtx,CarOutlet.open||CarOutlet.btOpen);if(CarOutlet.btOpen)mediaReceiver.start(engineCtx);}}
    /** A paired device's name, else its address. */
    private static String btName(String mac){
        try{android.bluetooth.BluetoothAdapter ad=android.bluetooth.BluetoothAdapter.getDefaultAdapter();String n=ad==null?null:ad.getRemoteDevice(mac).getName();return n==null||n.length()==0?mac:n;}
        catch(RuntimeException e){return mac;}
    }
    /** 진단 → 폰 연결: the paired devices (the phone app 차에 연결 pairs from the phone: search → i30 → the car confirm box), then 끄기. Written to /sdcard/i30pd_bt_out at once. */
    private void phoneAsk(){
        android.bluetooth.BluetoothAdapter ad=android.bluetooth.BluetoothAdapter.getDefaultAdapter();
        final java.util.List<String> macs=new java.util.ArrayList<String>();java.util.List<String> names=new java.util.ArrayList<String>();
        String cur=CarBtOut.chosen();
        if(ad!=null&&ad.isEnabled())for(android.bluetooth.BluetoothDevice d:ad.getBondedDevices()){
            macs.add(d.getAddress());String n=d.getName();names.add((d.getAddress().equalsIgnoreCase(cur)?"✓ ":"")+(n==null||n.length()==0?d.getAddress():n)+"  "+d.getAddress());}
        android.app.AlertDialog.Builder b=new Win(activity).setTitle(UiText.t("폰 연결"));
        if(macs.isEmpty())b.setMessage(ad==null||!ad.isEnabled()?UiText.t("블루투스 꺼짐"):UiText.t("페어링된 폰 없음 · i30 보조화면 [차에 연결]로 먼저")+"\n"+UiText.t("첫 페어링은 카플레이 연결 해제 후"));   // under CarPlay the stock Bluetooth hides the car
        else b.setItems(names.toArray(new String[0]),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
            btOutChoose(macs.get(w));usbRefresh();invalidate();}});
        if(cur!=null)b.setNeutralButton(UiText.t("끄기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
            btOutChoose(null);usbRefresh();invalidate();}});
        b.setNegativeButton(UiText.t("취소"),null).show();
    }
    /** Asks first both ways: ON takes the USB port from the CarPlay dongle, OFF can cut a PC or Pi off. */
    private static int speedCalSamples(){return CarEngine.speedCal.samples();}
    /** 언어 · 단위 → 속도 GPS 보정 값 초기화: asks first (12-10 owner: it wiped the learned value at a tap). */
    private void speedResetAsk(){
        new Win(activity).setTitle(UiText.t("속도 보정 값 지우기"))
            .setMessage(UiText.t("잰 값을 지우고 처음부터 · 다시 재려면 정속 주행 필요"))
            .setPositiveButton(UiText.t("지우기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                CarEngine.speedCal.reset();activity.getSharedPreferences("pit_vehicle_ui",0).edit().remove("speed_cal_ratio").remove("speed_cal_samples").apply();invalidate();}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    private void usbAsk(){
        if(usbBusy)return;usbRefresh();
        final boolean on=!renderer.usbStatus.equals(UiText.t("설정: ON"));
        new Win(activity).setTitle(UiText.t(on?"USB 디버깅 켜기":"USB 디버깅 끄기"))
            .setMessage(UiText.t(on?"PC·파이 adb 연결 모드 · 켜는 동안 USB 카플레이 동글 안 됨 · 시동 끄면 꺼짐":"일반 USB 모드로 · PC·파이 연결 끊김")
                +(!on&&renderer.usbAtBoot?"\n\n"+UiText.t("'시동 때 USB 디버깅 켜기' 켜짐 · 다음 시동에 다시 켜짐 · 그 칸도 끄기"):""))
            .setPositiveButton(UiText.t(on?"켜기":"끄기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){usbSend(on);}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    private void usbSend(final boolean on){
        usbBusy=true;
        new Thread(new Runnable(){public void run(){String r;
            try{r=UsbDebugControl.request(activity,on)?UiText.t(on?"USB 디버깅 켜기 요청 완료 · PC 연결은 따로 확인":"USB 디버깅 끄기 요청 완료"):UiText.t("USB 모드 전환 거부됨");}
            catch(Exception ex){r=UiText.t("USB 모드 전환 실패: ")+ex.getClass().getSimpleName();}
            catch(LinkageError ex){r=UiText.t("USB 모드 전환 실패: ")+ex.getClass().getSimpleName();}
            final String answer=r;
            activity.runOnUiThread(new Runnable(){public void run(){usbBusy=false;usbRefresh();invalidate();
                if(!activity.isFinishing())say(answer);}});
        }},"usb-debug").start();
    }
    private int[] order=ClusterPicker.defaultOrder();   // display order of the screens (header tabs, swipe, settings list)
    private float settingsScroll,lastMoveY;             // vertical scroll of the SCREENS list, and the last touch y for dragging it
    private static String orderCsv(int[] o){o=ClusterPicker.saved(o);StringBuilder s=new StringBuilder();for(int i=0;i<o.length;i++){if(i>0)s.append(',');s.append(o[i]);}return s.toString();}
    private static int[] parseOrder(String s){if(s==null||s.length()==0)return null;String[] p=s.split(",");int[] o=new int[p.length];try{for(int i=0;i<p.length;i++)o[i]=Integer.parseInt(p[i].trim());}catch(NumberFormatException e){return null;}return o;}
    /** Screen per ClusterPicker.MODES slot (-1 = 원래 화면), and the slot being chosen in settings (-1 none). */
    private final int[] modeTargets=ClusterPicker.MODE_DEFAULT.clone();
    private int pickSlot=-1;
    /** 화면 list drag: gripRow = the row pressed on its grip (a tap until the finger moves 16 px), dragRow = the row being dragged. */
    private int gripRow=-1,dragRow=-1;private float dragY;
    private int fav=ClusterPicker.FAV_DEFAULT;   // screens above the settings' favourites line: the header strip (cluster_fav)
    /** While a row is dragged: scroll the list when the finger rests near the top or bottom edge. */
    private final Runnable dragTick=new Runnable(){public void run(){
        if(dragRow<0)return;float d=SettingsLayout.autoScroll(dragY);
        float to=Math.max(0,Math.min(SettingsLayout.maxScreenScroll(),settingsScroll+d));if(to!=settingsScroll){settingsScroll=to;invalidate();}   // at either end: nothing to redraw
        postDelayed(this,30);}};
    /** Closes settings (완료, 돌아가기, the back key). Every choice is already saved. */
    private void closeSettingsNow(){themePreview=null;revStop();picker=false;editing=false;pickSlot=-1;SettingsLayout.spick=-1;renderer.devOpen=false;renderer.linkOpen=false;floatEdit=-1;gripRow=-1;dragRow=-1;removeCallbacks(dragTick);fontDrop();invalidate();}
    // ---- 글꼴 (FontManager, from reikop/veloster-n-dashboard): read when the pane shows, applied as root off the UI thread ----
    private FontManager fontManager;private FontManager.Snapshot fontSnap;private int fontPick=-1,fontTop;
    /** fontBusy: a scan or an apply is running; fontTried: this opening of the pane scanned once (a failed scan waits for 새로고침). */
    private boolean fontBusy,fontLoading,fontTried;
    private FontManager fonts(){if(fontManager==null)fontManager=new FontManager(activity);return fontManager;}
    /** The settings closed: the list and the preview typeface go (a bundled font is a few MB), the next opening reads again. */
    private void fontDrop(){if(!fontBusy){fontSnap=null;fontTried=false;}}
    private PitRenderer.FontView fontView(){
        PitRenderer.FontView v=new PitRenderer.FontView();FontManager.Snapshot s=fontSnap;
        v.busy=fontBusy;v.top=fontTop;v.pick=fontPick;
        if(s==null)return v;
        int n=s.entries.size();v.scanned=true;v.names=new String[n];v.details=new String[n];v.usable=new boolean[n];v.faces=new android.graphics.Typeface[n];
        for(int i=0;i<n;i++){FontManager.Entry e=s.entries.get(i);v.names[i]=e.name;v.details[i]=e.detail;v.usable[i]=e.usable;v.faces[i]=e.regular;}
        v.current=s.current;v.currentName=s.currentName;v.pending=s.pending;v.root=s.root;v.free=s.free;v.refusal=s.refusal;
        if(fontPick>=0&&fontPick<n){FontManager.Entry e=s.entries.get(fontPick);v.regular=e.regular;v.bold=e.bold;v.image=e.image;v.loading=e.needsLoad();}
        return v;
    }
    private void fontScan(){
        if(fontBusy)return;fontBusy=true;fontTried=true;invalidate();
        FontManager.Entry was=fontSnap!=null&&fontPick>=0&&fontPick<fontSnap.entries.size()?fontSnap.entries.get(fontPick):null;
        final String wasKey=was==null?null:was.key();
        new Thread(new Runnable(){public void run(){FontManager.Snapshot r=null;
            try{r=fonts().scan();}catch(RuntimeException e){android.util.Log.w("VehicleDash","font scan",e);}
            final FontManager.Snapshot result=r;
            activity.runOnUiThread(new Runnable(){public void run(){fontBusy=false;
                if(!(picker&&editing)){fontDrop();return;}   // closed meanwhile: keep nothing
                if(result!=null){
                    int pick=result.current>=0?result.current:0;
                    for(int i=0;i<result.entries.size();i++)if(result.entries.get(i).key().equals(wasKey))pick=i;
                    fontSnap=result;fontPick=result.entries.isEmpty()?-1:pick;fontReveal();fontLoadPicked();
                }else if(!activity.isFinishing())say(UiText.t("글꼴 목록 읽기 실패"));
                invalidate();}});
        }},"vn-font-scan").start();
    }
    /** A font inside the app loads (from the APK) when its row is picked; one at a time. */
    private void fontLoadPicked(){
        final FontManager.Snapshot snap=fontSnap;
        if(fontLoading||snap==null||fontPick<0||fontPick>=snap.entries.size())return;
        final FontManager.Entry e=snap.entries.get(fontPick);if(!e.needsLoad())return;
        fontLoading=true;
        new Thread(new Runnable(){public void run(){
            try{fonts().load(snap,e);}catch(RuntimeException x){android.util.Log.w("VehicleDash","font load",x);}
            activity.runOnUiThread(new Runnable(){public void run(){fontLoading=false;invalidate();fontLoadPicked();}});
        }},"vn-font-load").start();
    }
    private void fontReveal(){int n=fontSnap==null?0:fontSnap.entries.size();
        if(fontPick>=0&&fontPick<fontTop)fontTop=fontPick;
        if(fontPick>=fontTop+SettingsLayout.FONT_ROWS)fontTop=fontPick-SettingsLayout.FONT_ROWS+1;
        fontTop=Math.max(0,Math.min(fontTop,Math.max(0,n-SettingsLayout.FONT_ROWS)));}
    private void fontAction(int a){
        int n=fontSnap==null?0:fontSnap.entries.size();
        if(a==SettingsLayout.FONT_SCAN){fontScan();return;}
        if(a==SettingsLayout.FONT_UP){fontTop=Math.max(0,fontTop-SettingsLayout.FONT_ROWS);return;}
        if(a==SettingsLayout.FONT_DOWN){if(fontTop+SettingsLayout.FONT_ROWS<n)fontTop+=SettingsLayout.FONT_ROWS;return;}
        if(a>=SettingsLayout.FONT_PICK){int k=fontTop+a-SettingsLayout.FONT_PICK;if(k<n){fontPick=k;fontLoadPicked();}return;}
        if(fontBusy){say(UiText.t("작업 중…"));return;}
        if(a==SettingsLayout.FONT_REBOOT){fontRebootAsk(UiText.t("내비 재부팅? 화면·음악·PC 연결 잠시 끊김"));return;}
        if(a!=SettingsLayout.FONT_APPLY)return;
        if(fontPick<0||fontPick>=n){say(UiText.t("왼쪽에서 글꼴 선택"));return;}
        if(fontSnap.refusal!=null){new Win(activity).setMessage(UiText.t("이 내비는 글꼴 변경 안 함")+"\n\n"+fontSnap.refusal).setPositiveButton(UiText.t("확인"),null).show();return;}
        final FontManager.Entry e=fontSnap.entries.get(fontPick);
        if(!e.usable){say(UiText.t("적용할 수 없는 글꼴"));return;}
        if(fontPick==fontSnap.current){say(UiText.t("이미 설정된 글꼴"));return;}
        StringBuilder m=new StringBuilder(e.name).append(UiText.t(" → 내비 기본 글꼴로 변경"))
            .append("\n\n").append(UiText.t("루트로 시스템 글꼴 설정 변경 · 재부팅 뒤 반영 · 원래 설정은 /data/local/tmp/vn-fonts에 보관"));
        if(!e.stock()&&!e.hangul())m.append("\n\n").append(UiText.t("한글 부족 · 빠진 글자는 대체 글꼴로"));
        if(e.variable())m.append("\n\n").append(UiText.t("가변 글꼴 · 기본 굵기만"));
        new Win(activity).setTitle(UiText.t("글꼴 적용")).setMessage(m.toString())
            .setPositiveButton(UiText.t("적용"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){fontApply(e);}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    private void fontApply(final FontManager.Entry e){
        fontBusy=true;invalidate();
        new Thread(new Runnable(){public void run(){String r;boolean ok=false;
            try{r=fonts().apply(e);ok=true;}
            catch(Exception x){android.util.Log.w("VehicleDash","font apply",x);r=UiText.t("글꼴 변경 실패: ")+(x.getMessage()!=null?x.getMessage():x.getClass().getSimpleName());}
            final String answer=r;final boolean done=ok;
            activity.runOnUiThread(new Runnable(){public void run(){fontBusy=false;fontScan();
                if(activity.isFinishing())return;
                if(done)fontRebootAsk(answer);
                else new Win(activity).setMessage(answer).setPositiveButton(UiText.t("확인"),null).show();}});
        }},"vn-font-apply").start();
    }
    private void fontRebootAsk(String message){
        new Win(activity).setMessage(message)
            .setPositiveButton(UiText.t("지금 재부팅"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                new Thread(new Runnable(){public void run(){
                    try{fonts().reboot();}
                    catch(final RuntimeException x){android.util.Log.w("VehicleDash","reboot",x);
                        activity.runOnUiThread(new Runnable(){public void run(){if(!activity.isFinishing())new Win(activity)
                            .setMessage(UiText.t("재부팅 실패: ")+x.getClass().getSimpleName()+"\n"+UiText.t("'내 앱' → 강제 재시작으로 재부팅"))
                            .setPositiveButton(UiText.t("확인"),null).show();}});}
                }},"vn-reboot").start();}})
            .setNegativeButton(UiText.t("나중에"),null).show();
    }
    // ---- 후방 보기 (RearPip): the header's mirror opens the window, then steps its size ----
    private com.veloster.dashboard.RearPip rear;
    private void rearTap(){
        if(rear==null?com.veloster.dashboard.RearPip.busy():!com.veloster.dashboard.RearPip.isOpen()){say(UiText.t("후방 카메라 닫는 중"));return;}
        if(rear!=null){if(rear.hidden())rear.close("tap");else rear.nextSize();return;}
        String no=picker?"설정 · 목록 닫고":rearHost.blocked(null);
        if(no!=null){say(UiText.t(no));return;}
        rearOpen(0);
    }
    /** key: when ☆ or MODE was pressed for it, 0 = the header's button. */
    private void rearOpen(long key){
        try{rear=new com.veloster.dashboard.RearPip(activity,rearHost,key);renderer.rearOpen=true;invalidate();}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","REAR no window",e);say(UiText.t("후방 영상 없음"));rearBack();}
    }
    /** ☆ · MODE → 후방 카메라 (RearKey): the press waiting is tried until it opens, is refused, or its time is over. UI thread. */
    public static void rearKey(Activity a){VehicleDash d=current.get();if(d!=null&&d.activity==a)d.rearTry.run();}
    private final Runnable rearTry=new Runnable(){public void run(){
        com.veloster.dashboard.RearKey k=com.veloster.dashboard.RearPip.KEY;long now=SystemClock.elapsedRealtime(),at=k.pressed();
        removeCallbacks(this);if(!resumed)return;   // onResume tries again
        if(at==0){if(rear==null&&!com.veloster.dashboard.RearPip.waits())rearBack();return;}
        if(!HeaderTabs.rearOn){k.drop();say(UiText.t("후방 보기 꺼짐 · 설정 → 화면 옵션"));return;}
        if(picker){closeSettingsNow();showCluster();}   // the settings or the list give way; so do 내 차 and 네온 드라이브, until the window is gone
        if(ownView(screen)){int own=screen;exitOverlay.run();rearUnder=own;rearOver=screen;}
        String no=k.next(now,rear==null&&!com.veloster.dashboard.RearPip.busy()&&activity.hasWindowFocus()&&!rearHost.covered(),rearHost.blocked(null));
        if(no==null)rearOpen(at);
        else if(no.length()==0)postDelayed(this,40);
        else{android.util.Log.i("VehicleDash","REAR key refused +"+(now-at)+" ms: "+no);say(UiText.t(no));rearBack();}
    }};
    /** 내 차 or 네온 드라이브 as it was before the button took it down (-1: none), unless another screen was picked meanwhile. */
    private int rearUnder=-1,rearOver;
    private void rearBack(){int own=rearUnder;rearUnder=-1;if(own>=0&&screen==rearOver&&!picker){screen=own;showCluster();invalidate();}}
    private final com.veloster.dashboard.RearPip.Host rearHost=new com.veloster.dashboard.RearPip.Host(){
            public String blocked(com.veloster.dashboard.RearGate.Stock s){long t=SystemClock.elapsedRealtime();Telemetry.Sample v=DATA.sample(7,t);
                return com.veloster.dashboard.RearPip.blocked(s,DATA.rearView(),v.valid?v.value:Float.NaN,DATA.lever(t));}
            public String wanted(com.veloster.dashboard.RearGate.Stock s){long t=SystemClock.elapsedRealtime();Telemetry.Sample v=DATA.sample(7,t);
                return com.veloster.dashboard.RearPip.wanted(s,DATA.rearView(),v.valid?v.value:Float.NaN,DATA.lever(t));}
            public boolean covered(){return !resumed||picker||ownView(screen);}
            public float kmh(){Telemetry.Sample v=DATA.sample(7,SystemClock.elapsedRealtime());return v.valid?Telemetry.displayValue(7,v.value):Float.NaN;}
            public String driving(){long t=SystemClock.elapsedRealtime();Telemetry.Sample v=DATA.sample(7,t);char l=DATA.lever(t);return (v.valid?Math.round(v.value)+" km/h ":"no speed ")+(l==0?"-":String.valueOf(l));}
            public void say(String text){VehicleDash.say(text);}
            public void released(){rear=null;renderer.rearOpen=false;invalidate();if(com.veloster.dashboard.RearPip.KEY.pressed()!=0)post(rearTry);else if(!com.veloster.dashboard.RearPip.waits())rearBack();}
            public char lever(){return DATA.lever(SystemClock.elapsedRealtime());}
            public void again(){if(rear==null&&!com.veloster.dashboard.RearPip.busy()&&HeaderTabs.rearOn&&activity.hasWindowFocus()&&!covered())rearOpen(com.veloster.dashboard.RearPip.AGAIN);else over();}
            public void over(){if(rear==null)rearBack();}};
    /** The back key: true when it left 내 차 / 네온 드라이브 or closed the open settings (the activity stays), false to let it go back as usual. */
    public static boolean closeSettings(Activity a){VehicleDash d=current.get();if(d==null||d.activity!=a)return false;
        if(d.overlayUp()){d.exitOverlay.run();return true;}
        if(!(d.picker&&d.editing))return false;if(d.realOpen()){d.floatReal.cancel();d.floatEdit=-1;d.invalidate();return true;}   // 실제 크기로 보기: back to the 플로팅 page
        d.closeSettingsNow();return true;}
    // ---- 내 차 (com.veloster.car3d) and 네온 드라이브 (com.veloster.neondrive): their own views over the whole dashboard, like
    // upstream's; fed from DATA (PdSignals). Their back button or the back key returns to the screen before. ----
    private com.veloster.car3d.CarPage carPage;private com.veloster.neondrive.NeonDrivePage neonPage;
    private com.veloster.neondrive.PdSignals pdSignals;
    private int overlayBack=ClusterPicker.OVERVIEW,shownScreen=-1;
    private static boolean ownView(int s){return s==ClusterPicker.CAR3D||s==ClusterPicker.NEON_DRIVE;}
    private boolean overlayUp(){return carPage!=null&&carPage.view().getParent()!=null||neonPage!=null&&neonPage.view().getParent()!=null;}
    private final Runnable exitOverlay=new Runnable(){public void run(){screen=overlayBack==screen||ownView(overlayBack)?ClusterPicker.OVERVIEW:overlayBack;showCluster();invalidate();}};
    /** Shows the current screen's own view while the dashboard is up and in front, and takes the other one away. */
    private void syncOverlay(){
        boolean up=resumed&&getVisibility()==VISIBLE;
        try{
            if(pdSignals==null)pdSignals=new com.veloster.neondrive.PdSignals(DATA);
            // 네온 드라이브 shows the header strip through a gap (NeonView): its list and gear open here, so the page goes down
            // while the list or the settings are open and comes back when they close (run: pickerSynced).
            // 내 차 too (2026-12-06): the list or the gear from its header strip opened behind the 3D view; it is let go and built again.
            boolean car=up&&screen==ClusterPicker.CAR3D&&!picker,neon=up&&screen==ClusterPicker.NEON_DRIVE&&!picker;
            if(car&&carPage==null)carPage=new com.veloster.car3d.CarPage(activity,pdSignals,exitOverlay);
            if(neon&&neonPage==null)neonPage=new com.veloster.neondrive.NeonDrivePage(activity,pdSignals,exitOverlay,mediaState);   // the dashboard's now-playing state: the playing track shows at once
            // A page whose screen was left is let go (upstream db3dc11): detached, 내 차's GL thread ends and its context, mesh,
            // lamp atlas and backdrops (~10 MB) go; 네온 드라이브's baked scenery and sprites too. The next visit builds it again.
            // Out of sight (!up) the pages stay for the return, until trimStandalone.
            // Paused (not stopped) on 내 차, its view stays attached (upstream a51301e1): a singleTop relaunch pauses and resumes in
            // one frame, and a SurfaceView taken off and put back in that frame races the 4.2 renderer; stopStandalone takes it off.
            boolean keepCar=!resumed&&screen==ClusterPicker.CAR3D&&carPage!=null&&carPage.view().getParent()!=null;
            if(carPage!=null){if(!car)carPage.stop();overlay(carPage.view(),car||keepCar);if(car)carPage.start();else if(up)carPage=null;}
            if(neonPage!=null){if(!neon)neonPage.stop();overlay(neonPage.view(),neon);if(neon)neonPage.start();else if(up&&screen!=ClusterPicker.NEON_DRIVE)neonPage=null;}
        }catch(RuntimeException e){com.veloster.diagnostics.ErrorLog.record("own_view_page",e);android.util.Log.e("VehicleDash","screen "+screen+" unavailable",e);}
    }
    private final Runnable syncLater=new Runnable(){public void run(){syncOverlay();}};
    private void overlay(View v,boolean on){
        if(!on){if(v.getParent()!=null)((ViewGroup)v.getParent()).removeView(v);return;}
        if(v.getParent()==null)((FrameLayout)activity.findViewById(android.R.id.content)).addView(v,new FrameLayout.LayoutParams(-1,-1));
        v.bringToFront();
    }
    /** 벨로스터 3D 모델 (ModelPack): this app's folder, and the USB sticks and the storage it may lie on. */
    public static void modelPack(android.content.Context c){
        java.util.List<java.io.File> l=new java.util.ArrayList<java.io.File>();for(String r:SettingsBackup.USB_ROOTS)l.add(new java.io.File(r));
        try{l.add(android.os.Environment.getExternalStorageDirectory());}catch(RuntimeException e){/* no storage */}
        ModelPack.use(c.getFilesDir(),l.toArray(new java.io.File[0]));}
    /** The G sensor for 내 차: {longitudinal (+ accelerating), lateral} in g, NaN when not received. */
    public static float[] gSensor(){long now=SystemClock.elapsedRealtime();Telemetry.Sample x=DATA.sample(11,now),y=DATA.sample(12,now);
        return new float[]{y.valid?y.value:Float.NaN,x.valid?x.value:Float.NaN};}
    /** 플로팅 pane: the cell whose chooser is open (-1 none), the cell shown on the right, and the chooser's pick. */
    private int floatEdit=-1,floatSel,floatEditSig=-1,floatEditGraph,floatEditTab;
    private final HeaderTabs header=renderer.header();
    private final LapTimer lap=new LapTimer();
    private boolean lapHeld;   // the hold already acted; the finger's release is not a tap
    private long introStart;
    private float downX,downY;
    /** The choice cell (SettingsLayout.segHit) both ends of the tap are on, or -1. */
    /** A synthesizer setting: shown, heard and (e) saved. */
    private void synthPut(SoundSettings.Row r,int x,SharedPreferences.Editor e){
        int[] v=SynthSet.vals.clone();v[r.at]=r.clamp(x);SynthSet.vals=v;if(sound!=null)sound.synth=v;if(e!=null)e.putInt(r.key,v[r.at]);}
    // ---- 설정 → 엔진 사운드 (SoundPane's cells) ----
    private SoundPane.Cell[] soundCells(){renderer.setSound(soundOn,soundRoute,soundEngine,soundExhaust,soundVals);return SoundPane.cells(SynthSet.vals,soundEngine);}   // the renderer reads the same values as this tap
    private boolean soundPane(){return picker&&editing&&pickSlot<0&&SettingsLayout.spick<0&&floatEdit<0&&settingsCat==SettingsLayout.SOUND&&SettingsLayout.ENGINE_SOUND;}
    private void soundOpen(){SettingsLayout.soundMyCar=EngineSound.myCarThere();SoundPane.open(soundEngine);}
    /** The engine sound as it is wanted now (kind, engine, output changed, or a preview began or ended). */
    private void soundPlay(){if(sound!=null)sound.play(soundWanted()?soundRoute:-1);}
    /** Cell c set to x (as PitRenderer.soundAt gives it): heard at once, saved with e (null: not yet, a finger on the bar). Only its own
     *  key is written, so an engine or a value this version shows otherwise stays as saved. */
    private void soundPut(SoundPane.Cell c,int x,SharedPreferences.Editor e){
        SoundSettings.Row q=SettingsLayout.synth(SettingsLayout.SOUND,c.row);
        if(q!=null){synthPut(q,x,e);return;}
        switch(c.row){
            case SettingsLayout.SOUND_ON:soundOn=x>0;SettingsLayout.floatSound=x==2;if(e!=null)e.putBoolean("engine_sound",soundOn).putBoolean("float_sound",SettingsLayout.floatSound);break;   // 끔 · 계기판 · 항상, like 변속 알림음
            case SettingsLayout.SOUND_PLACE:EngineSound.place=SettingsLayout.SOUND_PLACE_VALUES[x];if(e!=null)e.putInt("engine_sound_place",EngineSound.place);sound.play(-1);break;   // read when the thread starts (this, 양보, 반응 속도): restarted by soundPlay
            case SettingsLayout.SOUND_YIELD:EngineSound.yieldMode=x;if(e!=null)e.putInt("engine_sound_yield",x);sound.play(-1);break;
            case SettingsLayout.SOUND_FAST:EngineSound.fast=x==1;if(e!=null)e.putBoolean("engine_sound_fast",EngineSound.fast);sound.play(-1);break;
            case SettingsLayout.SOUND_BOOST:EngineSound.boostLevel=x;if(e!=null)e.putInt("engine_sound_boost",x);break;
            case SettingsLayout.SOUND_ROUTE:soundRoute=x;if(e!=null)e.putInt("engine_sound_route",x);break;
            case SettingsLayout.SOUND_EXHAUST:soundExhaust=Math.min(x,EngineSynth.exhausts()-1);if(e!=null)e.putInt("engine_sound_exhaust",soundExhaust);break;
            case SettingsLayout.SOUND_LOUD:EngineSound.loud=x==1;if(e!=null)e.putBoolean("engine_sound_loud",EngineSound.loud);break;
            case SettingsLayout.SOUND_LAUNCH:EngineSound.launch=x==1;if(e!=null)e.putBoolean(SoundSettings.LAUNCH,EngineSound.launch);break;
            case SettingsLayout.SOUND_BASS:EngineSound.toneCut=SettingsLayout.BASS_HZ[x];EngineSound.bass=0;if(e!=null)e.putInt("engine_sound_hpf",SettingsLayout.BASS_HZ[x]).putInt("engine_sound_bass",0);break;   // the hidden 저음 더 moved the cut itself: off, so the step is what plays
            default:if(c.row<SettingsLayout.SOUND_VOLUME||c.row>SettingsLayout.SOUND_STEP_LAST)return;
                int k=c.row-SettingsLayout.SOUND_VOLUME;soundVals[k]=x;if(e!=null)e.putInt(SOUND_KEYS[k],x);}
        applySound();
    }
    /** A tap on the pane, both ends on cell c's part. */
    private void soundTap(SoundPane.Cell c,int part,SharedPreferences.Editor e){
        if(part<0||c.type!=SoundPane.LISTEN&&renderer.soundOff(c)!=null)return;
        int now=renderer.soundAt(c);
        switch(c.type){
            case SoundPane.TAB:SoundPane.go(c.k);return;
            case SoundPane.CHIP:SoundPane.fam=c.kind;return;   // a look: nothing changes
            case SoundPane.TILE:   // the family and its engine at once; 끔 stays 끔
                if(c.kind==SynthSet.OLD){soundEngine=c.k;e.putInt("engine_sound_engine",c.k);}else synthPut(SynthSet.engine(c.kind),c.k,e);
                if(SettingsLayout.soundKind()!=c.kind)synthPut(SynthSet.KIND,c.kind,e);
                applySound();break;
            case SoundPane.WIDE:case SoundPane.CARD:if(part!=now)soundPut(c,part,e);break;
            case SoundPane.SWITCH:soundPut(c,1-now,e);break;
            case SoundPane.CYCLE:soundPut(c,(now+1)%SettingsLayout.SOUND_ROUTES.length,e);break;
            case SoundPane.SLIDE:case SoundPane.STEP:{if(part!=SoundPane.MINUS&&part!=SoundPane.PLUS)return;   // the bar: slideTouch
                int x=c.stepped(now,part);   // 저음 between two steps (a Hz by TEST set): the next one over or under it
                if(c.row==SettingsLayout.SOUND_BASS)x=SettingsLayout.bassIndex(SettingsLayout.bassStep((int)EngineSound.toneCut,part==SoundPane.MINUS?1:2));
                soundPut(c,x,e);break;}
            case SoundPane.RESET:soundResetAsk();return;
            case SoundPane.LISTEN:revTap();return;}
        soundPlay();
    }
    /** 기본값으로: asks first, since a tap cannot be taken back; the family's shared sliders are named. */
    private void soundResetAsk(){
        final int kind=SettingsLayout.soundKind();
        String who=kind==SynthSet.A?UiText.t(SynthSet.engine(kind).names[SynthSet.vals[SynthSet.ENGINE_A.at]]):UiText.t(SettingsLayout.SYNTHS?SynthSet.KINDS[kind]:"엔진 사운드");
        new Win(activity).setTitle(who+" · "+UiText.t("기본값으로"))
            .setMessage(UiText.t(kind==SynthSet.A?"이 엔진의 슬라이더 · 회전수 · 저음":kind==SynthSet.B?"트랙 엔진 공용 조절 값 · 이 엔진만의 조절 값":SettingsLayout.SYNTHS?"기존 엔진이 모두 같이 쓰는 조절 값":"모든 엔진이 같이 쓰는 조절 값"))
            .setPositiveButton(UiText.t("기본값으로"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                if(SettingsLayout.soundKind()!=kind)return;   // changed meanwhile (the phone)
                SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();
                if(kind==SynthSet.OLD){   // every shared one, also those this engine does not use; not 크기 and 지연 보정
                    for(int r=SettingsLayout.SOUND_MIX;r<=SettingsLayout.SOUND_STEP_LAST;r++)if(r!=SettingsLayout.SOUND_LEAD){int k=r-SettingsLayout.SOUND_VOLUME;soundVals[k]=SettingsLayout.SOUND_DEFAULT[k];e.putInt(SOUND_KEYS[k],soundVals[k]);}
                    soundExhaust=0;EngineSound.loud=true;EngineSound.launch=false;EngineSound.toneCut=SettingsLayout.BASS_DEFAULT;EngineSound.bass=0;
                    e.putInt("engine_sound_exhaust",0).putBoolean(SoundSettings.LAUNCH,false).putBoolean("engine_sound_loud",true).putInt("engine_sound_hpf",SettingsLayout.BASS_DEFAULT).putInt("engine_sound_bass",0);applySound();}
                else for(SoundSettings.Row q:SynthSet.resets(SynthSet.vals))synthPut(q,q.def,e);
                e.apply();soundPlay();invalidate();}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    /** 미리듣기: on while the car stands still (with 엔진 사운드 off too; nothing is saved), again: off. */
    private void revTap(){
        if(RevPreview.held){revStop();return;}
        String no=CarOutlet.phoneSounds()?"폰 소리 중":!revStill()?"정차 중에만":null;
        if(no!=null){renderer.revNote=no;renderer.revNoteUntil=SystemClock.elapsedRealtime()+2500;postDelayed(new Runnable(){public void run(){invalidate();}},2600);return;}
        renderer.revNote=null;RevPreview.held=true;soundPlay();invalidate();}
    private static boolean revStill(){long now=SystemClock.elapsedRealtime();Telemetry.Sample v=DATA.sample(7,now);return RevPreview.still(v.valid,v.age(now),v.value);}
    /** Off at once; with 엔진 사운드 off (or the view gone) the sound stops here, not at the next tick. */
    private void revStop(){if(!RevPreview.held)return;RevPreview.held=false;soundPlay();invalidate();}
    /** The one rule for a running preview (each engine tick): the pane in view, the car still, the phone not playing. */
    private void revCheck(){if(RevPreview.held&&!(soundPane()&&resumed&&getVisibility()==VISIBLE&&revStill()&&!CarOutlet.phoneSounds()))revStop();}
    /** The slider under the finger (its bar), null: none; held: past 10 px sideways it follows, saved on the way up. */
    private SoundPane.Cell slide;private boolean sliding;
    private SoundPane.Cell slideAt(float x,float y){
        if(!soundPane())return null;SoundPane.Cell c=SoundPane.hit(soundCells(),x,y);
        return c!=null&&c.type==SoundPane.SLIDE&&c.part(x,y)==SoundPane.BAR&&renderer.soundOff(c)==null?c:null;}
    /** MOVE and UP of a finger that went down on a slider's bar; true: taken. A tap on the bar goes there too (its default is a mark on it). */
    private boolean slideTouch(int act,float x,float y){
        if(slide==null)return false;
        if(act==MotionEvent.ACTION_CANCEL){if(sliding)slideSave(slide);slide=null;sliding=false;return false;}
        if(!sliding&&act==MotionEvent.ACTION_MOVE){if(Math.abs(y-downY)>=16&&Math.abs(y-downY)>Math.abs(x-downX)){slide=null;return false;}   // up or down across the bar: not meant for it
            if(Math.abs(x-downX)<10)return true;sliding=true;touching=false;}
        int v=slide.barAt(x);if(v!=renderer.soundAt(slide))soundPut(slide,v,null);invalidate();
        if(act==MotionEvent.ACTION_UP){slideSave(slide);slide=null;sliding=false;touching=false;}
        return true;
    }
    private void slideSave(SoundPane.Cell c){soundCells();SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();soundPut(c,renderer.soundAt(c),e);e.apply();}
    private static void loadGearVoice(SharedPreferences p){
        GearVoice.lang=SettingsLayout.GEAR_VOICE?GearVoice.lang(p.getInt("gear_voice_lang",-1),p.getBoolean("gear_voice",false)):GearVoice.OFF;GearVoice.gears=p.getBoolean("gear_voice_gears",false);}
    /** Item i of list t (SettingsLayout.spick): chosen, and played once, from the sheet or by ‹ ›. */
    private void pickSound(int t,int i,SharedPreferences.Editor e){
        if(t==SettingsLayout.SPK_SCOPE){downScope=i;e.putInt("downshift_scope",downScope);}
        else if(t==SettingsLayout.SPK_BEEP){beepSound=i;e.putInt("shift_beep_sound",beepSound);beep.play(mixPath(this),beepSound,beepVol/100f);}
        else if(t==SettingsLayout.SPK_CRUISE){PitRenderer.cruiseMark=i;e.putInt("cruise_mark",i);}
        else if(t==SettingsLayout.SPK_LANE){   // 차로 보조 해제음: each touch is its sample, 음량 too
            if(i==SettingsLayout.LANE_QUIETER||i==SettingsLayout.LANE_LOUDER){if(LaneOff.sound==0)return;
                LaneOff.vol=LaneOff.cleanVol(LaneOff.vol+(i==SettingsLayout.LANE_LOUDER?LaneOff.VOL_STEP:-LaneOff.VOL_STEP));e.putInt("lane_off_vol",LaneOff.vol);}
            else if(i==SettingsLayout.LANE_BESIDE){if(LaneOff.sound==0)return;LaneOff.beside=!LaneOff.beside;e.putBoolean("lane_off_beside",LaneOff.beside);}
            else{LaneOff.sound=i;e.putInt("lane_off_sound",LaneOff.saved(i));}
            if(LaneOff.sound>0)beep.playChime(mixPath(this),LaneOff.FIRST+LaneOff.sound-1,LaneOff.vol/100f,LaneOff.beside);}
        else if(t==SettingsLayout.SPK_GEAR){int w=GearVoice.D;   // 기어 음성: a sample of the language, or of a gear
            if(i<SettingsLayout.GEAR_LANGS.length){GearVoice.lang=i;e.putInt("gear_voice_lang",i).remove("gear_voice");}
            else{if(GearVoice.lang==GearVoice.OFF)return;GearVoice.gears=!GearVoice.gears;e.putBoolean("gear_voice_gears",GearVoice.gears);if(!GearVoice.gears)return;w=GearVoice.M+2;}
            if(GearVoice.lang!=GearVoice.OFF)beep.playGear(mixPath(this),GearVoice.lang,w,SettingsLayout.fxVol/100f);}
        else if(t==SettingsLayout.SPK_CHIME){SpeedChime.sound=i;e.putInt("speed_chime_sound",i);beep.playChime(mixPath(this),i,SettingsLayout.fxVol/100f);}
        else{int dk=t-SettingsLayout.SPK_DOWN1;downSounds[dk]=i-1;e.putInt("downshift_sound_"+(dk+1),downSounds[dk]);   // 0 is 끔
            if(downSounds[dk]>=0)beep.play(mixPath(this),downSounds[dk],beepVol/100f);}
    }
    /** ‹ › (z 1, 2) steps list t round and round, the name between (3) opens it. */
    private void soundCell(int t,int z,SharedPreferences.Editor e){
        if(z==3){SettingsLayout.spick=t;return;}
        int n=SettingsLayout.spickCount(t),at=t==SettingsLayout.SPK_SCOPE?downScope:t==SettingsLayout.SPK_BEEP?beepSound:t==SettingsLayout.SPK_CHIME?SpeedChime.sound:downSounds[t-SettingsLayout.SPK_DOWN1]+1;
        pickSound(t,(at+(z==1?n-1:1))%n,e);
    }
    /** As segTap, in a cell whose right end is r, with choices w wide. */
    private int segTap(float r,float x,int n,float w){int k=SettingsLayout.segHit(r,x,n,w);return k==SettingsLayout.segHit(r,downX,n,w)?k:-1;}
    private int segTap(float x,int n){int k=SettingsLayout.segHit(x,n);return k==SettingsLayout.segHit(downX,n)?k:-1;}
    private long lastDiagnostic,lastFullDiagnostic;
    /** Frame cost since the last diagnostics line (logcat VehicleDash every 5 s), to judge the heavier layouts on the car. */
    private long drawNs,drawMaxNs;
    /** A frame's drawing cost in ms, smoothed over about ten frames; 25 (the heaviest pages on the car) until measured. */
    private float drawCost=25;private boolean switched;   // switched: a new screen's first frame is not counted in drawCost
    /** How long to wait for the next frame of a live page: up to FRAME_SHARE of the time goes into drawing, so a light
     *  page gets up to 30 frames a second and a heavy one keeps the pace it had (`most`: 50 or 100 ms). The pages were
     *  drawn 10 or 20 times a second whatever they cost, which shows as stutter on a needle. */
    static final float FRAME_SHARE=.25f;
    private long pace(long most){return Math.max(33,Math.min(most,(long)(drawCost/FRAME_SHARE)));}
    // ---- 새 값 올 때 그리기 (speed_draw 12-20, the phone's Board.busy rule on the car): on a screen of values only, run()'s frame
    // is skipped when it would draw the same picture: no new state since the last frame, no needle or bar gliding, no colour fade,
    // no shift flash. A new state then draws at once (dataWake, engineMain) instead of at the next tick; a frame at least every
    // IDLE_MS still comes (the clock, a value getting old). The pace stays the ceiling: never more frames than before.
    static final long IDLE_MS=500;
    /** The screens drawn from the values alone (their blinks run on the shift cue or the turn lamps, which come with new
     *  states): 전체 조망 · 게이지 · F1 · 퍼포먼스 · 레이스 · 기록 · 쇼 · 클래식 · 레트로 · 랠리 · 80년대 · 야간 · 엔진 · 람다 · RPM · 아날로그 ·
     *  정비 · 출력·토크 · 파워트레인 · 트리플 게이지. While a clock runs on one of them (clockRuns) it draws every tick.
     *  Screens with motion of their own (8비트, 아케이드, 워프, 신스웨이브, 카세트, 드래그, 서킷, 네온, 그래프, 부스트's graph, trails)
     *  draw every tick as before. */
    static final long VALUES_ONLY=1L<<ClusterPicker.OVERVIEW|1L<<ClusterPicker.GAUGES|1L<<ClusterPicker.F1|1L<<4|1L<<5|1L<<6|1L<<7|1L<<ClusterPicker.CLASSIC|1L<<9|1L<<10|1L<<12
        |1L<<ClusterPicker.NIGHT|1L<<19|1L<<ClusterPicker.MANUAL|1L<<ClusterPicker.TACHO|1L<<ClusterPicker.ANALOG|1L<<ClusterPicker.MAINT|1L<<ClusterPicker.POWER|1L<<ClusterPicker.TRAIN|1L<<ClusterPicker.TRIPLE;
    /** The screen shown counts by itself: 퍼포먼스's lap timer, a run timed on 기록, the blinking dot of a recording on 출력·토크. */
    private boolean clockRuns(){DriveStats d=CarEngine.stats;
        return screen==4?lap.state()==LapTimer.RUNNING:screen==6?d.running[0]||d.running[1]||d.running[2]||d.brakeRunning||d.quarterRunning
            :screen==ClusterPicker.POWER&&(PowerCurve.shared().recording()||VirtualDyno.pulling);}
    private boolean clocked;
    /** Off while /sdcard/i30pd_alwaysdraw exists (looked at when the car data starts): every tick draws, to compare in the car. */
    static volatile boolean dataFrames=true;
    private long drawnLook,drawnAt;private boolean asleep;
    /** True when run()'s frame now would show what the last one did (see VALUES_ONLY). */
    private boolean sameFrame(long now){
        if(!dataFrames||picker||graphs||screen<0||screen>=64||(VALUES_ONLY>>>screen&1)==0)return false;
        boolean was=clocked;clocked=clockRuns();if(was||clocked)return false;   // was: the frame that shows where it stopped
        CarEngine.CarState st=CarEngine.state;
        return st!=null&&st.look==drawnLook&&now-drawnAt<IDLE_MS&&!Glide.anyMoving(now)&&!fade.running(now)&&!GearRpm.fading(now)
            &&!(st.cue!=null&&st.cue.shift)&&PitRenderer.laneSides(st,now)==renderer.sidesDrawn&&!renderer.entering()&&!header.flinging()&&!touching&&!(introStart>0&&now-introStart<1500)&&!mediaState.notice(now)&&(PitRenderer.maintBanner==null||PitRenderer.maintBannerUntil!=0&&now>=PitRenderer.maintBannerUntil);
    }
    /** engineMain, a new state: a sleeping screen (its last tick skipped) draws it now. */
    private void dataWake(){CarEngine.CarState st=CarEngine.state;if(asleep&&st!=null&&st.look!=drawnLook&&getVisibility()==VISIBLE){asleep=false;removeCallbacks(this);run();}}
    // ---- in step with the display (VsyncPace): the frame run() asked for tells when the next run is, if the wait is a whole number
    // of refreshes. Off while /sdcard/i30pd_novsync exists (looked at when the car data starts): the plain timer, to compare in the car.
    private static volatile boolean vsyncOn=true;private double vsyncMs;private final VsyncPace vsync=new VsyncPace();
    private int aimSteps;private boolean aimPosted;
    private final android.view.Choreographer.FrameCallback aim=new android.view.Choreographer.FrameCallback(){public void doFrame(long ns){
        aimPosted=false;vsync.frame(ns/1e6,vsyncMs);int k=aimSteps;aimSteps=0;
        if(k>0){removeCallbacks(VehicleDash.this);postDelayed(VehicleDash.this,Math.max(0,VsyncPace.at(ns/1e6,k,vsyncMs)-SystemClock.uptimeMillis()));}}};
    private int drawFrames;
    private float lastFrameMs;   // the last frame alone (drawCost is smoothed): CarEngine.afterFrame
    private String drawStats(){
        String s=drawFrames==0?"":String.format(java.util.Locale.US," draw avg %.1f max %.1f ms over %d frames (page %d%s)",drawNs/1e6/drawFrames,drawMaxNs/1e6,drawFrames,page,symmetric?"":", tab")+vsync.take()+(symmetric?CarAudioCluster.logTag(page):"");
        drawNs=drawMaxNs=0;drawFrames=0;return s;
    }
    private long lastPolicyCheck;
    private boolean resumed,standaloneStopped;   // stopped: hidden, onDraw draws nothing (from upstream 1c53f192)
    private long entryRequestUntil;
    private static volatile int shiftTarget;private int redline;   // static: one copy for the engine tick, view or not
    /** Virtual engine sound (settings 사운드): on/off, EngineSound route, engine and exhaust, and the − / + values
     *  (SettingsLayout.SOUND_VOLUME on: volume, pop rate, turbo whistle, blow-off in %, latency compensation in ms). */
    private boolean soundOn;private static int soundRoute;private int soundEngine,soundExhaust;
    private final int[] soundVals=SettingsLayout.SOUND_DEFAULT.clone();
    private static final String[] SOUND_KEYS=SoundSettings.SOUND_KEYS;
    /** The − / + value of a 사운드 row (SettingsLayout.SOUND_VOLUME..SOUND_LEAD). */
    private int soundVal(int row){return soundVals[row-SettingsLayout.SOUND_VOLUME];}
    private EngineSound sound;
    /** Optional shift beep (설정 → RPM → 변속 알림음, off by default). */
    // the shift beep and downshift settings: static, one copy (the view and loadFloat read them; the engine tick uses them)
    private static final int[] downSounds=SettingsLayout.DOWN_DEFAULT.clone();private static int downScope;
    private ShiftBeep beep;private static boolean beepOn;private static int beepSound;private static int beepVol=70;
    private static MaintItems.Store regenStore;   // Telemetry.dpfRegenKeep's: a float in pit_vehicle_ui
    private static MaintItems.Store regenStore(final SharedPreferences p){
        if(regenStore==null)regenStore=new MaintItems.Store(){public String get(String k){try{return String.valueOf(p.getFloat(k,Float.NaN));}catch(ClassCastException e){return "";}}   // incompatible: count from the next regeneration
            public void put(String k,String v){p.edit().putFloat(k,Float.parseFloat(v)).apply();}};
        return regenStore;}
    private static final java.util.concurrent.atomic.AtomicBoolean mediaPending=new java.util.concurrent.atomic.AtomicBoolean();
    private boolean blocked;
    private boolean standalone;
    private final Runnable editHold=new Runnable(){public void run(){
        if((gauges||graphs)&&touching&&!blocked&&!picker&&getVisibility()==VISIBLE){
            int slot=graphs?graphLayout.hit(downX,downY):gaugeEditor.hit(downX,downY);
            if(slot>=0){touching=false;if(graphs)graphEditor.edit(slot,DATA.profile());else gaugeEditor.edit(slot,DATA.profile());}
        }
    }};
    /** Which hold-to-edit tile set (Tiles) the current screen has, or -1. */
    private int tileLayout(){
        if(cluster)return media?-1:Tiles.F1;   // the album view draws no tiles
        if(!symmetric)return -1;
        return page==PitRenderer.PAGE_RACE?Tiles.RACE:page==PitRenderer.PAGE_CLASSIC?Tiles.CLASSIC:page==PitRenderer.PAGE_RETRO?Tiles.RETRO:page==ClusterPicker.page(ClusterPicker.TRIPLE)?Tiles.TRIPLE:-1;
    }
    private TilePicker tilePicker;
    /** Hold a tile: pick what it shows from the grouped list, or put its default back; kept per layout and tile. */
    private final Runnable tileHold=new Runnable(){public void run(){
        final int l=tileLayout(),i=l<0?-1:Tiles.hit(l,downX,downY);
        if(i<0||!touching||blocked||picker||getVisibility()!=VISIBLE)return;
        touching=false;int cur=Tiles.signal(l,i,DATA.profile());
        String title=UiText.t("표시 항목")+" · "+UiText.t(Tiles.label(cur));
        TilePicker.Pick pick=new TilePicker.Pick(){public void pick(int sig){
            Tiles.picked[l][i]=sig;activity.getSharedPreferences("pit_vehicle_ui",0).edit().putInt(Tiles.key(l,i),sig).apply();invalidate();}};
        if(l==Tiles.TRIPLE)tilePicker.dials(title,DATA.profile(),cur,pick);else tilePicker.open(title,DATA.profile(),true,true,cur,pick);
    }};
    /** Lap card on the performance page (PerformanceRenderer.LAP_*). */
    private boolean onLap(float x,float y){return symmetric&&page==PitRenderer.PAGE_PERFORMANCE&&x>=PerformanceRenderer.LAP_L&&x<=PerformanceRenderer.LAP_R&&y>=PerformanceRenderer.LAP_T&&y<=PerformanceRenderer.LAP_B;}
    private final Runnable lapHold=new Runnable(){public void run(){
        if(touching&&!blocked&&getVisibility()==VISIBLE&&onLap(downX,downY)&&lap.hold(SystemClock.elapsedRealtime())){lapHeld=true;invalidate();}
    }};
    /** 전체 조망 편집 (owner 12-13): hold any card 0.6 s (출력 · 토크 too since 12-14: its MAX chip is in the edit); the card held drags on at once. */
    private final Runnable ovHold=new Runnable(){public void run(){
        if(touching&&!blocked&&!picker&&getVisibility()==VISIBLE&&renderer.overviewShown()&&overviewLayout.hit(downX,downY)>=0){
            touching=false;renderer.ovEdit=true;ovDragSig=overviewLayout.hit(downX,downY);ovMoved=false;ovFresh=true;ovOver=ovDragSig;invalidate();}
    }};
    private int ovDragSig=-1,ovOver=-1;private boolean ovMoved,ovFresh;
    /** The 화면 list before the last 사용 / 미사용 chip (its 되돌리기). */
    private int[] undoOrder;private long undoHidden;private int undoFav;
    /** While 편집 is on every touch is the editor's: 끌기 (order), the chips (hide, size), a tap on a card (its 1 x 1 style), the
     *  bar (항목 · 기본값 · 완료) and the 항목 list. Each change is saved at once (pit_vehicle_ui overview_items: synced with the phone). */
    private boolean ovTouch(MotionEvent e,float x,float y){
        if(!renderer.overviewShown()||blocked){ovEnd();return false;}
        OverviewLayout o=overviewLayout;int act=e.getActionMasked();
        if(act==MotionEvent.ACTION_DOWN){downX=x;downY=y;ovMoved=false;ovFresh=false;ovDragSig=-1;
            if(!renderer.ovList&&y>52){int s=o.hit(x,y);if(s>=0&&o.chip(s,x,y)==0){ovDragSig=s;ovOver=s;}}
            return true;}
        if(act==MotionEvent.ACTION_MOVE){
            if(ovDragSig>=0&&(ovMoved||Math.hypot(x-downX,y-downY)>=16)){ovMoved=true;renderer.ovDrag=ovDragSig;
                int t=o.hit(x,y),c=(int)((x-OverviewLayout.X0)/OverviewLayout.CW),r=(int)((y-OverviewLayout.Y0)/OverviewLayout.CH);
                boolean free=t<0&&x>=OverviewLayout.X0&&y>=OverviewLayout.Y0&&c<OverviewLayout.COLS&&r<OverviewLayout.ROWS&&o.free(r,c);
                int key=t>=0?t:free?-100-r*OverviewLayout.COLS-c:ovOver;   // between cards: nothing changes
                if(key!=ovOver){ovOver=key;
                    if(t>=0&&t!=ovDragSig)o.move(ovDragSig,o.index(t));
                    else if(free){int to=o.dropIndex(x,y);o.move(ovDragSig,to>o.index(ovDragSig)?to-1:to);}
                    invalidate();}}
            return true;}
        if(act==MotionEvent.ACTION_CANCEL){renderer.ovDrag=-1;ovDragSig=-1;invalidate();return true;}
        if(act!=MotionEvent.ACTION_UP)return true;
        if(ovMoved){renderer.ovDrag=-1;ovDragSig=-1;ovMoved=false;ovSave();invalidate();return true;}
        if(ovFresh){ovFresh=false;return true;}   // the hold that opened 편집
        if(Math.abs(x-downX)>=16||Math.abs(y-downY)>=16)return true;
        if(y<=52){int b=OverviewLayout.barAt(x,y);if(b==1)renderer.ovList=!renderer.ovList;else if(b==2){o.reset();ovSave();}else if(b==3)ovEnd();invalidate();return true;}
        if(renderer.ovList){int k=OverviewLayout.listAt(x,y);if(k>=0){int s=o.item(k);o.on(s,!o.on(s));ovSave();invalidate();}return true;}
        int s=o.hit(x,y);if(s<0)return true;int ch=o.chip(s,x,y);
        if(ch==OverviewLayout.CHIP_HIDE)o.on(s,false);else if(ch==OverviewLayout.CHIP_SIZE)o.size(s,o.nextSize(s));
        else if(ch==OverviewLayout.CHIP_MAX){OverviewLayout.clearMax(s);say(UiText.t("지움"));invalidate();return true;}
        else{o.cycle(s);activity.getSharedPreferences("pit_vehicle_ui",0).edit().putInt("overview_style_"+s,o.style(s)).apply();}
        ovSave();invalidate();return true;
    }
    private void ovSave(){activity.getSharedPreferences("pit_vehicle_ui",0).edit().putString(OverviewLayout.KEY,overviewLayout.save()).apply();}
    private void ovEnd(){renderer.ovEdit=false;renderer.ovList=false;renderer.ovDrag=-1;ovDragSig=-1;ovMoved=false;ovFresh=false;invalidate();}
    /** Hold the 출력·토크 screen 1 s (under its tab strip): ask whether to clear the learned curve and the best run. */
    private final Runnable powerHold=new Runnable(){public void run(){
        if(touching&&!blocked&&!picker&&getVisibility()==VISIBLE&&renderer.powerShown()&&PowerCluster.onBody(downY)){touching=false;if(renderer.powerView()==4)dynoAsk();else powerAsk();invalidate();}
    }};
    /** 곡선·기록 지우기 (the screen's hold, 설정 → 진단): the curve and the runs, not the settings. */
    /** A hold on the 휠 다이노 tab: the result on show goes. */
    private void dynoAsk(){
        final VirtualDyno.Saved sv=VirtualDyno.saved();final VirtualDyno.Result r;synchronized(sv){r=sv.list.isEmpty()?null:sv.list.get(PowerCluster.shown(sv));}
        if(r==null)return;
        new Win(activity).setTitle(UiText.t("휠 다이노 결과 지우기"))
            .setPositiveButton(UiText.t("지우기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                synchronized(sv){sv.remove(r);}PowerCluster.dynoSel=0;dynoSaved();invalidate();}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    /** 에코 요금 초기화 asks first, like 출력 · 토크 (owner 12-14). */
    private void ecoAsk(){
        new Win(activity).setTitle(UiText.t("요금 초기화"))
            .setPositiveButton(UiText.t("초기화"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                EcoCluster.reset(SystemClock.elapsedRealtime());invalidate();}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    private void powerAsk(){
        new Win(activity).setTitle(UiText.t("출력·토크 곡선·기록 지우기"))
            .setMessage(UiText.t("이 차로 배운 곡선·최고 풀가속 기록 지우기"))
            .setPositiveButton(UiText.t("지우기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                powerClear();say(UiText.t("지움"));invalidate();}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    /** Hold the 에코 fare 1 s: a new trip. */
    private final Runnable ecoHold=new Runnable(){public void run(){
        EcoCluster.holding=false;
        if(touching&&!blocked&&getVisibility()==VISIBLE&&renderer.ecoShown()&&EcoCluster.onFare(downX,downY)){touching=false;ecoAsk();invalidate();}
    }};
    /** 음악 화면 설정 (owner 12-12): 가사 싱크 held down steps on every MUSIC_REPEAT_MS after 0.45 s (길게 누르면 계속); the tap
     *  that ends a hold is not one more step. */
    private int musicDir;private boolean musicHeld;static final long MUSIC_REPEAT_MS=150;
    private final Runnable musicHold=new Runnable(){public void run(){if(musicDir==0)return;musicHeld=true;renderer.musicStep(musicDir);saveMusic();invalidate();postDelayed(this,MUSIC_REPEAT_MS);}};
    /** The 음악 screen's own settings into pit_vehicle_ui (the outlet tells the phone: CarOutlet.SYNC). */
    private void saveMusic(){if(PitRenderer.musicFullEdited())activity.getSharedPreferences("pit_vehicle_ui",0).edit().putBoolean(PitRenderer.MUSIC_FULL,MusicCluster.full).apply();   // 가사 전체 화면: the car's own, not in SYNC
        if(MusicCluster.consumeEdited())activity.getSharedPreferences("pit_vehicle_ui",0).edit().putString(LyricSync.KEY,LyricSync.save()).putInt(LyricSync.ALL_KEY,LyricSync.all()).putInt("lyric_size",MusicCluster.lyricSize).putBoolean("lyric_size_v2",true).putInt("lyric_color",AlbumColor.on?0:1).apply();}
    private void saveEco(){activity.getSharedPreferences("pit_vehicle_ui",0).edit().putBoolean("eco_coins",EcoCluster.coins).putBoolean("eco_l100",EcoCluster.l100).putBoolean("eco_vsavg",EcoCluster.vsAvg).putInt("eco_goal",EcoCluster.goal)
        .putInt("eco_grade",EcoCluster.grade).putInt("eco_price_0",EcoCluster.prices[0]).putInt("eco_price_1",EcoCluster.prices[1]).putInt("eco_price_2",EcoCluster.prices[2]).putBoolean("eco_hint_done",EcoCluster.hintDone).putBoolean("eco_coin_sound",EcoCluster.coinSound).apply();}
    /** A 에코 picture from res/raw (PNG), or null. */
    private static android.graphics.Bitmap rawBitmap(android.content.Context c,String name){
        try{int id=c.getResources().getIdentifier(name,"raw",c.getPackageName());if(id==0)return null;
            android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();o.inScaled=false;o.inPreferredConfig=android.graphics.Bitmap.Config.ARGB_8888;
            java.io.InputStream in=c.getResources().openRawResource(id);try{return android.graphics.BitmapFactory.decodeStream(in,null,o);}finally{in.close();}
        }catch(Throwable e){android.util.Log.w("VehicleDash","bitmap "+name+": "+e);return null;}
    }
    /** Hold the header clock: 24-hour ("16:52") or 12-hour ("4:52 PM"); kept. Works with the settings open too. */
    private final Runnable clockHold=new Runnable(){public void run(){
        if(touching&&!blocked&&getVisibility()==VISIBLE&&HeaderClock.hit(downX,downY)){
            touching=false;renderer.clock12=!renderer.clock12;
            activity.getSharedPreferences("pit_vehicle_ui",0).edit().putBoolean("clock_12h",renderer.clock12).apply();invalidate();
        }
    }};
    private final Runnable clusterHold=new Runnable(){public void run(){
        if(touching&&!blocked&&getVisibility()==VISIBLE&&header.onStrip(downX,downY)){
            touching=false;picker=true;editing=false;showCluster();invalidate();
        }
    }};
    /** Set the view flags for the current screen (the next shown one if it is hidden). */
    private void applyScreen(){
        screen=ClusterPicker.shown(order,screen,hidden);
        gauges=screen==ClusterPicker.GAUGES;graphs=screen==ClusterPicker.GRAPHS;cluster=screen==ClusterPicker.F1;
        symmetric=screen>ClusterPicker.F1;page=symmetric?ClusterPicker.page(screen):0;
    }
    /** NEW 표시 (NewMarks): read at start, before this start writes its own settings: an order saved means this app ran here before. */
    private void newLoad(SharedPreferences p,int[] savedOrder){
        String s=null,prev=null;try{s=p.getString(NewMarks.KEY,null);}catch(ClassCastException e){s="";}try{prev=p.getString("news_seen",null);}catch(ClassCastException e){/* unknown */}
        NewMarks.load(s,p.contains("cluster_order")||p.contains("news_seen"),prev,savedOrder,installedAt,(int)(System.currentTimeMillis()/86400000L),false);newSave.run();
        String g=null;try{g=p.getString(FirstGuide.KEY,null);}catch(ClassCastException e){g="";}   // 처음 쓰는 법: a new install waits for it, an app that ran here before does not
        String gs=FirstGuide.state(g,p.contains("cluster_order")||p.contains("news_seen"));guideWait=FirstGuide.WAIT.equals(gs);if(!gs.equals(g))p.edit().putString(FirstGuide.KEY,gs).apply();
        boolean ran=p.contains("cluster_order")||p.contains("news_seen");   // 화면 목록 묶음 | 내 순서: chosen once here, then only by the user
        try{ClusterPicker.groups=p.getBoolean(ClusterPicker.GROUPS_KEY,ClusterPicker.groupsAtStart(ran));}catch(ClassCastException e){ClusterPicker.groups=false;}
        if(!p.contains(ClusterPicker.GROUPS_KEY))p.edit().putBoolean(ClusterPicker.GROUPS_KEY,ClusterPicker.groups).apply();
    }
    private long installedAt;
    /** Posted, not in the drawing; apply() writes the file on its own thread. */
    private final Runnable newSave=new Runnable(){public void run(){if(!NewMarks.dirty)return;NewMarks.dirty=false;activity.getSharedPreferences("pit_vehicle_ui",0).edit().putString(NewMarks.KEY,NewMarks.state()).apply();}};
    /** The settings' screen list as moved (ClusterPicker.moveRow): the order, favourites and mask, the screens this car has not kept as they were. */
    private void listTo(int[] r){int[] was=order;order=ClusterPicker.orderOf(r,was);fav=ClusterPicker.favOf(r,order,was,fav);hidden=ClusterPicker.hiddenOf(r)|hidden&ClusterPicker.missing();}
    /** Until when the screen before stays over a new one whose face is still being made (faceReady), and for which screen. */
    private long heldUntil;private int heldFor;
    private void hold(){
        heldUntil=0;if(shownScreen<0||picker||ownView(shownScreen)||screen!=ClusterPicker.CARAUDIO&&screen!=ClusterPicker.CASSETTE||getWidth()<=0)return;
        Canvas b=fade.begin(getWidth(),getHeight());if(b==null)return;
        fadeOld.draw(b);heldUntil=SystemClock.elapsedRealtime()+8000;heldFor=screen;   // the page is still the one before: applyScreen comes next
    }
    private void showCluster(){
        if(screen!=shownScreen)hold();
        applyScreen();FloatPanel.screen=screen;
        if(ownView(screen)&&shownScreen!=screen&&shownScreen>=0&&!ownView(shownScreen))overlayBack=shownScreen;
        // 진입 연출 (owner 12-14, upstream PageCeremony): once, on arriving from another screen here; not under the list or the
        // settings, not on the app's return (resume, a shortcut: the same screen, or this view not yet resumed)
        if(screen!=shownScreen){if(resumed&&getVisibility()==VISIBLE&&!picker)renderer.enter(screen);else renderer.cancelEntry();}
        if(screen!=shownScreen){switched=true;CarEngine.CarState st=CarEngine.state;ObdSchedule.show(ObdSchedule.missing(st==null?null:st.samples));}   // 보이는 칸 먼저: its "—" OBD values asked next, once
        shownScreen=screen;removeCallbacks(syncLater);post(syncLater);   // not inside onDraw (a drive-mode jump changes the screen there)
        activity.getSharedPreferences("pit_vehicle_ui",0).edit().putInt("cluster_screen",screen).putInt("cluster_hidden",ClusterPicker.maskLo(hidden)).putInt("cluster_hidden_hi",ClusterPicker.maskHi(hidden)).putString("cluster_order",orderCsv(order)).apply();
    }
    private VehicleDash(Activity a) { super(a); activity=a; artwork=new ArtworkLoader(a,this);
        gaugeEditor=new GaugeEditor(a,gaugeLayout,new Runnable(){public void run(){invalidate();}});
        tilePicker=new TilePicker(a);
        recordsAttach(a);   // 기록실
        maintAttach(a);
        try{android.content.pm.PackageInfo pi=a.getPackageManager().getPackageInfo(a.getPackageName(),0);renderer.appVersion=pi.versionName;SettingsLayout.carplayTest=pi.versionName.contains("test-");
            updated=pi.firstInstallTime!=pi.lastUpdateTime;installedAt=pi.lastUpdateTime;}   // 업데이트 내역: installed over an older build, not a first install
        catch(Exception e){/* the status row shows no name */}
        {SharedPreferences tp=a.getSharedPreferences("pit_vehicle_ui",0);   // the tiles' picks (Tiles), -1 = default
         for(int l=0;l<Tiles.KEYS.length;l++)for(int i=0;i<Tiles.picked[l].length;i++)
             try{Tiles.picked[l][i]=tp.getInt(Tiles.key(l,i),-1);}catch(ClassCastException e){Tiles.picked[l][i]=-1;}}
        graphEditor=new GraphEditor(a,graphLayout,new Runnable(){public void run(){invalidate();}});
        for(int i=0;i<Telemetry.LABELS.length;i++)try{
            overviewLayout.style(i,a.getSharedPreferences("pit_vehicle_ui",0).getInt("overview_style_"+i,2));
        }catch(IllegalArgumentException e){/* Retain default for an invalid saved style. */}
        catch(ClassCastException e){/* Retain default for incompatible preferences. */}
        OverviewLayout.maxChip=true;   // the car resets its own peaks; the phone shows the car's
        try{overviewLayout.load(a.getSharedPreferences("pit_vehicle_ui",0).getString(OverviewLayout.KEY,""));}catch(ClassCastException e){overviewLayout.load("");}   // 조망 맞춤 (owner 12-13)
        // Kept as saved (0 = never set); the renderer and the -/+ buttons resolve it with the detected powertrain.
        // in try (2026-12-08): a USB import or backup can hold another type for a key never saved here, and these threw at every start
        try{shiftTarget=a.getSharedPreferences("pit_vehicle_ui",0).getInt("shift_target",0);}catch(ClassCastException e){shiftTarget=0;}
        try{redline=a.getSharedPreferences("pit_vehicle_ui",0).getInt("redline",0);}catch(ClassCastException e){redline=0;}VehicleProfile.setRedline(redline);
        coldLoad(a.getSharedPreferences("pit_vehicle_ui",0));
        try{renderer.clock12=a.getSharedPreferences("pit_vehicle_ui",0).getBoolean("clock_12h",false);}catch(ClassCastException e){/* 24-hour, as before */}
        sound=EngineSound.shared(a,DATA);beep=new ShiftBeep(a);
        try{SharedPreferences p=a.getSharedPreferences("pit_vehicle_ui",0);beepOn=p.getBoolean("shift_beep",false);SettingsLayout.floatBeep=beepOn&&p.getBoolean("float_beep",false);SettingsLayout.floatSound=p.getBoolean("engine_sound",false)&&p.getBoolean("float_sound",false);
            beepSound=Math.max(0,Math.min(SettingsLayout.BEEP_SOUNDS.length-1,p.getInt("shift_beep_sound",0)));
            beepVol=Math.max(0,Math.min(ShiftGuide.Beep.MAX_VOL,p.getInt("shift_beep_vol",70)));SettingsLayout.fxVol=Math.max(0,Math.min(200,p.getInt("fx_vol",70)));
            downScope=Math.max(0,Math.min(SettingsLayout.DOWN_SCOPES.length-1,p.getInt("downshift_scope",0)));
            for(int k=0;k<3;k++)downSounds[k]=Math.max(-1,Math.min(SettingsLayout.BEEP_SOUNDS.length-1,p.getInt("downshift_sound_"+(k+1),SettingsLayout.DOWN_DEFAULT[k])));}catch(ClassCastException e){/* off, first sound */}
        soundLoad(a.getSharedPreferences("pit_vehicle_ui",0));
        applySound();
        fonts(a);
        ShiftBeep.loadCassette(a);ClusterKit.ASSETS=a.getApplicationContext().getAssets();
        if(PitRenderer.layerDisk==null)PitRenderer.layerDisk=new ThumbDisk(new java.io.File(a.getCacheDir(),"faces"),String.valueOf(shotBuild(a)),6);   // the screens' baked faces: read at a screen's first frame, none ahead
        if(PitRenderer.thumbDisk==null){PitRenderer.thumbDisk=new ThumbDisk(new java.io.File(a.getCacheDir(),"thumbs"),String.valueOf(shotBuild(a)),6);   // 화면 list's previews; no file touched until the list opens (4-1). 6: ECO · NORMAL · SPORT, day and night
            PitRenderer.thumbWake=new Runnable(){public void run(){VehicleDash d=current.get();if(d!=null)d.postInvalidate();}};}
        try{SharedPreferences p=a.getSharedPreferences("pit_vehicle_ui",0);EcoCluster.coins=p.getBoolean("eco_coins",false);lookLoad(p);LambdaCluster.downAlways=p.getBoolean("lambda_down_always",false);EcoCluster.l100=p.getBoolean("eco_l100",false);
            EcoCluster.vsAvg=p.getBoolean("eco_vsavg",false);EcoCluster.goal=EcoCluster.goalOk(p.getInt("eco_goal",0));
            EcoCluster.grade=p.getInt("eco_grade",0)==1?1:0;
            for(int g=0;g<3;g++)EcoCluster.prices[g]=Math.max(0,Math.min(EcoCluster.PRICE_MAX,p.getInt("eco_price_"+g,0)));EcoCluster.hintDone=p.getBoolean("eco_hint_done",false);EcoCluster.coinSound=p.getBoolean("eco_coin_sound",false);}
        catch(ClassCastException e){/* defaults */}
        try{Theme.select(a.getSharedPreferences("pit_vehicle_ui",0).getString("theme","n"));}
        catch(ClassCastException e){Theme.select("n");/* Incompatible saved value: open in N. */}
        try{CarPaint.select(a.getSharedPreferences("pit_vehicle_ui",0).getString("car_paint","blue"));}
        catch(ClassCastException e){CarPaint.select("blue");}
        try{SharedPreferences p=a.getSharedPreferences("pit_vehicle_ui",0);PlatePixels.wide=p.getString(PlatePixels.WIDE_KEY,"");   // 넓은 번호판 (3D), 좁은 번호판 (pixel cars)
            if(!p.contains(PlatePixels.NARROW_KEY))p.edit().putString(PlatePixels.NARROW_KEY,PlatePixels.migrate(PlatePixels.wide)).apply();   // once: from the one plate saved before the split
            PlatePixels.narrow=p.getString(PlatePixels.NARROW_KEY,"");}
        catch(ClassCastException e){PlatePixels.wide="";PlatePixels.narrow="";}
        try{Weather.selectSky(a.getSharedPreferences("pit_vehicle_ui",0).getString("sky_8bit","auto"));}
        catch(ClassCastException e){Weather.selectSky("auto");}
        wxLoad(a.getSharedPreferences("pit_vehicle_ui",0));
        try{SharedPreferences p=a.getSharedPreferences("pit_vehicle_ui",0);modeColor=p.getBoolean("mode_color",false);PitRenderer.tbtBand=SettingsLayout.NAVI_ON&&p.getBoolean("tbt_band",true);RaceRenderer.powerLine=SettingsLayout.POWER_ON&&p.getBoolean("power_line",false);PowerBand.onBars=SettingsLayout.POWER_ON&&p.getBoolean("power_bars",false);PitRenderer.headerLogo=p.getBoolean("header_logo",false);PitRenderer.headerLogoN=p.getBoolean("header_logo_n",false);speedCalLoad(p);modeScreen=p.getBoolean("mode_screen",false);modeThemeLoad(p);
            naviOsd=SettingsLayout.NAVI_ON&&p.getBoolean("navi_osd",false);naviHud=SettingsLayout.NAVI_ON&&p.getBoolean("navi_hud",false);naviMini=p.getBoolean("navi_mini",true);naviSafety=p.getBoolean("navi_safety",true);naviMap=SettingsLayout.MAP_PACE&&p.getBoolean("navi_map_pace",false);naviAlpha=Math.max(0,Math.min(SettingsLayout.NAVI_ALPHAS.length-1,p.getInt("navi_alpha",0)));
            for(int k=0;k<modeTargets.length;k++)modeTargets[k]=ClusterPicker.validTarget(p.getInt("mode_screen_"+ClusterPicker.MODE_NAMES[k].toLowerCase(java.util.Locale.US),ClusterPicker.MODE_DEFAULT[k]));}
        catch(ClassCastException e){/* Both options off for an incompatible saved value. */}
        try{
            SharedPreferences p=a.getSharedPreferences("pit_vehicle_ui",0);
            int v=p.getInt("cluster_screen",ClusterPicker.OVERVIEW);
            screen=ClusterPicker.has(v)?v:ClusterPicker.OVERVIEW;
            hidden=ClusterPicker.valid(ClusterPicker.mask(p.getInt("cluster_hidden",0),p.getInt("cluster_hidden_hi",0)));   // two ints: screens 0-31, then 32 and up
            int[] savedOrder=parseOrder(p.getString("cluster_order",null));newLoad(p,savedOrder);int ov=p.getInt("cluster_order_v",0);
            order=ClusterPicker.validOrder(savedOrder);
            // The order is saved on every screen change, so every install has one. Before v3 a new default replaced it once;
            // v3 -> v4 (정비 30) keeps the owner's order: 정비 after 택시 (a test build's WRC 30 -> 31, which this build drops).
            if(ov<ClusterPicker.ORDER_VERSION){
                if(ov<3)order=ClusterPicker.defaultOrder();
                else{v=ClusterPicker.renumber4(v);screen=ClusterPicker.has(v)?v:ClusterPicker.OVERVIEW;hidden=ClusterPicker.valid(ClusterPicker.renumberMask4(p.getInt("cluster_hidden",0)));order=ClusterPicker.validOrder(ClusterPicker.migrateOrder4(savedOrder));
                    SharedPreferences.Editor me=p.edit();   // the drive-mode screens are screen numbers too (a test build's SPORT -> WRC goes to 원래 화면)
                    for(int k=0;k<modeTargets.length;k++){modeTargets[k]=ClusterPicker.validTarget(ClusterPicker.renumber4(modeTargets[k]));me.putInt("mode_screen_"+ClusterPicker.MODE_NAMES[k].toLowerCase(java.util.Locale.US),modeTargets[k]);}
                    me.apply();}
                p.edit().putString("cluster_order",orderCsv(order)).putInt("cluster_order_v",ClusterPicker.ORDER_VERSION).putInt("cluster_screen",screen).putInt("cluster_hidden",ClusterPicker.maskLo(hidden)).putInt("cluster_hidden_hi",ClusterPicker.maskHi(hidden)).apply();}
            // The favourites line (2026-11-28): none saved = under the 7th screen switched on, of the order as it is now; a test
            // build's count may include its WRC (ClusterPicker.favOf)
            fav=p.contains("cluster_fav")?ClusterPicker.favOf(savedOrder,p.getInt("cluster_fav",ClusterPicker.FAV_DEFAULT)):ClusterPicker.defaultFav(order,hidden);
            // A screen an update brings joins the end of the favourites once (upstream 447e5fe1), also from an install before
            // cluster_known (ClusterPicker.known).
            boolean hadKnown=p.contains("cluster_known");long known=ClusterPicker.known(hadKnown?Long.valueOf(p.getLong("cluster_known",0)):null,savedOrder);
            if((known|ClusterPicker.ALL)!=known||!hadKnown){
                int nf=ClusterPicker.joinNew(order,hidden,fav,known);
                SharedPreferences.Editor ke=p.edit().putLong("cluster_known",known|ClusterPicker.ALL);
                if(nf!=fav){fav=nf;ke.putString("cluster_order",orderCsv(order)).putInt("cluster_fav",fav);}
                ke.apply();}
        }catch(ClassCastException e){/* Open on Overview, everything shown, for an incompatible saved value. */}
        warmEco();
        applyScreen();
        setVisibility(GONE); }
    /** The saved 엔진 사운드 choices into the view (then applySound): at start, and on TEST set of a sound key. */
    private void soundLoad(SharedPreferences p){
        try{soundOn=SettingsLayout.ENGINE_SOUND&&p.getBoolean("engine_sound",false);
            SynthSet.vals=SynthSet.read(p.getAll());
            soundRoute=SettingsLayout.route(p.getInt("engine_sound_route",0));EngineSound.place=SettingsLayout.place(p.getInt("engine_sound_place",EngineSound.PLACE_AUTO));
            SettingsLayout.soundMyCar=EngineSound.myCarThere();soundEngine=SettingsLayout.engine(p.getInt("engine_sound_engine",0));
            soundExhaust=Math.max(0,Math.min(EngineSynth.exhausts()-1,p.getInt("engine_sound_exhaust",0)));EngineSound.fast=p.getBoolean("engine_sound_fast",false);
            EngineSound.yieldMode=Math.max(0,Math.min(SettingsLayout.SOUND_YIELDS.length-1,p.getInt("engine_sound_yield",0)));
            EngineSound.boostLevel=Math.max(0,Math.min(SettingsLayout.SOUND_BOOSTS.length-1,p.getInt("engine_sound_boost",0)));
            soundTrials(p);
            SpeedChime.kmh=SpeedChime.clean(p.getInt("speed_chime_kmh",0));DpfChime.on=p.getBoolean("dpf_chime",false);loadGearVoice(p);loadFloat(p);SpeedChime.sound=Math.max(0,Math.min(SpeedChime.NAMES.length-1,p.getInt("speed_chime_sound",0)));CassetteCluster.clickSound=p.getBoolean("cassette_click",true);CassetteCluster.tapeSound=p.getBoolean("tape_sound",false);DragCluster.soundEnabled=p.getBoolean("drag_sound",true);
            for(int k=0;k<soundVals.length;k++)soundVals[k]=Math.max(SettingsLayout.SOUND_MIN[k],Math.min(SettingsLayout.SOUND_MAX[k],p.getInt(SOUND_KEYS[k],SettingsLayout.SOUND_DEFAULT[k])));}
        catch(ClassCastException e){/* Sound off for an incompatible saved value. */}
    }
    /** 저음 · 음악 중 크게, and the hidden values (no menu, A/B over adb), for soundLoad and soundPrefs. */
    private static void soundTrials(SharedPreferences p){
        EngineSound.loud=p.getBoolean("engine_sound_loud",true);EngineSound.launch=p.getBoolean(SoundSettings.LAUNCH,false);
        EngineSound.ringLead=Math.max(256,Math.min(EngineSound.RING/2,p.getInt("engine_sound_lead",EngineSound.RING_AHEAD)));
        EngineSound.ringFade=Math.max(0,Math.min(40,p.getInt("engine_sound_fade",0)))*EngineSynth.RATE/1000;
        EngineSound.leadAuto=p.getBoolean("engine_sound_lead_auto",false);
        EngineSound.process=p.getInt("engine_sound_process",0)==1?1:0;
        EngineSound.stage=Math.max(0,Math.min(SourceTone.VES,p.getInt("engine_sound_stage",0)));
        EngineSound.bass=Math.max(0,Math.min(200,p.getInt("engine_sound_bass",0)))/100.0;
        EngineSound.toneCut=Math.max(0,Math.min(400,p.getInt("engine_sound_hpf",SettingsLayout.BASS_DEFAULT)));
        EngineSound.smooth=Math.max(0,Math.min(100,p.getInt("engine_sound_smooth",0)))/100.0;
        EngineSound.ring44=p.getInt("engine_sound_ring44",0)==1;
        EngineSound.lateOld=p.getInt("engine_sound_late_old",0)==1;
        EngineSound.synthRate=p.getInt("engine_sound_synth_rate",44100)<44100?22050:44100;
    }
    /** Hands the saved sound choices to the audio thread. */
    private void applySound(){
        sound.volume(soundVal(SettingsLayout.SOUND_VOLUME));sound.engineMix(soundVal(SettingsLayout.SOUND_MIX));sound.voice(soundEngine,soundExhaust);sound.synth=SynthSet.vals;
        sound.trims(soundVal(SettingsLayout.SOUND_POP),soundVal(SettingsLayout.SOUND_TURBO),soundVal(SettingsLayout.SOUND_BOV),soundVal(SettingsLayout.SOUND_LEAD));
        sound.trialFx(soundVal(SettingsLayout.SOUND_LIMITER),soundVal(SettingsLayout.SOUND_CRACK),soundVal(SettingsLayout.SOUND_BUBBLE),soundVal(SettingsLayout.SOUND_POP_LEN));
    }
    private static boolean launched;
    /** Independent APK entry: no OEM view or disappearing entry button is involved. */
    public static void attachStandalone(Activity a){
        FrameLayout parent=(FrameLayout)a.findViewById(android.R.id.content);
        VehicleDash dash=new VehicleDash(a);dash.standalone=true;dash.blocked=false;
        if(!launched){launched=true;TaxiCluster.launch();}   // 택시 미터 바로 시작: the first dashboard opening of this app start
        a.getWindow().setBackgroundDrawable(null);   // the dashboard and its pages cover the window: no full-screen fill under them each frame (upstream db3dc11)
        current=new WeakReference<VehicleDash>(dash);
        parent.addView(dash,new FrameLayout.LayoutParams(-1,-1));dash.setVisibility(VISIBLE);
        dash.backupOffer();
    }
    // ---- 업데이트 내역 (Changes, assets/changes.txt; owner 12-09): after an update the new builds' summaries once, in a small window,
    // when the dashboard is opened with the car stopped (speed 0 or P). Opened on the move: not then, the next opening. Never
    // over the floating window (this is the dashboard's view only) and nothing at boot: the asset is read on the first stopped
    // opening of this process, and for 설정 → 언어 · 단위 → 앱 버전 · 업데이트 내역 (the last five). news_seen (pit_vehicle_ui) is the newest
    // build's name when the app last looked: a first install only notes it, the same build again shows nothing.
    private boolean updated,newsArmed;private static boolean newsDone;private android.app.Dialog newsDlg;
    private java.util.List<Changes.Entry> news(){
        try{return Changes.parse(Changes.read(activity.getAssets().open(Changes.ASSET)),Changes.CAR);}
        catch(java.io.IOException e){return new java.util.ArrayList<Changes.Entry>();}
    }
    /** engineMain, the dashboard on screen: the car's first word after an opening decides; driven off with the window open, it closes. */
    private void newsTick(Telemetry.Sample[] s){
        Telemetry.Sample v=s[7],g=s[Telemetry.GEAR_SELECTOR];
        boolean speed=v!=null&&v.valid,moving=speed&&v.value>=1,park=g!=null&&g.valid&&g.value==0;
        if(newsDlg!=null&&moving){newsDlg.dismiss();newsDlg=null;}
        if(newsDlg instanceof QrReportWin)((QrReportWin)newsDlg).tick();
        if(guide!=null)guideTick(moving);
        if(!newsArmed||guide!=null||newsDlg!=null&&newsDlg.isShowing())return;   // not over a window the user opened before the car spoke (QR 신고): once it is closed
        SharedPreferences p=activity.getSharedPreferences("pit_vehicle_ui",0);
        int at=FirstGuide.at(guideWait,!guideWait||p.getBoolean(SettingsBackup.ASKED,false),speed||park,moving);
        if(at==FirstGuide.HOLD)return;   // no speed and no P yet, or the 저장해 둔 설정 question first
        newsArmed=false;if(at==FirstGuide.PASS)return;
        if(at==FirstGuide.GUIDE){guideShow();return;}   // newsDone stays false: 업데이트 내역 at the next opening
        newsDone=true;
        java.util.List<Changes.Entry> all=news();
        String seen=null;try{seen=p.getString("news_seen",null);}catch(ClassCastException e){/* a wrong type from an import: as never seen */}
        java.util.List<Changes.Entry> fresh=Changes.fresh(all,seen,updated);String top=Changes.top(all);
        if(top!=null&&!top.equals(seen))p.edit().putString("news_seen",top).apply();
        android.util.Log.i("VehicleDash","NEWS seen "+seen+", newest "+top+", "+(updated?"updated":"first install")+": "+fresh.size()+" shown");
        if(!fresh.isEmpty())newsDlg=newsShow(fresh);
    }
    /** QR 신고 (설정 → 진단): a new number each time, the one before it shown. No speed (engine off, no CAN) is not driving: it opens. In newsDlg: driving off closes it. */
    private void qrShow(){
        long t=SystemClock.uptimeMillis(),now=SystemClock.elapsedRealtime();SharedPreferences p=activity.getSharedPreferences("pit_vehicle_ui",0);
        String was=null;try{was=p.getString(QrReportPage.KEY,null);}catch(ClassCastException e){/* a wrong type: none */}
        CarEngine.CarState st=CarEngine.state;Telemetry.Sample[] s=st==null?null:st.samples;String no=com.veloster.diagnostics.Report.number();
        QrReportWin w=new QrReportWin(activity,new QrReportPage(QrReportPage.report(no,renderer.appVersion,android.os.Build.VERSION.INCREMENTAL,s,st==null?DATA.profile():st.profile,CarBtOut.connected,com.veloster.diagnostics.ErrorLog.dir()),was));
        p.edit().putString(QrReportPage.KEY,no+"|"+System.currentTimeMillis()).apply();w.show();newsDlg=w;
        android.util.Log.i("VehicleDash","QR report shown, made in "+(SystemClock.uptimeMillis()-t)+" ms");
    }
    // ---- 처음 쓰는 법 (FirstGuide, FirstGuideWin): on a new install once, before 업데이트 내역; again from 설정 → 언어 · 단위 ----
    private FirstGuideWin guide;private boolean guideWait,guideList;private static boolean guideListed;   // guideList: hidden while the screen list it opened is up
    private long guideListAt;private int guideKey,guideFace,guidePics;
    private void guideShow(){
        if(guide!=null)return;
        guide=new FirstGuideWin(activity,new FirstGuideWin.Host(){public void press(int b){guidePress(b);}});guideList=false;guideKey=guidePics=0;
        guideTick(false);guide.show();android.util.Log.i("VehicleDash","GUIDE shown");
    }
    private void guidePress(int b){
        if(guide==null)return;
        if(b==FirstGuide.SCREENS){guide.hide();guideList=true;guideListed=true;guideListAt=SystemClock.elapsedRealtime();editing=false;picker=true;showCluster();invalidate();}
        else if(b==FirstGuide.FLOAT){if(FloatPanel.shape!=FloatPanel.OFF)return;   // on: the check, not a switch
            FloatPanel.shape=FloatPanel.lastShape;FloatPanel.keepWayBack();SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();saveFloat(e);e.apply();guideTick(false);}
        else if(b==FirstGuide.PHONE)phoneAsk();
        else{guideWait=false;activity.getSharedPreferences("pit_vehicle_ui",0).edit().putString(FirstGuide.KEY,FirstGuide.DONE).apply();guideDrop();android.util.Log.i("VehicleDash","GUIDE closed");}
    }
    /** Down, not closed by the user: a new install sees it again at the next opening while stopped. */
    private void guideDrop(){if(guide!=null){guide.dismiss();guide=null;}}
    /** While it is up: down when the car drives off, back 1.5 s after its screen list closed, drawn again when a card or the look changed. */
    private void guideTick(boolean moving){
        if(moving){guideDrop();android.util.Log.i("VehicleDash","GUIDE down: moving");return;}
        long now=SystemClock.elapsedRealtime();
        if(guideList){if(picker)guideListAt=now;if(picker||!resumed||now-guideListAt<1500)return;guideList=false;guide.show();}
        FirstGuide g=guide.page;g.done[FirstGuide.SCREENS]=guideListed;g.done[FirstGuide.FLOAT]=FloatPanel.shape!=FloatPanel.OFF;g.done[FirstGuide.PHONE]=CarBtOut.connected;
        int face=(Look.S1*31+Look.accent())*31+Look.TEXT,key=face*8+(g.done[0]?1:0)+(g.done[1]?2:0)+(g.done[2]?4:0);
        if(guidePics==0||face!=guidePics&&face==guideFace){long t=SystemClock.uptimeMillis();   // a new look: once its colours stand still
            CarEngine.CarState st=CarEngine.state;g.pictures(order,fav,hidden,screen,DATA,st==null?DATA.profile():st.profile,now);guidePics=face;guideKey=~key;android.util.Log.i("VehicleDash","GUIDE pictures "+(SystemClock.uptimeMillis()-t)+" ms");}
        guideFace=face;if(key!=guideKey){guideKey=key;guide.redraw();}
    }
    /** The builds as a list (name · date, then its lines) under one 닫기. */
    private android.app.AlertDialog newsShow(java.util.List<Changes.Entry> es){
        boolean ko="ko".equals(UiText.language());float dp=activity.getResources().getDisplayMetrics().density;
        android.widget.LinearLayout list=new android.widget.LinearLayout(activity);list.setOrientation(android.widget.LinearLayout.VERTICAL);
        list.setPadding((int)(18*dp),0,(int)(18*dp),(int)(10*dp));
        for(Changes.Entry e:es){
            android.widget.TextView h=new android.widget.TextView(activity);h.setText(e.id+"  ·  "+e.date);h.setTextSize(15);h.setTextColor(0xff90a4ae);
            h.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);h.setPadding(0,(int)(12*dp),0,(int)(4*dp));list.addView(h);
            for(String l:e.lines(ko)){android.widget.TextView t=new android.widget.TextView(activity);t.setText("·  "+l);t.setTextSize(17);t.setTextColor(0xffffffff);
                t.setPadding(0,(int)(3*dp),0,(int)(3*dp));list.addView(t);}}
        android.widget.ScrollView scroll=new android.widget.ScrollView(activity);scroll.addView(list);
        return new Win(activity).setTitle(UiText.t("업데이트 내역")+" · "+renderer.appVersion).setView(scroll)
            .setPositiveButton(UiText.t("닫기"),null).show();
    }
    /** 앱 정보 · 라이선스 (AppInfo, owner 12-09): this app, the original and the fork, what the APK carries, the MIT text; scrolls. GPL 전문: its own window. */
    private android.app.AlertDialog aboutShow(){
        boolean ko="ko".equals(UiText.language());float dp=activity.getResources().getDisplayMetrics().density;
        android.widget.LinearLayout list=new android.widget.LinearLayout(activity);list.setOrientation(android.widget.LinearLayout.VERTICAL);
        list.setPadding((int)(18*dp),0,(int)(18*dp),(int)(10*dp));
        for(String[] ln:AppInfo.lines(false,ko,activity.getApplicationInfo().loadLabel(activity.getPackageManager())+" "+renderer.appVersion)){
            char k=ln[0].charAt(0);android.widget.TextView t=new android.widget.TextView(activity);t.setText(ln[1]);
            t.setTextSize(k==AppInfo.TEXT||k==AppInfo.LINK?13:k==AppInfo.DETAIL?15:16);
            t.setTextColor(k==AppInfo.HEAD||k==AppInfo.LINK?0xff90a4ae:k==AppInfo.TEXT?0xffc8d0d4:0xffffffff);
            if(k==AppInfo.HEAD||k==AppInfo.NAME)t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            t.setPadding(0,(int)((k==AppInfo.HEAD?16:k==AppInfo.NAME?10:k==AppInfo.TEXT?6:1)*dp),0,0);list.addView(t);}
        android.widget.ScrollView scroll=new android.widget.ScrollView(activity);scroll.addView(list);
        return new Win(activity).setTitle(UiText.t("앱 정보 · 라이선스")).setView(scroll).setPositiveButton(UiText.t("닫기"),null)
            .setNeutralButton(UiText.t(AppInfo.GPL_BUTTON),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){newsDlg=gplShow();}}).show();
    }
    private android.app.AlertDialog gplShow(){
        String s;try{s=AppInfo.flow(Changes.read(activity.getAssets().open(AppInfo.GPL)));}catch(java.io.IOException e){s="gnu.org/licenses/gpl-3.0.html";}
        android.widget.TextView t=new android.widget.TextView(activity);int p=(int)(18*activity.getResources().getDisplayMetrics().density);
        t.setPadding(p,0,p,p);t.setTextSize(13);t.setTextColor(0xffc8d0d4);t.setText(s);
        android.widget.ScrollView scroll=new android.widget.ScrollView(activity);scroll.addView(t);
        return new Win(activity).setTitle("GNU GPL v3").setView(scroll).setPositiveButton(UiText.t("닫기"),null).show();
    }
    // ---- 설정 백업 (SettingsBackup): a file on the head unit's storage, which 삭제 does not remove ----
    /** Texts made and written off the main thread, one after another in the order asked for: 설정 백업, the phone's records line and
     *  power curve. Below the UI thread, not in the background group (a collection waits for a thread there with the app stopped). */
    private static final java.util.concurrent.ExecutorService BEHIND=java.util.concurrent.Executors.newSingleThreadExecutor(new java.util.concurrent.ThreadFactory(){
        public Thread newThread(final Runnable r){Thread t=new Thread("behind"){public void run(){android.os.Process.setThreadPriority(5);r.run();}};t.setDaemon(true);return t;}});
    // ---- on-car profiling (the head unit is not debuggable, so `am profile` cannot reach us): a file trace.go in the
    // navi storage's i30dashboard folder starts 8 s of method tracing on the page in view; the trace lands beside it as
    // dash-<page>-<time>.trace and the trigger is removed. Checked with the 5 s status line, so it costs one stat a 5 s.
    private long traceUntil;
    private boolean traceOff;
    private void traceCheck(long now){
        try{java.io.File dir=new java.io.File(android.os.Environment.getExternalStorageDirectory(),SettingsBackup.DIR);
            if(traceUntil>0){if(now>=traceUntil){android.os.Debug.stopMethodTracing();traceUntil=0;android.util.Log.i("VehicleDash","trace stop");}return;}
            if(traceOff)return;java.io.File go=new java.io.File(dir,"trace.go");if(!go.exists())return;
            if(!go.delete()){traceOff=true;android.util.Log.w("VehicleDash","trace.go cannot be deleted: no trace this run");return;}TestFiles.pruneTraces(dir,TestFiles.KEEP_TRACES);
            String out=new java.io.File(dir,"dash-"+(symmetric?"p"+page:"tab"+page)+"-"+(System.currentTimeMillis()/1000%100000)+".trace").getPath();
            android.os.Debug.startMethodTracing(out.substring(0,out.length()-6),64<<20);traceUntil=now+8000;android.util.Log.i("VehicleDash","trace start "+out);
        }catch(Throwable t){traceUntil=0;android.util.Log.w("VehicleDash","trace",t);}
    }
    /** 설정 → 진단 → 시험 기록 지우기: the size first, then only TestFiles' list (never settings.txt, the records or vndashboard/). */
    private void clearTestFiles(){
        final java.util.List<java.io.File> files=TestFiles.list(new java.io.File(android.os.Environment.getExternalStorageDirectory(),SettingsBackup.DIR),new java.io.File(activity.getFilesDir(),"diagnostics"));
        if(files.isEmpty()){say(UiText.t("지울 시험 기록 없음"));return;}
        new Win(activity).setTitle(UiText.t("시험 기록 지우기"))
            .setMessage(files.size()+" · "+TestFiles.mb(TestFiles.size(files))+"\n\n"+UiText.t("설정·정비·주행 기록·내비 백업은 유지"))
            .setPositiveButton(UiText.t("지우기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                long freed=TestFiles.delete(files);android.util.Log.i("VehicleDash","test files deleted: "+freed+" B");
                say(UiText.t("지움")+" ("+TestFiles.mb(freed)+")");}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    private static java.io.File backupFile(){return new java.io.File(new java.io.File(android.os.Environment.getExternalStorageDirectory(),SettingsBackup.DIR),SettingsBackup.FILE);}
    /** Writes every preference file when something changed, read and written on BEHIND. Not before the restore question is
     *  settled (ASKED): a fresh install would overwrite the backup with its defaults. */
    static void backupSave(android.content.Context context){
        final android.content.Context c=context.getApplicationContext();
        if(!c.getSharedPreferences(SettingsBackup.PREFS,0).getBoolean(SettingsBackup.ASKED,false))return;
        BEHIND.execute(new Runnable(){public void run(){
            try{SettingsBackup.keep(backupFile(),new SettingsBackup.Files(){public java.util.Map<String,java.util.Map<String,?>> all(){return PrefsSnap.all(c);}});}
            catch(Exception e){android.util.Log.w("VehicleDash","settings backup not written: "+e);}
        }});
    }
    private static boolean backupRestore(android.content.Context c){
        try{java.util.Map<String,java.util.Map<String,Object>> all=SettingsBackup.values(SettingsBackup.read(backupFile()));if(all.isEmpty())return false;
            SharedPreferences ui=c.getSharedPreferences("pit_vehicle_ui",0);Object marks=ui.getAll().get(NewMarks.KEY);PrefsSnap.put(c,all);ui.edit().putString(FirstGuide.KEY,FirstGuide.DONE).commit();   // settings put back: not a first-time user
            if(!all.containsKey("pit_vehicle_ui")||!all.get("pit_vehicle_ui").containsKey(ClusterPicker.GROUPS_KEY))ui.edit().putBoolean(ClusterPicker.GROUPS_KEY,false).commit();   // a backup from before 묶음: the list its owner had
            if(marks instanceof String)ui.edit().putString(NewMarks.KEY,(String)marks).commit();   // this install's own: a new install has no NEW, old settings put back or not
            c.getSharedPreferences(SettingsBackup.PREFS,0).edit().putBoolean(SettingsBackup.ASKED,true).commit();return true;
        }catch(Exception e){android.util.Log.w("VehicleDash","settings backup not restored: "+e);return false;}
    }
    /** 넓은 번호판 (wide: the 3D 내 차 plates, any text up to 10 characters) or 좁은 번호판 (the pixel cars: only what their
     *  font draws, as wide as their plate): type it, saved in pit_vehicle_ui (so the settings backup keeps it) and shown at
     *  once; blank = "i30 PD". The 내 차 screen's 번호판 button opens the wide one. after runs on the UI thread once saved. */
    public static void plateDialog(final android.content.Context c,final boolean wide,final Runnable after){
        final android.widget.EditText in=new android.widget.EditText(c);
        in.setSingleLine(true);
        if(wide)in.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(PlatePixels.WIDE_MAX)});
        else in.setFilters(new android.text.InputFilter[]{new android.text.InputFilter(){   // drawable characters only, no wider than the plate
            public CharSequence filter(CharSequence src,int st,int en,android.text.Spanned dst,int ds,int de){
                String head=dst.subSequence(0,ds).toString(),tail=dst.subSequence(de,dst.length()).toString();StringBuilder b=new StringBuilder();
                for(int i=st;i<en;i++){char ch=src.charAt(i);if(ch!=' '&&!PlatePixels.drawable(ch))continue;
                    if(PlatePixels.width(head+b+ch+tail)>PlatePixels.COLS)break;b.append(ch);}
                return b.length()==en-st?null:b.toString();}}});
        String cur=wide?PlatePixels.wide:PlatePixels.narrow;
        in.setText(cur);in.setSelection(in.getText().length());
        in.setHint(UiText.t(wide?"예: 12가 3456 · 비우면 i30 PD":"예: I30N · 비우면 i30 PD"));
        android.app.AlertDialog.Builder d=new Win(c).setTitle(UiText.t(wide?"넓은 번호판 (3D)":"좁은 번호판 (도트 차)")).setView(in);
        if(!wide)d.setMessage(UiText.t("영문·숫자·공백·- 만 · 도트 번호판 폭까지 (숫자 5개 정도)"));
        d.setPositiveButton(UiText.t("확인"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface di,int w){
                String t=in.getText().toString().trim().replaceAll("\\s+"," ");if(wide&&t.length()>PlatePixels.WIDE_MAX)t=t.substring(0,PlatePixels.WIDE_MAX).trim();else if(!wide)t=PlatePixels.filter(t);
                c.getSharedPreferences("pit_vehicle_ui",0).edit().putString(wide?PlatePixels.WIDE_KEY:PlatePixels.NARROW_KEY,t).apply();
                if(wide)PlatePixels.wide=t;else PlatePixels.narrow=t;
                if(after!=null)after.run();}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    /** A fresh install (ASKED not set) that finds a backup asks once whether to put it back; with none there is nothing
     *  to ask. Closing the question without an answer leaves it for the next start. */
    private void backupOffer(){
        final SharedPreferences p=activity.getSharedPreferences(SettingsBackup.PREFS,0);
        if(p.getBoolean(SettingsBackup.ASKED,false))return;
        long at=0;try{java.io.File f=backupFile();if(f.isFile()&&f.length()>0)at=f.lastModified();}catch(RuntimeException e){/* no storage: nothing to ask */}
        if(at==0){p.edit().putBoolean(SettingsBackup.ASKED,true).apply();return;}
        String when=new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",java.util.Locale.US).format(new java.util.Date(at));
        new Win(activity).setTitle(UiText.t("저장해 둔 설정 있음"))
            .setMessage(String.format(UiText.t("화면 배치 · 테마 · 플로팅 창 · %s 저장"),when))
            .setPositiveButton(UiText.t("설정 되돌리기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                if(!backupRestore(activity)){say(UiText.t("저장해 둔 설정 읽기 실패"));return;}
                restartApp();
            }})
            .setNegativeButton(UiText.t("새로 시작"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                p.edit().putBoolean(SettingsBackup.ASKED,true).apply();
            }}).show();
    }
    /** The phone's settings (RemoteEdits, CarOutlet.SYNC) in place, read as the start reads them; the kept bitmaps go so
     *  every screen draws in the new look (a theme change fades, Crossfade). An unreadable value: the restart as before. */
    /** 냉간 한계 (ColdRpm): shift_cold / shift_cold_rpm in pit_vehicle_ui; a wrong type from an import keeps the default. */
    /** 날씨 (Wx): 상단 바 날씨 (header_weather) and 결빙 경고 (ice_warn), both on by default (owner 12-10); 화면 전환 효과 (screen_fx, off by default, owner 12-18). */
    static void wxLoad(SharedPreferences p){
        try{Wx.headerOn=p.getBoolean("header_weather",true);}catch(ClassCastException e){Wx.headerOn=true;}
        try{Wx.iceOn=p.getBoolean("ice_warn",true);}catch(ClassCastException e){Wx.iceOn=true;}
        try{TunnelAlert.on=p.getBoolean("tunnel_alert",true);}catch(ClassCastException e){TunnelAlert.on=true;}   // 터널 내기 알림 (item 291)
        try{PitRenderer.screenFx=p.getBoolean("screen_fx",false);}catch(ClassCastException e){PitRenderer.screenFx=false;}   // 화면 전환 효과 (owner 12-18): read with these, at start and from the phone
        try{PitRenderer.openAtStart=p.getBoolean(com.veloster.dashboard.OpenAtStart.KEY,false);}catch(ClassCastException e){PitRenderer.openAtStart=false;}   // 시동 때 계기판 열기 (owner 12-25)
        try{HeaderTabs.rearOn=SettingsLayout.REAR_VIEW&&p.getBoolean("rear_view",false);}catch(ClassCastException e){HeaderTabs.rearOn=false;}   // 후방 보기
        cruiseLoad(p);
        try{CarModel.iconPick=p.getString(CarModel.ICON_KEY,"");}catch(ClassCastException e){CarModel.iconPick="";}   // 앱 아이콘 (owner 12-25)
        try{CassetteCluster.tapeMotion=p.getBoolean("tape_motion",true);}catch(ClassCastException e){CassetteCluster.tapeMotion=true;}   // 테이프 교체 움직임 (owner 12-23)
        try{TaxiCluster.launchStart=p.getBoolean("taxi_launch",false);}catch(ClassCastException e){TaxiCluster.launchStart=false;}   // 택시 미터 바로 시작 (upstream 89edaab9)
    }
    static void cruiseLoad(SharedPreferences p){try{int v=p.getInt("cruise_mark",0);PitRenderer.cruiseMark=v<0||v>2?0:v;}catch(ClassCastException e){PitRenderer.cruiseMark=0;}}   // 상단 바의 크루즈 · 차로 (owner 12-29), 풀림 표시
    static void coldLoad(SharedPreferences p){
        try{ColdRpm.on=p.getBoolean("shift_cold",true);}catch(ClassCastException e){ColdRpm.on=true;}
        try{ColdRpm.rpm=ColdRpm.clamp(p.getInt("shift_cold_rpm",ColdRpm.DEFAULT));}catch(ClassCastException e){ColdRpm.rpm=ColdRpm.DEFAULT;}
        try{ShiftGuide.beepRpm=ShiftGuide.beepClean(p.getInt(ShiftGuide.BEEP_KEY,0));}catch(ClassCastException e){ShiftGuide.beepRpm=0;}
        dynoLoad(p);
    }
    /** 휠 다이노 (VirtualDyno): dyno_mass kg and dyno_k % (설정 → RPM, or the phone), dyno_sheet (the phone's 기준 다이노), dyno_pin (the 기준 result). */
    static void dynoLoad(SharedPreferences p){
        int m=0,k=VirtualDyno.K_DEFAULT;String sh="",pin="0";
        try{m=p.getInt("dyno_mass",m);}catch(ClassCastException e){/* default */}
        try{k=p.getInt("dyno_k",k);}catch(ClassCastException e){/* default */}
        try{sh=p.getString("dyno_sheet","");pin=p.getString("dyno_pin","0");}catch(ClassCastException e){/* default */}
        VirtualDyno.configure(m,k,sh,pin);
    }
    private void applySynced(){
        SharedPreferences p=activity.getSharedPreferences("pit_vehicle_ui",0);
        try{Theme.select(p.getString("theme","n"));CarPaint.select(p.getString("car_paint","blue"));Weather.selectSky(p.getString("sky_8bit","auto"));
            modeColor=p.getBoolean("mode_color",false);modeThemeLoad(p);PitRenderer.headerLogo=p.getBoolean("header_logo",false);wxLoad(p);
            Telemetry.setTorqueUnit(p.getInt("torque_unit",0));Telemetry.setGradeUnit(p.getInt("grade_unit",0));RpmText.set(p.getInt("rpm_step",RpmText.DEFAULT));renderer.clock12=p.getBoolean("clock_12h",false);
            shiftTarget=p.getInt("shift_target",0);redline=p.getInt("redline",0);VehicleProfile.setRedline(redline);FloatPanel.shiftTarget=shiftTarget;coldLoad(p);
            lookLoad(p);LambdaCluster.downAlways=p.getBoolean("lambda_down_always",false);
            EcoCluster.l100=p.getBoolean("eco_l100",false);EcoCluster.coins=p.getBoolean("eco_coins",false);EcoCluster.vsAvg=p.getBoolean("eco_vsavg",false);EcoCluster.goal=EcoCluster.goalOk(p.getInt("eco_goal",0));speedCalLoad(p);
            for(int i=0;i<Telemetry.LABELS.length;i++)try{overviewLayout.style(i,p.getInt("overview_style_"+i,2));}catch(IllegalArgumentException e){/* kept */}
            overviewLayout.load(p.getString(OverviewLayout.KEY,""));
            for(int l=0;l<Tiles.KEYS.length;l++)for(int i=0;i<Tiles.picked[l].length;i++)Tiles.picked[l][i]=p.getInt(Tiles.key(l,i),-1);}
        catch(ClassCastException e){restartApp();return;}
        renderer.restyle();invalidate();
    }
    /** Everything read its settings at start: a new process reads the restored ones. */
    private void restartApp(){
        com.veloster.dashboard.BootReceiver.reportWayBack(activity);   // a restored or imported floating window off: 내 앱 may need its edge button
        android.content.Intent again=activity.getPackageManager().getLaunchIntentForPackage(activity.getPackageName());
        ((android.app.AlarmManager)activity.getSystemService(android.content.Context.ALARM_SERVICE)).set(android.app.AlarmManager.ELAPSED_REALTIME,SystemClock.elapsedRealtime()+500,
            android.app.PendingIntent.getActivity(activity,0,again,android.app.PendingIntent.FLAG_CANCEL_CURRENT));
        com.veloster.dashboard.RearPip.bye();activity.finish();System.exit(0);
    }
    // ---- 설정 → 진단 → 설정 내보내기 · 가져오기 (USB): SettingsBackup.toJson / imported, one file at the stick's root ----
    /** The first mounted USB stick (listed in /proc/mounts: an unmounted /storage/usb0 is an empty folder on the system). */
    private static java.io.File usbRoot(){
        String mounts="";try{mounts=SettingsBackup.read(new java.io.File("/proc/mounts"));}catch(Exception e){/* none read: none found */}
        for(String r:SettingsBackup.USB_ROOTS)if(mounts.contains(" "+r+" ")&&new java.io.File(r).isDirectory())return new java.io.File(r);
        return null;
    }
    private java.util.Map<String,java.util.Map<String,?>> usbPrefs(){return prefFiles(activity);}
    /** The one short notice (was Android's toast, owner 12-20 remnants 6): PitRenderer's band under the header, B face, 4 s
     *  from the first frame it is drawn. Any thread. Not over a window that is open (a Win): the callers say it after theirs closes. */
    static void say(String text){
        PitRenderer.maintBanner=text;PitRenderer.bannerMaint=false;PitRenderer.maintBannerUntil=0;
        VehicleDash d=current.get();if(d!=null)d.postInvalidate();
    }
    /** One 진단 row (a ninth would make the rows too short to tap): the two ways, named, in a dialog. */
    /** 진단 → OBD로 읽기 (ObdOnly): asked once before it goes on; off at once. */
    private void obdAsk(){
        if(ObdOnly.on){obdTurn(false);return;}
        new Win(activity).setTitle(UiText.t("OBD로 읽기 · 시험")).setMessage(UiText.t("시동이 켜진 동안 엔진에 읽기 요청을 보냄 · RPM과 속도는 1~2초마다")+"\n"+UiText.t("실차 확인 전 · 답이 없을 수 있음 · 외부 진단기와 함께 쓰지 말 것"))
            .setPositiveButton(UiText.t("켜기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){obdTurn(true);}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    private void obdTurn(boolean to){ObdOnly.turn(to);activity.getSharedPreferences("pit_vehicle_ui",0).edit().putBoolean(ObdOnly.KEY,ObdOnly.on).apply();
        android.util.Log.i("VehicleDash","OBD only "+(ObdOnly.on?"on":"off"));invalidate();}
    private void usbBackupAsk(){
        if(driving()){say(UiText.t("주행 중 불가 · 정차 후"));return;}
        new Win(activity).setTitle(UiText.t("설정 백업 (USB)"))
            .setMessage(UiText.t("화면 · 플로팅 · 단위 · 소리 설정을 USB의 i30pd_settings.json으로 · FAT32")+"\n"+UiText.t("주유·휠 다이노 포함 · 정비·주행 기록·배운 출력 곡선 제외"))
            .setPositiveButton(UiText.t("설정 가져오기 (USB)"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){usbImport();}})
            .setNeutralButton(UiText.t("설정 내보내기 (USB)"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){usbExport();}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    private void usbExport(){
        if(driving()){say(UiText.t("주행 중 불가 · 정차 후"));return;}
        final String json=SettingsBackup.toJson(renderer.appVersion,new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",java.util.Locale.US).format(new java.util.Date()),usbPrefs());
        new Thread(new Runnable(){public void run(){
            java.io.File root=usbRoot();
            if(root==null){say(UiText.t("USB 메모리 없음 (FAT32)"));return;}
            try{SettingsBackup.write(new java.io.File(root,SettingsBackup.USB_FILE),json);say(UiText.t("USB에 저장함")+": "+SettingsBackup.USB_FILE);
                android.util.Log.i("VehicleDash","settings export: "+root+" "+json.length()+" B");}
            catch(Exception e){android.util.Log.w("VehicleDash","settings export: "+e);say(UiText.t("USB 쓰기 실패"));}
        }},"settings-export").start();
    }
    private void usbImport(){
        if(driving()){say(UiText.t("주행 중 불가 · 정차 후"));return;}
        new Thread(new Runnable(){public void run(){
            java.io.File root=usbRoot(),f=root==null?null:new java.io.File(root,SettingsBackup.USB_FILE);
            if(f==null||!f.isFile()){say(UiText.t(root==null?"USB 메모리 없음 (FAT32)":"USB에 i30pd_settings.json 없음"));return;}
            final java.util.Map<String,Object> json;
            try{if(f.length()>1<<20)throw new IllegalArgumentException("too big");json=SettingsBackup.parseJson(SettingsBackup.read(f));SettingsBackup.imported(json,new java.util.TreeMap<String,java.util.Map<String,?>>());}
            catch(Exception e){android.util.Log.w("VehicleDash","settings import: "+e);say(UiText.t("설정 파일 읽기 실패"));return;}
            activity.runOnUiThread(new Runnable(){public void run(){usbImportAsk(json);}});
        }},"settings-import").start();
    }
    /** What changes, then the question; on yes the files are written and the app starts again (it read them at start). */
    private void usbImportAsk(java.util.Map<String,Object> json){
        final java.util.Map<String,java.util.Map<String,?>> cur=usbPrefs();
        final java.util.Map<String,java.util.Map<String,Object>> after=BackupRecords.imported(json,cur);
        String what=SettingsBackup.changes(cur,after);
        if(what.isEmpty()){say(UiText.t("지금 설정과 같음"));return;}
        StringBuilder groups=new StringBuilder();for(String g:what.substring(0,what.lastIndexOf(" (")).split(", "))groups.append(groups.length()>0?", ":"").append(UiText.t(g));
        String v=SettingsBackup.version(json),saved=json.get("saved") instanceof String?(String)json.get("saved"):"";
        new Win(activity).setTitle(UiText.t("설정 가져오기 (USB)"))
            .setMessage((v.isEmpty()?"":UiText.t("앱")+" "+v+(saved.isEmpty()?"":" · "+saved)+"\n\n")
                +UiText.t("바뀌는 것")+": "+groups+what.substring(what.lastIndexOf(" ("))+"\n\n"+UiText.t("주유·휠 다이노 합침 · 정비·주행 기록·배운 출력 곡선 그대로 · 앱 다시 시작"))
            .setPositiveButton(UiText.t("가져오기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                if(driving()){say(UiText.t("주행 중 불가 · 정차 후"));return;}
                importFiles(activity,after);
                android.util.Log.i("VehicleDash","settings import: "+SettingsBackup.changes(cur,after));
                restartApp();}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    /** The imported preference files written (each cleared first): the USB import and the phone's 되돌리기. */
    static void importFiles(android.content.Context c,java.util.Map<String,java.util.Map<String,Object>> after){
        for(java.util.Map.Entry<String,java.util.Map<String,Object>> f:after.entrySet()){
            SharedPreferences.Editor ed=c.getSharedPreferences(f.getKey(),0).edit().clear();
            for(java.util.Map.Entry<String,Object> e:f.getValue().entrySet()){Object o=e.getValue();
                if(o instanceof Integer)ed.putInt(e.getKey(),(Integer)o);else if(o instanceof Boolean)ed.putBoolean(e.getKey(),(Boolean)o);
                else if(o instanceof Float)ed.putFloat(e.getKey(),(Float)o);else if(o instanceof Long)ed.putLong(e.getKey(),(Long)o);else ed.putString(e.getKey(),(String)o);}
            if(f.getKey().equals(SettingsBackup.PREFS))ed.putString(FirstGuide.KEY,FirstGuide.DONE);   // as backupRestore
            ed.commit();
            if(f.getKey().equals(SettingsBackup.PREFS)){   // the lists in memory too: without a view the app does not start again, and their next save would undo the file's
                Object fuel=f.getValue().get(FuelCheck.KEY),dyno=f.getValue().get(DYNO_KEY);
                if(fuel instanceof String)FuelCheck.shared().decode((String)fuel);
                VirtualDyno.Saved sv=VirtualDyno.saved();if(dyno instanceof String)synchronized(sv){sv.decode((String)dyno);}}}
    }
    static java.util.Map<String,java.util.Map<String,?>> prefFiles(android.content.Context c){
        java.util.Map<String,java.util.Map<String,?>> all=new java.util.TreeMap<String,java.util.Map<String,?>>();
        for(String f:SettingsBackup.USB_PREFS){java.util.Map<String,?> m=c.getSharedPreferences(f,0).getAll();if(!m.isEmpty())all.put(f,m);}
        return all;
    }
    /** Eco's big bitmaps on a background thread, so the first Eco frame does not build them. */
    private boolean ecoHidden(){return (hidden&(1L<<ClusterPicker.ECO))!=0;}
    /** Eco's big bitmaps, then one off-screen frame of 아케이드 and 신스웨이브 (shown ones only), on a background thread. */
    private void warmEco(){
        EcoCluster.async=true;EcoCluster.hold=com.veloster.dashboard.BootQuiet.holdMs(SystemClock.elapsedRealtime())>0;
        final boolean eco=!ecoHidden(),arcade=(hidden&(1L<<ClusterPicker.ARCADE))==0,neon=(hidden&(1L<<ClusterPicker.NEON))==0;final VehicleProfile prof=DATA.profile();
        final android.content.Context a=activity;
        EcoCluster.keepIn(new java.io.File(a.getCacheDir(),"eco"),shotBuild(a),new Runnable(){public void run(){   // off the start (speed_start), and only to paint the car: a start after the first reads it painted
            EcoCluster.CAR=rawBitmap(a,"eco_car_rear");EcoCluster.PAINT=rawBitmap(a,"eco_car_paint");}});
        final int no=++warmNo;
        afterRush(new Runnable(){public void run(){EcoCluster.hold=false;if(resumed&&no==warmNo)new Thread("screen-warm"){public void run(){android.os.Process.setThreadPriority(5);   // not the background group (EcoCluster.warm)
            if(PitRenderer.iconPics==null){android.graphics.Bitmap[] b=new android.graphics.Bitmap[CarModel.ICONS.length];android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();o.inScaled=false;o.inSampleSize=2;   // 앱 아이콘: 64 px each, 80 KB in all
                for(int k=0;k<b.length;k++)b[k]=android.graphics.BitmapFactory.decodeResource(a.getResources(),a.getResources().getIdentifier(CarModel.iconFile(CarModel.ICONS[k]),"drawable",a.getPackageName()),o);PitRenderer.iconPics=b;}
            if(eco)try{EcoCluster.warm();}catch(RuntimeException e){/* the draw builds them */}
            if(arcade)renderer.warm(ClusterPicker.ARCADE,prof,SystemClock.elapsedRealtime());
            if(neon)renderer.warm(ClusterPicker.NEON,prof,SystemClock.elapsedRealtime());}}.start();}});}
    private int warmNo;
    /** Main thread: r now, or at the end of the boot rush (BootQuiet): big pictures made in it cost the stock start-up and stop this app at each collection. */
    private static void afterRush(Runnable r){long hold=com.veloster.dashboard.BootQuiet.holdMs(SystemClock.elapsedRealtime());
        if(hold==0)r.run();else new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(r,hold);}
    public static void resumeStandalone(Activity a){
        VehicleDash d=current.get();if(d==null||d.activity!=a)return;
        d.standaloneStopped=false;
        d.resumed=true;d.newsArmed=!newsDone;d.artwork.open();d.mediaReceiver.start(a);
        d.warmEco();   // the eco pictures too, let go while out of sight (trim)
        d.policy(false,"standalone-resume");d.setVisibility(VISIBLE);d.shownScreen=d.screen;d.syncOverlay();
    }
    /** The dashboard is out of sight (only the floating window is up, or the system asks for memory): let go of the screens'
     *  kept bitmaps. Switching screens keeps them, so that stays smooth. */
    public static void trimStandalone(Activity a){VehicleDash d=current.get();boolean go=d!=null&&d.activity==a&&!d.resumed;
        android.util.Log.i("VehicleDash","trim: "+(go?"screens let go":d==null?"no dashboard":d.activity!=a?"other activity":"still resumed"));
        if(go){d.renderer.trim();d.invalidate();TaxiZones.release();d.carPage=null;d.neonPage=null;giveBack();}}   // invalidate: no display list may keep a recycled bitmap; 내 차 / 네온 드라이브 are already down (pause)
    /** After a trim: collect now, and once more 5 s on: the let-go bitmaps' finalizers run after the first (a second right behind
     *  it freed nothing more and stopped the app again), so their pixels leave the heap with the next; Dalvik hands
     *  free heap pages back to the system by itself after a collection (Android 4.2 has no VMRuntime.trimHeap to force it).
     *  On the V141 emulator: live heap 9.7 MB -> 5.3 MB, the process 13 MB -> about 9 MB once the pages went back. Off the UI thread. */
    private static void giveBack(){new Thread("vn-trim"){public void run(){
        try{for(long wait:new long[]{500,5000}){Thread.sleep(wait);System.gc();}
            android.util.Log.i("VehicleDash","trim: collected, "+(Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())/1024+" KB in use");}
        catch(InterruptedException e){/* the app is going away */}
    }}.start();}
    /** The activity stopped: 내 차's view, kept attached through the pause (syncOverlay), comes off now. */
    public static void stopStandalone(Activity a){
        VehicleDash d=current.get();
        if(d==null||d.activity!=a||d.resumed)return;
        // Hidden now: the album art goes here, not at the pause, so the outgoing window's last frames during the home
        // transition still have it; queued invalidations draw nothing from here on (from upstream 1c53f192).
        d.standaloneStopped=true;d.artwork.close();
        if(d.carPage!=null)d.overlay(d.carPage.view(),false);
    }
    public static void pauseStandalone(Activity a){
        VehicleDash d=current.get();if(d==null||d.activity!=a)return;
        d.resumed=false;d.newsArmed=false;d.pausedAt=SystemClock.elapsedRealtime();d.revStop();d.touching=false;d.removeCallbacks(d.editHold);MaintLog.flush();backupSave(a);
        d.listEnd(-1);d.floatEdit=-1;d.gaugeEditor.dismiss();d.graphEditor.dismiss();if(d.tilePicker!=null)d.tilePicker.dismiss();d.dismissList();mediaReceiver.cassetteVisible(false);mediaReceiver.deckVisible(false);mediaStop();
        d.stopAmp();d.tape.tick(false,d.activity.getApplicationContext(),mixPath(d),d.beep,0);d.renderer.pauseDrag();   // the art stays until the stop: the home transition still shows this window (from upstream 1c53f192)
        d.syncOverlay();
    }
    private static long shotBuild=-1;
    private static long shotBuild(android.content.Context c){
        if(shotBuild<0)try{shotBuild=c.getPackageManager().getPackageInfo(c.getPackageName(),0).lastUpdateTime;}catch(Exception e){shotBuild=0;}
        return shotBuild;
    }
    /** This start's key: pit_vehicle_ui and ui_language as saved, this APK's install time, day or night. */
    static int shotKey(android.content.Context c,boolean night){
        shotBuild(c);
        String lang;try{lang=c.getSharedPreferences("ui_language",0).getString("language","auto");}catch(ClassCastException e){lang="?";}
        return LastShot.key(c.getSharedPreferences("pit_vehicle_ui",0).getAll(),lang,shotBuild,night);
    }
    /** The pixels with their key (any thread; the bitmap is not drawn into any more). Written whole or not at all. */
    static void shotWrite(java.io.File f,android.graphics.Bitmap b,int key){
        java.io.File tmp=new java.io.File(f.getPath()+".tmp");
        if(b.getRowBytes()!=b.getWidth()*2)return;   // RGB 565 rows unpadded, as load reads them
        try{java.nio.ByteBuffer px=java.nio.ByteBuffer.allocate(b.getRowBytes()*b.getHeight());b.copyPixelsToBuffer(px);
            java.io.DataOutputStream o=new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(tmp),65536));
            try{o.writeInt(LastShot.MAGIC);o.writeInt(LastShot.VERSION);o.writeInt(key);o.writeInt(b.getWidth());o.writeInt(b.getHeight());o.write(px.array());}
            finally{o.close();}
            if(!tmp.renameTo(f))tmp.delete();}
        catch(java.io.IOException|RuntimeException e){tmp.delete();android.util.Log.w("VehicleDash","SHOT save: "+e);}
    }
    /** The kept picture if its key (dayKey: the day's, or the night's beside it) and size are these (w x h, or rw x rh), else null. */
    static Shot shotRead(java.io.File f,int dayKey,int w,int h,int rw,int rh){
        if(!f.isFile())return null;
        try{java.io.DataInputStream in=new java.io.DataInputStream(new java.io.BufferedInputStream(new java.io.FileInputStream(f),65536));
            try{if(in.readInt()!=LastShot.MAGIC||in.readInt()!=LastShot.VERSION)return null;
                int side=LastShot.side(in.readInt(),dayKey);if(side<0)return null;
                int bw=in.readInt(),bh=in.readInt();if(!(bw==w&&bh==h||bw==rw&&bh==rh))return null;
                byte[] px=new byte[bw*bh*2];in.readFully(px);
                android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(bw,bh,android.graphics.Bitmap.Config.RGB_565);
                b.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(px));return new Shot(b,side==1);}
            finally{in.close();}}
        catch(java.io.IOException|RuntimeException e){return null;}
    }
    private static boolean warmed;
    /** 시작 (speed_start 12-20), when the dashboard opens (not at boot, 4-1): its settings files start loading (Android reads
     *  one on its own thread from the first ask) and the word table (UiText), the screens' shared parts, the 람다 fonts and the cassette sounds fill on one thread,
     *  beside the main thread's window and kept picture. The main thread waits only for what is not done yet. */
    public static void startWarm(android.content.Context c){
        opening();if(warmed)return;warmed=true;
        for(String n:new String[]{"pit_vehicle_ui","ui_language",SYNC_AT,"trip_sum"})c.getSharedPreferences(n,0);
        final android.content.Context app=c.getApplicationContext();
        new Thread("start-warm"){public void run(){
            try{Class.forName("com.veloster.i18n.UiText");Class.forName("com.veloster.vehicle.ClusterRenderer");fonts(app);ShiftBeep.loadCassette(app);}
            catch(Throwable e){/* the main thread does them */}}}.start();
    }
    /** The kept picture for this start (LastShot), or null: none, other settings, another size. */
    public static Shot shotLoad(Activity a){
        long t0=SystemClock.uptimeMillis();java.io.File f=new java.io.File(a.getFilesDir(),LastShot.FILE);
        if(!f.isFile()){android.util.Log.i("VehicleDash","SHOT none kept");return null;}
        if(new java.io.File(android.os.Environment.getExternalStorageDirectory(),"i30pd_noshot").exists()){android.util.Log.i("VehicleDash","SHOT off (i30pd_noshot)");return null;}   // the car's A/B
        android.graphics.Point p=new android.graphics.Point(),r=new android.graphics.Point();android.view.Display d=a.getWindowManager().getDefaultDisplay();d.getSize(p);d.getRealSize(r);
        Shot s=shotRead(f,shotKey(a,false),p.x,p.y,r.x,r.y);
        android.util.Log.i("VehicleDash","SHOT "+(s!=null?"read ("+(s.night?"night":"day")+")":"skipped (other settings or size)")+" in "+(SystemClock.uptimeMillis()-t0)+" ms");
        return s;
    }
    /** The picture when it is of the side (day / night) the first frame will be drawn in, else null. Main thread, after VehicleDataClient.hold: the stock screen mode is read. */
    public static android.graphics.Bitmap shotPick(Shot s){
        if(s==null)return null;boolean night=FloatPanel.nightAtStart(SystemClock.elapsedRealtime());
        android.util.Log.i("VehicleDash",night==s.night?"SHOT shown":"SHOT skipped (now "+(night?"night)":"day)"));
        return night==s.night?s.b:null;
    }
    /** A kept picture and its side. */
    public static final class Shot{final android.graphics.Bitmap b;final boolean night;Shot(android.graphics.Bitmap b,boolean night){this.b=b;this.night=night;}}
    /** 마지막 화면 (LastShot, speed_start 12-20): the activity stopped, the page it was on drawn once more without car values
     *  into an RGB 565 picture, written off the main thread for the next start's window. Not under the settings or the list,
     *  not 내 차 / 네온 드라이브 (their own views): the old picture goes, the next start is as before. Before a trim. */
    public static void shotSave(Activity a){
        VehicleDash d=current.get();if(d==null||d.activity!=a)return;
        final java.io.File f=new java.io.File(a.getFilesDir(),LastShot.FILE);int w=d.getWidth(),h=d.getHeight();final int no=++shotNo;
        if(d.picker||ownView(d.screen)||d.getVisibility()!=VISIBLE||w<=0||h<=0){f.delete();android.util.Log.i("VehicleDash","SHOT none: "+(d.picker?"settings":"screen "+d.screen));return;}
        long t0=SystemClock.uptimeMillis();final android.graphics.Bitmap b;
        try{b=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.RGB_565);}catch(OutOfMemoryError e){f.delete();return;}
        d.fadeCapture=true;d.renderer.blank=true;
        try{d.onDraw(new Canvas(b));}catch(RuntimeException e){f.delete();android.util.Log.w("VehicleDash","SHOT draw: "+e);return;}
        finally{d.fadeCapture=false;d.renderer.blank=false;d.invalidate();}
        final int key=shotKey(a,DayNight.HOLD.night);
        android.util.Log.i("VehicleDash","SHOT saved "+w+"x"+h+" screen "+d.screen+" in "+(SystemClock.uptimeMillis()-t0)+" ms");
        afterRush(new Runnable(){public void run(){if(no!=shotNo){b.recycle();return;}   // a later stop had its own
            new Thread("last-shot"){public void run(){android.os.Process.setThreadPriority(5);shotWrite(f,b,key);b.recycle();}}.start();}});
    }
    private static int shotNo;   // main thread: the last shotSave
    /** Close the screen list and anything it opened (language chooser). */
    private void dismissList(){picker=false;editing=false;gripRow=-1;dragRow=-1;removeCallbacks(dragTick);fontDrop();}   // every close path: a drag cut off by the lock-out must not leave dragTick running
    private void showDashboard(){setVisibility(VISIBLE);bringToFront();}
    private void close() { stopAmp();tape.tick(false,activity.getApplicationContext(),mixPath(this),beep,0);entryRequestUntil=0;removeCallbacks(editHold);removeCallbacks(tileHold);touching=false;gaugeEditor.dismiss();graphEditor.dismiss();tilePicker.dismiss();dismissList();setVisibility(GONE); }
    public static void consumeEntryIntent(Activity a){entryIntent(a,a.getIntent());}
    /** Explicit opt-in only; consume once and require a live unrestricted OEM response. */
    public static void entryIntent(Activity a,android.content.Intent intent){
        if(intent==null)return;
        final String key="com.veloster.vehicle.OPEN_DASHBOARD";
        try{
            if(!intent.getBooleanExtra(key,false))return;
            intent.removeExtra(key);
            VehicleDash d=current.get();
            if(d==null||d.activity!=a)return;
            d.entryRequestUntil=SystemClock.elapsedRealtime()+3000;
            d.tryRequestedEntry();
        }catch(RuntimeException e){android.util.Log.e("VehicleDash","invalid dashboard entry request",e);}
    }
    private void tryRequestedEntry(){
        if(entryRequestUntil==0||!resumed)return;
        int state=RegulationState.read(activity);
        if(state==1){entryRequestUntil=0;policy(true,"entry-service");say(UiText.t("차량 표시 제한 · 계기판 열 수 없음"));return;}
        if(SystemClock.elapsedRealtime()>=entryRequestUntil){entryRequestUntil=0;say(UiText.t("차량 표시 상태 확인 실패 · 계기판 버튼으로 다시"));return;}
        if(state==0){entryRequestUntil=0;policy(false,"entry-service");showDashboard();}
    }
    public static void hide(Activity a) {
        VehicleDash d=current.get(); if(d!=null && d.activity==a) d.close();
    }
    public static void pause(Activity a){VehicleDash d=current.get();if(d!=null&&d.activity==a){d.resumed=false;d.revStop();d.close();}}
    private void policy(boolean restricted,String source){
        // The independent instrument display is not gated by the OEM parking-brake UI policy.
        if(standalone){blocked=false;setVisibility(VISIBLE);invalidate();return;}
        if(blocked!=restricted)android.util.Log.i("VehicleDash","OEM regulation="+restricted+" source="+source);
        blocked=restricted;
        if(blocked)close();
    }
    public static void regulation(final Activity a,final boolean blocked) {
        a.runOnUiThread(new Runnable(){public void run(){VehicleDash d=current.get();if(d==null||d.activity!=a||d.standalone)return;
            int status=RegulationState.read(a);d.policy(status<0?blocked:status==1,status<0?"cached":"service");
        }});
    }
    public static void regulation(boolean blocked){
        VehicleDash d=current.get();if(d!=null)regulation(d.activity,blocked);
    }
    public static void ignition(boolean on) { InputLog.put(SystemClock.elapsedRealtime(),InputLog.CLEAR,0,0,null,null);DATA.clear(); }
    public static void rpm(byte[] data) { long t=SystemClock.elapsedRealtime();InputLog.put(t,InputLog.RPM,0,0,null,data);DATA.rpm(data,t); }
    public static void beginComputed(float rpm,float tqi,float acor,float standard,float boost,float ambient) { if(InputLog.on())InputLog.put(SystemClock.elapsedRealtime(),InputLog.BEGIN,0,0,new float[]{rpm,tqi,acor,standard,boost,ambient},null);DATA.beginComputed(rpm,tqi,acor,standard,boost,ambient); }
    public static void computed(float power,float torque,float boostKpa) { if(InputLog.on())InputLog.put(SystemClock.elapsedRealtime(),InputLog.COMPUTED,0,0,new float[]{power,torque,boostKpa},null);DATA.computed(power,torque,boostKpa); }
    public static void calculateObserved(){long t=SystemClock.elapsedRealtime();InputLog.put(t,InputLog.OBSERVED,0,0,null,null);DATA.calculateObserved(t);}
    public static void temperatures(byte[] data) { long t=SystemClock.elapsedRealtime();InputLog.put(t,InputLog.TEMPS,0,0,null,data);DATA.temperatures(data,t); }
    public static void gforce(byte[] data) { long t=SystemClock.elapsedRealtime();InputLog.put(t,InputLog.GFORCE,0,0,null,data);DATA.gforce(data,t); }
    public static void wheels(byte[] data) { long t=SystemClock.elapsedRealtime();InputLog.put(t,InputLog.WHEELS,0,0,null,data);DATA.wheels(data,t); }
    public static void rearView(int data) { InputLog.put(SystemClock.elapsedRealtime(),InputLog.REAR,data,0,null,null);DATA.rearView(data); }
    public static void units(byte[] data) { long t=SystemClock.elapsedRealtime();InputLog.put(t,InputLog.UNITS,0,0,null,data);DATA.units(data,t); }
    public static void speed(int data) { long t=SystemClock.elapsedRealtime();InputLog.put(t,InputLog.SPEED,data,0,null,null);DATA.speed(data,t); }
    public static void additional(byte[] data) { long t=SystemClock.elapsedRealtime();InputLog.put(t,InputLog.ADDITIONAL,0,0,null,data);DATA.additional(data,t); }
    /** "hscan cut N" (시험용 바로가기): hscan's records are dropped here, as if none came; the request rate stays (HscanDataClient). */
    static final TestShortcut.Cut HSCAN_CUT=new TestShortcut.Cut();
    public static void hscanJsn(int cid,int funcLow,byte[] data){hscanJsn(cid,funcLow,data,SystemClock.elapsedRealtime());}
    public static void hscanJsn(int cid,int funcLow,byte[] data,long receivedAt){if(hscanCut())return;InputLog.put(receivedAt,InputLog.JSN,cid,funcLow,null,data);DATA.hscanJsn(cid,funcLow,data,receivedAt);}
    private static boolean hscanCut(){long n=SystemClock.elapsedRealtime();if(HSCAN_CUT.on(n))return true;
        String back=HSCAN_CUT.back(n);if(back!=null)testLog("TEST hscan data again "+back);return false;}
    public static void hscanPd(int cid,int funcLow,byte[] data,long receivedAt){if(hscanCut())return;InputLog.put(receivedAt,InputLog.PD,cid,funcLow,null,data);DATA.hscanPd(cid,funcLow,data,receivedAt);}
    public static void obd(int pid,byte[] d){
        long now=SystemClock.elapsedRealtime();InputLog.put(now,InputLog.OBD,pid,0,null,d);DATA.obd(pid,d,now);
        // Diesel boost scale check (EMS19 byte1 x 20 hPa is fitted, not measured): MAP beside it every 4 s on a diesel.
        if(pid==0x0b&&now-mapLogAt>=4000&&DATA.profile().fuel==VehicleProfile.Fuel.DIESEL){mapLogAt=now;android.util.Log.i("VehicleDash","OBD "+DATA.boostCheck(now));}
    }
    private static long mapLogAt;
    /** tm_hscan_service poller (telematics, read only): one decoded signal value. */
    public static void tm(int sig,float v,boolean ok){long t=SystemClock.elapsedRealtime();if(InputLog.on())InputLog.put(t,InputLog.TM,sig,ok?1:0,new float[]{v},null);DATA.tm(sig,v,ok,t);}
    /** The floating window's choices from the dashboard's preferences (pit_vehicle_ui); FloatService reads the same. */
    /** A tap released on the 플로팅 pane (x, y; downX, downY where it went down). A button applies when the finger comes up
     *  on the same button it went down on; with the chooser open only the chooser answers, and 완료 applies its pick. */
    private void pickForm(int f){
        if(FloatPanel.shape==FloatPanel.OFF)FloatPanel.lastShape=f;else FloatPanel.shape=f;FloatPanel.count=FloatPanel.fitCount(f,FloatPanel.count);   // never a count the shape leaves a hole in
        floatSel=Math.min(floatSel,FloatPanel.used(f,FloatPanel.count)-1);}
    private static void floatScale(int d){FloatPanel.scale=FloatPanel.stepScale(d);FloatPanel.scaleY=0;}
    /** The floating window's saved places (FloatPlace), from the dashboard's preferences: FloatService and 실제 크기로 보기. */
    public static FloatPlace.Store places(final SharedPreferences p){return new FloatPlace.Store(){
        public int get(String k,int none){return p.getInt(k,none);}
        public void put(String kx,int x,String ky,int y){p.edit().putInt(kx,x).putInt(ky,y).apply();}};}
    private final FloatPlace floatReal=new FloatPlace();private int realDown=FloatPlace.NONE;
    private boolean realOpen(){return picker&&editing&&pickSlot<0&&settingsCat==SettingsLayout.FLOAT&&floatEdit==SettingsLayout.REAL_SHEET;}
    private FloatPlace.Store places(){return places(activity.getSharedPreferences("pit_vehicle_ui",0));}
    /** 실제 크기로 보기 has every touch: its buttons (over the window), then the window. */
    private void realTouch(MotionEvent e,float x,float y){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:realDown=floatReal.button(x,y);if(!floatReal.onBar(x,y))floatReal.down(x,y);return;
            case MotionEvent.ACTION_MOVE:if(floatReal.move(x,y))invalidate();return;
            case MotionEvent.ACTION_POINTER_DOWN:case MotionEvent.ACTION_CANCEL:floatReal.cancel();realDown=FloatPlace.NONE;invalidate();return;
            case MotionEvent.ACTION_UP:{int b=realDown;realDown=FloatPlace.NONE;
                if(b==FloatPlace.NONE)floatReal.up(places());else if(b==floatReal.button(x,y))realPress(b);
                invalidate();}}
    }
    private void realPress(int b){
        if(b==FloatPlace.CLOSE)floatEdit=-1;
        else if(b==FloatPlace.DAY||b==FloatPlace.NIGHT)floatReal.night=b==FloatPlace.NIGHT;
        else{floatScale(b==FloatPlace.MINUS?-1:1);SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();saveFloat(e);e.apply();}
    }
    private void floatTap(float x,float y){
        VehicleProfile prof=DATA.profile();
        if(floatEdit==SettingsLayout.FORM_SHEET){int i=SettingsLayout.hitForm(x,y,SettingsLayout.FORM_SLOTS);if(i!=SettingsLayout.hitForm(downX,downY,SettingsLayout.FORM_SLOTS))return;
            if(i==-1)return;if(i>=0)pickForm(FloatPanel.FORMS[i]);floatEdit=-1;   // a tile picks it, outside the sheet closes it
            SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();saveFloat(e);e.apply();return;}
        if(floatEdit==SettingsLayout.SKIN_SHEET||floatEdit==SettingsLayout.SKIN_SHEET_DAY){int i=SettingsLayout.hit4(x,y,FloatPanel.skinCount());if(i!=SettingsLayout.hit4(downX,downY,FloatPanel.skinCount()))return;
            if(i==-1)return;if(i>=0){if(floatEdit==SettingsLayout.SKIN_SHEET_DAY)FloatPanel.skinDay=i;else FloatPanel.skinNight=i;}floatEdit=-1;   // a tile picks that side's look, outside the sheet closes it
            SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();saveFloat(e);e.apply();return;}
        if(floatEdit==SettingsLayout.BAR_SHEET){int z=SettingsLayout.lyricSizeHit(x,y);   // 가사 글씨: picks it and closes, so the preview shows it
            if(z>=0){if(z==SettingsLayout.lyricSizeHit(downX,downY)){FloatPanel.lyricSize=z;floatEdit=-1;SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();saveFloat(e);e.apply();}return;}
            int i=SettingsLayout.hitForm(x,y,BAR_SLOTS);if(i!=SettingsLayout.hitForm(downX,downY,BAR_SLOTS))return;   // 가사 막대: a value the car has picks it, outside closes
            if(i==-1||i>=0&&!FloatPanel.available(FloatPanel.CHOICES[i],prof))return;if(i>=0)FloatPanel.lyricBar=FloatPanel.CHOICES[i];floatEdit=-1;
            SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();saveFloat(e);e.apply();return;}
        if(floatEdit>=0){int[] gs=FloatPanel.groups(prof);int tab=Math.max(0,Math.min(floatEditTab,gs.length-1));int[] ch=gs.length==0?new int[0]:FloatPanel.group(gs[tab],prof);int g=FloatPanel.GRAPH_NAMES.length;
            int a=SettingsLayout.sheetHit(x,y,gs.length+1,ch.length,g);if(a!=SettingsLayout.sheetHit(downX,downY,gs.length+1,ch.length,g))return;
            if(a>SettingsLayout.S_TAB){floatEditTab=a-SettingsLayout.S_TAB-1;return;}   // open a group
            if(a>=SettingsLayout.S_GRAPH&&a<SettingsLayout.S_CLOSE&&((FloatPanel.shape==FloatPanel.OFF?FloatPanel.lastShape:FloatPanel.shape)==FloatPanel.ROUND||!FloatPanel.graphsUsed()))return;   // no graph on a round gauge
            if(a==SettingsLayout.S_IN)return;
            // at once (owner 12-25: no 완료): a value or 자동 closes the sheet, as a shape does; a graph stays, the sheet shows it; 닫기 or outside closes
            if(a>=SettingsLayout.S_GRAPH&&a<SettingsLayout.S_CLOSE)FloatPanel.graphs[floatEdit]=floatEditGraph=a-SettingsLayout.S_GRAPH;
            else{if(a==SettingsLayout.S_TAB)FloatPanel.cells[floatEdit]=-1;else if(a>=SettingsLayout.S_VAL&&a<SettingsLayout.S_GRAPH)FloatPanel.cells[floatEdit]=ch[a-SettingsLayout.S_VAL];floatEdit=-1;}
            SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();saveFloat(e);e.apply();
            return;}
        boolean off=FloatPanel.shape==FloatPanel.OFF;int shape=off?FloatPanel.lastShape:FloatPanel.shape;
        float fw=FloatPanel.outW(shape,FloatPanel.count,FloatPanel.size),fh=FloatPanel.outH(shape,FloatPanel.count,FloatPanel.size);float[][] cr=FloatPanel.cellRects(shape,FloatPanel.count,FloatPanel.size);
        int t=SettingsLayout.floatHit(x,y,fw,fh,cr);
        if(t<0||t!=SettingsLayout.floatHit(downX,downY,fw,fh,cr))return;
        if(t==SettingsLayout.F_REAL){floatEdit=SettingsLayout.REAL_SHEET;floatReal.open(DayNight.HOLD.night);return;}
        int z=0;float[] bx=SettingsLayout.floatBox(t);
        if(SettingsLayout.floatEnds(t)!=0){z=SettingsLayout.part(bx[0],bx[2],false,x);if(z!=SettingsLayout.part(bx[0],bx[2],false,downX))return;}   // 1 the left button, 2 the right one, 3 the name between
        int d=z==1?-1:1;
        if(t==SettingsLayout.F_SIZE||t==SettingsLayout.F_SCALE||t==SettingsLayout.F_ALPHA){if(z==3)return;   // − / +: one stop, kept at the ends
            if(t==SettingsLayout.F_SIZE)FloatPanel.size=Math.max(0,Math.min(SettingsLayout.F_SIZES.length-1,FloatPanel.size+d));
            else if(t==SettingsLayout.F_SCALE)floatScale(d);
            else FloatPanel.alpha=Math.max(0,Math.min(SettingsLayout.F_ALPHAS.length-1,FloatPanel.alpha+d));}
        else if(t==SettingsLayout.F_ON){if(off)FloatPanel.shape=FloatPanel.lastShape;else{FloatPanel.lastShape=FloatPanel.shape;FloatPanel.shape=FloatPanel.OFF;}}
        else if(t==SettingsLayout.F_HIDE)FloatPanel.hideButton=!FloatPanel.hideButton;
        else if(t==SettingsLayout.F_POWER)FloatPanel.powerStrip=!FloatPanel.powerStrip;
        else if(t==SettingsLayout.F_CAM){int u=FloatPanel.used(shape,FloatPanel.count),k=Math.min(floatSel,u-1);   // 단속 표시 칸: this cell, or 끔 when it is already
            FloatPanel.camSlot=FloatPanel.camSlotOn(shape,FloatPanel.count,k)?-1:k==u-1?FloatSettings.CAM_LAST:k;}
        else if(t==SettingsLayout.F_MUSIC){if(shape==FloatPanel.LYRICS){floatEdit=SettingsLayout.BAR_SHEET;return;}if(shape==FloatPanel.MUSIC)return;FloatPanel.musicStrip=!FloatPanel.musicStrip;}   // 가사: the chip is its bar's value
        else if(t==SettingsLayout.F_SKIN||t==SettingsLayout.F_SKIN_DAY){boolean night=t==SettingsLayout.F_SKIN;if(FloatPanel.skin<0||FloatPanel.round(shape))return;
            if(z==3){floatEdit=night?SettingsLayout.SKIN_SHEET:SettingsLayout.SKIN_SHEET_DAY;return;}   // ‹ ›: the look before or after
            int n=FloatPanel.skinCount();if(night)FloatPanel.skinNight=(FloatPanel.skinNight+d+n)%n;else FloatPanel.skinDay=(FloatPanel.skinDay+d+n)%n;}   // dim while 계기판 따라 is on, and for round gauges
        else if(t==SettingsLayout.F_DN){int k=segTap(bx[2],x,3,SettingsLayout.F_SEG_W);if(k<0||FloatPanel.skin<0||FloatPanel.round(shape))return;FloatPanel.dn=k;}   // 자동 / 낮 / 밤, dim like the looks
        else if(t==SettingsLayout.F_AUTO){if(FloatPanel.round(shape))return;if(FloatPanel.skin<0)FloatPanel.setActiveSkin(FloatPanel.skinNow());else FloatPanel.skin=FloatPanel.AUTO;}   // off keeps the look it was following, in the side in use now
        else if(t==SettingsLayout.F_FORM){if(z==3){floatEdit=SettingsLayout.FORM_SHEET;return;}int at=0;for(int i=0;i<FloatPanel.FORMS.length;i++)if(FloatPanel.FORMS[i]==shape)at=i;pickForm(FloatPanel.FORMS[SettingsLayout.nextForm(at,d)]);}
        else if(t>=SettingsLayout.F_CELL&&t<SettingsLayout.F_CELL+FloatPanel.MAX_CELLS){   // open the chooser for that cell (shapes with up to 7 cells)
            int u=FloatPanel.used(shape,FloatPanel.count),k=t-SettingsLayout.F_CELL;if(k>=u)return;
            floatSel=k;floatEdit=k;int cur=FloatPanel.cells[k];floatEditSig=cur>=0&&FloatPanel.available(cur,prof)?cur:-1;floatEditGraph=FloatPanel.graphs[k];
            int[] gs=FloatPanel.groups(prof);int want=FloatPanel.groupOf(FloatPanel.resolve(cur,k,prof));floatEditTab=0;for(int gt=0;gt<gs.length;gt++)if(gs[gt]==want)floatEditTab=gt;   // open on the reading's group
            return;}
        else if(t==SettingsLayout.F_COUNT){int i=segTap(bx[2],x,3,SettingsLayout.F_SEG_W);if(i<0)return;
            if(!FloatPanel.fits(shape,FloatPanel.COUNTS[i]))return;FloatPanel.count=FloatPanel.COUNTS[i];floatSel=Math.min(floatSel,FloatPanel.count-1);}
        FloatPanel.keepWayBack();   // 끔 + 버튼 숨김 never both: the 숨김 switch cannot be left on with the window off
        SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();saveFloat(e);e.apply();
    }
    /** The 가사 막대 sheet's tiles: CHOICES in order on the 5 x 4 grid. */
    static final int[] BAR_SLOTS=new int[FloatPanel.CHOICES.length];static{for(int i=0;i<BAR_SLOTS.length;i++)BAR_SLOTS[i]=i;}
    public static void loadFloat(android.content.SharedPreferences p){
        com.veloster.diagnostics.ErrorLog.car=new Object(){public String toString(){return CarSense.line(DATA);}};
        CarModel.use(android.os.Build.PRODUCT);   // the car table before any value (the floating window and the dashboard both come here)
        {VehicleProfile.Trans was=null;try{was=VehicleProfile.Trans.valueOf(p.getString("trans_pick",""));}catch(RuntimeException e){/* 기본 */}   // the 변속기 setting before 12-25
         CarSense.load(p.getString(CarSense.PICK,""),p.getString(CarSense.SEEN,null),was);}   // 설정 → 차 · 번호판 → 엔진 · 변속기
        try{Telemetry.setTorqueUnit(p.getInt("torque_unit",0));}catch(ClassCastException e){Telemetry.setTorqueUnit(0);}
        try{Telemetry.setGradeUnit(p.getInt("grade_unit",0));Grade.load(p.getInt("grade_zero",0));}catch(ClassCastException e){Telemetry.setGradeUnit(0);Grade.load(0);}   // here: the floating window (FloatService) loads only this
        try{RpmText.set(p.getInt("rpm_step",RpmText.DEFAULT));}catch(ClassCastException e){RpmText.set(RpmText.DEFAULT);}   // 설정 → RPM 숫자 단위, the floating window too
        try{int shape=p.getInt("float_shape",-1),size=p.getInt("float_size",1);
            if(shape<0){int old=p.getInt("float_style",0);shape=old==1||old==2?FloatPanel.CARD:old==3?FloatPanel.STRIP:old==4?FloatPanel.SIDE:FloatPanel.OFF;if(old==2)size=3;}   // the first test build's single choice
            FloatPanel.shape=shape>=FloatPanel.OFF&&shape<=FloatPanel.LAST_SHAPE?shape:FloatPanel.OFF;FloatPanel.size=Math.max(0,Math.min(FloatPanel.SIZES.length-1,size));
            try{FloatPanel.scale=FloatPanel.cleanScale(p.getInt("float_scale",100));}catch(ClassCastException e){FloatPanel.scale=100;}   // 배율: a bad value never takes the window down (the catch below turns it off)
            try{if(!p.getBoolean("float_scale_v2",false)){if(FloatPanel.size==0&&FloatPanel.scale<88)FloatPanel.scale=88;   // 작게 80 % was drawn at 88 (K_MIN): the same window, now with its real %
                p.edit().putInt("float_scale",FloatPanel.scale).putBoolean("float_scale_v2",true).apply();}}catch(ClassCastException e){/* as read */}
            try{FloatPanel.loadAxes(p.getInt("float_axes",0));}catch(ClassCastException e){FloatPanel.scaleY=0;}   // 세로 배율, this car only
            int n=p.getInt("float_count",4);FloatPanel.count=n>=1&&n<=FloatPanel.MAX_CELLS?n:4;FloatPanel.hideButton=p.getBoolean("float_hide_button",true);FloatPanel.musicStrip=p.getBoolean("float_music_strip",false);FloatPanel.powerStrip=SettingsLayout.POWER_ON&&p.getBoolean("float_power_strip",false);
            int last=p.getInt("float_last_shape",FloatPanel.CARD);FloatPanel.lastShape=last>=FloatPanel.CARD&&last<=FloatPanel.LAST_SHAPE?last:FloatPanel.CARD;
            {int ef=FloatPanel.shape==FloatPanel.OFF?FloatPanel.lastShape:FloatPanel.shape;if(!FloatPanel.fits(ef,FloatPanel.count))FloatPanel.count=FloatPanel.fitCount(ef,FloatPanel.count);}   // a count the shape takes (세로 띠 + RPM: 7)
            int al=p.getInt("float_alpha",1),skn=p.getInt("float_skin",FloatPanel.AUTO);
            int[] dn=p.contains("float_dn")?new int[]{p.getInt("float_dn",DayNight.NIGHT),p.getInt("float_skin_day",FloatSkin.WHITE),p.getInt("float_skin_night",0),0}
                :DayNight.firstRead(skn);   // first read after the update: 밤, the night look = the look in use (an update changes nothing)
            if(dn[3]==1){   // only then: the round gauge was skin 9 for a while; on a grid shape it is the 원형 게이지 shape now (9 is 카드 since)
                if(FloatPanel.shape>=FloatPanel.CARD&&FloatPanel.shape<=FloatPanel.SIDE)FloatPanel.shape=FloatPanel.ROUND;if(FloatPanel.lastShape<=FloatPanel.SIDE)FloatPanel.lastShape=FloatPanel.ROUND;}
            FloatPanel.dn=dn[0]>=DayNight.AUTO&&dn[0]<=DayNight.NIGHT?dn[0]:DayNight.NIGHT;
            FloatPanel.skinDay=dn[1]>=0&&dn[1]<FloatPanel.skinCount()?dn[1]:FloatSkin.WHITE;FloatPanel.skinNight=dn[2]>=0&&dn[2]<FloatPanel.skinCount()?dn[2]:0;
            FloatPanel.skin=skn<0||skn>=FloatPanel.skinCount()?FloatPanel.AUTO:0;   // -1 = 계기판 따라, 0 = the day / night looks
            FloatPanel.count=FloatPanel.fitCount(FloatPanel.shape==FloatPanel.OFF?FloatPanel.lastShape:FloatPanel.shape,FloatPanel.count);
            int scr=p.getInt("cluster_screen",ClusterPicker.OVERVIEW);FloatPanel.screen=ClusterPicker.has(scr)?scr:ClusterPicker.OVERVIEW;FloatPanel.alpha=al>=0&&al<FloatPanel.ALPHA_NAMES.length?al:1;
            FloatPanel.shiftTarget=p.getInt("shift_target",0);coldLoad(p);cruiseLoad(p);   // the edge flashes at 설정 → RPM's shift point
            {beepOn=p.getBoolean("shift_beep",false);SettingsLayout.floatBeep=beepOn&&p.getBoolean("float_beep",false);   // the engine tick's sounds without the dashboard view (the same fields the view reads)
             beepSound=Math.max(0,Math.min(SettingsLayout.BEEP_SOUNDS.length-1,p.getInt("shift_beep_sound",0)));beepVol=Math.max(0,Math.min(ShiftGuide.Beep.MAX_VOL,p.getInt("shift_beep_vol",70)));
             downScope=Math.max(0,Math.min(SettingsLayout.DOWN_SCOPES.length-1,p.getInt("downshift_scope",0)));shiftTarget=p.getInt("shift_target",0);
             for(int k=0;k<3;k++)downSounds[k]=Math.max(-1,Math.min(SettingsLayout.BEEP_SOUNDS.length-1,p.getInt("downshift_sound_"+(k+1),SettingsLayout.DOWN_DEFAULT[k])));
             SettingsLayout.floatSound=SettingsLayout.ENGINE_SOUND&&p.getBoolean("engine_sound",false)&&p.getBoolean("float_sound",false);   // 엔진 사운드 = 항상 (soundTick)
             soundRoute=SettingsLayout.route(p.getInt("engine_sound_route",0));floatSoundDirty=true;speedCalLoad(p);
             LaneOff.sound=LaneOff.cleanSound(p.getInt("lane_off_sound",0));LaneOff.vol=LaneOff.cleanVol(p.getInt("lane_off_vol",LaneOff.VOL_DEFAULT));LaneOff.beside=p.getBoolean("lane_off_beside",false);   // 차로 보조 해제음
             SettingsLayout.fxVol=Math.max(0,Math.min(200,p.getInt("fx_vol",70)));SpeedChime.kmh=SpeedChime.clean(p.getInt("speed_chime_kmh",0));DpfChime.on=p.getBoolean("dpf_chime",false);loadGearVoice(p);SpeedChime.sound=Math.max(0,Math.min(SpeedChime.NAMES.length-1,p.getInt("speed_chime_sound",0)));}
            FloatPanel.color=FloatPanel.COLOR_THEME;   // the 색 row is gone: the theme's (an earlier pick is ignored)
            if(current.get()==null)Theme.select(p.getString("theme","n"));   // the window started at boot, before the dashboard: its colours follow the theme too
            {int cs=p.getInt("float_cam_slot",FloatSettings.CAM_LAST);FloatPanel.camSlot=cs>=-1&&cs<=FloatSettings.CAM_LAST?cs:FloatSettings.CAM_LAST;}wxLoad(p);
            FloatPanel.lyricBar=FloatPanel.cleanLyricBar(p.getInt("float_lyric_bar",0));
            try{FloatPanel.lyricSize=LyricLayout.clean(p.getInt("float_lyric_size",1));}catch(ClassCastException x){FloatPanel.lyricSize=1;}
            for(int k=0;k<FloatPanel.MAX_CELLS;k++){int v=p.getInt("float_cell_"+k,-1);FloatPanel.cells[k]=FloatPanel.pseudo(v)||v>=0&&v<Telemetry.LABELS.length?v:-1;int g=p.getInt("float_graph_"+k,0);FloatPanel.graphs[k]=g>=0&&g<FloatPanel.GRAPH_NAMES.length?g:0;}}
        catch(ClassCastException e){FloatPanel.shape=FloatPanel.OFF;}
        try{modeColor=p.getBoolean("mode_color",false);}catch(ClassCastException e){modeColor=false;}   // 모드 색 on the floating window too (modeLook)
        modeThemeLoad(p);   // and 모드 테마
        try{MusicCluster.lyricSize=LyricLayout.clean(p.getInt("lyric_size",1));}catch(ClassCastException e){MusicCluster.lyricSize=1;}   // 음악 화면 가사 글씨: here, so a phone edit (startIfOn) puts it in place too
        try{if(p.contains("lyric_size")&&!p.getBoolean("lyric_size_v2",false)){MusicCluster.lyricSize=MusicCluster.fromOld(MusicCluster.lyricSize);   // a size picked on the old steps (owner 12-12): the same size on the new
            p.edit().putInt("lyric_size",MusicCluster.lyricSize).putBoolean("lyric_size_v2",true).apply();}}catch(ClassCastException e){/* as read */}
        try{MusicCluster.full=p.getBoolean(PitRenderer.MUSIC_FULL,false);}catch(ClassCastException e){MusicCluster.full=false;}   // 가사 전체 화면 (owner 12-24): off until opened
        try{LyricSync.load(p.getString(LyricSync.KEY,""));}catch(ClassCastException e){LyricSync.load("");}   // 가사 싱크 per track (owner 12-12): here too, so a phone edit takes
        try{LyricSync.setAll(p.getInt(LyricSync.ALL_KEY,0));}catch(ClassCastException e){LyricSync.setAll(0);}   // and 모든 곡 (owner 12-30)
        try{AlbumColor.on=p.getInt("lyric_color",0)!=1;}catch(ClassCastException e){AlbumColor.on=true;}   // 음악 화면 색 (음악 화면 and the floating 가사, not the lyrics): 0 앨범 아트, 1 테마
        FloatPanel.keepWayBack();
    }
    private static void saveFloat(android.content.SharedPreferences.Editor e){
        e.putInt("float_shape",FloatPanel.shape).putInt("float_count",FloatPanel.count).putInt("float_size",FloatPanel.size).putInt("float_scale",FloatPanel.scale).putInt("float_axes",FloatPanel.axesCode()).putBoolean("float_hide_button",FloatPanel.hideButton).putBoolean("float_music_strip",FloatPanel.musicStrip).putBoolean("float_power_strip",FloatPanel.powerStrip).remove("float_style")
         .putInt("float_last_shape",FloatPanel.lastShape).putInt("float_color",FloatPanel.color).putInt("float_alpha",FloatPanel.alpha).putInt("float_skin",FloatPanel.skin)
         .putInt("float_cam_slot",FloatPanel.camSlot).putInt("float_dn",FloatPanel.dn).putInt("float_skin_day",FloatPanel.skinDay).putInt("float_skin_night",FloatPanel.skinNight).putInt("float_lyric_bar",FloatPanel.lyricBar).putInt("float_lyric_size",FloatPanel.lyricSize);
        for(int k=0;k<FloatPanel.MAX_CELLS;k++)e.putInt("float_cell_"+k,FloatPanel.cells[k]).putInt("float_graph_"+k,FloatPanel.graphs[k]);}
    /** 기록실's store (the app's preferences): the view sets it, and the floating window when it starts without one (laps are kept from Gps). */
    public static void recordsAttach(android.content.Context c){
        final SharedPreferences rp=c.getApplicationContext().getSharedPreferences("pit_vehicle_records",0);
        Records.store(new Records.Store(){public String get(String k){try{return rp.getString(k,"");}catch(ClassCastException e){return "";}}   // a damaged file
            public void put(String k,String l){rp.edit().putString(k,l).apply();}public void clear(){rp.edit().clear().apply();}});
    }
    private static final int[] BAT_Q={Telemetry.BAT_VOLTAGE,Telemetry.BAT_SOC,Telemetry.BAT_CURRENT,Telemetry.BAT_TEMP,Telemetry.BAT_REF};
    /** Only the signals the floating window's n cells show, in an array indexed by signal that is reused (main thread only). */
    public static Telemetry.Sample[] floatSamples(int n){long now=SystemClock.elapsedRealtime();final Telemetry.Sample[] FLOAT_Q=FloatPanel.RUSH_Q;
        if(CarEngine.fresh(now))return CarEngine.state.samples;   // 데이터 엔진 4단계: the tick's snapshot (read only), not 3 × ~15 locked reads a window tick
        VehicleProfile prof=DATA.profile();   // the boot rush (no tick yet): the cells' own signals
        for(int k=0;k<n;k++){int sig=FloatPanel.signal(k,prof);if(FloatPanel.quad(sig))for(int w=0;w<4;w++){int s=FloatPanel.quadSig(sig,w);FLOAT_Q[s]=DATA.sample(s,now);}else if(sig==FloatPanel.DCT2){FLOAT_Q[Telemetry.CLUTCH_ODD]=DATA.sample(Telemetry.CLUTCH_ODD,now);FLOAT_Q[Telemetry.CLUTCH_EVEN]=DATA.sample(Telemetry.CLUTCH_EVEN,now);}   // both clutches in one cell
            else if(sig==FloatPanel.BAT4){for(int s:BAT_Q)FLOAT_Q[s]=DATA.sample(s,now);}
            else if(sig>=0&&sig<FLOAT_Q.length)FLOAT_Q[sig]=DATA.sample(sig,now);}
        if(FloatPanel.powerStrip){FLOAT_Q[Telemetry.POWER]=DATA.sample(Telemetry.POWER,now);FLOAT_Q[Telemetry.TORQUE]=DATA.sample(Telemetry.TORQUE,now);}
        FLOAT_Q[0]=DATA.sample(0,now);FLOAT_Q[8]=DATA.sample(8,now);FLOAT_Q[Telemetry.GEAR_SELECTOR]=DATA.sample(Telemetry.GEAR_SELECTOR,now);FLOAT_Q[Telemetry.HEAD_LAMP]=DATA.sample(Telemetry.HEAD_LAMP,now);return FLOAT_Q;}   // rpm and gear: the pill, 단수 중심 and 변속등 머리 show them; the headlamp: the day/night fallback
    /** '내 앱' 계기판에서 숨김: while the dashboard is on screen it asks 내 앱 to hide its edge button (again every 20 s; 내 앱 brings
     *  it back by itself 75 s after the last ask), and to bring it back when it leaves. 내 앱 decides (its option, default off). */
    private boolean dashHideSent;private long dashHideAt;
    private void dashHide(long now){
        boolean want=resumed&&getVisibility()==VISIBLE;mediaReceiver.front(want);
        if(want&&(!dashHideSent||now-dashHideAt>=20000)){dashHideSent=true;dashHideAt=now;dashHideSend(true);}
        else if(!want&&dashHideSent){dashHideSent=false;dashHideSend(false);}
    }
    private void dashHideSend(boolean on){
        try{activity.sendBroadcast(new android.content.Intent("com.veloster.carplayhub.QUICK_ENTRY_HIDE").setPackage("com.veloster.carplayhub").putExtra("hide",on).putExtra("from","dashboard"));}
        catch(RuntimeException ignored){/* 내 앱 not installed */}
    }
    /** The floating window is up (FloatService): with 엔진 사운드 = 항상 the engine sound goes on while the dashboard is away. */
    public static volatile boolean floatUp;
    private boolean soundWanted(){return !CarOutlet.phoneSounds()&&(RevPreview.held||SoundYield.wanted(soundOn,resumed&&getVisibility()==VISIBLE,resumed,floatUp,SettingsLayout.floatSound,FloatPanel.shape!=FloatPanel.OFF,SystemClock.elapsedRealtime()-pausedAt));}   // a preview plays with 엔진 사운드 off too
    private long pausedAt=-SoundYield.FLOAT_HANDOVER_MS;
    /** CarEngine's tick: starts or stops the engine sound as soundWanted says. Without the view (boot, or the view collected)
     *  the shared synth goes on its own, only with 엔진 사운드 = 항상, on the settings loadFloat read. The tick starts with the
     *  car data client, so after the boot rush (BootQuiet). */
    private static void soundTick(android.content.Context c){
        VehicleDash d=current.get();if(d!=null&&d.sound!=null){d.revCheck();d.sound.play(d.soundWanted()?soundRoute:-1);return;}
        boolean want=floatUp&&SettingsLayout.floatSound&&!CarOutlet.phoneSounds();if(!want&&floatEngine==null)return;   // never made: nothing to stop
        if(floatEngine==null)floatEngine=EngineSound.shared(c,DATA);
        if(want&&floatSoundDirty){floatSoundDirty=false;soundPrefs(c.getSharedPreferences("pit_vehicle_ui",0),floatEngine);}
        floatEngine.play(want?soundRoute:-1);
    }
    private static EngineSound floatEngine;private static volatile boolean floatSoundDirty=true;
    /** The saved 엔진 사운드 choices onto the synth (the view's applySound, from the preferences). */
    private static void soundPrefs(SharedPreferences p,EngineSound s){
        try{int[] v=new int[SOUND_KEYS.length];for(int k=0;k<v.length;k++)v[k]=Math.max(SettingsLayout.SOUND_MIN[k],Math.min(SettingsLayout.SOUND_MAX[k],p.getInt(SOUND_KEYS[k],SettingsLayout.SOUND_DEFAULT[k])));
            int b=SettingsLayout.SOUND_VOLUME;s.synth=SynthSet.vals=SynthSet.read(p.getAll());s.volume(v[0]);s.engineMix(v[SettingsLayout.SOUND_MIX-b]);
            SettingsLayout.soundMyCar=EngineSound.myCarThere();s.voice(SettingsLayout.engine(p.getInt("engine_sound_engine",0)),Math.max(0,Math.min(EngineSynth.exhausts()-1,p.getInt("engine_sound_exhaust",0))));
            s.trims(v[SettingsLayout.SOUND_POP-b],v[SettingsLayout.SOUND_TURBO-b],v[SettingsLayout.SOUND_BOV-b],v[SettingsLayout.SOUND_LEAD-b]);
            s.trialFx(v[SettingsLayout.SOUND_LIMITER-b],v[SettingsLayout.SOUND_CRACK-b],v[SettingsLayout.SOUND_BUBBLE-b],v[SettingsLayout.SOUND_POP_LEN-b]);
            EngineSound.fast=p.getBoolean("engine_sound_fast",false);EngineSound.yieldMode=Math.max(0,Math.min(SettingsLayout.SOUND_YIELDS.length-1,p.getInt("engine_sound_yield",0)));
            EngineSound.boostLevel=Math.max(0,Math.min(SettingsLayout.SOUND_BOOSTS.length-1,p.getInt("engine_sound_boost",0)));
            soundTrials(p);
            EngineSound.place=SettingsLayout.place(p.getInt("engine_sound_place",EngineSound.PLACE_AUTO));}
        catch(ClassCastException e){/* the synth's defaults */}
    }
    /** The beep without a dashboard view (at boot the window starts first, and the view can be collected after its activity
     *  goes: before 2026-11-30 the 과속 차임 and 플로팅 중 변속 알림 stayed silent then). */
    private static ShiftBeep floatBeeper;
    private static ShiftBeep beeper(android.content.Context c,VehicleDash d){if(d!=null&&d.beep!=null)return d.beep;if(floatBeeper==null)floatBeeper=new ShiftBeep(c);return floatBeeper;}
    /** The engine stream a beep rides on, or null for its own track: by what plays, not by the setting (2026-12-04: with
     *  엔진 사운드 = 계기판 and the floating window up the stream is stopped, and every beep and chime went into it unheard). */
    private static EngineSound mixPath(VehicleDash d){EngineSound s=d!=null?d.sound:floatEngine;int r=s!=null?s.route():-1;return r==0||r==EngineSound.MIX?s:null;}   // 음악과 섞기 too: the beep rides on our own channel
    // ---- 데이터 엔진 (docs ARCH_SPLIT): CarEngine's tick, once per hscan block (~12 a second, CarEngine.Pace; a 0.9 s fallback), while the car data client runs (VehicleDataClient.hold:
    // the dashboard or the floating window, after the boot rush). 4단계: the snapshot and the judging on the "car-engine" thread
    // (engineTick, published as CarEngine.state); everything the screens share — records, totals, sounds, 정비, 출력·토크, the
    // speed calibration — on the main thread once per state (engineMain). An error in either is caught and logged; the tick
    // goes on, and the screens keep the last state (the last one up to CarEngine.STALE_MS; older, read the car on their own).
    private static android.os.Handler engineLoop,mainLoop;private static android.content.Context engineCtx;private static volatile boolean engineOn;
    private static final java.util.concurrent.atomic.AtomicBoolean mainPending=new java.util.concurrent.atomic.AtomicBoolean();
    private static long engineNs,engineMaxNs,engineLogAt,mainNs,mainMaxNs;private static int engineTicks,mainRuns,errorsLogged,mainErrors;   // engine thread / main
    /** The tick runs as hscan blocks arrive (ARRIVED, CarEngine.Pace); ENGINE is the fallback when none comes for 0.9 s. */
    static final CarEngine.Pace PACE=new CarEngine.Pace();
    private static final Runnable ARRIVED=new Runnable(){public void run(){if(engineOn)engineTick();}};
    private static final Runnable ENGINE=new Runnable(){public void run(){if(!engineOn)return;long now=SystemClock.elapsedRealtime();
        if(PACE.fallbackDue(now))engineTick();engineLoop.postDelayed(this,PACE.fallbackDelay(SystemClock.elapsedRealtime()));}};
    /** An hscan block was decoded (HscanDataClient, its decoder thread): the engine ticks on it. */
    public static void hscanArrived(){hscanAt=SystemClock.elapsedRealtime();arrive();}
    private static void arrive(){android.os.Handler h=engineLoop;if(!engineOn||h==null)return;long d=PACE.arrive(SystemClock.elapsedRealtime());if(d>=0)h.postDelayed(ARRIVED,d);}
    /** The last real hscan block (not 시험용 바로가기's made-up ones): while it comes, no made-up values go in. */
    private static volatile long hscanAt=Long.MIN_VALUE/2;
    private static final Runnable MAIN=new Runnable(){public void run(){mainPending.set(false);if(!engineOn)return;long t=System.nanoTime();
        try{engineMain();}catch(Throwable e){if(mainErrors++%100==0)android.util.Log.e("VehicleDash","ENGINE main part failed ("+mainErrors+")",e);}
        long took=System.nanoTime()-t;mainNs+=took;mainMaxNs=Math.max(mainMaxNs,took);mainRuns++;}};
    /** Starts or stops the tick (main thread) and GPS with it (circuit laps, the speed calibration, 택시 areas): whoever holds the
     *  car data, dashboard or floating window. Stopping lets the engine sound go (soundTick). */
    public static void engine(android.content.Context c,boolean on){
        engineCtx=c.getApplicationContext();
        if(engineLoop==null){android.os.HandlerThread t=new android.os.HandlerThread("car-engine");t.start();engineLoop=new android.os.Handler(t.getLooper());mainLoop=new android.os.Handler(android.os.Looper.getMainLooper());}   // made at the first start: after the boot rush
        if(engineOn&&!on){engineOffAt=SystemClock.elapsedRealtime();laneSet=-1;}   // laneLog says how long at the next start
        engineOn=on;engineLoop.removeCallbacks(ENGINE);engineLoop.removeCallbacks(ARRIVED);PACE.ticked(Long.MIN_VALUE/2);   // pending cleared: a stopped engine dropped its queued tick
        if(on)engineLoop.post(ENGINE);else soundTick(engineCtx);
        if(ArtCache.shared==null)ArtCache.shared=new ArtCache(new java.io.File(engineCtx.getFilesDir(),"art"));   // album art by track
        if(CarOutlet.artSource==null)CarOutlet.artSource=new CarOutlet.ArtSource(){public byte[] jpeg(String k){return ArtworkLoader.forPhone(engineCtx,k,mediaState.snapshot(SystemClock.elapsedRealtime()));}};   // the car's art to the phone (artreq, issue #11)
        if(!on){SpeedCamReader.set(false);mediaLog(true);}
        if(on)accWatch(engineCtx);   // 주행 요약: ACC off ends the drive
        if(on)peakStore(engineCtx);else if(peakStore!=null){peakStore.save();ClusterRenderer.TAXI.kept(true);}
        inputLog(on);outlet(on);if(on)CarBtOut.watch(engineCtx);CarBtOut.set(on);if(!on){cfgWatch(engineCtx,false);mediaStop();}
        if(on)afterFirstFrame(ENGINE_LATER);   // after the outlets open: with no dashboard opening (the floating window alone) it runs right here, and before them the phone got empty settings and no track
        if(on)PitRenderer.stillOn=!new java.io.File(android.os.Environment.getExternalStorageDirectory(),"i30pd_nostill").exists();   // still pages off, to compare in the car
        if(on)vsyncOn=!new java.io.File(android.os.Environment.getExternalStorageDirectory(),"i30pd_novsync").exists();   // in step with the display (VsyncPace) off
        if(on)dataFrames=!new java.io.File(android.os.Environment.getExternalStorageDirectory(),"i30pd_alwaysdraw").exists();   // every tick draws (새 값 올 때 그리기 off), to compare in the car
        Gps.hold(engineCtx,ENGINE,on);
        if(!on)TbtReader.hold(TbtReader.OUTLET,false);   // the phone's guidance (naviOut) goes with the car data
        android.util.Log.i("VehicleDash","ENGINE "+(on?"start":"stop"));
    }
    /** 시작 (speed_start 12-20): the car data's start that no first frame needs — 폰 업데이트's result, the phone's settings and
     *  track line, 내비 목적지 · 검색, the sound pack, 단속 카메라, the tunnel / ADAS receiver — after the dashboard's first frame (afterFirstFrame), still started. */
    private static final Runnable ENGINE_LATER=new Runnable(){public void run(){
        if(!engineOn)return;
        BtInstall.start(engineCtx);   // 폰으로 차 앱 업데이트: a result left by the last process, this APK's sha256
        boolean link=CarOutlet.open||CarOutlet.btOpen;cfgWatch(engineCtx,link);if(link)mediaReceiver.start(engineCtx);   // the phone's settings and track line
        if(NaviDest.sink==null){NaviDest.data=DATA;NaviDest.sink=new NaviDest.Sink(){   // 내비 목적지 from the phone (from upstream 7c68a868 NaviDestination)
            final android.content.ComponentName to=new android.content.ComponentName(NaviDest.PACKAGE,NaviDest.RECEIVER);
            public long now(){return SystemClock.elapsedRealtime();}
            public boolean present(){try{android.content.pm.ActivityInfo r=engineCtx.getPackageManager().getReceiverInfo(to,0);return r.enabled&&r.exported&&r.applicationInfo.enabled;}
                catch(android.content.pm.PackageManager.NameNotFoundException|RuntimeException e){return false;}}
            public boolean send(NaviDest d){android.content.Intent i=new android.content.Intent(d.action()).setComponent(to);Object[] x=d.extras();
                for(int k=0;k<x.length;k+=2){if(x[k+1] instanceof Integer)i.putExtra(NaviDest.EXTRA+x[k],((Integer)x[k+1]).intValue());else i.putExtra(NaviDest.EXTRA+x[k],(String)x[k+1]);}
                engineCtx.sendBroadcast(i);android.util.Log.i("VehicleDash","NAVI dest "+(d.way?"way":d.route?"route":"search")+" sent");return true;}};}
        if(NaviSearch.finder==null)NaviSearch.finder=naviFinder(engineCtx);
        EnginePackIn.use(engineCtx.getFilesDir());   // 녹음 엔진음 음원팩 from the phone
        modelPack(engineCtx);
        SpeedCamReader.set(true);   // 단속 카메라 · 구간단속 from the navi's log, with the car data (not the screen)
        tunnelWatch(engineCtx);   // 터널 내기 알림: the navigation's tunnel, the dashboard up or not
    }};
    private static boolean opening;private static final java.util.ArrayList<Runnable> LATER=new java.util.ArrayList<Runnable>();
    private static final Runnable FLUSH=new Runnable(){public void run(){
        opening=false;Runnable[] r=LATER.toArray(new Runnable[0]);LATER.clear();for(Runnable x:r)try{x.run();}catch(RuntimeException e){android.util.Log.w("VehicleDash","LATER failed: "+e);}}};   // one failing later start does not stop the rest (issue #14)
    /** The dashboard activity is being made: afterFirstFrame waits for its first frame (at most 3 s). Main thread. */
    public static void opening(){
        opening=true;android.os.Handler h=new android.os.Handler(android.os.Looper.getMainLooper());h.removeCallbacks(FLUSH);h.postDelayed(FLUSH,3000);}
    /** r after the opening dashboard's first frame, or now (no dashboard opening: the floating window, a later resume). Main thread. */
    static void afterFirstFrame(Runnable r){if(opening){if(!LATER.contains(r))LATER.add(r);}else r.run();}
    /** 내비 검색 (from upstream 3a23e795 NaviSearch): the words to the navi's voice search receiver, wait until its result table
     *  has been quiet 350 ms (it empties it, then writes row by row; the first search after boot ~2.6 s in the Veloster), then
     *  `content query` as root (amossu: the provider is not exported). A fixed command: the words never reach the shell. */
    private static NaviSearch.Finder naviFinder(final android.content.Context ctx){return new NaviSearch.Finder(){
        final android.content.ComponentName vr=new android.content.ComponentName(NaviSearch.PACKAGE,NaviSearch.RECEIVER);
        final android.net.Uri table=android.net.Uri.parse(NaviSearch.TABLE);
        public long now(){return SystemClock.elapsedRealtime();}
        public boolean present(){
            if(!new java.io.File(FontManager.AMOSSU).exists())return false;
            try{android.content.pm.ActivityInfo r=ctx.getPackageManager().getReceiverInfo(vr,0);return r.enabled&&r.exported&&r.applicationInfo.enabled;}
            catch(android.content.pm.PackageManager.NameNotFoundException|RuntimeException e){return false;}}
        public String find(String q){
            final long[] changed={0};
            android.database.ContentObserver watch=new android.database.ContentObserver(new android.os.Handler(android.os.Looper.getMainLooper())){
                @Override public void onChange(boolean self){synchronized(changed){changed[0]=SystemClock.elapsedRealtime();}}};
            try{ctx.getContentResolver().registerContentObserver(table,true,watch);}catch(RuntimeException refused){return "UNAVAILABLE";}
            try{
                ctx.sendBroadcast(new android.content.Intent(NaviSearch.ACTION).setComponent(vr).putExtra("Value1",q).putExtra("Value2",0));
                long end=SystemClock.elapsedRealtime()+5500;
                while(true){long at;synchronized(changed){at=changed[0];}long t=SystemClock.elapsedRealtime();
                    if(at!=0&&t-at>=350)break;
                    if(t>end){android.util.Log.i("VehicleDash","NAVI search "+(at==0?"timeout":"busy"));return at==0?"TIMEOUT":"BUSY";}
                    SystemClock.sleep(80);}
            }finally{try{ctx.getContentResolver().unregisterContentObserver(watch);}catch(RuntimeException ignored){}}
            StringBuilder cols=new StringBuilder();for(String c:NaviSearch.COLUMNS)cols.append(cols.length()>0?":":"").append(c);
            try{String out=FontManager.root("-c","export LD_LIBRARY_PATH=/vendor/lib:/system/lib; content query --uri "+NaviSearch.TABLE+" --projection "+cols);
                android.util.Log.i("VehicleDash","NAVI search rows "+(out.split("\nRow: ",-1).length-1+(out.startsWith("Row: ")?1:0)));return out;}
            catch(Exception e){android.util.Log.i("VehicleDash","NAVI search failed "+e);return "FAILED";}
        }};}
    // ---- 시동 끈 뒤 주행 요약 (TripSummary, owner 12-11): summed in engineMain, ended at ACC off, kept and sent to the phone ----
    static final TripSummary TRIP=new TripSummary();private static long sumsAt=Long.MIN_VALUE/2,peaksAt=Long.MIN_VALUE/2;
    private static android.content.BroadcastReceiver accRx;
    /** The stock ACC status (sticky, from the system: 0 ACCON, 6 DELAYMODE = ACC off, 7 PRESYSTEMOFF, 255 OFF; the power
     *  goes 3 min + 6 s after 6, logs 2026-08..11; the stock BT drops the phone ~5 s after 6). Registered once, for the
     *  process's life; the kept drives go to the outlet from here too. Main thread. */
    private static void accWatch(android.content.Context c){
        if(accRx!=null)return;
        CarOutlet.trips(TripSummary.outLine(c.getSharedPreferences("trip_sum",0).getString("kept",null)));
        accRx=new android.content.BroadcastReceiver(){@Override public void onReceive(android.content.Context x,android.content.Intent i){
            if(isInitialStickyBroadcast())return;int st=ObdLive.accOf(i);
            android.util.Log.i("VehicleDash","TRIP acc "+st+(TRIP.active()?" (driving)":""));
            if((st==6||st==7||st==255)&&peakStore!=null){peakStore.save();ClusterRenderer.TAXI.kept(true);}
            if(st==6||st==7||st==255)tripEnd(TRIP.end(System.currentTimeMillis()),"acc off");}};
        try{c.registerReceiver(accRx,new android.content.IntentFilter(ObdLive.ACC_ACTION));}catch(RuntimeException e){android.util.Log.w("VehicleDash","TRIP acc: "+e);}
    }
    /** 최고값 이어 가기 (PeakStore): made at the car data's first start, for the process's life. */
    private static PeakStore peakStore;private static TaxiKeep taxiKeep;
    private static void peakStore(android.content.Context c){
        if(peakStore!=null)return;
        final PeakStore s=peakStore=new PeakStore(new java.io.File(c.getFilesDir(),"peaks"),CarEngine.stats,new PeakStore.Boot(){public String id(){return FontManager.bootId();}},SystemClock.elapsedRealtime());
        ClusterRenderer.TAXI.keep(taxiKeep=new TaxiKeep(new java.io.File(c.getFilesDir(),"taxi"),new java.io.File(c.getApplicationInfo().sourceDir)));   // 택시 운행 이어 가기
        final Thread.UncaughtExceptionHandler was=Thread.getDefaultUncaughtExceptionHandler();
        if(was!=null)Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler(){public void uncaughtException(Thread t,Throwable e){try{s.last(300);}finally{was.uncaughtException(t,e);}}});
    }
    // ---- 터널 내기 알림 (TunnelAlert, item 291) ----
    static final String TUNNEL_ACTION="com.mnsoft.navi.notify.tunnel.enter_state",NAVI_RAW="com.veloster.navi.RAW";
    private static android.content.BroadcastReceiver tunnelRx;private static final int[] TUN_SEG=new int[3];
    /** The stock navigation's enter_state (boolean "state", no patch) and the patch v2's ADAS horizon (RoadAhead: here, not in
     *  NaviHud, so the floating window has it too). Registered once, for the process's life, like accWatch. Main thread. */
    private static void tunnelWatch(android.content.Context c){
        if(tunnelRx!=null)return;
        tunnelRx=new android.content.BroadcastReceiver(){@Override public void onReceive(android.content.Context x,android.content.Intent i){
            long now=SystemClock.elapsedRealtime();
            if(NAVI_RAW.equals(i.getAction())){if("A".equals(i.getStringExtra("src")))RoadAhead.shared().adas(i.getIntExtra("type",-1),i.getByteArrayExtra("data"),now);return;}
            if(isInitialStickyBroadcast())return;
            TunnelAlert.shared().stock(i.getBooleanExtra("state",false),now);}};
        android.content.IntentFilter f=new android.content.IntentFilter(NAVI_RAW);if(TunnelAlert.ENABLED)f.addAction(TUNNEL_ACTION);   // the ADAS horizon always (NaviHud no longer takes it)
        try{c.registerReceiver(tunnelRx,f);}catch(RuntimeException e){android.util.Log.w("VehicleDash","TUNNEL watch: "+e);}
    }
    /** One engine state: the tunnel decision (TunnelAlert), each one logged as a "TUNNEL ..." line. */
    private static void tunnelTick(Telemetry.Sample[] s,long now){
        if(!TunnelAlert.ENABLED||!TunnelAlert.on)return;   // 보류 (owner 12-16)
        Telemetry.Sample v=s[7];boolean front=DATA.frontDefrost&&Math.abs(now-DATA.frontDefrostAt)<5000;
        String l=TunnelAlert.shared().update(now,v!=null&&v.valid?v.value:Float.NaN,front,RoadAhead.shared().tunnel(now,TUN_SEG)?TUN_SEG:null);
        if(l!=null)android.util.Log.i("VehicleDash",l);
    }
    /** An ended drive (null: nothing driven): on top of the kept ones, and out to a phone now. */
    private static void tripEnd(String line,String why){
        if(line==null)return;
        SharedPreferences p=engineCtx.getSharedPreferences("trip_sum",0);String kept=TripSummary.keep(p.getString("kept",null),line);
        p.edit().putString("kept",kept).apply();CarOutlet.trips(TripSummary.outLine(kept));
        android.util.Log.i("VehicleDash","TRIP end ("+why+"): "+TripSummary.log(line));
        ShiftCoach co=CarEngine.stats.coach;   // 다운시프트 맞춤 기록 (C3): the drive's average into 기록실, then a new drive
        if(co.downs>0)android.util.Log.i("VehicleDash","DOWNS drive "+co.downs+", matched "+co.downsMatched+", avg "+Math.round(co.downAvg())+" rpm"+(co.downs>=ShiftCoach.MIN_DOWNS?", kept":""));
        if(co.downs>=ShiftCoach.MIN_DOWNS)Records.add(Records.DOWN,co.downAvg(),co.downsMatched+"/"+co.downs);
        co.newDrive();
    }
    /** While an outlet is up: the screen settings a second display follows (CarOutlet.config), read once and then only from
     *  the preferences' change callbacks (main thread, at a settings save), never polled. Held here: the callback is weak. */
    private static android.content.SharedPreferences.OnSharedPreferenceChangeListener cfgWatch;
    private static void cfgWatch(final android.content.Context c,boolean on){
        final SharedPreferences ui=c.getSharedPreferences("pit_vehicle_ui",0),lang=c.getSharedPreferences("ui_language",0);
        if(on==(cfgWatch!=null))return;
        if(!on){ui.unregisterOnSharedPreferenceChangeListener(cfgWatch);lang.unregisterOnSharedPreferenceChangeListener(cfgWatch);cfgWatch=null;return;}
        cfgWatch=new android.content.SharedPreferences.OnSharedPreferenceChangeListener(){public void onSharedPreferenceChanged(SharedPreferences p,String k){
            if(p==lang||CarOutlet.synced(k)||CarModel.ICON_KEY.equals(k)||CarSense.PICK.equals(k)||CarSense.SEEN.equals(k)||GearRatios.KEY.equals(k)&&CarModel.current()!=CarModel.PD)CarOutlet.config(ui.getAll(),com.veloster.i18n.LanguageSettings.selection(c));}};
        ui.registerOnSharedPreferenceChangeListener(cfgWatch);lang.registerOnSharedPreferenceChangeListener(cfgWatch);
        CarOutlet.config(ui.getAll(),com.veloster.i18n.LanguageSettings.selection(c));
    }
    /** 데이터 엔진 6단계: CarOutlet on the local socket "i30pd_engine" while /sdcard/i30pd_engine_out exists (looked at when the
     *  tick starts; off by default). The Pi or a phone reads it through `adb forward tcp:7310 localabstract:i30pd_engine`. */
    private static volatile android.net.LocalServerSocket outletServer;private static final java.util.concurrent.atomic.AtomicInteger outletClients=new java.util.concurrent.atomic.AtomicInteger();   // ++/-- from several client threads
    private static void outlet(boolean on){
        boolean want=on&&new java.io.File(android.os.Environment.getExternalStorageDirectory(),"i30pd_engine_out").exists();
        if(want==(outletServer!=null))return;
        if(!want){CarOutlet.open=false;android.net.LocalServerSocket ss=outletServer;outletServer=null;
            android.net.LocalSocket wake=new android.net.LocalSocket();
            try{wake.connect(new android.net.LocalSocketAddress(CarOutlet.NAME));}catch(java.io.IOException e){/* wakes accept() (close alone does not on 4.2) */}
            finally{try{wake.close();}catch(java.io.IOException e){/* never opened */}}
            try{ss.close();}catch(java.io.IOException e){}android.util.Log.i("VehicleDash","ENGINE outlet off");return;}
        try{final android.net.LocalServerSocket ss=new android.net.LocalServerSocket(CarOutlet.NAME);outletServer=ss;CarOutlet.open=true;
            new Thread("car-outlet"){public void run(){
                while(outletServer==ss){   // its own socket: turned off and on again, the old thread spun on its closed one
                    try{final android.net.LocalSocket c=ss.accept();
                        if(outletServer!=ss||outletClients.get()>=CarOutlet.MAX_CLIENTS){c.close();continue;}
                        outletClients.incrementAndGet();new Thread("car-outlet-client"){public void run(){try{CarOutlet.stream(c.getInputStream(),c.getOutputStream(),false);}catch(java.io.IOException e){/* gone */}finally{outletClients.decrementAndGet();try{c.close();}catch(java.io.IOException e){}}}}.start();}
                    catch(java.io.IOException e){if(outletServer!=ss)return;}}
            }}.start();
            android.util.Log.i("VehicleDash","ENGINE outlet on: localabstract:"+CarOutlet.NAME);}
        catch(java.io.IOException e){outletServer=null;CarOutlet.open=false;android.util.Log.w("VehicleDash","ENGINE outlet: "+e);}
    }
    /** 데이터 엔진 5단계: the engine's inputs to /sdcard/i30pd_engine_in.bin while /sdcard/i30pd_engine_rec exists (adb shell touch;
     *  looked at when the tick starts), rotated to .1.bin at InputLog.MAX. Off by default. */
    private static void inputLog(boolean on){
        java.io.File sd=android.os.Environment.getExternalStorageDirectory();
        if(!on||!new java.io.File(sd,"i30pd_engine_rec").exists()){InputLog.close();return;}
        if(InputLog.on())return;
        try{java.io.File f=new java.io.File(sd,"i30pd_engine_in.bin");if(f.length()>=InputLog.MAX)f.renameTo(new java.io.File(sd,"i30pd_engine_in.1.bin"));
            InputLog.open(new java.io.FileOutputStream(f,true));android.util.Log.i("VehicleDash","ENGINE input log on: "+f);}
        catch(java.io.IOException e){android.util.Log.w("VehicleDash","ENGINE input log: "+e);}
    }
    /** 정비 reminder due while the dashboard was away: the floating window shows it (FloatService), once. */
    private static volatile String maintPending;
    public static String maintReminder(){String t=maintPending;maintPending=null;return t;}
    /** The engine thread's half: snapshot, judging, publish; then the main thread's half once (coalesced: a busy main thread
     *  takes the latest state, not a queue of them). */
    private static int gradeWas;private static long gradeLogAt;
    private static void engineTick(){
        long t0=System.nanoTime(),now=SystemClock.elapsedRealtime();
        PACE.ticked(now);CarEngine.tick(DATA,now,shiftTarget);
        if(mainPending.compareAndSet(false,true))mainLoop.post(MAIN);
        {int z=Grade.zeroState;if(z!=gradeWas){gradeWas=z;   // a stop long enough to judge the slope: what the sensor says there (실차 확인), once a minute at most
            if(z>=Grade.TILTED&&(gradeLogAt==0||now-gradeLogAt>=60000)){gradeLogAt=now;android.util.Log.i("VehicleDash","GRADE stop raw "+Fmt.f("%+.2f",Grade.zeroRaw)+" % zero "+Fmt.f("%+.2f",Grade.zero)+" %");}}}
        long took=System.nanoTime()-t0;engineNs+=took;engineMaxNs=Math.max(engineMaxNs,took);engineTicks++;
        try{int er=CarEngine.errors;if(er!=errorsLogged&&(errorsLogged==0||now-engineLogAt>=60000)){errorsLogged=er;android.util.Log.e("VehicleDash","ENGINE tick failed ("+er+")",CarEngine.lastError);}
            if(now-engineLogAt>=60000){if(InputLog.full()){InputLog.close();inputLog(true);}   // rotate
                if(engineLogAt>0)android.util.Log.i("VehicleDash",String.format(java.util.Locale.US,"ENGINE tick_ms=%.2f/%.2f ticks=%d main_ms=%.2f/%.2f runs=%d errors=%d/%d sounds=%d/%d/%d",
                    engineNs/1e6f/Math.max(1,engineTicks),engineMaxNs/1e6f,engineTicks,mainNs/1e6f/Math.max(1,mainRuns),mainMaxNs/1e6f,mainRuns,CarEngine.errors,mainErrors,beepsRung,downsRung,chimesRung));
                engineLogAt=now;engineNs=0;engineMaxNs=0;engineTicks=0;mainNs=0;mainMaxNs=0;mainRuns=0;beepsRung=0;downsRung=0;chimesRung=0;}}
        catch(Throwable e){android.util.Log.w("VehicleDash","ENGINE log: "+e);}
    }
    /** Sounds rung since the last ENGINE line (main thread writes, engine thread reads: a count off by one is fine). */
    private static volatile int beepsRung,downsRung,chimesRung;
    /** The DPF chime sounds until then: the speed chime waits (mixed into the engine sound it would cut it off). Main thread. */
    private static long dpfUntil=Long.MIN_VALUE;
    /** One line per sound actually started (the cues have their own gaps: 1.5 s beep, 0.8 s downshift, chime once per crossing):
     *  the only trace a beep leaves, 12-04 the car test could not tell from the log whether they rang. */
    private static void soundLog(String what,CarEngine.CarState st,VehicleDash d,boolean shown){
        Telemetry.Sample g=st.samples[8],v=st.samples[7],r=st.samples[0];
        android.util.Log.i("VehicleDash","SOUND "+what+": gear "+(g.valid?String.valueOf((int)g.value):"-")+", "+(v.valid?String.valueOf(Math.round(v.value)):"-")+" km/h, "
            +(r.valid?String.valueOf(Math.round(r.value)):"-")+" rpm, via "+(shown?"dashboard":d==null?"float (no dashboard view)":"float"));
    }
    /** The main thread's half: the state's records and edges (CarEngine.onMain), the sounds, the totals, 정비, 출력·토크. */
    private static void engineMain(){
        VehicleDash d=current.get();
        CarEngine.CarState st=CarEngine.state;
        if(!CarEngine.onMain(st,downScope,d!=null?d.screen:FloatPanel.screen,downSounds))return;
        if(d!=null)d.dataWake();   // 새 값 올 때 그리기
        long now=st.at;boolean shown=d!=null&&d.resumed&&d.getVisibility()==VISIBLE,away=d==null||!d.resumed;
        // the shift beep and the downshift sounds: the dashboard up, or away with 플로팅 중 변속 알림 (floatBeep holds only with the beep on)
        if(shown||away&&SettingsLayout.floatBeep){
            if(CarEngine.beep&&beepOn&&beeper(engineCtx,d).play(mixPath(d),beepSound,beepVol/100f)){beepsRung++;laneCut(now);soundLog("shift beep",st,d,shown);}
            if(CarEngine.downSound>=0&&beeper(engineCtx,d).play(mixPath(d),CarEngine.downSound,beepVol/100f)){downsRung++;laneCut(now);soundLog("downshift to "+CarEngine.downGear,st,d,shown);}}
        SettingsLayout.diesel=st.profile.fuel==VehicleProfile.Fuel.DIESEL;
        if(CarSense.dirty()&&engineCtx!=null)engineCtx.getSharedPreferences("pit_vehicle_ui",0).edit().putString(CarSense.SEEN,CarSense.seen()).apply();   // 차 구성 인식: at once at the next start
        {int k=CarEngine.dpf.due();   // DPF 재생 알림: like the speed chime (another app in front too), but one ring, so before it; a shift sound of this state goes first
         if(k!=0&&(shown||away)&&!CarEngine.beep&&CarEngine.downSound<0&&beeper(engineCtx,d).playChime(mixPath(d),k==DpfChime.START?DpfChime.START_SOUND:DpfChime.END_SOUND,SettingsLayout.fxVol/100f)){
             CarEngine.dpf.rang(System.currentTimeMillis());dpfUntil=now+Chimes.MS[DpfChime.START_SOUND];soundLog("dpf "+(k==DpfChime.START?"start":"end"),st,d,shown);}}
        if(LaneOff.due(st.laneOffs,now)){   // 차로 보조 해제음: as the DPF chime
            EngineSound mix=mixPath(d);LaneOff.no=now<dpfUntil?"another chime":!(shown||away)?"view hidden":CarEngine.beep||CarEngine.downSound>=0?"shift sound":"track busy";
            if(now>=dpfUntil&&(shown||away)&&!CarEngine.beep&&CarEngine.downSound<0){ShiftBeep.fault=null;if(beeper(engineCtx,d).playChime(mix,LaneOff.FIRST+LaneOff.sound-1,LaneOff.vol/100f,LaneOff.beside)){
                LaneOff.rang((mix!=null?"in the engine sound, yield "+EngineSound.yieldMode:LaneOff.beside?"beside the music":"own track")+", "+(shown?"dashboard":d==null?"no view":"behind"));
                dpfUntil=laneUntil=now+Chimes.MS[LaneOff.FIRST+LaneOff.sound-1];soundLog("lane assist off",st,d,shown);}}}
        {int g=CarEngine.gear.due();   // 기어 음성: as the DPF chime, after it and the 해제음
         if(g>=0&&now>=dpfUntil&&(shown||away)&&!CarEngine.beep&&CarEngine.downSound<0){int ms=beeper(engineCtx,d).playGear(mixPath(d),GearVoice.lang,g,SettingsLayout.fxVol/100f);
             if(ms>0){CarEngine.gear.said();dpfUntil=now+ms;soundLog("gear voice "+GearVoice.WORDS.charAt(g),st,d,shown);}}}
        if(CarEngine.chimeDue&&now>=dpfUntil&&(shown||away)&&beeper(engineCtx,d).playChime(mixPath(d),SpeedChime.sound,SettingsLayout.fxVol/100f)){CarEngine.chime.rang(now);chimesRung++;soundLog("speed chime",st,d,shown);}   // 과속 차임
        if(!ObdOnly.on)tripEnd(TRIP.feed(st.samples,now,System.currentTimeMillis()),"engine away");TRIP.publish();ClusterRenderer.meters(st.samples,st.profile,now);   // 주행 요약: the sums (nothing made per state); its km is every screen's TRIP; then 택시 fare, 에코 (데이터 엔진 3단계)
        {String n=taxiKeep==null?null:taxiKeep.note;if(n!=null){taxiKeep.note=null;android.util.Log.i("VehicleDash",n);}}
        if(CarOutlet.open||CarOutlet.btOpen){taxiOut(now);editsOut(st.samples,now);mediaOut(now);dragOut();naviOut(now);CarOutlet.lane(CarOutlet.clients.get()>0?CruiseLane.marks(st.cruise,st.lane):0,now);}
        Wx.tick(st.samples,System.currentTimeMillis(),now);   // 날씨 · 노면 결빙: once a second, with or without a phone
        tunnelTick(st.samples,now);   // 터널 내기 알림
        laneLog(now);laneMarkLog(st,shown);cruiseLog();   // 크루즈 · 차로 기록
        mediaLog(false);
        {int was=WhyLog.SHARED.now();long len=WhyLog.SHARED.note(st.why,System.currentTimeMillis());   // '—' 이유 기록 (설정 → 진단 → 연결 상태)
         if(was!=st.why)android.util.Log.i("VehicleDash","WHY "+WHY_LOG[st.why]+(was!=0?" (was "+WHY_LOG[was]+", "+len/1000+" s)":""));}
        if((CarOutlet.open||CarOutlet.btOpen)&&CarOutlet.clients.get()>0&&(now<sumsAt||now-sumsAt>=1000)){sumsAt=now;CarOutlet.sums(CarSums.line());}   // the phone's TRIP · 에코 · 기록 numbers: the car's, once a second at most (all_dup 3A)
        {Telemetry.Sample v=st.samples[7];BtInstall.tick(v!=null&&v.valid?v.value:Float.NaN);}   // 차 업데이트: asks at 정차 only
        soundTick(engineCtx);
        {float r=CarEngine.speedCal.ratio();int n=CarEngine.speedCal.samples();
         if(speedCalSavedN>=0&&!Float.isNaN(r)&&n!=speedCalSavedN&&now-speedCalSavedAt>60000){speedCalSavedAt=now;speedCalSavedN=n;
             engineCtx.getSharedPreferences("pit_vehicle_ui",0).edit().putFloat("speed_cal_ratio",r).putInt("speed_cal_samples",n).apply();}}
        DATA.dpfRegenKeep(regenStore(engineCtx.getSharedPreferences("pit_vehicle_ui",0)));   // 마지막 DPF 재생
        CarEngine.stats.ratios.keep(ratioStore(engineCtx.getSharedPreferences("pit_vehicle_ui",0)),st.profile,now);   // 배운 기어비 (owner 12-13): kept for the next start, once a minute when it moved
        String mt=maintTick(st.samples,now);if(mt!=null&&away)maintPending=mt;
        if(shown&&(d.newsArmed||d.newsDlg!=null||d.guide!=null))d.newsTick(st.samples);   // 처음 쓰는 법, 업데이트 내역: once after an update, the dashboard opened while stopped
        if(CarOutlet.peakClear){CarOutlet.peakClear=false;Peaks.clear();peaksAt=Long.MIN_VALUE/2;}   // the phone's 최고값 지우기
        Peaks.feed(st.samples,now);if(peakStore!=null){peakStore.tick(now);
            if(peakStore.wentOn>=0){android.util.Log.i("VehicleDash","PEAKS went on, last read "+peakStore.wentOn/1000+" s before");peakStore.wentOn=-1;}}   // 최고값: 플로팅, 전체 조망 and 기록, whatever is on show; kept for a restart
        if(CarOutlet.clients.get()==0){CarOutlet.peaks(null);peaksAt=Long.MIN_VALUE/2;}   // no phone: the next one gets the peaks as they are then, at once
        else if(now<peaksAt||now-peaksAt>=1000){peaksAt=now;CarOutlet.peaks(Peaks.line());}   // the phone's 최고값: looked at once a second, sent when one changed
        if(!away&&FloatPanel.shape!=FloatPanel.OFF)FloatPanel.track(FloatPanel.count,st.samples,st.profile,now);   // the window's line graphs go on while it is down (its own tick records them when up)
    }
    private static long laneUntil=Long.MIN_VALUE/2,engineOffAt;private static int laneSet=-1;
    /** A shift sound came while the 해제음 still sounds: in the engine sound's stream it takes its place. */
    private static void laneCut(long now){if(now<laneUntil){laneUntil=Long.MIN_VALUE/2;LaneOff.out="cut by a shift sound";}}
    /** What became of a 해제음, beside CruiseLane's judgement in scc_lane.log ("| snd "): the choice at the engine's start and when changed, rung or why not. */
    private static void laneLog(long now){
        if(!SettingsLayout.CRUISE_LANE)return;
        int k=LaneOff.sound*1000+LaneOff.vol;
        if(k!=laneSet){laneSet=k;DATA.cruiseSay("set "+LaneOff.sound+" vol "+LaneOff.vol+", "+com.veloster.diagnostics.ErrorLog.version+(engineOffAt>0?", "+(SystemClock.elapsedRealtime()-engineOffAt)/1000+" s without the engine":""),now);engineOffAt=0;}
        String s=LaneOff.out();if(s!=null)DATA.cruiseSay(s,now);
        s=ShiftBeep.fault;if(s!=null&&now<laneUntil+1000){ShiftBeep.fault=null;DATA.cruiseSay("own track: "+s,now);}
    }
    private static int laneShown;
    /** 풀림 표시 came or went, in scc_lane.log ("| mark "): lines and 꺼짐, and where the screen was; what ended 꺼짐. */
    private static void laneMarkLog(CarEngine.CarState st,boolean shown){
        int k=(PitRenderer.laneSides(st,st.at)>0?1:0)|(PitRenderer.laneLeft(st)?2:0);if(k==laneShown)return;
        DATA.markSay((k==0?"none":k==1?"lines":k==2?"off":"lines + off")+((laneShown&~k&2)==0?"":PitRenderer.cruiseMark==PitRenderer.CRUISE_OFF?", option off":", "+DATA.laneEnded())
            +(shown?", dashboard":FloatPanel.shape!=FloatPanel.OFF?", float":", no view"),st.at);laneShown=k;
    }
    private static long cruiseAt;private static boolean cruiseSaid;
    /** CruiseLane's lines to its file, every 2 s at most and only when a value changed; written off this thread. */
    private static void cruiseLog(){
        long now=SystemClock.elapsedRealtime();if(!SettingsLayout.CRUISE_LANE||now-cruiseAt<2000)return;cruiseAt=now;
        final java.util.List<String> l=DATA.cruiseLines(now,System.currentTimeMillis());if(l==null)return;
        try{android.os.AsyncTask.SERIAL_EXECUTOR.execute(new Runnable(){public void run(){
            try{CruiseLane.write(new java.io.File(android.os.Environment.getExternalStorageDirectory(),SettingsBackup.DIR),l,CruiseLane.MAX_B);}
            catch(java.io.IOException e){if(!cruiseSaid){cruiseSaid=true;android.util.Log.w("VehicleDash","CRUISE file: "+e);}}
        }});}catch(java.util.concurrent.RejectedExecutionException e){/* the next change tells more */}
    }
    private static final long MEDIA_LOG_MS=30000;private static long mediaLogAt;private static boolean mediaLogSaid,mediaLogHead;
    /** MediaLog's rows to its file, every MEDIA_LOG_MS and when the engine stops; made into text and written on BEHIND. Test builds only. */
    private static void mediaLog(boolean last){
        MediaLog.on=com.veloster.diagnostics.ErrorLog.version.contains("test-");
        final long now=SystemClock.elapsedRealtime();if(!MediaLog.on||!last&&now-mediaLogAt<MEDIA_LOG_MS)return;mediaLogAt=now;
        final java.util.List<long[]> r=MediaLog.take();if(r==null)return;final long wall=System.currentTimeMillis();
        BEHIND.execute(new Runnable(){public void run(){
            java.util.List<String> l=MediaLog.text(r,now,wall);if(!mediaLogHead){mediaLogHead=true;l.add(0,"# "+com.veloster.diagnostics.ErrorLog.version);}
            try{CruiseLane.write(new java.io.File(android.os.Environment.getExternalStorageDirectory(),SettingsBackup.DIR),MediaLog.FILE,MediaLog.OLD,MediaLog.HEAD,l,MediaLog.MAX_B);}
            catch(java.io.IOException e){if(!mediaLogSaid){mediaLogSaid=true;android.util.Log.w("VehicleDash","MEDIA file: "+e);}}
        }});
    }
    /** The WHY log line's words for CarEngine.WHY (ASCII, for the Pi's readers). */
    static final String[] WHY_LOG={"none","hscan","obd","link"};
    private static long naviAt=Long.MIN_VALUE/2;
    /** The outlet's guidance line for the phone's HUD pages (CarOutlet.naviLine), twice a second while a client reads; the
     *  cluster dump is read for it then too, the dashboard up or not (TbtReader.hold). Sent only when it changed. */
    static void naviOut(long now){
        if(now-naviAt<500&&now>=naviAt)return;naviAt=now;
        boolean any=CarOutlet.clients.get()>0;TbtReader.hold(TbtReader.OUTLET,any);
        if(!any){CarOutlet.navi(CarOutlet.NAVI_NONE);return;}   // no phone: forget the guidance, else the next link's first line was an old drive's turn (12-18)
        String l=CarOutlet.naviLine(Tbt.current(now),SpeedCam.current(now));CarOutlet.navi(l);
        boolean on=!l.equals(CarOutlet.NAVI_NONE);if(on!=naviOn){naviOn=on;android.util.Log.i("VehicleDash","NAVI out "+(on?"on: "+l:"off"));}   // 실차: guidance began / ended for the phone
    }
    private static boolean naviOn;
    private static int taxiStatus=-1;private static long taxiAt;
    /** The outlet's taxi meter: the phone's presses (a tap on the 운행 button or the receipt), then the meter's line, at once
     *  when 운행·종료 changed and at most once a second otherwise (CarOutlet.taxi). Main thread, like the screen's taps. */
    static void taxiOut(long now){
        for(String a;(a=CarOutlet.taxiCmds.poll())!=null;)ClusterRenderer.TAXI.press(a);
        int s=ClusterRenderer.TAXI.status();
        if(CarOutlet.clients.get()==0){taxiStatus=-1;return;}   // nobody reads it: not built (the next client gets one at once)
        if(s!=taxiStatus||now-taxiAt>=1000||now<taxiAt){taxiStatus=s;taxiAt=now;CarOutlet.taxi(ClusterRenderer.TAXI.line());}
    }
    /** The phone's 드래그 key (its notice answered there): the same on the 드래그 screen here, with its start tones, when it shows; else only the phone's tree runs. */
    private static void dragOut(){
        VehicleDash d=current.get();boolean here=d!=null&&d.resumed&&d.getVisibility()==VISIBLE&&!d.picker&&!d.blocked&&d.screen==ClusterPicker.DRAG;
        for(Boolean on;(on=CarOutlet.dragCmds.poll())!=null;)if(here)d.renderer.dragArm(on);
    }
    // ---- 세컨드 디스플레이 편집 (RemoteEdits, protocol 5): the phone's 정비 and settings edits, on this thread like a tap ----
    private static long editsLineAt=Long.MIN_VALUE/2;   // /2: now-it stays positive (MIN_VALUE wrapped, and the first line waited)
    private static Telemetry.Sample[] editS;   // the tick's snapshot
    private static final RemoteEdits.Car EDIT_CAR=new RemoteEdits.Car(){
        public float speed(){Telemetry.Sample[] s=editS;Telemetry.Sample q=s==null?null:s[7];return q!=null&&q.valid?q.value:Float.NaN;}
        public float odo(){Telemetry.Sample[] s=editS;Telemetry.Sample q=s==null?null:s[Telemetry.ODOMETER];return q!=null&&q.valid&&q.value>0?q.value:Float.NaN;}
        public int today(){return MaintItems.today();}
        public long now(){return System.currentTimeMillis();}
        public MaintItems.Store store(){return maintStore;}
        public Object pref(String k){return syncVals.get(k);}   // 12-12 (test-1212-4f851b6e) 6 s main stall: this copied the whole file per
        // key, line() asks all 42 SYNC keys: 42 copies of all of pit_vehicle_ui every 2 s on the main thread while a phone is linked
        /** When the car's value last changed. The listener (maintAttach) stamps changes while the dashboard runs; a change
         *  made without it (the floating window, an import, an older version) shows as a value that differs from the last
         *  one seen ("v:" + key) and is stamped now (later than it was: the car's value is favoured). */
        public long prefAt(String k){SharedPreferences a=engineCtx.getSharedPreferences(SYNC_AT,0);String cur=String.valueOf(pref(k)),was=a.getString("v:"+k,null);
            if(was!=null&&!was.equals(cur)){long t=System.currentTimeMillis();a.edit().putLong(k,t).putString("v:"+k,cur).apply();return t;}
            if(was==null)a.edit().putString("v:"+k,cur).apply();
            return a.getLong(k,0);}
        public void apply(java.util.Map<String,Object> v,java.util.Map<String,Long> at){
            SharedPreferences.Editor e=engineCtx.getSharedPreferences("pit_vehicle_ui",0).edit(),ea=engineCtx.getSharedPreferences(SYNC_AT,0).edit();
            for(java.util.Map.Entry<String,Object> x:v.entrySet()){Object o=x.getValue();String k=x.getKey();
                if(o instanceof Integer)e.putInt(k,(Integer)o);else if(o instanceof Boolean)e.putBoolean(k,(Boolean)o);else if(o instanceof Float)e.putFloat(k,(Float)o);else e.putString(k,String.valueOf(o));
                ea.putLong(k,at.get(k));ea.putString("v:"+k,String.valueOf(o));}
            if(v.containsKey("float_scale"))e.remove("float_axes");   // 배율 from the phone: both ways, also when it is the 가로 there was
            applyingRemote=true;try{e.commit();ea.commit();}finally{applyingRemote=false;}
            // 플로팅 창 and the engine tick's sounds read loadFloat's statics, with or without the dashboard view: in place now, and the
            // window started if the phone switched it on. 2026-12-09 (our car): with the window alone (boot, an update: no view)
            // the values were saved and nothing read them until the next start. 소리 with a view still starts the app again (below).
            com.veloster.dashboard.FloatService.startIfOn(engineCtx);
            final VehicleDash d=current.get();final boolean lang=v.containsKey("language");boolean snd=false;for(String k:v.keySet())snd|=SoundSettings.row(k)!=null;final boolean again=lang||snd;
            android.util.Log.i("VehicleDash","phone settings applied: "+v.keySet()+(d==null?" (no dashboard view)":again?" (app starts again)":""));
            if(d!=null&&d.activity!=null)d.postDelayed(new Runnable(){public void run(){if(again)d.restartApp();else d.applySynced();}},again?1500:0);   // 소리: read with the view (as the language)   // language: every string is read at start (as the USB import); the answers go out first
        }
        public String backupJson(){String v="";try{v=engineCtx.getPackageManager().getPackageInfo(engineCtx.getPackageName(),0).versionName;}catch(Exception e){/* "" */}
            return SettingsBackup.toJson(v,new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",java.util.Locale.US).format(new java.util.Date()),prefFiles(engineCtx));}
        public void restore(java.util.Map<String,Object> json){   // as the USB import: the files, then the app again (the answer goes out first)
            importFiles(engineCtx,BackupRecords.imported(json,prefFiles(engineCtx)));android.util.Log.i("VehicleDash","settings restore from the phone");
            final VehicleDash d=current.get();if(d!=null&&d.activity!=null)d.postDelayed(new Runnable(){public void run(){d.restartApp();}},1500);}
        public void notice(String text){say(text);
            engineCtx.getSharedPreferences(SYNC_AT,0).edit().putString(NOTICE,text).apply();}   // shown again after the restart (maintAttach)
    };
    static final String SYNC_AT="remote_sync_at",NOTICE="notice";
    private static volatile boolean applyingRemote;
    /** The phone's edits, then the settings waiting for 0 km/h, then (every 2 s at most, only when it differs) the records line. */
    static void editsOut(Telemetry.Sample[] s,long now){
        if(maintStore==null)return;
        editS=s;
        for(String l;(l=CarOutlet.editCmds.poll())!=null;)CarOutlet.reply(RemoteEdits.edit(l,EDIT_CAR));
        for(String l:RemoteEdits.tick(EDIT_CAR))CarOutlet.reply(l);
        if(CarOutlet.clients.get()==0){editsLineAt=Long.MIN_VALUE/2;editsKey=null;return;}   // no phone: the 19 settings are not read every 2 s
        if(!editsBuilding&&(now-editsLineAt>=2000||now<editsLineAt)){editsLineAt=now;
            // 12-19 (test-1219-8e4ee2a3) 6 s main stall in MaintItems.load ← line(): ~18 records x 6 reads and 42 stamps every
            // 2 s. Built again only when what it shows changed: pit_vehicle_ui (prefsGen, the change callback), the km, the day, 주유
            float o=EDIT_CAR.odo();int day=MaintItems.today();String fuel=FuelCheck.shared().line(),k=prefsGen+","+(Float.isNaN(o)?-1:Math.round(o))+","+day+","+fuel;
            if(!k.equals(editsKey))editsBuild(k,prefsGen,o,day,fuel);}
    }
    private static boolean editsBuilding;   // main thread
    /** The records line from a copy of the synced values, on BEHIND; sent from the main thread, and only if no setting changed
     *  meanwhile (else the next look builds it again). The stamps stay the main thread's: what a value without one needs is
     *  noted here and written there. */
    private static void editsBuild(final String key,final int gen,final float odo,final int day,final String fuel){
        editsBuilding=true;final java.util.Map<String,Object> vals=new java.util.HashMap<String,Object>(syncVals);final SharedPreferences at=engineCtx.getSharedPreferences(SYNC_AT,0);
        final java.util.Map<String,String> first=new java.util.HashMap<String,String>();final java.util.List<String> moved=new java.util.ArrayList<String>();
        BEHIND.execute(new Runnable(){public void run(){
            String l=null;
            try{l=RemoteEdits.line(new RemoteEdits.Reads(){
                public float odo(){return odo;}
                public int today(){return day;}
                public MaintItems.Store store(){return maintStore;}
                public long prefAt(String k){String cur=String.valueOf(vals.get(k)),was=at.getString("v:"+k,null);
                    if(was==null)first.put(k,cur);else if(!was.equals(cur))moved.add(k);
                    return at.getLong(k,0);}
            },CarOutlet.SYNC,fuel);}
            catch(RuntimeException e){android.util.Log.w("VehicleDash","phone records line: "+e);}
            final String line=l;
            mainLoop.post(new Runnable(){public void run(){
                editsBuilding=false;if(line==null||gen!=prefsGen){editsLineAt=Long.MIN_VALUE/2;return;}
                if(!first.isEmpty()){SharedPreferences.Editor e=at.edit();for(java.util.Map.Entry<String,String> x:first.entrySet())if(!at.contains("v:"+x.getKey()))e.putString("v:"+x.getKey(),x.getValue());e.apply();}
                if(!moved.isEmpty()){for(String k:moved)EDIT_CAR.prefAt(k);editsLineAt=Long.MIN_VALUE/2;return;}   // stamped now: the line again, with the times
                editsKey=key;CarOutlet.maint(line);
            }});
        }});
    }
    /** The learned curve to the phone, its text made on BEHIND. */
    private static void powerOut(PowerCurve c){final PowerCurve.Copy k=c.copy();BEHIND.execute(new Runnable(){public void run(){CarOutlet.power(k.text());}});}
    /** pit_vehicle_ui's changes so far (syncStamp, main thread): editsOut builds the records line again on a new one. */
    private static int prefsGen;private static String editsKey;
    /** 엔진 · 변속기 (owner 12-25): 자동, then every engine x gearbox this car was sold with in Korea (CarSpec), one line each. */
    private void specDialog(){
        final CarSpec[] r=CarSpec.rows(CarModel.current().product);if(r.length==0)return;
        final CharSequence[] n=new CharSequence[r.length+1];int at=0;CarSpec was=CarSense.picked()?CarSpec.current():null;
        n[0]=UiText.t("자동")+(was==null?" · "+CarSense.name():"");for(int i=0;i<r.length;i++){n[i+1]=r[i].name();if(r[i]==was)at=i+1;}
        new Win(activity).setTitle(UiText.t("엔진 · 변속기")).setSingleChoiceItems(n,at,new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
            CarSpec s=w==0?null:r[w-1];CarSense.pick(s);
            activity.getSharedPreferences("pit_vehicle_ui",0).edit().putString(CarSense.PICK,s==null?"":s.id).putString("trans_pick","").apply();d.dismiss();invalidate();}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    /** 배운 기어비: pit_vehicle_ui (so 설정 백업 keeps it), tagged with the gearbox it was learned on. */
    private static MaintItems.Store ratioStore;
    private static MaintItems.Store ratioStore(final SharedPreferences p){
        if(ratioStore==null)ratioStore=new MaintItems.Store(){public String get(String k){return p.getString(k,"");}public void put(String k,String v){p.edit().putString(k,v).apply();}};
        return ratioStore;}
    /** 넘긴 하위 페이지 (owner 12-13): every screen's look and tab in pit_vehicle_ui (settings backup, the phone's SYNC). */
    private void lookSave(){SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();
        for(int sc:PitRenderer.LOOK_SCREENS)e.putInt(PitRenderer.lookKey(sc),PitRenderer.look(sc));e.putInt(PitRenderer.AUDIO_OWN,PitRenderer.audioOwn());e.apply();}
    private static void lookLoad(SharedPreferences p){
        if(!p.getBoolean("taxi_look_v2",false))p.edit().putInt("taxi_look",0).putBoolean("taxi_look_v2",true).apply();   // an old 1 · 2 · 3 (기계식 · LED · 카드형, 12-13) is 기본, not Pro-1
        for(int sc:PitRenderer.LOOK_SCREENS)PitRenderer.look(sc,p.getInt(PitRenderer.lookKey(sc),0));PitRenderer.audioOwn(p.getInt(PitRenderer.AUDIO_OWN,0));}
    /** The saved speed calibration, once a process (the view and the floating window both read the settings). */
    private static void speedCalLoad(SharedPreferences p){
        CarEngine.speedCalOn=p.getBoolean("speed_cal",false);
        CarEngine.stats.ratios.load(ratioStore(p),DATA.profile());
        if(speedCalSavedN<0){speedCalSavedN=p.getInt("speed_cal_samples",0);CarEngine.speedCal.restore(p.getFloat("speed_cal_ratio",Float.NaN),speedCalSavedN);}
    }
    public static boolean diesel(){return DATA.profile().fuel==VehicleProfile.Fuel.DIESEL;}
    public static VehicleProfile profileNow(){return DATA.profile();}
    private static ArtworkLoader floatArt;
    /** The floating window shows the track (FloatPanel.musicShown): on keeps the media receiver up on the application context
     *  while the dashboard is away (its pause stopped it), with an album art loader of its own; off lets both go unless the
     *  dashboard is on screen (it uses the receiver then). The track itself (mediaState) lives on between the two. */
    public static void floatMusic(android.content.Context c,boolean on){
        if(on){mediaReceiver.start(c);if(floatArt==null)floatArt=new ArtworkLoader(c.getApplicationContext(),null);return;}
        if(floatArt!=null){floatArt.close();floatArt=null;}
        VehicleDash d=current.get();if(d==null||!d.resumed)mediaStop();
    }
    /** The media receiver goes only when nobody needs the track: not the dashboard, not the window's music, not an outlet
     *  (the phone shows the track and fills its art, B-1: on while the engine runs for the outlet). */
    private static void mediaStop(){if(floatArt==null&&!(engineOn&&(CarOutlet.open||CarOutlet.btOpen)))mediaReceiver.stop();}
    private static final MediaLine mediaLine=new MediaLine();private static long mediaAt;private static int mediaMoved;private static String artKey="";private static boolean artKept;
    /** The outlet's track line (once a second, and at once on a position report or a play change) and the art the phone sent (main thread, engineMain). */
    private static void mediaOut(long now){
        ArtCache cache=ArtCache.shared;
        for(Integer k;(k=CarOutlet.mediaCmds.poll())!=null;)mediaKey(engineCtx,k,null);   // the phone's ◀◀ ▶/❚❚ ▶▶ (issue #11)
        for(Object[] a;(a=CarOutlet.artIn.poll())!=null;){String k=(String)a[0];byte[] img=(byte[])a[1];
            MediaReceiver.keep(k,img);boolean shown=mediaState.fill(k,img);if(k.equals(artKey))artKept=true;mediaAt=0;
            android.util.Log.i("VehicleDash","Media art from the phone: "+img.length+" B"+(shown?", shown":", kept"));}
        for(Object[] a;(a=CarOutlet.lyrIn.poll())!=null;){Lrc l=(Lrc)a[1];boolean shown=mediaState.lyrics((String)a[0],l);mediaAt=0;
            android.util.Log.i("VehicleDash","Media lyrics from the phone: "+(l==Lrc.NONE?"none":l.at.length+(l.plain?" plain lines":" lines"))+(shown?", shown":", kept"));}
        for(Object[] a;(a=CarOutlet.infIn.poll())!=null;){MediaState.Info in=(MediaState.Info)a[1];boolean shown=mediaState.info((String)a[0],in);mediaAt=0;
            android.util.Log.i("VehicleDash","Media info from the phone: album "+!in.album.isEmpty()+", year "+!in.year.isEmpty()+", genre "+!in.genre.isEmpty()+(shown?", shown":", kept"));}
        int mv=mediaState.moved;   // a position report or a play change: looked at now, not up to a second on (issue #11)
        if(CarOutlet.clients.get()==0||now-mediaAt<1000&&now>=mediaAt&&mv==mediaMoved)return;mediaAt=now;mediaMoved=mv;
        MediaState.Snapshot t=mediaState.snapshot(SystemClock.elapsedRealtime());String k=ArtCache.key(t.artist,t.title);
        if(!k.equals(artKey)){artKey=k;artKept=cache!=null&&cache.has(k);}   // one look at the disk per track
        CarOutlet.media(mediaLine.next(t,t.hasArt||artKept,now));
    }
    /** The track now for the floating window; asks its loader for the album art. */
    public static MediaState.Snapshot floatTrack(){MediaState.Snapshot t=mediaState.snapshot(SystemClock.elapsedRealtime());if(floatArt!=null)floatArt.request(t);return t;}
    public static android.graphics.Bitmap floatArtwork(){return floatArt==null?null:floatArt.bitmap();}
    /** The rear camera is showing (PGS): the floating window steps aside. */
    public static boolean rearCamera(){return DATA.rearCamera();}
    /** The latest valid value of a signal, NaN when there is none (the OBD poller's sports-drive burst reads rpm and pedal). */
    public static float now(int i){Telemetry.Sample x=DATA.sample(i,SystemClock.elapsedRealtime());return x.valid?x.value:Float.NaN;}
    /** A TTF from res/raw (API 17 has no font resources): copied once into the cache, then Typeface.createFromFile; null on any failure. */
    /** The Chakra Petch faces (LambdaCluster, the floating window's skins), loaded once: by the dashboard, or by FloatService at boot. */
    private static final Object FONTS=new Object();
    public static void fonts(android.content.Context a){synchronized(FONTS){if(LambdaCluster.FACE==null){LambdaCluster.FACE_BOLD=rawFont(a,"chakra_petch_bold");LambdaCluster.FACE=rawFont(a,"chakra_petch_medium");}}}   // one at a time: start-warm and the view (one cache file)
    private static android.graphics.Typeface rawFont(android.content.Context c,String name){
        try{int id=c.getResources().getIdentifier(name,"raw",c.getPackageName());if(id==0)return null;
            java.io.File f=new java.io.File(c.getCacheDir(),name+".ttf");
            java.io.InputStream in=c.getResources().openRawResource(id);
            try{if(f.length()!=in.available()){java.io.FileOutputStream out=new java.io.FileOutputStream(f);   // its whole length: a copy cut short was taken for the font at every later start
                try{byte[] b=new byte[8192];for(int n;(n=in.read(b))>0;)out.write(b,0,n);}finally{out.close();}}}finally{in.close();}
            return android.graphics.Typeface.createFromFile(f);
        }catch(Throwable e){android.util.Log.w("VehicleDash","font "+name+": "+e);return null;}
    }
    /** The navigation's next turn is read (a dump of the cluster service every 1.5 s) only while the dashboard shows:
     *  behind (돌아가기, the home key) nobody draws it, and the view stays attached for the whole drive. */
    @Override protected void onWindowVisibilityChanged(int v){super.onWindowVisibilityChanged(v);TbtReader.hold(TbtReader.VIEW,v==VISIBLE);}
    protected void onAttachedToWindow() { super.onAttachedToWindow(); introStart=0;vsyncMs=VsyncPace.period(activity.getWindowManager().getDefaultDisplay().getRefreshRate()); artwork.open();mediaReceiver.start(activity);TbtReader.hold(TbtReader.VIEW,true); post(this); }
    protected void onDetachedFromWindow() { RevPreview.held=false;sound.play(-1);aimSteps=0;removeCallbacks(this);removeCallbacks(editHold);removeCallbacks(tileHold);removeCallbacks(clusterHold);removeCallbacks(clockHold);removeCallbacks(lapHold);removeCallbacks(ecoHold);removeCallbacks(powerHold);EcoCluster.holding=false;guideDrop();audioVolume(false);dismissList();touching=false;gaugeEditor.dismiss();graphEditor.dismiss();tilePicker.dismiss();mediaStop();artwork.close();TbtReader.hold(TbtReader.VIEW,false);super.onDetachedFromWindow(); }
    private boolean pickerSynced;
    public void run() {
        long delay=100;boolean asked=false;aimSteps=0;
        if(picker!=pickerSynced){pickerSynced=picker;syncOverlay();}   // every path that opens or closes the list / settings
        long tick=SystemClock.elapsedRealtime();
        if(resumed&&!standalone&&tick-lastPolicyCheck>=1000){lastPolicyCheck=tick;int status=RegulationState.read(activity);if(status>=0)policy(status==1,"service");}
        tryRequestedEntry();
        dashHide(tick);
        {int ck=EcoCluster.clink;if(ck!=0){EcoCluster.clink=0;   // a coin reaches the road on the 에코 screen (negative: its bounce)
            if(EcoCluster.coinSound&&EcoCluster.coins&&resumed&&getVisibility()==VISIBLE&&renderer.ecoShown()&&!picker)beep.playCoin(mixPath(this),Math.abs(ck),SettingsLayout.fxVol/100f*EcoCluster.clinkGain);}}
        {DragCluster dr=renderer.drag();int cue=dr.cue(tick);   // 드래그 신호등 출발음 (upstream 7839d225): one cue per lamp row, dropped if it cannot play now
            if(cue!=0){boolean audible=resumed&&getVisibility()==VISIBLE&&!picker&&screen==ClusterPicker.DRAG&&SettingsLayout.fxVol>0;
                if(!audible||beep.playDrag(mixPath(this),cue,SettingsLayout.fxVol/100f))dr.clearCue();}}
        boolean ampOn=resumed&&getVisibility()==VISIBLE&&!picker&&!blocked&&renderer.ampShown();
        mediaReceiver.deckVisible(resumed&&getVisibility()==VISIBLE&&!picker&&screen==ClusterPicker.CASSETTE);
        mediaReceiver.cassetteVisible(resumed&&getVisibility()==VISIBLE&&!picker&&(screen==ClusterPicker.CASSETTE||ampOn||renderer.audioShown()));   // 카세트 (N앰프 too) 에 들어오면 지금 곡을 다시 물음 (upstream 348d43ee)
        boolean deckOn=resumed&&getVisibility()==VISIBLE&&!picker&&!blocked&&screen==ClusterPicker.CASSETTE;
        boolean audioOn=resumed&&getVisibility()==VISIBLE&&!picker&&!blocked&&renderer.audioShown();
        if(ampOn||deckOn||audioOn)ampTick(tick,ampOn,audioOn);else stopAmp();
        audioVolume(ampOn||audioOn);
        if(!renderer.audioShown()&&renderer.audio.release())invalidate();   // off 카오디오: its panel goes at once
        if(!ampOn)renderer.amp.faces.film.release();   // off N앰프: its picture and the worker go at once
        {int ck=CassetteCluster.cue;if(ck!=0){CassetteCluster.cue=0;   // a key of the 카세트 screen: latched, released or tapped
            if(CassetteCluster.clickSound&&resumed&&getVisibility()==VISIBLE&&!picker)beep.playCassette(mixPath(this),ck,SettingsLayout.fxVol/100f);}}
        tape.tick(deckOn,activity.getApplicationContext(),mixPath(this),beep,SettingsLayout.fxVol/100f);   // 테이프 소리: the exchange, after the alerts and the keys
        if(getVisibility()==VISIBLE) {
            long now=SystemClock.elapsedRealtime();
            if(!standaloneStopped&&getWindowVisibility()==VISIBLE)modeTick(now);
            boolean same=sameFrame(now);asleep=same;
            if(!behindHidden()){blankDrawn=false;if(!same){invalidate();asked=true;}}
            else if(!blankDrawn)invalidate();   // once: an empty page under 내 차, then no more frames of it (CarEngine counts on)
            // the screen list and the settings stand still over a still page (settingsBackdrop): a touch redraws at once, a dragged
            // row has its own tick; 1 a second keeps the clock and the status rows. Previews being made go on as soon as a frame is out (12-26: at 10 a second half the wait was idle; a stalled frame still waits its own length, afterFrame).
            if(picker)delay=!renderer.previewsPending()?1000:listHeld(now)?100:33;   // held: looks again when the finger rests (its moves redraw by themselves)
            else if(graphs)delay=250;
            else if(symmetric&&page==PitRenderer.PAGE_PERFORMANCE&&lap.state()==LapTimer.RUNNING)delay=33;
            else if(symmetric&&page==PitRenderer.PAGE_ECO)delay=EcoCluster.animating||EcoCluster.holding?40:250;   // 25 frames a second while anything moves; still: 4
            else if(symmetric&&page==ClusterPicker.page(ClusterPicker.MAINT))delay=250;   // 정비: rows worked out once a second, nothing moves (a tap redraws at once)
            else if(symmetric&&page==PitRenderer.PAGE_RECORDS)delay=100;   // the live run timer shows tenths; nothing else moves
            else if(symmetric&&page==ClusterPicker.page(ClusterPicker.MUSIC))delay=renderer.musicMoving()?pace(50):200;   // 음악: the bar, the lyric line and a small drive strip, 5 a second; a crossfade and the title sliding in at the race pages' pace
            else if(symmetric&&screen==ClusterPicker.CASSETTE)delay=renderer.deckMoving()?pace(50):200;   // 카세트: paused with the needles down, 5 a second
            else if(symmetric&&renderer.audioShown())delay=renderer.audio.moving()?pace(50):200;   // 카오디오: as 카세트
            else if(symmetric&&page>=PitRenderer.PAGE_RACE)delay=pace(50);  // shift blink, upshift pop, live run timers
            else if(!(cluster&&media&&!gauges) && mediaState.notice(now))delay=16;
            else delay=pace(100);   // the tab pages: needles and bars
            if(introStart>0&&now-introStart<1500&&PitRenderer.screenFx)delay=Math.min(delay,33);
            if(!picker&&renderer.entering())delay=Math.min(delay,pace(33));   // 진입 연출: about a second   // smooth the welcome sweep
            if(header.flinging())delay=16;   // a flicked tab strip coasts
            if(behindHidden()&&carPage.menuShown()){   // 내 차 shows the header strip over its 3D view: its bitmap, repainted only when it changes
                header.step(SystemClock.uptimeMillis());   // onDraw (which steps it) is not run under 내 차
                renderer.setGaugeLayout(gauges?gaugeLayout:null);renderer.setGraphLayout(graphs?graphLayout:null);renderer.setSymmetric(symmetric);renderer.setPage(page);   // nor its setters: the lit tab is 내 차's
                renderer.setPicker(picker,editing,hidden);renderer.setOrder(order,settingsScroll);renderer.setFav(fav);
                carPage.setStrip(renderer.headerStrip(getWidth(),getHeight(),cluster,now),renderer.headVersion());
                delay=header.flinging()||touching?16:Math.min(delay,250);   // a finger scrolling the tabs: follow it
            }
            // every 5 s the short line; the per-signal dump (about 3 KB) once a minute: at 5 s it filled the head unit's small
            // log buffer in seconds and pushed the OBD replies out of a diagnostic record (a diesel PD, 2026-11-06)
            if(now-lastDiagnostic>=5000) { lastDiagnostic=now;boolean full=now-lastFullDiagnostic>=60000;if(full)lastFullDiagnostic=now;
                android.util.Log.i("VehicleDash",(full?DATA.diagnostics(now):"status")+drawStats()+DATA.boostFit()+DATA.egt()+CarEngine.dpf.status()+ObdLive.summary());
                traceCheck(now); }
        }
        if(getWindowVisibility()!=VISIBLE)delay=Math.max(delay,1000);   // behind: no frame is drawn, the status line and the saves go on
        delay=CarEngine.afterFrame(delay,lastFrameMs);   // a stalled frame: wait it out before the next
        if(asked&&delay<1000){if(vsyncOn)aimSteps=VsyncPace.steps(delay,vsyncMs);if(!aimPosted){aimPosted=true;android.view.Choreographer.getInstance().postFrameCallback(aim);}}
        postDelayed(this,delay);   // aim, one refresh from now, moves it into step
    }
    /** Under 내 차 the page is not drawn (one empty frame, then none): it kept its own frame rate under the 3D view (the RPM
     *  page 20 a second in the car logs, 2026-11-28 / 30), which the head unit's one GPU played back and the compositor
     *  blended for every frame. `setprop debug.car3d.behind 1` brings that back (CarProbe), to compare in the car. */
    private boolean behindHidden(){return screen==ClusterPicker.CAR3D&&carPage!=null&&!picker&&!com.veloster.car3d.CarProbe.behind;}
    private boolean blankDrawn;
    /** 모드 화면: a change of drive mode opens its screen. On the tick, not in onDraw: hold() draws the screen before through onDraw,
     *  which jumped a second time (원래 화면 forgotten), with the page not set yet (an empty deck), and under 내 차 no frame is drawn. */
    private void modeTick(long now){
        Telemetry.Sample s=DATA.sample(Telemetry.DRIVE_MODE,now);int mode=s.valid?(int)s.value:-1;if(mode==lastMode)return;
        if(modeScreen&&!picker){int[] st=ClusterPicker.onMode(lastMode,mode,screen,modeBack,hidden,modeTargets);modeBack=st[1];if(st[0]!=screen){screen=st[0];showCluster();invalidate();}}
        lastMode=mode;
    }
    protected void onDraw(Canvas c) {
        if(standaloneStopped)return;   // hidden: queued invalidations must not rebuild the caches trim let go (from upstream 1c53f192)
        long now=SystemClock.elapsedRealtime();
        if(behindHidden()){blankDrawn=true;return;}
        header.step(SystemClock.uptimeMillis());   // MotionEvent times are uptime
        MediaState.Snapshot track=mediaState.snapshot(now);artwork.request(track);FloatPanel.music(track,artwork.bitmap());   // the settings' preview shows the track too
        renderer.setArtwork(artwork.bitmap());
        renderer.setGaugeLayout(gauges?gaugeLayout:null);
        renderer.setGraphLayout(graphs?graphLayout:null);
        renderer.setSymmetric(symmetric);
        renderer.setPage(page);
        renderer.setSpeedCal(CarEngine.speedCalOn,CarEngine.speedCal.ratio(),CarEngine.speedCal.samples());
        Telemetry.Sample ms=DATA.sample(Telemetry.DRIVE_MODE,now);
        themePreview=picker&&editing&&settingsCat==SettingsLayout.THEME&&pickSlot<0&&Theme.modeThemeOn?Theme.tab(themeTab):null;
        if(!fadeCapture)modeLook(ms);
        if(!fadeCapture)FloatPanel.dayNight(CarEngine.fresh(now)?CarEngine.state.samples:null,now);   // B 밤 (Look.sync): the car's day / night, once a second, as the floating window judges it
        if(!fadeCapture)fade.look(heldUntil!=0?0:getWidth(),getHeight(),now,fadeOld);   // not over the screen hold() keeps in the same bitmap; 테마, 모드 색 or the day / night changed: the old look fades out (Crossfade)
        if(!fadeCapture){NewMarks.tick(screen,PitRenderer.look(screen),picker&&!editing,picker&&editing,settingsCat,hidden|ClusterPicker.missing());if(NewMarks.dirty)post(newSave);}
        renderer.setPicker(picker,editing,hidden);renderer.setOrder(order,settingsScroll);renderer.setFav(fav);renderer.setScreenDrag(dragRow,dragY);
        renderer.setModeOptions(modeColor,modeScreen);
        if(realOpen())floatReal.sync(places());renderer.real=floatReal;
        if(picker&&editing){renderer.setFloatEdit(floatEdit,floatSel,floatEditSig,floatEditGraph,floatEditTab);renderer.setSettings(settingsCat,LanguageSettings.selection(activity),pickSlot,modeTargets);renderer.setSound(soundOn,soundRoute,soundEngine,soundExhaust,soundVals);renderer.setBeep(beepOn,beepSound,beepVol,downSounds,downScope);renderer.shiftSet=shiftTarget!=0;renderer.redSet=redline!=0;
            if(settingsCat==SettingsLayout.FONT&&pickSlot<0){if(fontSnap==null&&!fontBusy&&!fontTried)fontScan();renderer.setFonts(fontView());}
            if(settingsCat==SettingsLayout.DIAG&&SystemClock.elapsedRealtime()-usbReadAt>2000)usbRefresh();
            if(settingsCat==SettingsLayout.NAVI&&pickSlot<0)naviRefresh(false);}   // the port can change under us (Factory Test, '내 앱')
        renderer.listHeld=listHeld(now);renderer.setLap(lap);
        renderer.setOverviewLayout(overviewLayout);
        boolean wait=heldUntil!=0&&!fadeCapture&&now<heldUntil&&!picker&&screen==heldFor&&!renderer.faceReady();   // asked before the draw: that one has it, or the screen before covers it
        if(heldUntil!=0&&!fadeCapture&&!wait){heldUntil=0;fade.drop();}
        long drawStart=System.nanoTime(),cpu=android.os.Debug.threadCpuTimeNanos();int made=renderer.thumbsMade,readsBefore=PitRenderer.thumbDisk==null?0:PitRenderer.thumbDisk.reads;boolean first=switched&&!fadeCapture,oneOff=fadeCapture||switched||renderer.entering();if(!fadeCapture)switched=false;
        renderer.draw(c,getWidth(),getHeight(),cluster,DATA,now,shiftTarget,media,track);
        long took=System.nanoTime()-drawStart;drawNs+=took;drawMaxNs=Math.max(drawMaxNs,took);drawFrames++;lastFrameMs=took/1e6f;
        if(first)android.util.Log.i("VehicleDash",String.format(java.util.Locale.US,"FIRST screen %d %.0f ms (cpu %.0f), header %.0f, still %.0f",screen,took/1e6,(android.os.Debug.threadCpuTimeNanos()-cpu)/1e6,renderer.tHead/1e6,renderer.tStill/1e6));   // a screen's first frame: what it made
        if(wait){fade.over(c,getHeight()*52/480f);postInvalidateDelayed(30);}
        {CarEngine.CarState st=CarEngine.state;drawnLook=st==null?0:st.look;drawnAt=now;}
        // the page's own cost only (12-18 화면 전환 렉): the first frame of a new screen (its still layer and kept bitmaps baked), an
        // entrance's frames and a still re-bake raised drawCost, so a heavy page ran under its pace for some seconds after each switch
        if(!fadeCapture){int left=picker&&editing?renderer.previewsLeft():-1;   // 화면 list: from its first frame to the last preview shown, or the list left
            if(left>0||list.on()){long own=android.os.Debug.threadCpuTimeNanos();
                if(left>0&&!list.on())list.start(now,cpu,readsBefore);
                if(left>=0)list.frame(now,took,own-cpu,renderer.thumbsMade-made,renderer.listHeld);
                if(left<=0)listEnd(left);}}
        if(!oneOff&&!renderer.baked)drawCost+=(lastFrameMs-drawCost)*.1f;
        if(introStart==0)introStart=now;
        long introEl=now-introStart;
        if(introEl<1500&&PitRenderer.screenFx)renderer.drawIntro(c,introEl/1500f);   // the opening sweep: 화면 전환 효과 too (owner 12-18)
        if(!fadeCapture&&fade.draw(c,now))postInvalidateOnAnimation();
        if(uiWait!=null&&!fadeCapture)post(uiWait);   // "ui" / "press": the frame with the settings rows recorded is drawn
        if(opening&&!fadeCapture){removeCallbacks(FLUSH);post(FLUSH);}   // 시작: the car data's later part after this first frame
    }
    private final ListTimer list=new ListTimer();
    /** The 화면 list's one line: left 0 = every preview shown, -1 = left before that. */
    private void listEnd(int left){
        if(!list.on())return;ThumbDisk td=PitRenderer.thumbDisk;
        android.util.Log.i("VehicleDash",list.end(SystemClock.elapsedRealtime(),android.os.Debug.threadCpuTimeNanos(),left==0,td==null?0:td.reads));
    }
    private boolean inPane,finger;private long fingerAt=Long.MIN_VALUE/2;
    /** The list is under a finger, or was a moment ago (ListTimer.held), or a row is dragged. */
    private boolean listHeld(long now){return dragRow>=0||ListTimer.held(now,fingerAt,finger);}
    /** A colour change fades (Crossfade.look): this frame in the old colours, once into the one bitmap, then 0.5 s over the new. */
    private final Crossfade fade=new Crossfade();private boolean fadeCapture;
    private final Crossfade.Old fadeOld=new Crossfade.Old(){public void draw(Canvas bc){fadeCapture=true;try{onDraw(bc);}finally{fadeCapture=false;}}};
    /** 모드 색: the drive mode's accent over the theme, from the one sample (the dashboard's frame, the floating window's tick). */
    public static void modeLook(Telemetry.Sample s){int m=s!=null&&s.valid?(int)s.value:-1;Theme.mode(modeColor?m:-1);Theme p=themePreview;Theme.show(p!=null?p:Theme.forMode(m));}   // 모드 테마: the mode's theme (Crossfade fades it in)
    public static void modeLook(Telemetry.Sample[] q){modeLook(q!=null&&q.length>Telemetry.DRIVE_MODE?q[Telemetry.DRIVE_MODE]:null);}
    // ---- N앰프 · 카세트 (from upstream e06f4977 · c62ab394 · 5c06d2ac): the Visualizer and the iPod / USB list only while it shows -------------
    private AmpCapture ampCapture;
    private AmpLibrary ampQueue;
    private void ampTick(long now,boolean amp,boolean audio){
        if(ampCapture==null){ampCapture=new AmpCapture();ampQueue=new AmpLibrary();}
        CassetteCluster d=renderer.deck();
        if(audio){ampQueue.clear();d.spectrum=null;renderer.audio.spectrum=ampCapture.select(renderer.audio.session(),true);return;}   // 카오디오: as 카세트, at the playing level
        renderer.audio.spectrum=null;
        if(!amp){ampQueue.clear();d.spectrum=ampCapture.select(d.session(),!CassetteCluster.carNeedles);return;}   // 카세트: the capture alone, no playlist; at the playing level for the music needles
        d.spectrum=null;
        NAmpCluster a=renderer.amp;
        a.setQueue(ampQueue.update(activity.getApplicationContext(),mediaState.snapshot(now),now));
        a.spectrum=ampCapture.select(a.session());   // 0 (paused, radio, CarPlay ...): no capture
    }
    private final TapeSound tape=new TapeSound();
    private void stopAmp(){
        audioVolume(false);
        if(ampCapture==null)return;
        ampCapture.select(0);ampQueue.clear();renderer.amp.spectrum=renderer.deck().spectrum=renderer.audio.spectrum=null;renderer.amp.setQueue(null);
    }
    // 카오디오's and N앰프's volume: read only while the screen shows; sent only from a finger on the knob, the bar or − / + (from upstream 4c1937d4 · 310a875b)
    private VehicleVolume volume;private final KnobDrag knob=new KnobDrag();private VehicleVolume.Reading knobFrom;
    static{CarAudioCluster.async=true;}   // the car: its panels are made off this thread
    private void audioVolume(boolean on){
        if(!SettingsLayout.VOLUME_KNOB)return;
        if(volume==null){if(!on)return;volume=new VehicleVolume(new MicomVolume());}
        volume.show(on);if(!on){knob.cancel();return;}
        renderer.audio.knob=!volume.gone();renderer.audio.volume=volume.value();renderer.amp.knob=!volume.gone();renderer.amp.volume=volume.value();
    }
    /** The whole gesture is the knob's once it begins there: no swipe, no tap. A second finger or leaving the screen ends it. */
    private boolean knobTouch(MotionEvent e,float x,float y){
        int a=e.getActionMasked();boolean amp=renderer.ampShown(),on=volume!=null&&!blocked&&!picker&&(amp||renderer.audioShown());
        if(a==MotionEvent.ACTION_DOWN){knobbing=false;knobAmp=amp;if(!on||!(amp?knob.slide(renderer.amp.volBox(),x,y):knob.begin(renderer.audio.dial(),x,y)))return false;knobFrom=volume.reading();touching=false;knobbing=true;return true;}
        if(!knobbing)return false;
        if(!on||amp!=knobAmp||a==MotionEvent.ACTION_POINTER_DOWN||a==MotionEvent.ACTION_CANCEL)knob.cancel();
        int s=knob.move(x,y,a==MotionEvent.ACTION_UP);if(s!=0)volume.step(knobFrom,s);
        if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL)knobbing=false;
        return true;
    }
    private boolean knobbing,knobAmp;
    private void requestMedia(int command){if(!blocked)mediaKey(activity,command,activity);}
    /** A media key (-1 previous, 1 next, 2 play, 3 pause, 4 stop, 5 mute, 7 랜덤, 8 반복, 531 and up a radio station in kHz, 0 play/pause toggle) to the source shown, off the
     *  main thread, one at a time: the dashboard's keys, and the phone's 음악 keys (mediaOut, issue #11, no toast on the car). */
    private static void mediaKey(final android.content.Context ctx,final int command,final Activity toastOn){
        if(ctx==null||!mediaPending.compareAndSet(false,true))return;
        final MediaState.Snapshot displayed=mediaState.snapshot(SystemClock.elapsedRealtime());
        final int displayedMode=MediaState.modeForSource(displayed.source);
        new Thread(new Runnable(){public void run(){
            String error=null;
            try{boolean ok=command==1||command==-1?MediaControl.step(ctx,command>0,displayedMode)   // next / previous
                    :command==MusicCluster.RANDOM?MediaControl.order(ctx,displayedMode,true,!MediaState.shuffled(displayed.playMode))
                    :command==MusicCluster.REPEAT?MediaControl.order(ctx,displayedMode,false,!MediaState.repeatsOne(displayed.playMode))
                    :command>=MediaState.AM_LO?MediaControl.tune(ctx,command)   // a saved radio station, kHz
                    :command==2?MediaControl.key(ctx,displayedMode,126)   // KEYCODE_MEDIA_PLAY
                    :command==3?MediaControl.key(ctx,displayedMode,127)   // KEYCODE_MEDIA_PAUSE
                    :command==4?MediaControl.key(ctx,displayedMode,86)    // KEYCODE_MEDIA_STOP
                    :command==5?MediaControl.key(ctx,displayedMode,91)    // KEYCODE_MUTE (the car's mute: BT has no pause)
                    :MediaControl.toggle(ctx,displayedMode,displayed.playState);   // 0: play/pause toggle (race panel)
                if(!ok)error=UiText.t("이 소스는 음악 제어 불가");}
            catch(Exception e){android.util.Log.e("VehicleDash","Media control unavailable",e);error=UiText.t("음악 제어 요청 실패");}
            final String message=error;
            if(toastOn==null)android.util.Log.i("VehicleDash","Media key "+command+" from the phone: "+(message==null?"sent":message)+" (mode "+displayedMode+")");
            new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable(){public void run(){
                mediaPending.set(false);
                if(message!=null&&toastOn!=null&&!toastOn.isFinishing())say(message);
            }});
        }},"NMode-track-control").start();
    }
    // ---- 정비 (screen 30): records in pit_vehicle_ui behind maint_* keys (the settings backup carries them), usage counted
    // from this loop and the floating window's (MaintLog counts a drive once), a reminder once per start.
    private static volatile MaintItems.Store maintStore;
    private static SharedPreferences.OnSharedPreferenceChangeListener syncStamp;   // held: the callback is weak
    /** The synced settings' values (CarOutlet.synced keys of pit_vehicle_ui): read once at maintAttach, then kept by syncStamp.
     *  Main thread (the change callbacks come on it), as editsOut that reads them. */
    private static final java.util.Map<String,Object> syncVals=new java.util.HashMap<String,Object>();
    private static int maintCheckedStarts=-1;
    public static void maintAttach(android.content.Context c){
        if(maintStore!=null)return;
        final SharedPreferences p=c.getApplicationContext().getSharedPreferences("pit_vehicle_ui",0);
        maintStore=new MaintItems.Store(){public String get(String k){return p.getString(k,"");}public void put(String k,String v){p.edit().putString(k,v).apply();}};
        MaintenanceCluster.store=maintStore;MaintLog.attach(maintStore);
        final SharedPreferences at=c.getApplicationContext().getSharedPreferences(SYNC_AT,0);
        syncStamp=new SharedPreferences.OnSharedPreferenceChangeListener(){public void onSharedPreferenceChanged(SharedPreferences q,String k){
            prefsGen++;   // 정비 records, 주유, the synced settings: editsOut's line again
            if(!CarOutlet.synced(k))return;Object v=q.getAll().get(k);if(v==null)syncVals.remove(k);else syncVals.put(k,v);   // a change: one read
            if(!applyingRemote)at.edit().putLong(k,System.currentTimeMillis()).putString("v:"+k,String.valueOf(v)).apply();}};   // the later edit wins (RemoteEdits): the car's own changes are stamped too
        for(java.util.Map.Entry<String,?> e:p.getAll().entrySet())if(CarOutlet.synced(e.getKey())&&e.getValue()!=null)syncVals.put(e.getKey(),e.getValue());
        p.registerOnSharedPreferenceChangeListener(syncStamp);
        String n=at.getString(NOTICE,null);if(n!=null){say(n);at.edit().remove(NOTICE).apply();}
        if(SettingsLayout.POWER_ON)powerLoad(p);   // 정식: no learning, a saved curve is left alone
        FuelCheck.shared().decode(maintStore.get(FuelCheck.KEY));
    }
    // ---- 출력·토크: the learning runs on CarEngine's tick (the screen, the race page's line and the floating strip read the one PowerCurve) ----
    /** The saved curve and 휠 다이노 results, read and parsed on BEHIND (thousands of numbers: seconds of a start on the main thread in
     *  the car), then taken on the main thread. Nothing learns, adds or saves before that (powerReady), so nothing newer is written over. */
    private static void powerLoad(final SharedPreferences p){
        powerPrefs=p;   // 지우기 works at once: PowerStore.clear keeps a load still to come from bringing the curve back
        BEHIND.execute(new Runnable(){public void run(){
            final VirtualDyno.Saved kept=new VirtualDyno.Saved();
            try{PowerStore.load(p);kept.decode(p.getString(DYNO_KEY,"1|0|"));}
            catch(RuntimeException e){android.util.Log.w("VehicleDash","power curve not read",e);}
            new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable(){public void run(){
                VirtualDyno.Saved sv=VirtualDyno.saved();synchronized(sv){sv.take(kept);}dynoLoad(p);
                VirtualDyno.changed=new Runnable(){public void run(){dynoSaved();}};powerReady=true;powerOut(PowerCurve.shared());
                BEHIND.execute(new Runnable(){public void run(){VirtualDyno.Saved s=VirtualDyno.saved();String enc;synchronized(s){enc=s.encode();}CarOutlet.dyno(enc);}});
            }});
        }});
    }
    private static boolean powerReady;   // main thread
    private static int powerSent;private static long powerSentAt=Long.MIN_VALUE/2;
    private static volatile SharedPreferences powerPrefs;private static long powerAt=Long.MIN_VALUE/2;   // /2: now-powerAt stays positive (MIN_VALUE wrapped: <25 held for ever, the learning never ran)
    private static float pv(Telemetry.Sample[] s,int i){Telemetry.Sample q=s[i];return q!=null&&q.valid?q.value:Float.NaN;}   // the tick's snapshot
    private static void powerTick(Telemetry.Sample[] s,long now){
        SharedPreferences p=powerPrefs;if(p==null||!powerReady||now>=powerAt&&now-powerAt<25)return;powerAt=now;
        PowerCluster.learn(pv(s,0),pv(s,Telemetry.TORQUE),pv(s,Telemetry.POWER),pv(s,9),pv(s,Telemetry.ENGINE_LOAD),pv(s,7),now);
        PowerCurve.shared().launch(CarEngine.stats.launchAt,CarEngine.stats.launch100);   // 풀가속 0-100 = 기록 · 드래그's (owner 12-18)
        if(!CarEngine.stats.running[3])PowerCurve.shared().rolling(CarEngine.stats.runStart[3],CarEngine.stats.last[3]);   // and 60-120 (all_dup 10A)
        dynoTick(s,now,p);
        PowerStore.maybeSave(p,now);
        PowerCurve c=PowerCurve.shared();int v=c.version*31+c.bestVersion*7+c.confVersion;
        if(CarOutlet.clients.get()==0)powerSent=0;   // no phone: not encoded; the next one gets it at once
        else if(v!=powerSent&&now-powerSentAt>=10000){powerSent=v;powerSentAt=now;powerOut(c);}   // to the phone, at most every 10 s
    }
    // ---- 휠 다이노 (VirtualDyno): fed on the same tick; a result is saved at once (one in minutes at most) ----
    static final String DYNO_KEY=VirtualDyno.KEY;
    private static final VirtualDyno dyno=new VirtualDyno();
    private static void dynoTick(Telemetry.Sample[] s,long now,SharedPreferences p){
        Telemetry.Sample v=s[7];long at=v.valid&&v.age(now)<1000?now-v.age(now):now;   // the speed's own arrival: hscan comes in bursts
        VirtualDyno.Result r=dyno.feed(at,pv(s,7),pv(s,0),pv(s,8),pv(s,9),pv(s,Telemetry.BRAKE_SWITCH),pv(s,12),pv(s,Telemetry.POWER),pv(s,Telemetry.AMBIENT),pv(s,Telemetry.INTAKE));
        VirtualDyno.pulling=dyno.recording();
        if(r==null)return;
        if(!r.ok){VirtualDyno.lastWhy=VirtualDyno.whyText(r.why);VirtualDyno.lastWhyAt=now;android.util.Log.i("VehicleDash","DYNO miss "+r.why+" gear "+r.gear+" rpm "+Math.round(r.rpm0)+"-"+Math.round(r.rpm1)+String.format(java.util.Locale.US," grade %.1f",r.grade*100));return;}
        r.wall=System.currentTimeMillis();VirtualDyno.Saved sv=VirtualDyno.saved();String enc;
        synchronized(sv){sv.add(r);enc=sv.encode();}VirtualDyno.lastWhy="";PowerCluster.dynoSel=0;
        p.edit().putString(DYNO_KEY,enc).apply();CarOutlet.dyno(enc);
        float[] pk=r.peakPs(VirtualDyno.massKg,VirtualDyno.kPct);
        android.util.Log.i("VehicleDash",String.format(java.util.Locale.US,"DYNO ok gear %d rpm %.0f-%.0f peak %.1f PS @ %.0f grade %.1f iat %.1f",r.gear,r.rpm0,r.rpm1,pk[0],pk[1],r.grade*100,r.iat));
    }
    /** The 휠 다이노 tab's [기준] / a hold's 지우기: the kept list changed. */
    static void dynoSaved(){SharedPreferences p=powerPrefs;VirtualDyno.Saved sv=VirtualDyno.saved();String enc;synchronized(sv){enc=sv.encode();}
        if(p!=null)p.edit().putString(DYNO_KEY,enc).putString("dyno_pin",String.valueOf(sv.pinned)).apply();CarOutlet.dyno(enc);}
    /** 곡선·기록 지우기 (설정 → 진단, or a hold on the 출력·토크 screen). */
    static void powerClear(){SharedPreferences p=powerPrefs;if(p!=null)PowerStore.clear(p);else PowerCurve.shared().reset();
        if(engineCtx!=null)CarEngine.stats.ratios.clear(ratioStore(engineCtx.getSharedPreferences("pit_vehicle_ui",0)));else CarEngine.stats.ratios.reset();}   // 배운 기어비 too
    /** CarEngine's tick: counts the drive, and once per start, after the first odometer, returns the reminder text for what is
     *  due (MaintJudge.due), else null. */
    private static long maintLastTick=Long.MIN_VALUE;
    /** DCT 클러치 잔량 추이 (ClutchLife): looked at once a minute while both sides read, a point at most once a day. */
    private static final ClutchLife.Recorder clutchRec=new ClutchLife.Recorder();private static long clutchAt=Long.MIN_VALUE;
    private static void clutchTick(Telemetry.Sample[] s,MaintItems.Store st,long now){
        if(clutchAt!=Long.MIN_VALUE&&now>=clutchAt&&now-clutchAt<60000)return;
        Telemetry.Sample o=s[Telemetry.DCT_LIFE_ODD],e=s[Telemetry.DCT_LIFE_EVEN],k=s[Telemetry.ODOMETER];if(!o.valid||!e.valid)return;
        clutchAt=now;String log=clutchRec.feed(st.get(ClutchLife.KEY),MaintItems.today(),k.valid?k.value:Float.NaN,o.value,e.value);
        if(log!=null){st.put(ClutchLife.KEY,log);MaintenanceCluster.stale=true;}
    }
    /** 주유 기록 · 연료 품질 (FuelCheck): each new tank level (OBD 2F, 30 s) once, the spark at each maint tick (250 ms); saved at
     *  once on a refuel, else at most once a minute when something changed. */
    private static long fuelLevelAt=Long.MIN_VALUE/2,fuelSavedAt=Long.MIN_VALUE/2;private static int fuelSaved=-1;
    private static void fuelTick(Telemetry.Sample[] s,MaintItems.Store st,long now){
        FuelCheck f=FuelCheck.shared();Telemetry.Sample lv=s[Telemetry.FUEL_LEVEL];boolean refuel=false;
        if(lv.valid&&lv.age(now)<1000&&now-fuelLevelAt>=10000){fuelLevelAt=now;int n=f.refuels.size();long last=n==0?0:f.refuels.get(n-1).wall;
            f.level(lv.value,System.currentTimeMillis(),pv(s,Telemetry.ODOMETER));
            int m=f.refuels.size();if(m>0&&f.refuels.get(m-1).wall!=last){refuel=true;FuelCheck.Refuel r=f.refuels.get(m-1);MaintenanceCluster.stale=true;
                android.util.Log.i("VehicleDash",String.format(java.util.Locale.US,"FUEL refuel %.0f%%->%.0f%% %.1f L odo %.0f",r.from,r.to,r.litres,Telemetry.odoKm(r.odo)));}}
        Telemetry.Sample sp=s[Telemetry.SPARK];
        if(sp.valid&&sp.age(now)<300)f.spark(sp.value,pv(s,0),pv(s,Telemetry.ENGINE_LOAD),pv(s,2),pv(s,Telemetry.INTAKE));
        if(f.version()!=fuelSaved&&(refuel||now-fuelSavedAt>=60000||now<fuelSavedAt)){fuelSavedAt=now;fuelSaved=f.version();st.put(FuelCheck.KEY,f.encode());}
    }
    private static String maintTick(Telemetry.Sample[] s,long now){
        powerTick(s,now);
        MaintItems.Store st=maintStore;if(st==null)return null;
        if(maintLastTick!=Long.MIN_VALUE&&now>=maintLastTick&&now-maintLastTick<250)return null;   // MaintLog keeps 200 ms anyway: no snapshot per frame
        maintLastTick=now;MaintLog.tick(s,now,System.currentTimeMillis(),CarEngine.dpf.state());
        clutchTick(s,st,now);fuelTick(s,st,now);
        int starts=MaintLog.total().starts;Telemetry.Sample odo=s[Telemetry.ODOMETER];
        if(starts==maintCheckedStarts||!odo.valid||!(odo.value>0))return null;
        maintCheckedStarts=starts;
        int today=MaintItems.today(),first=MaintItems.firstRegDate(st);
        MaintJudge.Verdict vd=MaintJudge.judge(MaintJudge.mode(st),MaintLog.sinceOil(),odo.value);
        java.util.EnumMap<MaintItems.Id,MaintItems.Left> lefts=new java.util.EnumMap<MaintItems.Id,MaintItems.Left>(MaintItems.Id.class);
        for(MaintItems.Id id:MaintItems.shown(DATA.profile()))lefts.put(id,MaintItems.left(id,MaintItems.load(st,id),vd.severe&&MaintItems.hasSevere(id),odo.value,today,first));
        java.util.List<MaintItems.Id> due=MaintJudge.due(lefts,st,today);
        if(due.isEmpty())return null;
        MaintItems.Id id=due.get(0);MaintItems.Left l=lefts.get(id);
        String what=l.overdue?UiText.t("지남"):!Float.isNaN(l.km)&&l.km<=1000?String.format(java.util.Locale.US,"%,d km ",Math.round(l.km))+UiText.t("남음"):l.days+UiText.t("일")+" "+UiText.t("남음");
        String text=UiText.t("정비")+": "+UiText.t(MaintItems.label(id))+" "+what+(due.size()>1?" · "+UiText.t("외")+" "+(due.size()-1)+UiText.t("개"):"");
        PitRenderer.maintBanner=text;PitRenderer.bannerMaint=true;PitRenderer.maintBannerUntil=0;   // 0 = not shown yet: PitRenderer starts the 6 s on the first frame it can be seen
        android.util.Log.i("VehicleDash","Maintenance reminder: "+due);
        return text;
    }
    /** The last trouble-code read's count and how many ECUs it could not read (DtcDialog), for 정비's 상태 tab. */
    static void maintDtc(int count,int unread){MaintItems.Store st=maintStore;if(st==null)return;st.put(MaintenanceCluster.DTC_COUNT,String.valueOf(count));st.put(MaintenanceCluster.DTC_UNREAD,String.valueOf(unread));st.put("maint_dtc_date",String.valueOf(MaintItems.today()));}
    /** Opens a screen from outside (the floating window's reminder): DashboardActivity's intent extra "screen". */
    // --- 설정 → 내비 (from upstream 76f968f 9d73c74 32729a1 0e8a0be; our settings rows) ---
    /** The navigation's OSDs on the dashboard (NaviOsd, needs the patched navigation) and the turn card (NaviHud, from the
     *  cluster dump: no patch needed; over 내 차 and 네온 드라이브 only, the other pages have the header chip). Off, or the dashboard away: the stock OSD. */
    public static volatile boolean naviOsd,naviHud;
    /** 설정 → 내비 → 앞길 지도 / 제한속도 · 카메라: parts of the 안내 카드 (NaviHud), both on by default (patch v2 data only). */
    public static volatile boolean naviMini=true,naviSafety=true;   // both off until the owner switches them on (설정 → 내비)
    /** 설정 → 내비 → 지도 자주 그리기: the next 패치 설치 puts it into the navigation (or leaves it out); off by default. */
    private boolean naviMap;
    /** An index into SettingsLayout.NAVI_ALPHAS. */
    public static volatile int naviAlpha;
    public static int naviAlphaValue(){return SettingsLayout.NAVI_ALPHAS[Math.max(0,Math.min(SettingsLayout.NAVI_ALPHAS.length-1,naviAlpha))];}
    /** The screen on show (ClusterPicker number), -1 when the dashboard is away: the overlays take its look (OsdSkin). */
    public static int shownScreen(){VehicleDash d=current.get();return d==null||!d.resumed||d.getVisibility()!=VISIBLE?-1:d.screen;}
    /** 설정 is open: the turn card steps aside. */
    public static boolean settingsOpen(){VehicleDash d=current.get();return d!=null&&d.picker&&d.editing;}
    private long naviReadAt;private boolean naviWasBusy;private int naviState=-1,naviVersion,naviMapIn;
    /** The pane's state: the service's progress every half second (shared preferences), the patch state (a hash of the
     *  factory odex) only when the pane opens and when an install or removal ends. */
    private void naviRefresh(boolean full){
        long now=SystemClock.elapsedRealtime();if(!full&&now-naviReadAt<500)return;naviReadAt=now;
        PitRenderer.NaviView n=renderer.navi;
        try{boolean busy=com.veloster.navipatch.NaviPatchService.busy(activity);
            if(full||naviState<0||naviWasBusy&&!busy){com.veloster.navipatch.NaviPatchStatus p=com.veloster.navipatch.NaviPatchStatus.read(activity);naviState=p.state;naviVersion=p.version;naviMapIn=p.mapPace;}
            naviWasBusy=busy;n.busy=busy;n.error=com.veloster.navipatch.NaviPatchService.failed(activity);n.percent=com.veloster.navipatch.NaviPatchService.percent(activity);
            n.step=com.veloster.navipatch.NaviPatchService.step(activity);n.detail=com.veloster.navipatch.NaviPatchService.detail(activity);}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","navi patch state: "+e);}
        n.state=Math.max(0,naviState);n.version=naviVersion;n.latest=com.veloster.navipatch.NaviPatcher.VERSION;n.osd=naviOsd;n.hud=naviHud;n.mini=naviMini;n.safety=naviSafety;n.alpha=naviAlpha;n.driving=driving();n.map=naviMap;n.mapIn=naviMapIn;
    }
    /** 정비's rule (MaintDialogs.parked): 고장코드 asks the car nothing then. */
    static boolean moving(){return !MaintDialogs.parked(DATA.sample(7,SystemClock.elapsedRealtime()));}
    /** ECU 번호: why nothing may be asked now (EcuId.refuse), null = standing. */
    static String idsRefuse(){if(ObdOnly.car())return EcuId.refuse(false,Float.NaN);Telemetry.Sample s=DATA.sample(7,SystemClock.elapsedRealtime());return EcuId.refuse(s.valid,s.value);}
    /** ... and is there a transmission to ask (CarSense.tcu). */
    static int idsTcu(){return CarModel.current().asks()?DATA.profile().trans!=VehicleProfile.Trans.MT?1:0:CarSense.tcu();}
    /** Moving (speed above 3 km/h): no navigation patch install or removal then. */
    private boolean driving(){Telemetry.Sample sp=DATA.sample(7,SystemClock.elapsedRealtime());return sp.valid?sp.value>3:ObdOnly.unsure();}
    private void naviTap(int i,float x,SharedPreferences.Editor e){
        if(i==SettingsLayout.NAVI_OSD){naviOsd=!naviOsd;e.putBoolean("navi_osd",naviOsd);}
        else if(i==SettingsLayout.NAVI_HUD){naviHud=!naviHud;e.putBoolean("navi_hud",naviHud);}
        else if(i==SettingsLayout.NAVI_MINI){naviMini=!naviMini;e.putBoolean("navi_mini",naviMini);}
        else if(i==SettingsLayout.NAVI_SAFETY){naviSafety=!naviSafety;e.putBoolean("navi_safety",naviSafety);}
        else if(i==SettingsLayout.NAVI_MAP)naviMapTap();
        else if(i==SettingsLayout.NAVI_ALPHA){int sg=segTap(SettingsLayout.PANE_R,x,SettingsLayout.NAVI_ALPHAS.length,SettingsLayout.SEG_W);naviAlpha=sg>=0?sg:(naviAlpha+1)%SettingsLayout.NAVI_ALPHAS.length;e.putInt("navi_alpha",naviAlpha);}
        else if(i==SettingsLayout.NAVI_INSTALL||i==SettingsLayout.NAVI_REMOVE){
            final boolean install=i==SettingsLayout.NAVI_INSTALL;PitRenderer.NaviView n=renderer.navi;
            if(install&&!CarModel.current().asks()){say(UiText.t("시험 차종 · 지원 안 함"));return;}   // 원래대로 stays: an AD may have the patch from before
            if(n.busy){say(UiText.t("내비 패치 작업 중"));return;}
            if(install&&driving()){say(UiText.t("주행 중 설치 불가"));return;}
            if(install&&n.state==com.veloster.navipatch.NaviPatchStatus.NO_NAVI){say(UiText.t("순정 내비 없음"));return;}
            if(!install&&n.state!=com.veloster.navipatch.NaviPatchStatus.PATCHED&&n.state!=com.veloster.navipatch.NaviPatchStatus.OUTDATED&&n.state!=com.veloster.navipatch.NaviPatchStatus.FACTORY_CHANGED){say(UiText.t("이미 순정 내비"));return;}
            if(install){naviInstallAsk();return;}
            new Win(activity).setTitle(UiText.t("순정 내비로 되돌리기"))
                .setMessage(UiText.t("· 내비 패치만 지움 · 순정 내비로\n· 내비 데이터 백업 뒤 그대로 둠\n· 내비 잠시 재시작\n· 끝나면 내비 패치 줄에 결과\n· 다시 쓰려면 [패치 설치]"))
                .setPositiveButton(UiText.t("되돌리기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                    com.veloster.navipatch.NaviPatchService.start(activity,false,false);naviRefresh(true);invalidate();}})
                .setNegativeButton(UiText.t("취소"),null).show();
        }
    }
    /** 지도 자주 그리기: on after a window on what it does and costs; off at once. Either way only the next 패치 설치 changes the
     *  navigation (PitRenderer says 다시 설치 필요 while the two disagree). */
    private void naviMapTap(){
        if(renderer.navi.busy){say(UiText.t("내비 패치 작업 중"));return;}
        if(naviMap){naviMapSet(false);return;}
        if(!CarModel.current().asks()){say(UiText.t("시험 차종 · 지원 안 함"));return;}
        if(naviState==com.veloster.navipatch.NaviPatchStatus.NO_NAVI){say(UiText.t("순정 내비 없음"));return;}
        new Win(activity).setTitle(UiText.t("지도 자주 그리기"))
            .setMessage(UiText.t("하는 일 · 순정 내비의 전체 지도를 더 자주 그림 · 화질 그대로\n주의 · CPU를 더 씀 · 플로팅·카플레이와 함께면 화면이 끊길 수 있음\n적용 · 켠 뒤 [패치 설치]나 [다시 설치] · 1~2분\n이것만 끄기 · 끈 뒤 [다시 설치] · 길안내 연동은 그대로\n[원래대로] · 길안내 연동까지 모두 풀림"))
            .setPositiveButton(UiText.t("켜기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){naviMapSet(true);}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    private void naviMapSet(boolean on){
        naviMap=on;activity.getSharedPreferences("pit_vehicle_ui",0).edit().putBoolean("navi_map_pace",on).apply();naviRefresh(true);
        if(renderer.navi.mapStale())say(UiText.t("[다시 설치]를 눌러야 적용"));invalidate();
    }
    /** [패치 설치]: what it changes and the risks, then a red button held for NAVI_HOLD_MS (letting go early cancels) —
     *  the way 내 앱 → 대시보드 앱 삭제 asks (SelfRemove), so a stray tap installs nothing. */
    static final long NAVI_HOLD_MS=3000;
    private void naviInstallAsk(){
        final android.os.Handler h=new android.os.Handler();
        android.widget.LinearLayout box=new android.widget.LinearLayout(activity);box.setOrientation(android.widget.LinearLayout.VERTICAL);box.setPadding(20,6,20,4);
        android.widget.ScrollView scroll=new android.widget.ScrollView(activity);
        android.widget.TextView msg=new android.widget.TextView(activity);msg.setTextSize(13);
        msg.setText(UiText.t("목적 · 순정 내비 알림(OSD)을 계기판에 표시\n되는 것 · 단속 카메라·안내·경고를 계기판 모양으로\n· 투명도 조절 · 끄면 순정 알림 그대로\n· 회전(HUD)은 패치 없이 동작")   // purpose and what it does first, then the warning (owner 12-10); the red button never scrolls away
            +"\n"+UiText.t("바꾸는 것\n· 순정 내비 앱(com.mnsoft.navi)을 이 차에서 고쳐 업데이트로 설치\n· /system 원본은 그대로 · 내비 데이터 먼저 백업\n· 설치 중 내비 잠시 재시작 · 1~2분")
            +"\n"+UiText.t("주의\n· 순정 내비·시스템 업데이트 전 [원래대로] 먼저\n· 순정에 없는 수정 · 내비 오류 생길 수 있음\n· 책임은 본인")
            +"\n"+UiText.t("되돌리기\n· 설정 → 내비 → [원래대로] · 내비 데이터 그대로")
            +(naviMap?"\n"+UiText.t("지도 자주 그리기 · 켬\n· CPU를 더 씀 · 화면이 끊길 수 있음\n· 이것만 빼려면 끄고 [다시 설치]"):""));
        scroll.addView(msg);box.addView(scroll,new android.widget.LinearLayout.LayoutParams(-1,0,1));
        final android.widget.TextView red=new android.widget.TextView(activity);red.setTextSize(18);red.setTextColor(0xffffffff);red.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        red.setGravity(Gravity.CENTER);red.setBackgroundColor(0xffc62828);red.setText(UiText.t("3초 누르면 설치 · 떼면 취소"));
        android.widget.LinearLayout.LayoutParams rp=new android.widget.LinearLayout.LayoutParams(-1,60);rp.topMargin=6;box.addView(red,rp);
        final android.app.AlertDialog dialog=new Win(activity).setTitle(UiText.t("순정 내비 패치 설치")).setView(box).setNegativeButton(UiText.t("취소"),null).create();
        final long[] down={0};
        final Runnable count=new Runnable(){public void run(){
            if(down[0]==0)return;
            long left=NAVI_HOLD_MS-(SystemClock.elapsedRealtime()-down[0]);
            if(left<=0){down[0]=0;dialog.dismiss();
                if(driving()){say(UiText.t("주행 중 설치 불가"));return;}
                com.veloster.navipatch.NaviPatchService.start(activity,true,naviMap);naviRefresh(true);invalidate();return;}
            red.setText(UiText.t("계속 누르기")+"  "+(left/1000+1));h.postDelayed(this,100);
        }};
        red.setOnTouchListener(new View.OnTouchListener(){public boolean onTouch(View v,MotionEvent e){
            int act=e.getAction();
            if(act==MotionEvent.ACTION_DOWN){down[0]=SystemClock.elapsedRealtime();h.post(count);}
            else if((act==MotionEvent.ACTION_UP||act==MotionEvent.ACTION_CANCEL)&&down[0]!=0){down[0]=0;h.removeCallbacks(count);red.setText(UiText.t("3초 누르면 설치 · 떼면 취소"));}
            return true;
        }});
        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener(){public void onDismiss(android.content.DialogInterface d){down[0]=0;h.removeCallbacks(count);}});
        dialog.show();
    }
    // ---- 시험용 바로가기 (owner 12-18, docs/TEST_SHORTCUTS.md): adb shell am broadcast -a com.veloster.dashboard.TEST --es c "..."
    // (TestReceiver: the DUMP permission keeps every other app out). Main thread; one "TEST ..." line each, tag I30TEST. ----
    private static Thread fakeRun;
    private static void testLog(String s){android.util.Log.i(TestShortcut.TAG,s);
        if(rowsBusy&&(s.startsWith("TEST rows")||s.startsWith("TEST tap")||s.startsWith("TEST refused rows")||s.startsWith("TEST refused tap")))rowsNext();}   // its last line: the next one (posted, after this one's row lines)
    /** rows · tap one at a time (QA 12-19: two "rows N" back to back mixed their lines under the last page's name): one sent
     *  while another waits for its frame is queued and runs after that one's last line (testLog), or after ROWS_MAX_MS.
     *  ponytail: the end is told by the line's start, a new rows / tap line must keep "TEST rows" · "TEST tap" in front. */
    private static final java.util.ArrayDeque<String> rowsQ=new java.util.ArrayDeque<String>();
    private static boolean rowsBusy;private static int rowsSeq;private static android.content.Context rowsCtx;
    private static final long ROWS_MAX_MS=5000;
    private static void rowsStart(android.content.Context c){rowsBusy=true;rowsCtx=c;final int n=++rowsSeq;
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){if(rowsBusy&&rowsSeq==n)rowsNext();}},ROWS_MAX_MS);}
    private static void rowsNext(){rowsSeq++;final String n=rowsQ.poll();if(n==null){rowsBusy=false;return;}
        new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable(){public void run(){test(rowsCtx,n,-1);}});}   // -1: its turn (the slot stays held)
    /** A command; the screen ones (screen, settings) first bring the dashboard up and run again once it is (up to 4 s). */
    public static void test(final android.content.Context c,final String cmd){test(c,cmd,0);}
    private static void test(final android.content.Context c,final String cmd,final int tries){
        if(cmd==null||cmd.trim().isEmpty()){testLog("TEST ? (--es c \"screen 32 3 | settings 1 | set k v | get k | launch | music a|t | nav TURN 270 300 | rows [N] | tap NAME [VALUE] | hscan cut 5 | hscan play FILE | obd probe | gps ID [KMH] | bt cut 10 | btup bench 30 | bright bench 30 | dump | restart | prefs save | prefs load | lang ko | play FILE | audit\")");return;}
        final String[] w=cmd.trim().split("\\s+");final String verb=w[0];long now=SystemClock.elapsedRealtime();
        Telemetry.Sample sp=DATA.sample(7,now);boolean live=now-hscanAt<Telemetry.FAST_STALE_MS,moving=sp.valid&&sp.value>0&&fakeRun==null||live&&HSCAN_CUT.on(now);   // a real car under "hscan cut": its speed unknown, taken as moving
        final VehicleDash d=current.get();
        try{
            if(verb.equals("ui")){if(d==null){testLog("UI no dashboard"+uiValues());return;}d.ui(null,null,0);return;}   // 화면 설명: read only, any speed
            if(verb.equals("audit")){if(d==null||!d.resumed){testLog("AUDIT no dashboard");return;}d.audit();return;}   // 잘림 · 겹침 (T5): read only
            if(verb.equals("prefs")&&(w.length<2||!w[1].equals("load"))){testLog(PrefsSnap.test(c,w.length>1?w[1]:"",w.length>2?w[2]:null));return;}   // S2: save is read only
            if(verb.equals("play")){play(c,w);return;}   // 시험 시나리오 (T1): each step is a command and checked as one
            if(verb.equals("screen")||verb.equals("settings")||verb.equals("press")||verb.equals("touch")){
                if(d==null||!d.resumed){if(tries>=8){testLog("TEST "+verb+": no dashboard");return;}
                    if(tries==0)c.startActivity(new android.content.Intent(c,com.veloster.dashboard.DashboardActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK|android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP));
                    new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){test(c,cmd,tries+1);}},500);return;}
                if(verb.equals("press")){if(w.length<2){testLog("TEST press ID [tap|hold|left|right|up|down] (ids: ui)");return;}d.ui(w[1],w.length>2?w[2]:"tap",0);return;}
                if(verb.equals("touch")){if(w.length<3){testLog("TEST touch X Y [hold|left|right|up|down] (800 x 480)");return;}d.touch(new Taps().add("touch","","",Float.parseFloat(w[1]),Float.parseFloat(w[2]),Float.parseFloat(w[1]),Float.parseFloat(w[2]),7),w.length>3?w[3]:"tap","TEST touch "+w[1]+" "+w[2]);return;}
                if(verb.equals("screen")){int s=-1;String n=w.length>1?w[1]:"";
                    try{s=Integer.parseInt(n);}catch(NumberFormatException e){for(int i=0;i<ClusterPicker.NAMES.length;i++)if(ClusterPicker.NAMES[i].replace(" ","").equalsIgnoreCase(n))s=i;}
                    if(!ClusterPicker.has(s)){testLog("TEST screen "+n+": no such screen");return;}
                    if(((d.hidden|ClusterPicker.missing())&(1L<<s))!=0){testLog("TEST screen "+s+": off in the screen list");return;}   // a hidden screen: showCluster would open the next shown one (12-19 car: 13·20·21 → 37)
                    if(w.length>2){PitRenderer.look(s,Integer.parseInt(w[2]));d.lookSave();}   // 모습 · 탭 as a tap would leave it (saved)
                    d.screen=s;d.picker=false;d.editing=false;d.showCluster();d.invalidate();testLog("TEST screen "+s+" look "+PitRenderer.look(s));return;}
                String n=w.length>1?w[1]:"";if(n.equals("close")){d.closeSettingsNow();testLog("TEST settings closed");return;}
                int k=SettingsLayout.SCREENS;try{k=Integer.parseInt(n);}catch(NumberFormatException e){for(int i=0;i<SettingsLayout.CATS.length;i++)if(SettingsLayout.CATS[i].replace(" ","").equals(n))k=i;}
                if(k<0||k>=SettingsLayout.DONE){testLog("TEST settings "+n+": no such page");return;}
                d.picker=true;d.editing=true;d.pickSlot=-1;SettingsLayout.spick=-1;d.renderer.devOpen=false;d.renderer.linkOpen=false;if(k!=SettingsLayout.SOUND)d.revStop();else d.soundOpen();d.settingsCat=k;d.settingsScroll=w.length>2?Math.max(0,Math.min(SettingsLayout.maxPaneScroll(k),Float.parseFloat(w[2]))):0;if(k==SettingsLayout.NAVI)d.naviRefresh(true);d.showCluster();d.invalidate();testLog("TEST settings "+k+" "+SettingsLayout.CATS[k]+(d.settingsScroll>0?" scrolled "+(int)d.settingsScroll:""));return;}
            SharedPreferences p=c.getSharedPreferences("pit_vehicle_ui",0);
            if(verb.equals("get")){StringBuilder b=new StringBuilder("TEST get");java.util.Map<String,?> all=p.getAll();
                if(w.length==1)for(java.util.Map.Entry<String,?> e:new java.util.TreeMap<String,Object>(all).entrySet())b.append(' ').append(e.getKey()).append('=').append(e.getValue());
                for(int i=1;i<w.length;i++)b.append(' ').append(w[i]).append('=').append(all.containsKey(w[i])?all.get(w[i]):"(none)");
                testLog(b.toString());return;}
            if(verb.equals("set")){if(w.length<3){testLog("TEST set: key value");return;}
                String v=cmd.trim().split("\\s+",3)[2];Object o=TestShortcut.typed(p.getAll().get(w[1]),v),was=p.getAll().get(w[1]);SharedPreferences.Editor e=p.edit();
                if(o instanceof Boolean)e.putBoolean(w[1],(Boolean)o);else if(o instanceof Integer)e.putInt(w[1],(Integer)o);else if(o instanceof Long)e.putLong(w[1],(Long)o);else if(o instanceof Float)e.putFloat(w[1],(Float)o);else e.putString(w[1],(String)o);
                e.commit();com.veloster.dashboard.FloatService.startIfOn(c);if(d!=null&&d.activity!=null)d.applySynced();   // as the phone's edits: what applySynced reads is live now, the rest at "restart"
                if(w[1].startsWith("engine_sound")){floatSoundDirty=true;   // 사운드 values live too (before 12-21 they waited for a restart: the app kept the old 100 % while the file said 0 %)
                    if(d!=null){d.soundLoad(p);d.applySound();if(w[1].equals("engine_sound_place")||w[1].equals("engine_sound_fast")||w[1].equals("engine_sound_yield")||w[1].equals("engine_sound_process"))d.sound.play(-1);}}   // read at thread start: the tick starts it again
                testLog("TEST set "+w[1]+" "+was+" -> "+o);return;}
            if(verb.equals("prefs")||verb.equals("lang")){   // S2's load · 언어: settings change, not on the move
                if(verb.equals("prefs")){testLog(PrefsSnap.test(c,"load",w.length>2?w[2]:null));return;}
                String l=w.length>1?w[1]:"";if(!l.equals("ko")&&!l.equals("en")&&!l.equals("auto")){testLog("TEST lang ko | en | auto");return;}
                String was=LanguageSettings.selection(c);LanguageSettings.save(c,l);testLog("TEST lang "+was+" -> "+l+" (restart to show)");return;}
            if(verb.equals("btup")){testLog(BtInstall.test(c,w));return;}   // 시험 창구 (item 363): a bench unit takes the phone's update, any speed (nothing to the screen until a stop)
            if(verb.equals("obd")){   // the identifiers no screen shows (ObdLive.PROBE), once each, read only: any speed, as the poller's own requests
                if(w.length<2||!w[1].equals("probe")){testLog("TEST obd probe");return;}
                if(!engineOn){testLog("TEST obd probe: the car data is not held (open the dashboard or the floating window)");return;}
                ObdLive.probeNow=true;testLog("TEST obd probe: asked"+(ObdLive.held()?" once the start-up wait is over":"")+", see OBD probe in the log");return;}
            if(verb.equals("car")){   // a bench unit as another car (CarModel): its table, values and refusals; bright bench's rules
                String me=null;try{me=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception e){/* null: refused */}
                String no=com.veloster.carplayhub.usb.UsbBundle.benchRefuse(me,android.os.Build.PRODUCT);if(no!=null){testLog("TEST refused car: "+no);return;}
                if(w.length>1){CarModel.bench=w[1].equals("off")?null:w[1];CarModel.use(android.os.Build.PRODUCT);if(d!=null){d.showCluster();d.postInvalidate();}}   // showCluster: off a screen that car has not
                testLog("TEST car "+CarModel.current().tag()+", requests "+(CarModel.current().asks()?"open":"closed"));return;}
            if(verb.equals("rear")){   // 후방 보기 as if the camera sent one colour (RearSignal), the camera itself as it is; bright bench's rules
                String me=null;try{me=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception e){/* null: refused */}
                String no=com.veloster.carplayhub.usb.UsbBundle.benchRefuse(me,android.os.Build.PRODUCT);if(no!=null){testLog("TEST refused rear: "+no);return;}
                String how=w.length>1?w[1]:"";int f=how.equals("black")?0:how.equals("blue")?0xff:how.equals("gray")?0x131313:how.equals("night")?-4:how.equals("off")?-1:-2;
                if(f!=-2)com.veloster.dashboard.RearPip.fake=f;testLog(f==-2?"TEST rear black | blue | gray | night | off":"TEST rear "+how);return;}
            if(verb.equals("cruise")){   // 크루즈 · 차로 as if the car said so (Telemetry.cruiseTold); bright bench's rules
                String me=null;try{me=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception e){/* null: refused */}
                String no=com.veloster.carplayhub.usb.UsbBundle.benchRefuse(me,android.os.Build.PRODUCT);if(no!=null){testLog("TEST refused cruise: "+no);return;}
                java.util.List<String> cv=java.util.Arrays.asList("none","off","on"),lv=java.util.Arrays.asList("none","","wait","lost","both","assist");
                int cr=w.length>2?cv.indexOf(w[1]):-1,ln=w.length>2?lv.indexOf(w[2]):-1,secs=w.length>3?Integer.parseInt(w[3]):120;
                if(w.length==2&&w[1].equals("stop"))DATA.cruiseTold(CruiseLane.NONE,CruiseLane.NONE,0);
                else if(w.length>1&&w[1].equals("gone")){long at=SystemClock.elapsedRealtime();DATA.laneGone(at,at+(w.length>2?Integer.parseInt(w[2]):120)*1000L);}   // 풀림 표시
                else if(cr<0||ln<0){testLog("TEST cruise on|off|none both|assist|wait|lost|none [S] | cruise gone [S] | cruise stop");return;}
                else DATA.cruiseTold(cr-1,ln-1,SystemClock.elapsedRealtime()+secs*1000L);
                testLog("TEST "+cmd.trim());return;}
            if(verb.equals("restart")){testLog("TEST restart");if(d!=null&&d.activity!=null)d.restartApp();return;}
            if(verb.equals("daynight")){String m=w.length>1?w[1]:"";int v=m.equals("night")?2:m.equals("day")?1:m.equals("auto")?DayNight.UNKNOWN:-9;   // the stock screen mode (DayNight.oemDim) as the car would send it: B 밤 · the floating window's day / night on a bench unit
                if(v==-9){testLog("TEST daynight day | night | auto");return;}DayNight.oemDim=v;FloatPanel.dayNightReset();if(d!=null)d.postInvalidate();testLog("TEST daynight "+m);return;}
            if(verb.equals("bright")){String how=w.length>1?w[1]:"";long u=DayNight.benchDayUntil;   // 시험 밝게 (bench): a bench unit's evening (clock = night) shows the day look; btup bench's rules: test build, not pd_kr, memory, BENCH_MAX_MIN
                if(how.equals("bench")){String me=null;try{me=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception e){/* null: refused */}
                    String no=com.veloster.carplayhub.usb.UsbBundle.benchRefuse(me,android.os.Build.PRODUCT);if(no!=null){testLog("TEST refused bright bench: "+no);return;}
                    int m=Math.max(1,Math.min(BtInstall.BENCH_MAX_MIN,w.length>2?Integer.parseInt(w[2]):BtInstall.BENCH_MIN));DayNight.benchDayUntil=now+m*60000L;}
                else if(how.equals("off"))DayNight.benchDayUntil=0;
                else{testLog("TEST bright bench [MINUTES] | bright off: "+(u!=0&&now<u?"on, "+(u-now)/60000+" min left":"off")+", night "+DayNight.HOLD.night+" ("+FloatPanel.dnSource+")");return;}
                FloatPanel.dayNightReset();if(d!=null)d.postInvalidate();testLog("TEST bright "+how+(how.equals("bench")?" "+(DayNight.benchDayUntil-now)/60000+" min":""));return;}
            if(verb.equals("stall")){String me=null;try{me=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception e){/* null: refused */}   // the main thread hangs, for the 멈춤 record (StallWatch); btup bench's rules
                String no=com.veloster.carplayhub.usb.UsbBundle.benchRefuse(me,android.os.Build.PRODUCT);if(no!=null){testLog("TEST refused stall: "+no);return;}
                final int s=Math.max(1,Math.min(30,w.length>1?Integer.parseInt(w[1]):8));testLog("TEST stall "+s+" s");
                new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable(){public void run(){long t=SystemClock.uptimeMillis();SystemClock.sleep(s*1000L);testLog("TEST stall over: "+(SystemClock.uptimeMillis()-t)+" ms");}});return;}
            if(verb.equals("dump")){String ver="?";try{ver=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception e){/* ? */}
                testLog("TEST state app "+ver+", "+(d==null?"no dashboard":"screen "+d.screen+" look "+PitRenderer.look(d.screen)+(d.picker&&d.editing?", settings "+d.settingsCat:d.picker?", list":"")+(d.resumed?"":" (behind)")
                    +String.format(java.util.Locale.US,", draw %.1f ms last %.1f ms, %d frames",d.drawCost,d.lastFrameMs,d.drawFrames))
                    +", engine "+engineOn+", "+(sp.valid?sp.value+" km/h":"no speed")+(live?", hscan live":"")+", theme "+p.getString("theme","n")+", screen_fx "+p.getBoolean("screen_fx",false)+", float "+(FloatPanel.shape!=FloatPanel.OFF?"on":"off"));return;}
            if(verb.equals("rows")||verb.equals("tap")){
                if(tries==0&&rowsBusy){rowsQ.add(cmd);return;}if(tries<=0)rowsStart(c);   // one at a time (rowsQ); 1: rows N's own second step
                if(verb.equals("rows")&&w.length>1){test(c,"settings "+w[1],0);new android.os.Handler().postDelayed(new Runnable(){public void run(){test(c,"rows",1);}},600);return;}   // rows N: that page first
                if(d==null||!d.resumed){testLog("TEST "+verb+": no dashboard (settings N first)");return;}
                d.testRows(w,0);return;}
            if(verb.equals("gc")){   // GC 부하 (owner 12-22 :sound 측정): garbage in this process for N s (default 20, max 120), so Dalvik's GC_FOR_ALLOC stops its threads as in the car; refused while driving or on real car data
                if(moving||live){testLog("TEST refused gc: "+(moving?"driving":"real car data coming"));return;}
                final int secs=w.length>1?Math.max(1,Math.min(120,Integer.parseInt(w[1]))):20;
                new Thread(new Runnable(){public void run(){long end=SystemClock.uptimeMillis()+secs*1000L;byte[][] keep=new byte[48][];int k=0;long n=0;
                    while(SystemClock.uptimeMillis()<end){keep[k++%keep.length]=new byte[256*1024];n++;if((n&15)==0)SystemClock.sleep(2);}
                    testLog("TEST gc done: "+n+" x 256 KB in "+secs+" s");}},"test-gc").start();
                testLog("TEST gc "+secs+" s");return;}
            if(verb.equals("synthbench")){   // the two synthesizers' CPU on this head unit (owner 12-23): into memory, no output is opened
                if(moving){testLog("TEST refused synthbench: driving");return;}
                if(w.length>1&&w[1].equalsIgnoreCase("java")){   // EngineSynth's engines, the 사용자 기여 ones among them
                    new Thread(new Runnable(){public void run(){float[] f=new float[512];int[] es={0,3,8,20,21,22,23,24};UserV6Load.prepare(c);SystemClock.sleep(1500);
                        for(int e:es){if(e>=20&&!SettingsLayout.user(e))continue;EngineSynth y=new EngineSynth(EngineSynth.RATE,EngineSynth.voice(e,0));long t=0;int n=0;
                            for(int k=0;k<420;k++){int g=1+k/60%6;y.set(k%60<50?2000+k%60*85:3500,k%60<45?1:0,.8,g,true,40+k%60);if(k==40)t=android.os.Debug.threadCpuTimeNanos();y.render(f,0,512,.7);if(k>=40)n+=512;}
                            testLog("TEST synthbench java "+SettingsLayout.engineName(e)+": "+(android.os.Debug.threadCpuTimeNanos()-t)/1000000*EngineSynth.RATE/n+" ms of CPU per s of sound");}
                        testLog("TEST synthbench java done");}},"test-synth").start();return;}
                if(w.length>1&&w[1].equalsIgnoreCase("pedal")){final int hz=w.length>2&&w[2].equals("22050")?22050:44100;   // 페달 반응: off, 보통, 강하게, the pedal pressed and let go all the time (the most it costs)
                    new Thread(new Runnable(){public void run(){double[] by={0,1,1.5};testLog("TEST synthbench pedal "+hz+" Hz, ms of CPU per s of sound: off, 보통, 강하게");
                        for(int k=SynthSet.A;k<=SynthSet.B&&SynthRig.there();k++)for(int e=0;e<SynthSet.engine(k).names.length;e++){StringBuilder s=new StringBuilder();
                            for(double x:by){double best=9;for(int n=0;n<3;n++){double[] r=SynthRig.bench(k-1,e,hz,1.5,x);if(r==null){testLog("TEST synthbench: not enough memory");return;}best=Math.min(best,r[0]);}s.append(String.format(java.util.Locale.US," %.1f",best*1000));}
                            testLog("TEST synthbench pedal "+(k==SynthSet.A?"a":"b")+" "+SynthSet.engine(k).names[e]+":"+s);}
                        try{final android.content.res.AssetManager am=c.getAssets();ExhaustEngine pack=ExhaustEngine.open(new EngineSamplePack.Files(){public java.io.InputStream open(String name)throws java.io.IOException{return am.open(ExhaustEngine.ASSETS+"/"+name);}});StringBuilder s=new StringBuilder();
                            for(double x:by){double best=9e9;PedalTone.churn(new ExhaustEngine(pack),x,20);for(int n=0;n<3;n++){long t=android.os.Debug.threadCpuTimeNanos();PedalTone.churn(new ExhaustEngine(pack),x,160);best=Math.min(best,(android.os.Debug.threadCpuTimeNanos()-t)*1e-6*EngineSynth.RATE/(160*512));}s.append(String.format(java.util.Locale.US," %.1f",best));}
                            testLog("TEST synthbench pedal "+SettingsLayout.engineName(SettingsLayout.SOUND_CALM)+":"+s);}catch(java.io.IOException e){testLog("TEST synthbench: "+e);}
                        testLog("TEST synthbench pedal done");}},"test-synth").start();return;}
                if(!SynthRig.there()){testLog("TEST synthbench: no library here (the old sounds play)");return;}
                final String only=w.length>1?w[1].toLowerCase(java.util.Locale.US):"all";final int rate=w.length>2&&w[2].equals("22050")?22050:44100;
                if(!only.equals("a")&&!only.equals("b")&&!only.equals("all")){testLog("TEST synthbench [a|b|all|pedal] [22050] | synthbench java");return;}
                new Thread(new Runnable(){public void run(){long t0=SystemClock.uptimeMillis();
                    testLog("TEST synthbench "+rate+" Hz"+(SynthRig.neon()?" neon":" no neon")+", ms of CPU per s of sound, "+android.os.Build.CPU_ABI+", "+Runtime.getRuntime().availableProcessors()+" cores");
                    for(int k=SynthSet.A;k<=SynthSet.B;k++){if(!only.equals("all")&&only.equals("a")!=(k==SynthSet.A))continue;
                        String[] n=k==SynthSet.A?SynthSet.A_ENGINES:SynthSet.B_ENGINES;
                        for(int e=0;e<n.length;e++){double[] r=SynthRig.bench(k-1,e,rate,1.5,-1);if(r==null){testLog("TEST synthbench: not enough memory");return;}
                            testLog("TEST synthbench "+(k==SynthSet.A?"a":"b")+" "+n[e]+": "+Math.round(r[0]*1000)+(k==SynthSet.A?"":" physics, "+Math.round(r[1]*1000)+" loops, "+Math.round(r[2]*1000)+" grains, bake "+Math.round(r[3]*1000)+" / "+Math.round(r[4]*1000)+" ms"));}}
                    testLog("TEST synthbench done in "+(SystemClock.uptimeMillis()-t0)/1000+" s");}},"test-synth").start();return;}
            if(verb.equals("hscan")||verb.equals("bt")){final boolean bt=verb.equals("bt");String how=w.length>1?w[1]:"";
                if(how.equals("back")){if(bt)CarBtOut.uncut();else HSCAN_CUT.end(now);testLog("TEST "+verb+" back");return;}
                if(!bt&&how.equals("stop")){Thread f=fakeRun;if(f!=null&&f.getName().equals("test-hscan-play"))fakeRun=null;testLog("TEST hscan stop"+(f==null?": none playing":""));return;}
                if(!bt&&how.equals("play")){
                    if(moving||live){testLog("TEST refused hscan play: "+(moving?"driving ("+sp.value+" km/h)":"real car data coming"));return;}
                    if(!engineOn){testLog("TEST hscan play: the car data is not held (open the dashboard or the floating window)");return;}
                    if(fakeRun!=null){testLog("TEST hscan play: one under way");return;}
                    if(w.length<3){testLog("TEST hscan play FILE [SPEED] (an hscandump log, i30pd_port/logs)");return;}
                    hscanPlay(w[2],w.length>3?Float.parseFloat(w[3]):1);return;}
                if(!how.equals("cut")){testLog("TEST "+verb+" cut [SECONDS] | "+verb+" back"+(bt?"":" | hscan play FILE [SPEED] | hscan stop"));return;}
                if(moving){testLog("TEST refused "+verb+" cut: driving ("+sp.value+" km/h)");return;}
                final int secs=TestShortcut.Cut.secs(w,2);
                if(bt){testLog("TEST bt cut "+secs+" s: "+CarBtOut.cut(secs));return;}
                HSCAN_CUT.start(now,secs);testLog("TEST hscan cut "+secs+" s (fast values — after "+Telemetry.FAST_STALE_MS+" ms)"+(live?"":", no hscan coming now"));
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable(){public void run(){if(!HSCAN_CUT.on(SystemClock.elapsedRealtime()))testLog("TEST hscan cut over");}},secs*1000L+50);
                return;}
            // made-up values: never into a moving car or beside real hscan
            if(moving||live){testLog("TEST refused "+verb+": "+(moving?"driving ("+sp.value+" km/h)":"real car data coming"));return;}
            if(verb.equals("launch")){
                if(!engineOn){testLog("TEST launch: the car data is not held (open the dashboard or the floating window)");return;}
                if(fakeRun!=null){testLog("TEST launch: one under way");return;}
                Thread t=new Thread("test-launch"){public void run(){long t0=SystemClock.elapsedRealtime();
                    for(long n;(n=SystemClock.elapsedRealtime()-t0)<=TestShortcut.LAUNCH_END_S*1000&&fakeRun==this;SystemClock.sleep(81)){
                        float[] v=TestShortcut.launchAt(n/1000f);if(!HSCAN_CUT.on(SystemClock.elapsedRealtime()))for(int i=0;i<v.length;i++)tm(TestShortcut.LAUNCH_SIGS[i],v[i],true);arrive();}   // "hscan cut" drops these as hscan's
                    mainLoop.post(new Runnable(){public void run(){fakeRun=null;DriveStats st=CarEngine.stats;
                        testLog(String.format(java.util.Locale.US,"TEST launch done: 0-60 %.2f s, 0-100 %.2f s, 201 m %.2f s @ %.0f km/h, 0-100 best %.2f s",st.launch60,st.launch100,st.eighthS,st.eighthTrap,st.best[0]));}});}};
                fakeRun=t;t.start();testLog("TEST launch: "+(int)TestShortcut.LAUNCH_END_S+" s");return;}
            if(verb.equals("gps")){gpsRun(c,w);return;}
            if(verb.equals("music")){String[] a=cmd.trim().substring(5).trim().split("\\|");String artist=a.length>1?a[0]:"",title=a.length>1?a[1]:a[0];
                int sec=a.length>2?Integer.parseInt(a[2].trim()):200;mediaState.mode(0x36);mediaState.update(1,true,title,true,artist,true,0,true,sec*1000,false,now);mediaState.playback(1,1);
                if(a.length>3&&a[3].trim().length()>0)mediaState.artwork(1,true,a[3].trim(),null,false);   // 넷째 칸: album art file (/sdcard/…), read as a stock app's art URI
                if(a.length>4)try{java.io.File f=new java.io.File(a[4].trim());byte[] b=new byte[(int)Math.min(f.length(),65536)];java.io.DataInputStream in=new java.io.DataInputStream(new java.io.FileInputStream(f));try{in.readFully(b);}finally{in.close();}   // 다섯째 칸: made-up lyrics, an LRC file (none: 가사 없음); not kept
                    Lrc l=Lrc.parse(new String(b,"UTF-8"));mediaState.lyrics(ArtCache.key(artist,title),l==null?Lrc.NONE:l);}catch(java.io.IOException e){testLog("TEST music lyrics: "+e);}
                testLog("TEST music "+artist+" - "+title+(a.length>3?" art "+a[3].trim():""));return;}
            if(verb.equals("radio")){String[] a=cmd.trim().substring(5).trim().split("\\|");Object f=a[0].indexOf('.')>=0?(Object)Float.valueOf(a[0].trim()):Integer.valueOf(a[0].trim());
                String[] s=a.length>2?a[2].split(","):new String[0];int[] khz=new int[s.length];for(int i=0;i<khz.length;i++)khz[i]=Integer.parseInt(s[i].trim());
                mediaState.mode(2);mediaState.presets(khz.length==0?null:khz);testLog("TEST radio "+a[0]+(mediaState.radio(f,a.length>1?a[1]:"",now)?"":" out of range"));return;}
            if(verb.equals("nav")){if(w.length<4){testLog("TEST nav TYPE DIR METRES [S] (TYPE with _ for a space: U_TURN; off)");return;}
                final String nl=String.valueOf((char)10),dump="Navigation Cluster:"+nl+"  TBT Info:"+nl+"    Display Type = "+w[1].replace('_',' ')+nl+"    Direction = "+w[2]+nl+"    Distance = "+w[3]+nl+"  TBT SubInfo:"+nl+"    distance = 3.4"+nl;
                final int secs=w.length>4?Integer.parseInt(w[4]):30;
                new Thread("test-nav"){public void run(){for(int i=0;i<secs;i++){Tbt.set(Tbt.parse(dump),SystemClock.elapsedRealtime());SystemClock.sleep(1000);}}}.start();   // as TbtReader's polls
                testLog("TEST nav "+w[1]+" "+w[2]+" "+w[3]+" m for "+secs+" s");return;}
            testLog("TEST "+verb+": unknown");
        }catch(RuntimeException e){testLog("TEST "+cmd+": "+e);}
    }
    /** "gps ID [KMH] | gps stop" (서킷 · 와인딩): made-up fixes, one a second, along a circuit's or a winding road's own map line
     *  (Gps.take, as the receiver's): laps round the circuit, there and back on the road. A bench unit only: its laps are saved. */
    private static void gpsRun(android.content.Context c,String[] w){
        String id=w.length>1?w[1]:"";
        if(id.equals("stop")){Thread f=fakeRun;if(f!=null&&f.getName().equals("test-gps"))fakeRun=null;testLog("TEST gps stop");return;}
        String me=null;try{me=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception e){/* null: refused */}
        String no=com.veloster.carplayhub.usb.UsbBundle.benchRefuse(me,android.os.Build.PRODUCT);if(no!=null){testLog("TEST refused gps: "+no);return;}
        int ci=-1,wi=-1;for(int i=0;i<Circuits.count();i++)if(Circuits.id(i).equals(id))ci=i;
        for(int i=0;i<WindingTrack.count();i++)if(WindingData.ROADS[i][0].equals(id))wi=i;
        if(ci<0&&wi<0){testLog("TEST gps ID [KMH] | gps stop (a circuit's or a winding road's id: CircuitData, WindingData)");return;}
        if(fakeRun!=null){testLog("TEST gps: one under way");return;}
        final float kmh=w.length>2?Math.max(5,Math.min(340,Float.parseFloat(w[2]))):60;final boolean road=wi>=0;
        final double lat0=road?WindingTrack.road(wi).lat0:Circuits.start(ci)[0],lon0=road?WindingTrack.road(wi).lon0:Circuits.start(ci)[1];
        final TrackPath p=road?WindingTrack.road(wi).path:new TrackPath(Circuits.outline(ci,lat0,lon0));
        Thread t=new Thread("test-gps"){public void run(){double s=road?0:-kmh/3.6*1.5;int n=0;final Thread me=this;
            for(long due=SystemClock.elapsedRealtime();fakeRun==me;due+=1000){long now=SystemClock.elapsedRealtime();if(due>now)SystemClock.sleep(due-now);
                final float v=kmh*(1+.08f*(float)Math.sin(n++/9.));s+=v/3.6;
                double at=s;if(road){at=s%(2*p.length);if(at>p.length)at=2*p.length-at;}
                final double[] q=p.at(at);final double lat=lat0+q[1]/110540,lon=lon0+q[0]/(111320*Math.cos(Math.toRadians(lat0)));final long t=System.nanoTime()/1000000;
                mainLoop.post(new Runnable(){public void run(){if(fakeRun==me)Gps.take(lat,lon,4,v,t);}});}
            testLog("TEST gps done: "+n+" fixes, laps "+CircuitTrack.NOW.lap.laps+" kept "+CircuitTrack.NOW.log.size());}};
        fakeRun=t;t.start();testLog("TEST gps "+id+" "+kmh+" km/h");
    }
    /** "hscan play FILE [SPEED]" (owner 12-19 T2): a car's hscandump log (RAW hex lines, i30pd_port/logs) into the engine's
     *  entry as it came, the chunks spaced as recorded (PC_START..PC_END over their count, else 41 ms), SPEED times faster.
     *  A made-up run like "launch" (fakeRun: the screens may still change, real hscan refuses it); "hscan cut" drops its blocks. */
    private static void hscanPlay(final String path,final float speed){
        Thread t=new Thread("test-hscan-play"){public void run(){
            java.util.ArrayList<byte[]> chunks=new java.util.ArrayList<byte[]>();long from=0,to=0;
            try{java.io.BufferedReader in=new java.io.BufferedReader(new java.io.InputStreamReader(new java.io.FileInputStream(path),"UTF-8"));
                java.text.SimpleDateFormat f=new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS",java.util.Locale.US);
                try{for(String l;(l=in.readLine())!=null;){
                    if(l.startsWith("RAW ")){String[] h=l.substring(4).trim().split(" ");byte[] b=new byte[h.length];for(int i=0;i<h.length;i++)b[i]=(byte)Integer.parseInt(h[i],16);chunks.add(b);}
                    else if(l.startsWith("# PC_START=")){from=f.parse(l.substring(11,34)).getTime();}
                    else if(l.startsWith("# PC_END=")){to=f.parse(l.substring(9,32)).getTime();}}}
                finally{in.close();}}
            catch(Exception e){final Thread me=this;mainLoop.post(new Runnable(){public void run(){if(fakeRun==me)fakeRun=null;}});testLog("TEST hscan play "+path+": "+e);return;}
            float gap=(from>0&&to>from&&!chunks.isEmpty()?(to-from)/(float)chunks.size():41)/Math.max(.1f,speed);
            testLog(String.format(java.util.Locale.US,"TEST hscan play: %d chunks, %.0f s",chunks.size(),chunks.size()*gap/1000));
            com.veloster.dashboard.HscanReplay r=new com.veloster.dashboard.HscanReplay();long t0=SystemClock.elapsedRealtime();int blocks=0,i=0;
            for(;i<chunks.size()&&fakeRun==this;i++){long due=t0+(long)(i*gap),now=SystemClock.elapsedRealtime();if(due>now)SystemClock.sleep(due-now);
                now=SystemClock.elapsedRealtime();if(r.chunk(chunks.get(i),now)&&!HSCAN_CUT.on(now)){blocks++;arrive();}}   // not hscanArrived: hscanAt stays the real car's
            final String done=String.format(java.util.Locale.US,"TEST hscan play done: %d blocks in %.0f s%s",blocks,(SystemClock.elapsedRealtime()-t0)/1000f,i<chunks.size()?" (stopped)":"");
            final Thread me=this;mainLoop.post(new Runnable(){public void run(){if(fakeRun==me)fakeRun=null;testLog(done);}});}};
        fakeRun=t;t.start();
    }
    /** "play FILE" · "play stop" (시험 시나리오, owner 12-19 T1): the steps (TestShortcut.scenario) at their times on the main
     *  thread, each as if sent then (refused as it would be); "shot NAME" is a line the PC takes a picture on. */
    private static int playSeq;
    private static void play(final android.content.Context c,String[] w){
        final int seq=++playSeq;
        if(w.length<2){testLog("TEST play FILE | play stop");return;}
        if(w[1].equals("stop")){testLog("TEST play stopped");return;}
        String text;try{text=SettingsBackup.read(new java.io.File(w[1]));}catch(Exception e){testLog("TEST play "+w[1]+": "+e);return;}
        java.util.ArrayList<String> bad=new java.util.ArrayList<String>();final java.util.List<TestShortcut.Step> steps=TestShortcut.scenario(text,bad);
        for(String b:bad)testLog("TEST play skips \""+b+"\" (SECONDS COMMAND)");
        android.os.Handler h=new android.os.Handler(android.os.Looper.getMainLooper());final long t0=SystemClock.uptimeMillis();final int n=steps.size();
        testLog("TEST play "+n+" steps, "+(n==0?0:steps.get(n-1).ms/1000)+" s");
        for(int i=0;i<n;i++){final TestShortcut.Step st=steps.get(i);final int k=i+1;
            h.postAtTime(new Runnable(){public void run(){if(seq!=playSeq)return;
                testLog("TEST play "+k+"/"+n+" @"+(st.ms/1000f)+" s: "+st.cmd);
                if(st.cmd.startsWith("shot"))testLog("TEST shot "+(st.cmd.length()>5?st.cmd.substring(5).trim():"step"+k));else test(c,st.cmd,0);}},t0+st.ms);}
        h.postAtTime(new Runnable(){public void run(){if(seq==playSeq)testLog("TEST play done "+n+" steps");}},t0+(n==0?0:steps.get(n-1).ms)+1000);
    }
    /** "audit" (잘림 · 겹침, owner 12-19 T5): one frame drawn again into a canvas that notes every text's ink box and clip
     *  (still layers off for it, so their texts are drawn too), checked by TestShortcut.audit. Lines AUDIT …, file i30pd_audit.txt. */
    private void audit(){
        int W=getWidth(),H=getHeight();if(W<=0||H<=0){testLog("AUDIT not laid out");return;}
        android.graphics.Bitmap bm=android.graphics.Bitmap.createBitmap(W,H,android.graphics.Bitmap.Config.ARGB_8888);
        final AuditCanvas a=new AuditCanvas(bm,W/800f,H/480f,null);boolean still=PitRenderer.stillOn;PitRenderer.stillOn=false;
        PitRenderer.layer=new PitRenderer.Layer(){public Canvas on(android.graphics.Bitmap b){return new AuditCanvas(b,a.sx,a.sy,a.got);}};renderer.forgetHead();   // the header's cached layer too
        try{fadeOld.draw(a);}finally{PitRenderer.stillOn=still;PitRenderer.layer=null;bm.recycle();}
        java.util.List<String> ps=TestShortcut.audit(a.got,800,480);
        StringBuilder s=new StringBuilder("AUDIT ").append(taps(null).head).append(" | view ").append(W).append('x').append(H).append(" | texts ").append(a.got.size()).append(", problems ").append(ps.size());
        for(String p:ps)s.append("\nAUDIT ").append(p);
        s.append("\nAUDIT end");for(String line:s.toString().split("\n"))testLog(line);
        for(TestShortcut.Text t:a.got)s.append("\ntext \"").append(t.s).append("\" ").append(t.box()).append(" clip [").append(Math.round(t.cl)).append(',').append(Math.round(t.ct)).append(' ').append(Math.round(t.cr)).append(',').append(Math.round(t.cb)).append(']');   // the file: every text too
        uiFile("i30pd_audit.txt","audit.txt",s.toString());
    }
    /** A canvas that draws as usual and notes each text (TestShortcut.Text, 800 x 480 units): ink box at its align, clip. */
    private static final class AuditCanvas extends Canvas{
        final java.util.ArrayList<TestShortcut.Text> got;final float sx,sy;
        private final android.graphics.Rect ink=new android.graphics.Rect(),clip=new android.graphics.Rect();private final android.graphics.RectF m=new android.graphics.RectF(),k=new android.graphics.RectF();
        AuditCanvas(android.graphics.Bitmap b,float sx,float sy,java.util.ArrayList<TestShortcut.Text> into){super(b);this.sx=sx;this.sy=sy;got=into!=null?into:new java.util.ArrayList<TestShortcut.Text>();}
        @SuppressWarnings("deprecation")
        private void note(String s,float x,float y,android.graphics.Paint p){
            if(s.trim().isEmpty())return;p.getTextBounds(s,0,s.length(),ink);float w=p.measureText(s);
            float ox=p.getTextAlign()==android.graphics.Paint.Align.CENTER?x-w/2:p.getTextAlign()==android.graphics.Paint.Align.RIGHT?x-w:x;
            m.set(ox+ink.left,y+ink.top,ox+ink.right,y+ink.bottom);android.graphics.Matrix mx=getMatrix();mx.mapRect(m);
            getClipBounds(clip);k.set(clip);mx.mapRect(k);
            got.add(new TestShortcut.Text(s,m.left/sx,m.top/sy,m.right/sx,m.bottom/sy,k.left/sx,k.top/sy,k.right/sx,k.bottom/sy));
        }
        @Override public void drawText(String s,float x,float y,android.graphics.Paint p){note(s,x,y,p);super.drawText(s,x,y,p);}
        @Override public void drawText(String s,int a,int b,float x,float y,android.graphics.Paint p){
            int n=got.size();TestShortcut.Text last=a>0&&piece==s&&n>0?got.get(n-1):null;note(s.substring(a,b),x,y,p);
            if(last!=null){TestShortcut.Text t=got.remove(n);got.set(n-1,last.with(t));}   // NumText's pieces of one number (a narrow 1, a sign in its cell): one text
            piece=s;super.drawText(s,a,b,x,y,p);}
        private String piece;
        @Override public void drawText(char[] s,int i,int n,float x,float y,android.graphics.Paint p){note(new String(s,i,n),x,y,p);super.drawText(s,i,n,x,y,p);}
        @Override public void drawText(CharSequence s,int a,int b,float x,float y,android.graphics.Paint p){note(s.subSequence(a,b).toString(),x,y,p);super.drawText(s,a,b,x,y,p);}
    }
    /** The settings pane the rows are in: a sound sheet, a mode screen's list, 진단's 개발자 항목, else the page. */
    private int settingsPane(){return SettingsLayout.spick>=0?SettingsLayout.SPICK:pickSlot>=0?SettingsLayout.PICK:settingsCat==SettingsLayout.DIAG&&renderer.devOpen?SettingsLayout.DEV:settingsCat==SettingsLayout.DIAG&&renderer.linkOpen?SettingsLayout.LINK:settingsCat;}
    /** "rows" · "tap NAME [VALUE]": the open settings pane's rows as drawn (PitRenderer.rows, next frame), and a finger's tap on
     *  one through onTouchEvent (the same path: saved, sent to the phone, drawn) at the point the row's state asks for. */
    private void testRows(final String[] w,final int tries){
        final int pane=settingsPane();
        if(!picker||!editing){testLog("TEST "+w[0]+": open a settings page first (settings N)");return;}
        if(pickSlot<0&&SettingsLayout.spick<0&&(pane==SettingsLayout.SCREENS||pane==SettingsLayout.FLOAT||pane==SettingsLayout.FONT)){
            testLog("TEST "+w[0]+": "+SettingsLayout.CATS[pane]+" has its own layout, no rows here"+(pane==SettingsLayout.SCREENS?" (screen N)":""));return;}
        if(renderer.rows==null){renderer.rows=new java.util.ArrayList<PitRenderer.Row>();invalidate();}
        postDelayed(new Runnable(){public void run(){
            java.util.List<PitRenderer.Row> rs=renderer.rows;
            if(rs==null||rs.isEmpty()){if(tries<20){testRows(w,tries+1);return;}renderer.rows=null;testLog("TEST "+w[0]+": no frame drawn");return;}
            renderer.rows=null;
            {java.util.ArrayList<PitRenderer.Row> u=new java.util.ArrayList<PitRenderer.Row>();   // two frames drawn before this read (a page's entrance): each row once, the later one
                for(PitRenderer.Row x:rs){int k=-1;for(int j=0;j<u.size();j++)if(u.get(j).p==x.p)k=j;if(k<0)u.add(x);else u.set(k,x);}rs=u;}
            if(w[0].equals("rows")){testLog("TEST rows "+pane+" "+paneName(pane)+": "+rs.size());
                for(PitRenderer.Row r:rs)testLog("TEST row "+r.p+" "+rowKey(pane,r)+" \""+UiText.t(r.name)+"\" = "+shown(r)+(r.dim?" (grey)":""));return;}
            if(w.length<2){testLog("TEST tap NAME|KEY|PLACE [VALUE | - | + | default]");return;}
            PitRenderer.Row r=null;
            for(PitRenderer.Row x:rs)if(w[1].equalsIgnoreCase(rowKey(pane,x))||TestShortcut.same(w[1],x.name)||TestShortcut.same(w[1],UiText.t(x.name))||w[1].equals(String.valueOf(x.p))){r=x;break;}
            if(r==null&&soundPane()&&(w[1].equalsIgnoreCase("SOUND_KIND")||w[1].equalsIgnoreCase("SOUND_ENGINE"))){   // 종류 · 엔진: with a name that chip / tile, without: where the playing one is
                int type=w[1].equalsIgnoreCase("SOUND_KIND")?SoundPane.CHIP:SoundPane.TILE;String v=w.length>2?joined(w,2):null;
                for(PitRenderer.Row x:rs)if(r==null&&x.cell.type==type&&x.cell.in==SoundPane.ENGINE&&(v==null?x.sel:TestShortcut.same(v,x.name)||TestShortcut.same(v,UiText.t(x.name))))r=x;
                if(r!=null){tapSound(new String[]{"tap",w[1]},r,rowKey(pane,r));return;}}
            if(r==null){testLog("TEST tap "+w[1]+": no such row in "+paneName(pane)+" (rows)");return;}
            if(r.cell!=null){tapSound(w,r,rowKey(pane,r));return;}
            String v=w.length>2?joined(w,2):null;float x=r.l+30;
            if(v!=null&&r.seg!=null){int k=-1;for(int j=0;j<r.seg.length;j++)if(TestShortcut.same(v,r.seg[j])||TestShortcut.same(v,UiText.t(r.seg[j])))k=j;
                if(k<0){testLog("TEST tap "+w[1]+" "+v+": choices "+shown(r));return;}
                if(k==r.segSel){testLog("TEST tap "+rowKey(pane,r)+": already "+r.seg[k]);return;}
                x=(pane==SettingsLayout.THEME?SettingsLayout.segL(r.seg.length,k):SettingsLayout.segL(r.l+r.w,r.seg.length,k,SettingsLayout.segW(pane,r.i)))+SettingsLayout.segW(pane,r.i)/2;}
            else if(SettingsLayout.ends(pane,r.i)!=0){int z=v==null?3:v.equals("-")||v.equals("−")||v.equals("‹")?1:v.equals("+")||v.equals("›")?2:r.step&&(TestShortcut.same(v,"default")||TestShortcut.same(v,"기본값"))?0:-1;   // the cell's ends, its [기본값]; without one of them the name between
                if(z<0){testLog("TEST tap "+w[1]+" "+v+": - | +"+(r.step?" | default":""));return;}
                x=SettingsLayout.partX(r.l,r.l+r.w,z);}
            else if(v!=null&&r.step){x=v.equals("-")||v.equals("−")?SettingsLayout.stepMinusL()+SettingsLayout.STEP_W/2:v.equals("+")?SettingsLayout.stepPlusL()+SettingsLayout.STEP_W/2
                :TestShortcut.same(v,"default")||TestShortcut.same(v,"기본값")?SettingsLayout.defL()+SettingsLayout.DEF_W/2:-1;
                if(x<0){testLog("TEST tap "+w[1]+" "+v+": - | + | default");return;}}
            else if(v!=null&&r.sw>=0){Boolean on=TestShortcut.onOff(v);if(on==null){testLog("TEST tap "+w[1]+" "+v+": on | off");return;}
                if(on==(r.sw==1)){testLog("TEST tap "+rowKey(pane,r)+": already "+shown(r));return;}}
            else if(v!=null&&r.value!=null&&TestShortcut.same(v,r.value)){testLog("TEST tap "+rowKey(pane,r)+": already "+r.value);return;}
            float y=r.t+r.h/2;
            final String before=shown(r),key=rowKey(pane,r),name=UiText.t(r.name);final int place=r.p;
            long t=SystemClock.uptimeMillis();float sx=getWidth()/800f,sy=getHeight()/480f;
            MotionEvent e=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,x*sx,y*sy,0);onTouchEvent(e);e.recycle();
            e=MotionEvent.obtain(t,t+80,MotionEvent.ACTION_UP,x*sx,y*sy,0);onTouchEvent(e);e.recycle();
            renderer.rows=new java.util.ArrayList<PitRenderer.Row>();invalidate();
            postDelayed(new Runnable(){int n;public void run(){java.util.List<PitRenderer.Row> after=renderer.rows;
                if((after==null||after.isEmpty())&&++n<20){postDelayed(this,50);return;}renderer.rows=null;
                int now=settingsPane();String a="?";if(after!=null&&now==pane)for(PitRenderer.Row q:after)if(q.p==place)a=shown(q);
                testLog("TEST tap "+key+" \""+name+"\": "+before+" -> "+(now==pane?a:"opened "+paneName(now))+(picker&&editing?"":", settings closed"));}},50);
        }},50);
    }
    /** "tap" on 엔진 사운드 (SoundPane): its tab opens first, as a finger would; the choice, − · + · default (the bar at its mark, or steps)
     *  through onTouchEvent. A 미리듣기 or a sound going on is heard: not in a silent test. */
    private void tapSound(String[] w,PitRenderer.Row r,String key){
        SoundPane.Cell c=r.cell;String v=w.length>2?joined(w,2):null,before=shown(r);float y=(c.t+c.b)/2,x=c.type==SoundPane.SLIDE?c.barX(c.def):(c.l+c.r)/2;int n=1;
        if(c.seg!=null){int k=(r.segSel+1)%c.seg.length;
            if(v!=null){k=-1;for(int j=0;j<c.seg.length;j++)if(TestShortcut.same(v,c.seg[j])||TestShortcut.same(v,UiText.t(c.seg[j])))k=j;
                if(k<0){testLog("TEST tap "+w[1]+" "+v+": choices "+before);return;}
                if(k==r.segSel){testLog("TEST tap "+key+": already "+c.seg[k]);return;}}
            x=c.segL(k)+c.sw/2;y=c.st+c.sh/2;}
        else if(r.step){boolean def=v!=null&&(TestShortcut.same(v,"default")||TestShortcut.same(v,"기본값")),minus="-".equals(v)||"−".equals(v),plus="+".equals(v);
            if(!def&&!minus&&!plus){testLog("TEST tap "+w[1]+(v==null?"":" "+v)+": - | + | default");return;}
            if(def&&c.type==SoundPane.STEP){int d=(c.def-renderer.soundAt(c))/c.step;n=Math.abs(d);plus=d>0;minus=d<0;}
            if(minus)x=c.minusL()+SoundPane.PM_W/2;else if(plus)x=c.plusL()+SoundPane.PM_W/2;else y=c.t+39;}
        else if(r.sw>=0&&v!=null){Boolean on=TestShortcut.onOff(v);if(on==null){testLog("TEST tap "+w[1]+" "+v+": on | off");return;}
            if(on==(r.sw==1)){testLog("TEST tap "+key+": already "+before);return;}}
        c.show();float sx=getWidth()/800f,sy=getHeight()/480f;
        for(int i=0;i<n;i++){long t=SystemClock.uptimeMillis();
            MotionEvent e=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,x*sx,y*sy,0);onTouchEvent(e);e.recycle();
            e=MotionEvent.obtain(t,t+80,MotionEvent.ACTION_UP,x*sx,y*sy,0);onTouchEvent(e);e.recycle();}
        final String what="TEST tap "+key+" \""+UiText.t(r.name)+"\": "+before+" -> ";final int row=c.row,type=c.type,in=c.in,kind=c.kind,k=c.k;
        renderer.rows=new java.util.ArrayList<PitRenderer.Row>();invalidate();
        postDelayed(new Runnable(){int tries;public void run(){java.util.List<PitRenderer.Row> after=renderer.rows;
            if((after==null||after.isEmpty())&&++tries<20){postDelayed(this,50);return;}renderer.rows=null;
            String a="?";if(after!=null)for(PitRenderer.Row q:after)if(q.cell!=null&&q.cell.row==row&&q.cell.type==type&&q.cell.in==in&&q.cell.kind==kind&&q.cell.k==k)a=shown(q);
            testLog(what+a);}},50);
    }
    private static String joined(String[] w,int from){StringBuilder b=new StringBuilder();for(int i=from;i<w.length;i++)b.append(i>from?" ":"").append(w[i]);return b.toString();}
    private static String paneName(int pane){return pane==SettingsLayout.SPICK?"sound sheet":pane==SettingsLayout.PICK?"mode screen list":pane==SettingsLayout.DEV?"개발자 항목":pane==SettingsLayout.LINK?"연결 상태":pane>=0&&pane<SettingsLayout.CATS.length?SettingsLayout.CATS[pane]:"?";}
    /** A row's key: its SettingsLayout constant (MODE_FX, SOUND_ON ...), else its place. */
    private static String rowKey(int pane,PitRenderer.Row r){
        String[] ns=pane==SettingsLayout.MODE?new String[]{"MODE_"}:pane==SettingsLayout.RPM?new String[]{"RPM_"}:pane==SettingsLayout.FX?new String[]{"FX_"}
            :pane==SettingsLayout.NAVI?new String[]{"NAVI_"}:pane==SettingsLayout.DIAG?new String[]{"DIAG_"}:pane==SettingsLayout.DEV?new String[]{"DEV_"}:pane==SettingsLayout.LINK?new String[]{"LINK_"}:pane==SettingsLayout.LANG?new String[]{"UNIT_","INFO"}:pane==SettingsLayout.PAINT?new String[]{"PAINT_SKY","PAINT_WIDE_PLATE","PAINT_NARROW_PLATE","PAINT_TRANS","PAINT_ICON"}:new String[0];
        if(r.cell!=null)return r.cell.key();
        if(SettingsLayout.synth(pane,r.i)!=null)return SettingsLayout.synth(pane,r.i).key;   // a synthesizer's row: its settings key
        String k=ns.length==0?null:TestShortcut.key(SettingsLayout.class,r.i,ns);return k!=null?k:"#"+r.p;
    }
    private static String shown(PitRenderer.Row r){
        if(r.seg!=null){StringBuilder b=new StringBuilder(r.seg[r.segSel]).append(" [");for(int j=0;j<r.seg.length;j++)b.append(j>0?"|":"").append(r.seg[j]);return b.append(']').toString();}
        String v=r.value==null?"":r.value.replace("  ›"," ›").trim();
        return (r.sw>=0?(r.sw==1?"켬":"끔")+(v.isEmpty()?"":" "+v):v.isEmpty()?r.info?"(info)":r.sel?"(chosen)":"(button)":v)+(r.sel&&r.sw<0&&!v.isEmpty()?" (chosen)":"");
    }
    // ---- 화면 설명 · 이름으로 누르기 (owner 12-18, docs/TEST_SHORTCUTS.md "ui" · "press" · "touch"; Taps). Made only when asked: the
    // settings rows' text comes from one frame drawn with renderer.rows on (PitRenderer.Row), the places from the layout functions
    // onTouchEvent hit-tests with, a press is a touch through onTouchEvent. ----
    /** The settings categories as ids (cat.KEY), SettingsLayout.CATS order then PICK · DEV · SPICK; a row is rowKey (the 설정 줄 key). */
    static final String[] PANE_KEYS={"screens","options","float","theme","paint","lang","font","rpm","sound","fx","navi","diag","done","pick","dev","sheet"};
    private Taps lastTaps;private long lastTapsAt;
    private static String uiValues(){CarEngine.CarState st=CarEngine.state;String v=Taps.values(st==null?null:st.samples);return v.length()==0?"":" | values "+v;}
    /** Every element on show now (main thread). The settings rows' names and values only with rows (a frame drawn with renderer.rows on). */
    Taps taps(java.util.List<PitRenderer.Row> rows){
        Taps t=page(rows);if(getWidth()>0)TapsNodes.windows(t,this,getWidth()/800f,getHeight()/480f);   // a dialog over it (the tile list, 기록실): dlg.N
        return t;
    }
    private Taps page(java.util.List<PitRenderer.Row> rows){
        Taps t=new Taps();int A=Taps.TAP;
        boolean set=picker&&editing,list=picker&&!editing;
        t.head="screen "+screen+" "+UiText.t(ClusterPicker.NAMES[screen])+" look "+PitRenderer.look(screen)+(list?", list open":"")+(set?", settings "+PANE_KEYS[settingsCat]+(floatEdit>=0?" (sheet)":""):"")
            +(activity!=null&&!activity.hasWindowFocus()?", a window over it (dlg.N)":"")+(resumed?"":", behind")+(blocked?", blocked (driving)":"")+", float "+(FloatPanel.shape!=FloatPanel.OFF?"on":"off");
        CarEngine.CarState cs=CarEngine.state;t.values=Taps.values(cs==null?null:cs.samples);
        if(!set&&!list&&!blocked&&renderer.ovEdit&&renderer.overviewShown()){t.head+=", overview edit";ovTaps(t);return t;}   // 조망 편집 (QA 12-19): only the editor takes touches (ovTouch), the header and cells are under it
        // the header (HeaderTabs): the tabs shown, the chip at the strip's end, the clock, ☷ ⚙ ⌂
        for(int i=0;i<header.count();i++)if(header.shown(i)){int s=header.screenAt(i);float l=Math.max(header.x(i),header.visL()),r=Math.min(header.x(i)+header.width(i),header.visR());
            if(r>l)t.add("tab."+s,UiText.t(ClusterPicker.NAMES[s]),i==header.current()?"current":"",l,HeaderTabs.TOP,r,HeaderTabs.TOP+HeaderTabs.H,A|Taps.HOLD);}
        if(!list&&HeaderTabs.CHIP_L<HeaderTabs.END)t.add("head.chip",UiText.t(renderer.wxHit(HeaderTabs.CHIP_L+1,HeaderTabs.TOP+1)?"날씨":"길안내"),"",HeaderTabs.CHIP_L,HeaderTabs.TOP,HeaderTabs.END,HeaderTabs.TOP+HeaderTabs.H,A);
        t.add("head.clock",UiText.t("시계"),renderer.clock12?"12h":"24h",HeaderClock.left(),HeaderTabs.TOP,HeaderClock.right(),HeaderTabs.TOP+HeaderTabs.H,Taps.HOLD);
        if(HeaderTabs.rearOn)t.add("head.rear",UiText.t("후방 보기"),rear!=null?"open":"",HeaderTabs.REAR_L,HeaderTabs.TOP,HeaderTabs.REAR_L+HeaderTabs.GEAR_W,HeaderTabs.TOP+HeaderTabs.H,A);
        t.add("head.list",UiText.t("화면 목록"),list?"open":"",HeaderTabs.LIST_L,HeaderTabs.TOP,HeaderTabs.LIST_L+HeaderTabs.GEAR_W,HeaderTabs.TOP+HeaderTabs.H,A);
        t.add("head.gear",UiText.t("설정"),set?"open":"",HeaderTabs.GEAR_L,HeaderTabs.TOP,HeaderTabs.GEAR_L+HeaderTabs.GEAR_W,HeaderTabs.TOP+HeaderTabs.H,A);
        t.add("head.home",UiText.t("돌아가기"),"",HeaderTabs.HOME_L,HeaderTabs.TOP,HeaderTabs.HOME_L+HeaderTabs.GEAR_W,HeaderTabs.TOP+HeaderTabs.H,A);
        if(list){boolean gr=ClusterPicker.groups;int[] g=ClusterPicker.grid(order,hidden,gr);   // the list of every screen: a tile opens it
            for(int v=0;v<2;v++)t.add(v==0?"list.groups":"list.mine",UiText.t(HeaderTabs.VIEWS[v]),(v==0)==gr?"selected":"",HeaderTabs.viewL(v),0,HeaderTabs.viewL(v)+HeaderTabs.VIEW_W,HeaderTabs.LINE,A);
            for(int i=0;i<g.length;i++)if(g[i]>=0)t.add("list."+g[i],UiText.t(ClusterPicker.NAMES[g[i]]),g[i]==screen?"current":"",ClusterPicker.left(i,gr),ClusterPicker.top(i),ClusterPicker.left(i,gr)+ClusterPicker.width(gr),ClusterPicker.top(i)+ClusterPicker.TILE_H,A);
            return t;}
        if(!set){if(!blocked)cells(t);t.add("body",UiText.t(ClusterPicker.NAMES[screen]),"left = next screen, right = previous",0,52,800,480,A|Taps.HOLD|Taps.SWIPE);return t;}
        for(int i=0;i<SettingsLayout.CATS.length;i++)if(SettingsLayout.shown(i)){float c=SettingsLayout.catTop(i);
            t.add("cat."+PANE_KEYS[i],UiText.t(SettingsLayout.CATS[i]),i==settingsCat?"selected":"",SettingsLayout.CAT_L,c,SettingsLayout.CAT_L+SettingsLayout.CAT_W,c+SettingsLayout.CAT_H,A);}
        if(floatEdit>=0){sheet(t);return t;}   // a sheet over the pane: only it takes touches
        if(settingsCat==SettingsLayout.SCREENS&&pickSlot<0){int[] r=ClusterPicker.rows(order,hidden,fav);   // the 화면 list: a row's ▲ ▼ and 사용 / 미사용
            for(int p=0;p<r.length;p++){if(r[p]<0)continue;float y=SettingsLayout.TOP+p*SettingsLayout.SCREEN_ROW_H-settingsScroll,y2=y+SettingsLayout.SCREEN_ROW_H;String k="screens."+r[p],n=UiText.t(ClusterPicker.NAMES[r[p]]),u=(hidden&(1L<<r[p]))!=0?"unused":"used";if(y2<SettingsLayout.TOP||y>SettingsLayout.BOTTOM)u+=" (scrolled away: press scrolls)";
                t.add(k+".use",n,u,SettingsLayout.useL(),y,SettingsLayout.upBtnL()-2,y2,A);t.add(k+".up",n+" ▲","",SettingsLayout.upBtnL(),y,SettingsLayout.upBtnL()+SettingsLayout.SBTN_W,y2,A);t.add(k+".down",n+" ▼","",SettingsLayout.downBtnL(),y,SettingsLayout.downBtnL()+SettingsLayout.SBTN_W,y2,A);}
            return t;}
        if(settingsCat==SettingsLayout.FLOAT&&pickSlot<0){   // 플로팅: SettingsLayout.floatBox, what floatHit takes
            boolean off=FloatPanel.shape==FloatPanel.OFF;int shape=off?FloatPanel.lastShape:FloatPanel.shape;
            for(int f:SettingsLayout.F_TARGETS){if(f==SettingsLayout.F_POWER&&!SettingsLayout.POWER_ON)continue;float[] b=SettingsLayout.floatBox(f);String[] nk=floatName(f);String k="float."+nk[0],name=UiText.t(nk[1]);
                t.add(k,name,"",b[0],b[1],b[2],b[3],A);if(SettingsLayout.floatEnds(f)!=0)endTaps(t,k,name,b[0],b[1],b[2],b[3],SettingsLayout.floatEnds(f));
                if(f==SettingsLayout.F_COUNT||f==SettingsLayout.F_DN){int sel=FloatPanel.dn;if(f==SettingsLayout.F_COUNT){sel=-1;for(int i=0;i<FloatPanel.COUNTS.length;i++)if(FloatPanel.COUNTS[i]==FloatPanel.count)sel=i;}
                    segTaps(t,k,f==SettingsLayout.F_COUNT?SettingsLayout.F_COUNTS:SettingsLayout.F_DN_NAMES,sel,b[2],b[1],b[3],SettingsLayout.F_SEG_W);}}
            float w=FloatPanel.outW(shape,FloatPanel.count,FloatPanel.size),h=FloatPanel.outH(shape,FloatPanel.count,FloatPanel.size),z=SettingsLayout.floatPreviewScale(w,h),px=SettingsLayout.floatPreviewX(w,h),py=SettingsLayout.floatPreviewY(w,h);
            {float[] b=SettingsLayout.floatBox(SettingsLayout.F_REAL);t.add("float.real",UiText.t("실제 크기로 보기"),"",b[0],b[1],b[2],b[3],A);}
            float[][] cr=FloatPanel.cellRects(shape,FloatPanel.count,FloatPanel.size);int u=FloatPanel.used(shape,FloatPanel.count);   // the preview's cells: a tap opens its values
            for(int i=0;i<cr.length&&i<u;i++)t.add("float.cell"+i,FloatPanel.cells[i]<0?UiText.t("자동"):UiText.t(FloatPanel.name(FloatPanel.cells[i])),"",px+cr[i][0]*z,py+cr[i][1]*z,px+cr[i][2]*z,py+cr[i][3]*z,A);
            return t;}
        if(settingsCat==SettingsLayout.FONT&&pickSlot<0){String[] fk={"","up","down","refresh","apply","reboot"};
            for(int f=SettingsLayout.FONT_UP;f<SettingsLayout.FONT_PICK+SettingsLayout.FONT_ROWS;f++){float[] b=SettingsLayout.fontBox(f);if(b==null)continue;
                t.add("font."+(f>=SettingsLayout.FONT_PICK?"row"+(f-SettingsLayout.FONT_PICK):fk[f]),f>=SettingsLayout.FONT_PICK?"":UiText.t(new String[]{"","▲","▼","새로고침","적용","재부팅"}[f]),"",b[0],b[1],b[2],b[3],A);}
            return t;}
        if(soundPane()){soundTaps(t,rows);return t;}
        int pane=settingsPane();
        float h=SettingsLayout.itemH(pane);
        if(pane==SettingsLayout.THEME){float b=SettingsLayout.TOP+SettingsLayout.THEME_BAR_H-SettingsLayout.GAP;t.add("theme.follow",UiText.t("주행 모드 따라가기"),Theme.modeThemeOn?"on":"off",SettingsLayout.PANE_L,SettingsLayout.TOP,SettingsLayout.segL(3,0)-4,b,A);
            String[] m={"ECO","NORMAL","SPORT"};for(int k=0;k<3;k++)t.add("theme.follow."+m[k].toLowerCase(java.util.Locale.US),m[k],Theme.modeThemeOn&&themeTab==k?"selected":"",SettingsLayout.segL(3,k),SettingsLayout.TOP,SettingsLayout.segL(3,k)+SettingsLayout.SEG_W,b,A);}
        for(int p=0;p<SettingsLayout.count(pane);p++){int i=SettingsLayout.row(pane,p);float l=SettingsLayout.left(pane,p),tp=SettingsLayout.top(pane,p),w=SettingsLayout.itemW(pane,p);
            PitRenderer.Row rw=null;if(rows!=null)for(PitRenderer.Row x:rows)if(x.p==p){rw=x;break;}
            PitRenderer.Row kr=new PitRenderer.Row();kr.i=i;kr.p=p;String k=rowKey(pane,kr),name=rw!=null&&rw.name!=null?UiText.t(rw.name):"",st=rw==null?"":rw.sw==1?"on":rw.sw==0?"off":rw.sel?"selected":rw.value!=null?"= "+UiText.t(rw.value):"";
            if(rw!=null&&rw.dim)st=(st+" dimmed").trim();
            t.add(k,name,st,l,tp,l+w,tp+h,A);
            if(SettingsLayout.ends(pane,i)!=0)endTaps(t,k,name,l,tp,l+w,tp+h,SettingsLayout.ends(pane,i));
            else if(SettingsLayout.stepRow(pane,i)){float by=tp+(h-SettingsLayout.STEP_H)/2;
                t.add(k+".minus",name+" −","",SettingsLayout.stepMinusL(),by,SettingsLayout.stepMinusL()+SettingsLayout.STEP_W,by+SettingsLayout.STEP_H,A);
                t.add(k+".plus",name+" +","",SettingsLayout.stepPlusL(),by,SettingsLayout.stepPlusL()+SettingsLayout.STEP_W,by+SettingsLayout.STEP_H,A);
                float dy=tp+(h-SettingsLayout.DEF_H)/2;t.add(k+".default",name+" "+UiText.t("기본값"),"",SettingsLayout.defL(),dy,SettingsLayout.defL()+SettingsLayout.DEF_W,dy+SettingsLayout.DEF_H,A);}
            if(rw!=null&&rw.seg!=null)segTaps(t,k,rw.seg,rw.segSel,l+w,tp,tp+h,SettingsLayout.segW(pane,i));}
        return t;
    }
    /** A cell's end buttons (.minus .plus, the ‹ › too) and a number's [기본값], as onTouchEvent takes them (SettingsLayout.part). */
    private static void endTaps(Taps t,String k,String name,float l,float tp,float r,float b,int ends){
        boolean step=ends==SettingsLayout.STEPPED;float w=SettingsLayout.STEP_W+10;
        t.add(k+".minus",name+(step?" −":" ‹"),"",l,tp,l+w,b,Taps.TAP);t.add(k+".plus",name+(step?" +":" ›"),"",r-w,tp,r,b,Taps.TAP);
        if(step&&r-l>350){float x=SettingsLayout.partX(l,r,0);t.add(k+".default",name+" "+UiText.t("기본값"),"",x-SettingsLayout.DEF_W/2,tp,x+SettingsLayout.DEF_W/2,b,Taps.TAP);}
    }
    private static void segTaps(Taps t,String k,String[] seg,int sel,float r,float tp,float b,float w){
        for(int g=0;g<seg.length;g++){float x=SettingsLayout.segL(r,seg.length,g,w);t.add(k+".seg"+g,UiText.t(seg[g]),g==sel?"selected":"",x,tp,x+w,b,Taps.TAP);}
    }
    /** 엔진 사운드: the shown cells (SoundPane) with their parts, as onTouchEvent takes them. */
    private void soundTaps(Taps t,java.util.List<PitRenderer.Row> rows){
        final int A=Taps.TAP;SoundPane.Cell[] cs=soundCells();
        for(int i=0;i<cs.length;i++){SoundPane.Cell c=cs[i];if(!c.shown()||c.type==SoundPane.NOTE)continue;String k=c.key(),name=UiText.t(c.name),st="";
            if(rows!=null)for(PitRenderer.Row r:rows)if(r.cell==c){st=r.sw==1?"on":r.sw==0?"off":r.sel?"selected":r.value!=null?"= "+UiText.t(r.value):"";if(r.dim)st=(st+" dimmed").trim();}
            t.add(k,name,st,c.l,c.t,c.r,c.b,A);
            if(c.type==SoundPane.SLIDE||c.type==SoundPane.STEP){float y=c.pmT(),y2=y+SoundPane.PM_H;
                t.add(k+".minus",name+" −","",c.minusL(),y,c.minusL()+SoundPane.PM_W,y2,A);t.add(k+".plus",name+" +","",c.plusL(),y,c.plusL()+SoundPane.PM_W,y2,A);
                if(c.type==SoundPane.SLIDE){float d=c.barX(c.def);t.add(k+".bar",name,"",c.barL(),c.t+24,c.barR(),c.b,A|Taps.SWIPE);t.add(k+".default",name+" "+UiText.t("기본값"),"",d-2,c.t+24,d+2,c.b,A);}}
            if(c.seg!=null)for(int g=0;g<c.seg.length;g++)t.add(k+".seg"+g,UiText.t(c.seg[g]),g==renderer.soundAt(c)?"selected":"",c.segL(g),c.st,c.segL(g)+c.sw,c.st+c.sh,A);}
    }
    /** 전체 조망 편집 on: its bar (항목 · 기본값 · 완료), then the 항목 list or each card with its chips (✕ · size · MAX 지움), from
     *  the places ovTouch hit-tests (OverviewLayout.barRect · listRect · chipRect, the cards' boxes). A press is a touch there. */
    private void ovTaps(Taps t){
        final int A=Taps.TAP;OverviewLayout o=overviewLayout;String[] id={"items","default","done"},bn={"항목","기본값","완료"};
        for(int k=1;k<=3;k++){float[] r=OverviewLayout.barRect(k);t.add("overview."+id[k-1],UiText.t(bn[k-1]),k==1&&renderer.ovList?"open":"",r[0],r[1],r[2],r[3],A);}
        if(renderer.ovList){for(int k=0;k<o.all();k++){int s=o.item(k);float[] r=OverviewLayout.listRect(k);
                t.add("overview.item."+k,UiText.t(PitRenderer.overviewName(o,s)),!o.on(s)?"off":o.placed(s)?"on "+OverviewLayout.SIZE_NAMES[o.size(s)]:"on, no place",r[0],r[1],r[2],r[3],A);}
            return;}
        for(int k=0;k<o.count();k++){int s=o.signalAt(k);float l=o.left(s),tp=o.top(s),w=o.width(s),h=o.height(s);String n=UiText.t(PitRenderer.overviewName(o,s));
            t.add("overview."+s,n,"tap: style, swipe: move",l,tp,l+w,tp+h,A|Taps.SWIPE);
            float[] r=OverviewLayout.chipRect(l,tp,w,h,OverviewLayout.CHIP_HIDE);t.add("overview."+s+".hide",n+" ✕","",r[0],r[1],r[2],r[3],A);
            r=OverviewLayout.chipRect(l,tp,w,h,OverviewLayout.CHIP_SIZE);t.add("overview."+s+".size",n+" "+OverviewLayout.SIZE_NAMES[o.size(s)],"",r[0],r[1],r[2],r[3],A);
            if(OverviewLayout.hasMax(s)){r=OverviewLayout.chipRect(l,tp,w,h,OverviewLayout.CHIP_MAX);t.add("overview."+s+".max",n+" "+UiText.t("MAX 지움"),"",r[0],r[1],r[2],r[3],A);}}
    }
    /** The 플로팅 sheet open (floatEdit): its tiles from the boxes it is drawn and hit-tested with (SettingsLayout.tile5 · tile4 ·
     *  sheetTab · sheetValue · sheetGraph · lyricSizeBox), and the margin that closes it. */
    private void sheet(Taps t){
        int A=Taps.TAP;VehicleProfile prof=DATA.profile();float[] b;
        if(floatEdit==SettingsLayout.REAL_SHEET){String[][] k={{"minus","배율 −"},{"plus","배율 +"},{"day","낮"},{"night","밤"},{"close","닫기"}};   // the whole screen
            for(int i=0;i<k.length;i++){b=floatReal.box(i);t.add("real."+k[i][0],i<2?UiText.t("배율")+(i==0?" −":" +"):UiText.t(k[i][1]),i==(floatReal.night?FloatPlace.NIGHT:FloatPlace.DAY)?"selected":"",b[0],b[1],b[2],b[3],A);}
            t.add("real.window",floatReal.x+","+floatReal.y+" "+floatReal.w+"x"+floatReal.h+" "+FloatPanel.scaleText(),"",floatReal.x,floatReal.y,floatReal.x+floatReal.w,floatReal.y+floatReal.h,Taps.SWIPE);return;}
        if(floatEdit==SettingsLayout.FORM_SHEET){int cur=FloatPanel.shape==FloatPanel.OFF?FloatPanel.lastShape:FloatPanel.shape;
            for(int i=0;i<FloatPanel.FORMS.length;i++){b=SettingsLayout.tile5(SettingsLayout.FORM_SLOTS[i]);t.add("sheet.shape."+i,UiText.t(FloatPanel.SHAPE_NAMES[FloatPanel.FORMS[i]]),FloatPanel.FORMS[i]==cur?"selected":"",b[0],b[1],b[2],b[3],A);}
            t.add("sheet.close",UiText.t("닫기"),"",0,SettingsLayout.SH_T,SettingsLayout.F_SH_L-1,SettingsLayout.SH_B,A);return;}
        if(floatEdit==SettingsLayout.SKIN_SHEET||floatEdit==SettingsLayout.SKIN_SHEET_DAY){int cur=floatEdit==SettingsLayout.SKIN_SHEET_DAY?FloatPanel.skinDay:FloatPanel.skinNight;
            for(int i=0;i<FloatPanel.skinCount();i++){b=SettingsLayout.tile4(i);t.add("sheet.look."+i,UiText.t(FloatPanel.SKIN_NAMES[i]),i==cur?"selected":"",b[0],b[1],b[2],b[3],A);}
            t.add("sheet.close",UiText.t("닫기"),"",0,SettingsLayout.SH_T,SettingsLayout.SH_L-1,SettingsLayout.SH_B,A);return;}
        if(floatEdit==SettingsLayout.BAR_SHEET){
            for(int i=0;i<FloatPanel.CHOICES.length;i++){b=SettingsLayout.tile5(BAR_SLOTS[i]);boolean ok=FloatPanel.available(FloatPanel.CHOICES[i],prof);
                t.add("sheet.bar."+i,UiText.t(FloatPanel.CHOICE_NAMES[i]),(FloatPanel.CHOICES[i]==FloatPanel.lyricBar?"selected":"")+(ok?"":" dimmed"),b[0],b[1],b[2],b[3],A);}
            for(int i=0;i<FloatSettings.SIZES.length;i++){b=SettingsLayout.lyricSizeBox(i);t.add("sheet.lyric."+i,UiText.t(FloatSettings.SIZES[i]),i==FloatPanel.lyricSize?"selected":"",b[0],b[1],b[2],b[3],A);}
            t.add("sheet.close",UiText.t("닫기"),"",0,SettingsLayout.SH_T,SettingsLayout.F_SH_L-1,SettingsLayout.SH_B,A);return;}
        int[] gs=FloatPanel.groups(prof);int tab=Math.max(0,Math.min(floatEditTab,gs.length-1));int[] ch=gs.length==0?new int[0]:FloatPanel.group(gs[tab],prof);
        b=SettingsLayout.sheetTab(0);t.add("sheet.auto",UiText.t("자동"),floatEditSig<0?"selected":"",b[0],b[1],b[2],b[3],A);
        for(int g=0;g<gs.length;g++){b=SettingsLayout.sheetTab(g+1);t.add("sheet.group."+g,UiText.t(Tiles.GROUPS[gs[g]]),g==tab?"open":"",b[0],b[1],b[2],b[3],A);}
        for(int i=0;i<Math.min(ch.length,SettingsLayout.S_MAX_VALUES);i++){b=SettingsLayout.sheetValue(i);t.add("sheet.value."+i,UiText.t(FloatPanel.name(ch[i])),ch[i]==floatEditSig?"selected":"",b[0],b[1],b[2],b[3],A);}
        for(int g=0;g<FloatPanel.GRAPH_NAMES.length;g++){b=SettingsLayout.sheetGraph(g);t.add("sheet.graph."+g,UiText.t(FloatPanel.GRAPH_NAMES[g]),g==floatEditGraph?"selected":"",b[0],b[1],b[2],b[3],A);}
        b=SettingsLayout.S_CLOSE_BOX;t.add("sheet.close",UiText.t("닫기"),"",b[0],b[1],b[2],b[3],A);
    }
    // ---- places onTouchEvent takes on the pages (with 화면 설명's cells): F1's media keys and its shift-target − / +, 레이스's,
    // 게이지 grid, 그래프 1분 · 5분, 기록's runs ----
    static final float[] F1_MEDIA_SMALL={18,436,70,480},F1_MEDIA_BIG={518,72,758,312},F1_PREV={494,436,580,480},
        RACE_MEDIA={500,104,788,184},RACE_PREV={508,410,594,440},
        GAUGE_GRID={650,52,788,GaugeRenderer.GRID_B+2},GRAPH_1M={628,52,702,GaugeRenderer.GRID_B+2},GRAPH_5M={708,52,782,GaugeRenderer.GRID_B+2},RECORDS_RUNS=RecordsRenderer.TAP;
    private static boolean on(float[] b,float x,float y){return x>=b[0]&&x<=b[2]&&y>=b[1]&&y<=b[3];}
    private static void add(Taps t,String id,String label,String state,float[] b,int acts){t.add(id,label,state,b[0],b[1],b[2],b[3],acts);}
    /** A music row's keys as drawn (MediaState.keys over the row's three: F1 PitRenderer.F1_KEY_*, the race panel
     *  RaceRenderer.KEY_*), key i between its x edges and the row's top and bottom (row: F1_PREV or RACE_PREV). */
    private static float[] mediaRect(float[] row,int n,int i){boolean f1=row==F1_PREV;
        float[] e=MediaState.keyX(f1?PitRenderer.F1_KEY_L:RaceRenderer.KEY_L,f1?PitRenderer.F1_KEY_R:RaceRenderer.KEY_R,n,i);return new float[]{e[0],row[1],e[1],row[3]};}
    private static int mediaKeys(){return MediaState.keys(mediaState.snapshot(SystemClock.elapsedRealtime()));}
    /** The key under the tap and the press: -1 / 0 / 1 (requestMedia), 2 none. */
    private int mediaKeyAt(float[] row,float x,float y){int n=mediaKeys();
        for(int i=0;i<n;i++){float[] b=mediaRect(row,n,i);if(on(b,x,y)&&on(b,downX,downY))return MediaState.keyCmd(n,i);}return 2;}
    private static void mediaTaps(Taps t,String name,float[] row){String[] id={"prev","play","next"},say={"previous","play / pause","next"};int n=mediaKeys();
        for(int i=0;i<n;i++){int c=MediaState.keyCmd(n,i)+1;add(t,name+"."+id[c],say[c]+" (sound: no test)","",mediaRect(row,n,i),Taps.TAP);}}
    /** The page's own places (화면 설명): the screens' (PitRenderer.taps), onTouchEvent's above, and the holds that open an editor. */
    private void cells(Taps t){
        final int A=Taps.TAP,H=Taps.HOLD;final VehicleProfile prof=DATA.profile();
        if(!cluster&&!gauges&&!graphs&&!symmetric){String[] n=new String[Telemetry.LABELS.length];for(int i=0;i<n.length;i++)n[i]=UiText.t(Telemetry.name(i));
            t.probe("overview",new Taps.Hit(){public int at(float x,float y){return overviewCovered(y)?-1:overviewLayout.hit(x,y);}},n,"tap: style, hold: edit",A|H);}
        if(symmetric&&page==PitRenderer.PAGE_RECORDS)add(t,"records.runs",UiText.t("기록실"),"",RECORDS_RUNS,A);
        t.probe("lap",new Taps.Hit(){public int at(float x,float y){return onLap(x,y)?0:-1;}},new String[]{"lap timer"},"tap: start / lap, hold: stop",A|H);
        if(symmetric)renderer.taps(t);
        if(gauges){add(t,"gauge.grid","grid","",GAUGE_GRID,A);t.probe("gauge",new Taps.Hit(){public int at(float x,float y){return GAUGE_GRID[0]<=x&&y<=GAUGE_GRID[3]?-1:gaugeEditor.hit(x,y);}},null,"hold: edit",H);}
        if(graphs){add(t,"graph.1m","1 min","",GRAPH_1M,A);add(t,"graph.5m","5 min","",GRAPH_5M,A);t.probe("graph",new Taps.Hit(){public int at(float x,float y){return graphLayout.hit(x,y);}},null,"hold: edit",H);}
        if(cluster&&!gauges){if(renderer.mediaToggleShown())add(t,"f1.media","music",media?"on":"off",F1_MEDIA_SMALL,A);
            if(media){add(t,"f1.media.big","music off","",F1_MEDIA_BIG,A);mediaTaps(t,"f1",F1_PREV);}
            add(t,"f1.shift.minus","shift rpm −100","",PitRenderer.f1Step(media,false),A);add(t,"f1.shift.plus","shift rpm +100","",PitRenderer.f1Step(media,true),A);}
        if(symmetric&&page==PitRenderer.PAGE_RACE){add(t,"race.media","music",media?"on":"off",RACE_MEDIA,A);
            if(media)mediaTaps(t,"race",RACE_PREV);}
        final int l=tileLayout();
        if(l>=0){String[] n=new String[Tiles.picked[l].length];for(int i=0;i<n.length;i++)n[i]=UiText.t(Tiles.label(Tiles.signal(l,i,prof)));
            t.probe("tile",new Taps.Hit(){public int at(float x,float y){return Tiles.hit(l,x,y);}},n,"hold: pick the value",H);}
        if(renderer.powerShown())t.probe("power.clear",new Taps.Hit(){public int at(float x,float y){return PowerCluster.onBody(y)?0:-1;}},new String[]{"clear the curve"},"hold 1 s",H);
        if(renderer.ecoShown())t.probe("eco.fare.hold",new Taps.Hit(){public int at(float x,float y){return EcoCluster.onFare(x,y)?0:-1;}},new String[]{"fare reset"},"hold 1 s",H);
    }
    private static String[] floatName(int f){
        switch(f){case SettingsLayout.F_ON:return new String[]{"on","플로팅 창"};case SettingsLayout.F_HIDE:return new String[]{"hide","내 앱 버튼 숨기기"};
            case SettingsLayout.F_MUSIC:return FloatPanel.shape==FloatPanel.LYRICS?new String[]{"music","가사 막대"}:new String[]{"music","음악 띠"};
            case SettingsLayout.F_POWER:return new String[]{"power","파워 밴드 띠"};case SettingsLayout.F_CAM:return new String[]{"cam","단속 표시 칸"};case SettingsLayout.F_COUNT:return new String[]{"count","칸 수"};
            case SettingsLayout.F_SIZE:return new String[]{"size","크기"};case SettingsLayout.F_SCALE:return new String[]{"scale","배율"};case SettingsLayout.F_ALPHA:return new String[]{"alpha","투명도"};case SettingsLayout.F_DN:return new String[]{"daynight","낮 · 밤"};
            case SettingsLayout.F_FORM:return new String[]{"shape","모양"};case SettingsLayout.F_AUTO:return new String[]{"follow","계기판 따라"};case SettingsLayout.F_SKIN_DAY:return new String[]{"look.day","낮 색감"};case SettingsLayout.F_SKIN:return new String[]{"look.night","밤 색감"};}
        return new String[]{String.valueOf(f),""};
    }
    /** "ui" (id null) or "press id how": one frame with the settings rows recorded, then the dump or the touch. A settings row
     *  scrolled away is scrolled into the pane first (as "settings N px"), once. */
    void ui(final String id,final String how,final int tries){
        renderer.rows=new java.util.ArrayList<PitRenderer.Row>();invalidate();
        final Runnable done=new Runnable(){boolean ran;public void run(){if(ran)return;ran=true;removeCallbacks(this);uiWait=null;
            java.util.List<PitRenderer.Row> rows=renderer.rows;renderer.rows=null;Taps t=taps(rows);lastTaps=t;lastTapsAt=SystemClock.uptimeMillis();
            if(id==null&&how!=null){if(nodes!=null)sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);return;}   // a service asked: it reads again, with the rows' text
            if(id==null){String s=t.text();for(String line:s.split("\n"))testLog(line);uiFile(s);return;}
            Taps.El e=t.find(id);
            if(e==null){testLog("TEST press "+id+": no such element (ui lists them)");return;}
            Runnable own="hold".equals(how)?e.holdAct:"tap".equals(how)?e.act:null;   // a dialog's row or button: its own click
            if(own==null&&e.act!=null){testLog("TEST press "+e.id+": tap"+(e.holdAct!=null?" | hold":""));return;}
            if(own!=null){own.run();final String w="TEST press "+e.id+" \""+e.label+"\" "+how;postDelayed(new Runnable(){public void run(){testLog(w+": now "+taps(null).head);}},300);return;}
            if(picker&&editing&&tries==0&&SettingsLayout.scrolls(settingsCat)&&(e.cy()<SettingsLayout.TOP||e.cy()>SettingsLayout.BOTTOM)){
                settingsScroll=Math.max(0,Math.min(SettingsLayout.maxPaneScroll(settingsCat),settingsScroll+e.cy()-(SettingsLayout.TOP+SettingsLayout.BOTTOM)/2));ui(id,how,1);return;}
            touch(e,how,"TEST press "+e.id+" \""+e.label+"\"");}};
        uiWait=done;postDelayed(done,600);   // not drawn (behind, 내 차): the layout as it stands
    }
    private Runnable uiWait;
    /** The dump also as a file: adb pull /sdcard/i30pd_ui.txt, or (no storage permission) the app's own external folder. */
    private void uiFile(String s){uiFile("i30pd_ui.txt","ui.txt",s);}
    private void uiFile(String sdName,String ownName,String s){
        java.io.File x=getContext().getExternalFilesDir(null);
        for(java.io.File f:new java.io.File[]{new java.io.File("/sdcard/"+sdName),x==null?null:new java.io.File(x,ownName)})if(f!=null)
            try{java.io.FileOutputStream o=new java.io.FileOutputStream(f);try{o.write(s.getBytes("UTF-8"));}finally{o.close();}testLog("UI file "+f);return;}catch(java.io.IOException e){/* the next place */}
        testLog("UI file: no place to write (logcat has it)");
    }
    /** A finger on element e (800 x 480): Taps.gesture through dispatchTouchEvent, as a real touch takes the same path. */
    void touch(Taps.El e,String how,final String what){
        final float[][] g=Taps.gesture(e,how,1200,240);
        if(g==null){testLog(what+": tap | hold | left | right | up | down");return;}
        final float kx=getWidth()/800f,ky=getHeight()/480f;final long down=SystemClock.uptimeMillis();
        for(int k=0;k<g.length;k++){final int i=k;postDelayed(new Runnable(){public void run(){
            int act=i==0?MotionEvent.ACTION_DOWN:i==g.length-1?MotionEvent.ACTION_UP:MotionEvent.ACTION_MOVE;
            MotionEvent m=MotionEvent.obtain(down,SystemClock.uptimeMillis(),act,g[i][0]*kx,g[i][1]*ky,0);dispatchTouchEvent(m);m.recycle();
            if(i==g.length-1)postDelayed(new Runnable(){public void run(){testLog(what+" "+(g.length==2&&g[1][2]>100?"hold":g.length>2?"swipe":"tap")+": now "+taps(null).head);
                if(nodes!=null)sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);}},300);}},(long)g[k][2]);}
    }
    /** 표준 접근성 (Android 4.1+): the same elements as virtual nodes, so uiautomator dump lists them and a click presses them. */
    private TapsNodes nodes;
    @Override public android.view.accessibility.AccessibilityNodeProvider getAccessibilityNodeProvider(){
        if(nodes==null)nodes=new TapsNodes(this,new TapsNodes.Host(){
            public Taps taps(){long now=SystemClock.uptimeMillis();   // stale: as it stands, and a frame with the settings rows' text on its way
                if(lastTaps==null||now-lastTapsAt>1000){lastTaps=VehicleDash.this.taps(null);lastTapsAt=now;if(uiWait==null)ui(null,"a11y",0);}return lastTaps;}
            public void press(Taps.El e,String how){touch(e,how,"A11Y press "+e.id);}
            public float sx(){return getWidth()/800f;}
            public float sy(){return getHeight()/480f;}});
        return nodes;
    }
    public static void openScreen(Activity a,int s){VehicleDash d=current.get();if(d==null||d.activity!=a||!ClusterPicker.has(s))return;d.screen=s;d.picker=false;d.showCluster();d.invalidate();}
    /** A tap on 정비 asked for a dialog (MaintenanceCluster.pendingEdit / pendingAction). */
    private void maintPending(){
        MaintItems.Id id=MaintenanceCluster.pendingEdit;int act=MaintenanceCluster.pendingAction;MaintenanceCluster.pendingEdit=null;MaintenanceCluster.pendingAction=0;
        MaintItems.Store st=maintStore;if(st==null||id==null&&act==0)return;
        long now=SystemClock.elapsedRealtime();if(MaintDialogs.refuse(activity,DATA.sample(7,now)))return;
        Telemetry.Sample o=DATA.sample(Telemetry.ODOMETER,now);float odo=o.valid&&o.value>0?o.value:Float.NaN;
        Runnable after=new Runnable(){public void run(){MaintenanceCluster.stale=true;invalidate();}};
        if(id!=null&&act==MaintenanceCluster.ACT_DONE)MaintDialogs.done(activity,st,id,odo,after);
        else if(id!=null){boolean sev=MaintJudge.judge(MaintJudge.mode(st),MaintLog.sinceOil(),odo).severe&&MaintItems.hasSevere(id);MaintDialogs.item(activity,st,id,odo,sev,after);}
        else if(act==MaintenanceCluster.ACT_MODE){MaintJudge.Verdict vd=MaintJudge.judge(MaintJudge.Mode.AUTO,MaintLog.sinceOil(),odo);
            MaintDialogs.mode(activity,st,UiText.t("자동 판단")+": "+UiText.t(vd.insufficient?"근거 부족":vd.severe?"가혹":"일반"),after);}
        else if(act==MaintenanceCluster.ACT_FIRST_REG){final MaintItems.Store s2=st;final Runnable done=after;
            MaintDialogs.dateDialog(activity,UiText.t("최초 등록일"),MaintItems.firstRegDate(st),new MaintDialogs.DateSink(){public void set(int d){MaintItems.setFirstRegDate(s2,d);done.run();}});}
        else if(act==MaintenanceCluster.ACT_DTC)DtcDialog.show(activity);
        else if(act==MaintenanceCluster.ACT_ECU)EcuIdDialog.show(activity,st,after);
    }
    private void selectTab(int id){
        int s=header.screenAt(id);   // a tap on a tab shows that screen; a long press on the strip opens the list
        if(s<0)return;
        if(s==screen&&renderer.tabAgain()){lookSave();invalidate();return;}   // the open tab again: a screen with decks steps to the next (ClusterKit.tabAgain; from upstream 75510b80)
        screen=s;showCluster();invalidate();
    }
    private boolean overviewCovered(float y){return y>=347&&mediaState.notice(SystemClock.elapsedRealtime());}
    public boolean onTouchEvent(MotionEvent event) {
        float x=event.getX()*800/getWidth(), y=event.getY()*480/getHeight();
        if(realOpen()){realTouch(event,x,y);return true;}
        if(event.getAction()==MotionEvent.ACTION_DOWN)inPane=x>=SettingsLayout.PANE_L-6&&y>=SettingsLayout.TOP;
        if(inPane){fingerAt=SystemClock.elapsedRealtime();finger=event.getAction()!=MotionEvent.ACTION_UP&&event.getAction()!=MotionEvent.ACTION_CANCEL;}   // not the tap that opens the list
        if(neonPage!=null&&neonPage.view().getParent()!=null)neonPage.keepBar();   // a touch here came through 네온 드라이브's header gap
        if(carPage!=null&&carPage.view().getParent()!=null)carPage.keepMenu();   // ... or 내 차's header strip
        if(renderer.ovEdit&&ovTouch(event,x,y))return true;
        if(event.getAction()==MotionEvent.ACTION_DOWN) {
            removeCallbacks(editHold);removeCallbacks(tileHold);removeCallbacks(clusterHold);removeCallbacks(clockHold);removeCallbacks(lapHold);removeCallbacks(ecoHold);removeCallbacks(powerHold);EcoCluster.holding=false;touching=true;downX=x;downY=y;lastMoveY=y;header.down(x,y);
            if(!blocked&&!picker&&header.onStrip(x,y))postDelayed(clusterHold,600);
            if(!blocked&&HeaderClock.hit(x,y))postDelayed(clockHold,600);
            slide=slideAt(x,y);sliding=false;
            gripRow=-1;dragRow=-1;removeCallbacks(dragTick);
            if(picker&&editing&&pickSlot<0&&floatEdit<0&&settingsCat==SettingsLayout.SCREENS&&SettingsLayout.onGrip(x)){gripRow=SettingsLayout.screenRow(y,settingsScroll);
                if(gripRow>=0&&ClusterPicker.rows(order,hidden,fav)[gripRow]==ClusterPicker.OFF)gripRow=-1;}   // the 미사용 line stays put
            removeCallbacks(lapHold);removeCallbacks(ecoHold);removeCallbacks(powerHold);EcoCluster.holding=false;lapHeld=false;if(!blocked&&!picker&&onLap(x,y))postDelayed(lapHold,700);
            if(!blocked&&!picker&&renderer.powerShown()&&PowerCluster.onBody(y))postDelayed(powerHold,1000);
            overviewDown=!cluster&&!gauges&&!graphs&&!symmetric&&!blocked&&!overviewCovered(y)?overviewLayout.hit(x,y):-1;
            removeCallbacks(ovHold);if(!picker&&overviewDown>=0)postDelayed(ovHold,600);   // 출력 · 토크 too (owner 12-14): its MAX chip is in the edit
            if(!blocked&&!picker&&((gauges&&gaugeEditor.hit(x,y)>=0)||(graphs&&graphLayout.hit(x,y)>=0)))postDelayed(editHold,600);   // not under the screen list
            if(!blocked&&!picker&&tileLayout()>=0&&Tiles.hit(tileLayout(),x,y)>=0)postDelayed(tileHold,600);
            if(!blocked&&!picker&&renderer.ecoShown()&&EcoCluster.onFare(x,y)){EcoCluster.holding=true;postDelayed(ecoHold,1000);}
            removeCallbacks(musicHold);musicHeld=false;musicDir=!blocked&&!picker&&symmetric?renderer.musicHoldDir(x,y):0;if(musicDir!=0)postDelayed(musicHold,450);
            renderer.amp.gaining=false;knobTouch(event,x,y);
            return true;
        }
        if(knobTouch(event,x,y))return true;
        if(slideTouch(event.getAction(),x,y))return true;
        if(event.getAction()==MotionEvent.ACTION_MOVE&&gripRow>=0){   // a row held by its grip: drag it once the finger has moved
            if(dragRow<0&&Math.abs(y-downY)>=16){dragRow=gripRow;touching=false;postDelayed(dragTick,30);}
            if(dragRow>=0){dragY=y;invalidate();}
            return true;
        }
        if(event.getAction()==MotionEvent.ACTION_MOVE&&picker&&editing&&pickSlot<0&&SettingsLayout.spick<0&&SettingsLayout.scrolls(settingsCat)&&downX>=SettingsLayout.PANE_L-6&&downY>=SettingsLayout.TOP&&downY<=SettingsLayout.BOTTOM){
            settingsScroll=Math.max(0,Math.min(SettingsLayout.maxPaneScroll(settingsCat),settingsScroll-(y-lastMoveY)));lastMoveY=y;
            if(Math.abs(y-downY)>=10)touching=false;   // a drag that scrolls is not a tap
            invalidate();return true;
        }
        if(event.getAction()==MotionEvent.ACTION_MOVE&&!blocked&&!picker&&renderer.ampShown()){   // N앰프's playlist follows the finger
            if(touching&&Math.abs(y-downY)<12)return true;
            if(renderer.amp.scroll(downX,downY,y,y-lastMoveY)){touching=false;lastMoveY=y;invalidate();return true;}
            if(renderer.amp.gain(downX,downY,x,y)){touching=false;invalidate();return true;}   // its bars' height: up / down on them
        }
        if(event.getAction()==MotionEvent.ACTION_MOVE&&header.move(x,y,event.getEventTime())){touching=false;removeCallbacks(editHold);removeCallbacks(tileHold);removeCallbacks(clusterHold);removeCallbacks(clockHold);removeCallbacks(lapHold);removeCallbacks(ecoHold);removeCallbacks(powerHold);EcoCluster.holding=false;invalidate();return true;}
        if(event.getAction()==MotionEvent.ACTION_MOVE){if(Math.abs(x-downX)>=16||Math.abs(y-downY)>=16){touching=false;removeCallbacks(editHold);removeCallbacks(tileHold);removeCallbacks(clusterHold);removeCallbacks(clockHold);removeCallbacks(lapHold);removeCallbacks(ecoHold);removeCallbacks(powerHold);EcoCluster.holding=false;}return true;}
        if(event.getAction()==MotionEvent.ACTION_UP||event.getAction()==MotionEvent.ACTION_CANCEL){removeCallbacks(musicHold);musicDir=0;}
        if(event.getAction()==MotionEvent.ACTION_CANCEL) { touching=false;gripRow=-1;dragRow=-1;removeCallbacks(dragTick);removeCallbacks(editHold);removeCallbacks(tileHold);removeCallbacks(clusterHold);removeCallbacks(clockHold);removeCallbacks(lapHold);removeCallbacks(ecoHold);removeCallbacks(powerHold);EcoCluster.holding=false;header.up();return true; }
        if(event.getAction()!=MotionEvent.ACTION_UP)return true;
        removeCallbacks(editHold);removeCallbacks(tileHold);removeCallbacks(clusterHold);removeCallbacks(clockHold);removeCallbacks(lapHold);removeCallbacks(ecoHold);removeCallbacks(powerHold);EcoCluster.holding=false;
        if(header.up(event.getEventTime())){touching=false;return true;}   // a strip scroll is never a tap
        if(renderer.amp.gaining){renderer.amp.gaining=touching=false;return true;}   // however far aside it went: no swipe
        boolean tap=touching && Math.abs(x-downX)<16 && Math.abs(y-downY)<16;
        touching=false;
        if(musicHeld){musicHeld=false;invalidate();return true;}   // 가사 싱크 held: its steps are done
        if(tap&&!blocked&&!picker&&PitRenderer.maintBanner!=null&&PitRenderer.bannerMaint&&SystemClock.elapsedRealtime()<PitRenderer.maintBannerUntil&&y>=PitRenderer.BANNER_T&&y<=PitRenderer.BANNER_B&&downY>=PitRenderer.BANNER_T&&downY<=PitRenderer.BANNER_B){   // the 정비 reminder opens 정비
            PitRenderer.maintBannerUntil=0;PitRenderer.maintBanner=null;screen=ClusterPicker.MAINT;showCluster();invalidate();return true;}
        if(tap&&!blocked&&HeaderTabs.rear(x,y)&&HeaderTabs.rear(downX,downY)){rearTap();return true;}
        if(tap&&!blocked&&HeaderTabs.list(x,y)&&HeaderTabs.list(downX,downY)){   // the list of every screen, again to close it (from the settings: they close)
            boolean open=!(picker&&!editing);if(picker&&editing)closeSettingsNow();
            picker=open;editing=false;if(open)showCluster();invalidate();return true;
        }
        if(tap&&!blocked&&HeaderTabs.gear(x,y)&&HeaderTabs.gear(downX,downY)){   // gear: the settings, again to close them
            if(picker&&editing){closeSettingsNow();return true;}   // as 완료 does: an open chooser and the font previews go with it
            if(settingsCat==SettingsLayout.SOUND)soundOpen();picker=true;editing=true;showCluster();invalidate();return true;
        }
        if(picker&&editing){   // settings: a category on the left opens its choices (완료 closes); a choice applies at once
            if(dragRow>=0){   // a dragged 화면 row lands where the finger is
                int to=SettingsLayout.dropRow(y,settingsScroll);
                if(to!=dragRow){int[] r=ClusterPicker.moveRow(order,hidden,fav,dragRow,to);listTo(r);   // a screen (across the 미사용 line: off / on), or the favourites line
                    activity.getSharedPreferences("pit_vehicle_ui",0).edit().putString("cluster_order",orderCsv(order)).putInt("cluster_hidden",ClusterPicker.maskLo(hidden)).putInt("cluster_hidden_hi",ClusterPicker.maskHi(hidden)).putInt("cluster_fav",fav).apply();showCluster();}
                gripRow=-1;dragRow=-1;removeCallbacks(dragTick);invalidate();return true;}
            gripRow=-1;
            if(!tap)return true;
            if(HeaderTabs.home(x,y)&&HeaderTabs.home(downX,downY)){closeSettingsNow();return true;}   // 돌아가기 = 완료 here
            int k=SettingsLayout.cat(x,y);
            if(floatEdit<0&&k>=0&&k==SettingsLayout.cat(downX,downY)){pickSlot=-1;renderer.devOpen=false;renderer.linkOpen=false;SettingsLayout.spick=-1;if(k==SettingsLayout.DONE)closeSettingsNow();else{if(k!=SettingsLayout.SOUND)revStop();else if(settingsCat!=k)soundOpen();settingsCat=k;settingsScroll=0;if(k==SettingsLayout.NAVI)naviRefresh(true);}invalidate();return true;}
            if(settingsCat==SettingsLayout.SCREENS&&pickSlot<0){   // the 화면 list: ▲▼ reorder (across both lines too), a tap elsewhere moves the row across the 미사용 line
                int p=SettingsLayout.screenRow(y,settingsScroll);
                if(renderer.undoUntil>SystemClock.elapsedRealtime()&&SettingsLayout.onUndo(x,y)&&SettingsLayout.onUndo(downX,downY)){   // 되돌리기: the list as it was
                    order=undoOrder;hidden=undoHidden;fav=undoFav;renderer.undoUntil=0;
                    activity.getSharedPreferences("pit_vehicle_ui",0).edit().putString("cluster_order",orderCsv(order)).putInt("cluster_hidden",ClusterPicker.maskLo(hidden)).putInt("cluster_hidden_hi",ClusterPicker.maskHi(hidden)).putInt("cluster_fav",fav).apply();
                    showCluster();invalidate();return true;}
                if(p>=0&&p==SettingsLayout.screenRow(downY,settingsScroll)){
                    int[] rows=ClusterPicker.rows(order,hidden,fav);int sc=rows[p],z=SettingsLayout.screenZone(x),offAt=0;int[] r=null;
                    while(rows[offAt]!=ClusterPicker.OFF)offAt++;
                    if(sc==ClusterPicker.OFF){}   // the 미사용 line: nothing to press
                    else if(z==1)r=ClusterPicker.moveRow(order,hidden,fav,p,p-1);
                    else if(z==2)r=ClusterPicker.moveRow(order,hidden,fav,p,p+1);
                    else if(sc==ClusterPicker.LINE){}   // the favourites line has no 사용/미사용
                    else if(z==4&&SettingsLayout.screenZone(downX)==4){   // the 사용 chip (owner 12-14): 사용 -> under the 미사용 line, 미사용 -> the end of the screens in use; 3 s to undo
                        undoOrder=order.clone();undoHidden=hidden;undoFav=fav;r=ClusterPicker.moveRow(order,hidden,fav,p,offAt);
                        renderer.undoText=UiText.t(ClusterPicker.NAMES[sc])+" "+UiText.t((hidden&(1L<<sc))!=0?"사용":"미사용");renderer.undoUntil=SystemClock.elapsedRealtime()+SettingsLayout.UNDO_MS;
                        postDelayed(new Runnable(){public void run(){invalidate();}},SettingsLayout.UNDO_MS+50);}
                    if(r!=null){listTo(r);}
                    activity.getSharedPreferences("pit_vehicle_ui",0).edit().putString("cluster_order",orderCsv(order)).putInt("cluster_hidden",ClusterPicker.maskLo(hidden)).putInt("cluster_hidden_hi",ClusterPicker.maskHi(hidden)).putInt("cluster_fav",fav).apply();
                    showCluster();invalidate();
                }
                return true;
            }
            if(settingsCat==SettingsLayout.FLOAT&&pickSlot<0){floatTap(x,y);invalidate();return true;}
            if(settingsCat==SettingsLayout.FONT&&pickSlot<0){int t=SettingsLayout.fontHit(x,y);if(t>=0&&t==SettingsLayout.fontHit(downX,downY))fontAction(t);invalidate();return true;}
            if(settingsCat==SettingsLayout.THEME&&pickSlot<0&&SettingsLayout.themeBar(y)){   // 주행 모드 따라가기: a mode cell picks it (and turns it on), the rest of the row is the switch
                if(!SettingsLayout.themeBar(downY))return true;
                if(modeColor&&!Theme.modeThemeOn&&SettingsLayout.themeNote(x,y)&&SettingsLayout.themeNote(downX,downY)){modeColor=false;   // the '모드 색 켬' note (12-11: its SPORT orange looked like the theme had not taken)
                    activity.getSharedPreferences("pit_vehicle_ui",0).edit().putBoolean("mode_color",false).apply();invalidate();return true;}
                int sg=segTap(x,3);
                if(sg>=0){themeTab=sg;Theme.modeThemeOn=true;}else{Theme.modeThemeOn=!Theme.modeThemeOn;if(!Theme.modeThemeOn)themeTab=1;}
                activity.getSharedPreferences("pit_vehicle_ui",0).edit().putBoolean("mode_theme",Theme.modeThemeOn).apply();renderer.themeTab=themeTab;invalidate();return true;}
            if(soundPane()){SoundPane.Cell[] cs=soundCells();SoundPane.Cell c=SoundPane.hit(cs,x,y);
                if(c!=null&&c==SoundPane.hit(cs,downX,downY)&&c.part(x,y)==c.part(downX,downY)){SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();soundTap(c,c.part(x,y),e);e.apply();}
                invalidate();return true;}
            int pane=settingsPane();
            int i=SettingsLayout.item(pane,x,y);
            if(i<0||i!=SettingsLayout.item(pane,downX,downY))return true;
            float cl=SettingsLayout.left(pane,i),cr=cl+SettingsLayout.itemW(pane,i);
            i=SettingsLayout.row(pane,i);   // 화면 옵션 · 알림음 · 내비: the place → the row
            int cz=0;   // a cell with a button at each end: 1 the left, 2 the right, 0 [기본값], 3 the name between
            if(SettingsLayout.ends(pane,i)!=0){boolean def=SettingsLayout.ends(pane,i)==SettingsLayout.STEPPED;cz=SettingsLayout.part(cl,cr,def,x);if(cz!=SettingsLayout.part(cl,cr,def,downX))return true;}
            SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();
            if(pane==SettingsLayout.SPICK){int t=SettingsLayout.spick;   // the sound sheet: a sound is chosen and played, 완료 closes
                if(i>=SettingsLayout.spickCount(t))SettingsLayout.spick=-1;
                else pickSound(t,i,e);
            }
            else if(pickSlot>=0){   // chooser: a screen (or 원래 화면, the last tile) for that mode, then back to the mode rows
                modeTargets[pickSlot]=ClusterPicker.pick(i);modeBack=-1;
                e.putInt("mode_screen_"+ClusterPicker.MODE_NAMES[pickSlot].toLowerCase(java.util.Locale.US),modeTargets[pickSlot]);
                // H1 (owner 12-14): a choice means "use it" — 모드 화면 goes on (as 테마's 주행 모드 따라가기 does), a 미사용 screen becomes 사용
                int ms=modeTargets[pickSlot];pickSlot=-1;
                if(!modeScreen){modeScreen=true;e.putBoolean("mode_screen",true);}
                if(ms>=0&&(hidden&(1L<<ms))!=0){hidden&=~(1L<<ms);showCluster();}   // showCluster saves the list
            }
            else if(pane==SettingsLayout.LINK){if(i==SettingsLayout.LINK_BACK)renderer.linkOpen=false;}   // 진단 → 연결 상태: only ◀ 진단 is a button
            else if(pane==SettingsLayout.DEV){   // 진단 → 개발자 항목
                if(i==SettingsLayout.DEV_BACK)renderer.devOpen=false;
                else if(i==SettingsLayout.DEV_USB)usbAsk();
                else if(i==SettingsLayout.DEV_USB_BOOT){renderer.usbAtBoot=!renderer.usbAtBoot;e.putBoolean(com.veloster.dashboard.BootReceiver.USB_AT_BOOT,renderer.usbAtBoot);}
                else if(i==SettingsLayout.DEV_CLEAR)clearTestFiles();
                else if(SettingsLayout.carplayTest&&i==SettingsLayout.DEV_CARPLAY)com.veloster.dashboard.CarPlayDestWin.show(activity,new com.veloster.dashboard.CarPlayDestWin.Host(){
                    public String blocked(int dipo,com.veloster.dashboard.RearGate.Stock s){long t=SystemClock.elapsedRealtime();Telemetry.Sample v=DATA.sample(7,t);
                        return com.veloster.dashboard.RearPip.carplay(dipo,s,DATA.rearView(),v.valid?v.value:Float.NaN,DATA.lever(t));}});
                else powerAsk();   // DEV_POWER
            }
            else switch(settingsCat){
                case SettingsLayout.SCREENS:hidden=ClusterPicker.toggle(hidden,i);showCluster();break;
                case SettingsLayout.THEME:   // 주행 모드 따라가기: ECO / SPORT tabs pick that mode's theme, NORMAL the theme itself
                    if(Theme.modeThemeOn&&themeTab==0){Theme.ecoTheme=Theme.IDS[i];e.putString("mode_theme_eco",Theme.ecoTheme);break;}
                    if(Theme.modeThemeOn&&themeTab==2){Theme.sportTheme=Theme.IDS[i];e.putString("mode_theme_sport",Theme.sportTheme);break;}
                    Theme.select(Theme.IDS[i]);e.putString("theme",Theme.chosen().id);break;
                case SettingsLayout.PAINT:
                    if(i==CarPaint.IDS.length){Weather.nextSky();e.putString("sky_8bit",Weather.skyId());break;}   // the sky tile cycles 자동 -> 맑음 -> 흐림
                    if(i==SettingsLayout.PAINT_TRANS){specDialog();break;}   // 엔진 · 변속기
                    if(i==SettingsLayout.PAINT_ICON){String[] o=CarModel.iconOrder(CarModel.current().product);int sg=segTap(cr,x,o.length+1,SettingsLayout.ICON_SEG_W);   // 앱 아이콘: 내 앱 asks for it (BootReceiver), the phone gets it with the settings (cfgWatch)
                        if(sg>=0){CarModel.iconPick=sg==0?"":o[sg-1];e.putString(CarModel.ICON_KEY,CarModel.iconPick);}break;}
                    if(i>CarPaint.IDS.length){plateDialog(activity,i==SettingsLayout.PAINT_WIDE_PLATE,new Runnable(){public void run(){invalidate();}});break;}   // the two plate rows
                    CarPaint.select(SettingsLayout.PAINT_ORDER[i]);e.putString("car_paint",CarPaint.id());break;
                case SettingsLayout.MODE:   // 화면 옵션
                    if(i==SettingsLayout.MODE_COLOR)modeColor=!modeColor;
                    else if(i==SettingsLayout.MODE_SCREEN){modeScreen=!modeScreen;modeBack=-1;}
                    else if(i==SettingsLayout.MODE_LYR_COLOR){int sg=segTap(cr,x,2,SettingsLayout.SEG_W);AlbumColor.on=sg>=0?sg==0:!AlbumColor.on;e.putInt("lyric_color",AlbumColor.on?0:1);}   // 앨범 아트 · 테마
                    else if(i==SettingsLayout.MODE_WEATHER){Wx.headerOn=!Wx.headerOn;e.putBoolean("header_weather",Wx.headerOn);}
                    else if(i==SettingsLayout.MODE_ICE){Wx.iceOn=!Wx.iceOn;e.putBoolean("ice_warn",Wx.iceOn);if(!Wx.iceOn)Wx.bandUntil=0;}
                    else if(i==SettingsLayout.MODE_FX){PitRenderer.screenFx=!PitRenderer.screenFx;e.putBoolean("screen_fx",PitRenderer.screenFx);if(!PitRenderer.screenFx)renderer.cancelEntry();}   // 화면 전환 효과 (owner 12-18)
                    else if(i==SettingsLayout.MODE_TUNNEL){TunnelAlert.on=!TunnelAlert.on;e.putBoolean("tunnel_alert",TunnelAlert.on);}
                    else if(i==SettingsLayout.MODE_TAXI){TaxiCluster.launchStart=!TaxiCluster.launchStart;e.putBoolean("taxi_launch",TaxiCluster.launchStart);}
                    else if(i==SettingsLayout.MODE_OPEN){PitRenderer.openAtStart=!PitRenderer.openAtStart;e.putBoolean(com.veloster.dashboard.OpenAtStart.KEY,PitRenderer.openAtStart);}   // owner 12-25
                    else if(i==SettingsLayout.MODE_REAR){HeaderTabs.rearOn=!HeaderTabs.rearOn;e.putBoolean("rear_view",HeaderTabs.rearOn);}   // 후방 보기
                    else if(i==SettingsLayout.MODE_CRUISE)SettingsLayout.spick=SettingsLayout.SPK_CRUISE;   // the sheet
                    else if(i==SettingsLayout.MODE_LANE_OFF)SettingsLayout.spick=SettingsLayout.SPK_LANE;
                    else if(i==SettingsLayout.MODE_TAPE){CassetteCluster.tapeMotion=!CassetteCluster.tapeMotion;e.putBoolean("tape_motion",CassetteCluster.tapeMotion);}   // owner 12-23
                    else if(i==SettingsLayout.MODE_TRIPLE){int n=SettingsLayout.TRIPLE_COLORS.length,sg=(PitRenderer.look(ClusterPicker.TRIPLE)+(cz==1?n-1:1))%n;
                        PitRenderer.look(ClusterPicker.TRIPLE,sg);e.putInt(PitRenderer.lookKey(ClusterPicker.TRIPLE),sg);}   // ‹ ›; the name steps on
                    else if(i==SettingsLayout.MODE_LOGO){int sg=segTap(cr,x,3,SettingsLayout.segW(pane,i));if(sg<0)sg=!PitRenderer.headerLogo?1:PitRenderer.headerLogoN?0:2;   // 끔 · i30 PD · N (from 언어 · 단위, 12-14); the name steps
                        PitRenderer.headerLogo=sg>0;PitRenderer.headerLogoN=sg==2;e.putBoolean("header_logo",PitRenderer.headerLogo).putBoolean("header_logo_n",PitRenderer.headerLogoN);}
                    else if(i==SettingsLayout.MODE_CLOCK){int sg=segTap(cr,x,2,SettingsLayout.SEG_W);renderer.clock12=sg>=0?sg==1:!renderer.clock12;e.putBoolean("clock_12h",renderer.clock12);}   // as the clock's hold
                    else if(i==SettingsLayout.MODE_TBT){PitRenderer.tbtBand=!PitRenderer.tbtBand;e.putBoolean("tbt_band",PitRenderer.tbtBand);}   // from 내비 (12-14), same key
                    else pickSlot=SettingsLayout.modeSlot(i);
                    e.putBoolean("mode_color",modeColor).putBoolean("mode_screen",modeScreen);break;
                case SettingsLayout.NAVI:naviTap(i,x,e);break;
                case SettingsLayout.LANG:
                    if(i==SettingsLayout.UNIT_SPEED){CarEngine.speedCalOn=!CarEngine.speedCalOn;e.putBoolean("speed_cal",CarEngine.speedCalOn);break;}
                    if(i==SettingsLayout.UNIT_SPEED_RESET){if(speedCalSamples()>0)speedResetAsk();break;}   // asks first: measuring again needs a steady drive
                    if(i==SettingsLayout.UNIT_TORQUE){Telemetry.setTorqueUnit((Telemetry.torqueUnit+1)%Telemetry.TORQUE_UNITS.length);e.putInt("torque_unit",Telemetry.torqueUnit);break;}
                    if(i==SettingsLayout.UNIT_RPM){RpmText.set(RpmText.next());e.putInt("rpm_step",RpmText.step);break;}
                    if(i==SettingsLayout.UNIT_GRADE){
                        if(x>=SettingsLayout.infoBtnL()-6){if(downX>=SettingsLayout.infoBtnL()-6&&Grade.press()){e.putInt("grade_zero",Grade.saved());android.util.Log.i("VehicleDash","GRADE zero "+Fmt.f("%+.2f",Grade.zero)+" %");}break;}   // 평지에서 영점 / 영점 지우기
                        Telemetry.setGradeUnit(1-Telemetry.gradeUnit);e.putInt("grade_unit",Telemetry.gradeUnit);break;}
                    if(i==SettingsLayout.INFO){if(x>=SettingsLayout.infoBtnL()-6){if(downX>=SettingsLayout.infoBtnL()-6)newsDlg=aboutShow();break;}   // the button: 앱 정보 · 라이선스
                        if(x>=SettingsLayout.guideBtnL()-4){if(downX>=SettingsLayout.guideBtnL()-4&&downX<SettingsLayout.infoBtnL()-6){if(driving())say(UiText.t("주행 중 불가 · 정차 후"));else guideShow();}break;}   // 처음 쓰는 법
                        java.util.List<Changes.Entry> r=Changes.recent(news());if(!r.isEmpty())newsDlg=newsShow(r);break;}   // the rest: 업데이트 내역, the last five; in newsDlg, so driving off closes either (newsTick)
                    if(LanguageSettings.save(activity,SettingsLayout.LANGS[i])){fontDrop();}   // the font rows were worded in the old one

                    break;
                case SettingsLayout.RPM:{   // − / + step 100 rpm; [기본값] puts the default back
                    if(i==SettingsLayout.RPM_COLD){ColdRpm.on=!ColdRpm.on;e.putBoolean("shift_cold",ColdRpm.on);break;}
                    if(i==SettingsLayout.RPM_COLD_RPM){if(!ColdRpm.on)break;int zc=SettingsLayout.stepZone(x);if(zc<0||zc!=SettingsLayout.stepZone(downX))break;   // − / + 100 rpm; [기본값] puts 3500 back
                        ColdRpm.rpm=zc==0?ColdRpm.DEFAULT:ColdRpm.clamp(ColdRpm.rpm+(zc==1?-ColdRpm.STEP:ColdRpm.STEP));e.putInt("shift_cold_rpm",ColdRpm.rpm);break;}
                    if(i==SettingsLayout.RPM_POWER){RaceRenderer.powerLine=!RaceRenderer.powerLine;e.putBoolean("power_line",RaceRenderer.powerLine);break;}   // from 화면 옵션 (12-10), same keys
                    if(i==SettingsLayout.RPM_BARS){PowerBand.onBars=!PowerBand.onBars;e.putBoolean("power_bars",PowerBand.onBars);break;}
                    if(i==SettingsLayout.RPM_DYNO_MASS||i==SettingsLayout.RPM_DYNO_K){int zd=SettingsLayout.stepZone(x);if(zd<0||zd!=SettingsLayout.stepZone(downX))break;   // − / + 10 kg or 1 %; [기본값] back
                        if(i==SettingsLayout.RPM_DYNO_MASS){int kg=zd==0?0:VirtualDyno.step(zd==1?-10:10);VirtualDyno.mass(kg);if(kg==0)e.remove("dyno_mass");else e.putInt("dyno_mass",kg);}   // 기본값: no value kept, the car's own again
                        else{VirtualDyno.kPct=zd==0?VirtualDyno.K_DEFAULT:Math.max(VirtualDyno.K_MIN,Math.min(VirtualDyno.K_MAX,VirtualDyno.kPct+(zd==1?-1:1)));e.putInt("dyno_k",VirtualDyno.kPct);}
                        break;}
                    if(i==SettingsLayout.RPM_BEEP&&!beepOn)break;
                    int z=SettingsLayout.stepZone(x);if(z<0||z!=SettingsLayout.stepZone(downX))break;
                    VehicleProfile prof=DATA.profile();int d=z==1?-100:z==2?100:0;
                    if(i==SettingsLayout.RPM_SHIFT){shiftTarget=d==0?0:ShiftGuide.step(shiftTarget,prof,d);e.putInt("shift_target",shiftTarget);}
                    else if(i==SettingsLayout.RPM_BEEP){ShiftGuide.beepRpm=d==0?0:ShiftGuide.beepStep(ShiftGuide.beepRpm,ShiftGuide.target(shiftTarget,prof),prof,d);e.putInt(ShiftGuide.BEEP_KEY,ShiftGuide.beepRpm);}   // [기본값]: with the shift target again
                    else{redline=d==0?0:ShiftGuide.clamp(prof.redlineFrom()+d,prof.redlineMin,prof.redlineMax);VehicleProfile.setRedline(redline);e.putInt("redline",redline);}
                    break;}
                case SettingsLayout.SOUND:break;   // soundPane() above; without ENGINE_SOUND one line, nothing to tap
                case SettingsLayout.FX:   // 알림음: the shift beep and the downshift sounds (from RPM, 12-10, same keys), then the effects, a sample when one goes on
                    if(i==SettingsLayout.FX_BEEP){int was=!beepOn?0:SettingsLayout.floatBeep?2:1,sg=segTap(cr,x,3,SettingsLayout.SEG_W),now=sg>=0?sg:(was+1)%3;   // 끔 · 계기판 · 항상: a cell picks it, the rest of the row steps on
                        beepOn=now>0;SettingsLayout.floatBeep=now==2;e.putBoolean("shift_beep",beepOn);e.putBoolean("float_beep",SettingsLayout.floatBeep);
                        if(was==0&&beepOn)beep.play(mixPath(this),beepSound,beepVol/100f);break;}   // a sample beep when switched on
                    if(i==SettingsLayout.FX_BEEP_SOUND){if(beepOn)soundCell(SettingsLayout.SPK_BEEP,cz,e);break;}   // the sheet
                    if(i==SettingsLayout.FX_DOWN_SCOPE){soundCell(SettingsLayout.SPK_SCOPE,cz,e);break;}
                    if(i>=SettingsLayout.FX_DOWN1&&i<SettingsLayout.FX_DOWN1+3){soundCell(SettingsLayout.SPK_DOWN1+i-SettingsLayout.FX_DOWN1,cz,e);break;}   // the sheet, 끔 first
                    if(i==SettingsLayout.FX_BEEP_VOL){if(!beepOn&&downSounds[0]<0&&downSounds[1]<0&&downSounds[2]<0)break;int zv=cz;if(zv==3)break;   // − / + 10%; [기본값] puts 70% back
                        beepVol=zv==1?Math.max(0,beepVol-10):zv==2?Math.min(ShiftGuide.Beep.MAX_VOL,beepVol+10):SettingsLayout.BEEP_VOL_DEFAULT;e.putInt("shift_beep_vol",beepVol);beep.play(mixPath(this),beepSound,beepVol/100f);break;}
                    if(i==SettingsLayout.FX_VOL){int zv=cz;if(zv==3)break;   // − / + 10%; the label puts 70% back
                        SettingsLayout.fxVol=zv==1?Math.max(0,SettingsLayout.fxVol-10):zv==2?Math.min(200,SettingsLayout.fxVol+10):SettingsLayout.FX_VOL_DEFAULT;e.putInt("fx_vol",SettingsLayout.fxVol);
                        beep.playCoin(mixPath(this),500,SettingsLayout.fxVol/100f);break;}   // a sample clink
                    if(i==SettingsLayout.FX_COIN){EcoCluster.coinSound=!EcoCluster.coinSound;saveEco();   // eco coin sound: plays through the beep channel
                        if(EcoCluster.coinSound&&EcoCluster.coins)beep.playCoin(mixPath(this),500,SettingsLayout.fxVol/100f);break;}   // a sample clink
                    if(i==SettingsLayout.FX_CHIME){int zv=cz;if(zv==3)break;   if(zv==0&&SpeedChime.kmh<=0)break;   // no chip while off: + turns it on   // − / + 5 km/h; the label: off / 105
                        SpeedChime.kmh=SpeedChime.step(SpeedChime.kmh,zv);e.putInt("speed_chime_kmh",SpeedChime.kmh);
                        if(SpeedChime.kmh>0)beep.playChime(mixPath(this),SpeedChime.sound,SettingsLayout.fxVol/100f);break;}   // a sample ring
                    if(i==SettingsLayout.FX_CHIME_SOUND){if(SpeedChime.kmh>0)soundCell(SettingsLayout.SPK_CHIME,cz,e);break;}   // the sheet
                    if(i==SettingsLayout.FX_DPF){DpfChime.on=!DpfChime.on;e.putBoolean("dpf_chime",DpfChime.on);
                        if(DpfChime.on)beep.playChime(mixPath(this),DpfChime.START_SOUND,SettingsLayout.fxVol/100f);break;}   // a sample ring
                    if(i==SettingsLayout.FX_GEAR){SettingsLayout.spick=SettingsLayout.SPK_GEAR;break;}   // the sheet
                    if(i==SettingsLayout.FX_DRAG){DragCluster.soundEnabled=!DragCluster.soundEnabled;e.putBoolean("drag_sound",DragCluster.soundEnabled);
                        if(DragCluster.soundEnabled)beep.playDrag(mixPath(this),DragCluster.AMBER,SettingsLayout.fxVol/100f);break;}   // a sample amber tone
                    if(i==SettingsLayout.FX_TAPE){CassetteCluster.tapeSound=!CassetteCluster.tapeSound;e.putBoolean("tape_sound",CassetteCluster.tapeSound);break;}   // no sample: it sounds only where the voices are listened for
                    if(i!=SettingsLayout.FX_CLICK)break;
                    CassetteCluster.clickSound=!CassetteCluster.clickSound;e.putBoolean("cassette_click",CassetteCluster.clickSound);
                    if(CassetteCluster.clickSound)beep.playCassette(mixPath(this),ShiftBeep.LATCH,SettingsLayout.fxVol/100f);break;   // a sample click
                case SettingsLayout.DIAG:
                    if(i==SettingsLayout.DIAG_STATUS){if(x>=SettingsLayout.qrBtnL()-6&&downX>=SettingsLayout.qrBtnL()-6){if(driving())say(UiText.t("주행 중 불가 · 정차 후"));else qrShow();}break;}   // the status row: only its button
                    if(i==SettingsLayout.DIAG_DEV){renderer.devOpen=true;break;}
                    if(i==SettingsLayout.DIAG_OBD){obdAsk();break;}
                    if(i==SettingsLayout.DIAG_LINK){renderer.linkOpen=true;break;}   // 연결 상태: '—' 이유 now and its last drops   // 개발자 항목: the DEV rows in this pane
                    if(i==SettingsLayout.DIAG_BACKUP){usbBackupAsk();break;}
                    if(i==SettingsLayout.DIAG_PHONE){phoneAsk();break;}
                    if(i==SettingsLayout.DIAG_HUB){   // the hub app ('내 앱'); a plain launch, nothing is changed
                        android.content.Intent hub=activity.getPackageManager().getLaunchIntentForPackage("com.veloster.carplayhub");
                        if(hub==null)say(UiText.t("'내 앱' 미설치"));
                        else try{activity.startActivity(hub);}catch(RuntimeException ex){say(UiText.t("'내 앱' 열기 실패"));}
                        break;}
                    DtcDialog.show(activity);break;   // read-only trouble codes
            }
            e.apply();invalidate();return true;
        }
        if(picker){   // a tile picks that screen, any other tap closes the list
            if(!tap)return true;
            int v=HeaderTabs.view(x,y);
            if(v>=0){if(v==HeaderTabs.view(downX,downY)&&(v==0)!=ClusterPicker.groups){ClusterPicker.groups=v==0;   // the list stays open
                activity.getSharedPreferences("pit_vehicle_ui",0).edit().putBoolean(ClusterPicker.GROUPS_KEY,ClusterPicker.groups).apply();}
                invalidate();return true;}
            boolean gr=ClusterPicker.groups;int i=ClusterPicker.hit(x,y,gr),slot=i==ClusterPicker.hit(downX,downY,gr)?i:-1;
            int[] list=ClusterPicker.grid(order,hidden,gr);
            if(slot>=0&&slot<list.length&&list[slot]>=0){screen=list[slot];picker=false;showCluster();}
            else{picker=false;editing=false;}
            invalidate();return true;
        }
        // Horizontal swipe on the body switches screens (left = next shown screen, right = previous).
        if(!blocked&&downY>52&&Math.abs(x-downX)>=60&&Math.abs(x-downX)>Math.abs(y-downY)*1.5f){
            screen=ClusterPicker.swipe(order,screen,hidden,x<downX);showCluster();invalidate();return true;   // past 내 차 · 네온 드라이브 (M1)
        }
        // 돌아가기 puts the dashboard behind, as the home key does: finish() threw away the run times, the taxi fare and the
        // laps, and with the floating window up left the old screen's engine sound playing beside the new one's
        if(standalone&&tap&&HeaderTabs.home(x,y)&&HeaderTabs.home(downX,downY)){activity.moveTaskToBack(true);return true;}
        if(tap&&!blocked&&!picker&&renderer.wxHit(x,y)&&renderer.wxHit(downX,downY)){Wx.showBand(SystemClock.elapsedRealtime());invalidate();return true;}   // 날씨 칩: the band with the details
        if(tap&&!blocked&&!picker&&renderer.tbtHit(x,y)&&renderer.tbtHit(downX,downY)){renderer.tbtBig=!renderer.tbtBig;invalidate();return true;}   // the guidance band opens big, a tap closes it. Before the taps of the page: it is drawn over the page (2026-12-04: under them a tap on it cycled a card, changed the retro look or opened the records)
        if(tap&&!blocked&&!cluster&&!gauges&&!graphs&&!symmetric&&overviewDown>=0&&overviewLayout.hit(x,y)==overviewDown&&!overviewCovered(y)){
            overviewLayout.cycle(overviewDown);
            activity.getSharedPreferences("pit_vehicle_ui",0).edit().putInt("overview_style_"+overviewDown,overviewLayout.style(overviewDown)).apply();
            invalidate();return true;
        }
        if(tap&&!blocked&&symmetric&&page==PitRenderer.PAGE_RECORDS&&on(RECORDS_RUNS,x,y)&&on(RECORDS_RUNS,downX,downY)){RecordsDialog.show(activity);return true;}   // a run box: 기록실
        if(tap&&!blocked&&onLap(x,y)&&onLap(downX,downY)){   // tap: start / next lap / resume; a hold (lapHold) stops, then clears
            if(!lapHeld)lap.tap(SystemClock.elapsedRealtime());
            invalidate();return true;
        }
        if(tap&&!blocked&&symmetric&&(PitRenderer.isCluster(page)||page==PitRenderer.PAGE_ECO||page==PitRenderer.PAGE_MANUAL||page>=PitRenderer.PAGE_TACHO)&&y>52&&downY>52&&renderer.clusterTap(x,y)){int kc=CassetteCluster.consumeKeyCmd();if(kc!=0)requestMedia(kc==MusicCluster.TOGGLE?0:kc);int ak=NAmpCluster.consume();if(ak!=NAmpCluster.NONE)requestMedia(ak);ak=CarAudioCluster.consume();if(ak!=CarAudioCluster.NONE)requestMedia(ak);ak=CarAudioCluster.consumeVolume();if(ak!=0&&volume!=null)volume.step(volume.reading(),ak);if(EcoCluster.consumeChanged())saveEco();if(DragCluster.consumeSoundChanged())activity.getSharedPreferences("pit_vehicle_ui",0).edit().putBoolean("drag_sound",DragCluster.soundEnabled).apply();saveMusic();
            if(page==PitRenderer.PAGE_MANUAL)activity.getSharedPreferences("pit_vehicle_ui",0).edit().putBoolean("lambda_down_always",LambdaCluster.downAlways).apply();
            lookSave();   // 넘긴 하위 페이지: kept whatever screen took the tap (owner 12-13)
            if(page==ClusterPicker.page(ClusterPicker.MAINT))maintPending();invalidate();return true;}   // 아날로그: the dial look
        if(tap&&!blocked&&gauges&&on(GAUGE_GRID,x,y)&&on(GAUGE_GRID,downX,downY)){gaugeEditor.toggleGrid();return true;}
        if(tap&&!blocked&&graphs&&y>=52&&y<=GaugeRenderer.GRID_B+2&&downY>=52&&downY<=GaugeRenderer.GRID_B+2){
            if(on(GRAPH_1M,x,y)&&on(GRAPH_1M,downX,downY))graphEditor.window(60000);
            else if(on(GRAPH_5M,x,y)&&on(GRAPH_5M,downX,downY))graphEditor.window(300000);
            return true;
        }
        if(tap&&!blocked&&cluster&&!gauges){
            boolean small=renderer.mediaToggleShown()&&on(F1_MEDIA_SMALL,x,y)&&on(F1_MEDIA_SMALL,downX,downY);
            boolean large=media&&on(F1_MEDIA_BIG,x,y)&&on(F1_MEDIA_BIG,downX,downY);
            if(small||large){media=!media;mediaState.dismissNotice();invalidate();return true;}
        }
        if(tap && !blocked && cluster && y>=436 && y<=480 && downY>=436 && downY<=480) {   // the F1 bottom keys, 40 tall since 12-14 (M8)
            int mk=media?mediaKeyAt(F1_PREV,x,y):2;if(mk!=2){requestMedia(mk);return true;}
            int step=0;for(int d=-100;d<=100;d+=200){float[] b=PitRenderer.f1Step(media,d>0);if(on(b,x,y)&&on(b,downX,downY))step=d;}
            if(step!=0){shiftTarget=ShiftGuide.step(shiftTarget,DATA.profile(),step);   // a tap beside the buttons saved the profile's value over 0 = "follow the powertrain"
                activity.getSharedPreferences("pit_vehicle_ui",0).edit().putInt("shift_target",shiftTarget).apply();}
            invalidate();return true;
        }
        if(tap && !blocked && symmetric && page==PitRenderer.PAGE_RACE){
            if(on(RACE_MEDIA,x,y)&&on(RACE_MEDIA,downX,downY)){media=!media;mediaState.dismissNotice();invalidate();return true;}
            if(media && y>=410 && y<=440 && downY>=410 && downY<=440){
                int mk=mediaKeyAt(RACE_PREV,x,y);if(mk!=2){requestMedia(mk);return true;}
            }
        }
        if(!tap || blocked || y<8 || y>46 || downY<8 || downY>46)return true;
        gaugeEditor.dismiss();graphEditor.dismiss();
        int id=header.hit(x,y);
        if(id>=0&&id==header.hit(downX,downY)){if(!header.justMoved(SystemClock.elapsedRealtime()))selectTab(id);}
        else if(HeaderTabs.home(x,y)&&HeaderTabs.home(downX,downY))close();
        return true;
    }
}
