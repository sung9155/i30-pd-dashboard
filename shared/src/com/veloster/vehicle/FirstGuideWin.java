package com.veloster.vehicle;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.ViewGroup;

/** 처음 쓰는 법's window (FirstGuide draws it): full screen over the dashboard, one still view with a plain View on each button, so
 *  accessibility and adb's "press dlg.N" find them. An ordinary app window: the 폰 연결 window and the stock pairing one open above it.
 *  Back is [건너뛰기]; a dismiss (the car drove off) is not a close. */
final class FirstGuideWin extends Dialog {
    interface Host{void press(int button);}
    final FirstGuide page=new FirstGuide();
    private final Face face;
    FirstGuideWin(Context c,final Host h){
        super(c,android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        face=new Face(c);
        for(int i=0;i<=FirstGuide.CLOSE;i++){final int n=i;View v=new View(c);v.setClickable(true);
            StateListDrawable s=new StateListDrawable();s.addState(new int[]{android.R.attr.state_pressed},Win.round(0x33ffffff,Look.R_BTN));v.setBackgroundDrawable(s);
            v.setOnClickListener(new View.OnClickListener(){public void onClick(View x){h.press(n);}});face.addView(v);}
        setContentView(face);
        setOnCancelListener(new DialogInterface.OnCancelListener(){public void onCancel(DialogInterface d){h.press(FirstGuide.CLOSE);}});
    }
    void redraw(){for(int i=0;i<=FirstGuide.CLOSE;i++)face.getChildAt(i).setContentDescription(page.label(i));face.invalidate();}
    private final class Face extends ViewGroup {
        Face(Context c){super(c);setWillNotDraw(false);}
        @Override protected void onLayout(boolean ch,int l,int t,int r,int b){float sx=(r-l)/800f,sy=(b-t)/480f;
            for(int i=0;i<getChildCount();i++){float[] q=FirstGuide.button(i);getChildAt(i).layout((int)(q[0]*sx),(int)(q[1]*sy),(int)(q[2]*sx),(int)(q[3]*sy));}}
        @Override protected void onDraw(Canvas c){c.save();c.scale(getWidth()/800f,getHeight()/480f);page.draw(c);c.restore();}
    }
}
