package com.i30pd.seconddisplay;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 설정 → 업데이트, one app as a card (owner 12-10, B안 "시스템 업데이트형"): the app's icon, name and where it is now, a state
 *  chip, the 정식 | 테스트 switch, the build in large letters with its size, the three steps (받기 → 차로 보내기 → 차에서 설치,
 *  the one now lit), a bar while it moves, one line of what to do, one big button, and the build's 업데이트 내역 folded to a few
 *  lines. The phone's own card is the small form: name, now → new, a button at the right, the switch, 업데이트 내역 folded.
 *  Filled by CarUpdateUi / MainActivity each refresh; the fields joined are the row text SettingsScreen compares, so the card
 *  is built again only when something on it changed. Dashboard colours (Sheet's), no Android widgets' own look. */
final class UpdateCard extends SettingsScreen.Card {
    static final int BLUE=0,OK=1,WARN=2;   // chip colours
    static final int FILL=0,QUIET=1,GHOST=2,DIM=3;   // big button looks: the main action, 취소, 다시 보내기, cannot now
    private static final int GREEN=0xff8fe3a6;
    private final MainActivity a;
    boolean small;String name,sub,chip;int chipKind=BLUE;
    String asset;   // the icon out of assets/ (null: this app's own on a small card, the car's picked one on the large)
    int seg=-1;Runnable[] segTap;   // 0 정식, 1 테스트; null tap: the switch held (a send under way)
    String big,bigSub;float bar=-1;   // bar: 0..1 done, 2 = under way of unknown size, <0 none
    int step=-1;   // 0..2 the step now, 3 all done, <0 no steps
    String note;boolean noteWarn;
    String btn;int btnKind=FILL;Runnable btnTap;
    String[] log;Runnable more;
    UpdateCard(MainActivity a){this.a=a;}

    /** The row text: everything shown, so a refresh rebuilds this card only when it changed. */
    String key(){StringBuilder b=new StringBuilder("@card ");
        for(Object o:new Object[]{small,name,sub,chip,chipKind,seg,segTap!=null,big,bigSub,Math.round(bar*200),step,note,noteWarn,btn,btnKind,btnTap!=null,more!=null})b.append(o).append('\u0001');
        if(log!=null)for(String s:log)b.append(s).append('\u0002');
        return b.toString();}
    void put(java.util.List<String> it,java.util.List<Runnable> ac){it.add(key());ac.add(this);}

    @Override View view(Sheet look){
        LinearLayout c=new LinearLayout(a);c.setOrientation(LinearLayout.VERTICAL);
        int p=look.px(14);c.setPadding(p,p,p,p);
        c.setBackgroundDrawable(look.new Box(Sheet.col(Sheet.PANEL),Sheet.col(Sheet.LINE),false,false));
        // head: icon, name over where it is now, the chip (small card: the button in its place)
        LinearLayout head=new LinearLayout(a);head.setOrientation(LinearLayout.HORIZONTAL);head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(icon(look),new LinearLayout.LayoutParams(look.px(40),look.px(40)));
        LinearLayout t=new LinearLayout(a);t.setOrientation(LinearLayout.VERTICAL);t.setPadding(look.px(12),0,look.px(8),0);
        TextView n=look.label(name,16,Sheet.WHITE,true);n.setMaxLines(1);n.setEllipsize(android.text.TextUtils.TruncateAt.END);t.addView(n);
        if(sub!=null){TextView s=look.label(sub,13,Sheet.MUTED,false);s.setPadding(0,look.px(4),0,0);s.setMaxLines(1);s.setEllipsize(android.text.TextUtils.TruncateAt.END);t.addView(s);}
        head.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        if(small&&btn!=null){TextView b=button(look,btn,btnKind,btnTap,13);b.setPadding(look.px(14),0,look.px(14),0);head.addView(b,new LinearLayout.LayoutParams(-2,look.px(36)));}
        TextView ch=!small&&chip!=null?chip(look):null;
        if(ch!=null&&!fits(look,ch,n,t))ch.setLayoutParams(lp(look,-2,-2,8));   // a narrow phone: the chip under the name (owner 12-10: nothing cut)
        else if(ch!=null){head.addView(ch);ch=null;}
        c.addView(head);
        if(ch!=null){LinearLayout r=new LinearLayout(a);r.setGravity(Gravity.END);r.addView(ch);c.addView(r,lp(look,-1,-2,8));}
        if(seg>=0)c.addView(seg(look),lp(look,-1,look.px(38),10));
        if(big!=null){TextView v=look.label(big,22,Sheet.WHITE,true);v.setMaxLines(1);v.setEllipsize(android.text.TextUtils.TruncateAt.END);c.addView(v,lp(look,-1,-2,12));}
        if(bar>=0)c.addView(new Bar(look),lp(look,-1,look.px(6),8));
        if(bigSub!=null){TextView s=look.label(bigSub,13,Sheet.MUTED,false);c.addView(s,lp(look,-1,-2,6));}
        if(step>=0)c.addView(steps(look),lp(look,-1,-2,12));
        if(note!=null){TextView s=look.label(note,14,noteWarn?com.veloster.vehicle.PitRenderer.AMBER:Sheet.WHITE,!noteWarn);s.setLineSpacing(look.px(2),1);c.addView(s,lp(look,-1,-2,12));}
        if(!small&&btn!=null)c.addView(button(look,btn,btnKind,btnTap,16),lp(look,-1,look.px(48),12));
        if(log!=null||more!=null)c.addView(log(look),lp(look,-1,-2,12));
        LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(-1,-2);l.bottomMargin=look.px(10);c.setLayoutParams(l);
        return c;
    }
    /** Whether the chip fits beside the name and the line under it: the pane's width (설정's, landscape beside the 240 dp
     *  groups), less the card's padding, the icon and the gaps. */
    private boolean fits(Sheet look,TextView chip,TextView name,LinearLayout col){
        android.content.res.Configuration cf=a.getResources().getConfiguration();
        float w=look.px(cf.screenWidthDp-(cf.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE?241:0)-28-28-40-12-8-8);
        float text=0;for(int i=0;i<col.getChildCount();i++){TextView v=(TextView)col.getChildAt(i);text=Math.max(text,v.getPaint().measureText(String.valueOf(v.getText())));}
        return text+chip.getPaint().measureText(String.valueOf(chip.getText()))+look.px(18)<=w;}
    private static LinearLayout.LayoutParams lp(Sheet look,int w,int h,int top){LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(w,h);l.topMargin=look.px(top);return l;}
    /** Each app's own launcher icon: the phone app's, and the car dashboard's (owner 12-11: was "i30" in a box, read as no
     *  icon), the one picked in the car (앱 아이콘, owner 12-25; CarModel.iconPick), assets/car_icon_<name>.png, which build.py copies from the dashboard;
     *  its face is 88 % of the picture against the phone icon's 97 %, so drawn 1.1× to match it. */
    private View icon(Sheet look){
        ImageView v=new ImageView(a);v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if(asset!=null)try{java.io.InputStream in=a.getAssets().open(asset);try{v.setImageBitmap(android.graphics.BitmapFactory.decodeStream(in));}finally{in.close();}}catch(java.io.IOException e){/* not built in: blank */}
        else if(small)v.setImageResource(a.getApplicationInfo().icon);
        else try{java.io.InputStream in=a.getAssets().open("car_icon_"+com.veloster.vehicle.CarModel.icon(com.veloster.vehicle.CarModel.iconPick,"")+".png");try{v.setImageBitmap(android.graphics.BitmapFactory.decodeStream(in));v.setScaleX(1.1f);v.setScaleY(1.1f);}finally{in.close();}}catch(java.io.IOException e){/* not built in: blank */}
        return v;}
    private TextView chip(Sheet look){
        int ink=chipKind==OK?GREEN:chipKind==WARN?com.veloster.vehicle.PitRenderer.AMBER:Sheet.BLUE;
        TextView v=look.label(chip,12,ink,true);v.setMaxLines(1);v.setEllipsize(android.text.TextUtils.TruncateAt.END);v.setGravity(Gravity.CENTER);v.setPadding(look.px(9),look.px(5),look.px(9),look.px(5));
        v.setBackgroundDrawable(look.new Box(Sheet.col(0xff000000|(ink&0xffffff))&0x26ffffff,Sheet.col(ink),false,false));return v;}
    /** 정식 | 테스트: the chosen half lit; a tap on the other switches. */
    private View seg(Sheet look){
        LinearLayout s=new LinearLayout(a);s.setOrientation(LinearLayout.HORIZONTAL);int e=Math.max(1,look.px(1));s.setPadding(e,e,e,e);
        s.setBackgroundDrawable(look.new Box(Sheet.col(0xff0a0d0f),Sheet.col(Sheet.LINE),false,false));
        String[] names={"정식","테스트"};
        for(int i=0;i<2;i++){final boolean on=i==seg;final Runnable r=segTap==null?null:segTap[i];
            TextView v=look.label(names[i],14,on?Sheet.DARK_INK:Sheet.WHITE,true);v.setGravity(Gravity.CENTER);v.setMaxLines(1);v.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if(on)v.setBackgroundDrawable(look.new Box(Sheet.col(Sheet.BLUE),Sheet.col(Sheet.BLUE),false,false));   // filled like 설정's chips (owner 12-14)
            else if(r!=null){v.setBackgroundDrawable(Sheet.press(new android.graphics.drawable.ColorDrawable(0),look.new Box(Sheet.col(Sheet.PANEL_ON),0,false,false)));
                v.setOnClickListener(new View.OnClickListener(){public void onClick(View x){r.run();}});}
            else v.setAlpha(0.45f);
            s.addView(v,new LinearLayout.LayoutParams(0,-1,1));}
        return s;}
    /** ✓ 받기   ② 차로 보내기   ③ 차에서 설치: done ones green with ✓, the one now lit, the rest muted. */
    private View steps(Sheet look){
        LinearLayout s=new LinearLayout(a);s.setOrientation(LinearLayout.HORIZONTAL);
        String[] names={"받기","차로 보내기","차에서 설치"},num={"①","②","③"};
        for(int i=0;i<3;i++){boolean done=i<step,now=i==step;
            TextView v=look.label((done?"✓":num[i])+" "+names[i],12,done?GREEN:now?Sheet.BLUE:Sheet.MUTED,now||done);
            v.setGravity(i==0?Gravity.START:i==2?Gravity.END:Gravity.CENTER_HORIZONTAL);
            s.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
        return s;}
    static TextView button(Sheet look,String text,int kind,final Runnable tap,float sp){
        boolean fill=kind==FILL;
        TextView b=look.label(text,sp,fill?Sheet.DARK_INK:kind==GHOST?Sheet.BLUE:kind==DIM?Sheet.MUTED:Sheet.WHITE,true);b.setGravity(Gravity.CENTER);b.setMaxLines(1);b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        int f=fill?Sheet.BLUE:kind==GHOST?Sheet.PANEL:0xff1a1f22,edge=fill||kind==GHOST?Sheet.BLUE:Sheet.LINE;
        b.setBackgroundDrawable(Sheet.press(look.new Box(Sheet.col(f),Sheet.col(edge),false,false),look.new Box(Sheet.col(fill?Sheet.WHITE:Sheet.PANEL_ON),Sheet.col(Sheet.BLUE),false,false)));
        if(kind==DIM||tap==null){b.setAlpha(0.5f);b.setClickable(false);}
        else b.setOnClickListener(new View.OnClickListener(){public void onClick(View v){tap.run();}});
        return b;}
    /** 업데이트 내역 folded: its heading, a few lines, 더 보기 (the whole list in a window). */
    private View log(Sheet look){
        LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);
        View line=new View(a);line.setBackgroundColor(Sheet.col(Sheet.LINE));l.addView(line,new LinearLayout.LayoutParams(-1,Math.max(1,look.px(1))));
        LinearLayout h=new LinearLayout(a);h.setOrientation(LinearLayout.HORIZONTAL);h.setGravity(Gravity.CENTER_VERTICAL);h.setMinimumHeight(look.px(36));
        TextView n=look.label("업데이트 내역",13,Sheet.MUTED,true);h.addView(n,new LinearLayout.LayoutParams(0,-2,1));
        if(more!=null){TextView m=look.label(log!=null?"더 보기 ›":"›",13,Sheet.BLUE,true);h.addView(m);
            h.setOnClickListener(new View.OnClickListener(){public void onClick(View v){more.run();}});}
        l.addView(h);
        if(log!=null)for(String s:log){TextView v=look.label("· "+s,13,Sheet.WHITE,false);v.setLineSpacing(look.px(2),1);v.setPadding(0,0,0,look.px(4));l.addView(v);}
        return l;}

    /** The progress bar: the dashboard's square track and the accent; of unknown size: a third of it moving. */
    private final class Bar extends View {
        final Paint p=new Paint();
        Bar(Sheet look){super(a);}
        @Override protected void onDraw(Canvas c){int w=getWidth(),h=getHeight();
            p.setColor(Sheet.col(Sheet.TRACK));c.drawRect(0,0,w,h,p);p.setColor(Sheet.col(Sheet.BLUE));
            if(bar<=1)c.drawRect(0,0,w*Math.max(0,bar),h,p);
            else{float x=(android.os.SystemClock.uptimeMillis()%1500)/1500f*(w*4/3f)-w/3f;c.drawRect(Math.max(0,x),0,Math.min(w,x+w/3f),h,p);postInvalidateDelayed(40);}}
    }
}
