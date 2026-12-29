// SPDX-License-Identifier: GPL-3.0-only
package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** The example map under 설정 → 플로팅 → 실제 크기로 보기: made up, no real place and no names. Drawn once into a bitmap (PitRenderer). */
final class FloatMap {
    private FloatMap(){}
    private static final float[][] SMALL={{-10,90,200,70,500,120,810,80},{120,-10,130,150,110,330,130,490},{290,-10,280,160,300,330,280,490},{620,-10,640,150,610,330,640,490},
        {740,-10,730,150,750,330,735,490},{-10,400,200,420,500,380,810,410},{-10,170,250,160,500,190,810,165}};
    private static final float[] RIVER={-30,250,150,190,220,300,400,250,560,205,640,290,830,220},CROSS={-10,325,250,345,560,300,810,330},
        MAIN={450,490,450,400,470,340,455,280,440,220,470,160,460,100,455,60,520,20,560,-10},ROUTE={454,385,462,340,460,310,455,280,440,220,470,160,460,100,455,60,520,20,560,-10};
    private static void road(Canvas c,Paint p,float[] a,float w,int argb){
        Path q=new Path();q.moveTo(a[0],a[1]);for(int i=2;i<a.length;i+=6)q.cubicTo(a[i],a[i+1],a[i+2],a[i+3],a[i+4],a[i+5]);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setColor(argb);c.drawPath(q,p);p.setStyle(Paint.Style.FILL);}
    static void draw(Canvas c,boolean day){
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(day?0xffedebe4:0xff1b2027);c.drawRect(0,0,800,480,p);
        p.setColor(day?0xffe2dfd6:0xff222831);java.util.Random r=new java.util.Random(7);   // the blocks: the same every time
        for(int y=0;y<480;y+=40)for(int x=0;x<800;x+=48)if(r.nextInt(3)>0)c.drawRect(x+6,y+6,x+28+r.nextInt(16),y+24+r.nextInt(12),p);
        p.setColor(day?0xffcfe3c0:0xff1e3328);c.drawRect(520,40,690,150,p);c.drawRect(60,330,190,420,p);
        road(c,p,RIVER,46,day?0xffafd3e8:0xff16324a);
        int edge=day?0xffc9c5ba:0xff12161b;
        for(float[] a:SMALL)road(c,p,a,13,edge);for(float[] a:SMALL)road(c,p,a,10,day?0xffffffff:0xff3a434f);
        for(float[] a:new float[][]{CROSS,MAIN}){road(c,p,a,25,edge);road(c,p,a,21,day?0xfff6d98a:0xff5a5340);}
        road(c,p,ROUTE,10,day?0xff2f7be8:0xff4c9bff);
        Path car=new Path();car.moveTo(453,362);car.lineTo(473,408);car.lineTo(453,397);car.lineTo(433,408);car.close();
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(6);p.setColor(0xffffffff);c.drawPath(car,p);p.setStyle(Paint.Style.FILL);p.setColor(0xffe5484d);c.drawPath(car,p);
    }
}
