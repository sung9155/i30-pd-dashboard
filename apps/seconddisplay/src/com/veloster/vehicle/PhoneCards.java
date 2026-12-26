package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;

/** 게이지 · 그래프 on the phone (owner 2026-12-09): the dashboard's own cards (GaugeRenderer.card, GraphRenderer.card: the
 *  same drawing code), placed for the phone's shape instead of the car's 800 x 480. A gauge keeps its shape, as many
 *  columns and rows as the area takes; a graph keeps its height and text, its plot as wide as the screen. The grid comes
 *  from Pages (gaugeGrid, graphRows: host-tested); each card's place is kept (rects) for a hold on it. In this package
 *  for the renderers' card(). */
public final class PhoneCards {
    /** A gauge card with its gap, a graph card with its gap, car px (Pages.GAUGE_W .. GRAPH_H are these). */
    static final float CELL_W=GaugeRenderer.CARD_W+10,CELL_H=GaugeRenderer.CARD_H+8,ROW_H=GraphRenderer.CARD_H+6;
    private final GaugeRenderer gauges=new GaugeRenderer();private final GraphRenderer graphs=new GraphRenderer();
    private final GraphSpan[] spans=new GraphSpan[16];
    private final Paint p=new Paint(0);
    /** The last draw's cards, {left, top, right, bottom} px each. */
    public final java.util.ArrayList<float[]> rects=new java.util.ArrayList<float[]>();
    private float[] rect(int i){while(rects.size()<=i)rects.add(new float[4]);return rects.get(i);}
    private void ground(Canvas c,int w,int h){p.setColor(Theme.current().map(0xff070b0e));c.drawRect(0,0,w,h,p);}
    /** cols x rows gauges over w x h: sig[i] the value, look[i] 0 원형 1 막대 2 숫자. */
    public void gauges(Canvas c,int w,int h,int cols,int rows,int[] sig,int[] look,Telemetry model,long now){
        ground(c,w,h);begin(model,now);
        float cw=w/(float)cols,ch=h/(float)rows,k=Math.min(cw/CELL_W,ch/CELL_H);int n=cols*rows;read(k);
        for(int i=0;i<n;i++){float x=(i%cols)*cw,y=(i/cols)*ch;   // each card fills its place: the same gap on every phone
            c.save();c.translate(x+4*k,y+4*k);c.scale(k,k);gauges.card(c,i,sig[i],look[i],cw/k-8,ch/k-8);c.restore();
            float[] r=rect(i);r[0]=x;r[1]=y;r[2]=x+cw;r[3]=y+ch;}
        read(0);
        while(rects.size()>n)rects.remove(rects.size()-1);
    }
    /** No word of a card drawn k px a unit is smaller than read at arm's length (NumText); 0: done. */
    private void read(float k){NumText.pieces(k>0?new float[]{-9999,-9999,9999,9999,k/dp}:null);}
    private void begin(Telemetry model,long now){
        CarEngine.CarState st=CarEngine.fresh(now)?CarEngine.state:null;Telemetry.Sample[] s=st!=null?st.samples.clone():model.snapshot(now);
        Glide.rpm(s,st!=null?st.at:now,now);Glide.bars(s,st!=null?st.at:now,now);   // as PitRenderer.draw: needles and bars glide, numbers do not
        ColdRpm.shown=st!=null?st.cold:0;   // 냉간 한계 on the rpm card, as PitRenderer.draw
        gauges.begin(s,model,now,st!=null?st.profile:model.profile());
    }
    /** n gauge cards filling {x, y, w, h} each (퍼포먼스 · 기록 · 쇼 가로's side band, Pages.sideFaces): the first round, the others their last minute; dusky: 쇼's step at night. */
    public void side(Canvas c,java.util.List<float[]> at,int[] sig,int n,Telemetry model,long now,boolean dusky){
        gauges.dusky=dusky;begin(model,now);
        for(int i=0;i<n;i++){float[] o=at.get(i);float k=Math.min(o[2]/GaugeRenderer.CARD_W,o[3]/GaugeRenderer.CARD_H);c.save();c.translate(o[0],o[1]);c.scale(k,k);read(k);gauges.card(c,i,sig[i],i==0?0:2,o[2]/k,o[3]/k);c.restore();}
        gauges.dusky=false;read(0);
    }
    private final TimeStack stack=new TimeStack();
    /** Phone px per dp (Board sets it): the stack's text, and the least size of a word. */
    public float dp=2.75f;
    /** n graphs stacked over w x h, each over the last window ms (60000 or 300000) of the phone's own history. Portrait
     *  (owner 12-15, 시안 P3): one panel, the strips on one time axis, the ticks once at the bottom (TimeStack). */
    public void graphs(Canvas c,int w,int h,int n,int[] sig,long window,Telemetry model,long now){
        ground(c,w,h);
        if(h>w){float g=6*dp;stack.draw(c,g,g,w-g,h-g,sig,n,window,model,now,dp);
            for(int i=0;i<n;i++){float[] q=stack.rects.get(i),r=rect(i);System.arraycopy(q,0,r,0,4);}
            while(rects.size()>n)rects.remove(rects.size()-1);return;}
        float u=h/(n*ROW_H),lw=w/u;
        c.save();c.scale(u,u);read(u);
        for(int i=0;i<n;i++){if(spans[i]==null)spans[i]=new GraphSpan();
            graphs.card(c,model,now,sig[i],window,6,i*ROW_H+3,lw-12,spans[i]);
            float[] r=rect(i);r[0]=0;r[1]=i*ROW_H*u;r[2]=w;r[3]=(i+1)*ROW_H*u;}
        c.restore();read(0);
        while(rects.size()>n)rects.remove(rects.size()-1);
    }
    /** The card under (x, y) of the last draw, or -1. */
    public int hit(float x,float y){for(int i=0;i<rects.size();i++){float[] r=rects.get(i);if(x>=r[0]&&x<r[2]&&y>=r[1]&&y<r[3])return i;}return -1;}
}
