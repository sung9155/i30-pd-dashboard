package com.veloster.carplayhub;

import com.veloster.i18n.UiText;
import com.veloster.i18n.LanguageSettings;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.content.ComponentName;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Parcel;
import android.os.SystemClock;
import android.util.Base64;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.UUID;
import com.veloster.vehicle.UsbDebugControl;

/** Separate ordinary-UID app. Optional standard Android shortcut; no firmware writes, CAN or OEM package patches. */
public final class HubActivity extends Activity {
    private static final String TAG = "VNCarPlayHub";
    private LinearLayout content;
    private TextView status;
    private volatile boolean busy;
    private volatile boolean usbBusy;
    private SharedPreferences prefs;
    private WifiManager wifi;
    private BluetoothPanel bluetoothPanel;
    private BrightnessPanel brightness;
    private UsbAbPanel usbAb;   // hidden USB 디버깅 A/B 시험: the USB 디버깅 card held (docs/USB_DEBUG_AB_ko.md)
    private RebootRequest rebootRequest;
    private AlertDialog rebootDialog;
    private final String trialSsid = "VN-CarPlay";
    private String page = "apps";
    private final Runnable quickEntryStatus=new Runnable(){public void run(){
        runOnUiThread(new Runnable(){public void run(){if(!isFinishing()&&prefs!=null&&"apps".equals(page))render();}});
    }};

