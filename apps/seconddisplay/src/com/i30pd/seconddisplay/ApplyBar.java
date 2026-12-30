package com.i30pd.seconddisplay;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** The bar under a group of car settings, always in view (owner 12-10, 안 A): 변경됨 N · names with [변경 취소] [차에 적용];
 *  after it, 전송 → 차가 받음 → 정차 시 적용 as three steps; ✓ 적용됨, then 차와 같음. No car: the button dim (차 연결 없음). */
final class ApplyBar extends LinearLayout {
    interface Src{ApplyState state();void apply();void revert();}
    static final int GREEN=0xff7fd89a,AMBER=0xffffb84d,DIM=0xff4a565c;
    private final Src src;private final Sheet look;private final TextView left,right;private final LinearLayout btns,steps;
    private String shown="";
    /** quiet: gone while there is nothing to send and nothing to say (엔진음). */
    private final boolean quiet;
    ApplyBar(MainActivity a,Src src,boolean quiet){super(a);this.src=src;this.quiet=quiet;look=new Sheet(a,null);setOrientation(VERTICAL);
        setBackgroundColor(Sheet.col(0xff090b0c));setPadding(look.px(12),look.px(9),look.px(12),look.px(12));
        LinearLayout info=new LinearLayout(a);info.setOrientation(HORIZONTAL);
        left=look.label("",13,Sheet.MUTED,false);left.setSingleLine(true);left.setEllipsize(android.text.TextUtils.TruncateAt.END);
        right=look.label("",13,Sheet.MUTED,false);right.setSingleLine(true);right.setPadding(look.px(8),0,0,0);
        info.addView(left,new LayoutParams(0,-2,1));info.addView(right);addView(info);
        btns=new LinearLayout(a);btns.setOrientation(HORIZONTAL);LayoutParams bl=new LayoutParams(-1,look.px(44));bl.topMargin=look.px(3);addView(btns,bl);
        info.setPadding(0,0,0,look.px(4));
        steps=new LinearLayout(a);steps.setOrientation(HORIZONTAL);LayoutParams sl=new LayoutParams(-1,-2);sl.topMargin=look.px(7);addView(steps,sl);
        sync();
    }
    @Override protected void dispatchDraw(android.graphics.Canvas c){super.dispatchDraw(c);   // the line over it
        android.graphics.Paint p=new android.graphics.Paint();p.setColor(Sheet.col(Sheet.LINE));c.drawRect(0,0,getWidth(),Math.max(1,look.px(1)),p);}

    /** The header's word for s (and its colour); "" without the car: the bar's button already says 차 연결 없음 (owner 12-14). */
    static String chip(ApplyState s){
        if(!s.link)return "";
        switch(s.state){case ApplyState.CHANGED:return "변경됨 "+s.n;case ApplyState.SENDING:return s.step==2?"정차 시 적용":"전송 중";default:return "차와 같음";}}
    static int chipColor(ApplyState s){if(!s.link)return Sheet.MUTED;return s.state==ApplyState.CHANGED||s.state==ApplyState.SENDING?AMBER:GREEN;}

