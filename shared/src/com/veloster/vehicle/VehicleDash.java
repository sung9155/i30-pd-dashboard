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
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.Toast;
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
        android.app.AlertDialog.Builder b=new android.app.AlertDialog.Builder(activity).setTitle(UiText.t("폰 연결"));
        if(macs.isEmpty())b.setMessage(UiText.t(ad==null||!ad.isEnabled()?"블루투스 꺼짐":"페어링된 폰 없음 · i30 보조화면 [차에 연결]로 먼저"));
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
        new android.app.AlertDialog.Builder(activity).setTitle(UiText.t("속도 보정 값 지우기"))
            .setMessage(UiText.t("잰 값을 지우고 처음부터 · 다시 재려면 정속 주행 필요"))
            .setPositiveButton(UiText.t("지우기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                CarEngine.speedCal.reset();activity.getSharedPreferences("pit_vehicle_ui",0).edit().remove("speed_cal_ratio").remove("speed_cal_samples").apply();invalidate();}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    private void usbAsk(){
        if(usbBusy)return;usbRefresh();
        final boolean on=!renderer.usbStatus.equals(UiText.t("설정: ON"));
        new android.app.AlertDialog.Builder(activity).setTitle(UiText.t(on?"USB 디버깅 켜기":"USB 디버깅 끄기"))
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
                if(!activity.isFinishing())Toast.makeText(activity,answer,Toast.LENGTH_LONG).show();}});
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
    /** 플로팅 크기 / 배율 / 투명도 bar under the finger (SettingsLayout.F_SIZE, F_SCALE or F_ALPHA), -1 none. */
    private int sliderDrag=-1;
    /** While a row is dragged: scroll the list when the finger rests near the top or bottom edge. */
    private final Runnable dragTick=new Runnable(){public void run(){
        if(dragRow<0)return;float d=SettingsLayout.autoScroll(dragY);
        float to=Math.max(0,Math.min(SettingsLayout.maxScreenScroll(),settingsScroll+d));if(to!=settingsScroll){settingsScroll=to;invalidate();}   // at either end: nothing to redraw
        postDelayed(this,30);}};
    /** Closes settings (완료, 돌아가기, the back key). Every choice is already saved. */
    private void closeSettingsNow(){themePreview=null;RevPreview.held=false;picker=false;editing=false;pickSlot=-1;SettingsLayout.spick=-1;renderer.devOpen=false;floatEdit=-1;gripRow=-1;dragRow=-1;sliderDrag=-1;removeCallbacks(dragTick);fontDrop();invalidate();}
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
        if(fontPick>=0&&fontPick<n){FontManager.Entry e=s.entries.get(fontPick);v.regular=e.regular;v.bold=e.bold;v.loading=e.needsLoad();}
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
                }else if(!activity.isFinishing())Toast.makeText(activity,UiText.t("글꼴 목록 읽기 실패"),Toast.LENGTH_SHORT).show();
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
        if(fontBusy){Toast.makeText(activity,UiText.t("작업 중…"),Toast.LENGTH_SHORT).show();return;}
        if(a==SettingsLayout.FONT_REBOOT){fontRebootAsk(UiText.t("내비 재부팅? 화면·음악·PC 연결 잠시 끊김"));return;}
        if(a!=SettingsLayout.FONT_APPLY)return;
        if(fontPick<0||fontPick>=n){Toast.makeText(activity,UiText.t("왼쪽에서 글꼴 선택"),Toast.LENGTH_SHORT).show();return;}
        if(fontSnap.refusal!=null){new android.app.AlertDialog.Builder(activity).setMessage(UiText.t("이 내비는 글꼴 변경 안 함")+"\n\n"+fontSnap.refusal).setPositiveButton(UiText.t("확인"),null).show();return;}
        final FontManager.Entry e=fontSnap.entries.get(fontPick);
        if(!e.usable){Toast.makeText(activity,UiText.t("적용할 수 없는 글꼴"),Toast.LENGTH_SHORT).show();return;}
        if(fontPick==fontSnap.current){Toast.makeText(activity,UiText.t("이미 설정된 글꼴"),Toast.LENGTH_SHORT).show();return;}
        StringBuilder m=new StringBuilder(e.name).append(UiText.t(" → 내비 기본 글꼴로 변경"))
            .append("\n\n").append(UiText.t("루트로 시스템 글꼴 설정 변경 · 재부팅 뒤 반영 · 원래 설정은 /data/local/tmp/vn-fonts에 보관"));
        if(!e.stock()&&!e.hangul())m.append("\n\n").append(UiText.t("한글 부족 · 빠진 글자는 대체 글꼴로"));
        if(e.variable())m.append("\n\n").append(UiText.t("가변 글꼴 · 기본 굵기만"));
        new android.app.AlertDialog.Builder(activity).setTitle(UiText.t("글꼴 적용")).setMessage(m.toString())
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
                else new android.app.AlertDialog.Builder(activity).setMessage(answer).setPositiveButton(UiText.t("확인"),null).show();}});
        }},"vn-font-apply").start();
    }
    private void fontRebootAsk(String message){
        new android.app.AlertDialog.Builder(activity).setMessage(message)
            .setPositiveButton(UiText.t("지금 재부팅"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                new Thread(new Runnable(){public void run(){
                    try{fonts().reboot();}
                    catch(final RuntimeException x){android.util.Log.w("VehicleDash","reboot",x);
                        activity.runOnUiThread(new Runnable(){public void run(){if(!activity.isFinishing())new android.app.AlertDialog.Builder(activity)
                            .setMessage(UiText.t("재부팅 실패: ")+x.getClass().getSimpleName()+"\n"+UiText.t("'내 앱' → 강제 재시작으로 재부팅"))
                            .setPositiveButton(UiText.t("확인"),null).show();}});}
                }},"vn-reboot").start();}})
            .setNegativeButton(UiText.t("나중에"),null).show();
    }
    /** The back key: true when it left 내 차 / 네온 드라이브 or closed the open settings (the activity stays), false to let it go back as usual. */
    public static boolean closeSettings(Activity a){VehicleDash d=current.get();if(d==null||d.activity!=a)return false;
        if(d.overlayUp()){d.exitOverlay.run();return true;}
        if(!(d.picker&&d.editing))return false;d.closeSettingsNow();return true;}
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
            if(carPage!=null){if(!car)carPage.stop();overlay(carPage.view(),car);if(car)carPage.start();else if(up)carPage=null;}
            if(neonPage!=null){if(!neon)neonPage.stop();overlay(neonPage.view(),neon);if(neon)neonPage.start();else if(up&&screen!=ClusterPicker.NEON_DRIVE)neonPage=null;}
        }catch(RuntimeException e){com.veloster.diagnostics.ErrorLog.record("own_view_page",e);android.util.Log.e("VehicleDash","screen "+screen+" unavailable",e);}
    }
    private final Runnable syncLater=new Runnable(){public void run(){syncOverlay();}};
    private void overlay(View v,boolean on){
        if(!on){if(v.getParent()!=null)((ViewGroup)v.getParent()).removeView(v);return;}
        if(v.getParent()==null)((FrameLayout)activity.findViewById(android.R.id.content)).addView(v,new FrameLayout.LayoutParams(-1,-1));
        v.bringToFront();
    }
    /** The G sensor for 내 차: {longitudinal (+ accelerating), lateral} in g, NaN when not received. */
    public static float[] gSensor(){long now=SystemClock.elapsedRealtime();Telemetry.Sample x=DATA.sample(11,now),y=DATA.sample(12,now);
        return new float[]{y.valid?y.value:Float.NaN,x.valid?x.value:Float.NaN};}
    private void setSlider(int which,float x){
        if(which==SettingsLayout.F_SIZE)FloatPanel.size=SettingsLayout.sliderStop(SettingsLayout.F_SIZE_BAR,SettingsLayout.F_SIZE_KNOB,SettingsLayout.F_SIZES.length,x);
        else if(which==SettingsLayout.F_SCALE)FloatPanel.scale=FloatPanel.SCALE_MIN+FloatPanel.SCALE_STEP*SettingsLayout.sliderStop(SettingsLayout.F_SCALE_BAR,SettingsLayout.F_SCALE_KNOB,SettingsLayout.F_SCALES.length,x);
        else FloatPanel.alpha=SettingsLayout.sliderStop(SettingsLayout.F_ALPHA_BAR,SettingsLayout.F_ALPHA_KNOB,SettingsLayout.F_ALPHAS.length,x);}
    /** 플로팅 pane: the cell whose chooser is open (-1 none), the cell shown on the right, and the chooser's pick. */
    private int floatEdit=-1,floatSel,floatEditSig=-1,floatEditGraph,floatEditTab;
    private final HeaderTabs header=renderer.header();
    private final LapTimer lap=new LapTimer();
    private boolean lapHeld;   // the hold already acted; the finger's release is not a tap
    private long introStart;
    private float downX,downY;
    /** The choice cell (SettingsLayout.segHit) both ends of the tap are on, or -1. */
    private int segTap(float x,int n){int k=SettingsLayout.segHit(x,n);return k==SettingsLayout.segHit(downX,n)?k:-1;}
    private long lastDiagnostic,lastFullDiagnostic;
    /** Frame cost since the last diagnostics line (logcat VehicleDash every 5 s), to judge the heavier layouts on the car. */
    private long drawNs,drawMaxNs;
    /** A frame's drawing cost in ms, smoothed over about ten frames; 25 (the heaviest pages on the car) until measured. */
    private float drawCost=25;
    /** How long to wait for the next frame of a live page: up to FRAME_SHARE of the time goes into drawing, so a light
     *  page gets up to 30 frames a second and a heavy one keeps the pace it had (`most`: 50 or 100 ms). The pages were
     *  drawn 10 or 20 times a second whatever they cost, which shows as stutter on a needle. */
    static final float FRAME_SHARE=.25f;
    private long pace(long most){return Math.max(33,Math.min(most,(long)(drawCost/FRAME_SHARE)));}
    private int drawFrames;
    private float lastFrameMs;   // the last frame alone (drawCost is smoothed): CarEngine.afterFrame
    private String drawStats(){
        String s=drawFrames==0?"":String.format(java.util.Locale.US," draw avg %.1f max %.1f ms over %d frames (page %d%s)",drawNs/1e6/drawFrames,drawMaxNs/1e6,drawFrames,page,symmetric?"":", tab");
        drawNs=drawMaxNs=0;drawFrames=0;return s;
    }
    private long lastPolicyCheck;
    private boolean resumed;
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
    private float regenEnd=Float.NaN;   // odometer at the last DPF regeneration's end, saved when Telemetry moves it   // as saved, 0 = the profile's default
    private static final java.util.concurrent.atomic.AtomicBoolean mediaPending=new java.util.concurrent.atomic.AtomicBoolean();
    private Button entry;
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
        return page==PitRenderer.PAGE_RACE?Tiles.RACE:page==PitRenderer.PAGE_CLASSIC?Tiles.CLASSIC:page==PitRenderer.PAGE_RETRO?Tiles.RETRO:-1;
    }
    private TilePicker tilePicker;
    /** Hold a tile: pick what it shows from the grouped list, or put its default back; kept per layout and tile. */
    private final Runnable tileHold=new Runnable(){public void run(){
        final int l=tileLayout(),i=l<0?-1:Tiles.hit(l,downX,downY);
        if(i<0||!touching||blocked||picker||getVisibility()!=VISIBLE)return;
        touching=false;int cur=Tiles.signal(l,i,DATA.profile());
        tilePicker.open(UiText.t("표시 항목")+" · "+UiText.t(Tiles.label(cur)),DATA.profile(),true,true,cur,new TilePicker.Pick(){public void pick(int sig){
            Tiles.picked[l][i]=sig;activity.getSharedPreferences("pit_vehicle_ui",0).edit().putInt(Tiles.key(l,i),sig).apply();invalidate();}});
    }};
    /** Lap card on the performance page (PerformanceRenderer.LAP_*). */
    private boolean onLap(float x,float y){return symmetric&&page==PitRenderer.PAGE_PERFORMANCE&&x>=PerformanceRenderer.LAP_L&&x<=PerformanceRenderer.LAP_R&&y>=PerformanceRenderer.LAP_T&&y<=PerformanceRenderer.LAP_B;}
    private final Runnable lapHold=new Runnable(){public void run(){
        if(touching&&!blocked&&getVisibility()==VISIBLE&&onLap(downX,downY)&&lap.hold(SystemClock.elapsedRealtime())){lapHeld=true;invalidate();}
    }};
    /** Hold the overview's 출력 · 토크 card: this drive's power and torque MAX start over (a lifted finger or a move clears touching). */
    private final Runnable peakHold=new Runnable(){public void run(){
        if(touching&&!blocked&&!picker&&getVisibility()==VISIBLE&&overviewDown==Telemetry.POWER&&overviewLayout.hit(downX,downY)==Telemetry.POWER){
            touching=false;Telemetry.POWER_PEAK.reset();Telemetry.TORQUE_PEAK.reset();invalidate();}
    }};
    /** Hold the 출력·토크 screen 1 s (under its tab strip): ask whether to clear the learned curve and the best run. */
    private final Runnable powerHold=new Runnable(){public void run(){
        if(touching&&!blocked&&!picker&&getVisibility()==VISIBLE&&renderer.powerShown()&&PowerCluster.onBody(downY)){touching=false;if(renderer.powerView()==4)dynoAsk();else powerAsk();invalidate();}
    }};
    /** 곡선·기록 지우기 (the screen's hold, 설정 → 진단): the curve and the runs, not the settings. */
    /** A hold on the 휠 다이노 tab: the result on show goes. */
    private void dynoAsk(){
        final VirtualDyno.Saved sv=VirtualDyno.saved();final VirtualDyno.Result r;synchronized(sv){r=sv.list.isEmpty()?null:sv.list.get(PowerCluster.shown(sv));}
        if(r==null)return;
        new android.app.AlertDialog.Builder(activity).setTitle(UiText.t("휠 다이노 결과 지우기"))
            .setPositiveButton(UiText.t("지우기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                synchronized(sv){sv.remove(r);}PowerCluster.dynoSel=0;dynoSaved();invalidate();}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    private void powerAsk(){
        new android.app.AlertDialog.Builder(activity).setTitle(UiText.t("출력·토크 곡선·기록 지우기"))
            .setMessage(UiText.t("이 차로 배운 곡선·최고 풀가속 기록 지우기"))
            .setPositiveButton(UiText.t("지우기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                powerClear();Toast.makeText(activity,UiText.t("지움"),Toast.LENGTH_SHORT).show();invalidate();}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    /** Hold the 에코 fare 1 s: a new trip. */
    private final Runnable ecoHold=new Runnable(){public void run(){
        EcoCluster.holding=false;
        if(touching&&!blocked&&getVisibility()==VISIBLE&&renderer.ecoShown()&&EcoCluster.onFare(downX,downY)){touching=false;EcoCluster.reset(SystemClock.elapsedRealtime());invalidate();}
    }};
    /** 음악 화면 설정 (owner 12-12): 가사 싱크 held down steps on every MUSIC_REPEAT_MS after 0.45 s (길게 누르면 계속); the tap
     *  that ends a hold is not one more step. */
    private int musicDir;private boolean musicHeld;static final long MUSIC_REPEAT_MS=150;
    private final Runnable musicHold=new Runnable(){public void run(){if(musicDir==0)return;musicHeld=true;renderer.musicStep(musicDir);saveMusic();invalidate();postDelayed(this,MUSIC_REPEAT_MS);}};
    /** The 음악 screen's own settings into pit_vehicle_ui (the outlet tells the phone: CarOutlet.SYNC). */
    private void saveMusic(){if(MusicCluster.consumeEdited())activity.getSharedPreferences("pit_vehicle_ui",0).edit().putString(LyricSync.KEY,LyricSync.save()).putInt("lyric_size",MusicCluster.lyricSize).putBoolean("lyric_size_v2",true).apply();}
    private void saveEco(){activity.getSharedPreferences("pit_vehicle_ui",0).edit().putBoolean("eco_coins",EcoCluster.coins).putBoolean("eco_l100",EcoCluster.l100)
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
    private void showCluster(){
        applyScreen();FloatPanel.screen=screen;
        if(ownView(screen)&&shownScreen!=screen&&shownScreen>=0&&!ownView(shownScreen))overlayBack=shownScreen;
        shownScreen=screen;removeCallbacks(syncLater);post(syncLater);   // not inside onDraw (a drive-mode jump changes the screen there)
        activity.getSharedPreferences("pit_vehicle_ui",0).edit().putInt("cluster_screen",screen).putInt("cluster_hidden",ClusterPicker.maskLo(hidden)).putInt("cluster_hidden_hi",ClusterPicker.maskHi(hidden)).putString("cluster_order",orderCsv(order)).apply();
    }
    private VehicleDash(Activity a) { super(a); activity=a; artwork=new ArtworkLoader(a,this);
        gaugeEditor=new GaugeEditor(a,gaugeLayout,new Runnable(){public void run(){invalidate();}});
        tilePicker=new TilePicker(a);
        recordsAttach(a);   // 기록실
        maintAttach(a);
        try{android.content.pm.PackageInfo pi=a.getPackageManager().getPackageInfo(a.getPackageName(),0);renderer.appVersion=pi.versionName;
            updated=pi.firstInstallTime!=pi.lastUpdateTime;}   // 업데이트 내역: installed over an older build, not a first install
        catch(Exception e){/* the status row shows no name */}
        {SharedPreferences tp=a.getSharedPreferences("pit_vehicle_ui",0);   // the tiles' picks (Tiles), -1 = default
         for(int l=0;l<Tiles.KEYS.length;l++)for(int i=0;i<Tiles.picked[l].length;i++)
             try{Tiles.picked[l][i]=tp.getInt(Tiles.key(l,i),-1);}catch(ClassCastException e){Tiles.picked[l][i]=-1;}}
        graphEditor=new GraphEditor(a,graphLayout,new Runnable(){public void run(){invalidate();}});
        for(int i=0;i<Telemetry.LABELS.length;i++)try{
            overviewLayout.style(i,a.getSharedPreferences("pit_vehicle_ui",0).getInt("overview_style_"+i,2));
        }catch(IllegalArgumentException e){/* Retain default for an invalid saved style. */}
        catch(ClassCastException e){/* Retain default for incompatible preferences. */}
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
        try{SharedPreferences p=a.getSharedPreferences("pit_vehicle_ui",0);soundOn=SettingsLayout.ENGINE_SOUND&&p.getBoolean("engine_sound",false);
            soundRoute=Math.max(0,Math.min(SettingsLayout.SOUND_ROUTES.length-1,p.getInt("engine_sound_route",0)));
            soundEngine=Math.max(0,Math.min(EngineSynth.engines()-1,p.getInt("engine_sound_engine",0)%EngineSynth.engines()));
            soundExhaust=Math.max(0,Math.min(EngineSynth.exhausts()-1,p.getInt("engine_sound_exhaust",0)));EngineSound.fast=p.getBoolean("engine_sound_fast",false);
            EngineSound.yieldMode=Math.max(0,Math.min(SettingsLayout.SOUND_YIELDS.length-1,p.getInt("engine_sound_yield",0)));
            EngineSound.boostLevel=Math.max(0,Math.min(SettingsLayout.SOUND_BOOSTS.length-1,p.getInt("engine_sound_boost",0)));
            SpeedChime.kmh=SpeedChime.clean(p.getInt("speed_chime_kmh",0));loadFloat(p);SpeedChime.sound=Math.max(0,Math.min(SpeedChime.NAMES.length-1,p.getInt("speed_chime_sound",0)));CassetteCluster.clickSound=p.getBoolean("cassette_click",true);
            for(int k=0;k<soundVals.length;k++)soundVals[k]=Math.max(SettingsLayout.SOUND_MIN[k],Math.min(SettingsLayout.SOUND_MAX[k],p.getInt(SOUND_KEYS[k],SettingsLayout.SOUND_DEFAULT[k])));}
        catch(ClassCastException e){/* Sound off for an incompatible saved value. */}
        applySound();
        fonts(a);
        if(EcoCluster.CAR==null){EcoCluster.CAR=rawBitmap(a,"eco_car_rear");EcoCluster.PAINT=rawBitmap(a,"eco_car_paint");}ShiftBeep.loadCassette(a);
        try{SharedPreferences p=a.getSharedPreferences("pit_vehicle_ui",0);EcoCluster.coins=p.getBoolean("eco_coins",false);AnalogCluster.style=p.getInt("analog_look",0);RetroCluster.style=RetroCluster.validStyle(p.getInt("retro_style",0));LambdaCluster.downAlways=p.getBoolean("lambda_down_always",false);EcoCluster.l100=p.getBoolean("eco_l100",false);
            EcoCluster.grade=p.getInt("eco_grade",0)==1?1:0;
            for(int g=0;g<3;g++)EcoCluster.prices[g]=Math.max(0,Math.min(EcoCluster.PRICE_MAX,p.getInt("eco_price_"+g,0)));EcoCluster.hintDone=p.getBoolean("eco_hint_done",false);EcoCluster.coinSound=p.getBoolean("eco_coin_sound",false);}
        catch(ClassCastException e){/* defaults */}
        try{regenEnd=a.getSharedPreferences("pit_vehicle_ui",0).getFloat("dpf_regen_end_odo",Float.NaN);DATA.dpfRegenEnd(regenEnd);}
        catch(ClassCastException e){/* Incompatible saved value: count from the next regeneration. */}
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
            naviOsd=SettingsLayout.NAVI_ON&&p.getBoolean("navi_osd",false);naviHud=SettingsLayout.NAVI_ON&&p.getBoolean("navi_hud",false);naviMini=p.getBoolean("navi_mini",true);naviSafety=p.getBoolean("navi_safety",true);naviAlpha=Math.max(0,Math.min(SettingsLayout.NAVI_ALPHAS.length-1,p.getInt("navi_alpha",0)));
            for(int k=0;k<modeTargets.length;k++)modeTargets[k]=ClusterPicker.validTarget(p.getInt("mode_screen_"+ClusterPicker.MODE_NAMES[k].toLowerCase(java.util.Locale.US),ClusterPicker.MODE_DEFAULT[k]));}
        catch(ClassCastException e){/* Both options off for an incompatible saved value. */}
        try{
            SharedPreferences p=a.getSharedPreferences("pit_vehicle_ui",0);
            int v=p.getInt("cluster_screen",ClusterPicker.OVERVIEW);
            screen=ClusterPicker.has(v)?v:ClusterPicker.OVERVIEW;
            hidden=ClusterPicker.valid(ClusterPicker.mask(p.getInt("cluster_hidden",0),p.getInt("cluster_hidden_hi",0)));   // two ints: screens 0-31, then 32 and up
            int[] savedOrder=parseOrder(p.getString("cluster_order",null));int ov=p.getInt("cluster_order_v",0);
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
        }catch(ClassCastException e){/* Open on Overview, everything shown, for an incompatible saved value. */}
        warmEco();
        applyScreen();
        setVisibility(GONE); }
    /** Hands the saved sound choices to the audio thread. */
    private void applySound(){
        sound.volume(soundVal(SettingsLayout.SOUND_VOLUME));sound.engineMix(soundVal(SettingsLayout.SOUND_MIX));sound.voice(soundEngine,soundExhaust);
        sound.trims(soundVal(SettingsLayout.SOUND_POP),soundVal(SettingsLayout.SOUND_TURBO),soundVal(SettingsLayout.SOUND_BOV),soundVal(SettingsLayout.SOUND_LEAD));
        sound.trialFx(soundVal(SettingsLayout.SOUND_LIMITER),soundVal(SettingsLayout.SOUND_CRACK),soundVal(SettingsLayout.SOUND_BUBBLE),soundVal(SettingsLayout.SOUND_POP_LEN));
    }
    public static void attach(Activity a) {
        try {
            FrameLayout parent=(FrameLayout)a.findViewById(android.R.id.content);
            VehicleDash old=current.get();
            if(old!=null && old.activity==a) return;
            final VehicleDash dash=new VehicleDash(a);
            parent.addView(dash,new FrameLayout.LayoutParams(-1,-1));
            Button button=new Button(a); dash.entry=button; button.setText(UiText.t("N 계기판"));
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,48,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
            parent.addView(button,lp);
            button.setOnClickListener(new OnClickListener() { public void onClick(View v) {
                if(!dash.blocked) dash.showDashboard();
            }});
            current=new WeakReference<VehicleDash>(dash);
            android.util.Log.i("VehicleDash","attached N/PIT vehicle panel");
        } catch(RuntimeException e) { android.util.Log.e("VehicleDash","attach failed",e); }
    }
    /** Independent APK entry: no OEM view or disappearing entry button is involved. */
    public static void attachStandalone(Activity a){
        FrameLayout parent=(FrameLayout)a.findViewById(android.R.id.content);
        VehicleDash dash=new VehicleDash(a);dash.standalone=true;dash.blocked=false;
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
    private boolean updated,newsArmed;private static boolean newsDone;private android.app.AlertDialog newsDlg;
    private java.util.List<Changes.Entry> news(){
        try{return Changes.parse(Changes.read(activity.getAssets().open(Changes.ASSET)),Changes.CAR);}
        catch(java.io.IOException e){return new java.util.ArrayList<Changes.Entry>();}
    }
    /** engineMain, the dashboard on screen: the car's first word after an opening decides; driven off with the window open, it closes. */
    private void newsTick(Telemetry.Sample[] s){
        Telemetry.Sample v=s[7],g=s[Telemetry.GEAR_SELECTOR];
        boolean speed=v!=null&&v.valid,moving=speed&&v.value>=1,park=g!=null&&g.valid&&g.value==0;
        if(newsDlg!=null&&moving){newsDlg.dismiss();newsDlg=null;}
        if(!newsArmed||!speed&&!park)return;   // no speed and no P yet: wait for the car
        newsArmed=false;if(moving)return;
        newsDone=true;
        SharedPreferences p=activity.getSharedPreferences("pit_vehicle_ui",0);java.util.List<Changes.Entry> all=news();
        String seen=null;try{seen=p.getString("news_seen",null);}catch(ClassCastException e){/* a wrong type from an import: as never seen */}
        java.util.List<Changes.Entry> fresh=Changes.fresh(all,seen,updated);String top=Changes.top(all);
        if(top!=null&&!top.equals(seen))p.edit().putString("news_seen",top).apply();
        android.util.Log.i("VehicleDash","NEWS seen "+seen+", newest "+top+", "+(updated?"updated":"first install")+": "+fresh.size()+" shown");
        if(!fresh.isEmpty())newsDlg=newsShow(fresh);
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
        return new android.app.AlertDialog.Builder(activity).setTitle(UiText.t("업데이트 내역")+" · "+renderer.appVersion).setView(scroll)
            .setPositiveButton(UiText.t("닫기"),null).show();
    }
    /** 앱 정보 · 라이선스 (AppInfo, owner 12-09): this app, the original and the fork, what the APK carries, the MIT text; scrolls. */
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
        return new android.app.AlertDialog.Builder(activity).setTitle(UiText.t("앱 정보 · 라이선스")).setView(scroll).setPositiveButton(UiText.t("닫기"),null).show();
    }
    // ---- 설정 백업 (SettingsBackup): a file on the head unit's storage, which 삭제 does not remove ----
    private static volatile String backupWritten;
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
        if(files.isEmpty()){Toast.makeText(activity,UiText.t("지울 시험 기록 없음"),Toast.LENGTH_SHORT).show();return;}
        new android.app.AlertDialog.Builder(activity).setTitle(UiText.t("시험 기록 지우기"))
            .setMessage(files.size()+" · "+TestFiles.mb(TestFiles.size(files))+"\n\n"+UiText.t("설정·정비·주행 기록·내비 백업은 유지"))
            .setPositiveButton(UiText.t("지우기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                long freed=TestFiles.delete(files);android.util.Log.i("VehicleDash","test files deleted: "+freed+" B");
                Toast.makeText(activity,UiText.t("지움")+" ("+TestFiles.mb(freed)+")",Toast.LENGTH_SHORT).show();}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    private static java.io.File backupFile(){return new java.io.File(new java.io.File(android.os.Environment.getExternalStorageDirectory(),SettingsBackup.DIR),SettingsBackup.FILE);}
    /** Writes every preference file when something changed, off the main thread. Not before the restore question is
     *  settled (ASKED): a fresh install would overwrite the backup with its defaults. */
    static void backupSave(android.content.Context context){
        final android.content.Context c=context.getApplicationContext();
        if(!c.getSharedPreferences(SettingsBackup.PREFS,0).getBoolean(SettingsBackup.ASKED,false))return;
        java.util.Map<String,java.util.Map<String,?>> all=new java.util.TreeMap<String,java.util.Map<String,?>>();
        String[] files=new java.io.File(c.getApplicationInfo().dataDir,"shared_prefs").list();
        if(files!=null)for(String n:files)if(n.endsWith(".xml")){String name=n.substring(0,n.length()-4);all.put(name,c.getSharedPreferences(name,0).getAll());}
        final String text=SettingsBackup.text(all);if(text.equals(backupWritten))return;
        new Thread(new Runnable(){public void run(){
            try{SettingsBackup.write(backupFile(),text);backupWritten=text;}catch(Exception e){android.util.Log.w("VehicleDash","settings backup not written: "+e);}
        }},"SettingsBackup").start();
    }
    private static boolean backupRestore(android.content.Context c){
        try{java.util.Map<String,java.util.Map<String,Object>> all=SettingsBackup.values(SettingsBackup.read(backupFile()));if(all.isEmpty())return false;
            for(java.util.Map.Entry<String,java.util.Map<String,Object>> f:all.entrySet()){
                SharedPreferences.Editor ed=c.getSharedPreferences(f.getKey(),0).edit().clear();
                for(java.util.Map.Entry<String,Object> v:f.getValue().entrySet()){Object o=v.getValue();
                    if(o instanceof Integer)ed.putInt(v.getKey(),(Integer)o);else if(o instanceof Boolean)ed.putBoolean(v.getKey(),(Boolean)o);
                    else if(o instanceof Float)ed.putFloat(v.getKey(),(Float)o);else if(o instanceof Long)ed.putLong(v.getKey(),(Long)o);else ed.putString(v.getKey(),(String)o);}
                ed.commit();}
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
        android.app.AlertDialog.Builder d=new android.app.AlertDialog.Builder(c).setTitle(UiText.t(wide?"넓은 번호판 (3D)":"좁은 번호판 (도트 차)")).setView(in);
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
        new android.app.AlertDialog.Builder(activity).setTitle(UiText.t("저장해 둔 설정 있음"))
            .setMessage(String.format(UiText.t("화면 배치 · 테마 · 플로팅 창 · %s 저장"),when))
            .setPositiveButton(UiText.t("설정 되돌리기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                if(!backupRestore(activity)){Toast.makeText(activity,UiText.t("저장해 둔 설정 읽기 실패"),Toast.LENGTH_LONG).show();return;}
                restartApp();
            }})
            .setNegativeButton(UiText.t("새로 시작"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                p.edit().putBoolean(SettingsBackup.ASKED,true).apply();
            }}).show();
    }
    /** The phone's settings (RemoteEdits, CarOutlet.SYNC) in place, read as the start reads them; the kept bitmaps go so
     *  every screen draws in the new look (a theme change fades, Crossfade). An unreadable value: the restart as before. */
    /** 냉간 한계 (ColdRpm): shift_cold / shift_cold_rpm in pit_vehicle_ui; a wrong type from an import keeps the default. */
    /** 날씨 (Wx): 상단 바 날씨 (header_weather) and 결빙 경고 (ice_warn), both on by default (owner 12-10). */
    static void wxLoad(SharedPreferences p){
        try{Wx.headerOn=p.getBoolean("header_weather",true);}catch(ClassCastException e){Wx.headerOn=true;}
        try{Wx.iceOn=p.getBoolean("ice_warn",true);}catch(ClassCastException e){Wx.iceOn=true;}
    }
    static void coldLoad(SharedPreferences p){
        try{ColdRpm.on=p.getBoolean("shift_cold",true);}catch(ClassCastException e){ColdRpm.on=true;}
        try{ColdRpm.rpm=ColdRpm.clamp(p.getInt("shift_cold_rpm",ColdRpm.DEFAULT));}catch(ClassCastException e){ColdRpm.rpm=ColdRpm.DEFAULT;}
        dynoLoad(p);
    }
    /** 휠 다이노 (VirtualDyno): dyno_mass kg and dyno_k % (설정 → RPM, or the phone), dyno_sheet (the phone's 기준 다이노), dyno_pin (the 기준 result). */
    static void dynoLoad(SharedPreferences p){
        int m=VirtualDyno.MASS_DEFAULT,k=VirtualDyno.K_DEFAULT;String sh="",pin="0";
        try{m=p.getInt("dyno_mass",m);}catch(ClassCastException e){/* default */}
        try{k=p.getInt("dyno_k",k);}catch(ClassCastException e){/* default */}
        try{sh=p.getString("dyno_sheet","");pin=p.getString("dyno_pin","0");}catch(ClassCastException e){/* default */}
        VirtualDyno.configure(m,k,sh,pin);
    }
    private void applySynced(){
        SharedPreferences p=activity.getSharedPreferences("pit_vehicle_ui",0);
        try{Theme.select(p.getString("theme","n"));CarPaint.select(p.getString("car_paint","blue"));Weather.selectSky(p.getString("sky_8bit","auto"));
            modeColor=p.getBoolean("mode_color",false);modeThemeLoad(p);PitRenderer.headerLogo=p.getBoolean("header_logo",false);wxLoad(p);
            Telemetry.setTorqueUnit(p.getInt("torque_unit",0));RpmText.set(p.getInt("rpm_step",RpmText.DEFAULT));renderer.clock12=p.getBoolean("clock_12h",false);
            shiftTarget=p.getInt("shift_target",0);redline=p.getInt("redline",0);VehicleProfile.setRedline(redline);FloatPanel.shiftTarget=shiftTarget;coldLoad(p);
            AnalogCluster.style=p.getInt("analog_look",0);RetroCluster.style=RetroCluster.validStyle(p.getInt("retro_style",0));LambdaCluster.downAlways=p.getBoolean("lambda_down_always",false);
            EcoCluster.l100=p.getBoolean("eco_l100",false);EcoCluster.coins=p.getBoolean("eco_coins",false);speedCalLoad(p);
            for(int i=0;i<Telemetry.LABELS.length;i++)try{overviewLayout.style(i,p.getInt("overview_style_"+i,2));}catch(IllegalArgumentException e){/* kept */}
            for(int l=0;l<Tiles.KEYS.length;l++)for(int i=0;i<Tiles.picked[l].length;i++)Tiles.picked[l][i]=p.getInt(Tiles.key(l,i),-1);}
        catch(ClassCastException e){restartApp();return;}
        renderer.trim();invalidate();
    }
    /** Everything read its settings at start: a new process reads the restored ones. */
    private void restartApp(){
        com.veloster.dashboard.BootReceiver.reportWayBack(activity);   // a restored or imported floating window off: 내 앱 may need its edge button
        android.content.Intent again=activity.getPackageManager().getLaunchIntentForPackage(activity.getPackageName());
        ((android.app.AlarmManager)activity.getSystemService(android.content.Context.ALARM_SERVICE)).set(android.app.AlarmManager.ELAPSED_REALTIME,SystemClock.elapsedRealtime()+500,
            android.app.PendingIntent.getActivity(activity,0,again,android.app.PendingIntent.FLAG_CANCEL_CURRENT));
        activity.finish();System.exit(0);
    }
    // ---- 설정 → 진단 → 설정 내보내기 · 가져오기 (USB): SettingsBackup.toJson / imported, one file at the stick's root ----
    /** The first mounted USB stick (listed in /proc/mounts: an unmounted /storage/usb0 is an empty folder on the system). */
    private static java.io.File usbRoot(){
        String mounts="";try{mounts=SettingsBackup.read(new java.io.File("/proc/mounts"));}catch(Exception e){/* none read: none found */}
        for(String r:SettingsBackup.USB_ROOTS)if(mounts.contains(" "+r+" ")&&new java.io.File(r).isDirectory())return new java.io.File(r);
        return null;
    }
    private java.util.Map<String,java.util.Map<String,?>> usbPrefs(){return prefFiles(activity);}
    private void toastUi(final String text){activity.runOnUiThread(new Runnable(){public void run(){Toast.makeText(activity,text,Toast.LENGTH_LONG).show();}});}
    /** One 진단 row (a ninth would make the rows too short to tap): the two ways, named, in a dialog. */
    private void usbBackupAsk(){
        if(driving()){Toast.makeText(activity,UiText.t("주행 중 불가 · 정차 후"),Toast.LENGTH_SHORT).show();return;}
        new android.app.AlertDialog.Builder(activity).setTitle(UiText.t("설정 백업 (USB)"))
            .setMessage(UiText.t("화면 · 플로팅 · 단위 · 소리 설정을 USB의 i30pd_settings.json으로 · FAT32")+"\n"+UiText.t("기록 · 정비 · 배운 출력 곡선은 제외"))
            .setPositiveButton(UiText.t("설정 가져오기 (USB)"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){usbImport();}})
            .setNeutralButton(UiText.t("설정 내보내기 (USB)"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){usbExport();}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    private void usbExport(){
        if(driving()){Toast.makeText(activity,UiText.t("주행 중 불가 · 정차 후"),Toast.LENGTH_SHORT).show();return;}
        final String json=SettingsBackup.toJson(renderer.appVersion,new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",java.util.Locale.US).format(new java.util.Date()),usbPrefs());
        new Thread(new Runnable(){public void run(){
            java.io.File root=usbRoot();
            if(root==null){toastUi(UiText.t("USB 메모리 없음 (FAT32)"));return;}
            try{SettingsBackup.write(new java.io.File(root,SettingsBackup.USB_FILE),json);toastUi(UiText.t("USB에 저장함")+": "+SettingsBackup.USB_FILE);
                android.util.Log.i("VehicleDash","settings export: "+root+" "+json.length()+" B");}
            catch(Exception e){android.util.Log.w("VehicleDash","settings export: "+e);toastUi(UiText.t("USB 쓰기 실패"));}
        }},"settings-export").start();
    }
    private void usbImport(){
        if(driving()){Toast.makeText(activity,UiText.t("주행 중 불가 · 정차 후"),Toast.LENGTH_SHORT).show();return;}
        new Thread(new Runnable(){public void run(){
            java.io.File root=usbRoot(),f=root==null?null:new java.io.File(root,SettingsBackup.USB_FILE);
            if(f==null||!f.isFile()){toastUi(UiText.t(root==null?"USB 메모리 없음 (FAT32)":"USB에 i30pd_settings.json 없음"));return;}
            final java.util.Map<String,Object> json;
            try{if(f.length()>1<<20)throw new IllegalArgumentException("too big");json=SettingsBackup.parseJson(SettingsBackup.read(f));SettingsBackup.imported(json,new java.util.TreeMap<String,java.util.Map<String,?>>());}
            catch(Exception e){android.util.Log.w("VehicleDash","settings import: "+e);toastUi(UiText.t("설정 파일 읽기 실패"));return;}
            activity.runOnUiThread(new Runnable(){public void run(){usbImportAsk(json);}});
        }},"settings-import").start();
    }
    /** What changes, then the question; on yes the files are written and the app starts again (it read them at start). */
    private void usbImportAsk(java.util.Map<String,Object> json){
        final java.util.Map<String,java.util.Map<String,?>> cur=usbPrefs();
        final java.util.Map<String,java.util.Map<String,Object>> after=SettingsBackup.imported(json,cur);
        String what=SettingsBackup.changes(cur,after);
        if(what.isEmpty()){Toast.makeText(activity,UiText.t("지금 설정과 같음"),Toast.LENGTH_SHORT).show();return;}
        StringBuilder groups=new StringBuilder();for(String g:what.substring(0,what.lastIndexOf(" (")).split(", "))groups.append(groups.length()>0?", ":"").append(UiText.t(g));
        String v=SettingsBackup.version(json),saved=json.get("saved") instanceof String?(String)json.get("saved"):"";
        new android.app.AlertDialog.Builder(activity).setTitle(UiText.t("설정 가져오기 (USB)"))
            .setMessage((v.isEmpty()?"":UiText.t("앱")+" "+v+(saved.isEmpty()?"":" · "+saved)+"\n\n")
                +UiText.t("바뀌는 것")+": "+groups+what.substring(what.lastIndexOf(" ("))+"\n\n"+UiText.t("기록 · 정비 · 배운 출력 곡선은 그대로 · 앱 다시 시작"))
            .setPositiveButton(UiText.t("가져오기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                if(driving()){Toast.makeText(activity,UiText.t("주행 중 불가 · 정차 후"),Toast.LENGTH_SHORT).show();return;}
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
            ed.commit();}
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
        final boolean eco=!ecoHidden(),arcade=(hidden&(1L<<ClusterPicker.ARCADE))==0,neon=(hidden&(1L<<ClusterPicker.NEON))==0;final VehicleProfile prof=DATA.profile();
        new Thread(new Runnable(){public void run(){android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            if(eco)try{EcoCluster.warm();}catch(RuntimeException e){/* the draw builds them */}
            if(arcade)renderer.warm(ClusterPicker.ARCADE,prof,SystemClock.elapsedRealtime());
            if(neon)renderer.warm(ClusterPicker.NEON,prof,SystemClock.elapsedRealtime());}},"screen-warm").start();}
    public static void resumeStandalone(Activity a){
        VehicleDash d=current.get();if(d==null||d.activity!=a)return;
        d.resumed=true;d.newsArmed=!newsDone;d.artwork.open();d.mediaReceiver.start(a);
        if(EcoCluster.CAR==null){EcoCluster.CAR=rawBitmap(a,"eco_car_rear");EcoCluster.PAINT=rawBitmap(a,"eco_car_paint");}d.warmEco();   // let go while out of sight (trim)
        d.policy(false,"standalone-resume");d.setVisibility(VISIBLE);d.shownScreen=d.screen;d.syncOverlay();
    }
    /** The dashboard is out of sight (only the floating window is up, or the system asks for memory): let go of the screens'
     *  kept bitmaps. Switching screens keeps them, so that stays smooth. */
    public static void trimStandalone(Activity a){VehicleDash d=current.get();boolean go=d!=null&&d.activity==a&&!d.resumed;
        android.util.Log.i("VehicleDash","trim: "+(go?"screens let go":d==null?"no dashboard":d.activity!=a?"other activity":"still resumed"));
        if(go){d.renderer.trim();d.invalidate();TaxiZones.release();d.carPage=null;d.neonPage=null;giveBack();}}   // invalidate: no display list may keep a recycled bitmap; 내 차 / 네온 드라이브 are already down (pause)
    /** After a trim: collect now, twice (bitmap finalizers run late), so the let-go pixels leave the heap at once; Dalvik hands
     *  free heap pages back to the system by itself after a collection (Android 4.2 has no VMRuntime.trimHeap to force it).
     *  On the V141 emulator: live heap 9.7 MB -> 5.3 MB, the process 13 MB -> about 9 MB once the pages went back. Off the UI thread. */
    private static void giveBack(){new Thread("vn-trim"){public void run(){
        try{for(long wait:new long[]{500,5000}){Thread.sleep(wait);System.gc();System.runFinalization();System.gc();}
            android.util.Log.i("VehicleDash","trim: collected, "+(Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())/1024+" KB in use");}
        catch(InterruptedException e){/* the app is going away */}
    }}.start();}
    public static void pauseStandalone(Activity a){
        VehicleDash d=current.get();if(d==null||d.activity!=a)return;
        d.resumed=false;d.newsArmed=false;d.pausedAt=SystemClock.elapsedRealtime();d.touching=false;d.removeCallbacks(d.editHold);MaintLog.flush();backupSave(a);
        d.floatEdit=-1;d.gaugeEditor.dismiss();d.graphEditor.dismiss();if(d.tilePicker!=null)d.tilePicker.dismiss();d.dismissList();mediaStop();d.artwork.close();
        d.syncOverlay();
    }
    /** Close the screen list and anything it opened (language chooser). */
    private void dismissList(){picker=false;editing=false;gripRow=-1;dragRow=-1;sliderDrag=-1;removeCallbacks(dragTick);fontDrop();}   // every close path: a drag cut off by the lock-out must not leave dragTick running
    private void showDashboard(){setVisibility(VISIBLE);if(entry!=null)entry.setVisibility(GONE);bringToFront();}
    private void close() { entryRequestUntil=0;removeCallbacks(editHold);removeCallbacks(tileHold);touching=false;gaugeEditor.dismiss();graphEditor.dismiss();tilePicker.dismiss();dismissList();setVisibility(GONE); if(entry!=null) entry.setVisibility(blocked?GONE:VISIBLE); }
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
        if(state==1){entryRequestUntil=0;policy(true,"entry-service");Toast.makeText(activity,UiText.t("차량 표시 제한 · 계기판 열 수 없음"),Toast.LENGTH_SHORT).show();return;}
        if(SystemClock.elapsedRealtime()>=entryRequestUntil){entryRequestUntil=0;Toast.makeText(activity,UiText.t("차량 표시 상태 확인 실패 · 계기판 버튼으로 다시"),Toast.LENGTH_SHORT).show();return;}
        if(state==0){entryRequestUntil=0;policy(false,"entry-service");showDashboard();}
    }
    public static void hide(Activity a) {
        VehicleDash d=current.get(); if(d!=null && d.activity==a) d.close();
    }
    public static void resume(Activity a,boolean cachedRestriction){
        attach(a);VehicleDash d=current.get();
        if(d!=null&&d.activity==a){d.resumed=true;d.lastPolicyCheck=SystemClock.elapsedRealtime();regulation(a,cachedRestriction);d.tryRequestedEntry();android.util.Log.i("VehicleDash","entry resume cachedRestriction="+cachedRestriction);}
    }
    public static void pause(Activity a){VehicleDash d=current.get();if(d!=null&&d.activity==a){d.resumed=false;d.close();}}
    private void policy(boolean restricted,String source){
        // The independent instrument display is not gated by the OEM parking-brake UI policy.
        if(standalone){blocked=false;setVisibility(VISIBLE);invalidate();return;}
        if(blocked!=restricted)android.util.Log.i("VehicleDash","OEM regulation="+restricted+" source="+source);
        blocked=restricted;
        if(blocked)close();
        else if(entry!=null){entry.setVisibility(getVisibility()==VISIBLE?GONE:VISIBLE);if(getVisibility()!=VISIBLE)entry.bringToFront();}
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
    public static void hscanJsn(int cid,int funcLow,byte[] data){hscanJsn(cid,funcLow,data,SystemClock.elapsedRealtime());}
    public static void hscanJsn(int cid,int funcLow,byte[] data,long receivedAt){InputLog.put(receivedAt,InputLog.JSN,cid,funcLow,null,data);DATA.hscanJsn(cid,funcLow,data,receivedAt);}
    public static void hscanPd(int cid,int funcLow,byte[] data,long receivedAt){InputLog.put(receivedAt,InputLog.PD,cid,funcLow,null,data);DATA.hscanPd(cid,funcLow,data,receivedAt);}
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
    private void floatTap(float x,float y){
        VehicleProfile prof=DATA.profile();
        if(floatEdit==SettingsLayout.FORM_SHEET){int i=SettingsLayout.hitForm(x,y,SettingsLayout.FORM_SLOTS);if(i!=SettingsLayout.hitForm(downX,downY,SettingsLayout.FORM_SLOTS))return;
            if(i==-1)return;if(i>=0){int f=FloatPanel.FORMS[i];if(FloatPanel.shape==FloatPanel.OFF)FloatPanel.lastShape=f;else FloatPanel.shape=f;FloatPanel.count=FloatPanel.fitCount(f,FloatPanel.count);   // never a count the shape leaves a hole in
                floatSel=Math.min(floatSel,FloatPanel.used(f,FloatPanel.count)-1);}floatEdit=-1;   // a tile picks it, outside the sheet closes it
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
            if(a>=SettingsLayout.S_TAB){if(a==SettingsLayout.S_TAB)floatEditSig=-1;else floatEditTab=a-SettingsLayout.S_TAB-1;return;}   // 자동, or open a group
            if(a>=SettingsLayout.S_GRAPH&&a<SettingsLayout.S_CANCEL&&((FloatPanel.shape==FloatPanel.OFF?FloatPanel.lastShape:FloatPanel.shape)==FloatPanel.ROUND||!FloatPanel.graphsUsed()))a=SettingsLayout.S_IN;   // no graph on a round gauge
            if(a>=SettingsLayout.S_GRAPH)floatEditGraph=a<SettingsLayout.S_CANCEL?a-SettingsLayout.S_GRAPH:floatEditGraph;
            if(a>=SettingsLayout.S_VAL&&a<SettingsLayout.S_GRAPH)floatEditSig=ch[a-SettingsLayout.S_VAL];
            if(a==SettingsLayout.S_CANCEL)floatEdit=-1;
            if(a==SettingsLayout.S_DONE){FloatPanel.cells[floatEdit]=floatEditSig;FloatPanel.graphs[floatEdit]=floatEditGraph;floatEdit=-1;
                SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();saveFloat(e);e.apply();}
            return;}
        boolean off=FloatPanel.shape==FloatPanel.OFF;int shape=off?FloatPanel.lastShape:FloatPanel.shape;
        float fw=FloatPanel.width(shape,FloatPanel.count,FloatPanel.size),fh=FloatPanel.height(shape,FloatPanel.count,FloatPanel.size);float[][] cr=FloatPanel.cellRects(shape,FloatPanel.count,FloatPanel.size);
        int t=SettingsLayout.floatHit(x,y,fw,fh,cr);
        if(t<0||t!=SettingsLayout.floatHit(downX,downY,fw,fh,cr))return;
        if(t==SettingsLayout.F_ON){if(off)FloatPanel.shape=FloatPanel.lastShape;else{FloatPanel.lastShape=FloatPanel.shape;FloatPanel.shape=FloatPanel.OFF;}}
        else if(t==SettingsLayout.F_HIDE)FloatPanel.hideButton=!FloatPanel.hideButton;
        else if(t==SettingsLayout.F_POWER)FloatPanel.powerStrip=!FloatPanel.powerStrip;
        else if(t==SettingsLayout.F_CAM){int u=FloatPanel.used(shape,FloatPanel.count),k=Math.min(floatSel,u-1);   // 단속 표시 칸: this cell, or 끔 when it is already
            FloatPanel.camSlot=FloatPanel.camSlotOn(shape,FloatPanel.count,k)?-1:k==u-1?FloatSettings.CAM_LAST:k;}
        else if(t==SettingsLayout.F_MUSIC){if(shape==FloatPanel.LYRICS){floatEdit=SettingsLayout.BAR_SHEET;return;}if(shape==FloatPanel.MUSIC)return;FloatPanel.musicStrip=!FloatPanel.musicStrip;}   // 가사: the chip is its bar's value
        else if(t==SettingsLayout.F_SKIN||t==SettingsLayout.F_SKIN_DAY){if(FloatPanel.skin>=0&&!FloatPanel.round(shape))floatEdit=t==SettingsLayout.F_SKIN?SettingsLayout.SKIN_SHEET:SettingsLayout.SKIN_SHEET_DAY;return;}   // dim while 계기판 따라 is on, and for round gauges
        else if(t>=SettingsLayout.F_DN&&t<SettingsLayout.F_DN+SettingsLayout.F_DN_NAMES.length){if(FloatPanel.skin<0||FloatPanel.round(shape))return;FloatPanel.dn=t-SettingsLayout.F_DN;}   // 자동 / 낮 / 밤, dim like the looks
        else if(t==SettingsLayout.F_AUTO){if(FloatPanel.round(shape))return;if(FloatPanel.skin<0)FloatPanel.setActiveSkin(FloatPanel.skinNow());else FloatPanel.skin=FloatPanel.AUTO;}   // off keeps the look it was following, in the side in use now
        else if(t==SettingsLayout.F_FORM){floatEdit=SettingsLayout.FORM_SHEET;return;}
        else if(t==SettingsLayout.F_EDIT||t>=SettingsLayout.F_CELL&&t<SettingsLayout.F_CELL+FloatPanel.MAX_CELLS){   // open the chooser for that cell (shapes with up to 7 cells)
            int u=FloatPanel.used(shape,FloatPanel.count),k=t==SettingsLayout.F_EDIT?Math.min(floatSel,u-1):t-SettingsLayout.F_CELL;if(k>=u)return;
            floatSel=k;floatEdit=k;int cur=FloatPanel.cells[k];floatEditSig=cur>=0&&FloatPanel.available(cur,prof)?cur:-1;floatEditGraph=FloatPanel.graphs[k];
            int[] gs=FloatPanel.groups(prof);int want=FloatPanel.groupOf(FloatPanel.resolve(cur,k,prof));floatEditTab=0;for(int gt=0;gt<gs.length;gt++)if(gs[gt]==want)floatEditTab=gt;   // open on the reading's group
            return;}
        else{int g=t/10*10,i=t-g;
            if(g==SettingsLayout.F_SHAPE){if(off)FloatPanel.lastShape=i+1;else FloatPanel.shape=i+1;}
            else if(g==SettingsLayout.F_COUNT){if(!FloatPanel.fits(shape,FloatPanel.COUNTS[i]))return;FloatPanel.count=FloatPanel.COUNTS[i];floatSel=Math.min(floatSel,FloatPanel.count-1);}
            else if(g==SettingsLayout.F_CORNER){if(FloatPanel.skinNow()==0)FloatPanel.corner=i;}
            else if(g==SettingsLayout.F_COLOR){if(FloatPanel.skinNow()==0||FloatPanel.round())FloatPanel.color=i;}
            }
        FloatPanel.keepWayBack();   // 끔 + 버튼 숨김 never both: the 숨김 switch cannot be left on with the window off
        SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();saveFloat(e);e.apply();
    }
    /** The 가사 막대 sheet's tiles: CHOICES in order on the 5 x 4 grid. */
    static final int[] BAR_SLOTS=new int[FloatPanel.CHOICES.length];static{for(int i=0;i<BAR_SLOTS.length;i++)BAR_SLOTS[i]=i;}
    public static void loadFloat(android.content.SharedPreferences p){
        try{Telemetry.setTorqueUnit(p.getInt("torque_unit",0));}catch(ClassCastException e){Telemetry.setTorqueUnit(0);}   // here: the floating window (FloatService) loads only this
        try{RpmText.set(p.getInt("rpm_step",RpmText.DEFAULT));}catch(ClassCastException e){RpmText.set(RpmText.DEFAULT);}   // 설정 → RPM 숫자 단위, the floating window too
        try{int shape=p.getInt("float_shape",-1),size=p.getInt("float_size",1);
            if(shape<0){int old=p.getInt("float_style",0);shape=old==1||old==2?FloatPanel.CARD:old==3?FloatPanel.STRIP:old==4?FloatPanel.SIDE:FloatPanel.OFF;if(old==2)size=3;}   // the first test build's single choice
            FloatPanel.shape=shape>=FloatPanel.OFF&&shape<=FloatPanel.LAST_SHAPE?shape:FloatPanel.OFF;FloatPanel.size=Math.max(0,Math.min(FloatPanel.SIZES.length-1,size));
            try{FloatPanel.scale=FloatPanel.cleanScale(p.getInt("float_scale",100));}catch(ClassCastException e){FloatPanel.scale=100;}   // 배율: a bad value never takes the window down (the catch below turns it off)
            int n=p.getInt("float_count",4);FloatPanel.count=n>=1&&n<=FloatPanel.MAX_CELLS?n:4;FloatPanel.hideButton=p.getBoolean("float_hide_button",true);FloatPanel.musicStrip=p.getBoolean("float_music_strip",false);FloatPanel.powerStrip=SettingsLayout.POWER_ON&&p.getBoolean("float_power_strip",false);
            int last=p.getInt("float_last_shape",FloatPanel.CARD);FloatPanel.lastShape=last>=FloatPanel.CARD&&last<=FloatPanel.LAST_SHAPE?last:FloatPanel.CARD;
            {int ef=FloatPanel.shape==FloatPanel.OFF?FloatPanel.lastShape:FloatPanel.shape;if(!FloatPanel.fits(ef,FloatPanel.count))FloatPanel.count=FloatPanel.fitCount(ef,FloatPanel.count);}   // a count the shape takes (세로 띠 + RPM: 7)
            int cn=p.getInt("float_corner",0),co=p.getInt("float_color",0),al=p.getInt("float_alpha",1),skn=p.getInt("float_skin",FloatPanel.AUTO);
            int[] dn=p.contains("float_dn")?new int[]{p.getInt("float_dn",DayNight.NIGHT),p.getInt("float_skin_day",FloatSkin.WHITE),p.getInt("float_skin_night",0),0}
                :DayNight.firstRead(skn);   // first read after the update: 밤, the night look = the look in use (an update changes nothing)
            if(dn[3]==1){   // only then: the round gauge was skin 9 for a while; on a grid shape it is the 원형 게이지 shape now (9 is 카드 since)
                if(FloatPanel.shape>=FloatPanel.CARD&&FloatPanel.shape<=FloatPanel.SIDE)FloatPanel.shape=FloatPanel.ROUND;if(FloatPanel.lastShape<=FloatPanel.SIDE)FloatPanel.lastShape=FloatPanel.ROUND;}
            FloatPanel.dn=dn[0]>=DayNight.AUTO&&dn[0]<=DayNight.NIGHT?dn[0]:DayNight.NIGHT;
            FloatPanel.skinDay=dn[1]>=0&&dn[1]<FloatPanel.skinCount()?dn[1]:FloatSkin.WHITE;FloatPanel.skinNight=dn[2]>=0&&dn[2]<FloatPanel.skinCount()?dn[2]:0;
            FloatPanel.skin=skn<0||skn>=FloatPanel.skinCount()?FloatPanel.AUTO:0;   // -1 = 계기판 따라, 0 = the day / night looks
            FloatPanel.count=FloatPanel.fitCount(FloatPanel.shape==FloatPanel.OFF?FloatPanel.lastShape:FloatPanel.shape,FloatPanel.count);
            int scr=p.getInt("cluster_screen",ClusterPicker.OVERVIEW);FloatPanel.screen=ClusterPicker.has(scr)?scr:ClusterPicker.OVERVIEW;FloatPanel.alpha=al>=0&&al<FloatPanel.ALPHA_NAMES.length?al:1;
            FloatPanel.shiftTarget=p.getInt("shift_target",0);coldLoad(p);   // the edge flashes at 설정 → RPM's shift point
            {beepOn=p.getBoolean("shift_beep",false);SettingsLayout.floatBeep=beepOn&&p.getBoolean("float_beep",false);   // the engine tick's sounds without the dashboard view (the same fields the view reads)
             beepSound=Math.max(0,Math.min(SettingsLayout.BEEP_SOUNDS.length-1,p.getInt("shift_beep_sound",0)));beepVol=Math.max(0,Math.min(ShiftGuide.Beep.MAX_VOL,p.getInt("shift_beep_vol",70)));
             downScope=Math.max(0,Math.min(SettingsLayout.DOWN_SCOPES.length-1,p.getInt("downshift_scope",0)));shiftTarget=p.getInt("shift_target",0);
             for(int k=0;k<3;k++)downSounds[k]=Math.max(-1,Math.min(SettingsLayout.BEEP_SOUNDS.length-1,p.getInt("downshift_sound_"+(k+1),SettingsLayout.DOWN_DEFAULT[k])));
             SettingsLayout.floatSound=SettingsLayout.ENGINE_SOUND&&p.getBoolean("engine_sound",false)&&p.getBoolean("float_sound",false);   // 엔진 사운드 = 항상 (soundTick)
             soundRoute=Math.max(0,Math.min(SettingsLayout.SOUND_ROUTES.length-1,p.getInt("engine_sound_route",0)));floatSoundDirty=true;speedCalLoad(p);
             SettingsLayout.fxVol=Math.max(0,Math.min(200,p.getInt("fx_vol",70)));SpeedChime.kmh=SpeedChime.clean(p.getInt("speed_chime_kmh",0));SpeedChime.sound=Math.max(0,Math.min(SpeedChime.NAMES.length-1,p.getInt("speed_chime_sound",0)));}
            FloatPanel.corner=FloatPanel.CORNER_THEME;FloatPanel.color=FloatPanel.COLOR_THEME;   // the 모서리 / 색 rows are gone: the theme's (an earlier pick is ignored)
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
        try{LyricSync.load(p.getString(LyricSync.KEY,""));}catch(ClassCastException e){LyricSync.load("");}   // 가사 싱크 per track (owner 12-12): here too, so a phone edit takes
        try{AlbumColor.on=p.getInt("lyric_color",0)!=1;}catch(ClassCastException e){AlbumColor.on=true;}   // 음악 화면 색 (음악 화면 and the floating 가사, not the lyrics): 0 앨범 아트, 1 테마
        FloatPanel.keepWayBack();
    }
    private static void saveFloat(android.content.SharedPreferences.Editor e){
        e.putInt("float_shape",FloatPanel.shape).putInt("float_count",FloatPanel.count).putInt("float_size",FloatPanel.size).putInt("float_scale",FloatPanel.scale).putBoolean("float_hide_button",FloatPanel.hideButton).putBoolean("float_music_strip",FloatPanel.musicStrip).putBoolean("float_power_strip",FloatPanel.powerStrip).remove("float_style")
         .putInt("float_last_shape",FloatPanel.lastShape).putInt("float_corner",FloatPanel.corner).putInt("float_color",FloatPanel.color).putInt("float_alpha",FloatPanel.alpha).putInt("float_skin",FloatPanel.skin)
         .putInt("float_cam_slot",FloatPanel.camSlot).putInt("float_dn",FloatPanel.dn).putInt("float_skin_day",FloatPanel.skinDay).putInt("float_skin_night",FloatPanel.skinNight).putInt("float_lyric_bar",FloatPanel.lyricBar).putInt("float_lyric_size",FloatPanel.lyricSize);
        for(int k=0;k<FloatPanel.MAX_CELLS;k++)e.putInt("float_cell_"+k,FloatPanel.cells[k]).putInt("float_graph_"+k,FloatPanel.graphs[k]);}
    /** 기록실's store (the app's preferences): the view sets it, and the floating window when it starts without one (laps are kept from Gps). */
    public static void recordsAttach(android.content.Context c){
        final SharedPreferences rp=c.getApplicationContext().getSharedPreferences("pit_vehicle_records",0);
        Records.store(new Records.Store(){public String get(String k){return rp.getString(k,"");}
            public void put(String k,String l){rp.edit().putString(k,l).apply();}public void clear(){rp.edit().clear().apply();}});
    }
    private static final Telemetry.Sample[] FLOAT_Q=new Telemetry.Sample[Telemetry.LABELS.length];
    /** Only the signals the floating window's n cells show, in an array indexed by signal that is reused (main thread only). */
    public static Telemetry.Sample[] floatSamples(int n){long now=SystemClock.elapsedRealtime();
        if(CarEngine.fresh(now))return CarEngine.state.samples;   // 데이터 엔진 4단계: the tick's snapshot (read only), not 3 × ~15 locked reads a window tick
        VehicleProfile prof=DATA.profile();   // the boot rush (no tick yet): the cells' own signals
        for(int k=0;k<n;k++){int sig=FloatPanel.signal(k,prof);if(FloatPanel.quad(sig))for(int w=0;w<4;w++){int s=FloatPanel.quadSig(sig,w);FLOAT_Q[s]=DATA.sample(s,now);}else if(sig==FloatPanel.DCT2){FLOAT_Q[Telemetry.CLUTCH_ODD]=DATA.sample(Telemetry.CLUTCH_ODD,now);FLOAT_Q[Telemetry.CLUTCH_EVEN]=DATA.sample(Telemetry.CLUTCH_EVEN,now);}   // both clutches in one cell
            else if(sig>=0&&sig<FLOAT_Q.length)FLOAT_Q[sig]=DATA.sample(sig,now);}
        if(FloatPanel.powerStrip){FLOAT_Q[Telemetry.POWER]=DATA.sample(Telemetry.POWER,now);FLOAT_Q[Telemetry.TORQUE]=DATA.sample(Telemetry.TORQUE,now);}
        FLOAT_Q[0]=DATA.sample(0,now);FLOAT_Q[8]=DATA.sample(8,now);FLOAT_Q[Telemetry.GEAR_SELECTOR]=DATA.sample(Telemetry.GEAR_SELECTOR,now);FLOAT_Q[Telemetry.HEAD_LAMP]=DATA.sample(Telemetry.HEAD_LAMP,now);return FLOAT_Q;}   // rpm and gear: the pill, 단수 중심 and 변속등 머리 show them; the headlamp: the day/night fallback
    /** '내 앱' 계기판에서 숨김: while the dashboard is on screen it asks 내 앱 to hide its edge button (again every 20 s; 내 앱 brings
     *  it back by itself 75 s after the last ask), and to bring it back when it leaves. 내 앱 decides (its option, default off). */
    private boolean dashHideSent;private long dashHideAt;
    private void dashHide(long now){
        boolean want=resumed&&getVisibility()==VISIBLE;
        if(want&&(!dashHideSent||now-dashHideAt>=20000)){dashHideSent=true;dashHideAt=now;dashHideSend(true);}
        else if(!want&&dashHideSent){dashHideSent=false;dashHideSend(false);}
    }
    private void dashHideSend(boolean on){
        try{activity.sendBroadcast(new android.content.Intent("com.veloster.carplayhub.QUICK_ENTRY_HIDE").setPackage("com.veloster.carplayhub").putExtra("hide",on).putExtra("from","dashboard"));}
        catch(RuntimeException ignored){/* 내 앱 not installed */}
    }
    /** The floating window is up (FloatService): with 엔진 사운드 = 항상 the engine sound goes on while the dashboard is away. */
    public static volatile boolean floatUp;
    private boolean soundWanted(){return SoundYield.wanted(soundOn,resumed&&getVisibility()==VISIBLE,resumed,floatUp,SettingsLayout.floatSound,FloatPanel.shape!=FloatPanel.OFF,SystemClock.elapsedRealtime()-pausedAt);}
    private long pausedAt=-SoundYield.FLOAT_HANDOVER_MS;
    /** CarEngine's tick: starts or stops the engine sound as soundWanted says. Without the view (boot, or the view collected)
     *  the shared synth goes on its own, only with 엔진 사운드 = 항상, on the settings loadFloat read. The tick starts with the
     *  car data client, so after the boot rush (BootQuiet). */
    private static void soundTick(android.content.Context c){
        VehicleDash d=current.get();if(d!=null&&d.sound!=null){d.sound.play(d.soundWanted()?soundRoute:-1);return;}
        boolean want=floatUp&&SettingsLayout.floatSound;if(!want&&floatEngine==null)return;   // never made: nothing to stop
        if(floatEngine==null)floatEngine=EngineSound.shared(c,DATA);
        if(want&&floatSoundDirty){floatSoundDirty=false;soundPrefs(c.getSharedPreferences("pit_vehicle_ui",0),floatEngine);}
        floatEngine.play(want?soundRoute:-1);
    }
    private static EngineSound floatEngine;private static volatile boolean floatSoundDirty=true;
    /** The saved 엔진 사운드 choices onto the synth (the view's applySound, from the preferences). */
    private static void soundPrefs(SharedPreferences p,EngineSound s){
        try{int[] v=new int[SOUND_KEYS.length];for(int k=0;k<v.length;k++)v[k]=Math.max(SettingsLayout.SOUND_MIN[k],Math.min(SettingsLayout.SOUND_MAX[k],p.getInt(SOUND_KEYS[k],SettingsLayout.SOUND_DEFAULT[k])));
            int b=SettingsLayout.SOUND_VOLUME;s.volume(v[0]);s.engineMix(v[SettingsLayout.SOUND_MIX-b]);
            s.voice(Math.max(0,Math.min(EngineSynth.engines()-1,p.getInt("engine_sound_engine",0)%EngineSynth.engines())),Math.max(0,Math.min(EngineSynth.exhausts()-1,p.getInt("engine_sound_exhaust",0))));
            s.trims(v[SettingsLayout.SOUND_POP-b],v[SettingsLayout.SOUND_TURBO-b],v[SettingsLayout.SOUND_BOV-b],v[SettingsLayout.SOUND_LEAD-b]);
            s.trialFx(v[SettingsLayout.SOUND_LIMITER-b],v[SettingsLayout.SOUND_CRACK-b],v[SettingsLayout.SOUND_BUBBLE-b],v[SettingsLayout.SOUND_POP_LEN-b]);
            EngineSound.fast=p.getBoolean("engine_sound_fast",false);EngineSound.yieldMode=Math.max(0,Math.min(SettingsLayout.SOUND_YIELDS.length-1,p.getInt("engine_sound_yield",0)));
            EngineSound.boostLevel=Math.max(0,Math.min(SettingsLayout.SOUND_BOOSTS.length-1,p.getInt("engine_sound_boost",0)));}
        catch(ClassCastException e){/* the synth's defaults */}
    }
    /** The beep without a dashboard view (at boot the window starts first, and the view can be collected after its activity
     *  goes: before 2026-11-30 the 과속 차임 and 플로팅 중 변속 알림 stayed silent then). */
    private static ShiftBeep floatBeeper;
    private static ShiftBeep beeper(android.content.Context c,VehicleDash d){if(d!=null&&d.beep!=null)return d.beep;if(floatBeeper==null)floatBeeper=new ShiftBeep(c);return floatBeeper;}
    /** The engine stream a beep rides on, or null for its own track: by what plays, not by the setting (2026-12-04: with
     *  엔진 사운드 = 계기판 and the floating window up the stream is stopped, and every beep and chime went into it unheard). */
    private static EngineSound mixPath(VehicleDash d){EngineSound s=d!=null?d.sound:floatEngine;return s!=null&&s.route()==0?s:null;}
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
    public static void hscanArrived(){android.os.Handler h=engineLoop;if(!engineOn||h==null)return;long d=PACE.arrive(SystemClock.elapsedRealtime());if(d>=0)h.postDelayed(ARRIVED,d);}
    private static final Runnable MAIN=new Runnable(){public void run(){mainPending.set(false);if(!engineOn)return;long t=System.nanoTime();
        try{engineMain();}catch(Throwable e){if(mainErrors++%100==0)android.util.Log.e("VehicleDash","ENGINE main part failed ("+mainErrors+")",e);}
        long took=System.nanoTime()-t;mainNs+=took;mainMaxNs=Math.max(mainMaxNs,took);mainRuns++;}};
    /** Starts or stops the tick (main thread) and GPS with it (circuit laps, the speed calibration, 택시 areas): whoever holds the
     *  car data, dashboard or floating window. Stopping lets the engine sound go (soundTick). */
    public static void engine(android.content.Context c,boolean on){
        engineCtx=c.getApplicationContext();
        if(engineLoop==null){android.os.HandlerThread t=new android.os.HandlerThread("car-engine");t.start();engineLoop=new android.os.Handler(t.getLooper());mainLoop=new android.os.Handler(android.os.Looper.getMainLooper());}   // made at the first start: after the boot rush
        engineOn=on;engineLoop.removeCallbacks(ENGINE);engineLoop.removeCallbacks(ARRIVED);PACE.ticked(Long.MIN_VALUE/2);   // pending cleared: a stopped engine dropped its queued tick
        if(on)engineLoop.post(ENGINE);else soundTick(engineCtx);
        if(on)BtInstall.start(engineCtx);   // 폰으로 차 앱 업데이트: a result left by the last process, this APK's sha256
        if(ArtCache.shared==null)ArtCache.shared=new ArtCache(new java.io.File(engineCtx.getFilesDir(),"art"));   // album art by track
        if(CarOutlet.artSource==null)CarOutlet.artSource=new CarOutlet.ArtSource(){public byte[] jpeg(String k){return ArtworkLoader.forPhone(engineCtx,k,mediaState.snapshot(SystemClock.elapsedRealtime()));}};   // the car's art to the phone (artreq, issue #11)
        inputLog(on);outlet(on);CarBtOut.set(on);cfgWatch(engineCtx,on&&(CarOutlet.open||CarOutlet.btOpen));
        if(on&&(CarOutlet.open||CarOutlet.btOpen))mediaReceiver.start(engineCtx);else if(!on)mediaStop();   // the phone's track line
        if(on)PitRenderer.stillOn=!new java.io.File(android.os.Environment.getExternalStorageDirectory(),"i30pd_nostill").exists();   // still pages off, to compare in the car
        Gps.hold(engineCtx,ENGINE,on);
        SpeedCamReader.set(on);   // 단속 카메라 · 구간단속 from the navi's log, with the car data (not the screen)
        if(!on)TbtReader.hold(TbtReader.OUTLET,false);   // the phone's guidance (naviOut) goes with the car data
        if(on)accWatch(engineCtx);   // 주행 요약: ACC off ends the drive
        android.util.Log.i("VehicleDash","ENGINE "+(on?"start":"stop"));
    }
    // ---- 시동 끈 뒤 주행 요약 (TripSummary, owner 12-11): summed in engineMain, ended at ACC off, kept and sent to the phone ----
    static final TripSummary TRIP=new TripSummary();
    static final String ACC_ACTION="com.hkmc.intent.action.ACTION_ACC_STATUS_CHANGED",ACC_EXTRA="android.ibox.mode.EXTRA_ACC_STATUS";
    private static android.content.BroadcastReceiver accRx;
    /** The stock ACC status (sticky, from the system: 0 ACCON, 6 DELAYMODE = ACC off, 7 PRESYSTEMOFF, 255 OFF; the power
     *  goes 3 min + 6 s after 6, logs 2026-08..11; the stock BT drops the phone ~5 s after 6). Registered once, for the
     *  process's life; the kept drives go to the outlet from here too. Main thread. */
    private static void accWatch(android.content.Context c){
        if(accRx!=null)return;
        CarOutlet.trips(TripSummary.outLine(c.getSharedPreferences("trip_sum",0).getString("kept",null)));
        accRx=new android.content.BroadcastReceiver(){@Override public void onReceive(android.content.Context x,android.content.Intent i){
            Object v=i.getExtras()==null?null:i.getExtras().get(ACC_EXTRA);int st=v instanceof Number?((Number)v).intValue():-1;if(v instanceof String)try{st=Integer.parseInt((String)v);}catch(NumberFormatException e){/* not a number */}
            ObdLive.acc(st,isInitialStickyBroadcast());   // OBD waits out an ACC off and on again (12-11)
            if(isInitialStickyBroadcast())return;
            android.util.Log.i("VehicleDash","TRIP acc "+st+(TRIP.active()?" (driving)":""));
            if(st==6||st==7||st==255)tripEnd(TRIP.end(System.currentTimeMillis()),"acc off");}};
        try{c.registerReceiver(accRx,new android.content.IntentFilter(ACC_ACTION));}catch(RuntimeException e){android.util.Log.w("VehicleDash","TRIP acc: "+e);}
    }
    /** An ended drive (null: nothing driven): on top of the kept ones, and out to a phone now. */
    private static void tripEnd(String line,String why){
        if(line==null)return;
        SharedPreferences p=engineCtx.getSharedPreferences("trip_sum",0);String kept=TripSummary.keep(p.getString("kept",null),line);
        p.edit().putString("kept",kept).apply();CarOutlet.trips(TripSummary.outLine(kept));
        android.util.Log.i("VehicleDash","TRIP end ("+why+"): "+TripSummary.log(line));
    }
    /** While an outlet is up: the screen settings a second display follows (CarOutlet.config), read once and then only from
     *  the preferences' change callbacks (main thread, at a settings save), never polled. Held here: the callback is weak. */
    private static android.content.SharedPreferences.OnSharedPreferenceChangeListener cfgWatch;
    private static void cfgWatch(final android.content.Context c,boolean on){
        final SharedPreferences ui=c.getSharedPreferences("pit_vehicle_ui",0),lang=c.getSharedPreferences("ui_language",0);
        if(on==(cfgWatch!=null))return;
        if(!on){ui.unregisterOnSharedPreferenceChangeListener(cfgWatch);lang.unregisterOnSharedPreferenceChangeListener(cfgWatch);cfgWatch=null;return;}
        cfgWatch=new android.content.SharedPreferences.OnSharedPreferenceChangeListener(){public void onSharedPreferenceChanged(SharedPreferences p,String k){
            if(p==lang||CarOutlet.synced(k))CarOutlet.config(ui.getAll(),com.veloster.i18n.LanguageSettings.selection(c));}};
        ui.registerOnSharedPreferenceChangeListener(cfgWatch);lang.registerOnSharedPreferenceChangeListener(cfgWatch);
        CarOutlet.config(ui.getAll(),com.veloster.i18n.LanguageSettings.selection(c));
    }
    /** 데이터 엔진 6단계: CarOutlet on the local socket "i30pd_engine" while /sdcard/i30pd_engine_out exists (looked at when the
     *  tick starts; off by default). The Pi or a phone reads it through `adb forward tcp:7310 localabstract:i30pd_engine`. */
    private static android.net.LocalServerSocket outletServer;private static final java.util.concurrent.atomic.AtomicInteger outletClients=new java.util.concurrent.atomic.AtomicInteger();   // ++/-- from several client threads
    private static void outlet(boolean on){
        boolean want=on&&new java.io.File(android.os.Environment.getExternalStorageDirectory(),"i30pd_engine_out").exists();
        if(want==(outletServer!=null))return;
        if(!want){CarOutlet.open=false;android.net.LocalServerSocket ss=outletServer;outletServer=null;
            try{new android.net.LocalSocket().connect(new android.net.LocalSocketAddress(CarOutlet.NAME));}catch(java.io.IOException e){/* wakes accept() (close alone does not on 4.2) */}
            try{ss.close();}catch(java.io.IOException e){}android.util.Log.i("VehicleDash","ENGINE outlet off");return;}
        try{final android.net.LocalServerSocket ss=new android.net.LocalServerSocket(CarOutlet.NAME);outletServer=ss;CarOutlet.open=true;
            new Thread("car-outlet"){public void run(){
                while(CarOutlet.open){
                    try{final android.net.LocalSocket c=ss.accept();
                        if(!CarOutlet.open||outletClients.get()>=CarOutlet.MAX_CLIENTS){c.close();continue;}
                        outletClients.incrementAndGet();new Thread("car-outlet-client"){public void run(){try{CarOutlet.stream(c.getOutputStream());}catch(java.io.IOException e){/* gone */}finally{outletClients.decrementAndGet();try{c.close();}catch(java.io.IOException e){}}}}.start();}
                    catch(java.io.IOException e){if(!CarOutlet.open)return;}}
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
    private static void engineTick(){
        long t0=System.nanoTime(),now=SystemClock.elapsedRealtime();
        PACE.ticked(now);CarEngine.tick(DATA,now,shiftTarget);
        if(mainPending.compareAndSet(false,true))mainLoop.post(MAIN);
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
        long now=st.at;boolean shown=d!=null&&d.resumed&&d.getVisibility()==VISIBLE,away=d==null||!d.resumed;
        // the shift beep and the downshift sounds: the dashboard up, or away with 플로팅 중 변속 알림 (floatBeep holds only with the beep on)
        if(shown||away&&SettingsLayout.floatBeep){
            if(CarEngine.beep&&beepOn&&beeper(engineCtx,d).play(mixPath(d),beepSound,beepVol/100f)){beepsRung++;soundLog("shift beep",st,d,shown);}
            if(CarEngine.downSound>=0&&beeper(engineCtx,d).play(mixPath(d),CarEngine.downSound,beepVol/100f)){downsRung++;soundLog("downshift to "+CarEngine.downGear,st,d,shown);}}
        if(CarEngine.chimeDue&&(shown||away)&&beeper(engineCtx,d).playChime(mixPath(d),SpeedChime.sound,SettingsLayout.fxVol/100f)){CarEngine.chime.rang(now);chimesRung++;soundLog("speed chime",st,d,shown);}   // 과속 차임
        ClusterRenderer.meters(st.samples,st.profile,now);   // 택시 fare, VFD·워프 trip km, 에코 trip (데이터 엔진 3단계)
        if(CarOutlet.open||CarOutlet.btOpen){taxiOut(now);editsOut(st.samples,now);mediaOut(now);naviOut(now);}
        Wx.tick(st.samples,System.currentTimeMillis(),now);   // 날씨 · 노면 결빙: once a second, with or without a phone
        tripEnd(TRIP.feed(st.samples,now,System.currentTimeMillis()),"engine away");   // 주행 요약: the sums (nothing made per state)
        {Telemetry.Sample v=st.samples[7];BtInstall.tick(v!=null&&v.valid?v.value:Float.NaN);}   // 차 업데이트: asks at 정차 only
        soundTick(engineCtx);
        {float r=CarEngine.speedCal.ratio();int n=CarEngine.speedCal.samples();
         if(!Float.isNaN(r)&&n!=speedCalSavedN&&now-speedCalSavedAt>60000){speedCalSavedAt=now;speedCalSavedN=n;
             engineCtx.getSharedPreferences("pit_vehicle_ui",0).edit().putFloat("speed_cal_ratio",r).putInt("speed_cal_samples",n).apply();}}
        String mt=maintTick(st.samples,now);if(mt!=null&&away)maintPending=mt;
        if(shown&&(d.newsArmed||d.newsDlg!=null))d.newsTick(st.samples);   // 업데이트 내역: once after an update, the dashboard opened while stopped
        if(!away&&FloatPanel.shape!=FloatPanel.OFF)FloatPanel.track(FloatPanel.count,st.samples,st.profile,now);   // the window's peaks and line graphs go on while it is down (its own tick records them when up)
    }
    private static long naviAt=Long.MIN_VALUE/2;
    /** The outlet's guidance line for the phone's HUD pages (CarOutlet.naviLine), twice a second while a client reads; the
     *  cluster dump is read for it then too, the dashboard up or not (TbtReader.hold). Sent only when it changed. */
    static void naviOut(long now){
        if(now-naviAt<500&&now>=naviAt)return;naviAt=now;
        boolean any=CarOutlet.clients.get()>0;TbtReader.hold(TbtReader.OUTLET,any);
        if(!any)return;String l=CarOutlet.naviLine(Tbt.current(now),SpeedCam.current(now));CarOutlet.navi(l);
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
    // ---- 세컨드 디스플레이 편집 (RemoteEdits, protocol 5): the phone's 정비 and settings edits, on this thread like a tap ----
    private static long editsLineAt=Long.MIN_VALUE/2;   // /2: now-it stays positive (MIN_VALUE wrapped, and the first line waited)
    private static Telemetry.Sample[] editS;   // the tick's snapshot
    private static final RemoteEdits.Car EDIT_CAR=new RemoteEdits.Car(){
        public float speed(){Telemetry.Sample[] s=editS;Telemetry.Sample q=s==null?null:s[7];return q!=null&&q.valid?q.value:Float.NaN;}
        public float odo(){Telemetry.Sample[] s=editS;Telemetry.Sample q=s==null?null:s[Telemetry.ODOMETER];return q!=null&&q.valid&&q.value>0?q.value:Float.NaN;}
        public int today(){return MaintItems.today();}
        public long now(){return System.currentTimeMillis();}
        public MaintItems.Store store(){return maintStore;}
        public Object pref(String k){return engineCtx.getSharedPreferences("pit_vehicle_ui",0).getAll().get(k);}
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
            importFiles(engineCtx,SettingsBackup.imported(json,prefFiles(engineCtx)));android.util.Log.i("VehicleDash","settings restore from the phone");
            final VehicleDash d=current.get();if(d!=null&&d.activity!=null)d.postDelayed(new Runnable(){public void run(){d.restartApp();}},1500);}
        public void notice(String text){PitRenderer.maintBanner=text;PitRenderer.maintBannerUntil=0;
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
        if(CarOutlet.clients.get()==0){editsLineAt=Long.MIN_VALUE/2;return;}   // no phone: the 19 settings are not read every 2 s
        if(now-editsLineAt>=2000||now<editsLineAt){editsLineAt=now;CarOutlet.maint(RemoteEdits.line(EDIT_CAR,CarOutlet.SYNC));}
    }
    /** The saved speed calibration, once a process (the view and the floating window both read the settings). */
    private static void speedCalLoad(SharedPreferences p){
        CarEngine.speedCalOn=p.getBoolean("speed_cal",false);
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
        CarOutlet.media(mediaLine.next(t,t.artworkBytes!=null||t.artworkUri.length()>0||artKept,now));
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
    public static void fonts(android.content.Context a){if(LambdaCluster.FACE==null){LambdaCluster.FACE=rawFont(a,"chakra_petch_medium");LambdaCluster.FACE_BOLD=rawFont(a,"chakra_petch_bold");}}
    private static android.graphics.Typeface rawFont(android.content.Context c,String name){
        try{int id=c.getResources().getIdentifier(name,"raw",c.getPackageName());if(id==0)return null;
            java.io.File f=new java.io.File(c.getCacheDir(),name+".ttf");
            if(!f.isFile()||f.length()==0){java.io.InputStream in=c.getResources().openRawResource(id);java.io.FileOutputStream out=new java.io.FileOutputStream(f);
                try{byte[] b=new byte[8192];for(int n;(n=in.read(b))>0;)out.write(b,0,n);}finally{in.close();out.close();}}
            return android.graphics.Typeface.createFromFile(f);
        }catch(Throwable e){android.util.Log.w("VehicleDash","font "+name+": "+e);return null;}
    }
    /** The navigation's next turn is read (a dump of the cluster service every 1.5 s) only while the dashboard shows:
     *  behind (돌아가기, the home key) nobody draws it, and the view stays attached for the whole drive. */
    @Override protected void onWindowVisibilityChanged(int v){super.onWindowVisibilityChanged(v);TbtReader.hold(TbtReader.VIEW,v==VISIBLE);}
    protected void onAttachedToWindow() { super.onAttachedToWindow(); introStart=0; artwork.open();mediaReceiver.start(activity);TbtReader.hold(TbtReader.VIEW,true); post(this); }
    protected void onDetachedFromWindow() { RevPreview.held=false;sound.play(-1);removeCallbacks(this);removeCallbacks(editHold);removeCallbacks(tileHold);removeCallbacks(clusterHold);removeCallbacks(clockHold);removeCallbacks(lapHold);removeCallbacks(ecoHold);removeCallbacks(powerHold);EcoCluster.holding=false;dismissList();touching=false;gaugeEditor.dismiss();graphEditor.dismiss();tilePicker.dismiss();mediaStop();artwork.close();TbtReader.hold(TbtReader.VIEW,false);super.onDetachedFromWindow(); }
    private boolean pickerSynced;
    public void run() {
        long delay=100;
        if(picker!=pickerSynced){pickerSynced=picker;syncOverlay();}   // every path that opens or closes the list / settings
        long tick=SystemClock.elapsedRealtime();
        if(resumed&&!standalone&&tick-lastPolicyCheck>=1000){lastPolicyCheck=tick;int status=RegulationState.read(activity);if(status>=0)policy(status==1,"service");}
        tryRequestedEntry();
        dashHide(tick);
        {int ck=EcoCluster.clink;if(ck!=0){EcoCluster.clink=0;   // a coin reaches the road on the 에코 screen (negative: its bounce)
            if(EcoCluster.coinSound&&EcoCluster.coins&&resumed&&getVisibility()==VISIBLE&&renderer.ecoShown()&&!picker)beep.playCoin(mixPath(this),Math.abs(ck),SettingsLayout.fxVol/100f*EcoCluster.clinkGain);}}
        {int ck=CassetteCluster.cue;if(ck!=0){CassetteCluster.cue=0;   // a key of the 카세트 screen: latched, released or tapped
            if(CassetteCluster.clickSound&&resumed&&getVisibility()==VISIBLE&&!picker)beep.playCassette(mixPath(this),ck,SettingsLayout.fxVol/100f);}}
        if(getVisibility()==VISIBLE) {
            long now=SystemClock.elapsedRealtime();
            if(!behindHidden()){blankDrawn=false;invalidate();}
            else if(!blankDrawn)invalidate();   // once: an empty page under 내 차, then no more frames of it (CarEngine counts on)
            // the screen list and the settings stand still over a still page (settingsBackdrop): a touch redraws at once, a dragged
            // row has its own tick; 1 a second keeps the clock and the status rows. Previews being made go at 10 a second.
            if(picker)delay=renderer.previewsPending()?100:1000;
            else if(graphs)delay=250;
            else if(symmetric&&page==PitRenderer.PAGE_PERFORMANCE&&lap.state()==LapTimer.RUNNING)delay=33;
            else if(symmetric&&page==PitRenderer.PAGE_ECO)delay=EcoCluster.animating||EcoCluster.holding?40:250;   // 25 frames a second while anything moves; still: 4
            else if(symmetric&&page==ClusterPicker.page(ClusterPicker.MAINT))delay=250;   // 정비: rows worked out once a second, nothing moves (a tap redraws at once)
            else if(symmetric&&page==PitRenderer.PAGE_RECORDS)delay=100;   // the live run timer shows tenths; nothing else moves
            else if(symmetric&&page==ClusterPicker.page(ClusterPicker.MUSIC))delay=renderer.musicMoving()?pace(50):200;   // 음악: the bar, the lyric line and a small drive strip, 5 a second; a crossfade and the title sliding in at the race pages' pace
            else if(symmetric&&page>=PitRenderer.PAGE_RACE)delay=pace(50);  // shift blink, upshift pop, live run timers
            else if(!(cluster&&media&&!gauges) && mediaState.snapshot(now).notice)delay=16;
            else delay=pace(100);   // the tab pages: needles and bars
            if(introStart>0&&now-introStart<1500)delay=Math.min(delay,33);   // smooth the welcome sweep
            if(header.flinging())delay=16;   // a flicked tab strip coasts
            if(behindHidden()&&carPage.menuShown()){   // 내 차 shows the header strip over its 3D view: its bitmap, repainted only when it changes
                header.step(SystemClock.uptimeMillis());   // onDraw (which steps it) is not run under 내 차
                renderer.setGaugeLayout(gauges?gaugeLayout:null);renderer.setGraphLayout(graphs?graphLayout:null);renderer.setSymmetric(symmetric);renderer.setPage(page);   // nor its setters: the lit tab is 내 차's
                renderer.setPicker(picker,editing,hidden);renderer.setOrder(order,settingsScroll);renderer.setFav(fav);
                carPage.setStrip(renderer.headerStrip(getWidth(),getHeight(),cluster,now),renderer.headVersion());
                delay=header.flinging()||touching?16:Math.min(delay,250);   // a finger scrolling the tabs: follow it
            }
            float re=DATA.dpfRegenEnd();
            if(Float.compare(re,regenEnd)!=0){regenEnd=re;activity.getSharedPreferences("pit_vehicle_ui",0).edit().putFloat("dpf_regen_end_odo",re).apply();}
            // every 5 s the short line; the per-signal dump (about 3 KB) once a minute: at 5 s it filled the head unit's small
            // log buffer in seconds and pushed the OBD probe rounds out of a diagnostic record (a diesel PD, 2026-11-06)
            if(now-lastDiagnostic>=5000) { lastDiagnostic=now;boolean full=now-lastFullDiagnostic>=60000;if(full)lastFullDiagnostic=now;
                android.util.Log.i("VehicleDash",(full?DATA.diagnostics(now):"status")+drawStats()+DATA.boostFit()+DATA.egt()+ObdLive.summary());
                traceCheck(now); }
        }
        if(getWindowVisibility()!=VISIBLE)delay=Math.max(delay,1000);   // behind: no frame is drawn, the status line and the saves go on
        postDelayed(this,CarEngine.afterFrame(delay,lastFrameMs));   // a stalled frame: wait it out before the next
    }
    /** Under 내 차 the page is not drawn (one empty frame, then none): it kept its own frame rate under the 3D view (the RPM
     *  page 20 a second in the car logs, 2026-11-28 / 30), which the head unit's one GPU played back and the compositor
     *  blended for every frame. `setprop debug.car3d.behind 1` brings that back (CarProbe), to compare in the car. */
    private boolean behindHidden(){return screen==ClusterPicker.CAR3D&&carPage!=null&&!picker&&!com.veloster.car3d.CarProbe.behind;}
    private boolean blankDrawn;
    protected void onDraw(Canvas c) {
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
        Telemetry.Sample ms=DATA.sample(Telemetry.DRIVE_MODE,now);int mode=ms.valid?(int)ms.value:-1;
        themePreview=picker&&editing&&settingsCat==SettingsLayout.THEME&&pickSlot<0&&Theme.modeThemeOn?Theme.tab(themeTab):null;
        if(!fadeCapture)modeLook(ms);
        if(mode!=lastMode){
            if(modeScreen&&!picker){int[] st=ClusterPicker.onMode(lastMode,mode,screen,modeBack,hidden,modeTargets);modeBack=st[1];if(st[0]!=screen){screen=st[0];showCluster();}}
            lastMode=mode;
        }
        if(!fadeCapture)fade.look(getWidth(),getHeight(),false,now,fadeOld);   // 테마 or 모드 색 changed: the old look fades out (Crossfade)
        renderer.setPicker(picker,editing,hidden);renderer.setOrder(order,settingsScroll);renderer.setFav(fav);renderer.setScreenDrag(dragRow,dragY);
        renderer.setModeOptions(modeColor,modeScreen);
        if(picker&&editing){renderer.setFloatEdit(floatEdit,floatSel,floatEditSig,floatEditGraph,floatEditTab);renderer.setSettings(settingsCat,LanguageSettings.selection(activity),pickSlot,modeTargets);renderer.setSound(soundOn,soundRoute,soundEngine,soundExhaust,soundVals);renderer.setBeep(beepOn,beepSound,beepVol,downSounds,downScope);renderer.shiftSet=shiftTarget!=0;renderer.redSet=redline!=0;
            if(settingsCat==SettingsLayout.FONT&&pickSlot<0){if(fontSnap==null&&!fontBusy&&!fontTried)fontScan();renderer.setFonts(fontView());}
            if(settingsCat==SettingsLayout.DIAG&&SystemClock.elapsedRealtime()-usbReadAt>2000)usbRefresh();
            if(settingsCat==SettingsLayout.NAVI&&pickSlot<0)naviRefresh(false);}   // the port can change under us (Factory Test, '내 앱')
        renderer.setLap(lap);
        renderer.setOverviewLayout(overviewLayout);
        long drawStart=System.nanoTime();
        renderer.draw(c,getWidth(),getHeight(),cluster,DATA,now,shiftTarget,media,track);
        long took=System.nanoTime()-drawStart;drawNs+=took;drawMaxNs=Math.max(drawMaxNs,took);drawFrames++;lastFrameMs=took/1e6f;drawCost+=(lastFrameMs-drawCost)*.1f;
        if(introStart==0)introStart=now;
        long introEl=now-introStart;
        if(introEl<1500)renderer.drawIntro(c,introEl/1500f);
        if(!fadeCapture&&fade.draw(c,now))postInvalidateOnAnimation();
    }
    /** A colour change fades (Crossfade.look): this frame in the old colours, once into the one bitmap, then 0.5 s over the new. */
    private final Crossfade fade=new Crossfade();private boolean fadeCapture;
    private final Crossfade.Old fadeOld=new Crossfade.Old(){public void draw(Canvas bc){fadeCapture=true;try{onDraw(bc);}finally{fadeCapture=false;}}};
    /** 모드 색: the drive mode's accent over the theme, from the one sample (the dashboard's frame, the floating window's tick). */
    public static void modeLook(Telemetry.Sample s){int m=s!=null&&s.valid?(int)s.value:-1;Theme.mode(modeColor?m:-1);Theme p=themePreview;Theme.show(p!=null?p:Theme.forMode(m));}   // 모드 테마: the mode's theme (Crossfade fades it in)
    public static void modeLook(Telemetry.Sample[] q){modeLook(q!=null&&q.length>Telemetry.DRIVE_MODE?q[Telemetry.DRIVE_MODE]:null);}
    private void requestMedia(int command){if(!blocked)mediaKey(activity,command,activity);}
    /** A media key (-1 previous, 1 next, 2 play, 3 pause, 4 stop, 5 mute, 0 play/pause toggle) to the source shown, off the
     *  main thread, one at a time: the dashboard's keys, and the phone's 음악 keys (mediaOut, issue #11, no toast on the car). */
    private static void mediaKey(final android.content.Context ctx,final int command,final Activity toastOn){
        if(ctx==null||!mediaPending.compareAndSet(false,true))return;
        final MediaState.Snapshot displayed=mediaState.snapshot(SystemClock.elapsedRealtime());
        final int displayedMode=MediaState.modeForSource(displayed.source);
        new Thread(new Runnable(){public void run(){
            String error=null;
            try{boolean ok=command==1||command==-1?MediaControl.step(ctx,command>0,displayedMode)   // next / previous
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
                if(message!=null&&toastOn!=null&&!toastOn.isFinishing())Toast.makeText(toastOn,message,Toast.LENGTH_SHORT).show();
            }});
        }},"NMode-track-control").start();
    }
    // ---- 정비 (screen 30): records in pit_vehicle_ui behind maint_* keys (the settings backup carries them), usage counted
    // from this loop and the floating window's (MaintLog counts a drive once), a reminder once per start.
    private static volatile MaintItems.Store maintStore;
    private static SharedPreferences.OnSharedPreferenceChangeListener syncStamp;   // held: the callback is weak
    private static int maintCheckedStarts=-1;
    public static void maintAttach(android.content.Context c){
        if(maintStore!=null)return;
        final SharedPreferences p=c.getApplicationContext().getSharedPreferences("pit_vehicle_ui",0);
        maintStore=new MaintItems.Store(){public String get(String k){return p.getString(k,"");}public void put(String k,String v){p.edit().putString(k,v).apply();}};
        MaintenanceCluster.store=maintStore;MaintLog.attach(maintStore);
        final SharedPreferences at=c.getApplicationContext().getSharedPreferences(SYNC_AT,0);
        syncStamp=new SharedPreferences.OnSharedPreferenceChangeListener(){public void onSharedPreferenceChanged(SharedPreferences q,String k){
            if(!applyingRemote&&CarOutlet.synced(k))at.edit().putLong(k,System.currentTimeMillis()).putString("v:"+k,String.valueOf(q.getAll().get(k))).apply();}};   // the later edit wins (RemoteEdits): the car's own changes are stamped too
        p.registerOnSharedPreferenceChangeListener(syncStamp);
        String n=at.getString(NOTICE,null);if(n!=null){PitRenderer.maintBanner=n;PitRenderer.maintBannerUntil=0;at.edit().remove(NOTICE).apply();}
        if(SettingsLayout.POWER_ON){PowerStore.load(p);powerPrefs=p;CarOutlet.power(PowerCurve.shared().encode());   // 정식: no learning, a saved curve is left alone
            VirtualDyno.Saved sv=VirtualDyno.saved();synchronized(sv){if(sv.list.isEmpty())sv.decode(p.getString(DYNO_KEY,"1|0|"));}dynoLoad(p);CarOutlet.dyno(sv.encode());
            VirtualDyno.changed=new Runnable(){public void run(){dynoSaved();}};}
        FuelCheck.shared().decode(maintStore.get(FuelCheck.KEY));
    }
    // ---- 출력·토크: the learning runs on CarEngine's tick (the screen, the race page's line and the floating strip read the one PowerCurve) ----
    private static int powerSent;private static long powerSentAt=Long.MIN_VALUE/2;
    private static volatile SharedPreferences powerPrefs;private static long powerAt=Long.MIN_VALUE/2;   // /2: now-powerAt stays positive (MIN_VALUE wrapped: <25 held for ever, the learning never ran)
    private static float pv(Telemetry.Sample[] s,int i){Telemetry.Sample q=s[i];return q!=null&&q.valid?q.value:Float.NaN;}   // the tick's snapshot
    private static void powerTick(Telemetry.Sample[] s,long now){
        SharedPreferences p=powerPrefs;if(p==null||now>=powerAt&&now-powerAt<25)return;powerAt=now;
        PowerCluster.learn(pv(s,0),pv(s,Telemetry.TORQUE),pv(s,Telemetry.POWER),pv(s,9),pv(s,Telemetry.ENGINE_LOAD),pv(s,7),now);
        dynoTick(s,now,p);
        PowerStore.maybeSave(p,now);
        PowerCurve c=PowerCurve.shared();int v=c.version*31+c.bestVersion*7+c.confVersion;
        if(CarOutlet.clients.get()==0)powerSent=0;   // no phone: not encoded; the next one gets it at once
        else if(v!=powerSent&&now-powerSentAt>=10000){powerSent=v;powerSentAt=now;CarOutlet.power(c.encode());}   // to the phone, at most every 10 s
    }
    // ---- 휠 다이노 (VirtualDyno): fed on the same tick; a result is saved at once (one in minutes at most) ----
    static final String DYNO_KEY="dyno_results";
    private static final VirtualDyno dyno=new VirtualDyno();
    private static void dynoTick(Telemetry.Sample[] s,long now,SharedPreferences p){
        Telemetry.Sample v=s[7];long at=v.valid&&v.ageMs<1000?now-v.ageMs:now;   // the speed's own arrival: hscan comes in bursts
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
    static void powerClear(){SharedPreferences p=powerPrefs;if(p!=null)PowerStore.clear(p);else PowerCurve.shared().reset();}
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
        if(lv.valid&&lv.ageMs<1000&&now-fuelLevelAt>=10000){fuelLevelAt=now;int n=f.refuels.size();long last=n==0?0:f.refuels.get(n-1).wall;
            f.level(lv.value,System.currentTimeMillis(),pv(s,Telemetry.ODOMETER));
            int m=f.refuels.size();if(m>0&&f.refuels.get(m-1).wall!=last){refuel=true;FuelCheck.Refuel r=f.refuels.get(m-1);MaintenanceCluster.stale=true;
                android.util.Log.i("VehicleDash",String.format(java.util.Locale.US,"FUEL refuel %.0f%%->%.0f%% %.1f L odo %.0f",r.from,r.to,r.litres,r.odo));}}
        Telemetry.Sample sp=s[Telemetry.SPARK];
        if(sp.valid&&sp.ageMs<300)f.spark(sp.value,pv(s,0),pv(s,Telemetry.ENGINE_LOAD),pv(s,2),pv(s,Telemetry.INTAKE));
        if(f.version()!=fuelSaved&&(refuel||now-fuelSavedAt>=60000||now<fuelSavedAt)){fuelSavedAt=now;fuelSaved=f.version();st.put(FuelCheck.KEY,f.encode());}
    }
    private static String maintTick(Telemetry.Sample[] s,long now){
        powerTick(s,now);
        MaintItems.Store st=maintStore;if(st==null)return null;
        if(maintLastTick!=Long.MIN_VALUE&&now>=maintLastTick&&now-maintLastTick<250)return null;   // MaintLog keeps 200 ms anyway: no snapshot per frame
        maintLastTick=now;MaintLog.tick(s,now,System.currentTimeMillis());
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
        PitRenderer.maintBanner=text;PitRenderer.maintBannerUntil=0;   // 0 = not shown yet: PitRenderer starts the 6 s on the first frame it can be seen
        android.util.Log.i("VehicleDash","Maintenance reminder: "+due);
        return text;
    }
    /** The last trouble-code read's count (DtcDialog), for 정비's 상태 tab. */
    static void maintDtc(int count){MaintItems.Store st=maintStore;if(st==null)return;st.put("maint_dtc_count",String.valueOf(count));st.put("maint_dtc_date",String.valueOf(MaintItems.today()));}
    /** Opens a screen from outside (the floating window's reminder): DashboardActivity's intent extra "screen". */
    // --- 설정 → 내비 (from upstream 76f968f 9d73c74 32729a1 0e8a0be; our settings rows) ---
    /** The navigation's OSDs on the dashboard (NaviOsd, needs the patched navigation) and the turn card (NaviHud, from the
     *  cluster dump: no patch needed; over 내 차 and 네온 드라이브 only, the other pages have the header chip). Off, or the dashboard away: the stock OSD. */
    public static volatile boolean naviOsd,naviHud;
    /** 설정 → 내비 → 앞길 지도 / 제한속도 · 카메라: parts of the 안내 카드 (NaviHud), both on by default (patch v2 data only). */
    public static volatile boolean naviMini=true,naviSafety=true;   // both off until the owner switches them on (설정 → 내비)
    /** An index into SettingsLayout.NAVI_ALPHAS. */
    public static volatile int naviAlpha;
    public static int naviAlphaValue(){return SettingsLayout.NAVI_ALPHAS[Math.max(0,Math.min(SettingsLayout.NAVI_ALPHAS.length-1,naviAlpha))];}
    /** The screen on show (ClusterPicker number), -1 when the dashboard is away: the overlays take its look (OsdSkin). */
    public static int shownScreen(){VehicleDash d=current.get();return d==null||!d.resumed||d.getVisibility()!=VISIBLE?-1:d.screen;}
    /** 설정 is open: the turn card steps aside. */
    public static boolean settingsOpen(){VehicleDash d=current.get();return d!=null&&d.picker&&d.editing;}
    private long naviReadAt;private boolean naviWasBusy;private int naviState=-1,naviVersion;
    /** The pane's state: the service's progress every half second (shared preferences), the patch state (a hash of the
     *  factory odex) only when the pane opens and when an install or removal ends. */
    private void naviRefresh(boolean full){
        long now=SystemClock.elapsedRealtime();if(!full&&now-naviReadAt<500)return;naviReadAt=now;
        PitRenderer.NaviView n=renderer.navi;
        try{boolean busy=com.veloster.navipatch.NaviPatchService.busy(activity);
            if(full||naviState<0||naviWasBusy&&!busy){com.veloster.navipatch.NaviPatchStatus p=com.veloster.navipatch.NaviPatchStatus.read(activity);naviState=p.state;naviVersion=p.version;}
            naviWasBusy=busy;n.busy=busy;n.error=com.veloster.navipatch.NaviPatchService.failed(activity);n.percent=com.veloster.navipatch.NaviPatchService.percent(activity);
            n.step=com.veloster.navipatch.NaviPatchService.step(activity);n.detail=com.veloster.navipatch.NaviPatchService.detail(activity);}
        catch(RuntimeException e){android.util.Log.w("VehicleDash","navi patch state: "+e);}
        n.state=Math.max(0,naviState);n.version=naviVersion;n.latest=com.veloster.navipatch.NaviPatcher.VERSION;n.osd=naviOsd;n.hud=naviHud;n.mini=naviMini;n.safety=naviSafety;n.alpha=naviAlpha;n.driving=driving();
    }
    /** Moving (speed above 3 km/h): no navigation patch install or removal then. */
    private boolean driving(){Telemetry.Sample sp=DATA.sample(7,SystemClock.elapsedRealtime());return sp.valid&&sp.value>3;}
    private void naviTap(int i,float x,SharedPreferences.Editor e){
        if(i==SettingsLayout.NAVI_TBT){PitRenderer.tbtBand=!PitRenderer.tbtBand;e.putBoolean("tbt_band",PitRenderer.tbtBand);}   // from 화면 옵션 (12-10), same key
        else if(i==SettingsLayout.NAVI_OSD){naviOsd=!naviOsd;e.putBoolean("navi_osd",naviOsd);}
        else if(i==SettingsLayout.NAVI_HUD){naviHud=!naviHud;e.putBoolean("navi_hud",naviHud);}
        else if(i==SettingsLayout.NAVI_MINI){naviMini=!naviMini;e.putBoolean("navi_mini",naviMini);}
        else if(i==SettingsLayout.NAVI_SAFETY){naviSafety=!naviSafety;e.putBoolean("navi_safety",naviSafety);}
        else if(i==SettingsLayout.NAVI_ALPHA){int sg=segTap(x,SettingsLayout.NAVI_ALPHAS.length);naviAlpha=sg>=0?sg:(naviAlpha+1)%SettingsLayout.NAVI_ALPHAS.length;e.putInt("navi_alpha",naviAlpha);}
        else if(i==SettingsLayout.NAVI_INSTALL||i==SettingsLayout.NAVI_REMOVE){
            final boolean install=i==SettingsLayout.NAVI_INSTALL;PitRenderer.NaviView n=renderer.navi;
            if(n.busy){Toast.makeText(activity,UiText.t("내비 패치 작업 중"),Toast.LENGTH_SHORT).show();return;}
            if(install&&driving()){Toast.makeText(activity,UiText.t("주행 중 설치 불가"),Toast.LENGTH_SHORT).show();return;}
            if(install&&n.state==com.veloster.navipatch.NaviPatchStatus.NO_NAVI){Toast.makeText(activity,UiText.t("순정 내비 없음"),Toast.LENGTH_SHORT).show();return;}
            if(!install&&n.state!=com.veloster.navipatch.NaviPatchStatus.PATCHED&&n.state!=com.veloster.navipatch.NaviPatchStatus.OUTDATED&&n.state!=com.veloster.navipatch.NaviPatchStatus.FACTORY_CHANGED){Toast.makeText(activity,UiText.t("이미 순정 내비"),Toast.LENGTH_SHORT).show();return;}
            if(install){naviInstallAsk();return;}
            new android.app.AlertDialog.Builder(activity).setTitle(UiText.t("순정 내비로 되돌리기"))
                .setMessage(UiText.t("· 내비 패치만 지움 · 순정 내비로\n· 내비 데이터 백업 뒤 그대로 둠\n· 내비 잠시 재시작\n· 끝나면 내비 패치 줄에 결과\n· 다시 쓰려면 [패치 설치]"))
                .setPositiveButton(UiText.t("되돌리기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int w){
                    com.veloster.navipatch.NaviPatchService.start(activity,false);naviRefresh(true);invalidate();}})
                .setNegativeButton(UiText.t("취소"),null).show();
        }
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
            +"\n"+UiText.t("되돌리기\n· 설정 → 내비 → [원래대로] · 내비 데이터 그대로"));
        scroll.addView(msg);box.addView(scroll,new android.widget.LinearLayout.LayoutParams(-1,0,1));
        final android.widget.TextView red=new android.widget.TextView(activity);red.setTextSize(18);red.setTextColor(0xffffffff);red.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        red.setGravity(Gravity.CENTER);red.setBackgroundColor(0xffc62828);red.setText(UiText.t("3초 누르면 설치 · 떼면 취소"));
        android.widget.LinearLayout.LayoutParams rp=new android.widget.LinearLayout.LayoutParams(-1,60);rp.topMargin=6;box.addView(red,rp);
        final android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(activity).setTitle(UiText.t("순정 내비 패치 설치")).setView(box).setNegativeButton(UiText.t("취소"),null).create();
        final long[] down={0};
        final Runnable count=new Runnable(){public void run(){
            if(down[0]==0)return;
            long left=NAVI_HOLD_MS-(SystemClock.elapsedRealtime()-down[0]);
            if(left<=0){down[0]=0;dialog.dismiss();
                if(driving()){Toast.makeText(activity,UiText.t("주행 중 설치 불가"),Toast.LENGTH_SHORT).show();return;}
                com.veloster.navipatch.NaviPatchService.start(activity,true);naviRefresh(true);invalidate();return;}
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
    }
    private void selectTab(int id){
        int s=header.screenAt(id);   // a tap on a tab shows that screen; a long press on the strip opens the list
        if(s<0)return;
        screen=s;showCluster();invalidate();
    }
    private boolean overviewCovered(float y){return y>=347&&mediaState.snapshot(SystemClock.elapsedRealtime()).notice;}
    public boolean onTouchEvent(MotionEvent event) {
        float x=event.getX()*800/getWidth(), y=event.getY()*480/getHeight();
        if(neonPage!=null&&neonPage.view().getParent()!=null)neonPage.keepBar();   // a touch here came through 네온 드라이브's header gap
        if(carPage!=null&&carPage.view().getParent()!=null)carPage.keepMenu();   // ... or 내 차's header strip
        if(event.getAction()==MotionEvent.ACTION_DOWN) {
            removeCallbacks(editHold);removeCallbacks(tileHold);removeCallbacks(clusterHold);removeCallbacks(clockHold);removeCallbacks(lapHold);removeCallbacks(ecoHold);removeCallbacks(powerHold);EcoCluster.holding=false;touching=true;downX=x;downY=y;lastMoveY=y;header.down(x,y);
            if(!blocked&&!picker&&header.onStrip(x,y))postDelayed(clusterHold,600);
            if(!blocked&&HeaderClock.hit(x,y))postDelayed(clockHold,600);
            gripRow=-1;dragRow=-1;sliderDrag=-1;removeCallbacks(dragTick);
            if(picker&&editing&&pickSlot<0&&SettingsLayout.spick<0&&floatEdit<0&&settingsCat==SettingsLayout.SOUND&&SettingsLayout.ENGINE_SOUND&&soundOn
                &&SettingsLayout.row(SettingsLayout.SOUND,SettingsLayout.item(SettingsLayout.SOUND,x,y,SettingsLayout.rowScroll(SettingsLayout.SOUND)?settingsScroll:0))==SettingsLayout.SOUND_REV){RevPreview.held=true;invalidate();}   // REV 미리 듣기: held while the finger is down
            if(picker&&editing&&pickSlot<0&&floatEdit<0&&settingsCat==SettingsLayout.SCREENS&&SettingsLayout.onGrip(x)){gripRow=SettingsLayout.screenRow(y,settingsScroll);
                if(gripRow>=0&&ClusterPicker.rows(order,hidden,fav)[gripRow]==ClusterPicker.OFF)gripRow=-1;}   // the 미사용 line stays put
            if(picker&&editing&&pickSlot<0&&floatEdit<0&&settingsCat==SettingsLayout.FLOAT)for(int t:new int[]{SettingsLayout.F_SIZE,SettingsLayout.F_SCALE,SettingsLayout.F_ALPHA}){float[] b=SettingsLayout.floatBox(t);
                if(x>=b[0]&&x<=b[2]&&y>=b[1]&&y<=b[3])sliderDrag=t;}
            removeCallbacks(lapHold);removeCallbacks(ecoHold);removeCallbacks(powerHold);EcoCluster.holding=false;lapHeld=false;if(!blocked&&!picker&&onLap(x,y))postDelayed(lapHold,700);
            if(!blocked&&!picker&&renderer.powerShown()&&PowerCluster.onBody(y))postDelayed(powerHold,1000);
            overviewDown=!cluster&&!gauges&&!graphs&&!symmetric&&!blocked&&!overviewCovered(y)?overviewLayout.hit(x,y):-1;
            removeCallbacks(peakHold);if(!picker&&overviewDown==Telemetry.POWER)postDelayed(peakHold,600);
            if(!blocked&&!picker&&((gauges&&gaugeEditor.hit(x,y)>=0)||(graphs&&graphLayout.hit(x,y)>=0)))postDelayed(editHold,600);   // not under the screen list
            if(!blocked&&!picker&&tileLayout()>=0&&Tiles.hit(tileLayout(),x,y)>=0)postDelayed(tileHold,600);
            if(!blocked&&!picker&&renderer.ecoShown()&&EcoCluster.onFare(x,y)){EcoCluster.holding=true;postDelayed(ecoHold,1000);}
            removeCallbacks(musicHold);musicHeld=false;musicDir=!blocked&&!picker&&symmetric?renderer.musicHoldDir(x,y):0;if(musicDir!=0)postDelayed(musicHold,450);
            return true;
        }
        if(event.getAction()==MotionEvent.ACTION_MOVE&&gripRow>=0){   // a row held by its grip: drag it once the finger has moved
            if(dragRow<0&&Math.abs(y-downY)>=16){dragRow=gripRow;touching=false;postDelayed(dragTick,30);}
            if(dragRow>=0){dragY=y;invalidate();}
            return true;
        }
        if(event.getAction()==MotionEvent.ACTION_MOVE&&sliderDrag>=0){int was=FloatPanel.size*1000+FloatPanel.scale*10+FloatPanel.alpha;setSlider(sliderDrag,x);
            touching=false;if(FloatPanel.size*1000+FloatPanel.scale*10+FloatPanel.alpha!=was)invalidate();return true;}
        if(event.getAction()==MotionEvent.ACTION_MOVE&&picker&&editing&&pickSlot<0&&SettingsLayout.spick<0&&SettingsLayout.scrolls(settingsCat)&&downX>=SettingsLayout.PANE_L-6&&downY>=SettingsLayout.TOP&&downY<=SettingsLayout.BOTTOM){
            settingsScroll=Math.max(0,Math.min(SettingsLayout.maxPaneScroll(settingsCat),settingsScroll-(y-lastMoveY)));lastMoveY=y;
            if(Math.abs(y-downY)>=10)touching=false;   // a drag that scrolls is not a tap
            invalidate();return true;
        }
        if(event.getAction()==MotionEvent.ACTION_MOVE&&header.move(x,y,event.getEventTime())){touching=false;removeCallbacks(editHold);removeCallbacks(tileHold);removeCallbacks(clusterHold);removeCallbacks(clockHold);removeCallbacks(lapHold);removeCallbacks(ecoHold);removeCallbacks(powerHold);EcoCluster.holding=false;invalidate();return true;}
        if(event.getAction()==MotionEvent.ACTION_MOVE){if(Math.abs(x-downX)>=16||Math.abs(y-downY)>=16){touching=false;removeCallbacks(editHold);removeCallbacks(tileHold);removeCallbacks(clusterHold);removeCallbacks(clockHold);removeCallbacks(lapHold);removeCallbacks(ecoHold);removeCallbacks(powerHold);EcoCluster.holding=false;}return true;}
        if(event.getAction()==MotionEvent.ACTION_UP||event.getAction()==MotionEvent.ACTION_CANCEL){if(RevPreview.held){RevPreview.held=false;invalidate();}removeCallbacks(musicHold);musicDir=0;}
        if(event.getAction()==MotionEvent.ACTION_CANCEL) { touching=false;gripRow=-1;dragRow=-1;sliderDrag=-1;removeCallbacks(dragTick);removeCallbacks(editHold);removeCallbacks(tileHold);removeCallbacks(clusterHold);removeCallbacks(clockHold);removeCallbacks(lapHold);removeCallbacks(ecoHold);removeCallbacks(powerHold);EcoCluster.holding=false;header.up();return true; }
        if(event.getAction()!=MotionEvent.ACTION_UP)return true;
        removeCallbacks(editHold);removeCallbacks(tileHold);removeCallbacks(clusterHold);removeCallbacks(clockHold);removeCallbacks(lapHold);removeCallbacks(ecoHold);removeCallbacks(powerHold);EcoCluster.holding=false;
        if(header.up(event.getEventTime())){touching=false;return true;}   // a strip scroll is never a tap
        boolean tap=touching && Math.abs(x-downX)<16 && Math.abs(y-downY)<16;
        touching=false;
        if(musicHeld){musicHeld=false;invalidate();return true;}   // 가사 싱크 held: its steps are done
        if(tap&&!blocked&&!picker&&PitRenderer.maintBanner!=null&&SystemClock.elapsedRealtime()<PitRenderer.maintBannerUntil&&y>=PitRenderer.BANNER_T&&y<=PitRenderer.BANNER_B&&downY>=PitRenderer.BANNER_T&&downY<=PitRenderer.BANNER_B){   // the 정비 reminder opens 정비
            PitRenderer.maintBannerUntil=0;PitRenderer.maintBanner=null;screen=ClusterPicker.MAINT;showCluster();invalidate();return true;}
        if(tap&&!blocked&&HeaderTabs.list(x,y)&&HeaderTabs.list(downX,downY)){   // the list of every screen, again to close it (from the settings: they close)
            boolean open=!(picker&&!editing);if(picker&&editing)closeSettingsNow();
            picker=open;editing=false;if(open)showCluster();invalidate();return true;
        }
        if(tap&&!blocked&&HeaderTabs.gear(x,y)&&HeaderTabs.gear(downX,downY)){   // gear: the settings, again to close them
            if(picker&&editing){closeSettingsNow();return true;}   // as 완료 does: an open chooser and the font previews go with it
            picker=true;editing=true;showCluster();invalidate();return true;
        }
        if(picker&&editing){   // settings: a category on the left opens its choices (완료 closes); a choice applies at once
            if(dragRow>=0){   // a dragged 화면 row lands where the finger is
                int to=SettingsLayout.dropRow(y,settingsScroll);
                if(to!=dragRow){int[] r=ClusterPicker.moveRow(order,hidden,fav,dragRow,to);order=ClusterPicker.orderOf(r);fav=ClusterPicker.favOf(r);hidden=ClusterPicker.hiddenOf(r);   // a screen (across the 미사용 line: off / on), or the favourites line
                    activity.getSharedPreferences("pit_vehicle_ui",0).edit().putString("cluster_order",orderCsv(order)).putInt("cluster_hidden",ClusterPicker.maskLo(hidden)).putInt("cluster_hidden_hi",ClusterPicker.maskHi(hidden)).putInt("cluster_fav",fav).apply();showCluster();}
                gripRow=-1;dragRow=-1;removeCallbacks(dragTick);invalidate();return true;}
            gripRow=-1;
            if(sliderDrag>=0){setSlider(sliderDrag,x);sliderDrag=-1;SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();saveFloat(e);e.apply();invalidate();return true;}
            if(!tap)return true;
            if(HeaderTabs.home(x,y)&&HeaderTabs.home(downX,downY)){closeSettingsNow();return true;}   // 돌아가기 = 완료 here
            int k=SettingsLayout.cat(x,y);
            if(floatEdit<0&&k>=0&&k==SettingsLayout.cat(downX,downY)){pickSlot=-1;renderer.devOpen=false;SettingsLayout.spick=-1;if(k==SettingsLayout.DONE)closeSettingsNow();else{settingsCat=k;settingsScroll=0;if(k==SettingsLayout.NAVI)naviRefresh(true);}invalidate();return true;}
            if(settingsCat==SettingsLayout.SCREENS&&pickSlot<0){   // the 화면 list: 맨 위로 and ▲▼ reorder (across both lines too), a tap elsewhere moves the row across the 미사용 line
                int p=SettingsLayout.screenRow(y,settingsScroll);
                if(p>=0&&p==SettingsLayout.screenRow(downY,settingsScroll)){
                    int[] rows=ClusterPicker.rows(order,hidden,fav);int sc=rows[p],z=SettingsLayout.screenZone(x),offAt=0;int[] r=null;
                    while(rows[offAt]!=ClusterPicker.OFF)offAt++;
                    if(sc==ClusterPicker.OFF){}   // the 미사용 line: nothing to press
                    else if(z==1)r=ClusterPicker.moveRow(order,hidden,fav,p,p-1);
                    else if(z==2)r=ClusterPicker.moveRow(order,hidden,fav,p,p+1);
                    else if(sc==ClusterPicker.LINE){}   // the favourites line has no 사용/미사용 and no 맨 위로
                    else if(z==3)r=ClusterPicker.moveRow(order,hidden,fav,p,0);
                    else r=ClusterPicker.moveRow(order,hidden,fav,p,offAt);   // 사용 -> under the 미사용 line, 미사용 -> the end of the screens in use
                    if(r!=null){order=ClusterPicker.orderOf(r);fav=ClusterPicker.favOf(r);hidden=ClusterPicker.hiddenOf(r);}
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
            int pane=SettingsLayout.spick>=0?SettingsLayout.SPICK:pickSlot>=0?SettingsLayout.PICK:settingsCat==SettingsLayout.DIAG&&renderer.devOpen?SettingsLayout.DEV:settingsCat;float paneSc=SettingsLayout.rowScroll(pane)?settingsScroll:0;
            int i=SettingsLayout.item(pane,x,y,paneSc);
            if(i<0||i!=SettingsLayout.item(pane,downX,downY,paneSc))return true;
            i=SettingsLayout.row(pane,i);   // 엔진 사운드: the place → the row
            SharedPreferences.Editor e=activity.getSharedPreferences("pit_vehicle_ui",0).edit();
            if(pane==SettingsLayout.SPICK){int t=SettingsLayout.spick;   // the sound sheet: a sound is chosen and played, 완료 closes
                if(i>=SettingsLayout.spickCount(t))SettingsLayout.spick=-1;
                else if(t==SettingsLayout.SPK_BEEP){beepSound=i;e.putInt("shift_beep_sound",beepSound);beep.play(mixPath(this),beepSound,beepVol/100f);}
                else if(t==SettingsLayout.SPK_CHIME){SpeedChime.sound=i;e.putInt("speed_chime_sound",i);beep.playChime(mixPath(this),i,SettingsLayout.fxVol/100f);}
                else if(t==SettingsLayout.SPK_ENGINE){soundEngine=i;applySound();e.putInt("engine_sound_engine",soundEngine);sound.play(soundWanted()?soundRoute:-1);}
                else{int dk=t-SettingsLayout.SPK_DOWN1;downSounds[dk]=i-1;e.putInt("downshift_sound_"+(dk+1),downSounds[dk]);   // 0 is 끔
                    if(downSounds[dk]>=0)beep.play(mixPath(this),downSounds[dk],beepVol/100f);}
            }
            else if(pickSlot>=0){   // chooser: a screen (or 원래 화면, the last tile) for that mode, then back to the mode rows
                modeTargets[pickSlot]=ClusterPicker.nth(i);modeBack=-1;
                e.putInt("mode_screen_"+ClusterPicker.MODE_NAMES[pickSlot].toLowerCase(java.util.Locale.US),modeTargets[pickSlot]);pickSlot=-1;
            }
            else if(pane==SettingsLayout.DEV){   // 진단 → 개발자 항목
                if(i==SettingsLayout.DEV_BACK)renderer.devOpen=false;
                else if(i==SettingsLayout.DEV_USB)usbAsk();
                else if(i==SettingsLayout.DEV_USB_BOOT){renderer.usbAtBoot=!renderer.usbAtBoot;e.putBoolean(com.veloster.dashboard.BootReceiver.USB_AT_BOOT,renderer.usbAtBoot);}
                else if(i==SettingsLayout.DEV_CLEAR)clearTestFiles();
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
                    if(i>CarPaint.IDS.length){plateDialog(activity,i==SettingsLayout.PAINT_WIDE_PLATE,new Runnable(){public void run(){invalidate();}});break;}   // the two plate rows
                    CarPaint.select(SettingsLayout.PAINT_ORDER[i]);e.putString("car_paint",CarPaint.id());break;
                case SettingsLayout.MODE:   // 화면 옵션
                    if(i==SettingsLayout.MODE_COLOR)modeColor=!modeColor;
                    else if(i==SettingsLayout.MODE_SCREEN){modeScreen=!modeScreen;modeBack=-1;}
                    else if(i==SettingsLayout.MODE_LYR_COLOR){int sg=segTap(x,2);AlbumColor.on=sg>=0?sg==0:!AlbumColor.on;e.putInt("lyric_color",AlbumColor.on?0:1);}   // 앨범 아트 · 테마
                    else if(i==SettingsLayout.MODE_WEATHER){Wx.headerOn=!Wx.headerOn;e.putBoolean("header_weather",Wx.headerOn);}
                    else if(i==SettingsLayout.MODE_ICE){Wx.iceOn=!Wx.iceOn;e.putBoolean("ice_warn",Wx.iceOn);if(!Wx.iceOn)Wx.bandUntil=0;}
                    else pickSlot=SettingsLayout.modeSlot(i);
                    e.putBoolean("mode_color",modeColor).putBoolean("mode_screen",modeScreen);break;
                case SettingsLayout.NAVI:naviTap(i,x,e);break;
                case SettingsLayout.LANG:
                    if(i==SettingsLayout.UNIT_SPEED){CarEngine.speedCalOn=!CarEngine.speedCalOn;e.putBoolean("speed_cal",CarEngine.speedCalOn);break;}
                    if(i==SettingsLayout.UNIT_SPEED_RESET){if(speedCalSamples()>0)speedResetAsk();break;}   // asks first: measuring again needs a steady drive
                    if(i==SettingsLayout.HEADER_LOGO){boolean on=PitRenderer.headerLogo,n=PitRenderer.headerLogoN;   // 끔 -> i30 PD -> N -> 끔
                        PitRenderer.headerLogoN=on&&!n;PitRenderer.headerLogo=!on||!n;e.putBoolean("header_logo",PitRenderer.headerLogo).putBoolean("header_logo_n",PitRenderer.headerLogoN);break;}
                    if(i==SettingsLayout.UNIT_TORQUE){Telemetry.setTorqueUnit((Telemetry.torqueUnit+1)%Telemetry.TORQUE_UNITS.length);e.putInt("torque_unit",Telemetry.torqueUnit);break;}
                    if(i==SettingsLayout.UNIT_RPM){RpmText.set(RpmText.next());e.putInt("rpm_step",RpmText.step);break;}
                    if(i==SettingsLayout.INFO){if(x>=SettingsLayout.infoBtnL()-6){if(downX>=SettingsLayout.infoBtnL()-6)newsDlg=aboutShow();break;}   // the button: 앱 정보 · 라이선스
                        java.util.List<Changes.Entry> r=Changes.recent(news());if(!r.isEmpty())newsDlg=newsShow(r);break;}   // the rest: 업데이트 내역, the last five; in newsDlg, so driving off closes either (newsTick)
                    if(LanguageSettings.save(activity,SettingsLayout.LANGS[i])){fontDrop();if(entry!=null)entry.setText(UiText.t("N 계기판"));}   // the OEM screen's entry button follows the language too; the font rows were worded in the old one
                    break;
                case SettingsLayout.RPM:{   // − / + step 100 rpm; [기본값] puts the default back
                    if(i==SettingsLayout.RPM_COLD){ColdRpm.on=!ColdRpm.on;e.putBoolean("shift_cold",ColdRpm.on);break;}
                    if(i==SettingsLayout.RPM_COLD_RPM){if(!ColdRpm.on)break;int zc=SettingsLayout.stepZone(x);if(zc<0||zc!=SettingsLayout.stepZone(downX))break;   // − / + 100 rpm; [기본값] puts 3500 back
                        ColdRpm.rpm=zc==0?ColdRpm.DEFAULT:ColdRpm.clamp(ColdRpm.rpm+(zc==1?-ColdRpm.STEP:ColdRpm.STEP));e.putInt("shift_cold_rpm",ColdRpm.rpm);break;}
                    if(i==SettingsLayout.RPM_POWER){RaceRenderer.powerLine=!RaceRenderer.powerLine;e.putBoolean("power_line",RaceRenderer.powerLine);break;}   // from 화면 옵션 (12-10), same keys
                    if(i==SettingsLayout.RPM_BARS){PowerBand.onBars=!PowerBand.onBars;e.putBoolean("power_bars",PowerBand.onBars);break;}
                    if(i==SettingsLayout.RPM_DYNO_MASS||i==SettingsLayout.RPM_DYNO_K){int zd=SettingsLayout.stepZone(x);if(zd<0||zd!=SettingsLayout.stepZone(downX))break;   // − / + 10 kg or 1 %; [기본값] back
                        if(i==SettingsLayout.RPM_DYNO_MASS){VirtualDyno.massKg=zd==0?VirtualDyno.MASS_DEFAULT:Math.max(VirtualDyno.MASS_MIN,Math.min(VirtualDyno.MASS_MAX,VirtualDyno.massKg+(zd==1?-10:10)));e.putInt("dyno_mass",VirtualDyno.massKg);}
                        else{VirtualDyno.kPct=zd==0?VirtualDyno.K_DEFAULT:Math.max(VirtualDyno.K_MIN,Math.min(VirtualDyno.K_MAX,VirtualDyno.kPct+(zd==1?-1:1)));e.putInt("dyno_k",VirtualDyno.kPct);}
                        break;}
                    int z=SettingsLayout.stepZone(x);if(z<0||z!=SettingsLayout.stepZone(downX))break;
                    VehicleProfile prof=DATA.profile();int d=z==1?-100:z==2?100:0;
                    if(i==SettingsLayout.RPM_SHIFT){shiftTarget=d==0?0:ShiftGuide.clamp(ShiftGuide.target(shiftTarget,prof)+d,prof.shiftMin,prof.shiftTop());e.putInt("shift_target",shiftTarget);}
                    else{redline=d==0?0:ShiftGuide.clamp((int)prof.redline+d,prof.redlineMin,prof.redlineMax);VehicleProfile.setRedline(redline);e.putInt("redline",redline);}
                    break;}
                case SettingsLayout.SOUND:
                    if(!SettingsLayout.ENGINE_SOUND)break;
                    if(i==SettingsLayout.SOUND_FAST){EngineSound.fast=!EngineSound.fast;e.putBoolean("engine_sound_fast",EngineSound.fast);sound.play(-1);}   // the block size is read when the thread starts: stop it here, the play() below starts it again
                    else if(i==SettingsLayout.SOUND_ON){int was=!soundOn?0:SettingsLayout.floatSound?2:1,sg=segTap(x,3),now=sg>=0?sg:(was+1)%3;   // 끔 · 계기판 · 항상, like 변속 알림음
                        soundOn=now>0;SettingsLayout.floatSound=now==2;e.putBoolean("float_sound",SettingsLayout.floatSound);}
                    else if(i==SettingsLayout.SOUND_ADV){SettingsLayout.soundAdv=!SettingsLayout.soundAdv;settingsScroll=Math.min(settingsScroll,SettingsLayout.maxPaneScroll(SettingsLayout.SOUND));break;}   // 고급: opens or folds the rest
                    else if(i==SettingsLayout.SOUND_ROUTE)soundRoute=(soundRoute+1)%SettingsLayout.SOUND_ROUTES.length;
                    else if(i==SettingsLayout.SOUND_YIELD){EngineSound.yieldMode=(EngineSound.yieldMode+1)%SettingsLayout.SOUND_YIELDS.length;e.putInt("engine_sound_yield",EngineSound.yieldMode);sound.play(-1);}   // read when the thread starts: restarted below
                    else if(i==SettingsLayout.SOUND_BOOST){EngineSound.boostLevel=(EngineSound.boostLevel+1)%SettingsLayout.SOUND_BOOSTS.length;e.putInt("engine_sound_boost",EngineSound.boostLevel);}
                    else if(i==SettingsLayout.SOUND_ENGINE){SettingsLayout.spick=SettingsLayout.SPK_ENGINE;break;}   // the sheet
                    else if(i==SettingsLayout.SOUND_EXHAUST)soundExhaust=(soundExhaust+1)%EngineSynth.exhausts();
                    else if(i==SettingsLayout.SOUND_REV){RevPreview.held=false;invalidate();break;}   // held from ACTION_DOWN; the tap's end lets go
                    else{int z=SettingsLayout.stepZone(x);if(z<0||z!=SettingsLayout.stepZone(downX))break;   // − / +; the label is the default
                        int sv=i-SettingsLayout.SOUND_VOLUME;soundVals[sv]=SettingsLayout.soundStep(i,soundVals[sv],z);e.putInt(SOUND_KEYS[sv],soundVals[sv]);}
                    applySound();
                    e.putBoolean("engine_sound",soundOn).putInt("engine_sound_route",soundRoute).putInt("engine_sound_engine",soundEngine).putInt("engine_sound_exhaust",soundExhaust);
                    sound.play(soundWanted()?soundRoute:-1);break;
                case SettingsLayout.FX:   // 알림음: the shift beep and the downshift sounds (from RPM, 12-10, same keys), then the effects, a sample when one goes on
                    if(i==SettingsLayout.FX_BEEP){int was=!beepOn?0:SettingsLayout.floatBeep?2:1,sg=segTap(x,3),now=sg>=0?sg:(was+1)%3;   // 끔 · 계기판 · 항상: a cell picks it, the rest of the row steps on
                        beepOn=now>0;SettingsLayout.floatBeep=now==2;e.putBoolean("shift_beep",beepOn);e.putBoolean("float_beep",SettingsLayout.floatBeep);
                        if(was==0&&beepOn)beep.play(mixPath(this),beepSound,beepVol/100f);break;}   // a sample beep when switched on
                    if(i==SettingsLayout.FX_BEEP_SOUND){if(beepOn)SettingsLayout.spick=SettingsLayout.SPK_BEEP;break;}   // the sheet
                    if(i==SettingsLayout.FX_DOWN_SCOPE){downScope=(downScope+1)%SettingsLayout.DOWN_SCOPES.length;e.putInt("downshift_scope",downScope);break;}
                    if(i>=SettingsLayout.FX_DOWN1&&i<SettingsLayout.FX_DOWN1+3){SettingsLayout.spick=SettingsLayout.SPK_DOWN1+i-SettingsLayout.FX_DOWN1;break;}   // the sheet, 끔 first
                    if(i==SettingsLayout.FX_BEEP_VOL){if(!beepOn&&downSounds[0]<0&&downSounds[1]<0&&downSounds[2]<0)break;int zv=SettingsLayout.stepZone(x);if(zv<0||zv!=SettingsLayout.stepZone(downX))break;   // − / + 10%; [기본값] puts 70% back
                        beepVol=zv==1?Math.max(0,beepVol-10):zv==2?Math.min(ShiftGuide.Beep.MAX_VOL,beepVol+10):SettingsLayout.BEEP_VOL_DEFAULT;e.putInt("shift_beep_vol",beepVol);beep.play(mixPath(this),beepSound,beepVol/100f);break;}
                    if(i==SettingsLayout.FX_VOL){int zv=SettingsLayout.stepZone(x);if(zv<0||zv!=SettingsLayout.stepZone(downX))break;   // − / + 10%; the label puts 70% back
                        SettingsLayout.fxVol=zv==1?Math.max(0,SettingsLayout.fxVol-10):zv==2?Math.min(200,SettingsLayout.fxVol+10):SettingsLayout.FX_VOL_DEFAULT;e.putInt("fx_vol",SettingsLayout.fxVol);
                        beep.playCoin(mixPath(this),500,SettingsLayout.fxVol/100f);break;}   // a sample clink
                    if(i==SettingsLayout.FX_COIN){EcoCluster.coinSound=!EcoCluster.coinSound;saveEco();   // eco coin sound: plays through the beep channel
                        if(EcoCluster.coinSound&&EcoCluster.coins)beep.playCoin(mixPath(this),500,SettingsLayout.fxVol/100f);break;}   // a sample clink
                    if(i==SettingsLayout.FX_CHIME){int zv=SettingsLayout.stepZone(x);if(zv<0||zv!=SettingsLayout.stepZone(downX))break;   if(zv==0&&SpeedChime.kmh<=0)break;   // no chip while off: + turns it on   // − / + 5 km/h; the label: off / 105
                        SpeedChime.kmh=SpeedChime.step(SpeedChime.kmh,zv);e.putInt("speed_chime_kmh",SpeedChime.kmh);
                        if(SpeedChime.kmh>0)beep.playChime(mixPath(this),SpeedChime.sound,SettingsLayout.fxVol/100f);break;}   // a sample ring
                    if(i==SettingsLayout.FX_CHIME_SOUND){if(SpeedChime.kmh>0)SettingsLayout.spick=SettingsLayout.SPK_CHIME;break;}   // the sheet
                    if(i!=SettingsLayout.FX_CLICK)break;
                    CassetteCluster.clickSound=!CassetteCluster.clickSound;e.putBoolean("cassette_click",CassetteCluster.clickSound);
                    if(CassetteCluster.clickSound)beep.playCassette(mixPath(this),ShiftBeep.LATCH,SettingsLayout.fxVol/100f);break;   // a sample click
                case SettingsLayout.DIAG:
                    if(i==SettingsLayout.DIAG_STATUS)break;   // the status row: nothing to tap
                    if(i==SettingsLayout.DIAG_DEV){renderer.devOpen=true;break;}   // 개발자 항목: the DEV rows in this pane
                    if(i==SettingsLayout.DIAG_BACKUP){usbBackupAsk();break;}
                    if(i==SettingsLayout.DIAG_PHONE){phoneAsk();break;}
                    if(i==SettingsLayout.DIAG_HUB){   // the hub app ('내 앱'); a plain launch, nothing is changed
                        android.content.Intent hub=activity.getPackageManager().getLaunchIntentForPackage("com.veloster.carplayhub");
                        if(hub==null)Toast.makeText(activity,UiText.t("'내 앱' 미설치"),Toast.LENGTH_SHORT).show();
                        else try{activity.startActivity(hub);}catch(RuntimeException ex){Toast.makeText(activity,UiText.t("'내 앱' 열기 실패"),Toast.LENGTH_SHORT).show();}
                        break;}
                    DtcDialog.show(activity);break;   // read-only trouble codes
            }
            e.apply();invalidate();return true;
        }
        if(picker){   // a tile picks that screen, any other tap closes the list
            if(!tap)return true;
            int i=ClusterPicker.hit(x,y),slot=i==ClusterPicker.hit(downX,downY)?i:-1;
            int[] list=ClusterPicker.grid(order,hidden);
            if(slot>=0&&slot<list.length&&list[slot]>=0){screen=list[slot];showCluster();picker=false;}
            else{picker=false;editing=false;}
            invalidate();return true;
        }
        // Horizontal swipe on the body switches screens (left = next shown screen, right = previous).
        if(!blocked&&downY>52&&Math.abs(x-downX)>=60&&Math.abs(x-downX)>Math.abs(y-downY)*1.5f){
            screen=x<downX?ClusterPicker.next(order,screen,hidden):ClusterPicker.prev(order,screen,hidden);showCluster();invalidate();return true;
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
        if(tap&&!blocked&&symmetric&&page==PitRenderer.PAGE_RECORDS&&y>=60&&y<=250&&downY>=60&&downY<=250){RecordsDialog.show(activity);return true;}   // a run box: 기록실
        if(tap&&!blocked&&onLap(x,y)&&onLap(downX,downY)){   // tap: start / next lap / resume; a hold (lapHold) stops, then clears
            if(!lapHeld)lap.tap(SystemClock.elapsedRealtime());
            invalidate();return true;
        }
        if(tap&&!blocked&&symmetric&&(PitRenderer.isCluster(page)||page==PitRenderer.PAGE_ECO||page==PitRenderer.PAGE_MANUAL||page>PitRenderer.PAGE_TACHO)&&y>52&&downY>52&&renderer.clusterTap(x,y)){int kc=CassetteCluster.consumeKeyCmd();if(kc!=0)requestMedia(kc==MusicCluster.TOGGLE?0:kc);if(EcoCluster.consumeChanged())saveEco();saveMusic();
            if(page==PitRenderer.PAGE_MANUAL)activity.getSharedPreferences("pit_vehicle_ui",0).edit().putBoolean("lambda_down_always",LambdaCluster.downAlways).apply();
            if(page>PitRenderer.PAGE_TACHO)activity.getSharedPreferences("pit_vehicle_ui",0).edit().putInt("analog_look",AnalogCluster.style).putInt("retro_style",RetroCluster.style).apply();
            if(page==ClusterPicker.page(ClusterPicker.MAINT))maintPending();invalidate();return true;}   // 아날로그: the dial look
        if(tap&&!blocked&&gauges&&x>=650&&x<=788&&downX>=650&&downX<=788&&y>=54&&y<=78&&downY>=54&&downY<=78){gaugeEditor.toggleGrid();return true;}
        if(tap&&!blocked&&graphs&&y>=54&&y<=79&&downY>=54&&downY<=79){
            if(x>=628&&x<=702&&downX>=628&&downX<=702)graphEditor.window(60000);
            else if(x>=708&&x<=782&&downX>=708&&downX<=782)graphEditor.window(300000);
            return true;
        }
        if(tap&&!blocked&&cluster&&!gauges){
            boolean small=renderer.mediaToggleShown()&&x>=18&&x<=70&&downX>=18&&downX<=70&&y>=436&&y<=480&&downY>=436&&downY<=480;
            boolean large=media&&x>=518&&x<=758&&downX>=518&&downX<=758&&y>=72&&y<=312&&downY>=72&&downY<=312;
            if(small||large){media=!media;mediaState.dismissNotice();invalidate();return true;}
        }
        if(tap && !blocked && cluster && y>=452 && y<=480 && downY>=452 && downY<=480) {
            if(media && x>=494 && x<=580 && downX>=494 && downX<=580){requestMedia(-1);return true;}
            if(media && x>=588 && x<=686 && downX>=588 && downX<=686){requestMedia(0);return true;}
            if(media && x>=694 && x<=782 && downX>=694 && downX<=782){requestMedia(1);return true;}
            // Step from the target on screen, inside the detected powertrain's range (petrol 3000-6700, diesel 2100-4700).
            VehicleProfile prof=DATA.profile();
            int next=ShiftGuide.target(shiftTarget,prof);boolean hit=false;
            float minus=media?210:548,plus=media?440:740;
            if(x>=minus && x<=minus+42 && downX>=minus && downX<=minus+42){next-=100;hit=true;}
            if(x>=plus && x<=plus+42 && downX>=plus && downX<=plus+42){next+=100;hit=true;}
            if(hit){shiftTarget=ShiftGuide.clamp(next,prof.shiftMin,prof.shiftTop());   // a tap beside the buttons saved the profile's value over 0 = "follow the powertrain"
                activity.getSharedPreferences("pit_vehicle_ui",0).edit().putInt("shift_target",shiftTarget).apply();}
            invalidate();return true;
        }
        if(tap && !blocked && symmetric && page==PitRenderer.PAGE_RACE){
            if(x>=500 && x<=788 && downX>=500 && downX<=788 && y>=104 && y<=184 && downY>=104 && downY<=184){media=!media;mediaState.dismissNotice();invalidate();return true;}
            if(media && y>=410 && y<=440 && downY>=410 && downY<=440){
                if(x>=508 && x<=594 && downX>=508 && downX<=594){requestMedia(-1);return true;}
                if(x>=598 && x<=690 && downX>=598 && downX<=690){requestMedia(0);return true;}
                if(x>=694 && x<=782 && downX>=694 && downX<=782){requestMedia(1);return true;}
            }
        }
        if(!tap || blocked || y<8 || y>46 || downY<8 || downY>46)return true;
        gaugeEditor.dismiss();graphEditor.dismiss();
        int id=header.hit(x,y);
        if(id>=0&&id==header.hit(downX,downY))selectTab(id);
        else if(HeaderTabs.home(x,y)&&HeaderTabs.home(downX,downY))close();
        return true;
    }
}
