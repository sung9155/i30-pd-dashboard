// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import com.veloster.i18n.UiText;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 정비 → 상태 → ECU 번호: the numbers kept from the last read, and a read when [지금 조회] is pressed (never by itself), parked only. */
final class EcuIdDialog {
    private EcuIdDialog(){}

    static void show(final Activity a,final MaintItems.Store store,final boolean tcu,final Runnable after){
        final LinearLayout list=new LinearLayout(a);list.setOrientation(LinearLayout.VERTICAL);
        int pad=dp(a,16);list.setPadding(pad,pad/2,pad,pad);
        ScrollView scroll=new ScrollView(a);scroll.addView(list);
        final AlertDialog dialog=new Win(a).setTitle(UiText.t("ECU 번호")).setView(scroll)
            .setPositiveButton(UiText.t("지금 조회"),null).setNegativeButton(UiText.t("닫기"),null).create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener(){public void onShow(DialogInterface d){
            Win.style(dialog);
            render(a,list,EcuId.Log.parse(store.get(EcuId.KEY)),false);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener(){public void onClick(View v){
                if(VehicleDash.moving()){VehicleDash.say(UiText.t("주행 중 불가 · 정차 후"));return;}
                read(a,dialog,list,store,tcu,after);}});
        }});
        dialog.show();
    }
    private static void read(final Activity a,final AlertDialog dialog,final LinearLayout list,final MaintItems.Store store,final boolean tcu,final Runnable after){
        list.removeAllViews();
        final TextView progress=line(a,list,new Dtc.Row(UiText.t("조회 중…"),16,Dtc.BODY,false,0));
        final View button=dialog.getButton(AlertDialog.BUTTON_POSITIVE);button.setEnabled(false);
        new Thread(new Runnable(){public void run(){
            EcuId.Read got=null;String error=null;
            try{got=DtcReader.readIds(tcu,new DtcReader.Progress(){public void step(final String ecu){
                if(!dialog.isShowing())throw new IllegalStateException("closed");   // no more requests once it is closed or the car moves
                if(VehicleDash.moving())throw new IllegalStateException(UiText.t("주행 중 불가 · 정차 후"));
                a.runOnUiThread(new Runnable(){public void run(){progress.setText(UiText.t("조회 중…")+" "+UiText.t(ecu));}});
            }});}
            catch(Exception e){android.util.Log.w("VehicleDash","ECU id read ended: "+e);error=String.valueOf(e.getMessage());}
            final EcuId.Read done=got;final String failed=error;
            a.runOnUiThread(new Runnable(){public void run(){
                if(done!=null){EcuId.Log l=EcuId.Log.parse(store.get(EcuId.KEY));
                    if(!done.got.isEmpty()){l=l.add(done,MaintItems.today());store.put(EcuId.KEY,l.toString());after.run();}
                    if(dialog.isShowing()){list.removeAllViews();render(a,list,l,done.got.isEmpty());}}
                else if(dialog.isShowing()){list.removeAllViews();line(a,list,new Dtc.Row(UiText.t("조회 중단")+"\n"+failed,15,Dtc.RED,false,0));}
                button.setEnabled(true);
            }});
        }},"EcuIdRead").start();
    }
    private static void render(Activity a,LinearLayout list,EcuId.Log l,boolean silent){
        for(Dtc.Row r:EcuId.report(l,silent,!CarModel.current().asks()))line(a,list,r);}
    private static TextView line(Activity a,LinearLayout list,Dtc.Row r){
        TextView t=new TextView(a);t.setText(r.text);t.setTextSize(r.sp);t.setTextColor(r.color);t.setPadding(0,dp(a,r.gap),0,0);
        if(r.bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        list.addView(t);return t;}
    private static int dp(Activity a,int v){return (int)(v*a.getResources().getDisplayMetrics().density);}
}