    void sync(){
        final ApplyState s=src.state();if(quiet)setVisibility(s.state==ApplyState.SAME&&s.ok?GONE:VISIBLE);
        String when=s.doneAt>0?com.veloster.vehicle.PhoneText.tr("마지막 적용")+" "+new SimpleDateFormat("HH:mm",Locale.US).format(new Date(s.doneAt)):"";
        String l,r="";int lc=Sheet.MUTED;
        String main;int kind;   // 0 dim, 1 main, 2 busy, 3 done
        boolean back=false;
        switch(s.state){
            case ApplyState.CHANGED:l=tr("변경됨")+" "+s.n+" · "+s.what;lc=Sheet.WHITE;back=true;
                if(s.link){r=tr("정차 시 적용");main="차에 적용";kind=1;}else{r=tr("연결 시 적용 가능");main="차 연결 없음";kind=0;}break;
            case ApplyState.SENDING:
                if(s.link){l=tr("전송됨")+" "+s.n+(s.step>=2?" · "+tr("차가 받음"):"");lc=Sheet.WHITE;main=s.step==2?"정차 시 적용":"전송 중";kind=2;}
                else{l=tr("연결 시 적용")+" "+s.n;main="차 연결 없음";kind=0;}break;
            case ApplyState.DONE:if(s.ok){l=when;main="✓ 적용됨";kind=3;}else{l=s.why;lc=AMBER;main="차와 같음";kind=0;}break;
            default:l=s.ok?when:s.why;lc=s.ok?Sheet.MUTED:AMBER;main=s.link?"차와 같음":"차 연결 없음";kind=0;
        }
        String key=s.state+"|"+s.step+"|"+l+"|"+r+"|"+main+"|"+kind+"|"+back;if(key.equals(shown))return;shown=key;
        left.setText(l);left.setTextColor(Sheet.col(lc));right.setText(r);((View)left.getParent()).setVisibility(l.isEmpty()&&r.isEmpty()?GONE:VISIBLE);   // nothing to say: the button alone
        btns.removeAllViews();
        if(back){TextView g=button("변경 취소",0xff111415,Sheet.LINE,Sheet.MUTED);g.setPadding(look.px(14),0,look.px(14),0);
            g.setOnClickListener(new OnClickListener(){public void onClick(View v){src.revert();}});LayoutParams gl=new LayoutParams(-2,-1);gl.rightMargin=look.px(8);btns.addView(g,gl);}
        TextView m=kind==1?button(main,Sheet.BLUE,Sheet.BLUE,Sheet.DARK_INK):kind==2?button(main,0xff16303b,0xff2b5568,Sheet.BLUE):kind==3?button(main,0xff12251a,0xff2c4a35,GREEN):button(main,0xff14191b,0xff1f2629,DIM);
        if(kind==1)m.setOnClickListener(new OnClickListener(){public void onClick(View v){src.apply();}});
        btns.addView(m,new LayoutParams(0,-1,1));
        steps.removeAllViews();steps.setVisibility(s.state==ApplyState.SENDING&&s.link?VISIBLE:GONE);
        if(s.state==ApplyState.SENDING){String[] n={"전송","차가 받음","정차 시 적용"};
            for(int i=0;i<3;i++){int c=i<s.step?GREEN:i==s.step?AMBER:DIM;TextView t=look.label(n[i],11,c,true);t.setGravity(Gravity.CENTER);t.setSingleLine(true);
                t.setBackgroundDrawable(new Top(Sheet.col(i<=s.step?c:0xff1d2a30)));t.setPadding(0,look.px(6),0,look.px(2));
                LayoutParams tl=new LayoutParams(0,-2,1);if(i<2)tl.rightMargin=look.px(4);steps.addView(t,tl);}}
        if(s.state==ApplyState.DONE)postDelayed(new Runnable(){public void run(){sync();}},ApplyState.DONE_MS+200);   // then 차와 같음
    }
    private static String tr(String x){return com.veloster.vehicle.PhoneText.tr(x);}
    private TextView button(String t,int fill,int edge,int ink){TextView b=look.label(t,15,ink,true);b.setGravity(Gravity.CENTER);b.setSingleLine(true);
        b.setBackgroundDrawable(look.new Box(Sheet.col(fill),Sheet.col(edge),false,false));return b;}
    /** A step's 3 dp line on top. */
    private final class Top extends android.graphics.drawable.Drawable {
        final int c;final android.graphics.Paint p=new android.graphics.Paint();Top(int c){this.c=c;}
        @Override public void draw(android.graphics.Canvas g){android.graphics.Rect b=getBounds();p.setColor(c);g.drawRect(b.left,b.top,b.right,b.top+look.px(3),p);}
        @Override public void setAlpha(int x){}
        @Override public void setColorFilter(android.graphics.ColorFilter f){}
        @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
    }
}
