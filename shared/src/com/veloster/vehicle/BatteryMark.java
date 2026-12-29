package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;

/** 배터리 전류의 방향 (owner 12-24): 충전은 번개, 방전은 아래 화살표. 모양이 달라 색 없이도 구분되고, 최고값의 ▲와도 다르다. */
final class BatteryMark {
    private BatteryMark(){}
    private static final KeyPath BOLT=new KeyPath();private static final float[] B={.62f,0,.12f,.58f,.46f,.58f,.36f,1,.88f,.40f,.54f,.40f};
    /** 가운데 cx, 아래 끝 b, 높이 h (폭 0.7 h). */
    static void draw(Canvas c,Paint p,float cx,float b,float h,boolean charging,int color){
        p.setColor(color);
        if(charging){p.setStyle(Paint.Style.FILL);c.save();c.translate(cx-h*.35f,b-h);   // built at its size, moved into place: a GPU makes a path's picture before the canvas scale, a 1 px bolt scaled up was a smudge (K88, 12-24)
            BOLT.reset();BOLT.moveTo(B[0]*h*.7f,B[1]*h);for(int i=2;i<B.length;i+=2)BOLT.lineTo(B[i]*h*.7f,B[i+1]*h);BOLT.close();c.drawPath(BOLT.kept(),p);c.restore();return;}
        float a=h*.3f,t=Math.max(1.6f,h*.11f);b-=t/2;p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(t);
        c.drawLine(cx,b-h*.86f,cx,b,p);c.drawLine(cx-a,b-a,cx,b,p);c.drawLine(cx+a,b-a,cx,b,p);p.setStyle(Paint.Style.FILL);
    }
}
