package com.i30pd.seconddisplay;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.veloster.diagnostics.CarCrash;
import com.veloster.diagnostics.Report;
import com.veloster.vehicle.PhoneText;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;

/** 문제 알리기 (설정 → 연결 · 기록) and the notice after a crash. What goes is shown first (masked: Report.mask), a line of
 *  the user's own may be added; 보내기 posts it to the owner's form (kept and sent later without a network) or, until the
 *  form's values are set (Report.FORM_ID), opens the share sheet; 다른 방법 is the share sheet. Nothing leaves the phone
 *  before a button is pressed. The records live in files/report (Report: bounded, the oldest first out). */
final class ReportUi {
    private ReportUi(){}
    static final String APP="i30 보조화면";
    /** The form's address; the test path's local stand-in (--es sim .. --es formurl http://10.0.2.2:PORT/) when set. */
    static volatile String url;
    static String formUrl(){String u=url;return u!=null?u:Report.formUrl();}
    /** Where the answers are looked for; the test path's stand-in (--es answerurl) is asked at every start. */
    static volatile String answers;
    /** After a crash at the start (ReportActivity): the car's product as last kept, without reading the settings in; null when none. */
    static String[] keptCar(Context c){
        String s=c.getSharedPreferences("sd",0).getString("car_cfg","");
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("\"car_product\":\"([a-z0-9_]{1,20})\"").matcher(s);
        return m.find()?new String[]{"차종: "+m.group(1)}:null;
    }
    static File dir(Context c){return new File(c.getFilesDir(),"report");}
    static String version(Context c){
        try{android.content.pm.PackageInfo p=c.getPackageManager().getPackageInfo(c.getPackageName(),0);return p.versionName+" ("+p.versionCode+")";}
        catch(Exception e){return "?";}
    }
    static String device(){return Report.device(Build.MANUFACTURER,Build.MODEL,Build.VERSION.RELEASE,Build.VERSION.SDK_INT);}
    /** This app's own lines in the system log (an app reads only its own since Android 4.1), the newest last. */
    static String logcat(){
        try{Process p=Runtime.getRuntime().exec(new String[]{"logcat","-d","-v","time","-t","2000"});
            try{BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream(),"UTF-8"));StringBuilder b=new StringBuilder();
                for(String l;(l=r.readLine())!=null&&b.length()<400000;)b.append(l).append('\n');
                return b.toString();}
            finally{p.destroy();}}
        catch(IOException|RuntimeException e){return "기록 읽기 실패: "+e+"\n";}
    }
    /** A crash record newer than the last one noticed, marked noticed: 0 none, 1 a crash, 2 a crash right at the start. */
    static int fresh(Context c){
        SharedPreferences p=c.getSharedPreferences("report",0);File f=Report.unseen(dir(c),p.getLong("seen",0));
        if(f==null)return 0;
        p.edit().putLong("seen",Report.when(f)).apply();return Report.atStart(f)?2:1;
    }
    /** The car app's crash · stall records (CarCrash) the phone got, kept until they go with a report. */
    static File carDir(Context c){return new File(dir(c),"car");}
    static int carCount(Context c){return CarCrash.kept(carDir(c)).length;}
    /** A car line's records (Frame.CRASH, each connection): the ones not had yet kept; how many came new. */
    static int carTake(Context c,java.util.List<java.util.Map<String,Object>> l){
        SharedPreferences p=c.getSharedPreferences("report",0);long seen=p.getLong("car_seen",0);
        int n=0;if(l!=null)for(java.util.Map<String,Object> m:l){Object id=m.get("id");if(id instanceof Number&&((Number)id).longValue()>seen)n++;}
        if(n==0)return 0;
        p.edit().putLong("car_seen",CarCrash.take(carDir(c),l,seen)).apply();return n;
    }
    /** The report dialog. state: the app's own lines (the car link ..), head: a line over it (after a crash), closed: when
     *  the dialog goes, whatever was pressed. The log and the records are read off the screen thread. */
    static void open(final Activity a,final String[] state,final String head,final Runnable closed){
        new Thread("report-read"){public void run(){
            final SharedPreferences p=a.getSharedPreferences("report",0);final long logAt=System.currentTimeMillis(),carSeen=p.getLong("car_seen",0);
            final File[] phone=Report.crashes(dir(a),version(a));final String crashes=Report.crashText(phone),log=Report.clip(Report.since(logcat(),cut(p.getLong("log_from",0),logAt)),Report.MAX_BYTES);
            final File[] car=CarCrash.kept(carDir(a));final String[] carText=new String[car.length];
            for(int i=0;i<car.length;i++)try{carText[i]=Report.read(car[i]);}catch(IOException e){carText[i]="";}
            final Runnable clear=new Runnable(){public void run(){   // 신고 뒤 삭제 (owner 12-11): what the dialog showed, picked or not, once the form took it
                for(File f:phone)f.delete();for(File f:car)f.delete();
                p.edit().putLong("log_from",logAt).putLong("car_clear",Math.max(carSeen,p.getLong("car_clear",0))).apply();}};
            a.runOnUiThread(new Runnable(){public void run(){if(!a.isFinishing())show(a,state,head,closed,crashes,car,carText,log,clear);}});}}.start();
    }
    /** The log_from time as logcat -v time's stamp, null (the whole log) when none or not this year. ponytail: no year in the
     *  stamp, so a report of December leaves January's log whole. */
    static String cut(long from,long now){
        if(from<=0)return null;
        java.text.SimpleDateFormat y=new java.text.SimpleDateFormat("yyyy",java.util.Locale.US);
        if(!y.format(new java.util.Date(from)).equals(y.format(new java.util.Date(now))))return null;
        return new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS",java.util.Locale.US).format(new java.util.Date(from));
    }
    /** The car still sends records the phone reported (each connection's line): the command to delete them there, else null. */
    static String carClear(Context c,java.util.List<java.util.Map<String,Object>> l){
        long to=c.getSharedPreferences("report",0).getLong("car_clear",0);
        if(to>0&&l!=null)for(java.util.Map<String,Object> m:l){Object id=m.get("id");if(id instanceof Number&&((Number)id).longValue()<=to)return CarCrash.clearLine(to);}
        return null;
    }
    /** What goes is picked (오류 자동 첨부, owner 12-11): each car record, the phone's own crash records, the phone's log, all on
     *  at first; the text below is what 보내기 sends. Once the form took it, clear deletes the records shown (신고 뒤 삭제). */
    private static void show(final Activity a,final String[] state,String head,final Runnable closed,final String crashes,final File[] car,final String[] carText,final String log,final Runnable clear){
        float dp=a.getResources().getDisplayMetrics().density;
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);
        final String no=Report.number();final Sheet s=new Sheet(a,"문제 신고");
        final LinearLayout mine=new LinearLayout(a);mine.setOrientation(LinearLayout.VERTICAL);mine(s,mine);
        boolean came=Report.fresh(dir(a))>0;if(came)box.addView(mine);   // an answer not read yet: on top
        final EditText note=new EditText(a);note.setHint("설명 (선택)");note.setSingleLine(true);box.addView(note);
        final CheckBox[] carPick=new CheckBox[car.length];
        for(int i=car.length-1;i>=0;i--){carPick[i]=check(a,box,"차 오류: "+CarCrash.title(carText[i]),dp);}   // newest on top
        final CheckBox phonePick=crashes.isEmpty()?null:check(a,box,"폰 오류 기록 · "+Report.crashes(dir(a),version(a)).length,dp);
        final CheckBox logPick=check(a,box,"폰 앱 기록",dp);
        final TextView after=new TextView(a);after.setText("보낸 뒤 기록 삭제");after.setTextSize(12);after.setPadding(0,(int)(6*dp),0,0);box.addView(after);
        if(!came)box.addView(mine);
        final TextView pre=new TextView(a);pre.setTextSize(11);pre.setTypeface(android.graphics.Typeface.MONOSPACE);pre.setPadding(0,(int)(12*dp),0,0);box.addView(pre);
        final String[] text=new String[1];
        final Runnable compose=new Runnable(){public void run(){
            StringBuilder c=new StringBuilder();for(int i=0;i<car.length;i++)if(carPick[i].isChecked())c.append(carText[i]).append('\n');   // oldest first: a clip keeps the newest
            text[0]=Report.text(APP,version(a),device(),state,phonePick==null?"":phonePick.isChecked()?crashes:null,c.toString(),logPick.isChecked()?"앱 기록":null,log);
            pre.setText(Report.numberLine(no)+text[0]);}};
        android.widget.CompoundButton.OnCheckedChangeListener re=new android.widget.CompoundButton.OnCheckedChangeListener(){public void onCheckedChanged(android.widget.CompoundButton b,boolean on){compose.run();}};
        for(CheckBox k:carPick)k.setOnCheckedChangeListener(re);if(phonePick!=null)phonePick.setOnCheckedChangeListener(re);logPick.setOnCheckedChangeListener(re);
        s.setMessage(head).setView(box).setNegativeButton("닫기",null)
            .setPositiveButton("보내기",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){send(a,note.getText().toString().trim(),no,text[0],clear);}});
        if(Report.formReady())s.setNeutralButton("다른 방법",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){share(a,note.getText().toString().trim(),Report.numberLine(no)+text[0]);}});   // the share sheet cannot tell it went: nothing deleted
        Dialog d=s.show();
        compose.run();pre.setTextColor(Sheet.col(Sheet.MUTED));after.setTextColor(Sheet.col(Sheet.MUTED));   // after show: Sheet puts a dialog's texts through the translation, the record goes as it is
        if(closed!=null)d.setOnDismissListener(new DialogInterface.OnDismissListener(){public void onDismiss(DialogInterface x){closed.run();}});
    }
    /** 보낸 신고 (owner 12-25): number and date, its state at the right; a tap opens the answer, or the number to copy. */
    private static void mine(final Sheet s,final LinearLayout l){
        l.removeAllViews();final Activity a=s.activity();java.util.List<Report.Sent> sent=Report.sent(dir(a),System.currentTimeMillis());
        if(!sent.isEmpty())l.addView(s.row("## 보낸 신고",null,false));
        for(final Report.Sent r:sent){
            View v=s.row((r.state==Report.NEW?"▶ ":"")+r.no+" · "+new java.text.SimpleDateFormat("MM-dd",java.util.Locale.US).format(new java.util.Date(r.at))+": "+STATE[r.state]+Sheet.OPENS,
                new View.OnClickListener(){public void onClick(View x){
                    String[] w=Report.open(dir(a),r.no);boolean en=!"ko".equals(com.veloster.i18n.UiText.language());
                    number(a,w==null?STATE[r.state]:"답변",r.no,w==null?null:w[0]+"\n\n"+(en&&!w[2].isEmpty()?w[2]:w[1]));
                    if(r.state==Report.NEW){mine(s,l);if(MainActivity.live!=null)MainActivity.live.reportNews();}}},false);
            l.addView(v);}
    }
    /** Report's states, in its order. */
    private static final String[] STATE={"전송 대기","전송 안 됨","답변 대기","답변 없음","답변 도착","답변 읽음","전송 거부됨"};
    /** A report's number with [번호 복사], and its answer (plain text, as it was written: no links, no translation). */
    private static void number(final Activity a,String title,final String no,String answer){
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);
        TextView n=new TextView(a);n.setTextIsSelectable(true);box.addView(n);
        TextView t=new TextView(a);t.setTextIsSelectable(true);if(answer!=null)box.addView(t);
        Sheet s=new Sheet(a,title).setView(box).setPositiveButton("닫기",null).setNeutralButton("번호 복사",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){
            try{((android.content.ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("",no));toast(a.getApplicationContext(),"복사됨");}
            catch(RuntimeException e){toast(a.getApplicationContext(),"복사 실패");}}});
        n.setText("신고 번호: "+no);s.show();
        if(answer!=null){float dp=a.getResources().getDisplayMetrics().density;t.setText(answer);t.setTextSize(15);t.setLineSpacing(3*dp,1);t.setPadding(0,(int)(10*dp),0,0);n.setTextSize(13);n.setTextColor(Sheet.col(Sheet.MUTED));}
        else n.setTextSize(18);
    }
    private static CheckBox check(Activity a,LinearLayout box,String name,float dp){
        CheckBox c=new CheckBox(a);c.setText(name);c.setChecked(true);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=(int)(6*dp);box.addView(c,lp);return c;
    }
    private static void toast(final Context c,final String s){
        new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable(){public void run(){com.veloster.vehicle.Win.toast(c,PhoneText.tr(s),true);}});
    }
    /** 보내기: the form (kept for later when it does not go), or the share sheet while the form is not set. Sent now: clear
     *  runs (the records shown deleted), then the car is told (MainActivity.reportCleared); kept for later: nothing deleted.
     *  Either way the number comes up to copy (over the display when the report's own screen is gone). */
    static void send(final Activity a,final String note,final String no,final String text,final Runnable clear){
        if(!Report.formReady()){share(a,note,Report.numberLine(no)+text);return;}
        final Context c=a.getApplicationContext();
        new Thread("report-send"){public void run(){
            final int code=Report.send(dir(c),formUrl(),Report.body(Report.ENTRY,APP,version(c),device(),note,no,text),no);
            final boolean ok=code==200;if(ok){clear.run();if(a instanceof MainActivity)a.runOnUiThread(new Runnable(){public void run(){((MainActivity)a).reportCleared();}});}
            final String said=ok?"전송됨 · 기록 삭제":Report.refused(code)?"전송 거부됨":"저장됨 · 나중에 전송";   // refused (the form would not take it): waiting for a network does not help
            a.runOnUiThread(new Runnable(){public void run(){Activity on=a.isFinishing()?MainActivity.live:a;
                if(on==null||on.isFinishing())toast(c,said);else number(on,said,no,null);
                if(MainActivity.live!=null)MainActivity.live.reportNews();}});}}.start();
    }
    static boolean online(Context c){try{android.net.NetworkInfo n=((android.net.ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE)).getActiveNetworkInfo();return n!=null&&n.isConnected();}catch(RuntimeException e){return true;}}
    /** The share sheet with the report as one text file (files/export, ShareProvider): the user picks the app and the person. */
    static void share(Activity a,String note,String text){
        try{File d=new File(a.getExternalFilesDir(null),"export");d.mkdirs();File f=new File(d,"i30pd_phone_report.txt");   // one file, written over each time
            Report.write(f,(note.isEmpty()?"":"설명: "+Report.mask(note)+"\n")+text);
            Uri u=Uri.parse("content://"+ShareProvider.AUTH+"/export/"+f.getName());
            Intent i=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT,"i30 보조화면 기록").putExtra(Intent.EXTRA_STREAM,u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(android.content.ClipData.newRawUri("",u));   // the chooser passes the read grant on only through ClipData
            a.startActivity(Intent.createChooser(i,PhoneText.tr("공유")));}
        catch(IOException|RuntimeException e){toast(a.getApplicationContext(),"공유 실패");}
    }
    private static final java.util.concurrent.atomic.AtomicBoolean flushing=new java.util.concurrent.atomic.AtomicBoolean();
    /** Kept reports go when a network is up (the start, the network's return), quietly, and the answers to the sent ones are
     *  looked for (Report.due: at most four times a day); call only with a network. */
    static void flush(Context c){flush(c,true);}
    /** send false: only the answers (the app opened again: not another of a kept report's TRIES). */
    static void flush(final Context c,final boolean send){
        if(!flushing.compareAndSet(false,true))return;
        new Thread("report-flush"){public void run(){try{
            int n=0;if(send&&Report.formReady()&&Report.waiting(dir(c))>0)n=Report.flush(dir(c),formUrl());
            String at=answers;long now=System.currentTimeMillis();
            if(at!=null||Report.due(dir(c),now))n+=Report.look(dir(c),at!=null?at:Report.ANSWERS,now);
            final MainActivity m=MainActivity.live;if(n>0&&m!=null)m.runOnUiThread(new Runnable(){public void run(){m.reportNews();}});
        }finally{flushing.set(false);}}}.start();
    }
}