    public void onCreate(Bundle state) {
        super.onCreate(state);
        LanguageSettings.init(this);
        prefs = getSharedPreferences("radio_trial", MODE_PRIVATE);
        wifi = (WifiManager)getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        bluetoothPanel=new BluetoothPanel(this);
        rebootRequest=new RebootRequest(new RebootRequest.Backend(){
            public boolean permitted(){return checkCallingOrSelfPermission("android.permission.REBOOT")==PackageManager.PERMISSION_GRANTED;}
            public void reboot(){
                android.os.PowerManager manager=(android.os.PowerManager)getSystemService(Context.POWER_SERVICE);
                if(manager==null)throw new IllegalStateException("Power service unavailable");
                manager.reboot(null);
            }
        });
        QuickEntryService.restore(this); // Restore only an already opted-in setting.
        showIntent(getIntent());
    }
    protected void onNewIntent(Intent intent) { super.onNewIntent(intent); setIntent(intent); showIntent(intent); }
    /** adb/USB install while My Apps stays in front: no pause/resume, so the status line kept the old dashboard version (car 12-06). */
    private final android.content.BroadcastReceiver packages=new android.content.BroadcastReceiver(){public void onReceive(Context c,Intent i){
        if(!isFinishing()&&prefs!=null&&!busy){render();askIcon();}}};
    protected void onResume() { super.onResume(); LanguageSettings.init(this);
        android.content.IntentFilter pf=new android.content.IntentFilter(Intent.ACTION_PACKAGE_ADDED);pf.addAction(Intent.ACTION_PACKAGE_REPLACED);pf.addAction(Intent.ACTION_PACKAGE_REMOVED);pf.addDataScheme("package");
        registerReceiver(packages,pf); front(true); QuickEntryService.observe(quickEntryStatus); StarKey.dashboard(this,false); ModeKey.dashboard(false); ModeKey.start(this); if(prefs!=null && !busy)render();askIcon();
        StockChanges.usbAtBoot(this,new StockChanges.Answer(){public void answer(int on){
            boolean news=on!=usbAtBoot;usbAtBoot=on;if(news&&!isFinishing()&&!busy&&"stock".equals(page))render();}});
    }
    private android.graphics.drawable.Drawable dashIcon;private android.widget.ImageView dashPic;
    /** The 계기판 card's picture: the one picked there, an older dashboard's own icon, none without a dashboard. Asked on every resume. */
    private void askIcon(){
        try{sendOrderedBroadcast(new Intent(QuickEntryPolicy.ICON_QUERY).setClassName(SupportLog.DASHBOARD,"com.veloster.dashboard.BootReceiver").addFlags(32),null,   // 32 = FLAG_INCLUDE_STOPPED_PACKAGES
            new android.content.BroadcastReceiver(){public void onReceive(Context c,Intent i){int id=getResultCode();dashIcon=null;
                try{PackageManager pm=getPackageManager();if(id>0)try{dashIcon=pm.getResourcesForApplication(SupportLog.DASHBOARD).getDrawable(id);}catch(android.content.res.Resources.NotFoundException e){/* updated meanwhile */}
                    if(dashIcon==null)dashIcon=pm.getApplicationIcon(SupportLog.DASHBOARD);}catch(PackageManager.NameNotFoundException e){/* no dashboard */}
                if(dashPic!=null)dashPic.setImageDrawable(dashIcon);}},null,0,null,null);}
        catch(RuntimeException e){/* no picture */}
    }
    /** The dashboard's 시동 때 USB 디버깅 켜기: 1 on, 0 off, -1 unknown (no dashboard, or one without the query). Asked on every resume. */
    private int usbAtBoot = -1;
    /** Said wherever USB debugging is switched off: the dashboard's own setting turns it back on at the next start. */
    private String usbAtBootNote(){
        return usbAtBoot==1?"\n\n"+UiText.t("'시동 때 USB 디버깅 켜기' 켜짐 · 다음 시동에 다시 켜짐 · 계기판 → 설정 → 진단 → 개발자 항목에서 끄기"):"";
    }
    // onResume's StarKey.dashboard(false): My Apps in front = the dashboard is not on screen
    protected void onPause(){
        try{unregisterReceiver(packages);}catch(IllegalArgumentException e){}
        front(false);
        QuickEntryService.unobserve(quickEntryStatus);
        if(brightness!=null){brightness.stop();brightness=null;}
        if(bluetoothPanel!=null)bluetoothPanel.stop();
        if(rebootRequest!=null)rebootRequest.cancel();
        if(rebootDialog!=null){rebootDialog.dismiss();rebootDialog=null;}
        super.onPause();
    }
    protected void onDestroy(){QuickEntryService.unobserve(quickEntryStatus);if(bluetoothPanel!=null)bluetoothPanel.stop();super.onDestroy();}
    /** The dashboard's floating window is down while a page of this app is up (FloatService.HUB_FRONT; heard only while it runs). */
    private void front(boolean on){front(this,on);}
    static void front(Context c,boolean on){try{c.sendBroadcast(new Intent("com.veloster.dashboard.HUB_FRONT").setPackage("com.veloster.dashboard").putExtra("on",on));}catch(RuntimeException e){/* no dashboard */}}
    private void showIntent(Intent intent) {
        String asked=intent.getStringExtra("page");
        page = "radio".equals(asked)||"usbab".equals(asked)||"brightness".equals(asked) ? asked : "apps";   // usbab: am start --es page usbab (the Pi), opening only
        render();
        // Exported intents can only open/read. State-changing actions require a visible button and confirmation.
    }
    private void render() {
        if(brightness!=null){brightness.stop();brightness=null;}
        if(bluetoothPanel!=null&&!"bluetooth".equals(page))bluetoothPanel.stop();
        LinearLayout root = new LinearLayout(this); root.setOrientation(1); root.setPadding(16, 8, 16, 10); root.setBackgroundColor(BG);
        LinearLayout bar = new LinearLayout(this); bar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        boolean home="apps".equals(page);
        String sub="android".equals(page)?"기본앱":"stock".equals(page)?"바꾼 순정 설정":"bluetooth".equals(page)?"블루투스":"radio".equals(page)?"무선 시험":"usbab".equals(page)?"USB 시험":"brightness".equals(page)?"화면 밝기":null;   // where it is: '‹ 내 앱 · 기본앱' (12-12)
        TextView title=label(home?UiText.t("내 앱"):"‹ "+UiText.t("내 앱")+(sub==null?"":" · "+UiText.t(sub)),24,TXT,true);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if(!home)tap(title,new Runnable(){public void run(){page="apps";render();}});
        bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        if(home)pill(bar,UiText.t("화면 밝기"),110,new Runnable(){public void run(){page="brightness";render();}});
        pill(bar,"Language / 언어",150,new Runnable(){public void run(){LanguageSettings.show(HubActivity.this,new Runnable(){public void run(){render();QuickEntryService.restore(HubActivity.this);}});}});
        pill(bar,UiText.t("닫기"),90,new Runnable(){public void run(){finish();}});
        root.addView(bar,new LinearLayout.LayoutParams(-1,48));
        // 문의용 상태 한 줄: one photo of this screen tells which builds and what is changed
        if(home)statusTiles(root);
        content = new LinearLayout(this); content.setOrientation(1);
        if(home){   // two columns, one screen, no scrolling (owner 12-18): launch and tools on the left, settings on the right;
            // rows share the height by weight, so the cards fit whatever is left under the OEM status bar
            LinearLayout body=new LinearLayout(this);
            body.addView(content,new LinearLayout.LayoutParams(300,-1));
            LinearLayout right=new LinearLayout(this);right.setOrientation(1);
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,-1,1);rp.leftMargin=24;body.addView(right,rp);
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,0,1);bp.topMargin=4;root.addView(body,bp);setContentView(root);
            appsPage(right);return;
        }
        ScrollView scroll = new ScrollView(this); scroll.addView(content); content.setPadding(0,0,10,0);   // the scroll bar beside the buttons, not over them
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1)); setContentView(root);
        if ("radio".equals(page)) radioPage(); else if("android".equals(page)) androidAppsPage(); else if("stock".equals(page)) stockPage(); else if("bluetooth".equals(page))bluetoothPanel.show(content);
        else if("brightness".equals(page))brightness=new BrightnessPanel(this,content);
        else if("usbab".equals(page)){if(usbAb==null)usbAb=new UsbAbPanel(this);usbAb.show(content);}
    }
    /** 문의용 상태 (T10, owner 12-19): the old one line as 4 tiles, one photo still tells the builds and what is changed; a tap
     *  goes where each is set: 계기판 opens it, 내 앱 → USB 업데이트, 바꾼 순정 설정 → its page, USB 디버깅 → its ON / OFF. */
    private void statusTiles(LinearLayout root){
        String dash=versionOf(SupportLog.DASHBOARD),hub=versionOf(getPackageName());int stock=StockChanges.count(this);
        LinearLayout row=new LinearLayout(this);
        statusTile(row,UiText.t("계기판"),dash==null?SupportLog.unknown():dash+" ("+SupportLog.kind(dash)+")",new Runnable(){public void run(){openDashboard();}});
        statusTile(row,UiText.t("내 앱"),hub==null?SupportLog.unknown():hub,new Runnable(){public void run(){startActivity(new Intent(HubActivity.this,UsbUpdateActivity.class));}});
        statusTile(row,UiText.t("바꾼 순정 설정"),stock<0?SupportLog.unknown():stock+UiText.t("개"),new Runnable(){public void run(){page="stock";render();}});
        statusTile(row,UiText.t("USB 디버깅"),SupportLog.usb(prop("sys.usb.config")),new Runnable(){public void run(){usbDebug();}});
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,40);p.topMargin=2;root.addView(row,p);
    }
    private void statusTile(LinearLayout row,String name,String value,Runnable action){
        LinearLayout t=new LinearLayout(this);t.setGravity(android.view.Gravity.CENTER_VERTICAL);t.setPadding(10,0,8,0);t.setBackgroundDrawable(look(CARD,0,8));tap(t,action);
        TextView n=label(name,12,MUT,false);n.setSingleLine(true);t.addView(n);
        TextView v=label(value,14,TXT,true);v.setSingleLine(true);v.setEllipsize(android.text.TextUtils.TruncateAt.END);v.setPadding(8,0,0,0);
        t.addView(v,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,1);if(row.getChildCount()>0)p.leftMargin=8;row.addView(t,p);
    }
    // ---- look: dark cards, one accent; sizes in px for the 800 x 480 head unit ----
    private static final int BG=Look.BG,CARD=Look.CARD,LINE=Look.LINE,TXT=Look.TXT,MUT=Look.MUT,ACC=Look.ACC,ON=Look.ON,RED=Look.RED;
    private static android.graphics.drawable.GradientDrawable shape(int fill,int stroke,int radius){return Look.shape(fill,stroke,radius);}
    private static android.graphics.drawable.StateListDrawable look(int fill,int stroke,int radius){return Look.look(fill,stroke,radius);}
    private TextView label(String text,float size,int color,boolean bold){return Look.label(this,text,size,color,bold);}
    private void tap(View v,final Runnable action){v.setClickable(true);v.setOnClickListener(new View.OnClickListener(){public void onClick(View view){action.run();}});}
    private void pill(LinearLayout parent,String text,int width,Runnable action){
        TextView v=label(text,15,TXT,false);v.setGravity(android.view.Gravity.CENTER);v.setBackgroundDrawable(look(Look.S2,0,19));tap(v,action);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(width,38);p.leftMargin=10;parent.addView(v,p);}
    /** A card button: text centred; fill 0 = outline only. */
    private TextView card(LinearLayout parent,String text,int fill,int stroke,int color,int height,float weight,Runnable action){
        TextView v=label(text,15,color,false);v.setGravity(android.view.Gravity.CENTER);v.setBackgroundDrawable(look(fill==CARD?Look.S2:fill,0,12));tap(v,action);   // B: a grey button face, no frame
        v.setSingleLine(true);v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(weight>0?0:-1,height,weight);p.topMargin=8;if(weight>0&&parent.getChildCount()>0)p.leftMargin=8;parent.addView(v,p);return v;}
    private void heading(LinearLayout parent,String text){
        TextView v=label(text,15,MUT,true);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.topMargin=10;parent.addView(v,p);}
    /** An app tile: its own launcher icon (or a glyph: + 목록 편집, ··· 더 보기) over its name, w px wide; big: the only row. A name
     *  too wide takes two lines, then smaller type, and only then an ellipsis. */
    private void appTile(LinearLayout row,int w,boolean big,android.graphics.drawable.Drawable icon,String name,Runnable action){
        LinearLayout t=new LinearLayout(this);t.setOrientation(1);t.setGravity(android.view.Gravity.CENTER);t.setBackgroundDrawable(look(CARD,0,10));tap(t,action);
        String glyph=icon==null?name.substring(0,1):null;if(glyph!=null)name=name.substring(1).trim();
        TextView l=label(name,big?14:12,MUT,false);boolean two=widest(l,name)>w-4&&name.indexOf(' ')>0;if(two){name=twoLines(l,name);l.setText(name);}
        float text=big?14:two?10.5f:13;l.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,text);
        if(big||two)l.setLines(2);else l.setSingleLine(true);   // big: both lines kept, the icons stand level
        if(two&&!big)l.setLineSpacing(0,.84f);l.setIncludeFontPadding(false);l.setEllipsize(android.text.TextUtils.TruncateAt.END);l.setGravity(android.view.Gravity.CENTER_HORIZONTAL);l.setPadding(1,big?6:two?0:2,1,0);
        while(text>9.5f&&widest(l,name)>w-4)l.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,text-=.5f);   // a long word (NAVIGATION)
        int size=big?Math.min(52,w-14):two?23:32;
        if(glyph==null){android.widget.ImageView i=new android.widget.ImageView(this);i.setImageDrawable(icon);i.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            t.addView(i,new LinearLayout.LayoutParams(size,size));}
        else{TextView g=label(glyph,big?40:26,MUT,false);g.setGravity(android.view.Gravity.CENTER);g.setIncludeFontPadding(false);t.addView(g,new LinearLayout.LayoutParams(size,size));}
        t.addView(l,new LinearLayout.LayoutParams(-1,-2));
        cell(row,t);}
    private static float widest(TextView l,String name){
        float m=0;for(String s:name.split("\n"))m=Math.max(m,l.getPaint().measureText(s));return m;}
    /** Broken at the space that leaves the shorter lines (Hangul would break inside a word). */
    private static String twoLines(TextView l,String name){
        String best=name;for(int i=name.indexOf(' ');i>0;i=name.indexOf(' ',i+1)){String s=name.substring(0,i)+"\n"+name.substring(i+1);if(widest(l,s)<widest(l,best))best=s;}return best;}
    /** The next row of a grid whose rows share its height (one screen, no scrolling, owner 12-18): a new row every 'across' cells. */
    private LinearLayout gridRow(LinearLayout grid,int across){
        LinearLayout last=grid.getChildCount()==0?null:(LinearLayout)grid.getChildAt(grid.getChildCount()-1);
        if(last!=null&&last.getChildCount()<across)return last;
        LinearLayout row=new LinearLayout(this);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,0,1);if(grid.getChildCount()>0)p.topMargin=8;grid.addView(row,p);return row;}
    private void cell(LinearLayout row,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,1);if(row.getChildCount()>0)p.leftMargin=8;row.addView(v,p);}
    /** A setting on the right, two across: name, its state under it with an ON / OFF mark; a tap opens its dialog. */
    private void settingRow(LinearLayout grid,String name,String value,boolean on,Runnable action){settingRow(grid,name,value,on,action,true);}
    /** pill false: a tile that opens a page, not a switch (바꾼 순정 설정): the value line only, no ON/OFF. */
    private void settingRow(LinearLayout grid,String name,String value,boolean on,Runnable action,boolean pill){
        LinearLayout r=new LinearLayout(this);r.setOrientation(1);r.setGravity(android.view.Gravity.CENTER_VERTICAL);r.setPadding(14,2,10,2);r.setBackgroundDrawable(look(CARD,0,12));tap(r,action);
        TextView n=label(name,16,TXT,true);n.setMaxLines(2);n.setLineSpacing(0,0.85f);n.setEllipsize(android.text.TextUtils.TruncateAt.END);r.addView(n);   // English names take two lines
        LinearLayout c=new LinearLayout(this);c.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView v=label(value,13,on?ON:MUT,false);v.setMaxLines(2);v.setEllipsize(android.text.TextUtils.TruncateAt.END);c.addView(v,new LinearLayout.LayoutParams(0,-2,1));   // a long state takes two lines (MODE 버튼 → 계기판 필요)
        View m=new View(this);m.setBackgroundDrawable(Look.toggle(on,44,24));m.setContentDescription(on?"ON":"OFF");   // B: the car settings' switch
        if(pill){LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(44,24);mp.leftMargin=6;c.addView(m,mp);}
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.topMargin=4;r.addView(c,cp);
        cell(gridRow(grid,2),r);}
    private void add(LinearLayout parent, String title, final Runnable action) {
        TextView button = Look.button(this, title);boolean row=parent.getOrientation()==0;
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(row ? 0 : -1, 48, row ? 1 : 0);p.topMargin=8;if(row&&parent.getChildCount()>0)p.leftMargin=8;
        parent.addView(button, p);
        button.setOnClickListener(new View.OnClickListener(){public void onClick(View view){action.run();}});
    }
    private void text(String value) {
        content.addView(Look.note(this, value));
    }
    /** A failed tap says so on screen: a note added to the list landed below the fold, so the tap looked dead. */
    private void fail(String value){com.veloster.vehicle.Win.toast(this,value,true);}
    private List<ResolveInfo> launchable() {
        Intent query = new Intent(Intent.ACTION_MAIN); query.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> all = getPackageManager().queryIntentActivities(query, 0);
        Collections.sort(all,new Comparator<ResolveInfo>(){public int compare(ResolveInfo a,ResolveInfo b){
            return name(a).compareToIgnoreCase(name(b));}});
        List<ResolveInfo> unique = new ArrayList<ResolveInfo>(); Set<String> seen = new HashSet<String>();
        for (ResolveInfo r : all) if (!getPackageName().equals(r.activityInfo.packageName) && accessible(r.activityInfo) && seen.add(r.activityInfo.packageName)) unique.add(r);
        return unique;
    }
    /** An app's name in these lists (Android Auto by that name, not its label "HKMC_GPM"). */
    private String name(ResolveInfo r){return QuickEntryPolicy.appName(r.activityInfo.packageName,r.loadLabel(getPackageManager()));}
    private void appsPage(LinearLayout right) {
        LinearLayout dash=new LinearLayout(this),words=new LinearLayout(this);words.setOrientation(1);dash.setGravity(android.view.Gravity.CENTER_VERTICAL);dash.setPadding(20,0,12,0);
        dash.setBackgroundDrawable(look(ACC,0,14));tap(dash,new Runnable(){public void run(){openDashboard();}});
        words.addView(label(UiText.t("계기판"),30,Look.ON_ACC,true));TextView sub=label(UiText.t("대시보드 열기"),14,0xff23323a,false);sub.setPadding(0,2,0,0);words.addView(sub);
        final int projection=projection();final boolean bare=projection==QuickEntryPolicy.NONE;if(!bare)sub.setVisibility(View.GONE);   // the row below takes its height
        dash.addView(words,new LinearLayout.LayoutParams(0,-2,1));dashPic=new android.widget.ImageView(this);dashPic.setImageDrawable(dashIcon);dash.addView(dashPic,new LinearLayout.LayoutParams(bare?64:50,bare?64:50));   // 앱 아이콘 (askIcon)
        content.addView(dash,new LinearLayout.LayoutParams(-1,bare?80:58));
        if(!bare)openRow(projection);
        final List<ResolveInfo> all = new ArrayList<ResolveInfo>();
        for(ResolveInfo item:launchable())
            if(!"com.veloster.dashboard".equals(item.activityInfo.packageName)&&!"com.hkmc.app.nmode.ui".equals(item.activityInfo.packageName)&&!"com.hkmc.system.app.engineering".equals(item.activityInfo.packageName))all.add(item);
        Set<String> hidden = prefs.getStringSet("hidden", new HashSet<String>());
        Set<String> pinned = prefs.getStringSet("pinned", new HashSet<String>());
        final List<ResolveInfo> shown=new ArrayList<ResolveInfo>();
        for (ResolveInfo r : all) {
            int flags = r.activityInfo.applicationInfo.flags;
            boolean ordinary = (flags & (ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) == 0;
            if ((!ordinary && !pinned.contains(r.activityInfo.packageName)) || hidden.contains(r.activityInfo.packageName)) continue;
            shown.add(r);
        }
        // apps between the 계기판 card and the tools, the last two 기본앱 and 목록 편집: up to 4 tiles fill the height in one row (two rows
        // left the lower one empty and cut the names, car 12-26), more in two rows of 3 or 4.
        // ponytail: more than 6 apps -> the 6th tile is 더 보기 (a list); a third row would make tiles under 48 px
        LinearLayout grid=new LinearLayout(this);grid.setOrientation(1);LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(-1,0,1);gp.topMargin=8;content.addView(grid,gp);
        int room=shown.size()>6?5:shown.size(),tiles=room+(room<shown.size()?3:2),n=tiles<=4?tiles:(tiles+1)/2,w=(300-8*(n-1))/n;boolean big=tiles<=4;
        for(int i=0;i<room;i++){final ResolveInfo r=shown.get(i);
            appTile(gridRow(grid,n),w,big,r.loadIcon(getPackageManager()),name(r),new Runnable(){public void run(){launch(r.activityInfo.packageName);}});}
        if(room<shown.size()){final List<ResolveInfo> more=shown.subList(room,shown.size());
            appTile(gridRow(grid,n),w,big,null,"… "+UiText.t("더 보기"),new Runnable(){public void run(){moreApps(more);}});}
        android.graphics.drawable.Drawable sys;try{sys=getPackageManager().getApplicationIcon("com.android.settings");}catch(PackageManager.NameNotFoundException e){sys=getResources().getDrawable(android.R.drawable.sym_def_app_icon);}
        appTile(gridRow(grid,n),w,big,sys,UiText.t("기본앱"),new Runnable(){public void run(){page="android";render();}});
        appTile(gridRow(grid,n),w,big,null,"+ "+UiText.t("목록 편집"),new Runnable(){public void run(){editApps(all);}});
        while(((LinearLayout)grid.getChildAt(grid.getChildCount()-1)).getChildCount()<n)cell(gridRow(grid,n),new View(this));   // keep the columns
        LinearLayout tools=new LinearLayout(this);content.addView(tools);
        TextView usb=card(tools,UiText.t("USB 디버깅 / 내 앱 칸"),CARD,LINE,TXT,46,1,new Runnable(){public void run(){usbDebug();}});
        usb.setOnLongClickListener(new View.OnLongClickListener(){public boolean onLongClick(View v){page="usbab";render();return true;}});   // hidden A/B test
        card(tools,UiText.t("블루투스"),CARD,LINE,TXT,46,1,new Runnable(){public void run(){openBluetooth();}});
        card(tools,UiText.t("엔지니어링"),CARD,LINE,TXT,46,1,new Runnable(){public void run(){openEngineering();}});
        LinearLayout tools2=new LinearLayout(this);content.addView(tools2);
        card(tools2,UiText.t("USB 업데이트"),CARD,LINE,TXT,46,1,new Runnable(){public void run(){startActivity(new Intent(HubActivity.this,UsbUpdateActivity.class));}});
        card(tools2,UiText.t("로그 저장"),CARD,LINE,TXT,46,1,new Runnable(){public void run(){saveLog();}});
        card(tools2,UiText.t("강제 재시작"),0,RED,RED,46,1,new Runnable(){public void run(){confirmReboot();}});
        // settings: two across, 4 rows sharing the column's height; the shortcut note moved into the 바로가기 버튼 dialog
        LinearLayout set=new LinearLayout(this);set.setOrientation(1);right.addView(set,new LinearLayout.LayoutParams(-1,-1));
        int mode=QuickEntryService.mode(this);
        settingRow(set,UiText.t("바로가기 버튼"),QuickEntryService.status(this),mode!=QuickEntryPolicy.OFF,new Runnable(){public void run(){quickEntry();}});
        final boolean hod=QuickEntryService.hideOnDash(this),button=mode==QuickEntryPolicy.FLOATING;   // only the edge button can step aside
        // a row whose switch it depends on is off: the tap says so instead of flipping a value the row does not show
        settingRow(set,UiText.t("계기판에서 숨김"),UiText.t(!button?"바로가기 버튼 필요":hod?"켬":"끔"),hod&&button,new Runnable(){public void run(){if(button)hideOnDash();else fail(UiText.t("바로가기 버튼 필요"));}});
        String star=StarKey.status(this);
        final boolean starOn=!star.equals(UiText.t("꺼짐"))&&!star.equals(UiText.t("확인 불가")),starRear=StarKey.rear(this),starToggle=QuickEntryPolicy.starLends(StarKey.toggle(this),starRear);
        settingRow(set,UiText.t("☆ 짧게"),star,starOn,new Runnable(){public void run(){starKey();}});
        // ☆ toggle: with the dashboard on screen ☆ does the stock function it had before; one tap, like 계기판에서 숨김
        settingRow(set,UiText.t("계기판에서는 ☆ 원래 기능"),UiText.t(!starOn?"☆ 짧게 먼저 켜기":starRear?"후방 카메라일 땐 안 씀":!starToggle?"끔":StarKey.lendable(this)?"켬":"켬 (☆ 원래 기능 없음)"),starOn&&starToggle,
            new Runnable(){public void run(){if(!starOn||starRear){fail(UiText.t(starOn?"후방 카메라일 땐 안 씀":"☆ 짧게 먼저 켜기"));return;}StarKey.toggle(HubActivity.this,!StarKey.toggle(HubActivity.this));render();}});
        // MODE (steering wheel) goes between the dashboard and one picked app; needs the stock MODE list empty (read here, shown in the row)
        final boolean modeOn=ModeKey.on(this);final int[] modeList=modeOn?ModeKey.list(this):null;
        settingRow(set,UiText.t("MODE 짧게"),ModeKey.status(this,modeOn,modeList),modeOn&&!QuickEntryPolicy.modeListBlocks(modeList),new Runnable(){public void run(){modeKey();}});
        // a held MODE opens My Apps or the rear camera instead
        final int modeHold=ModeKey.holdRear(this)?2:ModeKey.hold(this)?1:0;
        settingRow(set,UiText.t("MODE 길게"),UiText.t(!modeOn?"MODE 짧게 먼저 켜기":modeHold==2?"후방 카메라":modeHold==1?"내 앱":"짧게와 같음"),modeOn&&modeHold>0,
            new Runnable(){public void run(){if(!modeOn){fail(UiText.t("MODE 짧게 먼저 켜기"));return;}modeHoldKey(modeHold);}});
        int changed=StockChanges.count(this);
        settingRow(set,UiText.t("바꾼 순정 설정"),changed==0?UiText.t("모두 순정 그대로"):changed+UiText.t("개 변경됨 · 눌러서 확인"),changed>0,new Runnable(){public void run(){page="stock";render();}},false);
        // 차를 넘기기 전: dashboard and My Apps removed, ☆ and the edge button put back; two steps, the second a 3 s hold (SelfRemove)
        TextView remove=label(UiText.t("대시보드 앱 삭제"),15,MUT,false);remove.setGravity(android.view.Gravity.CENTER);remove.setBackgroundDrawable(look(CARD,0,12));
        remove.setSingleLine(true);remove.setEllipsize(android.text.TextUtils.TruncateAt.END);tap(remove,new Runnable(){public void run(){SelfRemove.ask(HubActivity.this);}});
        cell(gridRow(set,2),remove);
        // ponytail: 시동 안내 화면 건너뛰기 hidden (did not confirm the notice in the car); consentSkip() and ConsentSkip kept to retry
    }
    /** 카플레이 · 안드로이드 오토 바로 열기 (owner 12-27): a row under the 계기판 card, only while one is connected (read when this
     *  screen is drawn and again at the tap). The stock service opens it, and does nothing in a call, an emergency or with the rear camera on. */
    private int projection(){
        int dipo=-1;try{Object m=getSystemService("dipo");if(m!=null)dipo=((Integer)m.getClass().getMethod("getDiPOConnectStatus").invoke(m)).intValue();}
        catch(Exception e){/* not this unit */}catch(LinkageError e){/* the same */}
        return QuickEntryPolicy.projection(dipo,dipo==4?-1:ModeKey.gpmStatus(this));
    }
    private void openRow(final int projection){
        LinearLayout row=new LinearLayout(this);row.setBaselineAligned(false);
        TextView n=label(UiText.t(projection==QuickEntryPolicy.CARPLAY?"카플레이":"Android Auto"),13,MUT,false);n.setSingleLine(true);n.setGravity(android.view.Gravity.CENTER_VERTICAL);n.setPadding(4,8,0,0);row.addView(n,new LinearLayout.LayoutParams(-2,54));
        String[] names={"지도","재생 중","전화"};int[] modes=QuickEntryPolicy.openModes(projection);
        for(int i=0;i<modes.length;i++){final int mode=modes[i];
            card(row,UiText.t(names[i]),CARD,LINE,TXT,46,1,new Runnable(){public void run(){
                if(projection()!=projection){fail(UiText.t("연결 없음"));render();return;}
                sendBroadcast(new Intent(QuickEntryPolicy.openAction(projection)).putExtra("CarPlayMode",mode));
                android.util.Log.i("VNCarPlayHub","open "+QuickEntryPolicy.openAction(projection)+" "+mode);}});}
        content.addView(row);
    }
    /** 더 보기: the apps past the 6th, as a list to start one. */
    private void moreApps(final List<ResolveInfo> apps){
        String[] names=new String[apps.size()];for(int i=0;i<names.length;i++)names[i]=name(apps.get(i));
        new com.veloster.vehicle.Win(this).setItems(names,new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int which){
            launch(apps.get(which).activityInfo.packageName);}}).setNegativeButton(UiText.t("닫기"),null).show();
    }
    private void quickEntry(){
        final int[] modes={QuickEntryPolicy.FLOATING,QuickEntryPolicy.NOTIFICATION,QuickEntryPolicy.OFF};
        final int[] selected={2};int current=QuickEntryService.mode(this);
        for(int i=0;i<modes.length;i++)if(modes[i]==current)selected[0]=i;
        new com.veloster.vehicle.Win(this).setTitle(UiText.t("바로가기 버튼"))
            .setSingleChoiceItems(new String[]{UiText.t("버튼 + 알림"),UiText.t("알림만"),UiText.t("끄기")},selected[0],new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface dialog,int which){selected[0]=which;}
            })
            .setPositiveButton(UiText.t("저장 / Save"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface dialog,int which){
                boolean accepted=QuickEntryService.apply(HubActivity.this,modes[selected[0]]);render();
                if(!accepted)new com.veloster.vehicle.Win(HubActivity.this).setMessage(UiText.t("바로가기 시작 실패 · 설정·권한 확인")).setPositiveButton(UiText.t("확인"),null).show();
            }}).setNegativeButton(UiText.t("취소 / Cancel"),null)
            .setNeutralButton(UiText.t("설명 / Help"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface dialog,int which){
                new com.veloster.vehicle.Win(HubActivity.this).setMessage(UiText.t("가장자리 작은 버튼 · 짧게 = 계기판, 길게 = 내 앱 · 부팅 뒤에도 표시\n순정 홈에 없는 앱이라 처음엔 켜 두기")+"\n\n"+UiText.t("부팅 뒤 바로가기 버튼만 복원 · 끌어서 이동\n다른 앱 위 표시 불가 → 알림만\n강제 종료 뒤엔 내 앱을 열 때까지 복원 안 됨"))
                    .setPositiveButton(UiText.t("설정으로 / Back"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int n){quickEntry();}}).show();
            }}).show();
    }
    /** 계기판에서 숨김: the edge button steps aside while the dashboard is on screen. */
    private void hideOnDash(){QuickEntryService.hideOnDash(this,!QuickEntryService.hideOnDash(this));render();}   // one tap, like any switch
    private void starKey(){
        keyPick("☆ 짧게",new String[]{"끄기 (원래 기능)","계기판"},!StarKey.on(this)?0:StarKey.rear(this)?2:1,
            "☆ 길게(순정 설정)로 풀리면 여기서 다시 켜기\n'내 앱' 강제 종료 뒤엔 다시 열 때까지 안 될 수 있음",
            new Picked(){public void picked(int what){if(what==0)requestStar(false,StarKey.rear(HubActivity.this));else requestStar(true,what==2);}},new Runnable(){public void run(){starKey();}});
    }
    private void rearOn(int what){if(what==2)com.veloster.vehicle.Win.toast(this,UiText.t("계기판의 후방 보기도 켬"),true);}
    private interface Picked{void picked(int what);}
    /** What a button does: the choices given, and 후방 카메라 as the third where the dashboard has it. 후방 카메라 turns the dashboard's own
     *  후방 보기 on with it (it is what was just asked for, and said in the message); a dashboard that cannot: nothing is changed. */
    private void keyPick(final String title,String[] first,int now,final String help,final Picked done,final Runnable again){
        final boolean rear=QuickEntryPolicy.REAR_KEY;
        String[] names=new String[rear?3:2];for(int i=0;i<2;i++)names[i]=UiText.t(first[i]);if(rear)names[2]=UiText.t("후방 카메라");
        final int[] selected={Math.min(now,names.length-1)};
        new com.veloster.vehicle.Win(this).setTitle(UiText.t(title))
            .setSingleChoiceItems(names,selected[0],new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int which){selected[0]=which;}})
            .setPositiveButton(UiText.t("저장 / Save"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int n){
                if(selected[0]<2){done.picked(selected[0]);return;}
                RearCall.enable(HubActivity.this,new RearCall.Answer(){public void taken(boolean yes){
                    if(isFinishing())return;
                    if(yes)done.picked(2);else fail(UiText.t("후방 카메라 없음 · 계기판 업데이트"));}});}})
            .setNegativeButton(UiText.t("취소 / Cancel"),null)
            .setNeutralButton(UiText.t("설명 / Help"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int n){
                new com.veloster.vehicle.Win(HubActivity.this).setMessage((rear?UiText.t("후방 카메라 = 누르면 계기판과 함께 열기, 다시 누르면 닫고 보던 화면으로\n계기판의 후방 보기도 함께 켜짐")+"\n\n":"")+UiText.t(help))
                    .setPositiveButton(UiText.t("설정으로 / Back"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface e,int m){again.run();}}).show();}}).show();
    }
    /** MODE 버튼 → 계기판: the switch. Off needs nothing put back: the feature changes nothing on the unit. */
    private void modeKey(){
        final boolean on=ModeKey.on(this);
        keyPick("MODE 짧게",new String[]{"끄기 (원래 기능)","계기판 ↔ 고른 앱"},!on?0:ModeKey.rear(this)?2:1,
            "순정 MODE 목록이 비어 있어야 함\n켜 둔 동안 MODE 길게 → 순정 설정 화면 안 열림(순정 설정 메뉴에서)\n'내 앱' 강제 종료 뒤엔 다시 열 때까지 안 될 수 있음",
            new Picked(){public void picked(int what){if(what==0){ModeKey.set(HubActivity.this,false,ModeKey.rear(HubActivity.this),ModeKey.app(HubActivity.this));render();}else requestModeKey(what==2);rearOn(what);}},
            new Runnable(){public void run(){modeKey();}});
    }
    private void modeHoldKey(int now){
        keyPick("MODE 길게",new String[]{"짧게와 같음","내 앱"},now,"누르고 0.75초 뒤, 떼기 전에 열림",
            new Picked(){public void picked(int what){ModeKey.hold(HubActivity.this,what==1,what==2);render();rearOn(what);}},
            new Runnable(){public void run(){modeHoldKey(ModeKey.holdRear(HubActivity.this)?2:ModeKey.hold(HubActivity.this)?1:0);}});
    }
    /** On: the stock MODE list is read first and has to be empty (with sources in it MODE never reaches us); then the app
     *  MODE opens from the dashboard is picked from the launchable apps, starting on the one picked before or a phone
     *  projection app. A list that cannot be read does not stop the switch; its row then says so. */
    private void requestModeKey(boolean rear){
        int[] list=ModeKey.list(this);
        if(QuickEntryPolicy.modeListBlocks(list)){
            new com.veloster.vehicle.Win(this).setMessage(UiText.t("순정 MODE 목록에 소스 있음 · 순정 설정에서 모두 해제 뒤 켜기")+"\n\n"+QuickEntryPolicy.modeNames(list))
                .setPositiveButton(UiText.t("확인"),null).show();
            return;
        }
        if(rear){ModeKey.set(this,true,true,ModeKey.app(this));render();return;}   // no app to pick: MODE opens and closes the camera
        final List<ResolveInfo> apps=new ArrayList<ResolveInfo>();String current=ModeKey.app(this);
        for(ResolveInfo item:launchable())
            if(!"com.veloster.dashboard".equals(item.activityInfo.packageName)&&QuickEntryPolicy.modeListed(item.activityInfo.packageName,name(item),current))apps.add(item);
        if(apps.isEmpty()){fail(UiText.t("MODE로 열 앱 없음"));return;}   // the MODE list is not the home list's 목록 편집
        String[] names=new String[apps.size()];int picked=-1,projection=-1;
        for(int i=0;i<names.length;i++){
            String name=apps.get(i).activityInfo.packageName;
            names[i]=name(apps.get(i));if(names[i].length()==0)names[i]=name;   // the nameless app picked before, by its package
            if(name.equals(current))picked=i;
            if(projection<0&&QuickEntryPolicy.modeProjection(name))projection=i;
        }
        final int[] selected={picked>=0?picked:Math.max(0,projection)};
        new com.veloster.vehicle.Win(this).setTitle(UiText.t("계기판에서 MODE로 열 앱"))
            .setSingleChoiceItems(names,selected[0],new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int which){selected[0]=which;}})
            .setPositiveButton(UiText.t("켜기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int n){
                ModeKey.set(HubActivity.this,true,false,apps.get(selected[0]).activityInfo.packageName);render();}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    private void consentSkip(){
        new com.veloster.vehicle.Win(this).setTitle(UiText.t("시동 안내 화면 건너뛰기"))
            .setMessage(UiText.t("현재: ")+(ConsentSkip.enabled(this)?UiText.t("자동 확인"):UiText.t("그대로 표시"))+UiText.t("\n\n시동 안내·동의 화면 자동 [확인]\n매 시동마다: 바로가기(가장자리 버튼·알림) 켜 두기 · 끄면 내비 완전 재시작 때만"))
            .setPositiveButton(UiText.t("켜기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int n){ConsentSkip.set(HubActivity.this,true);render();}})
            .setNegativeButton(UiText.t("끄기"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int n){ConsentSkip.set(HubActivity.this,false);render();}})
            .setNeutralButton(UiText.t("취소"),null).show();
    }
    private void requestStar(boolean on,boolean rear){
        String result;StarKey.rear(this,rear);   // before the value moves: the toggle must not lend a ☆ that is to close the camera
        try{result=StarKey.set(this,on)?(on?(rear?UiText.t("☆ 짧게 → 후방 카메라")+"\n"+UiText.t("계기판의 후방 보기도 켬"):UiText.t("☆ 짧게 → 계기판")):UiText.t("☆ 원래 기능으로 되돌림"))
            :UiText.t("☆ 설정 안 됨 · 이 내비 미지원일 수 있음");}
        catch(Exception e){result=UiText.t("☆ 버튼 설정 실패: ")+e.getClass().getSimpleName();}
        render();
        new com.veloster.vehicle.Win(this).setMessage(result).setPositiveButton(UiText.t("확인"),null).show();
    }
    private void editApps(final List<ResolveInfo> all) {
        final boolean[] chosen = new boolean[all.size()]; String[] titles = new String[all.size()];
        Set<String> hidden=prefs.getStringSet("hidden",new HashSet<String>()), pinned=prefs.getStringSet("pinned",new HashSet<String>());
        for(int i=0;i<all.size();i++) {
            ResolveInfo r=all.get(i); boolean ordinary=(r.activityInfo.applicationInfo.flags & (ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))==0;
            chosen[i]=(ordinary || pinned.contains(r.activityInfo.packageName)) && !hidden.contains(r.activityInfo.packageName);
            titles[i]=name(r)+"  ("+r.activityInfo.packageName+")";
        }
        new com.veloster.vehicle.Win(this).setTitle(UiText.t("내 앱에 표시할 앱"))
            .setMultiChoiceItems(titles,chosen,new android.content.DialogInterface.OnMultiChoiceClickListener(){public void onClick(android.content.DialogInterface d,int i,boolean b){chosen[i]=b;}})
            .setPositiveButton(UiText.t("저장"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int n){
                Set<String> hide=new HashSet<String>(),pin=new HashSet<String>();
                for(int i=0;i<all.size();i++) if(chosen[i])pin.add(all.get(i).activityInfo.packageName);else hide.add(all.get(i).activityInfo.packageName);
                prefs.edit().putStringSet("hidden",hide).putStringSet("pinned",pin).commit();render();
            }}).setNegativeButton(UiText.t("취소"),null).show();
    }
    private void launch(String name) {
        Intent intent=getPackageManager().getLaunchIntentForPackage(name);
        if(intent==null){fail(UiText.t("실행할 화면 없음: ")+name);return;}
        try{startActivity(intent);}catch(Exception e){fail(UiText.t("실행 실패: ")+e.getClass().getSimpleName());}
    }
    private boolean accessible(ActivityInfo info){
        return info!=null&&info.enabled&&info.exported&&info.applicationInfo.enabled&&
            (info.permission==null||getPackageManager().checkPermission(info.permission,getPackageName())==PackageManager.PERMISSION_GRANTED);
    }
    private Intent available(Intent request){
        try{
            ActivityInfo info;
            if(request.getComponent()!=null)info=getPackageManager().getActivityInfo(request.getComponent(),0);
            else{ResolveInfo resolved=getPackageManager().resolveActivity(request,PackageManager.MATCH_DEFAULT_ONLY);info=resolved==null?null:resolved.activityInfo;}
            return accessible(info)?request:null;
        }catch(PackageManager.NameNotFoundException e){return null;}
    }
    private void open(Intent request,String name){
        if(available(request)==null){fail(name+UiText.t(" 화면 없음 또는 실행 불가"));return;}
        try{startActivity(request);}catch(RuntimeException e){fail(name+UiText.t(" 실행 실패: ")+e.getClass().getSimpleName());}
    }
    private void openDashboard(){
        Intent request=new Intent(Intent.ACTION_MAIN).setClassName("com.veloster.dashboard","com.veloster.dashboard.DashboardActivity");
        request.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        open(request,UiText.t("계기판"));
    }
    private void openEngineering(){
        open(new Intent(Intent.ACTION_MAIN).setClassName("com.hkmc.system.app.engineering","com.hkmc.system.app.engineering.EngineeringModeMainActivity"),UiText.t("엔지니어링 모드"));
    }
    private void openBluetooth(){
        page="bluetooth";render();
    }
    private void androidShortcut(String title,Intent... candidates){
        Intent chosen=null;for(Intent candidate:candidates){chosen=available(candidate);if(chosen!=null)break;}
        final Intent request=chosen;final String label=title;
        if(request==null){text(title+UiText.t(" · 이 기기에서 실행할 수 없음"));return;}
        add(content,title,new Runnable(){public void run(){open(request,label);}});
    }
    private Intent settingsScreen(String cls){return new Intent(Intent.ACTION_MAIN).setClassName("com.android.settings",cls);}
    private void androidAppsPage(){
        androidShortcut(UiText.t("안드로이드 설정"),settingsScreen("com.android.settings.Settings"));
        androidShortcut(UiText.t("앱 관리"),settingsScreen("com.android.settings.applications.ManageApplicationsList").setAction("android.settings.MANAGE_APPLICATIONS_SETTINGS"),new Intent("android.settings.MANAGE_APPLICATIONS_SETTINGS").setPackage("com.android.settings"));
        androidShortcut(UiText.t("저장공간"),settingsScreen("com.android.settings.deviceinfo.Memory").setAction("android.settings.INTERNAL_STORAGE_SETTINGS"),new Intent("android.settings.INTERNAL_STORAGE_SETTINGS").setPackage("com.android.settings"));
        androidShortcut(UiText.t("개발자 설정"),settingsScreen("com.android.settings.DevelopmentSettings").setAction("com.android.settings.APPLICATION_DEVELOPMENT_SETTINGS"),new Intent("com.android.settings.APPLICATION_DEVELOPMENT_SETTINGS").setPackage("com.android.settings"));
        int count=0;
        for(final ResolveInfo info:launchable()){
            if((info.activityInfo.applicationInfo.flags & (ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))==0)continue;
            if("com.android.settings".equals(info.activityInfo.packageName)||"com.hkmc.app.nmode.ui".equals(info.activityInfo.packageName)||"com.hkmc.system.app.engineering".equals(info.activityInfo.packageName))continue;
            if("com.android.providers.downloads.ui".equals(info.activityInfo.packageName)||"com.android.providers.downloads".equals(info.activityInfo.packageName))continue;
            count++;String shown=name(info);if(shown.length()==0)shown=info.activityInfo.packageName;   // an app without a label still gets a name
            add(content,shown,new Runnable(){public void run(){
                open(new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(info.activityInfo.packageName,info.activityInfo.name)),name(info));
            }});
        }
        if(count==0)text(UiText.t("실행 가능한 기본 앱 없음"));
        text(UiText.t("외부 실행 허용된 기본 앱만"));
    }
    private void usbDebug(){
        new com.veloster.vehicle.Win(this).setTitle(UiText.t("USB 디버깅"))
            .setMessage(UsbDebugControl.status()+UiText.t("\nON: PC용 USB 디버깅\nOFF: 일반 USB · PC 연결 끊길 수 있음\n개발자 설정 USB 토글과 별개")+usbAtBootNote())
            .setPositiveButton("ON",new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int n){requestUsb(true);}})
            .setNegativeButton("OFF",new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int n){requestUsb(false);}})
            .setNeutralButton(UiText.t("닫기"),null).show();
    }
    private void confirmReboot(){
        if(rebootDialog!=null)return;
        final long ticket=rebootRequest.arm();
        if(ticket<0){fail(UiText.t("재시작 이미 요청됨"));return;}
        rebootDialog=new com.veloster.vehicle.Win(this).setTitle(UiText.t("내비게이션 재시작"))
            .setMessage(UiText.t("내비 재시작 · 화면·음악·PC 연결 잠시 끊김 · 정차 중에"))
            .setPositiveButton(UiText.t("재시작"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int n){requestReboot(ticket);}})
            .setNegativeButton(UiText.t("취소"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int n){rebootRequest.cancel();}}).create();
        rebootDialog.setOnCancelListener(new android.content.DialogInterface.OnCancelListener(){public void onCancel(android.content.DialogInterface d){rebootRequest.cancel();}});
        rebootDialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener(){public void onDismiss(android.content.DialogInterface d){rebootDialog=null;}});
        rebootDialog.show();
    }
    private void requestReboot(final long ticket){
        new Thread(new Runnable(){public void run(){
            String result;
            try{result=rebootRequest.request(ticket)?UiText.t("재시작 요청 보냄"):UiText.t("재시작 취소됨");}
            catch(Exception e){Log.e(TAG,"Reboot request failed",e);result=UiText.t("재시작 요청 실패: ")+e.getClass().getSimpleName();}
            catch(LinkageError e){Log.e(TAG,"Reboot API unavailable",e);result=UiText.t("재시작 사용 불가");}
            final String answer=result;
            runOnUiThread(new Runnable(){public void run(){if(!isFinishing())new com.veloster.vehicle.Win(HubActivity.this).setMessage(UiText.t(answer)).setPositiveButton(UiText.t("확인"),null).show();}});
        }},"vn-reboot-request").start();
    }
    private void requestUsb(final boolean on){
        if(usbBusy)return;usbBusy=true;
        new Thread(new Runnable(){public void run(){String result;
            try{boolean now=UsbDebugControl.immediate();
                result=!UsbDebugControl.request(HubActivity.this,on)?UiText.t("USB 모드 전환 거부됨")
                    :now?UiText.t("USB 디버깅 ")+(on?"ON":"OFF")+UiText.t(" 전환 요청 완료 · PC 연결은 따로 확인")
                    :on?UiText.t("USB 디버깅 켜는 중 · 몇 초 뒤 PC 연결 · 내비 재시작하면 일반 USB(CarPlay)")
                    :UiText.t("USB 디버깅 끄는 중 · 안 끊기면 시동 다시");}
            catch(Exception e){result=UiText.t("USB 모드 전환 실패: ")+e.getClass().getSimpleName();}
            final String answer=on?result:result+usbAtBootNote();usbBusy=false;
            runOnUiThread(new Runnable(){public void run(){if(!isFinishing())new com.veloster.vehicle.Win(HubActivity.this).setMessage(answer).setPositiveButton(UiText.t("확인"),null).show();}});
        }},"vn-usb-mode").start();
    }
    private String versionOf(String name){try{return getPackageManager().getPackageInfo(name,0).versionName;}catch(Exception e){return null;}}
    static String prop(String key){
        try{return (String)Class.forName("android.os.SystemProperties").getMethod("get",String.class,String.class).invoke(null,key,"");}catch(Exception e){return "";}
    }
    private volatile boolean logBusy;
    /** 로그 저장: the status, the versions and our two apps' recent logcat (SupportLog filters and masks) to the USB stick.
     *  logcat -d only (no dumpsys: a big dumpsys once stalled system_server and dropped Bluetooth). */
    private void saveLog(){
        if(logBusy)return;logBusy=true;
        final String head=SupportLog.status(versionOf(SupportLog.DASHBOARD),versionOf(getPackageName()),StockChanges.count(this),prop("sys.usb.config"));
        new Thread(new Runnable(){public void run(){String result;FileOutputStream out=null;File saved=null;
            try{
                java.util.Date now=new java.util.Date();
                // USB first: with no writable stick, answer at once instead of reading logcat for ~18 s (12-07 car test).
                for(String root:com.veloster.carplayhub.usb.UsbInstaller.ROOTS){
                    File dir=new File(root);if(!dir.isDirectory())continue;
                    File f=new File(dir,SupportLog.fileName(now));
                    try{out=new FileOutputStream(f);saved=f;break;}
                    catch(java.io.IOException e){Log.w(TAG,"log save: "+root+" not writable");}
                }
                if(out==null)throw new java.io.FileNotFoundException("no usb");
                runOnUiThread(new Runnable(){public void run(){com.veloster.vehicle.Win.toast(HubActivity.this,UiText.t("로그 모으는 중…"),false);}});
                Set<String> pids=new HashSet<String>();
                android.app.ActivityManager am=(android.app.ActivityManager)getSystemService(Context.ACTIVITY_SERVICE);
                List<android.app.ActivityManager.RunningAppProcessInfo> running=am==null?null:am.getRunningAppProcesses();
                if(running!=null)for(android.app.ActivityManager.RunningAppProcessInfo p:running)
                    if(p.processName.startsWith(SupportLog.DASHBOARD)||p.processName.startsWith(getPackageName()))pids.add(String.valueOf(p.pid));
                java.util.ArrayDeque<String> lines=new java.util.ArrayDeque<String>();
                Process logcat=new ProcessBuilder("logcat","-d","-v","threadtime").redirectErrorStream(true).start();
                try{java.io.BufferedReader in=new java.io.BufferedReader(new java.io.InputStreamReader(logcat.getInputStream(),"UTF-8"));
                    for(String l;(l=in.readLine())!=null;){
                        if(!SupportLog.ours(l,pids))continue;l=SupportLog.scrub(l);if(l==null)continue;
                        lines.addLast(l);if(lines.size()>SupportLog.MAX_LINES)lines.removeFirst();
                    }
                }finally{logcat.destroy();}
                StringBuilder b=new StringBuilder();
                b.append(UiText.t("저장 시각")).append(": ").append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",java.util.Locale.US).format(now)).append('\n')
                 .append(head).append('\n').append("Android ").append(android.os.Build.VERSION.RELEASE).append(" / ").append(android.os.Build.DISPLAY).append(" / ").append(android.os.Build.PRODUCT).append('\n')
                 .append("logcat: ").append(lines.size()).append(" lines\n\n");
                for(String l:lines)b.append(l).append('\n');
                try{out.write(b.toString().getBytes("UTF-8"));out.getFD().sync();}finally{out.close();out=null;}
                result=UiText.t("저장됨: ")+saved.getPath()+"\n"+UiText.t("문의 때 이 파일 첨부 · 연락처·메시지·위치 좌표 지움");
            }catch(java.io.FileNotFoundException e){result=UiText.t("USB 메모리(FAT32) 없음 · 꽂고 다시");}
            catch(Exception e){result=UiText.t("로그 저장 실패: ")+e.getClass().getSimpleName();
                if(out!=null){try{out.close();}catch(java.io.IOException ignored){}saved.delete();}}
            final String answer=result;logBusy=false;
            runOnUiThread(new Runnable(){public void run(){if(!isFinishing())new com.veloster.vehicle.Win(HubActivity.this).setMessage(answer).setPositiveButton(UiText.t("확인"),null).show();}});
        }},"vn-log-save").start();
    }
    /** 바꾼 순정 설정: each OEM setting this app changes, read live, with a button to put it back (StockChanges). */
    private void stockPage(){
        text(UiText.t("바꿀 수 있는 순정 설정 · 지금 실제 값 · [되돌리기] = 순정 값"));
        for(final StockChanges.Change change:StockChanges.ALL){
            heading(content,change.name());
            Boolean on=change.changed(this);
            String note=change.state(this);
            if(change==StockChanges.USB)note+=usbAtBootNote();
            text(note);
            if(change==StockChanges.NOTICE&&StockChanges.NOTICE.canOff(this))add(content,UiText.t("계기판에서 끄기"),new Runnable(){public void run(){if(!StockChanges.NOTICE.off(HubActivity.this))fail(UiText.t("바꾸기 실패"));render();}});
            if(!Boolean.TRUE.equals(on))continue;
            if(!change.automatic()){add(content,UiText.t("복구 화면 열기"),new Runnable(){public void run(){page="radio";render();}});continue;}
            add(content,UiText.t("되돌리기"),new Runnable(){public void run(){restoreStock(change);}});
        }
    }
    private void restoreStock(final StockChanges.Change change){
        if(busy)return;busy=true;
        new Thread(new Runnable(){public void run(){String result;
            try{result=change.restore(HubActivity.this)?UiText.t("순정 값으로 되돌림"):UiText.t("되돌리기 거부됨");}
            catch(Exception e){result=UiText.t("되돌리기 실패: ")+e.getClass().getSimpleName();}
            if(change==StockChanges.USB)result+=usbAtBootNote();
            final String answer=result;
            runOnUiThread(new Runnable(){public void run(){busy=false;if(!isFinishing()){render();new com.veloster.vehicle.Win(HubActivity.this).setMessage(answer).setPositiveButton(UiText.t("확인"),null).show();}}});
        }},"vn-stock-restore").start();
    }
    private void radioPage() {
        text(UiText.t("정차 중에 · 여는 것만으론 무선 설정 안 바뀜"));
        status = Look.note(this, ""); content.addView(status);
        add(content,UiText.t("상태 새로 확인"),new Runnable(){public void run(){inspect();}});
        add(content,UiText.t("시험 핫스팟 켜기"),new Runnable(){public void run(){confirm(true);}});
        add(content,UiText.t("시험 접속정보 보기"),new Runnable(){public void run(){credentials();}});
        add(content,UiText.t("기존 무선 설정으로 복구"),new Runnable(){public void run(){confirm(false);}});
        inspect();
    }
    private void confirm(final boolean start) {
        new com.veloster.vehicle.Win(this).setTitle(start?UiText.t("시험 핫스팟 켜기"):UiText.t("기존 설정 복구"))
            .setMessage(start?UiText.t("AP·Wi-Fi 설정 백업 뒤 VN-CarPlay 핫스팟 요청 · Wi-Fi 끊길 수 있음 · 정차 중에만"):UiText.t("DiPlay 연결 먼저 종료 · 시험 AP 끄고 백업한 AP·Wi-Fi 복원"))
            .setPositiveButton(start?UiText.t("켜기"):UiText.t("복구"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int n){operate(start);}})
            .setNegativeButton(UiText.t("취소"),null).show();
    }
    private byte[] pack(WifiConfiguration c) {
        if(c==null)return null; Parcel p=Parcel.obtain();try{c.writeToParcel(p,0);return p.marshall();}finally{p.recycle();}
    }
    private WifiConfiguration unpack(byte[] data) {
        if(data==null)return null; Parcel p=Parcel.obtain();try{p.unmarshall(data,0,data.length);p.setDataPosition(0);
            android.os.Parcelable.Creator<?> c=(android.os.Parcelable.Creator<?>)WifiConfiguration.class.getField("CREATOR").get(null);
            return (WifiConfiguration)c.createFromParcel(p);
        }catch(Exception e){throw new IllegalStateException("Cannot read saved AP config",e);}finally{p.recycle();}
    }
    private Object invoke(String name,Class<?>[] types,Object... args)throws Exception{
        if(wifi==null)throw new IllegalStateException("WifiManager unavailable");
        return WifiManager.class.getMethod(name,types).invoke(wifi,args);
    }
    private final RadioTrial.Radio radio = new RadioTrial.Radio(){
        public int wifiState(){if(wifi==null)return -1;return wifi.getWifiState();}
        public int apState()throws Exception{return ((Integer)invoke("getWifiApState",new Class<?>[0])).intValue();}
        public byte[] config()throws Exception{return pack((WifiConfiguration)invoke("getWifiApConfiguration",new Class<?>[0]));}
        public boolean wifi(boolean on){return wifi.setWifiEnabled(on);}
        public boolean ap(byte[] c,boolean on)throws Exception{return Boolean.TRUE.equals(invoke("setWifiApEnabled",new Class<?>[]{WifiConfiguration.class,Boolean.TYPE},unpack(c),Boolean.valueOf(on)));}
        public boolean config(byte[] c)throws Exception{return Boolean.TRUE.equals(invoke("setWifiApConfiguration",new Class<?>[]{WifiConfiguration.class},unpack(c)));}
        public boolean noWifiInterfaces()throws Exception{
            Enumeration<NetworkInterface> all=NetworkInterface.getNetworkInterfaces();
            if(all==null)throw new IllegalStateException("Cannot enumerate interfaces");
            while(all.hasMoreElements()){
                String name=all.nextElement().getName();
                if(name.matches("(?i)(?:wlan|ap|softap|swlan|p2p).*"))return false;
            }
            return true;
        }
    };
    private final RadioTrial.Store store = new RadioTrial.Store(){
        public RadioTrial.Snapshot load(){String b=prefs.getString("backup",null);return b==null?null:new RadioTrial.Snapshot(prefs.getBoolean("wifi_before",false),Base64.decode(b,Base64.NO_WRAP));}
        public boolean save(RadioTrial.Snapshot s){return prefs.edit().putString("backup",Base64.encodeToString(s.config(),Base64.NO_WRAP)).putBoolean("wifi_before",s.wifiOn).commit();}
        public boolean clear(){return prefs.edit().remove("backup").remove("wifi_before").commit();}
    };
    private final RadioTrial.Clock clock = new RadioTrial.Clock(){public long now(){return SystemClock.elapsedRealtime();}public void sleep(long n)throws Exception{Thread.sleep(n);}};
    private void operate(final boolean start) {
        if(busy){status.setText(UiText.t("처리 중"));return;} busy=true;
        new Thread(new Runnable(){public void run(){
            String result;
            try {
                byte[] config=null;
                if(start && store.load()==null && radio.apState()==11) {
                    WifiConfiguration old=unpack(radio.config());
                    if(old!=null){
                        WifiConfiguration trial=unpack(pack(old));trial.SSID=trialSsid;trial.preSharedKey=password();
                        int key=WifiConfiguration.KeyMgmt.class.getField("WPA2_PSK").getInt(null);
                        trial.allowedKeyManagement.clear();trial.allowedKeyManagement.set(key);config=pack(trial);
                    }
                }
                RadioTrial control=new RadioTrial(radio,store,clock);result=start?control.start(config):control.restore();
            }catch(Exception e){result=UiText.t("처리 실패: ")+e.getClass().getSimpleName()+UiText.t(" · 백업 남았으면 원상복구");Log.e(TAG,"operation failed: "+e.getClass().getSimpleName());}
            final String answer=result;busy=false;
            runOnUiThread(new Runnable(){public void run(){if(!isFinishing()){render();new com.veloster.vehicle.Win(HubActivity.this).setMessage(UiText.t(answer)).setPositiveButton(UiText.t("확인"),null).show();}}});
        }},"vn-radio-trial").start();
    }
    private String password() {
        String p=prefs.getString("trial_password",null);
        if(p==null){p="vn"+UUID.randomUUID().toString().replace("-","").substring(0,12);if(!prefs.edit().putString("trial_password",p).commit())throw new IllegalStateException("Cannot save trial secret");}
        return p;
    }
    private void credentials() {
        String p=prefs.getString("trial_password",null);
        if(p==null || !prefs.contains("backup")){text(UiText.t("시험 백업 없음 · 핫스팟 접속정보는 차량 설정에서"));return;}
        new com.veloster.vehicle.Win(this).setTitle(UiText.t("DiPlay와 iPhone에 입력"))
            .setMessage("SSID: "+trialSsid+UiText.t("\n비밀번호: ")+p+UiText.t("\n\nAP·IP는 상태와 iPhone에서 따로 확인"))
            .setPositiveButton(UiText.t("닫기"),null).show();
    }
    private void inspect() {
        if(busy)return;
        try {
            Map<String,Object> r=new LinkedHashMap<String,Object>();r.put("package",getPackageName());r.put("sdk",android.os.Build.VERSION.SDK_INT);
            r.put("hardware",android.os.Build.HARDWARE);r.put("timestamp_ms",System.currentTimeMillis());
            r.put("wifi_feature",getPackageManager().hasSystemFeature("android.hardware.wifi"));
            r.put("wifi_state",radio.wifiState());r.put("restore_pending",prefs.contains("backup"));
            try{r.put("ap_state",radio.apState());r.put("ap_config_readable",radio.config()!=null);}catch(Exception e){r.put("ap_error",e.getClass().getSimpleName());}
            try{
                BluetoothAdapter b=BluetoothAdapter.getDefaultAdapter();r.put("bluetooth_adapter",b!=null);
                if(b!=null){r.put("bluetooth_enabled",b.isEnabled());r.put("bonded_count",b.getBondedDevices().size());}
                r.put("rfcomm_connected_tested",false);
            }catch(Exception e){r.put("bluetooth_error",e.getClass().getSimpleName());}
            List<Object> nets=new ArrayList<Object>();try{Enumeration<NetworkInterface> interfaces=NetworkInterface.getNetworkInterfaces();
            while(interfaces!=null && interfaces.hasMoreElements()){
                NetworkInterface n=interfaces.nextElement();Map<String,Object> x=new LinkedHashMap<String,Object>();x.put("name",n.getName());List<String> addresses=new ArrayList<String>();
                for(Enumeration<InetAddress> a=n.getInetAddresses();a.hasMoreElements();)addresses.add(a.nextElement().getHostAddress());
                x.put("addresses",addresses);nets.add(x);
            }
            }catch(Exception e){r.put("interface_error",e.getClass().getSimpleName());}
            r.put("interfaces",nets);List<String> decoders=new ArrayList<String>();
            try{for(int i=0;i<MediaCodecList.getCodecCount();i++){MediaCodecInfo c=MediaCodecList.getCodecInfoAt(i);if(!c.isEncoder())for(String t:c.getSupportedTypes())if("video/avc".equals(t))decoders.add(c.getName());}}
            catch(Exception e){r.put("decoder_error",e.getClass().getSimpleName());}
            r.put("h264_decoders",decoders);r.put("video_decode_tested",false);
            String result=json(r);status.setText(result.replace(",\"",",\n\""));Log.i(TAG,"inspection "+result);
            File folder=getExternalFilesDir(null);if(folder==null)folder=getFilesDir();folder.mkdirs();
            FileOutputStream file=new FileOutputStream(new File(folder,"report.json"));try{file.write(result.getBytes("UTF-8"));}finally{file.close();}
        }catch(Exception e){status.setText(UiText.t("상태 확인 실패: ")+e.getClass().getSimpleName());}
    }
    private static String json(Object value) {
        if(value==null)return "null";
        if(value instanceof Number || value instanceof Boolean)return value.toString();
        StringBuilder b=new StringBuilder();
        if(value instanceof Map){
            b.append('{');for(Object item:((Map<?,?>)value).entrySet()){
                Map.Entry<?,?> e=(Map.Entry<?,?>)item;if(b.length()>1)b.append(',');b.append(json(e.getKey())).append(':').append(json(e.getValue()));
            }return b.append('}').toString();
        }
        if(value instanceof Iterable){b.append('[');for(Object item:(Iterable<?>)value){if(b.length()>1)b.append(',');b.append(json(item));}return b.append(']').toString();}
        b.append('"');for(char c:value.toString().toCharArray()){
            if(c=='"' || c=='\\')b.append('\\').append(c);
            else if(c<32)b.append(String.format("\\u%04x",(int)c));else b.append(c);
        }return b.append('"').toString();
    }
}
