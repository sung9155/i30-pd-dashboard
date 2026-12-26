package com.veloster.vehicle;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.ViewGroup;
import com.veloster.i18n.UiText;

/** QR 신고's window (QrReportPage draws it): full screen over the dashboard, a plain View on [닫기] as FirstGuideWin's buttons. Back closes it
 *  too, and driving off (VehicleDash.newsDlg). */
final class QrReportWin extends Dialog {
    private final QrReportPage page;private final Face face;private int look;
    QrReportWin(Context c,QrReportPage page){
        super(c,android.R.style.Theme_Black_NoTitleBar_Fullscreen);this.page=page;face=new Face(c);
        View v=new View(c);v.setClickable(true);v.setContentDescription(UiText.t("닫기"));
        StateListDrawable s=new StateListDrawable();s.addState(new int[]{android.R.attr.state_pressed},Win.round(0x33ffffff,Look.R_BTN));v.setBackgroundDrawable(s);
        v.setOnClickListener(new View.OnClickListener(){public void onClick(View x){dismiss();}});face.addView(v);
        setContentView(face);
    }
    /** Drawn again when day or night, or the theme, changed under it. */
    void tick(){int n=(Look.S1*31+Look.accent())*31+Look.TEXT;if(n!=look){look=n;face.invalidate();}}
    private final class Face extends ViewGroup {
        Face(Context c){super(c);setWillNotDraw(false);}
        @Override protected void onLayout(boolean ch,int l,int t,int r,int b){float sx=(r-l)/800f,sy=(b-t)/480f;float[] q=QrReportPage.CLOSE;getChildAt(0).layout((int)(q[0]*sx),(int)(q[1]*sy),(int)(q[2]*sx),(int)(q[3]*sy));}
        @Override protected void onDraw(Canvas c){c.save();c.scale(getWidth()/800f,getHeight()/480f);page.draw(c);c.restore();}
    }
}
