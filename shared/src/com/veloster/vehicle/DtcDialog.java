package com.veloster.vehicle;

import com.veloster.i18n.UiText;
import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Collections;
import java.util.List;

/** Trouble-code list: reads every ECU once when opened (read only, never clears), then lists codes with their meaning. */
public final class DtcDialog {
    private DtcDialog() {}

    public static void show(final Activity a){
        if(VehicleDash.moving()){VehicleDash.say(UiText.t("주행 중 불가 · 정차 후"));return;}   // before a request, from 설정 too
        if(!CarModel.current().asks()){VehicleDash.say(UiText.t("시험 차종 · 지원 안 함"));return;}
        final LinearLayout list=new LinearLayout(a);list.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(16*a.getResources().getDisplayMetrics().density);list.setPadding(pad,pad/2,pad,pad);
        ScrollView scroll=new ScrollView(a);scroll.addView(list);
        final AlertDialog dialog=new Win(a).setTitle(UiText.t("고장코드 조회")).setView(scroll)
            .setPositiveButton(UiText.t("다시 조회"),null).setNegativeButton(UiText.t("닫기"),null).create();
        final Runnable[] read=new Runnable[1];
        read[0]=new Runnable(){public void run(){
            if(VehicleDash.moving()){VehicleDash.say(UiText.t("주행 중 불가 · 정차 후"));return;}   // 다시 조회
            list.removeAllViews();
            final TextView progress=line(a,list,UiText.t("조회 중…"),16,0xffcfd8dc,false);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            new Thread(new Runnable(){public void run(){
                List<Dtc.Ecu> results=null;String error=null;
                try{results=DtcReader.readAll(new DtcReader.Progress(){public void step(final String ecu){
                    a.runOnUiThread(new Runnable(){public void run(){progress.setText(UiText.t("조회 중…")+" "+UiText.t(ecu));}});
                }});}
                catch(Exception e){android.util.Log.e("DtcDialog","read failed",e);error=String.valueOf(e.getMessage());}
                final List<Dtc.Ecu> done=results;final String failed=error;
                a.runOnUiThread(new Runnable(){public void run(){
                    if(!dialog.isShowing())return;
                    list.removeAllViews();
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    if(done==null){line(a,list,UiText.t("진단 서비스 연결 실패")+"\n"+failed,15,0xffff8a80,false);return;}
                    render(a,list,done);
                }});
            }},"DtcRead").start();
        }};
        dialog.setOnShowListener(new android.content.DialogInterface.OnShowListener(){public void onShow(android.content.DialogInterface d){
            Win.style(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener(){public void onClick(View v){read[0].run();}});
            read[0].run();
        }});
        dialog.show();
    }

    private static void render(Activity a,LinearLayout list,List<Dtc.Ecu> results){
        int total=Dtc.count(results),unread=Dtc.unread(results);
        if(unread<results.size()||total>0)VehicleDash.maintDtc(total,unread);   // 정비's 상태 tab shows the last read
        for(Dtc.Row r:Dtc.report(results))line(a,list,r.text,r.sp,r.color,r.bold).setPadding(0,dp(a,r.gap),0,0);
        untested(a,list,results);
    }
    /** The codes whose test has not run, folded into one line at the foot; a tap opens and closes them. */
    private static void untested(Activity a,LinearLayout list,List<Dtc.Ecu> results){
        int n=0;final StringBuilder s=new StringBuilder();
        for(Dtc.Ecu r:results){
            List<Dtc> codes=r.codes==null?Collections.<Dtc>emptyList():Dtc.pick(r.codes,true);
            if(codes.isEmpty())continue;
            n+=codes.size();s.append(s.length()>0?"\n\n":"").append(UiText.t(r.name));
            for(Dtc d:codes){String ftb=d.failureText();s.append("\n").append(d.code).append("  ").append(d.description()).append(ftb==null?"":" — "+ftb);}
        }
        if(n==0)return;
        final String head=UiText.t("검사 전 항목")+" "+n+UiText.t("개");
        final TextView fold=line(a,list,head+" · "+UiText.t("더 보기"),15,0xff90a4ae,true),all=line(a,list,s.toString(),14,0xff90a4ae,false);
        fold.setPadding(0,dp(a,14),0,dp(a,14));all.setVisibility(View.GONE);
        fold.setOnClickListener(new View.OnClickListener(){public void onClick(View v){
            boolean open=all.getVisibility()!=View.VISIBLE;all.setVisibility(open?View.VISIBLE:View.GONE);fold.setText(head+" · "+UiText.t(open?"접기":"더 보기"));
        }});
    }
    private static int dp(Activity a,int v){return (int)(v*a.getResources().getDisplayMetrics().density);}
    private static TextView line(Activity a,LinearLayout list,String text,int sp,int color,boolean bold){
        TextView t=new TextView(a);t.setText(text);t.setTextSize(sp);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        list.addView(t);return t;
    }
}
