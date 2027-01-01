// SPDX-License-Identifier: GPL-3.0-only
package com.i30pd.seconddisplay;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Configuration;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.veloster.vehicle.PhoneText;
import java.util.List;

/** 리포트 → AI 질문 (owner 2027-01-01): a symptom and trouble codes, both optional, and the whole question (AiText) as it
 *  will be copied or shared. Nothing is sent by the app; it works without a network. */
final class AskAi {
    private AskAi(){}
    static void open(final MainActivity a,final String car,final DriveLog.Trip sel,final List<DriveLog.Trip> trips,final LastCar lc){
        final Sheet s=new Sheet(a,"AI 질문 글");final long wall=System.currentTimeMillis();
        final LinearLayout in=new LinearLayout(a);in.setOrientation(LinearLayout.VERTICAL);
        final EditText sym=edit(a,in,"증상 · 예: 떨림",80),code=edit(a,in,"고장 코드 · 예: P0299",40);
        code.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        final TextView said=note(a,in,s),out=note(a,in,s);out.setText("둘 다 선택 입력\n위치 · 시각 · 차대번호 제외");
        final TextView pre=new TextView(a);pre.setTextSize(13);pre.setLineSpacing(s.px(3),1);pre.getPaint().setSubpixelText(true);   // drawn as wide as measured: a K88 cut a full line's last letter
        pre.setPadding(s.px(12),s.px(10),s.px(12),s.px(10));
        final ScrollView left=new ScrollView(a),right=new ScrollView(a);left.addView(in);right.addView(pre);
        right.setBackgroundDrawable(s.new Box(com.veloster.vehicle.Look.S2,0,false,false));
        LinearLayout pane=new LinearLayout(a){
            {lay(getResources().getConfiguration());}
            private void lay(Configuration c){   // wide: what is typed at the left, the question at the right
                boolean wide=c.orientation==Configuration.ORIENTATION_LANDSCAPE;setOrientation(wide?HORIZONTAL:VERTICAL);
                left.setLayoutParams(wide?new LinearLayout.LayoutParams(0,-1,2):new LinearLayout.LayoutParams(-1,-2));
                LinearLayout.LayoutParams r=wide?new LinearLayout.LayoutParams(0,-1,3):new LinearLayout.LayoutParams(-1,0,1);
                if(wide)r.leftMargin=s.px(12);else r.topMargin=s.px(8);right.setLayoutParams(r);}
            @Override protected void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);lay(c);}};
        pane.addView(left);pane.addView(right);s.style(pane);
        said.setTextColor(Sheet.col(Sheet.MUTED));out.setTextColor(Sheet.col(Sheet.MUTED));
        final Runnable make=new Runnable(){public void run(){
            String c=code.getText().toString();StringBuilder b=new StringBuilder();for(String x:AiText.codes(c))b.append(b.length()>0?"\n":"").append(x);
            int n=b.length();if(AiText.wrong(c))b.append(n>0?"\n":"").append(PhoneText.tr("코드 형식 오류 · 예: P0299"));
            android.text.SpannableString sp=new android.text.SpannableString(b);sp.setSpan(new android.text.style.ForegroundColorSpan(ApplyBar.AMBER),n,b.length(),0);said.setText(sp);said.setVisibility(b.length()>0?android.view.View.VISIBLE:android.view.View.GONE);
            pre.setText(AiText.make(sym.getText().toString(),c,car,sel,trips,lc,wall));}};
        TextWatcher w=new TextWatcher(){
            public void beforeTextChanged(CharSequence c,int i,int n,int m){}
            public void onTextChanged(CharSequence c,int i,int n,int m){}
            public void afterTextChanged(Editable e){make.run();}};
        sym.addTextChangedListener(w);code.addTextChangedListener(w);make.run();
        s.setPane(pane).setNegativeButton("닫기",null)
            .setNeutralButton("공유",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int k){
                try{a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,pre.getText().toString()),PhoneText.tr("공유")));}
                catch(RuntimeException e){a.toast("공유 실패");}}})
            .setPositiveButton("복사",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int k){
                try{((ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("",pre.getText().toString()));a.toast("복사됨 · AI 앱에 붙여넣기");}
                catch(RuntimeException e){a.toast("복사 실패");}}}).show();
    }
    private static EditText edit(MainActivity a,LinearLayout in,String hint,int max){
        EditText e=new EditText(a);e.setHint(hint);e.setSingleLine(true);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});in.addView(e);return e;}
    private static TextView note(MainActivity a,LinearLayout in,Sheet s){
        TextView t=new TextView(a);t.setTextSize(13);t.setPadding(s.px(2),s.px(4),s.px(2),s.px(2));in.addView(t);return t;}
}
