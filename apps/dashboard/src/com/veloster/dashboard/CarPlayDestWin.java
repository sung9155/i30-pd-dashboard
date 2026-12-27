package com.veloster.dashboard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.veloster.i18n.UiText;
import com.veloster.vehicle.Look;
import com.veloster.vehicle.Win;
import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/** 진단 → 개발자 항목 → 카플레이 목적지 시험: the window. The stock services are asked once a second on a thread of its own, for
 *  WATCH_MS from the opening and from each press (CarPlay is in front then); the window closes with it. The iPhone takes the USB port adb needs, so what
 *  happened goes to FILE too: the button's number and the state, never the address. */
public final class CarPlayDestWin {
    public interface Host{
        /** RearGate's answer with our own signals (as 후방 보기), for this connect status. Any thread. */
        String blocked(int dipo,RearGate.Stock stock);
    }
    public static final String FILE="carplay_dest.log";
    private static final long WATCH_MS=600000,MAX_B=32768;
    private static final ArrayDeque<String> LINES=new ArrayDeque<String>();
    private static CarPlayDestWin up;

    private final Activity activity;private final Host host;private final AlertDialog win;private final Handler ui=new Handler(),work;
    private final TextView state,log;private final Button[] go=new Button[CarPlayDest.NAMES.length];
    private int dipo=-9,guide=-9;private volatile long until=SystemClock.elapsedRealtime()+WATCH_MS;private RearStock stock;private volatile boolean sent;

    public static void show(Activity a,Host h){if(up!=null)up.end();up=new CarPlayDestWin(a,h);}

    private CarPlayDestWin(Activity a,Host h){
        activity=a;host=h;float dp=a.getResources().getDisplayMetrics().density;int p=(int)(12*dp);
        LinearLayout box=new LinearLayout(a),row=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(p,0,p,0);
        state=line(a,Look.TEXT);log=line(a,Look.TEXT2);log.setMinLines(4);
        box.addView(state);box.addView(row);box.addView(log);
        for(int i=0;i<go.length;i++){final int k=i;Button b=go[i]=new Button(a);b.setText(UiText.t(CarPlayDest.NAMES[i]));Win.pill(b,Look.S2,Look.TEXT,dp);b.setSingleLine();b.setPadding(0,0,0,0);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,(int)(48*dp),1);lp.setMargins(i==0?0:(int)(8*dp),p,0,p);row.addView(b,lp);allow(b,false);
            b.setOnClickListener(new View.OnClickListener(){public void onClick(View v){for(Button x:go)allow(x,false);work.post(new Runnable(){public void run(){press(k);}});}});}
        win=new Win(a).setTitle(UiText.t("카플레이 목적지 시험")).setView(box).setPositiveButton(UiText.t("닫기"),null).create();
        HandlerThread t=new HandlerThread("vn-cpdest");t.start();work=new Handler(t.getLooper());
        win.setOnDismissListener(new android.content.DialogInterface.OnDismissListener(){public void onDismiss(android.content.DialogInterface d){
            if(!sent)until=0;}});
        win.show();work.post(look);
    }
    private static TextView line(Activity a,int color){TextView t=new TextView(a);t.setTextColor(color);t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,16*a.getResources().getDisplayMetrics().density);return t;}
    private static void allow(Button b,boolean on){b.setEnabled(on);b.setAlpha(on?1:.4f);}
    private void end(){until=0;try{win.dismiss();}catch(RuntimeException e){/* its activity is gone */}}

    private final Runnable look=new Runnable(){public void run(){
        final String no=ask();final String s=UiText.t("카플레이")+": "+UiText.t(dipo==4?"연결됨":dipo<0?"모름":"연결 안 됨")+"   ·   "+UiText.t("길 안내")+": "+UiText.t(CarPlayDest.guide(guide))
            +"\n"+(no==null?UiText.t("목적지: 서울시청"):UiText.t(no));
        final String l=lines();
        ui.post(new Runnable(){public void run(){if(!win.isShowing())return;state.setText(s);log.setText(l);for(Button b:go)allow(b,no==null);}});
        if(SystemClock.elapsedRealtime()<until&&!activity.isFinishing())work.postDelayed(this,1000);else{work.getLooper().quit();ui.post(new Runnable(){public void run(){end();}});}
    }};
    /** What stands against a press now; a change of the connection or the guidance is noted. */
    private String ask(){
        int d=-1,g=-1;
        try{Object m=activity.getApplicationContext().getSystemService("dipo");
            if(m!=null){d=(Integer)m.getClass().getMethod("getDiPOConnectStatus").invoke(m);
                Object mode=m.getClass().getMethod("getCurrentDiPOMode").invoke(m);if(mode!=null)g=(Integer)mode.getClass().getMethod("getTurnByTurn").invoke(mode);}}
        catch(Exception e){if(dipo==-9)Log.w("VehicleDash","CPDEST "+e);}
        catch(LinkageError e){if(dipo==-9)Log.w("VehicleDash","CPDEST "+e);}
        if(d!=dipo||g!=guide)note("carplay "+d+", guide "+g);dipo=d;guide=g;
        if(stock==null)stock=new RearStock(activity.getApplicationContext());return host.blocked(d,stock.all());
    }
    private void press(final int k){
        final String no=ask();
        if(no!=null){note("button "+(k+1)+" blocked: "+no);return;}   // the next look shows it
        until=SystemClock.elapsedRealtime()+WATCH_MS;sent=true;
        ui.post(new Runnable(){public void run(){
            try{activity.startActivity(new Intent().setClassName("com.daudio.app.dipo","com.daudio.app.dipo.ui.DipoActivity").setFlags(0x34000000)
                    .putExtra("CarPlayMode",4).putExtra("UVO_URL",CarPlayDest.url(k)));note("button "+(k+1)+" sent");}
            catch(RuntimeException e){note("button "+(k+1)+" failed: "+e.getClass().getSimpleName());}}});
    }
    private static String lines(){synchronized(LINES){StringBuilder b=new StringBuilder();for(String s:LINES)b.append(b.length()==0?"":"\n").append(s);return b.toString();}}
    private static void note(String s){
        Log.i("VehicleDash","CPDEST "+s);Date now=new Date();
        synchronized(LINES){
            LINES.add(new SimpleDateFormat("HH:mm:ss",Locale.US).format(now)+"  "+s);while(LINES.size()>4)LINES.poll();
            try{File dir=new File(Environment.getExternalStorageDirectory(),"i30dashboard"),f=new File(dir,FILE);dir.mkdirs();
                FileWriter w=new FileWriter(f,f.length()<MAX_B);
                try{w.write(new SimpleDateFormat("MM-dd HH:mm:ss",Locale.US).format(now)+" "+s+"\n");}finally{w.close();}}
            catch(java.io.IOException e){Log.w("VehicleDash","CPDEST file: "+e);}
        }
    }
}
