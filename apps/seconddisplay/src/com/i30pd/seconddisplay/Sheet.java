package com.i30pd.seconddisplay;

import android.app.Activity;
import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import com.veloster.vehicle.Look;
import com.veloster.vehicle.PitRenderer;

/** Every dialog of the phone app in the dashboard settings' look (PitRenderer.drawSettings / settingsColumn): an opaque
 *  cover, rows as 0xff101315 boxes (a chosen one 0xff1c303b with the accent outline), bold white names, muted values or
 *  the accent when on, the header's cut-corner buttons (PhoneBar), the accent-filled one for the main action like the
 *  dashboard's 완료. Colours go through the current Theme like the dashboard's. Same calls as AlertDialog.Builder, so every
 *  dialog changes in one place (MainActivity.dlg).
 *  Row text: "name: value" or "name — value" puts the value at the right; "▶ " marks the chosen row; "ⓘ " and "· " rows are
 *  notes (no box); "## name" is a group heading; "⊘ " a button that cannot be pressed now (dimmed, no tap: 차 연결 없음). */
public final class Sheet {
    // the dashboard settings' colours: PitRenderer's palette; COVER (its cover, opaque here), PANEL_ON (the chosen row) and DARK_INK
    // (완료's ink) are PitRenderer.drawSettings' own literals
    static final int COVER=0xff000000|(PitRenderer.BG&0xffffff),   // opaque (owner 12-14: 문제 신고's title over the page title under it)
        PANEL=PitRenderer.PANEL,PANEL_ON=0xff1c303b,LINE=PitRenderer.LINE,BLUE=PitRenderer.BLUE,
        WHITE=PitRenderer.WHITE,MUTED=PitRenderer.MUTED,TRACK=com.veloster.vehicle.RaceRenderer.TRACK,DARK_INK=0xff04121a;
    /** Every colour of the phone's settings and dialogs: B (Look, owner 12-19: warm greys, the theme's accent) or the theme's own. */
    static int col(int c){return Look.map(c);}

    private final Activity a;private final float dp;private String title,message;private View view,pane;
    private String[] items;private DialogInterface.OnClickListener itemsTap;
    private final String[] btnText=new String[3];private final DialogInterface.OnClickListener[] btnTap=new DialogInterface.OnClickListener[3];
    /** The dialog shown last (MainActivity's test path draws it: --es viewshot). */
    static Dialog last;
    Sheet(Activity a,String title){this.a=a;this.title=title;dp=a.getResources().getDisplayMetrics().density;}
    Sheet setTitle(String t){title=t;return this;}
    Sheet setMessage(String m){message=m;return this;}
    Sheet setView(View v){view=v;return this;}
    /** A view that fills the body and scrolls by itself (테마 고르기: the preview stays while its list scrolls). */
    Sheet setPane(View v){pane=v;return this;}
    Sheet setItems(String[] it,DialogInterface.OnClickListener l){items=it;itemsTap=l;return this;}
    Sheet setPositiveButton(String t,DialogInterface.OnClickListener l){btnText[2]=t;btnTap[2]=l;return this;}
    Sheet setNegativeButton(String t,DialogInterface.OnClickListener l){btnText[0]=t;btnTap[0]=l;return this;}
    Sheet setNeutralButton(String t,DialogInterface.OnClickListener l){btnText[1]=t;btnTap[1]=l;return this;}

