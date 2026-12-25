package com.veloster.vehicle;

import com.veloster.i18n.UiText;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;

/** The two-step signal list (group, then signal) every editor uses: the hold-to-edit tiles, gauges and graphs.
 *  Only what this car has; the current choice is marked. One dialog at a time. */
final class TilePicker {
    interface Pick { void pick(int signal); }   // -1 = back to the tile's default
    private final Activity activity;
    private AlertDialog dialog;
    TilePicker(Activity a){activity=a;}
    void dismiss(){AlertDialog old=dialog;dialog=null;if(old!=null)old.dismiss();}
    private void show(AlertDialog.Builder b){
        dismiss();if(activity.isFinishing())return;
        final AlertDialog next=b.create();dialog=next;
        next.setOnDismissListener(new DialogInterface.OnDismissListener(){public void onDismiss(DialogInterface d){if(dialog==next)dialog=null;}});
        next.show();
    }
    /** tiles: also the several-value entries (four tyres, both clutches, the DPF cell) and session statistics;
     *  reset: a first line that puts the default back. */
    void open(final String title,final VehicleProfile p,final boolean tiles,final boolean reset,final int current,final Pick pick){
        final int[] gs=Tiles.groups(p,tiles);final Telemetry.Peak peak=Telemetry.peak(current);   // power / torque: a line that clears this drive's MAX
        final int clear=reset?1:0,top=clear+(peak!=null?1:0);int mine=Tiles.groupOf(current);
        CharSequence[] names=new CharSequence[gs.length+top];
        if(reset)names[0]=UiText.t("기본값으로 되돌리기");
        if(peak!=null)names[clear]=UiText.t("최대값 지우기");
        for(int i=0;i<gs.length;i++)names[i+top]=gs[i]==mine?Win.mark(UiText.t(Tiles.GROUPS[gs[i]])):UiText.t(Tiles.GROUPS[gs[i]]);
        show(new Win(activity).setTitle(title)
            .setItems(names,new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){
                if(peak!=null&&w==clear){Peaks.reset(current);return;}
                if(w<top){pick.pick(-1);return;}
                group(title,p,tiles,reset,current,gs[w-top],pick);
            }}).setNegativeButton(UiText.t("닫기"),null));
    }
    /** 트리플 게이지: one short list, the values with a dial scale (Tiles.dials), after the line that puts the default back. */
    void dials(String title,VehicleProfile p,int current,final Pick pick){
        final int[] ss=Tiles.dials(p);int at=-1;String[] names=new String[ss.length+1];names[0]=UiText.t("기본값으로 되돌리기");
        CarEngine.CarState st=CarEngine.state;Telemetry.Sample[] now=st==null?null:st.samples;
        for(int i=0;i<ss.length;i++){names[i+1]=UiText.t(Tiles.label(ss[i]))+now(now,ss[i]);if(ss[i]==current)at=i+1;}
        show(new Win(activity).setTitle(title)
            .setSingleChoiceItems(names,at,new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){pick.pick(w==0?-1:ss[w-1]);dismiss();}})
            .setNegativeButton(UiText.t("닫기"),null));
    }
    /** "  · 35 °C" for a reading the car has now, "" for none (a bundle, a statistic, no value yet). */
    static String now(Telemetry.Sample[] q,int s){
        if(q==null||s<0||s>=q.length||s>=Telemetry.UNITS.length||q[s]==null||!q[s].valid||Float.isNaN(q[s].value))return "";
        String u=Tiles.unit(s);return "  · "+Tiles.text(s,Telemetry.displayValue(s,q[s].value))+(u.isEmpty()?"":" "+u);
    }
    private void group(final String title,final VehicleProfile p,final boolean tiles,final boolean reset,final int current,int g,final Pick pick){
        final int[] ss=Tiles.group(g,p,tiles);int at=-1;String[] names=new String[ss.length];
        CarEngine.CarState st=CarEngine.state;Telemetry.Sample[] now=st==null?null:st.samples;   // 지금 값 (F1 칸 고르기, upstream 2d191424): as the list opens
        for(int i=0;i<ss.length;i++){names[i]=UiText.t(Tiles.label(ss[i]))+now(now,ss[i]);if(ss[i]==current)at=i;}
        show(new Win(activity).setTitle(UiText.t(Tiles.GROUPS[g]))
            .setSingleChoiceItems(names,at,new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){pick.pick(ss[w]);dismiss();}})
            .setNegativeButton(UiText.t("뒤로"),new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){open(title,p,tiles,reset,current,pick);}}));
    }
}
