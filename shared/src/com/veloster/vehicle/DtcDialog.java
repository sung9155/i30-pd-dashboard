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
import java.util.Comparator;
import java.util.List;

/** Trouble-code list: reads every ECU once when opened (read only, never clears), then lists codes with their meaning. */
public final class DtcDialog {
    private DtcDialog() {}

    public static void show(final Activity a){
        if(!CarModel.current().asks()){VehicleDash.say(UiText.t("시험 차종 · 지원 안 함"));return;}
        final LinearLayout list=new LinearLayout(a);list.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(16*a.getResources().getDisplayMetrics().density);list.setPadding(pad,pad/2,pad,pad);
        ScrollView scroll=new ScrollView(a);scroll.addView(list);
        final AlertDialog dialog=new Win(a).setTitle(UiText.t("고장코드 조회")).setView(scroll)
            .setPositiveButton(UiText.t("다시 조회"),null).setNegativeButton(UiText.t("닫기"),null).create();
        final Runnable[] read=new Runnable[1];
        read[0]=new Runnable(){public void run(){
            list.removeAllViews();
            final TextView progress=line(a,list,UiText.t("조회 중…"),16,0xffcfd8dc,false);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            new Thread(new Runnable(){public void run(){
                List<DtcReader.Result> results=null;String error=null;
                try{results=DtcReader.readAll(new DtcReader.Progress(){public void step(final String ecu){
                    a.runOnUiThread(new Runnable(){public void run(){progress.setText(UiText.t("조회 중…")+" "+UiText.t(ecu));}});
                }});}
                catch(Exception e){android.util.Log.e("DtcDialog","read failed",e);error=String.valueOf(e.getMessage());}
                final List<DtcReader.Result> done=results;final String failed=error;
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

    private static void render(Activity a,LinearLayout list,List<DtcReader.Result> results){
        int total=0,answered=0;
        for(DtcReader.Result r:results)if(r.codes!=null){total+=Dtc.pick(r.codes,false).size();answered++;}
        if(answered>0)VehicleDash.maintDtc(total);   // 정비's 상태 tab shows the last read
        if(answered==0)line(a,list,UiText.t("응답한 제어기 없음 · 시동 켜고 다시"),17,0xffff8a80,true);
        else line(a,list,total==0?UiText.t("저장된 고장코드 없음"):UiText.t("고장코드")+" "+total,17,total==0?0xff69f0ae:0xffffd54f,true);
        for(DtcReader.Result r:results){
            List<Dtc> codes=r.codes==null?null:Dtc.pick(r.codes,false);
            String head=UiText.t(r.ecu)+" — "+(codes!=null?(codes.isEmpty()?UiText.t("없음"):codes.size()+""):UiText.t(r.error)+(r.detail==null?"":" ("+r.detail+")"));
            line(a,list,head,15,0xff90a4ae,true).setPadding(0,dp(a,14),0,dp(a,4));
            if(codes==null)continue;
            Collections.sort(codes,new Comparator<Dtc>(){public int compare(Dtc x,Dtc y){return y.severity()-x.severity();}});
            for(Dtc d:codes){
                String state=d.statusText();
                line(a,list,d.code+(state.isEmpty()?"":"   "+state),16,d.status>=0&&(d.status&0x81)!=0?0xffff8a80:0xffffffff,true)
                    .setPadding(0,dp(a,8),0,0);
                String ftb=d.failureText();
                line(a,list,d.description()+(ftb==null?"":" — "+ftb),15,0xffcfd8dc,false);
            }
        }
        line(a,list,UiText.t("읽기 전용 · 삭제는 정비소 진단기로"),13,0xff78909c,false).setPadding(0,dp(a,16),0,0);
        untested(a,list,results);
    }
    /** The codes whose test has not run, folded into one line at the foot; a tap opens and closes them. */
    private static void untested(Activity a,LinearLayout list,List<DtcReader.Result> results){
        int n=0;final StringBuilder s=new StringBuilder();
        for(DtcReader.Result r:results){
            List<Dtc> codes=r.codes==null?Collections.<Dtc>emptyList():Dtc.pick(r.codes,true);
            if(codes.isEmpty())continue;
            n+=codes.size();s.append(s.length()>0?"\n\n":"").append(UiText.t(r.ecu));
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