    /** Row text ending so: a tap opens something (a list, a dialog), drawn as › after the value. */
    static final String OPENS=" ›";
    int px(float v){return Math.round(v*dp);}
    Activity activity(){return a;}
    TextView label(String s,float sp,int color,boolean bold){
        TextView t=new TextView(a);t.setText(com.veloster.vehicle.PhoneText.tr(s));t.setTextSize(TypedValue.COMPLEX_UNIT_SP,sp);t.setTextColor(col(color));
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);t.setIncludeFontPadding(false);return t;}

    Dialog show(){
        final Dialog d=new Dialog(a,android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        LinearLayout root=new LinearLayout(a);root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundDrawable(new Box(col(COVER),col(LINE),false,false));root.setPadding(px(16),px(14),px(16),px(12));
        if(title!=null){TextView t=label(title,17,WHITE,true);t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);t.setPadding(0,0,0,px(6));root.addView(t);}   // B: no line under the title (Win)
        LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(0,px(8),0,px(4));
        if(message!=null){TextView m=label(message,15,WHITE,false);m.setLineSpacing(px(3),1);m.setPadding(0,px(4),0,px(8));body.addView(m);}
        if(items!=null)for(int i=0;i<items.length;i++){final int k=i;body.addView(row(items[i],note(items[i])?null:new View.OnClickListener(){public void onClick(View v){d.dismiss();if(itemsTap!=null)itemsTap.onClick(d,k);}},i==0));}   // a note in a list: no button (QA 12-19)
        if(view!=null){style(view);body.addView(view);}
        if(pane!=null){root.addView(pane,new LinearLayout.LayoutParams(-1,0,1));}
        else{ScrollView sv=new ScrollView(a);sv.addView(body);sv.setFillViewport(false);
            // a list taller than the box (내비 목적지 in landscape, 12-17): its last row fades out above the buttons, not cut
            // flat against them, and scrolled to the end it stands clear of them
            body.setPadding(0,px(8),0,px(16));sv.setVerticalFadingEdgeEnabled(true);sv.setFadingEdgeLength(px(32));
        root.addView(sv,new LinearLayout.LayoutParams(-1,0,1));}
        LinearLayout btns=new LinearLayout(a);btns.setOrientation(LinearLayout.HORIZONTAL);btns.setGravity(Gravity.END);btns.setPadding(0,px(8),0,0);
        for(final int k:new int[]{1,0,2})if(btnText[k]!=null){
            final int which=k==2?DialogInterface.BUTTON_POSITIVE:k==0?DialogInterface.BUTTON_NEGATIVE:DialogInterface.BUTTON_NEUTRAL;
            boolean main=k==2;TextView b=label(btnText[k],15,main?DARK_INK:WHITE,true);b.setGravity(Gravity.CENTER);
            b.setBackgroundDrawable(press(new Box(col(main?BLUE:PANEL),col(main?BLUE:LINE),false,false),new Box(col(main?WHITE:PANEL_ON),col(BLUE),false,false)));   // square like the settings column's 완료
            b.setPadding(px(18),0,px(18),0);b.setMinWidth(px(72));
            b.setOnClickListener(new View.OnClickListener(){public void onClick(View v){d.dismiss();if(btnTap[k]!=null)btnTap[k].onClick(d,which);}});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,px(44));lp.leftMargin=px(8);btns.addView(b,lp);}
        if(btns.getChildCount()>0)root.addView(btns);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);d.setContentView(root);d.setCanceledOnTouchOutside(true);
        Window w=d.getWindow();w.setBackgroundDrawable(new ColorDrawable(0));
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);   // the page shows over the lock screen (MainActivity): its dialogs too, not behind it
        fit(d,root);
        if(a.isFinishing()||android.os.Build.VERSION.SDK_INT>=17&&a.isDestroyed())return d;   // a late answer (내비 목적지 검색: up to 18 s with no internet) after the page closed: no window to put it on (BadTokenException)
        d.show();last=d;
        fit(d,root);
        // a turn while open (configChanges: the activity stays, the dialog kept the old shape): wider than the screen, its
        // buttons cut off (문제 신고 opened in landscape, 12-12); sized again on each change of the screen's width
        final View top=a.getWindow().getDecorView();final LinearLayout r=root;
        final View.OnLayoutChangeListener turn=new View.OnLayoutChangeListener(){public void onLayoutChange(View v,int l,int t,int rt,int b,int ol,int ot,int orr,int ob){
            if(rt-l!=orr-ol&&d.isShowing())fit(d,r,rt-l,b-t);}};   // the size as laid out: on Android 7 the resources still have the old one here (2027-01-01)
        top.addOnLayoutChangeListener(turn);
        d.getWindow().getDecorView().addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){   // not the dismiss listener: callers set their own
            public void onViewAttachedToWindow(View v){}
            public void onViewDetachedFromWindow(View v){top.removeOnLayoutChangeListener(turn);}});
        return d;
    }
    /** The screen's width less a margin (at most 560 dp); tall lists at most 90 % of the screen, the list scrolls inside. */
    private void fit(Dialog d,View root){android.util.DisplayMetrics m=a.getResources().getDisplayMetrics();fit(d,root,m.widthPixels,m.heightPixels);}
    private void fit(Dialog d,View root,int w,int h){
        int wd=Math.min(w-px(24),px(560));
        root.measure(View.MeasureSpec.makeMeasureSpec(wd,View.MeasureSpec.EXACTLY),View.MeasureSpec.UNSPECIFIED);
        d.getWindow().setLayout(wd,root.getMeasuredHeight()>h*0.9f?Math.round(h*0.9f):-2);
    }
    /** A note line (ⓘ · ): no button of its own, unless the caller gives it one (설정's 'ⓘ 부족' asks again). */
    static boolean note(String s){return s.startsWith("ⓘ ")||s.startsWith("· ");}
    /** NEW (NewMarks) beside the next row's name. */
    boolean fresh;
    LinearLayout.LayoutParams mk(){LinearLayout.LayoutParams m=new LinearLayout.LayoutParams(px(com.veloster.vehicle.NewMarks.W*1.1f),px(16));m.leftMargin=px(8);return m;}
    final class Mark extends View{final android.graphics.Paint q=new android.graphics.Paint(1);Mark(){super(a);}
        @Override protected void onDraw(android.graphics.Canvas c){com.veloster.vehicle.NewMarks.draw(c,q,getWidth(),getHeight()/2f,getWidth()/com.veloster.vehicle.NewMarks.W);}}
    /** One row: a heading, a note, or a box with the name left and its value right (also the 설정 screen's rows). */
    View row(String s,View.OnClickListener tap,boolean first){
        boolean fresh=this.fresh;this.fresh=false;
        if(s.startsWith("## ")){TextView h=label(s.substring(3),13,MUTED,true);h.setPadding(px(2),px(first?2:14),0,px(6));h.setTag(ROW);return h;}
        boolean note=note(s);
        boolean off=s.startsWith("⊘ ");if(off){s=s.substring(2);tap=null;}   // owner 12-10: no car, no send that looks sent
        boolean on=s.startsWith("▶ ");if(on)s=s.substring(2);else if(s.startsWith("   "))s=s.substring(3);
        boolean warn=!on&&s.startsWith("! ");if(warn)s=s.substring(2);   // hard to undo (차에 복원): the name amber
        boolean opens=s.endsWith(OPENS);if(opens)s=s.substring(0,s.length()-OPENS.length());   // a tap opens a list or a dialog: › after the value (owner 12-14)
        String name=s,value=null;int cut=s.indexOf(": ");int dash=s.indexOf(" — ");
        if(!note&&dash>0&&(cut<0||dash<cut)){name=s.substring(0,dash);value=s.substring(dash+3);}
        else if(!note&&cut>0){name=s.substring(0,cut);value=s.substring(cut+2);}
        boolean lit=on||"켬".equals(value);
        LinearLayout r=new LinearLayout(a);r.setOrientation(LinearLayout.HORIZONTAL);r.setGravity(Gravity.CENTER_VERTICAL);r.setMinimumHeight(px(note?32:48));
        r.setPadding(px(note?2:14),px(6),px(14),px(6));
        TextView n=label(name,note?14:16,note?MUTED:on?BLUE:warn?ApplyBar.AMBER:WHITE,!note&&on);n.setLineSpacing(px(2),1);if(fresh){r.addView(n,new LinearLayout.LayoutParams(-2,-2));r.addView(new Mark(),mk());r.addView(new View(a),new LinearLayout.LayoutParams(0,1,1));}else r.addView(n,new LinearLayout.LayoutParams(0,-2,1));   // B: the name regular, the chosen one bold
        int nl=n.getText().toString().indexOf('\n');   // a second line under the name (설정 → 업데이트's kept builds: date · size): small, muted
        if(nl>0){android.text.SpannableString sp=new android.text.SpannableString(n.getText());sp.setSpan(new android.text.style.ForegroundColorSpan(col(MUTED)),nl,sp.length(),0);sp.setSpan(new android.text.style.RelativeSizeSpan(0.82f),nl,sp.length(),0);n.setText(sp);}
        if("켬".equals(value)||"끔".equals(value)){Switch w=new Switch("켬".equals(value));LinearLayout.LayoutParams sl=new LinearLayout.LayoutParams(px(44),px(24));sl.leftMargin=px(10);r.addView(w,sl);}   // on / off: a switch, as 플로팅's (점검 5단계)
        else if(value!=null){TextView v=label(value,16,lit?BLUE:MUTED,true);if(opens)v.append("  ›");v.setGravity(Gravity.END);v.setPadding(px(10),0,0,0);v.setMaxWidth(px(220));r.addView(v);}
        else if(opens){TextView v=label("›",16,MUTED,true);v.setPadding(px(10),0,0,0);r.addView(v);}
        if(!note){r.setBackgroundDrawable(press(new Box(col(on?PANEL_ON:PANEL),on?col(BLUE):0,false,on),new Box(col(PANEL_ON),col(BLUE),false,true)));}
        if(tap!=null)r.setOnClickListener(tap);if(off){r.setClickable(false);r.setAlpha(0.45f);}
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=px(note?0:6);r.setLayoutParams(lp);r.setTag(ROW);return r;
    }
    /** A row() put in a dialog's own view (내비 목적지's lists): already in the look, style() leaves it. */
    private static final String ROW="sheet-row";
    /** A long press while only an empty line (blank, zero-width) is selected: held here (true), so the text never starts a drag
     *  whose shadow is 0 px (TextDrag: the 12-10 crash). Any other long press goes on to the text as before (select, drag, paste).
     *  ponytail: also holds a long press outside such a selection; a tap clears it first. */
    private static final View.OnLongClickListener BLANK_DRAG=new View.OnLongClickListener(){public boolean onLongClick(View v){
        TextView t=(TextView)v;int s=Math.min(t.getSelectionStart(),t.getSelectionEnd()),e=Math.max(t.getSelectionStart(),t.getSelectionEnd());
        return s>=0&&e>s&&e<=t.getText().length()&&TextDrag.blank(t.getText().subSequence(s,e));}};
    /** Inputs inside a dialog's own view, in the same colours. */
    void style(View v){
        if(ROW.equals(v.getTag()))return;
        if(v instanceof TextView){TextView t=(TextView)v;if(!(v instanceof EditText))t.setText(com.veloster.vehicle.PhoneText.tr(String.valueOf(t.getText())));   // typed text stays as typed (a tile named 부스트 came back Boost)
            if(t.getHint()!=null)t.setHint(com.veloster.vehicle.PhoneText.tr(String.valueOf(t.getHint())));
            if(v instanceof EditText||t.isTextSelectable())t.setOnLongClickListener(BLANK_DRAG);}
        if(v instanceof EditText){EditText e=(EditText)v;e.setTextColor(col(WHITE));e.setHintTextColor(col(MUTED));e.setTextSize(TypedValue.COMPLEX_UNIT_SP,16);
            e.setBackgroundDrawable(press(new Box(Look.S2,0,false,false),new Box(Look.S2,col(BLUE),false,false),android.R.attr.state_focused));e.setPadding(px(12),px(10),px(12),px(10));   // B: a rounded S2 face (Win's fields), the accent edge while typing
            if(e.getLayoutParams() instanceof ViewGroup.MarginLayoutParams){ViewGroup.MarginLayoutParams m=(ViewGroup.MarginLayoutParams)e.getLayoutParams();m.bottomMargin=Math.max(m.bottomMargin,px(6));}}   // faces, not lines: a gap between stacked fields

        else if(v instanceof CheckBox){CheckBox c=(CheckBox)v;   // the dashboard's on / off: the row lit (3 dp accent edge), no tick box
            c.setButtonDrawable(new ColorDrawable(0));c.setTextColor(col(WHITE));c.setTextSize(TypedValue.COMPLEX_UNIT_SP,16);c.setTypeface(Typeface.DEFAULT_BOLD);
            c.setBackgroundDrawable(press(new Box(col(PANEL),0,false,false),new Box(col(PANEL_ON),col(BLUE),false,true),android.R.attr.state_checked));
            c.setPadding(px(14),px(12),px(14),px(12));c.setMinHeight(px(48));}
        else if(v instanceof SeekBar){SeekBar s=(SeekBar)v;   // B: a rounded track, the accent fill, a round accent knob
            android.graphics.drawable.GradientDrawable th=new android.graphics.drawable.GradientDrawable();Drawable tr=new Track(Look.S3),on=new Track(col(BLUE));
            th.setShape(android.graphics.drawable.GradientDrawable.OVAL);th.setColor(col(BLUE));th.setStroke(px(3),Look.S1);th.setSize(px(22),px(22));   // the knob: an accent dot ringed in the sheet's face
            android.graphics.drawable.LayerDrawable l=new android.graphics.drawable.LayerDrawable(new Drawable[]{tr,new android.graphics.drawable.ClipDrawable(on,Gravity.LEFT,android.graphics.drawable.ClipDrawable.HORIZONTAL)});

            l.setId(0,android.R.id.background);l.setId(1,android.R.id.progress);s.setProgressDrawable(l);s.setThumb(th);s.setMinimumHeight(px(32));}

        else if(v instanceof TextView){TextView t=(TextView)v;if(t.getCurrentTextColor()!=col(BLUE))t.setTextColor(col(WHITE));}
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)style(((ViewGroup)v).getChildAt(i));
    }
    static Drawable press(Drawable up,Drawable down){return press(up,down,android.R.attr.state_pressed);}
    private static Drawable press(Drawable up,Drawable down,int state){StateListDrawable s=new StateListDrawable();s.addState(new int[]{state},down);s.addState(new int[0],up);return s;}

    /** A slider's track (B): 6 dp, rounded, centred in whatever height the SeekBar gives it (that differs by phone and theme). */
    final class Track extends Drawable {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final android.graphics.RectF r=new android.graphics.RectF();Track(int color){p.setColor(color);}
        @Override public void draw(Canvas c){android.graphics.Rect b=getBounds();float h=6*dp,cy=b.exactCenterY();r.set(b.left,cy-h/2,b.right,cy+h/2);c.drawRoundRect(r,h/2,h/2,p);}
        @Override public void setAlpha(int x){}
        @Override public void setColorFilter(ColorFilter f){}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    /** The dashboard's box: a fill, a 1 dp edge (0: none), the header button's cut corners (top right, bottom left), and the

     *  chosen row's 3 dp accent outline. */
    final class Box extends Drawable {
        final int fill,edge;final boolean cut,thick;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final android.graphics.RectF rr=new android.graphics.RectF();
        Box(int fill,int edge,boolean cut,boolean thick){this.fill=fill;this.edge=edge;this.cut=cut;this.thick=thick;}
        @Override public void draw(Canvas c){
            android.graphics.Rect b=getBounds();float l=b.left,t=b.top,r=b.right,bt=b.bottom;
            float rad=Math.min((bt-t)/2,(bt-t)>200*dp?Look.R_WIN*dp:Look.R_BTN*dp);rr.set(l,t,r,bt);   // B: a rounded face, no frame; the chosen (thick) or pressed (accent) one with a 2 dp accent edge
            p.setStyle(Paint.Style.FILL);p.setColor(fill);c.drawRoundRect(rr,rad,rad,p);
            if(edge!=0&&(thick||edge==col(BLUE))){float sw=2*dp;p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(sw);p.setColor(edge);rr.set(l+sw/2,t+sw/2,r-sw/2,bt-sw/2);c.drawRoundRect(rr,rad,rad,p);}
        }
        @Override public void setAlpha(int x){}
        @Override public void setColorFilter(ColorFilter f){}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    /** On / off everywhere: the car's switch (PitRenderer.drawSwitch, owner 12-14: the square one read on as off): a round
     *  track filled with the accent and a dark round knob at the right while on; off, a dark outlined track, the knob muted at the left. */
    final class Switch extends View {
        final boolean on;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Switch(boolean on){super(a);this.on=on;setContentDescription(com.veloster.vehicle.PhoneText.tr(on?"켬":"끔"));}
        @Override protected void onDraw(Canvas c){drawSwitch(c,p,0,0,getWidth(),getHeight(),on,dp);}
    }
    /** The switch in l..r x t..b (also 플로팅's Toggle). */
    static void drawSwitch(Canvas c,Paint p,float l,float t,float r,float b,boolean on,float dp){
        float h=b-t,e=Math.max(1,dp)/2;android.graphics.RectF rr=new android.graphics.RectF(l+e,t+e,r-e,b-e);
        p.setStyle(Paint.Style.FILL);p.setColor(on?col(BLUE):Look.S3);c.drawRoundRect(rr,h/2,h/2,p);   // B: the car's pill (PitRenderer.drawSwitch)
        p.setColor(on?Look.BG:Look.TEXT2);c.drawCircle(on?r-h/2:l+h/2,t+h/2,h*(0.5f-4f/26),p);   // the knob: 4 of 26 px in from the track
    }
}

